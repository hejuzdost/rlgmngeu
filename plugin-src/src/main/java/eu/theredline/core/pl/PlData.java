package eu.theredline.core.pl;

import eu.theredline.core.RedlineCore;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.io.File;
import java.io.IOException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;

/**
 * What Pillars remembers about its players (plugins/RedlineCore/pillars.yml): experience and level, the chosen starting
 * kit and look of the heart, mastery of every weapon and the three missions of the day. One for all Pillars servers.
 */
final class PlData {
    static final int MAX_LEVEL = 40;

    /** What a player starts a round with; every kit is a different way to play, not a stronger one. */
    enum Kit {
        BUILDER(1, "pl_bridge", "Stavitel", "Builder", "28 bloků navíc a Mostomet.", "28 more blocks and a Bridge Launcher."),
        JUMPER(3, "pl_platform", "Skokan", "Jumper", "2 Záchranné plošiny a Pírko.", "2 Rescue Platforms and a Feather."),
        SLUGGER(6, "pl_bat", "Pálkař", "Slugger", "Pálka hned od začátku.", "A Bat from the start."),
        TINKER(10, "pl_turret", "Technik", "Tinker", "Věžička a 2 Odpalovací miny.", "A Turret and 2 Launch Mines."),
        GAMBLER(14, "pl_lucky_cursed", "Hazardér", "Gambler", "Lucky Block a Prokletý Lucky Block.", "A Lucky Block and a Cursed Lucky Block."),
        MEDIC(18, "pl_heal", "Léčitel", "Medic", "2 Srdcové elixíry a zlaté jablko.", "2 Heart Elixirs and a golden apple."),
        SPARKY(23, "pl_spark", "Jiskrař", "Sparky", "5 jisker na rychlé vylepšení srdce.", "5 sparks for a quick heart upgrade."),
        GUNNER(28, "pl_sling", "Střelec", "Gunner", "Prak a 2 Lepkavé bomby.", "A Slingshot and 2 Sticky Bombs."),
        PHANTOM(34, "pl_cloak", "Přízrak", "Phantom", "2 Dýmky a ender perla.", "2 Smoke Bombs and an ender pearl.");

        final int level;
        final String model, cs, en, dcs, den;

        Kit(int level, String model, String cs, String en, String dcs, String den) {
            this.level = level;
            this.model = model;
            this.cs = cs;
            this.en = en;
            this.dcs = dcs;
            this.den = den;
        }

        List<ItemStack> items(PlLoot.For f) {
            Player p = f.p();
            List<ItemStack> l = new ArrayList<>();
            switch (this) {
                case BUILDER -> { l.add(f.wool(28)); l.add(one(PlGear.BRIDGE, p, 1)); }
                case JUMPER -> { l.add(one(PlGear.PLATFORM, p, 2)); l.add(one(PlGear.FEATHER, p, 1)); }
                case SLUGGER -> l.add(PlGear.BAT.item(p, f.stars().applyAsInt(PlGear.BAT)));
                case TINKER -> { l.add(one(PlGear.TURRET, p, 1)); l.add(one(PlGear.MINE, p, 2)); }
                case GAMBLER -> { l.add(PlLoot.Lucky.COMMON.item(p)); l.add(PlLoot.Lucky.CURSED.item(p)); }
                case MEDIC -> { l.add(one(PlGear.HEAL, p, 2)); l.add(new ItemStack(Material.GOLDEN_APPLE)); }
                case SPARKY -> {}
                case GUNNER -> { l.add(PlGear.SLING.item(p, f.stars().applyAsInt(PlGear.SLING))); l.add(one(PlGear.STICKY, p, 2)); }
                case PHANTOM -> { l.add(one(PlGear.CLOAK, p, 2)); l.add(new ItemStack(Material.ENDER_PEARL)); }
            }
            return l;
        }

        private static ItemStack one(PlGear g, Player p, int n) {
            ItemStack it = g.item(p, 0);
            it.setAmount(n);
            return it;
        }
    }

    /** How the heart on the player's island looks (everyone sees it). */
    enum Heart {
        RUBY(1, "Rubínové", "Ruby"), EMERALD(4, "Smaragdové", "Emerald"), FROST(8, "Mrazivé", "Frost"), SUN(12, "Sluneční", "Sun"), VOID(20, "Prázdnota", "Void"),
        SKULL(26, "Lebka", "Skull"), REDLINE(32, "Redline", "Redline"), RAINBOW(40, "Duhové", "Rainbow");

        final int level;
        final String cs, en;

        Heart(int level, String cs, String en) {
            this.level = level;
            this.cs = cs;
            this.en = en;
        }
    }

