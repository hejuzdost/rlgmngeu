package eu.theredline.core;

import static eu.theredline.core.HubArt.slab;
import static eu.theredline.core.HubArt.slabTop;
import static eu.theredline.core.HubArt.stairs;
import static eu.theredline.core.HubArt.under;
import static eu.theredline.core.HubPlaza.*;
import static eu.theredline.core.HubStyle.*;

/** The south of the plaza: the court with the Mystery Crate and the stalls, and the Hall of Fame. */
final class HubCourt {
    private static final String LAMP_COPPER = "waxed_copper_lantern[hanging=true]", VELVET = "cinnabar_bricks";

    private final HubArt a;
    private final PkCanvas c;

    HubCourt(HubArt a) {
        this.a = a;
        this.c = a.c;
    }

    /** The side a round thing's cell leans to: stairs facing the middle. */
    private static String in(int x, int z) {
        return Math.abs(x) >= Math.abs(z) ? x > 0 ? "west" : "east" : z > 0 ? "north" : "south";
    }

    // ---------------------------------------------------------------- the south court

    void court() {
        rotunda();
        for (int i = 0; i < 4; i++) for (int s : new int[]{-1, 1}) {
            int kind = i + (s < 0 ? 0 : 4);
            stall(s, STALL[i], AWNING[kind], i == 0 || i == 3);
            goods(s, STALL[i], kind);
        }
        for (int s : new int[]{-1, 1}) signboard(s);
        for (int s : new int[]{-1, 1}) {
            lamp(5 * s, 30);
            lamp(12 * s, 30);
            lamp(12 * s, 55);
            lamp(5 * s, 55);
            planter(16 * s, 4);
            planter(16 * s, 13);
        }
    }

    /** The name of a row of stalls: a dark panel in an ivory frame on two posts behind the low stalls, a small gable over it. */
    private void signboard(int s) {
        int x = SIGN_X * s, y = SIGN_Y, z = SIGN_Z;
        for (int k : new int[]{-3, 3}) for (int q = F + 1; q < y - 2; q++) c.set(x, q, z + k, q == F + 1 ? PLINTH : BEAM_Y);
        for (int k = -5; k <= 5; k++) {
            boolean end = Math.abs(k) == 5;
            c.set(x, y - 2, z + k, end ? CAP : TRIM);
            for (int q = y - 1; q <= y + 1; q++) c.set(x, q, z + k, end ? q == y ? COURSE_CARVED : TRIM_BRICK : PANEL);
            c.set(x, y + 2, z + k, end ? CAP : TRIM);
            c.set(x - s, y + 2, z + k, slabTop(TRIM_CUT));
            c.set(x + s, y + 2, z + k, slabTop(TRIM_CUT));
            // a low tiled gable on top
            int h = Math.max(0, 3 - (Math.abs(k) + 1) / 2);
            for (int q = 0; q < h; q++) c.set(x, y + 3 + q, z + k, q == h - 1 && Math.abs(k) % 2 == 0 && k != 0 ? slab("polished_cinnabar") : COURSE);
            if (end) c.set(x, y + 3, z + k, slab(DOME_CUT));
        }
        // its back is seen from the gardens: cream panels between pilasters, a red belt with carved stones across them
        for (int k = -5; k <= 5; k++) {
            c.set(x + s, y - 2, z + k, under(TRIM_CUT, s > 0 ? "west" : "east"));
            for (int q = y - 1; q <= y + 1; q++) {
                int d = Math.abs(k);
                c.set(x + s, q, z + k, d == 5 || d == 2 ? TRIM_BRICK : q == y ? d == 0 ? COURSE_CARVED : COURSE : HubStyle.wall(x + s, q, z + k, F, F + 40));
            }
        }
        c.set(x, y + 6, z, FINIAL);
    }

    /** A lamp post: a stone foot, a slim shaft, two lanterns under a copper cap. */
    private void lamp(int x, int z) {
        int y = F + 1;
        c.set(x, y, z, TRIM_BRICK);
        for (int k = 1; k <= 3; k++) c.set(x, y + k, z, LAMP_SHAFT);
        c.set(x, y + 4, z, LAMP_HEAD);
        for (int s : new int[]{-1, 1}) {
            c.set(x + s, y + 4, z, slab(BEAM_CUT));
            c.set(x + s, y + 3, z, LAMP_HANGING);
        }
        c.set(x, y + 5, z, LAMP_CAP);
    }

