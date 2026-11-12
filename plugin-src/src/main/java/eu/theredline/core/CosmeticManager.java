package eu.theredline.core;

import eu.theredline.core.Cosmetics.Cosmetic;
import eu.theredline.core.Cosmetics.Kind;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.FireworkEffect;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.Ageable;
import org.bukkit.entity.Creeper;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Firework;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.entity.Snowball;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.ProjectileHitEvent;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.FireworkMeta;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.LeatherArmorMeta;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Vector;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

/** Hats, boots, capes and wings, morphs, particle trails and gadgets in the lobby. */
public final class CosmeticManager implements Listener {
    private static final List<Color> PARTY = List.of(Color.RED, Color.ORANGE, Color.YELLOW, Color.LIME, Color.AQUA, Color.FUCHSIA, Color.WHITE);
    private static final Material[] PAINT = {Material.RED_WOOL, Material.ORANGE_WOOL, Material.YELLOW_WOOL, Material.LIME_WOOL,
            Material.LIGHT_BLUE_WOOL, Material.BLUE_WOOL, Material.PURPLE_WOOL, Material.MAGENTA_WOOL, Material.PINK_WOOL};
    private final RedlineCore plugin;
    private final Map<UUID, Long> cooldowns = new HashMap<>();
    private final Map<UUID, LivingEntity> morphs = new HashMap<>();
    private final Map<UUID, Location> lastPos = new HashMap<>();
    private long tick;

    public CosmeticManager(RedlineCore plugin) {
        this.plugin = plugin;
    }

    public void start() {
        Bukkit.getScheduler().runTaskTimer(plugin, this::trails, 2L, 2L);
        Bukkit.getScheduler().runTaskTimer(plugin, this::followMorphs, 1L, 1L);
    }

    private static Color hue(double h) {
        java.awt.Color c = java.awt.Color.getHSBColor((float) (h - Math.floor(h)), 0.85f, 1f);
        return Color.fromRGB(c.getRed(), c.getGreen(), c.getBlue());
    }

    // ---------------------------------------------------------------- items

    /** Menu icon / worn item. 3D hats use their model when the viewer has the resource pack. */
    public ItemStack displayItem(Player viewer, Cosmetic c) {
        Lang.Language l = Lang.of(viewer);
        ItemStack it = Items.make(c.hasModel() && plugin.pack().hasPack(viewer) ? Material.PAPER : c.icon(),
                c.coloredName(l), c.rarity().tag(l) + " " + c.kindLabel(l), "<dark_gray>" + c.desc(l));
        if ((c.hasModel() || WearArt.has(c.id())) && plugin.pack().hasPack(viewer)) {
            it = it.withType(Material.PAPER);
            model(it, c.id());
        }
        if (c.kind() == Kind.BOOTS) dye(it, c, 0);
        if (c.kind() == Kind.BADGE && plugin.pack().hasPack(viewer)) {
            // the badge itself in front of the name
            ItemMeta m = it.getItemMeta();
            m.displayName(Text.item("<white>" + NameBadges.glyph(c.id()) + "</white> " + c.coloredName(l)));
            it.setItemMeta(m);
        }
        return it;
    }

    private static void model(ItemStack it, String id) {
        ItemMeta m = it.getItemMeta();
        m.setItemModel(new NamespacedKey("rlgmng", id));
        it.setItemMeta(m);
    }

    /** Worn through the equippable component: the pack's equipment asset of the same id draws it. */
    @SuppressWarnings("UnstableApiUsage")
    private static ItemStack wear(String id, org.bukkit.inventory.EquipmentSlot slot, String name) {
        ItemStack it = Items.make(Material.PAPER, name);
        model(it, id);
        it.setData(io.papermc.paper.datacomponent.DataComponentTypes.EQUIPPABLE,
                io.papermc.paper.datacomponent.item.Equippable.equippable(slot).assetId(net.kyori.adventure.key.Key.key("rlgmng", id))
                        .dispensable(false).swappable(false).damageOnHurt(false).equipOnInteract(false).build());
        return it;
    }

    private static void dye(ItemStack it, Cosmetic c, double phase) {
        if (!(it.getItemMeta() instanceof LeatherArmorMeta lm)) return;
        String col = c.extra().split("\\|")[0];
        lm.setColor(col.equals("rainbow") ? hue(phase) : col.equals("candycane") ? (((int) (phase * 20)) % 2 == 0 ? Color.fromRGB(0xD0101C) : Color.WHITE)
                : Color.fromRGB(Integer.parseInt(col, 16)));
        it.setItemMeta(lm);
    }

    public ItemStack gadgetItem(Player p, Cosmetic c) {
        Lang.Language l = Lang.of(p);
        return Items.tag(Items.make(c.icon(), c.coloredName(l) + " " + Lang.t(p, "word.rightclick"), "<gray>" + c.desc(l)), "gadget");
    }

    /** Players whose cosmetics are off because their game is about to start (or running). Their choice stays saved. */
    private final java.util.Set<java.util.UUID> off = new java.util.HashSet<>();

    /** Turned into a mob right now (the cape stays off then). */
    public boolean morphed(Player p) {
        return morphs.containsKey(p.getUniqueId());
    }

    public boolean isOff(Player p) {
        return off.contains(p.getUniqueId());
    }

    /** Takes everything off (hat, boots, morph, the wardrobe item) without forgetting what was chosen. */
    public void turnOff(Player p) {
        if (!off.add(p.getUniqueId())) return;
        var inv = p.getInventory();
        if ("hat".equals(Items.tag(inv.getHelmet()))) inv.setHelmet(null);
        if ("boots".equals(Items.tag(inv.getBoots()))) inv.setBoots(null);
        if ("cape".equals(Items.tag(inv.getChestplate()))) inv.setChestplate(null);
        for (int i = 0; i < inv.getSize(); i++) {
            String t = Items.tag(inv.getItem(i));
            if ("wardrobe".equals(t) || "gadget".equals(t)) inv.setItem(i, null);
        }
        if (p.getOpenInventory().getTopInventory().getHolder() instanceof Menu) p.closeInventory();
        stopMorph(p);
    }

    /**
     * A stale "off" goes: the cosmetics are only off while the player plays (or their round starts in
     * a few seconds). Leaving a game some other way used to leave them off for good - the wardrobe then
     * showed the choice as equipped but nothing was put on.
     */
    public void heal(Player p) {
        if (isOff(p) && !plugin.busy(p) && !plugin.gameLobby().startingSoon(p)) off.remove(p.getUniqueId());
    }

    /** Cosmetics are allowed again (the caller puts them back on). */
    public void turnOn(Player p) {
        off.remove(p.getUniqueId());
    }

