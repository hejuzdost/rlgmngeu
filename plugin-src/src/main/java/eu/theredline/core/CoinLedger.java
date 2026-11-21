package eu.theredline.core;

import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * What each player earned in the game they are in: every reward from playing (RedlineCore.gameCoins) is written
 * down with its base amount and the multiplier it got. When the victory show starts, everyone watching gets a
 * table of it in chat - what each coin was for, which boosts counted (the server's event or weekend boost, VIP,
 * their own boost), what the game paid in all and how many coins they have now. The list starts over when the
 * player leaves the lobby for a game, comes back to it, or the table has been shown.
 */
public final class CoinLedger {
    private record Entry(String reason, long base, long total) {}

    private final RedlineCore plugin;
    private final Map<UUID, List<Entry>> earned = new HashMap<>();

    public CoinLedger(RedlineCore plugin) {
        this.plugin = plugin;
    }

    /** A reward from playing: {@code reason} as shown (the player's language), before and after the boosts. */
    void record(Player p, String reason, long base, long total) {
        if (base <= 0 && total <= 0) return;
        earned.computeIfAbsent(p.getUniqueId(), k -> new ArrayList<>()).add(new Entry(reason, base, total));
    }

    /** A new game (or back in the lobby): the list starts over. */
    public void clear(Player p) {
        earned.remove(p.getUniqueId());
    }

    private static String x(double m) {
        return m == Math.floor(m) ? String.valueOf((long) m) : String.valueOf(Math.round(m * 100) / 100.0);
    }

    /** The table in chat; the list starts over after it. */
    public void summary(Player p) {
        List<Entry> list = earned.remove(p.getUniqueId());
        // the same reward several times (kills, rounds...) is one line with a count
        Map<String, long[]> rows = new LinkedHashMap<>();
        long base = 0, total = 0;
        if (list != null) for (Entry e : list) {
            long[] r = rows.computeIfAbsent(e.reason(), k -> new long[3]);
            r[0]++;
            r[1] += e.base();
            r[2] += e.total();
            base += e.base();
            total += e.total();
        }
        String rule = "<dark_gray><st>" + " ".repeat(64) + "</st>";
        p.sendMessage(Text.mm(rule));
        p.sendMessage(Text.mm(Lang.t(p, "ledger.head")));
        if (rows.isEmpty()) p.sendMessage(Text.mm(Lang.t(p, "ledger.none")));
        for (var e : rows.entrySet()) {
            long[] r = e.getValue();
            String count = r[0] > 1 ? Lang.t(p, "ledger.count", r[0]) : "";
            String boosted = r[2] != r[1] ? Lang.t(p, "ledger.boosted", Text.fmt(r[1])) : "";
            p.sendMessage(Text.mm(Lang.t(p, "ledger.row", Text.fmt(r[2]), e.getKey(), count, boosted)));
        }
        // the boosts as they are now
        double ev = plugin.boost(), vip = Vip.multiplier(p), own = plugin.boosts().personal(p, Boosts.Kind.COINS), all = plugin.coinMultiplier(p);
        List<String> parts = new ArrayList<>();
        if (ev > 1) parts.add(plugin.eventBoostLeft() > 0
                ? Lang.t(p, "ledger.boost.event", x(ev), Boosts.left(plugin.eventBoostLeft()))
                : Lang.t(p, "ledger.boost.weekend", x(ev)));
        if (vip > 1) parts.add(Lang.t(p, "ledger.boost.vip", x(vip)));
        if (own > 1) parts.add(Lang.t(p, "ledger.boost.own", x(own), Boosts.left(plugin.boosts().minutesLeft(p, Boosts.Kind.COINS))));
        else if (plugin.boosts().frozenMinutes(p, Boosts.Kind.COINS) > 0) parts.add(Lang.t(p, "ledger.boost.frozen"));
        if (parts.isEmpty()) p.sendMessage(Text.mm(Lang.t(p, "ledger.boost.none")));
        else {
            String max = all < ev + vip + own - 2 ? Lang.t(p, "ledger.boost.max") : "";
            p.sendMessage(Text.mm(Lang.t(p, "ledger.boosts", String.join("<dark_gray>, ", parts), x(all), max)));
        }
        if (total > base) p.sendMessage(Text.mm(Lang.t(p, "ledger.total.boosted", Text.fmt(total), Text.fmt(base), Text.fmt(total - base))));
        else p.sendMessage(Text.mm(Lang.t(p, "ledger.total", Text.fmt(total))));
        p.sendMessage(Text.mm(Lang.t(p, "ledger.balance", Text.fmt(plugin.data(p).coins))));
        p.sendMessage(Text.mm(rule));
    }
}
