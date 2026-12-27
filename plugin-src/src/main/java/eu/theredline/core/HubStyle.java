package eu.theredline.core;

import static eu.theredline.core.HubArt.slab;
import static eu.theredline.core.HubArt.slabTop;
import static eu.theredline.core.HubArt.stairs;
import static eu.theredline.core.HubArt.under;

/**
 * The palette of the lobby in one place: a sunlit town of cream walls framed in ivory stone, under red tiled roofs and
 * verdigris copper caps, on sandstone paving with one red line. Every block is named by its role, so a tone is changed
 * once, here. A name ending in _CUT is the material of stairs and slabs ("smooth_quartz" makes smooth_quartz_stairs).
 * Knows nothing of the server.
 */
final class HubStyle {
    private HubStyle() {}

    // ---------------------------------------------------------------- walls

    /** The foot of every building (two rows at most, one on small ones) and kerbs. */
    static final String PLINTH = "polished_tuff", PLINTH_CUT = "polished_tuff", PLINTH_WALL = "polished_tuff_wall";
    /** Ivory stone, everything that frames: corners (TRIM_BRICK), courses, cornices, surrounds (TRIM), capitals (CAP), columns. */
    static final String TRIM = "smooth_quartz", TRIM_CUT = "smooth_quartz", TRIM_BRICK = "quartz_bricks", CAP = "chiseled_quartz_block", PILLAR = "quartz_pillar[axis=y]", PILLAR_X = "quartz_pillar[axis=x]", PILLAR_Z = "quartz_pillar[axis=z]";
    /** The thin red course between storeys. */
    static final String COURSE = "polished_cinnabar", COURSE_CUT = "polished_cinnabar", COURSE_CARVED = "chiseled_cinnabar";
    /** Balustrades and railings in ivory: there is no quartz wall, diorite is the nearest. */
    static final String RAIL = "diorite_wall";

    /** The field of a wall that runs from y0 to y1: warm cream, washed out by the sun in its top quarter, the border frayed. */
    static String wall(int x, int y, int z, int y0, int y1) {
        double h = Math.max(1, y1 - y0), t = (y - y0) / h;
        return t + (fray(x, y, z) - 0.5) * Math.min(0.3, 4 / h) > 0.74 ? "calcite" : "mushroom_stem";
    }

    /** The same for the inside of rooms and the back of niches: calm and light. */
    static String inside(int x, int y, int z, int y0) {
        return y - y0 < 2 ? "smooth_sandstone" : "smooth_quartz";
    }

    /** 0..1 by place, for the frayed border between two materials (never for the field itself). */
    static double fray(int x, int y, int z) {
        return PkCanvas.hash3(x, y, z, 77) * 0.4 + PkCanvas.fbm((x + z) / 3.5, y / 3.0, 78, 2) * 0.6;
    }

    // ---------------------------------------------------------------- roofs

    /** Material of a row of tiles from the eaves (0) to the ridge (rows - 1): burnt at the bottom, sun-bleached on top. */
    static String roof(int row, int rows) {
        double t = row / (double) Math.max(1, rows - 1);
        return t < 0.13 ? "mangrove" : t < 0.6 ? "cinnabar_brick" : "polished_cinnabar";
    }

    /** One tile row's stairs, its full block and its slab. */
    static String roofStairs(int row, int rows, String facing) {
        return stairs(roof(row, rows), facing);
    }

    static String roofFull(int row, int rows) {
        return full(roof(row, rows));
    }

    static String roofSlab(int row, int rows) {
        return slab(roof(row, rows));
    }

    /** The full block of a stairs or slab material. */
    static String full(String cut) {
        if (cut.equals("mangrove") || cut.equals("dark_oak") || cut.equals("spruce") || cut.equals("poplar")) return cut + "_planks";
        return cut.endsWith("_brick") ? cut + "s" : cut;
    }

    /** Spires, domes and small caps: the green answer to all the red. OLD is for a few streaks near the foot. */
    static final String DOME = "waxed_oxidized_cut_copper", DOME_CUT = "waxed_oxidized_cut_copper", DOME_OLD = "waxed_weathered_cut_copper", DOME_OLD_CUT = "waxed_weathered_cut_copper", DOME_RIB = "waxed_oxidized_copper";
    /** Ribs and foot rows of a dome or spire: the k-th row of n. */
    static String dome(int x, int k, int z, int n) {
        return k < n * 0.3 && fray(x, k, z) > 0.62 - k * 0.05 ? DOME_OLD : DOME;
    }

    static final String RIDGE_CUT = "smooth_quartz", FINIAL = "gold_block", FINIAL_ROD = "waxed_lightning_rod[facing=up]";

    // ---------------------------------------------------------------- timber, glass, light

