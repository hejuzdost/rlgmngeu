package eu.theredline.core.dis;

import org.bukkit.block.data.BlockData;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * The later maps of Katastrofy, each with a building language of its own: a castle on its hill, a desert town around
 * an oasis, a Japanese village with a pagoda, a farm with a barn and a windmill, a jungle with a stepped temple.
 */
class DisMapsNew extends DisMaps {
    private static final String[] WALL = {"stone_bricks", "stone_bricks", "cracked_stone_bricks", "andesite", "mossy_stone_bricks", "stone_bricks"};
    private static final String[] MOSSY = {"mossy_stone_bricks", "mossy_cobblestone", "stone_bricks", "mossy_stone_bricks", "cracked_stone_bricks", "cobblestone", "moss_block"};

    DisMapsNew(Random r) {
        super(r);
    }

    // ---------------------------------------------------------------- shared parts

    /** Ground of one height over a rectangle. */
    private void flat(int x1, int z1, int x2, int z2, int h, String top) {
        for (int x = x1; x <= x2; x++) for (int z = z1; z <= z2; z++) {
            if (Math.abs(x) > HALF || Math.abs(z) > HALF) continue;
            for (int k = Y + h + 1; k <= Y + h + 8; k++) clear(x, k, z);
            earth(x, z, h, top, "dirt");
        }
    }

    /** A round tower: wall ring, solid below {@code hollow}, arrow slits, floors at the given heights. */
    private void roundTower(int cx, int cz, int rad, int y0, int y1, int hollow, String[] mix, int... floors) {
        keep(cx - rad - 1, cz - rad - 1, cx + rad + 1, cz + rad + 1);
        double outer = rad + 0.2, inner = rad - 1.1;
        for (int dx = -rad; dx <= rad; dx++) for (int dz = -rad; dz <= rad; dz++) {
            double d = Math.hypot(dx, dz);
            if (d > outer) continue;
            for (int y = y0; y <= y1; y++) {
                if (d >= inner) put(cx + dx, y, cz + dz, patch(cx + dx, cz + dz + y, mix));
                else if (y < hollow) put(cx + dx, y, cz + dz, "stone");
                else clear(cx + dx, y, cz + dz);
            }
            if (d < inner) for (int f : floors) put(cx + dx, f, cz + dz, "spruce_planks");
        }
        for (int y = hollow + 3; y < y1 - 1; y += 4) {
            int[][] slit = {{rad, 0}, {-rad, 0}, {0, rad}, {0, -rad}};
            int[] o = slit[Math.floorMod(y / 4, 4)];
            clear(cx + o[0], y, cz + o[1]);
            clear(cx + o[0], y + 1, cz + o[1]);
        }
    }

    /** A steep pointed roof: each ring two high, a solid course under a course of stairs, with a little flag on top. */
    private void cone(int cx, int cz, int rad, int y, String mat, String flag) {
        String solid = mat.equals("brick") ? "bricks" : mat.equals("spruce") ? "spruce_planks" : mat + "s";
        int h = 0;
        for (int ring = rad; ring >= 1; ring--, h += 2) {
            for (int dx = -ring; dx <= ring; dx++) for (int dz = -ring; dz <= ring; dz++) {
                double d = Math.hypot(dx, dz);
                if (d > ring + 0.2 || d <= ring - 1.0) continue;
                String face = Math.abs(dx) > Math.abs(dz) ? (dx > 0 ? "west" : "east") : (dz > 0 ? "north" : "south");
                put(cx + dx, y + h, cz + dz, ring == rad ? mat + "_stairs[facing=" + face + "]" : solid);
                put(cx + dx, y + h + 1, cz + dz, mat + "_stairs[facing=" + face + "]");
            }
        }
        put(cx, y + h, cz, mat + "_slab[type=bottom]");
        put(cx, y + h + 1, cz, "dark_oak_fence");
        if (flag != null) {
            put(cx, y + h + 2, cz, "dark_oak_fence");
            put(cx, y + h + 3, cz, "dark_oak_fence");
            put(cx + 1, y + h + 3, cz, flag + "_wool");
            put(cx + 2, y + h + 3, cz, flag + "_wool");
            put(cx + 1, y + h + 2, cz, flag + "_wool");
        }
    }

    /**
     * A low roof from slabs, half a block up per ring, stopping at {@code rings} (0: all the way, closing the top).
     * The corners of the eaves turn up with a stair, as they do on the roofs of the East.
     */
    private void lowRoof(int x1, int z1, int x2, int z2, int y, String mat, int rings) {
        int max = Math.min(x2 - x1, z2 - z1) / 2;
        int n = rings == 0 ? max + 1 : Math.min(rings, max + 1);
        for (int i = 0; i < n; i++) {
            int a1 = x1 + i, a2 = x2 - i, b1 = z1 + i, b2 = z2 - i, level = y + i / 2;
            String slab = mat + "_slab[type=" + (i % 2 == 0 ? "bottom" : "top") + "]";
            for (int x = a1; x <= a2; x++) for (int z = b1; z <= b2; z++) {
                if (x == a1 || x == a2 || z == b1 || z == b2) put(x, level, z, slab);
            }
        }
        if (rings == 0) {
            int top = y + max / 2 + 1;
            for (int x = x1 + max; x <= x2 - max; x++) for (int z = z1 + max; z <= z2 - max; z++) put(x, top, z, mat + "_stairs[facing=north]");
        }
        String st = mat + "_stairs";
        put(x1, y + 1, z1, st + "[facing=south,shape=outer_left]");
        put(x2, y + 1, z1, st + "[facing=south,shape=outer_right]");
        put(x1, y + 1, z2, st + "[facing=north,shape=outer_right]");
        put(x2, y + 1, z2, st + "[facing=north,shape=outer_left]");
    }

    /** A bridge of two planks across, sagging in the middle, with rope rails. */
    private void rope(int x1, int y1, int z1, int x2, int y2, int z2) {
        int n = Math.max(Math.abs(x2 - x1), Math.abs(z2 - z1));
        boolean alongX = Math.abs(x2 - x1) >= Math.abs(z2 - z1);
        for (int i = 0; i <= n; i++) {
            double t = i / (double) n;
            int x = x1 + (int) Math.round((x2 - x1) * t), z = z1 + (int) Math.round((z2 - z1) * t);
            int y = (int) Math.round(y1 + (y2 - y1) * t - Math.sin(t * Math.PI) * Math.min(3, n / 7.0));
            for (int w = 0; w <= 1; w++) put(x + (alongX ? 0 : w), y, z + (alongX ? w : 0), "spruce_slab[type=top]");
            put(x + (alongX ? 0 : -1), y + 1, z + (alongX ? -1 : 0), "spruce_fence");
            put(x + (alongX ? 0 : 2), y + 1, z + (alongX ? 2 : 0), "spruce_fence");
        }
    }

    /** Hanging vines down the open south, north, east and west sides of some of the leaves and stones around here. */
    private void vines(int x1, int z1, int x2, int z2, int chance) {
        List<int[]> at = new ArrayList<>();
        for (long k : new ArrayList<>(plan.keySet())) {
            int x = x(k), y = y(k), z = z(k);
            if (x < x1 || x > x2 || z < z1 || z > z2 || y <= Y + 3 || r.nextInt(100) >= chance) continue;
            BlockData b = plan.get(k);
            String n = b.getMaterial().name();
            if (n.contains("LEAVES") || n.contains("MOSSY") || n.equals("JUNGLE_LOG")) at.add(new int[]{x, y, z});
        }
        String[] face = {"north", "south", "west", "east"};
        int[][] move = {{0, 1}, {0, -1}, {1, 0}, {-1, 0}};
        for (int[] c : at) {
            int i = r.nextInt(4), x = c[0] + move[i][0], z = c[2] + move[i][1];
            if (Math.abs(x) > HALF || Math.abs(z) > HALF) continue;
            int len = 2 + r.nextInt(6);
            for (int y = c[1]; y > c[1] - len && !has(x, y, z); y--) put(x, y, z, "vine[" + face[i] + "=true]");
        }
    }

    // ---------------------------------------------------------------- 6. the castle

