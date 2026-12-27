package eu.theredline.core;

import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.FluidCollisionMode;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.LeatherArmorMeta;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Transformation;
import org.joml.AxisAngle4f;
import org.joml.Vector3f;
import org.bukkit.util.Vector;

import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Raids in Redline Factory. Players can fight everywhere in this world (newcomers under protection stay out of it):
 * everyone has a wooden sword; better swords, guns (pistol, rifle, laser) and armour are bought in the
 * armoury (tablet) with factory cash and kept until a rebirth. A raid: stand on someone else's gold pad and hack
 * their vault (8 s, with security 20 s and you glow) while the owner gets an alarm - if you get hit, the
 * hack fails; if you make it, a quarter of the vault is yours. An owner who kills a raider in their factory
 * takes a bounty from them. The gate's lock and the door's panel are broken by hitting the green part of a running
 * bar in time. Defences bought like buildings: barbed wire (slows and hurts intruders), the
 * electric hall door (throws intruders back, until they wreck its panel) and hidden traps.
 */
final class FactoryCombat implements Listener {
    /** One piece of gear: slot sword / gun / armor, price stage, item, model, damage, cooldown (ticks), range. */
    record Gear(String id, String slot, double stage, Material mat, String model, double damage, int cooldown, double range) {
        /** The price grows with the rebirths, like everything else that is bought again after one. */
        long price(Tycoon.Profile o) { return Tycoon.price(o, stage); }
    }

    static final List<Gear> GEAR = List.of(
            new Gear("sword_wood", "sword", 0, Material.WOODEN_SWORD, null, 4, 0, 0),
            new Gear("sword_stone", "sword", 2.0, Material.STONE_SWORD, null, 5, 0, 0),
            new Gear("sword_iron", "sword", 3.6, Material.IRON_SWORD, null, 6, 0, 0),
            new Gear("sword_diamond", "sword", 5.6, Material.DIAMOND_SWORD, null, 7, 0, 0),
            new Gear("sword_redline", "sword", 7.6, Material.NETHERITE_SWORD, null, 8, 0, 0),
            new Gear("pistol", "gun", 4.0, Material.IRON_HOE, "rf_pistol", 4, 12, 32),
            new Gear("smg", "gun", 5.2, Material.STONE_HOE, "rf_smg", 1.7, 4, 26),
            new Gear("shotgun", "gun", 6.0, Material.GOLDEN_HOE, "rf_shotgun", 2.2, 22, 14),
            new Gear("rifle", "gun", 6.8, Material.DIAMOND_HOE, "rf_rifle", 7, 18, 48),
            new Gear("sniper", "gun", 7.8, Material.WOODEN_HOE, "rf_sniper", 12, 45, 90),
            new Gear("laser", "gun", 8.8, Material.NETHERITE_HOE, "rf_laser", 5.5, 12, 40),
            new Gear("armor_leather", "armor", 2.4, Material.LEATHER_CHESTPLATE, null, 0, 0, 0),
            new Gear("armor_chain", "armor", 4.2, Material.CHAINMAIL_CHESTPLATE, null, 0, 0, 0),
            new Gear("armor_iron", "armor", 6.0, Material.IRON_CHESTPLATE, null, 0, 0, 0),
            new Gear("armor_diamond", "armor", 8.0, Material.DIAMOND_CHESTPLATE, null, 0, 0, 0),
            new Gear("car_junker", "car", 1.8, Material.TRIPWIRE_HOOK, null, 0, 0, 0),
            new Gear("car_van", "car", 4.5, Material.TRIPWIRE_HOOK, null, 0, 0, 0),
            new Gear("car_super", "car", 7.5, Material.TRIPWIRE_HOOK, null, 0, 0, 0));

    /** Plot-local cells: barbed wire (in front of the hall and round the vault), the hall door, the traps. */
    static final Set<Long> WIRE = new HashSet<>(), DOOR = new HashSet<>();
    /** Hidden traps where a thief has to pass: inside the hall door and round the vault's wire. */
    static final int[][] TRAPS = {{43, 56}, {48, 55}, {53, 56}, {77, 46}, {77, 50}, {77, 54}, {83, 42}, {86, 42}};
    static final double[] PANEL = {58.5, 61.5};
    /** The gate (locked for everyone but the owner) and its lock panel outside, by the street. */
    static final Set<Long> GATE = new HashSet<>();
    static final double[] GATE_PANEL = {54.5, 97.5};

    static long cell(int x, int z) {
        return (long) x * 1000 + z;
    }

    static {
        for (int x = 38; x <= 57; x++) WIRE.add(cell(x, 62));
        for (int x = 79; x <= 88; x++) {
            WIRE.add(cell(x, 44));
            WIRE.add(cell(x, 57));
        }
        for (int z = 45; z <= 56; z++) WIRE.add(cell(79, z));
        for (int x = 40; x <= 55; x++) for (int z = 59; z <= 60; z++) DOOR.add(cell(x, z));
        for (int x = 44; x <= 51; x++) for (int z = 94; z <= 95; z++) GATE.add(cell(x, z));
    }

    private final Tycoon ty;
    /** Damage we deal ourselves (wire, door, traps) is let through for these players. */
    private final Set<UUID> allowed = new HashSet<>();
    private final Map<UUID, Long> lastHurt = new HashMap<>();
    private final Map<UUID, Raid> raids = new HashMap<>();
    /** A raid lasts 3 minutes from its start: the thief may hack (again) until then, then the cooldown follows. */
    private final Map<UUID, Long> raidUntil = new HashMap<>();
    private final Map<UUID, Tycoon.Site> raidOn = new HashMap<>();
    /** Per factory (site tag): the door is down until, traps re-armed at. */
    private final Map<String, Long> doorOff = new HashMap<>();
    private final Map<String, Long> trapReady = new HashMap<>();
    /** Gates: hacked open until; kept open by their owner. */
    private final Map<String, Long> gateOpen = new HashMap<>();
    private final Set<UUID> keptOpen = new HashSet<>();
    /** Who is just breaking a lock or a panel. */
    private final Map<UUID, Pick> picks = new HashMap<>();
    /** "owner:player" -> until when the player counts as an intruder there (broke in, hacked, shot at something). */
    private final Map<String, Long> guilty = new HashMap<>();
    /** Just respawned: nobody can hurt them until then (or until they attack). */
    private final Map<UUID, Long> safeUntil = new HashMap<>();
    /** Where somebody in a fight or with stolen money was last seen: after a change of world their own place is another. */
    private final Map<UUID, Location> spot = new HashMap<>();
    /** The visible energy walls of the gate and the hall door (per site tag), and whether they are up. */
    private final Map<String, BlockDisplay> gateWall = new HashMap<>(), doorWall = new HashMap<>();
    private final Map<String, Boolean> wallUp = new HashMap<>();

    private static final class Raid {
        final Tycoon.Site site;
        final int need;
        int progress;

        Raid(Tycoon.Site site, int need) {
            this.site = site;
            this.need = need;
        }
    }

    /** Breaking in: a mark runs along a bar, a click while it is in the green part counts. */
    private static final class Pick {
        static final int LENGTH = 13;
        final Tycoon.Site site;
        final boolean door;
        final int need, width;
        int hits, at, before, dir = 1, zone;
        boolean told;
        long until;

        Pick(Tycoon.Site site, boolean door, int need, int width) {
            this.site = site;
            this.door = door;
            this.need = need;
            this.width = width;
        }
    }

    FactoryCombat(Tycoon ty) {
        this.ty = ty;
    }

