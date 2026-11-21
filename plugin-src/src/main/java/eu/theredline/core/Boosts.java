package eu.theredline.core;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Personal boosts, two kinds of their own: the <b>coin boost</b> doubles the coins from minigames, the <b>XP boost</b>
 * doubles the level XP. Each is collected, switched on and runs on its own. With VIP (x1.5 / x2) and a server event
 * (x2) they add up per kind (each adds its part above x1), at most RedlineCore.MAX_MULTIPLIER:
 * <ul>
 *   <li>VIP x1.5 and VIP+ x2 all the time, on coins and XP (Vip.multiplier);</li>
 *   <li>a personal x2 boost of either kind the player collected (from playing, level milestones, quests or the
 *       Mystery crate) and switched on in the lobby for 15 min .. 24 h - while it runs it counts in every minigame;</li>
 *   <li>a server event x2 on coins and XP an admin starts in /admin (or the weekend x2), see RedlineCore#boost.</li>
 * </ul>
 * Collected boosts are kept in PlayerData (minutes -> how many), each running one ends at its own time. During a
 * server event the running boosts are frozen (the time left is kept) and none can be switched on; when it ends they
 * go on by themselves.
 */
public final class Boosts {
    /** The two kinds. */
    public enum Kind { COINS, XP }

    /** The lengths a boost comes in, in minutes. */
    public static final int[] LENGTHS = {15, 30, 60, 600, 1440};
    private static final Material[] COIN_ICONS = {Material.GOLD_NUGGET, Material.GOLD_NUGGET, Material.GOLD_INGOT, Material.GOLD_BLOCK, Material.RAW_GOLD_BLOCK};
    private static final Material[] XP_ICONS = {Material.EXPERIENCE_BOTTLE, Material.EXPERIENCE_BOTTLE, Material.GLOW_BERRIES, Material.GOLDEN_CARROT, Material.ENCHANTED_GOLDEN_APPLE};
    public static final double PERSONAL = 2;

    private final RedlineCore plugin;

    public Boosts(RedlineCore plugin) {
        this.plugin = plugin;
    }

    // ---------------------------------------------------------------- the player's data of one kind

    private static Map<Integer, Integer> owned(PlayerData d, Kind k) {
        return k == Kind.COINS ? d.boosts : d.xpBoosts;
    }

    private static long until(PlayerData d, Kind k) {
        return k == Kind.COINS ? d.boostUntil : d.xpBoostUntil;
    }

    private static void until(PlayerData d, Kind k, long v) {
        if (k == Kind.COINS) d.boostUntil = v;
        else d.xpBoostUntil = v;
    }

    private static long frozen(PlayerData d, Kind k) {
        return k == Kind.COINS ? d.boostFrozen : d.xpBoostFrozen;
    }

    private static void frozen(PlayerData d, Kind k, long v) {
        if (k == Kind.COINS) d.boostFrozen = v;
        else d.xpBoostFrozen = v;
    }

    /** "Coin boost" / "XP boost" in the player's language. */
    public static String name(Player p, Kind k) {
        return Lang.t(p, k == Kind.COINS ? "boost.kind.coins" : "boost.kind.xp");
    }

    /** A server event (weekend x2 or one an admin started) is on. */
    private boolean event() {
        return plugin.boost() > 1;
    }

    /** Every second: boosts freeze as an event starts and go on when it is over. */
    private void freezeTick() {
        boolean event = event();
        long now = System.currentTimeMillis();
        for (Player p : Bukkit.getOnlinePlayers()) {
            PlayerData d = plugin.data(p);
            for (Kind k : Kind.values()) {
                if (event && until(d, k) > now) {
                    frozen(d, k, frozen(d, k) + until(d, k) - now);
                    until(d, k, 0);
                    plugin.dataStore().markDirty();
                    Lang.msg(p, "boost.frozen.msg", name(p, k), left(frozenMinutes(p, k)));
                    p.playSound(p.getLocation(), Sound.BLOCK_GLASS_BREAK, 0.5f, 1.6f);
                    plugin.lobby().refreshSidebar(p);
                } else if (!event && frozen(d, k) > 0) {
                    until(d, k, now + frozen(d, k));
                    frozen(d, k, 0);
                    plugin.dataStore().markDirty();
                    Lang.msg(p, "boost.unfrozen.msg", name(p, k), left(minutesLeft(p, k)));
                    p.playSound(p.getLocation(), Sound.BLOCK_BEACON_ACTIVATE, 0.7f, 1.4f);
                    plugin.lobby().refreshSidebar(p);
                }
            }
        }
    }

