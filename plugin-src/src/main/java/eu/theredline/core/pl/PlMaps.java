package eu.theredline.core.pl;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Random;

/**
 * What each Pillars map looks like, block by block (no server needed, so it can be drawn and checked from every side).
 * The layout is the same on all of them, so every map is equally fair: twelve islands on pillars in a ring, six islets
 * half way to the middle (each between two islands, a lucky block grows on it) and the big island with the well of sparks
 * in the middle. Everything else - materials, shapes, decoration, the land far below and round it - is each map's own.
 * Whatever lies below {@link Pillars#VOID_Y} or outside the border is only scenery.
 */
final class PlMaps {
    static final int MIN_Y = 0, R = 48, MAX_Y = Pillars.BUILD_TOP + 26;
    static final int ISLANDS = 12, RADIUS = 24, ISLETS = 6, ISLET_RADIUS = 13;
    private static final int Y = Pillars.Y;

    /** The materials of a map. {@code floor} is where its pillars stand. */
    private record Style(String top, String speck, String rim, String under, String shaft, String band, String lamp, String cover, int floor, boolean square) {}

    private final Map<Long, String> plan = new LinkedHashMap<>();
    private final Random r;
    private final Style s;

    private PlMaps(long seed, Style s) {
        r = new Random(seed);
        this.s = s;
    }

    private static Style style(Pillars.Theme t) {
        return switch (t) {
            case VOID -> new Style("end_stone", "end_stone_bricks", "purpur_block", "end_stone", "obsidian", "crying_obsidian", "pearlescent_froglight", "purpur_pillar[axis=y]", 26, false);
            case MAGMA -> new Style("polished_blackstone", "gilded_blackstone", "polished_blackstone_bricks", "blackstone", "basalt[axis=y]", "magma_block", "shroomlight", "polished_basalt[axis=y]", 18, false);
            case ICE -> new Style("snow_block", "packed_ice", "blue_ice", "packed_ice", "packed_ice", "blue_ice", "sea_lantern", "spruce_log[axis=y]", 5, false);
            case SKY -> new Style("grass_block", "moss_block", "grass_block", "dirt", "stripped_oak_log[axis=y]", "moss_block", "glowstone", "oak_log[axis=y]", 30, false);
            case CRYSTAL -> new Style("calcite", "amethyst_block", "smooth_basalt", "tuff", "calcite", "amethyst_block", "pearlescent_froglight", "purple_stained_glass", 4, false);
            case CANDY -> new Style("pink_concrete", "white_concrete", "white_wool", "brown_terracotta", "white_concrete", "red_concrete", "ochre_froglight", "red_concrete", 5, false);
            case SAKURA -> new Style("grass_block", "moss_block", "stone_bricks", "stone", "stripped_cherry_log[axis=y]", "red_concrete", "ochre_froglight", "red_concrete", 5, false);
            case NEON -> new Style("gray_concrete", "light_gray_concrete", "cyan_concrete", "gray_concrete", "gray_concrete", "sea_lantern", "sea_lantern", "black_concrete", 4, true);
        };
    }

    /** Where island i stands. */
    static int[] pillar(int i) {
        double a = Math.PI * 2 * i / ISLANDS;
        return new int[]{(int) Math.round(Math.cos(a) * RADIUS), (int) Math.round(Math.sin(a) * RADIUS)};
    }

    /** The middle of islet i: always between two islands. */
    static int[] islet(int i) {
        double a = Math.PI * 2 * i / ISLETS + Math.PI / ISLANDS;
        return new int[]{(int) Math.round(Math.cos(a) * ISLET_RADIUS), (int) Math.round(Math.sin(a) * ISLET_RADIUS)};
    }

    /** The heart of island i: near its outer edge, away from the fight. */
    static int[] heart(int i) {
        double a = Math.PI * 2 * i / ISLANDS;
        int[] c = pillar(i);
        return new int[]{c[0] + (int) Math.round(Math.cos(a) * 2), c[1] + (int) Math.round(Math.sin(a) * 2)};
    }

    static boolean onIsland(int dx, int dz, boolean square) {
        return square ? Math.abs(dx) <= 3 && Math.abs(dz) <= 3 : dx * dx + dz * dz <= 11;
    }

    static long key(int x, int y, int z) {
        return ((long) (x + 30000) << 38) | ((long) (y + 2048) << 26) | (z + 30000);
    }

