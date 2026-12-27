package eu.theredline.core;

import static eu.theredline.core.HubArt.slab;
import static eu.theredline.core.HubArt.slabTop;
import static eu.theredline.core.HubArt.stairs;
import static eu.theredline.core.HubArt.under;

import java.util.LinkedHashSet;
import java.util.Set;

/**
 * Redline Plaza, the lobby: a floating island drawn from code (local coordinates, x east, z south, the axis of the
 * plaza is x = 0). A player arrives on the dais at z = 14 looking north, and a glowing red line in the paving leads
 * from there to everything:
 *
 * <pre>
 *            the Redline Gate (REDLINE GAMING)            z -38
 *   five stages with the Redline Originals, each with its own scenery
 *  arcade of      the medallion (R)      arcade of
 *  minigames      the spawn dais         worlds and building, the way to the lake
 *  (five bays on each side, somebody in every one)
 *            the Mystery Crate rotunda                    z  42
 *  shops          (west and east)         community
 *            the Hall of Fame                             z  62
 * </pre>
 */
final class HubPlaza {
    /** The paving's top block; players walk at F + 1. */
    static final int F = 100;
    static final int SPAWN_Z = 14, MED_Z = -2, CRATE_Z = 42, HALL_Z = 60;
    /** The five stages of the Redline Originals: x and z of their middle. */
    static final int[][] STAGE = {{0, -22}, {-10, -21}, {10, -21}, {-20, -18}, {20, -18}};
    /** The middles of the five bays of an arcade (z) and of the podiums in them (x, mirrored); nobody stands in the last eastern one. */
    static final int[] BAY = {-2, 4, 10, 16, 22};
    static final int BAY_X = 28;
    /** An arcade from its first pillar to its last one, and its middle: the gable with its name. */
    static final int[] ARCADE = {-5, 25};
    static final int ARCADE_Z = 10;
    /** Stalls of the south court (z); they stand at x = ±STALL_X. */
    static final int[] STALL = {33, 39, 45, 51};
    static final int STALL_X = 17;
    static final int LAKE_X = 48, LAKE_Z = 42;
    static final int GATE_Z = -38;
    /** The two boards in front of the dais (x mirrored). */
    static final int BOARD_X = 11, BOARD_Z = 1;
    /** The middle of the two signboards over the stalls (x mirrored, the row their name is on), the logo over the hall's door (its top row). */
    static final int SIGN_X = 21, SIGN_Y = 109, SIGN_Z = 42, LOGO_TOP = F + 19;

    /** The middle of the crest on the gable over the big letters. */
    static final int CREST_Y = 147;
    /** Middle of the podium in the hall and the height players stand at in it. */
    static final int POD_Z = 72, HALL_FLOOR = F + 2;
    /** Where the fisherman and the players who fish stand. */
    static final double[] FISHER = {40.5, F + 1, 36.5}, PIER = {47.5, F + 1, 38.5};

    private static final String LINE = HubStyle.LINE, TRIM = HubStyle.TRIM, PLINTH = HubStyle.PLINTH, LIGHT = HubStyle.LIGHT;
    private static final long SEED = 2612;

    final HubArt a;
    final PkCanvas c;

    private HubPlaza() {
        c = new PkCanvas(-112, 50, -92, 112, 182, 112, SEED);
        a = new HubArt(c);
    }

    static PkCanvas draw() {
        HubPlaza p = new HubPlaza();
        HubGate g = new HubGate(p.a);
        HubCourt h = new HubCourt(p.a);
        HubNature n = new HubNature(p.a);
        n.island();
        p.paving();
        p.dais();
        g.terrace();
        g.stages();
        g.gate();
        p.arcades();
        h.court();
        h.hall();
        n.lake();
        n.gardens();
        n.sky();
        p.a.finish();
        return p.c;
    }

    // ---------------------------------------------------------------- the paving

    /** Where the paving lies. */
    static boolean paved(int x, int z) {
        int ax = Math.abs(x);
        if (z >= -36 && z <= 27 && ax <= 27) return true;
        if (z > 27 && z <= HALL_Z + 1 && ax <= 21) return !(z > HALL_Z - 5 && ax > 14);
        // the way through the last eastern bay to the lake
        return x > 27 && x < 37 && z >= 20 && z <= 24;
    }