    /** Where the wardrobe opens besides the hub: the game lobby, the casino and the Duels lobby, until the game starts. */
    public boolean wardrobeHere(Player p) {
        if (isOff(p)) return false;
        if (plugin.casino().isCasino(p.getWorld()) && !plugin.busy(p)) return true;
        if (plugin.lobby().isLobby(p.getWorld()) && plugin.gameLobby().inside(p.getLocation())) return true;
        return plugin.duels().isWorld(p.getWorld()) && !plugin.duels().fighting(p);
    }

    /** Put on everything the player has equipped (lobby, game lobby, Duels lobby). */
    public void applyAll(Player p) {
        heal(p);
        if (isOff(p)) return;
        PlayerData d = plugin.data(p);
        // no morphs in the casino (the seats, tables and machines there want the player's own body): the hat and the rest instead
        Cosmetic morph = plugin.casino().isCasino(p.getWorld()) ? null : Cosmetics.byId(d.morph);
        Cosmetic hat = Cosmetics.byId(d.hat);
        // a morph hides the player, so a hat would float in the air
        if (hat != null && morph == null) {
            ItemStack it = new ItemStack(hat.hasModel() ? Material.PAPER : hat.icon());
            if (hat.hasModel()) model(it, hat.id());
            put(p, org.bukkit.inventory.EquipmentSlot.HEAD, Items.tag(it, "hat"));
        } else {
            put(p, org.bukkit.inventory.EquipmentSlot.HEAD, null);
        }
        Cosmetic boots = Cosmetics.byId(d.boots);
        if (boots != null && morph == null) {
            ItemStack it;
            if (plugin.pack().hasPack(p) && WearArt.has(boots.id())) {
                it = wear(boots.id(), org.bukkit.inventory.EquipmentSlot.FEET, boots.coloredName(Lang.of(p)));
            } else {
                it = Items.make(Material.LEATHER_BOOTS, boots.coloredName(Lang.of(p)));
                dye(it, boots, tick * 0.01);
                if (boots.rarity().ordinal() >= Cosmetics.Rarity.EPIC.ordinal()) Items.glow(it);
            }
            put(p, org.bukkit.inventory.EquipmentSlot.FEET, Items.tag(Items.unbreakable(it), "boots"));
        } else {
            put(p, org.bukkit.inventory.EquipmentSlot.FEET, null);
        }
        Cosmetic cape = Cosmetics.byId(d.cape);
        // capes and wings are worn in the chest slot (the elytra layer): they really sit on the player
        if (cape != null && morph == null && plugin.pack().hasPack(p)) {
            put(p, org.bukkit.inventory.EquipmentSlot.CHEST, Items.tag(wear(cape.id(), org.bukkit.inventory.EquipmentSlot.CHEST, cape.coloredName(Lang.of(p))), "cape"));
        } else if (p.getInventory().getChestplate() == null || "cape".equals(Items.tag(p.getInventory().getChestplate()))) {
            put(p, org.bukkit.inventory.EquipmentSlot.CHEST, null);
        }
        if (morph != null) startMorph(p, morph);
        else stopMorph(p);
    }

    /** Sets an armour slot only when it changes, so the other worn pieces are not sent again for nothing. */
    private static void put(Player p, org.bukkit.inventory.EquipmentSlot slot, ItemStack it) {
        ItemStack now = p.getInventory().getItem(slot);
        boolean empty = it == null || it.getType().isAir(), wasEmpty = now == null || now.getType().isAir();
        if (empty && wasEmpty || !empty && !wasEmpty && now.isSimilar(it)) return;
        p.getInventory().setItem(slot, it);
    }

    // ---------------------------------------------------------------- morphs

    private void startMorph(Player p, Cosmetic c) {
        LivingEntity old = morphs.get(p.getUniqueId());
        if (old != null && old.isValid() && old.getType().name().equals(c.extra())) {
            p.addPotionEffect(new PotionEffect(PotionEffectType.INVISIBILITY, PotionEffect.INFINITE_DURATION, 0, false, false));
            return;
        }
        stopMorph(p);
        EntityType type = EntityType.valueOf(c.extra());
        Entity e = p.getWorld().spawnEntity(p.getLocation(), type);
        if (!(e instanceof LivingEntity mob)) {
            e.remove();
            return;
        }
        mob.setAI(false);
        mob.setGravity(false);
        mob.setSilent(true);
        mob.setInvulnerable(true);
        mob.setCollidable(false);
        mob.setPersistent(false);
        mob.setRemoveWhenFarAway(false);
        mob.addScoreboardTag("rl_morph");
        if (mob instanceof Ageable a) a.setAdult();
        if (mob instanceof org.bukkit.entity.Sheep) mob.customName(net.kyori.adventure.text.Component.text("jeb_"));
        if (mob instanceof org.bukkit.entity.Sheep) mob.setCustomNameVisible(false);
        if (mob instanceof Creeper cr) cr.setPowered(true);
        // the player sees their own animal (in F5), except the tall ones: their body would be round the player's
        // eyes, and the game would then send every click into it (no compass, no NPCs, no crate)
        // the player sees their own animal (in F5), except the tall ones: from the first person their body would fill
        // the view, and the server can't tell which view the player uses
        if (mob.getHeight() >= 1.55) p.hideEntity(plugin, mob);
        p.addPotionEffect(new PotionEffect(PotionEffectType.INVISIBILITY, PotionEffect.INFINITE_DURATION, 0, false, false));
        morphs.put(p.getUniqueId(), mob);
        noPush(mob);
    }

    public void stopMorph(Player p) {
        LivingEntity mob = morphs.remove(p.getUniqueId());
        if (mob != null) mob.remove();
        // even when the animal is already gone, the morph's endless invisibility must not stay on the player
        clearMorphInvisibility(p);
    }

    /** The morph's invisibility (endless, without particles): taken off; a potion from a game is left alone. */
    public static void clearMorphInvisibility(Player p) {
        PotionEffect inv = p.getPotionEffect(PotionEffectType.INVISIBILITY);
        if (inv != null && inv.isInfinite()) p.removePotionEffect(PotionEffectType.INVISIBILITY);
    }

    /**
     * The animal stands right where its player stands. The server has collisions off for it, but the players' game
     * doesn't know that and kept pushing the player away from it (sliding, never standing still): a team on every
     * player's scoreboard says "no collisions" for these animals.
     */
    private static final String NO_PUSH = "rl_morph_nopush";

    private void noPush(LivingEntity mob) {
        for (Player v : Bukkit.getOnlinePlayers()) noPush(v, mob);
    }

    private static void noPush(Player viewer, LivingEntity mob) {
        org.bukkit.scoreboard.Scoreboard sb = Sidebar.board(viewer);
        org.bukkit.scoreboard.Team t = sb.getTeam(NO_PUSH);
        if (t == null) {
            t = sb.registerNewTeam(NO_PUSH);
            t.setOption(org.bukkit.scoreboard.Team.Option.COLLISION_RULE, org.bukkit.scoreboard.Team.OptionStatus.NEVER);
        }
        String entry = mob.getUniqueId().toString();
        if (!t.hasEntry(entry)) t.addEntry(entry);
    }

