package eu.theredline.core;

import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.block.data.BlockData;

import java.util.HashMap;
import java.util.Map;
import java.util.Random;

/**
 * The backdrops of the victory show, built once per show slot: a village, snowy mountains or a city round
 * the winner's stage. Coordinates are relative to the viewers' balcony (x, z = 0); the stage is 16 blocks
 * north of it; {@code g} is the height of the ground (the statue stands one block above it).
 */
final class VictoryScenes {
    static final String[] SCENES = {"village", "mountains", "city"};
    /** The stage's middle, north of the balcony. */
    static final int STAGE_Z = -16;

    private final World w;
    private final int bx, bz, g;
    private final Random r;
    private final Map<String, BlockData> cache = new HashMap<>();

    private VictoryScenes(World w, int bx, int bz, int g, long seed) {
        this.w = w;
        this.bx = bx;
        this.bz = bz;
        this.g = g;
        this.r = new Random(seed);
    }

    static void build(World w, int bx, int bz, int g, String scene, long seed) {
        VictoryScenes s = new VictoryScenes(w, bx, bz, g, seed);
        switch (scene) {
            case "mountains" -> s.mountains();
            case "city" -> s.city();
            default -> s.village();
        }
        s.stage(scene);
        s.balcony(scene);
    }

    private void set(int x, int y, int z, String block) {
        BlockData d = cache.computeIfAbsent(block, k -> Bukkit.createBlockData("minecraft:" + k));
        w.getBlockAt(bx + x, y, bz + z).setBlockData(d, false);
    }

    private void box(int x1, int y1, int z1, int x2, int y2, int z2, String block) {
        for (int x = Math.min(x1, x2); x <= Math.max(x1, x2); x++)
            for (int y = Math.min(y1, y2); y <= Math.max(y1, y2); y++)
                for (int z = Math.min(z1, z2); z <= Math.max(z1, z2); z++) set(x, y, z, block);
    }

    private boolean nearStage(int x, int z, int pad) {
        return Math.abs(x) <= 8 + pad && z >= STAGE_Z - 8 - pad && z <= 6 + pad;
    }

    // ---------------------------------------------------------------- shared

    /** The winner's podium: a round stage with a gold rim and steps, and a carpet to the balcony. */
    private void stage(String scene) {
        String floor = scene.equals("city") ? "polished_blackstone" : scene.equals("mountains") ? "polished_andesite" : "smooth_stone";
        for (int x = -7; x <= 7; x++) for (int z = -7; z <= 7; z++) {
            double d = Math.hypot(x, z);
            if (d > 7.4) continue;
            set(x, g, STAGE_Z + z, d > 6.4 ? "gold_block" : d < 2.5 ? "quartz_block" : floor);
            set(x, g - 1, STAGE_Z + z, "stone");
        }
        for (int z = STAGE_Z + 7; z <= -4; z++) for (int x = -1; x <= 1; x++) set(x, g, z, "red_wool");
        // two flag poles behind the stage
        for (int sx : new int[]{-8, 8}) {
            box(sx, g + 1, STAGE_Z - 5, sx, g + 11, STAGE_Z - 5, "spruce_fence");
            box(sx + (sx < 0 ? 1 : -1), g + 8, STAGE_Z - 5, sx + (sx < 0 ? 1 : -1), g + 11, STAGE_Z - 5, "red_wool");
            set(sx, g + 12, STAGE_Z - 5, "gold_block");
        }
    }

    /** The viewers' balcony: a wooden deck with railing posts and legs down to the ground. */
    private void balcony(String scene) {
        String deck = scene.equals("city") ? "dark_oak_planks" : "spruce_planks";
        for (int x = -5; x <= 5; x++) for (int z = -3; z <= 3; z++) for (int y = g + 1; y <= g + 2; y++) set(x, y, z, "air");
        for (int[] c : new int[][]{{-5, -3}, {5, -3}, {-5, 3}, {5, 3}}) box(c[0], g + 1, c[1], c[0], g + 1, c[1], "stripped_spruce_log");
    }

    private void ground(String top, String under, int x1, int z1, int x2, int z2) {
        for (int x = x1; x <= x2; x++) for (int z = z1; z <= z2; z++) {
            set(x, g, z, top);
            set(x, g - 1, z, under);
        }
    }

    private void oak(int x, int z) {
        int h = 4 + r.nextInt(2);
        box(x, g + 1, z, x, g + h, z, "oak_log");
        for (int dx = -2; dx <= 2; dx++) for (int dz = -2; dz <= 2; dz++) for (int dy = h - 1; dy <= h + 1; dy++) {
            if (Math.abs(dx) + Math.abs(dz) + Math.max(0, dy - h) * 2 > 3) continue;
            if (dx == 0 && dz == 0 && dy <= h) continue;
            set(x + dx, g + dy, z + dz, "oak_leaves[persistent=true]");
        }
        set(x, g + h + 2, z, "oak_leaves[persistent=true]");
    }

