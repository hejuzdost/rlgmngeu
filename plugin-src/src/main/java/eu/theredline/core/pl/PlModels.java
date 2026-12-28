package eu.theredline.core.pl;

import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;

/**
 * The 3D models of Pillars: weapons, gadgets, lucky blocks, island hearts, what stands in the arena and the icons of the
 * modifiers. Each is put together from boxes; every side of every box has its own patch in the model's texture, painted
 * for what it is made of, two pixels to a sixteenth of a block.
 * <p>
 * Model space: 16 units = one block, the middle is 8/8/8. Things held like a sword stand upright: the grip at the bottom
 * (round y = 3), the blade up, the cutting side to -x. Guns are the same with the barrel up and the grip to -x.
 */
public final class PlModels {
    private PlModels() {}

    // ================================================================ the kit

    public enum Stuff { WOOD, METAL, STONE, GEM, CLOTH, LEATHER, BONE, GLASS, GLOW, VEIL }

    public record Mat(Stuff stuff, int rgb) {}

    /** How a model is shown in the hand and in a slot. */
    public enum Hold { TOOL, FLAT, GUN, HAND, BLOCK }

    private static final class Box {
        final double[] a, b;
        final Mat mat;
        String axis;
        double angle;
        double[] origin;
        int light;
        final Map<Integer, String[]> art = new LinkedHashMap<>();
        final int[][] patch = new int[6][];

        Box(double[] a, double[] b, Mat mat) {
            this.a = a;
            this.b = b;
            this.mat = mat;
        }
    }

    public static final class Model {
        private final Hold hold;
        private final List<Box> boxes = new ArrayList<>();
        private Box last;
        BufferedImage texture;

        public BufferedImage texture() { return texture; }

        public Model(Hold hold) {
            this.hold = hold;
        }

        public Model box(double x1, double y1, double z1, double x2, double y2, double z2, Mat m) {
            last = new Box(new double[]{x1, y1, z1}, new double[]{x2, y2, z2}, m);
            boxes.add(last);
            return this;
        }

        /** A box round the upright axis: so wide (x) and deep (z), from y1 to y2. */
        public Model mid(double w, double d, double y1, double y2, Mat m) {
            return box(8 - w / 2, y1, 8 - d / 2, 8 + w / 2, y2, 8 + d / 2, m);
        }

        /** The same box on both sides (mirrored in x). */
        public Model pair(double x1, double y1, double z1, double x2, double y2, double z2, Mat m) {
            box(x1, y1, z1, x2, y2, z2, m);
            return box(16 - x2, y1, z1, 16 - x1, y2, z2, m);
        }

        /** The same box in all four corners. */
        public Model quad(double x1, double y1, double z1, double x2, double y2, double z2, Mat m) {
            pair(x1, y1, z1, x2, y2, z2, m);
            return pair(x1, y1, 16 - z2, x2, y2, 16 - z1, m);
        }

        public Model turn(String axis, double angle, double ox, double oy, double oz) {
            last.axis = axis;
            last.angle = angle;
            last.origin = new double[]{ox, oy, oz};
            return this;
        }

        public Model glow(int light) {
            last.light = light;
            return this;
        }

        /** Pixels over the given sides of the last box (0 north, 1 south, 2 east, 3 west, 4 up, 5 down), one letter to a unit. */
        public Model art(int[] sides, String... rows) {
            for (int s : sides) last.art.put(s, rows);
            return this;
        }

        /** A picture made of boxes: rows from the top, each letter {@code u} wide, between z1 and z2. Runs of one letter are one box. */
        public Model pixels(double x, double top, double u, double z1, double z2, Map<Character, Mat> mats, int light, String... rows) {
            for (int r = 0; r < rows.length; r++) for (int c = 0; c < rows[r].length(); ) {
                char k = rows[r].charAt(c);
                int e = c;
                while (e < rows[r].length() && rows[r].charAt(e) == k) e++;
                Mat m = mats.get(k);
                if (m != null) {
                    box(x + c * u, top - (r + 1) * u, z1, x + e * u, top - r * u, z2, m);
                    last.light = light;
                }
                c = e;
            }
            return this;
        }

        private double[] bounds() {
            double[] o = {99, 99, 99, -99, -99, -99};
            for (Box b : boxes) for (int corner = 0; corner < 8; corner++) {
                double[] p = {(corner & 1) == 0 ? b.a[0] : b.b[0], (corner & 2) == 0 ? b.a[1] : b.b[1], (corner & 4) == 0 ? b.a[2] : b.b[2]};
                if (b.axis != null) {
                    int u = b.axis.equals("x") ? 1 : b.axis.equals("y") ? 2 : 0, v = (u + 1) % 3;
                    double an = Math.toRadians(b.angle), pu = p[u] - b.origin[u], pv = p[v] - b.origin[v];
                    p[u] = b.origin[u] + pu * Math.cos(an) - pv * Math.sin(an);
                    p[v] = b.origin[v] + pu * Math.sin(an) + pv * Math.cos(an);
                }
                for (int i = 0; i < 3; i++) {
                    o[i] = Math.min(o[i], p[i]);
                    o[i + 3] = Math.max(o[i + 3], p[i]);
                }
            }
            return o;
        }
    }

    private static final int[] ALL = {0, 1, 2, 3, 4, 5}, AROUND = {0, 1, 2, 3}, FRONT = {0, 1};

    public static Mat wood(int rgb) { return new Mat(Stuff.WOOD, rgb); }
    public static Mat metal(int rgb) { return new Mat(Stuff.METAL, rgb); }
    public static Mat stone(int rgb) { return new Mat(Stuff.STONE, rgb); }
    public static Mat gem(int rgb) { return new Mat(Stuff.GEM, rgb); }
    public static Mat cloth(int rgb) { return new Mat(Stuff.CLOTH, rgb); }
    public static Mat glass(int rgb) { return new Mat(Stuff.GLASS, rgb); }
    public static Mat light(int rgb) { return new Mat(Stuff.GLOW, rgb); }
    /** See-through: a dome, a beam of light. */
    public static Mat veil(int rgb) { return new Mat(Stuff.VEIL, rgb); }

    private static final Mat OAK = wood(0xa87a45), DARK = wood(0x553620), IRON = metal(0xc0c6d0), STEEL = metal(0x5c6270), BLACK = metal(0x2b2e38), GOLD = metal(0xf2bd3e),
            BRASS = metal(0xc98d3a), LEATHER = new Mat(Stuff.LEATHER, 0x7a4a2a), RED = metal(0xd12a34), ROCK = stone(0x6d7078), BONE = new Mat(Stuff.BONE, 0xe8e0c8);

    private static final Map<Character, Integer> INK = Map.ofEntries(Map.entry('K', 0x17141d), Map.entry('W', 0xfdfbf2), Map.entry('G', 0xffd34d), Map.entry('g', 0xb9791a),
            Map.entry('R', 0xf04438), Map.entry('r', 0x8c1620), Map.entry('C', 0x86f4ff), Map.entry('c', 0x1d6f95), Map.entry('P', 0xd79bff), Map.entry('p', 0x5a2690), Map.entry('L', 0x9df06a), Map.entry('S', 0xc4cad4));

    // ================================================================ painting

    /** Pixels to a unit. */
    private static final int D = 2;

    private static int[] size(Box b, int side) {
        double dx = b.b[0] - b.a[0], dy = b.b[1] - b.a[1], dz = b.b[2] - b.a[2];
        double w = side < 2 ? dx : side < 4 ? dz : dx, h = side < 4 ? dy : dz;
        return new int[]{Math.max(1, (int) Math.round(w * D)), Math.max(1, (int) Math.round(h * D))};
    }

