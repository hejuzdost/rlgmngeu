package eu.theredline.core;

import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/**
 * Coins and boosts bought in the web shop (rlgmng.eu/shop, Tebex). After a payment the Tebex plugin runs these from
 * the console, one line per package command:
 * <pre>
 *   rlshop coins {username} 5000
 *   rlshop boost {username} coins 60 2      (coins | xp | combo, minutes 15/30/60/600/1440, how many)
 * </pre>
 * VIP itself stays {@code rank {username} vip|vip+ 30} (Vip#grant). A player who is online gets it at once with a
 * thank-you; one who is offline gets it on their data and the thank-you after the next login; a nick that has never
 * played waits in shop-pending.yml until it first joins. Only the console (and the founders) may run it.
 * <p>
 * Every purchase is announced once: Tebex runs all the commands of a package within a moment, so what one nick gets
 * within 2 seconds (VIP from Vip#grant, coins, boosts) is merged into one chat line for everyone, a title for the
 * buyer and one post on Discord.
 */
final class ShopDelivery {
    private static final String USAGE = "rlshop coins <nick> <amount> | rlshop boost <nick> coins|xp|combo <minutes> [count] | rlshop spent <nick> <transaction> <packageId> <price> [quantity] [currency]";
    private final RedlineCore plugin;
    private final File file;

