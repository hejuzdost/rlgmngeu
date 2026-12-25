package eu.theredline.core;

import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Display;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.TextDisplay;
import org.bukkit.inventory.ItemStack;
import org.bukkit.util.Transformation;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Random;

/**
 * The set of a victory show: props made of display entities (blocks, items, letters, whole models) that move smoothly,
 * and the effects every act shares (flying debris, ripples in the ground, bolts, bursts of light). Everything is
 * measured from the middle of the stage floor: +x is the viewers' right, +y up, +z towards the viewers.
 */
final class VictoryStage {
    final World w;
    final Location o;
    final Random rnd = new Random();
    /** Ticks between two beats of the winner's music: the lights and the dancing follow it. */
    double beat = 9.375;
    private final List<Prop> props = new ArrayList<>();
    private final List<Bit> bits = new ArrayList<>();
    private final List<Ripple> ripples = new ArrayList<>();
    private final List<Later> later = new ArrayList<>();
    private int now;

    /** Pieces of debris in the air at once, at most: more would only cost the clients frames. */
    private static final int MAX_BITS = 90;

    VictoryStage(Location origin) {
        o = origin.clone();
        o.setYaw(0);
        o.setPitch(0);
        w = o.getWorld();
    }

    private record Later(int at, Runnable run) { }

    /** Runs {@code run} in {@code ticks} ticks, unless the show is over by then. */
    void later(int ticks, Runnable run) {
        later.add(new Later(now + Math.max(1, ticks), run));
    }

    Location at(double x, double y, double z) {
        return o.clone().add(x, y, z);
    }

    /** 1 on the beat, fading to 0 before the next one. */
    double pulse(int t) {
        double f = (t % beat) / beat;
        return (1 - f) * (1 - f);
    }

    /** True on the first tick of every {@code n}th beat. */
    boolean onBeat(int t, int n) {
        double len = beat * n;
        return (int) (t / len) != (int) ((t - 1) / len);
    }

    // ---------------------------------------------------------------- props

    static Quaternionf rot(double yaw, double pitch, double roll) {
        return new Quaternionf().rotateY((float) Math.toRadians(yaw)).rotateX((float) Math.toRadians(pitch)).rotateZ((float) Math.toRadians(roll));
    }

    /** One display entity. It stays at the stage's middle; only its transformation moves, so it glides between poses. */
    final class Prop {
        final Display d;
        private final boolean block;

        private Prop(Display d) {
            this.d = d;
            block = d instanceof BlockDisplay;
        }

        /** Its middle at x, y, z (a text: the bottom middle), turned and scaled, getting there in {@code ticks}. */
        Prop pose(double x, double y, double z, Quaternionf q, double sx, double sy, double sz, int ticks) {
            if (!d.isValid()) return this;
            Vector3f at = new Vector3f((float) x, (float) y, (float) z), s = new Vector3f((float) Math.max(0.001, sx), (float) Math.max(0.001, sy), (float) Math.max(0.001, sz));
            // a block display grows from its corner: move it back so it turns round its middle
            if (block) at.add(q.transform(new Vector3f(-s.x / 2, -s.y / 2, -s.z / 2)));
            d.setInterpolationDelay(0);
            d.setInterpolationDuration(ticks);
            d.setTransformation(new Transformation(at, new Quaternionf(q), s, new Quaternionf()));
            return this;
        }

        Prop pose(double x, double y, double z, double scale, int ticks) {
            return pose(x, y, z, new Quaternionf(), scale, scale, scale, ticks);
        }

        void look(Material m) {
            if (d instanceof BlockDisplay b && b.getBlock().getMaterial() != m) b.setBlock(m.createBlockData());
        }

        Prop glow(Color c) {
            d.setGlowing(true);
            d.setGlowColorOverride(c);
            return this;
        }

        void gone() {
            d.remove();
            props.remove(this);
        }
    }

    private Prop add(Display d) {
        d.setPersistent(false);
        d.setBrightness(new Display.Brightness(15, 15));
        d.setViewRange(3f);
        d.setTransformation(new Transformation(new Vector3f(), new Quaternionf(), new Vector3f(0.001f), new Quaternionf()));
        Prop p = new Prop(d);
        props.add(p);
        return p;
    }

    /** Props start invisibly small: give them their first pose with 0 ticks, or let them grow. */
    Prop block(Material m) {
        return add(w.spawn(o, BlockDisplay.class, d -> d.setBlock(m.createBlockData())));
    }

    Prop item(Material m) {
        return add(w.spawn(o, ItemDisplay.class, d -> d.setItemStack(new ItemStack(m))));
    }

