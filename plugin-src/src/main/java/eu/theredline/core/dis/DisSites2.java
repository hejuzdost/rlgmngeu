package eu.theredline.core.dis;

import java.util.Random;

/** The maps of Katastrofy, part two: the prison, the oil rig, the castle, the funfair and the building site. */
final class DisSites2 extends DisSites {
    DisSites2(Random r) {
        super(r);
    }

    // ---------------------------------------------------------------- 6. the prison

    void prison() {
        lawn();
        int wx = 35, wz1 = -34, wz2 = 27, wh = 8;
        pave(-wx, wz1, wx, wz2, "stone", "andesite", "smooth_stone", "andesite");
        // the outer wall, three thick, a walk with battlements on it, stairs up at both sides of the gate
        keep(-wx - 1, wz1 - 1, wx + 1, wz2 + 1);
        for (int x = -wx; x <= wx; x++) for (int z = wz1; z <= wz2; z++) {
            int d = Math.min(Math.min(x + wx, wx - x), Math.min(z - wz1, wz2 - z));
            if (d > 2) continue;
            for (int k = 1; k <= wh; k++) put(x, Y + k, z, k == wh ? "smooth_stone" : k == 1 ? "stone_bricks" : "light_gray_concrete");
            if (d == 0) put(x, Y + wh + 1, z, "stone_bricks");
            if (d == 0 && (x + z) % 2 == 0) put(x, Y + wh + 2, z, "iron_bars");
        }
        for (int[] c : new int[][]{{-wx - 1, wz1 - 1}, {wx - 6, wz1 - 1}, {-wx - 1, wz2 - 6}, {wx - 6, wz2 - 6}}) watchtower(c[0], c[1], wh);
        for (int s : new int[]{-1, 1}) {
            // up to the walk from the yard
            if (s < 0) steps(-14, Y, wz2 - 4, 'w', wh, 2, "stone_brick", "stone_bricks");
            else steps(14, Y, wz2 - 4, 'e', wh, 2, "stone_brick", "stone_bricks");
        }
        // the gate and its house
        for (int x = -3; x <= 3; x++) for (int z = wz2 - 2; z <= wz2; z++) for (int k = 1; k <= 4; k++) clear(x, Y + k, z);
        for (int x = -3; x <= 3; x++) if (Math.abs(x) > 1) for (int k = 1; k <= 4; k++) put(x, Y + k, wz2 - 1, "iron_bars");
        for (int s : new int[]{-1, 1}) box(s * 4, Y + 1, wz2 + 1, s * 5, Y + 11, wz2 - 2, "stone_bricks");
        box(-5, Y + 10, wz2 + 1, 5, Y + 11, wz2 + 1, "stone_bricks");
        box(-3, Y + 10, wz2 + 1, 3, Y + 10, wz2 + 1, "black_concrete");
        pave(-3, wz2 - 2, 3, HALF, "gray_concrete");
        road(35, true, -40, 40);
        // the cell block: a hall open to the top, cells on both sides along galleries
        int h = 5, x1 = -21, x2 = 21, z1 = -29, z2 = -11;
        building(x1, z1, x2, z2, Y, 3, h, (u, v, len) -> u == 0 || u == len ? "stone_bricks" : v == 3 && Math.min(u, len - u) % 4 == 2 ? "iron_bars" : "gray_concrete", "smooth_stone", "stone_bricks", "stone_brick_wall");
        for (int f = 0; f < 3; f++) {
            int y = Y + f * h;
            // the hall in the middle
            if (f > 0) for (int x = x1 + 8; x <= x2 - 3; x++) for (int z = -21; z <= -19; z++) clear(x, y, z);
            if (f > 0) for (int x = x1 + 8; x <= x2 - 3; x++) for (int z : new int[]{-22, -18}) put(x, y + 1, z, "iron_bars");
            for (int[] row : new int[][]{{z1 + 1, z1 + 4}, {z2 - 4, z2 - 1}}) {
                boolean north = row[0] == z1 + 1;
                int bars = north ? row[1] + 1 : row[0] - 1;
                for (int x = x1 + 7; x <= x2 - 1; x++) for (int k = 1; k < h; k++) {
                    if ((x - x1 - 7) % 4 == 0) for (int z = row[0]; z <= row[1]; z++) put(x, y + k, z, "light_gray_concrete");
                    put(x, y + k, bars, k == h - 1 || (x - x1 - 7) % 4 == 0 ? "light_gray_concrete" : "iron_bars");
                }
                for (int x = x1 + 8; x + 2 <= x2 - 1; x += 4) {
                    boolean entry = !north && f == 0 && x + 2 >= -3 && x <= 3;
                    if (entry) continue;
                    // an open door in every cell, a bunk, a basin
                    for (int k = 1; k <= 3; k++) clear(x + 1, y + k, bars);
                    int back = north ? row[0] : row[1], to = north ? 1 : -1;
                    put(x, y + 1, back, "gray_bed[part=head,facing=" + (north ? "north" : "south") + "]");
                    put(x, y + 1, back + to, "gray_bed[part=foot,facing=" + (north ? "north" : "south") + "]");
                    put(x + 2, y + 1, back, "cauldron");
                }
            }
        }
        // through the middle of the south row: the way in
        for (int z = z2 - 5; z <= z2; z++) for (int x = -2; x <= 2; x++) for (int k = 1; k <= 3; k++) clear(x, Y + k, z);
        for (int z = z2 - 5; z < z2; z++) for (int x : new int[]{-3, 3}) box(x, Y + 1, z, x, Y + 4, z, "light_gray_concrete");
        stairwell(-26, x1, false, 1, Y, 3, h, "stone_brick", "gray_concrete");
        box(-14, Y + 1, -20, -11, Y + 1, -20, "smooth_stone_slab[type=top]");
        // the lookout on its roof
        int t = Y + 15;
        building(-1, -24, 7, -16, t, 1, 8, (u, v, len) -> u == 0 || u == len ? "stone_bricks" : v >= 5 && v <= 6 ? "glass" : "light_gray_concrete", "smooth_stone", "stone_bricks", null);
        spiral(3, -20, t, t + 8, 3.4, "stone_brick", "polished_andesite");
        way(2, t, -16, true, 3);
        way(2, t, -24, true, 3);
        for (int[] c : new int[][]{{-1, -24}, {7, -24}, {-1, -16}, {7, -16}}) box(c[0], t + 9, c[1], c[0], t + 12, c[1], "stone_bricks");
        for (int u = 0; u <= 6; u++) for (int[] c : new int[][]{{u, -24}, {u, -16}, {-1, u - 23}, {7, u - 23}}) put(c[0], t + 9, c[1], "stone_brick_wall");
        box(-2, t + 13, -25, 8, t + 13, -15, "dark_prismarine");
        put(3, t + 14, -20, "sea_lantern");
        // the yard: a pitch, tables, weights
        pave(-28, -6, -8, 12, "coarse_dirt", "packed_mud", "coarse_dirt");
        for (int x = -28; x <= -8; x++) for (int z = -6; z <= 12; z++) if (x == -28 || x == -8 || z == -6 || z == 12 || z == 3 || Math.abs(Math.hypot(x + 18, z - 3) - 3) < 0.5) put(x, Y, z, "white_concrete");
        for (int z : new int[]{-6, 12}) {
            box(-20, Y + 1, z, -20, Y + 3, z, "white_concrete");
            box(-16, Y + 1, z, -16, Y + 3, z, "white_concrete");
            box(-20, Y + 4, z, -16, Y + 4, z, "white_concrete");
        }
        for (int x : new int[]{-4, 1, 6}) for (int z : new int[]{0, 5}) table(x, Y, z, "spruce");
        // the canteen
        building(12, -5, 30, 11, Y, 1, h, windows("light_gray_concrete", "stone_bricks", "iron_bars"), "smooth_stone", "stone_bricks", "stone_brick_wall");
        way(12, Y, 2, false, 3);
        way(20, Y, 11, true, 3);
        for (int x : new int[]{17, 21, 25}) for (int z : new int[]{-1, 3, 7}) table(x, Y, z, "oak");
        box(28, Y + 1, -3, 28, Y + 1, 9, "smooth_quartz");
        steps(13, Y, 12, 'e', 5, 2, "stone_brick", "stone_bricks");
        clear(16, Y + 6, 11);
        clear(17, Y + 6, 11);
        for (int x : new int[]{-30, 31}) for (int z : new int[]{-8, 14}) floodlight(x, z);
        car(-24, 36, true, "blue");
        car(12, 32, true, "white");
        trees(-10, 30, 10, 30, -26, 30, 24, 30);
        meadow(8);
    }

