package eu.theredline.core;

import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.command.CommandSender;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Animals;
import org.bukkit.entity.Chicken;
import org.bukkit.entity.Cow;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Item;
import org.bukkit.entity.MushroomCow;
import org.bukkit.entity.Pig;
import org.bukkit.entity.Player;
import org.bukkit.entity.Rabbit;
import org.bukkit.entity.Sheep;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.event.entity.FoodLevelChangeEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Random;
import java.util.Set;
import java.util.UUID;

/**
 * Party Games: a game of ten quick microgames picked at random from {@link Micro} (no two alike, none from the last game).
 * Every microgame ranks the players and gives points (5, 3, 2, everyone else 1; nothing for no score at all), the last one
 * twice as many; most points at the end wins. All microgames are built by code in
 * the same place (x/z -21..21 around y 100), which is cleared in between, each on an island of its own ({@link PartyArt});
 * players who are out watch from the stands around it.
 */
public final class PartyGames implements Arena {
    public static final int MIN = 2, MAX = 16, ROUNDS = 10;
    public static final String WORLD = "partygames";
    static final int Y = 100;
    private static final int R = 21, GALLERY = 26, TNT_FUSE = 10 * 20, INTRO = 110;

    public static boolean isWorld(String name) {
        return name.equals(WORLD) || name.startsWith(WORLD + "_");
    }

    public enum Micro {
        SPLEEF(Material.DIAMOND_SHOVEL, 60, true), SUMO(Material.PACKED_ICE, 60, true), TNT(Material.TNT, 80, true),
        ANIMALS(Material.WHEAT, 45, false), HILL(Material.GOLD_BLOCK, 45, false), DIAMONDS(Material.DIAMOND, 40, false),
        RACE(Material.GOLDEN_BOOTS, 80, false), ARCHERY(Material.BOW, 40, false), ANVILS(Material.ANVIL, 50, true),
        COLORS(Material.WHITE_WOOL, 60, true), DECAY(Material.SAND, 60, true), MINING(Material.IRON_PICKAXE, 45, false),
        SNOWBALLS(Material.SNOWBALL, 40, false),
        TOWER(Material.LADDER, 50, false), MAZE(Material.OAK_LEAVES, 45, false), INFECTION(Material.ZOMBIE_HEAD, 60, true, 3),
        // these are played by PartyMicros
        LAVA(Material.LAVA_BUCKET, 75, true), SWING(Material.END_ROD, 70, true), FIRE(Material.FLINT_AND_STEEL, 65, true),
        THINICE(Material.PACKED_ICE, 60, true), ROAD(Material.MINECART, 60, false), WAVE(Material.ORANGE_STAINED_GLASS, 70, true),
        BOXING(Material.RED_WOOL, 60, true), FLAG(Material.RED_BANNER, 60, false), HUNTER(Material.BOW, 60, false),
        BLIND(Material.BLACK_CONCRETE, 60, true, 3), PAINT(Material.MAGENTA_DYE, 45, false), EGGS(Material.EGG, 45, false),
        FISHING(Material.FISHING_ROD, 60, false), MEMORY(Material.PAINTING, 90, true),
        BLOCKS(Material.GRASS_BLOCK, 60, false),
        // and these by PartyTricks
        SIMON(Material.BELL, 60, false), SUGAR(Material.SUGAR, 75, false), MOLES(Material.BROWN_WOOL, 45, false),
        DIVE(Material.TARGET, 50, false), SUMS(Material.WRITABLE_BOOK, 60, false), LASERS(Material.REDSTONE_LAMP, 60, true),
        STARS(Material.SLIME_BLOCK, 45, false), TUG(Material.LEAD, 40, false), DODGE(Material.SNOWBALL, 75, true),
        HOARD(Material.GOLD_NUGGET, 60, false), ORDERS(Material.SMOKER, 60, false), SNAKE(Material.LIME_CONCRETE, 60, true),
        WIND(Material.WIND_CHARGE, 65, true), FOOTBALL(Material.WHITE_WOOL, 80, false), SHAFT(Material.IRON_SHOVEL, 45, false);

        /** Games that play much the same: at most one of each group in a game. */
        private static final List<Set<Micro>> ALIKE = List.of(Set.of(DECAY, THINICE), Set.of(COLORS, BLOCKS), Set.of(DIAMONDS, EGGS, MAZE),
                Set.of(SUMO, BOXING), Set.of(FIRE, LASERS), Set.of(ANIMALS, MOLES), Set.of(SNOWBALLS, DODGE), Set.of(MINING, SHAFT), Set.of(TOWER, LAVA));

        boolean trick() { return ordinal() >= SIMON.ordinal(); }

        final Material icon;
        final int seconds;
        /** Last one standing (true) or most points (false). */
        final boolean elimination;
        /** Not much of a game with fewer players than this. */
        final int players;

        Micro(Material icon, int seconds, boolean elimination) {
            this(icon, seconds, elimination, MIN);
        }

        Micro(Material icon, int seconds, boolean elimination, int players) {
            this.icon = icon;
            this.seconds = seconds;
            this.elimination = elimination;
            this.players = players;
        }

        String key() {
            return "pg.micro." + name().toLowerCase();
        }
    }

    private enum Phase { IDLE, COUNTDOWN, INTRO, RUN, OUTRO, END }

    private static final int[] PLACE_POINTS = {5, 3, 2};

    private final RedlineCore plugin;
    private final int id;
    private final Random rnd = new Random();
    private final NamespacedKey dropKey;
    private World world;
    private final LinkedHashSet<UUID> queue = new LinkedHashSet<>();
    private final Set<UUID> playing = new LinkedHashSet<>();
    /** Joined in the middle of a game: they watch from the gallery and play from the next microgame. */
    private final Set<UUID> late = new LinkedHashSet<>();
    /** Sprint: turned round at the far golden line (the race is there and back). */
    private final Set<UUID> halfway = new LinkedHashSet<>();
    /** Total points of the whole game and this microgame's score (catches, seconds on the hill...). */
    private final Map<UUID, Integer> points = new HashMap<>();
    final Map<UUID, Integer> score = new HashMap<>();
    /** Still in the current microgame, and the order they went out (first out first). */
    final Set<UUID> in = new LinkedHashSet<>();
    private final List<UUID> outOrder = new ArrayList<>(), finished = new ArrayList<>();
    /** How far each one got before going out (who goes in the same moment ranks the same), and when the last one went. */
    private final Map<UUID, Integer> outRank = new HashMap<>();
    private int lastOut, lastRank;
    private final Set<UUID> tnt = new LinkedHashSet<>();
    private final Map<Lang.Language, BossBar> bars = new EnumMap<>(Lang.Language.class);
    /** The waiting room's bar: how many wait, the countdown, or that a game is on. */
    private final Map<Lang.Language, BossBar> queueBars = new EnumMap<>(Lang.Language.class);
    private int clock;
    private final List<Micro> plan = new ArrayList<>();
    private Phase phase = Phase.IDLE;
    int ticks;
    private int roundIndex, tntFuse, startedWith;
    Micro micro;
    private final PartyMicros extras;
    final PartyTricks tricks;
    /** What those who wait want to play. */
    final PartyVote vote = new PartyVote(this);
    static final int VOTE_SLOT = 0;
    /** The games of this round that got there by votes. */
    private final List<Micro> voted = new ArrayList<>();
    /** What the last game played: something else comes first now. */
    private final Set<Micro> recent = new LinkedHashSet<>();
    /** Set by an admin: the next game plays exactly these. */
    private final List<Micro> forced = new ArrayList<>();
    /** Colours: the step of the current cycle and ticks left in it; the colour called. */
    private int cycle, cycleTicks, called;
    /** Sprint: past the door in the middle, a fall goes back only there. */
    private final Set<UUID> middle = new LinkedHashSet<>();
    /** Hot TNT: who has just got rid of it can't be given it back at once (until this tick). */
    private final Map<UUID, Integer> tntSafe = new HashMap<>();
    /** Snowballs: who is leading and glows, a hit on them counts twice. */
    private UUID leader;
    /** Mizející podlaha: blocks that go (packed x/y/z) and when. */
    private final Map<Long, Integer> decaying = new HashMap<>();
    /** Catching animals: what each living animal is worth. */
    private final Map<UUID, Integer> worth = new HashMap<>();
    /** The tower's top (y of the gold platform). */
    private static final int TOWER_STEPS = 18;
    private static final String[] WOOL = {"red", "yellow", "lime", "light_blue", "purple", "orange"};
    private static final String[] WOOL_TAGS = {"<red>", "<yellow>", "<green>", "<aqua>", "<dark_purple>", "<gold>"};
    private static final String[] WOOL_KEYS = {"red", "yellow", "lime", "light_blue", "purple", "orange"};

    public PartyGames(RedlineCore plugin, int id) {
        this.plugin = plugin;
        this.id = id;
        this.dropKey = new NamespacedKey(plugin, "pg_drop");
        this.extras = new PartyMicros(this, rnd);
        this.tricks = new PartyTricks(this, rnd);
        for (Lang.Language l : Lang.Language.values()) {
            bars.put(l, BossBar.bossBar(Component.empty(), 1f, BossBar.Color.PURPLE, BossBar.Overlay.PROGRESS));
            queueBars.put(l, BossBar.bossBar(Component.empty(), 0f, BossBar.Color.PINK, BossBar.Overlay.PROGRESS));
        }
    }

    private void updateQueueBar() {
        queueBars.forEach((l, bar) -> {
            String text = switch (phase) {
                case IDLE -> Lang.t(l, "pg.qbar.waiting", queue.size(), MIN);
                case COUNTDOWN -> Lang.t(l, "pg.qbar.countdown", Math.max(1, (ticks + 19) / 20), queue.size(), MAX);
                default -> Lang.t(l, "pg.qbar.inprogress", queue.size());
            };
            bar.name(Text.mm(text));
            bar.progress(phase == Phase.COUNTDOWN ? Math.max(0f, Math.min(1f, ticks / (WAIT * 20f)))
                    : phase == Phase.IDLE ? Math.min(1f, queue.size() / (float) MIN) : 1f);
        });
    }

