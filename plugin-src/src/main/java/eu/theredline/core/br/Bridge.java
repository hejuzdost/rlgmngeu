package eu.theredline.core.br;

import eu.theredline.core.Items;
import eu.theredline.core.Lang;
import eu.theredline.core.PlayerData;
import eu.theredline.core.RedlineCore;
import eu.theredline.core.Sfx;
import eu.theredline.core.Sidebar;
import eu.theredline.core.Text;
import eu.theredline.core.ttt.VoidGenerator;
import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Difficulty;
import org.bukkit.GameMode;
import org.bukkit.GameRules;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.WorldCreator;
import org.bukkit.attribute.Attribute;
import org.bukkit.block.Block;
import org.bukkit.block.BlockState;
import org.bukkit.block.data.BlockData;
import org.bukkit.command.CommandSender;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Arrow;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Item;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityShootBowEvent;
import org.bukkit.event.entity.FoodLevelChangeEvent;
import org.bukkit.event.entity.ProjectileHitEvent;
import org.bukkit.event.inventory.CraftItemEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerPortalEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.inventory.meta.LeatherArmorMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.potion.PotionEffect;

import java.time.Duration;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

/**
 * The Bridge: red against blue, Solos (1v1) or Duos (2v2), on two islands joined by a bridge. Jump into the
 * other team's goal to score; after every goal everybody goes back to their cages. First to five
 * goals wins (or the most goals after 15 minutes). Blocks can be placed and broken in the middle;
 * the map is put back after the game.
 */
public final class Bridge implements Listener, eu.theredline.core.Arena {
    public enum Phase { IDLE, COUNTDOWN, CAGE, PLAYING, ENDING }

    public enum Team {
        RED("<red>", NamedTextColor.RED, Color.fromRGB(0xC8202A), "red", -1, -90f),
        BLUE("<blue>", NamedTextColor.BLUE, Color.fromRGB(0x2A4BD0), "blue", 1, 90f);

        public final String tag, block;
        final NamedTextColor color;
        final Color armor;
        /** -1 = the west island, 1 = the east island. */
        final int side;
        final float yaw;

        Team(String tag, NamedTextColor color, Color armor, String block, int side, float yaw) {
            this.tag = tag;
            this.color = color;
            this.armor = armor;
            this.block = block;
            this.side = side;
            this.yaw = yaw;
        }

        Team other() {
            return this == RED ? BLUE : RED;
        }

        public String key() {
            return "br.team." + name().toLowerCase();
        }
    }

    /** The maps: same islands and bridge (same game), different scenery. */
    public enum Theme {
        DIVIDE("Crimson Divide", "bridge_arena", 6000),
        FOREST("Whispering Woods", "bridge_forest", 6000),
        CITY("Neon City", "bridge_city", 14000);

        public final String name, world;
        final long time;

        Theme(String name, String world, long time) {
            this.name = name;
            this.world = world;
            this.time = time;
        }
    }

    public static final String WORLD = "bridge_arena", NAME = "Crimson Divide";
    private static final int Y = 64, VOID_Y = Y - 14, GOALS_TO_WIN = 5, MAX_SECONDS = 15 * 60, CAGE_SECONDS = 3, VERSION = 2;
    /** Where blocks may be placed and broken: the middle, between the islands. */
    private static final int BUILD_X = 21, BUILD_Z = 10, BUILD_LOW = Y - 6, BUILD_HIGH = Y + 7;

    private final RedlineCore plugin;
    /** Which server (game instance) this is: 1 uses the plain world names, 2-5 add "_2" etc. */
    private final int id;
    private World world;
    private Theme theme = Theme.DIVIDE;
    private final Map<Theme, World> worlds = new EnumMap<>(Theme.class);
    private int mapIndex;
    private Phase phase = Phase.IDLE;
    private int countdown, elapsed, endTimer;

    /** Players per team: 1 Solos, 2 Duos. */
    private int teamSize = 1;
    /** Joined from the Duels lobby (The Bridge is a Duels mode): they go back there afterwards. */
    private final java.util.Set<UUID> fromDuels = new java.util.HashSet<>();

