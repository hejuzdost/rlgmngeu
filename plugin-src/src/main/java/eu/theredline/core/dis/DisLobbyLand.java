package eu.theredline.core.dis;

import java.util.ArrayDeque;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Random;

import static eu.theredline.core.dis.DisLobby.*;

/**
 * The island of the lobby with the stand, the square, the two boards and the gardens. All of it is drawn into a sketch
 * first; {@link #finish} then bends the stairs round corners and joins fences and walls, as the blocks are placed
 * without physics, and only then hands the blocks over.
 */
final class DisLobbyLand {
    private static final int W = 34, Z0 = 52, ZN = 68, D0 = 102;
    /** The way through the east garden, mirrored in the west. */
    private static final double[][] WAY = {{21, 77}, {24.6, 77.4}, {25, 84}, {24.4, 91}, {20, 98}, {17, 105.5}, {10.5, 111.6}, {0, 112.6}};
    private static final String LEAF = "[persistent=true]", LAMP = "waxed_copper_bulb[lit=true]";

    private final Random r;
    private final Map<Integer, String> m = new LinkedHashMap<>();
    /** How far inside the outline a column is (negative outside), its highest solid block. */
    private final double[][] in = new double[2 * W + 1][ZN];
    private final int[][] top = new int[2 * W + 1][ZN];
    private final boolean[][][] rock = new boolean[2 * W + 1][T - D0 + 4][ZN];

    private DisLobbyLand(Random r) {
        this.r = r;
    }

    static void build(Put p, Random r) {
        DisLobbyLand l = new DisLobbyLand(r);
        l.shape();
        l.ground();
        l.facade();
        l.stand();
        l.square();
        for (int s = -1; s <= 1; s += 2) l.board(s);
        l.gardens();
        l.rim();
        l.finish(p);
    }

    // ---- small helpers ----

    private static int key(int x, int y, int z) {
        return x + 64 << 16 | y << 8 | z;
    }

    private void s(int x, int y, int z, String b) {
        m.put(key(x, y, z), b);
    }

    private String at(int x, int y, int z) {
        return m.get(key(x, y, z));
    }

    /** Puts a block only where nothing is yet. */
    private void soft(int x, int y, int z, String b) {
        m.putIfAbsent(key(x, y, z), b);
    }

    private void fill(int x1, int y1, int z1, int x2, int y2, int z2, String b) {
        box(this::s, x1, y1, z1, x2, y2, z2, b);
    }

    private boolean inside(int x, int z) {
        return Math.abs(x) <= W && z >= Z0 && z < Z0 + ZN && in[x + W][z - Z0] > 0;
    }

    private int top(int x, int z) {
        return top[x + W][z - Z0];
    }

    private static String stair(String b, String facing, boolean upside) {
        return b + "_stairs[facing=" + facing + ",half=" + (upside ? "top" : "bottom") + "]";
    }

    private static double hash(int x, int y, int z) {
        int h = x * 374761393 + y * 668265263 + z * 1274126177;
        h = (h ^ h >>> 13) * 1274126177;
        return ((h ^ h >>> 16) & 0xFFFF) / 65535.0;
    }

    /** Soft noise, 0 to 1. */
    private static double noise(double x, double y, double z) {
        int a = (int) Math.floor(x), b = (int) Math.floor(y), c = (int) Math.floor(z);
        double u = x - a, v = y - b, w = z - c, n = 0;
        u = u * u * (3 - 2 * u);
        v = v * v * (3 - 2 * v);
        w = w * w * (3 - 2 * w);
        for (int i = 0; i < 8; i++) n += hash(a + (i & 1), b + (i >> 1 & 1), c + (i >> 2)) * ((i & 1) == 0 ? 1 - u : u) * ((i >> 1 & 1) == 0 ? 1 - v : v) * (i >> 2 == 0 ? 1 - w : w);
        return n;
    }

    /** How far a place is from the way through the gardens. */
    private static double way(double x, double z) {
        x = Math.abs(x);
        double best = 99;
        for (int i = 1; i < WAY.length; i++) {
            double[] a = WAY[i - 1], b = WAY[i];
            double dx = b[0] - a[0], dz = b[1] - a[1], t = Math.clamp(((x - a[0]) * dx + (z - a[1]) * dz) / (dx * dx + dz * dz), 0, 1);
            best = Math.min(best, Math.hypot(x - a[0] - dx * t, z - a[1] - dz * t));
        }
        return Math.min(best, Math.hypot(x, z - 112.6) - 1.6);
    }

    /** What the hall, its outer stairs and the dome take. */
    private static boolean hall(int x, int z) {
        return Math.abs(x) <= HALL_X + 3 && z >= HALL_Z0 - 1 && z <= HALL_Z1 + 1 || Math.hypot(x, z - DOME_Z) < DOME_R + 1.3;
    }

    // ---- the rock ----

    /** The outline, the heights of the ground and which blocks are rock at all. */
    private void shape() {
        boolean[][] land = new boolean[2 * W + 1][ZN];
        for (int x = -31; x <= 31; x++) for (int z = 55; z <= 117; z++) {
            int a = Math.abs(x);
            double an = Math.atan2(z - CZ, x), d = Math.pow(a / 30.2, 2.7) + Math.pow(Math.abs(z - CZ) / 30.6, 2.7);
            boolean l = d < 1 + 0.16 * Math.sin(an * 5 + 1) * Math.sin(an * 2 + 0.6) + 0.1 * (noise(x / 3.0, 3, z / 3.0) - 0.5) || a <= 28 && z < 80 || a <= 30 && z >= 77 && z <= 105 || x > 0 && a <= 29 && z > 100 && z <= 109;
            land[x + W][z - Z0] = l && (a <= 20 ? z >= edge(x) : a <= 26 ? z >= 61 : z >= 61 + (a - 26) * 1.7);
        }
        for (int x = -W; x <= W; x++) for (int z = Z0; z < Z0 + ZN; z++) {
            boolean l = land[x + W][z - Z0];
            double best = 20;
            for (int a = -20; a <= 20; a++) for (int b = -20; b <= 20; b++) {
                int u = x + a + W, v = z + b - Z0;
                if ((u < 0 || v < 0 || u > 2 * W || v >= ZN ? false : land[u][v]) != l) best = Math.min(best, Math.hypot(a, b));
            }
            in[x + W][z - Z0] = l ? best : -best;
            top[x + W][z - Z0] = Math.abs(x) <= 20 && z < 80 ? floor(x, z) : T - (best > 1.9 ? dig(x, z) : 0);
        }
        // columns of rock of different length hang below, the longest in the middle
        double[][] seed = new double[90][3];
        for (double[] q : seed) {
            q[0] = r.nextInt(-33, 34);
            q[1] = r.nextInt(53, 120);
            q[2] = r.nextDouble() * 7 - 3;
        }
        for (int x = -32; x <= 32; x++) for (int z = 54; z <= 118; z++) {
            double e = in[x + W][z - Z0], best = 1e9, off = 0;
            for (double[] q : seed) {
                double d = Math.hypot(x - q[0], z - q[1]);
                if (d < best) {
                    best = d;
                    off = q[2];
                }
            }
            boolean built = z < 68 && Math.abs(x) <= 27;
            for (int y = D0; y <= T; y++) {
                int d = T - y;
                double dd = d - off - (built ? 6 : 0) - 7, need = dd <= 0 ? 0 : Math.pow(dd / 16, 1.2) * 17;
                need += d > 2 ? (noise(x / 3.5, y / 2.6, z / 3.5) - 0.5) * (d > 9 ? 3.6 : 2.2) : 0;
                // ledges which stick out of the cliff
                if (!built && d > 3 && d < 11 && noise(x / 5.0 + 9, y / 3.0, z / 5.0) > 0.62) need -= 1.6;
                if (built && d <= 13) need = 0;
                rock[x + W][y - D0][z - Z0] = y <= top[x + W][z - Z0] && (d <= 2 || built && d <= 13 ? e > 0 : e > need || e > 0 && need <= 0.5);
            }
        }
        // what the noise cut off is no rock
        boolean[][][] ok = new boolean[2 * W + 1][T - D0 + 4][ZN];
        ArrayDeque<int[]> q = new ArrayDeque<>();
        q.add(new int[]{W, T - D0 - 1, 76 - Z0});
        while (!q.isEmpty()) {
            int[] c = q.poll();
            if (c[0] < 0 || c[1] < 0 || c[2] < 0 || c[0] > 2 * W || c[1] > T - D0 || c[2] >= ZN || ok[c[0]][c[1]][c[2]] || !rock[c[0]][c[1]][c[2]]) continue;
            ok[c[0]][c[1]][c[2]] = true;
            for (int d = 0; d < 6; d++) q.add(new int[]{c[0] + (d == 0 ? 1 : d == 1 ? -1 : 0), c[1] + (d == 2 ? 1 : d == 3 ? -1 : 0), c[2] + (d == 4 ? 1 : d == 5 ? -1 : 0)});
        }
        for (int i = 0; i < rock.length; i++) rock[i] = ok[i];
    }

