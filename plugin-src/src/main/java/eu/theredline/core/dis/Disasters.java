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
 * everyone is dropped on it, and whoever dies watches the rest from the terrace of the lobby beside the map.
 */
public final class Disasters implements Arena {
    public static final int MAX = 32;
    public static final String WORLD = "dis_world";
    static final String TAG = "dis_thing";
    private static final int Y = DisMaps.Y, CLEAR = 50;
    private static final int PREPARE_SECONDS = 15, RESULT_SECONDS = 10, GRACE_SECONDS = 28, WARN_SECONDS = 9, COLUMNS_PER_TICK = 450, BLOCKS_PER_TICK = 12000;

    private enum Phase { IDLE, PREPARE, GRACE, RUN, RESULT }

    /** The last seconds of a round are a fight: the survivors may hit each other. */
    private static final int PVP_SECONDS = 15;
    private boolean pvp;

    private final RedlineCore plugin;
    private final int id;
    private final Random rnd = new Random();
    private World world;
    private Phase phase = Phase.IDLE;
    private final Set<UUID> players = new LinkedHashSet<>(), alive = new LinkedHashSet<>();
    private int ticks, round;
    private int map = -1;
    private final List<Integer> mapBag = new ArrayList<>();
    private final List<DisEvent.Kind> kindBag = new ArrayList<>(), oddBag = new ArrayList<>();
    private DisEvent.Kind forcedKind;
    private int forcedMap = -1;
    private final List<DisEvent> events = new ArrayList<>();
    private DisEvent.Kind kind;
    /** What runs together with {@code kind}: the second one of every third round, or the rest of an ordered pack. */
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
    /** Counts the maps prepared, so that one finished late doesn't land in another round. */
    private int preparing;
    /** The chunks of the map and the lobby being loaded after the first one came. */
    private java.util.concurrent.CompletableFuture<?> ground = java.util.concurrent.CompletableFuture.completedFuture(null);
    private final Map<Lang.Language, BossBar> bars = new EnumMap<>(Lang.Language.class);
    private final Map<Lang.Language, TextDisplay> boards = new EnumMap<>(Lang.Language.class), scores = new EnumMap<>(Lang.Language.class);
    private final List<String> lastSurvivors = new ArrayList<>();
    private final DisPerks perks;
    private final DisLoot loot;
    private final DisBoards hall;
    /** Where one can walk on this map; worked out beside the main thread while the map is being built. */
    private volatile DisNav nav;
    /** The disaster of this round is known to everybody (before that only to whoever has the skill for it). */
    private boolean revealed;
    /** Who lost any health this round. */
    private final Set<UUID> touched = new java.util.HashSet<>();
    private final Map<UUID, Long> leapReady = new java.util.HashMap<>(), hookReady = new java.util.HashMap<>();
    private static final long LEAP_COOLDOWN_MS = 6000, HOOK_COOLDOWN_MS = 9000;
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
    private static final Set<String> CHEAP = Set.of("BLIZZARD", "SANDSTORM", "GEYSERS", "VIRUS"),
            DEAR = Set.of("VOLCANO", "METEORS", "TSUNAMI", "WITHER", "BLACKHOLE", "LASER", "RADIATION", "TORNADO", "UFO", "WARDEN", "COMET", "LASERWALL", "STAMPEDE", "TIMEBOMB");

