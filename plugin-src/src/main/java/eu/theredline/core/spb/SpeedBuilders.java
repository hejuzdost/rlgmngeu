package eu.theredline.core.spb;

import eu.theredline.core.Arena;
import eu.theredline.core.Items;
import eu.theredline.core.Lang;
import eu.theredline.core.Menu;
import eu.theredline.core.PackArt;
import eu.theredline.core.PlayerData;
import eu.theredline.core.RedlineCore;
import eu.theredline.core.Sfx;
import eu.theredline.core.Sidebar;
import eu.theredline.core.Text;
import eu.theredline.core.VoidGenerator;
import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Difficulty;
import org.bukkit.GameMode;
import org.bukkit.GameRules;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.WorldCreator;
import org.bukkit.attribute.Attribute;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.Bisected;
import org.bukkit.block.data.BlockData;
import org.bukkit.block.data.Directional;
import org.bukkit.block.data.Levelled;
import org.bukkit.block.data.Orientable;
import org.bukkit.block.data.Rotatable;
import org.bukkit.block.data.type.Bed;
import org.bukkit.block.data.type.Candle;
import org.bukkit.block.data.type.SeaPickle;
import org.bukkit.block.data.type.Slab;
import org.bukkit.block.data.type.Snow;
import org.bukkit.block.data.type.Stairs;
import org.bukkit.block.data.type.TrapDoor;
import org.bukkit.block.data.type.TurtleEgg;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Display;
import org.bukkit.entity.ElderGuardian;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.FallingBlock;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockDamageEvent;
import org.bukkit.event.block.BlockFromToEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityChangeBlockEvent;
import org.bukkit.event.entity.EntityCombustEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.event.entity.FoodLevelChangeEvent;
import org.bukkit.event.entity.ItemSpawnEvent;
import org.bukkit.event.inventory.CraftItemEvent;
import org.bukkit.event.player.PlayerBucketEmptyEvent;
import org.bukkit.event.player.PlayerBucketFillEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.joml.AxisAngle4f;
import org.joml.Vector3f;

import java.time.Duration;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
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

/**
 * Speed Builders: up to 8 players on islands round a giant Elder Guardian. Each round a 7 x 7 build (blocks and
 * mobs that stand still) is shown on every island for a few seconds, then it vanishes and everyone rebuilds it
 * from memory with the blocks and spawn eggs they are given; the time gets shorter every round. Then the
 * Guardian judges: it inspects every island, sweeps its gaze from island to island and finally fires its laser
 * at the least accurate build (ties: the slowest), which crumbles into the void. The last builder standing wins.
 */
public final class SpeedBuilders implements Arena {
    public enum Phase { IDLE, COUNTDOWN, SHOW, BUILD, JUDGE, ENDING }

    public static final String NAME = "Guardian Isles";
    static final int Y = 100;
    private static final int PLOTS = 8, RADIUS = 28, ISLAND = 7, VERSION = 3;
    /** Seconds to look at an easy, a medium and a hard build: three times the blocks need more than the same ten seconds. */
    private static final int[] SHOW_SECONDS = {10, 13, 16};
    /** Half the build area (it runs from centre - H to centre + H). */
    private static final int H = SbBuilds.SIZE / 2;
    /** The admin's editing island, away from the game. */
    private static final int EDIT_X = 0, EDIT_Z = 200;
    /** Tags: mobs of the builds (+ "spb_p" + island), mobs on the editor island, the score labels, the crumbling island. */
    private static final String MOB = "spb_mob", EDIT_MOB = "spb_edit", HOLO = "spb_holo", DEBRIS = "spb_debris";

    private final RedlineCore plugin;
    private final int id;
    private final Random rnd = new Random();
    private World world;
    private Phase phase = Phase.IDLE;
    private int countdown, endTimer, round;
    private SbBuilds.Build build;
    private final List<String> usedBuilds = new ArrayList<>();
    private ElderGuardian guardian;

    private final LinkedHashSet<UUID> queue = new LinkedHashSet<>();
    /** Everyone in the round -> their island. */
    private final Map<UUID, Integer> players = new LinkedHashMap<>();
    private final Set<UUID> alive = new HashSet<>();
    private final Map<UUID, Integer> accuracy = new HashMap<>();
    /** When a player finished the build perfectly this round (ms since the round started). */
    private final Map<UUID, Long> perfectAt = new HashMap<>();
    private long roundStart;
    private final Map<Lang.Language, BossBar> queueBars = new EnumMap<>(Lang.Language.class);
    /** Admins in the build editor. */
    private final Set<UUID> editors = new HashSet<>();

    /** The player the Guardian eliminates this round (null = nobody), their island and name. */
    private UUID judged;
    private int judgedPlot = -1;
    private String judgedName = "?";
    /** The steps of the judging show, cancelled when the game ends early. */
    private final List<BukkitTask> judgeTasks = new ArrayList<>();

    public SpeedBuilders(RedlineCore plugin, int id) {
        this.plugin = plugin;
        this.id = id;
        for (Lang.Language l : Lang.Language.values())
            queueBars.put(l, BossBar.bossBar(Component.empty(), 0f, BossBar.Color.BLUE, BossBar.Overlay.PROGRESS));
    }

    public static boolean isWorld(String name) {
        return name.startsWith("spb_");
    }

    private SbBuilds builds() {
        return plugin.speedBuilds();
    }

    public void start() {
        world = load();
        Bukkit.getScheduler().runTaskTimer(plugin, this::second, 20L, 20L);
        Bukkit.getScheduler().runTaskTimer(plugin, this::editorFrame, 40L, 10L);
    }

    // ---------------------------------------------------------------- the map

    private World load() {
        World w = new WorldCreator(eu.theredline.core.MapEdits.restore("spb_isles" + (id > 1 ? "_" + id : ""))).generator(new VoidGenerator()).generateStructures(false).createWorld();
        w.setGameRule(GameRules.ADVANCE_TIME, false);
        w.setGameRule(GameRules.ADVANCE_WEATHER, false);
        w.setGameRule(GameRules.SPAWN_MOBS, false);
        w.setGameRule(GameRules.SPAWN_MONSTERS, false);
        w.setGameRule(GameRules.SPAWN_PHANTOMS, false);
        w.setGameRule(GameRules.SPAWN_PATROLS, false);
        w.setGameRule(GameRules.SPAWN_WANDERING_TRADERS, false);
        w.setGameRule(GameRules.SHOW_DEATH_MESSAGES, false);
        w.setGameRule(GameRules.FALL_DAMAGE, false);
        w.setGameRule(GameRules.KEEP_INVENTORY, true);
        w.setGameRule(GameRules.RANDOM_TICK_SPEED, 0);
        w.setGameRule(GameRules.MOB_GRIEFING, false);
        // not peaceful: the Guardian is a monster and would vanish
        w.setDifficulty(Difficulty.EASY);
        w.setTime(6000);
        w.setStorm(false);
        w.setSpawnLocation(0, Y + 15, 0);
        NamespacedKey key = new NamespacedKey(plugin, "spb_version");
        Integer v = w.getPersistentDataContainer().get(key, PersistentDataType.INTEGER);
        if (v == null || v != VERSION) {
            // the sea, the temple and the columns stay for good; an older map goes first
            if (v != null) for (int x = -50; x <= 50; x++) for (int z = -50; z <= 50; z++) for (int y = Y - 14; y <= Y + 20; y++) {
                Block b = w.getBlockAt(x, y, z);
                if (!b.getType().isAir()) b.setType(Material.AIR, false);
            }
            Map<String, BlockData> known = new HashMap<>();
            Map<Integer, List<Runnable>> slices = new java.util.TreeMap<>();
            SbScene.draw((x, y, z, s) -> slices.computeIfAbsent(x, k -> new ArrayList<>())
                    .add(() -> w.getBlockAt(x, y, z).setBlockData(known.computeIfAbsent(s, k -> Bukkit.createBlockData("minecraft:" + k)), false)));
            List<Runnable> jobs = new ArrayList<>();
            for (List<Runnable> l : slices.values()) for (int i = 0; i < l.size(); i += 500) {
                List<Runnable> part = l.subList(i, Math.min(l.size(), i + 500));
                jobs.add(() -> part.forEach(Runnable::run));
            }
            eu.theredline.core.Worlds.spread(plugin, jobs, id == 1, w::save);
            build(w);
            w.getPersistentDataContainer().set(key, PersistentDataType.INTEGER, VERSION);
            w.save();
            plugin.getLogger().info("Built the Speed Builders map (#" + id + ")");
        }
        return w;
    }

    private static int[] center(int i) {
        double a = Math.PI * 2 * i / PLOTS;
        return new int[]{(int) Math.round(Math.cos(a) * RADIUS), (int) Math.round(Math.sin(a) * RADIUS)};
    }

    /** The corner (lowest x, z) of island i's build area. */
    private static int[] corner(int i) {
        int[] c = center(i);
        return new int[]{c[0] - H, c[1] - H};
    }

    private static void put(World w, int x, int y, int z, String s) {
        w.getBlockAt(x, y, z).setBlockData(Bukkit.createBlockData("minecraft:" + s), false);
    }

    private static void island(World w, int cx, int cz, Random r) {
        for (int dx = -ISLAND - 1; dx <= ISLAND + 1; dx++) for (int dz = -ISLAND - 1; dz <= ISLAND + 1; dz++) {
            double d = Math.hypot(dx, dz);
            if (d > ISLAND + 0.4) continue;
            int depth = 2 + (int) Math.round((ISLAND - d) * 0.9) + r.nextInt(2);
            for (int k = 1; k <= depth; k++) put(w, cx + dx, Y - k, cz + dz, k == 1 ? (d > ISLAND - 1.2 ? "sand" : "grass_block") : k < 3 ? "dirt" : r.nextInt(5) == 0 ? "dark_prismarine" : "prismarine");
            // the frame round the build area
            if (Math.max(Math.abs(dx), Math.abs(dz)) == H + 1) put(w, cx + dx, Y - 1, cz + dz, "dark_prismarine");
        }
        put(w, cx, Y - 2, cz, "sea_lantern");
    }

