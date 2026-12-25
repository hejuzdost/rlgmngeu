package eu.theredline.core.dis;

/**
 * The lobby of Katastrofy: a green island beside the map (south of it) with an observation post. Players arrive on a
 * covered terrace that juts out towards the map and see all of it from there; four stands under its roof are for skills,
 * gear, missions and orders; stairs go down to a garden and a round lookout tower stands behind. Plain Java (no server),
 * so that it can be drawn and checked from every side.
 */
final class DisLobby {
    interface Put {
        void put(int x, int y, int z, String block);
    }

    /** The middle of the island, how far the lobby reaches from it, its lowest and highest block. */
    static final int CZ = 86, R = 32, Y0 = DisMaps.Y + 2, Y1 = DisMaps.Y + 66;
    /** The grass of the island and the floor of the terrace. */
    static final int L = DisMaps.Y + 22, T = L + 6;
    /** The stands at the back of the terrace: what they are for, x; their block is at z = {@link #STAND_Z}. */
    static final String[] STANDS = {"skills", "gear", "missions", "order"};
    static final int[] STAND_X = {-11, -5, 5, 11};
    static final int STAND_Z = 81;
    private static final String[] STAND_BLOCK = {"enchanting_table", "smithing_table[]", "lectern[facing=north]", "tnt"}, STAND_COLOUR = {"purple", "lime", "yellow", "red"};
    private static final int FRONT = 59, BACK = 84, HALF = 17;

    private DisLobby() {}

    /** Which stand a block of the terrace belongs to, or -1. */
    static int stand(int x, int y, int z) {
        if (z != STAND_Z || y < T + 1 || y > T + 2) return -1;
        for (int i = 0; i < STANDS.length; i++) if (Math.abs(x - STAND_X[i]) <= 1) return i;
        return -1;
    }

    private static void box(Put p, int x1, int y1, int z1, int x2, int y2, int z2, String b) {
        for (int x = Math.min(x1, x2); x <= Math.max(x1, x2); x++) for (int y = Math.min(y1, y2); y <= Math.max(y1, y2); y++) for (int z = Math.min(z1, z2); z <= Math.max(z1, z2); z++) p.put(x, y, z, b);
    }

    /** A soft wave for the edge of the island and its underside. */
    private static double wave(double a) {
        return Math.sin(a * 3 + 1) * 1.1 + Math.sin(a * 7) * 0.6;
    }

    /** The terrace: straight sides, a rounded front. */
    private static boolean deck(int x, int z) {
        if (Math.abs(x) > HALF || z > BACK) return false;
        return z >= 70 || Math.pow(Math.abs(x) / (HALF + 0.4), 2.6) + Math.pow((70 - z) / (70 - FRONT + 0.4), 2.6) <= 1;
    }

    static void build(Put p) {
        island(p);
        terrace(p);
        tower(p, 0, 101);
        garden(p);
    }

    private static void island(Put p) {
        for (int x = -R; x <= R; x++) for (int z = CZ - R; z <= CZ + R; z++) {
            double dx = x / 28.0, dz = (z - 91) / 23.0, d = Math.hypot(dx, dz) * 25 + wave(Math.atan2(dz, dx));
            if (d > 25) continue;
            int deep = 2 + (int) ((25 - d) * 0.62 + Math.sin(x * 0.9) * Math.cos(z * 0.8) * 1.6);
            for (int k = 0; k <= Math.min(16, Math.max(1, deep)); k++) {
                String b = k == 0 ? "grass_block" : k <= 2 ? "dirt" : (x * 7 + z * 13 + k * 5 & 15) < 3 ? "andesite" : k > 10 ? "deepslate" : "stone";
                p.put(x, L - k, z, b);
            }
        }
    }

