package eu.theredline.core;

/**
 * The bank on the square's north-east side: a white hall on a plinth with a flight of steps, a portico of six columns
 * under a gable with a gold coin, and a copper dome over the counter hall. Inside a marble floor, the counter with its
 * tellers and, behind glass in the middle, the vault door between stacks of gold. The trucks unload at the back, on the
 * boulevard. District-local; the middle is x 26.0.
 */
final class FactoryBank {
    private FactoryBank() {}

    /** The hall's walls (the steps and the columns stand in front of it, down to z 32). */
    static final int X1 = 14, X2 = 37, Z1 = 13, Z2 = 26;
    /** How high the floor lies over the square: players stand on it at Y + FLOOR + 1. */
    static final int FLOOR = 2;
    /** The walls' top row and the dome's middle. */
    private static final int TOP = 12, DOME_Z = 20;

    private static final String S = ",half=bottom,shape=straight]", U = ",half=top,shape=straight]";

    static void build(Tycoon.Build b) {
        plinth(b);
        walls(b);
        north(b);
        portico(b);
        roof(b);
        inside(b);
    }

    private static void plinth(Tycoon.Build b) {
        b.box(X1, 0, Z1, X2, 0, 32, "polished_andesite");
        b.box(X1, 1, Z1, X2, 1, 29, "stone_bricks");
        b.box(X1, 2, Z1, X2, 2, 29, "smooth_quartz");
        // the steps, as wide as the inner columns, between two blocks with lanterns
        b.box(18, 1, 30, 33, 1, 30, "smooth_quartz");
        b.box(18, 2, 30, 33, 2, 30, "smooth_quartz_stairs[facing=north" + S);
        b.box(18, 1, 31, 33, 1, 31, "smooth_quartz_stairs[facing=north" + S);
        for (int[] e : new int[][]{{X1, 17}, {34, X2}}) {
            b.box(e[0], 1, 30, e[1], 1, 31, "stone_bricks");
            b.box(e[0], 2, 30, e[1], 2, 31, "smooth_quartz");
            b.box(e[0] + 1, 2, 30, e[1] - 1, 2, 30, "grass_block").box(e[0] + 1, 3, 30, e[1] - 1, 3, 30, "flowering_azalea_leaves[persistent=true]");
        }
        for (int x : new int[]{17, 34}) {
            b.set(x, 3, 31, "chiseled_quartz_block").set(x, 4, 31, "lantern[hanging=false]");
        }
        // a red carpet up to the door
        for (int z = 27; z <= 29; z++) b.box(25, 2, z, 26, 2, z, "red_wool");
    }

    /** Side and front walls: pilasters, tall windows between them, a cornice. */
    private static void walls(Tycoon.Build b) {
        for (int x = X1; x <= X2; x++) for (int z = Z1; z <= Z2; z++) {
            boolean ex = x == X1 || x == X2, ez = z == Z1 || z == Z2;
            if (!ex && !ez) continue;
            boolean corner = ex && ez;
            // pilasters: along the sides every fourth block, on the fronts under the columns' axes
            boolean pil = corner || (ex ? (z - Z1) % 4 == 1 && z > Z1 + 1 || z == Z2 - 1 : x == 16 || x == 19 || x == 22 || x == 29 || x == 32 || x == 35);
            for (int y = 3; y <= TOP; y++) {
                String m;
                if (y == TOP) m = "smooth_quartz";
                else if (y == TOP - 1) m = "gold_block";
                else if (pil) m = y == 3 || y == TOP - 2 ? "chiseled_quartz_block" : "quartz_pillar[axis=y]";
                else if (y >= 5 && y <= 8) m = "glass_pane[" + (ex ? "north=true,south=true]" : "east=true,west=true]");
                else m = y == 9 ? "smooth_quartz" : "quartz_bricks";
                b.set(x, y, z, m);
            }
        }
        // the door: two storeys high, gold frame, a glazed top
        b.box(23, 3, Z2, 28, 8, Z2, "smooth_quartz");
        b.box(24, 3, Z2, 27, 7, Z2, "gold_block");
        b.box(24, 6, Z2, 27, 7, Z2, "yellow_stained_glass");
        b.box(24, 3, Z2, 27, 5, Z2, "air");
        b.set(23, 5, Z2 + 1, "lantern[hanging=true]").set(23, 6, Z2 + 1, "chiseled_quartz_block").set(28, 5, Z2 + 1, "lantern[hanging=true]").set(28, 6, Z2 + 1, "chiseled_quartz_block");
        // the cornice round the hall
        for (int x = X1 - 1; x <= X2 + 1; x++) for (int z = Z1 - 1; z <= Z2; z++) {
            if (x >= X1 && x <= X2 && z >= Z1) continue;
            String face = z == Z1 - 1 && x >= X1 && x <= X2 ? "south" : x < X1 ? "east" : "west";
            b.set(x, TOP, z, "smooth_quartz_stairs[facing=" + face + U);
        }
    }

