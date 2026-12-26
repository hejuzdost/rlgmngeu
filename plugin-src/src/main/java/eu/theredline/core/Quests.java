package eu.theredline.core;

import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.time.temporal.IsoFields;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.ToLongFunction;

/**
 * Daily and weekly quests: three new ones every day and one bigger one every week. A quest counts a stat the
 * games already keep (wins, beds, kills, fish...) from the moment it was given, so no game has to report
 * anything - the progress is checked every few seconds. Finished quests pay coins and level XP at once
 * (the weekly one a boost too). One daily quest a day can be swapped for another (VIP: two, VIP+: three).
 */
public final class Quests {
    /** One kind of quest: what it counts, how many, the reward and its icon. */
    private record Def(String id, ToLongFunction<PlayerData> stat, int target, int coins, int xp, Material icon) {}

    private static long wins(PlayerData d) {
        return d.bwWins + d.plWins + d.bbWins + d.sbWins + d.duelWins + d.pgWins;
    }

    private static long games(PlayerData d) {
        return d.bwGames + d.plGames + d.bbGames + d.sbGames + d.pgGames + d.spyGames + d.duelWins + d.duelLosses;
    }

    private static long kills(PlayerData d) {
        return d.bwKills + d.plKills;
    }

    private static final Map<String, Def> DAILY = new LinkedHashMap<>(), WEEKLY = new LinkedHashMap<>();

    private static void daily(String id, ToLongFunction<PlayerData> stat, int target, int coins, int xp, Material icon) {
        DAILY.put(id, new Def(id, stat, target, coins, xp, icon));
    }

    private static void weekly(String id, ToLongFunction<PlayerData> stat, int target, int coins, int xp, Material icon) {
        WEEKLY.put(id, new Def(id, stat, target, coins, xp, icon));
    }

    static {
        daily("wins", Quests::wins, 2, 200, 150, Material.GOLDEN_SWORD);
        daily("bw_win", d -> d.bwWins, 1, 200, 150, Material.RED_BED);
        daily("bw_beds", d -> d.bwBeds, 2, 150, 120, Material.WHITE_BED);
        daily("pl_win", d -> d.plWins, 1, 200, 150, Material.BEDROCK);
        daily("bb_games", d -> d.bbGames, 2, 120, 100, Material.BRICKS);
        daily("sb_games", d -> d.sbGames, 2, 120, 100, Material.SEA_LANTERN);
        daily("pg_games", d -> d.pgGames, 2, 150, 120, Material.CAKE);
        daily("spy_games", d -> d.spyGames, 2, 150, 120, Material.SPYGLASS);
        daily("duel_wins", d -> d.duelWins, 3, 150, 120, Material.DIAMOND_SWORD);
        daily("fish", d -> d.fishCaught, 10, 100, 80, Material.FISHING_ROD);
        daily("play", d -> d.playMinutes, 60, 150, 100, Material.CLOCK);
        weekly("w_wins", Quests::wins, 15, 1500, 1000, Material.GOLD_BLOCK);
        weekly("w_games", Quests::games, 30, 1200, 800, Material.CHEST);
        weekly("w_beds", d -> d.bwBeds, 15, 1200, 800, Material.RED_BED);
        weekly("w_kills", Quests::kills, 40, 1200, 800, Material.NETHERITE_SWORD);
        weekly("w_play", d -> d.playMinutes, 300, 1200, 800, Material.CLOCK);
    }

    public static final int PER_DAY = 3;

    /** Daily quests: 3, VIP and VIP+ get a 4th. */
    public static int perDay(PlayerData d) {
        return PER_DAY + (Vip.tier(d) >= 1 ? 1 : 0);
    }

    public int perDay(Player p) {
        return perDay(plugin.data(p));
    }
    /** Minutes of the boost a finished weekly quest gives. */
    private static final int WEEKLY_BOOST = 60;

    private final RedlineCore plugin;

    public Quests(RedlineCore plugin) {
        this.plugin = plugin;
    }