    /** A round bed with an ivory seat round it: low, so the arcades stay in view. */
    private void planter(int cx, int cz) {
        a.disc(cx, F + 1, cz, 2.5, (x, z, d) -> d > 1.5 ? stairs(BED_CUT, in(x, z)) : SOIL);
        for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++)
            c.set(cx + x, F + 2, cz + z, x == 0 && z == 0 ? "flowering_azalea" : (x + z & 1) == 0 ? "oxeye_daisy" : (x == 0 ? "red_tulip" : "white_tulip"));
    }

    // ---------------------------------------------------------------- the Mystery Crate

    /** A copper dome from row y up, r wide and h high, open inside: tiles where the next row stands on them, stairs at every edge, four straight ribs. */
    private void dome(int cx, int y, int cz, double r, int h, boolean ribs) {
        for (int k = 0; k < h; k++) {
            double t = k / (double) h, rad = r * Math.sqrt(1 - t * t), up = r * Math.sqrt(Math.max(0, 1 - Math.pow((k + 1) / (double) h, 2)));
            boolean foot = k == 0;
            a.disc(cx, y + k, cz, rad, (x, z, d) -> {
                if (d <= up - 1.25) return null;
                if (d > up && d > rad - 1.1) return stairs(DOME_CUT, in(x, z));
                return foot ? DOME_OLD : ribs && (x == 0 || z == 0) ? DOME_RIB : DOME;
            });
        }
    }

    /** A little glazed lantern with a copper hat, three wide. */
    private void topLantern(int cx, int y, int cz) {
        for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++) {
            boolean corner = x != 0 && z != 0, mid = x == 0 && z == 0;
            c.set(cx + x, y, cz + z, TRIM);
            for (int k = 1; k <= 2; k++) c.set(cx + x, y + k, cz + z, mid ? GLOW : corner ? PILLAR : GLASS);
            c.set(cx + x, y + 3, cz + z, mid ? DOME : corner ? slab(DOME_CUT) : stairs(DOME_CUT, in(x, z)));
        }
        c.set(cx, y + 4, cz, DOME);
        c.set(cx, y + 5, cz, FINIAL);
        c.set(cx, y + 6, cz, FINIAL_ROD);
    }

    /** The Mystery Crate in an open temple: eight slim columns with arches, a glazed drum and a copper dome. */
    private void rotunda() {
        int cz = CRATE_Z;
        // the floor: a compass rose, the red ring, a band of stone and sand
        a.disc(0, F, cz, 8.4, (x, z, d) -> d > 7.6 ? KERB : d > 6.9 ? TRIM : d > 5.4 ? "smooth_sandstone" : d > 4.4 ? LINE
                : x == 0 || z == 0 ? COURSE : Math.abs(x) == Math.abs(z) ? d < 3.2 ? DOME : TRIM : TRIM);
        a.disc(0, F + 1, cz, 1.5, (x, z, d) -> d < 0.5 ? FINIAL : d < 1.1 ? CAP : slab(TRIM_CUT));
        // columns and arches
        for (int sx : new int[]{-1, 1}) for (int sz : new int[]{-1, 1}) for (int[] p : new int[][]{{6, 2}, {2, 6}}) {
            int x = p[0] * sx, z = cz + p[1] * sz;
            c.set(x, F + 1, z, PLINTH);
            c.set(x, F + 2, z, CAP);
            for (int y = F + 3; y <= F + 7; y++) c.set(x, y, z, PILLAR);
            c.set(x, F + 8, z, CAP);
            boolean ew = p[0] == 6;
            // spandrels: to the entrance in the middle and to the wide arch at the corner
            for (int k : new int[]{-1, 1}) c.set(ew ? x : x + k, F + 8, ew ? z + k : z, under(TRIM_CUT, ew ? k > 0 ? "north" : "south" : k > 0 ? "west" : "east"));
        }
        a.disc(0, F + 9, cz, 6.95, (x, z, d) -> d > 5.6 ? COURSE : null);
        a.disc(0, F + 10, cz, 7.95, (x, z, d) -> d > 6.95 ? under(TRIM_CUT, in(x, z)) : d > 4.6 ? TRIM : null);
        a.disc(0, F + 11, cz, 7.95, (x, z, d) -> d > 6.95 ? slab(DOME_CUT) : d > 5.9 ? stairs(DOME_CUT, in(x, z)) : d > 4.6 ? TRIM : null);
        // the drum: windows on eight sides
        for (int y = F + 12; y <= F + 14; y++) {
            int q = y;
            a.disc(0, y, cz, 5.9, (x, z, d) -> {
                if (d <= 4.6) return null;
                int lo = Math.min(Math.abs(x), Math.abs(z));
                if (q == F + 14) return TRIM;
                return lo <= 1 || Math.abs(x) == Math.abs(z) ? GLASS : PILLAR;
            });
        }
        a.disc(0, F + 14, cz, 6.95, (x, z, d) -> d > 5.9 ? under(TRIM_CUT, in(x, z)) : null);
        a.disc(0, F + 15, cz, 6.6, (x, z, d) -> d > 5.9 ? slab(DOME_CUT) : null);
        dome(0, F + 15, cz, 5.95, 7, true);
        a.disc(0, F + 22, cz, 2.3, (x, z, d) -> Math.max(Math.abs(x), Math.abs(z)) > 1 ? slab(TRIM_CUT) : null);
        topLantern(0, F + 22, cz);
        // a chandelier high in the dome, light for the whole room
        for (int y = F + 14; y <= F + 21; y++) c.set(0, y, cz, CHAIN);
        c.set(0, F + 13, cz, BEAM_Y);
        for (int[] d : new int[][]{{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
            c.set(d[0], F + 13, cz + d[1], slab(BEAM_CUT));
            c.set(d[0], F + 12, cz + d[1], LAMP_HANGING);
        }
        for (int sx : new int[]{-1, 1}) for (int sz : new int[]{-1, 1}) {
            c.set(3 * sx, F + 4, cz + 3 * sz, LIGHT);
            c.set(3 * sx, F + 8, cz + 3 * sz, LIGHT);
            c.set(2 * sx, F + 17, cz + 2 * sz, LIGHT);
        }
    }

    // ---------------------------------------------------------------- the stalls

    /** A block of a stall, drawn for the eastern row (the court is to the west of it). */
    private void put(int s, int dx, int y, int z, String b) {
        c.set((STALL_X + dx) * s, y, z, s < 0 ? HubArt.flip(b) : b);
    }

    /** A market stall: an open front with a scalloped striped awning. The two at the ends of a row are little houses with a gable. */
    private void stall(int s, int z, String[] cloth, boolean house) {
        for (int dz = -2; dz <= 2; dz++) for (int dx = -1; dx <= 3; dx++)
            put(s, dx, F + 1, z + dz, dx == -1 ? slab(TRIM_CUT) : dx == 3 || Math.abs(dz) == 2 ? PLINTH : dx == 1 && dz == 0 ? FINIAL : FLOOR);
        for (int dz : new int[]{-2, 2}) {
            for (int dx : new int[]{0, 3}) for (int y = F + 2; y <= F + 5; y++) put(s, dx, y, z + dz, BEAM_Y);
            // half-height side walls with a rail
            for (int dx = 1; dx <= 2; dx++) {
                put(s, dx, F + 2, z + dz, "spruce_planks");
                put(s, dx, F + 3, z + dz, dx == 2 ? "mushroom_stem" : POST_LIGHT);
                if (dx == 2) put(s, dx, F + 4, z + dz, "mushroom_stem");
                put(s, dx, F + 5, z + dz, BEAM_X);
            }
            put(s, 0, F + 5, z + dz, BEAM_X);
        }
        // the back wall: boards between beams
        for (int dz = -1; dz <= 1; dz++) for (int y = F + 2; y <= F + 5; y++) put(s, 3, y, z + dz, y == F + 5 ? BEAM_Z : y == F + 2 ? "spruce_planks" : "mushroom_stem");
        // two counters beside the way in
        for (int dz : new int[]{-1, 1}) put(s, 0, F + 2, z + dz, slabTop("spruce"));
        for (int dz = -3; dz <= 3; dz++) {
            boolean dyed = Math.floorMod(dz, 2) == 0;
            String w = cloth[dyed ? 0 : 1];
            if (!house) {
                put(s, 3, F + 7, z + dz, slabTop(w));
                put(s, 2, F + 7, z + dz, slab(w));
                put(s, 1, F + 6, z + dz, slabTop(w));
            }
            put(s, 0, F + 6, z + dz, house ? slabTop(w) : slab(w));
            put(s, -1, house ? F + 6 : F + 5, z + dz, house ? slab(w) : slabTop(w));
            if (dyed) put(s, -2, F + 5, z + dz, house ? slabTop(w) : slab(w));
        }
        for (int dz = -1; dz <= 1; dz++) for (int dx = 0; dx <= 3; dx++) if (!house && c.empty((STALL_X + dx) * s, F + 6, z + dz) && dx > 1) put(s, dx, F + 6, z + dz, dx == 3 ? BEAM_Z : "air");
        if (z == STALL[0]) passage(s, z);
        put(s, 1, F + 5, z, LAMP_HANGING);
        if (house) upper(s, z);
        else put(s, 1, F + 6, z, cloth[0]); // the lantern hangs on it
    }

    /** The way to the gardens beside the first stall: its last row is open below, two blocks to walk under the jetty. */
    private void passage(int s, int z) {
        for (int dx = -1; dx <= 3; dx++) for (int y = F + 1; y <= F + 4; y++) put(s, dx, y, z + 2, "air");
        for (int dx : new int[]{0, 3}) {
            for (int y = F + 2; y <= F + 4; y++) put(s, dx, y, z + 1, BEAM_Y);
            put(s, dx, F + 4, z + 2, under(BEAM_CUT, "north"));
        }
        for (int dx = 0; dx <= 3; dx++) put(s, dx, F + 1, z + 1, PLINTH);
        put(s, 1, F + 2, z + 1, "spruce_planks");
        put(s, 1, F + 3, z + 1, POST_LIGHT);
    }

    /** The upper floor of a stall at the end of a row: a timber frame with a lit window under a tiled gable to the court. */
    private void upper(int s, int z) {
        for (int dx = 1; dx <= 4; dx++) for (int dz = -2; dz <= 2; dz++) {
            put(s, dx, F + 6, z + dz, dx == 1 || Math.abs(dz) == 2 ? Math.abs(dz) == 2 ? BEAM_X : BEAM_Z : CEILING);
            for (int y = F + 7; y <= F + 11; y++) {
                int half = y <= F + 8 ? 2 : 2 - (y - F - 8);
                if (Math.abs(dz) > half) continue;
                boolean face = dx == 1 || dx == 4, edge = Math.abs(dz) == 2;
                if (!face && !edge && y < F + 9) continue;
                String b = edge && face ? BEAM_Y : y == F + 9 ? BEAM_Z : HubStyle.wall((STALL_X + dx) * s, y, z + dz, F + 5, F + 14);
                if (!edge && y <= F + 8 && dz == 0) b = GLASS;
                put(s, dx, y, z + dz, b);
            }
        }
        for (int y = F + 7; y <= F + 8; y++) for (int dx = 2; dx <= 3; dx++) put(s, dx, y, z, GLASS_BACK);
        // sill with flowers
        for (int dz = -1; dz <= 1; dz++) put(s, 0, F + 7, z + dz, dz == 0 ? "flowering_azalea_leaves[persistent=true]" : "azalea_leaves[persistent=true]");
        // the roof, one over the walls on every side
        for (int dx = 0; dx <= 5; dx++) for (int k = 0; k <= 3; k++) for (int q : new int[]{-1, 1}) {
            int w = 3 - k;
            if (k == 3) put(s, dx, F + 11, z, dx == 0 || dx == 5 ? TRIM : slab("polished_cinnabar"));
            else {
                put(s, dx, F + 8 + k, z + w * q, stairs(roof(k, 4), q > 0 ? "north" : "south"));
                if (w < 3 && (dx == 0 || dx == 5)) put(s, dx, F + 7 + k, z + w * q, under(TRIM_CUT, q > 0 ? "south" : "north"));
            }
        }
        for (int dx = 0; dx <= 5; dx++) put(s, dx, F + 11, z, roofFull(3, 4));
        for (int dx = 0; dx <= 5; dx++) put(s, dx, F + 12, z, slab(RIDGE_CUT));
        for (int dx : new int[]{0, 5}) put(s, dx, F + 12, z, DOME);
    }

    /** What a stall sells: on the two counters in front, on the crates and shelves at the back. */
    private void goods(int s, int z, int kind) {
        // counters (left, right), crates at the back (left, right) and what stands on them
        String[][] g = {
                {"yellow_candle[candles=3,lit=true]", "potted_red_tulip", "gold_block", "raw_gold_block", "gold_block", "gold_block"},
                {"cake", "potted_cactus", "emerald_block", "barrel[facing=up]", "lantern", "hay_block"},
                {"potted_allium", "white_candle[candles=3,lit=true]", "loom[facing=west]", "red_wool", "purple_wool", "white_wool"},
                {"bell[attachment=floor,facing=west]", "potted_cornflower", "cartography_table", "barrel[facing=up]", "lantern", "target"},
                {"potted_oxeye_daisy", "candle[candles=3,lit=true]", "bookshelf", "chiseled_bookshelf[facing=west,slot_0_occupied=true,slot_1_occupied=true,slot_4_occupied=true]", "bookshelf", "lantern"},
                {"potted_azalea_bush", "green_candle[candles=3,lit=true]", "enchanting_table", "bookshelf", "air", "bookshelf"},
                {"pink_candle[candles=4,lit=true]", "cake", "note_block", "jukebox", "magenta_wool", "potted_pink_tulip"},
                {"potted_blue_orchid", "blue_candle[candles=3,lit=true]", "blue_wool", "jukebox", "white_wool", "light_blue_wool"}};
        String[] q = g[kind];
        put(s, 0, F + 3, z - 1, q[0]);
        if (z != STALL[0]) put(s, 0, F + 3, z + 1, q[1]);
        put(s, 2, F + 2, z - 1, q[2]);
        put(s, 2, F + 2, z + 1, q[3]);
        put(s, 2, F + 3, z - 1, q[4]);
        put(s, 2, F + 3, z + 1, q[5]);
        put(s, 2, F + 5, z, LIGHT);
    }

    // ---------------------------------------------------------------- the Hall of Fame

    private static final String[] T7 = {"######", "######", "..##..", "..##..", "..##..", "..##..", "..##.."}, O7 = {".####.", "######", "##..##", "##..##", "##..##", "######", ".####."},
            P7 = {"####.", "#####", "##.##", "#####", "####.", "##...", "##..."};
    /** Inside of its front wall and its back wall, the outer walls (x), the columns between the nave and the aisles. */
    private static final int Z0 = HALL_Z + 2, Z1 = 77, W = 13, NAVE = 10;
    /** The columns and buttresses along it. */
    private static final int[] BEAT = {65, 70, 75};

    /** A basilica: a portico in front, a high vaulted nave with a clerestory, low aisles on both sides, a copper cupola. */
    void hall() {
        shell();
        aisles();
        nave();
        portico();
        room();
        cupola(69);
        rear();
    }

    private static boolean beat(int z) {
        return z == BEAT[0] || z == BEAT[1] || z == BEAT[2];
    }

    /** Foundations, floor, outer walls with buttresses and tall windows. */
    private void shell() {
        a.box(-W - 1, F - 4, Z0 - 1, W + 1, F, Z1 + 1, "tuff_bricks");
        for (int x = -W; x <= W; x++) for (int z = Z0; z <= Z1; z++) {
            boolean wall = Math.abs(x) == W || z == Z0 || z == Z1;
            int ax = Math.abs(x);
            c.set(x, F + 1, z, ax <= 1 ? "red_concrete" : ax == 2 ? Math.floorMod(z - Z0, 3) == 1 ? FINIAL : TRIM : ax == NAVE || ax == NAVE - 1 || ax == 3 || beat(z) || z == Z0 + 1 ? TRIM : "smooth_sandstone");
            for (int y = F + 2; y <= F + 13; y++) {
                if (!wall) c.clear(x, y, z);
                else c.set(x, y, z, y == F + 2 ? TRIM_BRICK : y == F + 13 ? TRIM : y == F + 12 ? COURSE : ax == W && (z == Z0 || z == Z1) ? TRIM_BRICK : HubStyle.wall(x, y, z, F + 3, F + 24));
            }
        }
        // the plinth sticks out a little on the sides and the back
        for (int z = Z0; z <= Z1 + 1; z++) a.m(W + 1, F + 1, z, stairs(PLINTH_CUT, "west"));
        for (int x = -W; x <= W; x++) c.set(x, F + 1, Z1 + 1, stairs(PLINTH_CUT, "north"));
        for (int z : BEAT) {
            for (int y = base(W + 2, z); y <= F + 12; y++) {
                a.m(W + 1, y, z, y < F + 2 ? "tuff_bricks" : y == F + 12 ? CAP : TRIM_BRICK);
                if (y <= F + 7) a.m(W + 2, y, z, y < F + 2 ? "tuff_bricks" : y == F + 7 ? stairs(TRIM_CUT, "west") : TRIM_BRICK);
            }
        }
        // tall windows between them, arched, with a sill and a surround
        for (int z0 : new int[]{67, 72}) {
            for (int k = 0; k < 2; k++) {
                for (int y = F + 5; y <= F + 10; y++) a.m(W, y, z0 + k, y == F + 10 ? under(TRIM_CUT, k == 0 ? "north" : "south") : GLASS);
                a.m(W + 1, F + 4, z0 + k, slabTop(TRIM_CUT));
                a.m(W + 1, F + 11, z0 + k, slab(TRIM_CUT));
            }
            for (int k : new int[]{-1, 2}) for (int y = F + 4; y <= F + 10; y++) a.m(W, y, z0 + k, TRIM_BRICK);
            for (int k = -1; k <= 2; k++) a.m(W, F + 11, z0 + k, TRIM);
        }
    }

    private int base(int x, int z) {
        return Math.min(F - 2, HubNature.ground(x, z) - 3);
    }

    /** The low roofs over the aisles, the ceilings under them. */
    private void aisles() {
        for (int z = Z0; z <= Z1 + 1; z++) {
            if (z <= Z1) for (int x = NAVE + 1; x < W; x++) a.m(x, F + 13, z, beat(z) ? BEAM_X : CEILING);
            a.m(W + 1, F + 13, z, under(TRIM_CUT, "west"));
            a.m(W + 2, F + 14, z, roofSlab(0, 6));
            a.m(W + 1, F + 14, z, slabTop(roof(1, 6)));
            a.m(W, F + 15, z, roofSlab(2, 6));
            a.m(W - 1, F + 15, z, slabTop(roof(3, 6)));
            a.m(W - 2, F + 16, z, roofSlab(5, 6));
            for (int x = NAVE; x <= W; x++) a.m(x, F + 14, z, TRIM);
            a.m(NAVE + 1, F + 15, z, TRIM);
        }
        for (int x = -NAVE; x <= NAVE; x++) c.set(x, F + 14, Z1 + 1, slab(TRIM_CUT));
    }

    /** The high middle: arcade, clerestory, barrel vault and the steep roof with dormers. */
    private void nave() {
        for (int z = Z0; z <= Z1; z++) {
            for (int y = F + 14; y <= F + 19; y++) a.m(NAVE, y, z, y == F + 16 || y == F + 19 ? TRIM : beat(z) || z == Z0 || z == Z1 ? TRIM_BRICK : HubStyle.wall(NAVE, y, z, F + 12, F + 22));
            if (z == Z0 || z == Z1) continue;
            // the arcade inside
            boolean col = beat(z);
            for (int y = F + 2; y <= F + 13; y++) {
                if (col) a.m(NAVE, y, z, y == F + 2 ? CAP : y == F + 11 ? CAP : y > F + 11 ? TRIM : PILLAR);
                else if (y > F + 11) a.m(NAVE, y, z, y == F + 13 ? COURSE : TRIM);
            }
            if (!col && beat(z - 1)) a.m(NAVE, F + 11, z, under(TRIM_CUT, "north"));
            if (!col && beat(z + 1)) a.m(NAVE, F + 11, z, under(TRIM_CUT, "south"));
        }
        for (int z0 : new int[]{67, 72}) for (int k = 0; k < 2; k++) for (int y = F + 17; y <= F + 18; y++) {
            a.m(NAVE, y, z0 + k, GLASS);
            a.m(NAVE - 1, y, z0 + k, GLASS_BACK);
        }
        for (int z : BEAT) for (int y = F + 17; y <= F + 18; y++) a.m(NAVE + 1, y, z, PILLAR);
        // gable walls
        for (int z : new int[]{Z0, Z1}) for (int y = F + 14; y <= F + 30; y++) {
            int half = Math.min(NAVE, NAVE + 20 - (y - F));
            for (int x = -half; x <= half; x++) {
                int ax = Math.abs(x);
                c.set(x, y, z, y == F + 14 || y == F + 19 ? TRIM : y == F + 20 ? COURSE : ax >= half - 1 ? TRIM_BRICK : HubStyle.wall(x, y, z, F + 14, F + 45));
            }
        }
        // the barrel vault: ivory ribs, coffers of spruce
        for (int z = Z0 + 1; z < Z1; z++) for (int x = 1 - NAVE; x < NAVE; x++) for (int y = F + 13; y <= F + 24; y++) {
            double d = Math.hypot(x, y - F - 13);
            int ax = Math.abs(x);
            if (d < 9.05) c.clear(x, y, z);
            else if (d < 10.3) c.set(x, y, z, beat(z) || ax == 3 || ax == 7 || z == Z0 + 1 || z == Z1 - 1 ? TRIM : x == 0 ? TRIM : CEILING);
        }
        // the roof
        int rows = 13;
        for (int z = Z0 - 1; z <= Z1 + 1; z++) for (int k = 0; k < rows; k++) {
            int x = NAVE + 2 - k, y = F + 19 + k;
            if (x == 0) {
                c.set(0, y, z, slab(RIDGE_CUT));
                c.set(0, y - 1, z, roofFull(k - 1, rows));
            } else {
                a.m(x, y, z, roofStairs(k, rows, "west"));
                if (k > 0) a.m(x, y - 1, z, z == Z0 - 1 || z == Z1 + 1 ? under(TRIM_CUT, "east") : k == 1 ? TRIM : roofFull(k, rows));
            }
        }
        for (int z : new int[]{Z0 - 1, Z1 + 1}) {
            c.set(0, F + 31, z, FINIAL);
            c.set(0, F + 32, z, FINIAL_ROD);
        }
        for (int z : new int[]{65, 73}) dormer(z);
    }

    /** A small lit window in the nave's roof: one ivory frame, a tiled gable flush with it, the ridge running back into the roof. */
    private void dormer(int z) {
        int x0 = NAVE - 1, y = F + 22;
        for (int x = x0; x >= x0 - 5; x--) {
            boolean face = x == x0;
            int slope = F + 31 - x;
            for (int k = 0; k <= 1; k++) for (int q = -1; q <= 1; q++) if (face || y + k > slope) a.m(x, y + k, z + q, face && q == 0 ? GLASS : TRIM);
            for (int q : new int[]{-1, 1}) {
                if (y + 1 >= slope) a.m(x, y + 1, z + 2 * q, stairs("cinnabar_brick", q > 0 ? "north" : "south"));
                if (y + 2 >= slope) a.m(x, y + 2, z + q, stairs("cinnabar_brick", q > 0 ? "north" : "south"));
            }
            if (y + 2 >= slope) a.m(x, y + 2, z, face ? TRIM : "cinnabar_bricks");
            if (y + 3 >= slope) a.m(x, y + 3, z, slab("cinnabar_brick"));
        }
        for (int k = 0; k <= 1; k++) a.m(x0 - 1, y + k, z, GLASS_BACK);
    }

    /** Six columns under a pediment; the logo hangs in it (HALL_Z, rows LOGO_TOP - 3 to LOGO_TOP), the name on the frieze. */
    private void portico() {
        int z1 = Z0 - 1, z2 = Z0 - 2, z3 = Z0 - 3;
        for (int x = -W - 1; x <= W + 1; x++) {
            int ax = Math.abs(x);
            c.set(x, F + 1, z1, ax % 4 == 2 ? TRIM : "smooth_sandstone");
            c.set(x, F + 1, z2, TRIM);
            c.set(x, F + 1, z3, slab(TRIM_CUT));
            c.set(x, F + 13, z1, CEILING);
            c.set(x, F + 13, z2, TRIM_BRICK);
            c.set(x, F + 13, z3, under(TRIM_CUT, "south"));
            c.set(x, F + 14, z1, TRIM);
            c.set(x, F + 14, z2, TRIM);
            c.set(x, F + 14, z3, ax <= 6 ? PANEL : ax == 7 ? COURSE_CARVED : ax % 4 == 2 ? CAP : COURSE);
        }
        for (int x : new int[]{6, 10, 14}) {
            for (int y = F + 2; y <= F + 12; y++) a.m(x, y, z2, y == F + 2 || y == F + 12 ? CAP : PILLAR);
            for (int k : new int[]{-1, 1}) if (x + k < 15 && x + k > 5) a.m(x + k, F + 12, z2, under(TRIM_CUT, k > 0 ? "west" : "east"));
            a.m(x, F + 12, z1, under(TRIM_CUT, "north"));
        }
        a.m(5, F + 12, z2, under(TRIM_CUT, "east"));
        for (int x : new int[]{8, 12}) {
            a.m(x, F + 12, z1, LAMP_HANGING);
            // windows behind the columns
            for (int y = F + 5; y <= F + 9; y++) {
                a.m(x, y, Z0, y == F + 9 ? CAP : GLASS);
                for (int k : new int[]{-1, 1}) if (x + k < W) a.m(x + k, y, Z0, TRIM_BRICK);
            }
            a.m(x, F + 4, Z0, TRIM);
        }
        // the door: an arch in an ivory frame with a gold keystone
        for (int x = -6; x <= 6; x++) for (int y = F + 2; y <= F + 12; y++) {
            double d = y <= F + 7 ? Math.abs(x) : Math.hypot(x, y - F - 7);
            if (d <= 4.4) c.clear(x, y, Z0);
            else if (d <= 5.5) c.set(x, y, Z0, x == 0 ? FINIAL : y == F + 2 ? CAP : TRIM);
        }
        // the pediment
        int rows = 8;
        for (int k = 0; k <= 7; k++) for (int z = z3; z <= z1; z++) {
            int x = W + 2 - k * 2, y = F + 15 + k;
            a.m(x, y, z, roofSlab(k, rows));
            a.m(x - 1, y, z, slabTop(roof(k, rows)));
            if (z == z3) {
                if (k > 0) a.m(x, y - 1, z, TRIM);
                a.m(x - 1, y - 1, z, k > 0 ? slabTop(TRIM_CUT) : TRIM);
            }
            for (int q = 0; q < x - 1; q++) if (z >= z2) a.m(q, y, z, z == z2 ? q >= x - 3 ? COURSE : q <= 4 ? TRIM : "mushroom_stem" : TRIM);
        }
        // the text is on the frieze: nothing of the raking cornice in front of it
        for (int x = -12; x <= 12; x++) if (Math.abs(x) <= 11) c.clear(x, F + 15, z3);
        c.set(0, F + 22, z3, TRIM);
        c.set(0, F + 23, z3, FINIAL);
        for (int z = z2; z <= z1; z++) c.set(0, F + 23, z, slab(RIDGE_CUT));
        a.m(8, F + 16, z2, FINIAL);
        for (int x : new int[]{-15, 15}) {
            c.set(x, F + 15, z3, CAP);
            c.set(x, F + 16, z3, slab(TRIM_CUT));
        }
    }

    /** What stands in the hall: the podium, TOP on the wall behind it, the rose window over that, the light. */
    private void room() {
        // the podium: the first in the middle, highest (heights as Leaderboards.POD wants them)
        String[] col = {"gold_block", "iron_block", "waxed_copper_block", DOME_RIB, DOME_RIB};
        int[][] pod = {{0, 3}, {3, 2}, {-3, 2}, {6, 1}, {-6, 1}};
        for (int i = 0; i < 5; i++) for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) for (int y = 0; y < pod[i][1]; y++) {
            boolean head = y == pod[i][1] - 1;
            c.set(pod[i][0] + dx, HALL_FLOOR + y, POD_Z + dz, head ? dx == 0 && dz == 0 ? col[i] : TRIM : dz == -1 && dx == 0 ? col[i] : y == 0 ? COURSE : TRIM_BRICK);
        }
        // a lip in front, level with the tops, so nobody stands higher or lower than on them
        for (int[] p : pod) for (int dx = -1; dx <= 1; dx++) c.set(p[0] + dx, HALL_FLOOR + p[1] - 1, POD_Z - 2, slabTop(TRIM_CUT));
        // the wall: gold letters on red in an ivory frame, mirrored, for it is read looking south
        int z = Z1 - 1;
        for (int x = 1 - NAVE; x < NAVE; x++) for (int y = F + 2; y <= F + 22; y++) {
            if (Math.hypot(x, Math.max(0, y - F - 13)) > 9.6) continue;
            c.set(x, y, z, y < F + 5 ? PANEL : y == F + 5 || y == F + 14 ? TRIM : y < F + 14 ? VELVET : "smooth_sandstone");
        }
        int x = 1 - NAVE;
        for (String[] g : new String[][]{P7, O7, T7}) {
            int n = g[0].length();
            for (int r = 0; r < 7; r++) for (int i = 0; i < n; i++) if (g[r].charAt(n - 1 - i) == '#') c.set(x + i, F + 13 - r, z - 1, "gold_block");
            x += n + 1;
        }
        // the rose window, seen from both sides
        for (int dx = -3; dx <= 3; dx++) for (int dy = -3; dy <= 3; dy++) {
            double d = Math.hypot(dx, dy);
            if (d > 3.3) continue;
            boolean rim = d > 2.4;
            c.set(dx, F + 18 + dy, z, rim ? TRIM : GLASS_BACK);
            c.set(dx, F + 18 + dy, Z1, rim ? TRIM_BRICK : dx == 0 && dy == 0 ? FINIAL : dx == 0 || dy == 0 ? "red_stained_glass" : GLASS);
        }
        // chandeliers under the vault
        for (int q : new int[]{67, 72}) {
            for (int y = F + 18; y <= F + 21; y++) c.set(0, y, q, CHAIN);
            c.set(0, F + 17, q, BEAM_Y);
            for (int[] d : new int[][]{{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
                c.set(d[0], F + 17, q + d[1], slab(BEAM_CUT));
                c.set(d[0], F + 16, q + d[1], LAMP_HANGING);
            }
        }
        for (int q : BEAT) a.m(NAVE + 1, F + 12, q, LAMP_HANGING);
        for (int s : new int[]{0, 3, -3, 6, -6}) c.set(s, F + 9, POD_Z - 3, LIGHT);
        for (int px = 0; px <= 12; px += 4) for (int q = Z0 + 2; q < Z1 - 2; q += 4) for (int y : new int[]{F + 3, F + 6, F + 10, F + 15, F + 19}) if (c.empty(px, y, q) && c.empty(-px, y, q)) a.m(px, y, q, LIGHT);
    }

    /** The back, seen from the gardens: pilasters , climbers on two trellises, an oak door in an arch between them. */
    private void rear() {
        int z = Z1 + 1;
        for (int x : new int[]{4, 9, 13}) for (int y = F - 2; y <= F + 12; y++) a.m(x, y, z, y < F + 2 ? "tuff_bricks" : y == F + 12 ? CAP : TRIM_BRICK);
        for (int x = -W; x <= W; x++) c.set(x, F + 13, z, under(TRIM_CUT, "north"));
        for (int x = -3; x <= 3; x++) for (int y = F + 2; y <= F + 11; y++) {
            double d = y <= F + 8 ? Math.abs(x) : Math.hypot(x, y - F - 8);
            c.set(x, y, Z1, d <= 2.4 ? x == 0 || y == F + 8 ? x == 0 && y == F + 8 ? COURSE_CARVED : x == 0 ? BEAM_Y : BEAM_X : PANEL : d <= 3.4 ? TRIM : HubStyle.wall(x, y, Z1, F + 3, F + 24));
        }
        for (int x = 5; x <= 8; x++) for (int y = F + 4; y <= F + 10; y++) {
            boolean rim = x == 5 || x == 8 || y == F + 4;
            a.m(x, y, Z1, y == F + 10 ? rim ? TRIM : COURSE : rim ? TRIM_BRICK : HubStyle.wall(x, y, Z1, F + 3, F + 24));
            double grow = PkCanvas.fbm(x * 0.5, y * 0.35, 611, 2) + (F + 7 - y) * 0.06;
            if (grow > 0.42) c.set(x, y, z, grow > 0.6 ? LEAF_BLOOM : LEAF_HEDGE);
            if (grow > 0.5) c.set(-x, y - 1, z, LEAF_HEDGE);
        }
        for (int x = -2; x <= 2; x++) c.set(x, F + 1, z, stairs(TRIM_CUT, "north"));
        for (int s : new int[]{-3, 3}) {
            c.set(s, F + 1, z, PLINTH);
            c.set(s, F + 2, z, LAMP);
        }
    }

    /** The copper cupola on the ridge. */
    private void cupola(int cz) {
        int y0 = F + 32;
        for (int x = -3; x <= 3; x++) for (int q = -3; q <= 3; q++) {
            int ax = Math.abs(x), aq = Math.abs(q);
            for (int y = F + 26; y <= y0; y++) if (Math.max(ax, aq) == 3) c.set(x, y, cz + q, y == y0 ? TRIM : ax == aq ? TRIM_BRICK : y == y0 - 1 ? COURSE : HubStyle.wall(x, y, cz + q, F + 26, F + 40));
            c.set(x, y0 + 1, cz + q, ax + aq < 5 ? TRIM : slab(TRIM_CUT));
        }
        for (int k = -4; k <= 4; k++) for (int s : new int[]{-1, 1}) {
            c.set(k, y0, cz + 4 * s, under(TRIM_CUT, s > 0 ? "north" : "south"));
            c.set(4 * s, y0, cz + k, under(TRIM_CUT, s > 0 ? "west" : "east"));
        }
        for (int y = y0 + 2; y <= y0 + 4; y++) {
            boolean top = y == y0 + 4;
            a.disc(0, y, cz, 2.5, (x, z, d) -> d < 1.1 ? GLOW : top ? TRIM : x == 0 || z == 0 ? GLASS : PILLAR);
        }
        a.disc(0, y0 + 5, cz, 3.3, (x, z, d) -> d > 2.5 ? under(TRIM_CUT, in(x, z)) : TRIM);
        dome(0, y0 + 6, cz, 3.2, 4, false);
        c.set(0, y0 + 10, cz, FINIAL);
        c.set(0, y0 + 11, cz, FINIAL);
        c.set(0, y0 + 12, cz, FINIAL_ROD);
    }
}