    /** How deep the ground is dug: the crater in the east, the pond in the west. */
    private static int dig(int x, int z) {
        double c = Math.hypot(x - 24, z - 103);
        if (c < 3.8) return 2;
        if (c < 4.7 || furrow(x, z)) return 1;
        double w = pond(x, z);
        return w < 0.45 ? 3 : w < 1 ? 2 : 0;
    }

    /** The furrow the meteorite drew as it came down from the north. */
    private static boolean furrow(int x, int z) {
        return z >= 93 && z < 100 && Math.abs(x - 24.2 - (103 - z) * 0.18) < (z < 95 ? 0.8 : 1.5);
    }

    private static double pond(int x, int z) {
        return Math.hypot((x + 13.5) / 4.1, (z - 96) / 3.2) + (noise(x / 2.0, 5, z / 2.0) - 0.5) * 0.35;
    }

    private boolean rock(int x, int y, int z) {
        return Math.abs(x) <= W && y >= D0 && y <= T && z >= Z0 && z < Z0 + ZN && rock[x + W][y - D0][z - Z0];
    }

    /** The shell of the rock (it is hollow) with its layers, moss on the ledges, plants that hang from it. */
    private void ground() {
        for (int x = -32; x <= 32; x++) for (int z = 54; z <= 118; z++) for (int y = D0; y <= T; y++) {
            if (!rock(x, y, z)) continue;
            int t = top(x, z);
            boolean skin = y >= t - 1;
            for (int a = -1; a <= 1 && !skin; a++) for (int b = -1; b <= 1 && !skin; b++) for (int c = -1; c <= 1 && !skin; c++) skin = !rock(x + a, y + b, z + c);
            if (!skin) continue;
            boolean open = !rock(x, y + 1, z);
            s(x, y, z, open && y == T ? turf(x, z) : open && y < T - 3 && y < t ? noise(x / 2.0, 1, z / 2.0) > 0.45 ? "moss_block" : "grass_block" : stone(x, y, z));
            if (open && y < T - 3 && y < t && r.nextInt(3) == 0) soft(x, y + 1, z, r.nextInt(3) == 0 ? "azalea" : r.nextBoolean() ? "fern" : "short_grass");
            if (rock(x, y - 1, z) || z < 62) continue;
            if (y > T - 12 && r.nextInt(9) == 0) {
                int n = 2 + r.nextInt(5);
                for (int k = 1; k <= n && !rock(x, y - k, z); k++) soft(x, y - k, z, (k == n || rock(x, y - k - 1, z) ? "cave_vines[age=25,berries=" : "cave_vines_plant[berries=") + (k % 2 == 0) + "]");
            }
        }
    }

    private static String turf(int x, int z) {
        double n = noise(x / 4.0, 7, z / 4.0);
        return n > 0.74 ? "moss_block" : n < 0.2 ? "coarse_dirt" : "grass_block";
    }

    private static String stone(int x, int y, int z) {
        double n = noise(x / 5.0, y / 3.0, z / 5.0), d = (T - y) + (n - 0.5) * 8, h = hash(x, y, z);
        if (d < 1.7) return h < 0.25 ? "coarse_dirt" : h < 0.4 ? "rooted_dirt" : "dirt";
        if (noise(x / 2.5 + 20, y / 2.5, z / 2.5) > 0.8) return h < 0.3 ? "copper_ore" : "calcite";
        if (d < 5) return h < 0.3 ? "mossy_cobblestone" : h < 0.5 ? "cobblestone" : "stone";
        if (d < 11) return n > 0.62 ? "andesite" : h < 0.12 ? "cobblestone" : "stone";
        if (d < 17) return h < (d - 11) / 7 ? "tuff" : h > 0.5 ? "andesite" : "stone";
        return h < (d - 19) / 7 ? "smooth_basalt" : "tuff";
    }

    // ---- the stand ----

    /** The built front of the stand as people on the map see it: a light wall with piers, lit windows and a red line. */
    private void facade() {
        for (int x = -26; x <= 26; x++) {
            int a = Math.abs(x);
            for (int z = 54; z <= 64; z++) {
                if (!inside(x, z) || inside(x, z - 1) && inside(x - 1, z) && inside(x + 1, z)) continue;
                int t = top(x, z), c = a <= 20 ? a % 5 : a - 21;
                for (int y = t - 1; y >= G - 8; y--) {
                    if (!rock(x, y, z)) continue;
                    int k = G - y;
                    boolean win = a <= 20 && (c == 2 || c == 3) && k >= 4 && k <= 6;
                    String b = k == 1 ? "red_concrete" : k == 2 || k == 7 ? "polished_tuff" : k == 8 ? "tuff_bricks" : win ? k == 4 ? "waxed_oxidized_cut_copper" : "sea_lantern" : k < 0 && (c == 0 || c == 5) ? "tuff_bricks" : k == 0 ? "smooth_quartz" : "calcite";
                    s(x, y, z, b);
                }
            }
            int f = a <= 20 ? edge(x) : 61;
            // the cornice, the piers between the windows with their feet in the rock
            s(x, G - 2, f - 1, stair("quartz", "south", true));
            if (a <= 20 && a % 5 == 0 || a == 23 || a == 24) {
                s(x, G - 2, f - 1, "smooth_quartz");
                for (int k = 3; k <= 7; k++) s(x, G - k, f - 1, k == 3 ? "chiseled_tuff_bricks" : k == 7 ? "polished_tuff" : "tuff_bricks");
                s(x, G - 8, f - 1, stair("tuff_brick", "south", true));
            } else if (a <= 20 && (a % 5 == 2 || a % 5 == 3)) s(x, G - 7, f - 1, "waxed_cut_copper_slab[type=top]");
        }
    }

    /** The first block of the stand towards the map. */
    private static int edge(int x) {
        return Math.max(57, (int) Math.ceil(front(x)));
    }

    private static boolean aisle(int a) {
        return a <= 1 || a == 8 || a == 9 || a >= 19;
    }

