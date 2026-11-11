package eu.theredline.core;

import io.papermc.paper.event.player.AsyncChatEvent;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;

/**
 * Chat: "[flag] [RANK] Name » message", mutes, the global chat mute,
 * and "type it in chat" input for the admin menu.
 */
public final class Chat implements Listener {
    private final RedlineCore plugin;
    private final Map<UUID, Consumer<String>> inputs = new ConcurrentHashMap<>();
    private volatile boolean globalMute;

    public Chat(RedlineCore plugin) {
        this.plugin = plugin;
    }

    public boolean globalMute() {
        return globalMute;
    }

    public void setGlobalMute(boolean mute) {
        globalMute = mute;
    }

    /** Ask a player to type something; the answer is handled on the main thread. */
    public void ask(Player p, String whatKey, Consumer<String> then) {
        inputs.put(p.getUniqueId(), then);
        p.closeInventory();
        Lang.msg(p, "input.prompt", Lang.t(p, whatKey));
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onInput(AsyncChatEvent e) {
        Player p = e.getPlayer();
        Consumer<String> then = inputs.remove(p.getUniqueId());
        if (then == null) return;
        e.setCancelled(true);
        String typed = PlainTextComponentSerializer.plainText().serialize(e.message()).trim();
        // names and texts typed here end up inside formatted messages: no MiniMessage tags from players
        // (a <click:run_command:...> in a claim or gang name would run the command as whoever clicks it)
        String text = Rank.level(p) >= Rank.STAFF ? typed : typed.replace('<', '‹').replace('>', '›');
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (text.isEmpty() || text.equalsIgnoreCase("cancel")) Lang.msg(p, "input.cancelled");
            else then.accept(text);
        });
    }

    private final Map<UUID, java.util.Deque<String>> history = new ConcurrentHashMap<>();

    private void remember(UUID u, String line) {
        java.util.Deque<String> d = history.computeIfAbsent(u, k -> new java.util.concurrent.ConcurrentLinkedDeque<>());
        d.addLast(java.time.LocalTime.now().withNano(0) + " " + line);
        while (d.size() > 25) d.pollFirst();
    }

    /** Chat history survives restarts (plugins/RedlineCore/chat-history.yml). */
    public void saveHistory() {
        org.bukkit.configuration.file.YamlConfiguration y = new org.bukkit.configuration.file.YamlConfiguration();
        history.forEach((u, d) -> y.set(u.toString(), new java.util.ArrayList<>(d)));
        try {
            y.save(new java.io.File(RedlineCore.get().getDataFolder(), "chat-history.yml"));
        } catch (java.io.IOException ex) {
            RedlineCore.get().getLogger().warning("Could not save chat history: " + ex.getMessage());
        }
    }

    public void loadHistory() {
        java.io.File f = new java.io.File(RedlineCore.get().getDataFolder(), "chat-history.yml");
        if (!f.exists()) return;
        org.bukkit.configuration.file.YamlConfiguration y = org.bukkit.configuration.file.YamlConfiguration.loadConfiguration(f);
        for (String k : y.getKeys(false)) {
            try {
                history.put(UUID.fromString(k), new java.util.concurrent.ConcurrentLinkedDeque<>(y.getStringList(k)));
            } catch (IllegalArgumentException ignored) {
            }
        }
    }

    /** The player's last chat messages and commands (oldest first), for report logs. */
    public java.util.List<String> history(UUID u) {
        java.util.Deque<String> d = history.get(u);
        return d == null ? java.util.List.of() : new java.util.ArrayList<>(d);
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onCommandLog(org.bukkit.event.player.PlayerCommandPreprocessEvent e) {
        String cmd = e.getMessage();
        // never keep passwords
        String low = cmd.toLowerCase();
        if (low.startsWith("/l ") || low.startsWith("/login") || low.startsWith("/reg") || low.startsWith("/changepassword") || low.startsWith("/log ")) cmd = cmd.split(" ")[0] + " ***";
        remember(e.getPlayer().getUniqueId(), "<gray>" + MiniMessage.miniMessage().escapeTags(cmd));
    }

    @EventHandler(priority = EventPriority.NORMAL, ignoreCancelled = true)
    public void onChat(AsyncChatEvent e) {
        Player p = e.getPlayer();
        remember(p.getUniqueId(), "<white>" + MiniMessage.miniMessage().escapeTags(PlainTextComponentSerializer.plainText().serialize(e.message())));
        Punishments.Entry mute = plugin.punishments().mute(p.getUniqueId());
        if (mute != null) {
            e.setCancelled(true);
            Lang.Language l = Lang.of(p);
            Lang.msg(p, "pun.muted", Punishments.remaining(l, mute), Punishments.reasonText(l, mute.reason()));
            return;
        }
        if (Spectate.watching(p) && Rank.level(p) < Rank.STAFF) {
            // watchers could give the game away (e.g. who the murderer is)
            e.setCancelled(true);
            Lang.msg(p, "play.watch.nochat");
            return;
        }
        if (globalMute && Rank.level(p) < Rank.STAFF) {
            e.setCancelled(true);
            Lang.msg(p, "chat.muted.global");
            return;
        }
        Rank rank = Rank.shown(p);
        String plain = net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer.plainText().serialize(e.message());
        if (!TeamChat.isTeamMessage(plugin, p, plain) && !plugin.bubble().addressed(p, plain)) plugin.discord().chat(p.getName(), plain);
        plugin.afterGame().chat(p, plain.startsWith("!") ? plain.substring(1).trim() : plain);
        e.renderer((source, displayName, message, viewer) -> {
            Player v = viewer instanceof Player vp ? vp : null;
            return Text.mm(plugin.names().prefix(v, source))
                    .append(Text.mm(Levels.tag(source).isEmpty() ? "" : Levels.tag(source) + " "))
                    .append(Vip.nameColor(source) != null ? Component.text(plugin.disguise().shownName(source), Vip.nameColor(source))
                            : rank == Rank.VIP_PLUS ? Text.mm("<gradient:#ffe066:#ff8a00>" + net.kyori.adventure.text.minimessage.MiniMessage.miniMessage().escapeTags(plugin.disguise().shownName(source)) + "</gradient>")
                            : Component.text(plugin.disguise().shownName(source), rank.color))
                    .append(Text.mm(NameBadges.in(v, source).isEmpty() ? "" : " " + NameBadges.in(v, source)))
                    .append(Text.mm(" <dark_gray>» "))
                    .append(Vip.chat(source, message).colorIfAbsent(rank == Rank.DEFAULT ? NamedTextColor.GRAY : NamedTextColor.WHITE));
        });
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        inputs.remove(e.getPlayer().getUniqueId());
    }
}
