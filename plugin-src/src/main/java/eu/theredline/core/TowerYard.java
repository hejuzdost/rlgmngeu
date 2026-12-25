package eu.theredline.core;

import org.bukkit.Material;
import org.bukkit.block.data.BlockData;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

/**
 * The blocks of the tower's spawn: one walled yard at the foot of the tower, the same on both sides, everything to be
 * seen from where one arrives. A straight stone way leads from the gatehouse (south) to the tower's gate (north);
 * halfway it crosses the way from the smithy (west) to the hall of records (east). The corners are for living: the
 * camp and the training ground in front, the pond and the stand of the day's best by the tower.
 * <p>
 * Coordinates here are the spawn's own: 0, 0 is where the ways nearly cross, y counts from the ground ({@link #Y}).
 */
final class TowerYard {
    private TowerYard() {}

    static final int Y = 100, OX = 0, OZ = -3000;
    static final int TX = OX, TZ = OZ - 28, TR_OUT = 14, TR_IN = 12, TIER = 26, TOWER_TOP = Y + TIER * 5;
    /** The wall: x of both sides, z of the north and the south one. The two houses: middle, first and last x, half width. */
    private static final int WALL = 25, NORTH = -14, SOUTH = 22, HZ = 2, H1 = 15, H2 = 23, HALF = 6;
    /** The stand of the day's best three: x, z, height. */
    static final int[][] STAND = {{11, -8, 2}, {9, -8, 1}, {13, -8, 1}};

    static Map<Long, BlockData> draw() {
        Map<Long, BlockData> b = new LinkedHashMap<>();
        Random r = new Random(11);
        island(b, r);
        tower(b, r);
        ground(b, r);
        walls(b);
        gatehouse(b);
        house(b, -1);
        house(b, 1);
        smithy(b);
        records(b);
        corners(b, r);
        trees(b, r);
        return b;
    }

    private static void put(Map<Long, BlockData> b, int x, int y, int z, Material m) {
        b.put(TowerBuild.key(OX + x, y, OZ + z), m.createBlockData());
    }

    private static void put(Map<Long, BlockData> b, int x, int y, int z, String data) {
        b.put(TowerBuild.key(OX + x, y, OZ + z), TowerBuild.bd(data));
    }

    private static boolean has(Map<Long, BlockData> b, int x, int y, int z) {
        BlockData d = b.get(TowerBuild.key(OX + x, y, OZ + z));
        return d != null && !d.getMaterial().isAir();
    }

    private static Material at(Map<Long, BlockData> b, int x, int y, int z) {
        BlockData d = b.get(TowerBuild.key(OX + x, y, OZ + z));
        return d == null ? Material.AIR : d.getMaterial();
    }

    private static double noise(long seed, double x, double z) {
        int x0 = (int) Math.floor(x), z0 = (int) Math.floor(z);
        double fx = x - x0, fz = z - z0;
        fx = fx * fx * (3 - 2 * fx);
        fz = fz * fz * (3 - 2 * fz);
        double a = h(seed, x0, z0), bb = h(seed, x0 + 1, z0), c = h(seed, x0, z0 + 1), d = h(seed, x0 + 1, z0 + 1);
        double top = a + (bb - a) * fx, bot = c + (d - c) * fx;
        return top + (bot - top) * fz;
    }

    private static double h(long seed, int x, int z) {
        long v = seed ^ x * 0x9E3779B97F4A7C15L ^ z * 0xC2B2AE3D27D4EB4FL;
        v ^= v >>> 31;
        v *= 0xBF58476D1CE4E5B9L;
        v ^= v >>> 29;
        return (v >>> 11) / (double) (1L << 53);
    }

    private static String side(int s, boolean out) {
        return (s > 0) == out ? "east" : "west";
    }