    void castle() {
        for (int x = -HALF; x <= HALF; x++) for (int z = -HALF; z <= HALF; z++) {
            double d = Math.max(Math.abs(x), Math.abs(z)) * 0.7 + Math.hypot(x, z) * 0.3;
            if (d < 18) earth(x, z, 8, patch(x, z, "grass_block", "grass_block", "coarse_dirt"), "dirt");
            else if (d < 21.5) {
                int h = (int) Math.round(8 * (21.5 - d) / 3.5);
                earth(x, z, h, h > 4 ? "grass_block" : patch(x, z, "grass_block", "coarse_dirt", "stone"), h > 4 ? "dirt" : "stone");
            } else if (d < 26) {
                earth(x, z, -1, patch(x, z, "gravel", "sand", "clay"), "dirt");
                put(x, Y, z, "water");
            } else earth(x, z, (int) (noise(x, z, 12) * 2.6), noise(x, z, 8) > 0.74 ? "coarse_dirt" : "grass_block", "dirt");
        }
        int w = 13, base = Y + 9, walk = Y + 15;
        // the yard
        for (int x = -11; x <= 11; x++) for (int z = -11; z <= 12; z++) put(x, Y + 8, z, patch(x, z, "cobblestone", "gravel", "andesite", "coarse_dirt", "cobblestone", "grass_block"));
        // the curtain wall: three thick, a walk on top with battlements on the outside and a low wall on the yard side
        for (int a = -w; a <= w; a++) for (int t = 0; t <= 2; t++) {
            int[][] cells = {{a, -w + t}, {a, w - t}, {-w + t, a}, {w - t, a}};
            for (int[] c : cells) {
                for (int y = Y + 4; y <= walk; y++) put(c[0], y, c[1], t == 0 ? patch(c[0], c[1] + y, WALL) : y >= walk ? patch(c[0], c[1], "stone_bricks", "polished_andesite") : "stone");
                if (t == 0) {
                    put(c[0], walk + 1, c[1], patch(c[0], c[1], WALL));
                    if (Math.floorMod(a, 2) == 0) put(c[0], walk + 2, c[1], patch(c[0], c[1], WALL));
                    else clear(c[0], walk + 2, c[1]);
                }
                if (t == 2) put(c[0], walk + 1, c[1], "stone_brick_slab[type=bottom]");
            }
        }
        keep(-w - 1, -w - 1, w + 1, w + 1);
        // the gate on the south side, arched, with the portcullis pulled up
        for (int x = -2; x <= 2; x++) for (int z = w - 2; z <= w; z++) for (int y = base - 1; y <= base + 3; y++) {
            if (y == base - 1) put(x, y, z, "stone_bricks");
            else if (Math.abs(x) < 2 || y < base + 3) clear(x, y, z);
        }
        for (int z = w - 2; z <= w; z++) {
            put(-2, base + 3, z, "stone_brick_stairs[facing=east,half=top]");
            put(2, base + 3, z, "stone_brick_stairs[facing=west,half=top]");
        }
        for (int x = -1; x <= 1; x++) put(x, base + 3, w - 1, "iron_bars[east=true,west=true]");
        put(-1, base + 5, w + 1, "red_wall_banner[facing=south]");
        put(1, base + 5, w + 1, "red_wall_banner[facing=south]");
        // two gate towers, four corner towers
        for (int s : new int[]{-1, 1}) {
            roundTower(s * 5, w + 2, 3, Y + 4, Y + 21, Y + 16, WALL, Y + 16);
            cone(s * 5, w + 2, 4, Y + 22, "brick", null);
            for (int y = Y + 17; y <= Y + 18; y++) clear(s * 5, y, w);
            for (int y = Y + 17; y <= Y + 21; y++) put(s * 5 + 1, y, w + 2, "ladder[facing=west]");
        }
        for (int sx : new int[]{-1, 1}) for (int sz : new int[]{-1, 1}) {
            int cx = sx * w, cz = sz * w;
            roundTower(cx, cz, 4, Y + 3, Y + 24, Y + 16, WALL, Y + 15, Y + 20);
            cone(cx, cz, 5, Y + 25, "brick", sx == sz ? "red" : "yellow");
            // a way in from the wall walk on both sides
            for (int k = 2; k <= 4; k++) for (int y = walk + 1; y <= walk + 2; y++) {
                clear(cx - sx * k, y, cz - sz);
                clear(cx - sx, y, cz - sz * k);
            }
            for (int y = Y + 16; y <= Y + 24; y++) put(cx + 2, y, cz, "ladder[facing=west]");
        }
        // the stairs up to the wall from the yard
        for (int k = 0; k <= 6; k++) {
            put(-10, Y + 9 + k, 10 - k, "stone_brick_stairs[facing=north]");
            for (int y = Y + 9; y < Y + 9 + k; y++) put(-10, y, 10 - k, "stone_bricks");
        }
        put(-10, walk, 3, "stone_bricks");
        clear(-11, walk + 1, 3);
        // the great keep
        int kx1 = -7, kx2 = 7, kz1 = -10, kz2 = 2, ktop = Y + 24;
        for (int y = Y + 9; y <= ktop + 1; y++) {
            for (int x = kx1; x <= kx2; x++) for (int z : new int[]{kz1, kz2}) put(x, y, z, patch(x, z + y, WALL));
            for (int z = kz1; z <= kz2; z++) for (int x : new int[]{kx1, kx2}) put(x, y, z, patch(z, x + y, WALL));
        }
        for (int y = Y + 8; y <= ktop; y += 4) box(kx1 + 1, y, kz1 + 1, kx2 - 1, y, kz2 - 1, y == Y + 8 ? "polished_andesite" : "spruce_planks");
        for (int a = kx1; a <= kx2; a++) if (Math.floorMod(a, 2) == 0) { put(a, ktop + 2, kz1, "stone_bricks"); put(a, ktop + 2, kz2, "stone_bricks"); }
        for (int a = kz1; a <= kz2; a++) if (Math.floorMod(a, 2) == 0) { put(kx1, ktop + 2, a, "stone_bricks"); put(kx2, ktop + 2, a, "stone_bricks"); }
        for (int y = Y + 11; y < ktop; y += 4) {
            for (int a = kx1 + 2; a <= kx2 - 2; a += 4) {
                put(a, y, kz1, "glass_pane[east=true,west=true]");
                put(a, y + 1, kz1, "glass_pane[east=true,west=true]");
                if (a != 1 || y > Y + 12) {
                    put(a, y, kz2, "glass_pane[east=true,west=true]");
                    put(a, y + 1, kz2, "glass_pane[east=true,west=true]");
                }
            }
            for (int a = kz1 + 2; a <= kz2 - 2; a += 4) for (int x : new int[]{kx1, kx2}) {
                put(x, y, a, "glass_pane[north=true,south=true]");
                put(x, y + 1, a, "glass_pane[north=true,south=true]");
            }
        }
        for (int x = -1; x <= 0; x++) {
            put(x, Y + 9, kz2, "dark_oak_door[half=lower,facing=north,hinge=" + (x < 0 ? "left" : "right") + "]");
            put(x, Y + 10, kz2, "dark_oak_door[half=upper,facing=north,hinge=" + (x < 0 ? "left" : "right") + "]");
        }
        for (int x = -2; x <= 1; x++) put(x, Y + 11, kz2 + 1, "stone_brick_stairs[facing=north]");
        put(-3, Y + 13, kz2 + 1, "red_wall_banner[facing=south]");
        put(2, Y + 13, kz2 + 1, "red_wall_banner[facing=south]");
        for (int y = Y + 9; y <= ktop + 1; y++) put(kx2 - 1, y, kz1 + 1, "ladder[facing=west]");
        hip(kx1 + 1, kz1 + 1, kx2 - 1, kz2 - 1, ktop + 1, "deepslate_tile");
        for (int y = ktop + 1; y <= ktop + 3; y++) clear(kx2 - 1, y, kz1 + 1);
        put(kx2 - 1, ktop + 1, kz1 + 1, "ladder[facing=west]");
        // the hall inside: a long table, the throne, a chandelier
        for (int z = kz1 + 3; z <= kz2 - 2; z++) {
            put(-1, Y + 9, z, "dark_oak_fence");
            put(0, Y + 9, z, "dark_oak_fence");
            put(-1, Y + 10, z, "dark_oak_pressure_plate");
            put(0, Y + 10, z, "dark_oak_pressure_plate");
            put(-2, Y + 9, z, "spruce_stairs[facing=west]");
            put(1, Y + 9, z, "spruce_stairs[facing=east]");
        }
        put(0, Y + 9, kz1 + 1, "gold_block");
        put(0, Y + 10, kz1 + 1, "quartz_stairs[facing=north]");
        for (int y = Y + 10; y <= Y + 11; y++) put(0, y, -4, y == Y + 11 ? "iron_chain" : "lantern[hanging=true]");
        // one tall lookout on the keep's corner, nothing else competes with it
        roundTower(kx1, kz1, 3, Y + 18, ktop + 8, ktop + 9, WALL);
        cone(kx1, kz1, 4, ktop + 9, "brick", "red");
        // the yard: a well, a stable along the wall, a smithy, hay and barrels
        for (int x = -6; x <= -3; x++) for (int z = 6; z <= 9; z++) put(x, Y + 9, z, x == -6 || x == -3 || z == 6 || z == 9 ? "cobblestone_wall" : "water");
        for (int[] c : new int[][]{{-6, 6}, {-3, 6}, {-6, 9}, {-3, 9}}) put(c[0], Y + 10, c[1], "oak_fence");
        hip(-7, 5, -2, 10, Y + 11, "spruce");
        for (int z = 4; z <= 10; z += 3) for (int y = Y + 9; y <= Y + 11; y++) put(5, y, z, "spruce_log");
        for (int z = 3; z <= 11; z++) for (int x = 4; x <= 10; x++) put(x, Y + 12, z, "spruce_stairs[facing=east]");
        for (int z = 5; z <= 9; z += 2) put(9, Y + 9, z, "hay_block");
        fenceZ(5, Y + 9, 5, 9, "spruce_fence");
        stall(-8, -6, false, "red");
        stall(9, -7, false, "blue");
        crates(-9, Y + 8, 0);
        crates(9, Y + 8, 0);
        // the wooden ramp down over the moat
        for (int z = 14; z <= 31; z++) {
            int level = z <= 18 ? Y + 8 : Y + 8 - (z - 18) * 8 / 13;
            int next = z + 1 <= 18 ? Y + 8 : Y + 8 - (z + 1 - 18) * 8 / 13;
            for (int x = -2; x <= 2; x++) put(x, level, z, next < level ? "spruce_stairs[facing=north]" : Math.abs(x) == 2 ? "spruce_log[axis=z]" : "spruce_planks");
            if (z >= 18) for (int x : new int[]{-3, 3}) put(x, level + 1, z, "spruce_fence[north=true,south=true]");
        }
        for (int z : new int[]{22, 25}) for (int x : new int[]{-3, 3}) for (int y = Y - 1; y <= Y + 8 - (z - 18) * 8 / 13; y++) put(x, y, z, "spruce_log");
        // the village outside the walls
        int[][] homes = {{30, 30, 'n'}, {-30, 30, 'n'}, {-30, -30, 's'}, {30, -30, 's'}};
        Style[] styles = {PLASTER, OAK, DARK, CREAM};
        for (int i = 0; i < homes.length; i++) {
            int base2 = levelled(homes[i][0], homes[i][1], 6);
            house(homes[i][0], homes[i][1], 4 + i % 2, 4, 1 + i % 2, base2, styles[i], (char) homes[i][2]);
        }
        // fields both sides
        for (int sign : new int[]{-1, 1}) {
            int xa = sign < 0 ? -38 : 29, xb = sign < 0 ? -29 : 38;
            flat(xa, -9, xb, 9, 0, "grass_block");
            for (int x = xa; x <= xb; x++) for (int z = -8; z <= 8; z++) {
                if (z % 4 == 0) { put(x, Y, z, "water"); continue; }
                put(x, Y, z, "farmland[moisture=7]");
                put(x, Y + 1, z, noise(x, 0, 6) > 0.5 ? "wheat[age=7]" : "carrots[age=7]");
            }
            for (int z = -9; z <= 9; z += 18) fenceX(xa, xb, Y + 1, z, "oak_fence");
        }
        path(0, 31, 24, 30);
        path(0, 31, -24, 30);
        for (int t = 0; t < 90; t++) {
            int x = r.nextInt(79) - 39, z = r.nextInt(79) - 39;
            if (Math.max(Math.abs(x), Math.abs(z)) * 0.7 + Math.hypot(x, z) * 0.3 < 28 || !plantable(x, z, 2)) continue;
            switch (r.nextInt(5)) {
                case 0 -> birch(x, gy(x, z), z);
                case 1 -> bush(x, gy(x, z), z);
                default -> oak(x, gy(x, z), z);
            }
        }
        meadow(22);
    }

    // ---------------------------------------------------------------- 7. the oasis

