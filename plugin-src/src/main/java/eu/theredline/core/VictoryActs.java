package eu.theredline.core;

import eu.theredline.core.VictoryStage.Burst;
import eu.theredline.core.VictoryStage.Model;
import eu.theredline.core.VictoryStage.Prop;
import org.bukkit.Color;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.joml.Quaternionf;

import java.util.ArrayList;
import java.util.List;

import static eu.theredline.core.VictoryStage.rot;

/**
 * The win animations: ten second acts of the winner's giant statue with real sets (a dragon to ride, a slot machine,
 * a moon to land on...), and the frame every act plays in (light beams, the WINNER letters, confetti, fireworks).
 * The lights, the dancing and the fire follow the beat of the winner's music.
 */
final class VictoryActs {
    private VictoryActs() { }

    /** The statue is out of the ground by then, and the acts end a moment before the show does. */
    static final int RISE = 25, END = 200;

    static Act of(String anim) {
        return switch (anim) {
            case "wa_dance" -> new Dance();
            case "wa_hearts" -> new Hearts();
            case "wa_fireworks" -> new Fireworks();
            case "wa_rainbow" -> new Rainbow();
            case "wa_lightning" -> new Storm();
            case "wa_tnt" -> new Tnt();
            case "wa_dragon" -> new Dragon();
            case "wa_redline" -> new Redline();
            case "wa_disco" -> new Disco();
            case "wa_ice" -> new Ice();
            case "wa_portal" -> new Portal();
            case "wa_totem" -> new Totem();
            case "wa_meteor" -> new Meteor();
            case "wa_rocket" -> new Rocket();
            case "wa_money" -> new Money();
            default -> new Basic();
        };
    }

    /** The colours an act is lit in: two beams, two for the effects, what the ground breaks into. */
    record Theme(Material beam1, Material beam2, Color a, Color b, Material rubble) { }

    /** Makes another statue of the winner, standing at x, z. */
    interface Copies {
        VictoryRig make(double x, double z, double scale);
    }

    abstract static class Act {
        VictoryStage s;
        VictoryRig m;
        Copies copies;

        Theme theme() {
            return new Theme(Material.YELLOW_STAINED_GLASS, Material.WHITE_STAINED_GLASS, Color.fromRGB(0xFFD36A), Color.WHITE, Material.GOLD_BLOCK);
        }

        abstract void tick(int t);

        /** Arms up, waving to the beat, small hops. */
        void cheer(int t) {
            double w = Math.sin(t / s.beat * Math.PI);
            m.pose(-18, -3, -165 + w * 14, -28, -165 - w * 14, 28, w * 6, -w * 6);
            m.to(m.wantX(), Math.abs(w) * 0.5, m.wantZ(), w * 8);
        }
    }

    // ---------------------------------------------------------------- small maths

    static double wave(double t, double period) {
        return Math.sin(t * Math.PI * 2 / period);
    }

    static double hop(double t, double from, double len, double height) {
        return t < from || t > from + len ? 0 : Math.sin((t - from) / len * Math.PI) * height;
    }

    /** 0 before {@code from}, 1 after {@code to}, soft at both ends. */
    static double ease(double t, double from, double to) {
        double f = Math.max(0, Math.min(1, (t - from) / (to - from)));
        return f * f * (3 - 2 * f);
    }

    /** Like ease, but it shoots a little past the end and settles. */
    static double pop(double t, double from, double to) {
        double f = Math.max(0, Math.min(1, (t - from) / (to - from))) - 1;
        return 1 + 2.7 * f * f * f + 1.7 * f * f;
    }

    static float heading(double dx, double dz) {
        return (float) Math.toDegrees(Math.atan2(-dx, dz));
    }

    /** Turned to face along dx, dy, dz. */
    static Quaternionf aim(double dx, double dy, double dz, double roll) {
        double len = Math.sqrt(dx * dx + dy * dy + dz * dz);
        return rot(Math.toDegrees(Math.atan2(dx, dz)), -Math.toDegrees(Math.asin(dy / len)), roll);
    }

    static Color rainbow(double h) {
        java.awt.Color c = java.awt.Color.getHSBColor((float) (h - Math.floor(h)), 0.85f, 1f);
        return Color.fromRGB(c.getRed(), c.getGreen(), c.getBlue());
    }

    private static final Material[] NEON = {Material.RED_CONCRETE, Material.ORANGE_CONCRETE, Material.YELLOW_CONCRETE, Material.LIME_CONCRETE,
            Material.LIGHT_BLUE_CONCRETE, Material.BLUE_CONCRETE, Material.MAGENTA_CONCRETE, Material.PINK_CONCRETE};
    private static final Material[] CONFETTI = {Material.RED_WOOL, Material.YELLOW_WOOL, Material.LIME_WOOL, Material.LIGHT_BLUE_WOOL, Material.MAGENTA_WOOL, Material.ORANGE_WOOL};

    // ---------------------------------------------------------------- the frame round every act

    static final class Frame {
        private static final double[][] LAMPS = {{-9, -6}, {9, -6}, {-5, -7}, {5, -7}, {-9.5, 2}, {9.5, 2}};
        private static final String LETTERS = "WINNER";
        /** How far the letters stand apart (an I is narrow). */
        private static final double[] SPACE = {-4.1, -2.6, -1.1, 0.75, 2.45, 4.1};
        private final VictoryStage s;
        private final Theme th;
        private final String banner;
        private final List<Prop> beams = new ArrayList<>(), title = new ArrayList<>();

        Frame(VictoryStage s, Theme th, String banner) {
            this.s = s;
            this.th = th;
            this.banner = banner;
        }

        void tick(int t) {
            if (t == 1) for (int i = 0; i < LAMPS.length; i++) beams.add(s.block(i % 2 == 0 ? th.beam1 : th.beam2));
            // the entrance: the ground cracks, smoke, the beams close in on the statue
            if (t < RISE) {
                s.puff(Particle.CAMPFIRE_COSY_SMOKE, 0, 0.5, 0, 4, 2.2, 0.2, 2.2, 0.02);
                if (t % 6 == 2) s.debris(5, 0, 0.3, 0, 0.42, 0.5, th.rubble, Material.SMOOTH_STONE);
            }
            if (t == RISE) {
                s.boom(0, 1, 0);
                s.flash(0, 4, 0, th.a);
                s.ripple(th.rubble, 1.5, 7, 1.1, 0.9, 16);
                s.debris(16, 0, 0.5, 0, 0.6, 0.6, th.rubble);
                s.jets(Particle.FLAME, 14);
            }
            if (t % 2 == 1) for (int i = 0; i < beams.size(); i++) {
                double[] l = LAMPS[i];
                double a = t * 0.045 + i * Math.PI / 3, open = ease(t, RISE, RISE + 18);
                double tx = Math.sin(a) * 9 * open + l[0] * 0.5 * open, ty = 6 + 18 * open, tz = -3 * open + Math.cos(a) * 6 * open;
                double dx = tx - l[0], dy = ty, dz = tz - l[1], k = 26 / Math.sqrt(dx * dx + dy * dy + dz * dz);
                double thick = (0.22 + 0.28 * s.pulse(t)) * ease(t, 2, 14) * (1 - ease(t, END - 10, END - 1));
                s.between(beams.get(i), l[0], 0.1, l[1], l[0] + dx * k, dy * k, l[1] + dz * k, thick, 2);
            }
            // from beat to beat the beams swap colours
            if (t > RISE && s.onBeat(t, 4)) {
                boolean odd = (int) (t / (s.beat * 4)) % 2 == 1;
                for (int i = 0; i < beams.size(); i++) beams.get(i).look(i % 2 == 0 == odd ? th.beam2 : th.beam1);
            }
            letters(t);
            if (t > RISE && t < 190 && t % 3 == 0) for (int i = 0; i < 6; i++)
                s.w.spawnParticle(Particle.FALLING_DUST, s.at(s.rnd.nextDouble() * 24 - 12, 12 + s.rnd.nextDouble() * 3, s.rnd.nextDouble() * 20 - 3), 1, CONFETTI[s.rnd.nextInt(CONFETTI.length)].createBlockData());
            // the finale: confetti cannons from both sides, a volley of rockets, fire
            if (t == 170 || t == 184) for (int side = -1; side <= 1; side += 2) for (int i = 0; i < 7; i++)
                s.fling(CONFETTI[s.rnd.nextInt(CONFETTI.length)], side * 9, 1, 2, -side * (0.12 + s.rnd.nextDouble() * 0.4), 0.9 + s.rnd.nextDouble() * 0.5, s.rnd.nextDouble() * 0.4 - 0.25, 0.28, 28);
            if (t == 158 || t == 165 || t == 172) for (int i = 0; i < 3; i++) {
                Burst[] b = Burst.values();
                s.rocket((i - 1) * 9 + s.rnd.nextDouble() * 4 - 2, 13 + s.rnd.nextDouble() * 5, -9 - s.rnd.nextDouble() * 3, b[s.rnd.nextInt(b.length)], th.a, i == 1 ? Color.WHITE : th.b);
            }
            if (t == 174) s.jets(Particle.FLAME, 16);
        }

        /** The sign: letters that fall in one after another, bounce, and then ride the beat (a team's sign is one piece). */
        private void letters(int t) {
            if (t == RISE) {
                if (banner != null) title.add(s.text(banner));
                else for (int i = 0; i < LETTERS.length(); i++) {
                    String c = "#" + Integer.toHexString(0x1000000 | mix(0xFFD36A, 0xFF4D5E, i / 5.0)).substring(1);
                    title.add(s.text("<" + c + "><bold>" + LETTERS.charAt(i)));
                }
            }
            if (t <= RISE || t % 2 == 1) return;
            for (int i = 0; i < title.size(); i++) {
                double at = RISE + 1 + i * 2, f = t - at;
                if (f < 0) continue;
                double drop = f < 10 ? 9 * (1 - f / 10) * (1 - f / 10) : hop(t, at + 10, 8, 0.7);
                double beat = s.pulse(t) * 0.35, out = 1 - ease(t, END - 8, END - 1);
                double x = banner != null ? 0 : SPACE[i], tilt = banner != null ? 0 : wave(t + i * 6, 48) * 5;
                double size = (banner != null ? 4 : 7) * (f < 4 ? 0.4 + f * 0.15 : 1) * (1 + beat * 0.3) * out;
                title.get(i).pose(x, 11.4 + drop + wave(t + i * 5, 40) * 0.18, -5, rot(0, 0, tilt), size, size, size, 2);
            }
        }

        private static int mix(int a, int b, double f) {
            int r = 0;
            for (int k = 0; k <= 16; k += 8) r |= (int) Math.round(((a >> k) & 255) * (1 - f) + ((b >> k) & 255) * f) << k;
            return r;
        }
    }

    // ---------------------------------------------------------------- the dancing (Dance and Disco)

    /** Seven moves of four beats each, all of them on the beat; {@code amount} how far they travel. */
    private static void dance(VictoryStage s, VictoryRig m, int t, double amount) {
        m.softness = 0.42;
        double b = t / s.beat, half = Math.sin(b * Math.PI), full = Math.sin(b * Math.PI * 2);
        double bounce = Math.abs(half) * 0.35, in = b % 4;
        boolean r = (int) b % 2 == 0;
        switch ((int) (b / 4) % 7) {
            case 0 -> {
                // points up left and right, the hips the other way
                m.pose(-12, 0, r ? -25 : -172, -18, r ? -172 : -25, 18, r ? -12 : 10, r ? 10 : -12);
                m.joint(VictoryRig.BODY, 0, 0, r ? 9 : -9);
                m.to((r ? 1 : -1) * 0.9 * amount, bounce, 0, r ? 20 : -20);
            }
            case 1 -> {
                // both arms swing across the body while the hips go against them
                m.pose(0, 0, -22, -38 - half * 45, -22, 38 - half * 45, 0, 0);
                m.joint(VictoryRig.BODY, 0, half * 20, -half * 7);
                m.joint(VictoryRig.LLEG, 0, 0, half * 10);
                m.joint(VictoryRig.RLEG, 0, 0, half * 10);
                m.to(-half * 0.5 * amount, 0, 0, half * 10);
            }
            case 2 -> {
                // side steps, arms pumping
                m.pose(4, 6, -80 + full * 40, -10, -80 - full * 40, 10, full * 30, -full * 30);
                m.to(Math.sin(b * Math.PI / 2) * 2.4 * amount, Math.abs(full) * 0.3, 0, Math.cos(b * Math.PI / 2) * 30);
            }
            case 3 -> {
                // two jumps with a whole turn each
                double k = in % 2 / 2;
                m.pose(-8, 0, -20, -80, -20, 80, 20, -20);
                m.to(0, Math.sin(k * Math.PI) * 1.9, 0, k * 360);
            }
            case 4 -> {
                // the freeze: an arm over the eyes, the other out, each side for two beats
                boolean l = in < 2;
                if (l) m.pose(22, 8, -118, 42, -112, 62, 6, -14);
                else m.pose(22, 8, -112, -62, -118, -42, -14, 6);
                m.joint(VictoryRig.HEAD, 24, l ? 28 : -28, 0);
                m.to((l ? 0.7 : -0.7) * amount, in % 2 < 0.5 ? 0.5 : 0, 0.5, l ? -14 : 14);
            }
            case 5 -> {
                // the robot: square arms that snap on the beat
                m.softness = 0.8;
                int k = (int) (b * 2) % 4;
                m.pose(0, 0, k < 2 ? -90 : -8, -8, k == 0 || k == 3 ? -90 : -8, 8, 0, 0);
                m.joint(VictoryRig.HEAD, 0, new double[]{0, 35, 0, -35}[k], 0);
                m.to(0, 0, 0, new double[]{-25, -25, 25, 25}[k]);
            }
            default -> {
                boolean open = (int) (b * 2) % 2 == 0;
                m.pose(-14, -2, open ? -170 : -12, open ? -30 : -12, open ? -170 : -12, open ? 30 : 12, 0, 0);
                m.joint(VictoryRig.LLEG, 0, 0, open ? -24 : -2);
                m.joint(VictoryRig.RLEG, 0, 0, open ? 24 : 2);
                m.to(0, Math.abs(full) * 0.9, 0, 0);
            }
        }
    }