    /** Grass on rock, wide enough for the yard, the tower and a rim of forest. */
    private static void island(Map<Long, BlockData> b, Random r) {
        for (int x = -46; x <= 46; x++)
            for (int z = -56; z <= 40; z++) {
                double dx = x / 38.0, dz = (z + 8) / 42.0, d = Math.pow(Math.pow(Math.abs(dx), 2.6) + Math.pow(Math.abs(dz), 2.6), 1 / 2.6);
                double a = Math.atan2(dz, dx), edge = 1 + (noise(5, Math.cos(a) * 3 + 10, Math.sin(a) * 3 + 10) - 0.5) * 0.14;
                if (d > edge) continue;
                double in = (edge - d) * 38, n = noise(9, x / 7.0, z / 7.0);
                put(b, x, Y, z, n > 0.78 ? Material.MOSS_BLOCK : n < 0.14 ? Material.PODZOL : in < 1.5 && r.nextBoolean() ? Material.COARSE_DIRT : Material.GRASS_BLOCK);
                int depth = (int) Math.round(Math.min(20, in * 0.9 + 2 + noise(13, x / 4.0, z / 4.0) * 5));
                for (int y = 1; y <= depth; y++)
                    put(b, x, Y - y, z, y <= 2 ? Material.DIRT : y > depth - 3 ? Material.DEEPSLATE : noise(23, x / 5.0, (z + y * 2) / 5.0) > 0.7 ? Material.ANDESITE : Material.STONE);
                if (r.nextInt(14) == 0) put(b, x, Y - depth - 1, z, "hanging_roots");
                boolean outside = Math.abs(x) > WALL + 1 || z > SOUTH + 1 || z < NORTH - 1;
                if (outside && Math.hypot(x, z + 28) > TR_OUT + 4 && r.nextInt(5) == 0) put(b, x, Y + 1, z, r.nextInt(4) == 0 ? "fern" : r.nextInt(6) == 0 ? "bush" : "short_grass");
            }
        int[][] rocks = {{-52, -14, 4}, {52, -26, -3}, {50, 24, 6}, {-50, 28, -5}, {-38, -60, 9}, {40, -62, 12}};
        for (int[] k : rocks) rock(b, r, k[0], Y + k[2], k[1], 3 + r.nextInt(3), k[0] < 0);
    }

    /** The lawn, the two ways, the round where they meet and the paved fronts of the houses. */
    private static void ground(Map<Long, BlockData> b, Random r) {
        for (int x = -WALL; x <= WALL; x++)
            for (int z = NORTH; z <= SOUTH; z++) {
                if (Math.hypot(x, z + 28) <= TR_OUT + 0.5) continue;
                double c = Math.hypot(x, z - HZ);
                boolean way = Math.abs(x) <= 3 && z >= NORTH + 1, cross = Math.abs(z - HZ) <= 2 && Math.abs(x) <= H1;
                boolean front = z <= NORTH + 3 && Math.abs(x) <= 7;
                if (c <= 7.4) put(b, x, Y, z, c > 6.4 ? "polished_deepslate" : c > 4.4 ? "stone_bricks" : c > 3.4 ? "polished_andesite" : c > 1.5 ? "red_terracotta" : "polished_deepslate");
                else if (way) put(b, x, Y, z, Math.abs(x) == 3 ? "polished_deepslate" : x == 0 ? "polished_andesite" : "stone_bricks");
                else if (cross) put(b, x, Y, z, Math.abs(z - HZ) == 2 ? "polished_deepslate" : "stone_bricks");
                else if (front) put(b, x, Y, z, "stone_bricks");
                else {
                    put(b, x, Y, z, Material.GRASS_BLOCK);
                    if (noise(21, x / 3.0, z / 3.0) > 0.6 && r.nextInt(3) == 0) put(b, x, Y + 1, z, r.nextInt(3) > 0 ? "short_grass" : r.nextBoolean() ? "poppy" : "oxeye_daisy");
                    else b.remove(TowerBuild.key(OX + x, Y + 1, OZ + z));
                }
            }
        // lamps along the way, always in pairs
        for (int z : new int[]{17, 9, -5, -11}) for (int s = -1; s <= 1; s += 2) lamp(b, 5 * s, z, side(s, false));
        // benches round the middle, looking in
        for (int sx = -1; sx <= 1; sx += 2) for (int sz = -1; sz <= 1; sz += 2)
            for (int i = 0; i < 2; i++) put(b, (6 + i) * sx, Y + 1, HZ + 7 * sz, "spruce_stairs[facing=" + (sz > 0 ? "south" : "north") + "]");
    }

    /** One column of the yard's wall. */
    private static void wall(Map<Long, BlockData> b, int x, int z, int along) {
        put(b, x, Y, z, "stone_bricks");
        put(b, x, Y + 1, z, "deepslate_bricks");
        for (int y = 2; y <= 4; y++) put(b, x, Y + y, z, y == 4 ? "polished_andesite" : "stone_bricks");
        if (Math.floorMod(along, 2) == 0) put(b, x, Y + 5, z, "stone_brick_wall");
    }

    private static void walls(Map<Long, BlockData> b) {
        for (int s = -1; s <= 1; s += 2) {
            for (int z = NORTH; z <= SOUTH; z++) {
                wall(b, WALL * s, z, z);
                // a pilaster now and then
                if (Math.floorMod(z - HZ, 6) == 3) for (int y = 1; y <= 5; y++) put(b, (WALL - 1) * s, Y + y, z, y == 5 ? "stone_brick_slab[type=bottom]" : "deepslate_bricks");
            }
            for (int x = 0; x <= WALL; x++) {
                if (x >= 5) wall(b, x * s, NORTH, x);
                if (x >= 6) wall(b, x * s, SOUTH, x);
            }
            for (int x : new int[]{12, 18}) {
                put(b, x * s, Y + 3, SOUTH - 1, "red_wall_banner[facing=north]");
                put(b, x * s, Y + 3, NORTH + 1, "red_wall_banner[facing=south]");
            }
            turret(b, WALL * s, SOUTH);
            turret(b, WALL * s, NORTH);
        }
    }

