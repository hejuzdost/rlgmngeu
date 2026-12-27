package eu.theredline.core.dis;

import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.Entity;
import org.bukkit.entity.FallingBlock;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Player;
import org.bukkit.entity.Wither;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Vector;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;

/** One disaster while it runs. Everything it does stays below the viewing room and goes away with it. */
final class DisEvent {
    enum Kind {
        TORNADO(Material.WHITE_WOOL, 70), FLOOD(Material.WATER_BUCKET, 75), LAVA(Material.LAVA_BUCKET, 75), EARTHQUAKE(Material.CRACKED_STONE_BRICKS, 60),
        METEORS(Material.MAGMA_BLOCK, 60), ACID(Material.LIME_DYE, 60), LIGHTNING(Material.LIGHTNING_ROD, 60), BLIZZARD(Material.SNOWBALL, 70),
        SANDSTORM(Material.SAND, 70), VOLCANO(Material.BASALT, 75), TSUNAMI(Material.BLUE_ICE, 60), WILDFIRE(Material.FLINT_AND_STEEL, 75),
        SINKHOLES(Material.BLACK_CONCRETE, 60),
        WITHER(Material.WITHER_SKELETON_SKULL, 60), GRAVITY(Material.FEATHER, 60), BLACKHOLE(Material.ENDER_EYE, 65),
        GAS(Material.SLIME_BALL, 70), ICEAGE(Material.PACKED_ICE, 65),
        LASER(Material.REDSTONE_BLOCK, 60), RADIATION(Material.GLOWSTONE_DUST, 70),
        UFO(Material.BEACON, 65), WARDEN(Material.SCULK_SHRIEKER, 70), HURRICANE(Material.WIND_CHARGE, 60), GEYSERS(Material.HEART_OF_THE_SEA, 60),
        VIRUS(Material.FERMENTED_SPIDER_EYE, 70),
        // those with a rule of their own (DisWild)
        CRUMBLE(Material.RED_TERRACOTTA, 60), FLARE(Material.SUNFLOWER, 70), COMET(Material.FIRE_CHARGE, 65), STAMPEDE(Material.SADDLE, 65), SCULK(Material.SCULK, 70),
        VACUUM(Material.GLASS_BOTTLE, 70), LASERWALL(Material.RED_STAINED_GLASS_PANE, 75), TIMEBOMB(Material.TNT, 70), BLOODMOON(Material.ZOMBIE_HEAD, 70);

        /** What nature does comes most of the time, the rest in every third round or so. */
        static final Set<Kind> NATURE = java.util.EnumSet.of(TORNADO, FLOOD, LAVA, EARTHQUAKE, METEORS, ACID, LIGHTNING, BLIZZARD, SANDSTORM, VOLCANO, TSUNAMI, WILDFIRE, SINKHOLES,
                GAS, HURRICANE, GEYSERS, VIRUS, CRUMBLE, FLARE, COMET, STAMPEDE);

        /** Pairs that would leave nobody a chance: never drawn together (whoever orders them gets them). */
        boolean clashes(Kind o) {
            return this == o || never(o) || o.never(this);
        }

        private boolean never(Kind o) {
            return switch (this) {
                case VACUUM -> o == FLOOD || o == LAVA || o == GAS || o == TSUNAMI || o == RADIATION || o == BLACKHOLE || o == WARDEN;
                case BLACKHOLE -> o == RADIATION || o == CRUMBLE;
                case WARDEN -> o == CRUMBLE || o == LASERWALL || o == SCULK || o == TIMEBOMB;
                case TIMEBOMB -> o == VIRUS || o == LAVA;
                case LASERWALL -> o == LAVA || o == TSUNAMI || o == FLOOD;
                case SCULK -> o == LAVA || o == GAS;
                case RADIATION -> o == VOLCANO;
                case FLOOD -> o == LAVA;
                default -> false;
            };
        }

        /** A disaster from an old order; those that are gone now come as the nearest thing there is. */
        static Kind of(String name) {
            return switch (name) {
                case "ZOMBIES", "SKELETONS", "SPIDERS", "CREEPERS", "BEES", "PHANTOMS", "DARKNESS" -> BLOODMOON;
                case "BOMBS", "ANVILS", "HAIL" -> COMET;
                default -> valueOf(name);
            };
        }

        final Material icon;
        final int seconds;

        Kind(Material icon, int seconds) {
            this.icon = icon;
            this.seconds = seconds;
        }

        String key() {
            return "dis.kind." + name().toLowerCase();
        }
    }

    private static final int Y = DisMaps.Y;
    static final int EDGE = 42, TOP = Y + 44;
    private static final int MAX_MOBS = 36, MAX_FALLING = 70;

    final Kind kind;
    private final Disasters g;
    private final World w;
    private final Random rnd;
    private int t;
    private final DisWild wild;
    private final List<Mob> mobs = new ArrayList<>();
    /** Falling things in flight and what they do when they land. */
    private final Map<UUID, double[]> falling = new HashMap<>();
    private final Map<UUID, Integer> hitAt = new HashMap<>();
    // the state of whichever disaster this is
    private double cx, cz, dirX, dirZ;
    private int level, phase, wave;
    private final List<int[]> holes = new ArrayList<>(), strikes = new ArrayList<>();
    private final Set<Long> burning = new HashSet<>();
    private final Map<Long, Integer> burnAt = new HashMap<>();

    DisEvent(Disasters g, Kind kind, World w, Random rnd) {
        this.g = g;
        this.kind = kind;
        this.w = w;
        this.rnd = rnd;
        this.wild = new DisWild(this, g, w, rnd);
    }

    private List<Player> alive() { return g.aliveOnline(); }
    /** Still in the round (a hit may just have sent them to the lobby, where nothing may push them about). */
    boolean in(Player p) { return g.aliveOnline().contains(p); }
    int rx() { return rnd.nextInt(EDGE * 2 - 3) - EDGE + 2; }
    /** How much of its time is over, 0 to 1. */
    double share() { return Math.min(1, t / (kind.seconds * 20.0)); }
    /** Everything hurts more the longer it goes on, up to half as much again. */
    void hurt(Player p, double amount, DisPerks.Hurt by) {
        p.setNoDamageTicks(0);
        p.damage(amount * (1 + 0.5 * share()) * g.perks().resist(p, by));
    }
    void hurt(Player p, double amount) { hurt(p, amount, DisPerks.Hurt.OTHER); }
    /** Seen from everywhere, the lobby too (a usual particle only shows 32 blocks away). */
    <T> void big(Particle p, double x, double y, double z, int n, double ox, double oy, double oz, double speed, T data) {
        w.spawnParticle(p, x, y, z, n, ox, oy, oz, speed, data, true);
    }
    private void push(Player p, Vector v) { p.setVelocity(p.getVelocity().add(v.multiply(g.perks().pull(p)))); }
    /** The highest a flood may go (blocks above the ground), so that there is still somewhere dry to stand. */
    private int cap(int up) { return g.dryLevel(Y + up); }

    /** The highest solid block at x, z (below the viewing room), or -1 over a hole. */
    int top(int x, int z) {
        for (int y = TOP; y >= Y - 8; y--) {
            Material m = w.getBlockAt(x, y, z).getType();
            if (!m.isAir() && m != Material.BARRIER && !m.name().endsWith("_PANE") && m != Material.FIRE) return y;
        }
        return -1;
    }

    boolean outdoors(Player p) {
        Location l = p.getLocation();
        for (int y = l.getBlockY() + 2; y <= TOP; y++) if (w.getBlockAt(l.getBlockX(), y, l.getBlockZ()).getType().isSolid()) return false;
        return true;
    }

    /** Where somebody has been sitting under a roof (x, z), since when, and whether it is about to give way. */
    private final Map<UUID, double[]> sitting = new HashMap<>();

    /** No roof holds for ever: after {@code limit} ticks in one place it creaks, two seconds later it comes down. */
    private void restless(int limit) {
        if (t % 5 != 0) return;
        for (Player p : alive()) {
            Location l = p.getLocation();
            double[] s = sitting.get(p.getUniqueId());
            if (s == null || outdoors(p) || Math.hypot(l.getX() - s[0], l.getZ() - s[1]) > 6) {
                sitting.put(p.getUniqueId(), new double[]{l.getX(), l.getZ(), t, 0});
                continue;
            }
            if (t - s[2] < limit) continue;
            if (s[3] == 0) {
                s[3] = t;
                p.playSound(l, Sound.BLOCK_WOOD_BREAK, 1.2f, 0.5f);
            }
            w.spawnParticle(Particle.BLOCK, l.clone().add(0, 2.2, 0), 25, 2, 0.2, 2, Material.GRAVEL.createBlockData());
            p.sendActionBar(eu.theredline.core.Text.mm(eu.theredline.core.Lang.t(p, "dis.roof.gives")));
            if (t - s[3] < 40) continue;
            sitting.remove(p.getUniqueId());
            openRoof(l, 3, true);
        }
    }

    /** Everything over somebody's head goes, up to the sky. */
    void openRoof(Location l, int r, boolean debris) {
        int x = l.getBlockX(), z = l.getBlockZ();
        for (int dx = -r; dx <= r; dx++) for (int dz = -r; dz <= r; dz++) {
            if (dx * dx + dz * dz > r * r + 1) continue;
            for (int y = l.getBlockY() + 2; y <= TOP; y++) {
                Material m = w.getBlockAt(x + dx, y, z + dz).getType();
                if (m.isAir()) continue;
                set(x + dx, y, z + dz, Material.AIR);
                if (debris && m.isSolid() && falling.size() < 50 && rnd.nextInt(8) == 0) drop(m, x + dx, z + dz, y, new Vector(0, -0.1, 0), 0, 1.4, 3);
            }
        }
        w.playSound(l, debris ? Sound.ENTITY_GENERIC_EXPLODE : Sound.BLOCK_FIRE_EXTINGUISH, 1f, 0.8f);
    }

