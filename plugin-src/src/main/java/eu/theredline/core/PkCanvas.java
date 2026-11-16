package eu.theredline.core;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

/**
 * A box of blocks a parkour map is drawn into before it goes into the world: a palette and a short per cell, so a
 * whole valley fits in a few megabytes. Knows nothing of the server, so the course check and the preview renderer
 * read exactly what gets built. Also holds the brushes the builders paint with: terrain layers, rocks, trees,
 * floating islands, waterfalls, columns and roofs.
 */
final class PkCanvas {
    final int x0, y0, z0, sx, sy, sz;
    private short[] cells;
    final List<String> palette = new ArrayList<>(List.of("air"));
    private final Map<String, Short> ids = new HashMap<>();
    final Random r;

    PkCanvas(int x0, int y0, int z0, int x1, int y1, int z1, long seed) {
        this.x0 = x0;
        this.y0 = y0;
        this.z0 = z0;
        sx = x1 - x0 + 1;
        sy = y1 - y0 + 1;
        sz = z1 - z0 + 1;
        cells = new short[sx * sy * sz];
        ids.put("air", (short) 0);
        r = new Random(seed);
    }

    boolean in(int x, int y, int z) {
        return x >= x0 && y >= y0 && z >= z0 && x < x0 + sx && y < y0 + sy && z < z0 + sz;
    }

    private int idx(int x, int y, int z) {
        return ((x - x0) * sz + (z - z0)) * sy + (y - y0);
    }

    void set(int x, int y, int z, String b) {
        if (!in(x, y, z)) return;
        Short id = ids.get(b);
        if (id == null) {
            id = (short) palette.size();
            palette.add(b);
            ids.put(b, id);
        }
        cells[idx(x, y, z)] = id;
    }

    /** Only where nothing is yet. */
    void soft(int x, int y, int z, String b) {
        if (in(x, y, z) && cells[idx(x, y, z)] == 0) set(x, y, z, b);
    }

    void clear(int x, int y, int z) {
        if (in(x, y, z)) cells[idx(x, y, z)] = 0;
    }

    /** The block there, or null for air. */
    String get(int x, int y, int z) {
        if (!in(x, y, z)) return null;
        short id = cells[idx(x, y, z)];
        return id == 0 ? null : palette.get(id);
    }

    short id(int x, int y, int z) {
        return in(x, y, z) ? cells[idx(x, y, z)] : 0;
    }

    boolean empty(int x, int y, int z) {
        return id(x, y, z) == 0;
    }

    void fill(int xa, int ya, int za, int xb, int yb, int zb, String b) {
        for (int x = Math.min(xa, xb); x <= Math.max(xa, xb); x++)
            for (int y = Math.min(ya, yb); y <= Math.max(ya, yb); y++)
                for (int z = Math.min(za, zb); z <= Math.max(za, zb); z++) set(x, y, z, b);
    }

    void fillSoft(int xa, int ya, int za, int xb, int yb, int zb, String b) {
        for (int x = Math.min(xa, xb); x <= Math.max(xa, xb); x++)
            for (int y = Math.min(ya, yb); y <= Math.max(ya, yb); y++)
                for (int z = Math.min(za, zb); z <= Math.max(za, zb); z++) soft(x, y, z, b);
    }

    /** Highest block in the column, or y0 - 1. */
    int top(int x, int z) {
        if (x < x0 || z < z0 || x >= x0 + sx || z >= z0 + sz) return y0 - 1;
        int base = ((x - x0) * sz + (z - z0)) * sy;
        for (int y = sy - 1; y >= 0; y--) if (cells[base + y] != 0) return y + y0;
        return y0 - 1;
    }

    /** Highest solid ground (not leaves, plants or water) in the column, or y0 - 1. */
    int ground(int x, int z) {
        for (int y = top(x, z); y >= y0; y--) {
            String b = get(x, y, z);
            if (b != null && !b.contains("leaves") && !plant(b) && !b.startsWith("water") && !b.contains("log")) return y;
        }
        return y0 - 1;
    }