    /** The back on the boulevard: the truck dock with its shutter, the BANK sign read from the factories. */
    private static void north(Tycoon.Build b) {
        b.box(23, 1, Z1, 28, 6, Z1, "smooth_quartz");
        b.box(24, 1, Z1, 27, 4, Z1, "rf_shutter");
        b.box(23, 1, Z1, 23, 5, Z1, "rf_hazard").box(28, 1, Z1, 28, 5, Z1, "rf_hazard").box(24, 5, Z1, 27, 5, Z1, "rf_hazard");
        for (int i = 0; i < 16; i++) b.set(29 - i % 8, 8 - i / 8, Z1, "rf_bsignn_" + i);
        b.box(22, 9, Z1, 29, 9, Z1, "gold_block").box(22, 6, Z1, 29, 6, Z1, "gold_block");
        b.set(21, 5, Z1 - 1, "lantern[hanging=true]").set(21, 6, Z1 - 1, "chiseled_quartz_block").set(30, 5, Z1 - 1, "lantern[hanging=true]").set(30, 6, Z1 - 1, "chiseled_quartz_block");
        b.box(23, 0, 11, 28, 0, 12, "rf_hazard");
    }

    /** Six columns, the beam with the BANK sign, the gable with a stepped edge. The gold coin in it is a model. */
    private static void portico(Tycoon.Build b) {
        for (int x : new int[]{16, 19, 22, 29, 32, 35}) {
            b.set(x, 3, 29, "chiseled_quartz_block").box(x, 4, 29, x, 8, 29, "quartz_pillar[axis=y]").set(x, 9, 29, "chiseled_quartz_block");
        }
        b.box(X1, 10, 27, X2, TOP, 29, "smooth_quartz");
        b.box(X1, TOP, 29, X2, TOP, 29, "gold_block");
        for (int i = 0; i < 16; i++) b.set(22 + i % 8, 11 - i / 8, 29, "rf_bsign_" + i);
        b.box(X1 - 1, TOP, 30, X2 + 1, TOP, 30, "smooth_quartz_slab[type=top]");
        // lamps in the portico's ceiling
        for (int x : new int[]{17, 21, 30, 34}) b.set(x, 9, 28, "lantern[hanging=true]");
        b.box(25, 9, 28, 26, 9, 28, "light[level=15]");
        // the gable: half a block up for every block inwards
        for (int k = 0; k < 6; k++) {
            int x1 = X1 + 2 * k, x2 = X2 - 2 * k, y = TOP + 1 + k;
            b.box(x1 + 2, y, 28, x2 - 2, y, 28, "quartz_bricks");
            for (int z = 25; z <= 29; z++) {
                b.set(x1, y, z, "smooth_quartz_slab[type=bottom]").set(x2, y, z, "smooth_quartz_slab[type=bottom]");
                if (x1 + 1 < x2) b.set(x1 + 1, y, z, "smooth_quartz").set(x2 - 1, y, z, "smooth_quartz");
            }
            if (k > 0) for (int z = 25; z <= 27; z++) b.box(x1, y - 1, z, x2, y - 1, z, "smooth_quartz");
        }
        b.set(25, TOP + 7, 29, "gold_block").set(26, TOP + 7, 29, "gold_block");
    }

    /** A flat roof behind a balustrade, the dome on its drum, a lantern and a golden tip on top. */
    private static void roof(Tycoon.Build b) {
        for (int x = X1; x <= X2; x++) for (int z = Z1; z <= 24; z++) {
            double q = Math.hypot(x + 0.5 - 26, z + 0.5 - DOME_Z);
            if (q > 4.6) b.set(x, TOP, z, "smooth_quartz");
            boolean edge = x == X1 || x == X2 || z == Z1;
            if (edge) b.set(x, TOP + 1, z, (x + z) % 4 == 0 || (x == X1 || x == X2) && z == Z1 ? "chiseled_quartz_block" : "polished_diorite_slab[type=bottom]");
            // the drum: windows in it light the hall
            if (q <= 6.1 && q > 5) for (int y = TOP + 1; y <= TOP + 2; y++) b.set(x, y, z, y == TOP + 2 || (x + z) % 3 == 0 ? "smooth_quartz" : "yellow_stained_glass");
        }
        for (int x = 20; x <= 31; x++) for (int z = 14; z <= 25; z++) for (int y = 0; y <= 6; y++) {
            double q = Math.sqrt(Math.pow(x + 0.5 - 26, 2) + Math.pow(z + 0.5 - DOME_Z, 2) + y * y * 1.05);
            if (q <= 6.1 && q > 5) {
                double an = Math.toDegrees(Math.atan2(z + 0.5 - DOME_Z, x + 0.5 - 26));
                b.set(x, TOP + 3 + y, z, Math.abs(((an + 382.5) % 45) - 22.5) < 6 && y < 5 ? "waxed_weathered_cut_copper" : "waxed_oxidized_cut_copper");
            }
        }
        b.box(25, TOP + 8, 19, 26, TOP + 8, 20, "gold_block");
        b.box(25, TOP + 9, 19, 26, TOP + 9, 20, "yellow_stained_glass").box(25, TOP + 10, 19, 26, TOP + 10, 20, "smooth_quartz_slab[type=bottom]");
    }