    /** A round turret with a slate roof like the tower's. */
    private static void turret(Map<Long, BlockData> b, int cx, int cz) {
        for (int dx = -4; dx <= 4; dx++) for (int dz = -4; dz <= 4; dz++) {
            double d = Math.hypot(dx, dz);
            if (d <= 3.4) for (int y = 0; y <= 8; y++) {
                boolean slit = (dx == 0 || dz == 0) && (y == 5 || y == 6) && d > 2.5;
                put(b, cx + dx, Y + y, cz + dz, slit ? "glass" : y <= 1 ? "deepslate_bricks" : y == 8 ? "polished_andesite" : "stone_bricks");
                if (slit) put(b, cx + dx - Integer.signum(dx), Y + y, cz + dz - Integer.signum(dz), "shroomlight");
            }
            for (int k = 0; k <= 5; k++) if (d <= 4.2 - k * 0.8) put(b, cx + dx, Y + 9 + k, cz + dz, "deepslate_tiles");
        }
        put(b, cx, Y + 15, cz, "lightning_rod[facing=up]");
    }

    /** South: where one comes from - an arch with the portcullis down, so there is only one way to look. */
    private static void gatehouse(Map<Long, BlockData> b) {
        for (int x = -6; x <= 6; x++) for (int z = SOUTH - 1; z <= SOUTH + 1; z++) {
            int ax = Math.abs(x);
            for (int y = 0; y <= 8; y++) {
                boolean hole = ax <= 2 && y >= 1 && y <= (ax == 2 ? 4 : 5);
                if (hole) put(b, x, Y + y, z, z == SOUTH ? "iron_bars[east=true,west=true]" : "air");
                else put(b, x, Y + y, z, ax >= 5 || y <= 1 && y > 0 ? "deepslate_bricks" : y == 7 ? "polished_andesite" : "stone_bricks");
            }
            if (z != SOUTH && ax % 2 == 0) put(b, x, Y + 9, z, "stone_brick_wall");
        }
        for (int s = -1; s <= 1; s += 2) {
            put(b, 4 * s, Y + 5, SOUTH - 2, "red_wall_banner[facing=north]");
            put(b, 6 * s, Y + 9, SOUTH, "deepslate_bricks");
            put(b, 6 * s, Y + 10, SOUTH, "lantern[hanging=false]");
        }
    }

    /**
     * A house on one side of the yard: stone below, a timber frame, open to the yard, its gable (with the sign of what
     * is sold inside) looking at whoever comes.
     */
    private static void house(Map<Long, BlockData> b, int s) {
        for (int u = H1; u <= H2; u++) for (int dz = -HALF; dz <= HALF; dz++) {
            int x = u * s, z = HZ + dz, az = Math.abs(dz);
            boolean front = u == H1, back = u == H2, flank = az == HALF;
            put(b, x, Y, z, front || back || flank ? "polished_deepslate" : "spruce_planks");
            for (int y = 1; y <= 6; y++) put(b, x, Y + y, z, Material.AIR);
            boolean post = flank && (front || back || u == (H1 + H2) / 2) || front && az == 3;
            if (post) for (int y = 1; y <= 5; y++) put(b, x, Y + y, z, y == 1 ? "deepslate_bricks" : "stripped_spruce_log[axis=y]");
            else if (back || flank) for (int y = 1; y <= 5; y++) put(b, x, Y + y, z, y <= 2 ? "stone_bricks" : "spruce_planks");
            // the beams, braces under them
            if (front || back) put(b, x, Y + 6, z, "stripped_spruce_log[axis=z]");
            else if (flank) put(b, x, Y + 6, z, "stripped_spruce_log[axis=x]");
        }
        for (int z : new int[]{HZ - 4, HZ - 2, HZ + 2, HZ + 4}) put(b, H1 * s, Y + 5, z, "spruce_stairs[half=top,facing=" + (z == HZ - 4 || z == HZ + 2 ? "south" : "north") + "]");
        // windows in the flanks
        for (int dz : new int[]{-HALF, HALF}) for (int u : new int[]{H1 + 2, H2 - 2}) {
            put(b, u * s, Y + 3, HZ + dz, "glass_pane[east=true,west=true]");
            put(b, u * s, Y + 4, HZ + dz, "glass_pane[east=true,west=true]");
        }
        // the roof: slate like the tower's, both gables of planks
        for (int u = H1 - 1; u <= H2 + 1; u++) {
            for (int k = 0; k <= HALF; k++) {
                put(b, u * s, Y + 6 + k, HZ - HALF - 1 + k, "deepslate_tile_stairs[facing=south]");
                put(b, u * s, Y + 6 + k, HZ + HALF + 1 - k, "deepslate_tile_stairs[facing=north]");
                if (u == H1 || u == H2) for (int dz = -(HALF - k); dz <= HALF - k; dz++) if (k > 0) put(b, u * s, Y + 6 + k, HZ + dz, dz == 0 ? "stripped_spruce_log[axis=y]" : "spruce_planks");
            }
            put(b, u * s, Y + 7 + HALF, HZ, "deepslate_tile_slab[type=bottom]");
        }
        // light: two lanterns under a tie beam, two by the front
        for (int dz = -HALF + 1; dz < HALF; dz++) put(b, 19 * s, Y + 6, HZ + dz, "stripped_spruce_log[axis=z]");
        for (int dz : new int[]{-3, 3}) {
            put(b, 19 * s, Y + 5, HZ + dz, "lantern[hanging=true]");
            put(b, (H1 - 1) * s, Y + 5, HZ + dz, "stripped_spruce_log[axis=x]");
            put(b, (H1 - 1) * s, Y + 4, HZ + dz, "lantern[hanging=true]");
        }
    }

