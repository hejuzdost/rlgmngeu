package eu.theredline.core.bb;

import java.util.Random;

/**
 * Between the plots of Builder's Isles: nine small islands with a builder's things on them, far bigger than life - a
 * crane in the middle, pencils, paint brushes in their pots and heaps of toy bricks round it. They stand where four
 * plots meet, outside everybody's walls, so they never get into a build.
 */
final class BbScene {
    interface Put {
        void at(int x, int y, int z, String block);
    }

    private static final String[] COLORS = {"red", "orange", "yellow", "lime", "light_blue", "purple", "pink", "cyan"};

    private final Put p;
    private final Random r = new Random(12);

    private BbScene(Put p) {
        this.p = p;
    }

    static void draw(Put p) {
        BbScene s = new BbScene(p);
        int y = BbMap.Y - 7, n = 0;
        for (int gx = -1; gx <= 1; gx++) for (int gz = -1; gz <= 1; gz++) {
            int x = gx * BbMap.SPACING, z = gz * BbMap.SPACING;
            boolean middle = gx == 0 && gz == 0;
            s.island(x, y, z, middle ? 8 : 6);
            if (middle) s.crane(x, y + 1, z);
            else switch (n++ % 3) {
                case 0 -> s.pencil(x, y + 1, z, COLORS[n % COLORS.length]);
                case 1 -> s.brush(x, y + 1, z, COLORS[(n + 2) % COLORS.length]);
                default -> s.bricks(x, y + 1, z);
            }
        }
    }

    private void island(int cx, int y, int cz, int size) {
        for (int dx = -size - 1; dx <= size + 1; dx++) for (int dz = -size - 1; dz <= size + 1; dz++) {
            double d = Math.hypot(dx, dz), edge = size + 0.8 * Math.sin(4 * Math.atan2(dz, dx) + cx);
            if (d > edge) continue;
            int depth = 2 + (int) Math.round((edge - d) * 1.1) + r.nextInt(2);
            for (int k = 0; k <= depth; k++) p.at(cx + dx, y - k, cz + dz, k == 0 ? "grass_block" : k < 3 ? "dirt" : r.nextInt(7) == 0 ? "andesite" : "stone");
            if (d > 3.5 && r.nextInt(4) == 0) p.at(cx + dx, y + 1, cz + dz, r.nextInt(6) == 0 ? "oxeye_daisy" : "short_grass");
        }
    }

