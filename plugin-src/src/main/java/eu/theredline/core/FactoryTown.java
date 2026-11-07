package eu.theredline.core;

import java.util.Random;

/**
 * The town round Redline Factory's plaza, built by hand-made rules instead of scattered blocks (district-local
 * coordinates; the plaza is x -40..39, z 12..62, the boulevard z 0..11 north of it).
 * <ul>
 *   <li>The plaza: two avenues crossing at a hedged court; in it the fountain with the AI core on its column,
 *       benches facing the water, lamps at every corner and opening.</li>
 *   <li>Its quarters: the market (stalls, barrels, crates) north-west, the café with its terrace south-west,
 *       a park with a pond south-east, the bank north-east; the three leaderboards on screens along the south.</li>
 *   <li>Along the boulevard on both sides of the plaza: a row of town houses (shops below, flats above, things
 *       on the roofs), and a park with trees behind them.</li>
 * </ul>
 */
final class FactoryTown {
    private FactoryTown() {}

    /** The fountain's middle and the hedged court round it. */
    static final int FX = 0, FZ = 36, C1X = -13, C2X = 12, C1Z = 23, C2Z = 49;

    static void build(Tycoon.Build b, int d) {
        Random r = new Random(d * 977L + 13);
        ground(b);
        fountain(b);
        court(b);
        market(b, r);
        cafe(b);
        park(b, r);
        bankFront(b);
        screens(b);
        houses(b, r);
        backPark(b, r);
    }

    // ---------------------------------------------------------------- small things

    static void lamp(Tycoon.Build b, int x, int z) {
        b.set(x, 1, z, "rf_concrete");
        b.box(x, 2, z, x, 3, z, "rf_beam");
        b.set(x, 4, z, "rf_lamp");
        b.set(x, 5, z, "light[level=15]");
    }

    /** A bench of stairs; {@code back} is the side its back is on (the sitter faces away from it). */
    static void bench(Tycoon.Build b, int x1, int z1, int x2, int z2, String back) {
        b.box(x1, 1, z1, x2, 1, z2, "spruce_stairs[facing=" + back + ",half=bottom,shape=straight]");
    }

    /** A round leafy tree; birch or oak. */
    static void tree(Tycoon.Build b, int x, int z, boolean birch, int h) {
        String log = birch ? "birch_log[axis=y]" : "oak_log[axis=y]", leaf = (birch ? "birch" : "oak") + "_leaves[persistent=true]";
        b.box(x, 1, z, x, h, z, log);
        for (int dx = -3; dx <= 3; dx++) for (int dz = -3; dz <= 3; dz++) for (int dy = h - 2; dy <= h + 2; dy++) {
            double rr = Math.sqrt(dx * dx + dz * dz + (dy - h) * (dy - h) * 1.3);
            if (rr <= 2.9 && !(dx == 0 && dz == 0 && dy <= h)) b.set(x + dx, dy, z + dz, leaf);
        }
    }

    /** A raised planter with a curb rim, earth and flowers (or a tree in the middle). */
    static void planter(Tycoon.Build b, int x1, int z1, int x2, int z2, Random r, boolean tree) {
        String[] flowers = {"poppy", "dandelion", "cornflower", "allium", "azure_bluet", "red_tulip", "orange_tulip", "pink_tulip", "oxeye_daisy"};
        for (int x = x1; x <= x2; x++) for (int z = z1; z <= z2; z++) {
            boolean edge = x == x1 || x == x2 || z == z1 || z == z2;
            b.set(x, 0, z, edge ? "rf_curb" : "grass_block");
            b.set(x, 1, z, edge ? "polished_andesite_slab[type=bottom]" : r.nextInt(3) == 0 ? "short_grass" : flowers[r.nextInt(flowers.length)]);
        }
        if (tree) tree(b, (x1 + x2) / 2, (z1 + z2) / 2, r.nextBoolean(), 5);
    }

    // ---------------------------------------------------------------- the plaza