    /** What makes the west house a smithy: the hearth with its chimney, anvils, tools, coal. */
    private static void smithy(Map<Long, BlockData> b) {
        int back = -H2 + 1;
        for (int dz = -1; dz <= 1; dz++) for (int y = 1; y <= 5; y++) put(b, back, Y + y, HZ + dz, y == 1 || y >= 4 || dz != 0 ? "bricks" : "air");
        put(b, back, Y + 2, HZ, "campfire[lit=true]");
        put(b, back, Y + 1, HZ, "magma_block");
        // (up through the back slope of the roof)
        for (int y = 6; y <= 15; y++) put(b, back, Y + y, HZ, y == 15 ? "campfire[lit=true,signal_fire=true]" : "bricks");
        put(b, back, Y + 1, HZ - 2, "blast_furnace[facing=east,lit=true]");
        put(b, back, Y + 1, HZ + 2, "blast_furnace[facing=east,lit=true]");
        put(b, back, Y + 1, HZ - 4, "coal_block");
        put(b, back, Y + 1, HZ - 5, "coal_block");
        put(b, back, Y + 2, HZ - 5, "coal_block");
        put(b, back, Y + 1, HZ + 4, "water_cauldron[level=3]");
        put(b, back, Y + 1, HZ + 5, "barrel[facing=up]");
        put(b, -19, Y + 1, HZ - 2, "anvil[facing=east]");
        put(b, -19, Y + 1, HZ + 2, "anvil[facing=east]");
        put(b, -18, Y + 1, HZ - 5, "smithing_table");
        put(b, -17, Y + 1, HZ - 5, "grindstone[face=floor,facing=south]");
        put(b, -18, Y + 1, HZ + 5, "stonecutter[facing=north]");
        put(b, -17, Y + 1, HZ + 5, "barrel[facing=up]");
        for (int z = HZ - 1; z <= HZ + 1; z++) put(b, back + 1, Y, z, "polished_deepslate");
    }

    /** What makes the east house the hall of records: books along the flanks, the three boards on a dark back wall. */
    private static void records(Map<Long, BlockData> b) {
        int back = H2 - 1;
        for (int dz = -HALF + 1; dz < HALF; dz++) {
            for (int y = 1; y <= 5; y++) put(b, back, Y + y, HZ + dz, "dark_oak_planks");
            put(b, back - 1, Y, HZ + dz, "polished_deepslate");
        }
        for (int dz : new int[]{-HALF + 1, HALF - 1}) for (int u = H1 + 2; u < back; u++) {
            if (u == H2 - 2 || u == H1 + 2) continue;
            for (int y = 1; y <= 2; y++) put(b, u, Y + y, HZ + dz, "bookshelf");
            put(b, u, Y + 3, HZ + dz, u % 2 == 0 ? "candle[candles=3,lit=true]" : "air");
        }
        put(b, H1 + 2, Y + 1, HZ - HALF + 1, "lectern[facing=south]");
        put(b, H1 + 2, Y + 1, HZ + HALF - 1, "lectern[facing=north]");
        for (int x = H1 + 1; x <= back - 1; x++) for (int dz = -1; dz <= 1; dz++) put(b, x, Y + 1, HZ + dz, "red_carpet");
    }