    static int x(long k) { return (int) (k >>> 38) - 30000; }
    static int y(long k) { return (int) ((k >>> 26) & 0xFFF) - 2048; }
    static int z(long k) { return (int) (k & 0x3FFFFFF) - 30000; }

    private void put(int x, int y, int z, String b) {
        if (Math.abs(x) <= R && Math.abs(z) <= R && y >= MIN_Y && y <= MAX_Y) plan.put(key(x, y, z), b);
    }

    /** Scenery: never inside the space where the game is played. */
    private void far(int x, int y, int z, String b) {
        if (y > Pillars.VOID_Y - 2 && Math.hypot(x, z) < Pillars.EDGE + 2) return;
        put(x, y, z, b);
    }

    private boolean has(int x, int y, int z) {
        return plan.containsKey(key(x, y, z));
    }

    /** The blocks of a map ("minecraft:" left out, air not listed). */
    static Map<Long, String> of(Pillars.Theme t) {
        PlMaps m = new PlMaps(t.ordinal() * 31L + 7, style(t));
        switch (t) {
            case VOID -> m.hole();
            case MAGMA -> m.magma();
            case ICE -> m.ice();
            case SKY -> m.sky();
            case CRYSTAL -> m.crystal();
            case CANDY -> m.candy();
            case SAKURA -> m.sakura();
            case NEON -> m.city();
        }
        for (int i = 0; i < ISLANDS; i++) m.island(t, i);
        for (int i = 0; i < ISLETS; i++) m.islet(t, i);
        m.middle(t);
        return m.plan;
    }

    // ================================================================ where the game is played

    private void island(Pillars.Theme t, int i) {
        int[] c = pillar(i);
        int cx = c[0], cz = c[1];
        for (int dx = -3; dx <= 3; dx++) for (int dz = -3; dz <= 3; dz++) {
            if (!onIsland(dx, dz, s.square)) continue;
            boolean rim = !onIsland(dx + 1, dz, s.square) || !onIsland(dx - 1, dz, s.square) || !onIsland(dx, dz + 1, s.square) || !onIsland(dx, dz - 1, s.square);
            put(cx + dx, Y, cz + dz, rim ? s.rim : (dx * 5 + dz * 3 + 40) % 4 == 0 ? s.speck : s.top);
            put(cx + dx, Y - 1, cz + dz, s.under);
            if (s.square) continue;
            // the underside comes together towards the pillar
            int d = dx * dx + dz * dz;
            for (int k = 2; k <= 6; k++) if (d <= new int[]{9, 6, 4, 2, 1}[k - 2]) put(cx + dx, Y - k, cz + dz, k >= 5 ? s.shaft : s.under);
        }
        if (s.square) tower(cx, cz, i);
        else for (int y = s.floor; y <= Y - 6; y++) {
            int wide = y < s.floor + 3 ? 4 : y < s.floor + 7 ? 2 : 1;
            for (int dx = -2; dx <= 2; dx++) for (int dz = -2; dz <= 2; dz++)
                if (dx * dx + dz * dz <= wide) put(cx + dx, y, cz + dz, (y - s.floor) % 9 == 5 ? s.band : s.shaft);
        }
        // a pair of things at the sides, lights that show the way at night
        double a = Math.PI * 2 * i / ISLANDS;
        int px = (int) Math.round(-Math.sin(a) * 3), pz = (int) Math.round(Math.cos(a) * 3);
        for (int k : new int[]{-1, 1}) {
            int x = cx + px * k, z = cz + pz * k;
            if (!onIsland(px * k, pz * k, s.square)) {
                x = cx + (int) Math.signum(px * k) * 2;
                z = cz + (int) Math.signum(pz * k) * 2;
            }
            put(x, Y, z, s.lamp);
            switch (t) {
                case VOID -> put(x, Y + 1, z, "end_rod[facing=up]");
                case MAGMA -> put(x, Y + 1, z, "lantern[hanging=false]");
                case ICE -> put(x, Y + 1, z, "soul_lantern[hanging=false]");
                case SKY -> { put(x, Y, z, "grass_block"); put(x, Y + 1, z, k > 0 ? "azure_bluet" : "poppy"); }
                case CRYSTAL -> { put(x, Y, z, "amethyst_block"); put(x, Y + 1, z, "amethyst_cluster[facing=up]"); }
                case CANDY -> put(x, Y + 1, z, k > 0 ? "pink_candle[candles=3,lit=true]" : "red_candle[candles=3,lit=true]");
                case SAKURA -> { put(x, Y, z, "grass_block"); put(x, Y + 1, z, "pink_petals[flower_amount=4,facing=north]"); }
                case NEON -> put(x, Y + 1, z, "end_rod[facing=up]");
            }
        }
    }

