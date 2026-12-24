package eu.theredline.core;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;

import java.io.File;
import java.io.IOException;
import java.time.LocalDate;
import java.time.temporal.IsoFields;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * What Roguelike Tower remembers (plugins/RedlineCore/tower.yml): every player's statistics, run history and bought
 * tower upgrades, and the daily and weekly boards of the Daily Challenge. When a day or a week ends, its best three
 * get coins - also when they are offline - and the hub hears who won.
 */
final class TowerData {

    /** Permanent upgrades bought with coins at the spawn. */
    enum Perk {
        VITALITY(Material.GOLDEN_APPLE, "Vitalita", "Vitality", "+1 srdce na startu runu.", "+1 heart at the start of a run.", false,
                new long[]{30, 70, 130, 220, 350}, new int[]{0, 5, 10, 15, 20}),
        SMITH(Material.ANVIL, "Kovářství", "Smithing", "+4 % poškození.", "+4% damage.", false,
                new long[]{40, 90, 160, 260, 400}, new int[]{0, 5, 10, 15, 22}),
        FORTUNE(Material.RABBIT_FOOT, "Štěstěna", "Fortune", "Lepší šance na vzácná vylepšení.", "Better odds of rare upgrades.", false,
                new long[]{30, 70, 140, 250}, new int[]{0, 5, 10, 15}),
        ARSENAL(Material.DIAMOND_SWORD, "Arzenál", "Arsenal", "Úr. 1: Ostrost I a Síla I. Úr. 2: Ochrana I. Úr. 3: Ostrost II a Síla II.", "Lv 1: Sharpness I and Power I. Lv 2: Protection I. Lv 3: Sharpness II and Power II.", false,
                new long[]{80, 180, 320}, new int[]{5, 12, 20}),
        REROLL(Material.ENDER_EYE, "Přehození", "Reroll", "+1 přehození nabídky vylepšení za run.", "+1 reroll of the upgrade offer per run.", false,
                new long[]{60, 140, 260}, new int[]{5, 12, 20}),
        PLUNDER(Material.GOLD_INGOT, "Kořist", "Plunder", "+5 % coinů z věže (platí i v Denní výzvě).", "+5% coins from the tower (also in the Daily Challenge).", true,
                new long[]{35, 80, 150, 250, 380}, new int[]{0, 5, 10, 15, 20}),
        LIFT(Material.LADDER, "Výtah", "Lift", "Volný výstup můžeš začít od 2., 3. nebo 4. fáze (za každou přeskočenou 3 vylepšení).", "Start a Free Climb at phase 2, 3 or 4 (3 upgrades for every phase skipped).", false,
                new long[]{50, 130, 260}, new int[]{5, 10, 15}),
        BARTER(Material.EMERALD, "Smlouvání", "Haggling", "Kupec věže je o 6 % levnější.", "The tower trader is 6% cheaper.", false,
                new long[]{60, 140, 260}, new int[]{8, 14, 20}),
        SUPPLY(Material.POTION, "Zásoby", "Supplies", "+1 lektvar léčení na začátku každé fáze.", "+1 healing potion at the start of every phase.", false,
                new long[]{50, 120}, new int[]{6, 14}),
        TREASURE(Material.CHEST, "Hledač pokladů", "Treasure hunter", "+25 % coinů a střepů ze skrytých truhel.", "+25% coins and shards from hidden chests.", true,
                new long[]{40, 100, 180}, new int[]{3, 10, 16}),
        HUNTER(Material.WITHER_SKELETON_SKULL, "Lovec elit", "Elite hunter", "+10 % poškození elitám a bossům.", "+10% damage to elites and bosses.", false,
                new long[]{60, 140, 260}, new int[]{8, 15, 22}),
        TEMPER(Material.IRON_CHESTPLATE, "Zocelení", "Tempering", "-3 % přijatého poškození.", "-3% damage taken.", false,
                new long[]{50, 110, 200, 320}, new int[]{5, 10, 15, 20});

        final Material icon;
        final String cs, en, dcs, den;
        /** Also in the Daily Challenge (only what doesn't make you stronger). */
        final boolean daily;
        /** In tower shards. */
        final long[] cost;
        /** Best Free Climb floor needed for each level. */
        final int[] req;

        Perk(Material icon, String cs, String en, String dcs, String den, boolean daily, long[] cost, int[] req) {
            this.icon = icon;
            this.cs = cs;
            this.en = en;
            this.dcs = dcs;
            this.den = den;
            this.daily = daily;
            this.cost = cost;
            this.req = req;
        }