    private void stand() {
        for (int x = -20; x <= 20; x++) {
            int a = Math.abs(x);
            for (int z = 56; z < 74; z++) {
                if (!inside(x, z)) continue;
                int y = floor(x, z);
                boolean nose = z > 57 && floor(x, z - 1) < y && inside(x, z - 1), back = y < T && floor(x, z + 1) > y;
                if (y == T && !nose) continue;
                double d = z - front(x);
                if (y == G) {
                    boolean edge = !inside(x, z - 1) || !inside(x - 1, z) || !inside(x + 1, z);
                    boolean line = !edge && (!inside(x, z - 2) || !inside(x - 1, z - 1) || !inside(x + 1, z - 1));
                    s(x, y, z, edge ? a == 8 || a == 18 ? LAMP : "polished_tuff" : line || x == 0 ? "red_concrete" : a % 4 == 2 ? "polished_tuff" : "polished_andesite");
                } else if (nose && (aisle(a) || y == G + 1 && a <= 7)) s(x, y, z, stair(a == 0 ? "polished_tuff" : "tuff_brick", "south", false));
                else if (nose) s(x, y, z, a == 7 || a == 10 || a == 18 ? LAMP : "polished_andesite");
                else s(x, y, z, x == 0 ? "red_concrete" : "polished_tuff");
                if (a % 5 == 0 && z == edge(x) + 1) s(x, y + 4, z, "light[level=12]");
                if (nose && a % 4 == 0) s(x, y + 3, z, "light[level=11]");
                // the benches: their seat reaches the floor of the row behind, nothing stands out into the view
                if (back && !aisle(a) && (y > G || a > 9)) s(x, y + 1, z, stair(a == 2 || a == 7 || a == 10 || a == 18 ? "dark_oak" : "spruce", "south", false));
            }
        }
        // the walls at both sides of the stand with lamps, a flat planted edge on top
        for (int sd = -1; sd <= 1; sd += 2) for (int z = 61; z <= 72; z++) {
            for (int y = G - 1; y < T; y++) s(sd * 21, y, z, y <= G ? "tuff_bricks" : z % 4 == 2 && y == G + 2 ? LAMP : z % 4 == 2 ? "polished_tuff" : "polished_andesite");
            s(sd * 21, T, z, z == 72 ? LAMP : z % 4 == 2 || z == 61 ? "polished_tuff" : "moss_block");
            s(sd * 22, T, z, z % 4 == 1 ? LAMP : "polished_tuff");
            // flat plants only: the last lines of the board are read over them
            if (z == 61) fill(sd * 21, T + 1, z, sd * 22, T + 1, z, "polished_tuff_slab[type=bottom]");
            else if (z % 4 != 2 && z != 72) s(sd * 21, T + 1, z, z % 2 == 0 ? "moss_carpet" : "pink_petals[facing=north,flower_amount=" + (1 + z % 4) + "]");
        }
    }

    // ---- the square ----

    private void square() {
        for (int x = -22; x <= 22; x++) for (int z = 66; z <= 78; z++) {
            int a = Math.abs(x);
            if (a <= 20 && (floor(x, z) < T || floor(x, z - 1) < T) || a > 20 && z < 73) continue;
            double d = Math.hypot(x, z - 72);
            // isobars as on a weather map, drawn round the rose
            double f = Math.hypot(x / 1.5, z - 72) + 0.5, c = f / 3 - Math.floor(f / 3);
            String b = c < 0.34 ? "polished_andesite" : "smooth_stone";
            if (z == 78) b = "polished_tuff";
            if (d < 5.5) b = rose(x, z - 72, d);
            if (x == 0 && d >= 4.5) b = "red_concrete";
            s(x, T, z, b);
        }
        for (int sd = -1; sd <= 1; sd += 2) {
            // a long planter towards the hall with benches at both of its sides, low enough to see boards and stands over it
            for (int i = -3; i <= 3; i++) for (int j = -1; j <= 1; j++) {
                int x = sd * 13 + j, z = 74 + i;
                boolean end = Math.abs(i) == 3;
                if (end && j != 0) continue;
                if (j == 0) {
                    s(x, T + 1, z, end ? "polished_tuff" : "moss_block");
                    if (!end) s(x, T + 2, z, new String[]{"oxeye_daisy", "short_grass", "cornflower", "fern", "azure_bluet"}[i + 2]);
                } else s(x, T + 1, z, Math.abs(i) == 2 ? "polished_tuff" : stair("spruce", j < 0 ? "east" : "west", false));
            }
            for (int[] q : new int[][]{{8, 70}, {8, 76}, {18, 77}, {18, 74}, {5, 78}}) s(sd * q[0], T, q[1], LAMP);
        }
    }

    /** The compass rose: a light star with a copper shade on dark ground, its north point red. */
    private static String rose(int x, int z, double d) {
        int a = Math.abs(x), b = Math.abs(z);
        if (d >= 4.5) return "waxed_cut_copper";
        if (a == 0 && b == 0) return LAMP;
        if (x == 0) return z < 0 ? "red_concrete" : "smooth_quartz";
        if (z == 0) return "smooth_quartz";
        if (a <= 1 && b <= 2 || b <= 1 && a <= 2) return x * z > 0 ? "smooth_quartz" : "waxed_oxidized_cut_copper";
        if (a == b && a == 3) return "waxed_oxidized_cut_copper";
        return "polished_tuff";
    }

    // ---- the boards ----