    ShopDelivery(RedlineCore plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "shop-pending.yml");
        Bukkit.getCommandMap().register("redlinecore", new Command("rlshop", "Web shop deliveries (Tebex, console only)", USAGE, List.of()) {
            @Override
            public boolean execute(CommandSender sender, String label, String[] args) {
                command(sender, args);
                return true;
            }
        });
        this.spendFile = new File(plugin.getDataFolder(), "shop-spending.yml");
        this.spending = YamlConfiguration.loadConfiguration(spendFile);
        rebuildJson();
    }

    // ---------------------------------------------------------------- who spent how much (top spender on the website)

    /*
     * Tebex runs, for every package:  rlshop spent {username} {transaction} {packageId} {packagePrice} {purchaseQuantity} {currency}
     * shop-spending.yml keeps the total per nick (the same transaction + package counts once) and the last purchases;
     * the website reads them from http://<server>:<pack port>/shop/top.json (Vip#shopCallback).
     */
    private final File spendFile;
    private final YamlConfiguration spending;
    /** The JSON for the website, rebuilt on the main thread after every change and read by the web thread. */
    private volatile String topJson = "{\"top\":null,\"recent\":[]}";

    private void spent(CommandSender sender, String[] a) {
        // rlshop spent <nick> <transaction> <packageId> <price> [quantity] [currency]
        if (a.length < 5 || !a[1].matches("[A-Za-z0-9_]{3,16}")) {
            sender.sendMessage("Usage: rlshop spent <nick> <transaction> <packageId> <price> [quantity] [currency]");
            return;
        }
        double price, total;
        int qty;
        try {
            price = Double.parseDouble(a[4].replace(',', '.'));
            qty = a.length > 5 && a[5].matches("\\d{1,3}") ? Math.max(1, Integer.parseInt(a[5])) : 1;
        } catch (NumberFormatException e) {
            sender.sendMessage("rlshop spent: bad price " + a[4]);
            return;
        }
        total = price * qty;
        if (!(total > 0) || total > 10_000) {
            sender.sendMessage("rlshop spent: price out of range " + total);
            return;
        }
        String tx = (a[2] + "|" + a[3]).replaceAll("[^A-Za-z0-9|_-]", "");
        if (spending.getBoolean("tx." + tx.replace('|', '_'))) {
            sender.sendMessage("rlshop spent: " + tx + " already counted");
            return;
        }
        String key = "players." + a[1].toLowerCase(Locale.ROOT);
        spending.set("tx." + tx.replace('|', '_'), true);
        spending.set(key + ".name", a[1]);
        spending.set(key + ".total", Math.round((spending.getDouble(key + ".total") + total) * 100) / 100.0);
        if (a.length > 6 && a[6].matches("[A-Za-z]{3}")) spending.set("currency", a[6].toUpperCase(Locale.ROOT));
        saveSpending();
        sender.sendMessage("rlshop spent: " + a[1] + " +" + total + " -> " + spending.getDouble(key + ".total"));
        plugin.getLogger().info("Web shop spending: " + a[1] + " +" + total + " (" + tx + ")");
    }

    /** One purchase for the "recent supporters" row (newest first, 8 kept). */
    private void recent(String nick, String text) {
        List<java.util.Map<?, ?>> list = new ArrayList<>(spending.getMapList("recent"));
        java.util.Map<String, Object> m = new java.util.LinkedHashMap<>();
        m.put("name", nick);
        m.put("package", text);
        m.put("at", java.time.Instant.now().toString());
        list.add(0, m);
        while (list.size() > 8) list.remove(list.size() - 1);
        spending.set("recent", list);
        saveSpending();
    }

    private void saveSpending() {
        try {
            spending.save(spendFile);
        } catch (java.io.IOException e) {
            plugin.getLogger().warning("Could not save shop-spending.yml: " + e.getMessage());
        }
        rebuildJson();
    }

    private static String js(String s) {
        StringBuilder b = new StringBuilder("\"");
        for (char c : String.valueOf(s).toCharArray()) {
            if (c == '"' || c == '\\') b.append('\\').append(c);
            else if (c < 0x20) b.append(String.format("\\u%04x", (int) c));
            else b.append(c);
        }
        return b.append('"').toString();
    }

    private void rebuildJson() {
        String topName = null;
        double best = 0;
        ConfigurationSection players = spending.getConfigurationSection("players");
        if (players != null) for (String k : players.getKeys(false)) {
            double t = players.getDouble(k + ".total");
            if (t > best) {
                best = t;
                topName = players.getString(k + ".name", k);
            }
        }
        StringBuilder b = new StringBuilder("{\"top\":");
        b.append(topName == null ? "null" : "{\"name\":" + js(topName) + ",\"total\":" + best + ",\"currency\":" + js(spending.getString("currency", "EUR")) + "}");
        b.append(",\"recent\":[");
        boolean first = true;
        for (java.util.Map<?, ?> m : spending.getMapList("recent")) {
            if (!first) b.append(',');
            first = false;
            b.append("{\"name\":").append(js(String.valueOf(m.get("name")))).append(",\"package\":").append(js(String.valueOf(m.get("package"))))
                    .append(",\"at\":").append(js(String.valueOf(m.get("at")))).append('}');
        }
        topJson = b.append("]}").toString();
    }

    /** GET /shop/top.json (the web thread): the top spender and the last purchases. */
    void topJson(com.sun.net.httpserver.HttpExchange ex) throws java.io.IOException {
        byte[] out = topJson.getBytes(java.nio.charset.StandardCharsets.UTF_8);
        ex.getResponseHeaders().add("Content-Type", "application/json; charset=utf-8");
        ex.getResponseHeaders().add("Cache-Control", "public, max-age=30");
        ex.sendResponseHeaders(200, out.length);
        try (java.io.OutputStream o = ex.getResponseBody()) {
            o.write(out);
        }
    }

    /** One thing bought: coins (amount), boosts of one kind (minutes, count) or VIP / VIP+ ("vip" / "vipplus", days). */
    record Item(String what, long amount, Boosts.Kind kind, int minutes) {}

    /** VIP or VIP+ for some days, as an item of the purchase announcement (Vip#grant). */
    static Item vip(Rank tier, int days) {
        return new Item(tier == Rank.VIP_PLUS ? "vipplus" : "vip", days, null, 0);
    }

    // ---------------------------------------------------------------- the purchase announcement

    private final java.util.Map<String, List<Item>> bought = new java.util.LinkedHashMap<>();
    private final java.util.Map<String, String> buyerNames = new java.util.HashMap<>();
    private org.bukkit.scheduler.BukkitTask flushTask;

    /** Something was bought for this nick: announced together with the rest of the purchase 2 s later. */
    void purchased(String nick, List<Item> items) {
        String key = nick.toLowerCase(Locale.ROOT);
        buyerNames.put(key, nick);
        bought.computeIfAbsent(key, k -> new ArrayList<>()).addAll(items);
        if (flushTask == null) flushTask = Bukkit.getScheduler().runTaskLater(plugin, this::flush, 40L);
    }

    private void flush() {
        flushTask = null;
        List<java.util.Map.Entry<String, List<Item>>> all = new ArrayList<>(bought.entrySet());
        bought.clear();
        for (var e : all) announce(buyerNames.remove(e.getKey()), merge(e.getValue()));
    }

    /** The same kind of thing added up: 2 + 1 combo boosts of an hour are 3, VIP days add up. */
    private static List<Item> merge(List<Item> items) {
        java.util.Map<String, Item> out = new java.util.LinkedHashMap<>();
        for (Item it : items) {
            String key = it.what() + "|" + it.kind() + "|" + it.minutes();
            Item had = out.get(key);
            out.put(key, had == null ? it : new Item(it.what(), had.amount() + it.amount(), it.kind(), it.minutes()));
        }
        // VIP first, then coins, then boosts
        List<Item> sorted = new ArrayList<>(out.values());
        sorted.sort(java.util.Comparator.comparingInt(it -> it.what().startsWith("vip") ? 0 : it.kind() == null ? 1 : 2));
        return sorted;
    }

    /** "VIP+ na 30 dní, 15 000 coinů a 3× Coin boost (1 h)" in one language. */
    private static String list(java.util.function.BiFunction<String, Object[], String> t, List<Item> items) {
        List<String> parts = new ArrayList<>();
        for (Item it : items) {
            if (it.what().startsWith("vip")) parts.add(t.apply(it.what().equals("vipplus") ? "webshop.item.vipplus" : "webshop.item.vip", new Object[]{it.amount()}));
            else if (it.kind() == null) parts.add(t.apply("webshop.item.coins", new Object[]{Text.fmt(it.amount())}));
            else parts.add(t.apply("webshop.item.boost", new Object[]{it.amount(), t.apply(it.kind() == Boosts.Kind.COINS ? "boost.kind.coins" : "boost.kind.xp", new Object[0]), Boosts.length(it.minutes())}));
        }
        if (parts.size() <= 1) return parts.isEmpty() ? "" : parts.get(0);
        return String.join(t.apply("webshop.sep", new Object[0]), parts.subList(0, parts.size() - 1)) + t.apply("webshop.and", new Object[0]) + parts.get(parts.size() - 1);
    }

    private void announce(String nick, List<Item> items) {
        if (nick == null || items.isEmpty()) return;
        Player buyer = Bukkit.getPlayerExact(nick);
        String shown = buyer != null ? Disguise.shown(buyer) : nick;
        for (Player o : Bukkit.getOnlinePlayers()) {
            Lang.msg(o, "webshop.announce", shown, list((k, a) -> Lang.t(o, k, a), items));
            if (o != buyer) Sfx.play(o, Sfx.LEVELUP, 0.5f, 1.4f);
        }
        if (buyer != null) {
            buyer.showTitle(net.kyori.adventure.title.Title.title(Text.mm(Lang.t(buyer, "webshop.title")), Text.mm(Lang.t(buyer, "webshop.subtitle")),
                    net.kyori.adventure.title.Title.Times.times(java.time.Duration.ofMillis(400), java.time.Duration.ofSeconds(4), java.time.Duration.ofSeconds(1))));
            Sfx.play(buyer, Sfx.ACHIEVEMENT, 1f, 1f);
        }
        List<String> lines = new ArrayList<>();
        for (Item it : items) lines.add(list((k, a) -> Lang.t(Lang.Language.CS, k, a), List.of(it)));
        plugin.discord().shop(shown, lines);
        recent(shown, list((k, a) -> Lang.t(Lang.Language.CS, k, a), items).replaceAll("<[^>]+>", ""));
        plugin.getLogger().info("Web shop purchase announced: " + nick + " -> " + list((k, a) -> Lang.t(Lang.Language.CS, k, a), items).replaceAll("<[^>]+>", ""));
    }

    private void command(CommandSender sender, String[] a) {
        if (sender instanceof Player p && Rank.level(p) < 100) {
            Lang.msg(p, "cmd.noperm");
            return;
        }
        if (a.length > 0 && a[0].equalsIgnoreCase("spent")) {
            spent(sender, a);
            return;
        }
        List<Item> items = new ArrayList<>();
        String nick = a.length > 1 ? a[1] : "";
        try {
            if (a.length == 3 && a[0].equalsIgnoreCase("coins")) {
                long amount = Long.parseLong(a[2]);
                if (amount < 1 || amount > 10_000_000) throw new IllegalArgumentException("amount 1-10000000");
                items.add(new Item("coins", amount, null, 0));
            } else if ((a.length == 4 || a.length == 5) && a[0].equalsIgnoreCase("boost")) {
                int minutes = Integer.parseInt(a[3]);
                int count = a.length == 5 ? Integer.parseInt(a[4]) : 1;
                boolean ok = false;
                for (int l : Boosts.LENGTHS) ok |= l == minutes;
                if (!ok) throw new IllegalArgumentException("minutes 15/30/60/600/1440");
                if (count < 1 || count > 100) throw new IllegalArgumentException("count 1-100");
                String k = a[2].toLowerCase(Locale.ROOT);
                if (k.equals("coins") || k.equals("coin") || k.equals("combo")) items.add(new Item("boost", count, Boosts.Kind.COINS, minutes));
                if (k.equals("xp") || k.equals("combo")) items.add(new Item("boost", count, Boosts.Kind.XP, minutes));
                if (items.isEmpty()) throw new IllegalArgumentException("kind coins|xp|combo");
            } else throw new IllegalArgumentException("usage");
            if (!nick.matches("[A-Za-z0-9_]{3,16}")) throw new IllegalArgumentException("nick");
        } catch (IllegalArgumentException e) {
            sender.sendMessage("Usage: " + USAGE + (e.getMessage() == null || e.getMessage().equals("usage") ? "" : " (bad " + e.getMessage() + ")"));
            return;
        }
        String result = deliver(nick, items);
        purchased(nick, items);
        sender.sendMessage("rlshop: " + result);
        plugin.getLogger().info("Web shop: " + String.join(" ", a) + " -> " + result);
    }

    private String deliver(String nick, List<Item> items) {
        Player online = Bukkit.getPlayerExact(nick);
        if (online != null && plugin.accounts().authenticated(online)) {
            for (Item it : items) give(online, it);
            return "delivered to " + online.getName() + " (online)";
        }
        UUID id = online != null ? online.getUniqueId() : plugin.dataStore().find(nick);
        YamlConfiguration y = YamlConfiguration.loadConfiguration(file);
        if (id == null) {
            // never played: kept by name until that nick first joins
            String key = "names." + nick.toLowerCase(Locale.ROOT);
            for (Item it : items) add(y, key, it);
            save(y);
            return "kept for " + nick + " (has not joined yet)";
        }
        PlayerData d = plugin.dataStore().get(id);
        for (Item it : items) {
            if (it.kind() == null) {
                d.coins += it.amount();
                plugin.economy().gain(d.name, it.amount(), "web shop");
            } else (it.kind() == Boosts.Kind.COINS ? d.boosts : d.xpBoosts).merge(it.minutes(), (int) it.amount(), Integer::sum);
        }
        plugin.dataStore().markDirty();
        // the thank-you waits for the login
        String key = "notes." + id;
        for (Item it : items) add(y, key, it);
        save(y);
        return "added to " + d.name + "'s account (offline, thanked on the next login)";
    }

    /** Online and logged in: the coins / boosts with their usual messages and a thank-you. */
    private void give(Player p, Item it) {
        if (it.kind() == null) {
            plugin.addCoins(p, it.amount(), Lang.t(p, "boost.src.shop"));
            Lang.msg(p, "webshop.coins", Text.fmt(it.amount()));
        } else {
            plugin.boosts().give(p, it.kind(), it.minutes(), (int) it.amount(), "boost.src.shop");
            Lang.msg(p, "webshop.boost", it.amount(), Boosts.name(p, it.kind()), Boosts.length(it.minutes()));
        }
        Sfx.play(p, Sfx.CRATE_RARE, 0.8f, 1.2f);
    }

    /** Adds one item to a pending entry (coins add up, boosts per kind and length). */
    private static void add(YamlConfiguration y, String key, Item it) {
        if (it.kind() == null) y.set(key + ".coins", y.getLong(key + ".coins") + it.amount());
        else {
            String b = key + "." + it.kind().name().toLowerCase(Locale.ROOT) + "." + it.minutes();
            y.set(b, y.getInt(b) + (int) it.amount());
        }
    }

    private void save(YamlConfiguration y) {
        try {
            y.save(file);
        } catch (java.io.IOException e) {
            plugin.getLogger().warning("Could not save shop-pending.yml: " + e.getMessage());
        }
    }

    /** After the login (Vip#afterLogin): what was bought before the first join, and the thank-you for what came offline. */
    void claim(Player p) {
        if (!file.exists()) return;
        YamlConfiguration y = YamlConfiguration.loadConfiguration(file);
        String byName = "names." + p.getName().toLowerCase(Locale.ROOT), note = "notes." + p.getUniqueId();
        boolean changed = false;
        if (y.isConfigurationSection(byName)) {
            for (Item it : items(y.getConfigurationSection(byName))) give(p, it);
            y.set(byName, null);
            changed = true;
        }
        if (y.isConfigurationSection(note)) {
            for (Item it : items(y.getConfigurationSection(note))) {
                if (it.kind() == null) Lang.msg(p, "webshop.coins", Text.fmt(it.amount()));
                else Lang.msg(p, "webshop.boost", it.amount(), Boosts.name(p, it.kind()), Boosts.length(it.minutes()));
            }
            Sfx.play(p, Sfx.CRATE_RARE, 0.8f, 1.2f);
            y.set(note, null);
            changed = true;
        }
        if (changed) save(y);
    }

    private static List<Item> items(ConfigurationSection s) {
        List<Item> out = new ArrayList<>();
        if (s.getLong("coins") > 0) out.add(new Item("coins", s.getLong("coins"), null, 0));
        for (Boosts.Kind k : Boosts.Kind.values()) {
            ConfigurationSection b = s.getConfigurationSection(k.name().toLowerCase(Locale.ROOT));
            if (b == null) continue;
            for (String m : b.getKeys(false)) {
                int count = b.getInt(m);
                if (count > 0 && m.matches("\\d+")) out.add(new Item("boost", count, k, Integer.parseInt(m)));
            }
        }
        return out;
    }
}