    private int followTicks;

    private void followMorphs() {
        // players who joined later (or changed scoreboards) learn about the animals too
        if (++followTicks % 40 == 0) for (LivingEntity mob : morphs.values()) if (mob.isValid()) noPush(mob);
        for (var it = morphs.entrySet().iterator(); it.hasNext(); ) {
            var en = it.next();
            Player p = Bukkit.getPlayer(en.getKey());
            LivingEntity mob = en.getValue();
            if (p == null || !mob.isValid() || !p.getWorld().equals(mob.getWorld())) {
                mob.remove();
                it.remove();
                // the player went to another world: they were left invisible for good
                if (p != null) clearMorphInvisibility(p);
                continue;
            }
            // moved only when the player moved or turned: a teleport every tick made it slide and twitch standing still
            Location l = p.getLocation(), m = mob.getLocation();
            boolean moved = l.distanceSquared(m) > 0.0004, turned = Math.abs(l.getYaw() - m.getYaw()) > 0.5 || Math.abs(l.getPitch() - m.getPitch()) > 0.5;
            if (moved || turned) mob.teleport(l);
            // the body faces where the player faces (it would otherwise swing round by itself)
            if (Math.abs(mob.getBodyYaw() - l.getYaw()) > 0.5) mob.setBodyYaw(l.getYaw());
        }
    }

    /** A click on your own animal (it is round you when you look down) counts as a click into the air. */
    @EventHandler(priority = org.bukkit.event.EventPriority.LOWEST)
    public void onClickOwnMorph(org.bukkit.event.player.PlayerInteractEntityEvent e) {
        LivingEntity mob = morphs.get(e.getPlayer().getUniqueId());
        if (mob == null || !mob.equals(e.getRightClicked())) return;
        e.setCancelled(true);
        if (e.getHand() != org.bukkit.inventory.EquipmentSlot.HAND) return;
        Player p = e.getPlayer();
        // the click goes on to whatever is behind the animal: an NPC or another entity, a block (the crate), or the air
        Location eye = p.getEyeLocation();
        var hit = p.getWorld().rayTraceEntities(eye, eye.getDirection(), 4.5, 0.2, x -> !x.equals(mob) && !x.equals(p));
        var block = p.getWorld().rayTraceBlocks(eye, eye.getDirection(), 5);
        double toEntity = hit == null ? Double.MAX_VALUE : hit.getHitPosition().distanceSquared(eye.toVector());
        double toBlock = block == null || block.getHitBlock() == null ? Double.MAX_VALUE : block.getHitPosition().distanceSquared(eye.toVector());
        if (hit != null && hit.getHitEntity() != null && toEntity <= toBlock)
            Bukkit.getPluginManager().callEvent(new org.bukkit.event.player.PlayerInteractEntityEvent(p, hit.getHitEntity(), org.bukkit.inventory.EquipmentSlot.HAND));
        else if (block != null && block.getHitBlock() != null)
            Bukkit.getPluginManager().callEvent(new org.bukkit.event.player.PlayerInteractEvent(p, org.bukkit.event.block.Action.RIGHT_CLICK_BLOCK,
                    p.getInventory().getItemInMainHand(), block.getHitBlock(), block.getHitBlockFace() == null ? org.bukkit.block.BlockFace.UP : block.getHitBlockFace(), org.bukkit.inventory.EquipmentSlot.HAND));
        else
            Bukkit.getPluginManager().callEvent(new org.bukkit.event.player.PlayerInteractEvent(p, org.bukkit.event.block.Action.RIGHT_CLICK_AIR,
                    p.getInventory().getItemInMainHand(), null, org.bukkit.block.BlockFace.SELF, org.bukkit.inventory.EquipmentSlot.HAND));
    }

    /** Hitting your own animal (it is round you): nothing happens to it. */
    @EventHandler(priority = org.bukkit.event.EventPriority.LOWEST)
    public void onHitOwnMorph(org.bukkit.event.entity.EntityDamageByEntityEvent e) {
        if (!(e.getDamager() instanceof Player p)) return;
        LivingEntity mob = morphs.get(p.getUniqueId());
        if (mob != null && mob.equals(e.getEntity())) e.setCancelled(true);
    }

    @EventHandler
    public void onWorldChange(PlayerChangedWorldEvent e) {
        stopMorph(e.getPlayer());
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        stopMorph(e.getPlayer());
        off.remove(e.getPlayer().getUniqueId());
        lastPos.remove(e.getPlayer().getUniqueId());
        feet.remove(e.getPlayer().getUniqueId());
    }

    public void removeAllMorphs() {
        for (LivingEntity m : morphs.values()) m.remove();
        morphs.clear();
    }

    // ---------------------------------------------------------------- trails & boots

    private void trails() {
        tick++;
        List<Player> who = new java.util.ArrayList<>(plugin.lobby().world().getPlayers());
        World duels = plugin.duels().world();
        if (duels != null) for (Player p : duels.getPlayers()) if (!plugin.duels().fighting(p)) who.add(p);
        for (Player p : Bukkit.getOnlinePlayers()) if (plugin.casino().isCasino(p.getWorld())) who.add(p);
        for (Player p : who) {
            if (p.getGameMode() == org.bukkit.GameMode.SPECTATOR || isOff(p)) continue;
            PlayerData d = plugin.data(p);
            try {
                if (d.trail != null) trail(p, d.trail);
                if (d.boots != null) boots(p, Cosmetics.byId(d.boots));
                if (d.cape != null && !morphs.containsKey(p.getUniqueId())) wings(p, d.cape);
            } catch (RuntimeException ignored) {
                // a particle that needs data we didn't give: skip silently
            }
        }
    }

