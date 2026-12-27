package eu.theredline.core.dis;

import eu.theredline.core.Lang;
import eu.theredline.core.Text;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.block.Block;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Creeper;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Phantom;
import org.bukkit.entity.Player;
import org.bukkit.entity.Ravager;
import org.bukkit.entity.Skeleton;
import org.bukkit.entity.Zombie;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.joml.AxisAngle4f;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;

/**
 * The disasters with a rule of their own: standing in one good place never gets anybody through them. One of these
 * belongs to one {@link DisEvent}, which lends it its tools.
 */
final class DisWild {
    private static final int Y = DisMaps.Y, EDGE = DisEvent.EDGE, TOP = DisEvent.TOP;

    private final DisEvent e;
    private final Disasters g;
    private final World w;
    private final Random rnd;
    private int t;
    /** Displays and animals of this disaster, gone with it. */
    private final List<Entity> props = new ArrayList<>();
    /** The block most of the map's open ground is made of. */
    private int street = Y;
    private int wait, wave;
    private final Map<UUID, Integer> hitAt = new HashMap<>();

    DisWild(DisEvent e, Disasters g, World w, Random rnd) {
        this.e = e;
        this.g = g;
        this.w = w;
        this.rnd = rnd;
    }

    void start() {
        DisNav n = g.nav();
        if (n == null || n.ground.isEmpty()) return;
        int[] ys = n.ground.stream().mapToInt(c -> c[1]).sorted().toArray();
        street = ys[ys.length / 2] - 1;
    }

    void tick(int now) {
        t = now;
        switch (e.kind) {
            case CRUMBLE -> crumble();
            case FLARE -> flare();
            case COMET -> comet();
            case STAMPEDE -> stampede();
            case SCULK -> sculk();
            case VACUUM -> vacuum();
            case LASERWALL -> laserWall();
            case TIMEBOMB -> timeBomb();
            case BLOODMOON -> bloodMoon();
            default -> {}
        }
    }

    void end() {
        for (Bomb b : bombs) free(b);
        bombs.clear();
        props.forEach(Entity::remove);
        props.clear();
        herds.clear();
        comets.clear();
        wall = null;
    }

    // ---------------------------------------------------------------- tools

    private List<Player> alive() { return g.aliveOnline(); }

    private void at(double x, double y, double z, Sound s, float vol, float pitch) {
        w.playSound(new Location(w, x, y, z), s, vol, pitch);
    }

    private void bar(Player p, String key, Object... args) {
        p.sendActionBar(Text.mm(Lang.t(p, key, args)));
    }

    /** True once per {@code ticks} for a player. */
    private boolean again(Player p, int ticks) {
        if (hitAt.getOrDefault(p.getUniqueId(), -999) > t - ticks) return false;
        hitAt.put(p.getUniqueId(), t);
        return true;
    }

    private BlockDisplay block(Material m, double x, double y, double z, float sx, float sy, float sz, boolean middle) {
        BlockDisplay d = w.spawn(new Location(w, x, y, z), BlockDisplay.class, b -> {
            b.setBlock(m.createBlockData());
            b.setTransformation(new Transformation(middle ? new Vector3f(-sx / 2, -sy / 2, -sz / 2) : new Vector3f(), new AxisAngle4f(), new Vector3f(sx, sy, sz), new AxisAngle4f()));
            b.setBrightness(new Display.Brightness(15, 15));
            b.setViewRange(4f);
            b.setPersistent(false);
            b.addScoreboardTag(Disasters.TAG);
        });
        props.add(d);
        return d;
    }

    private void drop(Entity x) {
        if (x == null) return;
        x.remove();
        props.remove(x);
    }

    /** The floor block at x, z at most {@code from} high, or -1 where there is none near the street. */
    private int floor(int x, int z, int from) {
        for (int y = from; y >= street - 6; y--) if (w.getBlockAt(x, y, z).getType().isSolid()) return y;
        return -1;
    }

    /** Free, dry, with a floor, at least {@code min} from (x, z); null when none was found. */
    private int[] spot(double x, double z, double min, double max) {
        DisNav n = g.nav();
        if (n == null) return null;
        for (int i = 0; i < 120; i++) {
            List<int[]> l = i < 60 || n.outside.isEmpty() ? n.ground : n.outside;
            if (l.isEmpty()) l = n.outside;
            if (l.isEmpty()) return null;
            int[] c = l.get(rnd.nextInt(l.size()));
            double d = Math.hypot(c[0] - x, c[2] - z);
            if (d < min || d > max && i < 100) continue;
            Block b = w.getBlockAt(c[0], c[1], c[2]);
            if (b.isPassable() && !b.isLiquid() && b.getType() != Material.FIRE && b.getRelative(0, 1, 0).isPassable() && !b.getRelative(0, 1, 0).isLiquid() && b.getRelative(0, -1, 0).getType().isSolid()) return c;
        }
        return null;
    }

    // ---------------------------------------------------------------- crumbling ground

    /** Blocks that are giving way, and when they go. */
    private final Map<Long, Integer> cracked = new HashMap<>();

