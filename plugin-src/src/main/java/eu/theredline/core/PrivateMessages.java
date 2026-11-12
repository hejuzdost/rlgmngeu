package eu.theredline.core;

import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.Bukkit;
import org.bukkit.Sound;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.PluginCommand;
import org.bukkit.command.TabExecutor;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.Listener;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Private messages in place of Minecraft's /msg, /tell and /w.
 * <ul>
 *   <li>{@code /msg <player> <text>} and {@code /r <text>}; both sides see which server each of them is on.</li>
 *   <li>To someone offline: the message waits and is shown when they join (at most {@link #MAX_WAITING}); if their
 *       Discord is linked, it also goes to them there as a direct message.</li>
 *   <li>{@code /ignore <player>} blocks someone's messages (the team always gets through).</li>
 * </ul>
 * Muted players can't write; players on duty or vanished count as offline for players outside the team; a nicked
 * player is found by the shown name only. The chat filter checks the text before it gets here (ChatFilter).
 * Waiting messages and ignore lists are kept in plugins/RedlineCore/messages.yml.
 */
public final class PrivateMessages implements TabExecutor, Listener {
    private static final int MAX_WAITING = 20;
    private static final long DM_GAP_MS = 60_000L;
    private final RedlineCore plugin;
    private final File file;
    private final YamlConfiguration store;
    /** Who wrote to whom last, both ways, for /r. */
    private final Map<UUID, UUID> last = new ConcurrentHashMap<>();
    /** Sender and receiver -> when a Discord message last went, so a chat doesn't turn into a DM flood. */
    private final Map<String, Long> lastDm = new ConcurrentHashMap<>();

    public PrivateMessages(RedlineCore plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "messages.yml");
        this.store = YamlConfiguration.loadConfiguration(file);
        for (String name : new String[]{"msg", "r", "ignore"}) {
            PluginCommand c = plugin.getCommand(name);
            if (c != null) {
                c.setExecutor(this);
                c.setTabCompleter(this);
            }
        }
    }

    private void save() {
        try {
            store.save(file);
        } catch (IOException ex) {
            plugin.getLogger().warning("Could not save messages.yml: " + ex);
        }
    }

    @Override
    public boolean onCommand(CommandSender s, Command cmd, String label, String[] a) {
        if (!(s instanceof Player p)) return true;
        switch (cmd.getName()) {
            case "ignore" -> ignore(p, a);
            case "r" -> {
                UUID to = last.get(p.getUniqueId());
                if (to == null) Lang.msg(p, "pm.r.nobody");
                else if (a.length == 0) Lang.msg(p, "pm.r.usage");
                else to(p, to, String.join(" ", a));
            }
            default -> {
                if (a.length < 2) {
                    Lang.msg(p, "pm.usage");
                    return true;
                }
                String text = String.join(" ", java.util.Arrays.copyOfRange(a, 1, a.length));
                Player t = find(p, a[0]);
                if (t != null) {
                    if (t.equals(p)) Lang.msg(p, "pm.self");
                    else to(p, t.getUniqueId(), text);
                    return true;
                }
                UUID id = plugin.dataStore().find(a[0]);
                if (id == null) Lang.msg(p, "pm.unknown", a[0]);
                else if (id.equals(p.getUniqueId())) Lang.msg(p, "pm.self");
                else {
                    // the real name of someone playing under a nick: as if they were away, so the nick stays theirs
                    Player real = Bukkit.getPlayer(id);
                    to(p, id, text, real != null && plugin.disguise().nicked(real) && Rank.level(p) < Rank.STAFF);
                }
            }
        }
        return true;
    }

    private void to(Player from, UUID id, String text) {
        to(from, id, text, false);
    }

    /** To a player online (and to be seen by the sender) right away, else into their waiting messages. */
    private void to(Player from, UUID id, String text, boolean asAway) {
        if (plugin.punishments().mute(from.getUniqueId()) != null) {
            Lang.msg(from, "chat.muted");
            return;
        }
        if (Rank.level(from) < Rank.STAFF && ignores(id, from.getUniqueId())) {
            Lang.msg(from, "pm.ignored");
            return;
        }
        Player t = Bukkit.getPlayer(id);
        if (t != null && !asAway && visibleTo(t, from)) send(from, t, text);
        else offline(from, id, text);
    }

    private void send(Player from, Player to, String text) {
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

    // ---------------------------------------------------------------- offline: waiting messages and Discord

    private void offline(Player from, UUID id, String text) {
        PlayerData d = plugin.dataStore().peek(id);
        String name = d != null && d.name != null ? d.name : "?";
        String key = "mail." + id;
        List<String> box = new ArrayList<>(store.getStringList(key));
        if (box.size() >= MAX_WAITING) {
            Lang.msg(from, "pm.full", name);
            return;
        }
        String fromServer = server(from);
        String fromName = plugin.disguise().shownName(from);
        box.add(System.currentTimeMillis() + "\t" + fromName + "\t" + fromServer + "\t" + text.replace('\t', ' ').replace('\n', ' '));
        store.set(key, box);
        save();
        last.put(from.getUniqueId(), id);
        boolean dm = discord(from, id, d, fromName, fromServer, text);
        from.sendMessage(Text.mm(Lang.t(from, dm ? "pm.queued.discord" : "pm.queued", name, fromServer,
                MiniMessage.miniMessage().escapeTags(text))));
        plugin.getLogger().info("[MSG offline" + (dm ? " + Discord" : "") + "] " + from.getName() + " (" + fromServer + ") -> " + name + ": " + text);
    }

    /** A direct message on Discord to whoever linked their account; true if one is on its way. */
    private boolean discord(Player from, UUID id, PlayerData d, String fromName, String fromServer, String text) {
        DiscordBot bot = plugin.discord();
        if (d == null || d.discordId == null || bot == null || !bot.ready || bot.jda == null) return false;
        String pair = from.getUniqueId() + ">" + id;
        long now = System.currentTimeMillis();
        Long before = lastDm.get(pair);
        if (before != null && now - before < DM_GAP_MS) return true;
        lastDm.put(pair, now);
        String body = "📨 **" + net.dv8tion.jda.api.utils.MarkdownSanitizer.escape(fromName) + "** ti napsal ve hře (" + fromServer + "):\n> "
                + net.dv8tion.jda.api.utils.MarkdownSanitizer.escape(text) + "\n-# Odpovíš ve hře: `/msg " + fromName + " …` (zprávu uvidíš i po připojení)";
        bot.jda.retrieveUserById(d.discordId)
                .flatMap(u -> u.openPrivateChannel())
                .flatMap(c -> c.sendMessage(body))
                .queue(null, err -> { });
        return true;
    }

    /** What came while they were away, a moment after they join. */
    @EventHandler
    public void onJoin(PlayerJoinEvent e) {
        Player p = e.getPlayer();
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (!p.isOnline()) return;
            String key = "mail." + p.getUniqueId();
            List<String> box = store.getStringList(key);
            if (box.isEmpty()) return;
            store.set(key, null);
            save();
            Lang.msg(p, "pm.inbox", box.size());
            for (String line : box) {
                String[] f = line.split("\t", 4);
                if (f.length < 4) continue;
                long ago = (System.currentTimeMillis() - Long.parseLong(f[0])) / 60_000L;
                String when = ago < 60 ? ago + " min" : ago < 1440 ? ago / 60 + " h" : ago / 1440 + " d";
                p.sendMessage(Text.mm(Lang.t(p, "pm.mail", f[1], f[2], when, MiniMessage.miniMessage().escapeTags(f[3]))));
            }
            p.playSound(p.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 0.7f, 1.2f);
        }, 60L);
    }

    // ---------------------------------------------------------------- /ignore

    private boolean ignores(UUID who, UUID whom) {
        return store.getStringList("ignore." + who).contains(whom.toString());
    }

    private void ignore(Player p, String[] a) {
        String key = "ignore." + p.getUniqueId();
        List<String> list = new ArrayList<>(store.getStringList(key));
        if (a.length == 0) {
            List<String> names = new ArrayList<>();
            for (String u : list) {
                PlayerData d = plugin.dataStore().peek(UUID.fromString(u));
                names.add(d != null && d.name != null ? d.name : u);
            }
            Lang.msg(p, names.isEmpty() ? "pm.ignore.none" : "pm.ignore.list", String.join(", ", names));
            return;
        }
        Player online = find(p, a[0]);
        UUID id = online != null ? online.getUniqueId() : plugin.dataStore().find(a[0]);
        if (id == null) {
            Lang.msg(p, "pm.unknown", a[0]);
            return;
        }
        if (id.equals(p.getUniqueId())) {
            Lang.msg(p, "pm.self");
            return;
        }
        PlayerData d = plugin.dataStore().peek(id);
        String name = online != null ? plugin.disguise().shownName(online) : d != null && d.name != null ? d.name : a[0];
        boolean now = !list.remove(id.toString());
        if (now) list.add(id.toString());
        store.set(key, list.isEmpty() ? null : list);
        save();
        Lang.msg(p, now ? "pm.ignore.on" : "pm.ignore.off", name);
    }

    // ---------------------------------------------------------------- helpers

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
        if (!(s instanceof Player p) || cmd.getName().equals("r") || a.length != 1) return List.of();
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