    private void spruce(int x, int z, int base) {
        int h = 6 + r.nextInt(5);
        box(x, base + 1, z, x, base + h, z, "spruce_log");
        for (int dy = 2; dy <= h + 1; dy++) {
            int rad = Math.max(0, (h + 1 - dy) / 2 - (dy % 2 == 0 ? 0 : 1));
            for (int dx = -rad; dx <= rad; dx++) for (int dz = -rad; dz <= rad; dz++)
                if (Math.abs(dx) + Math.abs(dz) <= rad + 1 && !(dx == 0 && dz == 0 && dy <= h))
                    set(x + dx, base + dy, z + dz, "spruce_leaves[persistent=true]");
        }
        set(x, base + h + 2, z, "spruce_leaves[persistent=true]");
    }

    // ---------------------------------------------------------------- the village

    private void village() {
        ground("grass_block", "dirt", -55, -105, 55, 12);
        // the path from the balcony, the village square round the stage
        for (int x = -2; x <= 2; x++) for (int z = STAGE_Z; z <= 10; z++) set(x, g, z, "dirt_path");
        for (int x = -11; x <= 11; x++) for (int z = -11; z <= 11; z++) if (Math.hypot(x, z) <= 11) set(x, g, STAGE_Z + z, (x + z) % 3 == 0 ? "mossy_cobblestone" : "cobblestone");
        // houses round the square, facing it
        int[][] houses = {{-24, -30, 7, 6}, {17, -34, 8, 7}, {-36, -12, 7, 7}, {28, -12, 7, 6}, {-12, -50, 8, 7}, {10, -54, 7, 7}, {-34, -52, 8, 6}, {34, -46, 7, 7}};
        String[] walls = {"oak_planks", "spruce_planks", "birch_planks", "stripped_oak_log[axis=y]"};
        String[] roofs = {"dark_oak_planks", "spruce_planks", "deepslate_tiles", "bricks"};
        for (int[] h : houses) house(h[0], h[1], h[2], h[3], walls[r.nextInt(walls.length)], roofs[r.nextInt(roofs.length)]);
        // a well
        int wx = -8, wz = -30;
        box(wx - 1, g + 1, wz - 1, wx + 1, g + 1, wz + 1, "cobblestone");
        set(wx, g + 1, wz, "water");
        for (int[] c : new int[][]{{-1, -1}, {1, -1}, {-1, 1}, {1, 1}}) box(wx + c[0], g + 2, wz + c[1], wx + c[0], g + 3, wz + c[1], "oak_fence");
        box(wx - 1, g + 4, wz - 1, wx + 1, g + 4, wz + 1, "oak_slab[type=bottom]");
        // a wheat field with a fence
        for (int x = 18; x <= 30; x++) for (int z = -26; z <= -18; z++) {
            boolean edge = x == 18 || x == 30 || z == -26 || z == -18;
            if (edge) set(x, g + 1, z, "oak_fence");
            else {
                set(x, g, z, x % 4 == 0 ? "water" : "farmland[moisture=7]");
                if (x % 4 != 0) set(x, g + 1, z, "wheat[age=7]");
            }
        }
        // trees, flowers, lanterns on posts
        for (int i = 0; i < 40; i++) {
            int x = r.nextInt(100) - 50, z = -r.nextInt(95) - 8;
            if (nearStage(x, z, 6) || Math.abs(x) < 4 || clear(x, z)) continue;
            oak(x, z);
        }
        String[] flowers = {"poppy", "dandelion", "cornflower", "oxeye_daisy", "azure_bluet", "allium"};
        for (int i = 0; i < 200; i++) {
            int x = r.nextInt(100) - 50, z = -r.nextInt(100) + 8;
            if (!nearStage(x, z, 2) && w.getBlockAt(bx + x, g + 1, bz + z).getType().isAir() && w.getBlockAt(bx + x, g, bz + z).getType().name().equals("GRASS_BLOCK"))
                set(x, g + 1, z, r.nextInt(3) == 0 ? "short_grass" : flowers[r.nextInt(flowers.length)]);
        }
        for (int[] l : new int[][]{{-4, -2}, {4, -2}, {-4, 6}, {4, 6}, {-12, STAGE_Z}, {12, STAGE_Z}}) {
            box(l[0], g + 1, l[1], l[0], g + 3, l[1], "oak_fence");
            set(l[0], g + 4, l[1], "lantern[hanging=false]");
        }
        // green hills far behind
        hills("grass_block", "dirt", "stone", null);
    }