    /** One of the two boards: a dark screen in a metal frame under a copper roof, at its back the works of the station. */
    private void board(int sd) {
        String out = sd > 0 ? "east" : "west", home = sd > 0 ? "west" : "east";
        for (int z = 62; z <= 76; z++) {
            boolean post = z == 63 || z == 67 || z == 71 || z == 75, on = z >= SCREEN_Z0 && z <= SCREEN_Z1;
            s(sd * 23, T, z, "polished_tuff");
            for (int y = SCREEN_Y0; y <= SCREEN_Y1 && on; y++) {
                boolean ring = y == SCREEN_Y0 || y == SCREEN_Y1 || z == SCREEN_Z0 || z == SCREEN_Z1;
                s(sd * 23, y, z, ring ? (y == SCREEN_Y0 || y == SCREEN_Y1) && (z == SCREEN_Z0 || z == SCREEN_Z1) ? sd < 0 ? "gold_block" : "red_concrete" : "waxed_weathered_cut_copper" : "gray_concrete");
                s(sd * 24, y, z, y == SCREEN_Y0 ? "tuff_bricks" : y == SCREEN_Y1 ? "red_concrete" : post ? "polished_tuff" : "calcite");
                if (post) s(sd * 25, y, z, y == SCREEN_Y0 ? "tuff_bricks" : y == SCREEN_Y1 ? "chiseled_tuff_bricks" : "polished_tuff");
            }
            s(sd * 24, T, z, "tuff_bricks");
            s(sd * 25, T, z, z > 75 ? "polished_tuff" : "tuff_bricks");
            if (post) {
                s(sd * 26, T, z, "tuff_bricks");
                s(sd * 26, T + 1, z, "tuff_bricks");
                s(sd * 26, T + 2, z, stair("tuff_brick", home, false));
            }
            // the roof, its visor reaches one block over the face
            s(sd * 22, T + 8, z, stair("waxed_cut_copper", out, false));
            s(sd * 23, T + 8, z, z == 62 || z == 76 ? "smooth_quartz" : "waxed_cut_copper");
            s(sd * 24, T + 8, z, z == 62 || z == 76 ? "smooth_quartz" : "waxed_cut_copper");
            s(sd * 25, T + 8, z, z == 62 || z == 76 ? "smooth_quartz" : "waxed_cut_copper");
            s(sd * 23, T + 9, z, stair("waxed_cut_copper", out, false));
            s(sd * 24, T + 9, z, "waxed_cut_copper");
            s(sd * 24, T + 10, z, post ? "waxed_oxidized_cut_copper" : "waxed_oxidized_cut_copper_slab[type=bottom]");
            s(sd * 25, T + 9, z, stair("waxed_cut_copper", home, false));
            s(sd * 26, T + 8, z, stair("waxed_cut_copper", home, false));
        }
        // the pier towards the map: light stone with the red line, a lamp at its head
        for (int x = 23; x <= 25; x++) for (int y = T; y <= T + 7; y++) s(sd * x, y, 62, y == T ? "tuff_bricks" : x == 24 ? y == T + 6 ? LAMP : "red_concrete" : y == T + 1 || y == T + 7 ? "polished_tuff" : "smooth_quartz");
        for (int y = T + 1; y <= T + 7; y++) s(sd * 26, y, 62, y == T + 1 ? "tuff_bricks" : y == T + 2 ? stair("tuff_brick", home, false) : "air");
        // the works: fans, a cabinet with switches, pipes
        for (int z = 64; z <= 66; z++) for (int y = T + 3; y <= T + 5; y++) s(sd * 24, y, z, z == 65 && y == T + 4 ? LAMP : "waxed_copper_grate");
        s(sd * 25, T + 2, 65, "waxed_cut_copper_slab[type=top]");
        s(sd * 25, T + 6, 65, "waxed_cut_copper_slab[type=bottom]");
        fill(sd * 25, T + 1, 68, sd * 25, T + 3, 69, "waxed_weathered_copper");
        s(sd * 25, T + 2, 68, LAMP);
        s(sd * 26, T + 2, 69, "lever[face=wall,facing=" + out + ",powered=true]");
        s(sd * 26, T + 3, 69, "stone_button[face=wall,facing=" + out + "]");
        s(sd * 26, T + 3, 68, "stone_button[face=wall,facing=" + out + "]");
        for (int y = T + 4; y <= T + 7; y++) {
            s(sd * 25, y, 68, "iron_chain[axis=y]");
            s(sd * 25, y, 69, "iron_chain[axis=y]");
            s(sd * 25, y, 70, "air");
        }
        for (int y = T + 1; y <= T + 7; y++) if (y > T + 1) s(sd * 25, y, 73, "iron_bars");
        s(sd * 25, T + 1, 72, "barrel[facing=up]");
        s(sd * 25, T + 4, 74, "waxed_copper_lantern[hanging=true]");
        s(sd * 25, T + 5, 74, "polished_tuff_wall");
        // on the roof two aerials and the sign of the board: the cup of the best, the warning light of the round
        for (int z : new int[]{63, 75}) {
            s(sd * 24, T + 11, z, "iron_bars");
            s(sd * 24, T + 12, z, "iron_bars");
            s(sd * 24, T + 13, z, "end_rod[facing=up]");
        }
        fill(sd * 23, T + 10, 67, sd * 25, T + 10, 71, sd < 0 ? "smooth_quartz" : "waxed_cut_copper");
        if (sd < 0) cup();
        else beacon();
        // the gate to the garden, across the way south
        for (int x = 23; x <= 27; x += 4) {
            for (int y = T; y <= T + 5; y++) s(sd * x, y, 79, y <= T + 1 ? "tuff_bricks" : y == T + 5 ? "chiseled_tuff_bricks" : y == T + 3 ? "red_concrete" : "polished_tuff");
            s(sd * x, T + 6, 79, "waxed_cut_copper_slab[type=bottom]");
        }
        for (int x = 24; x <= 26; x++) {
            s(sd * x, T + 5, 79, x == 25 ? "gold_block" : stair("dark_oak", (x == 24) == (sd > 0) ? "west" : "east", true));
            for (int z = 78; z <= 80; z++) s(sd * x, T + 6, z, z == 79 ? "waxed_oxidized_cut_copper" : stair("waxed_oxidized_cut_copper", z < 79 ? "south" : "north", false));
        }
        s(sd * 25, T + 4, 79, "waxed_copper_lantern[hanging=true]");
    }

    /** The golden cup on the board of the best players, seven wide with its handles. */
    private void cup() {
        String[] look = {"..QQQ..", "...#...", "..###..", ".#####.", "#.###.#", "#######"};
        for (int k = 0; k < look.length; k++) for (int i = 0; i < 7; i++) {
            char c = look[k].charAt(i);
            if (c == '.') continue;
            boolean thick = Math.abs(i - 3) <= 1 && k != 1;
            for (int x = thick ? -25 : -24; x <= (thick ? -23 : -24); x++) s(x, T + 11 + k, 66 + i, c == 'Q' ? "smooth_quartz" : k == 5 && x == -24 && Math.abs(i - 3) <= 1 ? "shroomlight" : "gold_block");
        }
    }

    /** The red warning light on the board of the running round. */
    private void beacon() {
        for (int a = -2; a <= 2; a++) for (int b = -2; b <= 2; b++) {
            int x = 24 + a, z = 69 + b, q = Math.max(Math.abs(a), Math.abs(b));
            if (Math.abs(a) + Math.abs(b) == 4) continue;
            s(x, T + 11, z, "waxed_cut_copper");
            for (int y = T + 12; y <= T + 14; y++) s(x, y, z, q == 2 ? "red_stained_glass" : "shroomlight");
            s(x, T + 15, z, q == 2 ? "waxed_cut_copper_slab[type=bottom]" : "waxed_cut_copper");
            if (q < 2) s(x, T + 16, z, q == 0 ? "waxed_cut_copper" : "waxed_cut_copper_slab[type=bottom]");
        }
    }

    // ---- the gardens ----

    private void gardens() {
        // the ways first, then the instruments, then the trees, last what grows between them
        for (int x = -30; x <= 30; x++) for (int z = 76; z <= 117; z++) {
            if (!inside(x, z) || Math.abs(x) <= 22 && z <= 78) continue;
            if (hall(x, z)) {
                s(x, T, z, "smooth_stone");
                continue;
            }
            double d = way(x, z), h = hash(x, 3, z);
            if (top(x, z) < T || d > 2.1) continue;
            if (d > 1.5) {
                if (h < 0.45) s(x, T, z, h < 0.2 ? "coarse_dirt" : "moss_block");
            } else s(x, T, z, h < 0.3 ? "tuff_bricks" : h < 0.55 ? "polished_tuff" : h < 0.7 ? "stone_bricks" : h < 0.8 ? "mossy_stone_bricks" : h < 0.92 ? "andesite" : "cracked_stone_bricks");
        }
        mast(28, 86);
        screen(-29, 85);
        gauge(-28, 89);
        radar(-23, 103);
        siren(13, 95);
        balloon(-11, 106);
        meteor(24, 103);
        water();
        forecourt();
        conifer(29, 82, 7);
        conifer(-29, 80, 8);
        conifer(-28, 94, 12);
        conifer(30, 90, 8);
        conifer(21, 110, 13);
        conifer(-21, 110, 10);
        conifer(13, 115, 8);
        conifer(-15, 114, 9);
        broad(13, 104, 7, false);
        broad(-15, 101, 6, true);
        for (int[] q : new int[][]{{27, 80}, {22, 93}, {18, 109}, {8, 114}, {16, 99}}) {
            lamp(q[0], q[1]);
            lamp(-q[0], q[1]);
        }
        bench(-10, 102, "east");
        bench(15, 97, "west");
        boulders();
        plants();
        // single leaves that the clear way cut off
        m.entrySet().removeIf(e -> e.getValue().contains("leaves") && lone(e.getKey()));
    }

    private boolean lone(int k) {
        for (int a = -1; a <= 1; a++) for (int b = -1; b <= 1; b++) for (int c = -1; c <= 1; c++) {
            String o = m.get(k + (a << 16) + (b << 8) + c);
            if ((a != 0 || b != 0 || c != 0) && o != null && !o.equals("barrier")) return false;
        }
        return true;
    }