    private void trail(Player p, String id) {
        Location l = p.getLocation();
        World w = p.getWorld();
        switch (id) {
            case "hearts" -> { if (tick % 4 == 0) w.spawnParticle(Particle.HEART, l.clone().add(0, 2.2, 0), 1, .3, .1, .3, 0); }
            case "notes" -> { if (tick % 3 == 0) w.spawnParticle(Particle.NOTE, l.clone().add(0, 2.2, 0), 1, .4, .1, .4, 1); }
            case "sparkles" -> w.spawnParticle(Particle.HAPPY_VILLAGER, l.clone().add(0, .2, 0), 2, .3, .05, .3, 0);
            case "flames" -> w.spawnParticle(Particle.FLAME, l.clone().add(0, .1, 0), 2, .15, .02, .15, .01);
            case "cherry" -> w.spawnParticle(Particle.CHERRY_LEAVES, l.clone().add(0, 2.1, 0), 1, .4, .2, .4, 0);
            case "fireflies" -> { if (tick % 2 == 0) w.spawnParticle(Particle.FIREFLY, l.clone().add(0, 1, 0), 1, .7, .6, .7, 0); }
            case "snowflakes" -> w.spawnParticle(Particle.SNOWFLAKE, l.clone().add(0, 2.3, 0), 2, .4, .1, .4, .01);
            case "soul_flames" -> w.spawnParticle(Particle.SOUL_FIRE_FLAME, l.clone().add(0, .1, 0), 2, .15, .02, .15, .01);
            case "enchanted" -> w.spawnParticle(Particle.ENCHANT, l.clone().add(0, 1, 0), 6, .4, .6, .4, .5);
            case "sculk_souls" -> { if (tick % 3 == 0) w.spawnParticle(Particle.SCULK_SOUL, l.clone().add(0, .3, 0), 1, .3, .1, .3, .02); }
            case "totem" -> w.spawnParticle(Particle.TOTEM_OF_UNDYING, l.clone().add(0, 1, 0), 3, .3, .5, .3, .05);
            case "redline" -> {
                Particle.DustOptions red = new Particle.DustOptions(Color.fromRGB(230, 25, 40), 1.1f);
                for (int i = 0; i < 2; i++) {
                    double a = tick * 0.35 + i * Math.PI;
                    w.spawnParticle(Particle.DUST, l.clone().add(Math.cos(a) * .8, 1.0 + Math.sin(tick * 0.1) * .4, Math.sin(a) * .8), 1, 0, 0, 0, 0, red);
                }
                w.spawnParticle(Particle.DUST, l.clone().add(0, .1, 0), 2, .2, .02, .2, 0, red);
            }
            case "xmas_lights" -> {
                Color[] bulbs = {Color.fromRGB(0xE8202A), Color.fromRGB(0x2ECC40), Color.fromRGB(0xFFD23F), Color.fromRGB(0x3A86FF)};
                for (int i = 0; i < 8; i++) {
                    double a = tick * 0.12 + i * Math.PI / 4;
                    boolean lit = ((tick / 4) + i) % 3 != 0;
                    if (lit) w.spawnParticle(Particle.DUST, l.clone().add(Math.cos(a) * .75, 1.1 + Math.sin(a * 2) * .12, Math.sin(a) * .75), 1, 0, 0, 0, 0,
                            new Particle.DustOptions(bulbs[i % bulbs.length], 0.9f));
                }
            }
            case "candy_swirl" -> {
                for (int i = 0; i < 2; i++) {
                    double a = tick * 0.4 + i * Math.PI, y = (tick % 20) / 10.0;
                    w.spawnParticle(Particle.DUST, l.clone().add(Math.cos(a) * .55, y, Math.sin(a) * .55), 1, 0, 0, 0, 0,
                            new Particle.DustOptions(i == 0 ? Color.fromRGB(0xD0101C) : Color.WHITE, 1.2f));
                }
            }
            case "aurora" -> {
                for (int i = 0; i < 5; i++) {
                    double x = (i - 2) * 0.35, wave = Math.sin(tick * 0.15 + i * 0.9) * 0.25;
                    double yaw = Math.toRadians(l.getYaw());
                    double bx = Math.cos(yaw) * x, bz = Math.sin(yaw) * x;
                    Color c = i % 2 == 0 ? Color.fromRGB(0x3CFFB0) : (i == 1 ? Color.fromRGB(0x58C7FF) : Color.fromRGB(0xB57CFF));
                    w.spawnParticle(Particle.DUST, l.clone().add(bx, 2.5 + wave, bz), 1, 0, 0, 0, 0, new Particle.DustOptions(c, 1.4f));
                }
                if (tick % 6 == 0) w.spawnParticle(Particle.END_ROD, l.clone().add(0, 2.6, 0), 1, .5, .1, .5, 0);
            }
            case "rainbow" -> {
                for (int i = 0; i < 3; i++) {
                    double a = tick * 0.3 + i * 2.1;
                    w.spawnParticle(Particle.DUST, l.clone().add(Math.cos(a) * .7, 0.2 + i * 0.6, Math.sin(a) * .7), 1, 0, 0, 0, 0,
                            new Particle.DustOptions(hue(tick * 0.02 + i * 0.33), 1.2f));
                }
            }
            default -> {}
        }
    }

    /** What a player's feet did lately: for footsteps in step with walking, jumps, landings and standing still. */
    private static final class Feet {
        double stride;
        boolean left, ground = true;
        int air, still;
    }

    private final Map<UUID, Feet> feet = new HashMap<>();

    /**
     * Boots react to what the player does: a print at every step (left and right foot in turn, closer together when
     * sprinting), a puff when jumping, a burst when landing (bigger after a longer fall), and a quiet touch while
     * standing still.
     */
    private void boots(Player p, Cosmetic c) {
        if (c == null || morphs.containsKey(p.getUniqueId())) return;
        Location now = p.getLocation();
        Location before = lastPos.put(p.getUniqueId(), now);
        if ((c.extra().startsWith("rainbow") || c.extra().startsWith("candycane")) && tick % 5 == 0) {
            ItemStack b = p.getInventory().getBoots();
            if (b != null && b.getType() == Material.LEATHER_BOOTS && "boots".equals(Items.tag(b))) {
                dye(b, c, tick * 0.01);
                p.getInventory().setBoots(b);
            }
        }
        if (before == null || !before.getWorld().equals(now.getWorld()) || before.distanceSquared(now) > 16) return;
        Feet f = feet.computeIfAbsent(p.getUniqueId(), k -> new Feet());
        double dx = now.getX() - before.getX(), dz = now.getZ() - before.getZ(), dy = now.getY() - before.getY();
        double moved = Math.sqrt(dx * dx + dz * dz);
        @SuppressWarnings("deprecation") boolean ground = p.isOnGround();
        String id = c.id();
        World w = p.getWorld();

        // jumping and landing
        if (f.ground && !ground && dy > 0.05) jumpFx(w, id, now);
        if (!f.ground && ground && f.air >= 3) landFx(w, id, now, Math.min(1.0, f.air / 12.0));
        f.air = ground ? 0 : f.air + 1;
        f.ground = ground;

        // a step: every 0.9 blocks walked (0.75 sprinting), on the left and the right foot in turn
        if (ground && moved > 0.02) {
            f.still = 0;
            f.stride += moved;
            double every = p.isSprinting() ? 0.75 : 0.9;
            if (f.stride >= every) {
                f.stride = 0;
                f.left = !f.left;
                double yaw = Math.toRadians(now.getYaw()), side = f.left ? 0.17 : -0.17;
                Location foot = now.clone().add(Math.cos(yaw) * side, 0.03, Math.sin(yaw) * side);
                stepFx(p, w, id, foot, p.isSprinting());
            }
        } else if (moved <= 0.02 && ground && ++f.still % 10 == 0) idleFx(w, id, now);
    }

