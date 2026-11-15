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
 */
final class ShopDelivery {
    private static final String USAGE = "rlshop coins <nick> <amount> | rlshop boost <nick> coins|xp|combo <minutes> [count]";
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
    }

    /** One thing bought: coins (amount) or boosts of one kind (minutes, count). */
    private record Item(String what, long amount, Boosts.Kind kind, int minutes) {}

    private void command(CommandSender sender, String[] a) {
        if (sender instanceof Player p && Rank.level(p) < 100) {
            Lang.msg(p, "cmd.noperm");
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
