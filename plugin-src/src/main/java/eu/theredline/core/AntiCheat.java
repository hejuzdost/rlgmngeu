package eu.theredline.core;

import eu.theredline.core.bw.BwMap;
import org.bukkit.Bukkit;
import org.bukkit.FluidCollisionMode;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Tag;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.event.player.PlayerVelocityEvent;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.BoundingBox;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;

import java.io.File;
import java.io.FileWriter;
import java.io.IOException;
import java.time.LocalDateTime;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * A light server-side anticheat: fly and slow falling, high jumps, speed (burst and sustained), reach, kill aura (angle,
 * multi-aura, CPS, through walls) and an X-ray mining monitor. Suspicious moves are set back, suspicious hits cancelled.
 * It knows about the games: whatever a game does to a player itself is never held against them. Guns and other game
 * damage aren't melee hits, double jumps and launches come with allowed flight or a velocity, and worlds full of the
 * games' own movement (lobby, Speed Builders, Party Games, build worlds) have no movement checks at all. When the
 * server or the player's connection lags, nothing is judged, because nothing it sees can be trusted then.
 * Violation levels decay over time; staff get alerts, a report is filed, and very high levels kick.
 * Paper's own anti-xray (config/paper-world-defaults.yml) hides the ores from X-ray clients.
 */
public final class AntiCheat implements Listener {
    public enum Check {
        FLY(30), SPEED(30), REACH(20), KILLAURA(16), WALLHIT(20), XRAY(0);
        /** Violation level that kicks (0 = never, alert only). */
        final int kickAt;

        Check(int kickAt) {
            this.kickAt = kickAt;
        }

        String label() {
            return switch (this) {
                case FLY -> "Fly";
                case SPEED -> "Speed";
                case REACH -> "Reach";
                case KILLAURA -> "KillAura";
                case WALLHIT -> "WallHit";
                case XRAY -> "X-Ray";
            };
        }
    }

    private static final class State {
        final Map<Check, Double> vl = new EnumMap<>(Check.class);
        final Map<Check, Long> lastAlert = new EnumMap<>(Check.class);
        final java.util.Set<Check> reported = java.util.EnumSet.noneOf(Check.class);
        Location safe;
        int airTicks;
        double lastY;
        long exemptUntil;
        int speedStreak;
        final Deque<Long> hits = new ArrayDeque<>();
        UUID lastTarget;
        long lastTargetAt;
        final Deque<long[]> mined = new ArrayDeque<>(); // {time, 1 = valuable ore, 0 = stone}
        long xrayAlertAt;
        long bouncedAt;
        double windowDist;
        long windowStart;
        int slowWindows;
        int reachStrikes;
        long reachStrikeAt;
    }

    private final RedlineCore plugin;
    private final Map<UUID, State> states = new HashMap<>();
    private final File log;

    public AntiCheat(RedlineCore plugin) {
        this.plugin = plugin;
        this.log = new File(plugin.getDataFolder(), "anticheat.log");
    }

