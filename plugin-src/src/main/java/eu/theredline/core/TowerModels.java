package eu.theredline.core;

import java.awt.Color;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

/**
 * The 3D models of Roguelike Tower: the chests with their lids, what the puzzles are made of (crystals, rune stones,
 * mirrors), the things standing about in every phase and the signs of the spawn.
 * <p>
 * Each one is put together from boxes, and every side of every box gets a patch of its own in the model's texture,
 * painted for what it is made of (planks, metal with rivets, stone, gems...) with lit and worn edges - one pixel to a
 * sixteenth of a block, as in the game. Model space: 16 units = one block, the base on y = 0, the middle x/z = 8, the
 * front to the south (+z). Shown by item displays ({@link TowerProps}).
 */
final class TowerModels {
    private TowerModels() {}

    // ================================================================ the kit

    enum Stuff { WOOD, METAL, STONE, GEM, CLOTH, PAPER, BONE, COINS, GLASS, HAY, FLAT }

    record Mat(Stuff stuff, int rgb) {}

    static final class Box {
        final double[] a, b;
        final Mat mat;
        String axis;
        double angle;
        double[] origin;
        int light;
        /** Pixels drawn over a side: side → rows, '.' lets the material through, letters come from {@link #INK}. */
        final Map<String, String[]> art = new LinkedHashMap<>();
        /** Where a side's patch lies in the texture: x, y, w, h (north, south, east, west, up, down). */
        final int[][] patch = new int[6][];

        Box(double[] a, double[] b, Mat mat) {
            this.a = a;
            this.b = b;
            this.mat = mat;
        }
    }

    static final class Sculpt {
        final List<Box> boxes = new ArrayList<>();
        BufferedImage texture;
        private Box last;

        Sculpt box(double x1, double y1, double z1, double x2, double y2, double z2, Mat m) {
            last = new Box(new double[]{x1, y1, z1}, new double[]{x2, y2, z2}, m);
            boxes.add(last);
            return this;
        }

        /** The same box on the left and on the right. */
        Sculpt pair(double x1, double y1, double z1, double x2, double y2, double z2, Mat m) {
            box(x1, y1, z1, x2, y2, z2, m);
            return box(16 - x2, y1, z1, 16 - x1, y2, z2, m);
        }

        /** The same box in all four corners. */
        Sculpt quad(double x1, double y1, double z1, double x2, double y2, double z2, Mat m) {
            pair(x1, y1, z1, x2, y2, z2, m);
            return pair(x1, y1, 16 - z2, x2, y2, 16 - z1, m);
        }

        /** Turns the last box (the game knows 22.5 and 45 degrees). */
        Sculpt turn(String axis, double angle, double ox, double oy, double oz) {
            last.axis = axis;
            last.angle = angle;
            last.origin = new double[]{ox, oy, oz};
            return this;
        }

        Sculpt glow(int light) {
            last.light = light;
            return this;
        }

        Sculpt art(String side, String... rows) {
            last.art.put(side, rows);
            return this;
        }
    }

    private static final Map<Character, Integer> INK = Map.ofEntries(Map.entry('K', 0x15131a), Map.entry('D', 0x3a2414), Map.entry('G', 0xf6c445), Map.entry('g', 0xb07a1c), Map.entry('W', 0xf4f1e6),
            Map.entry('R', 0xe23b34), Map.entry('r', 0x7d1512), Map.entry('C', 0x7ef7ea), Map.entry('c', 0x1d4a4c), Map.entry('P', 0xd9a6ff), Map.entry('p', 0x5b2c8f), Map.entry('S', 0xd7dbe2),
            Map.entry('s', 0x7b8089), Map.entry('B', 0x6a4a2c), Map.entry('O', 0xff9a35), Map.entry('L', 0x9be15d));

    private static Mat wood(int rgb) { return new Mat(Stuff.WOOD, rgb); }

    private static Mat metal(int rgb) { return new Mat(Stuff.METAL, rgb); }

    private static Mat stone(int rgb) { return new Mat(Stuff.STONE, rgb); }

    private static Mat gem(int rgb) { return new Mat(Stuff.GEM, rgb); }

    private static Mat cloth(int rgb) { return new Mat(Stuff.CLOTH, rgb); }

    private static Mat flat(int rgb) { return new Mat(Stuff.FLAT, rgb); }

    private static final Mat OAK = wood(0x9a6f3e), SPRUCE = wood(0x6e4c2b), DARK = wood(0x4b3019), IRON = metal(0xb4bac4), STEEL = metal(0x5a5e69), GOLD = metal(0xf0b63a),
            STONE = stone(0x8d8f93), SLATE = stone(0x4f5058), BONE = new Mat(Stuff.BONE, 0xe4dcc3), COINS = new Mat(Stuff.COINS, 0xf5c542), PAPER = new Mat(Stuff.PAPER, 0xeadcb4), HAY = new Mat(Stuff.HAY, 0xcaa53c),
            RED = cloth(0xa82420), FIRE = flat(0xffc04a);

    // ================================================================ painting

    private static final String[] SIDES = {"north", "south", "east", "west", "up", "down"};

    /** Width and height of a side in pixels. */
    private static int[] size(Box b, int side) {
        double dx = b.b[0] - b.a[0], dy = b.b[1] - b.a[1], dz = b.b[2] - b.a[2];
        double w = side < 2 ? dx : side < 4 ? dz : dx, h = side < 4 ? dy : dz;
        return new int[]{Math.max(1, (int) Math.round(w)), Math.max(1, (int) Math.round(h))};
    }

