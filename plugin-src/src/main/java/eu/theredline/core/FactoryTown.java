package eu.theredline.core;

import java.util.Random;

/**
 * The town round Redline Factory's square (district-local coordinates; the square is x -36..35, z 12..62, the
 * boulevard z 0..11 north of it).
 * <ul>
 *   <li>The square is closed by houses on the west, the east and the south; in the middle of the south side stands
 *       the town hall with its clock tower, opposite the way in from the boulevard. In between: the big fountain
 *       with the AI core, trees and benches round it.</li>
 *   <li>Its quarters: the market (two rows of stalls) north-west, the café's terrace south-west, a little garden
 *       with a bandstand south-east, the bank ({@link FactoryBank}) north-east.</li>
 *   <li>Rows of town houses ({@link FactoryHouses}) along the boulevard, a park behind them.</li>
 * </ul>
 */
final class FactoryTown {
    private FactoryTown() {}

    /** The fountain's middle and the ring round it that stays free (people stroll there). */
    static final int FX = 0, FZ = 36, C1X = -13, C2X = 12, C1Z = 23, C2Z = 49;
    /** The bandstand's middle and the statue's. */
    static final int BX = 24, BZ = 48, SX = -25, SZ = 36;
    /** The town hall's front and the clock's height on its tower. */
    static final int HALL_Z = 64, TOWER_Z = 61, CLOCK_Y = 23;
    /** The leaderboards' stands (their middle x, all at z 60). */
    static final int[] BOARDS = {-20, 19, -30, 29};
    static final int BOARD_Z = 60;

    static void build(Tycoon.Build b, int d) {
        Random r = new Random(d * 977L + 13);
        ground(b);
        crossings(b);
        fountain(b);
        middle(b, r);
        market(b, r);
        terrace(b);
        garden(b, r);
        boards(b);
        townHall(b);
        for (FactoryHouses.Lot l : FactoryHouses.lots(d)) FactoryHouses.build(b, l);
        streetTrees(b, d);
        backPark(b, r);
        FactoryBank.build(b);
    }

    // ---------------------------------------------------------------- small things

    /** A street lamp: a stone foot, a thin post, two arms with lanterns. */
    static void lamp(Tycoon.Build b, int x, int z) {
        b.set(x, 1, z, "polished_blackstone_brick_wall[up=true]");
        b.box(x, 2, z, x, 4, z, "dark_oak_fence");
        b.set(x, 5, z, "dark_oak_fence[east=true,west=true]");
        for (int s : new int[]{-1, 1}) b.set(x + s, 5, z, "dark_oak_fence[" + (s < 0 ? "east" : "west") + "=true]").set(x + s, 4, z, "lantern[hanging=true]");
        b.set(x, 6, z, "lantern[hanging=false]");
    }

    /** A bench of stairs; {@code back} is the side its back is on (the sitter faces away from it). */
    static void bench(Tycoon.Build b, int x1, int z1, int x2, int z2, String back) {
        b.box(x1, 1, z1, x2, 1, z2, "spruce_stairs[facing=" + back + ",half=bottom,shape=straight]");
    }

    /** A round leafy tree; birch or oak. */
    static void tree(Tycoon.Build b, int x, int z, boolean birch, int h) {
        tree(b, x, z, birch ? "birch_log[axis=y]" : "oak_log[axis=y]", (birch ? "birch" : "oak") + "_leaves[persistent=true]", h, 2.9);
    }

    private static void tree(Tycoon.Build b, int x, int z, String log, String leaf, int h, double size) {
        b.box(x, 1, z, x, h, z, log);
        for (int dx = -3; dx <= 3; dx++) for (int dz = -3; dz <= 3; dz++) for (int dy = h - 2; dy <= h + 2; dy++) {
            double rr = Math.sqrt(dx * dx + dz * dz + (dy - h) * (dy - h) * 1.3);
            if (rr <= size && !(dx == 0 && dz == 0 && dy <= h)) b.set(x + dx, dy, z + dz, leaf);
        }
    }

    private static final String[] FLOWERS = {"poppy", "dandelion", "cornflower", "allium", "azure_bluet", "red_tulip", "orange_tulip", "pink_tulip", "oxeye_daisy"};

    /** A raised planter with a stone rim, earth and flowers (or a tree in the middle). */
    static void planter(Tycoon.Build b, int x1, int z1, int x2, int z2, Random r, boolean tree) {
        for (int x = x1; x <= x2; x++) for (int z = z1; z <= z2; z++) {
            boolean edge = x == x1 || x == x2 || z == z1 || z == z2;
            b.set(x, 0, z, edge ? "polished_andesite" : "grass_block");
            b.set(x, 1, z, edge ? "stone_brick_slab[type=bottom]" : r.nextInt(3) == 0 ? "short_grass" : FLOWERS[r.nextInt(FLOWERS.length)]);
        }
        if (tree) tree(b, (x1 + x2) / 2, (z1 + z2) / 2, r.nextBoolean(), 5);
    }

