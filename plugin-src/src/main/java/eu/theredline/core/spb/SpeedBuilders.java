package eu.theredline.core.spb;

import eu.theredline.core.Arena;
import eu.theredline.core.Items;
import eu.theredline.core.Lang;
import eu.theredline.core.Menu;
import eu.theredline.core.MenuPaint;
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
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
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
 * Guardian ({@link SbGuardian}) judges, in six to eight seconds: who is safe, the best first, a look between the last
 * two, and the island of the least accurate build (ties: the slowest) goes down in one of several ways ({@link SbDoom}).
 * Some rounds have a whim of the Guardian ({@link SbTwist}), the queue votes how often ({@link SbMode}), and everyone can
 * ask him for help three times ({@link SbPower}). While looking he may offer a deal ({@link SbDeal}), a red button beside
 * the build begs to be pressed ({@link SbButton}), and whoever finishes first may play a trick on the rest ({@link SbTrick}).
 * Every right block sounds a note of the music that is playing ({@link SbMusic}); many in a row bring one more helper.
 * With two or three players everybody has two lives.
 * The last builder standing wins.
 */
public final class SpeedBuilders implements Arena {
    public enum Phase { IDLE, COUNTDOWN, SHOW, BUILD, JUDGE, ENDING }

    public static final String NAME = "Guardian Isles";
    static final int Y = 100;
    static final int ISLAND = 7;
    private static final int PLOTS = 8, RADIUS = 28, VERSION = 3;
    /** Seconds to look at an easy, a medium and a hard build: three times the blocks need more than the same ten seconds. */
    private static final int[] SHOW_SECONDS = {10, 13, 16};
    /** Half the build area (it runs from centre - H to centre + H). */
    private static final int H = SbBuilds.SIZE / 2;
    /** The admin's editing island, away from the game. */
    private static final int EDIT_X = 0, EDIT_Z = 200;
    /** Tags: mobs of the builds (+ "spb_p" + island), mobs on the editor island, the score labels, what a helper shows; the helper item. */
    private static final String MOB = "spb_mob", EDIT_MOB = "spb_edit", HOLO = "spb_holo", GHOST = "spb_ghost", POWER = "spb_power", HEN = "spb_hen",
            DEAL = "spb_deal", MUSIC = "spb_music", TRICK = "spb_trick_", MERCY = "spb_trick_mercy", WATCH = "spb_trick_watch";
    /** The last slot of the hotbar is the helper's. */
    private static final int POWER_SLOT = 8;
    /** So many right blocks in a row bring a helper, once a round. */
    private static final int COMBO = 20;

    private final RedlineCore plugin;
    private final int id;
    private final Random rnd = new Random();
    private World world;
    private Phase phase = Phase.IDLE;
    private int countdown, endTimer, round;
    private SbBuilds.Build build;
    private final List<String> usedBuilds = new ArrayList<>();
    private SbGuardian guardian;
    private SbDoom doom;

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

    /** Who the Guardian goes for this round, the worst first (empty = nobody), and what they were called. */
    private final List<UUID> judged = new ArrayList<>();
    private final Map<UUID, String> names = new HashMap<>();
    /** Things that happen a few ticks later in the same part of the round, cancelled when the game ends early. */
    private final List<BukkitTask> steps = new ArrayList<>();
    private SbDoom.Kind lastDoom;

    /** What the queue voted for and what is played now. */
    private final Map<UUID, SbMode> modeVotes = new HashMap<>();
    private SbMode mode = SbMode.WHIMS;
    /** This round's whim (null = none) and those the game has had. */
    private SbTwist twist;
    private final Set<SbTwist> hadTwists = new HashSet<>();
    /** How many rounds this game can last at most, how long this round's look and building were at the start. */
    private int rounds, total;
    /** Lives everyone starts with. */
    private int hearts = 1;
    private final Map<UUID, Integer> lives = new HashMap<>();
    /** The helpers a player still has (the first one is in their hand), and when they last used or changed one. */
    private final Map<UUID, List<SbPower>> powers = new HashMap<>();
    private final Map<UUID, Long> powerClick = new HashMap<>();
    /** Who has looked enough and wants to build. */
    private final Set<UUID> ready = new HashSet<>();
    private final SbMusic music;
    private SbMusic.Tune lastTune;
    /** What the Guardian offers in this round, and who has agreed; who has already won a life that way in this game. */
    private final Map<UUID, SbDeal> offers = new HashMap<>();
    private final Set<UUID> agreed = new HashSet<>(), lifeWon = new HashSet<>();
    /** Whose time was up before the others' (the deal for haste). */
    private final Set<UUID> locked = new HashSet<>();
    /** Right blocks in a row, the best run in this game, the cells that have counted this round, who got a helper for it. */
    private final Map<UUID, Integer> combo = new HashMap<>(), bestCombo = new HashMap<>();
    private final Map<UUID, Set<Integer>> counted = new HashMap<>();
    private final Set<UUID> comboPaid = new HashSet<>();
    /** The other halves of the doors and beds being broken right now: their item has been given back already. */
    private final Set<Block> halves = new HashSet<>();
    private final List<SbButton> buttons = new ArrayList<>();
    /** The one choosing a trick to play on the others (null = nobody). */
    private UUID trickster;
    /** The music has stopped and nobody may move: where everyone stood (whoever has been caught isn't in it any more). */
    private boolean frozen;
    private final Map<UUID, Location> stood = new HashMap<>();
    /** How long the building was to take when it began (the button can add to it). */
    private int span;

    public SpeedBuilders(RedlineCore plugin, int id) {
        this.plugin = plugin;
        this.id = id;
        music = new SbMusic(p -> !plugin.data(p).sbMusicOff, this::band, () -> { if (guardian != null) guardian.beat(); });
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
        doom = new SbDoom(plugin, world);
        Bukkit.getScheduler().runTaskTimer(plugin, this::second, 20L, 20L);
        Bukkit.getScheduler().runTaskTimer(plugin, () -> { if (guardian != null) guardian.tick(); }, 20L, SbGuardian.STEP);
        Bukkit.getScheduler().runTaskTimer(plugin, () -> { if (!open()) music.tick(online()); }, 20L, 1L);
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

    static int[] center(int i) {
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
            if ((t.contains(MOB) && !t.contains(EDIT_MOB)) || t.contains(HOLO) || t.contains(GHOST) || t.contains(HEN) || t.contains(SbButton.TAG) || t.contains(SbDoom.DEBRIS)) e.remove();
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
        return middle(world, plot);
    }

    static Location middle(World w, int plot) {
        int[] c = center(plot);
        return new Location(w, c[0] + 0.5, Y + 1, c[1] + 0.5);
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

    /** The build grows on the islands from the ground up, its mobs come last. */
    private void grow(SbBuilds.Build b) {
        int s = SbBuilds.SIZE, top = b.blocks().keySet().stream().mapToInt(i -> i / (s * s)).max().orElse(0);
        for (UUID u : alive) {
            int plot = players.get(u);
            clearArea(plot);
            floorAt(corner(plot)[0], corner(plot)[1], b);
        }
        for (int layer = 0; layer <= top; layer++) {
            int y = layer;
            later(Phase.SHOW, 2 + y * 2, () -> {
                for (UUID u : alive) {
                    int[] c = corner(players.get(u));
                    b.blocks().forEach((i, d) -> { if (i / (s * s) == y) world.getBlockAt(c[0] + i % s, Y + y, c[1] + (i / s) % s).setBlockData(d, false); });
                    world.spawnParticle(Particle.END_ROD, middle(players.get(u)).add(0, y - 0.5, 0), 8, 2, 0.1, 2, 0.01);
                    world.playSound(middle(players.get(u)), Sound.BLOCK_AMETHYST_BLOCK_PLACE, 1f, 0.7f + y * 0.15f);
                }
            });
        }
        later(Phase.SHOW, 4 + top * 2, () -> { for (UUID u : alive) mobsAt(corner(players.get(u))[0], corner(players.get(u))[1], b, "spb_p" + players.get(u)); });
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
        mobsAt(x0, z0, b, tag);
    }

    private void mobsAt(int x0, int z0, SbBuilds.Build b, String tag) {
        int s = SbBuilds.SIZE;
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
    static boolean secondary(BlockData d) {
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

    private String name(UUID u) {
        Player p = u == null ? null : Bukkit.getPlayer(u);
        return p == null ? "?" : eu.theredline.core.Disguise.shown(p);
    }

    // ---------------------------------------------------------------- times

    /** Shorter every round; bigger builds get more, and nobody needs a minute for seven blocks. */
    private int buildSeconds() {
        int start = plugin.getConfig().getInt("speedbuilders.build-seconds", 40);
        int step = plugin.getConfig().getInt("speedbuilders.shorter-by", 2);
        int min = plugin.getConfig().getInt("speedbuilders.min-seconds", 15);
        int units = build.mobs().size();
        for (BlockData d : build.blocks().values()) if (!secondary(d)) units++;
        double s = Math.min(Math.max(min, start - step * (round - 1)) + Math.min(25, units / 6.0), 15 + units * 0.9);
        return Math.max(min, (int) Math.round(s * mode.build) + (twist == SbTwist.GLIMPSE ? 6 : twist == SbTwist.STATUES ? 8 : 0));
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
        modeVotes.remove(p.getUniqueId());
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
                    p.sendActionBar(Text.mm(Lang.t(p, ready.contains(p.getUniqueId()) ? "spb.bar.ready" : "spb.bar.show", countdown, ready.size(), alive.size())));
                    if (countdown <= 3) p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_HAT, 0.8f, 1.2f);
                }
            }
            case BUILD -> building();
            case JUDGE -> { } // the judging runs on its own steps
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
        cancelSteps();
        players.clear();
        alive.clear();
        usedBuilds.clear();
        hadTwists.clear();
        lives.clear();
        powers.clear();
        lifeWon.clear();
        bestCombo.clear();
        clearRound();
        round = 0;
        mode = voted();
        modeVotes.clear();
        // few players: a second chance, so that the game isn't over after a single round
        hearts = ps.size() <= plugin.getConfig().getInt("speedbuilders.two-lives-up-to", 3) ? 2 : 1;
        rounds = Math.max(1, ps.size() * hearts - 1);
        build(world);
        if (guardian != null) guardian.remove();
        guardian = new SbGuardian(plugin, world);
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
            lives.put(p.getUniqueId(), hearts);
            if (mode.powers) powers.put(p.getUniqueId(), new ArrayList<>(List.of(SbPower.values())));
            guardian.crystal(plots.get(i), middle(plots.get(i)));
            p.closeInventory();
            plugin.cosmetics().stopMorph(p);
            p.teleport(spawn(plots.get(i)));
            p.getInventory().clear();
            p.setGameMode(GameMode.ADVENTURE);
            p.setAllowFlight(false);
            p.setHealth(Math.min(20, p.getHealth() + 20));
            p.setFoodLevel(20);
            Lang.msg(p, "spb.howto");
            Lang.msg(p, "spb.mode.now", Lang.t(p, mode.key()), Lang.t(p, mode.key() + ".lore").replace("\n", " "));
            if (hearts > 1) Lang.msg(p, "spb.life.start", hearts);
        }
        // he falls out of the sky to a fanfare
        guardian.arrive();
        music.stop();
        music.phrase(null, Sound.BLOCK_NOTE_BLOCK_TRUMPET, 4, 0.5f, 60, 60, 64, 67, 0, 64, 67);
        music.phrase(null, Sound.BLOCK_NOTE_BLOCK_BASS, 4, 0.6f, 36, 0, 36, 43, 0, 43, 48);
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

    // ---------------------------------------------------------------- the vote about the mode

    /** Most votes win, a tie is decided at random; nobody voted: the usual game. */
    private SbMode voted() {
        Map<SbMode, Integer> n = tally();
        if (n.isEmpty()) return SbMode.WHIMS;
        int best = Collections.max(n.values());
        List<SbMode> top = n.entrySet().stream().filter(e -> e.getValue() == best).map(Map.Entry::getKey).toList();
        return top.get(rnd.nextInt(top.size()));
    }

    private Map<SbMode, Integer> tally() {
        Map<SbMode, Integer> n = new EnumMap<>(SbMode.class);
        modeVotes.forEach((u, m) -> {
            Player p = Bukkit.getPlayer(u);
            if (p != null && queue.contains(u)) n.merge(m, eu.theredline.core.MapVote.weightOf(p), Integer::sum);
        });
        return n;
    }

    /** The hotbar button in the game lobby. */
    public ItemStack modeItem(Player p) {
        SbMode mine = modeVotes.get(p.getUniqueId());
        return Items.make(mine == null ? Material.COMPARATOR : mine.icon, Lang.t(p, "spb.mode.item"), Lang.lines(p, "spb.mode.item.lore", mine == null ? Lang.t(p, "spb.mode.none") : Lang.t(p, mine.key())));
    }

    public void modeMenu(Player p) {
        Menu m = Menu.paint(p, 3, Lang.t(p, "spb.mode.title"));
        Map<SbMode, Integer> n = tally();
        for (SbMode mo : SbMode.values()) {
            List<String> lore = new ArrayList<>(Lang.lines(p, mo.key() + ".lore"));
            lore.add("");
            lore.add(Lang.t(p, "spb.mode.votes", n.getOrDefault(mo, 0)));
            ItemStack it = Items.make(mo.icon, "<aqua><bold>" + Lang.t(p, mo.key()), lore);
            m.set(10 + 2 * mo.ordinal(), modeVotes.get(p.getUniqueId()) == mo ? Items.glow(it) : it, e -> {
                if (!queue.contains(p.getUniqueId())) {
                    p.closeInventory();
                    return;
                }
                if (modeVotes.put(p.getUniqueId(), mo) != mo) for (Player o : queued()) Lang.msg(o, "spb.mode.voted", eu.theredline.core.Disguise.shown(p), Lang.t(o, mo.key()));
                p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_PLING, 0.8f, 1.4f);
                if ("spb_mode".equals(Items.tag(p.getInventory().getItem(1)))) p.getInventory().setItem(1, Items.tag(modeItem(p), "spb_mode"));
                modeMenu(p);
            });
        }
        p.openInventory(m.getInventory());
    }

