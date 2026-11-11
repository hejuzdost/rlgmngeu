package eu.theredline.core;

import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.command.CommandSender;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/**
 * Automatic backups: once a day (at {@code backups.hour}, default 4 in the morning) and on
 * {@code /redline backup}. All worlds are saved, copied while autosave is paused, then zipped in the
 * background into {@code backups/} next to the server. The newest {@code backups.keep} (3) stay.
 */
public final class Backups {
    private static final DateTimeFormatter NAME = DateTimeFormatter.ofPattern("yyyy-MM-dd_HH-mm");
    /** Never copied: the backups themselves, caches, libraries and logs. */
    private static final Set<String> SKIP = Set.of("backups", "cache", "libraries", "versions", "java", "logs", "crash-reports", "spark");

    private final RedlineCore plugin;
    private final File root, dir;
    private volatile boolean running;
    private int lastDay = -1;

    public Backups(RedlineCore plugin) {
        this.plugin = plugin;
        this.root = Bukkit.getWorldContainer().getAbsoluteFile();
        this.dir = new File(root, "backups");
    }

    public void start() {
        plugin.getConfig().addDefault("backups.hour", 4);
        plugin.getConfig().addDefault("backups.keep", 3);
        // checked every minute: the first check after the backup hour each day starts one
        Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            LocalDateTime now = LocalDateTime.now();
            // the daily restart makes its own backup just before it; this one only if none was made today
            if (now.getHour() == plugin.getConfig().getInt("backups.hour", 4) && now.getDayOfYear() != lastDay && !running && !doneToday()) {
                lastDay = now.getDayOfYear();
                run(Bukkit.getConsoleSender());
            }
        }, 20L * 60, 20L * 60);
    }

    public boolean running() {
        return running;
    }

    /** A backup made today (its name starts with today's date). */
    public boolean doneToday() {
        String today = "rlgmng-" + java.time.LocalDate.now() + "_";
        File[] zips = dir.listFiles((d, n) -> n.startsWith(today) && n.endsWith(".zip"));
        return zips != null && zips.length > 0;
    }

    public void run(CommandSender by) {
        run(by, null);
    }

    /** {@code done} gets the outcome ("backup.done|name|MB|s", "backup.failed|why" or "backup.running") on the main thread. */
    public void run(CommandSender by, java.util.function.Consumer<String> done) {
        if (running) {
            Lang.msg(by, "backup.running");
            if (done != null) done.accept("backup.running");
            return;
        }
        running = true;
        long t0 = System.currentTimeMillis();
        plugin.dataStore().save();
        for (World w : Bukkit.getWorlds()) {
            w.save();
            w.setAutoSave(false);
        }
        String name = "rlgmng-" + LocalDateTime.now().format(NAME);
        File staging = new File(dir, name + ".tmp");
        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
            String result;
            try {
                // 1) quick copy while nothing is written to disk
                copyTree(root.toPath(), staging.toPath());
                Bukkit.getScheduler().runTask(plugin, () -> { for (World w : Bukkit.getWorlds()) w.setAutoSave(true); });
                // 2) zip the copy at leisure
                File zip = new File(dir, name + ".zip");
                zipTree(staging.toPath(), zip);
                deleteTree(staging.toPath());
                prune();
                result = "backup.done|" + zip.getName() + "|" + (zip.length() / 1024 / 1024) + "|" + (System.currentTimeMillis() - t0) / 1000;
                plugin.getLogger().info("Backup written: " + zip.getAbsolutePath());
            } catch (Exception ex) {
                Bukkit.getScheduler().runTask(plugin, () -> { for (World w : Bukkit.getWorlds()) w.setAutoSave(true); });
                try { deleteTree(staging.toPath()); } catch (IOException ignored) {}
                result = "backup.failed|" + ex.getMessage();
                plugin.health().alert("🗄 **Záloha selhala:** " + ex.getMessage());
                plugin.getLogger().warning("Backup failed: " + ex);
            }
            String msg = result;
            running = false;
            Bukkit.getScheduler().runTask(plugin, () -> {
                // "key|arg|arg...", shown in each reader's language
                String[] parts = msg.split("\\|", -1);
                Object[] args = java.util.Arrays.copyOfRange(parts, 1, parts.length);
                Lang.msg(by, parts[0], args);
                if (by != Bukkit.getConsoleSender()) Lang.msg(Bukkit.getConsoleSender(), parts[0], args);
                if (done != null) done.accept(msg);
            });
        });
    }

    /** The worlds (their folders), plugin data and the server's settings files. */
    private boolean include(Path rel) {
        String first = rel.getName(0).toString();
        if (SKIP.contains(first)) return false;
        if (rel.getNameCount() == 1) {
            File f = root.toPath().resolve(rel).toFile();
            if (f.isFile()) return first.endsWith(".json") || first.endsWith(".properties") || first.endsWith(".yml") || first.endsWith(".png");
            return true;
        }
        String name = rel.getFileName().toString();
        if (name.endsWith(".jar") || name.equals("session.lock")) return false;
        return true;
    }

    private void copyTree(Path from, Path to) throws IOException {
        try (Stream<Path> s = Files.walk(from)) {
            for (Path p : (Iterable<Path>) s::iterator) {
                if (p.equals(from)) continue;
                Path rel = from.relativize(p);
                if (!include(rel)) continue;
                Path target = to.resolve(rel);
                if (Files.isDirectory(p)) Files.createDirectories(target);
                else {
                    Files.createDirectories(target.getParent());
                    try {
                        Files.copy(p, target, StandardCopyOption.REPLACE_EXISTING);
                    } catch (IOException locked) {
                        // a file another program holds open is skipped, not the whole backup
                        plugin.getLogger().warning("Backup skipped " + rel + ": " + locked.getMessage());
                    }
                }
            }
        }
    }

    private static void zipTree(Path from, File zip) throws IOException {
        File part = new File(zip.getPath() + ".part");
        try (ZipOutputStream out = new ZipOutputStream(Files.newOutputStream(part.toPath())); Stream<Path> s = Files.walk(from)) {
            out.setLevel(6);
            byte[] buf = new byte[1 << 16];
            for (Path p : (Iterable<Path>) s::iterator) {
                if (Files.isDirectory(p)) continue;
                out.putNextEntry(new ZipEntry(from.relativize(p).toString().replace('\\', '/')));
                try (InputStream in = Files.newInputStream(p)) {
                    int n;
                    while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
                }
                out.closeEntry();
            }
        }
        Files.move(part.toPath(), zip.toPath(), StandardCopyOption.REPLACE_EXISTING);
    }

    private static void deleteTree(Path p) throws IOException {
        if (!Files.exists(p)) return;
        try (Stream<Path> s = Files.walk(p)) {
            List<Path> all = new ArrayList<>(s.toList());
            all.sort(Comparator.reverseOrder());
            for (Path x : all) Files.deleteIfExists(x);
        }
    }

    /** Keeps the newest backups only. */
    private void prune() {
        File[] zips = dir.listFiles((d, n) -> n.startsWith("rlgmng-") && n.endsWith(".zip"));
        if (zips == null) return;
        Arrays.sort(zips, Comparator.comparing(File::getName).reversed());
        int keep = Math.max(1, plugin.getConfig().getInt("backups.keep", 3));
        for (int i = keep; i < zips.length; i++) if (zips[i].delete()) plugin.getLogger().info("Old backup removed: " + zips[i].getName());
    }

    /** The backups on disk, newest first (for /redline backup list). */
    public List<String> list() {
        File[] zips = dir.listFiles((d, n) -> n.endsWith(".zip"));
        if (zips == null) return List.of();
        Arrays.sort(zips, Comparator.comparing(File::getName).reversed());
        List<String> l = new ArrayList<>();
        for (File f : zips) l.add(f.getName() + " (" + f.length() / 1024 / 1024 + " MB)");
        return l;
    }
}