    private void watchtower(int x, int z, int wh) {
        keep(x - 1, z - 1, x + 8, z + 8);
        box(x, Y, z, x + 7, Y + wh, z + 7, "stone_bricks");
        air(x + 1, Y + wh + 1, z + 1, x + 6, Y + wh + 5, z + 6);
        for (int u = 0; u <= 7; u++) for (int[] c : new int[][]{{x + u, z}, {x + u, z + 7}, {x, z + u}, {x + 7, z + u}}) {
            boolean corner = (c[0] == x || c[0] == x + 7) && (c[1] == z || c[1] == z + 7);
            for (int k = 1; k <= 5; k++) put(c[0], Y + wh + k, c[1], corner || k == 5 ? "stone_bricks" : k == 1 ? "gray_concrete" : k <= 4 && u % 7 != 0 ? "glass" : "gray_concrete");
        }
        // open towards the walks on the inner sides
        int ix = x < 0 ? x + 7 : x, iz = z < 0 ? z + 7 : z, wx = x < 0 ? x + 2 : x + 4, wz = z < 0 ? z + 2 : z + 4;
        way(ix, Y + wh, wz, false, 2);
        way(wx, Y + wh, iz, true, 2);
        for (int k = 0; k <= 3; k++) box(x - 1 + k, Y + wh + 6 + k, z - 1 + k, x + 8 - k, Y + wh + 6 + k, z + 8 - k, "dark_prismarine");
        put(x + 3, Y + wh + 5, z + 3, "sea_lantern");
        for (int dx = 3; dx <= 4; dx++) for (int dz = 3; dz <= 4; dz++) put(x + dx, Y + wh + 5, z + dz, "sea_lantern");
    }

    private void floodlight(int x, int z) {
        for (int k = 1; k <= 9; k++) put(x, Y + k, z, "iron_bars");
        box(x - 1, Y + 10, z, x + 1, Y + 11, z, "sea_lantern");
        put(x, Y + 12, z, "smooth_stone_slab[type=bottom]");
    }

    // ---------------------------------------------------------------- 7. the oil rig