    /** A dance floor of glowing tiles over the podium. */
    private static final class Floor {
        private final List<Prop> tiles = new ArrayList<>();
        private final List<int[]> at = new ArrayList<>();

        Floor(VictoryStage s) {
            for (int x = -6; x <= 6; x += 2) for (int z = -6; z <= 6; z += 2)
                if (Math.hypot(x, z) < 6.4) {
                    tiles.add(s.block(NEON[Math.floorMod(x + z, 8)]).pose(x, 0.04, z, new Quaternionf(), 1.88, 0.08, 1.88, 0));
                    at.add(new int[]{x / 2, z / 2});
                }
        }

        /** A new pattern: rings, stripes, a chessboard, random. */
        void step(VictoryStage s, int n) {
            for (int i = 0; i < tiles.size(); i++) {
                int x = at.get(i)[0], z = at.get(i)[1];
                int c = switch (n / 4 % 4) {
                    case 0 -> Math.max(Math.abs(x), Math.abs(z)) * 2 + n;
                    case 1 -> x + z + n;
                    case 2 -> Math.floorMod(x + z + n, 2) * 3 + n / 2;
                    default -> s.rnd.nextInt(8);
                };
                tiles.get(i).look(NEON[Math.floorMod(c, NEON.length)]);
            }
        }
    }

    // ---------------------------------------------------------------- the acts

    /** Without a cosmetic: waves, a golden trophy comes down from the sky, it lifts it up, bows and cheers. */
    private static final class Basic extends Act {
        private Model cup;

        @Override void tick(int t) {
            if (t == 1) cup = s.model().part(Material.POLISHED_BLACKSTONE, 0, 0.15, 0, 1.3, 0.3, 1.3).part(Material.GOLD_BLOCK, 0, 0.45, 0, 0.9, 0.3, 0.9)
                    .part(Material.GOLD_BLOCK, 0, 0.95, 0, 0.3, 0.8, 0.3).part(Material.GOLD_BLOCK, 0, 1.75, 0, 1.2, 1, 1.2)
                    .part(Material.RAW_GOLD_BLOCK, 0, 2.3, 0, 1.45, 0.18, 1.45)
                    .part(Material.GOLD_BLOCK, -0.9, 1.8, 0, 0.18, 0.75, 0.2).part(Material.GOLD_BLOCK, 0.9, 1.8, 0, 0.18, 0.75, 0.2)
                    .part(Material.GOLD_BLOCK, -0.75, 2.1, 0, 0.4, 0.16, 0.2).part(Material.GOLD_BLOCK, 0.75, 2.1, 0, 0.4, 0.16, 0.2);
            double cy = 0, cz = 0, spin = t * 5;
            if (t <= 50) {
                m.pose(-6, -2, -10, -10, -168, 22 + wave(t, 14) * 24, 2, -2);
                m.to(0, 0, 0, wave(t, 50) * 18);
                cy = 26;
            } else if (t <= 85) {
                // it sees the cup coming and reaches for it
                m.pose(-38, -6, -165, -14, -165, 14, 3, -3);
                m.to(0, 0, 0, 0);
                cy = 26 - 17.4 * ease(t, 50, 84);
                if (t % 2 == 0) s.dust(0, cy + 1, cz, Color.fromRGB(0xFFD36A), 1.6, 5, 0.8);
            } else if (t <= 135) {
                double w = Math.abs(Math.sin(t / s.beat * Math.PI));
                if (t == 86) {
                    s.flash(0, 9, 0, Color.fromRGB(0xFFD36A));
                    s.ripple(Material.GOLD_BLOCK, 1.5, 7, 1.2, 0.9, 16);
                }
                m.pose(-22, -5, -172, -10, -172, 10, w * 14, -w * 14);
                m.to(0, w * 1.1, 0, (t - 86) * 7.35);
                cy = 8.6 + m.y();
            } else if (t <= 160) {
                double b = Math.sin((t - 135) / 25.0 * Math.PI);
                m.pose(b * 45, b * 30, -172 + b * 85, -10, -172 + b * 85, 10, 0, 0);
                m.to(0, 0, 0, 0);
                cy = 8.6 - b * 5;
                cz = b * 4;
            } else {
                double w = Math.abs(Math.sin(t / s.beat * Math.PI));
                m.pose(-22, -5, -172, -10, -172, 10, w * 14, -w * 14);
                m.to(0, w * 1.3, 0, wave(t, 30) * 14);
                cy = 8.6 + m.y();
            }
            cup.pose(0, cy, cz, rot(spin, 0, 0), t > 85 ? 1.15 + s.pulse(t) * 0.15 : 1.15, 1);
            if (t > 86 && t % 3 == 0) s.puff(Particle.END_ROD, 0, cy + 1.5, cz, 2, 1.2, 1, 1.2, 0.03);
        }
    }

    /** Two walls of speakers, an equalizer behind, dance moves on the beat. */
    private static final class Dance extends Act {
        private final List<Prop> cones = new ArrayList<>(), bars = new ArrayList<>();
        private final double[] level = new double[13];

        @Override Theme theme() {
            return new Theme(Material.MAGENTA_STAINED_GLASS, Material.CYAN_STAINED_GLASS, Color.fromRGB(0xE040C0), Color.fromRGB(0x30E0FF), Material.PURPLE_CONCRETE);
        }

        @Override void tick(int t) {
            if (t == 1) {
                for (int k6 = 0; k6 < 6; k6++) {
                    int side = k6 < 3 ? -1 : 1, k = k6 % 3;
                    double x = side * 8.2, y = 1.35 + k * 2.6;
                    Prop box = s.block(Material.BLACK_CONCRETE);
                    int d = k * 4;
                    s.later(d + 2, () -> box.pose(x, y, -2.5, rot(-side * 24, 0, 0), 2.7, 2.5, 2, 8));
                    cones.add(s.block(Material.GRAY_CONCRETE));
                    cones.add(s.block(k == 1 ? Material.CYAN_CONCRETE : Material.MAGENTA_CONCRETE));
                }
                for (int i = 0; i < 13; i++) bars.add(s.block(NEON[i % NEON.length]));
            }
            if (t > 18 && t % 2 == 0) {
                double p = s.pulse(t);
                for (int i = 0; i < cones.size(); i++) {
                    int side = i < 6 ? -1 : 1, k = i % 6 / 2;
                    boolean inner = i % 2 == 1;
                    double size = (inner ? 0.8 : 1.7) + p * 0.35, out = 1.05 + (inner ? 0.12 : 0) + p * 0.25, yaw = Math.toRadians(-side * 24);
                    cones.get(i).pose(side * 8.2 + Math.sin(yaw) * out, 1.35 + k * 2.6, -2.5 + Math.cos(yaw) * out, rot(-side * 24, 0, 0), size, size, 0.2, 2);
                }
                for (int i = 0; i < bars.size(); i++) {
                    double want = 0.6 + (p * 0.75 + s.rnd.nextDouble() * 0.5) * (7 - Math.abs(i - 6) * 0.55);
                    level[i] = want > level[i] ? want : level[i] * 0.78;
                    bars.get(i).pose((i - 6) * 1.12, level[i] / 2, -7, new Quaternionf(), 0.9, level[i], 0.5, 2);
                }
                // sound waves out of the speakers
                if (s.onBeat(t, 1) || s.onBeat(t - 1, 1)) for (int side = -1; side <= 1; side += 2)
                    s.ring(side * 7.4, 0.3, -0.8, 1.6, side < 0 ? Color.fromRGB(0xE040C0) : Color.fromRGB(0x30E0FF), 1.6, 14);
            }
            if (t % 3 == 0) s.w.spawnParticle(Particle.NOTE, s.at(s.rnd.nextDouble() * 8 - 4, 6 + s.rnd.nextDouble() * 4, 0), 0, s.rnd.nextDouble(), 0, 0, 1);
            if (t > RISE && s.onBeat(t, 8)) s.jets(Particle.SOUL_FIRE_FLAME, 8);
            if (t < 184) dance(s, m, t, 1);
            else cheer(t);
        }
    }

    /** A beating heart of blocks behind the statue; it walks up, bows, offers a rose, floats, and the heart bursts. */
    private static final class Hearts extends Act {
        private Model heart;
        private final List<Model> small = new ArrayList<>();

        @Override Theme theme() {
            return new Theme(Material.PINK_STAINED_GLASS, Material.RED_STAINED_GLASS, Color.fromRGB(0xFF6FA8), Color.fromRGB(0xFF2050), Material.PINK_CONCRETE);
        }

        private Model heart(Material a, Material b) {
            return s.model().part(a, -1.5, 2.5, 0, 2, 1, 1).part(a, 1.5, 2.5, 0, 2, 1, 1).part(a, 0, 1, 0, 7, 2, 1).part(a, 0, -0.5, 0, 5, 1, 1)
                    .part(a, 0, -1.5, 0, 3, 1, 1).part(a, 0, -2.5, 0, 1, 1, 1).part(b, -2, 1.6, 0.06, 1, 1, 1);
        }

        @Override void tick(int t) {
            if (t == 1) {
                m.hold(Material.POPPY, null);
                heart = heart(Material.RED_CONCRETE, Material.PINK_CONCRETE);
                for (int i = 0; i < 5; i++) small.add(heart(i % 2 == 0 ? Material.PINK_CONCRETE : Material.RED_CONCRETE, Material.WHITE_CONCRETE));
            }
            if (heart != null && t < 168 && t % 2 == 0) {
                // lub-dub
                double p = s.pulse(t), size = pop(t, RISE, RISE + 16) * (1.75 + p * 0.22) * (1 + ease(t, 150, 168) * 0.35);
                heart.pose(ease(t, 150, 168) * wave(t, 3) * 0.25, 7, -6.2, rot(wave(t, 90) * 14, 0, 0), size, 2);
            }
            if (t == 168) {
                heart.gone();
                heart = null;
                s.flash(0, 7, -5, Color.fromRGB(0xFF6FA8));
                s.boom(0, 7, -5);
                s.debris(40, 0, 7, -5, 0.62, 0.55, Material.RED_CONCRETE, Material.PINK_CONCRETE, Material.POPPY);
                s.puff(Particle.HEART, 0, 7, -3, 40, 5, 3, 2, 0);
            }
            for (int i = 0; i < small.size() && t % 2 == 0; i++) {
                // little hearts circling the statue while it floats
                double on = pop(t, 98 + i * 2, 110 + i * 2) * (1 - ease(t, 160, 168)), a = t * 0.09 + i * Math.PI * 2 / 5;
                small.get(i).pose(m.x() + Math.cos(a) * 4.2, m.y() + 4 + wave(t + i * 9, 36) * 1.3, m.z() + Math.sin(a) * 4.2, rot(90 - Math.toDegrees(a), 0, 0), Math.max(0.001, 0.2 * on), 2);
            }
            if (t <= 60) {
                double w = wave(t, 26);
                m.pose(0, -2, -w * 30 - 6, -6, w * 12 + 24, 6, w * 28, -w * 28);
                m.to(wave(t, 40) * 0.5, Math.abs(w) * 0.2, t / 60.0 * 3.5, wave(t, 40) * 12);
                if (t % 5 == 0) s.fling(Material.PINK_PETALS, m.x(), 0.5, m.z(), s.rnd.nextDouble() * 0.2 - 0.1, 0.35, s.rnd.nextDouble() * 0.2 - 0.1, 0.8, 24);
            } else if (t <= 100) {
                if (t < 78) m.pose(45, 28, 18, -6, 18, 6, 0, 0);
                else {
                    // down on one knee with the rose
                    m.pose(-14, -4, -40, 26, -100, 6, -82, 18);
                }
                m.to(0, t < 78 ? 0 : -1.1, 3.5, 0);
                if (t == 84 || t == 92) s.puff(Particle.HEART, 0, 5, 6, 18, 1.4, 1, 0.8, 0);
            } else if (t <= 160) {
                m.pose(-18, -4, -60, -60, -60, 60, 8, -14);
                m.to(0, ease(t, 100, 140) * 3, 2, (t - 100) * 6);
                if (t % 2 == 0) s.puff(Particle.CHERRY_LEAVES, 0, 9, 1, 4, 4, 1, 3, 0);
            } else {
                boolean r = (int) (t / s.beat) % 2 == 0;
                m.pose(-5, 0, r ? -8 : -128, r ? -8 : 22, r ? -128 : -8, r ? -22 : 8, 0, 0);
                m.to(0, 3 - 3 * ease(t, 160, 178), 3, 0);
                if (s.onBeat(t, 1)) s.puff(Particle.HEART, r ? 1.5 : -1.5, 6, 6, 8, 0.8, 0.8, 1.5, 0);
            }
            if (t % 4 == 0) s.puff(Particle.HEART, m.x(), 7, m.z(), 1, 3, 1, 3, 0);
        }
    }

    /** The conductor: five mortars fire on its command, every salvo another shape, a volley of everything at the end. */
    private static final class Fireworks extends Act {
        private static final double[] TUBES = {-8, -4.5, 0, 4.5, 8};
        private final List<Prop> tubes = new ArrayList<>();
        private final double[] kick = new double[5];

        @Override Theme theme() {
            return new Theme(Material.BLUE_STAINED_GLASS, Material.YELLOW_STAINED_GLASS, Color.fromRGB(0x4C8CFF), Color.fromRGB(0xFFD36A), Material.BLUE_CONCRETE);
        }

        private void fire(int i, Burst b, double h, Color c1, Color c2) {
            kick[i] = 1;
            s.puff(Particle.CLOUD, TUBES[i], 2.2, -6, 8, 0.2, 0.2, 0.2, 0.06);
            s.rocket(TUBES[i], h, -6.5, b, c1, c2);
        }