    /** Letters facing the viewers. */
    Prop text(String mini) {
        return add(w.spawn(o, TextDisplay.class, d -> {
            d.text(Text.mm(mini));
            d.setBillboard(Display.Billboard.FIXED);
            d.setBackgroundColor(Color.fromARGB(0, 0, 0, 0));
            d.setShadowed(true);
            d.setSeeThrough(false);
        }));
    }

    /** A thing built of several blocks that moves as one. */
    final class Model {
        private record Part(Prop p, Vector3f off, Vector3f size, Quaternionf q) { }
        private final List<Part> parts = new ArrayList<>();

        Model part(Material m, double x, double y, double z, double sx, double sy, double sz) {
            return part(m, x, y, z, sx, sy, sz, new Quaternionf());
        }

        Model part(Material m, double x, double y, double z, double sx, double sy, double sz, Quaternionf q) {
            parts.add(new Part(block(m), new Vector3f((float) x, (float) y, (float) z), new Vector3f((float) sx, (float) sy, (float) sz), q));
            return this;
        }

        void pose(double x, double y, double z, Quaternionf q, double scale, int ticks) {
            for (Part k : parts) {
                Vector3f v = q.transform(new Vector3f(k.off).mul((float) scale));
                k.p.pose(x + v.x, y + v.y, z + v.z, new Quaternionf(q).mul(k.q), k.size.x * scale, k.size.y * scale, k.size.z * scale, ticks);
            }
        }

        void look(Material m) {
            for (Part k : parts) k.p.look(m);
        }

        void gone() {
            for (Part k : parts) k.p.gone();
            parts.clear();
        }
    }

    Model model() {
        return new Model();
    }

    /** Three crossed cubes: from a few blocks away it reads as a ball of {@code size}. */
    Model ball(Material a, Material b, Material c) {
        double k = 0.74;
        return model().part(a, 0, 0, 0, k, k, k).part(b, 0, 0, 0, k, k, k, rot(45, 45, 0)).part(c, 0, 0, 0, k, k, k, rot(0, 45, 45));
    }

    // ---------------------------------------------------------------- effects

    private static final class Bit {
        Prop p;
        double x, y, z, vx, vy, vz, size, spin;
        Vector3f axis;
        int age, life;
        boolean bounced;
    }

    /** {@code n} pieces thrown out of a point: they fly, tumble, bounce once and shrink away. */
    void debris(int n, double x, double y, double z, double power, double size, Material... of) {
        for (int i = 0; i < n && bits.size() < MAX_BITS; i++) {
            double a = rnd.nextDouble() * Math.PI * 2, out = power * (0.35 + rnd.nextDouble() * 0.65);
            fling(of[rnd.nextInt(of.length)], x, y, z, Math.cos(a) * out, power * (0.5 + rnd.nextDouble() * 0.9), Math.sin(a) * out, size * (0.6 + rnd.nextDouble() * 0.8), 30 + rnd.nextInt(18));
        }
    }

    /** One piece thrown with this speed (blocks per tick). */
    void fling(Material m, double x, double y, double z, double vx, double vy, double vz, double size, int life) {
        if (bits.size() >= MAX_BITS) return;
        Bit b = new Bit();
        b.p = m.isBlock() ? block(m) : item(m);
        b.x = x;
        b.y = y;
        b.z = z;
        b.vx = vx;
        b.vy = vy;
        b.vz = vz;
        b.size = size;
        b.life = life;
        b.spin = 12 + rnd.nextDouble() * 16;
        b.axis = new Vector3f(rnd.nextFloat() - 0.5f, rnd.nextFloat() - 0.5f, rnd.nextFloat() - 0.49f).normalize();
        b.p.pose(x, y, z, size, 0);
        bits.add(b);
    }

    private static final class Ripple {
        final List<Prop> ring = new ArrayList<>();
        double from, to, height, size;
        int age, life;
    }

    /** A ring of ground that heaves up and runs outwards from the middle. */
    void ripple(Material m, double from, double to, double height, double size, int life) {
        Ripple r = new Ripple();
        r.from = from;
        r.to = to;
        r.height = height;
        r.size = size;
        r.life = life;
        for (int i = 0; i < 20; i++) r.ring.add(block(m));
        ripples.add(r);
    }

    void dust(double x, double y, double z, Color c, double size, int n, double spread) {
        w.spawnParticle(Particle.DUST, at(x, y, z), n, spread, spread, spread, 0, new Particle.DustOptions(c, (float) size));
    }

    void puff(Particle p, double x, double y, double z, int n, double sx, double sy, double sz, double speed) {
        w.spawnParticle(p, at(x, y, z), n, sx, sy, sz, speed);
    }

    /** One particle sent off in a direction. */
    void shoot(Particle p, double x, double y, double z, double vx, double vy, double vz, double speed) {
        w.spawnParticle(p, at(x, y, z), 0, vx, vy, vz, speed);
    }

