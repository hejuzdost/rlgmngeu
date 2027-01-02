package eu.theredline.core;

import eu.theredline.core.TowerBuild.Layout;
import eu.theredline.core.TowerBuild.Plan;
import eu.theredline.core.TowerBuild.Theme;
import eu.theredline.core.TowerData.Perk;
import eu.theredline.core.TowerFoe.Ability;
import eu.theredline.core.TowerFoe.Rank;
import eu.theredline.core.TowerUps.Rarity;
import eu.theredline.core.TowerUps.Up;
import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;
import org.bukkit.block.data.Lightable;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.AbstractArrow;
import org.bukkit.entity.Arrow;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.EvokerFangs;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.entity.EntityTargetEvent;
import org.bukkit.event.entity.EntityTeleportEvent;
import org.bukkit.event.entity.FoodLevelChangeEvent;
import org.bukkit.event.entity.ProjectileHitEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerSwapHandItemsEvent;
import org.bukkit.event.player.PlayerToggleFlightEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.EquipmentSlotGroup;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Vector;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;

/**
 * RLGMNG Roguelike Tower, a Redline Original: climb a tower floor by floor - five phases of five floors, each phase
 * with its own architecture and enemies and a boss at its top - picking one of three upgrades after every floor.
 * <ul>
 * <li><b>Daily Challenge</b>: the same tower for everyone today (the day is the seed), on the daily and weekly boards;
 * the permanent upgrades that make you stronger don't count there, only the coin one.</li>
 * <li><b>Free Climb</b>: a new tower every run, with all your permanent upgrades; the all-time best floor.</li>
 * </ul>
 * Rooms are built in a run's own cells far from the spawn, so every run (alone or with the party, up to four) has
 * a space of its own. The fighters are the Duels AI; the coins are the server's coins, paid once when the run ends
 * (also on a disconnect), within a daily allowance.
 */
public final class TowerGame implements Listener {

    static final String WORLD = "rl_tower";
    static final String PREFIX = "<dark_gray>[<gradient:#ff3b3b:#ffb03b>Věž</gradient><dark_gray>] <gray>";
    /** Floors of a phase; phases of the tower before it starts again harder (ascension). */
    static final int PHASE_LEN = 5, PHASES = 5, TOP = PHASE_LEN * PHASES;
    private static final int SLOTS = 40, ROOM_Y = 100, MAX_PARTY = 4;
    /** Full coins up to this a day, then 30 %. */
    private static final long DAILY_FULL = 1500;

    enum Mode { DAILY, FREE }

    enum Kind { WAVE, ELITE, MINIBOSS, BOSS, TRAP, PARKOUR, PUZZLE, SURVIVAL, REWARD, EVENT }

    enum Event { ALTAR, MERCHANT, CURSED, FOUNTAIN }

    enum State { BUILDING, PLAY, CHOOSE, READY, ENDED }

    record Spec(Kind kind, Layout layout, Theme theme, long seed, Event event, TowerPuzzle.Type puzzle) {
    }

    static final class Hero {
        final UUID id;
        final Map<Up, Integer> ups = TowerUps.empty();
        double pot, shards;
        int kills, hits, rerolls, sacrificed;
        boolean dead, phoenixUsed, secondUsed, chose, hurtThisFloor;
        long invulnUntil, regenAt;
        List<Up> offer;
        /** Offers waiting behind the one shown: they pile up until picked, the run never waits for them. */
        final java.util.ArrayDeque<List<Up>> queued = new java.util.ArrayDeque<>();

        int pending() {
            return (offer != null ? 1 : 0) + queued.size();
        }
        String offerWhy;
        int[] checkpoint;
        /** Healing bought from the trader this phase (the stock refills with every phase). */
        final Map<String, Integer> bought = new HashMap<>();
        boolean claimed;
        /** Bought at the trader: sword tier (0 iron, 1 diamond, 2 netherite), armour tier per piece (0 chain .. 3 netherite), enchantments. */
        int swordTier = -1, sharp, prot, power, fireAspect;
        boolean flame;
        /** The class picked for this run; floors paid in blood (Blood Pact). */
        TowerData.Klass klass = TowerData.Klass.KNIGHT;
        int bloodFloors;
        /** Flurry: the enemy being chained, how long the chain is, the last hit. */
        UUID flurryTarget;
        int flurry;
        long flurryAt;
        final int[] armour = {-1, -1, -1, -1};

        Hero(UUID id) {
            this.id = id;
        }

        int lv(Up u) {
            return ups.getOrDefault(u, 0);
        }
    }

    final class Room {
        final Spec spec;
        final Plan plan;
        final int ox, oy, oz;
        final List<TowerFoe> foes = new ArrayList<>();
        int wave, waves = 1, spawned;
        long started, endsAt, lasts, nextHazard, nextTrap, nextArrows, lastSpawn, nextWave;
        /** The trap corridor's turn (which grates burn). */
        int trapTurn;
        boolean ambush, waysShown;
        /** The riddle of the room, if it has one. */
        TowerPuzzle puzzle;
        /** The models standing about, the chests with their lids, the chest of the curse. */
        final TowerProps.View view = new TowerProps.View(TowerFoe.TAG + "_mark");
        final List<TowerProps.ChestView> prizes = new ArrayList<>();
        TowerProps.ChestView curse;
        /** Hidden chests already looted, as "x,y,z:player". */
        final Set<String> looted = new HashSet<>();
        /** The hidden chests as they are seen ("x,y,z"). */
        final Map<String, TowerProps.ChestView> marks = new HashMap<>();
        /** What stands written over the two ways up, over the chests and the merchant himself: gone with the room. */
        final List<Entity> signs = new ArrayList<>();
        Entity merchant;
        /** Steps to every hero from everywhere in the room, for the fighters (fresh every half a second). */
        final Map<UUID, int[]> flows = new HashMap<>();
        final Map<UUID, Long> flowAt = new HashMap<>();

        Room(Spec spec, Plan plan, int ox, int oy, int oz) {
            this.spec = spec;
            this.plan = plan;
            this.ox = ox;
            this.oy = oy;
            this.oz = oz;
        }

        Location at(double lx, double ly, double lz) {
            return new Location(world, ox + lx, oy + ly, oz + lz);
        }

        Location at(int[] l) {
            return at(l[0] + 0.5, l[1], l[2] + 0.5);
        }

        double lx(Location l) {
            return l.getX() - ox;
        }

        double lz(Location l) {
            return l.getZ() - oz;
        }

        /** Where one can walk in the room, and the ways through it (worked out once). */
        private TowerNav nav;

        TowerNav nav() {
            if (nav == null) nav = new TowerNav(plan);
            return nav;
        }

        /** The steps to a hero from every place of the room. */
        int[] flow(Player p) {
            UUID u = p.getUniqueId();
            if (tick - flowAt.getOrDefault(u, -100L) >= 10 || !flows.containsKey(u)) {
                Location l = p.getLocation();
                flowAt.put(u, tick);
                flows.put(u, nav().flow(nav().cell(lx(l), l.getY() - oy, lz(l))));
            }
            return flows.get(u);
        }

        /** A foe that sank under the floor or into a wall (it can't be hit there). */
        boolean lost(LivingEntity e) {
            Location l = e.getLocation();
            if (l.getY() - oy < nav().lowest - 0.6) return true;
            org.bukkit.block.Block feet = l.getBlock(), head = feet.getRelative(0, 1, 0);
            return feet.getType().isOccluding() && head.getType().isOccluding();
        }

        /** A place a foe may teleport to: somewhere a player can walk. */
        boolean walkableAt(Location l) {
            int x = (int) Math.floor(lx(l)), y = (int) Math.floor(l.getY() - oy + 0.01), z = (int) Math.floor(lz(l));
            Set<Long> rs = nav().reach;
            return rs.contains(TowerBuild.key(x, y, z)) || rs.contains(TowerBuild.key(x, y + 1, z)) || rs.contains(TowerBuild.key(x, y - 1, z));
        }

        boolean inside(Location l) {
            double x = lx(l), z = lz(l), y = l.getY() - oy;
            return l.getWorld() == world && x > 0.3 && x < TowerBuild.SIZE - 0.3 && z > -8.5 && z < TowerBuild.SIZE - 0.3 && y > -7 && y < TowerBuild.H;
        }
    }

    final class Run {
        final int id, slot;
        final Mode mode;
        final long seed;
        final List<UUID> members = new ArrayList<>();
        final Map<UUID, Hero> heroes = new LinkedHashMap<>();
        /** Elite traits this run has met already (each is explained once). */
        final Set<TowerFoe.Trait> seenTraits = new HashSet<>();
        final Map<UUID, BossBar> bars = new HashMap<>();
        final Map<Integer, Map<Long, BlockData>> placed = new HashMap<>();
        final Set<String> used = new HashSet<>();
        final Random rnd = new Random();
        int floor, startFloor, cleared, cell, bosses;
        /** Which of the two ways up was taken last (0 left, 1 right). */
        int way;
        Room room;
        State state = State.BUILDING;
        long startMs, floorStart, chooseUntil;
        boolean ranked, afterBoss;
        /** The team skipped rooms in it (/vez admin): it counts for no record. */
        boolean cheated;
        /** Ascension picked at the start (Free Climb): the tower as if this many times climbed already. */
        int asc;

        Run(int id, int slot, Mode mode, long seed) {
            this.id = id;
            this.slot = slot;
            this.mode = mode;
            this.seed = seed;
        }

        int phase() {
            return (floor - 1) / PHASE_LEN % PHASES;
        }

        int pos() {
            return (floor - 1) % PHASE_LEN + 1;
        }

        int ascension() {
            return (floor - 1) / TOP + asc;
        }

        Theme theme() {
            return Theme.values()[phase()];
        }

        List<Player> online() {
            List<Player> l = new ArrayList<>();
            for (UUID u : members) {
                Player p = Bukkit.getPlayer(u);
                if (p != null && p.isOnline()) l.add(p);
            }
            return l;
        }

        List<Player> alive() {
            List<Player> l = new ArrayList<>();
            for (Player p : online()) if (!heroes.get(p.getUniqueId()).dead) l.add(p);
            return l;
        }

        int cellX() {
            return 2000 + slot * 100;
        }

        int cellZ(int c) {
            return c == 0 ? 1000 : 1080;
        }
    }

    private final RedlineCore plugin;
    final TowerData data;
    private World world;
    private TowerBuild.Queue queue;
    private TowerSpawn spawn;
    private TowerTutorial tutorial;
    private final Map<UUID, Run> byPlayer = new HashMap<>();
    private final Map<UUID, Run> byFoe = new HashMap<>();
    private final List<Run> runs = new ArrayList<>();
    private final boolean[] slots = new boolean[SLOTS];
    private final Map<UUID, Long> swings = new HashMap<>();
    private final Map<UUID, Long> gateCooldown = new HashMap<>();
    private int nextRun = 1;
    private long tick;
    /** Damage from an ability or a splash: not scaled again, no on-hit effects. */
    private boolean special;

    public TowerGame(RedlineCore plugin) {
        this.plugin = plugin;
        this.data = new TowerData(plugin);
    }

    static boolean cs(Player p) {
        return Lang.of(p) == Lang.Language.CS;
    }

    static String tr(Player p, String cs, String en) {
        return cs(p) ? cs : en;
    }

    private static void say(Player p, String cs, String en) {
        Text.msg(p, PREFIX + tr(p, cs, en));
    }

    public void start() {
        world = Worlds.arena(WORLD, 6000);
        world.setDifficulty(org.bukkit.Difficulty.NORMAL);
        world.setGameRule(org.bukkit.GameRules.SPAWN_MONSTERS, false);
        world.setGameRule(org.bukkit.GameRules.SPAWN_MOBS, false);
        world.setGameRule(org.bukkit.GameRules.SHOW_DEATH_MESSAGES, false);
        // a death in the tower is a real one: the hero falls and the death screen says how the run went
        world.setGameRule(org.bukkit.GameRules.IMMEDIATE_RESPAWN, false);
        queue = new TowerBuild.Queue(plugin, world);
        data.load();
        spawn = new TowerSpawn(plugin, this, world);
        spawn.build(queue);
        tutorial = new TowerTutorial(plugin, this);
        Bukkit.getPluginManager().registerEvents(tutorial, plugin);
        Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 20L, 1L);
        // anything left from a crash
        for (Entity e : world.getEntities()) if (e.getScoreboardTags().contains(TowerFoe.TAG)) e.remove();
        Bukkit.getScheduler().runTaskLaterAsynchronously(plugin, this::warmUp, 20L * 90);
    }

    /**
     * Draws every room once aside and throws it away: the first climb after a start stopped the server for half a second,
     * because Java was only then getting to know the code.
     */
    private void warmUp() {
        try {
            for (Theme t : Theme.values()) {
                List<Layout> all = new ArrayList<>(List.of(TowerBuild.designs(t)));
                all.addAll(List.of(TowerBuild.bossArena(t), Layout.GAUNTLET, Layout.PARKOUR, Layout.CRYSTALS, Layout.RUNES, Layout.MIRRORS, Layout.SHRINE));
                for (Layout l : all) {
                    if (!plugin.isEnabled()) return;
                    TowerBuild.world(TowerBuild.plan(t, l, l.ordinal()), 0, ROOM_Y, 0);
                }
            }
        } catch (RuntimeException ex) {
            plugin.getLogger().log(java.util.logging.Level.WARNING, "A tower room could not be drawn", ex);
        }
    }

    public void shutdown() {
        if (tutorial != null) tutorial.stopAll();
        for (Run r : new ArrayList<>(runs)) {
            for (Player p : r.online()) endHero(r, p.getUniqueId(), "shutdown", 0.75);
            cleanup(r);
        }
        data.save();
    }

    World world() {
        return world;
    }

    public boolean isTower(World w) {
        return w != null && w.getName().equals(WORLD);
    }

    public boolean inRun(Player p) {
        return byPlayer.containsKey(p.getUniqueId());
    }

    public int playingCount() {
        return byPlayer.size();
    }

    Location spawnPoint() {
        return spawn.arrival();
    }

    // ================================================================ entering and the spawn

    /** From the hub (compass, /vez): to the tower's spawn. */
    public void enter(Player p) {
        if (inRun(p)) {
            say(p, "Už jsi ve věži.", "You are in the tower already.");
            return;
        }
        if (plugin.busy(p)) {
            say(p, "Nejdřív dokonči, co právě hraješ.", "Finish what you are playing first.");
            return;
        }
        plugin.leaveQueues(p);
        plugin.cosmetics().turnOff(p);
        p.teleport(spawn.arrival());
        toSpawn(p);
        p.showTitle(Title.title(Text.mm("<gradient:#ff3b3b:#ffb03b><bold>" + PackIcons.title("ROGUELIKE TOWER")), Text.mm(tr(p, "<gray>Kolik pater zvládneš?", "<gray>How high can you climb?")),
                Title.Times.times(Duration.ofMillis(300), Duration.ofSeconds(3), Duration.ofMillis(600))));
        Sfx.play(p, Sfx.OPEN, 0.8f, 0.8f);
        say(p, "Vítej u <white>Roguelike Tower<gray>! Run začneš u <gold>Strážce brány<gray> u mostu, nebo <white>věží<gray> v hotbaru.", "Welcome to <white>Roguelike Tower<gray>! Start a run at the <gold>Gatekeeper<gray> by the bridge, or with the <white>tower<gray> in your hotbar.");
        // the first visit: the flight over the island
        if (!data.of(p).tutorial) Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (p.isOnline() && isTower(p.getWorld()) && !inRun(p)) tutorial.start(p, spawn, false);
        }, 30L);
    }

