package eu.theredline.core;

import static eu.theredline.core.HubArt.patch;
import static eu.theredline.core.HubArt.slab;
import static eu.theredline.core.HubArt.slabTop;
import static eu.theredline.core.HubArt.stairs;
import static eu.theredline.core.HubArt.under;
import static eu.theredline.core.HubPlaza.*;
import static eu.theredline.core.HubStyle.*;

/** The north of the plaza: the terrace with the five stages of the Redline Originals and the gate with the big letters. */
final class HubGate {
    private final HubArt a;
    private final PkCanvas c;

    HubGate(HubArt a) {
        this.a = a;
        this.c = a.c;
    }

    // ---------------------------------------------------------------- the terrace

    /** The terrace's front edge: it curves round the plaza like the rows of a theatre. */
    private static int front(int x) {
        return -14 + (int) Math.round(Math.pow(Math.abs(x) / 24.0, 2) * 5);
    }

    void terrace() {
        for (int x = -27; x <= 27; x++) for (int z = -37; z <= -5; z++) {
            int t = front(x) - z; // 0 = first step
            if (t < 0 || Math.abs(x) > 25 && z > -14) continue;
            int off = Math.floorMod(x + 5, 10) - 5; // 0 in the middle of a stage's stair
            boolean stem = off == 0;
            if (t == 0) c.set(x, F + 1, z, slab(stem ? LINE_CUT : TRIM_CUT));
            else if (t == 1) c.set(x, F + 1, z, stem ? LINE : TRIM);
            else if (t == 2) {
                c.set(x, F + 1, z, UNDER);
                c.set(x, F + 2, z, slab(stem ? LINE_CUT : TRIM_CUT));
            } else {
                c.set(x, F + 1, z, UNDER);
                c.set(x, F + 2, z, t == 3 ? stem ? LINE_NODE : LINE : t == 4 ? stem ? LINE : LINE_EDGE : z < -20 || Math.abs(off) > 1 ? paving(x, z) : stem ? LINE : LINE_EDGE);
            }
        }
        ends();
    }

    /** Both ends of the terrace: a balustrade in ivory with a flower bed at its foot, and a planted cheek wall where the steps run into the arcades. */
    private void ends() {
        for (int x = 23; x <= 25; x++) for (int z = -14; z <= -9; z++) {
            boolean wall = x != 24 || z == -9 || z == -14;
            a.m(x, F + 1, z, PLINTH);
            a.m(x, F + 2, z, wall ? TRIM_BRICK : "dirt");
            a.m(x, T, z, wall ? TRIM_BRICK : SOIL);
            a.m(x, T + 1, z, wall ? x == 23 && (z == -9 || z == -14) ? TRIM_BRICK : slab(TRIM_CUT) : z % 2 == 0 ? LEAF_BLOOM : BED_FLOWERS[Math.floorMod(z, 3)]);
        }
        for (int z : new int[]{-9, -14}) a.m(23, T + 2, z, LAMP);
        for (int z = -33; z <= -14; z++) {
            boolean post = Math.floorMod(z + 14, 5) == 0;
            a.m(27, F + 1, z, PLINTH);
            a.m(27, F + 2, z, TRIM);
            a.m(27, T, z, post ? TRIM_BRICK : RAILS);
            a.m(27, T + 1, z, post ? z % 2 == 0 ? LAMP : slab(TRIM_CUT) : null);
        }
        for (int z = -20; z <= -16; z++) {
            boolean end = z == -20 || z == -16;
            a.m(26, T, z, end ? TRIM : SOIL);
            a.m(25, T, z, end ? TRIM : stairs(BED_CUT, "east"));
            a.m(26, T + 1, z, z == -18 ? LEAF_BLOOM : end ? LEAF_HEDGE : BED_FLOWERS[Math.floorMod(z, 3)]);
        }
        // a lamp in every gap between two stages
        for (int x : new int[]{5, 15}) for (int s : new int[]{-1, 1}) lamp(x * s, x == 5 ? -18 : -16);
    }

    private void lamp(int x, int z) {
        c.set(x, T, z, TRIM_BRICK);
        c.set(x, T + 1, z, LAMP_SHAFT);
        c.set(x, T + 2, z, LAMP_SHAFT);
        c.set(x, T + 3, z, LAMP);
    }

    // ---------------------------------------------------------------- the stages of the Originals

    /** The big walls of the gate: one calm tone, the depth does the rest. */
    private static final String FIELD = "mushroom_stem";
    /** Balustrades: diorite is too speckled for them. */
    private static final String RAILS = "pale_oak_fence";
    private static final int T = F + 3; // the first free block on the terrace

    void stages() {
        String[][] top = {
                {"magma_block", "packed_mud"}, {"waxed_cut_copper", "bricks"}, {"pink_concrete", "white_concrete"},
                {"chiseled_tuff_bricks", "stone_bricks"}, {"smooth_stone", "stone_bricks"}};
        String[] trim = {"orange_concrete", "bricks", "magenta_concrete", "polished_cinnabar", "cyan_concrete"};
        for (int i = 0; i < STAGE.length; i++) {
            int cx = STAGE[i][0], cz = STAGE[i][1], n = i;
            // a round platform on the terrace: an ivory step, a ring in the game's colour, its own floor
            a.disc(cx, T, cz, 4.6, (x, z, d) -> d > 3.9 ? slab(TRIM_CUT) : d > 3.1 ? trim[n] : d > 1.7 ? top[n][1] : top[n][0]);
            c.set(cx, T, cz, "gold_block");
        }
        volcano(STAGE[0][0], STAGE[0][1] - 8);
        factory(STAGE[1][0], STAGE[1][1] - 8);
        bubbles(STAGE[2][0], STAGE[2][1] - 8);
        tower(STAGE[3][0], STAGE[3][1] - 8);
        alley(STAGE[4][0], STAGE[4][1] - 8);
    }

