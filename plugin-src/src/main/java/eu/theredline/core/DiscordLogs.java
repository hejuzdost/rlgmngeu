package eu.theredline.core;

import io.papermc.paper.event.player.AsyncChatEvent;
import net.dv8tion.jda.api.entities.channel.concrete.TextChannel;
import net.dv8tion.jda.api.events.guild.member.GuildMemberJoinEvent;
import net.dv8tion.jda.api.events.guild.member.GuildMemberRemoveEvent;
import net.dv8tion.jda.api.events.message.MessageDeleteEvent;
import net.dv8tion.jda.api.events.message.MessageReceivedEvent;
import net.dv8tion.jda.api.events.message.MessageUpdateEvent;
import net.dv8tion.jda.api.hooks.ListenerAdapter;
import net.dv8tion.jda.api.utils.MarkdownSanitizer;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.apache.logging.log4j.Level;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.core.LogEvent;
import org.apache.logging.log4j.core.appender.AbstractAppender;
import org.apache.logging.log4j.core.config.Property;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.block.Container;
import org.bukkit.block.DoubleChest;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryOpenEvent;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Queue;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;

/**
 * The team's logs on Discord: punishments, staff modes, joins and quits, chat, commands, items moved in the
 * survival worlds, minigames starting and ending, errors from the console and what happens on the Discord itself.
 * Lines are collected and sent together every few seconds so Discord's limits are never hit. A player's name
 * always comes with the server they are on. Passwords, the bot's token and IP addresses never reach a log.
 */
final class DiscordLogs extends ListenerAdapter implements Listener {
    /** Commands whose arguments are secret (or private messages): only the command itself is logged. */
    private static final Set<String> SECRET = Set.of("l", "log", "login", "reg", "register", "cp", "changepass", "changepassword", "email", "unreg", "unregister",
            "totp", "2fa", "authme", "am", "authmereload", "premium", "msg", "tell", "w", "m", "r", "reply", "whisper", "pm");
    private static final int MAX_WAITING = 400, MESSAGES_PER_FLUSH = 3;

