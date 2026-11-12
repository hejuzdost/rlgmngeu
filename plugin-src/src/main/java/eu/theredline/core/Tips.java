package eu.theredline.core;

import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Tips in chat for where each player is: the hub, the game they wait for in the game lobby (BedWars,
 * Pillars...), survival, skyblock, the factory, the casino, the Duels lobby, a parkour course. Never during
 * a running game. Every few minutes (announcer.minutes; off with announcer.enabled), each player on their
 * own clock, in their language, one tip after another so they don't repeat.
 * The tips are tip.&lt;place&gt;.1, .2 ... in the language files; adding one there is enough.
 */
public final class Tips implements Listener {
    private static final String[] ZONES = {"hub", "bw", "ttt", "pl", "br", "bb", "spb", "bp", "pg", "duels", "survival", "bubble", "skyblock", "tycoon", "casino", "parkour"};

    private final RedlineCore plugin;
    private final Map<String, Integer> counts = new HashMap<>();
    private final Map<UUID, Long> next = new HashMap<>();
    private final Map<String, Integer> turn = new HashMap<>();

    public Tips(RedlineCore plugin) {
        this.plugin = plugin;
    }

    public void start() {
        // how many tips each place has (the first missing number ends it)
        for (String z : ZONES) {
            int n = 0;
            while (!Lang.t(Lang.Language.EN, "tip." + z + "." + (n + 1)).equals("tip." + z + "." + (n + 1))) n++;
            counts.put(z, n);
        }
        Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 20L * 20, 20L * 20);
    }

    private long interval() {
        return Math.max(1, plugin.getConfig().getInt("announcer.minutes", 5)) * 60_000L;
    }

    /** The place whose tips this player gets now (null = none, e.g. in a running game). */
    private String zone(Player p) {
        World w = p.getWorld();
        if (plugin.busy(p)) return null;
        if (plugin.lobby().isLobby(w)) {
            if (!plugin.gameLobby().inside(p.getLocation())) return "hub";
            if (plugin.bedwars().inQueue(p)) return "bw";
            if (plugin.ttt().inQueue(p)) return "ttt";
            if (plugin.pillars().inQueue(p)) return "pl";
            if (plugin.bridge().inQueue(p)) return "br";
            if (plugin.buildBattle().inQueue(p)) return "bb";
            if (plugin.speedBuilders().inQueue(p)) return "spb";
            if (plugin.blockParty().inQueue(p)) return "bp";
            if (plugin.partyGames().inQueue(p)) return "pg";
            if (plugin.spy().inQueue(p)) return "spy";
            return null;
        }
        if (plugin.duels().isWorld(w)) return "duels";
        if (plugin.survival().isBubble(w)) return "bubble";
        if (plugin.survival().isSurvival(w)) return "survival";
        if (plugin.skyblock().isSkyblock(w)) return "skyblock";
        if (plugin.tycoon().isTycoon(w)) return "tycoon";
        if (plugin.casino().isCasino(w)) return "casino";
        if (plugin.parkour().isCourseWorld(w)) return "parkour";
        return null;
    }

    private void tick() {
        if (!plugin.getConfig().getBoolean("announcer.enabled", true)) return;
        long now = System.currentTimeMillis();
        for (Player p : Bukkit.getOnlinePlayers()) {
            Long at = next.get(p.getUniqueId());
            if (at == null) {
                // the first tip a little after joining, not all players at once
                next.put(p.getUniqueId(), now + 90_000 + ThreadLocalRandom.current().nextInt(60_000));
                continue;
            }
            if (now < at) continue;
            String z = zone(p);
            int n = z == null ? 0 : counts.getOrDefault(z, 0);
            if (n == 0) continue; // try again on the next round (e.g. once the game is over)
            String key = p.getUniqueId() + ":" + z;
            int i = turn.getOrDefault(key, ThreadLocalRandom.current().nextInt(n));
            turn.put(key, (i + 1) % n);
            p.sendMessage(Text.mm(Lang.t(p, "tip.prefix") + Lang.t(p, "tip." + z + "." + (i + 1))));
            next.put(p.getUniqueId(), now + interval());
        }
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent e) {
        next.remove(e.getPlayer().getUniqueId());
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        UUID u = e.getPlayer().getUniqueId();
        next.remove(u);
        turn.keySet().removeIf(k -> k.startsWith(u.toString()));
    }
}
