package eu.theredline.core.bw;

import eu.theredline.core.Items;
import eu.theredline.core.Lang;
import eu.theredline.core.Text;
import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.DyeColor;
import org.bukkit.FluidCollisionMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.attribute.Attribute;
import org.bukkit.block.Block;
import org.bukkit.entity.Entity;
import org.bukkit.entity.IronGolem;
import org.bukkit.entity.Player;
import org.bukkit.entity.Sheep;
import org.bukkit.entity.Villager;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.entity.EntityTargetLivingEntityEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.RayTraceResult;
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
 * The special items and the traps of BedWars:
 * <ul>
 *   <li>Bed guardian: an iron golem that stays by the team's bed and goes for any enemy who comes close.</li>
 *   <li>Kamikaze sheep: runs after the nearest enemy, a timer over its head, and blows up after 30 seconds.</li>
 *   <li>Bridge builder: a builder who lays a bridge of the team's wool where you look - 32 blocks, or up to the
 *       island you are looking at.</li>
 *   <li>Traps (team upgrades, up to 3 in a row): slowness, poison, blindness - 5 seconds each - and the alarm;
 *       the first enemy near the bed sets off the next one.</li>
 * </ul>
 */
final class BwExtras implements Listener {
    static final String GOLEM = "bw_golem", SHEEP = "bw_sheep", BRIDGE = "bw_bridge", TOWER = "bw_tower", MILK = "bw_milk", TRACKER = "bw_tracker", NAPALM = "bw_napalm";
    static final String[] TRAPS = {"slow", "poison", "blind", "alarm"};
    static final int[] TRAP_PRICE = {1, 2, 2, 1};
    static final int MAX_TRAPS = 3, FUSE = 30, BRIDGE_LEN = 32;

    private final BedWars bw;
    private final Map<UUID, BwTeam> golems = new HashMap<>();
    private final Map<UUID, BwTeam> sheepTeam = new HashMap<>();
    private final Map<UUID, UUID> sheepOwner = new HashMap<>();
    private final Map<UUID, Integer> fuse = new HashMap<>();
    private final Set<UUID> building = new HashSet<>();
    private int ticks;

    BwExtras(BedWars bw) {
        this.bw = bw;
    }

    void start() {
        Bukkit.getPluginManager().registerEvents(this, bw.plugin());
        Bukkit.getScheduler().runTaskTimer(bw.plugin(), this::tick, 10L, 10L);
        Bukkit.getScheduler().runTaskTimer(bw.plugin(), this::fast, 2L, 2L);
    }

    void reset() {
        tnt = false;
        dragonIds.clear();
        milkUntil.clear();
        golems.clear();
        sheepTeam.clear();
        sheepOwner.clear();
        fuse.clear();
        building.clear();
    }

    /** Who sent a kamikaze sheep (null = not one). */
    UUID sheepOwner(Entity e) {
        return sheepOwner.get(e.getUniqueId());
    }

    // ---------------------------------------------------------------- the shop items

    static ItemStack item(Player p, String id) {
        Material m = switch (id) {
            case GOLEM -> Material.IRON_GOLEM_SPAWN_EGG;
            case SHEEP -> Material.SHEEP_SPAWN_EGG;
            case TOWER -> Material.CHEST;
            case MILK -> Material.MILK_BUCKET;
            case TRACKER -> Material.COMPASS;
            case NAPALM -> Material.FIRE_CHARGE;
            default -> Material.VILLAGER_SPAWN_EGG;
        };
        return Items.tag(Items.make(m, Lang.t(p, "bw.item." + id), Lang.lines(p, "bw.item." + id + ".lore")), id);
    }

