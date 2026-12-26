package eu.theredline.core;

import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.OfflinePlayer;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;

import java.io.File;
import java.io.IOException;
import java.time.Duration;
import java.util.List;
import java.util.UUID;

/**
 * Coins from the team for a useful bug report, a player report or loyalty: 100 to 1000 coins by how
 * much it helped, at most once an hour per player. The player sees a big title; offline players get
 * it when they next join. Given from /bugs, the report menu, /odmena &lt;player&gt; or /reward on Discord.
 */
public final class StaffRewards implements Listener {
    public enum Kind { BUG, REPORT, LOYALTY }

    public static final int MIN = 100, MAX = 1000;
    private static final int[] AMOUNTS = {100, 250, 500, 750, 1000};
    private static final long COOLDOWN_MS = 60 * 60 * 1000L;

    private final RedlineCore plugin;
    private final File file;
    private final YamlConfiguration data;

    public StaffRewards(RedlineCore plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "staff-rewards.yml");
        this.data = YamlConfiguration.loadConfiguration(file);
    }

    private void save() {
        try {
            data.save(file);
        } catch (IOException e) {
            plugin.getLogger().warning("Could not save staff-rewards.yml: " + e.getMessage());
        }
    }

    private long waitLeft(UUID target) {
        return Math.max(0, data.getLong("last." + target, 0) + COOLDOWN_MS - System.currentTimeMillis());
    }

    public static Kind kind(String s) {
        if (s == null) return null;
        return switch (s.toLowerCase()) {
            case "bug", "chyba" -> Kind.BUG;
            case "report", "hrac", "hráč", "player" -> Kind.REPORT;
            case "loyalty", "vernost", "věrnost" -> Kind.LOYALTY;
            default -> null;
        };
    }

    /** /odmena &lt;player&gt; [amount] [chyba|report|vernost] */
    public void command(Player staff, String[] args) {
        if (Rank.level(staff) < Rank.STAFF) {
            Lang.msg(staff, "cmd.noperm");
            return;
        }
        if (args.length == 0) {
            Lang.msg(staff, "reward.usage");
            return;
        }
        OfflinePlayer t = Bukkit.getOfflinePlayerIfCached(args[0]);
        if (t == null || (!t.hasPlayedBefore() && !t.isOnline())) {
            Lang.msg(staff, "cmd.player.unknown", args[0]);
            return;
        }
        Kind k = args.length > 2 ? kind(args[2]) : null;
        if (args.length > 1 && !args[1].equals("_")) {
            int amount;
            try {
                amount = Integer.parseInt(args[1]);
            } catch (NumberFormatException e) {
                Lang.msg(staff, "reward.usage");
                return;
            }
            give(staff, t.getUniqueId(), t.getName(), amount, k == null ? Kind.LOYALTY : k);
            return;
        }
        menu(staff, t.getUniqueId(), t.getName(), k);
    }

    /** Choose the reason (if not given) and the amount. */
    public void menu(Player staff, UUID target, String name, Kind kind) {
        Menu m = Menu.paint(staff, PackArt.Theme.ADMIN, 3, Lang.t(staff, "reward.title", name));
        long left = waitLeft(target);
        if (left > 0) {
            m.set(4, Items.make(Material.CLOCK, Lang.t(staff, "reward.cooldown.name"), Lang.lines(staff, "reward.cooldown.lore", (left + 59_999) / 60_000)));
        }
        if (kind == null) {
            Material[] icons = {Material.SPIDER_EYE, Material.IRON_SWORD, Material.NETHER_STAR};
            for (Kind k : Kind.values())
                m.set(11 + k.ordinal() * 2, Items.make(icons[k.ordinal()], Lang.t(staff, "reward.kind." + k.name().toLowerCase())),
                        e -> menu(staff, target, name, k));
        } else {
            m.set(4, left > 0 ? Items.make(Material.CLOCK, Lang.t(staff, "reward.cooldown.name"), Lang.lines(staff, "reward.cooldown.lore", (left + 59_999) / 60_000))
                    : Items.make(Material.PAPER, Lang.t(staff, "reward.kind." + kind.name().toLowerCase()), Lang.lines(staff, "reward.pick")));
            Material[] icons = {Material.IRON_NUGGET, Material.GOLD_NUGGET, Material.GOLD_INGOT, Material.GOLD_BLOCK, Material.DIAMOND};
            for (int i = 0; i < AMOUNTS.length; i++) {
                int a = AMOUNTS[i];
                m.set(11 + i, Items.make(icons[i], Lang.t(staff, "reward.amount", Text.fmt(a)), Lang.lines(staff, "reward.amount.lore." + i)), e -> {
                    staff.closeInventory();
                    give(staff, target, name, a, kind);
                });
            }
        }
        m.fill(Material.GRAY_STAINED_GLASS_PANE);
        staff.openInventory(m.getInventory());
    }

    public void give(Player staff, UUID target, String name, int amount, Kind kind) {
        if (amount < MIN || amount > MAX) {
            Lang.msg(staff, "reward.range", MIN, MAX);
            return;
        }
        if (target.equals(staff.getUniqueId()) && Rank.level(staff) < Rank.ADMINISTRATOR) {
            Lang.msg(staff, "reward.self");
            return;
        }
        long left = waitLeft(target);
        if (left > 0) {
            Lang.msg(staff, "reward.wait", name, (left + 59_999) / 60_000);
            return;
        }
        pay(staff.getName(), target, name, amount, kind);
    }

    /** From Discord, by a team member whose account is linked. Null when it went through, otherwise why not. */
    public String giveFromDiscord(String by, UUID byId, int level, UUID target, String name, int amount, Kind kind) {
        if (amount < MIN || amount > MAX) return "❌ Odměna musí být mezi " + MIN + " a " + MAX + " coiny.";
        if (target.equals(byId) && level < Rank.ADMINISTRATOR) return "❌ Sám sobě odměnu dát nemůžeš.";
        long left = waitLeft(target);
        if (left > 0) return "❌ **" + name + "** už odměnu dostal, další bude možná za " + (left + 59_999) / 60_000 + " min.";
        pay(by, target, name, amount, kind);
        return null;
    }

    private void pay(String by, UUID target, String name, int amount, Kind kind) {
        data.set("last." + target, System.currentTimeMillis());
        Player online = Bukkit.getPlayer(target);
        if (online != null) deliver(online, amount, kind);
        else {
            // paid when they next join
            List<String> pending = data.getStringList("pending." + target);
            pending.add(amount + ":" + kind.name());
            data.set("pending." + target, pending);
        }
        save();
        plugin.punishments().staff("reward.staff", l -> new Object[]{by, name, Text.fmt(amount), Lang.t(l, "reward.kind." + kind.name().toLowerCase())});
        plugin.getLogger().info("[Reward] " + by + " gave " + name + " " + amount + " coins (" + kind + ")");
    }

    /** The coins and the big thank-you in the middle of the screen. */
    private void deliver(Player p, int amount, Kind kind) {
        String why = Lang.t(p, "reward.why." + kind.name().toLowerCase());
        plugin.addCoins(p, amount, why);
        show(p, amount, why);
    }

    private void show(Player p, int amount, String why) {
        p.showTitle(Title.title(Text.mm(Lang.t(p, "reward.big", Text.fmt(amount))), Text.mm(Lang.t(p, "reward.big.sub", why)),
                Title.Times.times(Duration.ofMillis(400), Duration.ofSeconds(5), Duration.ofMillis(1000))));
        Lang.msg(p, "reward.msg", Text.fmt(amount), why);
        Sfx.play(p, Sfx.CRATE_BIG);
        Sfx.play(p, Sfx.LEVELUP, 1f, 1.2f);
        p.getWorld().spawnParticle(Particle.TOTEM_OF_UNDYING, p.getLocation().add(0, 1, 0), 60, 0.6, 0.9, 0.6, 0.3);
    }

    /** Rewards given while offline are paid on the next join, with the thank-you. */
    @EventHandler
    public void onJoin(PlayerJoinEvent e) {
        Player p = e.getPlayer();
        List<String> pending = new java.util.ArrayList<>(data.getStringList("pending." + p.getUniqueId()));
        data.set("pending." + p.getUniqueId(), null);
        // rewards that went to an older record of the same name (before the lookup picked the right one)
        org.bukkit.configuration.ConfigurationSection all = data.getConfigurationSection("pending");
        if (all != null) for (String k : all.getKeys(false)) {
            if (k.equals(p.getUniqueId().toString())) continue;
            try {
                PlayerData other = plugin.dataStore().peek(java.util.UUID.fromString(k));
                if (other == null || other.name == null || !other.name.equalsIgnoreCase(p.getName())) continue;
            } catch (IllegalArgumentException ex) {
                continue;
            }
            pending.addAll(data.getStringList("pending." + k));
            data.set("pending." + k, null);
        }
        if (pending.isEmpty()) {
            save();
            return;
        }
        save();
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (!p.isOnline()) return;
            int total = 0;
            String why = "";
            for (String s : pending) {
                String[] parts = s.split(":");
                total += Integer.parseInt(parts[0]);
                why = Lang.t(p, "reward.why." + parts[1].toLowerCase());
            }
            plugin.addCoins(p, total, why);
            show(p, total, why);
        }, 20L * 45);
    }
}