        @Override void tick(int t) {
            if (t == 1) {
                m.hold(Material.BLAZE_ROD, Material.BLAZE_ROD);
                for (int i = 0; i < 5; i++) tubes.add(s.block(i % 2 == 0 ? Material.BLUE_CONCRETE : Material.RED_CONCRETE));
            }
            if (t % 2 == 0) for (int i = 0; i < 5; i++) {
                kick[i] *= 0.7;
                double up = pop(t, 10 + i * 3, 22 + i * 3);
                tubes.get(i).pose(TUBES[i], up * 1.1 - kick[i] * 0.7, -6, rot(0, 0, -TUBES[i] * 1.5), 1.1, Math.max(0.01, 2.2 * up), 1.1, 2);
            }
            double b = t / s.beat, w = Math.sin(b * Math.PI);
            if (t < 40) {
                // taps the desk: attention, please
                m.pose(8, 5, -70 + wave(t, 6) * 10, 14, -70 - wave(t, 6) * 10, -14, 0, 0);
                m.to(0, 0, 0, 180 * (1 - ease(t, 20, 38)));
            } else if (t < 128) {
                int n = (int) b;
                boolean left = n % 2 == 0;
                m.pose(-26, -5, left ? -172 : -60, left ? -25 : -45, left ? -60 : -172, left ? 45 : 25, w * 12, -w * 12);
                m.to(w * 0.6, Math.abs(w) * 0.4, 0, left ? 24 : -24);
                if (s.onBeat(t, 1)) {
                    Burst[] all = {Burst.BALL, Burst.RING, Burst.HEART, Burst.STAR, Burst.WILLOW, Burst.DOUBLE};
                    int i = left ? 3 + n / 2 % 2 : n / 2 % 2;
                    fire(i, all[n % all.length], 11 + s.rnd.nextDouble() * 4, rainbow(n * 0.17), rainbow(n * 0.17 + 0.12));
                }
            } else if (t < 146) {
                // winds up for the big one: crouched, drum roll
                m.pose(25, 22, -30 + wave(t, 4) * 16, -30, -30 - wave(t, 4) * 16, 30, -26, 20);
                m.to(0, -0.6, 0, 0);
                for (int i = 0; i < 5; i++) if (t % 3 == 0) s.puff(Particle.SMOKE, TUBES[i], 2.3, -6, 3, 0.2, 0.1, 0.2, 0.02);
            } else {
                m.pose(-32, -8, -170, -40, -170, 40, 14, -14);
                m.to(0, hop(t, 146, 22, 2.8), 0, t < 168 ? (t - 146) * 16.4 : 0);
                if (t == 146) {
                    s.ripple(Material.BLUE_CONCRETE, 1.5, 7, 1.1, 0.9, 16);
                    for (int i = 0; i < 5; i++) fire(i, i == 2 ? Burst.STAR : i % 2 == 0 ? Burst.DOUBLE : Burst.HEART, i == 2 ? 17 : 13, rainbow(i / 5.0), rainbow(i / 5.0 + 0.1));
                }
                if (t == 156 || t == 162 || t == 170 || t == 178) for (int i = (t / 2) % 2; i < 5; i += 2) fire(i, Burst.WILLOW, 14 + s.rnd.nextDouble() * 3, Color.fromRGB(0xFFD36A), Color.WHITE);
                if (t > 168) cheer(t);
            }
        }
    }

    /** A rainbow builds itself under the statue as it surfs over it; a splash of gold at its end, then colours everywhere. */
    private static final class Rainbow extends Act {
        private static final Material[] BANDS = {Material.RED_CONCRETE, Material.ORANGE_CONCRETE, Material.YELLOW_CONCRETE, Material.LIME_CONCRETE, Material.LIGHT_BLUE_CONCRETE, Material.PURPLE_CONCRETE};
        private static final int SEGS = 13;
        private static final double Z = -4.5;

        @Override Theme theme() {
            return new Theme(Material.LIGHT_BLUE_STAINED_GLASS, Material.MAGENTA_STAINED_GLASS, Color.fromRGB(0x34C8E8), Color.fromRGB(0xFF60C0), Material.WHITE_CONCRETE);
        }

        private static double x(double a, double r) {
            return -Math.cos(a) * r;
        }

        private static double y(double a, double r) {
            return Math.sin(a) * r * 0.55 - 0.3;
        }

        @Override void tick(int t) {
            if (t <= 34) {
                // backs up to the left and takes a run
                m.pose(10, 18, 35, -20, 35, 20, wave(t, 8) * 30, -wave(t, 8) * 30);
                m.to(-9.5 * ease(t, RISE, 34), 0, Z * ease(t, RISE, 34), 80 * ease(t, RISE, 34));
            } else if (t <= 104) {
                double f = (t - 34) / 70.0, a = 0.16 + f * (Math.PI - 0.32), r = 8.4;
                // the arch: each piece pops up just ahead of the feet
                int seg = (int) (f * SEGS), before = (int) ((t - 35) / 70.0 * SEGS);
                if (seg != before || t == 35) for (int k = t == 35 ? 0 : before + 1; k <= Math.min(seg, SEGS - 1); k++) {
                    double a1 = (k + 0.5) / SEGS * Math.PI;
                    for (int c = 0; c < BANDS.length; c++) {
                        double br = 8 - c * 0.55, dx = Math.sin(a1) * br, dy = Math.cos(a1) * br * 0.55;
                        double len = Math.hypot(dx, dy) * Math.PI / SEGS * 1.08;
                        Quaternionf q = rot(0, 0, Math.toDegrees(Math.atan2(dy, dx)));
                        Prop p = s.block(BANDS[c]);
                        p.pose(x(a1, br), y(a1, br) - 1.5, Z, q, len * 0.3, 0.1, 0.5, 0);
                        s.later(1 + c, () -> p.pose(x(a1, br), y(a1, br), Z, q, len, 0.5, 1.6, 5));
                    }
                }
                m.softness = 0.6;
                // surfing: sideways, knees bent, arms out for balance
                m.pose(-4, 10, -30, -78 + wave(t, 18) * 14, -30, 78 + wave(t, 18) * 14, -24, 26);
                m.to(x(a, r), y(a, r) + 0.35, Z, 40 + f * 280);
                for (int i = 0; i < 4; i++) s.dust(m.x(), m.y() + 0.3 + i * 0.3, Z, rainbow(t / 30.0 + i * 0.2), 2, 2, 0.3);
            } else if (t <= 130) {
                // leaps off the end in a somersault of light, back to the middle
                m.softness = 0.35;
                double f = ease(t, 104, 128);
                m.pose(-20, -4, -165, -50, -165, 50, 24, -24);
                m.to(8 - 8 * f, hop(t, 104, 24, 5), Z - (Z - 1) * f, (t - 104) * 27.7);
                if (t == 106) {
                    s.debris(26, 8.2, 0.6, Z, 0.55, 0.5, Material.GOLD_BLOCK, Material.GOLD_INGOT, Material.GOLD_NUGGET, Material.EMERALD);
                    s.flash(8.2, 1, Z, Color.fromRGB(0xFFD36A));
                }
                if (t == 128) {
                    s.ripple(Material.RED_CONCRETE, 1, 6, 1, 0.7, 14);
                    s.later(4, () -> s.ripple(Material.YELLOW_CONCRETE, 1, 6.5, 1, 0.7, 14));
                    s.later(8, () -> s.ripple(Material.LIGHT_BLUE_CONCRETE, 1, 7, 1, 0.7, 14));
                }
            } else {
                cheer(t);
                if (t % 2 == 0) for (int k = 0; k < 6; k++) {
                    double a = t * 0.14 + k * Math.PI / 3, h = (t * 0.22 + k * 1.3) % 8;
                    s.dust(Math.cos(a) * 3.4, h, 1 + Math.sin(a) * 3.4, rainbow(k / 6.0 + t / 60.0), 2.2, 2, 0.08);
                }
                if (s.onBeat(t, 2)) s.burst(s.rnd.nextDouble() * 14 - 7, 10 + s.rnd.nextDouble() * 3, -7, Burst.RING, rainbow(s.rnd.nextDouble()), rainbow(s.rnd.nextDouble()));
            }
        }
    }

    /** Storm clouds roll in, the lightning charges the statue up until it hangs in the sky and comes down like thunder. */
    private static final class Storm extends Act {
        private final List<Prop> clouds = new ArrayList<>(), arcs = new ArrayList<>();

        @Override Theme theme() {
            return new Theme(Material.LIGHT_BLUE_STAINED_GLASS, Material.WHITE_STAINED_GLASS, Color.fromRGB(0x9FE0FF), Color.WHITE, Material.POLISHED_DEEPSLATE);
        }

        @Override void tick(int t) {
            if (t == 1) {
                m.hold(Material.TRIDENT, null);
                for (int i = 0; i < 16; i++) clouds.add(s.block(i % 3 == 0 ? Material.LIGHT_GRAY_CONCRETE_POWDER : i % 3 == 1 ? Material.GRAY_CONCRETE_POWDER : Material.GRAY_WOOL));
                for (int i = 0; i < 6; i++) arcs.add(s.block(Material.LIGHT_BLUE_STAINED_GLASS));
            }
            // the clouds turn overhead, closing in, and part at the end
            if (t % 4 == 1) for (int i = 0; i < clouds.size(); i++) {
                double a = t * 0.02 + i * Math.PI * 2 / 16, far = 26 - 18 * ease(t, 1, 40) + 26 * ease(t, 172, 199), r = far + (i % 4) * 1.6;
                clouds.get(i).pose(Math.cos(a) * r, 15.5 + (i % 3) * 0.8, -4 + Math.sin(a) * r * 0.6, rot(i * 40 + t, 0, 0), 5 + i % 3, 1.5, 3.4, 4);
            }
            if (t <= 44) {
                m.pose(-30, -3, -12, -15, -172, 10, 8, -8);
                m.to(0, 0, 0, 0);
                if (t % 11 == 10) s.bolt(s.rnd.nextBoolean() ? 9 : -9, -8, 0.3, Material.WHITE_STAINED_GLASS);
            } else if (t <= 124) {
                // struck, again and again, and lifted higher each time
                m.pose(-22 + wave(t, 3) * 4, -4, -70, -62, -172, 22, 12 + wave(t, 4) * 5, -12);
                m.to(0, ease(t, 44, 118) * 4.6, 0, (t - 44) * (4 + (t - 44) * 0.09));
                if (t == 45) s.bolt(0, 0, 0.7, Material.SEA_LANTERN);
                if (t > 50 && t % 12 == 0) {
                    double a = s.rnd.nextDouble() * Math.PI * 2;
                    s.bolt(Math.cos(a) * 6, Math.sin(a) * 5, 0.42, Material.WHITE_STAINED_GLASS);
                    s.debris(5, Math.cos(a) * 6, 0.4, Math.sin(a) * 5, 0.4, 0.45, Material.POLISHED_DEEPSLATE);
                }
                // arcs of electricity jumping round it
                if (t % 2 == 0) for (int i = 0; i < arcs.size(); i++) {
                    double a = s.rnd.nextDouble() * 6.28, h = m.y() + s.rnd.nextDouble() * 7, a2 = a + 0.9 + s.rnd.nextDouble() * 0.8, r = 2.4;
                    s.between(arcs.get(i), Math.cos(a) * r, h, Math.sin(a) * r, Math.cos(a2) * r, h + s.rnd.nextDouble() * 3 - 1.5, Math.sin(a2) * r, 0.12, 0);
                }
                s.puff(Particle.ELECTRIC_SPARK, 0, m.y() + 3.5, 0, 6, 1.5, 2.4, 1.5, 0.2);
            } else if (t <= 134) {
                // hangs still for a breath, the trident over its head
                if (t == 125) for (Prop p : arcs) p.gone();
                m.pose(-30, -8, -168, -14, -176, 12, 22, -10);
                m.to(0, 5.4, 0, 0);
            } else if (t <= 160) {
                m.softness = 0.5;
                m.pose(26, 24, 18, -30, -58, 14, -60, 30);
                m.to(0, -1, 0, 0);
                if (t == 138) {
                    s.boom(0, 0.6, 0);
                    s.ripple(Material.POLISHED_DEEPSLATE, 1, 8, 1.9, 1.2, 18);
                    s.later(5, () -> s.ripple(Material.LIGHT_BLUE_STAINED_GLASS, 1, 8, 1.4, 0.8, 18));
                    s.debris(26, 0, 0.5, 0, 0.72, 0.7, Material.POLISHED_DEEPSLATE, Material.COBBLED_DEEPSLATE);
                    for (int i = 0; i < 8; i++) {
                        double a = i * Math.PI / 4;
                        s.later(1 + i, () -> s.bolt(Math.cos(a) * 6.4, Math.sin(a) * 6.4, 0.4, Material.WHITE_STAINED_GLASS));
                    }
                }
            } else {
                m.softness = 0.28;
                m.pose(-32, -5, -25, -30, -176, 8 + wave(t, 20) * 6, 5, -5);
                m.to(0, 0, 0, 0);
                if (t == 168 || t == 180 || t == 190) {
                    s.bolt(-7, -4, 0.35, Material.WHITE_STAINED_GLASS);
                    s.bolt(7, -4, 0.35, Material.WHITE_STAINED_GLASS);
                }
                if (t % 2 == 0) s.puff(Particle.ELECTRIC_SPARK, -1.6, 9.5, 0, 6, 0.4, 0.8, 0.4, 0.25);
            }
        }
    }

    /** Small blasts go fine, so it orders the giant one: it does not go fine. */
    private static final class Tnt extends Act {
        private Prop big, count;

        @Override Theme theme() {
            return new Theme(Material.RED_STAINED_GLASS, Material.ORANGE_STAINED_GLASS, Color.fromRGB(0xFF4030), Color.fromRGB(0xFFB040), Material.STONE);
        }

        private void small(double x, double z) {
            Prop p = s.block(Material.TNT);
            double x0 = m.x(), z0 = m.z();
            p.pose(x0, 7, z0, 1.2, 0);
            for (int k = 2; k <= 16; k += 2) {
                double f = k / 16.0, y = 7 * (1 - f) + Math.sin(f * Math.PI) * 4 + 0.6 * f;
                Quaternionf q = rot(0, f * 540, f * 200);
                s.later(k - 1, () -> p.pose(x0 + (x - x0) * f, y, z0 + (z - z0) * f, q, 1.2, 1.2, 1.2, 2));
            }
            s.later(19, () -> {
                p.gone();
                s.boom(x, 0.8, z);
                s.debris(9, x, 0.6, z, 0.5, 0.45, Material.STONE, Material.COBBLESTONE, Material.RED_CONCRETE);
            });
        }

