package eu.theredline.core.dis;

import java.util.Random;

import static eu.theredline.core.dis.DisLobby.*;

/**
 * The hall of the lobby: four stands around the winners' podium behind an open front, two outer stairs to the lookout on
 * the roof, a higher deck over the podium, and the copper dome with the telescope behind it, over the hall of records.
 */
final class DisLobbyHall {
    /** The raised middle part: half its width, its ceiling, the floor of the deck on it, its back wall. */
    private static final int NAVE_X = 7, NAVE_TOP = T + 11, DECK = T + 12, NAVE_Z1 = 88;
    /** The lowest layer of the dome itself and its radius. */
    private static final int DOME_Y = T + 18;
    private static final double DOME_RR = DOME_R + 0.45;
    private static final String WHITE = "smooth_quartz", COPPER = "waxed_cut_copper", GREEN = "waxed_oxidized_cut_copper", PALE = "waxed_weathered_cut_copper";

    private DisLobbyHall() {}

    static void build(Put p, Random r) {
        shell(p);
        skills(p, STAND_X[0]);
        gear(p, STAND_X[1]);
        missions(p, STAND_X[2]);
        order(p, STAND_X[3]);
        podium(p);
        front(p);
        stairs(p);
        roof(p);
        deck(p);
        drum(p);
        dome(p);
        room(p);
        records(p);
        telescope(p);
        instruments(p);
    }

    // ---- words for blocks

    private static String stair(String m, String facing, boolean top) {
        return m + "_stairs[facing=" + facing + ",half=" + (top ? "top" : "bottom") + "]";
    }

    /** A trapdoor standing at the far side of its cell, seen from where it faces to. */
    private static String flap(String m, String facing) {
        return m + "_trapdoor[facing=" + facing + ",half=bottom,open=true]";
    }

    /** East for the east half, west for the west half (away from the middle), and back to the middle. */
    private static String out(int s) {
        return s > 0 ? "east" : "west";
    }

    private static String in(int s) {
        return s > 0 ? "west" : "east";
    }

    private static String bars(boolean alongX) {
        return "waxed_weathered_copper_bars[" + (alongX ? "east=true,west=true" : "north=true,south=true") + "]";
    }

    /** An invisible wall from here up, higher than anyone jumps from the deck. */
    private static void shut(Put p, int x, int y, int z) {
        for (; y <= T + 20; y++) p.put(x, y, z, "barrier");
    }

    /** Draws rows of letters on a wall that is looked at from the north: the first letter is the easternmost. */
    private static void art(Put p, int east, int top, int z, String[] rows, String keys, String... blocks) {
        for (int j = 0; j < rows.length; j++) for (int i = 0; i < rows[j].length(); i++) {
            int k = keys.indexOf(rows[j].charAt(i));
            if (k >= 0) p.put(east - i, top - j, z, blocks[k]);
        }
    }

    // ---- the hall

    /** Floors, walls, the ceiling with its beams. */
    private static void shell(Put p) {
        box(p, -HALL_X, T + 1, HALL_Z0, HALL_X, ROOF + 8, HALL_Z1, "air");
        box(p, -HALL_X - 4, T - 1, HALL_Z0 - 1, HALL_X + 4, T - 1, HALL_Z1 + 1, "tuff_bricks");
        for (int x = -HALL_X; x <= HALL_X; x++) for (int z = HALL_Z0; z <= HALL_Z1; z++) {
            int a = Math.abs(x);
            boolean line = a == HALL_X || a == 13 || a == NAVE_X || a == 6;
            String f = z == HALL_Z0 || line ? "polished_tuff" : a < 6 ? a == 2 ? "red_concrete" : a < 2 ? "quartz_bricks" : (x + z & 1) == 0 ? WHITE : "calcite"
                    : z == 80 || z == 84 ? "stripped_dark_oak_log[axis=x]" : "spruce_planks";
            p.put(x, T, z, f);
            if (a > NAVE_X) p.put(x, ROOF - 1, z, a == 13 || a == HALL_X ? "dark_oak_planks" : z == 80 || z == 84 || z == 88 ? "dark_oak_log[axis=x]" : "spruce_planks");
        }
        // the back wall, the outer walls, the walls between the stands with an open passage in front of them
        for (int x = -HALL_X; x <= HALL_X; x++) for (int y = T + 1; y < ROOF; y++) p.put(x, y, HALL_Z1, y == T + 1 ? "tuff_bricks" : "calcite");
        for (int s : new int[]{-1, 1}) for (int a : new int[]{NAVE_X, 13, HALL_X}) {
            for (int z = a == HALL_X ? 80 : 84; z < HALL_Z1; z++) for (int y = T + 1; y < ROOF; y++) p.put(s * a, y, z, y == T + 1 ? "tuff_bricks" : y == T + 2 ? "polished_tuff" : "calcite");
            for (int y = T + 1; y < ROOF - 1; y++) p.put(s * a, y, 84, "dark_oak_log[axis=y]");
            for (int z = 80; z <= 89; z++) p.put(s * a, T + 6, z, "dark_oak_log[axis=z]");
            if (a == HALL_X) continue;
            p.put(s * a, T + 5, 83, stair("dark_oak", "south", true));
            p.put(s * a, T + 5, 80, stair("dark_oak", "north", true));
            if (a == NAVE_X) box(p, s * a, ROOF - 1, 80, s * a, ROOF - 1, 89, "polished_tuff");
        }
        for (int c : STAND_X) for (int dx = -1; dx <= 1; dx += 2) for (int z : new int[]{82, 86}) p.put(c + dx, ROOF - 1, z, "sea_lantern");
    }

    /** A bright rug before a stand, the posts beside its counter. */
    private static void rug(Put p, int c, String colour, String edge) {
        box(p, c - 1, T, 81, c + 1, T, 83, colour + "_wool");
        for (int dx = -1; dx <= 1; dx += 2) for (int z = 81; z <= 83; z += 2) p.put(c + dx, T, z, edge + "_wool");
        box(p, c - 2, T, 81, c - 2, T, 83, "dark_oak_planks");
        box(p, c + 2, T, 81, c + 2, T, 83, "dark_oak_planks");
    }

