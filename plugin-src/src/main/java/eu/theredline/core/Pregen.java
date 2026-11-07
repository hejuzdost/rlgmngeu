package eu.theredline.core;

import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.command.CommandSender;
import org.bukkit.scheduler.BukkitTask;

import java.util.concurrent.atomic.AtomicInteger;

/**
 * {@code /redline pregen <world> <radius>}: generates every chunk within {@code radius} blocks of the
 * world spawn ahead of time, a few at a time, so players exploring don't lag the server.
 * Slows down by itself when the server is struggling; {@code /redline pregen stop} stops it.
 */
public final class Pregen {
    private final RedlineCore plugin;
    private BukkitTask task;

    public Pregen(RedlineCore plugin) {
        this.plugin = plugin;
    }

    public void command(CommandSender s, String[] a) {
        if (a.length >= 2 && a[1].equalsIgnoreCase("stop")) {
            if (task != null) task.cancel();
            task = null;
            Lang.msg(s, "pregen.stopped");
            return;
        }
        if (a.length < 3) {
            Lang.msg(s, "pregen.usage");
            return;
        }
        World w = Bukkit.getWorld(a[1]);
        if (w == null) { Lang.msg(s, "cmd.noworld", a[1]); return; }
        int radius;
        try { radius = Math.min(10_000, Integer.parseInt(a[2])); } catch (NumberFormatException ex) { Lang.msg(s, "pregen.radius"); return; }
        if (task != null) { Lang.msg(s, "pregen.busy"); return; }
        start(s, w, radius);
    }

    private void start(CommandSender s, World w, int radius) {
        int cx = w.getSpawnLocation().getBlockX() >> 4, cz = w.getSpawnLocation().getBlockZ() >> 4, r = (radius >> 4) + 1;
        int side = 2 * r + 1, total = side * side;
        // walk outwards in a square spiral so the area near spawn is done first
        int[][] order = new int[total][];
        int x = 0, z = 0, dx = 0, dz = -1;
        for (int i = 0; i < total; i++) {
            order[i] = new int[]{cx + x, cz + z};
            if (x == z || (x < 0 && x == -z) || (x > 0 && x == 1 - z)) { int t = dx; dx = -dz; dz = t; }
            x += dx;
            z += dz;
        }
        AtomicInteger next = new AtomicInteger(), done = new AtomicInteger(), busy = new AtomicInteger();
        long t0 = System.currentTimeMillis();
        Lang.msg(s, "pregen.start", total, w.getName(), radius);
        task = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            double tps = Bukkit.getTPS()[0];
            int batch = tps > 19 ? 16 : tps > 17 ? 6 : tps > 15 ? 2 : 0;
            for (int i = 0; i < batch && busy.get() < 32 && next.get() < total; i++) {
                int[] c = order[next.getAndIncrement()];
                busy.incrementAndGet();
                w.getChunkAtAsync(c[0], c[1], true).whenComplete((chunk, err) -> {
                    busy.decrementAndGet();
                    int n = done.incrementAndGet();
                    if (n % 500 == 0 || n == total) {
                        long secs = (System.currentTimeMillis() - t0) / 1000;
                        plugin.getLogger().info("Pregen " + w.getName() + ": " + n + "/" + total + " chunks (" + (n * 100 / total) + "%, " + secs + " s)");
                    }
                });
            }
            if (done.get() >= total) {
                task.cancel();
                task = null;
                w.save();
                Lang.msg(s, "pregen.done", w.getName(), total, (System.currentTimeMillis() - t0) / 1000);
            }
        }, 1L, 1L);
    }
}