    static boolean plant(String b) {
        return b.startsWith("short_grass") || b.startsWith("tall_grass") || b.startsWith("fern") || b.startsWith("large_fern")
                || b.contains("tulip") || b.startsWith("poppy") || b.startsWith("dandelion") || b.startsWith("cornflower")
                || b.startsWith("azure_bluet") || b.startsWith("oxeye") || b.startsWith("allium") || b.startsWith("lily_of")
                || b.startsWith("pink_petals") || b.startsWith("vine") || b.startsWith("glow_lichen") || b.startsWith("lily_pad")
                || b.startsWith("sweet_berry") || b.startsWith("dead_bush") || b.startsWith("brown_mushroom[") || b.equals("brown_mushroom")
                || b.equals("red_mushroom") || b.startsWith("seagrass") || b.startsWith("hanging_roots") || b.startsWith("cave_vines")
                || b.startsWith("spore_blossom") || b.startsWith("lilac") || b.startsWith("rose_bush") || b.startsWith("peony")
                || b.startsWith("bush") || b.startsWith("firefly_bush") || b.startsWith("leaf_litter") || b.startsWith("wildflowers")
                || b.startsWith("small_amethyst") || b.startsWith("medium_amethyst") || b.startsWith("large_amethyst") || b.startsWith("amethyst_cluster")
                || b.startsWith("pale_hanging_moss") || b.startsWith("moss_carpet") || b.startsWith("cobweb") || b.startsWith("torchflower")
                || b.startsWith("sugar_cane") || b.startsWith("pitcher") || b.startsWith("pointed_dripstone");
    }

    /** Releases the cells once the map is in the world. */
    void free() {
        cells = new short[0];
    }

    boolean freed() {
        return cells.length == 0;
    }

    // ---------------------------------------------------------------- noise

    /** Smooth value noise, 0..1. */
    static double noise(double x, double z, long seed) {
        int ix = (int) Math.floor(x), iz = (int) Math.floor(z);
        double fx = x - ix, fz = z - iz;
        fx = fx * fx * (3 - 2 * fx);
        fz = fz * fz * (3 - 2 * fz);
        double a = hash(ix, iz, seed), b = hash(ix + 1, iz, seed), c = hash(ix, iz + 1, seed), d = hash(ix + 1, iz + 1, seed);
        return (a + (b - a) * fx) + ((c + (d - c) * fx) - (a + (b - a) * fx)) * fz;
    }

    static double hash(int x, int z, long seed) {
        long h = seed * 0x9E3779B97F4A7C15L + x * 0xC2B2AE3D27D4EB4FL + z * 0x165667B19E3779F9L;
        h ^= h >>> 29;
        h *= 0xBF58476D1CE4E5B9L;
        h ^= h >>> 32;
        return (h & 0xFFFFFF) / (double) 0x1000000;
    }

    static double hash3(int x, int y, int z, long seed) {
        return hash(x * 31 + y * 1013, z * 17 - y * 7919, seed);
    }

    /** Several octaves of {@link #noise}, 0..1. */
    static double fbm(double x, double z, long seed, int oct) {
        double sum = 0, amp = 1, norm = 0, f = 1;
        for (int i = 0; i < oct; i++) {
            sum += noise(x * f, z * f, seed + i * 977) * amp;
            norm += amp;
            amp *= 0.5;
            f *= 2.03;
        }
        return sum / norm;
    }

    String any(String... a) {
        return a[r.nextInt(a.length)];
    }

    /** One of {@code a}, picked by place, so a wall doesn't stripe with the order it was drawn in. */
    static String pick(int x, int y, int z, long seed, String... a) {
        return a[(int) (hash3(x, y, z, seed) * a.length)];
    }

    boolean chance(double p) {
        return r.nextDouble() < p;
    }

    // ---------------------------------------------------------------- brushes: nature

    static final String[] FLOWERS = {"poppy", "dandelion", "cornflower", "azure_bluet", "oxeye_daisy", "allium", "red_tulip",
            "orange_tulip", "white_tulip", "pink_tulip", "lily_of_the_valley"};

    /** Grass, flowers and the odd fern on a grass block's top, if there is room. */
    void dress(int x, int y, int z, double grass, double flowers) {
        if (!empty(x, y + 1, z)) return;
        double v = r.nextDouble();
        if (v < flowers) set(x, y + 1, z, FLOWERS[(int) (noise(x * 0.15, z * 0.15, 77) * FLOWERS.length * 0.999)]);
        else if (v < flowers + grass) {
            double t = r.nextDouble();
            if (t < 0.12 && empty(x, y + 2, z)) {
                set(x, y + 1, z, "tall_grass[half=lower]");
                set(x, y + 2, z, "tall_grass[half=upper]");
            } else set(x, y + 1, z, t < 0.3 ? "fern" : "short_grass");
        }
    }

