package eu.theredline.core.dis;

import eu.theredline.core.Arena;
import eu.theredline.core.Items;
import eu.theredline.core.Lang;
import eu.theredline.core.PlayerData;
import eu.theredline.core.RedlineCore;
import eu.theredline.core.Sfx;
import eu.theredline.core.Text;
import eu.theredline.core.Worlds;
import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.Chunk;
import org.bukkit.Difficulty;
import org.bukkit.GameMode;
import org.bukkit.GameRules;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Entity;
import org.bukkit.entity.FallingBlock;
import org.bukkit.entity.Item;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityChangeBlockEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.event.entity.EntityRegainHealthEvent;
import org.bukkit.event.entity.EntityTargetEvent;
import org.bukkit.event.entity.FoodLevelChangeEvent;
import org.bukkit.event.entity.ItemSpawnEvent;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerQuitEvent;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Random;
import java.util.Set;
import java.util.UUID;

/**
 * Katastrofy: a map, a disaster, stay alive. Up to 32 players. It runs for as long as anyone is on it and is completely
 * asleep otherwise: the first one in starts it, the last one out stops it. Round after round the map is built anew,
 * everyone is dropped on it, and whoever dies watches the rest through the glass floor of the viewing room above.
 */
public final class Disasters implements Arena {
    public static final int MAX = 32;
    public static final String WORLD = "dis_world";
    static final String TAG = "dis_thing";
    private static final int Y = DisMaps.Y, ROOM_Y = Y + 52, HALL = 14, TERRACE = 26, CLEAR = 50;
    private static final int PREPARE_SECONDS = 15, RESULT_SECONDS = 10, GRACE_SECONDS = 30, COLUMNS_PER_TICK = 450, BLOCKS_PER_TICK = 12000;

    private enum Phase { IDLE, PREPARE, GRACE, RUN, RESULT }

    private final RedlineCore plugin;
    private final int id;
    private final Random rnd = new Random();
    private World world;
    private Phase phase = Phase.IDLE;
    private final Set<UUID> players = new LinkedHashSet<>(), alive = new LinkedHashSet<>();
    private int ticks, round;
    private int map = -1;
    private final List<Integer> mapBag = new ArrayList<>();
    private final List<DisEvent.Kind> kindBag = new ArrayList<>();
    private DisEvent.Kind forcedKind;
    private int forcedMap = -1;
    private final List<DisEvent> events = new ArrayList<>();
    private DisEvent.Kind kind;
    /** What runs together with {@code kind}: the second one of every fifth round, or the rest of an ordered pack. */
    private final List<DisEvent.Kind> extra = new ArrayList<>();
    private final List<String> deadThisRound = new ArrayList<>();
    // rebuilding the map a little every tick
    private Map<Long, BlockData> plan;
    private final DisStore store;
    /** The team's map being played (null on a built-in one). */
    private String customMap;
    private boolean lobbyDirty;
    private Iterator<Map.Entry<Long, BlockData>> placing;
    private int clearX;
    private boolean built;
    private final List<Chunk> kept = new ArrayList<>();
    private final Map<Lang.Language, BossBar> bars = new EnumMap<>(Lang.Language.class);
    private final Map<Lang.Language, TextDisplay> boards = new EnumMap<>(Lang.Language.class), scores = new EnumMap<>(Lang.Language.class);
    private final List<String> lastSurvivors = new ArrayList<>();
    /** Bought for the next round: the leap, the balloon. */
    private final Set<UUID> boughtLeap = new java.util.HashSet<>(), boughtBalloon = new java.util.HashSet<>();
    private final Map<UUID, Long> leapReady = new java.util.HashMap<>();
    private static final int LEAP_PRICE = 150, BALLOON_PRICE = 300;
    private static final long LEAP_COOLDOWN_MS = 6000;
    /** Disasters players ordered from the NPC: they come before the random ones, first to order, first to come. */
    private record Order(DisEvent.Kind kind, UUID by, String name, List<DisEvent.Kind> more) {
        List<DisEvent.Kind> all() {
            List<DisEvent.Kind> l = new ArrayList<>();
            l.add(kind);
            l.addAll(more);
            return l;
        }
    }
    private final List<Order> queue = new ArrayList<>();
    private final List<String> sentBy = new ArrayList<>();
    /** Whose order is being played: they may order again when this round is over. */
    private final Set<UUID> orderedNow = new java.util.HashSet<>();
    /** The rest of the pack the last order taken from the queue had. */
    private List<DisEvent.Kind> packMore = List.of();
    /** What a player has picked for a pack so far. */
    private final Map<UUID, List<DisEvent.Kind>> picking = new java.util.HashMap<>();
    /** A pack is up to this many disasters of the player's choice in one round; it costs what they cost together. */
    private static final int QUEUE_MAX = 50, PACK_MAX = 3;
    /** Disasters of one round start one after the other, this many ticks apart, and each stops when its time is up: the server isn't hit by all of them at the same moment. */
    private static final int START_GAP = 25 * 20;
    private final List<DisEvent.Kind> waiting = new ArrayList<>();
    private final Map<DisEvent, Integer> eventEnds = new java.util.IdentityHashMap<>();
    private int runLength, runElapsed;
    private static final Set<String> CHEAP = Set.of("HAIL", "ZOMBIES", "SKELETONS", "SPIDERS", "BEES", "BLIZZARD", "SANDSTORM", "DARKNESS", "PHANTOMS"),
            DEAR = Set.of("VOLCANO", "METEORS", "TSUNAMI", "WITHER", "BLACKHOLE", "LASER", "RADIATION", "TORNADO");
    private org.bukkit.entity.Mannequin orderNpc;
    private final Map<Lang.Language, TextDisplay> orderLabels = new EnumMap<>(Lang.Language.class);

    public Disasters(RedlineCore plugin, int id) {
        this.plugin = plugin;
        this.id = id;
        this.store = new DisStore(plugin);
        for (String line : store.queue()) {
            String[] a = line.split("\\|", 4);
            try {
                List<DisEvent.Kind> more = new ArrayList<>();
                if (a.length > 3) for (String k : a[3].split(",")) if (k.length() > 1) more.add(DisEvent.Kind.valueOf(k));
                queue.add(new Order(DisEvent.Kind.valueOf(a[0]), UUID.fromString(a[1]), a[2], more));
            } catch (RuntimeException ignored) {
                // a disaster that no longer exists
            }
        }
        for (Lang.Language l : Lang.Language.values()) bars.put(l, BossBar.bossBar(Component.empty(), 1f, BossBar.Color.RED, BossBar.Overlay.PROGRESS));
    }

    public static boolean isWorld(String name) {
        return name.startsWith("dis_");
    }