    void rig() {
        for (int x = -HALF; x <= HALF; x++) for (int z = -HALF; z <= HALF; z++) {
            earth(x, z, -4, noise(x, z, 6) > 0.6 ? "gravel" : "sand", "sandstone");
            for (int y = Y - 3; y <= Y; y++) put(x, y, z, "water");
        }
        int d1 = Y + 8, h = 5;
        // the legs with their braces, the main deck on them
        for (int x : new int[]{-22, 0, 22}) for (int z : new int[]{-20, 14}) {
            box(x - 1, Y - 4, z - 1, x + 1, d1, z + 1, "yellow_concrete");
            box(x - 1, Y + 1, z - 1, x + 1, Y + 1, z + 1, "black_concrete");
        }
        for (int z : new int[]{-20, 14}) for (int s : new int[]{-1, 1}) {
            line(s * 2, Y + 1, z, s * 20, Y + 7, z, "orange_concrete");
            line(s * 20, Y + 1, z, s * 2, Y + 7, z, "orange_concrete");
        }
        for (int x : new int[]{-22, 22}) {
            line(x, Y + 1, -18, x, Y + 7, 12, "orange_concrete");
            line(x, Y + 1, 12, x, Y + 7, -18, "orange_concrete");
        }
        keep(-27, -26, 27, 20);
        for (int x = -26; x <= 26; x++) for (int z = -25; z <= 18; z++) {
            boolean rim = x == -26 || x == 26 || z == -25 || z == 18;
            put(x, d1, z, rim ? "yellow_concrete" : (x + 26) % 9 == 0 || (z + 25) % 9 == 0 ? "gray_concrete" : "light_gray_concrete");
            if (rim) put(x, d1 + 1, z, "iron_bars");
        }
        // the dock at the water with stairs up, boats on it
        box(-10, Y, 27, 10, Y, 33, "spruce_planks");
        for (int x : new int[]{-10, 10}) for (int z : new int[]{27, 33}) box(x, Y - 4, z, x, Y + 2, z, "spruce_log");
        steps(-2, Y, 26, 'n', 8, 4, "stone_brick", null);
        for (int x = -2; x <= 1; x++) for (int k = 1; k <= 3; k++) clear(x, d1 + k, 18);
        for (int z = 19; z <= 26; z++) for (int x : new int[]{-3, 2}) put(x, Y + 27 - z + 1, z, "iron_bars");
        lifeboat(-15, 29);
        lifeboat(14, 29);
        // where the crew lives: three floors, a helipad over the sea
        building(-25, -24, -8, -8, d1, 3, h, windows("white_concrete", "orange_concrete", "light_blue_stained_glass"), "light_gray_concrete", "orange_concrete", "iron_bars");
        stairwell(-22, -25, false, 1, d1, 3, h, "smooth_quartz", "light_gray_concrete");
        way(-16, d1, -8, true, 3);
        for (int f = 0; f < 3; f++) {
            int y = d1 + f * h;
            if (f == 0) for (int x : new int[]{-16, -12}) for (int z : new int[]{-21, -16, -12}) table(x, y, z, "birch");
            else for (int z = -22; z <= -11; z += 4) {
                put(-10, y + 1, z, (f == 1 ? "blue" : "red") + "_bed[part=head,facing=east]");
                put(-11, y + 1, z, (f == 1 ? "blue" : "red") + "_bed[part=foot,facing=east]");
                put(-9, y + 1, z + 1, "barrel[facing=up]");
                desk(-16, y, z, 's');
            }
        }
        int hp = d1 + 15;
        disc(-11, hp, -16, 7.2, "gray_concrete");
        ring(-11, hp, -16, 6.2, 7.2, "yellow_concrete");
        for (int k = -2; k <= 2; k++) for (int s : new int[]{-1, 1}) put(-11 + s * 2, hp, -16 + k, "white_concrete");
        box(-12, hp, -16, -10, hp, -16, "white_concrete");
        for (int z = -24; z <= -8; z++) if (Math.abs(z + 16) < 7) clear(-8, hp + 1, z);
        // the drilling tower
        int cx = 13, cz = -12;
        box(cx - 6, d1 + 1, cz - 6, cx + 6, d1 + 1, cz + 6, "smooth_stone");
        steps(cx - 1, d1, cz + 7, 'n', 1, 3, "stone_brick", null);
        for (int k = 0; k <= 30; k++) {
            int w = 6 - k / 6, y = d1 + 1 + k;
            boolean band = k % 6 == 5;
            for (int u = -w; u <= w; u++) for (int[] c : new int[][]{{u, -w}, {u, w}, {-w, u}, {w, u}}) {
                boolean corner = Math.abs(c[0]) == w && Math.abs(c[1]) == w;
                boolean brace = Math.abs(u) == Math.abs(w - 1 - Math.floorMod(k, 6)) && k > 5;
                if (corner || band || brace && k % 6 < w) put(cx + c[0], y + 1, cz + c[1], corner ? "red_concrete" : band ? "white_concrete" : "iron_bars");
            }
        }
        // a platform half way up it, stairs from the deck
        box(cx - 6, d1 + 11, cz - 6, cx + 6, d1 + 11, cz + 6, "light_gray_concrete");
        for (int u = -6; u <= 6; u++) for (int[] c : new int[][]{{u, -6}, {u, 6}, {-6, u}, {6, u}}) put(cx + c[0], d1 + 12, cz + c[1], "iron_bars");
        box(cx, d1 + 2, cz, cx, d1 + 28, cz, "polished_blackstone");
        box(cx - 1, d1 + 2, cz - 1, cx + 1, d1 + 4, cz + 1, "gray_concrete");
        put(cx, d1 + 33, cz, "redstone_block");
        steps(cx - 3, d1, cz + 8, 'e', 11, 2, "stone_brick", null);
        for (int x = cx + 6; x <= cx + 8; x++) for (int z = cz + 5; z <= cz + 9; z++) if (x > cx + 6 || z < cz + 8) put(x, d1 + 11, z, "light_gray_concrete");
        for (int x = cx + 6; x <= cx + 7; x++) for (int z = cz + 8; z <= cz + 9; z++) for (int k = 12; k <= 14; k++) clear(x, d1 + k, z);
        put(cx + 7, d1 + 11, cz + 8, "stone_brick_stairs[facing=east]");
        put(cx + 7, d1 + 11, cz + 9, "stone_brick_stairs[facing=east]");
        for (int z = cz + 5; z <= cz + 7; z++) for (int k = 12; k <= 14; k++) clear(cx + 6, d1 + k, z);
        clear(cx + 6, d1 + 12, cz + 6);
        for (int z = cz + 5; z <= cz + 9; z++) put(cx + 9, d1 + 12, z, "iron_bars");
        for (int z = cz + 5; z <= cz + 9; z++) put(cx + 9, d1 + 11, z, "light_gray_concrete");
        for (int x = cx + 6; x <= cx + 9; x++) put(x, d1 + 12, cz + 10, "iron_bars");
        for (int x = cx + 6; x <= cx + 9; x++) put(x, d1 + 11, cz + 10, "light_gray_concrete");
        box(cx + 9, d1 + 1, cz + 10, cx + 9, d1 + 10, cz + 10, "yellow_concrete");
        // tanks, containers, pipes and the crane on the deck
        for (int x : new int[]{-21, -13}) {
            for (int k = 1; k <= 5; k++) ring(x, d1 + k, -1, 2.2, 3.2, k == 3 ? "orange_concrete" : "white_concrete");
            disc(x, d1 + 5, -1, 3.2, "smooth_stone");
        }
        for (int x = -10; x <= 6; x++) put(x, d1 + 1, -1, x % 4 == 0 ? "polished_andesite" : "red_concrete");
        for (int x = -6; x <= -4; x++) clear(x, d1 + 1, -1);
        for (int z = -5; z <= -2; z++) put(6, d1 + 1, z, "red_concrete");
        container(-22, d1, 6, true, "blue");
        container(-22, d1, 11, true, "red");
        container(-20, d1 + 4, 8, true, "green");
        crane(20, d1, 11, 13, 14, "yellow_concrete");
        crates(8, d1, 13);
        crates(5, d1, 8);
    }