    private static void ground(Tycoon.Build b) {
        for (int x = -40; x <= 39; x++) for (int z = 12; z <= 62; z++) {
            boolean ns = x >= -3 && x <= 2, ew = z >= 34 && z <= 39;
            String g = "rf_plaza";
            if (ns || ew) g = x == -3 || x == 2 && !ew || (z == 34 || z == 39) && !ns ? "rf_dark_tile" : "polished_andesite";
            boolean court = x >= C1X && x <= C2X && z >= C1Z && z <= C2Z;
            if (court) {
                double rr = Math.hypot(x - FX, z - FZ);
                g = x == C1X || x == C2X || z == C1Z || z == C2Z ? "rf_curb" : rr <= 8.6 ? "rf_dark_tile" : (x + z) % 2 == 0 ? "rf_plaza" : "polished_andesite";
            }
            b.set(x, 0, z, g);
        }
        // the plaza's rim along the boulevard
        for (int x = -40; x <= 39; x++) b.set(x, 0, 12, "rf_curb");
    }

    /** The fountain: a basin, a rim, a pedestal with the logo column; the AI core sits on top (a model). */
    private static void fountain(Tycoon.Build b) {
        for (int x = -6; x <= 6; x++) for (int z = -6; z <= 6; z++) {
            double rr = Math.hypot(x, z);
            if (rr <= 5.4 && rr > 4.4) {
                b.set(FX + x, 0, FZ + z, "rf_dark_tile");
                b.set(FX + x, 1, FZ + z, "rf_curb");
            } else if (rr <= 4.4) {
                b.set(FX + x, 0, FZ + z, "water");
                b.set(FX + x, -1, FZ + z, "rf_dark_tile");
            }
        }
        b.box(FX - 1, 0, FZ - 1, FX + 1, 0, FZ + 1, "rf_concrete");
        b.box(FX - 1, 1, FZ - 1, FX + 1, 1, FZ + 1, "rf_concrete");
        b.box(FX, 2, FZ, FX, 5, FZ, "rf_logo");
        b.set(FX, 6, FZ, "rf_neon_red");
    }

    /** The court: a hedge with openings for the avenues, benches facing the fountain, lamps, the info stands. */
    private static void court(Tycoon.Build b) {
        for (int x = C1X; x <= C2X; x++) for (int z = C1Z; z <= C2Z; z++) {
            boolean edge = x == C1X || x == C2X || z == C1Z || z == C2Z;
            boolean opening = (z == C1Z || z == C2Z) && x >= -3 && x <= 2 || (x == C1X || x == C2X) && z >= 34 && z <= 39;
            if (edge && !opening) b.set(x, 1, z, "spruce_leaves[persistent=true]");
        }
        bench(b, -10, C1Z + 1, -6, C1Z + 1, "north");
        bench(b, 5, C1Z + 1, 9, C1Z + 1, "north");
        bench(b, -10, C2Z - 1, -6, C2Z - 1, "south");
        bench(b, 5, C2Z - 1, 9, C2Z - 1, "south");
        bench(b, C1X + 1, 26, C1X + 1, 30, "west");
        bench(b, C1X + 1, 42, C1X + 1, 46, "west");
        bench(b, C2X - 1, 26, C2X - 1, 30, "east");
        bench(b, C2X - 1, 42, C2X - 1, 46, "east");
        for (int[] l : new int[][]{{C1X + 1, C1Z + 1}, {C2X - 1, C1Z + 1}, {C1X + 1, C2Z - 1}, {C2X - 1, C2Z - 1}}) lamp(b, l[0], l[1]);
        // lamps flanking the four openings, outside the hedge
        for (int[] l : new int[][]{{-4, C1Z - 1}, {3, C1Z - 1}, {-4, C2Z + 1}, {3, C2Z + 1}, {C1X - 1, 33}, {C1X - 1, 40}, {C2X + 1, 33}, {C2X + 1, 40}}) lamp(b, l[0], l[1]);
        // the avenues' lamps
        for (int z : new int[]{15, 19, 54}) {
            lamp(b, -4, z);
            lamp(b, 3, z);
        }
        for (int x : new int[]{-36, -28, -20, 19, 27, 35}) {
            lamp(b, x, 33);
            lamp(b, x, 40);
        }
        // stands under the two "how to play" boards
        b.box(9, 1, 44, 9, 2, 44, "rf_wall_dark");
        b.box(-9, 1, 44, -9, 2, 44, "rf_wall_dark");
    }

