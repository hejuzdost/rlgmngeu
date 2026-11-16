package eu.theredline.core;

import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Properties;
import java.util.regex.Pattern;

/**
 * A fresh start for everybody, done once at server start when the file "reset-players.flag" lies in the plugin's folder,
 * before any world or player data is loaded. Everyone keeps only their rank, their Discord link and their AuthMe login
 * (AuthMe's data isn't touched). Bans, reports and bug reports stay too, as they aren't player progress. Survival, Bublina and
 * Skyblock worlds start anew; their spawns stay. Nothing is deleted: it all moves to backups/player-reset-[time].
 */
final class PlayerReset {
    static final String FLAG = "reset-players.flag";
    private static final Pattern UUID_KEY = Pattern.compile("[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}");
    /** What players built or owned: it all gets a new world. */
    private static final List<String> WORLDS = List.of("survival", "survival_nether", "survival_the_end", "bublina", "bublina_nether", "bublina_the_end", "skyblock");
    /** Whole folders and files of the plugin that hold nothing but player progress. */
    private static final List<String> PLUGIN_DATA = List.of("survival", "skyblock", "factory.yml", "factory-gangs.yml", "vip.yml", "staff-rewards.yml", "weekly-stats.yml",
            "parkour-weekly.yml", "parkour2-weekly.yml", "parkour3-weekly.yml", "blocklog.db", "blocklog.db-shm", "blocklog.db-wal");
    private static final List<String> VANILLA = List.of("advancements", "stats", "data");

    private PlayerReset() {}

    /** True when it ran. A failure leaves the flag in place, so the next start tries the rest. */
    static boolean runIfAsked(JavaPlugin plugin) {
        File data = plugin.getDataFolder(), flag = new File(data, FLAG);
        if (!flag.isFile()) return false;
        File root = data.getParentFile().getParentFile();
        File backup = new File(root, "backups/player-reset-" + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss")));
        var log = plugin.getLogger();
        log.warning("PLAYER RESET: starting, everything moved goes to " + backup);
        try {
            File level = new File(root, levelName(root));
            File pluginBackup = new File(backup, "RedlineCore");
            pluginBackup.mkdirs();
            trimPlayers(new File(data, "players.yml"), pluginBackup);
            for (String n : PLUGIN_DATA) move(new File(data, n), new File(pluginBackup, n));
            clearSection(new File(data, "discord-community.yml"), "xp", pluginBackup);
            clearSection(new File(data, "disasters/maps.yml"), "queue", pluginBackup);
            for (String w : WORLDS) move(new File(level, "dimensions/minecraft/" + w), new File(backup, "worlds/" + w));
            // the server made these folders before this runs and won't make them again: they have to stay, only empty
            for (String v : VANILLA) {
                File folder = new File(level, "players/" + v);
                move(folder, new File(backup, "vanilla/" + v));
                folder.mkdirs();
            }
            Files.delete(flag.toPath());
            log.warning("PLAYER RESET: done. Ranks, Discord links and AuthMe logins kept.");
        } catch (IOException | RuntimeException e) {
            log.severe("PLAYER RESET: failed, the next start tries again: " + e);
        }
        return true;
    }

    private static String levelName(File root) throws IOException {
        Properties p = new Properties();
        try (FileInputStream in = new FileInputStream(new File(root, "server.properties"))) {
            p.load(in);
        }
        return p.getProperty("level-name", "world");
    }

    private static void move(File from, File to) throws IOException {
        if (!from.exists()) return;
        to.getParentFile().mkdirs();
        Files.move(from.toPath(), to.toPath());
    }

    /** Everybody with a rank, a timed VIP or a Discord link stays, with nothing else; the rest are forgotten. */
    private static void trimPlayers(File file, File backupDir) throws IOException {
        if (!file.isFile()) return;
        Files.copy(file.toPath(), new File(backupDir, file.getName()).toPath());
        YamlConfiguration old = YamlConfiguration.loadConfiguration(file), now = new YamlConfiguration();
        for (String key : old.getKeys(false)) {
            ConfigurationSection s = old.getConfigurationSection(key);
            if (s == null || !UUID_KEY.matcher(key).matches()) {
                now.set(key, old.get(key));
                continue;
            }
            boolean vip = s.getLong("vip-until") > System.currentTimeMillis();
            String rank = s.getString("rank"), discord = s.getString("discord.id");
            if (rank == null && !vip && discord == null) continue;
            ConfigurationSection n = now.createSection(key);
            n.set("name", s.getString("name"));
            n.set("rank", rank);
            if (vip) {
                n.set("vip-until", s.getLong("vip-until"));
                n.set("vip-rank", s.getString("vip-rank"));
            }
            n.set("discord.id", discord);
            n.set("discord.rewarded", s.getBoolean("discord.rewarded") ? true : null);
        }
        now.save(file);
    }

    private static void clearSection(File file, String key, File backupDir) throws IOException {
        if (!file.isFile()) return;
        File to = new File(backupDir, file.getName());
        if (!to.exists()) Files.copy(file.toPath(), to.toPath());
        YamlConfiguration y = YamlConfiguration.loadConfiguration(file);
        y.set(key, null);
        y.save(file);
    }
}