        @Override void tick(int t) {
            if (t == 1) m.hold(Material.TNT, Material.FLINT_AND_STEEL);
            if (t < 72) {
                int k = t % 18;
                m.pose(k < 9 ? -8 : 12, k < 9 ? -6 : 14, -25, -20, k < 9 ? -178 : -50, 15, k < 9 ? 12 : -24, k < 9 ? -12 : 20);
                m.to(wave(t, 72) * 1.5, 0, 0, wave(t, 36) * 30);
                if (k == 9 && t > RISE) small((t / 18) % 2 == 0 ? -6 : 6, t < 50 ? -4 : 2);
            } else if (t < 92) {
                // whistles for more: the giant one drops in and the ground jumps
                m.hold(null, Material.FLINT_AND_STEEL);
                m.pose(-40, -6, -12, -12, -140, -10, 0, 0);
                m.to(-4 * ease(t, 72, 84), 0, 1, -30);
                if (t == 72) {
                    big = s.block(Material.TNT);
                    big.pose(3, 26, -1, 6, 0);
                    s.later(1, () -> big.pose(3, 3, -1, 6, 12));
                    s.later(13, () -> {
                        s.ripple(Material.STONE, 3, 8, 0.9, 0.9, 12);
                        s.debris(10, 3, 0.4, -1, 0.5, 0.5, Material.STONE);
                        big.pose(3, 2.5, -1, new Quaternionf(), 6.8, 5, 6.8, 2);
                    });
                    s.later(15, () -> big.pose(3, 3, -1, 6, 3));
                }
            } else if (t < 108) {
                // leans in and lights the fuse, very pleased
                m.pose(20, 26, -95 + wave(t, 5) * 14, 14, -30, 20, -20, 18);
                m.to(-2.6, 0, 1, -70);
                s.puff(Particle.LARGE_SMOKE, 3, 6.4, -1, 2, 0.1, 0.1, 0.1, 0.02);
                s.puff(Particle.LAVA, 3, 6.3, -1, 1, 0, 0, 0, 0);
            } else if (t < 150) {
                // 3, 2, 1: the block swells and flashes, the statue runs in circles
                double a = (t - 108) * 0.2;
                m.softness = 0.5;
                m.hold(null, null);
                m.pose(-10, 12, -165 + wave(t, 5) * 25, -35, -165 - wave(t, 5) * 25, 35, wave(t, 7) * 48, -wave(t, 7) * 48);
                m.to(Math.cos(a) * -5.6, Math.abs(wave(t, 7)) * 0.4, Math.sin(a) * 4 + 0.6, heading(Math.sin(a) * 5.6, Math.cos(a) * 4));
                int left = 3 - (t - 108) / 14;
                if ((t - 108) % 14 == 0) {
                    if (count != null) count.gone();
                    count = s.text("<" + (left == 3 ? "#ffe14d" : left == 2 ? "#ff9a2e" : "#ff2a2a") + "><bold>" + left);
                    Prop c = count;
                    c.pose(3, 6.4, 2.4, 3, 0);
                    s.later(1, () -> c.pose(3, 6.2, 2.4, 14, 5));
                    s.later(8, () -> c.pose(3, 6.6, 2.4, 0.01, 5));
                }
                double swell = 6 + (t - 108) / 42.0 * 1.2 + (t % 6 < 3 ? 0.35 : 0);
                if (t % 3 == 0) {
                    big.look(t % 6 < 3 ? Material.WHITE_CONCRETE : Material.TNT);
                    big.pose(3 + wave(t, 5) * 0.12, swell / 2, -1, swell, 2);
                }
            } else {
                if (t == 150) {
                    big.gone();
                    if (count != null) count.gone();
                    for (int i = 0; i < 7; i++) s.boom(s.rnd.nextDouble() * 8 - 4, 1 + s.rnd.nextDouble() * 5, s.rnd.nextDouble() * 6 - 3);
                    s.flash(0, 4, 0, Color.WHITE);
                    s.flash(0, 4, 3, Color.fromRGB(0xFFB040));
                    s.debris(56, 0, 1, 0, 1.05, 0.95, Material.STONE, Material.COBBLESTONE, Material.RED_CONCRETE, Material.WHITE_CONCRETE, Material.MAGMA_BLOCK);
                    s.ripple(Material.MAGMA_BLOCK, 1, 8, 1.8, 1.2, 18);
                    s.jets(Particle.FLAME, 20);
                    m.wearChest(Material.NETHERITE_CHESTPLATE);
                }
                if (t < 180) {
                    // over the roofs, limbs everywhere
                    m.pose(wave(t, 7) * 30, wave(t, 11) * 20, -90 + wave(t, 6) * 80, -60, -90 - wave(t, 6) * 80, 60, wave(t, 5) * 55, -wave(t, 5) * 55);
                    m.to(0, hop(t, 150, 30, 11), 0, (t - 150) * 27);
                    s.puff(Particle.CAMPFIRE_COSY_SMOKE, m.x(), m.y() + 3, m.z(), 3, 0.5, 1, 0.5, 0.02);
                } else {
                    // black as coal, smoking, thumb up
                    if (t == 181) s.ripple(Material.COARSE_DIRT, 1, 6, 0.8, 0.8, 12);
                    m.pose(wave(t, 9) * 6, 0, -8, -10, -92, 4, 0, 0);
                    m.joint(VictoryRig.BODY, 0, 0, wave(t, 14) * 7);
                    m.to(0, 0, 0, 0);
                    s.puff(Particle.LARGE_SMOKE, 0, 8, 0, 3, 0.4, 0.2, 0.4, 0.02);
                }
            }
        }
    }

    /** A whole dragon: it circles in, the statue jumps on its back and rides it, fire over the stage, a last salute. */
    private static final class Dragon extends Act {
        private static final int CHAIN = 13;
        private final List<Model> chain = new ArrayList<>();
        private Model head, jaw, wl, wr, wl2, wr2;

        @Override Theme theme() {
            return new Theme(Material.PURPLE_STAINED_GLASS, Material.MAGENTA_STAINED_GLASS, Color.fromRGB(0xC050FF), Color.fromRGB(0x6020B0), Material.END_STONE);
        }

        /** Where the dragon's body is at this moment of its flight. */
        private static double[] path(double t) {
            if (t > 160) {
                // it turns off and hovers beside the statue, reared up
                double f = ease(t, 160, 176);
                double[] a = circle(160);
                return new double[]{a[0] * (1 - f) - 4.2 * f, a[1] + (7.4 - a[1]) * f + wave(t, 30) * 0.5 * f, a[2] * (1 - f) - 2.6 * f};
            }
            if (t < 30) {
                double f = 1 - ease(t, -30, 30);
                double[] a = circle(t);
                return new double[]{a[0] - 26 * f, a[1] + 16 * f, a[2] - 24 * f};
            }
            return circle(t);
        }

        private static double[] circle(double t) {
            double u = t * 0.062;
            return new double[]{Math.sin(u) * 8.5, 3.4 + Math.sin(u * 2) * 1.3, -1.5 + Math.cos(u) * 5.5};
        }

        private static double[] dir(double t) {
            double[] a = path(t - 1), b = path(t + 1);
            double[] d = {b[0] - a[0], b[1] - a[1], b[2] - a[2]};
            double f = ease(t, 162, 176);
            // hovering it looks at the crowd
            return new double[]{d[0] * (1 - f), d[1] * (1 - f), d[2] * (1 - f) + f};
        }

        @Override void tick(int t) {
            Material skin = Material.BLACK_CONCRETE, scale = Material.OBSIDIAN, bone = Material.POLISHED_BLACKSTONE, eye = Material.MAGENTA_CONCRETE;
            if (t == 1) {
                head = s.model().part(skin, 0, 0, 0.4, 1.7, 1.2, 1.8).part(skin, 0, -0.1, 1.9, 1.2, 0.7, 1.4).part(eye, -0.72, 0.25, 1.1, 0.35, 0.28, 0.45).part(eye, 0.72, 0.25, 1.1, 0.35, 0.28, 0.45)
                        .part(Material.BONE_BLOCK, -0.6, 0.9, -0.6, 0.28, 0.28, 1.5, rot(-10, 28, 0)).part(Material.BONE_BLOCK, 0.6, 0.9, -0.6, 0.28, 0.28, 1.5, rot(10, 28, 0));
                jaw = s.model().part(bone, 0, -0.18, 1.1, 1.1, 0.28, 2.1).part(Material.CRYING_OBSIDIAN, 0, 0, 1.1, 0.8, 0.1, 1.8);
                for (int i = 0; i < CHAIN; i++) {
                    double w = i < 3 ? 1 + i * 0.25 : i < 6 ? 2.5 : Math.max(0.35, 2.2 - (i - 5) * 0.27);
                    chain.add(s.model().part(i % 2 == 0 ? skin : scale, 0, 0, 0, w, w * 0.85, 1.75).part(eye, 0, w * 0.5, 0, 0.22, 0.5, 0.7));
                }
                wl = wing(3.4, 3.2);
                wr = wing(3.4, 3.2);
                wl2 = wing(3.6, 2.4);
                wr2 = wing(3.6, 2.4);
            }
            if (t % 2 == 1) {
                double[] h = path(t + 5), hd = dir(t + 5);
                double bank = 18 * (1 - ease(t, 160, 176));
                Quaternionf hq = aim(hd[0], hd[1], hd[2], bank);
                head.pose(h[0], h[1] + 0.8, h[2], hq, 1.15, 2);
                double open = breathing(t) ? 32 : 6;
                jaw.pose(h[0], h[1] + 0.35, h[2], new Quaternionf(hq).mul(rot(0, open, 0)), 1.15, 2);
                double hover = ease(t, 162, 178);
                for (int i = 0; i < CHAIN; i++) {
                    double at = t + 3 - i * 2.1;
                    double[] p = path(at), d = dir(at);
                    // hovering, the body would fold into one point: it hangs down in a curve instead
                    double hx = Math.sin(t * 0.08 - i * 0.5) * i * 0.12, hy = -i * 0.62 + (i < 3 ? 0.5 : 0), hz = -Math.min(i, 5) * 0.55 + Math.max(0, i - 7) * 0.5;
                    double[] q = path(t);
                    Quaternionf r = aim(d[0], d[1] * (1 - hover) + 1.6 * hover, d[2], bank);
                    chain.get(i).pose(p[0] * (1 - hover) + (q[0] + hx) * hover, p[1] * (1 - hover) + (q[1] + hy) * hover, p[2] * (1 - hover) + (q[2] + hz) * hover, r, 1, 2);
                }
                // the wings beat slower when it glides
                double at = t + 3 - 4 * 2.1, flap = wave(t, 26) * 34 + 8;
                double[] p = path(at), d = dir(at);
                double x = p[0] * (1 - hover) + path(t)[0] * hover, y = p[1] * (1 - hover) + (path(t)[1] - 2) * hover, z = p[2] * (1 - hover) + (path(t)[2] - 2.2) * hover;
                Quaternionf b = aim(d[0], d[1] * (1 - hover) + 1.9 * hover, d[2], bank);
                for (int side = -1; side <= 1; side += 2) {
                    Quaternionf q1 = new Quaternionf(b).mul(rot(0, 0, side * flap)), q2 = new Quaternionf(b).mul(rot(0, 0, side * (flap * 0.4 - 10)));
                    var in = q1.transform(new org.joml.Vector3f(side * 3.1f, 0.7f, 0));
                    var tip = q1.transform(new org.joml.Vector3f(side * 4.8f, 0.7f, 0)).add(q2.transform(new org.joml.Vector3f(side * 1.8f, 0, 0)));
                    (side < 0 ? wl : wr).pose(x + in.x, y + in.y, z + in.z, q1, 1, 2);
                    (side < 0 ? wl2 : wr2).pose(x + tip.x, y + tip.y, z + tip.z, q2, 1, 2);
                }
            }
            if (breathing(t)) {
                double[] h = path(t + 8), d = dir(t + 5);
                double len = Math.sqrt(d[0] * d[0] + d[1] * d[1] + d[2] * d[2]);
                for (int i = 0; i < 10; i++) {
                    double sp = 0.35;
                    s.shoot(i % 3 == 0 ? Particle.SOUL_FIRE_FLAME : Particle.FLAME, h[0], h[1] + 0.5, h[2], d[0] / len + s.rnd.nextDouble() * sp - sp / 2, d[1] / len - 0.15 + s.rnd.nextDouble() * sp - sp / 2, d[2] / len + s.rnd.nextDouble() * sp - sp / 2, 0.35 + s.rnd.nextDouble() * 0.35);
                }
                s.w.spawnParticle(Particle.DRAGON_BREATH, s.at(h[0], h[1] + 0.4, h[2]), 5, 0.4, 0.3, 0.4, 0.02, 1.0f);
            }
            if (t <= 34) {
                // it looks for the beast in the sky
                double[] p = path(t);
                m.pose(-28, -3, -8, -10, -128, 34, 0, 0);
                m.to(0, 0, 0, Math.max(-60, Math.min(60, heading(p[0], Math.max(4, p[2] + 10)))));
            } else if (t <= 160) {
                double[] p = path(t - 3), d = dir(t - 3);
                double on = ease(t, 34, 50);
                m.softness = 0.28 + 0.5 * on;
                double py = p[1] + 1.2;
                m.to(p[0] * on, py * on + hop(t, 34, 16, 3), p[2] * on, heading(d[0], d[2]));
                double w = wave(t, 26);
                // riding: a wide stance, one arm holding on, the other swinging a hat that isn't there
                if (t < 50) m.pose(-15, 5, -150, -40, -150, 40, 26, -26);
                else m.pose(-10, 8 + w * 4, -48, -20, -168 + w * 22, 22, -28, 24);
            } else {
                double f = ease(t, 160, 176);
                double[] p = path(157);
                m.softness = 0.45;
                m.pose(-22, -5, -168, -34, -168, 34, t < 176 ? 20 : 4, t < 176 ? -20 : -4);
                m.to(p[0] * (1 - f), (p[1] + 1.2) * (1 - f) + hop(t, 160, 16, 2.5), p[2] * (1 - f) + 2 * f, 0);
                m.to(m.wantX() + 3.4 * f, hop(t, 160, 16, 2.5) + (p[1] + 1.2) * (1 - f), m.wantZ(), -8);
                if (t == 177) {
                    s.ripple(Material.END_STONE, 1, 7.5, 1.4, 1, 16);
                    s.debris(16, 0, 0.5, 2, 0.6, 0.6, Material.END_STONE, Material.PURPUR_BLOCK);
                    s.w.spawnParticle(Particle.DRAGON_BREATH, s.at(0, 1, 0), 80, 4, 0.4, 4, 0.04, 1.0f);
                }
            }
        }