    /** The four corners: camp and training ground in front, the pond and the day's best by the tower. */
    private static void corners(Map<Long, BlockData> b, Random r) {
        // south-west: two tents looking at a fire, logs to sit on
        int fx = -14, fz = 15;
        disc(b, fx, fz, 3.2, "coarse_dirt");
        put(b, fx, Y + 1, fz, "campfire[lit=true]");
        put(b, fx - 2, Y + 1, fz + 1, "spruce_log[axis=z]");
        put(b, fx - 2, Y + 1, fz, "spruce_log[axis=z]");
        put(b, fx, Y + 1, fz - 2, "spruce_log[axis=x]");
        put(b, fx + 1, Y + 1, fz - 2, "spruce_log[axis=x]");
        tent(b, -20, 15, "white_wool");
        put(b, -20, Y + 1, 19, "barrel[facing=up]");
        put(b, -19, Y + 1, 19, "hay_block");
        // south-east: the training ground - sand, a fence, dummies (models) on posts
        for (int x = 10; x <= 21; x++) for (int z = 12; z <= 19; z++) {
            boolean rim = x == 10 || x == 21 || z == 12 || z == 19;
            put(b, x, Y, z, rim ? "stripped_spruce_log[axis=" + (z == 12 || z == 19 ? "x" : "z") + "]" : "packed_mud");
            b.remove(TowerBuild.key(OX + x, Y + 1, OZ + z));
            if (rim && !(x == 10 && z >= 14 && z <= 17)) put(b, x, Y + 1, z, fence(x == 10 || x == 21, z == 12 || z == 19, x == 10, z == 12, x == 10 && (z == 13 || z == 18)));
        }
        for (int[] d : DUMMIES) for (int y = 1; y <= 2; y++) put(b, d[0], Y + y, d[1], Material.BARRIER);
        // north-west: a pond under a tree
        for (int x = -22; x <= -8; x++) for (int z = -13; z <= -5; z++) {
            double d = Math.hypot((x + 14) / 1.5, z + 9);
            if (d > 3.5) continue;
            b.remove(TowerBuild.key(OX + x, Y + 1, OZ + z));
            put(b, x, Y, z, d > 2.7 ? "stone_bricks" : "water");
            if (d <= 2.7) {
                put(b, x, Y - 1, z, "clay");
                if (r.nextInt(6) == 0) put(b, x, Y + 1, z, "lily_pad");
            }
        }
        oak(b, new Random(4), -20, Y, -10);
        // north-east: the stand of the day's best
        for (int x = 7; x <= 15; x++) for (int z = -10; z <= -6; z++) {
            put(b, x, Y, z, x == 7 || x == 15 || z == -10 || z == -6 ? "polished_deepslate" : "stone_bricks");
            b.remove(TowerBuild.key(OX + x, Y + 1, OZ + z));
        }
        for (int[] p : STAND) for (int x = p[0] - (p[2] > 1 ? 0 : 1); x <= p[0] + (p[2] > 1 ? 0 : 1); x++) for (int y = 1; y <= p[2]; y++) put(b, x, Y + y, p[1], y == p[2] ? "polished_andesite" : "chiseled_stone_bricks");
        for (int x : new int[]{8, 14}) {
            put(b, x, Y + 1, -10, "stone_brick_wall");
            put(b, x, Y + 2, -10, "lantern[hanging=false]");
        }
        oak(b, new Random(9), 20, Y, -9);
    }

    /** The models of the yard (its own coordinates, y from the ground). */
    static List<TowerProps.Prop> props() {
        List<TowerProps.Prop> l = new ArrayList<>();
        // the sign of each place: over its people and big on the house
        l.add(TowerProps.Prop.spin("tw_swords", -4.5, 5, -9.5, 1.1f, 2, 0.1));
        l.add(TowerProps.Prop.spin("tw_hammer", -12.5, 5.1, 2.5, 1.2f, 2, 0.1));
        l.add(TowerProps.Prop.spin("tw_book", 13.5, 5, 2.5, 1.3f, 2, 0.1));
        l.add(TowerProps.Prop.spin("tw_question", 3.9, 4.8, 10.5, 0.9f, 2, 0.1));
        l.add(TowerProps.Prop.still("tw_hammer", -13.6, 9, 2.5, -90, 3f));
        l.add(TowerProps.Prop.still("tw_crown", 14.6, 9, 2.5, 90, 3f));
        l.add(TowerProps.Prop.still("tw_swords", 0.5, 11, -11.6, 0, 3.4f));
        l.add(new TowerProps.Prop("tw_gatering", 0.5, 4.2, -14.4, 0, 3.6f, TowerProps.Motion.ROLL, 1, 0));
        // the smithy, the hall, the training ground
        l.add(TowerProps.Prop.floor("tw_rack", -20.5, 1, 7.5, 180, 1.1f));
        l.add(TowerProps.Prop.floor("tw_crucible", -20.5, 1, -2.5, 0, 1.1f));
        l.add(TowerProps.Prop.floor("tw_globe", 17.5, 1, 5.5, 90, 1.1f));
        l.add(TowerProps.Prop.floor("tw_candelabra", 17.5, 1, -0.5, 90, 1.1f));
        for (int[] d : DUMMIES) l.add(TowerProps.Prop.floor("tw_dummy", d[0] + 0.5, 1, d[1] + 0.5, 0, 1.15f));
        l.add(TowerProps.Prop.floor("tw_chest_basic_shut", -18.5, 1, 14.5, -90, 0.9f));
        return l;
    }