    /** Nobody climbs over the counter. */
    private static void guard(Put p, int c) {
        box(p, c - 2, T + 3, STAND_Z, c + 2, T + 5, STAND_Z, "barrier");
    }

    /** Skills: a laboratory around a glowing crystal in a tank. */
    private static void skills(Put p, int c) {
        rug(p, c, "purple", "magenta");
        p.put(c, T + 1, STAND_Z, "chiseled_quartz_block");
        p.put(c, T + 2, STAND_Z, "enchanting_table");
        p.put(c - 1, T + 1, STAND_Z, "purple_concrete");
        p.put(c + 1, T + 1, STAND_Z, "purple_concrete");
        p.put(c - 1, T + 2, STAND_Z, "brewing_stand[has_bottle_0=true,has_bottle_1=true,has_bottle_2=false]");
        p.put(c + 1, T + 2, STAND_Z, "purple_candle[candles=3,lit=true]");
        for (int s : new int[]{-1, 1}) {
            p.put(c + 2 * s, T + 1, STAND_Z, "amethyst_block");
            p.put(c + 2 * s, T + 2, STAND_Z, "amethyst_cluster[facing=up]");
            for (int z = 87; z <= 89; z++) {
                String[] wall = {"purple_concrete", "amethyst_block", z == 88 ? "pearlescent_froglight[axis=y]" : "magenta_stained_glass", "amethyst_block", "purple_stained_glass", "amethyst_block"};
                for (int i = 0; i < 6; i++) p.put(c + 2 * s, T + 1 + i, z, wall[i]);
            }
            for (int z = 85; z <= 86; z++) {
                p.put(c + 2 * s, T + 1, z, COPPER);
                p.put(c + 2 * s, T + 5, z, "purple_stained_glass");
            }
            p.put(c + 2 * s, T + 2, 86, "magenta_candle[candles=2,lit=true]");
            p.put(c + 2 * s, T + 2, 85, s < 0 ? "brewing_stand[has_bottle_0=true]" : "potted_allium");
            p.put(c + 2 * s, T + 6, 86, "amethyst_cluster[facing=down]");
        }
        box(p, c - 2, T + 1, HALL_Z1, c + 2, T + 6, HALL_Z1, "purple_terracotta");
        box(p, c - 3, T + 3, 85, c - 3, T + 5, 89, "purple_terracotta");
        box(p, c + 3, T + 3, 85, c + 3, T + 5, 88, "purple_terracotta");
        // the tank
        box(p, c - 1, T + 1, 87, c + 1, T + 1, 89, COPPER);
        box(p, c - 1, T + 2, 87, c + 1, T + 5, 89, "purple_stained_glass");
        box(p, c - 1, T + 6, 87, c + 1, T + 6, 89, COPPER);
        p.put(c, T + 2, 88, "pearlescent_froglight[axis=y]");
        p.put(c, T + 3, 88, "amethyst_block");
        p.put(c, T + 4, 88, "amethyst_block");
        p.put(c, T + 5, 88, "amethyst_cluster[facing=up]");
        for (int dx = -1; dx <= 1; dx++) p.put(c + dx, T + 1, 86, stair(COPPER, "south", false));
        box(p, -HALL_X, T + 2, 82, -HALL_X, T + 3, 83, "amethyst_block");
        p.put(-HALL_X, T + 3, 82, "purple_concrete");
        p.put(-HALL_X, T + 4, 83, "purple_concrete");
        guard(p, c);
    }

    /** Gear: an outfitter with lockers, crates and ropes. */
    private static void gear(Put p, int c) {
        rug(p, c, "lime", "green");
        p.put(c, T + 1, STAND_Z, "lime_concrete");
        p.put(c, T + 2, STAND_Z, "smithing_table");
        p.put(c - 1, T + 1, STAND_Z, "stripped_spruce_log[axis=x]");
        p.put(c + 1, T + 1, STAND_Z, "stripped_spruce_log[axis=x]");
        p.put(c - 1, T + 2, STAND_Z, "barrel[facing=up,open=true]");
        p.put(c + 1, T + 2, STAND_Z, "lime_candle[candles=3,lit=true]");
        for (int s : new int[]{-1, 1}) p.put(c + 2 * s, T + 1, STAND_Z, "barrel[facing=north]");
        p.put(c - 2, T + 2, STAND_Z, "lantern[hanging=false]");
        // lockers, over them the field the goods hang before
        for (int dx = -2; dx <= 2; dx++) {
            for (int y = T + 1; y <= T + 2; y++) {
                p.put(c + dx, y, 89, "green_concrete");
                p.put(c + dx, y, 88, flap("iron", "north"));
            }
            box(p, c + dx, T + 3, 89, c + dx, T + 5, 89, "lime_concrete");
            p.put(c + dx, T + 6, 89, "dark_oak_planks");
        }
        for (int s : new int[]{-1, 1}) {
            box(p, c + 3 * s, T + 2, 87, c + 3 * s, T + 5, 89, "stripped_spruce_log[axis=y]");
            for (int z = 85; z <= 86; z++) for (int y = T + 3; y <= T + 5; y++) p.put(c + 2 * s, y, z, flap("spruce", in(s)));
            p.put(c + s, T + 6, 86, "lantern[hanging=true]");
        }
        // crates at one side, sacks and a rope at the other
        box(p, c - 2, T + 1, 85, c - 2, T + 1, 86, "barrel[facing=east]");
        p.put(c - 2, T + 2, 86, "barrel[facing=up,open=true]");
        p.put(c + 2, T + 1, 85, "hay_block[axis=y]");
        p.put(c + 2, T + 1, 86, "barrel[facing=west]");
        p.put(c + 2, T + 2, 86, "green_wool");
        guard(p, c);
    }