    public void start() {
        world = Worlds.arena(MapEdits.restore(WORLD + (id > 1 ? "_" + id : "")), 6000);
        // the pushing, punching and tagging games need hits between players (the handler decides what they do)
        world.setGameRule(org.bukkit.GameRules.PVP, true);
        if (!MapEdits.edited(world.getName()) && Worlds.needsBuild(plugin, world, "pg_version", 3)) {
            Worlds.spread(plugin, buildStadium(), id == 1, () -> {
                world.save();
                plugin.getLogger().info("Built the Party Games arena (#" + id + ")");
            });
        }
        clearArena();
        PartyArt.stadiumModels();
        Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 1L, 1L);
    }

    // ---------------------------------------------------------------- server (Arena)

    public int id() { return id; }
    public int waiting() { return queue.size(); }
    public boolean open() { return phase == Phase.IDLE || phase == Phase.COUNTDOWN; }
    @Override public int startsIn() { return phase == Phase.COUNTDOWN ? ticks / 20 : -1; }
    public int capacity() { return MAX; }
    @Override public java.util.Collection<UUID> voters() { return queue; }
    public World world() { return world; }
    public boolean inQueue(Player p) { return queue.contains(p.getUniqueId()); }
    public boolean isPlaying(Player p) { return playing.contains(p.getUniqueId()) || late.contains(p.getUniqueId()); }
    public int playingCount() { return queue.size() + playing.size() + late.size(); }
    @Override public boolean joinsLate() { return !open() && phase != Phase.END && roundIndex < plan.size() - 1 && playing.size() + late.size() < MAX; }
    public String mapName() { return "Party Arena"; }

    public boolean isArena(World w) {
        return w.equals(world);
    }

    public String lobbyStatus(Player viewer) {
        return switch (phase) {
            case IDLE -> Lang.t(viewer, "wl.waiting");
            case COUNTDOWN -> Lang.t(viewer, "wl.starting", ticks / 20);
            default -> Lang.t(viewer, "wl.running");
        };
    }

    public String statusLine(Player viewer) {
        return switch (phase) {
            case IDLE -> Lang.t(viewer, "queue.status.idle", queue.size(), MIN);
            case COUNTDOWN -> Lang.t(viewer, "queue.status.countdown", ticks / 20);
            default -> Lang.t(viewer, "queue.status.ingame", playing.size());
        };
    }

    public void join(Player p) {
        if (inQueue(p)) {
            Lang.msg(p, "pg.joined", queue.size(), MAX);
            return;
        }
        if (plugin.busy(p) || !plugin.lobby().isLobby(p.getWorld())) return;
        plugin.leaveQueues(p);
        if (joinsLate()) {
            // straight into the running game: watch this microgame, play from the next one
            late.add(p.getUniqueId());
            p.closeInventory();
            plugin.cosmetics().turnOff(p);
            p.getInventory().clear();
            p.setGameMode(GameMode.ADVENTURE);
            p.teleport(gallery());
            p.showBossBar(bars.get(Lang.of(p)));
            Lang.msg(p, "pg.late");
            for (Player o : online(playing)) Lang.msg(o, "pg.late.other", Disguise.shown(p));
            return;
        }
        queue.add(p.getUniqueId());
        updateQueueBar();
        p.showBossBar(queueBars.get(Lang.of(p)));
        Lang.msg(p, "pg.joined", queue.size(), MAX);
        if (!open()) Lang.msg(p, "queue.next");
        p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_PLING, 0.8f, 1.5f);
        plugin.gameLobby().enter(p);
    }

    public void leaveQueue(Player p) {
        if (!queue.remove(p.getUniqueId())) return;
        vote.forget(p.getUniqueId());
        queueBars.values().forEach(p::hideBossBar);
        updateQueueBar();
        Lang.msg(p, "pg.left");
        plugin.lobby().giveLobbyItems(p);
        plugin.gameLobby().exitIfIdle(p);
    }

    public void forceStart(CommandSender s) {
        if (open() && !queue.isEmpty()) begin();
        else Lang.msg(s, "start.noqueue");
    }

    /** Admin: the next game plays only these microgames, in this order. */
    public void forceNext(CommandSender s, List<String> names) {
        List<Micro> list = new ArrayList<>();
        for (String n : names) {
            try {
                list.add(Micro.valueOf(n.toUpperCase()));
            } catch (IllegalArgumentException ex) {
                Text.msg(s, "<red>" + n + "? <gray>" + String.join(", ", java.util.Arrays.stream(Micro.values()).map(Enum::name).toList()));
                return;
            }
        }
        forced.clear();
        forced.addAll(list);
        Text.msg(s, "<gold>Party Games: <gray>" + list);
    }

    public void forceStop(CommandSender s) {
        if (open()) {
            Lang.msg(s, "start.noqueue");
            return;
        }
        endMicro(false);
        phase = Phase.END;
        ticks = 1;
    }

    public void shutdown() {
        clearArena();
        stadiumProps(false);
        for (Player p : online(queue)) queueBars.values().forEach(p::hideBossBar);
        for (Player p : online(playing)) {
            bars.values().forEach(p::hideBossBar);
            p.teleport(plugin.lobby().spawn());
        }
    }

    public void leaveGame(Player p) {
        UUID u = p.getUniqueId();
        boolean wasLate = late.remove(u);
        if (!playing.remove(u) && !wasLate) return;
        in.remove(u);
        tnt.remove(u);
        bars.values().forEach(p::hideBossBar);
        p.setGlowing(false);
        for (var fx : p.getActivePotionEffects()) p.removePotionEffect(fx.getType());
        plugin.lobby().sendToLobby(p, true);
    }

    List<Player> onlineIn() { return online(in); }
    List<Player> onlinePlaying() { return online(playing); }

    private List<Player> online(Set<UUID> set) {
        return set.stream().map(Bukkit::getPlayer).filter(Objects::nonNull).toList();
    }

    public List<String> board(Player p) {
        List<String> l = new ArrayList<>();
        int rounds = Math.max(1, plan.size());
        l.add(Lang.t(p, "pg.sb.round", Math.min(roundIndex + 1, rounds), rounds));
        l.add(Lang.t(p, "pg.sb.points", points.getOrDefault(p.getUniqueId(), 0)));
        if (micro != null) l.add(Lang.t(p, "pg.sb.micro", Lang.t(p, micro.key())));
        l.add(Lang.t(p, "pg.sb.top"));
        List<UUID> top = new ArrayList<>(playing);
        top.sort((a, b) -> points.getOrDefault(b, 0) - points.getOrDefault(a, 0));
        for (int i = 0; i < 3 && i < top.size(); i++) {
            Player o = Bukkit.getPlayer(top.get(i));
            boolean me = top.get(i).equals(p.getUniqueId());
            l.add("@top" + (i + 1) + " ~" + (me ? "<green>" : "<white>") + (o == null ? "?" : Disguise.shown(o)) + "\t<yellow>" + points.getOrDefault(top.get(i), 0));
        }
        // who isn't among the best three sees their own place under them
        int mine = top.indexOf(p.getUniqueId());
        if (mine > 2) l.add("@dot ~<green>" + (mine + 1) + ". " + Disguise.shown(p) + "\t<yellow>" + points.getOrDefault(p.getUniqueId(), 0));
        return l;
    }

    // ---------------------------------------------------------------- building

    void put(int x, int y, int z, String s) {
        world.getBlockAt(x, y, z).setBlockData(Bukkit.createBlockData("minecraft:" + s), false);
    }

    private void put(int x, int y, int z, Material m) {
        world.getBlockAt(x, y, z).setType(m, false);
    }

    /** What the arenas and the stadium are dressed with. */
    private static final Map<String, org.bukkit.block.data.BlockData> DATA = new HashMap<>();
    private final Set<UUID> stadium = new LinkedHashSet<>();
    /** The scenery standing now. */
    PartyArt scenery;

    private static org.bukkit.block.data.BlockData data(String s) {
        return DATA.computeIfAbsent(s, k -> Bukkit.createBlockData("minecraft:" + k));
    }

    /** Puts a drawing into the world; {@code soft}: only where the game has nothing of its own. */
    private void lay(PkCanvas c, boolean soft) {
        for (int x = c.x0; x < c.x0 + c.sx; x++) lay(c, soft, x);
    }

    /** One slice of it. */
    private void lay(PkCanvas c, boolean soft, int x) {
        for (int z = c.z0; z < c.z0 + c.sz; z++) for (int y = c.y0; y < c.y0 + c.sy; y++) {
            if (c.id(x, y, z) == 0) continue;
            Block b = world.getBlockAt(x, y, z);
            if (!soft || b.getType().isAir()) b.setBlockData(data(c.get(x, y, z)), false);
        }
    }

    /** The stands round the arena, on an island with a lagoon in the middle (see {@link PartyArt#stadium}). */
    private List<Runnable> buildStadium() {
        List<Runnable> jobs = new ArrayList<>();
        // the square gallery of before (never the arena in the middle: a game may be on there already)
        for (int i = -GALLERY - 5; i <= GALLERY + 5; i++) {
            int x = i;
            jobs.add(() -> {
                for (int z = -GALLERY - 5; z <= GALLERY + 5; z++) for (int y = Y + 4; y <= Y + 31; y++) {
                    if (Math.abs(x) <= R && Math.abs(z) <= R) continue;
                    Block b = world.getBlockAt(x, y, z);
                    if (!b.getType().isAir()) b.setType(Material.AIR, false);
                }
            });
        }
        PkCanvas c = PartyArt.stadium().c;
        for (int i = c.x0; i < c.x0 + c.sx; i++) {
            int x = i;
            jobs.add(() -> lay(c, false, x));
        }
        jobs.add(this::rail);
        return jobs;
    }

    /** An invisible wall over the rail. */
    private void rail() {
        for (int x = -GALLERY - 1; x <= GALLERY + 1; x++) for (int z = -GALLERY - 1; z <= GALLERY + 1; z++) {
            double d = PartyArt.far(x, z);
            if (d >= PartyArt.RAIL - 0.5 && d < PartyArt.WALK - 0.5) for (int y = PartyArt.FLOOR + 2; y <= Y + 31; y++) if (world.getBlockAt(x, y, z).getType().isAir()) put(x, y, z, "barrier");
        }
    }

    /** An item that shows one of the models of our resource pack. */
    static ItemStack model(String id) {
        ItemStack it = new ItemStack(Material.PAPER);
        it.editMeta(meta -> meta.setItemModel(new NamespacedKey("rlgmng", id)));
        return it;
    }

    /** A model in the world, its middle at this place. */
    org.bukkit.entity.ItemDisplay show(String id, Location at, float scale) {
        return world.spawn(at, org.bukkit.entity.ItemDisplay.class, d -> {
            d.setItemStack(model(id));
            d.setItemDisplayTransform(org.bukkit.entity.ItemDisplay.ItemDisplayTransform.NONE);
            d.setTransformation(new org.bukkit.util.Transformation(new org.joml.Vector3f(), new org.joml.AxisAngle4f(), new org.joml.Vector3f(scale, scale, scale), new org.joml.AxisAngle4f()));
            d.setBrightness(new org.bukkit.entity.Display.Brightness(10, 15));
            d.setViewRange(Math.max(1.2f, scale * 0.7f));
            d.setPersistent(false);
        });
    }

    private void props(List<PartyArt.Prop> props, Set<UUID> remember) {
        for (PartyArt.Prop p : props) {
            Entity e = show(p.model(), new Location(world, p.x(), p.y() + p.scale() / 2, p.z(), p.yaw(), 0), p.scale());
            if (remember != null) remember.add(e.getUniqueId());
        }
    }

    /** The models of the stadium stand only while a game is on. */
    private void stadiumProps(boolean on) {
        for (Entity e : world.getEntities()) if (stadium.contains(e.getUniqueId())) e.remove();
        stadium.clear();
        if (on) props(PartyArt.stadiumModels(), stadium);
    }

    /** The island an arena stands on, its trees, houses and models. */
    private void dress(Micro m) {
        scenery = PartyArt.arena(m, rnd.nextLong());
        lay(scenery.c, true);
        scenery.over.forEach((k, b) -> {
            Block at = world.getBlockAt((int) (k >> 32) - 64, (int) (k >> 16 & 0xFFFF), (int) (k & 0xFFFF) - 64);
            if (!at.getType().isAir()) at.setBlockData(data(b), false);
        });
        props(scenery.props, null);
    }

    private Location gallery() {
        double a = rnd.nextDouble() * Math.PI * 2, r = 28.4 / PartyArt.far(Math.cos(a), Math.sin(a));
        double x = Math.cos(a) * r, z = Math.sin(a) * r;
        // look at the middle of the arena
        return new Location(world, x + 0.5, PartyArt.FLOOR + 1, z + 0.5, (float) Math.toDegrees(Math.atan2(x, -z)), 26);
    }

    private void clearArena() {
        for (Entity e : world.getEntities()) {
            if (e instanceof Player || stadium.contains(e.getUniqueId())) continue;
            Location l = e.getLocation();
            if (Math.abs(l.getX()) <= R + 2 && Math.abs(l.getZ()) <= R + 2) e.remove();
        }
        for (int x = -R; x <= R; x++) for (int z = -R; z <= R; z++) for (int y = Y - PartyArt.DOWN; y <= Y + PartyArt.UP; y++) {
            Block b = world.getBlockAt(x, y, z);
            if (!b.getType().isAir()) b.setType(Material.AIR, false);
        }
    }

    /** A square floor (half size h) with a wall of {@code wall} one block high and an invisible wall above. */
    void floor(int h, String block, String wall) {
        for (int x = -h; x <= h; x++) for (int z = -h; z <= h; z++) {
            boolean edge = Math.abs(x) == h || Math.abs(z) == h;
            put(x, Y, z, block);
            if (edge && wall != null) {
                put(x, Y + 1, z, wall);
                for (int y = Y + 2; y <= Y + 8; y++) put(x, y, z, "barrier");
            }
        }
    }

    private void build(Micro m) {
        clearArena();
        switch (m) {
            case SPLEEF -> {
                // no unbreakable rim to camp on: the edge crumbles instead (see shrink)
                for (int x = -13; x <= 13; x++) for (int z = -13; z <= 13; z++) put(x, Y, z, "snow_block");
            }
            case SUMO -> {
                for (int x = -8; x <= 8; x++) for (int z = -8; z <= 8; z++) {
                    double d = Math.hypot(x, z);
                    if (d <= 8.4) put(x, Y, z, d > 7.4 ? "blue_ice" : "packed_ice");
                }
            }
            case TNT -> {
                floor(12, "smooth_stone", "red_concrete");
                for (int x = -11; x <= 11; x += 5) for (int z = -11; z <= 11; z += 5) put(x, Y, z, "red_concrete");
                // something to run round, or the one with the TNT never catches anybody
                for (int x = -6; x <= 6; x += 6) for (int z = -6; z <= 6; z += 6) {
                    if (x == 0 && z == 0) continue;
                    for (int y = Y + 1; y <= Y + 3; y++) put(x, y, z, "red_nether_bricks");
                }
            }
            case ANIMALS -> {
                floor(12, "grass_block", "oak_fence");
                for (int i = 0; i < 12; i++) put(rnd.nextInt(21) - 10, Y + 1, rnd.nextInt(21) - 10, "hay_block");
            }
            case HILL -> {
                floor(12, "grass_block", "spruce_fence");
                for (int layer = 0; layer < 4; layer++) {
                    int h = 4 - layer;
                    for (int x = -h; x <= h; x++) for (int z = -h; z <= h; z++)
                        put(x, Y + 1 + layer, z, layer == 3 ? "gold_block" : layer == 2 ? "yellow_concrete" : "stone_bricks");
                }
                put(0, Y + 5, 0, "air");
            }
            case DIAMONDS -> floor(12, "quartz_block", "cyan_stained_glass");
            case RACE -> {
                // an obstacle course along x from -20 to 20, run there (touch the far gold) and back:
                // stepping stones, ice before a wide gap, a staircase, soul sand and a wall with one door,
                // a gap to sprint-jump, fences with one opening each, a narrow zigzag
                int door = rnd.nextInt(5) - 2, fence1 = rnd.nextInt(5) - 2, fence2 = rnd.nextInt(5) - 2;
                for (int x = -20; x <= 20; x++) for (int z = -3; z <= 3; z++) {
                    if (Math.abs(z) == 3) {
                        put(x, Y, z, "white_concrete");
                        for (int y = Y + 1; y <= Y + 7; y++) put(x, y, z, "barrier");
                        continue;
                    }
                    String f = (x + z & 1) == 0 ? "lime_concrete" : "green_concrete";
                    if (x <= -18 || x >= 18) f = "gold_block";
                    else if (x == 0) f = "yellow_concrete";
                    else if (x == -16) f = z <= -1 ? "lime_terracotta" : null;
                    else if (x == -15 || x == -13 || x == -11) f = null;
                    else if (x == -14) f = z >= 1 ? "lime_terracotta" : null;
                    else if (x == -12) f = z == -1 || z == 0 ? "lime_terracotta" : null;
                    else if (x == -10 || x == -9) f = "packed_ice";
                    else if (x == -8 || x == -7) f = null;
                    else if (x >= -6 && x <= -2) {
                        int h = new int[]{1, 2, 2, 1, 0}[x + 6];
                        for (int y = Y; y < Y + h; y++) put(x, y, z, "green_concrete");
                        put(x, Y + h, z, "lime_concrete");
                        continue;
                    } else if (x == -1) f = "soul_sand";
                    else if (x == 3 || x == 4) f = null;
                    else if (x >= 12 && x <= 15) f = z == x - 14 || z == x - 13 ? "lime_terracotta" : null;
                    if (f != null) put(x, Y, z, f);
                    if (x == 1 && z != door) for (int y = Y + 1; y <= Y + 2; y++) put(x, y, z, "red_concrete");
                    // a connected fence (loose posts can be squeezed through), one opening in each
                    int gapZ = x == 7 ? fence1 : fence2;
                    if ((x == 7 || x == 10) && z != gapZ)
                        put(x, Y + 1, z, "oak_fence[north=" + (z - 1 >= -2 && z - 1 != gapZ) + ",south=" + (z + 1 <= 2 && z + 1 != gapZ) + "]");
                }
                for (int z = -3; z <= 3; z++) for (int y = Y + 1; y <= Y + 7; y++) {
                    put(-21, y, z, "barrier");
                    put(21, y, z, "barrier");
                }
            }
            case ARCHERY -> {
                floor(12, "smooth_stone", "white_concrete");
                // the targets sit in a real wall (they used to float in the air)
                for (int a = -11; a <= 11; a++) for (int y = Y + 1; y <= Y + 7; y++) for (int b : new int[]{-11, 11}) {
                    put(a, y, b, "white_concrete");
                    put(b, y, a, "white_concrete");
                }
            }
            case ANVILS -> floor(12, "polished_andesite", "cobblestone_wall");
            case COLORS -> {
                floor(12, "white_wool", "white_concrete");
                paintColors();
            }
            case DECAY -> {
                floor(12, "yellow_concrete", "white_concrete");
                // a second floor below: who falls through the first gets one more chance
                for (int x = -12; x <= 12; x++) for (int z = -12; z <= 12; z++) {
                    boolean edge = Math.abs(x) == 12 || Math.abs(z) == 12;
                    put(x, Y - 6, z, edge ? "white_concrete" : "orange_concrete");
                    if (edge) for (int y = Y - 5; y <= Y - 1; y++) put(x, y, z, "barrier");
                }
            }
            case MINING -> {
                for (int x = -12; x <= 12; x++) for (int z = -12; z <= 12; z++) {
                    boolean edge = Math.abs(x) == 12 || Math.abs(z) == 12;
                    if (edge) {
                        for (int y = Y - 3; y <= Y + 1; y++) put(x, y, z, "stone_bricks");
                        for (int y = Y + 2; y <= Y + 8; y++) put(x, y, z, "barrier");
                        continue;
                    }
                    put(x, Y - 3, z, "bedrock");
                    for (int y = Y - 2; y <= Y; y++) {
                        int r = rnd.nextInt(100);
                        put(x, y, z, rnd.nextInt(70) == 0 ? "tnt" : r < 3 ? "diamond_ore" : r < 9 ? "gold_ore" : r < 20 ? "iron_ore" : r < 38 ? "coal_ore" : "stone");
                    }
                }
            }
            case SNOWBALLS -> {
                floor(12, "snow_block", "packed_ice");
                // a few snow walls to hide behind
                for (int i = 0; i < 9; i++) {
                    int x = rnd.nextInt(17) - 8, z = rnd.nextInt(17) - 8;
                    boolean along = rnd.nextBoolean();
                    for (int k = -1; k <= 1; k++) for (int y = Y + 1; y <= Y + 2; y++) put(x + (along ? k : 0), y, z + (along ? 0 : k), "snow_block");
                }
            }
            case TOWER -> {
                floor(9, "grass_block", "oak_fence");
                // the wall goes as high as the tower, so a jump from the top can't land outside
                for (int a = -9; a <= 9; a++) for (int y = Y + 9; y <= Y + TOWER_STEPS + 3; y++) for (int b : new int[]{-9, 9}) {
                    put(a, y, b, "barrier");
                    put(b, y, a, "barrier");
                }
                for (int y = Y + 1; y <= Y + TOWER_STEPS; y++) put(0, y, 0, "quartz_pillar");
                // two stairs opposite each other, so they don't all queue for one step
                for (int i = 0; i < TOWER_STEPS; i++) for (int s = 0; s < 2; s++) {
                    double a = Math.toRadians(i * 30 + s * 180);
                    int x = (int) Math.round(Math.cos(a) * 4), z = (int) Math.round(Math.sin(a) * 4);
                    put(x, Y + 1 + i, z, WOOL[(i + s * 3) % WOOL.length] + "_concrete");
                }
                int top = Y + TOWER_STEPS + 1;
                for (int x = -2; x <= 2; x++) for (int z = -2; z <= 2; z++) put(x, top, z, "gold_block");
            }
            case MAZE -> buildMaze();
            case INFECTION -> {
                floor(12, "crimson_nylium", "red_nether_bricks");
                for (int i = 0; i < 7; i++) {
                    int x = rnd.nextInt(17) - 8, z = rnd.nextInt(17) - 8;
                    for (int dx = 0; dx <= 1; dx++) for (int dz = 0; dz <= 1; dz++) for (int y = Y + 1; y <= Y + 3; y++) put(x + dx, y, z + dz, "nether_bricks");
                }
            }
            default -> { if (m.trick()) tricks.build(m); else extras.build(m); }
        }
        dress(m);
    }

    /** Colours: the floor in 3x3 tiles of six wool colours (remembered, so the called one can stay). */
    private final int[][] tiles = new int[23][23];

    private void paintColors() {
        for (int tx = 0; tx < 8; tx++) for (int tz = 0; tz < 8; tz++) {
            int c = rnd.nextInt(WOOL.length);
            for (int dx = 0; dx < 3; dx++) for (int dz = 0; dz < 3; dz++) {
                int x = tx * 3 + dx, z = tz * 3 + dz;
                if (x > 22 || z > 22) continue;
                tiles[x][z] = c;
                put(x - 11, Y, z - 11, WOOL[c] + "_wool");
            }
        }
    }

    /** A maze of hedges (10 x 10 cells, depth-first), gold lying in it. */
    private void buildMaze() {
        for (int x = -10; x <= 10; x++) for (int z = -10; z <= 10; z++) {
            put(x, Y, z, "moss_block");
            put(x, Y + 1, z, "oak_leaves[persistent=true]");
            put(x, Y + 2, z, "oak_leaves[persistent=true]");
            put(x, Y + 3, z, "barrier");
        }
        boolean[][] seen = new boolean[10][10];
        java.util.ArrayDeque<int[]> stack = new java.util.ArrayDeque<>();
        stack.push(new int[]{rnd.nextInt(10), rnd.nextInt(10)});
        seen[stack.peek()[0]][stack.peek()[1]] = true;
        int[][] dirs = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
        while (!stack.isEmpty()) {
            int[] c = stack.peek();
            clearCell(c[0], c[1]);
            List<int[]> next = new ArrayList<>();
            for (int[] d : dirs) {
                int nx = c[0] + d[0], nz = c[1] + d[1];
                if (nx >= 0 && nz >= 0 && nx < 10 && nz < 10 && !seen[nx][nz]) next.add(new int[]{nx, nz, d[0], d[1]});
            }
            if (next.isEmpty()) {
                stack.pop();
                continue;
            }
            int[] n = next.get(rnd.nextInt(next.size()));
            seen[n[0]][n[1]] = true;
            // the wall between the two cells goes
            int wx = -9 + 2 * c[0] + n[2], wz = -9 + 2 * c[1] + n[3];
            for (int y = Y + 1; y <= Y + 3; y++) put(wx, y, wz, "air");
            stack.push(new int[]{n[0], n[1]});
        }
        // a few extra openings so it isn't one long corridor
        for (int i = 0; i < 12; i++) {
            int x = -8 + 2 * rnd.nextInt(9) + (rnd.nextBoolean() ? 1 : 0), z = -9 + 2 * rnd.nextInt(10);
            if (rnd.nextBoolean()) { int t = x; x = z; z = t; }
            if (Math.abs(x) < 10 && Math.abs(z) < 10) for (int y = Y + 1; y <= Y + 3; y++) put(x, y, z, "air");
        }
    }

    private void clearCell(int cx, int cz) {
        int x = -9 + 2 * cx, z = -9 + 2 * cz;
        for (int y = Y + 1; y <= Y + 3; y++) put(x, y, z, "air");
    }

    private Location mazeCell() {
        return new Location(world, -9 + 2 * rnd.nextInt(10) + 0.5, Y + 1, -9 + 2 * rnd.nextInt(10) + 0.5, rnd.nextFloat() * 360, 0);
    }

    /** Archery: a new target somewhere in the wall (about one in six is a gold one, worth more). */
    private void newTarget() {
        for (int attempt = 0; attempt < 20; attempt++) {
            int along = rnd.nextInt(19) - 9, side = rnd.nextBoolean() ? 11 : -11;
            boolean onX = rnd.nextBoolean();
            Block b = world.getBlockAt(onX ? side : along, Y + 2 + rnd.nextInt(5), onX ? along : side);
            if (b.getType() != Material.WHITE_CONCRETE) continue;
            b.setType(rnd.nextInt(6) == 0 ? Material.GOLD_BLOCK : Material.TARGET, false);
            return;
        }
    }

    void drop(Location at, Material m) {
        ItemStack it = new ItemStack(m);
        it.editMeta(meta -> meta.getPersistentDataContainer().set(dropKey, PersistentDataType.STRING, UUID.randomUUID().toString()));
        world.dropItem(at, it, d -> {
            d.setPickupDelay(5);
            d.setPersistent(false);
            d.setGlowing(m == Material.EMERALD || m == Material.GOLD_INGOT);
            d.setVelocity(new org.bukkit.util.Vector());
        });
    }

    // ---------------------------------------------------------------- items

    static ItemStack named(Material m, String name) {
        ItemStack it = new ItemStack(m);
        it.editMeta(meta -> {
            meta.displayName(Text.mm("<!italic>" + name));
            meta.setUnbreakable(true);
        });
        return it;
    }

    private void kit(Player p) {
        var inv = p.getInventory();
        inv.clear();
        switch (micro) {
            case SPLEEF -> {
                ItemStack s = named(Material.DIAMOND_SHOVEL, Lang.t(p, "pg.item.shovel"));
                s.editMeta(meta -> meta.addEnchant(Enchantment.EFFICIENCY, 5, true));
                inv.setItem(0, s);
            }
            case SUMO, HILL -> {
                ItemStack s = named(Material.STICK, Lang.t(p, "pg.item.stick"));
                s.editMeta(meta -> meta.addEnchant(Enchantment.KNOCKBACK, micro == Micro.SUMO ? 2 : 1, true));
                inv.setItem(0, s);
            }
            case ARCHERY -> {
                ItemStack bow = named(Material.BOW, Lang.t(p, "pg.item.bow"));
                bow.editMeta(meta -> meta.addEnchant(Enchantment.INFINITY, 1, true));
                inv.setItem(0, bow);
                inv.setItem(9, new ItemStack(Material.ARROW));
            }
            case MINING -> {
                ItemStack pick = named(Material.IRON_PICKAXE, Lang.t(p, "pg.item.pickaxe"));
                pick.editMeta(meta -> meta.addEnchant(Enchantment.EFFICIENCY, 3, true));
                inv.setItem(0, pick);
            }
            case SNOWBALLS -> inv.setItem(0, new ItemStack(Material.SNOWBALL, 16));
            default -> { if (micro.trick()) tricks.kit(p); else extras.kit(p); }
        }
    }

    // ---------------------------------------------------------------- game loop

    private void tick() {
        queue.removeIf(u -> Bukkit.getPlayer(u) == null);
        if (++clock % 10 == 0 && !queue.isEmpty()) updateQueueBar();
        switch (phase) {
            case IDLE -> {
                if (queue.size() >= MIN) {
                    phase = Phase.COUNTDOWN;
                    ticks = WAIT * 20;
                    for (Player p : online(queue)) Lang.msg(p, "queue.enough", WAIT);
                }
            }
            case COUNTDOWN -> {
                if (queue.size() < MIN) { phase = Phase.IDLE; return; }
                if (queue.size() >= MAX && ticks > 200) {
                    ticks = 200;
                    for (Player p : online(queue)) Lang.msg(p, "queue.full", 10);
                }
                if (--ticks <= 0) begin();
            }
            case INTRO -> {
                if (--ticks <= 0) { run(); return; }
                // the second half of the rules, and three ticks of the clock before it starts
                if (ticks == INTRO / 2) for (Player p : online(playing)) explain(p, 1);
                if (ticks <= 60 && ticks % 20 == 0) for (Player p : online(playing)) p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_HAT, 1f, 1.2f);
            }
            case RUN -> {
                runTick();
                float left = Math.max(0f, ticks / (float) (micro.seconds * 20));
                bars.values().forEach(b -> b.progress(left));
                if (ticks % 20 == 0) bars.forEach((l, b) -> b.name(Text.mm(Lang.t(l, "pg.bar", Lang.t(l, micro.key()), roundIndex + 1, plan.size(), ticks / 20))));
                // infection plays until the last survivor is caught (with two players there is one from the start)
                if (--ticks <= 0 || (micro.elimination && micro != Micro.INFECTION && in.size() <= 1 && playing.size() > 1) || in.isEmpty()
                        || finishLine() && finished.size() >= Math.min(3, playing.size()) || tricks.done()
                        // everybody else has gone home
                        || playing.size() + late.size() < Math.min(2, startedWith)) endMicro(true);
            }
            case OUTRO -> {
                if (--ticks <= 0) {
                    roundIndex++;
                    if (roundIndex >= plan.size() || playing.size() + late.size() < Math.min(2, startedWith)) end();
                    else intro();
                }
            }
            case END -> { if (--ticks <= 0) finish(); }
        }
    }

    private void begin() {
        playing.clear();
        points.clear();
        for (Player p : online(queue)) {
            if (playing.size() >= MAX) break;
            playing.add(p.getUniqueId());
            points.put(p.getUniqueId(), 0);
        }
        queue.removeAll(playing);
        for (Player p : online(playing)) queueBars.values().forEach(p::hideBossBar);
        updateQueueBar();
        startedWith = playing.size();
        plan.clear();
        voted.clear();
        plan.addAll(forced.isEmpty() ? pick() : forced);
        forced.clear();
        playing.forEach(vote::forget);
        roundIndex = 0;
        stadiumProps(true);
        for (Player p : online(playing)) {
            p.closeInventory();
            plugin.cosmetics().turnOff(p);
            p.getInventory().clear();
            p.showBossBar(bars.get(Lang.of(p)));
            p.showTitle(Title.title(Text.mm("<gradient:#ff5fd2:#ffd36a>" + PackIcons.title("PARTY GAMES")), Text.mm(Lang.t(p, "pg.howto", ROUNDS)),
                    Title.Times.times(Duration.ofMillis(300), Duration.ofSeconds(3), Duration.ofMillis(700))));
        }
        for (Player p : online(playing)) if (!voted.isEmpty()) Lang.msg(p, "pg.vote.result", String.join("<gray>, <white>", voted.stream().map(m -> Lang.t(p, m.key())).toList()));
        intro();
    }

    /**
     * The ten of this game: first what the players voted for, then none that needs more players, no two alike, nothing from the last game while there is anything
     * else, and never more than two eliminations in a row (or those who are out early would mostly watch).
     */
    private List<Micro> pick() {
        List<Micro> all = new ArrayList<>(List.of(Micro.values()));
        all.removeIf(m -> m.players > playing.size() && playing.size() >= MIN);
        Collections.shuffle(all, rnd);
        all.sort(java.util.Comparator.comparing(recent::contains));
        List<Micro> ten = new ArrayList<>();
        // what somebody asked for is played whatever it is like (when there are enough players for it)
        for (Micro m : vote.wanted(playing, rnd)) if (ten.size() < ROUNDS && all.contains(m)) ten.add(m);
        voted.addAll(ten);
        for (Micro m : all) {
            if (ten.size() >= ROUNDS || ten.contains(m) || Micro.ALIKE.stream().anyMatch(s -> s.contains(m) && ten.stream().anyMatch(s::contains))) continue;
            if (!m.elimination || ten.stream().filter(o -> o.elimination).count() < ROUNDS / 2) ten.add(m);
        }
        recent.clear();
        recent.addAll(ten);
        Collections.shuffle(ten, rnd);
        for (int tries = 0; tries < 100; tries++) {
            boolean fine = true;
            for (int i = 2; i < ten.size(); i++) fine &= !(ten.get(i).elimination && ten.get(i - 1).elimination && ten.get(i - 2).elimination);
            if (fine) break;
            Collections.shuffle(ten, rnd);
        }
        return ten;
    }

    private boolean last() { return plan.size() > 1 && roundIndex == plan.size() - 1; }

    /** The name of the game and one sentence of its rules (the whole text doesn't fit on the screen, it is in the chat). */
    private void explain(Player p, int part) {
        String[] how = Lang.t(p, micro.key() + ".how").split("(?<=[.!?]) ", 3);
        p.showTitle(Title.title(Text.mm((last() ? "<red><bold>×2 " : "") + "<gold><bold>" + Lang.t(p, micro.key())), Text.mm("<white>" + how[Math.min(part, how.length - 1)]),
                Title.Times.times(Duration.ofMillis(part == 0 ? 200 : 0), Duration.ofMillis(3000), Duration.ofMillis(300))));
    }

    /** The next microgame: built, everyone placed, its name and how it works on screen. */
    private void intro() {
        // who joined during the last microgame plays from now on
        for (UUID u : late) if (Bukkit.getPlayer(u) != null) {
            playing.add(u);
            points.putIfAbsent(u, 0);
        }
        late.clear();
        halfway.clear();
        micro = plan.get(roundIndex);
        phase = Phase.INTRO;
        ticks = INTRO;
        extras.reset();
        tricks.reset();
        score.clear();
        build(micro);
        in.clear();
        outRank.clear();
        lastOut = lastRank = 0;
        middle.clear();
        tntSafe.clear();
        leader = null;
        outOrder.clear();
        finished.clear();
        tnt.clear();
        decaying.clear();
        worth.clear();
        cycle = 0;
        List<Player> ps = online(playing);
        for (int i = 0; i < ps.size(); i++) {
            Player p = ps.get(i);
            in.add(p.getUniqueId());
            score.put(p.getUniqueId(), 0);
            p.getInventory().clear();
            p.setGlowing(false);
            p.getInventory().setHelmet(null);
            for (var e : p.getActivePotionEffects()) p.removePotionEffect(e.getType());
            p.setGameMode(micro == Micro.SPLEEF || micro == Micro.MINING || micro == Micro.MOLES || micro == Micro.SHAFT ? GameMode.SURVIVAL : GameMode.ADVENTURE);
            p.setFallDistance(0);
            p.teleport(spawn(p, i, ps.size()));
            explain(p, 0);
            if (last()) Lang.msg(p, "pg.double");
            Lang.msg(p, "pg.next", roundIndex + 1, plan.size(), Lang.t(p, micro.key()), Lang.t(p, micro.key() + ".how"));
            p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_BELL, 1f, 1.2f);
        }
        bars.forEach((l, b) -> {
            b.name(Text.mm(Lang.t(l, "pg.bar.ready", Lang.t(l, micro.key()))));
            b.progress(1f);
        });
    }

    private Location spawn(Player p, int i, int n) {
        if (micro == Micro.RACE) return new Location(world, -19.5, Y + 1, -2 + (i % 5) + 0.5, -90, 0);
        if (micro == Micro.MAZE) return mazeCell();
        Location special = micro.trick() ? tricks.spawn(p, i, n) : extras.spawn(i, n);
        if (special != null) return special;
        double r = switch (micro) {
            case SUMO -> 5.5;
            case HILL -> 10;
            case ARCHERY -> 3;
            case TOWER -> 6.5;
            default -> Math.max(extras.radius(), tricks.radius()) > 0 ? Math.max(extras.radius(), tricks.radius()) : 9;
        };
        double a = Math.PI * 2 * i / Math.max(1, n);
        int x = (int) Math.round(Math.cos(a) * r), z = (int) Math.round(Math.sin(a) * r);
        // random decorations (hay, snow walls, pillars) must not bury anyone
        put(x, Y + 1, z, "air");
        put(x, Y + 2, z, "air");
        float yaw = (float) Math.toDegrees(Math.atan2(x, -z));
        return new Location(world, x + 0.5, Y + 1, z + 0.5, yaw, 0);
    }

    private void run() {
        phase = Phase.RUN;
        ticks = micro.seconds * 20;
        for (Player p : online(playing)) {
            kit(p);
            p.showTitle(Title.title(Text.mm("<green><bold>GO!"), Component.empty(), Title.Times.times(Duration.ZERO, Duration.ofMillis(700), Duration.ofMillis(200))));
            p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_PLING, 1f, 2f);
        }
        if (micro == Micro.ANIMALS) for (int i = animalCap(); i > 0; i--) animal();
        if (micro == Micro.TNT) { tntFuse = TNT_FUSE; pickTnt(); }
        if (micro == Micro.ARCHERY) for (int i = 8 + playing.size() / 2; i > 0; i--) newTarget();
        if (micro == Micro.COLORS) cycleTicks = 60;
        if (micro == Micro.MAZE) {
            for (int i = 0; i < 30; i++) drop(mazeCell().add(0, 0.3, 0), Material.GOLD_NUGGET);
            for (int i = 0; i < 6; i++) drop(mazeCell().add(0, 0.3, 0), Material.GOLD_INGOT);
        }
        extras.run();
        tricks.run();
        if (micro == Micro.INFECTION) {
            List<UUID> list = new ArrayList<>(in);
            Collections.shuffle(list, rnd);
            for (int i = 0; i < Math.max(1, list.size() / 6) && i < list.size() - 1; i++) infect(Bukkit.getPlayer(list.get(i)), null);
        }
    }

    /** Below this height a player is out of the microgame (the second floor of the decaying floor is lower). */
    private int outBelow() {
        return micro == Micro.DECAY ? Y - 9 : Y - 3;
    }

    /**
     * Thrown off an arena with open edges: out in the air already, before they land on the scenery round it. Only the
     * middle of these arenas is ever played on.
     */
    private boolean overEdge(Location l) {
        return switch (micro) {
            case SPLEEF, SUMO, SWING, WAVE, BOXING, WIND -> l.getY() < Y - 0.5 || Math.max(Math.abs(l.getX() - 0.5), Math.abs(l.getZ() - 0.5)) > 14.6;
            default -> false;
        };
    }

    /** The races: the first ones over the line, on top or at the bottom. */
    private boolean finishLine() {
        return micro == Micro.RACE || micro == Micro.TOWER || micro == Micro.SUGAR || micro == Micro.SHAFT;
    }

    boolean finished(Player p) { return finished.contains(p.getUniqueId()); }

    /** Over the line: up to the gallery, and the others have not much time left. */
    void finish(Player p) {
        if (finished.contains(p.getUniqueId())) return;
        finished.add(p.getUniqueId());
        for (Player o : online(playing)) Lang.msg(o, "pg.race.finish", Disguise.shown(p), finished.size());
        Sfx.play(p, Sfx.ACHIEVEMENT, 0.8f, 1.4f);
        p.getInventory().clear();
        p.setGameMode(GameMode.ADVENTURE);
        p.teleport(gallery());
        p.setFallDistance(0);
        ticks = Math.min(ticks, 25 * 20);
    }

    /** Remembers when somebody went out. Out in the same moment is the same place; {@code apart}: one by one even so. */
    private void wentOut(UUID u, boolean apart) {
        if (outOrder.isEmpty() || apart || lastOut - ticks > 5) lastRank = outOrder.size();
        lastOut = ticks;
        outOrder.add(u);
        outRank.put(u, lastRank);
    }

    /** Infection: the player turns into a zombie and hunts the others (counted as out, but plays on). */
    private void infect(Player p, Player by) {
        if (p == null || !in.remove(p.getUniqueId())) return;
        wentOut(p.getUniqueId(), false);
        p.getInventory().setHelmet(new ItemStack(Material.ZOMBIE_HEAD));
        p.setGlowing(true);
        p.addPotionEffect(new org.bukkit.potion.PotionEffect(org.bukkit.potion.PotionEffectType.SPEED, 20 * 120, 0, false, false));
        p.showTitle(Title.title(Text.mm("<dark_green><bold>" + Lang.t(p, "pg.infect.title")), Text.mm(Lang.t(p, "pg.infect.sub")),
                Title.Times.times(Duration.ZERO, Duration.ofMillis(1500), Duration.ofMillis(300))));
        p.playSound(p.getLocation(), Sound.ENTITY_ZOMBIE_INFECT, 1f, 1f);
        if (by != null) {
            score.merge(by.getUniqueId(), 1, Integer::sum);
            for (Player o : online(playing)) Lang.msg(o, "pg.infect.msg", Disguise.shown(by), Disguise.shown(p), in.size());
        }
    }

    /** Colours: show the floor, call a colour, take the others away, a new floor - faster every time. */
    private void colorsTick() {
        if (--cycleTicks > 0) return;
        switch (cycle % 3) {
            case 0 -> {
                called = tiles[rnd.nextInt(23)][rnd.nextInt(23)];
                cycleTicks = Math.max(15, 60 - (cycle / 3) * 10);
                // later the word is written in another colour: the word is what counts
                String ink = WOOL_TAGS[cycle >= 12 ? rnd.nextInt(WOOL.length) : called];
                for (Player p : online(playing)) {
                    p.showTitle(Title.title(Text.mm(ink + "<bold>" + Lang.t(p, "pg.color." + WOOL_KEYS[called]).toUpperCase()), Component.empty(),
                            Title.Times.times(Duration.ZERO, Duration.ofMillis(cycleTicks * 50L), Duration.ofMillis(200))));
                    p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_PLING, 1f, 2f);
                    if (in.contains(p.getUniqueId())) for (int i = 0; i < 9; i++)
                        p.getInventory().setItem(i, new ItemStack(Material.valueOf(WOOL[called].toUpperCase() + "_WOOL")));
                }
            }
            case 1 -> {
                for (int x = 0; x < 23; x++) for (int z = 0; z < 23; z++) if (tiles[x][z] != called) put(x - 11, Y, z - 11, "air");
                for (Player p : online(playing)) p.playSound(p.getLocation(), Sound.BLOCK_GLASS_BREAK, 1f, 0.8f);
                cycleTicks = 40;
            }
            default -> {
                paintColors();
                for (Player p : online(in)) p.getInventory().clear();
                cycleTicks = 25;
            }
        }
        cycle++;
    }

    /**
     * The edge of the floor goes: after {@code afterSec}, every {@code everySec} one ring turns red and the red one
     * before it falls away, from size {@code from} down to {@code to}. So nobody can sit a round out at the edge.
     */
    void shrink(int afterSec, int everySec, int from, int to) {
        int since = micro.seconds * 20 - ticks - afterSec * 20;
        if (since < 0 || since % (everySec * 20) != 0) return;
        int edge = from - since / (everySec * 20);
        if (edge < to) return;
        boolean round = micro == Micro.SUMO;
        for (int x = -from; x <= from; x++) for (int z = -from; z <= from; z++) {
            Block b = world.getBlockAt(x, Y, z);
            if (b.getType().isAir()) continue;
            double d = round ? Math.hypot(x, z) : Math.max(Math.abs(x), Math.abs(z));
            if (d > edge) {
                b.setType(Material.AIR, false);
                // the ring's corner posts go with their floor
                for (int y = Y + 1; y <= Y + 2 && micro == Micro.BOXING; y++) world.getBlockAt(x, y, z).setType(Material.AIR, false);
            } else if (d > edge - 1) b.setType(Material.RED_CONCRETE, false);
        }
        for (Player p : online(in)) p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_BASS, 0.7f, 0.7f);
    }

    /** Decaying floor: what is stood on goes a moment later. */
    private void decayTick() {
        if (ticks > micro.seconds * 20 - 30) return;
        // in the second half the floors start going by themselves as well
        if (ticks < micro.seconds * 10 && ticks % 4 == 0) for (int y : new int[]{Y, Y - 6}) for (int i = 0; i < 2; i++) {
            long k = ((long) (rnd.nextInt(23) - 11 + 64) << 20) | ((long) y << 8) | (rnd.nextInt(23) - 11 + 64);
            decaying.putIfAbsent(k, ticks - 8);
        }
        for (Player p : online(in)) {
            Location l = p.getLocation();
            for (double[] o : new double[][]{{0, 0}, {0.3, 0.3}, {-0.3, 0.3}, {0.3, -0.3}, {-0.3, -0.3}}) {
                Block b = world.getBlockAt((int) Math.floor(l.getX() + o[0]), (int) Math.floor(l.getY() - 0.2), (int) Math.floor(l.getZ() + o[1]));
                if (b.getType().isAir() || b.getType() == Material.BARRIER || Math.abs(b.getX()) >= 12 || Math.abs(b.getZ()) >= 12) continue;
                long k = ((long) (b.getX() + 64) << 20) | ((long) (b.getY()) << 8) | (b.getZ() + 64);
                decaying.putIfAbsent(k, ticks - 8);
            }
        }
        for (var it = decaying.entrySet().iterator(); it.hasNext(); ) {
            var en = it.next();
            if (ticks > en.getValue()) continue;
            long k = en.getKey();
            int x = (int) (k >> 20) - 64, y = (int) ((k >> 8) & 0xFFF), z = (int) (k & 0xFF) - 64;
            Block b = world.getBlockAt(x, y, z);
            if (!b.getType().isAir()) {
                world.spawnParticle(Particle.BLOCK, b.getLocation().add(0.5, 0.5, 0.5), 6, 0.3, 0.3, 0.3, b.getBlockData());
                b.setType(Material.AIR, false);
            }
            it.remove();
        }
    }

    /** Anvils: more and more of them out of the sky; a red puff shows where each one lands. */
    private void anvilsTick() {
        // a falling anvil inside a player's box hits them (the vanilla hit only comes on landing)
        for (org.bukkit.entity.FallingBlock fb : world.getEntitiesByClass(org.bukkit.entity.FallingBlock.class)) {
            Location a = fb.getLocation();
            for (Player p : online(in)) {
                Location l = p.getLocation();
                if (Math.abs(a.getX() - l.getX()) < 0.8 && Math.abs(a.getZ() - l.getZ()) < 0.8 && a.getY() >= l.getY() - 0.2 && a.getY() <= l.getY() + 1.9) {
                    world.playSound(l, Sound.BLOCK_ANVIL_LAND, 1f, 1f);
                    fb.remove();
                    out(p);
                    break;
                }
            }
        }
        // the red mark stays under each anvil until it lands
        if (ticks % 4 == 0) for (org.bukkit.entity.FallingBlock fb : world.getEntitiesByClass(org.bukkit.entity.FallingBlock.class))
            world.spawnParticle(Particle.DUST, fb.getLocation().getX(), Y + 1.1, fb.getLocation().getZ(), 6, 0.3, 0, 0.3, 0, new Particle.DustOptions(org.bukkit.Color.RED, 1.2f));
        if (ticks % 10 != 0) return;
        int elapsed = micro.seconds * 20 - ticks;
        for (int i = 0; i < 2 + elapsed / 120; i++) anvil(rnd.nextInt(23) - 11, rnd.nextInt(23) - 11);
        // after a moment, whoever stands still gets one to themselves now and then
        if (elapsed > 100 && ticks % 40 == 0) for (Player p : online(in)) anvil(p.getLocation().getBlockX(), p.getLocation().getBlockZ());
    }

    private void anvil(int x, int z) {
        @SuppressWarnings("deprecation")
        org.bukkit.entity.FallingBlock fb = world.spawnFallingBlock(new Location(world, x + 0.5, Y + 22, z + 0.5), Material.ANVIL.createBlockData());
        fb.setDropItem(false);
        fb.setCancelDrop(true);
        fb.setHurtEntities(true);
        fb.setPersistent(false);
        fb.setVelocity(new org.bukkit.util.Vector(0, -0.6, 0));
    }

    private void runTick() {
        // out of the arena (or the race lane) = out of this microgame
        for (Player p : online(in)) {
            if (!isArena(p.getWorld())) continue;
            if (p.getLocation().getY() < outBelow() || overEdge(p.getLocation())) {
                if (micro == Micro.RACE) {
                    // a fall: back to the line they last started from
                    boolean back = halfway.contains(p.getUniqueId());
                    p.teleport(new Location(world, middle.contains(p.getUniqueId()) ? 0.5 : back ? 19.5 : -19.5, Y + 1, Math.max(-1.5, Math.min(2.5, p.getLocation().getZ())), back ? 90 : -90, 0));
                    p.setFallDistance(0);
                    p.playSound(p.getLocation(), Sound.ENTITY_PLAYER_HURT, 0.6f, 1f);
                } else if (micro == Micro.TOWER) {
                    // a tower has no way down but the ground: start the climb again
                    p.teleport(new Location(world, 6.5, Y + 1, 0.5, 90, 0));
                    p.setFallDistance(0);
                } else if (!(micro.trick() ? tricks.fall(p) : extras.fall(p))) out(p);
            }
        }
        switch (micro) {
            case SPLEEF -> shrink(25, 3, 13, 3);
            case SUMO -> shrink(15, 4, 9, 3);
            case ANIMALS -> animalsTick();
            case MAZE -> {
                // the gold keeps coming, or the maze is empty long before the time is up
                if (ticks % 20 == 0 && world.getEntitiesByClass(Item.class).size() < 45) {
                    drop(mazeCell().add(0, 0.3, 0), Material.GOLD_NUGGET);
                    if (ticks % 100 == 0) drop(mazeCell().add(0, 0.3, 0), Material.GOLD_INGOT);
                }
            }
            case HILL -> {
                if (ticks % 20 == 0) {
                    // alone on the top scores double, so there's a reason to push the others off
                    List<Player> top = online(in).stream().filter(p -> p.getLocation().clone().subtract(0, 0.2, 0).getBlock().getType() == Material.GOLD_BLOCK).toList();
                    for (Player p : top) {
                        score.merge(p.getUniqueId(), top.size() == 1 ? 2 : 1, Integer::sum);
                        Sfx.play(p, Sfx.COIN, 0.4f, top.size() == 1 ? 1.9f : 1.6f);
                        p.sendActionBar(Text.mm(Lang.t(p, top.size() == 1 ? "pg.hill.alone" : "pg.hill.score", score.get(p.getUniqueId()))));
                    }
                }
            }
            case DIAMONDS -> {
                // the rain follows the number of players (two used to wade through hundreds); the last 10 s pour
                boolean rush = ticks < 200;
                if (ticks % 6 == 0 && world.getEntitiesByClass(Item.class).size() < 150) for (int i = (1 + playing.size() / 4) * (rush ? 2 : 1); i > 0; i--) {
                    boolean emerald = rnd.nextInt(rush ? 4 : 10) == 0, coal = !emerald && rnd.nextInt(7) == 0;
                    ItemStack it = new ItemStack(emerald ? Material.EMERALD : coal ? Material.COAL : Material.DIAMOND);
                    it.editMeta(meta -> meta.getPersistentDataContainer().set(dropKey, PersistentDataType.STRING, UUID.randomUUID().toString()));
                    Location at = new Location(world, rnd.nextInt(21) - 10 + 0.5, Y + 8, rnd.nextInt(21) - 10 + 0.5);
                    world.dropItem(at, it, d -> {
                        d.setPickupDelay(5);
                        d.setPersistent(false);
                        d.setGlowing(emerald);
                    });
                }
                // coal doesn't stay lying about for ever, or in the end there would be no way through
                if (ticks % 20 == 0) for (Item it : world.getEntitiesByClass(Item.class)) if (it.getItemStack().getType() == Material.COAL && it.getTicksLived() > 160) it.remove();
            }
            case INFECTION -> {
                // the last zombie left the game: somebody else is one now
                if (in.size() > 1 && playing.stream().allMatch(in::contains)) infect(Bukkit.getPlayer(new ArrayList<>(in).get(rnd.nextInt(in.size()))), null);
            }
            case COLORS -> colorsTick();
            case DECAY -> decayTick();
            case ANVILS -> anvilsTick();
            case SNOWBALLS -> {
                if (ticks % 20 == 0) leader();
                if (ticks % 40 == 0) for (Player p : online(in)) {
                    ItemStack s = p.getInventory().getItem(0);
                    if (s == null || s.getType() != Material.SNOWBALL || s.getAmount() < 16) p.getInventory().setItem(0, new ItemStack(Material.SNOWBALL, 16));
                }
            }
            case TOWER -> {
                int top = Y + TOWER_STEPS + 2;
                for (Player p : online(in)) {
                    Location l = p.getLocation();
                    // the highest step reached ranks those who don't make it
                    score.merge(p.getUniqueId(), (int) (l.getY() - Y), Math::max);
                    if (finished.contains(p.getUniqueId()) || l.getY() < top - 0.3 || Math.abs(l.getX()) > 3 || Math.abs(l.getZ()) > 3) continue;
                    finish(p);
                }
            }
            case RACE -> {
                for (Player p : online(in)) {
                    UUID u = p.getUniqueId();
                    if (finished.contains(u)) continue;
                    double at = p.getLocation().getX();
                    if (at < 18 && p.getLocation().getY() > Y + 0.9 && (halfway.contains(u) ? at <= 0.9 : at >= 0.1) && middle.add(u)) Sfx.play(p, Sfx.PK_CHECKPOINT, 0.6f, 1.2f);
                    if (!halfway.contains(u)) {
                        if (p.getLocation().getX() >= 18) {
                            halfway.add(u);
                            middle.remove(u);
                            p.showTitle(Title.title(Component.empty(), Text.mm(Lang.t(p, "pg.race.half")), Title.Times.times(Duration.ZERO, Duration.ofMillis(1200), Duration.ofMillis(300))));
                            Sfx.play(p, Sfx.COIN, 0.8f, 1.4f);
                        }
                        continue;
                    }
                    if (p.getLocation().getX() > -18) continue;
                    finish(p);
                }
            }
            case TNT -> {
                // whoever had it went home
                if (tnt.isEmpty() && in.size() > 1) {
                    tntFuse = TNT_FUSE;
                    pickTnt();
                }
                if (--tntFuse <= 0) {
                    for (UUID u : new ArrayList<>(tnt)) {
                        Player p = Bukkit.getPlayer(u);
                        if (p == null) continue;
                        world.spawnParticle(Particle.EXPLOSION_EMITTER, p.getLocation(), 1);
                        world.playSound(p.getLocation(), Sound.ENTITY_GENERIC_EXPLODE, 1f, 1f);
                        out(p);
                    }
                    tnt.clear();
                    tntFuse = TNT_FUSE;
                    if (in.size() > 1) pickTnt();
                } else if (tntFuse % 20 == 0) {
                    for (Player p : online(tnt)) p.sendActionBar(Text.mm(Lang.t(p, "pg.tnt.you", tntFuse / 20)));
                    if (tntFuse <= 60) for (Player p : online(tnt)) p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_HAT, 1f, 2f);
                }
            }
            default -> { if (micro.trick()) tricks.tick(); else extras.tick(); }
        }
    }

    /** Snowballs: the one player with the most points glows. */
    private void leader() {
        int best = in.stream().mapToInt(u -> score.getOrDefault(u, 0)).max().orElse(0);
        List<UUID> top = in.stream().filter(u -> score.getOrDefault(u, 0) == best).toList();
        UUID now = best > 0 && top.size() == 1 ? top.getFirst() : null;
        if (Objects.equals(now, leader)) return;
        Player was = leader == null ? null : Bukkit.getPlayer(leader), is = now == null ? null : Bukkit.getPlayer(now);
        if (was != null) was.setGlowing(false);
        if (is != null) {
            is.setGlowing(true);
            is.sendActionBar(Text.mm(Lang.t(is, "pg.snow.lead")));
        }
        leader = now;
    }

    /** Animals in the pen at once: more with more players. */
    private int animalCap() {
        return Math.min(60, 30 + 2 * in.size());
    }

    /** One more animal, its worth above its head: rarer and quicker ones are worth more, the black sheep takes points. */
    private void animal() {
        int r = rnd.nextInt(100);
        // nobody catches the black ones, so they would slowly fill the pen
        if (r >= 92 && worth.values().stream().filter(v -> v < 0).count() >= 6) r = rnd.nextInt(92);
        int value = r < 24 ? 1 : r < 46 ? 2 : r < 66 ? 3 : r < 80 ? 4 : r < 89 ? 5 : r < 92 ? 10 : -5;
        Class<? extends Animals> type = switch (value) {
            case 1 -> Cow.class;
            case 2 -> Pig.class;
            case 3 -> Chicken.class;
            case 5 -> Rabbit.class;
            case 10 -> MushroomCow.class;
            default -> Sheep.class;
        };
        Location at = new Location(world, rnd.nextInt(21) - 10 + 0.5, Y + 1, rnd.nextInt(21) - 10 + 0.5, rnd.nextFloat() * 360, 0);
        if (!at.getBlock().getType().isAir()) at.add(0, 1, 0);
        String tag = value < 0 ? "<red><bold>" + value : value >= 10 ? "<gold><bold>+" + value : value >= 4 ? "<aqua><bold>+" + value : "<green><bold>+" + value;
        Animals a = world.spawn(at, type, c -> {
            c.setAdult();
            c.setPersistent(false);
            c.setRemoveWhenFarAway(false);
            c.customName(Text.mm(tag));
            c.setCustomNameVisible(true);
            if (c instanceof Sheep s) s.setColor(value < 0 ? org.bukkit.DyeColor.BLACK : org.bukkit.DyeColor.WHITE);
        });
        worth.put(a.getUniqueId(), value);
    }

    /** New animals keep coming, and they run from whoever gets close (the more they're worth, the harder). */
    private void animalsTick() {
        if (ticks % 10 != 0) return;
        for (int i = 0; i < 2 && worth.size() < animalCap(); i++) animal();
        List<Player> hunters = online(in);
        for (Animals a : world.getEntitiesByClass(Animals.class)) {
            Integer value = worth.get(a.getUniqueId());
            if (value == null || value < 0 || !a.isOnGround()) continue;
            Player near = null;
            double best = 16;
            for (Player p : hunters) {
                double d = p.getLocation().distanceSquared(a.getLocation());
                if (d < best) { best = d; near = p; }
            }
            if (near == null) continue;
            org.bukkit.util.Vector away = a.getLocation().toVector().subtract(near.getLocation().toVector()).setY(0);
            if (away.lengthSquared() < 0.01) continue;
            a.setVelocity(away.normalize().multiply(0.15 + Math.min(value, 5) * 0.05).setY(0.25));
        }
    }

    /** About a third of the players still in hold the TNT (so even a full arena is down to one in time). */
    private void pickTnt() {
        List<UUID> list = new ArrayList<>(in);
        Collections.shuffle(list, rnd);
        int n = Math.max(1, list.size() / 3);
        for (int i = 0; i < n && i < list.size() - 1; i++) giveTnt(Bukkit.getPlayer(list.get(i)));
    }

    private void giveTnt(Player p) {
        if (p == null) return;
        tnt.add(p.getUniqueId());
        p.getInventory().setHelmet(new ItemStack(Material.TNT));
        p.setGlowing(true);
        // the hunter has to be able to catch someone
        p.addPotionEffect(new org.bukkit.potion.PotionEffect(org.bukkit.potion.PotionEffectType.SPEED, 20 * 60, 0, false, false));
        p.showTitle(Title.title(Text.mm("<red><bold>TNT!"), Text.mm(Lang.t(p, "pg.tnt.got")), Title.Times.times(Duration.ZERO, Duration.ofMillis(800), Duration.ofMillis(200))));
        p.playSound(p.getLocation(), Sound.ENTITY_TNT_PRIMED, 1f, 1f);
    }

    private void takeTnt(Player p) {
        tnt.remove(p.getUniqueId());
        p.getInventory().setHelmet(null);
        p.setGlowing(false);
        p.removePotionEffect(org.bukkit.potion.PotionEffectType.SPEED);
    }

    void out(Player p) {
        UUID u = p.getUniqueId();
        if (!in.remove(u)) return;
        // in the lava the lowest are put out first, one after another
        wentOut(u, micro == Micro.LAVA);
        if (tnt.contains(u)) takeTnt(p);
        p.getInventory().clear();
        p.setFireTicks(0);
        p.setGlowing(false);
        for (var fx : p.getActivePotionEffects()) p.removePotionEffect(fx.getType());
        p.setGameMode(GameMode.ADVENTURE);
        p.teleport(gallery());
        p.setFallDistance(0);
        p.playSound(p.getLocation(), Sound.ENTITY_VILLAGER_HURT, 1f, 1f);
        p.showTitle(Title.title(Text.mm("<red><bold>" + Lang.t(p, "pg.out.title")), Text.mm(Lang.t(p, "pg.out.sub", in.size() + 1)),
                Title.Times.times(Duration.ZERO, Duration.ofMillis(1400), Duration.ofMillis(300))));
        for (Player o : online(playing)) Lang.msg(o, "pg.out", Disguise.shown(p), in.size());
    }

    /** Ranks everyone and hands out the points of this microgame. */
    private void endMicro(boolean award) {
        if (phase != Phase.RUN && phase != Phase.INTRO) return;
        phase = Phase.OUTRO;
        ticks = 80;
        for (Player p : online(tnt)) takeTnt(p);
        tnt.clear();
        extras.end();
        tricks.end();
        // ranking: the score (catches, seconds, race place) or how long they stayed in
        List<UUID> rank = new ArrayList<>(playing);
        Map<UUID, Integer> key = new HashMap<>();
        for (UUID u : rank) {
            int k;
            // infection: who infected others ranks higher among the infected
            if (micro == Micro.DODGE) k = tricks.rank(u, in.contains(u), outRank.getOrDefault(u, 0));
            else if (micro.elimination) k = in.contains(u) ? 1000 : outRank.getOrDefault(u, 0) + (micro == Micro.INFECTION || micro == Micro.BLIND ? 2 * score.getOrDefault(u, 0) : 0);
            else if (finishLine()) k = finished.contains(u) ? 1000 - finished.indexOf(u) : score.getOrDefault(u, 0);
            else k = score.getOrDefault(u, 0);
            key.put(u, k);
        }
        if (micro == Micro.RACE) for (UUID u : rank) {
            Player p = Bukkit.getPlayer(u);
            // progress: on the way there x + 20, on the way back 40 + how far back
            if (p != null && !finished.contains(u) && isArena(p.getWorld()))
                key.put(u, (int) Math.round(halfway.contains(u) ? 60 - p.getLocation().getX() : p.getLocation().getX() + 20));
        }
        rank.sort((a, b) -> key.get(b) - key.get(a));
        List<String> lines = new ArrayList<>();
        int place = 0, prevKey = Integer.MIN_VALUE, shown = 0;
        for (int i = 0; i < rank.size(); i++) {
            UUID u = rank.get(i);
            int k = key.get(u);
            if (k != prevKey) place = i;
            prevKey = k;
            int got = place < PLACE_POINTS.length ? PLACE_POINTS[place] : 1;
            // no points for standing about in a game of points (or for ending below zero)
            if (!micro.elimination && !finishLine() && k <= 0) got = 0;
            if (last()) got *= 2;
            if (award) points.merge(u, got, Integer::sum);
            Player o = Bukkit.getPlayer(u);
            if (shown++ < 3) lines.add((place + 1) + "|" + (o == null ? "?" : Disguise.shown(o)) + "|" + got);
            if (o != null && award) Lang.msg(o, "pg.got", got, points.get(u));
        }
        clearDrops();
        for (Player p : online(playing)) {
            p.getInventory().clear();
            p.setGlowing(false);
            p.setGameMode(GameMode.ADVENTURE);
            for (var fx : p.getActivePotionEffects()) p.removePotionEffect(fx.getType());
            if (!isArena(p.getWorld()) || PartyArt.far(p.getLocation().getX() - 0.5, p.getLocation().getZ() - 0.5) < PartyArt.RAIL) p.teleport(gallery());
            StringBuilder sb = new StringBuilder();
            for (String l : lines) {
                String[] s = l.split("\\|");
                sb.append(Lang.t(p, "pg.result.line", s[0], s[1], s[2])).append("\n");
            }
            Lang.msg(p, "pg.result", Lang.t(p, micro.key()));
            for (String l : sb.toString().split("\n")) if (!l.isBlank()) Text.msg(p, l);
            Sfx.play(p, Sfx.LEVELUP, 0.6f, 1.2f);
        }
    }

    private void clearDrops() {
        for (Entity e : world.getEntities()) if (e instanceof Item || e instanceof Animals) e.remove();
    }

    private void end() {
        phase = Phase.END;
        ticks = 100;
        micro = null;
        clearArena();
        int best = playing.stream().mapToInt(u -> points.getOrDefault(u, 0)).max().orElse(0);
        List<Player> winners = online(playing).stream().filter(p -> points.getOrDefault(p.getUniqueId(), 0) == best).toList();
        String names = String.join(", ", winners.stream().map(Disguise::shown).toList());
        for (Player p : online(playing)) {
            PlayerData d = plugin.data(p);
            int pts = points.getOrDefault(p.getUniqueId(), 0);
            d.pgGames++;
            d.pgPoints += pts;
            boolean won = winners.contains(p);
            p.showTitle(Title.title(Text.mm(won ? Lang.t(p, "bw.victory") : Lang.t(p, "pg.over")), Text.mm(Lang.t(p, "pg.winner", names, best)),
                    Title.Times.times(Duration.ofMillis(200), Duration.ofSeconds(3), Duration.ofMillis(600))));
            Lang.msg(p, "pg.final", names, best, pts);
            if (won) {
                d.pgWins++;
                plugin.reward(p, "pg-win", 10, startedWith >= 3 ? 120 : 40, 30, Lang.t(p, "reason.victory"));
                Sfx.play(p, Sfx.VICTORY);
            } else {
                plugin.reward(p, "pg-play", 30, 10 + 2L * Math.min(pts, 20), 5, Lang.t(p, "reason.participation"));
            }
        }
        plugin.dataStore().markDirty();
        if (!winners.isEmpty()) plugin.victory().winner(winners.get(0), "pg", 1, () -> ticks = 1);
    }

    private void finish() {
        List<Player> players = new ArrayList<>(online(playing));
        players.addAll(online(late));
        late.clear();
        playing.clear();
        in.clear();
        points.clear();
        phase = Phase.IDLE;
        stadiumProps(false);
        for (Player p : players) {
            bars.values().forEach(p::hideBossBar);
            p.setGlowing(false);
            plugin.lobby().sendToLobby(p, true);
        }
    }

    // ---------------------------------------------------------------- rules in the arena

    private boolean mine(Entity e) {
        return e.getWorld().equals(world);
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onDamage(EntityDamageEvent e) {
        if (!mine(e.getEntity())) return;
        // animals are caught with a punch
        if (e.getEntity() instanceof Animals c) {
            e.setCancelled(true);
            if (phase == Phase.RUN && micro == Micro.ANIMALS && e instanceof EntityDamageByEntityEvent be && be.getDamager() instanceof Player p && in.contains(p.getUniqueId())) {
                Integer value = worth.remove(c.getUniqueId());
                if (value == null) return;
                c.remove();
                world.spawnParticle(value < 0 ? Particle.LARGE_SMOKE : Particle.CLOUD, c.getLocation().add(0, 0.4, 0), 8, 0.2, 0.2, 0.2, 0.02);
                int s = score.merge(p.getUniqueId(), value, Integer::sum);
                if (value < 0) p.playSound(p.getLocation(), Sound.ENTITY_VILLAGER_NO, 1f, 0.8f);
                else p.playSound(p.getLocation(), Sound.ENTITY_CHICKEN_EGG, 1f, 1f + Math.min(value, 10) * 0.08f);
                p.sendActionBar(Text.mm(Lang.t(p, value < 0 ? "pg.animals.lost" : "pg.animals.got", Math.abs(value), s)));
            }
            return;
        }
        if (!(e.getEntity() instanceof Player victim)) return;
        // anvils: hit = out
        if (phase == Phase.RUN && micro == Micro.ANVILS && in.contains(victim.getUniqueId())
                && (e.getCause() == EntityDamageEvent.DamageCause.FALLING_BLOCK || e instanceof EntityDamageByEntityEvent ab && ab.getDamager() instanceof org.bukkit.entity.FallingBlock)) {
            e.setCancelled(true);
            world.playSound(victim.getLocation(), Sound.BLOCK_ANVIL_LAND, 1f, 1f);
            out(victim);
            return;
        }
        // infection: a zombie's hit turns a survivor
        if (phase == Phase.RUN && micro == Micro.INFECTION && e instanceof EntityDamageByEntityEvent ie && ie.getDamager() instanceof Player zombie
                && playing.contains(zombie.getUniqueId()) && !in.contains(zombie.getUniqueId()) && in.contains(victim.getUniqueId())) {
            e.setCancelled(true);
            infect(victim, zombie);
            return;
        }
        // the games in PartyMicros decide about punches themselves
        if (phase == Phase.RUN && e instanceof EntityDamageByEntityEvent me && me.getDamager() instanceof Player att && in.contains(att.getUniqueId())
                && in.contains(victim.getUniqueId()) && (micro.trick() ? tricks.melee(att, victim, e) : extras.melee(att, victim, e))) return;
        boolean hit = e instanceof EntityDamageByEntityEvent be && be.getDamager() instanceof Player;
        boolean pushing = phase == Phase.RUN && (micro == Micro.SUMO || micro == Micro.HILL || micro == Micro.TNT);
        if (hit && pushing && in.contains(victim.getUniqueId())) {
            Player attacker = (Player) ((EntityDamageByEntityEvent) e).getDamager();
            if (!in.contains(attacker.getUniqueId())) {
                e.setCancelled(true);
                return;
            }
            // a push, no damage
            e.setDamage(0);
            if (micro == Micro.TNT && tnt.contains(attacker.getUniqueId()) && !tnt.contains(victim.getUniqueId())
                    && tntSafe.getOrDefault(victim.getUniqueId(), Integer.MAX_VALUE) > ticks) {
                takeTnt(attacker);
                // a second and a half to get away, or the two of them just slap it to and fro
                tntSafe.put(attacker.getUniqueId(), ticks - 30);
                giveTnt(victim);
                for (Player o : online(playing)) Lang.msg(o, "pg.tnt.passed", Disguise.shown(attacker), Disguise.shown(victim));
            }
            return;
        }
        e.setCancelled(true);
    }

    /** While a microgame is being introduced the players stand still (they may look round). */
    @EventHandler(ignoreCancelled = true)
    public void onMove(org.bukkit.event.player.PlayerMoveEvent e) {
        if (phase != Phase.INTRO && !(phase == Phase.RUN && tricks.frozen(e.getPlayer())) || !mine(e.getPlayer()) || !in.contains(e.getPlayer().getUniqueId())) return;
        Location from = e.getFrom(), to = e.getTo();
        if (from.getX() == to.getX() && from.getZ() == to.getZ() && to.getY() <= from.getY()) return;
        Location stay = from.clone();
        stay.setYaw(to.getYaw());
        stay.setPitch(to.getPitch());
        e.setTo(stay);
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onBreak(BlockBreakEvent e) {
        if (!mine(e.getPlayer())) return;
        if (e.getPlayer().getGameMode() == GameMode.CREATIVE) return;
        if (phase == Phase.RUN && micro == Micro.SPLEEF && in.contains(e.getPlayer().getUniqueId()) && e.getBlock().getType() == Material.SNOW_BLOCK) {
            e.setDropItems(false);
            // every third block makes a snowball, and that breaks the snow it lands on
            Player p = e.getPlayer();
            if (score.merge(p.getUniqueId(), 1, Integer::sum) % 3 == 0) {
                ItemStack balls = p.getInventory().getItem(1);
                int n = balls == null ? 0 : balls.getAmount();
                if (n < 8) p.getInventory().setItem(1, new ItemStack(Material.SNOWBALL, n + 1));
            }
            return;
        }
        if (phase == Phase.RUN && in.contains(e.getPlayer().getUniqueId()) && tricks.digs(e.getPlayer(), e.getBlock())) {
            e.setDropItems(false);
            e.setExpToDrop(0);
            return;
        }
        if (phase == Phase.RUN && micro == Micro.MINING && in.contains(e.getPlayer().getUniqueId()) && e.getBlock().getY() >= Y - 2) {
            int worth = ore(e.getBlock().getType());
            if (worth >= 0) {
                e.setDropItems(false);
                e.setExpToDrop(0);
                if (e.getBlock().getType() == Material.TNT) worth = blast(e.getBlock());
                if (worth > 0) {
                    Player p = e.getPlayer();
                    int s = score.merge(p.getUniqueId(), worth, Integer::sum);
                    Sfx.play(p, Sfx.COIN, 0.6f, 0.8f + worth * 0.2f);
                    p.sendActionBar(Text.mm(Lang.t(p, "pg.diamonds.score", s)));
                }
                return;
            }
        }
        e.setCancelled(true);
    }

    /** What a block in the mine is worth, -1 when it can't be dug. */
    private static int ore(Material m) {
        return switch (m) {
            case COAL_ORE -> 1;
            case IRON_ORE -> 2;
            case GOLD_ORE -> 3;
            case DIAMOND_ORE -> 5;
            case STONE, TNT -> 0;
            default -> -1;
        };
    }

    /** TNT in the mine: everything around goes at once, and all the ore in it belongs to whoever dug it up. */
    private int blast(Block at) {
        int sum = 0;
        for (int dx = -2; dx <= 2; dx++) for (int dy = -2; dy <= 2; dy++) for (int dz = -2; dz <= 2; dz++) {
            Block b = at.getRelative(dx, dy, dz);
            if (dx * dx + dy * dy + dz * dz > 5 || b.getY() < Y - 2 || b.equals(at)) continue;
            int v = ore(b.getType());
            if (v < 0) continue;
            sum += v;
            b.setType(Material.AIR, false);
        }
        world.spawnParticle(Particle.EXPLOSION_EMITTER, at.getLocation().add(0.5, 0.5, 0.5), 1);
        world.playSound(at.getLocation(), Sound.ENTITY_GENERIC_EXPLODE, 0.8f, 1.2f);
        return sum;
    }

    /** Clicks on moles, a swing at the ball, shift on the rope: the games in PartyTricks decide. */
    @EventHandler
    public void onClick(org.bukkit.event.player.PlayerInteractEvent e) {
        if (phase != Phase.RUN || micro == null || !micro.trick() || !mine(e.getPlayer()) || !in.contains(e.getPlayer().getUniqueId())) return;
        if (e.getAction() == org.bukkit.event.block.Action.LEFT_CLICK_BLOCK && e.getClickedBlock() != null && tricks.click(e.getPlayer(), e.getClickedBlock())) e.setCancelled(true);
        // the barrels and the smoker are only for show
        if (e.getAction() == org.bukkit.event.block.Action.RIGHT_CLICK_BLOCK && e.getClickedBlock() != null && e.getClickedBlock().getType().isInteractable())
            e.setUseInteractedBlock(org.bukkit.event.Event.Result.DENY);
    }

    @EventHandler
    public void onSwing(org.bukkit.event.player.PlayerAnimationEvent e) {
        if (phase == Phase.RUN && micro != null && micro.trick() && mine(e.getPlayer()) && in.contains(e.getPlayer().getUniqueId())) tricks.swing(e.getPlayer());
    }

    @EventHandler
    public void onSneak(org.bukkit.event.player.PlayerToggleSneakEvent e) {
        if (e.isSneaking() && phase == Phase.RUN && micro != null && micro.trick() && mine(e.getPlayer()) && in.contains(e.getPlayer().getUniqueId())) tricks.sneak(e.getPlayer());
    }

    @EventHandler
    public void onPlace(BlockPlaceEvent e) {
        if (mine(e.getPlayer()) && e.getPlayer().getGameMode() != GameMode.CREATIVE) e.setCancelled(true);
    }

    @EventHandler
    public void onDrop(PlayerDropItemEvent e) {
        if (mine(e.getPlayer())) e.setCancelled(true);
    }

    @EventHandler
    public void onHunger(FoodLevelChangeEvent e) {
        if (mine(e.getEntity())) e.setCancelled(true);
    }

    @EventHandler
    public void onFish(org.bukkit.event.player.PlayerFishEvent e) {
        if (!mine(e.getPlayer())) return;
        if (phase == Phase.RUN) extras.fish(e);
        else e.setCancelled(true);
    }

    /** Chickens don't lay eggs all over the arena. */
    @EventHandler
    public void onAnimalDrop(org.bukkit.event.entity.EntityDropItemEvent e) {
        if (mine(e.getEntity()) && !(e.getEntity() instanceof Player)) e.setCancelled(true);
    }

    /** The TNT or zombie head can't be taken off, nothing moved about (their own inventory only: menus stay as they are). */
    @EventHandler
    public void onInventory(org.bukkit.event.inventory.InventoryClickEvent e) {
        if (mine(e.getWhoClicked()) && e.getWhoClicked().getGameMode() != GameMode.CREATIVE
                && e.getView().getTopInventory().getType() == org.bukkit.event.inventory.InventoryType.CRAFTING) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onPickup(EntityPickupItemEvent e) {
        if (!mine(e.getEntity())) return;
        e.setCancelled(true);
        if (!(e.getEntity() instanceof Player p) || phase != Phase.RUN || !in.contains(p.getUniqueId())) return;
        ItemStack it = e.getItem().getItemStack();
        if (!it.hasItemMeta() || !it.getItemMeta().getPersistentDataContainer().has(dropKey)) return;
        if (micro != Micro.DIAMONDS && micro != Micro.MAZE) {
            if (extras.pickup(p, it)) e.getItem().remove();
            return;
        }
        e.getItem().remove();
        if (it.getType() == Material.COAL) {
            int s = score.merge(p.getUniqueId(), -2, Integer::sum);
            p.playSound(p.getLocation(), Sound.ENTITY_VILLAGER_NO, 1f, 0.8f);
            p.sendActionBar(Text.mm(Lang.t(p, "pg.animals.lost", 2, s)));
            return;
        }
        boolean big = it.getType() == Material.EMERALD || it.getType() == Material.GOLD_INGOT;
        int s = score.merge(p.getUniqueId(), big ? 3 : 1, Integer::sum);
        Sfx.play(p, Sfx.COIN, 0.6f, big ? 0.8f : 1.5f);
        p.sendActionBar(Text.mm(Lang.t(p, "pg.diamonds.score", s)));
    }

    /** Archery targets and snowball hits. */
    @EventHandler
    public void onProjectile(org.bukkit.event.entity.ProjectileHitEvent e) {
        if (!mine(e.getEntity()) || phase != Phase.RUN || !(e.getEntity().getShooter() instanceof Player shooter) || !in.contains(shooter.getUniqueId())) return;
        if (micro.trick() ? tricks.projectile(shooter, e) : extras.projectile(shooter, e)) return;
        if (micro == Micro.SPLEEF) {
            Block b = e.getHitBlock();
            if (b == null || b.getType() != Material.SNOW_BLOCK) return;
            world.spawnParticle(Particle.BLOCK, b.getLocation().add(0.5, 1, 0.5), 10, 0.3, 0.2, 0.3, b.getBlockData());
            b.setType(Material.AIR, false);
            return;
        }
        if (micro == Micro.ARCHERY && e.getHitBlock() != null && (e.getHitBlock().getType() == Material.TARGET || e.getHitBlock().getType() == Material.GOLD_BLOCK)) {
            int value = e.getHitBlock().getType() == Material.GOLD_BLOCK ? 3 : 1;
            e.getHitBlock().setType(Material.WHITE_CONCRETE, false);
            e.getEntity().remove();
            newTarget();
            int s = score.merge(shooter.getUniqueId(), value, Integer::sum);
            shooter.playSound(shooter.getLocation(), Sound.ENTITY_ARROW_HIT_PLAYER, 1f, 1.2f);
            shooter.sendActionBar(Text.mm(Lang.t(shooter, "pg.diamonds.score", s)));
            return;
        }
        if (micro == Micro.ARCHERY) {
            e.getEntity().remove();
            return;
        }
        if (micro == Micro.SNOWBALLS && e.getHitEntity() instanceof Player victim && !victim.equals(shooter) && in.contains(victim.getUniqueId())) {
            int s = score.merge(shooter.getUniqueId(), victim.getUniqueId().equals(leader) ? 2 : 1, Integer::sum);
            shooter.playSound(shooter.getLocation(), Sound.ENTITY_ARROW_HIT_PLAYER, 0.8f, 1.5f);
            victim.playSound(victim.getLocation(), Sound.BLOCK_SNOW_BREAK, 1f, 1f);
            victim.setVelocity(victim.getVelocity().add(e.getEntity().getVelocity().normalize().multiply(0.35).setY(0.2)));
            shooter.sendActionBar(Text.mm(Lang.t(shooter, "pg.diamonds.score", s)));
        }
    }

    /** Anvils don't stay on the floor: they break where they land. */
    @EventHandler
    public void onLand(org.bukkit.event.entity.EntityChangeBlockEvent e) {
        // sheep don't eat the grass off the floor
        if (e.getEntity() instanceof Animals && mine(e.getEntity())) {
            e.setCancelled(true);
            return;
        }
        if (!(e.getEntity() instanceof org.bukkit.entity.FallingBlock fb) || !mine(fb)) return;
        e.setCancelled(true);
        world.spawnParticle(Particle.BLOCK, fb.getLocation(), 12, 0.3, 0.2, 0.3, Material.ANVIL.createBlockData());
        world.playSound(fb.getLocation(), Sound.BLOCK_ANVIL_LAND, 0.6f, 1f);
        fb.remove();
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        UUID u = e.getPlayer().getUniqueId();
        queue.remove(u);
        vote.forget(u);
        late.remove(u);
        if (playing.remove(u)) {
            in.remove(u);
            tnt.remove(u);
            e.getPlayer().setGlowing(false);
        }
    }
}