/** Picking (or buying with shards) the class for the next runs. */
    void classMenu(Player p) {
        TowerData.Stats st = data.of(p);
        Menu m = Menu.paint(p, 3, tr(p, "Vyber třídu", "Pick a class"));
        int[] slots = {10, 12, 14, 16};
        TowerData.Klass[] all = TowerData.Klass.values();
        for (int i = 0; i < all.length; i++) {
            TowerData.Klass k = all[i];
            boolean owned = st.classes.contains(k.name()), picked = st.klass().equals(k);
            List<String> lore = new ArrayList<>();
            lore.add("<white>" + (cs(p) ? k.dcs : k.den));
            lore.add("");
            if (picked) lore.add(tr(p, "<green>✔ Vybraná třída", "<green>✔ Your class"));
            else if (owned) lore.add(tr(p, "<green>▶ Klikni pro výběr", "<green>▶ Click to pick"));
            else {
                lore.add(tr(p, "<gray>Cena: <aqua>", "<gray>Price: <aqua>") + k.cost + " ⬢" + (st.shards < k.cost ? tr(p, " <red>(máš " + st.shards + ")", " <red>(you have " + st.shards + ")") : ""));
                lore.add(tr(p, "<green>▶ Klikni pro koupi", "<green>▶ Click to buy"));
            }
            ItemStack it = Items.make(k.icon, (picked ? "<gold><bold>" : owned ? "<aqua><bold>" : "<gray><bold>") + (cs(p) ? k.cs : k.en), lore);
            if (picked) Items.glow(it);
            m.set(slots[i], it, e -> {
                if (inRun(p)) return;
                if (!st.classes.contains(k.name())) {
                    if (st.shards < k.cost) {
                        say(p, "<red>Na tuhle třídu nemáš dost střepů věže.", "<red>Not enough tower shards for this class.");
                        Sfx.play(p, Sfx.ERROR, 0.7f, 1f);
                        return;
                    }
                    st.shards -= k.cost;
                    st.classes.add(k.name());
                    say(p, "<green>Odemčena třída <white>" + k.cs + "<green>!", "<green>Class <white>" + k.en + "<green> unlocked!");
                }
                st.klass = k.name();
                data.markDirty();
                Sfx.play(p, Sfx.CONFIRM, 0.7f, 1.2f);
                classMenu(p);
            });
        }
        m.set(22, Items.make(Material.ARROW, tr(p, "<gray>Zpět", "<gray>Back")), e -> startMenu(p));
        m.fill(Material.BLACK_STAINED_GLASS_PANE);
        p.openInventory(m.getInventory());
    }

    /** The Guide: the tutorial again. */
    void guide(Player p) {
        if (inRun(p) || tutorial.playing(p)) return;
        tutorial.start(p, spawn, true);
    }

    /** The Archivist: everything about records in one menu. */
    void recordsMenu(Player p) {
        Menu m = Menu.paint(p, 3, tr(p, "Archivář · Síň rekordů", "Archivist · Hall of Records"));
        m.set(11, PackIcons.model(Items.make(Material.WRITABLE_BOOK, tr(p, "<aqua><bold>Moje statistiky", "<aqua><bold>My stats"), tr(p, "<gray>Rekordy, střepy a historie runů", "<gray>Records, shards and run history")), "tw_stats"), e -> statsMenu(p));
        m.set(15, PackIcons.model(Items.make(Material.GOLDEN_HELMET, tr(p, "<yellow><bold>Žebříčky", "<yellow><bold>Leaderboards"), tr(p, "<gray>Dnes, tento týden a navždy", "<gray>Today, this week and all time")), "tw_top"), e -> topMenu(p));
        m.fill(Material.BLACK_STAINED_GLASS_PANE);
        p.openInventory(m.getInventory());
    }

    /** One of the spawn's people was clicked (right or left). */
    @EventHandler(priority = EventPriority.HIGHEST)
    public void onNpc(org.bukkit.event.player.PlayerInteractEntityEvent e) {
        if (e.getHand() != EquipmentSlot.HAND || !isTower(e.getPlayer().getWorld()) || inRun(e.getPlayer())) return;
        if (spawn.npc(e.getPlayer(), e.getRightClicked())) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onNpcHit(io.papermc.paper.event.player.PrePlayerAttackEntityEvent e) {
        if (!isTower(e.getPlayer().getWorld()) || inRun(e.getPlayer())) return;
        if (spawn.npc(e.getPlayer(), e.getAttacked())) e.setCancelled(true);
    }

    /** The player at the spawn: healthy, no run stats, the spawn's hotbar. */
    void toSpawn(Player p) {
        clearStats(p);
        p.setGameMode(GameMode.ADVENTURE);
        p.setInvulnerable(false);
        p.setAllowFlight(false);
        p.setFlying(false);
        for (PotionEffect e : p.getActivePotionEffects()) p.removePotionEffect(e.getType());
        p.setHealth(20);
        p.setFoodLevel(20);
        p.setFireTicks(0);
        p.setFallDistance(0);
        p.setAbsorptionAmount(0);
        PlayerInventory inv = p.getInventory();
        inv.clear();
        inv.setItem(0, Items.tag(PackIcons.model(Items.make(Material.NETHER_STAR, tr(p, "<gradient:#ff3b3b:#ffb03b><bold>Začít run", "<gradient:#ff3b3b:#ffb03b><bold>Start a run"),
                tr(p, "<gray>Denní výzva nebo Volný výstup", "<gray>Daily Challenge or Free Climb")), "tw_tower"), "tw_start"));
        inv.setItem(2, Items.tag(PackIcons.model(Items.make(Material.ANVIL, tr(p, "<gold><bold>Vylepšení věže", "<gold><bold>Tower upgrades"),
                tr(p, "<gray>Trvalé bonusy za <aqua>⬢ střepy", "<gray>Permanent bonuses for <aqua>⬢ shards"), tr(p, "<gray>Máš: <aqua>", "<gray>You have: <aqua>") + data.of(p).shards + " ⬢"), "tw_forge"), "tw_perks"));
        inv.setItem(4, Items.tag(PackIcons.model(Items.make(Material.WRITABLE_BOOK, tr(p, "<aqua><bold>Moje statistiky", "<aqua><bold>My stats"), tr(p, "<gray>Rekordy a historie runů", "<gray>Records and run history")), "tw_stats"), "tw_stats"));
        inv.setItem(5, Items.tag(PackIcons.model(Items.make(Material.GOLDEN_HELMET, tr(p, "<yellow><bold>Žebříčky", "<yellow><bold>Leaderboards"), tr(p, "<gray>Dnes, tento týden a navždy", "<gray>Today, this week and all time")), "tw_top"), "tw_top"));
        inv.setItem(6, Items.tag(PackIcons.model(Items.make(Material.KNOWLEDGE_BOOK, tr(p, "<green><bold>Jak hrát", "<green><bold>How to play"), tr(p, "<gray>Tutoriál a pravidla", "<gray>Tutorial and rules")), "tw_help"), "tw_help"));
        inv.setItem(8, Items.tag(PackIcons.model(Items.make(Material.RED_DYE, tr(p, "<red><bold>Zpět do lobby", "<red><bold>Back to the lobby")), "duels_lobby"), "tw_lobby"));
        spawn.show(p);
        plugin.lobby().refreshSidebar(p);
    }

    /** /lobby from the tower. */
    public void leave(Player p) {
        Run r = byPlayer.get(p.getUniqueId());
        if (r != null) {
            leaveRun(p);
            return;
        }
        plugin.cosmetics().turnOn(p);
        plugin.lobby().sendToLobby(p, true);
    }

    public void command(Player p, String[] a) {
        String sub = a.length == 0 ? "" : a[0].toLowerCase();
        switch (sub) {
            case "leave", "odejit" -> {
                if (inRun(p)) leaveRun(p);
                else if (isTower(p.getWorld())) leave(p);
            }
            case "stats", "statistiky" -> statsMenu(p);
            case "top", "zebricek" -> topMenu(p);
            case "upgrady", "perks", "shop" -> {
                if (isTower(p.getWorld()) && !inRun(p)) perkMenu(p);
                else say(p, "Vylepšení věže kupuješ na spawnu věže.", "Tower upgrades are bought at the tower's spawn.");
            }
            case "admin" -> admin(p, a);
            default -> {
                if (inRun(p)) buildMenu(p);
                else if (isTower(p.getWorld())) startMenu(p);
                else enter(p);
            }
        }
    }

    private void admin(Player p, String[] a) {
        if (eu.theredline.core.Rank.level(p) < eu.theredline.core.Rank.ADMINISTRATOR) {
            say(p, "<red>Na to nemáš oprávnění.", "<red>You may not do that.");
            return;
        }
        String s = a.length > 1 ? a[1].toLowerCase() : "";
        Run r = byPlayer.get(p.getUniqueId());
        switch (s) {
            case "skip" -> {
                if (r == null || r.state != State.PLAY) return;
                r.ranked = false;
                r.cheated = true;
                for (TowerFoe f : new ArrayList<>(r.room.foes)) removeFoe(r, f);
                r.room.waves = 0;
                clear(r);
                Text.msg(p, PREFIX + "Room skipped (run is no longer ranked).");
            }
            case "floor" -> {
                if (r == null || a.length < 3) return;
                int to;
                try {
                    to = Math.max(1, Integer.parseInt(a[2]));
                } catch (NumberFormatException ex) {
                    Text.msg(p, PREFIX + "/vez admin floor <n> [0|1]");
                    return;
                }
                if (r.state == State.BUILDING || r.state == State.ENDED) return;
                r.ranked = false;
                r.cheated = true;
                r.floor = to - 1;
                for (TowerFoe f : new ArrayList<>(r.room.foes)) removeFoe(r, f);
                r.state = State.READY;
                advance(r, a.length > 3 && a[3].equals("1") ? 1 : 0);
                Text.msg(p, PREFIX + "Going to floor " + a[2] + " (unranked).");
            }
            case "rebuild" -> {
                spawn.rebuild(queue);
                Text.msg(p, PREFIX + "Rebuilding the tower spawn.");
            }
            case "stats" -> Text.msg(p, PREFIX + "runs " + runs.size() + ", players " + byPlayer.size() + ", foes " + byFoe.size()
                    + ", queue " + (queue.busy() ? "busy" : "idle") + ", TPS " + String.format("%.1f", Bukkit.getTPS()[0]));
            default -> Text.msg(p, PREFIX + "/vez admin <skip|floor <n>|rebuild|stats>");
        }
    }

    // ================================================================ starting a run

    void startMenu(Player p) {
        Menu m = Menu.paint(p, 6, tr(p, "Roguelike Tower", "Roguelike Tower"));
        TowerData.Stats st = data.of(p);
        Long ds = data.dailyScore(p.getUniqueId());
        List<String> dl = new ArrayList<>();
        dl.add(tr(p, "<gray>Stejná věž pro všechny: dnešní seed", "<gray>The same tower for everyone: today's seed"));
        dl.add("<dark_gray>" + TowerData.today());
        dl.add("");
        dl.add(tr(p, "<gray>Tvůj dnešní rekord: ", "<gray>Your best today: ") + (ds == null ? "<dark_gray>-" : "<white>" + tr(p, "patro ", "floor ") + TowerData.floorOf(ds) + " <dark_gray>(" + Text.mmss((int) TowerData.secondsOf(ds)) + ")"));
        if (ds != null) dl.add(tr(p, "<gray>Pořadí dnes: <gold>#", "<gray>Today's place: <gold>#") + data.dailyPlace(p.getUniqueId()));
        dl.add("");
        dl.add(tr(p, "<yellow>Férově: <gray>trvalé bonusy neplatí,", "<yellow>Fair: <gray>permanent bonuses don't count,"));
        dl.add(tr(p, "<gray>jen Kořist (víc coinů).", "<gray>only Plunder (more coins)."));
        dl.add(tr(p, "<gray>Hraješ sám: na žebříček.", "<gray>Play alone to be on the board."));
        dl.add("");
        dl.add(tr(p, "<green>▶ Klikni pro start", "<green>▶ Click to start"));
        m.big(0, 0, 3, MenuPaint.RED, "clock", Items.make(Material.CLOCK, tr(p, "<gradient:#ff3b3b:#ffb03b><bold>Denní výzva", "<gradient:#ff3b3b:#ffb03b><bold>Daily Challenge"), dl), e -> {
            p.closeInventory();
            begin(p, Mode.DAILY, 1);
        });
        List<String> fl = new ArrayList<>();
        fl.add(tr(p, "<gray>Pokaždé nová věž, se všemi", "<gray>A new tower every time, with all"));
        fl.add(tr(p, "<gray>tvými trvalými vylepšeními.", "<gray>your permanent upgrades."));
        fl.add("");
        fl.add(tr(p, "<gray>Nejvyšší patro: <white>", "<gray>Highest floor: <white>") + st.bestFree);
        fl.add("");
        fl.add(tr(p, "<green>▶ Klikni pro start (patro 1)", "<green>▶ Click to start (floor 1)"));
        m.big(5, -1, 3, MenuPaint.BLUE, "tw_tower", Items.make(Material.IRON_SWORD, tr(p, "<aqua><bold>Volný výstup", "<aqua><bold>Free Climb"), fl), e -> {
            p.closeInventory();
            begin(p, Mode.FREE, 1);
        });
        int lift = st.perk(Perk.LIFT);
        for (int i = 1; i <= 3; i++) {
            int startPhase = i + 1, f = i * PHASE_LEN + 1;
            boolean ok = lift >= i;
            m.button(24 + 3 * i, 3, ok ? MenuPaint.TEAL : MenuPaint.GREY, Items.make(ok ? Material.LADDER : Material.GRAY_DYE,
                    (ok ? "<aqua>" : "<dark_gray>") + tr(p, "Výtah: fáze ", "Lift: phase ") + startPhase,
                    ok ? List.of(tr(p, "<gray>Volný výstup od patra ", "<gray>Free Climb from floor ") + f, tr(p, "<gray>(přeskočená patra nedávají coiny)", "<gray>(skipped floors give no coins)"), "", tr(p, "<green>▶ Klikni", "<green>▶ Click"))
                            : List.of(tr(p, "<gray>Odemkni vylepšením <white>Výtah<gray> (úroveň ", "<gray>Unlock with the <white>Lift<gray> upgrade (level ") + i + ")")),
                    "VÝTAH|~PATRO " + f, "LIFT|~FLOOR " + f, e -> {
                if (!ok) return;
                p.closeInventory();
                begin(p, Mode.FREE, f);
            });
        }
        Set<UUID> party = plugin.parties().partyOf(p);
        m.button(45, 9, MenuPaint.PINK, PackIcons.model(Items.make(Material.CAKE, tr(p, "<light_purple><bold>Party", "<light_purple><bold>Party"),
                party.size() > 1 ? List.of(tr(p, "<gray>Spolu s tebou půjdou členové party,", "<gray>Party members at the tower spawn"), tr(p, "<gray>kteří stojí na spawnu věže (max 4).", "<gray>go with you (up to 4)."), tr(p, "<gray>Run s party není na žebříčku.", "<gray>Party runs are not on the board."))
                        : List.of(tr(p, "<gray>Se svou party můžete jít spolu (max 4).", "<gray>You can climb with your party (up to 4)."), tr(p, "<gray>Založ ji u NPC v lobby nebo /party.", "<gray>Make one at the lobby NPC or /party."))), "inv_party"),
                party.size() > 1 ? "JDEŠ S PARTOU" : "S PARTOU MŮŽETE JÍT SPOLU", party.size() > 1 ? "YOUR PARTY COMES ALONG" : "CLIMB WITH YOUR PARTY", null);
        m.button(42, 3, MenuPaint.GREEN, PackIcons.model(Items.make(Material.KNOWLEDGE_BOOK, tr(p, "<green><bold>Jak hrát", "<green><bold>How to play")), "tw_help"), e -> help(p));
        TowerData.Klass kl = st.klass();
        m.button(36, 3, MenuPaint.GOLD, Items.make(kl.icon, tr(p, "<gold><bold>Třída: ", "<gold><bold>Class: ") + (cs(p) ? kl.cs : kl.en),
                "<white>" + (cs(p) ? kl.dcs : kl.den), "", tr(p, "<green>▶ Klikni pro změnu třídy", "<green>▶ Click to change class")), "TŘÍDA|~" + (kl.cs.length() > 9 ? kl.cs.substring(0, 7) + "." : kl.cs), "CLASS|~" + (kl.en.length() > 9 ? kl.en.substring(0, 7) + "." : kl.en), e -> classMenu(p));
        List<String> al = new ArrayList<>();
        if (st.ascMax == 0) {
            al.add(tr(p, "<gray>Zdolej 25. patro ve Volném výstupu", "<gray>Clear floor 25 in a Free Climb"));
            al.add(tr(p, "<gray>a odemkneš <light_purple>Ascension 1<gray>.", "<gray>to unlock <light_purple>Ascension 1<gray>."));
        } else {
            al.add(tr(p, "<gray>Vybráno: <light_purple>", "<gray>Picked: <light_purple>") + (st.ascSel == 0 ? tr(p, "žádná", "none") : "A" + st.ascSel) + tr(p, " <dark_gray>(odemčeno do A", " <dark_gray>(unlocked to A") + st.ascMax + ")");
            al.add(tr(p, "<gray>Každý stupeň: silnější nepřátelé,", "<gray>Every level: stronger enemies,"));
            al.add(tr(p, "<gray>víc coinů a střepů. Jen Volný výstup.", "<gray>more coins and shards. Free Climb only."));
            al.add("");
            al.add(tr(p, "<green>▶ Klikni pro změnu", "<green>▶ Click to change"));
        }
        String asc = "ASCENSION|~" + (st.ascMax == 0 ? "" : st.ascSel > 0 ? "A" + st.ascSel : tr(p, "VYPNUTÁ", "OFF"));
        m.button(39, 3, st.ascMax == 0 ? MenuPaint.GREY : MenuPaint.PURPLE, Items.make(st.ascMax == 0 ? Material.GRAY_DYE : Material.END_CRYSTAL, "<light_purple><bold>Ascension" + (st.ascSel > 0 ? " " + st.ascSel : ""), al),
                st.ascMax == 0 ? "ASCENSION" : asc, st.ascMax == 0 ? "ASCENSION" : asc, e -> {
            if (st.ascMax == 0) return;
            st.ascSel = (st.ascSel + 1) % (st.ascMax + 1);
            data.markDirty();
            startMenu(p);
        });
        m.fill(Material.BLACK_STAINED_GLASS_PANE);
        p.openInventory(m.getInventory());
    }

    private static long dailySeed() {
        return ("rlgmng-tower-" + TowerData.today()).hashCode() * 0x9E3779B97F4A7C15L;
    }

    void begin(Player leader, Mode mode, int startFloor) {
        if (inRun(leader) || !isTower(leader.getWorld())) return;
        if (plugin.parties().inParty(leader) && !plugin.parties().isLeader(leader)) {
            say(leader, "Run zakládá vůdce party.", "The party leader starts the run.");
            return;
        }
        int slot = -1;
        for (int i = 0; i < SLOTS; i++) if (!slots[i]) { slot = i; break; }
        if (slot < 0) {
            say(leader, "Věž je teď plná, zkus to za chvíli.", "The tower is full right now, try again in a moment.");
            return;
        }
        List<Player> team = new ArrayList<>();
        team.add(leader);
        for (UUID u : plugin.parties().partyOf(leader)) {
            Player o = Bukkit.getPlayer(u);
            if (o == null || o.equals(leader) || team.size() >= MAX_PARTY || inRun(o) || !isTower(o.getWorld())) continue;
            team.add(o);
        }
        slots[slot] = true;
        Run r = new Run(nextRun++, slot, mode, mode == Mode.DAILY ? dailySeed() : new Random().nextLong());
        r.ranked = mode == Mode.DAILY && team.size() == 1;
        if (team.size() == 1) say(leader, "<green>Jdeš sám: <aqua>+50 % ⬢ střepů<green> a <gold>+25 % coinů<green> na konci runu.", "<green>Climbing alone: <aqua>+50% ⬢ shards<green> and <gold>+25% coins<green> at the end of the run.");
        r.startFloor = startFloor;
        if (mode == Mode.FREE) r.asc = Math.max(0, Math.min(data.of(leader).ascSel, data.of(leader).ascMax));
        if (r.asc > 0) say(leader, "<light_purple>Ascension " + r.asc + ": <gray>silnější nepřátelé, větší odměny.", "<light_purple>Ascension " + r.asc + ": <gray>stronger enemies, bigger rewards.");
        r.floor = startFloor;
        r.startMs = System.currentTimeMillis();
        runs.add(r);
        for (Player p : team) {
            r.members.add(p.getUniqueId());
            Hero h = new Hero(p.getUniqueId());
            h.klass = data.of(p).klass();
            r.heroes.put(p.getUniqueId(), h);
            byPlayer.put(p.getUniqueId(), r);
            // the lift: three upgrades for every phase it skips, to pick when they want
            for (int f = 1; f < startFloor; f++) if ((f - 1) % PHASE_LEN < 3) h.queued.add(TowerUps.offer(new Random(), h.ups, mode == Mode.FREE ? data.of(p).perk(Perk.FORTUNE) : 0, false, Rarity.COMMON, f));
            h.offer = h.queued.poll();
            if (mode == Mode.FREE) h.rerolls = data.of(p).perk(Perk.REROLL);
            BossBar bar = BossBar.bossBar(Text.mm(""), 1f, BossBar.Color.RED, BossBar.Overlay.PROGRESS);
            r.bars.put(p.getUniqueId(), bar);
            p.showBossBar(bar);
            p.closeInventory();
            p.getInventory().clear();
            p.showTitle(Title.title(Text.mm("<gradient:#ff3b3b:#ffb03b><bold>" + PackIcons.title(mode == Mode.DAILY ? tr(p, "DENNÍ VÝZVA", "DAILY CHALLENGE") : tr(p, "VOLNÝ VÝSTUP", "FREE CLIMB"))),
                    Text.mm(tr(p, "<gray>Věž se staví...", "<gray>The tower rises...")), Title.Times.times(Duration.ofMillis(200), Duration.ofSeconds(3), Duration.ofMillis(400))));
            Sfx.play(p, Sfx.GAME_START, 0.8f, 1f);
            data.of(p).runs++;
        }
        data.markDirty();
        plugin.discord().gameLog("🗼 **" + leader.getName() + "** `[Roguelike Tower]` " + (mode == Mode.DAILY ? "Denní výzva" : "Volný výstup")
                + (team.size() > 1 ? " s party (" + team.size() + ")" : "") + (startFloor > 1 ? ", od patra " + startFloor : ""));
        // the chunks are read beside the main thread first (the building used to wait for them, and everybody with it)
        java.util.concurrent.CompletableFuture.allOf(ticket(r, 0, true), ticket(r, 1, true)).whenComplete((v, ex) -> {
            if (plugin.isEnabled()) Bukkit.getScheduler().runTask(plugin, () -> { if (r.state != State.ENDED) buildFloor(r, true); });
        });
    }

    private java.util.concurrent.CompletableFuture<Void> ticket(Run r, int cell, boolean on) {
        int x0 = r.cellX() - 2 >> 4, x1 = r.cellX() + TowerBuild.SIZE + 2 >> 4, z0 = r.cellZ(cell) - 10 >> 4, z1 = r.cellZ(cell) + TowerBuild.SIZE + 2 >> 4;
        if (on) return Worlds.holdAll(plugin, world, x0, x1, z0, z1, () -> r.state != State.ENDED);
        for (int x = x0; x <= x1; x++) for (int z = z0; z <= z1; z++) world.removePluginChunkTicket(x, z, plugin);
        return java.util.concurrent.CompletableFuture.completedFuture(null);
    }

    // ================================================================ the floors

    /**
     * What a floor offers: one room, or two to choose from. A phase is a fight, a choice, the mini-boss, a choice, the
     * boss; a choice is always a fight against something else (traps, the chasm, a puzzle, a quiet room), and nothing
     * comes twice in a phase. Only the seed decides, so the Daily Challenge offers everyone the same.
     */
    static Kind[] kindsFor(long seed, int floor) {
        int pos = (floor - 1) % PHASE_LEN + 1, part = (floor - 1) / PHASE_LEN;
        if (pos == 5) return new Kind[]{Kind.BOSS};
        if (pos == 3) return new Kind[]{Kind.MINIBOSS};
        Random rnd = new Random(seed * 1_000_003L + part * 15_485_863L);
        rnd.nextInt();
        List<Kind> fights = new ArrayList<>(List.of(Kind.WAVE, Kind.ELITE, Kind.SURVIVAL));
        Collections.shuffle(fights, rnd);
        // the tower opens with a plain fight, its elites wait for the fourth floor
        if (part == 0) fights = List.of(Kind.WAVE, Kind.SURVIVAL, Kind.ELITE);
        List<Kind> tests = new ArrayList<>(List.of(Kind.TRAP, Kind.PARKOUR, Kind.PUZZLE));
        Collections.shuffle(tests, rnd);
        // at most one quiet room a phase, more often before the boss
        if (rnd.nextInt(100) < 70) tests.set(rnd.nextInt(100) < 65 ? 1 : 0, rnd.nextInt(100) < 35 ? Kind.REWARD : Kind.EVENT);
        boolean swapA = rnd.nextBoolean(), swapB = rnd.nextBoolean();
        if (pos == 1) return new Kind[]{fights.get(0)};
        Kind fight = fights.get(pos == 2 ? 1 : 2), other = tests.get(pos == 2 ? 0 : 1);
        return (pos == 2 ? swapA : swapB) ? new Kind[]{other, fight} : new Kind[]{fight, other};
    }

    /** The room of a floor behind one of its ways: the same for the same seed. */
    Spec specFor(Run r, int floor, int way) {
        Kind[] kinds = kindsFor(r.seed, floor);
        way = Math.min(way, kinds.length - 1);
        Random rnd = new Random(r.seed * 1_000_003L + floor * 7919L + way * 104_729L);
        rnd.nextInt();
        int pos = (floor - 1) % PHASE_LEN + 1, part = (floor - 1) / PHASE_LEN;
        Theme theme = Theme.values()[part % PHASES];
        Kind kind = kinds[way];
        TowerPuzzle.Type puzzle = TowerPuzzle.Type.values()[new Random(r.seed * 131L + floor * 8191L).nextInt(3)];
        Layout layout = switch (kind) {
            case BOSS -> TowerBuild.bossArena(theme);
            case TRAP -> Layout.GAUNTLET;
            case PARKOUR -> Layout.PARKOUR;
            case PUZZLE -> puzzle.layout;
            case REWARD, EVENT -> Layout.SHRINE;
            default -> {
                // the phase's three halls in an order of their own; the fourth fight goes where nobody has been yet
                List<Layout> opts = new ArrayList<>(List.of(TowerBuild.designs(theme)));
                Collections.shuffle(opts, new Random(r.seed * 31L + part * 7_368_787L));
                yield pos <= 3 ? opts.get(pos - 1) : r.used.contains(part + ":" + opts.get(1)) ? opts.get(0) : opts.get(1);
            }
        };
        Event ev = Event.values()[rnd.nextInt(Event.values().length)];
        rnd.nextBoolean();
        return new Spec(kind, layout, theme, rnd.nextLong(), ev, puzzle);
    }

    /** Plans and places the next floor's room in the run's free cell; when it stands, the party goes in. */
    private void buildFloor(Run r, boolean first) {
        r.state = State.BUILDING;
        Spec spec = specFor(r, r.floor, r.way);
        r.used.add((r.floor - 1) / PHASE_LEN + ":" + spec.layout());
        Plan plan = TowerBuild.plan(spec.theme(), spec.layout(), spec.seed());
        // the shared rooms get what this one is about
        switch (spec.kind()) {
            case PUZZLE -> TowerPuzzle.prepare(spec.puzzle(), plan, r.phase(), spec.seed());
            case REWARD -> {
                // (the chests are models over invisible blocks, the phase's sign turns over the altar)
                for (int[] c : plan.chests) plan.set(c[0], c[1], c[2], TowerBuild.bd("barrier"));
                plan.set(plan.altar[0], plan.altar[1], plan.altar[2], Material.AIR);
                plan.props.add(TowerProps.Prop.spin(TowerProps.emblem(spec.theme()), plan.altar[0] + 0.5, plan.altar[1] + 0.9, plan.altar[2] + 0.5, 1.5f, 1.2, 0.12));
            }
            case EVENT -> {
                double x = plan.altar[0] + 0.5, y = plan.altar[1], z = plan.altar[2] + 0.5;
                switch (spec.event()) {
                    case ALTAR -> plan.props.add(TowerProps.Prop.floor("tw_chalice", x, y, z, 0, 1.5f));
                    case FOUNTAIN -> plan.props.add(TowerProps.Prop.floor("tw_basin", x, y, z, 0, 1.5f));
                    case MERCHANT -> plan.set(plan.altar[0], plan.altar[1], plan.altar[2], Material.AIR);
                    default -> {
                        // the cursed chest opens: enterRoom sets it up
                    }
                }
            }
            default -> {
            }
        }
        int cell = first ? 0 : 1 - r.cell;
        int ox = r.cellX(), oy = ROOM_Y, oz = r.cellZ(cell);
        Map<Long, BlockData> old = r.placed.remove(cell);
        if (old != null) queue.add(TowerBuild.clear(old), null);
        else {
            // first use in this run: whatever a run before a restart left there goes
            Map<Long, BlockData> stale = new LinkedHashMap<>();
            BlockData air = Material.AIR.createBlockData();
            for (int x = -3; x <= TowerBuild.SIZE + 2; x++)
                for (int z = -9; z <= TowerBuild.SIZE + 2; z++)
                    for (int y = -8; y <= TowerBuild.H + 2; y++)
                        if (!world.getBlockAt(ox + x, oy + y, oz + z).getType().isAir()) stale.put(TowerBuild.key(ox + x, oy + y, oz + z), air);
            if (!stale.isEmpty()) queue.add(stale, null);
        }
        Map<Long, BlockData> blocks = TowerBuild.world(plan, ox, oy, oz);
        r.placed.put(cell, blocks);
        Room room = new Room(spec, plan, ox, oy, oz);
        queue.add(blocks, () -> {
            if (r.state == State.ENDED) return;
            Room prev = r.room;
            if (prev != null) unmark(prev);
            int prevCell = r.cell;
            r.room = room;
            r.cell = cell;
            enterRoom(r);
            // the room below goes once everyone is out of it
            if (prev != null) {
                Map<Long, BlockData> pb = r.placed.remove(prevCell);
                if (pb != null) Bukkit.getScheduler().runTaskLater(plugin, () -> queue.add(TowerBuild.clear(pb), null), 40L);
            }
        });
    }

    private Location entrance(Room room, int i) {
        Location l = room.at(TowerBuild.MID + 0.5 + (i % 2 == 0 ? -i / 2.0 : (i + 1) / 2.0) * 1.2, 1, TowerBuild.SIZE - 3.5);
        l.setYaw(180);
        return l;
    }

    private void enterRoom(Run r) {
        Room room = r.room;
        Spec s = room.spec;
        r.floorStart = System.currentTimeMillis();
        room.started = tick;
        r.afterBoss = false;
        int i = 0;
        boolean newPhase = r.pos() == 1 || r.floor == r.startFloor;
        for (Player p : r.online()) {
            Hero h = r.heroes.get(p.getUniqueId());
            // still on the death screen
            if (p.isDead()) p.spigot().respawn();
            if (h.dead) {
                // a fallen party member comes back for the next floor, with half health
                h.dead = false;
                p.setGameMode(GameMode.ADVENTURE);
                applyStats(p, r, h);
                p.setHealth(Math.max(1, maxHealth(p) / 2));
            }
            p.teleport(entrance(room, i++));
            p.setFallDistance(0);
            h.secondUsed = false;
            h.hurtThisFloor = false;
            h.chose = false;
            h.claimed = false;
            h.checkpoint = null;
            // a moment to look round before anything can hurt
            h.invulnUntil = tick + 30;
            if (newPhase && r.floor != r.startFloor) newGear(p, r, h);
            if (newPhase) kit(p, r, h);
            else refill(p, h);
            if (h.lv(Up.SHIELD) > 0) p.setAbsorptionAmount(Math.max(p.getAbsorptionAmount(), 6 + 4 * (h.lv(Up.SHIELD) - 1)));
            if (h.lv(Up.AEGIS) > 0) h.invulnUntil = tick + 80;
            String sub = kindName(p, s);
            p.showTitle(Title.title(Text.mm(s.theme().color + "<bold>" + tr(p, "PATRO ", "FLOOR ") + r.floor), Text.mm((newPhase ? s.theme().color + s.theme().name(Lang.of(p)) + " <dark_gray>· " : "") + "<gray>" + sub),
                    Title.Times.times(Duration.ofMillis(200), Duration.ofMillis(2200), Duration.ofMillis(500))));
            p.playSound(p.getLocation(), s.kind() == Kind.BOSS ? Sound.EVENT_RAID_HORN : Sound.BLOCK_IRON_DOOR_OPEN, s.kind() == Kind.BOSS ? 0.6f : 0.8f, 0.8f);
            say(p, roomHint(p, s), roomHintEn(s));
        }
        r.state = State.PLAY;
        room.lastSpawn = tick;
        furnish(r);
        if (newPhase) for (Player p : r.online()) p.sendMessage(Text.mm("  " + s.theme().color + "<italic>" + tr(p, storyCs(s.theme()), storyEn(s.theme()))));
        if (r.floor == r.startFloor && r.startFloor > 1) for (Player p : r.online())
            say(p, "Výtah: za přeskočené fáze máš <white>" + r.heroes.get(p.getUniqueId()).pending() + " vylepšení<gray> k výběru <dark_gray>(kniha v hotbaru)<gray>.",
                    "The lift: <white>" + r.heroes.get(p.getUniqueId()).pending() + " upgrades<gray> for the skipped phases are waiting <dark_gray>(the book in your hotbar)<gray>.");
        switch (s.kind()) {
            case WAVE -> {
                room.waves = r.phase() >= 2 ? 3 : 2;
                later(r, 40, () -> spawnWave(r));
            }
            case ELITE -> later(r, 30, () -> spawnElites(r));
            case MINIBOSS -> later(r, 40, () -> spawnBoss(r, false));
            case BOSS -> later(r, 60, () -> spawnBoss(r, true));
            case SURVIVAL -> {
                room.lasts = 20L * (35 + 5 * r.phase());
                room.endsAt = tick + room.lasts;
                room.nextHazard = tick + 100;
            }
            case TRAP -> {
                room.nextTrap = tick + 60;
                room.nextArrows = tick + 40;
            }
            case PUZZLE -> {
                room.puzzle = TowerPuzzle.make(s.puzzle(), world, room.at(0, 0, 0), room.plan, r.phase(), s.seed(), riddleHost(r, room), TowerFoe.TAG + "_mark");
                room.puzzle.start();
            }
            case PARKOUR -> {
            }
            case REWARD -> {
                openGate(r);
                String[][] what = {{"<green><bold>Léčení", "<green><bold>Healing"}, {"<gold><bold>Poklad", "<gold><bold>Treasure"}, {"<aqua><bold>Vzácné vylepšení", "<aqua><bold>Rare upgrade"}};
                TowerModels.Chest[] look = {TowerModels.Chest.HEAL, TowerModels.Chest.LEGENDARY, TowerModels.Chest.ARCANE};
                float[] faces = {-90, 0, 90};
                String[][] more = {{"plné zdraví a štít", "full health and a shield"}, {"coiny a střepy", "coins and shards"}, {"výběr ze tří", "a pick of three"}};
                for (int k = 0; k < room.plan.chests.size() && k < 3; k++) {
                    int[] c = room.plan.chests.get(k);
                    int en = readsCzech(r) ? 0 : 1;
                    room.prizes.add(new TowerProps.ChestView(world, room.at(c), look[k], faces[k], 1.3f, TowerFoe.TAG + "_mark"));
                    room.signs.add(sign(room.at(c[0] + 0.5, c[1] + 1.9, c[2] + 0.5), what[k][en] + "\n<reset><gray>" + more[k][en], 0.8f));
                }
            }
            case EVENT -> {
                openGate(r);
                if (s.event() == Event.CURSED) room.curse = new TowerProps.ChestView(world, room.at(room.plan.altar), TowerModels.Chest.CURSED, 0, 1.5f, TowerFoe.TAG + "_mark");
                if (s.event() == Event.MERCHANT && room.plan.altar != null) {
                    Location at = room.at(room.plan.altar);
                    at.setYaw(0);
                    room.merchant = world.spawn(at, org.bukkit.entity.WanderingTrader.class, x -> {
                        x.setAI(false);
                        x.setInvulnerable(true);
                        x.setPersistent(false);
                        x.setSilent(true);
                        x.setCollidable(false);
                        x.setDespawnDelay(0);
                        x.addScoreboardTag(TowerFoe.TAG);
                    });
                    room.signs.add(room.merchant);
                }
                if (room.plan.altar != null) room.signs.add(sign(room.at(room.plan.altar[0] + 0.5, room.plan.altar[1] + (s.event() == Event.MERCHANT ? 2.3 : 2.1), room.plan.altar[2] + 0.5),
                        "<gold><bold>" + kindName(readsCzech(r), s) + "\n<reset><gray>" + (readsCzech(r) ? "klikni" : "click"), 0.9f));
            }
        }
        updateBars(r);
    }

    private boolean readsCzech(Run r) {
        List<Player> on = r.online();
        return on.isEmpty() || cs(on.get(0));
    }

    /** Words in the air that turn to whoever reads them. */
    private Entity sign(Location at, String text, float size) {
        return world.spawn(at, org.bukkit.entity.TextDisplay.class, x -> {
            x.text(Text.mm(text));
            x.setBillboard(org.bukkit.entity.Display.Billboard.VERTICAL);
            x.setBackgroundColor(org.bukkit.Color.fromARGB(110, 0, 0, 0));
            x.setLineWidth(130);
            x.setBrightness(new org.bukkit.entity.Display.Brightness(15, 15));
            x.setTransformation(new org.bukkit.util.Transformation(new org.joml.Vector3f(), new org.joml.Quaternionf(), new org.joml.Vector3f(size, size, size), new org.joml.Quaternionf()));
            x.setPersistent(false);
            x.addScoreboardTag(TowerFoe.TAG);
        });
    }

    /** What waits on the next floor, written over both ways up (one can choose when they differ). */
    private void showWays(Run r) {
        Room room = r.room;
        boolean c = readsCzech(r);
        boolean two = kindsFor(r.seed, r.floor + 1).length > 1;
        for (int w = 0; w < 2; w++) {
            Spec s = specFor(r, r.floor + 1, w);
            int x = w == 0 ? TowerBuild.LEFT : TowerBuild.RIGHT;
            room.signs.add(sign(room.at(x + 0.5, 1.9, -6.3), "<gradient:#ff3b3b:#ffb03b><bold>" + kindName(c, s) + "</bold></gradient>\n<gray>" + wayText(c, s), 0.75f));
            Material icon = icon(s);
            String model = wayModel(s);
            if (model != null) room.view.add(world, room.at(0, 0, 0), TowerProps.Prop.spin(model, x + 0.5, 3.75, -6.3, model.endsWith("_shut") ? 0.8f : 0.7f, 2, 0.06));
            else room.signs.add(world.spawn(room.at(x + 0.5, 3.6, -6.3), org.bukkit.entity.ItemDisplay.class, d -> {
                d.setItemStack(new ItemStack(icon));
                d.setBillboard(org.bukkit.entity.Display.Billboard.VERTICAL);
                d.setItemDisplayTransform(org.bukkit.entity.ItemDisplay.ItemDisplayTransform.GUI);
                d.setBrightness(new org.bukkit.entity.Display.Brightness(15, 15));
                d.setTransformation(new org.bukkit.util.Transformation(new org.joml.Vector3f(), new org.joml.Quaternionf(), new org.joml.Vector3f(0.9f, 0.9f, 0.9f), new org.joml.Quaternionf()));
                d.setPersistent(false);
                d.addScoreboardTag(TowerFoe.TAG);
            }));
        }
        if (two) for (Player p : r.online()) {
            Spec a = specFor(r, r.floor + 1, 0), b = specFor(r, r.floor + 1, 1);
            say(p, "Za bránou se cesta dělí: <white>vlevo " + kindName(true, a) + "<gray>, <white>vpravo " + kindName(true, b) + "<gray>. Vyber si.",
                    "Behind the gate the way parts: <white>left " + kindName(false, a) + "<gray>, <white>right " + kindName(false, b) + "<gray>. Choose.");
        }
    }

    /** The model turning over a way up (null: a plain item says it better). */
    private static String wayModel(Spec s) {
        return switch (s.kind()) {
            case WAVE, ELITE -> "tw_swords";
            case MINIBOSS, BOSS -> "tw_bones";
            case PUZZLE -> s.puzzle().model;
            case REWARD -> "tw_chest_legendary_shut";
            case EVENT -> switch (s.event()) {
                case ALTAR -> "tw_chalice";
                case CURSED -> "tw_chest_cursed_shut";
                case FOUNTAIN -> "tw_basin";
                case MERCHANT -> null;
            };
            default -> null;
        };
    }

    /** What the tower remembers about a phase, said when one comes into it. */
    private static String storyCs(Theme t) {
        return switch (t) {
            case RUINS -> "Zdi citadely si pamatují poslední obléhání. Posádka odtud nikdy neodešla.";
            case CRYPT -> "Voda přišla přes noc. Mrtví od té doby nemají kde spát.";
            case FORGE -> "Výheň nikdy nevyhasla. Někdo tu pořád kove.";
            case ASTRAL -> "Hvězdáři hledali, kde věž končí. Našli jen další hvězdy.";
            case CROWN -> "Poslední síně. Koruna čeká na toho, kdo sem dojde živý.";
        };
    }

    private static String storyEn(Theme t) {
        return switch (t) {
            case RUINS -> "The citadel's walls remember the last siege. The garrison never left.";
            case CRYPT -> "The water came overnight. The dead have had nowhere to sleep since.";
            case FORGE -> "The furnace never went out. Somebody is still at the anvil.";
            case ASTRAL -> "The stargazers looked for the end of the tower. They only found more stars.";
            case CROWN -> "The last halls. The crown waits for whoever gets here alive.";
        };
    }

    /** What a boss says when it steps out. */
    private static String[] bark(Theme t, boolean boss) {
        return switch (t) {
            case RUINS -> boss ? new String[]{"Třicet let držím tuhle bránu. Neprojdeš ani ty.", "Thirty years I have held this gate. You won't pass it either."} : new String[]{"Stát! Kdo tam? ...Vlastně je to jedno.", "Halt! Who goes there? ...Never mind."};
            case CRYPT -> boss ? new String[]{"Slyšíš tu vodu? Volá tě jménem.", "Do you hear the water? It is calling your name."} : new String[]{"Jámu už pro tebe mám.", "I have a hole ready for you."};
            case FORGE -> boss ? new String[]{"Dobrá ocel se pozná v ohni. Ukaž, z čeho jsi!", "Fire tells good steel from bad. Show me what you are made of!"} : new String[]{"Mistr si nepřeje být rušen!", "The master is not to be disturbed!"};
            case ASTRAL -> boss ? new String[]{"Tvoje hvězda dnes zhasne. Spočítal jsem to.", "Your star goes out tonight. I have done the sums."} : new String[]{"Který z nás dvou je ten pravý?", "Which of us two is the real one?"};
            case CROWN -> boss ? new String[]{"Taky jsem kdysi jen stoupal. Teď jsem vrchol já.", "I was a climber once. Now I am the top."} : new String[]{"Za korunu!", "For the crown!"};
        };
    }

    private static Material icon(Spec s) {
        return switch (s.kind()) {
            case WAVE -> Material.IRON_SWORD;
            case ELITE -> Material.DIAMOND_SWORD;
            case MINIBOSS -> Material.SKELETON_SKULL;
            case BOSS -> Material.WITHER_SKELETON_SKULL;
            case TRAP -> Material.BLAZE_POWDER;
            case PARKOUR -> Material.FEATHER;
            case PUZZLE -> Material.AMETHYST_SHARD;
            case SURVIVAL -> Material.CLOCK;
            case REWARD -> Material.CHEST;
            case EVENT -> switch (s.event()) {
                case ALTAR -> Material.REDSTONE;
                case MERCHANT -> Material.EMERALD;
                case CURSED -> Material.ENDER_CHEST;
                case FOUNTAIN -> Material.WATER_BUCKET;
            };
        };
    }

    /** What a way costs and gives, in a line. */
    private static String wayText(boolean c, Spec s) {
        return switch (s.kind()) {
            case WAVE -> c ? "boj · coiny a vylepšení" : "a fight · coins and an upgrade";
            case ELITE -> c ? "těžký boj · střepy a vzácné vylepšení" : "a hard fight · shards and a rare upgrade";
            case SURVIVAL -> c ? "vydrž do konce času · střepy a vylepšení" : "hold out · shards and an upgrade";
            case MINIBOSS -> c ? "těžký souboj" : "a hard duel";
            case BOSS -> c ? "strážce fáze" : "the keeper of the phase";
            case TRAP, PARKOUR -> c ? "bez boje · střepy a vylepšení" : "no fight · shards and an upgrade";
            case PUZZLE -> c ? "hádanka · střepy a vylepšení" : "a riddle · shards and an upgrade";
            case REWARD -> c ? "klid · 1 ze 3 truhel" : "quiet · 1 of 3 chests";
            case EVENT -> switch (s.event()) {
                case ALTAR -> c ? "klid · srdce za epické vylepšení" : "quiet · hearts for an epic upgrade";
                case MERCHANT -> c ? "klid · nákup za coiny" : "quiet · shopping for coins";
                case CURSED -> c ? "risk · legenda, nebo past" : "a gamble · a legend or a trap";
                case FOUNTAIN -> c ? "klid · léčení a vylepšení" : "quiet · healing and an upgrade";
            };
        };
    }

    private String kindName(Player p, Spec s) {
        return kindName(cs(p), s);
    }

    private static String kindName(boolean c, Spec s) {
        return switch (s.kind()) {
            case WAVE -> c ? "Vlny nepřátel" : "Enemy waves";
            case ELITE -> c ? "Elitní nepřátelé" : "Elite enemies";
            case MINIBOSS -> (c ? "Miniboss: " : "Mini-boss: ") + (c ? TowerFoe.miniboss(s.theme()).cs() : TowerFoe.miniboss(s.theme()).en());
            case BOSS -> (c ? "Boss: " : "Boss: ") + (c ? TowerFoe.boss(s.theme()).cs() : TowerFoe.boss(s.theme()).en());
            case TRAP -> c ? "Chodba pastí" : "Trap corridor";
            case PARKOUR -> c ? "Propast" : "The chasm";
            case PUZZLE -> c ? s.puzzle().cs : s.puzzle().en;
            case SURVIVAL -> c ? "Přežij!" : "Survive!";
            case REWARD -> c ? "Pokladnice" : "Treasury";
            case EVENT -> switch (s.event()) {
                case ALTAR -> c ? "Oltář krve" : "Blood altar";
                case MERCHANT -> c ? "Potulný obchodník" : "Wandering merchant";
                case CURSED -> c ? "Prokletá truhla" : "Cursed chest";
                case FOUNTAIN -> c ? "Pramen života" : "Spring of life";
            };
        };
    }

    private String roomHint(Player p, Spec s) {
        return switch (s.kind()) {
            case WAVE, ELITE -> "Poraz všechny nepřátele, pak se otevře severní brána.";
            case MINIBOSS, BOSS -> "Sleduj zemi: každý útok bosse se předem ukáže.";
            case TRAP -> "Projdi chodbou k desce na konci. Rošt, který se rozsvítí oranžově, za chvíli vzplane - druhá půlka je bezpečná.";
            case PARKOUR -> "Přeskákej propast k severnímu břehu. Zlatý blok je checkpoint.";
            case PUZZLE -> switch (s.puzzle()) {
                case CRYSTALS -> "Krystaly zahrají melodii. Zahraj ji po nich klikáním ve stejném pořadí.";
                case RUNES -> "Zapamatuj si, který kámen nese kterou runu. Pak hledej tu, kterou ukáže střed.";
                case MIRRORS -> "Klikáním otáčej zrcadla, až světlo dojde do lampy u brány.";
            };
            case SURVIVAL -> "Vydrž, dokud nedoběhne čas.";
            case REWARD -> "Vyber si jednu truhlu a pokračuj severní branou.";
            case EVENT -> "Klikni doprostřed místnosti, nebo pokračuj severní branou.";
        };
    }

    private String roomHintEn(Spec s) {
        return switch (s.kind()) {
            case WAVE, ELITE -> "Defeat every enemy, then the north gate opens.";
            case MINIBOSS, BOSS -> "Watch the ground: every boss attack shows itself first.";
            case TRAP -> "Get down the corridor to the plate at its end. A grate that glows orange is about to burn - the other half is safe.";
            case PARKOUR -> "Jump across the chasm to the north ledge. The gold block is a checkpoint.";
            case PUZZLE -> switch (s.puzzle()) {
                case CRYSTALS -> "The crystals play a tune. Click them in the same order to play it back.";
                case RUNES -> "Remember which stone carries which rune. Then find the one the middle shows.";
                case MIRRORS -> "Click the mirrors to turn them until the light gets into the lamp by the gate.";
            };
            case SURVIVAL -> "Hold out until the time runs out.";
            case REWARD -> "Pick one chest and go on through the north gate.";
            case EVENT -> "Click what stands in the middle, or go on through the north gate.";
        };
    }

    private void later(Run r, long ticks, Runnable job) {
        Room room = r.room;
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (r.state != State.ENDED && r.room == room) job.run();
        }, ticks);
    }

    // ================================================================ enemies

    private int partyExtra(Run r) {
        return Math.max(0, r.alive().size() - 1);
    }

    private List<int[]> spawnSpots(Run r, int n) {
        List<int[]> all = new ArrayList<>(r.room.plan.spawns);
        Collections.shuffle(all, r.rnd);
        List<int[]> out = new ArrayList<>();
        List<Player> ps = r.alive();
        for (int[] s : all) {
            if (out.size() >= n) break;
            Location l = r.room.at(s);
            boolean near = false;
            for (Player p : ps) if (p.getLocation().distanceSquared(l) < 36) near = true;
            if (!near) out.add(s);
        }
        for (int[] s : all) if (out.size() < n) out.add(s);
        return out;
    }

    /** A foe's health made smaller or bigger (the waves). */
    private void scale(TowerFoe f, double k) {
        AttributeInstance a = f.body.getAttribute(Attribute.MAX_HEALTH);
        if (a == null || Math.abs(k - 1) < 0.01) return;
        double hp = Math.max(4, Math.min(1024, a.getBaseValue() * k));
        a.setBaseValue(hp);
        f.body.setHealth(hp);
        f.maxHealth = hp;
    }

    private TowerFoe addFoe(Run r, TowerFoe f) {
        // more players: tougher enemies
        int extra = partyExtra(r);
        if (extra > 0) {
            AttributeInstance a = f.body.getAttribute(Attribute.MAX_HEALTH);
            if (a != null) {
                double hp = Math.min(1024, a.getBaseValue() * (1 + 0.45 * extra));
                a.setBaseValue(hp);
                f.body.setHealth(hp);
                f.maxHealth = hp;
            }
        }
        r.room.foes.add(f);
        r.room.spawned++;
        r.room.lastSpawn = f.lastAction = tick;
        byFoe.put(f.body.getUniqueId(), r);
        // elites (and from the forge on now and then a common one) come with a trait that asks for tactics
        if (f.rank == Rank.ELITE || f.rank == Rank.NORMAL && r.phase() >= 2 && r.rnd.nextInt(100) < 8 + 3 * r.phase()) giveTrait(r, f);
        Location l = f.body.getLocation();
        world.spawnParticle(Particle.LARGE_SMOKE, l.clone().add(0, 1, 0), 20, 0.3, 0.6, 0.3, 0.02);
        world.spawnParticle(Particle.SOUL_FIRE_FLAME, l, 15, 0.4, 0.1, 0.4, 0.02);
        world.playSound(l, Sound.ENTITY_EVOKER_PREPARE_SUMMON, 0.6f, 1.2f);
        return f;
    }

    private void giveTrait(Run r, TowerFoe f) {
        TowerFoe.Trait[] all = TowerFoe.Trait.values();
        TowerFoe.Trait t = all[r.rnd.nextInt(all.length)];
        // no commander or healer alone in a room: they only matter with others around
        if ((t == TowerFoe.Trait.COMMANDER || t == TowerFoe.Trait.HEALER) && r.room.foes.size() < 2 && f.rank == Rank.NORMAL) t = TowerFoe.Trait.ARMOURED;
        f.trait = t;
        net.kyori.adventure.text.Component name = f.body.customName();
        if (name == null) name = Text.mm("<gray>" + f.name);
        f.body.customName(name.append(Text.mm(" <dark_gray>[" + t.color + t.cs + "<dark_gray>]")));
        f.body.setCustomNameVisible(true);
        if (t == TowerFoe.Trait.COMMANDER || t == TowerFoe.Trait.HEALER) f.body.setGlowing(true);
        if (r.seenTraits.add(t)) {
            TowerFoe.Trait tt = t;
            for (Player p : r.online()) {
                say(p, "<yellow>⚠ " + tt.color + "<bold>" + tt.cs + "</bold><gray>: " + tt.tipCs, "<yellow>⚠ " + tt.color + "<bold>" + tt.en + "</bold><gray>: " + tt.tipEn);
                p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_BELL, 0.8f, 0.7f);
            }
        }
    }

    /** A trait's effect on a hero's hit (and on the others while a commander stands). */
    private double traitMult(Run r, TowerFoe f, boolean arrow) {
        double m = 1;
        if (f.trait == TowerFoe.Trait.ARMOURED) m *= arrow ? 1.3 : 0.4;
        if (f.trait == TowerFoe.Trait.WARDED && !arrow) m *= 1.15;
        if (f.trait != TowerFoe.Trait.COMMANDER)
            for (TowerFoe o : r.room.foes) if (o != f && o.trait == TowerFoe.Trait.COMMANDER && o.alive()) {
                m *= 0.6;
                break;
            }
        return m;
    }

    /** Healers heal every three seconds; shown by a line of hearts. */
    private void traitTick(Run r, TowerFoe f) {
        if (f.trait != TowerFoe.Trait.HEALER || tick % 60 != 0) return;
        Location at = f.body.getLocation();
        for (TowerFoe o : r.room.foes) {
            if (o == f || !o.alive() || o.body.getLocation().distanceSquared(at) > 64) continue;
            double hp = Math.min(o.maxHealth, o.body.getHealth() + o.maxHealth * 0.12);
            o.body.setHealth(Math.min(hp, o.body.getAttribute(Attribute.MAX_HEALTH).getValue()));
            org.bukkit.util.Vector d = o.body.getLocation().toVector().subtract(at.toVector());
            for (double s = 0; s <= 1; s += 0.15) world.spawnParticle(Particle.HAPPY_VILLAGER, at.clone().add(0, 1.2, 0).add(d.clone().multiply(s)), 1, 0, 0, 0, 0);
            world.spawnParticle(Particle.HEART, o.body.getLocation().add(0, 2, 0), 2, 0.3, 0.2, 0.3, 0);
        }
        world.playSound(at, Sound.BLOCK_AMETHYST_BLOCK_CHIME, 0.8f, 1.4f);
    }

    /** A volatile foe's death: a red ring for a second and a half, then the blast. */
    private void volatileBlast(Run r, Location at) {
        for (int i = 0; i < 30; i += 5) {
            int k = i;
            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                for (int a = 0; a < 32; a++) {
                    double ang = Math.PI * 2 * a / 32;
                    world.spawnParticle(Particle.DUST, at.clone().add(Math.cos(ang) * 3.5, 0.2, Math.sin(ang) * 3.5), 1, 0, 0, 0, 0, new Particle.DustOptions(org.bukkit.Color.RED, 1.6f));
                }
                world.playSound(at, Sound.ENTITY_TNT_PRIMED, 0.6f, 1f + k * 0.02f);
            }, i);
        }
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (r.state == State.ENDED) return;
            world.spawnParticle(Particle.EXPLOSION_EMITTER, at, 1);
            world.playSound(at, Sound.ENTITY_GENERIC_EXPLODE, 1f, 1f);
            for (Player p : r.alive())
                if (p.getLocation().distanceSquared(at) <= 3.5 * 3.5) {
                    hit(r, null, p, 2 * TowerFoe.hazard(r.phase(), r.ascension()));
                    p.setVelocity(away(at, p.getLocation(), 0.8, 0.4));
                }
        }, 30L);
    }

    /** A push away from a place (safe when both are the same spot). */
    private static Vector away(Location from, Location to, double flat, double up) {
        Vector v = to.toVector().subtract(from.toVector()).setY(0);
        if (v.lengthSquared() < 0.0001) return new Vector(0, up, 0);
        return v.normalize().multiply(flat).setY(up);
    }

    /** Damage of its own over time (venom): past the hurt immunity, so it never takes a hero's next hit away. */
    private void drain(Run r, TowerFoe f, Player by, double dmg) {
        LivingEntity b = f.body;
        world.spawnParticle(Particle.ITEM_SLIME, b.getLocation().add(0, 1, 0), 4, 0.3, 0.4, 0.3, 0);
        if (b.getHealth() - dmg <= 0) killed(r, f, by);
        else b.setHealth(b.getHealth() - dmg);
    }

    private void spawnWave(Run r) {
        Room room = r.room;
        int phase = r.phase(), asc = r.ascension();
        // the first wave is small and gentle, every next one bigger and tougher, the last one the hardest
        boolean last = room.wave == room.waves - 1;
        double stage = room.waves <= 1 ? 1 : room.wave / (double) (room.waves - 1);
        int count = 2 + phase / 2 + room.wave + partyExtra(r) + (r.pos() >= 4 ? 1 : 0);
        int fighters = Math.min(count, room.wave == 0 ? (phase >= 3 ? 1 : 0) : 1 + (phase >= 2 ? 1 : 0) + (last && phase >= 3 ? 1 : 0));
        DuelBot.Level lvl = TowerFoe.level(phase, r.pos(), asc, Rank.NORMAL);
        if (room.wave == 0 && lvl.ordinal() > 0) lvl = DuelBot.Level.values()[lvl.ordinal() - 1];
        if (last && phase >= 1 && lvl.ordinal() < 4) lvl = DuelBot.Level.values()[lvl.ordinal() + 1];
        double hpScale = 0.8 + 0.3 * stage;
        List<int[]> spots = spawnSpots(r, count);
        TowerFoe.Fighter[] fs = TowerFoe.fighters(r.theme());
        EntityType[] mobs = TowerFoe.mobs(r.theme());
        for (int i = 0; i < spots.size(); i++) {
            Location at = room.at(spots.get(i));
            if (i < fighters) {
                TowerFoe.Fighter f = fs[r.rnd.nextInt(fs.length)];
                scale(addFoe(r, TowerFoe.fighter(world, at, f, lvl, Rank.NORMAL, phase, r.floor, asc, r.rnd, null, null)), hpScale);
            } else {
                // the last wave brings an elite monster along
                Rank rank = last && i == spots.size() - 1 && phase >= 1 ? Rank.ELITE : Rank.NORMAL;
                scale(addFoe(r, TowerFoe.mob(world, at, mobs[r.rnd.nextInt(mobs.length)], rank, phase, r.floor, asc)), hpScale);
            }
        }
        room.wave++;
        room.nextWave = 0;
        for (Player p : r.online())
            p.sendActionBar(Text.mm(tr(p, (last ? "<dark_red><bold>Poslední vlna! " : "<red>Vlna ") + room.wave + "/" + room.waves + " <gray>(" + count + " nepřátel)",
                    (last ? "<dark_red><bold>Final wave! " : "<red>Wave ") + room.wave + "/" + room.waves + " <gray>(" + count + " enemies)")));
    }

    private void spawnElites(Run r) {
        Room room = r.room;
        int phase = r.phase(), asc = r.ascension();
        TowerFoe.Fighter[] fs = TowerFoe.fighters(r.theme());
        EntityType[] mobs = TowerFoe.mobs(r.theme());
        List<int[]> spots = spawnSpots(r, 5);
        int elites = 1 + (phase >= 3 ? 1 : 0);
        int k = 0;
        for (int i = 0; i < elites; i++)
            addFoe(r, TowerFoe.fighter(world, room.at(spots.get(k++ % spots.size())), fs[r.rnd.nextInt(fs.length)], TowerFoe.level(phase, r.pos(), asc, Rank.ELITE), Rank.ELITE, phase, r.floor, asc, r.rnd, null, null));
        if (phase >= 1) addFoe(r, TowerFoe.mob(world, room.at(spots.get(k++ % spots.size())), mobs[r.rnd.nextInt(mobs.length)], Rank.ELITE, phase, r.floor, asc));
        for (int i = 0; i < 2; i++) addFoe(r, TowerFoe.mob(world, room.at(spots.get(k++ % spots.size())), mobs[r.rnd.nextInt(mobs.length)], Rank.NORMAL, phase, r.floor, asc));
    }

    private void spawnBoss(Run r, boolean boss) {
        Room room = r.room;
        int phase = r.phase(), asc = r.ascension();
        TowerFoe.BossDef def = boss ? TowerFoe.boss(r.theme()) : TowerFoe.miniboss(r.theme());
        Rank rank = boss ? Rank.BOSS : Rank.MINIBOSS;
        // (an anteroom's mini-boss waits where its hall is open, a boss on its own ground)
        Location at = room.at(room.plan.boss);
        at.setYaw(0);
        TowerFoe f = TowerFoe.fighter(world, at, def.fighter(), TowerFoe.level(phase, r.pos(), asc, rank), rank, phase, r.floor, asc, r.rnd, def.cs(), def.skin());
        Collections.addAll(f.abilities, def.abilities());
        // the first move comes after a few seconds of plain fighting
        for (int i = 0; i < f.cooldown.length; i++) f.cooldown[i] = tick + 80 + i * 40L;
        addFoe(r, f);
        world.strikeLightningEffect(at);
        world.spawnParticle(Particle.EXPLOSION_EMITTER, at, 1);
        for (Player p : r.online()) {
            p.showTitle(Title.title(Text.mm(r.theme().color + "<bold>" + PackIcons.title(cs(p) ? def.cs().toUpperCase() : def.en().toUpperCase())),
                    Text.mm(tr(p, boss ? "<gray>Strážce této fáze" : "<gray>Silný protivník", boss ? "<gray>Keeper of this phase" : "<gray>A strong opponent")),
                    Title.Times.times(Duration.ofMillis(200), Duration.ofSeconds(2), Duration.ofMillis(500))));
            p.playSound(p.getLocation(), boss ? Sound.ENTITY_WITHER_SPAWN : Sound.ENTITY_RAVAGER_ROAR, 0.6f, 1f);
            String[] say = bark(r.theme(), boss);
            p.sendMessage(Text.mm("  " + r.theme().color + "<bold>" + (cs(p) ? def.cs() : def.en()) + "</bold><dark_gray>: <white><italic>" + tr(p, "„" + say[0] + "“", "\"" + say[1] + "\"")));
        }
        if (!boss || phase < 1) return;
        // bosses come with guards from the second phase on
        EntityType[] mobs = TowerFoe.mobs(r.theme());
        for (int[] s : spawnSpots(r, 1 + phase / 2)) addFoe(r, TowerFoe.mob(world, room.at(s), mobs[r.rnd.nextInt(mobs.length)], Rank.NORMAL, phase, r.floor, asc));
    }

    private void removeFoe(Run r, TowerFoe f) {
        r.room.foes.remove(f);
        byFoe.remove(f.body.getUniqueId());
        f.remove();
    }

    private TowerFoe foeOf(Entity e) {
        Run r = byFoe.get(e.getUniqueId());
        if (r == null || r.room == null) return null;
        for (TowerFoe f : r.room.foes) if (f.body.getUniqueId().equals(e.getUniqueId())) return f;
        return null;
    }

    /** A foe is down: its coins to the one who killed it (a boss's to everyone). */
    private void killed(Run r, TowerFoe f, Player killer) {
        Location l = f.body.getLocation();
        removeFoe(r, f);
        if (f.trait == TowerFoe.Trait.VOLATILE) volatileBlast(r, l.clone());
        // with the leader down the rest give up
        if (f.rank == Rank.BOSS || f.rank == Rank.MINIBOSS) for (TowerFoe o : new ArrayList<>(r.room.foes)) {
            if (o.alive()) world.spawnParticle(Particle.LARGE_SMOKE, o.body.getLocation().add(0, 1, 0), 20, 0.3, 0.6, 0.3, 0.02);
            removeFoe(r, o);
        }
        world.spawnParticle(Particle.POOF, l.clone().add(0, 1, 0), 25, 0.3, 0.6, 0.3, 0.04);
        world.playSound(l, f.bot != null ? Sound.ENTITY_PLAYER_DEATH : Sound.ENTITY_GENERIC_DEATH, 0.7f, 1f);
        int phase = r.phase();
        double coins = switch (f.rank) {
            case NORMAL -> f.bot != null ? 2 : 1;
            case ELITE -> 6;
            case MINIBOSS -> 20 + 4 * phase;
            case BOSS -> 30 + 20 * phase;
        } * (1 + 0.5 * r.ascension());
        double shards = switch (f.rank) {
            case NORMAL -> 0;
            case ELITE -> 2;
            case MINIBOSS -> 6;
            case BOSS -> 12 + 4 * phase;
        } * (1 + r.ascension());
        if (shards > 0) for (Player p : r.online()) {
            r.heroes.get(p.getUniqueId()).shards += shards;
            p.sendActionBar(Text.mm("<aqua>+" + Math.round(shards) + " ⬢ " + tr(p, "střepů věže", "tower shards")));
        }
        if (f.rank == Rank.BOSS || f.rank == Rank.MINIBOSS) {
            for (Player p : r.online()) r.heroes.get(p.getUniqueId()).pot += coins;
            if (f.rank == Rank.BOSS) {
                r.bosses++;
                for (Player p : r.online()) {
                    data.of(p).bosses++;
                    p.showTitle(Title.title(Text.mm("<gold><bold>" + PackIcons.title(tr(p, "BOSS PORAŽEN", "BOSS DEFEATED"))), Text.mm("<gray>" + f.name),
                            Title.Times.times(Duration.ofMillis(200), Duration.ofSeconds(3), Duration.ofMillis(600))));
                    Sfx.play(p, Sfx.VICTORY, 0.8f, 1f);
                }
                world.spawnParticle(Particle.TOTEM_OF_UNDYING, l.clone().add(0, 1, 0), 120, 0.6, 1, 0.6, 0.5);
                plugin.discord().gameLog("🗼 `[Roguelike Tower]` " + String.join(", ", r.online().stream().map(Player::getName).toList()) + " porazil(a) bosse **" + f.name + "** (patro " + r.floor + ")");
            }
        } else if (killer != null) {
            Hero h = r.heroes.get(killer.getUniqueId());
            if (h != null) h.pot += coins;
        }
        if (killer != null) {
            Hero h = r.heroes.get(killer.getUniqueId());
            if (h != null) {
                h.kills++;
                data.of(killer).kills++;
                if (h.lv(Up.MIDAS) > 0) heal(killer, 2);
            }
        }
        data.markDirty();
    }

    // ================================================================ every tick

    private void tick() {
        tick++;
        for (Run r : new ArrayList<>(runs)) {
            if (r.state == State.ENDED || r.room == null) continue;
            Room room = r.room;
            List<Player> alive = r.alive();
            room.view.tick(tick);
            if (room.puzzle != null) room.puzzle.tick(tick);
            // the fighters' bodies: every tick, like Duels
            for (TowerFoe f : new ArrayList<>(room.foes)) {
                if (f.bot == null) continue;
                if (!f.alive()) continue;
                Player t = f.nearest(alive);
                if ((tick + f.body.getEntityId()) % 5 == 0) f.bot.guide = guide(room, f, t);
                f.bot.tick(t, t == null ? -1000 : swings.getOrDefault(t.getUniqueId(), -1000L));
            }
            if (tick % 5 != 0) continue;
            for (Player p : r.online()) heroTick(r, p);
            if (r.state == State.PLAY) roomTick(r, alive);
            if (r.state == State.CHOOSE && tick >= r.chooseUntil) {
                for (Player p : r.online()) {
                    Hero h = r.heroes.get(p.getUniqueId());
                    if (!h.chose && h.offer != null && !h.offer.isEmpty()) pick(p, r, h, h.offer.get(0));
                }
                allChose(r);
            }
            if (tick % 10 == 0) updateBars(r);
            if (tick % 20 == 0) for (Player p : r.online()) plugin.lobby().refreshSidebar(p);
            if (tick % 10 == 0) ambience(r);
        }
    }

    /**
     * Where a fighter should walk when it can't just go for the hero: round the columns and the walls between them.
     * Null when it sees the hero and the way is free (or it is an archer with a clear shot) - then its own head decides.
     */
    private double[] guide(Room room, TowerFoe f, Player t) {
        if (t == null) return null;
        Location a = f.body.getLocation(), b = t.getLocation();
        double ax = room.lx(a), ay = a.getY() - room.oy, az = room.lz(a), bx = room.lx(b), by = b.getY() - room.oy, bz = room.lz(b);
        Location eye = f.body.getEyeLocation();
        Vector d = t.getEyeLocation().toVector().subtract(eye.toVector());
        double len = d.length();
        boolean sees = len < 0.5 || world.rayTraceBlocks(eye, d.multiply(1 / len), len, org.bukkit.FluidCollisionMode.NEVER, true) == null;
        if (sees && (len < 3 || f.shoots() || room.nav().straight(ax, ay, az, bx, by, bz))) return null;
        double[] go = room.nav().next(ax, ay, az, room.flow(t));
        return go == null ? null : new double[]{go[0] + room.ox, go[1] + room.oy, go[2] + room.oz};
    }

    private void heroTick(Run r, Player p) {
        Hero h = r.heroes.get(p.getUniqueId());
        if (h == null) return;
        // a ranked run stays fair: no creative, no flying given by the team
        if (r.ranked && !h.dead && (p.getGameMode() != GameMode.ADVENTURE || p.isFlying() && h.lv(Up.JUMP) == 0)) {
            r.ranked = false;
            say(p, "<red>Run už není na žebříčku (změněný herní režim).", "<red>This run is no longer ranked (game mode changed).");
        }
        if (h.dead) return;
        if (p.getFoodLevel() != 17) p.setFoodLevel(17);
        // the shield is always there (a teleport, a new phase or a full inventory must never lose it)
        ensureShield(p);
        int regen = h.lv(Up.REGEN);
        if ((regen > 0 || h.klass == TowerData.Klass.ALCHEMIST) && tick >= h.regenAt) {
            h.regenAt = tick + (regen == 0 ? 160 : regen == 1 ? 120 : regen == 2 ? 80 : 60);
            heal(p, 1);
        }
        if (h.lv(Up.JUMP) > 0 && p.isOnGround() && !p.getAllowFlight()) p.setAllowFlight(true);
        if (h.lv(Up.AEGIS) > 0 && !p.hasPotionEffect(PotionEffectType.RESISTANCE))
            p.addPotionEffect(new PotionEffect(PotionEffectType.RESISTANCE, PotionEffect.INFINITE_DURATION, 0, false, false, true));
        Room room = r.room;
        Location l = p.getLocation();
        // out of the room somehow (a glitch, a pearl): back to the entrance
        if (r.state != State.BUILDING && !room.inside(l) && p.getGameMode() != GameMode.SPECTATOR) {
            p.teleport(entrance(room, 0));
            return;
        }
        double lz = room.lz(l), ly = l.getY() - room.oy;
        // the chasm catches everyone at any time, also the ones still jumping when the gate is open already
        if (room.spec.kind() == Kind.PARKOUR && ly < -1.5 && (r.state == State.READY || r.state == State.CHOOSE)) {
            Location back = room.at(TowerBuild.MID + 0.5, 1, 4.5);
            back.setYaw(180);
            p.teleport(back);
            p.setFallDistance(0);
            p.setFireTicks(0);
            return;
        }
        if (room.spec.kind() == Kind.PARKOUR && r.state == State.PLAY) {
            int[] cp = room.plan.checkpoint;
            if (cp != null && h.checkpoint == null && Math.abs(room.lx(l) - cp[0] - 0.5) < 1.8 && Math.abs(lz - cp[2] - 0.5) < 1.2 && Math.abs(ly - cp[1]) < 0.6) {
                h.checkpoint = cp;
                p.playSound(l, Sound.BLOCK_NOTE_BLOCK_BELL, 0.8f, 1.6f);
                p.sendActionBar(Text.mm(tr(p, "<gold>Checkpoint!", "<gold>Checkpoint!")));
            }
            if (ly < -1.5) {
                Location back = h.checkpoint != null ? room.at(h.checkpoint) : entrance(room, 0);
                back.setYaw(180);
                p.teleport(back);
                p.setFallDistance(0);
                p.setFireTicks(0);
                special = true;
                try {
                    p.damage(2 + 0.5 * r.phase());
                } finally {
                    special = false;
                }
                h.hurtThisFloor = true;
            } else if (lz < 6.5 && ly >= 0.5 && p.isOnGround()) clear(r);
        }
        if (room.spec.kind() == Kind.TRAP && r.state == State.PLAY && lz < 5) clear(r);
        boolean inVestibule = lz < -0.5;
        // treasuries and events: walking on is the end of the room
        if (inVestibule && r.state == State.PLAY && (room.spec.kind() == Kind.REWARD || room.spec.kind() == Kind.EVENT) && !room.ambush) clear(r);
        // one of the two ways up, left or right of the pier
        if (r.state == State.READY && lz < TowerBuild.WAY_Z) advance(r, room.lx(l) < TowerBuild.MID + 0.5 ? 0 : 1);
    }

    private void roomTick(Run r, List<Player> alive) {
        Room room = r.room;
        // foes that left the room (an enderman's jump, a knock into a pit): back in
        for (TowerFoe f : new ArrayList<>(room.foes)) {
            // (the leader fell a moment ago and the rest with it)
            if (!room.foes.contains(f)) continue;
            if (!f.alive()) {
                removeFoe(r, f);
                continue;
            }
            Location fl = f.body.getLocation();
            // one that neither hurt nor was hurt for half a minute is stuck or hiding: it comes back into the fight
            boolean idle = tick - f.lastAction > 600 && f.rank != Rank.BOSS;
            if (!room.inside(fl) || fl.getY() < room.oy - 3 || tick % 10 == 0 && room.lost(f.body) || idle) {
                List<int[]> s = spawnSpots(r, 1);
                if (!s.isEmpty()) f.body.teleport(room.at(s.get(0)));
                f.lastAction = tick;
            }
            if (f.poison > 0 && tick % 20 == 0) {
                if (tick > f.poisonUntil) f.poison = 0;
                else {
                    drain(r, f, f.poisoner == null ? null : Bukkit.getPlayer(f.poisoner), f.poison * (1 + 0.5 * r.phase()));
                    if (!room.foes.contains(f)) continue;
                }
            }
            f.aim(alive);
            traitTick(r, f);
            if (!f.abilities.isEmpty()) bossTick(r, f, alive);
        }
        // the last ones are easy to find
        if (tick % 20 == 0 && room.foes.size() <= 2 && tick - room.lastSpawn > 160) for (TowerFoe f : room.foes) f.body.setGlowing(true);
        Kind k = room.spec.kind();
        switch (k) {
            case WAVE -> {
                if (room.spawned > 0 && room.foes.isEmpty()) {
                    if (room.wave >= room.waves) clear(r);
                    // a breath between the waves
                    else if (room.nextWave == 0) {
                        room.nextWave = tick + 50;
                        for (Player p : r.online()) p.sendActionBar(Text.mm(tr(p, "<yellow>Vlna poražena. Další přichází...", "<yellow>Wave beaten. The next one is coming...")));
                    } else if (tick >= room.nextWave) spawnWave(r);
                }
            }
            case ELITE, MINIBOSS, BOSS -> {
                if (room.spawned > 0 && room.foes.isEmpty()) clear(r);
            }
            case EVENT -> {
                if (room.ambush && room.foes.isEmpty()) {
                    room.ambush = false;
                    openGate(r);
                    for (Player p : r.online()) offer(p, r, r.heroes.get(p.getUniqueId()), Rarity.RARE, tr(p, "Přepadení odraženo", "Ambush beaten"));
                }
            }
            case SURVIVAL -> survivalTick(r, alive);
            case TRAP -> trapTick(r, alive);
            default -> {
            }
        }
    }

    private void survivalTick(Run r, List<Player> alive) {
        Room room = r.room;
        if (tick >= room.endsAt) {
            for (TowerFoe f : new ArrayList<>(room.foes)) {
                world.spawnParticle(Particle.POOF, f.body.getLocation().add(0, 1, 0), 15, 0.3, 0.5, 0.3, 0.03);
                removeFoe(r, f);
            }
            clear(r);
            return;
        }
        int cap = 3 + (r.phase() + 1) / 2 + partyExtra(r) * 2;
        if (tick % 50 == 0 && room.foes.size() < cap && room.endsAt - tick > 100) {
            int phase = r.phase(), asc = r.ascension();
            List<int[]> s = spawnSpots(r, 1);
            if (!s.isEmpty()) {
                if (r.rnd.nextInt(4) == 0) {
                    TowerFoe.Fighter[] fs = TowerFoe.fighters(r.theme());
                    addFoe(r, TowerFoe.fighter(world, room.at(s.get(0)), fs[r.rnd.nextInt(fs.length)], TowerFoe.level(phase, r.pos(), asc, Rank.NORMAL), Rank.NORMAL, phase, r.floor, asc, r.rnd, null, null));
                } else {
                    EntityType[] mobs = TowerFoe.mobs(r.theme());
                    addFoe(r, TowerFoe.mob(world, room.at(s.get(0)), mobs[r.rnd.nextInt(mobs.length)], Rank.NORMAL, phase, r.floor, asc));
                }
            }
        }
        // lightning from the ceiling: the circle first, then the strike
        if (tick >= room.nextHazard && !alive.isEmpty()) {
            room.nextHazard = tick + Math.max(50, 100 - r.phase() * 10);
            Player t = alive.get(r.rnd.nextInt(alive.size()));
            Location c = t.getLocation().clone();
            c.setY(Math.floor(c.getY()));
            double str = TowerFoe.hazard(r.phase(), r.ascension());
            telegraph(r, 30, 4, () -> TowerFoe.ring(world, c, 2.4, TowerFoe.WHITE), () -> {
                world.strikeLightningEffect(c);
                for (Player p : r.alive()) if (p.getLocation().distanceSquared(c) < 2.4 * 2.4) hit(r, null, p, 1.3 * str);
            });
        }
    }

    private void trapTick(Run r, List<Player> alive) {
        Room room = r.room;
        if (tick >= room.nextTrap) {
            room.nextTrap = tick + Math.max(44, 64 - r.phase() * 5);
            int turn = room.trapTurn++;
            // the halves of every grate burn in turns, neighbours the other way round; from the crypts on every third
            // time every other grate burns whole (the floor between the grates is always safe)
            boolean whole = r.phase() >= 1 && turn % 3 == 2;
            List<int[]> hot = new ArrayList<>();
            for (int[] v : room.plan.vents) if (whole ? (v[3] + turn / 3) % 2 == 0 : v[4] == 2 || v[4] == (v[3] + turn) % 2) hot.add(v);
            for (Player p : alive) p.playSound(p.getLocation(), Sound.BLOCK_LAVA_EXTINGUISH, 0.5f, 1.5f);
            telegraph(r, 26, 4, () -> {
                for (int[] v : hot) world.spawnParticle(Particle.DUST, room.at(v[0] + 0.5, v[1] + 0.12, v[2] + 0.5), 2, 0.25, 0.02, 0.25, 0, TowerFoe.ORANGE);
            }, () -> {
                for (int[] v : hot) world.spawnParticle(Particle.FLAME, room.at(v[0] + 0.5, v[1] + 0.4, v[2] + 0.5), 6, 0.2, 0.7, 0.2, 0.02);
                if (!hot.isEmpty()) world.playSound(room.at(hot.get(hot.size() / 2)), Sound.ITEM_FIRECHARGE_USE, 1f, 0.8f);
                for (Player p : r.alive()) {
                    double lx = room.lx(p.getLocation()), lz = room.lz(p.getLocation()), ly = p.getLocation().getY() - room.oy;
                    for (int[] v : hot)
                        if (Math.abs(lx - v[0] - 0.5) < 0.6 && Math.abs(lz - v[2] - 0.5) < 0.75 && ly < 2.6) {
                            hit(r, null, p, 1.3 * TowerFoe.hazard(r.phase(), r.ascension()));
                            p.setFireTicks(40);
                            break;
                        }
                }
            });
        }
        if (tick >= room.nextArrows) {
            room.nextArrows = tick + Math.max(26, 40 - r.phase() * 3);
            for (int[] s : room.plan.arrowSlits) {
                if (r.rnd.nextInt(2) == 0) continue;
                Location from = room.at(s[0] + 0.5, s[1] + 0.5, s[2] + 0.5);
                // a click and a puff first, then the arrow
                world.playSound(from, Sound.BLOCK_DISPENSER_FAIL, 0.6f, 1.4f);
                telegraph(r, 14, 4, () -> world.spawnParticle(Particle.SMOKE, from, 4, 0.1, 0.1, 0.1, 0.01), () -> {
                    Arrow a = world.spawnArrow(from, new Vector(s[3], 0.02, 0), 1.4f, 2f);
                    a.setDamage(TowerFoe.power(r.phase(), r.ascension()) * 0.65);
                    a.setPickupStatus(AbstractArrow.PickupStatus.DISALLOWED);
                    a.addScoreboardTag("tower_trap");
                    world.playSound(from, Sound.BLOCK_DISPENSER_LAUNCH, 0.5f, 1.2f);
                });
            }
        }
    }

    /** Draws {@code show} every {@code every} ticks for {@code ticks}, then runs {@code then} (if the room is still on). */
    private void telegraph(Run r, int ticks, int every, Runnable show, Runnable then) {
        Room room = r.room;
        for (int t = 0; t < ticks; t += every) Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (r.room == room && r.state == State.PLAY) show.run();
        }, t);
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (r.room == room && r.state == State.PLAY) then.run();
        }, ticks);
    }

    // ================================================================ bosses

    private void bossTick(Run r, TowerFoe f, List<Player> alive) {
        double hp = f.body.getHealth() / Math.max(1, f.maxHealth);
        int stage = hp < 0.33 ? 2 : hp < 0.66 ? 1 : 0;
        if (stage > f.stage) {
            f.stage = stage;
            world.playSound(f.body.getLocation(), Sound.ENTITY_RAVAGER_ROAR, 1f, 0.7f + 0.15f * stage);
            world.spawnParticle(Particle.ANGRY_VILLAGER, f.body.getLocation().add(0, 2.2, 0), 8, 0.4, 0.3, 0.4);
            for (Player p : r.online())
                p.sendActionBar(Text.mm(tr(p, "<red><bold>" + f.name + " zuří! <gray>(fáze " + (stage + 1) + ")", "<red><bold>" + f.name + " is enraged! <gray>(phase " + (stage + 1) + ")")));
            if (stage == 2) {
                f.body.addPotionEffect(new PotionEffect(PotionEffectType.SPEED, PotionEffect.INFINITE_DURATION, 0, false, true));
                AttributeInstance ab = f.body.getAttribute(Attribute.MAX_ABSORPTION);
                if (f.rank == Rank.BOSS && r.theme() == Theme.CROWN && ab != null) {
                    ab.setBaseValue(40);
                    f.body.setAbsorptionAmount(40);
                }
            }
            if (f.abilities.contains(Ability.RALLY)) f.cooldown[f.abilities.indexOf(Ability.RALLY)] = 0;
            if (f.abilities.contains(Ability.MIRROR)) f.cooldown[f.abilities.indexOf(Ability.MIRROR)] = 0;
        }
        if (tick < f.busyUntil || alive.isEmpty() || tick % 20 != 0) return;
        if (r.rnd.nextDouble() > 0.45 + 0.15 * f.stage) return;
        List<Integer> ready = new ArrayList<>();
        for (int i = 0; i < f.abilities.size(); i++) {
            Ability a = f.abilities.get(i);
            if (tick < f.cooldown[i]) continue;
            if (a == Ability.MIRROR && f.stage == 0) continue;
            if (a == Ability.RALLY && f.stage == 0 && f.rank == Rank.BOSS) continue;
            // enough guards already
            if ((a == Ability.RALLY || a == Ability.MIRROR) && r.room.foes.size() > 3 + partyExtra(r)) continue;
            ready.add(i);
        }
        if (ready.isEmpty()) return;
        int i = ready.get(r.rnd.nextInt(ready.size()));
        Ability a = f.abilities.get(i);
        f.cooldown[i] = tick + (long) (a.cooldown * (1 - 0.15 * f.stage));
        f.busyUntil = tick + 40;
        ability(r, f, a, alive);
    }

    private void hit(Run r, TowerFoe f, Player p, double dmg) {
        special = true;
        try {
            if (f != null) p.damage(dmg, f.body);
            else p.damage(dmg);
        } finally {
            special = false;
        }
    }

    private void ability(Run r, TowerFoe f, Ability a, List<Player> alive) {
        LivingEntity b = f.body;
        double str = f.damage;
        Player target = f.nearest(alive);
        if (target == null) return;
        switch (a) {
            case CHARGE -> {
                Location to = target.getLocation().clone();
                world.playSound(b.getLocation(), Sound.ENTITY_RAVAGER_ROAR, 1f, 1.3f);
                telegraph(r, 20, 3, () -> TowerFoe.line(world, b.getLocation(), to, TowerFoe.RED), () -> {
                    if (!f.alive()) return;
                    Vector v = to.toVector().subtract(b.getLocation().toVector()).setY(0);
                    if (v.lengthSquared() < 0.1) return;
                    b.setVelocity(v.normalize().multiply(1.6).setY(0.25));
                    world.playSound(b.getLocation(), Sound.ENTITY_HORSE_GALLOP, 1f, 0.8f);
                    Bukkit.getScheduler().runTaskLater(plugin, () -> {
                        if (!f.alive()) return;
                        for (Player p : r.alive())
                            if (p.getLocation().distanceSquared(b.getLocation()) < 2.4 * 2.4) {
                                hit(r, f, p, 6 * str);
                                p.setVelocity(away(b.getLocation(), p.getLocation(), 1.1, 0.5));
                            }
                    }, 8L);
                });
            }
            case RALLY -> {
                int phase = r.phase(), asc = r.ascension();
                EntityType[] mobs = TowerFoe.mobs(r.theme());
                world.playSound(b.getLocation(), Sound.EVENT_RAID_HORN, 0.6f, 1.2f);
                for (int[] s : spawnSpots(r, 2 + (f.rank == Rank.BOSS ? 1 : 0)))
                    addFoe(r, TowerFoe.mob(world, r.room.at(s), mobs[r.rnd.nextInt(mobs.length)], Rank.NORMAL, phase, r.floor, asc));
            }
            case TIDE -> {
                world.playSound(b.getLocation(), Sound.AMBIENT_UNDERWATER_ENTER, 1f, 0.8f);
                telegraph(r, 26, 3, () -> TowerFoe.ring(world, b.getLocation(), 4.5, TowerFoe.BLUE), () -> {
                    if (!f.alive()) return;
                    world.spawnParticle(Particle.SPLASH, b.getLocation().add(0, 0.5, 0), 120, 2.5, 0.3, 2.5, 0.2);
                    world.playSound(b.getLocation(), Sound.ENTITY_PLAYER_SPLASH_HIGH_SPEED, 1f, 0.7f);
                    for (Player p : r.alive())
                        if (p.getLocation().distanceSquared(b.getLocation()) < 4.5 * 4.5) {
                            hit(r, f, p, 5 * str);
                            p.setVelocity(away(b.getLocation(), p.getLocation(), 1.2, 0.45));
                            p.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, 60, 1));
                        }
                });
            }
            case VOLLEY -> {
                world.playSound(b.getLocation(), Sound.ITEM_CROSSBOW_LOADING_MIDDLE, 1f, 0.8f);
                Location to = target.getEyeLocation().clone();
                telegraph(r, 14, 4, () -> world.spawnParticle(Particle.CRIT, b.getEyeLocation(), 6, 0.3, 0.3, 0.3, 0.05), () -> {
                    if (!f.alive()) return;
                    Vector base = to.toVector().subtract(b.getEyeLocation().toVector());
                    for (int k = -2; k <= 2; k++) TowerFoe.slowArrow(b, base.clone().rotateAroundY(Math.toRadians(k * 12)));
                });
            }
            case MIST -> {
                List<int[]> far = new ArrayList<>(r.room.plan.spawns);
                Collections.shuffle(far, r.rnd);
                int[] spot = null;
                for (int[] s : far) {
                    Location l = r.room.at(s);
                    boolean ok = true;
                    for (Player p : alive) if (p.getLocation().distanceSquared(l) < 64) ok = false;
                    if (ok) { spot = s; break; }
                }
                if (spot == null) return;
                Location to = r.room.at(spot);
                world.playSound(b.getLocation(), Sound.ENTITY_ILLUSIONER_PREPARE_MIRROR, 1f, 1f);
                telegraph(r, 20, 2, () -> {
                    world.spawnParticle(Particle.CLOUD, b.getLocation().add(0, 1, 0), 6, 0.3, 0.6, 0.3, 0.01);
                    world.spawnParticle(Particle.REVERSE_PORTAL, to.clone().add(0, 1, 0), 10, 0.3, 0.6, 0.3, 0.02);
                }, () -> {
                    if (!f.alive()) return;
                    world.spawnParticle(Particle.LARGE_SMOKE, b.getLocation().add(0, 1, 0), 30, 0.3, 0.6, 0.3, 0.02);
                    b.teleport(to);
                    world.playSound(to, Sound.ENTITY_ILLUSIONER_MIRROR_MOVE, 1f, 1f);
                });
            }
            case SLAM -> {
                if (!b.isOnGround()) return;
                b.setVelocity(new Vector(0, 1.05, 0));
                world.playSound(b.getLocation(), Sound.ENTITY_WARDEN_ATTACK_IMPACT, 0.8f, 0.6f);
                Location ground = b.getLocation().clone();
                long until = tick + 60;
                Bukkit.getScheduler().runTaskTimer(plugin, task -> {
                    if (!f.alive() || r.state != State.PLAY || tick > until) {
                        task.cancel();
                        return;
                    }
                    Location c = b.getLocation().clone();
                    c.setY(ground.getY());
                    TowerFoe.ring(world, c, 5, TowerFoe.ORANGE);
                    if (tick > until - 52 && b.isOnGround()) {
                        task.cancel();
                        world.spawnParticle(Particle.EXPLOSION, b.getLocation(), 4, 1.5, 0.2, 1.5);
                        world.spawnParticle(Particle.BLOCK, b.getLocation(), 60, 2.5, 0.1, 2.5, b.getLocation().subtract(0, 1, 0).getBlock().getBlockData());
                        world.playSound(b.getLocation(), Sound.ENTITY_GENERIC_EXPLODE, 0.8f, 0.7f);
                        for (Player p : r.alive())
                            if (p.getLocation().distanceSquared(b.getLocation()) < 25 && p.isOnGround()) {
                                hit(r, f, p, 7 * str);
                                p.setVelocity(new Vector(0, 0.8, 0));
                            }
                    }
                }, 6L, 2L);
            }
            case FIRE_LANES -> {
                world.playSound(b.getLocation(), Sound.ENTITY_BLAZE_SHOOT, 1f, 0.6f);
                List<Location[]> lanes = new ArrayList<>();
                for (Player p : alive) {
                    Location from = b.getLocation().clone();
                    Vector d = p.getLocation().toVector().subtract(from.toVector()).setY(0);
                    if (d.lengthSquared() < 0.1) continue;
                    Location to = from.clone().add(d.normalize().multiply(13));
                    lanes.add(new Location[]{from, to});
                }
                telegraph(r, 26, 3, () -> {
                    for (Location[] l : lanes) TowerFoe.line(world, l[0], l[1], TowerFoe.ORANGE);
                }, () -> {
                    for (Location[] l : lanes) {
                        Vector d = l[1].toVector().subtract(l[0].toVector());
                        double len = d.length();
                        d.multiply(1 / len);
                        for (double t = 0; t < len; t += 0.7) world.spawnParticle(Particle.FLAME, l[0].clone().add(d.clone().multiply(t)).add(0, 0.3, 0), 3, 0.1, 0.5, 0.1, 0.02);
                        for (Player p : r.alive()) if (distToSegment(p.getLocation(), l[0], l[1]) < 1.3) {
                            hit(r, f, p, 6 * str);
                            p.setFireTicks(60);
                        }
                    }
                    world.playSound(b.getLocation(), Sound.ITEM_FIRECHARGE_USE, 1f, 0.6f);
                });
            }
            case METEORS -> {
                List<Location> spots = new ArrayList<>();
                for (Player p : alive) spots.add(p.getLocation().clone());
                List<int[]> extra = spawnSpots(r, 2);
                for (int[] s : extra) spots.add(r.room.at(s));
                world.playSound(b.getLocation(), Sound.BLOCK_BEACON_ACTIVATE, 1f, 1.6f);
                telegraph(r, 32, 3, () -> {
                    for (Location s : spots) TowerFoe.ring(world, s, 2, TowerFoe.PURPLE);
                }, () -> {
                    for (Location s : spots) {
                        for (int y = 0; y < 8; y++) world.spawnParticle(Particle.END_ROD, s.clone().add(0, y, 0), 2, 0.1, 0.1, 0.1, 0.01);
                        world.spawnParticle(Particle.EXPLOSION, s, 1);
                        world.playSound(s, Sound.ENTITY_GENERIC_EXPLODE, 0.6f, 1.4f);
                        for (Player p : r.alive()) if (p.getLocation().distanceSquared(s) < 2.3 * 2.3) hit(r, f, p, 7 * str);
                    }
                });
            }
            case GRAVITY -> {
                world.playSound(b.getLocation(), Sound.BLOCK_PORTAL_TRIGGER, 0.6f, 1.6f);
                telegraph(r, 20, 2, () -> world.spawnParticle(Particle.PORTAL, b.getLocation().add(0, 1, 0), 40, 4, 1, 4, 0.5), () -> {
                    for (int t = 0; t < 30; t += 2) Bukkit.getScheduler().runTaskLater(plugin, () -> {
                        if (!f.alive()) return;
                        for (Player p : r.alive()) {
                            Vector d = b.getLocation().toVector().subtract(p.getLocation().toVector());
                            if (d.lengthSquared() < 100 && d.lengthSquared() > 4) p.setVelocity(p.getVelocity().add(d.normalize().multiply(0.22)));
                        }
                    }, t);
                    Bukkit.getScheduler().runTaskLater(plugin, () -> {
                        if (!f.alive()) return;
                        world.spawnParticle(Particle.REVERSE_PORTAL, b.getLocation().add(0, 1, 0), 100, 2, 1, 2, 0.3);
                        world.playSound(b.getLocation(), Sound.ENTITY_ENDERMAN_SCREAM, 0.8f, 0.6f);
                        for (Player p : r.alive()) if (p.getLocation().distanceSquared(b.getLocation()) < 3.5 * 3.5) hit(r, f, p, 5 * str);
                    }, 32L);
                });
            }
            case SLASH -> {
                Location from = b.getLocation().clone();
                Vector d = target.getLocation().toVector().subtract(from.toVector()).setY(0);
                if (d.lengthSquared() < 0.1) return;
                Location to = from.clone().add(d.normalize().multiply(11));
                world.playSound(from, Sound.ITEM_TRIDENT_RETURN, 1f, 0.6f);
                telegraph(r, 18, 2, () -> TowerFoe.line(world, from, to, TowerFoe.RED), () -> {
                    Vector dd = to.toVector().subtract(from.toVector()).multiply(1 / 11.0);
                    for (double t = 0; t < 11; t += 1) world.spawnParticle(Particle.SWEEP_ATTACK, from.clone().add(dd.clone().multiply(t)).add(0, 1, 0), 1);
                    world.playSound(from, Sound.ENTITY_PLAYER_ATTACK_SWEEP, 1f, 0.6f);
                    for (Player p : r.alive()) if (distToSegment(p.getLocation(), from, to) < 1.4) hit(r, f, p, 8 * str);
                });
            }
            case MIRROR -> {
                world.playSound(b.getLocation(), Sound.ENTITY_ILLUSIONER_CAST_SPELL, 1f, 1f);
                for (int[] s : spawnSpots(r, 2)) {
                    TowerFoe m = TowerFoe.fighter(world, r.room.at(s), TowerFoe.Fighter.DUELIST, DuelBot.Level.HARD, Rank.NORMAL, r.phase(), r.floor, r.ascension(), r.rnd, tr(target, "Zrcadlový odraz", "Mirror image"), "tw_champion");
                    addFoe(r, m);
                }
            }
            case LIGHTNING -> {
                List<Integer> rows = new ArrayList<>();
                for (Player p : alive) rows.add((int) Math.floor(r.room.lz(p.getLocation())));
                rows.add(3 + r.rnd.nextInt(TowerBuild.SIZE - 8));
                Room room = r.room;
                world.playSound(b.getLocation(), Sound.ITEM_TRIDENT_THUNDER, 0.6f, 1.4f);
                telegraph(r, 30, 4, () -> {
                    // on whatever the floor is there (steps, a raised platform, a pit)
                    for (int z : rows) for (double x = 2; x < TowerBuild.SIZE - 2; x += 0.7) {
                        double y = room.nav().floor(x, z + 0.5, -99);
                        if (y > -90) world.spawnParticle(Particle.DUST, room.at(x, y + 0.15, z + 0.5), 1, 0.05, 0, 0.05, 0, TowerFoe.WHITE);
                    }
                }, () -> {
                    for (int z : rows) {
                        for (int x = 3; x < TowerBuild.SIZE - 2; x += 6) world.strikeLightningEffect(room.at(x + 0.5, room.nav().floor(x + 0.5, z + 0.5, 1), z + 0.5));
                        for (Player p : r.alive()) if (Math.abs(room.lz(p.getLocation()) - z - 0.5) < 1.5) hit(r, f, p, 6 * str);
                    }
                });
            }
        }
    }

    private static double distToSegment(Location p, Location a, Location b) {
        double ax = a.getX(), az = a.getZ(), bx = b.getX(), bz = b.getZ(), px = p.getX(), pz = p.getZ();
        double dx = bx - ax, dz = bz - az, len = dx * dx + dz * dz;
        double t = len == 0 ? 0 : Math.max(0, Math.min(1, ((px - ax) * dx + (pz - az) * dz) / len));
        return Math.hypot(px - (ax + t * dx), pz - (az + t * dz));
    }

    // ================================================================ puzzles

    /** What a riddle may ask of the game. */
    private TowerPuzzle.Host riddleHost(Run r, Room room) {
        return new TowerPuzzle.Host() {
            @Override
            public void solved(Player by) {
                if (by != null) data.of(by).puzzles++;
                Bukkit.getScheduler().runTaskLater(plugin, () -> {
                    if (r.room == room) clear(r);
                }, 12L);
            }

            @Override
            public void guards(int n) {
                EntityType[] mobs = TowerFoe.mobs(r.theme());
                for (int[] sp : spawnSpots(r, n)) addFoe(r, TowerFoe.mob(world, room.at(sp), mobs[r.rnd.nextInt(mobs.length)], Rank.NORMAL, r.phase(), r.floor, r.ascension()));
            }

            @Override
            public List<Player> players() {
                return r.online();
            }

            @Override
            public void later(long ticks, Runnable job) {
                Bukkit.getScheduler().runTaskLater(plugin, () -> {
                    if (r.state == State.PLAY && r.room == room && room.puzzle != null && !room.puzzle.done) job.run();
                }, ticks);
            }

            @Override
            public boolean czech() {
                return readsCzech(r);
            }
        };
    }

    // ================================================================ a cleared floor

    private void openGate(Run r) {
        Room room = r.room;
        for (int x = TowerBuild.MID - 1; x <= TowerBuild.MID + 1; x++)
            for (int y = 1; y <= 4; y++) world.getBlockAt(room.ox + x, room.oy + y, room.oz).setType(Material.AIR, false);
        Location g = room.at(TowerBuild.MID + 0.5, 2, 0.5);
        world.spawnParticle(Particle.END_ROD, g, 40, 1, 1.2, 0.2, 0.03);
        world.playSound(g, Sound.BLOCK_IRON_DOOR_OPEN, 1f, 0.6f);
        world.playSound(g, Sound.BLOCK_BEACON_POWER_SELECT, 0.6f, 1.4f);
        if (!room.waysShown) {
            room.waysShown = true;
            showWays(r);
        }
    }

    /** The gate falls shut again (the ambush of the cursed chest), just as it was built. */
    private void closeGate(Room room) {
        for (int x = TowerBuild.MID - 1; x <= TowerBuild.MID + 1; x++)
            for (int y = 1; y <= 4; y++) {
                BlockData d = room.plan.get(x, y, 0);
                world.getBlockAt(room.ox + x, room.oy + y, room.oz).setBlockData(d == null ? room.spec.theme().gate.createBlockData() : d, false);
            }
    }

    /** The room is done: the gate opens, the coins of the floor, healing, then everyone picks an upgrade. */
    private void clear(Run r) {
        if (r.state != State.PLAY) return;
        Room room = r.room;
        for (TowerFoe f : new ArrayList<>(room.foes)) removeFoe(r, f);
        // whatever an evoker or a spider left behind goes too
        for (Entity e : world.getNearbyEntities(room.at(TowerBuild.MID, 6, TowerBuild.MID), TowerBuild.SIZE / 2.0 + 2, 14, TowerBuild.SIZE / 2.0 + 5))
            if (e instanceof LivingEntity && !(e instanceof Player) && !e.equals(room.merchant)) {
                byFoe.remove(e.getUniqueId());
                e.remove();
            }
        room.foes.clear();
        openGate(r);
        r.cleared = Math.max(r.cleared, r.floor);
        long secs = (System.currentTimeMillis() - r.floorStart) / 1000;
        int phase = r.phase();
        Kind k = room.spec.kind();
        boolean challenge = k == Kind.TRAP || k == Kind.PARKOUR || k == Kind.PUZZLE || k == Kind.SURVIVAL;
        for (Player p : r.online()) {
            Hero h = r.heroes.get(p.getUniqueId());
            double c = (6 + 2 * phase) * (1 + 0.5 * r.ascension()) + (challenge ? 6 : 0);
            List<String> bonus = new ArrayList<>();
            if (!h.hurtThisFloor && !h.dead && k != Kind.REWARD && k != Kind.EVENT) {
                c += 5;
                bonus.add(tr(p, "bez zranění +5", "flawless +5"));
            }
            if (secs < 75 && k != Kind.REWARD && k != Kind.EVENT && k != Kind.SURVIVAL) {
                c += 3;
                bonus.add(tr(p, "rychlost +3", "speed +3"));
            }
            h.pot += c;
            double sh = 2 + phase + 2 * r.ascension() + (challenge ? 2 : 0) + (!h.hurtThisFloor && !h.dead && k != Kind.REWARD && k != Kind.EVENT ? 1 : 0);
            h.shards += sh;
            data.of(p).floors++;
            if (!h.dead) {
                double healAmt = maxHealth(p) * 0.2 + 3 * h.lv(Up.MEND);
                if (h.lv(Up.SHADOW_CLOAK) > 0) healAmt = 0;
                if (h.lv(Up.BLOOD_PACT) > 0 && h.bloodFloors < 5) {
                    h.bloodFloors++;
                    applyStats(p, r, h);
                    p.sendActionBar(Text.mm(tr(p, "<dark_red>Krvavý pakt si vzal srdce.", "<dark_red>The Blood Pact took a heart.")));
                }
                if (TowerUps.synergy(h.ups, Up.REGEN, Up.MEND)) healAmt *= 2;
                heal(p, healAmt);
            }
            p.playSound(p.getLocation(), Sound.UI_TOAST_CHALLENGE_COMPLETE, 0.6f, 1.2f);
            p.sendActionBar(Text.mm(tr(p, "<green>Patro " + r.floor + " zdoláno! <gold>+" + Math.round(c) + " ⛁ <aqua>+" + Math.round(sh) + " ⬢", "<green>Floor " + r.floor + " cleared! <gold>+" + Math.round(c) + " ⛁ <aqua>+" + Math.round(sh) + " ⬢")
                    + (bonus.isEmpty() ? "" : " <gray>(" + String.join(", ", bonus) + ")")));
        }
        data.markDirty();
        boolean boss = k == Kind.BOSS;
        r.afterBoss = boss;
        if (boss) {
            for (Player p : r.online()) {
                Hero h = r.heroes.get(p.getUniqueId());
                if (!h.dead) p.setHealth(maxHealth(p));
                say(p, "<gold>Odpočívadlo!<gray> Jsi vyléčen(a). Teď můžeš odejít s <white>plnou odměnou<gray> (červené barvivo), nebo jít výš.",
                        "<gold>Resting point!<gray> You are healed. You can leave with the <white>full reward<gray> now (red dye), or climb on.");
            }
        }
        r.state = State.CHOOSE;
        r.chooseUntil = tick + 20 * 45;
        boolean rewardRoom = k == Kind.REWARD || k == Kind.EVENT;
        for (Player p : r.online()) {
            Hero h = r.heroes.get(p.getUniqueId());
            // nobody has to pick now: the offers pile up and the gate opens at once
            h.chose = true;
            // beating elites pays with a better pick
            if (!h.dead && !rewardRoom) offer(p, r, h, k == Kind.ELITE ? Rarity.RARE : Rarity.COMMON, null);
        }
        allChose(r);
    }

    private int luck(Run r, Player p) {
        return r.mode == Mode.FREE ? data.of(p).perk(Perk.FORTUNE) : 0;
    }

    /** Three upgrades to pick from (the same for everyone on the same floor of the Daily Challenge). */
    private void offer(Player p, Run r, Hero h, Rarity min, String why) {
        int idx = r.members.indexOf(p.getUniqueId());
        // a fresh draw every time (two runs never offer the same build)
        Random rnd = new Random();
        List<Up> o = TowerUps.offer(rnd, h.ups, luck(r, p), r.afterBoss, min, r.floor);
        if (h.offer == null) h.offer = o;
        else h.queued.add(o);
        h.offerWhy = why;
        upsItem(p, h);
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (!(p.getOpenInventory().getTopInventory().getHolder() instanceof Menu)) offerMenu(p, r, h);
        }, 10L);
    }

    /** An offer that waited: what has been maxed in the meantime is swapped for something that still can be taken. */
    private void freshen(Player p, Hero h) {
        while (h.offer != null) {
            List<Up> o = new ArrayList<>(h.offer);
            for (int i = 0; i < o.size(); i++) {
                Up old = o.get(i);
                if (h.lv(old) < old.max) continue;
                List<Up> same = new ArrayList<>(), any = new ArrayList<>();
                for (Up u : Up.values()) {
                    if (u.rarity == Rarity.CURSED || h.lv(u) >= u.max || o.contains(u)) continue;
                    any.add(u);
                    if (u.rarity == old.rarity) same.add(u);
                }
                List<Up> pool = same.isEmpty() ? any : same;
                if (pool.isEmpty()) o.remove(i--);
                else o.set(i, pool.get(new Random().nextInt(pool.size())));
            }
            h.offer = o.isEmpty() ? h.queued.poll() : o;
            if (!o.isEmpty()) return;
        }
        upsItem(p, h);
    }

    void offerMenu(Player p, Run r, Hero h) {
        if (!p.isOnline() || h.offer == null || byPlayer.get(p.getUniqueId()) != r) return;
        freshen(p, h);
        if (h.offer == null) return;
        int waiting = h.pending();
        Menu m = Menu.paint(p, 4, tr(p, "Vyber vylepšení", "Pick an upgrade") + (waiting > 1 ? " · " + waiting + tr(p, " k výběru", " waiting") : ""));
        for (int i = 0; i < h.offer.size(); i++) {
            Up u = h.offer.get(i);
            int lv = h.lv(u);
            List<String> lore = new ArrayList<>();
            lore.add(u.rarity.label(p));
            lore.add("");
            lore.add("<white>" + u.desc(p));
            lore.add("");
            lore.add(tr(p, "<gray>Úroveň: <white>", "<gray>Level: <white>") + lv + " <dark_gray>→ <green>" + (lv + 1) + " <dark_gray>/ " + u.max);
            for (TowerUps.Synergy s : TowerUps.SYNERGIES)
                if ((s.a() == u || s.b() == u) && !s.has(h.ups) && h.lv(s.a() == u ? s.b() : s.a()) > 0) {
                    lore.add("");
                    lore.add(tr(p, "<gold>✦ Synergie: ", "<gold>✦ Synergy: ") + "<yellow>" + s.name(p));
                    lore.add("<gray>" + s.desc(p));
                }
            lore.add("");
            lore.add(tr(p, "<green>▶ Klikni pro výběr", "<green>▶ Click to pick"));
            ItemStack it = Items.make(u.icon, u.rarity.color + "<bold>" + u.name(p), lore);
            // the colour of the card is how rare it is
            int colour = switch (u.rarity) { case COMMON -> MenuPaint.GREY; case RARE -> MenuPaint.BLUE; case EPIC -> MenuPaint.PURPLE; case LEGENDARY -> MenuPaint.GOLD; default -> MenuPaint.RED; };
            m.big(3 * i, 3, 3, colour, MenuPaint.art(it), it, e -> {
                p.closeInventory();
                pick(p, r, h, u);
            });
        }
        m.button(27, h.rerolls > 0 ? 5 : 9, MenuPaint.GREY, PackIcons.model(buildItem(p, h), "tw_build"), "TVŮJ BUILD", "YOUR BUILD", null);
        if (h.rerolls > 0)
            m.button(32, 4, MenuPaint.TEAL, Items.make(Material.ENDER_EYE, tr(p, "<light_purple><bold>Přehodit nabídku", "<light_purple><bold>Reroll the offer"), tr(p, "<gray>Zbývá: <white>", "<gray>Left: <white>") + h.rerolls),
                    "PŘEHODIT|~ZBÝVÁ " + h.rerolls, "REROLL|~" + h.rerolls + " LEFT", e -> {
                h.rerolls--;
                h.offer = TowerUps.offer(new Random(), h.ups, luck(r, p), r.afterBoss, Rarity.COMMON, r.floor);
                if (r.mode == Mode.DAILY) r.ranked = false;
                offerMenu(p, r, h);
            });
        m.fill(Material.BLACK_STAINED_GLASS_PANE);
        // closed without a pick: it waits in the hotbar (the enchanted book) until they want it
        m.onClose = () -> Bukkit.getScheduler().runTask(plugin, () -> {
            if (p.isOnline() && h.offer != null && !(p.getOpenInventory().getTopInventory().getHolder() instanceof Menu))
                p.sendActionBar(Text.mm(tr(p, "<yellow>Vylepšení počká - otevři ho knihou v hotbaru.", "<yellow>The upgrade waits - open it with the book in your hotbar.")));
        });
        p.openInventory(m.getInventory());
        p.playSound(p.getLocation(), Sound.BLOCK_ENCHANTMENT_TABLE_USE, 0.7f, 1.2f);
    }

    private ItemStack buildItem(Player p, Hero h) {
        List<String> lore = new ArrayList<>();
        if (h.ups.isEmpty()) lore.add(tr(p, "<gray>Zatím nic.", "<gray>Nothing yet."));
        for (Map.Entry<Up, Integer> e : h.ups.entrySet()) lore.add(e.getKey().rarity.color + e.getKey().name(p) + " <gray>" + roman(e.getValue()));
        boolean any = false;
        for (TowerUps.Synergy s : TowerUps.SYNERGIES)
            if (s.has(h.ups)) {
                if (!any) lore.add("");
                any = true;
                lore.add("<gold>✦ " + s.name(p) + " <dark_gray>- <gray>" + s.desc(p));
            }
        lore.add("");
        lore.add(tr(p, "<gray>Coiny v tomto runu: <gold>", "<gray>Coins this run: <gold>") + Math.round(h.pot));
        return Items.make(Material.BOOK, tr(p, "<yellow><bold>Tvůj build", "<yellow><bold>Your build"), lore);
    }

    private static String roman(int n) {
        return switch (n) {
            case 1 -> "I";
            case 2 -> "II";
            case 3 -> "III";
            case 4 -> "IV";
            case 5 -> "V";
            default -> String.valueOf(n);
        };
    }

    private void pick(Player p, Run r, Hero h, Up u) {
        if (h.offer == null || !h.offer.contains(u)) return;
        h.offer = h.queued.poll();
        upsItem(p, h);
        // the next one on the pile comes up straight away
        if (h.offer != null) Bukkit.getScheduler().runTaskLater(plugin, () -> offerMenu(p, r, h), 6L);
        h.ups.merge(u, 1, Integer::sum);
        applyStats(p, r, h);
        switch (u) {
            case HEART -> heal(p, 4);
            case QUIVER -> p.getInventory().addItem(new ItemStack(Material.ARROW, 12));
            case SHIELD -> p.setAbsorptionAmount(Math.max(p.getAbsorptionAmount(), 6));
            default -> {
            }
        }
        p.playSound(p.getLocation(), u.rarity == Rarity.LEGENDARY ? Sound.UI_TOAST_CHALLENGE_COMPLETE : Sound.ENTITY_PLAYER_LEVELUP, 0.7f, 1.2f);
        world.spawnParticle(Particle.TOTEM_OF_UNDYING, p.getLocation().add(0, 1, 0), u.rarity == Rarity.LEGENDARY ? 60 : 15, 0.4, 0.6, 0.4, 0.3);
        say(p, "Nové vylepšení: " + u.rarity.color + u.cs + " " + roman(h.lv(u)), "New upgrade: " + u.rarity.color + u.en + " " + roman(h.lv(u)));
        for (TowerUps.Synergy s : TowerUps.SYNERGIES)
            if ((s.a() == u || s.b() == u) && s.has(h.ups) && h.lv(u) == 1)
                say(p, "<gold>✦ Synergie odemčena: <yellow>" + s.cs() + "<gray> - " + s.dcs(), "<gold>✦ Synergy unlocked: <yellow>" + s.en() + "<gray> - " + s.den());
    }

    /** Everyone picked (or was out): the gate is open, walk through it. */
    private void allChose(Run r) {
        if (r.state != State.CHOOSE) return;
        for (Player p : r.online()) if (!r.heroes.get(p.getUniqueId()).chose) return;
        r.state = State.READY;
        for (Player p : r.online())
            p.sendActionBar(Text.mm(tr(p, "<green>Brána na severu je otevřená ▲", "<green>The north gate is open ▲")));
    }

    /** Someone took one of the two ways: the whole party goes up a floor. */
    private void advance(Run r, int way) {
        if (r.state != State.READY) return;
        r.state = State.BUILDING;
        r.way = way;
        for (Player p : r.online()) {
            p.playSound(p.getLocation(), Sound.BLOCK_BEACON_ACTIVATE, 0.6f, 1.4f);
            p.showTitle(Title.title(Text.mm(""), Text.mm(tr(p, "<gray>Stoupáš výš...", "<gray>Climbing higher...")), Title.Times.times(Duration.ZERO, Duration.ofSeconds(1), Duration.ofMillis(300))));
            p.addPotionEffect(new PotionEffect(PotionEffectType.BLINDNESS, 30, 0, false, false));
        }
        r.floor++;
        buildFloor(r, false);
    }

    // ================================================================ the hero: stats, kit, healing

    private static final String KEY = "tower_";

    private void clearStats(Player p) {
        for (Attribute a : new Attribute[]{Attribute.MAX_HEALTH, Attribute.MOVEMENT_SPEED, Attribute.ATTACK_SPEED, Attribute.KNOCKBACK_RESISTANCE, Attribute.MAX_ABSORPTION}) {
            AttributeInstance in = p.getAttribute(a);
            if (in == null) continue;
            for (AttributeModifier m : new ArrayList<>(in.getModifiers()))
                if (m.getKey().getNamespace().equals(plugin.getName().toLowerCase()) && m.getKey().getKey().startsWith(KEY)) in.removeModifier(m);
        }
        if (p.getHealth() > maxHealth(p)) p.setHealth(maxHealth(p));
    }

    private void applyStats(Player p, Run r, Hero h) {
        // (taking the old modifiers off cuts the health and the shield down to a plain player's)
        double had = p.getHealth(), shield = p.getAbsorptionAmount();
        clearStats(p);
        // without this a player can't hold any shield hearts but a golden apple's
        mod(p, Attribute.MAX_ABSORPTION, "shield", 40, AttributeModifier.Operation.ADD_NUMBER);
        double hearts = (h.klass == TowerData.Klass.KNIGHT ? 4 : h.klass == TowerData.Klass.ARCHER ? -2 : h.klass == TowerData.Klass.BERSERKER ? -4 : 0)
                - 2 * Math.min(5, h.bloodFloors) + 4 * h.lv(Up.HEART) - h.sacrificed + (r.mode == Mode.FREE ? 2 * data.of(p).perk(Perk.VITALITY) : 0)
                + 12 * h.lv(Up.GIANT) - 8 * h.lv(Up.GLASS);
        // never below 3 hearts, whatever was traded away
        hearts = Math.max(hearts, -14);
        mod(p, Attribute.MAX_HEALTH, "hp", hearts, AttributeModifier.Operation.ADD_NUMBER);
        mod(p, Attribute.MOVEMENT_SPEED, "speed", 0.06 * h.lv(Up.SWIFT) - 0.06 * h.lv(Up.GIANT) + 0.25 * h.lv(Up.SHADOW_CLOAK) + (h.klass == TowerData.Klass.BERSERKER ? 0.08 : 0), AttributeModifier.Operation.ADD_SCALAR);
        // the enemies' hits push less in the tower (no long combos), more with Steady Stance
        mod(p, Attribute.KNOCKBACK_RESISTANCE, "kb", Math.min(1, 0.35 + 0.25 * h.lv(Up.STANCE)), AttributeModifier.Operation.ADD_NUMBER);
        if (!p.isDead() && had > 0) p.setHealth(Math.min(maxHealth(p), had));
        if (shield > 0) p.setAbsorptionAmount(shield);
    }

    private void mod(Player p, Attribute a, String name, double v, AttributeModifier.Operation op) {
        if (v == 0) return;
        AttributeInstance in = p.getAttribute(a);
        if (in == null) return;
        in.addModifier(new AttributeModifier(new NamespacedKey(plugin, KEY + name), v, op, EquipmentSlotGroup.ANY));
    }

    static double maxHealth(Player p) {
        AttributeInstance a = p.getAttribute(Attribute.MAX_HEALTH);
        return a == null ? 20 : a.getValue();
    }

    private void heal(Player p, double amount) {
        if (p.isDead()) return;
        p.setHealth(Math.min(maxHealth(p), p.getHealth() + amount));
        p.getWorld().spawnParticle(Particle.HEART, p.getLocation().add(0, 2, 0), 1);
    }

    /**
     * A new phase brings gear a level better. What was bought ahead of its time and is ordinary now, the trader takes
     * back for half of what it cost.
     */
    private void newGear(Player p, Run r, Hero h) {
        int now = r.phase() + r.ascension();
        double back = 0;
        for (int k = 0; k < 4; k++)
            if (h.armour[k] >= 0 && h.armour[k] <= baseArmour(now, k)) {
                back += price(p, r, ARMOUR_COST[h.armour[k]]) * 0.5;
                h.armour[k] = -1;
            }
        if (h.swordTier >= 0 && h.swordTier <= baseSword(now)) {
            back += price(p, r, SWORD_COST[h.swordTier]) * 0.5;
            h.swordTier = -1;
        }
        long b = Math.round(back);
        h.pot += b;
        say(p, "<aqua>Nová fáze: dostáváš lepší výbavu!" + (b > 0 ? " <gray>Kupec vykoupil tvoji starou za <gold>" + b + " ⛁<gray>." : ""),
                "<aqua>New phase: your gear gets better!" + (b > 0 ? " <gray>The trader bought your old one back for <gold>" + b + " ⛁<gray>." : ""));
    }

    /** The start of a phase: the gear (the phase's own or better, if bought) and the potions, apples and arrows kept. */
    private void kit(Player p, Run r, Hero h) {
        PlayerInventory inv = p.getInventory();
        // nothing is wiped: only the kit's own pieces (sword, bow, arrows, shield, the menu items) are taken out to be
        // handed back new; potions, apples and everything else bought stays where it was
        List<ItemStack> keep = new ArrayList<>();
        int arrows = 0;
        ItemStack off = inv.getItemInOffHand();
        if (!off.getType().isAir() && off.getType() != Material.SHIELD) keep.add(off.clone());
        inv.setItemInOffHand(null);
        for (int i = 0; i < 36; i++) {
            ItemStack it = inv.getItem(i);
            if (it == null || it.getType().isAir()) continue;
            Material m = it.getType();
            boolean kitPiece = m == Material.ARROW || m == Material.BOW || m == Material.SHIELD || m.name().endsWith("_SWORD")
                    || m == Material.GLASS_BOTTLE || Items.tag(it) != null && Items.tag(it).startsWith("tw_");
            if (m == Material.ARROW) arrows += it.getAmount();
            if (kitPiece) inv.setItem(i, null);
            // the kit's slots get freed for the kit, what stood there moves up
            else if (i <= 2 || i >= 5 && i <= 8) {
                keep.add(it.clone());
                inv.setItem(i, null);
            }
        }
        equip(p, r, h);
        inv.setItem(2, new ItemStack(Material.ARROW, Math.min(64, Math.max(arrows, 16 + 12 * h.lv(Up.QUIVER) + (h.klass == TowerData.Klass.ARCHER ? 16 : 0)))));
        h.bought.clear();
        int supply = perk(p, r, Perk.SUPPLY);
        if (h.klass == TowerData.Klass.ALCHEMIST) supply += 2;
        for (int i = 0; i < supply; i++) {
            ItemStack pot = new ItemStack(Material.POTION);
            org.bukkit.inventory.meta.PotionMeta pm = (org.bukkit.inventory.meta.PotionMeta) pot.getItemMeta();
            pm.setBasePotionType(org.bukkit.potion.PotionType.STRONG_HEALING);
            pot.setItemMeta(pm);
            keep.add(pot);
        }
        inv.setItem(6, shopItem(p));
        inv.setItem(7, Items.tag(PackIcons.model(Items.make(Material.BOOK, tr(p, "<yellow><bold>Tvůj build", "<yellow><bold>Your build")), "tw_build"), "tw_build"));
        inv.setItem(8, Items.tag(PackIcons.model(Items.make(Material.RED_DYE, tr(p, "<red><bold>Opustit run", "<red><bold>Leave the run"),
                tr(p, "<gray>Po bossovi s plnou odměnou,", "<gray>After a boss with the full reward,"), tr(p, "<gray>jinak 75 % odměn.", "<gray>else 75% of the rewards.")), "tw_flag"), "tw_quit"));
        upsItem(p, h);
        // what was moved goes back: first onto matching stacks, then free slots (3, 4, then the inventory), never over the kit
        int[] order = new int[29];
        order[0] = 3;
        order[1] = 4;
        for (int i = 9; i < 36; i++) order[i - 7] = i;
        for (ItemStack it : keep) {
            for (int i : order) {
                ItemStack cur = inv.getItem(i);
                if (cur != null && cur.isSimilar(it) && cur.getAmount() < cur.getMaxStackSize()) {
                    int move = Math.min(it.getAmount(), cur.getMaxStackSize() - cur.getAmount());
                    cur.setAmount(cur.getAmount() + move);
                    it.setAmount(it.getAmount() - move);
                    if (it.getAmount() <= 0) break;
                }
            }
            if (it.getAmount() <= 0) continue;
            int free = -1;
            for (int i : order) if (free < 0 && (inv.getItem(i) == null || inv.getItem(i).getType().isAir())) free = i;
            if (free >= 0) inv.setItem(free, it);
            else p.getWorld().dropItem(p.getLocation(), it);
        }
        ensureShield(p);
        Bukkit.getScheduler().runTaskLater(plugin, () -> ensureShield(p), 3L);
        p.setFoodLevel(17);
        p.setSaturation(0);
        applyStats(p, r, h);
        if (r.floor == r.startFloor) p.setHealth(maxHealth(p));
    }

