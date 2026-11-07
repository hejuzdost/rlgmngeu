package eu.theredline.core;

import org.bukkit.Bukkit;

import java.io.File;
import java.io.IOException;
import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedQueue;

/**
 * Tells the admins on Discord when the server is in trouble: low TPS, memory running out, little disk left, a backup
 * that failed or didn't happen, a previous run that ended without a proper stop. A crash can't report itself, so that
 * one is told at the next start.
 */
public final class ServerHealth {
    private static final double LOW_TPS = 15;
    private static final int LOW_TPS_SECONDS = 60, FULL_MEMORY_PERCENT = 92, FULL_MEMORY_SECONDS = 120;
    private static final long SAME_ALERT_MS = 15 * 60_000L, BACKUP_ALERT_MS = 12 * 3_600_000L, BACKUP_MAX_AGE_MS = 26 * 3_600_000L, LOW_DISK_BYTES = 5L << 30;
    private static final int CHECK_SECONDS = 10;

    private final RedlineCore plugin;
    private final File marker;
    private final Queue<String> waiting = new ConcurrentLinkedQueue<>();
    private int lowTps, fullMemory;
    private boolean tpsAlerted;
    private long tpsAt, memoryAt, diskAt, backupAt;

    public ServerHealth(RedlineCore plugin) {
        this.plugin = plugin;
        this.marker = new File(plugin.getDataFolder(), ".running");
    }

    public void start() {
        if (marker.exists()) alert("💥 **Server se minule neukončil správně.** Spadl, nebo se vypnul počítač. Mrkni do `logs` a `crash-reports`.");
        try {
            marker.getParentFile().mkdirs();
            marker.createNewFile();
        } catch (IOException ex) {
            plugin.getLogger().warning("Could not write the running marker: " + ex);
        }
        // the first minutes after a start are always slow
        Bukkit.getScheduler().runTaskTimer(plugin, this::check, 20L * 180, 20L * CHECK_SECONDS);
        Bukkit.getScheduler().runTaskTimer(plugin, this::send, 20L * 5, 20L * 5);
    }

    /** A proper stop: the next start has nothing to report. */
    public void cleanStop() {
        marker.delete();
    }

    /** Any thread. Goes out as soon as the bot is connected. */
    public void alert(String text) {
        waiting.add(text);
    }

    private void send() {
        DiscordBot bot = plugin.discord();
        if (bot == null || !bot.ready) return;
        for (String s = waiting.poll(); s != null; s = waiting.poll()) bot.adminAlert(s);
    }

    private void check() {
        long now = System.currentTimeMillis();
        double tps = Bukkit.getTPS()[0];
        if (tps < LOW_TPS) {
            lowTps += CHECK_SECONDS;
            if (lowTps >= LOW_TPS_SECONDS && now - tpsAt > SAME_ALERT_MS) {
                tpsAt = now;
                tpsAlerted = true;
                alert(String.format(java.util.Locale.ROOT, "🐌 **Server laguje:** TPS %.1f, hráčů online %d.", tps, Bukkit.getOnlinePlayers().size()));
            }
        } else {
            if (tpsAlerted && tps >= 18) {
                tpsAlerted = false;
                alert(String.format(java.util.Locale.ROOT, "✅ TPS je zase v pořádku (%.1f).", tps));
            }
            lowTps = 0;
        }
        Runtime rt = Runtime.getRuntime();
        long used = rt.totalMemory() - rt.freeMemory();
        long percent = used * 100 / rt.maxMemory();
        if (percent >= FULL_MEMORY_PERCENT) {
            fullMemory += CHECK_SECONDS;
            if (fullMemory >= FULL_MEMORY_SECONDS && now - memoryAt > SAME_ALERT_MS) {
                memoryAt = now;
                alert("🧠 **Dochází paměť:** " + (used >> 20) + " / " + (rt.maxMemory() >> 20) + " MB (" + percent + " %) už přes " + FULL_MEMORY_SECONDS / 60 + " minuty.");
            }
        } else fullMemory = 0;
        File root = Bukkit.getWorldContainer().getAbsoluteFile();
        long free = root.getUsableSpace();
        if (free > 0 && free < LOW_DISK_BYTES && now - diskAt > BACKUP_ALERT_MS) {
            diskAt = now;
            alert("💾 **Dochází místo na disku:** zbývá " + (free >> 30) + " GB.");
        }
        checkBackups(root, now);
    }

    private void checkBackups(File root, long now) {
        File[] zips = new File(root, "backups").listFiles((d, n) -> n.endsWith(".zip"));
        long newest = 0;
        if (zips != null) for (File f : zips) newest = Math.max(newest, f.lastModified());
        if (now - newest > BACKUP_MAX_AGE_MS && now - backupAt > BACKUP_ALERT_MS) {
            backupAt = now;
            alert(newest == 0 ? "🗄 **Neexistuje žádná záloha serveru!** Automatická se dělá jen když server běží ve 4:00. Spusť ji přes `/redline backup`."
                    : "🗄 **Poslední záloha je stará " + (now - newest) / 3_600_000L + " hodin.** Automatická se dělá jen když server běží ve 4:00. Spusť ji přes `/redline backup`.");
        }
    }
}