    private boolean clear(int x, int z) {
        // somewhere a house or the field already stands
        return !w.getBlockAt(bx + x, g + 1, bz + z).getType().isAir() || !w.getBlockAt(bx + x, g + 3, bz + z).getType().isAir();
    }

    /** A cottage: cobblestone base, plank walls with log corners, windows, a door to the south, a roof in steps. */
    private void house(int x1, int z1, int wid, int dep, String wall, String roof) {
        int x2 = x1 + wid, z2 = z1 + dep, top = g + 4;
        box(x1, g, z1, x2, g, z2, "cobblestone");
        for (int x = x1; x <= x2; x++) for (int z = z1; z <= z2; z++) {
            boolean edge = x == x1 || x == x2 || z == z1 || z == z2;
            if (!edge) continue;
            boolean corner = (x == x1 || x == x2) && (z == z1 || z == z2);
            for (int y = g + 1; y <= top; y++) {
                String b = corner ? "oak_log" : y == g + 1 ? "cobblestone" : wall;
                boolean window = !corner && (y == g + 2 || y == g + 3) && ((x - x1) % 3 == 2 || (z - z1) % 3 == 2);
                if (window) b = "glass_pane";
                set(x, y, z, b);
            }
        }
        int door = (x1 + x2) / 2;
        set(door, g + 1, z2, "oak_door[half=lower,facing=south]");
        set(door, g + 2, z2, "oak_door[half=upper,facing=south]");
        set(door, g + 3, z2, wall);
        // the roof: layers stepping in, a ridge on top
        for (int k = 0; k <= Math.min(wid, dep) / 2 + 1; k++) {
            int ax = x1 - 1 + k, cx = x2 + 1 - k, az = z1 - 1 + k, cz = z2 + 1 - k;
            if (ax > cx || az > cz) break;
            for (int x = ax; x <= cx; x++) for (int z = az; z <= cz; z++)
                if (x == ax || x == cx || z == az || z == cz) set(x, top + 1 + k, z, roof);
        }
        set(x2 - 1, top + 2, z1 + 1, "bricks");
        set(x2 - 1, top + 3, z1 + 1, "bricks");
        set(x2 - 1, top + 4, z1 + 1, "campfire[lit=true]");
    }

    /** Rolling hills along the back (z -70 and further), up to a height that grows away from the stage. */
    private void hills(String top, String fill, String rock, String peak) {
        for (int x = -55; x <= 55; x++) for (int z = -105; z <= -64; z++) {
            double far = (-64 - z) / 41.0;
            int h = (int) Math.round((4 + 5 * Math.sin(x * 0.13 + 1.1) + 3 * Math.sin(x * 0.31 + z * 0.17)) * (0.5 + far) + 2);
            if (h <= 0) continue;
            for (int y = 1; y <= h; y++) set(x, g + y, z, y == h ? (peak != null && h > 16 ? peak : top) : y > h - 3 ? fill : rock);
        }
    }

    // ---------------------------------------------------------------- the mountains

    private void mountains() {
        ground("snow_block", "dirt", -55, -105, 55, 12);
        for (int i = 0; i < 400; i++) {
            int x = r.nextInt(110) - 55, z = -r.nextInt(110) + 10;
            if (!nearStage(x, z, 0)) set(x, g, z, r.nextBoolean() ? "grass_block[snowy=true]" : "powder_snow");
        }
        for (int x = -2; x <= 2; x++) for (int z = STAGE_Z; z <= 10; z++) set(x, g, z, "packed_ice");
        // the peaks: a few cones whose snow starts high up
        double[][] peaks = {{-30, -78, 46, 22}, {8, -92, 58, 26}, {38, -74, 40, 20}, {-50, -60, 30, 16}, {52, -96, 36, 20}};
        for (int x = -55; x <= 55; x++) for (int z = -105; z <= -30; z++) {
            double h = 0;
            for (double[] p : peaks) {
                double d = Math.hypot(x - p[0], z - p[1]);
                h = Math.max(h, p[2] * (1 - d / p[3]) + Math.sin(x * 0.7 + z * 0.4) * 1.5);
            }
            int top = (int) Math.round(h);
            for (int y = 1; y <= top; y++) {
                String b = y >= top - 1 && top > 14 ? "snow_block" : y == top ? "grass_block[snowy=true]" : r.nextInt(6) == 0 ? "andesite" : "stone";
                if (y < top - 1 && top > 26 && y > 22) b = r.nextInt(3) == 0 ? "packed_ice" : "snow_block";
                set(x, g + y, z, b);
            }
            if (top >= 1 && top <= 9 && r.nextInt(14) == 0) spruce(x, z, g + top);
        }
        // a frozen lake and a camp
        for (int x = -12; x <= 12; x++) for (int z = -12; z <= 12; z++) if (Math.hypot(x, z) <= 7.5) set(22 + x, g, -30 + z, Math.hypot(x, z) > 6.6 ? "snow_block" : "ice");
        set(-14, g + 1, -8, "campfire[lit=true]");
        for (int[] l : new int[][]{{-16, -8}, {-12, -8}, {-14, -10}}) set(l[0], g + 1, l[1], "spruce_log[axis=x]");
        for (int i = 0; i < 30; i++) {
            int x = r.nextInt(100) - 50, z = -r.nextInt(25) - 8;
            if (!nearStage(x, z, 5) && Math.abs(x - 22) > 9) spruce(x, z, g);
        }
    }