    // ---------------------------------------------------------------- the square

    /** Paving: setts in arches, light bands every eighth block, rings round the fountain, the two ways across. */
    private static void ground(Tycoon.Build b) {
        for (int x = -46; x <= 45; x++) for (int z = 12; z <= 78; z++) {
            boolean square = x >= -36 && x <= 35 && z <= 63;
            if (x >= 36 && z < 33) {
                b.set(x, 0, z, z == 12 ? "smooth_quartz" : "rf_cobble");
                continue;
            }
            if (!square) {
                b.set(x, 0, z, z > 63 && Math.abs(x + 0.5) > 14 && Math.abs(x + 0.5) < 17 || z >= 62 && z <= 63 || z >= 75 ? "polished_andesite" : "rf_foundation");
                continue;
            }
            double q = Math.hypot(x - FX, z - FZ);
            String g;
            if (q <= 15.4) g = q > 14.4 ? "polished_blackstone" : q > 13.4 ? "smooth_quartz" : q > 10.4 ? "rf_cobble" : q > 9.6 ? "smooth_quartz" : q > 5.6 ? "polished_andesite" : "stone_bricks";
            else if (x >= -4 && x <= 3 || z >= 33 && z <= 39) g = x == -4 || x == 3 || (z == 33 || z == 39) && (x < -4 || x > 3) ? "smooth_quartz" : "polished_andesite";
            else if (z == 12 || x == -36 || x == 35 || z == 63) g = "smooth_quartz";
            else g = Math.floorMod(x + 4, 8) == 0 || Math.floorMod(z - 1, 8) == 0 ? "polished_andesite" : "rf_cobble";
            b.set(x, 0, z, g);
        }
    }

    /** Zebra crossings over the boulevard: to the square and in front of every factory's gate. */
    private static void crossings(Tycoon.Build b) {
        for (int x : new int[]{-3, Tycoon.PX[0] + 46, Tycoon.PX[1] + 46, Tycoon.PX[2] + 46, Tycoon.PX[3] + 46})
            for (int z = 1; z <= 10; z++) b.box(x, 0, z, x + 4, 0, z, z % 2 == 1 ? "white_concrete" : "rf_asphalt");
    }

    /** The fountain: a wide basin with a rim to sit on, a stone bowl the water runs over, the AI core on top (a model). */
    private static void fountain(Tycoon.Build b) {
        for (int x = -6; x <= 6; x++) for (int z = -6; z <= 6; z++) {
            double rr = Math.hypot(x, z);
            if (rr <= 5.5 && rr > 4.5) b.set(FX + x, 0, FZ + z, "stone_bricks").set(FX + x, 1, FZ + z, "smooth_quartz_slab[type=bottom]");
            else if (rr <= 4.5) b.set(FX + x, -1, FZ + z, (x + z) % 2 == 0 ? "dark_prismarine" : "prismarine_bricks").set(FX + x, 0, FZ + z, "water");
            // the bowl on its foot
            if (rr <= 2.3 && rr > 1.5) b.set(FX + x, 3, FZ + z, "smooth_quartz_stairs[facing=" + (Math.abs(x) >= Math.abs(z) ? x > 0 ? "west" : "east" : z > 0 ? "north" : "south") + ",half=top,shape=straight]").set(FX + x, 4, FZ + z, "smooth_quartz_slab[type=bottom]");
            else if (rr <= 1.5) b.set(FX + x, 3, FZ + z, "smooth_quartz").set(FX + x, 4, FZ + z, "water");
        }
        for (int[] o : new int[][]{{0, 0}, {1, 0}, {-1, 0}, {0, 1}, {0, -1}}) b.box(FX + o[0], 0, FZ + o[1], FX + o[0], o[0] == 0 && o[1] == 0 ? 5 : 1, FZ + o[1], "chiseled_quartz_block");
        b.box(FX, 1, FZ, FX, 5, FZ, "quartz_pillar[axis=y]").set(FX, 6, FZ, "chiseled_quartz_block");
        // light in the water, jets over the rim of the bowl
        for (int[] o : new int[][]{{3, 0}, {-3, 0}, {0, 3}, {0, -3}}) {
            b.set(FX + o[0], -1, FZ + o[1], "sea_lantern");
            b.box(FX + o[0], 1, FZ + o[1], FX + o[0], 3, FZ + o[1], "water[level=8]");
            b.set(FX + o[0], 4, FZ + o[1], "water[level=1]").set(FX + o[0] * 2 / 3, 4, FZ + o[1] * 2 / 3, "water[level=1]").set(FX + o[0] * 2 / 3, 3, FZ + o[1] * 2 / 3, "smooth_quartz");
        }
    }

