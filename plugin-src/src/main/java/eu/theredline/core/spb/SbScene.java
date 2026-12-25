package eu.theredline.core.spb;

import java.util.Random;

/**
 * What lies round the Speed Builders islands: a sea with a reef far below them, the Guardian's temple rising out of it
 * under his pedestal, and a ring of old columns with arches. Drawn once per map version; the islands and the top of the
 * pedestal are laid again for every game (SpeedBuilders.build) and nothing here reaches into them.
 */
final class SbScene {
    /** Puts one block ("prismarine_bricks", with states where needed). */
    interface Put {
        void at(int x, int y, int z, String block);
    }

    static final int SEA = 74, BED = 66, R = 60;
    /** Where the pedestal, laid with the islands, takes over from the temple. */
    static final int PEDESTAL = SpeedBuilders.Y - 10;
    private static final int COLUMNS = 16, RING = 46, TOP = 113;
    private static final String[] CORAL = {"tube", "brain", "bubble", "fire", "horn"};

    private final Put p;
    private final Random r = new Random(4);

    private SbScene(Put p) {
        this.p = p;
    }

    static void draw(Put p) {
        SbScene s = new SbScene(p);
        s.sea();
        s.temple();
        s.columns();
        s.rocks();
    }

    /** Smooth hills and hollows, about -1 to 1. */
    private static double wave(double x, double z) {
        return (Math.sin(x * 0.13 + 1.3) + Math.cos(z * 0.11 - 0.6) + Math.sin((x + z) * 0.07 + 2) + Math.cos((x - z) * 0.09)) / 4;
    }

    private String stone() {
        int k = r.nextInt(10);
        return k < 5 ? "prismarine" : k < 8 ? "dark_prismarine" : k == 8 ? "stone" : "mossy_cobblestone";
    }

    /** The sea in a ragged ring of rock; its floor is sand with a reef on it. */
    private void sea() {
        for (int x = -R - 6; x <= R + 6; x++) for (int z = -R - 6; z <= R + 6; z++) {
            double d = Math.hypot(x, z), a = Math.atan2(z, x);
            double shore = R - 3 + 2.5 * Math.sin(5 * a + 1) + 1.5 * Math.sin(11 * a);
            if (d > shore + 5) continue;
            if (d > shore) {
                // the rim: highest in the middle of its width, falling away on both sides, the rock tapering below
                double in = 1 - Math.abs(d - shore - 2) / 3;
                int top = SEA + (int) Math.round(Math.max(0, in) * (2.5 + 2 * wave(x * 3, z * 3)));
                int down = BED - 1 - (int) Math.round(Math.max(0, in) * 5) + r.nextInt(2);
                for (int y = down; y <= top; y++) p.at(x, y, z, y == top && top > SEA ? (r.nextInt(3) == 0 ? "moss_block" : "sand") : y >= SEA - 1 ? "sandstone" : stone());
                if (top > SEA && r.nextInt(9) == 0) p.at(x, top + 1, z, r.nextInt(4) == 0 ? "fern" : "short_grass");
                continue;
            }
            int bed = BED + (int) Math.round(1.6 + 2.2 * wave(x, z) + Math.max(0, d - shore + 6) * 0.7);
            bed = Math.min(bed, SEA - 1);
            // the whole thing hangs in the sky: it gets thicker towards the middle
            int under = BED - 3 - (int) Math.round((1 - d / R) * 13) - r.nextInt(2);
            for (int y = under; y < bed - 1; y++) p.at(x, y, z, stone());
            p.at(x, bed - 1, z, "sandstone");
            p.at(x, bed, z, r.nextInt(12) == 0 ? "gravel" : "sand");
            for (int y = bed + 1; y <= SEA; y++) p.at(x, y, z, "water");
            boolean reef = wave(x * 1.7 + 40, z * 1.7) > 0.18;
            int k = r.nextInt(100);
            if (bed + 1 >= SEA || d < 17) continue;
            if (reef && k < 34) {
                String c = CORAL[r.nextInt(CORAL.length)];
                int h = 1 + r.nextInt(2);
                for (int i = 1; i <= h && bed + i < SEA; i++) p.at(x, bed + i, z, c + "_coral_block");
                if (bed + h + 1 < SEA) p.at(x, bed + h + 1, z, CORAL[r.nextInt(CORAL.length)] + (r.nextBoolean() ? "_coral" : "_coral_fan") + "[waterlogged=true]");
            } else if (reef && k < 46) p.at(x, bed + 1, z, "sea_pickle[pickles=" + (2 + r.nextInt(3)) + ",waterlogged=true]");
            else if (k < 8) p.at(x, bed + 1, z, "seagrass");
        }
    }

