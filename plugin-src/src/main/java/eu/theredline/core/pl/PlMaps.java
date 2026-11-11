package eu.theredline.core.pl;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Random;

/**
 * What each Pillars map looks like, block by block (no server needed, so it can be drawn and checked from every side).
 * Every map has the same twelve pillars in a ring and the spire in the middle, so the game plays the same on all of
 * them; around that each has its own look. Whatever lies below {@link Pillars#VOID_Y} is only scenery: a player dies
 * before reaching it. Everything outside the border (radius 25) can't be reached either.
 */
final class PlMaps {
    static final int MIN_Y = 0, MAX_Y = Pillars.BUILD_TOP + 30, R = 40;

    private final Map<Long, String> plan = new LinkedHashMap<>();
    private final Random r;

    private PlMaps(long seed) {
        r = new Random(seed);
    }

    /** Where pillar i stands (the same formula as the game uses: Pillars.pillar). */
    static int[] pillar(int i) {
        double a = Math.PI * 2 * i / Pillars.PILLARS;
        return new int[]{(int) Math.round(Math.cos(a) * Pillars.RADIUS), (int) Math.round(Math.sin(a) * Pillars.RADIUS)};
    }

    static long key(int x, int y, int z) {
        return ((long) (x + 30000) << 38) | ((long) (y + 2048) << 26) | (z + 30000);
    }

    static int x(long k) { return (int) (k >>> 38) - 30000; }
    static int y(long k) { return (int) ((k >>> 26) & 0xFFF) - 2048; }
    static int z(long k) { return (int) (k & 0x3FFFFFF) - 30000; }

    private void put(int x, int y, int z, String s) {
        plan.put(key(x, y, z), s);
    }

    private boolean has(int x, int y, int z) {
        return plan.containsKey(key(x, y, z));
    }

    /** The blocks of a map ("minecraft:" left out, air not listed). */
    static Map<Long, String> of(Pillars.Theme t) {
        PlMaps m = new PlMaps(t.ordinal() * 31L + 7);
        m.pillars(t);
        switch (t) {
            case MAGMA -> m.magma();
            case ICE -> m.ice();
            case SKY -> m.sky();
            case CRYSTAL -> m.crystal();
            default -> {}
        }
        return m.plan;
    }

    // ---------------------------------------------------------------- the same on every map

    private void pillars(Pillars.Theme t) {
        int bottom = Pillars.BOTTOM, top = Pillars.Y;
        for (int i = 0; i < Pillars.PILLARS; i++) {
            int[] c = pillar(i);
            for (int y = bottom; y <= top; y++) put(c[0], y, c[1], (y - bottom) % 9 == 4 && y < top - 2 ? t.accent : t.pillar);
            if (t.cap != null) put(c[0], top, c[1], t.cap);
        }
        // a spire in the middle, to aim for when the border closes
        for (int y = bottom; y <= top - 4; y++) {
            int rr = y < bottom + 8 ? 2 : y < top - 16 ? 1 : 0;
            for (int dx = -rr; dx <= rr; dx++) for (int dz = -rr; dz <= rr; dz++)
                if (Math.abs(dx) + Math.abs(dz) <= rr + (rr > 1 ? 1 : 0)) put(dx, y, dz, (y + dx + dz) % 7 == 0 ? t.accent : t.pillar);
        }
        put(0, top - 3, 0, t.light);
    }

    // ---------------------------------------------------------------- Magma Peaks: a lava sea with basalt islets

    private void magma() {
        for (int x = -R; x <= R; x++) for (int z = -R; z <= R; z++) {
            put(x, Pillars.BOTTOM - 1, z, "basalt[axis=y]");
            put(x, Pillars.BOTTOM, z, r.nextInt(14) == 0 ? "magma_block" : "lava");
        }
    }

    // ---------------------------------------------------------------- Frozen Spires: an icy sea far below, icebergs round it