    private void crack(int x, int y, int z, int delay) {
        Block b = w.getBlockAt(x, y, z);
        Material m = b.getType();
        if (!m.isSolid() || m == Material.BARRIER || Math.abs(x) > EDGE + 3 || Math.abs(z) > EDGE + 3) return;
        if (cracked.putIfAbsent(DisMaps.pack(x, y, z), t + delay) != null) return;
        // only whole blocks change their look: a stair turned into a cube would push whoever stands on it
        if (m.isOccluding()) b.setType(Material.RED_TERRACOTTA, false);
        w.spawnParticle(Particle.BLOCK, x + 0.5, y + 1.05, z + 0.5, 4, 0.3, 0.05, 0.3, Material.REDSTONE_BLOCK.createBlockData());
    }

    /** What you stand on turns red and falls out from under you, and in between whole patches give way on their own. */
    private void crumble() {
        int delay = (int) (28 - 12 * e.share());
        for (Player p : alive()) {
            if (!((Entity) p).isOnGround()) continue;
            Location l = p.getLocation();
            for (int k = 0; k < 4; k++) {
                int x = (int) Math.floor(l.getX() + (k % 2 == 0 ? -0.29 : 0.29)), z = (int) Math.floor(l.getZ() + (k < 2 ? -0.29 : 0.29)), y = (int) Math.floor(l.getY() - 0.1);
                // a carpet or snow lies on what really holds
                if (!w.getBlockAt(x, y, z).getType().isSolid()) y--;
                crack(x, y, z, delay);
            }
        }
        if (t % 30 == 0) for (int i = 0; i <= alive().size() / 8; i++) {
            int[] a = e.aim();
            int r = 1 + rnd.nextInt(2) + (int) (2 * e.share());
            for (int dx = -r; dx <= r; dx++) for (int dz = -r; dz <= r; dz++) {
                if (dx * dx + dz * dz > r * r + 1) continue;
                int y = e.top(a[0] + dx, a[1] + dz);
                if (y > 0) crack(a[0] + dx, y, a[1] + dz, 34 + rnd.nextInt(8));
            }
            at(a[0], street, a[1], Sound.BLOCK_GRAVEL_BREAK, 1.6f, 0.6f);
        }
        for (Iterator<Map.Entry<Long, Integer>> it = cracked.entrySet().iterator(); it.hasNext(); ) {
            Map.Entry<Long, Integer> c = it.next();
            if (c.getValue() > t) continue;
            it.remove();
            int x = DisMaps.x(c.getKey()), y = DisMaps.y(c.getKey()), z = DisMaps.z(c.getKey());
            e.set(x, y, z, Material.AIR);
            // the ground goes layer by layer, so a slip can still be saved; towards the end all the way down at once
            if (y <= street + 1) for (int k = y - 1; k >= (e.share() > 0.75 ? Y - 9 : e.share() > 0.35 ? y - 1 : y); k--) e.set(x, k, z, Material.AIR);
            if (rnd.nextInt(3) == 0) {
                w.spawnParticle(Particle.BLOCK, x + 0.5, y + 0.5, z + 0.5, 6, 0.3, 0.3, 0.3, Material.RED_TERRACOTTA.createBlockData());
                at(x, y, z, Sound.BLOCK_DEEPSLATE_BREAK, 0.6f, 0.8f);
            }
        }
    }

    // ---------------------------------------------------------------- solar flares

    /**
     * The sun flares every few seconds and burns everyone under the open sky. A roof takes one flare and burns away
     * with it, so there has to be another one before the next.
     */
    private void flare() {
        if (wait == 0) wait = t == 1 ? 110 : Math.max(105, 180 - wave * 14);
        wait--;
        if (wait == 70) {
            wave++;
            e.say("dis.flare.soon");
            e.sound(Sound.BLOCK_BEACON_POWER_SELECT, 1f, 0.5f);
        }
        if (wait > 0 && wait < 70) {
            if (wait % 20 == 0) e.sound(Sound.BLOCK_NOTE_BLOCK_BIT, 0.9f, 1.8f - wait / 100f);
            if (wait % 4 == 0) for (Player p : alive()) if (e.outdoors(p)) w.spawnParticle(Particle.FLAME, p.getLocation().add(0, 2.4, 0), 6, 0.5, 0.3, 0.5, 0.01);
        }
        if (wait != 0) return;
        e.sound(Sound.ENTITY_BLAZE_SHOOT, 1f, 0.5f);
        e.sound(Sound.ENTITY_GENERIC_EXPLODE, 0.6f, 1.4f);
        for (Player p : alive()) {
            Location l = p.getLocation();
            w.spawnParticle(Particle.FLAME, l.clone().add(0, 3, 0), 90, 6, 2, 6, 0.03);
            if (e.outdoors(p)) {
                p.setFireTicks(50);
                e.hurt(p, 8, DisPerks.Hurt.FIRE);
            } else e.openRoof(l, 3, false);
        }
        // the sun eats at the other roofs as well
        for (int i = 0; i < 260; i++) {
            int x = e.rx(), z = e.rx(), y = e.top(x, z);
            if (y > street + 2) e.set(x, y, z, Material.AIR);
        }
    }

    // ---------------------------------------------------------------- comets

    private static final class Comet {
        double x, z, y;
        /** It comes in over the middle of the map. */
        int from;
        int left, total;
        /** The shock wave: how far it has got (below 0 while the comet still flies). */
        double ring = -1;
        BlockDisplay rock;
        final Set<UUID> hit = new HashSet<>();
    }

    private final List<Comet> comets = new ArrayList<>();