    private static void terrace(Put p) {
        for (int x = -HALF - 1; x <= HALF + 1; x++) for (int z = FRONT - 1; z <= BACK; z++) {
            if (!deck(x, z)) continue;
            boolean rim = !deck(x - 1, z) || !deck(x + 1, z) || !deck(x, z - 1) || z == BACK;
            boolean inner = !rim && (!deck(x - 2, z) || !deck(x + 2, z) || !deck(x, z - 2));
            // the whole front is glass on a few thin beams: the map is seen through the floor from where people arrive
            boolean front = z < 69;
            String floor = front ? Math.abs(x) == 9 || z == 68 ? "smooth_quartz" : "glass" : rim ? "smooth_quartz" : inner ? "polished_andesite" : Math.abs(x) <= 1 && z > 64 && z < 79 ? "red_concrete"
                    : x % 6 == 0 || z % 6 == 0 ? "dark_oak_planks" : "spruce_planks";
            p.put(x, T, z, floor);
            if (!front) p.put(x, T - 1, z, rim ? "red_concrete" : "smooth_stone");
            if (!rim || z == BACK) continue;
            // the ways down to the garden, at the back of both sides
            if (Math.abs(x) == HALF && z >= 77 && z <= 80) continue;
            p.put(x, T + 1, z, z < 70 ? "glass" : "light_blue_stained_glass");
            for (int k = 2; k <= 4; k++) p.put(x, T + k, z, "barrier");
        }
        // the struts under the part over the edge
        for (int x : new int[]{-9, 9}) for (int i = 0; i <= 9; i++) {
            p.put(x, T - 2 - i / 2 * 1, 62 + i, "polished_deepslate");
            p.put(x, T - 3 - i / 2 * 1, 62 + i, "polished_deepslate");
        }
        // the piers it stands on, the storey under it with windows to the garden
        for (int x = -15; x <= 15; x++) for (int z = 73; z <= BACK - 1; z++) {
            boolean edge = Math.abs(x) == 15 || z == 73 || z == BACK - 1;
            if (!edge) continue;
            boolean post = (Math.abs(x) == 15 ? z - 73 : x + 15) % 5 == 0;
            for (int y = L - 2; y <= T - 2; y++) p.put(x, y, z, post || y < L + 2 || y == T - 2 ? "smooth_quartz" : "light_blue_stained_glass");
        }
        // the back wall with the boards, the stands in front of it
        for (int x = -HALF; x <= HALF; x++) for (int k = 1; k <= 6; k++) {
            boolean post = Math.abs(x) == HALF || Math.abs(x) == 8 || x == 0 && false;
            p.put(x, T + k, BACK, post ? "red_concrete" : k == 1 || k == 6 ? "smooth_quartz" : "gray_concrete");
        }
        for (int i = 0; i < STANDS.length; i++) {
            int x = STAND_X[i];
            String c = STAND_COLOUR[i];
            for (int dx = -1; dx <= 1; dx++) {
                p.put(x + dx, T + 1, STAND_Z, dx == 0 ? "smooth_quartz" : c + "_concrete");
                p.put(x + dx, T + 5, BACK - 1, c + "_concrete");
            }
            p.put(x, T + 2, STAND_Z, STAND_BLOCK[i].replace("[]", ""));
            p.put(x, T + 6, BACK - 1, "sea_lantern");
        }
        // the roof over the back half on slim columns
        for (int x = -HALF - 1; x <= HALF + 1; x++) for (int z = 71; z <= BACK + 1; z++) {
            boolean rim = Math.abs(x) == HALF + 1 || z == 71 || z == BACK + 1;
            boolean light = !rim && Math.floorMod(x, 6) == 0 && (z == 75 || z == 80);
            p.put(x, T + 7, z, rim ? "red_concrete" : light ? "sea_lantern" : "smooth_quartz");
            p.put(x, T + 8, z, rim ? "smooth_quartz_slab[type=bottom]" : "smooth_stone_slab[type=bottom]");
        }
        for (int x : new int[]{-HALF, -6, 6, HALF}) for (int k = 1; k <= 6; k++) p.put(x, T + k, 72, "quartz_pillar");
        // benches to watch from, plants in the corners
        for (int s : new int[]{-1, 1}) {
            for (int x = 4; x <= 6; x++) p.put(s * x, T + 1, 70, "dark_oak_stairs[facing=south]");
            for (int x = 9; x <= 11; x++) p.put(s * x, T + 1, 70, "dark_oak_stairs[facing=south]");
            for (int z = 74; z <= 75; z++) p.put(s * 15, T + 1, z, "flowering_azalea");
            // the stairs down along the sides
            for (int i = 0; i < 6; i++) for (int z = 77; z <= 80; z++) {
                p.put(s * (HALF + 1 + i), T - i, z, "stone_brick_stairs[facing=" + (s > 0 ? "west" : "east") + "]");
                for (int y = T - i - 1; y > L; y--) p.put(s * (HALF + 1 + i), y, z, "stone_bricks");
            }
        }
    }