    /** Three of these a day, the same for everyone. */
    enum Mission {
        KILLS(3, "Shoď {0} hráče", "Knock off {0} players"), HEARTS(2, "Rozbij {0} cizí srdce", "Break {0} rival hearts"), LUCKY(5, "Otevři {0} lucky bloků", "Open {0} lucky blocks"),
        WIN(1, "Vyhraj {0} kolo", "Win {0} round"), UPGRADES(5, "Vylepši své srdce {0}×", "Upgrade your heart {0} times"), SPARKS(40, "Nasbírej {0} jisker", "Collect {0} sparks"),
        ROUNDS(3, "Dohraj {0} kola", "Finish {0} rounds"), GADGETS(8, "Použij {0} vychytávek", "Use {0} gadgets"), EPICS(3, "Získej {0} epické nebo legendární věci", "Get {0} epic or legendary things"),
        ABILITIES(12, "Použij {0}× schopnost zbraně", "Use a weapon ability {0} times");

        final int goal;
        final String cs, en;

        Mission(int goal, String cs, String en) {
            this.goal = goal;
            this.cs = cs;
            this.en = en;
        }

        String text(Player p) {
            return PlGear.t(p, cs, en).replace("{0}", String.valueOf(goal));
        }
    }

    static final int MISSION_XP = 80, MISSION_COINS = 60, ALL_COINS = 120;
    /** Kills with a weapon for each star. */
    static final int[] STARS = {5, 25, 75};

    static final class Stats {
        long xp;
        Kit kit = Kit.BUILDER;
        Heart heart = Heart.RUBY;
        int rounds, wins, kills, hearts, lucky, streak, best;
        final Map<PlGear, Integer> mastery = new EnumMap<>(PlGear.class);
        String day = "";
        final Map<Mission, Integer> missions = new EnumMap<>(Mission.class);

        int level() {
            return PlData.level(xp);
        }

        int stars(PlGear g) {
            int n = mastery.getOrDefault(g, 0), s = 0;
            for (int need : STARS) if (n >= need) s++;
            return s;
        }
    }

    private static PlData instance;

    static synchronized PlData get(RedlineCore plugin) {
        if (instance == null || instance.plugin != plugin) {
            instance = new PlData(plugin);
            instance.load();
        }
        return instance;
    }

    private final RedlineCore plugin;
    private final File file;
    private final Map<UUID, Stats> all = new HashMap<>();
    private boolean dirty;