    /** Neon: the islands are the flat roofs of towers, with lit windows all the way down. */
    private void tower(int cx, int cz, int i) {
        String glow = new String[]{"cyan", "magenta", "yellow", "lime", "orange", "light_blue"}[i % 6];
        for (int y = s.floor; y < Y - 1; y++) for (int dx = -3; dx <= 3; dx++) for (int dz = -3; dz <= 3; dz++) {
            if (Math.abs(dx) != 3 && Math.abs(dz) != 3) continue;
            boolean corner = Math.abs(dx) == 3 && Math.abs(dz) == 3, pane = !corner && (y - s.floor) % 4 > 1 && Math.floorMod(dx + dz, 2) == 1;
            put(cx + dx, y, cz + dz, corner ? "black_concrete" : pane ? r.nextInt(5) < 2 ? "ochre_froglight" : "blue_stained_glass" : (y - s.floor) % 12 == 9 ? glow + "_concrete" : "gray_concrete");
        }
        for (int dx = -2; dx <= 2; dx++) for (int dz = -2; dz <= 2; dz++) put(cx + dx, Y - 2, cz + dz, "gray_concrete");
    }

    private void islet(Pillars.Theme t, int i) {
        int[] c = islet(i);
        for (int dx = -2; dx <= 2; dx++) for (int dz = -2; dz <= 2; dz++) {
            int d = dx * dx + dz * dz;
            if (d > 4) continue;
            String top = switch (t) {
                // each map's islets have something of their own under the feet
                case CANDY -> d == 4 ? "slime_block" : d == 0 ? s.speck : s.top;
                case ICE -> d == 4 ? "blue_ice" : s.speck;
                case MAGMA -> d == 4 ? "magma_block" : s.top;
                default -> d == 4 ? s.rim : d == 0 ? s.speck : s.top;
            };
            put(c[0] + dx, Y, c[1] + dz, top);
            if (d <= 2) put(c[0] + dx, Y - 1, c[1] + dz, s.under);
            if (d <= 1) put(c[0] + dx, Y - 2, c[1] + dz, s.under);
        }
        put(c[0], Y - 3, c[1], s.shaft);
        put(c[0], Y - 4, c[1], s.lamp);
    }

    private void middle(Pillars.Theme t) {
        for (int dx = -6; dx <= 6; dx++) for (int dz = -6; dz <= 6; dz++) {
            double d = Math.hypot(dx, dz);
            if (d > 6.2) continue;
            put(dx, Y, dz, d > 5.2 ? s.rim : d < 2.3 ? s.speck : (dx * 5 + dz * 3 + 40) % 5 == 0 ? s.speck : s.top);
            put(dx, Y - 1, dz, s.under);
            for (int k = 2; k <= 9; k++) if (d <= 6.2 - k * 0.55) put(dx, Y - k, dz, k > 7 ? s.shaft : s.under);
        }
        for (int y = s.floor; y <= Y - 9; y++) {
            double wide = y < s.floor + 6 ? 3.2 : 2.3;
            for (int dx = -3; dx <= 3; dx++) for (int dz = -3; dz <= 3; dz++)
                if (Math.hypot(dx, dz) <= wide) put(dx, y, dz, (y - s.floor) % 9 == 5 ? s.band : s.shaft);
        }
        // the well: a lit base for the crystal (a model, see Pillars), and four stones to hide behind
        put(0, Y, 0, s.lamp);
        put(0, Y + 1, 0, s.rim.contains("[") ? s.lamp : s.rim);
        for (int[] q : new int[][]{{3, 3}, {3, -3}, {-3, 3}, {-3, -3}}) {
            put(q[0], Y + 1, q[1], s.cover);
            put(q[0], Y + 2, q[1], s.cover);
            put(q[0], Y + 3, q[1], switch (t) {
                case ICE -> "snow[layers=3]";
                case SKY -> "azalea_leaves[persistent=true]";
                case SAKURA -> "stone_brick_slab[type=bottom]";
                case MAGMA -> "polished_blackstone_slab[type=bottom]";
                case CANDY -> "pink_carpet";
                case VOID -> "purpur_slab[type=bottom]";
                case CRYSTAL -> "amethyst_cluster[facing=up]";
                case NEON -> "end_rod[facing=up]";
            });
        }
        if (t == Pillars.Theme.SAKURA) for (int z : new int[]{-5, 5}) torii(0, Y + 1, z, 2, 4);
    }