    /** Square steps with cut corners, out of the sea up to the pedestal: bricks, dark edges, lights. */
    private void temple() {
        int[][] steps = {{15, BED + 1, 77}, {12, 78, 81}, {9, 82, 85}, {6, 86, PEDESTAL - 1}};
        for (int[] s : steps) for (int x = -s[0]; x <= s[0]; x++) for (int z = -s[0]; z <= s[0]; z++) {
            int far = Math.max(Math.abs(x), Math.abs(z)), sum = Math.abs(x) + Math.abs(z);
            if (sum > s[0] * 2 - 3) continue;
            boolean edge = far == s[0] || sum >= s[0] * 2 - 4;
            // (hollow: nobody sees the inside)
            for (int y = s[1]; y <= s[2]; y++) {
                if (!edge && y < s[2] && far < s[0] - 1) continue;
                int along = Math.abs(Math.abs(x) == s[0] ? z : x);
                p.at(x, y, z, y == s[2] ? edge ? "dark_prismarine" : (x + z & 1) == 0 ? "prismarine_bricks" : "prismarine"
                        : edge && y == s[2] - 1 && along % 4 == 2 ? "sea_lantern" : edge && along % 4 == 0 ? "dark_prismarine" : "prismarine_bricks");
            }
        }
        // stairs up the middle of every side
        for (int[] s : steps) for (int i = 0; i <= s[2] - Math.max(s[1], SEA); i++) for (int w = -1; w <= 1; w++) {
            int y = s[2] - i, o = s[0] + 1 + i;
            for (int[] d : new int[][]{{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
                String face = d[0] > 0 ? "west" : d[0] < 0 ? "east" : d[1] > 0 ? "north" : "south";
                p.at(d[0] * o + d[1] * w, y, d[1] * o + d[0] * w, "prismarine_brick_stairs[facing=" + face + "]");
                for (int k = y - 1; k >= Math.max(s[1], SEA); k--) p.at(d[0] * o + d[1] * w, k, d[1] * o + d[0] * w, "prismarine_bricks");
            }
        }
        // fire bowls on the corners of the lowest two steps
        for (int[] s : new int[][]{steps[0], steps[1]}) for (int a : new int[]{-1, 1}) for (int b : new int[]{-1, 1}) {
            int c = s[0] - 3;
            for (int y = 1; y <= 3; y++) p.at(a * c, s[2] + y, b * c, "prismarine_wall");
            p.at(a * c, s[2] + 4, b * c, "dark_prismarine");
            p.at(a * c, s[2] + 5, b * c, "soul_campfire[lit=true]");
        }
    }

    /** Sixteen columns round the islands: whole ones carry arches, the others have broken off at some height. */
    private void columns() {
        boolean[] whole = new boolean[COLUMNS];
        int[][] at = new int[COLUMNS][];
        for (int i = 0; i < COLUMNS; i++) {
            double a = Math.PI * 2 * (i + 0.5) / COLUMNS;
            at[i] = new int[]{(int) Math.round(Math.cos(a) * RING), (int) Math.round(Math.sin(a) * RING)};
            whole[i] = i % 8 != 2 && i % 8 != 5;
            int top = whole[i] ? TOP : 88 + r.nextInt(14);
            column(at[i][0], at[i][1], top, whole[i]);
        }
        for (int i = 0; i < COLUMNS; i++) {
            int n = (i + 1) % COLUMNS;
            if (whole[i] && whole[n]) arch(at[i], at[n], i % 5 == 3);
        }
    }

    private void column(int cx, int cz, int top, boolean whole) {
        for (int y = BED - 2; y <= top; y++) for (int dx = -2; dx <= 2; dx++) for (int dz = -2; dz <= 2; dz++) {
            int sum = Math.abs(dx) + Math.abs(dz);
            boolean foot = y <= SEA + 3, head = whole && y >= top - 1;
            if (sum > (foot || head ? 3 : 2)) continue;
            // a broken one ends ragged
            if (!whole && y > top - 3 && r.nextInt(3) == 0 && sum > 0) continue;
            boolean band = (y - SEA) % 10 == 0;
            p.at(cx + dx, y, cz + dz, foot || head ? (y == SEA + 3 || y == top ? "dark_prismarine" : "prismarine_bricks")
                    : band ? "dark_prismarine" : r.nextInt(7) == 0 ? "prismarine" : "prismarine_bricks");
        }
        if (whole) {
            p.at(cx, top + 1, cz, "dark_prismarine");
            p.at(cx, top + 2, cz, "sea_lantern");
            p.at(cx, top + 3, cz, "prismarine_slab[type=bottom]");
        } else for (int i = 0; i < 5; i++) {
            // what fell off lies in the sea beside it
            int x = cx + r.nextInt(9) - 4, z = cz + r.nextInt(9) - 4;
            if (Math.abs(x - cx) < 3 && Math.abs(z - cz) < 3) continue;
            for (int y = SEA - 2; y <= SEA + r.nextInt(2); y++) p.at(x, y, z, r.nextBoolean() ? "prismarine_bricks" : "dark_prismarine");
        }
    }

    /** From the head of one column to the next, highest in the middle; some have lost their middle. */
    private void arch(int[] a, int[] b, boolean broken) {
        double len = Math.hypot(b[0] - a[0], b[1] - a[1]);
        for (double t = 0; t <= len; t += 0.25) {
            double f = t / len;
            if (broken && f > 0.36 && f < 0.7) continue;
            int y = TOP - 4 + (int) Math.round(Math.sin(f * Math.PI) * 4);
            double mx = a[0] + (b[0] - a[0]) * f, mz = a[1] + (b[1] - a[1]) * f;
            // two blocks wide, across the way it runs
            double ox = -(b[1] - a[1]) / len, oz = (b[0] - a[0]) / len;
            for (double w = -0.5; w <= 0.5; w += 0.5) {
                int x = (int) Math.round(mx + ox * w), z = (int) Math.round(mz + oz * w);
                for (int k = 0; k < 2; k++) p.at(x, y + k, z, k == 1 ? "dark_prismarine" : "prismarine_bricks");
            }
        }
        if (broken) return;
        // a light on a chain under the crown
        int x = (int) Math.round((a[0] + b[0]) / 2.0), z = (int) Math.round((a[1] + b[1]) / 2.0);
        for (int k = 1; k <= 3; k++) p.at(x, TOP - k, z, "iron_chain[axis=y]");
        p.at(x, TOP - 4, z, "sea_lantern");
    }

    /** A few small rocks drifting between the islands and the columns, grass on top. */
    private void rocks() {
        // (well clear of the islands: the ground round those is swept before every game)
        for (int i = 0; i < 12; i++) {
            double a = i < 8 ? Math.PI * 2 * (i + 0.5) / 8 : Math.PI * 2 * (i - 8) / 4, d = i < 8 ? 40 : 54;
            int cx = (int) Math.round(Math.cos(a) * d), cz = (int) Math.round(Math.sin(a) * d), y = 84 + (i * 7) % 11, s = 2 + i % 2;
            for (int dx = -s; dx <= s; dx++) for (int dz = -s; dz <= s; dz++) {
                double f = Math.hypot(dx, dz);
                if (f > s + 0.3) continue;
                int depth = 1 + (int) Math.round((s - f) * 1.4);
                for (int k = 0; k <= depth; k++) p.at(cx + dx, y - k, cz + dz, k == 0 ? "grass_block" : stone());
                if (r.nextInt(3) == 0) p.at(cx + dx, y + 1, cz + dz, r.nextInt(5) == 0 ? "blue_orchid" : "short_grass");
            }
        }
    }
}