    void flash(double x, double y, double z, Color c) {
        w.spawnParticle(Particle.FLASH, at(x, y, z), 1, 0, 0, 0, 0, c);
    }

    void ring(double x, double y, double z, double r, Color c, double size, int n) {
        for (int i = 0; i < n; i++) {
            double a = i * Math.PI * 2 / n;
            dust(x + Math.cos(a) * r, y, z + Math.sin(a) * r, c, size, 1, 0);
        }
    }

    void boom(double x, double y, double z) {
        w.spawnParticle(Particle.EXPLOSION_EMITTER, at(x, y, z), 1);
    }

    /** A jet of fire (or sparks) shooting up from the floor for {@code ticks}. */
    void jet(Particle p, double x, double z, int ticks) {
        for (int k = 0; k < ticks; k += 2) later(k + 1, () -> {
            for (int i = 0; i < 9; i++)
                shoot(p, x + rnd.nextDouble() * 0.4 - 0.2, 0.2, z + rnd.nextDouble() * 0.4 - 0.2, rnd.nextDouble() * 0.12 - 0.06, 1, rnd.nextDouble() * 0.12 - 0.06, 0.25 + rnd.nextDouble() * 0.45);
        });
    }

    /** Fire jets on both sides of the stage. */
    void jets(Particle p, int ticks) {
        for (double x : new double[]{-7.5, 7.5}) for (double z : new double[]{-3, 3}) jet(p, x, z, ticks);
    }

    /** Lightning: a jagged line of light from the sky to x, z that is there for a moment. */
    void bolt(double x, double z, double thick, Material m) {
        double px = x + rnd.nextDouble() * 6 - 3, py = 24, pz = z - rnd.nextDouble() * 4;
        int n = 9;
        for (int i = 1; i <= n; i++) {
            double f = i / (double) n, left = 1 - f;
            double nx = x + (px - x) * left + (i == n ? 0 : rnd.nextDouble() * 2.6 - 1.3), ny = 24 * left, nz = z + (pz - z) * left + (i == n ? 0 : rnd.nextDouble() * 1.6 - 0.8);
            Prop p = rod(m, px, py, pz, nx, ny, nz, thick * (0.6 + 0.4 * f));
            // it flickers: thinner, then gone
            double ax = px, ay = py, az = pz;
            later(3, () -> between(p, ax, ay, az, nx, ny, nz, thick * 0.25, 2));
            later(6, p::gone);
            px = nx;
            py = ny;
            pz = nz;
        }
        flash(x, 1, z, Color.WHITE);
        puff(Particle.ELECTRIC_SPARK, x, 0.6, z, 35, 0.9, 0.4, 0.9, 0.35);
    }

    /** A bar between two points, there at once. */
    Prop rod(Material m, double x1, double y1, double z1, double x2, double y2, double z2, double thick) {
        Prop p = block(m);
        between(p, x1, y1, z1, x2, y2, z2, thick, 0);
        return p;
    }

    void between(Prop p, double x1, double y1, double z1, double x2, double y2, double z2, double thick, int ticks) {
        Vector3f d = new Vector3f((float) (x2 - x1), (float) (y2 - y1), (float) (z2 - z1));
        float len = d.length();
        if (len < 0.001f) return;
        Quaternionf q = new Quaternionf().rotationTo(new Vector3f(0, 1, 0), d.normalize());
        p.pose((x1 + x2) / 2, (y1 + y2) / 2, (z1 + z2) / 2, q, thick, len, thick, ticks);
    }

    /** What a rocket draws in the sky. */
    enum Burst { BALL, RING, HEART, STAR, WILLOW, DOUBLE }

    /** A rocket from the floor at x, z that bursts at height y. Silent: the only sound of the show is the music. */
    void rocket(double x, double y, double z, Burst shape, Color a, Color b) {
        int up = 14;
        Prop r = item(Material.FIREWORK_ROCKET);
        r.pose(x, 0.5, z, 1.6, 0);
        later(1, () -> r.pose(x, y, z, 1.6, up));
        for (int k = 2; k < up; k += 2) {
            double f = k / (double) up;
            later(k, () -> puff(Particle.FIREWORK, x, 0.5 + (y - 0.5) * f, z, 3, 0.06, 0.1, 0.06, 0.02));
        }
        later(up + 1, () -> {
            r.gone();
            burst(x, y, z, shape, a, b);
        });
    }