    /** A Japanese gate, the opening across x. */
    private void torii(int cx, int y, int cz, int half, int height) {
        for (int k : new int[]{-half, half}) for (int h = 0; h < height; h++) put(cx + k, y + h, cz, "red_concrete");
        for (int dx = -half; dx <= half; dx++) if (Math.abs(dx) != half) put(cx + dx, y + height - 2, cz, "red_concrete");
        for (int dx = -half - 1; dx <= half + 1; dx++) put(cx + dx, y + height, cz, "black_concrete");
    }

    // ================================================================ Void Spires: a black hole under the arena

    private void hole() {
        ball(0, 12, 0, 11, "black_concrete", "black_concrete");
        for (int x = -R; x <= R; x++) for (int z = -R; z <= R; z++) {
            double d = Math.hypot(x, z), a = Math.atan2(z, x);
            if (d < 14 || d > 40) continue;
            // the glowing disc, wound up like a galaxy
            double arm = Math.sin(a * 2 + d * 0.28) + noise(x, z, 3) - 0.5;
            if (arm < 0.15 - (28 - d) * 0.03) continue;
            put(x, 12, z, d < 18 ? "white_concrete" : d < 23 ? "magenta_concrete" : d < 30 ? "purple_concrete" : r.nextInt(3) == 0 ? "crying_obsidian" : "purple_stained_glass");
        }
        // pieces of a broken ring round the arena
        for (int k = 0; k < 9; k++) {
            double a0 = k * Math.PI * 2 / 9;
            for (double a = a0; a < a0 + 0.44; a += 0.015) for (int w = 0; w < 3; w++) {
                int x = (int) Math.round(Math.cos(a) * (41 + w)), z = (int) Math.round(Math.sin(a) * (41 + w)), y = (int) Math.round(Y + 8 + 9 * Math.sin(a * 2 + 1));
                far(x, y, z, w == 1 ? "purpur_block" : "end_stone_bricks");
                far(x, y - 1, z, r.nextInt(4) == 0 ? "crying_obsidian" : "obsidian");
            }
        }
    }

    // ================================================================ Magma Peaks: a lava sea between volcanoes

    private void magma() {
        for (int x = -R; x <= R; x++) for (int z = -R; z <= R; z++) {
            put(x, 16, z, "blackstone");
            put(x, 17, z, noise(x, z, 5) > 0.72 ? r.nextInt(3) == 0 ? "magma_block" : "basalt[axis=y]" : "lava");
        }
        int[][] cones = {{42, 10, 34}, {-40, 22, 44}, {12, -42, 30}, {-28, -38, 40}, {36, -32, 48}, {-44, -8, 28}, {22, 42, 38}};
        for (int[] c : cones) for (int h = 0; h <= c[2]; h++) {
            double rad = 3 + (c[2] - h) * 0.27;
            int n = (int) rad + 2;
            for (int dx = -n; dx <= n; dx++) for (int dz = -n; dz <= n; dz++) {
                double d = Math.hypot(dx, dz) + (noise(c[0] + dx, c[1] + dz + h * 2, 3) - 0.5) * 2;
                if (d > rad || d < rad - 2.4) continue;
                double a = Math.atan2(dz, dx) + h * 0.03;
                boolean flow = Math.abs(Math.sin(a * 1.5 + c[2])) < 0.13;
                far(c[0] + dx, 17 + h, c[1] + dz, flow ? "magma_block" : r.nextInt(9) == 0 ? "blackstone" : h > c[2] - 4 ? "smooth_basalt" : "deepslate");
            }
            if (h == c[2] - 2) for (int dx = -2; dx <= 2; dx++) for (int dz = -2; dz <= 2; dz++) if (dx * dx + dz * dz <= 5) far(c[0] + dx, 17 + h, c[1] + dz, "shroomlight");
        }
    }

    // ================================================================ Frozen Spires: an icy sea, icebergs and northern lights

