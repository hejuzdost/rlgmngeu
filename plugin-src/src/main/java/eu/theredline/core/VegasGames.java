package eu.theredline.core;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.permissions.PermissionAttachment;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.zip.ZipFile;

/**
 * The casino's games come from the Vegas plugin (bought, by MineShimado): our stations in the casino open its games
 * with {@code /vegas game <game>}, bets are our coins (Vault, see VaultEconomy).
 * <ul>
 *   <li>Players may play only in the casino: the permissions to open games are given there and taken away elsewhere,
 *       and /vegas typed outside the casino is refused (the team excepted).</li>
 *   <li>Its config is set before it starts: Czech, coins (MONEY) instead of chips, no messages to ops.</li>
 * </ul>
 * No Vegas classes are used, so the core runs the same without it (the stations then say the games are off).
 */
public final class VegasGames implements Listener {
    private final RedlineCore plugin;
    private final Map<UUID, PermissionAttachment> granted = new ConcurrentHashMap<>();
    private static final String[] PERMS = {"vegas.commandgames", "vegas.all", "vegas.music"};

    public VegasGames(RedlineCore plugin) {
        this.plugin = plugin;
        configure();
    }

    public static boolean installed() {
        return Bukkit.getPluginManager().isPluginEnabled("Vegas");
    }

    /** Opens one game of the casino for the player. */
    public void play(Player p, String game) {
        if (!installed()) {
            Lang.msg(p, "casino.vegas.off");
            return;
        }
        if (plugin.busy(p) || !plugin.casino().isCasino(p.getWorld())) return;
        PermissionAttachment a = granted.computeIfAbsent(p.getUniqueId(), u -> p.addAttachment(plugin));
        for (String perm : PERMS) a.setPermission(perm, true);
        p.performCommand("vegas game " + game);
    }

    private void revoke(Player p) {
        PermissionAttachment a = granted.remove(p.getUniqueId());
        if (a != null) try { p.removeAttachment(a); } catch (IllegalArgumentException ignored) { }
    }

    @EventHandler
    public void onWorld(PlayerChangedWorldEvent e) {
        if (!plugin.casino().isCasino(e.getPlayer().getWorld())) revoke(e.getPlayer());
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        revoke(e.getPlayer());
    }

    /** /vegas and /games only in the casino (the team may use them anywhere). */
    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onCommand(PlayerCommandPreprocessEvent e) {
        String label = e.getMessage().substring(1).trim().split("\\s+")[0].toLowerCase(Locale.ROOT);
        if (label.contains(":")) label = label.substring(label.indexOf(':') + 1);
        if (!label.equals("vegas") && !label.equals("games")) return;
        Player p = e.getPlayer();
        if (Rank.level(p) >= Rank.ADMINISTRATOR || plugin.casino().isCasino(p.getWorld())) return;
        e.setCancelled(true);
        Lang.msg(p, "casino.vegas.only");
    }

    // ---------------------------------------------------------------- its config, before it starts

    /** The settings of ours in plugins/Vegas/config.yml (made from the jar's own when it isn't there yet). */
    private void configure() {
        File cfg = new File(plugin.getDataFolder().getParentFile(), "Vegas/config.yml");
        try {
            String text;
            if (cfg.isFile()) text = Files.readString(cfg.toPath(), StandardCharsets.UTF_8);
            else {
                text = fromJar();
                if (text == null) return;
                cfg.getParentFile().mkdirs();
            }
            String now = text
                    .replaceFirst("(?m)^Language: '[a-z]+'", "Language: 'cz'")
                    .replaceFirst("(?m)^What will be used as chips: '[A-Z]+'", "What will be used as chips: 'MONEY'")
                    .replaceFirst("(?m)^Send message to op \\(discord support\\): true", "Send message to op (discord support): false")
                    .replaceFirst("(?m)^Use vegas economy: true", "Use vegas economy: false");
            if (!now.equals(text) || !cfg.isFile()) Files.writeString(cfg.toPath(), now, StandardCharsets.UTF_8);
        } catch (IOException ex) {
            plugin.getLogger().warning("Could not set up the Vegas config: " + ex.getMessage());
        }
    }

    /** The default config.yml from the Vegas jar in plugins/. */
    private String fromJar() throws IOException {
        File[] jars = plugin.getDataFolder().getParentFile().listFiles((d, n) -> n.toLowerCase(Locale.ROOT).startsWith("vegas") && n.endsWith(".jar"));
        if (jars == null || jars.length == 0) return null;
        try (ZipFile z = new ZipFile(jars[0])) {
            var entry = z.getEntry("config.yml");
            if (entry == null) return null;
            try (InputStream in = z.getInputStream(entry)) {
                return new String(in.readAllBytes(), StandardCharsets.UTF_8);
            }
        }
    }
}