    void start() {
        // the arenas are peaceful: there no robber could stay, and everybody would heal half a heart a second
        ty.world.setDifficulty(org.bukkit.Difficulty.EASY);
        Bukkit.getScheduler().runTaskTimer(ty.plugin, this::second, 20L, 20L);
        Bukkit.getScheduler().runTaskTimer(ty.plugin, this::picking, 2L, 2L);
    }

    // ---------------------------------------------------------------- gear

    static Gear gear(String id) {
        for (Gear g : GEAR) if (g.id().equals(id)) return g;
        return null;
    }

    private Gear best(Tycoon.Profile o, String slot) {
        // a gun the player picked in the armoury ("sel:<id>" among the gear)
        if (slot.equals("gun")) for (Gear g : GEAR) if (g.slot().equals("gun") && o.gear.contains(g.id()) && o.gear.contains("sel:" + g.id())) return g;
        Gear b = null;
        for (Gear g : GEAR) if (g.slot().equals(slot) && (g.stage() == 0 || o.gear.contains(g.id()))) b = g;
        return b;
    }

    private ItemStack item(Player p, Gear g) {
        List<String> lore = new ArrayList<>(Lang.lines(p, "rf.g.lore." + g.slot(), g.damage(), String.format("%.1f", g.cooldown() / 20.0)));
        if (g.slot().equals("gun")) lore.addAll(Lang.lines(p, "rf.g.desc." + g.id()));
        ItemStack it = Items.make(g.mat(), Lang.t(p, "rf.g." + g.id()), lore);
        if (g.model() != null) {
            var meta = it.getItemMeta();
            meta.setItemModel(new org.bukkit.NamespacedKey("rlgmng", g.model()));
            it.setItemMeta(meta);
        }
        Items.unbreakable(it);
        if (g.id().equals("sword_redline")) Items.glow(it);
        return Items.tag(it, g.slot().equals("gun") ? "rf_gun:" + g.id() : "rf_gear");
    }

    /** The best owned sword (slot 1), gun (slot 2) and armour; the leather one in the factory's colour. */
    void equip(Player p) {
        Tycoon.Profile o = ty.profile(p.getUniqueId());
        p.getInventory().setItem(1, item(p, best(o, "sword")));
        Gear gun = best(o, "gun");
        p.getInventory().setItem(2, gun == null ? null : item(p, gun));
        FactoryCars.Car car = FactoryCars.best(o);
        p.getInventory().setItem(3, car == null ? null : Items.tag(Items.make(Material.TRIPWIRE_HOOK, Lang.t(p, "rf.car.key", Lang.t(p, "rf.g." + car.id())),
                Lang.lines(p, "rf.car.key.lore")), "rf_carkey"));
        Gear armor = best(o, "armor");
        if (armor == null) {
            p.getInventory().setArmorContents(new ItemStack[4]);
            return;
        }
        String base = switch (armor.id()) {
            case "armor_leather" -> "LEATHER";
            case "armor_chain" -> "CHAINMAIL";
            case "armor_iron" -> "IRON";
            default -> "DIAMOND";
        };
        ItemStack[] set = new ItemStack[4];
        String[] parts = {"BOOTS", "LEGGINGS", "CHESTPLATE", "HELMET"};
        Tycoon.Site s = ty.sites.get(p.getUniqueId());
        for (int i = 0; i < 4; i++) {
            ItemStack it = Items.unbreakable(new ItemStack(Material.valueOf(base + "_" + parts[i])));
            if (it.getItemMeta() instanceof LeatherArmorMeta lm && s != null) {
                lm.setColor(Color.fromRGB(FactoryArt.PLOT_RGB[s.index % FactoryArt.PLOT_RGB.length]));
                it.setItemMeta(lm);
            }
            set[i] = it;
        }
        p.getInventory().setArmorContents(set);
    }

    /** The armoury: swords, guns, armour; bought ones are kept until the next rebirth. */
    void armory(Player p) {
        Tycoon.Profile o = ty.profile(p.getUniqueId());
        Menu m = Menu.paint(p, PackArt.Theme.TYCOON, 5, Lang.t(p, "rf.arm.title"));
        m.tag(0, MenuPaint.RED, "MEČE", "SWORDS").wells(MenuPaint.RED, 2, 7).tag(9, MenuPaint.ORANGE, "ZBRANĚ", "GUNS").wells(MenuPaint.ORANGE, 11, 7);
        m.tag(18, MenuPaint.BLUE, "BRNĚNÍ", "ARMOUR").wells(MenuPaint.BLUE, 20, 7).tag(27, MenuPaint.GOLD, "AUTA", "CARS").wells(MenuPaint.GOLD, 29, 7);
        int[] next = {2, 11, 20};
        for (Gear g : GEAR) {
            if (g.stage() == 0 || g.slot().equals("car")) continue;
            int row = g.slot().equals("sword") ? 0 : g.slot().equals("gun") ? 1 : 2;
            boolean owned = o.gear.contains(g.id());
            Gear best = best(o, g.slot());
            // swords and armour: the best one is worn anyway, a worse one would be money thrown away
            boolean worse = !owned && !g.slot().equals("gun") && best != null && best.stage() >= g.stage();
            List<String> lore = new ArrayList<>(Lang.lines(p, "rf.g.lore." + g.slot(), g.damage(), String.format("%.1f", g.cooldown() / 20.0)));
            if (g.slot().equals("gun")) lore.addAll(Lang.lines(p, "rf.g.desc." + g.id()));
            lore.add("");
            lore.add(owned ? (best == g ? Lang.t(p, "rf.arm.equipped") : Lang.t(p, g.slot().equals("gun") ? "rf.arm.owned.gun" : "rf.arm.owned"))
                    : worse ? Lang.t(p, "rf.arm.worse") : Lang.t(p, "rf.arm.price", (o.cash >= g.price(o) ? "<green>" : "<red>") + Tycoon.money(g.price(o))));
            ItemStack it = item(p, g);
            var meta = it.getItemMeta();
            meta.lore(lore.stream().map(Text::item).toList());
            it.setItemMeta(meta);
            m.set(next[row]++, it, e -> {
                if (owned) {
                    // guns: pick which one you carry
                    if (g.slot().equals("gun") && best != g) {
                        o.gear.removeIf(x -> x.startsWith("sel:"));
                        o.gear.add("sel:" + g.id());
                        ty.dirty();
                        equip(p);
                        p.playSound(p.getLocation(), Sound.ITEM_CROSSBOW_LOADING_END, 1f, 1.2f);
                        armory(p);
                    }
                    return;
                }
                if (worse) {
                    Sfx.play(p, Sfx.ERROR, 0.5f, 1f);
                    return;
                }
                if (o.cash < g.price(o)) {
                    Sfx.play(p, Sfx.ERROR, 0.5f, 1f);
                    Lang.msg(p, "rf.needcash", Tycoon.moneyUp(g.price(o) - o.cash));
                    return;
                }
                o.cash -= g.price(o);
                o.gear.add(g.id());
                ty.dirty();
                equip(p);
                p.playSound(p.getLocation(), Sound.ITEM_ARMOR_EQUIP_NETHERITE, 1f, 1f);
                Lang.msg(p, "rf.arm.bought", Lang.t(p, "rf.g." + g.id()));
                armory(p);
            });
        }
        int slot = 29;
        for (FactoryCars.Car car : FactoryCars.CARS) {
            Gear g = gear(car.id());
            boolean owned = o.gear.contains(g.id());
            ItemStack it = PackIcons.model(Items.make(Material.PAPER, Lang.t(p, "rf.g." + g.id()), List.of(Lang.t(p, "rf.car.lore." + g.id()), "",
                    owned ? Lang.t(p, "rf.arm.owned.car") : Lang.t(p, "rf.arm.price", (o.cash >= g.price(o) ? "<green>" : "<red>") + Tycoon.money(g.price(o))))), car.model());
            m.set(slot++, it, e -> {
                if (owned) return;
                if (o.cash < g.price(o)) {
                    Sfx.play(p, Sfx.ERROR, 0.5f, 1f);
                    Lang.msg(p, "rf.needcash", Tycoon.moneyUp(g.price(o) - o.cash));
                    return;
                }
                o.cash -= g.price(o);
                o.gear.add(g.id());
                ty.dirty();
                equip(p);
                p.playSound(p.getLocation(), Sound.BLOCK_IRON_DOOR_CLOSE, 0.5f, 1.1f);
                Lang.msg(p, "rf.arm.bought", Lang.t(p, "rf.g." + g.id()));
                armory(p);
            });
        }
        m.back(p, () -> ty.menus.tablet(p));
        m.fill(Material.GRAY_STAINED_GLASS_PANE);
        p.openInventory(m.getInventory());
    }

