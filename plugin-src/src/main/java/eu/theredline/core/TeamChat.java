package eu.theredline.core;

import io.papermc.paper.chat.ChatRenderer;
import io.papermc.paper.event.player.AsyncChatEvent;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;

import java.util.List;

/**
 * Team chat in BedWars and The Bridge team games: a message goes to your team only ([TEAM] prefix); starting it
 * with ! sends it to everyone in that game ([GLOBAL] prefix). In solo games everything goes to the whole game
 * with the [GLOBAL] prefix (a leading ! is simply dropped). Runs after GameLobby's zone filter and Chat's renderer.
 */
public final class TeamChat implements Listener {
    private final RedlineCore plugin;

    public TeamChat(RedlineCore plugin) {
        this.plugin = plugin;
    }

    /** The game a player is playing (BedWars): its world and the player's team (null = solo). */
    private record Game(World world, List<Player> team, String color) {}

    private static Game game(RedlineCore plugin, Player p) {
        var bw = plugin.bedwars().isPlaying(p) ? plugin.bedwars().of(p) : null;
        if (bw != null) return new Game(bw.world(), bw.chatTeam(p), bw.chatColor(p));
        var br = plugin.bridge().isPlaying(p) ? plugin.bridge().of(p) : null;
        if (br != null) return new Game(br.world(), br.chatTeam(p), br.chatColor(p));
        return null;
    }

    /** A message only the player's team sees (kept off Discord). */
    static boolean isTeamMessage(RedlineCore plugin, Player p, String plain) {
        if (plain.startsWith("!")) return false;
        Game g = game(plugin, p);
        return g != null && g.team() != null;
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onChat(AsyncChatEvent e) {
        Player p = e.getPlayer();
        Game g = game(plugin, p);
        if (g == null) return;
        String plain = PlainTextComponentSerializer.plainText().serialize(e.message());
        boolean global = plain.startsWith("!");
        if (global) {
            if (plain.substring(1).isBlank()) {
                e.setCancelled(true);
                return;
            }
            e.message(e.message().replaceText(b -> b.matchLiteral("!").once().replacement("")));
        }
        boolean team = g.team() != null && !global;
        // the team only, or everyone in this game (players and spectators in its world)
        e.viewers().removeIf(a -> a instanceof Player v && (team ? !g.team().contains(v) : !v.getWorld().equals(g.world())));
        // solo games: everything goes to the whole game, so it says GLOBAL
        String key = team ? "chat.team.prefix" : "chat.global.prefix";
        ChatRenderer inner = e.renderer();
        e.renderer((source, displayName, message, viewer) -> {
            String prefix = viewer instanceof Player v ? Lang.t(v, key, g.color()) : Lang.t(Lang.Language.EN, key, g.color());
            return Text.mm(prefix + " ").append(inner.render(source, displayName, message, viewer));
        });
    }
}
