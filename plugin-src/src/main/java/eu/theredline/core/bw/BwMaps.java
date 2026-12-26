package eu.theredline.core.bw;

import org.bukkit.Material;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;

/**
 * The Redline maps of BedWars, block by block (no server needed, so tools/bw-check can draw and check them). A quarter of
 * the map is drawn once and turned round the middle, so every team has exactly the same way everywhere. Base coordinates
 * are local: x sideways, +z towards the middle, the team's colour is written '@'.
 */
final class BwMaps {
    static final int Y = 64, MIN = 18, MAX = 120, R = 90;

    enum Kind {
        CIRCUIT("Redline Circuit", "bw_circuit", Material.BLACK_CONCRETE, 4, 12300),
        TOYS("Toy Room", "bw_toys", Material.YELLOW_WOOL, 4, 6000),
        RIG("Oil Rig", "bw_rig", Material.CUT_COPPER, 4, 12500),
        BONES("Dragon Bones", "bw_bones", Material.BONE_BLOCK, 4, 12700),
        V8("V8 Engine", "bw_v8", Material.PISTON, 8, 6000),
        HARBOR("Sky Harbor", "bw_harbor", Material.OAK_BOAT, 8, 1000);

        final String name, world;
        final Material icon;
        final int teams;
        final long time;
        /** Bump to build the map again. */
        final int version = 1;

        Kind(String name, String world, Material icon, int teams, long time) {
            this.name = name;
            this.world = world;
            this.icon = icon;
            this.teams = teams;
            this.time = time;
        }
    }

    // ---------------------------------------------------------------- what comes out

    final Map<Long, String> plan = new HashMap<>();
    final List<BwLayout.Base> bases = new ArrayList<>();
    final List<int[]> diamonds = new ArrayList<>(), emeralds = new ArrayList<>();
    /** Launch pads: where they are and where they throw you. */
    final List<int[]> pads = new ArrayList<>();
    final int[] core = {0, Y + 1, 0};
    /** No building past this far from the middle. */
    int limit = 72;

    private final Random r;
    /** The quarter being drawn, the middle of what is drawn in it and whose it is. */
    private int q, ox, oz;
    private String dye = "white";

    private BwMaps(Kind k) {
        r = new Random(k.ordinal() * 31L + 5);
        switch (k) {
            case CIRCUIT -> circuit();
            case TOYS -> toys();
            case RIG -> rig();
            case BONES -> bones();
            case V8 -> v8();
            case HARBOR -> harbor();
        }
        connect();
    }

    static BwMaps of(Kind k) {
        return new BwMaps(k);
    }

    // ---------------------------------------------------------------- the canvas

    static long key(int x, int y, int z) {
        return ((long) (x + 30000) << 38) | ((long) (y + 2048) << 26) | (z + 30000);
    }

    static int x(long k) { return (int) (k >>> 38) - 30000; }
    static int y(long k) { return (int) ((k >>> 26) & 0xFFF) - 2048; }
    static int z(long k) { return (int) (k & 0x3FFFFFF) - 30000; }

    private int[] spot(int x, int y, int z) {
        int a = ox + x, b = oz + z;
        for (int i = 0; i < q; i++) {
            int t = a;
            a = -b;
            b = t;
        }
        return new int[]{a, y, b};
    }

    private void put(int x, int y, int z, String s) {
        if (s == null) return;
        int[] p = spot(x, y, z);
        if (Math.abs(p[0]) > R || Math.abs(p[2]) > R || y < MIN || y > MAX) return;
        long k = key(p[0], y, p[2]);
        if (s.equals("air")) plan.remove(k);
        else plan.put(k, turned(s.indexOf('@') < 0 ? s : s.replace("@", dye), q));
    }

    private static final List<String> SIDES = List.of("north", "east", "south", "west");

    /** A block's state turned by {@code q} quarters. */
    static String turned(String s, int q) {
        if (q == 0 || s.indexOf('[') < 0) return s;
        int f = s.indexOf("facing=");
        if (f >= 0) {
            int e = f + 7;
            while (e < s.length() && Character.isLetter(s.charAt(e))) e++;
            int d = SIDES.indexOf(s.substring(f + 7, e));
            if (d >= 0) s = s.substring(0, f + 7) + SIDES.get((d + q) % 4) + s.substring(e);
        }
        if (q % 2 == 1) s = s.contains("axis=x") ? s.replace("axis=x", "axis=z") : s.replace("axis=z", "axis=x");
        return s;
    }

    private void at(int quarter, int x, int z) {
        q = quarter;
        ox = x;
        oz = z;
    }

    private void free() {
        at(0, 0, 0);
        dye = "white";
    }

    private void team(int i) {
        dye = BwTeam.values()[i].wool().name().toLowerCase(Locale.ROOT).replace("_wool", "");
    }

    private void box(int x1, int y1, int z1, int x2, int y2, int z2, String s) {
        for (int x = Math.min(x1, x2); x <= Math.max(x1, x2); x++) for (int y = Math.min(y1, y2); y <= Math.max(y1, y2); y++) for (int z = Math.min(z1, z2); z <= Math.max(z1, z2); z++) put(x, y, z, s);
    }

    private interface Tile { String at(int x, int z, double d); }

    private void disc(double cx, double cz, double rad, int y, Tile t) {
        int n = (int) Math.ceil(rad) + 1;
        int ix = (int) Math.round(cx), iz = (int) Math.round(cz);
        for (int x = -n; x <= n; x++) for (int z = -n; z <= n; z++) {
            double d = Math.hypot(ix + x - cx, iz + z - cz);
            if (d <= rad) put(ix + x, y, iz + z, t.at(x, z, d));
        }
    }

    private void disc(double cx, double cz, double rad, int y, String s) {
        disc(cx, cz, rad, y, (x, z, d) -> s);
    }

    /** A ball stretched along each axis, only its shell. */
    private void ball(double cx, double cy, double cz, double rx, double ry, double rz, Shell s) {
        int nx = (int) Math.ceil(rx), ny = (int) Math.ceil(ry), nz = (int) Math.ceil(rz);
        for (int x = -nx; x <= nx; x++) for (int y = -ny; y <= ny; y++) for (int z = -nz; z <= nz; z++) {
            if (round(x, y, z, rx, ry, rz) > 1) continue;
            boolean in = true;
            for (int[] o : new int[][]{{1, 0, 0}, {-1, 0, 0}, {0, 1, 0}, {0, -1, 0}, {0, 0, 1}, {0, 0, -1}}) in &= round(x + o[0], y + o[1], z + o[2], rx, ry, rz) <= 1;
            if (!in) put((int) Math.round(cx + x), (int) Math.round(cy + y), (int) Math.round(cz + z), s.at(x, y, z));
        }
    }

    private interface Shell { String at(int x, int y, int z); }

    private static double round(double x, double y, double z, double rx, double ry, double rz) {
        return x * x / (rx * rx) + y * y / (ry * ry) + z * z / (rz * rz);
    }

    private String pick(String... a) {
        return a[r.nextInt(a.length)];
    }

    private static double noise(double x, double z, double scale) {
        double px = x / scale, pz = z / scale;
        int ix = (int) Math.floor(px), iz = (int) Math.floor(pz);
        double fx = px - ix, fz = pz - iz;
        fx = fx * fx * (3 - 2 * fx);
        fz = fz * fz * (3 - 2 * fz);
        double a = hash(ix, iz), b = hash(ix + 1, iz), c = hash(ix, iz + 1), d = hash(ix + 1, iz + 1);
        return a + (b - a) * fx + (c - a) * fz + (a - b - c + d) * fx * fz;
    }

    private static double hash(int x, int z) {
        long h = x * 374761393L + z * 668265263L;
        h = (h ^ (h >>> 13)) * 1274126177L;
        return ((h ^ (h >>> 16)) & 0xFFFFFF) / (double) 0xFFFFFF;
    }

    /** Fences, walls, bars and panes hold on to what is next to them (blocks are laid without the game working it out). */
    private void connect() {
        Map<Long, String> done = new HashMap<>();
        plan.forEach((k, s) -> {
            if (s.indexOf('[') >= 0) return;
            boolean wall = s.endsWith("_wall"), thin = s.endsWith("_fence") || s.endsWith("_pane") || s.equals("iron_bars");
            if (!wall && !thin) return;
            StringBuilder b = new StringBuilder(s).append('[');
            int[][] o = {{0, -1}, {1, 0}, {0, 1}, {-1, 0}};
            for (int i = 0; i < 4; i++) {
                String n = plan.get(key(x(k) + o[i][0], y(k), z(k) + o[i][1]));
                boolean on = n != null && (n.endsWith("_wall") || n.endsWith("_fence") || n.endsWith("_pane") || n.equals("iron_bars") || full(n));
                b.append(SIDES.get(i)).append('=').append(wall ? on ? "low" : "none" : String.valueOf(on)).append(i < 3 ? "," : "");
            }
            done.put(k, b.append(wall ? ",up=true]" : "]").toString());
        });
        plan.putAll(done);
    }

    private static final String[] SMALL = {"slab", "stairs", "fence", "wall", "pane", "bars", "lantern", "torch", "carpet", "candle", "rod", "chain", "button", "plate", "ladder", "leaves", "snow[", "head", "trapdoor", "cluster", "bud", "petals",
            "water", "roots", "fungus", "sprouts", "campfire", "_bed", "chest", "grass[", "short_grass", "flower", "tulip", "daisy", "vine", "sign", "glass"};