    private static boolean inBounds(int x, int y, int z) {
        return Math.abs(x) <= EDGE + 6 && Math.abs(z) <= EDGE + 6 && y <= TOP && y >= Y - 9;
    }

    void set(int x, int y, int z, Material m) {
        if (inBounds(x, y, z)) w.getBlockAt(x, y, z).setType(m, false);
    }

    void sound(Sound s, float vol, float pitch) {
        for (Player p : g.onlinePlayers()) p.playSound(p.getLocation(), s, vol, pitch);
    }

    // ---------------------------------------------------------------- falling things

    /** Something falling on (x, z): explodes with {@code power}, or hurts everyone within {@code hitR} by {@code dmg}. */
    void drop(Material m, double x, double z, double y, Vector vel, double power, double hitR, double dmg) {
        if (falling.size() >= MAX_FALLING) return;
        Location at = new Location(w, x + 0.5, y, z + 0.5);
        FallingBlock fb = w.spawn(at, FallingBlock.class, f -> {
            f.setBlockData(m.createBlockData());
            f.setDropItem(false);
            f.setHurtEntities(false);
            f.setPersistent(false);
            f.addScoreboardTag(Disasters.TAG);
            f.setVelocity(vel);
        });
        falling.put(fb.getUniqueId(), new double[]{power, hitR, dmg});
    }

    /** Aimed at somebody half the time, so standing about in a corner is no plan; less often when only a few are left to take it all. */
    int[] aim() {
        List<Player> a = alive();
        if (!a.isEmpty() && rnd.nextDouble() < Math.min(0.5, 0.2 + 0.06 * a.size())) {
            Location l = a.get(rnd.nextInt(a.size())).getLocation();
            return new int[]{l.getBlockX() + rnd.nextInt(7) - 3, l.getBlockZ() + rnd.nextInt(7) - 3};
        }
        return new int[]{rx(), rx()};
    }

    /** A falling thing came down. */
    boolean landed(FallingBlock fb) {
        double[] f = falling.remove(fb.getUniqueId());
        fb.remove();
        if (f == null) return false;
        Location l = fb.getLocation();
        // flown off the map: it must not touch the lobby
        if (Math.abs(l.getX()) > EDGE + 6 || Math.abs(l.getZ()) > EDGE + 6) return true;
        if (f[0] > 0) w.createExplosion(l, (float) f[0], false, true);
        if (f[1] > 0) for (Player p : alive()) if (p.getLocation().distanceSquared(l) < f[1] * f[1]) hurt(p, f[2], DisPerks.Hurt.DEBRIS);
        // embers of a wildfire set alight what they fall on
        if (kind == Kind.WILDFIRE) ignite(l.getBlockX(), l.getBlockY() - 1, l.getBlockZ());
        return true;
    }

    private void sweepFalling() {
        for (Iterator<UUID> it = falling.keySet().iterator(); it.hasNext(); ) {
            Entity e = w.getEntity(it.next());
            if (e == null || !e.isValid() || e.getLocation().getY() < Y - 12) {
                if (e != null) e.remove();
                it.remove();
            }
        }
    }

    // ---------------------------------------------------------------- mobs

    <T extends Mob> void spawn(Class<T> type, int n, java.util.function.Consumer<T> setup) {
        List<Player> a = alive();
        for (int i = 0; i < n && mobs.size() < MAX_MOBS; i++) {
            int x = rx(), z = rx();
            if (!a.isEmpty()) {
                Location near = a.get(rnd.nextInt(a.size())).getLocation();
                double ang = rnd.nextDouble() * Math.PI * 2;
                x = Math.max(-EDGE, Math.min(EDGE, near.getBlockX() + (int) (Math.cos(ang) * 16)));
                z = Math.max(-EDGE, Math.min(EDGE, near.getBlockZ() + (int) (Math.sin(ang) * 16)));
            }
            int y = top(x, z);
            if (y < 0 || w.getBlockAt(x, y, z).isLiquid()) continue;
            T m = w.spawn(new Location(w, x + 0.5, y + 1, z + 0.5), type, mob -> {
                mob.setPersistent(false);
                mob.setRemoveWhenFarAway(false);
                mob.setCanPickupItems(false);
                mob.addScoreboardTag(Disasters.TAG);
                setup.accept(mob);
            });
            mobs.add(m);
            w.spawnParticle(Particle.LARGE_SMOKE, m.getLocation().add(0, 1, 0), 8, 0.3, 0.5, 0.3, 0.02);
        }
    }

    private void aimMobs() {
        mobs.removeIf(m -> !m.isValid());
        List<Player> a = alive();
        if (a.isEmpty()) return;
        for (Mob m : mobs) {
            Player best = null;
            double d = Double.MAX_VALUE;
            for (Player p : a) {
                double k = p.getLocation().distanceSquared(m.getLocation());
                if (k < d) { d = k; best = p; }
            }
            m.setTarget(best);
        }
    }

    // ---------------------------------------------------------------- start, every tick, end

    void start() {
        cx = rx() * 0.5;
        cz = rx() * 0.5;
        double a = rnd.nextDouble() * Math.PI * 2;
        dirX = Math.cos(a);
        dirZ = Math.sin(a);
        sky();
        wild.start();
        switch (kind) {
            case UFO -> { cx = 0; cz = 0; dirX = 0; dirZ = 0; }
            case TSUNAMI -> { dirX = rnd.nextBoolean() ? 1 : -1; level = (int) (-dirX * (EDGE + 5)); }
            case RADIATION -> level = EDGE + 4;
            // the flood comes from below: first cellars and pits, then the streets
            case FLOOD, LAVA -> level = Y - 5;
            case GAS -> level = Y;
            // over the edge of the map it comes in, a volcano grows in one of the corners
            case TORNADO -> { cx = dirX * (EDGE - 2); cz = dirZ * (EDGE - 2); dirX = -dirX; dirZ = -dirZ; }
            case VOLCANO -> { cx = rnd.nextBoolean() ? 25 : -25; cz = rnd.nextBoolean() ? 25 : -25; }
            case BLACKHOLE -> { cx = 0; cz = 0; level = 2; }
            case ICEAGE -> level = 0;
            default -> {}
        }
    }

    /** The weather and the time of day of this disaster (again when another one of the round has just ended and cleared the sky). */
    void sky() {
        switch (kind) {
            case ACID, BLIZZARD -> { w.setStorm(true); w.setWeatherDuration(20 * 200); }
            case LIGHTNING, HURRICANE -> { w.setStorm(true); w.setThundering(true); w.setWeatherDuration(20 * 200); w.setThunderDuration(20 * 200); }
            // the undead burn by day: their disaster comes at night
            case BLOODMOON, VACUUM, WARDEN -> w.setTime(18000);
            case UFO -> w.setTime(15000);
            default -> {}
        }
    }

    void tick() {
        t++;
        if (t % 20 == 0) sweepFalling();
        if (t % 40 == 0) aimMobs();
        switch (kind) {
            case TORNADO -> tornado();
            case FLOOD -> rising(Material.WATER, 17);
            case LAVA -> rising(Material.LAVA, 12);
            case EARTHQUAKE -> quake();
            case METEORS -> { if (t % (share() < 0.5 ? 12 : 9) == 0) meteor(3.5f); }
            case ACID -> acid();
            case LIGHTNING -> lightning();
            case BLIZZARD -> blizzard();
            case SANDSTORM -> sandstorm();
            case VOLCANO -> volcano();
            case TSUNAMI -> tsunami();
            case WILDFIRE -> wildfire();
            case SINKHOLES -> sinkholes();
            case WITHER -> wither();
            case GRAVITY -> gravity();
            case BLACKHOLE -> blackHole();
            case GAS -> gas();
            case ICEAGE -> iceAge();
            case LASER -> laser();
            case RADIATION -> radiation();
            case UFO -> ufo();
            case WARDEN -> warden();
            case HURRICANE -> hurricane();
            case GEYSERS -> geysers();
            case VIRUS -> virus();
            default -> wild.tick(t);
        }
    }

    void end() {
        for (Player p : g.onlinePlayers()) if (sick.contains(p.getUniqueId()) || kind == Kind.VIRUS) p.setGlowing(false);
        sick.clear();
        wild.end();
        cracks.clear();
        mobs.forEach(Entity::remove);
        mobs.clear();
        wardens.forEach(Entity::remove);
        wardens.clear();
        lifted.forEach(Entity::remove);
        lifted.clear();
        for (UUID u : falling.keySet()) {
            Entity e = w.getEntity(u);
            if (e != null) e.remove();
        }
        falling.clear();
        w.setStorm(false);
        w.setThundering(false);
        w.setTime(6000);
    }

    // ---------------------------------------------------------------- what nature does, and what it does not