    /** The mast: a white pole on a stepped foot, a wind sock, the cups of the anemometer and the vane at its top. */
    private void mast(int x, int z) {
        fill(x - 1, T, z - 1, x + 1, T, z + 1, "polished_tuff");
        fill(x - 1, T + 1, z - 1, x + 1, T + 1, z + 1, "tuff_bricks");
        for (int d = 0; d < 4; d++) {
            s(x + DX[d], T + 2, z + DZ[d], stair("tuff_brick", DIR[d + 2 & 3], false));
            s(x + DX[d], T + 18, z + DZ[d], "smooth_quartz_slab[type=top]");
            s(x + DX[d] * 2, T + 18, z + DZ[d] * 2, "smooth_quartz_slab[type=top]");
            s(x + DX[d] * 3, T + 18, z + DZ[d] * 3, "red_concrete");
        }
        for (int k = 2; k <= 20; k++) s(x, T + k, z, k == 18 ? "waxed_cut_copper" : "smooth_quartz");
        // the vane: an arrow which looks north to the disasters
        for (int i = -3; i <= 3; i++) s(x, T + 21, z + i, i == 0 || i == -2 || i == 3 ? "waxed_cut_copper" : i == -3 ? stair("waxed_cut_copper", "south", false) : "waxed_cut_copper_slab[type=bottom]");
        s(x, T + 22, z - 2, stair("waxed_cut_copper", "south", false));
        s(x, T + 20, z - 2, stair("waxed_cut_copper", "south", true));
        s(x, T + 22, z + 3, "waxed_cut_copper");
        s(x, T + 22, z + 2, stair("waxed_cut_copper", "south", false));
        // the wind sock: five long, open at the mast, thinner and lower to its end
        s(x, T + 14, z + 1, "smooth_quartz_slab[type=bottom]");
        for (int i = 0; i < 5; i++) for (int a = -1; a <= 1; a++) for (int b = -1; b <= 1; b++) {
            int q = Math.abs(a) + Math.abs(b);
            if (i == 0 && q == 0 || i > 0 && q == 2 || i > 2 && q > 0) continue;
            s(x + a, T + 14 + b - i / 3, z + 2 + i, i % 2 == 0 ? "red_wool" : "white_wool");
        }
        s(x - 1, T + 2, z - 1, "waxed_copper_lantern[hanging=false]");
        s(x - 1, T + 2, z + 1, "waxed_copper_lantern[hanging=false]");
    }

    /** The white box with louvres for the thermometers, on legs (2 by 2, its shutters around it). */
    private void screen(int x, int z) {
        for (int a = 0; a <= 1; a++) for (int b = 0; b <= 1; b++) {
            s(x + a, T, z + b, "polished_tuff");
            s(x + a, T + 1, z + b, "pale_oak_fence");
            fill(x + a, T + 2, z + b, x + a, T + 3, z + b, "smooth_quartz");
            s(x + a, T + 4, z + b, "smooth_quartz_slab[type=double]");
        }
        for (int y = T + 2; y <= T + 3; y++) for (int i = 0; i <= 1; i++) {
            s(x + 2, y, z + i, "pale_oak_trapdoor[facing=east,open=true,half=bottom]");
            s(x - 1, y, z + i, "pale_oak_trapdoor[facing=west,open=true,half=bottom]");
            s(x + i, y, z + 2, "pale_oak_trapdoor[facing=south,open=true,half=bottom]");
            s(x + i, y, z - 1, "pale_oak_trapdoor[facing=north,open=true,half=bottom]");
        }
        for (int a = -1; a <= 2; a++) for (int b = -1; b <= 2; b++) if (a < 0 || b < 0 || a > 1 || b > 1) s(x + a, T + 4, z + b, "smooth_quartz_slab[type=bottom]");
        s(x + 2, T + 1, z, stair("spruce", "west", false));
    }

    /** The rain gauge: a funnel on a copper can; a stake with red and white marks for the snow. */
    private void gauge(int x, int z) {
        fill(x - 1, T, z - 1, x + 1, T, z + 1, "polished_tuff");
        s(x, T + 1, z, "waxed_cut_copper");
        s(x, T + 2, z, "waxed_copper_grate");
        s(x, T + 3, z, "hopper[facing=down]");
        for (int k = 1; k <= 4; k++) s(x, T + k, z + 2, k % 2 == 1 ? "red_concrete" : "white_concrete");
        s(x, T + 5, z + 2, "smooth_quartz_slab[type=bottom]");
        s(x, T, z + 2, "tuff_bricks");
        s(x - 1, T + 1, z - 1, "waxed_copper_lantern[hanging=false]");
    }

    /** The radar: a dish of nine blocks on a turning head and three legs, it looks over the hall to the map. */
    private void radar(int cx, int cz) {
        for (int a = -3; a <= 3; a++) for (int b = -3; b <= 3; b++) if (Math.hypot(a, b) < 3.5 && inside(cx + a, cz + b)) s(cx + a, T, cz + b, Math.hypot(a, b) > 2.6 ? "tuff_bricks" : "polished_tuff");
        int[][] leg = {{0, -1}, {-1, 1}, {1, 1}};
        for (int[] l : leg) {
            s(cx + l[0] * 2, T + 1, cz + l[1] * 2, "tuff_bricks");
            s(cx + l[0] * 2, T + 2, cz + l[1] * 2, "polished_tuff_wall");
            s(cx + l[0], T + 3, cz + l[1], "polished_tuff");
            s(cx + l[0], T + 2, cz + l[1], stair("polished_tuff", l[1] < 0 ? "south" : "north", true));
            s(cx + l[0] * 2, T + 3, cz + l[1] * 2, "polished_tuff_slab[type=bottom]");
        }
        for (int k = 1; k <= 5; k++) s(cx, T + k, cz, k == 5 ? "red_concrete" : k == 1 ? LAMP : "waxed_cut_copper");
        // the dish around the axis, its middle at T + 7
        double ax = 0.3, ay = 0.62, az = -0.72, n = Math.sqrt(ax * ax + ay * ay + az * az), by = T + 7;
        ax /= n;
        ay /= n;
        az /= n;
        for (int a = -6; a <= 6; a++) for (int b = -3; b <= 8; b++) for (int c = -6; c <= 6; c++) {
            double h = a * ax + b * ay + c * az, q = Math.sqrt(Math.max(0, a * a + b * b + c * c - h * h)), bowl = q * q * 0.085;
            if (q > 5 || h < bowl - 0.62 || h > bowl + 0.42) continue;
            s(cx + a, (int) by + b, cz + c, q > 4.25 ? "waxed_cut_copper" : q < 1 ? "waxed_oxidized_cut_copper" : Math.abs(q - 2.6) < 0.35 ? "calcite" : "smooth_quartz");
        }
        s(cx, T + 6, cz, "waxed_oxidized_cut_copper");
        // the feed in front of it
        for (double h = 1; h <= 4.4; h += 0.5) s((int) Math.round(cx + ax * h), (int) Math.round(by + ay * h), (int) Math.round(cz + az * h), h > 4 ? "red_concrete" : "iron_bars");
        s(cx + 3, T + 1, cz - 1, "barrel[facing=east]");
        s(cx + 3, T + 2, cz - 1, "waxed_copper_lantern[hanging=false]");
    }

    /** The siren: two copper lids with the red horn between them, on a pole. */
    private void siren(int x, int z) {
        fill(x - 1, T, z - 1, x + 1, T, z + 1, "polished_tuff");
        for (int k = 1; k <= 7; k++) s(x, T + k, z, k == 1 ? "tuff_bricks" : k == 4 ? "waxed_cut_copper" : "polished_tuff_wall");
        for (int a = -1; a <= 1; a++) for (int b = -1; b <= 1; b++) {
            boolean mid = a == 0 && b == 0;
            s(x + a, T + 8, z + b, mid ? "red_concrete" : "waxed_cut_copper_slab[type=top]");
            s(x + a, T + 9, z + b, mid ? "red_concrete" : "iron_bars");
            s(x + a, T + 10, z + b, mid ? "red_concrete" : "red_nether_brick_slab[type=bottom]");
            s(x + a, T + 11, z + b, mid ? "red_concrete" : "iron_bars");
            s(x + a, T + 12, z + b, mid ? "waxed_cut_copper" : "waxed_cut_copper_slab[type=bottom]");
        }
        s(x, T + 13, z, "end_rod[facing=up]");
        s(x + 1, T + 1, z, "waxed_weathered_copper");
        s(x + 1, T + 2, z, "lever[face=floor,facing=north,powered=false]");
    }