    /**
     * A gun's shot: straight lines (the shotgun fires 6 pellets), a little spread (less when crouching; the sniper
     * only hits true crouched, and zooms in then), a muzzle flash and tracers. A hit in the head does half as much
     * again; the shooter hears and sees every hit.
     */
    void shoot(Player p, String id) {
        Gear g = gear(id);
        if (g == null || p.hasCooldown(g.mat()) || ty.tutorial.playing(p)) return;
        p.setCooldown(g.mat(), g.cooldown());
        safeUntil.remove(p.getUniqueId());
        Location eye = p.getEyeLocation();
        Vector look = eye.getDirection();
        boolean crouch = p.isSneaking();
        int pellets = id.equals("shotgun") ? 6 : 1;
        double spread = switch (id) {
            case "smg" -> crouch ? 0.03 : 0.06;
            case "shotgun" -> 0.12;
            case "sniper" -> crouch ? 0 : 0.09;
            case "rifle" -> crouch ? 0.004 : 0.02;
            case "laser" -> 0;
            default -> crouch ? 0.005 : 0.015;
        };
        Color c = switch (id) {
            case "laser" -> Color.fromRGB(0x35D6E6);
            case "sniper" -> Color.fromRGB(0xFFFFFF);
            case "shotgun" -> Color.fromRGB(0xFF9A3C);
            default -> Color.fromRGB(0xFFD27A);
        };
        // the muzzle: a little forward and to the right of the eye
        Vector right = look.clone().crossProduct(new Vector(0, 1, 0)).normalize().multiply(0.3);
        Location muzzle = eye.clone().add(look.clone().multiply(0.9)).add(right).add(0, -0.25, 0);
        ty.world.spawnParticle(id.equals("laser") ? Particle.END_ROD : Particle.SMALL_FLAME, muzzle, id.equals("shotgun") ? 8 : 3, 0.05, 0.05, 0.05, 0.02);
        ty.world.spawnParticle(Particle.SMOKE, muzzle, id.equals("shotgun") ? 6 : 2, 0.05, 0.05, 0.05, 0.01);
        switch (id) {
            case "pistol" -> Sfx.at(eye, Sfx.GUN_PISTOL, 1f, 1f);
            case "smg" -> Sfx.at(eye, Sfx.GUN_PISTOL, 0.7f, 1.4f);
            case "shotgun" -> {
                Sfx.at(eye, Sfx.GUN_RIFLE, 1.3f, 0.7f);
                ty.world.playSound(eye, Sound.ENTITY_GENERIC_EXPLODE, 0.35f, 1.8f);
            }
            case "rifle" -> Sfx.at(eye, Sfx.GUN_RIFLE, 1.2f, 1f);
            case "sniper" -> {
                Sfx.at(eye, Sfx.GUN_RIFLE, 1.6f, 0.6f);
                ty.world.playSound(eye, Sound.ENTITY_FIREWORK_ROCKET_BLAST_FAR, 1.2f, 0.6f);
            }
            default -> Sfx.at(eye, Sfx.GUN_LASER, 1f, 1f);
        }
        if (id.equals("shotgun") || id.equals("sniper")) {
            // the kick: pushed back a little
            p.setVelocity(p.getVelocity().add(look.clone().setY(0).multiply(id.equals("shotgun") ? -0.25 : -0.15)));
        }
        Map<Player, Double> hits = new HashMap<>();
        boolean head = false;
        double thing = 0;
        for (int k = 0; k < pellets; k++) {
            Vector dir = look.clone();
            if (spread > 0) dir.add(new Vector(ty.rnd.nextGaussian() * spread, ty.rnd.nextGaussian() * spread, ty.rnd.nextGaussian() * spread)).normalize();
            RayTraceResult r = ty.world.rayTrace(eye, dir, g.range(), FluidCollisionMode.NEVER, true, id.equals("shotgun") ? 0.35 : 0.25,
                    e -> e instanceof Player o && !o.equals(p) && o.getGameMode() != GameMode.SPECTATOR || e.getScoreboardTags().contains("rf_truck_hit") || e.getScoreboardTags().contains("rf_thing"));
            double len = r == null ? g.range() : r.getHitPosition().distance(eye.toVector());
            for (double d = 1.2; d < len; d += id.equals("sniper") ? 0.4 : 0.6)
                ty.world.spawnParticle(Particle.DUST, eye.clone().add(dir.clone().multiply(d)), 1, 0, 0, 0, 0, new Particle.DustOptions(c, id.equals("laser") || id.equals("sniper") ? 0.9f : 0.55f));
            if (r == null) continue;
            if (r.getHitEntity() instanceof Player victim) {
                if (!pvp(p, victim)) continue;
                double dmg = g.damage();
                if (r.getHitPosition().getY() >= victim.getEyeLocation().getY() - 0.3) {
                    dmg *= 1.5;
                    head = true;
                }
                hits.merge(victim, dmg, Double::sum);
                victim.setVelocity(victim.getVelocity().add(dir.clone().setY(0).normalize().multiply(id.equals("shotgun") ? 0.12 : id.equals("sniper") ? 0.4 : 0.06)));
            } else if (r.getHitEntity() != null) {
                double dmg = g.damage();
                if (r.getHitEntity() instanceof LivingEntity le) {
                    if (r.getHitPosition().getY() >= le.getEyeLocation().getY() - 0.3) {
                        dmg *= 1.5;
                        head = true;
                    }
                    thing += dmg;
                }
                ty.hitThing(p, r.getHitEntity(), dmg);
            } else if (r.getHitBlock() != null) {
                Location at = r.getHitPosition().toLocation(ty.world);
                ty.world.spawnParticle(Particle.SMOKE, at, 4, 0.05, 0.05, 0.05, 0.01);
                ty.world.spawnParticle(Particle.BLOCK, at, 6, 0.1, 0.1, 0.1, r.getHitBlock().getBlockData());
            }
        }
        double total = thing;
        for (Map.Entry<Player, Double> h : hits.entrySet()) {
            Player victim = h.getKey();
            // every bullet counts: without this the half second after a hit swallowed most of a fast gun's shots
            victim.setNoDamageTicks(0);
            victim.damage(h.getValue(), p);
            total += h.getValue();
            ty.world.spawnParticle(Particle.BLOCK, victim.getLocation().add(0, 1.2, 0), 12, 0.2, 0.3, 0.2, Material.REDSTONE_BLOCK.createBlockData());
            ty.world.spawnParticle(Particle.CRIT, victim.getLocation().add(0, 1.2, 0), 8, 0.2, 0.3, 0.2, 0.1);
        }
        if (total > 0) {
            p.playSound(p.getLocation(), Sound.ENTITY_ARROW_HIT_PLAYER, 0.7f, head ? 1.8f : 1.2f);
            if (head) p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_BELL, 0.6f, 2f);
            p.sendActionBar(Text.mm(Lang.t(p, head ? "rf.gun.head" : "rf.gun.hit", String.format("%.1f", total))));
        }
    }

    /** The sniper zooms in while you crouch with it. */
    @EventHandler
    public void onScope(org.bukkit.event.player.PlayerToggleSneakEvent e) {
        Player p = e.getPlayer();
        if (!ty.isTycoon(p.getWorld())) return;
        boolean sniper = "rf_gun:sniper".equals(Items.tag(p.getInventory().getItemInMainHand()));
        if (e.isSneaking() && sniper) {
            p.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, 20 * 60, 5, false, false, false));
            p.playSound(p.getLocation(), Sound.ITEM_SPYGLASS_USE, 0.8f, 1f);
        } else unscope(p);
    }

    @EventHandler
    public void onSwap(org.bukkit.event.player.PlayerItemHeldEvent e) {
        if (ty.isTycoon(e.getPlayer().getWorld())) unscope(e.getPlayer());
    }

    private static void unscope(Player p) {
        PotionEffect s = p.getPotionEffect(PotionEffectType.SLOWNESS);
        if (s != null && s.getAmplifier() == 5) p.removePotionEffect(PotionEffectType.SLOWNESS);
    }

    // ---------------------------------------------------------------- fighting

    /** Fighting is allowed everywhere in the factory world - but not with or by a newcomer under protection. */
    boolean pvp(Player a, Player v) {
        if (a.equals(v) || !ty.isTycoon(a.getWorld()) || !ty.isTycoon(v.getWorld())) return false;
        if (a.getGameMode() == GameMode.SPECTATOR || v.getGameMode() == GameMode.SPECTATOR || a.getGameMode() == GameMode.CREATIVE) return false;
        if (ty.tutorial.playing(a) || ty.tutorial.playing(v)) return false;
        if (ty.gangs.ally(a.getUniqueId(), v.getUniqueId())) {
            a.sendActionBar(Text.mm(Lang.t(a, "rf.gang.noff")));
            return false;
        }
        if (ty.logistics.protectedNow(v)) {
            a.sendActionBar(Text.mm(Lang.t(a, "rf.protect.target")));
            return false;
        }
        if (ty.logistics.protectedNow(a)) {
            a.sendActionBar(Text.mm(Lang.t(a, "rf.protect.noattack")));
            return false;
        }
        if (safe(v)) {
            a.sendActionBar(Text.mm(Lang.t(a, "rf.safe.target")));
            return false;
        }
        return true;
    }

    /** Back from the dead a moment ago (and has not attacked anyone since). */
    boolean safe(Player p) {
        return safeUntil.getOrDefault(p.getUniqueId(), 0L) > System.currentTimeMillis();
    }

    /** May the town's defences, the police and robbers go for this player at all? */
    boolean fair(Player p) {
        return (p.getGameMode() == GameMode.SURVIVAL || p.getGameMode() == GameMode.ADVENTURE) && !p.isDead() && ty.isTycoon(p.getWorld())
                && !ty.logistics.protectedNow(p) && !ty.tutorial.playing(p) && !safe(p) && !ty.plugin.duty().isOnDuty(p);
    }

    /** This player broke in, hacked or shot at something here: for five minutes the owner may take a bounty for them. */
    void guilty(Tycoon.Site s, Player p) {
        guilty.put(s.owner.id + ":" + p.getUniqueId(), System.currentTimeMillis() + 5 * 60_000L);
    }

    private boolean isGuilty(Tycoon.Site s, Player p) {
        Tycoon.Profile o = ty.profiles.get(p.getUniqueId());
        return guilty.getOrDefault(s.owner.id + ":" + p.getUniqueId(), 0L) > System.currentTimeMillis() || raidOn.get(p.getUniqueId()) == s
                || o != null && o.hot >= 1 && s.owner.id.equals(o.hotFrom);
    }

    /** The damage of what the player holds (for hitting trucks and robbers); fast clicking hits weakly, like between players. */
    double meleeDamage(Player p) {
        String tag = Items.tag(p.getInventory().getItemInMainHand());
        Gear best = best(ty.profile(p.getUniqueId()), "sword");
        safeUntil.remove(p.getUniqueId());
        double full = "rf_gear".equals(tag) && best != null ? best.damage() : 2, charge = p.getAttackCooldown();
        return full * (0.2 + 0.8 * charge * charge);
    }

    private static Player attacker(Entity damager) {
        if (damager instanceof Player p) return p;
        if (damager instanceof Projectile pr && pr.getShooter() instanceof Player p) return p;
        return null;
    }

    /** Our own damage (wire, door, traps, turrets, police, robbers). Armour takes off up to two fifths. */
    void hurt(Player p, double amount) {
        if (!fair(p)) return;
        var armor = p.getAttribute(org.bukkit.attribute.Attribute.ARMOR);
        if (armor != null) amount *= 1 - 0.02 * Math.min(20, armor.getValue());
        allowed.add(p.getUniqueId());
        try {
            p.damage(amount);
        } finally {
            allowed.remove(p.getUniqueId());
        }
        interrupted(p);
    }

    /** Damage to one of the server's robbers (everything else that hits them is cancelled). */
    void hurtMob(LivingEntity m, double amount) {
        allowed.add(m.getUniqueId());
        try {
            m.setNoDamageTicks(0);
            m.damage(amount);
        } finally {
            allowed.remove(m.getUniqueId());
        }
    }

    /** A hit breaks off a hack or a break-in. */
    private void interrupted(Player p) {
        if (raids.containsKey(p.getUniqueId())) cancel(p, "rf.raid.hit");
        if (picks.remove(p.getUniqueId()) != null) p.sendActionBar(Text.mm(Lang.t(p, "rf.pick.hit")));
    }

    /** The server's robbers leave nothing but the bag. */
    @EventHandler
    public void onMobDeath(org.bukkit.event.entity.EntityDeathEvent e) {
        if (e.getEntity() instanceof Player || !ty.isTycoon(e.getEntity().getWorld())) return;
        e.getDrops().clear();
        e.setDroppedExp(0);
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onDamage(EntityDamageEvent e) {
        if (!ty.isTycoon(e.getEntity().getWorld())) return;
        if (!(e.getEntity() instanceof Player) && allowed.contains(e.getEntity().getUniqueId())) return;
        if (e.getEntity() instanceof Player victim) {
            if (allowed.contains(victim.getUniqueId())) {
                e.setCancelled(false);
                lastFight.put(victim.getUniqueId(), System.currentTimeMillis());
                return;
            }
            if (e instanceof EntityDamageByEntityEvent ev) {
                Player a = attacker(ev.getDamager());
                if (a != null && pvp(a, victim)) {
                    e.setCancelled(false);
                    lastFight.put(a.getUniqueId(), System.currentTimeMillis());
                    lastFight.put(victim.getUniqueId(), System.currentTimeMillis());
                    safeUntil.remove(a.getUniqueId());
                    interrupted(victim);
                    // whoever attacks an owner at home is no innocent visitor
                    Tycoon.Site s = ty.sites.get(victim.getUniqueId());
                    if (s != null && ty.siteAt(victim.getLocation()) == s) guilty(s, a);
                    return;
                }
            }
        }
        e.setCancelled(true);
    }

    /** Nothing is lost on death; an owner who kills a raider (not just any visitor) in their own factory takes a bounty. */
    @EventHandler
    public void onDeath(PlayerDeathEvent e) {
        Player v = e.getPlayer();
        if (!ty.isTycoon(v.getWorld())) return;
        e.setKeepInventory(true);
        e.getDrops().clear();
        e.setKeepLevel(true);
        e.setDroppedExp(0);
        Player k = v.getKiller();
        Tycoon.Site s = ty.siteAt(v.getLocation());
        boolean raider = s != null && isGuilty(s, v);
        picks.remove(v.getUniqueId());
        if (raids.containsKey(v.getUniqueId())) cancel(v, "rf.raid.dead");
        if (!raider || k == null || !s.owner.id.equals(k.getUniqueId()) || s.owner.id.equals(v.getUniqueId())) return;
        // one bounty for one break-in
        guilty.remove(s.owner.id + ":" + v.getUniqueId());
        Tycoon.Profile vp = ty.profile(v.getUniqueId()), kp = s.owner;
        double bounty = Math.min(vp.cash * 0.05, Math.max(100, ty.income(vp) * 60));
        if (bounty < 1) return;
        vp.cash -= bounty;
        kp.cash += bounty;
        kp.add("bounties", 1);
        ty.dirty();
        Lang.msg(k, "rf.bounty.owner", Disguise.shown(v), Tycoon.money(bounty));
        Lang.msg(v, "rf.bounty.victim", Disguise.shown(k), Tycoon.money(bounty));
        Sfx.play(k, Sfx.LEVELUP, 0.7f, 1.4f);
    }

    @EventHandler
    public void onRespawn(PlayerRespawnEvent e) {
        Player p = e.getPlayer();
        if (!ty.isTycoon(p.getWorld())) return;
        Tycoon.Site s = ty.sites.get(p.getUniqueId());
        safeUntil.put(p.getUniqueId(), System.currentTimeMillis() + 5000);
        e.setRespawnLocation(s != null ? ty.gate(s) : ty.spawn(Tycoon.districtOf(p.getLocation())));
        Bukkit.getScheduler().runTask(ty.plugin, () -> {
            if (p.isOnline() && ty.isTycoon(p.getWorld())) equip(p);
        });
    }

    // ---------------------------------------------------------------- raids

    /** A visitor stepped on someone's gold pad: the hack starts (or not: cooldown, empty vault). */
    void startRaid(Player thief, Tycoon.Site s) {
        if (raids.containsKey(thief.getUniqueId()) || thief.isDead()) return;
        if (thief.getGameMode() != GameMode.SURVIVAL && thief.getGameMode() != GameMode.ADVENTURE) return;
        if (ty.logistics.protectedNow(thief)) {
            thief.sendActionBar(Text.mm(Lang.t(thief, "rf.protect.norob")));
            return;
        }
        Player victimPlayer = Bukkit.getPlayer(s.owner.id);
        if (victimPlayer != null && ty.logistics.protectedNow(victimPlayer)) {
            thief.sendActionBar(Text.mm(Lang.t(thief, "rf.protect.target")));
            return;
        }
        long now = System.currentTimeMillis();
        Long until = raidUntil.get(thief.getUniqueId());
        if (until != null && until > now && raidOn.get(thief.getUniqueId()) != s) {
            thief.sendActionBar(Text.mm(Lang.t(thief, "rf.raid.other")));
            return;
        }
        if (until == null || until <= now) {
            if (!ty.canRob(thief, s)) return;
            raidUntil.put(thief.getUniqueId(), now + Tycoon.RAID_WINDOW);
            raidOn.put(thief.getUniqueId(), s);
            Lang.msg(thief, "rf.raid.window");
        } else if (s.owner.vault < 1) return;
        Player owner = Bukkit.getPlayer(s.owner.id);
        if (owner == null) return;
        boolean secure = s.has("security");
        // at night it is quicker (2 s less)
        int need = (secure ? 20 : 8) - (ty.weather.night() ? 2 : 0);
        raids.put(thief.getUniqueId(), new Raid(s, need));
        safeUntil.remove(thief.getUniqueId());
        guilty(s, thief);
        if (secure) thief.setGlowing(true);
        thief.showTitle(Title.title(Text.mm(Lang.t(thief, "rf.raid.start.title")), Text.mm(Lang.t(thief, "rf.raid.start.sub", need)),
                Title.Times.times(Duration.ofMillis(100), Duration.ofSeconds(2), Duration.ofMillis(300))));
        owner.showTitle(Title.title(Text.mm(Lang.t(owner, "rf.raid.alarm.title")), Text.mm(Lang.t(owner, "rf.raid.alarm.sub", Disguise.shown(thief))),
                Title.Times.times(Duration.ofMillis(100), Duration.ofSeconds(3), Duration.ofMillis(300))));
        Lang.msg(owner, "rf.raid.alarm.chat", Disguise.shown(thief));
    }

    /** Hurt somebody or was hurt in the last 10 seconds, or in the middle of a raid: no teleporting out of it. */
    boolean fighting(Player p) {
        return raidUntil.containsKey(p.getUniqueId()) || System.currentTimeMillis() - lastFight.getOrDefault(p.getUniqueId(), 0L) < 10_000;
    }

    /** In a fight within the last so many milliseconds. */
    boolean fought(Player p, long ms) {
        return System.currentTimeMillis() - lastFight.getOrDefault(p.getUniqueId(), 0L) < ms;
    }

    /** Attacking a truck, a convoy or a robber is a fight too. */
    void fought(Player p) {
        lastFight.put(p.getUniqueId(), System.currentTimeMillis());
    }

    private final Map<UUID, Long> lastFight = new HashMap<>();

    /** Is any player hacking this factory's vault right now? */
    boolean raided(Tycoon.Site s) {
        for (Raid r : raids.values()) if (r.site == s) return true;
        return false;
    }

    boolean raiding(Player p, Tycoon.Site s) {
        Raid r = raids.get(p.getUniqueId());
        return r != null && r.site == s;
    }

    private boolean onPad(Player p, Tycoon.Site s) {
        Location l = p.getLocation();
        int x = l.getBlockX() - s.ox(), z = l.getBlockZ() - s.oz();
        return ty.isTycoon(p.getWorld()) && x >= Tycoon.COLLECT_PAD[0] && x <= Tycoon.COLLECT_PAD[0] + 1 && z >= Tycoon.COLLECT_PAD[1] && z <= Tycoon.COLLECT_PAD[1] + 1;
    }

    private void cancel(Player thief, String key) {
        Raid r = raids.remove(thief.getUniqueId());
        if (r == null) return;
        thief.setGlowing(false);
        Lang.msg(thief, key);
        Player owner = Bukkit.getPlayer(r.site.owner.id);
        if (owner != null) Lang.msg(owner, "rf.raid.stopped", Disguise.shown(thief));
    }

    /** Gone from the town. Out of a fight or with stolen money: the backpack stays lying where they were. */
    void left(Player p) {
        UUID u = p.getUniqueId();
        raids.remove(u);
        picks.remove(u);
        safeUntil.remove(u);
        p.setGlowing(false);
        Tycoon.Profile o = ty.profiles.get(u);
        Location last = spot.remove(u), at = ty.isTycoon(p.getWorld()) ? p.getLocation() : last;
        if (o != null && at != null && o.carried >= 1 && !p.isDead() && (o.hot >= 1 || fought(p, 10_000))) ty.logistics.drop(p, at);
        lastFight.remove(u);
        raids.entrySet().removeIf(en -> {
            if (!en.getValue().site.owner.id.equals(p.getUniqueId())) return false;
            Player t = Bukkit.getPlayer(en.getKey());
            if (t != null) {
                t.setGlowing(false);
                Lang.msg(t, "rf.raid.gone");
            }
            return true;
        });
    }

    private void second() {
        // the raids' 3 minutes
        long now = System.currentTimeMillis();
        for (UUID u : new ArrayList<>(raidUntil.keySet())) {
            Player t = Bukkit.getPlayer(u);
            Tycoon.Site s = raidOn.get(u);
            long left = (raidUntil.get(u) - now) / 1000;
            if (left <= 0 || s == null || !s.active) {
                raidUntil.remove(u);
                raidOn.remove(u);
                if (raids.containsKey(u) && t != null) cancel(t, "rf.raid.timeout");
                raids.remove(u);
                // a raid that brought nothing doesn't protect the factory; an owner who left costs the thief nothing either
                if (left <= 0) ty.raidCooldown(u, null);
                if (t != null) Lang.msg(t, left <= 0 ? "rf.raid.over" : "rf.raid.gone");
                continue;
            }
            if (t != null && !raids.containsKey(u) && ty.isTycoon(t.getWorld()))
                t.sendActionBar(Text.mm(Lang.t(t, "rf.raid.timer", Text.mmss((int) left), s.owner.name)));
        }
        for (UUID u : new ArrayList<>(raids.keySet())) {
            Raid r = raids.get(u);
            Player t = Bukkit.getPlayer(u);
            if (t == null || !r.site.active || !onPad(t, r.site)) {
                if (t != null) cancel(t, "rf.raid.left");
                else raids.remove(u);
                continue;
            }
            r.progress++;
            int bar = (int) Math.round(10.0 * r.progress / r.need);
            t.sendActionBar(Text.mm(Lang.t(t, "rf.raid.bar", "<green>" + "■".repeat(bar) + "<dark_gray>" + "■".repeat(10 - bar), r.progress, r.need)));
            t.playSound(t.getLocation(), Sound.BLOCK_NOTE_BLOCK_BIT, 0.6f, 0.8f + r.progress * 0.05f);
            Player owner = Bukkit.getPlayer(r.site.owner.id);
            if (owner != null) {
                owner.sendActionBar(Text.mm(Lang.t(owner, "rf.raid.alarm.bar", Disguise.shown(t), r.need - r.progress)));
                if (r.progress % 2 == 1) Sfx.play(owner, Sfx.F_ALARM, 0.8f, 1f);
            }
            if (r.progress >= r.need) {
                raids.remove(u);
                raidUntil.remove(u);
                raidOn.remove(u);
                t.setGlowing(false);
                ty.steal(t, r.site, 0.25, 300);
            }
        }
        for (Player p : ty.world.getPlayers()) {
            Tycoon.Profile o = ty.profiles.get(p.getUniqueId());
            if (o != null && (o.hot >= 1 || fought(p, 10_000))) spot.put(p.getUniqueId(), p.getLocation());
            else spot.remove(p.getUniqueId());
        }
        guilty.values().removeIf(t -> t < now);
        // the walls show the gate's and the door's state
        for (Tycoon.Site s : ty.sites.values()) {
            if (!s.active) continue;
            show("g" + s.tag(), gateWall.get(s.tag()), gateLocked(s), 4);
            show("d" + s.tag(), doorWall.get(s.tag()), doorOn(s), 8);
        }
        gateWall.values().removeIf(d -> !d.isValid());
        doorWall.values().removeIf(d -> !d.isValid());
        // locked gates glow red
        for (Tycoon.Site s : ty.sites.values()) {
            if (!s.active || !gateLocked(s)) continue;
            for (int i = 0; i < 4; i++)
                ty.world.spawnParticle(Particle.DUST, s.ox() + 44 + Math.random() * 8, Tycoon.Y + 1 + Math.random() * 4, s.oz() + 95.5, 1, 0, 0, 0, 0, new Particle.DustOptions(Color.RED, 1f));
        }
        // the electric doors hum
        for (Tycoon.Site s : ty.sites.values()) {
            if (!s.active || !s.has("edoor") || !doorOn(s)) continue;
            for (int i = 0; i < 6; i++) {
                double x = 40 + Math.random() * 16, y = 1 + Math.random() * 7;
                ty.world.spawnParticle(Particle.ELECTRIC_SPARK, s.ox() + x, Tycoon.Y + y, s.oz() + 60.5, 2, 0.1, 0.1, 0.05, 0.02);
            }
        }
    }

    // ---------------------------------------------------------------- the gate

    boolean gateKeptOpen(Tycoon.Site s) {
        return keptOpen.contains(s.owner.id);
    }

    boolean gateLocked(Tycoon.Site s) {
        return !gateKeptOpen(s) && gateOpen.getOrDefault(s.tag(), 0L) < System.currentTimeMillis();
    }

    /** The owner (tablet): keep the gate open for visitors, or lock it. */
    void toggleGate(Player p, Tycoon.Site s) {
        if (!keptOpen.remove(s.owner.id)) keptOpen.add(s.owner.id);
        gateOpen.remove(s.tag());
        Lang.msg(p, gateKeptOpen(s) ? "rf.gate.kept" : "rf.gate.locked.owner");
        p.playSound(p.getLocation(), gateKeptOpen(s) ? Sound.BLOCK_IRON_DOOR_OPEN : Sound.BLOCK_IRON_DOOR_CLOSE, 1f, 1f);
    }

    /** A thin glowing wall (glass) across a gateway, lowered into the floor when open. */
    private BlockDisplay wall(Tycoon.Site s, double x, double z, float w, float h, String block) {
        BlockDisplay d = ty.world.spawn(new Location(ty.world, s.ox() + x, Tycoon.Y + 1, s.oz() + z), BlockDisplay.class, e -> {
            e.setBlock(Bukkit.createBlockData(block));
            e.setPersistent(false);
            e.addScoreboardTag(Tycoon.TAG);
            e.addScoreboardTag(s.tag());
            e.setBrightness(new Display.Brightness(15, 15));
            e.setTransformation(new Transformation(new Vector3f(), new AxisAngle4f(), new Vector3f(w, h, 0.12f), new AxisAngle4f()));
        });
        s.entities.add(d);
        return d;
    }

    /** Raise or lower a wall (only when it changes). */
    private void show(String key, BlockDisplay d, boolean up, float h) {
        if (d == null || !d.isValid() || Boolean.valueOf(up).equals(wallUp.get(key))) return;
        boolean first = !wallUp.containsKey(key);
        wallUp.put(key, up);
        Transformation t = d.getTransformation();
        d.setInterpolationDelay(0);
        d.setInterpolationDuration(first ? 0 : 12);
        d.setTransformation(new Transformation(t.getTranslation(), t.getLeftRotation(), new Vector3f(t.getScale().x(), up ? h : 0.01f, t.getScale().z()), t.getRightRotation()));
        if (!first) ty.world.playSound(d.getLocation(), up ? Sound.BLOCK_BEACON_ACTIVATE : Sound.BLOCK_BEACON_DEACTIVATE, 0.8f, up ? 1.4f : 1.0f);
    }

    void spawnGate(Tycoon.Site s) {
        // whatever the plot's last owner left switched off or broken is not this one's business
        doorOff.remove(s.tag());
        gateOpen.remove(s.tag());
        trapReady.keySet().removeIf(k -> k.startsWith(s.tag() + ":"));
        ty.model(s, "rf_panel", GATE_PANEL[0], Tycoon.Y + 1, GATE_PANEL[1], 0, 1.1f);
        gateWall.put(s.tag(), wall(s, 44, 95.45, 8, 4, "minecraft:red_stained_glass"));
        wallUp.remove("g" + s.tag());
        ty.hitbox(s, GATE_PANEL[0], Tycoon.Y + 1, GATE_PANEL[1], 1f, 1.6f, "rf_gate_panel");
        ty.label(s, GATE_PANEL[0], Tycoon.Y + 2.9, GATE_PANEL[1], Lang.t(Lang.Language.CS, "rf.gate.panel") + "\n" + Lang.t(Lang.Language.EN, "rf.gate.panel"), 0.5f);
    }

    /** The lock: intruders break it (open for 45 s), the owner locks the gate again. */
    void gatePanel(Player p, Tycoon.Site s) {
        if (ty.gangs.ally(s.owner.id, p.getUniqueId())) {
            if (gateOpen.remove(s.tag()) != null) {
                Lang.msg(p, "rf.gate.relocked");
                p.playSound(p.getLocation(), Sound.BLOCK_IRON_DOOR_CLOSE, 1f, 1f);
            } else if (s.owner.id.equals(p.getUniqueId())) toggleGate(p, s);
            return;
        }
        if (gateLocked(s)) pick(p, s, false);
    }

    // ---------------------------------------------------------------- breaking in

    /** A click on the lock or the panel: the first one starts the bar, the next ones have to hit its green part. */
    private void pick(Player p, Tycoon.Site s, boolean door) {
        safeUntil.remove(p.getUniqueId());
        if (!fair(p)) {
            if (ty.logistics.protectedNow(p)) p.sendActionBar(Text.mm(Lang.t(p, "rf.protect.noattack")));
            return;
        }
        Player owner = Bukkit.getPlayer(s.owner.id);
        if (owner != null && ty.logistics.protectedNow(owner)) {
            p.sendActionBar(Text.mm(Lang.t(p, "rf.protect.target")));
            return;
        }
        guilty(s, p);
        long now = System.currentTimeMillis();
        Pick k = picks.get(p.getUniqueId());
        if (k == null || k.site != s || k.door != door) {
            k = new Pick(s, door, (door ? 3 : 4) + ty.gangs.fort(s.owner.id), s.has("security") ? 2 : 3);
            k.zone = ty.rnd.nextInt(Pick.LENGTH - k.width + 1);
            k.until = now + 8000;
            picks.put(p.getUniqueId(), k);
            Lang.msg(p, "rf.pick.start");
            // cameras see it at once, without them the owner only hears of it when the tool slips
            if (s.has("security")) alarm(k, p, owner);
            return;
        }
        k.until = now + 8000;
        double[] pl = door ? PANEL : GATE_PANEL;
        Location at = new Location(ty.world, s.ox() + pl[0], Tycoon.Y + 1.8, s.oz() + pl[1]);
        // the cell before counts too: the player sees the bar a moment late
        if (in(k, k.at) || in(k, k.before)) {
            k.hits++;
            ty.world.spawnParticle(Particle.CRIT, at, 8, 0.3, 0.3, 0.3, 0.1);
            ty.world.playSound(at, Sound.BLOCK_CHAIN_PLACE, 0.8f, 1f + 0.15f * k.hits);
        } else {
            k.hits = Math.max(0, k.hits - 1);
            ty.world.spawnParticle(Particle.ELECTRIC_SPARK, at, 12, 0.3, 0.3, 0.3, 0.15);
            ty.world.playSound(at, Sound.ENTITY_ZOMBIE_ATTACK_IRON_DOOR, 0.6f, 1.6f);
            alarm(k, p, owner);
        }
        k.zone = ty.rnd.nextInt(Pick.LENGTH - k.width + 1);
        if (k.hits < k.need) return;
        picks.remove(p.getUniqueId());
        if (door) {
            breakDoor(s, 60_000);
            Lang.msg(p, "rf.def.door.off.thief");
            if (owner != null) Lang.msg(owner, "rf.def.door.off.owner", Disguise.shown(p));
        } else {
            breakGate(s, 45_000);
            Lang.msg(p, "rf.gate.broken");
            if (owner != null) owner.showTitle(Title.title(Text.mm(Lang.t(owner, "rf.gate.broken.title")), Text.mm(Lang.t(owner, "rf.gate.broken.sub", Disguise.shown(p))),
                    Title.Times.times(Duration.ofMillis(100), Duration.ofSeconds(2), Duration.ofMillis(300))));
        }
        if (owner != null) owner.playSound(owner.getLocation(), Sound.BLOCK_BELL_USE, 1f, 0.8f);
    }

    private static boolean in(Pick k, int cell) {
        return cell >= k.zone && cell < k.zone + k.width;
    }

    /** The owner hears of the break-in, once per attempt. */
    private void alarm(Pick k, Player thief, Player owner) {
        if (k.told || owner == null) return;
        k.told = true;
        Lang.msg(owner, k.door ? "rf.def.door.attack" : "rf.gate.attack", Disguise.shown(thief));
        owner.playSound(owner.getLocation(), Sound.BLOCK_NOTE_BLOCK_PLING, 1f, 0.6f);
    }

    /** Every 2 ticks: the marks run; whoever walks away or waits too long has to start again. */
    private void picking() {
        if (picks.isEmpty()) return;
        long now = System.currentTimeMillis();
        for (UUID u : new ArrayList<>(picks.keySet())) {
            Pick k = picks.get(u);
            Player p = Bukkit.getPlayer(u);
            double[] at = k.door ? PANEL : GATE_PANEL;
            boolean here = p != null && k.site.active && fair(p) && (k.door ? doorOn(k.site) : gateLocked(k.site))
                    && Math.hypot(p.getLocation().getX() - k.site.ox() - at[0], p.getLocation().getZ() - k.site.oz() - at[1]) < 5.5;
            if (!here || now > k.until) {
                picks.remove(u);
                if (p != null && ty.isTycoon(p.getWorld())) p.sendActionBar(Text.mm(Lang.t(p, "rf.pick.stop")));
                continue;
            }
            k.before = k.at;
            k.at += k.dir;
            if (k.at <= 0) k.dir = 1;
            else if (k.at >= Pick.LENGTH - 1) k.dir = -1;
            StringBuilder bar = new StringBuilder();
            for (int i = 0; i < Pick.LENGTH; i++) bar.append(i == k.at ? "<white>█" : in(k, i) ? "<green>■" : "<dark_gray>■");
            p.sendActionBar(Text.mm(Lang.t(p, "rf.pick.bar", bar.toString(), k.hits, k.need)));
        }
    }

    /** The gate stands open for a while (broken by a thief or by the server's robbers). */
    void breakGate(Tycoon.Site s, long ms) {
        gateOpen.put(s.tag(), System.currentTimeMillis() + ms);
        ty.world.playSound(new Location(ty.world, s.ox() + 48, Tycoon.Y + 2, s.oz() + 95), Sound.BLOCK_IRON_DOOR_OPEN, 1f, 0.7f);
    }

    /** The electric door is down for a while. */
    void breakDoor(Tycoon.Site s, long ms) {
        doorOff.put(s.tag(), System.currentTimeMillis() + ms);
        ty.world.playSound(new Location(ty.world, s.ox() + PANEL[0], Tycoon.Y + 2, s.oz() + PANEL[1]), Sound.BLOCK_BEACON_DEACTIVATE, 1f, 0.8f);
    }

    // ---------------------------------------------------------------- defences

    boolean doorOn(Tycoon.Site s) {
        return s.has("edoor") && !s.outage && doorOff.getOrDefault(s.tag(), 0L) < System.currentTimeMillis();
    }

    /** The models of a defence (on joining and after buying it). */
    void spawn(Tycoon.Site s, String id) {
        switch (id) {
            case "wire" -> {
                for (long c : WIRE) {
                    int x = (int) (c / 1000), z = (int) (c % 1000);
                    ty.model(s, "rf_wire", x + 0.5, Tycoon.Y + 1, z + 0.5, x == 79 ? 90f : 0f, 1f);
                }
            }
            case "edoor" -> {
                ty.model(s, "rf_panel", PANEL[0], Tycoon.Y + 1, PANEL[1], 0, 1.1f);
                doorWall.put(s.tag(), wall(s, 40, 60.45, 16, 8, "minecraft:light_blue_stained_glass"));
                wallUp.remove("d" + s.tag());
                ty.hitbox(s, PANEL[0], Tycoon.Y + 1, PANEL[1], 1f, 1.6f, "rf_door_panel");
                ty.label(s, PANEL[0], Tycoon.Y + 2.9, PANEL[1], Lang.t(Lang.Language.CS, "rf.def.panel") + "\n" + Lang.t(Lang.Language.EN, "rf.def.panel"), 0.5f);
            }
            case "traps" -> {
                for (int[] t : TRAPS) ty.model(s, "rf_trap", t[0] + 0.5, Tycoon.Y + 1, t[1] + 0.5, 0, 1f);
            }
            default -> {}
        }
    }

    /** The door's control panel: intruders wreck it (the door is down for a minute), the owner switches it back on. */
    void panel(Player p, Tycoon.Site s) {
        if (!s.has("edoor")) return;
        if (ty.gangs.ally(s.owner.id, p.getUniqueId())) {
            if (!doorOn(s)) {
                doorOff.remove(s.tag());
                Lang.msg(p, "rf.def.door.on");
                p.playSound(p.getLocation(), Sound.BLOCK_BEACON_ACTIVATE, 0.8f, 1.6f);
            } else {
                doorOff.put(s.tag(), Long.MAX_VALUE);
                Lang.msg(p, "rf.def.door.off.self");
                p.playSound(p.getLocation(), Sound.BLOCK_BEACON_DEACTIVATE, 0.8f, 1.2f);
            }
            return;
        }
        if (doorOn(s)) pick(p, s, true);
    }

    /** What the wire and the traps do to one of the server's robbers standing there (the damage; it also slows them). */
    double defences(Tycoon.Site s, LivingEntity m) {
        Location l = m.getLocation();
        double x = l.getX() - s.ox(), z = l.getZ() - s.oz(), hurt = 0;
        long now = System.currentTimeMillis();
        if (s.has("wire") && WIRE.contains(cell((int) Math.floor(x), (int) Math.floor(z))) && now - lastHurt.getOrDefault(m.getUniqueId(), 0L) > 1000) {
            lastHurt.put(m.getUniqueId(), now);
            m.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, 40, 1, true, false));
            ty.world.playSound(l, Sound.BLOCK_SWEET_BERRY_BUSH_BREAK, 0.8f, 0.7f);
            hurt += 2.5;
        }
        if (s.has("traps")) for (int i = 0; i < TRAPS.length; i++) {
            String key = s.tag() + ":" + i;
            // they are only looked at a few times a second: near enough counts
            if (Math.hypot(TRAPS[i][0] + 0.5 - x, TRAPS[i][1] + 0.5 - z) > 1.2 || trapReady.getOrDefault(key, 0L) > now) continue;
            trapReady.put(key, now + 30_000);
            ty.world.spawnParticle(Particle.EXPLOSION, l, 2, 0.3, 0.2, 0.3, 0);
            ty.world.playSound(l, Sound.ENTITY_GENERIC_EXPLODE, 0.7f, 1.3f);
            m.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, 60, 3, true, false));
            hurt += 8;
        }
        return hurt;
    }

    /** A robber is gone: nothing about them is kept. */
    void forget(UUID mob) {
        lastHurt.remove(mob);
    }

    /** Intruders walking into wire, the electric door or a trap. */
    @EventHandler(ignoreCancelled = true)
    public void onMove(PlayerMoveEvent e) {
        if (!e.hasChangedBlock()) return;
        Player p = e.getPlayer();
        if (!ty.isTycoon(p.getWorld()) || p.getGameMode() == GameMode.SPECTATOR || p.getGameMode() == GameMode.CREATIVE || ty.tutorial.playing(p)) return;
        Tycoon.Site s = ty.siteAt(e.getTo());
        if (s == null || !s.active || ty.gangs.ally(s.owner.id, p.getUniqueId())) return;
        int x = e.getTo().getBlockX() - s.ox(), z = e.getTo().getBlockZ() - s.oz();
        long c = cell(x, z);
        long now = System.currentTimeMillis();
        // wire and traps lie on the ground, the door ends under the hall's roof
        double up = e.getTo().getY() - Tycoon.Y - 1;
        if (GATE.contains(c) && gateLocked(s)) {
            e.setTo(new Location(ty.world, s.ox() + x + 0.5, Tycoon.Y + 1, s.oz() + Tycoon.PLOT + 1.5, 0f, 0f));
            p.setVelocity(new Vector(0, 0.2, 0.5));
            p.playSound(p.getLocation(), Sound.BLOCK_IRON_DOOR_CLOSE, 0.6f, 1.2f);
            p.sendActionBar(Text.mm(Lang.t(p, "rf.gate.closed")));
            return;
        }
        if (s.has("edoor") && up < 8 && DOOR.contains(c) && doorOn(s)) {
            Location out = new Location(ty.world, s.ox() + x + 0.5, Tycoon.Y + 1, s.oz() + 62.5, 0f, 0f);
            e.setTo(out);
            p.setVelocity(new Vector(0, 0.35, 0.9));
            ty.world.spawnParticle(Particle.ELECTRIC_SPARK, p.getLocation().add(0, 1, 0), 25, 0.4, 0.6, 0.4, 0.2);
            Sfx.at(p.getLocation(), Sfx.F_ZAP, 1f, 1f);
            hurt(p, 4);
            p.sendActionBar(Text.mm(Lang.t(p, "rf.def.door.zap")));
            return;
        }
        if (up >= 1) return;
        if (s.has("wire") && WIRE.contains(c) && now - lastHurt.getOrDefault(p.getUniqueId(), 0L) > 500) {
            lastHurt.put(p.getUniqueId(), now);
            p.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, 40, 2, true, false));
            ty.world.playSound(p.getLocation(), Sound.BLOCK_SWEET_BERRY_BUSH_BREAK, 0.8f, 0.7f);
            ty.world.spawnParticle(Particle.CRIT, p.getLocation().add(0, 0.5, 0), 6, 0.3, 0.2, 0.3, 0.05);
            hurt(p, 2.5);
            p.sendActionBar(Text.mm(Lang.t(p, "rf.def.wire")));
        }
        if (s.has("traps")) for (int i = 0; i < TRAPS.length; i++) {
            if (TRAPS[i][0] != x || TRAPS[i][1] != z) continue;
            String key = s.tag() + ":" + i;
            if (trapReady.getOrDefault(key, 0L) > now) continue;
            trapReady.put(key, now + 30_000);
            Location at = p.getLocation();
            ty.world.spawnParticle(Particle.EXPLOSION, at, 2, 0.3, 0.2, 0.3, 0);
            ty.world.playSound(at, Sound.ENTITY_GENERIC_EXPLODE, 0.7f, 1.3f);
            p.setVelocity(new Vector(0, 0.7, 0));
            p.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, 60, 3, true, false));
            hurt(p, 8);
            p.sendActionBar(Text.mm(Lang.t(p, "rf.def.trap")));
            Player owner = Bukkit.getPlayer(s.owner.id);
            if (owner != null) Lang.msg(owner, "rf.def.trap.owner", Disguise.shown(p));
        }
    }
}