    private void lifeboat(int cx, int cz) {
        for (int dz = -3; dz <= 3; dz++) for (int dx = -1; dx <= 1; dx++) {
            if (Math.abs(dz) == 3 && dx != 0) continue;
            put(cx + dx, Y, cz + dz, "orange_concrete");
            boolean edge = dx != 0 || Math.abs(dz) == 3;
            if (edge) put(cx + dx, Y + 1, cz + dz, dx == 0 || dz % 2 == 0 ? "orange_concrete" : "white_concrete");
        }
    }

    /** A tower crane: a lattice mast with a ladder inside, a cabin, a jib to walk on over to the west. */
    private void crane(int x, int y0, int z, int height, int jib, String colour) {
        for (int k = 1; k <= height; k++) {
            for (int[] c : new int[][]{{-1, -1}, {1, -1}, {-1, 1}, {1, 1}}) put(x + c[0], y0 + k, z + c[1], colour);
            put(x, y0 + k, z - 1, k % 4 == 0 ? colour : "iron_block");
            put(x, y0 + k, z, "ladder[facing=south]");
            if (k % 4 == 0) {
                put(x - 1, y0 + k, z, colour);
                put(x + 1, y0 + k, z, colour);
            }
        }
        int y = y0 + height + 1;
        for (int dx = -2; dx <= 2; dx++) for (int dz = -2; dz <= 2; dz++) if (dx != 0 || dz != 0) put(x + dx, y, z + dz, "gray_concrete");
        put(x, y, z, "ladder[facing=south]");
        put(x, y, z - 1, "gray_concrete");
        for (int u = 3; u <= jib; u++) for (int dz = -1; dz <= 1; dz++) {
            put(x - u, y, z + dz, dz == 0 ? "gray_concrete" : colour);
            if (dz != 0 && u % 2 == 1) put(x - u, y + 1, z + dz, "iron_bars");
        }
        for (int u = 3; u <= 6; u++) for (int dz = -1; dz <= 1; dz++) put(x + u, y, z + dz, u > 4 ? "gray_concrete" : colour);
        box(x + 5, y - 2, z - 1, x + 6, y - 1, z + 1, "light_gray_concrete");
        // the mast above, the ropes to both ends
        for (int[] c : new int[][]{{-1, -2}, {1, -2}}) box(x + c[0], y + 1, z + c[1], x + c[0], y + 4, z + c[1], colour);
        box(x - 1, y + 5, z - 2, x + 1, y + 5, z - 2, colour);
        box(x - 2, y + 1, z + 1, x - 2, y + 3, z + 2, "glass");
        for (int k = 1; k <= 7; k++) put(x - jib + 1, y - k, z, k == 7 ? "iron_block" : "iron_chain");
    }

    // ---------------------------------------------------------------- 8. the castle