        private static boolean breathing(int t) {
            return t > 62 && t < 88 || t > 118 && t < 142 || t > 182;
        }

        private Model wing(double wide, double deep) {
            return s.model().part(Material.PURPLE_CONCRETE, 0, 0, 0, wide, 0.12, deep).part(Material.BLACK_CONCRETE, 0, 0.05, deep / 2, wide, 0.32, 0.32).part(Material.BLACK_CONCRETE, wide / 2 - 0.1, 0.03, 0, 0.2, 0.22, deep);
        }
    }

    /** The rarest one: red lines race into the statue, rings spin up round it, two colossal swords fall from the sky, wings of light open. */
    private static final class Redline extends Act {
        private final List<Prop> lines = new ArrayList<>(), feathers = new ArrayList<>(), cracks = new ArrayList<>();
        private final List<List<Prop>> gyro = new ArrayList<>();
        /** Where the two swords stick in the ground: beside the statue, so it doesn't hide them. */
        private static final double SX = 5.4, SZ = -3.4;
        private final Color red = Color.fromRGB(0xFF1F3D);

        @Override Theme theme() {
            return new Theme(Material.RED_STAINED_GLASS, Material.WHITE_STAINED_GLASS, red, Color.WHITE, Material.POLISHED_BLACKSTONE);
        }

        @Override void tick(int t) {
            if (t == 1) {
                for (int i = 0; i < 12; i++) lines.add(s.block(Material.RED_CONCRETE));
                for (int r = 0; r < 3; r++) {
                    List<Prop> ring = new ArrayList<>();
                    for (int i = 0; i < 14; i++) ring.add(s.block(r == 1 ? Material.WHITE_CONCRETE : Material.RED_CONCRETE));
                    gyro.add(ring);
                }
            }
            // the lines: from the edge of the stage into its middle, again and again
            if (t < 56 && t % 2 == 1) for (int i = 0; i < lines.size(); i++) {
                double a = i * Math.PI / 6, f = ((t + i * 5) % 20) / 20.0, r1 = 9 * (1 - f), r2 = Math.min(9, r1 + 2.6 * (1 - f) + 0.2);
                int glide = (t + i * 5) % 20 < 2 ? 0 : 2;
                s.between(lines.get(i), Math.cos(a) * r1, 0.12 + (1 - r1 / 9) * 1.2, Math.sin(a) * r1, Math.cos(a) * r2, 0.12, Math.sin(a) * r2, 0.24, glide);
            }
            if (t == 56) for (Prop p : lines) p.gone();
            // three rings turning round three axes, faster and faster, until they burst
            if (t > 20 && t < 116 && t % 2 == 0) {
                double grow = pop(t, 22, 40), speed = (t - 20) * (0.03 + (t - 20) * 0.0011), end = 1 + ease(t, 104, 116) * 0.8;
                for (int r = 0; r < 3; r++) {
                    double rad = (3.4 + r * 0.75) * grow * end;
                    Quaternionf q = r == 0 ? rot(Math.toDegrees(speed), 70, 0) : r == 1 ? rot(40, Math.toDegrees(speed * 1.2), 20) : rot(-Math.toDegrees(speed), 20, 70);
                    for (int i = 0; i < 14; i++) {
                        double a = i * Math.PI / 7 + speed;
                        var v = q.transform(new org.joml.Vector3f((float) (Math.cos(a) * rad), 0, (float) (Math.sin(a) * rad)));
                        gyro.get(r).get(i).pose(v.x, m.y() + 4 + v.y, v.z, new Quaternionf(q).mul(rot(-Math.toDegrees(a), 0, 0)), 0.24, 0.24, Math.max(0.01, rad * 0.3), 2);
                    }
                }
            }
            if (t == 116) {
                for (List<Prop> r : gyro) for (Prop p : r) p.gone();
                s.debris(26, 0, 7, 0, 0.8, 0.45, Material.RED_CONCRETE, Material.WHITE_CONCRETE, Material.REDSTONE_BLOCK);
                s.flash(0, 7, 0, red);
            }
            if (t <= 34) {
                m.pose(20, 25, 25 + wave(t, 3) * 4, -30, 25 - wave(t, 3) * 4, 30, -20, 18);
                m.to(0, -0.4, 0, 0);
            } else if (t <= 112) {
                m.pose(-26, -6, -60 + wave(t, 5) * 3, -70, -60 - wave(t, 5) * 3, 70, 14, -16);
                m.to(0, ease(t, 34, 80) * 3.6, 0, 0);
                if (t % 2 == 0) for (int k = 0; k < 4; k++) {
                    double a = t * 0.22 + k * Math.PI / 2;
                    s.dust(Math.cos(a) * 2.6, (t * 0.2 + k) % 9, Math.sin(a) * 2.6, k % 2 == 0 ? red : Color.WHITE, 2, 2, 0.05);
                }
                s.puff(Particle.FLAME, 0, m.y() + 2, 0, 3, 0.8, 1.4, 0.8, 0.03);
            } else if (t <= 128) {
                // calls the swords
                m.pose(-42, -10, -30, -40, -176, 6, 10, -14);
                m.to(0, 3.6, 0, 0);
                if (t == 114) {
                    for (int side = -1; side <= 1; side += 2) {
                        Prop sword = s.item(Material.NETHERITE_SWORD).glow(red);
                        // the item's blade runs corner to corner: turned so that it points straight down
                        Quaternionf down = rot(0, 0, 135 + side * 7);
                        double x = side * SX;
                        sword.pose(x, 36, SZ, down, 12, 12, 12, 0);
                        s.later(1, () -> sword.pose(x, 6, SZ, down, 12, 12, 12, 11));
                    }
                }
                if (t == 126) {
                    s.boom(-SX, 1, SZ);
                    s.boom(SX, 1, SZ);
                    s.ripple(Material.POLISHED_BLACKSTONE, 1.5, 8, 2.1, 1.3, 18);
                    s.later(4, () -> s.ripple(Material.REDSTONE_BLOCK, 1, 8, 1.4, 0.8, 18));
                    for (int side = -1; side <= 1; side += 2) s.debris(16, side * SX, 0.6, SZ, 0.8, 0.8, Material.POLISHED_BLACKSTONE, Material.REDSTONE_BLOCK, Material.BLACKSTONE);
                    s.jets(Particle.FLAME, 22);
                    // cracks of light run out from the blades
                    for (int i = 0; i < 10; i++) {
                        double x0 = i < 5 ? -SX : SX, a = Math.PI * (0.05 + i % 5 / 4.0 * 0.9), l1 = 2.4 + s.rnd.nextDouble() * 1.2, b = a + s.rnd.nextDouble() * 0.7 - 0.35, l2 = 2 + s.rnd.nextDouble() * 1.6;
                        Prop c1 = s.block(Material.RED_CONCRETE), c2 = s.block(Material.RED_CONCRETE);
                        double x1 = x0 + Math.cos(a) * l1, z1 = SZ + Math.sin(a) * l1;
                        s.between(c1, x0, 0.06, SZ, x0 + Math.cos(a) * 0.1, 0.06, SZ + Math.sin(a) * 0.1, 0.2, 0);
                        s.later(1, () -> s.between(c1, x0, 0.06, SZ, x1, 0.06, z1, 0.24, 4));
                        s.later(5, () -> s.between(c2, x1, 0.06, z1, x1 + Math.cos(b) * 0.1, 0.06, z1 + Math.sin(b) * 0.1, 0.16, 0));
                        s.later(6, () -> s.between(c2, x1, 0.06, z1, x1 + Math.cos(b) * l2, 0.06, z1 + Math.sin(b) * l2, 0.16, 4));
                        cracks.add(c1);
                        cracks.add(c2);
                    }
                }
            } else {
                double f = ease(t, 128, 140);
                m.softness = 0.4;
                if (t < 142) m.pose(22, 24, 20, -45, -52, 20, -58, 30);
                else m.pose(-20, -6, -28, -58, -28 - 146 * ease(t, 150, 158), 58 - 48 * ease(t, 150, 158), 5, -7);
                m.to(0, t < 142 ? 3.6 - 4.5 * f : 0, 1.5 * f, 0);
                if (t == 137) s.ripple(Material.POLISHED_BLACKSTONE, 1, 7, 1.2, 0.9, 14);
                // the wings: seven feathers on each side fan out one after another and breathe with the beat
                if (t == 140) for (int i = 0; i < 14; i++) feathers.add(s.block(i % 7 % 2 == 0 ? Material.RED_STAINED_GLASS : Material.RED_CONCRETE));
                if (t > 140 && t % 2 == 0) for (int i = 0; i < feathers.size(); i++) {
                    int side = i < 7 ? -1 : 1, k = i % 7;
                    double open = pop(t, 142 + k * 1.5, 156 + k * 1.5), a = Math.toRadians(78 - k * 17 * open + s.pulse(t) * 6 + wave(t, 50) * 4), len = (7.6 - k * 0.72) * Math.max(0.05, open);
                    double dx = side * Math.cos(a), dy = Math.sin(a), x0 = side * 0.7, y0 = 5.4 - k * 0.12;
                    s.between(feathers.get(i), x0, y0, 0.3, x0 + dx * len, y0 + dy * len, -0.4 - k * 0.08, 0.5, 2);
                }
                if (t == 150) m.hold(Material.NETHERITE_SWORD, null);
                if (t % 2 == 0) s.puff(Particle.FLAME, 0, 0.4, 0, 5, 4, 0.2, 3, 0.02);
                if (s.onBeat(t, 1) && t > 150) for (Prop p : cracks) p.look((int) (t / s.beat) % 2 == 0 ? Material.WHITE_CONCRETE : Material.RED_CONCRETE);
                if (t == 160 || t == 170 || t == 180) for (int side = -1; side <= 1; side += 2) s.rocket(side * 8, 13, -8, t == 170 ? Burst.STAR : Burst.DOUBLE, red, Color.WHITE);
            }
        }
    }

    /** A mirror ball with rays of light, a glowing dance floor, fog, and the wildest dancing. */
    private static final class Disco extends Act {
        private Model ball;
        private Prop rope;
        private Floor floor;
        private final List<Prop> rays = new ArrayList<>();
        private static final Material[] GLASS = {Material.RED_STAINED_GLASS, Material.YELLOW_STAINED_GLASS, Material.LIME_STAINED_GLASS, Material.CYAN_STAINED_GLASS, Material.BLUE_STAINED_GLASS, Material.MAGENTA_STAINED_GLASS};

        @Override Theme theme() {
            return new Theme(Material.MAGENTA_STAINED_GLASS, Material.LIME_STAINED_GLASS, Color.fromRGB(0xFF40E0), Color.fromRGB(0x60FF60), Material.PINK_CONCRETE);
        }

        @Override void tick(int t) {
            if (t == 1) {
                ball = s.ball(Material.SEA_LANTERN, Material.IRON_BLOCK, Material.DIAMOND_BLOCK);
                rope = s.block(Material.IRON_BLOCK);
                for (int i = 0; i < 12; i++) rays.add(s.block(GLASS[i % GLASS.length]));
            }
            if (t == RISE) floor = new Floor(s);
            if (floor != null && s.onBeat(t, 1)) floor.step(s, (int) (t / s.beat));
            double y = 26 - 13.6 * pop(t, 8, 40);
            if (t % 2 == 0) {
                ball.pose(0, y, -1, rot(t * 7, 0, 0), 3.4 + s.pulse(t) * 0.4, 2);
                s.between(rope, 0, y + 1, -1, 0, 30, -1, 0.14, 2);
                double on = ease(t, 40, 52);
                for (int i = 0; i < rays.size(); i++) {
                    // two crowns of rays turning against each other
                    boolean in = i % 2 == 0;
                    double a = t * (in ? 0.055 : -0.04) + i * Math.PI / 6, r = in ? 5.5 : 10;
                    s.between(rays.get(i), 0, y, -1, Math.cos(a) * r * on, y - (y - 0.1) * on + 0.01, -1 + Math.sin(a) * r * on, (0.1 + s.pulse(t) * 0.16) * on, 2);
                }
                if (t > 40) for (int i = 0; i < 4; i++) {
                    double a = s.rnd.nextDouble() * 6.28, r = 3 + s.rnd.nextDouble() * 8;
                    s.dust(Math.cos(a) * r, s.rnd.nextDouble() * 9, Math.sin(a) * r, Color.WHITE, 0.9, 1, 0);
                }
            }
            if (t % 5 == 0) s.puff(Particle.CLOUD, 0, 0.2, 0, 5, 5, 0.05, 5, 0.01);
            if (t < 186) dance(s, m, t + (int) (s.beat * 4), 1.7);
            else {
                // the final pose under the ball
                m.pose(-30, -4, -20, -52, -168, 26, 4, -12);
                m.joint(VictoryRig.BODY, 0, 0, 10);
                m.to(0, 0, 0, -20);
            }
        }
    }

    /** Frost creeps in, spikes shoot up, the statue freezes solid, breaks out and skates its lap of honour. */
    private static final class Ice extends Act {
        private Prop cube;
        private final List<Prop> spikes = new ArrayList<>();
        private final double[][] spot = new double[18][];

        @Override Theme theme() {
            return new Theme(Material.LIGHT_BLUE_STAINED_GLASS, Material.WHITE_STAINED_GLASS, Color.fromRGB(0x9FE8FF), Color.WHITE, Material.PACKED_ICE);
        }

        private void spike(int i, double height, int ticks) {
            double[] p = spot[i];
            double lean = 14;
            spikes.get(i).pose(p[0], height * 0.42, p[1], rot(-Math.toDegrees(Math.atan2(p[1], p[0])), 0, -lean).mul(rot(45, 0, 0)), 0.95, Math.max(0.01, height), 0.95, ticks);
        }