    private void ice() {
        int sea = 5;
        for (int x = -R; x <= R; x++) for (int z = -R; z <= R; z++) {
            put(x, sea - 2, z, "packed_ice");
            put(x, sea - 1, z, "water");
            put(x, sea, z, noise(x, z, 6) > 0.62 ? (noise(x, z, 3) > 0.5 ? "packed_ice" : "ice") : "water");
        }
        // icebergs out of reach, outside the border
        double[][] bergs = {{32, 6, 16}, {-30, 20, 22}, {8, -33, 13}, {-22, -29, 18}, {28, -24, 11}, {-35, -4, 14}, {18, 31, 20}};
        for (double[] b : bergs) iceberg((int) b[0], (int) b[1], sea, (int) b[2]);
        // a ring of ice crystals hanging from the underside of each pillar's last band
        for (int i = 0; i < Pillars.PILLARS; i++) {
            int[] c = pillar(i);
            put(c[0], Pillars.BOTTOM - 1, c[1], "blue_ice");
            put(c[0], Pillars.BOTTOM - 2, c[1], "packed_ice");
        }
    }

    private void iceberg(int cx, int cz, int sea, int height) {
        int rad = Math.max(3, height / 3);
        for (int dy = 0; dy <= height; dy++) {
            double rr = rad * (1 - dy / (double) (height + 1)) + 0.4;
            int n = (int) Math.ceil(rr) + 1;
            for (int dx = -n; dx <= n; dx++) for (int dz = -n; dz <= n; dz++) {
                double d = Math.hypot(dx, dz) + (noise(cx + dx, cz + dz + dy * 3, 2) - 0.5) * 1.2;
                if (d > rr) continue;
                int x = cx + dx, z = cz + dz;
                if (Math.abs(x) > R || Math.abs(z) > R) continue;
                put(x, sea + dy, z, dy > height - 3 ? "snow_block" : noise(x, z + dy, 3) > 0.7 ? "blue_ice" : "packed_ice");
            }
        }
        // under the water too
        for (int dx = -rad; dx <= rad; dx++) for (int dz = -rad; dz <= rad; dz++) {
            int x = cx + dx, z = cz + dz;
            if (Math.abs(x) > R || Math.abs(z) > R || Math.hypot(dx, dz) > rad) continue;
            put(x, sea - 1, z, "packed_ice");
        }
    }

    // ---------------------------------------------------------------- Sky Garden: clouds below, floating islands round it

    private void sky() {
        // clouds far below
        for (int x = -R; x <= R; x++) for (int z = -R; z <= R; z++) {
            double n = noise(x, z, 7);
            if (n > 0.55) {
                put(x, 4, z, "white_wool");
                if (n > 0.7) put(x, 5, z, "white_wool");
                if (n > 0.82) put(x, 6, z, "white_concrete_powder");
            }
        }
        // flowers on the pillars' bands are not possible (a block each), so leaves hang under the tops
        for (int i = 0; i < Pillars.PILLARS; i++) {
            int[] c = pillar(i);
            put(c[0], Pillars.BOTTOM - 1, c[1], "flowering_azalea_leaves[persistent=true]");
            put(c[0], Pillars.BOTTOM - 2, c[1], "azalea_leaves[persistent=true]");
        }
        // islands out of reach, outside the border
        int[][] isles = {{33, 4, 52, 6}, {-31, 17, 46, 5}, {6, -34, 58, 5}, {-24, -27, 40, 6}, {25, -26, 62, 4}, {-36, -6, 70, 4}, {16, 32, 66, 5}};
        for (int[] s : isles) island(s[0], s[1], s[2], s[3]);
    }