    /** A huge rock: get out of the circle, then jump over the wave it sends along the ground (or have a wall in between). */
    private void comet() {
        if (--wait <= 0) {
            wait = (int) (125 - 45 * e.share());
            int[] a = e.aim();
            Comet c = new Comet();
            c.x = Math.max(-EDGE + 6, Math.min(EDGE - 6, a[0])) + 0.5;
            c.z = Math.max(-EDGE + 6, Math.min(EDGE - 6, a[1])) + 0.5;
            c.y = Math.max(street, Math.min(e.top((int) Math.floor(c.x), (int) Math.floor(c.z)), street + 14)) + 1;
            c.from = c.x > 0 ? -40 : 40;
            c.left = c.total = 78;
            c.rock = block(Material.MAGMA_BLOCK, c.x + c.from, c.y + 70, c.z, 5, 5, 5, true);
            c.rock.setTeleportDuration(2);
            comets.add(c);
            e.sound(Sound.ENTITY_WITHER_SHOOT, 0.7f, 0.5f);
        }
        for (Iterator<Comet> it = comets.iterator(); it.hasNext(); ) {
            Comet c = it.next();
            if (c.ring < 0) {
                double f = c.left / (double) c.total;
                c.rock.teleport(new Location(w, c.x + c.from * f, c.y + 70 * f, c.z));
                e.big(Particle.FLAME, c.x + c.from * f, c.y + 70 * f, c.z, 10, 1.6, 1.6, 1.6, 0.03, null);
                e.big(Particle.LARGE_SMOKE, c.x + c.from * f + 2, c.y + 70 * f + 3, c.z, 6, 1.4, 1.4, 1.4, 0.02, null);
                // where it will hit
                if (c.left % 3 == 0) for (int k = 0; k < 40; k++) {
                    double a = k * Math.PI / 20, x = c.x + Math.cos(a) * 8.5, z = c.z + Math.sin(a) * 8.5;
                    int y = e.top((int) Math.floor(x), (int) Math.floor(z));
                    e.big(Particle.DUST, x, Math.max(y, street) + 1.2, z, 1, 0, 0, 0, 0, new Particle.DustOptions(Color.RED, 2.2f));
                }
                if (--c.left <= 0) impact(c);
                continue;
            }
            c.ring += 0.75;
            if (c.ring > 36) {
                it.remove();
                continue;
            }
            int n = (int) (c.ring * 3);
            if (t % 2 == 0) for (int k = 0; k < n; k++) {
                double a = k * Math.PI * 2 / n, x = c.x + Math.cos(a) * c.ring, z = c.z + Math.sin(a) * c.ring;
                if (Math.abs(x) > EDGE + 2 || Math.abs(z) > EDGE + 2) continue;
                w.spawnParticle(Particle.DUST, x, Math.max(street, Math.min(e.top((int) Math.floor(x), (int) Math.floor(z)), street + 16)) + 1.3, z, 1, 0, 0.1, 0, 0, new Particle.DustOptions(Color.ORANGE, 2f));
            }
            for (Player p : alive()) {
                Location l = p.getLocation();
                double dx = l.getX() - c.x, dz = l.getZ() - c.z, d = Math.hypot(dx, dz);
                if (Math.abs(d - c.ring) > 0.8 || d < 0.1 || !((Entity) p).isOnGround() || !c.hit.add(p.getUniqueId()) || e.behindWall(p, dx / d, dz / d)) continue;
                e.hurt(p, 6, DisPerks.Hurt.BLAST);
                if (e.in(p)) p.setVelocity(new Vector(dx / d * 0.9, 0.55, dz / d * 0.9).multiply(g.perks().pull(p)));
            }
        }
    }

    private void impact(Comet c) {
        drop(c.rock);
        c.ring = 5;
        int cx = (int) Math.floor(c.x), cz = (int) Math.floor(c.z), cy = (int) c.y, r = 6 + (int) (2 * e.share());
        List<Player> under = new ArrayList<>();
        for (Player p : alive()) if (Math.hypot(p.getLocation().getX() - c.x, p.getLocation().getZ() - c.z) < 8.5 && p.getLocation().getY() < c.y + 9) under.add(p);
        for (int dx = -r; dx <= r; dx++) for (int dz = -r; dz <= r; dz++) for (int dy = -r; dy <= r; dy++) {
            if (dx * dx + dz * dz + dy * dy > r * r) continue;
            Material m = w.getBlockAt(cx + dx, cy + dy, cz + dz).getType();
            if (m.isAir()) continue;
            e.set(cx + dx, cy + dy, cz + dz, Material.AIR);
            if (m.isSolid() && rnd.nextInt(26) == 0) e.drop(m, cx + dx, cz + dz, cy + 2, new Vector(dx * 0.12, 0.7 + rnd.nextDouble() * 0.5, dz * 0.12), 0, 1.5, 4);
        }
        e.big(Particle.EXPLOSION_EMITTER, c.x, c.y + 1, c.z, 4, 3, 1, 3, 0, null);
        e.big(Particle.CAMPFIRE_COSY_SMOKE, c.x, c.y + 1, c.z, 60, 4, 1, 4, 0.05, null);
        e.sound(Sound.ENTITY_GENERIC_EXPLODE, 1f, 0.5f);
        for (Player p : under) {
            // nobody who just came back to the lobby is thrown about there
            c.hit.add(p.getUniqueId());
            e.hurt(p, 16, DisPerks.Hurt.BLAST);
        }
    }

    // ---------------------------------------------------------------- stampede

    private static final class Herd {
        boolean alongX;
        int dir, lane, warn = 52, last;
        double pos;
        final List<Ravager> beasts = new ArrayList<>();
    }

