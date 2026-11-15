package eu.theredline.core;

import io.papermc.paper.event.player.AsyncChatEvent;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.PluginCommand;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerCommandSendEvent;
import org.bukkit.event.player.PlayerQuitEvent;

import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The team's own chat across every server (lobby, minigames, survival...): Builder and up only. A chat message that
 * starts with @ goes there, so does /a &lt;message&gt;; /a alone switches it on for every message until /a again.
 * Each line says which server the writer is on. Players never see it, not even the command in Tab.
 */
public final class StaffChat implements Listener, CommandExecutor {
    private static final Set<String> COMMANDS = Set.of("a", "ac", "adminchat", "sc", "staffchat", "teamchat");

    private final RedlineCore plugin;
    /** Who has it switched on for everything they write. */
    private final Set<UUID> toggled = ConcurrentHashMap.newKeySet();

    public StaffChat(RedlineCore plugin) {
        this.plugin = plugin;
        PluginCommand c = plugin.getCommand("a");
        if (c != null) c.setExecutor(this);
    }

    static boolean allowed(CommandSender s) {
        return !(s instanceof Player p) || Rank.level(p) >= Rank.BUILDER.level;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!allowed(sender)) {
            Lang.msg(sender, "cmd.unknown");
            return true;
        }
        if (args.length == 0) {
            if (!(sender instanceof Player p)) return true;
            boolean on = toggled.add(p.getUniqueId());
            if (!on) toggled.remove(p.getUniqueId());
            Lang.msg(p, on ? "staffchat.on" : "staffchat.off");
            return true;
        }
        send(sender, String.join(" ", args));
        return true;
    }

    /** @message (or anything while it is switched on) goes to the team instead of the normal chat. */
    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onChat(AsyncChatEvent e) {
        Player p = e.getPlayer();
        if (!allowed(p)) return;
        String plain = PlainTextComponentSerializer.plainText().serialize(e.message()).trim();
        boolean at = plain.startsWith("@");
        if (!at && !toggled.contains(p.getUniqueId())) return;
        String text = at ? plain.substring(1).trim() : plain;
        e.setCancelled(true);
        if (text.isEmpty()) return;
        Bukkit.getScheduler().runTask(plugin, () -> send(p, text));
    }

    private void send(CommandSender from, String text) {
        String server, name, tag;
        if (from instanceof Player p) {
            server = server(p);
            name = plugin.disguise().realName(p);
            Rank r = Rank.of(p);
            tag = r == Rank.DEFAULT ? "" : r.tag + " ";
        } else {
            server = "Konzole";
            name = from.getName();
            tag = "";
        }
        String line = "<dark_red>[<red><bold>A</bold></red>]</dark_red> <dark_gray>[<gray>" + esc(server) + "</gray>]</dark_gray> "
                + tag + "<white>" + esc(name) + "</white> <dark_gray>»</dark_gray> <aqua>" + esc(text);
        var msg = Text.mm(line);
        for (Player o : Bukkit.getOnlinePlayers()) if (allowed(o)) {
            o.sendMessage(msg);
            if (!o.equals(from)) o.playSound(o.getLocation(), org.bukkit.Sound.BLOCK_NOTE_BLOCK_PLING, 0.4f, 1.8f);
        }
        plugin.getLogger().info("[AdminChat] [" + server + "] " + name + ": " + text);
    }

    private String server(Player p) {
        try {
            return plugin.gameLobby().serverName(p);
        } catch (RuntimeException ex) {
            return p.getWorld().getName();
        }
    }

    private static String esc(String s) {
        return MiniMessage.miniMessage().escapeTags(s);
    }

    /** Players don't see the command in Tab. */
    @EventHandler
    public void onTab(PlayerCommandSendEvent e) {
        if (allowed(e.getPlayer())) return;
        e.getCommands().removeIf(c -> COMMANDS.contains(c.toLowerCase()) || c.toLowerCase().endsWith(":a"));
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        toggled.remove(e.getPlayer().getUniqueId());
    }
}
