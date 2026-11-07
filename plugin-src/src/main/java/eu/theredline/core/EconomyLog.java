package eu.theredline.core;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Where the coins go, for the team on Discord: every payment between players, big wins, and a warning when somebody
 * earns unusually much in an hour or one account collects coins from others (a duplication, or moving money to a main account).
 */
public final class EconomyLog {
    private static final long HOUR = 3_600_000L, DAY = 24 * HOUR, WARN_AGAIN = 6 * HOUR;

    private record Paid(long at, String from, long amount) {}

    private final RedlineCore plugin;
    private final Map<String, Deque<long[]>> earned = new HashMap<>();
    private final Map<String, Deque<Paid>> received = new HashMap<>();
    private final Map<String, Long> warned = new HashMap<>();

    public EconomyLog(RedlineCore plugin) {
        this.plugin = plugin;
        plugin.getConfig().addDefault("economy.big-win", 20_000L);
        plugin.getConfig().addDefault("economy.hourly-warning", 100_000L);
        plugin.getConfig().addDefault("economy.received-warning", 50_000L);
    }

    private void log(String line) {
        DiscordBot bot = plugin.discord();
        if (bot != null && bot.logs != null) bot.logs.log("log-economy", line);
    }

    private static String safe(String s) {
        return net.dv8tion.jda.api.utils.MarkdownSanitizer.escape(s == null ? "?" : s);
    }

    /** Coins somebody got from the server. */
    public synchronized void gain(String name, long amount, String why) {
        if (amount <= 0) return;
        plugin.weekly().minted(amount);
        long now = System.currentTimeMillis();
        if (amount >= plugin.getConfig().getLong("economy.big-win", 20_000L))
            log("💰 **" + safe(name) + "** dostal **" + Text.fmt(amount) + "** coinů: " + safe(DiscordBot.plain(why)));
        Deque<long[]> d = earned.computeIfAbsent(String.valueOf(name), k -> new ArrayDeque<>());
        d.addLast(new long[]{now, amount});
        while (!d.isEmpty() && now - d.peekFirst()[0] > HOUR) d.removeFirst();
        long sum = 0;
        for (long[] e : d) sum += e[1];
        if (sum >= plugin.getConfig().getLong("economy.hourly-warning", 100_000L) && warn("earn:" + name, now))
            log("⚠️ **" + safe(name) + "** vydělal za poslední hodinu **" + Text.fmt(sum) + "** coinů. Stojí za kontrolu.");
    }

    public void gain(UUID id, long amount, String why) {
        PlayerData d = plugin.dataStore().peek(id);
        gain(d == null ? id.toString() : d.name, amount, why);
    }

    /** Coins somebody paid to the server. */
    public synchronized void spent(long amount) {
        if (amount > 0) plugin.weekly().burned(amount);
    }

    /** /pay: coins moved, none made. The payer's coins were counted as spent by takeCoins, so that is taken back. */
    public synchronized void pay(String from, String to, long amount) {
        plugin.weekly().burned(-amount);
        log("💸 **" + safe(from) + "** → **" + safe(to) + "**: " + Text.fmt(amount) + " coinů");
        long now = System.currentTimeMillis();
        Deque<Paid> d = received.computeIfAbsent(to, k -> new ArrayDeque<>());
        d.addLast(new Paid(now, from, amount));
        while (!d.isEmpty() && now - d.peekFirst().at() > DAY) d.removeFirst();
        long sum = 0;
        Set<String> senders = new HashSet<>();
        for (Paid p : d) {
            sum += p.amount();
            senders.add(p.from());
        }
        if (sum >= plugin.getConfig().getLong("economy.received-warning", 50_000L) && warn("got:" + to, now))
            log("⚠️ **" + safe(to) + "** dostal za 24 hodin od hráčů **" + Text.fmt(sum) + "** coinů (od " + senders.size() + " lidí): " + safe(String.join(", ", senders)));
    }

    private boolean warn(String key, long now) {
        Long last = warned.get(key);
        if (last != null && now - last < WARN_AGAIN) return false;
        warned.put(key, now);
        return true;
    }
}
