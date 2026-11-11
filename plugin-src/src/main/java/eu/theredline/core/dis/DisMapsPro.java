package eu.theredline.core.dis;

import java.util.Random;

/**
 * The newer maps of Katastrofy, each around one big landmark instead of a handful of houses: a funfair, a western
 * town, a viking fjord and an ancient temple hill. They are built with a fixed seed (see {@link DisMaps#build}), so
 * what was checked from every side is exactly what is played.
 */
final class DisMapsPro extends DisMapsNew {
    DisMapsPro(Random r) {
        super(r);
    }

    // ---------------------------------------------------------------- shapes

    void disc(int cx, int y, int cz, double rad, String s) {
        int n = (int) Math.ceil(rad);
        for (int dx = -n; dx <= n; dx++) for (int dz = -n; dz <= n; dz++) if (Math.hypot(dx, dz) <= rad) put(cx + dx, y, cz + dz, s);
    }

    /** The cells further than r0 and up to r1 from the centre. */
    void ring(int cx, int y, int cz, double r0, double r1, String s) {
        int n = (int) Math.ceil(r1);
        for (int dx = -n; dx <= n; dx++) for (int dz = -n; dz <= n; dz++) {
            double d = Math.hypot(dx, dz);
            if (d > r0 && d <= r1) put(cx + dx, y, cz + dz, s);
        }
    }

    void line(int x1, int y1, int z1, int x2, int y2, int z2, String s) {
        int n = Math.max(Math.abs(x2 - x1), Math.max(Math.abs(y2 - y1), Math.abs(z2 - z1)));
        for (int i = 0; i <= n; i++) {
            double t = n == 0 ? 0 : i / (double) n;
            put((int) Math.round(x1 + (x2 - x1) * t), (int) Math.round(y1 + (y2 - y1) * t), (int) Math.round(z1 + (z2 - z1) * t), s);
        }
    }

    /** Which of n equal slices round the centre a cell is in. */
    static int slice(int dx, int dz, int n) {
        return (int) Math.floor((Math.atan2(dz, dx) + Math.PI) / (2 * Math.PI) * n) % n;
    }

    /** A striped tent roof: closed rings, one block higher and one narrower each. */
    void cone(int cx, int y, int cz, double rad, int slices, String a, String b) {
        for (int k = 0; rad - k > -0.5; k++) {
            double r1 = rad - k, r0 = r1 - 1.6;
            int n = (int) Math.ceil(r1);
            for (int dx = -n; dx <= n; dx++) for (int dz = -n; dz <= n; dz++) {
                double d = Math.hypot(dx, dz);
                if (d > r0 && d <= r1) put(cx + dx, y + k, cz + dz, slice(dx, dz, slices) % 2 == 0 ? a : b);
            }
        }
    }

    void ground(String... tops) {
        for (int x = -HALF; x <= HALF; x++) for (int z = -HALF; z <= HALF; z++) earth(x, z, 0, patch(x, z, tops), "dirt");
    }

    void pave(int x, int z, String... blocks) {
        if (Math.abs(x) <= HALF && Math.abs(z) <= HALF) put(x, gy(x, z), z, patch(x, z, blocks));
    }

    void balloon(int x, int z, String colour) {
        int y = gy(x, z);
        for (int k = 1; k <= 3; k++) put(x, y + k, z, "oak_fence");
        put(x, y + 4, z, colour + "_wool");
    }

    // ---------------------------------------------------------------- 1. the funfair

    void funfair() {
        for (int x = -HALF; x <= HALF; x++) for (int z = -HALF; z <= HALF; z++) earth(x, z, 0, noise(x, z, 9) > 0.8 ? "coarse_dirt" : "grass_block", "dirt");
        String[] pav = {"smooth_stone", "polished_andesite", "stone_bricks", "smooth_stone", "andesite"};
        for (int a = -38; a <= 38; a++) for (int b = -2; b <= 2; b++) {
            pave(a, b, pav);
            pave(b, a, pav);
        }
        // the round plaza with the fountain
        for (int x = -10; x <= 10; x++) for (int z = -10; z <= 10; z++) {
            double d = Math.hypot(x, z);
            if (d > 10.4) continue;
            put(x, Y, z, d > 9.4 ? "stone_bricks" : slice(x, z, 12) % 2 == 0 ? "polished_andesite" : "smooth_stone");
        }
        ring(0, Y + 1, 0, 3.4, 4.5, "smooth_quartz_slab[type=bottom]");
        disc(0, Y + 1, 0, 3.4, "water");
        box(0, Y + 1, 0, 0, Y + 3, 0, "quartz_pillar");
        ring(0, Y + 3, 0, 0.5, 1.6, "smooth_quartz_slab[type=top]");
        put(0, Y + 4, 0, "sea_lantern");

        ferrisWheel(-22, -22);
        bigTop(20, -21);
        carousel(-22, 21);
        bumperCars(13, 13, 31, 29);
        dropTower(34, 2);
        gate(0, 35);

        // booths by the gate, stalls along the walks, benches, lamps and balloons
        booth(-9, 30, "red");
        booth(9, 30, "blue");
        stall(-12, 6, true, "red");
        stall(-12, -7, true, "yellow");
        stall(7, -8, false, "blue");
        stall(-7, 12, false, "green");
        bench(5, Y, -4, "north", true);
        bench(-5, Y, 4, "south", true);
        for (int a : new int[]{-30, -18, 18, 28}) {
            lamp(a, Y, 4);
            lamp(4, Y, a);
        }
        String[] colours = {"red", "yellow", "light_blue", "lime", "pink", "orange", "purple"};
        int[][] balloons = {{-6, 26}, {6, 24}, {-15, 10}, {9, 6}, {-8, -12}, {26, 6}, {-30, 6}, {5, -30}, {-4, -34}, {-34, -5}};
        for (int i = 0; i < balloons.length; i++) balloon(balloons[i][0], balloons[i][1], colours[i % colours.length]);
        for (int t = 0; t < 60; t++) {
            int x = r.nextInt(77) - 38, z = r.nextInt(77) - 38;
            if (!plantable(x, z, 3)) continue;
            if (r.nextInt(3) == 0) bush(x, Y, z);
            else oak(x, Y, z);
        }
        meadow(14);
    }