    /** What the Guardian feels like this round (null = nothing); every whim once before one comes again. */
    private SbTwist whim() {
        if (mode == SbMode.WHIMS && round == 1 || rnd.nextDouble() >= mode.whims) return null;
        List<SbTwist> can = new ArrayList<>(List.of(SbTwist.values()));
        if (alive.size() < 2) can.removeAll(List.of(SbTwist.SWAP, SbTwist.IMPATIENT));
        // two at once only while enough are left, and never two lives
        if (alive.size() < 5 || lives.values().stream().anyMatch(l -> l > 1)) can.remove(SbTwist.HUNGRY);
        List<SbTwist> fresh = new ArrayList<>(can);
        fresh.removeAll(hadTwists);
        if (fresh.isEmpty()) {
            hadTwists.clear();
            fresh = can;
        }
        SbTwist t = fresh.get(rnd.nextInt(fresh.size()));
        hadTwists.add(t);
        return t;
    }

    private void nextRound() {
        round++;
        removeHolos();
        guardian.rest();
        guardian.watch(List.of());
        // harder as the game goes on, whatever its length: easy builds first, medium in its middle, hard at the end (or the nearest that is left)
        double part = rounds <= 1 ? 0 : (round - 1) / (double) (rounds - 1);
        int want = part < 0.3 ? 0 : part < 0.7 ? 1 : 2;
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
        judged.clear();
        ready.clear();
        clearRound();
        twist = whim();
        phase = Phase.SHOW;
        total = countdown = Math.max(4, (int) Math.round(SHOW_SECONDS[builds().difficulty(build)] * mode.look * (twist == SbTwist.GLIMPSE ? 0.5 : 1)));
        for (UUID u : alive) guardian.score(players.get(u), -1);
        grow(build);
        if (round == 1) later(Phase.SHOW, 34, () -> music.play(SbMusic.Tune.LOOK));
        else music.play(SbMusic.Tune.LOOK);
        SbTwist whim = twist;
        if (whim != null) {
            for (Player p : online()) Lang.msg(p, "spb.whim.now", Lang.t(p, twist.key()), Lang.t(p, twist.key() + ".how"));
            guardian.say("whim", 3);
            // (a short look isn't covered by one more title)
            if (whim != SbTwist.GLIMPSE) later(Phase.SHOW, 34, () -> {
                for (Player p : online()) {
                    p.showTitle(Title.title(Text.mm(Lang.t(p, "spb.whim.title", Lang.t(p, twist.key()))), Text.mm("<gray>" + Lang.t(p, twist.key() + ".how")),
                            Title.Times.times(Duration.ofMillis(100), Duration.ofMillis(1700), Duration.ofMillis(200))));
                    p.playSound(p.getLocation(), Sound.ENTITY_ILLUSIONER_CAST_SPELL, 0.7f, 1.2f);
                }
            });
        }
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
            p.showTitle(Title.title(Text.mm(whim == SbTwist.GLIMPSE ? Lang.t(p, "spb.whim.title", Lang.t(p, whim.key())) : Lang.t(p, "spb.show.title", round)), Text.mm(Lang.t(p, "spb.show.sub", SbBuilds.label(p, build.name())) + " " + Lang.t(p, "spb.diff." + builds().difficulty(build))),
                    Title.Times.times(Duration.ofMillis(100), Duration.ofMillis(1400), Duration.ofMillis(200))));
            p.playSound(p.getLocation(), Sound.ENTITY_ELDER_GUARDIAN_AMBIENT, 0.7f, 1.2f);
            if (in) lookItems(p);
        }
        if (!offers.isEmpty() && whim == null) guardian.say("deal", 4);
    }

    private void startBuilding() {
        phase = Phase.BUILD;
        cancelSteps();
        total = countdown = span = buildSeconds();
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
        List<ItemStack> kit = new ArrayList<>();
        need.forEach((m, n) -> kit.add(new ItemStack(m, n)));
        if (twist == SbTwist.JUNK) {
            kit.addAll(junk(need.keySet()));
            Collections.shuffle(kit, rnd);
        }
        if (twist == SbTwist.NIGHT) world.setTime(18000);
        guardian.watch(alive.stream().map(u -> middle(players.get(u))).toList());
        music.play(tune());
        startDeals();
        placeButtons();
        if (twist == SbTwist.HENS) for (UUID u : alive) hens(players.get(u), 4);
        for (UUID u : alive) {
            clearArea(players.get(u));
            world.spawnParticle(Particle.POOF, middle(players.get(u)).add(0, 1.5, 0), 40, 2, 2, 2, 0.03);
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
            // the helper first: then no material takes its slot
            powerItem(p, POWER_SLOT);
            for (ItemStack it : kit) p.getInventory().addItem(it.clone());
            if (twist == SbTwist.MOON) {
                p.addPotionEffect(new org.bukkit.potion.PotionEffect(org.bukkit.potion.PotionEffectType.JUMP_BOOST, 20 * 90, 3, false, false));
                p.addPotionEffect(new org.bukkit.potion.PotionEffect(org.bukkit.potion.PotionEffectType.SLOW_FALLING, 20 * 90, 0, false, false));
            }
            p.showTitle(Title.title(Text.mm(Lang.t(p, "spb.build.title")), Text.mm(Lang.t(p, "spb.build.sub", countdown)),
                    Title.Times.times(Duration.ofMillis(100), Duration.ofSeconds(2), Duration.ofMillis(300))));
            Sfx.play(p, Sfx.GAME_START);
        }
    }

    private void building() {
        countdown--;
        music.hurry(countdown <= 10);
        whimSecond();
        hasteOver();
        boolean allPerfect = true;
        for (UUID u : alive) {
            int acc = score(players.get(u));
            accuracy.put(u, acc);
            guardian.score(players.get(u), acc);
            Player p = Bukkit.getPlayer(u);
            if (acc >= 100 && !perfectAt.containsKey(u)) {
                perfectAt.put(u, System.currentTimeMillis() - roundStart);
                guardian.cheer(middle(players.get(u)));
                guardian.say("perfect", 3, name(u));
                if (twist == SbTwist.IMPATIENT && countdown > 10) {
                    countdown = 10;
                    for (Player o : online()) Lang.msg(o, "spb.whim.impatient.now", name(u));
                }
                if (p != null) {
                    PlayerData d = plugin.data(p);
                    d.sbPerfect++;
                    p.showTitle(Title.title(Text.mm(Lang.t(p, "spb.perfect.title")), Text.mm(Lang.t(p, "spb.perfect.sub", String.format("%.1f", perfectAt.get(u) / 1000.0))),
                            Title.Times.times(Duration.ZERO, Duration.ofSeconds(2), Duration.ofMillis(300))));
                    eu.theredline.core.Sfx.play(p, eu.theredline.core.Sfx.ACHIEVEMENT, 0.8f, 1.4f);
                    for (Player o : online()) if (o != p) Lang.msg(o, "spb.perfect.other", eu.theredline.core.Disguise.shown(p));
                    p.getInventory().clear();
                    finished(p);
                }
                promiseKept(u);
            }
            if (acc < 100 && !locked.contains(u)) allPerfect = false;
            if (p != null && !u.equals(trickster)) p.sendActionBar(Text.mm(Lang.t(p, "spb.bar.build", acc, countdown) + (combo.getOrDefault(u, 0) < 3 ? "" : Lang.t(p, "spb.combo.bar", combo.get(u)))));
        }
        if (countdown <= 5 && countdown > 0) for (Player p : online()) p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_HAT, 1f, 1.5f);
        if (countdown <= 0 || allPerfect) startJudging();
        else if (countdown == 10 && total > 18) {
            guardian.hurry();
            guardian.say("hurry", 3);
        } else if (countdown > 12 && (total - countdown) % 11 == 6) {
            UUID worst = Collections.min(alive, (a, b) -> Integer.compare(accuracy.getOrDefault(a, 0), accuracy.getOrDefault(b, 0)));
            if (total - countdown > 15 && rnd.nextBoolean()) guardian.say("worst", 3, name(worst));
            else guardian.say("build", 7);
        }
    }

    // ---------------------------------------------------------------- the Guardian's whims

    /** What a whim does while everyone builds, once a second. */
    private void whimSecond() {
        int past = total - countdown;
        if (twist == SbTwist.SHUFFLE && past % 8 == 0 && countdown > 2) for (UUID u : builders()) mix(Bukkit.getPlayer(u));
        if (twist == SbTwist.SNEEZE && (past == span * 2 / 5 || past == span * 3 / 4)) guardian.sneeze(this::sneeze);
        if (twist == SbTwist.SWAP && past == span * 9 / 20) swap();
        if (twist == SbTwist.STATUES && past % 11 == 6 && countdown > 6) statues();
        if (twist == SbTwist.HENS && past == span / 2) for (UUID u : builders()) hens(players.get(u), 3);
        if (twist == SbTwist.ECHO && (past == span * 2 / 5 || past == span * 7 / 10)) {
            guardian.say("echo", 2);
            for (UUID u : builders()) showMissing(Bukkit.getPlayer(u), 40);
        }
    }

    /** The blocks in the hotbar change places; the helper stays where it is. */
    private void mix(Player p) {
        List<ItemStack> bar = new ArrayList<>();
        List<Integer> slots = new ArrayList<>();
        for (int i = 0; i < 9; i++) if (!POWER.equals(Items.tag(p.getInventory().getItem(i)))) {
            slots.add(i);
            bar.add(p.getInventory().getItem(i));
        }
        Collections.shuffle(bar, rnd);
        for (int i = 0; i < slots.size(); i++) p.getInventory().setItem(slots.get(i), bar.get(i));
        p.playSound(p.getLocation(), Sound.ITEM_BUNDLE_DROP_CONTENTS, 1f, 1.2f);
    }

    /** Those still building, online, by their islands. */
    private List<UUID> builders() {
        List<UUID> l = new ArrayList<>();
        for (UUID u : alive) if (!perfectAt.containsKey(u) && !locked.contains(u) && Bukkit.getPlayer(u) != null) l.add(u);
        l.sort((a, b) -> Integer.compare(players.get(a), players.get(b)));
        return l;
    }

    /** Up to three blocks fly off every build and are back in the inventories. */
    private void sneeze() {
        if (phase != Phase.BUILD) return;
        for (UUID u : builders()) {
            int n = blowOff(u, 3);
            Player p = Bukkit.getPlayer(u);
            if (n > 0) p.sendActionBar(Text.mm(Lang.t(p, "spb.whim.sneeze.now", n)));
        }
    }

    /** Up to so many blocks fly off this builder's work, back into their inventory; how many it were. */
    private int blowOff(UUID u, int most) {
        Player p = Bukkit.getPlayer(u);
        int[] c = corner(players.get(u));
        List<Block> loose = new ArrayList<>();
        for (int x = 0; x < SbBuilds.SIZE; x++) for (int y = 0; y < SbBuilds.SIZE; y++) for (int z = 0; z < SbBuilds.SIZE; z++) {
            Block b = world.getBlockAt(c[0] + x, Y + y, c[1] + z);
            // only what nothing stands on: a torch without its block would be lost
            if (b.getType().isAir() || b.isLiquid() || secondary(b.getBlockData()) || parts(b).size() > 1 || !b.getRelative(BlockFace.UP).getType().isAir()) continue;
            loose.add(b);
        }
        Collections.shuffle(loose, rnd);
        int[] mid = center(players.get(u));
        double len = Math.hypot(mid[0], mid[1]);
        for (Block b : loose.subList(0, Math.min(most, loose.size()))) {
            BlockData d = b.getBlockData();
            for (ItemStack it : items(d)) p.getInventory().addItem(it);
            b.setType(Material.AIR, false);
            doom.blowOff(b.getLocation().add(0.5, 0, 0.5), d, mid[0] / len, mid[1] / len);
        }
        rejoin(players.get(u));
        return Math.min(most, loose.size());
    }

    /** Everyone still building goes on with the next one's island, and with what is left of its blocks. */
    private void swap() {
        List<UUID> l = builders();
        int n = l.size();
        if (n < 2) return;
        List<Integer> plots = l.stream().map(players::get).toList();
        List<ItemStack[]> bags = new ArrayList<>();
        for (UUID u : l) {
            ItemStack[] bag = Bukkit.getPlayer(u).getInventory().getStorageContents();
            for (int i = 0; i < bag.length; i++) if (POWER.equals(Items.tag(bag[i]))) bag[i] = null;
            bags.add(bag);
        }
        for (int i = 0; i < n; i++) players.put(l.get(i), plots.get((i + 1) % n));
        for (int i = 0; i < n; i++) {
            Player p = Bukkit.getPlayer(l.get(i));
            p.getInventory().clear();
            powerItem(p, POWER_SLOT);
            for (ItemStack it : bags.get((i + 1) % n)) if (it != null) p.getInventory().addItem(it);
            p.teleport(spawn(plots.get((i + 1) % n)));
            p.setVelocity(new Vector());
            p.showTitle(Title.title(Text.mm(Lang.t(p, "spb.whim.swap.title")), Text.mm(Lang.t(p, "spb.whim.swap.sub", name(l.get((i + 1) % n)))),
                    Title.Times.times(Duration.ZERO, Duration.ofMillis(1600), Duration.ofMillis(300))));
            p.playSound(p.getLocation(), Sound.ENTITY_ENDERMAN_TELEPORT, 1f, 0.8f);
        }
        removeGhosts();
    }

    /** Four materials that aren't in the build, the same thing in another colour where there is one. */
    private List<ItemStack> junk(Set<Material> need) {
        List<Material> pool = new ArrayList<>();
        for (Material m : need) for (String colour : List.of("WHITE", "RED", "YELLOW", "LIME", "LIGHT_BLUE", "PINK", "GRAY", "BLACK", "ORANGE", "PURPLE"))
            for (String thing : List.of("WOOL", "CONCRETE", "TERRACOTTA", "STAINED_GLASS")) if (m.name().endsWith(thing)) pool.add(Material.matchMaterial(colour + "_" + thing));
        Collections.shuffle(pool, rnd);
        List<Material> any = new ArrayList<>(List.of(Material.OAK_PLANKS, Material.SPRUCE_PLANKS, Material.BIRCH_PLANKS, Material.COBBLESTONE, Material.STONE_BRICKS, Material.BRICKS, Material.SANDSTONE,
                Material.GLASS, Material.OAK_FENCE, Material.PUMPKIN, Material.HAY_BLOCK, Material.BOOKSHELF));
        Collections.shuffle(any, rnd);
        pool.addAll(Math.min(3, pool.size()), any);
        List<ItemStack> out = new ArrayList<>();
        Set<Material> had = new HashSet<>(need);
        for (Material m : pool) if (m != null && out.size() < 4 && had.add(m)) out.add(new ItemStack(m, 2 + rnd.nextInt(5)));
        return out;
    }

    private void endWhim() {
        world.setTime(6000);
        frozen = false;
        stood.clear();
        trickster = null;
        for (SbButton b : buttons) b.remove();
        buttons.clear();
        for (Entity e : world.getEntities()) if (e.getScoreboardTags().contains(HEN)) e.remove();
        for (Player p : online()) endWhim(p);
    }

    private static void endWhim(Player p) {
        p.removePotionEffect(org.bukkit.potion.PotionEffectType.JUMP_BOOST);
        p.removePotionEffect(org.bukkit.potion.PotionEffectType.SLOW_FALLING);
        p.removePotionEffect(org.bukkit.potion.PotionEffectType.BLINDNESS);
    }

    // ---------------------------------------------------------------- music, deals, tricks, the red button

    /** Nothing of the last round's games is left. */
    private void clearRound() {
        offers.clear();
        agreed.clear();
        locked.clear();
        combo.clear();
        counted.clear();
        comboPaid.clear();
        stood.clear();
        trickster = null;
        frozen = false;
    }

    /** How much of the band a player hears: a builder as much as stands of their build, everyone else all of it. */
    private int band(Player p) {
        return phase == Phase.BUILD && stillBuilding(p.getUniqueId()) ? accuracy.getOrDefault(p.getUniqueId(), 0) : 100;
    }

    private SbMusic.Tune tune() {
        if (twist == SbTwist.STATUES) return lastTune = SbMusic.Tune.DISCO;
        List<SbMusic.Tune> l = new ArrayList<>(List.of(SbMusic.Tune.WORKSHOP, SbMusic.Tune.DEEP, SbMusic.Tune.SHANTY, SbMusic.Tune.CIRCUS));
        l.remove(lastTune);
        return lastTune = twist == SbTwist.NIGHT ? SbMusic.Tune.DEEP : l.get(rnd.nextInt(l.size()));
    }

    private boolean stillBuilding(UUID u) {
        return alive.contains(u) && !perfectAt.containsKey(u) && !locked.contains(u);
    }

    /** While looking: the Guardian's offer in hand (not in every round) and the switch of the music. */
    private void lookItems(Player p) {
        UUID u = p.getUniqueId();
        p.getInventory().setItem(8, musicItem(p));
        if (!mode.powers || round == 1 && mode != SbMode.CHAOS || rnd.nextInt(4) == 0) return;
        List<SbDeal> can = new ArrayList<>(List.of(SbDeal.values()));
        if (lives.getOrDefault(u, 1) > 1 || lifeWon.contains(u)) can.remove(SbDeal.PROMISE);
        offers.put(u, can.get(rnd.nextInt(can.size())));
        p.getInventory().setItem(4, dealItem(p));
        p.getInventory().setHeldItemSlot(4);
    }

    private ItemStack musicItem(Player p) {
        boolean off = plugin.data(p).sbMusicOff;
        return Items.tag(Items.make(off ? Material.NOTE_BLOCK : Material.JUKEBOX, Lang.t(p, off ? "spb.music.off" : "spb.music.on"), Lang.lines(p, "spb.music.lore")), MUSIC);
    }

    private ItemStack dealItem(Player p) {
        SbDeal d = offers.get(p.getUniqueId());
        boolean yes = agreed.contains(p.getUniqueId());
        ItemStack it = Items.make(d.icon, Lang.t(p, yes ? "spb.deal.item.yes" : "spb.deal.item", Lang.t(p, d.key())), Lang.lines(p, d.key() + ".lore"));
        return Items.tag(yes ? Items.glow(it) : it, DEAL);
    }

    /** Clicks with the things in the hotbar that aren't blocks or helpers. */
    @EventHandler(priority = EventPriority.HIGH)
    public void onThing(PlayerInteractEvent e) {
        Player p = e.getPlayer();
        String tag = e.getAction() == Action.PHYSICAL || !inArena(p) ? null : Items.tag(e.getItem());
        if (tag == null || !tag.equals(DEAL) && !tag.equals(MUSIC) && !tag.startsWith(TRICK)) return;
        e.setCancelled(true);
        UUID u = p.getUniqueId();
        long now = System.currentTimeMillis();
        if (now - powerClick.getOrDefault(u, 0L) < 350) return;
        powerClick.put(u, now);
        if (tag.equals(MUSIC)) {
            PlayerData d = plugin.data(p);
            d.sbMusicOff = !d.sbMusicOff;
            plugin.dataStore().markDirty();
            p.getInventory().setItem(p.getInventory().getHeldItemSlot(), musicItem(p));
            p.playSound(p.getLocation(), Sound.UI_BUTTON_CLICK, 0.5f, d.sbMusicOff ? 0.8f : 1.4f);
        } else if (tag.equals(DEAL)) {
            if (phase != Phase.SHOW || !offers.containsKey(u)) return;
            boolean yes = agreed.add(u);
            if (!yes) agreed.remove(u);
            p.getInventory().setItem(p.getInventory().getHeldItemSlot(), dealItem(p));
            p.sendActionBar(Text.mm(Lang.t(p, yes ? "spb.deal.yes" : "spb.deal.no", Lang.t(p, offers.get(u).key()))));
            p.playSound(p.getLocation(), yes ? Sound.ENTITY_VILLAGER_YES : Sound.ENTITY_VILLAGER_NO, 0.8f, 0.8f);
            if (yes) music.phrase(p, Sound.BLOCK_NOTE_BLOCK_TRUMPET, 3, 0.45f, 59, 64, 71);
        } else playTrick(p, tag);
    }

    /** What was agreed on starts to count. */
    private void startDeals() {
        for (UUID u : agreed) {
            Player p = Bukkit.getPlayer(u);
            if (p == null || !alive.contains(u)) continue;
            switch (offers.get(u)) {
                case PROMISE -> Lang.msg(p, "spb.deal.promise.now");
                case HASTE -> {
                    for (int i = 0; i < 2; i++) powers.get(u).add(SbPower.values()[rnd.nextInt(SbPower.values().length)]);
                    Lang.msg(p, "spb.deal.haste.now", SbDeal.SOONER);
                }
                case COIN -> {
                    boolean heads = rnd.nextBoolean();
                    Lang.msg(p, heads ? "spb.deal.coin.heads" : "spb.deal.coin.tails");
                    p.playSound(p.getLocation(), heads ? Sound.ENTITY_PLAYER_LEVELUP : Sound.ENTITY_WITCH_CELEBRATE, 0.7f, 1f);
                    for (int part : new int[]{3, 6}) later(Phase.BUILD, span * 2 * part, () -> {
                        if (!builders().contains(u)) return;
                        if (heads) showMissing(Bukkit.getPlayer(u), 60);
                        else mix(Bukkit.getPlayer(u));
                    });
                }
            }
        }
    }

    private boolean took(UUID u, SbDeal d) {
        return agreed.contains(u) && offers.get(u) == d;
    }

    /** The time of those in haste is up before the others'. */
    private void hasteOver() {
        if (countdown > SbDeal.SOONER) return;
        for (UUID u : alive) {
            if (!took(u, SbDeal.HASTE) || perfectAt.containsKey(u) || !locked.add(u)) continue;
            Player p = Bukkit.getPlayer(u);
            if (p == null) continue;
            p.getInventory().clear();
            p.setGameMode(GameMode.SPECTATOR);
            p.showTitle(Title.title(Text.mm(Lang.t(p, "spb.judge.timeup.title")), Text.mm(Lang.t(p, "spb.deal.haste.over")), Title.Times.times(Duration.ZERO, Duration.ofMillis(1500), Duration.ofMillis(200))));
            p.playSound(p.getLocation(), Sound.BLOCK_BELL_USE, 1f, 0.8f);
        }
    }

    private void promiseKept(UUID u) {
        if (!took(u, SbDeal.PROMISE) || !lifeWon.add(u)) return;
        lives.merge(u, 1, Integer::sum);
        rounds++;
        Location m = middle(players.get(u));
        world.spawnParticle(Particle.TOTEM_OF_UNDYING, m, 80, 2, 2, 2, 0.4);
        Player p = Bukkit.getPlayer(u);
        if (p != null) {
            Lang.msg(p, "spb.deal.promise.kept");
            p.playSound(p.getLocation(), Sound.ITEM_TOTEM_USE, 0.6f, 1.2f);
        }
        for (Player o : online()) if (o != p) Lang.msg(o, "spb.deal.promise.other", name(u));
    }

    private void promiseBroken(UUID u) {
        if (!took(u, SbDeal.PROMISE) || perfectAt.containsKey(u)) return;
        accuracy.merge(u, -SbDeal.PENALTY, (a, b) -> Math.max(0, a + b));
        Player p = Bukkit.getPlayer(u);
        if (p != null) Lang.msg(p, "spb.deal.promise.broken", SbDeal.PENALTY);
    }

    /** One more helper, whichever; into a free slot when there was none left. */
    private SbPower givePower(Player p) {
        List<SbPower> l = powers.computeIfAbsent(p.getUniqueId(), k -> new ArrayList<>());
        SbPower w = SbPower.values()[rnd.nextInt(SbPower.values().length)];
        l.add(w);
        if (l.size() == 1) {
            int slot = p.getInventory().getItem(POWER_SLOT) == null ? POWER_SLOT : -1;
            for (int i = 0; i < 36 && slot < 0; i++) if (p.getInventory().getItem(i) == null) slot = i;
            if (slot >= 0) powerItem(p, slot);
        }
        return w;
    }

    /** A block put down: the right one sounds the next note of the chord, a wrong one a low growl. */
    private void placed(Player p, Block b) {
        UUID u = p.getUniqueId();
        int[] c = corner(players.get(u));
        int cell = SbBuilds.Build.index(b.getX() - c[0], b.getY() - Y, b.getZ() - c[1]);
        BlockData want = build.blocks().get(cell), have = b.getBlockData();
        if (want == null || !same(want, have)) {
            // the first half of a double slab, a pot that waits for its flower
            if (want instanceof Slab s && s.getType() == Slab.Type.DOUBLE && want.getMaterial() == have.getMaterial() || want != null && want.getMaterial().name().startsWith("POTTED_") && have.getMaterial() == Material.FLOWER_POT) return;
            combo.put(u, 0);
            music.phrase(p, Sound.BLOCK_NOTE_BLOCK_DIDGERIDOO, 1, 0.4f, 32);
            return;
        }
        int[] tones = music.tones();
        boolean fresh = counted.computeIfAbsent(u, k -> new HashSet<>()).add(cell);
        int n = fresh ? combo.merge(u, 1, Integer::sum) : Math.max(1, combo.getOrDefault(u, 1));
        music.phrase(p, Sound.BLOCK_NOTE_BLOCK_IRON_XYLOPHONE, 1, 0.55f, tones[(n - 1) % tones.length]);
        if (!fresh) return;
        bestCombo.merge(u, n, Math::max);
        if (n % 10 == 0) {
            p.spawnParticle(Particle.NOTE, b.getLocation().add(0.5, 1.2, 0.5), 8, 0.6, 0.4, 0.6, 1);
            music.phrase(p, Sound.BLOCK_NOTE_BLOCK_BELL, 2, 0.4f, tones[0] + 24, tones[1] + 24, tones[2] + 24, tones[3] + 24);
        }
        if (n >= COMBO && mode.powers && comboPaid.add(u)) {
            Lang.msg(p, "spb.combo.power", n, Lang.t(p, givePower(p).key()));
            guardian.say("combo", 2, name(u));
        }
    }

    private void bestCombos() {
        UUID best = bestCombo.entrySet().stream().max(Map.Entry.comparingByValue()).map(Map.Entry::getKey).orElse(null);
        if (best == null || bestCombo.get(best) < 5) return;
        String who = Bukkit.getPlayer(best) == null ? names.getOrDefault(best, "?") : name(best);
        for (Player p : online()) Lang.msg(p, "spb.combo.best", who, bestCombo.get(best));
    }

    /** Beside some builds stands a red button, at arm's length of where the builder starts. */
    private void placeButtons() {
        if (!mode.powers || mode != SbMode.CHAOS && rnd.nextInt(100) >= 55) return;
        for (UUID u : alive) {
            Player p = Bukkit.getPlayer(u);
            int plot = players.get(u);
            Location at = p == null ? null : buttonSpot(plot);
            if (at != null) buttons.add(new SbButton(world, at, plot, Lang.t(p, "spb.button.sign")));
        }
    }

    /** A free place on the island's edge, a little to one side of the builder. */
    private Location buttonSpot(int plot) {
        int[] c = center(plot);
        double out = Math.atan2(c[1], c[0]);
        for (int turn : new int[]{30, -30, 40, -40, 50, -50, 62, -62, 75, -75, 90, -90, 110, -110}) for (double r : new double[]{6, 5.4}) {
            double a = out + Math.toRadians(turn);
            int dx = (int) Math.round(Math.cos(a) * r), dz = (int) Math.round(Math.sin(a) * r);
            if (Math.max(Math.abs(dx), Math.abs(dz)) <= H + 1) continue;
            Block b = world.getBlockAt(c[0] + dx, Y, c[1] + dz);
            if (b.getType().isAir() && b.getRelative(BlockFace.UP).getType().isAir() && b.getRelative(BlockFace.DOWN).getType().isSolid()) return b.getLocation().add(0.5, 0, 0.5);
        }
        return null;
    }

    /** Something on an island that isn't a block was clicked or hit: a hen or the button. */
    private void touch(Player p, Entity e) {
        UUID u = p.getUniqueId();
        if (phase != Phase.BUILD || !stillBuilding(u) || p.getGameMode() == GameMode.SPECTATOR) return;
        if (e.getScoreboardTags().contains(HEN)) {
            // off she goes
            int[] c = center(players.get(u));
            Vector away = new Vector(e.getLocation().getX() - c[0] - 0.5, 0, e.getLocation().getZ() - c[1] - 0.5);
            if (away.lengthSquared() < 0.1) away = p.getLocation().getDirection().setY(0);
            e.removeScoreboardTag(HEN);
            e.setVelocity(away.lengthSquared() < 0.01 ? new Vector(0.9, 0.7, 0) : away.normalize().multiply(0.9).setY(0.7));
            world.playSound(e.getLocation(), Sound.ENTITY_CHICKEN_HURT, 1f, 1.3f);
            world.spawnParticle(Particle.POOF, e.getLocation(), 8, 0.2, 0.2, 0.2, 0.03);
            Bukkit.getScheduler().runTaskLater(plugin, e::remove, 14L);
            return;
        }
        for (SbButton b : buttons) if (b.is(e) && b.plot == players.get(u) && !frozen && b.press()) pressed(p);
    }

    /** Nobody knows what the red button does: something good, something bad or nothing at all. */
    private void pressed(Player p) {
        UUID u = p.getUniqueId();
        SbTrick bad = null;
        String good = null;
        switch (rnd.nextInt(10)) {
            case 0 -> {
                givePower(p);
                good = "power";
            }
            case 1 -> {
                showMissing(p, 80);
                good = "show";
            }
            case 2 -> {
                moreTime(5);
                for (Player o : online()) if (o != p) Lang.msg(o, "spb.button.time.other", name(u));
                good = "time";
            }
            case 3 -> good = putBlocks(p, 3) > 0 ? "blocks" : "nothing";
            case 4 -> good = "nothing";
            default -> bad = SbTrick.values()[rnd.nextInt(SbTrick.values().length)];
        }
        Location l = p.getLocation();
        if (bad != null) {
            trick(p, bad);
            p.playSound(l, Sound.ENTITY_WITCH_CELEBRATE, 0.8f, 0.8f);
            guardian.say("button", 3);
        } else {
            Lang.msg(p, "spb.button." + good);
            boolean nothing = good.equals("nothing");
            p.playSound(l, nothing ? Sound.ENTITY_VILLAGER_NO : Sound.ENTITY_PLAYER_LEVELUP, 0.7f, nothing ? 1f : 1.5f);
            if (!nothing) world.spawnParticle(Particle.HAPPY_VILLAGER, l.add(0, 1, 0), 20, 0.6, 0.6, 0.6);
        }
    }

    /** Some more seconds for everyone. */
    private void moreTime(int seconds) {
        countdown += seconds;
        total += seconds;
    }

    private void trick(Player p, SbTrick t) {
        Location l = p.getLocation();
        switch (t) {
            case INK -> {
                p.addPotionEffect(new org.bukkit.potion.PotionEffect(org.bukkit.potion.PotionEffectType.BLINDNESS, 60, 0, false, false));
                world.spawnParticle(Particle.SQUID_INK, p.getEyeLocation(), 30, 0.4, 0.4, 0.4, 0.05);
                p.playSound(l, Sound.ENTITY_SQUID_SQUIRT, 1f, 0.8f);
            }
            case HENS -> hens(players.get(p.getUniqueId()), 5);
            case SPIN -> {
                l.setYaw(l.getYaw() + 180);
                p.teleport(l);
                p.playSound(l, Sound.ENTITY_BREEZE_WIND_BURST, 0.8f, 1.2f);
            }
            case MIX -> mix(p);
            case HOP -> {
                p.setVelocity(new Vector(0, 1.2, 0));
                p.playSound(l, Sound.ENTITY_SLIME_JUMP, 1f, 0.7f);
            }
        }
        Lang.msg(p, t.key() + ".got");
    }

    /** Hens float down onto a build; a hit sends them flying. */
    private void hens(int plot, int n) {
        int[] c = center(plot);
        for (Entity e : world.getEntities()) if (e.getScoreboardTags().contains(HEN) && Math.hypot(e.getLocation().getX() - c[0], e.getLocation().getZ() - c[1]) < ISLAND + 2) n = Math.min(n, 8) - 1;
        for (int i = 0; i < n; i++) {
            Location l = new Location(world, c[0] + 0.5 + (rnd.nextDouble() - 0.5) * 6, Y + 6 + rnd.nextDouble() * 3, c[1] + 0.5 + (rnd.nextDouble() - 0.5) * 6, rnd.nextInt(360), 0);
            world.spawn(l, org.bukkit.entity.Chicken.class, h -> {
                h.addScoreboardTag(HEN);
                h.setPersistent(false);
                h.setCollidable(false);
                h.setAdult();
            });
        }
        world.playSound(middle(plot), Sound.ENTITY_CHICKEN_AMBIENT, 1.5f, 0.8f);
        world.playSound(middle(plot), Sound.ENTITY_CHICKEN_AMBIENT, 1.5f, 1.4f);
    }

    /** A perfect build: the first one may play a trick on the others before flying round and watching. */
    private void finished(Player p) {
        UUID u = p.getUniqueId();
        if (!mode.powers || perfectAt.size() != 1 || countdown <= 7 || builders().isEmpty()) {
            p.setGameMode(GameMode.SPECTATOR);
            Lang.msg(p, "spb.perfect.spectate");
            return;
        }
        trickster = u;
        p.setGameMode(GameMode.ADVENTURE);
        SbTrick[] all = {SbTrick.INK, SbTrick.HENS, SbTrick.SPIN, SbTrick.MIX};
        for (int i = 0; i < all.length; i++) p.getInventory().setItem(1 + i, Items.tag(Items.make(all[i].icon, Lang.t(p, "spb.trick.item", Lang.t(p, all[i].key())), Lang.lines(p, all[i].key() + ".lore")), TRICK + all[i].name()));
        p.getInventory().setItem(6, Items.tag(Items.make(Material.GOLDEN_APPLE, Lang.t(p, "spb.trick.mercy"), Lang.lines(p, "spb.trick.mercy.lore")), MERCY));
        p.getInventory().setItem(8, Items.tag(Items.make(Material.ENDER_EYE, Lang.t(p, "spb.trick.watch"), List.of()), WATCH));
        p.getInventory().setHeldItemSlot(0);
        Lang.msg(p, "spb.trick.pick");
        later(Phase.BUILD, 200, () -> { if (u.equals(trickster)) watchOn(p); });
    }

    private void watchOn(Player p) {
        trickster = null;
        if (!p.isOnline() || !inArena(p)) return;
        p.getInventory().clear();
        p.setGameMode(GameMode.SPECTATOR);
        Lang.msg(p, "spb.perfect.spectate");
    }

    private void playTrick(Player p, String tag) {
        if (phase != Phase.BUILD || !p.getUniqueId().equals(trickster)) return;
        String who = name(p.getUniqueId());
        if (tag.equals(MERCY)) {
            moreTime(5);
            for (Player o : online()) Lang.msg(o, "spb.trick.mercy.done", who);
            music.phrase(null, Sound.BLOCK_NOTE_BLOCK_CHIME, 3, 0.5f, 84, 88, 91, 96);
        } else if (!tag.equals(WATCH)) {
            SbTrick t = SbTrick.valueOf(tag.substring(TRICK.length()));
            for (Player o : online()) Lang.msg(o, "spb.trick.done", who, Lang.t(o, t.key()));
            for (UUID u : builders()) trick(Bukkit.getPlayer(u), t);
            guardian.say("trick", 3, who);
        }
        watchOn(p);
    }

    /** The music stops: a moment to come to rest, then two seconds in which nobody may move or build. */
    private void statues() {
        music.hold(true);
        guardian.stare();
        for (UUID u : builders()) {
            Player p = Bukkit.getPlayer(u);
            p.showTitle(Title.title(Text.mm(Lang.t(p, "spb.statue.title")), Text.mm(Lang.t(p, "spb.statue.sub")), Title.Times.times(Duration.ZERO, Duration.ofMillis(2300), Duration.ofMillis(200))));
            p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_DIDGERIDOO, 1f, 0.6f);
        }
        later(Phase.BUILD, 16, () -> {
            frozen = true;
            for (UUID u : builders()) stood.put(u, Bukkit.getPlayer(u).getLocation());
        });
        later(Phase.BUILD, 56, () -> {
            frozen = false;
            stood.clear();
            music.hold(false);
            for (UUID u : builders()) {
                Player p = Bukkit.getPlayer(u);
                p.sendActionBar(Text.mm(Lang.t(p, "spb.statue.go")));
                p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_PLING, 0.8f, 1.8f);
            }
        });
    }

    /** True while nobody may move; whoever does loses two blocks, once each time. */
    private boolean moved(Player p) {
        UUID u = p.getUniqueId();
        if (!frozen || phase != Phase.BUILD || !stillBuilding(u)) return false;
        if (stood.remove(u) == null) return true;
        int n = blowOff(u, 2);
        guardian.face(middle(players.get(u)), true);
        guardian.say("caught", 3, name(u));
        world.spawnParticle(Particle.ELECTRIC_SPARK, p.getLocation().add(0, 1, 0), 30, 0.4, 0.7, 0.4, 0.1);
        p.playSound(p.getLocation(), Sound.ENTITY_GUARDIAN_HURT, 1f, 0.7f);
        p.showTitle(Title.title(Text.mm(Lang.t(p, "spb.statue.caught")), Text.mm(Lang.t(p, "spb.statue.caught.sub", n)), Title.Times.times(Duration.ZERO, Duration.ofMillis(1500), Duration.ofMillis(200))));
        return true;
    }

    // ---------------------------------------------------------------- the helpers

    /** Puts the helper in hand into this slot (nothing when all are used up). */
    private void powerItem(Player p, int slot) {
        List<SbPower> l = powers.get(p.getUniqueId());
        if (l == null || l.isEmpty()) {
            p.getInventory().setItem(slot, null);
            return;
        }
        SbPower w = l.get(0);
        p.getInventory().setItem(slot, Items.tag(Items.make(w.icon, Lang.t(p, "spb.power.item", Lang.t(p, w.key())), Lang.lines(p, w.key() + ".lore")), POWER));
    }

    /** Right click: the helper does its work, once in a game. Left click: the next one. */
    @EventHandler(priority = EventPriority.HIGH)
    public void onPower(PlayerInteractEvent e) {
        Player p = e.getPlayer();
        if (!inArena(p) || e.getAction() == Action.PHYSICAL || !POWER.equals(Items.tag(e.getItem()))) return;
        e.setCancelled(true);
        UUID u = p.getUniqueId();
        List<SbPower> l = powers.get(u);
        // (a click on a block comes twice: for the block and for the item)
        long now = System.currentTimeMillis();
        if (l == null || l.isEmpty() || phase != Phase.BUILD || !alive.contains(u) || perfectAt.containsKey(u) || frozen || now - powerClick.getOrDefault(u, 0L) < 350) return;
        powerClick.put(u, now);
        int slot = p.getInventory().getHeldItemSlot();
        if (e.getAction() == Action.LEFT_CLICK_AIR || e.getAction() == Action.LEFT_CLICK_BLOCK) {
            Collections.rotate(l, -1);
            powerItem(p, slot);
            p.playSound(p.getLocation(), Sound.UI_BUTTON_CLICK, 0.5f, 1.5f);
            return;
        }
        if (!help(p, l.get(0))) return;
        l.remove(0);
        powerItem(p, slot);
    }

    /** False when there was nothing to help with: then it isn't used up. */
    private boolean help(Player p, SbPower w) {
        int plot = players.get(p.getUniqueId()), s = SbBuilds.SIZE;
        int[] c = corner(plot);
        List<Integer> missing = new ArrayList<>();
        List<Block> wrong = new ArrayList<>();
        for (int i = 0; i < s * s * s; i++) {
            Block b = world.getBlockAt(c[0] + i % s, Y + i / (s * s), c[1] + (i / s) % s);
            BlockData want = build.blocks().get(i);
            if (!b.getType().isAir() && (want == null || !same(want, b.getBlockData()))) wrong.add(b);
            else if (want != null && b.getType().isAir()) missing.add(i);
        }
        switch (w) {
            case PEEK -> {
                if (missing.isEmpty()) {
                    p.sendActionBar(Text.mm(Lang.t(p, "spb.power.nothing")));
                    return false;
                }
                showMissing(p, 60);
                p.sendActionBar(Text.mm(Lang.t(p, "spb.power.peek.done")));
                p.playSound(p.getLocation(), Sound.BLOCK_BEACON_ACTIVATE, 0.8f, 1.6f);
            }
            case CHECK -> {
                for (Block b : wrong) ghost(p, b, Material.RED_STAINED_GLASS.createBlockData(), 1.04f, Color.RED, 100);
                p.sendActionBar(Text.mm(Lang.t(p, "spb.power.check.done", wrong.size(), missing.size())));
                p.playSound(p.getLocation(), wrong.isEmpty() ? Sound.ENTITY_PLAYER_LEVELUP : Sound.BLOCK_NOTE_BLOCK_BASS, 0.8f, 1.2f);
            }
            case HELP -> {
                int done = putBlocks(p, 5);
                if (done == 0) {
                    p.sendActionBar(Text.mm(Lang.t(p, "spb.power.nothing")));
                    return false;
                }
                Location m = middle(plot);
                guardian.rest();
                guardian.face(m, false);
                guardian.beam(m);
                guardian.act(20, t -> { if (t == 18) guardian.rest(); });
                p.sendActionBar(Text.mm(Lang.t(p, "spb.power.help.done", done)));
                world.playSound(m, Sound.BLOCK_AMETHYST_BLOCK_CHIME, 2f, 1f);
            }
        }
        return true;
    }

    /** The Guardian puts down up to so many missing blocks, the lowest first, out of the builder's own; how many he did. */
    private int putBlocks(Player p, int most) {
        int[] c = corner(players.get(p.getUniqueId()));
        int s = SbBuilds.SIZE;
        List<Integer> missing = new ArrayList<>();
        for (int i : new java.util.TreeSet<>(build.blocks().keySet())) if (world.getBlockAt(c[0] + i % s, Y + i / (s * s), c[1] + (i / s) % s).getType().isAir()) missing.add(i);
        int done = 0;
        for (int i : missing) {
            if (done >= most) break;
            BlockData d = build.blocks().get(i);
            List<ItemStack> cost = items(d);
            Block b = world.getBlockAt(c[0] + i % s, Y + i / (s * s), c[1] + (i / s) % s);
            if (secondary(d) || cost.isEmpty() || mobIn(b) != null) continue;
            boolean has = true;
            for (ItemStack it : cost) has &= p.getInventory().containsAtLeast(new ItemStack(it.getType()), it.getAmount());
            if (!has) continue;
            // both halves of a door or a bed, if the other one's place is free
            b.setBlockData(d, false);
            List<Block> both = parts(b);
            if (both.size() > 1) {
                Block o = both.get(1);
                BlockData od = build.blocks().get(SbBuilds.Build.index(o.getX() - c[0], o.getY() - Y, o.getZ() - c[1]));
                if (od == null || !o.getType().isAir()) {
                    b.setType(Material.AIR, false);
                    continue;
                }
                o.setBlockData(od, false);
            }
            for (ItemStack it : cost) if (!it.getType().name().endsWith("BUCKET")) p.getInventory().removeItem(it);
            world.spawnParticle(Particle.HAPPY_VILLAGER, b.getLocation().add(0.5, 0.5, 0.5), 6, 0.4, 0.4, 0.4);
            done++;
        }
        rejoin(players.get(p.getUniqueId()));
        return done;
    }

    /** Fences, walls and stairs of an island take hold of each other again after blocks were put down or taken away without a builder. */
    private void rejoin(int plot) {
        int[] c = corner(plot);
        int s = SbBuilds.SIZE;
        Map<Integer, BlockData> now = new HashMap<>();
        for (int i = 0; i < s * s * s; i++) {
            Block b = world.getBlockAt(c[0] + i % s, Y + i / (s * s), c[1] + (i / s) % s);
            if (!b.getType().isAir()) now.put(i, b.getBlockData());
        }
        SbJoin.all(now).forEach((i, d) -> {
            if (!d.equals(now.get(i))) world.getBlockAt(c[0] + i % s, Y + i / (s * s), c[1] + (i / s) % s).setBlockData(d, false);
        });
    }

    /** What is still missing on a builder's island, for them alone. */
    private void showMissing(Player p, int ticks) {
        int[] c = corner(players.get(p.getUniqueId()));
        int s = SbBuilds.SIZE;
        build.blocks().forEach((i, d) -> {
            Block b = world.getBlockAt(c[0] + i % s, Y + i / (s * s), c[1] + (i / s) % s);
            if (b.getType().isAir()) ghost(p, b, d, 0.86f, null, ticks);
        });
        p.playSound(p.getLocation(), Sound.BLOCK_BEACON_ACTIVATE, 0.6f, 1.8f);
    }

    /** A block only this player sees, for so many ticks. */
    private void ghost(Player p, Block at, BlockData d, float size, Color glow, int ticks) {
        float o = (1 - size) / 2;
        org.bukkit.entity.BlockDisplay g = world.spawn(at.getLocation(), org.bukkit.entity.BlockDisplay.class, x -> {
            x.setVisibleByDefault(false);
            x.setPersistent(false);
            x.setBlock(d);
            x.setBrightness(new Display.Brightness(15, 15));
            x.setTransformation(new Transformation(new Vector3f(o, o, o), new AxisAngle4f(), new Vector3f(size, size, size), new AxisAngle4f()));
            if (glow != null) {
                x.setGlowing(true);
                x.setGlowColorOverride(glow);
            }
            x.addScoreboardTag(GHOST);
        });
        p.showEntity(plugin, g);
        Bukkit.getScheduler().runTaskLater(plugin, g::remove, ticks);
    }

    private void removeGhosts() {
        for (Entity e : world.getEntities()) if (e.getScoreboardTags().contains(GHOST)) e.remove();
    }

    /** Looked enough? Sneak: once everyone has, the building starts at once. */
    @EventHandler
    public void onSneak(org.bukkit.event.player.PlayerToggleSneakEvent e) {
        Player p = e.getPlayer();
        if (e.isSneaking() && inArena(p)) ready(p);
    }

    private void ready(Player p) {
        if (phase != Phase.SHOW || total - countdown < 2 || !alive.contains(p.getUniqueId()) || !ready.add(p.getUniqueId())) return;
        p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_PLING, 0.7f, 1.8f);
        if (ready.containsAll(alive)) countdown = Math.min(countdown, 1);
        p.sendActionBar(Text.mm(Lang.t(p, "spb.bar.ready", countdown, ready.size(), alive.size())));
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
        // a closed gate looks the same from both sides
        if (want instanceof org.bukkit.block.data.type.Gate a && have instanceof org.bukkit.block.data.type.Gate b) return a.getFacing() == b.getFacing() || a.getFacing() == b.getFacing().getOppositeFace();
        if (want instanceof Directional a && have instanceof Directional b && a.getFacing() != b.getFacing()) return false;
        if (want instanceof Bisected a && have instanceof Bisected b && a.getHalf() != b.getHalf()) return false;
        if (want instanceof Bed a && have instanceof Bed b && a.getPart() != b.getPart()) return false;
        if (want instanceof Slab a && have instanceof Slab b && a.getType() != b.getType()) return false;
        if (want instanceof Orientable a && have instanceof Orientable b && a.getAxis() != b.getAxis()) return false;
        // a head or a standing sign turns in sixteen steps: about the same way is enough, nobody can tell them apart by eye
        return !(want instanceof Rotatable a && have instanceof Rotatable b && a.getRotation().getDirection().dot(b.getRotation().getDirection()) < 0.7);
    }

    // ---------------------------------------------------------------- judging

    /** In so many ticks, if this part of the round is still on by then. */
    private void later(Phase in, int ticks, Runnable r) {
        steps.add(Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (phase == in) r.run();
        }, Math.max(1, ticks)));
    }

    private void later(int ticks, Runnable r) {
        later(Phase.JUDGE, ticks, r);
    }

    private void cancelSteps() {
        for (BukkitTask t : steps) t.cancel();
        steps.clear();
    }

    /**
     * The judging, 6 to 8 s: the Guardian leaps and roars, turns to everyone who is safe, the best first, looks between
     * the last two (three, when he takes two) and stops at the worst. Their island goes down, or a life of theirs.
     */
    private void startJudging() {
        phase = Phase.JUDGE;
        cancelSteps();
        endWhim();
        removeGhosts();
        music.suspense();
        guardian.watch(List.of());
        guardian.timeUp();
        for (UUID u : alive) {
            accuracy.put(u, score(players.get(u)));
            promiseBroken(u);
            guardian.score(players.get(u), accuracy.get(u));
            names.put(u, name(u));
        }
        for (Player p : online()) {
            p.getInventory().clear();
            // time is up: everyone watches the judging as a spectator, free to fly round the islands
            if (alive.contains(p.getUniqueId())) p.setGameMode(GameMode.SPECTATOR);
            p.showTitle(Title.title(Text.mm(Lang.t(p, "spb.judge.timeup.title")), Text.mm(Lang.t(p, "spb.judge.timeup.sub")),
                    Title.Times.times(Duration.ZERO, Duration.ofMillis(800), Duration.ofMillis(150))));
            p.playSound(p.getLocation(), Sound.ENTITY_ELDER_GUARDIAN_CURSE, 0.6f, 1f);
            p.playSound(p.getLocation(), Sound.BLOCK_BELL_USE, 1f, 0.7f);
        }
        if (alive.size() > 1 && alive.stream().allMatch(u -> accuracy.getOrDefault(u, 0) >= 100)) for (Player p : online()) Lang.msg(p, "spb.judge.allperfect");
        // the worst build first; on a tie the slowest (unfinished counts as slowest)
        List<UUID> order = new ArrayList<>(alive);
        Collections.shuffle(order, rnd);
        order.sort((a, b) -> {
            int c = Integer.compare(accuracy.getOrDefault(a, 0), accuracy.getOrDefault(b, 0));
            return c != 0 ? c : Long.compare(perfectAt.getOrDefault(b, Long.MAX_VALUE), perfectAt.getOrDefault(a, Long.MAX_VALUE));
        });
        int n = order.size(), take = n < 2 ? 0 : Math.min(twist == SbTwist.HUNGRY ? 2 : 1, n - 1);
        judged.clear();
        judged.addAll(order.subList(0, take));
        List<UUID> last = take == 0 ? List.of() : List.copyOf(order.subList(0, take + 1));
        int t = 18;
        for (int i = n - 1; i >= last.size(); i--) {
            UUID u = order.get(i);
            later(t, () -> {
                reveal(u);
                guardian.face(middle(players.getOrDefault(u, 0)), false);
            });
            t += n > 5 ? 6 : 8;
        }
        if (take == 0) {
            later(t, () -> { music.stop(); results(); });
            later(t + 30, this::afterJudge);
            return;
        }
        t += 4;
        int[] hops = {4, 4, 5, 6, 8};
        for (int i = 0; i < hops.length; i++) {
            UUID u = last.get(Math.floorMod(hops.length - 1 - i, last.size()));
            boolean end = i == hops.length - 1;
            later(t, () -> gaze(u, end));
            t += hops[i];
        }
        t += 4;
        later(t, () -> chosen(last));
        t += 8;
        int longest = 0;
        for (int i = 0; i < take; i++) {
            UUID u = judged.get(i);
            int plot = players.get(u);
            boolean first = i == 0;
            if (lives.getOrDefault(u, 1) > 1) {
                later(t, () -> doom.zap(plot, guardian, this::later));
                later(t + 10, () -> loseLife(u));
                longest = Math.max(longest, 24);
                continue;
            }
            // the Guardian himself can only be in one place: the second island goes by itself
            SbDoom.Kind kind = first ? nextDoom() : SbDoom.Kind.METEOR;
            later(t, () -> doom.run(kind, plot, first ? guardian : null, this::later));
            later(t + kind.hit, () -> out(u, plot));
            longest = Math.max(longest, kind.ticks);
        }
        later(t + longest + 10, this::afterJudge);
    }

    /** Never the same end twice in a row. */
    private SbDoom.Kind nextDoom() {
        List<SbDoom.Kind> l = new ArrayList<>(List.of(SbDoom.Kind.values()));
        l.remove(lastDoom);
        return lastDoom = l.get(rnd.nextInt(l.size()));
    }

    private static String colour(int acc) {
        return acc >= 100 ? "<green>" : acc >= 70 ? "<yellow>" : "<red>";
    }

    /** A score as everyone sees it, with the time of those who finished. */
    private String result(UUID u) {
        int acc = accuracy.getOrDefault(u, 0);
        Long at = perfectAt.get(u);
        return colour(acc) + "<bold>" + acc + " %</bold>" + (at == null ? "" : " <gray>" + String.format("%.1f", at / 1000.0) + " s");
    }

    /** The island's score above it, for everyone to see. */
    private void reveal(UUID u) {
        Integer plot = players.get(u);
        if (plot == null) return;
        int acc = accuracy.getOrDefault(u, 0);
        Location at = middle(plot).add(0, SbBuilds.SIZE + 1.5, 0);
        world.spawn(at, TextDisplay.class, d -> {
            d.addScoreboardTag(HOLO);
            d.setPersistent(false);
            d.setBillboard(Display.Billboard.CENTER);
            d.setShadowed(true);
            d.setBackgroundColor(Color.fromARGB(110, 0, 0, 0));
            d.text(Text.mm("<white>" + names.getOrDefault(u, "?") + "\n" + result(u)));
            d.setTransformation(new Transformation(new Vector3f(), new AxisAngle4f(), new Vector3f(2.2f, 2.2f, 2.2f), new AxisAngle4f()));
        });
        world.spawnParticle(acc >= 100 ? Particle.HAPPY_VILLAGER : Particle.CRIT, at, 25, 1.2, 0.6, 1.2, 0.05);
        float pitch = 0.6f + acc / 100f;
        for (Player p : online()) p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_BELL, 0.6f, pitch);
        Player o = Bukkit.getPlayer(u);
        if (o != null) {
            boolean safe = !judged.contains(u);
            o.sendActionBar(Text.mm(Lang.t(o, safe ? "spb.judge.safe" : "spb.judge.score", result(u))));
            if (safe) Sfx.play(o, Sfx.LEVELUP, 0.6f, 1.6f);
        }
    }

    /** The round's results in chat. */
    private void results() {
        List<UUID> ranked = new ArrayList<>(alive);
        ranked.sort((a, b) -> Integer.compare(accuracy.getOrDefault(b, 0), accuracy.getOrDefault(a, 0)));
        for (Player p : online()) {
            Text.msg(p, "<dark_gray>-----------------------------------");
            Lang.msg(p, "spb.judge.head", round, SbBuilds.label(p, build.name()));
            for (UUID u : ranked) Text.msg(p, result(u) + " <gray>- <white>" + names.getOrDefault(u, "?"));
            Text.msg(p, "<dark_gray>-----------------------------------");
        }
    }

    /** One look of the Guardian between the last ones; everyone sees whose island it is. */
    private void gaze(UUID u, boolean last) {
        Integer plot = players.get(u);
        if (plot == null) return;
        Location m = middle(plot);
        guardian.face(m, false);
        guardian.beam(m);
        if (last) world.spawnParticle(Particle.DUST, m.clone().add(0, 2, 0), 60, 3, 2, 3, 0, new Particle.DustOptions(Color.RED, 2f));
        for (Player p : online()) {
            boolean mine = p.getUniqueId().equals(u);
            p.showTitle(Title.title(Text.mm(last ? "<dark_red><bold>⚠" : "<dark_aqua>?"), Text.mm((mine ? "<red><bold>" : "<white>") + names.getOrDefault(u, "?")),
                    Title.Times.times(Duration.ZERO, Duration.ofMillis(last ? 900 : 500), Duration.ZERO)));
            p.playSound(p.getLocation(), last ? Sound.ENTITY_ELDER_GUARDIAN_CURSE : Sound.BLOCK_NOTE_BLOCK_HAT, last ? 0.7f : 1f, last ? 1f : 1.8f);
            if (mine) p.playSound(p.getLocation(), Sound.ENTITY_WARDEN_HEARTBEAT, 1f, 1f);
        }
    }

    /** The Guardian has chosen: the last scores show and everyone learns who it is. */
    private void chosen(List<UUID> last) {
        for (UUID u : last) reveal(u);
        results();
        guardian.beamOff();
        music.stop();
        // dun, dun, DUUUN
        for (int n : new int[]{39, 46, 51}) music.phrase(null, Sound.BLOCK_NOTE_BLOCK_DIDGERIDOO, 5, 0.7f, n, 0, n, 0, n - 3);
        music.phrase(null, Sound.BLOCK_NOTE_BLOCK_PLING, 5, 0.5f, 63, 0, 63, 0, 60);
        String who = String.join("<gray>, </gray>", judged.stream().map(u -> names.getOrDefault(u, "?")).toList());
        for (Player p : online()) {
            boolean me = judged.contains(p.getUniqueId());
            p.showTitle(Title.title(Text.mm(me ? Lang.t(p, "spb.judge.you.title") : Lang.t(p, "spb.judge.chosen.title", who)),
                    Text.mm(me ? Lang.t(p, "spb.judge.you.sub") : Lang.t(p, "spb.judge.chosen.sub")),
                    Title.Times.times(Duration.ZERO, Duration.ofMillis(1300), Duration.ofMillis(300))));
        }
    }

    /** A second chance used up: the island and the builder stay. */
    private void loseLife(UUID who) {
        int left = lives.merge(who, -1, Integer::sum);
        guardian.say("spare", 2, names.getOrDefault(who, "?"));
        Player p = Bukkit.getPlayer(who);
        if (p != null && alive.contains(who)) {
            Sfx.play(p, Sfx.OUT, 0.6f, 1.3f);
            p.showTitle(Title.title(Text.mm(Lang.t(p, "spb.life.title")), Text.mm(Lang.t(p, "spb.life.sub", left)),
                    Title.Times.times(Duration.ZERO, Duration.ofMillis(1500), Duration.ofMillis(200))));
        }
        for (Player o : online()) if (o != p) Lang.msg(o, "spb.life.other", names.getOrDefault(who, "?"), left);
    }

    /** The builder is out: lightning, a title; from now on they watch as a spectator. */
    private void out(UUID who, int plot) {
        guardian.shatter(plot);
        for (Entity e : world.getEntities()) if (e.getScoreboardTags().contains(HOLO) && e.getLocation().distanceSquared(middle(plot)) < 200) e.remove();
        world.strikeLightningEffect(middle(plot));
        alive.remove(who);
        Player p = Bukkit.getPlayer(who);
        if (p != null && players.containsKey(who)) {
            Sfx.play(p, Sfx.OUT, 0.8f, 1f);
            // the saddest trumpet there is
            music.phrase(p, Sound.BLOCK_NOTE_BLOCK_TRUMPET, 7, 0.6f, 62, 61, 60, 59, 0, 59);
            music.phrase(p, Sound.BLOCK_NOTE_BLOCK_DIDGERIDOO, 7, 0.6f, 38, 37, 36, 35, 35, 35);
            p.showTitle(Title.title(Text.mm(Lang.t(p, "spb.out.title")), Text.mm(Lang.t(p, "spb.out.sub", round)),
                    Title.Times.times(Duration.ofMillis(200), Duration.ofSeconds(3), Duration.ofMillis(500))));
            plugin.gameCoins(p, 15 + 4L * Math.min(round, 10), Lang.t(p, "reason.participation"));
        }
        for (Player o : online()) if (o != p) Lang.msg(o, "spb.out.other", names.getOrDefault(who, "?"));
    }

    /** Still in the game (a spectator only for a while: a perfect build, the judging). */
    public boolean stillIn(Player p) {
        return alive.contains(p.getUniqueId());
    }

    private void toSpectator(Player p) {
        p.setGameMode(GameMode.SPECTATOR);
        p.teleport(viewpoint());
    }

    private void removeHolos() {
        if (world == null) return;
        for (Entity e : world.getEntities()) if (e.getScoreboardTags().contains(HOLO)) e.remove();
    }

    private void afterJudge() {
        removeHolos();
        if (alive.size() <= 1) {
            endGame(alive.isEmpty() ? null : alive.iterator().next());
            return;
        }
        nextRound();
    }

    private void endGame(UUID winner) {
        cancelSteps();
        music.stop();
        bestCombos();
        endWhim();
        removeGhosts();
        if (guardian != null) {
            guardian.rest();
            guardian.watch(List.of());
        }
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
        cancelSteps();
        endWhim();
        for (Player p : online()) {
            p.setGameMode(GameMode.ADVENTURE);
            plugin.lobby().sendToLobby(p, true);
        }
        players.clear();
        alive.clear();
        accuracy.clear();
        perfectAt.clear();
        judged.clear();
        names.clear();
        lives.clear();
        powers.clear();
        powerClick.clear();
        ready.clear();
        music.stop();
        clearRound();
        twist = null;
        build(world);
        if (guardian != null) guardian.remove();
        guardian = null;
        phase = Phase.IDLE;
    }

    public void leaveGame(Player p) {
        if (!players.containsKey(p.getUniqueId())) return;
        gone(p);
        endWhim(p);
        plugin.lobby().sendToLobby(p, true);
        checkLast();
    }

    /** Takes a player out of the round: the crystal of a builder goes too. */
    private boolean gone(Player p) {
        Integer plot = players.remove(p.getUniqueId());
        if (alive.remove(p.getUniqueId()) && guardian != null && plot != null) guardian.shatter(plot);
        ready.remove(p.getUniqueId());
        if (p.getUniqueId().equals(trickster)) trickster = null;
        return plot != null;
    }

    private void checkLast() {
        if (open() || phase == Phase.ENDING) return;
        if (alive.size() <= 1) endGame(alive.isEmpty() ? null : alive.iterator().next());
    }

    public void shutdown() {
        cancelSteps();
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
        if (alive.contains(p.getUniqueId())) {
            lines.add(Lang.t(p, "spb.sb.acc", accuracy.getOrDefault(p.getUniqueId(), 0)));
            int left = lives.getOrDefault(p.getUniqueId(), 1);
            if (hearts > 1 || left > 1) lines.add(Lang.t(p, "spb.sb.lives", "<red>" + "❤".repeat(left) + "<dark_gray>" + "❤".repeat(Math.max(0, 2 - left))));
        }
        if (agreed.contains(p.getUniqueId())) lines.add(Lang.t(p, "spb.sb.deal", Lang.t(p, offers.get(p.getUniqueId()).key())));
        lines.add(Lang.t(p, "spb.sb.mode", Lang.t(p, mode.key())));
        if (twist != null) lines.add(Lang.t(p, "spb.sb.whim", Lang.t(p, twist.key())));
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
        listMenu(p, 0, 0);
    }

    /** One page for every difficulty. */
    private void listMenu(Player p, int level, int at) {
        Menu m = Menu.paint(p, PackArt.Theme.ADMIN, 6, Lang.t(p, "spb.ed.list"));
        List<SbBuilds.Build> all = builds().all().stream().filter(b -> builds().difficulty(b) == level).toList();
        int pages = Math.max(1, (all.size() + 44) / 45), page = Math.min(at, pages - 1);
        for (int i = 0; i < 45 && page * 45 + i < all.size(); i++) {
            SbBuilds.Build b = all.get(page * 45 + i);
            int d = builds().difficulty(b);
            List<String> lore = new ArrayList<>(Lang.lines(p, "spb.ed.item.lore", b.blocks().size(), b.mobs().size()));
            lore.add("");
            lore.add(Lang.t(p, "spb.ed.diff", Lang.t(p, "spb.diff." + d), Lang.t(p, builds().difficultySet(b) ? "spb.ed.diff.set" : "spb.ed.diff.guess")));
            lore.add(Lang.t(p, "spb.ed.diff.click"));
            m.set(i, Items.make(b.icon(), "<white><bold>" + b.name() + " " + Lang.t(p, "spb.diff." + d), lore), e -> {
                if (e.isRightClick() && !e.isShiftClick()) {
                    int nd = builds().nextDifficulty(b);
                    Lang.msg(p, "spb.ed.diff.done", b.name(), Lang.t(p, "spb.diff." + nd));
                    listMenu(p, level, page);
                } else if (e.isShiftClick() && e.isRightClick()) {
                    builds().remove(b.name());
                    Lang.msg(p, "spb.ed.deleted", b.name());
                    listMenu(p, level, page);
                } else {
                    loadEdit(b);
                    p.closeInventory();
                    Lang.msg(p, "spb.ed.loaded", b.name());
                }
            });
        }
        for (int i = 0; i < 3; i++) {
            int to = i;
            m.button(48 + i * 2, 2, i == level ? List.of(MenuPaint.GREEN, MenuPaint.GOLD, MenuPaint.RED).get(i) : MenuPaint.GREY, Items.make(List.of(Material.LIME_DYE, Material.YELLOW_DYE, Material.RED_DYE).get(i), Lang.t(p, "spb.diff." + i)), SbBuilds.LEVELS[i], SbBuilds.LEVELS[i], e -> listMenu(p, to, 0));
        }
        String pageOf = (page + 1) + "/" + pages;
        if (pages > 1) m.button(45, 1, MenuPaint.GREY, Items.make(Material.BARRIER, Lang.t(p, "word.close")), e -> p.closeInventory()).button(46, 2, MenuPaint.GREY, Items.make(Material.PAPER, "<white><bold>" + pageOf), pageOf, pageOf, e -> listMenu(p, level, (page + 1) % pages));
        else m.close(p);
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
        return phase == Phase.BUILD && plot != null && stillBuilding(p.getUniqueId()) && inArea(plot, b);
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
        if (!editor && moved(p)) return;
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
        if (!inArena(e.getPlayer())) return;
        e.setCancelled(true);
        touch(e.getPlayer(), e.getRightClicked());
    }

    @EventHandler(ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent e) {
        Player p = e.getPlayer();
        if (!inArena(p)) return;
        if (moved(p)) {
            e.setCancelled(true);
            return;
        }
        // a door or a bed: both halves have to fit, and the other half must be free of mobs
        for (Block b : parts(e.getBlock())) {
            boolean ok = editors.contains(p.getUniqueId()) ? inEditArea(b) : canBuild(p, b);
            if (!ok || mobIn(b) != null) {
                e.setCancelled(true);
                // say why, so a refused block is never a mystery
                if (!editors.contains(p.getUniqueId())) p.sendActionBar(Text.mm(Lang.t(p, mobIn(b) != null ? "spb.cant.mob"
                        : phase != Phase.BUILD ? "spb.cant.phase" : !stillBuilding(p.getUniqueId()) ? "spb.cant.out" : "spb.cant.area")));
                return;
            }
        }
        if (!editors.contains(p.getUniqueId())) placed(p, e.getBlock());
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
        if (!canBuild(p, e.getBlock()) || moved(p)) {
            e.setCancelled(true);
            return;
        }
        e.setDropItems(false);
        e.setExpToDrop(0);
        // one item back for a whole door or bed, whichever half was hit
        BlockData d = e.getBlock().getBlockData();
        List<ItemStack> back = secondary(d) ? List.of(new ItemStack(d.getPlacementMaterial())) : items(d);
        for (ItemStack it : back) if (it.getType().isItem() && !it.getType().name().endsWith("BUCKET")) p.getInventory().addItem(it);
        for (Block o : parts(e.getBlock())) if (!o.equals(e.getBlock())) halves.add(o);
        if (!halves.isEmpty()) Bukkit.getScheduler().runTask(plugin, halves::clear);
    }

    /** A carpet, a torch, a door... whose block is gone falls off by itself: back into the builder's inventory with it. */
    @EventHandler(ignoreCancelled = true)
    public void onFallOff(com.destroystokyo.paper.event.block.BlockDestroyEvent e) {
        Block b = e.getBlock();
        if (world == null || !b.getWorld().equals(world) || halves.remove(b) || phase != Phase.BUILD) return;
        for (UUID u : builders()) {
            if (!inArea(players.get(u), b)) continue;
            for (ItemStack it : items(b.getBlockData())) if (!it.getType().name().endsWith("BUCKET")) Bukkit.getPlayer(u).getInventory().addItem(it);
            return;
        }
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
        touch(p, mob);
        if (!tags.contains(MOB)) return;
        if (editors.contains(p.getUniqueId())) {
            if (tags.contains(EDIT_MOB)) mob.remove();
            return;
        }
        Integer plot = players.get(p.getUniqueId());
        if (phase != Phase.BUILD || plot == null || !stillBuilding(p.getUniqueId()) || !tags.contains("spb_p" + plot) || moved(p)) return;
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
        if (builder && frozen && e.getTo().getWorld().equals(world)) {
            Location was = stood.get(p.getUniqueId());
            if (was != null && Math.hypot(e.getTo().getX() - was.getX(), e.getTo().getZ() - was.getZ()) > 0.35) moved(p);
        }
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
        modeVotes.remove(p.getUniqueId());
        if (gone(p)) {
            endWhim(p);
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
