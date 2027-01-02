package eu.theredline.core.pl;

import eu.theredline.core.Disguise;
import eu.theredline.core.Items;
import eu.theredline.core.Lang;
import eu.theredline.core.MapVote;
import eu.theredline.core.Menu;
import eu.theredline.core.PackArt;
import eu.theredline.core.RedlineCore;
import eu.theredline.core.Sfx;
import eu.theredline.core.Text;
import eu.theredline.core.Vip;
import eu.theredline.core.VoidGenerator;
import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.GameRules;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.WorldBorder;
import org.bukkit.WorldCreator;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.block.Block;
import org.bukkit.block.BlockState;
import org.bukkit.block.data.BlockData;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.FallingBlock;
import org.bukkit.entity.Item;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.entity.TNTPrimed;
import org.bukkit.entity.TextDisplay;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockExplodeEvent;
import org.bukkit.event.block.BlockFormEvent;
import org.bukkit.event.block.BlockFromToEvent;
import org.bukkit.event.block.BlockMultiPlaceEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityChangeBlockEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.entity.EntityRegainHealthEvent;
import org.bukkit.event.entity.ProjectileHitEvent;
import org.bukkit.event.inventory.CraftItemEvent;
import org.bukkit.event.player.PlayerBucketEmptyEvent;
import org.bukkit.event.player.PlayerBucketFillEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerSwapHandItemsEvent;
import org.bukkit.event.player.PlayerToggleFlightEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.time.Duration;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Random;
import java.util.Set;
import java.util.UUID;

import static eu.theredline.core.pl.PlGear.t;

/**
 * Pillars, our own take on it. Everyone has an island with a heart high above the void. The heart sends a delivery every
 * few seconds, and the player says what it brings next: things to build with, to fight with or to play tricks with (F).
 * Sparks (from deliveries, the well in the middle, lucky blocks and beaten rivals) make the heart stronger, and while it
 * is whole it saves its owner from one fall - so rivals come to break it. In the end the map itself falls apart from the
 * edge to the middle, and the last one standing wins.
 * The maps are in {@link PlMaps}, weapons and gadgets in {@link PlGear} and {@link PlPowers}, the loot in {@link PlLoot},
 * what a player earns for good in {@link PlData}.
 */
public final class Pillars implements eu.theredline.core.Arena {
    public enum Phase { IDLE, COUNTDOWN, CAGE, PLAYING, ENDING }

    /** The maps: name, world, icon in the vote, time of day. See PlMaps. */
    public enum Theme {
        VOID("Void Spires", "pillars_isle_void", Material.CRYING_OBSIDIAN, 18000),
        MAGMA("Magma Peaks", "pillars_isle_magma", Material.MAGMA_BLOCK, 13000),
        ICE("Frozen Spires", "pillars_isle_ice", Material.BLUE_ICE, 23000),
        SKY("Sky Garden", "pillars_isle_sky", Material.FLOWERING_AZALEA_LEAVES, 1000),
        CRYSTAL("Crystal Depths", "pillars_isle_crystal", Material.AMETHYST_CLUSTER, 18000),
        CANDY("Candy Land", "pillars_isle_candy", Material.CAKE, 4000),
        SAKURA("Sakura Shrine", "pillars_isle_sakura", Material.CHERRY_LEAVES, 12000),
        NEON("Neon City", "pillars_isle_neon", Material.SEA_LANTERN, 18000);

        public final String name, world;
        final Material icon;
        final long time;

        Theme(String name, String world, Material icon, long time) {
            this.name = name;
            this.world = world;
            this.icon = icon;
            this.time = time;
        }
    }

    public static final int Y = 64, VOID_Y = Y - 30, EDGE = 31, BUILD_TOP = Y + 20, VERSION = 1;
    private static final int CAGE_SECONDS = 5, SOFT = 6000;
    /** When the map starts to fall apart (s), how long until only the middle is left, and the end. */
    private static final int COLLAPSE = 210, COLLAPSE_TURBO = 150, TO_MIDDLE = 90, TO_LAST = 60, OVERTIME = 180;
    /** Sparks for the next heart level, ticks between deliveries on each level. */
    private static final int[] COST = {4, 8, 14, 20}, PERIOD = {200, 180, 160, 140, 120};
    private static final int BROKEN_PERIOD = 220, EXPRESS = 5, WELL_MAX = 6;

    /** One player in the round. */
    static final class Fighter {
        final UUID id;
        final int spot;
        final String color;
        boolean alive = true, paid;
        int kills, knocks, hearts, lucky, sparks, level = 1, batHits, deliveries, outAt = -1;
        /** The heart still saves its owner; false once broken or when the collapse began. */
        boolean heart = true, broken;
        double heartHp = 15;
        int heartHitAt = -10_000, heartCalledAt = -10_000, clickedAt = -100;
        int wait, period;
        PlLoot.Focus focus = PlLoot.Focus.FIGHT;
        String flash = "";
        int flashUntil;
        UUID lastHit;
        long lastHitAt, safeUntil, softUntil;
        PlGear lastGear;
        ItemDisplay heartLook, pedestal;
        TextDisplay label;

        Fighter(UUID id, int spot) {
            this.id = id;
            this.spot = spot;
            this.color = PlLoot.COLOR[spot];
        }

        int heartMax() {
            return 12 + 3 * level;
        }
    }

    private record Luck(PlLoot.Lucky kind, ItemDisplay look, int islet) {}

    private final RedlineCore plugin;
    private final int id;
    final Random rnd = new Random();
    private final Map<Theme, World> worlds = new EnumMap<>(Theme.class);
    private Theme theme = Theme.VOID;
    private int mapIndex;
    private World world;
    private Phase phase = Phase.IDLE;
    private int countdown, elapsed, endTimer, now, started;

    private final LinkedHashSet<UUID> queue = new LinkedHashSet<>();
    /** Everyone in the round (the dead watch as spectators). */
    private final Map<UUID, Fighter> players = new LinkedHashMap<>();
    /** The blocks changed in this round and what was there before. */
    private final Map<Long, BlockData> original = new HashMap<>();
    /** The blocks put there by players: only these can be broken. With the tick it was placed (for the fading bridges). */
    private final Map<Long, Integer> placed = new LinkedHashMap<>();
    private final Map<Long, Luck> lucky = new HashMap<>();
    private final Map<Long, Fighter> hearts = new HashMap<>();
    private final int[] isletAt = new int[PlMaps.ISLETS];
    private final Set<Entity> props = new HashSet<>();
    private final PlPowers powers = new PlPowers(this);
    private PlModifier modifier = PlModifier.NONE;
    /** Votes for the next round's modifier, and the three everybody may choose from. */
    private final Map<UUID, PlModifier> modVotes = new HashMap<>();
    private List<PlModifier> offer = List.of();
    private final Map<Lang.Language, BossBar> queueBars = new EnumMap<>(Lang.Language.class);
    private final MapVote votes = new MapVote();
    /** The well in the middle. */
    private ItemDisplay nexus;
    private TextDisplay wellText;
    private int well, wellNext;
    /** The columns still standing, the furthest first (x, z), and how far each is with a bit of chance. */
    private List<int[]> columns = List.of();
    private double[] reach = {};
    private int column;
    private boolean collapsing;
    private double wind;
    /** The skill that is doing damage right now (null: an ordinary hit). */
    private boolean skill;
    private PlGear skillGear;

    public Pillars(RedlineCore plugin, int id) {
        this.plugin = plugin;
        this.id = id;
        for (Lang.Language l : Lang.Language.values())
            queueBars.put(l, BossBar.bossBar(Component.empty(), 0f, BossBar.Color.PURPLE, BossBar.Overlay.PROGRESS));
    }

    public static boolean isWorld(String name) {
        return name.startsWith("pillars_");
    }