    void fort() {
        lawn();
        int x1 = -27, x2 = 27, z1 = -34, z2 = 11, wh = 9;
        // the moat in front of it, a bridge over
        for (int x = -HALF; x <= HALF; x++) for (int z = 15; z <= 21; z++) {
            for (int k = 0; k <= 2; k++) put(x, Y - k, z, "water");
            put(x, Y - 3, z, "gravel");
        }
        for (int x = -HALF; x <= HALF; x++) for (int z : new int[]{14, 22}) put(x, Y, z, patch(x, z, "stone_bricks", "cobblestone", "mossy_stone_bricks"));
        for (int z = 13; z <= 23; z++) for (int x = -3; x <= 3; x++) {
            put(x, Y, z, "spruce_planks");
            if (Math.abs(x) == 3 && z > 13 && z < 23) put(x, Y + 1, z, "spruce_fence");
        }
        for (int z : new int[]{16, 20}) for (int x : new int[]{-3, 3}) box(x, Y - 3, z, x, Y - 1, z, "spruce_log");
        pave(x1, z1, x2, z2, "cobblestone", "andesite", "stone_bricks", "cobblestone");
        // the curtain wall, a walk on it between battlements
        keep(x1 - 6, z1 - 5, x2 + 6, z2 + 4);
        for (int x = x1; x <= x2; x++) for (int z = z1; z <= z2; z++) {
            int d = Math.min(Math.min(x - x1, x2 - x), Math.min(z - z1, z2 - z));
            if (d > 2) continue;
            for (int k = 1; k <= wh; k++) put(x, Y + k, z, k == wh ? "smooth_stone" : patch(x + k * 3, z + k * 2, "stone_bricks", "stone_bricks", "stone_bricks", "cracked_stone_bricks", "mossy_stone_bricks"));
            if (d == 0) put(x, Y + wh + 1, z, "stone_bricks");
            if (d == 0 && (x + z) % 3 != 0) put(x, Y + wh + 2, z, "stone_bricks");
        }
        for (int cx : new int[]{x1 + 1, x2 - 1}) for (int cz : new int[]{z1 + 1, z2 - 1}) roundTower(cx, cz, wh, cx < 0 ? 1 : -1, cz < 0 ? 1 : -1);
        // the gatehouse
        for (int s : new int[]{-1, 1}) {
            box(s * 4, Y + 1, z2 - 3, s * 8, Y + 14, z2 + 2, "stone_bricks");
            for (int x = 4; x <= 8; x++) for (int z = z2 - 3; z <= z2 + 2; z++) if ((x == 4 || x == 8 || z == z2 - 3 || z == z2 + 2) && (x + z) % 2 == 0) put(s * x, Y + 15, z, "stone_bricks");
            way(s * 6 - (s > 0 ? 2 : 2), Y + wh, z2 - 2, true, 1);
            // the walk goes through both of them
            for (int x = 4; x <= 8; x++) for (int z = z2 - 2; z <= z2 - 1; z++) for (int k = 1; k <= 3; k++) clear(s * x, Y + wh + k, z);
            for (int k = 0; k < 4; k++) box(s * 5, Y + 6 + k, z2 + 3, s * 7, Y + 6 + k, z2 + 3, k == 3 ? "gold_block" : "red_wool");
        }
        for (int x = -3; x <= 3; x++) for (int z = z2 - 3; z <= z2 + 2; z++) {
            for (int k = 1; k <= 6; k++) clear(x, Y + k, z);
            for (int k = 7; k <= wh; k++) put(x, Y + k, z, k == wh ? "smooth_stone" : "stone_bricks");
            for (int k = wh + 1; k <= wh + 3; k++) clear(x, Y + k, z);
            if (z == z2 + 2 || z == z2 - 3) put(x, Y + wh + 1, z, "stone_bricks");
            if (z == z2) put(x, Y + 6, z, "iron_bars");
        }
        for (int s : new int[]{-1, 1}) {
            put(s * 3, Y + 6, z2, "stone_bricks");
            put(s * 3, Y + 6, z2 + 1, "stone_bricks");
        }
        // stairs from the yard up to the walk, along the front wall
        steps(11, Y, z2 - 4, 'e', wh, 2, "stone_brick", "stone_bricks");
        steps(-11, Y, z2 - 4, 'w', wh, 2, "stone_brick", "stone_bricks");
        // the keep: a great hall, two floors of rooms, the roof
        int h = 6;
        building(-11, -29, 11, -13, Y, 4, h, (u, v, len) -> {
            int m = Math.min(u, len - u);
            return m <= 1 ? "polished_andesite" : v >= 2 && v <= 4 && m % 5 == 3 ? "yellow_stained_glass" : "stone_bricks";
        }, "spruce_planks", "polished_andesite", "stone_bricks");
        for (int x = -11; x <= 11; x++) for (int z = -29; z <= -13; z++) if ((x == -11 || x == 11 || z == -29 || z == -13) && (x + z) % 2 == 0) put(x, Y + 4 * h + 2, z, "stone_bricks");
        stairwell(-5, -29, true, 1, Y, 4, h, "stone_brick", "stone_bricks");
        way(-1, Y, -13, true, 3);
        for (int z = -22; z <= -14; z++) for (int x = -1; x <= 1; x++) put(x, Y, z, "red_wool");
        for (int s : new int[]{-1, 1}) {
            box(s * 5, Y + 1, -21, s * 5, Y + 1, -15, "dark_oak_slab[type=top]");
            for (int z = -21; z <= -15; z++) for (int d : new int[]{4, 6}) put(s * d, Y + 1, z, "spruce_stairs[facing=" + (s * d > s * 5 ? "east" : "west") + "]");
            for (int z = -26; z <= -16; z += 5) box(s * 9, Y + 1, z, s * 9, Y + 4, z, "stripped_dark_oak_log");
        }
        for (int s : new int[]{-1, 1}) {
            // the armoury, the library, the lord's rooms
            for (int z = -27; z <= -15; z += 3) {
                put(s * 10, Y + h + 1, z, "barrel[facing=up]");
                box(s * 10, Y + 2 * h + 1, z, s * 10, Y + 2 * h + 3, z + 1, "bookshelf");
            }
            table(s * 6, Y + h, -17, "spruce");
            table(s * 6, Y + 2 * h, -17, "dark_oak");
            put(s * 8, Y + 3 * h + 1, -15, "red_bed[part=head,facing=south]");
            put(s * 8, Y + 3 * h + 1, -16, "red_bed[part=foot,facing=south]");
            put(s * 9, Y + 3 * h + 1, -15, "chest[facing=north]");
        }
        flag(10, Y + 4 * h, -14, 9, "red");
        // the yard: a well, a stable, the smith, targets
        for (int x = -2; x <= 2; x++) for (int z = -7; z <= -3; z++) {
            boolean edge = Math.abs(x) == 2 || z == -7 || z == -3;
            if (Math.abs(x) == 2 && (z == -7 || z == -3)) continue;
            if (edge) put(x, Y + 1, z, "stone_bricks");
            else put(x, Y, z, "water");
        }
        for (int x : new int[]{-2, 2}) box(x, Y + 2, -5, x, Y + 4, -5, "spruce_fence");
        box(-3, Y + 5, -6, 3, Y + 5, -4, "spruce_slab[type=bottom]");
        lean(-24, -22, -18, 0, "hay_block");
        lean(18, -22, 24, 0, "barrel[facing=up]");
        put(20, Y + 1, -12, "anvil");
        put(20, Y + 1, -10, "furnace[facing=west]");
        put(20, Y + 1, -9, "furnace[facing=west]");
        // outside: a road, a market, two fields and a cottage
        for (int z = 23; z <= 39; z++) pave(-2, z, 2, z, "dirt_path", "coarse_dirt", "dirt_path");
        stall(-8, 26, false, "red");
        stall(-8, 33, false, "yellow");
        stall(8, 26, false, "blue");
        for (int x = 14; x <= 30; x++) for (int z = 26; z <= 34; z++) {
            boolean ditch = (x - 14) % 4 == 3;
            put(x, Y, z, ditch ? "water" : "farmland[moisture=7]");
            if (!ditch) put(x, Y + 1, z, z < 30 ? "wheat[age=7]" : "carrots[age=7]");
        }
        cottage(-30, 26);
        trees(-15, 28, -14, 36, 12, 37, 34, 36, 35, 27, -36, 36, -20, 37);
        meadow(10);
    }

    /** A corner tower one can walk through along the wall, with winding stairs up to its lookout under a pointed roof. */
    private void roundTower(int cx, int cz, int wh, int inX, int inZ) {
        int top = wh + 8;
        for (int k = 0; k <= wh; k++) disc(cx, Y + k, cz, 5.4, k == 0 ? "cobblestone" : "stone_bricks");
        for (int k = wh + 1; k <= top; k++) {
            for (int dx = -5; dx <= 5; dx++) for (int dz = -5; dz <= 5; dz++) if (Math.hypot(dx, dz) <= 5.4) clear(cx + dx, Y + k, cz + dz);
            ring(cx, Y + k, cz, 4.4, 5.4, k % 4 == 2 ? "polished_andesite" : "stone_bricks");
        }
        disc(cx, Y + top, cz, 5.4, "smooth_stone");
        spiral(cx, cz, Y + wh, Y + top, 3.4, "stone_brick", "polished_andesite");
        // ways to the walks on both walls
        for (int k = 1; k <= 3; k++) for (int u = 3; u <= 6; u++) for (int v = -1; v <= 1; v++) {
            clear(cx + inX * u, Y + wh + k, cz + v);
            clear(cx + v, Y + wh + k, cz + inZ * u);
        }
        ring(cx, Y + top + 1, cz, 4.4, 5.4, "stone_bricks");
        for (int i = 0; i < 8; i++) {
            double a = Math.PI / 4 * i + 0.3;
            box(cx + (int) Math.round(Math.cos(a) * 5), Y + top + 2, cz + (int) Math.round(Math.sin(a) * 5), cx + (int) Math.round(Math.cos(a) * 5), Y + top + 4, cz + (int) Math.round(Math.sin(a) * 5), "stone_bricks");
        }
        cone(cx, Y + top + 5, cz, 6.2, 12, "red_terracotta", "red_concrete");
    }