    public void start() {
        plugin.getConfig().addDefault("anticheat.enabled", true);
        plugin.getConfig().addDefault("anticheat.kick", true);
        loadRecent();
        Bukkit.getScheduler().runTaskTimer(plugin, this::airCheck, 5L, 5L);
        // violation levels slowly cool down
        Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            for (State s : states.values()) s.vl.replaceAll((c, v) -> Math.max(0, v * 0.85 - 0.5));
        }, 200L, 200L);
    }

    private boolean on() {
        return plugin.getConfig().getBoolean("anticheat.enabled", true);
    }

    private State st(Player p) {
        return states.computeIfAbsent(p.getUniqueId(), u -> new State());
    }

    /**
     * Worlds where movement is checked: where running or flying faster wins something. Not the lobby (launch pads,
     * gadgets, VIP flight), Speed Builders (leaps, the moving island) or Party Games (the games throw and move you all the time).
     */
    private boolean movementWorld(World w) {
        String n = w.getName();
        return plugin.survival().isSurvival(w) || BwMap.isWorld(n) || n.startsWith("ttt_") || eu.theredline.core.br.Bridge.isWorld(n)
                || plugin.skyblock().isSkyblock(w) || plugin.parkour().isCourseWorld(w) || plugin.duels().isWorld(w) || eu.theredline.core.pl.Pillars.isWorld(n)
                || BlockParty.isWorld(n) || plugin.tycoon().isTycoon(w);
    }

    /** A lagging server or connection delivers moves in bursts and old positions: nothing can be judged from that. */
    private boolean lagging(Player p) {
        return Bukkit.getTPS()[0] < 17 || p.getPing() > 500;
    }

    private boolean freeMover(Player p) {
        GameMode g = p.getGameMode();
        // the games put players in cages, freeze them for countdowns, let them spectate floating and give double
        // jumps: all of that is invulnerable, without gravity or with flight allowed - a cheater in a fight is none of it
        return g == GameMode.CREATIVE || g == GameMode.SPECTATOR || p.isFlying() || p.getAllowFlight() || p.isGliding()
                || p.isRiptiding() || p.isInsideVehicle() || p.isDead() || !p.hasGravity() || p.isInvulnerable()
                || p.hasPotionEffect(PotionEffectType.LEVITATION) || p.hasPotionEffect(PotionEffectType.SLOW_FALLING)
                || p.hasPotionEffect(PotionEffectType.JUMP_BOOST) || plugin.duty().isOnDuty(p);
    }

    /** Other systems that move a player in ways the checks can't know (launches, knock-ups) pause them a while. */
    public void exempt(Player p, long ms) {
        State s = st(p);
        s.exemptUntil = Math.max(s.exemptUntil, System.currentTimeMillis() + ms);
    }

    private boolean exempt(Player p) {
        return System.currentTimeMillis() < st(p).exemptUntil;
    }

    // ---------------------------------------------------------------- violations

    private void flag(Player p, Check c, double amount, String detail) {
        if (lagging(p)) return;
        State s = st(p);
        double v = s.vl.merge(c, amount, Double::sum);
        long now = System.currentTimeMillis();
        write(p.getName() + " " + c.label() + " +" + String.format("%.1f", amount) + " (VL " + (int) v + ") " + detail);
        recent.addLast(new Flag(now, p.getUniqueId(), p.getName(), c.label(), (int) v, detail));
        while (recent.size() > 100) recent.pollFirst();
        if (v >= 5 && now - s.lastAlert.getOrDefault(c, 0L) > 5000) {
            s.lastAlert.put(c, now);
            plugin.punishments().staff("ac.alert", l -> new Object[]{p.getName(), c.label(), (int) v, detail});
        }
        if (v >= 10 && s.reported.add(c)) plugin.reports().auto(p, "AntiCheat: " + c.label() + " (" + detail + ")");
        if (c.kickAt > 0 && v >= c.kickAt && plugin.getConfig().getBoolean("anticheat.kick", true)) {
            s.vl.put(c, 0d);
            write(p.getName() + " KICKED for " + c.label());
            plugin.punishments().staff("ac.kicked", l -> new Object[]{p.getName(), c.label()});
            p.kick(Text.mm(Text.BRAND + "\n\n" + Lang.t(p, "ac.kick", c.label())));
        }
    }

    /** One anticheat flag (kept in memory for the admin panel and report logs). */
    public record Flag(long time, UUID player, String name, String check, int vl, String detail) {}

    private final Deque<Flag> recent = new java.util.concurrent.ConcurrentLinkedDeque<>();

    /** The recent flags survive restarts (plugins/RedlineCore/anticheat-recent.yml). */
    public void saveRecent() {
        org.bukkit.configuration.file.YamlConfiguration y = new org.bukkit.configuration.file.YamlConfiguration();
        java.util.List<String> lines = new java.util.ArrayList<>();
        for (Flag f : recent) lines.add(f.time() + "\t" + f.player() + "\t" + f.name() + "\t" + f.check() + "\t" + f.vl() + "\t" + f.detail());
        y.set("flags", lines);
        try {
            y.save(new File(plugin.getDataFolder(), "anticheat-recent.yml"));
        } catch (IOException ex) {
            plugin.getLogger().warning("Could not save anticheat flags: " + ex.getMessage());
        }
    }

    private void loadRecent() {
        File f = new File(plugin.getDataFolder(), "anticheat-recent.yml");
        if (!f.exists()) return;
        for (String line : org.bukkit.configuration.file.YamlConfiguration.loadConfiguration(f).getStringList("flags")) {
            String[] p = line.split("\t", 6);
            if (p.length < 6) continue;
            try {
                recent.addLast(new Flag(Long.parseLong(p[0]), UUID.fromString(p[1]), p[2], p[3], Integer.parseInt(p[4]), p[5]));
            } catch (IllegalArgumentException ignored) {
            }
        }
    }

    public java.util.Collection<Flag> recent() {
        return recent;
    }

    public java.util.List<Flag> recentFor(UUID u) {
        return recent.stream().filter(f -> f.player().equals(u)).toList();
    }

    /** Everything goes: the menu's list and the log file. */
    public void clearLogs() {
        recent.clear();
        saveRecent();
        try (FileWriter w = new FileWriter(log, false)) {
            w.write("");
        } catch (IOException ex) {
            plugin.getLogger().warning("Could not clear anticheat.log: " + ex.getMessage());
        }
    }

    /** One player's records go, from the list and from the log file. */
    public void clearLogs(UUID player, String name) {
        recent.removeIf(f -> f.player().equals(player));
        saveRecent();
        if (!log.isFile()) return;
        try {
            String mark = "] " + name + " ";
            java.util.List<String> keep = new java.util.ArrayList<>();
            for (String line : java.nio.file.Files.readAllLines(log.toPath())) if (!line.contains(mark)) keep.add(line);
            java.nio.file.Files.write(log.toPath(), keep);
        } catch (IOException ex) {
            plugin.getLogger().warning("Could not clean anticheat.log: " + ex.getMessage());
        }
    }

    private void write(String line) {
        try (FileWriter w = new FileWriter(log, true)) {
            w.write("[" + LocalDateTime.now().withNano(0) + "] " + line + System.lineSeparator());
        } catch (IOException ignored) {
        }
    }

    // ---------------------------------------------------------------- movement

    private static boolean solid(Block b) {
        return !b.isPassable() || b.isLiquid() || Tag.CLIMBABLE.isTagged(b.getType())
                || b.getType() == Material.COBWEB || b.getType() == Material.POWDER_SNOW || b.getType() == Material.BUBBLE_COLUMN;
    }

    /**
     * Standing on, touching or swimming in something: any collision (blocks of every shape, boats, shulkers) in a
     * thin slab just under the feet, a little wider than the hitbox (edges of slabs, fences, heads, carpets), and
     * water, lava, ladders, vines, cobwebs, powder snow or bubbles round the body.
     */
    private static boolean supported(Player p) {
        if (grounded(p)) return true;
        // standing on another player (or a mob); Bublina has no collision, so she never holds anyone up
        World w = p.getWorld();
        Location l = p.getLocation();
        for (Entity e : w.getNearbyEntities(l.clone().add(0, -0.6, 0), 0.8, 0.7, 0.8))
            if (e != p && e instanceof LivingEntity && !Bubble.isBody(e) && e.getLocation().getY() < l.getY() - 0.4) return true;
        return false;
    }

    /**
     * Held up by the world itself. Only this makes a place safe to send someone back to: next to a mob "supported"
     * is also true in the middle of a jump, and being sent back there looks like a teleport to that mob.
     */
    private static boolean grounded(Player p) {
        World w = p.getWorld();
        BoundingBox b = p.getBoundingBox();
        BoundingBox under = new BoundingBox(b.getMinX() - 0.08, b.getMinY() - 0.2, b.getMinZ() - 0.08, b.getMaxX() + 0.08, b.getMinY() + 0.05, b.getMaxZ() + 0.08);
        if (w.hasCollisionsIn(under)) return true;
        Location l = p.getLocation();
        for (double dx = -0.35; dx <= 0.35; dx += 0.35)
            for (double dz = -0.35; dz <= 0.35; dz += 0.35)
                for (double dy : new double[]{-0.3, 0.2, 1.2, 1.7}) {
                    Block bl = w.getBlockAt(Location.locToBlock(l.getX() + dx), Location.locToBlock(l.getY() + dy), Location.locToBlock(l.getZ() + dz));
                    Material m = bl.getType();
                    if (bl.isLiquid() || Tag.CLIMBABLE.isTagged(m) || m == Material.COBWEB || m == Material.POWDER_SNOW || m == Material.BUBBLE_COLUMN
                            || m == Material.SCAFFOLDING || m == Material.HONEY_BLOCK || m == Material.SLIME_BLOCK || m == Material.SWEET_BERRY_BUSH) return true;
                }
        return false;
    }

    /**
     * The ground around the player has reached their game. Until it has, the game holds them still in the air,
     * which looks exactly like hovering (walking into freshly generated land does this).
     */
    private static boolean terrainSent(Player p) {
        Location l = p.getLocation();
        int cx = l.getBlockX() >> 4, cz = l.getBlockZ() >> 4;
        for (int dx = -1; dx <= 1; dx++)
            for (int dz = -1; dz <= 1; dz++)
                if (!p.isChunkSent(org.bukkit.Chunk.getChunkKey(cx + dx, cz + dz))) return false;
        return true;
    }

    /**
     * Hovering or flying up for too long without anything holding you: 1.5 s in the air without falling (a jump
     * reaches its top and falls again well within that), checked 4 times a second.
     */
    private void airCheck() {
        if (!on()) return;
        long now = System.currentTimeMillis();
        for (Player p : Bukkit.getOnlinePlayers()) {
            State s = st(p);
            Location l = p.getLocation();
            boolean checked = movementWorld(p.getWorld()) && !freeMover(p);
            if (!checked || exempt(p) || supported(p) || !terrainSent(p)) {
                s.airTicks = 0;
                s.lastY = l.getY();
                if (checked && grounded(p)) s.safe = l.clone();
                continue;
            }
            // a slime or bed bounce just now: a long climb is fine
            if (now - s.bouncedAt < 3000) {
                s.airTicks = 0;
                s.lastY = l.getY();
                continue;
            }
            s.airTicks += 5;
            // after 1.5 s in the air a real fall is well over a block in these 5 ticks: slow gliding hacks stay under it
            double fell = s.lastY - l.getY();
            s.lastY = l.getY();
            if (s.airTicks >= 30 && fell < 0.4) {
                flag(p, Check.FLY, 2, (fell < 0.05 ? "hover " : "glide ") + s.airTicks + "t @" + p.getWorld().getName());
                setback(p);
            }
        }
    }

    private void setback(Player p) {
        State s = st(p);
        if (s.safe != null && s.safe.getWorld().equals(p.getWorld())) {
            Location to = s.safe.clone();
            to.setYaw(p.getLocation().getYaw());
            to.setPitch(p.getLocation().getPitch());
            p.teleport(to);
        }
        s.airTicks = 0;
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onMove(PlayerMoveEvent e) {
        if (!on() || !e.hasChangedPosition()) return;
        Player p = e.getPlayer();
        State s = st(p);
        Location from = e.getFrom(), to = e.getTo();
        Material under = from.clone().add(0, -0.6, 0).getBlock().getType();
        if (under == Material.SLIME_BLOCK || Tag.BEDS.isTagged(under) || under == Material.HONEY_BLOCK) s.bouncedAt = System.currentTimeMillis();
        if (!movementWorld(p.getWorld()) || freeMover(p) || exempt(p)) {
            s.speedStreak = 0;
            s.windowStart = 0;
            s.slowWindows = 0;
            return;
        }
        // a jump lifts you 0.42 at most; more in one move, with nothing that bounces, is a high jump or a step hack
        double rise = to.getY() - from.getY();
        if (rise > 0.8 && System.currentTimeMillis() - s.bouncedAt > 2000 && !p.isSwimming() && !from.getBlock().isLiquid()) {
            flag(p, Check.FLY, 1.5, String.format("rise %.2f @%s", rise, p.getWorld().getName()));
            e.setTo(from);
            return;
        }
        double dx = to.getX() - from.getX(), dz = to.getZ() - from.getZ();
        double dist = Math.sqrt(dx * dx + dz * dz);
        // a sprint jump is about 0.6 blocks a tick; the player's own speed (attribute, walk speed, potions) scales it
        double max = 0.72;
        var attr = p.getAttribute(org.bukkit.attribute.Attribute.MOVEMENT_SPEED);
        if (attr != null) max *= Math.max(1, attr.getValue() / 0.1);
        max *= Math.max(1, p.getWalkSpeed() / 0.2f);
        PotionEffect speed = p.getPotionEffect(PotionEffectType.SPEED);
        if (speed != null && attr == null) max *= 1 + 0.2 * (speed.getAmplifier() + 1);
        if (p.hasPotionEffect(PotionEffectType.DOLPHINS_GRACE) || p.isSwimming()) max += 0.6;
        if (Tag.ICE.isTagged(under) || under == Material.BLUE_ICE) max += 0.6;
        if (under == Material.SLIME_BLOCK) max += 0.4;
        if (Tag.SOUL_SPEED_BLOCKS.isTagged(under)) max += 0.4;
        // a lagging client sends several ticks of movement at once
        max += Math.min(p.getPing(), 400) / 1000.0 * 0.6;
        if (dist > max) {
            if (++s.speedStreak >= 4) {
                flag(p, Check.SPEED, 1 + (dist - max) * 3, String.format("%.2f > %.2f b/t @%s", dist, max, p.getWorld().getName()));
                e.setTo(from);
                s.speedStreak = 0;
            }
        } else if (s.speedStreak > 0) {
            s.speedStreak--;
        }
        sustained(p, s, dist, max / 0.72, under);
    }

    /**
     * Speed over a whole second: single moves leave room for jumps and lag, but nobody averages more than about 7.2
     * blocks a second by sprint-jumping, so a mild speed hack shows here. Two seconds in a row, to be sure.
     */
    private void sustained(Player p, State s, double dist, double scale, Material under) {
        long now = System.currentTimeMillis();
        if (s.windowStart == 0) {
            s.windowStart = now;
            s.windowDist = 0;
            return;
        }
        s.windowDist += dist;
        long ms = now - s.windowStart;
        if (ms < 1000) return;
        double perSecond = s.windowDist * 1000 / ms;
        s.windowStart = now;
        s.windowDist = 0;
        double limit = 8.8 * scale;
        boolean slippery = Tag.ICE.isTagged(under) || under == Material.SLIME_BLOCK || Tag.SOUL_SPEED_BLOCKS.isTagged(under);
        if (slippery || p.isSwimming() || p.hasPotionEffect(PotionEffectType.DOLPHINS_GRACE)) {
            s.slowWindows = 0;
            return;
        }
        if (perSecond <= limit) {
            s.slowWindows = 0;
            return;
        }
        if (++s.slowWindows >= 2) flag(p, Check.SPEED, 2 + (perSecond - limit) * 0.5, String.format("%.1f > %.1f b/s @%s", perSecond, limit, p.getWorld().getName()));
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onVelocity(PlayerVelocityEvent e) {
        // knockback, explosions, wind charges, fireball jumps, launch pads and leaps of the games
        exempt(e.getPlayer(), 2500 + (long) (e.getVelocity().length() * 1500));
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onDamaged(EntityDamageEvent e) {
        if (e.getEntity() instanceof Player p) exempt(p, 1000);
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onTeleport(PlayerTeleportEvent e) {
        exempt(e.getPlayer(), 2000);
        st(e.getPlayer()).safe = e.getTo().clone();
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onWorld(org.bukkit.event.player.PlayerChangedWorldEvent e) {
        exempt(e.getPlayer(), 3000);
    }

    @EventHandler
    public void onRespawn(PlayerRespawnEvent e) {
        exempt(e.getPlayer(), 3000);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        states.remove(e.getPlayer().getUniqueId());
    }

    // ---------------------------------------------------------------- combat

    /**
     * Only real melee hits are checked: the attack the client sends (Paper's pre-attack event). Damage the games
     * deal themselves - guns, thrown knives, explosions, traps - also comes "from" a player, but it is no hit of
     * theirs and never counts. Hits a game already cancelled (a gun shooting instead of hitting) don't count either.
     */
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onHit(io.papermc.paper.event.player.PrePlayerAttackEntityEvent e) {
        Player p = e.getPlayer();
        if (!on() || !e.willAttack() || !(e.getAttacked() instanceof LivingEntity target) || p.getGameMode() == GameMode.CREATIVE
                || p.getGameMode() == GameMode.SPECTATOR || target == p || !target.getWorld().equals(p.getWorld())) return;
        // what the games put in the world to hit (trucks, drones, bots, dummies, big hitboxes, NPCs) is no fight:
        // the checks are for players, and for mobs where they are worth farming
        World world = p.getWorld();
        if (!(target instanceof Player) && !plugin.survival().isSurvival(world) && !plugin.skyblock().isSkyblock(world)) return;
        if (plugin.duty().isOnDuty(p) || lagging(p)) return;
        // a gun in the factory shoots: the game has taken the click already, whatever else happens to it
        String held = Items.tag(p.getInventory().getItemInMainHand());
        if (held != null && held.startsWith("rf_gun:")) return;
        State s = st(p);
        long now = System.currentTimeMillis();
        Location eye = p.getEyeLocation();
        BoundingBox box = target.getBoundingBox().expand(0.1);
        Vector ev = eye.toVector();
        Vector closest = new Vector(clamp(ev.getX(), box.getMinX(), box.getMaxX()), clamp(ev.getY(), box.getMinY(), box.getMaxY()), clamp(ev.getZ(), box.getMinZ(), box.getMaxZ()));
        double reach = ev.distance(closest);

        // reach: the player's own attack range (3 by default) and some room for lag and a moving target
        var range = p.getAttribute(org.bukkit.attribute.Attribute.ENTITY_INTERACTION_RANGE);
        double base = range != null ? range.getValue() : 3;
        Vector moving = target.getVelocity();
        double allowed = base + 0.45 + Math.min(p.getPing(), 300) / 1000.0 * 1.5 + Math.min(1, moving.length());
        if (reach > allowed) {
            // once can be a position that is just out of date; it takes a far hit or a few in a row to count
            if (now - s.reachStrikeAt > 8000) s.reachStrikes = 0;
            s.reachStrikeAt = now;
            boolean sure = reach > allowed + 1 || ++s.reachStrikes >= 3;
            if (sure) {
                e.setCancelled(true);
                flag(p, Check.REACH, 1 + (reach - allowed) * 3, String.format("%.2f > %.2f blocks @%s", reach, allowed, world.getName()));
                return;
            }
        }

        // angle: hitting something far outside where you are looking (measured to the nearest point of its hitbox)
        Vector toTarget = closest.clone().subtract(ev);
        if (toTarget.lengthSquared() > 1.5) {
            double angle = Math.toDegrees(eye.getDirection().angle(toTarget.normalize()));
            if (angle > 75) {
                e.setCancelled(true);
                flag(p, Check.KILLAURA, 2, String.format("angle %.0f°", angle));
                return;
            }
        }

        // hitting through a wall: blocked to the nearest point and to the middle of the target alike
        if (reach > 1 && blocked(p, eye, closest, reach) && blocked(p, eye, box.getCenter(), ev.distance(box.getCenter()))) {
            e.setCancelled(true);
            flag(p, Check.WALLHIT, 2, "through a wall");
            return;
        }

        // switching between targets faster than a human can
        if (s.lastTarget != null && !s.lastTarget.equals(target.getUniqueId()) && now - s.lastTargetAt < 120) {
            flag(p, Check.KILLAURA, 2, "multi-aura " + (now - s.lastTargetAt) + "ms");
        }
        s.lastTarget = target.getUniqueId();
        s.lastTargetAt = now;

        // too many hits per second
        s.hits.addLast(now);
        while (!s.hits.isEmpty() && now - s.hits.peekFirst() > 1000) s.hits.removeFirst();
        if (s.hits.size() > 16) flag(p, Check.KILLAURA, 1, s.hits.size() + " hits/s");
    }

    private static boolean blocked(Player p, Location eye, Vector to, double dist) {
        Vector dir = to.clone().subtract(eye.toVector());
        if (dir.lengthSquared() < 1e-6) return false;
        RayTraceResult ray = p.getWorld().rayTraceBlocks(eye, dir.normalize(), Math.max(0, dist - 0.2), FluidCollisionMode.NEVER, true);
        return ray != null && ray.getHitBlock() != null && ray.getHitBlock().getType().isOccluding();
    }

    private static double clamp(double v, double min, double max) {
        return Math.max(min, Math.min(max, v));
    }

    // ---------------------------------------------------------------- x-ray monitor

    private static boolean valuable(Material m) {
        return m == Material.DIAMOND_ORE || m == Material.DEEPSLATE_DIAMOND_ORE || m == Material.ANCIENT_DEBRIS
                || m == Material.EMERALD_ORE || m == Material.DEEPSLATE_EMERALD_ORE;
    }

    private static boolean filler(Material m) {
        return m == Material.STONE || m == Material.DEEPSLATE || m == Material.NETHERRACK || m == Material.TUFF
                || m == Material.ANDESITE || m == Material.DIORITE || m == Material.GRANITE || m == Material.BASALT || m == Material.BLACKSTONE;
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBreak(BlockBreakEvent e) {
        Player p = e.getPlayer();
        Material m = e.getBlock().getType();
        if (!on() || !plugin.survival().isSurvival(p.getWorld()) || p.getGameMode() != GameMode.SURVIVAL) return;
        boolean ore = valuable(m);
        if (!ore && !filler(m)) return;
        State s = st(p);
        long now = System.currentTimeMillis();
        s.mined.addLast(new long[]{now, ore ? 1 : 0});
        while (!s.mined.isEmpty() && now - s.mined.peekFirst()[0] > 15 * 60_000L) s.mined.removeFirst();
        if (!ore) return;
        int ores = 0, stone = 0;
        for (long[] x : s.mined) if (x[1] == 1) ores++; else stone++;
        // legit mining digs a lot of stone per diamond; X-ray goes almost straight to the ores
        if (ores >= 12 && ores * 12 > stone && now - s.xrayAlertAt > 10 * 60_000L) {
            s.xrayAlertAt = now;
            flag(p, Check.XRAY, 10, ores + " ores / " + stone + " stone in 15 min");
        }
    }
}