    private PlData(RedlineCore plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "pillars.yml");
    }

    // ---------------------------------------------------------------- levels

    /** Experience from this level to the next. */
    static long need(int level) {
        return 80 + 35L * (level - 1);
    }

    /** Everything needed to reach a level. */
    static long total(int level) {
        long n = level - 1;
        return 80 * n + 35 * n * (n - 1) / 2;
    }

    static int level(long xp) {
        int l = 1;
        while (l < MAX_LEVEL && xp >= total(l + 1)) l++;
        return l;
    }

    static long coins(int level) {
        return 40 + 4L * level;
    }

    // ---------------------------------------------------------------- missions

    static List<Mission> today() {
        List<Mission> l = new ArrayList<>(List.of(Mission.values()));
        Collections.shuffle(l, new Random(LocalDate.now().toEpochDay() * 7919L + 13));
        return l.subList(0, 3);
    }

    Stats of(Player p) {
        Stats s = all.computeIfAbsent(p.getUniqueId(), k -> new Stats());
        String d = LocalDate.now().toString();
        if (!d.equals(s.day)) {
            s.day = d;
            s.missions.clear();
        }
        return s;
    }

    void changed() {
        dirty = true;
    }

    /** Counts towards a mission of the day; finishing one pays at once. */
    void count(Player p, Mission m, int n) {
        Stats s = of(p);
        List<Mission> day = today();
        if (!day.contains(m) || n <= 0) return;
        int before = s.missions.getOrDefault(m, 0);
        if (before >= m.goal) return;
        s.missions.put(m, Math.min(m.goal, before + n));
        dirty = true;
        if (before + n < m.goal) return;
        eu.theredline.core.Text.msg(p, "<gold><bold>" + PlGear.t(p, "Úkol splněn!", "Mission complete!") + "</bold> <white>" + m.text(p) + " <gray>(+" + MISSION_XP + " XP)");
        eu.theredline.core.Sfx.play(p, eu.theredline.core.Sfx.ACHIEVEMENT);
        plugin.gameCoins(p, MISSION_COINS, PlGear.t(p, "úkol Pillars", "Pillars mission"));
        addXp(p, MISSION_XP);
        for (Mission o : day) if (s.missions.getOrDefault(o, 0) < o.goal) return;
        plugin.gameCoins(p, ALL_COINS, PlGear.t(p, "všechny úkoly Pillars", "all Pillars missions"));
    }

    /** Adds experience; every new level pays coins and says what it opened. */
    void addXp(Player p, long xp) {
        Stats s = of(p);
        int before = s.level();
        s.xp += xp;
        dirty = true;
        int now = s.level();
        for (int l = before + 1; l <= now; l++) {
            eu.theredline.core.Text.msg(p, "<light_purple><bold>" + PlGear.t(p, "Pillars úroveň ", "Pillars level ") + l + "!</bold>" + opened(p, l));
            plugin.gameCoins(p, coins(l), PlGear.t(p, "úroveň v Pillars", "Pillars level"));
        }
        if (now > before) eu.theredline.core.Sfx.play(p, eu.theredline.core.Sfx.LEVELUP);
    }

    private static String opened(Player p, int level) {
        StringBuilder sb = new StringBuilder();
        for (Kit k : Kit.values()) if (k.level == level) sb.append(" <gray>").append(PlGear.t(p, "Nová výbava: ", "New kit: ")).append("<white>").append(PlGear.t(p, k.cs, k.en));
        for (Heart h : Heart.values()) if (h.level == level) sb.append(" <gray>").append(PlGear.t(p, "Nové srdce: ", "New heart: ")).append("<white>").append(PlGear.t(p, h.cs, h.en));
        return sb.toString();
    }

    /** A kill with this weapon; says so when it brings a star. */
    void mastered(Player p, PlGear g) {
        if (g == null || !g.weapon) return;
        Stats s = of(p);
        int before = s.stars(g);
        s.mastery.merge(g, 1, Integer::sum);
        dirty = true;
        int now = s.stars(g);
        if (now <= before) return;
        eu.theredline.core.Text.msg(p, "<yellow><bold>" + "★".repeat(now) + "</bold> <gray>" + PlGear.t(p, "Mistrovství zbraně ", "Weapon mastery ") + g.name(p) + "<gray>!");
        plugin.gameCoins(p, 50L * now, PlGear.t(p, "mistrovství zbraně", "weapon mastery"));
        eu.theredline.core.Sfx.play(p, eu.theredline.core.Sfx.ACHIEVEMENT);
    }

    // ---------------------------------------------------------------- the file

    private static <E extends Enum<E>> E read(Class<E> type, String name, E otherwise) {
        try {
            return name == null ? otherwise : Enum.valueOf(type, name);
        } catch (IllegalArgumentException e) {
            return otherwise;
        }
    }

    private void load() {
        YamlConfiguration y = YamlConfiguration.loadConfiguration(file);
        ConfigurationSection ps = y.getConfigurationSection("players");
        if (ps != null) for (String k : ps.getKeys(false)) {
            ConfigurationSection c = ps.getConfigurationSection(k);
            UUID u;
            try {
                u = UUID.fromString(k);
            } catch (IllegalArgumentException e) {
                continue;
            }
            if (c == null) continue;
            Stats s = new Stats();
            s.xp = c.getLong("xp");
            s.kit = read(Kit.class, c.getString("kit"), Kit.BUILDER);
            s.heart = read(Heart.class, c.getString("heart"), Heart.RUBY);
            s.rounds = c.getInt("rounds");
            s.wins = c.getInt("wins");
            s.kills = c.getInt("kills");
            s.hearts = c.getInt("hearts");
            s.lucky = c.getInt("lucky");
            s.streak = c.getInt("streak");
            s.best = c.getInt("best");
            s.day = c.getString("day", "");
            ConfigurationSection m = c.getConfigurationSection("mastery"), d = c.getConfigurationSection("missions");
            if (m != null) for (String n : m.getKeys(false)) {
                PlGear g = read(PlGear.class, n, null);
                if (g != null) s.mastery.put(g, m.getInt(n));
            }
            if (d != null) for (String n : d.getKeys(false)) {
                Mission q = read(Mission.class, n, null);
                if (q != null) s.missions.put(q, d.getInt(n));
            }
            all.put(u, s);
        }
        Bukkit.getScheduler().runTaskTimer(plugin, this::save, 20L * 35, 20L * 30);
    }

    void save() {
        if (!dirty) return;
        YamlConfiguration y = new YamlConfiguration();
        all.forEach((u, s) -> {
            String k = "players." + u + ".";
            if (s.xp == 0 && s.rounds == 0 && s.missions.isEmpty() && s.kit == Kit.BUILDER) return;
            y.set(k + "xp", s.xp);
            y.set(k + "kit", s.kit.name());
            y.set(k + "heart", s.heart.name());
            y.set(k + "rounds", s.rounds);
            y.set(k + "wins", s.wins);
            y.set(k + "kills", s.kills);
            y.set(k + "hearts", s.hearts);
            y.set(k + "lucky", s.lucky);
            y.set(k + "streak", s.streak);
            y.set(k + "best", s.best);
            y.set(k + "day", s.day);
            s.mastery.forEach((g, n) -> y.set(k + "mastery." + g.name(), n));
            s.missions.forEach((m, n) -> y.set(k + "missions." + m.name(), n));
        });
        try {
            // written beside it first: a crash in the middle can't leave half a file
            File tmp = new File(file.getParentFile(), "pillars.yml.tmp");
            y.save(tmp);
            java.nio.file.Files.move(tmp.toPath(), file.toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            dirty = false;
        } catch (IOException e) {
            plugin.getLogger().warning("Could not save pillars.yml: " + e.getMessage());
        }
    }
}