        int max() {
            return cost.length;
        }
    }

    /** The class a climber starts with: each its own strength and weakness, bought once with shards. */
    enum Klass {
        KNIGHT(Material.IRON_CHESTPLATE, "Rytíř", "Knight", "+2 srdce a o 8 % méně přijatého poškození.", "+2 hearts and 8% less damage taken.", 0),
        ARCHER(Material.BOW, "Lučištník", "Archer", "Luk se Silou I, +16 šípů a +20 % poškození lukem, ale -1 srdce.", "A Power I bow, +16 arrows and +20% bow damage, but -1 heart.", 20),
        ALCHEMIST(Material.BREWING_STAND, "Alchymista", "Alchemist", "Na začátku každé fáze 2 lektvary léčení a pomalá regenerace.", "2 healing potions at the start of every phase and a slow regeneration.", 30),
        BERSERKER(Material.NETHERITE_AXE, "Berserker", "Berserker", "+20 % poškození na blízko, +8 % rychlosti a 5 % vampirismu, ale -2 srdce.", "+20% melee damage, +8% speed and 5% vampirism, but -2 hearts.", 40);

        final Material icon;
        final String cs, en, dcs, den;
        /** In tower shards. */
        final long cost;

        Klass(Material icon, String cs, String en, String dcs, String den, long cost) {
            this.icon = icon;
            this.cs = cs;
            this.en = en;
            this.dcs = dcs;
            this.den = den;
            this.cost = cost;
        }
    }

    static final class Stats {
        String klass = "KNIGHT";
        final java.util.Set<String> classes = new java.util.LinkedHashSet<>(java.util.List.of("KNIGHT"));
        /** The highest Ascension unlocked (floor 25 of a Free Climb at one opens the next), and the one picked. */
        int ascMax, ascSel;

        Klass klass() {
            try {
                return Klass.valueOf(klass);
            } catch (IllegalArgumentException e) {
                return Klass.KNIGHT;
            }
        }

        int runs, deaths, kills, bosses, floors, bestFree, bestDaily, puzzles;
        long timeMs, coins, bestFreeMs, shards, shardsEarned;
        boolean tutorial;
        final Map<Perk, Integer> perks = new HashMap<>();
        /** Newest first: "date|mode|floor|seconds|coins|end". */
        final List<String> history = new ArrayList<>();

        int perk(Perk p) {
            return perks.getOrDefault(p, 0);
        }
    }

    static final long[] DAILY_PRIZE = {300, 150, 75}, WEEKLY_PRIZE = {1500, 800, 400};
    /** Tower shards on top of the coins. */
    static final long[] DAILY_SHARDS = {25, 15, 8}, WEEKLY_SHARDS = {100, 60, 30};

    private final RedlineCore plugin;
    private final File file;
    private final Map<UUID, Stats> stats = new HashMap<>();
    private final Map<UUID, String> names = new HashMap<>();
    private String day, week;
    private final Map<UUID, Long> daily = new HashMap<>(), weekly = new HashMap<>();
    private boolean dirty;