    /** Minutes of a boost waiting for the event to end (0 = none). */
    public long frozenMinutes(Player p, Kind k) {
        long ms = frozen(plugin.data(p), k);
        return ms <= 0 ? 0 : (ms + 59_999) / 60_000;
    }

    public void start() {
        Bukkit.getScheduler().runTaskTimer(plugin, this::freezeTick, 40L, 20L);
        // a minute before the end, and at the end: a heads-up
        Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            long now = System.currentTimeMillis();
            for (Player p : Bukkit.getOnlinePlayers()) {
                PlayerData d = plugin.data(p);
                for (Kind k : Kind.values()) {
                    if (until(d, k) == 0) continue;
                    long left = until(d, k) - now;
                    if (left <= 0) {
                        until(d, k, 0);
                        plugin.dataStore().markDirty();
                        Lang.msg(p, "boost.ended", name(p, k));
                        p.playSound(p.getLocation(), Sound.BLOCK_BEACON_DEACTIVATE, 0.7f, 1.2f);
                        plugin.lobby().refreshSidebar(p);
                    } else if (left <= 60_000 && left > 40_000) Lang.msg(p, "boost.ending", name(p, k));
                }
            }
        }, 20L * 20, 20L * 20);
    }

    /** x2 while the player's own boost of this kind runs, else x1. */
    public double personal(Player p, Kind k) {
        return !event() && until(plugin.data(p), k) > System.currentTimeMillis() ? PERSONAL : 1;
    }

    /** Minutes left of the running boost of this kind (0 = none). */
    public long minutesLeft(Player p, Kind k) {
        long left = until(plugin.data(p), k) - System.currentTimeMillis();
        return left <= 0 ? 0 : (left + 59_999) / 60_000;
    }

    /** All the boosts the player has collected, of both kinds. */
    public int ownedCount(Player p) {
        PlayerData d = plugin.data(p);
        int n = 0;
        for (int c : d.boosts.values()) n += c;
        for (int c : d.xpBoosts.values()) n += c;
        return n;
    }

    /** "15 min", "1 h", "10 h". */
    public static String length(int minutes) {
        return minutes < 60 ? minutes + " min" : (minutes / 60) + " h";
    }

    public static String left(long minutes) {
        return minutes < 60 ? minutes + " min" : (minutes / 60) + " h " + (minutes % 60) + " min";
    }

    /** Hands over boosts of one kind to switch on later. */
    public void give(Player p, Kind k, int minutes, int count, String sourceKey) {
        owned(plugin.data(p), k).merge(minutes, count, Integer::sum);
        plugin.dataStore().markDirty();
        Lang.msg(p, "boost.got", name(p, k), length(minutes), Lang.t(p, sourceKey));
        Sfx.play(p, Sfx.LEVELUP, 0.7f, 1.6f);
    }

    /** A boost of a random kind (games, the crate, drops). */
    public void give(Player p, int minutes, int count, String sourceKey) {
        give(p, ThreadLocalRandom.current().nextBoolean() ? Kind.COINS : Kind.XP, minutes, count, sourceKey);
    }

    /** After a round: a small chance of a boost for everyone who played, twice as likely for the winners. */
    public void afterGame(Player p, boolean won) {
        double roll = ThreadLocalRandom.current().nextDouble() / (won ? 2 : 1);
        if (roll < 0.005) give(p, 60, 1, "boost.src.game");
        else if (roll < 0.02) give(p, 30, 1, "boost.src.game");
        else if (roll < 0.05) give(p, 15, 1, "boost.src.game");
    }

    // ---------------------------------------------------------------- the menu (/boost)

    /** Coin boosts in the second row, XP boosts in the third, what multiplies the rewards now at the top. */
    public void menu(Player p) {
        PlayerData d = plugin.data(p);
        Menu m = Menu.themed(PackArt.Theme.SHOP, 5, Lang.t(p, "boost.title")).icons();
        double vip = Vip.multiplier(p), event = plugin.boost();
        List<String> info = new java.util.ArrayList<>(Lang.lines(p, "boost.info.lore", times(vip), running(p, Kind.COINS), running(p, Kind.XP),
                event > 1 ? "<gold>x" + times(event) : "<dark_gray>-",
                "<yellow><bold>x" + times(plugin.coinMultiplier(p)), "<yellow><bold>x" + times(plugin.xpMultiplier(p))));
        if (event > 1) {
            info.add("");
            info.addAll(Lang.lines(p, "boost.event.hint"));
        }
        boolean any = minutesLeft(p, Kind.COINS) > 0 || minutesLeft(p, Kind.XP) > 0;
        m.set(4, Items.make(any ? Material.BEACON : Material.GLASS_BOTTLE, Lang.t(p, "boost.info.name"), info));
        for (Kind k : Kind.values()) {
            int row = k == Kind.COINS ? 1 : 2;
            m.set(row * 9 + 1, Items.make(k == Kind.COINS ? Material.SUNFLOWER : Material.EXPERIENCE_BOTTLE, Lang.t(p, k == Kind.COINS ? "boost.row.coins" : "boost.row.xp"),
                    Lang.lines(p, k == Kind.COINS ? "boost.row.coins.lore" : "boost.row.xp.lore", running(p, k))));
            Material[] icons = k == Kind.COINS ? COIN_ICONS : XP_ICONS;
            for (int i = 0; i < LENGTHS.length; i++) {
                int minutes = LENGTHS[i], have = owned(d, k).getOrDefault(minutes, 0);
                ItemStack it = Items.make(have > 0 ? icons[i] : Material.GRAY_DYE, Lang.t(p, k == Kind.COINS ? "boost.item.coins" : "boost.item.xp", length(minutes)),
                        Lang.lines(p, have > 0 ? (k == Kind.COINS ? "boost.item.lore.coins" : "boost.item.lore.xp") : "boost.item.none", have, length(minutes)));
                if (have > 0) it.setAmount(Math.min(64, have));
                Kind kind = k;
                m.set(row * 9 + 3 + i, have > 0 ? PackMenuIcons.with(Items.glow(it), kind == Kind.COINS ? "m_coin_boost" : "m_xp_boost") : it, e -> activate(p, kind, minutes));
            }
        }
        m.set(40, Items.make(Material.BARRIER, Lang.t(p, "word.close")), e -> p.closeInventory());
        m.fill(Material.LIME_STAINED_GLASS_PANE);
        p.openInventory(m.getInventory());
    }

    /** "x2 (12 min)", frozen, or "-". */
    private String running(Player p, Kind k) {
        long run = minutesLeft(p, k), fr = frozenMinutes(p, k);
        return run > 0 ? "<green>x2 <gray>(" + left(run) + ")" : fr > 0 ? Lang.t(p, "boost.frozen.state", left(fr)) : "<dark_gray>-";
    }

    static String times(double b) {
        return b == Math.floor(b) ? String.valueOf((long) b) : String.valueOf(b).replace('.', ',');
    }

    /** Switches a boost on - in the lobby only; a running one of the same kind is lengthened. */
    private void activate(Player p, Kind k, int minutes) {
        PlayerData d = plugin.data(p);
        Map<Integer, Integer> own = owned(d, k);
        int have = own.getOrDefault(minutes, 0);
        if (have <= 0) {
            Sfx.play(p, Sfx.ERROR, 0.7f, 1f);
            return;
        }
        if (event()) {
            Sfx.play(p, Sfx.ERROR, 0.7f, 1f);
            Lang.msg(p, "boost.event.noactivate");
            return;
        }
        if (!plugin.lobby().inMainLobby(p) && !plugin.gameLobby().inside(p.getLocation())) {
            Lang.msg(p, "boost.lobbyonly");
            p.closeInventory();
            return;
        }
        if (have == 1) own.remove(minutes);
        else own.put(minutes, have - 1);
        long now = System.currentTimeMillis();
        until(d, k, Math.max(now, until(d, k)) + minutes * 60_000L);
        plugin.dataStore().markDirty();
        Lang.msg(p, "boost.on", name(p, k), left(minutesLeft(p, k)));
        p.playSound(p.getLocation(), Sound.BLOCK_BEACON_ACTIVATE, 0.8f, 1.2f);
        Sfx.play(p, Sfx.CRATE_RARE, 0.7f, 1.2f);
        plugin.lobby().refreshSidebar(p);
        menu(p);
    }
}