    private void stepFx(Player p, World w, String id, Location at, boolean sprint) {
        int k = sprint ? 2 : 1;
        switch (id) {
            case "cloud_boots" -> w.spawnParticle(Particle.CLOUD, at, 2 * k, .08, .01, .08, .01);
            case "flame_boots" -> {
                w.spawnParticle(Particle.FLAME, at, 2 * k, .06, .01, .06, .01);
                if (sprint) w.spawnParticle(Particle.LAVA, at, 1, .05, 0, .05, 0);
            }
            case "frost_boots" -> {
                // a frosty print that stays on the ground for a moment
                w.spawnParticle(Particle.DUST, at, 4, .07, 0, .07, 0, new Particle.DustOptions(Color.fromRGB(0xD8F6FF), 1.3f));
                w.spawnParticle(Particle.SNOWFLAKE, at, k, .08, .02, .08, .01);
            }
            case "emerald_boots" -> {
                w.spawnParticle(Particle.HAPPY_VILLAGER, at, k, .1, .02, .1, 0);
                w.spawnParticle(Particle.WAX_ON, at, 1, .08, .02, .08, 0);
            }
            case "ender_boots" -> w.spawnParticle(Particle.PORTAL, at.clone().add(0, .2, 0), 6 * k, .1, .05, .1, .25);
            case "rainbow_boots" -> {
                w.spawnParticle(Particle.DUST, at, 3 * k, .08, .01, .08, 0, new Particle.DustOptions(hue(tick * 0.02), 1.4f));
                if (sprint) w.spawnParticle(Particle.DUST, at, 3, .15, .01, .15, 0, new Particle.DustOptions(hue(tick * 0.02 + 0.33), 1.1f));
            }
            case "santa_boots" -> {
                w.spawnParticle(Particle.SNOWFLAKE, at, 2 * k, .08, .02, .08, .01);
                w.playSound(at, org.bukkit.Sound.BLOCK_NOTE_BLOCK_CHIME, 0.12f, 1.6f + (float) Math.random() * 0.3f); // jingle bells
            }
            case "candy_cane_boots" -> w.spawnParticle(Particle.DUST, at, 3 * k, .08, .01, .08, 0,
                    new Particle.DustOptions(tick % 4 < 2 ? Color.fromRGB(0xD0101C) : Color.WHITE, 1.3f));
            case "rocket_boots" -> {
                w.spawnParticle(Particle.SMOKE, at, k, .05, .01, .05, .01);
                if (sprint) w.spawnParticle(Particle.SMALL_FLAME, at, 2, .05, .01, .05, .02);
            }
            case "slime_boots" -> {
                w.spawnParticle(Particle.ITEM_SLIME, at, 3 * k, .08, .02, .08, 0);
                if (sprint) w.playSound(at, org.bukkit.Sound.BLOCK_SLIME_BLOCK_STEP, 0.15f, 1.3f);
            }
            default -> {}
        }
    }

    private void jumpFx(World w, String id, Location at) {
        switch (id) {
            case "cloud_boots" -> ring(w, Particle.CLOUD, at, 0.45, 10, 0.02);
            case "flame_boots" -> w.spawnParticle(Particle.FLAME, at, 8, .2, .02, .2, .04);
            case "frost_boots" -> w.spawnParticle(Particle.SNOWFLAKE, at, 8, .2, .02, .2, .03);
            case "ender_boots" -> w.spawnParticle(Particle.REVERSE_PORTAL, at, 12, .2, .05, .2, .05);
            case "rocket_boots" -> {
                // lift-off
                w.spawnParticle(Particle.FLAME, at, 10, .12, .02, .12, .06);
                w.spawnParticle(Particle.LARGE_SMOKE, at, 4, .15, .02, .15, .02);
                w.playSound(at, org.bukkit.Sound.ENTITY_FIREWORK_ROCKET_LAUNCH, 0.3f, 1.4f);
            }
            case "slime_boots" -> w.playSound(at, org.bukkit.Sound.ENTITY_SLIME_JUMP_SMALL, 0.35f, 1.2f);
            case "rainbow_boots" -> { for (int i = 0; i < 6; i++) ringDust(w, at, 0.3 + i * 0.03, hue(i / 6.0), 1); }
            default -> {}
        }
    }

    private void landFx(World w, String id, Location at, double power) {
        int n = (int) (8 + power * 14);
        double r = 0.35 + power * 0.5;
        switch (id) {
            case "cloud_boots" -> ring(w, Particle.CLOUD, at, r, n, 0.03);
            case "flame_boots" -> ring(w, Particle.FLAME, at, r, n, 0.02);
            case "frost_boots" -> {
                w.spawnParticle(Particle.BLOCK, at, n, .3, .05, .3, 0, Material.ICE.createBlockData());
                ring(w, Particle.SNOWFLAKE, at, r, n / 2, 0.02);
            }
            case "emerald_boots" -> w.spawnParticle(Particle.ITEM, at.clone().add(0, .1, 0), n / 2, .2, .05, .2, .08, new ItemStack(Material.EMERALD));
            case "ender_boots" -> ring(w, Particle.REVERSE_PORTAL, at, r, n, 0.05);
            case "rainbow_boots" -> { for (int i = 0; i < 6; i++) ringDust(w, at, r * (0.5 + i * 0.12), hue(i / 6.0), 10); }
            case "santa_boots" -> w.spawnParticle(Particle.BLOCK, at, n, .3, .05, .3, 0, Material.SNOW_BLOCK.createBlockData());
            case "candy_cane_boots" -> {
                ringDust(w, at, r, Color.fromRGB(0xD0101C), n / 2);
                ringDust(w, at, r * 0.7, Color.WHITE, n / 2);
            }
            case "rocket_boots" -> w.spawnParticle(Particle.LARGE_SMOKE, at, 3 + (int) (power * 6), .25, .05, .25, .02);
            case "slime_boots" -> {
                w.spawnParticle(Particle.ITEM_SLIME, at, n, .3, .05, .3, 0);
                w.playSound(at, org.bukkit.Sound.ENTITY_SLIME_SQUISH_SMALL, 0.3f + (float) power * 0.3f, 1.1f);
            }
            default -> {}
        }
    }

    private void idleFx(World w, String id, Location at) {
        switch (id) {
            case "cloud_boots" -> w.spawnParticle(Particle.WHITE_ASH, at.clone().add(0, .2, 0), 3, .2, .1, .2, 0);
            case "flame_boots" -> w.spawnParticle(Particle.SMALL_FLAME, at, 1, .15, .02, .15, .005);
            case "frost_boots", "santa_boots" -> w.spawnParticle(Particle.SNOWFLAKE, at.clone().add(0, .3, 0), 1, .2, .1, .2, 0);
            case "emerald_boots" -> w.spawnParticle(Particle.WAX_ON, at.clone().add(0, .2, 0), 1, .2, .1, .2, 0);
            case "ender_boots" -> w.spawnParticle(Particle.PORTAL, at.clone().add(0, .3, 0), 4, .2, .1, .2, .2);
            case "rainbow_boots" -> w.spawnParticle(Particle.DUST, at.clone().add(0, .1, 0), 2, .2, .02, .2, 0, new Particle.DustOptions(hue(tick * 0.02), 1f));
            case "rocket_boots" -> w.spawnParticle(Particle.SMOKE, at, 1, .1, .01, .1, .005);
            case "slime_boots" -> w.spawnParticle(Particle.ITEM_SLIME, at, 1, .15, .01, .15, 0);
            default -> {}
        }
    }