    /** North-west: the market - stalls in a row, barrels and crates behind, trees and benches in front. */
    private static void market(Tycoon.Build b, Random r) {
        for (int[] st : FactoryPlaza.STALLS) {
            int x = st[0], z = st[1];
            b.box(x, 0, z, x + 4, 0, z + 2, "spruce_planks");
            b.box(x, 1, z + 2, x + 4, 1, z + 2, "rf_crate");
            for (int[] p : new int[][]{{x, z}, {x + 4, z}, {x, z + 2}, {x + 4, z + 2}}) b.box(p[0], 1, p[1], p[0], 3, p[1], "rf_beam");
            b.box(x + 1, 1, z, x + 3, 2, z, "spruce_planks");
            for (int ax = x; ax <= x + 4; ax++) for (int az = z; az <= z + 2; az++) b.set(ax, 4, az, "rf_curb");
            for (int ax = x; ax <= x + 4; ax++) b.set(ax, 4, z + 3, "spruce_trapdoor[facing=south,half=top,open=false]");
        }
        for (int x = -39; x <= -16; x++) {
            if (r.nextInt(3) == 0) continue;
            b.set(x, 1, 13, r.nextInt(3) == 0 ? "barrel[facing=up]" : "rf_crate");
            if (r.nextInt(4) == 0) b.set(x, 2, 13, "rf_crate");
        }
        planter(b, -38, 23, -34, 27, r, true);
        planter(b, -24, 23, -20, 27, r, true);
        bench(b, -32, 27, -26, 27, "south");
        planter(b, -38, 28, -36, 31, r, false);
        planter(b, -18, 28, -16, 31, r, false);
    }

    /** South-west: the café - a little brick house with lit windows and an awning, a terrace with tables. */
    private static void cafe(Tycoon.Build b) {
        int x1 = -40, x2 = -31, z1 = 46, z2 = 56;
        for (int x = x1; x <= x2; x++) for (int z = z1; z <= z2; z++) {
            b.set(x, 0, z, "rf_carpet");
            boolean edge = x == x1 || x == x2 || z == z1 || z == z2;
            if (!edge) continue;
            boolean corner = (x == x1 || x == x2) && (z == z1 || z == z2);
            for (int dy = 1; dy <= 5; dy++) {
                String m = corner ? "rf_beam" : dy == 5 ? "rf_wall_dark" : "rf_brick";
                if (x == x2 && !corner && dy >= 1 && dy <= 3) m = z == 51 || z == 52 ? (dy <= 2 ? "air" : "rf_brick") : dy == 2 || dy == 3 ? "rf_window_lit" : "rf_brick";
                b.set(x, dy, z, m);
            }
        }
        b.box(x1, 6, z1, x2, 6, z2, "rf_roof");
        b.set(-35, 7, 50, "rf_vent");
        b.set(-37, 7, 53, "rf_vent");
        b.box(x2 + 1, 4, z1 + 1, x2 + 1, 4, z2 - 1, "rf_curb");
        b.box(x2, 5, z1 + 2, x2, 5, z2 - 2, "rf_neon_red");
        b.set(-36, 3, 51, "light[level=15]");
        b.box(-39, 1, 48, -39, 1, 54, "rf_control");
        // the terrace
        int t1x = -29, t2x = -15, t1z = 42, t2z = 55;
        for (int x = t1x; x <= t2x; x++) for (int z = t1z; z <= t2z; z++) b.set(x, 0, z, "spruce_planks");
        for (int x = t1x; x <= t2x; x++) for (int z : new int[]{t1z, t2z}) b.set(x, 1, z, "dark_oak_fence[east=true,west=true]");
        for (int z = t1z; z <= t2z; z++) b.set(t2x, 1, z, z >= 47 && z <= 50 ? "air" : "dark_oak_fence[north=true,south=true]");
        for (int[] c : new int[][]{{t1x, t1z}, {t2x, t1z}, {t1x, t2z}, {t2x, t2z}}) {
            b.set(c[0], 1, c[1], "dark_oak_fence");
            b.set(c[0], 2, c[1], "lantern[hanging=false]");
        }
        for (int x : new int[]{-26, -21}) for (int z : new int[]{45, 52}) {
            b.set(x, 1, z, "dark_oak_fence");
            b.set(x, 2, z, "dark_oak_pressure_plate");
            b.set(x - 1, 1, z, "spruce_stairs[facing=west,half=bottom,shape=straight]");
            b.set(x + 1, 1, z, "spruce_stairs[facing=east,half=bottom,shape=straight]");
        }
    }