    @Override public void start() {
        world = Worlds.arena(WORLD, 6000);
        world.setDifficulty(Difficulty.NORMAL);
        world.setGameRule(GameRules.FALL_DAMAGE, true);
        world.setGameRule(GameRules.FIRE_DAMAGE, true);
        world.setGameRule(GameRules.DROWNING_DAMAGE, true);
        world.setGameRule(GameRules.KEEP_INVENTORY, true);
        world.setStorm(false);
        room();
        Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 1L, 1L);
    }

    // ---------------------------------------------------------------- the viewing room

    private World roomTarget;

    private void rp(int x, int y, int z, String s) {
        roomTarget.getBlockAt(x, y, z).setBlockData(Bukkit.createBlockData("minecraft:" + s), false);
    }

    /**
     * The lobby high above the map: a hall with a glass floor in the middle to watch through, a wide terrace all round
     * it, and on top an open upper floor with the big scoreboard and banners. Only ever built, nothing touches it.
     */
    private void room() {
        room(world);
    }

    /** The team's lobby when they built one, else ours. */
    private void room(World target) {
        roomTarget = target;
        for (int x = -DisStore.LOBBY_R; x <= DisStore.LOBBY_R; x++) for (int z = -DisStore.LOBBY_R; z <= DisStore.LOBBY_R; z++) for (int y = DisStore.LOBBY_Y0; y <= DisStore.LOBBY_Y1; y++) {
            Block b = target.getBlockAt(x, y, z);
            if (!b.getType().isAir()) b.setType(Material.AIR, false);
        }
        target.setSpawnLocation(0, ROOM_Y + 1, 10);
        if (store.has(DisStore.LOBBY)) {
            DisStore.paste(target, store.plan(DisStore.LOBBY));
            return;
        }
        // the floor: stone terrace, polished hall, glass over the map in the middle
        for (int x = -TERRACE; x <= TERRACE; x++) for (int z = -TERRACE; z <= TERRACE; z++) {
            int d = Math.max(Math.abs(x), Math.abs(z));
            String s = d <= 7 ? (d == 7 ? "polished_blackstone_bricks" : "glass")
                    : d <= HALL ? (Math.floorMod(x + z, 2) == 0 ? "polished_deepslate" : "polished_blackstone")
                    : Math.floorMod(x, 4) == 0 || Math.floorMod(z, 4) == 0 ? "stone_bricks" : "smooth_stone";
            // skylights all over, or the whole middle of the map would lie in the dark under the lobby
            boolean skylight = d > 7 && d < TERRACE - 1 && Math.floorMod(x, 6) == 3 && Math.floorMod(z, 6) == 3;
            rp(x, ROOM_Y, z, skylight ? "glass" : s);
            rp(x, ROOM_Y - 1, z, d <= 7 || skylight ? "air" : "polished_deepslate");
            // the railing round the terrace, and an invisible wall above it so nobody falls
            if (d == TERRACE) {
                rp(x, ROOM_Y + 1, z, railing(x, z, TERRACE));
                for (int y = ROOM_Y + 2; y <= ROOM_Y + 22; y++) rp(x, y, z, "barrier");
            }
        }
        // the hall: glass walls between dark piers, a door in each side
        for (int y = ROOM_Y + 1; y <= ROOM_Y + 6; y++) for (int a = -HALL; a <= HALL; a++) for (int[] c : new int[][]{{a, -HALL}, {a, HALL}, {-HALL, a}, {HALL, a}}) {
            boolean pier = Math.floorMod(a, 7) == 0;
            boolean door = Math.abs(a) <= 2 && y <= ROOM_Y + 3;
            if (door) continue;
            rp(c[0], y, c[1], pier || y == ROOM_Y + 6 ? "polished_deepslate" : "light_gray_stained_glass");
        }
        // the upper floor: the hall's roof, open to the sky, with a skylight over the glass floor
        for (int x = -HALL; x <= HALL; x++) for (int z = -HALL; z <= HALL; z++) {
            int d = Math.max(Math.abs(x), Math.abs(z));
            rp(x, ROOM_Y + 7, z, d <= 4 || d > 7 && Math.floorMod(x, 6) == 3 && Math.floorMod(z, 6) == 3 ? "glass" : Math.floorMod(x, 6) == 0 && Math.floorMod(z, 6) == 0 ? "sea_lantern" : Math.floorMod(x + z, 2) == 0 ? "polished_andesite" : "smooth_stone");
            if (d == HALL) rp(x, ROOM_Y + 8, z, railing(x, z, HALL));
        }
        // two wide stairs up the outside of the hall, on the terrace
        for (int s = 0; s < 7; s++) for (int w = 0; w < 3; w++) {
            rp(HALL + 1 + w, ROOM_Y + 1 + s, -8 + s, "polished_deepslate_stairs[facing=south]");
            rp(-HALL - 1 - w, ROOM_Y + 1 + s, -8 + s, "polished_deepslate_stairs[facing=south]");
            for (int y = ROOM_Y + 1; y <= ROOM_Y + s; y++) {
                rp(HALL + 1 + w, y, -8 + s, "polished_deepslate");
                rp(-HALL - 1 - w, y, -8 + s, "polished_deepslate");
            }
        }
        for (int w = 0; w < 3; w++) for (int z = -1; z <= 1; z++) {
            rp(HALL + 1 + w, ROOM_Y + 7, z, "polished_andesite");
            rp(-HALL - 1 - w, ROOM_Y + 7, z, "polished_andesite");
            for (int y = ROOM_Y + 1; y < ROOM_Y + 7; y++) { rp(HALL + 1 + w, y, z, "polished_deepslate"); rp(-HALL - 1 - w, y, z, "polished_deepslate"); }
        }
        for (int z = -1; z <= 1; z++) { rp(HALL, ROOM_Y + 8, z, "air"); rp(-HALL, ROOM_Y + 8, z, "air"); }
        // the scoreboard: a big black panel in a frame on the north side of the upper floor
        for (int x = -9; x <= 9; x++) for (int y = ROOM_Y + 8; y <= ROOM_Y + 18; y++) {
            boolean frame = Math.abs(x) == 9 || y == ROOM_Y + 8 || y == ROOM_Y + 18;
            rp(x, y, -HALL + 1, frame ? "polished_blackstone_bricks" : "black_concrete");
        }
        for (int x = -9; x <= 9; x += 3) rp(x, ROOM_Y + 19, -HALL + 1, "red_concrete");
        // banners: on the hall's walls, and on tall poles round the upper floor and the terrace
        for (int a = -7; a <= 7; a += 7) {
            rp(a, ROOM_Y + 5, -HALL - 1, "red_wall_banner[facing=north]");
            rp(a, ROOM_Y + 5, HALL + 1, "red_wall_banner[facing=south]");
        }
        for (int[] c : new int[][]{{-HALL + 1, HALL - 1}, {HALL - 1, HALL - 1}, {-HALL + 1, -HALL + 3}, {HALL - 1, -HALL + 3}}) {
            for (int y = ROOM_Y + 8; y <= ROOM_Y + 15; y++) rp(c[0], y, c[1], "polished_blackstone_wall");
            rp(c[0], ROOM_Y + 16, c[1], "sea_lantern");
            rp(c[0] + (c[0] < 0 ? 1 : -1), ROOM_Y + 15, c[1], c[0] < 0 ? "red_wall_banner[facing=east]" : "red_wall_banner[facing=west]");
        }
        for (int[] c : new int[][]{{-TERRACE + 1, -TERRACE + 1}, {TERRACE - 1, -TERRACE + 1}, {-TERRACE + 1, TERRACE - 1}, {TERRACE - 1, TERRACE - 1}}) {
            for (int y = ROOM_Y + 1; y <= ROOM_Y + 9; y++) rp(c[0], y, c[1], "polished_blackstone_wall");
            rp(c[0], ROOM_Y + 10, c[1], "sea_lantern");
            rp(c[0] + (c[0] < 0 ? 1 : -1), ROOM_Y + 8, c[1], c[0] < 0 ? "red_wall_banner[facing=east]" : "red_wall_banner[facing=west]");
        }
        // benches on the terrace looking out, planters between them
        for (int a = -TERRACE + 3; a <= TERRACE - 3; a++) {
            if (Math.floorMod(a, 8) == 0) {
                for (int[] c : new int[][]{{a, -TERRACE + 1}, {a, TERRACE - 1}, {-TERRACE + 1, a}, {TERRACE - 1, a}}) {
                    rp(c[0], ROOM_Y + 1, c[1], "spruce_planks");
                    rp(c[0], ROOM_Y + 2, c[1], "flowering_azalea_leaves[persistent=true]");
                }
            } else if (Math.floorMod(a, 8) != 4) {
                // the backs of the seats on the railing side: they look in, over the floor
                rp(a, ROOM_Y + 1, TERRACE - 1, "spruce_stairs[facing=south]");
                rp(a, ROOM_Y + 1, -TERRACE + 1, "spruce_stairs[facing=north]");
                rp(TERRACE - 1, ROOM_Y + 1, a, "spruce_stairs[facing=east]");
                rp(-TERRACE + 1, ROOM_Y + 1, a, "spruce_stairs[facing=west]");
            }
        }
        // red carpets from each side of the hall out to the railing, and a red ring round the skylight upstairs
        for (int a = HALL + 1; a <= TERRACE - 2; a++) for (int w = -1; w <= 1; w++) {
            rp(w, ROOM_Y + 1, a, "red_carpet");
            rp(w, ROOM_Y + 1, -a, "red_carpet");
            if (a >= HALL + 4) {
                rp(a, ROOM_Y + 1, w, "red_carpet");
                rp(-a, ROOM_Y + 1, w, "red_carpet");
            }
        }
        for (int x = -6; x <= 6; x++) for (int z = -6; z <= 6; z++) if (Math.max(Math.abs(x), Math.abs(z)) >= 5) rp(x, ROOM_Y + 8, z, "red_carpet");
        // ceiling of the hall, lit
        for (int x = -HALL + 2; x <= HALL - 2; x += 5) for (int z = -HALL + 2; z <= HALL - 2; z += 5) rp(x, ROOM_Y + 6, z, "sea_lantern");
    }

    // ---------------------------------------------------------------- the editor (MapEdits)

    /** What can be edited: id and name. */
    public List<String[]> editable() {
        List<String[]> l = new ArrayList<>();
        l.add(new String[]{DisStore.LOBBY, Lang.t(Lang.Language.CS, "medit.dis.lobby")});
        for (int i = 0; i < DisMaps.COUNT; i++) l.add(new String[]{String.valueOf(i), Lang.t(Lang.Language.CS, DisMaps.key(i))});
        for (String c : store.customIds()) l.add(new String[]{c, store.name(c)});
        return l;
    }

    /** A map the team made themselves (only those can be deleted). */
    public boolean isCustom(String id) {
        return store.customIds().contains(id);
    }

    public String newMap(String name, String by) {
        return store.create(name, by);
    }

    public void deleteMap(String id) {
        store.delete(id);
        mapBag.clear();
    }

    /** An empty edit world gets what is played now, a new map a plate of grass to start from. */
    public void fillEditor(World w, String id) {
        if (id.equals(DisStore.LOBBY)) {
            room(w);
            w.setSpawnLocation(0, ROOM_Y + 1, 10);
            return;
        }
        if (store.has(id)) DisStore.paste(w, store.plan(id));
        else if (!isCustom(id)) DisStore.paste(w, DisMaps.build(Integer.parseInt(id), new java.util.Random(id.hashCode())));
        else for (int x = -DisMaps.HALF; x <= DisMaps.HALF; x++) for (int z = -DisMaps.HALF; z <= DisMaps.HALF; z++) {
            w.getBlockAt(x, Y, z).setType(Material.GRASS_BLOCK, false);
            for (int y = Y - 3; y < Y; y++) w.getBlockAt(x, y, z).setType(y == Y - 1 ? Material.DIRT : Material.STONE, false);
        }
        w.setSpawnLocation(0, Y + 25, 0);
    }

    /** Saved in the editor: played from the next round on. */
    public int editorSaved(World w, String id) throws java.io.IOException {
        int n = store.capture(w, id);
        changed(id);
        return n;
    }

    /** Back to the built-in one. */
    public void editorReset(String id) {
        store.remove(id);
        changed(id);
    }

    public void editorSpot(String what, Location l) {
        store.spot(what, l);
        changed(DisStore.LOBBY);
    }

    private void changed(String id) {
        mapBag.clear();
        if (!id.equals(DisStore.LOBBY)) return;
        // nobody stands up there while the game sleeps; otherwise it changes between two rounds
        if (phase == Phase.IDLE) room();
        else lobbyDirty = true;
    }

    private int mapCount() {
        return DisMaps.COUNT + store.liveIds().size();
    }

    /** The map's name in this language. */
    private String mapTitle(Lang.Language l) {
        if (map < 0) return "-";
        return map < DisMaps.COUNT ? Lang.t(l, DisMaps.key(map)) : customMap == null ? "-" : store.name(customMap);
    }

    /** The blocks of map number n: what the team saved, else built by code. */
    private Map<Long, BlockData> planOf(int n) {
        if (n < DisMaps.COUNT) {
            customMap = null;
            return store.has(String.valueOf(n)) ? store.plan(String.valueOf(n)) : DisMaps.build(n, rnd);
        }
        List<String> live = store.liveIds();
        if (n - DisMaps.COUNT >= live.size()) {
            map = 0;
            return planOf(0);
        }
        customMap = live.get(n - DisMaps.COUNT);
        return store.plan(customMap);
    }

    /** A railing piece on the edge of a square: a post in the corners, a joined wall along the sides. */
    private static String railing(int x, int z, int edge) {
        boolean ew = Math.abs(z) == edge, ns = Math.abs(x) == edge;
        if (ew && ns) return "polished_blackstone_wall";
        return ew ? "polished_blackstone_wall[east=low,west=low,up=false]" : "polished_blackstone_wall[north=low,south=low,up=false]";
    }

    private Location roomSpot() {
        double[] own = store.spot("spawn");
        if (own != null) {
            Location at = new Location(world, own[0], own[1], own[2], (float) own[3], 0);
            for (int i = 0; i < 6; i++) {
                Location near = at.clone().add(rnd.nextDouble() * 4 - 2, 0, rnd.nextDouble() * 4 - 2);
                if (near.getBlock().isPassable() && near.clone().add(0, 1, 0).getBlock().isPassable() && !near.clone().add(0, -1, 0).getBlock().isPassable()) return near;
            }
            return at;
        }
        if (store.has(DisStore.LOBBY)) return world.getSpawnLocation().add(0.5, 0, 0.5);
        double a = rnd.nextDouble() * Math.PI * 2, r = 9 + rnd.nextDouble() * 4;
        return new Location(world, Math.cos(a) * r + 0.5, ROOM_Y + 1, Math.sin(a) * r + 0.5, rnd.nextFloat() * 360, 40);
    }

    /** Above the room's middle: what is going on, in the viewer's language. */
    private void showBoards() {
        Location npcAt = null;
        if (orderNpc == null || !orderNpc.isValid()) {
            npcAt = orderSpot();
            orderNpc = spawnOrderNpc(npcAt);
        }
        for (Lang.Language l : Lang.Language.values()) {
            TextDisplay d = boards.get(l);
            if (d == null || !d.isValid()) {
                double[] infoAt = store.spot("info");
                d = world.spawn(infoAt != null ? new Location(world, infoAt[0], infoAt[1], infoAt[2]) : new Location(world, 0.5, ROOM_Y + 4.5, 0.5), TextDisplay.class, t -> {
                    t.setBillboard(org.bukkit.entity.Display.Billboard.CENTER);
                    t.setPersistent(false);
                    t.setVisibleByDefault(false);
                    t.setDefaultBackground(true);
                    t.addScoreboardTag("dis_board");
                });
                boards.put(l, d);
            }
            String kinds = kind == null ? Lang.t(l, "dis.board.none") : kindNames(l);
            d.text(Text.mm(Lang.t(l, "dis.board", mapTitle(l), phase == Phase.RUN || phase == Phase.GRACE ? kinds : Lang.t(l, "dis.board.none"), alive.size(), players.size(), round)));
            TextDisplay s = scores.get(l);
            if (s == null || !s.isValid()) {
                double[] scoreAt = store.spot("board");
                s = world.spawn(scoreAt != null ? new Location(world, scoreAt[0], scoreAt[1], scoreAt[2]) : new Location(world, 0.5, ROOM_Y + 9.2, -HALL + 2.6, 0, 0), TextDisplay.class, t -> {
                    t.setBillboard(org.bukkit.entity.Display.Billboard.VERTICAL);
                    t.setPersistent(false);
                    t.setVisibleByDefault(false);
                    t.setBackgroundColor(org.bukkit.Color.fromARGB(0, 0, 0, 0));
                    t.setLineWidth(300);
                    t.setTransformation(new org.bukkit.util.Transformation(new org.joml.Vector3f(), new org.joml.AxisAngle4f(), new org.joml.Vector3f(2f, 2f, 2f), new org.joml.AxisAngle4f()));
                    t.addScoreboardTag("dis_board");
                });
                scores.put(l, s);
            }
            s.text(Text.mm(scoreText(l)));
            TextDisplay o = orderLabels.get(l);
            if (o == null || !o.isValid()) {
                o = world.spawn(orderNpc.getLocation().add(0, 2.35, 0), TextDisplay.class, t -> {
                    t.setBillboard(org.bukkit.entity.Display.Billboard.CENTER);
                    t.setPersistent(false);
                    t.setVisibleByDefault(false);
                    t.setDefaultBackground(true);
                    t.addScoreboardTag("dis_board");
                });
                o.text(Text.mm(Lang.t(l, "dis.buy.npc")));
                orderLabels.put(l, o);
            }
            for (Player p : onlinePlayers()) {
                if (Lang.of(p) == l) { p.showEntity(plugin, d); p.showEntity(plugin, s); p.showEntity(plugin, o); }
                else { p.hideEntity(plugin, d); p.hideEntity(plugin, s); p.hideEntity(plugin, o); }
            }
        }
    }

    /** The big board: who made it last round, and the longest runs among those here. */
    private String scoreText(Lang.Language l) {
        StringBuilder b = new StringBuilder(Lang.t(l, "dis.score.title", round)).append("\n\n");
        b.append(Lang.t(l, "dis.score.last")).append("\n");
        if (lastSurvivors.isEmpty()) b.append(Lang.t(l, "dis.score.nobody")).append("\n");
        for (int i = 0; i < Math.min(5, lastSurvivors.size()); i++) b.append("<green>").append(lastSurvivors.get(i)).append("\n");
        if (lastSurvivors.size() > 5) b.append("<gray>+").append(lastSurvivors.size() - 5).append("\n");
        b.append("\n").append(Lang.t(l, "dis.score.best")).append("\n");
        List<Player> top = new ArrayList<>(onlinePlayers());
        top.sort((x, y) -> plugin.data(y).disBestStreak - plugin.data(x).disBestStreak);
        for (int i = 0; i < Math.min(5, top.size()); i++) b.append("<gold>").append(i + 1).append(". <white>").append(top.get(i).getName()).append(" <yellow>").append(plugin.data(top.get(i)).disBestStreak).append("\n");
        return b.toString();
    }

    private void removeBoards() {
        boards.values().forEach(Entity::remove);
        boards.clear();
        scores.values().forEach(Entity::remove);
        scores.clear();
        orderLabels.values().forEach(Entity::remove);
        orderLabels.clear();
        if (orderNpc != null) orderNpc.remove();
        orderNpc = null;
    }

    /** Where the team put the NPC, or else a free spot a few steps from where people arrive, looking at them. */
    private Location orderSpot() {
        double[] own = store.spot("npc");
        if (own != null) return new Location(world, own[0], own[1], own[2], (float) own[3], 0);
        double[] sp = store.spot("spawn");
        Location base = sp != null ? new Location(world, sp[0], sp[1], sp[2]) : store.has(DisStore.LOBBY) ? world.getSpawnLocation().add(0.5, 0, 0.5) : new Location(world, 0.5, ROOM_Y + 1, 9.5);
        for (int r = 4; r <= 10; r++) for (int d = 0; d < 360; d += 30) {
            Location at = new Location(world, Math.floor(base.getX() + Math.cos(Math.toRadians(d)) * r) + 0.5, base.getY(), Math.floor(base.getZ() + Math.sin(Math.toRadians(d)) * r) + 0.5);
            if (!at.getBlock().isPassable() || at.getBlock().isLiquid() || !at.clone().add(0, 1, 0).getBlock().isPassable() || !at.clone().add(0, -1, 0).getBlock().getType().isSolid()) continue;
            at.setDirection(base.toVector().subtract(at.toVector()));
            at.setPitch(0);
            return at;
        }
        return base.clone().add(3, 0, 0);
    }

    private org.bukkit.entity.Mannequin spawnOrderNpc(Location at) {
        return world.spawn(at, org.bukkit.entity.Mannequin.class, e -> {
            e.setProfile(io.papermc.paper.datacomponent.item.ResolvableProfile.resolvableProfile()
                    .skinPatch(s -> s.body(net.kyori.adventure.key.Key.key("rlgmng", "entity/npc/sage")).model(org.bukkit.profile.PlayerTextures.SkinModel.CLASSIC))
                    .build());
            e.setImmovable(true);
            e.setAI(false);
            e.setSilent(true);
            e.setInvulnerable(true);
            e.setCollidable(false);
            e.setPersistent(false);
            e.setDescription(null);
            e.addScoreboardTag("dis_board");
            e.getEquipment().setItemInMainHand(new org.bukkit.inventory.ItemStack(Material.TNT));
        });
    }

    /** What ordering costs: the small ones are cheap, what wrecks the map isn't. */
    private static int orderPrice(DisEvent.Kind k) {
        return CHEAP.contains(k.name()) ? 200 : DEAR.contains(k.name()) ? 600 : 350;
    }

    private static long orderCost(List<DisEvent.Kind> kinds) {
        long sum = 0;
        for (DisEvent.Kind k : kinds) sum += orderPrice(k);
        return sum;
    }

    private String names(Player p, List<DisEvent.Kind> kinds) {
        List<String> l = new ArrayList<>();
        for (DisEvent.Kind k : kinds) l.add(Lang.t(p, k.key()));
        return String.join(" + ", l);
    }

    /** Left click buys one; right click picks up to three for a pack, the buttons below buy it or start over. */
    private void orderMenu(Player p) {
        eu.theredline.core.Menu m = eu.theredline.core.Menu.themed(eu.theredline.core.PackArt.Theme.SHOP, 6, Lang.t(p, "dis.buy.title"));
        UUID u = p.getUniqueId();
        List<DisEvent.Kind> picked = picking.getOrDefault(u, List.of());
        int slot = 9;
        for (DisEvent.Kind k : DisEvent.Kind.values()) {
            boolean in = picked.contains(k);
            m.set(slot++, Items.make(k.icon, (in ? "<green><bold>✔ " : "<red><bold>") + Lang.t(p, k.key()), Lang.lines(p, in ? "dis.buy.lore.in" : "dis.buy.lore", Lang.t(p, k.key() + ".how"), Text.fmt(orderPrice(k)), PACK_MAX)), e -> {
                if (e.isRightClick() || !picking.getOrDefault(u, List.of()).isEmpty()) pick(p, k);
                else order(p, List.of(k));
                orderMenu(p);
            });
        }
        StringBuilder list = new StringBuilder();
        if (queue.isEmpty()) list.append(Lang.t(p, "dis.buy.queue.empty"));
        for (int i = 0; i < Math.min(12, queue.size()); i++) {
            Order o = queue.get(i);
            if (i > 0) list.append("\n");
            list.append(Lang.t(p, "dis.buy.queue.line", i + 1, names(p, o.all()), o.name()));
        }
        if (queue.size() > 12) list.append("\n").append(Lang.t(p, "dis.buy.queue.more", queue.size() - 12));
        m.set(49, Items.make(Material.BOOK, Lang.t(p, "dis.buy.queue.title", queue.size(), QUEUE_MAX), Lang.lines(p, "dis.buy.queue.lore", list.toString())));
        if (!picked.isEmpty()) {
            m.set(47, Items.make(Material.LIME_CONCRETE, Lang.t(p, "dis.buy.pack.buy", picked.size()), Lang.lines(p, picked.size() >= 2 ? "dis.buy.pack.lore" : "dis.buy.pack.more", names(p, picked), Text.fmt(orderCost(picked)))), e -> {
                List<DisEvent.Kind> now = picking.getOrDefault(u, List.of());
                if (now.size() >= 2 && order(p, new ArrayList<>(now))) picking.remove(u);
                orderMenu(p);
            });
            m.set(51, Items.make(Material.RED_CONCRETE, Lang.t(p, "dis.buy.pack.cancel"), List.of()), e -> {
                picking.remove(u);
                orderMenu(p);
            });
        }
        m.fill(Material.BLACK_STAINED_GLASS_PANE);
        p.openInventory(m.getInventory());
    }

    private void pick(Player p, DisEvent.Kind k) {
        List<DisEvent.Kind> l = picking.computeIfAbsent(p.getUniqueId(), x -> new ArrayList<>());
        if (l.remove(k)) {
            if (l.isEmpty()) picking.remove(p.getUniqueId());
            return;
        }
        if (l.size() >= PACK_MAX) {
            Lang.msg(p, "dis.buy.pack.max", PACK_MAX);
            p.playSound(p.getLocation(), Sound.ENTITY_VILLAGER_NO, 0.8f, 1f);
            return;
        }
        l.add(k);
        Sfx.play(p, Sfx.CLICK, 0.7f, 1.2f);
    }

    /** One order per player until the round with it has been played. True when it went through. */
    private boolean order(Player p, List<DisEvent.Kind> kinds) {
        if (!isPlaying(p)) return false;
        UUID u = p.getUniqueId();
        if (orderedNow.contains(u) || queue.stream().anyMatch(o -> o.by().equals(u))) {
            Lang.msg(p, "dis.buy.limit");
            p.playSound(p.getLocation(), Sound.ENTITY_VILLAGER_NO, 0.8f, 1f);
            return false;
        }
        if (queue.size() >= QUEUE_MAX) {
            Lang.msg(p, "dis.buy.full");
            p.playSound(p.getLocation(), Sound.ENTITY_VILLAGER_NO, 0.8f, 1f);
            return false;
        }
        long cost = orderCost(kinds);
        if (!plugin.takeCoins(p, cost)) {
            Lang.msg(p, "dis.shop.poor", Text.fmt(cost));
            p.playSound(p.getLocation(), Sound.ENTITY_VILLAGER_NO, 0.8f, 1f);
            return false;
        }
        queue.add(new Order(kinds.get(0), u, p.getName(), new ArrayList<>(kinds.subList(1, kinds.size()))));
        saveQueue();
        Sfx.play(p, Sfx.COIN, 0.8f, 1.2f);
        for (Player o : onlinePlayers()) Lang.msg(o, kinds.size() > 1 ? "dis.buy.news.pack" : "dis.buy.news", p.getName(), names(o, kinds), queue.size());
        List<String> cs = new ArrayList<>();
        for (DisEvent.Kind k : kinds) cs.add(Lang.t(Lang.Language.CS, k.key()));
        plugin.discord().gameLog("🌪️ **Katastrofy**: " + p.getName() + " objednal " + String.join(" + ", cs));
        return true;
    }

    /** The disasters of this round by name. */
    private String kindNames(Lang.Language l) {
        StringBuilder b = new StringBuilder(Lang.t(l, kind.key()));
        for (DisEvent.Kind k : extra) b.append(" + ").append(Lang.t(l, k.key()));
        return b.toString();
    }

    /** The big line of a title: a name, or how many at once when the names wouldn't fit. */
    private String kindTitle(Player p) {
        return extra.size() >= 2 ? Lang.t(p, "dis.pack.title", extra.size() + 1) : kindNames(Lang.of(p));
    }

    private void saveQueue() {
        List<String> lines = new ArrayList<>();
        for (Order o : queue) lines.add(o.kind().name() + "|" + o.by() + "|" + o.name() + "|" + String.join(",", o.more().stream().map(Enum::name).toList()));
        store.queue(lines);
    }

    // ---------------------------------------------------------------- Arena

    @Override public int id() { return id; }
    @Override public boolean inQueue(Player p) { return false; }
    @Override public boolean isPlaying(Player p) { return players.contains(p.getUniqueId()); }
    @Override public int playingCount() { return players.size(); }
    @Override public int waiting() { return 0; }
    @Override public boolean open() { return players.size() < MAX; }
    @Override public boolean joinsLate() { return players.size() < MAX; }
    @Override public int capacity() { return MAX; }
    @Override public World world() { return world; }
    @Override public String mapName() { return mapTitle(Lang.Language.CS); }
    @Override public void leaveQueue(Player p) {}

    @Override public String statusLine(Player viewer) {
        return players.isEmpty() ? Lang.t(viewer, "dis.status.idle") : Lang.t(viewer, "dis.status.running", players.size(), MAX);
    }

    @Override public String lobbyStatus(Player viewer) {
        return statusLine(viewer);
    }

    public boolean isArena(World w) {
        return w.equals(world);
    }

    @Override public void forceStart(CommandSender s) {
        if (phase == Phase.PREPARE) ticks = 1;
        else Lang.msg(s, "start.noqueue");
    }

    @Override public void forceStop(CommandSender s) {
        if (phase == Phase.RUN || phase == Phase.GRACE) endRound();
        else Lang.msg(s, "start.noqueue");
    }

    /** Admin: what comes next. */
    public void forceNext(CommandSender s, String[] args) {
        for (String a : args) {
            try {
                forcedKind = DisEvent.Kind.valueOf(a.toUpperCase());
            } catch (IllegalArgumentException ex) {
                try {
                    forcedMap = Integer.parseInt(a);
                } catch (NumberFormatException ignored) {
                    Text.msg(s, "<red>" + a + "? <gray>" + java.util.Arrays.toString(DisEvent.Kind.values()));
                    return;
                }
            }
        }
        Text.msg(s, "<gold>Katastrofy: <gray>" + forcedKind + ", mapa " + forcedMap);
    }

    @Override public void join(Player p) {
        if (isPlaying(p)) return;
        if (players.size() >= MAX) {
            Lang.msg(p, "dis.full", MAX);
            return;
        }
        if (plugin.busy(p) || !plugin.lobby().isLobby(p.getWorld())) return;
        plugin.leaveQueues(p);
        p.closeInventory();
        plugin.cosmetics().turnOff(p);
        players.add(p.getUniqueId());
        toRoom(p);
        p.showBossBar(bars.get(Lang.of(p)));
        Lang.msg(p, "dis.joined");
        if (phase == Phase.RUN || phase == Phase.GRACE) Lang.msg(p, "dis.joined.next");
        if (phase == Phase.IDLE) wake();
        plugin.lobby().refreshSidebar(p);
    }

    @Override public void leaveGame(Player p) {
        if (!remove(p)) return;
        plugin.lobby().sendToLobby(p, true);
    }

    @Override public void shutdown() {
        for (Player p : onlinePlayers()) {
            bars.values().forEach(p::hideBossBar);
            p.teleport(plugin.lobby().spawn());
        }
        players.clear();
        sleep();
    }

    private boolean remove(Player p) {
        UUID u = p.getUniqueId();
        if (!players.remove(u)) return false;
        alive.remove(u);
        bars.values().forEach(p::hideBossBar);
        p.setFireTicks(0);
        p.setFreezeTicks(0);
        p.getInventory().clear();
        if (players.isEmpty()) sleep();
        return true;
    }

    List<Player> onlinePlayers() {
        return players.stream().map(Bukkit::getPlayer).filter(Objects::nonNull).toList();
    }

    List<Player> aliveOnline() {
        return alive.stream().map(Bukkit::getPlayer).filter(Objects::nonNull).toList();
    }

    public List<String> board(Player p) {
        PlayerData d = plugin.data(p);
        List<String> l = new ArrayList<>();
        l.add(Lang.t(p, "dis.sb.h.game"));
        l.add(Lang.t(p, "dis.sb.round", round));
        l.add(Lang.t(p, "dis.sb.map", mapTitle(Lang.of(p))));
        if ((phase == Phase.RUN || phase == Phase.GRACE) && kind != null) l.add(Lang.t(p, "dis.sb.kind", Lang.t(p, kind.key()) + (extra.isEmpty() ? "" : " +" + extra.size())));
        else if (!queue.isEmpty()) l.add(Lang.t(p, "dis.sb.queue", queue.size()));
        l.add(Lang.t(p, "dis.sb.alive", alive.size(), players.size()));
        l.add(" ");
        l.add(Lang.t(p, "dis.sb.h.you"));
        l.add(Lang.t(p, alive.contains(p.getUniqueId()) ? "dis.sb.you.alive" : "dis.sb.you.watching"));
        l.add(Lang.t(p, "dis.sb.survived", d.disSurvived));
        l.add(Lang.t(p, "dis.sb.streak", d.disStreak, d.disBestStreak));
        return l;
    }

    // ---------------------------------------------------------------- awake and asleep

    /** Someone came to an empty game. */
    private void wake() {
        round = 0;
        int cMin = -CLEAR >> 4, cMax = CLEAR >> 4;
        for (int cx = cMin; cx <= cMax; cx++) for (int cz = cMin; cz <= cMax; cz++) {
            Chunk c = world.getChunkAt(cx, cz);
            c.addPluginChunkTicket(plugin);
            kept.add(c);
        }
        prepare();
        plugin.discord().gameLog("🌪️ **Katastrofy**: hra se rozběhla");
    }

    /** The last one left: nothing runs until someone comes. */
    private void sleep() {
        orderedNow.clear();
        waiting.clear();
        eventEnds.clear();
        for (DisEvent e : events) e.end();
        events.clear();
        phase = Phase.IDLE;
        kind = null;
        extra.clear();
        map = -1;
        alive.clear();
        plan = null;
        placing = null;
        removeBoards();
        for (Entity e : world.getEntities()) if (e.getScoreboardTags().contains(TAG) || e instanceof Item || e instanceof FallingBlock) e.remove();
        kept.forEach(c -> c.removePluginChunkTicket(plugin));
        kept.clear();
        plugin.discord().gameLog("💤 **Katastrofy**: nikdo nehraje, hra spí");
    }

    private int nextMap() {
        if (forcedMap >= 0 && forcedMap < mapCount()) {
            int m = forcedMap;
            forcedMap = -1;
            return m;
        }
        if (mapBag.isEmpty()) {
            for (int i = 0; i < mapCount(); i++) mapBag.add(i);
            Collections.shuffle(mapBag, rnd);
            // never the same one twice in a row
            if (mapBag.get(0) == map && mapBag.size() > 1) Collections.swap(mapBag, 0, 1);
        }
        return mapBag.remove(0);
    }

    /** The team's choice, then what players ordered, then the shuffled bag. Never the same one twice in a round. */
    private DisEvent.Kind nextKind(DisEvent.Kind not) {
        packMore = List.of();
        if (forcedKind != null) {
            DisEvent.Kind k = forcedKind;
            forcedKind = null;
            return k;
        }
        // the second one of a round doesn't take a pack or the same disaster from the queue: those wait for their own round
        if (!queue.isEmpty() && queue.get(0).kind() != not && (not == null || queue.get(0).more().isEmpty())) {
            Order o = queue.remove(0);
            saveQueue();
            if (!sentBy.contains(o.name())) sentBy.add(o.name());
            orderedNow.add(o.by());
            packMore = o.more();
            return o.kind();
        }
        return randomKind(not == null ? List.of() : List.of(not));
    }

    private DisEvent.Kind randomKind(List<DisEvent.Kind> not) {
        while (true) {
            if (kindBag.isEmpty()) {
                Collections.addAll(kindBag, DisEvent.Kind.values());
                Collections.shuffle(kindBag, rnd);
            }
            DisEvent.Kind k = kindBag.remove(0);
            if (!not.contains(k)) return k;
        }
    }

    // ---------------------------------------------------------------- the round

    private void prepare() {
        phase = Phase.PREPARE;
        ticks = PREPARE_SECONDS * 20;
        kind = null;
        extra.clear();
        for (Entity e : world.getEntities()) if (e.getScoreboardTags().contains(TAG) || e instanceof Item) e.remove();
        map = nextMap();
        plan = planOf(map);
        if (lobbyDirty) {
            lobbyDirty = false;
            removeBoards();
            room();
            for (Player p : onlinePlayers()) p.teleport(roomSpot());
        }
        placing = null;
        clearX = -CLEAR;
        built = false;
        for (Player p : onlinePlayers()) Lang.msg(p, "dis.next.map", mapTitle(Lang.of(p)), PREPARE_SECONDS);
    }

    /** A bit of the map per tick: first clearing what the last round left, then the blocks. */
    private void rebuild() {
        if (built) return;
        if (clearX <= CLEAR) {
            int done = 0;
            while (clearX <= CLEAR && done < COLUMNS_PER_TICK / (CLEAR * 2 + 1) + 1) {
                for (int z = -CLEAR; z <= CLEAR; z++) for (int y = Y - 10; y <= Y + 45; y++) {
                    Block b = world.getBlockAt(clearX, y, z);
                    if (!b.getType().isAir()) b.setType(Material.AIR, false);
                }
                clearX++;
                done++;
            }
            return;
        }
        if (placing == null) placing = plan.entrySet().iterator();
        int n = 0;
        while (placing.hasNext() && n++ < BLOCKS_PER_TICK) {
            Map.Entry<Long, BlockData> e = placing.next();
            long k = e.getKey();
            world.getBlockAt(DisMaps.x(k), DisMaps.y(k), DisMaps.z(k)).setBlockData(e.getValue(), false);
        }
        if (!placing.hasNext()) built = true;
    }

    private void startRound() {
        round++;
        phase = Phase.GRACE;
        ticks = GRACE_SECONDS * 20;
        alive.clear();
        deadThisRound.clear();
        sentBy.clear();
        extra.clear();
        plugin.weekly().game("Katastrofy");
        kind = nextKind(null);
        if (!packMore.isEmpty()) extra.addAll(packMore);
        else if (round % 5 == 0) extra.add(nextKind(kind));
        for (Player p : onlinePlayers()) {
            alive.add(p.getUniqueId());
            ready(p);
            p.teleport(mapSpot());
            p.setFallDistance(0);
            gear(p);
            PlayerData d = plugin.data(p);
            d.disGames++;
            String by = sentBy.isEmpty() ? Lang.t(p, "dis.grace", GRACE_SECONDS) : Lang.t(p, "dis.grace.by", GRACE_SECONDS, String.join(", ", sentBy));
            p.showTitle(Title.title(Text.mm("<dark_red><bold>" + kindTitle(p)), Text.mm(by),
                    Title.Times.times(Duration.ofMillis(200), Duration.ofSeconds(4), Duration.ofMillis(300))));
            Lang.msg(p, "dis.reveal", kindNames(Lang.of(p)), mapTitle(Lang.of(p)));
            if (!sentBy.isEmpty()) Lang.msg(p, "dis.buy.sent", String.join(", ", sentBy));
            p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_BELL, 1f, 1.2f);
        }
        plugin.dataStore().markDirty();
        plugin.discord().gameLog("🌪️ **Katastrofy**: kolo " + round + ", mapa " + mapTitle(Lang.Language.CS) + ", " + kindNames(Lang.Language.CS) + (sentBy.isEmpty() ? "" : ", objednal " + String.join(", ", sentBy)) + ", hráčů " + alive.size());
    }

    /** Leap for VIP, balloon for VIP+, and for anyone who bought them for this round. */
    private void gear(Player p) {
        UUID u = p.getUniqueId();
        int tier = eu.theredline.core.Vip.tier(p);
        if (tier >= 1 || boughtLeap.remove(u)) p.getInventory().setItem(0, Items.tag(Items.make(Material.FEATHER, Lang.t(p, "dis.leap"), Lang.lines(p, "dis.leap.lore")), "dis_leap"));
        if (tier >= 2 || boughtBalloon.remove(u)) p.getInventory().setItem(1, Items.tag(Items.make(Material.RED_DYE, Lang.t(p, "dis.balloon"), Lang.lines(p, "dis.balloon.lore")), "dis_balloon"));
    }

    /** What the leap and the balloon cost for one round. */
    private void shop(Player p) {
        int tier = eu.theredline.core.Vip.tier(p);
        eu.theredline.core.Menu m = eu.theredline.core.Menu.themed(eu.theredline.core.PackArt.Theme.SHOP, 3, Lang.t(p, "dis.shop.title"));
        UUID u = p.getUniqueId();
        m.set(11, Items.make(Material.FEATHER, Lang.t(p, "dis.leap"), Lang.lines(p, tier >= 1 ? "dis.shop.free" : boughtLeap.contains(u) ? "dis.shop.owned" : "dis.shop.buy", Lang.t(p, "dis.leap.lore"), LEAP_PRICE)), e -> {
            if (tier < 1 && !boughtLeap.contains(u) && pay(p, LEAP_PRICE)) boughtLeap.add(u);
            shop(p);
        });
        m.set(15, Items.make(Material.RED_DYE, Lang.t(p, "dis.balloon"), Lang.lines(p, tier >= 2 ? "dis.shop.free" : boughtBalloon.contains(u) ? "dis.shop.owned" : "dis.shop.buy", Lang.t(p, "dis.balloon.lore"), BALLOON_PRICE)), e -> {
            if (tier < 2 && !boughtBalloon.contains(u) && pay(p, BALLOON_PRICE)) boughtBalloon.add(u);
            shop(p);
        });
        m.fill(Material.BLACK_STAINED_GLASS_PANE);
        p.openInventory(m.getInventory());
    }

    private boolean pay(Player p, int price) {
        if (!plugin.takeCoins(p, price)) {
            Lang.msg(p, "dis.shop.poor", price);
            p.playSound(p.getLocation(), Sound.ENTITY_VILLAGER_NO, 0.8f, 1f);
            return false;
        }
        Lang.msg(p, "dis.shop.bought", price);
        Sfx.play(p, Sfx.COIN, 0.8f, 1.2f);
        return true;
    }

    private void ready(Player p) {
        p.setGameMode(GameMode.ADVENTURE);
        p.setAllowFlight(false);
        p.setFlying(false);
        p.getInventory().clear();
        for (var fx : p.getActivePotionEffects()) p.removePotionEffect(fx.getType());
        var max = p.getAttribute(org.bukkit.attribute.Attribute.MAX_HEALTH);
        p.setHealth(max != null ? max.getValue() : 20);
        p.setFoodLevel(18);
        p.setSaturation(0);
        p.setFireTicks(0);
        p.setFreezeTicks(0);
        p.setVelocity(new org.bukkit.util.Vector());
    }

    /** Somewhere to stand on the map: not in water, not in a tree. */
    private Location mapSpot() {
        for (int i = 0; i < 60; i++) {
            int x = rnd.nextInt(70) - 35, z = rnd.nextInt(70) - 35;
            for (int y = Y + 40; y >= Y - 2; y--) {
                Block b = world.getBlockAt(x, y, z);
                if (b.getType().isAir()) continue;
                String n = b.getType().name();
                if (b.isLiquid() || n.contains("LEAVES") || !b.getType().isSolid() || !b.getRelative(0, 1, 0).isPassable() || !b.getRelative(0, 2, 0).isPassable()) break;
                return new Location(world, x + 0.5, y + 1, z + 0.5, rnd.nextFloat() * 360, 0);
            }
        }
        return new Location(world, 0.5, Y + 40, 0.5);
    }

    private void disasterStarts() {
        phase = Phase.RUN;
        runElapsed = 0;
        runLength = kind.seconds * 20;
        for (int i = 0; i < extra.size(); i++) runLength = Math.max(runLength, (i + 1) * START_GAP + extra.get(i).seconds * 20);
        ticks = runLength;
        waiting.clear();
        waiting.addAll(extra);
        eventEnds.clear();
        startEvent(kind);
    }

    /** One disaster of the round begins now. */
    private void startEvent(DisEvent.Kind k) {
        DisEvent e = new DisEvent(this, k, world, rnd);
        e.start();
        events.add(e);
        eventEnds.put(e, runElapsed + k.seconds * 20);
        for (Player p : onlinePlayers()) {
            String name = Lang.t(p, k.key()), how = Lang.t(p, k.key() + ".how");
            p.showTitle(Title.title(Text.mm("<dark_red><bold>" + name), Text.mm(how),
                    Title.Times.times(Duration.ofMillis(100), Duration.ofSeconds(4), Duration.ofMillis(400))));
            Lang.msg(p, "dis.starts", name, how);
            leapReady.remove(p.getUniqueId());
            p.playSound(p.getLocation(), Sound.ENTITY_ENDER_DRAGON_GROWL, 0.7f, 0.7f);
        }
    }

    /** The next disaster when its turn comes, and the end of those whose time is up. */
    private void runEvents() {
        runElapsed++;
        if (!waiting.isEmpty() && runElapsed % START_GAP == 0) startEvent(waiting.remove(0));
        for (DisEvent e : new ArrayList<>(events)) {
            Integer end = eventEnds.get(e);
            if (end != null && runElapsed >= end) {
                e.end();
                events.remove(e);
                eventEnds.remove(e);
            } else e.tick();
        }
    }

    private void toRoom(Player p) {
        ready(p);
        p.setFoodLevel(20);
        p.teleport(roomSpot());
        p.setFallDistance(0);
        p.getInventory().setItem(8, Items.tag(Items.make(Material.BARRIER, Lang.t(p, "item.tolobby.name")), "dis_leave"));
        p.getInventory().setItem(4, Items.tag(Items.make(Material.EMERALD, Lang.t(p, "dis.shop.item"), Lang.lines(p, "dis.shop.item.lore")), "dis_shop"));
    }

    /** Dead: up to the viewing room, to watch. */
    void eliminate(Player p) {
        if (!alive.remove(p.getUniqueId())) return;
        deadThisRound.add(p.getName());
        PlayerData d = plugin.data(p);
        d.disStreak = 0;
        plugin.dataStore().markDirty();
        toRoom(p);
        p.showTitle(Title.title(Text.mm(Lang.t(p, "dis.dead.title")), Text.mm(Lang.t(p, "dis.dead.sub")), Title.Times.times(Duration.ZERO, Duration.ofSeconds(2), Duration.ofMillis(400))));
        p.playSound(p.getLocation(), Sound.ENTITY_PLAYER_DEATH, 0.8f, 1f);
        for (Player o : onlinePlayers()) Lang.msg(o, "dis.dead.msg", p.getName(), alive.size());
    }

    private void endRound() {
        orderedNow.clear();
        waiting.clear();
        eventEnds.clear();
        for (DisEvent e : events) e.end();
        events.clear();
        phase = Phase.RESULT;
        ticks = RESULT_SECONDS * 20;
        List<Player> survivors = aliveOnline();
        List<String> names = survivors.stream().map(Player::getName).toList();
        for (Player p : survivors) {
            PlayerData d = plugin.data(p);
            d.disSurvived++;
            d.disStreak++;
            d.disBestStreak = Math.max(d.disBestStreak, d.disStreak);
            plugin.reward(p, "dis-survive", 25, 40 + 5L * Math.min(d.disStreak, 10), 8, Lang.t(p, "dis.reason"));
            Sfx.play(p, Sfx.LEVELUP, 0.8f, 1.2f);
            Lang.msg(p, "dis.survived.sub", d.disStreak);
            toRoom(p);
        }
        plugin.dataStore().markDirty();
        alive.clear();
        lastSurvivors.clear();
        lastSurvivors.addAll(names);
        // everyone is up in the lobby now, and sees who made it
        String shown = String.join(", ", names.size() > 6 ? names.subList(0, 6) : names);
        for (Player o : onlinePlayers()) {
            if (names.isEmpty()) Lang.msg(o, "dis.result.none");
            else Lang.msg(o, "dis.result", names.size(), String.join(", ", names.size() > 12 ? names.subList(0, 12) : names));
            o.showTitle(Title.title(Text.mm(names.isEmpty() ? Lang.t(o, "dis.result.none") : Lang.t(o, "dis.result.title", names.size())), Text.mm("<gray>" + shown),
                    Title.Times.times(Duration.ofMillis(200), Duration.ofSeconds(5), Duration.ofMillis(500))));
        }
        showBoards();
    }

    private void tick() {
        if (phase == Phase.IDLE) return;
        // nobody may stay below the map, or stuck anywhere
        boolean balloonTick = Bukkit.getCurrentTick() % 5 == 0;
        for (Player p : aliveOnline()) {
            if (p.getLocation().getY() < Y - 15) {
                eliminate(p);
                continue;
            }
            // the balloon in your hand: you jump higher and fall slowly
            if (balloonTick && "dis_balloon".equals(Items.tag(p.getInventory().getItemInMainHand()))) {
                p.addPotionEffect(new org.bukkit.potion.PotionEffect(org.bukkit.potion.PotionEffectType.SLOW_FALLING, 12, 0, false, false));
                p.addPotionEffect(new org.bukkit.potion.PotionEffect(org.bukkit.potion.PotionEffectType.JUMP_BOOST, 12, 2, false, false));
                world.spawnParticle(org.bukkit.Particle.DUST, p.getLocation().add(0, 2.6, 0), 3, 0.15, 0.2, 0.15, 0, new org.bukkit.Particle.DustOptions(org.bukkit.Color.RED, 1.6f));
            }
        }
        switch (phase) {
            case PREPARE -> {
                rebuild();
                if (--ticks <= 0 && built) startRound();
                else if (ticks < 0) ticks = 0;
                if (ticks % 20 == 0) showBars(Lang.Language.values(), "dis.bar.prepare", 1f - ticks / (float) (PREPARE_SECONDS * 20), ticks / 20);
            }
            case GRACE -> {
                if (--ticks <= 0) disasterStarts();
                else if (ticks % 20 == 0) {
                    showBars(Lang.Language.values(), "dis.bar.grace", ticks / (float) (GRACE_SECONDS * 20), ticks / 20);
                    for (Player p : onlinePlayers()) p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_HAT, 0.8f, 1.4f);
                }
            }
            case RUN -> {
                runEvents();
                ticks--;
                if (ticks % 20 == 0) showBars(Lang.Language.values(), "dis.bar.run", Math.max(0f, Math.min(1f, ticks / (float) runLength)), ticks / 20);
                if (ticks <= 0 || alive.isEmpty()) endRound();
            }
            case RESULT -> {
                if (--ticks <= 0) prepare();
                else if (ticks % 20 == 0) showBars(Lang.Language.values(), "dis.bar.result", ticks / (float) (RESULT_SECONDS * 20), ticks / 20);
            }
            default -> {}
        }
        if (phase != Phase.IDLE && Bukkit.getCurrentTick() % 20 == 0) {
            showBoards();
            for (Player p : onlinePlayers()) plugin.lobby().refreshSidebar(p);
        }
    }

    private void showBars(Lang.Language[] langs, String key, float progress, int seconds) {
        float clamped = Math.max(0f, Math.min(1f, progress));
        for (Lang.Language l : langs) {
            BossBar b = bars.get(l);
            b.progress(clamped);
            b.name(Text.mm(Lang.t(l, key, seconds, alive.size(), kind == null ? "" : Lang.t(l, kind.key()))));
        }
    }

    // ---------------------------------------------------------------- the rules

    private boolean mine(Entity e) {
        return world != null && e.getWorld().equals(world);
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onDamage(EntityDamageEvent e) {
        if (!mine(e.getEntity())) return;
        if (!(e.getEntity() instanceof Player p)) {
            // mobs can be hit by players, and nothing hurts them otherwise
            if (e instanceof EntityDamageByEntityEvent be && be.getDamager() instanceof Player a && alive.contains(a.getUniqueId())) return;
            if (e.getEntity() instanceof Mob) e.setCancelled(true);
            return;
        }
        // no fighting each other, and in the viewing room nothing can happen to anyone
        if (!alive.contains(p.getUniqueId()) || phase != Phase.RUN) {
            e.setCancelled(true);
            return;
        }
        if (e instanceof EntityDamageByEntityEvent be && be.getDamager() instanceof Player) {
            e.setCancelled(true);
            return;
        }
        e.setCancelled(false);
        if (e.getFinalDamage() >= p.getHealth() + p.getAbsorptionAmount()) {
            e.setCancelled(true);
            eliminate(p);
        }
    }

    /** You keep the health you have until the next round. */
    @EventHandler
    public void onRegen(EntityRegainHealthEvent e) {
        if (mine(e.getEntity()) && e.getEntity() instanceof Player) e.setCancelled(true);
    }

    /** Monsters only care about those still alive. */
    @EventHandler
    public void onTarget(EntityTargetEvent e) {
        if (mine(e.getEntity()) && e.getTarget() instanceof Player p && !alive.contains(p.getUniqueId())) e.setCancelled(true);
    }

    /** Falling things never become blocks: they do what they are for. */
    @EventHandler
    public void onLand(EntityChangeBlockEvent e) {
        if (!mine(e.getEntity()) || !(e.getEntity() instanceof FallingBlock fb)) return;
        e.setCancelled(true);
        boolean done = false;
        for (DisEvent d : events) if (d.landed(fb)) { done = true; break; }
        if (!done) fb.remove();
    }

    @EventHandler
    public void onItemSpawn(ItemSpawnEvent e) {
        if (mine(e.getEntity())) e.setCancelled(true);
    }

    @EventHandler
    public void onBreak(BlockBreakEvent e) {
        if (mine(e.getPlayer()) && e.getPlayer().getGameMode() != GameMode.CREATIVE) e.setCancelled(true);
    }

    @EventHandler
    public void onPlace(BlockPlaceEvent e) {
        if (mine(e.getPlayer()) && e.getPlayer().getGameMode() != GameMode.CREATIVE) e.setCancelled(true);
    }

    @EventHandler
    public void onDrop(PlayerDropItemEvent e) {
        if (mine(e.getPlayer())) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onPickup(EntityPickupItemEvent e) {
        if (mine(e.getEntity())) e.setCancelled(true);
    }

    @EventHandler
    public void onHunger(FoodLevelChangeEvent e) {
        if (mine(e.getEntity())) e.setCancelled(true);
    }

    @EventHandler
    public void onInteract(PlayerInteractEvent e) {
        if (!mine(e.getPlayer()) || !isPlaying(e.getPlayer())) return;
        String tag = Items.tag(e.getItem());
        if (tag == null || !e.getAction().isRightClick()) return;
        Player p = e.getPlayer();
        switch (tag) {
            case "dis_leave" -> {
                e.setCancelled(true);
                leaveGame(p);
            }
            case "dis_shop" -> {
                e.setCancelled(true);
                shop(p);
            }
            case "dis_leap" -> {
                e.setCancelled(true);
                if (!alive.contains(p.getUniqueId())) return;
                long now = System.currentTimeMillis();
                long ready = leapReady.getOrDefault(p.getUniqueId(), 0L);
                if (now < ready) {
                    p.sendActionBar(Text.mm(Lang.t(p, "dis.leap.wait", (ready - now) / 1000 + 1)));
                    return;
                }
                leapReady.put(p.getUniqueId(), now + LEAP_COOLDOWN_MS);
                Location look = p.getLocation();
                look.setPitch(0);
                p.setVelocity(look.getDirection().multiply(1.4).setY(0.75));
                p.playSound(p.getLocation(), Sound.ENTITY_ENDER_DRAGON_FLAP, 0.7f, 1.5f);
            }
            default -> {}
        }
    }

    /** The NPC in the waiting room. */
    @EventHandler(priority = org.bukkit.event.EventPriority.HIGHEST)
    public void onOrderNpc(org.bukkit.event.player.PlayerInteractEntityEvent e) {
        if (orderNpc == null || e.getHand() != org.bukkit.inventory.EquipmentSlot.HAND || !e.getRightClicked().equals(orderNpc)) return;
        e.setCancelled(true);
        if (!isPlaying(e.getPlayer())) return;
        e.getPlayer().playSound(e.getPlayer().getLocation(), Sound.ENTITY_VILLAGER_TRADE, 0.5f, 1.3f);
        orderMenu(e.getPlayer());
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        picking.remove(e.getPlayer().getUniqueId());
        boughtLeap.remove(e.getPlayer().getUniqueId());
        boughtBalloon.remove(e.getPlayer().getUniqueId());
        remove(e.getPlayer());
    }

    /** Taken out some other way (a staff teleport, /lobby...): they are no longer in the game. */
    @EventHandler
    public void onWorld(PlayerChangedWorldEvent e) {
        if (e.getFrom().equals(world) && !e.getPlayer().getWorld().equals(world)) remove(e.getPlayer());
    }
}