    /** Missions: a briefing room with a map on the wall. */
    private static void missions(Put p, int c) {
        rug(p, c, "yellow", "orange");
        p.put(c, T + 1, STAND_Z, "yellow_concrete");
        p.put(c, T + 2, STAND_Z, "lectern[facing=north,has_book=true]");
        p.put(c - 1, T + 1, STAND_Z, "cartography_table");
        p.put(c + 1, T + 1, STAND_Z, "chiseled_bookshelf[facing=north,slot_0_occupied=true,slot_1_occupied=true,slot_3_occupied=true,slot_5_occupied=true]");
        p.put(c - 1, T + 2, STAND_Z, "yellow_candle[candles=3,lit=true]");
        p.put(c + 1, T + 2, STAND_Z, "potted_dandelion");
        for (int s : new int[]{-1, 1}) {
            p.put(c + 2 * s, T + 1, STAND_Z, "stripped_dark_oak_log[axis=x]");
            if (s < 0) p.put(c + 2 * s, T + 2, STAND_Z, "lantern[hanging=false]");
            p.put(c + 2 * s, T + 1, 86, stair("spruce", out(s), false));
            p.put(c + 2 * s, T + 1, 87, stair("spruce", out(s), false));
            for (int z = 85; z <= 88; z++) for (int y = T + 2; y <= T + 5; y++) p.put(c + 2 * s, y, z, flap("dark_oak", in(s)));
            p.put(c + 2 * s, T + 6, 86, "lantern[hanging=true]");
        }
        for (int s : new int[]{-1, 1}) box(p, c + 3 * s, T + 2, 89, c + 3 * s, T + 5, 89, "dark_oak_planks");
        // the map: the sea, an island, where it will strike
        box(p, c - 2, T + 1, 89, c + 2, T + 6, 89, "dark_oak_planks");
        art(p, c + 2, T + 6, 89, new String[]{"bgbbb", "grgbb", "bggbg", "bbsgg", "bbbsb"}, "bgsyrw", "light_blue_concrete", "green_concrete", "sandstone", "yellow_concrete", "red_concrete", "white_concrete");
        // the table for the briefing
        for (int dx = -1; dx <= 1; dx++) for (int z = 86; z <= 87; z++) p.put(c + dx, T + 1, z, "dark_oak_slab[type=top]");
        p.put(c - 1, T + 2, 86, "green_carpet");
        p.put(c, T + 2, 86, "light_blue_carpet");
        p.put(c, T + 2, 87, "green_carpet");
        p.put(c + 1, T + 2, 87, "yellow_candle[candles=2,lit=true]");
        guard(p, c);
    }

    /** Order: the launch control, a charge on the console before a wall of screens. */
    private static void order(Put p, int c) {
        rug(p, c, "red", "black");
        for (int dx = -2; dx <= 2; dx++) p.put(c + dx, T, 80, (dx & 1) == 0 ? "yellow_concrete" : "black_concrete");
        p.put(c, T + 1, STAND_Z, "red_concrete");
        p.put(c, T + 2, STAND_Z, "tnt");
        for (int s : new int[]{-1, 1}) {
            p.put(c + s, T + 1, STAND_Z, "waxed_copper_bulb[lit=true]");
            p.put(c + s, T + 2, STAND_Z, s < 0 ? "lever[face=floor,facing=north,powered=false]" : "stone_button[face=floor,facing=north]");
            p.put(c + 2 * s, T + 1, STAND_Z, "black_concrete");
            p.put(c + 2 * s, T + 2, STAND_Z, "yellow_concrete");
            // racks of machines at both sides
            for (int z = 86; z <= 88; z++) for (int y = 1; y <= 2; y++)
                p.put(c + 2 * s, T + y, z, y == 1 ? "gray_concrete" : (y + z) % 3 == 0 ? "waxed_copper_bulb[lit=true]" : (y + z) % 3 == 1 ? "waxed_oxidized_copper_grate" : "gray_concrete");
        }
        box(p, c - 2, T + 1, 89, c + 2, T + 6, 89, "gray_concrete");
        art(p, c + 2, T + 6, 89, new String[]{"kkykk", "kyryk", "yyryy", "kkkkk", "lklkl"}, "kryl", "black_concrete", "red_concrete", "yellow_concrete", "lime_concrete");
        for (int dx = -1; dx <= 1; dx++) p.put(c + dx, T + 1, 88, stair("polished_tuff", "south", false));
        for (int s : new int[]{-1, 1}) {
            p.put(c + 2 * s, T + 6, 87, "red_stained_glass");
            p.put(c + 2 * s, ROOF - 1, 87, "ochre_froglight[axis=y]");
            for (int z = 85; z <= 88; z++) for (int y = T + 3; y <= T + 5; y++) p.put(c + 2 * s, y, z, flap("iron", in(s)));
        }
        for (int y = 1; y <= 3; y++) for (int z = 82; z <= 83; z++) p.put(HALL_X, T + y, z, (y + z & 1) == 0 ? "yellow_concrete" : "black_concrete");
        guard(p, c);
    }

