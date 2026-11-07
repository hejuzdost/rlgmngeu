package eu.theredline.core;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Double coins and double XP. Three kinds; they add up (each adds its part above x1) and the total is at
 * most RedlineCore.MAX_MULTIPLIER:
 * <ul>
 *   <li>VIP x1.5 and VIP+ x2 all the time (Vip.multiplier);</li>
 *   <li>a personal x2 boost the player collected (from playing, level milestones or the Mystery crate) and
 *       switched on in the lobby for 15 min .. 24 h - while it runs it counts in every minigame;</li>
 *   <li>a server event x2 an admin starts in /admin (or the weekend x2), see RedlineCore#boost.</li>
 * </ul>
 * Collected boosts are kept in PlayerData#boosts (minutes -> how many), the running one ends at
 * PlayerData#boostUntil. During a server event a running boost is frozen (PlayerData#boostFrozen keeps the time
 * left, nothing is lost) and none can be switched on; when the event ends the boost goes on by itself.
 */
public final class Boosts {
    /** The lengths a boost comes in, in minutes. */
    public static final int[] LENGTHS = {15, 30, 60, 600, 1440};
    private static final Material[] ICONS = {Material.EXPERIENCE_BOTTLE, Material.EXPERIENCE_BOTTLE, Material.GLOW_BERRIES, Material.GOLDEN_CARROT, Material.ENCHANTED_GOLDEN_APPLE};
    public static final double PERSONAL = 2;

    private final RedlineCore plugin;