    void oasis() {
        for (int x = -HALF; x <= HALF; x++) for (int z = -HALF; z <= HALF; z++) {
            int m = Math.max(Math.abs(x), Math.abs(z));
            int h = 1;
            if (m > 27) h += (int) Math.round(Math.min(5, (m - 27) * 0.35) * (0.4 + noise(x, z, 11)));
            earth(x, z, h, patch(x, z, "sand", "sand", "sand", "sandstone", "sand"), "sandstone");
        }
        // the pool under the palms
        int px = -14, pz = 18;
        for (int x = px - 14; x <= px + 14; x++) for (int z = pz - 14; z <= pz + 14; z++) {
            double d = Math.hypot((x - px) / 10.0, (z - pz) / 8.0) + (noise(x, z, 5) - 0.5) * 0.3;
            if (d < 1) {
                int depth = d < 0.55 ? 3 : d < 0.8 ? 2 : 1;
                earth(x, z, 1 - depth - 1, "sand", "sandstone");
                for (int y = Y + 1 - depth; y <= Y + 1; y++) put(x, y, z, "water");
                if (d < 0.8 && r.nextInt(18) == 0) put(x, Y + 2, z, "lily_pad");
            } else if (d < 1.3) {
                earth(x, z, 1, d < 1.08 ? "sand" : "grass_block", "sandstone");
                if (d >= 1.08 && r.nextInt(3) == 0) put(x, Y + 2, z, pick("short_grass", "short_grass", "fern"));
                if (d < 1.08 && r.nextInt(5) == 0) for (int k = 2; k <= 3 + r.nextInt(2); k++) put(x, Y + k, z, "sugar_cane");
            }
        }
        // the market square: a laid pattern, a fountain well in the middle
        int mx = 8, mz = 2;
        for (int x = mx - 10; x <= mx + 10; x++) for (int z = mz - 10; z <= mz + 10; z++) {
            double d = Math.hypot(x - mx, z - mz);
            if (d > 10.4) continue;
            put(x, Y + 1, z, d > 9.4 ? "cut_sandstone" : (Math.floorMod(x + z, 4) == 0 || Math.floorMod(x - z, 4) == 0) ? "orange_terracotta" : "smooth_sandstone");
        }
        for (int x = mx - 3; x <= mx + 3; x++) for (int z = mz - 3; z <= mz + 3; z++) {
            double d = Math.hypot(x - mx, z - mz);
            if (d > 3.4) continue;
            put(x, Y + 2, z, d > 2.4 ? "cut_sandstone_slab[type=bottom]" : "water");
        }
        box(mx, Y + 2, mz, mx, Y + 4, mz, "chiseled_sandstone");
        put(mx, Y + 5, mz, "lantern[hanging=false]");
        for (int[] s : new int[][]{{mx - 8, mz - 7, 1}, {mx + 7, mz - 8, 0}, {mx + 8, mz + 6, 1}, {mx - 7, mz + 7, 0}}) stall(s[0], s[1], s[2] == 1, pick("orange", "cyan", "red", "yellow", "magenta"));
        // the houses: blocks in different heights stacked on each other, every roof a terrace to run across
        adobe(-37, -36, -21, -22, 2, Y + 1, 's', "cyan");
        adobe(-30, -36, -21, -28, 1, Y + 11, 'w', "cyan");
        adobe(-37, -16, -25, -4, 1, Y + 1, 'e', "orange");
        adobe(-37, -16, -30, -9, 1, Y + 6, 'e', "orange");
        adobe(-37, 0, -29, 8, 3, Y + 1, 'e', "red");
        adobe(19, -37, 35, -25, 2, Y + 1, 's', "yellow");
        adobe(27, -37, 35, -31, 1, Y + 11, 'w', "yellow");
        adobe(23, -21, 37, -8, 3, Y + 1, 'w', "cyan");
        dome(30, Y + 17, -15, 4, "cyan_concrete");
        adobe(23, -4, 33, 6, 1, Y + 1, 'w', "red");
        adobe(25, 10, 37, 21, 2, Y + 1, 'w', "orange");
        adobe(31, 10, 37, 15, 1, Y + 11, 'w', "orange");
        adobe(17, 25, 30, 37, 1, Y + 1, 'n', "cyan");
        adobe(4, 18, 13, 34, 2, Y + 1, 'e', "red");
        adobe(4, 26, 13, 34, 1, Y + 11, 'n', "red");
        adobe(-7, -13, 3, -6, 2, Y + 1, 's', "yellow");
        adobe(-9, 2, -3, 8, 1, Y + 1, 'e', "orange");
        // the bridges between the roofs
        rope(-25, Y + 7, -20, -25, Y + 12, -22);
        rope(23, Y + 12, -25, 23, Y + 17, -21);
        rope(33, Y + 7, 6, 33, Y + 12, 10);
        // the awnings over the lanes
        for (int[] c : new int[][]{{14, -13, 22, -8, 0}, {14, 11, 24, 15, 1}, {-20, -3, -10, 1, 2}}) {
            String[] cloth = {"orange", "cyan", "red"};
            for (int x = c[0]; x <= c[2]; x++) for (int z = c[1]; z <= c[3]; z++) put(x, Y + 6, z, Math.floorMod(x, 2) == 0 ? cloth[c[4]] + "_carpet" : "white_carpet");
            for (int x = c[0]; x <= c[2]; x++) for (int z = c[1]; z <= c[3]; z++) put(x, Y + 5, z, "air");
            for (int[] o : new int[][]{{c[0], c[1]}, {c[2], c[1]}, {c[0], c[3]}, {c[2], c[3]}}) for (int y = Y + 2; y <= Y + 5; y++) put(o[0], y, o[1], "spruce_fence");
            for (int x = c[0]; x <= c[2]; x++) for (int z = c[1]; z <= c[3]; z++) put(x, Y + 5, z, x == c[0] || x == c[2] || z == c[1] || z == c[3] ? "spruce_fence" : "air");
            for (int x = c[0]; x <= c[2]; x++) for (int z = c[1]; z <= c[3]; z++) if (plan.containsKey(pack(x, Y + 5, z)) && plan.get(pack(x, Y + 5, z)).getMaterial().isAir()) clear(x, Y + 5, z);
        }
        palace();
        // the minaret
        int tx = -17, tz = -9;
        roundTower(tx, tz, 3, Y + 1, Y + 26, Y + 2, new String[]{"smooth_sandstone", "smooth_sandstone", "cut_sandstone"}, Y + 25);
        for (int dx = -4; dx <= 4; dx++) for (int dz = -4; dz <= 4; dz++) {
            double d = Math.hypot(dx, dz);
            if (d <= 4.3) put(tx + dx, Y + 25, tz + dz, d > 3.3 ? "cut_sandstone" : "spruce_planks");
            if (d <= 4.3 && d > 3.3) put(tx + dx, Y + 26, tz + dz, "sandstone_wall");
        }
        for (int y = Y + 18; y <= Y + 24; y += 3) for (int dx = -3; dx <= 3; dx++) for (int dz = -3; dz <= 3; dz++) {
            double d = Math.hypot(dx, dz);
            if (d <= 3.2 && d >= 1.9) put(tx + dx, y, tz + dz, "orange_terracotta");
        }
        for (int y = Y + 2; y <= Y + 25; y++) put(tx + 1, y, tz, "ladder[facing=west]");
        for (int y = Y + 2; y <= Y + 3; y++) clear(tx, y, tz + 3);
        put(tx, Y + 1, tz + 3, "cut_sandstone");
        for (int y = Y + 26; y <= Y + 28; y++) for (int[] o : new int[][]{{-2, -2}, {2, -2}, {-2, 2}, {2, 2}}) put(tx + o[0], y, tz + o[1], "sandstone_wall");
        dome(tx, Y + 29, tz, 3, "cyan_concrete");
        // a camp of the caravan, palm trees, cacti and dry bushes in the dunes
        desertTent(-5, 33, "orange");
        desertTent(-22, 33, "red");
        desertTent(-34, 26, "white");
        for (int i = 0; i < 9; i++) {
            double a = i * 0.7 + r.nextDouble() * 0.3;
            int x = px + (int) (Math.cos(a) * 12), z = pz + (int) (Math.sin(a) * 10);
            if (Math.abs(x) < HALF - 2 && Math.abs(z) < HALF - 2) palm(x, gy(x, z), z);
        }
        for (int t = 0; t < 7; t++) {
            int x = r.nextInt(75) - 37, z = r.nextInt(75) - 37;
            if (Math.max(Math.abs(x), Math.abs(z)) < 27) continue;
            int y = gy(x, z), rock = 1 + r.nextInt(2);
            for (int dx = -rock; dx <= rock; dx++) for (int dz = -rock; dz <= rock; dz++) for (int dy = 0; dy <= rock; dy++) {
                if (dx * dx + dz * dz + dy * dy * 2 <= rock * rock + 1 && Math.abs(x + dx) <= HALF && Math.abs(z + dz) <= HALF) put(x + dx, y + dy + 1, z + dz, patch(x + dx, z + dz, "sandstone", "smooth_sandstone", "cut_sandstone", "red_sandstone"));
            }
        }
        palm(18, Y + 1, 10);
        palm(-2, Y + 1, -2);
        palm(17, Y + 1, -14);
        for (int t = 0; t < 70; t++) {
            int x = r.nextInt(79) - 39, z = r.nextInt(79) - 39;
            if (Math.abs(x) > HALF || Math.abs(z) > HALF) continue;
            int y = gy(x, z);
            BlockData b = plan.get(pack(x, y, z));
            if (b == null || !b.getMaterial().name().equals("SAND") || has(x, y + 1, z)) continue;
            if (r.nextInt(3) == 0) for (int k = 1; k <= 1 + r.nextInt(3); k++) put(x, y + k, z, "cactus");
            else put(x, y + 1, z, "dead_bush");
        }
    }

    /**
     * A house of the desert: smooth plaster with the corners cut back, a band at each floor, deep openings with a
     * pointed head, a low parapet with a gap to walk through. Stack another on the roof with the same north-east corner.
     */
    private void adobe(int x1, int z1, int x2, int z2, int floors, int base, char door, String accent) {
        int h = 5, top = base + floors * h, cx = (x1 + x2) / 2, cz = (z1 + z2) / 2;
        keep(x1 - 1, z1 - 1, x2 + 1, z2 + 1);
        for (int x = x1; x <= x2; x++) for (int z = z1; z <= z2; z++) for (int y = base + 1; y <= top + 2; y++) clear(x, y, z);
        for (int y = base + 1; y <= top; y++) {
            boolean band = (y - base) % h == 0;
            for (int x = x1; x <= x2; x++) for (int z = z1; z <= z2; z++) {
                boolean edge = x == x1 || x == x2 || z == z1 || z == z2;
                boolean corner = (x == x1 || x == x2) && (z == z1 || z == z2);
                if (edge && (!corner || band)) put(x, y, z, band ? "cut_sandstone" : patch(x, z + y, "smooth_sandstone", "smooth_sandstone", "smooth_sandstone", "sandstone"));
            }
            for (int[] c : new int[][]{{x1 + 1, z1 + 1}, {x2 - 1, z1 + 1}, {x1 + 1, z2 - 1}, {x2 - 1, z2 - 1}}) if (!band) put(c[0], y, c[1], "smooth_sandstone");
        }
        box(x1, base, z1, x2, base, z2, "smooth_sandstone");
        for (int f = 1; f <= floors; f++) box(x1 + 1, base + f * h, z1 + 1, x2 - 1, base + f * h, z2 - 1, f == floors ? "cut_sandstone" : "spruce_planks");
        // the beam ends under the roof and at the floors, what gives these houses their look
        {
            int y = top - 1;
            for (int x = x1 + 2; x <= x2 - 2; x += 3) {
                put(x, y, z1 - 1, "stripped_spruce_log[axis=z]");
                put(x, y, z2 + 1, "stripped_spruce_log[axis=z]");
            }
            for (int z = z1 + 2; z <= z2 - 2; z += 3) {
                put(x1 - 1, y, z, "stripped_spruce_log[axis=x]");
                put(x2 + 1, y, z, "stripped_spruce_log[axis=x]");
            }
        }
        // cloth hung over the wall, pots on the terrace
        for (int t = 0; t < 2; t++) {
            int x = x1 + 2 + r.nextInt(Math.max(1, x2 - x1 - 3));
            for (int k = 0; k <= 2 + r.nextInt(2); k++) put(x, top - 1 - k, z2 + 1, accent + "_wool");
        }
        // the parapet with its stepped top
        for (int x = x1; x <= x2; x++) for (int z : new int[]{z1, z2}) put(x, top + 1, z, Math.floorMod(x, 3) == 0 ? "cut_sandstone" : "smooth_sandstone_slab[type=bottom]");
        for (int z = z1; z <= z2; z++) for (int x : new int[]{x1, x2}) put(x, top + 1, z, Math.floorMod(z, 3) == 0 ? "cut_sandstone" : "smooth_sandstone_slab[type=bottom]");
        // openings, deep and narrow, with a coloured shade over the ground floor ones
        for (int f = 0; f < floors; f++) {
            int y = base + f * h + 2;
            for (int x = x1 + 3; x <= x2 - 3; x += 4) for (int z : new int[]{z1, z2}) {
                clear(x, y, z);
                clear(x, y + 1, z);
                put(x, y + 2, z, "cut_sandstone");
                put(x, y - 1, z, "cut_sandstone");
                if (f == 0 && r.nextInt(3) == 0) put(x, y + 2, z + (z == z1 ? -1 : 1), accent + "_carpet");
            }
            for (int z = z1 + 3; z <= z2 - 3; z += 4) for (int x : new int[]{x1, x2}) {
                clear(x, y, z);
                clear(x, y + 1, z);
                put(x, y + 2, z, "cut_sandstone");
                put(x, y - 1, z, "cut_sandstone");
            }
        }
        // the doorway: three high, pointed with stairs, a mat of colour
        int dx = door == 'e' ? x2 : door == 'w' ? x1 : cx, dz = door == 's' ? z2 : door == 'n' ? z1 : cz;
        int ox = door == 'e' ? 1 : door == 'w' ? -1 : 0, oz = door == 's' ? 1 : door == 'n' ? -1 : 0, px = oz != 0 ? 1 : 0, pz = ox != 0 ? 1 : 0;
        clear(dx, base + 1, dz);
        clear(dx, base + 2, dz);
        clear(dx, base + 3, dz);
        put(dx, base + 4, dz, "chiseled_sandstone");
        for (int k : new int[]{-1, 1}) {
            for (int y = base + 1; y <= base + 3; y++) put(dx + px * k, y, dz + pz * k, "cut_sandstone");
        }
        for (int k = -1; k <= 1; k++) put(dx + ox + px * k, base + 4, dz + oz + pz * k, accent + "_carpet");
        put(dx - ox, base + 1, dz - oz, accent + "_carpet");
        // inside: cushions and pots, and the ladder up through the corner
        put(x1 + 2, base + 1, z2 - 2, accent + "_wool");
        put(x1 + 2, base + 1, z2 - 3, "decorated_pot");
        put(x2 - 3, base + 1, z2 - 2, "barrel[facing=up]");
        if (r.nextBoolean()) put(x1 + 2, top + 1, z1 + 2, "potted_cactus");
        if (r.nextInt(3) == 0) put(x1 + 3, top + 1, z2 - 2, "decorated_pot");
        for (int y = base + 1; y <= top; y++) put(x2 - 2, y, z1 + 2, "ladder[facing=west]");
        put(x2 - 1, base + 1, z1 + 2, "cut_sandstone");
        for (int y = base + 2; y <= top; y++) put(x2 - 1, y, z1 + 2, "smooth_sandstone");
    }