    /** Disasters: a volcano with lava running down its gullies, and a house that got in its way. */
    private void volcano(int cx, int cz) {
        int R = 6, rim = T + 7;
        double[] stream = {1.35, 2.35, 0.45}; // the way each stream of lava takes, as an angle (half a turn is west)
        for (int x = -R; x <= R; x++) for (int z = -5; z <= 4; z++) {
            double d = Math.hypot(x, z * 1.1), an = Math.atan2(z, x), q = Math.max(0, 1 - d / 6.5);
            boolean lava = false;
            for (int i = 0; i < stream.length; i++) {
                double turn = an - stream[i] - Math.sin(d * 0.9 + i) * 0.16;
                if (d > 2.6 && Math.abs(turn) * d < 0.62) lava = true;
            }
            int h = d < 1 ? 7 : d < 2.3 ? 8 : (int) Math.round(10.6 * Math.pow(q, 1.05) + (PkCanvas.fbm((x + 20) * 0.5, (z + 20) * 0.5, 31, 2) - 0.5) * 1.8 * Math.min(1, q * 3));
            if (lava) h--;
            if (lava && d < 5.8) h = Math.max(1, h);
            for (int y = 0; y < h; y++) {
                double t = y + (PkCanvas.hash3(cx + x, y, cz + z, 32) - 0.5) * 1.4;
                c.set(cx + x, T + y, cz + z, lava ? GLOW : t > 4.6 ? "gray_terracotta" : t > 1.3 ? "brown_terracotta" : "packed_mud");
            }
        }
        // the crater: a pool of lava in a closed rim
        c.set(cx, rim, cz, "lava");
        for (int[] q : new int[][]{{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) for (int y = 0; y < 8; y++) if (y == 7 || c.empty(cx + q[0], T + y, cz + q[1])) c.set(cx + q[0], T + y, cz + q[1], "gray_terracotta");
        c.set(cx - 1, rim + 1, cz - 1, "campfire[lit=true,signal_fire=true]");
        for (int y = 0; y < 8; y++) if (c.empty(cx - 1, T + y, cz - 1)) c.set(cx - 1, T + y, cz - 1, "gray_terracotta");
        // boulders it threw out
        for (int[] r : new int[][]{{-5, 4}, {-4, 5}, {-6, 1}, {6, 0}}) c.boulder(cx + r[0], T, cz + r[1], 0.8, "brown_terracotta", "packed_mud");
        // the house: half of it has sunk into the ash
        int hx = cx + 4, hz = cz + 4;
        for (int x = 0; x <= 1; x++) for (int y = 0; y < 2 - x; y++) c.set(hx + x, T + y, hz, "white_concrete");
        c.set(hx, T + 1, hz, "light_blue_stained_glass");
        for (int x = -1; x <= 2; x++) for (int z = -1; z <= 0; z++) c.set(hx + x, T + 2 - Math.max(0, x), hz + z, stairs("mangrove", "west"));
    }

    /** Redline Factory: a brick works with a saw-tooth hall in front, a tall boiler house and chimneys behind, and gold on the belt. */
    private void factory(int cx, int cz) {
        // the boiler house behind: calm brickwork, the name of the game reads on it
        for (int x = -5; x <= 4; x++) for (int z = -6; z <= -4; z++) for (int y = 0; y < 10; y++) {
            boolean pier = (x == -5 || x == 4 || x == -2 || x == 1) && z == -4;
            c.set(cx + x, T + y, cz + z, y == 9 ? "mud_bricks" : pier ? "mud_bricks" : "bricks");
        }
        for (int x = -5; x <= 4; x++) {
            c.set(cx + x, T + 9, cz - 3, under("mud_brick", "north"));
            c.set(cx + x, T + 10, cz - 4, slab("waxed_cut_copper"));
            c.set(cx + x, T + 10, cz - 5, slab("waxed_cut_copper"));
            c.set(cx + x, T + 10, cz - 6, slab("waxed_cut_copper"));
        }
        // the hall
        for (int x = -4; x <= 4; x++) for (int z = -3; z <= 1; z++) for (int y = 0; y < 5; y++) {
            boolean wall = Math.abs(x) == 4 || z == -3 || z == 1;
            if (!wall) continue;
            String b = y == 0 ? "stone_bricks" : (Math.abs(x) == 4 || Math.abs(x) == 2) && z == 1 ? "mud_bricks" : "bricks";
            if (z == 1 && y >= 1 && y <= 3 && Math.abs(x) == 3) b = GLASS;
            c.set(cx + x, T + y, cz + z, b);
        }
        a.box(cx - 3, T + 1, cz, cx - 3, T + 3, cz, GLOW);
        a.box(cx + 3, T + 1, cz, cx + 3, T + 3, cz, GLOW);
        // the gate the belt comes out of
        a.clear(cx - 1, T, cz + 1, cx + 1, T + 2, cz + 1);
        a.box(cx - 1, T, cz - 1, cx + 1, T + 2, cz - 1, "brown_concrete");
        a.box(cx - 1, T + 3, cz + 1, cx + 1, T + 3, cz + 1, "waxed_cut_copper");
        c.set(cx, T + 2, cz, LAMP_HANGING);
        c.set(cx, T + 3, cz, "waxed_cut_copper");
        // saw-tooth roof: copper slopes, glass to the light
        for (int k = 0; k < 3; k++) for (int z = -3; z <= 2; z++) {
            int x = cx - 4 + k * 3;
            boolean end = z == 2 || z == -3;
            c.set(x, T + 5, cz + z, stairs("waxed_cut_copper", "east"));
            c.set(x + 1, T + 5, cz + z, "waxed_cut_copper");
            c.set(x + 1, T + 6, cz + z, stairs("waxed_cut_copper", "east"));
            c.set(x + 2, T + 5, cz + z, "waxed_cut_copper");
            c.set(x + 2, T + 6, cz + z, end ? "waxed_copper_block" : "light_blue_stained_glass");
            c.set(x + 2, T + 7, cz + z, slab("waxed_cut_copper"));
        }
        // two chimneys
        for (int i = 0; i < 2; i++) {
            int x0 = cx + (i == 0 ? -4 : 2), h = i == 0 ? 14 : 12;
            for (int y = 0; y < h; y++) for (int dx = 0; dx <= 1; dx++) for (int dz = -6; dz <= -5; dz++)
                c.set(x0 + dx, T + y, cz + dz, y == h - 1 ? "mud_bricks" : y == h - 3 ? "white_concrete" : y == h - 2 ? "red_concrete" : "bricks");
            c.set(x0, T + h, cz - 6, "campfire[lit=true,signal_fire=true]");
            c.set(x0 + 1, T + h, cz - 5, slab("mud_brick"));
            c.set(x0 + 1, T + h, cz - 6, slab("mud_brick"));
            c.set(x0, T + h, cz - 5, slab("mud_brick"));
        }
        // belt with goods
        for (int z = 0; z <= 3; z++) for (int x = -1; x <= 1; x++) c.set(cx + x, T, cz + z, x == 0 ? "gray_glazed_terracotta" : slab("polished_tuff"));
        c.set(cx, T + 1, cz + 3, "gold_block");
        c.set(cx, T + 1, cz + 1, "raw_gold_block");
        // pipes on the sides, stock in front of the wall
        for (int y = 0; y < 5; y++) c.set(cx + 5, T + y, cz - 1, "waxed_copper_block");
        for (int z = -2; z >= -3; z--) c.set(cx + 5, T + 4, cz + z, "waxed_copper_block");
        c.set(cx + 5, T + 5, cz - 1, "waxed_copper_grate");
        c.set(cx - 5, T, cz + 1, "barrel[facing=up]");
        c.set(cx - 5, T, cz, "barrel[facing=up]");
        c.set(cx - 5, T + 1, cz, "barrel[facing=south]");
        c.set(cx + 3, T, cz + 2, "raw_gold_block");
        c.set(cx - 3, T, cz + 2, "barrel[facing=up]");
    }

    /** Bublina: glass bubbles of all sizes rising from a bed of foam. */
    private void bubbles(int cx, int cz) {
        for (int x = -5; x <= 5; x++) for (int z = -4; z <= 3; z++) {
            double d = Math.hypot(x / 5.4, z / 4.3) + PkCanvas.hash(x + cx, z, 51) * 0.14;
            if (d < 1) c.set(cx + x, T, cz + z, d < 0.5 ? "white_concrete" : d < 0.78 ? "pink_concrete" : slab("white_concrete"));
        }
        ball(cx, T + 7, cz - 1, 4.6, "pink_stained_glass", "magenta_stained_glass");
        ball(cx - 4, T + 2, cz + 2, 1.9, "light_blue_stained_glass", "light_blue_stained_glass");
        ball(cx + 4, T + 2, cz + 1, 2.3, "white_stained_glass", "white_stained_glass");
        ball(cx + 4, T + 12, cz - 1, 1.5, "light_blue_stained_glass", "light_blue_stained_glass");
        ball(cx - 4, T + 11, cz - 2, 1.1, "magenta_stained_glass", "magenta_stained_glass");
        c.set(cx + 4, T + 2, cz + 1, "pearlescent_froglight[axis=y]");
        c.set(cx - 4, T + 2, cz + 2, LIGHT);
        for (int y = 3; y <= 9; y += 3) c.set(cx, T + y, cz - 1, LIGHT);
    }

    private void ball(int cx, int cy, int cz, double r, String b, String low) {
        int R = (int) Math.ceil(r);
        for (int x = -R; x <= R; x++) for (int y = -R; y <= R; y++) for (int z = -R; z <= R; z++) {
            double d = Math.sqrt(x * x + y * y + z * z);
            if (d > r || d < r - 1.1) continue;
            // a glint up on the left, like light on a bubble
            boolean glint = r > 2 && z > 0 && Math.hypot(x + r * 0.45, y - r * 0.5) < r * 0.24;
            c.set(cx + x, cy + y, cz + z, glint ? "white_stained_glass" : r > 2.5 && z < -1 ? "pink_concrete" : y < -r * 0.4 ? low : b);
        }
    }

    /** Roguelike Tower: old stone, windows climbing round it floor after floor, a watch turret hanging on its side. */
    private void tower(int cx, int cz) {
        int h = 11;
        for (int x = -5; x <= 5; x++) for (int z = -5; z <= 5; z++) {
            double d = Math.hypot(x, z);
            for (int y = 0; y < h; y++) {
                double r = y == 0 ? 4.4 : y == 1 ? 3.9 : y >= h - 2 ? 4.4 : 3.4;
                if (d > r) continue;
                if (y == h - 1 && d <= 3.4) continue;
                String b = y >= h - 2 ? "polished_tuff" : y == 5 ? "tuff_bricks" : patch(cx + x, y, cz + z, 3.5, 61, "mossy_stone_bricks", "stone_bricks", "stone_bricks", "stone_bricks", "cracked_stone_bricks");
                if (y == h - 1 && (Math.floorMod((int) Math.round(Math.atan2(z, x) * 8 / Math.PI), 2) == 0)) continue;
                c.set(cx + x, T + y, cz + z, b);
            }
            // brackets under the parapet
            if (d > 3.4 && d <= 4.4) c.set(cx + x, T + h - 3, cz + z, under("tuff_brick", Math.abs(x) >= Math.abs(z) ? x > 0 ? "west" : "east" : z > 0 ? "north" : "south"));
        }
        // windows, each floor one step further round
        int[][] w = {{0, 6, 3}, {2, 3, 2}, {3, 5, 0}};
        for (int[] q : w) for (int y = 0; y < 2; y++) {
            int x = cx + q[0], z = cz + q[2];
            c.set(x, T + q[1] + y, z, GLASS);
            if (q[0] != 0) c.set(x - 1, T + q[1] + y, z, GLASS_BACK);
            if (q[2] != 0) c.set(x, T + q[1] + y, z - 1, GLASS_BACK);
        }
        // the door: spruce in an ivory frame, something violet behind it
        a.box(cx - 1, T, cz + 3, cx + 1, T + 3, cz + 4, TRIM_BRICK);
        c.set(cx - 1, T + 3, cz + 4, stairs(TRIM_CUT, "east"));
        c.set(cx + 1, T + 3, cz + 4, stairs(TRIM_CUT, "west"));
        c.set(cx, T + 3, cz + 4, COURSE_CARVED);
        a.clear(cx, T, cz + 3, cx, T + 2, cz + 4);
        c.set(cx, T + 2, cz + 4, under(TRIM_CUT, "north"));
        a.box(cx, T, cz + 2, cx, T + 2, cz + 2, "crying_obsidian");
        for (int s : new int[]{-1, 1}) {
            c.set(cx + 2 * s, T, cz + 4, TRIM_BRICK);
            c.set(cx + 2 * s, T + 1, cz + 4, LAMP);
        }
        cone(cx, T + h - 1, cz, 3.2, 7, false);
        // the turret on the left, on a corbel, under its own hat
        int tx = cx - 4, tz = cz + 1;
        c.set(tx, T + 3, tz, under("tuff_brick", "east"));
        a.disc(tx, T + 4, tz, 1.1, "tuff_bricks");
        for (int y = 5; y <= 9; y++) {
            int yy = y;
            a.disc(tx, T + y, tz, 1.5, (x, z, d) -> yy == 9 ? "polished_tuff" : "stone_bricks");
        }
        for (int y = 6; y <= 7; y++) {
            c.set(tx, T + y, tz + 1, GLASS);
            c.set(tx, T + y, tz, GLASS_BACK);
        }
        cone(tx, T + 10, tz, 1.3, 4, false);
        // ivy and a fallen piece of the parapet
        for (int y = 1; y <= 5; y++) c.soft(cx + 3, T + y, cz + 3, LEAF_HEDGE);
        c.set(cx + 4, T, cz + 3, "mossy_stone_bricks");
        c.set(cx + 5, T, cz + 2, slab("mossy_stone_brick"));
    }

    /** Find the Spy: two houses with a narrow lane between them, a red telephone box, a lamp, and somebody at a lit window. */
    private void alley(int cx, int cz) {
        house(cx - 5, cx - 1, cz, 10, "smooth_sandstone", "smooth_sandstone");
        house(cx + 2, cx + 7, cz, 10, "bricks", "mud_bricks");
        // the lighter one is timbered and has a tiled roof
        for (int x = cx - 5; x <= cx - 1; x++) {
            c.set(x, T + 4, cz - 1, BEAM_X);
            c.set(x, T + 8, cz - 1, BEAM_X);
            for (int k = 0; k <= 2; k++) {
                c.set(x, T + 10 + k, cz - k, k == 2 ? "polished_cinnabar" : stairs(k == 0 ? "mangrove" : "cinnabar_brick", "north"));
                if (k < 2) {
                    c.set(x, T + 10 + k, cz - 4 + k, stairs(k == 0 ? "mangrove" : "cinnabar_brick", "south"));
                    for (int z = cz - 3 + k; z < cz - k; z++) c.set(x, T + 10 + k, z, "smooth_sandstone");
                }
            }
            c.set(x, T + 13, cz - 2, slab("polished_cinnabar"));
        }
        // the side towards the garden: a course, a cornice and a window
        for (int z = cz - 4; z <= cz - 1; z++) {
            c.set(cx + 8, T + 3, z, slabTop(TRIM_CUT));
            c.set(cx + 8, T + 9, z, bracket("west"));
            if (z == cz - 4 || z == cz - 1) continue;
            c.set(cx + 8, T + 4, z, bracket("west"));
            for (int y = 5; y <= 7; y++) {
                c.set(cx + 7, T + y, z, GLASS);
                c.set(cx + 6, T + y, z, GLASS_BACK);
            }
        }
        // the lane
        for (int x = cx; x <= cx + 1; x++) for (int y = 0; y < 9; y++) c.set(x, T + y, cz - 4, y == 8 ? slab(TRIM_CUT) : "gray_concrete");
        for (int x = cx; x <= cx + 1; x++) c.set(x, T + 5, cz - 2, BEAM_X);
        c.set(cx, T + 4, cz - 2, LAMP_HANGING);
        c.set(cx + 1, T, cz - 3, "barrel[facing=up]");
        // the office on the first floor: a lit window, a hat and a coat in it
        for (int x = -4; x <= -2; x++) for (int y = 5; y <= 7; y++) {
            c.set(cx + x, T + y, cz - 1, GLASS);
            c.set(cx + x, T + y, cz - 2, x == -3 && y < 7 ? "brown_concrete" : GLASS_BACK);
        }
        // a water tank on the lower roof
        a.box(cx + 4, T + 11, cz - 3, cx + 6, T + 12, cz - 1, "barrel[facing=up]");
        for (int x : new int[]{4, 6}) for (int z : new int[]{-3, -1}) c.set(cx + x, T + 10, cz + z, POST);
        a.box(cx + 4, T + 13, cz - 3, cx + 6, T + 13, cz - 1, slab("dark_oak"));
        // the telephone box
        for (int y = 0; y < 5; y++) for (int x = 0; x <= 2; x++) for (int z = 0; z <= 2; z++) {
            boolean corner = x != 1 && z != 1, mid = x == 1 && z == 1;
            c.set(cx - 5 + x, T + y, cz + z, y == 4 ? mid ? "red_concrete" : slab("red_concrete") : corner || y == 0 ? "red_concrete" : !mid && y == 3 ? "white_concrete" : mid ? y == 3 ? "sea_lantern" : "air" : "light_blue_stained_glass_pane");
        }
        // the street: a lamp, a hydrant, a bin
        for (int y = 0; y < 5; y++) c.set(cx + 5, T + y, cz + 3, y == 0 ? "stone_bricks" : POST);
        c.set(cx + 5, T + 5, cz + 3, BEAM_Y);
        c.set(cx + 4, T + 5, cz + 3, BEAM_X);
        c.set(cx + 4, T + 4, cz + 3, LAMP_HANGING);
        c.set(cx + 5, T + 6, cz + 3, LAMP_CAP);
        c.set(cx + 2, T, cz + 1, "red_concrete");
        c.set(cx + 2, T + 1, cz + 1, slab("red_concrete"));
        c.set(cx + 6, T, cz + 1, "barrel[facing=up]");
        c.set(cx + 7, T, cz + 1, "cauldron");
    }

    /** A town house three deep, its front at cz - 1: a stone foot, windows with ivory sills, a cornice. */
    private void house(int x0, int x1, int cz, int h, String wall, String pier) {
        for (int x = x0; x <= x1; x++) for (int y = 0; y < h; y++) for (int z = cz - 4; z <= cz - 1; z++)
            c.set(x, T + y, z, y == 0 ? "stone_bricks" : (x == x0 || x == x1) && z == cz - 1 ? pier : wall);
        for (int x = x0; x <= x1; x++) {
            c.set(x, T + h - 1, cz, bracket("north"));
            c.set(x, T + 3, cz, slabTop(TRIM_CUT));
            for (int z = cz - 4; z <= cz; z++) c.set(x, T + h, z, slab(TRIM_CUT));
        }
        for (int y = 5; y + 2 < h; y += 4) for (int x = x0 + 1; x < x1; x += 2) {
            boolean lit = PkCanvas.hash(x, y, 74) < 0.5;
            for (int k = 0; k < 2; k++) {
                c.set(x, T + y + k, cz - 1, lit ? GLASS : "gray_stained_glass");
                if (lit) c.set(x, T + y + k, cz - 2, GLASS_BACK);
            }
            c.set(x, T + y - 1, cz, y == 5 ? "air" : slabTop(TRIM_CUT));
        }
        // the ground floor: a door and a shop window
        for (int y = 1; y <= 2; y++) for (int x = x0 + 1; x < x1; x++) {
            c.set(x, T + y, cz - 1, x == x1 - 1 ? "dark_oak_planks" : GLASS);
            if (x != x1 - 1) c.set(x, T + y, cz - 2, GLASS_BACK);
        }
        c.set(x1 - 1, T, cz - 1, "dark_oak_planks");
    }

    /** A pointed round roof that flares at its foot: copper, or in red tiles. */
    private void cone(int cx, int y, int cz, double r, int h, boolean copper) {
        for (int k = 0; k <= h; k++) {
            double rad = at(r, k, h), up = k == h ? 0 : at(r, k + 1, h);
            int R = (int) Math.ceil(rad);
            for (int x = -R; x <= R; x++) for (int z = -R; z <= R; z++) {
                double d = Math.hypot(x, z);
                if (d > rad) continue;
                String full = copper ? dome(cx + x, k, cz + z, h) : roofFull(k, h + 1), cut = copper ? full : roof(k, h + 1);
                if (k < h && d <= up) {
                    if (d > up - 1.7) c.set(cx + x, y + k, cz + z, full);
                } else c.set(cx + x, y + k, cz + z, rad < 0.95 ? full : stairs(cut, Math.abs(x) >= Math.abs(z) ? x > 0 ? "west" : "east" : z > 0 ? "north" : "south"));
            }
        }
        c.set(cx, y + h + 1, cz, FINIAL);
        c.set(cx, y + h + 2, cz, FINIAL_ROD);
    }

    /** Radius of a cone's row: wide at the foot, then straight and slim. */
    private static double at(double r, int k, int h) {
        double t = k / (double) h;
        return k == 0 ? r + 1 : 0.4 + r * Math.pow(1 - t, 1.12);
    }

    // ---------------------------------------------------------------- the Redline Gate

    private static final String[] R9 = {"#####.", "######", "##..##", "##..##", "#####.", "#####.", "##.##.", "##..##", "##..##"},
            E9 = {"######", "######", "##....", "#####.", "#####.", "##....", "##....", "######", "######"},
            D9 = {"#####.", "######", "##..##", "##..##", "##..##", "##..##", "##..##", "######", "#####."},
            L9 = {"##....", "##....", "##....", "##....", "##....", "##....", "##....", "######", "######"},
            I9 = {"##", "##", "##", "##", "##", "##", "##", "##", "##"},
            N9 = {"##...##", "###..##", "###..##", "####.##", "##.#.##", "##.####", "##..###", "##..###", "##...##"};
    private static final String[] G7 = {"#####", "#####", "##...", "##.##", "##..#", "#####", "#####"}, A7 = {".###.", "#####", "##.##", "##.##", "#####", "##.##", "##.##"},
            M7 = {"##...##", "###.###", "#######", "##.#.##", "##...##", "##...##", "##...##"}, I7 = {"##", "##", "##", "##", "##", "##", "##"},
            N7 = {"##..##", "###.##", "###.##", "######", "##.###", "##.###", "##..##"};
    /** Foot of the two words on the gate. */
    static final int REDLINE_Y = 128, GAMING_Y = 119;
    /** The top of the wall's lower, light part: the cornice GAMING stands on. */
    private static final int LOW = 116, TOP = 139;
    /** Left ends of the pilasters (two wide, x mirrored) and the middles of the windows between them. */
    private static final int[] PIL = {11, 18, 26}, WIN = {15, 23};

    void gate() {
        int z = GATE_Z, base = F - 6;
        for (int x = -28; x <= 28; x++) for (int y = base; y <= TOP; y++) for (int d = 0; d < 7; d++) {
            boolean face = d == 0 || d == 6;
            if (!face && Math.abs(x) < 27 && y > F + 2 && y < TOP - 1) continue;
            String b;
            if (y <= T + 1) b = y == T + 1 ? "tuff_bricks" : PLINTH;
            else if (y >= 137 || y == 127) b = TRIM;
            else if (d == 0 && y > 127) b = FIELD_1;
            else if (d == 0 && y >= LOW) b = Math.abs(x) > 26 ? TRIM : FIELD_2;
            else b = FIELD;
            c.set(x, y, z - d, b);
        }
        side(z, 1);
        side(z - 6, -1);
        letterFields(z);
        arch(z);
        tiles(z);
        gable(z);
        gateTowers(z);
    }

    /** One long side: pilasters, windows, cornices. {@code o} is the way out: 1 south, -1 north. */
    private void side(int z, int o) {
        String in = o > 0 ? "north" : "south";
        for (int x : PIL) for (int k = 0; k < 2; k++) {
            a.m(x + k, T, z + o, PLINTH);
            a.m(x + k, T + 1, z + o, CAP);
            for (int y = T + 2; y < LOW - 1; y++) a.m(x + k, y, z + o, PILLAR);
            a.m(x + k, LOW - 1, z + o, CAP);
        }
        for (int x : WIN) for (int s : new int[]{-1, 1}) window(x * s, T + 4, T + 9, z, o, 1);
        // the lower cornice in three steps
        for (int x = -28; x <= 28; x++) {
            c.set(x, LOW, z + o, bracket(in));
            c.set(x, LOW + 1, z + o, TRIM);
            c.set(x, LOW + 1, z + 2 * o, bracket(in));
            c.set(x, LOW + 2, z + o, TRIM);
            if (o < 0) c.set(x, LOW + 2, z + 2 * o, slab(TRIM_CUT));
            // the upper one, on dentils
            c.set(x, 137, z + o, x % 2 == 0 ? bracket(in) : "air");
            c.set(x, 138, z + o, TRIM);
            c.set(x, 138, z + 2 * o, bracket(in));
            c.set(x, 139, z + o, TRIM);
            c.set(x, 139, z + 2 * o, TRIM_BRICK);
            c.set(x, 140, z + 2 * o, slab(TRIM_CUT));
        }
        if (o > 0) return;
        // the back: the pilasters go on up, two more rows of windows, a red course between
        for (int y = LOW + 3; y < 137; y++) for (int x : PIL) for (int k = 0; k < 2; k++) a.m(x + k, y, z + o, y == LOW + 3 || y == 136 ? CAP : y == 127 ? TRIM : PILLAR);
        for (int x = -28; x <= 28; x++) {
            c.set(x, 127, z, COURSE);
            c.set(x, 127, z + o, c.empty(x, 127, z + o) ? slab(TRIM_CUT) : TRIM);
        }
        for (int[] y : new int[][]{{120, 124}, {130, 134}}) for (int s : new int[]{-1, 1}) {
            for (int x : WIN) window(x * s, y[0], y[1], z, o, 1);
            window(4 * s, y[0], y[1], z, o, 1);
        }
        for (int s : new int[]{-1, 1}) for (int k = -2; k <= 2; k++) for (int y = T + 3; y <= T + 10; y++) c.set(4 * s + k, y, z, Math.abs(k) == 2 || y == T + 3 || y == T + 10 ? TRIM : k == 0 ? BEAM_Y : PANEL);
        for (int y = T; y < 137; y++) for (int k = 0; k <= 0; k++) if (y < LOW || y > LOW + 2) c.set(k, y, z + o, y == T ? PLINTH : y == 127 ? TRIM : PILLAR);
    }

    /** An arched window three wide in a wall, set one back with the light behind it, on a sill and in a surround. */
    private void window(int x, int y0, int y1, int z, int o, int w) {
        String in = o > 0 ? "north" : "south";
        for (int k = -w - 1; k <= w + 1; k++) for (int y = y0 - 1; y <= y1 + 1; y++) {
            boolean open = Math.abs(k) <= w && y >= y0 && y <= y1;
            if (!open) {
                c.set(x + k, y, z, TRIM);
                c.set(x + k, y, z - o, TRIM);
                continue;
            }
            boolean corner = y == y1 && Math.abs(k) == w;
            c.set(x + k, y, z, corner ? under(TRIM_CUT, k > 0 ? "east" : "west") : "air");
            c.set(x + k, y, z - o, GLASS);
            c.set(x + k, y, z - 2 * o, GLASS_BACK);
        }
        for (int k = -w - 1; k <= w + 1; k++) c.set(x + k, y0 - 1, z + o, bracket(in));
        for (int k = -w; k <= w; k++) c.set(x + k, y1 + 1, z + o, k == 0 ? TRIM : slabTop(TRIM_CUT));
    }

    private void letterFields(int z) {
        // the ledge REDLINE stands on, gold studs in it
        for (int x = -28; x <= 28; x++) {
            c.set(x, 126, z + 1, under(COURSE_CUT, "north"));
            // and a red row under GAMING, so its foot does not run into the cornice
            if (Math.abs(x) <= 26) c.set(x, LOW + 2, z + 1, COURSE);
            c.set(x, 127, z + 1, x % 4 == 0 ? STUD : TRIM);
        }
        // a pillar at both ends of the two fields
        for (int y = LOW + 3; y < 137; y++) a.m(27, y, z + 1, y == 127 ? TRIM : y == LOW + 3 || y == 126 || y == 128 || y == 136 ? CAP : PILLAR);
        a.letters(new String[][]{R9, E9, D9, L9, I9, N9, E9}, 2, 0, REDLINE_Y, z + 1, LETTER_1, LETTER_1, 1);
        a.letters(new String[][]{G7, A7, M7, I7, N7, G7}, 2, 0, GAMING_Y, z + 1, LETTER_2, LETTER_2, 1);
    }

    /** The great arch: three steps in, and a closed door of dark oak at the end of it. */
    private void arch(int z) {
        double[] r = {8.4, 7.5, 7.5, 6.6, 6.6};
        for (int x = -10; x <= 10; x++) for (int y = T; y <= LOW + 1; y++) {
            double d = y <= 107 ? Math.abs(x) : Math.hypot(x, y - 107);
            // the surround: ivory and red voussoirs
            if (d > 8.4 && d <= 9.4) {
                int v = y <= 107 ? y / 2 : (int) Math.floor(Math.toDegrees(Math.atan2(y - 107, Math.abs(x))) / 13);
                c.set(x, y, z + 1, y == T ? PLINTH : (v & 1) == 0 ? TRIM : COURSE);
            }
            for (int k = 0; k < r.length; k++) {
                if (d <= r[k]) c.clear(x, y, z - k);
                else if (d <= 9.6 && y < LOW + 1) c.set(x, y, z - k, y == T ? PLINTH : k == 0 ? c.get(x, y, z) : k < 3 ? TRIM : TRIM_BRICK);
            }
            if (d <= 6.6) c.set(x, y, z - 5, door(x, y));
            else if (d <= 9.6 && y < LOW + 1) c.set(x, y, z - 5, TRIM_BRICK);
        }
        c.set(0, LOW, z + 1, STUD);
        c.set(0, LOW + 1, z + 1, COURSE_CARVED);
        // light in the niche, unseen: the name of the first stage reads against its dark door
        for (int s : new int[]{-5, 0, 5}) for (int y : new int[]{T + 2, T + 7}) c.set(s, y, z - 4, LIGHT);
    }

    private static String door(int x, int y) {
        int ax = Math.abs(x);
        if (y == T) return PLINTH;
        if (x == 0) return BEAM_Y;
        if (y == T + 5 || y == T + 9) return BEAM_X;
        if (ax == 3) return y == T + 3 || y == T + 7 ? STUD : BEAM_Y;
        return PANEL;
    }

    /** The steep tiled roof behind the letters, with dormers. */
    private void tiles(int z) {
        int rows = 8;
        for (int x = -28; x <= 28; x++) {
            for (int k = 0; k <= 3; k++) for (int s = 0; s <= 1; s++) {
                int q = s == 0 ? z - k + 1 : z - 7 + k, y = 140 + 2 * k;
                String f = s == 0 ? "north" : "south";
                c.set(x, y, q, roofFull(2 * k, rows));
                c.set(x, y + 1, q, roofStairs(2 * k + 1, rows, f));
            }
            for (int y = 146; y <= 147; y++) c.set(x, y, z - 3, roofFull(7, rows));
            c.set(x, 148, z - 3, slab(RIDGE_CUT));
        }
        for (int s : new int[]{-1, 1}) for (int x : new int[]{14, 22}) for (int o : new int[]{1, -1}) dormer(x * s, z, o);
    }

    private void dormer(int x, int z, int o) {
        int f = o > 0 ? z + 1 : z - 7;
        for (int k = -1; k <= 1; k++) for (int y = 141; y <= 144; y++) for (int d = 0; d <= 3; d++) c.set(x + k, y, f - d * o, d == 0 ? k == 0 && y > 141 && y < 144 ? GLASS : TRIM : k == 0 && d == 1 ? GLASS_BACK : "cinnabar_bricks");
        for (int d = -1; d <= 3; d++) {
            for (int s : new int[]{-1, 1}) {
                c.set(x + 2 * s, 144, f - d * o, stairs("cinnabar_brick", s < 0 ? "east" : "west"));
                c.set(x + s, 145, f - d * o, stairs("cinnabar_brick", s < 0 ? "east" : "west"));
            }
            c.set(x, 145, f - d * o, d == -1 ? TRIM : "cinnabar_bricks");
            c.set(x, 146, f - d * o, slab("polished_cinnabar"));
        }
    }

    /** The gable with the crest: a calm field in an ivory frame, scrolls at its foot. */
    private void gable(int z) {
        for (int y = 140; y <= CREST_Y + 7; y++) for (int x = 0; x <= 9; x++) {
            int half = y <= CREST_Y ? 8 : 8 - (y - CREST_Y);
            if (x > half || half < 0) continue;
            boolean edge = x >= half - (y <= CREST_Y ? 0 : 1);
            for (int q = z - 3; q <= z; q++) a.m(x, y, q, edge ? TRIM : q == z ? FIELD : TRIM_BRICK);
            if (y == 140) a.m(x, y, z + 1, TRIM);
        }
        // the frame stands out of the field, its slopes covered with copper
        for (int y = 141; y <= CREST_Y; y++) a.m(8, y, z + 1, y == 141 || y == CREST_Y ? CAP : PILLAR);
        for (int k = 0; k <= 8; k++) for (int q = z - 4; q <= z + 1; q++) {
            int x = 9 - k, y = CREST_Y + 1 + k;
            if (x > 0) {
                a.m(x, y, q, stairs(DOME_CUT, "west"));
                if (q == z + 1 && k < 8) a.m(x - 1, y, q, TRIM);
            }
        }
        for (int q = z - 4; q <= z + 1; q++) c.set(0, CREST_Y + 9, q, DOME);
        c.set(0, CREST_Y + 10, z + 1, FINIAL);
        c.set(0, CREST_Y + 11, z + 1, FINIAL_ROD);
        a.m(9, CREST_Y, z + 1, bracket("west"));
        for (int k = 0; k < 3; k++) {
            for (int y = 140; y < 143 - k; y++) a.m(9 + k, y, z + 1, TRIM);
            a.m(9 + k, 143 - k, z + 1, stairs(TRIM_CUT, "west"));
        }
    }

    // ---------------------------------------------------------------- its towers

    /** Which ring of an octagon a cell is on: the wall of the towers is ring 6. */
    private static int oct(int x, int q) {
        int ax = Math.abs(x), aq = Math.abs(q);
        return Math.max(Math.max(ax, aq), ax + aq - 3);
    }

    private static String inward(int x, int q) {
        return Math.abs(x) >= Math.abs(q) ? x > 0 ? "west" : "east" : q > 0 ? "north" : "south";
    }

    private int base(int x, int z) {
        return Math.min(F - 4, HubNature.ground(x, z) - 6);
    }

    private void gateTowers(int z) {
        int cx = 34, cz = z - 3, r = 6;
        for (int x = -r; x <= r; x++) for (int q = -r; q <= r; q++) {
            int o = oct(x, q);
            if (o > r) continue;
            boolean corner = Math.abs(x) + Math.abs(q) == 9;
            for (int y = base(cx + x, cz + q); y <= 144; y++) {
                if (o < r && y > F + 2 && y < 143) continue;
                a.m(cx + x, y, cz + q, y < T ? PLINTH : y < T + 2 ? TRIM : corner ? TRIM_BRICK : y == 117 || y == 127 || y == 138 ? COURSE : FIELD);
            }
        }
        // string courses round it
        ring(cx, 117, cz, 7, (x, q) -> slabTop(TRIM_CUT));
        ring(cx, 127, cz, 7, (x, q) -> slab(TRIM_CUT));
        // three rows of windows on every side
        for (int[] y : new int[][]{{107, 112}, {120, 124}, {130, 135}}) for (int[] n : new int[][]{{0, 1}, {0, -1}, {1, 0}}) slit(cx, cz, r, n[0], n[1], y[0], y[1]);
        // the gallery on brackets
        ring(cx, 140, cz, 7, (x, q) -> (x + q & 1) == 0 || Math.abs(x) + Math.abs(q) == 10 ? bracket(inward(x, q)) : null);
        ring(cx, 141, cz, 7, (x, q) -> TRIM);
        ring(cx, 141, cz, 8, (x, q) -> bracket(inward(x, q)));
        for (int k = 6; k <= 8; k++) ring(cx, 142, cz, k, (x, q) -> TRIM);
        ring(cx, 143, cz, 8, (x, q) -> x == 0 || q == 0 || Math.abs(x) + Math.abs(q) == 11 && Math.abs(x) - Math.abs(q) == 5 || Math.abs(q) - Math.abs(x) == 5 ? TRIM_BRICK : RAILS);
        // the lantern storey: eight piers with light between them
        for (int x = -r; x <= r; x++) for (int q = -r; q <= r; q++) for (int y = 143; y <= 151; y++) {
            int o = oct(x, q);
            if (o > 5) {
                if (o == 6) a.m(cx + x, y, cz + q, null);
                continue;
            }
            if (o < 4 && y < 151) {
                a.m(cx + x, y, cz + q, null);
                continue;
            }
            boolean open = Math.abs(x) <= 1 && Math.abs(q) == 5 || Math.abs(q) <= 1 && Math.abs(x) == 5, on = y >= 145 && y <= 149;
            if (o == 5) a.m(cx + x, y, cz + q, y == 143 ? PLINTH : y == 151 ? TRIM : open && on ? y == 149 && x != 0 && q != 0 ? bracketSide(x, q) : "air" : Math.abs(x) + Math.abs(q) == 8 ? TRIM_BRICK : FIELD);
            else if (o == 4) a.m(cx + x, y, cz + q, y > 143 && y < 151 && (Math.abs(x) <= 1 || Math.abs(q) <= 1) && on ? GLASS : y > 143 && y < 151 ? TRIM : TRIM);
        }
        for (int y = 145; y <= 149; y++) for (int k = -1; k <= 1; k++) for (int s : new int[]{-3, 3}) {
            a.m(cx + k, y, cz + s, GLASS_BACK);
            a.m(cx + s, y, cz + k, GLASS_BACK);
        }
        ring(cx, 151, cz, 6, (x, q) -> bracket(inward(x, q)));
        for (int k = 5; k <= 6; k++) ring(cx, 152, cz, k, (x, q) -> COURSE);
        for (int s : new int[]{-1, 1}) {
            cone(cx * s, 153, cz, 6.2, 22, true);
            for (int[] n : new int[][]{{0, 1}, {0, -1}, {1, 0}, {-1, 0}}) lucarne(cx * s, 157, cz, n[0], n[1]);
        }
    }

    private static String bracketSide(int x, int q) {
        return under(TRIM_CUT, Math.abs(q) == 5 ? x > 0 ? "east" : "west" : q > 0 ? "south" : "north");
    }

    private interface Ring {
        String at(int x, int q);
    }

    private void ring(int cx, int y, int cz, int n, Ring p) {
        for (int x = -n; x <= n; x++) for (int q = -n; q <= n; q++) if (oct(x, q) == n) {
            String b = p.at(x, q);
            if (b != null) a.m(cx + x, y, cz + q, b);
        }
    }

    /** A tower's window on the side (nx, nz): three wide, arched, one back, on a sill. */
    private void slit(int cx, int cz, int r, int nx, int nz, int y0, int y1) {
        for (int k = -2; k <= 2; k++) for (int y = y0 - 1; y <= y1 + 1; y++) {
            int x = cx + nx * r + nz * k, z = cz + nz * r + nx * k;
            boolean open = Math.abs(k) <= 1 && y >= y0 && y <= y1;
            if (!open) {
                a.m(x, y, z, TRIM);
                a.m(x - nx, y, z - nz, TRIM);
                continue;
            }
            String side = nz != 0 ? nz * k > 0 ? "east" : "west" : nx * k > 0 ? "south" : "north";
            a.m(x, y, z, y == y1 && k != 0 ? under(TRIM_CUT, side) : "air");
            a.m(x - nx, y, z - nz, GLASS);
            a.m(x - 2 * nx, y, z - 2 * nz, GLASS_BACK);
        }
        String in = nz > 0 ? "north" : nz < 0 ? "south" : nx > 0 ? "west" : "east";
        for (int k = -2; k <= 2; k++) a.m(cx + nx * (r + 1) + nz * k, y0 - 1, cz + nz * (r + 1) + nx * k, bracket(in));
        a.m(cx + nx * (r + 1), y1 + 1, cz + nz * (r + 1), COURSE_CARVED);
    }

    /** A small dormer on a spire. */
    private void lucarne(int cx, int y, int cz, int nx, int nz) {
        for (int d = 2; d <= 5; d++) for (int k = -1; k <= 1; k++) for (int h = 0; h <= 3; h++) {
            int x = cx + nx * d + nz * k, z = cz + nz * d + nx * k;
            if (h == 3) c.set(x, y + h, z, k == 0 ? DOME : stairs(DOME_CUT, nz != 0 ? nz * k > 0 ? "west" : "east" : nx * k > 0 ? "north" : "south"));
            else c.set(x, y + h, z, k == 0 && d == 5 && h > 0 ? GLASS : k == 0 && d == 4 && h > 0 ? GLOW : TRIM);
        }
        for (int d = 2; d <= 5; d++) c.set(cx + nx * d, y + 4, cz + nz * d, slab(DOME_CUT));
    }
}