    static final String BEAM_X = "stripped_dark_oak_log[axis=x]", BEAM_Y = "stripped_dark_oak_log[axis=y]", BEAM_Z = "stripped_dark_oak_log[axis=z]", BEAM_CUT = "dark_oak";
    static final String CEILING = "spruce_planks", FLOOR = "spruce_planks", POST = "dark_oak_fence", POST_LIGHT = "spruce_fence";
    /** What white lettering and the banners hang on: calm and dark enough to read. Frame it in TRIM with COURSE_CARVED corners. */
    static final String PANEL = "dark_oak_planks", PANEL_CUT = "dark_oak";
    /** Lit windows: a warm yellow pane, the light one block behind it. */
    static final String GLASS = "yellow_stained_glass", GLASS_PANE = "yellow_stained_glass_pane", GLASS_BACK = "ochre_froglight[axis=y]", MULLION = "dark_oak_fence";
    static final String GLOW = "shroomlight", LIGHT = "light[level=15]", LAMP = "lantern", LAMP_HANGING = "lantern[hanging=true]", CHAIN = "iron_chain[axis=y]";
    /** Light let into the ground or a wall. */
    static final String LAMP_FLUSH = "waxed_copper_bulb[lit=true]";
    /** Foot, shaft, arms and cap of a street lamp. */
    static final String LAMP_FOOT = PLINTH, LAMP_SHAFT = "dark_oak_fence", LAMP_HEAD = BEAM_Y, LAMP_ARM = slabTop("dark_oak"), LAMP_CAP = slab(DOME_CUT);

    // ---------------------------------------------------------------- the ground

    /** The red line everything is reached by, always edged in ivory on both sides; LINE_NODE where lines meet or end. */
    static final String LINE = "red_concrete", LINE_CUT = "red_concrete", LINE_EDGE = "smooth_quartz", LINE_NODE = LAMP_FLUSH, KERB = PLINTH, UNDER = "sandstone";

    /** The plaza: slabs of 4 x 4 in two close sandy tones, thin joints, a red stud in every crossing. */
    static String paving(int x, int z) {
        int gx = Math.floorMod(x + 2, 5), gz = Math.floorMod(z + 2, 5);
        if (gx == 0 && gz == 0) return "polished_cinnabar";
        if (gx == 0 || gz == 0) return "sandstone";
        return (Math.floorDiv(x + 2, 5) + Math.floorDiv(z + 2, 5) & 1) == 0 ? "smooth_sandstone" : "cut_sandstone";
    }

    /** The great round inlay by distance from its middle (radius 10.4): copper, ivory, the red ring, an ivory field. */
    static String medallion(double d) {
        return d > 9.4 ? DOME : d > 7.4 ? "smooth_quartz" : d > 6.4 ? LINE : "smooth_quartz";
    }

    /** The letter in it and the shade on its lower right side. */
    static final String MARK = "red_concrete", MARK_SHADE = "stripped_poplar_wood";

    /** Garden paths. */
    static String path(int x, int y, int z) {
        return HubArt.patch(x, y, z, 3, 142, "dirt_path", "dirt_path", "gravel", "dirt_path", "packed_mud");
    }

    /** Stone rings of beds and basins, benches. */
    static final String BED_CUT = "smooth_quartz", BENCH_CUT = "spruce", SOIL = "grass_block";

    // ---------------------------------------------------------------- the gate

    /** Upper field ivory with red letters, lower field red with ivory letters, gold studs between. */
    static final String LETTER_1 = "red_concrete", FIELD_1 = "smooth_quartz", LETTER_2 = "smooth_quartz", FIELD_2 = "cinnabar_bricks", STUD = "gold_block";

    // ---------------------------------------------------------------- the stalls

    /** The awning's two stripes, west shops first, then the community: jewel tones, always beside white. */
    static final String[][] AWNING = {{"red_wool", "white_wool"}, {"orange_wool", "white_wool"}, {"purple_wool", "white_wool"}, {"cyan_wool", "white_wool"},
            {"yellow_wool", "white_wool"}, {"lime_wool", "white_wool"}, {"magenta_wool", "white_wool"}, {"blue_wool", "white_wool"}};

    // ---------------------------------------------------------------- the island

    /** The rock under the grass, d below it, y absolute: warm beds of stone, grey only at the very tips. */
    static String rock(int x, int y, int z, int top) {
        double w = y + (PkCanvas.fbm(x * 0.05, z * 0.05, 990, 2) - 0.5) * 10;
        int band = Math.floorMod((int) Math.floor(w), 17);
        if (y < 72) return HubArt.patch(x, y, z, 7, 11, "tuff", "andesite", "stone");
        if (band < 2) return "terracotta";
        if (band == 2) return "granite";
        if (band > 8 && band < 11) return "smooth_sandstone";
        return HubArt.patch(x, y, z, 7, 12, "stone", "andesite", "stone");
    }

    static final String[] BOULDER = {"stone", "andesite", "mossy_cobblestone"};

    // ---------------------------------------------------------------- green

    /** Leaves round the buildings are green, so the red roofs stand out; autumn colours come in towards the shore. */
    static final String LEAF_TREE = "oak_leaves[persistent=true]", LEAF_HEDGE = "azalea_leaves[persistent=true]", LEAF_BLOOM = "flowering_azalea_leaves[persistent=true]", LEAF_BRAND = "red_poplar_leaves[persistent=true]";
    static final String TRUNK = "poplar_log";
    static final String[] LEAF_AUTUMN = {"orange_poplar_leaves[persistent=true]", "yellow_poplar_leaves[persistent=true]", "orange_poplar_leaves[persistent=true]", "red_poplar_leaves[persistent=true]"};
    static final String[] BED_FLOWERS = {"red_tulip", "white_tulip", "oxeye_daisy"};

    /** A cornice block hanging out of a wall, seen from the side it sticks out to. */
    static String bracket(String toWall) {
        return under(TRIM_CUT, toWall);
    }
}