    /** Where the training dummies stand (x, z). */
    static final int[][] DUMMIES = {{14, 14}, {18, 14}, {18, 17}};

    private static String fence(boolean ns, boolean ew, boolean west, boolean north, boolean end) {
        boolean corner = ns && ew;
        boolean n = ns && (!corner || !north) , s = ns && (!corner || north), e = ew && (!corner || west), w = ew && (!corner || !west);
        return "spruce_fence[north=" + n + ",south=" + s + ",east=" + e + ",west=" + w + "]";
    }

    private static void disc(Map<Long, BlockData> b, int cx, int cz, double rad, String m) {
        for (int x = (int) (cx - rad); x <= cx + rad; x++) for (int z = (int) (cz - rad); z <= cz + rad; z++)
            if (Math.hypot(x - cx, z - cz) <= rad) {
                put(b, x, Y, z, m);
                b.remove(TowerBuild.key(OX + x, Y + 1, OZ + z));
            }
    }

    /** A tent open to the east. */
    private static void tent(Map<Long, BlockData> b, int cx, int cz, String wool) {
        for (int x = cx - 2; x <= cx + 2; x++) {
            for (int k = 0; k <= 2; k++) {
                put(b, x, Y + 1 + k, cz - 2 + k, k == 2 ? "red_wool" : wool);
                put(b, x, Y + 1 + k, cz + 2 - k, k == 2 ? "red_wool" : wool);
            }
            for (int z = cz - 1; z <= cz + 1; z++) {
                put(b, x, Y + 1, z, x == cx - 2 ? wool : "air");
                if (z == cz) put(b, x, Y + 2, z, x == cx - 2 ? wool : "air");
            }
        }
        put(b, cx - 1, Y + 1, cz + 1, "red_carpet");
        put(b, cx, Y + 1, cz + 1, "red_carpet");
        put(b, cx - 1, Y + 1, cz - 1, "barrel[facing=up]");
        put(b, cx, Y + 2, cz, "lantern[hanging=true]");
    }