    /** Right click with one of the items: true when it was one (the click is used up). */
    boolean use(Player p, ItemStack it) {
        String tag = Items.tag(it);
        if (tag == null || !(tag.equals(GOLEM) || tag.equals(SHEEP) || tag.equals(BRIDGE) || tag.equals(TOWER) || tag.equals(NAPALM))) return false;
        if (!bw.fighting(p)) return true;
        boolean used = switch (tag) {
            case GOLEM -> golem(p);
            case SHEEP -> sheep(p);
            case TOWER -> tower(p);
            case NAPALM -> napalm(p);
            default -> bridge(p);
        };
        if (used) it.setAmount(it.getAmount() - 1);
        return true;
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onEggOnEntity(PlayerInteractEntityEvent e) {
        String tag = Items.tag(e.getPlayer().getInventory().getItemInMainHand());
        if (tag != null && (tag.equals(GOLEM) || tag.equals(SHEEP) || tag.equals(BRIDGE)) && e.getPlayer().getWorld().equals(bw.world())) {
            e.setCancelled(true);
            use(e.getPlayer(), e.getPlayer().getInventory().getItemInMainHand());
        }
    }

    // ---------------------------------------------------------------- the bed guardian

    private boolean golem(Player p) {
        BwTeam t = bw.teamOf(p);
        if (!bw.state(t).bed) {
            Lang.msg(p, "bw.golem.nobed");
            return false;
        }
        if (golems.containsValue(t)) {
            Lang.msg(p, "bw.golem.have");
            return false;
        }
        Location bed = bw.layout().bed(t);
        IronGolem g = bw.world().spawn(bed.clone().add(0, 1, 0), IronGolem.class, x -> {
            x.setPlayerCreated(true);
            x.setPersistent(false);
            x.setRemoveWhenFarAway(false);
            x.addScoreboardTag(GOLEM);
            var hp = x.getAttribute(Attribute.MAX_HEALTH);
            if (hp != null) hp.setBaseValue(60);
            x.setHealth(60);
            var dmg = x.getAttribute(Attribute.ATTACK_DAMAGE);
            if (dmg != null) dmg.setBaseValue(6);
            x.customName(Text.mm(t.tag + "<bold>🛡 " + Lang.t(Lang.Language.CS, "bw.golem.name")));
            x.setCustomNameVisible(true);
        });
        bw.track(g);
        golems.put(g.getUniqueId(), t);
        bw.world().playSound(bed, Sound.ENTITY_IRON_GOLEM_REPAIR, 1.5f, 0.9f);
        bw.world().spawnParticle(Particle.HAPPY_VILLAGER, bed.clone().add(0, 1.5, 0), 20, 0.8, 0.8, 0.8, 0);
        for (Player o : bw.players()) if (bw.teamOf(o) == t) Lang.msg(o, "bw.golem.spawned", eu.theredline.core.Disguise.shown(p));
        return true;
    }

    /** Only enemies, never its own team. */
    @EventHandler
    public void onTarget(EntityTargetLivingEntityEvent e) {
        BwTeam t = golems.get(e.getEntity().getUniqueId());
        if (t == null) t = sheepTeam.get(e.getEntity().getUniqueId());
        if (t != null && e.getTarget() instanceof Player p && bw.teamOf(p) == t) e.setCancelled(true);
    }

    /** The team can't hurt its own golem or sheep. */
    @EventHandler(priority = EventPriority.HIGH)
    public void onHurt(EntityDamageByEntityEvent e) {
        BwTeam t = golems.get(e.getEntity().getUniqueId());
        if (t == null) t = sheepTeam.get(e.getEntity().getUniqueId());
        if (t == null) return;
        Player a = e.getDamager() instanceof Player p ? p : e.getDamager() instanceof org.bukkit.entity.Projectile pr && pr.getShooter() instanceof Player s ? s : null;
        if (a != null && bw.teamOf(a) == t) e.setCancelled(true);
    }

    @EventHandler
    public void onDeath(EntityDeathEvent e) {
        UUID u = e.getEntity().getUniqueId();
        if (golems.containsKey(u) || sheepTeam.containsKey(u)) {
            e.getDrops().clear();
            e.setDroppedExp(0);
        }
        BwTeam t = golems.remove(u);
        if (t != null) for (Player o : bw.players()) if (bw.teamOf(o) == t) Lang.msg(o, "bw.golem.dead");
        sheepTeam.remove(u);
        sheepOwner.remove(u);
        fuse.remove(u);
    }

    // ---------------------------------------------------------------- the kamikaze sheep

    private boolean sheep(Player p) {
        BwTeam t = bw.teamOf(p);
        Location at = p.getLocation().add(p.getLocation().getDirection().setY(0).normalize().multiply(1.2));
        Sheep s = bw.world().spawn(at, Sheep.class, x -> {
            x.setColor(t.dyeColor());
            x.setPersistent(false);
            x.setRemoveWhenFarAway(false);
            x.addScoreboardTag(SHEEP);
            var sp = x.getAttribute(Attribute.MOVEMENT_SPEED);
            if (sp != null) sp.setBaseValue(0.36);
            x.setCustomNameVisible(true);
        });
        bw.track(s);
        sheepTeam.put(s.getUniqueId(), t);
        sheepOwner.put(s.getUniqueId(), p.getUniqueId());
        fuse.put(s.getUniqueId(), FUSE * 2);
        label(s, FUSE * 2, t);
        p.playSound(p.getLocation(), Sound.ENTITY_SHEEP_AMBIENT, 1f, 0.6f);
        return true;
    }

    private static void label(Sheep s, int halfSeconds, BwTeam t) {
        int sec = (halfSeconds + 1) / 2;
        s.customName(Text.mm(t.tag + "<bold>💣 KAMIKAZE</bold> " + (sec <= 5 ? "<red><bold>" : "<white>") + sec + "s"));
    }

    private void explode(Sheep s) {
        Location l = s.getLocation();
        UUID u = s.getUniqueId();
        sheepTeam.remove(u);
        fuse.remove(u);
        // the owner stays known for the damage (friendly fire, kill credit) until the blast is over
        bw.world().createExplosion(s, l, 3.2f, false, true);
        sheepOwner.remove(u);
        s.remove();
    }

    // ---------------------------------------------------------------- the bridge builder

    private boolean bridge(Player p) {
        if (!building.add(p.getUniqueId())) {
            Lang.msg(p, "bw.bridge.busy");
            return false;
        }
        BwTeam t = bw.teamOf(p);
        Location eye = p.getEyeLocation();
        Vector flat = eye.getDirection().setY(0);
        if (flat.lengthSquared() < 0.01) {
            building.remove(p.getUniqueId());
            Lang.msg(p, "bw.bridge.look");
            return false;
        }
        flat.normalize();
        int y = p.getLocation().getBlockY() - 1;
        // the island you are looking at (not blocks players placed): the bridge goes up to it
        int length = BRIDGE_LEN;
        RayTraceResult r = bw.world().rayTraceBlocks(eye, eye.getDirection(), 80, FluidCollisionMode.NEVER, true);
        if (r != null && r.getHitBlock() != null && !bw.placedBlock(r.getHitBlock())) {
            Vector h = r.getHitPosition().subtract(eye.toVector()).setY(0);
            if (h.length() > 3 && h.length() <= 64) length = (int) Math.ceil(h.length()) + 1;
        }
        Location start = p.getLocation().clone();
        start.setY(y + 1);
        Villager v = bw.world().spawn(start.clone().add(flat.clone().multiply(0.5)), Villager.class, x -> {
            x.setProfession(Villager.Profession.MASON);
            x.setAI(false);
            x.setInvulnerable(true);
            x.setPersistent(false);
            x.setSilent(true);
            x.setCollidable(false);
            x.addScoreboardTag(BRIDGE);
            x.customName(Text.mm(t.tag + "<bold>🧱 " + Lang.t(Lang.Language.CS, "bw.bridge.name")));
            x.setCustomNameVisible(true);
            x.setRotation(start.getYaw(), 0);
        });
        bw.track(v);
        int len = length;
        Material wool = t.wool();
        p.playSound(p.getLocation(), Sound.ENTITY_VILLAGER_YES, 1f, 1f);
        new org.bukkit.scheduler.BukkitRunnable() {
            int i = 1, solid;
            int lastX = start.getBlockX(), lastZ = start.getBlockZ();

            @Override
            public void run() {
                if (!bw.inRound() || !v.isValid() || i > len) {
                    finish();
                    return;
                }
                Location at = start.clone().add(flat.clone().multiply(i));
                int bx = at.getBlockX(), bz = at.getBlockZ();
                Block b = bw.world().getBlockAt(bx, y, bz);
                if (!b.getType().isAir() && !bw.placedBlock(b)) {
                    // reached land: two solid steps in a row and it's done
                    if (++solid >= 2) {
                        finish();
                        return;
                    }
                } else solid = 0;
                // a diagonal step: fill the corner so the bridge stays walkable
                if (bx != lastX && bz != lastZ) bw.placeBridge(bw.world().getBlockAt(bx, y, lastZ), wool);
                if (bw.placeBridge(b, wool)) bw.world().playSound(b.getLocation(), Sound.BLOCK_WOOL_PLACE, 0.8f, 1f);
                lastX = bx;
                lastZ = bz;
                Location vl = at.clone();
                vl.setY(y + 1);
                vl.setYaw(start.getYaw());
                v.teleport(vl);
                if (i % 2 == 0) v.swingMainHand();
                i++;
            }

            private void finish() {
                cancel();
                building.remove(p.getUniqueId());
                if (v.isValid()) {
                    bw.world().spawnParticle(Particle.CLOUD, v.getLocation().add(0, 1, 0), 15, 0.3, 0.5, 0.3, 0.02);
                    v.remove();
                }
            }
        }.runTaskTimer(bw.plugin(), 2L, 2L);
        return true;
    }

    // ---------------------------------------------------------------- traps

    /** Buys a trap for the team (up to 3 waiting); false when the row is full. */
    boolean addTrap(BwTeam t, String trap) {
        BedWars.TeamState s = bw.state(t);
        if (s.traps.size() >= MAX_TRAPS) return false;
        s.traps.add(trap);
        return true;
    }

    private void trigger(BwTeam t, Player intruder) {
        BedWars.TeamState s = bw.state(t);
        String trap = s.traps.remove(0);
        s.trapReady = System.currentTimeMillis() + 10_000;
        switch (trap) {
            case "slow" -> intruder.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, 100, 1));
            case "poison" -> intruder.addPotionEffect(new PotionEffect(PotionEffectType.POISON, 100, 0));
            case "blind" -> {
                intruder.addPotionEffect(new PotionEffect(PotionEffectType.BLINDNESS, 100, 0));
                intruder.addPotionEffect(new PotionEffect(PotionEffectType.DARKNESS, 100, 0));
            }
            default -> {
                intruder.removePotionEffect(PotionEffectType.INVISIBILITY);
                intruder.addPotionEffect(new PotionEffect(PotionEffectType.GLOWING, 100, 0));
            }
        }
        intruder.playSound(intruder.getLocation(), Sound.BLOCK_TRIPWIRE_CLICK_ON, 1f, 0.6f);
        intruder.sendActionBar(Text.mm(Lang.t(intruder, "bw.trap.hit", Lang.t(intruder, "bw.trap." + trap))));
        for (Player o : bw.players()) {
            if (bw.teamOf(o) != t) continue;
            o.showTitle(Title.title(Text.mm(Lang.t(o, trap.equals("alarm") ? "bw.trap.alarm.title" : "bw.trap.title")),
                    Text.mm(Lang.t(o, "bw.trap.sub", bw.teamOf(intruder).tag + eu.theredline.core.Disguise.shown(intruder), Lang.t(o, "bw.trap." + trap))),
                    Title.Times.times(Duration.ofMillis(100), Duration.ofSeconds(2), Duration.ofMillis(400))));
            o.playSound(o.getLocation(), trap.equals("alarm") ? Sound.BLOCK_BELL_USE : Sound.BLOCK_NOTE_BLOCK_PLING, 1f, trap.equals("alarm") ? 0.8f : 0.6f);
            if (trap.equals("alarm")) for (int k = 1; k <= 3; k++) {
                Bukkit.getScheduler().runTaskLater(bw.plugin(), () -> o.playSound(o.getLocation(), Sound.BLOCK_BELL_USE, 1f, 0.8f), k * 6L);
            }
        }
    }

    // ---------------------------------------------------------------- every half second

    private void tick() {
        ticks++;
        if (!bw.inRound()) return;
        // golems: after the nearest enemy near the bed, otherwise back to it
        for (UUID u : new ArrayList<>(golems.keySet())) {
            Entity e = Bukkit.getEntity(u);
            if (!(e instanceof IronGolem g) || !g.isValid()) {
                golems.remove(u);
                continue;
            }
            BwTeam t = golems.get(u);
            Location bed = bw.layout().bed(t);
            Player near = nearestEnemy(t, bed, 12);
            if (near != null) g.setTarget(near);
            else {
                g.setTarget(null);
                if (g.getLocation().distanceSquared(bed) > 25 * 25) g.teleport(bed.clone().add(0, 1, 0));
                else if (g.getLocation().distanceSquared(bed) > 9) g.getPathfinder().moveTo(bed, 1.0);
            }
            var max = g.getAttribute(Attribute.MAX_HEALTH);
            g.customName(Text.mm(t.tag + "<bold>🛡 " + Lang.t(Lang.Language.CS, "bw.golem.name") + "</bold> <red>❤ " + (int) Math.ceil(g.getHealth())
                    + "<gray>/" + (max == null ? 60 : (int) max.getValue())));
        }
        // sheep: after the nearest enemy, the timer ticking down
        for (UUID u : new ArrayList<>(fuse.keySet())) {
            Entity e = Bukkit.getEntity(u);
            if (!(e instanceof Sheep s) || !s.isValid()) {
                fuse.remove(u);
                sheepTeam.remove(u);
                sheepOwner.remove(u);
                continue;
            }
            BwTeam t = sheepTeam.get(u);
            int left = fuse.get(u) - 1;
            if (left <= 0) {
                explode(s);
                continue;
            }
            fuse.put(u, left);
            label(s, left, t);
            Player target = nearestEnemy(t, s.getLocation(), 48);
            if (target != null) s.getPathfinder().moveTo(target, 1.6);
            if (left <= 10) {
                bw.world().playSound(s.getLocation(), Sound.BLOCK_NOTE_BLOCK_HAT, 1.2f, 2f - left * 0.08f);
                bw.world().spawnParticle(Particle.SMOKE, s.getLocation().add(0, 1.2, 0), 4, 0.2, 0.2, 0.2, 0.01);
            } else if (left % 2 == 0) bw.world().playSound(s.getLocation(), Sound.BLOCK_NOTE_BLOCK_HAT, 0.6f, 1.2f);
        }
        // trackers: the compass points at the nearest enemy, the distance on the action bar while held
        for (Player p : bw.players()) {
            if (!bw.fighting(p) || !hasTag(p, TRACKER)) continue;
            Player near = nearestEnemy(bw.teamOf(p), p.getLocation(), 500);
            if (near == null) continue;
            p.setCompassTarget(near.getLocation());
            if (TRACKER.equals(Items.tag(p.getInventory().getItemInMainHand())))
                p.sendActionBar(Text.mm(Lang.t(p, "bw.tracker.bar", bw.teamOf(near).tag + eu.theredline.core.Disguise.shown(near), (int) p.getLocation().distance(near.getLocation()))));
        }
        hideArmour();
        // traps: the first enemy close to a bed sets off that team's next trap
        long now = System.currentTimeMillis();
        for (BwTeam t : bw.teamsInGame()) {
            BedWars.TeamState s = bw.state(t);
            if (s.traps.isEmpty() || now < s.trapReady) continue;
            Player in = nearestEnemy(t, bw.layout().bed(t), 9);
            if (in != null && milkUntil.getOrDefault(in.getUniqueId(), 0L) > now) continue;
            if (in != null) trigger(t, in);
        }
    }

    // ---------------------------------------------------------------- the invisibility potion

    private static final org.bukkit.inventory.EquipmentSlot[] ARMOUR = {org.bukkit.inventory.EquipmentSlot.HEAD, org.bukkit.inventory.EquipmentSlot.CHEST, org.bukkit.inventory.EquipmentSlot.LEGS, org.bukkit.inventory.EquipmentSlot.FEET};
    /** Whose armour the enemies are not shown right now. */
    private final Set<UUID> unseen = new HashSet<>();

    /** Invisible with the armour walking about in the air is no use: the other teams see none, until a hit ends it. */
    private void hideArmour() {
        for (Player p : bw.players()) {
            boolean hide = bw.fighting(p) && p.hasPotionEffect(PotionEffectType.INVISIBILITY);
            if (hide) unseen.add(p.getUniqueId());
            else if (!unseen.remove(p.getUniqueId())) continue;
            for (Player o : p.getWorld().getPlayers()) {
                if (o.equals(p) || bw.teamOf(o) == bw.teamOf(p) && hide) continue;
                for (org.bukkit.inventory.EquipmentSlot s : ARMOUR) o.sendEquipmentChange(p, s, hide ? new ItemStack(Material.AIR) : p.getInventory().getItem(s));
            }
        }
    }

    private static boolean hasTag(Player p, String tag) {
        for (ItemStack it : p.getInventory().getContents()) if (it != null && tag.equals(Items.tag(it))) return true;
        return false;
    }

    // ---------------------------------------------------------------- pop-up tower

    /** A little tower in front of you: walls of your wool, a ladder inside, a platform with battlements on top. */
    private boolean tower(Player p) {
        BwTeam t = bw.teamOf(p);
        float yaw = p.getLocation().getYaw();
        int dx = 0, dz = 0;
        double a = Math.floorMod(Math.round(yaw / 90f), 4);
        if (a == 0) dz = 1;
        else if (a == 1) dx = -1;
        else if (a == 2) dz = -1;
        else dx = 1;
        int fx = dx, fz = dz;
        Location base = p.getLocation().getBlock().getLocation();
        int cx = base.getBlockX() + dx * 2, cz = base.getBlockZ() + dz * 2, y0 = base.getBlockY();
        Material wool = t.wool();
        // the ladder hangs on the back wall and faces the door
        String facing = fx == 1 ? "west" : fx == -1 ? "east" : fz == 1 ? "north" : "south";
        new org.bukkit.scheduler.BukkitRunnable() {
            int layer;

            @Override
            public void run() {
                if (!bw.inRound() || layer > 6) {
                    cancel();
                    return;
                }
                int y = y0 + layer;
                for (int ox = -1; ox <= 1; ox++) for (int oz = -1; oz <= 1; oz++) {
                    boolean centre = ox == 0 && oz == 0, door = ox == -fx && oz == -fz && layer <= 1;
                    Block b = bw.world().getBlockAt(cx + ox, y, cz + oz);
                    if (layer <= 5 && centre) {
                        if (b.getType().isAir() && !bw.placedBlock(b) && !bw.protectedSpot(b.getLocation())) {
                            b.setBlockData(Bukkit.createBlockData("minecraft:ladder[facing=" + facing + "]"), false);
                            bw.markPlaced(b);
                        }
                    } else if (layer == 5) {
                        if (!centre) bw.placeBridge(b, wool);
                    } else if (layer == 6) {
                        if ((ox + oz) % 2 != 0 || Math.abs(ox) + Math.abs(oz) == 2) bw.placeBridge(b, wool);
                    } else if (!door) bw.placeBridge(b, wool);
                }
                bw.world().playSound(new Location(bw.world(), cx, y, cz), Sound.BLOCK_WOOL_PLACE, 1f, 0.8f + layer * 0.08f);
                layer++;
            }
        }.runTaskTimer(bw.plugin(), 1L, 2L);
        return true;
    }

    // ---------------------------------------------------------------- magic milk

    private final Map<UUID, Long> milkUntil = new HashMap<>();

    @EventHandler
    public void onMilk(org.bukkit.event.player.PlayerItemConsumeEvent e) {
        if (!MILK.equals(Items.tag(e.getItem())) || !e.getPlayer().getWorld().equals(bw.world())) return;
        e.setReplacement(new ItemStack(Material.AIR));
        milkUntil.put(e.getPlayer().getUniqueId(), System.currentTimeMillis() + 30_000);
        Lang.msg(e.getPlayer(), "bw.milk.drunk");
    }

    // ---------------------------------------------------------------- napalm

    private final Set<UUID> napalms = new HashSet<>();

    private boolean napalm(Player p) {
        org.bukkit.entity.Fireball f = p.launchProjectile(org.bukkit.entity.Fireball.class);
        f.setYield(1.2f);
        f.setIsIncendiary(false);
        f.setDirection(p.getLocation().getDirection().multiply(1.5));
        f.addScoreboardTag(NAPALM);
        napalms.add(f.getUniqueId());
        p.playSound(p.getLocation(), Sound.ENTITY_BLAZE_SHOOT, 1f, 0.7f);
        return true;
    }

    /** The napalm lands: a patch of fire that burns for 5 seconds and sets everyone in it alight. */
    @EventHandler
    public void onNapalm(org.bukkit.event.entity.ProjectileHitEvent e) {
        if (!napalms.remove(e.getEntity().getUniqueId())) return;
        Location c = e.getEntity().getLocation();
        List<Block> fire = new ArrayList<>();
        for (int x = -3; x <= 3; x++) for (int z = -3; z <= 3; z++) {
            if (x * x + z * z > 10) continue;
            for (int y = 2; y >= -3; y--) {
                Block b = c.getBlock().getRelative(x, y, z);
                if (b.getType().isAir() && b.getRelative(0, -1, 0).getType().isSolid()) {
                    b.setType(Material.FIRE, false);
                    fire.add(b);
                    break;
                }
            }
        }
        for (Player p : bw.players()) if (p.getWorld().equals(c.getWorld()) && p.getLocation().distanceSquared(c) < 3.5 * 3.5) p.setFireTicks(80);
        c.getWorld().spawnParticle(Particle.FLAME, c, 80, 2, 0.5, 2, 0.05);
        c.getWorld().playSound(c, Sound.ITEM_FIRECHARGE_USE, 1.5f, 0.6f);
        Bukkit.getScheduler().runTaskLater(bw.plugin(), () -> {
            for (Block b : fire) if (b.getType() == Material.FIRE) b.setType(Material.AIR, false);
        }, 100L);
    }

    /** No fire spreading or burning anything down in BedWars. */
    @EventHandler
    public void onBurn(org.bukkit.event.block.BlockBurnEvent e) {
        if (e.getBlock().getWorld().equals(bw.world())) e.setCancelled(true);
    }

    @EventHandler
    public void onSpread(org.bukkit.event.block.BlockSpreadEvent e) {
        if (e.getBlock().getWorld().equals(bw.world()) && e.getNewState().getType() == Material.FIRE) e.setCancelled(true);
    }

    // ---------------------------------------------------------------- TNT rain and the dragons

    private boolean tnt;
    private final Map<UUID, BwTeam> dragonIds = new HashMap<>();
    private final Map<UUID, Long> dragonHit = new HashMap<>();

    void tntRain(boolean on) {
        tnt = on;
    }

    /** Sudden death: every team still in the game gets a dragon (two with the Dragon upgrade). */
    void dragons() {
        for (BwTeam t : bw.teamsInGame()) {
            boolean anyone = bw.players().stream().anyMatch(p -> bw.teamOf(p) == t && bw.fighting(p));
            if (!anyone) continue;
            int n = 1 + bw.state(t).dragon;
            for (int i = 0; i < n; i++) {
                Location at = bw.layout().spawn(t).clone().add(i * 4, 22, 0);
                org.bukkit.entity.EnderDragon d = bw.world().spawn(at, org.bukkit.entity.EnderDragon.class, x -> {
                    x.setAI(false);
                    x.setPersistent(false);
                    x.setSilent(false);
                    x.addScoreboardTag("bw_dragon");
                    x.customName(Text.mm(t.tag + "<bold>🐉 " + Lang.t(Lang.Language.CS, "bw.dragon.name")));
                    x.setCustomNameVisible(true);
                });
                bw.track(d);
                dragonIds.put(d.getUniqueId(), t);
            }
        }
        for (Player p : bw.players()) p.playSound(p.getLocation(), Sound.ENTITY_ENDER_DRAGON_GROWL, 1f, 1f);
    }

    /** Ten times a second: the dragons hunt, the TNT falls. */
    private void fast() {
        if (!bw.inRound()) return;
        for (UUID u : new ArrayList<>(dragonIds.keySet())) {
            Entity e = Bukkit.getEntity(u);
            if (!(e instanceof org.bukkit.entity.EnderDragon d) || !d.isValid()) {
                dragonIds.remove(u);
                continue;
            }
            BwTeam t = dragonIds.get(u);
            Player target = nearestEnemy(t, d.getLocation(), 1000);
            Location at = d.getLocation();
            Vector to;
            if (target != null) {
                to = target.getLocation().add(0, 2.5 + Math.sin(ticks * 0.4 + u.hashCode()) * 2, 0).toVector().subtract(at.toVector());
            } else to = bw.layout().spawn(t).clone().add(0, 20, 0).toVector().subtract(at.toVector());
            double len = to.length();
            if (len > 0.1) to.multiply(Math.min(0.9, len) / len);
            Location next = at.clone().add(to);
            // the model looks the other way round
            next.setYaw((float) Math.toDegrees(Math.atan2(to.getX(), -to.getZ())));
            d.teleport(next);
            // smashes through what players built
            for (int x = -2; x <= 2; x++) for (int y = -1; y <= 2; y++) for (int z = -2; z <= 2; z++) bw.breakPlaced(next.getBlock().getRelative(x, y, z));
            if (target != null && target.getLocation().distanceSquared(next) < 16 && dragonHit.getOrDefault(target.getUniqueId(), 0L) < System.currentTimeMillis()) {
                dragonHit.put(target.getUniqueId(), System.currentTimeMillis() + 1500);
                target.damage(5, d);
                target.setVelocity(target.getLocation().toVector().subtract(next.toVector()).normalize().multiply(1.2).setY(0.6));
                bw.world().playSound(next, Sound.ENTITY_ENDER_DRAGON_HURT, 1.5f, 1.2f);
            }
            if (ticks % 3 == 0 && Math.random() < 0.15) bw.world().playSound(next, Sound.ENTITY_ENDER_DRAGON_FLAP, 2f, 1f);
        }
        // TNT from the sky over the middle part of the map, a few every second
        if (tnt && Math.random() < 0.35) {
            BwLayout l = bw.layout();
            int x = l.minX + (int) (Math.random() * (l.maxX - l.minX)), z = l.minZ + (int) (Math.random() * (l.maxZ - l.minZ));
            Location sky = new Location(bw.world(), x + 0.5, l.buildTop + 5, z + 0.5);
            bw.world().spawn(sky, org.bukkit.entity.TNTPrimed.class, tp -> tp.setFuseTicks(80));
        }
    }

    private Player nearestEnemy(BwTeam t, Location from, double range) {
        Player best = null;
        double bestD = range * range;
        for (Player p : bw.players()) {
            if (bw.teamOf(p) == t || !bw.fighting(p) || !p.getWorld().equals(from.getWorld())) continue;
            double d = p.getLocation().distanceSquared(from);
            if (d < bestD && (range > 50 || Math.abs(p.getLocation().getY() - from.getY()) < 8)) {
                best = p;
                bestD = d;
            }
        }
        return best;
    }
}