        @Override void tick(int t) {
            if (t == 1) for (int i = 0; i < 18; i++) {
                double a = i * Math.PI * 2 / 18 + 0.2, r = i % 2 == 0 ? 6.4 : 7.6;
                spot[i] = new double[]{Math.cos(a) * r, Math.sin(a) * r, Math.sin(a) > 0.5 ? 1.2 : 2.6 + s.rnd.nextDouble() * 2.6};
                spikes.add(s.block(i % 3 == 0 ? Material.BLUE_ICE : i % 3 == 1 ? Material.PACKED_ICE : Material.ICE));
            }
            // they shoot up one after another, round the stage
            if (t >= 28 && t < 28 + 18) {
                int i = t - 28;
                spike(i, spot[i][2] * 1.25, 3);
                s.later(4, () -> spike(i, spot[i][2], 4));
                s.puff(Particle.SNOWFLAKE, spot[i][0], 0.6, spot[i][1], 6, 0.3, 0.5, 0.3, 0.08);
            }
            if (t % 2 == 0) s.puff(Particle.SNOWFLAKE, 0, 11, -1, 5, 9, 2, 7, 0.01);
            if (t <= 50) {
                double sh = wave(t, 3);
                m.pose(12 + sh * 3, 8, -75, 35, -75, -35, 4, -4);
                m.to(sh * 0.08, 0, 0, 0);
                double a = t * 0.4, r = 4 - t / 50.0 * 2.2;
                for (int i = 0; i < 3; i++) s.puff(Particle.SNOWFLAKE, Math.cos(a + i * 2.1) * r, t / 50.0 * 8, Math.sin(a + i * 2.1) * r, 3, 0.1, 0.1, 0.1, 0);
            } else if (t <= 100) {
                if (t == 51) {
                    cube = s.block(Material.ICE);
                    cube.pose(0, 0.2, 0, new Quaternionf(), 5.4, 0.4, 5.4, 0);
                    s.later(1, () -> cube.pose(0, 4.5, 0, new Quaternionf(), 5, 9, 5, 7));
                }
                m.to(0, 0, 0, 0);
                // it cracks: a jolt on every beat, chips flying, each stronger than the last
                if (t > 64 && s.onBeat(t, 1)) {
                    double k = (t - 60) / 40.0;
                    s.debris((int) (3 + k * 6), 0, 4 + s.rnd.nextDouble() * 3, 2.4, 0.3 + k * 0.2, 0.4, Material.ICE, Material.PACKED_ICE);
                    cube.pose(s.rnd.nextDouble() * 0.4 - 0.2, 4.5, 0, rot(s.rnd.nextDouble() * 8 - 4, 0, (s.rnd.nextDouble() * 6 - 3) * k), 5 + k * 0.4, 9, 5 + k * 0.4, 1);
                    s.later(3, () -> cube.pose(0, 4.5, 0, new Quaternionf(), 5, 9, 5, 2));
                }
            } else if (t <= 122) {
                if (t == 101) {
                    cube.gone();
                    s.flash(0, 4, 0, Color.fromRGB(0x9FE8FF));
                    s.boom(0, 4, 0);
                    s.debris(52, 0, 4, 0, 0.8, 0.9, Material.ICE, Material.PACKED_ICE, Material.BLUE_ICE, Material.SNOW_BLOCK);
                    s.ripple(Material.PACKED_ICE, 1.5, 7.5, 1.6, 1.1, 16);
                    s.puff(Particle.SNOWFLAKE, 0, 4, 0, 160, 4, 4, 4, 0.25);
                }
                m.pose(-28, -8, -130, -72, -130, 72, 16, -16);
                m.to(0, hop(t, 101, 20, 3.6), 0, (t - 101) * 18);
            } else if (t <= 172) {
                // a figure of eight on one blade, ice rising in its wake
                double u = (t - 122) / 50.0 * Math.PI * 2, x = Math.sin(u) * 5, z = Math.sin(u * 2) * 2.6;
                m.softness = 0.5;
                double lean = Math.sin(u) * 14;
                m.pose(-14, 24, 20, -62, 20, 62, 44, -6);
                m.joint(VictoryRig.BODY, 24, 0, lean);
                m.to(x, 0.1, z, heading(Math.cos(u) * 5, Math.cos(u * 2) * 5.2));
                s.puff(Particle.SNOWFLAKE, m.x(), 0.3, m.z(), 6, 0.4, 0.1, 0.4, 0.06);
                if (t % 2 == 0) s.dust(m.x(), 0.15, m.z(), Color.fromRGB(0xC8F4FF), 2.4, 3, 0.2);
            } else {
                // a fast spin on the spot, then the pose
                m.softness = 0.4;
                boolean spin = t < 188;
                m.pose(-20, -4, spin ? -174 : -165, spin ? 4 : -48, spin ? -174 : -165, spin ? -4 : 48, 0, spin ? 0 : 20);
                m.to(0, 0, 0, spin ? (t - 172) * 45 : 0);
                if (t == 188) {
                    s.ripple(Material.BLUE_ICE, 1, 6.5, 1, 0.8, 11);
                    for (int i = 0; i < 18; i++) spike(i, spot[i][2] * 1.5, 4);
                }
                if (spin) s.ring(0, (t - 172) * 0.5, 0, 2.6, Color.fromRGB(0x9FE8FF), 1.8, 10);
            }
        }
    }

    /** Portals open round the stage; it jumps in and out of them, and brings back its copies from other worlds. */
    private static final class Portal extends Act {
        private static final double[][] GATES = {{-7, 0.2, -1, 24}, {7, 0.2, -1, -24}, {0, 0.6, -6, 0}};
        private final List<Model> gates = new ArrayList<>();
        private final List<Prop> veils = new ArrayList<>();
        private final List<VictoryRig> twins = new ArrayList<>();

        @Override Theme theme() {
            return new Theme(Material.PURPLE_STAINED_GLASS, Material.MAGENTA_STAINED_GLASS, Color.fromRGB(0xB04BFF), Color.fromRGB(0x40E0D0), Material.OBSIDIAN);
        }

        private void swirl(int g, int n) {
            double[] p = GATES[g];
            s.puff(Particle.REVERSE_PORTAL, p[0], p[1] + 4.5, p[2], n, 1.4, 2.6, 0.5, 0.12);
        }

        /** Through a gate at tick {@code at}: into one, out of the other. */
        private void hopThrough(int t, int at, int len, int in, int out) {
            double[] a = GATES[in], b = GATES[out];
            int k = t - at;
            m.softness = 0.45;
            if (k < 9) {
                // a dive into it
                m.pose(-10, 25, -170, -8, -170, 8, 30, 10);
                double f = ease(k, 0, 9);
                m.to(a[0] * f, hop(k, 0, 9, 1), a[2] * f, heading(a[0], a[2]));
            }
            if (k == 9) {
                swirl(in, 90);
                s.flash(a[0], 4.5, a[2], Color.fromRGB(0xB04BFF));
                m.to(b[0], b[1], b[2], heading(-b[0], 6 - b[2]));
                m.snap();
                swirl(out, 90);
            }
            if (k >= 9) {
                double f = ease(k, 10, len);
                m.pose(-14, -4, -80, -60, -80, 60, -24, 20);
                m.to(b[0] * (1 - f), hop(k, 10, len - 10, 2.4), b[2] * (1 - f), heading(-b[0] * (1 - f), 10));
            }
        }

        @Override void tick(int t) {
            if (t == 1) for (int g = 0; g < 3; g++) {
                Model f = s.model();
                Material o = Material.OBSIDIAN, c = Material.CRYING_OBSIDIAN;
                f.part(o, -2.4, 0, 0, 0.8, 7, 0.9).part(o, 2.4, 0, 0, 0.8, 7, 0.9).part(o, 0, 4.4, 0, 3, 0.8, 0.9).part(o, 0, -4.4, 0, 3, 0.8, 0.9)
                        .part(c, -1.8, 3.8, 0, 1.6, 0.8, 0.85, rot(0, 0, 40)).part(c, 1.8, 3.8, 0, 1.6, 0.8, 0.85, rot(0, 0, -40))
                        .part(c, -1.8, -3.8, 0, 1.6, 0.8, 0.85, rot(0, 0, -40)).part(c, 1.8, -3.8, 0, 1.6, 0.8, 0.85, rot(0, 0, 40));
                gates.add(f);
                veils.add(s.block(Material.PURPLE_STAINED_GLASS));
            }
            if (t % 2 == 1) for (int g = 0; g < 3; g++) {
                double[] p = GATES[g];
                double open = pop(t, 24 + g * 5, 42 + g * 5) * (1 - ease(t, 186, 198));
                double size = Math.max(0.001, 1.02 * open + s.pulse(t) * 0.03);
                gates.get(g).pose(p[0], p[1] + 4.5, p[2], rot(p[3], 0, 0), size, 2);
                veils.get(g).pose(p[0], p[1] + 4.5, p[2], rot(p[3], 0, 0), 4.3 * size, 7.9 * size, 0.12, 2);
                if (t > 44) swirl(g, 4);
            }
            if (t > 44 && s.onBeat(t, 1)) for (int g = 0; g < 3; g++) veils.get(g).look((int) (t / s.beat) % 2 == 0 ? Material.MAGENTA_STAINED_GLASS : Material.PURPLE_STAINED_GLASS);
            if (t == 1) m.hold(Material.ENDER_EYE, null);
            if (t < 48) {
                m.pose(-12, -3, t < RISE ? -8 : -100, t < RISE ? -10 : -70, -100, t < RISE ? 20 : 70, 0, 0);
                m.to(0, 0, 0, wave(t, 60) * 20);
            } else if (t < 72) hopThrough(t, 48, 24, 0, 1);
            else if (t < 94) hopThrough(t, 72, 22, 1, 2);
            else if (t < 114) hopThrough(t, 94, 20, 2, 0);
            else {
                m.softness = 0.42;
                // the copies step out, one from each gate, and dance with it
                if (t == 116 || t == 124 || t == 132) {
                    int g = (t - 116) / 8;
                    VictoryRig c = copies.make(GATES[g][0], GATES[g][2], 2.4);
                    c.softness = 0.42;
                    twins.add(c);
                    swirl(g, 110);
                    s.flash(GATES[g][0], 4, GATES[g][2], Color.fromRGB(0xB04BFF));
                }
                double w = Math.sin(t / s.beat * Math.PI);
                boolean r = (int) (t / s.beat) % 2 == 0;
                if (t < 178) m.pose(-10, 0, r ? -30 : -170, r ? -40 : -20, r ? -170 : -30, r ? 20 : 40, w * 14, -w * 14);
                else m.pose(-22, -5, -168, -34, -168, 34, 6, -6);
                m.to(0, Math.abs(w) * 0.6, 0, w * 16);
                double[][] place = {{-4.6, 3.2}, {4.6, 3.2}, {0, 6.4}};
                for (int i = 0; i < twins.size(); i++) {
                    VictoryRig c = twins.get(i);
                    if (t < 178) c.pose(-10, 0, r ? -170 : -30, r ? -20 : -40, r ? -30 : -170, r ? 40 : 20, -w * 14, w * 14);
                    else c.pose(-22, -5, -168, -34, -168, 34, 6, -6);
                    // (each counts from its own gate)
                    c.to(place[i][0] - GATES[i][0], Math.abs(w) * 0.6, place[i][1] - GATES[i][2], -w * 16);
                    c.apply(0);
                }
                if (t == 178) {
                    s.ripple(Material.CRYING_OBSIDIAN, 1, 7.5, 1.2, 0.9, 16);
                    for (int g = 0; g < 3; g++) swirl(g, 120);
                }
                if (t == 192) {
                    for (int i = 0; i < twins.size(); i++) {
                        VictoryRig c = twins.get(i);
                        s.puff(Particle.PORTAL, GATES[i][0] + c.x(), 3, GATES[i][2] + c.z(), 90, 0.6, 1.6, 0.6, 0.6);
                        c.remove();
                    }
                    twins.clear();
                }
            }
        }
    }

    /** Beaten to the ground, the light goes out... and a giant totem brings it back, with golden wings. */
    private static final class Totem extends Act {
        private Prop totem;
        private final List<Prop> arrows = new ArrayList<>(), pillar = new ArrayList<>(), wings = new ArrayList<>();

        @Override Theme theme() {
            return new Theme(Material.LIME_STAINED_GLASS, Material.YELLOW_STAINED_GLASS, Color.fromRGB(0x7CFF6A), Color.fromRGB(0xFFE14D), Material.EMERALD_BLOCK);
        }