    private void build(World w) {
        Random r = new Random(9);
        for (Entity e : w.getEntities()) {
            Set<String> t = e.getScoreboardTags();
            if ((t.contains(MOB) && !t.contains(EDIT_MOB)) || t.contains(HOLO) || t.contains(DEBRIS)) e.remove();
        }
        // only the islands change in a game (their builds, styles, one crumbles every round): each one laid afresh
        for (int i = 0; i < PLOTS; i++) {
            int[] c = center(i);
            for (int dx = -ISLAND - 1; dx <= ISLAND + 1; dx++) for (int dz = -ISLAND - 1; dz <= ISLAND + 1; dz++) for (int y = Y - 14; y <= Y + 20; y++) {
                Block b = w.getBlockAt(c[0] + dx, y, c[1] + dz);
                if (!b.getType().isAir()) b.setType(Material.AIR, false);
            }
            double len = Math.hypot(c[0], c[1]);
            SbStyle.CLASSIC.paint(w, c[0], Y, c[1], ISLAND, H, c[0] / len * 6, c[1] / len * 6, r);
        }
        // the Guardian's pedestal in the middle
        for (int dx = -4; dx <= 4; dx++) for (int dz = -4; dz <= 4; dz++) {
            double d = Math.hypot(dx, dz);
            if (d > 4.3) continue;
            for (int y = Y - 10; y <= Y + 1; y++) {
                boolean top = y == Y + 1;
                if (top && d > 3.2) continue;
                put(w, dx, y, dz, top ? (d < 1.5 ? "sea_lantern" : "prismarine_bricks") : (y + dx + dz) % 5 == 0 ? "sea_lantern" : "dark_prismarine");
            }
        }
        // the editor island
        island(w, EDIT_X, EDIT_Z, r);
    }

    /** Where island i's builder stands: on the outer side, looking at the build. */
    private Location spawn(int i) {
        int[] c = center(i);
        double len = Math.hypot(c[0], c[1]);
        double ox = c[0] / len, oz = c[1] / len;
        Location l = new Location(world, c[0] + 0.5 + ox * 6, Y, c[1] + 0.5 + oz * 6);
        l.setDirection(new Vector(-ox, -0.35, -oz));
        return l;
    }

    private Location viewpoint() {
        return new Location(world, 0.5, Y + 18, 0.5, 0, 90);
    }

    private Location middle(int plot) {
        int[] c = center(plot);
        return new Location(world, c[0] + 0.5, Y + 1, c[1] + 0.5);
    }

    private boolean inArea(int plot, Block b) {
        int[] c = corner(plot);
        return inBox(b.getX() - c[0], b.getY() - Y, b.getZ() - c[1]);
    }

    private static boolean inBox(int dx, int dy, int dz) {
        return dx >= 0 && dx < SbBuilds.SIZE && dz >= 0 && dz < SbBuilds.SIZE && dy >= 0 && dy < SbBuilds.SIZE;
    }

    private void clearArea(int plot) {
        int[] c = corner(plot);
        for (int x = 0; x < SbBuilds.SIZE; x++) for (int y = 0; y < SbBuilds.SIZE; y++) for (int z = 0; z < SbBuilds.SIZE; z++)
            world.getBlockAt(c[0] + x, Y + y, c[1] + z).setType(Material.AIR, false);
        for (Entity e : mobs("spb_p" + plot)) e.remove();
    }

    private void paste(int plot, SbBuilds.Build b) {
        clearArea(plot);
        int[] c = corner(plot);
        pasteAt(c[0], c[1], b, "spb_p" + plot);
        floorAt(c[0], c[1], b);
    }

    /** The island floor under the area: the build's own floor, grass where it has none. */
    private void floorAt(int x0, int z0, SbBuilds.Build b) {
        int s = SbBuilds.SIZE;
        for (int x = 0; x < s; x++) for (int z = 0; z < s; z++) {
            BlockData d = b.floor().get(x + z * s);
            Block at = world.getBlockAt(x0 + x, Y - 1, z0 + z);
            if (d != null) at.setBlockData(d, false);
            else at.setType(Material.GRASS_BLOCK, false);
        }
    }

    private void pasteAt(int x0, int z0, SbBuilds.Build b, String tag) {
        int s = SbBuilds.SIZE;
        b.blocks().forEach((i, d) -> world.getBlockAt(x0 + i % s, Y + i / (s * s), z0 + (i / s) % s).setBlockData(d, false));
        b.mobs().forEach((i, t) -> spawnMob(new Location(world, x0 + i % s + 0.5, Y + i / (s * s), z0 + (i / s) % s + 0.5, rnd.nextInt(4) * 90f, 0), t, tag));
    }

    // ---------------------------------------------------------------- mobs of the builds

    /** A mob that stands still: no AI, silent, never despawns. */
    @SuppressWarnings("unchecked")
    private void spawnMob(Location l, EntityType t, String tag) {
        Class<? extends Entity> type = t.getEntityClass();
        if (type == null) return;
        world.spawn(l, (Class<Entity>) type, false, e -> {
            e.addScoreboardTag(MOB);
            e.addScoreboardTag(tag);
            e.setSilent(true);
            e.setPersistent(true);
            e.setGravity(false);
            if (e instanceof LivingEntity le) {
                le.setAI(false);
                le.setCollidable(false);
                le.setRemoveWhenFarAway(false);
                le.setCanPickupItems(false);
            }
            if (e instanceof org.bukkit.entity.Ageable a) a.setAdult();
        });
    }

    /** The build mobs with this tag (an island's "spb_p" + i, or the editor's). */
    private List<Entity> mobs(String tag) {
        List<Entity> out = new ArrayList<>();
        if (world == null) return out;
        for (Entity e : world.getEntities()) if (e.getScoreboardTags().contains(MOB) && e.getScoreboardTags().contains(tag)) out.add(e);
        return out;
    }

    /** The build mob standing in this block, if any. */
    private Entity mobIn(Block b) {
        for (Entity e : world.getNearbyEntities(b.getLocation().add(0.5, 0.5, 0.5), 1, 1, 1)) {
            if (!e.getScoreboardTags().contains(MOB)) continue;
            Location l = e.getLocation();
            if (l.getBlockX() == b.getX() && l.getBlockY() == b.getY() && l.getBlockZ() == b.getZ()) return e;
        }
        return null;
    }

    /** The mobs of an area by their cell; extra[0] counts mobs that are too many or outside it. */
    private Map<Integer, EntityType> mobCells(List<Entity> list, int x0, int z0, int[] extra) {
        Map<Integer, EntityType> m = new HashMap<>();
        for (Entity e : list) {
            Location l = e.getLocation();
            int dx = l.getBlockX() - x0, dy = l.getBlockY() - Y, dz = l.getBlockZ() - z0;
            if (!inBox(dx, dy, dz) || m.put(SbBuilds.Build.index(dx, dy, dz), e.getType()) != null) extra[0]++;
        }
        return m;
    }

    // ---------------------------------------------------------------- blocks and their items

    /** The second half of a two-block block (a door's top, a bed's head, a tall flower's top) - not a block of its own. */
    private static boolean secondary(BlockData d) {
        if (d instanceof Bed b) return b.getPart() == Bed.Part.HEAD;
        if (d instanceof Bisected b && !(d instanceof Stairs) && !(d instanceof TrapDoor)) return b.getHalf() == Bisected.Half.TOP;
        return false;
    }

    /** The blocks a placed block fills: both halves of a door, a bed or a tall flower. */
    private static List<Block> parts(Block b) {
        BlockData d = b.getBlockData();
        if (d instanceof Bed bed) return List.of(b, b.getRelative(bed.getPart() == Bed.Part.FOOT ? bed.getFacing() : bed.getFacing().getOppositeFace()));
        if (d instanceof Bisected bi && !(d instanceof Stairs) && !(d instanceof TrapDoor))
            return List.of(b, b.getRelative(bi.getHalf() == Bisected.Half.BOTTOM ? BlockFace.UP : BlockFace.DOWN));
        return List.of(b);
    }

    /** The items it takes to place one block of a build (none for a door's top half etc.). */
    private static List<ItemStack> items(BlockData d) {
        if (secondary(d)) return List.of();
        Material t = d.getMaterial();
        // one bucket each is enough: buckets don't run out here
        if (t == Material.WATER || t == Material.LAVA) {
            if (d instanceof Levelled lv && lv.getLevel() != 0) return List.of();
            return List.of(new ItemStack(t == Material.WATER ? Material.WATER_BUCKET : Material.LAVA_BUCKET), new ItemStack(Material.BUCKET));
        }
        if (t.name().startsWith("POTTED_")) {
            Material plant = Material.matchMaterial(t.name().substring("POTTED_".length()));
            return plant != null && plant.isItem() ? List.of(new ItemStack(Material.FLOWER_POT), new ItemStack(plant)) : List.of(new ItemStack(Material.FLOWER_POT));
        }
        Material m = d.getPlacementMaterial();
        if (!m.isItem() || m.isAir()) return List.of();
        int n = 1;
        if (d instanceof Slab s && s.getType() == Slab.Type.DOUBLE) n = 2;
        else if (d instanceof Candle c) n = c.getCandles();
        else if (d instanceof SeaPickle s) n = s.getPickles();
        else if (d instanceof Snow s) n = s.getLayers();
        else if (d instanceof TurtleEgg egg) n = egg.getEggs();
        return List.of(new ItemStack(m, n));
    }

    // ---------------------------------------------------------------- Arena

    public int id() { return id; }
    public World world() { return world; }
    public int waiting() { return queue.size(); }
    public boolean open() { return phase == Phase.IDLE || phase == Phase.COUNTDOWN; }
    @Override public int startsIn() { return phase == Phase.COUNTDOWN ? countdown : -1; }
    public int capacity() { return PLOTS; }
    private int min() { return Math.max(1, plugin.getConfig().getInt("speedbuilders.min-players", 2)); }
    public boolean inQueue(Player p) { return queue.contains(p.getUniqueId()); }
    public boolean isPlaying(Player p) { return !open() && players.containsKey(p.getUniqueId()); }
    public String mapName() { return NAME; }
    public int playingCount() { return (open() ? 0 : players.size()) + queue.size(); }