    /** An open shed: a roof on posts, a row of something along its back. */
    private void lean(int x1, int z1, int x2, int z2, String store) {
        boolean west = x1 < 0;
        int back = west ? x1 : x2, front = west ? x2 : x1;
        for (int z = z1; z <= z2; z += 4) {
            box(front, Y + 1, z, front, Y + 3, z, "spruce_log");
            put(back, Y + 1, z + 1, store);
            put(back, Y + 1, z + 2, store);
            put(back, Y + 2, z + 1, store);
        }
        for (int x = x1; x <= x2; x++) for (int z = z1 - 1; z <= z2 + 1; z++) {
            int rise = Math.abs(x - front) / 2;
            put(x, Y + 4 + rise, z, "spruce_slab[type=" + (Math.abs(x - front) % 2 == 0 ? "bottom" : "top") + "]");
        }
    }

    private void cottage(int x1, int z1) {
        building(x1, z1, x1 + 11, z1 + 8, Y, 1, 5, (u, v, len) -> u == 0 || u == len || u % 4 == 0 ? "oak_log" : v == 1 ? "cobblestone" : v <= 3 && u % 4 == 2 ? "glass" : "white_terracotta", "oak_planks", "oak_planks", null);
        way(x1 + 5, Y, z1, true, 2);
        roof(x1, z1, x1 + 11, z1 + 8, Y + 6, "spruce", true, "oak_planks");
        table(x1 + 3, Y, z1 + 4, "oak");
        put(x1 + 9, Y + 1, z1 + 7, "red_bed[part=head,facing=south]");
        put(x1 + 9, Y + 1, z1 + 6, "red_bed[part=foot,facing=south]");
    }

    // ---------------------------------------------------------------- 9. the funfair

    void park() {
        lawn();
        for (int a = -38; a <= 38; a++) for (int b = -3; b <= 3; b++) {
            pave(a, b, a, b, Math.abs(b) == 3 ? "stone_bricks" : "smooth_stone");
            pave(b, a, b, a, Math.abs(b) == 3 ? "stone_bricks" : "smooth_stone");
        }
        for (int x = -11; x <= 11; x++) for (int z = -11; z <= 11; z++) {
            double d = Math.hypot(x, z);
            if (d <= 11.4) put(x, Y, z, d > 10.4 ? "stone_bricks" : slice(x, z, 12) % 2 == 0 ? "polished_andesite" : "smooth_stone");
        }
        ring(0, Y + 1, 0, 3.4, 4.5, "smooth_quartz_slab[type=bottom]");
        disc(0, Y, 0, 3.4, "water");
        box(0, Y, 0, 0, Y + 3, 0, "quartz_pillar");
        ring(0, Y + 3, 0, 0.5, 1.6, "smooth_quartz_slab[type=top]");
        put(0, Y + 4, 0, "sea_lantern");
        ferrisWheel(-22, -24);
        bigTop(22, -22);
        carousel(-22, 19);
        bumperCars(13, 12, 31, 28);
        slide(-6, -36);
        gate(0, 35);
        booth(-9, 31, "red");
        booth(9, 31, "blue");
        stall(-14, 6, true, "red");
        stall(14, 6, true, "yellow");
        stall(-14, -6, true, "blue");
        stall(14, -6, true, "lime");
        for (int s : new int[]{-1, 1}) {
            bench(s * 8, Y, 0, s > 0 ? "east" : "west", false);
            for (int z : new int[]{18, 27}) lamp(s * 5, Y, z);
            for (int x : new int[]{20, 32}) for (int z : new int[]{-5, 5}) lamp(s * x, Y, z);
        }
        String[] colours = {"red", "yellow", "light_blue", "lime", "pink", "orange"};
        int[][] balloons = {{-6, 24}, {6, 24}, {-10, 10}, {10, 10}, {-10, -10}, {10, -10}};
        for (int i = 0; i < balloons.length; i++) balloon(balloons[i][0], balloons[i][1], colours[i]);
        trees(-35, 32, -28, 34, -14, 34, 16, 34, 28, 35, 35, 14, 36, 24, -36, 10, -36, 24, -36, -8, 37, -8, -12, 26);
        meadow(10);
    }

    /** The big slide: a tower with stairs inside, a lookout on top and a slide running down in front of it. */
    private void slide(int x1, int z1) {
        int h = 5, x2 = x1 + 12, z2 = z1 + 9;
        building(x1, z1, x2, z2, Y, 4, h, (u, v, len) -> u == 0 || u == len ? "white_concrete" : Math.min(u, len - u) % 4 == 2 && v >= 2 && v <= 3 ? "yellow_stained_glass" : "red_concrete", "birch_planks", "yellow_concrete", "yellow_concrete");
        stairwell(x1, z1, true, 1, Y, 4, h, "birch", "white_concrete");
        way(x1 + 5, Y, z2, true, 3);
        int top = Y + 4 * h;
        for (int[] c : new int[][]{{x1, z2}, {x2, z2}, {x1, z1 + 5}, {x2, z1 + 5}}) box(c[0], top + 1, c[1], c[0], top + 6, c[1], "white_concrete");
        for (int k = 0; k <= 3; k++) box(x1 - 1 + k, top + 7 + k, z1 + 4 + Math.min(k, 2), x2 + 1 - k, top + 7 + k, z2 + 1 - Math.min(k, 2), k % 2 == 0 ? "red_wool" : "yellow_wool");
        // down to the square: half a block at a time, on posts
        for (int i = 0; i < 16; i++) {
            int z = z2 + 1 + i;
            double y = top - (i + 1) * (20.0 / 16);
            int by = (int) Math.ceil(y);
            for (int x = x1 + 5; x <= x1 + 7; x++) {
                put(x, by, z, "light_blue_concrete");
                for (int k = 1; k <= 3; k++) clear(x, by + k, z);
            }
            for (int x : new int[]{x1 + 4, x1 + 8}) {
                put(x, by, z, "yellow_concrete");
                put(x, by + 1, z, "yellow_concrete");
            }
            if (i % 5 == 3) for (int x : new int[]{x1 + 4, x1 + 8}) box(x, Y + 1, z, x, by - 1, z, "white_concrete");
        }
        for (int x = x1 + 5; x <= x1 + 7; x++) clear(x, top + 1, z2);
        // the way in under it stays open
        for (int x = x1 + 5; x <= x1 + 7; x++) for (int k = 1; k <= 3; k++) clear(x, Y + k, z2 + 1);
    }