    /** The middle: a high room, the three steps of the podium before a comet over the mountains. */
    private static void podium(Put p) {
        for (int x = -NAVE_X; x <= NAVE_X; x++) for (int y = T + 1; y <= NAVE_TOP; y++) {
            p.put(x, y, NAVE_Z1, Math.abs(x) == NAVE_X ? "quartz_bricks" : "black_concrete");
            if (y < ROOF) p.put(x, y, NAVE_Z1 + 1, "tuff_bricks");
        }
        art(p, 5, NAVE_TOP, NAVE_Z1, new String[]{"ooyy...*...", "yyyyooo..*.", "rooyyywWw..", "*.rroyyWWW.", "b..brrowWwb", "b*bbbbrrbbb", "bbbbbbbbbb*", "bb*bbbbbbbb", "bbbbbbbbbbb", "mbbbbmbbbbb", "mmmbmmmmbmm"},
                ".*royWwbm", "black_concrete", "sea_lantern", "red_concrete", "orange_concrete", "yellow_concrete", "ochre_froglight[axis=y]", "white_concrete", "blue_concrete", "tuff");
        for (int s : new int[]{-1, 1}) {
            for (int y = T + 1; y <= NAVE_TOP; y++) p.put(s * 6, y, 87, y == T + 1 || y == NAVE_TOP ? "chiseled_quartz_block" : y == ROOF - 1 ? COPPER : "quartz_pillar[axis=y]");
            p.put(s * 6, T + 1, 86, stair("polished_tuff", "south", false));
        }
        for (int i = 0; i < 3; i++) {
            int c = PODIUM_X[i], top = PODIUM_Y[i] - 1;
            String metal = i == 0 ? "gold_block" : i == 1 ? "iron_block" : "waxed_copper_block";
            box(p, c - 1, T + 1, 84, c + 1, top, 87, "polished_tuff");
            box(p, c - 1, top, 85, c + 1, top, 87, WHITE);
            box(p, c - 1, top, 84, c + 1, top, 84, metal);
            box(p, c, T + 1, 84, c, top, 84, metal);
            p.put(c, top, PODIUM_Z, metal);
            for (int dx = -1; dx <= 1; dx++) box(p, c + dx, top + 1, 84, c + dx, T + 7, 84, "barrier");
        }
        // nobody climbs up to the figures
        for (int s : new int[]{-1, 1}) box(p, s * 5, T + 1, 84, s * 5, T + 7, 87, "barrier");
        // the upper walls with coloured windows, the ceiling
        for (int s : new int[]{-1, 1}) for (int z = HALL_Z0; z <= NAVE_Z1; z++) for (int y = ROOF; y <= NAVE_TOP; y++) {
            boolean win = y > ROOF && y < NAVE_TOP && (z == 81 || z == 82 || z == 84 || z == 85);
            p.put(s * NAVE_X, y, z, win ? "light_blue_stained_glass" : y == ROOF ? "polished_tuff" : "quartz_bricks");
        }
        for (int x = -6; x <= 6; x++) for (int z = 80; z < NAVE_Z1; z++) p.put(x, NAVE_TOP, z, z == 80 || z == 83 || z == 86 ? "dark_oak_log[axis=x]" : Math.abs(x) == 3 && z != 87 ? "sea_lantern" : "spruce_planks");
        for (int s : new int[]{-1, 1}) for (int z : new int[]{83, 86}) {
            p.put(s * 6, NAVE_TOP - 1, z, stair("dark_oak", out(s), true));
            p.put(s * 5, NAVE_TOP - 1, z, "waxed_copper_chain[axis=y]");
            p.put(s * 5, NAVE_TOP - 2, z, "waxed_copper_lantern[hanging=true]");
        }
    }

    /** The open front: pillars, flat arches, the cornice with the red line, the raised gable for the name. */
    private static void front(Put p) {
        int z = HALL_Z0;
        for (int x = -HALL_X; x <= HALL_X; x++) {
            int a = Math.abs(x);
            p.put(x, ROOF - 1, z, WHITE);
            p.put(x, ROOF - 1, z - 1, "chiseled_quartz_block");
            p.put(x, T + 6, z, "air");
            boolean pillar = a == HALL_X || a == 13 || a == NAVE_X || a == 6;
            if (!pillar) continue;
            for (int y = T + 1; y <= T + 6; y++) p.put(x, y, z, y == T + 1 ? "polished_tuff" : y == T + 6 ? "chiseled_quartz_block" : "quartz_pillar[axis=y]");
            p.put(x, T + 1, z - 1, stair("polished_tuff", "south", false));
            p.put(x, T + 6, z - 1, WHITE);
            p.put(x, T + 5, z - 1, stair(WHITE, "south", true));
        }
        // over each bay a field in its colour for its name, two blocks high, in a frame of quartz
        String[] colour = {"purple", "green", "yellow", "red"};
        for (int i = 0; i < 4; i++) {
            int c = STAND_X[i];
            box(p, c - 2, T + 6, z - 1, c + 2, T + 7, z - 1, colour[i] + "_concrete");
            for (int dx = -2; dx <= 2; dx++) {
                p.put(c + dx, T + 5, z - 1, WHITE + "_slab[type=top]");
                p.put(c + dx, T + 6, z, WHITE);
            }
            for (int s : new int[]{-1, 1}) p.put(c + 2 * s, T + 5, z, stair(WHITE, out(s), true));
        }
        // the middle is open up to the gable, with the red line over it
        box(p, -5, T + 6, z - 1, 5, T + 7, z, "air");
        for (int s : new int[]{-1, 1}) for (int q = z - 1; q <= z; q++) {
            p.put(s * 5, T + 7, q, stair(WHITE, out(s), true));
            p.put(s * 6, ROOF, q, "chiseled_quartz_block");
            p.put(s * 7, ROOF, q, "chiseled_quartz_block");
        }
        for (int x = -5; x <= 5; x++) p.put(x, ROOF, z - 1, "red_concrete");
        // the gable
        for (int x = -NAVE_X; x <= NAVE_X; x++) for (int y = ROOF; y <= DECK; y++) {
            int a = Math.abs(x);
            p.put(x, y, z, y == ROOF && a > 5 ? "chiseled_quartz_block" : y == ROOF || y == DECK ? WHITE : a <= 5 ? "gray_concrete" : a == 6 ? COPPER : "quartz_pillar[axis=y]");
        }
        for (int x = -NAVE_X - 1; x <= NAVE_X + 1; x++) p.put(x, DECK, z - 1, stair(GREEN, "south", true));
        for (int s : new int[]{-1, 1}) {
            p.put(s * 8, DECK, z, GREEN);
            for (int y = ROOF + 1; y <= ROOF + 3; y++) p.put(s * 8, y, z, y == ROOF + 3 ? stair(WHITE, in(s), false) : "quartz_bricks");
            p.put(s * 9, ROOF + 1, z, stair(WHITE, in(s), false));
            shut(p, s * 9, ROOF + 2, z);
        }
    }