    private static void ring(World w, Particle p, Location c, double r, int n, double speed) {
        for (int i = 0; i < n; i++) {
            double a = Math.PI * 2 * i / n;
            w.spawnParticle(p, c.clone().add(Math.cos(a) * r, 0.05, Math.sin(a) * r), 1, 0, 0, 0, speed);
        }
    }

    private static void ringDust(World w, Location c, double r, Color col, int n) {
        Particle.DustOptions d = new Particle.DustOptions(col, 1.2f);
        for (int i = 0; i < Math.max(1, n); i++) {
            double a = Math.PI * 2 * i / Math.max(1, n) + r * 3;
            w.spawnParticle(Particle.DUST, c.clone().add(Math.cos(a) * r, 0.05, Math.sin(a) * r), 1, 0, 0, 0, 0, d);
        }
    }

    /** A few wings leave a little something behind them. */
    private void wings(Player p, String id) {
        if (tick % 4 != 0) return;
        Location l = p.getLocation();
        Vector back = l.getDirection().setY(0).normalize().multiply(-0.45);
        Location at = l.clone().add(back).add(0, 1.2, 0);
        World w = p.getWorld();
        switch (id) {
            case "wings_phoenix" -> w.spawnParticle(Particle.FLAME, at, 1, .25, .3, .25, .005);
            case "wings_angel" -> { if (tick % 12 == 0) w.spawnParticle(Particle.END_ROD, at, 1, .3, .3, .3, .01); }
            case "wings_fairy" -> w.spawnParticle(Particle.DUST, at, 1, .3, .3, .3, 0, new Particle.DustOptions(Color.fromRGB(0xF7B6E0), 0.7f));
            case "wings_demon" -> { if (tick % 8 == 0) w.spawnParticle(Particle.SMOKE, at, 1, .25, .3, .25, .005); }
            default -> {}
        }
    }

    // ---------------------------------------------------------------- gadgets

    private static long cooldownOf(String id) {
        return switch (id) {
            case "thunder_wand" -> 8000;
            case "disco_ball", "black_hole" -> 20000;
            case "smoke_bomb", "rocket_ride", "boombox" -> 10000;
            case "kitty_cannon" -> 5000;
            default -> 3000;
        };
    }