    public String statusLine(Player viewer) {
        return switch (phase) {
            case IDLE -> Lang.t(viewer, "queue.status.idle", queue.size(), min());
            case COUNTDOWN -> Lang.t(viewer, "queue.status.countdown", countdown);
            default -> Lang.t(viewer, "queue.status.ingame", alive.size());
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

    private List<Player> queued() {
        return queue.stream().map(Bukkit::getPlayer).filter(Objects::nonNull).toList();
    }

    /** Who builds on an island. */
    private UUID owner(int plot) {
        for (Map.Entry<UUID, Integer> e : players.entrySet()) if (e.getValue() == plot) return e.getKey();
        return null;
    }

    private String name(UUID u) {
        Player p = u == null ? null : Bukkit.getPlayer(u);
        return p == null ? "?" : eu.theredline.core.Disguise.shown(p);
    }

    // ---------------------------------------------------------------- times

    /** Shorter every round; bigger builds get a little more. */
    private int buildSeconds() {
        int start = plugin.getConfig().getInt("speedbuilders.build-seconds", 40);
        int step = plugin.getConfig().getInt("speedbuilders.shorter-by", 2);
        int min = plugin.getConfig().getInt("speedbuilders.min-seconds", 15);
        int units = build.mobs().size();
        for (BlockData d : build.blocks().values()) if (!secondary(d)) units++;
        return Math.max(min, start - step * (round - 1)) + Math.min(25, units / 10);
    }

    // ---------------------------------------------------------------- queue

    public void join(Player p) {
        if (plugin.busy(p)) return;
        if (!plugin.lobby().isLobby(p.getWorld())) {
            Lang.msg(p, "queue.lobbyfirst");
            return;
        }
        if (inQueue(p)) {
            Lang.msg(p, "spb.already");
            return;
        }
        plugin.leaveQueues(p);
        queue.add(p.getUniqueId());
        Lang.msg(p, "spb.joined", queue.size(), PLOTS);
        if (!open()) Lang.msg(p, "queue.next");
        p.showBossBar(queueBars.get(Lang.of(p)));
        p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_PLING, 0.8f, 1.5f);
        plugin.gameLobby().enter(p);
        updateQueueBar();
    }

    public void leaveQueue(Player p) {
        if (!queue.remove(p.getUniqueId())) return;
        queueBars.values().forEach(p::hideBossBar);
        Lang.msg(p, "spb.leftqueue");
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
        if (open()) { Lang.msg(s, "queue.err.norun"); return; }
        finish();
    }

    private void updateQueueBar() {
        queueBars.forEach((l, bar) -> {
            String text = switch (phase) {
                case COUNTDOWN -> Lang.t(l, "spb.bar.countdown", countdown, queue.size());
                case IDLE -> Lang.t(l, "spb.bar.waiting", queue.size(), min());
                default -> Lang.t(l, "spb.bar.inprogress", queue.size());
            };
            bar.name(Text.mm(text));
            bar.progress(phase == Phase.COUNTDOWN ? Math.max(0f, Math.min(1f, countdown / (float) WAIT)) : Math.min(1f, queue.size() / (float) min()));
        });
    }

    // ---------------------------------------------------------------- clock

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
                    if (queue.size() >= PLOTS && countdown > 10) {
                        countdown = 10;
                        for (Player p : queued()) Lang.msg(p, "queue.full", countdown);
                    }
                    countdown--;
                    if (countdown <= 5 && countdown > 0) for (Player p : queued()) {
                        p.showTitle(Title.title(Text.mm("<aqua>" + countdown), Text.mm(Lang.t(p, "spb.starting")),
                                Title.Times.times(Duration.ZERO, Duration.ofMillis(1100), Duration.ZERO)));
                        Sfx.play(p, Sfx.TICK, 1f, countdown == 1 ? 1.3f : 1f);
                    }
                    if (countdown <= 0) startGame();
                }
            }
            case SHOW -> {
                if (--countdown <= 0) startBuilding();
                else for (Player p : online()) {
                    if (!alive.contains(p.getUniqueId())) continue;
                    p.sendActionBar(Text.mm(Lang.t(p, "spb.bar.show", countdown)));
                    if (countdown <= 3) p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_HAT, 0.8f, 1.2f);
                }
            }
            case BUILD -> building();
            case JUDGE -> { } // the judging show runs on its own steps
            case ENDING -> { if (--endTimer <= 0) finish(); }
        }
        if (!open() && phase != Phase.ENDING) for (Player p : online()) sidebar(p);
        updateQueueBar();
    }

    // ---------------------------------------------------------------- the round

    private void startGame() {
        List<Player> ps = new ArrayList<>(queued().stream().sorted(eu.theredline.core.Vip.QUEUE).limit(PLOTS).toList());
        if (ps.isEmpty() || builds().all().isEmpty()) {
            phase = Phase.IDLE;
            return;
        }
        Collections.shuffle(ps, rnd);
        cancelJudge();
        players.clear();
        alive.clear();
        usedBuilds.clear();
        round = 0;
        build(world);
        spawnGuardian();
        // spread the islands out when only a few play
        List<Integer> plots = new ArrayList<>();
        int step = ps.size() <= 2 ? 4 : ps.size() <= 4 ? 2 : 1;
        for (int i = 0; i < PLOTS; i += step) plots.add(i);
        for (int i = 0; i < PLOTS && plots.size() < ps.size(); i++) if (!plots.contains(i)) plots.add(i);
        for (int i = 0; i < ps.size(); i++) {
            Player p = ps.get(i);
            // everyone's island in their own style (the build area stays the same)
            SbStyle style = styleOf(p, false);
            if (style != SbStyle.CLASSIC) {
                int[] c = center(plots.get(i));
                double len = Math.hypot(c[0], c[1]);
                style.paint(world, c[0], Y, c[1], ISLAND, H, c[0] / len * 6, c[1] / len * 6, new Random(plots.get(i)));
            }
            queue.remove(p.getUniqueId());
            queueBars.values().forEach(p::hideBossBar);
            players.put(p.getUniqueId(), plots.get(i));
            alive.add(p.getUniqueId());
            p.closeInventory();
            plugin.cosmetics().stopMorph(p);
            p.teleport(spawn(plots.get(i)));
            p.getInventory().clear();
            p.setGameMode(GameMode.ADVENTURE);
            p.setAllowFlight(false);
            p.setHealth(Math.min(20, p.getHealth() + 20));
            p.setFoodLevel(20);
            Lang.msg(p, "spb.howto");
        }
        for (Player p : online()) {
            PlayerData d = plugin.data(p);
            d.sbGames++;
        }
        plugin.dataStore().markDirty();
        nextRound();
    }

    // ---------------------------------------------------------------- island styles

    /** The style this player plays with in a game (Build Battle or this one): the chosen one, as long as they still have it. */
    public SbStyle styleOf(Player p, boolean buildBattle) {
        PlayerData d = plugin.data(p);
        SbStyle s = SbStyle.of(buildBattle ? d.bbStyle : d.sbStyle);
        return hasStyle(p, s, buildBattle) ? s : SbStyle.CLASSIC;
    }

    private boolean hasStyle(Player p, SbStyle s, boolean buildBattle) {
        PlayerData d = plugin.data(p);
        return s == SbStyle.CLASSIC || (buildBattle ? d.bbStylesOwned : d.sbStylesOwned).contains(s.name()) || eu.theredline.core.Vip.tier(p) >= s.freeTier;
    }

    public ItemStack styleItem(Player p, boolean buildBattle) {
        SbStyle s = styleOf(p, buildBattle);
        return Items.make(s.icon, Lang.t(p, "spb.style.item"), Lang.lines(p, buildBattle ? "bb.style.item.lore" : "spb.style.item.lore", Lang.t(p, s.key())));
    }

    public void styleMenu(Player p, boolean buildBattle) {
        String tag = buildBattle ? "bb_style" : "spb_style";
        eu.theredline.core.Menu m = eu.theredline.core.Menu.look(p, eu.theredline.core.MenuLook.STYLES, Lang.t(p, buildBattle ? "bb.style.title" : "spb.style.title"));
        SbStyle[] all = SbStyle.values();
        SbStyle mine = styleOf(p, buildBattle);
        for (int i = 0; i < all.length; i++) {
            SbStyle s = all[i];
            String state = s == mine ? Lang.t(p, "spb.style.selected")
                    : hasStyle(p, s, buildBattle) ? Lang.t(p, "spb.style.pick")
                    : Lang.t(p, s.freeTier == 1 ? "spb.style.buy.vip" : "spb.style.buy.vipplus", s.price);
            ItemStack it = Items.make(s.icon, "<white><bold>" + Lang.t(p, s.key()), Lang.lines(p, s.key() + ".lore", state));
            m.set(2 + i, s == mine ? Items.glow(it) : it, e -> {
                PlayerData d = plugin.data(p);
                if (!hasStyle(p, s, buildBattle)) {
                    if (!plugin.takeCoins(p, s.price)) {
                        Lang.msg(p, "spb.style.nomoney", s.price);
                        p.playSound(p.getLocation(), Sound.ENTITY_VILLAGER_NO, 0.8f, 1f);
                        return;
                    }
                    (buildBattle ? d.bbStylesOwned : d.sbStylesOwned).add(s.name());
                    Lang.msg(p, "spb.style.bought", Lang.t(p, s.key()), s.price);
                    Sfx.play(p, Sfx.ACHIEVEMENT, 0.7f, 1.2f);
                }
                if (buildBattle) d.bbStyle = s.name();
                else d.sbStyle = s.name();
                plugin.dataStore().markDirty();
                p.playSound(p.getLocation(), Sound.UI_BUTTON_CLICK, 0.6f, 1.2f);
                if (tag.equals(Items.tag(p.getInventory().getItem(0)))) p.getInventory().setItem(0, Items.tag(styleItem(p, buildBattle), tag));
                styleMenu(p, buildBattle);
            });
        }
        m.fill(Material.BLACK_STAINED_GLASS_PANE);
        p.openInventory(m.getInventory());
    }

    private void spawnGuardian() {
        for (Entity e : world.getEntities()) if (e.getScoreboardTags().contains("spb_guardian")) e.remove();
        guardian = world.spawn(new Location(world, 0.5, Y + 6, 0.5), ElderGuardian.class, g -> {
            g.setAI(false);
            g.setGravity(false);
            g.setSilent(true);
            g.setInvulnerable(true);
            g.setPersistent(false);
            g.setRemoveWhenFarAway(false);
            g.addScoreboardTag("spb_guardian");
            g.customName(Text.mm("<dark_aqua><bold>GUARDIAN"));
            g.setCustomNameVisible(true);
            var sc = g.getAttribute(Attribute.SCALE);
            if (sc != null) sc.setBaseValue(3);
        });
    }

    private void nextRound() {
        round++;
        removeHolos();
        laserOff();
        // harder as the game goes on: easy builds first, then medium, then hard (or the nearest that is left)
        int want = round <= 2 ? 0 : round <= 4 ? 1 : 2;
        List<SbBuilds.Build> pool = new ArrayList<>(builds().all());
        pool.removeIf(b -> usedBuilds.contains(b.name()));
        if (pool.isEmpty()) {
            usedBuilds.clear();
            pool = builds().all();
        }
        for (int step = 0; step <= 2; step++) {
            List<SbBuilds.Build> level = new ArrayList<>();
            for (SbBuilds.Build b : pool) if (Math.abs(builds().difficulty(b) - want) == step) level.add(b);
            if (!level.isEmpty()) {
                pool = level;
                break;
            }
        }
        build = pool.get(rnd.nextInt(pool.size()));
        usedBuilds.add(build.name());
        accuracy.clear();
        perfectAt.clear();
        judged = null;
        judgedPlot = -1;
        phase = Phase.SHOW;
        countdown = SHOW_SECONDS[builds().difficulty(build)];
        for (UUID u : alive) paste(players.get(u), build);
        for (Player p : online()) {
            p.getInventory().clear();
            boolean in = alive.contains(p.getUniqueId());
            p.setGameMode(in ? GameMode.ADVENTURE : GameMode.SPECTATOR);
            // back from watching the judging as a spectator (maybe under the map or inside an island): always onto their own island
            if (in) {
                p.teleport(spawn(players.get(p.getUniqueId())));
                p.setVelocity(new Vector());
                p.setFallDistance(0);
            }
            p.showTitle(Title.title(Text.mm(Lang.t(p, "spb.show.title", round)), Text.mm(Lang.t(p, "spb.show.sub", SbBuilds.label(p, build.name())) + " " + Lang.t(p, "spb.diff." + builds().difficulty(build))),
                    Title.Times.times(Duration.ofMillis(200), Duration.ofSeconds(3), Duration.ofMillis(400))));
            p.playSound(p.getLocation(), Sound.ENTITY_ELDER_GUARDIAN_AMBIENT, 0.7f, 1.2f);
        }
    }

    private void startBuilding() {
        phase = Phase.BUILD;
        countdown = buildSeconds();
        roundStart = System.currentTimeMillis();
        // the blocks the build needs, as items (a door or a bed once, not per half); buckets once
        Map<Material, Integer> need = new LinkedHashMap<>();
        for (BlockData d : build.blocks().values())
            for (ItemStack it : items(d)) {
                Material m = it.getType();
                if (m == Material.WATER_BUCKET || m == Material.LAVA_BUCKET || m == Material.BUCKET) need.put(m, 1);
                else need.merge(m, it.getAmount(), Integer::sum);
            }
        for (EntityType t : build.mobs().values()) {
            Material egg = SbBuilds.egg(t);
            if (egg != null) need.merge(egg, 1, Integer::sum);
        }
        for (UUID u : alive) {
            clearArea(players.get(u));
            Player p = Bukkit.getPlayer(u);
            if (p == null) continue;
            p.setGameMode(GameMode.SURVIVAL);
            int[] c = center(players.get(u));
            if (!p.getWorld().equals(world) || p.getLocation().getY() < Y - 3 || Math.hypot(p.getLocation().getX() - c[0] - 0.5, p.getLocation().getZ() - c[1] - 0.5) > ISLAND + 1) {
                p.teleport(spawn(players.get(u)));
                p.setVelocity(new Vector());
            }
            p.setAllowFlight(true);
            p.getInventory().clear();
            need.forEach((m, n) -> p.getInventory().addItem(new ItemStack(m, n)));
            p.showTitle(Title.title(Text.mm(Lang.t(p, "spb.build.title")), Text.mm(Lang.t(p, "spb.build.sub", countdown)),
                    Title.Times.times(Duration.ofMillis(100), Duration.ofSeconds(2), Duration.ofMillis(300))));
            Sfx.play(p, Sfx.GAME_START);
        }
    }

    private void building() {
        countdown--;
        boolean allPerfect = true;
        for (UUID u : alive) {
            int acc = score(players.get(u));
            accuracy.put(u, acc);
            Player p = Bukkit.getPlayer(u);
            if (acc >= 100 && !perfectAt.containsKey(u)) {
                perfectAt.put(u, System.currentTimeMillis() - roundStart);
                if (p != null) {
                    PlayerData d = plugin.data(p);
                    d.sbPerfect++;
                    p.showTitle(Title.title(Text.mm(Lang.t(p, "spb.perfect.title")), Text.mm(Lang.t(p, "spb.perfect.sub", String.format("%.1f", perfectAt.get(u) / 1000.0))),
                            Title.Times.times(Duration.ZERO, Duration.ofSeconds(2), Duration.ofMillis(300))));
                    eu.theredline.core.Sfx.play(p, eu.theredline.core.Sfx.ACHIEVEMENT, 0.8f, 1.4f);
                    for (Player o : online()) if (o != p) Lang.msg(o, "spb.perfect.other", eu.theredline.core.Disguise.shown(p));
                    // done: fly round and watch the others until the judging
                    p.getInventory().clear();
                    p.setGameMode(GameMode.SPECTATOR);
                    Lang.msg(p, "spb.perfect.spectate");
                }
            }
            if (acc < 100) allPerfect = false;
            if (p != null) p.sendActionBar(Text.mm(Lang.t(p, "spb.bar.build", acc, countdown)));
        }
        if (countdown <= 5 && countdown > 0) for (Player p : online()) p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_HAT, 1f, 1.5f);
        if (countdown <= 0 || allPerfect) startJudging();
    }

    /**
     * How close an island's build is to the shown one, 0-100. Each block counts once (a door or a bed is one
     * block, not two halves), each mob once.
     */
    private int score(int plot) {
        int[] c = corner(plot);
        int total = 0, ok = 0;
        for (int x = 0; x < SbBuilds.SIZE; x++) for (int y = 0; y < SbBuilds.SIZE; y++) for (int z = 0; z < SbBuilds.SIZE; z++) {
            BlockData want = build.blocks().get(SbBuilds.Build.index(x, y, z));
            Block b = world.getBlockAt(c[0] + x, Y + y, c[1] + z);
            boolean empty = b.getType().isAir();
            if (want == null && empty) continue;
            BlockData have = empty ? null : b.getBlockData();
            if ((want != null && secondary(want)) || (want == null && secondary(have))) continue;
            total++;
            if (want != null && have != null && same(want, have)) ok++;
        }
        int[] extra = {0};
        Map<Integer, EntityType> have = mobCells(mobs("spb_p" + plot), c[0], c[1], extra);
        Set<Integer> cells = new HashSet<>(build.mobs().keySet());
        cells.addAll(have.keySet());
        for (int i : cells) {
            total++;
            if (build.mobs().get(i) != null && build.mobs().get(i) == have.get(i)) ok++;
        }
        total += extra[0];
        return total == 0 ? 100 : (int) Math.floor(ok * 100.0 / total);
    }

    /** Same block, facing the same way (connections, leaves' distance, a crop's age etc. don't matter). */
    private static boolean same(BlockData want, BlockData have) {
        if (want.getMaterial() != have.getMaterial()) return false;
        if (want instanceof Directional a && have instanceof Directional b && a.getFacing() != b.getFacing()) return false;
        if (want instanceof Bisected a && have instanceof Bisected b && a.getHalf() != b.getHalf()) return false;
        if (want instanceof Bed a && have instanceof Bed b && a.getPart() != b.getPart()) return false;
        if (want instanceof Slab a && have instanceof Slab b && a.getType() != b.getType()) return false;
        if (want instanceof Orientable a && have instanceof Orientable b && a.getAxis() != b.getAxis()) return false;
        // a head or a standing sign turns in sixteen steps: about the same way is enough, nobody can tell them apart by eye
        return !(want instanceof Rotatable a && have instanceof Rotatable b && a.getRotation().getDirection().dot(b.getRotation().getDirection()) < 0.7);
    }

    // ---------------------------------------------------------------- judging: the Guardian's show

    private void later(int ticks, Runnable r) {
        judgeTasks.add(Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (phase == Phase.JUDGE) r.run();
        }, Math.max(1, ticks)));
    }

    private void cancelJudge() {
        for (BukkitTask t : judgeTasks) t.cancel();
        judgeTasks.clear();
    }

    /**
     * The judging, ~15-20 s: time's up -> the Guardian inspects island after island and its score appears above
     * it -> the results in chat -> its gaze sweeps from island to island, slower and slower, and stops on the
     * worst one -> it charges and fires its laser -> the island crumbles into the void.
     */
    private void startJudging() {
        phase = Phase.JUDGE;
        cancelJudge();
        for (UUID u : alive) accuracy.put(u, score(players.get(u)));
        for (Player p : online()) {
            p.getInventory().clear();
            if (alive.contains(p.getUniqueId())) {
                // time is up: everyone watches the judging as a spectator, free to fly round the islands
                p.setGameMode(GameMode.SPECTATOR);
            }
            p.showTitle(Title.title(Text.mm(Lang.t(p, "spb.judge.timeup.title")), Text.mm(Lang.t(p, "spb.judge.timeup.sub")),
                    Title.Times.times(Duration.ofMillis(100), Duration.ofMillis(1600), Duration.ofMillis(300))));
            p.playSound(p.getLocation(), Sound.ENTITY_ELDER_GUARDIAN_CURSE, 0.6f, 1f);
            p.playSound(p.getLocation(), Sound.BLOCK_BELL_USE, 1f, 0.7f);
        }
        // all perfect: the Guardian takes the slowest of them
        boolean allPerfect = alive.size() > 1 && alive.stream().allMatch(u -> accuracy.getOrDefault(u, 0) >= 100);
        if (allPerfect) for (Player p : online()) Lang.msg(p, "spb.judge.allperfect");
        // the worst build; on a tie the slowest (unfinished counts as slowest)
        judged = null;
        judgedPlot = -1;
        if (alive.size() > 1) {
            List<UUID> order = new ArrayList<>(alive);
            Collections.shuffle(order, rnd);
            order.sort((a, b) -> {
                int c = Integer.compare(accuracy.getOrDefault(a, 0), accuracy.getOrDefault(b, 0));
                if (c != 0) return c;
                return Long.compare(perfectAt.getOrDefault(b, Long.MAX_VALUE), perfectAt.getOrDefault(a, Long.MAX_VALUE));
            });
            judged = order.get(0);
            judgedPlot = players.get(judged);
            judgedName = name(judged);
        }
        // the islands in a circle
        List<UUID> ring = new ArrayList<>(alive);
        ring.sort((a, b) -> Integer.compare(players.get(a), players.get(b)));
        int n = ring.size();
        int per = Math.max(20, Math.min(36, 160 / Math.max(1, n)));
        int t = 40;
        for (UUID u : ring) {
            int plot = players.get(u);
            for (int k = 0; k < per - 6; k += 3) {
                int kk = k;
                later(t + k, () -> scan(plot, kk / (double) (per - 6), kk == 0));
            }
            later(t + per - 6, () -> reveal(plot, u));
            t += per;
        }
        later(t + 5, this::results);
        t += 30;
        if (judged != null) {
            later(t, () -> {
                for (Player p : online()) {
                    p.showTitle(Title.title(Text.mm(Lang.t(p, "spb.judge.deciding.title")), Text.mm(Lang.t(p, "spb.judge.deciding.sub")),
                            Title.Times.times(Duration.ofMillis(200), Duration.ofMillis(1500), Duration.ofMillis(200))));
                    p.playSound(p.getLocation(), Sound.ENTITY_ELDER_GUARDIAN_AMBIENT, 1f, 0.6f);
                }
            });
            t += 30;
            // the gaze: round the circle, slower and slower, ending on the worst island
            List<Integer> plots = ring.stream().map(players::get).toList();
            int end = plots.indexOf(judgedPlot), s = rnd.nextInt(n);
            int hops = Math.floorMod(end - s, n) + 1;
            while (hops < 12) hops += n;
            for (int i = 0; i < hops; i++) {
                int plot = plots.get((s + i) % n);
                boolean last = i == hops - 1;
                later(t, () -> gaze(plot, last));
                t += 2 + (int) Math.round(16.0 * i * i / ((double) hops * hops));
            }
            t += 22;
            later(t, this::chosen);
            for (int k = 0; k < 34; k += 2) {
                int kk = k;
                later(t + k, () -> charge(kk));
            }
            t += 34;
            for (int k = 0; k < 14; k += 2) later(t + k, () -> laser(middle(judgedPlot), true));
            t += 10;
            later(t, () -> out(judged));
            for (int wave = 0; wave < 6; wave++) {
                int w = wave;
                later(t + wave * 4, () -> crumble(judgedPlot, w));
            }
            t += 24 + 50;
        } else t += 10;
        later(t, this::afterJudge);
    }

    /** The Guardian turns to a place (yaw only: it hovers above everything). */
    private void face(Location to) {
        if (guardian == null || !guardian.isValid()) return;
        Location from = guardian.getEyeLocation();
        float yaw = (float) Math.toDegrees(Math.atan2(-(to.getX() - from.getX()), to.getZ() - from.getZ()));
        guardian.setRotation(yaw, 20);
        guardian.setBodyYaw(yaw);
    }

    /** A line of particles from the Guardian's eye. */
    private void beam(Location to, Color color, float size, double step) {
        if (guardian == null || !guardian.isValid()) return;
        Location from = guardian.getEyeLocation();
        Vector dir = to.toVector().subtract(from.toVector());
        double len = dir.length();
        dir.normalize();
        Particle.DustOptions dust = new Particle.DustOptions(color, size);
        for (double d = 0; d < len; d += step) world.spawnParticle(Particle.DUST, from.clone().add(dir.clone().multiply(d)), 1, 0.03, 0.03, 0.03, dust);
    }

    /** Inspecting: a scanning line moves over the island, the beam follows it. */
    private void scan(int plot, double progress, boolean first) {
        int[] c = corner(plot);
        double x = c[0] + progress * SbBuilds.SIZE;
        face(middle(plot));
        for (double z = c[1]; z <= c[1] + SbBuilds.SIZE; z += 0.5)
            for (int y = 0; y < SbBuilds.SIZE; y += 2) world.spawnParticle(Particle.END_ROD, x, Y + y + 0.2, z, 1, 0, 0, 0, 0);
        beam(new Location(world, x, Y + 1, c[1] + SbBuilds.SIZE / 2.0), Color.fromRGB(0x7FFFD4), 0.8f, 1.2);
        if (first) world.playSound(middle(plot), Sound.BLOCK_BEACON_AMBIENT, 2f, 1.6f);
    }

    /** The island's score above it, for everyone to see. */
    private void reveal(int plot, UUID u) {
        int acc = accuracy.getOrDefault(u, 0);
        String col = acc >= 100 ? "<green>" : acc >= 70 ? "<yellow>" : "<red>";
        Location at = middle(plot).add(0, SbBuilds.SIZE + 1.5, 0);
        world.spawn(at, TextDisplay.class, d -> {
            d.addScoreboardTag(HOLO);
            d.setPersistent(false);
            d.setBillboard(Display.Billboard.CENTER);
            d.setShadowed(true);
            d.setBackgroundColor(Color.fromARGB(110, 0, 0, 0));
            d.text(Text.mm("<white>" + name(u) + "\n" + col + "<bold>" + acc + " %"));
            d.setTransformation(new Transformation(new Vector3f(), new AxisAngle4f(), new Vector3f(2.2f, 2.2f, 2.2f), new AxisAngle4f()));
        });
        world.spawnParticle(acc >= 100 ? Particle.HAPPY_VILLAGER : Particle.CRIT, at, 25, 1.2, 0.6, 1.2, 0.05);
        float pitch = 0.6f + acc / 100f;
        for (Player p : online()) p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_BELL, 0.6f, pitch);
        Player o = Bukkit.getPlayer(u);
        if (o != null) o.sendActionBar(Text.mm(Lang.t(o, "spb.judge.score", col + "<bold>" + acc + " %")));
    }

    /** The round's results in chat. */
    private void results() {
        List<UUID> ranked = new ArrayList<>(alive);
        ranked.sort((a, b) -> Integer.compare(accuracy.getOrDefault(b, 0), accuracy.getOrDefault(a, 0)));
        for (Player p : online()) {
            Text.msg(p, "<dark_gray>-----------------------------------");
            Lang.msg(p, "spb.judge.head", round, SbBuilds.label(p, build.name()));
            for (UUID u : ranked) {
                int acc = accuracy.getOrDefault(u, 0);
                Text.msg(p, (acc >= 100 ? "<green>" : acc >= 70 ? "<yellow>" : "<red>") + acc + " % <gray>- <white>" + name(u));
            }
            Text.msg(p, "<dark_gray>-----------------------------------");
        }
    }

    /** One hop of the Guardian's gaze; everyone sees whose island it is looking at. */
    private void gaze(int plot, boolean last) {
        Location m = middle(plot);
        face(m);
        beam(m, last ? Color.fromRGB(0xFF3030) : Color.WHITE, last ? 1.4f : 0.7f, 1.0);
        world.spawnParticle(Particle.END_ROD, m.clone().add(0, SbBuilds.SIZE, 0), 12, 2, 0.5, 2, 0.01);
        UUID u = owner(plot);
        for (Player p : online()) {
            boolean mine = p.getUniqueId().equals(u);
            p.showTitle(Title.title(Text.mm(last ? "<dark_red><bold>⚠" : "<dark_aqua>?"), Text.mm((mine ? "<red><bold>" : "<white>") + name(u)),
                    Title.Times.times(Duration.ZERO, Duration.ofMillis(last ? 1500 : 600), Duration.ofMillis(last ? 200 : 0))));
            if (last) p.playSound(p.getLocation(), Sound.ENTITY_ELDER_GUARDIAN_CURSE, 0.8f, 0.8f);
            else p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_HAT, 1f, 1.8f);
            if (mine) p.playSound(p.getLocation(), Sound.ENTITY_WARDEN_HEARTBEAT, 1f, 1f);
        }
    }

    /** The Guardian has chosen: everyone learns who is out, the others are safe. */
    private void chosen() {
        for (Player p : online()) {
            boolean me = p.getUniqueId().equals(judged);
            p.showTitle(Title.title(Text.mm(me ? Lang.t(p, "spb.judge.you.title") : Lang.t(p, "spb.judge.chosen.title", judgedName)),
                    Text.mm(me ? Lang.t(p, "spb.judge.you.sub") : Lang.t(p, "spb.judge.chosen.sub")),
                    Title.Times.times(Duration.ofMillis(100), Duration.ofSeconds(2), Duration.ofMillis(400))));
            if (!me && alive.contains(p.getUniqueId())) {
                p.sendActionBar(Text.mm(Lang.t(p, "spb.judge.safe")));
                eu.theredline.core.Sfx.play(p, eu.theredline.core.Sfx.LEVELUP, 0.6f, 1.6f);
            }
        }
        // the Guardian's real beam at the builder
        Player target = judged == null ? null : Bukkit.getPlayer(judged);
        if (target != null && guardian != null && guardian.isValid() && target.getWorld().equals(world)) {
            try {
                guardian.setTarget(target);
                guardian.setLaser(true);
            } catch (RuntimeException ignored) {
                // no laser: the particles still show it
            }
        }
        world.playSound(middle(judgedPlot), Sound.ENTITY_ELDER_GUARDIAN_CURSE, 2f, 0.5f);
    }

    /** The laser charging: particles spiral in on the island, louder and louder. */
    private void charge(int k) {
        Location m = middle(judgedPlot);
        face(m);
        double r = 6 - k * 0.15;
        for (int i = 0; i < 10; i++) {
            double a = k * 0.4 + i * Math.PI * 2 / 10;
            world.spawnParticle(Particle.DUST, m.clone().add(Math.cos(a) * r, 0.5 + k * 0.08, Math.sin(a) * r), 2, 0, 0, 0,
                    new Particle.DustOptions(Color.fromRGB(0xFF2020), 1.2f + k / 20f));
        }
        beam(m, Color.fromRGB(0xFF6060), 0.6f + k / 30f, 0.8);
        if (k % 8 == 0) world.playSound(m, Sound.ENTITY_GUARDIAN_ATTACK, 2f, 0.6f + k / 40f);
    }

    /** The Guardian's beam from its eye to the island. */
    private void laser(Location to, boolean sound) {
        face(to);
        beam(to, Color.fromRGB(0x40E0D0), 1.8f, 0.4);
        world.spawnParticle(Particle.ELECTRIC_SPARK, to, 20, 1, 1, 1, 0.2);
        if (sound) world.playSound(to, Sound.ENTITY_GUARDIAN_ATTACK, 1.5f, 0.8f);
    }

    private void laserOff() {
        if (guardian == null || !guardian.isValid()) return;
        try {
            guardian.setLaser(false);
            guardian.setTarget(null);
        } catch (RuntimeException ignored) {
            // nothing to switch off
        }
    }

    /** The builder is out: lightning, a title; they fall with their island and then watch as a spectator. */
    private void out(UUID who) {
        laserOff();
        if (who == null) return;
        alive.remove(who);
        Player p = Bukkit.getPlayer(who);
        if (p != null && players.containsKey(who)) {
            world.strikeLightningEffect(p.getLocation());
            eu.theredline.core.Sfx.play(p, eu.theredline.core.Sfx.OUT, 0.8f, 1f);
            p.showTitle(Title.title(Text.mm(Lang.t(p, "spb.out.title")), Text.mm(Lang.t(p, "spb.out.sub", round)),
                    Title.Times.times(Duration.ofMillis(200), Duration.ofSeconds(3), Duration.ofMillis(500))));
            plugin.gameCoins(p, 15 + 4L * Math.min(round, 10), Lang.t(p, "reason.participation"));
            // if the fall doesn't take them away (stood on the frame...)
            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                if (p.isOnline() && players.containsKey(who) && !alive.contains(who) && p.getWorld().equals(world) && p.getGameMode() != GameMode.SPECTATOR) toSpectator(p);
            }, 50L);
        }
        for (Player o : online()) if (o != p) Lang.msg(o, "spb.out.other", judgedName);
    }

    /** Still in the game (a spectator only for a while: a perfect build, the judging). */
    public boolean stillIn(Player p) {
        return alive.contains(p.getUniqueId());
    }

    private void toSpectator(Player p) {
        p.setGameMode(GameMode.SPECTATOR);
        p.teleport(viewpoint());
    }

    /** One wave of the island crumbling, from the middle outwards: blocks fly off and fall into the void. */
    private void crumble(int plot, int wave) {
        int[] c = center(plot);
        double band = (ISLAND + 2) / 6.0, from = wave * band, to = wave == 5 ? 99 : (wave + 1) * band;
        if (wave == 0) {
            for (Entity e : mobs("spb_p" + plot)) {
                world.spawnParticle(Particle.POOF, e.getLocation().add(0, 0.5, 0), 10, 0.3, 0.3, 0.3, 0.02);
                e.remove();
            }
            for (Entity e : world.getEntities()) if (e.getScoreboardTags().contains(HOLO) && e.getLocation().distanceSquared(middle(plot)) < 400) e.remove();
        }
        int debris = 0;
        for (int dx = -ISLAND - 1; dx <= ISLAND + 1; dx++) for (int dz = -ISLAND - 1; dz <= ISLAND + 1; dz++) {
            double d = Math.hypot(dx, dz);
            if (d < from || d >= to) continue;
            for (int y = Y + SbBuilds.SIZE; y >= Y - 12; y--) {
                Block b = world.getBlockAt(c[0] + dx, y, c[1] + dz);
                if (b.getType().isAir()) continue;
                BlockData data = b.getBlockData();
                b.setType(Material.AIR, false);
                if (debris < 45 && (y >= Y - 2 || rnd.nextInt(3) == 0)) {
                    debris++;
                    FallingBlock fb = world.spawn(b.getLocation().add(0.5, 0, 0.5), FallingBlock.class, f -> {
                        f.setBlockData(data);
                        f.setDropItem(false);
                        f.setCancelDrop(true);
                        f.setHurtEntities(false);
                        f.setPersistent(false);
                        f.addScoreboardTag(DEBRIS);
                    });
                    double len = Math.max(0.5, d);
                    fb.setVelocity(new Vector(dx / len * (0.15 + rnd.nextDouble() * 0.2), 0.25 + rnd.nextDouble() * 0.45, dz / len * (0.15 + rnd.nextDouble() * 0.2)));
                }
            }
        }
        Location m = middle(plot);
        world.spawnParticle(wave == 0 ? Particle.EXPLOSION_EMITTER : Particle.EXPLOSION, m, wave == 0 ? 2 : 6, from + 1, 1, from + 1);
        world.spawnParticle(Particle.CLOUD, m, 30, from + 1, 1.5, from + 1, 0.05);
        world.playSound(m, Sound.ENTITY_GENERIC_EXPLODE, 2f - wave * 0.2f, 0.6f + wave * 0.08f);
        if (wave == 5) world.playSound(m, Sound.BLOCK_GRAVEL_BREAK, 2f, 0.5f);
    }

    private void removeHolos() {
        if (world == null) return;
        for (Entity e : world.getEntities()) if (e.getScoreboardTags().contains(HOLO)) e.remove();
    }

    private void afterJudge() {
        removeHolos();
        laserOff();
        if (alive.size() <= 1) {
            endGame(alive.isEmpty() ? null : alive.iterator().next());
            return;
        }
        nextRound();
    }

    private void endGame(UUID winner) {
        cancelJudge();
        laserOff();
        phase = Phase.ENDING;
        endTimer = 8;
        Player w = winner == null ? null : Bukkit.getPlayer(winner);
        for (Player p : online()) {
            boolean won = p.getUniqueId().equals(winner);
            p.getInventory().clear();
            p.showTitle(Title.title(Text.mm(won ? Lang.t(p, "bw.victory") : Lang.t(p, "bw.gameover")),
                    Text.mm(w == null ? "" : Lang.t(p, "mg.winner", eu.theredline.core.Disguise.shown(w))), Title.Times.times(Duration.ofMillis(300), Duration.ofSeconds(5), Duration.ofMillis(800))));
            if (won) {
                plugin.data(p).sbWins++;
                plugin.reward(p, "spb-win", 20, 110, 35, Lang.t(p, "reason.victory"));
                Sfx.play(p, Sfx.VICTORY);
                plugin.victory().winner(p, "spb", 1, () -> endTimer = 1);
            }
        }
        plugin.dataStore().markDirty();
    }

    private void finish() {
        cancelJudge();
        for (Player p : online()) {
            p.setGameMode(GameMode.ADVENTURE);
            plugin.lobby().sendToLobby(p, true);
        }
        players.clear();
        alive.clear();
        accuracy.clear();
        perfectAt.clear();
        judged = null;
        judgedPlot = -1;
        build(world);
        if (guardian != null) guardian.remove();
        phase = Phase.IDLE;
    }

    public void leaveGame(Player p) {
        if (!players.containsKey(p.getUniqueId())) return;
        players.remove(p.getUniqueId());
        alive.remove(p.getUniqueId());
        plugin.lobby().sendToLobby(p, true);
        checkLast();
    }

    private void checkLast() {
        if (open() || phase == Phase.ENDING) return;
        if (alive.size() <= 1) endGame(alive.isEmpty() ? null : alive.iterator().next());
    }

    public void shutdown() {
        cancelJudge();
        for (Player p : online()) p.teleport(plugin.lobby().spawn());
        for (UUID u : editors) { Player p = Bukkit.getPlayer(u); if (p != null) p.teleport(plugin.lobby().spawn()); }
        if (guardian != null) guardian.remove();
        removeHolos();
    }

    // ---------------------------------------------------------------- scoreboard

    private void sidebar(Player p) {
        List<String> lines = new ArrayList<>();
        lines.add(Lang.t(p, "spb.sb.round", round));
        lines.add(Lang.t(p, "spb.sb.build", build == null ? "-" : SbBuilds.label(p, build.name())));
        if (phase == Phase.BUILD) lines.add(Lang.t(p, "spb.sb.time", countdown));
        lines.add(" ");
        lines.add(Lang.t(p, "spb.sb.alive", alive.size()));
        if (alive.contains(p.getUniqueId())) lines.add(Lang.t(p, "spb.sb.acc", accuracy.getOrDefault(p.getUniqueId(), 0)));
        eu.theredline.core.Boards.gameBoard(p, NAME + (id > 1 ? " #" + id : ""), "<aqua><bold>⌂ SPEED BUILDERS", lines);
    }

    // ---------------------------------------------------------------- the build editor (admins)

    private Location editorSpot() {
        return new Location(world, EDIT_X + 0.5, Y, EDIT_Z + H + 3.5, 180, 15);
    }

    private boolean inEditArea(Block b) {
        return inBox(b.getX() - (EDIT_X - H), b.getY() - Y, b.getZ() - (EDIT_Z - H)) || inEditFloor(b);
    }

    /** The island floor under the editing area: admins may change it too, it's saved with the build. */
    private boolean inEditFloor(Block b) {
        int dx = b.getX() - (EDIT_X - H), dz = b.getZ() - (EDIT_Z - H);
        return b.getY() == Y - 1 && dx >= 0 && dz >= 0 && dx < SbBuilds.SIZE && dz < SbBuilds.SIZE;
    }

    /** /admin -> Minigame editing -> Speed Builders: to the editor island in creative with the editor tools. */
    public void openEditor(Player p) {
        plugin.leaveQueues(p);
        editors.add(p.getUniqueId());
        p.teleport(editorSpot());
        p.setGameMode(GameMode.CREATIVE);
        p.getInventory().clear();
        giveEditorTools(p);
        Lang.msg(p, "spb.ed.welcome", builds().all().size());
    }

    /** The editor's tools (again with /tools). False when this player isn't in the editor. */
    public boolean giveEditorTools(Player p) {
        if (!editors.contains(p.getUniqueId())) return false;
        p.getInventory().setItem(0, Items.tag(Items.make(Material.LIME_DYE, Lang.t(p, "spb.ed.save"), Lang.lines(p, "spb.ed.save.lore")), "spb_ed_save"));
        p.getInventory().setItem(1, Items.tag(Items.make(Material.BOOK, Lang.t(p, "spb.ed.list"), Lang.lines(p, "spb.ed.list.lore")), "spb_ed_list"));
        p.getInventory().setItem(2, Items.tag(Items.make(Material.SPONGE, Lang.t(p, "spb.ed.clear")), "spb_ed_clear"));
        p.getInventory().setItem(8, Items.tag(Items.make(Material.RED_DYE, Lang.t(p, "spb.ed.leave")), "spb_ed_leave"));
        return true;
    }

    /** End rods mark the corners of the editing area. */
    private void editorFrame() {
        if (editors.isEmpty() || world == null) return;
        int x0 = EDIT_X - H, z0 = EDIT_Z - H, s = SbBuilds.SIZE;
        for (int[] k : new int[][]{{0, 0}, {s, 0}, {0, s}, {s, s}})
            for (int y = 0; y <= s; y++) world.spawnParticle(Particle.END_ROD, x0 + k[0], Y + y, z0 + k[1], 1, 0, 0, 0, 0);
    }

    private void saveEdit(Player p, String name) {
        Map<Integer, BlockData> m = new HashMap<>();
        for (int x = 0; x < SbBuilds.SIZE; x++) for (int y = 0; y < SbBuilds.SIZE; y++) for (int z = 0; z < SbBuilds.SIZE; z++) {
            Block b = world.getBlockAt(EDIT_X - H + x, Y + y, EDIT_Z - H + z);
            if (!b.getType().isAir()) m.put(SbBuilds.Build.index(x, y, z), b.getBlockData().clone());
        }
        Map<Integer, EntityType> mobs = mobCells(mobs(EDIT_MOB), EDIT_X - H, EDIT_Z - H, new int[1]);
        // the floor: what differs from the island's grass (a hole counts as grass)
        Map<Integer, BlockData> floor = new HashMap<>();
        for (int x = 0; x < SbBuilds.SIZE; x++) for (int z = 0; z < SbBuilds.SIZE; z++) {
            Block b = world.getBlockAt(EDIT_X - H + x, Y - 1, EDIT_Z - H + z);
            if (!b.getType().isAir() && b.getType() != Material.GRASS_BLOCK) floor.put(x + z * SbBuilds.SIZE, b.getBlockData().clone());
        }
        if (m.isEmpty() && mobs.isEmpty() && floor.isEmpty()) {
            Lang.msg(p, "spb.ed.empty");
            return;
        }
        boolean existed = builds().get(name) != null;
        builds().put(new SbBuilds.Build(name, m, mobs, floor));
        Lang.msg(p, existed ? "spb.ed.updated" : "spb.ed.saved", name, m.size());
        eu.theredline.core.Sfx.play(p, eu.theredline.core.Sfx.ACHIEVEMENT, 0.7f, 1.4f);
    }

    private void loadEdit(SbBuilds.Build b) {
        for (int x = 0; x < SbBuilds.SIZE; x++) for (int y = 0; y < SbBuilds.SIZE; y++) for (int z = 0; z < SbBuilds.SIZE; z++)
            world.getBlockAt(EDIT_X - H + x, Y + y, EDIT_Z - H + z).setType(Material.AIR, false);
        for (Entity e : mobs(EDIT_MOB)) e.remove();
        pasteAt(EDIT_X - H, EDIT_Z - H, b, EDIT_MOB);
        floorAt(EDIT_X - H, EDIT_Z - H, b);
    }

    private void listMenu(Player p) {
        Menu m = Menu.paint(p, PackArt.Theme.ADMIN, 6, Lang.t(p, "spb.ed.list"));
        List<SbBuilds.Build> all = builds().all();
        for (int i = 0; i < all.size() && i < 45; i++) {
            SbBuilds.Build b = all.get(i);
            int d = builds().difficulty(b);
            List<String> lore = new ArrayList<>(Lang.lines(p, "spb.ed.item.lore", b.blocks().size(), b.mobs().size()));
            lore.add("");
            lore.add(Lang.t(p, "spb.ed.diff", Lang.t(p, "spb.diff." + d), Lang.t(p, builds().difficultySet(b) ? "spb.ed.diff.set" : "spb.ed.diff.guess")));
            lore.add(Lang.t(p, "spb.ed.diff.click"));
            m.set(i, Items.make(b.icon(), "<white><bold>" + b.name() + " " + Lang.t(p, "spb.diff." + d), lore), e -> {
                if (e.isRightClick() && !e.isShiftClick()) {
                    int nd = builds().nextDifficulty(b);
                    Lang.msg(p, "spb.ed.diff.done", b.name(), Lang.t(p, "spb.diff." + nd));
                    listMenu(p);
                } else if (e.isShiftClick() && e.isRightClick()) {
                    builds().remove(b.name());
                    Lang.msg(p, "spb.ed.deleted", b.name());
                    listMenu(p);
                } else {
                    loadEdit(b);
                    p.closeInventory();
                    Lang.msg(p, "spb.ed.loaded", b.name());
                }
            });
        }
        m.set(49, Items.make(Material.BARRIER, Lang.t(p, "word.close")), e -> p.closeInventory());
        m.fill(Material.GRAY_STAINED_GLASS_PANE);
        p.openInventory(m.getInventory());
    }

    private void leaveEditor(Player p) {
        editors.remove(p.getUniqueId());
        p.setGameMode(GameMode.ADVENTURE);
        plugin.lobby().sendToLobby(p, true);
    }

    // ---------------------------------------------------------------- rules

    private boolean inArena(Entity e) {
        return world != null && e.getWorld().equals(world);
    }

    /** May this player build on this island block right now? */
    private boolean canBuild(Player p, Block b) {
        Integer plot = players.get(p.getUniqueId());
        return phase == Phase.BUILD && plot != null && alive.contains(p.getUniqueId()) && inArea(plot, b);
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onUse(PlayerInteractEvent e) {
        Player p = e.getPlayer();
        if (!inArena(p) || !editors.contains(p.getUniqueId())) return;
        String tag = Items.tag(e.getItem());
        if (tag == null || !tag.startsWith("spb_ed_")) return;
        e.setCancelled(true);
        switch (tag) {
            case "spb_ed_save" -> plugin.chat().ask(p, "spb.ed.name", name -> {
                // a dot would split the name in the file, tags would show in menus
                String clean = name.replace('.', ' ').replace('<', ' ').replace('>', ' ').trim();
                if (clean.isEmpty()) return;
                if (p.isOnline() && editors.contains(p.getUniqueId())) saveEdit(p, clean.length() > 32 ? clean.substring(0, 32) : clean);
            });
            case "spb_ed_list" -> listMenu(p);
            case "spb_ed_clear" -> {
                loadEdit(new SbBuilds.Build("", Map.of()));
                Lang.msg(p, "spb.ed.cleared");
            }
            case "spb_ed_leave" -> leaveEditor(p);
            default -> {}
        }
    }

    /**
     * Blocks of the game can't be used (doors of the shown build, beds, farmland underfoot...) except on your
     * own island while building; beds never (they would set the spawn point).
     */
    @EventHandler(priority = EventPriority.LOW)
    public void onBlockUse(PlayerInteractEvent e) {
        Player p = e.getPlayer();
        Block b = e.getClickedBlock();
        if (!inArena(p) || b == null || editors.contains(p.getUniqueId())) return;
        if (e.getAction() == Action.PHYSICAL) {
            e.setCancelled(true);
            return;
        }
        // only things that do something when clicked (doors, chests, beds...): denying a plain block, like the
        // island's floor under the build zone, also stops placing a block against it
        if (b.getBlockData() instanceof Bed || !canBuild(p, b) && b.getType().isInteractable()) e.setUseInteractedBlock(Event.Result.DENY);
    }

    /** Spawn eggs put a mob that stands still into the build area (one per block). */
    @EventHandler(priority = EventPriority.HIGH)
    public void onEgg(PlayerInteractEvent e) {
        Player p = e.getPlayer();
        ItemStack it = e.getItem();
        if (!inArena(p) || it == null || !it.getType().name().endsWith("_SPAWN_EGG")) return;
        e.setCancelled(true);
        EntityType t = SbBuilds.mobOf(it.getType());
        Block clicked = e.getClickedBlock();
        if (t == null || e.getAction() != Action.RIGHT_CLICK_BLOCK || clicked == null) return;
        Block target = clicked.isReplaceable() ? clicked : clicked.getRelative(e.getBlockFace());
        boolean editor = editors.contains(p.getUniqueId());
        if (editor ? !inEditArea(target) : !canBuild(p, target)) return;
        if (!target.isPassable() || mobIn(target) != null) return;
        Location l = target.getLocation().add(0.5, 0, 0.5);
        Vector look = p.getLocation().toVector().subtract(l.toVector()).setY(0);
        if (look.lengthSquared() > 0.01) l.setDirection(look);
        spawnMob(l, t, editor ? EDIT_MOB : "spb_p" + players.get(p.getUniqueId()));
        if (p.getGameMode() != GameMode.CREATIVE) it.setAmount(it.getAmount() - 1);
        p.playSound(l, Sound.ENTITY_CHICKEN_EGG, 0.8f, 1.2f);
    }

    @EventHandler(ignoreCancelled = true)
    public void onEntityUse(PlayerInteractEntityEvent e) {
        if (inArena(e.getPlayer())) e.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent e) {
        Player p = e.getPlayer();
        if (!inArena(p)) return;
        // a door or a bed: both halves have to fit, and the other half must be free of mobs
        for (Block b : parts(e.getBlock())) {
            boolean ok = editors.contains(p.getUniqueId()) ? inEditArea(b) : canBuild(p, b);
            if (!ok || mobIn(b) != null) {
                e.setCancelled(true);
                // say why, so a refused block is never a mystery
                if (!editors.contains(p.getUniqueId())) p.sendActionBar(Text.mm(Lang.t(p, mobIn(b) != null ? "spb.cant.mob"
                        : phase != Phase.BUILD ? "spb.cant.phase" : !alive.contains(p.getUniqueId()) ? "spb.cant.out" : "spb.cant.area")));
                return;
            }
        }
    }

    /** Blocks break at once while building, and the block goes back into the inventory. */
    @EventHandler(ignoreCancelled = true)
    public void onDamage(BlockDamageEvent e) {
        Player p = e.getPlayer();
        if (!inArena(p) || editors.contains(p.getUniqueId())) return;
        if (canBuild(p, e.getBlock())) e.setInstaBreak(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onBreak(BlockBreakEvent e) {
        Player p = e.getPlayer();
        if (!inArena(p)) return;
        if (editors.contains(p.getUniqueId())) {
            if (!inEditArea(e.getBlock())) e.setCancelled(true);
            return;
        }
        if (!canBuild(p, e.getBlock())) {
            e.setCancelled(true);
            return;
        }
        e.setDropItems(false);
        e.setExpToDrop(0);
        // one item back for a whole door or bed, whichever half was hit
        BlockData d = e.getBlock().getBlockData();
        List<ItemStack> back = secondary(d) ? List.of(new ItemStack(d.getPlacementMaterial())) : items(d);
        for (ItemStack it : back) if (it.getType().isItem() && !it.getType().name().endsWith("BUCKET")) p.getInventory().addItem(it);
    }

    /** Buckets: only into your own build area, and they never run out (or fill up). */
    @EventHandler(ignoreCancelled = true)
    public void onBucket(PlayerBucketEmptyEvent e) {
        Player p = e.getPlayer();
        if (!inArena(p) || editors.contains(p.getUniqueId())) return;
        if (!canBuild(p, e.getBlock())) e.setCancelled(true);
        else e.setItemStack(new ItemStack(e.getBucket()));
    }

    @EventHandler(ignoreCancelled = true)
    public void onBucket(PlayerBucketFillEvent e) {
        Player p = e.getPlayer();
        if (!inArena(p) || editors.contains(p.getUniqueId())) return;
        if (!canBuild(p, e.getBlock())) e.setCancelled(true);
        else e.setItemStack(new ItemStack(Material.BUCKET));
    }

    /** No crafting more blocks out of the given ones. */
    @EventHandler(ignoreCancelled = true)
    public void onCraft(CraftItemEvent e) {
        if (inArena(e.getWhoClicked()) && !editors.contains(e.getWhoClicked().getUniqueId())) e.setCancelled(true);
    }

    @EventHandler
    public void onFlow(BlockFromToEvent e) {
        if (world != null && e.getBlock().getWorld().equals(world)) e.setCancelled(true);
    }

    /** Sand doesn't fall, farmland isn't trampled, debris never lands. */
    @EventHandler
    public void onChange(EntityChangeBlockEvent e) {
        if (inArena(e.getEntity())) e.setCancelled(true);
    }

    @EventHandler
    public void onItem(ItemSpawnEvent e) {
        if (inArena(e.getEntity())) e.setCancelled(true);
    }

    /** Zombies and skeletons of the builds don't burn in the sun. */
    @EventHandler
    public void onCombust(EntityCombustEvent e) {
        if (inArena(e.getEntity())) e.setCancelled(true);
    }

    /** Nothing gets hurt; hitting a mob of your own build takes it back as a spawn egg. */
    @EventHandler
    public void onHurt(EntityDamageEvent e) {
        if (!inArena(e.getEntity())) return;
        e.setCancelled(true);
        if (!(e instanceof EntityDamageByEntityEvent ev) || !(ev.getDamager() instanceof Player p)) return;
        Entity mob = e.getEntity();
        Set<String> tags = mob.getScoreboardTags();
        if (!tags.contains(MOB)) return;
        if (editors.contains(p.getUniqueId())) {
            if (tags.contains(EDIT_MOB)) mob.remove();
            return;
        }
        Integer plot = players.get(p.getUniqueId());
        if (phase != Phase.BUILD || plot == null || !alive.contains(p.getUniqueId()) || !tags.contains("spb_p" + plot)) return;
        Material egg = SbBuilds.egg(mob.getType());
        world.spawnParticle(Particle.POOF, mob.getLocation().add(0, 0.5, 0), 8, 0.3, 0.3, 0.3, 0.02);
        mob.remove();
        if (egg != null) p.getInventory().addItem(new ItemStack(egg));
        p.playSound(p.getLocation(), Sound.ENTITY_ITEM_PICKUP, 0.6f, 1.2f);
    }

    @EventHandler
    public void onHunger(FoodLevelChangeEvent e) {
        if (inArena(e.getEntity())) e.setCancelled(true);
    }

    @EventHandler
    public void onDrop(PlayerDropItemEvent e) {
        if (inArena(e.getPlayer())) e.setCancelled(true);
    }

    @EventHandler
    public void onPickup(EntityPickupItemEvent e) {
        if (inArena(e.getEntity())) e.setCancelled(true);
    }

    /** Double jump while building (a second press of jump in the air). */
    @EventHandler
    public void onDoubleJump(org.bukkit.event.player.PlayerToggleFlightEvent e) {
        Player p = e.getPlayer();
        if (!inArena(p) || editors.contains(p.getUniqueId()) || p.getGameMode() != GameMode.SURVIVAL || !alive.contains(p.getUniqueId())) return;
        e.setCancelled(true);
        p.setFlying(false);
        p.setAllowFlight(false);
        p.setVelocity(p.getLocation().getDirection().setY(0).multiply(0.5).setY(0.75));
        p.setFallDistance(0);
        p.playSound(p.getLocation(), Sound.ENTITY_BAT_TAKEOFF, 0.6f, 1.4f);
        world.spawnParticle(Particle.CLOUD, p.getLocation(), 10, 0.3, 0.1, 0.3, 0.02);
    }

    /**
     * Back on the ground: the double jump again. Jumping over to another island: back to your own.
     * Falling off an island: back to it; an eliminated builder (falling with their island) starts watching.
     */
    @EventHandler
    public void onMove(PlayerMoveEvent e) {
        Player p = e.getPlayer();
        if (!inArena(p)) return;
        Integer plot = players.get(p.getUniqueId());
        boolean builder = plot != null && alive.contains(p.getUniqueId()) && p.getGameMode() != GameMode.SPECTATOR && !open();
        if (builder && phase == Phase.BUILD && p.getGameMode() == GameMode.SURVIVAL && !p.getAllowFlight() && ((Entity) p).isOnGround()) p.setAllowFlight(true);
        if (builder && e.getFrom().getBlockX() != e.getTo().getBlockX() || builder && e.getFrom().getBlockZ() != e.getTo().getBlockZ()) {
            int[] c = center(plot);
            if (Math.hypot(e.getTo().getX() - c[0] - 0.5, e.getTo().getZ() - c[1] - 0.5) > ISLAND + 3) {
                p.teleport(spawn(plot));
                p.setVelocity(new Vector());
                Lang.msg(p, "spb.ownisland");
                p.playSound(p.getLocation(), Sound.ENTITY_ENDERMAN_TELEPORT, 0.6f, 1.2f);
                return;
            }
        }
        if (e.getTo().getY() > Y - 15) return;
        if (editors.contains(p.getUniqueId())) p.teleport(editorSpot());
        else if (plot != null && alive.contains(p.getUniqueId())) { if (p.getGameMode() != GameMode.SPECTATOR) p.teleport(spawn(plot)); }
        else if (plot != null) toSpectator(p);
        else p.teleport(viewpoint());
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        Player p = e.getPlayer();
        queue.remove(p.getUniqueId());
        queueBars.values().forEach(p::hideBossBar);
        editors.remove(p.getUniqueId());
        if (players.remove(p.getUniqueId()) != null) {
            alive.remove(p.getUniqueId());
            for (Player o : online()) Lang.msg(o, "mg.quit", eu.theredline.core.Disguise.shown(p));
            Bukkit.getScheduler().runTask(plugin, this::checkLast);
        }
    }

    /** An admin who left the editor any other way (e.g. /lobby) is no longer an editor. */
    @EventHandler
    public void onWorld(org.bukkit.event.player.PlayerChangedWorldEvent e) {
        if (world != null && e.getFrom().equals(world)) editors.remove(e.getPlayer().getUniqueId());
    }

    /** Admins who left the editor any other way (e.g. /lobby). */
    public boolean editing(Player p) {
        return editors.contains(p.getUniqueId()) && inArena(p);
    }
}