    /** A rim of forest outside the wall. */
    private static void trees(Map<Long, BlockData> b, Random r) {
        int[][] at = {{-31, 18}, {31, 17}, {-32, 4}, {32, 3}, {-31, -9}, {31, -10}, {-26, -24}, {26, -23}, {-24, -34}, {24, -35}, {-15, -42}, {16, -42}, {-18, 28}, {19, 28}, {-9, 29}, {9, 29}, {-27, 27}, {27, 26}, {-34, -20}, {34, -21}};
        for (int[] t : at) {
            boolean ground = true;
            for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) ground &= has(b, t[0] + dx, Y, t[1] + dz);
            if (ground) spruce(b, r, t[0], Y, t[1], 8 + r.nextInt(5));
        }
    }

    /** A lamp post: a spruce post with a lantern hanging off an arm. */
    private static void lamp(Map<Long, BlockData> b, int x, int z, String arm) {
        put(b, x, Y + 1, z, "cobblestone_wall");
        for (int y = 2; y <= 3; y++) put(b, x, Y + y, z, "spruce_fence");
        put(b, x, Y + 4, z, "stripped_spruce_log[axis=y]");
        int ax = arm.equals("east") ? 1 : arm.equals("west") ? -1 : 0, az = arm.equals("south") ? 1 : arm.equals("north") ? -1 : 0;
        put(b, x + ax, Y + 4, z + az, "spruce_trapdoor[facing=" + arm + ",half=top,open=false]");
        put(b, x + ax, Y + 3, z + az, "lantern[hanging=true]");
    }

    /**
     * The tower: one old stone tower, not five colours - a dark deepslate foot, then stone brick weathered with moss and
     * cracks, a ledge with a railing at each of the five stages, windows lit warm from inside, red banners of Redline,
     * and a cone of slate on top with a flag.
     */
    private static void tower(Map<Long, BlockData> b, Random r) {
        int tz = TZ - OZ, tx = TX - OX;
        for (int y = Y - 12; y <= TOWER_TOP; y++) {
            int tier = Math.max(0, Math.min(4, (y - Y) / TIER));
            int inTier = (y - Y) - tier * TIER;
            for (int x = -TR_OUT - 4; x <= TR_OUT + 4; x++)
                for (int z = -TR_OUT - 4; z <= TR_OUT + 4; z++) {
                    double d = Math.hypot(x, z);
                    if (y < Y) {
                        // the rock it stands on, joined to the island by the bridge
                        if (d <= TR_OUT + 3 - (Y - y) * 0.75) put(b, tx + x, y, tz + z, y == Y - 1 ? Material.STONE : r.nextInt(4) == 0 ? Material.TUFF : r.nextInt(3) == 0 ? Material.ANDESITE : Material.STONE);
                        continue;
                    }
                    if (y == Y && d > TR_OUT + 0.5 && d <= TR_OUT + 3.4) {
                        put(b, tx + x, y, tz + z, r.nextInt(3) == 0 ? Material.MOSSY_COBBLESTONE : Material.COBBLESTONE);
                        continue;
                    }
                    // the ledge of each stage: a stone walk round the tower, a slab under it, a spruce railing
                    if (tier > 0 && inTier == 0 && d > TR_OUT + 0.5 && d <= TR_OUT + 3.2) {
                        put(b, tx + x, y, tz + z, Material.STONE_BRICKS);
                        put(b, tx + x, y - 1, tz + z, "stone_brick_slab[type=top]");
                        continue;
                    }
                    if (tier > 0 && inTier == 1 && d > TR_OUT + 2.2 && d <= TR_OUT + 3.2) {
                        put(b, tx + x, y, tz + z, "spruce_fence");
                        continue;
                    }
                    if (d < TR_IN - 0.5 || d > TR_OUT + 0.5) continue;
                    double a = Math.toDegrees(Math.atan2(z, x)) + 180;
                    boolean window = inTier >= 8 && inTier <= 13 && (int) Math.floor(a / 22.5) % 2 == 0 && Math.abs(a % 22.5 - 11.25) < 3 && d > TR_OUT - 0.6;
                    boolean buttress = Math.abs(((a + 22.5) % 45) - 22.5) < 2.2 && d > TR_OUT - 0.6;
                    double wear = noise(31 + tier, a / 10.0, y / 4.0);
                    Material m;
                    if (window) m = inTier == 8 || inTier == 13 ? Material.STONE_BRICKS : Material.GLASS;
                    else if (y <= Y + 3 || buttress) m = r.nextInt(5) == 0 ? Material.COBBLED_DEEPSLATE : Material.DEEPSLATE_BRICKS;
                    else if (inTier == 0 || inTier == 21) m = Material.TUFF_BRICKS;
                    else if (wear > 0.72) m = tier <= 1 ? Material.MOSSY_STONE_BRICKS : Material.CRACKED_STONE_BRICKS;
                    else m = r.nextInt(12) == 0 ? Material.ANDESITE : Material.STONE_BRICKS;
                    put(b, tx + x, y, tz + z, m);
                    // the warm light behind each window
                    if (window && inTier != 8 && inTier != 13) {
                        double ux = x / d, uz = z / d;
                        put(b, tx + (int) Math.round(ux * (TR_IN - 1)), y, tz + (int) Math.round(uz * (TR_IN - 1)), Material.SHROOMLIGHT);
                    }
                }
            if (inTier == 0) for (int x = -TR_IN; x <= TR_IN; x++) for (int z = -TR_IN; z <= TR_IN; z++)
                if (Math.hypot(x, z) < TR_IN - 0.4) put(b, tx + x, y, tz + z, Material.SPRUCE_PLANKS);
            // lanterns on the ledge posts, banners on the walls
            if (tier > 0 && inTier == 1) for (int i = 0; i < 8; i++) {
                double a = Math.PI * 2 * i / 8;
                int x = (int) Math.round(Math.cos(a) * (TR_OUT + 2.7)), z = (int) Math.round(Math.sin(a) * (TR_OUT + 2.7));
                put(b, tx + x, y, tz + z, "stripped_spruce_log[axis=y]");
                put(b, tx + x, y + 1, tz + z, "lantern[hanging=false]");
            }
            if (tier > 0 && inTier == 17) for (int i = 0; i < 4; i++) {
                double a = Math.PI / 2 * i + Math.PI / 4;
                int x = (int) Math.round(Math.cos(a) * (TR_OUT + 1)), z = (int) Math.round(Math.sin(a) * (TR_OUT + 1));
                String face = Math.abs(x) > Math.abs(z) ? (x > 0 ? "east" : "west") : (z > 0 ? "south" : "north");
                put(b, tx + x, y, tz + z, "red_wall_banner[facing=" + face + "]");
            }
        }
        // the roof: a cone of deepslate tiles with eaves, a spruce pole and the red flag
        int roofH = 26;
        for (int k = 0; k <= roofH; k++) {
            double rad = TR_OUT + 2 - k * (TR_OUT + 2) / (double) roofH;
            for (int x = -TR_OUT - 3; x <= TR_OUT + 3; x++)
                for (int z = -TR_OUT - 3; z <= TR_OUT + 3; z++) {
                    double d = Math.hypot(x, z);
                    if (d > rad + 0.5 || d < rad - 1.3 && k > 0) continue;
                    if (k == 0 && d > TR_OUT + 0.5) {
                        put(b, tx + x, TOWER_TOP, tz + z, "deepslate_tile_slab[type=top]");
                        continue;
                    }
                    put(b, tx + x, TOWER_TOP + k, tz + z, k % 7 == 6 ? Material.POLISHED_DEEPSLATE : Material.DEEPSLATE_TILES);
                }
        }
        int pole = TOWER_TOP + roofH + 1;
        for (int y = pole; y <= pole + 6; y++) put(b, tx, y, tz, "stripped_spruce_log[axis=y]");
        for (int y = pole + 3; y <= pole + 5; y++) for (int x = 1; x <= 4; x++) put(b, tx + x, y, tz, "red_wool");
        put(b, tx, pole + 7, tz, "lightning_rod[facing=up]");
        // the gate on the south side: a deep stone arch, a dark way in, braziers and banners
        int gz = tz + TR_OUT;
        for (int x = -4; x <= 4; x++)
            for (int y = 1; y <= 9; y++)
                for (int z = tz + TR_IN - 2; z <= gz + 1; z++) {
                    boolean inside = Math.abs(x) <= 2 && y <= 6 + (Math.abs(x) <= 1 ? 1 : 0);
                    boolean frame = !inside && Math.abs(x) <= 3 && y <= 8;
                    if (z == gz + 1) {
                        if (frame) put(b, tx + x, Y + y, z, y == 8 && x == 0 ? Material.CHISELED_STONE_BRICKS : Math.abs(x) == 3 ? Material.DEEPSLATE_BRICKS : Material.STONE_BRICKS);
                        continue;
                    }
                    if (inside) put(b, tx + x, Y + y, z, z == tz + TR_IN - 2 ? Material.BLACK_CONCRETE : Material.AIR);
                }
        for (int x = -2; x <= 2; x++) for (int z = tz + TR_IN - 2; z <= gz + 1; z++) put(b, tx + x, Y, z, Material.STONE_BRICKS);
        for (int sx : new int[]{-5, 5}) {
            put(b, tx + sx, Y + 1, gz + 2, "cobblestone_wall");
            put(b, tx + sx, Y + 2, gz + 2, "campfire[lit=true]");
            put(b, tx + sx / 5 * 3, Y + 6, gz + 2, "red_wall_banner[facing=south]");
        }
        put(b, tx, Y + 8, gz + 2, "lantern[hanging=true]");
    }

    private static void spruce(Map<Long, BlockData> b, Random r, int x, int base, int z, int h) {
        put(b, x, base, z, Material.PODZOL);
        for (int y = 1; y <= h; y++) put(b, x, base + y, z, "spruce_log[axis=y]");
        for (int y = 3; y <= h + 1; y++) {
            int k = h + 1 - y;
            double rad = (y % 2 == 0 ? 1.2 : 2.3) * Math.min(1, k / 3.0 + 0.4);
            for (int dx = -3; dx <= 3; dx++)
                for (int dz = -3; dz <= 3; dz++) {
                    if (dx == 0 && dz == 0 && y <= h) continue;
                    if (Math.hypot(dx, dz) > rad) continue;
                    if (!has(b, x + dx, base + y, z + dz)) put(b, x + dx, base + y, z + dz, "spruce_leaves[persistent=true]");
                }
        }
        put(b, x, base + h + 1, z, "spruce_leaves[persistent=true]");
        put(b, x, base + h + 2, z, "spruce_leaves[persistent=true]");
    }

    private static void oak(Map<Long, BlockData> b, Random r, int x, int base, int z) {
        int h = 5 + r.nextInt(2);
        for (int y = 1; y <= h; y++) put(b, x, base + y, z, "oak_log[axis=y]");
        for (int dx = -3; dx <= 3; dx++)
            for (int dz = -3; dz <= 3; dz++)
                for (int dy = -1; dy <= 2; dy++) {
                    double d = Math.hypot(dx, dz) + Math.abs(dy - 0.5) * 0.9;
                    if (d > 3.2 || r.nextInt(7) == 0 || dx == 0 && dz == 0 && dy <= 0) continue;
                    put(b, x + dx, base + h + dy, z + dz, r.nextInt(5) == 0 ? "flowering_azalea_leaves[persistent=true]" : "oak_leaves[persistent=true]");
                }
    }

    /** A little rock floating in the sky. */
    private static void rock(Map<Long, BlockData> b, Random r, int x, int y, int z, int rad, boolean tree) {
        for (int dx = -rad; dx <= rad; dx++)
            for (int dz = -rad; dz <= rad; dz++) {
                double d = Math.hypot(dx, dz);
                if (d > rad + 0.3) continue;
                put(b, x + dx, y, z + dz, r.nextInt(4) == 0 ? Material.COARSE_DIRT : Material.GRASS_BLOCK);
                int depth = (int) Math.round((rad - d) * 1.4) + 1;
                for (int k = 1; k <= depth; k++) put(b, x + dx, y - k, z + dz, k > depth - 1 ? Material.TUFF : Material.STONE);
            }
        if (tree) spruce(b, r, x, y, z, 5);
        else {
            put(b, x, y + 1, z, "cobblestone_wall");
            put(b, x, y + 2, z, "spruce_fence");
            put(b, x, y + 3, z, "lantern[hanging=false]");
        }
    }

}