    /** A whole block one can stand on and lean on. */
    static boolean full(String s) {
        if (s == null || s.equals("sea_lantern")) return s != null;
        for (String k : SMALL) if (s.contains(k)) return false;
        return true;
    }

    // ---------------------------------------------------------------- what every map has

    /** A team's base; everything local, the bed's head first. The floor under all of it must be there. */
    private void base(int bedX, int bedZ, int spawnZ, int genZ, int shopX, int shopZ) {
        bases.add(new BwLayout.Base(spot(bedX, Y + 1, bedZ - 1), spot(bedX, Y + 1, bedZ), spot(0, Y + 1, spawnZ), spot(0, Y + 1, genZ), spot(shopX, Y + 1, shopZ), spot(-shopX, Y + 1, shopZ)));
        for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++) put(x, Y, genZ + z, x == 0 && z == 0 ? "iron_block" : "polished_andesite");
    }

    private void chests(int x, int z) {
        put(x, Y + 1, z, "chest[facing=south]");
        put(-x, Y + 1, z, "ender_chest[facing=south]");
    }

    private void gem(List<int[]> to, int x, int z) {
        to.add(spot(x, Y + 1, z));
        for (int a = -1; a <= 1; a++) for (int b = -1; b <= 1; b++) put(x + a, Y, z + b, a == 0 && b == 0 ? to == diamonds ? "diamond_block" : "emerald_block" : "polished_diorite");
    }

    /** A pad of 2 x 2 blocks at x/z..x+1/z+1 that throws you to tx/tz. */
    private void pad(int x, int z, int tx, int ty, int tz) {
        int[] a = spot(x, Y + 1, z), b = spot(tx, ty, tz);
        pads.add(new int[]{a[0], a[1], a[2], b[0], b[1], b[2]});
        for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) put(x + dx, Y, z + dz, dx == 0 && dz == 0 ? "sea_lantern" : "red_concrete");
    }

    // letters, 3 x 5
    private static final Map<Character, String> FONT = Map.ofEntries(Map.entry('R', "##.#.###.#.##.#"), Map.entry('E', "####..##.#..###"), Map.entry('D', "##.#.##.##.###."), Map.entry('L', "#..#..#..#..###"),
            Map.entry('I', "###.#..#..#.###"), Map.entry('N', "##.#.##.##.##.#"), Map.entry('A', ".#.#.#####.##.#"), Map.entry('B', "##.#.###.#.###."), Map.entry('C', ".###..#..#...##"),
            Map.entry('1', ".#.##..#..#.###"), Map.entry('2', "##...#.#.#..###"), Map.entry('3', "##...#.#...###."), Map.entry('4', "#.##.####..#..#"), Map.entry('5', "####..##...###."),
            Map.entry('6', ".###..####.####"), Map.entry('7', "###..#.#..#..#."), Map.entry('8', "####.#####.####"));

    /** Writes on a wall that looks to +z (or -z with {@code back}); x is the middle, y the lowest row, {@code k} blocks to a dot. */
    private void write(String text, int cx, int y, int z, int k, boolean back, String s) {
        int w = (text.length() * 4 - 1) * k;
        for (int i = 0; i < text.length(); i++) {
            String f = FONT.get(text.charAt(i));
            for (int row = 0; row < 5; row++) for (int col = 0; col < 3; col++) {
                if (f.charAt(row * 3 + col) != '#') continue;
                for (int a = 0; a < k; a++) for (int b = 0; b < k; b++) {
                    int dx = -w / 2 + (i * 4 + col) * k + a;
                    put(cx + (back ? -dx : dx), y + (4 - row) * k + b, z, s);
                }
            }
        }
    }

    // ================================================================ Redline Circuit: pit boxes round a giant rev counter

    private void circuit() {
        for (int i = 0; i < 4; i++) {
            at(i, 0, -52);
            team(i);
            pitBox();
            at(i, 0, 0);
            corner();
        }
        free();
        // the middle: a rev counter to stand on
        for (int k = 1; k <= 11; k++) {
            int kk = k;
            disc(0, 0, k <= 2 ? 15.4 : 15.4 - (k - 2) * 1.25, Y - k, (x, z, d) -> kk == 2 && d > 14.4 ? "sea_lantern" : (kk % 3 == 0) ? "polished_deepslate" : "gray_concrete");
        }
        disc(0, 0, 15.4, Y, (x, z, d) -> {
            // the scale runs clockwise from the bottom left round to the bottom right; 0 = its start, 1 = its end
            double a = Math.toDegrees(Math.atan2(x, -z)), s = (a + 135) / 270;
            boolean scale = s >= -0.01 && s <= 1.01;
            if (d > 14.2) return Math.floorMod((int) Math.floor((a + 180) / 11.25), 2) == 0 ? "red_concrete" : "white_concrete";
            if (d > 11.6 && scale) {
                double tick = s * 8 - Math.rint(s * 8);
                if (Math.abs(tick) < 0.12) return "white_concrete";
                if (d > 12.8) return s > 0.74 ? "red_concrete" : s > 0.6 ? "orange_concrete" : "light_gray_concrete";
            }
            return d < 2.3 ? "polished_deepslate" : "black_concrete";
        });
        for (int n = 1; n <= 8; n++) {
            double a = Math.toRadians(-135 + 270 * (n - 0.5) / 8);
            int cx = (int) Math.round(Math.sin(a) * 9.3), cz = (int) Math.round(-Math.cos(a) * 9.3);
            String f = FONT.get((char) ('0' + n));
            for (int row = 0; row < 5; row++) for (int col = 0; col < 3; col++) if (f.charAt(row * 3 + col) == '#') put(cx + col - 1, Y, cz + row - 2, n > 6 ? "red_concrete" : "white_concrete");
        }
        // the needle stands in the red
        for (double d = 2; d < 7; d += 0.4) {
            double a = Math.toRadians(88);
            put((int) Math.round(Math.sin(a) * d), Y, (int) Math.round(-Math.cos(a) * d), "red_concrete");
            if (d < 5) put((int) Math.round(Math.sin(a) * d), Y, (int) Math.round(-Math.cos(a) * d) + 1, "red_concrete");
        }
        put(0, Y, 0, "sea_lantern");
        for (int i = 0; i < 4; i++) {
            at(i, 0, 0);
            gem(emeralds, 9, -9);
            // walls of tyres to hide behind
            for (int x = -2; x <= 2; x++) for (int h = 1; h <= (Math.abs(x) == 2 ? 1 : 2); h++) put(x, Y + h, -6, (x + h) % 2 == 0 ? "black_wool" : "white_wool");
        }
        free();
        // the gantry over the start line
        for (int s : new int[]{-15, 15}) for (int y = Y - 4; y <= Y + 16; y++) for (int z = -1; z <= 1; z++) put(s, y, z, y % 4 == 0 ? "red_concrete" : z == 0 ? "polished_deepslate" : "gray_concrete");
        box(-15, Y + 10, 0, 15, Y + 16, 0, "white_concrete");
        box(-15, Y + 9, -1, 15, Y + 9, 1, "gray_concrete");
        box(-15, Y + 17, -1, 15, Y + 17, 1, "gray_concrete");
        write("REDLINE", 0, Y + 11, 1, 1, false, "red_concrete");
        write("REDLINE", 0, Y + 11, -1, 1, true, "red_concrete");
        for (int x = -6; x <= 6; x += 3) for (int z = -1; z <= 1; z += 2) put(x, Y + 8, z, "redstone_lamp[lit=true]");
        // round it: the rest of the track climbs and falls, stands full of people in the corners
        for (double a = 0; a < Math.PI * 2; a += 0.006) {
            if (Math.abs(Math.sin(a * 2)) > 0.69) continue;
            int y = (int) Math.round(Y - 8 + 10 * Math.sin(a * 4));
            for (int w = 0; w <= 8; w++) {
                int x = (int) Math.round(Math.cos(a) * (78 + w)), z = (int) Math.round(Math.sin(a) * (78 + w));
                put(x, y, z, w == 0 || w == 8 ? Math.floorMod((int) (a * 40), 2) == 0 ? "red_concrete" : "white_concrete" : w == 4 && Math.floorMod((int) (a * 26), 2) == 0 ? "white_concrete" : "gray_concrete");
                if (w > 1 && w < 7) put(x, y - 1, z, "polished_deepslate");
            }
        }
        for (int i = 0; i < 4; i++) {
            at(i, 61, -61);
            for (int s = 0; s < 9; s++) for (int a = -10; a <= 10; a++) {
                int x = s + a, z = -s + a;
                for (int e = 0; e <= 1; e++) {
                    put(x + e, Y - 6 + s, z, "light_gray_concrete");
                    put(x + e, Y - 7 + s, z, "gray_concrete");
                    if (s % 2 == 1 && r.nextInt(4) != 0) put(x + e, Y - 5 + s, z, pick("red", "white", "blue", "yellow", "orange", "lime", "black") + "_wool");
                }
            }
        }
    }

    private void pitBox() {
        for (int x = -9; x <= 9; x++) for (int z = -11; z <= 9; z++) {
            int cut = Math.abs(x) + Math.max(Math.abs(z + 1) - 1, 0);
            if (cut > 16) continue;
            boolean rim = Math.abs(x) == 9 || z == 9 || z == -11 || cut == 16;
            put(x, Y, z, rim ? Math.floorMod(x + z, 4) < 2 ? "red_concrete" : "white_concrete" : z >= -10 && z <= -4 && Math.abs(x) <= 6 ? Math.floorMod(x, 2) == Math.floorMod(z, 2) ? "light_gray_concrete" : "white_concrete" : z == 8 ? "white_concrete" : "gray_concrete");
            put(x, Y - 1, z, rim ? "polished_deepslate" : "smooth_stone");
            for (int k = 2; k <= 8; k++) if (Math.abs(x) <= 10 - k && z >= -12 + k && z <= 10 - k) put(x, Y - k, z, k == 3 ? "@_concrete" : k % 2 == 0 ? "polished_deepslate" : "gray_concrete");
        }
        // the garage with the bed inside: open at the front, a window on each side
        for (int y = 1; y <= 5; y++) {
            for (int x = -6; x <= 6; x++) put(x, Y + y, -11, y == 4 ? "@_concrete" : "white_concrete");
            for (int s : new int[]{-6, 6}) for (int z = -10; z <= -5; z++) put(s, Y + y, z, y == 4 ? "@_concrete" : (y == 2 || y == 3 || y == 1) && z >= -8 && z <= -7 ? "air" : "white_concrete");
        }
        for (int x = -7; x <= 7; x++) for (int z = -12; z <= -4; z++) put(x, Y + 6, z, Math.abs(x) == 7 || z == -4 || z == -12 ? "white_concrete" : Math.abs(x) == 3 && z == -7 ? "sea_lantern" : "@_concrete");
        for (int x = -6; x <= 6; x++) put(x, Y + 7, -4, Math.floorMod(x, 2) == 0 ? "black_concrete" : "white_concrete");
        base(0, -7, 0, 5, 6, 1);
        chests(4, -10);
        // awnings over the two keepers
        for (int s : new int[]{-1, 1}) {
            for (int z = 0; z <= 2; z++) for (int x = 6; x <= 8; x++) put(s * x, Y + 4, z, z == 1 ? "white_wool" : "@_wool");
            for (int z = 0; z <= 2; z += 2) for (int y = 1; y <= 3; y++) put(s * 8, Y + y, z, "iron_bars");
            put(s * 6, Y, 1, "@_concrete");
            // tyres
            put(s * 7, Y + 1, 6, "black_wool");
            put(s * 7, Y + 2, 6, "black_wool");
            put(s * 8, Y + 1, 5, "black_wool");
            put(s * 8, Y + 1, -3, "oak_fence");
            put(s * 8, Y + 2, -3, "oak_fence");
            put(s * 8, Y + 3, -3, "lantern[hanging=false]");
        }
    }

    /** A piece of the track with a diamond generator on it. */
    private void corner() {
        for (int x = 14; x <= 50; x++) for (int z = -50; z <= -14; z++) {
            double d = Math.hypot(x, z), a = Math.toDegrees(Math.atan2(-z, x)) - 45;
            if (d < 39.5 || d > 52.5 || Math.abs(a) > 9.5) continue;
            boolean kerb = d < 40.8 || d > 51.2;
            put(x, Y, z, kerb ? Math.floorMod((int) Math.floor((a + 45) / 2.3), 2) == 0 ? "red_concrete" : "white_concrete" : Math.abs(d - 49) < 0.5 && Math.floorMod((int) Math.floor((a + 45) / 3), 2) == 0 ? "white_concrete" : "gray_concrete");
            put(x, Y - 1, z, "polished_deepslate");
            double in = Math.min(Math.min(d - 39.5, 52.5 - d), (9.5 - Math.abs(a)) * 0.8);
            for (int k = 2; k <= 6; k++) if (in > (k - 1) * 0.95) put(x, Y - k, z, k % 2 == 0 ? "gray_concrete" : "polished_deepslate");
        }
        gem(diamonds, 33, -33);
        pad(29, -29, 6, Y + 1, -9);
        // tyre walls at both ends, a lamp outside
        for (int[] o : new int[][]{{38, -30}, {37, -29}, {30, -38}, {29, -37}}) for (int h = 1; h <= 2; h++) put(o[0], Y + h, o[1], h == 1 ? "black_wool" : "white_wool");
        for (int h = 1; h <= 4; h++) put(36, Y + h, -36, h == 4 ? "sea_lantern" : "iron_bars");
    }

    // ================================================================ Toy Room: a child's bedroom, the bed in the middle is the biggest of them all

    private void toys() {
        room();
        for (int i = 0; i < 4; i++) {
            at(i, 0, -52);
            team(i);
            toyBase(i);
            at(i, 33, -33);
            books(i);
        }
        free();
        bigBed();
        for (int sx : new int[]{-1, 1}) for (int sz : new int[]{-1, 1}) gem(emeralds, 8 * sx, 6 * sz);
    }

    private void toyBase(int i) {
        // foam mats on a building plate
        for (int x = -9; x <= 9; x++) for (int z = -9; z <= 9; z++) {
            int tile = Math.floorMod(Math.floorDiv(x + 9, 3) + Math.floorDiv(z + 9, 3), 2);
            put(x, Y, z, Math.abs(x) == 9 || Math.abs(z) == 9 ? "@_concrete" : tile == 0 ? "@_wool" : "white_wool");
            put(x, Y - 1, z, "@_concrete");
            // rows of studs under the plate
            if (Math.abs(x) <= 8 && Math.abs(z) <= 8 && Math.floorMod(x, 3) != 1 && Math.floorMod(z, 3) != 1) put(x, Y - 2, z, "@_terracotta");
        }
        // it stands on two big letter blocks
        cube(0, Y - 14, 0, 5, new String[]{"yellow", "lime", "orange", "light_blue"}[i], "ABCD".charAt(i));
        cube(2, Y - 25, -1, 5, new String[]{"light_blue", "orange", "magenta", "yellow"}[i], "DABC".charAt(i));
        // a castle of blocks over the bed
        String[] c = {"red", "yellow", "light_blue", "lime", "orange", "magenta"};
        for (int s : new int[]{-1, 1}) {
            for (int k = 0; k < 2; k++) box(s * 5, Y + 1 + k * 2, -8, s * 4, Y + 2 + k * 2, -7, c[(i + k + (s + 1)) % 6] + "_concrete");
            box(s * 5, Y + 1, -5, s * 4, Y + 2, -4, c[(i + 3 + s + 1) % 6] + "_concrete");
            put(s * 5, Y + 3, -5, c[(i + 2) % 6] + "_concrete");
        }
        box(-5, Y + 5, -8, 5, Y + 6, -6, "@_concrete");
        box(-3, Y + 7, -8, 3, Y + 7, -6, "white_concrete");
        box(-1, Y + 8, -8, 1, Y + 8, -6, "@_concrete");
        put(0, Y + 9, -7, "yellow_concrete");
        for (int x = -3; x <= 3; x++) if (Math.abs(x) > 1) for (int y = 1; y <= 2; y++) put(x, Y + y, -8, "white_concrete");
        // a pencil and a crayon stuck in the corners
        pencil(-8, -8, 11, "yellow_concrete");
        pencil(7, -8, 8, "@_concrete");
        // a rubber duck
        box(6, Y + 1, 6, 8, Y + 2, 8, "yellow_wool");
        box(6, Y + 3, 6, 7, Y + 4, 7, "yellow_wool");
        put(6, Y + 3, 5, "orange_concrete");
        put(7, Y + 4, 7, "black_concrete");
        // and a pile of blocks
        box(-8, Y + 1, 7, -7, Y + 2, 8, "lime_concrete");
        box(-6, Y + 1, 7, -6, Y + 1, 8, "orange_concrete");
        put(-7, Y + 3, 7, "red_concrete");
        base(0, -5, 0, 5, 6, 1);
        for (int s : new int[]{-1, 1}) {
            box(s * 8, Y + 1, 0, s * 8, Y + 3, 2, s > 0 ? "yellow_concrete" : "light_blue_concrete");
            box(s * 6, Y + 4, 0, s * 8, Y + 4, 2, "@_concrete");
        }
        chests(7, -4);
    }

    private void cube(int cx, int y, int cz, int n, String colour, char letter) {
        for (int x = -n; x <= n; x++) for (int h = 0; h <= 2 * n; h++) for (int z = -n; z <= n; z++) {
            int out = (Math.abs(x) == n ? 1 : 0) + (h == 0 || h == 2 * n ? 1 : 0) + (Math.abs(z) == n ? 1 : 0);
            if (out > 0) put(cx + x, y + h, cz + z, out > 1 ? colour + "_concrete" : "white_concrete");
        }
        String f = FONT.get(letter);
        for (int row = 0; row < 5; row++) for (int col = 0; col < 3; col++) if (f.charAt(row * 3 + col) == '#') for (int s : new int[]{-1, 1}) {
            put(cx + s * (col - 1), y + n + 2 - row, cz + s * n, colour + "_concrete");
            put(cx + s * n, y + n + 2 - row, cz - s * (col - 1), colour + "_concrete");
        }
    }

    private void pencil(int x, int z, int h, String s) {
        box(x, Y + 1, z, x + 1, Y + h, z + 1, s);
        box(x, Y + h + 1, z, x + 1, Y + h + 1, z + 1, "birch_planks");
        put(x, Y + h + 2, z, "black_concrete");
    }

    private void books(int i) {
        String[] c = {"red", "blue", "green", "purple", "orange", "cyan", "brown", "magenta"};
        for (int b = 0; b < 5; b++) {
            // the lower books are never wider than the top one: no ledges to get stuck on
            int y = Y - 4 * b, dx = 0, dz = 0, w = b == 0 ? 6 : 6 - b % 2, l = b == 0 ? 6 : 6 - (b + 1) % 2;
            String cover = c[(i * 3 + b * 2) % 8] + "_concrete";
            for (int x = -w; x <= w; x++) for (int z = -l; z <= l; z++) {
                boolean line = b == 0 && (Math.abs(x) == w - 1 && Math.abs(z) < l || Math.abs(z) == l - 1 && Math.abs(x) < w);
                put(x + dx, y, z + dz, line ? "yellow_concrete" : cover);
                put(x + dx, y - 3, z + dz, cover);
                if (x == w) box(x + dx, y - 2, z + dz, x + dx, y - 1, z + dz, cover);
                else if (Math.abs(z) < l && x > -w && (x == 1 - w || Math.abs(z) == l - 1)) {
                    put(x + dx, y - 1, z + dz, "smooth_quartz");
                    put(x + dx, y - 2, z + dz, "white_concrete");
                }
            }
        }
        gem(diamonds, 0, 0);
        int[] to = new int[][]{{11, -4}, {11, 4}, {-11, 4}, {-11, -4}}[i];
        pad(-4, 4, 0, 0, 0);
        int[] p = pads.get(pads.size() - 1);
        p[3] = to[0];
        p[4] = Y + 1;
        p[5] = to[1];
        // a cup of pencils
        box(3, Y + 1, -5, 5, Y + 3, -3, "light_blue_concrete");
        box(3, Y + 2, -5, 5, Y + 2, -3, "white_concrete");
        for (int[] o : new int[][]{{3, -5}, {5, -4}, {4, -3}}) {
            String s = pick("red", "lime", "orange", "purple") + "_concrete";
            box(o[0], Y + 4, o[1], o[0], Y + 6, o[1], s);
            put(o[0], Y + 7, o[1], "birch_planks");
        }
        box(-5, Y + 1, -5, -4, Y + 2, -4, pick("red", "yellow") + "_concrete");
        box(4, Y + 1, 4, 5, Y + 2, 5, pick("lime", "magenta") + "_concrete");
    }

    private void bigBed() {
        for (int x = -13; x <= 13; x++) for (int z = -15; z <= 15; z++) {
            int patch = Math.floorMod(Math.floorDiv(x + 13, 3) * 2 + Math.floorDiv(z + 15, 3), 5);
            put(x, Y, z, z < -6 ? "white_wool" : z == -6 ? "white_concrete" : patch == 0 ? "white_wool" : patch == 1 ? "red_wool" : patch == 2 ? "orange_wool" : patch == 3 ? "red_wool" : "yellow_wool");
            put(x, Y - 1, z, "white_wool");
            put(x, Y - 2, z, "white_concrete");
            put(x, Y - 3, z, "spruce_planks");
        }
        // the blanket hangs down both sides
        for (int s : new int[]{-1, 1}) for (int z = -16; z <= 16; z++) for (int y = 0; y <= 4; y++)
            put(s * 14, Y - y, z, z > -7 && y < 4 - (Math.floorMod(z, 4) == 0 ? 1 : 0) ? Math.floorMod(Math.floorDiv(z + 15, 3), 2) == 0 ? "red_wool" : "orange_wool" : y >= 2 ? "dark_oak_planks" : z < -6 ? "white_wool" : null);
        // the ends: a high one with a gate in it and a low one
        for (int x = -14; x <= 14; x++) {
            boolean gate = Math.abs(x) <= 3;
            int high = 7 + (int) Math.round(2.5 * Math.cos(x / 14.0 * Math.PI / 2));
            for (int y = -5; y <= high; y++) if (!gate || y < 1 || y > 4) put(x, Y + y, -16, y == high ? "dark_oak_planks" : Math.floorMod(x, 4) == 0 ? "dark_oak_planks" : "spruce_planks");
            for (int y = -5; y <= 3; y++) if (!gate || y < 1) put(x, Y + y, 16, y == 3 ? "dark_oak_planks" : Math.floorMod(x, 4) == 0 ? "dark_oak_planks" : "spruce_planks");
        }
        for (int s : new int[]{-1, 1}) for (int z : new int[]{-17, 16}) {
            box(s * 14, MIN + 3, z, s * 15, Y + (z < 0 ? 9 : 5), z + 1, "dark_oak_log[axis=y]");
            box(s * 14, Y + (z < 0 ? 10 : 6), z, s * 15, Y + (z < 0 ? 11 : 7), z + 1, "gold_block");
        }
        // two pillows and a rolled up edge
        for (int s : new int[]{-1, 1}) {
            for (int x = 3; x <= 11; x++) for (int z = -14; z <= -9; z++) {
                boolean edge = x == 3 || x == 11 || z == -14 || z == -9, corner = (x == 3 || x == 11) && (z == -14 || z == -9);
                if (!corner) put(s * x, Y + 1, z, s < 0 ? "light_blue_wool" : "pink_wool");
                if (!edge) put(s * x, Y + 2, z, s < 0 ? "white_wool" : "white_wool");
            }
        }
        // a ball and a car to hide behind
        ball(-8, Y + 3, 12, 2.6, 2.6, 2.6, (x, y, z) -> Math.floorMod((int) Math.floor((Math.atan2(z, x) + Math.PI) * 3 / Math.PI), 2) == 0 ? "red_concrete" : "white_concrete");
        box(5, Y + 1, 11, 11, Y + 2, 13, "blue_concrete");
        box(7, Y + 3, 11, 9, Y + 3, 13, "light_blue_concrete");
        for (int x : new int[]{6, 10}) for (int z : new int[]{10, 14}) put(x, Y + 1, z, "black_concrete");
        for (int s : new int[]{-1, 1}) {
            box(s * 5, Y + 1, 0, s * 5, Y + 2, 1, s < 0 ? "lime_concrete" : "magenta_concrete");
            put(s * 5, Y + 1, -1, "yellow_concrete");
        }
        put(0, Y, 0, "sea_lantern");
    }

    private void room() {
        for (int x = -R; x <= R; x++) for (int z = -R; z <= R; z++) {
            double d = Math.hypot(x, z);
            put(x, MIN, z, d < 44 ? d > 41 ? "white_wool" : d > 33 ? "blue_wool" : d > 30 ? "yellow_wool" : d > 18 ? "red_wool" : d > 15 ? "white_wool" : "blue_wool"
                    : Math.floorMod(x, 6) == 0 || Math.floorMod(z + Math.floorDiv(x, 6) * 11, 24) == 0 ? "spruce_planks" : "oak_planks");
        }
        for (int i = 0; i < 4; i++) {
            at(i, 0, 0);
            for (int a = -R; a < R; a++) for (int y = MIN + 1; y <= 112; y++) {
                boolean window = i % 2 == 1 && Math.abs(a) < 34 && y > 46 && y < 100, frame = window && (Math.abs(a) > 31 || y < 49 || y > 97 || Math.abs(a) < 2 || Math.abs(y - 73) < 2);
                if (window && !frame) continue;
                put(a, y, -R, frame || y < MIN + 6 ? "white_concrete" : y == 112 ? "white_concrete" : Math.floorMod(a, 12) < 6 ? "light_blue_concrete" : (Math.floorMod(a, 12) == 8 || Math.floorMod(a, 12) == 9) && Math.floorMod(y, 10) < 2 ? "yellow_concrete" : "white_terracotta");
            }
        }
        free();
        write("REDLINE", 0, 78, 1 - R, 4, false, "red_concrete");
        write("REDLINE", 0, 78, R - 1, 4, true, "red_concrete");
        // toys left lying on the floor
        ball(-62, MIN + 13, 60, 12, 12, 12, (x, y, z) -> new String[]{"red", "white", "blue", "yellow"}[Math.floorMod((int) Math.floor((Math.atan2(z, x) + Math.PI) * 4 / Math.PI), 4)] + "_concrete");
        cube(62, MIN + 1, 62, 9, "orange", 'R');
        cube(70, MIN + 1, 38, 6, "lime", 'E');
        cube(-64, MIN + 1, -62, 9, "light_blue", 'D');
        cube(62, MIN + 1, -66, 8, "red", 'L');
        cube(62, MIN + 17, -66, 4, "yellow", 'I');
    }

    // ================================================================ Oil Rig: steel decks over a black sea

    private void rig() {
        for (int x = -R; x <= R; x++) for (int z = -R; z <= R; z++) {
            put(x, 21, z, "black_concrete");
            put(x, 22, z, "water");
        }
        for (int i = 0; i < 4; i++) {
            at(i, 0, -52);
            team(i);
            deck();
            at(i, 0, 0);
            tank();
        }
        free();
        // the middle deck
        for (int x = -15; x <= 15; x++) for (int z = -15; z <= 15; z++) {
            int cut = Math.abs(x) + Math.abs(z);
            if (cut > 24) continue;
            boolean rim = Math.abs(x) == 15 || Math.abs(z) == 15 || cut == 24;
            put(x, Y, z, rim ? Math.floorMod(x + z, 4) < 2 ? "yellow_concrete" : "black_concrete" : Math.floorMod(x, 5) == 0 || Math.floorMod(z, 5) == 0 ? "polished_andesite" : "smooth_stone");
            put(x, Y - 1, z, "gray_concrete");
            if (Math.floorMod(x, 5) == 0 || Math.floorMod(z, 5) == 0) put(x, Y - 2, z, "iron_block");
        }
        for (int i = 0; i < 4; i++) {
            at(i, 0, 0);
            leg(10, -10, 2);
            gem(emeralds, 10, -9);
            // the derrick: four legs leaning together, braces between them
            for (int h = 1; h <= 34; h++) {
                int a = (int) Math.round(6 - h * 0.13), b = (int) Math.round(6 - (h - 1) * 0.13);
                put(a, Y + h, -a, h % 8 < 4 ? "red_concrete" : "white_concrete");
                if (a != b) put(b, Y + h, -b, "white_concrete");
                if (h > 6 && h % 7 == 0) for (int x = -a; x <= a; x++) put(x, Y + h, -a, "iron_block");
                if (h > 7) {
                    int in = h % 7, x = -a + (int) Math.round(in / 7.0 * 2 * a);
                    put(x, Y + h, -a, "iron_bars");
                    put(-x, Y + h, -a, "iron_bars");
                }
            }
            // a walkway round it, up a ladder from the deck
            for (int x = -7; x <= 7; x++) for (int z = -7; z <= -5; z++) if (x < 5 || z <= -5) put(x, Y + 9, z, Math.floorMod(x + z, 2) == 0 ? "smooth_stone" : "polished_andesite");
            // valves and pipes to hide behind
            for (int x = -3; x <= 3; x++) {
                put(x, Y + 1, -11, "waxed_cut_copper");
                if (Math.abs(x) == 3) for (int y = 2; y <= 3; y++) put(x, Y + y, -11, "waxed_copper_block");
                else if (x != 0) put(x, Y + 2, -11, "waxed_cut_copper_slab[type=bottom]");
            }
            put(0, Y + 2, -11, "red_concrete");
        }
        for (int s : new int[]{-1, 1}) for (int h = 1; h <= 9; h++) {
            put(s * 8, Y + h, 0, "gray_concrete");
            put(s * 7, Y + h, 0, "ladder[facing=" + (s > 0 ? "west" : "east") + "]");
        }
        free();
        for (int h = 35; h <= 41; h++) disc(0, 0, h < 38 ? 1.5 : 1.1, Y + h, h < 36 ? "polished_deepslate" : h < 39 ? "shroomlight" : "orange_stained_glass");
        for (int y = 23; y < Y; y++) disc(0, 0, 1.5, y, y % 6 == 0 ? "iron_block" : "polished_basalt[axis=y]");
        put(0, Y, 0, "sea_lantern");
        // two tankers wait in the distance
        for (int i = 0; i < 2; i++) {
            at(i * 2, 64, -40);
            for (int z = -26; z <= 26; z++) {
                int w = z > 16 ? 7 - (z - 16) * 7 / 10 : 7;
                for (int x = -w; x <= w; x++) for (int y = 22; y <= 30; y++) if (Math.abs(x) == w || y == 29 || z == -26) put(x, y, z, y < 25 ? "red_concrete" : y == 29 ? "gray_concrete" : y == 30 ? "white_concrete" : "black_concrete");
            }
            for (int y = 30; y <= 37; y++) for (int x = -5; x <= 5; x++) for (int z = -25; z <= -18; z++) if (Math.abs(x) == 5 || z == -25 || z == -18 || y == 37) put(x, y, z, y % 3 == 2 && Math.floorMod(x + z, 2) == 0 ? "ochre_froglight" : "white_concrete");
            for (int k = 0; k < 4; k++) disc(0, -10 + k * 8, 3, 30, "orange_concrete");
        }
        free();
    }

    private void leg(int x, int z, int w) {
        for (int y = 22; y < Y - 1; y++) box(x, y, z, x + w, y, z - w, y % 12 < 2 ? "orange_concrete" : "gray_concrete");
    }

    private void deck() {
        for (int x = -10; x <= 10; x++) for (int z = -11; z <= 10; z++) {
            int cut = Math.abs(x) + Math.abs(z);
            if (cut > 15) continue;
            boolean rim = Math.abs(x) == 10 || Math.abs(z) >= 10 && (z == 10 || z == -11) || cut == 15;
            put(x, Y, z, rim ? Math.floorMod(x + z, 4) < 2 ? "yellow_concrete" : "black_concrete" : Math.floorMod(x, 4) == 0 || Math.floorMod(z, 4) == 0 ? "polished_andesite" : "smooth_stone");
            put(x, Y - 1, z, "gray_concrete");
            if (Math.floorMod(x, 4) == 0 || Math.floorMod(z, 4) == 0) put(x, Y - 2, z, "iron_block");
        }
        for (int sx : new int[]{-1, 1}) for (int sz : new int[]{-1, 1}) {
            for (int y = 22; y < Y - 1; y++) box(sx * 6, y, sz * 6, sx * 7, y, sz * 7, y % 12 < 2 ? "@_concrete" : "gray_concrete");
            for (int k = 0; k < 13; k++) {
                put(sx * (6 - k), Y - 8 - k, sz * 6, "iron_bars");
                put(sx * 6, Y - 8 - k, sz * (6 - k), "iron_bars");
            }
        }
        // the bed is in a container, another one lies across it
        for (int z = -10; z <= -4; z++) for (int y = 1; y <= 5; y++) for (int s : new int[]{-4, 4})
            put(s, Y + y, z, (z == -7 || z == -6) && y <= 3 ? "air" : Math.floorMod(z, 2) == 0 ? "@_concrete" : "@_terracotta");
        for (int x = -4; x <= 4; x++) {
            for (int y = 1; y <= 5; y++) if (Math.abs(x) + 10 <= 14 && Math.abs(x) >= 2 || y > 3) put(x, Y + y, -10, Math.floorMod(x, 2) == 0 ? "@_concrete" : "@_terracotta");
            for (int z = -10; z <= -4; z++) put(x, Y + 5, z, Math.abs(x) == 2 && z == -7 ? "sea_lantern" : "@_concrete");
        }
        for (int x = -8; x <= 3; x++) for (int y = 6; y <= 9; y++) for (int z = -9; z <= -5; z++)
            if (x == -8 || x == 3 || y == 9 || y == 6 || z == -9 || z == -5) put(x, Y + y, z, Math.floorMod(x, 2) == 0 ? "white_concrete" : "light_gray_concrete");
        // a crane
        for (int y = 1; y <= 15; y++) put(8, Y + y, -5, y % 5 == 0 ? "black_concrete" : "yellow_concrete");
        for (int z = -9; z <= 8; z++) put(8, Y + 15, z, z % 4 == 0 ? "black_concrete" : "yellow_concrete");
        box(8, Y + 13, -9, 8, Y + 14, -8, "gray_concrete");
        for (int y = 9; y <= 14; y++) put(8, Y + y, 7, "iron_bars");
        put(8, Y + 8, 7, "red_concrete");
        base(0, -6, 0, 5, 6, 1);
        chests(3, -9);
        for (int s : new int[]{-1, 1}) {
            for (int z = 0; z <= 2; z++) {
                put(s * 8, Y + 1, z, "barrel[facing=up]");
                put(s * 8, Y + 4, z, "@_concrete");
                put(s * 7, Y + 4, z, "@_concrete");
            }
            for (int y = 2; y <= 3; y++) put(s * 8, Y + y, 1, "iron_bars");
            put(s * 8, Y + 1, 6, "red_concrete");
            put(s * 8, Y + 2, 6, "light_gray_concrete");
            put(s * 5, Y + 1, 8, "waxed_copper_block");
            put(s * 9, Y + 1, -3, "iron_bars");
            put(s * 9, Y + 2, -3, "sea_lantern");
        }
    }

    /** A storage tank with a diamond generator on its lid. */
    private void tank() {
        int c = 33;
        for (int y = 22; y < Y; y++) {
            int yy = y;
            disc(c, -c, 6.6, y, (x, z, d) -> d < 5.6 && yy != Y - 1 ? null : yy > Y - 8 && yy < Y - 3 ? "orange_concrete" : yy % 9 == 0 ? "light_gray_concrete" : "white_concrete");
        }
        disc(c, -c, 7.4, Y, (x, z, d) -> d > 6.4 ? Math.floorMod(x + z, 4) < 2 ? "yellow_concrete" : "black_concrete" : Math.abs(x) == Math.abs(z) ? "polished_andesite" : "smooth_stone");
        gem(diamonds, c, -c);
        pad(c - 4, 4 - c, 5, Y + 1, -8);
        // a railing on the far side, a chimney on each flank
        for (int a = -30; a <= 120; a += 5) {
            double t = Math.toRadians(a - 45);
            put((int) Math.round(c + Math.cos(t - Math.PI / 4 + Math.PI / 4) * 6.9), Y + 1, (int) Math.round(-c + Math.sin(t) * 6.9), a % 60 == 0 ? "sea_lantern" : "iron_bars");
        }
        for (int[] o : new int[][]{{c - 4, -c - 3}, {c + 3, -c + 4}}) {
            box(o[0], Y + 1, o[1], o[0], Y + 3, o[1], "waxed_copper_block");
            put(o[0], Y + 4, o[1], "waxed_cut_copper_slab[type=bottom]");
        }
    }

    // ================================================================ Dragon Bones: islands under the ribs of something very big

    private String soil(int x, int z) {
        double n = noise(x, z, 4);
        return n > 0.7 ? "moss_block" : n < 0.25 ? "tuff" : "warped_nylium";
    }

    /** A rough island with a ragged underside. */
    private void rock(double rad, int depth, long seed) {
        int n = (int) rad + 3;
        for (int x = -n; x <= n; x++) for (int z = -n; z <= n; z++) {
            double a = Math.atan2(z, x), edge = rad + 0.9 * Math.sin(a * 5 + seed) + 0.6 * Math.sin(a * 9 + seed * 2), d = Math.hypot(x, z);
            if (d > edge) continue;
            put(x, Y, z, soil(x + (int) seed * 40, z));
            double t = 1 - d / edge;
            int deep = 2 + (int) Math.round(Math.pow(t, 0.7) * depth * (0.7 + 0.6 * noise(x + seed * 17, z, 3)));
            for (int k = 1; k <= deep; k++) put(x, Y - k, z, k == 1 ? "tuff" : k > deep - 2 && d < rad * 0.6 ? "blackstone" : noise(x + k, z - k, 3) > 0.66 ? "blackstone" : "deepslate");
            if (d > edge - 1.4 && r.nextInt(5) == 0) for (int k = deep + 1; k <= deep + 2 + r.nextInt(3); k++) put(x, Y - k, z, k == deep + 1 ? "shroomlight" : null);
        }
    }

    /** A bent bone through three points (a curve), thick at the start and thin at the end. */
    private void bone(double[] a, double[] b, double[] c, double thick, double thin) {
        for (double t = 0; t <= 1; t += 0.006) {
            double u = 1 - t, x = u * u * a[0] + 2 * u * t * b[0] + t * t * c[0], y = u * u * a[1] + 2 * u * t * b[1] + t * t * c[1], z = u * u * a[2] + 2 * u * t * b[2] + t * t * c[2], w = thick + (thin - thick) * t;
            int n = (int) Math.ceil(w);
            for (int dx = -n; dx <= n; dx++) for (int dy = -n; dy <= n; dy++) for (int dz = -n; dz <= n; dz++)
                if (dx * dx + dy * dy + dz * dz <= w * w) put((int) Math.round(x) + dx, (int) Math.round(y) + dy, (int) Math.round(z) + dz, "bone_block[axis=y]");
        }
    }

    private void mushroom(int x, int z, int h, int w) {
        for (int y = 1; y <= h; y++) put(x, Y + y, z, "warped_stem[axis=y]");
        for (int dx = -w; dx <= w; dx++) for (int dz = -w; dz <= w; dz++) {
            double d = Math.hypot(dx, dz);
            if (d > w + 0.3) continue;
            if (d > w - 1) put(x + dx, Y + h - 1, z + dz, r.nextInt(5) == 0 ? "shroomlight" : "warped_wart_block");
            else put(x + dx, Y + h, z + dz, r.nextInt(6) == 0 ? "shroomlight" : "warped_wart_block");
            if (d < w - 2) put(x + dx, Y + h + 1, z + dz, "warped_wart_block");
        }
    }

    private void bones() {
        for (int i = 0; i < 4; i++) {
            at(i, 0, -52);
            team(i);
            rock(11, 13, 3);
            // claws close over the bed, cloth of the team between them
            for (int s : new int[]{-1, 1}) {
                bone(new double[]{s * 6, Y - 1, -8}, new double[]{s * 7, Y + 8, -8}, new double[]{0, Y + 7, -7}, 1.3, 0.8);
                bone(new double[]{s * 6, Y - 1, -4}, new double[]{s * 7, Y + 7, -4}, new double[]{0, Y + 6, -4}, 1.2, 0.6);
            }
            for (int z = -8; z <= -4; z++) for (int x = -4; x <= 4; x++) put(x, Y + 5, z, Math.abs(x) == 4 ? null : Math.abs(x) == 2 ? "white_wool" : "@_wool");
            for (int s : new int[]{-1, 1}) put(s * 3, Y + 4, -6, "soul_lantern[hanging=true]");
            mushroom(-9, -4, 7, 3);
            mushroom(8, -6, 5, 2);
            mushroom(8, 6, 4, 2);
            for (int x = -9; x <= 9; x++) for (int z = -9; z <= 9; z++) if (Math.hypot(x, z) < 9 && r.nextInt(9) == 0) grow(x, z);
            // a path of the team's colour from the bed to the generator
            for (int z = -3; z <= 8; z++) for (int x = -1; x <= 1; x++) {
                put(x, Y, z, x == 0 ? "@_concrete" : "polished_deepslate");
                put(x, Y + 1, z, "air");
            }
            for (int x = -4; x <= 4; x++) for (int z = -8; z <= -3; z++) put(x, Y + 1, z, "air");
            base(0, -6, 0, 5, 5, 1);
            for (int s : new int[]{-1, 1}) {
                for (int z = 0; z <= 2; z++) for (int x = 4; x <= 7; x++) {
                    put(s * x, Y, z, "polished_deepslate");
                    put(s * x, Y + 1, z, "air");
                }
                for (int z = 0; z <= 2; z += 2) for (int y = 1; y <= 3; y++) put(s * 7, Y + y, z, "bone_block[axis=y]");
                for (int z = 0; z <= 2; z++) for (int x = 5; x <= 7; x++) put(s * x, Y + 4, z, z == 1 ? "white_wool" : "@_wool");
            }
            chests(4, -7);
            at(i, 33, -33);
            rock(6.6, 9, 11);
            // a nest: the shell of an egg behind the generator
            ball(3, Y + 2, -3, 3.4, 4, 3.4, (x, y, z) -> x < z - 1 + (y > 1 ? 1 : 0) || y > 2 && r.nextBoolean() ? null : r.nextInt(4) == 0 ? "purple_concrete" : "obsidian");
            for (int k = -1; k <= 1; k += 2) bone(new double[]{k * 4 + 1, Y - 1, k * 4 - 1}, new double[]{k * 6 + 1, Y + 5, k * 6 - 1}, new double[]{k * 2 + 2, Y + 8, k * 2 - 2}, 0.9, 0.5);
            gem(diamonds, 0, 0);
            pad(-3, 3, 0, 0, 0);
            // between the ribs
            int[] p = pads.get(pads.size() - 1);
            p[3] = 8 * Integer.signum(p[0]);
            p[4] = Y + 1;
            p[5] = 10 * Integer.signum(p[2]);
        }
        free();
        rock(15.5, 16, 7);
        for (int x = -13; x <= 13; x++) for (int z = -13; z <= 13; z++) if (Math.hypot(x, z) < 13 && Math.hypot(x, z) > 4 && r.nextInt(12) == 0) grow(x, z);
        // the ribs, the spine with its tail, the skull
        for (int k = -2; k <= 2; k++) for (int s : new int[]{-1, 1}) {
            double wide = 15 - Math.abs(k) * 1.6, up = 17 - Math.abs(k) * 1.2;
            bone(new double[]{k * 6, Y + up, 0}, new double[]{k * 6.4, Y + up + 1, s * wide * 1.25}, new double[]{k * 6.6, Y - 1, s * (wide - 3)}, 1.3, 1);
        }
        bone(new double[]{-14, Y + 15.5, 0}, new double[]{0, Y + 19, 0}, new double[]{17, Y + 15.5, 0}, 1.9, 1.9);
        bone(new double[]{-14, Y + 15.5, 0}, new double[]{-34, Y + 10, 4}, new double[]{-42, Y + 28, -14}, 1.8, 0.6);
        bone(new double[]{17, Y + 15.5, 0}, new double[]{25, Y + 13, 0}, new double[]{27, Y + 21, 0}, 1.8, 1.5);
        for (int x = -12; x <= 15; x += 3) box(x, Y + 18, 0, x, Y + 20, 0, "bone_block[axis=y]");
        skull(32, Y + 23);
        for (int i = 0; i < 4; i++) {
            at(i, 0, 0);
            gem(emeralds, 8, -8);
            // teeth it has lost
            for (int[] o : new int[][]{{-3, -8}, {-2, -8}, {4, -4}}) for (int h = 1; h <= (o[0] == -3 ? 3 : 2); h++) put(o[0], Y + h, o[1], "bone_block[axis=y]");
        }
        free();
        disc(0, 0, 3, Y, (x, z, d) -> d < 1 ? "sea_lantern" : d < 2.3 ? "polished_blackstone" : "gilded_blackstone");
        for (int x = -3; x <= 3; x++) for (int z = -3; z <= 3; z++) put(x, Y + 1, z, "air");
        // small rocks far round
        for (int k = 0; k < 26; k++) {
            double a = k * 2.4, d = 80 + r.nextInt(24);
            int cx = (int) (Math.cos(a) * d), cz = (int) (Math.sin(a) * d), cy = 40 + r.nextInt(56), n = 2 + r.nextInt(4);
            // out of reach
            if (Math.max(Math.abs(cx), Math.abs(cz)) < 73 + n) continue;
            ball(cx, cy, cz, n + 1, n * 0.8, n + 1, (x, y, z) -> y >= n * 0.5 ? "warped_nylium" : r.nextInt(9) == 0 ? "shroomlight" : r.nextInt(3) == 0 ? "tuff" : "deepslate");
        }
    }

    private void grow(int x, int z) {
        String s = plan.get(key(spot(x, 0, z)[0], Y, spot(x, 0, z)[2])), up = plan.get(key(spot(x, 0, z)[0], Y + 1, spot(x, 0, z)[2]));
        if (up == null && s != null && (s.equals("warped_nylium") || s.equals("moss_block"))) put(x, Y + 1, z, s.equals("moss_block") ? "moss_carpet" : pick("warped_roots", "nether_sprouts", "warped_roots", "warped_fungus"));
    }

    private void skull(int cx, int cy) {
        // looks away from the ribs: brow, snout, jaw, two horns
        ball(cx, cy, 0, 5.4, 4.6, 5, (x, y, z) -> x > 1 && y >= 0 && y <= 2 && Math.abs(z) >= 2 && Math.abs(z) <= 4 ? "shroomlight" : "bone_block[axis=y]");
        for (int x = 4; x <= 13; x++) {
            int w = x > 11 ? 2 : 3;
            for (int z = -w; z <= w; z++) {
                put(cx + x, cy - 1, z, "bone_block[axis=y]");
                if (Math.abs(z) < w || x < 9) put(cx + x, cy + (x < 8 ? 1 : 0), z, "bone_block[axis=y]");
                put(cx + x, cy - 5, z, "bone_block[axis=y]");
                if (Math.abs(z) == w && x % 2 == 0) {
                    put(cx + x, cy - 2, z, "white_concrete");
                    put(cx + x, cy - 4, z, "white_concrete");
                }
            }
        }
        box(cx + 1, cy - 5, -3, cx + 4, cy - 4, 3, "bone_block[axis=y]");
        for (int s : new int[]{-1, 1}) bone(new double[]{cx - 2, cy + 3, s * 3}, new double[]{cx - 6, cy + 12, s * 6}, new double[]{cx - 16, cy + 9, s * 9}, 1.4, 0.5);
    }

    // ================================================================ V8 Engine: eight pistons round a cog wheel

    private void v8() {
        limit = 78;
        for (int i = 0; i < 4; i++) for (int k = 0; k < 2; k++) {
            at(i, k == 0 ? -23 : 23, -55);
            team(i * 2 + k);
            piston();
        }
        for (int i = 0; i < 4; i++) {
            at(i, 0, -33);
            cog(6.4, 8, 1.6, "waxed_cut_copper", "waxed_copper_block", 4);
            gem(diamonds, 0, 0);
            pad(0, 4, 0, Y + 1, 23);
            for (int s : new int[]{-1, 1}) {
                box(s * 4, Y + 1, -2, s * 4, Y + 2, -1, "waxed_copper_block");
                put(s * 4, Y + 3, -2, "sea_lantern");
            }
        }
        free();
        cog(14.4, 12, 2.4, "light_gray_concrete", "iron_block", 7);
        disc(0, 0, 10.6, Y, (x, z, d) -> d > 9.6 ? "polished_deepslate" : d > 4.4 && d < 5.4 ? "red_concrete" : d <= 4.4 ? "polished_deepslate" : Math.abs(Math.abs(x) - Math.abs(z)) <= 1 ? "iron_block" : "light_gray_concrete");
        put(0, Y, 0, "sea_lantern");
        for (int i = 0; i < 4; i++) {
            at(i, 0, 0);
            gem(emeralds, 8, -8);
            // the heads of bolts
            for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++) {
                put(x, Y + 1, -6 + z, "gray_concrete");
                put(x, Y + 2, -6 + z, x == 0 ? "black_concrete" : "gray_concrete");
            }
        }
        free();
        // the crankshaft under it all, with its counterweights (low enough that nobody lands on it alive)
        for (int x = -46; x <= 46; x++) for (int y = -4; y <= 4; y++) for (int z = -4; z <= 4; z++) {
            double d = Math.hypot(y, z);
            if (d <= 3.4 && d > 2) put(x, 28 + y, z, Math.floorMod(x, 12) == 0 ? "iron_block" : "polished_deepslate");
        }
        for (int x = -40; x <= 40; x += 16) for (int t = 0; t < 3; t++) {
            int s = Math.floorMod(x / 16, 2) == 0 ? 1 : -1;
            for (int y = -11; y <= 5; y++) for (int z = -9; z <= 9; z++) if (Math.hypot(y * 0.9 + 2, z) <= 8.6 && Math.hypot(y, z) > 3.4) put(x + t, 28 + y * s, z, Math.hypot(y * 0.9 + 2, z) > 7.4 ? "red_concrete" : "gray_concrete");
        }
        for (int x = -60; x <= 60; x++) for (int z = -26; z <= 26; z++) {
            boolean edge = Math.abs(x) == 60 || Math.abs(z) == 26;
            put(x, 20, z, edge ? "black_concrete" : Math.floorMod(x, 10) == 0 || Math.floorMod(z, 10) == 0 ? "gray_concrete" : "polished_deepslate");
            if (edge) for (int y = 21; y <= 26; y++) put(x, y, z, y == 26 ? "red_concrete" : Math.floorMod(x + z, 8) < 2 ? "gray_concrete" : "black_concrete");
        }
        write("REDLINE", 0, 21, 27, 1, false, "red_concrete");
        write("REDLINE", 0, 21, -27, 1, true, "red_concrete");
        // four exhaust pipes in the corners
        for (int i = 0; i < 4; i++) {
            at(i, 72, -72);
            for (int y = 24; y <= 100; y++) {
                int yy = y;
                disc(0, 0, y > 92 ? 7.5 : 6, y, (x, z, d) -> d < (yy > 92 ? 6 : 4.7) ? null : yy % 16 < 3 ? "iron_block" : yy > 92 ? "red_concrete" : "light_gray_concrete");
            }
            disc(0, 0, 5.4, 88, (x, z, d) -> d < 3 ? "shroomlight" : "orange_concrete");
        }
        free();
    }

    /** A cog wheel lying flat. */
    private void cog(double rad, int teeth, double tooth, String top, String rim, int deep) {
        int n = (int) (rad + tooth) + 1;
        for (int x = -n; x <= n; x++) for (int z = -n; z <= n; z++) {
            double d = Math.hypot(x, z), a = Math.atan2(z, x) + Math.PI / 2;
            boolean in = d <= rad, tip = !in && d <= rad + tooth && Math.cos(a * teeth) > 0.1;
            if (!in && !tip) continue;
            put(x, Y, z, tip || d > rad - 1.6 ? rim : top);
            for (int k = 1; k <= deep; k++) if (k <= 2 || d <= rad - (k - 2) * rad / deep * 0.8) put(x, Y - k, z, k <= 1 ? rim : k % 2 == 0 ? "polished_deepslate" : rim);
        }
    }

    private void piston() {
        // the crown, the rings, the skirt; the rod goes down into the dark
        for (int k = 0; k <= 11; k++) {
            int kk = k;
            boolean groove = k == 2 || k == 4 || k == 6;
            disc(0, 0, groove ? 9 : 9.8, Y - k, (x, z, d) -> kk == 0 ? d <= 3.2 ? "@_concrete" : d > 8.7 ? "iron_block" : Math.floorMod((int) (Math.atan2(z, x) * 8 / Math.PI + 8), 2) == 0 && d > 6.4 ? "light_gray_concrete" : "smooth_stone"
                    : kk > 1 && d < 7.6 ? null : groove ? "black_concrete" : kk == 5 ? "@_concrete" : kk > 8 && Math.abs(x) < 4 ? null : "light_gray_concrete");
        }
        disc(0, 0, 8, Y - 1, "smooth_stone");
        for (int y = Y - 2; y >= 27; y--) box(y > Y - 14 ? -2 : -1, y, -1, y > Y - 14 ? 2 : 1, y, 1, y % 9 == 0 ? "iron_block" : "gray_concrete");
        for (double a = 0; a < Math.PI * 2; a += 0.05) for (int z = -1; z <= 1; z++) for (int w = 3; w <= 4; w++) put((int) Math.round(Math.cos(a) * w), 24 + (int) Math.round(Math.sin(a) * w), z, "iron_block");
        // a rocker cover over the bed
        for (int z = -8; z <= -4; z++) for (double a = 0; a <= Math.PI; a += 0.05) {
            int x = (int) Math.round(Math.cos(a) * 4.4), y = 1 + (int) Math.round(Math.sin(a) * 5);
            if (Math.hypot(x, z) > 9.6 || z == -6 && y <= 2) continue;
            put(x, Y + y, z, z == -8 || z == -4 ? "iron_block" : "@_concrete");
        }
        for (int s : new int[]{-1, 1}) for (int z = -7; z <= -5; z += 2) put(s * 4, Y + 1, z, "@_concrete");
        for (int y = 7; y <= 11; y++) put(0, Y + y, -6, y < 9 ? "white_concrete" : y == 9 ? "iron_block" : "white_concrete");
        put(0, Y + 12, -6, "lightning_rod[facing=up]");
        put(0, Y + 6, -6, "sea_lantern");
        base(0, -6, 0, 5, 5, 1);
        chests(3, -7);
        for (int s : new int[]{-1, 1}) {
            for (int z = 0; z <= 2; z += 2) for (int y = 1; y <= 3; y++) put(s * 7, Y + y, z, "iron_bars");
            for (int z = 0; z <= 2; z++) for (int x = 5; x <= 7; x++) put(s * x, Y + 4, z, z == 1 ? "white_concrete" : "@_concrete");
            // valves
            box(s * 6, Y + 1, 5, s * 6, Y + 2, 5, "iron_block");
            put(s * 6, Y + 3, 5, "sea_lantern");
        }
    }

    // ================================================================ Sky Harbor: eight airships round a harbour in the clouds

    private void harbor() {
        limit = 78;
        for (int x = -R; x <= R; x++) for (int z = -R; z <= R; z++) {
            double n = noise(x + 300, z - 100, 13) * 0.7 + noise(x, z, 5) * 0.3;
            if (n < 0.5) continue;
            int up = (int) ((n - 0.5) * 15);
            for (int k = -(up / 2); k <= up; k++) put(x, 26 + k, z, k == up ? "white_wool" : k < 0 ? "light_gray_wool" : "white_concrete");
        }
        for (int i = 0; i < 4; i++) for (int k = 0; k < 2; k++) {
            at(i, k == 0 ? -23 : 23, -55);
            team(i * 2 + k);
            airship();
        }
        for (int i = 0; i < 4; i++) {
            at(i, 0, -33);
            // a cloud with a windmill
            for (int k = 0; k <= 4; k++) {
                int kk = k;
                disc(0, 0, k == 0 ? 6.4 : k == 1 ? 7 : 7 - k * 1.2, Y - k, (x, z, d) -> kk == 0 ? d > 5.4 ? "white_wool" : "white_concrete" : kk > 2 ? "light_gray_wool" : "white_wool");
            }
            for (int[] o : new int[][]{{-6, 3}, {6, -3}, {-5, -4}, {5, 4}}) disc(o[0], o[1], 2.4, Y - 2, "white_wool");
            gem(diamonds, 0, 0);
            pad(0, 4, 0, Y + 1, 21);
            box(3, Y + 1, -4, 4, Y + 4, -3, "white_terracotta");
            box(3, Y + 5, -4, 4, Y + 5, -3, "dark_oak_planks");
            put(3, Y + 6, -4, "dark_oak_slab[type=bottom]");
            for (int v = -3; v <= 3; v++) if (v != 0) {
                put(3 + v, Y + 5 + v, -2, "white_wool");
                put(3 - v, Y + 5 + v, -2, "white_wool");
            }
            put(3, Y + 5, -2, "dark_oak_log[axis=z]");
            box(-4, Y + 1, -3, -3, Y + 2, -3, "barrel[facing=up]");
        }
        free();
        // the harbour: a compass rose in stone, piers for ships, a bell tower on arches over the middle
        for (int k = 0; k <= 12; k++) {
            int kk = k;
            disc(0, 0, k < 2 ? 15.2 : 15.2 - (k - 1) * 1.15, Y - k, (x, z, d) -> {
                if (kk > 0) return kk == 1 ? "stone_bricks" : r.nextInt(5) == 0 ? "mossy_cobblestone" : kk > 8 ? "stone" : pick("stone_bricks", "cobblestone", "stone_bricks");
                if (d > 14.2) return "polished_andesite";
                double a = Math.atan2(z, x), star = 12.2 * Math.pow(Math.abs(Math.cos(a * 2)), 1.6) + 2.4, small = 8 * Math.pow(Math.abs(Math.sin(a * 2)), 2) + 1;
                return d < star && Math.abs(Math.sin(a * 2)) < 0.42 ? Math.sin(a * 4) > 0 ? "red_concrete" : "white_concrete" : d < small && Math.abs(Math.cos(a * 2)) < 0.4 ? "yellow_concrete" : d > 12.4 && d < 13.4 ? "white_concrete" : "blue_terracotta";
            });
        }
        for (int i = 0; i < 4; i++) {
            at(i, 0, 0);
            gem(emeralds, 8, -8);
            for (int k = 11; k <= 19; k++) for (int w = -1; w <= 1; w++) {
                put(k + w, Y, -k + (w == 0 ? 0 : w), "spruce_planks");
                put(k + w, Y, -k + w + 1, "spruce_planks");
                if (k % 4 == 3 && w == 0) box(k, Y - 5, -k, k, Y - 1, -k, "spruce_log[axis=y]");
            }
            put(19, Y + 1, -19, "spruce_fence");
            put(19, Y + 2, -19, "lantern[hanging=false]");
            for (int y = 1; y <= 8; y++) put(4, Y + y, -4, y == 1 || y == 8 ? "chiseled_stone_bricks" : "stone_bricks");
            for (int x = -3; x <= 3; x++) {
                put(x, Y + 8, -4, "stone_bricks");
                if (Math.abs(x) > 1) put(x, Y + 7, -4, "stone_bricks");
            }
            for (int x = -1; x <= 1; x++) for (int h = 1; h <= 2 - Math.abs(x); h++) put(x * 1 + 0, Y + h, -9, "barrel[facing=up]");
        }
        free();
        for (int x = -5; x <= 5; x++) for (int z = -5; z <= 5; z++) put(x, Y + 9, z, Math.abs(x) == 5 || Math.abs(z) == 5 ? "stone_brick_slab[type=bottom]" : "stone_bricks");
        ball(0, Y + 9, 0, 5, 7, 5, (x, y, z) -> y < 1 ? null : Math.floorMod((int) Math.floor((Math.atan2(z, x) + Math.PI) * 4 / Math.PI), 2) == 0 ? "waxed_oxidized_copper" : "waxed_oxidized_cut_copper");
        box(0, Y + 17, 0, 0, Y + 19, 0, "gold_block");
        put(0, Y + 8, 0, "lantern[hanging=true]");
        put(0, Y, 0, "sea_lantern");
        // ships that are only passing by
        for (int i = 0; i < 4; i++) {
            at(i, 74, -74);
            ball(0, 92, 0, 5, 5, 11, (x, y, z) -> Math.floorMod(z, 6) < 3 ? "red_wool" : "white_wool");
            for (int z = -5; z <= 5; z++) for (int x = -2; x <= 2; x++) if (Math.abs(x) < 2 || Math.abs(z) < 4) {
                put(x, 82, z, "spruce_planks");
                put(x, 81, z, "dark_oak_planks");
            }
            for (int s : new int[]{-1, 1}) for (int y = 83; y <= 87; y++) put(s, y, s * 3, "oak_fence");
        }
        free();
    }

    private static double shipWidth(int z) {
        // blunt at the stern (-z), pointed at the bow
        return z < 0 ? 6.6 * Math.sqrt(Math.max(0, 1 - Math.pow(-z / 14.0, 4))) : 6.6 * Math.sqrt(Math.max(0, 1 - Math.pow(z / 13.5, 2.6)));
    }

    private void airship() {
        for (int z = -13; z <= 13; z++) for (int k = 0; k <= 6; k++) {
            double w = shipWidth(z) - Math.pow(k / 6.0, 2) * 5 - (z > 6 ? (z - 6) * k * 0.12 : 0);
            if (w < 0.4) continue;
            int n = (int) Math.round(w);
            for (int x = -n; x <= n; x++) {
                boolean side = Math.abs(x) == n || shipWidth(z + 1) - Math.pow(k / 6.0, 2) * 5 < Math.abs(x) - 0.5 || shipWidth(z - 1) < Math.abs(x) - 0.5;
                if (k == 0) put(x, Y, z, side ? "dark_oak_planks" : Math.floorMod(x, 3) == 0 ? "oak_planks" : "spruce_planks");
                else if (side || k == 1 || k == 6 || Math.abs(x) >= n - 1) put(x, Y - k, z, k == 2 ? "@_concrete" : k == 1 ? "dark_oak_planks" : "spruce_planks");
            }
        }
        for (int z = -11; z <= 9; z++) put(0, Y - 7, z, "dark_oak_log[axis=z]");
        // the balloon and its ropes
        ball(0, Y + 18, 0, 7, 6.4, 14, (x, y, z) -> Math.abs(y) <= 0 ? "white_wool" : Math.floorMod(z, 8) < 4 ? "@_wool" : "white_wool");
        for (int s : new int[]{-1, 1}) for (int z : new int[]{-8, 7}) for (int y = 1; y <= 13; y++) put(s * (z < 0 ? 6 : 5), Y + y, z, "oak_fence");
        // the captain's cabin with the bed: open to the deck
        for (int y = 1; y <= 4; y++) for (int x = -4; x <= 4; x++) if (Math.abs(x) == 4 || y == 4 || Math.abs(x) > 1 && y != 2) put(x, Y + y, -11, Math.abs(x) == 4 ? "stripped_dark_oak_log[axis=y]" : "spruce_planks");
        for (int s : new int[]{-1, 1}) for (int z = -10; z <= -7; z++) for (int y = 1; y <= 4; y++) if (z == -7 || y == 4 || z < -8) put(s * 4, Y + y, z, z == -7 ? "stripped_dark_oak_log[axis=y]" : "spruce_planks");
        for (int x = -5; x <= 5; x++) for (int z = -12; z <= -6; z++) put(x, Y + 5, z, Math.abs(x) == 5 || z == -12 || z == -6 ? "dark_oak_slab[type=bottom]" : Math.abs(x) == 2 && z == -9 ? "sea_lantern" : "@_concrete");
        // propellers at the stern
        for (int s : new int[]{-1, 1}) for (int v = -3; v <= 3; v++) {
            put(s * 5 + v, Y - 2, -15, "iron_block");
            if (Math.abs(v) < 3) put(s * 5, Y - 2 + v, -15, "iron_block");
            put(s * 5, Y - 2, -14, "polished_deepslate");
            if (s * 5 != 0) put(s * 5, Y - 2, -13, "polished_deepslate");
        }
        for (int k = 0; k < 5; k++) put(0, Y + 1 + k / 2, 13 + k, k < 2 ? "dark_oak_planks" : "spruce_fence");
        base(0, -8, -2, 5, 4, 0);
        chests(3, -10);
        for (int s : new int[]{-1, 1}) {
            put(s * 6, Y + 1, 0, "barrel[facing=up]");
            put(s * 5, Y + 1, 3, "barrel[facing=up]");
            put(s * 3, Y + 1, 9, "spruce_fence");
            put(s * 3, Y + 2, 9, "lantern[hanging=false]");
        }
    }
}