/** Slot 5: the waiting upgrades (as many as wait), or nothing. Whatever was in the slot moves up into the inventory. */
    private void upsItem(Player p, Hero h) {
        int n = h.pending();
        PlayerInventory inv = p.getInventory();
        for (int i = 0; i < 36; i++) if (i != 5 && "tw_ups".equals(Items.tag(inv.getItem(i)))) inv.setItem(i, null);
        ItemStack cur = inv.getItem(5);
        if (n <= 0) {
            if ("tw_ups".equals(Items.tag(cur))) inv.setItem(5, null);
            return;
        }
        if (cur != null && !cur.getType().isAir() && !"tw_ups".equals(Items.tag(cur))) {
            int free = -1;
            for (int i = 9; i < 36 && free < 0; i++) if (inv.getItem(i) == null || inv.getItem(i).getType().isAir()) free = i;
            if (free >= 0) inv.setItem(free, cur);
            else p.getWorld().dropItem(p.getLocation(), cur);
        }
        ItemStack it = Items.tag(Items.glow(Items.make(Material.ENCHANTED_BOOK, tr(p, "<gold><bold>Vylepšení k výběru: ", "<gold><bold>Upgrades to pick: ") + n,
                tr(p, "<gray>Klikni a vyber si.", "<gray>Click to pick."), tr(p, "<gray>Nevybrané se sčítají.", "<gray>Unpicked ones pile up."))), "tw_ups");
        it.setAmount(Math.min(64, n));
        inv.setItem(5, it);
    }

    private ItemStack shopItem(Player p) {
        return Items.tag(PackIcons.model(Items.make(Material.EMERALD, tr(p, "<green><bold>Kupec věže", "<green><bold>The tower trader"),
                tr(p, "<gray>Výbava, léčení, šípy, brnění a enchanty", "<gray>Gear, healing, arrows, armour and enchantments"), tr(p, "<gray>za coiny z runu, mezi souboji", "<gray>for run coins, between fights")), "tw_shop"), "tw_shop");
    }

    private static final Material[][] ARMOUR = {
            {Material.CHAINMAIL_HELMET, Material.IRON_HELMET, Material.DIAMOND_HELMET, Material.NETHERITE_HELMET},
            {Material.CHAINMAIL_CHESTPLATE, Material.IRON_CHESTPLATE, Material.DIAMOND_CHESTPLATE, Material.NETHERITE_CHESTPLATE},
            {Material.CHAINMAIL_LEGGINGS, Material.IRON_LEGGINGS, Material.DIAMOND_LEGGINGS, Material.NETHERITE_LEGGINGS},
            {Material.CHAINMAIL_BOOTS, Material.IRON_BOOTS, Material.DIAMOND_BOOTS, Material.NETHERITE_BOOTS}};
    private static final Material[] SWORDS = {Material.IRON_SWORD, Material.DIAMOND_SWORD, Material.NETHERITE_SWORD};

    /** What the trader asks for a tier (before the floor's rise): chain, iron, diamond, netherite; iron, diamond, netherite. */
    private static final int[] ARMOUR_COST = {0, 22, 46, 95}, SWORD_COST = {0, 60, 170};

    /** The armour a phase gives: chain, iron, diamond, diamond with Protection, netherite. */
    private static int baseArmour(int ph, int piece) {
        return ph <= 0 ? 0 : ph == 1 ? 1 : ph <= 3 ? 2 : 3;
    }

    /** The sword a phase gives: iron, from the forge on diamond. */
    private static int baseSword(int ph) {
        return ph >= 2 ? 1 : 0;
    }

    /** How far the trader goes in a phase: one tier ahead of the armour everybody gets, netherite swords from the fourth. */
    private static int mostArmour(int ph, int piece) {
        return Math.min(3, baseArmour(ph, piece) + 1);
    }

    private static int mostSword(int ph) {
        return ph >= 3 ? 2 : 1;
    }

    /** How strong an enchantment the trader sells in a phase: a level more with every phase. */
    private static int mostEnchant(int ph, int max) {
        return Math.min(max, 1 + ph);
    }

    int swordTier(Run r, Hero h) {
        return Math.max(baseSword(r.phase() + r.ascension()), h.swordTier);
    }

    int armourTier(Run r, Hero h, int piece) {
        return Math.max(baseArmour(r.phase() + r.ascension(), piece), h.armour[piece]);
    }

    /** Sword, bow, armour and shield as the phase, the Arsenal upgrade and the trader make them (consumables untouched). */
    private void equip(Player p, Run r, Hero h) {
        int ph = r.phase() + r.ascension();
        int arsenal = r.mode == Mode.FREE ? data.of(p).perk(Perk.ARSENAL) : 0;
        PlayerInventory inv = p.getInventory();
        ItemStack sw = Items.unbreakable(new ItemStack(SWORDS[swordTier(r, h)]));
        int sharp = Math.min(5, (ph >= 4 ? 1 : 0) + (arsenal >= 1 ? 1 : 0) + (arsenal >= 3 ? 1 : 0) + h.sharp);
        if (sharp > 0) sw.addUnsafeEnchantment(Enchantment.SHARPNESS, sharp);
        if (h.fireAspect > 0) sw.addUnsafeEnchantment(Enchantment.FIRE_ASPECT, h.fireAspect);
        inv.setItem(0, sw);
        ItemStack bow = Items.unbreakable(new ItemStack(Material.BOW));
        int power = Math.min(5, (arsenal >= 1 ? 1 : 0) + (arsenal >= 3 ? 1 : 0) + h.power + (h.klass == TowerData.Klass.ARCHER ? 1 : 0));
        if (power > 0) bow.addUnsafeEnchantment(Enchantment.POWER, power);
        if (h.flame) bow.addUnsafeEnchantment(Enchantment.FLAME, 1);
        inv.setItem(1, bow);
        int prot = Math.min(4, (ph >= 3 ? 1 : 0) + (arsenal >= 2 ? 1 : 0) + h.prot);
        ItemStack[] a = new ItemStack[4];
        for (int i = 0; i < 4; i++) {
            a[i] = Items.unbreakable(new ItemStack(ARMOUR[i][armourTier(r, h, i)]));
            if (prot > 0) a[i].addUnsafeEnchantment(Enchantment.PROTECTION, prot);
        }
        inv.setHelmet(a[0]);
        inv.setChestplate(a[1]);
        inv.setLeggings(a[2]);
        inv.setBoots(a[3]);
        inv.setItemInOffHand(Items.unbreakable(new ItemStack(Material.SHIELD)));
    }

    // ================================================================ the trader

    /** Prices rise a little with every floor. */
    private long price(Player p, Run r, int base) {
        double disc = 1 - 0.06 * perk(p, r, Perk.BARTER);
        return Math.round(base * (1 + 0.06 * (r.floor - 1)) * disc);
    }

    /** A Forge Master perk as it counts in this run (Free Climb all, the Daily Challenge only the fair ones). */
    int perk(Player p, Run r, Perk k) {
        return r.mode == Mode.FREE || k.daily ? data.of(p).perk(k) : 0;
    }

    /** What is left of a healing item this phase (the trader brings only so much up each phase). */
    private int stockLeft(Hero h, String item, int max) {
        return Math.max(0, max - h.bought.getOrDefault(item, 0));
    }

    private String stockLine(Player p, int left, int max) {
        return (left > 0 ? "<gray>" : "<red>") + tr(p, "Zásoba v této fázi: ", "Stock this phase: ") + left + "/" + max;
    }

    /** The trader: only between fights (no enemy left in the room). */
    void shop(Player p) {
        Run r = byPlayer.get(p.getUniqueId());
        if (r == null || r.room == null) return;
        Hero h = r.heroes.get(p.getUniqueId());
        if (h == null || h.dead) return;
        if (r.state == State.BUILDING || !r.room.foes.isEmpty() || r.state == State.PLAY && isFight(r.room.spec.kind())) {
            say(p, "<red>Kupec neobchoduje uprostřed boje. Nejdřív vyčisti místnost.", "<red>The trader doesn't sell in the middle of a fight. Clear the room first.");
            Sfx.play(p, Sfx.ERROR, 0.7f, 1f);
            return;
        }
        Menu m = Menu.paint(p, PackArt.Theme.SHOP, 6, tr(p, "Kupec věže · ", "Tower trader · ") + Math.round(h.pot) + " ⛁");
        // row 1: healing and arrows
        buy(m, p, r, h, 10, Material.POTION, tr(p, "<red><bold>Lektvar léčení", "<red><bold>Healing potion"), tr(p, "<gray>Okamžité léčení II (vypij).", "<gray>Instant Health II (drink).") + "\n" + stockLine(p, stockLeft(h, "potion", 3), 3), price(p, r, 9), () -> {
            if (stockLeft(h, "potion", 3) <= 0) return false;
            h.bought.merge("potion", 1, Integer::sum);
            ItemStack it = new ItemStack(Material.POTION);
            org.bukkit.inventory.meta.PotionMeta pm = (org.bukkit.inventory.meta.PotionMeta) it.getItemMeta();
            pm.setBasePotionType(org.bukkit.potion.PotionType.STRONG_HEALING);
            it.setItemMeta(pm);
            p.getInventory().addItem(it);
            return true;
        });
        buy(m, p, r, h, 11, Material.SPLASH_POTION, tr(p, "<light_purple><bold>Lektvar regenerace", "<light_purple><bold>Regeneration potion"), tr(p, "<gray>Regenerace II na 10 s (hoď pod sebe).", "<gray>Regeneration II for 10 s (throw at your feet).") + "\n" + stockLine(p, stockLeft(h, "regen", 2), 2), price(p, r, 13), () -> {
            if (stockLeft(h, "regen", 2) <= 0) return false;
            h.bought.merge("regen", 1, Integer::sum);
            ItemStack it = new ItemStack(Material.SPLASH_POTION);
            org.bukkit.inventory.meta.PotionMeta pm = (org.bukkit.inventory.meta.PotionMeta) it.getItemMeta();
            pm.setBasePotionType(org.bukkit.potion.PotionType.STRONG_REGENERATION);
            it.setItemMeta(pm);
            p.getInventory().addItem(it);
            return true;
        });
        buy(m, p, r, h, 12, Material.GOLDEN_APPLE, tr(p, "<gold><bold>Zlaté jablko", "<gold><bold>Golden apple"), tr(p, "<gray>Regenerace a 2 srdce štítu.", "<gray>Regeneration and 2 hearts of shield.") + "\n" + stockLine(p, stockLeft(h, "apple", 2), 2), price(p, r, 15), () -> {
            if (stockLeft(h, "apple", 2) <= 0) return false;
            h.bought.merge("apple", 1, Integer::sum);
            p.getInventory().addItem(new ItemStack(Material.GOLDEN_APPLE));
            return true;
        });
        buy(m, p, r, h, 13, Material.GLISTERING_MELON_SLICE, tr(p, "<green><bold>Plné vyléčení", "<green><bold>Full heal"), tr(p, "<gray>Hned celé zdraví.", "<gray>All your health, right now.") + "\n" + stockLine(p, stockLeft(h, "full", 1), 1), price(p, r, 25), () -> {
            if (p.getHealth() >= maxHealth(p) || stockLeft(h, "full", 1) <= 0) return false;
            h.bought.merge("full", 1, Integer::sum);
            p.setHealth(maxHealth(p));
            return true;
        });
        buy(m, p, r, h, 15, Material.ARROW, tr(p, "<white><bold>16 šípů", "<white><bold>16 arrows"), "", price(p, r, 5), () -> {
            p.getInventory().addItem(new ItemStack(Material.ARROW, 16));
            return true;
        });
        buy(m, p, r, h, 16, Material.SPECTRAL_ARROW, tr(p, "<white><bold>48 šípů", "<white><bold>48 arrows"), tr(p, "<gray>Výhodné balení.", "<gray>The bulk pack."), price(p, r, 12), () -> {
            p.getInventory().addItem(new ItemStack(Material.ARROW, 48));
            return true;
        });
        // row 2: the weapon
        int ph = r.phase() + r.ascension();
        int st = swordTier(r, h);
        if (st < 2 && st >= mostSword(ph)) m.set(19, Items.make(Material.GRAY_DYE, tr(p, "<gray><bold>Netheritový meč", "<gray><bold>Netherite sword"), tr(p, "<gray>Kupec ho přiveze až ve 4. fázi.", "<gray>The trader brings it from the 4th phase on.")));
        else if (st < 2) {
            int base = SWORD_COST[st + 1];
            buy(m, p, r, h, 19, SWORDS[st + 1], tr(p, "<aqua><bold>", "<aqua><bold>") + (st == 0 ? tr(p, "Diamantový meč", "Diamond sword") : tr(p, "Netheritový meč", "Netherite sword")),
                    tr(p, "<gray>Lepší meč na zbytek runu.", "<gray>A better sword for the rest of the run."), price(p, r, base), () -> {
                h.swordTier = st + 1;
                equip(p, r, h);
                return true;
            });
        } else m.set(19, Items.glow(Items.make(Material.NETHERITE_SWORD, tr(p, "<gold>Nejlepší meč", "<gold>The best sword"), tr(p, "<gray>Už máš netheritový.", "<gray>You have netherite already."))));
        // row 3: armour, piece by piece
        String[][] names = {{"Helma", "Helmet"}, {"Hrudní plát", "Chestplate"}, {"Kalhoty", "Leggings"}, {"Boty", "Boots"}};
        String[][] tiers = {{"kroužkové", "chain"}, {"železné", "iron"}, {"diamantové", "diamond"}, {"netheritové", "netherite"}};
        int[] tierCost = ARMOUR_COST;
        for (int i = 0; i < 4; i++) {
            int piece = i, cur = armourTier(r, h, i), slot = 28 + i;
            if (cur >= 3) {
                m.label(slot, names[i][cs(p) ? 0 : 1].toUpperCase().replace("HRUDNÍ ", "").replace("PLATE", "") + "|~MAX");
                m.set(slot, Items.glow(Items.make(ARMOUR[i][3], "<gold>" + names[i][cs(p) ? 0 : 1], tr(p, "<gray>Už máš netheritové.", "<gray>Netherite already."))));
                continue;
            }
            int next = cur + 1;
            if (next > mostArmour(ph, i)) {
                m.label(slot, names[i][cs(p) ? 0 : 1].toUpperCase().replace("HRUDNÍ ", "").replace("PLATE", ""));
                m.set(slot, Items.make(ARMOUR[i][cur], "<gray><bold>" + names[i][cs(p) ? 0 : 1] + " <gray>(" + tiers[cur][cs(p) ? 0 : 1] + ")",
                        tr(p, "<gray>Lepší kupec přiveze v další fázi.", "<gray>The trader brings better ones in the next phase.")));
                continue;
            }
            buy(m, p, r, h, slot, ARMOUR[i][next], "<aqua><bold>" + names[i][cs(p) ? 0 : 1] + " <gray>(" + tiers[next][cs(p) ? 0 : 1] + ")",
                    tr(p, "<gray>Teď máš: ", "<gray>Now: ") + tiers[cur][cs(p) ? 0 : 1], price(p, r, tierCost[next]), () -> {
                h.armour[piece] = next;
                equip(p, r, h);
                return true;
            });
        }
        // the enchantments
        buy(m, p, r, h, 21, Material.ENCHANTED_BOOK, tr(p, "<light_purple><bold>Ostrost +1", "<light_purple><bold>Sharpness +1"), tr(p, "<gray>Na meč. Teď: <white>", "<gray>On the sword. Now: <white>") + h.sharp + "<dark_gray>/" + mostEnchant(ph, 4) + tr(p, " (v této fázi)", " (this phase)"), price(p, r, 34 * (h.sharp + 1)), () -> {
            if (h.sharp >= mostEnchant(ph, 4)) return false;
            h.sharp++;
            equip(p, r, h);
            return true;
        });
        buy(m, p, r, h, 22, Material.ENCHANTED_BOOK, tr(p, "<light_purple><bold>Ochrana +1", "<light_purple><bold>Protection +1"), tr(p, "<gray>Na celé brnění. Teď: <white>", "<gray>On all armour. Now: <white>") + h.prot + "<dark_gray>/" + mostEnchant(ph, 2) + tr(p, " (v této fázi)", " (this phase)"), price(p, r, 48 * (h.prot + 1)), () -> {
            if (h.prot >= mostEnchant(ph, 2)) return false;
            h.prot++;
            equip(p, r, h);
            return true;
        });
        buy(m, p, r, h, 23, Material.ENCHANTED_BOOK, tr(p, "<light_purple><bold>Síla luku +1", "<light_purple><bold>Power +1"), tr(p, "<gray>Na luk. Teď: <white>", "<gray>On the bow. Now: <white>") + h.power + "<dark_gray>/" + mostEnchant(ph, 4) + tr(p, " (v této fázi)", " (this phase)"), price(p, r, 26 * (h.power + 1)), () -> {
            if (h.power >= mostEnchant(ph, 4)) return false;
            h.power++;
            equip(p, r, h);
            return true;
        });
        buy(m, p, r, h, 24, Material.ENCHANTED_BOOK, tr(p, "<light_purple><bold>Žár +1", "<light_purple><bold>Fire Aspect +1"), tr(p, "<gray>Meč zapaluje. Teď: <white>", "<gray>The sword sets fires. Now: <white>") + h.fireAspect + "<dark_gray>/" + mostEnchant(ph, 2) + tr(p, " (v této fázi)", " (this phase)"), price(p, r, 45 * (h.fireAspect + 1)), () -> {
            if (h.fireAspect >= mostEnchant(ph, 2)) return false;
            h.fireAspect++;
            equip(p, r, h);
            return true;
        });
        buy(m, p, r, h, 25, Material.ENCHANTED_BOOK, tr(p, "<light_purple><bold>Plamen", "<light_purple><bold>Flame"), tr(p, "<gray>Hořící šípy.", "<gray>Burning arrows.") + (h.flame ? tr(p, " <green>✔ máš", " <green>✔ owned") : ""), price(p, r, 60), () -> {
            if (h.flame) return false;
            h.flame = true;
            equip(p, r, h);
            return true;
        });
        m.set(49, PackIcons.model(Items.make(Material.GOLD_NUGGET, tr(p, "<gold><bold>Coiny z runu: ", "<gold><bold>Run coins: ") + Math.round(h.pot) + " ⛁",
                tr(p, "<gray>Co tu utratíš, to ti na konci", "<gray>What you spend here you won't"), tr(p, "<gray>runu nevyplatíme.", "<gray>get paid at the end of the run.")), "tw_shop"));
        m.fill(Material.BLACK_STAINED_GLASS_PANE);
        p.openInventory(m.getInventory());
    }

    private static boolean isFight(Kind k) {
        return k == Kind.WAVE || k == Kind.ELITE || k == Kind.MINIBOSS || k == Kind.BOSS || k == Kind.SURVIVAL;
    }

    /** A shop slot: shows the price (red when it is too much), takes the run coins and gives the thing. */
    private void buy(Menu m, Player p, Run r, Hero h, int slot, Material icon, String name, String desc, long cost, java.util.function.BooleanSupplier give) {
        boolean can = h.pot >= cost;
        List<String> lore = new ArrayList<>();
        if (desc != null && !desc.isEmpty()) lore.addAll(java.util.Arrays.asList(desc.split("\n")));
        lore.add("");
        lore.add(tr(p, "<gray>Cena: ", "<gray>Price: ") + (can ? "<gold>" : "<red>") + cost + " ⛁");
        lore.add(can ? tr(p, "<green>▶ Klikni pro koupi", "<green>▶ Click to buy") : tr(p, "<red>Nemáš dost coinů z runu", "<red>Not enough run coins"));
        String[] n = switch (slot) {
            case 10 -> new String[]{"LÉČENÍ", "HEALING"};
            case 11 -> new String[]{"REGEN.", "REGEN"};
            case 12 -> new String[]{"JABLKO", "APPLE"};
            case 13 -> new String[]{"VYLÉČIT", "FULL HP"};
            case 15 -> new String[]{"16 ŠÍPŮ", "ARROWS"};
            case 16 -> new String[]{"48 ŠÍPŮ", "48 PACK"};
            case 19 -> new String[]{"MEČ", "SWORD"};
            case 21 -> new String[]{"OSTROST", "SHARP"};
            case 22 -> new String[]{"OCHRANA", "PROTECT"};
            case 23 -> new String[]{"LUK +1", "BOW +1"};
            case 24 -> new String[]{"ŽÁR", "FIRE"};
            case 25 -> new String[]{"PLAMEN", "FLAME"};
            case 28 -> new String[]{"HELMA", "HELMET"};
            case 29 -> new String[]{"PLÁT", "CHEST"};
            case 30 -> new String[]{"KALHOTY", "LEGS"};
            default -> new String[]{"BOTY", "BOOTS"};
        };
        m.label(slot, n[0] + "|~" + cost + " ¤", n[1] + "|~" + cost + " ¤");
        m.set(slot, Items.make(icon, name, lore), e -> {
            if (byPlayer.get(p.getUniqueId()) != r || h.pot < cost) {
                Sfx.play(p, Sfx.ERROR, 0.7f, 1f);
                return;
            }
            if (!give.getAsBoolean()) {
                Sfx.play(p, Sfx.ERROR, 0.7f, 1f);
                return;
            }
            h.pot -= cost;
            Sfx.play(p, Sfx.CONFIRM, 0.7f, 1.2f);
            shop(p);
        });
    }

    /** A new floor in the same phase: arrows topped up. */
    private void refill(Player p, Hero h) {
        p.getInventory().addItem(new ItemStack(Material.ARROW, 4 + 3 * h.lv(Up.QUIVER)));
    }

    // ================================================================ damage

    @EventHandler
    public void onSwing(io.papermc.paper.event.player.PlayerArmSwingEvent e) {
        if (inRun(e.getPlayer())) swings.put(e.getPlayer().getUniqueId(), (long) Bukkit.getCurrentTick());
    }

    /** The source of damage, when it is a foe (its body, its arrow, an evoker's fangs). */
    private TowerFoe foeSource(Entity damager) {
        if (damager == null) return null;
        TowerFoe f = foeOf(damager);
        if (f != null) return f;
        if (damager instanceof Projectile pr && pr.getShooter() instanceof Entity s) return foeOf(s);
        if (damager instanceof EvokerFangs fg && fg.getOwner() != null) return foeOf(fg.getOwner());
        return null;
    }

    /** Evokers keep to their fangs: vexes fly through the walls and would outlive the wave. */
    @EventHandler(ignoreCancelled = true)
    public void onSpell(org.bukkit.event.entity.EntitySpellCastEvent e) {
        if (isTower(e.getEntity().getWorld()) && e.getSpell() == org.bukkit.entity.Spellcaster.Spell.SUMMON_VEX) e.setCancelled(true);
    }

    /** The travelling merchant is somebody one talks to, not a shop of the game's own. */
    @EventHandler(priority = EventPriority.HIGHEST)
    public void onMerchant(org.bukkit.event.player.PlayerInteractEntityEvent e) {
        Player p = e.getPlayer();
        Run r = byPlayer.get(p.getUniqueId());
        if (r == null || r.room == null || !e.getRightClicked().equals(r.room.merchant)) return;
        e.setCancelled(true);
        Hero h = r.heroes.get(p.getUniqueId());
        if (e.getHand() == EquipmentSlot.HAND && h != null && !h.dead) eventMenu(p, r, h);
    }

    private Player heroSource(Entity damager) {
        if (damager instanceof Player p && inRun(p)) return p;
        if (damager instanceof Projectile pr && pr.getShooter() instanceof Player p && inRun(p)) return p;
        return null;
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onDamage(EntityDamageEvent e) {
        if (!isTower(e.getEntity().getWorld())) return;
        Entity victim = e.getEntity();
        Entity damager = e instanceof EntityDamageByEntityEvent by ? by.getDamager() : null;
        if (victim instanceof Player p) {
            Run r = byPlayer.get(p.getUniqueId());
            if (r == null) {
                // at the spawn nobody gets hurt
                e.setCancelled(true);
                return;
            }
            playerHurt(e, p, r, damager);
            return;
        }
        TowerFoe f = foeOf(victim);
        if (f == null) {
            if (victim.getScoreboardTags().contains(TowerFoe.TAG)) e.setCancelled(true);
            return;
        }
        Run r = byFoe.get(victim.getUniqueId());
        // foes don't hurt each other, nor do traps hurt them
        if (damager != null && (foeSource(damager) != null || damager.getScoreboardTags().contains("tower_trap"))) {
            e.setCancelled(true);
            return;
        }
        if (e.getCause() == EntityDamageEvent.DamageCause.FALL || e.getCause() == EntityDamageEvent.DamageCause.SUFFOCATION) {
            e.setCancelled(true);
            return;
        }
        e.setCancelled(false);
        Player hero = heroSource(damager);
        // a warded foe: arrows bounce off
        if (hero != null && !special && damager instanceof Projectile && f.trait == TowerFoe.Trait.WARDED) {
            e.setCancelled(true);
            damager.remove();
            world.playSound(victim.getLocation(), Sound.ITEM_SHIELD_BLOCK, 1f, 1.3f);
            world.spawnParticle(Particle.ENCHANTED_HIT, victim.getLocation().add(0, 1.2, 0), 10, 0.3, 0.4, 0.3, 0.1);
            hero.sendActionBar(Text.mm(tr(hero, "<aqua>Šípy se od něj odráží - jdi na něj mečem!", "<aqua>Arrows bounce off - use the sword!")));
            return;
        }
        if (hero != null) f.lastAction = tick;
        if (hero != null && !special) heroHits(e, hero, r, f, damager instanceof Projectile);
        if (f.bot != null) f.bot.hurt(e.getFinalDamage());
        if (f.body.getHealth() + f.body.getAbsorptionAmount() - e.getFinalDamage() <= 0) {
            e.setCancelled(true);
            Player killer = hero;
            if (killer == null && victim instanceof LivingEntity le && le.getKiller() != null) killer = le.getKiller();
            Player k2 = killer;
            Bukkit.getScheduler().runTask(plugin, () -> {
                if (f.alive() && r.room != null && r.room.foes.contains(f)) killed(r, f, k2);
            });
        }
    }

    /** A hero's hit on a foe, with everything the upgrades add. */
    private void heroHits(EntityDamageEvent e, Player p, Run r, TowerFoe f, boolean arrow) {
        Hero h = r.heroes.get(p.getUniqueId());
        if (h == null || h.dead) {
            e.setCancelled(true);
            return;
        }
        double mult = 1;
        if (r.mode == Mode.FREE) mult += 0.04 * data.of(p).perk(Perk.SMITH);
        if (f.tough()) mult += 0.10 * perk(p, r, Perk.HUNTER);
        mult += arrow ? 0.12 * h.lv(Up.FOCUS) : 0.10 * h.lv(Up.EDGE);
        // Flurry (made for 1.7 combat): a chain of hits on one enemy grows stronger, a break or a hit taken ends it
        if (!arrow && h.lv(Up.FURY) > 0) {
            if (f.body.getUniqueId().equals(h.flurryTarget) && tick - h.flurryAt <= 30) h.flurry = Math.min(5, h.flurry + 1);
            else h.flurry = 0;
            h.flurryTarget = f.body.getUniqueId();
            h.flurryAt = tick;
            mult += 0.03 * h.lv(Up.FURY) * h.flurry;
            if (h.flurry >= 3) world.spawnParticle(Particle.CRIT, f.body.getLocation().add(0, 1.2, 0), 4 + h.flurry * 2, 0.3, 0.4, 0.3, 0.1);
        }
        mult += 0.35 * h.lv(Up.GLASS);
        if (arrow && h.klass == TowerData.Klass.ARCHER) mult += 0.2;
        if (!arrow && h.klass == TowerData.Klass.BERSERKER) mult += 0.2;
        if (!arrow) mult += 0.5 * h.lv(Up.BLOOD_PACT);
        if (f.tough()) mult += 0.25 * h.lv(Up.SLAYER);
        if (h.lv(Up.BERSERK) > 0 && p.getHealth() < maxHealth(p) / 2) mult += 0.3;
        if (h.lv(Up.EXECUTE) > 0 && f.body.getHealth() < f.maxHealth * 0.2) mult += 0.5;
        // what doesn't burn feels the flaming blade as a harder one
        boolean fireproof = f.body instanceof org.bukkit.entity.Blaze || f.body instanceof org.bukkit.entity.MagmaCube || f.body instanceof org.bukkit.entity.WitherSkeleton;
        if (!arrow && fireproof) mult += 0.12 * h.lv(Up.FIRE);
        if (TowerUps.synergy(h.ups, Up.FIRE, Up.VENOM) && (fireproof || f.body.getFireTicks() > 0) && f.poison > 0) mult += 0.25;
        double critChance = 0.10 * h.lv(Up.CRIT) + 0.4 * h.lv(Up.STORM_EYE);
        boolean crit = critChance > 0 && r.rnd.nextDouble() < critChance;
        if (crit) {
            mult *= 1.6;
            world.spawnParticle(Particle.CRIT, f.body.getLocation().add(0, 1.2, 0), 20, 0.3, 0.4, 0.3, 0.2);
            world.playSound(f.body.getLocation(), Sound.ENTITY_PLAYER_ATTACK_CRIT, 1f, 1.2f);
        }
        mult *= traitMult(r, f, arrow);
        e.setDamage(e.getDamage() * mult);
        double dealt = e.getFinalDamage();
        LivingEntity b = f.body;
        if (arrow && h.lv(Up.ICE_ARROWS) > 0) {
            b.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, 60, 1));
            world.spawnParticle(Particle.SNOWFLAKE, b.getLocation().add(0, 1, 0), 12, 0.3, 0.5, 0.3, 0.02);
        }
        if (!arrow && h.lv(Up.SWEEP) > 0) {
            double part = dealt * (0.2 + 0.15 * h.lv(Up.SWEEP));
            Bukkit.getScheduler().runTask(plugin, () -> sweep(r, p, b, part));
        }
        if (!arrow) {
            if (h.lv(Up.FIRE) > 0) b.setFireTicks(Math.max(b.getFireTicks(), 60 + 40 * (h.lv(Up.FIRE) - 1)));
            if (h.lv(Up.FROST) > 0 && r.rnd.nextDouble() < 0.25 + 0.15 * (h.lv(Up.FROST) - 1)) {
                b.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, 40, 1));
                world.spawnParticle(Particle.SNOWFLAKE, b.getLocation().add(0, 1, 0), 15, 0.3, 0.5, 0.3, 0.02);
            }
            // a venom of our own: the game's poison does nothing to the undead, and most of the tower is undead
            if (h.lv(Up.VENOM) > 0 && r.rnd.nextDouble() < 0.3) {
                f.poison = Math.max(f.poison, h.lv(Up.VENOM));
                f.poisonUntil = tick + 70;
                f.poisoner = p.getUniqueId();
            }
            double vamp = 0.06 * h.lv(Up.VAMP) + (h.lv(Up.LORD) > 0 ? 0.12 : 0) + (h.klass == TowerData.Klass.BERSERKER ? 0.05 : 0);
            if (crit && TowerUps.synergy(h.ups, Up.CRIT, Up.VAMP)) vamp *= 2;
            if (vamp > 0) {
                double amt = dealt * vamp, room = maxHealth(p) - p.getHealth();
                heal(p, amt);
                if (h.lv(Up.LORD) > 0 && amt > room) p.setAbsorptionAmount(Math.min(8, p.getAbsorptionAmount() + amt - room));
            }
            h.hits++;
            if (h.lv(Up.CHAIN) > 0 && h.hits % 4 == 0) {
                int n = 2 + (h.lv(Up.CHAIN) - 1) + (TowerUps.synergy(h.ups, Up.CHAIN, Up.STORM) ? 2 : 0);
                double dmg = 4 + 2 * (h.lv(Up.CHAIN) - 1);
                Bukkit.getScheduler().runTask(plugin, () -> chain(r, p, b, n, dmg));
            }
            if (crit && h.lv(Up.STORM) > 0) Bukkit.getScheduler().runTask(plugin, () -> {
                world.strikeLightningEffect(b.getLocation());
                splash(r, p, b.getLocation(), 2.5, 6, false);
            });
        }
    }

