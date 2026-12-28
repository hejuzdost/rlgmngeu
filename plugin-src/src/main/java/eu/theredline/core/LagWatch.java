package eu.theredline.core;

import org.bukkit.Bukkit;
import org.bukkit.GameRules;
import org.bukkit.World;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.world.WorldLoadEvent;

import java.util.Set;

/**
 * Two things against stutter. The locator bar (the dots of other players over the hotbar) is off everywhere but in the
 * survival worlds: every step of every player was worked out for every other one, and in the games it gave away where
 * people hide. And when the server does stand still, the log says for how long and what it was doing.
 */
final class LagWatch implements Listener {
    /** Where the dots are part of the game. */
    private static final Set<String> LOCATOR = Set.of("survival", "survival_nether", "survival_the_end", "bublina", "bublina_nether", "bublina_the_end", "skyblock");
    /** Longer than this between two ticks is a stutter players feel; at most one line in REST_MS. */
    private static final long SLOW_MS = 300, REST_MS = 10_000, STEP_MS = 50;

    private final RedlineCore plugin;
    private volatile long beat;

    LagWatch(RedlineCore plugin) {
        this.plugin = plugin;
        for (World w : Bukkit.getWorlds()) locator(w);
        Thread main = Thread.currentThread();
        // the first minute after a start is always slow
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            beat = System.nanoTime();
            Bukkit.getScheduler().runTaskTimer(plugin, () -> beat = System.nanoTime(), 1L, 1L);
            Thread t = new Thread(() -> watch(main), "RedlineCore lag watch");
            t.setDaemon(true);
            t.start();
        }, 20L * 60);
    }

    @EventHandler
    public void onWorld(WorldLoadEvent e) {
        locator(e.getWorld());
    }

    private static void locator(World w) {
        if (!LOCATOR.contains(w.getName())) w.setGameRule(GameRules.LOCATOR_BAR, false);
    }

    private void watch(Thread main) {
        long slowBeat = 0, last = System.nanoTime(), told = 0, paused = 0;
        String doing = null;
        while (plugin.isEnabled()) {
            try {
                Thread.sleep(STEP_MS);
            } catch (InterruptedException ex) {
                return;
            }
            long now = System.nanoTime(), b = beat;
            // this thread does nothing but sleep: when it overslept, everything stood (the memory being cleaned, a busy VPS)
            long over = (now - last) / 1_000_000 - STEP_MS;
            last = now;
            if (doing != null && b != slowBeat) {
                long ms = (b - slowBeat) / 1_000_000;
                if (now - told > REST_MS * 1_000_000 || ms > 1000) {
                    told = now;
                    plugin.getLogger().warning("Stutter: the server stood for " + ms + " ms with " + Bukkit.getOnlinePlayers().size() + " players"
                            + (paused > ms / 2 ? ", the whole process was paused (memory clean-up or a busy VPS)" : ", doing: " + doing));
                }
                doing = null;
            }
            if (b != slowBeat) paused = 0;
            if (over > STEP_MS) paused += over;
            if ((now - b) / 1_000_000 > SLOW_MS && (doing == null || b != slowBeat)) {
                slowBeat = b;
                doing = where(main.getStackTrace());
            } else if (doing == null) slowBeat = b;
        }
    }

    /** The innermost few calls and the innermost ones of our own code. */
    private static String where(StackTraceElement[] stack) {
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < Math.min(4, stack.length); i++) out.append(i == 0 ? "" : " < ").append(call(stack[i]));
        int own = 0;
        for (StackTraceElement e : stack)
            if (e.getClassName().startsWith("eu.theredline") && own++ < 5) out.append(own == 1 ? " | plugin: " : " < ").append(call(e));
        if (own == 0) for (int i = 4; i < Math.min(14, stack.length); i++) out.append(" < ").append(call(stack[i]));
        return out.toString();
    }

    private static String call(StackTraceElement e) {
        String c = e.getClassName();
        return c.substring(c.lastIndexOf('.') + 1) + "." + e.getMethodName() + ":" + e.getLineNumber();
    }
}