    /** Radius of the medallion's outer edge: the boards beside it just clear it. */
    private static final double MED_R = 8.4;
    /** The server's R, stretched away from the dais so it looks right from there. */
    private static final String[] MARK = {"######.", "#######", "##...##", "##...##", "##...##", "######.", "##.##..", "##..##.", "##...##"};

    private void paving() {
        for (int x = -28; x <= 37; x++) for (int z = -36; z <= HALL_Z + 1; z++) {
            if (!paved(x, z)) continue;
            boolean rim = !paved(x + 1, z) || !paved(x - 1, z) || !paved(x, z + 1) || !paved(x, z - 1);
            c.set(x, F - 1, z, HubStyle.UNDER);
            c.set(x, F, z, rim ? HubStyle.KERB : slabs(x, z));
        }
        // the red line: from the dais to the medallion, on to the stages, along both arcades, and back to the crate
        line(0, MED_Z + 7, 0, SPAWN_Z - 5);
        line(0, MED_Z - 7, 0, -13);
        for (int s : new int[]{-1, 1}) {
            line(7 * s, MED_Z, 22 * s, MED_Z);
            line(22 * s, MED_Z, 22 * s, 22);
            for (int z : BAY) line(22 * s, z, 25 * s, z);
            for (int z : STALL) line(8 * s, z, 14 * s, z);
            line(8 * s, STALL[0], 8 * s, STALL[3]);
            line(0, 33, 8 * s, 33);
            line(8 * s, 51, 0, 51);
        }
        line(0, SPAWN_Z + 6, 0, 33);
        line(0, 51, 0, HALL_Z);
        line(26, 22, 35, 22);
        lay();
        medallion();
    }

    /** The field of the square: calm sandstone in great panels of nine, a pale joint round each, an ivory diamond with a red heart where four meet. */
    static String slabs(int x, int z) {
        int gx = Math.floorMod(x + 5, 10), gz = Math.floorMod(z + 1, 10), dx = Math.min(gx, 10 - gx), dz = Math.min(gz, 10 - gz);
        if (dx + dz == 0) return HubStyle.COURSE;
        if (dx + dz == 1) return TRIM;
        if (dx == 0 || dz == 0) return "mushroom_stem";
        return dx == 1 || dz == 1 ? "cut_sandstone" : "smooth_sandstone";
    }

    private final Set<Long> red = new LinkedHashSet<>();

    private static long cell(int x, int z) {
        return (x + 500L) << 20 | (z + 500L);
    }

    /** One stretch of the red line; {@link #lay} puts it down with its ivory edge once all of them are known. */
    private void line(int x1, int z1, int x2, int z2) {
        int dx = Integer.signum(x2 - x1), dz = Integer.signum(z2 - z1);
        for (int x = x1, z = z1; ; x += dx, z += dz) {
            red.add(cell(x, z));
            if (x == x2 && z == z2) break;
        }
    }