    /** Back to the Duels lobby a tick later, unless they are already waiting for or playing something else. */
    private void backToDuels(Player p) {
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (!p.isOnline() || plugin.victory().holds(p) || plugin.busy(p) || plugin.inAnyQueue(p)) return;
            plugin.duels().toggle(p);
        });
    }
    private final LinkedHashSet<UUID> queue = new LinkedHashSet<>();
    private final Map<UUID, Team> team = new LinkedHashMap<>();
    private final Map<Team, Integer> score = new EnumMap<>(Team.class);
    private final Map<UUID, Integer> kills = new HashMap<>(), goals = new HashMap<>();
    private final Map<UUID, UUID> lastHit = new HashMap<>();
    private final Map<UUID, Long> lastHitAt = new HashMap<>();
    /** Original block data of everything changed during the game. */
    private final Map<Long, BlockData> original = new HashMap<>();
    private final Map<Lang.Language, BossBar> bars = new EnumMap<>(Lang.Language.class);

    public Bridge(RedlineCore plugin) {
        this(plugin, 1);
    }

    public Bridge(RedlineCore plugin, int id) {
        this.plugin = plugin;
        this.id = id;
        for (Lang.Language l : Lang.Language.values())
            bars.put(l, BossBar.bossBar(Component.empty(), 0f, BossBar.Color.RED, BossBar.Overlay.PROGRESS));
    }

    public static boolean isWorld(String name) {
        return name.startsWith("bridge_");
    }

    public int waiting() { return queue.size(); }
    public boolean open() { return phase == Phase.IDLE || phase == Phase.COUNTDOWN; }
    @Override public int startsIn() { return phase == Phase.COUNTDOWN ? countdown : -1; }
    public int capacity() { return max(); }
    public int id() { return id; }

    // ---------------------------------------------------------------- the maps

    public void start() {
        for (Theme t : Theme.values()) worlds.put(t, load(t));
        useMap(0);
        Bukkit.getScheduler().runTaskTimer(plugin, this::second, 20L, 20L);
    }

    private World load(Theme t) {
        World w = new WorldCreator(eu.theredline.core.MapEdits.restore(t.world + (id > 1 ? "_" + id : ""))).generator(new VoidGenerator()).generateStructures(false).createWorld();
        w.setGameRule(GameRules.ADVANCE_TIME, false);
        w.setGameRule(GameRules.ADVANCE_WEATHER, false);
        w.setGameRule(GameRules.SPAWN_MOBS, false);
        w.setGameRule(GameRules.SPAWN_MONSTERS, false);
        w.setGameRule(GameRules.SPAWN_PHANTOMS, false);
        w.setGameRule(GameRules.SPAWN_PATROLS, false);
        w.setGameRule(GameRules.SPAWN_WANDERING_TRADERS, false);
        w.setGameRule(GameRules.MOB_GRIEFING, false);
        w.setGameRule(GameRules.RANDOM_TICK_SPEED, 0);
        w.setGameRule(GameRules.FIRE_SPREAD_RADIUS_AROUND_PLAYER, 0);
        w.setGameRule(GameRules.SHOW_DEATH_MESSAGES, false);
        w.setGameRule(GameRules.SHOW_ADVANCEMENT_MESSAGES, false);
        w.setGameRule(GameRules.IMMEDIATE_RESPAWN, true);
        w.setGameRule(GameRules.FALL_DAMAGE, false);
        w.setDifficulty(Difficulty.NORMAL);
        w.setTime(t.time);
        w.setStorm(false);
        w.setSpawnLocation(0, Y + 15, 0);
        NamespacedKey key = new NamespacedKey(plugin, "bridge_version"), dirty = new NamespacedKey(plugin, "bridge_dirty");
        Integer built = w.getPersistentDataContainer().get(key, PersistentDataType.INTEGER);
        if (built == null || built != VERSION || w.getPersistentDataContainer().has(dirty, PersistentDataType.BYTE)) {
            long ms = System.currentTimeMillis();
            world = w;
            theme = t;
            build();
            w.getPersistentDataContainer().set(key, PersistentDataType.INTEGER, VERSION);
            w.getPersistentDataContainer().remove(dirty);
            w.save();
            plugin.getLogger().info("Built The Bridge map " + t.name + " (#" + id + ") in " + (System.currentTimeMillis() - ms) + " ms");
        }
        return w;
    }

    private void useMap(int index) {
        mapIndex = index;
        theme = Theme.values()[Math.floorMod(index, Theme.values().length)];
        world = worlds.get(theme);
    }

    private final eu.theredline.core.MapVote votes = new eu.theredline.core.MapVote();

    public eu.theredline.core.MapVote votes() { return votes; }

    public java.util.Collection<UUID> voters() { return queue; }

    public String[] mapNames() { return java.util.Arrays.stream(Theme.values()).map(t -> t.name).toArray(String[]::new); }

    public org.bukkit.Material[] mapIcons() { return new org.bukkit.Material[]{org.bukkit.Material.RED_TERRACOTTA, org.bukkit.Material.OAK_SAPLING, org.bukkit.Material.CYAN_CONCRETE}; }

    /** The map being played, or the next one while players wait. */
    public String mapName() {
        if (phase == Phase.IDLE || phase == Phase.COUNTDOWN) return Theme.values()[votes.leader(Theme.values().length, mapIndex + 1, queue)].name;
        return theme.name;
    }

    private void put(int x, int y, int z, String s) {
        world.getBlockAt(x, y, z).setBlockData(Bukkit.createBlockData(s.contains(":") ? s : "minecraft:" + s), false);
    }

    private static int goalX(Team t) {
        return t.side * 33;
    }

    private Location spawn(Team t) {
        return new Location(world, t.side * 25 + 0.5, Y + 1, 0.5, t.yaw, 0);
    }

    /** A player's own spot in the team's cage: in Duos the two stand side by side. */
    private Location spawn(Player p) {
        Team t = team.get(p.getUniqueId());
        Location l = spawn(t);
        if (teamSize < 2) return l;
        int slot = 0;
        for (var en : team.entrySet()) {
            if (en.getKey().equals(p.getUniqueId())) break;
            if (en.getValue() == t) slot++;
        }
        return l.add(0, 0, slot % 2 == 0 ? -1 : 1);
    }

    /** The glass cage at the team spawn (wider in Duos, a place for each). */
    private List<int[]> cage(Team t) {
        List<int[]> l = new ArrayList<>();
        int sx = t.side * 25, wide = teamSize > 1 ? 2 : 1;
        for (int dx = -1; dx <= 1; dx++) for (int dz = -wide; dz <= wide; dz++) {
            for (int y = Y + 1; y <= Y + 3; y++) if (dx != 0 || Math.abs(dz) == wide) l.add(new int[]{sx + dx, y, dz});
            l.add(new int[]{sx + dx, Y + 4, dz});
        }
        return l;
    }

    private final java.util.Random rnd = new java.util.Random(64);

    private void build() {
        // clear the area first
        for (int x = -60; x <= 60; x++) for (int z = -24; z <= 24; z++) for (int y = Y - 25; y <= Y + 40; y++) {
            Block b = world.getBlockAt(x, y, z);
            if (!b.getType().isAir()) b.setType(Material.AIR, false);
        }
        for (Team t : Team.values()) base(t);
        // the bridge: one block wide, red half, white middle, blue half, no island in the middle (the same on every map)
        for (int x = -20; x <= 20; x++) {
            put(x, Y, 0, x < 0 ? "red_terracotta" : x > 0 ? "blue_terracotta" : "white_terracotta");
            if (Math.abs(x) % 4 == 2) put(x, Y - 1, 0, theme == Theme.FOREST ? "oak_log[axis=y]" : theme == Theme.CITY ? "iron_block" : "stone_bricks");
        }
    }

    private void middleDivide() {
        for (int x = -3; x <= 3; x++) for (int z = -4; z <= 4; z++) {
            double d = Math.hypot(x, z * 0.8);
            if (d > 3.6) continue;
            put(x, Y, z, d < 1.2 ? "chiseled_quartz_block" : "white_concrete");
            put(x, Y - 1, z, "quartz_bricks");
            if (d < 2.2) put(x, Y - 2, z, "quartz_bricks");
        }
        for (int[] l : new int[][]{{0, 4}, {0, -4}}) {
            put(l[0], Y + 1, l[1], "quartz_pillar");
            put(l[0], Y + 2, l[1], "lantern");
        }
    }

    /** A mossy islet with a stump and two little trees beside the bridge. */
    private void middleForest() {
        for (int x = -4; x <= 4; x++) for (int z = -5; z <= 5; z++) {
            double d = Math.hypot(x, z * 0.8);
            if (d > 4.4 || Math.abs(z) <= 1) continue;
            put(x, Y, z, rnd.nextInt(4) == 0 ? "moss_block" : "grass_block");
            for (int k = 1; k <= 1 + (int) (4.4 - d); k++) put(x, Y - k, z, k == 1 ? "dirt" : "stone");
            if (rnd.nextInt(5) == 0 && d > 1.5) put(x, Y + 1, z, rnd.nextBoolean() ? "fern" : rnd.nextBoolean() ? "red_mushroom" : "dandelion");
        }
        for (int z : new int[]{-4, 4}) world.generateTree(new Location(world, 0, Y + 1, z), org.bukkit.TreeType.TREE);
        put(2, Y + 1, 3, "oak_log[axis=y]");
        put(-2, Y + 1, -3, "oak_log[axis=x]");
    }

    /** A little plaza with road markings, street lamps and a fountain beside the bridge. */
    private void middleCity() {
        for (int x = -4; x <= 4; x++) for (int z = -5; z <= 5; z++) {
            if (Math.abs(z) <= 1) continue;
            put(x, Y, z, Math.abs(x) == 4 || Math.abs(z) == 5 ? "smooth_stone" : (x % 2 == 0 && Math.abs(z) == 3) ? "yellow_concrete" : "gray_concrete");
            put(x, Y - 1, z, "stone");
            put(x, Y - 2, z, "iron_block");
        }
        for (int[] l : new int[][]{{-3, 4}, {3, -4}}) {
            for (int y = Y + 1; y <= Y + 3; y++) put(l[0], y, l[1], "iron_bars");
            put(l[0], Y + 4, l[1], "sea_lantern");
        }
        put(3, Y + 1, 4, "cauldron");
        put(-3, Y + 1, -4, "cauldron");
    }

    /** A team island: the map's ground with team-coloured edges, a goal at the back and the scenery. */
    private void base(Team t) {
        int cx = t.side * 29;
        for (int x = cx - 9; x <= cx + 9; x++) for (int z = -10; z <= 10; z++) {
            int dx = Math.abs(x - cx), dz = Math.abs(z);
            if (dx > 9 || dz > 10 || (dx >= 8 && dz >= 9)) continue;
            boolean edge = dx >= 8 || dz >= 9;
            String ground = switch (theme) {
                case DIVIDE -> (dx + dz) % 3 == 0 ? "polished_andesite" : "stone_bricks";
                case FOREST -> rnd.nextInt(5) == 0 ? "moss_block" : rnd.nextInt(6) == 0 ? "podzol" : "grass_block";
                case CITY -> (dx % 4 == 0 || dz % 4 == 0) ? "smooth_stone" : "gray_concrete";
            };
            put(x, Y, z, edge ? (theme == Theme.FOREST ? "stripped_" + (t == Team.RED ? "mangrove" : "warped") + (theme == Theme.FOREST && t == Team.BLUE ? "_stem" : "_log") : t.block + "_concrete") : ground);
            int depth = 2 + Math.max(0, 7 - Math.max(dx, dz) / 2);
            for (int k = 1; k <= depth; k++) put(x, Y - k, z, k == 1 ? (theme == Theme.FOREST ? "dirt" : t.block + "_terracotta") : k % 3 == 0 ? "andesite" : "stone");
        }
        // the goal: a 3x3 pit with an end portal floor at the back of the island
        int gx = goalX(t);
        for (int x = gx - 1; x <= gx + 1; x++) for (int z = -1; z <= 1; z++) {
            put(x, Y, z, "air");
            put(x, Y - 1, z, "air");
            put(x, Y - 2, z, "end_portal");
            put(x, Y - 3, z, "bedrock");
        }
        for (int x = gx - 2; x <= gx + 2; x++) for (int z = -2; z <= 2; z++) {
            if (Math.abs(x - gx) == 2 || Math.abs(z) == 2) {
                put(x, Y, z, t.block + "_concrete");
                put(x, Y - 1, z, "obsidian");
                put(x, Y - 2, z, "obsidian");
            }
        }
        // pillars with lights and team banners around the island
        for (int[] p : new int[][]{{cx - 7, -8}, {cx - 7, 8}, {cx + 7, -8}, {cx + 7, 8}}) {
            String post = theme == Theme.FOREST ? "oak_fence" : theme == Theme.CITY ? "iron_bars" : "stone_brick_wall";
            for (int y = Y + 1; y <= Y + 3; y++) put(p[0], y, p[1], post);
            put(p[0], Y + 4, p[1], theme == Theme.CITY ? "sea_lantern" : "lantern");
            put(p[0] + (p[0] < cx ? 1 : -1), Y + 1, p[1], t.block + "_banner");
        }
        // the spawn pad
        for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) put(t.side * 25 + dx, Y, dz, t.block + "_glazed_terracotta");
        if (theme == Theme.FOREST) forestScenery(t, cx);
        if (theme == Theme.CITY) cityScenery(t, cx);
    }

    /** Big trees behind and beside the island, logs and flowers on the edges. */
    private void forestScenery(Team t, int cx) {
        int back = cx + t.side * 14;
        for (int z = -14; z <= 14; z += 7) {
            int x = back + rnd.nextInt(3) - 1;
            for (int dx = -2; dx <= 2; dx++) for (int dz = -2; dz <= 2; dz++) {
                put(x + dx, Y - 1, z + dz, "dirt");
                put(x + dx, Y, z + dz, "grass_block");
                for (int k = 2; k <= 4; k++) put(x + dx, Y - k, z + dz, "stone");
            }
            world.generateTree(new Location(world, x, Y + 1, z), rnd.nextBoolean() ? org.bukkit.TreeType.BIG_TREE : org.bukkit.TreeType.DARK_OAK);
        }
        for (int[] p : new int[][]{{cx - 5, -6}, {cx + 5, 6}, {cx - 3, 7}, {cx + 4, -7}}) {
            if (Math.abs(p[0] - goalX(t)) <= 2 && Math.abs(p[1]) <= 2) continue;
            put(p[0], Y + 1, p[1], rnd.nextBoolean() ? "poppy" : rnd.nextBoolean() ? "azure_bluet" : "fern");
        }
        put(cx - 4 * t.side, Y + 1, -7, "oak_log[axis=x]");
        put(cx - 5 * t.side, Y + 1, -7, "oak_log[axis=x]");
    }

    /** Skyscrapers with lit windows behind the island, out of reach of the players. */
    private void cityScenery(Team t, int cx) {
        int[][] towers = {{cx + t.side * 15, -12, 5, 30}, {cx + t.side * 15, 0, 6, 38}, {cx + t.side * 15, 12, 5, 26}, {cx + t.side * 22, -6, 4, 22}, {cx + t.side * 22, 7, 4, 32}};
        String[] colours = {"light_gray_concrete", "gray_concrete", "white_concrete", "cyan_terracotta", "black_concrete"};
        for (int i = 0; i < towers.length; i++) {
            int[] tw = towers[i];
            int r = tw[2] / 2, h = tw[3];
            String wall = colours[i % colours.length];
            for (int x = tw[0] - r; x <= tw[0] + r; x++) for (int z = tw[1] - r; z <= tw[1] + r; z++) {
                boolean shell = Math.abs(x - tw[0]) == r || Math.abs(z - tw[1]) == r;
                for (int y = Y - 6; y <= Y + h; y++) {
                    if (!shell && y < Y + h) continue;
                    boolean window = shell && y > Y && y % 3 != 0 && (x + z) % 2 == 0 && y < Y + h;
                    put(x, y, z, window ? (rnd.nextInt(3) == 0 ? "yellow_stained_glass" : "light_blue_stained_glass") : wall);
                }
            }
            put(tw[0], Y + h + 1, tw[1], "lightning_rod");
            put(tw[0], Y + h, tw[1], "sea_lantern");
        }
        // a road with lane markings along the island's sides
        for (int x = cx - 9; x <= cx + 9; x++) for (int z : new int[]{-12, -13, 12, 13}) {
            put(x, Y - 1, z, "black_concrete");
            if (x % 3 == 0 && (z == -12 || z == 12)) put(x, Y - 1, z, "white_concrete");
        }
    }

    // ---------------------------------------------------------------- queue

    public World world() { return world; }
    public boolean inQueue(Player p) { return queue.contains(p.getUniqueId()); }
    public boolean isPlaying(Player p) { return phase != Phase.IDLE && phase != Phase.COUNTDOWN && team.containsKey(p.getUniqueId()); }
    /** bridge.min-players is for Solos; Duos need as many per team. */
    private int min() { return Math.max(1, plugin.getConfig().getInt("bridge.min-players", 2)) * teamSize; }
    private int max() { return teamSize * 2; }

    @Override public int mode() { return teamSize; }

    /** Solos only (Duos were dropped when The Bridge moved into Duels). */
    @Override public boolean mode(int size) {
        return size == teamSize;
    }

    public static String modeName(int size) { return size == 2 ? "Duos" : "Solos"; }

    /** Team chat: this player's team (themselves included), null in Solos or when not playing. */
    public List<Player> chatTeam(Player p) {
        Team t = team.get(p.getUniqueId());
        if (teamSize <= 1 || t == null || !isPlaying(p)) return null;
        return online().stream().filter(o -> team.get(o.getUniqueId()) == t).toList();
    }

    /** The colour tag of the player's team for the team chat prefix. */
    public String chatColor(Player p) {
        Team t = team.get(p.getUniqueId());
        return t == null ? "<gray>" : t.tag;
    }

    public int playingCount() {
        return (phase == Phase.IDLE || phase == Phase.COUNTDOWN ? 0 : team.size()) + queue.size();
    }

    public String statusLine(Player viewer) {
        return switch (phase) {
            case IDLE -> Lang.t(viewer, "ttt.status.idle", queue.size(), min());
            case COUNTDOWN -> Lang.t(viewer, "ttt.status.countdown", countdown);
            default -> Lang.t(viewer, "br.status.ingame", score.getOrDefault(Team.RED, 0), score.getOrDefault(Team.BLUE, 0));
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
        return team.keySet().stream().map(Bukkit::getPlayer).filter(Objects::nonNull).toList();
    }

    private List<Player> queued() {
        return queue.stream().map(Bukkit::getPlayer).filter(Objects::nonNull).toList();
    }

    public void join(Player p) {
        if (plugin.busy(p)) return;
        if (!plugin.lobby().isLobby(p.getWorld()) && !(plugin.duels().isWorld(p.getWorld()) && !plugin.duels().fighting(p))) {
            Lang.msg(p, "ttt.lobbyfirst");
            return;
        }
        if (inQueue(p)) {
            Lang.msg(p, "br.already");
            return;
        }
        boolean duels = plugin.duels().isWorld(p.getWorld());
        plugin.leaveQueues(p);
        queue.add(p.getUniqueId());
        if (duels) fromDuels.add(p.getUniqueId());
        else fromDuels.remove(p.getUniqueId());
        Lang.msg(p, "br.joined", queue.size(), max());
        if (phase != Phase.IDLE && phase != Phase.COUNTDOWN) Lang.msg(p, "ttt.next");
        p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_PLING, 0.8f, 1.5f);
        plugin.gameLobby().enter(p);
    }

    public void leaveQueue(Player p) {
        if (!queue.remove(p.getUniqueId())) return;
        Lang.msg(p, "br.leftqueue");
        plugin.lobby().giveLobbyItems(p);
        if (fromDuels.remove(p.getUniqueId())) backToDuels(p);
        else plugin.gameLobby().exitIfIdle(p);
    }

    public void forceStart(CommandSender s) {
        if (phase != Phase.IDLE && phase != Phase.COUNTDOWN) { Lang.msg(s, "ttt.err.running"); return; }
        if (queue.isEmpty()) { Lang.msg(s, "bw.err.empty"); return; }
        startGame();
    }

    public void forceStop(CommandSender s) {
        if (phase != Phase.PLAYING && phase != Phase.CAGE) { Lang.msg(s, "ttt.err.norun"); return; }
        endGame(null);
    }

    // ---------------------------------------------------------------- clock

    private void second() {
        queue.removeIf(u -> Bukkit.getPlayer(u) == null);
        switch (phase) {
            case IDLE -> {
                if (queue.size() >= min()) {
                    phase = Phase.COUNTDOWN;
                    countdown = 60;
                    for (Player p : queued()) Lang.msg(p, "ttt.enough", countdown);
                }
            }
            case COUNTDOWN -> {
                if (queue.size() < min()) {
                    phase = Phase.IDLE;
                    for (Player p : queued()) Lang.msg(p, "ttt.notenough");
                } else {
                    if (queue.size() >= max() && countdown > 10) {
                        countdown = 10;
                        for (Player p : queued()) Lang.msg(p, "queue.full", countdown);
                    }
                    if (--countdown <= 0) startGame();
                    else if (countdown <= 5) for (Player p : queued()) {
                        p.showTitle(Title.title(Text.mm("<red>" + countdown), Text.mm(Lang.t(p, "br.starting")),
                                Title.Times.times(Duration.ZERO, Duration.ofMillis(1100), Duration.ZERO)));
                        eu.theredline.core.Sfx.play(p, eu.theredline.core.Sfx.TICK, 1f, countdown == 1 ? 1.3f : 1f);
                    }
                }
            }
            case CAGE -> {
                elapsed++;
                if (--countdown <= 0) openCages();
                else for (Player p : online()) {
                    p.showTitle(Title.title(Text.mm("<yellow><bold>" + countdown), Component.empty(), Title.Times.times(Duration.ZERO, Duration.ofMillis(1100), Duration.ZERO)));
                    p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_HAT, 1f, 1.3f);
                }
            }
            case PLAYING -> {
                if (++elapsed >= MAX_SECONDS) {
                    int r = score.getOrDefault(Team.RED, 0), b = score.getOrDefault(Team.BLUE, 0);
                    endGame(r == b ? null : r > b ? Team.RED : Team.BLUE);
                }
            }
            case ENDING -> { if (--endTimer <= 0) finish(); }
        }
        if (phase == Phase.PLAYING || phase == Phase.CAGE) {
            for (Player p : online()) sidebar(p);
            bars.forEach((l, bar) -> {
                bar.name(Text.mm(Lang.t(l, "br.bar", score.getOrDefault(Team.RED, 0), score.getOrDefault(Team.BLUE, 0), GOALS_TO_WIN, Text.mmss(MAX_SECONDS - elapsed))));
                bar.progress(Math.max(0f, Math.min(1f, 1f - elapsed / (float) MAX_SECONDS)));
            });
        }
    }

    // ---------------------------------------------------------------- the game

    private void startGame() {
        List<Player> ps = new ArrayList<>(queued().stream().sorted(eu.theredline.core.Vip.QUEUE).limit(max()).toList());
        if (ps.isEmpty()) {
            phase = Phase.IDLE;
            return;
        }
        resetMap();
        useMap(votes.winner(Theme.values().length, mapIndex + 1, queue));
        votes.clear();
        team.clear();
        kills.clear();
        goals.clear();
        lastHit.clear();
        score.clear();
        Collections.shuffle(ps);
        for (int i = 0; i < ps.size(); i++) {
            Player p = ps.get(i);
            queue.remove(p.getUniqueId());
            team.put(p.getUniqueId(), i % 2 == 0 ? Team.RED : Team.BLUE);
            p.closeInventory();
            plugin.cosmetics().stopMorph(p);
            p.showBossBar(bars.get(Lang.of(p)));
            Team t = team.get(p.getUniqueId());
            plugin.names().setGameTag(p, t == Team.RED ? "R " : "B ", t.color);
            Lang.msg(p, "br.howto");
        }
        world.getPersistentDataContainer().set(new NamespacedKey(plugin, "bridge_dirty"), PersistentDataType.BYTE, (byte) 1);
        elapsed = 0;
        toCages(null);
    }

    /** Everybody back to their cage (start of the game and after every goal). */
    private void toCages(Player scorer) {
        phase = Phase.CAGE;
        countdown = CAGE_SECONDS;
        for (Team t : Team.values()) for (int[] c : cage(t)) change(world.getBlockAt(c[0], c[1], c[2])).setType(Material.valueOf(t.name() + "_STAINED_GLASS"), false);
        for (Player p : online()) {
            p.teleport(spawn(p));
            p.setGameMode(GameMode.ADVENTURE);
            heal(p);
            kit(p);
            if (scorer != null) {
                Team st = team.get(scorer.getUniqueId());
                p.showTitle(Title.title(Text.mm(st.tag + "<bold>" + eu.theredline.core.Disguise.shown(scorer)), Text.mm(Lang.t(p, "br.scored.sub", score.get(Team.RED), score.get(Team.BLUE))),
                        Title.Times.times(Duration.ofMillis(100), Duration.ofSeconds(2), Duration.ofMillis(400))));
            }
        }
    }

    private void openCages() {
        phase = Phase.PLAYING;
        for (Team t : Team.values()) for (int[] c : cage(t)) world.getBlockAt(c[0], c[1], c[2]).setType(Material.AIR, false);
        for (Player p : online()) {
            p.setGameMode(GameMode.SURVIVAL);
            Sfx.play(p, Sfx.START_BRIDGE, 0.8f, 1f);
            p.showTitle(Title.title(Text.mm("<green><bold>" + Lang.t(p, "br.go")), Component.empty(), Title.Times.times(Duration.ZERO, Duration.ofMillis(800), Duration.ofMillis(300))));
        }
    }

    private void heal(Player p) {
        var max = p.getAttribute(Attribute.MAX_HEALTH);
        p.setHealth(max != null ? max.getValue() : 20);
        p.setFoodLevel(20);
        p.setSaturation(5);
        p.setExhaustion(0);
        p.setFireTicks(0);
        p.setFallDistance(0);
        for (PotionEffect e : p.getActivePotionEffects()) p.removePotionEffect(e.getType());
    }

    private ItemStack leather(Material m, Team t) {
        ItemStack it = new ItemStack(m);
        LeatherArmorMeta lm = (LeatherArmorMeta) it.getItemMeta();
        lm.setColor(t.armor);
        lm.setUnbreakable(true);
        it.setItemMeta(lm);
        return it;
    }

    private void kit(Player p) {
        Team t = team.get(p.getUniqueId());
        PlayerInventory inv = p.getInventory();
        inv.clear();
        inv.setItem(0, Items.unbreakable(new ItemStack(Material.IRON_SWORD)));
        inv.setItem(1, Items.unbreakable(new ItemStack(Material.BOW)));
        ItemStack pick = Items.unbreakable(new ItemStack(Material.DIAMOND_PICKAXE));
        pick.addUnsafeEnchantment(Enchantment.EFFICIENCY, 2);
        inv.setItem(2, pick);
        Material clay = Material.valueOf(t.name() + "_TERRACOTTA");
        inv.setItem(3, new ItemStack(clay, 64));
        inv.setItem(4, new ItemStack(clay, 64));
        inv.setItem(5, new ItemStack(Material.GOLDEN_APPLE, 8));
        inv.setItem(8, new ItemStack(Material.ARROW, 1));
        inv.setHelmet(leather(Material.LEATHER_HELMET, t));
        inv.setChestplate(leather(Material.LEATHER_CHESTPLATE, t));
        inv.setLeggings(leather(Material.LEATHER_LEGGINGS, t));
        inv.setBoots(leather(Material.LEATHER_BOOTS, t));
        inv.setHeldItemSlot(0);
    }

    private void goal(Player p, Team into) {
        Team mine = team.get(p.getUniqueId());
        if (into == mine) {
            // your own goal: just back to your spawn
            p.teleport(spawn(mine));
            heal(p);
            return;
        }
        int now = score.merge(mine, 1, Integer::sum);
        goals.merge(p.getUniqueId(), 1, Integer::sum);
        plugin.gameCoins(p, 10, Lang.t(p, "br.reason.goal"));
        for (Player o : online()) {
            Lang.msg(o, "br.scored", mine.tag + eu.theredline.core.Disguise.shown(p), score.getOrDefault(Team.RED, 0), score.getOrDefault(Team.BLUE, 0));
            if (team.get(o.getUniqueId()) == mine) eu.theredline.core.Sfx.play(o, eu.theredline.core.Sfx.LEVELUP, 0.8f, 1f);
            else o.playSound(o.getLocation(), Sound.ENTITY_ENDER_DRAGON_HURT, 0.8f, 1f);
        }
        if (now >= GOALS_TO_WIN) endGame(mine);
        else toCages(p);
    }

    private UUID recentAttacker(Player p) {
        UUID u = lastHit.get(p.getUniqueId());
        Long at = lastHitAt.get(p.getUniqueId());
        return u != null && at != null && System.currentTimeMillis() - at < 10000 ? u : null;
    }

    private void die(Player p, boolean voidDeath) {
        Team t = team.get(p.getUniqueId());
        UUID killerId = recentAttacker(p);
        Player killer = killerId == null ? null : Bukkit.getPlayer(killerId);
        if (killer != null && !killer.equals(p) && team.containsKey(killer.getUniqueId())) {
            kills.merge(killer.getUniqueId(), 1, Integer::sum);
            plugin.gameCoins(killer, 4, Lang.t(killer, "reason.kill"));
            eu.theredline.core.Sfx.play(killer, eu.theredline.core.Sfx.KILL);
            eu.theredline.core.Sfx.play(killer, eu.theredline.core.Sfx.COIN, 1f, 1.2f);
        } else killer = null;
        for (Player o : online()) {
            String victim = t.tag + eu.theredline.core.Disguise.shown(p);
            if (killer != null) o.sendMessage(Text.mm(Lang.t(o, voidDeath ? "bw.death.void.by" : "bw.death.by", victim, team.get(killer.getUniqueId()).tag + eu.theredline.core.Disguise.shown(killer))));
            else o.sendMessage(Text.mm(Lang.t(o, voidDeath ? "bw.death.void" : "bw.death", victim)));
        }
        lastHit.remove(p.getUniqueId());
        p.teleport(spawn(p));
        heal(p);
        kit(p);
    }

    private void endGame(Team winner) {
        phase = Phase.ENDING;
        endTimer = 8;
        for (Team t : Team.values()) for (int[] c : cage(t)) world.getBlockAt(c[0], c[1], c[2]).setType(Material.AIR, false);
        for (Player p : online()) {
            boolean won = winner != null && team.get(p.getUniqueId()) == winner;
            String title = winner == null ? Lang.t(p, "bw.draw") : won ? Lang.t(p, "bw.victory") : Lang.t(p, "bw.gameover");
            String sub = winner == null ? "" : Lang.t(p, "br.winner", winner.tag + "<bold>" + Lang.t(p, winner.key()));
            p.showTitle(Title.title(Text.mm(title), Text.mm(sub), Title.Times.times(Duration.ofMillis(300), Duration.ofSeconds(5), Duration.ofMillis(800))));
            if (won) { Sfx.play(p, Sfx.VICTORY); plugin.victory().winner(p, "br", mode(), () -> endTimer = 1); }
            else p.playSound(p.getLocation(), Sound.ENTITY_WITHER_DEATH, 0.6f, 1f);
            Text.msg(p, "<dark_gray>-----------------------------------");
            Text.msg(p, title + (sub.isEmpty() ? "" : " <gray>- " + sub) + " <dark_gray>(" + score.getOrDefault(Team.RED, 0) + ":" + score.getOrDefault(Team.BLUE, 0) + ")");
            Lang.msg(p, "br.summary", goals.getOrDefault(p.getUniqueId(), 0), kills.getOrDefault(p.getUniqueId(), 0));
            Text.msg(p, "<dark_gray>-----------------------------------");
            PlayerData d = plugin.data(p);
            d.brGames++;
            d.brGoals += goals.getOrDefault(p.getUniqueId(), 0);
            if (won) {
                d.brWins++;
                plugin.reward(p, "br-win", 20, 100, 30, Lang.t(p, "reason.victory"));
                p.setGameMode(GameMode.ADVENTURE);
                p.setAllowFlight(true);
                p.setInvulnerable(true);
                for (int i = 0; i < 3; i++) world.spawn(p.getLocation().add(0, 1, 0), org.bukkit.entity.Firework.class);
            } else plugin.gameCoins(p, 20, Lang.t(p, "reason.participation"));
        }
        plugin.dataStore().markDirty();
    }

    private void finish() {
        for (Player p : online()) release(p);
        team.clear();
        resetMap();
        phase = Phase.IDLE;
    }

    private void release(Player p) {
        bars.values().forEach(p::hideBossBar);
        p.setInvulnerable(false);
        p.setAllowFlight(false);
        plugin.names().setGameTag(p, null, null);
        plugin.lobby().sendToLobby(p, true);
        if (fromDuels.remove(p.getUniqueId())) backToDuels(p);
    }

    public void leaveGame(Player p) {
        if (!team.containsKey(p.getUniqueId())) return;
        team.remove(p.getUniqueId());
        release(p);
        checkTeams();
    }

    /** A team with nobody left loses. */
    private void checkTeams() {
        if (phase != Phase.PLAYING && phase != Phase.CAGE) return;
        boolean red = team.values().stream().anyMatch(t -> t == Team.RED), blue = team.values().stream().anyMatch(t -> t == Team.BLUE);
        if (!red || !blue) endGame(red ? Team.RED : blue ? Team.BLUE : null);
    }

    public void shutdown() {
        for (Player p : online()) {
            p.setInvulnerable(false);
            plugin.names().setGameTag(p, null, null);
            p.teleport(plugin.lobby().spawn());
        }
        resetMap();
    }

    // ---------------------------------------------------------------- map reset

    private static long key(int x, int y, int z) {
        return ((long) (x + 30000) << 38) | ((long) (y + 2048) << 26) | (z + 30000);
    }

    private Block change(Block b) {
        original.putIfAbsent(key(b.getX(), b.getY(), b.getZ()), b.getBlockData().clone());
        return b;
    }

    private void resetMap() {
        for (Entity e : world.getEntities()) if (e instanceof Item || e instanceof Projectile) e.remove();
        for (var e : original.entrySet()) {
            long k = e.getKey();
            world.getBlockAt((int) (k >>> 38) - 30000, (int) ((k >>> 26) & 0xFFF) - 2048, (int) (k & 0x3FFFFFF) - 30000).setBlockData(e.getValue(), false);
        }
        original.clear();
        world.getPersistentDataContainer().remove(new NamespacedKey(plugin, "bridge_dirty"));
    }

    // ---------------------------------------------------------------- scoreboard

    private void sidebar(Player p) {
        List<String> l = new ArrayList<>();
        l.add("<gray>" + LocalDate.now().format(DateTimeFormatter.ofPattern("dd.MM.yyyy")) + " <dark_gray>" + modeName(teamSize) + " · " + theme.name + (id > 1 ? " #" + id : ""));
        l.add("");
        l.add(Lang.t(p, "br.sb.time", Text.mmss(MAX_SECONDS - elapsed)));
        l.add(" ");
        for (Team t : Team.values()) {
            int s = score.getOrDefault(t, 0);
            l.add(t.tag + "<bold>" + Lang.t(p, t.key()) + "</bold> " + t.tag + "●".repeat(s) + "<gray>" + "●".repeat(Math.max(0, GOALS_TO_WIN - s))
                    + (team.get(p.getUniqueId()) == t ? " <gray>" + Lang.t(p, "bw.you") : ""));
        }
        l.add("  ");
        l.add(Lang.t(p, "br.sb.goals", goals.getOrDefault(p.getUniqueId(), 0)));
        l.add(Lang.t(p, "bw.sb.kills", kills.getOrDefault(p.getUniqueId(), 0)));
        l.add("   ");
        l.add("<red>" + Text.SITE);
        Sidebar.show(p, "<red><bold>THE</bold> <blue><bold>BRIDGE", l);
    }

    // ---------------------------------------------------------------- rules

    private boolean inArena(Entity e) {
        return world != null && e.getWorld().equals(world);
    }

    private boolean fighting(Player p) {
        return phase == Phase.PLAYING && team.containsKey(p.getUniqueId());
    }

    private static boolean buildZone(Block b) {
        return Math.abs(b.getX()) <= BUILD_X && Math.abs(b.getZ()) <= BUILD_Z && b.getY() >= BUILD_LOW && b.getY() <= BUILD_HIGH;
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onPlace(BlockPlaceEvent e) {
        if (!inArena(e.getPlayer())) return;
        Player p = e.getPlayer();
        if (p.getGameMode() == GameMode.CREATIVE && !isPlaying(p)) return;
        if (!fighting(p) || !buildZone(e.getBlock())) {
            e.setCancelled(true);
            if (fighting(p)) p.sendActionBar(Text.mm(Lang.t(p, "br.cantbuild")));
            return;
        }
        e.setCancelled(false);
        BlockState before = e.getBlockReplacedState();
        original.putIfAbsent(key(before.getX(), before.getY(), before.getZ()), before.getBlockData().clone());
        // blocks never run out
        Material placed = e.getItemInHand().getType();
        if (placed.name().endsWith("_TERRACOTTA")) {
            int slot = e.getHand() == org.bukkit.inventory.EquipmentSlot.OFF_HAND ? 40 : p.getInventory().getHeldItemSlot();
            Bukkit.getScheduler().runTask(plugin, () -> {
                if (!fighting(p)) return;
                ItemStack it = p.getInventory().getItem(slot);
                if (it == null || it.getType().isAir()) p.getInventory().setItem(slot, new ItemStack(placed, 1));
                else if (it.getType() == placed && it.getAmount() < 64) it.setAmount(it.getAmount() + 1);
            });
        }
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onBreak(BlockBreakEvent e) {
        if (!inArena(e.getPlayer())) return;
        Player p = e.getPlayer();
        if (p.getGameMode() == GameMode.CREATIVE && !isPlaying(p)) return;
        Block b = e.getBlock();
        boolean breakable = buildZone(b) && b.getType().name().endsWith("_TERRACOTTA");
        if (!fighting(p) || !breakable) {
            e.setCancelled(true);
            return;
        }
        e.setCancelled(false);
        e.setDropItems(false);
        change(b);
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onDamage(EntityDamageEvent e) {
        if (!(e.getEntity() instanceof Player p) || !inArena(p)) return;
        if (!fighting(p)) {
            e.setCancelled(true);
            return;
        }
        if (e instanceof EntityDamageByEntityEvent ed) {
            Player attacker = ed.getDamager() instanceof Player a ? a
                    : ed.getDamager() instanceof Projectile pr && pr.getShooter() instanceof Player s ? s : null;
            if (attacker != null && !attacker.equals(p)) {
                if (team.get(attacker.getUniqueId()) == team.get(p.getUniqueId()) || !fighting(attacker)) {
                    e.setCancelled(true);
                    return;
                }
                lastHit.put(p.getUniqueId(), attacker.getUniqueId());
                lastHitAt.put(p.getUniqueId(), System.currentTimeMillis());
            }
        }
        e.setCancelled(false);
        if (p.getHealth() - e.getFinalDamage() <= 0) {
            e.setCancelled(true);
            die(p, false);
        }
    }

    @EventHandler
    public void onMove(PlayerMoveEvent e) {
        Player p = e.getPlayer();
        if (!inArena(p) || !e.hasChangedBlock()) return;
        Location to = e.getTo();
        if (!team.containsKey(p.getUniqueId())) {
            if (to.getY() < VOID_Y && p.getGameMode() != GameMode.SPECTATOR) p.teleport(new Location(world, 0.5, Y + 10, 0.5));
            return;
        }
        if (phase == Phase.CAGE) {
            if (to.distanceSquared(spawn(p)) > 4) p.teleport(spawn(p));
            return;
        }
        if (phase != Phase.PLAYING) return;
        if (to.getY() < VOID_Y) {
            die(p, true);
            return;
        }
        // jumping into a goal
        for (Team t : Team.values()) {
            int gx = goalX(t);
            if (Math.abs(to.getBlockX() - gx) <= 1 && Math.abs(to.getBlockZ()) <= 1 && to.getY() < Y - 0.5) {
                goal(p, t);
                return;
            }
        }
    }

    /** One arrow at a time, back 3.5 s after shooting. */
    @EventHandler
    public void onShoot(EntityShootBowEvent e) {
        if (!(e.getEntity() instanceof Player p) || !inArena(p) || !fighting(p)) return;
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (fighting(p) && !p.getInventory().contains(Material.ARROW)) p.getInventory().setItem(8, new ItemStack(Material.ARROW, 1));
        }, 70L);
    }

    @EventHandler
    public void onArrowLand(ProjectileHitEvent e) {
        if (e.getEntity() instanceof Arrow a && inArena(a)) a.remove();
    }

    @EventHandler
    public void onPortal(PlayerPortalEvent e) {
        if (inArena(e.getPlayer())) e.setCancelled(true);
    }

    @EventHandler
    public void onHunger(FoodLevelChangeEvent e) {
        if (inArena(e.getEntity())) e.setCancelled(true);
    }

    @EventHandler
    public void onCraft(CraftItemEvent e) {
        if (inArena(e.getWhoClicked())) e.setCancelled(true);
    }

    @EventHandler
    public void onDrop(PlayerDropItemEvent e) {
        if (inArena(e.getPlayer())) e.setCancelled(true);
    }

    @EventHandler
    public void onArmor(InventoryClickEvent e) {
        if (inArena(e.getWhoClicked()) && e.getSlotType() == InventoryType.SlotType.ARMOR) e.setCancelled(true);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        Player p = e.getPlayer();
        queue.remove(p.getUniqueId());
        if (team.remove(p.getUniqueId()) != null) {
            bars.values().forEach(p::hideBossBar);
            p.setInvulnerable(false);
            p.setAllowFlight(false);
            for (Player o : online()) Lang.msg(o, "bw.quit", eu.theredline.core.Disguise.shown(p));
            Bukkit.getScheduler().runTask(plugin, this::checkTeams);
        }
    }
}
