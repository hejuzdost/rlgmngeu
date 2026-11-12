package eu.theredline.core;

import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerGameModeChangeEvent;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;

/**
 * The moments after a round: typing GG when a game ends pays 25 coins (once per game), and a player who
 * is out of a game and left watching gets a chat message with "find a new game" and "back to the lobby".
 */
public final class AfterGame implements Listener {
    private static final Pattern GG = Pattern.compile("(?i)^\\s*(g+\\s*g+|good\\s*game)[\\s!.]*$");
    private static final int GG_COINS = 25;
    private static final long GG_WINDOW_MS = 30_000;

    private final RedlineCore plugin;
    /** Who may still say GG, and until when. */
    private final Map<UUID, Long> gg = new ConcurrentHashMap<>();
    /** When we last told a player they were out (no double messages). */
    private final Map<UUID, Long> told = new ConcurrentHashMap<>();

    public AfterGame(RedlineCore plugin) {
        this.plugin = plugin;
    }

    // ---------------------------------------------------------------- GG

    /** The round just ended for this player (the victory show began): GG pays for the next 30 s. */
    public void openGg(Player p) {
        gg.put(p.getUniqueId(), System.currentTimeMillis() + GG_WINDOW_MS);
    }

    @EventHandler
    public void onGgQuit(org.bukkit.event.player.PlayerQuitEvent e) {
        gg.remove(e.getPlayer().getUniqueId());
    }

    /** From the chat thread: a GG in time pays once. */
    public void chat(Player p, String text) {
        if (!GG.matcher(text).matches()) return;
        // only during the victory show right after the game, not later in the lobby
        if (!plugin.victory().holds(p)) return;
        Long until = gg.get(p.getUniqueId());
        if (until == null || until < System.currentTimeMillis() || !gg.remove(p.getUniqueId(), until)) return;
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (p.isOnline()) plugin.addCoins(p, GG_COINS, "GG");
        });
    }

    // ---------------------------------------------------------------- out of the game

    /** The game this player is playing (and can be knocked out of), or null. */
    private String gameOf(Player p) {
        if (plugin.bedwars().isPlaying(p)) return "bw";
        if (plugin.ttt().isPlaying(p)) return "ttt";
        if (plugin.pillars().isPlaying(p)) return "pl";
        if (plugin.speedBuilders().isPlaying(p)) return "spb";
        if (plugin.blockParty().isPlaying(p)) return "bp";
        if (plugin.partyGames().isPlaying(p)) return "pg";
        if (plugin.spy().isPlaying(p)) return "spy";
        return null;
    }

    /** Turned into a spectator during a round: if they're still watching a few seconds later, they're out. */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onSpectate(PlayerGameModeChangeEvent e) {
        if (e.getNewGameMode() != GameMode.SPECTATOR) return;
        Player p = e.getPlayer();
        if (gameOf(p) == null) return;
        // out of the round: the lose jingle (BedWars only once it is clear the player won't respawn)
        if (!"bw".equals(gameOf(p)) && !"spb".equals(gameOf(p)) && !plugin.victory().holds(p)) Sfx.play(p, Sfx.OUT, 0.8f, 1f);
        // BedWars respawns after 5 s while the bed stands - only a lasting spectator is really out
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (!p.isOnline() || p.getGameMode() != GameMode.SPECTATOR || Spectate.watching(p) || plugin.victory().holds(p)) return;
            String key = gameOf(p);
            if (key == null) return;
            // Speed Builders: a perfect build and the judging are watched as a spectator, still in the game
            if ("spb".equals(key)) {
                var a = plugin.speedBuilders().of(p);
                if (a != null && a.stillIn(p)) return;
            }
            Long last = told.get(p.getUniqueId());
            if (last != null && System.currentTimeMillis() - last < 60_000) return;
            told.put(p.getUniqueId(), System.currentTimeMillis());
            if ("bw".equals(key)) Sfx.play(p, Sfx.OUT, 0.8f, 1f);
            p.sendMessage(Text.mm(Lang.t(p, "dead.msg", key, waitingFor(key))));
        }, 120L);
    }

    /** How many players wait for a new round of this game right now (on its fullest server). */
    private int waitingFor(String key) {
        Games<?> g = games(key);
        if (g == null) return 0;
        int best = 0;
        for (Arena a : g.all()) if (a.open()) best = Math.max(best, a.waiting());
        return best;
    }

    private Games<?> games(String key) {
        return switch (key) {
            case "bw" -> plugin.bedwars();
            case "ttt" -> plugin.ttt();
            case "pl" -> plugin.pillars();
            case "spb" -> plugin.speedBuilders();
            case "bp" -> plugin.blockParty();
            case "pg" -> plugin.partyGames();
            case "spy" -> plugin.spy();
            default -> null;
        };
    }

    /** /novahra <game>: out of this round, straight into the queue of the busiest server of the same game. */
    public void requeue(Player p, String key) {
        if (plugin.victory().holds(p)) return;
        Games<?> g = games(key);
        if (g == null) return;
        Arena mine = g.of(p);
        int mode = mine != null ? mine.mode() : -1;
        if (g.isPlaying(p)) g.leaveGame(p);
        g.join(p, key.equals("bw") ? mode : -1);
    }
}
