package eu.theredline.core;

import org.bukkit.Difficulty;
import org.bukkit.GameRules;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.WorldCreator;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;

/** Empty worlds for minigames and attractions, built by code. */
public final class Worlds {
    private Worlds() {}

    /** A void world with no mobs, weather, damage or block changes, frozen at {@code time}. */
    public static World arena(String name, long time) {
        World w = new WorldCreator(name).generator(new VoidGenerator()).generateStructures(false).createWorld();
        w.setGameRule(GameRules.ADVANCE_TIME, false);
        w.setGameRule(GameRules.ADVANCE_WEATHER, false);
        w.setGameRule(GameRules.SPAWN_MOBS, false);
        w.setGameRule(GameRules.SPAWN_MONSTERS, false);
        w.setGameRule(GameRules.SPAWN_PATROLS, false);
        w.setGameRule(GameRules.SPAWN_PHANTOMS, false);
        w.setGameRule(GameRules.SPAWN_WANDERING_TRADERS, false);
        w.setGameRule(GameRules.FALL_DAMAGE, false);
        w.setGameRule(GameRules.FIRE_DAMAGE, false);
        w.setGameRule(GameRules.DROWNING_DAMAGE, false);
        w.setGameRule(GameRules.MOB_GRIEFING, false);
        w.setGameRule(GameRules.PROJECTILES_CAN_BREAK_BLOCKS, false);
        w.setGameRule(GameRules.RANDOM_TICK_SPEED, 0);
        w.setGameRule(GameRules.FIRE_SPREAD_RADIUS_AROUND_PLAYER, 0);
        w.setGameRule(GameRules.KEEP_INVENTORY, true);
        w.setGameRule(GameRules.IMMEDIATE_RESPAWN, true);
        w.setGameRule(GameRules.PVP, false);
        w.setDifficulty(Difficulty.PEACEFUL);
        w.setTime(time);
        w.setStorm(false);
        return w;
    }

    /**
     * Work on a map in pieces: all at once while the server starts ({@code now}), else about 15 ms a tick, so that a
     * second server of a game opening in the evening doesn't stop everybody who is playing.
     */
    public static void spread(Plugin plugin, java.util.List<Runnable> jobs, boolean now, Runnable done) {
        if (now) {
            jobs.forEach(Runnable::run);
            done.run();
            return;
        }
        java.util.Iterator<Runnable> it = java.util.List.copyOf(jobs).iterator();
        org.bukkit.Bukkit.getScheduler().runTaskTimer(plugin, task -> {
            long until = System.nanoTime() + 15_000_000L;
            while (it.hasNext() && System.nanoTime() < until) it.next().run();
            if (it.hasNext()) return;
            task.cancel();
            done.run();
        }, 1L, 1L);
    }

    /**
     * Keeps a chunk loaded, reading it from the disk beside the main thread: World.addPluginChunkTicket alone waits for it,
     * and a map of a few hundred chunks stood the whole server still. The ticket is only taken when {@code still} holds.
     */
    public static java.util.concurrent.CompletableFuture<Void> hold(Plugin plugin, World w, int cx, int cz, java.util.function.BooleanSupplier still) {
        return w.getChunkAtAsync(cx, cz).thenAccept(c -> {
            if (c != null && plugin.isEnabled() && still.getAsBoolean()) w.addPluginChunkTicket(cx, cz, plugin);
        });
    }

    /**
     * {@link #hold} for a whole map: a few chunks a tick, because asking for a hundred at once is a stutter by itself.
     * Done when all of them are there, or as soon as nobody needs them any more.
     */
    public static java.util.concurrent.CompletableFuture<Void> holdAll(Plugin plugin, World w, int cx0, int cx1, int cz0, int cz1, java.util.function.BooleanSupplier still) {
        java.util.ArrayDeque<int[]> ask = new java.util.ArrayDeque<>();
        for (int cx = cx0; cx <= cx1; cx++) for (int cz = cz0; cz <= cz1; cz++) ask.add(new int[]{cx, cz});
        java.util.List<java.util.concurrent.CompletableFuture<Void>> asked = new java.util.ArrayList<>();
        java.util.concurrent.CompletableFuture<Void> done = new java.util.concurrent.CompletableFuture<>();
        org.bukkit.Bukkit.getScheduler().runTaskTimer(plugin, task -> {
            if (!still.getAsBoolean()) {
                task.cancel();
                done.complete(null);
                return;
            }
            for (int i = 0; i < 12 && !ask.isEmpty(); i++) {
                int[] c = ask.poll();
                asked.add(hold(plugin, w, c[0], c[1], still));
            }
            if (!ask.isEmpty()) return;
            task.cancel();
            java.util.concurrent.CompletableFuture.allOf(asked.toArray(new java.util.concurrent.CompletableFuture[0])).whenComplete((v, ex) -> done.complete(null));
        }, 0L, 1L);
        return done;
    }

    /** True (and remembers it) when the world still needs building for {@code version}. */
    public static boolean needsBuild(Plugin plugin, World w, String key, int version) {
        NamespacedKey k = new NamespacedKey(plugin, key);
        Integer v = w.getPersistentDataContainer().get(k, PersistentDataType.INTEGER);
        if (v != null && v == version) return false;
        w.getPersistentDataContainer().set(k, PersistentDataType.INTEGER, version);
        return true;
    }
}