    /** The two stairs at the sides of the hall, closed below, with niches towards the garden. */
    private static void stairs(Put p) {
        for (int s : new int[]{-1, 1}) {
            for (int z = 79; z <= 91; z++) {
                int top = Math.min(ROOF, T + z - 78);
                for (int a = 20; a <= 23; a++) {
                    box(p, s * a, T, z, s * a, top - 1, z, z > 87 && a < 23 || a == 22 ? "tuff_bricks" : a == 23 && z % 4 != 3 ? "calcite" : "quartz_bricks");
                    box(p, s * a, top + 1, z, s * a, top + 4, z, "air");
                    if (a < 23) p.put(s * a, top, z, z <= 86 ? stair("polished_tuff", "south", false) : z == 91 || a == 20 && z == 87 ? WHITE : "spruce_planks");
                }
                // the handrail
                p.put(s * 23, T + 1, z, "polished_tuff");
                p.put(s * 23, top, z, WHITE);
                if (z > 86) p.put(s * 23, top + 1, z, bars(false));
                else if (z > 79) p.put(s * 23, top + 1, z, "polished_tuff_wall[up=true,north=low,south=low]");
                shut(p, s * 23, top + (z > 79 ? 2 : 1), z);
            }
            // niches under the stairs
            for (int z = 84; z <= 89; z++) if (z != 87) for (int y = T + 1; y <= T + 3; y++) {
                boolean left = z == 84 || z == 88;
                p.put(s * 23, y, z, y == T + 3 ? stair(WHITE, left ? "north" : "south", true) : "air");
                p.put(s * 22, y, z, y == T + 1 && left ? "barrel[facing=" + out(s) + "]" : "spruce_planks");
            }
            // blind windows over the niches
            for (int z : new int[]{85, 86, 88, 89}) {
                box(p, s * 23, T + 5, z, s * 23, T + 6, z, "gray_stained_glass");
                p.put(s * 24, T + 4, z, "spruce_trapdoor[facing=" + out(s) + ",half=top,open=false]");
            }
            p.put(s * 23, T + 1, 85, "potted_fern");
            p.put(s * 23, T + 1, 89, "lantern[hanging=false]");
            // the posts with lamps at the foot
            p.put(s * 23, T + 1, 78, "polished_tuff");
            p.put(s * 23, T + 2, 78, "quartz_pillar[axis=y]");
            p.put(s * 23, T + 3, 78, "waxed_copper_bulb[lit=true]");
            p.put(s * 23, T + 4, 78, "polished_tuff_slab[type=bottom]");
            p.put(s * 23, T + 2, 79, WHITE);
        }
        // the outside of the back wall: pillars, blind windows with shutters
        for (int s : new int[]{-1, 1}) for (int a = 8; a <= HALL_X; a++) {
            boolean pillar = a == 13 || a == HALL_X || a == 8;
            if (pillar) for (int y = T + 1; y < ROOF; y++) p.put(s * a, y, 91, y == T + 1 ? "polished_tuff" : y == ROOF - 1 ? "chiseled_quartz_block" : "quartz_pillar[axis=y]");
            else {
                p.put(s * a, T + 1, 91, stair("polished_tuff", "north", false));
                p.put(s * a, ROOF - 1, 91, stair(WHITE, "north", true));
                boolean win = a == 10 || a == 11 || a == 15 || a == 16 || a == 17;
                if (win) box(p, s * a, T + 3, HALL_Z1, s * a, T + 5, HALL_Z1, "gray_stained_glass");
                if (win) p.put(s * a, T + 2, 91, "spruce_trapdoor[facing=south,half=top,open=false]");
            }
        }
    }

    // ---- the roof

    /** The lookout: a wooden deck, benches, telescopes, plants, instruments; invisible walls at the edges. */
    private static void roof(Put p) {
        for (int x = -HALL_X; x <= HALL_X; x++) for (int z = HALL_Z0; z <= 91; z++) {
            int a = Math.abs(x);
            if (a < NAVE_X + 1 && z < NAVE_Z1 || a < 5 && z == 91) continue;
            boolean edge = z == HALL_Z0 || z == 91 || a == HALL_X && z < 87;
            if (a >= NAVE_X + 1 || z >= NAVE_Z1 + 1) p.put(x, ROOF, z, edge ? WHITE : z == 80 || z == 90 || a == 18 || a == 8 ? "dark_oak_planks" : "spruce_planks");
            if (z == 91 && a >= 5) p.put(x, ROOF + 1, z, bars(true));
        }
        for (int s : new int[]{-1, 1}) {
            // edges: the front is free to look over, the sides have a rail to the stairs
            for (int a = 9; a <= 20; a++) shut(p, s * a, ROOF, 78);
            for (int z = 79; z <= 86; z++) {
                if (z > 79) p.put(s * HALL_X, ROOF + 1, z, bars(false));
                shut(p, s * HALL_X, ROOF + (z > 79 ? 2 : 1), z);
            }
            for (int a = 4; a <= 23; a++) shut(p, s * a, ROOF + 2, 91);
            for (int a = 20; a <= 23; a++) p.put(s * a, ROOF + 1, 91, bars(true));
            // benches to look from, a telescope between them
            for (int a : new int[]{10, 11, 12, 15, 16, 17}) p.put(s * a, ROOF + 1, 81, stair("dark_oak", "south", false));
            telescope(p, s * 14, ROOF + 1);
            // plants in copper boxes
            for (int z = 86; z <= 87; z++) for (int a = 13; a <= 15; a++) {
                p.put(s * a, ROOF + 1, z, PALE);
                p.put(s * a, ROOF + 2, z, a == 14 ? "flowering_azalea_leaves[persistent=true]" : "azalea_leaves[persistent=true]");
            }
        }
    }

    /** A small telescope on a stone foot near the front edge. */
    private static void telescope(Put p, int x, int y) {
        p.put(x, y, 80, "polished_tuff_wall[up=true]");
        p.put(x, y + 1, 80, COPPER + "_slab[type=bottom]");
        p.put(x, y + 1, 79, "end_rod[facing=north]");
        p.put(x, y + 1, 81, "stone_button[face=wall,facing=south]");
    }