    /** A boulder: a lumpy ball of rock. */
    void boulder(int cx, int cy, int cz, double rad, String... m) {
        int R = (int) Math.ceil(rad) + 1;
        long seed = r.nextLong();
        for (int x = -R; x <= R; x++) for (int y = -R; y <= R; y++) for (int z = -R; z <= R; z++) {
            double d = Math.sqrt(x * x + y * y * 1.4 + z * z) + (hash3(cx + x, cy + y, cz + z, seed) - 0.5) * 1.1;
            if (d <= rad) set(cx + x, cy + y, cz + z, pick(cx + x, cy + y, cz + z, seed, m));
        }
    }

    /** Leaves in a lumpy ball. */
    void blob(double cx, double cy, double cz, double rx, double ry, double rz, double rough, String... leaves) {
        long seed = r.nextLong();
        for (int x = (int) Math.floor(cx - rx - 1); x <= cx + rx + 1; x++)
            for (int y = (int) Math.floor(cy - ry - 1); y <= cy + ry + 1; y++)
                for (int z = (int) Math.floor(cz - rz - 1); z <= cz + rz + 1; z++) {
                    double dx = (x + 0.5 - cx) / rx, dy = (y + 0.5 - cy) / ry, dz = (z + 0.5 - cz) / rz;
                    double d = dx * dx + dy * dy + dz * dz;
                    if (d < 1 - rough * hash3(x, y, z, seed)) soft(x, y, z, pick(x, y, z, seed, leaves));
                }
    }

    /** A log from one point to another (axis picked by the main direction). */
    void branch(double ax, double ay, double az, double bx, double by, double bz, String wood) {
        double len = Math.max(Math.abs(bx - ax), Math.max(Math.abs(by - ay), Math.abs(bz - az)));
        String axis = Math.abs(by - ay) >= Math.max(Math.abs(bx - ax), Math.abs(bz - az)) * 0.8 ? "y"
                : Math.abs(bx - ax) > Math.abs(bz - az) ? "x" : "z";
        for (int i = 0; i <= len; i++) {
            double t = len == 0 ? 0 : i / len;
            int x = (int) Math.floor(ax + (bx - ax) * t), y = (int) Math.floor(ay + (by - ay) * t), z = (int) Math.floor(az + (bz - az) * t);
            set(x, y, z, wood + "[axis=" + axis + "]");
        }
    }

