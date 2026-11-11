package eu.theredline.core;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * The daily restart (config {@code restart.daily.enabled}, {@code restart.daily.hour}, default 4:00): half an hour
 * before, the usual restart countdown starts (boss bar, chat and a bell at 30, 15, 10, 5, 2 and 1 min); at the hour
 * the server is backed up (see {@link Backups}) and restarts right after. The next start tells the admins on Discord
 * that it went through and how the backup came out.
 */
public final class AutoRestart {
    static final int COUNTDOWN_MINUTES = 30;
    private final RedlineCore plugin;
    /** Written just before the stop, read and reported by the next start. */
    private final File note;
    private LocalDate planned;

    public AutoRestart(RedlineCore plugin) {
        this.plugin = plugin;
        this.note = new File(plugin.getDataFolder(), "auto-restart.txt");
    }

    public void start() {
        plugin.getConfig().addDefault("restart.daily.enabled", true);
        plugin.getConfig().addDefault("restart.daily.hour", 4);
        report();
        Bukkit.getScheduler().runTaskTimer(plugin, this::check, 20L * 30, 20L * 10);
    }

    public boolean enabled() {
        return plugin.getConfig().getBoolean("restart.daily.enabled", true);
    }

    private void check() {
        if (!enabled()) return;
        LocalDateTime now = LocalDateTime.now();
        LocalDateTime at = now.toLocalDate().atTime(plugin.getConfig().getInt("restart.daily.hour", 4), 0);
        long secs = Duration.between(now, at).getSeconds();
        // the countdown starts in the half hour before (a server started at 3:45 gets a shorter one)
        if (secs <= 0 || secs > COUNTDOWN_MINUTES * 60L || at.toLocalDate().equals(planned)) return;
        // a start within the last couple of minutes before the hour: no restart again right away
        if (secs < 120 && ManagementUptime.seconds() < 600) return;
        planned = at.toLocalDate();
        plugin.staffTools().planRestart(Lang.t(Bukkit.getConsoleSender(), "autorestart.by"), (int) secs, this::backupThenStop);
    }

    /** At the hour: the backup first, the restart as soon as it is written (or failed). */
    private void backupThenStop(Runnable stop) {
        for (Player o : Bukkit.getOnlinePlayers()) Lang.msg(o, "autorestart.backup");
        long t0 = System.currentTimeMillis();
        plugin.backups().run(Bukkit.getConsoleSender(), result -> {
            String[] parts = result.split("\\|", -1);
            String line = switch (parts[0]) {
                case "backup.done" -> "ok|" + parts[1] + "|" + parts[2] + "|" + parts[3];
                case "backup.running" -> "running";
                default -> "failed|" + (parts.length > 1 ? parts[1] : "?");
            };
            try {
                Files.writeString(note.toPath(), line + "\n" + System.currentTimeMillis() + "|" + (System.currentTimeMillis() - t0) / 1000, StandardCharsets.UTF_8);
            } catch (IOException ex) {
                plugin.getLogger().warning("Could not write auto-restart.txt: " + ex);
            }
            stop.run();
        });
    }

    /** After the restart: the admins hear it went through. */
    private void report() {
        if (!note.isFile()) return;
        try {
            String[] lines = Files.readString(note.toPath(), StandardCharsets.UTF_8).split("\n");
            String[] b = lines[0].trim().split("\\|", -1);
            long stoppedAt = lines.length > 1 ? Long.parseLong(lines[1].split("\\|")[0].trim()) : 0;
            String backup = switch (b[0]) {
                case "ok" -> "🗄 Záloha `" + b[1] + "` je hotová (" + b[2] + " MB, " + b[3] + " s), leží ve složce `backups` na VPS.";
                case "running" -> "🗄 Záloha už v tu chvíli běžela, nová se nedělala.";
                default -> "⚠️ **Záloha selhala:** " + (b.length > 1 ? b[1] : "?");
            };
            String down = stoppedAt > 0 ? " Server byl dole asi " + Math.max(1, (System.currentTimeMillis() - stoppedAt) / 1000) + " s." : "";
            plugin.health().alert("🔁 **Automatický restart proběhl.**" + down + "\n" + backup);
            plugin.getLogger().info("Daily restart done: " + lines[0].trim());
        } catch (IOException | RuntimeException ex) {
            plugin.getLogger().warning("Could not read auto-restart.txt: " + ex);
        }
        note.delete();
    }

    /** How long this server has been up (for the "just started" check). */
    private static final class ManagementUptime {
        static long seconds() {
            return java.lang.management.ManagementFactory.getRuntimeMXBean().getUptime() / 1000;
        }
    }
}