    private final List<Herd> herds = new ArrayList<>();
    private static final int HERD_HALF = 4;

    /** Herds of ravagers race across the whole map along a lane that shows in dust first; houses in the way come down. */
    private void stampede() {
        if (--wait <= 0) {
            wait = (int) (95 - 40 * e.share());
            int[] a = e.aim();
            Herd h = new Herd();
            h.alongX = rnd.nextBoolean();
            h.dir = rnd.nextBoolean() ? 1 : -1;
            h.lane = Math.max(-EDGE + 4, Math.min(EDGE - 4, h.alongX ? a[1] : a[0]));
            h.pos = -h.dir * (EDGE + 3);
            h.last = (int) h.pos;
            herds.add(h);
            e.sound(Sound.EVENT_RAID_HORN, 20f, 1.3f);
        }
        for (Iterator<Herd> it = herds.iterator(); it.hasNext(); ) {
            Herd h = it.next();
            if (h.warn > 0) {
                h.warn--;
                if (h.warn % 4 == 0) for (int k = -EDGE; k <= EDGE; k += 3) for (int s = -1; s <= 1; s++) {
                    int o = h.lane + s * HERD_HALF, x = h.alongX ? k : o, z = h.alongX ? o : k, y = floor(x, z, street + 3);
                    if (y < 0) continue;
                    // the edges of the lane in red, dust rolling the way they will run in the middle
                    if (s == 0) w.spawnParticle(Particle.CLOUD, x + 0.5, y + 1.2, z + 0.5, 0, h.alongX ? h.dir : 0, 0, h.alongX ? 0 : h.dir, 0.5);
                    else e.big(Particle.DUST, x + 0.5, y + 1.3, z + 0.5, 1, 0, 0, 0, 0, new Particle.DustOptions(Color.RED, 2f));
                }
                if (h.warn % 10 == 0) e.sound(Sound.ENTITY_RAVAGER_STEP, 1f, 0.5f);
                if (h.warn == 0) for (int i = 0; i < 6; i++) h.beasts.add(beast(h, i));
                continue;
            }
            h.pos += h.dir * 0.85;
            // through whatever stands in the lane
            for (int now = (int) Math.floor(h.pos); h.last != now; h.last += h.dir) trample(h, h.last + h.dir * 2);
            for (int i = 0; i < h.beasts.size(); i++) {
                Ravager r = h.beasts.get(i);
                if (r.isValid()) r.teleport(place(h, i));
            }
            if (t % 5 == 0) at(h.alongX ? h.pos : h.lane, street + 1, h.alongX ? h.lane : h.pos, Sound.ENTITY_RAVAGER_STEP, 3f, 0.7f);
            for (Player p : alive()) {
                Location l = p.getLocation();
                double along = (h.alongX ? l.getX() : l.getZ()) - h.pos, side = (h.alongX ? l.getZ() : l.getX()) - h.lane - 0.5;
                if (along * h.dir > 2 || along * h.dir < -5 || Math.abs(side) > HERD_HALF + 0.3 || l.getY() > street + 4.5 || l.getY() < street - 3 || !again(p, 25)) continue;
                double out = side >= 0 ? 0.6 : -0.6;
                e.hurt(p, 9);
                if (e.in(p)) p.setVelocity(new Vector(h.alongX ? h.dir * 1.2 : out, 0.65, h.alongX ? out : h.dir * 1.2).multiply(g.perks().pull(p)));
                p.playSound(l, Sound.ENTITY_RAVAGER_ATTACK, 1f, 0.8f);
            }
            if (Math.abs(h.pos) > EDGE + 4) {
                h.beasts.forEach(this::drop);
                it.remove();
            }
        }
    }

    private Location place(Herd h, int i) {
        double side = h.lane + 0.5 + (i % 3 - 1) * 2.7, along = h.pos - h.dir * (i / 3) * 3.4;
        double x = h.alongX ? along : side, z = h.alongX ? side : along;
        int y = floor((int) Math.floor(x), (int) Math.floor(z), street + 2);
        return new Location(w, x, (y < 0 ? street : y) + 1, z, h.alongX ? (h.dir > 0 ? -90 : 90) : (h.dir > 0 ? 0 : 180), 0);
    }

    private Ravager beast(Herd h, int i) {
        Ravager r = w.spawn(place(h, i), Ravager.class, m -> {
            m.setAI(false);
            m.setInvulnerable(true);
            m.setPersistent(false);
            m.setRemoveWhenFarAway(false);
            m.addScoreboardTag(Disasters.TAG);
        });
        props.add(r);
        return r;
    }

    private void trample(Herd h, int along) {
        if (Math.abs(along) > EDGE + 3) return;
        for (int s = -HERD_HALF; s <= HERD_HALF; s++) {
            int x = h.alongX ? along : h.lane + s, z = h.alongX ? h.lane + s : along;
            boolean house = false;
            for (int y = street + 1; y <= street + 4; y++) {
                Block b = w.getBlockAt(x, y, z);
                Material m = b.getType();
                if (m.isAir() || b.isLiquid()) continue;
                house |= y > street + 1 && m.isSolid();
                e.set(x, y, z, Material.AIR);
                if (m.isSolid() && rnd.nextInt(14) == 0) e.drop(m, x, z, y + 1, new Vector(h.alongX ? h.dir * 0.7 : 0, 0.6, h.alongX ? 0 : h.dir * 0.7), 0, 1.4, 3);
            }
            // without its ground floor a house doesn't stand for long
            if (house && rnd.nextInt(16) == 0) e.collapse(x, z, 4);
        }
    }

