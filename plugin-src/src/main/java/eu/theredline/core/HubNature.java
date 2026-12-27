package eu.theredline.core;

import static eu.theredline.core.HubArt.patch;
import static eu.theredline.core.HubArt.slab;
import static eu.theredline.core.HubArt.slabTop;
import static eu.theredline.core.HubArt.stairs;
import static eu.theredline.core.HubArt.under;
import static eu.theredline.core.HubPlaza.*;
import static eu.theredline.core.HubStyle.*;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * The living part of the plaza: the island itself with its rock, the lake with its spring, the pier, the hut and the boat,
 * the gardens with the great red tree, the little islands round it and the airship. Trees are grown by the brushes at
 * the end of the class.
 */
final class HubNature {
    private static final long SEED = 2612;
    private static final int GX = -50, GZ = 42;
    /** Places for benches and stories the paths lead to: the ruin, the camp, the hives, the arbour, the view in the east. */
    private static final int[] RUIN = {-47, -24}, CAMP = {-41, 64}, HIVES = {-55, 14}, ARBOUR = {47, -21}, VIEW = {61, 23};
    /** The rock the spring comes out of and the pool under it. */
    private static final int[] SPRING = {58, 8}, POOL = {57, 14};
    /** Spots whose height is fixed (x, z, y of the ground, how far round it): hidden presents and the banks of the stream. */
    private static final double[][] PIN = {{-43, 8, 100, 3}, {38, -1, 100, 2}, {-31, 46, 100, 3}, {-48, 63, 102, 3}, {24, 61, 100, 2}, {-44, -29, 99, 3}, {54, 1, 100, 3}, {-56, 49, 102, 3}, {9, -46, 100, 2},
            {47, 20, 100, 4}, {-43, 38, 104, 2.5}, {14, 79, 99, 2}, {57, 14, 100, 6}, {55, 20, 100, 5}, {52, 26, 100, 5}, {61, 23, 101, 4}};
    /** Presents that lie in the gardens: x, y (where one stands), z. */
    private static final int[][] GIFT = {{-43, 101, 8}, {38, 101, -1}, {-31, 101, 46}, {-48, 103, 63}, {24, 101, 61}, {-44, 100, -29}, {-30, 101, -35}, {54, 101, 1}, {-56, 103, 49}, {9, 101, -46}, {47, 101, 20}, {-43, 105, 38}, {14, 100, 79}};

    private final HubArt a;
    private final PkCanvas c;
    /** Columns with a path or something built on them: no trees, no flowers there. */
    private final Set<Long> busy = new HashSet<>();

    HubNature(HubArt a) {
        this.a = a;
        this.c = a.c;
    }

    // ---------------------------------------------------------------- the island

    /** 0 in the middle of the island, 1 on its shore. */
    static double shore(int x, int z) {
        int i = cell(x, z);
        if (i < 0) return 2;
        double s = SHORE[i];
        if (s == 0) SHORE[i] = (float) (s = shoreAt(x, z));
        return s;
    }

    /** What shore() and ground() have worked out so far: they are asked for the same columns over and over. */
    private static final float[] SHORE = new float[256 * 256];
    private static final short[] GROUND = new short[256 * 256];

    private static int cell(int x, int z) {
        return x < -128 || z < -128 || x > 127 || z > 127 ? -1 : (x + 128) * 256 + z + 128;
    }

    private static double shoreAt(int x, int z) {
        return Math.hypot(x / 70.0, (z - 11) / 74.0) + (PkCanvas.fbm(x * 0.045, z * 0.045, SEED, 3) - 0.5) * 0.3;
    }

    /** How far outside the paved and built parts a spot is (0 inside). */
    private static double wild(int x, int z) {
        double ax = Math.abs(x), d = 1e9;
        double[][] boxes = {{37, -44, 28}, {23, 28, 78}};
        for (double[] b : boxes) {
            double dx = Math.max(0, ax - b[0]), dz = Math.max(0, Math.max(b[1] - z, z - b[2]));
            d = Math.min(d, Math.hypot(dx, dz));
        }
        return d;
    }

    private static double hump(double x, double z, double cx, double cz, double rx, double rz) {
        return Math.exp(-(Math.pow((x - cx) / rx, 2) + Math.pow((z - cz) / rz, 2)));
    }

    /** Slopes gathered into ledges {@code step} apart, with flat meadows between them. */
    private static double ledges(double h, double step) {
        double v = h / step, i = Math.floor(v), f = Math.max(0, Math.min(1, (v - i - 0.36) / 0.28));
        return (i + f * f * (3 - 2 * f)) * step;
    }

    /** The y of the grass. */
    static int ground(int x, int z) {
        int i = cell(x, z);
        if (i < 0) return F - 4;
        int g = GROUND[i];
        if (g == 0) GROUND[i] = (short) (g = groundAt(x, z));
        return g;
    }

    private static int groundAt(int x, int z) {
        // the meadows run out level towards the shore
        double s = shore(x, z), w = Math.min(1, wild(x, z) / 9) * Math.max(0, Math.min(1, (0.92 - s) / 0.16)), h = w * (PkCanvas.fbm(x * 0.032, z * 0.032, SEED + 40, 2) - 0.45) * 6;
        h += 2.6 * hump(x, z, RUIN[0], RUIN[1] - 1, 10, 9) + 2.4 * hump(x, z, ARBOUR[0] + 2, ARBOUR[1] - 1, 9, 9);
        double hill = hump(x, z, GX, GZ, 13, 14);
        h = ledges(h, 2) + ledges(6.5 * hill + (PkCanvas.fbm(x * 0.13, z * 0.13, SEED + 41, 2) - 0.5) * 3 * Math.min(1, 3 * hill) * (1 - hill), 2);
        // flat round the lake
        double l = Math.hypot((x - LAKE_X) / 19.0, (z - LAKE_Z) / 19.0);
        if (l < 1.25) h *= Math.max(0, (l - 0.95) / 0.3);
        if (s > 0.92) h -= (s - 0.92) * 20;
        for (double[] p : PIN) {
            double t = Math.exp(-Math.pow(Math.hypot(x - p[0], z - p[1]) / p[3], 4));
            h = h * (1 - t) + (p[2] - F) * t;
        }
        return F + (int) Math.round(h);
    }

    /** The great tongues of rock that hang down: x, z, radius, how much deeper. */
    private static final int[][] TONGUE = {{4, 8, 26, 17}, {-34, -14, 17, 20}, {33, -22, 15, 15}, {-30, 40, 19, 17}, {30, 46, 17, 19}, {2, -40, 15, 12}, {4, 62, 16, 14}, {50, 12, 11, 12}, {-56, 14, 11, 10}};