    public void useGadget(Player p) {
        Cosmetic g = Cosmetics.byId(plugin.data(p).gadget);
        if (g == null) return;
        // no gadgets on a parkour run: a leap or a rocket would carry you to the top
        if (plugin.jumpRun().running(p) || plugin.parkour().inRun(p)) {
            p.sendActionBar(Text.mm(Lang.t(p, "gadget.noparkour")));
            return;
        }
        long now = System.currentTimeMillis();
        long ready = cooldowns.getOrDefault(p.getUniqueId(), 0L);
        if (now < ready) {
            p.sendActionBar(Text.mm(Lang.t(p, "gadget.recharging", String.format("%.1f", (ready - now) / 1000.0))));
            return;
        }
        cooldowns.put(p.getUniqueId(), now + Vip.gadgetCooldown(p, cooldownOf(g.id())));
        World w = p.getWorld();
        Vector dir = p.getLocation().getDirection();
        ThreadLocalRandom r = ThreadLocalRandom.current();
        switch (g.id()) {
            case "leap_feather" -> {
                p.setVelocity(dir.clone().multiply(1.3).setY(0.75));
                w.spawnParticle(Particle.CLOUD, p.getLocation(), 15, .3, .1, .3, .02);
                w.playSound(p.getLocation(), Sound.ENTITY_ENDER_DRAGON_FLAP, 0.6f, 1.6f);
            }
            case "party_popper" -> {
                Location at = p.getEyeLocation().add(dir.clone().multiply(1.2));
                w.spawnParticle(Particle.NOTE, at, 12, .6, .6, .6, 1);
                w.spawnParticle(Particle.FIREWORK, at, 30, .2, .2, .2, .15);
                w.playSound(at, Sound.ENTITY_FIREWORK_ROCKET_TWINKLE, 1f, 1.2f);
                w.playSound(at, Sound.BLOCK_NOTE_BLOCK_BELL, 1f, 1.6f);
            }
            case "snowball_blaster" -> {
                for (int i = 0; i < 3; i++) {
                    Snowball s = p.launchProjectile(Snowball.class);
                    s.setVelocity(dir.clone().add(new Vector(r.nextDouble(-.08, .08), r.nextDouble(-.05, .08), r.nextDouble(-.08, .08))).multiply(1.6));
                }
                w.playSound(p.getLocation(), Sound.ENTITY_SNOWBALL_THROW, 1f, 0.8f);
            }
            case "paint_blaster" -> {
                Snowball s = p.launchProjectile(Snowball.class);
                s.setVelocity(dir.clone().multiply(2));
                s.addScoreboardTag("rl_paint");
                s.setItem(new ItemStack(PAINT[r.nextInt(PAINT.length)]));
                w.playSound(p.getLocation(), Sound.ENTITY_SLIME_JUMP, 1f, 1.4f);
            }
            case "firework_launcher" -> w.spawn(p.getLocation().add(0, 1, 0), Firework.class, fw -> {
                FireworkMeta m = fw.getFireworkMeta();
                m.addEffect(FireworkEffect.builder()
                        .with(FireworkEffect.Type.values()[r.nextInt(FireworkEffect.Type.values().length)])
                        .withColor(PARTY.get(r.nextInt(PARTY.size())), PARTY.get(r.nextInt(PARTY.size())))
                        .withFade(Color.WHITE).trail(true).flicker(r.nextBoolean()).build());
                m.setPower(1);
                fw.setFireworkMeta(m);
            });
            case "jingle_bells" -> {
                // the first line of Jingle Bells on the bell
                float[] tune = {0.84f, 0.84f, 0.84f, 0, 0.84f, 0.84f, 0.84f, 0, 0.84f, 1.0f, 0.67f, 0.75f, 0.84f};
                for (int i = 0; i < tune.length; i++) {
                    if (tune[i] == 0) continue;
                    float pitch = tune[i];
                    Bukkit.getScheduler().runTaskLater(plugin, () -> {
                        if (!p.isOnline()) return;
                        w.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_BELL, 1f, pitch);
                        w.spawnParticle(Particle.NOTE, p.getLocation().add(0, 2.3, 0), 1, .3, .1, .3, 1);
                    }, i * 4L);
                }
            }
            case "present_cannon" -> {
                Snowball s = p.launchProjectile(Snowball.class);
                s.setVelocity(dir.clone().multiply(1.4).add(new Vector(0, 0.2, 0)));
                s.addScoreboardTag("rl_present");
                Material[] boxes = {Material.RED_SHULKER_BOX, Material.LIME_SHULKER_BOX, Material.WHITE_SHULKER_BOX, Material.YELLOW_SHULKER_BOX};
                s.setItem(new ItemStack(boxes[r.nextInt(boxes.length)]));
                w.playSound(p.getLocation(), Sound.ENTITY_CHICKEN_EGG, 1f, 0.6f);
            }
            case "thunder_wand" -> {
                Block b = p.getTargetBlockExact(40);
                Location at = b != null ? b.getLocation().add(.5, 1, .5) : p.getLocation().add(dir.clone().multiply(20));
                w.strikeLightningEffect(at);
                w.spawnParticle(Particle.ELECTRIC_SPARK, at, 40, .6, 1, .6, .2);
            }
            case "grappling_hook" -> {
                Block b = p.getTargetBlockExact(30);
                Location from = p.getEyeLocation();
                Vector pull = b != null ? b.getLocation().add(.5, 1, .5).toVector().subtract(p.getLocation().toVector()) : dir.clone().multiply(6);
                double len = pull.length();
                for (double t = 0; t < Math.min(len, 30); t += 0.5)
                    w.spawnParticle(Particle.CRIT, from.clone().add(pull.clone().normalize().multiply(t)), 1, 0, 0, 0, 0);
                p.setVelocity(pull.normalize().multiply(Math.min(2.4, 0.7 + len * 0.1)).add(new Vector(0, 0.35, 0)));
                w.playSound(p.getLocation(), Sound.ITEM_CROSSBOW_SHOOT, 1f, 1.4f);
                w.playSound(p.getLocation(), Sound.ENTITY_FISHING_BOBBER_RETRIEVE, 1f, 0.8f);
            }
            case "confetti_cannon" -> {
                Location at = p.getEyeLocation();
                for (int i = 0; i < 70; i++) {
                    Vector v = dir.clone().multiply(r.nextDouble(0.5, 4)).add(new Vector(r.nextDouble(-.6, .6), r.nextDouble(-.3, .8), r.nextDouble(-.6, .6)));
                    w.spawnParticle(Particle.DUST, at.clone().add(v), 1, 0, 0, 0, 0, new Particle.DustOptions(hue(r.nextDouble()), 1.1f));
                }
                w.playSound(at, Sound.ENTITY_FIREWORK_ROCKET_BLAST, 1f, 1.3f);
                w.playSound(at, Sound.ENTITY_PLAYER_LEVELUP, 0.5f, 2f);
            }
            case "boombox" -> {
                // a short groove: bass + pling, notes flying from the speaker
                float[] bass = {0.6f, 0, 0.6f, 0.8f, 0.6f, 0, 0.9f, 0.8f, 0.6f, 0, 0.6f, 0.8f, 0.6f, 0, 1.2f, 1.0f};
                float[] lead = {1.0f, 1.2f, 1.33f, 0, 1.5f, 1.33f, 1.2f, 0, 1.0f, 1.2f, 1.33f, 0, 1.78f, 1.5f, 1.33f, 1.2f};
                for (int i = 0; i < bass.length; i++) {
                    int k = i;
                    Bukkit.getScheduler().runTaskLater(plugin, () -> {
                        if (!p.isOnline()) return;
                        Location at = p.getLocation().add(0, 1.2, 0);
                        if (bass[k] > 0) w.playSound(at, Sound.BLOCK_NOTE_BLOCK_BASS, 1f, bass[k]);
                        if (lead[k] > 0) w.playSound(at, Sound.BLOCK_NOTE_BLOCK_PLING, 0.7f, lead[k]);
                        w.spawnParticle(Particle.NOTE, at.add(0, 1.1, 0), 2, .6, .3, .6, 1);
                    }, i * 3L);
                }
            }
            case "smoke_bomb" -> {
                Location at = p.getLocation().add(0, 1, 0);
                w.spawnParticle(Particle.CAMPFIRE_COSY_SMOKE, at, 40, .8, .6, .8, .02);
                w.spawnParticle(Particle.LARGE_SMOKE, at, 40, .9, .7, .9, .05);
                w.playSound(at, Sound.ENTITY_GENERIC_EXTINGUISH_FIRE, 1f, 0.6f);
                p.addPotionEffect(new PotionEffect(PotionEffectType.INVISIBILITY, 60, 0, false, false));
                p.addPotionEffect(new PotionEffect(PotionEffectType.SPEED, 60, 1, false, false));
            }
            case "kitty_cannon" -> {
                Location at = p.getEyeLocation().add(dir.clone().multiply(0.8));
                org.bukkit.entity.Cat cat = w.spawn(at, org.bukkit.entity.Cat.class, c -> {
                    c.setPersistent(false);
                    c.setInvulnerable(true);
                    c.setCollarColor(org.bukkit.DyeColor.values()[r.nextInt(16)]);
                    c.addScoreboardTag("rl_gadget");
                });
                cat.setVelocity(dir.clone().multiply(1.6).add(new Vector(0, 0.3, 0)));
                w.playSound(at, Sound.ENTITY_CAT_AMBIENT, 1f, 1.4f);
                Bukkit.getScheduler().runTaskLater(plugin, () -> {
                    if (!cat.isValid()) return;
                    Location boom = cat.getLocation().add(0, .4, 0);
                    w.spawnParticle(Particle.EXPLOSION, boom, 1);
                    w.spawnParticle(Particle.HEART, boom, 5, .4, .3, .4, 0);
                    w.playSound(boom, Sound.ENTITY_CAT_HISS, 1f, 1.2f);
                    w.playSound(boom, Sound.ENTITY_GENERIC_EXPLODE, 0.4f, 1.6f);
                    cat.remove();
                }, 22L);
            }
            case "disco_ball" -> {
                Location at = p.getLocation().add(0, 3.2, 0);
                org.bukkit.entity.ItemDisplay ball = w.spawn(at, org.bukkit.entity.ItemDisplay.class, d -> {
                    d.setItemStack(new ItemStack(Material.TINTED_GLASS));
                    d.setPersistent(false);
                    d.setInterpolationDuration(2);
                    d.setBrightness(new org.bukkit.entity.Display.Brightness(15, 15));
                });
                int[] t = {0};
                Bukkit.getScheduler().runTaskTimer(plugin, task -> {
                    if (t[0]++ >= 80 || !ball.isValid()) {
                        ball.remove();
                        task.cancel();
                        return;
                    }
                    float a = t[0] * 0.2f;
                    ball.setTransformation(new org.bukkit.util.Transformation(new org.joml.Vector3f(), new org.joml.AxisAngle4f(a, 0, 1, 0),
                            new org.joml.Vector3f(0.8f, 0.8f, 0.8f), new org.joml.AxisAngle4f()));
                    for (int i = 0; i < 4; i++) {
                        double ang = t[0] * 0.25 + i * Math.PI / 2, rad = 1.5 + Math.sin(t[0] * 0.1) * 0.5;
                        w.spawnParticle(Particle.DUST, at.clone().add(Math.cos(ang) * rad, -2.5 + (t[0] % 10) * 0.25, Math.sin(ang) * rad), 1, 0, 0, 0, 0,
                                new Particle.DustOptions(hue(t[0] * 0.03 + i * 0.25), 1.3f));
                    }
                    if (t[0] % 5 == 0) {
                        float[] chord = {1.0f, 1.26f, 1.5f, 1.26f};
                        w.playSound(at, Sound.BLOCK_NOTE_BLOCK_BIT, 0.6f, chord[(t[0] / 5) % chord.length]);
                        w.spawnParticle(Particle.NOTE, at, 1, .4, .2, .4, 1);
                    }
                }, 1L, 1L);
            }
            case "rocket_ride" -> {
                p.setVelocity(new Vector(0, 1.6, 0));
                w.playSound(p.getLocation(), Sound.ENTITY_FIREWORK_ROCKET_LAUNCH, 1f, 0.8f);
                int[] t = {0};
                Bukkit.getScheduler().runTaskTimer(plugin, task -> {
                    if (!p.isOnline() || t[0]++ >= 18) {
                        task.cancel();
                        if (p.isOnline()) {
                            Location top = p.getLocation().add(0, 1, 0);
                            w.spawnParticle(Particle.FIREWORK, top, 60, .3, .3, .3, .25);
                            w.playSound(top, Sound.ENTITY_FIREWORK_ROCKET_LARGE_BLAST, 1f, 1f);
                            p.addPotionEffect(new PotionEffect(PotionEffectType.SLOW_FALLING, 80, 0, false, false));
                        }
                        return;
                    }
                    Location feet = p.getLocation();
                    w.spawnParticle(Particle.FLAME, feet, 6, .15, .05, .15, .02);
                    w.spawnParticle(Particle.FIREWORK, feet, 3, .1, .05, .1, .05);
                }, 1L, 1L);
            }
            case "black_hole" -> {
                Block b = p.getTargetBlockExact(15);
                Location at = b != null ? b.getLocation().add(.5, 2, .5) : p.getEyeLocation().add(dir.clone().multiply(6));
                w.playSound(at, Sound.BLOCK_PORTAL_TRIGGER, 0.5f, 1.6f);
                int[] t = {0};
                Bukkit.getScheduler().runTaskTimer(plugin, task -> {
                    if (t[0]++ >= 100) {
                        task.cancel();
                        w.spawnParticle(Particle.REVERSE_PORTAL, at, 80, .2, .2, .2, .6);
                        w.playSound(at, Sound.ENTITY_ENDERMAN_TELEPORT, 1f, 0.5f);
                        return;
                    }
                    w.spawnParticle(Particle.SQUID_INK, at, 3, .15, .15, .15, 0);
                    for (int i = 0; i < 3; i++) {
                        double ang = t[0] * 0.4 + i * 2.1, rad = 2.2 - (t[0] % 20) * 0.1;
                        w.spawnParticle(Particle.PORTAL, at.clone().add(Math.cos(ang) * rad, Math.sin(t[0] * 0.2 + i) * 0.4, Math.sin(ang) * rad), 2, 0, 0, 0, 0);
                    }
                    // a gentle pull on players nearby (not the owner)
                    if (t[0] % 4 == 0) for (Player o : w.getPlayers()) {
                        if (o.equals(p) || o.getLocation().distanceSquared(at) > 25) continue;
                        o.setVelocity(o.getVelocity().add(at.toVector().subtract(o.getLocation().toVector()).normalize().multiply(0.12)));
                    }
                }, 1L, 1L);
            }
            default -> {}
        }
    }

    /** Present Cannon: the present bursts into red and green sparkles and a bell. */
    @EventHandler
    public void onPresent(ProjectileHitEvent e) {
        Projectile pr = e.getEntity();
        if (!pr.getScoreboardTags().contains("rl_present")) return;
        Location at = pr.getLocation();
        World w = at.getWorld();
        w.spawnParticle(Particle.DUST, at, 25, .5, .5, .5, 0, new Particle.DustOptions(Color.fromRGB(0xE8202A), 1.3f));
        w.spawnParticle(Particle.DUST, at, 25, .5, .5, .5, 0, new Particle.DustOptions(Color.fromRGB(0x2ECC40), 1.3f));
        w.spawnParticle(Particle.SNOWFLAKE, at, 20, .4, .4, .4, .05);
        w.spawnParticle(Particle.FIREWORK, at, 15, .2, .2, .2, .12);
        w.playSound(at, Sound.BLOCK_NOTE_BLOCK_BELL, 1f, 1.4f);
        w.playSound(at, Sound.ENTITY_FIREWORK_ROCKET_TWINKLE, 0.8f, 1.2f);
    }

    /** Paint Blaster: blocks around the hit look like coloured wool for a few seconds (nothing really changes). */
    @EventHandler
    public void onPaint(ProjectileHitEvent e) {
        Projectile pr = e.getEntity();
        if (!pr.getScoreboardTags().contains("rl_paint") || e.getHitBlock() == null) return;
        Block hit = e.getHitBlock();
        Material color = PAINT[ThreadLocalRandom.current().nextInt(PAINT.length)];
        BlockData paint = color.createBlockData();
        Map<Location, BlockData> fake = new HashMap<>(), real = new HashMap<>();
        for (int x = -2; x <= 2; x++) for (int y = -2; y <= 2; y++) for (int z = -2; z <= 2; z++) {
            if (x * x + y * y + z * z > 5) continue;
            Block b = hit.getRelative(x, y, z);
            if (!b.getType().isSolid()) continue;
            fake.put(b.getLocation(), paint);
            real.put(b.getLocation(), b.getBlockData());
        }
        List<Player> viewers = new ArrayList<>(hit.getWorld().getPlayers());
        for (Player v : viewers) v.sendMultiBlockChange(toPositions(fake));
        hit.getWorld().spawnParticle(Particle.ITEM, hit.getLocation().add(.5, 1, .5), 20, .5, .3, .5, .1, new ItemStack(color));
        hit.getWorld().playSound(hit.getLocation(), Sound.BLOCK_HONEY_BLOCK_PLACE, 1f, 1f);
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            for (Player v : viewers) if (v.isOnline() && v.getWorld().equals(hit.getWorld())) v.sendMultiBlockChange(toPositions(real));
        }, 80L);
    }

    private static Map<io.papermc.paper.math.Position, BlockData> toPositions(Map<Location, BlockData> m) {
        Map<io.papermc.paper.math.Position, BlockData> out = new HashMap<>();
        m.forEach((l, d) -> out.put(io.papermc.paper.math.Position.block(l), d));
        return out;
    }
}