    private void tornado() {
        cx += Math.signum(dirX) * 0.24 + (rnd.nextDouble() - 0.5) * 0.15;
        cz += Math.signum(dirZ) * 0.24 + (rnd.nextDouble() - 0.5) * 0.15;
        if (Math.abs(cx) > EDGE - 6) dirX = -Math.signum(cx) * Math.max(0.3, Math.abs(dirX));
        if (Math.abs(cz) > EDGE - 6) dirZ = -Math.signum(cz) * Math.max(0.3, Math.abs(dirZ));
        double reach = 18 + 7 * share();
        // heading for somebody now and then
        List<Player> a = alive();
        if (t % 60 == 0 && !a.isEmpty()) {
            Location l = a.get(rnd.nextInt(a.size())).getLocation();
            dirX = l.getX() - cx;
            dirZ = l.getZ() - cz;
        }
        for (int y = 0; y < 36; y += 2) {
            double rad = 1 + y * 0.28, ang = t * 0.5 + y * 0.6;
            if ((t + y / 2) % 2 == 0) big(Particle.CLOUD, cx + Math.cos(ang) * rad, Y + y, cz + Math.sin(ang) * rad, 2, 0.3, 0.3, 0.3, 0, null);
            else big(Particle.LARGE_SMOKE, cx - Math.cos(ang) * rad, Y + y, cz - Math.sin(ang) * rad, 2, 0.3, 0.3, 0.3, 0, null);
        }
        if (t % 40 == 0) sound(Sound.ITEM_ELYTRA_FLYING, 0.5f, 0.6f);
        for (Player p : a) {
            Vector to = new Vector(cx - p.getLocation().getX(), 0, cz - p.getLocation().getZ());
            double d = to.length();
            if (d > reach || d < 0.01) continue;
            Vector dir = to.clone().normalize();
            Vector spin = new Vector(-dir.getZ(), 0, dir.getX());
            // behind walls and under a roof it has much less to hold on to
            boolean out = outdoors(p);
            double power = (reach - d) / reach * (out ? 1.15 : 0.6);
            push(p, dir.multiply(0.14 * power).add(spin.multiply(0.2 * power)).add(new Vector(0, !out ? 0 : d < 7 ? 0.18 : 0.02, 0)));
            if (d < 7 && t % 20 == 0) hurt(p, out ? 3 : 1.5, DisPerks.Hurt.WIND);
        }
        if (t % 2 == 0) for (int i = 0; i < 9 + 6 * share(); i++) {
            double ang = rnd.nextDouble() * Math.PI * 2, rad = rnd.nextDouble() * 7;
            int x = (int) (cx + Math.cos(ang) * rad), z = (int) (cz + Math.sin(ang) * rad), y = top(x, z);
            if (y <= Y - 3) continue;
            Block b = w.getBlockAt(x, y, z);
            Material m = b.getType();
            b.setType(Material.AIR, false);
            if (m.isSolid() && falling.size() < 30 && rnd.nextBoolean()) {
                drop(m, x, z, y + 1, new Vector((rnd.nextDouble() - 0.5) * 1.2, 0.9 + rnd.nextDouble() * 0.5, (rnd.nextDouble() - 0.5) * 1.2), 0, 1.5, 3);
            }
        }
    }

    /** Seconds each player has been in the water without a break. */
    private final Map<UUID, Integer> soaked = new HashMap<>();

    /** Water or lava coming up all over, faster while it is still under the ground; it stops while there is a dry floor left. */
    private void rising(Material m, int up) {
        int end = Math.max(cap(up), Y + 3);
        int every = level < Y ? 12 : Math.max(20, (kind.seconds * 20 - 260) / Math.max(1, end - Y));
        if (t % every == 0 && level < end) {
            level++;
            for (int x = -EDGE - 6; x <= EDGE + 6; x++) for (int z = -EDGE - 6; z <= EDGE + 6; z++) {
                Block b = w.getBlockAt(x, level, z);
                if (b.isPassable() && !b.isLiquid()) b.setType(m, false);
            }
            sound(m == Material.WATER ? Sound.BLOCK_WATER_AMBIENT : Sound.BLOCK_LAVA_POP, 0.8f, 0.8f);
        }
        if (t % 20 != 0) return;
        for (Player p : alive()) {
            boolean in = p.getLocation().getBlock().isLiquid(), under = p.getEyeLocation().getBlock().isLiquid();
            if (m == Material.LAVA) {
                if (under) hurt(p, 4, DisPerks.Hurt.FIRE);
                continue;
            }
            // floating about is no way out: after four seconds the cold water takes its toll
            int cold = in ? soaked.merge(p.getUniqueId(), 1, Integer::sum) : 0;
            if (!in) soaked.remove(p.getUniqueId());
            if (cold == 3) p.sendActionBar(eu.theredline.core.Text.mm(eu.theredline.core.Lang.t(p, "dis.flood.cold")));
            if (under) hurt(p, 3, DisPerks.Hurt.WATER);
            else if (cold > 4) hurt(p, 1.5, DisPerks.Hurt.WATER);
        }
    }

    /** Where the next shock breaks something: x, z, ticks left, 1 = a building comes down / 0 = the ground opens, its direction. */
    private final List<int[]> cracks = new ArrayList<>();