    void island() {
        for (int x = c.x0; x < c.x0 + c.sx; x++) for (int z = c.z0; z < c.z0 + c.sz; z++) {
            double s = shore(x, z);
            if (s >= 1) continue;
            int top = ground(x, z), low = top;
            for (int[] d : new int[][]{{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) if (shore(x + d[0], z + d[1]) < 1) low = Math.min(low, ground(x + d[0], z + d[1]));
            double deep = 4 + 21 * Math.pow(1 - s, 0.6) * (0.65 + PkCanvas.fbm(x * 0.06, z * 0.06, SEED + 7, 2) * 0.8);
            for (int[] t : TONGUE) deep += t[3] * Math.pow(Math.max(0, 1 - Math.hypot(x - t[0], z - t[1]) / t[2] + (PkCanvas.noise(x * 0.16, z * 0.16, SEED + 8) - 0.5) * 0.4), 1.15);
            deep = ledges(deep + PkCanvas.noise(x * 0.3, z * 0.3, SEED + 9) * 2.4, 5);
            int bottom = (int) Math.max(c.y0 + 3, top - deep), soil = s > 0.93 ? 1 : 2 + (PkCanvas.hash(x, z, 4) > 0.5 ? 1 : 0);
            boolean cliff = top - low >= 2;
            for (int y = bottom; y <= top; y++) {
                int d = top - y;
                c.set(x, y, z, d == 0 ? "grass_block" : cliff && y > low ? crag(x, y, z, false) : d <= soil ? "dirt" : rock(x, y, z, top));
            }
            // what hangs down from it: teeth of rock under the tongues, roots and glowing vines near the shore
            double v = PkCanvas.hash(x, z, 13);
            int len = 1 + (int) (PkCanvas.hash(z, x, 14) * 5);
            if (s > 0.72 && v < 0.05) for (int k = 1; k <= len + 2; k++) c.soft(x, bottom - k, z, k == len + 2 ? "cave_vines[berries=true]" : "cave_vines_plant[berries=" + (PkCanvas.hash3(x, k, z, 15) < 0.4) + "]");
            else if (v < 0.09) c.soft(x, bottom - 1, z, "hanging_roots");
            else if (s < 0.6 && v < 0.12) for (int k = 1; k <= len; k++) c.soft(x, bottom - k, z, rock(x, bottom - k, z, top));
        }
    }

    // ---------------------------------------------------------------- the lake

    private static double lakeEdge(int x, int z) {
        return Math.hypot((x - LAKE_X) / 13.5, (z - LAKE_Z) / 14.5) + (PkCanvas.fbm(x * 0.12, z * 0.12, 131, 2) - 0.5) * 0.28;
    }

    /** The middle of the stream from the pool to the lake. */
    private static double stream(int z) {
        return POOL[0] - (z - POOL[1]) * 0.45 + Math.sin((z - POOL[1]) * 0.55) * 1.3;
    }

    private static boolean wet(int x, int z) {
        if (Math.hypot(x - POOL[0], (z - POOL[1]) * 1.15) < 3.7 + (PkCanvas.noise(x * 0.5, z * 0.5, 139) - 0.5)) return true;
        return z >= POOL[1] && z < LAKE_Z - 10 && Math.abs(x + 0.5 - stream(z)) < 1.5 || lakeEdge(x, z) < 1;
    }

    void lake() {
        for (int x = 28; x <= 70; x++) for (int z = 6; z <= 64; z++) {
            boolean wet = wet(x, z);
            boolean bank = false;
            for (int dx = -2; dx <= 2; dx++) for (int dz = -2; dz <= 2; dz++) bank |= wet(x + dx, z + dz);
            if (!bank || shore(x, z) > 0.98 || paved(x, z)) continue;
            int g = ground(x, z);
            if (wet) {
                double e = lakeEdge(x, z);
                int depth = e < 1 ? 1 + (int) ((1 - e) * 7) : 1;
                for (int y = F - 1; y <= g + 2; y++) c.clear(x, y, z);
                for (int y = F - 2 - depth; y <= F - 1; y++) c.set(x, y, z, y <= F - 1 - depth ? patch(x, y, z, 4, 132, "sand", "gravel", "clay", "sand") : "water");
                if (c.empty(x, F - 3 - depth, z)) c.set(x, F - 3 - depth, z, "stone");
                double lily = PkCanvas.noise(x * 0.22, z * 0.22, 133);
                if (e > 0.45 && e < 1 && lily > 0.68 && PkCanvas.hash(x, z, 133) < 0.5) c.set(x, F, z, "lily_pad");
                if (depth > 1 && PkCanvas.noise(x * 0.3, z * 0.3, 134) > 0.5 && PkCanvas.hash(x, z, 134) < 0.5) c.set(x, F - depth, z, "seagrass");
                continue;
            }
            // the shore: beaches, stones and grass in long stretches
            double kind = PkCanvas.fbm(x * 0.09, z * 0.09, 135, 2);
            boolean first = wet(x + 1, z) || wet(x - 1, z) || wet(x, z + 1) || wet(x, z - 1);
            if (g > F) for (int y = F + 1; y <= g + 1; y++) c.clear(x, y, z);
            if (c.empty(x, F - 1, z)) c.set(x, F - 1, z, "stone");
            if (c.empty(x, F - 2, z)) c.set(x, F - 2, z, "stone");
            String b = kind < 0.42 ? PkCanvas.hash(x, z, 5) < 0.75 ? "sand" : "gravel" : kind < 0.56 ? "grass_block" : first ? patch(x, F, z, 3, 136, "mossy_cobblestone", "stone", "andesite") : "grass_block";
            c.set(x, F, z, b);
            if (!first) continue;
            double reed = PkCanvas.noise(x * 0.25, z * 0.25, 137);
            if (kind < 0.56 && reed > 0.64 && PkCanvas.hash(x, z, 137) < 0.55 && Math.hypot(x - 40, z - 30) > 7) {
                // reeds stand with their feet at the height of the water
                c.set(x, F - 1, z, "sand");
                c.clear(x, F, z);
                for (int k = 0; k <= 1 + (int) (PkCanvas.hash(z, x, 137) * 2.5); k++) c.set(x, F + k, z, "sugar_cane");
            }
            else if (kind >= 0.56 && PkCanvas.hash(x, z, 138) < 0.22) c.set(x, F + 1, z, PkCanvas.hash(z, x, 138) < 0.5 ? slab("mossy_cobblestone") : "mossy_cobblestone");
        }
        spring();
        falls();
        way();
        pier();
        hut(33, 31);
        boat(52, 47);
        // stones in the shallows
        for (int[] r : new int[][]{{57, 51}, {56, 52}, {55, 53}, {42, 52}, {43, 53}, {55, 32}, {56, 33}}) if ("water".equals(c.get(r[0], F - 1, r[1]))) {
            for (int y = F - 5; y <= F - 1; y++) if ("water".equals(c.get(r[0], y, r[1]))) c.set(r[0], y, r[1], "mossy_cobblestone");
            c.set(r[0], F, r[1], (r[0] & 1) == 0 ? "andesite" : slab("mossy_cobblestone"));
        }
    }

    /** Walls nobody sees round falling water, so it can never run anywhere else. */
    private void seal(List<int[]> water) {
        for (int[] w : water) for (int[] d : new int[][]{{1, 0, 0}, {-1, 0, 0}, {0, 0, 1}, {0, 0, -1}, {0, -1, 0}}) c.soft(w[0] + d[0], w[1] + d[1], w[2] + d[2], "barrier");
    }

    /** A cliff of mossy rock over the pool, the spring falls out of it. */
    private void spring() {
        int cx = SPRING[0], cz = SPRING[1];
        for (int x = -8; x <= 8; x++) for (int z = -6; z <= 5; z++) {
            double d = Math.hypot(x / 7.5, (z + 0.5) / 5.0) + (PkCanvas.fbm((cx + x) * 0.24, (cz + z) * 0.24, 161, 2) - 0.5) * 0.9;
            int h = (int) Math.min(8, Math.round(ledges(10 * (1 - d) + 2, 3)));
            if (d > 1 || h < 1 || wet(cx + x, cz + z) || shore(cx + x, cz + z) > 0.97) continue;
            int g = ground(cx + x, cz + z);
            for (int y = g - 1; y <= F + h; y++) c.set(cx + x, y, cz + z, y == F + h && h < 5 ? "grass_block" : wetRock(cx + x, y, cz + z, y == F + h));
        }
        List<int[]> w = new ArrayList<>();
        int front = POOL[1] - 3;
        for (int x = POOL[0] - 1; x <= POOL[0]; x++) {
            for (int y = F - 1; y <= F + 5; y++) {
                // the wall behind and beside it
                for (int dz = -3; dz <= -1; dz++) c.set(x, y, front + dz, y == F + 5 && dz > -3 ? "water" : wetRock(x, y, front + dz, false));
                w.add(new int[]{x, y, front});
            }
            c.set(x, F + 6, front - 3, "mossy_cobblestone");
            for (int dz = -2; dz <= -1; dz++) w.add(new int[]{x, F + 5, front + dz});
        }
        for (int[] q : w) c.set(q[0], q[1], q[2], q[2] == front && q[1] > F - 1 ? q[1] == F + 5 ? "water" : "water[level=8]" : "water");
        for (int s : new int[]{POOL[0] - 2, POOL[0] + 1}) for (int y = F - 1; y <= F + 6 - (s & 1); y++) for (int dz = -3; dz <= 0; dz++) c.set(s, y, front + dz, wetRock(s, y, front + dz, y == F + 6));
        seal(w);
        // ledges step down on both sides of it, green on every one
        for (int[] q : new int[][]{{-3, 0, 5}, {-3, 1, 3}, {-4, 0, 4}, {-4, 1, 2}, {-5, 0, 2}, {-5, 1, 1}, {2, 0, 4}, {2, 1, 2}, {3, 0, 3}, {3, 1, 1}, {4, 0, 2}, {1, 1, 1}, {-2, 1, 1}}) {
            int x = POOL[0] + q[0], z = front + q[1];
            if (paved(x, z)) continue;
            for (int y = F - 2; y <= F + q[2]; y++) c.set(x, y, z, wetRock(x, y, z, y == F + q[2]));
            for (int y = F + q[2] + 1; y <= F + q[2] + 2; y++) if (q[1] == 1) c.clear(x, y, z);
            if (PkCanvas.hash(x, z, 167) < 0.45) c.soft(x, F + q[2] + 1, z, PkCanvas.hash(z, x, 168) < 0.5 ? LEAF_BLOOM : LEAF_HEDGE);
        }
        // vines hang down the bare faces
        int[][] side = {{0, 1}, {1, 0}, {-1, 0}, {0, -1}};
        String[] to = {"north", "west", "east", "south"};
        for (int x = cx - 9; x <= cx + 9; x++) for (int z = cz - 7; z <= cz + 7; z++) for (int y = F + 8; y > F + 2; y--) for (int i = 0; i < 4; i++) {
            int vx = x + side[i][0], vz = z + side[i][1];
            if (PkCanvas.hash3(x, y, z, 169) > 0.16 || !HubArt.full(c.get(x, y, z)) || !c.empty(vx, y, vz) || wet(vx, vz) && Math.abs(vx - POOL[0]) < 2) continue;
            for (int k = 0; k < 2 + (int) (PkCanvas.hash(vx, vz, 170) * 3) && c.empty(vx, y - k, vz); k++) c.set(vx, y - k, vz, "vine[" + to[i] + "=true]");
        }
        for (int[] q : w) busy(q[0], q[2], 3);
        busy(POOL[0], POOL[1], 4);
    }

    /** Where the lake runs over the edge of the island. */
    private void falls() {
        int z0 = 45, edge = 60;
        while (edge < 80 && (shore(edge, z0) < 1 || shore(edge, z0 - 1) < 1 || shore(edge, z0 + 1) < 1)) edge++;
        int start = LAKE_X;
        while (wet(start, z0)) start++;
        for (int x = start - 2; x < edge; x++) for (int z = z0 - 3; z <= z0 + 3; z++) {
            int d = Math.abs(z - z0);
            if (d <= 1) {
                for (int y = F - 1; y <= F + 3; y++) c.clear(x, y, z);
                c.set(x, F - 1, z, "water");
                for (int y = F - 4; y <= F - 2; y++) if (!"water".equals(c.get(x, y, z)) || x >= start) c.set(x, y, z, "stone");
            } else if (d == 2 && !wet(x, z)) {
                for (int y = F - 4; y <= F; y++) c.set(x, y, z, patch(x, y, z, 3, 165, "mossy_cobblestone", "stone", "andesite"));
                if (PkCanvas.hash(x, z, 166) < 0.4) c.set(x, F + 1, z, "mossy_cobblestone");
            }
        }
        List<int[]> w = new ArrayList<>();
        // a rock parts it, crags frame it, a trickle beside it
        for (int[] q : new int[][]{{0, -10, -13}, {-2, -1, -5}, {2, -1, -7}, {-3, -4, -8}, {3, -8, -11}, {-2, -14, -16}}) for (int y = F + q[1]; y >= F + q[2]; y--) for (int x = edge; x > edge - 8; x--) {
            if (x < edge && !c.empty(x, y, z0 + q[0])) break;
            c.set(x, y, z0 + q[0], wetRock(x, y, z0 + q[0], y == F + q[1]));
        }
        int[][] run = {{-1, -1, -26}, {0, -1, -9}, {1, -1, -33}, {4, -5, -19}};
        for (int[] q : run) for (int y = F + q[1]; y >= F + q[2]; y--) {
            int k = q[0];
            c.set(edge, y, z0 + k, y == F + q[1] ? "water" : "water[level=8]");
            w.add(new int[]{edge, y, z0 + k});
        }
        seal(w);
    }

    /** From the last arch of the arcade down to the pier. */
    private void way() {
        int[][] way = {{36, 22}, {37, 24}, {38, 27}, {39, 30}, {39, 32}};
        for (int i = 0; i + 1 < way.length; i++) for (int k = 0; k <= 4; k++) {
            double t = k / 4.0;
            int px = (int) Math.round(way[i][0] + (way[i + 1][0] - way[i][0]) * t), pz = (int) Math.round(way[i][1] + (way[i + 1][1] - way[i][1]) * t);
            for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) {
                for (int y = F + 1; y <= F + 4; y++) c.clear(px + dx, y, pz + dz);
                if (!paved(px + dx, pz + dz)) c.set(px + dx, F, pz + dz, patch(px + dx, F, pz + dz, 3, 138, "sandstone", "cut_sandstone", "smooth_sandstone", "packed_mud"));
                busy(px + dx, pz + dz, 1);
            }
        }
    }

    private void pier() {
        for (int k = 0; k <= 12; k++) for (int w = -1; w <= 1; w++) {
            int px = k <= 5 ? 39 + w : 34 + k, pz = k <= 5 ? 33 + k : 38 + w;
            c.set(px, F, pz, "spruce_planks");
            for (int y = F + 1; y <= F + 3; y++) c.clear(px, y, pz);
        }
        // the head of the pier is wider
        for (int z = 36; z <= 40; z++) for (int x = 45; x <= 49; x++) {
            if (Math.abs(z - 38) == 2 && x == 45) continue;
            for (int y = F + 1; y <= F + 3; y++) c.clear(x, y, z);
            c.set(x, F, z, Math.abs(z - 38) == 2 || x == 49 ? "stripped_spruce_log[axis=" + (x == 49 ? "z" : "x") + "]" : "spruce_planks");
        }
        for (int[] p : new int[][]{{37, 33, 1}, {41, 34, 0}, {37, 39, 1}, {42, 40, 0}, {44, 36, 0}, {49, 36, 1}, {49, 40, 1}}) {
            for (int y = F - 5; y <= F; y++) c.set(p[0], y, p[1], "stripped_spruce_log[axis=y]");
            c.set(p[0], F + 1, p[1], p[2] == 1 ? POST_LIGHT : slab("spruce"));
            if (p[2] == 1) c.set(p[0], F + 2, p[1], LAMP);
        }
        c.set(37, F, 34, "spruce_planks");
        // a seat, the catch and a ladder down to the water
        c.set(45, F + 1, 37, "barrel[facing=up]");
        c.set(41, F + 1, 39, "composter[level=3]");
        c.set(49, F - 1, 38, "water");
        c.set(47, F + 1, 40, stairs("spruce", "south"));
        c.set(46, F + 1, 40, stairs("spruce", "south"));
        // a rowing boat tied to it
        int bx = 44, bz = 43;
        for (int x = -2; x <= 2; x++) for (int z = -1; z <= 1; z++) {
            if (Math.abs(x) == 2 && z != 0) continue;
            if (!"water".equals(c.get(bx + x, F - 1, bz + z))) continue;
            c.set(bx + x, F - 1, bz + z, "spruce_planks");
            if (Math.abs(x) == 2) c.set(bx + x, F, bz, slab("spruce"));
            else if (z != 0) c.set(bx + x, F, bz + z, slab("spruce"));
        }
        for (int x = 36; x <= 50; x++) for (int z = 32; z <= 44; z++) busy.add(key(x, z));
    }

    /** The fisherman's hut on the shore: a stone foot, walls of logs, a steep shingled roof with a smoking chimney. */
    private void hut(int cx, int cz) {
        int x1 = cx - 3, x2 = cx + 3, z1 = cz - 2, z2 = cz + 3;
        for (int x = x1 - 1; x <= x2 + 1; x++) for (int z = z1 - 1; z <= z2 + 1; z++) busy.add(key(x, z));
        for (int x = x1; x <= x2; x++) for (int z = z1; z <= z2; z++) {
            for (int y = F - 2; y <= F - 1; y++) c.set(x, y, z, "cobblestone");
            for (int y = F + 1; y <= F + 11; y++) c.clear(x, y, z);
            boolean ex = x == x1 || x == x2, ez = z == z1 || z == z2;
            c.set(x, F, z, ex || ez ? "stone_bricks" : "spruce_planks");
            if (!ex && !ez) continue;
            for (int y = F + 1; y <= F + 4; y++) c.set(x, y, z, ex && ez ? "stripped_dark_oak_log[axis=y]" : y == F + 1 ? patch(x, y, z, 3, 171, "cobblestone", "mossy_cobblestone", "cobblestone", "stone_bricks") : y == F + 4 ? "stripped_dark_oak_log[axis=" + (ex ? "z" : "x") + "]" : "spruce_planks");
        }
        // windows with shutters and boxes of flowers
        for (int x : new int[]{cx - 1, cx, cx + 1}) {
            c.set(x, F + 3, z2, x == cx ? GLASS_PANE : "spruce_planks");
            c.set(x, F + 2, z2, x == cx ? GLASS_PANE : "spruce_planks");
        }
        for (int s : new int[]{-1, 1}) for (int y = F + 2; y <= F + 3; y++) c.set(cx + s, y, z2 + 1, "dark_oak_trapdoor[facing=south,open=true,half=" + (y == F + 2 ? "bottom" : "top") + "]");
        c.set(cx, F + 1, z2 + 1, "grass_block");
        c.set(cx, F + 2, z2 + 1, "red_tulip");
        c.set(x1, F + 2, cz, GLASS_PANE);
        c.set(x1, F + 3, cz, GLASS_PANE);
        c.set(x1, F + 2, cz + 1, GLASS_PANE);
        c.set(x1, F + 3, cz + 1, GLASS_PANE);
        // the door on the side of the lake, a little roof over it
        for (int z = cz; z <= cz + 1; z++) for (int y = F + 1; y <= F + 2; y++) c.clear(x2, y, z);
        for (int z = cz; z <= cz + 1; z++) c.set(x2, F + 3, z, "stripped_dark_oak_log[axis=z]");
        c.set(x2 + 1, F + 3, cz - 1, LAMP_HANGING);
        c.set(x2 + 1, F + 4, cz - 1, slabTop("dark_oak"));
        // the roof: ridge along z, eaves one block out, darker at the bottom
        for (int k = 0; k <= 4; k++) for (int z = z1 - 1; z <= z2 + 1; z++) {
            String m = k < 2 ? "dark_oak" : "spruce";
            int l = x1 - 1 + k, r = x2 + 1 - k, y = F + 4 + k;
            if (k == 4) {
                c.set(cx, y, z, "dark_oak_planks");
                c.set(cx, y + 1, z, slab("dark_oak"));
                break;
            }
            c.set(l, y, z, stairs(m, "east"));
            c.set(r, y, z, stairs(m, "west"));
            if (z == z1 - 1 || z == z2 + 1) {
                c.set(l + 1, y, z, under("dark_oak", "west"));
                c.set(r - 1, y, z, under("dark_oak", "east"));
            } else if (z == z1 || z == z2) for (int x = l + 1; x < r; x++) if (k > 0) c.set(x, y, z, x == cx && k == 1 ? GLASS_PANE : "spruce_planks");
        }
        for (int z = z1 - 1; z <= z2 + 1; z++) {
            c.set(cx, F + 8, z, "dark_oak_planks");
            c.set(cx, F + 9, z, slab("dark_oak"));
        }
        for (int z = z1 + 1; z < z2; z++) c.set(cx, F + 7, z, z == cz ? "stripped_dark_oak_log[axis=z]" : "spruce_planks");
        c.set(cx, F + 6, cz, LAMP_HANGING);
        // the chimney
        for (int y = F + 1; y <= F + 9; y++) c.set(cx - 1, y, z1, y < F + 5 ? "stone_bricks" : patch(cx, y, z1, 2, 172, "bricks", "mud_bricks"));
        c.set(cx - 1, F + 10, z1, "campfire[lit=true,signal_fire=false]");
        // inside and in front of it
        c.set(cx - 1, F + 1, z1 + 1, "smoker[facing=south,lit=true]");
        c.set(cx - 2, F + 1, z1 + 1, "barrel[facing=up]");
        c.set(cx - 2, F + 2, z1 + 1, "barrel[facing=south]");
        c.set(cx - 2, F + 1, z2 - 1, "crafting_table");
        c.set(cx - 1, F + 1, z2 - 1, "barrel[facing=up]");
        c.set(cx + 4, F + 1, cz + 3, "barrel[facing=up]");
        c.set(cx + 4, F + 1, cz - 2, "barrel[facing=south]");
        c.clear(cx + 4, F + 1, cz - 1);
        c.clear(cx + 4, F + 1, cz);
        // nets drying on a frame at the back
        for (int k = -2; k <= 2; k++) c.set(cx + k, F + 1 + (Math.abs(k) == 2 ? 0 : 1), z2 + 4, Math.abs(k) == 2 ? POST_LIGHT : "cobweb");
        for (int s : new int[]{-2, 2}) for (int y = F + 1; y <= F + 3; y++) c.set(cx + s, y, z2 + 4, POST_LIGHT);
        for (int k = -1; k <= 1; k++) c.set(cx + k, F + 3, z2 + 4, POST_LIGHT);
        for (int k = -2; k <= 2; k++) busy(cx + k, z2 + 4, 1);
    }

    /** The fishing boat at anchor: a red and white hull, a cabin aft and a full sail. */
    private void boat(int cx, int cz) {
        int[] half = {0, 1, 2, 2, 2, 2, 2, 1};
        for (int i = 0; i < half.length; i++) for (int w = -half[i]; w <= half[i]; w++) {
            int x = cx - 4 + i, z = cz + w;
            boolean rim = Math.abs(w) == half[i] || i == half.length - 1;
            c.set(x, F - 1, z, rim ? "red_concrete" : "spruce_planks");
            for (int y = F; y <= F + 2; y++) c.clear(x, y, z);
            if (rim) c.set(x, F, z, i == 0 ? "smooth_quartz" : slab("smooth_quartz"));
        }
        c.set(cx - 5, F, cz, stairs("smooth_quartz", "east"));
        for (int y = F; y <= F + 9; y++) c.set(cx, y, cz, BEAM_Y);
        for (int y = F + 2; y <= F + 8; y++) {
            int len = 1 + (int) Math.round((F + 9 - y) * 0.7);
            for (int k = 1; k <= len; k++) c.set(cx + k, y, cz, (y & 1) == 0 ? "white_wool" : "red_wool");
        }
        for (int k = 1; k <= 5; k++) c.soft(cx + k, F + 1, cz, k == 5 ? slabTop("dark_oak") : "dark_oak_slab[type=top]");
        c.set(cx, F + 10, cz, LAMP);
        c.set(cx - 1, F + 8, cz, "red_wool");
        c.set(cx - 1, F, cz + 1, "barrel[facing=up]");
    }

    // ---------------------------------------------------------------- gardens

    private static long key(int x, int z) {
        return (long) (x + 5000) << 20 | z + 5000;
    }

    private void busy(int x, int z, int r) {
        for (int dx = -r; dx <= r; dx++) for (int dz = -r; dz <= r; dz++) busy.add(key(x + dx, z + dz));
    }

    void gardens() {
        paths();
        greatTree(GX, GZ);
        ruin(RUIN[0], RUIN[1]);
        camp(CAMP[0], CAMP[1]);
        hives(HIVES[0], HIVES[1]);
        arbour(ARBOUR[0], ARBOUR[1]);
        view(VIEW[0], VIEW[1]);
        bridge();
        groves();
        crags();
        hedges();
        soften();
        gifts();
        bury();
        meadow();
    }

    private void paths() {
        path(-24, 36, -40, 40, 1.5);
        path(-40, 40, -45, 29, -1.5);
        path(-45, 29, -44, 6, 2.5);
        path(-44, 6, -45, -16, -2.5);
        path(-45, 17, HIVES[0] + 3, HIVES[1] + 1, 0.5);
        path(-39, 41, -36, 54, 1.5);
        path(-36, 54, CAMP[0] + 2, CAMP[1] - 5, 1);
        path(38, 20, 45, 8, 1.5);
        path(45, 8, 45, -15, 2);
        path(42, 16, 51, 19, -1);
        path(58, 19, VIEW[0] - 1, VIEW[1] - 1, 0.5);
    }

    private void path(int x1, int z1, int x2, int z2, double bow) {
        double len = Math.hypot(x2 - x1, z2 - z1);
        int n = (int) Math.ceil(len * 1.5);
        Set<Long> cells = new HashSet<>();
        for (int i = 0; i <= n; i++) {
            double t = i / (double) n, bend = Math.sin(t * Math.PI) * bow;
            double px = x1 + (x2 - x1) * t + (z2 - z1) / len * bend, pz = z1 + (z2 - z1) * t - (x2 - x1) / len * bend;
            for (int dx = -2; dx <= 2; dx++) for (int dz = -2; dz <= 2; dz++) {
                int x = (int) Math.round(px) + dx, z = (int) Math.round(pz) + dz;
                double d = Math.hypot(x - px, z - pz);
                if (d > 2.1 || shore(x, z) > 0.95) continue;
                busy.add(key(x, z));
                int y = ground(x, z);
                if (!"grass_block".equals(c.get(x, y, z)) || !c.empty(x, y + 1, z)) continue;
                if (d < 1.45) {
                    c.set(x, y, z, trail(x, z));
                    cells.add(key(x, z));
                } else if (PkCanvas.noise(x * 0.6, z * 0.6, 143) > 0.78) c.set(x, y, z, "coarse_dirt");
            }
            if (i % 14 == 7 && i < n - 4) {
                int s = (i / 14 & 1) == 0 ? 1 : -1;
                post((int) Math.round(px + (z2 - z1) / len * 2.4 * s), (int) Math.round(pz - (x2 - x1) / len * 2.4 * s));
            }
        }
        // half a step where it climbs
        for (long k : cells) {
            int x = (int) (k >> 20) - 5000, z = (int) (k & 0xFFFFF) - 5000, y = ground(x, z);
            boolean up = false;
            for (int[] d : new int[][]{{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) up |= cells.contains(key(x + d[0], z + d[1])) && ground(x + d[0], z + d[1]) == y + 1;
            if (up) {
                c.set(x, y, z, "packed_mud");
                c.soft(x, y + 1, z, slab("stone_brick"));
            }
        }
    }

    /** Trodden earth, a bare patch here and there. */
    private static String trail(int x, int z) {
        return PkCanvas.fbm(x * 0.3, z * 0.3, 142, 2) > 0.76 ? "coarse_dirt" : "dirt_path";
    }

    /** Weathered rock: stone in broad beds, moss where it lies flat. */
    private static String crag(int x, int y, int z, boolean top) {
        if (top && PkCanvas.fbm(x * 0.35, z * 0.35, 151, 2) > 0.5) return "moss_block";
        double v = PkCanvas.fbm(x * 0.1 + y * 0.05, z * 0.1 + y * 0.22, 152, 2);
        return v > 0.6 ? "andesite" : v < 0.36 ? "tuff" : PkCanvas.hash3(x, y, z, 153) < 0.07 ? "mossy_cobblestone" : "stone";
    }

    /** Rock that never dries: moss and mossy cobble over stone and tuff. */
    private static String wetRock(int x, int y, int z, boolean top) {
        if (top) return PkCanvas.hash(x, z, 154) < 0.75 ? "moss_block" : "mossy_cobblestone";
        double v = PkCanvas.fbm(x * 0.22 + y * 0.12, z * 0.22 + y * 0.3, 155, 2);
        return v > 0.5 ? "mossy_cobblestone" : v < 0.36 ? "tuff" : v < 0.43 ? "andesite" : "stone";
    }

    /** Where the ground goes down a step the side would show bare earth: moss, rock and plants break the edge up. */
    private void soften() {
        for (int x = -74; x <= 74; x++) for (int z = -66; z <= 90; z++) {
            int y = ground(x, z);
            if (!"grass_block".equals(c.get(x, y, z))) continue;
            boolean down = false, up = false;
            for (int[] d : new int[][]{{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
                int g = ground(x + d[0], z + d[1]);
                down |= g < y && c.empty(x + d[0], y, z + d[1]);
                up |= g > y;
            }
            double n = PkCanvas.fbm(x * 0.17, z * 0.17, 156, 2), v = PkCanvas.hash(x, z, 157);
            if (down) {
                if (n > 0.5) c.set(x, y, z, "moss_block");
                else if (n < 0.37 && (c.empty(x, y + 1, z) || HubArt.full(c.get(x, y + 1, z)))) c.set(x, y, z, v < 0.6 ? "mossy_cobblestone" : "stone");
                else if (v < 0.12) c.set(x, y, z, "coarse_dirt");
            }
            if (up && !gift(x, z) && !path(x, z) && c.empty(x, y + 1, z) && c.empty(x, y + 2, z) && !"stone".equals(c.get(x, y, z)) && !"mossy_cobblestone".equals(c.get(x, y, z))) {
                double q = PkCanvas.hash(z, x, 158);
                if (n > 0.55 && q < 0.22) c.set(x, y + 1, z, q < 0.07 ? LEAF_BLOOM : LEAF_HEDGE);
                else if (q < 0.55) c.set(x, y + 1, z, q < 0.3 ? "short_grass" : q < 0.42 ? "fern" : "bush");
            }
        }
    }

    private static boolean gift(int x, int z) {
        for (int[] g : GIFT) if (Math.abs(x - g[0]) <= 1 && Math.abs(z - g[2]) <= 1) return true;
        return false;
    }

    /** Next to a trodden way, which stays open. */
    private boolean path(int x, int z) {
        for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) {
            String b = c.get(x + dx, ground(x + dx, z + dz), z + dz);
            if ("dirt_path".equals(b) || "packed_mud".equals(b)) return true;
        }
        return false;
    }

    /** A lantern on a post by the way. */
    private void post(int x, int z) {
        int y = ground(x, z);
        if (!"grass_block".equals(c.get(x, y, z)) || !c.empty(x, y + 1, z) || shore(x, z) > 0.93) return;
        c.set(x, y + 1, z, "stripped_dark_oak_log[axis=y]");
        c.set(x, y + 2, z, POST);
        c.set(x, y + 3, z, LAMP);
        busy(x, z, 0);
    }

    private void bench(int x, int z, String back, int n) {
        boolean ns = back.equals("north") || back.equals("south");
        for (int k = 0; k < n; k++) {
            int bx = x + (ns ? k : 0), bz = z + (ns ? 0 : k), y = ground(bx, bz);
            if (!c.empty(bx, y + 1, bz)) continue;
            c.set(bx, y + 1, bz, stairs(BENCH_CUT, back));
            busy(bx, bz, 1);
        }
    }

    /** The bridge over the stream, a low bow of planks. */
    private void bridge() {
        int z0 = 19, m = (int) Math.floor(stream(z0));
        for (int k = -4; k <= 4; k++) for (int w = -2; w <= 2; w++) {
            int x = m + k, z = z0 + w, ak = Math.abs(k);
            busy.add(key(x, z));
            for (int y = F + 1; y <= F + 3; y++) c.clear(x, y, z);
            if (Math.abs(w) == 2) {
                if (ak == 4) continue;
                c.set(x, F + 1, z, ak == 3 ? BEAM_Y : ak == 0 || ak == 1 ? BEAM_X : slab("dark_oak"));
                if (ak == 3) {
                    if (c.empty(x, F, z) || "water".equals(c.get(x, F - 1, z))) for (int y = F - 2; y <= F; y++) c.set(x, y, z, BEAM_Y);
                    c.set(x, F + 2, z, w * k > 0 ? LAMP : slab("dark_oak"));
                } else c.set(x, F + 2, z, ak == 2 ? POST : POST);
            } else if (ak <= 1) c.set(x, F + 1, z, "spruce_planks");
            else if (ak == 2) c.set(x, F + 1, z, stairs("spruce", k < 0 ? "east" : "west"));
            else {
                String b = c.get(x, F, z);
                if (b == null) c.set(x, F, z, "spruce_planks");
                else if (b.equals("grass_block")) c.set(x, F, z, trail(x, z));
            }
        }
    }

    /** What is left of an older plaza: a ring of broken columns, one arch still up, a red ring in the moss. */
    private void ruin(int cx, int cz) {
        int y = 0;
        for (int x = -2; x <= 2; x++) for (int z = -2; z <= 2; z++) y += ground(cx + x, cz + z);
        y = Math.round(y / 25f);
        final int g = y;
        for (int x = -7; x <= 7; x++) for (int z = -7; z <= 7; z++) {
            double d = Math.hypot(x, z);
            int px = cx + x, pz = cz + z;
            if (d > 6.6 || shore(px, pz) > 0.97) continue;
            boolean gift = Math.abs(px + 44) <= 1 && Math.abs(pz + 29) <= 1;
            if (gift) continue;
            busy.add(key(px, pz));
            if (d > 5.7) continue;
            for (int k = g + 1; k <= g + 5; k++) c.clear(px, k, pz);
            for (int k = Math.min(ground(px, pz), g) - 1; k < g; k++) c.set(px, k, pz, "stone");
            double worn = PkCanvas.fbm(px * 0.3, pz * 0.3, 181, 2);
            c.set(px, g, pz, worn > 0.6 ? "moss_block" : worn > 0.54 ? "mossy_stone_bricks" : d > 4.8 ? "polished_tuff" : d > 3.6 ? "cut_sandstone" : d > 2.7 ? "red_concrete" : d > 1 ? "smooth_sandstone" : "chiseled_quartz_block");
        }
        int[] high = {6, 6, 3, 1, 4, 2, 5, 1};
        for (int i = 0; i < 8; i++) {
            double an = -Math.PI / 8 - Math.PI / 2 + i * Math.PI / 4;
            if (i == 4) continue; // the way in, from the south
            int x = cx + (int) Math.round(Math.cos(an) * 5), z = cz + (int) Math.round(Math.sin(an) * 5);
            if (Math.abs(x + 44) <= 0 && z == -29) continue;
            for (int k = Math.min(g, ground(x, z)); k <= g; k++) c.set(x, k, z, "polished_tuff");
            for (int k = 1; k <= high[i]; k++) c.set(x, g + k, z, k == 1 ? "chiseled_quartz_block" : k == 6 ? "chiseled_quartz_block" : PILLAR);
            if (high[i] < 6) c.set(x, g + high[i] + 1, z, high[i] > 2 ? slab("smooth_quartz") : slab("mossy_stone_brick"));
        }
        steps(cx, cz + 6, g);
        // the lintel over the first two
        for (int x = cx - 3; x <= cx + 3; x++) {
            c.set(x, g + 7, cz - 5, Math.abs(x - cx) == 3 ? under("smooth_quartz", x < cx ? "east" : "west") : "quartz_bricks");
            if (Math.abs(x - cx) < 3) c.set(x, g + 8, cz - 5, x == cx + 2 ? "moss_carpet" : slab("smooth_quartz"));
        }
        c.set(cx - 1, g + 6, cz - 5, LEAF_HEDGE);
        c.set(cx - 2, g + 8, cz - 5, LEAF_HEDGE);
        c.set(cx - 3, g + 6, cz - 5, LEAF_BLOOM);
        // a fallen shaft
        for (int k = 0; k < 3; k++) c.set(cx - 4 + k, g + 1, cz + 1, k == 2 ? "chiseled_quartz_block" : PILLAR_X);
        c.set(cx, g + 1, cz, "potted_red_tulip");
        c.set(cx + 3, g + 1, cz - 2, LAMP);
        for (int[] q : new int[][]{{-3, -3}, {3, 3}, {-3, 4}}) if ("moss_block".equals(c.get(cx + q[0], g, cz + q[1])) || "grass_block".equals(c.get(cx + q[0], g, cz + q[1]))) c.soft(cx + q[0], g + 1, cz + q[1], "fern");
        bench(cx + 3, cz, "east", 2);
    }

    /** A tent, a fire and logs to sit on, south of the great tree. */
    private void camp(int cx, int cz) {
        int g = ground(cx, cz);
        for (int x = -7; x <= 6; x++) for (int z = -5; z <= 5; z++) {
            int px = cx + x, pz = cz + z;
            if (px <= -47 && pz >= 62 && pz <= 64 || Math.hypot(x / 6.8, z / 5.2) > 1) continue;
            busy.add(key(px, pz));
            for (int y = g + 1; y <= g + 6; y++) c.clear(px, y, pz);
            for (int y = Math.min(ground(px, pz), g) - 1; y < g; y++) c.set(px, y, pz, "dirt");
            double d = Math.hypot(x - 2, z);
            c.set(px, g, pz, d < 2.6 + PkCanvas.hash(px, pz, 191) ? patch(px, g, pz, 2, 192, "coarse_dirt", "packed_mud", "dirt_path") : "grass_block");
        }
        // the fire in a ring of stones
        c.set(cx + 2, g, cz, "stone");
        c.set(cx + 2, g + 1, cz, "campfire[lit=true,signal_fire=false]");
        for (int[] d : new int[][]{{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) c.set(cx + 2 + d[0], g, cz + d[1], "cobblestone");
        // logs
        for (int k = -1; k <= 1; k++) {
            c.set(cx + 2 + k, g + 1, cz + 3, "stripped_spruce_log[axis=x]");
            c.set(cx + 5, g + 1, cz + k, "stripped_spruce_log[axis=z]");
        }
        // the tent, open to the fire
        for (int k = 0; k <= 3; k++) for (int x = cx - 5; x <= cx - 2; x++) for (int s : new int[]{-1, 1}) {
            String cloth = (x & 1) == 0 ? "red_wool" : "white_wool";
            if (k == 3) c.set(x, g + 4, cz, slab(cloth));
            else c.set(x, g + 1 + k, cz + s * (3 - k), cloth + "_stairs[facing=" + (s < 0 ? "south" : "north") + "]");
        }
        for (int z = -2; z <= 2; z++) for (int y = 1; y <= 3 - Math.max(0, Math.abs(z)); y++) c.set(cx - 5, g + y, cz + z, "white_wool");
        for (int z = -1; z <= 1; z++) for (int x = cx - 4; x <= cx - 3; x++) c.set(x, g + 1, cz + z, z == 0 ? "brown_carpet" : "red_carpet");
        c.set(cx - 3, g + 3, cz, LAMP_HANGING);
        c.set(cx - 1, g + 1, cz - 3, "barrel[facing=up]");
        c.set(cx, g + 1, cz + 4, "hay_block[axis=x]");
    }

    /** A corner for the bees, in the middle of the flowers. */
    private void hives(int cx, int cz) {
        for (int i = 0; i < 3; i++) {
            int x = cx - 2 + i * 2, z = cz - 3 + (i & 1), y = ground(x, z);
            c.set(x, y + 1, z, "stripped_oak_log[axis=y]");
            c.set(x, y + 2, z, "beehive[facing=south,honey_level=5]");
            c.set(x, y + 3, z, slab("spruce"));
            busy(x, z, 1);
        }
        for (int x = -4; x <= 4; x++) {
            int y = ground(cx + x, cz - 5);
            if (shore(cx + x, cz - 5) < 0.93 && x != 3) c.soft(cx + x, y + 1, cz - 5, POST_LIGHT);
            busy(cx + x, cz - 5, 0);
        }
        bench(cx - 1, cz + 2, "south", 3);
    }

    /** A pergola grown over with azaleas, with a view over the edge. */
    private void arbour(int cx, int cz) {
        int g = ground(cx, cz);
        for (int x = -4; x <= 4; x++) for (int z = -5; z <= 5; z++) {
            int px = cx + x, pz = cz + z;
            busy.add(key(px, pz));
            if (Math.abs(x) > 3 || shore(px, pz) > 0.97) continue;
            for (int y = g + 1; y <= g + 7; y++) c.clear(px, y, pz);
            for (int y = Math.min(ground(px, pz), g) - 1; y < g; y++) c.set(px, y, pz, "stone");
            boolean rim = Math.abs(x) == 3 || Math.abs(z) == 5;
            c.set(px, g, pz, rim ? "polished_tuff" : x == 0 ? "red_concrete" : Math.abs(x) == 1 ? "smooth_quartz" : "smooth_sandstone");
        }
        steps(cx, cz + 6, g);
        for (int z = -4; z <= 4; z += 4) for (int s : new int[]{-1, 1}) {
            c.set(cx + 3 * s, g + 1, cz + z, "chiseled_quartz_block");
            for (int y = 2; y <= 4; y++) c.set(cx + 3 * s, g + y, cz + z, BEAM_Y);
        }
        for (int z = -5; z <= 5; z++) for (int s : new int[]{-1, 1}) c.set(cx + 3 * s, g + 5, cz + z, BEAM_Z);
        for (int z = -4; z <= 4; z += 2) for (int x = -4; x <= 4; x++) c.set(cx + x, g + 6, cz + z, Math.abs(x) == 4 ? slab("dark_oak") : "stripped_dark_oak_log[axis=x]");
        for (int x = -4; x <= 4; x++) for (int z = -5; z <= 5; z++) {
            double v = PkCanvas.fbm((cx + x) * 0.35, (cz + z) * 0.35, 201, 2);
            String leaf = PkCanvas.hash(x, z, 202) < 0.35 ? LEAF_BLOOM : LEAF_HEDGE;
            if (v > 0.42) c.soft(cx + x, g + 7, cz + z, leaf);
            if (v > 0.5) c.soft(cx + x, g + 6, cz + z, leaf);
            if (Math.abs(x) >= 3 && v > 0.52) for (int k = 5; k > 5 - (v - 0.5) * 16; k--) if (Math.abs(x) == 4) c.soft(cx + x, g + k, cz + z, leaf);
        }
        for (int s : new int[]{-1, 1}) {
            for (int z = -3; z <= -1; z++) c.set(cx + 2 * s, g + 1, cz + z, stairs(BENCH_CUT, s < 0 ? "west" : "east"));
            for (int z = 1; z <= 3; z++) c.set(cx + 2 * s, g + 1, cz + z, stairs(BENCH_CUT, s < 0 ? "west" : "east"));
        }
        for (int z = -2; z <= 2; z += 4) c.set(cx, g + 5, cz + z, LAMP_HANGING);
        for (int x = -3; x <= 3; x++) c.set(cx + x, g + 1, cz - 5, Math.abs(x) == 3 ? "quartz_bricks" : RAIL);
        for (int s : new int[]{-1, 1}) c.set(cx + 3 * s, g + 2, cz - 5, LAMP);
    }

    /** Three wide steps down from a floor at g to the path south of it. */
    private void steps(int cx, int z0, int g) {
        for (int x = cx - 1; x <= cx + 1; x++) for (int k = 0; k < 4 && ground(x, z0 + k) < g - k; k++) {
            for (int y = ground(x, z0 + k); y < g - k; y++) c.set(x, y, z0 + k, "stone");
            for (int y = g - k + 1; y <= g + 2; y++) c.clear(x, y, z0 + k);
            c.set(x, g - k, z0 + k, stairs("polished_tuff", "north"));
            busy(x, z0 + k, 1);
        }
    }

    /** Two benches where the sun comes up. */
    private void view(int cx, int cz) {
        for (int x = -2; x <= 2; x++) for (int z = -2; z <= 2; z++) {
            if (Math.abs(x) + Math.abs(z) > 3) continue;
            int px = cx + x, pz = cz + z, g = ground(cx, cz);
            busy(px, pz, 1);
            for (int y = Math.min(ground(px, pz), g) - 1; y < g; y++) c.set(px, y, pz, "stone");
            for (int y = g + 1; y <= g + 4; y++) c.clear(px, y, pz);
            c.set(px, g, pz, Math.abs(x) + Math.abs(z) == 3 || Math.abs(x) == 2 ? "polished_tuff" : "smooth_sandstone");
            if (x == 2) c.set(px, g + 1, pz, POST_LIGHT);
        }
        int g = ground(cx, cz);
        c.set(cx, g + 1, cz - 2, stairs(BENCH_CUT, "north"));
        c.set(cx, g + 1, cz + 2, stairs(BENCH_CUT, "south"));
        c.set(cx + 1, g + 1, cz + 2, stairs(BENCH_CUT, "south"));
        c.set(cx + 1, g + 1, cz - 2, stairs(BENCH_CUT, "north"));
        c.set(cx + 2, g + 2, cz, LAMP);
    }

    // ---------------------------------------------------------------- trees in their groups

    /** x, z, kind, height: groups of three to five with open meadow between. */
    private static final int[][] TREE = {
            // east, north to south
            {42, -33, 'S', 15}, {47, -36, 'S', 12}, {39, -39, 'S', 17}, {45, -40, 'S', 10},
            {57, -13, 'O', 8}, {61, -9, 'P', 14}, {56, -7, 'Y', 6}, {41, -7, 'G', 8}, {41, 2, 'B', 9}, {43, 0, 'B', 7},
            {65, 9, 'R', 7}, {66, 3, 'P', 12}, {53, 7, 'B', 8}, {63, 33, 'S', 0},
            {27, 63, 'G', 7}, {34, 59, 'B', 9}, {37, 61, 'B', 7}, {41, 64, 'O', 8}, {47, 64, 'P', 14}, {45, 68, 'Y', 6}, {30, 72, 'S', 13}, {25, 77, 'S', 10}, {35, 73, 'S', 16},
            {58, 60, 'O', 7}, {64, 47, 'B', 6},
            // west
            {-45, -43, 'S', 16}, {-50, -39, 'S', 12}, {-43, -49, 'S', 13}, {-36, -51, 'S', 15}, {-55, -33, 'O', 7}, {-58, -27, 'Y', 6}, {-39, -10, 'G', 8}, {-55, -14, 'O', 8}, {-59, -9, 'P', 15}, {-54, -7, 'Y', 6}, {-62, -4, 'P', 11},
            {-38, 18, 'B', 9}, {-37, 14, 'B', 7}, {-63, 20, 'Y', 7}, {-65, 26, 'P', 12}, {-60, 29, 'O', 6},
            {-27, 57, 'G', 7}, {-32, 62, 'B', 8}, {-31, 72, 'S', 14}, {-26, 76, 'S', 11}, {-37, 74, 'S', 11}, {-54, 66, 'O', 7}, {-57, 61, 'P', 13}, {-37, 28, 'G', 7}, {-61, 52, 'B', 8},
            // the dark frame behind the gate and south of the hall
            {-25, -52, 'S', 15}, {-18, -55, 'S', 12}, {-11, -52, 'S', 16}, {-3, -56, 'S', 13}, {4, -52, 'S', 15}, {12, -55, 'S', 12}, {19, -52, 'S', 16}, {26, -51, 'S', 13},
            {-13, 81, 'G', 6}, {-19, 84, 'B', 7}, {-8, 84, 'B', 8}, {4, 83, 'O', 6}, {9, 81, 'P', 10}};

    private void groves() {
        for (int[] t : TREE) {
            int x = t[0], z = t[1];
            if (t[3] == 0 || shore(x, z) > 0.93 || busy.contains(key(x, z)) || !grass(x, z)) continue;
            int y = ground(x, z) + 1;
            switch (t[2]) {
                case 'S' -> spruce(x, y, z, t[3]);
                case 'G' -> crown(x, y, z, t[3], "oak", LEAF_TREE, LEAF_TREE);
                case 'O' -> crown(x, y, z, t[3], "oak", LEAF_AUTUMN[0], LEAF_AUTUMN[1]);
                case 'Y' -> crown(x, y, z, t[3], "oak", LEAF_AUTUMN[1], LEAF_AUTUMN[1]);
                case 'R' -> crown(x, y, z, t[3], "oak", LEAF_BRAND, LEAF_AUTUMN[0]);
                case 'P' -> poplar(x, y, z, t[3], (x + z & 1) == 0 ? LEAF_AUTUMN[1] : LEAF_AUTUMN[0]);
                default -> birch(x, y, z, t[3]);
            }
            // what grows under it: fallen leaves, bushes, ferns
            boolean autumn = t[2] != 'S' && t[2] != 'G';
            for (int dx = -5; dx <= 5; dx++) for (int dz = -5; dz <= 5; dz++) {
                double d = Math.hypot(dx, dz);
                int gx = x + dx, gz = z + dz;
                if (d > 5 || d < 1 || busy.contains(key(gx, gz)) || !grass(gx, gz) || shore(gx, gz) > 0.95) continue;
                double v = PkCanvas.hash(gx, gz, 211);
                int g = ground(gx, gz);
                if (t[2] == 'S') {
                    if (v < 0.35 - d * 0.05) c.set(gx, g, gz, "podzol");
                    if (v > 0.8) c.soft(gx, g + 1, gz, "fern");
                } else if (v < 0.5 - d * 0.08) c.soft(gx, g + 1, gz, autumn ? "leaf_litter[segment_amount=" + (2 + (int) (v * 20) % 3) + ",facing=" + (v < 0.1 ? "east" : "north") + "]" : "short_grass");
            }
            if (PkCanvas.hash(x, z, 212) < 0.6) {
                int s = PkCanvas.hash(z, x, 213) < 0.5 ? -1 : 1;
                bush(x + 3 * s, z + 2, t[2] == 'S' ? "spruce_leaves[persistent=true]" : PkCanvas.hash(x, z, 214) < 0.4 ? LEAF_BLOOM : LEAF_HEDGE);
            }
        }
    }

    private void bush(int x, int z, String leaf) {
        if (busy.contains(key(x, z)) || shore(x, z) > 0.93 || !grass(x, z)) return;
        leaves(x + 0.5, ground(x, z) + 1.2, z + 0.5, 1.9, 1.3, 1.6, leaf, leaf);
    }

    /** Outcrops of rock at the rim and in the meadows, a few great ones instead of many small. */
    private void crags() {
        int[][] crag = {{-60, -2, 4, 4}, {64, -2, 3, 3}, {-66, 38, 4, 5}, {-39, -26, 3, 3}, {55, -24, 4, 5}, {-20, 80, 3, 3}, {62, 58, 3, 4}, {-47, 73, 3, 4}, {50, 56, 2, 2}, {38, -20, 2, 2}, {-39, 0, 2, 2}, {20, 82, 3, 3}, {-31, -47, 4, 5}, {33, -48, 4, 4}};
        for (int[] q : crag) {
            for (int x = -q[2] - 1; x <= q[2] + 1; x++) for (int z = -q[2] - 1; z <= q[2] + 1; z++) {
                int px = q[0] + x, pz = q[1] + z;
                if (busy.contains(key(px, pz)) || shore(px, pz) > 0.98 || !grass(px, pz)) continue;
                double d = Math.hypot(x * 1.15, z) / q[2] + (PkCanvas.noise(px * 0.5, pz * 0.5, 221) - 0.5) * 0.9;
                int h = (int) Math.round(ledges(q[3] * (1 - d) * 1.35, 1.6));
                int g = ground(px, pz);
                if (h < 1) continue;
                for (int y = g; y <= g + h; y++) c.set(px, y, pz, crag(px, y, pz, y == g + h));
            }
        }
    }

    /** Hedges along the outer walls of the arcades and round the court. */
    private void hedges() {
        for (int z = ARCADE[0] + 1; z < ARCADE[1]; z++) for (int s : new int[]{-1, 1}) {
            int x = 35 * s, g = ground(x, z);
            if (Math.floorMod(z - ARCADE[0], 6) == 0 || s > 0 && z > 18 || !"grass_block".equals(c.get(x, g, z)) || !c.empty(x, g + 1, z)) continue;
            c.set(x, g + 1, z, PkCanvas.hash(x, z, 231) < 0.3 ? LEAF_BLOOM : LEAF_HEDGE);
            if (Math.floorMod(z - ARCADE[0], 6) == 3 && c.empty(x, g + 2, z)) c.set(x, g + 2, z, LEAF_HEDGE);
        }
        for (int z = 29; z <= 54; z++) for (int s : new int[]{-1, 1}) {
            if (s < 0 && z >= 33 && z <= 39) continue;
            boolean pier = z % 5 == 0;
            if (!c.empty(22 * s, F + 1, z)) continue;
            c.set(22 * s, F + 1, z, pier ? "quartz_bricks" : PkCanvas.hash(z, s, 232) < 0.3 ? LEAF_BLOOM : LEAF_HEDGE);
            if (pier && c.empty(22 * s, F + 2, z)) c.set(22 * s, F + 2, z, LAMP);
        }
        // the opening to the garden with the great tree: two piers, the way between them
        a.clear(-22, F + 1, 34, -21, F + 3, 38);
        for (int z = 34; z <= 38; z++) for (int x = -23; x <= -22; x++) c.set(x, F, z, z == 34 || z == 38 ? KERB : UNDER);
        for (int z : new int[]{33, 39}) {
            c.set(-22, F + 1, z, "quartz_bricks");
            c.set(-22, F + 2, z, "chiseled_quartz_block");
            c.set(-22, F + 3, z, LAMP);
        }
    }

    /** No trodden earth under a log or a stone: the game would turn it back to dirt. */
    private void bury() {
        for (int x = -90; x <= 90; x++) for (int z = -90; z <= 100; z++) for (int y = F - 4; y < F + 20; y++)
            if ("dirt_path".equals(c.get(x, y, z)) && HubArt.full(c.get(x, y + 1, z))) c.set(x, y, z, "dirt");
    }

    /** The hidden presents need room to stand. */
    private void gifts() {
        for (int[] g : GIFT) {
            for (int y = g[1]; y <= g[1] + 1; y++) c.clear(g[0], y, g[2]);
            String b = c.get(g[0], g[1] - 1, g[2]);
            if (b == null || !HubArt.full(b) || b.equals("dirt_path")) c.set(g[0], g[1] - 1, g[2], "grass_block");
            busy.add(key(g[0], g[2]));
        }
    }

    /** Calm grass with drifts of one flower each. */
    private void meadow() {
        String[] drift = {"oxeye_daisy", "red_tulip", "cornflower", "wildflowers[flower_amount=3]", "white_tulip", "poppy"};
        for (int x = -74; x <= 74; x++) for (int z = -66; z <= 90; z++) {
            int y = ground(x, z);
            if (busy.contains(key(x, z)) || !"grass_block".equals(c.get(x, y, z)) || !c.empty(x, y + 1, z)) continue;
            double f = PkCanvas.fbm(x * 0.075, z * 0.075, 241, 2), v = PkCanvas.hash(x, z, 242), t = PkCanvas.fbm(x * 0.11, z * 0.11, 243, 2);
            boolean bees = Math.hypot(x - HIVES[0], z - HIVES[1]) < 7;
            if (f > 0.64 && v < 0.42 || bees && v < 0.4) c.set(x, y + 1, z, drift[(int) (PkCanvas.noise(x * 0.05, z * 0.05, 244) * 5.99)]);
            else if (t > 0.56 && v > 0.6) c.set(x, y + 1, z, v > 0.96 && wild(x, z) > 2 ? "bush" : "short_grass");
            else if (v > 0.985) c.set(x, y + 1, z, "short_grass");
        }
    }

    private boolean grass(int x, int z) {
        int y = ground(x, z);
        return "grass_block".equals(c.get(x, y, z)) && c.empty(x, y + 1, z) && c.empty(x, y + 5, z);
    }

    // ---------------------------------------------------------------- how trees grow

    /** A cushion of leaves: round on top, flat below, lumpy; darker tone at the bottom, the lighter one where the sun gets. */
    private void leaves(double cx, double cy, double cz, double rx, double ry, double rz, String low, String high) {
        for (int x = (int) Math.floor(cx - rx - 1); x <= cx + rx + 1; x++) for (int z = (int) Math.floor(cz - rz - 1); z <= cz + rz + 1; z++) for (int y = (int) Math.floor(cy - ry - 1); y <= cy + ry + 1; y++) {
            double dx = (x + 0.5 - cx) / rx, dy = (y + 0.5 - cy) / ry, dz = (z + 0.5 - cz) / rz;
            if (dy < 0) dy *= 1.4;
            double d = dx * dx + dy * dy + dz * dz + (PkCanvas.noise(x * 0.55 + y * 0.4, z * 0.55 - y * 0.3, 251) - 0.5) * 0.55 + (PkCanvas.hash3(x, y, z, 252) - 0.5) * 0.3;
            if (d < 0.92) c.soft(x, y, z, dy + (PkCanvas.hash3(x, y, z, 253) - 0.5) * 0.5 > 0.3 ? high : low);
        }
    }

    /** Wood from one point to another, {@code r1} thick at the start and {@code r2} at the end, sagging or rising by {@code bow}. */
    private void limb(double ax, double ay, double az, double bx, double by, double bz, double r1, double r2, double bow, String wood) {
        int lx = (int) Math.floor(ax), ly = (int) Math.floor(ay), lz = (int) Math.floor(az);
        int n = (int) Math.ceil(Math.max(Math.abs(bx - ax), Math.max(Math.abs(by - ay), Math.abs(bz - az))) * 1.6) + 1;
        for (int i = 0; i <= n; i++) {
            double t = i / (double) n, x = ax + (bx - ax) * t, y = ay + (by - ay) * t + Math.sin(t * Math.PI) * bow, z = az + (bz - az) * t, r = r1 + (r2 - r1) * t;
            int R = (int) Math.ceil(r);
            for (int dx = -R; dx <= R; dx++) for (int dy = -R; dy <= R; dy++) for (int dz = -R; dz <= R; dz++)
                if (R == 0 || Math.sqrt(dx * dx + dy * dy + dz * dz) <= r) c.set((int) Math.floor(x + dx), (int) Math.floor(y + dy), (int) Math.floor(z + dz), wood);
            // thin wood goes on by its faces, never corner to corner
            int nx = (int) Math.floor(x), ny = (int) Math.floor(y), nz = (int) Math.floor(z);
            while (r < 1 && (lx != nx || ly != ny || lz != nz)) {
                if (lx != nx) lx += Integer.signum(nx - lx);
                else if (lz != nz) lz += Integer.signum(nz - lz);
                else ly += Integer.signum(ny - ly);
                c.set(lx, ly, lz, wood);
            }
            lx = nx;
            ly = ny;
            lz = nz;
            if (r < 1) c.set(nx, ny, nz, wood);
        }
    }

    /** A broad tree: a leaning trunk on spread roots, four or five limbs with a cushion of leaves each. */
    private void crown(int x, int y, int z, int h, String kind, String low, String high) {
        String wood = kind + "_wood[axis=y]", log = kind + "_log[axis=y]";
        double turn = PkCanvas.hash(x, z, 261) * Math.PI * 2, lean = h * 0.16;
        double tx = x + 0.5 + Math.cos(turn) * lean, tz = z + 0.5 + Math.sin(turn) * lean, ty = y + h * 0.62;
        limb(x + 0.5, y, z + 0.5, tx, ty, tz, 0, 0, 0, log);
        limb(x + 0.5, y + 1, z + 0.5, tx, ty, tz, 0, 0, 0, log);
        for (int i = 0; i < 4; i++) {
            int[] d = {i == 0 ? 1 : i == 1 ? -1 : 0, i == 2 ? 1 : i == 3 ? -1 : 0};
            if (PkCanvas.hash(x + i, z, 262) < 0.7) {
                int g = Math.max(y - 3, ground(x + d[0], z + d[1]));
                if (g < y + 1) for (int q = g + 1; q <= y + (i == 0 ? 1 : 0); q++) c.set(x + d[0], q, z + d[1], wood);
            }
        }
        int n = h > 6 ? 5 : 4;
        for (int i = 0; i < n; i++) {
            double an = turn + 0.6 + i * Math.PI * 2 / n + (PkCanvas.hash(x + i, z - i, 263) - 0.5) * 0.7, len = h * (0.42 + PkCanvas.hash(z + i, x, 264) * 0.16);
            double ex = tx + Math.cos(an) * len, ez = tz + Math.sin(an) * len, ey = ty + h * (0.12 + 0.2 * PkCanvas.hash(x - i, z, 265));
            limb(tx, ty - 1 - i % 2, tz, ex, ey, ez, 0, 0, 0.6, wood);
            double r = h * 0.4;
            leaves(ex, ey + 0.6, ez, r, r * 0.8, r, low, high);
        }
        limb(tx, ty, tz, tx, ty + h * 0.36, tz, 0, 0, 0, log);
        leaves(tx, ty + h * 0.46, tz, h * 0.48, h * 0.44, h * 0.48, low, high);
        leaves(tx, ty + h * 0.12, tz, h * 0.5, h * 0.3, h * 0.5, low, high);
    }

    /** A flame-shaped poplar. */
    private void poplar(int x, int y, int z, int h, String leaf) {
        for (int k = 0; k < h - 1; k++) c.set(x, y + k, z, "poplar_log[axis=y]");
        for (int k = 2; k <= h; k++) {
            double t = (k - 2) / (double) (h - 2), r = 0.35 + 2.15 * Math.pow(Math.sin(Math.PI * Math.pow(t * 0.94 + 0.04, 0.72)), 0.8);
            int R = (int) Math.ceil(r);
            for (int dx = -R; dx <= R; dx++) for (int dz = -R; dz <= R; dz++)
                if (Math.hypot(dx, dz) + (PkCanvas.hash3(x + dx, y + k, z + dz, 271) - 0.5) * 0.9 <= r) c.soft(x + dx, y + k, z + dz, leaf);
        }
        c.set(x, y + h, z, leaf);
        c.soft(x, y + h + 1, z, leaf);
    }

    /** A slim birch, its leaves in loose tiers. */
    private void birch(int x, int y, int z, int h) {
        for (int k = 0; k < h; k++) c.set(x, y + k, z, "birch_log[axis=y]");
        String lv = "birch_leaves[persistent=true]";
        double an = PkCanvas.hash(x, z, 281) * 6.28;
        for (int i = 0; i < 3; i++) {
            double k = y + h * (0.5 + i * 0.19), off = i == 2 ? 0 : 1.2, r = 2.3 - i * 0.25;
            leaves(x + 0.5 + Math.cos(an + i * 2.4) * off, k + 0.6, z + 0.5 + Math.sin(an + i * 2.4) * off, r, 1.35, r, lv, lv);
        }
        leaves(x + 0.5, y + h, z + 0.5, 1.5, 1.7, 1.5, lv, lv);
    }

    /** A spruce with drooping tiers, bare at the foot. */
    private void spruce(int x, int y, int z, int h) {
        String lv = "spruce_leaves[persistent=true]";
        for (int k = 0; k < h; k++) c.set(x, y + k, z, "spruce_log[axis=y]");
        int tiers = Math.max(3, h / 2 - 1);
        double max = Math.min(4.6, h * 0.29 + 0.5);
        for (int i = 0; i < tiers; i++) {
            double t = i / (double) tiers, r = max * Math.pow(1 - t, 0.85) + 0.5;
            int ty = y + 3 + (int) Math.round(i * (h - 3.0) / tiers), R = (int) Math.ceil(r);
            for (int dx = -R; dx <= R; dx++) for (int dz = -R; dz <= R; dz++) {
                double d = Math.hypot(dx, dz), v = PkCanvas.noise((x + dx) * 0.9 + i * 3.3, (z + dz) * 0.9 - i, 291);
                if (d > r - v * 1.1) continue;
                c.soft(x + dx, ty - (d > r * 0.62 ? 1 : 0), z + dz, lv);
                if (d <= r * 0.68) c.soft(x + dx, ty + (d > r * 0.35 ? 0 : 1), z + dz, lv);
            }
        }
        // closed up to the tip
        for (int k = 3 + (int) Math.round((tiers - 1) * (h - 3.0) / tiers); k <= h; k++) for (int[] d : new int[][]{{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) c.soft(x + d[0], y + k, z + d[1], lv);
        for (int k = 0; k < 3; k++) c.soft(x, y + h + k, z, lv);
    }

    /** The old tree on the hill, the landmark of the west: a twisted trunk on great roots, a crown like a cloud, lanterns under it. */
    private void greatTree(int cx, int cz) {
        int y = ground(cx, cz) + 1, h = 13;
        String wood = "oak_wood[axis=y]";
        for (int k = -3; k <= h; k++) {
            double t = Math.max(0, k) / (double) h, r = k < 0 ? 3.4 : 1.75 + 1.7 * Math.pow(1 - t, 2.6), ox = Math.sin(t * 2.6) * 1.3, oz = Math.sin(t * 1.9 + 0.6) * 1.1 - 0.62;
            for (int x = -5; x <= 5; x++) for (int z = -5; z <= 5; z++) {
                double an = Math.atan2(z, x);
                if (Math.hypot(x - ox, z - oz) <= r + Math.sin(an * 5 + t * 2.5) * 0.4) c.set(cx + x, y + k, cz + z, "oak_log[axis=y]");
            }
        }
        // roots that grip the hill
        for (int i = 0; i < 7; i++) {
            double an = i * Math.PI * 2 / 7 + 0.15, len = 5.2 + (i * 5 % 3) * 1.3;
            for (double d = 2.2; d <= len; d += 0.4) {
                double bend = an + (d - 2) * 0.09 * (i % 2 == 0 ? 1 : -1);
                int x = (int) Math.floor(cx + 0.5 + Math.cos(bend) * d), z = (int) Math.floor(cz + 0.5 + Math.sin(bend) * d), g = ground(x, z);
                int up = (int) Math.round((1 - (d - 2) / (len - 2)) * 2.4);
                for (int q = g; q <= g + up; q++) c.set(x, q, z, wood);
                busy(x, z, 0);
            }
        }
        double tx = cx + 0.5 + Math.sin(2.6) * 1.3, tz = cz + 0.5 + Math.sin(2.5) * 1.1 - 0.6, ty = y + h;
        String low = LEAF_BRAND, high = LEAF_BRAND;
        for (int i = 0; i < 9; i++) {
            double an = i * Math.PI * 2 / 9 + 0.3, len = 8.4 + (i * 4 % 3) * 1.5, ex = tx + Math.cos(an) * len, ez = tz + Math.sin(an) * len, ey = ty + 1 + (i * 2 % 3) * 1.6;
            limb(tx, ty - 3 - i % 3, tz, ex, ey, ez, 1.05, 0, 1.4, wood);
            double mx = tx + Math.cos(an + 0.35) * len * 0.62, mz = tz + Math.sin(an + 0.35) * len * 0.62;
            limb(tx, ty - 1, tz, mx, ey + 3.2, mz, 0.9, 0, 0.6, wood);
            leaves(ex, ey + 0.9, ez, 4.3, 2.5, 4.3, low, high);
            leaves(mx, ey + 4, mz, 4.2, 2.6, 4.2, low, high);
            // lanterns on chains under the crown
            int lx = (int) Math.floor(tx + Math.cos(an) * len * 0.86), lz = (int) Math.floor(tz + Math.sin(an) * len * 0.86), ly = (int) ey + 3;
            while (ly > y && !c.empty(lx, ly, lz)) ly--;
            int drop = 2 + i % 3;
            if (ly - drop > ground(lx, lz) + 3) for (int k = 0; k < drop; k++) c.set(lx, ly - k, lz, k == drop - 1 ? LAMP_HANGING : CHAIN);
        }
        limb(tx, ty, tz, tx + 1, ty + 7, tz + 0.5, 1.2, 0, 0, wood);
        for (int i = 0; i < 5; i++) {
            double an = i * Math.PI * 2 / 5 + 0.9;
            leaves(tx + Math.cos(an) * 4, ty + 7.2 + i % 2, tz + Math.sin(an) * 4, 4.2, 2.8, 4.2, low, high);
        }
        leaves(tx, ty + 9.5, tz, 4.6, 3, 4.6, low, high);
        // light under the crown, or the trunk would stand in the dark
        for (int i = 0; i < 8; i++) for (int k = 3; k <= 9; k += 3) c.soft(cx + (int) Math.round(Math.cos(i * Math.PI / 4) * 5), y + k, cz + (int) Math.round(Math.sin(i * Math.PI / 4) * 5), LIGHT);
        // a round of benches, one gap for each root, and fallen leaves
        bench(cx + 7, cz - 1, "west", 3);
        bench(cx - 1, cz - 7, "south", 3);
        bench(cx - 1, cz + 7, "north", 3);
        for (int x = -12; x <= 12; x++) for (int z = -12; z <= 12; z++) {
            int px = cx + x, pz = cz + z, g = ground(px, pz);
            double d = Math.hypot(x, z), v = PkCanvas.hash(px, pz, 301);
            if (d > 11.5 || busy.contains(key(px, pz)) || !"grass_block".equals(c.get(px, g, pz)) || !c.empty(px, g + 1, pz)) continue;
            if (v < 0.42 - d * 0.02) c.set(px, g + 1, pz, "leaf_litter[segment_amount=" + (1 + (int) (v * 37) % 4) + ",facing=" + (v < 0.12 ? "west" : v < 0.25 ? "north" : "east") + "]");
            if (d < 6) busy.add(key(px, pz));
        }
        busy(cx, cz, 5);
    }

    // ---------------------------------------------------------------- the sky round it

    void sky() {
        // x, y, z, radius, story
        int[][] isle = {{-92, 96, -34, 10}, {90, 104, -44, 9}, {94, 92, 26, 10}, {-96, 106, 34, 9}, {74, 88, 92, 10}, {-70, 94, 94, 10}, {58, 112, -78, 8}, {-60, 108, -80, 8}};
        for (int i = 0; i < isle.length; i++) {
            int[] o = isle[i];
            islet(o[0], o[1], o[2], o[3], i);
            int x = o[0], y = o[1] + 1, z = o[2];
            switch (i) {
                case 0 -> windmill(x, y, z);
                case 1 -> {
                    // three spruces and a lantern
                    spruce(x - 2, y, z + 1, 12);
                    spruce(x + 3, y, z - 2, 9);
                    spruce(x + 1, y, z + 4, 7);
                    c.set(x + 4, y, z + 3, POST_LIGHT);
                    c.set(x + 4, y + 1, z + 3, LAMP);
                }
                case 2 -> {
                    // a hermit's house under an autumn tree
                    cabin(x - 4, y, z - 1);
                    crown(x + 4, y, z + 1, 7, "poplar", LEAF_AUTUMN[0], LEAF_AUTUMN[1]);
                }
                case 3 -> crown(x, y, z, 9, "poplar", LEAF_BRAND, LEAF_AUTUMN[0]);
                case 4 -> {
                    // an arch nobody goes through any more
                    for (int s : new int[]{-1, 1}) {
                        c.set(x + 3 * s, y - 1, z, "polished_tuff");
                        c.set(x + 3 * s, y, z, "chiseled_quartz_block");
                        for (int k = 1; k <= 5; k++) c.set(x + 3 * s, y + k, z, PILLAR);
                        c.set(x + 3 * s, y + 6, z, "chiseled_quartz_block");
                        c.set(x + 2 * s, y + 6, z, under("smooth_quartz", s < 0 ? "west" : "east"));
                        c.set(x + 2 * s, y + 7, z, "quartz_bricks");
                        c.set(x + 3 * s, y + 7, z, stairs("smooth_quartz", s < 0 ? "east" : "west"));
                    }
                    for (int k = -1; k <= 1; k++) c.set(x + k, y + 7, z, k == 0 ? "chiseled_cinnabar" : "quartz_bricks");
                    for (int k = -2; k <= 2; k++) c.set(x + k, y + 8, z, k == 1 ? LEAF_HEDGE : slab("smooth_quartz"));
                    for (int k = -4; k <= 4; k++) {
                        c.set(x, y - 1, z + k, "red_concrete");
                        c.clear(x, y, z + k);
                    }
                    birch(x - 5, y, z + 4, 7);
                    birch(x + 5, y, z - 4, 6);
                }
                case 5 -> {
                    poplar(x - 3, y, z, 13, LEAF_AUTUMN[1]);
                    poplar(x + 1, y, z + 3, 10, LEAF_AUTUMN[0]);
                    poplar(x + 3, y, z - 2, 12, LEAF_AUTUMN[1]);
                }
                case 6 -> {
                    crown(x + 2, y, z, 6, "poplar", LEAF_AUTUMN[1], LEAF_AUTUMN[1]);
                    c.set(x - 3, y, z + 2, stairs(BENCH_CUT, "north"));
                    c.set(x - 2, y, z + 2, stairs(BENCH_CUT, "north"));
                }
                default -> {
                    spruce(x, y, z, 11);
                    spruce(x - 3, y, z + 3, 7);
                }
            }
        }
        airship(-62, 142, 2);
    }

    /** A little island: grass on warm beds of rock that end in one crooked point. */
    private void islet(int cx, int top, int cz, int rad, int n) {
        double lean = PkCanvas.hash(n, 3, 311) * 6.28;
        for (int x = cx - rad - 2; x <= cx + rad + 2; x++) for (int z = cz - rad - 2; z <= cz + rad + 2; z++) {
            double wob = (PkCanvas.noise(x * 0.3, z * 0.3, 312 + n) - 0.5) * 0.5, d = Math.hypot(x - cx, z - cz) / rad + wob;
            if (d >= 1) continue;
            int deep = d > 0.86 ? 0 : d > 0.7 ? 1 : 2;
            for (int k = 2; k < rad * 1.9; k++) {
                double t = k / (rad * 1.9), ox = Math.cos(lean) * t * 2.5, oz = Math.sin(lean) * t * 2.5;
                if (t < 0.88 && Math.hypot(x - cx - ox, z - cz - oz) / rad + wob * 0.35 * (1 - t) < Math.pow(1 - t, 0.8)) deep = k;
            }
            for (int k = 0; k <= deep; k++) c.set(x, top - k, z, k == 0 ? "grass_block" : k < (d > 0.7 ? 2 : 3) ? "dirt" : rock(x, top - k + 6, z, top));
            double v = PkCanvas.hash(x, z, 313);
            if (d > 0.75 && v < 0.12) for (int k = 1; k <= 1 + (int) (v * 30); k++) c.soft(x, top - deep - k, z, k == 1 + (int) (v * 30) ? "cave_vines[berries=true]" : "cave_vines_plant[berries=false]");
            if (v > 0.8) c.soft(x, top + 1, z, v > 0.95 ? "oxeye_daisy" : "short_grass");
        }
    }

    private void windmill(int x, int y, int z) {
        for (int k = 0; k <= 9; k++) {
            double r = 3.2 - k * 0.13;
            for (int dx = -3; dx <= 3; dx++) for (int dz = -3; dz <= 3; dz++) {
                double d = Math.hypot(dx, dz);
                if (d > r || d < r - 1.2 && k > 0) continue;
                c.set(x + dx, y + k, z + dz, k < 2 ? patch(x + dx, k, z + dz, 3, 321, "tuff_bricks", "polished_tuff") : k == 6 ? COURSE : wall(x + dx, y + k, z + dz, y, y + 9));
            }
        }
        a.spire(x, y + 10, z, 3.4, 4, "polished_cinnabar", "polished_cinnabar", FINIAL);
        c.set(x, y + 16, z, FINIAL_ROD);
        // it faces the plaza: the sails turn in the plane x = const
        for (int k = 0; k <= 1; k++) c.set(x + 3, y + 1 + k, z, "dark_oak_planks");
        c.set(x + 3, y + 5, z, GLASS);
        c.set(x + 2, y + 5, z, GLASS_BACK);
        int hx = x + 4, hy = y + 8;
        c.set(x + 3, hy, z, BEAM_X);
        c.set(hx, hy, z, BEAM_X);
        for (int k = 1; k <= 6; k++) for (int[] d : new int[][]{{1, 1}, {1, -1}, {-1, 1}, {-1, -1}}) {
            c.set(hx, hy + k * d[0], z + k * d[1], POST);
            if (k > 1) c.set(hx, hy + k * d[0] - (d[0] == d[1] ? 1 : 0) * d[0], z + k * d[1] - (d[0] == d[1] ? 0 : 1) * d[1], "white_wool");
        }
        birch(x - 5, y, z + 4, 6);
        for (int k = -2; k <= 1; k++) c.soft(x + 1 + k, y, z + 6, "hay_block[axis=x]");
    }

    private void cabin(int x, int y, int z) {
        for (int dx = -2; dx <= 2; dx++) for (int dz = -2; dz <= 2; dz++) {
            boolean edge = Math.abs(dx) == 2 || Math.abs(dz) == 2, corner = Math.abs(dx) == 2 && Math.abs(dz) == 2;
            c.set(x + dx, y - 1, z + dz, "cobblestone");
            c.clear(x + dx, y, z + dz);
            for (int k = 0; k < 4; k++) if (edge) c.set(x + dx, y + k, z + dz, corner ? "stripped_dark_oak_log[axis=y]" : k == 0 ? "cobblestone" : (dx == 0 || dz == 0) && (k == 1 || k == 2) ? GLASS : "spruce_planks");
        }
        c.set(x, y, z, GLASS_BACK);
        for (int k = 0; k <= 3; k++) for (int dz = -3; dz <= 3; dz++) {
            if (k == 3) c.set(x, y + 7, z + dz, slab("polished_cinnabar"));
            else for (int s : new int[]{-1, 1}) c.set(x + s * (3 - k), y + 4 + k, z + dz, roofStairs(k, 4, s < 0 ? "east" : "west"));
            if (Math.abs(dz) == 2 && k < 3) for (int q = -2 + k; q <= 2 - k; q++) c.set(x + q, y + 4 + k, z + dz, "spruce_planks");
        }
        for (int dz = -3; dz <= 3; dz++) c.set(x, y + 6, z + dz, "cinnabar_bricks");
        for (int k = 4; k <= 8; k++) c.set(x + 1, y + k, z - 1, "bricks");
        c.set(x + 1, y + 9, z - 1, "campfire[lit=true,signal_fire=false]");
    }

    /** The Redline airship over the western garden, its nose to the north. */
    private void airship(int cx, int cy, int cz) {
        int nose = -23, tail = 24;
        for (int z = nose; z <= tail; z++) {
            // blunt nose, long tapering tail
            double t = z < -4 ? (z + 4) / (double) (nose + 3) : (z + 4) / (double) (tail + 5), r = z < -4 ? 7.6 * Math.sqrt(Math.max(0, 1 - Math.pow(t, 1.75))) : 7.6 * Math.pow(Math.max(0, 1 - Math.pow(t, 2.1)), 0.8);
            for (int x = -8; x <= 8; x++) for (int y = -8; y <= 8; y++) {
                double d = Math.hypot(x, y);
                if (d > r + 0.2 || d < r - 1.7 && z > nose + 2 && z < tail - 2) continue;
                double an = Math.toDegrees(Math.atan2(y, x));
                String b;
                if (z <= nose + 1) b = DOME;
                else if (z == -14 || z == 8) b = "red_nether_bricks";
                else if (Math.abs(y + 0.0) <= 1.2) b = "white_wool";
                else b = Math.abs(y) <= 2.2 ? "polished_cinnabar" : ((int) Math.floor((an + 382.5) / 45) & 1) == 0 ? "red_wool" : "red_concrete";
                if (b.equals("red_nether_bricks")) b = "cinnabar_bricks";
                c.set(cx + x, cy + y, cz + z, b);
            }
        }
        // the nose runs out to a point
        for (int k = 1; k <= 3; k++) for (int x = -2; x <= 2; x++) for (int y = -2; y <= 2; y++) if (Math.hypot(x, y) <= 2.3 - k * 0.65) c.set(cx + x, cy + y, cz + nose - k, DOME);
        c.set(cx, cy, cz + nose - 4, "waxed_lightning_rod[facing=north]");
        // four fins with a white edge
        for (int k = 0; k < 9; k++) {
            int z = cz + tail - 10 + k, hi = 3 + Math.min(k, 6);
            for (int q = 2; q <= hi; q++) {
                String b = q == hi || k == 8 ? "white_wool" : "red_concrete";
                c.soft(cx, cy + q, z, b);
                c.soft(cx, cy - q, z, b);
                c.soft(cx + q, cy, z, b);
                c.soft(cx - q, cy, z, b);
            }
        }
        // the gondola: a little ship of dark oak, warm windows all round
        int gy = cy - 13;
        for (int z = -8; z <= 7; z++) {
            int half = z == -8 ? 0 : z == -7 || z == 7 ? 1 : 2;
            for (int x = -half; x <= half; x++) {
                boolean edge = Math.abs(x) == half || z == 7;
                c.set(cx + x, gy + 1, cz + z, edge ? "spruce_planks" : "stripped_spruce_log[axis=z]");
                if (Math.abs(x) < half || half == 0) c.set(cx + x, gy, cz + z, x == 0 ? Math.abs(z) < 6 ? TRIM : under(TRIM_CUT, z < 0 ? "south" : "north") : Math.abs(z) < 6 ? "spruce_planks" : under("spruce", z < 0 ? "south" : "north"));
                if (edge) {
                    c.set(cx + x, gy + 2, cz + z, "red_concrete");
                    c.set(cx + x, gy + 3, cz + z, z % 3 == 0 ? BEAM_Y : GLASS);
                }
                c.set(cx + x, gy + 4, cz + z, z == -8 ? slab("dark_oak") : edge ? "smooth_quartz" : "dark_oak_planks");
                if (!edge) c.set(cx + x, gy + 5, cz + z, slab("dark_oak"));
            }
        }
        for (int z = -4; z <= 4; z += 4) {
            c.set(cx, gy + 2, cz + z, GLOW);
            c.set(cx, gy - 1, cz + z, LAMP_HANGING);
        }
        for (int s : new int[]{-1, 1}) for (int z = -5; z <= 5; z += 5) c.set(cx + 2 * s, gy, cz + z, LAMP_HANGING);
        for (int z : new int[]{-6, -2, 2, 6}) for (int s : new int[]{-1, 1}) for (int y = gy + 5; y < cy - 5; y++) c.soft(cx + s * 2, y, cz + z, CHAIN);
        // engines on arms, their propellers behind
        for (int s : new int[]{-1, 1}) {
            for (int x = 3; x <= 4; x++) c.set(cx + x * s, gy + 3, cz + 3, BEAM_X);
            for (int z = 1; z <= 5; z++) c.set(cx + 5 * s, gy + 3, cz + z, z == 1 ? DOME : z == 5 ? "polished_tuff" : "waxed_copper_block");
            for (int k = -2; k <= 2; k++) if (k != 0) c.set(cx + 5 * s, gy + 3 + k, cz + 6, POST);
            c.set(cx + 5 * s, gy + 3, cz + 6, "polished_tuff");
        }
    }
}