    /** The weather balloon on its line above the winch, a box with instruments under it. */
    private void balloon(int x, int z) {
        fill(x - 1, T, z - 1, x + 1, T, z + 1, "polished_tuff");
        s(x - 1, T + 1, z, "dark_oak_fence");
        s(x + 1, T + 1, z, "dark_oak_fence");
        s(x, T + 1, z, "stripped_spruce_log[axis=x]");
        s(x - 1, T + 2, z, "dark_oak_slab[type=bottom]");
        s(x + 1, T + 2, z, "dark_oak_slab[type=bottom]");
        for (int k = 2; k <= 13; k++) s(x, T + k, z, k == 10 ? "white_concrete" : k == 9 ? LAMP : "iron_chain[axis=y]");
        for (int a = -4; a <= 4; a++) for (int b = -4; b <= 4; b++) for (int c = -4; c <= 4; c++) {
            double y = b < 0 ? b * 0.82 : b * 1.05, d = Math.sqrt(a * a + y * y + c * c);
            if (d > 3.45 || d < 2.3) continue;
            boolean seam = a == 0 || c == 0;
            s(x + a, T + 18 + b, z + c, b == 0 ? "red_wool" : b == -4 ? "gray_wool" : seam ? "light_gray_wool" : "white_wool");
        }
    }

    /** The meteorite in its crater with glowing cracks towards the way, the scorched furrow behind it, a fence around. */
    private void meteor(int cx, int cz) {
        for (int x = cx - 7; x <= cx + 7; x++) for (int z = cz - 12; z <= cz + 7; z++) {
            if (!inside(x, z)) continue;
            double d = Math.hypot(x - cx, z - cz), h = hash(x, 4, z);
            boolean cutIn = furrow(x, z);
            if (cutIn && d >= 4.7) s(x, T - 1, z, h < 0.45 ? "smooth_basalt" : h < 0.7 ? "cobbled_deepslate" : h < 0.9 ? "coarse_dirt" : "tuff");
            else if (d < 4.7) s(x, top(x, z), z, h < 0.4 ? "smooth_basalt" : h < 0.6 ? "cobbled_deepslate" : h < 0.8 ? "tuff" : "coarse_dirt");
            else if (d < 6 || furrow(x - 1, z) || furrow(x + 1, z) || furrow(x, z + 1)) s(x, T, z, h < 0.5 ? "coarse_dirt" : h < 0.7 ? "rooted_dirt" : h < 0.85 ? "tuff" : "grass_block");
        }
        for (int a = -4; a <= 4; a++) for (int b = -4; b <= 4; b++) for (int c = -4; c <= 4; c++) {
            double d = Math.sqrt(a * a + b * b * 1.1 + c * c) + (hash(a, b, c) - 0.5) * 0.3, h = hash(a, b + 9, c);
            if (d >= 3.45) continue;
            boolean crack = d > 2.2 && a < 2 && (Math.abs(c - Math.sin(b * 1.4) * 1.3) < 0.55 || a < 0 && Math.abs(b - c * 0.6 - 0.3) < 0.4);
            s(cx + a, T - 1 + b, cz + c, crack ? h < 0.35 ? "orange_stained_glass" : "shroomlight" : h < 0.08 ? "crying_obsidian" : h < 0.14 ? "tuff" : h < 0.4 ? "cobbled_deepslate" : "smooth_basalt");
        }
        // the fence, open towards the way
        for (int x = cx - 7; x <= cx + 7; x++) for (int z = cz - 12; z <= cz + 7; z++) {
            if (!inside(x, z) || top(x, z) < T || x < cx && Math.abs(z - cz - 1) <= 1) continue;
            boolean by = false;
            for (int a = -1; a <= 1; a++) for (int b = -1; b <= 1; b++) by |= dig(x + a, z + b) > 0;
            if (!by) continue;
            s(x, T + 1, z, "dark_oak_fence");
            for (int y = T + 2; y <= T + 12; y++) soft(x, y, z, "barrier");
        }
        for (int dz = -1; dz <= 3; dz += 4) for (int x = cx - 7; x < cx; x++) if (at(x, T + 1, cz + dz) != null && at(x, T + 1, cz + dz).startsWith("dark_oak_fence")) {
            s(x, T + 2, cz + dz, "waxed_copper_lantern[hanging=false]");
            break;
        }
    }

    private void water() {
        for (int x = -20; x <= -7; x++) for (int z = 90; z <= 101; z++) {
            double w = pond(x, z), h = hash(x, 8, z);
            if (hall(x, z)) continue;
            if (w < 1) {
                int t = top(x, z);
                s(x, t, z, w < 0.3 && h < 0.35 ? "sea_lantern" : h < 0.5 ? "clay" : "mud");
                for (int y = t + 1; y <= T; y++) s(x, y, z, "water");
                if (h > 0.84 && w > 0.5) s(x, T + 1, z, "lily_pad");
            } else if (w < 1.3) {
                s(x, T, z, h < 0.3 ? "mossy_cobblestone" : h < 0.5 ? "andesite" : h < 0.6 ? "stone" : "moss_block");
                if (h > 0.85 && Math.min(Math.min(pond(x - 1, z), pond(x + 1, z)), Math.min(pond(x, z - 1), pond(x, z + 1))) < 1) {
                    s(x, T, z, "moss_block");
                    fill(x, T + 1, z, x, T + 1 + (int) (h * 100) % 3, z, "sugar_cane");
                }
                else if (h < 0.14) s(x, T + 1, z, "andesite_slab[type=bottom]");
            }
        }
    }

    /** The forecourt of the room under the dome: the red line to its door, a golden cup at both sides, benches facing it. */
    private void forecourt() {
        for (int x = -9; x <= 9; x++) for (int z = 109; z <= 114; z++) {
            int a = Math.abs(x);
            if (hall(x, z) || a == 9 && (z < 110 || z > 113)) continue;
            s(x, T, z, x == 0 && z < 113 ? "red_concrete" : a == 9 || z == 114 ? "tuff_bricks" : a == 2 && z == 112 ? LAMP : a % 3 == 0 || z == 112 ? "polished_tuff" : "polished_andesite");
        }
        for (int sd = -1; sd <= 1; sd += 2) {
            s(sd * 7, T + 1, 111, "smooth_quartz");
            s(sd * 7, T + 2, 111, "gold_block");
            for (int i = -1; i <= 1; i++) {
                s(sd * 7 + i, T + 3, 111, "gold_block");
                s(sd * 7 + i, T + 4, 111, "gold_block");
            }
            s(sd * 7 - 1, T + 1, 111, stair("quartz", "east", false));
            s(sd * 7 + 1, T + 1, 111, stair("quartz", "west", false));
            s(sd * 2, T + 1, 114, stair("spruce", "south", false));
            s(sd * 3, T + 1, 114, stair("spruce", "south", false));
            s(sd * 4, T + 1, 114, "polished_tuff");
            s(sd * 4, T + 2, 114, "waxed_copper_lantern[hanging=false]");
        }
        // lamps in the paving lead here from both gates
        double rest = 2;
        for (int i = 1; i < WAY.length; i++) {
            double[] a = WAY[i - 1], b = WAY[i];
            double n = Math.hypot(b[0] - a[0], b[1] - a[1]);
            for (; rest < n; rest += 4) {
                int x = (int) Math.round(a[0] + (b[0] - a[0]) * rest / n), z = (int) Math.round(a[1] + (b[1] - a[1]) * rest / n);
                if (x < 7 || z < 79 || at(x, T + 1, z) != null) continue;
                s(x, T, z, LAMP);
                s(-x, T, z, LAMP);
            }
            rest -= n;
        }
    }