    /**
     * Earthquake: a shock every four seconds, each worse than the last. Before each one dust trickles from the buildings that will not hold and the
     * ground shows where it will open, so there is a moment to get out; then a corner of the house falls down.
     */
    private void quake() {
        int c = t % 80;
        if (c == 40) {
            sound(Sound.BLOCK_DEEPSLATE_BREAK, 0.8f, 0.5f);
            for (int i = 0; i < 5 + (int) (4 * share()) + alive().size() / 6; i++) {
                int[] best = null;
                // the tallest of a few places, half of them near players
                for (int k = 0; k < 6; k++) {
                    int[] a = aim();
                    if (best == null || top(a[0], a[1]) > top(best[0], best[1])) best = a;
                }
                if (top(best[0], best[1]) > Y + 2) cracks.add(new int[]{best[0], best[1], 40, 1, 0});
            }
            for (int i = 0; i <= (share() > 0.5 ? 1 : 0); i++) {
                int[] a = aim();
                cracks.add(new int[]{a[0], a[1], 40, 0, rnd.nextInt(360)});
            }
        }
        if (c == 58) for (Player p : alive()) {
            p.sendActionBar(eu.theredline.core.Text.mm(eu.theredline.core.Lang.t(p, "dis.quake.duck")));
            p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_BASS, 1f, 0.6f);
        }
        if (c > 60 && t % 3 == 0) for (Player p : alive()) w.spawnParticle(Particle.BLOCK, p.getLocation(), 10, 1.5, 0.1, 1.5, Material.DIRT.createBlockData());
        for (Iterator<int[]> it = cracks.iterator(); it.hasNext(); ) {
            int[] s = it.next();
            boolean house = s[3] == 1;
            double ang = Math.toRadians(s[4]);
            if (--s[2] > 0) {
                if (s[2] % 4 != 0) continue;
                if (house) w.spawnParticle(Particle.BLOCK, s[0] + 0.5, top(s[0], s[1]) + 1, s[1] + 0.5, 30, 2.5, 0.5, 2.5, Material.GRAVEL.createBlockData());
                else for (int k = 0; k < 26; k += 2) w.spawnParticle(Particle.LARGE_SMOKE, s[0] + Math.cos(ang) * k, Y + 1.1, s[1] + Math.sin(ang) * k, 1, 0.2, 0, 0.2, 0);
                continue;
            }
            it.remove();
            if (house) collapse(s[0], s[1], 4 + rnd.nextInt(2));
            else for (int k = 0; k < 26; k++) {
                int fx = (int) (s[0] + Math.cos(ang) * k), fz = (int) (s[1] + Math.sin(ang) * k);
                for (int y = Y + 8; y >= Y - 7; y--) {
                    set(fx, y, fz, Material.AIR);
                    set(fx + 1, y, fz, Material.AIR);
                }
            }
        }
        if (c != 0) return;
        sound(Sound.ENTITY_GENERIC_EXPLODE, 0.7f, 0.5f);
        for (Player p : alive()) {
            // whoever crouches keeps their feet, everyone else is knocked over
            if (p.isSneaking() || !((Entity) p).isOnGround()) continue;
            hurt(p, 2);
            if (in(p)) p.setVelocity(new Vector((rnd.nextDouble() - 0.5) * 0.8, 0.42, (rnd.nextDouble() - 0.5) * 0.8).multiply(g.perks().pull(p)));
        }
    }

    /** The top storey of whatever stands here comes down on those below it. */
    void collapse(int x, int z, int r) {
        int y0 = top(x, z);
        if (y0 <= Y + 1) return;
        for (int dx = -r; dx <= r; dx++) for (int dz = -r; dz <= r; dz++) for (int y = y0 + 2; y >= Math.max(Y + 1, y0 - 5); y--) {
            if (dx * dx + dz * dz + Math.pow((y - y0) / 1.6, 2) > r * r + 0.5 || !inBounds(x + dx, y, z + dz)) continue;
            Material m = w.getBlockAt(x + dx, y, z + dz).getType();
            if (m.isAir()) continue;
            set(x + dx, y, z + dz, Material.AIR);
            if (m.isSolid() && falling.size() < 55 && rnd.nextInt(4) == 0) drop(m, x + dx, z + dz, y, new Vector(0, -0.1, 0), 0, 1.4, 4);
        }
        w.spawnParticle(Particle.CAMPFIRE_COSY_SMOKE, x + 0.5, y0, z + 0.5, 12, r * 0.5, 1, r * 0.5, 0.02);
        w.playSound(new Location(w, x, y0, z), Sound.ENTITY_GENERIC_EXPLODE, 1.4f, 0.7f);
    }

    private void meteor(float power) {
        int[] a = aim();
        drop(Material.MAGMA_BLOCK, a[0], a[1], TOP - 1, new Vector((rnd.nextDouble() - 0.5) * 0.4, -0.9, (rnd.nextDouble() - 0.5) * 0.4), power, 0, 0);
        big(Particle.FLAME, a[0], TOP - 2, a[1], 30, 0.5, 0.5, 0.5, 0.05, null);
    }

    private void acid() {
        restless(240);
        for (Player p : alive()) {
            if (t % 4 == 0 && outdoors(p)) w.spawnParticle(Particle.DUST, p.getLocation().add(0, 3, 0), 12, 2.5, 2, 2.5, 0, new Particle.DustOptions(Color.LIME, 1.2f));
            if (t % 20 == 0 && outdoors(p)) {
                hurt(p, 1.5, DisPerks.Hurt.SKY);
                p.playSound(p.getLocation(), Sound.BLOCK_LAVA_EXTINGUISH, 0.5f, 1.4f);
            }
        }
        // the roofs melt away
        if (t % 8 == 0) for (int i = 0; i < 70; i++) {
            int x = rx(), z = rx(), y = top(x, z);
            if (y > Y - 2) set(x, y, z, Material.AIR);
        }
    }

    private void lightning() {
        if (t % (share() < 0.5 ? 9 : 7) == 0) {
            // of a few places it takes the highest one: a roof, a tree, whoever stands up there
            int[] a = aim();
            for (int i = 0; i < 4; i++) {
                int x = a[0] + rnd.nextInt(17) - 8, z = a[1] + rnd.nextInt(17) - 8;
                if (Math.abs(x) <= EDGE && Math.abs(z) <= EDGE && top(x, z) > top(a[0], a[1]) + 1) a = new int[]{x, z};
            }
            strikes.add(new int[]{a[0], a[1], 24});
        }
        for (Iterator<int[]> it = strikes.iterator(); it.hasNext(); ) {
            int[] s = it.next();
            int y = Math.max(Y, top(s[0], s[1]));
            w.spawnParticle(Particle.ELECTRIC_SPARK, s[0] + 0.5, y + 1.2, s[1] + 0.5, 6, 1, 0.3, 1, 0.02);
            if (--s[2] > 0) continue;
            it.remove();
            Location l = new Location(w, s[0] + 0.5, y + 1, s[1] + 0.5);
            w.strikeLightningEffect(l);
            for (Player p : alive()) if (p.getLocation().distanceSquared(l) < 14) hurt(p, 8);
            for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) if (y > Y - 2) set(s[0] + dx, y, s[1] + dz, Material.AIR);
            set(s[0], Math.max(Y + 1, y), s[1], Material.FIRE);
        }
    }

    private void blizzard() {
        restless(240);
        for (Player p : alive()) {
            w.spawnParticle(Particle.SNOWFLAKE, p.getLocation().add(0, 2, 0), 18, 4, 2, 4, 0.02);
            if (!outdoors(p)) continue;
            p.setFreezeTicks(Math.min(p.getMaxFreezeTicks() + 40, p.getFreezeTicks() + 6));
            p.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, 40, 1, false, false));
            if (t % 30 == 0) hurt(p, 1.5);
        }
        // snow piles up
        if (t % 6 == 0) for (int i = 0; i < 60; i++) {
            int x = rx(), z = rx(), y = top(x, z);
            if (y < 0) continue;
            Block b = w.getBlockAt(x, y, z);
            if (b.getType() == Material.WATER) b.setType(Material.ICE, false);
            else if (b.getType() == Material.SNOW) b.setType(Material.SNOW_BLOCK, false);
            else if (b.getType().isSolid()) w.getBlockAt(x, y + 1, z).setType(Material.SNOW, false);
        }
    }

    private void sandstorm() {
        restless(200);
        if (t % 60 == 0) {
            double a = Math.atan2(dirZ, dirX) + (rnd.nextDouble() - 0.5);
            dirX = Math.cos(a);
            dirZ = Math.sin(a);
        }
        for (Player p : alive()) {
            w.spawnParticle(Particle.BLOCK, p.getLocation().add(0, 1.5, 0), 25, 4, 1.5, 4, Material.SAND.createBlockData());
            if (!outdoors(p)) continue;
            push(p, new Vector(dirX * 0.08, 0, dirZ * 0.08));
            if (t % 40 == 0 && !g.perks().has(p, DisPerks.Gear.MASK)) p.addPotionEffect(new PotionEffect(PotionEffectType.BLINDNESS, 30, 0, false, false));
            if (t % 30 == 0) hurt(p, 1, DisPerks.Hurt.GAS);
        }
        // the dunes grow: first in the streets, then over everything
        if (t % 5 == 0) for (int i = 0; i < 70; i++) {
            int x = rx(), z = rx(), y = top(x, z);
            if (y >= 0 && y < TOP - 1 && w.getBlockAt(x, y, z).getType().isSolid()) w.getBlockAt(x, y + 1, z).setType(Material.SAND, false);
        }
        if (t % 50 == 0) sound(Sound.ITEM_ELYTRA_FLYING, 0.4f, 1.3f);
    }

    private void volcano() {
        int rad = 15;
        // the cone rises in the first seconds
        if (phase < 14 && t % 8 == 0) {
            phase++;
            int r = rad - phase + 1;
            for (int dx = -r; dx <= r; dx++) for (int dz = -r; dz <= r; dz++) {
                if (dx * dx + dz * dz > r * r) continue;
                boolean crater = dx * dx + dz * dz < 6;
                Material m = crater && phase > 11 ? Material.LAVA : phase > 9 && rnd.nextInt(3) == 0 ? Material.MAGMA_BLOCK : Material.BASALT;
                set((int) cx + dx, Y + phase, (int) cz + dz, m);
            }
            sound(Sound.BLOCK_DEEPSLATE_BREAK, 0.9f, 0.5f);
            for (Player p : alive()) {
                Location l = p.getLocation();
                if (Math.hypot(l.getX() - cx, l.getZ() - cz) < r && l.getY() < Y + phase + 1) p.teleport(l.clone().add(0, 1.2, 0));
            }
            return;
        }
        if (phase < 14) return;
        // the far corner is no hiding place either: some of it is thrown right at people
        if (t % 22 == 0) meteor(3f);
        if (t % 7 == 0) {
            big(Particle.LAVA, cx, Y + 16, cz, 30, 1, 1, 1, 0, null);
            big(Particle.CAMPFIRE_COSY_SMOKE, cx, Y + 18, cz, 12, 1, 3, 1, 0.05, null);
            double a = rnd.nextDouble() * Math.PI * 2, s = 0.4 + rnd.nextDouble() * 0.9;
            drop(Material.MAGMA_BLOCK, cx, cz, Y + 18, new Vector(Math.cos(a) * s, 1.1 + rnd.nextDouble() * 0.5, Math.sin(a) * s), 3f, 0, 0);
        }
        if (t % 45 == 0) sound(Sound.ENTITY_GENERIC_EXPLODE, 0.6f, 0.6f);
        // lava runs down the sides
        if (t % 18 == 0) {
            double a = rnd.nextDouble() * Math.PI * 2;
            for (int k = 2; k < 32; k++) {
                int x = (int) (cx + Math.cos(a) * k), z = (int) (cz + Math.sin(a) * k), y = top(x, z);
                if (y > 0) set(x, y + 1, z, Material.LAVA);
            }
        }
    }

    /** The water of the wave, by the column it stands in: only this is taken away again behind it, never the sea or a pool. */
    private final Map<Integer, List<Long>> waveWater = new HashMap<>();

    private static boolean weak(Material m) {
        String n = m.name();
        return n.contains("LEAVES") || n.contains("GLASS") || n.contains("FENCE") || n.contains("PLANKS") || n.contains("WOOL") || n.contains("BARS") || n.startsWith("SPRUCE_") || n.startsWith("OAK_") || n.startsWith("BIRCH_");
    }

    /**
     * Tsunami: wave after wave, the first three each higher than the last, from one side and then from the other. They sweep people along
     * and take windows, fences and wood with them, walls mostly hold; the highest floors stay dry.
     */
    private void tsunami() {
        int height = Math.min(wave == 0 ? 6 : wave == 1 ? 10 : 14, Math.max(4, cap(14) - Y));
        if (phase > 0) {
            if (--phase == 0) {
                wave++;
                dirX = -dirX;
                level = (int) (-dirX * (EDGE + 5));
                sound(Sound.ENTITY_ELDER_GUARDIAN_CURSE, 0.6f, 0.5f);
                say("dis.tsunami.next");
            }
            return;
        }
        if (t % 2 != 0) return;
        int dir = (int) dirX, front = level;
        level += dir;
        List<Long> here = new ArrayList<>();
        for (int z = -EDGE - 6; z <= EDGE + 6; z++) for (int y = Y + 1; y <= Y + height; y++) {
            Block b = w.getBlockAt(front, y, z);
            Material m = b.getType();
            if (b.isLiquid()) continue;
            if (!m.isAir() && !b.isPassable() && rnd.nextInt(100) >= (weak(m) ? 40 : 3)) continue;
            b.setType(Material.WATER, false);
            here.add(DisMaps.pack(front, y, z));
        }
        waveWater.put(front, here);
        drain(front - dir * 3);
        if (t % 6 == 0) {
            big(Particle.SPLASH, front, Y + height, 0, 120, 0.5, 1, EDGE, 0.2, null);
            big(Particle.CLOUD, front, Y + height + 0.5, 0, 25, 0.4, 0.4, EDGE * 0.6, 0.02, null);
            sound(Sound.BLOCK_WATER_AMBIENT, 1f, 0.6f);
        }
        for (Player p : alive()) {
            Location l = p.getLocation();
            if (Math.abs(l.getX() - front) > 2.4 || !l.getBlock().isLiquid() && !p.getEyeLocation().getBlock().isLiquid()) continue;
            p.setVelocity(new Vector(dir * 1.2 * g.perks().pull(p), 0.35, 0));
            if (hitAt.getOrDefault(p.getUniqueId(), -99) < t - 14) {
                hitAt.put(p.getUniqueId(), t);
                hurt(p, 6, DisPerks.Hurt.WATER);
            }
        }
        if (Math.abs(level) > EDGE + 6) {
            // what is left of the wave runs off
            for (int x : new ArrayList<>(waveWater.keySet())) drain(x);
            phase = 60;
        }
    }

    private void drain(int x) {
        List<Long> l = waveWater.remove(x);
        if (l == null) return;
        for (long k : l) {
            Block b = w.getBlockAt(DisMaps.x(k), DisMaps.y(k), DisMaps.z(k));
            if (b.getType() == Material.WATER) b.setType(Material.AIR, false);
        }
    }

    private void wildfire() {
        // the wind carries embers over to where nothing burns yet
        if (t % 14 == 0) {
            int[] a = aim();
            drop(Material.MAGMA_BLOCK, a[0], a[1], TOP - 6, new Vector((rnd.nextDouble() - 0.5) * 0.12, -0.4, (rnd.nextDouble() - 0.5) * 0.12), 0, 1.9, 4);
        }
        if (t == 1 || t % 60 == 0) for (int i = 0; i < 9; i++) {
            int[] a = aim();
            int y = top(a[0], a[1]);
            if (y > 0) ignite(a[0], y, a[1]);
        }
        if (t % 5 != 0) return;
        int done = 0;
        for (Long k : new ArrayList<>(burning)) {
            if (done++ > 120) break;
            int x = DisMaps.x(k), y = DisMaps.y(k), z = DisMaps.z(k);
            if (burnAt.getOrDefault(k, 0) > t) continue;
            burning.remove(k);
            Block b = w.getBlockAt(x, y, z);
            Block above = b.getRelative(0, 1, 0);
            if (above.getType() == Material.FIRE) above.setType(Material.AIR, false);
            if (b.getType() == Material.GRASS_BLOCK) b.setType(Material.COARSE_DIRT, false);
            else if (b.getType().isFlammable()) b.setType(Material.AIR, false);
            for (int[] o : new int[][]{{1, 0, 0}, {-1, 0, 0}, {0, 0, 1}, {0, 0, -1}, {0, 1, 0}, {0, -1, 0}, {1, 1, 0}, {-1, 1, 0}, {0, 1, 1}, {0, 1, -1}, {1, -1, 0}, {-1, -1, 0}, {0, -1, 1}, {0, -1, -1}}) {
                if (rnd.nextInt(100) < 65) ignite(x + o[0], y + o[1], z + o[2]);
            }
        }
        if (t % 40 == 0) sound(Sound.BLOCK_FIRE_AMBIENT, 1f, 0.8f);
    }

    private void ignite(int x, int y, int z) {
        if (!inBounds(x, y, z) || Math.abs(x) > EDGE || Math.abs(z) > EDGE) return;
        long k = DisMaps.pack(x, y, z);
        Block b = w.getBlockAt(x, y, z);
        if (burning.contains(k) || burning.size() > 1500) return;
        boolean grass = b.getType() == Material.GRASS_BLOCK;
        if (!b.getType().isFlammable() && !grass) return;
        burning.add(k);
        burnAt.put(k, t + 30 + rnd.nextInt(40));
        Block above = b.getRelative(0, 1, 0);
        if (above.isPassable() && !above.isLiquid()) above.setType(Material.FIRE, false);
    }

    private void sinkholes() {
        if (t % (share() < 0.5 ? 36 : 28) == 1) {
            int[] a = aim();
            holes.add(new int[]{a[0], a[1], 0, 6 + rnd.nextInt(6)});
        }
        if (t % 9 != 0) return;
        for (int[] h : holes) {
            if (h[2] >= h[3]) continue;
            h[2]++;
            int r = h[2];
            for (int dx = -r - 1; dx <= r + 1; dx++) for (int dz = -r - 1; dz <= r + 1; dz++) {
                double d = Math.hypot(dx, dz);
                if (d <= r) {
                    if (d > r - 1.5) for (int y = TOP; y >= Y - 9; y--) set(h[0] + dx, y, h[1] + dz, Material.AIR);
                } else if (d <= r + 1) {
                    // the edge cracks first
                    int y = top(h[0] + dx, h[1] + dz);
                    if (y > 0 && y <= Y) set(h[0] + dx, y, h[1] + dz, Material.COBBLED_DEEPSLATE);
                }
            }
            w.spawnParticle(Particle.BLOCK, h[0], Y + 1, h[1], 40, r, 0.3, r, Material.DIRT.createBlockData());
            w.playSound(new Location(w, h[0], Y, h[1]), Sound.BLOCK_GRAVEL_BREAK, 2f, 0.5f);
        }
    }

    private void wither() {
        // until it is there: the spot it is tried at may be a hole or water
        if (phase == 0 && t % 20 == 0) spawn(Wither.class, 1, b -> {
            phase = 1;
            b.teleport(new Location(w, cx, Y + 16, cz));
            var hp = b.getAttribute(org.bukkit.attribute.Attribute.MAX_HEALTH);
            if (hp != null) hp.setBaseValue(100);
            b.setHealth(100);
        });
        // what it blasts really falls apart
        if (t % 22 == 0) {
            int[] a = aim();
            int y = top(a[0], a[1]);
            if (y > 0) w.createExplosion(new Location(w, a[0] + 0.5, y + 1, a[1] + 0.5), 2.5f, false, true);
        }
    }

    private void gravity() {
        restless(200);
        int c = t % 90;
        if (c == 1) {
            for (Player p : alive()) {
                p.addPotionEffect(new PotionEffect(PotionEffectType.LEVITATION, 38, 3, false, false));
                p.showTitle(net.kyori.adventure.title.Title.title(net.kyori.adventure.text.Component.empty(), eu.theredline.core.Text.mm(eu.theredline.core.Lang.t(p, "dis.gravity.up")),
                        net.kyori.adventure.title.Title.Times.times(java.time.Duration.ZERO, java.time.Duration.ofMillis(900), java.time.Duration.ofMillis(100))));
            }
            sound(Sound.ENTITY_ENDERMAN_TELEPORT, 0.7f, 0.5f);
        }
        if (c > 1 && c < 36 && t % 3 == 0) for (int i = 0; i < 40; i++) {
            int x = rx(), z = rx(), y = top(x, z);
            if (y <= Y) continue;
            Material m = w.getBlockAt(x, y, z).getType();
            if (!m.isSolid() || falling.size() > 40) continue;
            set(x, y, z, Material.AIR);
            drop(m, x, z, y, new Vector(0, 0.8, 0), 0, 1.3, 3);
        }
    }

    /** How far from the middle the black hole has eaten the map so far, and the columns of the ring it is on. */
    private int eaten;
    private final java.util.ArrayDeque<int[]> eatQueue = new java.util.ArrayDeque<>();

    /**
     * The black hole hangs over the middle and pulls everyone in. It also eats the map: ring after ring from the
     * middle outwards, whole columns from the roofs down to the rock, so by the end only the rim is left and nobody
     * can sit it out in one place.
     */
    private void blackHole() {
        double cy = Y + 16;
        if (t % 45 == 0 && level < 12) level++;
        double share = Math.min(1, t / (kind.seconds * 20 * 0.85));
        int wantR = (int) (share * (EDGE - 8));
        if (eatQueue.isEmpty() && eaten < wantR) {
            eaten++;
            for (int x = -eaten; x <= eaten; x++) for (int z = -eaten; z <= eaten; z++) {
                double d = Math.hypot(x, z);
                if (d <= eaten && d > eaten - 1) eatQueue.add(new int[]{x, z});
            }
            java.util.List<int[]> ring = new ArrayList<>(eatQueue);
            java.util.Collections.shuffle(ring, rnd);
            eatQueue.clear();
            eatQueue.addAll(ring);
        }
        for (int n = 0; n < 16 && !eatQueue.isEmpty(); n++) {
            int[] c = eatQueue.poll();
            int high = top(c[0], c[1]);
            if (high < 0) continue;
            for (int y = high; y >= Y - 12; y--) {
                Material m = w.getBlockAt(c[0], y, c[1]).getType();
                if (m.isAir()) continue;
                set(c[0], y, c[1], Material.AIR);
                // now and then a block flies off into the hole
                if (m.isSolid() && rnd.nextInt(40) == 0) {
                    Vector to = new Vector(cx - c[0], cy - y, cz - c[1]).normalize().multiply(0.9);
                    drop(m, c[0], c[1], y, to, 0, 0, 0);
                }
            }
        }
        big(Particle.PORTAL, cx, cy, cz, 120, level, level, level, 1, null);
        big(Particle.SQUID_INK, cx, cy, cz, 20, level * 0.5, level * 0.5, level * 0.5, 0.01, null);
        double pull = 0.03 + t / (kind.seconds * 20.0) * 0.11;
        for (Player p : alive()) {
            Vector to = new Vector(cx, cy, cz).subtract(p.getLocation().toVector());
            double d = to.length();
            if (d < level + 1) {
                g.eliminate(p);
                continue;
            }
            push(p, to.normalize().multiply(pull));
        }
        if (t % 8 == 0) for (int i = 0; i < 80; i++) {
            double a = rnd.nextDouble() * Math.PI * 2, b = rnd.nextDouble() * Math.PI, r = level + rnd.nextDouble() * 2;
            int x = (int) (cx + Math.cos(a) * Math.sin(b) * r), y = (int) (cy + Math.cos(b) * r), z = (int) (cz + Math.sin(a) * Math.sin(b) * r);
            if (y > Y - 3 && !w.getBlockAt(x, y, z).getType().isAir()) set(x, y, z, Material.AIR);
        }
        if (t % 40 == 0) sound(Sound.BLOCK_PORTAL_AMBIENT, 1f, 0.5f);
    }

    private void gas() {
        int every = kind.seconds * 20 / 19;
        if (t % every == 0 && level < cap(15)) level++;
        for (Player p : alive()) {
            Location l = p.getLocation();
            for (int i = 0; i < 2; i++) w.spawnParticle(Particle.DUST, l.getX(), level - 0.5 + i, l.getZ(), 40, 8, 0.4, 8, 0, new Particle.DustOptions(Color.fromRGB(0x7CB342), 2.2f));
            if (t % 20 == 0 && l.getY() <= level + 0.5) {
                hurt(p, 3, DisPerks.Hurt.GAS);
                if (!g.perks().has(p, DisPerks.Gear.MASK)) p.addPotionEffect(new PotionEffect(PotionEffectType.NAUSEA, 60, 0, false, false));
            }
        }
    }

    private void iceAge() {
        // the frost spreads from the middle, everything underfoot turns to ice
        if (t % 6 == 0 && level < EDGE * 3 / 2) {
            level++;
            int r = level;
            for (int dx = -r; dx <= r; dx++) for (int dz = -r; dz <= r; dz++) {
                double d = Math.hypot(dx, dz);
                if (d > r || d <= r - 1 || Math.abs(dx) > EDGE || Math.abs(dz) > EDGE) continue;
                int y = top(dx, dz);
                if (y > 0) set(dx, y, dz, Material.PACKED_ICE);
            }
        }
        if (t % (share() < 0.5 ? 12 : 8) == 0) {
            int[] a = aim();
            strikes.add(new int[]{a[0], a[1], 16});
        }
        for (Iterator<int[]> it = strikes.iterator(); it.hasNext(); ) {
            int[] s = it.next();
            int y = Math.max(Y, top(s[0], s[1]));
            w.spawnParticle(Particle.SNOWFLAKE, s[0] + 0.5, y + 1, s[1] + 0.5, 5, 0.6, 0.1, 0.6, 0.01);
            if (--s[2] > 0) continue;
            it.remove();
            int h = 3 + rnd.nextInt(5);
            for (int k = 1; k <= h; k++) for (int dx = 0; dx <= (k < h - 1 ? 1 : 0); dx++) for (int dz = 0; dz <= (k < h - 1 ? 1 : 0); dz++) set(s[0] + dx, y + k, s[1] + dz, Material.BLUE_ICE);
            w.playSound(new Location(w, s[0], y, s[1]), Sound.BLOCK_GLASS_BREAK, 1.5f, 0.6f);
            for (Player p : alive()) {
                Location l = p.getLocation();
                if (Math.hypot(l.getX() - s[0] - 0.5, l.getZ() - s[1] - 0.5) < 2 && l.getY() < y + h) {
                    hurt(p, 6);
                    p.teleport(l.clone().add(0, h - (l.getY() - y) + 0.2, 0));
                }
            }
        }
        for (Player p : alive()) {
            if (t % 20 == 0 && outdoors(p)) p.setFreezeTicks(Math.min(p.getMaxFreezeTicks() - 1, p.getFreezeTicks() + 40));
        }
    }

    private void laser() {
        if (t % 23 == 0) {
            List<Player> a = alive();
            if (!a.isEmpty()) for (int i = 0; i <= a.size() / 3; i++) {
                Location l = a.get(rnd.nextInt(a.size())).getLocation();
                strikes.add(new int[]{l.getBlockX(), l.getBlockZ(), 30});
            }
        }
        for (Iterator<int[]> it = strikes.iterator(); it.hasNext(); ) {
            int[] s = it.next();
            int y = Math.max(Y, top(s[0], s[1]));
            for (int d = 0; d < 360; d += 30) {
                double a = Math.toRadians(d + t * 8);
                w.spawnParticle(Particle.DUST, s[0] + 0.5 + Math.cos(a) * 2.5, y + 1.1, s[1] + 0.5 + Math.sin(a) * 2.5, 1, 0, 0, 0, 0, new Particle.DustOptions(Color.RED, 1.3f));
            }
            if (--s[2] > 0) continue;
            it.remove();
            for (int k = y; k <= TOP; k += 2) w.spawnParticle(Particle.DUST, s[0] + 0.5, k, s[1] + 0.5, 6, 0.5, 1, 0.5, 0, new Particle.DustOptions(Color.fromRGB(0xFF2A2A), 2.5f));
            w.playSound(new Location(w, s[0], y, s[1]), Sound.ENTITY_GENERIC_EXPLODE, 1.5f, 1.6f);
            for (int dx = -2; dx <= 2; dx++) for (int dz = -2; dz <= 2; dz++) {
                if (dx * dx + dz * dz > 5) continue;
                for (int k = TOP; k >= Y - 2; k--) set(s[0] + dx, k, s[1] + dz, Material.AIR);
            }
            for (Player p : alive()) {
                Location l = p.getLocation();
                if (Math.hypot(l.getX() - s[0] - 0.5, l.getZ() - s[1] - 0.5) < 2.8) hurt(p, 18);
            }
        }
    }

    // ---------------------------------------------------------------- a saucer, a warden, wind, steam and a virus

    /** Which way (dx, dz) is, seen from where the player looks. */
    static String arrow(Player p, double dx, double dz) {
        double yaw = Math.toRadians(p.getLocation().getYaw());
        double fx = -Math.sin(yaw), fz = Math.cos(yaw);
        double rel = Math.toDegrees(Math.atan2(fx * dz - fz * dx, fx * dx + fz * dz));
        return rel > -45 && rel <= 45 ? "↑" : rel > 45 && rel <= 135 ? "→" : rel < -45 && rel >= -135 ? "←" : "↓";
    }

    /** A short line in the middle of the screen of everyone still playing. */
    void say(String key) {
        for (Player p : alive()) p.showTitle(net.kyori.adventure.title.Title.title(net.kyori.adventure.text.Component.empty(),
                eu.theredline.core.Text.mm(eu.theredline.core.Lang.t(p, key)),
                net.kyori.adventure.title.Title.Times.times(java.time.Duration.ZERO, java.time.Duration.ofMillis(1400), java.time.Duration.ofMillis(300))));
    }

    /**
     * UFO: a saucer drifts over the map after one player after another (slower than a sprint at first, almost as fast in the end). Its beam is on
     * for five seconds, then off for three while it moves on; whoever stands in the light outdoors is pulled up, and
     * whoever it lifts all the way is dropped from the saucer. Its shadow on the ground shows where the beam will be.
     */
    private void ufo() {
        int height = Y + 28;
        List<Player> a = alive();
        // a new victim every few seconds: the saucer heads for them
        if ((t % 160 == 1 || t == 1) && !a.isEmpty()) {
            Location l = a.get(rnd.nextInt(a.size())).getLocation();
            dirX = l.getX();
            dirZ = l.getZ();
        }
        double dx = dirX - cx, dz = dirZ - cz, d = Math.hypot(dx, dz);
        if (d > 0.3) {
            double speed = 0.2 + 0.07 * share();
            cx += dx / d * Math.min(speed, d);
            cz += dz / d * Math.min(speed, d);
        }
        boolean beam = t % 160 > 20 && t % 160 < 120;
        // the light goes off: what it was lifting falls back down
        if (!beam && !lifted.isEmpty()) {
            for (FallingBlock fb : lifted) if (fb.isValid()) fb.setGravity(true);
            lifted.clear();
        }
        if (t % 160 == 21) sound(Sound.BLOCK_BEACON_ACTIVATE, 0.9f, 0.6f);
        if (t % 160 == 120) sound(Sound.BLOCK_BEACON_DEACTIVATE, 0.9f, 0.6f);
        // the saucer: a spinning ring of lights and a glowing dome
        for (int k = 0; k < 16; k++) {
            double ang = k * Math.PI / 8 + t * 0.15;
            w.spawnParticle(Particle.END_ROD, cx + Math.cos(ang) * 4, height, cz + Math.sin(ang) * 4, 1, 0, 0, 0, 0);
            if (k % 2 == 0) w.spawnParticle(Particle.DUST, cx + Math.cos(-ang) * 2.5, height + 0.6, cz + Math.sin(-ang) * 2.5, 1, 0, 0, 0, 0,
                    new Particle.DustOptions(Color.fromRGB(0x7CFF6B), 1.6f));
        }
        w.spawnParticle(Particle.DUST, cx, height + 1.2, cz, 6, 0.8, 0.2, 0.8, 0, new Particle.DustOptions(Color.fromRGB(0xB8FFFF), 2f));
        if (t % 50 == 0) w.playSound(new Location(w, cx, height, cz), Sound.BLOCK_BEACON_AMBIENT, 4f, 1.6f);
        // its shadow on the ground (always), the cone of light (while it is on)
        int ground = Math.max(Y, top((int) Math.floor(cx), (int) Math.floor(cz)));
        for (int k = 0; k < 12; k++) {
            double ang = k * Math.PI / 6 + t * 0.1;
            w.spawnParticle(Particle.DUST, cx + Math.cos(ang) * 3.5, ground + 1.1, cz + Math.sin(ang) * 3.5, 1, 0, 0, 0, 0,
                    new Particle.DustOptions(beam ? Color.fromRGB(0x7CFF6B) : Color.fromRGB(0x2A2A2A), 1.4f));
        }
        if (!beam) return;
        if (t % 2 == 0) for (double y = ground + 1; y < height; y += 1.5) {
            double r = 1 + (y - ground) / (height - ground) * 2.5;
            double ang = rnd.nextDouble() * Math.PI * 2;
            w.spawnParticle(Particle.END_ROD, cx + Math.cos(ang) * r * rnd.nextDouble(), y, cz + Math.sin(ang) * r * rnd.nextDouble(), 1, 0, 0.1, 0, 0.01);
        }
        // the beam tears the blocks out of its circle and lifts them into the saucer (roofs and walls too)
        if (t % 2 == 0) for (int i = 0; i < 3 && lifted.size() < 45; i++) {
            double ang = rnd.nextDouble() * Math.PI * 2, r = rnd.nextDouble() * 3.2;
            int bx = (int) Math.floor(cx + Math.cos(ang) * r), bz = (int) Math.floor(cz + Math.sin(ang) * r), by = top(bx, bz);
            if (by <= Y - 3) continue;
            Block b = w.getBlockAt(bx, by, bz);
            Material m = b.getType();
            if (m == Material.BEDROCK || m == Material.BARRIER || b.isLiquid()) continue;
            b.setType(Material.AIR, false);
            if (!m.isSolid()) continue;
            lifted.add(w.spawn(new Location(w, bx + 0.5, by + 0.1, bz + 0.5), FallingBlock.class, fb -> {
                fb.setBlockData(m.createBlockData());
                fb.setDropItem(false);
                fb.setHurtEntities(false);
                fb.setGravity(false);
                fb.setPersistent(false);
                fb.addScoreboardTag(Disasters.TAG);
            }));
        }
        for (Iterator<FallingBlock> it = lifted.iterator(); it.hasNext(); ) {
            FallingBlock fb = it.next();
            if (!fb.isValid()) { it.remove(); continue; }
            Location fl = fb.getLocation();
            if (fl.getY() > height - 1) {
                w.spawnParticle(Particle.END_ROD, fl, 4, 0.2, 0.2, 0.2, 0.05);
                fb.remove();
                it.remove();
                continue;
            }
            fb.setVelocity(new Vector((cx - fl.getX()) * 0.05, 0.3, (cz - fl.getZ()) * 0.05));
            fb.setTicksLived(1);
        }
        for (Player p : a) {
            Location l = p.getLocation();
            // through walls and roofs too: the light goes through everything (and the roof goes up anyway)
            if (Math.hypot(l.getX() - cx, l.getZ() - cz) > 3.5) continue;
            // pulled up and a little to the middle of the beam
            Vector pull = new Vector((cx - l.getX()) * 0.04, 0.42, (cz - l.getZ()) * 0.04);
            p.setVelocity(pull);
            p.setFallDistance(0);
            if (t % 20 == 0) p.playSound(l, Sound.BLOCK_BEACON_POWER_SELECT, 0.6f, 1.8f);
            if (l.getY() > height - 3) {
                // taken aboard - and thrown out at once, from halfway down (the fall still hurts)
                hurt(p, 4);
                p.teleport(l.clone().add(0, -(l.getY() - ground - 11), 0));
                double ang = rnd.nextDouble() * Math.PI * 2;
                p.setVelocity(new Vector(Math.cos(ang) * 0.9, 0.3, Math.sin(ang) * 0.9));
                p.playSound(l, Sound.ENTITY_ENDERMAN_SCREAM, 0.8f, 0.6f);
                eu.theredline.core.Lang.msg(p, "dis.ufo.taken");
            }
        }
    }

    /** Blocks the UFO's beam is lifting right now. */
    private final List<FallingBlock> lifted = new ArrayList<>();

    /** Where each player was at the last listen (how fast they move = how loud they are). */
    private final Map<UUID, Location> lastHeard = new HashMap<>();

    /**
     * How far this player can be heard now: standing still nothing, sneaking only up close, walking, running and jumping
     * further and further. It doesn't matter whether there is a wall between: the warden hears through anything.
     */
    private double loudness(Player p) {
        Location now = p.getLocation(), before = lastHeard.put(p.getUniqueId(), now);
        if (before == null || !before.getWorld().equals(now.getWorld())) return 0;
        double moved = Math.hypot(now.getX() - before.getX(), now.getZ() - before.getZ());
        boolean jump = !((org.bukkit.entity.Entity) p).isOnGround() && Math.abs(now.getY() - before.getY()) > 0.2;
        if (p.isSneaking()) return moved > 0.05 ? 4 : 0;
        if (jump) return 26;
        if (p.isSprinting() && moved > 0.4) return 32;
        if (moved > 0.15) return 18;
        if (moved > 0.02) return 8;
        // standing still but swinging, eating or using something is noise too
        return p.hasActiveItem() ? 10 : 0;
    }

    /** The wardens of a WARDEN round (not aimed by aimMobs: a warden finds its prey by hearing). */
    private final List<org.bukkit.entity.Warden> wardens = new ArrayList<>();

    /**
     * Warden: it cannot see, it hears. Walking, running, jumping and placing blocks make sounds it follows; sneaking
     * players are quiet. One warden (two from six players, and in the second half), a new one when it digs away; it hits hard but not at once
     * deadly, and its sonic boom is softened (Disasters.onDamage).
     */
    private void warden() {
        wardens.removeIf(m -> !m.isValid());
        List<Player> a = alive();
        int want = a.size() >= 6 || share() > 0.5 ? 2 : 1;
        if (t % 100 == 1 && wardens.size() < want && !a.isEmpty()) {
            for (int tries = 0; tries < 8; tries++) {
                int x = rx(), z = rx(), y = top(x, z);
                if (y < 0 || w.getBlockAt(x, y, z).isLiquid()) continue;
                // never right next to somebody
                boolean near = false;
                for (Player p : a) if (p.getLocation().distanceSquared(new Location(w, x, y, z)) < 14 * 14) near = true;
                if (near) continue;
                org.bukkit.entity.Warden wd = w.spawn(new Location(w, x + 0.5, y + 1, z + 0.5), org.bukkit.entity.Warden.class, m -> {
                    m.setPersistent(false);
                    m.setRemoveWhenFarAway(false);
                    m.addScoreboardTag(Disasters.TAG);
                    var dmg = m.getAttribute(org.bukkit.attribute.Attribute.ATTACK_DAMAGE);
                    if (dmg != null) dmg.setBaseValue(9);
                });
                wardens.add(wd);
                w.spawnParticle(Particle.SCULK_SOUL, wd.getLocation().add(0, 1, 0), 30, 0.6, 1, 0.6, 0.03);
                sound(Sound.ENTITY_WARDEN_EMERGE, 1f, 1f);
                say("dis.warden.come");
                break;
            }
        }
        if (t % 30 == 0) sound(Sound.ENTITY_WARDEN_HEARTBEAT, 0.7f, 1f);
        // it listens four times a second: every noise within reach makes it angrier at whoever made it and sends it there;
        // angry enough, it hunts that player down
        if (t % 5 == 0 && !wardens.isEmpty()) for (Player p : a) {
            double loud = loudness(p);
            if (loud <= 0) continue;
            for (org.bukkit.entity.Warden wd : wardens) {
                if (wd.getLocation().distance(p.getLocation()) > loud) continue;
                wd.increaseAnger(p, loud >= 18 ? 30 : 12);
                wd.setDisturbanceLocation(p.getLocation());
                if (wd.getAnger(p) >= 80) wd.setTarget(p);
                else wd.getPathfinder().moveTo(p.getLocation(), 1.1);
                w.spawnParticle(Particle.SCULK_CHARGE_POP, p.getLocation().add(0, 0.2, 0), 6, 0.3, 0.05, 0.3, 0.01);
                if (rnd.nextInt(3) == 0) w.playSound(wd.getLocation(), Sound.ENTITY_WARDEN_LISTENING, 1.2f, 1f);
            }
        }
        // the dark it brings, short: just enough to feel it
        if (t % 60 == 1) for (Player p : a) p.addPotionEffect(new PotionEffect(PotionEffectType.DARKNESS, 50, 0, false, false));
        // a reminder for whoever runs about close to it
        if (t % 20 == 0) for (Player p : a) {
            if (p.isSneaking() || !p.isSprinting()) continue;
            for (org.bukkit.entity.Warden wd : wardens)
                if (wd.getLocation().distanceSquared(p.getLocation()) < 20 * 20) { p.sendActionBar(eu.theredline.core.Text.mm(eu.theredline.core.Lang.t(p, "dis.warden.hush"))); break; }
        }
    }

    /**
     * Hurricane: the wind blows from one side in gusts and turns every six seconds (an arrow tells each player where
     * it will push them, relative to where they look). Out in the open it pushes hard; a wall on the windward side
     * shelters. Leaves, glass and loose things fly off with it.
     */
    private void hurricane() {
        int c = t % 120;
        if (c == 1) {
            double ang = rnd.nextDouble() * Math.PI * 2;
            dirX = Math.cos(ang);
            dirZ = Math.sin(ang);
            for (Player p : alive()) {
                p.showTitle(net.kyori.adventure.title.Title.title(eu.theredline.core.Text.mm("<aqua><bold>" + arrow(p, dirX, dirZ)),
                        eu.theredline.core.Text.mm(eu.theredline.core.Lang.t(p, "dis.hurricane.turn")),
                        net.kyori.adventure.title.Title.Times.times(java.time.Duration.ZERO, java.time.Duration.ofMillis(1500), java.time.Duration.ofMillis(300))));
            }
            sound(Sound.ITEM_ELYTRA_FLYING, 0.9f, 0.5f);
        }
        // a lull while it turns, then gusts that come and go
        double gust = c < 22 ? 0 : 0.6 + 0.4 * Math.sin(t * 0.2);
        if (t % 2 == 0) for (Player p : alive()) {
            Location l = p.getLocation();
            w.spawnParticle(Particle.CLOUD, l.getX() - dirX * 6, l.getY() + 1.5, l.getZ() - dirZ * 6, 3, 3, 1, 3, 0);
            w.spawnParticle(Particle.FALLING_WATER, l.getX(), l.getY() + 4, l.getZ(), 6, 5, 1, 5, 0);
            if (gust <= 0 || sheltered(p)) continue;
            push(p, new Vector(dirX * 0.15 * gust, 0, dirZ * 0.15 * gust));
            if (t % 30 == 0) hurt(p, 1, DisPerks.Hurt.WIND);
        }
        if (t % 40 == 0 && gust > 0) sound(Sound.WEATHER_RAIN, 0.8f, 0.6f);
        // the storm strips the map: leaves, panes and plants fly away with the wind
        if (gust > 0.8 && t % 4 == 0) for (int i = 0; i < 6; i++) {
            int x = rx(), z = rx(), y = top(x, z);
            if (y <= Y - 3) continue;
            Block b = w.getBlockAt(x, y, z);
            Material m = b.getType();
            String n = m.name();
            if (!(n.endsWith("_LEAVES") || n.endsWith("_PANE") || n.endsWith("GLASS") || n.endsWith("_WOOL") || n.endsWith("_CARPET") || !m.isSolid())) continue;
            b.setType(Material.AIR, false);
            if (m.isSolid() && falling.size() < 30)
                drop(m, x, z, y + 1, new Vector(dirX * 1.2, 0.5 + rnd.nextDouble() * 0.4, dirZ * 1.2), 0, 1.5, 2);
        }
    }

    /** Who has the virus, and until when those who were cured can't catch it again. */
    private final Set<UUID> sick = new HashSet<>();
    private final Map<UUID, Integer> immune = new HashMap<>();

    boolean sick(Player p) {
        return sick.contains(p.getUniqueId());
    }

    /** A first aid kit: healthy again, and safe for ten seconds. */
    void cure(Player p) {
        if (!sick.remove(p.getUniqueId())) return;
        immune.put(p.getUniqueId(), t + 200);
        eu.theredline.core.Lang.msg(p, "dis.virus.cured");
    }

    private void infect(Player p) {
        if (immune.getOrDefault(p.getUniqueId(), 0) > t || !sick.add(p.getUniqueId())) return;
        p.showTitle(net.kyori.adventure.title.Title.title(eu.theredline.core.Text.mm(eu.theredline.core.Lang.t(p, "dis.virus.title")), eu.theredline.core.Text.mm(eu.theredline.core.Lang.t(p, "dis.virus.sub")),
                net.kyori.adventure.title.Title.Times.times(java.time.Duration.ZERO, java.time.Duration.ofSeconds(2), java.time.Duration.ofMillis(300))));
        p.playSound(p.getLocation(), Sound.ENTITY_ZOMBIE_INFECT, 1f, 1f);
        p.setGlowing(true);
    }

    /**
     * Virus: somebody falls ill, everyone who comes close to them catches it. The ill lose health until they find a
     * first aid kit; the kits lie about on the map. The healthy see the ill glow and had better keep away.
     */
    private void virus() {
        List<Player> a = alive();
        if (a.isEmpty()) return;
        sick.removeIf(u -> a.stream().noneMatch(p -> p.getUniqueId().equals(u)));
        if (t == 60 || t > 60 && t % 100 == 0 && sick.isEmpty()) {
            List<Player> l = new ArrayList<>(a);
            java.util.Collections.shuffle(l, rnd);
            for (int i = 0; i < Math.max(1, l.size() / 4); i++) infect(l.get(i));
        }
        for (Player p : a) {
            if (!sick(p)) {
                if (t % 10 == 0 && p.isGlowing()) p.setGlowing(false);
                continue;
            }
            Location l = p.getLocation();
            if (t % 5 == 0) w.spawnParticle(Particle.DUST, l.clone().add(0, 1.1, 0), 8, 0.5, 0.6, 0.5, 0, new Particle.DustOptions(Color.fromRGB(0x7ED321), 1.3f));
            if (t % 32 == 0) hurt(p, 1);
            if (t % 80 == 0) p.playSound(l, Sound.ENTITY_WARDEN_HEARTBEAT, 0.8f, 1.3f);
            if (t % 10 == 0) for (Player o : a)
                if (!sick(o) && o.getLocation().distanceSquared(l) < 2.8 * 2.8 && rnd.nextInt(100) < (g.perks().has(o, DisPerks.Gear.MASK) ? 10 : 50)) infect(o);
        }
        if (t % 120 == 40 && g.loot().medkits() < 2 + a.size() / 3) g.loot().place(DisLoot.Type.MEDKIT);
    }

    /** A solid block right next to the player on the side the wind comes from, at body height. */
    private boolean sheltered(Player p) {
        return behindWall(p, dirX, dirZ);
    }

    /** The same for anything that comes along (dx, dz). */
    boolean behindWall(Player p, double dx, double dz) {
        Location l = p.getLocation();
        for (int k = 1; k <= 2; k++) {
            int x = (int) Math.floor(l.getX() - dx * k), z = (int) Math.floor(l.getZ() - dz * k);
            if (w.getBlockAt(x, l.getBlockY(), z).getType().isSolid() || w.getBlockAt(x, l.getBlockY() + 1, z).getType().isSolid()) return true;
        }
        return false;
    }

    /**
     * Geysers: steam hisses out of the ground for two seconds, then the spot blows: whoever stands on it is shot high up
     * (and the landing hurts). More geysers with every wave, most of them near players.
     */
    private void geysers() {
        if (t % 34 == 0) {
            int n = 2 + Math.min(6, t / 200) + alive().size() / 4;
            for (int i = 0; i < n; i++) {
                int[] a = aim();
                strikes.add(new int[]{a[0], a[1], 40});
            }
        }
        for (Iterator<int[]> it = strikes.iterator(); it.hasNext(); ) {
            int[] s = it.next();
            int y = Math.max(Y, top(s[0], s[1]));
            double x = s[0] + 0.5, z = s[1] + 0.5;
            if (--s[2] > 0) {
                // the warning: steam and bubbling from a crack
                w.spawnParticle(Particle.CLOUD, x, y + 1.1, z, 2, 0.5, 0.05, 0.5, 0.02);
                if (s[2] % 4 == 0) w.spawnParticle(Particle.BUBBLE_POP, x, y + 1.1, z, 6, 0.6, 0.1, 0.6, 0.02);
                if (s[2] == 30) w.playSound(new Location(w, x, y, z), Sound.BLOCK_FIRE_EXTINGUISH, 1.2f, 0.6f);
                continue;
            }
            it.remove();
            // the eruption: a column of water and steam
            for (double k = 0; k < 18; k += 0.6) {
                w.spawnParticle(Particle.FALLING_WATER, x, y + 1 + k, z, 4, 0.35, 0.2, 0.35, 0);
                w.spawnParticle(Particle.CLOUD, x, y + 1 + k, z, 1, 0.3, 0.2, 0.3, 0.03);
            }
            w.spawnParticle(Particle.SPLASH, x, y + 1.2, z, 60, 1, 0.3, 1, 0.3);
            w.playSound(new Location(w, x, y, z), Sound.ENTITY_GENERIC_EXPLODE, 1.2f, 1.8f);
            w.playSound(new Location(w, x, y, z), Sound.BLOCK_BUBBLE_COLUMN_UPWARDS_INSIDE, 1.6f, 0.8f);
            for (Player p : alive()) {
                Location l = p.getLocation();
                if (Math.hypot(l.getX() - x, l.getZ() - z) > 1.9 || l.getY() > y + 4) continue;
                hurt(p, 3);
                p.setVelocity(new Vector((l.getX() - x) * 0.3, 2.1, (l.getZ() - z) * 0.3));
            }
        }
    }

    private void radiation() {
        int every = kind.seconds * 20 / (EDGE + 4 - 4);
        if (t % every == 0 && level > 4) {
            level--;
            int r = level;
            // the contaminated ground shows where the edge is
            for (int a = -r; a <= r; a++) for (int[] c : new int[][]{{a, -r}, {a, r}, {-r, a}, {r, a}}) {
                int y = top(c[0], c[1]);
                if (y > 0) set(c[0], y, c[1], Material.LIME_TERRACOTTA);
            }
        }
        if (t % 6 == 0) for (Player p : alive()) {
            Location l = p.getLocation();
            for (int i = 0; i < 40; i++) {
                int a = rnd.nextInt(level * 2 + 1) - level;
                int[] c = switch (rnd.nextInt(4)) {
                    case 0 -> new int[]{a, -level};
                    case 1 -> new int[]{a, level};
                    case 2 -> new int[]{-level, a};
                    default -> new int[]{level, a};
                };
                if (Math.hypot(c[0] - l.getX(), c[1] - l.getZ()) > 24) continue;
                p.spawnParticle(Particle.DUST, c[0] + 0.5, l.getY() + rnd.nextDouble() * 4, c[1] + 0.5, 1, 0, 0, 0, 0, new Particle.DustOptions(Color.LIME, 1.5f));
            }
        }
        if (t % 20 == 0) for (Player p : alive()) {
            Location l = p.getLocation();
            if (Math.max(Math.abs(l.getX()), Math.abs(l.getZ())) > level) {
                hurt(p, 3);
                p.playSound(l, Sound.BLOCK_BEACON_DEACTIVATE, 0.6f, 1.8f);
            }
        }
    }
}