    public void start() {
        Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            for (Player p : Bukkit.getOnlinePlayers()) check(p);
        }, 100L, 100L);
    }

    private static long today() {
        return LocalDate.now().toEpochDay();
    }

    private static long week() {
        LocalDate d = LocalDate.now();
        return d.get(IsoFields.WEEK_BASED_YEAR) * 100L + d.get(IsoFields.WEEK_OF_WEEK_BASED_YEAR);
    }

    // ---------------------------------------------------------------- state ("id:start:done")

    private static String[] parts(String q) {
        String[] s = q == null ? new String[0] : q.split(":");
        return s.length == 3 ? s : null;
    }

    /** A running quest counted from a lower start, when a game and its numbers left the server. */
    static String lower(String q, int wins, int games, int kills) {
        String[] s = parts(q);
        if (s == null) return q;
        int by = switch (s[0]) {
            case "wins", "w_wins" -> wins;
            case "w_games" -> games;
            case "w_kills" -> kills;
            default -> 0;
        };
        return s[0] + ":" + Math.max(0, Long.parseLong(s[1]) - by) + ":" + s[2];
    }

    private static String entry(Def d, long start, boolean done) {
        return d.id() + ":" + start + ":" + (done ? 1 : 0);
    }

    /** New quests when the day or the week changed. */
    private void roll(PlayerData d) {
        boolean changed = false;
        if (d.questDay != today()) {
            d.questDay = today();
            d.questRerolls = 0;
            d.quests.clear();
            List<Def> pool = new ArrayList<>(DAILY.values());
            java.util.Collections.shuffle(pool);
            for (int i = 0; i < perDay(d) && i < pool.size(); i++) d.quests.add(entry(pool.get(i), pool.get(i).stat().applyAsLong(d), false));
            changed = true;
        }
        // a quest of a game that is gone makes room for another one
        if (d.quests.removeIf(q -> parts(q) == null || !DAILY.containsKey(parts(q)[0]))) changed = true;
        // VIP bought during the day: the extra quest comes at once
        if (d.quests.size() < perDay(d)) {
            java.util.Set<String> have = new java.util.HashSet<>();
            for (String q : d.quests) if (parts(q) != null) have.add(parts(q)[0]);
            List<Def> pool = new ArrayList<>(DAILY.values());
            java.util.Collections.shuffle(pool);
            for (Def x : pool) {
                if (d.quests.size() >= perDay(d)) break;
                if (have.add(x.id())) d.quests.add(entry(x, x.stat().applyAsLong(d), false));
            }
            changed = true;
        }
        if (d.questWeek != week()) {
            d.questWeek = week();
            List<Def> pool = new ArrayList<>(WEEKLY.values());
            Def w = pool.get(ThreadLocalRandom.current().nextInt(pool.size()));
            d.weeklyQuest = entry(w, w.stat().applyAsLong(d), false);
            changed = true;
        }
        if (changed) plugin.dataStore().markDirty();
    }

    /** Pays every quest that is now done. */
    private void check(Player p) {
        PlayerData d = plugin.data(p);
        roll(d);
        for (int i = 0; i < d.quests.size(); i++) {
            String[] q = parts(d.quests.get(i));
            if (q == null || q[2].equals("1")) continue;
            Def def = DAILY.get(q[0]);
            if (def == null || def.stat().applyAsLong(d) - Long.parseLong(q[1]) < def.target()) continue;
            d.quests.set(i, entry(def, Long.parseLong(q[1]), true));
            finish(p, def, false);
        }
        String[] w = parts(d.weeklyQuest);
        if (w != null && w[2].equals("0")) {
            Def def = WEEKLY.get(w[0]);
            if (def != null && def.stat().applyAsLong(d) - Long.parseLong(w[1]) >= def.target()) {
                d.weeklyQuest = entry(def, Long.parseLong(w[1]), true);
                finish(p, def, true);
            }
        }
    }

    private void finish(Player p, Def def, boolean weekly) {
        plugin.dataStore().markDirty();
        String name = Lang.t(p, "quest." + def.id(), def.target());
        plugin.addCoins(p, def.coins(), Lang.t(p, "quest.reason"));
        Levels.add(plugin, p, def.xp());
        if (weekly) plugin.boosts().give(p, Boosts.Kind.COINS, WEEKLY_BOOST, 1, "boost.src.quest");
        Lang.msg(p, weekly ? "quest.done.weekly" : "quest.done", name, Text.fmt(def.coins()), def.xp());
        p.showTitle(Title.title(net.kyori.adventure.text.Component.empty(), Text.mm(Lang.t(p, weekly ? "quest.title.weekly" : "quest.title")),
                Title.Times.times(Duration.ofMillis(200), Duration.ofSeconds(2), Duration.ofMillis(500))));
        Sfx.play(p, Sfx.ACHIEVEMENT, 0.7f, 1.3f);
        PlayerData d = plugin.data(p);
        boolean all = d.quests.stream().allMatch(s -> s.endsWith(":1"));
        if (!weekly && all) Lang.msg(p, "quest.alldone");
    }

    // ---------------------------------------------------------------- menu

    public int doneToday(Player p) {
        PlayerData d = plugin.data(p);
        roll(d);
        return (int) d.quests.stream().filter(s -> s.endsWith(":1")).count();
    }

    private int rerolls(Player p) {
        return 1 + Vip.tier(p);
    }

    private ItemStack icon(Player p, PlayerData d, String state, Map<String, Def> defs, boolean weekly, boolean canReroll) {
        String[] q = parts(state);
        if (q == null || !defs.containsKey(q[0])) return Items.make(Material.BARRIER, "<gray>-");
        Def def = defs.get(q[0]);
        boolean done = q[2].equals("1");
        long have = Math.min(def.target(), Math.max(0, def.stat().applyAsLong(d) - Long.parseLong(q[1])));
        int filled = (int) (20 * have / def.target());
        String bar = "<green>" + "|".repeat(filled) + "<dark_gray>" + "|".repeat(20 - filled);
        List<String> lore = new ArrayList<>(Lang.lines(p, "quest.lore", have, def.target(), bar, Text.fmt(def.coins()), def.xp()));
        if (weekly) lore.add(Lang.t(p, "quest.lore.boost", Boosts.length(WEEKLY_BOOST)));
        lore.add("");
        lore.add(Lang.t(p, done ? "quest.lore.done" : canReroll ? "quest.lore.reroll" : "quest.lore.going"));
        ItemStack it = Items.make(done ? Material.LIME_DYE : def.icon(), (done ? "<green><bold>✔ " : "<yellow><bold>") + Lang.t(p, "quest." + def.id(), def.target()), lore);
        return done ? PackMenuIcons.with(Items.glow(it), "m_yes") : it;
    }

    /** One quest's row: its icon and a progress bar of five parts with the same text. */
    private void row(Menu m, int slot, PlayerData d, String state, Map<String, Def> defs, ItemStack icon) {
        m.set(slot, icon);
        String[] q = parts(state);
        if (q == null || !defs.containsKey(q[0])) return;
        Def def = defs.get(q[0]);
        double part = q[2].equals("1") ? 1 : Math.min(0.99, Math.max(0, def.stat().applyAsLong(d) - Long.parseLong(q[1])) / (double) def.target());
        var meta = icon.getItemMeta();
        var mini = net.kyori.adventure.text.minimessage.MiniMessage.miniMessage();
        m.bar(slot + 1, 5, part, mini.serialize(meta.displayName()), meta.lore() == null ? List.of() : meta.lore().stream().map(mini::serialize).toList());
    }

    private static ItemStack tick(Player p) {
        return PackMenuIcons.with(Items.make(Material.LIME_DYE, Lang.t(p, "quest.lore.done")), "m_yes");
    }

    /** /ukoly: today's three quests, this week's one and when they renew. */
    public void menu(Player p) {
        PlayerData d = plugin.data(p);
        roll(d);
        // every quest has a row: what it is, how far it is, the button to swap it; VIPs have a fourth one
        int daily = Math.min(4, d.quests.size());
        Menu m = Menu.look(p, daily > 3 ? MenuLook.QUESTS_VIP : MenuLook.QUESTS, Lang.t(p, "quest.title.menu")).icons();
        int left = Math.max(0, rerolls(p) - d.questRerolls);
        for (int i = 0; i < daily; i++) {
            int index = i;
            String state = d.quests.get(i);
            boolean done = state.endsWith(":1");
            row(m, 9 * i + 2, d, state, DAILY, icon(p, d, state, DAILY, false, left > 0 && !done));
            if (done) m.set(9 * i + 8, tick(p));
            else m.set(9 * i + 8, PackMenuIcons.with(Items.make(Material.PAPER, Lang.t(p, "quest.swap"), Lang.lines(p, left > 0 ? "quest.swap.lore" : "quest.swap.none", left)), "restart"), e -> reroll(p, index));
        }
        int week = daily > 3 ? 38 : 29;
        row(m, week, d, d.weeklyQuest, WEEKLY, icon(p, d, d.weeklyQuest, WEEKLY, true, false));
        String[] w = parts(d.weeklyQuest);
        if (w != null && w[2].equals("1")) m.set(week + 6, tick(p));
        long toDay = ChronoUnit.MINUTES.between(LocalDateTime.now(), LocalDate.now().plusDays(1).atStartOfDay());
        m.chip(week + 9, 4, Items.make(Material.CLOCK, Lang.t(p, "quest.info.name"), Lang.lines(p, "quest.info.lore", toDay / 60, toDay % 60, left)), null);
        m.chip(week + 13, 3, Items.make(Material.EXPERIENCE_BOTTLE, Lang.t(p, "level.title"), Lang.t(p, "word.click.open")), e -> Levels.menu(plugin, p));
        m.back(p, () -> Menus.game(p));
        m.fill(Material.PURPLE_STAINED_GLASS_PANE);
        p.openInventory(m.getInventory());
    }

    /** Swaps a daily quest for another one the player doesn't have today. */
    private void reroll(Player p, int index) {
        PlayerData d = plugin.data(p);
        if (d.questRerolls >= rerolls(p)) {
            Lang.msg(p, "quest.noreroll");
            return;
        }
        List<String> have = d.quests.stream().map(s -> s.split(":")[0]).toList();
        List<Def> pool = new ArrayList<>(DAILY.values().stream().filter(def -> !have.contains(def.id())).toList());
        if (pool.isEmpty()) return;
        Def def = pool.get(ThreadLocalRandom.current().nextInt(pool.size()));
        d.quests.set(index, entry(def, def.stat().applyAsLong(d), false));
        d.questRerolls++;
        plugin.dataStore().markDirty();
        p.playSound(p.getLocation(), Sound.ITEM_BOOK_PAGE_TURN, 1f, 1f);
        Lang.msg(p, "quest.rerolled", Lang.t(p, "quest." + def.id(), def.target()));
        menu(p);
    }
}