    /** Standing on its rubber end, the point up. */
    private void pencil(int x, int y, int z, String color) {
        for (int k = 0; k < 24; k++) {
            int half = k < 18 ? 1 : k < 20 ? 1 : 0;
            String b = k < 3 ? "pink_wool" : k < 5 ? "iron_block" : k < 18 ? color + "_concrete" : k < 21 ? "stripped_birch_wood" : "black_concrete";
            for (int dx = -half; dx <= half; dx++) for (int dz = -half; dz <= half; dz++) {
                boolean stripe = k >= 5 && k < 18 && (dx == 0 || dz == 0) && !(dx == 0 && dz == 0);
                p.at(x + dx, y + k, z + dz, stripe ? color + "_wool" : b);
            }
            if (k == 20) for (int[] d : new int[][]{{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) p.at(x + d[0], y + k, z + d[1], "stripped_birch_wood");
        }
    }

    /** A brush standing in a pot of paint that has run over. */
    private void brush(int x, int y, int z, String color) {
        for (int k = 0; k < 6; k++) for (int dx = -3; dx <= 3; dx++) for (int dz = -3; dz <= 3; dz++) {
            double d = Math.hypot(dx, dz);
            if (d > 3.3) continue;
            boolean wall = d > 2.3;
            if (wall) p.at(x + dx, y + k, z + dz, k == 5 || k == 0 ? "iron_block" : "light_gray_concrete");
            else if (k == 0 || k == 4) p.at(x + dx, y + k, z + dz, color + "_concrete");
        }
        // two runs of paint down the outside, a puddle on the grass
        for (int[] d : new int[][]{{3, 1}, {-1, 3}}) for (int k = 5; k >= 5 - 2 - d[0]; k--) if (k >= 0) p.at(x + d[0], y + k, z + d[1], color + "_concrete");
        for (int dx = 4; dx <= 5; dx++) for (int dz = 0; dz <= 2; dz++) if (dx + dz < 7) p.at(x + dx, y - 1, z + dz, color + "_concrete");
        for (int k = 5; k < 24; k++) {
            // it leans a little
            int lean = (k - 5) / 6;
            if (k < 17) p.at(x + lean, y + k, z, k % 6 == 1 ? "stripped_spruce_wood" : "spruce_planks");
            else for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) {
                if (k == 23 && (dx != 0 || dz != 0)) continue;
                p.at(x + lean + dx, y + k, z + dz, k < 19 ? "gold_block" : k < 21 ? "white_wool" : color + "_wool");
            }
        }
    }

    /** Toy bricks with studs on top, piled up any old how. */
    private void bricks(int x, int y, int z) {
        int[][] at = {{-4, 0, -2, 4, 3}, {1, 0, -1, 4, 4}, {-3, 0, 2, 3, 3}, {-2, 3, -1, 4, 3}, {0, 6, 0, 3, 3}, {-1, 9, 0, 3, 2}};
        for (int i = 0; i < at.length; i++) {
            int[] a = at[i];
            String c = COLORS[(i * 3 + Math.floorMod(x + z, 5)) % COLORS.length] + "_concrete";
            for (int dx = 0; dx < a[3]; dx++) for (int dz = 0; dz < a[4]; dz++) for (int k = 0; k < 3; k++) {
                if (k == 2 && i >= 3 && i < at.length - 1 && (dx + dz) % 2 == 1) continue;
                p.at(x + a[0] + dx, y + a[1] + k, z + a[2] + dz, c);
            }
            if (i == at.length - 1) for (int dx = 0; dx < a[3]; dx += 2) for (int dz = 0; dz < a[4]; dz++) p.at(x + a[0] + dx, y + a[1] + 3, z + a[2] + dz, c.replace("concrete", "carpet"));
        }
    }

    /** A tower crane: a lattice mast, the cab, a long arm with its counterweight, and a block of grass on the hook. */
    private void crane(int x, int y, int z) {
        int top = 44;
        for (int dx = -2; dx <= 2; dx++) for (int dz = -2; dz <= 2; dz++) p.at(x + dx, y, z + dz, "smooth_stone");
        for (int k = 1; k <= top; k++) for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) {
            boolean corner = dx != 0 && dz != 0;
            if (corner) p.at(x + dx, y + k, z + dz, k % 8 == 0 ? "black_concrete" : "yellow_concrete");
            else if ((dx != 0 || dz != 0) && k % 4 == 0) p.at(x + dx, y + k, z + dz, "yellow_concrete");
        }
        // the cab, looking along the arm
        for (int k = 0; k < 4; k++) for (int dx = 0; dx <= 3; dx++) for (int dz = 2; dz <= 4; dz++)
            p.at(x + dx, y + top - 3 + k, z + dz, k == 0 || k == 3 ? "white_concrete" : dx == 3 || dz == 4 ? "light_blue_stained_glass" : "white_concrete");
        for (int dx = -14; dx <= 32; dx++) {
            for (int dz = -1; dz <= 1; dz += 2) p.at(x + dx, y + top + 1, z + dz, Math.floorMod(dx, 6) == 0 ? "black_concrete" : "yellow_concrete");
            if (Math.floorMod(dx, 3) == 0) p.at(x + dx, y + top + 1, z, "yellow_concrete");
            if (dx > -10 && dx < 30) p.at(x + dx, y + top + 3, z, "yellow_concrete");
            if (Math.floorMod(dx, 3) == 1 && dx > -10 && dx < 30) p.at(x + dx, y + top + 2, z, "iron_bars");
        }
        for (int dx = -14; dx <= -11; dx++) for (int dz = -1; dz <= 1; dz++) for (int k = -2; k <= 1; k++) p.at(x + dx, y + top + k, z + dz, "gray_concrete");
        for (int k = 4; k <= 8; k++) p.at(x, y + top + k, z, "yellow_concrete");
        p.at(x, y + top + 9, z, "redstone_lamp[lit=true]");
        p.at(x + 32, y + top + 2, z, "redstone_lamp[lit=true]");
        // the hook with its load hangs over the gap between the plots
        int hx = x + 24;
        for (int k = 0; k < 12; k++) p.at(hx, y + top - k, z, "iron_chain[axis=y]");
        p.at(hx, y + top - 12, z, "iron_block");
        for (int k = 0; k < 5; k++) for (int dx = -2; dx <= 2; dx++) for (int dz = -2; dz <= 2; dz++)
            p.at(hx + dx, y + top - 13 - k, z + dz, k == 0 ? "grass_block" : k == 1 && (dx + dz & 1) == 0 && (Math.abs(dx) == 2 || Math.abs(dz) == 2) ? "moss_block" : "dirt");
    }
}