    private static void inside(Tycoon.Build b) {
        int y = FLOOR + 1;
        // marble in squares with a dark border, a red carpet to the counter
        for (int x = X1 + 1; x < X2; x++) for (int z = Z1 + 1; z < Z2; z++) {
            boolean rim = x == X1 + 1 || x == X2 - 1 || z == Z2 - 1;
            b.set(x, FLOOR, z, z <= 18 ? "polished_deepslate" : rim ? "polished_blackstone" : x == 25 || x == 26 ? "red_wool" : Math.floorMod(x / 2 + z / 2, 2) == 0 ? "smooth_quartz" : "polished_diorite");
        }
        b.box(25, FLOOR, Z2, 26, FLOOR, Z2, "red_wool");
        int[] pad = FactoryLogistics.BANK_PAD;
        b.box(pad[0], FLOOR, pad[1], pad[0] + 1, FLOOR, pad[1] + 1, "rf_pad_collect");
        // four columns carry the dome
        for (int x : new int[]{20, 31}) for (int z : new int[]{16, 24}) {
            b.set(x, y, z, "chiseled_quartz_block").box(x, y + 1, z, x, TOP - 2, z, "quartz_pillar[axis=y]").set(x, TOP - 1, z, "chiseled_quartz_block");
        }
        // the counter: left and right with glass and three windows each, in the middle glass before the vault
        for (int x = X1 + 1; x < X2; x++) {
            boolean mid = x >= 23 && x <= 28;
            if (mid) {
                b.box(x, y, 19, x, y + 3, 19, x == 23 || x == 28 ? "gold_block" : "glass_pane[east=true,west=true]");
                b.set(x, y + 4, 19, "gold_block");
                continue;
            }
            boolean window = x == 17 || x == 21 || x == 30 || x == 34;
            b.set(x, y, 19, "dark_oak_planks").set(x, y, 20, "dark_oak_stairs[facing=north" + U);
            b.set(x, y + 1, 19, window ? "dark_oak_slab[type=bottom]" : "glass_pane[east=true,west=true]");
            b.set(x, y + 2, 19, window ? "air" : "glass_pane[east=true,west=true]");
            b.set(x, y + 3, 19, "dark_oak_planks");
            if (window) b.set(x, y + 4, 19, "lantern[hanging=false]");
        }
        // the vault: a steel wall, the round door is a model; gold and cash boxes on both sides
        b.box(22, y, 14, 29, y + 5, 14, "rf_vault_wall");
        b.box(23, y, 14, 23, y + 2, 15, "gold_block").set(23, y, 16, "gold_block").set(23, y + 3, 14, "gold_block");
        b.box(28, y, 14, 28, y + 2, 15, "gold_block").set(28, y, 16, "gold_block").set(28, y + 3, 14, "gold_block");
        b.box(22, y, 15, 22, y + 3, 18, "rf_vault_wall").box(29, y, 15, 29, y + 3, 18, "rf_vault_wall");
        b.box(24, y + 4, 17, 27, y + 4, 17, "light[level=15]").box(23, y + 5, 15, 28, y + 5, 18, "gold_block").box(24, y + 5, 16, 27, y + 5, 17, "sea_lantern");
        // the clerks' side: filing cabinets
        for (int x : new int[]{15, 16, 35, 36}) b.box(x, y, 14, x, y + 2, 14, "chiseled_bookshelf[facing=south,slot_0_occupied=true,slot_1_occupied=true,slot_2_occupied=true,slot_3_occupied=true,slot_4_occupied=true,slot_5_occupied=true]");
        // waiting: sofas along the walls, plants, a round desk with forms
        b.box(15, y, 22, 15, y, 24, "red_wool_stairs[facing=west" + S).box(36, y, 22, 36, y, 24, "red_wool_stairs[facing=east" + S);
        for (int x : new int[]{15, 36}) b.set(x, y, 25, "potted_flowering_azalea_bush").set(x, y, 21, "potted_flowering_azalea_bush");
        // ropes along the carpet: posts, so the way to the pad reads as a queue
        for (int x : new int[]{23, 28}) for (int z : new int[]{21, 23}) b.set(x, y, z, "end_rod[facing=up]");
        // light: a chandelier under the dome, lanterns at the walls
        b.box(25, TOP + 2, 19, 25, TOP + 7, 19, "iron_chain[axis=y]").box(26, TOP + 2, 20, 26, TOP + 7, 20, "iron_chain[axis=y]");
        b.box(24, TOP + 1, 18, 27, TOP + 1, 21, "copper_grate");
        for (int x : new int[]{24, 27}) for (int z : new int[]{18, 21}) b.set(x, TOP, z, "lantern[hanging=true]");
        b.box(25, TOP, 19, 26, TOP, 20, "sea_lantern");
        for (int x : new int[]{17, 34}) for (int z : new int[]{16, 23}) b.set(x, TOP - 1, z, "iron_chain[axis=y]").set(x, TOP - 2, z, "lantern[hanging=true]");
        b.box(18, y + 5, 22, 18, y + 5, 22, "light[level=14]").box(33, y + 5, 22, 33, y + 5, 22, "light[level=14]");
    }
}