    /** The deck over the podium, the highest place to watch from, with its stairs. */
    private static void deck(Put p) {
        for (int x = -NAVE_X; x <= NAVE_X; x++) for (int z = 80; z <= NAVE_Z1; z++) {
            boolean edge = Math.abs(x) == NAVE_X || z == NAVE_Z1;
            p.put(x, DECK, z, edge ? WHITE : z == 81 || z == 87 || Math.abs(x) == 6 ? "dark_oak_planks" : z == 84 && Math.abs(x) < 3 || x == 0 && z > 81 ? COPPER : "spruce_planks");
        }
        for (int x = -NAVE_X - 1; x <= NAVE_X + 1; x++) {
            shut(p, x, DECK + 1, 77);
            if (Math.abs(x) > NAVE_X) continue;
            p.put(x, DECK + 1, NAVE_Z1, bars(true));
            shut(p, x, DECK + 2, NAVE_Z1);
        }
        for (int s : new int[]{-1, 1}) {
            for (int z = 80; z <= 85; z++) {
                p.put(s * NAVE_X, DECK + 1, z, bars(false));
                shut(p, s * NAVE_X, DECK + 2, z);
            }
            shut(p, s * 8, DECK + 1, 80);
            for (int z = 86; z <= 88; z++) for (int i = 0; i < 4; i++) {
                int x = s * (11 - i), y = ROOF + 1 + i;
                for (int k = ROOF + 1; k < y; k++) p.put(x, k, z, z == 87 ? "tuff_bricks" : "quartz_bricks");
                p.put(x, y, z, stair("polished_tuff", in(s), false));
            }
            for (int i = 0; i < 4; i++) shut(p, s * (11 - i), ROOF + i + 2, 85);
            for (int a = 3; a <= 5; a++) p.put(s * a, DECK + 1, 80, stair("dark_oak", "south", false));
            telescope(p, s * 6, DECK + 1);
            p.put(s * 6, DECK + 1, 85, PALE);
            p.put(s * 6, DECK + 2, 85, "flowering_azalea_leaves[persistent=true]");
        }
    }

    // ---- the dome

    private static double far(int x, int z) {
        return Math.hypot(x, z - DOME_Z);
    }

    private static boolean wall(double d) {
        return d > DOME_R - 0.75 && d <= DOME_RR;
    }

    /** The round tower under the dome: a tuff foot, pillars, two rows of windows, a copper cornice. */
    private static void drum(Put p) {
        for (int x = -10; x <= 10; x++) for (int z = DOME_Z - 9; z <= DOME_Z + 10; z++) {
            double d = far(x, z), a = Math.toDegrees(Math.atan2(x, DOME_Z - z)), k = Math.abs(a / 45 - Math.round(a / 45)) * 45;
            boolean hall = z <= HALL_Z1;
            if (d <= DOME_RR) {
                box(p, x, T + 1, z, x, DOME_Y - 1, z, "air");
                p.put(x, T, z, "polished_tuff");
                p.put(x, ROOF - 1, z, "dark_oak_planks");
                p.put(x, ROOF, z, "polished_tuff");
            }
            if (wall(d)) for (int y = T + 1; y < DOME_Y; y++) {
                boolean low = y >= T + 3 && y <= T + 5, high = y >= ROOF + 2 && y <= ROOF + 6;
                p.put(x, y, z, y <= T + 2 ? "tuff_bricks" : (low || high) && k < 9 ? high ? "light_blue_stained_glass" : "cyan_stained_glass" : y == ROOF ? "polished_tuff" : y == DOME_Y - 2 ? "red_concrete" : (low || high) && k < 14 ? WHITE : "calcite");
            }
            // what stands out of the wall: pillars between the windows, ledges
            if (d > DOME_RR && d <= DOME_R + 1.45) {
                boolean pillar = k > 17;
                for (int y = T + 1; y < DOME_Y; y++) {
                    if (hall && y < ROOF + 1) continue;
                    if (y == DOME_Y - 1) p.put(x, y, z, PALE);
                    else if (pillar) p.put(x, y, z, y <= T + 2 ? "polished_tuff" : y == ROOF || y == DOME_Y - 2 || y == ROOF + 1 ? "chiseled_quartz_block" : "quartz_pillar[axis=y]");
                    else if (y == T + 1) p.put(x, y, z, "tuff_bricks");
                    else if (y == ROOF && !hall) p.put(x, y, z, "polished_tuff_slab[type=top]");
                }
                p.put(x, DOME_Y, z, PALE + "_slab[type=bottom]");
            }
        }
        // the door from the roof
        for (int x = -1; x <= 1; x++) for (int y = ROOF + 1; y <= ROOF + 3; y++) for (int z = 90; z <= 92; z++) p.put(x, y, z, "air");
        for (int s : new int[]{-1, 1}) {
            for (int y = ROOF + 1; y <= ROOF + 3; y++) p.put(s * 2, y, 90, "quartz_pillar[axis=y]");
            p.put(s, ROOF + 3, 91, stair(WHITE, out(s), true));
            p.put(s * 2, ROOF + 4, 90, "chiseled_quartz_block");
            p.put(s, ROOF + 4, 90, COPPER);
        }
        p.put(0, ROOF + 4, 90, "waxed_copper_bulb[lit=true]");
        box(p, -1, ROOF, 90, 1, ROOF, 92, "red_concrete");
        box(p, 0, ROOF, 90, 0, ROOF, 92, WHITE);
    }