    private void island(int cx, int cz, int y, int rad) {
        for (int dx = -rad; dx <= rad; dx++) for (int dz = -rad; dz <= rad; dz++) {
            double d = Math.hypot(dx, dz) + (noise(cx + dx, cz + dz, 2) - 0.5) * 1.4;
            if (d > rad) continue;
            int x = cx + dx, z = cz + dz;
            if (Math.abs(x) > R || Math.abs(z) > R) continue;
            put(x, y, z, "grass_block");
            put(x, y - 1, z, "dirt");
            // the underside comes to a rough point
            int depth = (int) Math.round((rad - d) * 1.3) + 1;
            for (int k = 2; k <= depth + 1; k++) put(x, y - k, z, k > depth - 1 ? "stone" : noise(x, z + k, 2) > 0.6 ? "coarse_dirt" : "dirt");
            if (r.nextInt(5) == 0 && d < rad - 1) put(x, y + 1, z, r.nextInt(3) == 0 ? (r.nextBoolean() ? "poppy" : "dandelion") : "short_grass");
        }
        // a little tree
        for (int k = 1; k <= 4; k++) put(cx, y + k, cz, "oak_log");
        for (int dx = -2; dx <= 2; dx++) for (int dz = -2; dz <= 2; dz++) for (int dy = 3; dy <= 6; dy++) {
            int lim = dy >= 5 ? 1 : 2;
            if (Math.abs(dx) > lim || Math.abs(dz) > lim || Math.abs(dx) == 2 && Math.abs(dz) == 2) continue;
            if (!has(cx + dx, y + dy, cz + dz)) put(cx + dx, y + dy, cz + dz, "oak_leaves[persistent=true]");
        }
    }

    // ---------------------------------------------------------------- Crystal Depths: a cave floor of amethyst far below

    private void crystal() {
        int floor = 4;
        for (int x = -R; x <= R; x++) for (int z = -R; z <= R; z++) {
            double n = noise(x, z, 6);
            int h = floor + (n > 0.7 ? 1 : 0) + (n > 0.85 ? 1 : 0);
            put(x, floor - 2, z, "deepslate");
            for (int y = floor - 1; y < h; y++) put(x, y, z, "tuff");
            put(x, h, z, n > 0.78 ? "amethyst_block" : noise(x, z, 3) > 0.6 ? "smooth_basalt" : n < 0.25 ? "calcite" : "tuff");
            if (r.nextInt(18) == 0) put(x, h + 1, z, pick("amethyst_cluster[facing=up]", "large_amethyst_bud[facing=up]", "medium_amethyst_bud[facing=up]"));
        }
        // big crystals out of reach, outside the border
        int[][] spikes = {{31, 8, 30}, {-29, 21, 38}, {9, -33, 26}, {-24, -26, 42}, {27, -23, 22}, {-36, -2, 34}, {17, 31, 28}, {35, 25, 18}, {-14, 35, 24}};
        for (int[] s : spikes) spike(s[0], s[1], floor, s[2]);
    }

    /** A leaning crystal of amethyst coming out of the floor. */
    private void spike(int cx, int cz, int floor, int height) {
        double lx = (cx > 0 ? -1 : 1) * 0.12, lz = (cz > 0 ? -1 : 1) * 0.12;
        for (int dy = 0; dy <= height; dy++) {
            double rr = 2.6 * (1 - dy / (double) (height + 2)) + 0.3;
            double ox = cx + lx * dy, oz = cz + lz * dy;
            int n = (int) Math.ceil(rr) + 1;
            for (int dx = -n; dx <= n; dx++) for (int dz = -n; dz <= n; dz++) {
                int x = (int) Math.round(ox) + dx, z = (int) Math.round(oz) + dz;
                if (Math.abs(x) > R || Math.abs(z) > R || Math.hypot(x - ox, z - oz) > rr) continue;
                put(x, floor + 1 + dy, z, dy > height - 2 ? "purple_stained_glass" : (dx + dz + dy) % 5 == 0 ? "purpur_block" : "amethyst_block");
            }
        }
    }

    // ---------------------------------------------------------------- helpers

    private String pick(String... a) {
        return a[r.nextInt(a.length)];
    }

    /** Smooth noise 0..1 (fixed per map: the same seed every time). */
    private double noise(double x, double z, double scale) {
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
}
