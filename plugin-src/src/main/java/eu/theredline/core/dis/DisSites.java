package eu.theredline.core.dis;

import java.util.Random;

/** The maps of Katastrofy, part one: the office block, the launch site, the school, the suburb and the coast. */
class DisSites extends DisMaps {
    DisSites(Random r) {
        super(r);
    }

    // ---------------------------------------------------------------- 1. the office block

    void office() {
        lawn();
        road(2, true, -40, 40);
        crossing(-2, 2, true);
        pave(-17, -11, 17, -3, "polished_andesite", "smooth_stone", "polished_andesite");
        pave(-38, -11, -18, -3, "smooth_stone", "stone_bricks");
        // the tower: reception, five floors of desks, a roof with a helipad
        int h = 5, z1 = -31, z2 = -12;
        building(-14, z1, 14, z2, Y, 6, h, glazed("white_concrete", "light_blue_stained_glass", 4), "light_gray_concrete", "white_concrete", "white_concrete");
        stairwell(-5, z1, true, 1, Y, 6, h, "smooth_quartz", "gray_concrete");
        way(-2, Y, z2, true, 5);
        for (int x = -3; x <= 3; x++) for (int z = z2 + 1; z <= z2 + 2; z++) put(x, Y + 5, z, "cyan_concrete");
        box(-4, Y + 1, -20, 4, Y + 1, -20, "dark_oak_planks");
        box(-4, Y + 2, -20, 4, Y + 2, -20, "smooth_quartz_slab[type=bottom]");
        for (int side : new int[]{-1, 1}) {
            for (int z = -27; z <= -17; z += 5) {
                put(side * 11, Y + 1, z, "red_wool");
                put(side * 11, Y + 1, z + 1, "red_wool");
                put(side * 13, Y + 1, z + 2, "potted_fern");
            }
        }
        for (int f = 1; f < 6; f++) {
            int y = Y + f * h;
            if (f == 3) {
                // the canteen: tables, a long counter
                for (int x : new int[]{-11, -7, 7, 11}) for (int z : new int[]{-23, -19, -15}) table(x, y, z, "birch");
                box(-3, y + 1, -15, 3, y + 1, -15, "smooth_quartz");
                put(0, y + 2, -15, "cake");
                continue;
            }
            for (int side : new int[]{-1, 1}) for (int z = -28; z <= -15; z += 4) {
                desk(side > 0 ? 8 : -9, y, z, 's');
                desk(side > 0 ? 11 : -12, y, z, 's');
            }
            for (int x : new int[]{-4, 0, 3}) desk(x, y, -17, 's');
            box(-3, y + 1, -21, 3, y + 2, -21, "bookshelf");
        }
        int top = Y + 6 * h;
        disc(0, top, -19, 5.2, "gray_concrete");
        ring(0, top, -19, 4.2, 5.2, "yellow_concrete");
        for (int k = -2; k <= 2; k++) for (int s : new int[]{-1, 1}) put(s * 2, top, -19 + k, "white_concrete");
        for (int x = -1; x <= 1; x++) put(x, top, -19, "white_concrete");
        for (int x : new int[]{-12, 9}) {
            box(x, top + 1, -28, x + 3, top + 2, -26, "light_gray_concrete");
            box(x + 1, top + 3, -27, x + 2, top + 3, -27, "iron_trapdoor[half=bottom]");
        }
        // the low wing with a terrace on its roof, a glass bridge over to the tower
        building(-37, -28, -21, -14, Y, 2, h, windows("bricks", "stone_bricks", "glass"), "oak_planks", "stone_bricks", "stone_brick_wall");
        way(-30, Y, -14, true, 3);
        for (int z : new int[]{-25, -20}) for (int x : new int[]{-34, -29, -25}) {
            table(x, Y, z, "oak");
            desk(x, Y + h, z, 's');
        }
        steps(-36, Y, -13, 'e', 10, 2, "stone_brick", "stone_bricks");
        clear(-27, Y + 11, -14);
        clear(-26, Y + 11, -14);
        // the way in stays free under the steps
        air(-30, Y + 1, -13, -28, Y + 3, -12);
        way(-31, Y + h, -14, true, 2);
        for (int x = -20; x <= -15; x++) for (int z = -23; z <= -19; z++) {
            boolean side = z == -23 || z == -19;
            put(x, Y + 10, z, "smooth_stone");
            put(x, Y + 14, z, "smooth_stone");
            if (side) for (int k = 11; k <= 13; k++) put(x, Y + k, z, "light_blue_stained_glass");
        }
        way(-14, Y + 10, -22, false, 3);
        way(-21, Y + 10, -22, false, 3);
        box(-22, Y + 11, -23, -21, Y + 14, -23, "smooth_stone");
        box(-22, Y + 11, -19, -21, Y + 14, -19, "smooth_stone");
        for (int x : new int[]{-35, -31, -27}) table(x, Y + 10, -24, "spruce");
        // the car park
        pave(-37, 9, -12, 31, "gray_concrete");
        for (int x = -36; x <= -12; x += 4) for (int z = 11; z <= 15; z++) {
            put(x, Y, z, "white_concrete");
            put(x, Y, z + 13, "white_concrete");
        }
        String[] paint = {"red", "blue", "white", "yellow", "lime", "black"};
        for (int i = 0; i < 6; i++) if (i != 2) car(-35 + i * 4, 11, false, paint[i]);
        for (int i = 0; i < 6; i++) if (i != 1 && i != 4) car(-35 + i * 4, 24, false, paint[(i + 3) % 6]);
        pave(-26, 6, -22, 9, "gray_concrete");
        // the little park
        for (int k = 9; k <= 36; k++) pave(-1, k, 1, k, "dirt_path");
        disc(0, Y, 22, 6.3, "stone_bricks");
        ring(0, Y + 1, 22, 2.6, 3.6, "stone_brick_slab[type=bottom]");
        disc(0, Y, 22, 2.6, "water");
        put(0, Y, 22, "sea_lantern");
        for (int s : new int[]{-1, 1}) bench(s * 5, Y, 22, s > 0 ? "east" : "west", false);
        trees(-7, 12, 7, 12, -8, 31, 8, 33, 8, 28);
        // the café with a terrace on the roof
        building(16, 13, 33, 26, Y, 1, h, glazed("spruce_planks", "glass", 3), "spruce_planks", "spruce_planks", "spruce_fence");
        way(23, Y, 13, true, 3);
        for (int x : new int[]{20, 25, 30}) for (int z : new int[]{17, 21}) table(x, Y, z, "oak");
        box(18, Y + 1, 24, 28, Y + 1, 24, "bricks");
        steps(20, Y, 27, 'e', 5, 2, "spruce", "spruce_planks");
        clear(24, Y + 6, 26);
        clear(23, Y + 6, 26);
        for (int x : new int[]{19, 25, 31}) {
            table(x, Y + 5, 19, "oak");
            for (int k = 6; k <= 8; k++) if (k > 6) put(x, Y + k, 21, "oak_fence");
            put(x, Y + 6, 21, "oak_fence");
            for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) put(x + dx, Y + 9, 21 + dz, (dx + dz) % 2 == 0 ? "orange_wool" : "white_wool");
        }
        // the bus stop and the green on the east side
        box(20, Y + 1, -4, 26, Y + 3, -4, "glass");
        box(20, Y + 4, -4, 26, Y + 4, -3, "smooth_stone");
        for (int x = 21; x <= 25; x++) put(x, Y + 1, -5 + 1 + 1, "air");
        bench(23, Y, -5, "south", true);
        trees(21, -12, 30, -10, 24, -21, 33, -20, 22, -30, 31, -30, -18, 34, -30, 35, 36, 8, 14, 32);
        for (int x : new int[]{-32, -16, 14, 32}) streetLamp(x, 7, 0, -1);
        for (int x : new int[]{-24, 10, 30}) streetLamp(x, -3, 0, 1);
        car(8, 4, true, "yellow");
        car(-20, -1, true, "light_blue");
        car(28, -1, true, "red");
        meadow(8);
    }

    // ---------------------------------------------------------------- 2. the launch site

    void launch() {
        lawn();
        int px = 14, pz = -15;
        pave(px - 13, pz - 13, px + 13, pz + 13, "light_gray_concrete");
        disc(px, Y, pz, 11.4, "smooth_stone");
        ring(px, Y, pz, 9.6, 11.4, "yellow_concrete");
        for (int dx = -12; dx <= 12; dx++) for (int dz = -12; dz <= 12; dz++) {
            double d = Math.hypot(dx, dz);
            if (d > 9.6 && d <= 11.4 && slice(dx, dz, 32) % 2 == 0) put(px + dx, Y, pz + dz, "black_concrete");
        }
        disc(px, Y, pz, 4.4, "polished_blackstone");
        rocket(px, pz);
        // the tower next to it: open stairs, five levels, two arms across to the rocket
        int h = 5, tx = 2, tz = -23;
        keep(tx - 2, tz - 2, tx + 9, tz + 13);
        for (int f = 0; f <= 5; f++) box(tx, Y + f * h, tz, tx + 5, Y + f * h, tz + 10, "light_gray_concrete");
        stairwell(tz, tx, false, 1, Y, 5, h, "smooth_quartz", "iron_bars");
        for (int[] c : new int[][]{{tx, tz}, {tx + 5, tz}, {tx, tz + 10}, {tx + 5, tz + 10}}) for (int y = Y + 1; y <= Y + 30; y++) put(c[0], y, c[1], "red_concrete");
        for (int f = 1; f <= 6; f++) {
            int y = Y + f * h - (f == 6 ? 1 : 0);
            for (int x = tx; x <= tx + 5; x++) for (int z : new int[]{tz, tz + 10}) put(x, y, z, "red_concrete");
            for (int z = tz; z <= tz + 10; z++) for (int x : new int[]{tx, tx + 5}) if (f < 6 || !has(x, y, z)) put(x, y, z, "red_concrete");
        }
        put(tx + 2, Y + 30, tz + 5, "iron_block");
        for (int y = Y + 30; y <= Y + 36; y++) put(tx + 2, y, tz + 5, y == Y + 36 ? "redstone_block" : "iron_bars");
        for (int y : new int[]{Y + 15, Y + 25}) for (int x = tx + 6; x <= px - 4; x++) for (int z = pz - 1; z <= pz + 2; z++) {
            boolean rail = z == pz - 1 || z == pz + 2;
            put(x, y, z, "light_gray_concrete");
            if (rail) put(x, y + 1, z, "iron_bars");
        }
        for (int z = pz - 1; z <= pz + 2; z++) put(px - 4, Y + 16, z, "iron_bars");
        // mission control: two floors, all of it looking out at the pad
        building(-35, 2, -14, 19, Y, 2, h, (u, v, len) -> len == 17 && u > 1 && u < 16 && v >= 2 ? "light_blue_stained_glass" : v >= 2 && v <= 3 && Math.min(u, len - u) % 5 == 3 ? "glass" : "white_concrete", "gray_concrete", "white_concrete", "smooth_stone_slab[type=bottom]");
        stairwell(5, -35, false, 1, Y, 2, h, "smooth_quartz", "light_gray_concrete");
        way(-14, Y, 9, false, 3);
        way(-24, Y, 19, true, 3);
        for (int f = 0; f < 2; f++) for (int x = -26; x <= -18; x += 4) for (int z = 5; z <= 15; z += 3) {
            put(x, Y + f * h + 1, z, "smooth_quartz_slab[type=top]");
            put(x, Y + f * h + 1, z + 1, "smooth_quartz_slab[type=top]");
            put(x + 1, Y + f * h + 1, z, "cyan_concrete");
            put(x + 1, Y + f * h + 1, z + 1, "black_concrete");
            put(x - 1, Y + f * h + 1, z, "dark_oak_stairs[facing=west]");
        }
        box(-28, Y + 7, 3, -17, Y + 9, 3, "black_concrete");
        box(-27, Y + 8, 3, -23, Y + 8, 3, "lime_concrete");
        box(-21, Y + 8, 3, -18, Y + 8, 3, "red_concrete");
        dish(-20, Y + 10, 12);
        // the tanks, the pipe from them to the pad
        tank(-28, -25, 5, 10, "white_concrete", "red_concrete");
        tank(-14, -28, 4.4, 8, "white_concrete", "light_blue_concrete");
        for (int x = -22; x <= 1; x++) {
            put(x, Y + 1, -21, x % 5 == 0 ? "polished_andesite" : "orange_concrete");
            if (x % 5 == 0) put(x, Y, -21, "smooth_stone");
        }
        for (int z = -23; z <= -21; z++) for (int x : new int[]{-28, -14}) put(x, Y + 1, z, "orange_concrete");
        air(-7, Y + 1, -21, -6, Y + 1, -21);
        // the hangar, open towards the pad, the crawler's track between them
        for (int z = pz + 13; z <= 11; z++) for (int x = 18; x <= 28; x++) put(x, Y, z, x == 18 || x == 28 ? "yellow_concrete" : "gray_concrete");
        hangar(23, 11, 33);
        pave(-13, 8, 17, 13, "gray_concrete");
        pave(-26, 20, -20, 38, "gray_concrete");
        for (int z = 22; z < 38; z += 6) box(-23, Y, z, -23, Y, z + 2, "white_concrete");
        car(-20, 22, false, "white");
        car(-32, 24, true, "blue");
        // the garden rocket and the flags
        flag(-6, Y, 20, 9, "blue");
        flag(-6, Y, 27, 9, "red");
        disc(2, Y, 24, 4.3, "stone_bricks");
        for (int y = 1; y <= 8; y++) put(2, Y + y, 24, y == 8 ? "red_concrete" : y == 5 ? "light_blue_stained_glass" : "white_concrete");
        for (int[] d : new int[][]{{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) put(2 + d[0], Y + 1, 24 + d[1], "red_concrete");
        bench(2, Y, 29, "south", true);
        for (int[] l : new int[][]{{-10, 6}, {10, 6}, {-10, 15}, {10, 15}, {-28, 22}, {-18, 32}}) streetLamp(l[0], l[1], 1, 0);
        trees(-33, 32, -10, 34, 8, 34, -36, -10, -36, -4, -12, -8, 35, 2, 34, -34, -4, -34);
        meadow(6);
    }

    private void rocket(int cx, int cz) {
        for (int y = Y + 5; y <= Y + 31; y++) {
            int k = y - Y;
            String s = k == 12 || k == 13 ? "black_concrete" : k == 22 || k == 23 ? "orange_concrete" : "white_concrete";
            if (k == 25) disc(cx, y, cz, 3.4, "light_gray_concrete");
            else ring(cx, y, cz, 2.4, 3.4, s);
        }
        disc(cx, Y + 5, cz, 3.4, "gray_concrete");
        for (int k = 0; k <= 5; k++) disc(cx, Y + 32 + k, cz, 3.2 - k * 0.6, k == 0 ? "white_concrete" : "orange_concrete");
        put(cx, Y + 38, cz, "iron_bars");
        // the engine, the fins and the two boosters
        disc(cx, Y + 4, cz, 2.2, "polished_blackstone");
        disc(cx, Y + 3, cz, 1.5, "gray_concrete");
        ring(cx, Y + 2, cz, 0.8, 2.3, "gray_concrete");
        for (int s : new int[]{-1, 1}) {
            for (int y = Y + 2; y <= Y + 18; y++) disc(cx, y, cz + s * 5, 1.5, y < Y + 4 ? "gray_concrete" : y == Y + 12 ? "black_concrete" : "white_concrete");
            put(cx, Y + 19, cz + s * 5, "orange_concrete");
            for (int k = 0; k < 6; k++) box(cx + 3 + (k < 4 ? 2 : 1), Y + 2 + k, cz, cx + 4, Y + 2 + k, cz, "orange_concrete");
        }
        for (int[] c : new int[][]{{-3, -2}, {-3, 2}, {3, -2}, {3, 2}}) box(cx + c[0], Y + 1, cz + c[1], cx + c[0], Y + 5, cz + c[1], "iron_block");
        // the capsule: a hatch to the arm, seats, windows, a light
        for (int z = cz; z <= cz + 1; z++) for (int k = 26; k <= 28; k++) clear(cx - 3, Y + k, z);
        for (int k = 26; k <= 28; k++) clear(cx - 3, Y + k, cz);
        put(cx + 3, Y + 27, cz, "light_blue_stained_glass");
        put(cx, Y + 27, cz + 3, "light_blue_stained_glass");
        put(cx, Y + 27, cz - 3, "light_blue_stained_glass");
        put(cx + 2, Y + 26, cz, "cyan_concrete");
        put(cx + 1, Y + 26, cz - 1, "quartz_stairs[facing=west]");
        put(cx + 1, Y + 26, cz + 1, "quartz_stairs[facing=west]");
        disc(cx, Y + 30, cz, 2.4, "white_concrete");
        put(cx, Y + 30, cz, "sea_lantern");
    }

    void tank(int cx, int cz, double rad, int height, String body, String band) {
        int n = (int) Math.ceil(rad);
        keep(cx - n - 1, cz - n - 1, cx + n + 1, cz + n + 1);
        disc(cx, Y, cz, rad + 1, "smooth_stone");
        for (int k = 1; k <= height; k++) ring(cx, Y + k, cz, rad - 1.2, rad, k == height - 1 || k == 2 ? band : body);
        disc(cx, Y + height, cz, rad, "smooth_stone");
        for (int k = 1; k <= height; k++) put(cx, Y + k, cz + (int) Math.floor(rad) + 1, "ladder[facing=south]");
        for (int k = 1; k <= height; k++) put(cx, Y + k, cz + (int) Math.floor(rad), body);
    }

    private void dish(int cx, int y, int cz) {
        box(cx, y + 1, cz, cx, y + 3, cz, "iron_block");
        for (int dx = -4; dx <= 4; dx++) for (int dz = -4; dz <= 4; dz++) {
            double d = Math.hypot(dx, dz);
            if (d <= 4.3) put(cx + dx, y + 4 + (d > 3.4 ? 2 : d > 2 ? 1 : 0), cz + dz, "white_concrete");
        }
        box(cx, y + 5, cz, cx, y + 7, cz, "iron_bars");
        put(cx, y + 8, cz, "red_concrete");
    }

    private void hangar(int cx, int z1, int z2) {
        int rad = 11;
        keep(cx - rad - 1, z1 - 1, cx + rad + 1, z2 + 1);
        for (int z = z1; z <= z2; z++) for (int dx = -rad; dx <= rad; dx++) {
            put(cx + dx, Y, z, "gray_concrete");
            for (int k = 1; k <= rad + 1; k++) {
                double d = Math.hypot(dx, k - 1);
                if (d > rad - 0.6 && d <= rad + 0.5) put(cx + dx, Y + k, z, (z - z1) % 6 == 0 ? "red_concrete" : "light_gray_concrete");
                else if (z == z2 && d <= rad - 0.6) put(cx + dx, Y + k, z, k >= 5 && k <= 6 && Math.abs(dx) < 7 ? "glass" : "light_gray_concrete");
            }
        }
        way(cx - 1, Y, z2, true, 3);
        for (int z = z1 + 3; z < z2; z += 5) put(cx, Y + rad, z, "sea_lantern");
        // boxes stacked into a way up, and the next stage of a rocket lying on its cradle
        container(cx - 9, Y, z1 + 8, false, "blue");
        container(cx + 6, Y, z1 + 4, false, "orange");
        container(cx + 6, Y, z1 + 12, false, "green");
        steps(cx + 5, Y, z1 + 11, 's', 4, 1, "stone_brick", "stone_bricks");
        for (int z = z1 + 5; z <= z2 - 5; z++) for (int dx = -2; dx <= 2; dx++) for (int k = 2; k <= 6; k++) {
            double d = Math.hypot(dx, k - 4);
            if (d <= 2.3 && (d > 1.4 || z == z1 + 5 || z == z2 - 5)) put(cx + dx, Y + k, z, z == z1 + 9 || z == z2 - 8 ? "black_concrete" : "white_concrete");
        }
        for (int z : new int[]{z1 + 7, z2 - 7}) box(cx - 2, Y + 1, z, cx + 2, Y + 1, z, "yellow_concrete");
    }

    // ---------------------------------------------------------------- 3. the school

    void school() {
        lawn();
        road(31, true, -40, 40);
        crossing(-2, 31, true);
        pave(-3, -9, 3, 26, "smooth_stone", "polished_andesite");
        int h = 5;
        building(-31, -31, 31, -14, Y, 3, h, windows("bricks", "smooth_quartz", "glass"), "smooth_stone", "smooth_quartz", "smooth_quartz_slab[type=bottom]");
        // a corridor down the middle, classrooms on both sides, stairs at both ends
        for (int f = 0; f < 3; f++) {
            int y = Y + f * h;
            for (int k = 1; k < h; k++) {
                box(-31 + 11, y + k, -26, 20, y + k, -26, "white_concrete");
                box(-30, y + k, -21, 30, y + k, -21, "white_concrete");
                for (int x : new int[]{-7, 7}) box(x, y + k, -30, x, y + k, -27, "white_concrete");
                for (int x : new int[]{-18, -6, 6, 18}) box(x, y + k, -20, x, y + k, -15, "white_concrete");
            }
            for (int x = -30; x <= 30; x++) for (int z = -25; z <= -22; z++) put(x, y, z, z == -25 || z == -22 ? "light_gray_concrete" : "yellow_terracotta");
            for (int x : new int[]{-14, -1, 12}) way(x, y, -26, true, 2);
            for (int x : new int[]{-25, -12, 11, 24}) way(x, y, -21, true, 2);
            // the back rooms: two classrooms and a library or a lab
            classroom(-20, -30, -8, -27, y);
            classroom(8, -30, 19, -27, y);
            if (f == 1) for (int x = -5; x <= 5; x += 2) box(x, y + 1, -30, x, y + 3, -29, "bookshelf");
            else for (int x = -5; x <= 4; x += 3) box(x, y + 1, -29, x + 1, y + 1, -29, f == 0 ? "smooth_quartz" : "crafting_table");
            for (int x1 : new int[]{-30, -17, 7, 19}) classroom(x1, -20, x1 + 11 - (x1 == 7 ? 1 : 0), -15, y);
            // lockers
            for (int x = -9; x <= 9; x++) if (Math.abs(x) > 2 && Math.abs(x) < 9) box(x, y + 1, -25, x, y + 2, -25, x % 2 == 0 ? "blue_concrete" : "light_blue_concrete");
            // the hall in the middle is open to the corridor; upstairs it is a place to sit
            for (int x = -5; x <= 5; x++) for (int k = 1; k < h; k++) clear(x, y + k, -21);
            if (f > 0) for (int x : new int[]{-3, 3}) table(x, y, -17, "birch");
        }
        stairwell(-31, -31, true, 1, Y, 3, h, "stone_brick", "white_concrete");
        stairwell(21, -31, true, 1, Y, 3, h, "stone_brick", "white_concrete");
        way(-2, Y, -14, true, 5);
        // the porch and the clock tower over the entrance, a winding stair up to its lookout
        for (int x : new int[]{-5, 5}) for (int k = 1; k <= 4; k++) for (int z : new int[]{-10}) put(x, Y + k, z, "quartz_pillar");
        box(-6, Y + 5, -13, 6, Y + 5, -9, "smooth_quartz");
        int t = Y + 15;
        building(-4, -23, 4, -15, t, 1, 9, (u, v, len) -> u == 0 || u == len ? "smooth_quartz" : "bricks", "smooth_stone", "smooth_quartz", null);
        spiral(0, -19, t, t + 9, 3.4, "smooth_quartz", "quartz_pillar");
        way(-1, t, -23, true, 3);
        way(-1, t, -15, true, 3);
        for (int[] c : new int[][]{{-4, -23}, {4, -23}, {-4, -15}, {4, -15}}) box(c[0], t + 10, c[1], c[0], t + 13, c[1], "quartz_pillar");
        for (int u = -3; u <= 3; u++) for (int[] c : new int[][]{{u, -23}, {u, -15}, {-4, u - 19}, {4, u - 19}}) put(c[0], t + 10, c[1], "smooth_quartz_slab[type=bottom]");
        for (int k = 0; k <= 4; k++) box(-5 + k, t + 14 + k, -24 + k, 5 - k, t + 14 + k, -14 - k, k % 2 == 0 ? "dark_prismarine" : "prismarine_bricks");
        for (int dx = -2; dx <= 2; dx++) for (int dy = -2; dy <= 2; dy++) if (Math.hypot(dx, dy) <= 2.3) put(dx, t + 6 + dy, -14, Math.hypot(dx, dy) > 1.5 ? "black_concrete" : "white_concrete");
        put(0, t + 7, -14, "black_concrete");
        put(0, t + 6, -14, "black_concrete");
        put(1, t + 6, -14, "black_concrete");
        flag(8, Y, -8, 9, "blue");
        // the court
        pave(12, 2, 34, 22, "orange_terracotta");
        for (int x = 12; x <= 34; x++) for (int z = 2; z <= 22; z++) {
            boolean line = x == 13 || x == 33 || z == 3 || z == 21 || x == 23 || Math.abs(Math.hypot(x - 23, z - 12) - 3) < 0.5
                    || (Math.abs(x - 13) <= 5 || Math.abs(x - 33) <= 5) && (z == 9 || z == 15) || (x == 18 || x == 28) && z >= 9 && z <= 15;
            if (line && x >= 13 && x <= 33 && z >= 3 && z <= 21) put(x, Y, z, "white_concrete");
        }
        for (int s : new int[]{-1, 1}) {
            int x = 23 + s * 10;
            for (int k = 1; k <= 5; k++) put(x, Y + k, 12, "gray_concrete");
            box(x - s, Y + 4, 11, x - s, Y + 6, 13, "white_concrete");
            put(x - s * 2, Y + 4, 12, "orange_stained_glass");
        }
        for (int z = 2; z <= 22; z++) for (int k = 1; k <= 3; k++) put(35, Y + k, z, "iron_bars");
        // stands on the side of the court
        for (int k = 0; k < 3; k++) box(14, Y + 1 + k, -3 - k, 32, Y + 1 + k, -3 - k, "spruce_planks");
        for (int k = 1; k < 3; k++) box(14, Y + 1, -3 - k, 32, Y + k, -3 - k, "spruce_planks");
        // the playground
        pave(-34, 0, -12, 22, "sand");
        for (int x = -35; x <= -11; x++) for (int z : new int[]{-1, 23}) if (Math.abs(x + 23) > 1) put(x, Y + 1, z, "oak_fence");
        for (int z = 0; z <= 22; z++) for (int x : new int[]{-35, -11}) if (x == -35 || Math.abs(z - 11) > 1) put(x, Y + 1, z, "oak_fence");
        // the climbing tower with a slide
        for (int[] c : new int[][]{{-32, 3}, {-28, 3}, {-32, 7}, {-28, 7}}) box(c[0], Y + 1, c[1], c[0], Y + 7, c[1], "oak_log");
        box(-32, Y + 4, 3, -28, Y + 4, 7, "oak_planks");
        for (int k = 0; k <= 2; k++) box(-33 + k, Y + 8 + k, 2 + k, -27 - k, Y + 8 + k, 8 - k, k % 2 == 0 ? "red_wool" : "yellow_wool");
        steps(-31, Y, 11, 'n', 4, 3, "oak", null);
        for (int k = 0; k < 4; k++) {
            put(-27 + k, Y + 4 - k, 4, "yellow_concrete");
            put(-27 + k, Y + 4 - k, 5, "yellow_concrete");
            put(-27 + k, Y + 4 - k, 6, "yellow_concrete");
        }
        // swings, a roundabout, monkey bars
        for (int x : new int[]{-31, -25, -19}) box(x, Y + 1, 17, x, Y + 5, 17, "stripped_spruce_log");
        box(-31, Y + 6, 17, -19, Y + 6, 17, "stripped_spruce_log[axis=x]");
        for (int x : new int[]{-29, -27, -23, -21}) {
            for (int k = 3; k <= 5; k++) put(x, Y + k, 17, "iron_chain");
            put(x, Y + 2, 17, "red_concrete");
        }
        disc(-17, Y + 1, 7, 3.3, "light_blue_concrete");
        ring(-17, Y + 1, 7, 2.3, 3.3, "white_concrete");
        for (int[] d : new int[][]{{2, 0}, {-2, 0}, {0, 2}, {0, -2}}) put(-17 + d[0], Y + 2, 7 + d[1], "iron_bars");
        // the school bus, trees, lamps
        box(8, Y + 1, 28, 18, Y + 1, 30, "yellow_concrete");
        box(8, Y + 2, 28, 18, Y + 3, 30, "yellow_concrete");
        for (int x = 9; x <= 17; x += 2) for (int z : new int[]{28, 30}) put(x, Y + 3, z, "black_stained_glass");
        air(9, Y + 2, 29, 17, Y + 3, 29);
        box(8, Y + 4, 28, 18, Y + 4, 30, "yellow_concrete");
        for (int z = 28; z <= 30; z++) put(18, Y + 3, z, "black_stained_glass");
        for (int x : new int[]{9, 16}) for (int z : new int[]{28, 30}) put(x, Y + 1, z, "black_concrete");
        way(12, Y + 1, 28, true, 2);
        car(-24, 32, true, "red");
        for (int z : new int[]{-4, 8, 20}) for (int s : new int[]{-1, 1}) streetLamp(s * 5, z, -s, 0);
        trees(-9, -6, -16, -7, -25, -7, -33, -8, 11, -8, 36, -8, -8, 14, 9, 25, 9, 15, -20, 37, 6, 37, 28, 38);
        meadow(8);
    }

    private void classroom(int x1, int z1, int x2, int z2, int y) {
        // the board on the west wall, desks in rows facing it
        put(x1, y + 2, z1 + 1, "green_concrete");
        for (int z = z1 + 1; z < z2; z++) for (int k = 2; k <= 3; k++) put(x1, y + k, z, "green_concrete");
        for (int x = x1 + 3; x < x2; x += 3) for (int z = z1 + 1; z < z2; z += 2) {
            put(x, y + 1, z, "birch_slab[type=top]");
            put(x + 1, y + 1, z, "birch_stairs[facing=east]");
        }
    }

    // ---------------------------------------------------------------- 4. the suburb

    void suburb() {
        lawn();
        road(0, true, -40, 40);
        // four houses, each with a drive, a garden and a fence
        villa(-32, -22, 's', "white_concrete", "deepslate_tile", "red");
        villa(12, -22, 's', "light_blue_terracotta", "dark_oak", "blue");
        villa(-32, 12, 'n', "yellow_terracotta", "brick", "yellow");
        villa(12, 12, 'n', "white_terracotta", "deepslate_tile", "white");
        // the water tower stands over the gardens: open stairs, a platform all round the tank
        int h = 5, tx = -5, tz = -32;
        keep(tx - 4, tz - 4, tx + 14, tz + 10);
        for (int f = 0; f <= 4; f++) box(tx, Y + f * h, tz, tx + 10, Y + f * h, tz + 5, f == 0 ? "smooth_stone" : "spruce_planks");
        disc(0, Y + 4 * h, -29, 8.3, "spruce_planks");
        stairwell(tx, tz, true, 1, Y, 4, h, "spruce", "spruce_fence");
        for (int[] c : new int[][]{{tx, tz}, {tx + 10, tz}, {tx, tz + 5}, {tx + 10, tz + 5}}) box(c[0], Y + 1, c[1], c[0], Y + 19, c[1], "spruce_log");
        // the tank on top, on its own legs, so the platform under it is a floor with a roof
        for (int dx = -9; dx <= 9; dx++) for (int dz = -9; dz <= 9; dz++) {
            double d = Math.hypot(dx, dz);
            if (d > 7.4 && d <= 8.3) put(dx, Y + 21, -29 + dz, "spruce_fence");
        }
        box(tx, Y + 21, tz, tx + 10, Y + 25, tz + 5, "air");
        clearAir(tx - 1, Y + 21, tz - 1, tx + 11, Y + 25, tz + 6);
        for (int[] c : new int[][]{{-6, -33}, {6, -33}, {-6, -25}, {6, -25}}) {
            box(c[0], Y + 1, c[1], c[0], Y + 25, c[1], "stripped_spruce_log");
        }
        for (int i = 0; i < 5; i++) for (int lane = 0; lane < 2; lane++) clear(tx + 5 + 5 - 3 - i + 0, Y + 20, tz + 3 + lane);
        for (int k = 0; k < 7; k++) ring(0, Y + 26 + k, -29, 5.4, 6.4, k == 0 || k == 6 ? "gray_concrete" : k == 3 ? "red_concrete" : "light_gray_concrete");
        disc(0, Y + 26, -29, 6.4, "gray_concrete");
        cone(0, Y + 33, -29, 7, 12, "gray_concrete", "light_gray_concrete");
        // the tree house in the big oak
        for (int k = 1; k <= 11; k++) for (int dx = 0; dx <= 1; dx++) for (int dz = 0; dz <= 1; dz++) put(-2 + dx, Y + k, 24 + dz, "oak_log");
        blob(-1, Y + 13.5, 25, 7.5, 4, 7.5, "oak_leaves");
        box(-5, Y + 6, 21, 2, Y + 6, 28, "oak_planks");
        for (int u = -5; u <= 2; u++) for (int z : new int[]{21, 28}) put(u, Y + 7, z, "oak_fence");
        for (int z = 21; z <= 28; z++) for (int x : new int[]{-5, 2}) put(x, Y + 7, z, "oak_fence");
        steps(-3, Y, 34, 'n', 6, 2, "oak", null);
        clear(-3, Y + 7, 28);
        clear(-2, Y + 7, 28);
        for (int k = 1; k <= 11; k++) for (int dx = 0; dx <= 1; dx++) for (int dz = 0; dz <= 1; dz++) put(-2 + dx, Y + k, 24 + dz, "oak_log");
        // the playground between the northern gardens
        pave(-7, -20, 7, -9, "sand");
        box(-5, Y + 1, -12, 4, Y + 1, -12, "oak_log[axis=x]");
        disc(3, Y + 1, -17, 2.3, "red_concrete");
        for (int x : new int[]{-6, 0}) box(x, Y + 1, -17, x, Y + 4, -17, "stripped_oak_log");
        box(-6, Y + 5, -17, 0, Y + 5, -17, "stripped_oak_log[axis=x]");
        for (int x : new int[]{-4, -2}) {
            put(x, Y + 4, -17, "iron_chain");
            put(x, Y + 3, -17, "iron_chain");
            put(x, Y + 2, -17, "blue_concrete");
        }
        for (int x : new int[]{-30, -10, 10, 30}) {
            streetLamp(x, 5, 0, -1);
            streetLamp(x + 4, -5, 0, 1);
        }
        car(-8, 2, true, "red");
        car(26, -3, true, "white");
        trees(-37, -8, -37, 8, 37, -8, 37, 8, -10, -8, 10, 9, -10, 9, -36, 36, 36, 36, 36, -35, -36, -35, -12, 34, 9, 33, 9, -34);
        meadow(10);
    }

    private void clearAir(int x1, int y1, int z1, int x2, int y2, int z2) {
        for (int x = x1; x <= x2; x++) for (int y = y1; y <= y2; y++) for (int z = z1; z <= z2; z++) {
            var b = plan.get(pack(x, y, z));
            if (b != null && b.getMaterial().isAir()) clear(x, y, z);
        }
    }

    /**
     * A family house, 21 by 11 with its garage: a living room and a kitchen, straight stairs up to two bedrooms, a
     * balcony over the garage and a pitched roof. (x1, z1) is the north west corner, the door looks to {@code front}.
     */
    private void villa(int x1, int z1, char front, String wall, String roof, String colour) {
        int x2 = x1 + 13, z2 = z1 + 10, h = 5;
        boolean south = front == 's';
        int fz = south ? z2 : z1, out = south ? 1 : -1;
        keep(x1 - 2, z1 - 3, x1 + 22, z2 + 3);
        building(x1, z1, x2, z2, Y, 2, h, (u, v, len) -> {
            int m = Math.min(u, len - u);
            return m == 0 ? "stripped_spruce_log" : v >= 2 && v <= 3 && (m == 2 || m == 3 || m == 5 && len == 10) ? "glass" : v == 1 ? "stone_bricks" : wall;
        }, "oak_planks", "spruce_planks", null);
        // the garage with the balcony on it
        building(x2, z1 + 1, x2 + 7, z2 - 1, Y, 1, h, (u, v, len) -> u == 0 || u == len ? "stone_bricks" : wall, "smooth_stone", "spruce_planks", "spruce_fence");
        for (int k = 1; k <= 4; k++) for (int z = z1 + 1; z <= z2 - 1; z++) put(x2, Y + k, z, wall);
        int gz = south ? z2 - 1 : z1 + 1;
        for (int x = x2 + 2; x <= x2 + 5; x++) for (int k = 1; k <= 3; k++) clear(x, Y + k, gz);
        way(x2, Y, z1 + 4, false, 2);
        way(x2, Y + h, z1 + 4, false, 2);
        for (int v = 1; v <= 1; v++) for (int z = z1 + 1; z <= z2 - 1; z++) if (z < z1 + 4 || z > z1 + 5) put(x2, Y + h + v, z, "stone_bricks");
        car(x2 + 3, z1 + 4, false, colour);
        // the door, a porch over it, the path and the drive
        way(x1 + 6, Y, fz, true, 2);
        for (int x = x1 + 4; x <= x1 + 9; x++) for (int k = 1; k <= 2; k++) put(x, Y + 4, fz + out * k, "spruce_slab[type=top]");
        for (int x : new int[]{x1 + 4, x1 + 9}) for (int k = 1; k <= 3; k++) put(x, Y + k, fz + out * 2, "spruce_fence");
        for (int k = 1; k <= 7; k++) for (int x = x1 + 6; x <= x1 + 7; x++) if (Math.abs(fz + out * k) > 4) put(x, Y, fz + out * k, "smooth_stone");
        for (int k = 0; k <= 8; k++) for (int x = x2 + 2; x <= x2 + 5; x++) if (Math.abs(gz + out * k) > 4) put(x, Y, gz + out * k, "light_gray_concrete");
        // the stairs along the back wall
        int sz = south ? z1 + 1 : z2 - 2;
        for (int i = 0; i < h - 1; i++) for (int k = 0; k < 2; k++) clear(x1 + 4 + i, Y + h, sz + k);
        steps(x1 + 4, Y, sz, 'e', h, 2, "spruce", "spruce_planks");
        // the kitchen on the left, the living room on the right
        int kz = south ? z2 - 1 : z1 + 1, bz = south ? z1 + 1 : z2 - 1;
        for (int k = 0; k < 4; k++) put(x1 + 1, Y + 1, kz - out * k, k == 1 ? "furnace[facing=east]" : k == 2 ? "water_cauldron[level=3]" : "smooth_quartz");
        table(x1 + 4, Y, kz - out * 3, "oak");
        for (int k = 0; k < 3; k++) put(x2 - 2, Y + 1, kz - out * (1 + k), colour + "_wool");
        put(x2 - 5, Y + 1, kz - out * 2, "dark_oak_slab[type=bottom]");
        put(x2 - 1, Y + 1, bz, "bookshelf");
        put(x2 - 1, Y + 2, bz, "bookshelf");
        // upstairs: two bedrooms with a wall between
        for (int z = z1 + 1; z < z2; z++) if (south ? z > z1 + 3 : z < z2 - 3) for (int k = 1; k < h; k++) put(x1 + 7, Y + h + k, z, "white_terracotta");
        way(x1 + 7, Y + h, south ? z1 + 4 : z2 - 5, false, 2);
        String head = south ? "south" : "north";
        for (int x : new int[]{x1 + 2, x1 + 10}) {
            put(x, Y + h + 1, kz, colour + "_bed[part=head,facing=" + head + "]");
            put(x, Y + h + 1, kz - out, colour + "_bed[part=foot,facing=" + head + "]");
            put(x + 1, Y + h + 1, kz, "barrel[facing=up]");
        }
        // the roof
        roof(x1, z1, x2, z2, Y + 2 * h + 1, roof, true, wall);
        // the garden behind: a table, a hedge
        int back = south ? z1 - 3 : z2 + 3;
        table(x1 + 10, Y, back, "spruce");
        for (int x = x1 - 2; x <= x1 + 22; x++) if (Math.abs(x) <= HALF && has(x, Y, south ? z1 - 7 : z2 + 7)) put(x, Y + 1, south ? z1 - 7 : z2 + 7, "oak_leaves[persistent=true]");
    }

    // ---------------------------------------------------------------- 5. the coast

    void coast() {
        for (int x = -HALF; x <= HALF; x++) for (int z = -HALF; z <= HALF; z++) {
            double shore = 7 + (noise(x, 0, 12) - 0.5) * 7;
            if (z > shore) {
                earth(x, z, -Math.min(4, 1 + (int) ((z - shore) / 3)), "sand", "sandstone");
                for (int y = gy(x, z) + 1; y <= Y; y++) put(x, y, z, "water");
            } else earth(x, z, 0, z > shore - 11 ? "sand" : "grass_block", z > shore - 11 ? "sandstone" : "dirt");
        }
        // the promenade along the beach
        for (int x = -HALF; x <= HALF; x++) for (int z = -11; z <= -6; z++) put(x, Y, z, z == -11 || z == -6 ? "stone_bricks" : (x + z) % 4 == 0 ? "smooth_red_sandstone" : "smooth_sandstone");
        // the hotel
        int h = 5;
        building(-34, -31, -6, -16, Y, 4, h, (u, v, len) -> u == 0 || u == len ? "orange_terracotta" : v <= 3 && Math.min(u, len - u) % 4 != 0 ? "light_blue_stained_glass" : "white_concrete", "birch_planks", "white_concrete", "white_concrete");
        for (int f = 1; f < 4; f++) {
            int y = Y + f * h;
            for (int x = -32; x <= -8; x++) for (int z = -15; z <= -13; z++) {
                put(x, y, z, "white_concrete");
                if (z == -13 || x == -32 || x == -8) put(x, y + 1, z, "light_blue_stained_glass");
            }
            for (int x : new int[]{-31, -25, -19, -13}) way(x, y, -16, true, 2);
            // rooms along the front, a corridor behind
            for (int k = 1; k < h; k++) {
                box(-33, y + k, -22, -7, y + k, -22, "white_terracotta");
                for (int x : new int[]{-28, -22, -16, -10}) box(x, y + k, -21, x, y + k, -17, "white_terracotta");
            }
            for (int x : new int[]{-31, -25, -19, -13}) {
                way(x, y, -22, true, 2);
                put(x + 2, y + 1, -21, "red_bed[part=head,facing=north]");
                put(x + 2, y + 1, -20, "red_bed[part=foot,facing=north]");
            }
        }
        for (int x : new int[]{-32, -8}) for (int z : new int[]{-13}) box(x, Y + 1, z, x, Y + 15, z, "white_concrete");
        box(-26, Y + 1, -20, -18, Y + 1, -20, "dark_oak_planks");
        for (int x : new int[]{-30, -12}) for (int z : new int[]{-27, -20}) table(x, Y, z, "birch");
        stairwell(-25, -31, true, 1, Y, 4, h, "birch", "white_terracotta");
        way(-22, Y, -16, true, 5);
        for (int x : new int[]{-30, -13}) {
            table(x, Y + 20, -20, "birch");
            box(x - 2, Y + 21, -23, x + 2, Y + 21, -23, "orange_wool");
        }
        // the pool
        pave(-3, -31, 10, -14, "smooth_quartz");
        box(-1, Y - 2, -28, 7, Y, -18, "smooth_quartz");
        box(0, Y - 1, -27, 6, Y, -19, "water");
        for (int z = -27; z <= -18; z += 4) {
            put(9, Y + 1, z, "birch_stairs[facing=east]");
            put(8, Y + 1, z, "birch_slab[type=bottom]");
        }
        // the lighthouse on its rock
        lighthouse(25, -23);
        // the pier with a pavilion at its end
        for (int z = 0; z <= 35; z++) for (int x = -2; x <= 2; x++) {
            put(x, Y + 1, z, "spruce_planks");
            clear(x, Y + 2, z);
        }
        steps(-2, Y, -1, 's', 1, 5, "spruce", null);
        disc(0, Y + 1, 31, 7.3, "spruce_planks");
        for (int z = 6; z <= 23; z++) for (int x : new int[]{-2, 2}) if (z % 6 != 0) put(x, Y + 2, z, "spruce_fence");
        for (int z = 6; z <= 24; z += 6) for (int x : new int[]{-2, 2}) {
            for (int y = Y - 5; y <= Y; y++) put(x, y, z, "spruce_log");
            put(x, Y + 2, z, "spruce_fence");
            put(x, Y + 3, z, "lantern[hanging=false]");
        }
        for (int i = 0; i < 8; i++) {
            double a = Math.PI / 4 * i + Math.PI / 8;
            int x = (int) Math.round(Math.cos(a) * 6), z = 31 + (int) Math.round(Math.sin(a) * 6);
            for (int y = Y - 5; y <= Y; y++) put(x, y, z, "spruce_log");
            for (int k = 2; k <= 5; k++) put(x, Y + k, z, "white_concrete");
        }
        cone(0, Y + 6, 31, 7.4, 16, "red_wool", "white_wool");
        keep(-8, 23, 8, 39);
        for (int x : new int[]{-3, 3}) table(x, Y + 1, 31, "spruce");
        // the yacht: a deck to stand on and a bridge
        yacht(20, 23);
        // the beach
        String[] cloth = {"red", "yellow", "light_blue", "lime", "orange"};
        int[][] spots = {{-33, 0}, {-26, 1}, {-19, -1}, {-12, 1}, {12, 0}, {30, 0}};
        for (int i = 0; i < spots.length; i++) {
            int x = spots[i][0], z = spots[i][1];
            for (int k = 1; k <= 3; k++) put(x, Y + k, z, "birch_fence");
            for (int dx = -2; dx <= 2; dx++) for (int dz = -2; dz <= 2; dz++) if (Math.abs(dx) + Math.abs(dz) <= 3) put(x + dx, Y + 4, z + dz, (dx + dz) % 2 == 0 ? cloth[i % 5] + "_wool" : "white_wool");
            put(x + 1, Y + 1, z + 1, cloth[i % 5] + "_carpet");
            put(x + 1, Y + 1, z + 2, cloth[i % 5] + "_carpet");
        }
        // the lifeguard's tower
        for (int[] c : new int[][]{{19, -3}, {23, -3}, {19, 1}, {23, 1}}) box(c[0], Y + 1, c[1], c[0], Y + 8, c[1], "white_concrete");
        box(19, Y + 5, -3, 23, Y + 5, 1, "white_concrete");
        box(18, Y + 9, -4, 24, Y + 9, 2, "red_concrete");
        for (int x = 20; x <= 22; x++) put(x, Y + 6, 1, "oak_fence");
        for (int z = -2; z <= 0; z++) put(23, Y + 6, z, "oak_fence");
        steps(14, Y, -2, 'e', 5, 2, "birch", null);
        // kiosks on the promenade
        stall(-30, -9, true, "red");
        stall(12, -9, true, "yellow");
        for (int x : new int[]{-36, -20, -6, 6, 18, 34}) streetLamp(x, -5, 0, -1);
        for (int x : new int[]{-24, -14, 2, 30}) bench(x, Y, -8, "north", true);
        palm(15, -14);
        palm(-37, -14);
        palm(-37, -26);
        palm(13, -28);
        palm(36, -10);
        palm(-37, -3);
        palm(8, -3);
        meadow(6);
    }

    void palm(int x, int z) {
        int y = gy(x, z), h = 7 + r.nextInt(2);
        for (int k = 1; k <= h; k++) put(x, y + k, z, "stripped_jungle_log");
        for (int[] d : new int[][]{{1, 0}, {-1, 0}, {0, 1}, {0, -1}, {1, 1}, {-1, 1}, {1, -1}, {-1, -1}}) for (int k = 1; k <= 3; k++) {
            if (d[0] != 0 && d[1] != 0 && k == 3) continue;
            put(x + d[0] * k, y + h + (k == 1 ? 1 : k == 2 ? 1 : 0), z + d[1] * k, "jungle_leaves[persistent=true]");
        }
        put(x, y + h + 1, z, "jungle_leaves[persistent=true]");
    }

    private void lighthouse(int cx, int cz) {
        keep(cx - 10, cz - 9, cx + 10, cz + 10);
        for (int dx = -10; dx <= 10; dx++) for (int dz = -10; dz <= 10; dz++) {
            double d = Math.hypot(dx, dz) + (noise(cx + dx, cz + dz, 4) - 0.5) * 2;
            int top = d < 7 ? 3 : d < 8.2 ? 2 : d < 9.4 ? 1 : 0;
            for (int k = 1; k <= top; k++) put(cx + dx, Y + k, cz + dz, patch(cx + dx, cz + dz, "stone", "andesite", "stone", "cobblestone"));
        }
        int base = Y + 3, top = Y + 27;
        for (int x = cx - 1; x <= cx + 1; x++) for (int z = cz + 5; z <= cz + 12; z++) for (int k = 1; k <= 6; k++) clear(x, Y + k, z);
        steps(cx - 1, Y, cz + 10, 'n', 3, 3, "stone_brick", "stone_bricks");
        for (int x = cx - 1; x <= cx + 1; x++) for (int z = cz + 4; z <= cz + 7; z++) for (int k = 1; k <= 3; k++) put(x, Y + k, z, "stone_bricks");
        disc(cx, base, cz, 5.4, "stone_bricks");
        for (int y = base + 1; y < top; y++) {
            for (int dx = -4; dx <= 4; dx++) for (int dz = -4; dz <= 4; dz++) if (Math.hypot(dx, dz) <= 3.5) clear(cx + dx, y, cz + dz);
            ring(cx, y, cz, 3.5, 4.5, (y - base - 1) / 4 % 2 == 0 ? "white_concrete" : "red_concrete");
            if ((y - base) % 8 == 4) for (int[] d : new int[][]{{4, 0}, {-4, 0}, {0, 4}, {0, -4}}) put(cx + d[0], y, cz + d[1], "glass");
        }
        disc(cx, top, cz, 6.4, "smooth_stone");
        spiral(cx, cz, base, top, 3.5, "smooth_stone", "polished_andesite");
        way(cx - 1, base, cz + 4, true, 3);
        ring(cx, top + 1, cz, 5.4, 6.4, "iron_bars");
        // the lamp hangs under the roof, out of the way of the stairs
        for (int[] c : new int[][]{{-3, -3}, {3, -3}, {-3, 3}, {3, 3}}) box(cx + c[0], top + 1, cz + c[1], cx + c[0], top + 5, cz + c[1], "white_concrete");
        for (int k = 4; k <= 5; k++) disc(cx, top + k, cz, 1.5, "sea_lantern");
        box(cx, top + 6, cz, cx, top + 10, cz, "iron_chain");
        cone(cx, top + 6, cz, 5.4, 12, "red_concrete", "red_terracotta");
    }

    private void yacht(int cx, int cz) {
        for (int dz = -8; dz <= 9; dz++) {
            double half = dz > 4 ? 3.4 - (dz - 4) * 0.7 : 3.4;
            for (int dx = -4; dx <= 4; dx++) {
                if (Math.abs(dx) > half) continue;
                boolean edge = Math.abs(dx) + 1 > half || dz == -8 || dz == 9;
                put(cx + dx, Y - 1, cz + dz, "white_concrete");
                put(cx + dx, Y, cz + dz, edge ? "blue_concrete" : "white_concrete");
                put(cx + dx, Y + 1, cz + dz, edge ? "white_concrete" : "birch_planks");
                if (edge && dz > -7) put(cx + dx, Y + 2, cz + dz, "white_concrete");
            }
        }
        box(cx - 2, Y + 2, cz - 3, cx + 2, Y + 4, cz + 3, "white_concrete");
        air(cx - 1, Y + 2, cz - 2, cx + 1, Y + 4, cz + 2);
        for (int x = cx - 1; x <= cx + 1; x++) for (int z : new int[]{cz + 3}) put(x, Y + 3, z, "black_stained_glass");
        for (int z = cz - 1; z <= cz + 1; z++) for (int x : new int[]{cx - 2, cx + 2}) put(x, Y + 3, z, "black_stained_glass");
        box(cx - 2, Y + 5, cz - 3, cx + 2, Y + 5, cz + 3, "white_concrete");
        way(cx, Y + 1, cz - 3, true, 1);
        for (int k = 0; k < 4; k++) put(cx - 1, Y + 2 + k, cz - 4, "ladder[facing=north]");
        put(cx, Y + 6, cz + 2, "smooth_quartz");
        for (int k = 6; k <= 9; k++) put(cx + 1, Y + k, cz - 2, "iron_bars");
        // the gangway from the pier
        for (int x = 3; x <= cx - 3; x++) put(x, Y + 1, cz - 5, "spruce_planks");
        for (int k = 2; k <= 3; k++) for (int x = 1; x <= cx - 3; x++) clear(x, Y + k, cz - 5);
    }
}