    // ---------------------------------------------------------------- sculk

    private final Set<Long> infected = new HashSet<>();
    private final List<Long> frontier = new ArrayList<>();
    private boolean sculkFull;

    /** Sculk grows over streets, walls and roofs; standing on it drains life. The clean places get fewer and fewer. */
    private void sculk() {
        if (t == 1) for (int i = 0; i < 5; i++) seed(e.rx(), e.rx());
        // new nests, half of them close to somebody
        if (t % Math.max(35, 70 - t / 30) == 0) {
            int[] a = e.aim();
            seed(a[0], a[1]);
            at(a[0], street + 1, a[1], Sound.BLOCK_SCULK_CATALYST_BLOOM, 2f, 0.8f);
        }
        if (t % 100 == 0) sculkFull = covered() > 0.7;
        if (t % 2 == 0 && !sculkFull) for (int n = 3 + t / 100; n > 0 && !frontier.isEmpty(); n--) {
            int i = rnd.nextInt(frontier.size());
            long k = frontier.get(i);
            frontier.set(i, frontier.get(frontier.size() - 1));
            frontier.remove(frontier.size() - 1);
            int x = DisMaps.x(k), y = DisMaps.y(k), z = DisMaps.z(k);
            for (int dx = -1; dx <= 1; dx++) for (int dy = -1; dy <= 1; dy++) for (int dz = -1; dz <= 1; dz++)
                if ((dx != 0 || dy != 0 || dz != 0) && rnd.nextInt(100) < 55) infect(x + dx, y + dy, z + dz);
        }
        if (t % 10 != 0) return;
        for (Player p : alive()) {
            Location l = p.getLocation();
            int x = l.getBlockX(), z = l.getBlockZ(), y = (int) Math.floor(l.getY() - 0.1);
            // a hop doesn't get anybody away from it
            if (!infected.contains(DisMaps.pack(x, y, z)) && !infected.contains(DisMaps.pack(x, y - 1, z))) continue;
            p.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, 25, 0, false, false));
            e.hurt(p, 1);
            w.spawnParticle(Particle.SCULK_SOUL, l.clone().add(0, 0.3, 0), 3, 0.3, 0.1, 0.3, 0.02);
            if (t % 20 == 0) p.playSound(l, Sound.BLOCK_SCULK_SPREAD, 1f, 0.7f);
        }
    }

    private void seed(int x, int z) {
        int y = e.top(x, z);
        if (y > 0) infect(x, y, z);
    }

    private void infect(int x, int y, int z) {
        if (Math.abs(x) > EDGE + 3 || Math.abs(z) > EDGE + 3 || y < Y - 8 || y > TOP) return;
        long k = DisMaps.pack(x, y, z);
        if (infected.contains(k)) return;
        Block b = w.getBlockAt(x, y, z);
        if (!b.getType().isSolid() || b.getType() == Material.BARRIER) return;
        // only the surface
        if (!b.getRelative(0, 1, 0).isPassable() && !b.getRelative(1, 0, 0).isPassable() && !b.getRelative(-1, 0, 0).isPassable() && !b.getRelative(0, 0, 1).isPassable() && !b.getRelative(0, 0, -1).isPassable()) return;
        infected.add(k);
        frontier.add(k);
        // stairs, fences and slabs keep their shape, so nobody gets stuck in them; they still drain
        if (b.getType().isOccluding() || b.getType().name().endsWith("_LEAVES")) b.setType(Material.SCULK, false);
        if (rnd.nextInt(12) == 0) w.spawnParticle(Particle.SCULK_CHARGE_POP, x + 0.5, y + 1.1, z + 0.5, 4, 0.3, 0.1, 0.3, 0.01);
    }

    /** How much of what one can walk on is covered. */
    private double covered() {
        DisNav n = g.nav();
        if (n == null) return 0;
        int all = 0, bad = 0;
        for (List<int[]> l : List.of(n.outside, n.inside)) for (int[] c : l) {
            all++;
            if (infected.contains(DisMaps.pack(c[0], c[1] - 1, c[2]))) bad++;
        }
        return all == 0 ? 0 : bad / (double) all;
    }

    // ---------------------------------------------------------------- vacuum

    private static final int AIR = 300;
    private static final double BUBBLE = 4.5;
    /** x, y, z, the tick it bursts. */
    private final List<double[]> bubbles = new ArrayList<>();
    private final Map<UUID, Integer> air = new HashMap<>();

    /** No air to breathe: only in the bubbles, and those burst after a while and come up somewhere else. */
    private void vacuum() {
        bubbles.removeIf(b -> {
            if (b[3] > t) return false;
            w.spawnParticle(Particle.CLOUD, b[0], b[1] + 1, b[2], 40, 2.5, 1.5, 2.5, 0.05);
            at(b[0], b[1], b[2], Sound.ENTITY_PUFFER_FISH_BLOW_OUT, 2f, 0.6f);
            return true;
        });
        int want = 2 + alive().size() / 8;
        if (bubbles.size() < want && t % 10 == 1) {
            double[] near = bubbles.isEmpty() ? new double[]{0, 0, 0, 0} : bubbles.get(rnd.nextInt(bubbles.size()));
            int[] c = spot(near[0], near[2], bubbles.isEmpty() ? 0 : 15, 34);
            if (c != null) {
                bubbles.add(new double[]{c[0] + 0.5, c[1], c[2] + 0.5, t + 210 - 80 * e.share() + rnd.nextInt(50)});
                at(c[0], c[1], c[2], Sound.BLOCK_BUBBLE_COLUMN_UPWARDS_INSIDE, 3f, 1.2f);
            }
        }
        for (double[] b : bubbles) {
            if (t % 4 == 0) {
                boolean soon = b[3] - t < 60;
                for (int k = 0; k < 36; k++) {
                    double u = rnd.nextDouble() * Math.PI * 2, v = rnd.nextDouble() * Math.PI / 2;
                    e.big(Particle.DUST, b[0] + Math.cos(u) * Math.cos(v) * BUBBLE, b[1] + 0.2 + Math.sin(v) * BUBBLE, b[2] + Math.sin(u) * Math.cos(v) * BUBBLE, 1, 0, 0, 0, 0,
                            new Particle.DustOptions(soon ? Color.RED : Color.AQUA, 1.6f));
                }
                // a column of light, seen over the houses
                for (int k = 5; k < 34; k += 3) e.big(Particle.END_ROD, b[0], b[1] + k, b[2], 1, 0.1, 0.4, 0.1, 0, null);
            }
        }
        for (Player p : alive()) {
            Location l = p.getLocation();
            UUID u = p.getUniqueId();
            int a = air.getOrDefault(u, AIR);
            double[] best = null;
            for (double[] b : bubbles) if (best == null || flat(l, b) < flat(l, best)) best = b;
            boolean in = best != null && Math.abs(l.getY() - best[1]) < BUBBLE && flat(l, best) < BUBBLE;
            a = in ? Math.min(AIR, a + 7) : a - 1;
            if (a <= 0) {
                a = 0;
                if (t % 20 == 0) {
                    e.hurt(p, 3);
                    p.playSound(l, Sound.ENTITY_PLAYER_HURT_DROWN, 0.8f, 0.8f);
                }
            }
            air.put(u, a);
            if (t % 5 != 0) continue;
            int n = (int) Math.ceil(a * 20.0 / AIR);
            String bar = (n > 10 ? "<aqua>" : n > 5 ? "<yellow>" : "<red>") + "|".repeat(n) + "<dark_gray>" + "|".repeat(20 - n);
            if (in) bar(p, "dis.vacuum.in", bar);
            else if (best != null) bar(p, "dis.vacuum.air", bar, DisEvent.arrow(p, best[0] - l.getX(), best[2] - l.getZ()), (int) flat(l, best));
        }
    }

    private static double flat(Location l, double[] to) {
        return Math.hypot(l.getX() - to[0], l.getZ() - to[2]);
    }

    // ---------------------------------------------------------------- the wall of lasers

    private static final class Wall {
        boolean alongX;
        int dir, warn = 64;
        double pos, speed;
        /** Middle of each gap across the wall, and how far it reaches to either side. */
        double[] gaps;
        double half;
        final List<BlockDisplay> parts = new ArrayList<>();
        final Set<UUID> hit = new HashSet<>();
    }

    private Wall wall;

    /** A wall of light sweeps over the map, through houses and floors; the only way past is one of its gaps. */
    private void laserWall() {
        if (wall == null) {
            if (--wait > 0) return;
            raise();
        }
        Wall v = wall;
        if (v.warn > 0) {
            // it sets off on a tick the displays are moved on, so what is seen is where it really is
            if (v.warn > 1 || t % 10 == 9) v.warn--;
            if (v.warn % 16 == 0) e.sound(Sound.BLOCK_NOTE_BLOCK_BIT, 0.9f, 0.7f);
            if (v.warn == 0) e.sound(Sound.BLOCK_BEACON_ACTIVATE, 1f, 1.6f);
        } else v.pos += v.dir * v.speed;
        // the client moves it smoothly to where it will be in ten ticks
        if (v.warn == 0 && t % 10 == 0) for (BlockDisplay d : v.parts) {
            Location l = d.getLocation();
            double next = v.pos + v.dir * v.speed * 10;
            if (v.alongX) l.setX(next);
            else l.setZ(next);
            d.teleport(l);
        }
        for (Player p : alive()) {
            Location l = p.getLocation();
            double along = v.alongX ? l.getX() : l.getZ(), across = v.alongX ? l.getZ() : l.getX(), best = 1e9;
            for (double gap : v.gaps) if (Math.abs(gap - across) < Math.abs(best)) best = gap - across;
            boolean ahead = (along - v.pos) * v.dir > -0.5, safe = Math.abs(best) <= v.half - 0.2;
            if (t % 4 == 0 && ahead) {
                if (safe) bar(p, "dis.wall.safe");
                else bar(p, "dis.wall.gap", DisEvent.arrow(p, v.alongX ? 0 : best, v.alongX ? best : 0), (int) Math.ceil(Math.abs(best) - v.half + 0.2));
            }
            if (v.warn > 0 || Math.abs(along - v.pos) > 0.45 + v.speed / 2 || safe || !v.hit.add(p.getUniqueId())) continue;
            p.setFireTicks(40);
            e.hurt(p, 9);
            p.playSound(l, Sound.BLOCK_FIRE_EXTINGUISH, 1f, 1.4f);
        }
        // the gaps as green lines on the ground in front of the wall
        if (t % 4 == 0) for (double gap : v.gaps) for (int s = -1; s <= 1; s += 2) for (int k = 1; k < 20; k += 2) {
            double a = v.pos + v.dir * k, c = gap + s * v.half, x = v.alongX ? a : c, z = v.alongX ? c : a;
            if (Math.abs(a) > EDGE) break;
            int y = floor((int) Math.floor(x), (int) Math.floor(z), street + 3);
            if (y > 0) w.spawnParticle(Particle.DUST, x, y + 1.2, z, 1, 0, 0, 0, 0, new Particle.DustOptions(Color.LIME, 1.6f));
        }
        if (Math.abs(v.pos) > EDGE + 3 && v.pos * v.dir > 0) {
            v.parts.forEach(this::drop);
            wall = null;
            wait = 20;
        }
    }

    private void raise() {
        Wall v = wall = new Wall();
        v.alongX = wave % 2 == 0 == rnd.nextInt(4) > 0;
        v.dir = rnd.nextBoolean() ? 1 : -1;
        v.pos = -v.dir * (EDGE + 2);
        v.speed = Math.min(0.46, 0.3 + wave * 0.04);
        v.half = Math.max(1.8, 3 - wave * 0.3);
        v.warn = Math.max(44, 64 - wave * 5);
        // one gap in every part of the wall, so the way to the nearest is never hopeless
        int n = wave < 2 ? 4 : 3;
        double part = (EDGE * 2.0 - 8) / n;
        v.gaps = new double[n];
        for (int i = 0; i < n; i++) v.gaps[i] = -EDGE + 4 + part * i + v.half + rnd.nextDouble() * (part - 2 * v.half);
        wave++;
        double from = -EDGE - 5;
        for (int i = 0; i <= n; i++) {
            double to = i < n ? v.gaps[i] - v.half : EDGE + 5;
            float len = (float) (to - from);
            part(v, Material.RED_STAINED_GLASS, from, street - 7, len, 52, 0.06f);
            for (int y = street + 1; y < street + 34; y += y < street + 8 ? 2 : 5) part(v, Material.REDSTONE_BLOCK, from, y, len, 0.14f, 0.14f);
            if (i < n) from = v.gaps[i] + v.half;
        }
        for (double gap : v.gaps) for (int s = -1; s <= 1; s += 2) part(v, Material.LIME_CONCRETE, gap + s * v.half - 0.1, street - 3, 0.2f, 40, 0.2f);
        e.say("dis.wall.come");
    }

    private void part(Wall v, Material m, double across, double y, float len, float high, float thick) {
        BlockDisplay d = v.alongX ? block(m, v.pos, y, across, thick, high, len, false) : block(m, across, y, v.pos, len, high, thick, false);
        d.setTeleportDuration(10);
        v.parts.add(d);
    }

    // ---------------------------------------------------------------- the time bomb

    private static final class Bomb {
        UUID holder, from;
        int fuse, total, given;
        BlockDisplay tnt;
        /** Where somebody who is alone can get rid of it. */
        int[] defuse;
    }

    private final List<Bomb> bombs = new ArrayList<>();

    /** Somebody carries a lit bomb and has to touch another player to be rid of it; whoever has it at the end is blown up. */
    private void timeBomb() {
        List<Player> a = alive();
        if (a.isEmpty()) return;
        if (--wait <= 0 && bombs.isEmpty()) {
            int n = Math.max(1, Math.min(6, (a.size() + 3) / 7));
            List<Player> l = new ArrayList<>(a);
            java.util.Collections.shuffle(l, rnd);
            for (int i = 0; i < n; i++) {
                Bomb b = new Bomb();
                b.fuse = b.total = Math.max(130, 240 - wave * 25);
                b.tnt = block(Material.TNT, l.get(i).getLocation().getX(), l.get(i).getLocation().getY() + 2.9, l.get(i).getLocation().getZ(), 0.8f, 0.8f, 0.8f, true);
                b.tnt.setTeleportDuration(1);
                bombs.add(b);
                give(b, l.get(i), a.size() == 1);
            }
            wave++;
        }
        for (Iterator<Bomb> it = bombs.iterator(); it.hasNext(); ) {
            Bomb b = it.next();
            Player p = holder(b, a);
            if (p == null) {
                // whoever had it is out of the round: the nearest free player gets it, with time to do something
                Location l = b.tnt.getLocation();
                Player next = null;
                for (Player o : a) if (carries(o) == null && (next == null || o.getLocation().distanceSquared(l) < next.getLocation().distanceSquared(l))) next = o;
                if (next == null) {
                    free(b);
                    it.remove();
                    continue;
                }
                b.fuse = Math.max(b.fuse, 110);
                give(b, next, a.size() == 1);
                p = next;
            }
            Location l = p.getLocation();
            b.tnt.teleport(new Location(w, l.getX(), l.getY() + 2.9 + Math.sin(t * 0.4) * 0.08, l.getZ()));
            if (t % 4 == 0) e.big(Particle.SMOKE, l.getX(), l.getY() + 3.4, l.getZ(), 3, 0.1, 0.1, 0.1, 0.01, null);
            if (t % 10 == 0) p.setGlowing(true);
            int beep = b.fuse > 120 ? 20 : b.fuse > 50 ? 10 : 4;
            if (b.fuse % beep == 0) {
                w.playSound(l, Sound.BLOCK_NOTE_BLOCK_HAT, 1.6f, 1.9f);
                p.playSound(l, Sound.BLOCK_NOTE_BLOCK_BIT, 1f, 1.9f);
            }
            if (b.defuse == null && a.size() == 1) {
                // nobody left to give it to: a longer fuse and a place to run to
                b.fuse = Math.max(b.fuse, 260 - wave * 15);
                b.defuse = spot(l.getX(), l.getZ(), 14, 28);
            }
            if (b.defuse != null) {
                double dx = b.defuse[0] + 0.5 - l.getX(), dz = b.defuse[2] + 0.5 - l.getZ(), d = Math.hypot(dx, dz);
                if (t % 4 == 0) {
                    for (int k = 0; k < 30; k += 2) e.big(Particle.HAPPY_VILLAGER, b.defuse[0] + 0.5, b.defuse[1] + 0.5 + k, b.defuse[2] + 0.5, 2, 0.4, 0.3, 0.4, 0, null);
                    bar(p, "dis.bomb.solo", String.format(java.util.Locale.ROOT, "%.1f", b.fuse / 20.0), DisEvent.arrow(p, dx, dz), (int) d);
                }
                if (d < 2.5 && Math.abs(l.getY() - b.defuse[1]) < 4) {
                    Lang.msg(p, "dis.bomb.defused");
                    p.playSound(l, Sound.ENTITY_PLAYER_LEVELUP, 0.8f, 1.6f);
                    free(b);
                    it.remove();
                    wait = 90;
                    continue;
                }
            } else if (t % 4 == 0) bar(p, "dis.bomb.hold", String.format(java.util.Locale.ROOT, "%.1f", b.fuse / 20.0));
            if (t - b.given > 12) for (Player o : a) {
                // not straight back to the one it came from
                if (o.equals(p) || carries(o) != null || o.getUniqueId().equals(b.from) && t - b.given < 40 || o.getLocation().distanceSquared(l) > 2.1 * 2.1) continue;
                b.from = p.getUniqueId();
                clean(p);
                give(b, o, false);
                break;
            }
            if (--b.fuse > 0) continue;
            it.remove();
            Player last = holder(b, a);
            free(b);
            wait = 90;
            if (last == null) continue;
            Location boom = last.getLocation().add(0, 1, 0);
            e.hurt(last, 17, DisPerks.Hurt.BLAST);
            w.createExplosion(boom, 3.5f, false, true);
        }
    }

    private Bomb carries(Player p) {
        for (Bomb b : bombs) if (p.getUniqueId().equals(b.holder)) return b;
        return null;
    }

    private static Player holder(Bomb b, List<Player> a) {
        for (Player p : a) if (p.getUniqueId().equals(b.holder)) return p;
        return null;
    }

    private void give(Bomb b, Player to, boolean alone) {
        b.holder = to.getUniqueId();
        b.given = t;
        b.defuse = null;
        to.setGlowing(true);
        // a little faster than the ones running away
        to.addPotionEffect(new PotionEffect(PotionEffectType.SPEED, b.fuse + 20, 0, false, false));
        to.showTitle(net.kyori.adventure.title.Title.title(Text.mm(Lang.t(to, "dis.bomb.title")), Text.mm(Lang.t(to, alone ? "dis.bomb.sub.solo" : "dis.bomb.sub")),
                net.kyori.adventure.title.Title.Times.times(java.time.Duration.ZERO, java.time.Duration.ofMillis(1500), java.time.Duration.ofMillis(300))));
        to.playSound(to.getLocation(), Sound.ENTITY_TNT_PRIMED, 1f, 1f);
    }

    private void clean(Player p) {
        p.setGlowing(false);
        p.removePotionEffect(PotionEffectType.SPEED);
    }

    private void free(Bomb b) {
        drop(b.tnt);
        Player p = b.holder == null ? null : org.bukkit.Bukkit.getPlayer(b.holder);
        if (p != null && g.isPlaying(p)) clean(p);
        b.holder = null;
    }

    // ---------------------------------------------------------------- the blood moon

    private static void stat(LivingEntity m, Attribute a, double v) {
        var x = m.getAttribute(a);
        if (x != null) x.setBaseValue(v);
    }

    /** Everything that walks at night at once, faster than usual, and more of it with every wave; phantoms for those on the roofs. */
    private void bloodMoon() {
        if (t % 5 == 0) for (Player p : alive()) p.spawnParticle(Particle.DUST, p.getLocation().add(0, 3, 0), 8, 6, 3, 6, 0, new Particle.DustOptions(Color.fromRGB(0xB00010), 1.4f));
        if (t % 90 != 1) return;
        wave++;
        int n = alive().size();
        e.sound(Sound.ENTITY_WOLF_GROWL, 0.8f, 0.5f);
        e.spawn(Zombie.class, 2 + wave / 2 + n / 3, z -> {
            z.setAdult();
            stat(z, Attribute.MOVEMENT_SPEED, 0.31);
            stat(z, Attribute.FOLLOW_RANGE, 60);
            stat(z, Attribute.ATTACK_DAMAGE, 5);
        });
        if (wave % 2 == 0) e.spawn(Skeleton.class, 1 + n / 5, s -> stat(s, Attribute.FOLLOW_RANGE, 40));
        e.spawn(Creeper.class, 1 + n / 5, c -> {
            stat(c, Attribute.MOVEMENT_SPEED, 0.3);
            stat(c, Attribute.FOLLOW_RANGE, 60);
            c.setPowered(rnd.nextInt(6) == 0);
        });
        if (wave % 2 == 1) e.spawn(Phantom.class, 1 + n / 4, f -> f.setSize(2));
    }
}
