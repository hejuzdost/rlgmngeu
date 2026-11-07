package eu.theredline.core;

import org.bukkit.Bukkit;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;

/**
 * A fresh start for Bublina Survival, once: its worlds, inventories, homes, land and everyone's ball progress.
 * Runs at startup before the worlds load; everything is moved to plugins/RedlineCore/backups/bublina-reset-*,
 * nothing is deleted. Raise {@link #VERSION} to wipe Bublina Survival again on the next start.
 */
final class BubbleReset {
    static final int VERSION = 1;

    private final RedlineCore plugin;
    private final boolean due;
    private File backup;

    BubbleReset(RedlineCore plugin) {
        this.plugin = plugin;
        this.due = plugin.getConfig().getInt("bublina.reset-version", 0) < VERSION;
    }

    /** Files: before the worlds and any data are loaded. */
    void files() {
        if (!due) return;
        backup = new File(plugin.getDataFolder(), "backups/bublina-reset-" + new SimpleDateFormat("yyyyMMdd-HHmm").format(new Date()));
        File main = Bukkit.getWorlds().get(0).getWorldFolder();
        for (String name : List.of(Survival.B_WORLD, Survival.B_NETHER, Survival.B_END, BubbleSpawn.WORLD)) {
            move(new File(main, "dimensions/minecraft/" + name), new File(backup, "worlds/" + name));
            move(new File(Bukkit.getWorldContainer(), name), new File(backup, "worlds-old/" + name));
        }
        File survival = new File(plugin.getDataFolder(), "survival");
        move(new File(survival, "bublina"), new File(backup, "survival-bublina"));
        File placed = new File(survival, "placed-blocks.txt");
        if (placed.exists()) {
            try {
                List<String> lines = Files.readAllLines(placed.toPath());
                backup.mkdirs();
                Files.write(new File(backup, "placed-blocks.txt").toPath(), lines);
                Files.write(placed.toPath(), lines.stream().filter(l -> !l.startsWith("bublina")).toList());
            } catch (IOException e) {
                plugin.getLogger().warning("Bublina reset: placed-blocks.txt: " + e.getMessage());
            }
        }
    }

    /** Data: once players, land and homes are loaded, before anyone joins. */
    void data() {
        if (!due) return;
        int balls = 0;
        for (PlayerData d : plugin.dataStore().all().values()) {
            if (d.bubbleLevel > 1 || d.bubbleXp > 0 || !d.bubbleOwned.isEmpty() || d.bubbleName != null || d.bubbleSkin != null) balls++;
            d.bubbleSkin = null;
            d.bubbleHat = null;
            d.bubbleTrail = null;
            d.bubbleLevel = 1;
            d.bubbleXp = 0;
            d.bubbleMinutes = 0;
            d.bubbleStage = 0;
            d.bubbleMood = 60;
            d.bubbleSeen = 0;
            d.bubbleTripEnd = 0;
            d.bubbleTripLen = 0;
            d.bubbleName = null;
            d.bubblePersonality = null;
            d.bubbleQuiet = false;
            d.bubbleOwned.clear();
            d.bubbleNotes.clear();
        }
        plugin.dataStore().markDirty();
        plugin.dataStore().save();
        int claims = plugin.claims().removeInWorlds("bublina");
        int places = plugin.extras().clearBubble();
        plugin.getConfig().set("bublina.reset-version", VERSION);
        plugin.saveConfig();
        plugin.getLogger().info("Bublina Survival reset: " + balls + " balls, " + claims + " claims, " + places + " homes/warps; the old data is in " + backup);
    }

    private void move(File from, File to) {
        if (!from.exists()) return;
        to.getParentFile().mkdirs();
        if (!from.renameTo(to)) plugin.getLogger().warning("Bublina reset: could not move " + from + " to " + to);
    }
}