    public Boosts(RedlineCore plugin) {
        this.plugin = plugin;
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
            if (event && d.boostUntil > now) {
                d.boostFrozen += d.boostUntil - now;
                d.boostUntil = 0;
                plugin.dataStore().markDirty();
                Lang.msg(p, "boost.frozen.msg", left(frozenMinutes(p)));
                p.playSound(p.getLocation(), Sound.BLOCK_GLASS_BREAK, 0.5f, 1.6f);
                plugin.lobby().refreshSidebar(p);
            } else if (!event && d.boostFrozen > 0) {
                d.boostUntil = now + d.boostFrozen;
                d.boostFrozen = 0;
                plugin.dataStore().markDirty();
                Lang.msg(p, "boost.unfrozen.msg", left(minutesLeft(p)));
                p.playSound(p.getLocation(), Sound.BLOCK_BEACON_ACTIVATE, 0.7f, 1.4f);
                plugin.lobby().refreshSidebar(p);
            }
        }
    }

    /** Minutes of the player's boost waiting for the event to end (0 = none). */
    public long frozenMinutes(Player p) {
        long ms = plugin.data(p).boostFrozen;
        return ms <= 0 ? 0 : (ms + 59_999) / 60_000;
    }

    public void start() {
        Bukkit.getScheduler().runTaskTimer(plugin, this::freezeTick, 40L, 20L);
        // a minute before the end, and at the end: a heads-up
        Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            long now = System.currentTimeMillis();
            for (Player p : Bukkit.getOnlinePlayers()) {
                PlayerData d = plugin.data(p);
                if (d.boostUntil == 0) continue;
                long left = d.boostUntil - now;
                if (left <= 0) {
                    d.boostUntil = 0;
                    plugin.dataStore().markDirty();
                    Lang.msg(p, "boost.ended");
                    p.playSound(p.getLocation(), Sound.BLOCK_BEACON_DEACTIVATE, 0.7f, 1.2f);
                    plugin.lobby().refreshSidebar(p);
                } else if (left <= 60_000 && left > 40_000) Lang.msg(p, "boost.ending");
            }
        }, 20L * 20, 20L * 20);
    }

    /** x2 while the player's own boost runs, else x1. */
    public double personal(Player p) {
        return !event() && plugin.data(p).boostUntil > System.currentTimeMillis() ? PERSONAL : 1;
    }

    /** Minutes left of the running boost (0 = none). */
    public long minutesLeft(Player p) {
        long left = plugin.data(p).boostUntil - System.currentTimeMillis();
        return left <= 0 ? 0 : (left + 59_999) / 60_000;
    }

    /** "15 min", "1 h", "10 h". */
    public static String length(int minutes) {
        return minutes < 60 ? minutes + " min" : (minutes / 60) + " h";
    }

    public static String left(long minutes) {
        return minutes < 60 ? minutes + " min" : (minutes / 60) + " h " + (minutes % 60) + " min";
    }

    /** Hands over boosts to switch on later. */
    public void give(Player p, int minutes, int count, String sourceKey) {
        PlayerData d = plugin.data(p);
        d.boosts.merge(minutes, count, Integer::sum);
        plugin.dataStore().markDirty();
        Lang.msg(p, "boost.got", length(minutes), Lang.t(p, sourceKey));
        Sfx.play(p, Sfx.LEVELUP, 0.7f, 1.6f);
    }

    /** After a round: a small chance of a boost for everyone who played, twice as likely for the winners. */
    public void afterGame(Player p, boolean won) {
        double roll = ThreadLocalRandom.current().nextDouble() / (won ? 2 : 1);
        if (roll < 0.005) give(p, 60, 1, "boost.src.game");
        else if (roll < 0.02) give(p, 30, 1, "boost.src.game");
        else if (roll < 0.05) give(p, 15, 1, "boost.src.game");
    }

    // ---------------------------------------------------------------- the menu (/boost)

    public void menu(Player p) {
        PlayerData d = plugin.data(p);
        Menu m = Menu.themed(PackArt.Theme.SHOP, 4, Lang.t(p, "boost.title"));
        long running = minutesLeft(p);
        double vip = Vip.multiplier(p), event = plugin.boost();
        long frozen = frozenMinutes(p);
        List<String> info = new java.util.ArrayList<>(Lang.lines(p, "boost.info.lore", times(vip),
                running > 0 ? "<green>x2 <gray>(" + left(running) + ")" : frozen > 0 ? Lang.t(p, "boost.frozen.state", left(frozen)) : "<dark_gray>-",
                event > 1 ? "<gold>x" + times(event) : "<dark_gray>-", "<yellow><bold>x" + times(plugin.multiplier(p))));
        if (event > 1) {
            info.add("");
            info.addAll(Lang.lines(p, "boost.event.hint"));
        }
        m.set(4, Items.make(running > 0 ? Material.BEACON : Material.GLASS_BOTTLE, Lang.t(p, "boost.info.name"), info));
        for (int i = 0; i < LENGTHS.length; i++) {
            int minutes = LENGTHS[i], have = d.boosts.getOrDefault(minutes, 0);
            ItemStack it = Items.make(have > 0 ? ICONS[i] : Material.GRAY_DYE, Lang.t(p, "boost.item.name", length(minutes)),
                    Lang.lines(p, have > 0 ? "boost.item.lore" : "boost.item.none", have, length(minutes)));
            if (have > 0) it.setAmount(Math.min(64, have));
            m.set(20 + i, have > 0 ? Items.glow(it) : it, e -> activate(p, minutes));
        }
        m.set(31, Items.make(Material.BARRIER, Lang.t(p, "word.close")), e -> p.closeInventory());
        m.fill(Material.LIME_STAINED_GLASS_PANE);
        p.openInventory(m.getInventory());
    }

    private static String times(double b) {
        return b == Math.floor(b) ? String.valueOf((long) b) : String.valueOf(b).replace('.', ',');
    }

    /** Switches a boost on - in the lobby only; a running boost is lengthened. */
    private void activate(Player p, int minutes) {
        PlayerData d = plugin.data(p);
        int have = d.boosts.getOrDefault(minutes, 0);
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
        if (have == 1) d.boosts.remove(minutes);
        else d.boosts.put(minutes, have - 1);
        long now = System.currentTimeMillis();
        d.boostUntil = Math.max(now, d.boostUntil) + minutes * 60_000L;
        plugin.dataStore().markDirty();
        Lang.msg(p, "boost.on", length(minutes), left(minutesLeft(p)));
        p.playSound(p.getLocation(), Sound.BLOCK_BEACON_ACTIVATE, 0.8f, 1.2f);
        Sfx.play(p, Sfx.CRATE_RARE, 0.7f, 1.2f);
        plugin.lobby().refreshSidebar(p);
        menu(p);
    }
}