    /** The dome: a copper shell with ribs, dark inside with stars, a slit to the north. */
    private static void dome(Put p) {
        for (int x = -9; x <= 9; x++) for (int z = DOME_Z - 9; z <= DOME_Z + 9; z++) {
            double d = far(x, z);
            if (d > DOME_RR) continue;
            double h = Math.sqrt(DOME_RR * DOME_RR - d * d), in = d < DOME_RR - 1.9 ? Math.sqrt((DOME_RR - 1.9) * (DOME_RR - 1.9) - d * d) : 0;
            int top = (int) Math.floor(h - 0.25);
            boolean slit = Math.abs(x) <= 2 && z <= DOME_Z + 1;
            double a = Math.toDegrees(Math.atan2(x, DOME_Z - z)), k = Math.abs(a / 45 - Math.round(a / 45)) * 45;
            boolean rib = d > 2 && k * Math.PI / 180 * d < 0.55 || d > 2 && Math.abs(x) == 3 && z <= DOME_Z + 2;
            for (int y = 0; y <= top; y++) {
                if (y < in - 0.3) { p.put(x, DOME_Y + y, z, "air"); continue; }
                boolean inner = Math.hypot(d, y) < DOME_RR - 1;
                if (slit && y > 0) { p.put(x, DOME_Y + y, z, y == top ? "barrier" : "air"); continue; }
                p.put(x, DOME_Y + y, z, inner ? (x * 7 + z * 11 + y * 5) % 13 == 0 ? "sea_lantern" : "blue_concrete" : Math.abs(x) == 3 && z <= DOME_Z + 2 ? COPPER : rib ? "waxed_exposed_cut_copper" : GREEN);
            }
            if (!slit && h - 0.25 - top >= 0.5) p.put(x, DOME_Y + top + 1, z, (Math.abs(x) == 3 && z <= DOME_Z + 2 ? COPPER : rib ? "waxed_exposed_cut_copper" : GREEN) + "_slab[type=bottom]");
        }
        // the mast
        p.put(0, DOME_Y + 9, DOME_Z + 2, "end_rod[facing=up]");
    }

    /** The observatory: a star chart on the floor, a desk, books, a globe. */
    private static void room(Put p) {
        for (int x = -8; x <= 8; x++) for (int z = DOME_Z - 7; z <= DOME_Z + 8; z++) {
            double d = far(x, z);
            if (wall(d) || d > DOME_R) continue;
            int dx = Math.abs(x), dz = Math.abs(z - DOME_Z);
            p.put(x, ROOF, z, d > 6.2 ? "dark_oak_planks" : d > 5.2 ? COPPER : dx == 0 || dz == 0 ? WHITE : dx == dz ? "gold_block" : (x * 5 + z * 3) % 7 == 0 ? "sea_lantern" : "blue_concrete");
            double a = Math.toDegrees(Math.atan2(x, DOME_Z - z)), k = Math.abs(a / 45 - Math.round(a / 45)) * 45;
            if (d <= 6.2 || z < DOME_Z && dx < 3) continue;
            if (k > 13) {
                box(p, x, ROOF + 1, z, x, ROOF + 3, z, "bookshelf");
                p.put(x, ROOF + 4, z, k > 19 ? "waxed_copper_lantern[hanging=false]" : "dark_oak_slab[type=bottom]");
            } else if (z < DOME_Z + 6) {
                p.put(x, ROOF + 1, z, "spruce_slab[type=top]");
                if (k < 5) p.put(x, ROOF + 2, z, x < 0 ? "potted_fern" : "white_candle[candles=3,lit=true]");
            }
        }
        // the control desk at the south window, a chair, the eyepiece over it
        for (int x = -2; x <= 2; x++) {
            p.put(x, ROOF + 1, DOME_Z + 6, Math.abs(x) == 2 ? "waxed_copper_bulb[lit=true]" : stair("polished_tuff", "south", false));
            p.put(x, ROOF + 1, DOME_Z + 7, "gray_concrete");
            p.put(x, ROOF + 2, DOME_Z + 7, x == 0 ? "lime_stained_glass" : (x & 1) == 0 ? "lever[face=floor,facing=north,powered=false]" : "black_concrete");
        }
        p.put(-2, ROOF + 2, DOME_Z + 6, "stone_button[face=floor,facing=north]");
        // the globe and a table with charts
        p.put(4, ROOF + 1, DOME_Z + 3, "polished_tuff_wall[up=true]");
        p.put(4, ROOF + 2, DOME_Z + 3, "waxed_oxidized_copper");
        p.put(-4, ROOF + 1, DOME_Z + 3, "cartography_table");
        p.put(-4, ROOF + 2, DOME_Z + 3, "light_blue_carpet");
        p.put(-4, ROOF + 1, DOME_Z + 2, stair("dark_oak", "north", false));
    }

    /** The hall of records below, open to the garden: four dark boards in copper frames (see RECORDS), a small pendulum. */
    private static void records(Put p) {
        for (int x = -8; x <= 8; x++) for (int z = DOME_Z - 8; z <= DOME_Z + 8; z++) {
            double d = far(x, z);
            if (wall(d) || d > DOME_R) continue;
            int dx = Math.abs(x), dz = Math.abs(z - DOME_Z);
            p.put(x, T, z, d > 5.2 ? "spruce_planks" : d > 4.2 ? COPPER : dx == 0 || dz == 0 ? "red_concrete" : dx == dz ? WHITE : "polished_tuff");
            // the boards: two at the back, one at each side; solid behind them
            boolean back = z <= 94, side = dx >= 6;
            if (back || side) {
                boolean board = z == 94 ? dx >= 1 && dx <= 4 : dx == 6 && z >= 97 && z <= 101;
                for (int y = T + 1; y <= ROOF - 1; y++) p.put(x, y, z, board && y > T + 1 && y < ROOF - 1 ? "gray_concrete" : z == 94 && dx <= 5 || dx == 6 && z >= 96 && z <= 102 ? COPPER : "tuff_bricks");
            } else if (d > 6.2 && z > DOME_Z + 3 && dx > 2) p.put(x, T + 1, z, stair("dark_oak", "south", false));
        }
        for (int s : new int[]{-1, 1}) {
            for (int a = 2; a <= 3; a++) p.put(s * a, ROOF - 1, 96, "sea_lantern");
            for (int z = 98; z <= 100; z += 2) p.put(s * 4, ROOF - 1, z, "sea_lantern");
            p.put(s * 3, ROOF - 1, 103, "sea_lantern");
        }
        p.put(0, T + 6, DOME_Z, "waxed_copper_chain[axis=y]");
        p.put(0, T + 5, DOME_Z, "waxed_copper_bulb[lit=true]");
        porch(p);
    }