    public static void paint(Model s, long seed) {
        List<int[]> todo = new ArrayList<>();
        for (int i = 0; i < s.boxes.size(); i++) for (int f = 0; f < 6; f++) {
            int[] q = size(s.boxes.get(i), f);
            todo.add(new int[]{i, f, q[0], q[1]});
        }
        todo.sort((p, q) -> q[3] != p[3] ? q[3] - p[3] : q[2] - p[2]);
        int size = 16;
        while (!pack(s, todo, size)) size *= 2;
        BufferedImage img = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB);
        Random r = new Random(seed);
        for (Box b : s.boxes) for (int f = 0; f < 6; f++) side(img, b, f, r);
        s.texture = img;
    }

    private static boolean pack(Model s, List<int[]> todo, int size) {
        int x = 0, y = 0, row = 0;
        for (int[] t : todo) {
            if (t[2] > size) return false;
            if (x + t[2] > size) {
                x = 0;
                y += row;
                row = 0;
            }
            if (y + t[3] > size) return false;
            s.boxes.get(t[0]).patch[t[1]] = new int[]{x, y, t[2], t[3]};
            x += t[2];
            row = Math.max(row, t[3]);
        }
        return true;
    }

    private static int shade(int rgb, double f) {
        // brighter goes towards white, darker a little towards blue: looks painted rather than dimmed
        double r = (rgb >> 16) & 255, g = (rgb >> 8) & 255, b = rgb & 255;
        if (f > 1) {
            double k = Math.min(1, (f - 1) * 0.9);
            r += (255 - r) * k;
            g += (255 - g) * k;
            b += (255 - b) * k;
        } else {
            r *= f;
            g *= f;
            b *= f + (1 - f) * 0.18;
        }
        return 255 << 24 | clamp(r) << 16 | clamp(g) << 8 | clamp(b);
    }

    private static int clamp(double v) {
        return Math.max(0, Math.min(255, (int) v));
    }

    private static void side(BufferedImage img, Box b, int f, Random r) {
        int[] p = b.patch[f];
        int w = p[2], h = p[3], seam = r.nextInt(5);
        for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) {
            boolean hi = y == 0 || x == 0, lo = y == h - 1 || x == w - 1, big = w >= 4 && h >= 4;
            double k = switch (b.mat.stuff) {
                case WOOD -> {
                    int along = w >= h ? x : y, across = w >= h ? y : x;
                    double g = 0.97 + 0.08 * Math.sin(along * 0.45 + across * 2.3 + seam) + r.nextDouble() * 0.06;
                    if (big && across % 6 == 5) g *= 0.74;
                    if (big && (lo || hi)) g *= lo ? 0.8 : 1.08;
                    yield g;
                }
                case METAL -> {
                    double g = 1.06 - 0.2 * (y / (double) h) + ((x + y + seam) % 11 < 2 ? 0.1 : 0) + r.nextDouble() * 0.03;
                    if (big && hi) g += 0.2;
                    if (big && lo) g *= 0.7;
                    yield g;
                }
                case STONE -> {
                    double g = 0.92 + r.nextDouble() * 0.16;
                    if (r.nextInt(12) == 0) g *= 0.8;
                    if (big && hi) g *= 1.12;
                    if (big && lo) g *= 0.76;
                    yield g;
                }
                case GEM -> {
                    double d = (x / (double) Math.max(1, w - 1) + y / (double) Math.max(1, h - 1)) / 2, g = 1.32 - 0.7 * d;
                    if ((x * 2 + y + seam) % 9 == 0) g += 0.16;
                    if (big && x == 1 && y >= 1 && y <= h / 2) g = 1.75;
                    yield g;
                }
                case GLASS, VEIL -> (big && (hi || lo) ? 1.35 : 0.95) + ((x + y + seam) % 13 < 2 ? 0.35 : 0);
                case CLOTH -> (0.92 + ((x + y) % 2 == 0 ? 0.07 : 0)) * (lo ? 0.78 : 1);
                case LEATHER -> ((x + y) % 4 == 0 ? 0.76 : 1) * (0.94 + r.nextDouble() * 0.1);
                case BONE -> (lo ? 0.76 : hi ? 1.05 : 0.95) + r.nextDouble() * 0.05;
                case GLOW -> {
                    double cx = Math.abs(x - (w - 1) / 2.0) / Math.max(1, w), cy = Math.abs(y - (h - 1) / 2.0) / Math.max(1, h);
                    yield 1.55 - 1.1 * Math.max(cx, cy);
                }
            };
            int c = shade(b.mat.rgb, k);
            if (b.mat.stuff == Stuff.VEIL) c = c & 0xffffff | (big && (hi || lo) ? 150 : 84) << 24;
            img.setRGB(p[0] + x, p[1] + y, c);
        }
        String[] art = b.art.get(f);
        if (art == null) return;
        int ox = (w - art[0].length() * D) / 2, oy = (h - art.length * D) / 2;
        for (int y = 0; y < art.length * D; y++) for (int x = 0; x < art[0].length() * D; x++) {
            Integer ink = INK.get(art[y / D].charAt(x / D));
            int tx = ox + x, ty = oy + y;
            if (ink == null || tx < 0 || ty < 0 || tx >= w || ty >= h) continue;
            // letters are lit from above like everything else
            boolean top = y % D == 0 && (y / D == 0 || !INK.containsKey(art[y / D - 1].charAt(x / D)));
            img.setRGB(p[0] + tx, p[1] + ty, shade(ink, top ? 1.15 : 1));
        }
    }

    // ================================================================ writing

    private static String num(double d) {
        double v = Math.round(d * 1000) / 1000.0;
        return v == Math.rint(v) ? String.valueOf((long) v) : String.valueOf(v);
    }

    private static final String[] SIDES = {"north", "south", "east", "west", "up", "down"};

    static String json(String id, Model s) {
        return json("pillars", id, s);
    }

    /** {@code folder}: where under item/ the game keeps its textures. */
    public static String json(String folder, String id, Model s) {
        double k = 16.0 / s.texture.getWidth();
        StringBuilder sb = new StringBuilder("{\"textures\":{\"0\":\"rlgmng:item/").append(folder).append("/").append(id).append("\",\"particle\":\"rlgmng:item/").append(folder).append("/").append(id).append("\"},\"elements\":[");
        for (int i = 0; i < s.boxes.size(); i++) {
            Box b = s.boxes.get(i);
            if (i > 0) sb.append(',');
            sb.append("{\"from\":").append(vec(b.a)).append(",\"to\":").append(vec(b.b)).append(',');
            if (b.axis != null) sb.append("\"rotation\":{\"origin\":").append(vec(b.origin)).append(",\"axis\":\"").append(b.axis).append("\",\"angle\":").append(num(b.angle)).append("},");
            if (b.light > 0) sb.append("\"light_emission\":").append(b.light).append(",\"shade\":false,");
            sb.append("\"faces\":{");
            for (int f = 0; f < 6; f++) {
                int[] p = b.patch[f];
                if (f > 0) sb.append(',');
                sb.append('"').append(SIDES[f]).append("\":{\"uv\":").append(vec(p[0] * k, p[1] * k, (p[0] + p[2]) * k, (p[1] + p[3]) * k)).append(",\"texture\":\"#0\"}");
            }
            sb.append("}}");
        }
        return sb.append("],\"display\":").append(display(s)).append('}').toString();
    }

    private static String vec(double... v) {
        StringBuilder sb = new StringBuilder("[");
        for (int i = 0; i < v.length; i++) sb.append(i > 0 ? "," : "").append(num(v[i]));
        return sb.append(']').toString();
    }

    private static String pose(String name, double[] rot, double[] move, double scale) {
        for (int i = 0; i < 3; i++) move[i] = Math.max(-80, Math.min(80, move[i]));
        return "\"" + name + "\":{\"rotation\":" + vec(rot) + ",\"translation\":" + vec(move) + ",\"scale\":" + vec(scale, scale, scale) + "}";
    }

    /** Turned (z first, then y, then x, as the game does) and moved so the model's own middle lies in the middle. */
    private static String centred(String name, double[] c, double rx, double ry, double rz, double scale) {
        double x = (c[0] - 8) * scale, y = (c[1] - 8) * scale, z = (c[2] - 8) * scale;
        double a = Math.toRadians(rz), t = x * Math.cos(a) - y * Math.sin(a);
        y = x * Math.sin(a) + y * Math.cos(a);
        x = t;
        a = Math.toRadians(ry);
        t = x * Math.cos(a) + z * Math.sin(a);
        z = -x * Math.sin(a) + z * Math.cos(a);
        x = t;
        a = Math.toRadians(rx);
        t = y * Math.cos(a) - z * Math.sin(a);
        z = y * Math.sin(a) + z * Math.cos(a);
        return pose(name, new double[]{rx, ry, rz}, new double[]{-x, -t, -z}, scale);
    }

    private static String display(Model s) {
        double[] b = s.bounds(), c = {(b[0] + b[3]) / 2, (b[1] + b[4]) / 2, (b[2] + b[5]) / 2};
        double w = b[3] - b[0], h = b[4] - b[1], d = b[5] - b[2], most = Math.max(w, Math.max(h, d));
        List<String> l = new ArrayList<>();
        switch (s.hold) {
            case TOOL, FLAT, GUN -> {
                // standing on its corner in the slot, as the game's own swords
                l.add(centred("gui", c, 10, -20, -45, Math.min(1.05, 15.8 / ((h + w) * 0.72))));
                boolean gun = s.hold == Hold.GUN;
                // what is wide and thin (a fan, a boomerang) turns its face to the player a little
                int face = s.hold == Hold.FLAT ? 48 : 90;
                l.add(pose("thirdperson_righthand", new double[]{0, -90, gun ? 0 : 10}, new double[]{0, 2.4, 0.5}, 0.85));
                l.add(pose("thirdperson_lefthand", new double[]{0, 90, gun ? 0 : -10}, new double[]{0, 2.4, 0.5}, 0.85));
                l.add(gun ? pose("firstperson_righthand", new double[]{0, -90, 84}, new double[]{1.4, 3.4, -2.4}, 0.62) : pose("firstperson_righthand", new double[]{0, -face, -20}, new double[]{1.13, 2.2, 1.13}, 0.68));
                l.add(gun ? pose("firstperson_lefthand", new double[]{0, 90, -84}, new double[]{1.4, 3.4, -2.4}, 0.62) : pose("firstperson_lefthand", new double[]{0, face, 20}, new double[]{1.13, 2.2, 1.13}, 0.68));
                l.add(centred("ground", c, 0, 0, -45, 0.5));
            }
            case HAND -> {
                double fit = 13.5 / most;
                l.add(centred("gui", c, 25, 205, 0, Math.min(1.25, fit * 0.86)));
                l.add(pose("thirdperson_righthand", new double[]{0, 0, 0}, new double[]{0, 3, 1}, Math.min(0.55, fit * 0.55)));
                l.add(pose("thirdperson_lefthand", new double[]{0, 0, 0}, new double[]{0, 3, 1}, Math.min(0.55, fit * 0.55)));
                l.add(pose("firstperson_righthand", new double[]{0, 200, 0}, new double[]{1.2, 3.2, 0}, Math.min(0.6, fit * 0.55)));
                l.add(pose("firstperson_lefthand", new double[]{0, 160, 0}, new double[]{1.2, 3.2, 0}, Math.min(0.6, fit * 0.55)));
                l.add(centred("ground", c, 0, 0, 0, Math.min(0.5, fit * 0.5)));
            }
            case BLOCK -> {
                l.add(centred("gui", c, 30, 225, 0, 0.625 * 16 / most));
                l.add(pose("thirdperson_righthand", new double[]{75, 45, 0}, new double[]{0, 2.5, 0}, 0.375));
                l.add(pose("thirdperson_lefthand", new double[]{75, 45, 0}, new double[]{0, 2.5, 0}, 0.375));
                l.add(pose("firstperson_righthand", new double[]{0, 45, 0}, new double[]{0, 0, 0}, 0.4));
                l.add(pose("firstperson_lefthand", new double[]{0, 225, 0}, new double[]{0, 0, 0}, 0.4));
                l.add(pose("ground", new double[]{0, 0, 0}, new double[]{0, 3, 0}, 0.25));
            }
        }
        l.add(centred("fixed", c, 0, 180, 0, Math.min(1, 14 / most)));
        return "{" + String.join(",", l) + "}";
    }

    /** Everything the resource pack needs for these models: path -> json text or picture. */
    public static Map<String, Object> files() {
        return files("pillars", all());
    }

    /** The same for another game drawing with this kit (painted models). */
    public static Map<String, Object> files(String folder, Map<String, Model> models) {
        Map<String, Object> out = new LinkedHashMap<>();
        models.forEach((id, s) -> {
            out.put("assets/rlgmng/items/" + id + ".json", "{\"model\":{\"type\":\"minecraft:model\",\"model\":\"rlgmng:item/" + folder + "/" + id + "\"}}");
            out.put("assets/rlgmng/models/item/" + folder + "/" + id + ".json", json(folder, id, s));
            out.put("assets/rlgmng/textures/item/" + folder + "/" + id + ".png", s.texture);
        });
        return out;
    }

    private static Map<String, Model> all;

    static synchronized Map<String, Model> all() {
        if (all != null) return all;
        Map<String, Model> m = new LinkedHashMap<>();
        common(m);
        fancy(m);
        gadgets(m);
        lucky(m);
        hearts(m);
        arena(m);
        icons(m);
        m.forEach((id, s) -> paint(s, id.hashCode()));
        return all = m;
    }

    // ================================================================ weapons

    private static Model tool() { return new Model(Hold.TOOL); }
    private static Model gun() { return new Model(Hold.GUN); }
    private static Model hand() { return new Model(Hold.HAND); }
    private static Model block() { return new Model(Hold.BLOCK); }

    private static void common(Map<String, Model> m) {
        // a studded bat: a wrapped grip, the barrel getting thicker, a red band
        Model s = tool().mid(3, 3, -0.5, 0.8, DARK).mid(1.8, 1.8, 0.8, 6.5, LEATHER).mid(2.4, 2.4, 6.5, 10, OAK).mid(3.2, 3.2, 10, 13, OAK).mid(3.6, 3.6, 13, 14, RED).mid(4, 4, 14, 20, OAK).mid(3.2, 3.2, 20, 20.8, OAK);
        for (double y : new double[]{15, 18}) s.box(5.2, y, 7.5, 10.8, y + 1, 8.5, IRON).box(7.5, y, 5.2, 8.5, y + 1, 10.8, IRON);
        m.put("pl_bat", s);

        // a dagger of a shard of crystal, tied to its grip
        m.put("pl_dagger", tool().mid(1.8, 1.8, 0, 1.2, GOLD).mid(1.4, 1.4, 1.2, 5, LEATHER).mid(5, 1.8, 5, 6, GOLD).mid(2, 2.2, 6, 7, GOLD)
                .mid(2.8, 1.2, 7, 11, gem(0x55d8e8)).mid(2.2, 1, 11, 14, gem(0x55d8e8)).mid(1.2, 0.8, 14, 16, gem(0x9ff4ff)).glow(6)
                .box(5.9, 7.4, 7.6, 7.2, 9.4, 8.4, gem(0x2fa9c4)).turn("z", 22.5, 7, 8, 8));

        // a slingshot
        m.put("pl_sling", new Model(Hold.FLAT).mid(2, 2, 0, 7.5, wood(0x7d5230)).mid(2.4, 2.4, 1.5, 5, LEATHER).box(4, 7, 7, 12, 9, 9, wood(0x7d5230)).pair(3, 8, 7, 5, 14.5, 9, wood(0x7d5230)).pair(2.7, 13, 6.7, 5.3, 14, 9.3, RED)
                .pair(3.6, 13.2, 9.3, 4.4, 14, 14, cloth(0xd83a3a)).box(4, 13, 13.6, 12, 14.4, 14.6, cloth(0xb02828)).box(6.4, 12.4, 12.4, 9.6, 15, 14, LEATHER).box(7, 12.8, 11.2, 9, 14.6, 12.8, ROCK));

        // the frost axe: an ice blade held by iron
        m.put("pl_frost_axe", tool().mid(1.8, 1.8, -1, 19, wood(0x5a6c86)).mid(2.3, 2.3, 1, 6, cloth(0x35608f)).mid(2.4, 2.4, -1.6, -0.6, IRON).mid(3.4, 3.2, 13.5, 18.5, IRON)
                .box(2.6, 12.5, 7.2, 6.4, 19.5, 8.8, gem(0x8fd8ff)).box(0.6, 11, 7.4, 2.8, 21, 8.6, gem(0xa9e6ff)).glow(5).box(-0.8, 12.6, 7.6, 0.8, 19.4, 8.4, gem(0xdaf6ff)).glow(8)
                .box(9.6, 14.6, 7.3, 13, 17.4, 8.7, gem(0x8fd8ff)).box(12.8, 15.3, 7.6, 14.8, 16.7, 8.4, gem(0xdaf6ff)).mid(1.4, 1.4, 19, 21.4, gem(0xa9e6ff)));

        // a boomerang with a stripe
        m.put("pl_boomerang", new Model(Hold.FLAT).pixels(0, 20, 2, 7.1, 8.9, Map.of('O', wood(0xc8853c), 'D', wood(0x6b3f1c), 'R', RED, 'W', wood(0xf0e2c0)), 0,
                "..DOO.....", ".DOOOO....", "DOOWOOO...", "DOO..WOO..", ".O....ROO.", ".......RO.", ".......OD.", ".......OD.", ".......D.."));

        // a paper fan with gold ribs
        s = new Model(Hold.FLAT).mid(1.6, 1.6, 0, 6, BLACK).mid(2.4, 2, 5, 7, GOLD);
        double[] ang = {-45, -22.5, 0, 22.5, 45};
        for (int i = 0; i < 5; i++) {
            Mat leaf = cloth(i % 2 == 0 ? 0x6fd7c4 : 0xe9fff8);
            s.box(6.2, 9, 7.7 + i * 0.04, 9.8, 19, 8.2 + i * 0.04, leaf).turn("z", ang[i], 8, 6, 8);
            s.box(7.7, 6, 7.4, 8.3, 20, 8.7, GOLD).turn("z", ang[i], 8, 6, 8);
        }
        m.put("pl_fan", s);

        // the harpoon gun: barrel up (it points forward in the hand)
        m.put("pl_hook", gun().box(3, 1, 6.9, 7, 3.4, 9.1, DARK).turn("z", 22.5, 7, 2, 8).box(6, 0, 6.4, 10.5, 8, 9.6, STEEL).box(9.8, 1.5, 6.8, 11, 6.5, 9.2, GOLD).box(7, 8, 7, 9.6, 15, 9, IRON)
                .box(6.6, 9, 6.6, 10, 10, 9.4, GOLD).box(6.6, 13.4, 6.6, 10, 14.4, 9.4, GOLD).box(4.4, 4.4, 5.6, 6.4, 7.4, 10.4, cloth(0xd9c79a)).box(7.8, 15, 7.5, 8.8, 19, 8.5, STEEL)
                .box(5.2, 17, 7.5, 7.8, 18, 8.5, STEEL).box(8.8, 17, 7.5, 11.4, 18, 8.5, STEEL).box(5.2, 15.2, 7.5, 6.2, 17, 8.5, STEEL).box(10.4, 15.2, 7.5, 11.4, 17, 8.5, STEEL).box(7.6, 19, 7.3, 9, 20.4, 8.7, RED));
    }

    private static void fancy(Map<String, Model> m) {
        // the gravity hammer: two heads of dark steel round a floating purple core
        m.put("pl_hammer", tool().mid(1.8, 1.8, -2, 13, STEEL).mid(2.4, 2.4, 0, 6, LEATHER).mid(3, 3, -3, -1.6, GOLD).box(2, 13, 4.6, 5.6, 20, 11.4, BLACK).box(10.4, 13, 4.6, 14, 20, 11.4, BLACK)
                .box(1, 14, 5.4, 2, 19, 10.6, STEEL).box(14, 14, 5.4, 15, 19, 10.6, STEEL).box(5.6, 13, 5.4, 10.4, 14.2, 10.6, GOLD).box(5.6, 18.8, 5.4, 10.4, 20, 10.6, GOLD)
                .box(6.3, 14.8, 6.3, 9.7, 18.2, 9.7, gem(0xb35cff)).turn("y", 45, 8, 16.5, 8).glow(15).box(1.4, 16, 4.3, 5, 17, 11.7, light(0xb35cff)).glow(12).box(11, 16, 4.3, 14.6, 17, 11.7, light(0xb35cff)).glow(12));

        // the blunderbuss: a brass funnel on a wooden stock
        m.put("pl_blunderbuss", gun().box(2.6, -2, 6.8, 7, 1.2, 9.2, DARK).turn("z", 22.5, 7, 0, 8).box(5.6, 0, 6.3, 9.6, 8, 9.7, OAK).box(6.4, 3, 5.9, 9, 5, 10.1, BRASS).box(6.6, 6, 6.6, 10, 15, 9.4, BRASS)
                .box(6.1, 9, 6.1, 10.5, 10, 9.9, GOLD).box(5.8, 15, 5.8, 10.8, 17, 10.2, BRASS).box(5, 17, 5, 11.6, 19, 11, BRASS).box(4.2, 19, 4.2, 12.4, 20.4, 11.8, GOLD).box(6, 20.2, 6, 10.6, 20.6, 10, BLACK)
                .box(9.6, 1, 7.4, 11.4, 3.4, 8.6, IRON).box(4.4, 3.4, 7.5, 5.6, 4.4, 8.5, IRON));

        // the storm staff: a claw round a ball of lightning
        m.put("pl_storm_staff", tool().mid(1.6, 1.6, -4, 14, wood(0x3b3350)).mid(2.4, 2.4, -5, -3.6, GOLD).mid(2.2, 2.2, 1, 5, cloth(0x4b57c8)).mid(3.4, 3.4, 13, 14.6, GOLD)
                .pair(4, 14, 7.2, 5.6, 19, 8.8, GOLD).box(7.2, 14, 4, 8.8, 19, 5.6, GOLD).box(7.2, 14, 10.4, 8.8, 19, 12, GOLD).pair(4.8, 19, 7.4, 6, 21, 8.6, GOLD).box(7.4, 19, 4.8, 8.6, 21, 6, GOLD).box(7.4, 19, 10, 8.6, 21, 11.2, GOLD)
                .box(6, 15.4, 6, 10, 19.4, 10, light(0xffe75a)).turn("y", 45, 8, 17, 8).glow(15).box(7, 14.8, 7, 9, 20, 9, light(0xfff9c8)).glow(15));

        // the soul scythe: the blade to -x, a skull where it is held
        m.put("pl_scythe", tool().mid(1.6, 1.6, -5, 20, wood(0x2c2536)).mid(2.2, 2.2, 0, 5, cloth(0x3f7f86)).box(6.4, 18, 6.6, 9.8, 21.4, 9.4, BONE).art(FRONT, "...", ".K.", "...").box(6.8, 17, 7, 9.4, 18, 9, BONE)
                .box(1.4, 19.4, 7.5, 6.6, 21.8, 8.5, metal(0x9fb4c2)).box(-2.4, 18, 7.5, 1.6, 20.8, 8.5, metal(0x9fb4c2)).box(-4.6, 15.6, 7.6, -2.2, 19, 8.4, metal(0x9fb4c2)).box(-5.4, 13, 7.7, -4.2, 16, 8.3, metal(0xc6d6e0))
                .box(1.4, 18.6, 7.7, 6.4, 19.4, 8.3, light(0x4df0e0)).glow(14).box(-2.4, 17.3, 7.7, 1.6, 18, 8.3, light(0x4df0e0)).glow(14).box(9.8, 19, 7.5, 12.6, 20.6, 8.5, metal(0x9fb4c2)).mid(2, 2, -6, -5, BONE));

        // the heartblade: a broad red sword with a beating heart in its guard
        m.put("pl_heartblade", tool().mid(2.4, 2.4, -1.4, 0, GOLD).mid(1.6, 1.6, 0, 5, cloth(0x6a1420)).box(3, 5, 7, 13, 6.6, 9, GOLD).pair(2, 6, 7.1, 3.6, 8.4, 8.9, GOLD)
                .pixels(5.2, 10.4, 0.8, 6.4, 9.6, Map.of('R', light(0xff2f4c)), 14, ".RR.RR.", "RRRRRRR", "RRRRRRR", ".RRRRR.", "..RRR..", "...R...")
                .mid(4, 1.2, 9.8, 18, metal(0xe8b6bd)).mid(1.2, 1.5, 9.8, 19, light(0xff3b57)).glow(12).mid(3, 1.1, 18, 20, metal(0xe8b6bd)).mid(1.6, 1, 20, 21.8, metal(0xffdfe3)));

        // the swapper: two rings, one blue and one orange, on a gun
        m.put("pl_swapper", gun().box(3, 0, 6.9, 7, 2.6, 9.1, BLACK).turn("z", 22.5, 7, 1.4, 8).box(6, 0, 6, 10.6, 7.6, 10, metal(0xdfe4ee)).box(7, 7.6, 7, 9.6, 14, 9, STEEL)
                .box(5, 9, 5, 11.6, 10.4, 11, light(0x3aa8ff)).glow(14).box(5, 12.4, 5, 11.6, 13.8, 11, light(0xff9a2e)).glow(14).box(7.4, 14, 7.4, 9.2, 16.6, 8.6, light(0xd7f0ff)).glow(15)
                .box(10.6, 1.6, 7, 11.4, 6, 9, light(0x3aa8ff)).glow(10).box(6.6, 2, 5.6, 9.6, 6, 10.4, STEEL));
    }

    // ================================================================ gadgets

    private static void gadgets(Map<String, Model> m) {
        // the bridge launcher: a rolled up bridge of planks
        Model s = hand().box(3, 4, 4, 13, 12, 12, DARK).box(2, 5, 5, 3, 11, 11, GOLD).box(13, 5, 5, 14, 11, 11, GOLD);
        for (int i = 0; i < 4; i++) s.box(3.4 + i * 2.4, 3.2, 3.2, 5.2 + i * 2.4, 12.8, 12.8, OAK);
        m.put("pl_bridge", s.box(3.4, 2.6, 10, 12.6, 3.6, 17, OAK).box(4, 3.4, 10, 5, 4, 17, cloth(0xd9c79a)).box(11, 3.4, 10, 12, 4, 17, cloth(0xd9c79a)));

        // the rescue platform: a glass tile in a frame, an arrow up
        m.put("pl_platform", hand().box(1, 5, 1, 15, 7, 15, IRON).box(2.5, 5.6, 2.5, 13.5, 7.6, 13.5, glass(0x76dcff)).art(new int[]{4}, "...........", ".....W.....", "....WWW....", "...WWWWW...", "..WWWWWWW..", "....WWW....", "....WWW....", "....WWW....", "...........")
                .glow(8).quad(0.6, 4.4, 0.6, 3, 8.2, 3, GOLD).box(6.5, 3, 6.5, 9.5, 5, 9.5, STEEL));

        // the jetpack: two tanks with flames
        m.put("pl_jetpack", hand().pair(1.6, 4, 5.4, 6.8, 13, 10.6, RED).pair(2.4, 13, 6.2, 6, 14.6, 9.8, IRON).pair(3.4, 14.6, 7.2, 5, 15.8, 8.8, GOLD).pair(2.2, 2.6, 6, 6.2, 4, 10, STEEL)
                .pair(2.8, 0, 6.6, 5.6, 2.6, 9.4, light(0xffa22e)).glow(15).pair(3.5, -2, 7.3, 4.9, 0.4, 8.7, light(0xfff0a0)).glow(15).box(6.8, 6, 6.6, 9.2, 11.6, 9.4, STEEL).box(7.2, 8, 9.2, 8.8, 9.8, 10.2, gem(0x55e0ff)).glow(10)
                .pair(2.2, 8, 10.4, 6.2, 9, 11, metal(0xffffff)));

        // the sticky bomb: a green blob with a fuse
        m.put("pl_sticky", hand().box(3, 2, 3, 13, 12, 13, metal(0x3f9f3a)).box(2, 4, 4, 14, 10, 12, metal(0x4fbd45)).box(4, 4, 2, 12, 10, 14, metal(0x4fbd45)).box(4, 0.6, 5, 7, 2, 8, metal(0x7ce36a)).box(9, 0, 8, 11, 2, 10, metal(0x7ce36a))
                .box(5.4, 12, 5.4, 10.6, 13.4, 10.6, STEEL).box(7.4, 13.4, 7.4, 8.6, 16, 8.6, cloth(0xd9c79a)).turn("z", 22.5, 8, 13.4, 8).box(5.8, 15.4, 7, 7.8, 17.4, 9, light(0xffb02e)).glow(15)
                .box(5, 5.6, 1.8, 11, 9, 2.2, BLACK).art(new int[]{0}, ".R..R.", "......", "RRRRRR"));

        // the freezing ball: a snow globe
        m.put("pl_freeze", hand().box(4, 1, 4, 12, 3, 12, wood(0x5a6c86)).box(3.6, 3, 3.6, 12.4, 12, 12.4, glass(0xa9e6ff)).box(4.6, 12, 4.6, 11.4, 13.4, 11.4, glass(0xdaf6ff)).box(2.8, 4.6, 4.8, 13.2, 10.6, 11.2, glass(0xa9e6ff)).box(4.8, 4.6, 2.8, 11.2, 10.6, 13.2, glass(0xa9e6ff))
                .box(7.4, 13.4, 7.4, 8.6, 15.8, 8.6, gem(0xffffff)).box(5.6, 5, 2.5, 10.4, 9.8, 2.9, gem(0x6fc4ff)).art(new int[]{0}, "W.W.W", ".WWW.", "WWWWW", ".WWW.", "W.W.W"));

        // the black hole: a dark ball inside two tilted rings
        m.put("pl_blackhole", hand().box(5, 5, 5, 11, 11, 11, stone(0x120a1e)).box(4.2, 6, 6, 11.8, 10, 10, stone(0x1c0f30)).box(6, 6, 4.2, 10, 10, 11.8, stone(0x1c0f30)).box(6, 4.2, 6, 10, 11.8, 10, stone(0x1c0f30))
                .box(1, 7.4, 1, 15, 8.6, 2.4, light(0xb35cff)).turn("x", 22.5, 8, 8, 8).glow(15).box(1, 7.4, 13.6, 15, 8.6, 15, light(0xb35cff)).turn("x", 22.5, 8, 8, 8).glow(15)
                .box(1, 7.4, 2.4, 2.4, 8.6, 13.6, light(0xff5cc8)).turn("x", 22.5, 8, 8, 8).glow(15).box(13.6, 7.4, 2.4, 15, 8.6, 13.6, light(0xff5cc8)).turn("x", 22.5, 8, 8, 8).glow(15));

        // a feather
        m.put("pl_feather", tool().mid(0.8, 0.8, 0, 20, BONE).box(5, 6, 7.7, 7.6, 16, 8.3, cloth(0xf6fbff)).box(8.4, 7, 7.7, 11, 17, 8.3, cloth(0xdff1ff)).box(5.8, 16, 7.7, 7.6, 18.6, 8.3, cloth(0xf6fbff)).box(8.4, 17, 7.7, 10.2, 19.4, 8.3, cloth(0xdff1ff))
                .box(6.4, 4, 7.7, 7.6, 6, 8.3, cloth(0x9fd4ff)).box(8.4, 5, 7.7, 9.6, 7, 8.3, cloth(0x9fd4ff)).mid(1.4, 1.4, 2.4, 3.6, GOLD));

        // the smoke bomb
        m.put("pl_cloak", hand().box(4, 2, 4, 12, 12, 12, metal(0x4a5066)).box(3.4, 4, 5, 12.6, 10, 11, metal(0x5b6280)).box(5, 4, 3.4, 11, 10, 12.6, metal(0x5b6280)).box(3.2, 6.4, 3.2, 12.8, 7.6, 12.8, light(0x8ea0ff)).glow(9).box(6, 12, 6, 10, 13.6, 10, IRON)
                .box(9.6, 11.4, 7.3, 11, 14.8, 8.7, GOLD).box(3, 13.4, 6, 6, 16, 9, cloth(0xc9cfe0)).box(5, 15, 8, 9.4, 18, 11, cloth(0xdde2ee)));

        // the heart elixir: a flask with a red drink and a cork
        m.put("pl_heal", hand().box(4, 1, 4, 12, 8, 12, light(0xff3b57)).glow(9).box(3.4, 0.4, 3.4, 12.6, 1.4, 12.6, glass(0xffc9d2)).quad(3.4, 1.4, 3.4, 4.4, 9, 4.4, glass(0xffc9d2)).box(3.4, 8.6, 3.4, 12.6, 9.6, 12.6, glass(0xffc9d2)).box(6, 9.6, 6, 10, 13, 10, glass(0xffdfe5)).box(5.4, 12.4, 5.4, 10.6, 13.6, 10.6, GOLD).box(6.6, 13.6, 6.6, 9.4, 16, 9.4, OAK)
                .box(5, 2.4, 3.7, 11, 7.6, 4.1, light(0xff3b57)).art(new int[]{0}, ".W.W.", "WWWWW", ".WWW.", "..W.."));

        // the turret, held and standing: three legs, a head with a barrel to the south
        m.put("pl_turret", hand().box(7, 0, 7, 9, 7, 9, STEEL).pair(2.4, 0, 6.8, 7, 1.6, 9.2, STEEL).box(6.8, 0, 2.4, 9.2, 1.6, 7, STEEL).box(6.8, 0, 9, 9.2, 1.6, 13.6, STEEL).box(3.6, 7, 3.6, 12.4, 13, 12, metal(0xdfe4ee)).box(4.6, 13, 4.6, 11.4, 14.4, 11, RED).pair(2.4, 8, 5.4, 3.6, 12, 10.6, RED)
                .box(6.4, 8.4, 12, 9.6, 11.6, 17, BLACK).box(5.8, 7.8, 16, 10.2, 12.2, 18, GOLD).box(4.6, 11.2, 11.8, 6.2, 12.6, 12.4, light(0x7dffb0)).glow(15).box(9.8, 11.2, 11.8, 11.4, 12.6, 12.4, light(0x7dffb0)).glow(15));

        // the launching mine: a flat plate with a spring
        m.put("pl_mine", hand().box(2.6, 0, 2.6, 13.4, 1.4, 13.4, BLACK).quad(1.8, 0, 1.8, 4.6, 1.8, 4.6, GOLD).box(5, 1.4, 5, 11, 2.2, 11, IRON).box(6, 2.2, 6, 10, 3, 10, RED).box(4, 3, 4, 12, 4, 12, light(0xff5340)).glow(12).art(new int[]{4}, "...WW...", "..WWWW..", ".WW..WW.", "...WW...", "..WWWW..", ".WW..WW."));
    }

    // ================================================================ lucky blocks

    private static final String[] QUESTION = {"............", "....@@@@....", "...@@##@@...", "...@#..#@...", ".......@@...", "......@@#...", ".....@@#....", ".....@@.....", ".....##.....", ".....@@.....", ".....@@.....", "............"};

    private static void lucky(Map<String, Model> m) {
        m.put("pl_lucky", luckyBlock(metal(0xffc62e), metal(0xc9821a), 'W', 'g', 0xfff2a0));
        m.put("pl_lucky_super", luckyBlock(gem(0x35a8ff), IRON, 'W', 'c', 0x9ff0ff));
        m.put("pl_lucky_legend", luckyBlock(gem(0xe02a4a), GOLD, 'G', 'r', 0xffe27a));
        // the cursed one: cracked stone, an eye instead of the question mark, thorns
        Model s = block().box(1, 1, 1, 15, 15, 15, stone(0x2d1f42)).art(AROUND, "....PPPP....", "..PP....PP..", ".P..KKKK..P.", "P..KKRRKK..P", "P.KKRRRRKK.P", "P.KKRRRRKK.P", "P..KKRRKK..P", ".P..KKKK..P.", "..PP....PP..", "....PPPP....");
        frame(s, stone(0x15101f));
        s.quad(0.4, 15, 0.4, 2.4, 18, 2.4, BONE).box(5, 15, 5, 11, 15.6, 11, light(0xb35cff)).glow(14);
        m.put("pl_lucky_cursed", s);
    }

    private static void frame(Model s, Mat edge) {
        s.quad(0, 0, 0, 2, 16, 2, edge).box(2, 14, 0, 14, 16, 2, edge).box(2, 14, 14, 14, 16, 16, edge).box(2, 0, 0, 14, 2, 2, edge).box(2, 0, 14, 14, 2, 16, edge)
                .pair(0, 14, 2, 2, 16, 14, edge).pair(0, 0, 2, 2, 2, 14, edge);
    }

    private static Model luckyBlock(Mat body, Mat edge, char ink, char dark, int rivet) {
        String[] q = new String[QUESTION.length];
        for (int i = 0; i < q.length; i++) q[i] = QUESTION[i].replace('@', ink).replace('#', dark);
        Model s = block().box(1, 1, 1, 15, 15, 15, body).art(ALL, q);
        frame(s, edge);
        s.quad(-0.3, -0.3, -0.3, 1.7, 1.7, 1.7, light(rivet)).glow(9);
        return s.quad(-0.3, 14.3, -0.3, 1.7, 16.3, 1.7, light(rivet)).glow(9);
    }

    // ================================================================ hearts

    private static final String[] HEART = {".XX.XX.", "XWXXXXX", "XXXXXXX", "XXXXXXX", ".XXXXX.", "..XXX..", "...X..."};

    private static Model heart(Mat body, Mat shine, int glow) {
        // two layers: the full heart, and a smaller one bulging out in front and behind
        return hand().pixels(1, 15, 2, 5.5, 10.5, Map.of('X', body, 'W', shine), glow, HEART).pixels(3, 13, 2, 4, 12, Map.of('X', body, 'W', shine), glow, "WX.XX", "XXXXX", "XXXXX", ".XXX.", "..X..");
    }

    private static void hearts(Map<String, Model> m) {
        m.put("pl_heart_ruby", heart(gem(0xe8263f), gem(0xffb3bd), 8));
        m.put("pl_heart_emerald", heart(gem(0x25c45a), gem(0xbdffd0), 8));
        m.put("pl_heart_frost", heart(gem(0x6cc8ff), gem(0xf0fcff), 9).box(7.2, 14, 7.2, 8.8, 19, 8.8, gem(0xd6f4ff)).pair(3.4, 14.4, 7.2, 4.8, 18, 8.8, gem(0xd6f4ff)).pair(0, 8, 7.2, 1.2, 12, 8.8, gem(0xd6f4ff)));
        Model s = heart(light(0xffc02e), light(0xfff4c0), 15);
        for (int i = 0; i < 4; i++) s.box(7.3, 17, 7.4, 8.7, 20, 8.6, light(0xff8a1e)).turn("z", new double[]{-45, -22.5, 22.5, 45}[i], 8, 8, 8).glow(15);
        m.put("pl_heart_sun", s.box(7.3, 17, 7.4, 8.7, 20.4, 8.6, light(0xff8a1e)).glow(15));
        m.put("pl_heart_void", heart(stone(0x20122f), light(0xb35cff), 6).box(-1, 7.4, 7.4, 17, 8.6, 8.6, light(0xb35cff)).turn("z", 22.5, 8, 8, 8).glow(15));
        m.put("pl_heart_skull", heart(BONE, new Mat(Stuff.BONE, 0xfffbea), 0).pair(3.6, 8.4, 3.4, 6.6, 11.4, 4.2, light(0xff4030)).glow(15).box(7.3, 6.4, 3.4, 8.7, 8, 4.2, stone(0x17141d)).pair(5.4, 3.4, 3.7, 6.4, 5.4, 4.2, stone(0x17141d)).box(7.5, 3.4, 3.7, 8.5, 5.4, 4.2, stone(0x17141d)));
        m.put("pl_heart_redline", heart(metal(0xc8102e), metal(0xffffff), 6).box(0.6, 8.6, 3.6, 15.4, 9.8, 12.4, metal(0xffffff)).box(3, 15, 5, 13, 17, 11, GOLD).pair(3, 17, 5, 5, 19.4, 7, GOLD).pair(3, 17, 9, 5, 19.4, 11, GOLD).box(7, 17, 5, 9, 20, 7, GOLD).box(7.2, 15.4, 4.4, 8.8, 16.8, 5, gem(0x55e0ff)).glow(12));
        int[] rainbow = {0xff3b3b, 0xff8a2a, 0xffd83b, 0x4fd65a, 0x3ab0ff, 0x6a5cff, 0xc95cff};
        s = hand();
        for (int r = 0; r < 7; r++) s.pixels(1, 15 - r * 2, 2, 5, 11, Map.of('X', light(rainbow[r]), 'W', light(0xffffff)), 13, HEART[r]);
        m.put("pl_heart_rainbow", s);
        // broken: two grey halves leaning apart
        Mat dead = stone(0x5b5560), in = light(0x8c1620);
        s = hand().pixels(-0.4, 14.4, 2, 5.5, 10.5, Map.of('X', dead, 'r', in), 0, ".XX", "XXX", "XXr", "XXX", ".Xr", "..X").pixels(9.6, 13.2, 2, 5.5, 10.5, Map.of('X', dead, 'r', in), 0, "XX.", "XXX", "rXX", "XXX", "rX.", "X..");
        m.put("pl_heart_broken", s);
    }

    // ================================================================ what stands in the arena

    private static void arena(Map<String, Model> m) {
        m.put("pl_pedestal", block().box(1, 0, 1, 15, 2, 15, stone(0x5a5d68)).box(2.5, 2, 2.5, 13.5, 3.6, 13.5, stone(0x757986)).box(5, 3.6, 5, 11, 7, 11, stone(0x5a5d68)).box(3.4, 7, 3.4, 12.6, 8.6, 12.6, stone(0x757986)).quad(1.4, 2, 1.4, 3.4, 5, 3.4, GOLD).box(5.4, 4.4, 4.8, 10.6, 6.2, 11.2, light(0xff4a60)).glow(10));
        // a spark: a small four-pointed star
        m.put("pl_spark", hand().box(6.6, 1.5, 6.6, 9.4, 14.5, 9.4, light(0xffe45a)).turn("y", 45, 8, 8, 8).glow(15).box(1.5, 6.6, 6.6, 14.5, 9.4, 9.4, light(0xffe45a)).glow(15).box(6.6, 6.6, 1.5, 9.4, 9.4, 14.5, light(0xffe45a)).glow(15).box(5, 5, 5, 11, 11, 11, light(0xfffbe0)).turn("y", 45, 8, 8, 8).glow(15));
        // the well of sparks in the middle: a tall crystal in golden claws
        m.put("pl_nexus", block().box(5, 6, 5, 11, 20, 11, gem(0xffd23e)).turn("y", 45, 8, 8, 8).glow(13).box(6, 20, 6, 10, 25, 10, gem(0xffe98a)).turn("y", 45, 8, 8, 8).glow(15).box(6.5, 1, 6.5, 9.5, 6, 9.5, gem(0xffb52a)).turn("y", 45, 8, 8, 8).glow(13)
                .pair(0, 8, 7, 1.6, 16, 9, GOLD).box(7, 8, 0, 9, 16, 1.6, GOLD).box(7, 8, 14.4, 9, 16, 16, GOLD));
        // a crate hanging on a parachute, for the supply drop
        Model s = block().box(3, -8, 3, 13, 1, 13, OAK).quad(2.5, -8.5, 2.5, 4.5, 1.5, 4.5, IRON).box(2.6, -4.4, 2.6, 13.4, -2.8, 13.4, RED).quad(3.6, 1, 3.6, 4.2, 15, 4.2, cloth(0xd9c79a));
        for (int i = 0; i < 4; i++) s.box(-4 + i * 6, 15, -4, 2 + i * 6, 18, 20, cloth(i % 2 == 0 ? 0xe23b3b : 0xffffff));
        for (int i = 0; i < 4; i++) s.box(-1 + i * 4.5, 18, -1, 3.5 + i * 4.5, 21, 17, cloth(i % 2 == 0 ? 0xe23b3b : 0xffffff));
        m.put("pl_crate", s);
        // what the boomerang and thrown things look like in the air are the items themselves; the hook's head
        m.put("pl_hook_head", hand().box(7.2, 2, 7.2, 8.8, 12, 8.8, STEEL).pair(4, 8, 7.2, 7.2, 9.4, 8.8, STEEL).pair(4, 5.6, 7.2, 5.4, 8, 8.8, STEEL).box(6.8, 12, 6.8, 9.2, 14, 9.2, RED));
    }

    // ================================================================ icons (modifiers, the menu)

    private static void icons(Map<String, Model> m) {
        m.put("pl_mod_none", hand().box(1, 1, 5, 15, 4, 11, stone(0x8d8f93)).box(3, 4, 6, 13, 12, 10, stone(0xa9abb0)).box(1, 12, 5, 15, 15, 11, stone(0x8d8f93)));
        // the moon with craters
        m.put("pl_mod_moon_gravity", hand().box(3, 2, 4, 13, 14, 12, stone(0xe6e4d4)).box(2, 4, 4, 14, 12, 12, stone(0xe6e4d4)).box(4, 1, 4, 12, 15, 12, stone(0xe6e4d4)).box(4.6, 8.6, 3.6, 8, 12, 4.2, stone(0xb4b2a6)).box(9, 4, 3.6, 11.4, 6.4, 4.2, stone(0xb4b2a6)).box(5.4, 4, 3.6, 7, 5.6, 4.2, stone(0xb4b2a6)).box(9.6, 9.6, 3.6, 11, 11, 4.2, stone(0xb4b2a6)));
        // a boot on a spring
        m.put("pl_mod_double_jump", hand().box(3, 9, 5, 8, 16, 11, metal(0x3aa8ff)).box(3, 6.4, 5, 13, 10, 11, metal(0x3aa8ff)).box(2.6, 5.4, 4.6, 13.4, 6.6, 11.4, metal(0xffffff)).box(4, 3.6, 6, 12, 4.6, 10, IRON).box(4, 1.8, 6, 12, 2.8, 10, IRON).box(4, 0, 6, 12, 1, 10, IRON).box(4, 1, 6, 5, 5.4, 10, STEEL).box(11, 1, 6, 12, 5.4, 10, STEEL).box(2.6, 14.6, 4.6, 8.4, 16, 11.4, metal(0xffffff)));
        // a stopwatch
        m.put("pl_mod_turbo", hand().box(2, 1, 5, 14, 13, 11, GOLD).box(1, 3, 5.4, 15, 11, 10.6, GOLD).box(3, 2, 4.6, 13, 12, 5.2, metal(0xffffff)).art(new int[]{0}, "....KK....", "....R.....", "....R.....", "K...R....K", "K...RRR..K", "..........", "..........", "....KK....").box(6.6, 13, 6.6, 9.4, 15, 9.4, IRON).box(5.6, 15, 6, 10.4, 16.4, 10, RED));
        // crossed swords
        m.put("pl_mod_arsenal", hand().box(7.1, 5, 7, 8.9, 18, 8, IRON).turn("z", 45, 8, 8, 8).box(7.4, -2, 7, 8.6, 3, 8, LEATHER).turn("z", 45, 8, 8, 8).box(5.4, 3, 6.6, 10.6, 4.6, 8.4, GOLD).turn("z", 45, 8, 8, 8)
                .box(7.1, 5, 8.2, 8.9, 18, 9.2, IRON).turn("z", -45, 8, 8, 8).box(7.4, -2, 8.2, 8.6, 3, 9.2, LEATHER).turn("z", -45, 8, 8, 8).box(5.4, 3, 7.8, 10.6, 4.6, 9.6, GOLD).turn("z", -45, 8, 8, 8));
        // a crown on a target
        m.put("pl_mod_bounty", hand().box(1, 0, 6, 15, 10, 9, RED).box(3, 1.4, 5.6, 13, 8.6, 6.2, metal(0xffffff)).box(5, 2.8, 5.2, 11, 7.2, 5.8, RED).box(7, 4.2, 4.8, 9, 5.8, 5.4, metal(0xffffff)).box(3, 10, 5, 13, 12.4, 11, GOLD).pair(3, 12.4, 5, 5, 15, 11, GOLD).box(7, 12.4, 5, 9, 16, 11, GOLD).box(7, 10.6, 4.6, 9, 12, 5, gem(0xff3b57)).glow(12));
        // a cannon of glass
        m.put("pl_mod_glass_cannon", hand().box(4, 6, 1, 12, 13, 15, glass(0x9fe8ff)).box(3, 5, -1, 13, 14, 1.4, glass(0xdff8ff)).box(5, 7, 15, 11, 12, 16.6, glass(0x9fe8ff)).pair(1.4, 0, 6, 4, 8, 14, BLACK).pair(0.8, 2.4, 8.4, 1.6, 5.6, 11.6, GOLD).box(5.4, 7.4, -1.4, 10.6, 11.6, -0.8, BLACK));
        // fangs and a drop
        m.put("pl_mod_vampire", hand().box(1, 9, 5, 15, 13, 11, metal(0x8c1620)).box(2, 8, 5.6, 14, 9.6, 10.4, BONE).pair(3, 3, 6.4, 5.6, 9, 9.6, BONE).pair(3.6, 1, 7, 5, 3, 9, BONE).box(10.8, -2, 6.8, 12.8, 0.4, 9.2, light(0xff2036)).glow(10));
        // a whirlwind
        m.put("pl_mod_wind_storm", hand().box(0, 13, 4, 16, 15.4, 12, cloth(0xe9f6ff)).box(2, 10, 4.6, 15, 12.4, 11.4, cloth(0xbfe4ff)).box(3, 7, 5.4, 12, 9.4, 10.6, cloth(0xe9f6ff)).box(5, 4, 6, 12, 6.4, 10, cloth(0xbfe4ff)).box(6, 1.6, 6.8, 9.6, 3.6, 9.2, cloth(0xe9f6ff)).box(7, 0, 7.4, 8.4, 1.4, 8.6, cloth(0xbfe4ff)));
        // a block falling to pieces
        m.put("pl_mod_fading", hand().box(1, 1, 1, 10, 10, 10, cloth(0xff9a3a)).box(10, 1, 1, 13, 7, 8, cloth(0xff9a3a)).box(1, 10, 1, 7, 12.6, 6, cloth(0xff9a3a)).box(12, 9, 5, 14.4, 11.4, 7.4, cloth(0xffb566)).box(8, 12.6, 9, 10, 14.6, 11, cloth(0xffb566)).box(13.4, 13, 11, 15, 14.6, 12.6, cloth(0xffd19c)).box(4, 14.4, 12, 5.4, 15.8, 13.4, cloth(0xffd19c)));
        // two arrows going round
        m.put("pl_mod_carousel", hand().box(2, 11, 6, 11, 13.4, 10, light(0x3aa8ff)).glow(10).box(9.6, 9, 6, 12, 15.4, 10, light(0x3aa8ff)).glow(10).box(12, 10.8, 6, 14, 13.6, 10, light(0x3aa8ff)).glow(10).box(5, 2.6, 6, 14, 5, 10, light(0xff9a2e)).glow(10).box(4, 0.6, 6, 6.4, 7, 10, light(0xff9a2e)).glow(10).box(2, 2.4, 6, 4, 5.2, 10, light(0xff9a2e)).glow(10));
        // a cup, for the way through the levels
        m.put("pl_trophy", hand().box(4, 0, 4, 12, 2, 12, DARK).box(5.4, 2, 5.4, 10.6, 3.4, 10.6, GOLD).box(7, 3.4, 7, 9, 6.4, 9, GOLD).box(4.6, 6.4, 4.6, 11.4, 8, 11.4, GOLD).box(3.4, 8, 3.4, 12.6, 14.6, 12.6, GOLD).box(2.8, 14.2, 2.8, 13.2, 15.6, 13.2, GOLD).pair(0.8, 9, 7, 2, 13.6, 9, GOLD).pair(2, 12.6, 7, 3.4, 13.8, 9, GOLD).pair(2, 9, 7, 3.4, 10.2, 9, GOLD)
                .pixels(5.55, 13.4, 0.7, 3, 13, Map.of('X', light(0xff3b57)), 12, ".XX.XX.", "XXXXXXX", "XXXXXXX", ".XXXXX.", "..XXX..", "...X..."));
        // a scroll of tasks
        m.put("pl_missions", hand().box(3, 2, 6.6, 13, 14, 8.4, cloth(0xf1e3ba)).art(FRONT, "..........", ".LL.KKKKK.", "..........", ".LL.KKKK..", "..........", ".RR.KKKKK.", "..........", "..........").box(2, 13.4, 5.6, 14, 15.6, 9.4, DARK).box(2, 0.6, 5.6, 14, 2.8, 9.4, DARK).pair(1, 13.8, 6, 2, 15.2, 9, GOLD).pair(1, 1, 6, 2, 2.4, 9, GOLD));
    }

    static String heartId(String skin) {
        return "pl_heart_" + skin.toLowerCase(Locale.ROOT);
    }
}
