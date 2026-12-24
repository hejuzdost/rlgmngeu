package eu.theredline.core;

import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;

/**
 * The ways through a tower room, worked out once from its {@link TowerBuild.Plan}: every place one can walk to and who
 * can step where. The player-like fighters have no path finding of their own (they are made for open Duels arenas), so
 * when a column or a wall stands between them and a hero, the next step comes from here.
 * <p>
 * All coordinates are the room's local ones.
 */
final class TowerNav {

    /** Every place one can stand at that can be walked to from the entrance ({@link TowerBuild#key}). */
    final Set<Long> reach;
    /** The lowest of them. */
    final int lowest;
    private final Map<Long, Integer> index = new HashMap<>();
    private final int[] xs, ys, zs;
    /** Cells in the water, where one wades a block lower: no step up from there but onto its edge. */
    private final boolean[] wade;
    /** For every cell the cells one can step into it from. */
    private final int[][] into;
    private final int[] queue;

    TowerNav(TowerBuild.Plan plan) {
        reach = TowerBuild.walkable(plan);
        int n = reach.size(), i = 0, low = Integer.MAX_VALUE;
        xs = new int[n];
        ys = new int[n];
        zs = new int[n];
        wade = new boolean[n];
        for (long k : reach) {
            xs[i] = TowerBuild.kx(k);
            ys[i] = TowerBuild.ky(k);
            zs[i] = TowerBuild.kz(k);
            low = Math.min(low, ys[i]);
            var under = plan.get(xs[i], ys[i] - 1, zs[i]);
            wade[i] = under != null && under.getMaterial() == org.bukkit.Material.WATER;
            index.put(k, i++);
        }
        lowest = n == 0 ? 1 : low;
        into = new int[n][];
        int[] buf = new int[20];
        for (int c = 0; c < n; c++) {
            int m = 0;
            for (int[] d : SIDES)
                // one block up at most, three down
                for (int dy = -1; dy <= 3; dy++) {
                    Integer from = index.get(TowerBuild.key(xs[c] + d[0], ys[c] + dy, zs[c] + d[1]));
                    if (from != null && !(dy < 0 && wade[from])) buf[m++] = from;
                }
            into[c] = Arrays.copyOf(buf, m);
        }
        queue = new int[n];
    }

    private static final int[][] SIDES = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};

    int size() {
        return xs.length;
    }

    private int at(int x, int y, int z) {
        Integer i = index.get(TowerBuild.key(x, y, z));
        return i == null ? -1 : i;
    }

    /** The cell somebody is in: right there, a little above (stairs, slabs) or below (a jump), or just beside; -1 if none. */
    int cell(double x, double y, double z) {
        int bx = (int) Math.floor(x), by = (int) Math.floor(y + 0.01), bz = (int) Math.floor(z);
        int c = column(bx, by, bz);
        if (c >= 0) return c;
        double best = Double.MAX_VALUE;
        for (int dx = -1; dx <= 1; dx++)
            for (int dz = -1; dz <= 1; dz++) {
                int o = column(bx + dx, by, bz + dz);
                if (o < 0) continue;
                double d = Math.hypot(xs[o] + 0.5 - x, zs[o] + 0.5 - z);
                if (d < best) {
                    best = d;
                    c = o;
                }
            }
        return c;
    }

    private int column(int x, int y, int z) {
        for (int dy : new int[]{0, 1, -1, -2, -3}) {
            int c = at(x, y + dy, z);
            if (c >= 0) return c;
        }
        return -1;
    }

    /** Where the floor is at this place (its walkable height nearest under the ceiling of a jump), or {@code def}. */
    double floor(double x, double z, double def) {
        int bx = (int) Math.floor(x), bz = (int) Math.floor(z);
        for (int y = 5; y >= -6; y--) if (at(bx, y, bz) >= 0) return y;
        return def;
    }

    /** Steps from every cell to {@code target} (-1 where there is no way). */
    int[] flow(int target) {
        int[] dist = new int[xs.length];
        Arrays.fill(dist, -1);
        if (target < 0) return dist;
        int head = 0, tail = 0;
        queue[tail++] = target;
        dist[target] = 0;
        while (head < tail) {
            int c = queue[head++];
            for (int o : into[c]) if (dist[o] < 0) {
                dist[o] = dist[c] + 1;
                queue[tail++] = o;
            }
        }
        return dist;
    }

    /** The cell after this one on the way (the flow's next smaller number), or -1. */
    private int after(int c, int[] dist) {
        if (c < 0 || dist[c] <= 0) return -1;
        for (int[] d : SIDES)
            for (int dy = wade[c] ? 0 : 1; dy >= -3; dy--) {
                int o = at(xs[c] + d[0], ys[c] + dy, zs[c] + d[1]);
                if (o >= 0 && dist[o] == dist[c] - 1) return o;
            }
        return -1;
    }

    /**
     * Where to walk now: the middle of a cell a few steps ahead that can be walked to in a straight line, {x, y, z}, or
     * null when there is no way.
     */
    double[] next(double x, double y, double z, int[] dist) {
        int c = cell(x, y, z);
        if (c < 0 || dist[c] < 0) return null;
        int go = after(c, dist);
        if (go < 0) return dist[c] == 0 ? null : new double[]{xs[c] + 0.5, ys[c], zs[c] + 0.5};
        for (int k = 0, o = go; k < 6; k++) {
            o = after(o, dist);
            if (o < 0 || !straight(x, y, z, xs[o] + 0.5, ys[o], zs[o] + 0.5)) break;
            go = o;
        }
        return new double[]{xs[go] + 0.5, ys[go], zs[go] + 0.5};
    }

    /** The straight line between two places can be walked (as wide as a body). */
    boolean straight(double ax, double ay, double az, double bx, double by, double bz) {
        double dx = bx - ax, dz = bz - az, len = Math.hypot(dx, dz);
        if (len < 0.3) return true;
        double px = -dz / len * 0.32, pz = dx / len * 0.32;
        int n = (int) Math.ceil(len / 0.35), start = column((int) Math.floor(ax), (int) Math.floor(ay + 0.01), (int) Math.floor(az));
        int y = start >= 0 ? ys[start] : (int) Math.floor(ay + 0.01);
        boolean low = start >= 0 && wade[start];
        for (int i = 1; i <= n; i++) {
            double t = i / (double) n, x = ax + dx * t, z = az + dz * t;
            int mid = step(x, y, z, low);
            if (mid < 0 || step(x + px, y, z + pz, low) < 0 || step(x - px, y, z - pz, low) < 0) return false;
            y = ys[mid];
            low = wade[mid];
        }
        return Math.abs(y - by) < 2.5;
    }

    private int step(double x, int y, double z, boolean low) {
        int bx = (int) Math.floor(x), bz = (int) Math.floor(z);
        for (int dy = low ? 0 : 1; dy >= -3; dy--) {
            int c = at(bx, y + dy, bz);
            if (c >= 0) return c;
        }
        return -1;
    }

}