    /** Gives every side its patch, rows of patches by falling height, in the smallest square that holds them. */
    private static void paint(Sculpt s, long seed) {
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

    private static boolean pack(Sculpt s, List<int[]> todo, int size) {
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
        int r = (int) (((rgb >> 16) & 255) * f), g = (int) (((rgb >> 8) & 255) * f), b = (int) ((rgb & 255) * f);
        return 255 << 24 | Math.max(0, Math.min(255, r)) << 16 | Math.max(0, Math.min(255, g)) << 8 | Math.max(0, Math.min(255, b));
    }

    private static void side(BufferedImage img, Box b, int f, Random r) {
        int[] p = b.patch[f];
        int w = p[2], h = p[3], rgb = b.mat.rgb;
        boolean big = w >= 4 && h >= 4;
        int seam = r.nextInt(4);
        for (int y = 0; y < h; y++)
            for (int x = 0; x < w; x++) {
                boolean top = y == 0, low = y == h - 1, left = x == 0, right = x == w - 1;
                double k = switch (b.mat.stuff) {
                    // planks four pixels wide along the longer way, a dark line between them, the grain in streaks
                    case WOOD -> {
                        boolean along = w >= h;
                        int across = along ? y : x, len = along ? x : y;
                        double g = 1 + 0.07 * Math.sin((len + across * 5) * 0.9 + across * 2.1) + r.nextDouble() * 0.07 - 0.035;
                        if (big && across % 4 == 3) g *= 0.72;
                        else if (big && across % 4 == 0) g *= 1.1;
                        if (big && (len + across / 4 * 5 + seam) % 9 == 0) g *= 0.84;
                        yield g;
                    }
                    // a sheen across, bright upper and dark lower edges, rivets in the corners
                    case METAL -> {
                        double g = 1.02 - 0.16 * (y / (double) Math.max(1, h)) + ((x + y) % 7 == 1 ? 0.12 : 0) + r.nextDouble() * 0.04;
                        if (top || left) g *= 1.18;
                        if (low || right) g *= 0.74;
                        if (big && (x == 1 || x == w - 2) && (y == 1 || y == h - 2)) g = 1.38;
                        yield g;
                    }
                    case STONE -> {
                        double g = 0.94 + r.nextDouble() * 0.16;
                        if (r.nextInt(11) == 0) g *= 0.82;
                        if (h >= 3 && w >= 3) {
                            if (top || left) g *= 1.12;
                            if (low || right) g *= 0.78;
                        }
                        yield g;
                    }
                    // facets: light from the upper left, a glint
                    case GEM -> {
                        double d = (x / (double) Math.max(1, w - 1) + y / (double) Math.max(1, h - 1)) / 2;
                        double g = 1.35 - 0.75 * d;
                        if ((x * 2 + y) % 7 == 0) g += 0.18;
                        if (w >= 3 && h >= 4 && x == 1 && y >= 1 && y <= h / 2) g = 1.75;
                        yield g;
                    }
                    case GLASS -> {
                        double g = 0.92 + 0.1 * (y / (double) h);
                        int d = (x + y) % 11;
                        if (d == 3 || d == 4) g = 1.25;
                        if (d == 6) g = 1.12;
                        yield g;
                    }
                    case CLOTH -> (low ? 0.75 : 1) * (0.93 + ((x + y) % 2 == 0 ? 0.07 : 0) + 0.06 * Math.sin(x * 1.3));
                    case PAPER -> (left || right || low ? 0.84 : 1) * (0.97 + r.nextDouble() * 0.05);
                    case BONE -> (low || right ? 0.78 : top || left ? 1.06 : 0.97) + r.nextDouble() * 0.05 - 0.02;
                    case COINS -> r.nextInt(4) == 0 ? 0.66 : r.nextInt(3) == 0 ? 1.22 : 0.98;
                    case HAY -> 0.86 + 0.22 * ((x * 3 + y) % 4 == 0 ? 0 : 1) + r.nextDouble() * 0.08;
                    case FLAT -> 1 - 0.1 * (y / (double) h);
                };
                img.setRGB(p[0] + x, p[1] + y, shade(rgb, k));
            }
        String[] art = b.art.get(SIDES[f]);
        if (art == null) return;
        int ox = (w - art[0].length()) / 2, oy = (h - art.length) / 2;
        for (int y = 0; y < art.length; y++)
            for (int x = 0; x < art[y].length(); x++) {
                Integer ink = INK.get(art[y].charAt(x));
                int tx = ox + x, ty = oy + y;
                if (ink != null && tx >= 0 && ty >= 0 && tx < w && ty < h) img.setRGB(p[0] + tx, p[1] + ty, 255 << 24 | ink);
            }
    }

    // ================================================================ writing

    private static String num(double d) {
        return d == Math.rint(d) ? String.valueOf((long) d) : String.valueOf(Math.round(d * 1000) / 1000.0);
    }

    static String json(String id, Sculpt s) {
        double k = 16.0 / s.texture.getWidth();
        StringBuilder sb = new StringBuilder("{\"textures\":{\"0\":\"rlgmng:item/tower/").append(id).append("\",\"particle\":\"rlgmng:item/tower/").append(id).append("\"},\"elements\":[");
        for (int i = 0; i < s.boxes.size(); i++) {
            Box b = s.boxes.get(i);
            if (i > 0) sb.append(',');
            sb.append("{\"from\":[").append(num(b.a[0])).append(',').append(num(b.a[1])).append(',').append(num(b.a[2])).append("],\"to\":[")
                    .append(num(b.b[0])).append(',').append(num(b.b[1])).append(',').append(num(b.b[2])).append("],");
            if (b.axis != null) sb.append("\"rotation\":{\"origin\":[").append(num(b.origin[0])).append(',').append(num(b.origin[1])).append(',').append(num(b.origin[2]))
                    .append("],\"axis\":\"").append(b.axis).append("\",\"angle\":").append(num(b.angle)).append("},");
            if (b.light > 0) sb.append("\"light_emission\":").append(b.light).append(",\"shade\":false,");
            sb.append("\"faces\":{");
            for (int f = 0; f < 6; f++) {
                int[] p = b.patch[f];
                if (f > 0) sb.append(',');
                sb.append('"').append(SIDES[f]).append("\":{\"uv\":[").append(num(p[0] * k)).append(',').append(num(p[1] * k)).append(',').append(num((p[0] + p[2]) * k)).append(',').append(num((p[1] + p[3]) * k))
                        .append("],\"texture\":\"#0\"}");
            }
            sb.append("}}");
        }
        return sb.append("],\"display\":{\"gui\":{\"rotation\":[25,200,0],\"translation\":[0,0,0],\"scale\":[0.6,0.6,0.6]}}}").toString();
    }

    private static Map<String, Sculpt> all;

    /** Every model by its id, painted. */
    static synchronized Map<String, Sculpt> all() {
        if (all != null) return all;
        Map<String, Sculpt> m = new LinkedHashMap<>();
        chests(m);
        puzzles(m);
        props(m);
        signs(m);
        m.forEach((id, s) -> paint(s, id.hashCode()));
        return all = m;
    }

    // ================================================================ the chests

    /** What a chest is made of: its planks, the fittings, the lock's gem. */
    enum Chest {
        BASIC(OAK, STEEL, 0xd7dbe2), RARE(wood(0x3d5a86), IRON, 0x55d6ff), LEGENDARY(wood(0x7a1f2b), GOLD, 0xff4f6d),
        HEAL(wood(0x4f8a4a), metal(0xe9e4d2), 0x7dff8a), ARCANE(wood(0x57368c), GOLD, 0xc98bff), CURSED(wood(0x2b2433), metal(0x6b4d86), 0xff3b3b);

        final Mat body, trim;
        final int gem;

        Chest(Mat body, Mat trim, int gem) {
            this.body = body;
            this.trim = trim;
            this.gem = gem;
        }

        String id() {
            return "tw_chest_" + name().toLowerCase(java.util.Locale.ROOT);
        }
    }

    /**
     * A chest comes in three parts: the box with something in it, the box once it was emptied, and the lid, which lies
     * with its hinge in the middle of the model, so the display can swing it open ({@link TowerProps.ChestView}).
     */
    private static void chests(Map<String, Sculpt> m) {
        for (Chest c : Chest.values()) {
            boolean rich = c != Chest.BASIC;
            for (boolean full : new boolean[]{true, false}) {
                Sculpt s = new Sculpt();
                // four walls and a bottom, so one can look in
                s.box(1, 0.5, 11.5, 15, 8, 13.5, c.body).box(1, 0.5, 2.5, 15, 8, 4.5, c.body).pair(1, 0.5, 4.5, 3, 8, 11.5, c.body);
                s.box(3, 0.5, 4.5, 13, 1.5, 11.5, DARK);
                // the fittings: a foot band, a rim, the corners
                s.box(0.7, 0, 2.2, 15.3, 1.6, 13.8, c.trim);
                s.box(0.7, 7.4, 12.2, 15.3, 8.8, 13.8, c.trim).box(0.7, 7.4, 2.2, 15.3, 8.8, 3.8, c.trim).pair(0.7, 7.4, 3.8, 2.3, 8.8, 12.2, c.trim);
                s.quad(0.4, 0, 1.9, 2.6, 8.8, 4.1, c.trim);
                // the lower half of the lock
                s.box(6, 4.6, 13.6, 10, 8.8, 14.4, c.trim).art("south", "....", ".KK.", ".KK.", "....");
                if (rich) s.quad(0.2, -0.6, 1.7, 3, 0.8, 4.5, c.trim);
                if (full) {
                    Mat heap = c == Chest.HEAL ? gem(0x6ee67a) : c == Chest.ARCANE ? gem(0xb56bff) : c == Chest.CURSED ? gem(0xb3202a) : COINS;
                    s.box(3, 1.5, 4.5, 13, 5.6, 11.5, heap).box(4.5, 5.6, 5.5, 11, 6.8, 10.5, heap).box(6, 6.8, 6.4, 9.6, 7.7, 9.4, heap);
                    if (c != Chest.HEAL) s.box(10.4, 5.4, 8.6, 12.2, 7.2, 10.4, gem(c.gem)).turn("y", 22.5, 11.3, 6, 9.5).glow(10);
                }
                m.put(c.id() + (full ? "" : "_empty"), s);
            }
            // the lid: the hinge runs through 8/8/8, the lid lies in front of it (+z), arched in three steps
            Sculpt l = new Sculpt();
            l.box(1, 8, 8, 15, 11, 19, c.body).box(1, 11, 9, 15, 12.6, 18, c.body).box(1, 12.6, 10.8, 15, 13.6, 16.2, c.body);
            l.pair(0.6, 8, 7.7, 2.8, 11.4, 19.3, c.trim).pair(0.6, 11.4, 8.7, 2.8, 13, 18.3, c.trim).pair(0.6, 13, 10.5, 2.8, 14, 16.5, c.trim);
            l.box(0.7, 8, 18, 15.3, 9.2, 19.3, c.trim);
            l.box(6.2, 11, 8.8, 9.8, 13, 18.2, c.trim).box(6.2, 13, 10.6, 9.8, 13.9, 16.4, c.trim);
            // the hasp with its gem
            l.box(6, 6.4, 18.9, 10, 10.6, 19.8, c.trim);
            l.box(7, 7.6, 19.6, 9, 9.6, 20.4, gem(c.gem)).glow(rich ? 12 : 0);
            if (c == Chest.LEGENDARY) {
                for (double x : new double[]{4, 7.25, 10.5}) l.box(x, 13.6, 12.6, x + 1.5, 15.4, 14.4, GOLD);
                l.box(7.4, 15.2, 12.9, 8.6, 16.4, 14.1, gem(0xff4f6d)).turn("z", 45, 8, 15.8, 13.5).glow(14);
            }
            if (c == Chest.ARCANE) l.box(7, 13.6, 12.5, 9, 15.6, 14.5, gem(0xc98bff)).turn("y", 45, 8, 14, 13.5).glow(14);
            if (c == Chest.CURSED) for (int i = 0; i < 3; i++) l.pair(1.2, 12.8, 9.6 + 3 * i, 2.4, 15.2, 10.8 + 3 * i, BONE);
            if (c == Chest.HEAL) l.box(7, 13.4, 11.5, 9, 14.6, 15.5, metal(0xffffff)).box(6, 13.4, 12.5, 10, 14.6, 14.5, metal(0xffffff));
            m.put(c.id() + "_lid", l);
            // shut and in one piece: over a way up, in the spawn
            Sculpt shut = new Sculpt();
            shut.boxes.addAll(copy(m.get(c.id()), 0, 0));
            shut.boxes.addAll(copy(l, 0.8, -5.5));
            m.put(c.id() + "_shut", shut);
        }
    }

    private static List<Box> copy(Sculpt s, double dy, double dz) {
        List<Box> out = new ArrayList<>();
        for (Box b : s.boxes) {
            Box n = new Box(new double[]{b.a[0], b.a[1] + dy, b.a[2] + dz}, new double[]{b.b[0], b.b[1] + dy, b.b[2] + dz}, b.mat);
            n.axis = b.axis;
            n.angle = b.angle;
            n.origin = b.origin == null ? null : new double[]{b.origin[0], b.origin[1] + dy, b.origin[2] + dz};
            n.light = b.light;
            n.art.putAll(b.art);
            out.add(n);
        }
        return out;
    }

    // ================================================================ the puzzles

    static final int[] CRYSTAL = {0xff4848, 0x5fe35a, 0x4aa8ff, 0xffd23f};

    /** The signs carved in the rune stones: 7 by 7, each unlike the others at a glance. */
    static final String[][] GLYPHS = {
            {"...#...", "..###..", ".#.#.#.", "#..#..#", "...#...", "...#...", "...#..."},
            {"#######", "#.....#", "#.###.#", "#.#.#.#", "#.###.#", "#.....#", "#######"},
            {"#.....#", ".#...#.", "..#.#..", "...#...", "..#.#..", ".#...#.", "#.....#"},
            {"..###..", ".#...#.", "#.....#", "#..#..#", "#.....#", ".#...#.", "..###.."},
            {"....##.", "...##..", "..##...", ".#####.", "...##..", "..##...", ".##...."},
            {"...#...", "..#.#..", ".#...#.", "#.....#", ".#...#.", "..#.#..", "...#..."}};

    static final int[] GLYPH_COLOR = {0xffd166, 0x7ef7ea, 0xff7a6b, 0xd9a6ff, 0x9be15d, 0x7ab8ff};

    private static void puzzles(Map<String, Sculpt> m) {
        // the four crystals, dull and shining
        for (int c = 0; c < 4; c++) for (boolean on : new boolean[]{false, true}) {
            Mat g = gem(on ? CRYSTAL[c] : dim(CRYSTAL[c]));
            int light = on ? 15 : 3;
            Sculpt s = new Sculpt();
            s.box(4.5, 3, 4.5, 11.5, 13, 11.5, g).glow(light);
            s.box(4.5, 4, 4.5, 11.5, 12, 11.5, g).turn("y", 45, 8, 8, 8).glow(light);
            s.box(5.5, 13, 5.5, 10.5, 15.5, 10.5, g).glow(light).box(6.6, 15.5, 6.6, 9.4, 18, 9.4, g).glow(light);
            s.box(5.5, 0.5, 5.5, 10.5, 3, 10.5, g).glow(light).box(6.6, -2, 6.6, 9.4, 0.5, 9.4, g).glow(light);
            m.put("tw_crystal_" + c + (on ? "_on" : ""), s);
        }
        // a standing stone with a rune, dark and lit; and the rune on its own, floating
        for (int i = 0; i < GLYPHS.length; i++) {
            for (boolean on : new boolean[]{false, true}) {
                Sculpt s = new Sculpt();
                s.box(1, 0, 4, 15, 2.5, 12, SLATE).box(2, 2.5, 5, 14, 4, 11, STONE);
                s.box(2.6, 4, 6, 13.4, 19, 10, STONE).box(3.8, 19, 6, 12.2, 21, 10, STONE).box(5.6, 21, 6.4, 10.4, 22.4, 9.6, SLATE);
                s.pair(1.8, 4, 5.6, 3.2, 17, 10.4, SLATE);
                pixels(s, GLYPHS[i], 4.5, 7.5, 9.8, 1, on ? 0.7 : 0.35, on ? flat(GLYPH_COLOR[i]) : flat(0x26262e), on ? 15 : 0);
                m.put("tw_stele_" + i + (on ? "_on" : ""), s);
            }
            Sculpt g = new Sculpt();
            pixels(g, GLYPHS[i], 1, 1, 7, 2, 2, flat(GLYPH_COLOR[i]), 15);
            m.put("tw_glyph_" + i, g);
        }
        Sculpt bl = new Sculpt();
        bl.box(1, 0, 4, 15, 2.5, 12, SLATE).box(2, 2.5, 5, 14, 4, 11, STONE).box(2.6, 4, 6, 13.4, 19, 10, STONE).box(3.8, 19, 6, 12.2, 21, 10, STONE).box(5.6, 21, 6.4, 10.4, 22.4, 9.6, SLATE).pair(1.8, 4, 5.6, 3.2, 17, 10.4, SLATE);
        m.put("tw_stele_blank", bl);
        // a piece of light, one block long
        m.put("tw_beam", new Sculpt().box(7.3, 7.3, 0, 8.7, 8.7, 16, flat(0xffe89a)).glow(15));
        // a mirror on a foot: the glass stands across the corner (from the north-west to the south-east)
        Sculpt mi = new Sculpt();
        mi.box(3, 0, 3, 13, 1.6, 13, SLATE).box(5, 1.6, 5, 11, 3, 11, STONE).box(7, 3, 7, 9, 5, 9, GOLD);
        mi.box(1.5, 5, 7.4, 14.5, 18, 8.6, new Mat(Stuff.GLASS, 0xbfe9f5)).turn("y", -45, 8, 8, 8).glow(4);
        mi.box(0.4, 4, 7, 15.6, 5.6, 9, GOLD).turn("y", -45, 8, 8, 8).box(0.4, 17.4, 7, 15.6, 19, 9, GOLD).turn("y", -45, 8, 8, 8);
        mi.box(0.4, 5.6, 7, 2, 17.4, 9, GOLD).turn("y", -45, 8, 8, 8).box(14, 5.6, 7, 15.6, 17.4, 9, GOLD).turn("y", -45, 8, 8, 8);
        mi.box(6.8, 18.6, 6.8, 9.2, 20.8, 9.2, gem(0x7ef7ea)).turn("y", 45, 8, 19, 8).glow(10);
        m.put("tw_mirror", mi);
        // where the light comes from (its eye to the south) and where it has to get to
        Sculpt em = new Sculpt();
        em.box(2, 0, 2, 14, 2, 14, SLATE).box(4, 2, 4, 12, 5, 12, STONE).box(3, 5, 3, 13, 15, 12, metal(0xc98a2b)).box(2.4, 14.6, 2.4, 13.6, 16.4, 12.8, GOLD).box(2.4, 4.6, 2.4, 13.6, 6.2, 12.8, GOLD);
        em.box(5, 7, 12, 11, 13, 13.4, GOLD).box(6, 8, 13, 10, 12, 14, flat(0xfff2b0)).glow(15);
        for (int i = 0; i < 2; i++) em.box(7, 16.4, 7 + i * 0.01, 9, 20, 9, GOLD).turn("z", i == 0 ? 22.5 : -22.5, 8, 16, 8);
        m.put("tw_emitter", em);
        for (boolean on : new boolean[]{false, true}) {
            Sculpt re = new Sculpt();
            re.box(2, 0, 2, 14, 2, 14, SLATE).box(4, 2, 4, 12, 4, 12, STONE);
            re.quad(3, 4, 3, 4.8, 17, 4.8, STEEL).box(2.4, 17, 2.4, 13.6, 18.6, 13.6, STEEL);
            Mat g = gem(on ? 0xffe27a : 0x5b5468);
            re.box(5, 6, 5, 11, 14, 11, g).turn("y", 45, 8, 8, 8).glow(on ? 15 : 2).box(6, 4.6, 6, 10, 15.6, 10, g).glow(on ? 15 : 2);
            m.put("tw_receiver" + (on ? "_on" : ""), re);
        }
    }

    private static int dim(int rgb) {
        Color c = new Color(rgb);
        float[] h = Color.RGBtoHSB(c.getRed(), c.getGreen(), c.getBlue(), null);
        return Color.HSBtoRGB(h[0], h[1] * 0.75f, h[2] * 0.42f) & 0xffffff;
    }

    /** A picture standing up, every row of joined pixels one box. */
    private static void pixels(Sculpt s, String[] rows, double x0, double y0, double z, double px, double depth, Mat m, int light) {
        for (int y = 0; y < rows.length; y++) {
            String row = rows[y];
            for (int x = 0; x < row.length(); x++) {
                if (row.charAt(x) != '#') continue;
                int e = x;
                while (e + 1 < row.length() && row.charAt(e + 1) == '#') e++;
                double yy = y0 + (rows.length - 1 - y) * px;
                s.box(x0 + x * px, yy, z, x0 + (e + 1) * px, yy + px, z + depth, m).glow(light);
                x = e;
            }
        }
    }

    // ================================================================ what stands about

    /** A sword standing point down against something at depth z. */
    private static void sword(Sculpt s, double x, double y, double z, double tilt) {
        double[] o = {x, y + 8, z};
        s.box(x - 0.9, y, z - 0.4, x + 0.9, y + 10, z + 0.4, IRON).turn("z", tilt, o[0], o[1], o[2]);
        s.box(x - 2.4, y + 10, z - 0.7, x + 2.4, y + 11.2, z + 0.7, GOLD).turn("z", tilt, o[0], o[1], o[2]);
        s.box(x - 0.6, y + 11.2, z - 0.6, x + 0.6, y + 14, z + 0.6, DARK).turn("z", tilt, o[0], o[1], o[2]);
        s.box(x - 0.9, y + 14, z - 0.9, x + 0.9, y + 15.4, z + 0.9, GOLD).turn("z", tilt, o[0], o[1], o[2]);
    }

    private static void props(Map<String, Sculpt> m) {
        // 1 the citadel: a weapon rack, a training dummy
        Sculpt rack = new Sculpt();
        rack.pair(0, 0, 3, 2, 18, 5.4, SPRUCE).pair(-0.4, 0, 2, 2.4, 1.6, 12, SPRUCE);
        rack.box(-1, 13, 3.2, 17, 15, 5.2, DARK).box(-1, 4, 3.2, 17, 6, 5.2, DARK);
        sword(rack, 4, 2, 6.2, 0);
        sword(rack, 12, 2, 6.2, 0);
        rack.box(5, 5, 6, 11, 13, 7.2, RED).art("south", "......", "..GG..", ".GGGG.", ".GGGG.", "..GG..", "..GG..", "......", "......").box(4.6, 12.6, 5.8, 11.4, 13.8, 7.6, IRON).box(5.6, 3.8, 5.8, 10.4, 5.2, 7.4, IRON);
        m.put("tw_rack", rack);
        Sculpt dummy = new Sculpt();
        dummy.box(3, 0, 3, 13, 1.4, 13, SPRUCE).box(7, 1.4, 7, 9, 10, 9, DARK).box(4.4, 9, 5.6, 11.6, 19, 10.4, HAY).box(-1, 15, 7, 17, 17, 9, SPRUCE);
        dummy.box(4.2, 12.6, 5.4, 11.8, 14, 10.6, RED).box(5, 19, 5, 11, 25, 11, HAY).box(4.6, 22, 4.6, 11.4, 26.4, 11.4, STEEL).art("south", ".......", ".......", "KKKKKKK", ".......");
        m.put("tw_dummy", dummy);
        // 2 the crypts: an urn, a heap of bones
        Sculpt urn = new Sculpt();
        Mat clay = stone(0x3c6f6d);
        urn.box(5, 0, 5, 11, 1.2, 11, SLATE).box(4, 1.2, 4, 12, 4, 12, clay).box(3, 4, 3, 13, 10, 13, clay).box(2.7, 6, 2.7, 13.3, 7.6, 13.3, metal(0xc7a04a)).box(4, 10, 4, 12, 12, 12, clay)
                .box(5.6, 12, 5.6, 10.4, 14, 10.4, clay).box(4.6, 14, 4.6, 11.4, 15.2, 11.4, metal(0xc7a04a)).pair(1.4, 8, 7, 3, 12.6, 9, clay);
        m.put("tw_urn", urn);
        Sculpt bones = new Sculpt();
        bones.box(1, 0, 3, 15, 1.4, 13, SLATE);
        bones.box(4.5, 1.4, 5, 11.5, 7.4, 12, BONE).art("south", ".......", ".KK.KK.", ".KK.KK.", "...K...", ".......", ".K.K.K.").turn("y", 22.5, 8, 4, 8);
        bones.box(0.6, 1.4, 9, 8, 2.8, 10.4, BONE).turn("y", -22.5, 4, 2, 9).box(9, 1.4, 11, 15.6, 2.8, 12.4, BONE).turn("y", 22.5, 12, 2, 11).box(2, 1.4, 3.4, 14, 2.8, 4.8, BONE);
        bones.box(7, 7.4, 7.6, 9, 9.6, 9.6, flat(0xf0ead6)).box(7.5, 9.6, 8.1, 8.5, 11.4, 9.1, flat(0x7ef7ea)).glow(15);
        m.put("tw_bones", bones);
        // 3 the forge: a gear (turning), a crucible
        Sculpt gear = new Sculpt();
        Mat brass = metal(0xb5702c);
        for (int i = 0; i < 4; i++) gear.box(6.4, -1, 6.8 + i * 0.02, 9.6, 17, 9.2 - i * 0.02, brass).turn("z", new double[]{0, 22.5, 45, -22.5}[i], 8, 8, 8);
        for (int i = 0; i < 4; i++) gear.box(-1, 6.4, 6.81 + i * 0.02, 17, 9.6, 9.19 - i * 0.02, brass).turn("z", new double[]{0, 22.5, 45, -22.5}[i], 8, 8, 8);
        gear.box(2, 2, 7.2, 14, 14, 8.8, metal(0x7d4a1e)).box(2, 2, 7.25, 14, 14, 8.75, metal(0x7d4a1e)).turn("z", 45, 8, 8, 8);
        gear.box(5.6, 5.6, 6, 10.4, 10.4, 10, STEEL).box(6.8, 6.8, 5.4, 9.2, 9.2, 10.6, GOLD);
        m.put("tw_gear", gear);
        Sculpt cru = new Sculpt();
        cru.quad(2, 0, 2, 4, 4, 4, STEEL).box(2, 3, 2, 14, 5, 14, STEEL).pair(1.4, 5, 1.4, 3.4, 13, 14.6, STEEL).box(3.4, 5, 1.4, 12.6, 13, 3.4, STEEL).box(3.4, 5, 12.6, 12.6, 13, 14.6, STEEL);
        cru.box(1, 12, 0.9, 15, 13.6, 2.9, brass).box(1, 12, 13.1, 15, 13.6, 15.1, brass).pair(1, 12, 2.9, 3, 13.6, 13.1, brass).box(3.4, 5, 3.4, 12.6, 12, 12.6, flat(0xff8a1f)).glow(15);
        cru.box(6.6, 11, 14, 9.4, 12.6, 17, brass).box(10, 11, 8, 11.4, 21, 9.4, DARK).turn("z", -22.5, 10.7, 12, 8.7);
        m.put("tw_crucible", cru);
        // 4 the observatory: a floating book, an armillary sphere (its rings turn on their own displays)
        Sculpt book = new Sculpt();
        book.box(1, 7, 3, 8, 8, 13, cloth(0x4b2a86)).turn("z", -22.5, 8, 7, 8).box(8, 7, 3, 15, 8, 13, cloth(0x4b2a86)).turn("z", 22.5, 8, 7, 8);
        book.box(1.6, 8, 3.6, 8, 9.4, 12.4, PAPER).turn("z", -22.5, 8, 7, 8).art("up", "BBBB..", "......", "BBBBB.", "BBB...", "......", "BBBBB.", "BBBB..").box(8, 8, 3.6, 14.4, 9.4, 12.4, PAPER).turn("z", 22.5, 8, 7, 8)
                .art("up", ".PPPP.", ".P..P.", ".PPPP.", "......", ".BBBBB", ".BBB..", "......");
        book.box(7.4, 6.4, 2.8, 8.6, 7.6, 13.2, GOLD);
        m.put("tw_book", book);
        Sculpt globe = new Sculpt();
        globe.box(4, 0, 4, 12, 1.4, 12, DARK).box(7, 1.4, 7, 9, 5, 9, GOLD).box(3, 8.6, 7.2, 13, 14, 8.8, metal(0x8a6a2a)).turn("z", 22.5, 8, 11.4, 8);
        globe.box(4, 7.4, 4, 12, 15.4, 12, gem(0x3f3a9c)).glow(5).box(5, 6.4, 5, 11, 16.4, 11, gem(0x5a4fd0)).glow(6).box(2.4, 10.6, 2.4, 13.6, 12, 13.6, GOLD);
        globe.box(7.4, 4, 7.4, 8.6, 18.4, 8.6, GOLD);
        m.put("tw_globe", globe);
        m.put("tw_wisp", ball(new Sculpt(), gem(0x6ff3ea), 3, 15).box(7, 10.6, 7, 9, 13.4, 9, flat(0xcffffb)).glow(15).box(7.5, 13.4, 7.5, 8.5, 15.4, 8.5, flat(0xffffff)).glow(15));
        m.put("tw_orb", ball(new Sculpt(), gem(0x8f5bff), 3.6, 10));
        m.put("tw_ring", ring(new Sculpt(), GOLD, 8.6, 1.2, 0));
        m.put("tw_moon", ball(new Sculpt(), stone(0xd9d2ea), 2.4, 6));
        m.put("tw_candle", new Sculpt().box(5, 3, 5, 11, 4.2, 11, GOLD).box(6.4, 4.2, 6.4, 9.6, 11, 9.6, flat(0xf3ead2)).box(6, 8, 6, 7.6, 10, 7.6, flat(0xe2d6b4)).box(7.3, 11, 7.3, 8.7, 14, 8.7, FIRE).glow(15));
        // 5 the crown: a candelabra, the crown itself
        Sculpt can = new Sculpt();
        can.box(4, 0, 4, 12, 1.4, 12, GOLD).box(5.6, 1.4, 5.6, 10.4, 2.6, 10.4, GOLD).box(7.2, 2.6, 7.2, 8.8, 20, 8.8, GOLD).box(6.4, 9, 6.4, 9.6, 11, 9.6, GOLD);
        can.box(1, 16, 7.4, 15, 17.4, 8.6, GOLD).box(7.4, 16, 1, 8.6, 17.4, 15, GOLD);
        double[][] arms = {{1.6, 8}, {14.4, 8}, {8, 1.6}, {8, 14.4}, {8, 8}};
        for (double[] a : arms) {
            double y = a[0] == 8 && a[1] == 8 ? 20 : 17.4;
            can.box(a[0] - 1.4, y, a[1] - 1.4, a[0] + 1.4, y + 1, a[1] + 1.4, GOLD).box(a[0] - 0.8, y + 1, a[1] - 0.8, a[0] + 0.8, y + 5, a[1] + 0.8, flat(0xf3ead2)).box(a[0] - 0.5, y + 5, a[1] - 0.5, a[0] + 0.5, y + 7, a[1] + 0.5, FIRE).glow(15);
        }
        m.put("tw_candelabra", can);
        Sculpt crown = new Sculpt();
        crown.box(2, 4, 12, 14, 8, 13.6, GOLD).art("south", "............", "..RR.CC.RR..", "..rr.cc.rr..", "............").box(2, 4, 2.4, 14, 8, 4, GOLD).pair(1.4, 4, 2.8, 3, 8, 13.2, GOLD);
        for (double x : new double[]{2, 7, 12}) {
            crown.box(x, 8, 12.2, x + 2, x == 7 ? 13 : 11, 13.4, GOLD).box(x, 8, 2.6, x + 2, x == 7 ? 13 : 11, 3.8, GOLD);
            crown.box(x + 0.3, x == 7 ? 13 : 11, 12.1, x + 1.7, x == 7 ? 14.4 : 12.4, 13.5, gem(0xff3b3b)).glow(12).box(x + 0.3, x == 7 ? 13 : 11, 2.5, x + 1.7, x == 7 ? 14.4 : 12.4, 3.9, gem(0xff3b3b)).glow(12);
        }
        crown.pair(1.6, 8, 7, 2.8, 11, 9, GOLD).box(3, 4.6, 4, 13, 7, 12, RED);
        m.put("tw_crown", crown);
        // the quiet rooms: a chalice for the altar of blood, a basin of healing water
        Sculpt cup = new Sculpt();
        cup.box(4, 0, 4, 12, 1.4, 12, GOLD).box(6, 1.4, 6, 10, 3, 10, GOLD).box(7, 3, 7, 9, 8, 9, GOLD).box(4.6, 8, 4.6, 11.4, 9.6, 11.4, GOLD);
        cup.box(3.4, 9.6, 3.4, 12.6, 15, 5, GOLD).box(3.4, 9.6, 11, 12.6, 15, 12.6, GOLD).art("south", ".........", "...RRR...", "...RRR...", "....R....", ".........").pair(3.4, 9.6, 5, 5, 15, 11, GOLD).box(5, 9.6, 5, 11, 14, 11, flat(0xb3141a)).glow(9);
        m.put("tw_chalice", cup);
        Sculpt basin = new Sculpt();
        Mat marble = stone(0xd8dde2);
        basin.box(4, 0, 4, 12, 2, 12, marble).box(6, 2, 6, 10, 7, 10, marble).box(3, 7, 3, 13, 9, 13, marble).box(1, 9, 1, 15, 13, 3, marble).box(1, 9, 13, 15, 13, 15, marble).pair(1, 9, 3, 3, 13, 13, marble)
                .box(3, 9, 3, 13, 12, 13, flat(0x58c9ff)).glow(12).quad(0.6, 12, 0.6, 3.4, 14, 3.4, GOLD);
        m.put("tw_basin", basin);
    }

    /** Something round out of boxes. */
    private static Sculpt ball(Sculpt s, Mat m, double r, int light) {
        double a = r, b = r * 0.72, c = r * 0.45;
        s.box(8 - a, 8 - c, 8 - c, 8 + a, 8 + c, 8 + c, m).glow(light).box(8 - c, 8 - a, 8 - c, 8 + c, 8 + a, 8 + c, m).glow(light).box(8 - c, 8 - c, 8 - a, 8 + c, 8 + c, 8 + a, m).glow(light);
        s.box(8 - b, 8 - b, 8 - b * 0.8, 8 + b, 8 + b, 8 + b * 0.8, m).glow(light).box(8 - b * 0.8, 8 - b, 8 - b, 8 + b * 0.8, 8 + b, 8 + b, m).glow(light).box(8 - b, 8 - b * 0.8, 8 - b, 8 + b, 8 + b * 0.8, 8 + b, m).glow(light);
        return s;
    }

    /** A flat ring round the middle (standing, seen from the south) of sixteen sides. */
    private static Sculpt ring(Sculpt s, Mat m, double r, double thick, int light) {
        double half = r * Math.tan(Math.PI / 16) + 0.15;
        for (double turn : new double[]{0, 22.5, 45, -22.5}) {
            double e = Math.abs(turn) * 0.0004 + (turn < 0 ? 0.004 : 0);
            s.box(8 - half, 8 + r - thick, 8 - thick / 2 + e, 8 + half, 8 + r, 8 + thick / 2 - e, m).turn("z", turn, 8, 8, 8).glow(light);
            s.box(8 - half, 8 - r, 8 - thick / 2 + e, 8 + half, 8 - r + thick, 8 + thick / 2 - e, m).turn("z", turn, 8, 8, 8).glow(light);
            s.box(8 + r - thick, 8 - half, 8 - thick / 2 + e, 8 + r, 8 + half, 8 + thick / 2 - e, m).turn("z", turn, 8, 8, 8).glow(light);
            s.box(8 - r, 8 - half, 8 - thick / 2 + e, 8 - r + thick, 8 + half, 8 + thick / 2 - e, m).turn("z", turn, 8, 8, 8).glow(light);
        }
        return s;
    }

    // ================================================================ the signs of the spawn

    private static void signs(Map<String, Sculpt> m) {
        // the smith's hammer
        Sculpt ham = new Sculpt();
        ham.box(7, -4, 7, 9, 12, 9, DARK).box(6.6, -5, 6.6, 9.4, -2.6, 9.4, GOLD).box(2, 11, 4.6, 14, 18, 11.4, STEEL).pair(0.6, 10.4, 4, 3.4, 18.6, 12, IRON).box(6.4, 10.6, 4.2, 9.6, 18.4, 11.8, GOLD);
        m.put("tw_hammer", ham);
        // a question mark, and crossed swords
        Sculpt q = new Sculpt();
        pixels(q, new String[]{".####.", "##..##", "....##", "...##.", "..##..", "......", "..##.."}, 2, 1, 7, 2, 2, flat(0x7ee36b), 15);
        m.put("tw_question", q);
        Sculpt sw = new Sculpt();
        for (int i = -1; i <= 1; i += 2) {
            double z = 8 + i * 0.7;
            sw.box(7, 0, z - 0.6, 9, 17, z + 0.6, IRON).turn("z", 45 * i, 8, 8, 8).box(4.6, -1.4, z - 0.8, 11.4, 0.4, z + 0.8, GOLD).turn("z", 45 * i, 8, 8, 8).box(7.2, -5, z - 0.7, 8.8, -1.4, z + 0.7, DARK).turn("z", 45 * i, 8, 8, 8)
                    .box(6.8, -6.6, z - 0.9, 9.2, -4.8, z + 0.9, gem(0xff3b3b)).turn("z", 45 * i, 8, 8, 8).glow(10);
        }
        m.put("tw_swords", sw);
        // the ring of the gate
        m.put("tw_gatering", ring(new Sculpt(), flat(0xff5a45), 15, 1.4, 15));
    }
}