    private void dome(int cx, int y, int cz, int rad, String mat) {
        keep(cx - rad - 1, cz - rad - 1, cx + rad + 1, cz + rad + 1);
        for (int dx = -rad; dx <= rad; dx++) for (int dz = -rad; dz <= rad; dz++) {
            double d = Math.hypot(dx, dz);
            if (d <= rad + 0.3) put(cx + dx, y, cz + dz, d > rad - 0.8 ? "cut_sandstone" : "smooth_sandstone");
        }
        for (int dy = 1; dy <= rad + 1; dy++) {
            double ring = Math.sqrt(Math.max(0, (rad + 0.4) * (rad + 0.4) - (dy - 1) * (dy - 1)));
            for (int dx = -rad; dx <= rad; dx++) for (int dz = -rad; dz <= rad; dz++) {
                double d = Math.hypot(dx, dz);
                if (d <= ring && d >= ring - 1.5) put(cx + dx, y + dy, cz + dz, dy % 3 == 0 ? "light_blue_concrete" : mat);
            }
        }
        put(cx, y + rad + 2, cz, "gold_block");
        put(cx, y + rad + 3, cz, "lightning_rod");
    }

    /** The palace at the end of the town: a walled forecourt with a fountain, arcades, the great dome and four little ones. */
    private void palace() {
        int x1 = -13, x2 = 15, z1 = -37, z2 = -21, top = Y + 11;
        adobe(x1, z1, x2, z2, 2, Y + 1, 's', "cyan");
        dome(1, top + 2, -29, 7, "cyan_concrete");
        for (int[] c : new int[][]{{x1 + 3, z1 + 3}, {x2 - 3, z1 + 3}, {x1 + 3, z2 - 3}, {x2 - 3, z2 - 3}}) dome(c[0], top + 2, c[1], 2, "light_blue_concrete");
        // an arcade along the front
        for (int x = x1; x <= x2; x++) {
            boolean pier = Math.floorMod(x - x1, 4) == 0;
            int z = z2 + 3;
            if (pier) {
                for (int y = Y + 2; y <= Y + 5; y++) put(x, y, z, "cut_sandstone");
            } else {
                int m = Math.floorMod(x - x1, 4);
                put(x, Y + 5, z, m == 2 ? "air" : "smooth_sandstone_stairs[facing=" + (m == 1 ? "east" : "west") + ",half=top]");
            }
            put(x, Y + 6, z, "cut_sandstone");
            for (int k = z2 + 1; k < z; k++) put(x, Y + 6, k, "smooth_sandstone_slab[type=bottom]");
        }
        // the forecourt
        for (int x = x1; x <= x2; x++) for (int z = z2 + 4; z <= -14; z++) put(x, Y + 1, z, Math.floorMod(x + z, 2) == 0 ? "smooth_sandstone" : "cut_sandstone");
        for (int y = Y + 2; y <= Y + 4; y++) for (int z = z2 + 4; z <= -14; z++) { if (z > -18) continue; put(x1, y, z, "smooth_sandstone"); put(x2, y, z, "smooth_sandstone"); }
        // the hall: columns and a carpet up to a gold seat
        for (int x = x1 + 4; x <= x2 - 4; x += 5) for (int z : new int[]{z1 + 4, z2 - 4}) for (int y = Y + 2; y <= Y + 5; y++) put(x, y, z, "chiseled_sandstone");
        for (int z = z1 + 1; z < z2; z++) for (int x = 0; x <= 2; x++) put(x, Y + 2, z, "red_carpet");
        put(1, Y + 2, z1 + 1, "gold_block");
        put(1, Y + 3, z1 + 1, "quartz_stairs[facing=north]");
    }

    private void desertTent(int x, int z, String colour) {
        int y = gy(x, z);
        for (int dz = -2; dz <= 2; dz++) {
            put(x - 2, y + 1, z + dz, colour + "_wool");
            put(x + 2, y + 1, z + dz, colour + "_wool");
            put(x - 1, y + 2, z + dz, Math.floorMod(dz, 2) == 0 ? colour + "_wool" : "white_wool");
            put(x + 1, y + 2, z + dz, Math.floorMod(dz, 2) == 0 ? colour + "_wool" : "white_wool");
            put(x, y + 3, z + dz, colour + "_wool");
        }
        put(x, y + 1, z, "red_carpet");
        keep(x - 3, z - 3, x + 3, z + 3);
    }

