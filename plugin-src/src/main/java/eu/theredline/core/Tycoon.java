package eu.theredline.core;

import io.papermc.paper.event.player.PrePlayerAttackEntityEvent;
import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.block.data.BlockData;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Interaction;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.FoodLevelChangeEvent;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.util.Transformation;
import org.joml.AxisAngle4f;
import org.joml.Vector3f;

import java.io.File;
import java.io.IOException;
import java.time.Duration;
import java.time.LocalDate;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Redline Factory: the server's own tycoon, in the style of the Roblox tycoons. A city district (world
 * "redline_factory") with a plaza and eight factory plots along two streets; joining gives you a free plot
 * (everyone sees everyone, you can visit, like and even rob each other's vault). Walking onto a green pad buys
 * what is written above it: droppers make products (scrap metal ... AI cores) that ride the conveyor through
 * upgraders (x1.25 ... x2) into the collector; the money piles up in the vault and is taken by stepping on the
 * gold pad (or by the truck). The hall, the office (research), the warehouse, the power plant, the robot dock,
 * robots that walk round, the garden, solar panels, the billboard and the helipad are built in front of you,
 * each one with its bonus. Random events (golden rush, meteors on the plaza, power cuts, jammed belts, rush
 * orders), daily quests, achievements and rebirths with permanent perks keep it from getting repetitive.
 * Everything has its own texture (FactoryArt / FactoryBlocks). Progress is saved per player, not per plot.
 */
public final class Tycoon implements Listener {
    public static final String WORLD = "rl_factory";
    static final int Y = 64, PLOT = 96, DISTRICT = 520, AFK_MS = 5 * 60_000, PER_DISTRICT = 8, MAP_VERSION = 6;
    static final int[] PX = {-210, -102, 6, 114}, PZ = {-96, -204};
    static final String TAG = "rl_factory";
    static final int TIERS = 10;
    /** Value of one product per tier (x 2.8 a tier). */
    static final double[] VALUE = new double[TIERS];
    static final double[] UPG = {1.25, 1.5, 1.75, 2.0};
    /** Price growth per stage and the first price. */
    static final double GROWTH = 5.5, BASE = 50;
    /** Plot-local geometry: the belt along x at z 24, droppers and upgraders over it, the collector at its end. */
    static final int BELT_Z = 39, BELT_X0 = 12, BELT_X1 = 80, COLLECT_X = 81, GATE_X = 48;
    /** The pads that are not for sale: the vault's gold pad, research (in the office), rebirth (corner, plot-local). */
    static final int[] COLLECT_PAD = {84, 53}, RESEARCH_PAD = {18, 80}, REBIRTH_PAD = {86, 64};
    /** The cash machine's pad inside the gate: the backpack's money goes to the bank from here too, for a fee. */
    static final int[] ATM_PAD = {41, 88};
    static final String[] PRODUCTS = {"scrap", "bolt", "gear", "coil", "circuit", "battery", "engine", "arm", "drone", "core"};

    static {
        for (int i = 0; i < TIERS; i++) VALUE[i] = Math.round(Math.pow(2.8, i));
    }

    static int dropperX(int t) { return 15 + 5 * t; }
    static int upgraderX(int k) { return 66 + 4 * k; }

    /** A price at a stage of the run: 50, 275, 1.5K ... (two significant digits). */
    static long price(double stage) {
        if (stage <= 0) return 0;
        return nice(BASE * Math.pow(GROWTH, stage - 1));
    }

    static long nice(double v) {
        if (v < 100) return Math.round(v);
        double mag = Math.pow(10, Math.floor(Math.log10(v)) - 1);
        return (long) (Math.round(v / mag) * mag);
    }

    /** $1.25M style. */
    static String money(double v) {
        String[] units = {"", "K", "M", "B", "T", "Qa", "Qi"};
        int u = 0;
        double x = Math.abs(v);
        while (x >= 1000 && u < units.length - 1) {
            x /= 1000;
            u++;
        }
        String s = u == 0 ? String.valueOf((long) Math.floor(x)) : x >= 100 ? String.format(java.util.Locale.ROOT, "%.0f", x)
                : x >= 10 ? String.format(java.util.Locale.ROOT, "%.1f", x) : String.format(java.util.Locale.ROOT, "%.2f", x);
        return (v < 0 ? "-$" : "$") + s + units[u];
    }

    // ---------------------------------------------------------------- what can be bought

    enum Kind { DROPPER, UPGRADER, BELT, BUILD, ROBOT, TRUCK, SECURITY, DEFENSE }

    /** One purchase: its price stage, what it needs, its pad (2 x 2, plot-local corner), its pad icon model and what it builds. */
    record Item(String id, double stage, String[] needs, Kind kind, int arg, int px, int pz, String icon, int rebirths) {
        long price() { return Tycoon.price(stage); }
    }

    final Map<String, Item> items = new LinkedHashMap<>();

    private void add(String id, double stage, String needs, Kind kind, int arg, int px, int pz, String icon) {
        add(id, stage, needs, kind, arg, px, pz, icon, 0);
    }

    private void add(String id, double stage, String needs, Kind kind, int arg, int px, int pz, String icon, int rebirths) {
        items.put(id, new Item(id, stage, needs.isEmpty() ? new String[0] : needs.split(","), kind, arg, px, pz, icon, rebirths));
    }

    private void defineItems() {
        for (int t = 0; t < TIERS; t++) {
            String need = t == 0 ? "" : "d" + (t - 1) + (t == 4 ? ",power1" : t == 7 ? ",power2" : t == 9 ? ",power3" : "");
            add("d" + t, t, need, Kind.DROPPER, t, dropperX(t) - 1, BELT_Z + 4, "rf_dropper_" + t);
        }
        double[] us = {2.6, 4.6, 6.6, 8.6};
        String[] un = {"d2", "d4", "d6", "d8"};
        for (int k = 0; k < 4; k++) add("u" + k, us[k], un[k], Kind.UPGRADER, k, upgraderX(k) - 1, BELT_Z + 4, "rf_upg_" + k);
        // inside the hall, north of the belt: everything for the machines, so nobody has to walk round the building
        add("belt2", 2.3, "d2", Kind.BELT, 2, 9, 31, "rf_ic_power");
        add("belt3", 5.4, "d5,belt2", Kind.BELT, 3, 13, 31, "rf_ic_power");
        add("belt4", 8.4, "d8,belt3", Kind.BELT, 4, 17, 31, "rf_ic_power");
        add("power1", 3.6, "d3", Kind.BUILD, 1, 23, 31, "rf_turbine");
        add("power2", 6.5, "d6,power1", Kind.BUILD, 2, 27, 31, "rf_turbine");
        add("power3", 8.5, "d8,power2", Kind.BUILD, 3, 31, 31, "rf_turbine");
        add("robot_dock", 4.2, "d4", Kind.BUILD, 0, 37, 31, "rf_ic_build");
        add("robot1", 4.5, "robot_dock", Kind.ROBOT, 1, 41, 31, "rf_robot");
        add("robot2", 5.5, "robot1", Kind.ROBOT, 2, 45, 31, "rf_robot");
        add("robot3", 6.8, "robot2", Kind.ROBOT, 3, 49, 31, "rf_robot");
        add("robot4", 8.2, "robot3", Kind.ROBOT, 4, 53, 31, "rf_robot");
        add("water_tower", 5.6, "d5", Kind.BUILD, 0, 59, 31, "rf_ic_build");
        // in front of the hall
        add("hall_walls", 1.3, "d1", Kind.BUILD, 0, 56, 64, "rf_ic_build");
        add("hall_roof", 2.4, "hall_walls", Kind.BUILD, 0, 60, 64, "rf_ic_build");
        add("hall_lights", 3.4, "hall_roof", Kind.BUILD, 0, 64, 64, "rf_ic_build");
        add("billboard", 8.8, "hall_roof,d8", Kind.BUILD, 0, 68, 64, "rf_ic_build");
        add("solar", 7.4, "hall_roof,d7", Kind.BUILD, 0, 72, 64, "rf_ic_power");
        // by the office (left of the driveway)
        add("office", 3.2, "d3", Kind.BUILD, 0, 38, 74, "rf_ic_research");
        add("office2", 6.3, "office,d6", Kind.BUILD, 0, 38, 78, "rf_ic_build");
        add("helipad", 9.3, "office2,d9", Kind.BUILD, 0, 38, 82, "rf_heli");
        add("garden", 2.1, "d2", Kind.BUILD, 0, 38, 86, "rf_ic_build");
        add("parking", 4.3, "d4", Kind.BUILD, 0, 41, 66, "rf_car_red");
        // by the warehouse (right of the driveway)
        add("warehouse", 4.4, "d4", Kind.BUILD, 0, 55, 70, "rf_ic_build");
        add("truck", 4.8, "warehouse", Kind.TRUCK, 0, 55, 88, "rf_truck");
        // by the vault
        add("security", 5.2, "d5", Kind.SECURITY, 0, 87, 55, "rf_camera");
        // defences against raiders, in front of the hall
        add("wire", 3.0, "hall_walls", Kind.DEFENSE, 0, 76, 64, "rf_wire");
        add("edoor", 4.0, "hall_walls,power1", Kind.DEFENSE, 1, 80, 64, "rf_ic_power");
        add("traps", 5.0, "hall_walls", Kind.DEFENSE, 2, 83, 64, "rf_trap");
        // the vault's automatic defences (a third row in front of the hall)
        add("turret", 6.0, "security", Kind.DEFENSE, 3, 68, 67, "rf_turret");
        add("turret2", 7.4, "turret", Kind.DEFENSE, 4, 72, 67, "rf_turret");
        add("guards", 8.2, "turret,power2", Kind.DEFENSE, 5, 76, 67, "rf_guard_drone");
        // the truck's armour and escort, in the garage
        add("armor1", 5.8, "truck", Kind.TRUCK, 1, 54, 75, "rf_truck_armored");
        add("armor2", 7.7, "armor1", Kind.TRUCK, 2, 57, 75, "rf_truck_armored");
        add("escort", 6.9, "truck", Kind.TRUCK, 3, 57, 85, "rf_car_escort");
        // prestige buildings: only after enough rebirths (a second row in front of the hall)
        add("hq", 9.6, "office2,helipad", Kind.BUILD, 0, 56, 67, "rf_ic_build", 3);
        add("rocket", 9.8, "warehouse,d9", Kind.BUILD, 0, 60, 67, "rf_rocket", 5);
        add("ailab", 10.0, "solar,d9", Kind.BUILD, 0, 64, 67, "rf_prod_9", 10);
    }

    /** Each building / decoration: +5 % income. */
    static final double BUILD_BONUS = 0.05, ROBOT_SPEED = 0.08;

    // ---------------------------------------------------------------- saved progress (per player)

    static final class Profile {
        UUID id;
        String name = "?";
        double cash, vault, lifetime, run;
        int rebirths, tokens, likes;
        /** Saw the cinematic tutorial. */
        boolean tutorial;
        /** Money in the backpack (to be carried to the bank), seconds of newcomer protection left, the truck switched off. */
        double carried;
        int protect = FactoryLogistics.PROTECTION;
        boolean truckOff;
        /** The story's chapter (0 = not started), the daily bonus, the pet drone, the factory's look. */
        int story, streak, drone;
        String loginDay = "";
        boolean droneOff;
        /** Crime: heat (3 = wanted), seconds till it cools by one, the bounty; stolen money in the backpack and whose. */
        int heat, heatCool = 600;
        double bounty, hot;
        UUID hotFrom;
        /** The truck's route: 0 random, 1 the main street, 2 the back streets. */
        int route;
        String facade = "rf_wall_red", floor = "rf_epoxy", neon = "rf_neon_red", billboard;
        final Set<String> bought = new LinkedHashSet<>();
        /** Weapons, armour and cars from the armoury (lost on a rebirth). */
        final Set<String> gear = new LinkedHashSet<>();
        final Map<String, Integer> research = new HashMap<>(), perks = new HashMap<>();
        final Set<String> achievements = new LinkedHashSet<>();
        final Map<String, Long> stats = new HashMap<>();
        long lastSeen;
        int slot = -1;
        /** Likes received today (gotDay), who this player liked (likeDay). */
        int likesToday;
        String gotDay = "";
        final Set<String> liked = new HashSet<>();
        String likeDay = "";
        /** The weekly contest: which week, products made in it; a prize (coins, place) waiting for the next visit. */
        String week = "";
        long weekMade, prize;
        int prizePlace;

        int likesNow() { return LocalDate.now().toString().equals(gotDay) ? likesToday : 0; }
        /** Today's quests: "id:goal:progress:done". */
        String questDay = "";
        final List<Quest> quests = new ArrayList<>();

        int level(String research) { return this.research.getOrDefault(research, 0); }
        int perk(String id) { return perks.getOrDefault(id, 0); }
        long stat(String k) { return stats.getOrDefault(k, 0L); }
        void add(String k, long n) { stats.merge(k, n, Long::sum); }
    }

    static final class Quest {
        final String id;
        final double goal;
        double progress;
        boolean done;

        Quest(String id, double goal) {
            this.id = id;
            this.goal = goal;
        }
    }

    // ---------------------------------------------------------------- a claimed plot while its owner plays

    static final class Product {
        final ItemDisplay d;
        final int tier;
        double value, x;
        final boolean golden;

        Product(ItemDisplay d, int tier, double value, double x, boolean golden) {
            this.d = d;
            this.tier = tier;
            this.value = value;
            this.x = x;
            this.golden = golden;
        }
    }

    static final class Site {
        final int district, index;
        Profile owner;
        boolean built, active;
        /** The plot was given up: whatever was still being built or spawned for it must stop. */
        volatile boolean gone;
        final List<Entity> entities = new ArrayList<>();
        final Map<String, TextDisplay> labels = new HashMap<>();
        final Map<String, ItemDisplay> icons = new HashMap<>();
        final Map<String, Boolean> padAffordable = new HashMap<>();
        final List<Product> products = new ArrayList<>();
        final int[] timers = new int[TIERS];
        final Map<Integer, ItemDisplay> droppers = new HashMap<>();
        /** The warehouse's forklift; the export rocket and when it goes next; the billboard's text. */
        ItemDisplay forklift, rocket;
        long rocketAt;
        TextDisplay billboardLabel;
        /** Green arrows over the pads you can afford. */
        final Map<String, ItemDisplay> arrows = new HashMap<>();
        final List<ItemDisplay> spinners = new ArrayList<>(), robots = new ArrayList<>();
        ItemDisplay truck;
        TextDisplay vaultLabel;
        /** The newcomer's sign in front of the gate (while the protection lasts). */
        TextDisplay shield;
        long lastMove = System.currentTimeMillis();
        int playSeconds;
        double popup;
        // events
        long nextEvent;
        boolean outage;
        int outageClicks;
        double jamX = -1;
        int jamClicks;
        long jamUntil;
        int rushTier = -1, rushGoal, rushCount;
        long rushUntil;
        Interaction fix;
        TextDisplay fixLabel;
        BossBar rushBar;
        /** The turbo: runs until, may be started again at; its sign. */
        long turboUntil, turboReady;
        TextDisplay turboLabel;
        long lastSound;

        Site(int district, int index) {
            this.district = district;
            this.index = index;
        }

        int ox() { return district * DISTRICT + PX[index % 4]; }
        int oz() { return PZ[index / 4]; }
        String tag() { return "rf_s" + district + "_" + index; }
        boolean has(String id) { return owner != null && owner.bought.contains(id); }
    }

    // ---------------------------------------------------------------- state

    final RedlineCore plugin;
    private final File file;
    final Map<UUID, Profile> profiles = new HashMap<>();
    /** Owner -> their plot; district -> the plots (null = free). */
    final Map<UUID, Site> sites = new HashMap<>();
    final List<Site[]> districts = new ArrayList<>();
    World world;
    private boolean dirty;
    long tickNo;
    final Random rnd = new Random();
    private final ArrayDeque<Runnable> work = new ArrayDeque<>();
    private final Map<String, BlockData> blockCache = new HashMap<>();
    final FactoryMenus menus;
    final FactoryEvents events;
    final FactoryTutorial tutorial;
    final FactoryCombat combat;
    final FactoryLogistics logistics;
    final FactoryCars cars;
    final FactoryPlaza plaza;
    final FactoryWeather weather;
    final FactoryStory story;
    final FactoryDrone drone;
    final FactoryCustom custom;
    final FactoryGangs gangs;
    final FactoryTurrets turrets;
    final FactoryPolice police;
    final FactoryBackpack backpack;
    final FactoryGuide guide;
    private final Map<UUID, BossBar> cashBars = new HashMap<>();
    /** Theft cooldowns: thief -> until, victim -> until. */
    private final Map<UUID, Long> thiefCooldown = new HashMap<>(), victimCooldown = new HashMap<>();
    /** Districts with somebody in them, and when that was last so: their chunks stay loaded and the town lives. */
    private final Map<Integer, Long> awake = new HashMap<>();
    /** The plot a visitor is in (for the "you're visiting" title and the visit quest). */
    private final Map<UUID, String> visiting = new HashMap<>();

    public Tycoon(RedlineCore plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "factory.yml");
        this.menus = new FactoryMenus(this);
        this.events = new FactoryEvents(this);
        this.tutorial = new FactoryTutorial(this);
        this.combat = new FactoryCombat(this);
        this.logistics = new FactoryLogistics(this);
        this.cars = new FactoryCars(this);
        this.plaza = new FactoryPlaza(this);
        this.weather = new FactoryWeather(this);
        this.story = new FactoryStory(this);
        this.drone = new FactoryDrone(this);
        this.custom = new FactoryCustom(this);
        this.gangs = new FactoryGangs(this);
        this.turrets = new FactoryTurrets(this);
        this.police = new FactoryPolice(this);
        this.backpack = new FactoryBackpack(this);
        this.guide = new FactoryGuide(this);
    }

    public boolean isTycoon(World w) {
        return world != null && w.equals(world);
    }

    public int playingCount() {
        return world == null ? 0 : world.getPlayers().size();
    }

    public void start() {
        world = Worlds.arena(WORLD, 6000);
        world.setSpawnLocation(0, Y + 1, 40);
        defineItems();
        load();
        Bukkit.getPluginManager().registerEvents(new FactoryBlocks(this::isTycoon), plugin);
        Bukkit.getPluginManager().registerEvents(menus, plugin);
        Bukkit.getPluginManager().registerEvents(tutorial, plugin);
        Bukkit.getPluginManager().registerEvents(combat, plugin);
        Bukkit.getPluginManager().registerEvents(logistics, plugin);
        Bukkit.getPluginManager().registerEvents(cars, plugin);
        logistics.start();
        cars.start();
        plaza.start();
        // the day goes round here (Worlds.arena freezes it)
        world.setGameRule(org.bukkit.GameRules.ADVANCE_TIME, true);
        weather.start();
        story.start();
        drone.start();
        Bukkit.getPluginManager().registerEvents(drone, plugin);
        // fighting is allowed inside the factories (FactoryCombat decides where exactly)
        world.setGameRule(org.bukkit.GameRules.PVP, true);
        combat.start();
        gangs.start();
        turrets.start();
        police.start();
        backpack.start();
        Bukkit.getPluginManager().registerEvents(police, plugin);
        districts.add(new Site[PER_DISTRICT]);
        if (Worlds.needsBuild(plugin, world, "rf_map", MAP_VERSION)) buildDistrict(0);
        // factories still standing from before a restart: their owners are gone
        else for (int i = 0; i < PER_DISTRICT; i++) freePlot(new Site(0, i));
        // what is left of an earlier run goes; the town itself wakes up with the first player (see wake)
        for (Entity e : world.getEntities()) if (e.getScoreboardTags().contains(TAG)) e.remove();
        menus.start();
        Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 2L, 2L);
        Bukkit.getScheduler().runTaskTimer(plugin, this::animate, 1L, 1L);
        Bukkit.getScheduler().runTaskTimer(plugin, this::second, 20L, 20L);
        Bukkit.getScheduler().runTaskTimer(plugin, this::playReward, 1200L, 1200L);
        Bukkit.getScheduler().runTaskTimer(plugin, this::newWeek, 100L, 1200L);
        Bukkit.getScheduler().runTaskTimer(plugin, () -> { if (dirty) save(); }, 600L, 600L);
        Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            long until = System.nanoTime() + 15_000_000L;
            while (!work.isEmpty() && System.nanoTime() < until) work.poll().run();
        }, 1L, 1L);
        events.start();
    }

    // ---------------------------------------------------------------- saving

    Profile profile(UUID u) {
        return profiles.computeIfAbsent(u, k -> {
            Profile p = new Profile();
            p.id = k;
            dirty = true;
            return p;
        });
    }

    void dirty() {
        dirty = true;
    }

    private void load() {
        YamlConfiguration y = YamlConfiguration.loadConfiguration(file);
        week = y.getString("week", "");
        ConfigurationSection s = y.getConfigurationSection("profiles");
        if (s == null) {
            migrateOld();
            return;
        }
        for (String k : s.getKeys(false)) {
            ConfigurationSection c = s.getConfigurationSection(k);
            Profile p = new Profile();
            p.id = UUID.fromString(k);
            p.name = c.getString("name", "?");
            p.cash = c.getDouble("cash");
            p.vault = c.getDouble("vault");
            p.lifetime = c.getDouble("lifetime");
            p.run = c.getDouble("run");
            p.rebirths = c.getInt("rebirths");
            p.tokens = c.getInt("tokens");
            p.likes = c.getInt("likes");
            p.tutorial = c.getBoolean("tutorial");
            p.carried = c.getDouble("carried");
            p.protect = c.getInt("protect", FactoryLogistics.PROTECTION);
            p.truckOff = c.getBoolean("truck-off");
            p.story = c.getInt("story");
            p.streak = c.getInt("streak");
            p.loginDay = c.getString("login-day", "");
            p.drone = c.getInt("drone");
            p.droneOff = c.getBoolean("drone-off");
            p.heat = c.getInt("heat");
            p.bounty = c.getDouble("bounty");
            p.hot = c.getDouble("hot");
            String hf = c.getString("hot-from");
            p.hotFrom = hf == null ? null : UUID.fromString(hf);
            p.route = c.getInt("route");
            p.facade = c.getString("facade", "rf_wall_red");
            p.floor = c.getString("floor", "rf_epoxy");
            p.neon = c.getString("neon", "rf_neon_red");
            p.billboard = c.getString("billboard");
            p.bought.addAll(c.getStringList("bought"));
            p.gear.addAll(c.getStringList("gear"));
            p.achievements.addAll(c.getStringList("achievements"));
            ConfigurationSection r = c.getConfigurationSection("research");
            if (r != null) for (String rk : r.getKeys(false)) p.research.put(rk, r.getInt(rk));
            ConfigurationSection pk = c.getConfigurationSection("perks");
            if (pk != null) for (String rk : pk.getKeys(false)) p.perks.put(rk, pk.getInt(rk));
            ConfigurationSection st = c.getConfigurationSection("stats");
            if (st != null) for (String rk : st.getKeys(false)) p.stats.put(rk, st.getLong(rk));
            p.lastSeen = c.getLong("last-seen");
            p.slot = c.getInt("slot", -1);
            p.likesToday = c.getInt("likes-today");
            p.likeDay = c.getString("like-day", "");
            p.week = c.getString("week", "");
            p.weekMade = c.getLong("week-made");
            p.prize = c.getLong("prize");
            p.prizePlace = c.getInt("prize-place");
            p.gotDay = c.getString("got-day", "");
            p.liked.addAll(c.getStringList("liked"));
            p.questDay = c.getString("quest-day", "");
            for (String q : c.getStringList("quests")) {
                String[] a = q.split(":");
                if (a.length < 4) continue;
                Quest qu = new Quest(a[0], Double.parseDouble(a[1]));
                qu.progress = Double.parseDouble(a[2]);
                qu.done = Boolean.parseBoolean(a[3]);
                p.quests.add(qu);
            }
            profiles.put(p.id, p);
        }
    }

    /** The contest's running week ("2026-W52"), and what its three best factories win. */
    String week = "";
    static final long[] WEEK_PRIZES = {1000, 600, 300};
    static final int WEEK_MIN = 500;

    private static String thisWeek() {
        LocalDate d = LocalDate.now();
        return d.get(java.time.temporal.IsoFields.WEEK_BASED_YEAR) + "-W" + d.get(java.time.temporal.IsoFields.WEEK_OF_WEEK_BASED_YEAR);
    }

    /** Every minute: a new week began - the last one's three best get their prize (on their next visit), everybody starts at zero. */
    private void newWeek() {
        String now = thisWeek();
        if (now.equals(week)) return;
        List<Profile> best = ranked(java.util.Comparator.comparingLong((Profile o) -> -madeThisWeek(o)));
        if (!week.isEmpty()) for (int i = 0; i < Math.min(WEEK_PRIZES.length, best.size()); i++) {
            Profile o = best.get(i);
            if (madeThisWeek(o) < WEEK_MIN) break;
            o.prize += WEEK_PRIZES[i];
            o.prizePlace = i + 1;
            o.add("weekWins", 1);
        }
        week = now;
        dirty = true;
        for (Site s : sites.values()) {
            Player p = Bukkit.getPlayer(s.owner.id);
            if (p != null && s.active) prize(p, s.owner);
        }
    }

    long madeThisWeek(Profile o) {
        return week.equals(o.week) ? o.weekMade : 0;
    }

    /** The prize of a contest won while away. */
    private void prize(Player p, Profile o) {
        if (o.prize <= 0) return;
        long coins = o.prize;
        o.prize = 0;
        dirty = true;
        plugin.addCoins(p, coins, Lang.t(p, "rf.reason.week"));
        p.showTitle(Title.title(Text.mm(Lang.t(p, "rf.week.won.title", o.prizePlace)), Text.mm(Lang.t(p, "rf.week.won.sub", coins)),
                Title.Times.times(Duration.ofMillis(300), Duration.ofSeconds(4), Duration.ofMillis(700))));
        Lang.msg(p, "rf.week.won.chat", o.prizePlace, coins);
        Sfx.play(p, Sfx.ACHIEVEMENT, 1f, 1f);
        menus.checkAchievements(p, o);
    }

    /** The Christmas factory (tycoon.yml) had other things to buy: progress starts over, rebirths stay (and become perk tokens). */
    private void migrateOld() {
        File old = new File(plugin.getDataFolder(), "tycoon.yml");
        if (!old.exists()) return;
        ConfigurationSection s = YamlConfiguration.loadConfiguration(old).getConfigurationSection("plots");
        if (s == null) return;
        for (String k : s.getKeys(false)) {
            int r = s.getInt(k + ".rebirths");
            if (r <= 0) continue;
            Profile p = profile(UUID.fromString(k));
            p.rebirths = r;
            p.tokens = r;
        }
        dirty = true;
        plugin.getLogger().info("Redline Factory: new factory - rebirths of " + profiles.size() + " players kept as perk tokens");
    }

    public void save() {
        YamlConfiguration y = new YamlConfiguration();
        y.set("week", week);
        for (Profile p : profiles.values()) {
            String k = "profiles." + p.id + ".";
            y.set(k + "name", p.name);
            y.set(k + "cash", p.cash);
            // what a truck is just carrying is only in memory: counted back into the vault
            y.set(k + "vault", p.vault + logistics.onTheWay(p.id));
            y.set(k + "lifetime", p.lifetime);
            y.set(k + "run", p.run);
            y.set(k + "rebirths", p.rebirths);
            y.set(k + "tokens", p.tokens);
            y.set(k + "likes", p.likes);
            y.set(k + "tutorial", p.tutorial);
            y.set(k + "carried", p.carried);
            y.set(k + "protect", p.protect);
            y.set(k + "truck-off", p.truckOff);
            y.set(k + "story", p.story);
            y.set(k + "streak", p.streak);
            y.set(k + "login-day", p.loginDay);
            y.set(k + "drone", p.drone);
            y.set(k + "drone-off", p.droneOff);
            y.set(k + "heat", p.heat);
            y.set(k + "bounty", p.bounty);
            y.set(k + "hot", p.hot);
            y.set(k + "hot-from", p.hotFrom == null ? null : p.hotFrom.toString());
            y.set(k + "route", p.route);
            y.set(k + "facade", p.facade);
            y.set(k + "floor", p.floor);
            y.set(k + "neon", p.neon);
            y.set(k + "billboard", p.billboard);
            y.set(k + "bought", new ArrayList<>(p.bought));
            y.set(k + "gear", new ArrayList<>(p.gear));
            y.set(k + "achievements", new ArrayList<>(p.achievements));
            p.research.forEach((a, b) -> y.set(k + "research." + a, b));
            p.perks.forEach((a, b) -> y.set(k + "perks." + a, b));
            p.stats.forEach((a, b) -> y.set(k + "stats." + a, b));
            Site s = sites.get(p.id);
            y.set(k + "last-seen", s != null && s.active ? System.currentTimeMillis() : p.lastSeen);
            y.set(k + "slot", p.slot);
            y.set(k + "likes-today", p.likesToday);
            y.set(k + "like-day", p.likeDay);
            y.set(k + "week", p.week);
            y.set(k + "week-made", p.weekMade);
            y.set(k + "prize", p.prize == 0 ? null : p.prize);
            y.set(k + "prize-place", p.prize == 0 ? null : p.prizePlace);
            y.set(k + "got-day", p.gotDay);
            y.set(k + "liked", new ArrayList<>(p.liked));
            y.set(k + "quest-day", p.questDay);
            List<String> qs = new ArrayList<>();
            for (Quest q : p.quests) qs.add(q.id + ":" + q.goal + ":" + q.progress + ":" + q.done);
            y.set(k + "quests", qs);
        }
        if (gangs != null) gangs.save();
        try {
            // written next to it and swapped in: a crash in the middle never leaves half a file
            File tmp = new File(file.getParentFile(), file.getName() + ".tmp");
            y.save(tmp);
            java.nio.file.Files.move(tmp.toPath(), file.toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            dirty = false;
        } catch (IOException e) {
            plugin.getLogger().warning("Could not save factory.yml: " + e.getMessage());
        }
    }

    // ---------------------------------------------------------------- blocks

    BlockData bd(String key) {
        return blockCache.computeIfAbsent(key, k -> k.startsWith("rf_") ? FactoryBlocks.of(k) : Bukkit.createBlockData("minecraft:" + k));
    }

    /** Placements collected in plot-local coordinates (x, height above the ground, z). */
    final class Build {
        final int ox, oz;
        final List<int[]> at = new ArrayList<>();
        final List<BlockData> data = new ArrayList<>();

        Build(int ox, int oz) {
            this.ox = ox;
            this.oz = oz;
        }

        Build set(int x, int dy, int z, String key) {
            at.add(new int[]{x, dy, z});
            data.add(bd(key));
            return this;
        }

        Build box(int x1, int dy1, int z1, int x2, int dy2, int z2, String key) {
            for (int x = Math.min(x1, x2); x <= Math.max(x1, x2); x++)
                for (int dy = Math.min(dy1, dy2); dy <= Math.max(dy1, dy2); dy++)
                    for (int z = Math.min(z1, z2); z <= Math.max(z1, z2); z++) set(x, dy, z, key);
            return this;
        }

        /** The four walls of a box (no top or bottom). */
        Build walls(int x1, int dy1, int z1, int x2, int dy2, int z2, String key) {
            box(x1, dy1, z1, x2, dy2, z1, key);
            box(x1, dy1, z2, x2, dy2, z2, key);
            box(x1, dy1, z1, x1, dy2, z2, key);
            box(x2, dy1, z1, x2, dy2, z2, key);
            return this;
        }

        private void put(int i) {
            int[] a = at.get(i);
            world.getBlockAt(ox + a[0], Y + a[1], oz + a[2]).setBlockData(data.get(i), false);
        }

        /** Placed over the next ticks (no effects). */
        void place() {
            for (int start = 0; start < at.size(); start += 1500) {
                int from = start;
                work.add(() -> {
                    for (int i = from; i < Math.min(at.size(), from + 1500); i++) put(i);
                });
            }
        }

        /** Placed layer by layer from the ground up, with building sounds, for the player who bought it. */
        void animate(Site s, Player p, Runnable done) {
            Map<Integer, List<Integer>> layers = new java.util.TreeMap<>();
            for (int i = 0; i < at.size(); i++) layers.computeIfAbsent(at.get(i)[1], k -> new ArrayList<>()).add(i);
            double cx = 0, cz = 0;
            for (int[] a : at) {
                cx += a[0];
                cz += a[2];
            }
            Location mid = new Location(world, ox + cx / Math.max(1, at.size()) + 0.5, Y + 1, oz + cz / Math.max(1, at.size()) + 0.5);
            int step = 0;
            for (Map.Entry<Integer, List<Integer>> layer : layers.entrySet()) {
                int n = step++;
                Bukkit.getScheduler().runTaskLater(plugin, () -> {
                    if (s.gone) return;
                    for (int i : layer.getValue()) put(i);
                    Location l = mid.clone().add(0, layer.getKey(), 0);
                    world.spawnParticle(Particle.CLOUD, l, 6, 3, 0.2, 3, 0.02);
                    if (p.isOnline()) p.playSound(l, n % 2 == 0 ? Sound.BLOCK_METAL_PLACE : Sound.BLOCK_STONE_PLACE, 0.8f, 0.8f + n * 0.06f);
                }, 2L + n * 3L);
            }
            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                if (s.gone) return;
                if (p.isOnline()) {
                    p.playSound(mid, Sound.BLOCK_ANVIL_USE, 0.5f, 1.5f);
                    p.playSound(mid, Sound.BLOCK_AMETHYST_BLOCK_CHIME, 1f, 1.2f);
                }
                world.spawnParticle(Particle.TOTEM_OF_UNDYING, mid.clone().add(0, 2, 0), 40, 2, 1.5, 2, 0.3);
                done.run();
            }, 4L + step * 3L);
        }
    }

    Build build(Site s) {
        return new Build(s.ox(), s.oz());
    }

    // ---------------------------------------------------------------- the district: streets, plaza

    /** District-relative: plaza centre at (0, 36), spawn at (0, 40). */
    Location spawn(int d) {
        return new Location(world, d * DISTRICT + 0.5, Y + 1, 45.5, 180f, 0f);
    }

    private void buildDistrict(int d) {
        clearDistrict(d);
        Build b = new Build(d * DISTRICT, 0);
        // the ground: lawns round everything, the boulevard, the back street, alleys between the plots
        for (int x = -232; x <= 231; x++) for (int z = -216; z <= 80; z++) {
            String g;
            boolean boulevard = z >= 0 && z <= 11, back = z >= -108 && z <= -97;
            boolean alley = (x >= -222 && x <= -211) || (x >= -114 && x <= -103) || (x >= -6 && x <= 5) || (x >= 102 && x <= 113) || (x >= 210 && x <= 221);
            if (boulevard) g = (z == 5 || z == 6) && Math.floorMod(x, 6) < 3 ? "rf_road_x" : (z == 0 || z == 11) ? "rf_sidewalk" : "rf_asphalt";
            else if (back) g = (z == -103 || z == -102) && Math.floorMod(x, 6) < 3 ? "rf_road_x" : (z == -108 || z == -97) ? "rf_sidewalk" : "rf_asphalt";
            else if (alley && z >= -216 && z < 0) g = (x == -217 || x == -109 || x == -1 || x == 107 || x == 215) && Math.floorMod(z, 6) < 3 ? "rf_road_z" : "rf_asphalt";
            else g = "grass_block";
            b.set(x, 0, z, g);
            b.set(x, -1, z, "dirt");
        }
        // the REDLINE board closing the plaza
        for (int x = -12; x <= 11; x++) {
            b.set(x, 1, 62, "rf_beam");
            b.box(x, 2, 62, x, 7, 62, "rf_wall_dark");
            b.set(x, 8, 62, "rf_neon_red");
        }
        for (int i = 0; i < 4; i++) b.set(-2 + i, 5, 62, "rf_signn_" + (4 - i));
        // street lamps along the boulevard and the back street, trees along the district's edges
        for (int x = -222; x <= 222; x += 18) for (int z : new int[]{1, 10, -107, -98}) {
            b.box(x, 1, z, x, 3, z, "rf_beam");
            b.set(x, 4, z, "rf_lamp");
            b.set(x, 5, z, "light[level=15]");
        }
        for (int x = -228; x <= 228; x += 12) {
            tree(b, x, 76);
            tree(b, x, -212);
        }
        b.place();
        Build town = new Build(d * DISTRICT, 0);
        // the bank after the town: the plaza's paving would cover its floor and the deposit pad
        FactoryTown.build(town, d);
        bank(town);
        town.place();
        for (int i = 0; i < PER_DISTRICT; i++) freePlot(new Site(d, i));
    }

    /** Everything above the ground outside the plots goes before a district is (re)built. */
    private void clearDistrict(int d) {
        int x0 = d * DISTRICT;
        for (int xs = -232; xs <= 231; xs += 4) {
            int from = xs;
            work.add(() -> {
                for (int x = from; x < Math.min(from + 4, 232); x++) for (int z = -216; z <= 80; z++) {
                    if (inPlot(x, z)) continue;
                    for (int dy = 1; dy <= 26; dy++) {
                        org.bukkit.block.Block bl = world.getBlockAt(x0 + x, Y + dy, z);
                        if (!bl.getType().isAir()) bl.setType(Material.AIR, false);
                    }
                }
            });
        }
    }

    /** Is this district-local spot inside a plot (fence included)? */
    static boolean inPlot(int x, int z) {
        for (int px : PX) for (int pz : PZ) if (x >= px && x < px + PLOT && z >= pz && z < pz + PLOT) return true;
        return false;
    }

    /** The bank on the plaza: the truck unloads at its back (the boulevard), players deposit at the pad in front. */
    private void bank(Build b) {
        int[] k = FactoryLogistics.BANK;
        int x1 = k[0], z1 = k[1], x2 = k[2], z2 = k[3], top = 9;
        // inside: a marble floor, a red carpet from the door to the counter
        for (int x = x1 + 1; x < x2; x++) for (int z = z1 + 1; z < z2; z++)
            b.set(x, 0, z, z <= 15 ? "rf_dark_tile" : x >= 25 && x <= 26 ? "rf_carpet" : (x + z) % 2 == 0 ? "smooth_quartz" : "polished_diorite");
        for (int x = x1; x <= x2; x++) for (int z = z1; z <= z2; z++) {
            boolean edge = x == x1 || x == x2 || z == z1 || z == z2;
            if (!edge) continue;
            boolean corner = (x == x1 || x == x2) && (z == z1 || z == z2);
            boolean front = z == z2, door = front && x >= 24 && x <= 27;
            for (int dy = 1; dy <= top; dy++) {
                String m;
                if (door && dy <= 4) m = "air";
                else if (corner || front && (x == 23 || x == 28) && dy <= 5) m = "rf_beam";
                else if (front && dy >= 6 && dy <= 7 && x >= 22 && x <= 29) m = "rf_bsign_" + ((7 - dy) * 8 + (x - 22));
                else if (dy == 1) m = "rf_vault_wall";
                else if (dy == 5 || dy == top) m = "rf_wall_dark";
                else if (dy >= 2 && dy <= 4 && (front ? x <= 21 || x >= 30 : (x == x1 || x == x2) ? z % 2 == 0 : x % 2 == 0)) m = "rf_window_lit";
                else m = "rf_concrete";
                b.set(x, dy, z, m);
            }
        }
        // the roof with a cornice and a gold glowing edge
        b.box(x1, top + 1, z1, x2, top + 1, z2, "rf_roof");
        for (int x = x1 - 1; x <= x2 + 1; x++) for (int z = z1 - 1; z <= z2 + 1; z++) {
            if (x != x1 - 1 && x != x2 + 1 && z != z1 - 1 && z != z2 + 1) continue;
            b.set(x, top, z, "rf_wall_dark");
            b.set(x, top + 1, z, "rf_neon_c3");
        }
        // the portico: four columns and a beam in front of the door
        for (int x : new int[]{19, 22, 29, 32}) {
            b.box(x, 1, z2 + 1, x, 4, z2 + 1, "quartz_pillar[axis=y]");
            b.set(x, 5, z2 + 1, "chiseled_quartz_block");
        }
        b.box(x1, 5, z2 + 1, x2, 5, z2 + 1, "smooth_quartz");
        b.box(x1, 5, z2 + 2, x2, 5, z2 + 2, "rf_neon_c3");
        // the counter: a desk with glass, three open windows (x 21, 25-26, 31), tellers behind (models)
        for (int x = x1 + 1; x < x2; x++) {
            boolean window = x == 21 || x == 25 || x == 26 || x == 31;
            b.set(x, 1, 16, "rf_wall_dark");
            if (!window) b.box(x, 2, 16, x, 3, 16, "glass_pane[east=true,west=true]");
            b.set(x, 4, 16, "rf_wall_dark");
        }
        b.box(x1 + 1, 1, 14, x1 + 1, 2, 14, "gold_block").box(x2 - 1, 1, 14, x2 - 1, 2, 14, "gold_block");
        b.box(x1 + 2, 1, 14, x1 + 2, 1, 14, "gold_block").box(x2 - 2, 1, 14, x2 - 2, 1, 14, "gold_block");
        // benches to wait on, plants, lanterns under the ceiling
        b.box(x1 + 1, 1, 18, x1 + 1, 1, 20, "spruce_stairs[facing=west,half=bottom,shape=straight]");
        b.box(x2 - 1, 1, 18, x2 - 1, 1, 20, "spruce_stairs[facing=east,half=bottom,shape=straight]");
        for (int[] p : new int[][]{{x1 + 1, z2 - 1}, {x2 - 1, z2 - 1}, {x1 + 1, 17}, {x2 - 1, 17}}) b.set(p[0], 1, p[1], "potted_flowering_azalea_bush");
        for (int x : new int[]{21, 26, 31}) for (int z : new int[]{15, 19}) b.set(x, top, z, "lantern[hanging=true]");
        for (int x = 20; x <= 32; x += 4) b.set(x, 6, 19, "light[level=15]");
        int[] pad = FactoryLogistics.BANK_PAD;
        b.box(pad[0], 0, pad[1], pad[0] + 1, 0, pad[1] + 1, "rf_pad_collect");
        // the truck dock behind, on the boulevard side
        b.box(23, 0, 11, 30, 0, 11, "rf_hazard");
    }

    private void tree(Build b, int x, int z) {
        b.box(x, 1, z, x, 3, z, "spruce_log[axis=y]");
        for (int dx = -2; dx <= 2; dx++) for (int dz = -2; dz <= 2; dz++) for (int dy = 3; dy <= 6; dy++) {
            int r = dy == 6 ? 0 : dy == 5 ? 1 : 2;
            if (Math.abs(dx) <= r && Math.abs(dz) <= r && !(dx == 0 && dz == 0 && dy < 5) && Math.abs(dx) + Math.abs(dz) < r * 2 + 1)
                b.set(x + dx, dy, z + dz, "spruce_leaves[persistent=true]");
        }
    }

    /**
     * Somebody is in this district: its chunks stay loaded until they are gone. Without that the town is wider than
     * what the server keeps round a player, and everything that is not a block (machines, labels, cars, boards) is
     * not saved - it was gone for good the moment you walked to the bank.
     */
    void wake(int d) {
        if (awake.put(d, System.currentTimeMillis()) != null) return;
        int x0 = d * DISTRICT;
        for (int cx = (x0 - 232) >> 4; cx <= (x0 + 231) >> 4; cx++) {
            int x = cx;
            work.add(() -> {
                if (awake.containsKey(d)) for (int cz = -216 >> 4; cz <= 80 >> 4; cz++) world.addPluginChunkTicket(x, cz, plugin);
            });
        }
        work.add(() -> { if (awake.containsKey(d)) districtDisplays(d); });
    }

    boolean awake(int d) {
        return awake.containsKey(d);
    }

    /** Every second: a district nobody has been in for half a minute goes to sleep (its town is spawned again on waking). */
    private void sleepers() {
        long now = System.currentTimeMillis();
        for (Player p : world.getPlayers()) {
            int d = districtOf(p.getLocation());
            if (d < districts.size()) wake(d);
        }
        for (Site s : sites.values()) wake(s.district);
        for (int d : new ArrayList<>(awake.keySet())) {
            if (now - awake.get(d) < 30_000) continue;
            awake.remove(d);
            int x0 = d * DISTRICT;
            logistics.sleep(d);
            plaza.forget(d);
            for (Entity e : world.getEntities())
                if (e.getScoreboardTags().contains(TAG) && districtOf(e.getLocation()) == d) e.remove();
            for (int cx = (x0 - 232) >> 4; cx <= (x0 + 231) >> 4; cx++)
                for (int cz = -216 >> 4; cz <= 80 >> 4; cz++) world.removePluginChunkTicket(cx, cz, plugin);
        }
    }

    /** Leaderboards, the info board, the free plots' signs (not saved; spawned again whenever the district wakes). */
    private void districtDisplays(int d) {
        double x0 = d * DISTRICT;
        sign(new Location(world, x0 + 0.5, Y + 10.2, 62.0), 2.2f, "<red><bold>REDLINE FACTORY", 0, null);
        menus.boards(d);
        plaza.spawn(d);
        int[] k = FactoryLogistics.BANK;
        sign(new Location(world, x0 + (k[0] + k[2]) / 2.0 + 0.5, Y + 12.8, (k[1] + k[3]) / 2.0 + 0.5), 2.0f, "<gold><bold>🏦 BANKA · BANK", 0, null);
        sign(new Location(world, x0 + 26.0, Y + 4.0, k[3] + 2.3), 0.8f, Lang.t(Lang.Language.CS, "rf.bank.enter") + "\n<gray>" + Lang.t(Lang.Language.EN, "rf.bank.enter"), 0, null);
        sign(new Location(world, x0 + FactoryLogistics.BANK_PAD[0] + 1, Y + 3.2, FactoryLogistics.BANK_PAD[1] + 1),
                0.9f, Lang.t(Lang.Language.CS, "rf.bank.pad") + "\n" + Lang.t(Lang.Language.EN, "rf.bank.pad"), 0, null);
        String[] stallNames = {"rf.stall.1", "rf.stall.2", "rf.stall.3"};
        for (int i = 0; i < FactoryPlaza.STALLS.length; i++) {
            int[] st = FactoryPlaza.STALLS[i];
            sign(new Location(world, x0 + st[0] + 2.5, Y + 5.6, st[1] + 1.5), 1f, Lang.t(Lang.Language.CS, stallNames[i]) + "\n<gray>" + Lang.t(Lang.Language.EN, stallNames[i]), 0, null);
        }
        Site[] arr = districts.get(d);
        for (int i = 0; i < PER_DISTRICT; i++) if (arr[i] == null) freeSign(d, i);
    }

    TextDisplay sign(Location at, float scale, String text, int bg, String tag) {
        return world.spawn(at, TextDisplay.class, t -> {
            t.text(Text.mm(text));
            t.setBillboard(Display.Billboard.CENTER);
            t.setShadowed(true);
            t.setBackgroundColor(Color.fromARGB(bg == 0 ? 110 : bg, 0, 0, 0));
            t.setPersistent(false);
            t.addScoreboardTag(TAG);
            if (tag != null) t.addScoreboardTag(tag);
            t.setTransformation(new Transformation(new Vector3f(), new AxisAngle4f(), new Vector3f(scale, scale, scale), new AxisAngle4f()));
        });
    }

    private void freeSign(int d, int i) {
        Site s = new Site(d, i);
        sign(new Location(world, s.ox() + GATE_X, Y + 3, s.oz() + PLOT - 0.5), 1.6f, Lang.t(Lang.Language.CS, "rf.free") + "\n<gray>" + Lang.t(Lang.Language.EN, "rf.free"), 0, s.tag() + "_free");
    }

    /** An unclaimed plot: a bare foundation inside a red and white curb. */
    private void freePlot(Site s) {
        clearAbove(s);
        Build b = build(s);
        for (int x = 0; x < PLOT; x++) for (int z = 0; z < PLOT; z++) {
            boolean edge = x == 0 || z == 0 || x == PLOT - 1 || z == PLOT - 1;
            b.set(x, 0, z, edge ? "rf_curb" : "rf_foundation");
            b.set(x, -1, z, "dirt");
        }
        b.place();
    }

    private void clearAbove(Site s) {
        for (int x0 = 0; x0 < PLOT; x0 += 4) {
            int from = x0;
            work.add(() -> {
                for (int x = from; x < from + 4; x++) for (int z = 0; z < PLOT; z++) for (int dy = 1; dy <= 56; dy++) {
                    org.bukkit.block.Block bl = world.getBlockAt(s.ox() + x, Y + dy, s.oz() + z);
                    if (!bl.getType().isAir()) bl.setType(Material.AIR, false);
                }
            });
        }
    }

    // ---------------------------------------------------------------- building a factory

    static boolean hall(int x, int z) { return x >= 6 && x <= 89 && z >= 18 && z <= 60; }
    static boolean hallEdge(int x, int z) { return x == 6 || x == 89 || z == 18 || z == 60; }

    /**
     * The plot's ground. Plot-local: the gate at the front (z 95, x 43-52), the driveway up to the hall (x 44-51);
     * left of it the parking (z 63-69) and the office (x 6-34, z 72-90), right of it the warehouse (x 60-90) with
     * the truck bay (x 53-59); the hall x 6-89, z 18-60 with the belt along z 39; behind it (z 2-14) the robot dock,
     * the water tower and the power plant; corridors along the sides (x 1-5, x 90-94); the garden by the fence.
     */
    String ground(Site s, int x, int z) {
        if (hall(x, z)) return hallEdge(x, z) ? "rf_hazard" : s.owner.floor;
        if (x >= 44 && x <= 51 && z >= 61) return "rf_asphalt";
        if ((x == 43 || x == 52) && z >= 63) return "rf_curb";
        if (z >= 61 && z <= 62) return "rf_sidewalk";
        if (x >= 6 && x <= 40 && z >= 63 && z <= 69) return "rf_asphalt";
        if (x >= 40 && x <= 42 && z >= 86 && z <= 91) return "rf_sidewalk";
        if (x >= 6 && x <= 34 && z >= 72 && z <= 90) return "rf_foundation";
        if (x >= 60 && x <= 90 && z >= 72 && z <= 90) return "rf_foundation";
        if (x >= 53 && x <= 59 && z >= 72 && z <= 90) return "rf_plate";
        if (z <= 16 || x <= 5 || x >= 90) return "rf_floor";
        if (z >= 63 && z <= 71) return "rf_sidewalk";
        return "grass_block";
    }

    /** What every claimed plot has: ground, fence and gate, the belt, collector, vault and collect pad. */
    private void base(Site s, Build b) {
        for (int x = 0; x < PLOT; x++) for (int z = 0; z < PLOT; z++) b.set(x, 0, z, ground(s, x, z));
        // fence with a gate to the street
        // a high fence (raiders have to get in through the gate)
        for (int x = 0; x < PLOT; x++) for (int z : new int[]{0, PLOT - 1}) {
            if (z == PLOT - 1 && x >= 43 && x <= 52) continue;
            fence(b, x, z, x % 8 == 0 || x == PLOT - 1, x == 0 || x == PLOT - 1 ? "iron_bars[north=true,south=true,east=true,west=true]" : "iron_bars[east=true,west=true]");
        }
        for (int z = 1; z < PLOT - 1; z++) for (int x : new int[]{0, PLOT - 1}) fence(b, x, z, z % 8 == 0, "iron_bars[north=true,south=true]");
        for (int x : new int[]{43, 52}) b.box(x, 1, PLOT - 1, x, 4, PLOT - 1, "rf_logo");
        for (int x = 43; x <= 52; x++) b.set(x, 5, PLOT - 1, x >= 46 && x <= 49 ? "rf_sign_" + (x - 45) : "rf_wall_dark");
        for (int x = 43; x <= 52; x++) b.set(x, 6, PLOT - 1, "rf_neon_c" + s.index);
        // the belt
        for (int x = BELT_X0; x <= BELT_X1; x++) {
            b.set(x, 1, BELT_Z, "rf_conveyor");
            b.set(x, 1, BELT_Z - 1, "rf_rail");
            b.set(x, 1, BELT_Z + 1, "rf_rail");
        }
        b.box(BELT_X0 - 1, 1, BELT_Z - 1, BELT_X0 - 1, 2, BELT_Z + 1, "rf_vent");
        b.box(COLLECT_X, 0, BELT_Z - 2, COLLECT_X + 3, 0, BELT_Z + 2, "rf_hazard");
        b.box(81, 0, 46, 88, 0, 51, "rf_plate");
        b.set(GATE_X, 4, PLOT - 3, "light[level=12]");
    }

    /** The cash machine's corner left of the driveway, just inside the gate: its pad and a canopy with a lamp. */
    private void atm(Build b) {
        b.box(ATM_PAD[0], 0, ATM_PAD[1], ATM_PAD[0] + 1, 0, ATM_PAD[1] + 1, "rf_pad_collect");
        b.box(40, 1, 86, 40, 4, 86, "rf_beam").box(40, 1, 91, 40, 4, 91, "rf_beam");
        b.box(40, 5, 86, 41, 5, 91, "rf_wall_dark").box(42, 5, 86, 42, 5, 91, "rf_neon_c3");
        b.set(40, 5, 88, "rf_lamp").set(40, 5, 89, "rf_lamp").set(41, 4, 88, "light[level=14]");
    }

    private static void fence(Build b, int x, int z, boolean post, String bars) {
        b.set(x, 1, z, "rf_concrete");
        for (int dy = 2; dy <= 6; dy++) b.set(x, dy, z, post ? "rf_beam" : bars);
        b.set(x, 7, z, post ? "rf_hazard" : bars);
        // the posts carry the plot's night lights
        if (post) b.set(x, 8, z, "light[level=13]");
    }

    /** What one purchase builds (nothing for droppers' and robots' models, which are spawned). */
    void structure(Site s, Item it, Build b) {
        switch (it.id()) {
            case "hall_walls" -> {
                hallWalls(b, s.owner.facade);
                hallInterior(b);
            }
            case "hall_roof" -> hallRoof(b);
            case "hall_lights" -> hallLights(b, s.owner.neon);
            case "hq" -> hq(b);
            case "rocket" -> rocketPad(b);
            case "ailab" -> aiLab(b);
            case "office" -> office(b, 0);
            case "office2" -> office(b, 6);
            case "warehouse" -> warehouse(b);
            case "power1", "power2", "power3" -> power(b, it.arg());
            case "robot_dock" -> robotDock(b);
            case "security" -> {
                for (int x = 80; x <= 89; x++) for (int z : new int[]{45, 52}) b.set(x, 0, z, "rf_neon_red");
                for (int z = 46; z <= 51; z++) for (int x : new int[]{80, 89}) b.set(x, 0, z, "rf_neon_red");
            }
            case "garden" -> garden(b);
            case "edoor" -> b.box(39, 1, 60, 39, 7, 60, "rf_neon_cyan").box(56, 1, 60, 56, 7, 60, "rf_neon_cyan").box(39, 8, 60, 56, 8, 60, "rf_neon_cyan");
            case "parking" -> {
                for (int x = 6; x <= 36; x += 6) for (int z = 64; z <= 69; z++) b.set(x, 0, z, "rf_road_z");
                b.box(6, 0, 63, 40, 0, 63, "rf_curb");
            }
            case "solar" -> {
                for (int x = 8; x <= 87; x++) for (int z = 20; z <= 58; z++) if (z % 8 != 2 && x % 9 != 0) b.set(x, 11, z, "rf_solar");
            }
            case "water_tower" -> {
                for (int[] l : new int[][]{{39, 5}, {45, 5}, {39, 11}, {45, 11}}) b.box(l[0], 1, l[1], l[0], 10, l[1], "rf_beam");
                b.box(39, 11, 5, 45, 15, 11, "rf_tank");
                b.box(40, 16, 6, 44, 16, 10, "rf_tank");
                b.set(42, 17, 8, "rf_neon_red");
            }
            case "billboard" -> {
                b.box(35, 11, 58, 35, 13, 58, "rf_beam").box(60, 11, 58, 60, 13, 58, "rf_beam");
                b.box(35, 14, 58, 60, 18, 58, "rf_wall_dark");
                String neon = s.owner.neon;
                for (int x = 35; x <= 60; x++) {
                    b.set(x, 14, 58, neon);
                    b.set(x, 18, 58, neon);
                }
                b.box(35, 15, 58, 35, 17, 58, neon).box(60, 15, 58, 60, 17, 58, neon);
            }
            case "helipad" -> {
                b.box(16, 13, 77, 24, 13, 85, "rf_hazard");
                b.box(17, 13, 78, 23, 13, 84, "rf_helipad");
                b.set(20, 13, 81, "rf_helipad_h");
            }
            case "belt2", "belt3", "belt4" -> {
                String lamp = it.arg() == 2 ? "rf_neon_cyan" : it.arg() == 3 ? "rf_neon_red" : "rf_lamp";
                for (int x = BELT_X0 + (it.arg() - 2) * 2; x <= BELT_X1; x += 6) {
                    b.set(x, 1, BELT_Z - 1, lamp);
                    b.set(x, 1, BELT_Z + 1, lamp);
                }
            }
            default -> {
                if (it.kind() == Kind.DROPPER) {
                    int x = dropperX(it.arg());
                    b.box(x - 1, 0, BELT_Z - 2, x + 1, 0, BELT_Z - 2, "rf_hazard");
                    b.set(x, 1, BELT_Z - 3, "rf_control");
                    b.set(x, 2, BELT_Z - 3, "rf_pipes");
                    b.set(x, 3, BELT_Z - 3, "rf_vent");
                } else if (it.kind() == Kind.UPGRADER) {
                    int x = upgraderX(it.arg());
                    b.box(x - 1, 0, BELT_Z - 2, x + 1, 0, BELT_Z - 2, "rf_hazard");
                    b.box(x - 1, 0, BELT_Z + 2, x + 1, 0, BELT_Z + 2, "rf_hazard");
                } else if (it.kind() == Kind.TRUCK) garage(b);
            }
        }
    }

    private void hallWalls(Build b, String facade) {
        for (int x = 6; x <= 89; x++) for (int z = 18; z <= 60; z++) {
            if (!hallEdge(x, z)) continue;
            boolean door = z == 60 && x >= 40 && x <= 55;
            boolean column = (x == 6 || x == 89) && (z == 18 || z == 60) || (z == 18 || z == 60) && x % 8 == 6 || (x == 6 || x == 89) && z % 7 == 4;
            for (int dy = 1; dy <= 9; dy++) {
                if (door && dy <= 7) continue;
                String k = column ? "rf_beam" : dy == 1 ? "rf_concrete" : dy == 9 ? "rf_wall_dark" : (dy >= 4 && dy <= 6) ? "rf_window" : facade;
                if (door && dy == 8) k = "rf_hazard";
                b.set(x, dy, z, k);
            }
        }
        b.box(39, 1, 60, 39, 7, 60, "rf_hazard").box(56, 1, 60, 56, 7, 60, "rf_hazard");
    }

    private void hallRoof(Build b) {
        for (int x = 6; x <= 89; x++) for (int z = 18; z <= 60; z++)
            b.set(x, 10, z, hallEdge(x, z) ? "rf_wall_dark" : z % 8 == 2 && x % 8 != 6 ? "rf_skylight" : "rf_roof");
        for (int x : new int[]{26, 46, 66}) for (int z : new int[]{24, 54}) b.box(x, 1, z, x, 9, z, "rf_beam");
        for (int x = 10; x <= 86; x += 8) for (int z = 22; z <= 58; z += 6) b.set(x, 8, z, "light[level=15]");
    }

    /**
     * The hall's furniture, so it looks used and not like an empty box: storage racks along the back wall (with a
     * gap at the generator), pallets of crates and the break corner left of the door, workbenches right of it.
     * Kept clear: the pads (z 31-32), the belt (z 36-41), the door (x 40-55), the vault's corner (x 77+).
     */
    private void hallInterior(Build b) {
        Random r = new Random(7);
        // racks: uprights every 5, shelves (slabs) at two heights, crates and barrels on them
        for (int x = 8; x <= 88; x++) {
            if (x >= 43 && x <= 54) continue;
            for (int z = 19; z <= 20; z++) {
                if (x % 5 == 3) {
                    b.box(x, 1, z, x, 5, z, "rf_beam");
                    continue;
                }
                b.set(x, 2, z, "spruce_slab[type=top]");
                b.set(x, 4, z, "spruce_slab[type=top]");
                for (int dy : new int[]{1, 3, 5}) {
                    int k = r.nextInt(6);
                    b.set(x, dy, z, k <= 2 ? "rf_crate" : k == 3 ? "barrel[facing=up]" : "air");
                }
            }
        }
        // pallets of crates along the front wall, left of the door
        for (int x = 9; x <= 33; x += 6) {
            int h = 1 + r.nextInt(3);
            b.box(x, 1, 57, x + 1, h, 58, "rf_crate");
            if (h > 1 && r.nextBoolean()) b.set(x + 2, 1, 58, "barrel[facing=up]");
        }
        // the break corner: a coffee machine and a vending machine, two tables with chairs, a lamp
        b.box(7, 1, 44, 7, 2, 44, "rf_server");
        b.box(7, 1, 46, 7, 2, 46, "rf_control");
        for (int[] t : new int[][]{{12, 46}, {12, 51}, {18, 46}, {18, 51}}) {
            b.set(t[0], 1, t[1], "dark_oak_fence");
            b.set(t[0], 2, t[1], "dark_oak_pressure_plate");
            b.set(t[0] - 1, 1, t[1], "spruce_stairs[facing=west,half=bottom,shape=straight]");
            b.set(t[0] + 1, 1, t[1], "spruce_stairs[facing=east,half=bottom,shape=straight]");
        }
        // the low wall leaves room for the turbo's button and the robots' way
        b.box(14, 1, 43, 21, 1, 43, "rf_hazard");
        // workbenches right of the door: desks with tools, pipes and screens on the wall above
        for (int x = 59; x <= 75; x++) {
            String desk = x % 4 == 3 ? "rf_beam" : x % 4 == 0 ? "smithing_table" : x % 4 == 1 ? "rf_control" : "anvil[facing=east]";
            b.set(x, 1, 58, desk);
            b.set(x, 2, 59, x % 4 == 1 ? "rf_server" : "rf_pipes");
            b.set(x, 3, 59, "rf_vent");
        }
        // two more pallet groups in the open floor
        for (int[] p : new int[][]{{27, 47}, {64, 47}}) {
            b.box(p[0], 1, p[1], p[0] + 1, 1, p[1] + 1, "rf_crate");
            b.set(p[0], 2, p[1], "rf_crate");
        }
    }

    private void hallLights(Build b, String neon) {
        for (int x = 10; x <= 86; x += 8) for (int z = 22; z <= 58; z += 6) {
            b.set(x, 10, z, "rf_lamp");
            b.set(x, 9, z, "light[level=15]");
        }
        for (int x = 7; x <= 88; x++) {
            b.set(x, 9, 18, neon);
            if (x < 46 || x > 49) b.set(x, 9, 60, neon);
        }
        for (int z = 19; z <= 59; z++) {
            b.set(6, 9, z, neon);
            b.set(89, 9, z, neon);
        }
        for (int i = 0; i < 4; i++) b.set(46 + i, 9, 60, "rf_sign_" + (i + 1));
    }

    /** The office (storey 0) and its upper storey (base 6); the research terminal inside. */
    private void office(Build b, int base) {
        int x1 = 6, x2 = 34, z1 = 72, z2 = 90;
        if (base == 0) {
            // the lab floor: dark tiles, a glowing ring round the research pad, plate walkways to the door
            b.box(x1 + 1, 0, z1 + 1, x2 - 1, 0, z2 - 1, "rf_dark_tile");
            for (int x = x1 + 1; x < x2; x++) for (int z = z1 + 1; z < z2; z++) {
                double d = Math.hypot(x + 0.5 - 19, z + 0.5 - 81);
                if (d > 2.6 && d < 3.5) b.set(x, 0, z, "rf_neon_cyan");
                else if (d >= 3.5 && d < 4.4) b.set(x, 0, z, "rf_plate");
            }
            b.box(23, 0, 80, 33, 0, 81, "rf_plate");
        }
        for (int x = x1; x <= x2; x++) for (int z = z1; z <= z2; z++) {
            boolean edge = x == x1 || x == x2 || z == z1 || z == z2;
            if (!edge) continue;
            boolean corner = (x == x1 || x == x2) && (z == z1 || z == z2) || (z == z1 || z == z2) && x % 7 == 6;
            boolean door = base == 0 && x == x2 && z >= 80 && z <= 81;
            for (int dy = base + 1; dy <= base + 6; dy++) {
                if (door && dy <= base + 3) continue;
                String k = corner ? "rf_beam" : dy == base + 1 || dy == base + 6 ? "rf_concrete" : (dy >= base + 2 && dy <= base + 4) && (x + z) % 3 != 0 ? "rf_window_lit" : "rf_concrete";
                b.set(x, dy, z, k);
            }
        }
        b.box(x1, base + 7, z1, x2, base + 7, z2, "rf_concrete");
        for (int x = x1; x <= x2; x++) {
            b.set(x, base + 7, z1, "rf_wall_dark");
            b.set(x, base + 7, z2, "rf_wall_dark");
        }
        if (base == 0) {
            for (int i = 0; i < 4; i++) b.set(18 + i, 5, z2, "rf_sign_" + (i + 1));
            b.box(x2, 1, 79, x2, 3, 79, "rf_beam").box(x2, 1, 82, x2, 3, 82, "rf_beam").box(x2, 4, 79, x2, 4, 82, "rf_hazard");
            // the server room along the west wall, a big screen in the middle
            for (int z = 74; z <= 88; z++) {
                if (z >= 79 && z <= 82) continue;
                b.box(7, 1, z, 7, 4, z, "rf_server");
            }
            b.box(7, 2, 79, 7, 4, 82, "rf_control");
            b.box(7, 1, 79, 7, 1, 82, "rf_vent");
            // lab benches along the north wall: counters with panels, pipes on the wall behind
            for (int x = 9; x <= 31; x++) {
                if (x >= 17 && x <= 21) continue;
                b.set(x, 1, 74, "rf_concrete");
                b.set(x, 2, 74, x % 3 == 0 ? "rf_control" : "light_gray_carpet");
                b.box(x, 2, 73, x, 4, 73, x % 4 == 0 ? "rf_generator" : "rf_pipes");
                if (x % 3 == 1) b.set(x, 1, 75, "dark_oak_stairs[facing=north]");
            }
            // test chambers along the south wall: glass tubes on plinths (the products inside are models)
            for (int x : new int[]{10, 14, 24, 28}) {
                b.set(x, 1, 88, "rf_plate");
                b.box(x, 2, 88, x, 3, 88, "glass");
                b.set(x, 4, 88, "rf_vent");
                b.set(x, 1, 87, "rf_neon_cyan");
            }
            // ceiling lights
            for (int x = 10; x <= 30; x += 5) for (int z = 76; z <= 86; z += 5) b.set(x, 6, z, "rf_lamp");
        }
        for (int x = 10; x <= 30; x += 6) for (int z = 75; z <= 87; z += 5) b.set(x, base + 5, z, "light[level=14]");
    }

    /** The truck's garage: a roof over the bay (open to the driveway), a workshop wall at the back, lights. */
    private void garage(Build b) {
        b.box(53, 0, 72, 59, 0, 72, "rf_hazard").box(53, 0, 90, 59, 0, 90, "rf_hazard");
        for (int z : new int[]{72, 76, 86, 90}) b.box(53, 1, z, 53, 5, z, "rf_beam");
        b.box(54, 1, 72, 59, 5, 72, "rf_wall_dark");
        b.box(54, 1, 90, 59, 5, 90, "rf_wall_dark");
        b.box(54, 2, 89, 59, 2, 89, "rf_pipes").box(55, 3, 90, 58, 3, 90, "rf_control");
        b.box(53, 6, 72, 59, 6, 90, "rf_roof");
        for (int z = 72; z <= 90; z++) b.set(53, 6, z, "rf_hazard");
        for (int z = 75; z <= 87; z += 6) {
            b.set(56, 6, z, "rf_lamp");
            b.set(56, 5, z, "light[level=15]");
        }
    }

    private void warehouse(Build b) {
        int x1 = 60, x2 = 90, z1 = 72, z2 = 90;
        for (int x = x1; x <= x2; x++) for (int z = z1; z <= z2; z++) {
            boolean edge = x == x1 || x == x2 || z == z1 || z == z2;
            if (!edge) continue;
            boolean corner = (x == x1 || x == x2) && (z == z1 || z == z2) || (z == z1 || z == z2) && x % 6 == 0;
            for (int dy = 1; dy <= 8; dy++) {
                boolean shutter = x == x1 && dy <= 5 && (z >= 75 && z <= 79 || z >= 83 && z <= 87);
                b.set(x, dy, z, corner ? "rf_beam" : shutter ? "rf_shutter" : dy == 8 ? "rf_wall_red" : "rf_wall_dark");
            }
        }
        b.box(x1, 9, z1, x2, 9, z2, "rf_roof");
        for (int z = z1; z <= z2; z++) b.set(x1, 9, z, "rf_wall_red");
        b.box(x1, 6, 74, x1, 6, 80, "rf_hazard").box(x1, 6, 82, x1, 6, 88, "rf_hazard");
        b.box(86, 1, 70, 89, 1, 71, "rf_crate").box(87, 2, 70, 88, 2, 71, "rf_crate");
        // a door between the shutters (from the truck bay), with a frame and a lamp
        b.box(x1, 1, 81, x1, 3, 81, "air");
        b.box(x1, 4, 80, x1, 4, 82, "rf_hazard").set(x1, 1, 80, "rf_beam").set(x1, 2, 80, "rf_beam").set(x1, 3, 80, "rf_beam")
                .set(x1, 1, 82, "rf_beam").set(x1, 2, 82, "rf_beam").set(x1, 3, 82, "rf_beam").set(x1 - 1, 5, 81, "light[level=14]");
        // inside: floor, four rows of racks (the middle aisle from the door stays free), lights
        b.box(x1 + 1, 0, z1 + 1, x2 - 1, 0, z2 - 1, "rf_floor");
        for (int x = x1 + 1; x < x2; x++) b.set(x, 0, 81, "rf_hazard");
        Random r = new Random(11);
        for (int z : new int[]{74, 77, 85, 88}) for (int x = 64; x <= 86; x++) {
            boolean post = (x - 64) % 4 == 0;
            for (int dy = 1; dy <= 6; dy++) {
                if (post) b.set(x, dy, z, "rf_beam");
                else if (dy == 2 || dy == 4) b.set(x, dy, z, "rf_plate");
                else if (dy != 6 && r.nextInt(3) > 0) b.set(x, dy, z, "rf_crate");
            }
        }
        for (int x = 64; x <= 86; x += 7) for (int z : new int[]{75, 81, 86}) b.set(x, 7, z, "light[level=15]");
        for (int x = 64; x <= 86; x += 7) b.set(x, 8, 81, "rf_lamp");
    }

    /** The power plant behind the hall (open to the south): turbines, and chimneys from the second level. */
    private void power(Build b, int level) {
        if (level == 1) {
            b.box(56, 0, 2, 90, 0, 14, "rf_plate");
            for (int x = 56; x <= 90; x++) for (int dy = 1; dy <= 7; dy++)
                b.set(x, dy, 2, dy == 3 || dy == 4 ? (x % 3 == 0 ? "rf_generator" : "rf_pipes") : "rf_concrete");
            for (int z = 3; z <= 14; z++) for (int dy = 1; dy <= 7; dy++) {
                b.set(56, dy, z, z == 14 ? "rf_beam" : "rf_concrete");
                b.set(90, dy, z, z == 14 ? "rf_beam" : "rf_concrete");
            }
            for (int x : new int[]{67, 78}) b.box(x, 1, 14, x, 7, 14, "rf_beam");
            b.box(56, 8, 2, 90, 8, 14, "rf_roof");
            for (int x = 56; x <= 90; x++) b.set(x, 8, 14, "rf_hazard");
            for (int x = 60; x <= 86; x += 8) b.set(x, 6, 8, "light[level=14]");
            // the control room in the west end: desks with panels, a wall of screens, chairs
            b.box(57, 2, 4, 57, 5, 10, "rf_control");
            b.box(59, 1, 11, 59, 1, 13, "rf_concrete").box(59, 2, 11, 59, 2, 13, "rf_control");
            b.box(61, 1, 11, 61, 1, 13, "rf_concrete").box(61, 2, 11, 61, 2, 13, "rf_control");
            for (int z = 11; z <= 13; z++) b.set(60, 1, z, "dark_oak_stairs[facing=west]");
            // pipes from the turbines to the back wall, transformers in the east end
            for (int x : new int[]{62, 73, 84}) b.box(x, 6, 3, x, 6, 7, "rf_pipes");
            b.box(87, 1, 4, 89, 2, 12, "rf_generator").box(87, 3, 4, 89, 3, 12, "rf_vent");
            b.box(86, 0, 3, 86, 0, 13, "rf_hazard");
            // the plant's control station inside the hall, by its north wall: that is where a power cut is fixed
            b.box(46, 1, 19, 50, 2, 19, "rf_generator").box(46, 3, 19, 50, 3, 19, "rf_pipes");
            b.box(45, 0, 20, 51, 0, 21, "rf_hazard");
        } else {
            int cx = level == 2 ? 66 : 77;
            b.box(cx, 9, 3, cx + 1, 20 + level, 4, "rf_concrete");
            for (int dy = 11; dy <= 20 + level; dy += 3) b.box(cx, dy, 3, cx + 1, dy, 4, "rf_curb");
        }
    }

    private void robotDock(Build b) {
        b.box(6, 0, 2, 30, 0, 14, "rf_floor");
        b.box(6, 1, 2, 30, 5, 2, "rf_wall_dark");
        b.box(6, 1, 3, 6, 5, 14, "rf_wall_dark").box(30, 1, 3, 30, 5, 14, "rf_wall_dark");
        b.box(6, 6, 2, 30, 6, 14, "rf_roof");
        for (int x = 6; x <= 30; x++) b.set(x, 6, 14, "rf_hazard");
        for (int x = 9; x <= 24; x += 5) b.set(x, 0, 9, "rf_neon_cyan");
        b.box(10, 3, 2, 26, 3, 2, "rf_neon_cyan");
        for (int x = 10; x <= 26; x += 8) b.set(x, 4, 8, "light[level=13]");
    }

    private void garden(Build b) {
        Random r = new Random(7);
        String[] flowers = {"poppy", "dandelion", "cornflower", "allium", "azure_bluet", "oxeye_daisy", "red_tulip"};
        for (int x = 1; x <= 94; x++) for (int z = 91; z <= 94; z++) {
            if (x >= 39 && x <= 53) continue;
            b.set(x, 0, z, "grass_block");
            if (r.nextInt(3) == 0 && !(x >= 56 && x <= 59)) b.set(x, 1, z, flowers[r.nextInt(flowers.length)]);
        }
        for (int x : new int[]{6, 16, 26, 36, 64, 74, 84}) {
            b.box(x, 1, 92, x, 3, 92, "oak_log[axis=y]");
            for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) b.box(x + dx, 3, 92 + dz, x + dx, 4, 92 + dz, "oak_leaves[persistent=true]");
            b.set(x, 5, 92, "oak_leaves[persistent=true]");
        }
        for (int x : new int[]{11, 31, 69, 79}) b.box(x, 1, 94, x + 1, 1, 94, "spruce_stairs[facing=north]");
    }

    // ---------------------------------------------------------------- models (display entities)

    ItemStack modelItem(String id) {
        ItemStack it = new ItemStack(Material.PAPER);
        var meta = it.getItemMeta();
        meta.setItemModel(new NamespacedKey("rlgmng", id));
        it.setItemMeta(meta);
        return it;
    }

    /** A model standing on {@code bottom} (its base), plot-local x/z, turned to {@code yaw} (0 = front to the south). */
    ItemDisplay model(Site s, String id, double x, double bottom, double z, float yaw, float scale) {
        ItemDisplay d = world.spawn(new Location(world, s.ox() + x, bottom + 0.5 * scale, s.oz() + z, yaw + 180f, 0f), ItemDisplay.class, e -> {
            e.setItemStack(modelItem(id));
            e.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.NONE);
            e.setPersistent(false);
            e.addScoreboardTag(TAG);
            e.addScoreboardTag(s.tag());
            e.setBrightness(new Display.Brightness(15, 15));
            e.setTransformation(new Transformation(new Vector3f(), new AxisAngle4f(), new Vector3f(scale, scale, scale), new AxisAngle4f()));
        });
        s.entities.add(d);
        return d;
    }

    TextDisplay label(Site s, double x, double y, double z, String text, float scale) {
        TextDisplay t = sign(new Location(world, s.ox() + x, y, s.oz() + z), scale, text, 0, s.tag());
        s.entities.add(t);
        return t;
    }

    Interaction hitbox(Site s, double x, double y, double z, float w, float h, String tag) {
        Interaction i = world.spawn(new Location(world, s.ox() + x, y, s.oz() + z), Interaction.class, e -> {
            e.setInteractionWidth(w);
            e.setInteractionHeight(h);
            e.setResponsive(true);
            e.setPersistent(false);
            e.addScoreboardTag(TAG);
            e.addScoreboardTag(s.tag());
            e.addScoreboardTag(tag);
        });
        s.entities.add(i);
        return i;
    }

    private static final float DROPPER_SCALE = 2.2f;

    private void spawnDropper(Site s, int t) {
        ItemDisplay d = model(s, "rf_dropper_" + t, dropperX(t) + 0.5, Y + 2, BELT_Z + 0.5, 0, DROPPER_SCALE);
        d.setInterpolationDuration(3);
        s.droppers.put(t, d);
    }

    private ItemDisplay spawnRobot(Site s, int n) {
        ItemDisplay r = model(s, "rf_robot", 4.5 + 5 * n, Y + 1, 9.5, 0, 1.4f);
        r.setTeleportDuration(4);
        s.robots.add(r);
        return r;
    }

    /** Everything that is not blocks: machines, robots, the truck, labels, pads' icons (only while the owner plays). */
    private void spawnModels(Site s) {
        Profile o = s.owner;
        for (int t = 0; t < TIERS; t++) if (o.bought.contains("d" + t)) spawnDropper(s, t);
        for (int k = 0; k < 4; k++) if (o.bought.contains("u" + k)) spawnUpgrader(s, k);
        model(s, "rf_collector", COLLECT_X + 1.5, Y + 1, BELT_Z + 0.5, 0, 3.0f);
        model(s, "rf_vault", 84.5, Y + 1, 49.0, 0, 2.6f);
        s.vaultLabel = label(s, 84.5, Y + 5.2, 49.0, "", 1.2f);
        for (int n = 1; n <= 4; n++) if (o.bought.contains("robot" + n)) spawnRobot(s, n);
        if (o.bought.contains("truck")) spawnTruck(s);
        for (String id : o.bought) extras(s, id);
        // the guide robot in the plot's colour, by the gate: the tutorial again
        model(s, "rf_robot_c" + s.index, 57.5, Y + 1, 92.5, 90f, 1.9f);
        hitbox(s, 57.5, Y + 1, 92.5, 1.3f, 2.7f, "rf_tutorial");
        label(s, 57.5, Y + 4.3, 92.5, Lang.t(Lang.Language.CS, "rf.tut.npc") + "\n" + Lang.t(Lang.Language.EN, "rf.tut.npc"), 0.8f);
        combat.spawnGate(s);
        // the turbo's button at the head of the belt
        model(s, "rf_turbo", 11.5, Y + 1, 42.0, 0, 1.4f);
        hitbox(s, 11.5, Y + 1, 42.0, 1.5f, 1.7f, "rf_turbo");
        s.turboLabel = label(s, 11.5, Y + 3.2, 42.0, "", 0.8f);
        // the cash machine, facing the driveway
        model(s, "rf_atm", 40.6, Y + 1, 89.0, -90f, 2.0f);
        label(s, 41.4, Y + 4.3, 89.0, Lang.t(Lang.Language.CS, "rf.atm.label") + "\n<gray>" + Lang.t(Lang.Language.EN, "rf.atm.label"), 0.8f);
        // the gate: the owner's name, and the heart visitors like the factory with
        label(s, GATE_X, Y + 9.0, PLOT - 0.5, "<" + color(s) + "><bold>" + o.name + "</bold>\n<gray>⚙ " + Lang.t(Lang.Language.CS, "rf.factory.of") + " / " + Lang.t(Lang.Language.EN, "rf.factory.of")
                + "\n<red>❤ " + o.likes, 1.4f);
        ItemDisplay heart = model(s, "rf_heart", 38.5, Y + 1.2, PLOT + 2.5, 0, 1.6f);
        heart.setGlowing(true);
        heart.setGlowColorOverride(Color.fromRGB(0xFF4060));
        s.spinners.add(heart);
        hitbox(s, 38.5, Y + 1, PLOT + 2.5, 1.6f, 2f, "rf_like");
        label(s, 38.5, Y + 3.4, PLOT + 2.5, Lang.t(Lang.Language.CS, "rf.like.label") + "\n" + Lang.t(Lang.Language.EN, "rf.like.label"), 0.8f);
    }

    private void spawnUpgrader(Site s, int k) {
        model(s, "rf_upg_" + k, upgraderX(k) + 0.5, Y + 2, BELT_Z + 0.5, 0, 2.2f);
    }

    /** The models that belong to one purchase (on joining and right after buying it). */
    private void extras(Site s, String id) {
        switch (id) {
            case "power1" -> model(s, "rf_turbine", 62.5, Y + 1, 8.5, 0, 3.0f);
            case "power2" -> model(s, "rf_turbine", 73.5, Y + 1, 8.5, 0, 3.0f);
            case "power3" -> model(s, "rf_turbine", 84.5, Y + 1, 8.5, 0, 3.0f);
            case "parking" -> {
                String[] c = {"red", "blue", "white", "red", "blue"};
                for (int i = 0; i < 5; i++) model(s, "rf_car_" + c[i], 9.5 + 6 * i, Y + 1, 66.5, 180f, 2.2f);
            }
            case "security" -> {
                model(s, "rf_camera", 8.5, Y + 7.5, 19.5, 135f, 0.9f);
                model(s, "rf_camera", 87.5, Y + 7.5, 59.5, -45f, 0.9f);
            }
            case "helipad" -> model(s, "rf_heli", 20.5, Y + 14, 81.5, 30f, 2.4f);
            case "wire", "edoor", "traps" -> combat.spawn(s, id);
            case "turret", "turret2", "guards" -> turrets.spawn(s, id);
            case "hq" -> label(s, 29.5, Y + 50.5, 81.5, "<red><bold>REDLINE HQ", 4f);
            case "rocket" -> {
                s.rocket = model(s, "rf_rocket", 75.5, Y + 11, 81.5, 0, 6f);
                s.rocket.setTeleportDuration(59);
                s.rocketAt = System.currentTimeMillis() + 10 * 60_000;
            }
            case "ailab" -> {
                ItemDisplay core = model(s, "rf_prod_9", 48.5, Y + 13, 39.5, 0, 6f);
                core.setGlowing(true);
                core.setGlowColorOverride(Color.fromRGB(0x35D6E6));
                s.spinners.add(core);
            }
            case "truck" -> {
                model(s, "rf_tires", 58.5, Y + 1, 88.5, 0, 1f);
                model(s, "rf_tires", 57.5, Y + 1, 88.5, 0, 1f);
                model(s, "rf_pump", 54.0, Y + 1, 74.0, 0, 1.4f);
            }
            case "warehouse" -> {
                s.forklift = model(s, "rf_forklift", 63.5, Y + 1, 81.5, -90f, 1.5f);
                s.forklift.setTeleportDuration(4);
            }
            case "billboard" -> billboard(s);
            case "office" -> {
                s.labels.put("research", label(s, RESEARCH_PAD[0] + 1, Y + 5.4, RESEARCH_PAD[1] + 1,
                        Lang.t(Lang.Language.CS, "rf.research.pad") + "\n<gray>" + Lang.t(Lang.Language.EN, "rf.research.pad"), 0.9f));
                // the hologram over the pad and the samples in the test chambers
                ItemDisplay holo = model(s, "rf_prod_9", RESEARCH_PAD[0] + 1, Y + 2.6, RESEARCH_PAD[1] + 1, 0, 1.6f);
                holo.setGlowing(true);
                holo.setGlowColorOverride(Color.fromRGB(0x35D6E6));
                s.spinners.add(holo);
                int[] xs = {10, 14, 24, 28};
                for (int i = 0; i < xs.length; i++) s.spinners.add(model(s, "rf_prod_" + (5 + i), xs[i] + 0.5, Y + 2.2, 88.5, 0, 0.6f));
            }
            default -> {}
        }
    }

    /** The owner's name in big letters in front of the billboard. */
    private void billboard(Site s) {
        String top = s.owner.billboard == null ? "<red><bold>REDLINE</bold> <white>FACTORY" : "<white><bold>" + s.owner.billboard;
        s.billboardLabel = label(s, 47.5, Y + 16.2, 59.6, top + "\n<" + color(s) + "><bold>" + s.owner.name, 3.6f);
        s.billboardLabel.setBackgroundColor(Color.fromARGB(0, 0, 0, 0));
    }

    /** The billboard's text changed (customisation). */
    void billboardChanged(Player p) {
        Site s = sites.get(p.getUniqueId());
        if (s == null || !s.active || !s.has("billboard")) return;
        if (s.billboardLabel != null) s.billboardLabel.remove();
        billboard(s);
    }

    /** The facade or the neon changed: the hall (and what lies on it) is placed again. */
    void repaint(Player p, String what) {
        Site s = sites.get(p.getUniqueId());
        if (s == null || !s.active || !s.built) return;
        Build b = build(s);
        if (what.equals("facade") && s.has("hall_walls")) {
            hallWalls(b, s.owner.facade);
            if (s.has("hall_lights")) hallLights(b, s.owner.neon);
            if (s.has("edoor")) structure(s, items.get("edoor"), b);
        }
        if (what.equals("neon")) {
            if (s.has("hall_lights")) hallLights(b, s.owner.neon);
            if (s.has("billboard")) structure(s, items.get("billboard"), b);
        }
        b.place();
    }

    // ---------------------------------------------------------------- prestige buildings

    /** Redline HQ: a glass tower on the office's east half (x 25-33, z 74-88) up to dy 44, a neon crown, the sign. */
    private void hq(Build b) {
        int x1 = 25, x2 = 33, z1 = 74, z2 = 88, top = 44;
        for (int dy = 14; dy <= top; dy++) for (int x = x1; x <= x2; x++) for (int z = z1; z <= z2; z++) {
            boolean edge = x == x1 || x == x2 || z == z1 || z == z2;
            boolean corner = (x == x1 || x == x2) && (z == z1 || z == z2);
            if (!edge) {
                if ((dy - 14) % 5 == 0) b.set(x, dy, z, "rf_concrete");
                continue;
            }
            b.set(x, dy, z, corner ? "rf_beam" : (dy - 14) % 5 == 0 ? "rf_wall_dark" : (dy + x + z) % 3 == 0 ? "rf_window_lit" : "rf_glass_tower");
        }
        b.box(x1, top + 1, z1, x2, top + 1, z2, "rf_wall_dark");
        for (int x = x1; x <= x2; x++) {
            b.set(x, top + 1, z1, "rf_neon_red");
            b.set(x, top + 1, z2, "rf_neon_red");
        }
        for (int z = z1; z <= z2; z++) {
            b.set(x1, top + 1, z, "rf_neon_red");
            b.set(x2, top + 1, z, "rf_neon_red");
        }
        for (int i = 0; i < 4; i++) b.set(27 + i, top - 2, z2, "rf_sign_" + (i + 1));
        b.box(29, top + 2, 81, 29, top + 9, 81, "rf_beam");
        b.set(29, top + 10, 81, "rf_neon_red");
        for (int dy = 16; dy < top; dy += 5) b.set(29, dy, 81, "light[level=15]");
    }

    /** The rocket pad on the warehouse's roof: a platform, the launch tower, lights. */
    private void rocketPad(Build b) {
        b.box(70, 10, 76, 80, 10, 86, "rf_plate");
        for (int x = 70; x <= 80; x++) for (int z : new int[]{76, 86}) b.set(x, 10, z, "rf_hazard");
        for (int z = 77; z <= 85; z++) for (int x : new int[]{70, 80}) b.set(x, 10, z, "rf_hazard");
        b.box(72, 11, 78, 72, 26, 78, "rf_beam").box(72, 11, 84, 72, 26, 84, "rf_beam");
        for (int dy = 13; dy <= 25; dy += 4) b.box(72, dy, 79, 72, dy, 83, "rf_beam");
        b.box(73, 18, 81, 74, 18, 81, "rf_beam").box(73, 24, 81, 74, 24, 81, "rf_beam");
        b.set(72, 27, 78, "rf_neon_red").set(72, 27, 84, "rf_neon_red");
        b.set(75, 12, 81, "light[level=15]");
    }

    /** The AI lab on the hall's roof: a glass hall with a beam frame and a cyan crown (the core inside is a model). */
    private void aiLab(Build b) {
        int x1 = 38, x2 = 58, z1 = 30, z2 = 48;
        for (int dy = 11; dy <= 20; dy++) for (int x = x1; x <= x2; x++) for (int z = z1; z <= z2; z++) {
            boolean edge = x == x1 || x == x2 || z == z1 || z == z2;
            boolean floor = dy == 11, roof = dy == 20;
            boolean corner = (x == x1 || x == x2) && (z == z1 || z == z2) || edge && (x - x1) % 5 == 0 && (z == z1 || z == z2) || edge && (z - z1) % 6 == 0 && (x == x1 || x == x2);
            if (floor) b.set(x, dy, z, edge ? "rf_hazard" : "rf_dark_tile");
            else if (roof) b.set(x, dy, z, edge ? "rf_neon_cyan" : "rf_skylight");
            else if (edge) b.set(x, dy, z, corner ? "rf_beam" : "glass");
            else b.set(x, dy, z, "air");
        }
        for (int x = x1 + 3; x <= x2 - 3; x += 6) for (int z = z1 + 3; z <= z2 - 3; z += 6) b.set(x, 18, z, "light[level=15]");
        for (int x = 44; x <= 52; x++) for (int z = 35; z <= 43; z++) if (Math.hypot(x - 48, z - 39) < 4.5) b.set(x, 11, z, "rf_neon_cyan");
    }


    /** The plot's colour as a MiniMessage colour ("#e0262b"). */
    static String color(Site s) {
        return String.format("#%06x", FactoryArt.PLOT_RGB[s.index % FactoryArt.PLOT_RGB.length]);
    }

    /** Which district (factory server) a place is in. */
    static int districtOf(Location l) {
        return Math.max(0, (int) Math.floor((l.getX() + DISTRICT / 2.0) / DISTRICT));
    }

    private void spawnTruck(Site s) {
        logistics.spawnTruck(s);
    }

    // ---------------------------------------------------------------- pads

    boolean available(Profile o, Item it) {
        if (o.bought.contains(it.id()) || o.rebirths < it.rebirths()) return false;
        for (String n : it.needs()) if (!o.bought.contains(n)) return false;
        return true;
    }

    /** Everything that can be bought at this many rebirths. */
    boolean everything(Profile o) {
        for (Item it : items.values()) if (it.rebirths() <= o.rebirths && !o.bought.contains(it.id())) return false;
        return true;
    }

    private void showPad(Site s, Item it, Player p) {
        boolean can = s.owner.cash >= it.price();
        Build b = build(s).box(it.px(), 0, it.pz(), it.px() + 1, 0, it.pz() + 1, can ? "rf_pad_buy" : "rf_pad_locked");
        b.place();
        s.padAffordable.put(it.id(), can);
        TextDisplay l = label(s, it.px() + 1, Y + 3.1, it.pz() + 1, padText(s, it, p), 0.9f);
        s.labels.put(it.id(), l);
        ItemDisplay icon = model(s, it.icon(), it.px() + 1, Y + 1.5, it.pz() + 1, 0, it.icon().startsWith("rf_ic_") ? 0.9f : it.icon().equals("rf_truck") ? 0.3f : 0.5f);
        if (it.icon().startsWith("rf_ic_")) icon.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.FIXED);
        icon.setInterpolationDuration(20);
        s.icons.put(it.id(), icon);
        s.spinners.add(icon);
        highlight(s, it.id(), it.px() + 1, it.pz() + 1, can);
    }

    /** What you can afford: a green arrow bobbing over the pad and the icon glowing green. */
    void highlight(Site s, String id, double x, double z, boolean can) {
        ItemDisplay icon = s.icons.get(id);
        if (icon != null && icon.isValid()) {
            icon.setGlowing(can);
            icon.setGlowColorOverride(Color.fromRGB(0x5CFF7A));
        }
        ItemDisplay arrow = s.arrows.remove(id);
        if (arrow != null) arrow.remove();
        if (!can) return;
        ItemDisplay a = model(s, "rf_arrow", x, Y + 4.1, z, 0, 0.8f);
        a.setTeleportDuration(10);
        a.setGlowing(true);
        a.setGlowColorOverride(Color.fromRGB(0x5CFF7A));
        s.arrows.put(id, a);
    }

    private void hidePad(Site s, Item it) {
        Build b = build(s);
        for (int x = it.px(); x <= it.px() + 1; x++) for (int z = it.pz(); z <= it.pz() + 1; z++) b.set(x, 0, z, groundAt(s, x, z));
        b.place();
        TextDisplay l = s.labels.remove(it.id());
        if (l != null) l.remove();
        ItemDisplay i = s.icons.remove(it.id());
        if (i != null) {
            i.remove();
            s.spinners.remove(i);
        }
        ItemDisplay a = s.arrows.remove(it.id());
        if (a != null) a.remove();
        s.padAffordable.remove(it.id());
    }

    /** The ground a pad lies on, once it is gone. */
    private String groundAt(Site s, int x, int z) {
        return ground(s, x, z);
    }

    String padText(Site s, Item it, Player p) {
        String price = it.price() == 0 ? Lang.t(p, "rf.free.price") : (s.owner.cash >= it.price() ? "<green>" : "<red>") + money(it.price());
        String what = Lang.t(p, "rf.i." + it.id());
        String bonus = switch (it.kind()) {
            case DROPPER -> Lang.t(p, "rf.pad.dropper", Lang.t(p, "rf.p." + PRODUCTS[it.arg()]), money(VALUE[it.arg()] * valueMult(s.owner)));
            case UPGRADER -> Lang.t(p, "rf.pad.upgrader", UPG[it.arg()]);
            case BELT -> Lang.t(p, "rf.pad.belt");
            case ROBOT -> Lang.t(p, "rf.pad.robot", Math.round(ROBOT_SPEED * 100));
            case TRUCK -> Lang.t(p, it.arg() == 0 ? "rf.pad.truck" : "rf.pad.truck." + it.arg());
            case SECURITY -> Lang.t(p, "rf.pad.security");
            case DEFENSE -> Lang.t(p, "rf.pad.defense." + it.arg());
            case BUILD -> it.rebirths() > 0 ? Lang.t(p, "rf.pad." + it.id()) : Lang.t(p, "rf.pad.build", Math.round(BUILD_BONUS * 100));
        };
        return "<white><bold>" + what + "</bold>\n" + price + "\n<gray>" + bonus;
    }

    private void showRebirth(Site s, Player p) {
        int x = REBIRTH_PAD[0], z = REBIRTH_PAD[1];
        build(s).box(x, 0, z, x + 1, 0, z + 1, "rf_pad_rebirth").place();
        s.labels.put("rebirth", label(s, x + 1, Y + 3.1, z + 1, rebirthText(s, p), 1f));
        ItemDisplay icon = model(s, "rf_ic_rebirth", x + 1, Y + 1.5, z + 1, 0, 1f);
        icon.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.FIXED);
        icon.setInterpolationDuration(20);
        s.icons.put("rebirth", icon);
        s.spinners.add(icon);
        s.padAffordable.put("rebirth", s.owner.cash >= rebirthPrice(s.owner));
        highlight(s, "rebirth", x + 1, z + 1, s.owner.cash >= rebirthPrice(s.owner));
    }

    String rebirthText(Site s, Player p) {
        return Lang.t(p, "rf.rebirth.pad", (s.owner.cash >= rebirthPrice(s.owner) ? "<green>" : "<red>") + money(rebirthPrice(s.owner)), rebirthCoins(s.owner), tokensFor(s.owner));
    }

    static long rebirthPrice(Profile o) {
        return nice(BASE * Math.pow(GROWTH, 9.4) * (o.rebirths + 1));
    }

    static long rebirthCoins(Profile o) {
        return 300L + 150L * Math.min(o.rebirths, 10);
    }

    static int tokensFor(Profile o) {
        return (o.rebirths + 1) % 5 == 0 ? 2 : 1;
    }

    // ---------------------------------------------------------------- the economy

    double valueMult(Profile o) {
        double m = (1 + 0.5 * o.rebirths) * (1 + 0.08 * o.level("value")) * (1 + 0.10 * o.perk("investor"));
        long builds = o.bought.stream().filter(b -> items.containsKey(b) && items.get(b).kind() == Kind.BUILD).count();
        if (o.bought.contains("solar") && weather != null && (weather.night() || weather.raining())) builds--;
        m *= 1 + BUILD_BONUS * builds + 0.01 * Math.min(20, o.likesNow());
        if (weather != null && weather.night()) m *= 1.25;
        if (o.bought.contains("hq")) m *= 1.25;
        if (o.bought.contains("ailab")) m *= 1.5;
        if (gangs != null) m *= gangs.incomeMult(o.id);
        return m;
    }

    /** Ticks between two drops of one dropper. */
    int interval(Profile o) {
        int belt = o.bought.contains("belt4") ? 4 : o.bought.contains("belt3") ? 3 : o.bought.contains("belt2") ? 2 : 1;
        double base = new int[]{0, 30, 22, 16, 11}[belt];
        long robots = o.bought.stream().filter(b -> b.startsWith("robot") && !b.equals("robot_dock")).count();
        double f = (1 - 0.06 * o.level("speed")) * (1 - 0.05 * o.perk("overclock")) / (1 + (ROBOT_SPEED + 0.02 * o.level("robots")) * robots);
        return Math.max(4, (int) Math.round(base * f));
    }

    double beltSpeed(Profile o) {
        int belt = o.bought.contains("belt4") ? 4 : o.bought.contains("belt3") ? 3 : o.bought.contains("belt2") ? 2 : 1;
        return new double[]{0, 4, 5.5, 7, 9}[belt];
    }

    double upgMult(Profile o) {
        double m = 1;
        for (int k = 0; k < 4; k++) if (o.bought.contains("u" + k)) m *= UPG[k];
        return m;
    }

    /** Income per second right now (sidebar, offline earnings, rewards). */
    double income(Profile o) {
        double per = 0;
        for (int t = 0; t < TIERS; t++) if (o.bought.contains("d" + t)) per += VALUE[t];
        double crit = 0.03 * o.level("crit") + 0.02 * o.perk("golden");
        return per * valueMult(o) * upgMult(o) * (1 + crit * 4) * 20.0 / interval(o);
    }

    void earn(Profile o, double amount) {
        o.lifetime += amount;
        o.run += amount;
        dirty = true;
    }

    // ---------------------------------------------------------------- joining and leaving

    public void enter(Player p) {
        if (plugin.busy(p) || !plugin.lobby().isLobby(p.getWorld())) {
            Lang.msg(p, "ttt.lobbyfirst");
            return;
        }
        plugin.leaveQueues(p);
        plugin.cosmetics().stopMorph(p);
        Profile o = profile(p.getUniqueId());
        o.name = Disguise.shown(p);
        boolean fresh = o.bought.isEmpty() && o.lifetime == 0;
        Site s = sites.get(p.getUniqueId());
        if (s == null) s = claim(p, o);
        Site site = s;
        p.teleport(gate(s));
        p.getInventory().clear();
        p.getInventory().setItem(0, Items.tag(PackIcons.model(Items.make(Material.PAPER, Lang.t(p, "rf.item.tablet"), Lang.lines(p, "rf.item.tablet.lore")), "rf_ic_tablet"), "rf_tablet"));
        p.getInventory().setItem(8, Items.tag(Items.make(Material.OAK_DOOR, Lang.t(p, "rf.item.leave")), "rf_leave"));
        p.setGameMode(GameMode.ADVENTURE);
        combat.equip(p);
        site.lastMove = System.currentTimeMillis();
        story.daily(p);
        story.enter(p);
        Bukkit.getScheduler().runTaskLater(plugin, () -> { if (p.isOnline() && isTycoon(p.getWorld())) drone.spawn(p); }, 40L);
        offline(p, o);
        menus.questsFor(o);
        if (o.prize > 0) Bukkit.getScheduler().runTaskLater(plugin, () -> { if (p.isOnline() && isTycoon(p.getWorld())) prize(p, o); }, 200L);
        p.showTitle(Title.title(Text.mm("<gradient:#ff3b3b:#ffb03b>" + PackIcons.title("REDLINE FACTORY")), Text.mm(Lang.t(p, fresh ? "rf.welcome.new" : "rf.welcome")),
                Title.Times.times(Duration.ofMillis(300), Duration.ofSeconds(3), Duration.ofMillis(700))));
        Lang.msg(p, fresh ? "rf.intro" : "rf.back", money(o.cash), o.rebirths);
        p.playSound(p.getLocation(), Sound.BLOCK_BEACON_ACTIVATE, 0.6f, 1.4f);
        // the first visit: the cinematic tutorial, once the factory stands
        if (fresh && !o.tutorial) Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (p.isOnline() && isTycoon(p.getWorld())) tutorial.start(p);
        }, 80L);
    }

    Location gate(Site s) {
        return new Location(world, s.ox() + GATE_X, Y + 1, s.oz() + PLOT - 3.5, 180f, 0f);
    }

    /** Quick travel from the tablet: not out of a fight, not with money on your back, not while the town hunts you. */
    boolean mayTravel(Player p) {
        Profile o = profile(p.getUniqueId());
        String no = o.carried >= 1 ? "rf.travel.money" : police.wanted(o) ? "rf.travel.wanted" : combat.fighting(p) || p.isDead() ? "rf.travel.fight" : null;
        if (no == null) {
            cars.park(p);
            return true;
        }
        Lang.msg(p, no);
        Sfx.play(p, Sfx.ERROR, 0.5f, 1f);
        return false;
    }

    /** A free plot for the player (their last one if it is free), built from their progress. */
    private Site claim(Player p, Profile o) {
        int d = -1, i = -1;
        if (o.slot >= 0 && o.slot / PER_DISTRICT < districts.size() && districts.get(o.slot / PER_DISTRICT)[o.slot % PER_DISTRICT] == null) {
            d = o.slot / PER_DISTRICT;
            i = o.slot % PER_DISTRICT;
        }
        for (int dd = 0; dd < districts.size() && d < 0; dd++)
            for (int ii = 0; ii < PER_DISTRICT; ii++) if (districts.get(dd)[ii] == null) {
                d = dd;
                i = ii;
                break;
            }
        if (d < 0) {
            // every plot is taken: a new district next to the others
            districts.add(new Site[PER_DISTRICT]);
            d = districts.size() - 1;
            i = 0;
            buildDistrict(d);
            // something to stand on until the streets are built
            Build floor = new Build(d * DISTRICT, 0);
            floor.box(PX[0] + GATE_X - 4, 0, PZ[0] + PLOT - 8, PX[0] + GATE_X + 5, 0, PZ[0] + PLOT + 4, "rf_asphalt");
            for (int n = 0; n < floor.at.size(); n++) floor.put(n);
        }
        wake(d);
        Site s = new Site(d, i);
        s.owner = o;
        o.slot = d * PER_DISTRICT + i;
        districts.get(d)[i] = s;
        sites.put(o.id, s);
        for (Entity e : world.getEntities()) if (e.getScoreboardTags().contains(s.tag() + "_free")) e.remove();
        Lang.msg(p, "rf.building");
        clearAbove(s);
        Build b = build(s);
        base(s, b);
        atm(b);
        for (String id : o.bought) {
            Item it = items.get(id);
            if (it != null) structure(s, it, b);
        }
        b.place();
        work.add(() -> {
            if (s.gone) return;
            s.built = true;
            s.active = true;
            Player owner = Bukkit.getPlayer(o.id);
            if (owner == null || !isTycoon(owner.getWorld())) return;
            spawnModels(s);
            for (Item it : items.values()) if (available(o, it)) showPad(s, it, owner);
            if (everything(o)) showRebirth(s, owner);
            if (o.bought.contains("office")) build(s).box(RESEARCH_PAD[0], 0, RESEARCH_PAD[1], RESEARCH_PAD[0] + 1, 0, RESEARCH_PAD[1] + 1, "rf_pad_research").place();
            build(s).box(COLLECT_PAD[0], 0, COLLECT_PAD[1], COLLECT_PAD[0] + 1, 0, COLLECT_PAD[1] + 1, "rf_pad_collect").place();
            s.nextEvent = System.currentTimeMillis() + events.delay(o);
        });
        dirty = true;
        return s;
    }

    /** The owner left: everything that moves goes, the plot is free again. */
    private void release(Site s) {
        s.gone = true;
        s.owner.lastSeen = System.currentTimeMillis();
        logistics.despawnTruck(s);
        s.active = false;
        events.endAll(s);
        for (Entity e : s.entities) e.remove();
        for (Entity e : world.getEntities()) if (e.getScoreboardTags().contains(s.tag())) e.remove();
        s.entities.clear();
        s.products.clear();
        sites.remove(s.owner.id);
        districts.get(s.district)[s.index] = null;
        freePlot(s);
        int d = s.district, i = s.index;
        work.add(() -> {
            if (districts.get(d)[i] == null) freeSign(d, i);
        });
        dirty = true;
    }

    /** The most the factory makes while its owner is away, in seconds of its income. */
    static long offlineCap(Profile o) {
        return 1800 + 720L * o.level("offline");
    }

    /** While you're away the factory keeps running at half speed (research: more), for up to 8 hours (research: more). */
    private void offline(Player p, Profile o) {
        if (o.lastSeen <= 0) return;
        long secs = Math.min((8 + 2L * o.level("offline")) * 3600, (System.currentTimeMillis() - o.lastSeen) / 1000);
        o.lastSeen = 0;
        // at most half an hour of full income (research: up to an hour and a half): worth coming back to, never better than playing
        double earned = Math.min(income(o) * offlineCap(o), income(o) * secs * (0.5 + 0.1 * o.level("offline")));
        if (earned < 1 || secs < 60) return;
        o.vault += earned;
        earn(o, earned);
        Lang.msg(p, "rf.offline", money(earned), (secs / 3600) + "h " + (secs % 3600 / 60) + "m");
    }

    /** Every 10 active minutes: real server coins (up to the daily limit). */
    private void playReward() {
        for (Site s : sites.values()) {
            if (!s.active || System.currentTimeMillis() - s.lastMove > AFK_MS) continue;
            Player p = Bukkit.getPlayer(s.owner.id);
            if (p == null || !isTycoon(p.getWorld())) continue;
            s.playSeconds += 60;
            if (s.playSeconds < 600) continue;
            s.playSeconds = 0;
            long coins = plugin.dailyAllowance(p, "tycoon", Vip.cap(p, 300), 20 + 5L * Math.min(s.owner.rebirths, 6));
            if (coins > 0) plugin.gameCoins(p, coins, Lang.t(p, "rf.reason.play"));
        }
    }

    public void leave(Player p) {
        plugin.lobby().sendToLobby(p, true);
    }

    @EventHandler
    public void onWorldChange(PlayerChangedWorldEvent e) {
        if (!e.getFrom().equals(world)) return;
        leftWorld(e.getPlayer());
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        if (isTycoon(e.getPlayer().getWorld())) leftWorld(e.getPlayer());
    }

    private void leftWorld(Player p) {
        Site s = sites.get(p.getUniqueId());
        if (s != null) release(s);
        Sfx.stopMusic(p, Sfx.F_MUSIC);
        BossBar bar = cashBars.remove(p.getUniqueId());
        if (bar != null) p.hideBossBar(bar);
        events.hideBars(p);
        combat.left(p);
        police.left(p);
        visiting.remove(p.getUniqueId());
        if (dirty) save();
    }

    // ---------------------------------------------------------------- the factory running

    /** Every 2 ticks: droppers drop, products ride the belt, pass upgraders, reach the collector. */
    private void tick() {
        for (Site s : sites.values()) {
            if (!s.active || !s.built) continue;
            Profile o = s.owner;
            boolean afk = System.currentTimeMillis() - s.lastMove > AFK_MS;
            if (!afk && !s.outage) {
                int interval = turbo(s) ? Math.max(3, interval(o) / 2) : interval(o);
                for (int t = 0; t < TIERS; t++) {
                    if (!o.bought.contains("d" + t)) continue;
                    s.timers[t] -= 2;
                    if (s.timers[t] > 0) continue;
                    s.timers[t] = interval + rnd.nextInt(3);
                    drop(s, t);
                }
            }
            double step = beltSpeed(o) / 10.0 * (turbo(s) ? 1.5 : 1);
            Iterator<Product> it = s.products.iterator();
            while (it.hasNext()) {
                Product pr = it.next();
                double nx = pr.x + step;
                if (s.jamX > 0 && pr.x < s.jamX && nx >= s.jamX - 0.6) nx = Math.max(pr.x, s.jamX - 0.6 - 0.45 * countBefore(s, pr));
                for (int k = 0; k < 4; k++) {
                    double ux = upgraderX(k) + 0.5;
                    if (pr.x < ux && nx >= ux && o.bought.contains("u" + k)) upgrade(s, pr, k);
                }
                if (nx >= COLLECT_X + 0.3) {
                    pr.d.remove();
                    it.remove();
                    collected(s, pr);
                    continue;
                }
                if (nx != pr.x) {
                    pr.x = nx;
                    pr.d.teleport(new Location(world, s.ox() + nx, Y + 2.22, s.oz() + BELT_Z + 0.5));
                }
            }
        }
    }

    // ---------------------------------------------------------------- the turbo

    static final long TURBO_MS = 30_000, TURBO_GAP = 4 * 60_000;

    boolean turbo(Site s) {
        return s.turboUntil > System.currentTimeMillis();
    }

    /** The red button at the head of the belt (or the tablet's): half a minute at double speed, then it has to cool down. */
    void startTurbo(Player p, Site s) {
        long now = System.currentTimeMillis();
        if (!s.active || now < s.turboReady) {
            p.sendActionBar(Text.mm(Lang.t(p, "rf.turbo.wait", Text.mmss((int) Math.max(0, (s.turboReady - now) / 1000)))));
            Sfx.play(p, Sfx.ERROR, 0.5f, 1f);
            return;
        }
        if (s.owner.bought.isEmpty()) {
            p.sendActionBar(Text.mm(Lang.t(p, "rf.turbo.nothing")));
            return;
        }
        s.turboUntil = now + TURBO_MS;
        s.turboReady = now + TURBO_GAP;
        s.owner.add("turbos", 1);
        p.showTitle(Title.title(Text.mm(Lang.t(p, "rf.turbo.title")), Text.mm(Lang.t(p, "rf.turbo.sub", TURBO_MS / 1000)),
                Title.Times.times(Duration.ofMillis(100), Duration.ofMillis(1600), Duration.ofMillis(300))));
        p.playSound(p.getLocation(), Sound.BLOCK_BEACON_ACTIVATE, 1f, 1.8f);
        p.playSound(p.getLocation(), Sound.ITEM_FIRECHARGE_USE, 0.7f, 1.2f);
        turboSign(s, p);
        menus.checkAchievements(p, s.owner);
    }

    private void turboSign(Site s, Player p) {
        if (s.turboLabel == null || !s.turboLabel.isValid()) return;
        long now = System.currentTimeMillis();
        s.turboLabel.text(Text.mm(turbo(s) ? Lang.t(p, "rf.turbo.on", (s.turboUntil - now) / 1000 + 1)
                : now < s.turboReady ? Lang.t(p, "rf.turbo.cooling", Text.mmss((int) ((s.turboReady - now) / 1000))) : Lang.t(p, "rf.turbo.ready")));
        if (turbo(s)) for (int x = BELT_X0; x < BELT_X1; x += 6)
            world.spawnParticle(Particle.FLAME, s.ox() + x + rnd.nextDouble() * 6, Y + 2.1, s.oz() + BELT_Z + (rnd.nextBoolean() ? -0.6 : 1.6), 2, 0.1, 0.05, 0.05, 0.01);
    }

    private int countBefore(Site s, Product pr) {
        int n = 0;
        for (Product o : s.products) if (o != pr && o.x > pr.x && o.x < s.jamX) n++;
        return n;
    }

    private void drop(Site s, int t) {
        Profile o = s.owner;
        if (s.products.size() >= 120) {
            Product old = s.products.removeFirst();
            old.d.remove();
            collected(s, old);
        }
        double crit = 0.03 * o.level("crit") + 0.02 * o.perk("golden");
        boolean golden = events.golden(s.district) || rnd.nextDouble() < crit;
        double value = VALUE[t] * valueMult(o) * (golden ? (events.golden(s.district) ? 3 : 5) : 1);
        double x = dropperX(t) + 0.5;
        ItemDisplay d = world.spawn(new Location(world, s.ox() + x, Y + 2.85, s.oz() + BELT_Z + 0.5), ItemDisplay.class, e -> {
            e.setItemStack(modelItem("rf_prod_" + t));
            e.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.NONE);
            e.setPersistent(false);
            e.addScoreboardTag(TAG);
            e.addScoreboardTag(s.tag());
            e.setBrightness(new Display.Brightness(15, 15));
            e.setTeleportDuration(2);
            e.setTransformation(new Transformation(new Vector3f(), new AxisAngle4f((float) (rnd.nextDouble() * Math.PI * 2), 0, 1, 0), new Vector3f(0.42f, 0.42f, 0.42f), new AxisAngle4f()));
            if (golden) {
                e.setGlowing(true);
                e.setGlowColorOverride(Color.fromRGB(0xFFC830));
            }
        });
        s.products.add(new Product(d, t, value, x, golden));
        ItemDisplay body = s.droppers.get(t);
        if (body != null && body.isValid()) {
            float sc = DROPPER_SCALE;
            body.setInterpolationDelay(0);
            body.setTransformation(new Transformation(new Vector3f(0, -0.06f, 0), new AxisAngle4f(), new Vector3f(sc * 1.04f, sc * 0.94f, sc * 1.04f), new AxisAngle4f()));
            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                if (!body.isValid()) return;
                body.setInterpolationDelay(0);
                body.setTransformation(new Transformation(new Vector3f(), new AxisAngle4f(), new Vector3f(sc, sc, sc), new AxisAngle4f()));
            }, 3L);
        }
        Player p = Bukkit.getPlayer(o.id);
        Location at = d.getLocation();
        if (p != null && p.getLocation().distanceSquared(at) < 400 && rnd.nextInt(6) == 0) {
            p.playSound(at, "rlgmng:" + Sfx.F_PRESS, org.bukkit.SoundCategory.BLOCKS, 0.12f, 1.1f + t * 0.05f);
        }
        if (golden) world.spawnParticle(Particle.WAX_ON, at, 4, 0.15, 0.15, 0.15, 0);
        o.add("products", 1);
        if (!week.equals(o.week)) {
            o.week = week;
            o.weekMade = 0;
        }
        o.weekMade++;
        if (golden) {
            o.add("golden", 1);
            menus.progress(o, "golden", 1);
        }
        menus.progress(o, "produce", 1);
    }

    private void upgrade(Site s, Product pr, int k) {
        pr.value *= UPG[k];
        Location at = new Location(world, s.ox() + upgraderX(k) + 0.5, Y + 2.4, s.oz() + BELT_Z + 0.5);
        Color c = Color.fromRGB(FactoryArt.UPG[k]);
        world.spawnParticle(Particle.DUST, at, 6, 0.2, 0.25, 0.2, 0, new Particle.DustOptions(c, 0.9f));
        if (k == 0 && rnd.nextInt(3) == 0) world.spawnParticle(Particle.FLAME, at, 2, 0.1, 0.1, 0.1, 0.01);
        if (k == 2) world.spawnParticle(Particle.ELECTRIC_SPARK, at, 3, 0.1, 0.1, 0.1, 0.05);
        long now = System.currentTimeMillis();
        Player p = Bukkit.getPlayer(s.owner.id);
        if (p != null && now - s.lastSound > 180 && p.getLocation().distanceSquared(at) < 600) {
            s.lastSound = now;
            Sound snd = switch (k) {
                case 0 -> Sound.BLOCK_FIRE_EXTINGUISH;
                case 1 -> Sound.BLOCK_GRINDSTONE_USE;
                case 2 -> Sound.BLOCK_BEACON_POWER_SELECT;
                default -> Sound.BLOCK_NOTE_BLOCK_BIT;
            };
            p.playSound(at, snd, k == 2 ? 0.08f : 0.15f, k == 3 ? 1.8f : 1.5f);
        }
    }

    private void collected(Site s, Product pr) {
        s.owner.vault += pr.value;
        earn(s.owner, pr.value);
        s.popup += pr.value;
        events.delivered(s, pr);
    }

    /** Every tick: the belt's things wobble, icons turn, robots walk, the truck drives. */
    private void animate() {
        tickNo++;
        for (Site s : sites.values()) {
            if (!s.active) continue;
            if (tickNo % 20 == 0) for (ItemDisplay d : s.spinners) {
                if (!d.isValid()) continue;
                Transformation t = d.getTransformation();
                float angle = (float) ((tickNo / 20 % 4) * Math.PI / 2 + Math.PI / 2);
                d.setInterpolationDelay(0);
                d.setInterpolationDuration(20);
                d.setTransformation(new Transformation(t.getTranslation(), new AxisAngle4f(angle, 0, 1, 0), t.getScale(), new AxisAngle4f()));
            }
            if (tickNo % 10 == 0) for (ItemDisplay a : s.arrows.values()) {
                if (!a.isValid()) continue;
                Location l = a.getLocation();
                // the arrow stands at Y + 4.5 (its centre): up and down by half a block
                a.teleport(new Location(world, l.getX(), Y + 4.5 + ((tickNo / 10) % 2 == 0 ? 0.45 : 0), l.getZ(), l.getYaw(), 0));
            }
            if (tickNo % 4 == 0) walkRobots(s);
            // the forklift drives up and down the warehouse's aisle, turning at the ends
            if (s.forklift != null && s.forklift.isValid() && tickNo % 4 == 0) {
                double p = (tickNo / 4 % 120) / 120.0, f = p < 0.5 ? p * 2 : 2 - p * 2;
                double x = 63.5 + f * 23;
                s.forklift.teleport(new Location(world, s.ox() + x, Y + 1 + 0.75, s.oz() + 81.5, (p < 0.5 ? -90f : 90f) + 180f, 0));
            }
            if (tickNo % 40 == 0 && s.has("power1"))
                world.spawnParticle(Particle.ELECTRIC_SPARK, s.ox() + 88, Y + 3.5, s.oz() + 4 + rnd.nextInt(9), 4, 0.4, 0.4, 0.2, 0.05);
        }
    }

    /** The robots walk a loop round the inside of the hall, one after another. */
    private void walkRobots(Site s) {
        double[][] loop = {{9.5, 22.0}, {87.0, 22.0}, {87.0, 56.0}, {9.5, 56.0}};
        double len = 0;
        double[] seg = new double[4];
        for (int i = 0; i < 4; i++) {
            double[] a = loop[i], b = loop[(i + 1) % 4];
            seg[i] = Math.abs(b[0] - a[0]) + Math.abs(b[1] - a[1]);
            len += seg[i];
        }
        boolean walls = s.has("hall_walls");
        for (int n = 0; n < s.robots.size(); n++) {
            ItemDisplay r = s.robots.get(n);
            if (!r.isValid()) continue;
            if (!walls) continue;
            double pos = ((tickNo / 4) * 0.2 + n * len / Math.max(1, s.robots.size())) % len;
            int i = 0;
            while (pos > seg[i]) {
                pos -= seg[i];
                i = (i + 1) % 4;
            }
            double[] a = loop[i], b = loop[(i + 1) % 4];
            double f = pos / seg[i];
            double x = a[0] + (b[0] - a[0]) * f, z = a[1] + (b[1] - a[1]) * f;
            float yaw = (float) Math.toDegrees(Math.atan2(-(b[0] - a[0]), b[1] - a[1]));
            double bob = Math.abs(Math.sin(tickNo * 0.4 + n)) * 0.06;
            r.teleport(new Location(world, s.ox() + x, Y + 1 + 0.7 + bob, s.oz() + z, yaw + 180f, 0));
        }
    }

    /** Every second: labels, cash bars, pads turning green when affordable, money popups, events. */
    private void second() {
        // full hunger but no saturation: health comes back slowly, the fights are fair
        for (Player p : world.getPlayers()) {
            if (p.getFoodLevel() < 20) p.setFoodLevel(20);
            if (p.getSaturation() > 0) p.setSaturation(0);
            if (p.hasPotionEffect(org.bukkit.potion.PotionEffectType.SATURATION)) p.removePotionEffect(org.bukkit.potion.PotionEffectType.SATURATION);
        }
        cashBars.entrySet().removeIf(e -> {
            Player p = Bukkit.getPlayer(e.getKey());
            if (p != null && isTycoon(p.getWorld())) return false;
            if (p != null) p.hideBossBar(e.getValue());
            return true;
        });
        sleepers();
        for (Site s : new ArrayList<>(sites.values())) {
            if (!s.active || !s.built) continue;
            Player p = Bukkit.getPlayer(s.owner.id);
            if (p == null) continue;
            Profile o = s.owner;
            standing(p, s);
            guide.second(p, s);
            turboSign(s, p);
            cashBar(s, p);
            if (s.vaultLabel != null && s.vaultLabel.isValid())
                s.vaultLabel.text(Text.mm(Lang.t(p, o.bought.contains("truck") ? "rf.vault.auto" : "rf.vault", money(o.vault))
                        + (o.bought.contains("security") ? "\n" + Lang.t(p, "rf.vault.secure") : "")));
            for (Map.Entry<String, TextDisplay> e : s.labels.entrySet()) {
                Item it = items.get(e.getKey());
                if (it != null) {
                    e.getValue().text(Text.mm(padText(s, it, p)));
                    boolean can = o.cash >= it.price();
                    if (!Boolean.valueOf(can).equals(s.padAffordable.get(it.id()))) {
                        s.padAffordable.put(it.id(), can);
                        build(s).box(it.px(), 0, it.pz(), it.px() + 1, 0, it.pz() + 1, can ? "rf_pad_buy" : "rf_pad_locked").place();
                        highlight(s, it.id(), it.px() + 1, it.pz() + 1, can);
                        if (can) p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_CHIME, 0.4f, 1.8f);
                    }
                } else if (e.getKey().equals("rebirth")) {
                    e.getValue().text(Text.mm(rebirthText(s, p)));
                    boolean can = o.cash >= rebirthPrice(o);
                    if (!Boolean.valueOf(can).equals(s.padAffordable.get("rebirth"))) {
                        s.padAffordable.put("rebirth", can);
                        highlight(s, "rebirth", REBIRTH_PAD[0] + 1, REBIRTH_PAD[1] + 1, can);
                    }
                }
            }
            if (s.popup >= 1) {
                popup(s, s.popup);
                s.popup = 0;
            }
            shieldSign(s);
            ownerOnly(s, p);
            events.second(s, p);
            if (s.rocket != null && s.rocket.isValid() && System.currentTimeMillis() >= s.rocketAt && System.currentTimeMillis() - s.lastMove < AFK_MS) launch(s, p);
        }
        events.districtSecond();
        // the factory music (about a minute, again and again) and the hall's hum for whoever is in a hall
        if (tickNo % 1200 < 20) for (Player p : world.getPlayers()) if (!tutorial.playing(p)) Sfx.music(p, Sfx.F_MUSIC, 0.35f);
        if (tickNo % 900 < 20) for (Player p : world.getPlayers()) {
            Site s = siteAt(p.getLocation());
            if (s != null && s.has("hall_walls") && hall(p.getLocation().getBlockX() - s.ox(), p.getLocation().getBlockZ() - s.oz()))
                p.playSound(p, "rlgmng:" + Sfx.F_HUM, org.bukkit.SoundCategory.AMBIENT, 0.12f, 1f);
        }
    }

    /** Waiting on a pad: it is bought the moment there is enough money, without stepping off and on again. */
    private void standing(Player p, Site s) {
        if (tutorial.playing(p) || p.getGameMode() == GameMode.SPECTATOR || siteAt(p.getLocation()) != s || p.getLocation().getBlockY() != Y + 1) return;
        int x = p.getLocation().getBlockX() - s.ox(), z = p.getLocation().getBlockZ() - s.oz();
        for (Item it : items.values()) {
            if (x < it.px() || x > it.px() + 1 || z < it.pz() || z > it.pz() + 1 || !available(s.owner, it)) continue;
            if (s.owner.cash >= it.price()) buy(p, s, it);
            return;
        }
    }

    /** A newcomer's factory: a sign with the time left in front of the gate; nobody else may come in or raid it. */
    private void shieldSign(Site s) {
        if (s.owner.protect <= 0) {
            if (s.shield != null) s.shield.remove();
            s.shield = null;
            return;
        }
        String text = Lang.t(Lang.Language.CS, "rf.protect.sign", Text.mmss(s.owner.protect)) + "\n" + Lang.t(Lang.Language.EN, "rf.protect.sign", Text.mmss(s.owner.protect));
        if (s.shield == null || !s.shield.isValid()) s.shield = label(s, GATE_X, Y + 5.2, PLOT + 2.5, text, 1.6f);
        else s.shield.text(Text.mm(text));
        if (tickNo % 40 < 20) for (int x = -4; x <= 4; x += 2)
            world.spawnParticle(Particle.DUST, s.ox() + GATE_X + x + 0.5, Y + 1.5, s.oz() + PLOT + 0.5, 3, 0.3, 0.6, 0.1, 0, new Particle.DustOptions(Color.fromRGB(0x5CFF7A), 1.2f));
    }

    /** What the owner can buy (the labels, icons and arrows over the pads) is for their eyes only. */
    private void ownerOnly(Site s, Player owner) {
        List<Entity> pads = new ArrayList<>(s.labels.values());
        pads.addAll(s.icons.values());
        if (s.turboLabel != null) pads.add(s.turboLabel);
        pads.addAll(s.arrows.values());
        for (Entity e : pads) {
            if (!e.isValid()) continue;
            if (e.isVisibleByDefault()) e.setVisibleByDefault(false);
            if (!owner.canSee(e)) owner.showEntity(plugin, e);
        }
    }

    /** The export rocket: a countdown, it goes up in fire and smoke, the export pays 2 minutes of income into the vault. */
    private void launch(Site s, Player p) {
        s.rocketAt = System.currentTimeMillis() + 10 * 60_000;
        Location pad = new Location(world, s.ox() + 75.5, Y + 11, s.oz() + 81.5);
        TextDisplay count = label(s, 75.5, Y + 32, 81.5, "", 2.5f);
        for (int i = 5; i >= 0; i--) {
            int n = i;
            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                if (!s.active) return;
                count.text(Text.mm(n > 0 ? "<red><bold>" + n : "<gold><bold>🚀 START!"));
                if (p.isOnline()) p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_PLING, 0.8f, n > 0 ? 1f : 2f);
                world.spawnParticle(Particle.CLOUD, pad, 30, 2, 0.3, 2, 0.05);
            }, (5 - i) * 20L);
        }
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            count.remove();
            if (!s.active || s.rocket == null || !s.rocket.isValid()) return;
            s.rocket.teleport(pad.clone().add(0, 3 + 90, 0));
            world.playSound(pad, Sound.ENTITY_FIREWORK_ROCKET_LAUNCH, 3f, 0.5f);
            world.playSound(pad, Sound.ENTITY_GENERIC_EXPLODE, 1.5f, 0.6f);
            for (int t = 0; t < 60; t += 3) {
                int k = t;
                Bukkit.getScheduler().runTaskLater(plugin, () -> {
                    Location l = pad.clone().add(0, 1.5 * k, 0);
                    world.spawnParticle(Particle.FLAME, l, 25, 0.5, 1, 0.5, 0.08);
                    world.spawnParticle(Particle.LARGE_SMOKE, l, 12, 0.8, 1, 0.8, 0.03);
                }, k);
            }
            double reward = income(s.owner) * 120;
            s.owner.vault += reward;
            earn(s.owner, reward);
            s.owner.add("rockets", 1);
            if (p.isOnline()) {
                p.showTitle(Title.title(Text.mm(Lang.t(p, "rf.rocket.title")), Text.mm(Lang.t(p, "rf.rocket.sub", money(reward))),
                        Title.Times.times(Duration.ofMillis(200), Duration.ofSeconds(3), Duration.ofMillis(500))));
            }
            // a new rocket on the pad after a while
            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                if (s.rocket == null || !s.rocket.isValid()) return;
                s.rocket.setTeleportDuration(0);
                s.rocket.teleport(pad.clone().add(0, 3, 0));
                Bukkit.getScheduler().runTaskLater(plugin, () -> { if (s.rocket.isValid()) s.rocket.setTeleportDuration(59); }, 2L);
            }, 30 * 20L);
        }, 120L);
    }

    /** "+$123" rising from the collector. */
    private void popup(Site s, double amount) {
        Location at = new Location(world, s.ox() + COLLECT_X + 1.5, Y + 5.0, s.oz() + BELT_Z + 0.5);
        TextDisplay t = world.spawn(at, TextDisplay.class, d -> {
            d.text(Text.mm("<green><bold>+" + money(amount)));
            d.setBillboard(Display.Billboard.CENTER);
            d.setShadowed(true);
            d.setBackgroundColor(Color.fromARGB(0, 0, 0, 0));
            d.setPersistent(false);
            d.addScoreboardTag(TAG);
            d.addScoreboardTag(s.tag());
            d.setTeleportDuration(18);
        });
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (t.isValid()) t.teleport(at.clone().add(0, 1.4, 0));
        }, 1L);
        Bukkit.getScheduler().runTaskLater(plugin, t::remove, 20L);
    }

    private void cashBar(Site s, Player p) {
        BossBar bar = cashBars.computeIfAbsent(p.getUniqueId(), k -> BossBar.bossBar(Component.empty(), 0f, BossBar.Color.YELLOW, BossBar.Overlay.PROGRESS));
        Profile o = s.owner;
        Item next = null;
        for (Item it : items.values()) if (available(o, it) && it.price() > 0 && (next == null || it.price() < next.price())) next = it;
        long price = next == null ? rebirthPrice(o) : next.price();
        String what = next == null ? Lang.t(p, "rf.bar.rebirth") : Lang.t(p, "rf.i." + next.id());
        bar.name(Text.mm(Lang.t(p, "rf.bar", PackIcons.CASH, money(o.cash), what, money(price), money(income(o)))));
        bar.progress((float) Math.max(0, Math.min(1, o.cash / Math.max(1.0, price))));
        bar.color(o.cash >= price ? BossBar.Color.GREEN : BossBar.Color.YELLOW);
        p.showBossBar(bar);
    }

    // ---------------------------------------------------------------- walking onto things

    @EventHandler
    public void onMove(PlayerMoveEvent e) {
        if (!e.hasChangedBlock() || !isTycoon(e.getTo().getWorld())) return;
        Player p = e.getPlayer();
        Location to = e.getTo();
        if (tutorial.playing(p)) return;
        Site mine = sites.get(p.getUniqueId());
        if (mine != null) mine.lastMove = System.currentTimeMillis();
        if (to.getY() < Y - 10) {
            p.teleport(mine != null ? gate(mine) : spawn(0));
            return;
        }
        Site here = siteAt(to);
        if (here != null && here != mine && here.owner.protect > 0 && !gangs.ally(here.owner.id, p.getUniqueId())
                && (p.getGameMode() == GameMode.SURVIVAL || p.getGameMode() == GameMode.ADVENTURE)) {
            // a newcomer's factory: back out onto the street
            p.teleport(new Location(world, here.ox() + GATE_X + 0.5, Y + 1, here.oz() + PLOT + 3.5, 0f, 0f));
            p.sendActionBar(Text.mm(Lang.t(p, "rf.protect.noenter", Text.mmss(here.owner.protect))));
            return;
        }
        visit(p, here != null ? here : siteAt(to.clone().add(0, 0, -4)));
        if (here == null || !here.built || to.getBlockY() != Y + 1) return;
        int x = to.getBlockX() - here.ox(), z = to.getBlockZ() - here.oz();
        boolean owner = here == mine;
        if ((x == COLLECT_PAD[0] || x == COLLECT_PAD[0] + 1) && (z == COLLECT_PAD[1] || z == COLLECT_PAD[1] + 1)) {
            if (owner) collect(p, here);
            else combat.startRaid(p, here);
            return;
        }
        if (!owner) return;
        Profile o = here.owner;
        if (o.bought.contains("office") && (x == RESEARCH_PAD[0] || x == RESEARCH_PAD[0] + 1) && (z == RESEARCH_PAD[1] || z == RESEARCH_PAD[1] + 1)) {
            menus.research(p);
            return;
        }
        if ((x == ATM_PAD[0] || x == ATM_PAD[0] + 1) && (z == ATM_PAD[1] || z == ATM_PAD[1] + 1)) {
            logistics.atm(p);
            return;
        }
        if (everything(o) && (x == REBIRTH_PAD[0] || x == REBIRTH_PAD[0] + 1) && (z == REBIRTH_PAD[1] || z == REBIRTH_PAD[1] + 1)) {
            rebirth(p, here);
            return;
        }
        for (Item it : items.values()) {
            if (x < it.px() || x > it.px() + 1 || z < it.pz() || z > it.pz() + 1 || !available(o, it)) continue;
            buy(p, here, it);
            return;
        }
    }

    Site siteAt(Location l) {
        for (Site s : sites.values()) {
            int x = l.getBlockX() - s.ox(), z = l.getBlockZ() - s.oz();
            if (x >= 0 && x < PLOT && z >= 0 && z < PLOT) return s;
        }
        return null;
    }

    private void visit(Player p, Site here) {
        String now = here == null || here.owner.id.equals(p.getUniqueId()) ? null : here.tag();
        String before = visiting.get(p.getUniqueId());
        if (java.util.Objects.equals(now, before)) return;
        if (now == null) {
            visiting.remove(p.getUniqueId());
            return;
        }
        visiting.put(p.getUniqueId(), now);
        p.showTitle(Title.title(Component.empty(), Text.mm(Lang.t(p, "rf.visit.title", here.owner.name, here.owner.rebirths)),
                Title.Times.times(Duration.ofMillis(200), Duration.ofMillis(1500), Duration.ofMillis(300))));
        Profile me = profile(p.getUniqueId());
        menus.progress(me, "visit", 1);
        me.add("visits", 1);
        Player o = Bukkit.getPlayer(here.owner.id);
        if (o != null) Lang.msg(o, "rf.visit.owner", Disguise.shown(p));
    }

    private void collect(Player p, Site s) {
        double got = s.owner.vault;
        if (got < 1) return;
        logistics.collect(p, s);
        world.spawnParticle(Particle.WAX_ON, p.getLocation().add(0, 1, 0), 20, .4, .6, .4, 0);
        // a few bills fly from the vault to you
        for (int i = 0; i < Math.min(6, 1 + (int) Math.log10(got + 1)); i++) {
            int n = i;
            Bukkit.getScheduler().runTaskLater(plugin, () -> flyCash(s, p), n * 2L);
        }
    }

    private void flyCash(Site s, Player p) {
        Location from = new Location(world, s.ox() + 84.5, Y + 2.5, s.oz() + 50.8);
        ItemDisplay d = world.spawn(from, ItemDisplay.class, e -> {
            e.setItemStack(modelItem("rf_cash"));
            e.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.NONE);
            e.setPersistent(false);
            e.addScoreboardTag(TAG);
            e.addScoreboardTag(s.tag());
            e.setTeleportDuration(8);
            e.setBrightness(new Display.Brightness(15, 15));
            e.setTransformation(new Transformation(new Vector3f(), new AxisAngle4f(), new Vector3f(0.5f, 0.5f, 0.5f), new AxisAngle4f()));
        });
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (d.isValid() && p.isOnline()) d.teleport(p.getLocation().add(0, 1.2, 0));
        }, 1L);
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            d.remove();
            if (p.isOnline()) p.playSound(p.getLocation(), Sound.ITEM_BUNDLE_INSERT, 0.5f, 1.4f);
        }, 10L);
    }

    /** A visitor on someone's gold pad: 10 % of their vault (at most 2 minutes of their income), unless they have security. */
    /** After a raid (stolen or its 3 minutes are up): 10 minutes before this thief, or anyone on this victim, can raid again. */
    void raidCooldown(UUID thief, UUID victim) {
        long until = System.currentTimeMillis() + RAID_COOLDOWN;
        thiefCooldown.put(thief, until);
        victimCooldown.put(victim, until);
    }

    static final long RAID_WINDOW = 3 * 60_000L, RAID_COOLDOWN = 10 * 60_000L;

    /** May this player raid that factory now (cooldowns, something in the vault)? Says why not. */
    boolean canRob(Player thief, Site s) {
        Profile victim = s.owner;
        long now = System.currentTimeMillis();
        if (Bukkit.getPlayer(victim.id) == null) return false;
        if (gangs.ally(victim.id, thief.getUniqueId())) {
            thief.sendActionBar(Text.mm(Lang.t(thief, "rf.rob.ally")));
            return false;
        }
        if (thiefCooldown.getOrDefault(thief.getUniqueId(), 0L) > now || victimCooldown.getOrDefault(victim.id, 0L) > now) {
            thief.sendActionBar(Text.mm(Lang.t(thief, "rf.rob.cooldown")));
            return false;
        }
        if (victim.vault < Math.max(50, income(victim) * 30)) {
            thief.sendActionBar(Text.mm(Lang.t(thief, "rf.rob.empty")));
            return false;
        }
        return true;
    }

    /** A successful raid: a share of the vault (at most {@code maxSeconds} of the victim's income). */
    void steal(Player thief, Site s, double share, int maxSeconds) {
        Profile victim = s.owner;
        Player owner = Bukkit.getPlayer(victim.id);
        long now = System.currentTimeMillis();
        double stolen = Math.min(victim.vault * share, Math.max(50, income(victim) * maxSeconds));
        if (stolen < 1) return;
        victim.vault -= stolen;
        Profile me = profile(thief.getUniqueId());
        me.carried += stolen;
        me.hot += stolen;
        me.hotFrom = victim.id;
        me.add("raids", 1);
        police.crime(thief, stolen);
        gangs.raid(thief, victim.id);
        me.add("stolen", (long) stolen);
        menus.achievement(thief, me, "thief");
        raidCooldown(thief.getUniqueId(), victim.id);
        dirty = true;
        thief.showTitle(Title.title(Text.mm(Lang.t(thief, "rf.rob.title")), Text.mm(Lang.t(thief, "rf.rob.sub", money(stolen), victim.name)),
                Title.Times.times(Duration.ofMillis(100), Duration.ofSeconds(2), Duration.ofMillis(300))));
        thief.playSound(thief.getLocation(), Sound.ENTITY_ITEM_PICKUP, 1f, 0.6f);
        Sfx.play(thief, Sfx.TYCOON_CASH);
        if (owner == null) return;
        owner.showTitle(Title.title(Text.mm(Lang.t(owner, "rf.robbed.title")), Text.mm(Lang.t(owner, "rf.robbed.sub", Disguise.shown(thief), money(stolen))),
                Title.Times.times(Duration.ofMillis(100), Duration.ofSeconds(3), Duration.ofMillis(300))));
        for (int i = 0; i < 4; i++) {
            int n = i;
            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                if (owner.isOnline()) owner.playSound(owner.getLocation(), Sound.BLOCK_NOTE_BLOCK_PLING, 1f, n % 2 == 0 ? 1.6f : 1.2f);
            }, n * 5L);
        }
    }

    void buy(Player p, Site s, Item it) {
        Profile o = s.owner;
        if (o.cash < it.price()) {
            p.sendActionBar(Text.mm(Lang.t(p, "rf.needcash", money(it.price() - o.cash))));
            Sfx.play(p, Sfx.ERROR, 0.5f, 1f);
            return;
        }
        o.cash -= it.price();
        o.bought.add(it.id());
        dirty = true;
        hidePad(s, it);
        Build b = build(s);
        structure(s, it, b);
        Runnable after = () -> afterBuy(p, s, it);
        if (b.at.isEmpty()) {
            after.run();
            p.playSound(p.getLocation(), Sound.BLOCK_ANVIL_USE, 0.5f, 1.5f);
        } else b.animate(s, p, after);
        Sfx.play(p, Sfx.LEVELUP, 0.6f, 1.6f);
        Lang.msg(p, "rf.bought", Lang.t(p, "rf.i." + it.id()));
        menus.progress(o, "buy", 1);
        menus.checkAchievements(p, o);
        for (Item next : items.values()) if (!s.labels.containsKey(next.id()) && available(o, next)) showPad(s, next, p);
        if (everything(o) && !s.labels.containsKey("rebirth")) {
            showRebirth(s, p);
            Lang.msg(p, "rf.rebirth.ready");
        }
    }

    /** What appears once a purchase is built: its machine, robot, truck... */
    private void afterBuy(Player p, Site s, Item it) {
        if (!s.active) return;
        switch (it.kind()) {
            case DROPPER -> {
                spawnDropper(s, it.arg());
                world.spawnParticle(Particle.FIREWORK, new Location(world, s.ox() + dropperX(it.arg()) + 0.5, Y + 4, s.oz() + BELT_Z + 0.5), 30, 0.6, 0.8, 0.6, 0.08);
            }
            case UPGRADER -> spawnUpgrader(s, it.arg());
            case ROBOT -> {
                spawnRobot(s, it.arg());
                p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_BIT, 0.8f, 1.6f);
            }
            case TRUCK -> {
                spawnTruck(s);
                if (it.arg() == 0) extras(s, "truck");
                p.playSound(p.getLocation(), Sound.BLOCK_IRON_DOOR_CLOSE, 0.5f, 0.8f);
            }
            default -> {
                extras(s, it.id());
                if (it.id().equals("office")) {
                    build(s).box(RESEARCH_PAD[0], 0, RESEARCH_PAD[1], RESEARCH_PAD[0] + 1, 0, RESEARCH_PAD[1] + 1, "rf_pad_research").place();
                    Lang.msg(p, "rf.research.unlocked");
                }
            }
        }
    }

    void rebirth(Player p, Site s) {
        Profile o = s.owner;
        long price = rebirthPrice(o);
        if (o.cash < price) {
            p.sendActionBar(Text.mm(Lang.t(p, "rf.needcash", money(price - o.cash))));
            return;
        }
        long coins = rebirthCoins(o);
        int tokens = tokensFor(o);
        o.rebirths++;
        o.tokens += tokens;
        o.cash = 5000.0 * o.perk("head_start") * Math.max(1, o.perk("head_start"));
        o.vault = 0;
        o.run = 0;
        o.bought.clear();
        o.research.clear();
        if (o.perk("auto_truck") > 0) {
            o.bought.add("warehouse");
            o.bought.add("truck");
        }
        dirty = true;
        save();
        plugin.addCoins(p, coins, Lang.t(p, "rf.reason.rebirth"));
        p.showTitle(Title.title(Text.mm("<light_purple><bold>REBIRTH " + o.rebirths), Text.mm(Lang.t(p, "rf.rebirth.sub", (int) ((1 + 0.5 * o.rebirths) * 100), tokens)),
                Title.Times.times(Duration.ofMillis(300), Duration.ofSeconds(3), Duration.ofMillis(700))));
        Sfx.play(p, Sfx.ACHIEVEMENT, 1f, 1f);
        Sfx.play(p, Sfx.CASINO_FANFARE);
        world.spawnParticle(Particle.REVERSE_PORTAL, p.getLocation().add(0, 1, 0), 200, 1, 1.5, 1, 0.2);
        for (Player other : plugin.gameLobby().around(p)) Lang.msg(other, "rf.rebirth.broadcast", Disguise.shown(p), o.rebirths);
        menus.checkAchievements(p, o);
        // the plot starts over (releasing it puts a truck's load back in the vault - so empty it after)
        release(s);
        o.vault = 0;
        o.carried = 0;
        o.hot = 0;
        o.hotFrom = null;
        logistics.forget(o.id);
        // everything bought starts over too: weapons, armour, cars, the drone, the factory's look
        // (what stays: rebirths with their multiplier, perk tokens, achievements, the story, the gang)
        o.gear.clear();
        o.drone = 0;
        drone.remove(p);
        o.facade = "rf_wall_red";
        o.floor = "rf_epoxy";
        o.neon = "rf_neon_red";
        o.billboard = null;
        combat.equip(p);
        dirty = true;
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (!p.isOnline() || !isTycoon(p.getWorld())) return;
            Site again = claim(p, o);
            p.teleport(gate(again));
        }, 40L);
    }

    // ---------------------------------------------------------------- clicking things (likes, events)

    /** Players we gave the double jump (in the factories, where cars may not go). */
    private final Set<UUID> leapers = new HashSet<>();

    @EventHandler
    public void onLeapMove(PlayerMoveEvent e) {
        Player p = e.getPlayer();
        if (!isTycoon(p.getWorld())) return;
        boolean can = (p.getGameMode() == GameMode.SURVIVAL || p.getGameMode() == GameMode.ADVENTURE) && !cars.driving(p) && !tutorial.playing(p)
                && siteAt(e.getTo()) != null;
        if (can && !p.getAllowFlight() && ((Entity) p).isOnGround()) {
            p.setAllowFlight(true);
            leapers.add(p.getUniqueId());
        } else if (!can && leapers.remove(p.getUniqueId())) {
            p.setFlying(false);
            p.setAllowFlight(false);
        }
    }

    /** Double jump in a factory: a leap forward and up. */
    @EventHandler
    public void onLeap(org.bukkit.event.player.PlayerToggleFlightEvent e) {
        Player p = e.getPlayer();
        if (!leapers.contains(p.getUniqueId()) || !isTycoon(p.getWorld())) return;
        e.setCancelled(true);
        p.setFlying(false);
        p.setAllowFlight(false);
        p.setVelocity(p.getLocation().getDirection().setY(0).multiply(0.6).setY(0.8));
        p.setFallDistance(0);
        p.playSound(p.getLocation(), Sound.ENTITY_BAT_TAKEOFF, 0.6f, 1.4f);
        world.spawnParticle(Particle.CLOUD, p.getLocation(), 10, 0.3, 0.1, 0.3, 0.02);
    }

    @EventHandler
    public void onLeapWorld(PlayerChangedWorldEvent e) {
        if (leapers.remove(e.getPlayer().getUniqueId()) && e.getPlayer().getGameMode() != GameMode.CREATIVE) {
            e.getPlayer().setFlying(false);
            e.getPlayer().setAllowFlight(false);
        }
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onUse(PlayerInteractEvent e) {
        Player p = e.getPlayer();
        if (!isTycoon(p.getWorld())) return;
        if (p.getGameMode() != GameMode.CREATIVE) e.setCancelled(true);
        String tag = Items.tag(e.getItem());
        // guns fire with the left button (all damage is the left button)
        if (e.getAction().isLeftClick()) {
            if (tag != null && tag.startsWith("rf_gun:")) combat.shoot(p, tag.substring(7));
            return;
        }
        if (!e.getAction().isRightClick()) return;
        if ("rf_leave".equals(tag)) leave(p);
        else if ("rf_tablet".equals(tag)) menus.tablet(p);
        else if ("rf_carkey".equals(tag)) cars.key(p);
    }

    @EventHandler
    public void onEntity(PlayerInteractEntityEvent e) {
        if (!isTycoon(e.getPlayer().getWorld())) return;
        e.setCancelled(true);
        if (e.getHand() != org.bukkit.inventory.EquipmentSlot.HAND) return;
        // the right button never hurts anything (meteor, generator, jam: the left button)
        Set<String> t = e.getRightClicked().getScoreboardTags();
        if (t.contains("rf_meteor") || t.contains("rf_fix") || t.contains("rf_jam")) {
            e.getPlayer().sendActionBar(Text.mm(Lang.t(e.getPlayer(), "rf.hit.left")));
            return;
        }
        clicked(e.getPlayer(), e.getRightClicked());
    }

    @EventHandler
    public void onAttack(PrePlayerAttackEntityEvent e) {
        if (!isTycoon(e.getPlayer().getWorld())) return;
        String held = Items.tag(e.getPlayer().getInventory().getItemInMainHand());
        if (held != null && held.startsWith("rf_gun:")) {
            // a gun shoots instead of hitting with the butt
            e.setCancelled(true);
            combat.shoot(e.getPlayer(), held.substring(7));
            return;
        }
        if (e.getAttacked() instanceof Player) return;
        e.setCancelled(true);
        if (hitThing(e.getPlayer(), e.getAttacked(), combat.meleeDamage(e.getPlayer()))) return;
        clicked(e.getPlayer(), e.getAttacked());
    }

    /** A hit on something that can be wrecked: a truck, a turret or guard drone, a police car. */
    boolean hitThing(Player p, Entity en, double damage) {
        return logistics.hitTruck(p, en, damage) || turrets.hit(p, en, damage) || police.hit(p, en, damage);
    }

    private final Map<UUID, Long> clickGap = new HashMap<>();

    private void clicked(Player p, Entity en) {
        long now = System.currentTimeMillis();
        if (now - clickGap.getOrDefault(p.getUniqueId(), 0L) < 150) return;
        clickGap.put(p.getUniqueId(), now);
        Set<String> tags = en.getScoreboardTags();
        if (tags.contains("rf_door_panel") || tags.contains("rf_gate_panel")) {
            for (Site x : sites.values()) if (tags.contains(x.tag())) {
                if (tags.contains("rf_door_panel")) combat.panel(p, x);
                else combat.gatePanel(p, x);
            }
            return;
        }
        if (tags.contains("rf_tutorial")) {
            tutorial.start(p);
            return;
        }
        if (tags.contains("rf_turbo")) {
            Site mine = sites.get(p.getUniqueId());
            if (mine != null && tags.contains(mine.tag())) startTurbo(p, mine);
            return;
        }
        if (tags.contains("rf_like")) {
            Site s = null;
            for (Site x : sites.values()) if (tags.contains(x.tag())) s = x;
            if (s != null) like(p, s);
            return;
        }
        if (logistics.clicked(p, en)) return;
        events.clicked(p, en);
    }

    private void like(Player p, Site s) {
        Profile o = s.owner, me = profile(p.getUniqueId());
        String today = LocalDate.now().toString();
        if (!today.equals(me.likeDay)) {
            me.likeDay = today;
            me.liked.clear();
        }
        if (o.id.equals(p.getUniqueId())) {
            Lang.msg(p, "rf.like.self");
            return;
        }
        if (!me.liked.add(o.id.toString())) {
            Lang.msg(p, "rf.like.already");
            return;
        }
        if (!today.equals(o.gotDay)) {
            o.gotDay = today;
            o.likesToday = 0;
        }
        o.likes++;
        o.likesToday++;
        me.add("likesGiven", 1);
        dirty = true;
        menus.progress(me, "like", 1);
        Lang.msg(p, "rf.like.done", o.name);
        Sfx.play(p, Sfx.COIN, 0.8f, 1.8f);
        world.spawnParticle(Particle.HEART, new Location(world, s.ox() + 38.5, Y + 2, s.oz() + PLOT + 2.5), 8, 0.5, 0.4, 0.5, 0);
        Player owner = Bukkit.getPlayer(o.id);
        if (owner != null) {
            Lang.msg(owner, "rf.like.got", Disguise.shown(p), o.likesToday);
            owner.playSound(owner.getLocation(), Sound.BLOCK_NOTE_BLOCK_CHIME, 0.8f, 1.6f);
            menus.checkAchievements(owner, o);
        }
    }

    // ---------------------------------------------------------------- the leaderboard and the sidebar

    public void top(Player p) {
        menus.top(p);
    }

    public List<String> board(Player p) {
        List<String> l = new ArrayList<>();
        Site s = sites.get(p.getUniqueId());
        Profile o = profiles.get(p.getUniqueId());
        if (o == null) return l;
        l.add(Lang.t(p, "rf.sb.cash", money(o.cash)));
        l.add(Lang.t(p, "rf.sb.income", money(income(o))));
        l.add(Lang.t(p, "rf.sb.vault", money(o.vault)));
        l.add(Lang.t(p, "rf.sb.progress", o.bought.size(), items.size()));
        l.add(Lang.t(p, "rf.sb.rebirths", o.rebirths, (int) ((1 + 0.5 * o.rebirths) * 100)));
        if (o.likesNow() > 0) l.add(Lang.t(p, "rf.sb.likes", o.likesNow()));
        l.addAll(logistics.board(p, o));
        l.addAll(police.board(p, o));
        l.addAll(gangs.board(p));
        String chapter = story.line(p, o);
        if (chapter != null) l.add(chapter);
        String sky = weather.line(p);
        if (sky != null) l.add(sky);
        String ev = s == null ? null : events.line(s, p);
        if (ev != null) l.add(ev);
        if (s != null && System.currentTimeMillis() - s.lastMove > AFK_MS) l.add(Lang.t(p, "rf.sb.afk"));
        return l;
    }

    // ---------------------------------------------------------------- rules

    @EventHandler
    public void onBreak(BlockBreakEvent e) {
        if (isTycoon(e.getBlock().getWorld()) && e.getPlayer().getGameMode() != GameMode.CREATIVE) e.setCancelled(true);
    }

    @EventHandler
    public void onPlace(BlockPlaceEvent e) {
        if (isTycoon(e.getBlock().getWorld()) && e.getPlayer().getGameMode() != GameMode.CREATIVE) e.setCancelled(true);
    }

    @EventHandler
    public void onInvClick(org.bukkit.event.inventory.InventoryClickEvent e) {
        if (e.getWhoClicked() instanceof Player p && isTycoon(p.getWorld()) && p.getGameMode() != GameMode.CREATIVE
                && e.getClickedInventory() == p.getInventory()) e.setCancelled(true);
    }

    @EventHandler
    public void onSwap(org.bukkit.event.player.PlayerSwapHandItemsEvent e) {
        if (isTycoon(e.getPlayer().getWorld()) && e.getPlayer().getGameMode() != GameMode.CREATIVE) e.setCancelled(true);
    }

    @EventHandler
    public void onDrop(PlayerDropItemEvent e) {
        if (isTycoon(e.getPlayer().getWorld())) e.setCancelled(true);
    }


    @EventHandler
    public void onHunger(FoodLevelChangeEvent e) {
        if (isTycoon(e.getEntity().getWorld())) e.setCancelled(true);
    }

    /** Admin preview: a fully built factory far away (/redline tycoon-preview). */
    public String preview() {
        Site s = new Site(9, 0);
        Profile o = new Profile();
        o.id = UUID.randomUUID();
        o.bought.addAll(items.keySet());
        s.owner = o;
        Build b = build(s);
        base(s, b);
        for (Item it : items.values()) structure(s, it, b);
        b.place();
        return s.ox() + " " + Y + " " + s.oz();
    }

    /** A player's UUID changed: their progress follows them. */
    public void migrate(UUID from, UUID to) {
        Profile o = profiles.remove(from);
        if (o != null) {
            o.id = to;
            profiles.put(to, o);
            save();
        }
    }

    List<Profile> ranked(java.util.Comparator<Profile> by) {
        List<Profile> l = new ArrayList<>(profiles.values());
        l.sort(by);
        return l;
    }

    static List<String> shuffled(List<String> l, long seed) {
        List<String> c = new ArrayList<>(l);
        Collections.shuffle(c, new Random(seed));
        return c;
    }

    static double chance() {
        return ThreadLocalRandom.current().nextDouble();
    }

    Set<Player> worldPlayers() {
        return new HashSet<>(world.getPlayers());
    }
}