    private final DiscordBot bot;
    private final Map<String, Queue<String>> waiting = new ConcurrentHashMap<>();
    /** The last messages (id -> who and what), to show what a deleted or edited message said. */
    private final Map<Long, String> recent = java.util.Collections.synchronizedMap(new LinkedHashMap<>(256, 0.75f, false) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<Long, String> e) {
            return size() > 3000;
        }
    });
    private final Map<Arena, Boolean> wasOpen = new HashMap<>();
    private final Map<UUID, Map<Material, Integer>> opened = new HashMap<>();
    private Console console;

    DiscordLogs(DiscordBot bot) {
        this.bot = bot;
    }

    void start() {
        Bukkit.getPluginManager().registerEvents(this, bot.plugin);
        Bukkit.getScheduler().runTaskTimerAsynchronously(bot.plugin, this::flush, 60L, 60L);
        Bukkit.getScheduler().runTaskTimer(bot.plugin, this::games, 100L, 20L);
        try {
            console = new Console();
            console.start();
            ((org.apache.logging.log4j.core.Logger) LogManager.getRootLogger()).addAppender(console);
        } catch (Throwable t) {
            console = null;
            bot.plugin.getLogger().warning("Discord: the console log is off (" + t + ")");
        }
    }

    void stop() {
        try {
            if (console != null) {
                ((org.apache.logging.log4j.core.Logger) LogManager.getRootLogger()).removeAppender(console);
                console.stop();
            }
        } catch (Throwable ignored) {
        }
        try {
            flush();
        } catch (RuntimeException ignored) {
            // the connection to Discord is gone already: the last lines are only in the server log
        }
    }

    // ---------------------------------------------------------------- sending

    /** A line for a log channel (sent with the next batch). */
    private final Map<String, Long> securitySeen = new ConcurrentHashMap<>();

    void log(String key, String line) {
        if (key.equals("log-security")) {
            // the same line again within half an hour says nothing new
            long now = System.currentTimeMillis();
            Long before = securitySeen.put(line, now);
            if (before != null && now - before < 30 * 60_000L) return;
            if (securitySeen.size() > 500) securitySeen.clear();
        }
        Queue<String> q = waiting.computeIfAbsent(key, k -> new ConcurrentLinkedQueue<>());
        if (q.size() < MAX_WAITING) q.add(line);
    }

    /** Lines not sent yet (shown by /bot). */
    int waiting() {
        return waiting.values().stream().mapToInt(Queue::size).sum();
    }

    private void flush() {
        // no connection: the lines wait here instead of failing one by one
        if (!bot.connected()) return;
        boolean code = false;
        for (var en : waiting.entrySet()) {
            TextChannel c = bot.channel(en.getKey());
            if (c == null) continue;
            code = en.getKey().equals("log-console");
            for (int n = 0; n < MESSAGES_PER_FLUSH && !en.getValue().isEmpty(); n++) {
                StringBuilder sb = new StringBuilder();
                String line;
                while ((line = en.getValue().peek()) != null) {
                    if (line.length() > 1800) line = line.substring(0, 1800) + "…";
                    if (sb.length() + line.length() > 1850) break;
                    sb.append(line).append('\n');
                    en.getValue().poll();
                }
                if (sb.length() == 0) break;
                c.sendMessage(code ? "```\n" + sb + "```" : sb.toString()).queue(null, err -> {});
            }
        }
    }

    /** Where a player is right now, the way the tab list names it. */
    String where(Player p) {
        try {
            return bot.plugin.gameLobby().serverName(p);
        } catch (RuntimeException e) {
            return "?";
        }
    }

    /** A player for a log line: the name and the server. */
    String who(Player p) {
        return "**" + MarkdownSanitizer.escape(p.getName()) + "** `[" + where(p) + "]`";
    }

    /** Adds the server after the name of every online player mentioned in a line. */
    String tag(String line) {
        String out = line;
        for (Player p : Bukkit.getOnlinePlayers()) {
            String name = MarkdownSanitizer.escape(p.getName());
            out = out.replaceAll("(?<![\\p{L}0-9_])" + java.util.regex.Pattern.quote(name) + "(?![\\p{L}0-9_])", java.util.regex.Matcher.quoteReplacement("**" + name + "** `[" + where(p) + "]`"));
        }
        return out;
    }

    private static String clean(String s, int max) {
        String t = MarkdownSanitizer.escape(s.replace('\n', ' '));
        return t.length() > max ? t.substring(0, max) + "…" : t;
    }

    // ---------------------------------------------------------------- the game

    @EventHandler(priority = EventPriority.MONITOR)
    public void onJoin(PlayerJoinEvent e) {
        log("log-join", "🟢 " + who(e.getPlayer()) + " se připojil");
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onQuit(PlayerQuitEvent e) {
        log("log-join", "🔴 " + who(e.getPlayer()) + " se odpojil");
        opened.remove(e.getPlayer().getUniqueId());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onChat(AsyncChatEvent e) {
        String text = PlainTextComponentSerializer.plainText().serialize(e.message());
        log("log-chat", who(e.getPlayer()) + " » " + clean(text, 500));
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onCommand(PlayerCommandPreprocessEvent e) {
        String[] parts = e.getMessage().substring(1).split(" ", 2);
        String cmd = parts[0].toLowerCase();
        int colon = cmd.indexOf(':');
        String bare = colon >= 0 ? cmd.substring(colon + 1) : cmd;
        boolean secret = SECRET.contains(bare);
        // inside `…` Discord shows everything as it is: escaping would only add backslashes
        String shown = (cmd.length() > 40 ? cmd.substring(0, 40) + "…" : cmd).replace('`', '\'');
        log("log-commands", who(e.getPlayer()) + " `/" + shown + (secret || parts.length < 2 ? "" : " " + parts[1].replace('`', '\'')) + "`" + (secret ? " *(text skrytý)*" : ""));
    }

    /** Items are only worth following where they are kept: Survival and Skyblock. */
    private boolean itemWorld(Player p) {
        return bot.plugin.survival().isSurvival(p.getWorld()) || bot.plugin.skyblock().isSkyblock(p.getWorld());
    }

    private static String item(ItemStack it) {
        return it.getAmount() + "× " + it.getType().name().toLowerCase();
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onDrop(PlayerDropItemEvent e) {
        if (itemWorld(e.getPlayer())) log("log-items", "⬇ " + who(e.getPlayer()) + " zahodil " + item(e.getItemDrop().getItemStack()) + place(e.getPlayer()));
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPickup(EntityPickupItemEvent e) {
        if (e.getEntity() instanceof Player p && itemWorld(p)) log("log-items", "⬆ " + who(p) + " sebral " + item(e.getItem().getItemStack()) + place(p));
    }

    private static String place(Player p) {
        return " (" + p.getLocation().getBlockX() + " " + p.getLocation().getBlockY() + " " + p.getLocation().getBlockZ() + ")";
    }

    private static Map<Material, Integer> count(Inventory inv) {
        Map<Material, Integer> m = new EnumMap<>(Material.class);
        for (ItemStack it : inv.getContents()) if (it != null && !it.getType().isAir()) m.merge(it.getType(), it.getAmount(), Integer::sum);
        return m;
    }

    private static boolean container(Inventory inv) {
        return inv.getHolder(false) instanceof Container || inv.getHolder(false) instanceof DoubleChest;
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onOpen(InventoryOpenEvent e) {
        if (e.getPlayer() instanceof Player p && itemWorld(p) && container(e.getInventory())) opened.put(p.getUniqueId(), count(e.getInventory()));
    }

    /** What changed in a chest while it was open: taken and put in. */
    @EventHandler(priority = EventPriority.MONITOR)
    public void onClose(InventoryCloseEvent e) {
        if (!(e.getPlayer() instanceof Player p)) return;
        Map<Material, Integer> before = opened.remove(p.getUniqueId());
        if (before == null) return;
        Map<Material, Integer> after = count(e.getInventory());
        List<String> put = new ArrayList<>(), took = new ArrayList<>();
        Set<Material> all = new java.util.HashSet<>(before.keySet());
        all.addAll(after.keySet());
        for (Material m : all) {
            int d = after.getOrDefault(m, 0) - before.getOrDefault(m, 0);
            if (d > 0) put.add(d + "× " + m.name().toLowerCase());
            else if (d < 0) took.add(-d + "× " + m.name().toLowerCase());
        }
        if (!put.isEmpty()) log("log-items", "📥 " + who(p) + " vložil do truhly: " + String.join(", ", put) + place(p));
        if (!took.isEmpty()) log("log-items", "📤 " + who(p) + " vzal z truhly: " + String.join(", ", took) + place(p));
    }

    /** Every second: which minigame rounds started or ended. */
    private void games() {
        RedlineCore pl = bot.plugin;
        watch("BedWars", pl.bedwars());
        watch("Murder Mystery", pl.ttt());
        watch("Build Battle", pl.buildBattle());
        watch("Pillars", pl.pillars());
        watch("Speed Builders", pl.speedBuilders());
        watch("Block Party", pl.blockParty());
        watch("Party Games", pl.partyGames());
        watch("Find the Spy", pl.spy());
    }

    private void watch(String game, Games<? extends Arena> g) {
        for (Arena a : g.all()) {
            boolean open = a.open();
            Boolean was = wasOpen.put(a, open);
            if (was == null || was == open) continue;
            String name = game + (a.id() > 1 ? " #" + a.id() : "");
            if (!open) bot.plugin.weekly().game(game);
            log("log-games", open ? "⏹ **" + name + "**: kolo skončilo" : "▶ **" + name + "**: kolo začalo, mapa " + clean(String.valueOf(a.mapName()), 40) + ", hráčů: " + a.playingCount());
        }
    }

    // ---------------------------------------------------------------- the console

    /** Removes what must never leave the server: the bot's token and IP addresses. */
    private String scrub(String s) {
        String token = bot.plugin.getConfig().getString("discord.token", "");
        if (token != null && !token.isBlank()) s = s.replace(token.trim(), "[token]");
        return s.replaceAll("\\b\\d{1,3}(\\.\\d{1,3}){3}\\b", "[ip]").replace("```", "'''");
    }

    /** Warnings and errors of the whole server (one line again and again counts once a minute). */
    private final class Console extends AbstractAppender {
        private final Map<String, Long> seen = new ConcurrentHashMap<>();

        Console() {
            super("RLGMNG-Discord", null, null, true, Property.EMPTY_ARRAY);
        }

        @Override
        public void append(LogEvent ev) {
            if (!ev.getLevel().isMoreSpecificThan(Level.WARN)) return;
            // the bot's own trouble can't be reported through the bot
            String logger = String.valueOf(ev.getLoggerName());
            if (logger.startsWith("net.dv8tion") || logger.startsWith("okhttp") || String.valueOf(ev.getThreadName()).startsWith("JDA")) return;
            String msg = String.valueOf(ev.getMessage().getFormattedMessage());
            long now = System.currentTimeMillis();
            Long last = seen.get(msg);
            if (last != null && now - last < 60_000) return;
            if (seen.size() > 500) seen.clear();
            seen.put(msg, now);
            StringBuilder sb = new StringBuilder("[" + ev.getLevel() + "] " + msg);
            Throwable t = ev.getThrown();
            if (t != null) {
                sb.append('\n').append(t);
                StackTraceElement[] st = t.getStackTrace();
                for (int i = 0; i < Math.min(8, st.length); i++) sb.append("\n  at ").append(st[i]);
            }
            log("log-console", scrub(sb.toString()));
        }
    }

    // ---------------------------------------------------------------- the Discord itself

    @Override
    public void onGuildMemberJoin(GuildMemberJoinEvent e) {
        long days = java.time.Duration.between(e.getUser().getTimeCreated().toInstant(), java.time.Instant.now()).toDays();
        log("log-discord", "📥 " + e.getUser().getAsMention() + " (" + clean(e.getUser().getName(), 40) + ") přišel na Discord, účet starý " + days + " dní" + (days < 3 ? " ⚠" : ""));
    }

    @Override
    public void onGuildMemberRemove(GuildMemberRemoveEvent e) {
        log("log-discord", "📤 " + e.getUser().getAsMention() + " (" + clean(e.getUser().getName(), 40) + ") odešel z Discordu");
    }

    private boolean logChannel(long id) {
        for (var en : bot.channels.entrySet()) if ((en.getKey().startsWith("log-") || en.getKey().equals("staff") || en.getKey().equals("ticketlog")) && en.getValue() == id) return true;
        return false;
    }

    @Override
    public void onMessageReceived(MessageReceivedEvent e) {
        if (!e.isFromGuild() || e.getAuthor().isBot() || logChannel(e.getChannel().getIdLong())) return;
        recent.put(e.getMessageIdLong(), e.getAuthor().getAsMention() + ": " + clean(e.getMessage().getContentDisplay(), 800));
    }

    @Override
    public void onMessageDelete(MessageDeleteEvent e) {
        String old = recent.remove(e.getMessageIdLong());
        if (old != null) log("log-discord", "🗑 Smazaná zpráva v <#" + e.getChannel().getId() + ">, " + old);
    }

    @Override
    public void onMessageUpdate(MessageUpdateEvent e) {
        if (e.getAuthor().isBot() || !e.isFromGuild()) return;
        String old = recent.get(e.getMessageIdLong()), now = e.getAuthor().getAsMention() + ": " + clean(e.getMessage().getContentDisplay(), 800);
        if (now.equals(old)) return;
        recent.put(e.getMessageIdLong(), now);
        log("log-discord", "✏ Upravená zpráva v <#" + e.getChannel().getId() + ">, " + (old == null ? "" : "bylo: " + old + "\nje: ") + now);
    }
}