    private void palm(int x, int y, int z) {
        int h = 7 + r.nextInt(4);
        int lx = r.nextBoolean() ? 1 : -1, lz = r.nextBoolean() ? 1 : -1;
        int ax = x, az = z;
        for (int k = 1; k <= h; k++) {
            if (k == h / 2) ax += lx;
            if (k == h * 3 / 4) az += lz;
            put(ax, y + k, az, "jungle_log");
        }
        int top = y + h;
        int[][] dirs = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}, {1, 1}, {1, -1}, {-1, 1}, {-1, -1}};
        put(ax, top + 1, az, "jungle_leaves[persistent=true]");
        for (int[] d : dirs) for (int i = 1; i <= 4; i++) {
            int drop = i <= 2 ? 0 : i - 2;
            int len = Math.abs(d[0]) + Math.abs(d[1]) == 2 ? 3 : 4;
            if (i > len) continue;
            put(ax + d[0] * i, top + 1 - drop, az + d[1] * i, "jungle_leaves[persistent=true]");
        }
    }

    // ---------------------------------------------------------------- 8. the Japanese village

    void sakura() {
        for (int x = -HALF; x <= HALF; x++) for (int z = -HALF; z <= HALF; z++) {
            double d = Math.hypot(x, z + 16);
            double hill = d < 11 ? 7 : d < 20 ? 7 * (20 - d) / 9 : 0;
            int h = (int) Math.round(Math.max(hill, noise(x, z, 18) * 3));
            earth(x, z, h, noise(x, z, 7) > 0.74 ? "moss_block" : "grass_block", "dirt");
        }
        // the stream, stones along its banks
        for (int x = -HALF; x <= HALF; x++) {
            int cz = 13 + (int) Math.round(Math.sin(x * 0.13) * 4 + Math.sin(x * 0.05) * 2);
            for (int w = -4; w <= 4; w++) {
                int z = cz + w;
                if (Math.abs(w) <= 2) {
                    earth(x, z, -1, patch(x, z, "gravel", "sand", "gravel"), "dirt");
                    put(x, Y, z, "water");
                    for (int k = 1; k <= 8; k++) clear(x, Y + k, z);
                } else {
                    earth(x, z, 0, patch(x, z, "grass_block", "mossy_cobblestone", "gravel", "grass_block"), "dirt");
                    for (int k = 1; k <= 8; k++) clear(x, Y + k, z);
                }
            }
        }
        // the pond with its island
        int px = -24, pz = 28;
        for (int x = px - 10; x <= px + 10; x++) for (int z = pz - 9; z <= pz + 9; z++) {
            double d = Math.hypot((x - px) / 9.0, (z - pz) / 7.5) + (noise(x, z, 5) - 0.5) * 0.25;
            if (d >= 1) continue;
            earth(x, z, -2, "gravel", "dirt");
            put(x, Y, z, "water");
            put(x, Y - 1, z, "water");
            if (d < 0.2) {
                earth(x, z, 1, "moss_block", "dirt");
            } else if (r.nextInt(14) == 0) put(x, Y + 1, z, "lily_pad");
        }
        cherry(px, Y + 1, pz, 5);
        // the path up: stone slabs set in the grass, gates over it, lanterns beside it, steps up the hill
        for (int z = 38; z >= -4; z--) {
            int x = (int) Math.round(Math.sin(z * 0.12) * 1.5);
            for (int w = -1; w <= 1; w++) {
                int y = gy(x + w, z);
                if (Math.abs(x + w) <= HALF && (w == 0 || Math.floorMod(z, 2) == 0)) put(x + w, y, z, patch(x, z, "polished_andesite", "stone_bricks", "andesite"));
            }
        }
        // the red bridge over the stream
        int bz = 13 + (int) Math.round(Math.sin(0) * 4);
        for (int z = bz - 6; z <= bz + 6; z++) {
            int lift = 3 - Math.abs(z - bz) / 2;
            for (int x = -2; x <= 2; x++) {
                put(x, Y + lift, z, Math.abs(x) == 2 ? "red_concrete" : "dark_oak_planks");
                if (Math.abs(x) <= 1) for (int k = 1; k <= 3; k++) clear(x, Y + lift + k, z);
            }
            put(-2, Y + lift + 1, z, Math.floorMod(z, 3) == 0 ? "red_concrete" : "dark_oak_fence[north=true,south=true]");
            put(2, Y + lift + 1, z, Math.floorMod(z, 3) == 0 ? "red_concrete" : "dark_oak_fence[north=true,south=true]");
        }
        // steps up the hill to the pagoda
        for (int z = -4; z >= -7; z--) for (int x = -2; x <= 2; x++) {
            int y = gy(x, z);
            put(x, y, z, "stone_brick_stairs[facing=north]");
        }
        torii(0, 34);
        torii(0, 25);
        torii(0, -2);
        for (int z : new int[]{36, 28, 22, 3, -1}) { stoneLantern(-3, z); stoneLantern(3, z); }
        // the pagoda on top of the hill
        pagoda(0, -16, gy(0, -16));
        // the tea houses and homes, low, with wide eaves
        minka(-27, -8, 7, 5, 's', true);
        minka(25, -4, 6, 4, 'w', false);
        minka(27, -24, 7, 6, 's', true);
        minka(-26, -30, 5, 6, 'e', false);
        minka(24, 28, 7, 5, 'n', true);
        minka(8, 30, 4, 4, 'w', false);
        // the raked garden
        for (int x = 11; x <= 21; x++) for (int z = 4; z <= 8; z++) {
            int y = gy(x, z);
            put(x, y, z, "gravel");
            for (int k = 1; k <= 4; k++) clear(x, y + k, z);
        }
        boulder(14, gy(14, 6) + 1, 6, 1);
        boulder(18, gy(18, 5) + 1, 5, 1);
        // bamboo groves and cherry trees, petals under them
        for (int[] g : new int[][]{{-36, 8}, {36, 8}, {-12, 34}, {34, -36}, {-36, -22}}) {
            for (int t = 0; t < 36; t++) {
                int x = g[0] + r.nextInt(9) - 4, z = g[1] + r.nextInt(9) - 4;
                if (Math.abs(x) > HALF || Math.abs(z) > HALF) continue;
                int y = gy(x, z);
                BlockData b = plan.get(pack(x, y, z));
                if (b == null || !b.getMaterial().name().contains("GRASS") || has(x, y + 1, z)) continue;
                int h = 5 + r.nextInt(6);
                for (int k = 1; k <= h; k++) put(x, y + k, z, "bamboo[age=0,leaves=" + (k >= h - 1 ? "large" : k >= h - 3 ? "small" : "none") + ",stage=0]");
            }
        }
        for (int t = 0; t < 170; t++) {
            int x = r.nextInt(77) - 38, z = r.nextInt(77) - 38;
            if (Math.abs(x) <= 5 && z > -8 || Math.hypot(x, z + 16) < 11 || !plantable(x, z, 2)) continue;
            cherry(x, gy(x, z), z, 3 + r.nextInt(3));
        }
        meadow(14);
    }

    private void cherry(int x, int y, int z, int size) {
        int h = 3 + size / 2;
        for (int k = 1; k <= h; k++) put(x, y + k, z, "cherry_log");
        int[][] arms = {{2, 1}, {-2, 1}, {1, -2}, {-1, -2}};
        for (int[] a : arms) {
            if (size < 4 && r.nextBoolean()) continue;
            put(x + a[0] / 2, y + h, z + a[1] / 2, "cherry_log");
            put(x + a[0], y + h + 1, z + a[1], "cherry_log");
            blob(x + a[0] + 0.5, y + h + 2.5, z + a[1] + 0.5, size * 0.75, 1.9, size * 0.75, "cherry_leaves");
        }
        blob(x + 0.5, y + h + 2.5, z + 0.5, size * 0.9, 2.2, size * 0.9, "cherry_leaves");
        for (int t = 0; t < size * 6; t++) {
            int ax = x + r.nextInt(size * 2 + 3) - size - 1, az = z + r.nextInt(size * 2 + 3) - size - 1;
            if (Math.abs(ax) > HALF || Math.abs(az) > HALF) continue;
            int ay = gy(ax, az);
            BlockData b = plan.get(pack(ax, ay, az));
            if (b != null && (b.getMaterial().name().contains("GRASS") || b.getMaterial().name().contains("MOSS")) && !has(ax, ay + 1, az)) {
                put(ax, ay + 1, az, "pink_petals[flower_amount=" + (1 + r.nextInt(4)) + ",facing=" + pick("north", "south", "east", "west") + "]");
            }
        }
    }

    private void torii(int x, int z) {
        int y = gy(x, z);
        for (int k = 1; k <= 6; k++) {
            put(x - 3, y + k, z, "red_concrete");
            put(x + 3, y + k, z, "red_concrete");
        }
        for (int a = -3; a <= 3; a++) put(x + a, y + 5, z, "red_concrete");
        for (int a = -5; a <= 5; a++) put(x + a, y + 7, z, Math.abs(a) == 5 ? "dark_oak_slab[type=top]" : "black_concrete");
        put(x, y + 6, z, "red_concrete");
        keep(x - 6, z - 1, x + 6, z + 1);
    }

    private void stoneLantern(int x, int z) {
        int y = gy(x, z);
        put(x, y + 1, z, "andesite_wall");
        put(x, y + 2, z, "polished_andesite");
        put(x, y + 3, z, "lantern[hanging=false]");
        put(x, y + 4, z, "polished_andesite_slab[type=bottom]");
    }

    /** Five floors, each smaller, each under a skirt of a roof with turned up corners, on a stone plinth. */
    private void pagoda(int cx, int cz, int base) {
        keep(cx - 12, cz - 12, cx + 12, cz + 12);
        for (int x = cx - 9; x <= cx + 9; x++) for (int z = cz - 9; z <= cz + 9; z++) {
            put(x, base, z, Math.max(Math.abs(x - cx), Math.abs(z - cz)) == 9 ? "stone_bricks" : patch(x, z, "polished_andesite", "stone_bricks"));
            for (int k = 1; k <= 10; k++) clear(x, base + k, z);
        }
        int y = base + 1, tier = 5, rad = 6;
        for (int f = 0; f < 5; f++, rad--) {
            for (int k = 0; k < tier - 1; k++) for (int dx = -rad; dx <= rad; dx++) for (int dz = -rad; dz <= rad; dz++) {
                if (Math.max(Math.abs(dx), Math.abs(dz)) != rad) continue;
                boolean corner = Math.abs(dx) == rad && Math.abs(dz) == rad;
                boolean post = corner || (Math.abs(dx) == rad ? Math.floorMod(dz, 3) == 0 : Math.floorMod(dx, 3) == 0);
                put(cx + dx, y + k, cz + dz, post ? "dark_oak_log" : k == 0 ? "red_terracotta" : k == 3 ? "dark_oak_planks" : "white_terracotta");
            }
            if (f > 0) box(cx - rad + 1, y - 1, cz - rad + 1, cx + rad - 1, y - 1, cz + rad - 1, "spruce_planks");
            for (int k = 1; k <= 2; k++) for (int a : new int[]{-1, 1}) {
                if (rad < 3) continue;
                put(cx + a, y + k, cz - rad, "red_stained_glass_pane[east=true,west=true]");
                put(cx - rad, y + k, cz + a, "red_stained_glass_pane[north=true,south=true]");
                put(cx + rad, y + k, cz + a, "red_stained_glass_pane[north=true,south=true]");
                if (f > 0) put(cx + a, y + k, cz + rad, "red_stained_glass_pane[east=true,west=true]");
            }
            // the skirt two wider than the wall; on the top floor the roof goes all the way up
            int ry = y + tier - 1, eave = rad + 2;
            box(cx - rad, ry, cz - rad, cx + rad, ry, cz + rad, "dark_oak_planks");
            lowRoof(cx - eave, cz - eave, cx + eave, cz + eave, ry, "deepslate_tile", f == 4 ? 0 : 3);
            y += tier;
        }
        // the spire
        int spire = y + 3;
        for (int k = 0; k <= 5; k++) put(cx, spire + k, cz, k == 5 ? "gold_block" : k % 2 == 0 ? "iron_block" : "iron_chain");
        // up through the middle of every floor
        for (int k = base + 1; k < y; k++) {
            put(cx - 1, k, cz, "ladder[facing=east]");
            put(cx, k, cz, "dark_oak_log");
        }
        // the door and a lantern over it
        clear(cx, base + 2, cz + 6);
        clear(cx, base + 3, cz + 6);
        put(cx, base + 1, cz + 6, "dark_oak_planks");
        for (int a : new int[]{-2, 2}) for (int k = 1; k <= 3; k++) put(cx + a, base + k, cz + 7, "red_concrete");
        for (int a = -3; a <= 3; a++) put(cx + a, base + 4, cz + 7, "red_concrete");
        put(cx, base + 3, cz + 7, "lantern[hanging=true]");
    }

    /** A low house: raised on stone, a veranda, posts and paper walls, a hipped roof that reaches well past the walls. */
    private void minka(int cx, int cz, int hw, int hd, char door, boolean second) {
        int base = levelled(cx, cz, Math.max(hw, hd) + 3) + 1;
        int x1 = cx - hw, x2 = cx + hw, z1 = cz - hd, z2 = cz + hd;
        keep(x1 - 3, z1 - 3, x2 + 3, z2 + 3);
        for (int x = x1 - 2; x <= x2 + 2; x++) for (int z = z1 - 2; z <= z2 + 2; z++) {
            for (int k = 0; k <= 14; k++) clear(x, base + k, z);
            boolean porch = x < x1 || x > x2 || z < z1 || z > z2;
            put(x, base - 1, z, patch(x, z, "cobblestone", "stone_bricks", "mossy_cobblestone"));
            put(x, base, z, porch ? "spruce_slab[type=top]" : "hay_block");
        }
        for (int y = base + 1; y <= base + 3; y++) {
            for (int x = x1; x <= x2; x++) for (int z : new int[]{z1, z2}) put(x, y, z, Math.floorMod(x - x1, 3) == 0 ? "dark_oak_log" : y == base + 1 ? "dark_oak_planks" : "white_concrete");
            for (int z = z1; z <= z2; z++) for (int x : new int[]{x1, x2}) put(x, y, z, Math.floorMod(z - z1, 3) == 0 ? "dark_oak_log" : y == base + 1 ? "dark_oak_planks" : "white_concrete");
        }
        // wide open sliding panels
        int dx = door == 'e' ? x2 : door == 'w' ? x1 : cx, dz = door == 's' ? z2 : door == 'n' ? z1 : cz;
        int px = dz != cz ? 1 : 0, pz = dx != cx ? 1 : 0;
        for (int k = -1; k <= 1; k++) for (int y = base + 1; y <= base + 2; y++) clear(dx + px * k, y, dz + pz * k);
        // inside: low table and cushions, a lantern
        put(cx, base + 1, cz, "dark_oak_trapdoor[half=top]");
        put(cx + 1, base + 1, cz, "red_carpet");
        put(cx - 1, base + 1, cz, "red_carpet");
        put(cx - hw + 1, base + 1, cz, "barrel[facing=up]");
        for (int x = x1 - 2; x <= x2 + 2; x++) for (int z = z1 - 2; z <= z2 + 2; z++) if (x == x1 - 2 || x == x2 + 2 || z == z1 - 2 || z == z2 + 2) {
            if (Math.floorMod(x + z, 8) == 0) put(x, base + 1, z, "dark_oak_fence");
        }
        for (int x = x1 - 1; x <= x2 + 1; x++) for (int z = z1 - 1; z <= z2 + 1; z++) put(x, base + 4, z, "dark_oak_planks");
        // with an upper room the roof is a ring that reaches right up to its walls (a narrower ring left a gap open to the sky)
        int hw2 = Math.max(2, hw - 3), hd2 = Math.max(2, hd - 2);
        lowRoof(x1 - 3, z1 - 3, x2 + 3, z2 + 3, base + 4, "deepslate_tile", second ? Math.max(hw - hw2, hd - hd2) + 3 : 0);
        for (int[] c : new int[][]{{x1 - 2, z1 - 2}, {x2 + 2, z1 - 2}, {x1 - 2, z2 + 2}, {x2 + 2, z2 + 2}}) for (int y = base + 1; y <= base + 3; y++) put(c[0], y, c[1], "dark_oak_log");
        put(cx, base + 3, cz, "lantern[hanging=true]");
        if (second) {
            // an upper room over the middle, with its own smaller roof; a ladder up to it
            int up = base + 6;
            for (int x = cx - hw2; x <= cx + hw2; x++) for (int z = cz - hd2; z <= cz + hd2; z++) {
                clear(x, up, z);
                put(x, up, z, "spruce_planks");
                for (int y = up + 1; y <= up + 3; y++) {
                    boolean edge = x == cx - hw2 || x == cx + hw2 || z == cz - hd2 || z == cz + hd2;
                    if (edge) put(x, y, z, Math.floorMod(x - cx + z - cz, 3) == 0 ? "dark_oak_log" : y == up + 1 ? "dark_oak_planks" : "white_concrete");
                    else clear(x, y, z);
                }
            }
            for (int x = cx - hw2; x <= cx + hw2; x++) for (int y = base + 5; y < up; y++) { put(x, y, cz - hd2, "dark_oak_planks"); put(x, y, cz + hd2, "dark_oak_planks"); }
            for (int z = cz - hd2; z <= cz + hd2; z++) for (int y = base + 5; y < up; y++) { put(cx - hw2, y, z, "dark_oak_planks"); put(cx + hw2, y, z, "dark_oak_planks"); }
            box(cx - hw2 - 1, up + 4, cz - hd2 - 1, cx + hw2 + 1, up + 4, cz + hd2 + 1, "dark_oak_planks");
            lowRoof(cx - hw2 - 3, cz - hd2 - 3, cx + hw2 + 3, cz + hd2 + 3, up + 4, "deepslate_tile", 0);
            for (int y = base + 1; y <= up + 2; y++) put(cx + hw2 - 1, y, cz - hd2 + 1, "ladder[facing=west]");
        } else {
            for (int y = base + 1; y <= base + 5; y++) put(x2 - 1, y, z1 + 1, "ladder[facing=west]");
        }
    }

    // ---------------------------------------------------------------- 9. the farm

    void farm() {
        for (int x = -HALF; x <= HALF; x++) for (int z = -HALF; z <= HALF; z++) {
            double d = Math.hypot(x + 26, z - 26);
            double hill = d < 16 ? 6 * (16 - d) / 16 : 0;
            int h = (int) Math.round(noise(x, z, 20) * 2.4 + hill);
            earth(x, z, h, noise(x, z, 6) > 0.8 ? "coarse_dirt" : "grass_block", "dirt");
        }
        // the yard between the barn and the house, the farm track through it
        for (int x = -12; x <= 12; x++) for (int z = -14; z <= 6; z++) {
            int y = gy(x, z);
            if (noise(x, z, 5) > 0.3) put(x, y, z, patch(x, z, "coarse_dirt", "dirt_path", "gravel", "dirt_path"));
        }
        path(0, 6, 0, 38);
        path(0, 2, 36, 2);
        path(-2, -6, -36, -4);
        // the big red barn
        barn(21, -21);
        silo(35, -32, 5, 22);
        silo(35, -20, 4, 17);
        // the farmhouse with its garden and laundry
        int b1 = levelled(-20, -24, 9);
        house(-20, -24, 7, 6, 2, b1, CREAM, 's');
        fenceX(-30, -10, gy(-30, -15) + 1, -15, "oak_fence");
        clear(-20, gy(-20, -15) + 1, -15);
        for (int x = -32; x <= -8; x += 4) if (plantable(x, -36, 1)) bush(x, gy(x, -36), -36);
        // the shed and the hen house
        int b2 = levelled(-27, -2, 5);
        house(-27, -2, 4, 3, 1, b2, OAK, 'e');
        // the windmill on its hill
        windmill(-26, 26);
        // the greenhouse
        greenhouse(26, 8);
        // the fields, strips of different crops with water between them
        field(-36, 4, -14, 14, "wheat[age=7]");
        field(4, 12, 19, 22, "carrots[age=7]");
        field(4, 24, 19, 37, "wheat[age=7]");
        field(-12, 8, -3, 18, "potatoes[age=7]");
        field(23, 18, 37, 26, "beetroots[age=3]");
        // the pasture with its fence and hay, the pond
        int[] pen = {23, 28, 38, 38};
        flat(pen[0], pen[1], pen[2], pen[3], 1, "grass_block");
        fenceX(pen[0], pen[2], Y + 2, pen[1], "spruce_fence");
        fenceX(pen[0], pen[2], Y + 2, pen[3], "spruce_fence");
        fenceZ(pen[0], Y + 2, pen[1], pen[3], "spruce_fence");
        fenceZ(pen[2], Y + 2, pen[1], pen[3], "spruce_fence");
        for (int t = 0; t < 5; t++) put(pen[0] + 2 + r.nextInt(12), Y + 2, pen[1] + 2 + r.nextInt(7), "hay_block");
        for (int x = -14; x <= 2; x++) for (int z = 22; z <= 36; z++) {
            double d = Math.hypot((x + 5) / 8.0, (z - 29) / 6.0) + (noise(x, z, 5) - 0.5) * 0.3;
            if (d >= 1) continue;
            earth(x, z, -1, "clay", "dirt");
            put(x, Y, z, "water");
            for (int k = 1; k <= 6; k++) clear(x, Y + k, z);
            if (d < 0.8 && r.nextInt(16) == 0) put(x, Y + 1, z, "lily_pad");
        }
        // a cart with hay, bales, the scarecrow and the water trough
        for (int[] c : new int[][]{{-6, -6}, {7, -3}, {-3, 3}, {6, 4}, {-9, 3}}) {
            int y = gy(c[0], c[1]);
            put(c[0], y + 1, c[1], "hay_block");
            if (r.nextBoolean()) put(c[0] + 1, y + 1, c[1], "hay_block[axis=x]");
            if (r.nextBoolean()) put(c[0], y + 2, c[1], "hay_block");
        }
        cart(4, -9);
        scarecrow(-24, 9);
        scarecrow(12, 30);
        for (int a = -2; a <= 2; a++) {
            int y = gy(10 + a, -2);
            put(10 + a, y + 1, -2, "cauldron");
        }
        // the orchard and the odd tree along the track
        for (int x = -36; x <= -14; x += 6) for (int z = -14; z >= -14; z--) {
            if (plantable(x, z + 1, 1)) oak(x, gy(x, z + 1), z + 1);
        }
        for (int t = 0; t < 40; t++) {
            int x = r.nextInt(79) - 39, z = r.nextInt(79) - 39;
            if (!plantable(x, z, 2)) continue;
            if (r.nextInt(3) == 0) birch(x, gy(x, z), z);
            else if (r.nextBoolean()) oak(x, gy(x, z), z);
            else bush(x, gy(x, z), z);
        }
        meadow(24);
    }

    /** Red boards and a stone foot, big doors in the gable, a loft full of hay, a roof with the steep lower and flat upper part. */
    private void barn(int cx, int cz) {
        int hw = 8, hd = 12, base = levelled(cx, cz, 14);
        int x1 = cx - hw, x2 = cx + hw, z1 = cz - hd, z2 = cz + hd, wall = base + 8;
        keep(x1 - 2, z1 - 2, x2 + 2, z2 + 2);
        box(x1, base - 1, z1, x2, base, z2, "cobblestone");
        box(x1 + 1, base, z1 + 1, x2 - 1, base, z2 - 1, "spruce_planks");
        for (int y = base + 1; y <= wall; y++) {
            String stone = y == base + 1 ? "cobblestone" : null;
            for (int x = x1; x <= x2; x++) for (int z : new int[]{z1, z2}) put(x, y, z, stone != null ? stone : Math.floorMod(x - x1, 4) == 0 ? "white_terracotta" : "red_terracotta");
            for (int z = z1; z <= z2; z++) for (int x : new int[]{x1, x2}) put(x, y, z, stone != null ? stone : Math.floorMod(z - z1, 4) == 0 ? "white_terracotta" : "red_terracotta");
        }
        for (int[] c : new int[][]{{x1, z1}, {x2, z1}, {x1, z2}, {x2, z2}}) for (int y = base + 1; y <= wall; y++) put(c[0], y, c[1], "white_terracotta");
        // the roof: profile of a barn
        int[] rise = {0, 2, 4, 6, 7, 8, 9, 9};
        for (int z = z1 - 1; z <= z2 + 1; z++) for (int i = 0; i <= hw; i++) {
            int y = wall + 1 + rise[Math.min(i, rise.length - 1)];
            boolean steep = i <= 3;
            for (int s : new int[]{-1, 1}) {
                int x = cx + s * (hw + 1 - i);
                String face = s < 0 ? "east" : "west";
                String m = shade("dark_oak", x, z);
                put(x, y, z, i == hw + 1 ? m + "_slab[type=bottom]" : m + "_stairs[facing=" + face + "]");
                if (steep) put(x, y - 1, z, m + "_planks");
            }
            if (i == hw) put(cx, y, z, shade("dark_oak", cx, z) + "_slab[type=bottom]");
        }
        // the gables, boarded and with a big hay door
        for (int z : new int[]{z1, z2}) for (int i = 0; i <= hw; i++) {
            int top = wall + rise[Math.min(i, rise.length - 1)];
            for (int s : new int[]{-1, 1}) for (int y = wall + 1; y <= top; y++) put(cx + s * (hw - i), y, z, Math.floorMod(hw - i, 4) == 0 ? "white_terracotta" : "red_terracotta");
        }
        // the door, five wide, one leaf standing open
        for (int x = cx - 2; x <= cx + 2; x++) for (int y = base + 1; y <= base + 5; y++) {
            clear(x, y, z2);
            put(x, y, z1, Math.abs(x - cx) == 2 || y == base + 3 ? "white_terracotta" : "red_terracotta");
        }
        for (int x = cx - 3; x <= cx + 3; x++) put(x, base + 6, z2, "white_terracotta");
        for (int y = base + 1; y <= base + 5; y++) put(cx - 3, y, z2 + 1, "dark_oak_planks");
        // the loft, its door and the winch, a ladder to it
        box(x1 + 1, base + 6, z1 + 1, x2 - 1, base + 6, z2 - 1, "spruce_planks");
        for (int x = cx - 1; x <= cx + 1; x++) for (int y = base + 8; y <= base + 10; y++) clear(x, y, z2);
        for (int k = 0; k <= 2; k++) put(cx, base + 11 + k, z2 + k + 1, "dark_oak_planks");
        put(cx, base + 10, z2 + 3, "iron_chain");
        put(cx, base + 9, z2 + 3, "hay_block");
        for (int y = base + 1; y <= base + 7; y++) put(x2 - 1, y, z1 + 1, "ladder[facing=west]");
        for (int t = 0; t < 60; t++) {
            int x = x1 + 1 + r.nextInt(hw * 2 - 1), z = z1 + 1 + r.nextInt(hd * 2 - 1);
            if (x == x2 - 1 && z == z1 + 1) continue;
            int y = base + 7;
            while (has(x, y, z) && y < base + 10) y++;
            if (y < base + 9) put(x, y, z, "hay_block");
        }
        // stalls below
        for (int z = z1 + 2; z <= z2 - 3; z += 4) for (int s : new int[]{-1, 1}) {
            fenceX(s < 0 ? x1 + 1 : x2 - 4, s < 0 ? x1 + 4 : x2 - 1, base + 1, z, "spruce_fence");
            put(s < 0 ? x1 + 1 : x2 - 1, base + 1, z + 1, "hay_block");
            put(s < 0 ? x1 + 2 : x2 - 2, base + 1, z + 2, "composter");
        }
        for (int z = z1 + 3; z <= z2 - 3; z += 8) {
            put(cx, base + 5, z, "lantern[hanging=true]");
        }
    }

    private void silo(int cx, int cz, int rad, int height) {
        int base = levelled(cx, cz, rad + 1);
        roundTower(cx, cz, rad, base, base + height, base + 1, new String[]{"white_concrete"}, base + height / 2);
        for (int dx = -rad; dx <= rad; dx++) for (int dz = -rad; dz <= rad; dz++) {
            double d = Math.hypot(dx, dz);
            if (d <= rad + 0.2 && d >= rad - 1.1) for (int y = base + 4; y <= base + height; y += 5) put(cx + dx, y, cz + dz, "iron_block");
        }
        for (int dy = 1; dy <= rad; dy++) {
            double ring = Math.sqrt(Math.max(0, (rad + 0.4) * (rad + 0.4) - (dy - 1) * (dy - 1)));
            for (int dx = -rad; dx <= rad; dx++) for (int dz = -rad; dz <= rad; dz++) {
                double d = Math.hypot(dx, dz);
                if (d <= ring && d >= ring - 1.5) put(cx + dx, base + height + dy, cz + dz, "exposed_copper");
            }
        }
        for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) put(cx + dx, base + height + rad, cz + dz, "exposed_copper");
        put(cx, base + height + rad + 1, cz, "lightning_rod");
        for (int y = base + 1; y <= base + height; y++) put(cx + rad - 2, y, cz, "ladder[facing=west]");
        for (int y = base + 1; y <= base + 2; y++) clear(cx, y, cz + rad);
    }

    /** A tapering stone mill with a timber gallery, a cap of shingles and four sails. */
    private void windmill(int cx, int cz) {
        int base = levelled(cx, cz, 7);
        keep(cx - 8, cz - 8, cx + 8, cz + 8);
        int height = 18;
        for (int y = 0; y <= height; y++) {
            double rad = 6 - y * 0.16;
            for (int dx = -7; dx <= 7; dx++) for (int dz = -7; dz <= 7; dz++) {
                double d = Math.hypot(dx, dz);
                if (d > rad) continue;
                if (d > rad - 1.2) put(cx + dx, base + y, cz + dz, patch(cx + dx, cz + dz + y, "cobblestone", "stone_bricks", "andesite", "mossy_cobblestone"));
                else clear(cx + dx, base + y, cz + dz);
            }
        }
        for (int y : new int[]{base, base + 6, base + 12}) for (int dx = -5; dx <= 5; dx++) for (int dz = -5; dz <= 5; dz++) if (Math.hypot(dx, dz) <= 5 - (y - base) * 0.16 - 1.2 + 0.1) put(cx + dx, y, cz + dz, "spruce_planks");
        for (int y = base + 1; y <= base + 17; y++) {
            put(cx + 3, y, cz, "spruce_log");
            put(cx + 2, y, cz, "ladder[facing=west]");
        }
        for (int y = base + 1; y <= base + 2; y++) for (int dz = 4; dz <= 7; dz++) if (Math.abs(dz) <= 6) clear(cx, y, cz + dz);
        // the gallery round the middle
        for (int dx = -7; dx <= 7; dx++) for (int dz = -7; dz <= 7; dz++) {
            double d = Math.hypot(dx, dz);
            if (d <= 7.2 && d > 4.6) put(cx + dx, base + 7, cz + dz, "spruce_slab[type=top]");
            if (d <= 7.2 && d > 6.2) put(cx + dx, base + 8, cz + dz, "spruce_fence");
        }
        clear(cx, base + 8, cz + 5);
        clear(cx, base + 9, cz + 5);
        clear(cx, base + 8, cz + 4);
        clear(cx, base + 9, cz + 4);
        cone(cx, cz, 4, base + height + 1, "spruce", null);
        // the sails on the south face
        int hub = base + 15, sz = cz + 4;
        put(cx, hub, sz, "dark_oak_log[axis=z]");
        put(cx, hub, sz + 1, "dark_oak_log[axis=z]");
        int len = 11;
        for (int i = 1; i <= len; i++) {
            put(cx + i, hub, sz + 1, "dark_oak_fence[east=true,west=true]");
            put(cx - i, hub, sz + 1, "dark_oak_fence[east=true,west=true]");
            put(cx, Math.min(hub + i, Y + 40), sz + 1, "dark_oak_fence");
            if (hub - i > base - 2) put(cx, hub - i, sz + 1, "dark_oak_fence");
            if (i < 3) continue;
            for (int w = 1; w <= 3; w++) {
                put(cx + i, hub + w, sz + 1, w == 3 ? "dark_oak_fence" : "white_wool");
                put(cx - i, hub - w, sz + 1, w == 3 ? "dark_oak_fence" : "white_wool");
                if (hub + i <= Y + 40) put(cx - w, hub + i, sz + 1, w == 3 ? "dark_oak_fence" : "white_wool");
                if (hub - i > base - 2) put(cx + w, hub - i, sz + 1, w == 3 ? "dark_oak_fence" : "white_wool");
            }
        }
    }

    private void greenhouse(int cx, int cz) {
        int base = levelled(cx, cz, 7);
        int hw = 6, hd = 4;
        keep(cx - hw - 1, cz - hd - 1, cx + hw + 1, cz + hd + 1);
        for (int x = cx - hw; x <= cx + hw; x++) for (int z = cz - hd; z <= cz + hd; z++) {
            for (int k = 1; k <= 8; k++) clear(x, base + k, z);
            boolean edge = x == cx - hw || x == cx + hw || z == cz - hd || z == cz + hd;
            put(x, base, z, edge ? "stone_bricks" : Math.abs(z - cz) <= 1 ? "gravel" : "farmland[moisture=7]");
            if (!edge && Math.abs(z - cz) > 1) put(x, base + 1, z, patch(x, z, "carrots[age=7]", "potatoes[age=7]", "beetroots[age=3]"));
            if (edge) {
                put(x, base + 1, z, "stone_bricks");
                for (int y = base + 2; y <= base + 4; y++) put(x, y, z, Math.floorMod(x - cx, 3) == 0 && (z == cz - hd || z == cz + hd) || Math.floorMod(z - cz, 3) == 0 && (x == cx - hw || x == cx + hw) ? "white_concrete" : "glass");
            }
        }
        for (int i = 0; i <= hd; i++) for (int x = cx - hw - 1; x <= cx + hw + 1; x++) {
            boolean frame = Math.floorMod(x - cx, 3) == 0;
            for (int s : new int[]{-1, 1}) put(x, base + 5 + i / 2, cz + s * (hd - i), frame ? "white_concrete" : "glass");
        }
        for (int i = 0; i <= hd; i++) for (int s : new int[]{-1, 1}) for (int y = base + 5; y < base + 5 + i / 2; y++) for (int x : new int[]{cx - hw, cx + hw}) put(x, y, cz + s * (hd - i), "glass");
        for (int y = base + 1; y <= base + 3; y++) clear(cx - hw, y, cz);
        put(cx - hw, base, cz, "gravel");
    }

    private void field(int x1, int z1, int x2, int z2, String crop) {
        for (int x = x1; x <= x2; x++) for (int z = z1; z <= z2; z++) {
            if (Math.abs(x) > HALF || Math.abs(z) > HALF) continue;
            int h = Math.max(0, Math.min(5, gy(x, z) - Y));
            for (int k = 1; k <= 8; k++) clear(x, Y + h + k, z);
            boolean ditch = Math.floorMod(z - z1, 5) == 2;
            if (ditch) {
                put(x, Y + h, z, "water");
                put(x, Y + h - 1, z, "dirt");
            } else {
                put(x, Y + h, z, "farmland[moisture=7]");
                put(x, Y + h + 1, z, noise(x, z, 12) > 0.82 ? "air" : crop);
                if (plan.get(pack(x, Y + h + 1, z)).getMaterial().isAir()) clear(x, Y + h + 1, z);
            }
        }
    }

    private void cart(int x, int z) {
        int y = gy(x, z);
        for (int dx = -2; dx <= 2; dx++) for (int dz = -1; dz <= 1; dz++) put(x + dx, y + 2, z + dz, "spruce_slab[type=top]");
        for (int dx : new int[]{-1, 1}) for (int dz : new int[]{-2, 2}) put(x + dx, y + 1, z + dz, "dark_oak_trapdoor[facing=" + (dz < 0 ? "south" : "north") + ",open=true]");
        put(x, y + 3, z, "hay_block");
        put(x - 1, y + 3, z, "hay_block");
        put(x + 1, y + 3, z + 1, "barrel[facing=up]");
        for (int k = 3; k <= 5; k++) put(x + k, y + 1, z, "spruce_fence[east=true,west=true]");
    }

    private void scarecrow(int x, int z) {
        int y = gy(x, z);
        clear(x, y + 1, z);
        put(x, y + 1, z, "spruce_fence");
        put(x, y + 2, z, "hay_block");
        put(x - 1, y + 2, z, "spruce_fence[east=true]");
        put(x + 1, y + 2, z, "spruce_fence[west=true]");
        put(x, y + 3, z, "carved_pumpkin[facing=south]");
    }

    // ---------------------------------------------------------------- 10. the jungle temple

    void jungle() {
        for (int x = -HALF; x <= HALF; x++) for (int z = -HALF; z <= HALF; z++) {
            double n = noise(x, z, 15) * 0.7 + noise(x, z, 5) * 0.3;
            // the cliff the river falls from: uneven ledges, not a wall; green on top
            double edge = 27 + (noise(40, z, 9) - 0.5) * 8 + (z > -8 ? (z + 8) * 0.9 : 0) + (z < -30 ? (-30 - z) * 0.7 : 0);
            double cliff = x > edge ? Math.min(17, (x - edge) * (1.6 + noise(x, z, 5))) * (0.72 + 0.4 * noise(x, z, 8)) : 0;
            // and it comes down again before the edge of the island
            cliff *= Math.max(0.15, Math.min(1, (41 - Math.max(Math.abs(x), Math.abs(z))) / 5.0));
            int h = (int) Math.max(Math.round(n * 5.5), Math.round(cliff));
            boolean green = h <= 8 || noise(x, z, 4) > 0.42;
            String top = h > 5 && !green ? patch(x, z, "stone", "mossy_cobblestone", "andesite", "tuff")
                    : noise(x, z, 4) > 0.8 ? "podzol" : noise(x, z, 6) > 0.62 ? "moss_block" : "grass_block";
            earth(x, z, h, top, h > 5 ? "stone" : "dirt");
        }
        // the river: from the falls round the south of the temple and away west
        List<int[]> course = new ArrayList<>();
        for (int i = 0; i <= 120; i++) {
            double t = i / 120.0;
            double x = 26 - t * 66, z = -10 + Math.sin(t * Math.PI) * 42 - t * 6 + Math.sin(t * 9) * 2;
            course.add(new int[]{(int) x, (int) z});
        }
        for (int[] c : course) for (int dx = -3; dx <= 3; dx++) for (int dz = -3; dz <= 3; dz++) {
            int x = c[0] + dx, z = c[1] + dz;
            if (Math.abs(x) > HALF || Math.abs(z) > HALF || Math.hypot(dx, dz) > 3.2) continue;
            for (int k = 1; k <= 24; k++) clear(x, Y + k, z);
            earth(x, z, -2, patch(x, z, "gravel", "sand", "clay"), "dirt");
            put(x, Y - 1, z, "water");
            put(x, Y, z, "water");
        }
        // the falls: a channel in the top of the cliff, and the water coming down its face into the river's head
        for (int z = -14; z <= -9; z++) {
            int face = 24;
            while (face < HALF && gy(face, z) - Y < 9) face++;
            if (face >= HALF) continue;
            int top = gy(face, z);
            for (int x = face; x <= HALF; x++) {
                earth(x, z, Math.max(gy(x, z) - Y - 1, 0), patch(x, z, "gravel", "stone"), "stone");
                for (int k = 1; k <= 12; k++) clear(x, gy(x, z) + k, z);
                put(x, top, z, "water");
                put(x, top + 1, z, "air");
                clear(x, top + 1, z);
                for (int y = gy(x, z) + 1; y < top; y++) put(x, y, z, "stone");
            }
            for (int x = 24; x < face; x++) {
                for (int y = gy(x, z) + 1; y <= top && x == face - 1; y++) put(x, y, z, "water");
            }
        }
        temple(-4, -8);
        // the ruins: pillars standing and fallen, an arch, stone heads in the green
        for (int[] c : new int[][]{{-34, -18}, {-28, -30}, {14, -34}, {20, -22}, {-30, 4}, {4, 31}, {-14, 36}}) {
            int y = gy(c[0], c[1]);
            int h = 3 + r.nextInt(6);
            for (int k = 1; k <= h; k++) for (int w = 0; w <= (h > 5 ? 1 : 0); w++) put(c[0] + w, y + k, c[1], patch(c[0], c[1] + k, MOSSY));
            if (r.nextBoolean()) for (int k = 1; k <= 5; k++) put(c[0] + k + 1, y + 1, c[1] + 1, patch(c[0] + k, c[1], MOSSY));
        }
        ruinHead(-33, -9);
        ruinHead(16, 20);
        for (int k = -3; k <= 3; k++) {
            int y = gy(-22 + k, 34);
            for (int h = 1; h <= (Math.abs(k) == 3 ? 6 : 0); h++) put(-22 + k, y + h, 34, patch(k, h, MOSSY));
            put(-22 + k, y + 7, 34, patch(k, 7, MOSSY));
        }
        // the huts on stilts, tied to each other by rope bridges
        hut(26, 14, 8);
        hut(28, 32, 7);
        hut(-34, -34, 6);
        hut(10, -34, 7);
        rope(26, Y + 9, 18, 28, Y + 8, 27);
        // the trees: big ones with buttress roots first, then the understorey
        for (int t = 0; t < 260; t++) {
            int x = r.nextInt(77) - 38, z = r.nextInt(77) - 38;
            if (!plantable(x, z, 3) || gy(x, z) - Y > 15) continue;
            bigTree(x, gy(x, z), z);
        }
        for (int t = 0; t < 420; t++) {
            int x = r.nextInt(79) - 39, z = r.nextInt(79) - 39;
            if (!plantable(x, z, 1)) continue;
            int y = gy(x, z);
            switch (r.nextInt(6)) {
                case 0 -> smallTree(x, y, z);
                case 1, 2 -> blob(x + 0.5, y + 1.5, z + 0.5, 1.7, 1.3, 1.7, "jungle_leaves");
                case 3 -> {
                    int h = 5 + r.nextInt(6);
                    for (int k = 1; k <= h; k++) put(x, y + k, z, "bamboo[age=0,leaves=" + (k >= h - 1 ? "large" : "small") + ",stage=0]");
                }
                case 4 -> put(x, y + 1, z, "melon");
                default -> {
                    put(x, y + 1, z, "large_fern[half=lower]");
                    put(x, y + 2, z, "large_fern[half=upper]");
                }
            }
        }
        vines(-HALF, -HALF, HALF, HALF, 3);
        meadow(38);
        for (int x = -HALF; x <= HALF; x++) for (int z = -HALF; z <= HALF; z++) {
            int y = gy(x, z);
            BlockData b = plan.get(pack(x, y, z));
            if (b != null && b.getMaterial().name().matches("PODZOL|MOSS_BLOCK") && !has(x, y + 1, z) && r.nextInt(3) == 0) put(x, y + 1, z, pick("fern", "fern", "short_grass", "brown_mushroom"));
        }
    }

    /** The stepped temple: terraces of worn stone, a great stair up the south face, a shrine on top, a burial hall inside. */
    private void temple(int cx, int cz) {
        int half = 18, step = 3, tiers = 6, base = Y + 1;
        keep(cx - half - 2, cz - half - 2, cx + half + 2, cz + half + 2);
        for (int x = cx - half - 1; x <= cx + half + 1; x++) for (int z = cz - half - 1; z <= cz + half + 1; z++) for (int y = base; y <= base + 30; y++) clear(x, y, z);
        for (int x = cx - half - 1; x <= cx + half + 1; x++) for (int z = cz - half - 1; z <= cz + half + 1; z++) put(x, Y, z, patch(x, z, MOSSY));
        for (int t = 0; t < tiers; t++) {
            int size = half - t * step, y0 = base + t * 3;
            for (int x = cx - size; x <= cx + size; x++) for (int z = cz - size; z <= cz + size; z++) {
                boolean rim = Math.max(Math.abs(x - cx), Math.abs(z - cz)) >= size - 1;
                for (int y = y0; y <= y0 + 2; y++) {
                    if (rim) {
                        // the terrace's face: a dark band with a carved block now and then, a course of stone on top
                        boolean carve = y == y0 + 1 && Math.floorMod(x + z, 6) == 0;
                        put(x, y, z, carve ? "chiseled_stone_bricks" : patch(x, z + y, MOSSY));
                    } else if (y == y0 + 2) put(x, y, z, patch(x, z, "cracked_stone_bricks", "stone_bricks", "mossy_stone_bricks"));
                    else put(x, y, z, "stone");
                }
            }
        }
        int top = base + tiers * 3;
        // the great stair, nine wide, with cheeks
        for (int i = 0; i <= (half - (tiers - 1) * step) * 0 + tiers * 3 * 1; i++) {
            int y = base + i, z = cz + half + 1 - i;
            if (y >= top) break;
            for (int x = cx - 4; x <= cx + 4; x++) {
                put(x, y, z, Math.abs(x - cx) == 4 ? "stone_bricks" : "stone_brick_stairs[facing=north]");
                for (int k = 1; k <= 3; k++) if (Math.abs(x - cx) < 4) clear(x, y + k, z);
                for (int k = 1; k <= i + 1 && k <= 3; k++) if (!has(x, y - k, z)) put(x, y - k, z, "stone");
            }
            put(cx - 4, y + 1, z, patch(cx, z, MOSSY));
            put(cx + 4, y + 1, z, patch(cx, z, MOSSY));
        }
        // from the stair's top the last terraces are climbed in the middle
        for (int i = 0; i <= 18; i++) {
            int z = cz + half + 1 - i;
            for (int x = cx - 3; x <= cx + 3; x++) for (int y = base + i + 1; y <= top + 3; y++) if (z > cz + half - (tiers - 1) * step - 1) clear(x, y, z);
        }
        // the shrine on top: four thick piers, a heavy roof, a fire inside
        int size = half - (tiers - 1) * step - 1, sy = top;
        for (int x = cx - size + 1; x <= cx + size - 1; x++) for (int z = cz - size + 1; z <= cz + size - 1; z++) for (int y = sy; y <= sy + 6; y++) clear(x, y, z);
        for (int[] c : new int[][]{{-size + 1, -size + 1}, {size - 1, -size + 1}, {-size + 1, size - 1}, {size - 1, size - 1}}) for (int y = sy; y <= sy + 3; y++) put(cx + c[0], y, cz + c[1], patch(c[0], c[1] + y, MOSSY));
        box(cx - size, sy + 4, cz - size, cx + size, sy + 4, cz + size, "chiseled_stone_bricks");
        box(cx - size + 1, sy + 5, cz - size + 1, cx + size - 1, sy + 5, cz + size - 1, "mossy_stone_bricks");
        box(cx - 1, sy + 6, cz - 1, cx + 1, sy + 6, cz + 1, "stone_bricks");
        put(cx, sy + 7, cz, "gold_block");
        put(cx, sy - 1, cz, "netherrack");
        put(cx, sy, cz, "fire");
        // the hall inside the temple: a low passage from the foot of the stair's west side, torches, the gold
        int hy = base;
        for (int z = cz - 4; z <= cz + half + 2; z++) for (int x = cx - 8; x <= cx - 7; x++) for (int y = hy; y <= hy + 2; y++) clear(x, y, z);
        for (int x = cx - 8; x <= cx + 8; x++) for (int z = cz - 8; z <= cz; z++) for (int y = hy; y <= hy + 4; y++) clear(x, y, z);
        for (int x = cx - 8; x <= cx + 8; x += 4) for (int z = cz - 8; z <= cz; z += 8) for (int y = hy; y <= hy + 4; y++) put(x, y, z, "chiseled_stone_bricks");
        box(cx - 2, hy, cz - 6, cx + 2, hy, cz - 4, "gold_block");
        put(cx, hy + 1, cz - 5, "lantern[hanging=false]");
        for (int x = cx - 6; x <= cx + 6; x += 6) put(x, hy + 4, cz - 4, "lantern[hanging=true]");
        // a shaft from the hall up to the shrine
        for (int y = hy; y <= sy + 0; y++) {
            put(cx + 3, y, cz + 2, "ladder[facing=north]");
            put(cx + 3, y, cz + 1, "stone_bricks");
            clear(cx + 3, y + 1, cz + 2);
            put(cx + 3, y, cz + 2, "ladder[facing=north]");
        }
        for (int x = cx + 3; x >= cx - 7; x--) for (int y = hy; y <= hy + 2; y++) clear(x, y, cz + 2);
        put(cx + 3, hy, cz + 2, "ladder[facing=north]");
        put(cx + 3, hy + 1, cz + 2, "ladder[facing=north]");
        put(cx + 3, hy + 2, cz + 2, "ladder[facing=north]");
        // ruin: bits missing from the terraces, the green moving in
        for (int t = 0; t < 40; t++) {
            int x = cx - half + r.nextInt(half * 2 + 1), z = cz - half + r.nextInt(half * 2 + 1);
            if (Math.abs(x - cx) <= 5 && z > cz) continue;
            for (int y = base + 30; y >= base; y--) {
                if (!has(x, y, z)) continue;
                if (r.nextBoolean()) clear(x, y, z);
                else put(x, y + 1, z, "jungle_leaves[persistent=true]");
                break;
            }
        }
    }

    private void ruinHead(int x, int z) {
        int y = gy(x, z);
        box(x - 1, y + 1, z - 1, x + 1, y + 3, z + 1, "mossy_stone_bricks");
        put(x - 1, y + 2, z + 1, "chiseled_stone_bricks");
        put(x + 1, y + 2, z + 1, "chiseled_stone_bricks");
        put(x, y + 1, z + 1, "cracked_stone_bricks");
        box(x - 1, y + 4, z - 1, x + 1, y + 4, z + 1, "moss_block");
    }

    private void hut(int x, int z, int up) {
        int ground = gy(x, z), y = Math.max(ground, Y) + up;
        keep(x - 5, z - 5, x + 5, z + 5);
        for (int a = x - 5; a <= x + 5; a++) for (int b = z - 5; b <= z + 5; b++) for (int k = y - up; k <= y + 9; k++) if (Math.abs(a) <= HALF && Math.abs(b) <= HALF) clear(a, k, b);
        for (int[] c : new int[][]{{-3, -3}, {3, -3}, {-3, 3}, {3, 3}}) for (int k = Y; k < y; k++) put(x + c[0], k, z + c[1], "jungle_log");
        for (int a = x - 4; a <= x + 4; a++) for (int b = z - 4; b <= z + 4; b++) put(a, y, b, Math.max(Math.abs(a - x), Math.abs(b - z)) == 4 ? "spruce_slab[type=top]" : "spruce_planks");
        for (int a = x - 2; a <= x + 2; a++) for (int b = z - 2; b <= z + 2; b++) {
            if (Math.max(Math.abs(a - x), Math.abs(b - z)) != 2) continue;
            for (int k = y + 1; k <= y + 3; k++) put(a, k, b, k == y + 2 && Math.floorMod(a + b, 2) == 0 ? "bamboo_fence" : "bamboo_block");
        }
        fenceX(x - 4, x + 4, y + 1, z - 4, "bamboo_fence");
        fenceX(x - 4, x + 4, y + 1, z + 4, "bamboo_fence");
        fenceZ(x - 4, y + 1, z - 4, z + 4, "bamboo_fence");
        fenceZ(x + 4, y + 1, z - 4, z + 4, "bamboo_fence");
        clear(x, y + 1, z + 4);
        clear(x, y + 1, z + 2);
        clear(x, y + 2, z + 2);
        hip(x - 4, z - 4, x + 4, z + 4, y + 4, "spruce");
        for (int a = x - 1; a <= x + 1; a++) for (int b = z - 1; b <= z + 1; b++) clear(a, y + 3, b);
        // the ladder from the ground
        for (int k = Y; k < y; k++) put(x, k, z + 4, "jungle_log");
        for (int k = Y; k < y + 1; k++) put(x, k, z + 5, "ladder[facing=south]");
        put(x, y, z + 4, "spruce_planks");
    }

    private void bigTree(int x, int y, int z) {
        int h = 14 + r.nextInt(8);
        h = Math.min(h, Y + 34 - y);
        for (int k = 0; k < h; k++) for (int dx = 0; dx <= 1; dx++) for (int dz = 0; dz <= 1; dz++) put(x + dx, y + k + 1, z + dz, "jungle_log");
        // roots
        for (int[] o : new int[][]{{-1, 0}, {2, 1}, {0, -1}, {1, 2}}) for (int k = 1; k <= 1 + r.nextInt(3); k++) put(x + o[0], y + k, z + o[1], "jungle_log");
        // a broad crown, and a couple of boughs lower down
        double cx = x + 1, cz = z + 1, top = y + h + 1;
        blob(cx, top, cz, 6 + r.nextDouble() * 2, 3.2, 6 + r.nextDouble() * 2, "jungle_leaves");
        blob(cx + r.nextInt(5) - 2, top + 2, cz + r.nextInt(5) - 2, 4, 2, 4, "jungle_leaves");
        for (int i = 0; i < 2; i++) {
            int ky = y + h / 2 + r.nextInt(h / 3), dx = r.nextBoolean() ? 1 : -1, dz = r.nextBoolean() ? 1 : -1;
            for (int a = 1; a <= 3; a++) put(x + (dx > 0 ? 1 : 0) + dx * a, ky + a / 2, z + (dz > 0 ? 1 : 0), "jungle_log[axis=x]");
            blob(x + dx * 5 + 0.5, ky + 2.5, z + 0.5, 3, 1.8, 3, "jungle_leaves");
        }
    }

    private void smallTree(int x, int y, int z) {
        int h = 4 + r.nextInt(3);
        for (int k = 1; k <= h; k++) put(x, y + k, z, "jungle_log");
        blob(x + 0.5, y + h + 0.5, z + 0.5, 2.8, 2, 2.8, "jungle_leaves");
        put(x, y + h, z, "jungle_log");
    }
}