    private void lay() {
        for (long k : red) {
            int x = (int) (k >> 20) - 500, z = (int) (k & 0xFFFFF) - 500;
            for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) if (!red.contains(cell(x + dx, z + dz)) && paved(x + dx, z + dz)) c.set(x + dx, F, z + dz, HubStyle.LINE_EDGE);
        }
        for (long k : red) {
            int x = (int) (k >> 20) - 500, z = (int) (k & 0xFFFFF) - 500;
            int ew = (red.contains(cell(x - 1, z)) ? 1 : 0) + (red.contains(cell(x + 1, z)) ? 1 : 0), ns = (red.contains(cell(x, z - 1)) ? 1 : 0) + (red.contains(cell(x, z + 1)) ? 1 : 0);
            // a light let in where lines meet
            c.set(x, F, z, ew > 0 && ns > 0 ? HubStyle.LINE_NODE : LINE);
        }
    }

    /** The round inlay ahead of the dais. */
    private void medallion() {
        a.disc(0, F, MED_Z, MED_R, (x, z, d) -> d > 7.5 ? (x == 0 || z == 0) ? LINE : TRIM : d > 6.6 ? LINE : d > 5.7 ? HubStyle.DOME : TRIM);
        for (int i = 0; i < MARK.length; i++) for (int k = 0; k < 7; k++) if (MARK[i].charAt(k) == '#') c.set(k - 3, F, MED_Z + i - 4, HubStyle.MARK);
    }

    /** Where players arrive: round ivory steps, a red ring and four lights. */
    private void dais() {
        int z = SPAWN_Z;
        a.disc(0, F + 1, z, 6.3, (x, q, d) -> d > 5.4 ? slab(TRIM) : d > 4.5 ? TRIM : d > 3.5 ? x == 0 || q == 0 ? HubStyle.LINE_NODE : LINE : d > 1.5 ? TRIM : HubStyle.CAP);
        c.set(0, F + 1, z, HubStyle.FINIAL);
        for (int sx : new int[]{-1, 1}) for (int sz : new int[]{-1, 1}) {
            int x = 5 * sx, q = z + 5 * sz;
            c.set(x, F + 1, q, HubStyle.TRIM_BRICK);
            c.set(x, F + 2, q, HubStyle.LAMP);
        }
        // two boards ahead of it: the server's news on the left, the guide on the right; low, so they never stand in front of the stages
        for (int k = -3; k <= 3; k++) {
            boolean post = Math.abs(k) == 3;
            a.m(BOARD_X + k, F + 1, BOARD_Z, post ? PLINTH : HubStyle.PANEL);
            a.m(BOARD_X + k, F + 2, BOARD_Z, post ? HubStyle.COURSE_CARVED : HubStyle.PANEL);
            a.m(BOARD_X + k, F + 3, BOARD_Z, slab(post ? HubStyle.DOME_CUT : TRIM));
        }
        for (int k = -1; k <= 1; k++) for (int q = 1; q <= 2; q++) c.set(BOARD_X + k, F + 1, BOARD_Z + q, k == 0 && q == 1 ? HubStyle.FINIAL : q == 1 ? TRIM : slab(TRIM));
    }

    // ---------------------------------------------------------------- the arcades

    /** The arcade's storeys: the floor, the springing of the arches, the band with the banners between its two frames, the eaves. */
    private static final int FLOOR = F + 1, SPRING = 106, BAND = 109, EAVES = 113;
    /** The timber under the ceilings. */
    private static final String BEAM = "stripped_spruce_log[axis=x]";
    /** Railings of the galleries, the same as on the gate. */
    private static final String RAILS = "pale_oak_fence";
    /** Rows of tiles from the eaves to the ridge (x = 24 to 29). */
    private static final int ROWS = 6;

    private static boolean pillar(int z) {
        return Math.floorMod(z - ARCADE[0], 6) == 0;
    }

    private void arcades() {
        int z0 = ARCADE[0], z1 = ARCADE[1];
        a.mbox(26, F - 2, z0 - 1, 34, F, z1 + 1, PLINTH);
        for (int z = z0; z <= z1; z++) {
            int k = Math.floorMod(z - z0, 6);
            boolean p = k == 0;
            // the floor and its step, the ceiling with a beam at every column
            a.m(25, FLOOR, z, p ? PLINTH : slab(TRIM));
            for (int x = 26; x <= 33; x++) a.m(x, FLOOR, z, x == 26 ? TRIM : p ? PLINTH : "smooth_sandstone");
            for (int x = 27; x <= 32; x++) {
                a.m(x, 108, z, p ? BEAM : "oak_planks");
                if (p) a.m(x, 107, z, BEAM);
            }
            front(z, k);
            back(z, k);
            roof(z);
        }
        gable(ARCADE_Z);
        for (int d : new int[]{-11, 11}) dormer(ARCADE_Z + d);
        cupola(ARCADE_Z);
        for (int z : new int[]{z0 - 2, z1 + 2}) turret(z);
        podiums();
        west();
        east();
    }

    /** One slice of the front: columns and round arches, the band the banners hang on, the cornice. */
    private void front(int z, int k) {
        boolean p = k == 0, end = z == ARCADE[0] || z == ARCADE[1];
        if (p) {
            a.m(26, FLOOR + 1, z, HubStyle.CAP);
            a.m(25, FLOOR + 1, z, z % 4 == 1 || z % 4 == -3 ? "potted_flowering_azalea_bush" : "potted_red_tulip");
            for (int y = FLOOR + 2; y < SPRING; y++) a.m(26, y, z, HubStyle.PILLAR);
            a.m(26, SPRING, z, HubStyle.CAP);
            a.m(26, 107, z, HubStyle.TRIM_BRICK);
            a.m(25, SPRING, z, under(HubStyle.DOME_CUT, "east"));
            // red cloth down every column
            a.m(25, SPRING - 1, z, "red_wall_banner[facing=west]");
            a.m(25, 107, z, HubStyle.TRIM_BRICK);
            // the inner column by the back wall
            a.m(32, FLOOR + 1, z, HubStyle.TRIM_BRICK);
            for (int y = FLOOR + 2; y <= SPRING; y++) a.m(32, y, z, y == SPRING ? HubStyle.CAP : HubStyle.PILLAR);
        } else {
            String to = k < 3 ? "north" : "south";
            if (k == 1 || k == 5) a.m(26, SPRING, z, under(TRIM, to));
            a.m(26, 107, z, k == 1 || k == 5 ? "cinnabar_bricks" : k == 3 ? HubStyle.CAP : under(TRIM, to));
            if (k == 3) a.m(26, SPRING, z, HubStyle.LAMP_HANGING);
            // blossom hangs from the ledge on both sides of the name
            if (Math.abs(Math.abs(z - ARCADE_Z) - 3) == 1) a.m(25, 107, z, HubStyle.LEAF_BLOOM);
        }
        // the frame of the band: ivory below and above, a carved stone at its joints
        a.m(26, 108, z, HubStyle.TRIM_BRICK);
        a.m(25, 108, z, p ? TRIM : slabTop(TRIM));
        for (int y = BAND; y <= 111; y++) a.m(26, y, z, HubStyle.PANEL);
        int q = Math.abs(z - ARCADE_Z);
        if (q == 4 || q == 14) for (int y = BAND; y <= 111; y++) a.m(25, y, z, y == 110 ? HubStyle.COURSE_CARVED : TRIM);
        a.m(26, 112, z, HubStyle.COURSE);
        a.m(25, 112, z, under(HubStyle.COURSE_CUT, "east"));
        a.m(26, EAVES, z, TRIM);
        a.m(25, EAVES, z, TRIM);
        if ((p || k == 3) && !end) a.m(24, 112, z, under("spruce", "east"));
    }

    /** The cream of all these walls, one storey under where it would bleach. */
    private static String wall(int x, int y, int z) {
        return HubStyle.wall(x, y, z, F, 140);
    }

    /** One slice of the garden side: pilasters, tall lit windows below, small ones in the attic. */
    private void back(int z, int k) {
        boolean p = k == 0;
        for (int y = FLOOR + 1; y <= EAVES; y++) a.m(33, y, z, y == FLOOR + 1 ? PLINTH : y == 107 ? HubStyle.COURSE : y == 108 || y == EAVES ? TRIM : wall(33, y, z));
        a.m(34, FLOOR, z, PLINTH);
        a.m(34, FLOOR + 1, z, p ? PLINTH : slab(PLINTH));
        a.m(34, 108, z, p ? TRIM : slab(TRIM));
        a.m(34, 112, z, p || k == 3 ? under(TRIM, "west") : null);
        a.m(34, EAVES, z, TRIM);
        if (p) {
            for (int y = FLOOR + 2; y <= 111; y++) if (y != 108) a.m(34, y, z, y == 107 ? HubStyle.CAP : HubStyle.TRIM_BRICK);
            return;
        }
        if (k == 1 || k == 5) {
            // something climbs here and there
            if (z == 2 || z == 12) for (int y = FLOOR + 1; y <= 106 + (z == 2 ? 3 : 0); y++) if (y != 108) a.m(34, y, z, y % 3 == 0 ? HubStyle.LEAF_BLOOM : HubStyle.LEAF_HEDGE);
            return;
        }
        for (int s : new int[]{-1, 1}) {
            if (s > 0 && z > 19) continue; // the way to the lake
            for (int y = 103; y <= 105; y++) {
                c.set(33 * s, y, z, HubStyle.GLASS_BACK);
                c.set(34 * s, y, z, k == 3 ? HubStyle.GLASS_PANE : TRIM);
            }
            c.set(34 * s, 106, z, k == 3 ? TRIM : slab(TRIM));
            c.set(35 * s, 102, z, slabTop(TRIM));
            if (k == 3) c.set(35 * s, 103, z, z % 4 == 0 ? "potted_red_tulip" : "potted_white_tulip");
        }
        if (k == 3) for (int y = 109; y <= 110; y++) {
            a.m(33, y, z, HubStyle.GLASS);
            a.m(32, y, z, HubStyle.GLASS_BACK);
            a.m(34, 111, z, under(TRIM, "west"));
        } else {
            a.m(34, 111, z, slab(TRIM));
            for (int y = 109; y <= 110; y++) a.m(34, y, z, "dark_oak_trapdoor[facing=east,half=bottom,open=true]");
        }
    }

    private void roof(int z) {
        for (int i = 0; i < ROWS; i++) {
            int y = EAVES + i;
            a.m(24 + i, y, z, HubStyle.roofStairs(i, ROWS, "east"));
            if (i > 1) a.m(24 + i, y - 1, z, HubStyle.roofFull(i, ROWS));
            a.m(36 - i, y, z, HubStyle.roofStairs(i, ROWS, "west"));
            if (i > 2) a.m(36 - i, y - 1, z, HubStyle.roofFull(i, ROWS));
        }
        a.m(30, 118, z, HubStyle.roofFull(ROWS - 1, ROWS));
        a.m(30, 119, z, slab(HubStyle.RIDGE_CUT));
    }

    /** The gable over the middle of the arcade: cream field, a round window, tiles with an ivory verge. */
    private void gable(int z) {
        for (int k = 0; k <= 6; k++) for (int q = -6 + k; q <= 6 - k; q++) {
            int y = 114 + k;
            boolean edge = Math.abs(q) == 6 - k;
            String to = q < 0 ? "south" : "north";
            for (int x = 26; x <= 29; x++) a.m(x, y, z + q, edge ? HubStyle.roofFull(k, 7) : x == 26 ? wall(x, y, z + q) : HubStyle.roofFull(k, 7));
            if (edge) {
                a.m(25, y, z + q, TRIM);
                for (int x = 24; x <= 29; x++) a.m(x, y + 1, z + q, k == 6 ? slab(HubStyle.RIDGE_CUT) : stairs(HubStyle.roof(k, 7), to));
            } else a.m(25, y, z + q, null);
        }
        for (int q = -5; q <= 5; q++) a.m(25, 114, z + q, slab(TRIM));
        // the window
        for (int y = -2; y <= 2; y++) for (int q = -2; q <= 2; q++) {
            int m = Math.abs(y) + Math.abs(q);
            if (m > 3 || y == 2 && q != 0) continue;
            boolean glass = m <= 1 || Math.abs(y) == 1 && Math.abs(q) == 1;
            a.m(26, 116 + y, z + q, glass ? y == 0 || q == 0 ? HubStyle.MULLION : HubStyle.GLASS : TRIM);
            if (glass) a.m(27, 116 + y, z + q, HubStyle.GLASS_BACK);
        }
        a.m(25, 121, z, HubStyle.FINIAL);
    }

    /** A little window house on the roof: tiled cheeks, an ivory frame, its own small gable. */
    private void dormer(int z) {
        for (int x = 26; x <= 29; x++) {
            for (int q = -1; q <= 1; q++) for (int y = x == 26 ? 116 : 115; y <= 117; y++) {
                boolean win = q == 0 && y > 115;
                a.m(x, y, z + q, x == 26 ? win ? HubStyle.GLASS : TRIM : win && x == 27 ? HubStyle.GLASS_BACK : HubStyle.roofFull(2, ROWS));
            }
            a.m(x, 118, z, x == 26 ? TRIM : HubStyle.roofFull(2, ROWS));
            a.m(x, 119, z, slab("cinnabar_brick"));
            for (int s : new int[]{-1, 1}) {
                a.m(x, 118, z + s, stairs("cinnabar_brick", s < 0 ? "south" : "north"));
                a.m(x, 117, z + 2 * s, stairs("cinnabar_brick", s < 0 ? "south" : "north"));
            }
        }
    }

    /** The lantern on the ridge: lit from inside, a copper cap. */
    private void cupola(int z) {
        for (int x = -1; x <= 1; x++) for (int q = -1; q <= 1; q++) {
            boolean corner = x != 0 && q != 0, mid = x == 0 && q == 0;
            for (int y = 118; y <= 120; y++) a.m(30 + x, y, z + q, y == 120 ? HubStyle.COURSE : HubStyle.TRIM_BRICK);
            for (int y = 121; y <= 123; y++) a.m(30 + x, y, z + q, corner ? HubStyle.PILLAR : mid ? HubStyle.GLOW : HubStyle.GLASS);
            a.m(30 + x, 124, z + q, TRIM);
        }
        for (int x = -2; x <= 2; x++) for (int q = -2; q <= 2; q++) if (Math.max(Math.abs(x), Math.abs(q)) == 2) a.m(30 + x, 124, z + q, Math.abs(x) + Math.abs(q) == 4 ? slabTop(TRIM) : under(TRIM, in(x, q)));
        for (int s : new int[]{-1, 1}) a.spire(30 * s, 125, z, 2.3, 5, HubStyle.DOME_CUT, HubStyle.DOME, HubStyle.FINIAL);
        a.m(30, 132, z, HubStyle.FINIAL_ROD);
    }

    /** The way back to the middle from (x, z), as a facing. */
    private static String in(int x, int z) {
        return Math.abs(x) >= Math.abs(z) ? x > 0 ? "west" : "east" : z > 0 ? "north" : "south";
    }

    /** A turret at an end of the arcade: ivory corners, windows on three levels, an open gallery under a copper spire. */
    private void turret(int cz) {
        int cx = 28;
        for (int x = -2; x <= 2; x++) for (int q = -2; q <= 2; q++) {
            boolean edge = Math.abs(x) == 2 || Math.abs(q) == 2, corner = Math.abs(x) == 2 && Math.abs(q) == 2;
            for (int y = F - 2; y <= 118; y++) {
                if (!edge && y > F + 1 && y < 118) continue;
                boolean mid = edge && !corner && (x == 0 || q == 0), win = mid && lit(y);
                a.m(cx + x, y, cz + q, win ? HubStyle.GLASS : y <= FLOOR ? PLINTH : corner || y == FLOOR + 1 ? HubStyle.TRIM_BRICK : y == 107 || y == EAVES ? HubStyle.COURSE : y == 108 || y == 114 || y == 118 ? TRIM : wall(cx + x, y, cz + q));
            }
        }
        for (int[] d : new int[][]{{0, 1}, {0, -1}, {1, 0}, {-1, 0}}) {
            for (int y = 103; y <= 117; y++) if (lit(y)) a.m(cx + d[0], y, cz + d[1], HubStyle.GLASS_BACK);
            // sills and headers stand out of the wall, courses run round between the corners
            int ox = d[0] * 3, oz = d[1] * 3;
            for (int[] w : new int[][]{{103, 106}, {109, 112}, {115, 118}}) {
                a.m(cx + ox, w[0], cz + oz, slabTop(TRIM));
                if (w[1] != 118) a.m(cx + ox, w[1], cz + oz, under(TRIM, in(ox, oz)));
            }
        }
        // the gallery: brackets, floor, railing, a lit core between four posts
        for (int x = -3; x <= 3; x++) for (int q = -3; q <= 3; q++) {
            int ax = Math.abs(x), aq = Math.abs(q);
            if (ax + aq == 6) continue;
            boolean ring = Math.max(ax, aq) == 3;
            if (ring) a.m(cx + x, 118, cz + q, under(TRIM, in(x, q)));
            a.m(cx + x, 119, cz + q, ring ? slab(TRIM) : TRIM);
            if (ring) a.m(cx + x, 119, cz + q, TRIM);
            if (ring) a.m(cx + x, 120, cz + q, RAILS);
            for (int y = 120; y <= 122; y++) if (ax <= 1 && aq <= 1) a.m(cx + x, y, cz + q, ax + aq == 2 ? HubStyle.TRIM_BRICK : ax + aq == 0 ? HubStyle.GLOW : HubStyle.GLASS);
            else if (ax == 2 && aq == 2) a.m(cx + x, y, cz + q, HubStyle.PILLAR);
            a.m(cx + x, 123, cz + q, ring ? under(TRIM, in(x, q)) : TRIM);
        }
        for (int s : new int[]{-1, 1}) a.spire(cx * s, 124, cz, 3.2, 9, HubStyle.DOME_CUT, HubStyle.DOME, HubStyle.FINIAL);
        a.m(cx, 135, cz, HubStyle.FINIAL_ROD);
    }

    /** The rows of a turret's windows. */
    private static boolean lit(int y) {
        return y == 104 || y == 105 || y == 110 || y == 111 || y == 116 || y == 117;
    }

    private void podiums() {
        String[] west = {"red_concrete", "orange_concrete", "light_gray_concrete", "yellow_concrete", "lime_concrete"};
        String[] east = {"green_concrete", "light_blue_concrete", "orange_terracotta", "cyan_concrete", null};
        for (int i = 0; i < BAY.length; i++) for (int s : new int[]{-1, 1}) {
            int z = BAY[i];
            String col = s < 0 ? west[i] : east[i];
            // what hangs over every bay
            c.set(29 * s, 108, z, HubStyle.LAMP_FLUSH);
            for (int dz : new int[]{-2, 2}) c.set(28 * s, 107, z + dz, HubStyle.LAMP_HANGING);
            if (col == null) continue;
            for (int dx = -1; dx <= 1; dx++) for (int dz = -2; dz <= 2; dz++) {
                boolean cross = dx == 0 || dz == 0;
                c.set(BAY_X * s + dx, F + 2, z + dz, Math.abs(dz) == 2 ? slab(TRIM) : dx == 0 && dz == 0 ? HubStyle.FINIAL : cross ? col : TRIM);
            }
            for (int dz = -1; dz <= 1; dz++) c.set((BAY_X - 2) * s, F + 2, z + dz, slab(dz == 0 ? "red_concrete" : TRIM));
            for (int dz = -2; dz <= 2; dz += 2) for (int y : new int[]{104, 106}) if (c.empty(30 * s, y, z + dz)) c.set(30 * s, y, z + dz, LIGHT);
            c.set(28 * s, 106, z, LIGHT);
            for (int dz : new int[]{-2, 2}) c.set(27 * s, 104, z + dz, LIGHT);
        }
    }

    private interface Scene {
        /** What stands at w (-2..2 along the wall), y (0..4 up), d (0 front, 1 at the wall); null for nothing. */
        String at(int w, int y, int d);
    }

    /** The back of a bay: two deep, five wide, five high. */
    private void scene(int side, int bay, Scene sc) {
        for (int w = -2; w <= 2; w++) for (int y = 0; y < 5; y++) for (int d = 0; d < 2; d++) {
            String b = sc.at(w, y, d);
            if (b != null) c.set((31 + d) * side, F + 2 + y, BAY[bay] + w, side < 0 ? HubArt.flip(b) : b);
        }
        for (int w = -2; w <= 2; w++) c.set(32 * side, 107, BAY[bay] + w, "stripped_spruce_log[axis=z]");
    }

    private static final String SKY = "light_blue_wool", CLOUD = "white_wool";

    /** The sky behind a scene with one cloud in it, its left end at w0. */
    private static String sky(int w, int y, int w0) {
        return y == 3 && w >= w0 && w <= w0 + 2 || y == 4 && w >= w0 + 1 && w <= w0 + 2 ? CLOUD : SKY;
    }

    /** The minigames. */
    private void west() {
        // BedWars: two beds on an island of end stone, a tower of each colour behind them
        scene(-1, 0, (w, y, d) -> d == 1 ? y == 0 ? "end_stone" : w == -2 && y < 4 || w == -1 && y == 1 ? "red_wool" : w == 2 && y < 4 || w == 1 && y == 1 ? "blue_wool" : SKY
                : y == 0 ? "end_stone_bricks" : y != 1 || w == 0 ? null : (w < 0 ? "red_bed[facing=south,part=" : "blue_bed[facing=north,part=") + (Math.abs(w) == 2 ? "foot]" : "head]"));
        // Duels: the armoury
        scene(-1, 1, (w, y, d) -> d == 1 ? y == 0 ? HubStyle.PANEL : Math.abs(w) == 1 && y == 2 ? "target" : y == 4 ? HubStyle.PANEL : "cinnabar_bricks"
                : y == 0 ? w == -2 ? "anvil[facing=east]" : w == 2 ? "smithing_table" : w == 0 ? "grindstone[face=floor,facing=east]" : null : y == 3 && w == 0 ? "white_wall_banner[facing=west]" : null);
        // Pillars: bedrock columns of all heights in the sky
        int[] tall = {4, 0, 2, 0, 3};
        scene(-1, 2, (w, y, d) -> d == 1 ? y == 0 ? CLOUD : sky(w, y, -1) : y < tall[w + 2] ? "bedrock" : null);
        // Party Games: a striped tent, balloons and a cake
        String[] ball = {"red_wool", null, null, null, "light_blue_wool"};
        scene(-1, 3, (w, y, d) -> d == 1 ? (w & 1) == 0 ? "yellow_wool" : "white_wool"
                : w == 0 ? y == 0 ? "pink_wool" : y == 1 ? "cake" : null : ball[w + 2] == null ? null : y >= 3 ? ball[w + 2] : y > 0 ? "iron_chain[axis=y]" : null);
        // Parkour: steps in the air up to the gold
        scene(-1, 4, (w, y, d) -> d == 1 ? y == 0 ? "slime_block" : "lime_concrete"
                : w == 2 && y == 4 ? HubStyle.FINIAL : w == -2 && y == 0 || w == 0 && y == 2 ? slab(TRIM) : w == -1 && y == 1 || w == 1 && y == 3 ? slabTop(TRIM) : null);
    }

    /** Worlds and building; the last bay is the way to the lake. */
    private void east() {
        // Survival: a cut through the ground, with ore
        scene(1, 0, (w, y, d) -> d == 1 ? y == 4 ? "grass_block" : y == 3 ? "dirt" : w == -1 && y == 1 ? "diamond_ore" : w == 1 && y == 2 ? "iron_ore" : w == 2 && y == 1 ? "gold_ore" : w == -2 && y == 2 ? "coal_ore" : "stone"
                : y == 0 ? w == -2 ? "crafting_table" : w == 2 ? "furnace[facing=west,lit=true]" : w == 1 ? "chest[facing=west]" : null : null);
        // Skyblock: the island in the sky
        scene(1, 1, (w, y, d) -> d == 1 ? y == 0 ? CLOUD : sky(w, y, -2)
                : y == 1 && Math.abs(w) <= 1 ? "grass_block" : y == 0 && w == 0 ? "dirt" : y == 2 && w == 1 || y == 3 && w == 1 ? "oak_log[axis=y]" : y == 4 && w >= 0 || y == 3 && (w == 0 || w == 2) ? HubStyle.LEAF_TREE : null);
        // Build Battle: a house half finished, the scaffolding still up
        scene(1, 2, (w, y, d) -> d == 1 ? y == 0 ? "stone_bricks" : y < 4 - (w + 2) / 2 ? w == -1 && y > 0 && y < 3 ? HubStyle.GLASS : "bricks" : SKY
                : w == 2 && y < 4 ? "scaffolding[distance=0]" : y == 0 && w == -2 ? "crafting_table" : y == 0 && w == 1 ? "bricks" : null);
        // Speed Builders: the pattern and, on the right, its copy that lacks the last blocks
        String[][] pat = {{"red_concrete", "yellow_concrete"}, {"yellow_concrete", "cyan_concrete"}, {"cyan_concrete", "red_concrete"}};
        scene(1, 3, (w, y, d) -> d == 1 ? w == 0 || y == 0 || y == 4 ? TRIM : w > 0 && y == 3 ? "light_gray_concrete" : pat[y - 1][Math.floorMod(w, 3) - 1] : null);
        // the way out to the lake: its name hangs on the board over the arch
        int z0 = BAY[4] - 2, z1 = BAY[4] + 2;
        for (int z = z0; z <= z1; z++) {
            for (int y = F + 2; y <= SPRING; y++) for (int x = 27; x <= 34; x++) if (y < SPRING || Math.abs(z - BAY[4]) < 2 || x < 33) c.clear(x, y, z);
            for (int x = 33; x <= 34; x++) if (Math.abs(z - BAY[4]) == 2) c.set(x, SPRING, z, under(TRIM, z < BAY[4] ? "north" : "south"));
            c.set(26, 107, z, HubStyle.PANEL);
            c.set(34, 107, z, TRIM);
            c.set(34, FLOOR, z, stairs(PLINTH, "west"));
            c.set(33, FLOOR, z, PLINTH);
            for (int x = 26; x <= 32; x++) c.set(x, FLOOR, z, z == BAY[4] ? LINE : Math.abs(z - BAY[4]) == 1 ? HubStyle.LINE_EDGE : "smooth_sandstone");
        }
    }
}