    /** A spruce with boughs in whorls: wide ones with their tips down, narrow ones between. */
    private void conifer(int x, int z, int h) {
        for (int k = 1; k < h; k++) s(x, T + k, z, "spruce_log[axis=y]");
        double wide = h * 0.27 + 0.4;
        for (int k = 3; k <= h + 1; k++) {
            int i = (h - k) % 3;
            double q = k >= h ? 0.4 : Math.max(1.05, Math.min(wide, (h - k) * 0.3 + 0.6) * (i == 2 ? 1 : i == 1 ? 0.7 : 0.45));
            for (int a = -4; a <= 4; a++) for (int b = -4; b <= 4; b++) {
                double d = Math.hypot(a, b) + (hash(x + a, k, z + b) - 0.5) * 0.7;
                if (d > q + 0.35) continue;
                leaf(x + a, T + k, z + b, "spruce_leaves");
                if (i == 2 && d > q - 0.45 && k > 3 && hash(x + a, k + 50, z + b) < 0.5) leaf(x + a, T + k - 1, z + b, "spruce_leaves");
            }
        }
    }

    private void leaf(int x, int y, int z, String b) {
        if (!hall(x, z) && Math.abs(x) <= R && z <= CZ + R && (y > T + 4 || way(x, z) > 1.7)) soft(x, y, z, b + LEAF);
    }

    /** A broad tree: a bent trunk with roots, boughs, a crown of several clouds; a willow lets its twigs hang. */
    private void broad(int x, int z, int h, boolean willow) {
        double lx = r.nextDouble() - 0.5, lz = r.nextDouble() - 0.5;
        int tx = x, tz = z;
        for (int k = 1; k <= h; k++) {
            int nx = (int) Math.round(x + lx * k * 0.35), nz = (int) Math.round(z + lz * k * 0.35);
            // no gap where the trunk bends
            if (nx != tx || nz != tz) s(tx, T + k, tz, "oak_wood");
            tx = nx;
            tz = nz;
            s(tx, T + k, tz, "oak_wood");
        }
        for (int[] q : new int[][]{{1, 0}, {-1, 0}, {0, 1}}) if (r.nextInt(4) > 0) s(x + q[0], T + 1, z + q[1], r.nextBoolean() ? "oak_wood" : stair("dark_oak", q[0] > 0 ? "west" : q[0] < 0 ? "east" : "north", false));
        double turn = r.nextDouble() * 6.28;
        cloud(tx, T + h + 1, tz, 2.7, 2, willow);
        for (int i = 0; i < 4; i++) {
            double an = turn + i * 1.57 + r.nextDouble() * 0.5;
            int y = T + h - 1 - i % 2;
            for (int k = 1; k <= 2; k++) s((int) Math.round(tx + Math.cos(an) * k), y + k / 2, (int) Math.round(tz + Math.sin(an) * k), "oak_wood");
            cloud((int) Math.round(tx + Math.cos(an) * 2.7), y + 1, (int) Math.round(tz + Math.sin(an) * 2.7), 2.1 + r.nextDouble() * 0.4, 1.5, willow);
        }
    }

    private void cloud(int x, int y, int z, double w, double h, boolean willow) {
        for (int a = -3; a <= 3; a++) for (int b = -2; b <= 2; b++) for (int c = -3; c <= 3; c++) {
            double d = Math.hypot(Math.hypot(a, c) / w, b / h) + (hash(x + a, y + b, z + c) - 0.5) * 0.24, q = hash(x + a, y + b + 30, z + c);
            if (d > 1) continue;
            leaf(x + a, y + b, z + c, willow ? q < 0.3 ? "mangrove_leaves" : "oak_leaves" : q < 0.3 ? "azalea_leaves" : q < 0.4 ? "flowering_azalea_leaves" : "oak_leaves");
            if (willow && d > 0.75 && b <= 0 && q > 0.55) for (int k = 1; k <= 1 + (int) (q * 40) % 3 && y + b - k > T + 2; k++) leaf(x + a, y + b - k, z + c, "oak_leaves");
        }
    }

    private void lamp(int x, int z) {
        if (!inside(x, z) || at(x, T + 1, z) != null) return;
        int dx = way(x + 1, z) < way(x - 1, z) ? 1 : -1;
        s(x, T, z, "polished_tuff");
        s(x, T + 1, z, "polished_tuff_wall");
        for (int k = 2; k <= 4; k++) s(x, T + k, z, "spruce_fence");
        s(x + dx, T + 4, z, "spruce_fence");
        s(x + dx, T + 3, z, "waxed_copper_lantern[hanging=true]");
        s(x, T + 5, z, "waxed_cut_copper_slab[type=bottom]");
    }

    /** A bench of two seats, its back at this side. */
    private void bench(int x, int z, String back) {
        for (int i = 0; i < 2; i++) s(x, T + 1, z + i, stair("spruce", back, false));
    }

    private void boulders() {
        for (int[] q : new int[][]{{-29, 98, 2}, {18, 113, 2}, {-18, 112, 1}, {-25, 108, 2}, {-30, 86, 1}, {29, 82, 1}, {12, 92, 1}})
            for (int a = -2; a <= 2; a++) for (int b = 0; b <= 2; b++) for (int c = -2; c <= 2; c++) {
                double d = Math.sqrt(a * a + b * b * 1.5 + c * c) + (hash(q[0] + a, b, q[1] + c) - 0.5) * 0.9, h = hash(a + q[0], b + 7, c + q[1]);
                int x = q[0] + a, z = q[1] + c;
                if (d > q[2] + 0.2 || !inside(x, z) || hall(x, z) || way(x, z) < 1.6 || top(x, z) < T) continue;
                soft(x, T + 1 + b, z, h < 0.35 ? "andesite" : h < 0.55 ? "mossy_cobblestone" : h < 0.75 ? "tuff" : "stone");
            }
    }

    /** Grass, ferns, flowers in drifts and bushes, where nothing else stands. */
    private void plants() {
        String[] white = {"oxeye_daisy", "azure_bluet", "white_tulip", "lily_of_the_valley"}, blue = {"cornflower", "allium", "cornflower", "blue_orchid"};
        for (int x = -30; x <= 30; x++) for (int z = 61; z <= 117; z++) {
            String g = at(x, T, z);
            if (!inside(x, z) || hall(x, z) || g == null || at(x, T + 1, z) != null || Math.abs(x) < 26 && z < 79) continue;
            if (!g.equals("grass_block") && !g.equals("moss_block")) continue;
            double n = noise(x / 3.2 + 40, 2, z / 3.2), q = noise(x / 2.6, 9, z / 2.6 + 30), h = r.nextDouble(), d = way(x, z);
            if (z < 76 && h < 0.5 || d > 2.6 && q > 0.76 && h < 0.75) {
                String b = h < 0.15 ? "flowering_azalea" : h < 0.3 ? "azalea" : h < 0.5 ? "azalea_leaves" + LEAF : "oak_leaves" + LEAF;
                s(x, T + 1, z, b);
            } else if (n > 0.66 && h < 0.7) s(x, T + 1, z, h < 0.12 ? "poppy" : x < 0 ? blue[r.nextInt(4)] : white[r.nextInt(4)]);
            else if (h < 0.3) s(x, T + 1, z, h < 0.06 ? "fern" : h < 0.09 ? "bush" : "short_grass");
        }
    }

    // ---- the rim ----