    /** The wheel stands in the x plane: a lit rim, spokes, eight cabins and two A-frames holding the axle. */
    private void ferrisWheel(int cx, int cz) {
        int cy = Y + 19, rad = 13;
        for (int x = cx - 11; x <= cx + 11; x++) for (int z = cz - 5; z <= cz + 5; z++) put(x, Y, z, (x + z) % 2 == 0 ? "smooth_stone" : "polished_andesite");
        keep(cx - 14, cz - 6, cx + 14, cz + 6);
        // the spokes first, the rim over their ends
        for (int i = 0; i < 8; i++) {
            double a = Math.PI / 4 * i;
            line(cx, cy, cz, cx + (int) Math.round(Math.cos(a) * rad), cy + (int) Math.round(Math.sin(a) * rad), cz, "white_concrete");
        }
        for (int d = 0; d < 720; d++) {
            double a = Math.toRadians(d / 2.0);
            int x = cx + (int) Math.round(Math.cos(a) * rad), y = cy + (int) Math.round(Math.sin(a) * rad);
            put(x, y, cz, d % 30 < 4 ? "sea_lantern" : "light_gray_concrete");
        }
        String[] colours = {"red", "yellow", "light_blue", "lime", "orange", "magenta", "cyan", "pink"};
        for (int i = 0; i < 8; i++) {
            double a = Math.PI / 4 * i + Math.PI / 8;
            int x = cx + (int) Math.round(Math.cos(a) * rad), y = cy + (int) Math.round(Math.sin(a) * rad);
            String c = colours[i];
            put(x, y - 1, cz, "iron_chain");
            for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) {
                put(x + dx, y - 2, cz + dz, c + "_wool");
                put(x + dx, y - 5, cz + dz, c + "_concrete");
                if (dx != 0 && dz != 0) {
                    put(x + dx, y - 3, cz + dz, "white_stained_glass");
                    put(x + dx, y - 4, cz + dz, c + "_concrete");
                } else if (dx != 0 || dz != 0) put(x + dx, y - 4, cz + dz, c + "_concrete");
            }
        }
        // the axle and its two frames
        for (int z = cz - 3; z <= cz + 3; z++) put(cx, cy, z, "polished_blackstone");
        for (int side : new int[]{-3, 3}) {
            line(cx - 9, Y + 1, cz + side, cx, cy, cz + side, "iron_block");
            line(cx + 9, Y + 1, cz + side, cx, cy, cz + side, "iron_block");
            line(cx - 5, Y + 8, cz + side, cx + 5, Y + 8, cz + side, "iron_block");
        }
        for (int dx = -1; dx <= 1; dx++) for (int dy = -1; dy <= 1; dy++) if (dx == 0 || dy == 0) put(cx + dx, cy + dy, cz, "red_concrete");
        // the platform to get in from, with a rail
        for (int x = cx - 4; x <= cx + 4; x++) for (int z = cz - 2; z <= cz + 2; z++) put(x, Y + 1, z, "smooth_stone_slab[type=bottom]");
        fenceX(cx - 10, cx - 6, Y + 1, cz + 5, "oak_fence");
        fenceX(cx + 6, cx + 10, Y + 1, cz + 5, "oak_fence");
        booth(cx + 9, cz + 9, "yellow");
    }

    /** The circus tent: striped walls and roof, two king poles, a ring of sand and seats round it, the way in on the south. */
    private void bigTop(int cx, int cz) {
        int rad = 12;
        keep(cx - rad - 2, cz - rad - 2, cx + rad + 2, cz + rad + 2);
        disc(cx, Y, cz, rad, "coarse_dirt");
        disc(cx, Y, cz, 6.4, "sand");
        ring(cx, Y, cz, 6.4, 7.5, "red_concrete");
        for (int dx = -rad - 1; dx <= rad + 1; dx++) for (int dz = -rad - 1; dz <= rad + 1; dz++) {
            double d = Math.hypot(dx, dz);
            boolean way = dz > 0 && Math.abs(dx) <= 2;
            // the seats: two steps of planks, an aisle left open towards the way in
            if (d > 8.5 && d <= 10.5 && !way) put(cx + dx, Y + 1, cz + dz, "spruce_planks");
            if (d > 9.5 && d <= 10.5 && !way) put(cx + dx, Y + 2, cz + dz, "spruce_planks");
            if (d > 10.5 && d <= 11.5 && !way) for (int k = 1; k <= 3; k++) put(cx + dx, Y + k, cz + dz, "spruce_planks");
            if (d > 11.5 && d <= 12.5) {
                String wool = slice(dx, dz, 24) % 2 == 0 ? "red_wool" : "white_wool";
                for (int k = 1; k <= 5; k++) if (!(way && k <= 4)) put(cx + dx, Y + k, cz + dz, wool);
            }
        }
        cone(cx, Y + 6, cz, rad + 1.5, 24, "red_wool", "white_wool");
        for (int side : new int[]{-4, 4}) for (int y = Y + 1; y <= Y + 14; y++) put(cx + side, y, cz, "stripped_spruce_log");
        for (int y = Y + 19; y <= Y + 22; y++) put(cx, y, cz, "dark_oak_fence");
        put(cx + 1, Y + 22, cz, "yellow_wool");
        put(cx + 2, Y + 22, cz, "yellow_wool");
        put(cx + 1, Y + 21, cz, "yellow_wool");
        for (int[] l : new int[][]{{-6, 0}, {6, 0}, {0, -6}, {0, 6}, {0, 0}}) put(cx + l[0], Y + 9, cz + l[1], "lantern[hanging=true]");
        // the porch
        for (int dx = -3; dx <= 3; dx++) for (int dz = rad + 1; dz <= rad + 3; dz++) put(cx + dx, Y + 5, cz + dz, dx % 2 == 0 ? "yellow_wool" : "red_wool");
        for (int side : new int[]{-3, 3}) for (int k = 1; k <= 4; k++) put(cx + side, Y + k, cz + rad + 3, "oak_fence");
        for (int dz = rad - 1; dz <= rad + 6; dz++) for (int dx = -2; dx <= 2; dx++) put(cx + dx, Y, cz + dz, "polished_andesite");
    }

    /** A round platform under a striped roof, eight horses on poles round the lit column. */
    private void carousel(int cx, int cz) {
        keep(cx - 9, cz - 9, cx + 9, cz + 9);
        disc(cx, Y, cz, 8.4, "polished_andesite");
        disc(cx, Y + 1, cz, 6.6, "smooth_stone_slab[type=bottom]");
        ring(cx, Y + 1, cz, 5.6, 6.6, "red_concrete");
        for (int y = Y + 1; y <= Y + 6; y++) put(cx, y, cz, y == Y + 4 ? "sea_lantern" : "quartz_pillar");
        String[] horses = {"white_wool", "brown_wool", "black_wool", "light_gray_wool"};
        for (int i = 0; i < 8; i++) {
            double a = Math.PI / 4 * i;
            int x = cx + (int) Math.round(Math.cos(a) * 4), z = cz + (int) Math.round(Math.sin(a) * 4);
            put(x, Y + 2, z, horses[i % 4]);
            for (int y = Y + 3; y <= Y + 6; y++) put(x, y, z, "oak_fence");
            int lx = cx + (int) Math.round(Math.cos(a) * 6), lz = cz + (int) Math.round(Math.sin(a) * 6);
            put(lx, Y + 6, lz, "lantern[hanging=true]");
        }
        cone(cx, Y + 7, cz, 7.5, 16, "yellow_wool", "light_blue_wool");
        put(cx, Y + 15, cz, "gold_block");
    }

    /** A dark floor between hazard stripes, cars on it, a flat striped roof on iron posts. */
    private void bumperCars(int x1, int z1, int x2, int z2) {
        keep(x1 - 1, z1 - 1, x2 + 1, z2 + 1);
        for (int x = x1; x <= x2; x++) for (int z = z1; z <= z2; z++) {
            boolean edge = x == x1 || x == x2 || z == z1 || z == z2;
            put(x, Y, z, edge ? "smooth_stone" : "polished_blackstone");
            // two ways in, towards the plaza
            boolean way = z == z1 && Math.abs(x - (x1 + 4)) <= 1 || x == x1 && Math.abs(z - (z1 + 4)) <= 1;
            if (edge && !way) put(x, Y + 1, z, (x + z) % 2 == 0 ? "yellow_concrete" : "black_concrete");
            put(x, Y + 6, z, (x - x1) / 2 % 2 == 0 ? "cyan_wool" : "white_wool");
            if (edge) put(x, Y + 5, z, "white_concrete");
        }
        for (int x = x1; x <= x2; x += 6) for (int z = z1; z <= z2; z += 8) if (x == x1 || x == x2 || z == z1 || z == z2) for (int y = Y + 2; y <= Y + 4; y++) put(x, y, z, "iron_block");
        for (int z : new int[]{z1, z2}) for (int y = Y + 2; y <= Y + 4; y++) put(x2, y, z, "iron_block");
        for (int x = x1 + 3; x < x2; x += 4) for (int z = z1 + 4; z < z2; z += 4) put(x, Y + 5, z, "lantern[hanging=true]");
        String[] colours = {"red", "blue", "yellow", "lime", "orange", "purple"};
        int[][] cars = {{x1 + 4, z1 + 9}, {x1 + 9, z1 + 5}, {x1 + 13, z1 + 11}, {x1 + 6, z1 + 13}, {x1 + 14, z1 + 3}, {x1 + 10, z1 + 9}};
        for (int i = 0; i < cars.length; i++) {
            int x = cars[i][0], z = cars[i][1];
            boolean alongX = i % 2 == 0;
            put(x, Y + 1, z, colours[i] + "_concrete");
            put(x + (alongX ? 1 : 0), Y + 1, z + (alongX ? 0 : 1), colours[i] + "_concrete");
            put(x, Y + 2, z, "oak_fence");
        }
    }

    /** A lattice tower with a ladder up the middle, a ring of seats part way up and a lit cap. */
    private void dropTower(int cx, int cz) {
        keep(cx - 5, cz - 5, cx + 5, cz + 5);
        for (int x = cx - 4; x <= cx + 4; x++) for (int z = cz - 4; z <= cz + 4; z++) put(x, Y, z, "polished_andesite");
        int top = Y + 32;
        for (int y = Y + 1; y <= top; y++) {
            for (int[] c : new int[][]{{-1, -1}, {1, -1}, {-1, 1}, {1, 1}}) put(cx + c[0], y, cz + c[1], (y - Y) % 8 < 4 ? "white_concrete" : "red_concrete");
            put(cx, y, cz - 1, "iron_block");
            put(cx, y, cz, "ladder[facing=south]");
            if ((y - Y) % 4 == 0) {
                put(cx - 1, y, cz, "iron_block");
                put(cx + 1, y, cz, "iron_block");
            }
        }
        // the seats: a ring hanging round the tower
        int seat = Y + 19;
        for (int dx = -3; dx <= 3; dx++) for (int dz = -3; dz <= 3; dz++) {
            int m = Math.max(Math.abs(dx), Math.abs(dz));
            if (m == 3) put(cx + dx, seat, cz + dz, "red_concrete");
            if (m == 2) {
                put(cx + dx, seat, cz + dz, "black_concrete");
                put(cx + dx, seat + 1, cz + dz, "black_concrete");
            }
        }
        for (int dx = -2; dx <= 2; dx++) for (int dz = -2; dz <= 2; dz++) if (Math.max(Math.abs(dx), Math.abs(dz)) == 2) put(cx + dx, top + 1, cz + dz, "red_concrete");
        for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) if (dx != 0 || dz != 0) put(cx + dx, top + 1, cz + dz, "smooth_stone");
        put(cx, top + 1, cz, "ladder[facing=south]");
        for (int dx = -2; dx <= 2; dx++) for (int dz = -2; dz <= 2; dz++) if (Math.max(Math.abs(dx), Math.abs(dz)) == 2 && (dx + dz) % 2 == 0) put(cx + dx, top + 2, cz + dz, "sea_lantern");
        fenceX(cx - 4, cx + 4, Y + 1, cz - 4, "oak_fence");
        fenceX(cx - 4, cx + 4, Y + 1, cz + 4, "oak_fence");
        fenceZ(cx + 4, Y + 1, cz - 4, cz + 4, "oak_fence");
        fenceZ(cx - 4, Y + 1, cz - 4, cz + 4, "oak_fence");
        for (int dz = -1; dz <= 1; dz++) clear(cx - 4, Y + 1, cz + dz);
    }

    /** Two striped pylons and a lit beam between them. */
    private void gate(int cx, int cz) {
        keep(cx - 7, cz - 2, cx + 7, cz + 2);
        for (int side : new int[]{-1, 1}) {
            int px = cx + side * 5;
            for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) {
                for (int y = Y + 1; y <= Y + 9; y++) put(px + dx, y, cz + dz, (y - Y) % 4 < 2 ? "red_wool" : "white_wool");
                put(px + dx, Y + 10, cz + dz, "yellow_wool");
            }
            put(px, Y + 11, cz, "yellow_wool");
            put(px, Y + 12, cz, "sea_lantern");
        }
        for (int x = cx - 3; x <= cx + 3; x++) {
            put(x, Y + 8, cz, "yellow_concrete");
            put(x, Y + 9, cz, x % 2 == 0 ? "sea_lantern" : "red_concrete");
            put(x, Y + 7, cz, "lantern[hanging=true]");
        }
    }

    /** A little ticket booth: a counter, a window and a pointed cap. */
    private void booth(int cx, int cz, String colour) {
        for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) {
            put(cx + dx, Y, cz + dz, "smooth_stone");
            boolean edge = dx != 0 || dz != 0;
            if (edge) {
                put(cx + dx, Y + 1, cz + dz, colour + "_concrete");
                boolean corner = dx != 0 && dz != 0;
                put(cx + dx, Y + 2, cz + dz, corner ? "white_concrete" : "glass");
                put(cx + dx, Y + 3, cz + dz, "white_concrete");
            }
        }
        clear(cx, Y + 1, cz - 1);
        clear(cx, Y + 2, cz - 1);
        for (int dx = -2; dx <= 2; dx++) for (int dz = -2; dz <= 2; dz++) put(cx + dx, Y + 4, cz + dz, colour + "_wool");
        for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) put(cx + dx, Y + 5, cz + dz, "white_wool");
        put(cx, Y + 6, cz, colour + "_wool");
    }

    // ---------------------------------------------------------------- 2. the western town

    /** Nothing stands on or over the ground within rad. */
    boolean free(int x, int z, int rad) {
        for (int dx = -rad; dx <= rad; dx++) for (int dz = -rad; dz <= rad; dz++) {
            int ax = x + dx, az = z + dz;
            if (Math.abs(ax) > HALF || Math.abs(az) > HALF) return false;
            for (int k = 1; k <= 5; k++) if (has(ax, gy(ax, az) + k, az)) return false;
        }
        return true;
    }

    void western() {
        for (int x = -HALF; x <= HALF; x++) for (int z = -HALF; z <= HALF; z++)
            earth(x, z, 0, patch(x, z, "red_sand", "red_sand", "coarse_dirt", "red_sand", "smooth_red_sandstone", "orange_terracotta"), "red_sandstone");
        // the main street and a lane across it
        for (int a = -39; a <= 39; a++) {
            for (int b = -4; b <= 4; b++) put(a, Y, b, patch(a, b, "coarse_dirt", "dirt_path", "packed_mud", "coarse_dirt"));
            for (int b = -2; b <= 2; b++) if (Math.abs(a) > 4) put(b, Y, a, patch(b, a, "coarse_dirt", "dirt_path", "coarse_dirt"));
        }
        mesa(-29, -29, 12.5, 17);
        mesa(-37, -12, 3.6, 8);
        mine();

        // north side of the street, the fronts face south
        int m = shop(-30, -16, -6, -1, 12, 2, "spruce_planks", "dark_oak_log", "dark_oak_planks", true);
        saloon(-30, -16, -18, -6);
        m = shop(-13, -4, -6, -1, 10, 1, "oak_planks", "oak_log", "birch_planks", false);
        for (int x = -12; x <= -9; x++) put(x, Y + 1, -14, x % 2 == 0 ? "barrel[facing=up]" : "chest[facing=south]");
        put(-6, Y + 1, -10, "hay_block");
        put(-6, Y + 1, -11, "barrel[facing=up]");
        m = shop(4, 14, -6, -1, 10, 2, "bricks", "stone_bricks", "stone_bricks", false);
        for (int x = 5; x <= 13; x++) if (x != 9) put(x, Y + 1, -11, "polished_andesite");
        for (int x = 5; x <= 13; x++) if (x != 9) put(x, Y + 2, -11, "iron_bars[east=true,west=true]");
        put(12, Y + 1, -14, "gold_block");
        put(11, Y + 1, -14, "gold_block");
        put(12, Y + 2, -14, "gold_block");
        m = shop(17, 26, -6, -1, 9, 1, "oak_planks", "spruce_log", "spruce_planks", false);
        // the cells of the sheriff's office
        for (int z = -14; z <= -11; z++) put(22, Y + 1, z, "iron_bars[north=true,south=true]");
        for (int z = -14; z <= -11; z++) put(22, Y + 2, z, "iron_bars[north=true,south=true]");
        for (int z = -14; z <= -11; z++) put(22, Y + 3, z, "iron_bars[north=true,south=true]");
        for (int x = 18; x <= 21; x++) for (int k = 1; k <= 3; k++) put(x, Y + k, -10, k == 2 || x != 20 ? "iron_bars[east=true,west=true]" : "iron_bars[east=true,west=true]");
        clear(20, Y + 1, -10);
        clear(20, Y + 2, -10);

        // south side, the fronts face north
        m = shop(-30, -18, 6, 1, 11, 2, "birch_planks", "spruce_log", "spruce_planks", false);
        for (int z = 9; z <= 15; z += 3) {
            put(-29, Y + 5, z, "red_bed[part=head,facing=west]");
            put(-28, Y + 5, z, "red_bed[part=foot,facing=west]");
        }
        smithy(-14, -6, 6, 14);
        stable(5, 19, 6, 19);
        m = shop(22, 30, 6, 1, 8, 1, "dark_oak_planks", "dark_oak_log", "spruce_planks", false);
        put(24, Y + 1, 12, "oak_planks");
        put(25, Y + 1, 12, "oak_planks");
        put(27, Y + 1, 12, "spruce_planks");
        put(28, Y + 1, 12, "spruce_planks");

        chapel(24, 32, -36, -24);
        waterTower(-31, 29);
        corral(-22, 24, -8, 36);
        windPump(31, 31);
        graveyard(12, 25, 24, 36);

        // the street: troughs, hitching rails, barrels, a wagon, lamps
        for (int[] t : new int[][]{{-22, -3}, {9, -3}, {-24, 3}, {12, 3}}) {
            put(t[0], Y + 1, t[1], "water_cauldron[level=3]");
            put(t[0] + 1, Y + 1, t[1], "water_cauldron[level=3]");
            fenceX(t[0] + 3, t[0] + 6, Y + 1, t[1], "spruce_fence");
        }
        for (int[] b : new int[][]{{-15, -4}, {-3, -4}, {15, -4}, {27, -4}, {-17, 4}, {-5, 4}, {20, 4}, {31, 4}}) {
            put(b[0], Y + 1, b[1], "barrel[facing=up]");
            if ((b[0] & 1) == 0) put(b[0], Y + 2, b[1], "barrel[facing=up]");
        }
        wagon(1, 0);
        for (int x : new int[]{-34, -2, 2, 34}) for (int z : new int[]{-5, 5}) {
            for (int k = 1; k <= 3; k++) put(x, Y + k, z, "spruce_fence");
            put(x, Y + 4, z, "lantern[hanging=false]");
        }
        // cacti and dry brush wherever there is room
        for (int t = 0; t < 260; t++) {
            int x = r.nextInt(77) - 38, z = r.nextInt(77) - 38;
            if (!free(x, z, 1) || Math.abs(z) <= 5 || Math.abs(x) <= 3) continue;
            String top = plan.get(pack(x, Y, z)).getMaterial().name();
            if (!top.equals("RED_SAND")) continue;
            if (t % 3 == 0) {
                int h = 1 + r.nextInt(3);
                for (int k = 1; k <= h; k++) put(x, Y + k, z, "cactus");
            } else put(x, Y + 1, z, t % 3 == 1 ? "dead_bush" : "short_dry_grass");
        }
    }

    /** A table mountain in bands of baked clay, wider and ragged at the foot. */
    private void mesa(int cx, int cz, double rad, int height) {
        String[] bands = {"terracotta", "orange_terracotta", "red_terracotta", "orange_terracotta", "white_terracotta", "red_terracotta", "yellow_terracotta", "terracotta", "brown_terracotta", "orange_terracotta", "red_terracotta", "light_gray_terracotta", "orange_terracotta", "terracotta"};
        int n = (int) rad + 3;
        keep(cx - n, cz - n, cx + n, cz + n);
        for (int dx = -n; dx <= n; dx++) for (int dz = -n; dz <= n; dz++) {
            int x = cx + dx, z = cz + dz;
            if (Math.abs(x) > HALF || Math.abs(z) > HALF) continue;
            double d = Math.hypot(dx, dz) / (rad + (noise(x, z, 4) - 0.5) * 3);
            if (d >= 1.15) continue;
            // steep sides in three steps, a flat top
            int h = d < 0.72 ? height : d < 0.88 ? height * 2 / 3 : d < 1.02 ? height / 3 : 1;
            h += d < 0.72 && noise(x, z, 3) > 0.7 ? 1 : 0;
            for (int k = 1; k <= h; k++) put(x, Y + k, z, k == h && d < 0.72 ? patch(x, z, "red_sand", "orange_terracotta", "red_sand") : bands[k % bands.length]);
        }
    }

    /** The mine: a timbered tunnel into the east face of the big mesa and a track out of it. */
    private void mine() {
        for (int x = -29; x <= -15; x++) for (int z = -30; z <= -28; z++) {
            for (int k = 1; k <= 3; k++) clear(x, Y + k, z);
            put(x, Y, z, "gravel");
        }
        for (int x = -28; x <= -16; x += 3) {
            for (int k = 1; k <= 3; k++) {
                put(x, Y + k, -31, "dark_oak_log");
                put(x, Y + k, -27, "dark_oak_log");
            }
            for (int z = -31; z <= -27; z++) put(x, Y + 4, z, "dark_oak_planks");
        }
        for (int x = -29; x <= -8; x++) {
            put(x, Y, -29, "gravel");
            put(x, Y + 1, -29, "rail[shape=east_west]");
        }
        put(-29, Y + 1, -30, "lantern[hanging=false]");
        put(-24, Y + 3, -29, "lantern[hanging=true]");
        // ore carts left on the siding and a heap of spoil
        put(-9, Y + 1, -32, "barrel[facing=up]");
        put(-10, Y + 1, -32, "coal_block");
        put(-11, Y + 1, -32, "raw_iron_block");
        put(-10, Y + 2, -32, "raw_gold_block");
        put(-12, Y + 1, -28, "gravel");
        put(-13, Y + 1, -28, "gravel");
        put(-13, Y + 1, -27, "cobblestone");
    }

    /**
     * A western building from x1 to x2, its front in the row zf, the body going dir (-1 north, 1 south) for depth:
     * a boarded frame with windows, floors with a ladder through them up to the flat roof, a tall false front and a
     * boardwalk under an awning (a balcony when it has two floors). Returns the x of the door.
     */
    private int shop(int x1, int x2, int zf, int dir, int depth, int floors, String wall, String post, String front, boolean wide) {
        int zb = zf + dir * depth, zmin = Math.min(zf, zb), zmax = Math.max(zf, zb), top = Y + floors * 4, mx = (x1 + x2) / 2;
        keep(x1 - 1, zmin - 3, x2 + 1, zmax + 3);
        // whatever rock reaches this far makes room
        for (int x = x1; x <= x2; x++) for (int z = zmin - 2; z <= zmax + 2; z++) for (int y = Y + 1; y <= top + 8; y++) clear(x, y, z);
        for (int x = x1; x <= x2; x++) for (int z = zmin; z <= zmax; z++) {
            boolean edge = x == x1 || x == x2 || z == zmin || z == zmax, corner = (x == x1 || x == x2) && (z == zmin || z == zmax);
            put(x, Y, z, "spruce_planks");
            for (int f = 0; f < floors; f++) {
                int base = Y + f * 4;
                if (edge) for (int k = 1; k <= 3; k++) put(x, base + k, z, corner ? post : wall);
                put(x, base + 4, z, edge ? "dark_oak_planks" : f == floors - 1 ? patch(x, z, "oak_planks", "spruce_planks", "oak_planks", "birch_planks") : "spruce_planks");
            }
        }
        String paneX = "glass_pane[east=true,west=true]", paneZ = "glass_pane[north=true,south=true]";
        for (int f = 0; f < floors; f++) {
            int base = Y + f * 4;
            for (int x = x1 + 2; x <= x2 - 2; x += 3) {
                if (!(f == 0 && Math.abs(x - mx) <= 1)) put(x, base + 2, zf, paneX);
                put(x, base + 2, zb, paneX);
            }
            for (int z = zmin + 2; z <= zmax - 2; z += 3) {
                put(x1, base + 2, z, paneZ);
                put(x2, base + 2, z, paneZ);
            }
        }
        // the door
        String wood = wall.endsWith("_planks") ? wall.replace("_planks", "") : "dark_oak";
        String facing = dir < 0 ? "north" : "south";
        if (wide) {
            for (int x = mx; x <= mx + 1; x++) for (int k = 1; k <= 3; k++) clear(x, Y + k, zf);
        } else {
            put(mx, Y + 1, zf, wood + "_door[half=lower,facing=" + facing + "]");
            put(mx, Y + 2, zf, wood + "_door[half=upper,facing=" + facing + "]");
        }
        // the false front, higher in the middle
        for (int x = x1; x <= x2; x++) {
            boolean mid = x >= x1 + 2 && x <= x2 - 2;
            put(x, top + 1, zf, "dark_oak_planks".equals(front) ? "spruce_planks" : "dark_oak_planks");
            put(x, top + 2, zf, front);
            if (mid) put(x, top + 3, zf, front);
            put(x, top + (mid ? 4 : 3), zf, "dark_oak_slab[type=bottom]");
        }
        // the boardwalk and its awning, a balcony over it when there is an upper floor
        int p1 = zf - dir, p2 = zf - 2 * dir;
        for (int x = x1; x <= x2; x++) for (int z : new int[]{p1, p2}) {
            put(x, Y + 1, z, "spruce_slab[type=bottom]");
            put(x, Y + 4, z, floors >= 2 ? "spruce_planks" : "spruce_slab[type=top]");
            if (floors >= 2) put(x, Y + 8, z, "spruce_slab[type=top]");
        }
        for (int x = x1; x <= x2; x++) {
            boolean postHere = x == x1 || x == x2 || (x - x1) % 4 == 0 && Math.abs(x - mx) > 1;
            if (postHere) for (int k = 1; k <= 3; k++) put(x, Y + k, p2, "spruce_fence");
            if (floors >= 2) {
                if (postHere) for (int k = 5; k <= 7; k++) put(x, Y + k, p2, "spruce_fence");
                else put(x, Y + 5, p2, "spruce_fence");
            }
        }
        if (floors >= 2) {
            put(x1, Y + 5, p1, "spruce_fence");
            put(x2, Y + 5, p1, "spruce_fence");
            clear(mx, Y + 5, zf);
            clear(mx, Y + 6, zf);
        }
        // the ladder up the back wall, through the floors and out onto the roof
        int zi = zb - dir;
        for (int y = Y + 1; y <= top; y++) put(x2 - 1, y, zi, "ladder[facing=" + (dir < 0 ? "south" : "north") + "]");
        put(x1 + 1, top + 1, zb - dir, "barrel[facing=up]");
        return mx;
    }

    /** What makes the big building a saloon: a bar, tables, a piano and a stair of crates of bottles. */
    private void saloon(int x1, int x2, int z1, int z2) {
        for (int x = x1 + 2; x <= x1 + 8; x++) {
            put(x, Y + 1, z1 + 3, "dark_oak_planks");
            if (x % 2 == 0) put(x, Y + 2, z1 + 3, "flower_pot");
        }
        for (int x = x1 + 2; x <= x1 + 8; x += 2) put(x, Y + 1, z1 + 1, "barrel[facing=south]");
        for (int[] t : new int[][]{{x2 - 4, z2 - 4}, {x2 - 4, z1 + 4}, {x1 + 4, z2 - 4}}) {
            put(t[0], Y + 1, t[1], "spruce_fence");
            put(t[0], Y + 2, t[1], "spruce_pressure_plate");
            put(t[0] + 1, Y + 1, t[1], "spruce_stairs[facing=west]");
            put(t[0] - 1, Y + 1, t[1], "spruce_stairs[facing=east]");
        }
        put(x2 - 1, Y + 1, z1 + 6, "note_block");
        put(x2 - 1, Y + 1, z1 + 7, "note_block");
    }

    /** Open to the street: a stone back and sides, a forge, an anvil, a lean-to roof on posts. */
    private void smithy(int x1, int x2, int z1, int z2) {
        keep(x1 - 1, z1 - 2, x2 + 1, z2 + 1);
        for (int x = x1; x <= x2; x++) for (int z = z1; z <= z2; z++) {
            put(x, Y, z, patch(x, z, "cobblestone", "stone", "andesite"));
            boolean wall = x == x1 || x == x2 || z == z2;
            if (wall) for (int k = 1; k <= 3; k++) put(x, Y + k, z, k == 2 && (x + z) % 3 == 0 && z != z2 ? "cobblestone_wall" : patch(x, z + k, "cobblestone", "stone_bricks", "cobblestone"));
        }
        for (int x = x1 - 1; x <= x2 + 1; x++) for (int z = z1 - 1; z <= z2 + 1; z++) {
            int k = 4 + (z - z1 + 1) / 4;
            put(x, Y + k, z, "dark_oak_slab[type=bottom]");
        }
        for (int x : new int[]{x1, x2}) for (int k = 1; k <= 3; k++) put(x, Y + k, z1, "dark_oak_log");
        box(x2 - 3, Y + 1, z2 - 2, x2 - 1, Y + 1, z2 - 1, "stone_bricks");
        put(x2 - 2, Y + 2, z2 - 1, "campfire");
        put(x2 - 1, Y + 2, z2 - 1, "blast_furnace[facing=north]");
        for (int k = 2; k <= 6; k++) put(x2 - 1, Y + k, z2, "bricks");
        put(x1 + 2, Y + 1, z1 + 3, "anvil");
        put(x1 + 1, Y + 1, z2 - 1, "water_cauldron[level=3]");
        put(x1 + 4, Y + 1, z1 + 4, "grindstone");
    }

    /** A red barn with a pitched roof, big doors open to the street, stalls and hay inside. */
    private void stable(int x1, int x2, int z1, int z2) {
        keep(x1 - 2, z1 - 2, x2 + 2, z2 + 2);
        int mx = (x1 + x2) / 2;
        for (int x = x1; x <= x2; x++) for (int z = z1; z <= z2; z++) {
            boolean edge = x == x1 || x == x2 || z == z1 || z == z2, corner = (x == x1 || x == x2) && (z == z1 || z == z2);
            put(x, Y, z, patch(x, z, "coarse_dirt", "packed_mud", "hay_block", "coarse_dirt"));
            if (edge) for (int k = 1; k <= 5; k++) put(x, Y + k, z, corner || k == 5 ? "stripped_spruce_log" : "red_terracotta");
        }
        for (int x = mx - 2; x <= mx + 2; x++) for (int k = 1; k <= 4; k++) clear(x, Y + k, z1);
        for (int x = mx - 3; x <= mx + 3; x += 6) for (int k = 1; k <= 5; k++) put(x, Y + k, z1, "stripped_spruce_log");
        roof(x1, z1, x2, z2, Y + 6, "dark_oak", true, "red_terracotta");
        // the loft over the back half, with a ladder, and the stalls under it
        for (int x = x1 + 1; x <= x2 - 1; x++) for (int z = z1 + 6; z <= z2 - 1; z++) put(x, Y + 5, z, "spruce_planks");
        for (int y = Y + 1; y <= Y + 5; y++) put(x1 + 1, y, z1 + 5, "ladder[facing=north]");
        put(x1 + 1, Y + 5, z1 + 6, "spruce_planks");
        for (int y = Y + 1; y <= Y + 5; y++) put(x1 + 1, y, z1 + 6, "spruce_planks");
        for (int x = x1 + 4; x <= x2 - 3; x += 4) fenceZ(x, Y + 1, z2 - 4, z2 - 1, "spruce_fence");
        for (int x = x1 + 2; x <= x2 - 2; x += 3) put(x, Y + 6, z2 - 2, "hay_block");
        put(x2 - 1, Y + 1, z1 + 2, "hay_block");
        put(x2 - 1, Y + 2, z1 + 2, "hay_block");
        put(x2 - 2, Y + 1, z1 + 2, "hay_block");
        put(x2 - 1, Y + 1, z1 + 3, "hay_block");
    }

    /** A whitewashed chapel: the ridge runs north-south, a square steeple over the door at the south end. */
    private void chapel(int x1, int x2, int z1, int z2) {
        keep(x1 - 2, z1 - 2, x2 + 2, z2 + 4);
        int mx = (x1 + x2) / 2;
        for (int x = x1; x <= x2; x++) for (int z = z1; z <= z2; z++) {
            boolean edge = x == x1 || x == x2 || z == z1 || z == z2, corner = (x == x1 || x == x2) && (z == z1 || z == z2);
            put(x, Y, z, "spruce_planks");
            if (edge) for (int k = 1; k <= 5; k++) put(x, Y + k, z, corner ? "stripped_birch_log" : "white_terracotta");
        }
        for (int z = z1 + 2; z <= z2 - 2; z += 3) for (int x : new int[]{x1, x2}) {
            put(x, Y + 2, z, "glass_pane[north=true,south=true]");
            put(x, Y + 3, z, "glass_pane[north=true,south=true]");
        }
        roof(x1, z1, x2, z2, Y + 6, "spruce", false, "white_terracotta");
        // the steeple
        for (int x = mx - 1; x <= mx + 1; x++) for (int z = z2 + 1; z <= z2 + 3; z++) {
            boolean edge = x != mx || z != z2 + 2;
            put(x, Y, z, "spruce_planks");
            for (int k = 1; k <= 13; k++) if (edge) put(x, Y + k, z, (x != mx && z != z2 + 2) ? "stripped_birch_log" : k >= 10 && k <= 11 ? "air" : "white_terracotta");
            put(x, Y + 14, z, "spruce_planks");
        }
        for (int x = mx - 2; x <= mx + 2; x++) for (int z = z2; z <= z2 + 4; z++) put(x, Y + 15, z, "spruce_slab[type=bottom]");
        for (int x = mx - 1; x <= mx + 1; x++) for (int z = z2 + 1; z <= z2 + 3; z++) put(x, Y + 16, z, "spruce_planks");
        put(mx, Y + 17, z2 + 2, "spruce_planks");
        put(mx, Y + 18, z2 + 2, "birch_fence");
        put(mx, Y + 19, z2 + 2, "birch_fence");
        put(mx, Y + 12, z2 + 2, "bell[attachment=ceiling,facing=north]");
        put(mx, Y + 13, z2 + 2, "spruce_planks");
        // the way in: through the steeple into the nave
        for (int k = 1; k <= 2; k++) {
            clear(mx, Y + k, z2 + 3);
            clear(mx, Y + k, z2);
        }
        put(mx, Y + 1, z2 + 3, "spruce_door[half=lower,facing=north]");
        put(mx, Y + 2, z2 + 3, "spruce_door[half=upper,facing=north]");
        for (int z = z1 + 3; z <= z2 - 2; z += 2) for (int x = x1 + 1; x <= x2 - 1; x++) if (x != mx) put(x, Y + 1, z, "spruce_stairs[facing=north]");
        put(mx, Y + 1, z1 + 1, "lectern[facing=south]");
    }

    /** A plank tank full of water on four braced legs, under a cap. */
    private void waterTower(int cx, int cz) {
        keep(cx - 5, cz - 5, cx + 5, cz + 5);
        for (int[] c : new int[][]{{-2, -2}, {2, -2}, {-2, 2}, {2, 2}}) for (int y = Y + 1; y <= Y + 9; y++) put(cx + c[0], y, cz + c[1], "dark_oak_log");
        for (int y : new int[]{Y + 4, Y + 8}) {
            fenceX(cx - 2, cx + 2, y, cz - 2, "dark_oak_fence");
            fenceX(cx - 2, cx + 2, y, cz + 2, "dark_oak_fence");
            fenceZ(cx - 2, y, cz - 2, cz + 2, "dark_oak_fence");
            fenceZ(cx + 2, y, cz - 2, cz + 2, "dark_oak_fence");
            for (int[] c : new int[][]{{-2, -2}, {2, -2}, {-2, 2}, {2, 2}}) put(cx + c[0], y, cz + c[1], "dark_oak_log");
        }
        disc(cx, Y + 10, cz, 4.2, "dark_oak_planks");
        for (int y = Y + 11; y <= Y + 15; y++) {
            ring(cx, y, cz, 2.9, 4.2, y == Y + 11 || y == Y + 15 ? "dark_oak_planks" : "oak_planks");
            if (y < Y + 15) disc(cx, y, cz, 2.9, "water");
        }
        cone(cx, Y + 16, cz, 5.2, 1, "spruce_planks", "spruce_planks");
        for (int y = Y + 1; y <= Y + 10; y++) put(cx - 2, y, cz - 1, "ladder[facing=north]");
        for (int y = Y + 1; y <= Y + 10; y++) put(cx - 2, y, cz, "dark_oak_log");
    }

    /** A fenced yard with a trough, hay and a shelter. */
    private void corral(int x1, int z1, int x2, int z2) {
        fenceX(x1, x2, Y + 1, z1, "spruce_fence");
        fenceX(x1, x2, Y + 1, z2, "spruce_fence");
        fenceZ(x1, Y + 1, z1, z2, "spruce_fence");
        fenceZ(x2, Y + 1, z1, z2, "spruce_fence");
        clear(x1 + 3, Y + 1, z1);
        clear(x1 + 4, Y + 1, z1);
        for (int x = x1 + 1; x < x2; x++) for (int z = z1 + 1; z < z2; z++) put(x, Y, z, patch(x, z, "coarse_dirt", "packed_mud", "coarse_dirt", "hay_block"));
        for (int x = x2 - 5; x <= x2 - 1; x++) for (int z = z2 - 4; z <= z2 - 1; z++) put(x, Y + 4, z, "spruce_slab[type=bottom]");
        for (int[] c : new int[][]{{x2 - 5, z2 - 4}, {x2 - 1, z2 - 4}}) for (int k = 1; k <= 3; k++) put(c[0], Y + k, c[1], "spruce_fence");
        put(x1 + 2, Y + 1, z2 - 2, "water_cauldron[level=3]");
        put(x1 + 3, Y + 1, z2 - 2, "water_cauldron[level=3]");
        put(x2 - 2, Y + 1, z2 - 2, "hay_block");
        put(x2 - 3, Y + 1, z2 - 2, "hay_block");
        put(x2 - 2, Y + 2, z2 - 2, "hay_block");
    }

    /** A thin lattice mast with a fan at the top and a pump at its foot. */
    private void windPump(int cx, int cz) {
        keep(cx - 4, cz - 4, cx + 4, cz + 4);
        for (int[] c : new int[][]{{-2, -2}, {2, -2}, {-2, 2}, {2, 2}}) line(cx + c[0], Y + 1, cz + c[1], cx + c[0] / 2, Y + 10, cz + c[1] / 2, "spruce_fence");
        for (int y = Y + 1; y <= Y + 12; y++) put(cx, y, cz, y == Y + 1 ? "water_cauldron[level=3]" : y < Y + 10 ? "iron_bars" : "spruce_log");
        for (int i = 0; i < 8; i++) {
            double a = Math.PI / 4 * i;
            line(cx, Y + 12, cz + 1, cx + (int) Math.round(Math.cos(a) * 3), Y + 12 + (int) Math.round(Math.sin(a) * 3), cz + 1, i % 2 == 0 ? "white_concrete" : "light_gray_concrete");
        }
        put(cx, Y + 12, cz + 1, "red_concrete");
        put(cx, Y + 12, cz - 1, "spruce_planks");
        put(cx, Y + 12, cz - 2, "red_concrete");
        put(cx, Y + 13, cz - 2, "red_concrete");
    }

    /** Boot Hill: a fence, a dead tree, rows of headstones. */
    private void graveyard(int x1, int z1, int x2, int z2) {
        fenceX(x1, x2, Y + 1, z1, "dark_oak_fence");
        fenceX(x1, x2, Y + 1, z2, "dark_oak_fence");
        fenceZ(x1, Y + 1, z1, z2, "dark_oak_fence");
        fenceZ(x2, Y + 1, z1, z2, "dark_oak_fence");
        clear((x1 + x2) / 2, Y + 1, z1);
        for (int x = x1 + 2; x <= x2 - 2; x += 3) for (int z = z1 + 3; z <= z2 - 2; z += 4) {
            put(x, Y, z, "coarse_dirt");
            put(x, Y, z + 1, "coarse_dirt");
            put(x, Y + 1, z - 1, (x + z) % 2 == 0 ? "cobblestone_wall" : "stone_brick_wall");
        }
        int tx = x2 - 2, tz = z1 + 2;
        for (int k = 1; k <= 5; k++) put(tx, Y + k, tz, "dark_oak_log");
        put(tx - 1, Y + 4, tz, "dark_oak_fence");
        put(tx + 1, Y + 5, tz, "dark_oak_fence");
        put(tx, Y + 6, tz, "dark_oak_fence");
    }

    /** A covered wagon left in the street. */
    private void wagon(int cx, int cz) {
        for (int dx = -2; dx <= 2; dx++) for (int dz = -1; dz <= 1; dz++) {
            put(cx + dx, Y + 2, cz + dz, "spruce_slab[type=bottom]");
            if (Math.abs(dz) == 1 && Math.abs(dx) < 2) put(cx + dx, Y + 3, cz + dz, "white_wool");
            if (dz == 0 && Math.abs(dx) < 2) put(cx + dx, Y + 4, cz, "white_wool");
        }
        for (int dx : new int[]{-2, 2}) for (int dz : new int[]{-1, 1}) put(cx + dx, Y + 1, cz + dz, "dark_oak_fence");
        put(cx + 3, Y + 2, cz, "spruce_fence");
        put(cx + 4, Y + 2, cz, "spruce_fence");
    }

    // ---------------------------------------------------------------- 3. the viking fjord

    /** How far the fjord reaches either side of x = 0 at row z (0 where there is no water). */
    private int fjord(int z) {
        if (z < -2) return 0;
        double w = 4 + (z + 2) * 0.16 + Math.sin(z * 0.35) * 1.2;
        return (int) Math.round(w);
    }

    void viking() {
        for (int x = -HALF; x <= HALF; x++) for (int z = -HALF; z <= HALF; z++) {
            int w = fjord(z);
            if (w > 0 && Math.abs(x) <= w) {
                earth(x, z, -3, "gravel", "stone");
                for (int y = Y - 2; y <= Y; y++) put(x, y, z, "water");
            } else if (w > 0 && Math.abs(x) == w + 1) {
                earth(x, z, 0, patch(x, z, "stone", "andesite", "cobblestone", "gravel"), "stone");
            } else {
                double n = noise(x, z, 8);
                earth(x, z, 0, n > 0.76 ? "podzol" : n < 0.18 ? "coarse_dirt" : "grass_block", "dirt");
            }
        }
        // the fjord's end: a gravel beach where the boats come up
        for (int x = -6; x <= 6; x++) for (int z = -6; z <= -3; z++) put(x, Y, z, patch(x, z, "gravel", "sand", "gravel"));
        // rock outcrops along the shore
        for (int[] b : new int[][]{{-11, 14}, {12, 20}, {-12, 30}, {13, 33}}) boulder(b[0], Y, b[1], 2);

        longhouse(-13, 13, -30, -20);
        longship(0, 12, 30);
        pier(-8, 4, 34, -1);
        pier(8, 6, 30, 1);
        watchtower(30, -30);
        for (int[] h : new int[][]{{-28, -6, 4, 3}, {-28, 8, 3, 4}, {-27, 23, 4, 3}, {24, -10, 3, 4}, {25, 8, 4, 3}, {26, 23, 3, 4}}) hut(h[0], h[1], h[2], h[3]);
        // the palisade round the whole island, gates on the east and west and the fjord left open
        for (int a = -34; a <= 34; a++) {
            stake(a, -34);
            if (Math.abs(a) > fjord(34) + 1) stake(a, 34);
            if (Math.abs(a) > 2) {
                stake(-34, a);
                stake(34, a);
            }
        }
        for (int[] g : new int[][]{{-34, -1}, {-34, 3}, {34, -1}, {34, 3}}) for (int k = 1; k <= 6; k++) put(g[0], Y + k, g[1], "spruce_log");
        for (int z = -1; z <= 3; z++) for (int x : new int[]{-34, 34}) put(x, Y + 7, z, "spruce_planks");
        // runestones, a fire pit and drying racks
        for (int[] s : new int[][]{{-6, -12}, {6, -12}, {-17, 3}, {18, -2}}) runestone(s[0], s[1]);
        firePit(0, -12);
        for (int[] d : new int[][]{{-18, 14}, {18, 14}}) rack(d[0], d[1]);
        for (int t = 0; t < 120; t++) {
            int x = r.nextInt(77) - 38, z = r.nextInt(77) - 38;
            if (!plantable(x, z, 2) || Math.abs(x) > 32 || Math.abs(z) > 32) continue;
            if (t % 4 == 0) bush(x, Y, z);
            else spruce(x, Y, z, false);
        }
        meadow(18);
    }

    /** A post of the palisade, sharpened at the top. */
    private void stake(int x, int z) {
        int h = 4 + (Math.floorMod(x * 7 + z * 13, 3) == 0 ? 1 : 0);
        for (int k = 1; k <= h; k++) put(x, Y + k, z, "spruce_log");
        put(x, Y + h + 1, z, "spruce_fence");
    }

    /**
     * The great hall: low log walls, a steep roof that reaches nearly to the ground, crossed boards at the gable
     * ends, a door in each end, a long hearth down the middle, tables and benches, posts holding the roof.
     */
    private void longhouse(int x1, int x2, int z1, int z2) {
        int mz = (z1 + z2) / 2, top = Y + 4;
        for (int x = x1 - 3; x <= x2 + 3; x++) for (int z = z1 - 3; z <= z2 + 3; z++) for (int y = Y + 1; y <= Y + 16; y++) clear(x, y, z);
        keep(x1 - 2, z1 - 2, x2 + 2, z2 + 2);
        for (int x = x1; x <= x2; x++) for (int z = z1; z <= z2; z++) {
            boolean edge = x == x1 || x == x2 || z == z1 || z == z2, corner = (x == x1 || x == x2) && (z == z1 || z == z2);
            put(x, Y, z, edge ? "cobblestone" : "spruce_planks");
            if (edge) for (int k = 1; k <= 3; k++) put(x, Y + k, z, corner ? "stripped_dark_oak_log" : k == 1 ? "cobblestone" : "spruce_log[axis=" + (x == x1 || x == x2 ? "z" : "x") + "]");
        }
        for (int x = x1 + 3; x < x2; x += 4) for (int z : new int[]{z1, z2}) {
            put(x, Y + 2, z, "spruce_trapdoor[facing=" + (z == z1 ? "north" : "south") + ",open=true]");
        }
        roof(x1, z1, x2, z2, top, "dark_oak", true, "spruce_planks");
        // crossed boards over each gable, the old dragon heads
        int ridge = top + (z2 - z1 + 3) / 2;
        for (int x : new int[]{x1 - 1, x2 + 1}) {
            put(x, ridge, mz - 1, "dark_oak_fence");
            put(x, ridge, mz + 1, "dark_oak_fence");
            put(x, ridge + 1, mz - 2, "dark_oak_fence");
            put(x, ridge + 1, mz + 2, "dark_oak_fence");
        }
        // doors in both ends
        for (int x : new int[]{x1, x2}) {
            String f = x == x1 ? "west" : "east";
            put(x, Y + 1, mz, "spruce_door[half=lower,facing=" + f + "]");
            put(x, Y + 2, mz, "spruce_door[half=upper,facing=" + f + "]");
            put(x + (x == x1 ? -1 : 1), Y, mz, "spruce_planks");
            put(x + (x == x1 ? -2 : 2), Y, mz, "spruce_planks");
        }
        // inside: posts, the long hearth, tables, the chieftain's seat
        for (int x = x1 + 4; x < x2; x += 5) for (int z : new int[]{z1 + 2, z2 - 2}) for (int y = Y + 1; y <= top + 2; y++) put(x, y, z, "stripped_spruce_log");
        for (int x = x1 + 5; x <= x2 - 5; x++) {
            put(x, Y, mz, "cobblestone");
            if (x % 3 == 0) put(x, Y + 1, mz, "campfire[lit=true]");
        }
        for (int x = x1 + 3; x <= x2 - 3; x++) for (int z : new int[]{mz - 3, mz + 3}) {
            if (x % 5 == 0) continue;
            put(x, Y + 1, z, "spruce_slab[type=top]");
        }
        for (int x = x1 + 3; x <= x2 - 3; x++) for (int z : new int[]{mz - 4, mz + 4}) if (x % 5 != 0) put(x, Y + 1, z, "spruce_slab[type=bottom]");
        put(x2 - 2, Y + 1, mz, "dark_oak_stairs[facing=west]");
        put(x2 - 1, Y + 1, mz - 1, "barrel[facing=up]");
        put(x2 - 1, Y + 1, mz + 1, "barrel[facing=up]");
        for (int x = x1 + 3; x <= x2 - 3; x += 6) put(x, top + 1, mz, "lantern[hanging=true]");
    }

    /** The dragon ship moored in the fjord: a curved hull, shields along the sides, a striped sail, curling prows. */
    private void longship(int cx, int z1, int z2) {
        int len = z2 - z1;
        for (int i = 0; i <= len; i++) {
            int z = z1 + i;
            int w = (int) Math.round(3.2 * Math.sin(Math.PI * i / len));
            for (int dx = -w; dx <= w; dx++) {
                int x = cx + dx;
                if (Math.abs(dx) == w) {
                    put(x, Y - 1, z, "dark_oak_planks");
                    put(x, Y, z, "dark_oak_planks");
                    put(x, Y + 1, z, w <= 1 ? "dark_oak_planks" : (i % 2 == 0 ? (dx < 0 ? "red_wool" : "yellow_wool") : "spruce_planks"));
                } else {
                    put(x, Y - 1, z, "dark_oak_planks");
                    put(x, Y, z, "spruce_slab[type=top]");
                }
            }
        }
        // the prows: a neck going up and curling outwards
        for (int[] e : new int[][]{{z1, -1}, {z2, 1}}) {
            int z = e[0];
            for (int k = 1; k <= 4; k++) put(cx, Y + k, z, "dark_oak_planks");
            put(cx, Y + 5, z + e[1], "dark_oak_planks");
            put(cx, Y + 5, z + 2 * e[1], "dark_oak_planks");
            put(cx, Y + 4, z + 2 * e[1], "dark_oak_fence");
        }
        // the mast, the yard and the sail
        int mz = (z1 + z2) / 2;
        for (int y = Y + 1; y <= Y + 13; y++) put(cx, y, mz, "spruce_log");
        for (int x = cx - 5; x <= cx + 5; x++) put(x, Y + 12, mz + 1, "spruce_fence[east=" + (x < cx + 5) + ",west=" + (x > cx - 5) + "]");
        for (int x = cx - 5; x <= cx + 5; x++) for (int y = Y + 5; y <= Y + 11; y++) {
            int bulge = y >= Y + 7 && y <= Y + 9 && Math.abs(x - cx) <= 3 ? 1 : 0;
            put(x, y, mz + 1 + bulge, Math.floorMod(x - cx, 4) < 2 ? "red_wool" : "white_wool");
        }
        // oars out on both sides
        for (int z = z1 + 4; z <= z2 - 4; z += 3) {
            int w = (int) Math.round(3.2 * Math.sin(Math.PI * (z - z1) / len));
            put(cx - w - 1, Y, z, "spruce_fence");
            put(cx + w + 1, Y, z, "spruce_fence");
        }
        put(cx - 1, Y + 1, z1 + 4, "barrel[facing=up]");
        put(cx + 1, Y + 1, z2 - 4, "chest[facing=north]");
    }

    /** A jetty along the fjord's side at x, from z1 to z2, side -1 west or 1 east of the water. */
    private void pier(int x, int z1, int z2, int side) {
        for (int z = z1; z <= z2; z++) for (int dx = 0; dx <= 1; dx++) {
            int ax = x - side * dx;
            put(ax, Y, z, "spruce_planks");
            if (z % 4 == 0) put(ax, Y - 1, z, "spruce_log");
        }
        for (int z = z1; z <= z2; z += 4) {
            put(x - side * 2, Y + 1, z, "spruce_fence");
            put(x - side * 2, Y, z, "spruce_log");
            put(x - side * 2, Y - 1, z, "spruce_log");
        }
        put(x, Y + 1, z1 + 2, "barrel[facing=up]");
        put(x, Y + 1, z1 + 3, "barrel[facing=up]");
        put(x, Y + 2, z1 + 2, "barrel[facing=up]");
    }

    /** A tall look-out of logs with a platform, a ladder inside and a pointed roof. */
    private void watchtower(int cx, int cz) {
        for (int x = cx - 4; x <= cx + 4; x++) for (int z = cz - 4; z <= cz + 4; z++) for (int y = Y + 1; y <= Y + 22; y++) clear(x, y, z);
        keep(cx - 4, cz - 4, cx + 4, cz + 4);
        int top = Y + 14;
        for (int[] c : new int[][]{{-2, -2}, {2, -2}, {-2, 2}, {2, 2}}) for (int y = Y + 1; y <= top + 3; y++) put(cx + c[0], y, cz + c[1], "spruce_log");
        for (int y = Y + 4; y <= top; y += 5) for (int a = -1; a <= 1; a++) {
            put(cx + a, y, cz - 2, "spruce_fence[east=true,west=true]");
            put(cx + a, y, cz + 2, "spruce_fence[east=true,west=true]");
            put(cx - 2, y, cz + a, "spruce_fence[north=true,south=true]");
            put(cx + 2, y, cz + a, "spruce_fence[north=true,south=true]");
        }
        for (int x = cx - 3; x <= cx + 3; x++) for (int z = cz - 3; z <= cz + 3; z++) put(x, top, z, "spruce_planks");
        for (int x = cx - 3; x <= cx + 3; x++) for (int z = cz - 3; z <= cz + 3; z++)
            if (Math.max(Math.abs(x - cx), Math.abs(z - cz)) == 3) put(x, top + 1, z, "spruce_fence");
        for (int y = Y + 1; y <= top; y++) put(cx, y, cz + 1, "ladder[facing=north]");
        for (int y = Y + 1; y <= top - 1; y++) put(cx, y, cz + 2, "spruce_planks");
        clear(cx, top, cz + 1);
        put(cx, top, cz + 1, "ladder[facing=north]");
        // the roof
        for (int k = 0; k <= 3; k++) {
            int rr = 3 - k;
            for (int x = cx - rr; x <= cx + rr; x++) for (int z = cz - rr; z <= cz + rr; z++) {
                if (Math.max(Math.abs(x - cx), Math.abs(z - cz)) != rr) continue;
                put(x, top + 4 + k, z, "dark_oak_planks");
            }
        }
        put(cx, top + 8, cz, "dark_oak_fence");
        put(cx, top + 2, cz, "lantern[hanging=false]");
        put(cx - 1, top + 1, cz - 1, "campfire[lit=true]");
    }

    /** A small log hut with a turf roof and a smoke hole. */
    private void hut(int cx, int cz, int hw, int hd) {
        int x1 = cx - hw, x2 = cx + hw, z1 = cz - hd, z2 = cz + hd;
        boolean alongX = hw >= hd;
        for (int x = x1 - 2; x <= x2 + 2; x++) for (int z = z1 - 2; z <= z2 + 2; z++) for (int y = Y + 1; y <= Y + 10; y++) clear(x, y, z);
        keep(x1 - 1, z1 - 1, x2 + 1, z2 + 1);
        for (int x = x1; x <= x2; x++) for (int z = z1; z <= z2; z++) {
            boolean edge = x == x1 || x == x2 || z == z1 || z == z2, corner = (x == x1 || x == x2) && (z == z1 || z == z2);
            put(x, Y, z, edge ? "cobblestone" : "spruce_planks");
            if (edge) for (int k = 1; k <= 3; k++) put(x, Y + k, z, corner ? "stripped_spruce_log" : k == 1 ? "mossy_cobblestone" : "spruce_log[axis=" + (x == x1 || x == x2 ? "z" : "x") + "]");
        }
        roof(x1, z1, x2, z2, Y + 4, "spruce", alongX, "spruce_planks");
        int door = alongX ? cx : cz;
        boolean southDoor = (cz < 0) == alongX;
        if (alongX) {
            int z = cz < 0 ? z2 : z1;
            String f = cz < 0 ? "south" : "north";
            put(door, Y + 1, z, "spruce_door[half=lower,facing=" + f + "]");
            put(door, Y + 2, z, "spruce_door[half=upper,facing=" + f + "]");
        } else {
            int x = cx < 0 ? x2 : x1;
            String f = cx < 0 ? "east" : "west";
            put(x, Y + 1, door, "spruce_door[half=lower,facing=" + f + "]");
            put(x, Y + 2, door, "spruce_door[half=upper,facing=" + f + "]");
        }
        put(cx, Y + 1, cz, "campfire[lit=false]");
        put(x1 + 1, Y + 1, z1 + 1, "barrel[facing=up]");
        put(x1 + 1, Y + 1, z2 - 1, "crafting_table");
        if (southDoor) put(x2 - 1, Y + 1, z2 - 1, "chest[facing=north]");
    }

    /** A standing stone carved with runes. */
    private void runestone(int x, int z) {
        put(x, Y + 1, z, "chiseled_stone_bricks");
        put(x, Y + 2, z, "mossy_stone_bricks");
        put(x, Y + 3, z, "chiseled_stone_bricks");
        put(x, Y + 4, z, "stone_brick_slab[type=bottom]");
    }

    private void firePit(int cx, int cz) {
        for (int dx = -2; dx <= 2; dx++) for (int dz = -2; dz <= 2; dz++) {
            double d = Math.hypot(dx, dz);
            if (d > 2.4) continue;
            put(cx + dx, Y, cz + dz, d < 1.5 ? "cobblestone" : "gravel");
            if (d >= 1.5) put(cx + dx, Y + 1, cz + dz, "cobblestone_slab[type=bottom]");
        }
        put(cx, Y + 1, cz, "campfire[lit=true]");
        for (int[] b : new int[][]{{-4, 0}, {4, 0}, {0, -4}, {0, 4}}) put(cx + b[0], Y + 1, cz + b[1], "spruce_log[axis=" + (b[0] != 0 ? "z" : "x") + "]");
    }

    /** A drying rack for fish. */
    private void rack(int cx, int cz) {
        for (int dx : new int[]{-2, 2}) for (int k = 1; k <= 3; k++) put(cx + dx, Y + k, cz, "spruce_fence");
        for (int dx = -2; dx <= 2; dx++) put(cx + dx, Y + 3, cz, "spruce_fence[east=" + (dx < 2) + ",west=" + (dx > -2) + "]");
        for (int dx = -1; dx <= 1; dx++) put(cx + dx, Y + 2, cz, "dried_kelp_block");
    }

    // ---------------------------------------------------------------- 4. the temple hill

    void temple() {
        // a stepped hill: four terraces of grass with stone retaining walls, the temple on top
        for (int x = -HALF; x <= HALF; x++) for (int z = -HALF; z <= HALF; z++) {
            int m = Math.max(Math.abs(x), Math.abs(z));
            int h = m <= 13 ? 8 : m <= 19 ? 6 : m <= 25 ? 4 : m <= 31 ? 2 : 0;
            boolean wall = m == 13 || m == 19 || m == 25 || m == 31;
            String top = h == 8 ? patch(x, z, "smooth_stone", "polished_andesite", "smooth_stone") : wall ? "polished_andesite" : noise(x, z, 7) > 0.78 ? "coarse_dirt" : "grass_block";
            earth(x, z, h, top, wall ? "stone_bricks" : "dirt");
            if (wall) for (int y = Y + 1; y <= Y + h - 1; y++) put(x, y, z, patch(x, z + y, "stone_bricks", "mossy_stone_bricks", "cracked_stone_bricks", "stone_bricks"));
        }
        // the great stair up the south side, a smaller one on the north
        for (int[] st : new int[][]{{1, 31, 3}, {-1, -31, 2}}) {
            int dir = st[0], w = st[2];
            for (int i = 0; i <= 18; i++) {
                int z = st[1] - dir * i, h = Math.min(8, (i + 1) * 8 / 18);
                for (int x = -w; x <= w; x++) {
                    for (int y = Y + 1; y <= Y + h; y++) put(x, y, z, "smooth_stone");
                    put(x, Y + h, z, h >= 8 ? "smooth_stone" : "smooth_stone_slab[type=top]");
                    if (h < 8) put(x, Y + h + 1, z, i % 2 == 0 ? "quartz_slab[type=bottom]" : "air");
                    for (int y = Y + h + 1; y <= Y + 10; y++) if (!(y == Y + h + 1 && i % 2 == 0)) clear(x, y, z);
                }
                for (int x : new int[]{-w - 1, w + 1}) {
                    for (int y = Y + 1; y <= Y + h + 1; y++) put(x, y, z, "smooth_quartz");
                }
            }
        }
        templeBuilding(0, -2);
        // statues, braziers and a ruined colonnade round the terraces
        for (int[] s : new int[][]{{-6, 18}, {6, 18}, {-6, -18}, {6, -18}}) statue(s[0], s[1], Y + 6);
        for (int[] b : new int[][]{{-5, 14}, {5, 14}, {-5, -16}, {5, -16}}) brazier(b[0], b[1], Y + 8);
        for (int a = -22; a <= 22; a += 4) {
            if (Math.abs(a) <= 5) continue;
            ruinColumn(a, 22, Y + 4, Math.abs(a) % 8 == 2);
            ruinColumn(a, -22, Y + 4, Math.abs(a) % 8 == 6);
            ruinColumn(22, a, Y + 4, Math.abs(a) % 8 == 2);
            ruinColumn(-22, a, Y + 4, Math.abs(a) % 8 == 6);
        }
        amphitheater(-27, 27);
        for (int[] p : new int[][]{{28, 28}, {-28, -28}, {28, -28}}) pool(p[0], p[1]);
        // olive trees and cypresses on the lower terraces
        for (int t = 0; t < 140; t++) {
            int x = r.nextInt(79) - 39, z = r.nextInt(79) - 39;
            int m = Math.max(Math.abs(x), Math.abs(z));
            if (m <= 13 || m == 19 || m == 25 || m == 31 || Math.abs(x) <= 5) continue;
            int y = gy(x, z);
            if (!plantable(x, z, 1)) continue;
            if (t % 3 == 0) cypress(x, y, z);
            else if (t % 3 == 1) olive(x, y, z);
            else bush(x, y, z);
        }
        meadow(14);
    }

    /** A temple of white columns round a cella, a pediment at each end, a bronze roof. */
    private void templeBuilding(int cx, int cz) {
        int base = Y + 8, x1 = cx - 8, x2 = cx + 8, z1 = cz - 11, z2 = cz + 11;
        for (int x = x1 - 2; x <= x2 + 2; x++) for (int z = z1 - 2; z <= z2 + 2; z++) for (int y = base + 1; y <= base + 20; y++) clear(x, y, z);
        keep(x1 - 2, z1 - 2, x2 + 2, z2 + 2);
        // the stylobate, two steps
        for (int x = x1 - 1; x <= x2 + 1; x++) for (int z = z1 - 1; z <= z2 + 1; z++) {
            boolean edge = x == x1 - 1 || x == x2 + 1 || z == z1 - 1 || z == z2 + 1;
            put(x, base + 1, z, edge ? "smooth_quartz_slab[type=bottom]" : "smooth_quartz");
            if (!edge) put(x, base + 2, z, "quartz_bricks");
        }
        int col = base + 3, capital = base + 10;
        // the columns all round
        for (int x = x1; x <= x2; x += 2) for (int z = z1; z <= z2; z += 2) {
            boolean outer = x == x1 || x == x2 || z == z1 || z == z2;
            if (!outer) continue;
            for (int y = col; y < capital; y++) put(x, y, z, y == col ? "quartz_bricks" : "quartz_pillar");
            put(x, capital, z, "chiseled_quartz_block");
        }
        // the architrave and frieze
        for (int x = x1; x <= x2; x++) for (int z = z1; z <= z2; z++) {
            boolean outer = x == x1 || x == x2 || z == z1 || z == z2;
            if (outer) {
                put(x, capital + 1, z, "smooth_quartz");
                put(x, capital + 2, z, (x + z) % 2 == 0 ? "chiseled_quartz_block" : "quartz_bricks");
            }
            else put(x, capital + 2, z, "smooth_quartz");
        }
        // the cella inside the colonnade, open at the south with a statue at the back
        int cx1 = x1 + 3, cx2 = x2 - 3, cz1 = z1 + 3, cz2 = z2 - 3;
        for (int x = cx1; x <= cx2; x++) for (int z = cz1; z <= cz2; z++) {
            boolean edge = x == cx1 || x == cx2 || z == cz1 || z == cz2;
            if (!edge) continue;
            for (int y = col; y <= capital + 1; y++) put(x, y, z, y == col ? "quartz_bricks" : "smooth_sandstone");
        }
        for (int x = cx - 1; x <= cx + 1; x++) for (int y = col; y <= col + 4; y++) clear(x, y, cz2);
        for (int x = cx1 + 1; x <= cx2 - 1; x++) for (int z = cz1 + 1; z <= cz2 - 1; z++) put(x, col - 1, z, (x + z) % 2 == 0 ? "polished_diorite" : "smooth_quartz");
        statue(cx, cz1 + 2, col - 1);
        for (int x : new int[]{cx1 + 1, cx2 - 1}) for (int z = cz1 + 2; z <= cz2 - 2; z += 3) put(x, col, z, "lantern[hanging=false]");
        // the roof: a low pitch of copper along the length, pediments of quartz at the ends
        int roofY = capital + 3;
        for (int i = 0; i <= 5; i++) {
            int a = x1 - 1 + i, b = x2 + 1 - i;
            for (int z = z1 - 1; z <= z2 + 1; z++) {
                put(a, roofY + i, z, "waxed_oxidized_cut_copper_stairs[facing=east]");
                put(b, roofY + i, z, "waxed_oxidized_cut_copper_stairs[facing=west]");
                for (int x = a + 1; x < b; x++) if (z == z1 - 1 || z == z2 + 1) put(x, roofY + i, z, "smooth_quartz");
            }
        }
        for (int i = 6; i <= 8; i++) {
            int a = x1 - 1 + i, b = x2 + 1 - i;
            if (a > b) break;
            for (int z = z1 - 1; z <= z2 + 1; z++) {
                if (a == b) put(a, roofY + i, z, "waxed_oxidized_cut_copper_slab[type=bottom]");
                else {
                    put(a, roofY + i, z, "waxed_oxidized_cut_copper_stairs[facing=east]");
                    put(b, roofY + i, z, "waxed_oxidized_cut_copper_stairs[facing=west]");
                }
                for (int x = a + 1; x < b; x++) if (z == z1 - 1 || z == z2 + 1) put(x, roofY + i, z, "smooth_quartz");
            }
        }
        // under the roof: a flat ceiling over the colonnade
        for (int x = x1; x <= x2; x++) for (int z = z1; z <= z2; z++) if (!has(x, roofY, z)) put(x, roofY, z, "smooth_quartz");
        put(cx, roofY + 5, z2 + 1, "gold_block");
        put(cx, roofY + 5, z1 - 1, "gold_block");
    }

    private void statue(int x, int z, int y) {
        put(x, y + 1, z, "polished_andesite");
        put(x, y + 2, z, "chiseled_stone_bricks");
        put(x, y + 3, z, "calcite");
        put(x, y + 4, z, "calcite");
        put(x - 1, y + 4, z, "diorite_wall");
        put(x + 1, y + 4, z, "diorite_wall");
        put(x, y + 5, z, "chiseled_quartz_block");
    }

    private void brazier(int x, int z, int y) {
        put(x, y + 1, z, "polished_blackstone_wall");
        put(x, y + 2, z, "cauldron");
        put(x, y + 3, z, "campfire[lit=true]");
    }

    /** A column on a terrace, whole or broken off with its drum lying beside it. */
    private void ruinColumn(int x, int z, int y, boolean broken) {
        int h = broken ? 2 + Math.floorMod(x * 3 + z, 3) : 6;
        put(x, y + 1, z, "smooth_quartz");
        for (int k = 2; k <= h; k++) put(x, y + k, z, "quartz_pillar");
        if (!broken) put(x, y + h + 1, z, "chiseled_quartz_block");
        else {
            int dx = Math.abs(x) >= Math.abs(z) ? 0 : 1, dz = 1 - dx;
            put(x + dx, y + 1, z + dz, "quartz_pillar[axis=" + (dx == 1 ? "x" : "z") + "]");
            put(x + 2 * dx, y + 1, z + 2 * dz, "quartz_pillar[axis=" + (dx == 1 ? "x" : "z") + "]");
        }
    }

    /** A half bowl of seats cut into the lowest terrace, facing a round stage. */
    private void amphitheater(int cx, int cz) {
        for (int dx = -9; dx <= 9; dx++) for (int dz = -9; dz <= 9; dz++) {
            int x = cx + dx, z = cz + dz;
            if (Math.abs(x) > HALF || Math.abs(z) > HALF) continue;
            double d = Math.hypot(dx, dz);
            if (d > 9.4) continue;
            for (int y = Y + 1; y <= Y + 6; y++) clear(x, y, z);
            if (d <= 3.4) put(x, Y, z, "smooth_quartz");
            else if (dx - dz < 0) {
                int row = (int) ((d - 3.4) / 1.5) + 1;
                for (int y = Y; y <= Y + row; y++) put(x, y, z, y == Y + row ? "smooth_sandstone" : "sandstone");
            } else put(x, Y, z, patch(x, z, "sandstone", "smooth_sandstone", "grass_block"));
        }
        // where the bowl cut into the terrace, a wall of sandstone instead of bare earth
        for (int dx = -11; dx <= 11; dx++) for (int dz = -11; dz <= 11; dz++) {
            int x = cx + dx, z = cz + dz;
            double d = Math.hypot(dx, dz);
            if (d <= 9.4 || d > 10.6 || Math.abs(x) > HALF || Math.abs(z) > HALF) continue;
            int top = gy(x, z);
            for (int y = Y; y < top; y++) put(x, y, z, "smooth_sandstone");
            if (top > Y) put(x, top, z, "smooth_sandstone");
        }
        keep(cx - 11, cz - 11, cx + 11, cz + 11);
    }

    /** A sunken square pool with a rim. */
    private void pool(int cx, int cz) {
        for (int dx = -3; dx <= 3; dx++) for (int dz = -3; dz <= 3; dz++) {
            int x = cx + dx, z = cz + dz, y = gy(x, z);
            boolean rim = Math.max(Math.abs(dx), Math.abs(dz)) == 3;
            for (int k = 1; k <= 4; k++) clear(x, y + k, z);
            put(x, y, z, rim ? "smooth_quartz" : "water");
            if (!rim) put(x, y - 1, z, "prismarine_bricks");
        }
    }

    private void cypress(int x, int y, int z) {
        int h = 7 + r.nextInt(3);
        for (int k = 1; k <= 2; k++) put(x, y + k, z, "spruce_log");
        for (int k = 2; k <= h; k++) {
            int rad = k < h - 2 ? 1 : 0;
            for (int dx = -rad; dx <= rad; dx++) for (int dz = -rad; dz <= rad; dz++) if (Math.abs(dx) + Math.abs(dz) <= 1 && !has(x + dx, y + k, z + dz)) put(x + dx, y + k, z + dz, "spruce_leaves[persistent=true]");
        }
        put(x, y + h + 1, z, "spruce_leaves[persistent=true]");
    }

    private void olive(int x, int y, int z) {
        put(x, y + 1, z, "acacia_log");
        put(x, y + 2, z, "acacia_log");
        put(x + 1, y + 3, z, "acacia_log");
        blob(x + 0.5, y + 4.5, z + 0.5, 2.6, 1.4, 2.6, "azalea_leaves");
    }
}