    private void ice() {
        int sea = 5;
        for (int x = -R; x <= R; x++) for (int z = -R; z <= R; z++) {
            put(x, sea - 2, z, "packed_ice");
            put(x, sea - 1, z, "water");
            put(x, sea, z, noise(x, z, 6) > 0.58 ? noise(x, z, 3) > 0.5 ? "packed_ice" : "snow_block" : "water");
        }
        double[][] bergs = {{41, 9, 50}, {-38, 24, 62}, {10, -42, 44}, {-27, -36, 68}, {36, -31, 40}, {-44, -6, 52}, {22, 40, 58}};
        for (double[] b : bergs) cone((int) b[0], (int) b[1], sea, (int) b[2], 8, (h, top) -> h > top * 0.7 ? "snow_block" : r.nextInt(6) == 0 ? "blue_ice" : "packed_ice");
        // the lights: curtains of glass high up
        for (int band = 0; band < 3; band++) for (double x = -46; x <= 46; x += 0.5) {
            int z = (int) Math.round(-30 + band * 30 + 9 * Math.sin(x / 11.0 + band * 2)), y = Y + 38 + (int) Math.round(3 * Math.sin(x / 7.0 + band));
            int len = 3 + (int) (4 * noise(x + band * 50, 3, 4));
            for (int k = 0; k < len; k++) put((int) Math.round(x), y + k, z, k == 0 ? "lime_stained_glass" : k < 3 ? "green_stained_glass" : k < 5 ? "cyan_stained_glass" : "purple_stained_glass");
        }
    }

    // ================================================================ Sky Garden: clouds below, islands with trees and balloons round it

    private void sky() {
        for (int x = -R; x <= R; x++) for (int z = -R; z <= R; z++) {
            double n = noise(x, z, 8);
            if (n < 0.42) continue;
            int up = (int) ((n - 0.42) * 9);
            for (int k = -(up / 2); k <= up; k++) put(x, 24 + k, z, k == up ? "white_wool" : k < 0 ? "light_gray_wool" : "white_concrete");
        }
        int[][] isles = {{42, 5, 54, 6}, {-40, 20, 48, 6}, {8, -42, 60, 5}, {-29, -34, 44, 7}, {34, -31, 66, 5}, {-44, -8, 72, 4}, {20, 41, 68, 6}};
        for (int[] q : isles) {
            for (int dx = -q[3]; dx <= q[3]; dx++) for (int dz = -q[3]; dz <= q[3]; dz++) {
                double d = Math.hypot(dx, dz) + (noise(q[0] + dx, q[1] + dz, 2) - 0.5) * 1.4;
                if (d > q[3]) continue;
                far(q[0] + dx, q[2], q[1] + dz, "grass_block");
                int depth = (int) Math.round((q[3] - d) * 1.4) + 2;
                for (int k = 1; k <= depth; k++) far(q[0] + dx, q[2] - k, q[1] + dz, k > 2 ? "stone" : "dirt");
                if (r.nextInt(5) == 0 && d < q[3] - 1) far(q[0] + dx, q[2] + 1, q[1] + dz, r.nextInt(3) == 0 ? r.nextBoolean() ? "poppy" : "dandelion" : "short_grass");
            }
            tree(q[0], q[2] + 1, q[1], "oak_log[axis=y]", "oak_leaves[persistent=true]", 5, 3);
        }
        balloon(-22, Y + 14, 40, "red", "white");
        balloon(43, Y + 24, -12, "yellow", "orange");
        balloon(-10, Y + 26, -44, "light_blue", "white");
    }

