package eu.theredline.core;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.Snowable;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;

/**
 * Takes the Christmas 2026 decorations off the lobby, once: the snow and the trees were noted in
 * christmas-restore.yml with the blocks that stood there before them. Afterwards the file and the old settings are gone.
 */
final class SeasonCleanup {
    private SeasonCleanup() {}

    static void run(RedlineCore plugin) {
        var cfg = plugin.getConfig();
        boolean changed = false;
        for (String key : new String[]{"lobby.christmas", "crate.christmas-price", "crate.christmas-enabled"})
            if (cfg.isSet(key)) {
                cfg.set(key, null);
                changed = true;
            }
        if (changed) plugin.saveConfig();

        File file = new File(plugin.getDataFolder(), "christmas-restore.yml");
        if (!file.exists()) return;
        YamlConfiguration y = YamlConfiguration.loadConfiguration(file);
        // a lobby laid again since then has no snow or trees, and the noted blocks are not its own
        boolean same = y.getInt("lobby-version") == LobbyBuilder.VERSION
                && (!"plaza".equals(y.getString("layout", "islands")) || y.getInt("plaza-version", 1) == Hub.VERSION);
        if (same) {
            World w = plugin.lobby().world();
            int back = 0, kept = 0;
            for (String line : y.getStringList("blocks")) {
                int i = line.indexOf(' ');
                if (i < 0) continue;
                String[] p = line.substring(0, i).split(",");
                Block b = w.getBlockAt(Integer.parseInt(p[0]), Integer.parseInt(p[1]), Integer.parseInt(p[2]));
                // something built there by hand since then stays
                if (decoration(b.getType())) {
                    b.setBlockData(Bukkit.createBlockData(line.substring(i + 1)), false);
                    // the grass under a layer of snow may have turned white
                    Block under = b.getRelative(BlockFace.DOWN);
                    if (under.getBlockData() instanceof Snowable g && g.isSnowy() && !b.getType().name().startsWith("SNOW")) {
                        g.setSnowy(false);
                        under.setBlockData(g, false);
                    }
                    back++;
                } else if (!b.getType().isAir()) kept++;
            }
            plugin.getLogger().info("Christmas decorations removed: " + back + " blocks put back, " + kept + " left as they are now");
        }
        if (!file.delete()) plugin.getLogger().warning("Could not delete " + file.getName());
    }

    /** What the decorations were made of. */
    private static boolean decoration(Material m) {
        return switch (m) {
            case SNOW, SNOW_BLOCK, CARVED_PUMPKIN, SPRUCE_LOG, SPRUCE_LEAVES, RED_CONCRETE, GOLD_BLOCK, BLUE_CONCRETE, WHITE_CONCRETE, PURPLE_CONCRETE,
                 SHROOMLIGHT, SEA_LANTERN, GLOWSTONE -> true;
            default -> false;
        };
    }
}