        @Override void tick(int t) {
            if (t <= 62) {
                // arrows from every side, each one throws it back
                int k = (t - RISE) % 9;
                boolean hit = t > RISE && k < 4;
                m.pose(hit ? -26 : 12, hit ? -14 : 12, hit ? 30 : -45, -30, hit ? 30 : -60, 30, hit ? 16 : 0, hit ? -16 : 0);
                m.to(0, 0, -Math.max(0, t - RISE) / 37.0 * 1.4, wave(t, 18) * 16);
                if (t > RISE - 6 && (t - RISE + 6) % 9 == 0) {
                    int n = arrows.size();
                    double from = n % 2 == 0 ? -14 : 14, y = 3.6 + n % 3 * 0.9, z = m.z() + 1, end = (n % 2 == 0 ? -1 : 1) * 1.2;
                    Prop a = s.block(Material.STRIPPED_SPRUCE_LOG);
                    s.between(a, from, y + 2, z + 6, from * 0.8, y + 1.8, z + 5, 0.2, 0);
                    s.later(1, () -> s.between(a, end * 2.6, y + 0.4, z + 1.2, end * 0.4, y, z - 0.2, 0.2, 5));
                    s.later(6, () -> s.puff(Particle.DAMAGE_INDICATOR, 0, y, m.z() + 1, 10, 0.8, 0.8, 0.8, 0.1));
                    arrows.add(a);
                }
                if (t == 62) for (Prop p : arrows) p.gone();
            } else if (t <= 98) {
                // falls: first to its knees, then it lies there, the souls leave
                m.softness = 0.2;
                m.pose(58, 40, 10, -8, 10, 8, -88, -88);
                m.to(0, -3.1, -1.2, 0);
                if (t % 2 == 0) s.puff(Particle.SOUL, 0, 1, -1, 3, 2, 0.4, 2, 0.05);
                if (t % 5 == 0) s.puff(Particle.LARGE_SMOKE, 0, 0.6, 0, 6, 3, 0.2, 3, 0.01);
                if (t == 76) {
                    totem = s.item(Material.TOTEM_OF_UNDYING);
                    totem.pose(0, 26, -4.5, 9, 0);
                    s.later(1, () -> totem.pose(0, 8, -4.5, 9, 22));
                }
            } else if (t <= 128) {
                if (t == 99) {
                    s.flash(0, 5, 0, Color.fromRGB(0xFFE14D));
                    s.w.spawnParticle(Particle.TOTEM_OF_UNDYING, s.at(0, 6, -2), 450, 2.5, 3.5, 2.5, 0.75);
                    s.ripple(Material.EMERALD_BLOCK, 1, 7.5, 1.6, 1, 18);
                    s.later(6, () -> s.ripple(Material.GOLD_BLOCK, 1, 7.5, 1.3, 0.8, 18));
                    for (int i = 0; i < 2; i++) pillar.add(s.block(i == 0 ? Material.YELLOW_STAINED_GLASS : Material.LIME_STAINED_GLASS));
                }
                // pulled up through a pillar of light
                m.softness = 0.28;
                m.pose(-34, -8, -62, -66, -62, 66, 16, -20);
                m.to(0, ease(t, 100, 124) * 3.8, 0, 0);
            } else {
                m.softness = 0.35;
                if (t == 129) m.hold(Material.TOTEM_OF_UNDYING, null);
                double down = ease(t, 168, 180);
                boolean land = t > 176;
                m.pose(-20, -4, land ? -165 : -30, land ? -30 : -60, -174, 10, land ? 0 : 12, land ? 0 : -16);
                m.to(0, (3.8 + wave(t, 30) * 0.3) * (1 - down), down * 1.5, 0);
                if (t == 180) {
                    s.ripple(Material.GOLD_BLOCK, 1, 7, 1.1, 0.9, 14);
                    s.w.spawnParticle(Particle.TOTEM_OF_UNDYING, s.at(0, 5, 0), 300, 4, 3, 4, 0.8);
                }
            }
            if (totem != null && t > 98 && t % 2 == 0) {
                double size = 9 + s.pulse(t) * 0.8;
                totem.pose(0, 8.4 + wave(t, 44) * 0.4, -4.8, rot(wave(t, 60) * 24, 0, 0), size, size, size, 2);
            }
            if (!pillar.isEmpty() && t % 2 == 0) {
                double fade = ease(t, 99, 108) * (1 - ease(t, 134, 146));
                for (int i = 0; i < pillar.size(); i++) pillar.get(i).pose(0, 13, 0, rot(t * (i == 0 ? 4 : -5), 0, 0), 3.4 * fade + i * 0.9 * fade, 26, 3.4 * fade + i * 0.9 * fade, 2);
                if (t == 148) {
                    for (Prop p : pillar) p.gone();
                    pillar.clear();
                }
            }
            if (t == 112) for (int i = 0; i < 12; i++) wings.add(s.block(i % 6 % 2 == 0 ? Material.GOLD_BLOCK : Material.YELLOW_STAINED_GLASS));
            if (t > 112 && t % 2 == 0) for (int i = 0; i < wings.size(); i++) {
                int side = i < 6 ? -1 : 1, k = i % 6;
                double open = pop(t, 114 + k * 2, 130 + k * 2), flap = wave(t, 30) * 12 * (1 - ease(t, 172, 182));
                double a = Math.toRadians(66 - k * 19 * open + flap), len = (6 - k * 0.55) * Math.max(0.05, open), y0 = m.y() + 5.3 - k * 0.15;
                s.between(wings.get(i), side * 0.6, y0, m.z() - 0.9, side * (0.6 + Math.cos(a) * len), y0 + Math.sin(a) * len, m.z() - 1.6, 0.42, 2);
            }
            if (t > 99 && t % 2 == 0) for (int k = 0; k < 3; k++) {
                double a = t * 0.2 + k * 2.09, h = (t * 0.25 + k * 3) % 10;
                s.dust(Math.cos(a) * 3.2, h, Math.sin(a) * 3.2, k % 2 == 0 ? Color.fromRGB(0x7CFF6A) : Color.fromRGB(0xFFE14D), 2, 2, 0.06);
            }
        }
    }

    /** Meteors rain down; it slips past them, and the giant one it stops with one punch. */
    private static final class Meteor extends Act {
        private double dodgeX, dodgeZ;
        private int dodgeAt = -99;
        private Model giant;

        @Override Theme theme() {
            return new Theme(Material.ORANGE_STAINED_GLASS, Material.RED_STAINED_GLASS, Color.fromRGB(0xFF8A2A), Color.fromRGB(0xFF3A1A), Material.BLACKSTONE);
        }

        private Model rock() {
            return s.ball(Material.MAGMA_BLOCK, Material.BLACKSTONE, Material.NETHERRACK);
        }

        private void fall(double x, double z, double size) {
            Model r = rock();
            double sx = x - 13, sy = 24, sz = z - 9;
            r.pose(sx, sy, sz, new Quaternionf(), size, 0);
            int len = 14;
            for (int k = 2; k <= len; k += 2) {
                double f = k / (double) len;
                Quaternionf q = rot(k * 20, k * 26, 0);
                s.later(k - 1, () -> {
                    r.pose(sx + (x - sx) * f, sy + (size * 0.3 - sy) * f, sz + (z - sz) * f, q, size, 2);
                    double g = f - 1.0 / len;
                    s.puff(Particle.FLAME, sx + (x - sx) * g, sy * (1 - g), sz + (z - sz) * g, 9, 0.35, 0.35, 0.35, 0.03);
                    s.puff(Particle.LARGE_SMOKE, sx + (x - sx) * g, sy * (1 - g) + 0.6, sz + (z - sz) * g, 4, 0.4, 0.4, 0.4, 0.01);
                });
            }
            s.later(len + 2, () -> {
                r.gone();
                s.boom(x, 0.6, z);
                s.flash(x, 1, z, Color.fromRGB(0xFF8A2A));
                s.debris(10, x, 0.6, z, 0.55, 0.55, Material.MAGMA_BLOCK, Material.BLACKSTONE, Material.NETHERRACK);
                s.puff(Particle.LAVA, x, 0.5, z, 10, 0.5, 0.2, 0.5, 0);
                // a glowing crater stays behind
                Prop c = s.block(Material.MAGMA_BLOCK);
                c.pose(x, 0.05, z, rot(s.rnd.nextInt(90), 0, 0), 2.2, 0.12, 2.2, 0);
                s.later(40, () -> c.pose(x, -0.2, z, new Quaternionf(), 0.6, 0.1, 0.6, 20));
            });
        }

        @Override void tick(int t) {
            if (t > 20 && t < 112 && t % 15 == 7) {
                // aimed at the statue: it has a second to move
                double x = m.x(), z = m.z();
                fall(x, z, 2 + s.rnd.nextDouble() * 0.8);
                if (t % 30 == 7) fall(x > 0 ? -7 : 7, -5, 1.4);
                s.later(8, () -> {
                    dodgeAt = t + 8;
                    dodgeX = x > 0 ? x - 4.2 - s.rnd.nextDouble() : x + 4.2 + s.rnd.nextDouble();
                    dodgeZ = Math.max(-2, Math.min(3, s.rnd.nextDouble() * 5 - 2));
                });
            }
            if (t < 122) {
                int since = t - dodgeAt;
                m.softness = 0.5;
                // a cartwheel of a sidestep, a look up, a shrug
                if (since < 9) m.pose(10, 16, -118, -40, -118, 40, -34, 28);
                else if (since < 16 && t > 60) m.pose(4, 0, -48, -48, -48, 48, 0, 0);
                else m.pose(-34, -3, -20, -16, -128, 30, 4, -4);
                m.to(dodgeX, hop(since, 0, 9, 1.8), dodgeZ, since < 9 ? since * 40 : 0);
            } else if (t < 158) {
                // the big one. It doesn't run: it rolls up its sleeve
                double x = 0;
                if (t == 122) giant = rock();
                double f = ease(t, 116, 172) * 1.9;
                if (t % 2 == 0) {
                    double gy = 30 - 20 * Math.min(1, (t - 122) / 34.0) * (0.5 + 0.5 * f), gz = -12 + 12 * Math.min(1, (t - 122) / 34.0);
                    giant.pose(x, Math.max(11.2, gy), gz * 1, rot(t * 5, t * 7, 0), 7, 2);
                    s.puff(Particle.FLAME, x, Math.max(12, gy + 1.5), gz - 1, 24, 2, 2, 2, 0.05);
                    s.puff(Particle.LARGE_SMOKE, x, gy + 4, gz - 3, 8, 2, 2, 2, 0.02);
                }
                m.softness = 0.35;
                if (t < 148) m.pose(-38, -6, -70, 20, 55 + wave(t, 4) * 6, 26, -18, 22);
                else m.pose(-38, -14, 30, -26, -178, 4, 18, -30);
                m.to(0, t < 148 ? -0.6 : hop(t, 148, 18, 2.6), 0, t < 148 ? 20 : -20);
                if (t % 4 == 0) s.debris(2, s.rnd.nextDouble() * 10 - 5, 0.3, s.rnd.nextDouble() * 8 - 4, 0.25, 0.35, Material.BLACKSTONE);
            } else {
                if (t == 158) {
                    giant.gone();
                    for (int i = 0; i < 5; i++) s.boom(s.rnd.nextDouble() * 6 - 3, 10 + s.rnd.nextDouble() * 4, s.rnd.nextDouble() * 4 - 2);
                    s.flash(0, 11, 0, Color.WHITE);
                    s.flash(0, 11, 2, Color.fromRGB(0xFF8A2A));
                    s.debris(60, 0, 11, 0, 0.8, 1.2, Material.MAGMA_BLOCK, Material.BLACKSTONE, Material.NETHERRACK, Material.GOLD_BLOCK);
                    s.ripple(Material.MAGMA_BLOCK, 1, 8, 1.5, 1.1, 18);
                    s.puff(Particle.LAVA, 0, 11, 0, 70, 3, 2, 3, 0);
                }
                m.softness = 0.3;
                if (t < 172) m.pose(-34, -10, 24, -30, -178, 4, 8, -14);
                else {
                    // blows the smoke off its fist and flexes
                    boolean flex = t > 184;
                    m.pose(flex ? -10 : 6, flex ? -5 : 4, flex ? -150 : -10, flex ? -72 : -14, flex ? -150 : -110, flex ? 72 : -18, 2, -2);
                    if (!flex) s.puff(Particle.SMOKE, -0.6, 6.6, 1.8, 2, 0.1, 0.1, 0.1, 0.03);
                }
                m.to(0, 0, 0, 0);
                if (t % 2 == 0) s.puff(Particle.FLAME, 0, 0.5, 0, 5, 5, 0.2, 4, 0.02);
            }
        }
    }

    /** A jetpack that coughs first and flies then: loops with a trail, all the way to the moon, where it plants its flag. */
    private static final class Rocket extends Act {
        private Model pack, moon;
        private Prop pole, flag, count;
        private final List<Prop> stars = new ArrayList<>();

        @Override Theme theme() {
            return new Theme(Material.WHITE_STAINED_GLASS, Material.BLUE_STAINED_GLASS, Color.WHITE, Color.fromRGB(0x6AA8FF), Material.IRON_BLOCK);
        }

        private void say(String text, double size) {
            if (count != null) count.gone();
            Prop c = count = s.text(text);
            c.pose(0, 8.6, 3, 1, 0);
            s.later(1, () -> c.pose(0, 8.4, 3, size, 4));
            s.later(9, () -> c.pose(0, 9, 3, 0.01, 4));
        }

        private void exhaust(double x, double y, double z, int n) {
            for (int side = -1; side <= 1; side += 2) {
                s.puff(Particle.FLAME, x + side * 0.7, y + 2, z, n, 0.15, 0.3, 0.15, 0.04);
                s.puff(Particle.CAMPFIRE_COSY_SMOKE, x + side * 0.7, y + 1, z, Math.max(1, n / 5), 0.2, 0.2, 0.2, 0.01);
            }
        }