    private void balloon(int cx, int cy, int cz, String one, String two) {
        for (int dy = -5; dy <= 6; dy++) for (int dx = -5; dx <= 5; dx++) for (int dz = -5; dz <= 5; dz++) {
            double rad = dy < 0 ? 5.3 * Math.sqrt(1 - dy * dy / 40.0) - (dy < -2 ? (-dy - 2) * 0.7 : 0) : 5.3 * Math.sqrt(Math.max(0, 1 - dy * dy / 42.0)), d = Math.hypot(dx, dz);
            if (d > rad || d < rad - 1.6 && dy < 5) continue;
            far(cx + dx, cy + dy, cz + dz, (int) Math.floor((Math.atan2(dz, dx) + Math.PI) / Math.PI * 4) % 2 == 0 ? one + "_wool" : two + "_wool");
        }
        for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) {
            far(cx + dx, cy - 10, cz + dz, "spruce_planks");
            if (dx != 0 || dz != 0) far(cx + dx, cy - 9, cz + dz, "spruce_fence");
            if (dx != 0 && dz != 0) for (int k = 6; k <= 8; k++) far(cx + dx, cy - k, cz + dz, "spruce_fence");
        }
    }

    // ================================================================ Crystal Depths: a cave floor with giant crystals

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
        // (their tips lean towards the middle, but stay outside the border)
        int[][] spikes = {{42, 10, 70}, {-38, 26, 86}, {11, -43, 62}, {-30, -34, 92}, {36, -30, 56}, {-45, -4, 76}, {21, 41, 66}, {44, 34, 48}, {-18, 43, 58}};
        for (int[] q : spikes) for (int dy = 0; dy <= q[2]; dy++) {
            double rr = 4.2 * (1 - dy / (double) (q[2] + 2)) + 0.4, ox = q[0] * (1 - dy * 0.0012), oz = q[1] * (1 - dy * 0.0012);
            int n = (int) Math.ceil(rr) + 1;
            for (int dx = -n; dx <= n; dx++) for (int dz = -n; dz <= n; dz++) {
                int x = (int) Math.round(ox) + dx, z = (int) Math.round(oz) + dz;
                double d = Math.abs(x - ox) + Math.abs(z - oz);
                if (d > rr * 1.3 || d < rr * 1.3 - 2.6) continue;
                far(x, floor + 1 + dy, z, dy > q[2] - 5 ? "purple_stained_glass" : Math.floorMod(dx - dz + dy, 11) == 0 ? "pearlescent_froglight" : Math.floorMod(dx + dz, 4) == 0 ? "purpur_block" : "amethyst_block");
            }
        }
    }

    // ================================================================ Candy Land: strawberry milk, lollipops, candy canes and doughnuts

    private void candy() {
        for (int x = -R; x <= R; x++) for (int z = -R; z <= R; z++) {
            double n = noise(x, z, 7);
            put(x, 4, z, "white_concrete");
            put(x, 5, z, n > 0.66 ? "white_wool" : n > 0.58 ? "white_concrete" : n > 0.3 ? "pink_concrete" : "magenta_terracotta");
            if (n > 0.76) put(x, 6, z, "white_wool");
            if (r.nextInt(70) == 0 && n <= 0.58) put(x, 6, z, pick("red_concrete", "yellow_concrete", "lime_concrete", "light_blue_concrete"));
        }
        int[][] pops = {{42, 6, 74, 6}, {-36, 27, 84, 7}, {-31, -34, 70, 6}, {24, 40, 82, 6}, {5, -43, 78, 7}};
        String[][] pair = {{"red", "white"}, {"lime", "yellow"}, {"light_blue", "white"}, {"magenta", "pink"}, {"orange", "yellow"}};
        for (int i = 0; i < pops.length; i++) {
            int[] q = pops[i];
            for (int y = 6; y < q[2] - q[3]; y++) for (int dx = 0; dx <= 1; dx++) for (int dz = 0; dz <= 1; dz++) far(q[0] + dx, y, q[1] + dz, "white_concrete");
            // a flat round sweet with a spiral, facing the arena
            double yaw = Math.atan2(q[1], q[0]), sx = -Math.sin(yaw), sz = Math.cos(yaw), fx = Math.cos(yaw), fz = Math.sin(yaw);
            for (double u = -q[3]; u <= q[3]; u += 0.5) for (double v = -q[3]; v <= q[3]; v += 0.5) for (double w = -1; w <= 1; w += 0.5) {
                double d = Math.hypot(u, v);
                if (d > q[3] - Math.abs(w) * 0.6) continue;
                boolean a = Math.sin(Math.atan2(v, u) * 2 + d * 1.1) > 0;
                far((int) Math.round(q[0] + sx * u + fx * w), (int) Math.round(q[2] + v), (int) Math.round(q[1] + sz * u + fz * w), pair[i][a ? 0 : 1] + "_concrete");
            }
        }
        // canes with a hook
        for (int[] q : new int[][]{{36, -30, 58}, {-45, -4, 66}, {-14, 44, 60}, {44, 30, 50}, {28, -44, 70}}) {
            int hx = q[0] > 0 ? 1 : -1;
            for (int y = 6; y <= q[2]; y++) for (int dx = 0; dx <= 2; dx++) for (int dz = 0; dz <= 2; dz++) far(q[0] + dx, y, q[1] + dz, Math.floorMod(y + dx - dz, 6) < 3 ? "red_concrete" : "white_concrete");
            for (double a = 0; a <= Math.PI; a += 0.08) for (int w = 0; w <= 2; w++) for (int e = 0; e <= 2; e++)
                far((int) Math.round(q[0] + 1 + hx * (4 - 4 * Math.cos(a))) + e - 1, (int) Math.round(q[2] + 5 * Math.sin(a)), q[1] + w, Math.floorMod((int) (a * 5) - w, 4) < 2 ? "red_concrete" : "white_concrete");
        }
        // doughnuts in the sky
        for (int[] q : new int[][]{{-24, Y + 22, 38}, {40, Y + 26, -14}, {-42, Y + 14, -20}})
            for (double a = 0; a < Math.PI * 2; a += 0.05) for (double b = 0; b < Math.PI * 2; b += 0.2) for (double k = 0.5; k <= 2.1; k += 0.5) {
                double rad = 4.4 + k * Math.cos(b);
                String m = Math.sin(b) > 0.2 ? r.nextInt(12) == 0 ? pick("yellow", "lime", "light_blue", "white") + "_concrete" : "pink_concrete" : "orange_terracotta";
                far((int) Math.round(q[0] + Math.cos(a) * rad), (int) Math.round(q[1] + k * Math.sin(b) + Math.cos(a) * 2), (int) Math.round(q[2] + Math.sin(a) * rad), m);
            }
    }

    // ================================================================ Sakura Shrine: a lake, cherry trees on rocks, a great gate

    private void sakura() {
        int sea = 5;
        for (int x = -R; x <= R; x++) for (int z = -R; z <= R; z++) {
            put(x, sea - 2, z, "sand");
            put(x, sea - 1, z, "water");
            boolean land = noise(x, z, 9) > 0.63;
            put(x, sea, z, land ? "grass_block" : "water");
            if (land && r.nextInt(3) == 0) put(x, sea + 1, z, "pink_petals[flower_amount=" + (1 + r.nextInt(4)) + ",facing=north]");
            else if (!land && r.nextInt(40) == 0) put(x, sea + 1, z, "lily_pad");
        }
        int[][] rocks = {{41, 8, 52}, {-38, 24, 60}, {-29, -36, 46}, {36, -31, 64}, {-45, -6, 70}, {22, 41, 56}};
        for (int[] q : rocks) {
            cone(q[0], q[1], sea, q[2] - sea, 7, (h, top) -> h > top - 2 ? "grass_block" : r.nextInt(5) == 0 ? "mossy_cobblestone" : r.nextInt(4) == 0 ? "andesite" : "stone");
            for (int dx = -5; dx <= 5; dx++) for (int dz = -5; dz <= 5; dz++) if (dx * dx + dz * dz <= 24) {
                far(q[0] + dx, q[2], q[1] + dz, "grass_block");
                if (dx * dx + dz * dz <= 14) far(q[0] + dx, q[2] - 1, q[1] + dz, "stone");
            }
            tree(q[0], q[2] + 1, q[1], "cherry_log[axis=y]", "cherry_leaves[persistent=true]", 7, 5);
        }
        // the great gate stands in the lake to the north
        for (int k : new int[]{-13, 13}) for (int y = sea; y <= Y + 14; y++) for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) far(k + dx, y, -43 + dz, y < sea + 4 ? "black_concrete" : "red_concrete");
        for (int dx = -17; dx <= 17; dx++) for (int dz = -1; dz <= 1; dz++) {
            far(dx, Y + 8, -43 + dz, "red_concrete");
            int up = Math.abs(dx) > 14 ? 1 : 0;
            far(dx, Y + 14 + up, -43 + dz, "red_concrete");
            far(dx, Y + 15 + up, -43 + dz, "red_concrete");
            far(dx, Y + 16 + up, -43 + dz, "black_concrete");
        }
        for (int dx = -1; dx <= 1; dx++) for (int y = Y + 9; y <= Y + 13; y++) far(dx, y, -43, "gold_block");
    }

    // ================================================================ Neon City: streets far below, towers with lit windows

    private void city() {
        for (int x = -R; x <= R; x++) for (int z = -R; z <= R; z++) {
            boolean sx = Math.floorMod(x + 6, 24) < 4, sz = Math.floorMod(z + 6, 24) < 4;
            put(x, 3, z, "black_concrete");
            put(x, 4, z, sx || sz ? Math.floorMod(x + 6, 24) == 1 && !sz && Math.floorMod(z, 4) < 2 || Math.floorMod(z + 6, 24) == 1 && !sx && Math.floorMod(x, 4) < 2 ? "yellow_concrete" : "black_concrete"
                    : Math.floorMod(x + 6, 24) == 4 || Math.floorMod(x + 6, 24) == 23 || Math.floorMod(z + 6, 24) == 4 || Math.floorMod(z + 6, 24) == 23 ? "light_gray_concrete" : "gray_concrete");
        }
        String[] glow = {"magenta", "cyan", "lime", "orange", "light_blue", "yellow", "red", "purple"};
        int k = 0;
        for (int gx = -44; gx <= 44; gx += 11) for (int gz = -44; gz <= 44; gz += 11) {
            if (Math.hypot(gx, gz) < 40) continue;
            int top = 40 + (int) (hash(gx, gz) * 56), c = k++ % glow.length;
            for (int y = 5; y <= top; y++) for (int dx = -4; dx <= 4; dx++) for (int dz = -4; dz <= 4; dz++) {
                boolean side = Math.abs(dx) == 4 || Math.abs(dz) == 4;
                if (!side && y != top) continue;
                boolean corner = Math.abs(dx) == 4 && Math.abs(dz) == 4, pane = side && !corner && y % 4 > 1 && Math.floorMod(dx + dz, 3) != 0;
                far(gx + dx, y, gz + dz, corner ? glow[c] + "_concrete" : y == top ? "gray_concrete" : pane ? hash(gx * 31 + dx * 7 + y, gz * 17 + dz * 5) > 0.55 ? "ochre_froglight" : "blue_stained_glass" : k % 2 == 0 ? "gray_concrete" : "black_concrete");
            }
            // an aerial, and a bright sign on the side that looks at the arena
            for (int y = top + 1; y <= top + 6; y++) far(gx, y, gz, y == top + 6 ? "redstone_block" : "iron_bars");
            boolean alongX = Math.abs(gx) >= Math.abs(gz);
            int f = alongX ? -(int) Math.signum(gx) * 5 : -(int) Math.signum(gz) * 5;
            for (int a = -2; a <= 2; a++) for (int y = top - 16; y <= top - 5; y++) {
                boolean edge = Math.abs(a) == 2 || y == top - 16 || y == top - 5;
                far(alongX ? gx + f : gx + a, y, alongX ? gz + a : gz + f, edge ? "sea_lantern" : (y + a + 40) % 3 == 0 ? "white_concrete" : glow[(c + 3) % glow.length] + "_concrete");
            }
        }
    }

    // ================================================================ helpers

    private interface Pick { String at(int h, int top); }

    /** A rough rock standing on the ground, hollow so it costs little. */
    private void cone(int cx, int cz, int ground, int height, int base, Pick m) {
        for (int h = 0; h <= height; h++) {
            double rad = base * (1 - 0.72 * h / height) + 0.6;
            int n = (int) rad + 2;
            for (int dx = -n; dx <= n; dx++) for (int dz = -n; dz <= n; dz++) {
                double d = Math.hypot(dx, dz) + (noise(cx + dx + h * 0.7, cz + dz - h * 0.7, 3) - 0.5) * 2.2;
                if (d <= rad && (d > rad - 2.2 || h > height - 3)) far(cx + dx, ground + h, cz + dz, m.at(h, height));
            }
        }
    }

    private void ball(int cx, int cy, int cz, double rad, String one, String two) {
        int n = (int) Math.ceil(rad);
        for (int dx = -n; dx <= n; dx++) for (int dy = -n; dy <= n; dy++) for (int dz = -n; dz <= n; dz++) {
            double d = Math.sqrt(dx * dx + dy * dy + dz * dz);
            if (d <= rad && d > rad - 1.8) put(cx + dx, cy + dy, cz + dz, r.nextBoolean() ? one : two);
        }
    }

    private void tree(int x, int y, int z, String log, String leaves, int height, int wide) {
        for (int dx = -wide; dx <= wide; dx++) for (int dy = -2; dy <= wide - 1; dy++) for (int dz = -wide; dz <= wide; dz++)
            if (Math.sqrt(dx * dx + dy * dy * 2.2 + dz * dz) + noise(x + dx + dy, z + dz, 2) * 0.9 <= wide) far(x + dx, y + height - 1 + dy, z + dz, leaves);
        for (int k = 0; k < height; k++) far(x, y + k, z, log);
    }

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