    /** South-east: a little park with a pond, trees, flowers and benches. */
    private static void park(Tycoon.Build b, Random r) {
        int x1 = 14, x2 = 38, z1 = 41, z2 = 54, px = 26, pz = 47;
        String[] flowers = {"poppy", "dandelion", "cornflower", "allium", "azure_bluet", "oxeye_daisy", "lily_of_the_valley"};
        for (int x = x1; x <= x2; x++) for (int z = z1; z <= z2; z++) {
            boolean edge = x == x1 || x == x2 || z == z1 || z == z2;
            double rr = Math.hypot(x - px, z - pz);
            if (edge) {
                b.set(x, 0, z, "rf_curb");
                continue;
            }
            if (rr <= 3.2) {
                b.set(x, 0, z, "water");
                b.set(x, -1, z, "rf_dark_tile");
                if (r.nextInt(6) == 0) b.set(x, 1, z, "lily_pad");
            } else if (rr <= 4.2) b.set(x, 0, z, "mossy_cobblestone");
            else {
                b.set(x, 0, z, "grass_block");
                int k = r.nextInt(7);
                if (k == 0) b.set(x, 1, z, flowers[r.nextInt(flowers.length)]);
                else if (k == 1) b.set(x, 1, z, "short_grass");
            }
        }
        tree(b, 18, 44, false, 5);
        tree(b, 34, 44, true, 6);
        tree(b, 18, 51, true, 5);
        tree(b, 34, 51, false, 5);
        bench(b, 24, 52, 28, 52, "south");
        bench(b, 24, 42, 28, 42, "north");
        // a path across the park to the pond
        for (int x = x1; x <= px - 5; x++) b.set(x, 0, pz, "gravel");
        for (int x = px + 5; x <= x2; x++) b.set(x, 0, pz, "gravel");
    }

    /** In front of the bank: planters by the door, lamps, two trees. */
    private static void bankFront(Tycoon.Build b) {
        Random r = new Random(5);
        planter(b, 19, 24, 22, 26, r, false);
        planter(b, 29, 24, 32, 26, r, false);
        lamp(b, 16, 25);
        lamp(b, 36, 25);
        planter(b, 15, 28, 19, 32, r, true);
        planter(b, 33, 28, 37, 32, r, true);
        for (int z = 23; z <= 33; z++) for (int x = 25; x <= 26; x++) b.set(x, 0, z, "rf_carpet");
    }

    /** The three leaderboards get dark screens with a neon frame to stand on (their text floats in front). */
    private static void screens(Tycoon.Build b) {
        for (int s : new int[]{-22, 0, 22}) {
            b.box(s - 3, 1, 58, s + 3, 1, 58, "rf_concrete");
            b.box(s - 3, 2, 58, s + 3, 7, 58, "rf_wall_dark");
            b.box(s - 4, 1, 58, s - 4, 8, 58, "rf_beam");
            b.box(s + 4, 1, 58, s + 4, 8, 58, "rf_beam");
            b.box(s - 3, 8, 58, s + 3, 8, 58, "rf_neon_cyan");
        }
    }

    // ---------------------------------------------------------------- the town

    /** Town houses along the boulevard both sides of the plaza: a shop below, flats above, roofs with stuff. */
    private static void houses(Tycoon.Build b, Random r) {
        for (int x = -226; x <= 226; x++) for (int z = 12; z <= 13; z++) if (x < -40 || x > 39) b.set(x, 0, z, "rf_sidewalk");
        for (int side : new int[]{-1, 1}) {
            int x = 46;
            while (x < 220) {
                int w = 11 + r.nextInt(7);
                if (x + w > 224) break;
                int a = side > 0 ? x : -x - w, c = a + w - 1;
                house(b, a, c, 14, 14 + 10 + r.nextInt(4), 2 + r.nextInt(3), r);
                lamp(b, side > 0 ? x - 2 : -x + 1, 13);
                x += w + 3;
            }
        }
    }