    public Disasters(RedlineCore plugin, int id) {
        this.plugin = plugin;
        this.id = id;
        this.store = new DisStore(plugin);
        this.perks = new DisPerks(plugin, this);
        this.loot = new DisLoot(plugin, this);
        this.hall = new DisBoards(plugin, this);
        for (String line : store.queue()) {
            String[] a = line.split("\\|", 4);
            try {
                List<DisEvent.Kind> more = new ArrayList<>();
                if (a.length > 3) for (String k : a[3].split(",")) if (k.length() > 1) more.add(DisEvent.Kind.of(k));
                queue.add(new Order(DisEvent.Kind.of(a[0]), UUID.fromString(a[1]), a[2], more));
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
        // hits between players reach the game (it decides: a shove before the fighting, real hits in the last seconds)
        world.setGameRule(GameRules.PVP, true);
        world.setStorm(false);
        // the old lobby, a stadium hanging over the map, may still stand in the saved world
        for (int x = -45; x <= 45; x++) for (int z = -45; z <= 45; z++) for (int y = Y + 51; y <= Y + 95; y++) {
            Block b = world.getBlockAt(x, y, z);
            if (!b.getType().isAir()) b.setType(Material.AIR, false);
        }
        room();
        Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 1L, 1L);
    }

    // ---------------------------------------------------------------- the viewing room

    private World roomTarget;
    private final Map<String, BlockData> roomBlocks = new java.util.HashMap<>();

    private void rp(int x, int y, int z, String s) {
        roomTarget.getBlockAt(x, y, z).setBlockData(roomBlocks.computeIfAbsent(s, k -> Bukkit.createBlockData("minecraft:" + k)), false);
    }

    /** The lobby on its own island beside the map (DisLobby). Only ever built, nothing touches it. */
    private void room() {
        room(world);
    }

    /** The team's lobby when they built one, else ours. */
    private void room(World target) {
        roomTarget = target;
        for (int x = -DisStore.LOBBY_R; x <= DisStore.LOBBY_R; x++) for (int z = DisStore.LOBBY_Z - DisStore.LOBBY_R; z <= DisStore.LOBBY_Z + DisStore.LOBBY_R; z++) for (int y = DisStore.LOBBY_Y0; y <= DisStore.LOBBY_Y1; y++) {
            Block b = target.getBlockAt(x, y, z);
            if (!b.getType().isAir()) b.setType(Material.AIR, false);
        }
        target.setSpawnLocation(new Location(target, 0.5, DisLobby.G + 1, SPAWN_Z, 180, 22));
        if (store.has(DisStore.LOBBY)) {
            DisStore.paste(target, store.plan(DisStore.LOBBY));
            return;
        }
        DisLobby.build(this::rp);
        roomBlocks.clear();
    }

    /** The lowest row of the stand, right at its edge: the whole map lies below. */
    private static final double SPAWN_Z = DisLobby.frontZ(0) + 0.5;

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

    /** The blocks of map number n: what the team saved; null = it is built by code (DisMaps.build). */
    private Map<Long, BlockData> planOf(int n) {
        if (n < DisMaps.COUNT) {
            customMap = null;
            return store.has(String.valueOf(n)) ? store.plan(String.valueOf(n)) : null;
        }
        List<String> live = store.liveIds();
        if (n - DisMaps.COUNT >= live.size()) {
            map = 0;
            return planOf(0);
        }
        customMap = live.get(n - DisMaps.COUNT);
        return store.plan(customMap);
    }

    private Location roomSpot() {
        double[] own = store.has(DisStore.LOBBY) ? store.spot("spawn") : null;
        if (own != null) {
            Location at = new Location(world, own[0], own[1], own[2], (float) own[3], 0);
            for (int i = 0; i < 6; i++) {
                Location near = at.clone().add(rnd.nextDouble() * 4 - 2, 0, rnd.nextDouble() * 4 - 2);
                if (near.getBlock().isPassable() && near.clone().add(0, 1, 0).getBlock().isPassable() && !near.clone().add(0, -1, 0).getBlock().isPassable()) return near;
            }
            return at;
        }
        if (store.has(DisStore.LOBBY)) return world.getSpawnLocation().add(0.5, 0, 0.5);
        // in the front row, where nobody stands yet; near the middle first
        List<Integer> row = new ArrayList<>();
        for (int x = -DisLobby.FRONT_X; x <= DisLobby.FRONT_X; x++) row.add(x);
        Collections.shuffle(row, rnd);
        row.sort(java.util.Comparator.comparingInt(x -> Math.abs(x) / 5));
        List<Player> here = new ArrayList<>(world.getPlayers());
        here.removeIf(p -> p.getLocation().getZ() < DisLobby.CZ - DisLobby.R);
        int at = row.get(0);
        for (int x : row) {
            double z = DisLobby.frontZ(x) + 0.5;
            if (here.stream().anyMatch(p -> Math.hypot(p.getLocation().getX() - x - 0.5, p.getLocation().getZ() - z) < 0.9)) continue;
            at = x;
            break;
        }
        return new Location(world, at + 0.5, DisLobby.G + 1, DisLobby.frontZ(at) + 0.5, (float) (180 - Math.toDegrees(Math.atan2(at, 64))), 22);
    }

    /** Ours has boards, signs and the podium of its own (DisBoards); in a lobby the team built two boards hang where they put them. */
    private void showBoards() {
        // in a chunk still being read whatever is put there doesn't count as there yet, and would be put there twice
        if (!ground.isDone()) return;
        if (!store.has(DisStore.LOBBY)) {
            hall.show();
            return;
        }
        for (Lang.Language l : Lang.Language.values()) {
            TextDisplay d = boards.get(l);
            if (d == null || !d.isValid()) {
                double[] infoAt = store.spot("info");
                d = world.spawn(infoAt != null ? new Location(world, infoAt[0], infoAt[1], infoAt[2]) : new Location(world, 0.5, DisLobby.T + 8.9, 78.5), TextDisplay.class, t -> {
                    t.setBillboard(org.bukkit.entity.Display.Billboard.VERTICAL);
                    t.setTransformation(new org.bukkit.util.Transformation(new org.joml.Vector3f(), new org.joml.AxisAngle4f(), new org.joml.Vector3f(1.6f, 1.6f, 1.6f), new org.joml.AxisAngle4f()));
                    t.setPersistent(false);
                    t.setVisibleByDefault(false);
                    t.setDefaultBackground(true);
                    t.addScoreboardTag("dis_board");
                });
                boards.put(l, d);
            }
            String kinds = kind == null ? Lang.t(l, "dis.board.none") : revealed ? kindNames(l) : "<gray>???";
            d.text(Text.mm(Lang.t(l, "dis.board", mapTitle(l), phase == Phase.RUN || phase == Phase.GRACE ? kinds : Lang.t(l, "dis.board.none"), alive.size(), players.size(), round)));
            TextDisplay s = scores.get(l);
            if (s == null || !s.isValid()) {
                double[] scoreAt = store.spot("board");
                s = world.spawn(scoreAt != null ? new Location(world, scoreAt[0], scoreAt[1], scoreAt[2]) : new Location(world, 0.5, DisLobby.T + 1.6, 89.9, 180, 0), TextDisplay.class, t -> {
                    t.setBillboard(scoreAt != null ? org.bukkit.entity.Display.Billboard.VERTICAL : org.bukkit.entity.Display.Billboard.FIXED);
                    t.setPersistent(false);
                    t.setVisibleByDefault(false);
                    t.setBackgroundColor(org.bukkit.Color.fromARGB(0, 0, 0, 0));
                    t.setLineWidth(300);
                    t.setTransformation(new org.bukkit.util.Transformation(new org.joml.Vector3f(), new org.joml.AxisAngle4f(), scoreAt != null ? new org.joml.Vector3f(2f, 2f, 2f) : new org.joml.Vector3f(1.15f, 1.15f, 1.15f), new org.joml.AxisAngle4f()));
                    t.addScoreboardTag("dis_board");
                });
                scores.put(l, s);
            }
            s.text(Text.mm(scoreText(l)));
            for (Player p : onlinePlayers()) {
                if (Lang.of(p) == l) { p.showEntity(plugin, d); p.showEntity(plugin, s); }
                else { p.hideEntity(plugin, d); p.hideEntity(plugin, s); }
            }
        }
    }

    // ---------------------------------------------------------------- what the boards ask for

    int round() { return round; }
    int playing() { return players.size(); }
    /** Until the disaster comes or is over; between two rounds until the next one starts. */
    int secondsLeft() { return Math.max(0, ticks / 20) + (phase == Phase.RESULT ? PREPARE_SECONDS : 0); }
    boolean roundRuns() { return phase == Phase.RUN || phase == Phase.GRACE; }
    boolean raging() { return phase == Phase.RUN; }
    List<String> lastSurvivors() { return lastSurvivors; }
    String mapName(Lang.Language l) { return mapTitle(l); }

    /** The disasters of this round, one each; unknown ones are question marks. */
    List<String> nowKinds(Lang.Language l) {
        if (!roundRuns() || kind == null) return List.of();
        if (!revealed) return List.of("???");
        List<String> names = new ArrayList<>();
        for (DisEvent.Kind k : kindsNow()) names.add(Lang.t(l, k.key()));
        return names;
    }

    /** What somebody ordered for the next round; null = it will be drawn. */
    String ordered(Lang.Language l) {
        return queue.isEmpty() ? null : Lang.t(l, queue.get(0).kind().key()) + (queue.get(0).more().isEmpty() ? "" : " +" + queue.get(0).more().size());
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
        for (int i = 0; i < Math.min(5, top.size()); i++) b.append("<gold>").append(i + 1).append(". <aqua>[").append(perks.level(top.get(i))).append("] <white>").append(eu.theredline.core.Disguise.shown(top.get(i))).append(" <yellow>").append(plugin.data(top.get(i)).disBestStreak).append("\n");
        return b.toString();
    }

    private void removeBoards() {
        boards.values().forEach(Entity::remove);
        boards.clear();
        scores.values().forEach(Entity::remove);
        scores.clear();
        hall.clear();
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
        eu.theredline.core.Menu m = eu.theredline.core.Menu.paint(p, eu.theredline.core.PackArt.Theme.SHOP, 6, Lang.t(p, "dis.buy.title"));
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
        queue.add(new Order(kinds.get(0), u, eu.theredline.core.Disguise.shown(p), new ArrayList<>(kinds.subList(1, kinds.size()))));
        saveQueue();
        Sfx.play(p, Sfx.COIN, 0.8f, 1.2f);
        for (Player o : onlinePlayers()) Lang.msg(o, kinds.size() > 1 ? "dis.buy.news.pack" : "dis.buy.news", eu.theredline.core.Disguise.shown(p), names(o, kinds), queue.size());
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
        perks.greet(p);
        if (!store.has(DisStore.LOBBY)) Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (isPlaying(p) && !alive.contains(p.getUniqueId())) p.sendActionBar(Text.mm(Lang.t(p, "dis.hall.hint")));
        }, 50L);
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
            perks.leave(p);
            p.teleport(plugin.lobby().spawn());
        }
        players.clear();
        sleep();
    }

    private boolean remove(Player p) {
        UUID u = p.getUniqueId();
        if (!players.remove(u)) return false;
        // walking out of a disaster is no survival: the row of survived rounds (and its bonus) ends like with a death
        if (alive.remove(u) && phase == Phase.RUN) {
            plugin.data(p).disStreak = 0;
            plugin.dataStore().markDirty();
        }
        bars.values().forEach(p::hideBossBar);
        perks.leave(p);
        perks.quit(u);
        p.setGlowing(false);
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

    /** The small text on the head of the board: the map. */
    public String place(Player p) {
        return mapTitle(Lang.of(p));
    }

    public List<String> board(Player p) {
        PlayerData d = plugin.data(p);
        List<String> l = new ArrayList<>();
        l.add(Lang.t(p, "dis.sb.round", round));
        if ((phase == Phase.RUN || phase == Phase.GRACE) && kind != null) l.add(Lang.t(p, "dis.sb.kind", knows(p) ? Lang.t(p, kind.key()) + (extra.isEmpty() ? "" : " +" + extra.size()) : "???"));
        else if (!queue.isEmpty()) l.add(Lang.t(p, "dis.sb.queue", queue.size()));
        l.add(Lang.t(p, "dis.sb.alive", alive.size(), players.size()));
        l.add(Lang.t(p, "dis.sb.h.you"));
        l.add(Lang.t(p, alive.contains(p.getUniqueId()) ? "dis.sb.you.alive" : "dis.sb.you.watching"));
        l.add(Lang.t(p, "dis.sb.level", perks.bar(p)));
        l.add(Lang.t(p, "dis.sb.survived", d.disSurvived));
        l.add(Lang.t(p, "dis.sb.streak", d.disStreak, d.disBestStreak));
        return l;
    }

    // ---------------------------------------------------------------- awake and asleep

    /** Someone came to an empty game. */
    private void wake() {
        round = 0;
        prepare();
        int cMin = -CLEAR >> 4, cMax = CLEAR >> 4;
        int lobbyMax = DisStore.LOBBY_Z + DisStore.LOBBY_R >> 4;
        // read beside the main thread (the server used to stand still for a second here); the building waits for them
        ground = eu.theredline.core.Worlds.holdAll(plugin, world, cMin, cMax, cMin, lobbyMax, () -> phase != Phase.IDLE);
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
        nav = null;
        placing = null;
        loot.clear();
        removeBoards();
        for (Entity e : world.getEntities()) if (e.getScoreboardTags().contains(TAG) || e instanceof Item || e instanceof FallingBlock) e.remove();
        world.removePluginChunkTickets(plugin);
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
        // every third time or so something nature has nothing to do with
        if (not.isEmpty() && rnd.nextInt(3) == 0) {
            if (oddBag.isEmpty()) {
                oddBag.addAll(List.of(DisEvent.Kind.values()));
                oddBag.removeAll(DisEvent.Kind.NATURE);
                Collections.shuffle(oddBag, rnd);
            }
            return oddBag.remove(0);
        }
        // two at once only when they can be survived together; what doesn't fit now waits in the bag
        for (int i = 0; i < kindBag.size(); i++) if (fits(kindBag.get(i), not)) return kindBag.remove(i);
        List<DisEvent.Kind> fresh = new ArrayList<>(DisEvent.Kind.NATURE);
        Collections.shuffle(fresh, rnd);
        kindBag.addAll(fresh);
        for (int i = 0; i < kindBag.size(); i++) if (fits(kindBag.get(i), not)) return kindBag.remove(i);
        return kindBag.remove(0);
    }

    private static boolean fits(DisEvent.Kind k, List<DisEvent.Kind> with) {
        for (DisEvent.Kind o : with) if (k.clashes(o)) return false;
        return true;
    }

    // ---------------------------------------------------------------- the round

    private void prepare() {
        phase = Phase.PREPARE;
        ticks = PREPARE_SECONDS * 20;
        kind = null;
        extra.clear();
        for (Entity e : world.getEntities()) if (e.getScoreboardTags().contains(TAG) || e instanceof Item || e instanceof FallingBlock) e.remove();
        loot.clear();
        map = nextMap();
        plan = null;
        nav = null;
        // worked out beside the main thread (a third of a second and more); the old map is being cleared meanwhile
        Map<Long, BlockData> saved = planOf(map);
        int number = map, turn = ++preparing;
        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
            Map<Long, BlockData> blocks = saved;
            DisNav n = null;
            try {
                if (blocks == null) blocks = DisMaps.build(number);
                n = new DisNav(blocks);
            } catch (RuntimeException ex) {
                plugin.getLogger().log(java.util.logging.Level.WARNING, "Katastrofy map " + number + " could not be prepared aside", ex);
            }
            Map<Long, BlockData> done = blocks;
            DisNav walk = n;
            if (plugin.isEnabled()) Bukkit.getScheduler().runTask(plugin, () -> {
                if (preparing != turn || phase != Phase.PREPARE) return;
                plan = done != null ? done : DisMaps.build(number);
                nav = walk;
            });
        });
        if (lobbyDirty) {
            lobbyDirty = false;
            removeBoards();
            room();
            for (Player p : onlinePlayers()) p.teleport(roomSpot());
        }
        placing = null;
        clearX = -CLEAR;
        drained = 0;
        built = false;
        for (Player p : onlinePlayers()) Lang.msg(p, "dis.next.map", mapTitle(Lang.of(p)), PREPARE_SECONDS);
    }

    /** What is emptied for every round: the map with everything a disaster can reach. Water and lava stay inside it. */
    static boolean onMap(int x, int y, int z) {
        return Math.abs(x) <= CLEAR && Math.abs(z) <= CLEAR && y >= Y - 10 && y <= Y + 45;
    }

    /** The chunks round the map, a side of the square they make, and the next one to be drained. */
    private static final int DRAIN = 8;
    private int drained;

    /**
     * Water and lava that ran over the edge of the island fell down to the bottom of the world, far below what is cleared
     * for a round, and hung there for ever. Every chunk is gone through from the bottom to the top, its empty parts skipped.
     */
    private void drain(int cx, int cz) {
        org.bukkit.ChunkSnapshot s = world.getChunkAt(cx, cz).getChunkSnapshot(false, false, false);
        int min = world.getMinHeight(), parts = world.getMaxHeight() - min >> 4;
        for (int part = 0; part < parts; part++) {
            if (s.isSectionEmpty(part)) continue;
            for (int i = 0; i < 4096; i++) {
                int lx = i & 15, lz = i >> 4 & 15, y = min + part * 16 + (i >> 8), x = cx * 16 + lx, z = cz * 16 + lz;
                // (the map itself is emptied whole, the lobby keeps its pond)
                if (onMap(x, y, z) || Math.abs(x) <= DisStore.LOBBY_R && z >= DisStore.LOBBY_Z - DisStore.LOBBY_R && y >= DisStore.LOBBY_Y0) continue;
                Material m = s.getBlockType(lx, y, lz);
                if (m == Material.WATER || m == Material.LAVA) world.getBlockAt(x, y, z).setType(Material.AIR, false);
            }
        }
    }

    /** A bit of the map per tick: first clearing what the last round left, then the blocks. */
    private void rebuild() {
        if (built || !ground.isDone()) return;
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
        if (drained < DRAIN * DRAIN) {
            for (int n = 0; n < 4 && drained < DRAIN * DRAIN; n++, drained++) drain(drained % DRAIN - DRAIN / 2, drained / DRAIN - DRAIN / 2);
            return;
        }
        if (plan == null) return;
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
        if (nav == null) nav = new DisNav(plan);
        touched.clear();
        revealed = false;
        phase = Phase.GRACE;
        ticks = GRACE_SECONDS * 20;
        alive.clear();
        deadThisRound.clear();
        sentBy.clear();
        extra.clear();
        plugin.weekly().game("Katastrofy");
        kind = nextKind(null);
        if (!packMore.isEmpty()) extra.addAll(packMore);
        else if (round % 3 == 0) extra.add(nextKind(kind));
        // ordered ones are no secret, everyone read about the order
        revealed = !sentBy.isEmpty();
        for (Player p : onlinePlayers()) {
            alive.add(p.getUniqueId());
            perks.enter(p);
            ready(p);
            p.teleport(mapSpot());
            p.setFallDistance(0);
            perks.equip(p);
            perks.played(p);
            PlayerData d = plugin.data(p);
            d.disGames++;
            String by = sentBy.isEmpty() ? Lang.t(p, "dis.grace", GRACE_SECONDS) : Lang.t(p, "dis.grace.by", GRACE_SECONDS, String.join(", ", sentBy));
            boolean knows = knows(p);
            p.showTitle(Title.title(Text.mm(knows ? "<dark_red><bold>" + kindTitle(p) : "<gold><bold>" + mapTitle(Lang.of(p))), Text.mm(by),
                    Title.Times.times(Duration.ofMillis(200), Duration.ofSeconds(4), Duration.ofMillis(300))));
            if (knows) Lang.msg(p, revealed ? "dis.reveal" : "dis.reveal.meteo", kindNames(Lang.of(p)), mapTitle(Lang.of(p)));
            else Lang.msg(p, "dis.unknown", mapTitle(Lang.of(p)));
            if (!sentBy.isEmpty()) Lang.msg(p, "dis.buy.sent", String.join(", ", sentBy));
            p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_BELL, 1f, 1.2f);
        }
        loot.start(world, nav);
        plugin.dataStore().markDirty();
        plugin.discord().gameLog("🌪️ **Katastrofy**: kolo " + round + ", mapa " + mapTitle(Lang.Language.CS) + ", " + kindNames(Lang.Language.CS) + (sentBy.isEmpty() ? "" : ", objednal " + String.join(", ", sentBy)) + ", hráčů " + alive.size());
    }

    private void ready(Player p) {
        p.setGameMode(GameMode.ADVENTURE);
        p.setAllowFlight(false);
        p.setFlying(false);
        p.getInventory().clear();
        for (var fx : p.getActivePotionEffects()) p.removePotionEffect(fx.getType());
        var max = p.getAttribute(org.bukkit.attribute.Attribute.MAX_HEALTH);
        p.setHealth(max != null ? max.getValue() : 20);
        p.setAbsorptionAmount(0);
        p.setGlowing(false);
        p.setFoodLevel(18);
        p.setSaturation(0);
        p.setFireTicks(0);
        p.setFreezeTicks(0);
        p.setVelocity(new org.bukkit.util.Vector());
    }

    /** Somewhere to stand on the map: not in water, not in a tree. */
    private Location mapSpot() {
        DisNav n = nav;
        if (n != null && !n.ground.isEmpty()) for (int i = 0; i < 40; i++) {
            int[] c = n.ground.get(rnd.nextInt(n.ground.size()));
            Block b = world.getBlockAt(c[0], c[1], c[2]);
            if (b.isPassable() && !b.isLiquid() && b.getRelative(0, 1, 0).isPassable() && b.getRelative(0, -1, 0).getType().isSolid())
                return new Location(world, c[0] + 0.5, c[1], c[2] + 0.5, rnd.nextFloat() * 360, 0);
        }
        for (int i = 0; i < 60; i++) {
            int x = rnd.nextInt(70) - 35, z = rnd.nextInt(70) - 35;
            for (int y = Y + 40; y >= Y - 2; y--) {
                Block b = world.getBlockAt(x, y, z);
                if (b.getType().isAir()) continue;
                String type = b.getType().name();
                if (b.isLiquid() || type.contains("LEAVES") || !b.getType().isSolid() || !b.getRelative(0, 1, 0).isPassable() || !b.getRelative(0, 2, 0).isPassable()) break;
                return new Location(world, x + 0.5, y + 1, z + 0.5, rnd.nextFloat() * 360, 0);
            }
        }
        return new Location(world, 0.5, Y + 40, 0.5);
    }

    /** Whether this player may see what is coming. */
    private boolean knows(Player p) {
        return revealed || perks.rank(p, DisPerks.Skill.METEO) > 0;
    }

    /** A siren and the name of what comes: a few seconds to choose the right shelter. */
    private void warn() {
        revealed = true;
        for (Player p : onlinePlayers()) {
            p.showTitle(Title.title(Text.mm("<dark_red><bold>⚠ " + kindTitle(p)), Text.mm(extra.isEmpty() ? Lang.t(p, kind.key() + ".how") : kindNames(Lang.of(p))),
                    Title.Times.times(Duration.ofMillis(100), Duration.ofSeconds(4), Duration.ofMillis(400))));
            Lang.msg(p, "dis.reveal", kindNames(Lang.of(p)), mapTitle(Lang.of(p)));
            for (DisEvent.Kind k : extra.isEmpty() ? List.of(kind) : kindsNow()) Lang.msg(p, "dis.warn.how", Lang.t(p, k.key()), Lang.t(p, k.key() + ".how"));
            Sfx.play(p, Sfx.F_ALARM, 0.7f, 1f);
            p.playSound(p.getLocation(), Sound.EVENT_RAID_HORN, 60f, 1f);
        }
    }

    private List<DisEvent.Kind> kindsNow() {
        List<DisEvent.Kind> l = new ArrayList<>();
        l.add(kind);
        l.addAll(extra);
        return l;
    }

    // ---------------------------------------------------------------- for the disasters, the perks and the loot

    DisPerks perks() { return perks; }
    DisLoot loot() { return loot; }
    DisNav nav() { return nav; }

    /** How high water, lava or gas may rise, at most to {@code limit}: always some floor stays free. */
    int dryLevel(int limit) {
        DisNav n = nav;
        return n == null ? limit : n.dry(limit, 24);
    }

    private boolean sick(Player p) {
        for (DisEvent e : events) if (e.sick(p)) return true;
        return false;
    }

    boolean needsMedkit(Player p) {
        return p.getHealth() < DisPerks.max(p) - 0.5 || sick(p);
    }

    /** A first aid kit was used. */
    void heal(Player p, double hearts) {
        p.setHealth(Math.min(DisPerks.max(p), p.getHealth() + hearts));
        p.setFireTicks(0);
        for (DisEvent e : events) e.cure(p);
        world.spawnParticle(org.bukkit.Particle.HEART, p.getLocation().add(0, 1.6, 0), 6, 0.4, 0.4, 0.4, 0);
        p.playSound(p.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 0.6f, 1.8f);
        p.sendActionBar(Text.mm(Lang.t(p, "dis.medkit.used")));
    }

    private void disasterStarts() {
        revealed = true;
        pvp = false;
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
                for (DisEvent on : events) on.sky();
            } else e.tick();
        }
    }

    private void toRoom(Player p) {
        perks.leave(p);
        ready(p);
        p.setFoodLevel(20);
        p.teleport(roomSpot());
        p.setFallDistance(0);
        p.getInventory().setItem(8, Items.tag(Items.make(Material.BARRIER, Lang.t(p, "item.tolobby.name")), "dis_leave"));
        p.getInventory().setItem(0, Items.tag(Items.make(Material.ENCHANTED_BOOK, Lang.t(p, "dis.skills.item"), Lang.lines(p, "dis.skills.item.lore")), "dis_skills"));
        p.getInventory().setItem(1, Items.tag(Items.make(Material.EMERALD, Lang.t(p, "dis.shop.item"), Lang.lines(p, "dis.shop.item.lore")), "dis_shop"));
        p.getInventory().setItem(2, Items.tag(Items.make(Material.COMPASS, Lang.t(p, "dis.missions.item"), Lang.lines(p, "dis.missions.item.lore")), "dis_missions"));
        p.getInventory().setItem(6, Items.make(Material.SPYGLASS, Lang.t(p, "dis.spyglass"), Lang.lines(p, "dis.spyglass.lore")));
        p.getInventory().setItem(4, Items.tag(Items.make(Material.TNT, Lang.t(p, "dis.order.item"), Lang.lines(p, "dis.order.item.lore")), "dis_order"));
    }

    /** The last 5 seconds before a round: no more skills, shop or orders. */
    public boolean picksOver() {
        return phase == Phase.PREPARE && ticks <= 5 * 20;
    }

    private void takePicks() {
        for (Player p : onlinePlayers()) {
            var inv = p.getInventory();
            boolean had = false;
            for (int i = 0; i < 9; i++) {
                String t = Items.tag(inv.getItem(i));
                if (t == null || !List.of("dis_skills", "dis_shop", "dis_missions", "dis_order").contains(t)) continue;
                inv.setItem(i, null);
                had = true;
            }
            if (p.getOpenInventory().getTopInventory().getHolder() instanceof eu.theredline.core.Menu) p.closeInventory();
            if (had) p.sendActionBar(Text.mm(Lang.t(p, "start.locked")));
        }
    }

    /** Dead: up to the viewing room, to watch. */
    void eliminate(Player p) {
        if (!alive.remove(p.getUniqueId())) return;
        deadThisRound.add(eu.theredline.core.Disguise.shown(p));
        PlayerData d = plugin.data(p);
        d.disStreak = 0;
        plugin.dataStore().markDirty();
        toRoom(p);
        perks.died(p, phase == Phase.RUN ? runElapsed / 20 : 0);
        p.showTitle(Title.title(Text.mm(Lang.t(p, "dis.dead.title")), Text.mm(Lang.t(p, "dis.dead.sub")), Title.Times.times(Duration.ZERO, Duration.ofSeconds(2), Duration.ofMillis(400))));
        p.playSound(p.getLocation(), Sound.ENTITY_PLAYER_DEATH, 0.8f, 1f);
        for (Player o : onlinePlayers()) Lang.msg(o, "dis.dead.msg", eu.theredline.core.Disguise.shown(p), alive.size());
    }

    /** The last 15 seconds: PvP, announced to everyone still alive. */
    private void pvpStarts() {
        pvp = true;
        for (Player p : aliveOnline()) {
            p.showTitle(Title.title(Text.mm(Lang.t(p, "dis.pvp.title")), Text.mm(Lang.t(p, "dis.pvp.sub", PVP_SECONDS)),
                    Title.Times.times(Duration.ofMillis(100), Duration.ofSeconds(2), Duration.ofMillis(400))));
            Lang.msg(p, "dis.pvp.msg", PVP_SECONDS);
            p.playSound(p.getLocation(), Sound.ENTITY_ENDER_DRAGON_GROWL, 0.8f, 1.4f);
            p.playSound(p.getLocation(), Sound.ITEM_TRIDENT_THUNDER, 0.6f, 1f);
        }
        for (Player p : onlinePlayers()) if (!alive.contains(p.getUniqueId())) Lang.msg(p, "dis.pvp.watch");
    }

    private void endRound() {
        pvp = false;
        orderedNow.clear();
        waiting.clear();
        eventEnds.clear();
        for (DisEvent e : events) e.end();
        events.clear();
        phase = Phase.RESULT;
        ticks = RESULT_SECONDS * 20;
        List<Player> survivors = aliveOnline();
        loot.clear();
        List<DisEvent.Kind> seen = kindsNow();
        List<String> names = survivors.stream().map(eu.theredline.core.Disguise::shown).toList();
        for (Player p : survivors) {
            PlayerData d = plugin.data(p);
            d.disSurvived++;
            d.disStreak++;
            d.disBestStreak = Math.max(d.disBestStreak, d.disStreak);
            plugin.reward(p, "dis-survive", 25, 40 + 5L * Math.min(d.disStreak, 10), 8, Lang.t(p, "dis.reason"));
            Sfx.play(p, Sfx.LEVELUP, 0.8f, 1.2f);
            Lang.msg(p, "dis.survived.sub", d.disStreak);
            toRoom(p);
            perks.survived(p, seen, runElapsed / 20, !touched.contains(p.getUniqueId()));
        }
        plugin.dataStore().markDirty();
        alive.clear();
        lastSurvivors.clear();
        lastSurvivors.addAll(names);
        hall.ranksChanged();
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
            Location at = p.getLocation();
            double far = Math.max(Math.abs(at.getX()), Math.abs(at.getZ()));
            if (at.getY() < Y - 15 || far > 53) {
                eliminate(p);
                continue;
            }
            // over the edge in the air (a leap, the hook, the wind): back towards the map, the lobby is not for the living
            if (far > 45 && at.getY() > Y + 1) p.setVelocity(new org.bukkit.util.Vector(-at.getX(), 0, -at.getZ()).normalize().multiply(0.5).setY(Math.min(0.1, p.getVelocity().getY())));
            perks.floatUp(p);
            if (Bukkit.getCurrentTick() % 20 == 0) perks.second(p, !sick(p));
            // the balloon in your hand: you jump higher and fall slowly
            if (balloonTick && "dis_balloon".equals(Items.tag(p.getInventory().getItemInMainHand()))) {
                p.addPotionEffect(new org.bukkit.potion.PotionEffect(org.bukkit.potion.PotionEffectType.SLOW_FALLING, 12, 0, false, false));
                p.addPotionEffect(new org.bukkit.potion.PotionEffect(org.bukkit.potion.PotionEffectType.JUMP_BOOST, 12, 2, false, false));
                world.spawnParticle(org.bukkit.Particle.DUST, p.getLocation().add(0, 2.6, 0), 3, 0.15, 0.2, 0.15, 0, new org.bukkit.Particle.DustOptions(org.bukkit.Color.RED, 1.6f));
            }
        }
        // whoever falls off the island of the lobby is back on it at once
        if (balloonTick) for (Player p : onlinePlayers()) if (!alive.contains(p.getUniqueId()) && p.getLocation().getY() < DisLobby.FALL) p.teleport(roomSpot());
        if (phase == Phase.GRACE || phase == Phase.RUN) loot.tick(phase == Phase.RUN);
        switch (phase) {
            case PREPARE -> {
                rebuild();
                if (--ticks <= 0 && built) startRound();
                else if (ticks < 0) ticks = 0;
                if (picksOver() && ticks % 20 == 0) takePicks();
                if (ticks % 20 == 0) showBars(Lang.Language.values(), "dis.bar.prepare", 1f - ticks / (float) (PREPARE_SECONDS * 20), ticks / 20);
            }
            case GRACE -> {
                if (--ticks <= 0) disasterStarts();
                else if (ticks == WARN_SECONDS * 20) warn();
                else if (ticks % 20 == 0) {
                    showBars(Lang.Language.values(), revealed ? "dis.bar.warn" : "dis.bar.grace", ticks / (float) (GRACE_SECONDS * 20), ticks / 20);
                    for (Player p : onlinePlayers()) p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_HAT, 0.8f, 1.4f);
                }
            }
            case RUN -> {
                runEvents();
                ticks--;
                if (!pvp && ticks == PVP_SECONDS * 20 && alive.size() > 1) pvpStarts();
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

    /** When each player last shoved somebody. */
    private final Map<UUID, Long> shoved = new java.util.HashMap<>();
    private static final long SHOVE_EVERY_MS = 10_000L;

    /** A push away from the one who hit, without any damage; the next one in 10 seconds. */
    private void shove(Player by, Player p) {
        long now = System.currentTimeMillis(), last = shoved.getOrDefault(by.getUniqueId(), 0L);
        if (now - last < SHOVE_EVERY_MS) {
            by.sendActionBar(Text.mm(Lang.t(by, "dis.shove.wait", (SHOVE_EVERY_MS - (now - last)) / 1000 + 1)));
            return;
        }
        shoved.put(by.getUniqueId(), now);
        org.bukkit.util.Vector dir = p.getLocation().toVector().subtract(by.getLocation().toVector()).setY(0);
        if (dir.lengthSquared() < 1.0E-4) dir = by.getLocation().getDirection().setY(0);
        if (dir.lengthSquared() < 1.0E-4) return;
        p.setVelocity(p.getVelocity().add(dir.normalize().multiply(0.95 * perks.pull(p))).setY(0.38));
        perks.shoved(by);
        p.playHurtAnimation(0);
        p.getWorld().playSound(p.getLocation(), org.bukkit.Sound.ENTITY_PLAYER_ATTACK_KNOCKBACK, 1f, 1f);
        p.getWorld().spawnParticle(org.bukkit.Particle.CLOUD, p.getLocation().add(0, 1, 0), 6, 0.2, 0.3, 0.2, 0.02);
        by.sendActionBar(Text.mm(Lang.t(by, "dis.shove.done", plugin.disguise().shownName(p))));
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
        if (e instanceof EntityDamageByEntityEvent be) {
            Player a = be.getDamager() instanceof Player hp ? hp
                    : be.getDamager() instanceof org.bukkit.entity.Projectile pr && pr.getShooter() instanceof Player sp ? sp : null;
            // players only fight in the last seconds, and only those still alive
            if (a != null && (!pvp || !alive.contains(a.getUniqueId()))) {
                e.setCancelled(true);
                // before the fighting: a shove instead of a hit, once every 10 seconds (no damage, it just pushes)
                if (!pvp && be.getDamager() instanceof Player && alive.contains(a.getUniqueId()) && !a.equals(p)) shove(a, p);
                return;
            }
        }
        e.setCancelled(false);
        // the warden's sonic boom goes through walls and would kill at once: here it only hurts
        if (e.getCause() == EntityDamageEvent.DamageCause.SONIC_BOOM) e.setDamage(Math.min(e.getDamage(), 6));
        // what the disasters deal themselves is already reduced, this is for what the server does
        DisPerks.Hurt by = switch (e.getCause()) {
            case FALL -> DisPerks.Hurt.FALL;
            case DROWNING -> DisPerks.Hurt.WATER;
            case FIRE, FIRE_TICK, LAVA, HOT_FLOOR -> DisPerks.Hurt.FIRE;
            case BLOCK_EXPLOSION, ENTITY_EXPLOSION -> DisPerks.Hurt.BLAST;
            case FALLING_BLOCK -> DisPerks.Hurt.DEBRIS;
            default -> null;
        };
        if (by != null) e.setDamage(e.getDamage() * perks.resist(p, by));
        if (e.getFinalDamage() > 0) {
            perks.hurt(p);
            touched.add(p.getUniqueId());
        }
        if (e.getFinalDamage() >= p.getHealth() + p.getAbsorptionAmount()) {
            e.setCancelled(true);
            if (!perks.secondChance(p)) eliminate(p);
        }
    }

    /** Nothing that explodes reaches the lobby. */
    @EventHandler
    public void onExplode(org.bukkit.event.entity.EntityExplodeEvent e) {
        if (mine(e.getEntity())) e.blockList().removeIf(b -> b.getZ() > CLEAR);
    }

    @EventHandler
    public void onExplode(org.bukkit.event.block.BlockExplodeEvent e) {
        if (e.getBlock().getWorld().equals(world)) e.blockList().removeIf(b -> b.getZ() > CLEAR);
    }

    /**
     * Water and lava run only during a round and only on the map: over its edge they would fall to the bottom of the world
     * (or into the lobby), and while the map is being cleared they would run back to where it is clean already.
     */
    @EventHandler(ignoreCancelled = true)
    public void onFlow(org.bukkit.event.block.BlockFromToEvent e) {
        Block to = e.getToBlock();
        if (to.getWorld().equals(world) && (phase != Phase.GRACE && phase != Phase.RUN || !onMap(to.getX(), to.getY(), to.getZ()))) e.setCancelled(true);
    }

    /** Zombies, skeletons and phantoms never catch fire in the sun here (fire and lava still burn them). */
    @EventHandler(ignoreCancelled = true)
    public void onSunBurn(org.bukkit.event.entity.EntityCombustEvent e) {
        if (!mine(e.getEntity()) || !(e.getEntity() instanceof Mob)) return;
        if (e instanceof org.bukkit.event.entity.EntityCombustByBlockEvent || e instanceof org.bukkit.event.entity.EntityCombustByEntityEvent) return;
        e.setCancelled(true);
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
        Player p = e.getPlayer();
        if (!e.getAction().isRightClick()) return;
        // the stands of the lobby; their blocks have no menus of their own here
        Block clicked = e.getClickedBlock();
        if (clicked != null && !alive.contains(p.getUniqueId())) {
            int stand = store.has(DisStore.LOBBY) ? -1 : DisLobby.stand(clicked.getX(), clicked.getY(), clicked.getZ());
            if (stand >= 0 || clicked.getType().isInteractable()) e.setUseInteractedBlock(org.bukkit.event.Event.Result.DENY);
            if (stand >= 0) {
                e.setCancelled(true);
                if (e.getHand() != org.bukkit.inventory.EquipmentSlot.HAND) return;
                if (stand == 3) orderMenu(p);
                else perks.open(p, stand);
                return;
            }
        }
        if (tag == null) return;
        switch (tag) {
            case "dis_leave" -> {
                e.setCancelled(true);
                leaveGame(p);
            }
            case "dis_shop" -> {
                e.setCancelled(true);
                perks.open(p, 1);
            }
            case "dis_skills" -> {
                e.setCancelled(true);
                perks.open(p, 0);
            }
            case "dis_missions" -> {
                e.setCancelled(true);
                perks.open(p, 2);
            }
            case "dis_medkit" -> {
                e.setCancelled(true);
                if (!alive.contains(p.getUniqueId()) || !needsMedkit(p)) return;
                p.getInventory().setItem(e.getHand(), null);
                heal(p, 8);
            }
            case "dis_hook" -> {
                e.setCancelled(true);
                hook(p);
            }
            case "dis_umbrella", "dis_mask", "dis_helmet", "dis_vest" -> e.setCancelled(true);
            case "dis_order" -> {
                e.setCancelled(true);
                p.playSound(p.getLocation(), Sound.ENTITY_VILLAGER_TRADE, 0.5f, 1.3f);
                orderMenu(p);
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

    /** The grappling hook: pulls its owner to the block they look at. */
    private void hook(Player p) {
        if (!alive.contains(p.getUniqueId())) return;
        long now = System.currentTimeMillis(), ready = hookReady.getOrDefault(p.getUniqueId(), 0L);
        if (now < ready) {
            p.sendActionBar(Text.mm(Lang.t(p, "dis.hook.wait", (ready - now) / 1000 + 1)));
            return;
        }
        Location eye = p.getEyeLocation();
        var hit = world.rayTraceBlocks(eye, eye.getDirection(), 28, org.bukkit.FluidCollisionMode.NEVER, true);
        if (hit == null || hit.getHitBlock() == null || hit.getHitBlock().getType() == Material.BARRIER || hit.getHitBlock().getZ() > CLEAR) {
            p.sendActionBar(Text.mm(Lang.t(p, "dis.hook.miss")));
            return;
        }
        hookReady.put(p.getUniqueId(), now + HOOK_COOLDOWN_MS);
        org.bukkit.util.Vector to = hit.getHitPosition().subtract(eye.toVector());
        double d = to.length();
        for (double k = 1; k < d; k += 0.6) {
            Location at = eye.clone().add(eye.getDirection().multiply(k));
            world.spawnParticle(org.bukkit.Particle.CRIT, at, 1, 0, 0, 0, 0);
        }
        p.setVelocity(to.normalize().multiply(Math.min(2.4, 0.5 + d * 0.085)).add(new org.bukkit.util.Vector(0, 0.35, 0)));
        p.setFallDistance(0);
        p.playSound(p.getLocation(), Sound.ITEM_TRIDENT_THROW, 0.9f, 1.3f);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        picking.remove(e.getPlayer().getUniqueId());
        leapReady.remove(e.getPlayer().getUniqueId());
        hookReady.remove(e.getPlayer().getUniqueId());
        remove(e.getPlayer());
    }

    /** Taken out some other way (a staff teleport, /lobby...): they are no longer in the game. */
    @EventHandler
    public void onWorld(PlayerChangedWorldEvent e) {
        if (e.getFrom().equals(world) && !e.getPlayer().getWorld().equals(world)) remove(e.getPlayer());
    }
}