    /** A broad oak: a trunk that splits into a few limbs, each with its own crown. */
    void oak(int x, int y, int z, int h, String log, String leaves) {
        String lv = leaves + "[persistent=true]";
        for (int k = 0; k < h; k++) set(x, y + k, z, log + "[axis=y]");
        // roots
        for (int[] d : new int[][]{{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) if (chance(0.6)) set(x + d[0], y, z + d[1], log + "[axis=y]");
        int limbs = 3 + r.nextInt(2);
        double a0 = r.nextDouble() * Math.PI * 2;
        for (int i = 0; i < limbs; i++) {
            double a = a0 + i * Math.PI * 2 / limbs + (r.nextDouble() - 0.5) * 0.6;
            double len = h * (0.35 + r.nextDouble() * 0.25);
            double ex = x + 0.5 + Math.cos(a) * len, ez = z + 0.5 + Math.sin(a) * len, ey = y + h + len * 0.5;
            branch(x + 0.5, y + h - 1 - r.nextInt(2), z + 0.5, ex, ey, ez, log);
            blob(ex, ey + 0.5, ez, 2.8 + r.nextDouble(), 2.0, 2.8 + r.nextDouble(), 0.35, lv);
        }
        blob(x + 0.5, y + h + 1.5, z + 0.5, 3.4, 2.4, 3.4, 0.3, lv);
    }

    void birch(int x, int y, int z, int h) {
        for (int k = 0; k < h; k++) set(x, y + k, z, "birch_log[axis=y]");
        blob(x + 0.5, y + h - 0.5, z + 0.5, 2.2, 2.6, 2.2, 0.35, "birch_leaves[persistent=true]");
        set(x, y + h, z, "birch_leaves[persistent=true]");
    }

    /** A spruce: a straight trunk and rings of needles narrowing to the top. */
    void spruce(int x, int y, int z, int h) {
        for (int k = 0; k < h; k++) set(x, y + k, z, "spruce_log[axis=y]");
        String lv = "spruce_leaves[persistent=true]";
        for (int k = 2; k <= h + 1; k++) {
            double t = (double) (k - 2) / (h - 1);
            double rad = (1 - t) * (h * 0.32 + 1) * (k % 2 == 0 ? 1 : 0.7) + 0.3;
            int R = (int) Math.ceil(rad);
            for (int dx = -R; dx <= R; dx++) for (int dz = -R; dz <= R; dz++)
                if (Math.hypot(dx, dz) <= rad && (dx != 0 || dz != 0 || k >= h)) soft(x + dx, y + k, z + dz, lv);
        }
        set(x, y + h + 1, z, lv);
        set(x, y + h + 2, z, lv);
    }

    /** A cherry: a leaning trunk that forks into two wide pink umbrellas. */
    void cherry(int x, int y, int z, int h) {
        String log = "cherry_log", lv = "cherry_leaves[persistent=true]";
        double a = r.nextDouble() * Math.PI * 2;
        int lx = (int) Math.round(Math.cos(a) * 2), lz = (int) Math.round(Math.sin(a) * 2);
        branch(x + 0.5, y, z + 0.5, x + 0.5 + lx * 0.5, y + h * 0.6, z + 0.5 + lz * 0.5, log);
        double fx = x + 0.5 + lx * 0.5, fy = y + h * 0.6, fz = z + 0.5 + lz * 0.5;
        for (int s : new int[]{1, -1}) {
            double ex = fx + lx * (s > 0 ? 1.4 : -0.8) - lz * s * 1.2, ez = fz + lz * (s > 0 ? 1.4 : -0.8) + lx * s * 1.2, ey = y + h - (s > 0 ? 0 : 1);
            branch(fx, fy, fz, ex, ey, ez, log);
            blob(ex, ey + 0.8, ez, 3.6, 1.6, 3.6, 0.4, lv);
            // petals hanging under the crown
            for (int i = 0; i < 6; i++) {
                int px = (int) Math.floor(ex + (r.nextDouble() - 0.5) * 6), pz = (int) Math.floor(ez + (r.nextDouble() - 0.5) * 6);
                int py = (int) Math.floor(ey);
                if (empty(px, py - 1, pz) && get(px, py, pz) != null && get(px, py, pz).startsWith("cherry_leaves")) set(px, py - 1, pz, lv);
            }
        }
    }

    /** A dark, gnarled tree for the ruins: a thick trunk, crooked limbs, a flat heavy crown. */
    void darkOak(int x, int y, int z, int h, String leaves) {
        String log = "dark_oak_log", lv = leaves + "[persistent=true]";
        for (int k = 0; k < h; k++) for (int dx = 0; dx <= 1; dx++) for (int dz = 0; dz <= 1; dz++) set(x + dx, y + k, z + dz, log + "[axis=y]");
        int limbs = 4;
        double a0 = r.nextDouble() * Math.PI * 2;
        for (int i = 0; i < limbs; i++) {
            double a = a0 + i * Math.PI * 2 / limbs;
            double len = 3 + r.nextDouble() * 2;
            double ex = x + 1 + Math.cos(a) * len, ez = z + 1 + Math.sin(a) * len, ey = y + h + 1 + r.nextInt(2);
            branch(x + 1, y + h - 2, z + 1, ex, ey, ez, log);
            blob(ex, ey + 0.5, ez, 3.0, 1.5, 3.0, 0.3, lv);
        }
        blob(x + 1, y + h + 1.5, z + 1, 3.6, 1.8, 3.6, 0.25, lv);
    }

    /** A clump of bush leaves. */
    void bush(int x, int y, int z, String leaves) {
        blob(x + 0.5, y + 0.6, z + 0.5, 1.3 + r.nextDouble() * 0.6, 1.0, 1.3 + r.nextDouble() * 0.6, 0.3, leaves + "[persistent=true]");
    }

    /**
     * A floating island: a lumpy top layer (grass and dirt), and under it rock that narrows into a ragged point, with
     * roots and vines hanging off. {@code top} is the y of the grass.
     */
    void island(double cx, int top, double cz, double rad, double depth, String grass, String soil, String[] rock) {
        long seed = r.nextLong();
        int R = (int) Math.ceil(rad) + 2;
        for (int x = (int) Math.floor(cx) - R; x <= cx + R; x++)
            for (int z = (int) Math.floor(cz) - R; z <= cz + R; z++) {
                double d = Math.hypot(x + 0.5 - cx, z + 0.5 - cz) / rad + (noise(x * 0.35, z * 0.35, seed) - 0.5) * 0.45;
                if (d >= 1) continue;
                int bump = d < 0.5 ? (int) (noise(x * 0.2, z * 0.2, seed + 3) * 2) : 0;
                int bottom = (int) Math.round(depth * Math.pow(1 - d, 0.8) * (0.7 + noise(x * 0.5, z * 0.5, seed + 9) * 0.6));
                for (int y = top - bottom; y <= top + bump; y++) {
                    String b = y == top + bump ? grass : y > top + bump - 3 ? soil : pick(x, y, z, seed, rock);
                    set(x, y, z, b);
                }
                if (d > 0.55 && hash(x, z, seed + 5) < 0.12) {
                    int len = 1 + (int) (hash(z, x, seed) * 4);
                    for (int k = 1; k <= len; k++) soft(x, top - bottom - k, z, k == len ? "hanging_roots" : pick(x, k, z, seed, rock));
                }
            }
    }

    /** A column of falling water from {@code topY} down to {@code bottomY}, a source at the top and spray at the foot. */
    void waterfall(int x, int topY, int z, int bottomY) {
        set(x, topY, z, "water");
        for (int y = topY - 1; y >= bottomY; y--) set(x, y, z, "water[level=8]");
    }

    // ---------------------------------------------------------------- brushes: building

    /** A round column with a base and a capital. */
    void column(int x, int yBase, int z, int h, String shaft, String base, String cap) {
        for (int k = 0; k < h; k++) set(x, yBase + k, z, k == 0 ? base : k == h - 1 ? cap : shaft);
    }

    static String stairs(String mat, String facing, boolean top) {
        return mat + "_stairs[facing=" + facing + ",half=" + (top ? "top" : "bottom") + "]";
    }

    static String slab(String mat, boolean top) {
        return mat + "_slab[type=" + (top ? "top" : "bottom") + "]";
    }

    /**
     * A pitched roof over the box x1..x2 × z1..z2 (ridge along x when {@code alongX}), starting at {@code y}, with an
     * overhang of one block; stairs on the slopes, a slab ridge.
     */
    void roof(int x1, int z1, int x2, int z2, int y, boolean alongX, String mat, String gable) {
        if (alongX) {
            int w = z2 - z1 + 3, half = w / 2;
            for (int k = 0; k <= half; k++) {
                int zn = z1 - 1 + k, zs = z2 + 1 - k, yy = y + k;
                for (int x = x1 - 1; x <= x2 + 1; x++) {
                    if (zn < zs) {
                        set(x, yy, zn, stairs(mat, "south", false));
                        set(x, yy, zs, stairs(mat, "north", false));
                    } else set(x, yy, zn, slab(mat, false));
                }
                // gables
                if (gable != null) for (int z = zn + 1; z < zs; z++) {
                    set(x1, yy, z, gable);
                    set(x2, yy, z, gable);
                }
            }
            if (w % 2 == 1) for (int x = x1 - 1; x <= x2 + 1; x++) set(x, y + half, z1 - 1 + half, slab(mat, false));
        } else {
            int w = x2 - x1 + 3, half = w / 2;
            for (int k = 0; k <= half; k++) {
                int xw = x1 - 1 + k, xe = x2 + 1 - k, yy = y + k;
                for (int z = z1 - 1; z <= z2 + 1; z++) {
                    if (xw < xe) {
                        set(xw, yy, z, stairs(mat, "east", false));
                        set(xe, yy, z, stairs(mat, "west", false));
                    } else set(xw, yy, z, slab(mat, false));
                }
                if (gable != null) for (int x = xw + 1; x < xe; x++) {
                    set(x, yy, z1, gable);
                    set(x, yy, z2, gable);
                }
            }
            if (w % 2 == 1) for (int z = z1 - 1; z <= z2 + 1; z++) set(x1 - 1 + half, y + half, z, slab(mat, false));
        }
    }

    /** A round tower from {@code yb} to {@code yt}: a shell of {@code rad}, hollow inside, windows now and then. */
    void tower(int cx, int cz, double rad, int yb, int yt, long seed, String[] wall, String window) {
        int R = (int) Math.ceil(rad);
        for (int x = cx - R; x <= cx + R; x++) for (int z = cz - R; z <= cz + R; z++) {
            double d = Math.hypot(x - cx, z - cz);
            if (d > rad + 0.4) continue;
            boolean shell = d > rad - 1.1;
            for (int y = yb; y <= yt; y++) {
                if (!shell) continue;
                boolean win = window != null && (y - yb) % 9 >= 4 && (y - yb) % 9 <= 5 && (Math.abs(x - cx) < 1 || Math.abs(z - cz) < 1) && y < yt - 2;
                set(x, y, z, win ? window : pick(x, y, z, seed, wall));
            }
        }
    }
}
