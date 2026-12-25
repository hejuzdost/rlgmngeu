package eu.theredline.core.dis;

import org.bukkit.block.data.BlockData;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

/**
 * Where a player can get to on foot on a map, worked out from its blocks: walking, a block up or down at a time,
 * ladders, swimming. Coins, first aid kits and players are only ever put there, and the water of a flood stops below
 * the highest place there is to stand. Plain arrays, so it can run off the main thread.
 */
final class DisNav {
    static final int R = 42, Y0 = DisMaps.Y - 10, H = 58, N = R * 2 + 1;
    private static final byte AIR = 0, SOLID = 1, HIGH = 2, WATER = 3, LADDER = 4, BAD = 5;

    /** x, y, z of the feet. */
    final List<int[]> outside = new ArrayList<>(), inside = new ArrayList<>(), ground = new ArrayList<>();
    /** The highest floor with room for a dozen players. */
    final int high;
    /** Bigger places nobody can get to: one cell of each and its size (for the checks). */
    final List<int[]> shut = new ArrayList<>();
    int cells;
    private final int[] at = new int[H];

    /** The highest water (its top block, at most {@code limit}) that leaves {@code need} places to stand dry above it. */
    int dry(int limit, int need) {
        int sum = 0;
        for (int k = H - 1; k >= 1; k--) {
            sum += at[k];
            if (sum >= need) return Math.min(limit, k + Y0 - 2);
        }
        return DisMaps.Y;
    }

    private final byte[] g = new byte[N * N * H];

    private static int ix(int x, int y, int z) {
        return x < -R || x > R || z < -R || z > R || y < Y0 || y >= Y0 + H ? -1 : ((x + R) * N + z + R) * H + y - Y0;
    }

    private byte get(int x, int y, int z) {
        int i = ix(x, y, z);
        return i < 0 ? AIR : g[i];
    }

    private static byte kind(BlockData d) {
        var m = d.getMaterial();
        String n = m.name();
        if (n.equals("WATER")) return WATER;
        if (n.equals("LADDER")) return LADDER;
        if (n.equals("LAVA") || n.equals("FIRE") || n.equals("CACTUS") || n.equals("CAMPFIRE") || n.equals("MAGMA_BLOCK")) return BAD;
        if (n.endsWith("_CARPET") || n.equals("SNOW") || n.endsWith("_DOOR") || n.endsWith("_FENCE_GATE") || !m.isCollidable()) return AIR;
        if (n.endsWith("_FENCE") || n.endsWith("_WALL")) return HIGH;
        return SOLID;
    }

    private boolean open(int x, int y, int z) {
        byte b = get(x, y, z);
        return b == AIR || b == WATER || b == LADDER;
    }

    private boolean stand(int x, int y, int z) {
        if (ix(x, y, z) < 0 || !open(x, y, z) || !open(x, y + 1, z)) return false;
        byte b = get(x, y, z);
        return b == WATER || b == LADDER || get(x, y - 1, z) == SOLID;
    }

    DisNav(Map<Long, BlockData> plan) {
        Map<BlockData, Byte> known = new IdentityHashMap<>();
        for (Map.Entry<Long, BlockData> e : plan.entrySet()) {
            long k = e.getKey();
            int i = ix(DisMaps.x(k), DisMaps.y(k), DisMaps.z(k));
            if (i >= 0) g[i] = known.computeIfAbsent(e.getValue(), DisNav::kind);
        }
        int[] group = new int[g.length];
        List<List<int[]>> all = new ArrayList<>();
        for (int x = -R; x <= R; x++) for (int z = -R; z <= R; z++) for (int y = Y0 + 1; y < Y0 + H - 2; y++) {
            if (group[ix(x, y, z)] != 0 || !stand(x, y, z)) continue;
            all.add(flood(x, y, z, group, all.size() + 1));
        }
        all.sort((a, b) -> b.size() - a.size());
        if (!all.isEmpty()) for (int[] c : all.get(0)) {
            byte b = get(c[0], c[1], c[2]);
            if (b == WATER || b == LADDER) continue;
            cells++;
            at[c[1] - Y0]++;
            boolean sky = true;
            for (int y = c[1] + 2; y < Y0 + H && sky; y++) sky = get(c[0], y, c[2]) == AIR;
            (sky ? outside : inside).add(c);
            if (sky && c[1] <= DisMaps.Y + 2 && Math.max(Math.abs(c[0]), Math.abs(c[2])) < 37) ground.add(c);
        }
        int h = Y0, sum = 0;
        for (int k = H - 1; k >= 0; k--) {
            sum += at[k];
            if (sum >= 12) {
                h = k + Y0;
                break;
            }
        }
        high = h;
        // a map without open ground (the rig): wherever there is sky above
        if (ground.size() < 40) for (int[] c : outside) if (c[1] <= DisMaps.Y + 10) ground.add(c);
        for (int i = 1; i < all.size(); i++) if (all.get(i).size() >= 12) shut.add(new int[]{all.get(i).get(0)[0], all.get(i).get(0)[1], all.get(i).get(0)[2], all.get(i).size()});
    }

    private List<int[]> flood(int x0, int y0, int z0, int[] group, int id) {
        List<int[]> l = new ArrayList<>();
        l.add(new int[]{x0, y0, z0});
        group[ix(x0, y0, z0)] = id;
        for (int i = 0; i < l.size(); i++) {
            int x = l.get(i)[0], y = l.get(i)[1], z = l.get(i)[2];
            for (int d = 0; d < 4; d++) {
                int a = x + (d == 0 ? 1 : d == 1 ? -1 : 0), b = z + (d == 2 ? 1 : d == 3 ? -1 : 0);
                go(l, group, id, a, y, b);
                if (open(x, y + 2, z)) go(l, group, id, a, y + 1, b);
                if (open(a, y + 1, b)) go(l, group, id, a, y - 1, b);
            }
            // up and down a ladder or in the water
            byte here = get(x, y, z);
            if (here == LADDER || here == WATER) go(l, group, id, x, y + 1, z);
            byte under = get(x, y - 1, z);
            if (under == LADDER || under == WATER) go(l, group, id, x, y - 1, z);
        }
        return l;
    }

    private void go(List<int[]> l, int[] group, int id, int x, int y, int z) {
        int i = ix(x, y, z);
        if (i < 0 || group[i] != 0 || !stand(x, y, z)) return;
        group[i] = id;
        l.add(new int[]{x, y, z});
    }
}
