package eu.theredline.core;

import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.Bukkit;
import org.bukkit.Sound;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.PluginCommand;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Private messages in place of Minecraft's /msg, /tell and /w: {@code /msg <player> <text>} and {@code /r <text>}
 * for the last one to write. Both sides see which server each of them is on (Lobby, Survival, BedWars...).
 * Muted players can't write; players on duty or vanished can't be found by players outside the team; a nicked
 * player is found by the shown name only. The chat filter checks the text before it gets here (ChatFilter).
 */
public final class PrivateMessages implements TabExecutor, Listener {
    private final RedlineCore plugin;
    /** Who wrote to whom last, both ways, for /r. */
    private final Map<UUID, UUID> last = new ConcurrentHashMap<>();

    public PrivateMessages(RedlineCore plugin) {
        this.plugin = plugin;
        for (String name : new String[]{"msg", "r"}) {
            PluginCommand c = plugin.getCommand(name);
            if (c != null) {
                c.setExecutor(this);
                c.setTabCompleter(this);
            }
        }
    }

    @Override
    public boolean onCommand(CommandSender s, Command cmd, String label, String[] a) {
        if (!(s instanceof Player p)) return true;
        if (cmd.getName().equals("r")) {
            UUID to = last.get(p.getUniqueId());
            Player t = to == null ? null : Bukkit.getPlayer(to);
            if (to == null) Lang.msg(p, "pm.r.nobody");
            else if (t == null || !visibleTo(t, p)) Lang.msg(p, "pm.offline", "?");
            else if (a.length == 0) Lang.msg(p, "pm.r.usage");
            else send(p, t, String.join(" ", a));
            return true;
        }
        if (a.length < 2) {
            Lang.msg(p, "pm.usage");
            return true;
        }
        Player t = find(p, a[0]);
        if (t == null) Lang.msg(p, "pm.offline", a[0]);
        else if (t.equals(p)) Lang.msg(p, "pm.self");
        else send(p, t, String.join(" ", java.util.Arrays.copyOfRange(a, 1, a.length)));
        return true;
    }

    private void send(Player from, Player to, String text) {
        if (plugin.punishments().mute(from.getUniqueId()) != null) {
            Lang.msg(from, "chat.muted");
            return;
        }
        String clean = MiniMessage.miniMessage().escapeTags(text);
        String fromName = plugin.disguise().shownName(from), toName = plugin.disguise().shownName(to);
        String fromServer = server(from), toServer = server(to);
        from.sendMessage(Text.mm(Lang.t(from, "pm.sent", toName, fromServer, toServer, clean)));
        to.sendMessage(Text.mm(Lang.t(to, "pm.got", fromName, fromServer, toServer, clean)));
        to.playSound(to.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 0.6f, 1.6f);
        last.put(from.getUniqueId(), to.getUniqueId());
        last.put(to.getUniqueId(), from.getUniqueId());
        plugin.getLogger().info("[MSG] " + from.getName() + " (" + fromServer + ") -> " + to.getName() + " (" + toServer + "): " + text);
    }

    /** The server a player is on, the way the tab list names it. */
    private String server(Player p) {
        try {
            return plugin.gameLobby().serverName(p);
        } catch (RuntimeException ex) {
            return "?";
        }
    }

    /** Someone on duty or vanished is not there for players outside the team. */
    private boolean visibleTo(Player target, Player viewer) {
        return Rank.level(viewer) >= Rank.STAFF || !plugin.duty().invisible(target);
    }

    /** By the name others see (a nick); the team also by the real name. */
    private Player find(Player by, String name) {
        Player hit = null;
        for (Player o : Bukkit.getOnlinePlayers()) {
            if (!visibleTo(o, by)) continue;
            String shown = plugin.disguise().shownName(o);
            if (shown.equalsIgnoreCase(name) || Rank.level(by) >= Rank.STAFF && o.getName().equalsIgnoreCase(name)) return o;
            if (hit == null && shown.toLowerCase(Locale.ROOT).startsWith(name.toLowerCase(Locale.ROOT))) hit = o;
        }
        return hit;
    }

    @Override
    public List<String> onTabComplete(CommandSender s, Command cmd, String label, String[] a) {
        if (!(s instanceof Player p) || !cmd.getName().equals("msg") || a.length != 1) return List.of();
        List<String> l = new ArrayList<>();
        for (Player o : Bukkit.getOnlinePlayers()) {
            if (o.equals(p) || !visibleTo(o, p)) continue;
            String shown = plugin.disguise().shownName(o);
            if (shown.toLowerCase(Locale.ROOT).startsWith(a[0].toLowerCase(Locale.ROOT))) l.add(shown);
        }
        return l;
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        last.remove(e.getPlayer().getUniqueId());
    }
}