    /** The lookout: a round tower with winding steps, open at the top under a red roof. */
    private static void tower(Put p, int cx, int cz) {
        int top = L + 26;
        for (int y = L; y <= top; y++) for (int dx = -5; dx <= 5; dx++) for (int dz = -5; dz <= 5; dz++) {
            double d = Math.hypot(dx, dz);
            if (d > 4.5) continue;
            boolean floor = y == L || y == top;
            if (floor) p.put(cx + dx, y, cz + dz, "smooth_stone");
            else if (d > 3.5) {
                boolean door = dz < 0 && Math.abs(dx) <= 1 && y <= L + 3;
                boolean window = (y - L) % 8 >= 5 && (y - L) % 8 <= 6 && (dx == 0 || dz == 0);
                if (!door) p.put(cx + dx, y, cz + dz, window ? "glass" : (y - L) % 8 == 0 ? "red_concrete" : "white_concrete");
            }
        }
        for (int dx = -7; dx <= 7; dx++) for (int dz = -7; dz <= 7; dz++) {
            double d = Math.hypot(dx, dz);
            if (d > 4.5 && d <= 6.4) p.put(cx + dx, top, cz + dz, d > 5.4 ? "red_concrete" : "smooth_stone");
            if (d > 5.4 && d <= 6.4) {
                p.put(cx + dx, top + 1, cz + dz, "light_blue_stained_glass");
                for (int k = 2; k <= 3; k++) p.put(cx + dx, top + k, cz + dz, "barrier");
            }
        }
        // half a block a step, sixteen steps a turn
        for (int dx = -4; dx <= 4; dx++) for (int dz = -4; dz <= 4; dz++) {
            double d = Math.hypot(dx, dz);
            if (d > 3.5 || d < 0.5) continue;
            for (int k = DisMaps.slice(dx, dz, 16); ; k += 16) {
                double h = L + 1 + (k + 1) * 0.5;
                if (h > top + 1) break;
                boolean whole = h == Math.floor(h);
                int y = whole ? (int) h - 1 : (int) Math.floor(h);
                for (int v = 1; v <= 3; v++) if (y + v <= top) p.put(cx + dx, y + v, cz + dz, "air");
                p.put(cx + dx, y, cz + dz, "smooth_quartz_slab[type=" + (whole ? "top" : "bottom") + "]");
            }
        }
        for (int y = L + 1; y <= top; y++) p.put(cx, y, cz, (y - L) % 6 == 0 ? "sea_lantern" : "quartz_pillar");
        for (int[] c : new int[][]{{-4, -4}, {4, -4}, {-4, 4}, {4, 4}}) for (int k = 1; k <= 4; k++) p.put(cx + c[0], top + k, cz + c[1], "white_concrete");
        for (int k = 0; k <= 6; k++) for (int dx = -7; dx <= 7; dx++) for (int dz = -7; dz <= 7; dz++) {
            double d = Math.hypot(dx, dz), r = 6.6 - k;
            if (d <= r && d > r - 1.6) p.put(cx + dx, top + 5 + k, cz + dz, "red_concrete");
        }
        for (int k = 0; k < 4; k++) p.put(cx, top + 11 + k, cz, k == 3 ? "redstone_block" : "iron_bars");
    }