    void balloon(int x, int z, String colour) {
        int y = gy(x, z);
        for (int k = 1; k <= 3; k++) put(x, y + k, z, "oak_fence");
        for (int[] d : new int[][]{{0, 0}, {1, 0}, {-1, 0}, {0, 1}, {0, -1}}) put(x + d[0], y + 5, z + d[1], colour + "_wool");
        put(x, y + 4, z, colour + "_wool");
        put(x, y + 6, z, colour + "_wool");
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
        for (int[] l : new int[][]{{-6, 0}, {6, 0}, {0, -6}, {0, 6}, {0, 0}}) {
            put(cx + l[0], Y + 9, cz + l[1], "lantern[hanging=true]");
            for (int y = Y + 10; y < Y + 22 && !has(cx + l[0], y, cz + l[1]); y++) put(cx + l[0], y, cz + l[1], "iron_chain");
        }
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

    // ---------------------------------------------------------------- 10. the building site

    void site() {
        lawn();
        pave(-34, -34, 34, 30, "coarse_dirt", "packed_mud", "gravel", "coarse_dirt");
        // the house going up: bare floors on pillars, stairs, bricks on the two lowest floors, open above
        int h = 5, x1 = -20, x2 = 8, z1 = -31, z2 = -12;
        building(x1, z1, x2, z2, Y, 5, h, (u, v, len) -> Math.min(u, len - u) % 7 == 0 ? "light_gray_concrete" : v == 1 ? "orange_concrete" : "air", "smooth_stone", "light_gray_concrete", null);
        clearAirAll();
        for (int f = 0; f < 5; f++) {
            int y = Y + f * h;
            for (int x = x1 + 7; x < x2; x += 7) for (int z : new int[]{-24, -18}) box(x, y + 1, z, x, y + h - 1, z, "light_gray_concrete");
            // the rail: a plank on posts instead of a wall
            for (int x = x1; x <= x2; x++) for (int z : new int[]{z1, z2}) rail(x, y, z, f);
            for (int z = z1 + 1; z < z2; z++) for (int x : new int[]{x1, x2}) rail(x, y, z, f);
        }
        for (int f = 0; f < 2; f++) for (int k = 1; k < h; k++) {
            for (int x = x1 + 1; x < x2; x++) if ((x - x1) % 7 != 0 && !(k >= 2 && k <= 3 && (x - x1) % 7 >= 3 && (x - x1) % 7 <= 4)) for (int z : f == 0 ? new int[]{z1, z2} : new int[]{z1}) put(x, Y + f * h + k, z, "bricks");
            for (int z = z1 + 1; z < z2; z++) if (z % 5 != 0 || k == 1 || k == 4) put(x1, Y + f * h + k, z, "bricks");
        }
        stairwell(-11, z1, true, 1, Y, 5, h, "stone_brick", "light_gray_concrete");
        way(-8, Y, z2, true, 4);
        way(x2, Y, -20, false, 4);
        // the top is only half done: beams without a floor, rods sticking out
        for (int x = 2; x <= 7; x++) for (int z = -30; z <= -13; z++) if (z != -24 && z != -18) clear(x, Y + 25, z);
        for (int x = x1; x <= x2; x += 7) for (int z : new int[]{z1, z2}) for (int k = 1; k <= 3; k++) put(x, Y + 25 + k, z, "iron_bars");
        for (int x = x1; x <= 1; x++) if ((x - x1) % 7 != 0) put(x, Y + 26, z2, "orange_concrete");
        crates(-15, Y + 5, -17);
        crates(-14, Y + 15, -16);
        crates(-3, Y + 10, -17);
        for (int k = 1; k <= 2; k++) box(-17, Y + 20 + k, -20, -15, Y + 20 + k, -18, "bricks");
        // the scaffolding in front, the crane next to it
        for (int x = -19; x <= -11; x += 2) for (int y = Y + 1; y <= Y + 14; y++) put(x, y, z2 + 2, "oak_fence");
        for (int y : new int[]{Y + 5, Y + 10}) box(-20, y, z2 + 1, -10, y, z2 + 2, "spruce_planks");
        for (int f = 1; f <= 2; f++) for (int x = -18; x <= -17; x++) for (int k = 1; k <= 3; k++) clear(x, Y + f * h + k, z2);
        crane(18, Y, -22, 32, 26, "yellow_concrete");
        box(15, Y, -25, 21, Y, -19, "smooth_stone");
        for (int z = -22; z <= -20; z++) for (int k = 0; k <= 0; k++) put(18, Y, z, "smooth_stone");
        // the pit for the next one, a ramp down into it
        for (int x = 12; x <= 33; x++) for (int z = 0; z <= 20; z++) {
            boolean edge = x == 12 || x == 33 || z == 0 || z == 20;
            if (edge) {
                for (int k = 0; k <= 4; k++) put(x, Y - k, z, "stone_bricks");
                continue;
            }
            for (int k = 0; k <= 3; k++) clear(x, Y - k, z);
            put(x, Y - 4, z, "gravel");
        }
        for (int i = 0; i < 4; i++) for (int z = 14; z <= 18; z++) {
            for (int k = 3; k > i; k--) put(13 + i * 2, Y - k, z, "coarse_dirt");
            for (int k = 3; k > i; k--) put(14 + i * 2, Y - k, z, "coarse_dirt");
            put(13 + i * 2, Y - i, z, "coarse_dirt");
            put(14 + i * 2, Y - i, z, "stone_brick_stairs[facing=west]");
        }
        for (int z = 14; z <= 18; z++) put(12, Y, z, "coarse_dirt");
        for (int x = 24; x <= 30; x += 3) for (int z = 4; z <= 12; z += 4) for (int k = 0; k <= 3; k++) put(x, Y - 3 + k, z, k == 3 ? "iron_bars" : "light_gray_concrete");
        for (int x = 11; x <= 34; x++) for (int z : new int[]{-1, 21}) put(x, Y + 1, z, x % 2 == 0 ? "red_concrete" : "white_concrete");
        for (int z = 0; z <= 20; z++) {
            put(34, Y + 1, z, z % 2 == 0 ? "red_concrete" : "white_concrete");
            if (z < 13) put(11, Y + 1, z, z % 2 == 0 ? "red_concrete" : "white_concrete");
        }
        digger(20, 24);
        // the offices: containers in two storeys with outside stairs
        for (int x : new int[]{-32, -24}) container(x, Y, 6, true, x == -32 ? "blue" : "white");
        for (int x : new int[]{-32, -24}) container(x, Y + 4, 6, true, x == -32 ? "white" : "blue");
        for (int x : new int[]{-32, -24}) for (int f = 0; f < 2; f++) {
            for (int k = 2; k <= 3; k++) put(x + 2, Y + f * 4 + k, 9, "glass");
            way(x + 4, Y + f * 4 + 1, 9, true, 1);
            put(x + 1, Y + f * 4 + 2, 7, "crafting_table");
        }
        box(-32, Y + 5, 10, -18, Y + 5, 11, "light_gray_concrete");
        for (int x = -32; x <= -18; x++) put(x, Y + 6, 11, "iron_bars");
        for (int x : new int[]{-32, -25, -18}) box(x, Y + 1, 11, x, Y + 4, 11, "iron_block");
        steps(-13, Y, 10, 'w', 5, 2, "stone_brick", null);
        // piles: bricks, pipes, sand, timber
        for (int[] p : new int[][]{{-30, 20}, {-25, 20}}) box(p[0], Y + 1, p[1], p[0] + 2, Y + 2, p[1] + 2, "bricks");
        for (int k = 0; k < 3; k++) for (int u = k; u < 6 - k; u++) box(-18 + u, Y + 1 + k, 18, -18 + u, Y + 1 + k, 25, u % 2 == 0 ? "light_gray_concrete" : "gray_concrete");
        for (int dx = -4; dx <= 4; dx++) for (int dz = -4; dz <= 4; dz++) for (int k = 0; k < 4; k++) if (Math.hypot(dx, dz) <= 4.3 - k * 1.2) put(-3 + dx, Y + 1 + k, 20 + dz, "sand");
        for (int k = 0; k < 2; k++) box(-30, Y + 1 + k, 26 + k, -22, Y + 1 + k, 28, "oak_log[axis=x]");
        mixer(-6, -2);
        for (int i = 0; i < 3; i++) {
            int x = 24 + i * 3;
            box(x, Y + 1, -9, x + 1, Y + 3, -8, i == 1 ? "light_blue_concrete" : "blue_concrete");
            put(x, Y + 4, -9, "white_concrete");
            put(x + 1, Y + 4, -9, "white_concrete");
            put(x, Y + 4, -8, "white_concrete");
            put(x + 1, Y + 4, -8, "white_concrete");
        }
        // the fence round it, the gate and the road
        for (int x = -35; x <= 35; x++) for (int z : new int[]{31}) if (Math.abs(x) > 3) for (int k = 1; k <= 2; k++) put(x, Y + k, z, x % 6 == 0 ? "smooth_stone" : "iron_bars");
        for (int z = -20; z <= 30; z++) for (int x : new int[]{-35, 35}) for (int k = 1; k <= 2; k++) put(x, Y + k, z, z % 6 == 0 ? "smooth_stone" : "iron_bars");
        for (int s : new int[]{-1, 1}) box(s * 4, Y + 1, 31, s * 4, Y + 5, 31, "yellow_concrete");
        box(-4, Y + 6, 31, 4, Y + 7, 31, "yellow_concrete");
        for (int x = -4; x <= 4; x += 2) put(x, Y + 6, 31, "black_concrete");
        for (int z = -8; z <= 34; z++) pave(-3 + (z < 26 ? 5 : 0), z, 3 + (z < 26 ? 5 : 0), z, "gravel", "coarse_dirt", "gravel");
        road(36, true, -40, 40);
        for (int[] l : new int[][]{{-30, -6}, {30, -14}, {-12, 28}, {12, 28}}) floodlight2(l[0], l[1]);
        meadow(6);
    }

    private void rail(int x, int y, int z, int f) {
        var b = plan.get(pack(x, y + 1, z));
        if (b != null && b.getMaterial().name().equals("ORANGE_CONCRETE")) put(x, y + 1, z, (x + z) % 2 == 0 ? "orange_concrete" : "white_concrete");
    }

    private void clearAirAll() {
        plan.values().removeIf(b -> b.getMaterial().isAir());
    }

    private void floodlight2(int x, int z) {
        floodlight(x, z);
    }

    private void digger(int cx, int cz) {
        for (int s : new int[]{-2, 2}) box(cx - 3, Y + 1, cz + s, cx + 3, Y + 1, cz + s, "black_concrete");
        box(cx - 2, Y + 2, cz - 2, cx + 3, Y + 2, cz + 2, "yellow_concrete");
        box(cx - 1, Y + 3, cz - 1, cx + 3, Y + 4, cz + 2, "yellow_concrete");
        box(cx - 1, Y + 3, cz + 1, cx, Y + 4, cz + 2, "glass");
        box(cx - 1, Y + 5, cz + 1, cx + 1, Y + 5, cz + 2, "yellow_concrete");
        line(cx - 2, Y + 3, cz - 1, cx - 5, Y + 7, cz - 1, "yellow_concrete");
        line(cx - 6, Y + 7, cz - 1, cx - 8, Y + 3, cz - 1, "yellow_concrete");
        box(cx - 9, Y + 1, cz - 2, cx - 8, Y + 2, cz, "gray_concrete");
    }

    /** A lorry with a mixing drum. */
    private void mixer(int x, int z) {
        box(x, Y + 1, z, x + 9, Y + 1, z + 2, "black_concrete");
        box(x, Y + 2, z, x + 9, Y + 2, z + 2, "red_concrete");
        box(x, Y + 3, z, x + 2, Y + 4, z + 2, "red_concrete");
        for (int d = 0; d <= 2; d++) put(x, Y + 4, z + d, "black_stained_glass");
        for (int u = 4; u <= 9; u++) for (int d = -1; d <= 3; d++) for (int k = 3; k <= 7; k++) {
            double rad = u == 4 || u == 9 ? 1.4 : 2.3;
            if (Math.hypot(d - 1, k - 5) <= rad) put(x + u, Y + k, z + d, (u + 20) % 3 == 0 ? "white_concrete" : "light_gray_concrete");
        }
    }
}