    private static void house(Tycoon.Build b, int x1, int x2, int z1, int z2, int floors, Random r) {
        String[] walls = {"rf_brick", "rf_concrete", "rf_wall_white", "rf_wall_blue", "rf_wall_green", "rf_wall_dark", "bricks", "smooth_sandstone"};
        String[] neons = {"rf_neon_red", "rf_neon_cyan", "rf_neon_c3", "rf_neon_c4", "rf_neon_c5", "rf_neon_c7"};
        String wall = walls[r.nextInt(walls.length)], neon = neons[r.nextInt(neons.length)];
        int h = floors * 4 + 1;
        int door = (x1 + x2) / 2;
        for (int x = x1; x <= x2; x++) for (int z = z1; z <= z2; z++) {
            b.set(x, 0, z, "rf_foundation");
            boolean edge = x == x1 || x == x2 || z == z1 || z == z2;
            if (!edge) continue;
            boolean corner = (x == x1 || x == x2) && (z == z1 || z == z2);
            for (int dy = 1; dy <= h; dy++) {
                String m;
                if (corner) m = "rf_beam";
                else if (dy == h || dy % 4 == 1 && dy > 1) m = "rf_wall_dark";
                else if (z == z1 && dy <= 3) {
                    // the shop front: a door, big windows
                    if (x == door || x == door + 1) m = dy <= 2 ? "rf_glass_door" : "rf_wall_dark";
                    else m = dy <= 2 ? "rf_window_lit" : wall;
                } else if (dy > 4 && (dy % 4 == 2 || dy % 4 == 3) && (x + z) % 3 != 0 && !(x == x1 || x == x2) || dy > 4 && (dy % 4 == 2 || dy % 4 == 3) && (x == x1 || x == x2) && z % 3 == 0)
                    m = r.nextInt(3) == 0 ? "rf_window" : "rf_window_lit";
                else m = wall;
                b.set(x, dy, z, m);
            }
        }
        // floors inside with light, so the windows really glow at night
        for (int f = 0; f < floors; f++) b.set((x1 + x2) / 2, f * 4 + 3, (z1 + z2) / 2, "light[level=12]");
        b.box(x1, h + 1, z1, x2, h + 1, z2, "rf_roof");
        // the shop's awning and sign
        b.box(x1 + 1, 4, z1 - 1, x2 - 1, 4, z1 - 1, "rf_curb");
        b.box(x1 + 2, 5, z1, x2 - 2, 5, z1, neon);
        // on the roof: vents, a water tank, an antenna
        b.set(x1 + 2, h + 2, z1 + 3, "rf_vent");
        b.set(x1 + 3, h + 2, z1 + 3, "rf_vent");
        if (r.nextBoolean()) {
            b.box(x2 - 4, h + 2, z2 - 4, x2 - 2, h + 4, z2 - 2, "rf_tank");
        } else {
            b.box(x2 - 2, h + 2, z2 - 2, x2 - 2, h + 6, z2 - 2, "rf_beam");
            b.set(x2 - 2, h + 7, z2 - 2, "rf_neon_red");
        }
    }

    /** Behind the houses: a lawn with groups of trees, flower beds and paths to the back. */
    private static void backPark(Tycoon.Build b, Random r) {
        for (int side : new int[]{-1, 1}) {
            for (int x = 50; x <= 220; x += 13) {
                int tx = side * (x + r.nextInt(4)), tz = 36 + r.nextInt(6);
                tree(b, tx, tz, r.nextInt(3) == 0, 5 + r.nextInt(2));
                if (r.nextBoolean()) tree(b, tx + 5 * side, tz + 14 + r.nextInt(5), r.nextInt(3) == 0, 5);
                if (r.nextInt(3) == 0) planter(b, tx - 2, tz + 8, tx + 2, tz + 10, r, false);
            }
            for (int x = 44; x <= 226; x++) b.set(side * x, 0, 31, "gravel");
        }
    }
}