/** Clean Cut: a share of a melee hit to every other enemy right by the target. */
    private void sweep(Run r, Player p, LivingEntity target, double dmg) {
        if (r.room == null || dmg < 0.5) return;
        for (TowerFoe o : new ArrayList<>(r.room.foes)) {
            if (!o.alive() || o.body.equals(target) || o.body.getLocation().distanceSquared(target.getLocation()) > 2.8 * 2.8) continue;
            special = true;
            try {
                o.body.damage(dmg, p);
            } finally {
                special = false;
            }
        }
        world.spawnParticle(Particle.SWEEP_ATTACK, target.getLocation().add(0, 1, 0), 1);
    }

    private void chain(Run r, Player p, LivingEntity from, int n, double dmg) {
        if (r.room == null) return;
        Location at = from.getLocation().add(0, 1, 0);
        int done = 0;
        for (TowerFoe o : new ArrayList<>(r.room.foes)) {
            if (done >= n || o.body.equals(from) || !o.alive() || o.body.getLocation().distanceSquared(at) > 36) continue;
            Location to = o.body.getLocation().add(0, 1, 0);
            Vector d = to.toVector().subtract(at.toVector());
            for (double t = 0; t < 1; t += 0.1) world.spawnParticle(Particle.ELECTRIC_SPARK, at.clone().add(d.clone().multiply(t)), 1, 0, 0, 0, 0);
            special = true;
            try {
                o.body.damage(dmg, p);
            } finally {
                special = false;
            }
            done++;
        }
        if (done > 0) world.playSound(at, Sound.ENTITY_LIGHTNING_BOLT_IMPACT, 0.4f, 1.6f);
    }

    /** Area damage of a hero (explosive arrows, lightning): no on-hit effects, so nothing chains forever. */
    private void splash(Run r, Player p, Location c, double radius, double dmg, boolean frost) {
        if (r.room == null) return;
        Hero h = r.heroes.get(p.getUniqueId());
        for (TowerFoe o : new ArrayList<>(r.room.foes)) {
            if (!o.alive() || o.body.getLocation().distanceSquared(c) > radius * radius) continue;
            double d = dmg;
            if (frost && h != null && TowerUps.synergy(h.ups, Up.FROST, Up.BOOM) && o.body.hasPotionEffect(PotionEffectType.SLOWNESS)) d *= 1.5;
            special = true;
            try {
                o.body.damage(d, p);
            } finally {
                special = false;
            }
        }
    }

    private void playerHurt(EntityDamageEvent e, Player p, Run r, Entity damager) {
        Hero h = r.heroes.get(p.getUniqueId());
        if (h == null || h.dead || r.state == State.BUILDING) {
            e.setCancelled(true);
            return;
        }
        if (damager instanceof Player) {
            e.setCancelled(true);
            return;
        }
        // their own arrow, a heroes' explosion
        if (damager instanceof Projectile pr && pr.getShooter() instanceof Player) {
            e.setCancelled(true);
            return;
        }
        if (tick < h.invulnUntil) {
            e.setCancelled(true);
            return;
        }
        // Evasion: now and then a blow simply misses
        double dodge = 0.07 * h.lv(Up.DODGE) + 0.15 * h.lv(Up.SHADOW_CLOAK);
        if (dodge > 0 && damager != null && r.rnd.nextDouble() < dodge) {
            e.setCancelled(true);
            world.spawnParticle(Particle.CLOUD, p.getLocation().add(0, 1, 0), 8, 0.3, 0.4, 0.3, 0.02);
            p.playSound(p.getLocation(), Sound.ENTITY_BREEZE_DEFLECT, 0.7f, 1.4f);
            p.sendActionBar(Text.mm(tr(p, "<aqua>Úhyb!", "<aqua>Dodged!")));
            return;
        }
        TowerFoe f = foeSource(damager);
        if (f != null) f.lastAction = tick;
        if (f != null && !special) e.setDamage(f.blow(e.getDamage(), damager instanceof Projectile));
        // a vampire heals from its hits
        if (f != null && !special && f.trait == TowerFoe.Trait.VAMPIRIC && f.alive() && !p.isBlocking()) {
            double back = e.getFinalDamage() * 1.5;
            f.body.setHealth(Math.min(f.body.getAttribute(Attribute.MAX_HEALTH).getValue(), f.body.getHealth() + back));
            world.spawnParticle(Particle.DAMAGE_INDICATOR, f.body.getLocation().add(0, 1.6, 0), 3, 0.2, 0.2, 0.2, 0.05);
        }
        if (e.getCause() == EntityDamageEvent.DamageCause.FALL) {
            e.setCancelled(true);
            return;
        }
        h.flurry = 0;
        double curse = 1 + 0.25 * h.lv(Up.GREED_CROWN) + 0.3 * h.lv(Up.STORM_EYE);
        if (curse > 1) e.setDamage(e.getDamage() * curse);
        double reduce = Math.min(0.6, 0.06 * h.lv(Up.HIDE) + (h.klass == TowerData.Klass.KNIGHT ? 0.08 : 0) + 0.03 * perk(p, r, Perk.TEMPER));
        if (reduce > 0) e.setDamage(e.getDamage() * (1 - reduce));
        if (e.getFinalDamage() > 0.01) h.hurtThisFloor = true;
        // thorns: a part of a melee hit goes back
        if (f != null && h.lv(Up.THORNS) > 0 && damager instanceof LivingEntity && !special) {
            double back = e.getDamage() * 0.2 * h.lv(Up.THORNS) * (TowerUps.synergy(h.ups, Up.THORNS, Up.HIDE) ? 2 : 1);
            Bukkit.getScheduler().runTask(plugin, () -> {
                if (!f.alive()) return;
                special = true;
                try {
                    f.body.damage(back, p);
                } finally {
                    special = false;
                }
                world.spawnParticle(Particle.DAMAGE_INDICATOR, f.body.getLocation().add(0, 1.4, 0), 3, 0.2, 0.2, 0.2, 0.1);
            });
        }
        if (p.getHealth() + p.getAbsorptionAmount() - e.getFinalDamage() > 0) return;
        // a deadly blow: something may still save the hero, else it kills (onPlayerDeath goes on from there)
        if (h.lv(Up.SECOND) > 0 && !h.secondUsed) {
            e.setCancelled(true);
            h.secondUsed = true;
            p.setHealth(Math.min(maxHealth(p), 4));
            h.invulnUntil = tick + 40;
            p.playSound(p.getLocation(), Sound.ITEM_TOTEM_USE, 0.6f, 1.4f);
            say(p, "<yellow>Druhý dech!", "<yellow>Second wind!");
            return;
        }
        if (h.lv(Up.PHOENIX) > 0 && !h.phoenixUsed) {
            e.setCancelled(true);
            h.phoenixUsed = true;
            p.setHealth(maxHealth(p));
            h.invulnUntil = tick + 60;
            world.spawnParticle(Particle.FLAME, p.getLocation().add(0, 1, 0), 120, 2, 0.6, 2, 0.15);
            world.spawnParticle(Particle.TOTEM_OF_UNDYING, p.getLocation().add(0, 1, 0), 80, 0.5, 1, 0.5, 0.5);
            world.playSound(p.getLocation(), Sound.ITEM_TOTEM_USE, 1f, 0.8f);
            Bukkit.getScheduler().runTask(plugin, () -> splash(r, p, p.getLocation(), 5, 10, false));
            for (Player o : r.online()) say(o, "<gold>" + p.getName() + " vstal(a) z popela jako Fénix!", "<gold>" + p.getName() + " rose from the ashes like a Phoenix!");
        }
    }

    /** A hero really died (the death screen is up): the party fights on without them, or the run is over. */
    private void died(Run r, Player p) {
        Hero h = r.heroes.get(p.getUniqueId());
        if (h == null || h.dead || r.state == State.ENDED) return;
        h.dead = true;
        world.spawnParticle(Particle.LARGE_SMOKE, p.getLocation().add(0, 1, 0), 30, 0.3, 0.6, 0.3, 0.03);
        world.spawnParticle(Particle.SOUL, p.getLocation().add(0, 0.6, 0), 14, 0.3, 0.4, 0.3, 0.04);
        data.of(p).deaths++;
        if (!r.alive().isEmpty()) {
            // the fallen one watches (onRespawn) and comes back on the next floor
            for (Player o : r.online()) if (!o.equals(p)) say(o, "<red>" + p.getName() + " padl(a)! <gray>Vrátí se na dalším patře.", "<red>" + p.getName() + " fell! <gray>They come back on the next floor.");
            respawnSoon(p, 50L);
            if (r.state == State.CHOOSE) {
                h.chose = true;
                Bukkit.getScheduler().runTask(plugin, () -> {
                    if (r.state == State.CHOOSE) allChose(r);
                });
            }
            return;
        }
        // the whole party is down: the run is over
        for (Player o : r.online()) Sfx.play(o, Sfx.OUT, 0.8f, 0.8f);
        respawnSoon(p, 160L);
        // (not inside the blow itself: the foes are taken away with the room)
        Bukkit.getScheduler().runTask(plugin, () -> {
            for (UUID u : new ArrayList<>(r.members)) endHero(r, u, "death", 0.75);
        });
    }

    /** Whoever doesn't click the death screen away gets up on their own after a while. */
    private void respawnSoon(Player p, long ticks) {
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (p.isOnline() && p.isDead() && isTower(p.getWorld())) p.spigot().respawn();
        }, ticks);
    }

    private void ensureShield(Player p) {
        if (!p.isOnline() || !inRun(p)) return;
        PlayerInventory inv = p.getInventory();
        if (inv.getItemInOffHand().getType() == Material.SHIELD || inv.contains(Material.SHIELD)) return;
        ItemStack shield = Items.unbreakable(new ItemStack(Material.SHIELD));
        if (inv.getItemInOffHand().getType().isAir()) inv.setItemInOffHand(shield);
        else inv.addItem(shield);
        p.updateInventory();
    }

    /** No empty bottles after a drink. */
    @EventHandler
    public void onDrink(org.bukkit.event.player.PlayerItemConsumeEvent e) {
        Player p = e.getPlayer();
        if (!inRun(p) || e.getItem().getType() != Material.POTION) return;
        Bukkit.getScheduler().runTask(plugin, () -> {
            p.getInventory().remove(Material.GLASS_BOTTLE);
            if (p.getInventory().getItemInOffHand().getType() == Material.GLASS_BOTTLE) p.getInventory().setItemInOffHand(Items.unbreakable(new ItemStack(Material.SHIELD)));
        });
    }

    /** What the last run paid, for the title after the respawn: coins, shards. */
    private final Map<UUID, long[]> lastPay = new HashMap<>();

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onPlayerDeath(org.bukkit.event.entity.PlayerDeathEvent e) {
        Player p = e.getPlayer();
        if (!isTower(p.getWorld())) return;
        e.deathMessage(null);
        e.getDrops().clear();
        e.setDroppedExp(0);
        e.setKeepInventory(true);
        e.setKeepLevel(true);
        Run r = byPlayer.get(p.getUniqueId());
        if (r == null) return;
        boolean last = r.alive().stream().allMatch(p::equals);
        String time = Text.mmss((int) ((System.currentTimeMillis() - r.startMs) / 1000));
        // only the one who died reads it, on their death screen
        e.setShowDeathMessages(true);
        e.deathScreenMessageOverride(Text.mm(last
                ? tr(p, "<gray>Věž tě porazila na patře <white>" + r.floor + "<gray> po <white>" + time, "<gray>The tower beat you on floor <white>" + r.floor + "<gray> after <white>" + time)
                : tr(p, "<gray>Tvoje parta bojuje dál. Vrátíš se na dalším patře.", "<gray>Your party fights on. You come back on the next floor.")));
        died(r, p);
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onRespawn(org.bukkit.event.player.PlayerRespawnEvent e) {
        Player p = e.getPlayer();
        if (!isTower(p.getWorld())) return;
        Run r = byPlayer.get(p.getUniqueId());
        if (r != null && r.room != null) {
            // the party is still in there: watch it
            Location in = entrance(r.room, 0).add(0, 2, 0);
            e.setRespawnLocation(in);
            Bukkit.getScheduler().runTask(plugin, () -> {
                Hero h = r.heroes.get(p.getUniqueId());
                if (!p.isOnline() || byPlayer.get(p.getUniqueId()) != r || h == null || !h.dead) return;
                p.setGameMode(GameMode.SPECTATOR);
                p.showTitle(Title.title(Text.mm("<red><bold>" + PackIcons.title(tr(p, "PADL JSI", "YOU FELL"))), Text.mm(tr(p, "<gray>Sleduješ partu, vrátíš se na dalším patře.", "<gray>You are watching your party until the next floor.")),
                        Title.Times.times(Duration.ofMillis(200), Duration.ofSeconds(2), Duration.ofMillis(600))));
            });
            return;
        }
        e.setRespawnLocation(spawn.arrival());
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (!p.isOnline() || !isTower(p.getWorld()) || inRun(p)) return;
            toSpawn(p);
            runOver(p);
        }, 2L);
    }

    /** Back at the spawn after the last blow: what the run brought. */
    private void runOver(Player p) {
        long[] pay = lastPay.remove(p.getUniqueId());
        p.showTitle(Title.title(Text.mm("<red><bold>" + PackIcons.title(tr(p, "KONEC RUNU", "RUN OVER"))),
                Text.mm(pay == null ? tr(p, "<gray>Věž počká. Zkus to znovu!", "<gray>The tower will wait. Try again!") : "<gold>+" + pay[0] + " ⛁ <dark_gray>· <aqua>+" + pay[1] + " ⬢"),
                Title.Times.times(Duration.ofMillis(200), Duration.ofMillis(2600), Duration.ofMillis(600))));
    }

    @EventHandler
    public void onToggleFlight(PlayerToggleFlightEvent e) {
        Player p = e.getPlayer();
        Run r = byPlayer.get(p.getUniqueId());
        if (r == null || !e.isFlying() || p.getGameMode() == GameMode.SPECTATOR) return;
        Hero h = r.heroes.get(p.getUniqueId());
        if (h == null || h.lv(Up.JUMP) == 0) return;
        e.setCancelled(true);
        p.setFlying(false);
        p.setAllowFlight(false);
        Vector v = p.getLocation().getDirection().setY(0);
        if (v.lengthSquared() > 0) v.normalize();
        p.setVelocity(v.multiply(0.6).setY(0.75));
        world.spawnParticle(Particle.CLOUD, p.getLocation(), 10, 0.3, 0.05, 0.3, 0.02);
        world.playSound(p.getLocation(), Sound.ENTITY_BREEZE_JUMP, 0.6f, 1.4f);
    }

    @EventHandler
    public void onProjectileHit(ProjectileHitEvent e) {
        if (!isTower(e.getEntity().getWorld())) return;
        Projectile pr = e.getEntity();
        if (pr instanceof Arrow && pr.getShooter() instanceof Player p) {
            Run r = byPlayer.get(p.getUniqueId());
            Hero h = r == null ? null : r.heroes.get(p.getUniqueId());
            if (h != null && h.lv(Up.BOOM) > 0) {
                Location at = pr.getLocation();
                world.spawnParticle(Particle.EXPLOSION, at, 1);
                world.playSound(at, Sound.ENTITY_GENERIC_EXPLODE, 0.5f, 1.4f);
                Bukkit.getScheduler().runTask(plugin, () -> splash(r, p, at, 2.5, 5 + 2 * (h.lv(Up.BOOM) - 1), true));
            }
        }
        // no arrows lying about
        if (pr instanceof AbstractArrow) Bukkit.getScheduler().runTaskLater(plugin, pr::remove, 20L);
    }

    /** Foes stay in their room. */
    @EventHandler(ignoreCancelled = true)
    public void onFoeTeleport(EntityTeleportEvent e) {
        Run r = byFoe.get(e.getEntity().getUniqueId());
        if (r == null || r.room == null || e.getTo() == null) return;
        // only onto ground one can walk to
        if (!r.room.inside(e.getTo()) || !r.room.walkableAt(e.getTo())) e.setCancelled(true);
    }

    /** Foes never turn on each other. */
    @EventHandler(ignoreCancelled = true)
    public void onTarget(EntityTargetEvent e) {
        if (e.getTarget() == null || !isTower(e.getEntity().getWorld())) return;
        if (e.getTarget().getScoreboardTags().contains(TowerFoe.TAG) || e.getTarget() instanceof Player t && !inRun(t)) e.setCancelled(true);
    }

    @EventHandler
    public void onDeath(EntityDeathEvent e) {
        if (!isTower(e.getEntity().getWorld()) || e.getEntity() instanceof Player) return;
        e.getDrops().clear();
        e.setDroppedExp(0);
        DuelBot.LIVE.remove(e.getEntity().getUniqueId());
        Run r = byFoe.remove(e.getEntity().getUniqueId());
        if (r != null && r.room != null) r.room.foes.removeIf(f -> f.body.equals(e.getEntity()));
    }

    @EventHandler
    public void onFood(FoodLevelChangeEvent e) {
        if (isTower(e.getEntity().getWorld())) e.setCancelled(true);
    }

    @EventHandler
    public void onDrop(PlayerDropItemEvent e) {
        if (isTower(e.getPlayer().getWorld())) e.setCancelled(true);
    }

    @EventHandler
    public void onSwap(PlayerSwapHandItemsEvent e) {
        if (isTower(e.getPlayer().getWorld()) && !inRun(e.getPlayer())) e.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onInvClick(InventoryClickEvent e) {
        if (!(e.getWhoClicked() instanceof Player p) || !isTower(p.getWorld())) return;
        if (e.getView().getTopInventory().getHolder() instanceof Menu) return;
        if (!inRun(p) && p.getGameMode() != GameMode.CREATIVE) e.setCancelled(true);
        // the tower's own items stay where they are
        if (Items.tag(e.getCurrentItem()) != null && Items.tag(e.getCurrentItem()).startsWith("tw_")) e.setCancelled(true);
    }

    // ================================================================ clicking

    @EventHandler(priority = EventPriority.HIGH)
    public void onInteract(PlayerInteractEvent e) {
        Player p = e.getPlayer();
        if (!isTower(p.getWorld())) return;
        if (e.getHand() == EquipmentSlot.OFF_HAND) return;
        String tag = Items.tag(e.getItem());
        Run r = byPlayer.get(p.getUniqueId());
        if (tag != null && tag.startsWith("tw_") && (e.getAction() == Action.RIGHT_CLICK_AIR || e.getAction() == Action.RIGHT_CLICK_BLOCK)) {
            e.setCancelled(true);
            switch (tag) {
                case "tw_start" -> startMenu(p);
                case "tw_perks" -> perkMenu(p);
                case "tw_stats" -> statsMenu(p);
                case "tw_top" -> topMenu(p);
                case "tw_help" -> {
                    help(p);
                    guide(p);
                }
                case "tw_lobby" -> leave(p);
                case "tw_build" -> buildMenu(p);
                case "tw_quit" -> confirmQuit(p);
                case "tw_shop" -> shop(p);
                case "tw_ups" -> {
                    if (r != null) offerMenu(p, r, r.heroes.get(p.getUniqueId()));
                }
            }
            return;
        }
        Block b = e.getClickedBlock();
        if (b == null) return;
        if (r == null) {
            if (p.getGameMode() != GameMode.CREATIVE && e.getAction() != Action.PHYSICAL) e.setCancelled(true);
            return;
        }
        if (e.getAction() == Action.PHYSICAL) return;
        // nothing in the rooms opens or changes (chests, doors, buttons) except through the game
        boolean click = e.getAction() == Action.RIGHT_CLICK_BLOCK || e.getAction() == Action.LEFT_CLICK_BLOCK;
        if (!click || r.room == null) return;
        Room room = r.room;
        Material m = b.getType();
        if (m == Material.CHEST || m.isInteractable() && m != Material.ANVIL) e.setCancelled(true);
        int lx = b.getX() - room.ox, ly = b.getY() - room.oy, lz = b.getZ() - room.oz;
        Hero h = r.heroes.get(p.getUniqueId());
        if (h == null || h.dead) return;
        if (r.state == State.PLAY && room.puzzle != null) {
            int thing = room.puzzle.hit(lx, ly, lz);
            if (thing >= 0) {
                e.setCancelled(true);
                room.puzzle.click(p, thing);
                return;
            }
        }
        for (int[] st : room.plan.stashes)
            if (st[0] == lx && st[1] == ly && st[2] == lz) {
                e.setCancelled(true);
                stash(p, r, h, b, st);
                return;
            }
        if (room.spec.kind() == Kind.REWARD && r.state != State.ENDED) {
            for (int i = 0; i < room.plan.chests.size(); i++) {
                int[] c = room.plan.chests.get(i);
                if (c[0] == lx && c[1] == ly && c[2] == lz) {
                    e.setCancelled(true);
                    rewardChest(p, r, h, i);
                    return;
                }
            }
        }
        if (room.spec.kind() == Kind.EVENT && room.plan.altar != null && Math.abs(lx - TowerBuild.MID) <= 1 && Math.abs(lz - TowerBuild.MID) <= 1 && ly >= 1 && ly <= room.plan.altar[1]) {
            e.setCancelled(true);
            eventMenu(p, r, h);
        }
    }

/** A hidden chest: only once every enemy of the room is down; every hero can loot it once. */
    private void stash(Player p, Run r, Hero h, Block b, int[] st) {
        Room room = r.room;
        boolean clear = r.cleared >= r.floor || (room.spec.kind() == Kind.REWARD || room.spec.kind() == Kind.EVENT) && !room.ambush && room.foes.isEmpty();
        if (!clear || !room.foes.isEmpty()) {
            p.sendActionBar(Text.mm(tr(p, "<red>Zamčeno. Nejdřív poraz všechny nepřátele!", "<red>Locked. Defeat every enemy first!")));
            p.playSound(b.getLocation(), Sound.BLOCK_CHEST_LOCKED, 0.8f, 1f);
            return;
        }
        String key = st[0] + "," + st[1] + "," + st[2] + ":" + p.getUniqueId();
        if (!room.looted.add(key)) {
            p.sendActionBar(Text.mm(tr(p, "<gray>Tuhle bednu už jsi vybral(a).", "<gray>You have looted this one already.")));
            return;
        }
        String spot = st[0] + "," + st[1] + "," + st[2];
        long done = r.online().stream().filter(o -> room.looted.contains(spot + ":" + o.getUniqueId())).count();
        // the lid opens: for good once everyone has looted it, else it shuts again
        boolean all = done >= r.alive().size();
        TowerProps.ChestView view = room.marks.get(spot);
        if (view != null) {
            view.open();
            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                if (all) view.empty();
                else view.close();
            }, all ? 12L : 34L);
        }
        int phase = r.phase();
        double mult = 1 + 0.5 * r.ascension();
        long coins;
        int shards = 0, arrows = 0;
        String what;
        switch (st[3]) {
            case 1 -> {
                coins = Math.round((10 + r.rnd.nextInt(9) + 3 * phase) * mult);
                shards = 2;
                arrows = r.rnd.nextBoolean() ? 8 : 0;
                what = tr(p, "<aqua>Vzácná truhla", "<aqua>A rare chest");
            }
            case 2 -> {
                coins = Math.round((18 + r.rnd.nextInt(16) + 4 * phase) * mult);
                shards = 3 + r.rnd.nextInt(3);
                what = tr(p, "<light_purple>Legendární truhla", "<light_purple>A legendary chest");
            }
            default -> {
                coins = Math.round((6 + r.rnd.nextInt(7) + 2 * phase) * mult);
                shards = 1;
                what = tr(p, "Skrytá truhla", "A hidden chest");
            }
        }
        // Bounty Hunter: more out of every hidden chest
        int hunt = perk(p, r, Perk.TREASURE);
        coins = Math.round(coins * (1 + 0.25 * h.lv(Up.BOUNTY) + 0.25 * hunt));
        shards = (int) Math.round(shards * (1 + 0.5 * h.lv(Up.BOUNTY) + 0.25 * hunt));
        h.pot += coins;
        h.shards += shards;
        if (arrows > 0) p.getInventory().addItem(new ItemStack(Material.ARROW, arrows));
        Location at = b.getLocation().add(0.5, 1, 0.5);
        world.spawnParticle(st[3] == 2 ? Particle.TOTEM_OF_UNDYING : Particle.WAX_ON, at, st[3] == 2 ? 40 : 18, 0.3, 0.3, 0.3, 0.3);
        p.playSound(at, st[3] == 2 ? Sound.BLOCK_VAULT_OPEN_SHUTTER : st[3] == 1 ? Sound.BLOCK_ENDER_CHEST_OPEN : Sound.BLOCK_CHEST_OPEN, 1f, 1f);
        p.playSound(at, Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 0.7f, 1.4f);
        popup(b.getLocation().add(0.5, 1.1, 0.5), "<gold><bold>+" + coins + " ⛁" + (shards > 0 ? "  <aqua>+" + shards + " ⬢" : ""), 6);
        p.sendActionBar(Text.mm("<gold>" + what + "<gold>! +" + coins + " ⛁" + (shards > 0 ? " <aqua>+" + shards + " ⬢" : "") + (arrows > 0 ? tr(p, " <white>+" + arrows + " šípů", " <white>+" + arrows + " arrows") : "")));
    }

    /** Words that rise out of something and fade. */
    private void popup(Location at, String text, int delay) {
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (!(sign(at, text, 1f) instanceof org.bukkit.entity.TextDisplay d)) return;
            d.setBackgroundColor(org.bukkit.Color.fromARGB(0, 0, 0, 0));
            d.setShadowed(true);
            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                if (!d.isValid()) return;
                d.setInterpolationDelay(0);
                d.setInterpolationDuration(24);
                d.setTransformation(new org.bukkit.util.Transformation(new org.joml.Vector3f(0, 1.2f, 0), new org.joml.Quaternionf(), new org.joml.Vector3f(1.2f, 1.2f, 1.2f), new org.joml.Quaternionf()));
            }, 2L);
            Bukkit.getScheduler().runTaskLater(plugin, d::remove, 36L);
        }, delay);
    }

    /** The room's furniture and its hidden chests (basic, rare, legendary; no glow: they have to be found). */
    private void furnish(Run r) {
        Room room = r.room;
        for (TowerProps.Prop p : room.plan.props) room.view.add(world, room.at(0, 0, 0), p);
        for (int[] st : room.plan.stashes) {
            TowerModels.Chest kind = st[3] == 2 ? TowerModels.Chest.LEGENDARY : st[3] == 1 ? TowerModels.Chest.RARE : TowerModels.Chest.BASIC;
            room.marks.put(st[0] + "," + st[1] + "," + st[2], new TowerProps.ChestView(world, room.at(st), kind, st.length > 4 ? st[4] * 90f : 0f, 1f, TowerFoe.TAG + "_mark"));
        }
    }

    private void unmark(Room room) {
        for (TowerProps.ChestView c : room.marks.values()) c.remove();
        room.marks.clear();
        for (TowerProps.ChestView c : room.prizes) c.remove();
        room.prizes.clear();
        if (room.curse != null) room.curse.remove();
        if (room.puzzle != null) room.puzzle.remove();
        room.view.remove();
        for (Entity e : room.signs) if (e.isValid()) e.remove();
        room.signs.clear();
    }

    private void rewardChest(Player p, Run r, Hero h, int i) {
        if (h.claimed) {
            say(p, "Svou truhlu už sis vybral(a).", "You already picked your chest.");
            return;
        }
        h.claimed = true;
        Location at = r.room.at(r.room.plan.chests.get(i));
        if (i < r.room.prizes.size()) {
            TowerProps.ChestView view = r.room.prizes.get(i);
            view.open();
            // it stays open once everybody has picked
            boolean all = r.alive().stream().allMatch(o -> r.heroes.get(o.getUniqueId()).claimed);
            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                if (all) view.empty();
                else view.close();
            }, all ? 14L : 40L);
        }
        world.playSound(at, Sound.BLOCK_CHEST_OPEN, 1f, 1f);
        world.spawnParticle(Particle.WAX_ON, at.clone().add(0, 1, 0), 20, 0.3, 0.3, 0.3, 0.5);
        switch (i) {
            case 0 -> {
                p.setHealth(maxHealth(p));
                p.setAbsorptionAmount(Math.max(p.getAbsorptionAmount(), 4));
                say(p, "<green>Léčivá truhla: plné zdraví a štít.", "<green>Healing chest: full health and a shield.");
            }
            case 1 -> {
                double c = 20 + 10 * r.phase();
                h.pot += c;
                h.shards += 4;
                say(p, "<gold>Truhla s pokladem: +" + Math.round(c) + " coinů a <aqua>+4 ⬢ střepy<gold>.", "<gold>Treasure chest: +" + Math.round(c) + " coins and <aqua>+4 ⬢ shards<gold>.");
            }
            default -> offer(p, r, h, Rarity.RARE, "chest");
        }
    }

    private void eventMenu(Player p, Run r, Hero h) {
        Room room = r.room;
        Menu m = Menu.paint(p, 3, kindName(p, room.spec));
        switch (room.spec.event()) {
            case ALTAR -> {
                m.set(11, Items.make(Material.REDSTONE, tr(p, "<red><bold>Obětovat 2 srdce", "<red><bold>Sacrifice 2 hearts"),
                        tr(p, "<gray>Přijdeš natrvalo (v tomto runu) o 2 srdce", "<gray>You lose 2 hearts for this run"), tr(p, "<gray>a dostaneš nabídku <light_purple>epických<gray> vylepšení.", "<gray>and get an offer of <light_purple>epic<gray> upgrades.")), e -> {
                    p.closeInventory();
                    if (h.claimed) return;
                    if (maxHealth(p) <= 8) {
                        say(p, "Na to už nemáš dost srdcí.", "You don't have enough hearts for that.");
                        return;
                    }
                    h.claimed = true;
                    h.sacrificed += 4;
                    applyStats(p, r, h);
                    world.playSound(p.getLocation(), Sound.ENTITY_WITHER_HURT, 0.7f, 0.6f);
                    world.spawnParticle(Particle.DAMAGE_INDICATOR, p.getLocation().add(0, 1, 0), 15, 0.3, 0.4, 0.3, 0.1);
                    offer(p, r, h, Rarity.EPIC, "altar");
                });
                m.set(15, Items.make(Material.BARRIER, tr(p, "<gray>Odejít", "<gray>Walk away")), e -> p.closeInventory());
            }
            case MERCHANT -> {
                m.set(11, Items.make(Material.GLISTERING_MELON_SLICE, tr(p, "<green><bold>Plné zdraví", "<green><bold>Full health"), tr(p, "<gray>Cena: <gold>25 ⛁ <gray>(z coinů runu)", "<gray>Price: <gold>25 ⛁ <gray>(run coins)")), e -> {
                    if (h.pot < 25) {
                        say(p, "Nemáš dost coinů z runu.", "Not enough run coins.");
                        return;
                    }
                    h.pot -= 25;
                    p.setHealth(maxHealth(p));
                    p.playSound(p.getLocation(), Sound.ENTITY_VILLAGER_YES, 1f, 1f);
                    p.closeInventory();
                });
                m.set(13, Items.make(Material.ENCHANTED_BOOK, tr(p, "<aqua><bold>Vzácné vylepšení", "<aqua><bold>Rare upgrade"), tr(p, "<gray>Cena: <gold>50 ⛁ <gray>(jednou)", "<gray>Price: <gold>50 ⛁ <gray>(once)")), e -> {
                    if (h.claimed || h.pot < 50) {
                        say(p, h.claimed ? "To už sis koupil(a)." : "Nemáš dost coinů z runu.", h.claimed ? "You bought that already." : "Not enough run coins.");
                        return;
                    }
                    h.pot -= 50;
                    h.claimed = true;
                    p.closeInventory();
                    p.playSound(p.getLocation(), Sound.ENTITY_VILLAGER_YES, 1f, 1f);
                    offer(p, r, h, Rarity.RARE, "merchant");
                });
                m.set(15, Items.make(Material.ARROW, tr(p, "<white><bold>16 šípů", "<white><bold>16 arrows"), tr(p, "<gray>Cena: <gold>10 ⛁", "<gray>Price: <gold>10 ⛁")), e -> {
                    if (h.pot < 10) {
                        say(p, "Nemáš dost coinů z runu.", "Not enough run coins.");
                        return;
                    }
                    h.pot -= 10;
                    p.getInventory().addItem(new ItemStack(Material.ARROW, 16));
                    p.playSound(p.getLocation(), Sound.ENTITY_VILLAGER_YES, 1f, 1f);
                });
            }
            case CURSED -> m.set(13, Items.make(Material.ENDER_CHEST, tr(p, "<dark_purple><bold>Otevřít prokletou truhlu", "<dark_purple><bold>Open the cursed chest"),
                    tr(p, "<gray>Buď <gold>legendární<gray> vylepšení,", "<gray>Either a <gold>legendary<gray> upgrade,"), tr(p, "<gray>nebo přepadení elitami...", "<gray>or an ambush of elites..."), tr(p, "<gray>(jednou za místnost)", "<gray>(once per room)")), e -> {
                p.closeInventory();
                if (room.ambush || h.claimed) return;
                for (Hero o : r.heroes.values()) o.claimed = true;
                if (room.curse != null) {
                    room.curse.open();
                    room.curse.empty();
                }
                boolean lucky = new Random(room.spec.seed() ^ 0x5DEECE66DL).nextBoolean();
                if (lucky) {
                    world.playSound(p.getLocation(), Sound.UI_TOAST_CHALLENGE_COMPLETE, 1f, 1f);
                    offer(p, r, h, Rarity.LEGENDARY, "cursed");
                } else {
                    room.ambush = true;
                    closeGate(room);
                    // nobody is left standing outside
                    for (Player o : r.alive()) if (room.lz(o.getLocation()) < 1) o.teleport(room.at(TowerBuild.MID + 0.5, 1, 5.5));
                    for (Player o : r.online()) say(o, "<dark_red>Past! Brána se zavřela.", "<dark_red>A trap! The gate slammed shut.");
                    world.playSound(p.getLocation(), Sound.ENTITY_EVOKER_PREPARE_SUMMON, 1f, 0.6f);
                    spawnElites(r);
                }
            });
            case FOUNTAIN -> m.set(13, Items.make(Material.WATER_BUCKET, tr(p, "<aqua><bold>Napít se z pramene", "<aqua><bold>Drink from the spring"),
                    tr(p, "<gray>Plné zdraví, 4 srdce štítu", "<gray>Full health, 4 hearts of shield"), tr(p, "<gray>a nabídka vylepšení.", "<gray>and an upgrade offer.")), e -> {
                p.closeInventory();
                if (h.claimed) return;
                h.claimed = true;
                p.setHealth(maxHealth(p));
                p.setAbsorptionAmount(8);
                world.playSound(p.getLocation(), Sound.ENTITY_GENERIC_DRINK, 1f, 1f);
                offer(p, r, h, Rarity.COMMON, "fountain");
            });
        }
        m.fill(Material.BLACK_STAINED_GLASS_PANE);
        p.openInventory(m.getInventory());
    }

    @EventHandler(ignoreCancelled = true)
    public void onMove(PlayerMoveEvent e) {
        Player p = e.getPlayer();
        if (!isTower(p.getWorld()) || !e.hasChangedBlock() || inRun(p)) return;
        if (e.getTo().getY() < 80) {
            p.teleport(spawn.arrival());
            return;
        }
        if (spawn.inGate(e.getTo())) {
            long now = System.currentTimeMillis();
            if (now - gateCooldown.getOrDefault(p.getUniqueId(), 0L) < 3000) return;
            gateCooldown.put(p.getUniqueId(), now);
            p.playSound(p.getLocation(), Sound.BLOCK_END_PORTAL_FRAME_FILL, 0.8f, 1.2f);
            startMenu(p);
        }
    }

    // ================================================================ menus

    void buildMenu(Player p) {
        Run r = byPlayer.get(p.getUniqueId());
        if (r == null) return;
        Hero h = r.heroes.get(p.getUniqueId());
        Menu m = Menu.paint(p, 3, tr(p, "Tvůj build · patro ", "Your build · floor ") + r.floor);
        int slot = 0;
        for (Map.Entry<Up, Integer> e : h.ups.entrySet()) {
            if (slot >= 18) break;
            Up u = e.getKey();
            m.set(slot++, Items.make(u.icon, u.rarity.color + "<bold>" + u.name(p) + " " + roman(e.getValue()), u.rarity.label(p), "", "<white>" + u.desc(p)));
        }
        m.set(22, buildItem(p, h));
        m.fill(Material.BLACK_STAINED_GLASS_PANE);
        p.openInventory(m.getInventory());
    }

    private void confirmQuit(Player p) {
        Run r = byPlayer.get(p.getUniqueId());
        if (r == null) return;
        Hero h = r.heroes.get(p.getUniqueId());
        boolean full = r.afterBoss && r.state == State.READY;
        Menu m = Menu.paint(p, 3, tr(p, "Opustit run?", "Leave the run?"));
        long est = Math.round(h.pot * (full ? 1 : 0.75));
        m.set(11, Items.make(Material.LIME_CONCRETE, tr(p, "<green><bold>Ano, odejít", "<green><bold>Yes, leave"),
                tr(p, "<gray>Odměna: <gold>~", "<gray>Reward: <gold>~") + est + " ⛁ " + (full ? tr(p, "<green>(plná)", "<green>(full)") : tr(p, "<yellow>(75 %)", "<yellow>(75%)"))), e -> {
            p.closeInventory();
            leaveRun(p);
        });
        m.set(15, Items.make(Material.RED_CONCRETE, tr(p, "<red><bold>Ne, pokračovat", "<red><bold>No, keep climbing")), e -> p.closeInventory());
        m.fill(Material.BLACK_STAINED_GLASS_PANE);
        p.openInventory(m.getInventory());
    }

    void statsMenu(Player p) {
        TowerData.Stats st = data.of(p);
        Menu m = Menu.paint(p, 4, tr(p, "Statistiky věže", "Tower stats"));
        Long ds = data.dailyScore(p.getUniqueId()), ws = data.weeklyScore(p.getUniqueId());
        m.set(11, Items.make(Material.NETHER_STAR, tr(p, "<gold><bold>Rekordy", "<gold><bold>Records"),
                tr(p, "<gray>Nejvyšší patro (Volný výstup): <white>", "<gray>Highest floor (Free Climb): <white>") + st.bestFree,
                tr(p, "<gray>Nejvyšší patro (Denní výzva): <white>", "<gray>Highest floor (Daily Challenge): <white>") + st.bestDaily,
                tr(p, "<gray>Dnes: <white>", "<gray>Today: <white>") + (ds == null ? "-" : TowerData.floorOf(ds) + " (#" + data.dailyPlace(p.getUniqueId()) + ")"),
                tr(p, "<gray>Tento týden: <white>", "<gray>This week: <white>") + (ws == null ? "-" : TowerData.floorOf(ws) + " (#" + data.weeklyPlace(p.getUniqueId()) + ")")));
        m.set(13, Items.make(Material.IRON_SWORD, tr(p, "<red><bold>Souboje", "<red><bold>Combat"),
                tr(p, "<gray>Runy: <white>", "<gray>Runs: <white>") + st.runs,
                tr(p, "<gray>Zdolaná patra: <white>", "<gray>Floors cleared: <white>") + st.floors,
                tr(p, "<gray>Zabití: <white>", "<gray>Kills: <white>") + st.kills,
                tr(p, "<gray>Poražení bossové: <white>", "<gray>Bosses defeated: <white>") + st.bosses,
                tr(p, "<gray>Vyřešené hádanky: <white>", "<gray>Puzzles solved: <white>") + st.puzzles,
                tr(p, "<gray>Smrti: <white>", "<gray>Deaths: <white>") + st.deaths));
        m.set(15, Items.make(Material.GOLD_INGOT, tr(p, "<yellow><bold>Odměny", "<yellow><bold>Rewards"),
                tr(p, "<gray>Střepy věže: <aqua>", "<gray>Tower shards: <aqua>") + st.shards + " ⬢ <dark_gray>(" + tr(p, "celkem ", "total ") + st.shardsEarned + ")",
                tr(p, "<gray>Vydělané coiny: <gold>", "<gray>Coins earned: <gold>") + Text.fmt(st.coins),
                tr(p, "<gray>Čas ve věži: <white>", "<gray>Time in the tower: <white>") + (st.timeMs / 60000) + " min"));
        List<String> hist = new ArrayList<>();
        if (st.history.isEmpty()) hist.add(tr(p, "<gray>Zatím žádný run.", "<gray>No run yet."));
        for (String line : st.history) {
            String[] s = line.split("\\|");
            if (s.length < 6) continue;
            String mode = s[1].equals("DAILY") ? tr(p, "Denní", "Daily") : tr(p, "Volný", "Free");
            String end = switch (s[5]) {
                case "death" -> tr(p, "<red>smrt", "<red>death");
                case "cashout" -> tr(p, "<green>odchod po bossovi", "<green>left after a boss");
                case "quit" -> tr(p, "<red>odpojení", "<red>disconnect");
                default -> tr(p, "<yellow>odchod", "<yellow>left");
            };
            hist.add("<dark_gray>" + s[0] + " <gray>" + mode + " <white>" + tr(p, "patro ", "floor ") + s[2] + " <dark_gray>" + Text.mmss(Integer.parseInt(s[3])) + " <gold>+" + s[4] + " " + end);
        }
        m.set(22, Items.make(Material.WRITABLE_BOOK, tr(p, "<aqua><bold>Historie runů", "<aqua><bold>Run history"), hist));
        m.fill(Material.BLACK_STAINED_GLASS_PANE);
        p.openInventory(m.getInventory());
    }

    void topMenu(Player p) {
        Menu m = Menu.paint(p, 3, tr(p, "Žebříčky věže", "Tower leaderboards"));
        m.set(11, Items.make(Material.CLOCK, tr(p, "<gold><bold>Dnes · Denní výzva", "<gold><bold>Today · Daily Challenge"), board(p, data.top(false, 10), TowerData.DAILY_PRIZE)));
        m.set(13, Items.make(Material.GOLDEN_HELMET, tr(p, "<yellow><bold>Tento týden", "<yellow><bold>This week"), board(p, data.top(true, 10), TowerData.WEEKLY_PRIZE)));
        m.set(15, Items.make(Material.NETHER_STAR, tr(p, "<aqua><bold>Navždy · Volný výstup", "<aqua><bold>All time · Free Climb"), board(p, data.topFree(10), null)));
        m.fill(Material.BLACK_STAINED_GLASS_PANE);
        p.openInventory(m.getInventory());
    }

    List<String> board(Player p, List<Map.Entry<UUID, Long>> top, long[] prize) {
        List<String> l = new ArrayList<>();
        String[] medal = {"<gold>", "<#c0c0c0>", "<#cd7f32>"};
        for (int i = 0; i < 10; i++) {
            StringBuilder sb = new StringBuilder(i < 3 ? medal[i] : "<gray>").append("#").append(i + 1).append(" ");
            if (i < top.size()) {
                long s = top.get(i).getValue();
                sb.append("<white>").append(data.name(top.get(i).getKey())).append(" <dark_gray>· <yellow>").append(tr(p, "patro ", "floor ")).append(TowerData.floorOf(s))
                        .append(" <dark_gray>").append(Text.mmss((int) TowerData.secondsOf(s)));
            } else sb.append("<dark_gray>???");
            l.add(sb.toString());
        }
        if (prize != null) {
            l.add("");
            l.add(tr(p, "<gray>Odměny: <gold>", "<gray>Prizes: <gold>") + prize[0] + " / " + prize[1] + " / " + prize[2] + " ⛁");
        }
        return l;
    }

    void help(Player p) {
        p.closeInventory();
        boolean c = cs(p);
        String[] lines = c ? new String[]{
                "<gradient:#ff3b3b:#ffb03b><bold>ROGUELIKE TOWER</bold></gradient> <gray>- jak hrát",
                "<white>• <gray>Věž má <white>5 fází po 5 patrech<gray>: citadela, krypty, kovárna, observatoř a Rudá koruna. Na vrcholu každé fáze čeká <red>boss<gray>, uprostřed miniboss.",
                "<white>• <gray>Místnosti: vlny nepřátel, elity, pasti, parkour, hádanky, přežití, pokladnice a vzácné události.",
                "<white>• <gray>Po každém patře si vybereš <white>1 ze 3 vylepšení<gray> (běžné, vzácné, epické, legendární). Některá spolu tvoří <gold>synergie<gray>.",
                "<white>• <gray>Za branou se cesta často <white>dělí na dvě<gray>: nad každou je napsané, co tě čeká a co dostaneš. Vyber si boj, nebo zkoušku.",
                "<white>• <gray>Nepřátelé bojují jako hráči: uhýbají, blokují, střílí, léčí se. Útoky bossů se vždy předem ukážou na zemi.",
                "<white>• <gray>Smrt = konec runu (dostaneš 75 % odměn). Po bossovi můžeš odejít s <green>plnou odměnou<gray>.",
                "<white>• <gray>Za patra, elity, bossy a hádanky sbíráš <aqua>⬢ střepy věže<gray>. Mistr kovář za ně prodá trvalá vylepšení.",
                "<white>• <gold>Denní výzva<gray>: stejná věž pro všechny, denní a týdenní žebříček s odměnami. <aqua>Volný výstup<gray>: nová věž a tvoje trvalá vylepšení.",
                "<white>• <gray>Po 25. patře věž pokračuje znovu a těžší."}
                : new String[]{
                "<gradient:#ff3b3b:#ffb03b><bold>ROGUELIKE TOWER</bold></gradient> <gray>- how to play",
                "<white>• <gray>The tower has <white>5 phases of 5 floors<gray>: citadel, crypts, forge, observatory and the Redline Crown. A <red>boss<gray> waits at the top of each, a mini-boss halfway.",
                "<white>• <gray>Rooms: enemy waves, elites, traps, parkour, puzzles, survival, treasuries and rare events.",
                "<white>• <gray>After every floor pick <white>1 of 3 upgrades<gray> (common, rare, epic, legendary). Some make <gold>synergies<gray>.",
                "<white>• <gray>Behind the gate the way often <white>parts in two<gray>: what waits and what it pays stands over each. Choose a fight or a test.",
                "<white>• <gray>Enemies fight like players: they strafe, block, shoot and heal. Boss attacks always show on the ground first.",
                "<white>• <gray>Death ends the run (you get 75% of the rewards). After a boss you can leave with the <green>full reward<gray>.",
                "<white>• <gray>Floors, elites, bosses and puzzles give <aqua>⬢ tower shards<gray>. The Forge Master sells permanent upgrades for them.",
                "<white>• <gold>Daily Challenge<gray>: the same tower for everyone, daily and weekly boards with prizes. <aqua>Free Climb<gray>: a new tower and your permanent upgrades.",
                "<white>• <gray>After floor 25 the tower starts again, harder."};
        for (String s : lines) Text.msg(p, s);
    }

    void perkMenu(Player p) {
        TowerData.Stats st = data.of(p);
        Menu m = Menu.paint(p, 4, tr(p, "Vylepšení věže", "Tower upgrades"));
        int[] slots = {10, 11, 12, 13, 14, 15, 16, 20, 21, 22, 23, 24};
        Perk[] perks = Perk.values();
        for (int i = 0; i < perks.length; i++) {
            Perk k = perks[i];
            int lv = st.perk(k);
            List<String> lore = new ArrayList<>();
            lore.add("<white>" + (cs(p) ? k.dcs : k.den));
            lore.add("");
            lore.add(tr(p, "<gray>Úroveň: <white>", "<gray>Level: <white>") + lv + "<dark_gray>/" + k.max());
            lore.add(k.daily ? tr(p, "<green>Platí i v Denní výzvě", "<green>Also in the Daily Challenge") : tr(p, "<yellow>Jen Volný výstup <dark_gray>(férový žebříček)", "<yellow>Free Climb only <dark_gray>(a fair board)"));
            ItemStack it;
            if (lv >= k.max()) {
                lore.add("");
                lore.add(tr(p, "<gold>✔ Na maximu", "<gold>✔ Maxed"));
                it = Items.glow(Items.make(k.icon, "<gold><bold>" + (cs(p) ? k.cs : k.en), lore));
                m.set(slots[i], it);
                continue;
            }
            long cost = k.cost[lv];
            int req = k.req[lv];
            lore.add("");
            lore.add(tr(p, "<gray>Další úroveň: <aqua>", "<gray>Next level: <aqua>") + Text.fmt(cost) + " ⬢" + (st.shards < cost ? tr(p, " <red>(chybí " + (cost - st.shards) + ")", " <red>(" + (cost - st.shards) + " short)") : ""));
            boolean ok = st.bestFree >= req;
            if (req > 0) lore.add((ok ? "<green>✔ " : "<red>✘ ") + tr(p, "<gray>Potřeba: patro ", "<gray>Needs: floor ") + req + tr(p, " ve Volném výstupu", " in Free Climb"));
            lore.add("");
            lore.add(ok ? tr(p, "<green>▶ Klikni pro koupi", "<green>▶ Click to buy") : tr(p, "<red>Zatím zamčeno", "<red>Locked for now"));
            it = Items.make(ok ? k.icon : Material.GRAY_DYE, (ok ? "<aqua><bold>" : "<dark_gray><bold>") + (cs(p) ? k.cs : k.en), lore);
            m.label(slots[i], tr(p, k.cs, k.en).split(" ")[0] + (ok ? "|~" + Text.fmt(cost) + " ◆" : ""));
            if (tr(p, k.cs, k.en).contains(" ") && !ok) m.label(slots[i], tr(p, k.cs, k.en));
            m.set(slots[i], it, e -> {
                if (ok) confirmPerk(p, k, lv, cost);
            });
        }
        m.set(31, PackIcons.model(Items.make(Material.AMETHYST_SHARD, tr(p, "<aqua><bold>Tvoje střepy: ", "<aqua><bold>Your shards: ") + Text.fmt(st.shards) + " ⬢",
                tr(p, "<gray>Střepy věže dostáváš za patra, elity,", "<gray>Tower shards come from floors, elites,"), tr(p, "<gray>bossy, hádanky a denní žebříček.", "<gray>bosses, puzzles and the daily board."),
                tr(p, "<gray>Celkem získáno: <white>", "<gray>Earned in total: <white>") + st.shardsEarned), "tw_shard"));
        m.set(27, PackIcons.model(Items.make(Material.NETHER_STAR, tr(p, "<gold>Mistr kovář", "<gold>The Forge Master"), tr(p, "<gray>„Ukaž, co máš, a já to přikuju k tobě.“", "<gray>\"Show me what you've got and I'll forge it onto you.\"")), "tw_forge"));
        m.fill(Material.BLACK_STAINED_GLASS_PANE);
        p.openInventory(m.getInventory());
    }

    private void confirmPerk(Player p, Perk k, int lv, long cost) {
        Menu m = Menu.paint(p, 3, tr(p, "Potvrdit nákup", "Confirm purchase"));
        m.set(11, Items.make(Material.LIME_CONCRETE, tr(p, "<green><bold>Koupit ", "<green><bold>Buy ") + (cs(p) ? k.cs : k.en) + " " + roman(lv + 1), tr(p, "<gray>Cena: <aqua>", "<gray>Price: <aqua>") + Text.fmt(cost) + " ⬢"), e -> {
            TowerData.Stats st = data.of(p);
            if (st.perk(k) != lv || inRun(p)) {
                perkMenu(p);
                return;
            }
            if (st.shards < cost) {
                say(p, "<red>Na to nemáš dost střepů věže (⬢). Získáš je ve věži.", "<red>You don't have enough tower shards (⬢). Earn them in the tower.");
                Sfx.play(p, Sfx.ERROR, 0.8f, 1f);
                p.closeInventory();
                return;
            }
            st.shards -= cost;
            st.perks.put(k, lv + 1);
            data.markDirty();
            data.save();
            Sfx.play(p, Sfx.CONFIRM, 0.8f, 1f);
            say(p, "<green>Koupeno: <white>" + k.cs + " " + roman(lv + 1), "<green>Bought: <white>" + k.en + " " + roman(lv + 1));
            plugin.discord().gameLog("🗼 **" + p.getName() + "** `[Roguelike Tower]` koupil(a) " + k.cs + " " + (lv + 1) + " za " + cost + " střepů");
            perkMenu(p);
        });
        m.set(15, Items.make(Material.RED_CONCRETE, tr(p, "<red><bold>Zpět", "<red><bold>Back")), e -> perkMenu(p));
        m.fill(Material.BLACK_STAINED_GLASS_PANE);
        p.openInventory(m.getInventory());
    }

    // ================================================================ the HUD

    private void updateBars(Run r) {
        Room room = r.room;
        if (room == null) return;
        TowerFoe boss = null;
        for (TowerFoe f : room.foes) if (f.rank == Rank.BOSS || f.rank == Rank.MINIBOSS) boss = f;
        for (Player p : r.online()) {
            BossBar bar = r.bars.get(p.getUniqueId());
            if (bar == null) continue;
            Hero h = r.heroes.get(p.getUniqueId());
            if (boss != null && boss.alive()) {
                bar.name(Text.mm((boss.rank == Rank.BOSS ? "<red><bold>" : "<light_purple><bold>") + boss.name + " <gray>" + (int) Math.ceil(boss.body.getHealth()) + " ❤"));
                bar.progress((float) Math.max(0, Math.min(1, boss.body.getHealth() / boss.maxHealth)));
                bar.color(boss.rank == Rank.BOSS ? BossBar.Color.RED : BossBar.Color.PURPLE);
                continue;
            }
            String extra;
            float progress = 1f;
            if (r.state == State.PLAY && room.spec.kind() == Kind.SURVIVAL) {
                long left = Math.max(0, room.endsAt - tick) / 20;
                extra = tr(p, "Přežij: ", "Survive: ") + "<white>" + left + " s";
                progress = (float) Math.max(0, Math.min(1, (room.endsAt - tick) / (double) Math.max(1, room.lasts)));
            } else if (r.state == State.PLAY && !room.foes.isEmpty()) extra = tr(p, "Nepřátel: ", "Enemies: ") + "<white>" + room.foes.size();
            else if (r.state == State.READY || r.state == State.CHOOSE) extra = tr(p, "<green>Brána otevřena", "<green>Gate open");
            else extra = kindName(p, room.spec);
            bar.name(Text.mm(room.spec.theme().color + "<bold>" + tr(p, "Patro ", "Floor ") + r.floor + "</bold> <dark_gray>· <gray>" + extra
                    + " <dark_gray>· <gold>" + Math.round(h.pot) + " ⛁" + (r.ranked ? " <dark_gray>· <yellow>★" : "") + (r.asc > 0 ? " <dark_gray>· <light_purple>A" + r.asc : "")));
            bar.progress(progress);
            bar.color(room.spec.theme().bar);
        }
    }

    // ================================================================ the end of a run

    /** The red dye or /lobby: out of the run, with the coins (all of them right after a boss). */
    void leaveRun(Player p) {
        Run r = byPlayer.get(p.getUniqueId());
        if (r == null) return;
        boolean full = r.afterBoss && r.state == State.READY;
        endHero(r, p.getUniqueId(), full ? "cashout" : "leave", full ? 1 : 0.75);
    }

    /** One hero's run is over: coins paid (once), stats, history, the board; back to the spawn. */
    private void endHero(Run r, UUID u, String why, double factor) {
        Hero h = r.heroes.get(u);
        if (h == null || !r.members.contains(u)) return;
        r.members.remove(u);
        byPlayer.remove(u);
        Player p = Bukkit.getPlayer(u);
        long ms = System.currentTimeMillis() - r.startMs;
        int reached = r.cleared;
        if (p != null) {
            TowerData.Stats st = data.of(p);
            double mult = 1 + 0.1 * h.lv(Up.GREED) + (h.lv(Up.MIDAS) > 0 ? 0.4 : 0) + 0.05 * st.perk(Perk.PLUNDER) + h.lv(Up.GREED_CROWN) + 0.25 * r.asc;
            if (r.mode == Mode.FREE && !r.cheated && reached >= TOP && r.asc + 1 > st.ascMax && st.ascMax < 10) {
                st.ascMax = r.asc + 1;
                say(p, "<light_purple><bold>Odemčena Ascension " + st.ascMax + "!</bold> <gray>Vyber ji u Strážce brány.", "<light_purple><bold>Ascension " + st.ascMax + " unlocked!</bold> <gray>Pick it at the Gatekeeper.");
            }
            // alone it is harder: a solo climber gets a quarter more coins and half as many shards again
            boolean solo = r.heroes.size() == 1;
            if (solo) mult += 0.25;
            long amount = Math.round(h.pot * mult * factor);
            long full = plugin.dailyAllowance(p, "tower", DAILY_FULL, amount);
            long paid = full + Math.round((amount - full) * 0.3);
            st.timeMs += ms;
            // (the time counts only for a climb from the first floor)
            if (r.mode == Mode.FREE && !r.cheated && (reached > st.bestFree || reached == st.bestFree && r.startFloor == 1 && ms < st.bestFreeMs)) {
                st.bestFree = reached;
                st.bestFreeMs = ms;
            }
            int place = 0;
            if (r.mode == Mode.DAILY) {
                if (!r.cheated) st.bestDaily = Math.max(st.bestDaily, reached);
                if (r.ranked && reached > 0) place = data.recordDaily(p, reached, ms);
            }
            data.history(st, TowerData.today() + "|" + r.mode + "|" + reached + "|" + ms / 1000 + "|" + paid + "|" + why);
            st.coins += paid;
            long shardsPaid = Math.round(h.shards * factor * (solo ? 1.5 : 1) * (1 + h.lv(Up.GREED_CROWN)) * (1 + 0.5 * r.asc));
            st.shards += shardsPaid;
            st.shardsEarned += shardsPaid;
            data.markDirty();
            BossBar bar = r.bars.remove(u);
            if (bar != null) p.hideBossBar(bar);
            if (paid > 0) plugin.gameCoins(p, paid, tr(p, "Roguelike Tower", "Roguelike Tower"));
            if (!why.equals("quit") && !why.equals("shutdown") && p.isOnline()) {
                say(p, "Run skončil na patře <white>" + reached + "<gray> za <white>" + Text.mmss((int) (ms / 1000)) + "<gray>. Odměna: <gold>" + paid + " coinů <gray>a <aqua>" + shardsPaid + " ⬢ střepů" + (solo ? " <dark_gray>(sólo bonus)" : "")
                                + (factor < 1 ? " <dark_gray>(75 %)" : "") + (full < amount ? " <dark_gray>(denní limit)" : "") + (place > 0 ? "<gray>. Dnes jsi <gold>#" + place + "<gray>!" : "."),
                        "The run ended on floor <white>" + reached + "<gray> in <white>" + Text.mmss((int) (ms / 1000)) + "<gray>. Reward: <gold>" + paid + " coins <gray>and <aqua>" + shardsPaid + " ⬢ shards" + (solo ? " <dark_gray>(solo bonus)" : "")
                                + (factor < 1 ? " <dark_gray>(75%)" : "") + (full < amount ? " <dark_gray>(daily limit)" : "") + (place > 0 ? "<gray>. You are <gold>#" + place + "<gray> today!" : "."));
                if (r.mode == Mode.DAILY && !r.ranked && r.heroes.size() == 1)
                    say(p, "<dark_gray>(Tento run nebyl na žebříčku.)", "<dark_gray>(This run was not ranked.)");
                lastPay.put(u, new long[]{paid, shardsPaid});
                // whoever lies dead gets to the spawn by respawning (onRespawn), the others (watching, leaving) now
                if (!p.isDead()) Bukkit.getScheduler().runTask(plugin, () -> {
                    if (!p.isOnline() || !isTower(p.getWorld()) || inRun(p)) return;
                    p.teleport(spawn.arrival());
                    toSpawn(p);
                    if (why.equals("death")) runOver(p);
                });
            } else clearStats(p);
            plugin.discord().gameLog("🗼 **" + p.getName() + "** `[Roguelike Tower]` " + (r.mode == Mode.DAILY ? "denní" : "volný") + " run: patro " + reached + ", " + Text.mmss((int) (ms / 1000))
                    + ", +" + paid + " coinů (" + why + ")" + (place > 0 ? ", dnes #" + place : ""));
        }
        if (r.members.isEmpty()) cleanup(r);
        else if (r.alive().isEmpty() && r.state != State.ENDED) {
            // the ones still in the run are all down: it ends for them too
            for (UUID o : new ArrayList<>(r.members)) endHero(r, o, "death", 0.75);
        } else if (r.state == State.CHOOSE) allChose(r);
    }

    private void cleanup(Run r) {
        if (r.state == State.ENDED) return;
        r.state = State.ENDED;
        if (r.room != null) {
            for (TowerFoe f : new ArrayList<>(r.room.foes)) removeFoe(r, f);
            unmark(r.room);
        }
        for (Map.Entry<UUID, BossBar> e : r.bars.entrySet()) {
            Player p = Bukkit.getPlayer(e.getKey());
            if (p != null) p.hideBossBar(e.getValue());
        }
        for (Map<Long, BlockData> b : r.placed.values()) queue.add(TowerBuild.clear(b), null);
        r.placed.clear();
        runs.remove(r);
        // (the server is stopping: nothing can be planned any more, and the chunks are let go by themselves)
        if (!plugin.isEnabled()) return;
        int slot = r.slot;
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            for (int c = 0; c < 2; c++) ticket(r, c, false);
            slots[slot] = false;
        }, 100L);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        Player p = e.getPlayer();
        swings.remove(p.getUniqueId());
        gateCooldown.remove(p.getUniqueId());
        Run r = byPlayer.get(p.getUniqueId());
        if (r != null) {
            endHero(r, p.getUniqueId(), "quit", 0.75);
            clearStats(p);
        }
    }

    @EventHandler
    public void onWorld(PlayerChangedWorldEvent e) {
        Player p = e.getPlayer();
        if (isTower(e.getFrom())) {
            Run r = byPlayer.get(p.getUniqueId());
            if (r != null) endHero(r, p.getUniqueId(), "leave", 0.75);
            clearStats(p);
            spawn.hide(p);
            plugin.cosmetics().turnOn(p);
        }
        if (isTower(p.getWorld())) spawn.show(p);
    }

    /** /lobby: the hero leaves the run and goes to the hub. */
    public void toHub(Player p) {
        Run r = byPlayer.get(p.getUniqueId());
        if (r != null) {
            boolean full = r.afterBoss && r.state == State.READY;
            endHero(r, p.getUniqueId(), full ? "cashout" : "leave", full ? 1 : 0.75);
        }
        clearStats(p);
        plugin.cosmetics().turnOn(p);
        plugin.lobby().sendToLobby(p, true);
    }

    // ================================================================ the sidebar and the feel of a room

    /** The sidebar in a run: where you are, what is in the room, your loot, the clock. */
    public List<String> runBoard(Player p) {
        List<String> l = new ArrayList<>();
        Run r = byPlayer.get(p.getUniqueId());
        if (r == null || r.room == null) return l;
        Hero h = r.heroes.get(p.getUniqueId());
        l.add("@tower " + tr(p, "Patro\t", "Floor\t") + r.floor + (r.floor <= TOP ? Boards.DIM + "/" + TOP : " <light_purple>+" + r.ascension()));
        l.add("@flag " + kindName(p, r.room.spec));
        if (r.state == State.PLAY && !r.room.foes.isEmpty()) l.add("@skull " + tr(p, "Nepřátel\t<#ff9096>", "Enemies\t<#ff9096>") + r.room.foes.size());
        else if (r.state == State.READY || r.state == State.CHOOSE) l.add("@gate " + tr(p, "<green>Brána je otevřená", "<green>The gate is open"));
        l.add("");
        l.add("@coin " + tr(p, "Coiny\t<gold>", "Coins\t<gold>") + Math.round(h.pot));
        l.add("@shard " + tr(p, "Střepy\t<aqua>", "Shards\t<aqua>") + Math.round(h.shards));
        l.add("@up " + tr(p, "Vylepšení\t", "Upgrades\t") + h.ups.values().stream().mapToInt(Integer::intValue).sum());
        l.add("@clock " + tr(p, "Čas\t", "Time\t") + (r.mode == Mode.DAILY ? (r.ranked ? "{i:star} " : "{i:cross} ") : "") + "<yellow>" + Text.mmss((int) ((System.currentTimeMillis() - r.startMs) / 1000)));
        return l;
    }

    /** The small text on the head of the board: the part of the tower. */
    public String place(Player p) {
        Run r = byPlayer.get(p.getUniqueId());
        return r == null || r.room == null ? "" : r.theme().name(Lang.of(p));
    }

    /** The sidebar at the spawn: your shards, your records, today's place. */
    public List<String> spawnBoard(Player p) {
        List<String> l = new ArrayList<>();
        TowerData.Stats st = data.of(p);
        Long ds = data.dailyScore(p.getUniqueId());
        l.add("@shard " + tr(p, "Střepy\t<aqua>", "Shards\t<aqua>") + Text.fmt(st.shards));
        l.add("@trophy " + tr(p, "Rekord\tpatro ", "Best\tfloor ") + Math.max(st.bestFree, st.bestDaily));
        l.add("@flag " + tr(p, "Dnešní výzva\t", "Daily run\t") + (ds == null ? Boards.DIM + "-" : tr(p, "patro ", "floor ") + TowerData.floorOf(ds) + " <gold>#" + data.dailyPlace(p.getUniqueId())));
        l.add("@people " + tr(p, "Ve věži\t<green>", "Climbing\t<green>") + byPlayer.size());
        return l;
    }

    /** Every half second: the room breathes - dust, drips, embers, motes - from the spots its plan marked. */
    private void ambience(Run r) {
        Room room = r.room;
        if (room == null) return;
        if (room.plan.ambience.isEmpty()) return;
        int[] s = room.plan.ambience.get(r.rnd.nextInt(room.plan.ambience.size()));
        Location at = room.at(s[0] + 0.5, s[1] + 0.5, s[2] + 0.5);
        switch (room.spec.theme()) {
            case RUINS -> {
                world.spawnParticle(Particle.WHITE_ASH, at, 6, 3, 2, 3, 0);
                if (r.rnd.nextInt(8) == 0) world.spawnParticle(Particle.FALLING_DUST, room.at(r.rnd.nextInt(TowerBuild.SIZE), TowerBuild.H - 1, r.rnd.nextInt(TowerBuild.SIZE)), 3, 0.3, 0, 0.3, Material.GRAVEL.createBlockData());
            }
            case CRYPT -> {
                world.spawnParticle(Particle.DRIPPING_WATER, room.at(r.rnd.nextInt(TowerBuild.SIZE), TowerBuild.H - 1, r.rnd.nextInt(TowerBuild.SIZE)), 2, 0.4, 0, 0.4, 0);
                world.spawnParticle(Particle.SCULK_SOUL, at, 1, 2, 1, 2, 0.01);
            }
            case FORGE -> {
                world.spawnParticle(Particle.LAVA, at, 2, 1, 0.5, 1, 0);
                world.spawnParticle(Particle.SMALL_FLAME, at, 3, 2, 1, 2, 0.01);
                world.spawnParticle(Particle.ASH, at, 8, 6, 3, 6, 0);
            }
            case ASTRAL -> {
                world.spawnParticle(Particle.END_ROD, at, 2, 4, 2, 4, 0.01);
                world.spawnParticle(Particle.PORTAL, at, 8, 3, 1, 3, 0.2);
            }
            case CROWN -> {
                world.spawnParticle(Particle.CRIMSON_SPORE, at, 8, 6, 3, 6, 0);
                world.spawnParticle(Particle.WAX_ON, at, 2, 3, 1, 3, 0.2);
            }
        }
        // now and then a sound of the place
        if (r.rnd.nextInt(14) == 0) {
            Sound snd = switch (room.spec.theme()) {
                case RUINS -> Sound.AMBIENT_CAVE;
                case CRYPT -> Sound.BLOCK_POINTED_DRIPSTONE_DRIP_WATER;
                case FORGE -> Sound.BLOCK_LAVA_POP;
                case ASTRAL -> Sound.BLOCK_AMETHYST_BLOCK_CHIME;
                case CROWN -> Sound.BLOCK_FIRE_AMBIENT;
            };
            for (Player p : r.online()) p.playSound(at, snd, 0.5f, 0.8f + r.rnd.nextFloat() * 0.4f);
        }
    }

    /** The menu line in the compass. */
    public String statusLine(Player p) {
        Long ds = data.dailyScore(p.getUniqueId());
        return tr(p, "<gray>Ve věži: <white>", "<gray>In the tower: <white>") + byPlayer.size() + (ds == null ? "" : tr(p, " <dark_gray>· <gray>dnes patro <white>", " <dark_gray>· <gray>today floor <white>") + TowerData.floorOf(ds));
    }
}
