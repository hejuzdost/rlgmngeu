package eu.theredline.core;

import org.bukkit.Bukkit;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;

import java.io.File;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Offers AuthMe's /premium (no more /login) to players who own their name on Mojang. Only shown to someone who just
 * logged in with a password (a premium account already in premium mode is let in without one), only when the nick is
 * a bought Minecraft account, at most every 3 days and 4 times in all, and never again after /premium.
 * The text tells warez players to leave it alone; AuthMe checks it anyway (a failed check keeps the password login).
 */
public final class PremiumHint implements Listener {
    private static final long EVERY = 3L * 86_400_000L;
    private static final int TIMES = 4;

    private final RedlineCore plugin;
    private final File file;
    private final YamlConfiguration y;
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();
    /** Name (lower case) -> owned on Mojang, for this run. */
    private final Map<String, Boolean> owned = new ConcurrentHashMap<>();

    public PremiumHint(RedlineCore plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "premium-hint.yml");
        this.y = YamlConfiguration.loadConfiguration(file);
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onCommand(PlayerCommandPreprocessEvent e) {
        Player p = e.getPlayer();
        String cmd = e.getMessage().toLowerCase().split(" ")[0];
        String key = p.getUniqueId().toString();
        if (cmd.equals("/premium") || cmd.equals("/authme:premium")) {
            y.set(key + ".done", true);
            save();
            return;
        }
        if (!(cmd.equals("/login") || cmd.equals("/l") || cmd.equals("/log") || cmd.equals("/register") || cmd.equals("/reg"))) return;
        if (y.getBoolean(key + ".done") || y.getInt(key + ".n") >= TIMES || System.currentTimeMillis() - y.getLong(key + ".t") < EVERY) return;
        // a moment later: did the password work?
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (!p.isOnline() || !plugin.accounts().authenticated(p)) return;
            String name = p.getName();
            Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
                if (!ownsName(name)) return;
                Bukkit.getScheduler().runTaskLater(plugin, () -> offer(p), 20L * 4);
            });
        }, 40L);
    }

    private void offer(Player p) {
        if (!p.isOnline()) return;
        String key = p.getUniqueId().toString();
        y.set(key + ".n", y.getInt(key + ".n") + 1);
        y.set(key + ".t", System.currentTimeMillis());
        save();
        p.sendMessage(Text.mm(" "));
        Lang.msg(p, "premium.hint");
        p.sendMessage(Text.mm(" "));
        Sfx.play(p, Sfx.LEVELUP, 0.5f, 1.6f);
    }

    /** True when Mojang knows this exact name (a bought account). Any error counts as no. */
    private boolean ownsName(String name) {
        Boolean known = owned.get(name.toLowerCase());
        if (known != null) return known;
        boolean yes = false;
        try {
            HttpResponse<String> r = http.send(HttpRequest.newBuilder(URI.create("https://api.mojang.com/users/profiles/minecraft/" + name))
                    .timeout(Duration.ofSeconds(5)).GET().build(), HttpResponse.BodyHandlers.ofString());
            yes = r.statusCode() == 200 && r.body().toLowerCase().replace(" ", "").contains("\"name\":\"" + name.toLowerCase() + "\"");
        } catch (IOException | RuntimeException e) {
            return false;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return false;
        }
        owned.put(name.toLowerCase(), yes);
        return yes;
    }

    private void save() {
        try {
            y.save(file);
        } catch (IOException e) {
            plugin.getLogger().warning("Could not save premium-hint.yml: " + e.getMessage());
        }
    }
}