    /** The way in from the garden: a paved path to a porch with a copper gable. */
    private static void porch(Put p) {
        for (int z = DOME_Z + 7; z <= DOME_Z + 12; z++) for (int x = -2; x <= 2; x++) {
            if (z >= DOME_Z + 9) for (int y = T + 1; y <= T + 4; y++) p.put(x, y, z, "air");
            if (Math.abs(x) < 2 || z >= DOME_Z + 9) p.put(x, T, z, Math.abs(x) == 2 ? COPPER : x == 0 ? "red_concrete" : "polished_tuff");
            if (Math.abs(x) < 2) box(p, x, T + 1, z, x, T + 4, z, "air");
        }
        for (int z = DOME_Z + 9; z <= DOME_Z + 11; z++) {
            for (int x = -3; x <= 3; x++) for (int y = T + 5; y <= T + 7; y++) if (Math.abs(x) <= T + 9 - y && Math.abs(x) <= 3)
                p.put(x, y, z, z == DOME_Z + 11 ? y == T + 5 && Math.abs(x) < 3 ? "gray_concrete" : WHITE : y == T + 5 ? "spruce_planks" : WHITE);
            for (int s : new int[]{-1, 1}) for (int i = 0; i < 3; i++) p.put(s * (4 - i), T + 5 + i, z, stair(GREEN, in(s), false));
            box(p, -1, T + 7, z, 1, T + 7, z, WHITE);
            box(p, -1, T + 8, z, 1, T + 8, z, GREEN + "_slab[type=bottom]");
        }
        for (int s : new int[]{-1, 1}) for (int z : new int[]{DOME_Z + 9, DOME_Z + 11}) {
            p.put(s * 3, T + 1, z, "polished_tuff");
            box(p, s * 3, T + 2, z, s * 3, T + 4, z, "quartz_pillar[axis=y]");
            p.put(s * 2, T + 4, z, stair(WHITE, out(s), true));
        }
        p.put(0, T + 6, DOME_Z + 11, "waxed_copper_bulb[lit=true]");
        p.put(0, T + 5, DOME_Z + 10, "sea_lantern");
    }

    /** The telescope: a fork in the room, a tube through the slit, high over the hall. */
    private static void telescope(Put p) {
        double uy = 0.64, uz = -0.768, py = DOME_Y + 0.2, pz = DOME_Z + 0.3;
        for (int x = -3; x <= 3; x++) for (int y = ROOF + 1; y <= Y1; y++) for (int z = DOME_Z - 16; z <= DOME_Z + 6; z++) {
            double s = (y - py) * uy + (z - pz) * uz, v = Math.hypot(y - py - s * uy, z - pz - s * uz), off = Math.max(Math.abs(x), v);
            if (s < -5.4 || s > 12.2) continue;
            boolean mouth = s > 10.2;
            if (off > (mouth ? 2.1 : s < -3.6 ? 0.7 : 1.45) || mouth && Math.abs(x) + v > 3.2) continue;
            p.put(x, y, z, s > 11.2 && off < 1.3 ? "light_blue_stained_glass" : mouth ? "waxed_copper_block" : s < -3.6 ? "gray_concrete" : Math.abs(s - 2) < 0.6 || Math.abs(s - 7) < 0.6 || s < -2.4 ? "waxed_copper_block" : "white_concrete");
        }
        for (int s : new int[]{-1, 1}) {
            box(p, s * 3, ROOF + 1, DOME_Z, s * 3, DOME_Y, DOME_Z, "polished_tuff");
            p.put(s * 3, ROOF + 1, DOME_Z + 1, stair("polished_tuff", "north", false));
            p.put(s * 3, ROOF + 1, DOME_Z - 1, stair("polished_tuff", "south", false));
            p.put(s * 3, DOME_Y + 1, DOME_Z, COPPER);
            box(p, s * 2, DOME_Y, DOME_Z, s * 2, DOME_Y + 1, DOME_Z, COPPER);
        }
    }

    // ---- instruments on the roof

    /** A weather box in the west, solar panels in the east, and the hidden lights of the whole building. */
    private static void instruments(Put p) {
        p.put(-17, ROOF + 1, 88, "polished_tuff_wall[up=true]");
        p.put(-17, ROOF + 2, 88, WHITE);
        p.put(-17, ROOF + 3, 88, PALE + "_slab[type=bottom]");
        p.put(-17, ROOF + 2, 87, "birch_trapdoor[facing=north,half=bottom,open=true]");
        p.put(-17, ROOF + 2, 89, "birch_trapdoor[facing=south,half=bottom,open=true]");
        p.put(-18, ROOF + 2, 88, "birch_trapdoor[facing=west,half=bottom,open=true]");
        p.put(-16, ROOF + 2, 88, "birch_trapdoor[facing=east,half=bottom,open=true]");
        for (int x = 16; x <= 18; x++) for (int z = 87; z <= 88; z++) {
            p.put(x, ROOF + 1, z, z == 88 ? WHITE : WHITE + "_slab[type=bottom]");
            if (z == 88) p.put(x, ROOF + 2, z, "daylight_detector[inverted=false]");
        }
        // lamps nobody sees
        p.put(0, DECK + 3, 79, "light[level=14]");
        for (int s : new int[]{-1, 1}) for (int a : new int[]{10, 16}) for (int z : new int[]{80, 88}) p.put(s * a, ROOF + 3, z == 80 ? 81 : 90, "light[level=14]");
        for (int s : new int[]{-1, 1}) {
            p.put(s * 5, DECK + 3, 80, "light[level=15]");
            p.put(s * 3, T + 5, 81, "light[level=15]");
            p.put(s * 4, DECK + 3, 86, "light[level=15]");
            p.put(s * 9, ROOF + 3, 84, "light[level=14]");
            p.put(s * 6, T + 5, 85, "light[level=14]");
            for (int a : new int[]{6, 12, 17}) p.put(s * a, T + 4, 92, "light[level=14]");
            p.put(s * 21, T + 6, 81, "light[level=14]");
            p.put(s * 21, ROOF + 3, 87, "light[level=15]");
            p.put(s * 3, ROOF + 3, 89, "light[level=14]");
            for (int x : new int[]{4, 10, 16}) p.put(s * x, T + 5, 77, "light[level=15]");
        }
    }
}
