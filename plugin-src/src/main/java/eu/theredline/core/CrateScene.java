package eu.theredline.core;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.TreeType;
import org.bukkit.World;
import org.bukkit.block.data.BlockData;

import java.util.HashMap;
import java.util.Map;
import java.util.Random;

/**
 * The view around a crate platform: a ring of mountains on the horizon
 * (grassy slopes with spruce forests, rocky cliffs, snowy peaks) and a few
 * floating islands with trees between the platform and the mountains.
 */
final class CrateScene {
    private static final int IN = 30, OUT = 64;   // mountain ring, distance from the platform centre
    private final World w;
    private final int ox, oy, oz;
    private final Random r;
    private final Map<String, BlockData> cache = new HashMap<>();

    CrateScene(World w, int ox, int oy, int oz, long seed) {
        this.w = w;
        this.ox = ox;
        this.oy = oy;
        this.oz = oz;
        this.r = new Random(seed);
    }

    void build() {
        mountains();
        islands();
    }

    private void set(int x, int y, int z, String s) {
        w.getBlockAt(x, y, z).setBlockData(cache.computeIfAbsent(s, k -> Bukkit.createBlockData("minecraft:" + k)), false);
    }

    private static double clamp01(double v) {
        return Math.max(0, Math.min(1, v));
    }

    private void mountains() {
        int n = OUT * 2 + 1;
        int[][] top = new int[n][n];
        for (int dx = -OUT; dx <= OUT; dx++) {
            for (int dz = -OUT; dz <= OUT; dz++) {
                double d = Math.sqrt(dx * dx + dz * dz);
                top[dx + OUT][dz + OUT] = Integer.MIN_VALUE;
                if (d < IN || d > OUT) continue;
                double a = Math.atan2(dz, dx);
                double peak = 24 + 14 * Math.sin(3 * a + 1.3) + 8 * Math.sin(7 * a + 0.4) + 4 * Math.sin(13 * a + 2.2) + 2 * Math.sin(23 * a);
                peak = Math.max(14, peak);
                double rise = Math.pow(clamp01((d - IN) / 14.0), 1.3);
                double fall = Math.pow(clamp01((OUT - d) / 10.0), 0.7);
                double h = peak * rise * fall + 2 * Math.sin(dx * 0.31) * Math.cos(dz * 0.27);
                if (h < 1) continue;
                top[dx + OUT][dz + OUT] = oy - 8 + (int) Math.round(h);
            }
        }
        for (int dx = -OUT; dx <= OUT; dx++) {
            for (int dz = -OUT; dz <= OUT; dz++) {
                int t = top[dx + OUT][dz + OUT];
                if (t == Integer.MIN_VALUE) continue;
                // only build what can be seen: down to the lowest neighbour, or a full cliff at the edges
                int low = t;
                boolean edge = false;
                for (int[] o : new int[][]{{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
                    int ix = dx + o[0] + OUT, iz = dz + o[1] + OUT;
                    int nt = ix < 0 || iz < 0 || ix >= n || iz >= n ? Integer.MIN_VALUE : top[ix][iz];
                    if (nt == Integer.MIN_VALUE) edge = true;
                    else low = Math.min(low, nt);
                }
                int bottom = edge ? oy - 26 - r.nextInt(4) : low - 3;
                int rel = t - oy;
                int x = ox + dx, z = oz + dz;
                for (int y = bottom; y <= t; y++) {
                    String block;
                    if (y == t) {
                        block = rel >= 26 ? "snow_block" : rel >= 16 ? pick("stone", "stone", "andesite", "tuff", "gravel") : "grass_block";
                    } else if (rel < 16 && y >= t - 3) {
                        block = "dirt";
                    } else {
                        block = r.nextDouble() < 0.2 ? pick("andesite", "tuff", "cobblestone") : "stone";
                    }
                    set(x, y, z, block);
                }
                if (rel < 16) {
                    double c = r.nextDouble();
                    if (c < 0.03) w.generateTree(new Location(w, x, t + 1, z), rel < 4 ? TreeType.TREE : r.nextBoolean() ? TreeType.REDWOOD : TreeType.TALL_REDWOOD);
                    else if (c < 0.2) set(x, t + 1, z, "short_grass");
                    else if (c < 0.23) set(x, t + 1, z, pick("fern", "poppy", "dandelion", "cornflower"));
                } else if (rel >= 26 && r.nextDouble() < 0.4) {
                    set(x, t + 1, z, "snow[layers=" + (1 + r.nextInt(3)) + "]");
                }
            }
        }
    }

    private void islands() {
        int count = 6;
        double start = r.nextDouble() * Math.PI * 2;
        for (int i = 0; i < count; i++) {
            double a = start + i * (Math.PI * 2 / count) + (r.nextDouble() - 0.5) * 0.5;
            double dist = 15 + r.nextDouble() * 9;
            int cx = ox + (int) Math.round(Math.cos(a) * dist), cz = oz + (int) Math.round(Math.sin(a) * dist);
            int cy = oy - 6 + r.nextInt(14);
            double radius = 2.5 + r.nextDouble() * 2;
            int ri = (int) Math.ceil(radius);
            for (int dx = -ri; dx <= ri; dx++) {
                for (int dz = -ri; dz <= ri; dz++) {
                    double d = Math.sqrt(dx * dx + dz * dz);
                    if (d > radius) continue;
                    int depth = 1 + (int) Math.round((1 - d / radius) * radius * 1.6);
                    for (int k = 0; k <= depth; k++) {
                        set(cx + dx, cy - k, cz + dz, k == 0 ? "grass_block" : k <= 2 ? "dirt" : "stone");
                    }
                    if (d > 1.5 && r.nextDouble() < 0.25) set(cx + dx, cy + 1, cz + dz, pick("short_grass", "fern", "poppy", "azure_bluet"));
                }
            }
            TreeType tree = new TreeType[]{TreeType.CHERRY, TreeType.BIRCH, TreeType.TREE, TreeType.AZALEA}[r.nextInt(4)];
            w.generateTree(new Location(w, cx, cy + 1, cz), tree);
        }
    }

    private String pick(String... options) {
        return options[r.nextInt(options.length)];
    }
}