    private static void garden(Put p) {
        // a path from both stairs round to the tower
        for (int s : new int[]{-1, 1}) {
            for (int z = 76; z <= 91; z++) for (int x = 23; x <= 24; x++) if (z >= 77) path(p, s * (x - Math.max(0, z - 86) / 2), z);
            for (int x = 0; x <= 22; x++) for (int z = 91; z <= 93; z++) path(p, s * x, z);
        }
        for (int z = 91; z <= 96; z++) for (int x = -1; x <= 1; x++) path(p, x, z);
        // a pond on one side, a table on the other
        for (int dx = -5; dx <= 5; dx++) for (int dz = -4; dz <= 4; dz++) {
            double d = Math.hypot(dx / 1.25, dz);
            if (d <= 3.2) {
                p.put(-13 + dx, L, 99 + dz, "water");
                p.put(-13 + dx, L - 1, 99 + dz, "sand");
            } else if (d <= 4) p.put(-13 + dx, L, 99 + dz, (dx + dz) % 3 == 0 ? "mossy_cobblestone" : "cobblestone");
        }
        for (int[] l : new int[][]{{-14, 98}, {-12, 100}}) p.put(l[0], L + 1, l[1], "lily_pad");
        for (int[] c : new int[][]{{12, 98}, {16, 102}}) {
            p.put(c[0], L + 1, c[1], "spruce_fence");
            p.put(c[0], L + 2, c[1], "spruce_pressure_plate");
            p.put(c[0] - 1, L + 1, c[1], "spruce_stairs[facing=west]");
            p.put(c[0] + 1, L + 1, c[1], "spruce_stairs[facing=east]");
        }
        for (int[] t : new int[][]{{-22, 97}, {21, 98}, {-8, 107}, {9, 107}, {-23, 88 - 16 + 1}, {23, 73}}) tree(p, t[0], t[1]);
        for (int s : new int[]{-1, 1}) for (int[] c : new int[][]{{s * 7, 95}, {s * 19, 89}}) {
            for (int k = 1; k <= 3; k++) p.put(c[0], L + k, c[1], "polished_blackstone_wall");
            p.put(c[0], L + 4, c[1], "lantern[hanging=false]");
        }
        String[] plants = {"short_grass", "short_grass", "poppy", "dandelion", "oxeye_daisy", "cornflower", "azure_bluet"};
        for (int i = 0; i < 90; i++) {
            int x = (i * 37 + 11) % 47 - 23, z = 86 + (i * 53 + 7) % 23;
            if (Math.abs(x) < 7 && z > 90 || z <= 94 && Math.abs(x) < 26 && z >= 90 || Math.abs(x) >= 20 && z < 92 || Math.hypot(x + 13, z - 99) < 7 || Math.abs(x) <= 16 && z < 87 || Math.hypot(x / 28.0, (z - 91) / 23.0) > 0.88) continue;
            if (Math.hypot(x - 12, z - 98) < 2 || Math.hypot(x - 16, z - 102) < 2) continue;
            p.put(x, L + 1, z, plants[i % plants.length]);
        }
    }

    private static void path(Put p, int x, int z) {
        p.put(x, L, z, (x * 3 + z * 5 & 7) < 2 ? "gravel" : "dirt_path");
    }

    private static void tree(Put p, int x, int z) {
        for (int dx = -3; dx <= 3; dx++) for (int dz = -3; dz <= 3; dz++) for (int dy = 4; dy <= 8; dy++) {
            double d = Math.pow(dx / 3.2, 2) + Math.pow(dz / 3.2, 2) + Math.pow((dy - 5.8) / 2.4, 2);
            if (d <= 1 && !(d > 0.8 && (dx * 5 + dz * 3 + dy & 3) == 0)) p.put(x + dx, L + dy, z + dz, "oak_leaves[persistent=true]");
        }
        for (int k = 1; k <= 6; k++) p.put(x, L + k, z, "oak_log");
    }
}