        @Override void tick(int t) {
            if (t == 1) {
                pack = s.model();
                for (int side = -1; side <= 1; side += 2)
                    pack.part(Material.WHITE_CONCRETE, side * 0.7, 0, 0, 0.95, 2.3, 0.95).part(Material.RED_CONCRETE, side * 0.7, 1.35, 0, 0.7, 0.45, 0.7).part(Material.RED_CONCRETE, side * 0.7, 1.7, 0, 0.35, 0.35, 0.35)
                            .part(Material.GRAY_CONCRETE, side * 0.7, -1.35, 0, 0.7, 0.45, 0.7).part(Material.RED_CONCRETE, side * 1.35, -0.8, 0, 0.35, 0.9, 0.2);
                pack.part(Material.IRON_BLOCK, 0, 0, 0.2, 0.6, 1.2, 0.5);
            }
            double yaw = -m.yaw(), back = Math.toRadians(yaw);
            pack.pose(m.x() - Math.sin(back) * 1.25, m.y() + 4.4 + (t < RISE ? -9 * Math.pow(1 - t / 25.0, 3) : 0), m.z() - Math.cos(back) * 1.25, rot(yaw, m.lean(), 0), 1, 1);
            if (t < 66) {
                if (t == 28) say("<#ffe14d><bold>3", 11);
                if (t == 38) say("<#ff9a2e><bold>2", 11);
                if (t == 48) say("<#ff2a2a><bold>1", 11);
                m.pose(10, 18, 18, -14, 18, 14, -20, 18);
                m.to(0, -0.3, 0, 0);
                if (t > 30) s.puff(Particle.CAMPFIRE_COSY_SMOKE, 0, 0.4, -1, 3, 1.4, 0.1, 1, 0.02);
                // nothing. It coughs, the statue hops and looks at its back
                if (t > 56) {
                    m.pose(4, 0, 24, -20, 24, 20, 0, 0);
                    m.joint(VictoryRig.HEAD, 6, 62, 0);
                    m.to(0, hop(t, 56, 5, 0.9), 0, 25);
                    if (t == 57) {
                        s.puff(Particle.LARGE_SMOKE, 0, 2.4, -1.4, 24, 0.7, 0.4, 0.4, 0.05);
                        say("<gray><bold>...?", 7);
                    }
                }
            } else if (t < 74) {
                // thumps it once with a fist
                m.pose(4, 6, 24, -20, t % 4 < 2 ? 50 : 10, 24, 0, 0);
                m.to(0, 0, 0, 25);
                if (t == 70) s.debris(4, 0, 4, -1.6, 0.3, 0.3, Material.IRON_BLOCK);
            } else if (t < 128) {
                if (t == 74) {
                    s.boom(0, 0.6, -1);
                    s.ripple(Material.IRON_BLOCK, 1, 7.5, 1.3, 1, 14);
                    s.debris(14, 0, 0.5, 0, 0.6, 0.5, Material.SMOOTH_STONE, Material.GRAY_CONCRETE);
                    say("<gradient:#6ae0ff:#ffffff><bold>GO!", 9);
                }
                // two loops over the stage
                double u = (t - 74) / 54.0 * Math.PI * 4, on = ease(t, 74, 86);
                double x = Math.sin(u) * 6 * on, y = 1.2 * on + (1 - Math.cos(u)) * 2.6, z = -2 * on;
                m.softness = 0.55;
                m.pose(-28, 14, -14, -10, -174, 6, 14 + wave(t, 6) * 6, 20 - wave(t, 6) * 6);
                m.to(x, y, z, heading(Math.cos(u) * 6, 2));
                exhaust(m.x(), m.y(), m.z(), 9);
                if (t % 2 == 0) s.w.spawnParticle(Particle.DUST_COLOR_TRANSITION, s.at(m.x(), m.y() + 3, m.z()), 10, 0.5, 0.8, 0.5, 0, new Particle.DustTransition(Color.fromRGB(0xFFB040), Color.fromRGB(0x6AA8FF), 2.6f));
            } else {
                // the sky fills with stars and the moon rises under its feet
                if (t == 128) {
                    moon = s.ball(Material.END_STONE, Material.END_STONE, Material.END_STONE);
                    // more facets than a small ball
                    for (double[] q : new double[][]{{22, 30, 60}, {67, 15, 25}, {10, 62, 40}, {45, 75, 10}}) moon.part(Material.END_STONE, 0, 0, 0, 0.72, 0.72, 0.72, rot(q[0], q[1], q[2]));
                    for (int i = 0; i < 26; i++) {
                        Prop p = s.block(i % 4 == 0 ? Material.LIGHT_BLUE_CONCRETE : Material.WHITE_CONCRETE);
                        double x = s.rnd.nextDouble() * 34 - 17, y = 3 + s.rnd.nextDouble() * 15, z = -9 - s.rnd.nextDouble() * 4, size = 0.16 + s.rnd.nextDouble() * 0.22;
                        s.later(1 + i / 2, () -> p.pose(x, y, z, rot(45, 45, 0), size, size, size, 5));
                        stars.add(p);
                    }
                }
                double up = ease(t, 128, 150);
                if (t % 2 == 0) moon.pose(0, -7 + 6.4 * up, -1, rot(t * 1.5, 12, 0), 8, 2);
                double top = -7 + 6.4 * up + 3.1;
                m.softness = 0.4;
                if (t < 156) {
                    m.pose(-12, 6, -100, -46, -100, 46, -14, 12);
                    m.to(0, 7 - (7 - top) * ease(t, 134, 156), -1, 360 * ease(t, 128, 152));
                    exhaust(m.x(), m.y(), m.z(), 5);
                } else {
                    if (t == 156) {
                        s.debris(14, 0, top, -1, 0.35, 0.4, Material.END_STONE, Material.SMOOTH_SANDSTONE);
                        pole = s.block(Material.IRON_BLOCK);
                        flag = s.block(Material.RED_CONCRETE);
                        s.later(6, () -> s.flash(3, top + 3, 0, Color.WHITE));
                    }
                    double plant = ease(t, 158, 166);
                    if (t % 2 == 0) {
                        s.between(pole, 2.6, top - 0.6 + 6 * (1 - plant), -0.4, 2.6, top + 6.2 + 6 * (1 - plant), -0.4, 0.2, 2);
                        flag.pose(4.3, top + 5.2 + 6 * (1 - plant), -0.4 + wave(t, 16) * 0.12, rot(wave(t, 16) * 14, 0, wave(t, 22) * 3), 3.2, 1.9, 0.12, 2);
                    }
                    // a salute in low gravity: slow, high hops
                    if (t < 176) m.pose(-8, -2, -8, -8, -120, -12, 0, 0);
                    else m.pose(-20, -4, -165, -30, -165, 30, 12, -12);
                    m.to(0, top + (t < 170 ? 0 : hop((t - 170) % 26, 0, 26, 2.2)), -1, 0);
                }
                if (t % 6 == 0 && !stars.isEmpty()) stars.get(s.rnd.nextInt(stars.size())).look(s.rnd.nextBoolean() ? Material.YELLOW_CONCRETE : Material.WHITE_CONCRETE);
            }
        }
    }

    /** One pull at a giant slot machine: three of a kind, and the stage drowns in gold. */
    private static final class Money extends Act {
        private static final Material[] REEL = {Material.DIAMOND, Material.EMERALD, Material.GOLD_INGOT, Material.NETHER_STAR, Material.REDSTONE, Material.LAPIS_LAZULI};
        private static final int[] STOP = {92, 106, 124};
        private static final double Z = -4.6;
        private Model box;
        private Prop arm, knob, sign;
        private final Prop[] reel = new Prop[3];
        private final List<Prop> lamps = new ArrayList<>(), piles = new ArrayList<>();
        private final double[][] heap = new double[14][];

        @Override Theme theme() {
            return new Theme(Material.YELLOW_STAINED_GLASS, Material.LIME_STAINED_GLASS, Color.fromRGB(0xFFD36A), Color.fromRGB(0x40E070), Material.GOLD_BLOCK);
        }

        @Override void tick(int t) {
            if (t == 1) {
                box = s.model().part(Material.RED_CONCRETE, 0, 4.4, -0.8, 11, 8.8, 1.4).part(Material.GOLD_BLOCK, 0, 8.9, -0.6, 11.6, 0.5, 1.9).part(Material.GOLD_BLOCK, 0, 0.3, -0.5, 11.6, 0.6, 2.1)
                        .part(Material.GOLD_BLOCK, -5.6, 4.6, -0.6, 0.5, 8.4, 1.8).part(Material.GOLD_BLOCK, 5.6, 4.6, -0.6, 0.5, 8.4, 1.8).part(Material.BLACK_CONCRETE, 0, 6, -0.02, 10, 3.4, 0.2);
                for (int i = 0; i < 3; i++) box.part(Material.WHITE_CONCRETE, (i - 1) * 3.3, 6, 0.1, 3, 3, 0.1);
                for (int i = 0; i < 3; i++) reel[i] = s.item(REEL[i]);
                arm = s.block(Material.IRON_BLOCK);
                knob = s.block(Material.RED_CONCRETE);
                for (int i = 0; i < 12; i++) lamps.add(s.block(Material.YELLOW_CONCRETE));
                for (int i = 0; i < 14; i++) {
                    double a = i * 2.4, r = 2.2 + i * 0.36;
                    heap[i] = new double[]{Math.cos(a) * r, Math.sin(a) * r * 0.8 + 0.6, 1 + s.rnd.nextDouble() * 1.7 - (Math.sin(a) > 0.3 ? 0.6 : 0)};
                    piles.add(s.block(i % 4 == 0 ? Material.RAW_GOLD_BLOCK : Material.GOLD_BLOCK));
                }
            }
            double up = pop(t, 14, 36), base = -10 * (1 - up);
            double pull = t < 62 ? 0 : t < 70 ? ease(t, 62, 70) : 1 - ease(t, 74, 90);
            if (t % 2 == 0 && t < 60 || t == 60) box.pose(0, base, Z, new Quaternionf(), 1, 2);
            if (t % 2 == 0) {
                double a = Math.toRadians(80 - 130 * pull), ax = 6.4, ay = base + 4;
                double hy = ay + Math.sin(a) * 3.2, hz = Z + 0.4 + Math.cos(a) * 3.2;
                s.between(arm, ax, ay, Z + 0.2, ax, hy, hz, 0.3, 2);
                knob.pose(ax, hy, hz, rot(45, 45, 0), 0.9, 0.9, 0.9, 2);
                boolean won = t > STOP[2];
                for (int i = 0; i < lamps.size(); i++) {
                    lamps.get(i).pose((i - 5.5) * 0.95, base + 8.9, Z + 0.5, new Quaternionf(), 0.42, 0.42, 0.3, 2);
                    boolean on = won ? (t / 4 + i) % 2 == 0 : (t / 3) % 12 == i;
                    lamps.get(i).look(on ? Material.WHITE_CONCRETE : Material.ORANGE_CONCRETE);
                }
                for (int i = 0; i < 3; i++) {
                    boolean spins = t > 70 && t < STOP[i];
                    double y = base + 6, size = 2.3;
                    if (spins) {
                        // another picture every other tick, sliding down
                        if (reel[i].d instanceof org.bukkit.entity.ItemDisplay d) d.setItemStack(new org.bukkit.inventory.ItemStack(REEL[(t / 2 + i * 2) % REEL.length]));
                        y += t % 4 == 0 ? 0.5 : -0.5;
                        size = 1.9;
                    } else if (t >= STOP[i]) {
                        if (reel[i].d instanceof org.bukkit.entity.ItemDisplay d && t < STOP[i] + 2) d.setItemStack(new org.bukkit.inventory.ItemStack(Material.DIAMOND));
                        size = 2.3 + (t < STOP[i] + 8 ? 0.7 * (1 - (t - STOP[i]) / 8.0) : won ? s.pulse(t) * 0.5 : 0);
                    }
                    reel[i].pose((i - 1) * 3.3, y, Z + 0.45, new Quaternionf(), size, size, size, spins ? 1 : 2);
                }
            }
            for (int i = 0; i < 3; i++) if (t == STOP[i]) {
                s.flash((i - 1) * 3.3, 6, Z + 1, Color.fromRGB(0xFFD36A));
                s.puff(Particle.WAX_ON, (i - 1) * 3.3, 6, Z + 1, 16, 1.2, 1.2, 0.2, 0.5);
            }
            if (t < 46) {
                // rubs its hands
                m.pose(-4, 6, -70 + wave(t, 8) * 8, 24, -70 - wave(t, 8) * 8, -24, 0, 0);
                m.to(0, 0, 2.5, 0);
            } else if (t < 74) {
                // to the lever and down with it
                double w = wave(t, 12) * (1 - ease(t, 56, 62));
                m.pose(-6, 4 + pull * 22, -12, -14, t < 58 ? -20 : -150 + pull * 95, 12, w * 26, -w * 26);
                m.to(5 * ease(t, 46, 58), -pull * 0.4, 2.5 - 1.6 * ease(t, 46, 58), t < 58 ? -70 : 190);
            } else if (t < STOP[2]) {
                // watches, bites its nails, jumps at every match
                double n = t >= STOP[1] ? wave(t, 4) * 5 : 0;
                m.pose(-12 + n, 4, -118, 32, -118, -32, n, -n);
                m.to(5 - 1.5 * ease(t, 74, 90), hop(t, STOP[0], 8, 1) + hop(t, STOP[1], 8, 1.4) + Math.abs(n) * 0.03, 2, 160);
            } else {
                if (t == STOP[2]) {
                    s.boom(0, 6, Z + 1);
                    s.ripple(Material.GOLD_BLOCK, 1, 7.5, 1.4, 1, 16);
                    s.jets(Particle.FLAME, 20);
                    sign = s.text("<gradient:#fff27a:#2fd35a><bold>JACKPOT");
                    sign.pose(0, 9.6, 1, 0.1, 0);
                }
                double land = ease(t, STOP[2], STOP[2] + 22);
                m.softness = 0.35;
                double w = Math.sin(t / s.beat * Math.PI);
                m.pose(-20, -4, -168 + w * 12, -30, -168 - w * 12, 30, w * 10, -w * 10);
                m.to(3.5 * (1 - land), hop(t, STOP[2], 22, 3.4) + 1.5 * land + Math.abs(w) * 0.5 * land, 0.4 + 1.6 * (1 - land), t < STOP[2] + 22 ? 160 + (t - STOP[2]) * 25.4 : 0);
                if (t == STOP[2] + 4) m.hold(Material.GOLD_INGOT, Material.EMERALD);
                if (t % 2 == 0) {
                    double g = 7 * pop(t, STOP[2] + 2, STOP[2] + 14) + s.pulse(t) * 0.8;
                    sign.pose(0, 9.4, 1.6, rot(0, 0, wave(t, 30) * 4), Math.max(0.1, g * 0.62), Math.max(0.1, g * 0.62), 1, 2);
                    // the machine pays out in a fountain, and the heaps grow
                    if (t < 188) for (int i = 0; i < 2; i++) s.fling(new Material[]{Material.GOLD_BLOCK, Material.GOLD_INGOT, Material.EMERALD, Material.DIAMOND, Material.GOLD_NUGGET}[s.rnd.nextInt(5)],
                            s.rnd.nextDouble() * 6 - 3, 2.4, Z + 1, s.rnd.nextDouble() * 0.6 - 0.3, 0.65 + s.rnd.nextDouble() * 0.5, 0.15 + s.rnd.nextDouble() * 0.45, 0.6, 34);
                    for (int i = 0; i < piles.size(); i++) {
                        double h = heap[i][2] * ease(t, STOP[2] + 4 + i, STOP[2] + 30 + i);
                        if (h > 0) piles.get(i).pose(heap[i][0], h / 2 - 0.2, heap[i][1], rot(i * 33, 0, 0), 1.7, Math.max(0.01, h), 1.7, 2);
                    }
                }
                if (t % 4 == 0) s.puff(Particle.HAPPY_VILLAGER, 0, 7, 1, 12, 4, 3, 2, 0);
            }
        }
    }
}