    public void start() {
        PlData.get(plugin);
        newOffer();
        if (id == 1) for (Theme t : Theme.values()) worlds.put(t, load(t));
        // a server opened while people play: the first map now, the others one by one so nobody feels it
        else for (Theme t : Theme.values()) if (t != Theme.VOID) Bukkit.getScheduler().runTaskLater(plugin, () -> worlds.computeIfAbsent(t, this::load), 60L * t.ordinal());
        useMap(0);
        Bukkit.getScheduler().runTaskTimer(plugin, this::second, 20L, 20L);
        Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 1L, 1L);
    }

    private void useMap(int index) {
        mapIndex = index;
        theme = Theme.values()[Math.floorMod(index, Theme.values().length)];
        World w = worlds.get(theme);
        if (w == null) worlds.put(theme, w = load(theme));
        world = w;
    }

    public World world() { return world; }

    /** The map kept in the memory from the end of the countdown until it is whole again after the round. */
    private World held;

    private void hold(World w) {
        if (w == held) return;
        if (held != null) held.removePluginChunkTickets(plugin);
        held = w;
        int r = PlMaps.R >> 4;
        if (w != null) eu.theredline.core.Worlds.holdAll(plugin, w, -r - 1, r, -r - 1, r, () -> held == w);
    }

    // ---------------------------------------------------------------- the maps

    private World load(Theme t) {
        World w = new WorldCreator(eu.theredline.core.MapEdits.restore(t.world + (id > 1 ? "_" + id : ""))).generator(new VoidGenerator()).generateStructures(false).createWorld();
        w.setGameRule(GameRules.ADVANCE_TIME, false);
        w.setGameRule(GameRules.ADVANCE_WEATHER, false);
        w.setGameRule(GameRules.SPAWN_MOBS, false);
        w.setGameRule(GameRules.SPAWN_MONSTERS, false);
        w.setGameRule(GameRules.SPAWN_PHANTOMS, false);
        w.setGameRule(GameRules.SPAWN_PATROLS, false);
        w.setGameRule(GameRules.SPAWN_WANDERING_TRADERS, false);
        w.setGameRule(GameRules.SHOW_DEATH_MESSAGES, false);
        w.setGameRule(GameRules.SHOW_ADVANCEMENT_MESSAGES, false);
        w.setGameRule(GameRules.KEEP_INVENTORY, true);
        w.setGameRule(GameRules.IMMEDIATE_RESPAWN, true);
        w.setGameRule(GameRules.RANDOM_TICK_SPEED, 0);
        w.setGameRule(GameRules.FIRE_SPREAD_RADIUS_AROUND_PLAYER, 0);
        w.setTime(t.time);
        w.setStorm(false);
        w.setSpawnLocation(0, Y + 10, 0);
        WorldBorder b = w.getWorldBorder();
        b.setCenter(0.5, 0.5);
        b.setSize(EDGE * 2 + 6);
        b.setWarningDistance(0);
        NamespacedKey key = new NamespacedKey(plugin, "pillars_version");
        Integer built = w.getPersistentDataContainer().get(key, PersistentDataType.INTEGER);
        boolean edited = eu.theredline.core.MapEdits.edited(w.getName());
        if (edited) {
            // a map changed in the editor: the round reset puts back what is in it now, not the map from code
            PLANS.computeIfAbsent(t, k -> snapshot(w));
        } else if (built == null || built != VERSION) {
            // while people play, the sweep lays it a row a tick (and at once when a round needs it, see sweepNow)
            if (id > 1) sweeps.add(new Sweep(w, t));
            else {
                build(w, t, built != null);
                w.save();
            }
            w.getPersistentDataContainer().set(key, PersistentDataType.INTEGER, VERSION);
            plugin.getLogger().info("Built the Pillars map " + t.name + " (#" + id + ")");
        } else {
            // the server may have gone down in the middle of a round: anything missing is put back bit by bit
            sweeps.add(new Sweep(w, t));
        }
        return w;
    }

    /** Each map's blocks as they must be (built from PlMaps once). */
    private static final Map<Theme, Map<Long, BlockData>> PLANS = new EnumMap<>(Theme.class);

    static Map<Long, BlockData> plan(Theme t) {
        return PLANS.computeIfAbsent(t, k -> {
            Map<Long, BlockData> out = new HashMap<>();
            Map<String, BlockData> same = new HashMap<>();
            PlMaps.of(k).forEach((key, s) -> out.put(key, same.computeIfAbsent(s, x -> Bukkit.createBlockData("minecraft:" + x))));
            return out;
        });
    }

    /** Every block of the map as it stands in the world (for a map saved in the editor). */
    private static Map<Long, BlockData> snapshot(World w) {
        Map<Long, BlockData> out = new HashMap<>();
        for (int x = -PlMaps.R; x <= PlMaps.R; x++) for (int z = -PlMaps.R; z <= PlMaps.R; z++) for (int y = PlMaps.MIN_Y; y <= PlMaps.MAX_Y; y++) {
            Block b = w.getBlockAt(x, y, z);
            if (!b.getType().isAir()) out.put(PlMaps.key(x, y, z), b.getBlockData().clone());
        }
        return out;
    }

    private static void build(World w, Theme t, boolean clear) {
        if (clear) for (int x = -PlMaps.R; x <= PlMaps.R; x++) for (int z = -PlMaps.R; z <= PlMaps.R; z++) for (int y = PlMaps.MIN_Y; y <= PlMaps.MAX_Y; y++) {
            Block b = w.getBlockAt(x, y, z);
            if (!b.getType().isAir()) b.setType(Material.AIR, false);
        }
        plan(t).forEach((k, d) -> w.getBlockAt(PlMaps.x(k), PlMaps.y(k), PlMaps.z(k)).setBlockData(d, false));
    }

    /**
     * After a round the whole map is gone through, a row a tick, and every block that isn't what it must be is put right:
     * what fell apart in the collapse and whatever got past the record of changes.
     */
    private static final class Sweep {
        final World w;
        final Theme t;
        private int x = -PlMaps.R;

        Sweep(World w, Theme t) {
            this.w = w;
            this.t = t;
        }

        /** The row's chunks are in the memory; the missing ones are asked for and the sweep waits for them. */
        boolean ready() {
            if (x > PlMaps.R) return true;
            boolean all = true;
            for (int cz = -PlMaps.R >> 4; cz <= PlMaps.R >> 4; cz++) {
                if (w.isChunkLoaded(x >> 4, cz)) continue;
                all = false;
                if (asked != x >> 4) w.getChunkAtAsync(x >> 4, cz);
            }
            // a chunk let go again before the others came is asked for once more after a while
            if (all || ++waited > 100) {
                asked = Integer.MIN_VALUE;
                waited = 0;
            } else asked = x >> 4;
            return all;
        }

        private int asked = Integer.MIN_VALUE, waited;

        boolean step() {
            if (x > PlMaps.R) return false;
            Map<Long, BlockData> want = plan(t);
            for (int z = -PlMaps.R; z <= PlMaps.R; z++) for (int y = PlMaps.MIN_Y; y <= PlMaps.MAX_Y; y++) {
                BlockData d = want.get(PlMaps.key(x, y, z));
                Block b = w.getBlockAt(x, y, z);
                if (d == null) {
                    if (!b.getType().isAir()) b.setType(Material.AIR, false);
                } else if (b.getType() != d.getMaterial() || !b.getBlockData().equals(d)) b.setBlockData(d, false);
            }
            return ++x <= PlMaps.R;
        }
    }

    private final ArrayDeque<Sweep> sweeps = new ArrayDeque<>();

    /** The map about to be played (or left for good) must be whole now, not in a few seconds. */
    private void sweepNow(World w) {
        for (Sweep s : List.copyOf(sweeps)) if (s.w.equals(w)) {
            while (s.step()) ;
            sweeps.remove(s);
        }
    }

    // ---------------------------------------------------------------- Arena

    public int id() { return id; }
    public int waiting() { return queue.size(); }
    public boolean open() { return phase == Phase.IDLE || phase == Phase.COUNTDOWN; }
    @Override public int startsIn() { return phase == Phase.COUNTDOWN ? countdown : -1; }
    public int capacity() { return PlMaps.ISLANDS; }
    private int min() { return Math.max(1, plugin.getConfig().getInt("pillars.min-players", 2)); }
    public boolean inQueue(Player p) { return queue.contains(p.getUniqueId()); }
    public boolean isPlaying(Player p) { return !open() && players.containsKey(p.getUniqueId()); }
    public MapVote votes() { return votes; }
    public Collection<UUID> voters() { return queue; }
    public String[] mapNames() { return java.util.Arrays.stream(Theme.values()).map(t -> t.name).toArray(String[]::new); }
    public Material[] mapIcons() { return java.util.Arrays.stream(Theme.values()).map(t -> t.icon).toArray(Material[]::new); }

    public String mapName() {
        if (open()) return Theme.values()[votes.leader(Theme.values().length, mapIndex + 1, queue)].name;
        return theme.name;
    }

    public int playingCount() {
        return (open() ? 0 : players.size()) + queue.size();
    }

    private int aliveCount() {
        int n = 0;
        for (Fighter f : players.values()) if (f.alive) n++;
        return n;
    }

    public String statusLine(Player viewer) {
        return switch (phase) {
            case IDLE -> Lang.t(viewer, "queue.status.idle", queue.size(), min());
            case COUNTDOWN -> Lang.t(viewer, "queue.status.countdown", countdown);
            default -> Lang.t(viewer, "queue.status.ingame", aliveCount());
        };
    }

    public String lobbyStatus(Player viewer) {
        return switch (phase) {
            case IDLE -> Lang.t(viewer, "wl.waiting");
            case COUNTDOWN -> Lang.t(viewer, "wl.starting", countdown);
            default -> Lang.t(viewer, "wl.running");
        };
    }

    private List<Player> online() {
        return players.keySet().stream().map(Bukkit::getPlayer).filter(Objects::nonNull).toList();
    }

    private List<Player> living() {
        return online().stream().filter(p -> players.get(p.getUniqueId()).alive).toList();
    }

    private List<Player> queued() {
        return queue.stream().map(Bukkit::getPlayer).filter(Objects::nonNull).toList();
    }

    // ---------------------------------------------------------------- queue

    public void join(Player p) {
        if (plugin.busy(p)) return;
        if (!plugin.lobby().isLobby(p.getWorld())) {
            Lang.msg(p, "queue.lobbyfirst");
            return;
        }
        if (inQueue(p)) {
            Lang.msg(p, "pl.already");
            return;
        }
        plugin.leaveQueues(p);
        queue.add(p.getUniqueId());
        Lang.msg(p, "pl.joined", queue.size(), capacity());
        if (!open()) Lang.msg(p, "queue.next");
        p.showBossBar(queueBars.get(Lang.of(p)));
        p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_PLING, 0.8f, 1.5f);
        plugin.gameLobby().enter(p);
        updateQueueBar();
    }

    public void leaveQueue(Player p) {
        if (!queue.remove(p.getUniqueId())) return;
        modVotes.remove(p.getUniqueId());
        queueBars.values().forEach(p::hideBossBar);
        Lang.msg(p, "pl.leftqueue");
        plugin.lobby().giveLobbyItems(p);
        plugin.gameLobby().exitIfIdle(p);
        updateQueueBar();
    }

    public void forceStart(CommandSender s) {
        if (!open()) { Lang.msg(s, "queue.err.running"); return; }
        if (queue.isEmpty()) { Lang.msg(s, "bw.err.empty"); return; }
        startGame();
    }

    public void forceStop(CommandSender s) {
        if (phase != Phase.PLAYING && phase != Phase.CAGE) { Lang.msg(s, "queue.err.norun"); return; }
        endGame(null);
    }

    private void updateQueueBar() {
        queueBars.forEach((l, bar) -> {
            String text = switch (phase) {
                case COUNTDOWN -> Lang.t(l, "pl.bar.countdown", countdown, queue.size());
                case IDLE -> Lang.t(l, "pl.bar.waiting", queue.size(), min());
                default -> Lang.t(l, "pl.bar.inprogress", queue.size());
            };
            bar.name(Text.mm(text));
            bar.progress(phase == Phase.COUNTDOWN ? Math.max(0f, Math.min(1f, countdown / (float) WAIT)) : Math.min(1f, queue.size() / (float) min()));
        });
    }

    // ---------------------------------------------------------------- the vote about the modifier

    private void newOffer() {
        List<PlModifier> l = new ArrayList<>(List.of(PlModifier.values()));
        l.remove(PlModifier.NONE);
        l.remove(modifier);
        Collections.shuffle(l, rnd);
        offer = List.copyOf(l.subList(0, 3));
    }

    private Map<PlModifier, Integer> tally() {
        Map<PlModifier, Integer> n = new EnumMap<>(PlModifier.class);
        modVotes.forEach((u, m) -> {
            Player p = Bukkit.getPlayer(u);
            if (p != null && queue.contains(u)) n.merge(m, MapVote.weightOf(p), Integer::sum);
        });
        return n;
    }

    /** Most votes win, a tie is decided at random; nobody voted: a plain round. */
    private PlModifier voted() {
        Map<PlModifier, Integer> n = tally();
        if (n.isEmpty()) return PlModifier.NONE;
        int best = Collections.max(n.values());
        List<PlModifier> top = n.entrySet().stream().filter(e -> e.getValue() == best).map(Map.Entry::getKey).toList();
        return top.get(rnd.nextInt(top.size()));
    }

    /** The hotbar button in the game lobby. */
    public ItemStack modifierItem(Player p) {
        PlModifier mine = modVotes.get(p.getUniqueId());
        ItemStack it = PlMenus.icon(mine == null ? "pl_mod_carousel" : mine.model(), Lang.t(p, "pl.modvote.item"), Lang.lines(p, "pl.modvote.item.lore", mine == null ? Lang.t(p, "pl.modvote.none") : mine.name(p)));
        return it;
    }

    /** Everyone votes for one of the three on offer; VIPs pick from all of them. */
    public void modifierMenu(Player p) {
        Menu m = Menu.look(p, eu.theredline.core.MenuLook.PL_MODS, Lang.t(p, "pl.modvote.title"));
        Map<PlModifier, Integer> n = tally();
        boolean vip = Vip.tier(p) > 0;
        int[] top = {2, 3, 4}, low = {11, 12, 13, 14, 15, 16, 17, 20, 21};
        for (int i = 0; i < 3; i++) choice(m, top[i], p, offer.get(i), n, true);
        int k = 0;
        for (PlModifier mod : PlModifier.values()) if (!offer.contains(mod) && k < low.length) choice(m, low[k++], p, mod, n, vip || mod == PlModifier.NONE);
        m.fill(Material.PURPLE_STAINED_GLASS_PANE);
        p.openInventory(m.getInventory());
    }

    private void choice(Menu m, int slot, Player p, PlModifier mod, Map<PlModifier, Integer> n, boolean may) {
        List<String> lore = new ArrayList<>(PlGear.wrap(mod.desc(p)));
        lore.add("");
        lore.add("<gray>" + t(p, "Hlasy: ", "Votes: ") + "<white>" + n.getOrDefault(mod, 0));
        lore.add(may ? "<yellow>" + t(p, "Klikni a hlasuj", "Click to vote") : "<gold>" + t(p, "Tenhle můžou vybrat jen VIP", "Only VIPs can pick this one"));
        ItemStack it = PlMenus.icon(mod.model(), (may ? "<light_purple>" : "<gray>") + "<bold>" + mod.name(p), lore);
        m.set(slot, modVotes.get(p.getUniqueId()) == mod ? Items.glow(it) : it, e -> {
            if (!queue.contains(p.getUniqueId())) {
                p.closeInventory();
                return;
            }
            if (!may) {
                Lang.msg(p, "pl.modvote.viponly");
                Sfx.play(p, Sfx.ERROR, 0.7f, 1f);
                return;
            }
            if (modVotes.put(p.getUniqueId(), mod) != mod) for (Player o : queued()) Lang.msg(o, "pl.modvote.voted", Disguise.shown(p), mod.name(o));
            p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_PLING, 0.8f, 1.4f);
            if ("pl_mod".equals(Items.tag(p.getInventory().getItem(0)))) p.getInventory().setItem(0, Items.tag(modifierItem(p), "pl_mod"));
            modifierMenu(p);
        });
    }

    // ---------------------------------------------------------------- the clock

    private void second() {
        queue.removeIf(u -> Bukkit.getPlayer(u) == null);
        switch (phase) {
            case IDLE -> {
                if (queue.size() >= min()) {
                    phase = Phase.COUNTDOWN;
                    countdown = WAIT;
                    for (Player p : queued()) Lang.msg(p, "queue.enough", countdown);
                }
            }
            case COUNTDOWN -> {
                if (queue.size() < min()) {
                    phase = Phase.IDLE;
                    for (Player p : queued()) Lang.msg(p, "queue.notenough");
                } else {
                    if (queue.size() >= capacity() && countdown > 10) {
                        countdown = 10;
                        for (Player p : queued()) Lang.msg(p, "queue.full", countdown);
                    }
                    countdown--;
                    // the map that leads the vote is read aside now, so that the start has nothing to wait for
                    if (countdown <= 8) hold(worlds.get(Theme.values()[votes.leader(Theme.values().length, mapIndex + 1, queue)]));
                    if (countdown <= 5 && countdown > 0) for (Player p : queued()) {
                        title(p, "<light_purple>" + countdown, Lang.t(p, "pl.starting"), 0, 1100, 0);
                        Sfx.play(p, Sfx.TICK, 1f, countdown == 1 ? 1.3f : 1f);
                    }
                    if (countdown <= 0) startGame();
                }
            }
            case CAGE -> {
                if (--countdown <= 0) release();
                else if (countdown <= 3) for (Player p : online()) {
                    title(p, "<light_purple><bold>" + countdown, Lang.t(p, "pl.cage"), 0, 1100, 0);
                    p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_HAT, 1f, 1.2f);
                }
                for (Player p : online()) sidebar(p);
            }
            case PLAYING -> playing();
            case ENDING -> { if (--endTimer <= 0) finish(); }
        }
        updateQueueBar();
    }

    static void title(Player p, String big, String small, int in, int stay, int out) {
        p.showTitle(Title.title(Text.mm(big), Text.mm(small), Title.Times.times(Duration.ofMillis(in), Duration.ofMillis(stay), Duration.ofMillis(out))));
    }

    private int collapseAt() {
        return modifier == PlModifier.TURBO ? COLLAPSE_TURBO : COLLAPSE;
    }

    /** Everything that happens by the second in a round. */
    private void playing() {
        elapsed++;
        if (elapsed == collapseAt() - 15) for (Player p : online()) {
            title(p, "<gold>⚠", "<yellow>" + t(p, "Za 15 sekund se začne mapa rozpadat, běž do středu!", "The map starts to fall apart in 15 seconds, get to the middle!"), 200, 2600, 400);
            p.playSound(p.getLocation(), Sound.BLOCK_BELL_USE, 1f, 0.8f);
        }
        if (elapsed == collapseAt()) collapse();
        if (elapsed >= collapseAt() + OVERTIME) {
            timeUp();
            return;
        }
        if (elapsed % 60 == 0 && elapsed < collapseAt() && elapsed <= 180) crate();
        for (int i = 0; i < PlMaps.ISLETS; i++) if (isletAt[i] == elapsed) growLucky(i);
        well();
        modifierSecond();
        for (Fighter f : players.values()) if (f.alive && f.heart && f.heartHp < f.heartMax() && now - f.heartHitAt > 200 && elapsed % 5 == 0) {
            f.heartHp++;
            label(f);
        }
        lights();
        for (Player p : online()) sidebar(p);
    }

    /** Hearts and the crystal slowly turn and float. */
    private void lights() {
        List<ItemDisplay> l = new ArrayList<>();
        for (Fighter f : players.values()) if (f.heartLook != null) l.add(f.heartLook);
        if (nexus != null) l.add(nexus);
        for (ItemDisplay d : l) {
            if (!d.isValid()) continue;
            Transformation was = d.getTransformation();
            d.setInterpolationDelay(0);
            d.setInterpolationDuration(20);
            d.setTransformation(new Transformation(new Vector3f(0, elapsed % 2 == 0 ? 0.07f : -0.07f, 0), new Quaternionf().rotateY((float) (elapsed * Math.PI / 5)), was.getScale(), new Quaternionf()));
        }
    }

    private void tick() {
        if (!sweeps.isEmpty() && sweeps.peek().ready() && !sweeps.peek().step()) sweeps.poll();
        if (held != null && phase == Phase.IDLE && sweeps.isEmpty()) hold(null);
        if (phase != Phase.PLAYING) return;
        now++;
        powers.tick();
        if (phase != Phase.PLAYING) return;
        if (collapsing) crumble();
        if (modifier == PlModifier.FADING) fade();
        for (Player p : living()) {
            Fighter f = fighter(p);
            if (f == null || !f.alive) continue;
            if (--f.wait <= 0) deliver(p, f, null);
            if (now % 2 == 0) {
                p.setExp(Math.max(0f, Math.min(1f, 1f - f.wait / (float) f.period)));
                p.setLevel(f.sparks);
            }
            if (now % 5 == 0) hud(p, f);
            if (modifier == PlModifier.DOUBLE_JUMP && !p.getAllowFlight() && ((Entity) p).isOnGround()) p.setAllowFlight(true);
            // out over the scenery round the arena: back towards the middle
            Location l = p.getLocation();
            double d = Math.hypot(l.getX() - 0.5, l.getZ() - 0.5);
            if (d > EDGE + 1 && now % 5 == 0) launch(p, new Vector(-l.getX() / d, 0.1, -l.getZ() / d).multiply(0.7));
            if (l.getY() < VOID_Y) die(p, true);
            if (phase != Phase.PLAYING) return;
        }
    }

    /** A short line over the hotbar; the choice of the next delivery comes back after it. */
    void say(Player p, String s) {
        Fighter f = fighter(p);
        if (f == null) return;
        f.flash = s;
        f.flashUntil = now + 30;
        hud(p, f);
    }

    private void hud(Player p, Fighter f) {
        StringBuilder sb = new StringBuilder();
        if (now < f.flashUntil) sb.append(f.flash);
        else {
            for (PlLoot.Focus o : PlLoot.Focus.values()) {
                if (!sb.isEmpty()) sb.append("   ");
                sb.append(o == f.focus ? o.color + "<bold>" + o.icon + " " + t(p, o.cs, o.en) + "</bold>" : "<dark_gray>" + o.icon + " " + t(p, o.cs, o.en)).append("<reset>");
            }
            sb.append("   <dark_gray>[<white>F<dark_gray>]");
        }
        p.sendActionBar(Text.mm(sb.toString()));
    }

    // ---------------------------------------------------------------- deliveries

    int level(Fighter f) {
        return f.broken ? Math.max(1, f.level - 1) : f.level;
    }

    private void nextWait(Fighter f) {
        f.period = f.broken ? BROKEN_PERIOD : PERIOD[f.level - 1];
        if (modifier == PlModifier.TURBO) f.period /= 2;
        f.wait = f.period;
    }

    private PlLoot.For to(Player p, Fighter f) {
        return new PlLoot.For(p, f.spot, PlData.get(plugin).of(p)::stars);
    }

    /** The heart sends something: wool, a spark and one thing of the kind the player asked for. */
    private void deliver(Player p, Fighter f, PlGear.Rarity atLeast) {
        if (atLeast == null) {
            nextWait(f);
            f.sparks++;
            f.deliveries++;
            PlData.get(plugin).count(p, PlData.Mission.SPARKS, 1);
            // enough wool is enough, it only fills the inventory
            if (count(p, PlLoot.WOOL[f.spot]) < 192) p.getInventory().addItem(new ItemStack(PlLoot.WOOL[f.spot], 6));
        }
        PlGear.Rarity q = PlLoot.roll(rnd, level(f) + (modifier == PlModifier.ARSENAL ? 2 : 0));
        if (atLeast != null && q.compareTo(atLeast) < 0) q = atLeast;
        PlLoot.Drop d;
        if (atLeast == null && modifier == PlModifier.LUCKY_BLOCKS && f.deliveries % 3 == 0) {
            PlLoot.Lucky k = switch (q) {
                case COMMON -> PlLoot.Lucky.COMMON;
                case RARE, EPIC -> rnd.nextInt(3) == 0 ? PlLoot.Lucky.CURSED : PlLoot.Lucky.SUPER;
                case LEGENDARY -> PlLoot.Lucky.LEGEND;
            };
            d = new PlLoot.Drop(t(p, k.cs, k.en), q, k.item(p));
        } else d = PlLoot.of(rnd, f.focus, q, to(p, f));
        receive(p, f, d);
    }

    private static int count(Player p, Material m) {
        int n = 0;
        for (ItemStack it : p.getInventory().getContents()) if (it != null && it.getType() == m) n += it.getAmount();
        return n;
    }

    /** Puts a thing in the inventory (armour straight on) and says what it was. */
    private void receive(Player p, Fighter f, PlLoot.Drop d) {
        boolean full = false;
        for (ItemStack it : d.items()) full |= !give(p, it);
        if (full) {
            // nothing drops into the void: it turns into a spark
            f.sparks++;
            f.flash = Lang.t(p, "pl.full");
            f.flashUntil = now + 50;
            p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_BASS, 0.6f, 0.8f);
            return;
        }
        PlGear.Rarity q = d.rarity();
        f.flash = "<white>+ " + q.color + d.name();
        f.flashUntil = now + 45;
        if (q == PlGear.Rarity.COMMON) p.playSound(p.getLocation(), Sound.ENTITY_ITEM_PICKUP, 0.6f, 1.4f);
        else if (q == PlGear.Rarity.RARE) p.playSound(p.getLocation(), Sound.BLOCK_AMETHYST_BLOCK_CHIME, 0.9f, 1.5f);
        else {
            PlData.get(plugin).count(p, PlData.Mission.EPICS, 1);
            title(p, "", q.color + "<bold>" + d.name(), 100, 1300, 300);
            p.playSound(p.getLocation(), q == PlGear.Rarity.EPIC ? Sound.ENTITY_PLAYER_LEVELUP : Sound.UI_TOAST_CHALLENGE_COMPLETE, 0.7f, 1.4f);
            world.spawnParticle(q == PlGear.Rarity.EPIC ? Particle.WITCH : Particle.TOTEM_OF_UNDYING, p.getLocation().add(0, 1.2, 0), 25, 0.4, 0.6, 0.4, 0.2);
        }
        hud(p, f);
    }

    /** False when it didn't fit. */
    private boolean give(Player p, ItemStack it) {
        int s = PlLoot.slot(it);
        if (s >= 0) {
            EquipmentSlot slot = new EquipmentSlot[]{EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET}[s];
            ItemStack worn = p.getInventory().getItem(slot);
            if (worn == null || worn.isEmpty() || PlLoot.tier(worn.getType()) < PlLoot.tier(it.getType())) {
                p.getInventory().setItem(slot, it);
                p.playSound(p.getLocation(), Sound.ITEM_ARMOR_EQUIP_IRON, 0.8f, 1.1f);
                return true;
            }
        }
        if (it.getType() == Material.SHIELD && p.getInventory().getItemInOffHand().isEmpty()) {
            p.getInventory().setItemInOffHand(it);
            return true;
        }
        return p.getInventory().addItem(it).isEmpty();
    }

    /** F: what comes next. Sneaking F: right now, for sparks. */
    @EventHandler
    public void onSwap(PlayerSwapHandItemsEvent e) {
        Player p = e.getPlayer();
        if (!inArena(p) || !isPlaying(p)) return;
        e.setCancelled(true);
        Fighter f = fighter(p);
        if (!fighting(p)) return;
        if (p.isSneaking()) {
            if (f.sparks < EXPRESS) {
                say(p, "<red>" + t(p, "Zásilka hned stojí ", "An instant delivery costs ") + EXPRESS + t(p, " jisker.", " sparks."));
                Sfx.play(p, Sfx.ERROR, 0.6f, 1f);
                return;
            }
            f.sparks -= EXPRESS;
            deliver(p, f, PlGear.Rarity.RARE);
            return;
        }
        f.focus = f.focus.next();
        f.flashUntil = 0;
        p.playSound(p.getLocation(), Sound.UI_BUTTON_CLICK, 0.4f, 1.4f + f.focus.ordinal() * 0.2f);
        hud(p, f);
    }

    // ---------------------------------------------------------------- hearts

    ItemDisplay show(Location at, String model, float scale) {
        ItemDisplay d = world.spawn(at, ItemDisplay.class, x -> {
            x.setItemStack(PlPowers.model(model));
            x.setPersistent(false);
            x.setBrightness(new Display.Brightness(15, 15));
            x.setTransformation(new Transformation(new Vector3f(), new Quaternionf(), new Vector3f(scale, scale, scale), new Quaternionf()));
        });
        props.add(d);
        return d;
    }

    private TextDisplay text(Location at, String s) {
        TextDisplay d = world.spawn(at, TextDisplay.class, x -> {
            x.text(Text.mm(s));
            x.setPersistent(false);
            x.setBillboard(Display.Billboard.CENTER);
            x.setBrightness(new Display.Brightness(15, 15));
            x.setBackgroundColor(org.bukkit.Color.fromARGB(90, 10, 6, 20));
        });
        props.add(d);
        return d;
    }

    private Location heartAt(int spot) {
        int[] c = PlMaps.heart(spot);
        return new Location(world, c[0] + 0.5, Y + 1.5, c[1] + 0.5);
    }

    private float heartSize(Fighter f) {
        return 0.78f + 0.09f * f.level;
    }

    private void raiseHeart(Player p, Fighter f) {
        Location at = heartAt(f.spot);
        for (int dy = 0; dy < 2; dy++) {
            Block b = at.getBlock().getRelative(0, dy, 0);
            change(b).setType(Material.BARRIER, false);
            hearts.put(PlMaps.key(b.getX(), b.getY(), b.getZ()), f);
        }
        f.pedestal = show(at, "pl_pedestal", 1f);
        f.heartLook = show(at.clone().add(0, 0.95, 0), PlModels.heartId(PlData.get(plugin).of(p).heart.name()), heartSize(f));
        f.label = text(at.clone().add(0, 1.85, 0), "");
        f.heartHp = f.heartMax();
        label(f);
    }

    private void label(Fighter f) {
        if (f.label == null || !f.label.isValid()) return;
        Player p = Bukkit.getPlayer(f.id);
        String name = f.color + (p == null ? "?" : Disguise.shown(p));
        if (f.broken || !f.heart) {
            f.label.text(Text.mm(name + "\n<dark_gray>✖"));
            return;
        }
        int full = (int) Math.ceil(f.heartHp / f.heartMax() * 8);
        f.label.text(Text.mm(name + "\n<yellow>" + "★".repeat(f.level) + "<dark_gray>" + "☆".repeat(5 - f.level) + (f.heartHp < f.heartMax() ? "\n<red>" + "▮".repeat(full) + "<dark_gray>" + "▮".repeat(8 - full) : "")));
    }

    /** The owner's right click: the next level for sparks, and a delivery at once. */
    private void upgrade(Player p, Fighter f) {
        if (now - f.clickedAt < 6) return;
        f.clickedAt = now;
        String no = f.broken ? t(p, "Rozbité srdce už vylepšit nejde.", "A broken heart can't be upgraded.") : !f.heart ? t(p, "Srdce už zhasla.", "The hearts have gone out.")
                : f.level >= 5 ? t(p, "Srdce je na maximu. Jiskry utratíš přes Shift + F.", "The heart is at its best. Spend sparks with Sneak + F.")
                : f.sparks < COST[f.level - 1] ? t(p, "Na další úroveň potřebuješ ", "The next level costs ") + COST[f.level - 1] + t(p, " jisker, máš ", " sparks, you have ") + f.sparks + "." : null;
        if (no != null) {
            Text.msg(p, "<red>" + no);
            Sfx.play(p, Sfx.ERROR, 0.6f, 1f);
            return;
        }
        f.sparks -= COST[f.level - 1];
        raise(p, f);
        PlData.get(plugin).count(p, PlData.Mission.UPGRADES, 1);
    }

    private void raise(Player p, Fighter f) {
        f.level++;
        f.heartHp = f.heartMax();
        Location at = heartAt(f.spot).add(0, 1, 0);
        if (f.heartLook != null && f.heartLook.isValid()) {
            Transformation was = f.heartLook.getTransformation();
            float s = heartSize(f);
            f.heartLook.setInterpolationDelay(0);
            f.heartLook.setInterpolationDuration(6);
            f.heartLook.setTransformation(new Transformation(was.getTranslation(), was.getLeftRotation(), new Vector3f(s, s, s), was.getRightRotation()));
        }
        label(f);
        world.spawnParticle(Particle.HEART, at, 12, 0.6, 0.6, 0.6, 0);
        world.spawnParticle(Particle.END_ROD, at, 25, 0.2, 0.2, 0.2, 0.12);
        world.playSound(at, Sound.BLOCK_BEACON_POWER_SELECT, 1f, 1f + f.level * 0.15f);
        title(p, "<red>❤ <yellow>" + "★".repeat(f.level) + "<dark_gray>" + "☆".repeat(5 - f.level), "<gray>" + t(p, "Zásilky každých ", "Deliveries every ") + "<white>" + PERIOD[f.level - 1] / (modifier == PlModifier.TURBO ? 40 : 20) + " s<gray>, " + t(p, "vzácnější věci", "rarer things"), 100, 1700, 300);
        f.wait = Math.min(f.wait, 10);
    }

    /** A rival's hit on a heart. */
    private void strikeHeart(Player p, Fighter own) {
        Fighter by = fighter(p);
        if (by == null || own.broken || now - by.clickedAt < 5) return;
        by.clickedAt = now;
        if (!own.heart) {
            say(p, "<gray>" + t(p, "Srdce už zhasla.", "The hearts have gone out."));
            return;
        }
        PlGear g = PlGear.of(p.getInventory().getItemInMainHand());
        damageHeart(p, own, g == PlGear.HAMMER || g == PlGear.HEARTBLADE ? 2 : 1);
    }

    private void damageHeart(Player p, Fighter own, int n) {
        if (own.broken || !own.heart || !own.alive) return;
        say(p, "<red>❤ <white>" + Math.max(0, (int) Math.ceil(own.heartHp - n)) + "<gray>/" + own.heartMax());
        powers.uncloak(p);
        fighter(p).safeUntil = 0;
        own.heartHp -= n;
        own.heartHitAt = now;
        Location at = heartAt(own.spot).add(0, 1, 0);
        world.playSound(at, Sound.BLOCK_AMETHYST_BLOCK_HIT, 1f, 0.7f + (float) (own.heartHp / own.heartMax()) * 0.8f);
        world.spawnParticle(Particle.BLOCK, at, 12, 0.3, 0.3, 0.3, 0, Material.REDSTONE_BLOCK.createBlockData());
        Player owner = Bukkit.getPlayer(own.id);
        if (owner != null && now - own.heartCalledAt > 80) {
            own.heartCalledAt = now;
            title(owner, "<red>❤", "<red>" + t(owner, "Někdo ti rozbíjí srdce!", "Someone is breaking your heart!"), 0, 1400, 300);
            owner.playSound(owner.getLocation(), Sound.BLOCK_BELL_USE, 1f, 1.5f);
        }
        if (own.heartHp > 0) {
            label(own);
            return;
        }
        shatter(own);
        Fighter by = fighter(p);
        by.hearts++;
        by.sparks += 5;
        PlData.get(plugin).count(p, PlData.Mission.HEARTS, 1);
        PlData.get(plugin).count(p, PlData.Mission.SPARKS, 5);
        Sfx.play(p, Sfx.KILL);
        for (Player o : online()) o.sendMessage(Text.mm("<red>❤ <white>" + Disguise.shown(p) + "</white> <gray>" + t(o, "rozbil srdce hráče", "broke the heart of") + " <white>" + (owner == null ? "?" : Disguise.shown(owner))));
        if (owner != null) title(owner, "<red><bold>" + t(owner, "SRDCE ROZBITO", "HEART BROKEN"), "<gray>" + t(owner, "Další pád je poslední!", "The next fall is the last one!"), 100, 2400, 400);
    }

    private void shatter(Fighter f) {
        f.heart = false;
        f.broken = true;
        Location at = heartAt(f.spot).add(0, 1, 0);
        if (f.heartLook != null && f.heartLook.isValid()) f.heartLook.setItemStack(PlPowers.model("pl_heart_broken"));
        label(f);
        world.playSound(at, Sound.BLOCK_GLASS_BREAK, 1.2f, 0.6f);
        world.playSound(at, Sound.ENTITY_WITHER_BREAK_BLOCK, 0.4f, 1.6f);
        world.spawnParticle(Particle.BLOCK, at, 60, 0.4, 0.5, 0.4, 0, Material.REDSTONE_BLOCK.createBlockData());
    }

    void blastHearts(Location at, double r, Player by, int n) {
        for (Fighter f : List.copyOf(players.values())) if (!f.id.equals(by.getUniqueId()) && f.heartLook != null && heartAt(f.spot).add(0, 0.5, 0).distanceSquared(at) < r * r) damageHeart(by, f, n);
    }

    // ---------------------------------------------------------------- the well and the lucky blocks

    private void well() {
        if (nexus == null || !nexus.isValid()) return;
        if (well < WELL_MAX && elapsed >= wellNext) {
            well++;
            wellNext = elapsed + 8;
        }
        if (well > 0) for (Player p : living()) {
            Location l = p.getLocation();
            if (Math.abs(l.getX() - 0.5) > 2.4 || Math.abs(l.getZ() - 0.5) > 2.4 || l.getY() < Y || l.getY() > Y + 4) continue;
            Fighter f = fighter(p);
            f.sparks += well;
            PlData.get(plugin).count(p, PlData.Mission.SPARKS, well);
            f.flash = "<yellow>✦ " + well + " " + t(p, "jisker ze studny", "sparks from the well");
            f.flashUntil = now + 40;
            world.playSound(l, Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 0.8f, 1.2f);
            world.spawnParticle(Particle.WAX_ON, new Location(world, 0.5, Y + 3, 0.5), 25, 0.5, 0.6, 0.5, 1);
            well = 0;
            wellNext = elapsed + 8;
            break;
        }
        wellText.text(Text.mm("<yellow>✦ <white>" + well + "<gray>/" + WELL_MAX));
        if (well > 0) world.spawnParticle(Particle.END_ROD, new Location(world, 0.5, Y + 3, 0.5), well, 0.4, 0.5, 0.4, 0.02);
    }

    private void growLucky(int i) {
        int[] c = PlMaps.islet(i);
        Block b = world.getBlockAt(c[0], Y + 1, c[1]);
        if (!b.getType().isAir() || !b.getRelative(0, -1, 0).getType().isSolid()) {
            // someone built there or the islet is gone: another try later
            isletAt[i] = elapsed + 15;
            return;
        }
        int roll = rnd.nextInt(100);
        putLucky(b, roll < 8 ? PlLoot.Lucky.CURSED : roll < 28 ? PlLoot.Lucky.SUPER : PlLoot.Lucky.COMMON, i);
    }

    private void putLucky(Block b, PlLoot.Lucky kind, int islet) {
        change(b).setType(Material.BARRIER, false);
        Location at = b.getLocation().add(0.5, 0.5, 0.5);
        lucky.put(PlMaps.key(b.getX(), b.getY(), b.getZ()), new Luck(kind, show(at, kind.model, 1f), islet));
        world.playSound(at, Sound.BLOCK_AMETHYST_BLOCK_RESONATE, 0.8f, 1.4f);
        world.spawnParticle(Particle.WAX_ON, at, 10, 0.5, 0.5, 0.5, 0.5);
    }

    /** A crate on a parachute brings a legendary lucky block to the middle. */
    private void crate() {
        for (int i = 0; i < 20; i++) {
            double a = rnd.nextDouble() * Math.PI * 2;
            Block b = world.getBlockAt((int) Math.round(Math.cos(a) * 4), Y + 1, (int) Math.round(Math.sin(a) * 4));
            if (!b.getType().isAir() || !b.getRelative(0, -1, 0).getType().isSolid()) continue;
            Location land = b.getLocation().add(0.5, 0.5, 0.5);
            ItemDisplay d = show(land.clone().add(0, 28, 0), "pl_crate", 1f);
            d.setTeleportDuration(4);
            for (Player p : online()) {
                Text.msg(p, "<gold>" + t(p, "Doprostřed padá bedna s legendárním lucky blockem!", "A crate with a legendary lucky block is coming down in the middle!"));
                p.playSound(p.getLocation(), Sound.ENTITY_FIREWORK_ROCKET_LAUNCH, 0.8f, 0.7f);
            }
            drop(d, land, b, 28);
            return;
        }
    }

    private void drop(ItemDisplay d, Location land, Block b, double high) {
        if (!d.isValid()) return;
        if (high > 0) {
            d.teleport(land.clone().add(0, high, 0));
            world.spawnParticle(Particle.CAMPFIRE_SIGNAL_SMOKE, d.getLocation(), 0, 0, 0.05, 0, 1);
            powers.later(4, () -> drop(d, land, b, high - 1.1));
            return;
        }
        d.remove();
        world.playSound(land, Sound.BLOCK_WOOD_BREAK, 1f, 0.8f);
        world.spawnParticle(Particle.BLOCK, land, 40, 0.5, 0.4, 0.5, 0, Material.OAK_PLANKS.createBlockData());
        if (b.getType().isAir() && b.getRelative(0, -1, 0).getType().isSolid()) putLucky(b, PlLoot.Lucky.LEGEND, -1);
    }

    private void open(Player p, Block b, Luck l) {
        lucky.remove(PlMaps.key(b.getX(), b.getY(), b.getZ()));
        l.look.remove();
        change(b).setType(Material.AIR, false);
        if (l.islet >= 0) isletAt[l.islet] = elapsed + (modifier == PlModifier.LUCKY_BLOCKS ? 20 : 40);
        Fighter f = fighter(p);
        f.lucky++;
        f.sparks++;
        PlData.get(plugin).count(p, PlData.Mission.LUCKY, 1);
        PlData.get(plugin).count(p, PlData.Mission.SPARKS, 1);
        Location at = b.getLocation().add(0.5, 0.5, 0.5);
        world.spawnParticle(Particle.BLOCK, at, 30, 0.3, 0.3, 0.3, 0, Material.GOLD_BLOCK.createBlockData());
        world.playSound(at, Sound.ENTITY_ITEM_BREAK, 0.8f, 1.3f);
        if (rnd.nextInt(100) < l.kind.bad) {
            String what = unlucky(p, f, at);
            // the cursed one means it
            if (l.kind == PlLoot.Lucky.CURSED && fighting(p)) what += " + " + unlucky(p, f, at);
            if (!fighting(p)) return;
            title(p, Lang.t(p, "pl.lucky.bad"), "<gray>" + what, 100, 1700, 300);
            world.spawnParticle(Particle.ANGRY_VILLAGER, at, 8, 0.4, 0.4, 0.4, 0);
            world.spawnParticle(Particle.LARGE_SMOKE, at, 15, 0.3, 0.3, 0.3, 0.02);
            world.playSound(at, Sound.ENTITY_VILLAGER_NO, 1f, 0.8f);
            return;
        }
        PlGear.Rarity q = switch (l.kind) {
            case COMMON -> PlLoot.roll(rnd, 3);
            case SUPER -> rnd.nextInt(100) < 35 ? PlGear.Rarity.RARE : rnd.nextInt(100) < 75 ? PlGear.Rarity.EPIC : PlGear.Rarity.LEGENDARY;
            case LEGEND, CURSED -> PlGear.Rarity.LEGENDARY;
        };
        int roll = rnd.nextInt(100);
        boolean big = l.kind == PlLoot.Lucky.LEGEND || l.kind == PlLoot.Lucky.CURSED;
        String what;
        if (roll < 12 && f.heart && f.level < 5) {
            raise(p, f);
            what = "<red>❤ " + t(p, "Úroveň srdce zdarma", "A free heart level");
        } else if (roll < 26 && !big) {
            int n = 3 + q.ordinal() * 3;
            f.sparks += n;
            PlData.get(plugin).count(p, PlData.Mission.SPARKS, n);
            what = "<yellow>✦ " + n + " " + t(p, "jisker", "sparks");
        } else {
            // in the fight a weapon is the best present
            PlLoot.Focus focus = big || roll < 62 ? PlLoot.Focus.FIGHT : roll < 82 ? PlLoot.Focus.TRICK : PlLoot.Focus.BUILD;
            PlLoot.Drop d = PlLoot.of(rnd, focus, q, to(p, f));
            receive(p, f, d);
            what = q.color + d.name();
        }
        title(p, Lang.t(p, "pl.lucky.good"), what, 100, 1700, 300);
        world.spawnParticle(Particle.TOTEM_OF_UNDYING, at, big ? 90 : 40, 0.4, 0.5, 0.4, 0.35);
        world.playSound(at, big ? Sound.UI_TOAST_CHALLENGE_COMPLETE : Sound.ENTITY_PLAYER_LEVELUP, 0.8f, 1.4f);
    }

    /** One bit of bad luck; says what it was. */
    private String unlucky(Player p, Fighter f, Location at) {
        switch (rnd.nextInt(9)) {
            case 0 -> {
                world.spawn(at, TNTPrimed.class, x -> x.setFuseTicks(40));
                return t(p, "Uteč, TNT!", "Run, TNT!");
            }
            case 1 -> {
                world.strikeLightningEffect(p.getLocation());
                p.damage(4);
                return t(p, "Trefil tě blesk", "Struck by lightning");
            }
            case 2 -> {
                p.addPotionEffect(new PotionEffect(PotionEffectType.LEVITATION, 50, 2, true, true));
                return t(p, "Letíš do nebe", "Up you go");
            }
            case 3 -> {
                Block feet = p.getLocation().getBlock();
                if (feet.getType().isAir()) place(feet, Material.COBWEB.createBlockData());
                return t(p, "Zamotal ses do pavučiny", "Caught in a cobweb");
            }
            case 4 -> {
                Location top = p.getLocation().add(0, 7, 0);
                world.spawn(top, FallingBlock.class, fb -> {
                    fb.setBlockData(Material.ANVIL.createBlockData());
                    fb.setHurtEntities(true);
                    fb.setDamagePerBlock(1f);
                    fb.setMaxDamage(6);
                    fb.setDropItem(false);
                    fb.setCancelDrop(true);
                });
                return t(p, "Pozor na hlavu!", "Mind your head!");
            }
            case 5 -> {
                p.addPotionEffect(new PotionEffect(PotionEffectType.BLINDNESS, 60, 0, true, true));
                p.addPotionEffect(new PotionEffect(PotionEffectType.NAUSEA, 140, 0, true, true));
                return t(p, "Točí se ti hlava", "Your head is spinning");
            }
            case 6 -> {
                boolean giant = rnd.nextBoolean();
                attribute(p, Attribute.SCALE, "pl_size", giant ? 0.8 : -0.45, AttributeModifier.Operation.MULTIPLY_SCALAR_1);
                powers.later(240, () -> attribute(p, Attribute.SCALE, "pl_size", 0, null));
                return giant ? t(p, "Na 12 sekund je z tebe obr, trefí tě každý", "A giant for 12 seconds, hard to miss") : t(p, "Na 12 sekund jsi trpaslík", "A dwarf for 12 seconds");
            }
            case 7 -> {
                int n = (f.sparks + 1) / 2;
                f.sparks -= n;
                return t(p, "Přišel jsi o jiskry: ", "Sparks lost: ") + n;
            }
            default -> {
                List<Player> o = rivals(p);
                if (o.isEmpty()) return t(p, "Nic v něm nebylo", "It was empty");
                Player with = o.get(rnd.nextInt(o.size()));
                Location a = p.getLocation(), b = with.getLocation();
                if (b.getY() < Y - 6) return t(p, "Nic v něm nebylo", "It was empty");
                p.teleport(b);
                with.teleport(a);
                p.setFallDistance(0);
                with.setFallDistance(0);
                title(with, "", "<light_purple>" + t(with, "Lucky block tě s někým prohodil!", "A lucky block swapped you with someone!"), 100, 1500, 300);
                for (Location l : new Location[]{a, b}) world.playSound(l, Sound.ENTITY_ENDERMAN_TELEPORT, 0.8f, 1f);
                return t(p, "Prohodil sis místo s hráčem ", "You traded places with ") + Disguise.shown(with);
            }
        }
    }

    // ---------------------------------------------------------------- the collapse

    /** From now on the map falls apart from the edge; hearts go out, so every fall is the last. */
    private void collapse() {
        collapsing = true;
        List<int[]> all = new ArrayList<>();
        Map<int[], Double> far = new HashMap<>();
        for (int x = -EDGE - 1; x <= EDGE + 1; x++) for (int z = -EDGE - 1; z <= EDGE + 1; z++) {
            double d = Math.hypot(x, z);
            // the last stones in the middle stay for good
            if (d > EDGE + 1.5 || d < 2.4) continue;
            int[] c = {x, z};
            all.add(c);
            far.put(c, Math.max(2.5, d + rnd.nextDouble(-1.1, 1.1)));
        }
        all.sort(Comparator.comparingDouble((int[] c) -> far.get(c)).reversed());
        columns = all;
        reach = all.stream().mapToDouble(far::get).toArray();
        column = 0;
        for (Fighter f : players.values()) {
            f.heart = false;
            label(f);
        }
        for (Player p : online()) {
            title(p, Lang.t(p, "pl.border"), Lang.t(p, "pl.border.sub"), 200, 3000, 500);
            p.playSound(p.getLocation(), Sound.ENTITY_WITHER_SPAWN, 0.5f, 1.5f);
        }
    }

    /** How far from the middle the map still stands. */
    private double edge() {
        double s = elapsed - collapseAt() + now % 20 / 20.0;
        return s < TO_MIDDLE ? EDGE - (EDGE - 6.8) * s / TO_MIDDLE : s < TO_MIDDLE + 25 ? 6.8 : Math.max(2.4, 6.8 - 4.4 * (s - TO_MIDDLE - 25) / TO_LAST);
    }

    private void crumble() {
        double edge = edge();
        int n = 0;
        while (column < columns.size() && reach[column] > edge && n++ < 60) {
            int[] c = columns.get(column++);
            Block top = null;
            for (int y = BUILD_TOP + 2; y >= VOID_Y; y--) {
                Block b = world.getBlockAt(c[0], y, c[1]);
                if (b.getType().isAir()) continue;
                long k = PlMaps.key(c[0], y, c[1]);
                Luck l = lucky.remove(k);
                if (l != null) l.look.remove();
                if (hearts.remove(k) instanceof Fighter f && f.heartLook != null) {
                    f.heartLook.remove();
                    f.pedestal.remove();
                    f.label.remove();
                    f.heartLook = null;
                }
                if (top == null && b.getType() != Material.BARRIER) top = b;
                BlockData was = b.getBlockData();
                boolean falls = b == top && column % 4 == 0;
                change(b).setType(Material.AIR, false);
                placed.remove(k);
                if (falls) {
                    FallingBlock fb = world.spawn(b.getLocation().add(0.5, 0, 0.5), FallingBlock.class, x -> {
                        x.setBlockData(was);
                        x.setDropItem(false);
                        x.setCancelDrop(true);
                        x.setHurtEntities(false);
                        x.setPersistent(false);
                    });
                    props.add(fb);
                    powers.later(45, () -> { fb.remove(); props.remove(fb); });
                }
            }
            if (top != null && column % 6 == 0) world.playSound(top.getLocation(), Sound.BLOCK_GRAVEL_BREAK, 1f, 0.6f);
        }
        // what goes next smokes and trembles
        if (now % 4 == 0) for (int i = 0; i < 6; i++) {
            int k = column + rnd.nextInt(45);
            if (k >= columns.size() || reach[k] < edge - 2.2) continue;
            int[] c = columns.get(k);
            Block b = world.getHighestBlockAt(c[0], c[1]);
            if (b.getY() > VOID_Y) world.spawnParticle(Particle.CAMPFIRE_COSY_SMOKE, c[0] + 0.5, b.getY() + 1.1, c[1] + 0.5, 0, 0, 0.05, 0, 0.6);
        }
    }

    // ---------------------------------------------------------------- modifiers

    void attribute(Player p, Attribute what, String name, double by, AttributeModifier.Operation op) {
        var a = p.getAttribute(what);
        if (a == null) return;
        NamespacedKey key = new NamespacedKey("rlgmng", name);
        a.removeModifier(key);
        // (transient: never saved with the player, so nothing can stay on them after the round)
        if (op != null) a.addTransientModifier(new AttributeModifier(key, by, op));
    }

    private void modify(Player p) {
        switch (modifier) {
            case MOON_GRAVITY -> {
                attribute(p, Attribute.GRAVITY, "pl_mod", -0.6, AttributeModifier.Operation.MULTIPLY_SCALAR_1);
                attribute(p, Attribute.JUMP_STRENGTH, "pl_mod", 0.05, AttributeModifier.Operation.ADD_NUMBER);
                attribute(p, Attribute.SAFE_FALL_DISTANCE, "pl_mod", 12, AttributeModifier.Operation.ADD_NUMBER);
            }
            case GLASS_CANNON -> attribute(p, Attribute.MAX_HEALTH, "pl_mod", -10, AttributeModifier.Operation.ADD_NUMBER);
            case DOUBLE_JUMP -> attribute(p, Attribute.SAFE_FALL_DISTANCE, "pl_mod", 3, AttributeModifier.Operation.ADD_NUMBER);
            default -> {}
        }
    }

    /** Takes everything the round did to a player off them. */
    private void unmodify(Player p) {
        for (Attribute a : new Attribute[]{Attribute.GRAVITY, Attribute.JUMP_STRENGTH, Attribute.SAFE_FALL_DISTANCE, Attribute.MAX_HEALTH}) attribute(p, a, "pl_mod", 0, null);
        attribute(p, Attribute.SCALE, "pl_size", 0, null);
        p.setGlowing(false);
        powers.uncloak(p);
    }

    private void modifierSecond() {
        switch (modifier) {
            case WIND_STORM -> {
                int s = elapsed % 25;
                if (elapsed < 20) return;
                if (s == 21) {
                    wind = rnd.nextDouble() * Math.PI * 2;
                    for (Player p : online()) title(p, "<aqua>" + arrow(p), "<white>" + t(p, "Blíží se poryv, schovej se za blok!", "A gust is coming, hide behind a block!"), 100, 3200, 200);
                }
                if (s >= 21) for (Player p : living()) {
                    p.playSound(p.getLocation(), Sound.ITEM_ELYTRA_FLYING, 0.25f, 1.2f + (s - 21) * 0.15f);
                    p.spawnParticle(Particle.CLOUD, p.getLocation().add(-Math.cos(wind) * 5, 2, -Math.sin(wind) * 5), 0, Math.cos(wind), 0, Math.sin(wind), 0.8);
                }
                if (s == 0) for (Player p : living()) {
                    p.stopSound(Sound.ITEM_ELYTRA_FLYING);
                    for (int i = 0; i < 12; i++)
                        p.spawnParticle(Particle.CLOUD, p.getLocation().add(-Math.cos(wind) * 4 + rnd.nextDouble(-2, 2), rnd.nextDouble(0.2, 2.5), -Math.sin(wind) * 4 + rnd.nextDouble(-2, 2)), 0, Math.cos(wind), 0, Math.sin(wind), 1.1);
                    p.playSound(p.getLocation(), Sound.ENTITY_BREEZE_WIND_BURST, 1f, 0.8f);
                    if (sheltered(p) || fighter(p).safeUntil > System.currentTimeMillis()) continue;
                    double k = p.isSneaking() ? 0.65 : 1.3;
                    launch(p, new Vector(Math.cos(wind) * k, 0.34, Math.sin(wind) * k));
                }
            }
            case CAROUSEL -> {
                int s = elapsed % 40;
                if (s >= 37) for (Player p : living()) {
                    title(p, "<light_purple>" + (40 - s), "<white>" + t(p, "Všichni si vymění místa", "Everyone trades places"), 0, 1100, 0);
                    p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_CHIME, 1f, 0.8f + (s - 37) * 0.3f);
                }
                if (s == 0) {
                    // whoever is falling right now falls on
                    List<Player> l = new ArrayList<>(living().stream().filter(p -> p.getLocation().getY() > Y - 3).toList());
                    if (l.size() < 2) return;
                    Collections.shuffle(l, rnd);
                    List<Location> at = new ArrayList<>(l.stream().map(Player::getLocation).toList());
                    Collections.rotate(at, 1);
                    for (int i = 0; i < l.size(); i++) {
                        l.get(i).teleport(at.get(i));
                        l.get(i).setFallDistance(0);
                        l.get(i).playSound(at.get(i), Sound.ENTITY_ENDERMAN_TELEPORT, 0.8f, 1.2f);
                    }
                }
            }
            case BOUNTY -> {
                Player lead = leader();
                for (Player p : living()) p.setGlowing(p.equals(lead));
            }
            default -> {}
        }
    }

    /** Who has beaten the most rivals so far; nobody before the first one falls. */
    private Player leader() {
        return living().stream().filter(p -> fighter(p).kills + fighter(p).knocks > 0)
                .max(Comparator.comparingInt((Player p) -> fighter(p).kills * 2 + fighter(p).knocks).thenComparingInt(p -> fighter(p).hearts).thenComparingInt(p -> fighter(p).level)).orElse(null);
    }

    /** Which way the wind blows, as the player looks. */
    private String arrow(Player p) {
        double to = Math.toDegrees(wind) - 90 - p.getLocation().getYaw();
        return new String[]{"↑", "↗", "→", "↘", "↓", "↙", "←", "↖"}[Math.floorMod((int) Math.round(to / 45), 8)];
    }

    private boolean sheltered(Player p) {
        Vector from = new Vector(-Math.cos(wind), 0, -Math.sin(wind));
        return world.rayTraceBlocks(p.getLocation().add(0, 0.5, 0), from, 3.5, org.bukkit.FluidCollisionMode.NEVER, true) != null
                || world.rayTraceBlocks(p.getEyeLocation(), from, 3.5, org.bukkit.FluidCollisionMode.NEVER, true) != null;
    }

    private void fade() {
        // (the oldest are first)
        var it = placed.entrySet().iterator();
        List<Block> gone = new ArrayList<>();
        while (it.hasNext()) {
            var e = it.next();
            int age = now - e.getValue();
            if (age < 180) break;
            Block b = world.getBlockAt(PlMaps.x(e.getKey()), PlMaps.y(e.getKey()), PlMaps.z(e.getKey()));
            if (age < 240) {
                if (now % 15 == 0) world.spawnParticle(Particle.WHITE_ASH, b.getLocation().add(0.5, 1.1, 0.5), 6, 0.3, 0.1, 0.3, 0);
                continue;
            }
            it.remove();
            gone.add(b);
        }
        for (Block b : gone) {
            world.spawnParticle(Particle.POOF, b.getLocation().add(0.5, 0.5, 0.5), 3, 0.2, 0.2, 0.2, 0.01);
            change(b).setType(Material.AIR, false);
        }
        if (!gone.isEmpty()) world.playSound(gone.get(0).getLocation(), Sound.BLOCK_CANDLE_EXTINGUISH, 0.8f, 0.8f);
    }

    @EventHandler
    public void onDoubleJump(PlayerToggleFlightEvent e) {
        Player p = e.getPlayer();
        if (!inArena(p) || !fighting(p) || modifier != PlModifier.DOUBLE_JUMP || p.getGameMode() != GameMode.SURVIVAL) return;
        e.setCancelled(true);
        p.setFlying(false);
        p.setAllowFlight(false);
        Vector v = p.getLocation().getDirection().setY(0);
        launch(p, (v.lengthSquared() < 1.0E-4 ? new Vector() : v.normalize().multiply(0.6)).setY(0.85));
        p.playSound(p.getLocation(), Sound.ENTITY_BAT_TAKEOFF, 0.6f, 1.4f);
        world.spawnParticle(Particle.CLOUD, p.getLocation(), 10, 0.3, 0.1, 0.3, 0.02);
    }

    @EventHandler(ignoreCancelled = true)
    public void onRegain(EntityRegainHealthEvent e) {
        if (modifier == PlModifier.VAMPIRE && e.getEntity() instanceof Player p && inArena(p) && fighting(p)
                && (e.getRegainReason() == EntityRegainHealthEvent.RegainReason.SATIATED || e.getRegainReason() == EntityRegainHealthEvent.RegainReason.REGEN)) e.setCancelled(true);
    }

    // ---------------------------------------------------------------- the round

    private Location top(int i) {
        int[] c = PlMaps.pillar(i);
        float yaw = (float) Math.toDegrees(Math.atan2(c[0], -c[1]));
        return new Location(world, c[0] + 0.5, Y + 1, c[1] + 0.5, yaw, 0);
    }

    /** The cage floats above the island with a floor; when it opens the players drop onto their island. */
    private List<int[]> cage(int i) {
        int[] c = PlMaps.pillar(i);
        int b = Y + eu.theredline.core.Cages.LIFT;
        List<int[]> l = new ArrayList<>();
        for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) {
            l.add(new int[]{c[0] + dx, b, c[1] + dz});
            for (int y = b + 1; y <= b + 2; y++) if (dx != 0 || dz != 0) l.add(new int[]{c[0] + dx, y, c[1] + dz});
            l.add(new int[]{c[0] + dx, b + 3, c[1] + dz});
        }
        return l;
    }

    private Location cageTop(int i) {
        return top(i).add(0, eu.theredline.core.Cages.LIFT, 0);
    }

    private void startGame() {
        List<Player> ps = new ArrayList<>(queued().stream().sorted(Vip.QUEUE).limit(capacity()).toList());
        if (ps.isEmpty()) {
            phase = Phase.IDLE;
            return;
        }
        modifier = voted();
        if (plugin.getConfig().isString("pillars.force-modifier")) {
            try { modifier = PlModifier.valueOf(plugin.getConfig().getString("pillars.force-modifier").toUpperCase()); } catch (IllegalArgumentException ignored) {}
        }
        modVotes.clear();
        newOffer();
        useMap(votes.winner(Theme.values().length, mapIndex + 1, queue));
        votes.clear();
        hold(world);
        sweepNow(world);
        clearRound();
        Collections.shuffle(ps);
        // spread the players out when only a few play
        List<Integer> spots = new ArrayList<>();
        int step = ps.size() <= 3 ? 4 : ps.size() <= 6 ? 2 : 1;
        for (int i = 0; i < capacity(); i += step) spots.add(i);
        phase = Phase.CAGE;
        countdown = CAGE_SECONDS;
        elapsed = now = 0;
        started = ps.size();
        for (int i = 0; i < ps.size(); i++) {
            Player p = ps.get(i);
            Fighter f = new Fighter(p.getUniqueId(), spots.get(i));
            queue.remove(p.getUniqueId());
            queueBars.values().forEach(p::hideBossBar);
            players.put(f.id, f);
            eu.theredline.core.Cages.build(plugin, p, cage(f.spot), (c, m) -> change(world.getBlockAt(c[0], c[1], c[2])).setType(m, false));
            p.closeInventory();
            plugin.cosmetics().stopMorph(p);
            p.teleport(cageTop(f.spot));
            p.getInventory().clear();
            p.setGameMode(GameMode.ADVENTURE);
            // nobody flies or is invulnerable in a round (lobby flight, a win celebration)
            p.setAllowFlight(false);
            p.setFlying(false);
            p.setInvulnerable(false);
            refresh(p);
            raiseHeart(p, f);
            title(p, "<light_purple>" + eu.theredline.core.PackIcons.title("PILLARS"), "<gray>" + theme.name, 300, 3000, 500);
            for (String line : Lang.lines(p, "pl.howto")) Text.msg(p, line);
            if (modifier != PlModifier.NONE) Lang.msg(p, "pl.modifier.msg", modifier.name(p), modifier.desc(p));
        }
        nexus = show(new Location(world, 0.5, Y + 2.5, 0.5), "pl_nexus", 1f);
        wellText = text(new Location(world, 0.5, Y + 4.1, 0.5), "<yellow>✦ <white>0<gray>/" + WELL_MAX);
        well = 0;
        wellNext = 10;
        // half of the islets from the start, the rest soon after
        for (int i = 0; i < isletAt.length; i++) isletAt[i] = i % 2 == 0 ? 4 : 22;
    }

    private void release() {
        phase = Phase.PLAYING;
        for (Player p : online()) eu.theredline.core.Cages.release(p);
        for (Fighter f : players.values()) for (int[] c : cage(f.spot)) change(world.getBlockAt(c[0], c[1], c[2])).setType(Material.AIR, false);
        for (Player p : living()) {
            Fighter f = fighter(p);
            p.setGameMode(GameMode.SURVIVAL);
            p.setFallDistance(0);
            f.softUntil = System.currentTimeMillis() + SOFT;
            modify(p);
            p.setHealth(maxHealth(p));
            PlData.Kit kit = PlData.get(plugin).of(p).kit;
            p.getInventory().addItem(new ItemStack(PlLoot.WOOL[f.spot], 16));
            for (ItemStack it : kit.items(to(p, f))) give(p, it);
            if (kit == PlData.Kit.SPARKY) f.sparks += 5;
            if (modifier == PlModifier.ARSENAL) {
                List<PlGear> epic = java.util.Arrays.stream(PlGear.values()).filter(g -> g.weapon && g.rarity == PlGear.Rarity.EPIC).toList();
                receive(p, f, to(p, f).gear(epic.get(rnd.nextInt(epic.size()))));
            }
            // the first delivery comes quickly
            nextWait(f);
            f.wait = 50;
            title(p, "<green><bold>" + Lang.t(p, "mg.go"), "<gray>" + t(p, "Klávesa <white>F</white> mění, co ti přijde", "Key <white>F</white> changes what you get"), 0, 2200, 500);
            Sfx.play(p, Sfx.GAME_START);
        }
    }

    double maxHealth(Player p) {
        var max = p.getAttribute(Attribute.MAX_HEALTH);
        return max != null ? max.getValue() : 20;
    }

    void heal(Player p, double by) {
        if (fighting(p)) p.setHealth(Math.min(maxHealth(p), p.getHealth() + by));
    }

    private void refresh(Player p) {
        for (PotionEffect e : p.getActivePotionEffects()) p.removePotionEffect(e.getType());
        p.setHealth(maxHealth(p));
        p.setFoodLevel(20);
        p.setSaturation(5);
        p.setExhaustion(0);
        p.setFireTicks(0);
        p.setFreezeTicks(0);
        p.setFallDistance(0);
        p.setExp(0);
        p.setLevel(0);
    }

    /** Whoever knocked this player down, if it was lately and they still fight. */
    private Player culprit(Fighter f) {
        Player k = f.lastHit == null || System.currentTimeMillis() - f.lastHitAt > 12_000 ? null : Bukkit.getPlayer(f.lastHit);
        return k != null && !f.lastHit.equals(f.id) && fighting(k) ? k : null;
    }

    private void die(Player p, boolean fell) {
        Fighter f = fighter(p);
        if (f == null || !f.alive) return;
        if (phase == Phase.PLAYING && f.heart) saved(p, f, fell);
        else out(p, f, fell);
    }

    /** The heart is whole: it breaks instead of its owner, who floats back down on their island. */
    private void saved(Player p, Fighter f, boolean fell) {
        Player by = culprit(f);
        boolean wanted = modifier == PlModifier.BOUNTY && p.equals(leader());
        shatter(f);
        powers.uncloak(p);
        int lost = f.sparks / 2;
        f.sparks -= lost;
        int level = f.sparks;
        refresh(p);
        p.setLevel(level);
        f.safeUntil = System.currentTimeMillis() + 5000;
        f.softUntil = System.currentTimeMillis() + 8000;
        f.lastHit = null;
        Location at = top(f.spot).add(0, 5, 0);
        for (int i = 0; i < 14 && !(at.getBlock().isPassable() && at.getBlock().getRelative(0, 1, 0).isPassable()); i++) at.add(0, 1, 0);
        p.setVelocity(new Vector());
        p.teleport(at);
        p.addPotionEffect(new PotionEffect(PotionEffectType.SLOW_FALLING, 70, 0, true, false));
        world.spawnParticle(Particle.TOTEM_OF_UNDYING, at, 50, 0.4, 0.8, 0.4, 0.3);
        p.playSound(at, Sound.ITEM_TOTEM_USE, 0.6f, 1.2f);
        title(p, "<red>❤ <white>" + t(p, "Srdce tě zachránilo", "Your heart saved you"), "<gray>" + t(p, "Podruhé už ne. Ztraceno jisker: ", "Not a second time. Sparks lost: ") + "<white>" + lost, 100, 2600, 400);
        if (by != null) {
            Fighter k = fighter(by);
            k.knocks++;
            reward(by, k, f, 2, wanted);
        }
        for (Player o : online()) o.sendMessage(Text.mm("<red>❤ <white>" + Disguise.shown(p) + "</white> <gray>"
                + (by == null ? t(o, "přišel o srdce, zbývá mu poslední život.", "lost their heart and is on the last life.")
                : t(o, "přišel o srdce, shodil ho", "lost their heart to") + " <white>" + Disguise.shown(by) + "</white><gray>.")));
    }

    /** What beating a rival brings: sparks, mastery of the weapon, missions. */
    private void reward(Player by, Fighter k, Fighter beaten, int sparks, boolean wanted) {
        k.sparks += sparks;
        PlData data = PlData.get(plugin);
        data.count(by, PlData.Mission.KILLS, 1);
        data.count(by, PlData.Mission.SPARKS, sparks);
        data.mastered(by, beaten.lastGear);
        Sfx.play(by, Sfx.KILL);
        if (wanted) {
            k.sparks += 6;
            Text.msg(by, "<gold><bold>" + t(by, "Shodil jsi vůdce!", "You took down the leader!") + "</bold> <yellow>+6 ✦");
            if (k.heart && k.level < 5) raise(by, k);
        }
    }

    private void out(Player p, Fighter f, boolean fell) {
        Player by = culprit(f);
        boolean wanted = modifier == PlModifier.BOUNTY && p.equals(leader());
        f.alive = false;
        f.outAt = elapsed;
        f.heart = false;
        if (!f.broken) shatter(f);
        unmodify(p);
        p.getInventory().clear();
        p.setAllowFlight(false);
        refresh(p);
        p.setGameMode(GameMode.SPECTATOR);
        p.teleport(new Location(world, 0.5, Y + 12, 0.5, 0, 60));
        title(p, Lang.t(p, "mg.dead"), Lang.t(p, "queue.spectating"), 200, 3000, 800);
        if (by != null) {
            Fighter k = fighter(by);
            k.kills++;
            reward(by, k, f, 3, wanted);
            plugin.gameCoins(by, 6, Lang.t(by, "reason.kill"));
            Sfx.play(by, Sfx.COIN, 1f, 1f);
        }
        int left = aliveCount();
        for (Player o : online()) {
            String msg = by != null ? Lang.t(o, fell ? "pl.death.fell.by" : "pl.death.by", Disguise.shown(p), Disguise.shown(by)) : Lang.t(o, fell ? "pl.death.fell" : "pl.death", Disguise.shown(p));
            o.sendMessage(Text.mm(msg + " <dark_gray>(" + Lang.t(o, "mg.left", left) + ")"));
        }
        checkWin();
    }

    private void checkWin() {
        if (phase != Phase.PLAYING && phase != Phase.CAGE) return;
        List<UUID> left = players.values().stream().filter(f -> f.alive && Bukkit.getPlayer(f.id) != null).map(f -> f.id).toList();
        // (who started counts: when one of two leaves, the other has won)
        if (left.size() <= 1 && started > 1) endGame(left.isEmpty() ? null : left.get(0));
        else if (left.isEmpty()) endGame(null);
    }

    /** Nobody fell for too long: whoever did the most wins. */
    private void timeUp() {
        Comparator<Player> best = Comparator.comparingInt((Player p) -> fighter(p).kills * 2 + fighter(p).knocks).thenComparingInt(p -> fighter(p).hearts)
                .thenComparingInt(p -> fighter(p).level).thenComparingDouble(Player::getHealth);
        List<Player> l = new ArrayList<>(living());
        l.sort(best.reversed());
        endGame(l.isEmpty() || l.size() > 1 && best.compare(l.get(0), l.get(1)) == 0 ? null : l.get(0).getUniqueId());
    }

    private void endGame(UUID winner) {
        phase = Phase.ENDING;
        endTimer = 8;
        Player w = winner == null ? null : Bukkit.getPlayer(winner);
        for (Player p : online()) {
            Fighter f = fighter(p);
            boolean won = p.getUniqueId().equals(winner);
            unmodify(p);
            p.sendActionBar(Component.empty());
            String title = w == null ? Lang.t(p, "bw.draw") : won ? Lang.t(p, "bw.victory") : Lang.t(p, "bw.gameover");
            String sub = w == null ? "" : Lang.t(p, "mg.winner", Disguise.shown(w));
            title(p, title, sub, 300, 5000, 800);
            if (won) { Sfx.play(p, Sfx.VICTORY); plugin.victory().winner(p, "pl", mode(), () -> endTimer = 1); }
            else p.playSound(p.getLocation(), Sound.ENTITY_WITHER_DEATH, 0.7f, 1f);
            Text.msg(p, "<dark_gray>-----------------------------------");
            Text.msg(p, title + (sub.isEmpty() ? "" : " <gray>- " + sub));
            pay(p, f, won);
            Text.msg(p, "<dark_gray>-----------------------------------");
            if (won) {
                p.setGameMode(GameMode.ADVENTURE);
                p.setAllowFlight(true);
                p.setInvulnerable(true);
                for (int i = 0; i < 3; i++) world.spawn(p.getLocation().add(0, 1, 0), org.bukkit.entity.Firework.class);
            }
        }
        plugin.dataStore().markDirty();
    }

    /** What the round was worth: statistics, coins, experience. Once for everyone, also for who leaves after being knocked out. */
    private void pay(Player p, Fighter f, boolean won) {
        if (f.paid) return;
        f.paid = true;
        eu.theredline.core.PlayerData d = plugin.data(p);
        d.plGames++;
        d.plKills += f.kills;
        if (won) d.plWins++;
        plugin.dataStore().markDirty();
        PlData data = PlData.get(plugin);
        PlData.Stats s = data.of(p);
        s.rounds++;
        s.kills += f.kills + f.knocks;
        s.hearts += f.hearts;
        s.lucky += f.lucky;
        if (won) {
            s.wins++;
            s.best = Math.max(s.best, ++s.streak);
        } else s.streak = 0;
        int time = Math.min(60, (f.outAt < 0 ? elapsed : f.outAt) / 5);
        int xp = 20 + time + f.kills * 25 + f.knocks * 12 + f.hearts * 20 + f.lucky * 5 + (won ? 80 : 0);
        Text.msg(p, "<gray>" + t(p, "Shození: ", "Knocked off: ") + "<white>" + (f.kills + f.knocks) + "  <gray>" + t(p, "Srdce: ", "Hearts: ") + "<white>" + f.hearts + "  <gray>Lucky: <white>" + f.lucky);
        data.addXp(p, xp);
        Text.msg(p, "<light_purple>+" + xp + " XP  <gray>" + t(p, "úroveň ", "level ") + "<white>" + s.level() + "  " + PlMenus.xpLine(s));
        data.count(p, PlData.Mission.ROUNDS, 1);
        if (won) data.count(p, PlData.Mission.WIN, 1);
        data.changed();
        if (won) plugin.reward(p, "pl-win", 20, 80, 25, Lang.t(p, "reason.victory"));
        else plugin.gameCoins(p, 15, Lang.t(p, "reason.participation"));
    }

    private void finish() {
        for (Player p : online()) {
            p.setFlying(false);
            free(p);
            plugin.lobby().sendToLobby(p, true);
        }
        resetMap();
        modifier = PlModifier.NONE;
        phase = Phase.IDLE;
    }

    private void free(Player p) {
        unmodify(p);
        p.setInvulnerable(false);
        p.setAllowFlight(false);
        p.setExp(0);
        p.setLevel(0);
    }

    public void leaveGame(Player p) {
        Fighter f = players.get(p.getUniqueId());
        if (f == null) return;
        if (f.alive && (phase == Phase.PLAYING || phase == Phase.CAGE)) out(p, f, true);
        else if (phase == Phase.PLAYING) pay(p, f, false);
        players.remove(p.getUniqueId());
        free(p);
        plugin.lobby().sendToLobby(p, true);
        checkWin();
    }

    public void shutdown() {
        for (Player p : online()) {
            p.setFlying(false);
            free(p);
            p.teleport(plugin.lobby().spawn());
        }
        resetMap();
        PlData.get(plugin).save();
    }

    // ---------------------------------------------------------------- map reset

    Block change(Block b) {
        original.putIfAbsent(PlMaps.key(b.getX(), b.getY(), b.getZ()), b.getBlockData().clone());
        return b;
    }

    private void remember(BlockState before) {
        original.putIfAbsent(PlMaps.key(before.getX(), before.getY(), before.getZ()), before.getBlockData().clone());
    }

    /** A block put there by a player or a gadget: it can be broken again. */
    void place(Block b, BlockData d) {
        change(b).setBlockData(d, false);
        built(b);
    }

    private void built(Block b) {
        long k = PlMaps.key(b.getX(), b.getY(), b.getZ());
        placed.remove(k);
        placed.put(k, now);
    }

    void unplace(Block b) {
        if (placed.remove(PlMaps.key(b.getX(), b.getY(), b.getZ())) != null) change(b).setType(Material.AIR, false);
    }

    boolean canPlace(int x, int y, int z) {
        double d = Math.hypot(x, z);
        if (y > BUILD_TOP || y < VOID_Y || d > EDGE || collapsing && d > Math.min(EDGE, edge()) - 0.5 && d > 2.3) return false;
        // the well stays open to everyone
        return y <= Y || Math.abs(x) > 1 || Math.abs(z) > 1;
    }

    void breakPlaced(Location at, double r) {
        int n = (int) Math.ceil(r);
        for (int dx = -n; dx <= n; dx++) for (int dy = -n; dy <= n; dy++) for (int dz = -n; dz <= n; dz++) {
            if (dx * dx + dy * dy + dz * dz > r * r) continue;
            Block b = at.getBlock().getRelative(dx, dy, dz);
            if (!placed.containsKey(PlMaps.key(b.getX(), b.getY(), b.getZ()))) continue;
            world.spawnParticle(Particle.BLOCK, b.getLocation().add(0.5, 0.5, 0.5), 4, 0.3, 0.3, 0.3, 0, b.getBlockData());
            unplace(b);
        }
    }

    private void clearRound() {
        powers.clear();
        players.clear();
        placed.clear();
        lucky.clear();
        hearts.clear();
        columns = List.of();
        reach = new double[0];
        column = 0;
        collapsing = false;
        nexus = null;
        wellText = null;
        for (Entity e : props) e.remove();
        props.clear();
    }

    private void resetMap() {
        clearRound();
        if (world == null) return;
        for (Entity e : world.getEntities())
            if (e instanceof Item || e instanceof TNTPrimed || e instanceof Projectile || e instanceof FallingBlock || e instanceof org.bukkit.entity.ExperienceOrb || e instanceof Display) e.remove();
        original.forEach((k, d) -> world.getBlockAt(PlMaps.x(k), PlMaps.y(k), PlMaps.z(k)).setBlockData(d, false));
        original.clear();
        // (when the server is stopping the recorded changes are undone already)
        if (plugin.isEnabled() && sweeps.stream().noneMatch(s -> s.w.equals(world))) sweeps.add(new Sweep(world, theme));
    }

    // ---------------------------------------------------------------- scoreboard

    private void sidebar(Player p) {
        Fighter f = fighter(p);
        List<String> lines = new ArrayList<>();
        if (phase == Phase.CAGE) lines.add("@lock " + Lang.t(p, "mg.sb.start") + "\t<yellow>" + countdown + " s");
        else if (elapsed < collapseAt()) lines.add("@hourglass " + Lang.t(p, "pl.sb.border") + "\t<yellow>" + Text.mmss(collapseAt() - elapsed));
        else lines.add("@hourglass " + Lang.t(p, "mg.ev.end") + "\t<red>" + Text.mmss(collapseAt() + OVERTIME - elapsed));
        lines.add(" ");
        lines.add(Lang.t(p, "mg.sb.alive", aliveCount()));
        if (f != null) {
            lines.add("@boot " + t(p, "Shození", "Knocked off") + "\t<green>" + (f.kills + f.knocks));
            if (f.alive) {
                lines.add("@spark " + t(p, "Jiskry", "Sparks") + "\t<yellow>" + f.sparks + (f.heart && f.level < 5 ? eu.theredline.core.Boards.DIM + "/" + COST[f.level - 1] : ""));
                lines.add("@heart " + t(p, "Srdce", "Heart") + "\t" + (f.broken ? "<gray>" + t(p, "rozbité", "broken") : !f.heart ? "<gray>" + t(p, "zhaslé", "gone out") : "{i:heart}".repeat(f.level) + "{i:heart0}".repeat(5 - f.level)));
            }
        }
        if (modifier != PlModifier.NONE) lines.add(Lang.t(p, "pl.sb.modifier", modifier.name(p)));
        eu.theredline.core.Boards.gameBoard(p, eu.theredline.core.SideLook.PILLARS, theme.name + (id > 1 ? " #" + id : ""), lines);
    }

    // ---------------------------------------------------------------- hits

    private boolean inArena(Entity e) {
        return world != null && e.getWorld().equals(world);
    }

    Fighter fighter(Player p) {
        return players.get(p.getUniqueId());
    }

    boolean fighting(Player p) {
        Fighter f = phase == Phase.PLAYING ? players.get(p.getUniqueId()) : null;
        return f != null && f.alive;
    }

    /** Can be hit: in the round and not just saved by their heart. */
    boolean target(Player p) {
        return fighting(p) && inArena(p) && fighter(p).safeUntil < System.currentTimeMillis();
    }

    List<Player> rivals(Player p) {
        return living().stream().filter(o -> !o.equals(p) && target(o)).toList();
    }

    void mark(Player by, Player to, PlGear gear) {
        Fighter f = fighter(to);
        if (f == null || by.equals(to)) return;
        f.lastHit = by.getUniqueId();
        f.lastHitAt = System.currentTimeMillis();
        f.lastGear = gear;
    }

    /** Damage from a skill. False when it did nothing or knocked them out, so nothing more should happen to them. */
    boolean hurt(Player by, Player to, double damage, PlGear gear) {
        if (!fighting(by) || !target(to)) return false;
        boolean was = skill;
        PlGear wasGear = skillGear;
        skill = true;
        skillGear = gear;
        try {
            to.setNoDamageTicks(0);
            to.damage(damage, by);
        } finally {
            skill = was;
            skillGear = wasGear;
        }
        return target(to);
    }

    void push(Player by, Player to, Vector v, PlGear gear) {
        if (!target(to)) return;
        mark(by, to, gear);
        launch(to, v);
    }

    void launch(Player p, Vector v) {
        plugin.antiCheat().exempt(p, 1500);
        p.setFallDistance(0);
        p.setVelocity(v);
    }

    void recharge(Player p, PlGear gear, int ticks) {
        for (ItemStack it : p.getInventory().getContents()) if (PlGear.of(it) == gear) {
            p.setCooldown(it, ticks);
            return;
        }
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onDamage(EntityDamageEvent e) {
        if (!(e.getEntity() instanceof Player p) || !inArena(p)) return;
        if (!fighting(p) || !target(p)) {
            e.setCancelled(true);
            return;
        }
        Fighter f = fighter(p);
        Player by = null;
        if (e instanceof EntityDamageByEntityEvent ed) {
            // (what balls do is decided where they land)
            if (ed.getDamager() instanceof org.bukkit.entity.Snowball || ed.getDamager() instanceof org.bukkit.entity.Egg || ed.getDamager() instanceof org.bukkit.entity.Firework) {
                e.setCancelled(true);
                return;
            }
            by = ed.getDamager() instanceof Player a ? a : ed.getDamager() instanceof Projectile pr && pr.getShooter() instanceof Player s ? s
                    : ed.getDamager() instanceof TNTPrimed tnt && tnt.getSource() instanceof Player s ? s : null;
            if (by != null && !by.equals(p)) {
                if (!fighting(by)) {
                    e.setCancelled(true);
                    return;
                }
                fighter(by).safeUntil = 0;
                powers.uncloak(by);
                PlGear gear = skill ? skillGear : ed.getDamager() instanceof Player ? PlGear.of(by.getInventory().getItemInMainHand()) : null;
                mark(by, p, gear);
                if (!skill && gear != null) e.setDamage(powers.hit(by, p, gear, e.getDamage()));
                if (modifier == PlModifier.GLASS_CANNON) e.setDamage(e.getDamage() * 1.5);
            } else by = null;
        }
        if (e.getCause() == EntityDamageEvent.DamageCause.FALL && System.currentTimeMillis() < f.softUntil) {
            f.softUntil = 0;
            e.setCancelled(true);
            return;
        }
        e.setCancelled(false);
        double real = Math.min(p.getHealth(), e.getFinalDamage());
        if (by != null && modifier == PlModifier.VAMPIRE) heal(by, real * 0.4);
        if (p.getHealth() + p.getAbsorptionAmount() - e.getFinalDamage() <= 0 || p.getHealth() - e.getFinalDamage() <= 0) {
            e.setCancelled(true);
            die(p, e.getCause() == EntityDamageEvent.DamageCause.FALL || e.getCause() == EntityDamageEvent.DamageCause.VOID);
        }
    }

    /** Our thrown things do their own; a snowball or an egg pushes the one it hits like a light punch. */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onThrowHit(ProjectileHitEvent e) {
        if (!inArena(e.getEntity()) || phase != Phase.PLAYING) return;
        Player hit = e.getHitEntity() instanceof Player h && target(h) ? h : null;
        if (powers.landed(e.getEntity(), hit) || hit == null) return;
        if (!(e.getEntity() instanceof org.bukkit.entity.Snowball || e.getEntity() instanceof org.bukkit.entity.Egg)) return;
        if (!(e.getEntity().getShooter() instanceof Player s) || s.equals(hit) || !fighting(s)) return;
        Vector dir = e.getEntity().getVelocity().setY(0);
        if (dir.lengthSquared() < 1.0E-4) return;
        push(s, hit, hit.getVelocity().add(dir.normalize().multiply(0.5)).setY(0.36), null);
        hit.playHurtAnimation(0);
    }

    // ---------------------------------------------------------------- clicks

    @EventHandler(priority = EventPriority.HIGH)
    public void onInteract(PlayerInteractEvent e) {
        Player p = e.getPlayer();
        if (!inArena(p) || !isPlaying(p)) return;
        if (!fighting(p)) {
            e.setCancelled(true);
            return;
        }
        Block b = e.getClickedBlock();
        Long key = b == null ? null : (Long) PlMaps.key(b.getX(), b.getY(), b.getZ());
        Fighter f = fighter(p), heart = key == null ? null : hearts.get(key);
        if (e.getAction() == Action.LEFT_CLICK_BLOCK) {
            Luck l = lucky.get(key);
            if (l != null) {
                e.setCancelled(true);
                open(p, b, l);
            } else if (heart != null) {
                e.setCancelled(true);
                if (heart != f) strikeHeart(p, heart);
                else say(p, "<yellow>" + t(p, "Pravým klikem srdce vylepšíš.", "Right-click to upgrade your heart."));
            } else if (powers.hitTurret(p, b)) e.setCancelled(true);
            return;
        }
        if (e.getAction() != Action.RIGHT_CLICK_BLOCK && e.getAction() != Action.RIGHT_CLICK_AIR) return;
        PlGear gear = PlGear.of(e.getItem());
        if (heart != null && (heart == f || gear == null)) {
            e.setCancelled(true);
            if (e.getHand() != EquipmentSlot.HAND) return;
            if (heart == f) upgrade(p, f);
            else say(p, "<red>" + t(p, "Cizí srdce: rozbij ho levým klikem!", "A rival's heart: hit it with the left button!"));
            return;
        }
        if (gear == null) return;
        e.setCancelled(true);
        ItemStack it = e.getItem();
        if (p.hasCooldown(it) || !powers.use(p, gear, b, e.getBlockFace())) return;
        if (gear.cooldown > 0) p.setCooldown(it, (int) Math.round(gear.cooldown * 20));
        if (gear.weapon) {
            f.safeUntil = 0;
            PlData.get(plugin).count(p, PlData.Mission.ABILITIES, 1);
            return;
        }
        PlData.get(plugin).count(p, PlData.Mission.GADGETS, 1);
        it.setAmount(it.getAmount() - 1);
        if (e.getHand() != null) p.getInventory().setItem(e.getHand(), it.getAmount() <= 0 ? null : it);
    }

    // ---------------------------------------------------------------- rules

    @EventHandler(priority = EventPriority.HIGH)
    public void onPlace(BlockPlaceEvent e) {
        Player p = e.getPlayer();
        if (!inArena(p)) return;
        Block b = e.getBlock();
        if (!fighting(p)) {
            if (p.getGameMode() != GameMode.CREATIVE) e.setCancelled(true);
            return;
        }
        if (!canPlace(b.getX(), b.getY(), b.getZ()) || PlGear.of(e.getItemInHand()) != null) {
            e.setCancelled(true);
            return;
        }
        e.setCancelled(false);
        if (e instanceof BlockMultiPlaceEvent m) m.getReplacedBlockStates().forEach(this::remember);
        else remember(e.getBlockReplacedState());
        PlLoot.Lucky l = PlLoot.Lucky.of(e.getItemInHand());
        if (l != null) putLucky(b, l, -1);
        else built(b);
    }

    /** Only what players put there can be broken: the islands stay the same for everyone. */
    @EventHandler(priority = EventPriority.HIGH)
    public void onBreak(BlockBreakEvent e) {
        Player p = e.getPlayer();
        if (!inArena(p) || p.getGameMode() == GameMode.CREATIVE && !isPlaying(p)) return;
        Block b = e.getBlock();
        if (!fighting(p) || !placed.containsKey(PlMaps.key(b.getX(), b.getY(), b.getZ()))) {
            e.setCancelled(true);
            return;
        }
        e.setCancelled(false);
        e.setExpToDrop(0);
        change(b);
        placed.remove(PlMaps.key(b.getX(), b.getY(), b.getZ()));
        // the block comes back to whoever broke it instead of falling into the void
        e.setDropItems(false);
        if (b.getType().isItem() && b.getType() != Material.COBWEB && b.getType() != Material.LIGHT_BLUE_STAINED_GLASS) p.getInventory().addItem(new ItemStack(b.getType()));
    }

    private void onlyPlaced(List<Block> l) {
        l.removeIf(b -> !placed.containsKey(PlMaps.key(b.getX(), b.getY(), b.getZ())));
        for (Block b : l) {
            change(b);
            placed.remove(PlMaps.key(b.getX(), b.getY(), b.getZ()));
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onExplode(EntityExplodeEvent e) {
        if (!inArena(e.getEntity())) return;
        onlyPlaced(e.blockList());
        e.setYield(0);
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onBlockExplode(BlockExplodeEvent e) {
        if (!e.getBlock().getWorld().equals(world)) return;
        onlyPlaced(e.blockList());
        e.setYield(0);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onFlow(BlockFromToEvent e) {
        Block to = e.getToBlock();
        if (!to.getWorld().equals(world)) return;
        // the map's own water stands still, and what players pour doesn't run out over the scenery
        if (phase != Phase.PLAYING || to.getY() < VOID_Y || Math.hypot(to.getX(), to.getZ()) > EDGE) e.setCancelled(true);
        else change(to);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onForm(BlockFormEvent e) {
        if (e.getBlock().getWorld().equals(world)) change(e.getBlock());
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onEntityBlock(EntityChangeBlockEvent e) {
        if (!e.getBlock().getWorld().equals(world)) return;
        if (e.getEntity() instanceof FallingBlock) e.setCancelled(true);
        else change(e.getBlock());
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onBucket(PlayerBucketEmptyEvent e) {
        if (!inArena(e.getPlayer())) return;
        Block b = e.getBlock();
        if (!fighting(e.getPlayer()) || !canPlace(b.getX(), b.getY(), b.getZ())) e.setCancelled(true);
        else change(b);
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onFill(PlayerBucketFillEvent e) {
        if (!inArena(e.getPlayer())) return;
        Block b = e.getBlock();
        // only water a player poured, not the map's
        if (!fighting(e.getPlayer()) || !original.containsKey(PlMaps.key(b.getX(), b.getY(), b.getZ()))) e.setCancelled(true);
    }

    @EventHandler
    public void onMove(PlayerMoveEvent e) {
        Player p = e.getPlayer();
        if (!inArena(p) || e.getTo().getY() > VOID_Y || p.getGameMode() == GameMode.CREATIVE) return;
        Fighter f = fighter(p);
        if (fighting(p)) die(p, true);
        else if (phase == Phase.CAGE && f != null) p.teleport(cageTop(f.spot));
        else if (p.getGameMode() != GameMode.SPECTATOR || e.getTo().getY() < VOID_Y - 15) p.teleport(new Location(world, 0.5, Y + 12, 0.5));
    }

    @EventHandler
    public void onCraft(CraftItemEvent e) {
        if (inArena(e.getWhoClicked()) && !(e.getWhoClicked() instanceof Player p && fighting(p))) e.setCancelled(true);
    }

    @EventHandler
    public void onDrop(PlayerDropItemEvent e) {
        if (inArena(e.getPlayer()) && !fighting(e.getPlayer())) e.setCancelled(true);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        Player p = e.getPlayer();
        queue.remove(p.getUniqueId());
        modVotes.remove(p.getUniqueId());
        queueBars.values().forEach(p::hideBossBar);
        Fighter f = players.get(p.getUniqueId());
        if (f == null) return;
        free(p);
        for (PotionEffect x : p.getActivePotionEffects()) p.removePotionEffect(x.getType());
        if (f.alive && (phase == Phase.PLAYING || phase == Phase.CAGE)) {
            // whoever knocked them off the edge a moment ago still gets it
            Player by = p.getLocation().getY() < Y - 3 ? culprit(f) : null;
            f.alive = false;
            if (by != null) {
                fighter(by).kills++;
                reward(by, fighter(by), f, 3, false);
                plugin.gameCoins(by, 6, Lang.t(by, "reason.kill"));
            }
            if (!f.broken) shatter(f);
            for (Player o : online()) if (!o.equals(p)) Lang.msg(o, "mg.quit", Disguise.shown(p));
        } else if (phase == Phase.PLAYING) pay(p, f, false);
        players.remove(p.getUniqueId());
        Bukkit.getScheduler().runTask(plugin, this::checkWin);
    }
}