    TowerData(RedlineCore plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "tower.yml");
    }

    static String today() {
        return LocalDate.now().toString();
    }

    static String thisWeek() {
        LocalDate d = LocalDate.now();
        return d.get(IsoFields.WEEK_BASED_YEAR) + "-W" + d.get(IsoFields.WEEK_OF_WEEK_BASED_YEAR);
    }

    /** The score on the boards: higher floor first, then the faster run. */
    static long score(int floor, long ms) {
        return floor * 100_000L + (99_999 - Math.min(99_999, ms / 1000));
    }

    static int floorOf(long score) {
        return (int) (score / 100_000);
    }

    static long secondsOf(long score) {
        return 99_999 - score % 100_000;
    }

    /** Raise to wipe every player's tower progress, stats and the boards once (the old file is kept as a backup). */
    private static final int RESET = 1;

    void load() {
        YamlConfiguration y = YamlConfiguration.loadConfiguration(file);
        if (y.getInt("reset", 0) < RESET) {
            if (file.exists()) {
                File old = new File(plugin.getDataFolder(), "tower-before-reset-" + RESET + ".yml");
                if (!old.exists() && !file.renameTo(old)) plugin.getLogger().warning("Roguelike Tower: could not back up tower.yml before the reset");
                plugin.getLogger().info("Roguelike Tower: all progress and stats were reset (backup: " + old.getName() + ")");
            }
            y = new YamlConfiguration();
            dirty = true;
        }
        day = y.getString("day", today());
        week = y.getString("week", thisWeek());
        readBoard(y.getConfigurationSection("daily"), daily);
        readBoard(y.getConfigurationSection("weekly"), weekly);
        ConfigurationSection ps = y.getConfigurationSection("players");
        if (ps != null) for (String k : ps.getKeys(false)) {
            try {
                UUID u = UUID.fromString(k);
                ConfigurationSection s = ps.getConfigurationSection(k);
                Stats st = new Stats();
                st.runs = s.getInt("runs");
                st.deaths = s.getInt("deaths");
                st.kills = s.getInt("kills");
                st.bosses = s.getInt("bosses");
                st.floors = s.getInt("floors");
                st.bestFree = s.getInt("best-free");
                st.bestFreeMs = s.getLong("best-free-ms");
                st.bestDaily = s.getInt("best-daily");
                st.puzzles = s.getInt("puzzles");
                st.timeMs = s.getLong("time");
                st.coins = s.getLong("coins");
                st.shards = s.getLong("shards");
                st.shardsEarned = s.getLong("shards-earned");
                st.tutorial = s.getBoolean("tutorial");
                st.klass = s.getString("class", "KNIGHT");
                st.classes.addAll(s.getStringList("classes"));
                st.ascMax = s.getInt("asc-max");
                st.ascSel = s.getInt("asc-sel");
                ConfigurationSection pk = s.getConfigurationSection("perks");
                if (pk != null) for (String n : pk.getKeys(false)) {
                    try {
                        st.perks.put(Perk.valueOf(n), pk.getInt(n));
                    } catch (IllegalArgumentException ignored) {
                    }
                }
                st.history.addAll(s.getStringList("history"));
                stats.put(u, st);
                String name = s.getString("name");
                if (name != null) names.put(u, name);
            } catch (IllegalArgumentException ignored) {
            }
        }
        Bukkit.getScheduler().runTaskTimer(plugin, this::checkDates, 20L * 40, 20L * 60);
        Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            if (dirty) save();
        }, 20L * 30, 20L * 30);
    }

    private static void readBoard(ConfigurationSection s, Map<UUID, Long> into) {
        if (s == null) return;
        for (String k : s.getKeys(false)) {
            try {
                into.put(UUID.fromString(k), s.getLong(k));
            } catch (IllegalArgumentException ignored) {
            }
        }
    }

    void save() {
        dirty = false;
        YamlConfiguration y = new YamlConfiguration();
        y.set("reset", RESET);
        y.set("day", day);
        y.set("week", week);
        daily.forEach((u, v) -> y.set("daily." + u, v));
        weekly.forEach((u, v) -> y.set("weekly." + u, v));
        stats.forEach((u, st) -> {
            String b = "players." + u + ".";
            y.set(b + "name", names.get(u));
            y.set(b + "runs", st.runs);
            y.set(b + "deaths", st.deaths);
            y.set(b + "kills", st.kills);
            y.set(b + "bosses", st.bosses);
            y.set(b + "floors", st.floors);
            y.set(b + "best-free", st.bestFree);
            y.set(b + "best-free-ms", st.bestFreeMs);
            y.set(b + "best-daily", st.bestDaily);
            y.set(b + "puzzles", st.puzzles);
            y.set(b + "time", st.timeMs);
            y.set(b + "coins", st.coins);
            y.set(b + "shards", st.shards);
            y.set(b + "shards-earned", st.shardsEarned);
            y.set(b + "tutorial", st.tutorial);
            y.set(b + "class", st.klass);
            y.set(b + "classes", new java.util.ArrayList<>(st.classes));
            y.set(b + "asc-max", st.ascMax);
            y.set(b + "asc-sel", st.ascSel);
            st.perks.forEach((k, v) -> y.set(b + "perks." + k.name(), v));
            y.set(b + "history", st.history);
        });
        try {
            y.save(file);
        } catch (IOException ex) {
            plugin.getLogger().warning("Could not save tower.yml: " + ex.getMessage());
        }
    }

    void markDirty() {
        dirty = true;
    }

    Stats of(UUID u) {
        return stats.computeIfAbsent(u, k -> new Stats());
    }

    Stats of(Player p) {
        names.put(p.getUniqueId(), p.getName());
        return of(p.getUniqueId());
    }

    String name(UUID u) {
        String n = names.get(u);
        if (n != null) return n;
        PlayerData d = plugin.dataStore().get(u);
        return d == null || d.name == null || d.name.isEmpty() ? "?" : d.name;
    }

    /** A finished Daily Challenge run (solo, valid): onto today's and this week's boards. Returns today's place. */
    int recordDaily(Player p, int floor, long ms) {
        checkDates();
        long s = score(floor, ms);
        UUID u = p.getUniqueId();
        if (s > daily.getOrDefault(u, -1L)) daily.put(u, s);
        if (s > weekly.getOrDefault(u, -1L)) weekly.put(u, s);
        markDirty();
        return place(daily, u);
    }

    private static int place(Map<UUID, Long> board, UUID u) {
        Long mine = board.get(u);
        if (mine == null) return 0;
        int place = 1;
        for (long v : board.values()) if (v > mine) place++;
        return place;
    }

    int dailyPlace(UUID u) {
        return place(daily, u);
    }

    int weeklyPlace(UUID u) {
        return place(weekly, u);
    }

    Long dailyScore(UUID u) {
        return daily.get(u);
    }

    Long weeklyScore(UUID u) {
        return weekly.get(u);
    }

    List<Map.Entry<UUID, Long>> top(boolean weeklyBoard, int n) {
        List<Map.Entry<UUID, Long>> l = new ArrayList<>((weeklyBoard ? weekly : daily).entrySet());
        l.sort((a, b) -> Long.compare(b.getValue(), a.getValue()));
        return l.subList(0, Math.min(n, l.size()));
    }

    /** All time: the highest Free Climb floors (faster first). */
    List<Map.Entry<UUID, Long>> topFree(int n) {
        Map<UUID, Long> m = new LinkedHashMap<>();
        stats.forEach((u, st) -> {
            if (st.bestFree > 0) m.put(u, score(st.bestFree, st.bestFreeMs));
        });
        List<Map.Entry<UUID, Long>> l = new ArrayList<>(m.entrySet());
        l.sort((a, b) -> Long.compare(b.getValue(), a.getValue()));
        return l.subList(0, Math.min(n, l.size()));
    }

    /** A new day or week: the best three of the one that ended get their coins, and the boards start again. */
    void checkDates() {
        String d = today(), w = thisWeek();
        if (!d.equals(day)) {
            payout(daily, DAILY_PRIZE, false);
            daily.clear();
            day = d;
            markDirty();
        }
        if (!w.equals(week)) {
            payout(weekly, WEEKLY_PRIZE, true);
            weekly.clear();
            week = w;
            markDirty();
        }
    }

    private void payout(Map<UUID, Long> board, long[] prize, boolean weeklyBoard) {
        List<Map.Entry<UUID, Long>> l = new ArrayList<>(board.entrySet());
        l.sort((a, b) -> Long.compare(b.getValue(), a.getValue()));
        for (int i = 0; i < Math.min(3, l.size()); i++) {
            UUID u = l.get(i).getKey();
            PlayerData pd = plugin.dataStore().get(u);
            if (pd == null) continue;
            pd.coins += prize[i];
            long sh = (weeklyBoard ? WEEKLY_SHARDS : DAILY_SHARDS)[i];
            of(u).shards += sh;
            int floor = floorOf(l.get(i).getValue()), place = i + 1;
            String who = name(u);
            for (Player o : Bukkit.getOnlinePlayers())
                Text.msg(o, TowerGame.PREFIX + (TowerGame.cs(o)
                        ? (weeklyBoard ? "Týdenní" : "Denní") + " žebříček skončil: <gold>#" + place + " <white>" + who + " <gray>(patro " + floor + ") získává <gold>" + Text.fmt(prize[i]) + " coinů<gray> a <aqua>" + sh + " ⬢ střepů<gray>!"
                        : (weeklyBoard ? "The weekly" : "The daily") + " board is over: <gold>#" + place + " <white>" + who + " <gray>(floor " + floor + ") wins <gold>" + Text.fmt(prize[i]) + " coins<gray> and <aqua>" + sh + " ⬢ shards<gray>!"));
            Player on = Bukkit.getPlayer(u);
            if (on != null) plugin.lobby().refreshSidebar(on);
            if (plugin.discord() != null) plugin.discord().gameLog("🗼 `[Roguelike Tower]` " + (weeklyBoard ? "týden" : "den") + " #" + place + " **" + who + "** (patro " + floor + ") +" + prize[i] + " coinů");
        }
        plugin.dataStore().markDirty();
    }

    /** Adds a run to the history (newest first, the last 15 kept). */
    void history(Stats st, String line) {
        st.history.add(0, line);
        while (st.history.size() > 15) st.history.remove(st.history.size() - 1);
        markDirty();
    }
}