    // ---------------------------------------------------------------- the city

    private void city() {
        ground("gray_concrete", "stone", -55, -105, 55, 12);
        // the boulevard behind the stage and a crossing street
        for (int x = -55; x <= 55; x++) for (int z = -33; z <= -27; z++) set(x, g, z, z == -30 && Math.floorMod(x, 6) < 3 ? "yellow_concrete" : "black_concrete");
        for (int x = -55; x <= 55; x++) for (int z : new int[]{-34, -26}) set(x, g, z, "smooth_stone");
        for (int z = -105; z <= -34; z++) for (int x = 12; x <= 16; x++) set(x, g, z, x == 14 && Math.floorMod(z, 6) < 3 ? "yellow_concrete" : "black_concrete");
        for (int x = -2; x <= 2; x++) for (int z = STAGE_Z; z <= 10; z++) set(x, g, z, "smooth_stone");
        // skyscrapers along the back, shops at the sides
        String[] fac = {"light_gray_concrete", "gray_concrete", "white_concrete", "cyan_terracotta", "black_concrete", "light_blue_terracotta"};
        int x = -54;
        while (x < 54) {
            int wid = 9 + r.nextInt(6);
            if (x <= 16 && x + wid >= 12) {
                x = 18;
                continue;
            }
            tower(x, -40 - r.nextInt(6), wid, 9 + r.nextInt(5), 22 + r.nextInt(40), fac[r.nextInt(fac.length)]);
            x += wid + 3;
        }
        x = -54;
        while (x < 54) {
            int wid = 8 + r.nextInt(5);
            if (!(x <= 16 && x + wid >= 12)) tower(x, -80 - r.nextInt(8), wid, 9, 40 + r.nextInt(35), fac[r.nextInt(fac.length)]);
            x += wid + 4;
        }
        for (int side : new int[]{-1, 1}) for (int z = -22; z <= 2; z += 11) {
            int x1 = side < 0 ? -40 : 28;
            tower(x1, z, 12, 8, 8 + r.nextInt(8), fac[r.nextInt(fac.length)]);
        }
        // street lamps along the boulevard
        for (int lx = -50; lx <= 50; lx += 10) for (int z : new int[]{-35, -25}) {
            box(lx, g + 1, z, lx, g + 4, z, "iron_bars");
            set(lx, g + 5, z, "sea_lantern");
        }
    }

    /** A tower: a hollow shell of facade with window columns (some lit), a roof with a rim. */
    private void tower(int x1, int z1, int wid, int dep, int h, String facade) {
        int x2 = x1 + wid, z2 = z1 + dep;
        for (int x = x1; x <= x2; x++) for (int z = z1; z <= z2; z++) {
            boolean edge = x == x1 || x == x2 || z == z1 || z == z2;
            if (!edge) continue;
            boolean corner = (x == x1 || x == x2) && (z == z1 || z == z2);
            int along = x == x1 || x == x2 ? z - z1 : x - x1;
            for (int y = g + 1; y <= g + h; y++) {
                String b = facade;
                if (!corner && along % 2 == 1 && (y - g) % 4 != 0)
                    b = r.nextInt(5) == 0 ? "ochre_froglight" : r.nextInt(3) == 0 ? "light_blue_stained_glass" : "gray_stained_glass";
                set(x, y, z, b);
            }
        }
        box(x1, g + h + 1, z1, x2, g + h + 1, z2, "smooth_stone_slab[type=bottom]");
        if (r.nextBoolean()) {
            box((x1 + x2) / 2, g + h + 1, (z1 + z2) / 2, (x1 + x2) / 2, g + h + 6, (z1 + z2) / 2, "lightning_rod");
            set((x1 + x2) / 2, g + h + 7, (z1 + z2) / 2, "redstone_lamp[lit=true]");
        }
    }
}