    /** Round the fountain: benches facing it, four trees in stone rings, lamps; lamps along the ways, the pylons at the way in. */
    private static void middle(Tycoon.Build b, Random r) {
        for (int sx : new int[]{-1, 1}) for (int sz : new int[]{-1, 1}) {
            int tx = sx < 0 ? -13 : 13, tz = FZ + sz * 13;
            for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++)
                b.set(tx + x, 0, tz + z, "grass_block").set(tx + x, 1, tz + z, x == 0 && z == 0 ? "oak_log[axis=y]" : FLOWERS[r.nextInt(FLOWERS.length)]);
            for (int i = -1; i <= 1; i++) {
                bench(b, tx - 2, tz + i, tx - 2, tz + i, "east");
                bench(b, tx + 2, tz + i, tx + 2, tz + i, "west");
                bench(b, tx + i, tz - 2, tx + i, tz - 2, "south");
                bench(b, tx + i, tz + 2, tx + i, tz + 2, "north");
            }
            for (int i : new int[]{-2, 2}) for (int k : new int[]{-2, 2}) b.set(tx + i, 1, tz + k, "stone_brick_slab[type=bottom]");
            tree(b, tx, tz, "oak_log[axis=y]", sx * sz > 0 ? "flowering_azalea_leaves[persistent=true]" : "oak_leaves[persistent=true]", 6, 3.1);
        }
        // benches facing the water
        bench(b, -8, FZ - 9, -6, FZ - 9, "north");
        bench(b, 6, FZ - 9, 8, FZ - 9, "north");
        for (int z : new int[]{17, 24, 58}) for (int x : new int[]{-5, 4}) lamp(b, x, z);
        for (int x : new int[]{-33, -17, 16, 32}) for (int z : new int[]{32, 40}) lamp(b, x, z);
        // the lane beside the bank
        planter(b, 41, 15, 45, 19, r, true);
        planter(b, 41, 25, 45, 29, r, true);
        bench(b, 45, 21, 45, 23, "east");
        lamp(b, 40, 22);
        // two pylons at the way in from the boulevard
        for (int x : new int[]{-7, 5}) {
            b.box(x, 1, 13, x + 1, 1, 14, "stone_bricks").box(x, 2, 13, x + 1, 5, 14, "smooth_quartz").box(x, 6, 13, x + 1, 6, 14, "chiseled_quartz_block");
            b.box(x, 7, 13, x + 1, 7, 14, "rf_neon_red");
            for (int i = 0; i < 2; i++) b.box(x + i, 5, 12, x + i, 5, 12, "red_wall_banner[facing=north]");
        }
        // the stands of the two "how to play" boards
        for (int x : new int[]{-10, 9}) {
            b.box(x - 1, 1, 43, x - 1, 4, 43, "dark_oak_fence").box(x + 2, 1, 43, x + 2, 4, 43, "dark_oak_fence");
            b.box(x, 2, 43, x + 1, 4, 43, "dark_oak_planks").box(x - 1, 5, 43, x + 2, 5, 43, "dark_oak_slab[type=bottom]");
        }
        // the statue of the town's first robot (a model) on its pedestal
        b.box(SX - 2, 1, SZ - 2, SX + 2, 1, SZ + 2, "stone_brick_slab[type=bottom]");
        b.box(SX - 1, 1, SZ - 1, SX + 1, 1, SZ + 1, "polished_blackstone").box(SX - 1, 2, SZ - 1, SX + 1, 2, SZ + 1, "polished_blackstone_bricks").box(SX - 1, 3, SZ - 1, SX + 1, 3, SZ + 1, "chiseled_polished_blackstone");
        for (int[] c : new int[][]{{-2, -2}, {2, -2}, {-2, 2}, {2, 2}}) b.set(SX + c[0], 2, SZ + c[1], "lantern[hanging=false]").set(SX + c[0], 1, SZ + c[1], "polished_blackstone");
    }

    /** North-west: the market - three stalls that sell the factory's things, three with food opposite them. */
    private static void market(Tycoon.Build b, Random r) {
        String[][] goods = {{"melon", "pumpkin", "hay_block[axis=y]"}, {"cake", "honeycomb_block", "potted_red_tulip"}, {"potted_blue_orchid", "potted_pink_tulip", "flowering_azalea"}};
        String[] colors = {"red", "cyan", "yellow", "lime", "orange", "pink"};
        for (int i = 0; i < 6; i++) {
            int[] st = i < 3 ? FactoryPlaza.STALLS[i] : FactoryPlaza.STALLS2[i - 3];
            FactoryHouses.F f = i < 3 ? new FactoryHouses.F(b, st[0], st[1] + 2, "south") : new FactoryHouses.F(b, st[0] + 4, st[1], "north");
            f.box(0, 0, 0, 4, 0, 2, "spruce_planks");
            // the counter, four posts, the striped roof falling to the front
            f.box(0, 1, 0, 4, 1, 0, "barrel[facing=up]");
            for (int u : new int[]{0, 4}) for (int v : new int[]{0, 2}) f.box(u, v == 0 ? 2 : 1, v, u, 3, v, "spruce_fence");
            for (int u = 0; u <= 4; u++) {
                String c = u % 2 == 0 ? colors[i] : "white";
                f.set(u, 4, 0, c + "_wool_stairs[facing={b},half=bottom,shape=straight]").set(u, 5, 1, c + "_wool_slab[type=bottom]").set(u, 4, 1, "light[level=14]");
                f.set(u, 4, 2, c + "_wool_stairs[facing={f},half=bottom,shape=straight]").set(u, 3, -1, c + "_wool_slab[type=top]");
            }
            f.box(1, 1, 2, 1, 2, 2, "rf_crate").set(3, 1, 2, "rf_crate");
            if (i >= 3) for (int k = 0; k < 3; k++) f.set(1 + k, 2, 0, goods[i - 3][k]);
            else f.set(1, 2, 0, "decorated_pot").set(3, 2, 0, "decorated_pot");
        }
        // carts and barrels at both ends of the lane
        for (int[] p : new int[][]{{-35, 20}, {-35, 21}, {-13, 16}, {-12, 16}}) b.set(p[0], 1, p[1], "barrel[facing=up]");
        b.set(-12, 1, 15, "rf_crate").set(-13, 1, 15, "rf_crate").set(-13, 2, 15, "melon").set(-35, 2, 21, "pumpkin");
    }

    /** South-west: the café's terrace - a wooden deck, tables under coloured parasols, flower boxes round it. */
    private static void terrace(Tycoon.Build b) {
        int x1 = -34, x2 = -20, z1 = 43, z2 = 55;
        b.box(x1, 0, z1, x2, 0, z2, "spruce_planks");
        for (int x = x1; x <= x2; x++) for (int z = z1; z <= z2; z++) {
            boolean edge = x == x2 || z == z1 || z == z2;
            boolean open = x == x2 && z >= 48 && z <= 50 || z == z1 && x >= -28 && x <= -26;
            if (edge && !open) b.set(x, 1, z, (x + z) % 3 == 0 ? "spruce_planks" : "flowering_azalea_leaves[persistent=true]");
        }
        String[] col = {"red", "orange", "red", "orange", "red", "orange"};
        int i = 0;
        for (int z : new int[]{46, 52}) for (int x : new int[]{-32, -27, -23}) {
            b.box(x, 1, z, x, 3, z, "dark_oak_fence").set(x, 1, z, "spruce_slab[type=top]").box(x, 2, z, x, 3, z, "dark_oak_fence");
            for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) b.set(x + dx, 4, z + dz, (dx == 0 && dz == 0 ? col[i] : (dx + dz) % 2 == 0 ? col[i] : "white") + "_wool_slab[type=bottom]");
            b.set(x, 5, z, "dark_oak_button[face=floor,facing=north,powered=false]");
            bench(b, x - 1, z, x - 1, z, "west");
            bench(b, x + 1, z, x + 1, z, "east");
            i++;
        }
        for (int x : new int[]{x1, x2}) for (int z : new int[]{z1, z2}) b.set(x, 1, z, "spruce_planks").set(x, 2, z, "lantern[hanging=false]");
    }

    /** South-east: a garden with gravel paths, hedges and trees, in the middle a bandstand with a copper roof. */
    private static void garden(Tycoon.Build b, Random r) {
        int x1 = 15, x2 = 34, z1 = 42, z2 = 55;
        for (int x = x1; x <= x2; x++) for (int z = z1; z <= z2; z++) {
            double q = Math.hypot(x - BX, z - BZ);
            boolean edge = x == x1 || x == x2 || z == z1 || z == z2, way = z >= BZ - 1 && z <= BZ + 1 && x < BX || x >= BX - 1 && x <= BX + 1 && z < BZ;
            if (q <= 6.2 || way) {
                b.set(x, 0, z, "gravel");
                continue;
            }
            if (edge) {
                b.set(x, 0, z, "polished_andesite").set(x, 1, z, "spruce_leaves[persistent=true]");
                continue;
            }
            b.set(x, 0, z, "grass_block");
            int k = r.nextInt(5);
            if (k < 2) b.set(x, 1, z, FLOWERS[r.nextInt(FLOWERS.length)]);
            else if (k == 2) b.set(x, 1, z, "short_grass");
        }
        tree(b, 17, 53, true, 5);
        tree(b, 32, 44, false, 5);
        tree(b, 32, 53, true, 6);
        // the bandstand: a round deck one step up, eight posts, a railing, the roof
        for (int x = -5; x <= 5; x++) for (int z = -5; z <= 5; z++) {
            double q = Math.hypot(x, z);
            if (q <= 4.5) b.set(BX + x, 1, BZ + z, q > 3.6 ? "smooth_quartz_slab[type=bottom]" : "spruce_slab[type=bottom]");
            boolean post = Math.abs(x) == 4 && Math.abs(z) == 1 || Math.abs(x) == 1 && Math.abs(z) == 4 || Math.abs(x) == 3 && Math.abs(z) == 3;
            if (post) b.set(BX + x, 1, BZ + z, "smooth_quartz").box(BX + x, 2, BZ + z, BX + x, 4, BZ + z, "birch_fence");
            else if (q <= 4.5 && q > 3.6 && !(x < 0 && z == 0) && !(z < 0 && x == 0)) b.set(BX + x, 1, BZ + z, "smooth_quartz").set(BX + x, 2, BZ + z, "birch_fence[" + (Math.abs(x) > Math.abs(z) ? "north=true,south=true" : "east=true,west=true") + "]");
            for (int k = 0; k < 4; k++) {
                double from = 5.4 - k * 1.45, to = from - 1.6;
                if (q <= from && q > to) b.set(BX + x, 5 + k, BZ + z, k == 0 ? "waxed_oxidized_cut_copper_slab[type=bottom]" : "waxed_oxidized_cut_copper");
            }
        }
        b.set(BX, 9, BZ, "waxed_oxidized_cut_copper").set(BX, 10, BZ, "lightning_rod[facing=up]");
        b.set(BX, 7, BZ, "iron_chain[axis=y]").set(BX, 6, BZ, "lantern[hanging=true]").set(BX, 8, BZ, "waxed_oxidized_cut_copper");
        b.set(BX - 1, 2, BZ + 2, "note_block").set(BX + 1, 2, BZ + 2, "jukebox");
        bench(b, 18, 45, 20, 45, "south");
        bench(b, 28, 54, 30, 54, "south");
    }

    /** The leaderboards' stands: a dark board in a wooden frame under a little roof (the text floats in front). */
    private static void boards(Tycoon.Build b) {
        for (int s : BOARDS) {
            int z = BOARD_Z;
            b.box(s - 3, 1, z, s + 3, 1, z, "stone_bricks").box(s - 3, 2, z, s + 3, 6, z, "rf_wall_dark");
            for (int x : new int[]{s - 4, s + 4}) b.set(x, 1, z, "stone_bricks").box(x, 2, z, x, 7, z, "dark_oak_log[axis=y]");
            b.box(s - 3, 7, z, s + 3, 7, z, "dark_oak_planks");
            b.box(s - 4, 8, z - 1, s + 4, 8, z - 1, "deepslate_tile_stairs[facing=south,half=bottom,shape=straight]");
            b.box(s - 4, 8, z + 1, s + 4, 8, z + 1, "deepslate_tile_stairs[facing=north,half=bottom,shape=straight]");
            b.box(s - 4, 8, z, s + 4, 8, z, "deepslate_tiles").box(s - 4, 9, z, s + 4, 9, z, "deepslate_tile_slab[type=bottom]");
            for (int x : new int[]{s - 3, s + 3}) b.set(x, 7, z - 1, "lantern[hanging=true]");
        }
    }

    // ---------------------------------------------------------------- the town hall

    /** The town hall: an arcade below, tall windows above, a red roof with gables, in the middle the clock tower. */
    private static void townHall(Tycoon.Build b) {
        int x1 = -14, x2 = 13, z1 = HALL_Z, z2 = 74, top = 13;
        String wall = "smooth_sandstone", trim = "smooth_quartz", low = "cut_sandstone";
        b.box(x1, 0, z1, x2, 0, z2, "polished_andesite");
        b.box(x1, 1, z2, x2, top, z2, wall).box(x1, 1, z1, x1, top, z2, wall).box(x2, 1, z1, x2, top, z2, wall);
        // the arcade: pillars and arches, behind them a lit wall with doors
        b.box(x1, 1, z1 + 3, x2, 6, z1 + 3, wall);
        b.box(x1 + 1, 6, z1 + 1, x2 - 1, 6, z1 + 2, "spruce_planks");
        for (int x = x1; x <= x2; x++) {
            int k = Math.floorMod(x - x1, 4);
            boolean right = x > 0;
            if (right) k = Math.floorMod(x2 - x, 4);
            if (k == 0) b.box(x, 1, z1, x, 6, z1, low).set(x, 1, z1, "stone_bricks");
            else {
                b.box(x, 5, z1, x, 6, z1, low);
                if (k != 2) b.set(x, 4, z1, "smooth_sandstone_stairs[facing=" + ((k == 1) != right ? "west" : "east") + ",half=top,shape=straight]");
                else {
                    b.set(x, 5, z1 + 1, "lantern[hanging=true]");
                    b.box(x, 1, z1 + 3, x, 3, z1 + 3, "glass_pane[east=true,west=true]").box(x, 1, z1 + 4, x, 3, z1 + 4, "bookshelf").set(x, 1, z1 + 3, wall);
                }
            }
        }
        // two storeys of tall windows between pilasters
        b.box(x1, 7, z1, x2, top, z1, wall).box(x1, 7, z1, x2, 7, z1, trim);
        for (int x = x1; x <= x2; x++) {
            int k = x > 0 ? Math.floorMod(x2 - x, 4) : Math.floorMod(x - x1, 4);
            if (k == 0) b.box(x, 8, z1, x, top, z1, low);
            else if (k == 2) {
                b.box(x, 8, z1, x, 11, z1, "glass_pane[east=true,west=true]").set(x, 10, z1, trim).set(x, 12, z1, trim);
                b.set(x, 7, z1 - 1, "smooth_quartz_slab[type=top]").set(x, 12, z1 - 1, "smooth_quartz_slab[type=bottom]");
                b.set(x, 9, z1 + 2, "light[level=14]");
            }
        }
        b.box(x1 + 1, 7, z1 + 1, x2 - 1, 7, z1 + 3, "spruce_planks").box(x1 + 1, 8, z1 + 4, x2 - 1, top, z1 + 4, "red_terracotta");
        for (int z = z1 + 2; z < z2; z += 3) for (int x : new int[]{x1, x2}) b.box(x, 8, z, x, 10, z, "glass_pane[north=true,south=true]").set(x == x1 ? x + 1 : x - 1, 9, z, "light[level=12]");
        for (int x = x1 + 3; x < x2; x += 4) b.box(x, 8, z2, x, 10, z2, "glass_pane[east=true,west=true]").set(x, 9, z2 - 1, "light[level=12]");
        // the cornice and the roof (its ridge along the front)
        b.box(x1 - 1, top, z1 - 1, x2 + 1, top, z1 - 1, "smooth_quartz_stairs[facing=south,half=top,shape=straight]").box(x1 - 1, top, z2 + 1, x2 + 1, top, z2 + 1, "smooth_quartz_stairs[facing=north,half=top,shape=straight]");
        b.box(x1, top + 1, z1, x2, top + 1, z2, trim);
        int half = (z2 - z1 + 3) / 2;
        for (int i = 0; i < half; i++) {
            int y = top + 1 + i, a = z1 - 1 + i, c = z2 + 1 - i;
            b.box(x1 - 1, y, a, x2 + 1, y, a, "brick_stairs[facing=south,half=bottom,shape=straight]").box(x1 - 1, y, c, x2 + 1, y, c, "brick_stairs[facing=north,half=bottom,shape=straight]");
            if (a + 1 <= c - 1) {
                b.box(x1, y, a + 1, x1, y, c - 1, wall).box(x2, y, a + 1, x2, y, c - 1, wall);
                b.box(x1 + 1, y, a + 1, x2 - 1, y, a + 1, "bricks").box(x1 + 1, y, c - 1, x2 - 1, y, c - 1, "bricks");
            }
        }
        b.box(x1 - 1, top + half + 1, (z1 + z2) / 2, x2 + 1, top + half + 1, (z1 + z2) / 2, "brick_slab[type=bottom]");
        // a gable over each wing
        for (int m : new int[]{-9, 8}) {
            for (int i = 0; i < 4; i++) {
                b.box(m - 3 + i, top + 1 + i, z1, m + 3 - i, top + 1 + i, z1, wall);
                b.set(m - 3 + i, top + 2 + i, z1, "smooth_quartz_stairs[facing=east,half=bottom,shape=straight]").set(m + 3 - i, top + 2 + i, z1, i == 3 ? "smooth_quartz" : "smooth_quartz_stairs[facing=west,half=bottom,shape=straight]");
                b.box(m - 3 + i, top + 1 + i, z1 + 1, m + 3 - i, top + 1 + i, z1 + 1 + i, "bricks");
            }
            b.set(m, top + 6, z1, "smooth_quartz_slab[type=bottom]").box(m, top + 2, z1, m, top + 3, z1, "glass_pane[east=true,west=true]").box(m, top + 2, z1 + 1, m, top + 3, z1 + 1, "yellow_stained_glass").set(m, top + 2, z1 + 2, "light[level=13]");
        }
        tower(b, wall, trim, low);
    }

    /** The tower: the main door under a balcony with flags, the clock (models) on all four sides, bells, a copper spire. */
    private static void tower(Tycoon.Build b, String wall, String trim, String low) {
        int x1 = -4, x2 = 3, z1 = TOWER_Z, z2 = TOWER_Z + 7, top = 27;
        for (int y = 1; y <= top; y++) for (int x = x1; x <= x2; x++) for (int z = z1; z <= z2; z++) {
            if (x != x1 && x != x2 && z != z1 && z != z2) continue;
            boolean corner = (x == x1 || x == x2) && (z == z1 || z == z2);
            b.set(x, y, z, y == 1 ? "stone_bricks" : corner ? (y % 2 == 0 ? low : trim) : y == 7 || y == 14 || y == 19 || y == top ? trim : y < 7 ? low : wall);
        }
        // the main door in an arch
        b.box(-2, 1, z1, 1, 5, z1, trim).box(-1, 1, z1, 0, 3, z1, "air").box(-1, 1, z1 + 1, 0, 3, z1 + 1, "dark_oak_planks");
        for (int y = 1; y <= 2; y++) b.set(-1, y, z1, "dark_oak_door[facing=south,half=" + (y == 1 ? "lower" : "upper") + ",hinge=right,open=false]").set(0, y, z1, "dark_oak_door[facing=south,half=" + (y == 1 ? "lower" : "upper") + ",hinge=left,open=false]");
        b.box(-1, 3, z1, 0, 3, z1, "yellow_stained_glass").box(-1, 3, z1 + 1, 0, 3, z1 + 1, "sea_lantern");
        for (int x : new int[]{-3, 2}) b.set(x, 4, z1 - 1, "lantern[hanging=true]").set(x, 5, z1 - 1, "smooth_quartz_slab[type=bottom]");
        // the REDLINE FACTORY sign, the balcony over it with flags
        for (int i = 0; i < 4; i++) b.set(-2 + i, 5, z1, "rf_signn_" + (4 - i));
        b.box(x1, 6, z1 - 2, x2, 6, z1 - 1, trim);
        for (int x = x1; x <= x2; x++) b.set(x, 7, z1 - 2, "iron_bars[east=true,west=true]");
        for (int x : new int[]{x1, x2}) b.set(x, 7, z1 - 1, "iron_bars[north=true,south=true]");
        b.box(-2, 8, z1, 1, 11, z1, trim).box(-1, 8, z1, 0, 10, z1, "glass_pane[east=true,west=true]").box(-1, 8, z1 + 3, 0, 10, z1 + 3, "red_terracotta").box(-1, 9, z1 + 1, 0, 9, z1 + 1, "light[level=14]");
        for (int x : new int[]{-3, 2}) b.set(x, 11, z1 - 1, "red_wall_banner[facing=north]");
        // small windows up the tower
        for (int y : new int[]{16}) {
            b.box(-1, y, z1, 0, y + 1, z1, "glass_pane[east=true,west=true]").box(-1, y, z1 + 1, 0, y + 1, z1 + 1, "yellow_stained_glass").box(-1, y, z1 + 2, 0, y, z1 + 2, "light[level=14]");
            for (int x : new int[]{x1, x2}) b.box(x, y, z1 + 3, x, y + 1, z1 + 4, "glass_pane[north=true,south=true]").box(x == x1 ? x + 1 : x - 1, y, z1 + 3, x == x1 ? x + 1 : x - 1, y + 1, z1 + 4, "yellow_stained_glass");
        }
        // cornices under and over the clock
        for (int y : new int[]{19, top}) for (int x = x1 - 1; x <= x2 + 1; x++) for (int z = z1 - 1; z <= z2 + 1; z++) {
            boolean ex = x < x1 || x > x2, ez = z < z1 || z > z2;
            if (ex || ez) b.set(x, y, z, "smooth_quartz_slab[type=" + (y == top ? "top" : "bottom") + "]");
        }
        // the open belfry
        for (int y = top + 1; y <= top + 3; y++) for (int x : new int[]{x1, x2}) for (int z : new int[]{z1, z2}) b.set(x, y, z, trim);
        for (int x : new int[]{-2, 1}) for (int z : new int[]{z1, z2}) b.box(x, top + 1, z, x, top + 3, z, "smooth_quartz");
        for (int z : new int[]{z1 + 2, z1 + 5}) for (int x : new int[]{x1, x2}) b.box(x, top + 1, z, x, top + 3, z, "smooth_quartz");
        b.box(x1, top, z1, x2, top, z2, trim).box(x1, top + 4, z1, x2, top + 4, z2, trim);
        b.set(-1, top + 3, z1 + 3, "bell[attachment=ceiling,facing=north]").set(0, top + 3, z1 + 4, "bell[attachment=ceiling,facing=north]").box(-1, top + 1, z1 + 4, 0, top + 1, z1 + 4, "light[level=15]");
        // the spire: a bulge, then steep up to the golden ball
        double[] half = {5, 5, 4.6, 4, 3.3, 2.7, 2.2, 1.8, 1.5, 1.2, 1, 1};
        double cz = (z1 + z2 + 1) / 2.0;
        for (int i = 0; i < half.length; i++) for (int x = -6; x <= 5; x++) for (int z = z1 - 2; z <= z2 + 2; z++) {
            double dx = Math.abs(x + 0.5), dz = Math.abs(z + 0.5 - cz), m = Math.max(Math.max(dx, dz), (dx + dz) * 0.74), next = i + 1 < half.length ? half[i + 1] : 0;
            if (m <= half[i] && (m > next - 1.01 || i == 0)) b.set(x, top + 5 + i, z, i == 0 ? "waxed_oxidized_cut_copper_slab[type=top]" : "waxed_oxidized_cut_copper");
        }
        int y = top + 5 + half.length;
        b.box(-1, y, (int) cz - 1, 0, y, (int) cz, "gold_block").set(-1, y + 1, (int) cz - 1, "lightning_rod[facing=up]");
    }

    // ---------------------------------------------------------------- the rest of the town

    /** Along the boulevard: a pavement, trees in stone rings and lamps before the houses and in the gaps between them. */
    private static void streetTrees(Tycoon.Build b, int d) {
        for (int x = -226; x <= 226; x++) if (x < -46 || x > 45) {
            for (int z = 12; z <= 13; z++) b.set(x, 0, z, Math.floorMod(x, 8) == 0 ? "polished_andesite" : "rf_sidewalk");
        }
        boolean[] built = new boolean[460];
        for (FactoryHouses.Lot l : FactoryHouses.lots(d)) if (l.z() == 14) for (int u = 0; u < l.w(); u++) built[l.x() - u + 230] = true;
        for (int x = -222; x <= 222; x++) {
            if (Math.abs(x) < 48 || built[x + 230]) continue;
            // the middle of a gap: three free blocks on both sides
            int a = x, c = x;
            while (a > -224 && !built[a - 1 + 230] && Math.abs(a - 1) >= 46) a--;
            while (c < 224 && !built[c + 1 + 230] && Math.abs(c + 1) >= 46) c++;
            if (x != (a + c) / 2 || c - a > 9 || c - a < 4) continue;
            b.box(a, 0, 14, c, 0, 24, "grass_block");
            b.box(a, 1, 25, c, 2, 25, "spruce_leaves[persistent=true]");
            tree(b, x, 19, (x & 1) == 0, 6);
            bench(b, x - 1, 15, x + 1, 15, "south");
            lamp(b, x, 13);
        }
    }

    /** Behind the houses: a lawn with groups of trees, flower beds and a path. */
    private static void backPark(Tycoon.Build b, Random r) {
        for (int side : new int[]{-1, 1}) {
            for (int x = 52; x <= 220; x += 13) {
                int tx = side * (x + r.nextInt(4)), tz = 38 + r.nextInt(6);
                tree(b, tx, tz, r.nextInt(3) == 0, 5 + r.nextInt(2));
                if (r.nextBoolean()) tree(b, tx + 5 * side, tz + 14 + r.nextInt(5), r.nextInt(3) == 0, 5);
                if (r.nextInt(3) == 0) planter(b, tx - 2, tz + 8, tx + 2, tz + 10, r, false);
            }
            for (int x = 48; x <= 226; x++) b.box(side * x, 0, 30, side * x, 0, 31, "gravel");
        }
    }
}
