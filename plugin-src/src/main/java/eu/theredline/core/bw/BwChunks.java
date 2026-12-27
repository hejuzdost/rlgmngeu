package eu.theredline.core.bw;

import eu.theredline.core.RedlineCore;
import org.bukkit.Bukkit;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.persistence.PersistentDataType;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * The empty chunks round the maps, made ahead of the first round. A map built by code only has the chunks its blocks
 * are in; the rest of what players see was made by the server when the first round began, hundreds of chunks at once,
 * and until that was done nothing round the players moved: no picking up, no shop, for some ten seconds.
 * One map after another, and only two chunks at a time while people play.
 */
final class BwChunks {
    private BwChunks() {}

    /** Raise it to go over all the maps again. */
    private static final int VERSION = 1;
    /** Beyond the sight of the players at home: they walk about, and chunks next to the last ones they see have to be there too. */
    private static final int MORE = 4;

    private static final ArrayDeque<Runnable> WAITING = new ArrayDeque<>();
    private static boolean busy;

    /** Has the surroundings of this map made some time soon (once, the world remembers it). */
    static void prepare(RedlineCore plugin, BwLayout l) {
        NamespacedKey key = new NamespacedKey(plugin, "bw_chunks");
        // a bigger view distance needs more of them
        int mark = VERSION * 100 + l.world.getViewDistance();
        Integer done = l.world.getPersistentDataContainer().get(key, PersistentDataType.INTEGER);
        if (done != null && done == mark) return;
        // the maps from the editor bring theirs along (they are copied anew at every start)
        if (eu.theredline.core.MapEdits.edited(l.world.getName())) return;
        WAITING.add(() -> new Job(plugin, l, key, mark).start());
        if (!busy) next();
    }

    private static void next() {
        Runnable r = WAITING.poll();
        busy = r != null;
        if (r != null) r.run();
    }

    private static final class Job {
        final RedlineCore plugin;
        final BwLayout l;
        final NamespacedKey key;
        final int mark;
        final ArrayDeque<int[]> left = new ArrayDeque<>();
        final int all;
        final long since = System.currentTimeMillis();
        int running, failed;

        Job(RedlineCore plugin, BwLayout l, NamespacedKey key, int mark) {
            this.plugin = plugin;
            this.l = l;
            this.key = key;
            this.mark = mark;
            List<int[]> out = around(l, l.world.getViewDistance() + MORE);
            left.addAll(out);
            all = out.size();
        }

        void start() {
            Bukkit.getScheduler().runTaskTimer(plugin, task -> {
                // still being built (or pasted): its own work first
                if (!l.ready) return;
                int most = Bukkit.getOnlinePlayers().isEmpty() ? 6 : 2;
                while (running < most && !left.isEmpty()) one(left.poll());
                if (running > 0 || !left.isEmpty()) return;
                task.cancel();
                if (failed == 0) l.world.getPersistentDataContainer().set(key, PersistentDataType.INTEGER, mark);
                plugin.getLogger().info("Surroundings of the BedWars map " + l.world.getName() + ": " + all + " chunks in " + (System.currentTimeMillis() - since) / 1000 + " s" + (failed > 0 ? ", " + failed + " failed" : ""));
                next();
            }, 20L, 1L);
        }

        private void one(int[] c) {
            running++;
            // answered on the main thread
            l.world.getChunkAtAsync(c[0], c[1], true).whenComplete((chunk, err) -> {
                running--;
                if (err != null || chunk == null) failed++;
            });
        }
    }

    /** Every chunk seen from a base or the middle of the map, from the middle outwards. */
    static List<int[]> around(BwLayout l, int far) {
        List<int[]> at = new ArrayList<>();
        at.add(new int[]{0, 0});
        for (BwLayout.Base b : l.bases) at.add(new int[]{b.spawn()[0] >> 4, b.spawn()[2] >> 4});
        java.util.Map<Long, int[]> out = new java.util.HashMap<>();
        for (int[] a : at) for (int x = -far; x <= far; x++) for (int z = -far; z <= far; z++)
            out.putIfAbsent((long) (a[0] + x) << 32 | (a[1] + z) & 0xFFFFFFFFL, new int[]{a[0] + x, a[1] + z});
        List<int[]> list = new ArrayList<>(out.values());
        list.sort(Comparator.comparingInt(c -> c[0] * c[0] + c[1] * c[1]));
        return list;
    }
}