    /** A fence round the gardens with lamps, unseen walls wherever there is nothing but air behind the edge, light at night. */
    private void rim() {
        int n = 0;
        for (int x = -31; x <= 31; x++) for (int z = 76; z <= 117; z++) {
            if (!inside(x, z)) continue;
            boolean edge = false;
            for (int a = -1; a <= 1; a++) for (int b = -1; b <= 1; b++) edge |= !inside(x + a, z + b);
            String o = at(x, T + 1, z);
            if (!edge || o != null && (o.contains("log") || o.contains("wood") || o.contains("stone") || o.contains("site") || o.contains("tuff") || o.contains("copper") || o.contains("quartz") || o.contains("pale") || o.contains("barrel"))) continue;
            s(x, T + 1, z, "spruce_fence");
            if (n++ % 9 == 4 && (at(x, T + 2, z) == null || at(x, T + 2, z).equals("barrier"))) s(x, T + 2, z, "waxed_copper_lantern[hanging=false]");
            // nobody gets on top of it, not even from a rock or a tree
            for (int y = T + 2; y <= T + 20; y++) soft(x, y, z, "barrier");
        }
        for (int x = -32; x <= 32; x++) for (int z = 54; z <= 118; z++) {
            if (inside(x, z)) continue;
            int low = 999;
            boolean open = z < 76;
            for (int a = -1; a <= 1; a++) for (int b = -1; b <= 1; b++) if (inside(x + a, z + b)) {
                low = Math.min(low, top(x + a, z + b));
                open |= !id(at(x + a, T + 1, z + b)).equals("spruce_fence");
            }
            if (low == 999) continue;
            int high = z < 76 ? T + 12 : open ? T + 20 : T + 3;
            for (int y = low + 1; y <= high; y++) soft(x, y, z, "barrier");
        }
        // behind the boards nobody goes: a hedge and unseen walls at both ends
        for (int sd = -1; sd <= 1; sd += 2) {
            for (int x = 26; x <= 31; x++) if (inside(sd * x, 76)) {
                s(sd * x, T, 76, "moss_block");
                s(sd * x, T + 1, 76, x % 2 == 0 ? "azalea" : "flowering_azalea");
                for (int y = T + 2; y <= T + 20; y++) soft(sd * x, y, 76, "barrier");
            }
            for (int x = 23; x <= 26; x++) for (int y = T + 1; y <= T + 12; y++) soft(sd * x, y, 61, "barrier");
        }
        // nor onto their roofs, from a tree, the gate or the roof of the hall
        for (int sd = -1; sd <= 1; sd += 2) for (int y = T + 8; y <= T + 20; y++) {
            for (int x = 21; x <= 31; x++) soft(sd * x, y, 77, "barrier");
            for (int z = 61; z <= 76; z++) soft(sd * 21, y, z, "barrier");
        }
        pockets();
        for (int x = -28; x <= 28; x += 4) for (int z = 76; z <= 117; z += 5) if (inside(x, z) && !hall(x, z)) for (int y = T + 2; y <= T + 4; y++) if (at(x, y, z) == null) {
            s(x, y, z, "light[level=12]");
            break;
        }
    }

    /** Shuts small places between fences and rocks that no way leads to, so that nobody gets stuck in them. */
    private void pockets() {
        boolean[][] seen = new boolean[2 * W + 1][ZN];
        ArrayDeque<int[]> q = new ArrayDeque<>();
        q.add(new int[]{25, 78});
        q.add(new int[]{-25, 78});
        while (!q.isEmpty()) {
            int[] c = q.poll();
            if (!inside(c[0], c[1]) || c[1] < 77 || seen[c[0] + W][c[1] - Z0] || shut(c[0], c[1])) continue;
            seen[c[0] + W][c[1] - Z0] = true;
            for (int d = 0; d < 4; d++) q.add(new int[]{c[0] + DX[d], c[1] + DZ[d]});
        }
        for (int x = -31; x <= 31; x++) for (int z = 77; z <= 117; z++) if (inside(x, z) && !hall(x, z) && !seen[x + W][z - Z0] && !shut(x, z)) for (int y = T + 1; y <= T + 20; y++) {
            String o = at(x, y, z);
            if (o == null || !full(o) && !o.contains("leaves") && !o.contains("fence")) s(x, y, z, y == T + 1 ? "azalea_leaves" + LEAF : "barrier");
        }
    }

    private boolean shut(int x, int z) {
        String o = at(x, T + 1, z);
        return o != null && (full(o) || o.contains("fence") || o.contains("_wall") || o.contains("leaves") || o.contains("azalea") || o.contains("stairs") || o.contains("barrier"));
    }

    // ---- what physics would do ----

    private static String id(String b) {
        return b == null ? "air" : b.indexOf('[') < 0 ? b : b.substring(0, b.indexOf('['));
    }

    private static boolean full(String b) {
        String i = id(b);
        for (String q : new String[]{"concrete", "planks", "bricks", "_log", "_wood", "quartz", "calcite", "tuff", "stone", "andesite", "cut_copper", "copper_block", "grate", "bulb", "wool", "barrel", "basalt"}) if (i.endsWith(q)) return true;
        return b != null && b.contains("type=double");
    }

    private static String val(String b, String k) {
        int i = b.indexOf(k + "=");
        if (i < 0) return "";
        int e = i + k.length() + 1, f = e;
        while (f < b.length() && b.charAt(f) != ',' && b.charAt(f) != ']') f++;
        return b.substring(e, f);
    }

    private static final String[] DIR = {"north", "east", "south", "west"};
    private static final int[] DX = {0, 1, 0, -1}, DZ = {-1, 0, 1, 0};

    private static int dir(String f) {
        for (int i = 0; i < 4; i++) if (DIR[i].equals(f)) return i;
        return 0;
    }

    private void finish(Put p) {
        for (var e : m.entrySet()) {
            int k = e.getKey(), x = (k >> 16) - 64, y = k >> 8 & 255, z = k & 255;
            String b = e.getValue(), i = id(b);
            if (i.equals("air")) continue;
            if (i.endsWith("_stairs")) b = b.replace("]", ",shape=" + bend(x, y, z, b) + "]");
            boolean wall = i.endsWith("_wall"), bars = i.endsWith("_bars"), fence = i.endsWith("_fence");
            if (wall || bars || fence) {
                StringBuilder t = new StringBuilder(i).append('[');
                String over = at(x, y + 1, z);
                int n = 0;
                boolean[] on = new boolean[4];
                for (int d = 0; d < 4; d++) {
                    String o = at(x + DX[d], y, z + DZ[d]), q = id(o);
                    on[d] = full(o) || (fence ? q.endsWith("_fence") : q.endsWith("_wall") || q.endsWith("_bars"));
                    if (on[d]) n++;
                    t.append(DIR[d]).append('=').append(wall ? on[d] ? full(over) ? "tall" : "low" : "none" : String.valueOf(on[d])).append(d < 3 ? "," : "");
                }
                boolean line = n == 2 && (on[0] && on[2] || on[1] && on[3]);
                b = t.append(wall ? ",up=" + (!line || over != null) : "").append(']').toString();
            }
            p.put(x, y, z, b);
        }
    }

    /** The shape of a stair by its neighbours, as the game works it out. */
    private String bend(int x, int y, int z, String b) {
        int f = dir(val(b, "facing"));
        String o = at(x + DX[f], y, z + DZ[f]);
        if (stairs(o, b)) {
            int g = dir(val(o, "facing"));
            if ((g - f & 1) == 1 && free(x, y, z, b, f, g + 2 & 3)) return g == (f + 3 & 3) ? "outer_left" : "outer_right";
        }
        o = at(x - DX[f], y, z - DZ[f]);
        if (stairs(o, b)) {
            int g = dir(val(o, "facing"));
            if ((g - f & 1) == 1 && free(x, y, z, b, f, g)) return g == (f + 3 & 3) ? "inner_left" : "inner_right";
        }
        return "straight";
    }

    private static boolean stairs(String o, String b) {
        return o != null && id(o).endsWith("_stairs") && val(o, "half").equals(val(b, "half"));
    }

    private boolean free(int x, int y, int z, String b, int f, int d) {
        String o = at(x + DX[d], y, z + DZ[d]);
        return !stairs(o, b) || dir(val(o, "facing")) != f;
    }
}