    void burst(double x, double y, double z, Burst shape, Color a, Color b) {
        flash(x, y, z, a);
        // it opens in three steps, like a real one
        for (int step = 1; step <= 3; step++) {
            double g = step / 3.0;
            float size = (float) (2.6 - step * 0.5);
            later(step * 2 - 1, () -> {
                int n = shape == Burst.BALL || shape == Burst.DOUBLE ? 46 : 34;
                for (int i = 0; i < n; i++) {
                    double dx, dy, dz = 0, u = i / (double) n * Math.PI * 2;
                    switch (shape) {
                        case RING -> {
                            dx = Math.cos(u) * 3.6;
                            dy = Math.sin(u) * 1.2;
                            dz = Math.sin(u) * 2.6;
                        }
                        case HEART -> {
                            dx = 16 * Math.pow(Math.sin(u), 3) * 0.2;
                            dy = (13 * Math.cos(u) - 5 * Math.cos(2 * u) - 2 * Math.cos(3 * u) - Math.cos(4 * u)) * 0.2;
                        }
                        case STAR -> {
                            // along the edges of a five-pointed star
                            double k = i / (double) n * 10;
                            int c = (int) k;
                            double f = k - c, r1 = c % 2 == 0 ? 3.6 : 1.5, r2 = c % 2 == 0 ? 1.5 : 3.6;
                            double a1 = Math.PI / 2 + c * Math.PI / 5, a2 = a1 + Math.PI / 5;
                            dx = Math.cos(a1) * r1 * (1 - f) + Math.cos(a2) * r2 * f;
                            dy = Math.sin(a1) * r1 * (1 - f) + Math.sin(a2) * r2 * f;
                        }
                        default -> {
                            double c = 1 - 2 * (i + 0.5) / n, s = Math.sqrt(1 - c * c), t = i * 2.399963;
                            double rr = shape == Burst.DOUBLE && i % 2 == 0 ? 1.7 : 3.2;
                            dx = Math.cos(t) * s * rr;
                            dy = c * rr;
                            dz = Math.sin(t) * s * rr;
                        }
                    }
                    w.spawnParticle(Particle.DUST_COLOR_TRANSITION, at(x + dx * g, y + dy * g, z + dz * g), 1, 0.04, 0.04, 0.04, 0, new Particle.DustTransition(i % 2 == 0 ? a : b, b, size));
                    if (shape == Burst.WILLOW && g == 1) shoot(Particle.FIREWORK, x + dx * 0.6, y + dy * 0.6, z + dz * 0.6, dx * 0.3, -0.25, dz * 0.3, 0.12);
                }
                if (g < 0.5) puff(Particle.FIREWORK, x, y, z, 30, 0.1, 0.1, 0.1, 0.22);
            });
        }
    }

    // ---------------------------------------------------------------- the clock

    void tick(int t) {
        now++;
        for (int i = 0; i < later.size(); i++) {
            Later l = later.get(i);
            if (l.at > now) continue;
            later.remove(i--);
            l.run.run();
        }
        if (now % 2 != 0) return;
        for (Iterator<Bit> it = bits.iterator(); it.hasNext(); ) {
            Bit b = it.next();
            b.age += 2;
            if (b.age > b.life) {
                b.p.gone();
                it.remove();
                continue;
            }
            b.vy -= 0.11;
            b.x += b.vx * 2;
            b.y += b.vy * 2;
            b.z += b.vz * 2;
            if (b.y < b.size / 2 && b.vy < 0 && !b.bounced) {
                b.y = b.size / 2;
                b.vy *= -0.4;
                b.vx *= 0.6;
                b.vz *= 0.6;
                b.bounced = true;
            } else if (b.bounced && b.y < b.size / 2) {
                b.y = b.size / 2;
                b.vy = 0;
                b.vx *= 0.5;
                b.vz *= 0.5;
                b.spin *= 0.4;
            }
            double left = Math.min(1, (b.life - b.age) / 8.0);
            Quaternionf q = new Quaternionf().rotationAxis((float) Math.toRadians(b.age * b.spin), b.axis);
            b.p.pose(b.x, b.y, b.z, q, b.size * left, b.size * left, b.size * left, 2);
        }
        for (Iterator<Ripple> it = ripples.iterator(); it.hasNext(); ) {
            Ripple r = it.next();
            r.age += 2;
            double f = r.age / (double) r.life;
            if (f > 1) {
                for (Prop p : r.ring) p.gone();
                it.remove();
                continue;
            }
            double rad = r.from + (r.to - r.from) * (1 - (1 - f) * (1 - f)), h = Math.sin(f * Math.PI) * r.height;
            int n = r.ring.size();
            for (int i = 0; i < n; i++) {
                double a = i * Math.PI * 2 / n;
                r.ring.get(i).pose(Math.cos(a) * rad, h - r.size * 0.45, Math.sin(a) * rad, rot(-Math.toDegrees(a), 0, -22 * Math.sin(f * Math.PI)),
                        r.size, r.size, Math.max(r.size, rad * Math.PI * 2 / n * 0.8), 2);
            }
        }
    }

    void clear() {
        later.clear();
        bits.clear();
        ripples.clear();
        for (Prop p : new ArrayList<>(props)) p.d.remove();
        props.clear();
    }
}
