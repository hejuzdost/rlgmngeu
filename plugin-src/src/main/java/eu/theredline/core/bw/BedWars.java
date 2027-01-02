package eu.theredline.core.bw;

import eu.theredline.core.Items;
import eu.theredline.core.Lang;
import eu.theredline.core.PlayerData;
import eu.theredline.core.RedlineCore;
import eu.theredline.core.Sidebar;
import eu.theredline.core.Text;
import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.block.Block;
import org.bukkit.command.CommandSender;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Fireball;
import org.bukkit.entity.Item;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.entity.TNTPrimed;
import org.bukkit.entity.TextDisplay;
import org.bukkit.entity.Villager;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockExplodeEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.entity.FoodLevelChangeEvent;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.CraftItemEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.event.player.PlayerBedEnterEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerItemConsumeEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.InventoryView;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.inventory.meta.LeatherArmorMeta;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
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
import java.util.Set;
import java.util.UUID;

/**
 * BedWars: Solos (8 teams of 1 on the eight-island maps), Duos (4 teams of 2) and Quads (4 teams of 4) on the
 * four-island maps. Protect your bed, break theirs. Every map is a BwLayout; only blocks placed during the round
 * can be broken, and the map resets afterwards. What makes it Redline's own (revs and drives, the Core, the Red Line)
 * is in {@link BwRedline}, the gadgets are in {@link BwGear}.
 */
public final class BedWars implements Listener, eu.theredline.core.Arena {
    public enum Phase { IDLE, COUNTDOWN, PLAYING, ENDING }

    static final Material[] PICKS = {null, Material.WOODEN_PICKAXE, Material.IRON_PICKAXE, Material.GOLDEN_PICKAXE, Material.DIAMOND_PICKAXE};
    static final Material[] AXES = {null, Material.WOODEN_AXE, Material.STONE_AXE, Material.IRON_AXE, Material.DIAMOND_AXE};
    private static final Material[] CURRENCY = {Material.IRON_INGOT, Material.GOLD_INGOT, Material.DIAMOND, Material.EMERALD};
    private static final int RESPAWN_SECONDS = 5;
    /** Players per team: 1 (Solos, 8 teams), 2 (Duos, 4 teams) or 4 (Quads, 4 teams); chosen in the compass. */
    private int teamSize = 2;
    private static final int BEDS_AT = 960, END_AT = 1380;
    /** Events: seconds into the round -> language key. */
    private static final int[] EVENT_AT = {240, 420, 600, 780, BEDS_AT, BwRedline.LINE_AT, END_AT};
    private static final String[] EVENT_KEY = {"bw.ev.diamond2", "bw.ev.emerald2", "bw.ev.diamond3", "bw.ev.emerald3", "bw.ev.beds", "bw.ev.line", "bw.ev.end"};

    /** Per-team upgrades and state. */
    static final class TeamState {
        boolean bed = true;
        boolean sharp, heal, heal2;
        int prot, haste, forge, feather, nitro;
        /** Plates on the bed (each stops one break), until when (seconds of the round) it is locked and the generator runs double. */
        int armour, lockedUntil, overdrive;
        /** The Core has brought the bed back already. */
        boolean revived;
        /** Traps waiting by the bed (set off one by one), when the next may go off. */
        final List<String> traps = new ArrayList<>();
        long trapReady;
    }

    private final RedlineCore plugin;
    private final BwShop shop = new BwShop(this);
    /** Bed guardians, kamikaze sheep, bridge builders and traps. */
    final BwExtras extras = new BwExtras(this);
    /** Revs and drives, the Core, the pads, the Red Line. */
    final BwRedline redline;
    final BwGear gear = new BwGear(this);
    private World world;
    private Phase phase = Phase.IDLE;
    private int countdown, elapsed, endTimer;

    private final LinkedHashSet<UUID> queue = new LinkedHashSet<>();
    private final Map<UUID, BwTeam> team = new LinkedHashMap<>();
    private final Set<UUID> alive = new HashSet<>();
    private final Map<UUID, Integer> respawning = new HashMap<>();
    private final Map<BwTeam, TeamState> teams = new EnumMap<>(BwTeam.class);
    private final Set<Long> placed = new HashSet<>();
    /** Water out of buckets in this round (and where it has run), and what stood where players built (sea, grass...). */
    private final Set<Long> water = new HashSet<>();
    private final Map<Long, org.bukkit.block.data.BlockData> was = new HashMap<>();
    private final Map<UUID, Integer> armor = new HashMap<>(), pick = new HashMap<>(), axe = new HashMap<>();
    private final Set<UUID> shears = new HashSet<>();
    private final Map<UUID, Integer> kills = new HashMap<>(), finals = new HashMap<>(), beds = new HashMap<>();
    private final Map<UUID, UUID> lastHit = new HashMap<>();
    private final Map<UUID, Long> lastHitAt = new HashMap<>();
    private final List<Entity> spawned = new ArrayList<>();
    private final Map<Lang.Language, List<TextDisplay>> genLabels = new EnumMap<>(Lang.Language.class);
    private final Map<Lang.Language, BossBar> queueBars = new EnumMap<>(Lang.Language.class);
    private final Map<UUID, Long> fireballs = new HashMap<>(), safeUntil = new HashMap<>();
    /** The damage being dealt right now is a gadget's, not a blow of the hand. */
    private boolean gadgetHit;

    private final int id;

    public BedWars(RedlineCore plugin, int id) {
        this.plugin = plugin;
        this.id = id;
        redline = new BwRedline(this);
        for (Lang.Language l : Lang.Language.values())
            queueBars.put(l, BossBar.bossBar(Component.empty(), 0f, BossBar.Color.YELLOW, BossBar.Overlay.PROGRESS));
    }

    public void start() {
        // at once while the server starts, one by one when a second server opens while people play
        List<java.util.function.Supplier<BwLayout>> older = BwLayout.loaders(plugin, id);
        for (int i = 0; i < older.size(); i++) {
            var one = older.get(i);
            if (id == 1 || i == 0) addMap(one.get());
            else Bukkit.getScheduler().runTaskLater(plugin, () -> addMap(one.get()), 20L * i);
        }
        useMap(0);
        // the Redline maps after them
        List<BwMaps.Kind> kinds = List.of(BwMaps.Kind.values());
        for (int i = 0; i < kinds.size(); i++) {
            BwMaps.Kind k = kinds.get(i);
            if (id == 1) addMap(k, BwMaps.of(k));
            else Bukkit.getScheduler().runTaskLaterAsynchronously(plugin, () -> {
                BwMaps m = BwMaps.of(k);
                Bukkit.getScheduler().runTask(plugin, () -> addMap(k, m));
            }, 20L * older.size() + 60L * i);
        }
        Bukkit.getScheduler().runTaskTimer(plugin, this::second, 20L, 20L);
        extras.start();
        redline.start();
        gear.start();
    }

    private void addMap(BwMaps.Kind k, BwMaps m) {
        try {
            addMap(BwLayout.redline(plugin, k, m, id));
        } catch (RuntimeException e) {
            plugin.getLogger().log(java.util.logging.Level.WARNING, "Could not load the BedWars map " + k.name, e);
        }
    }

    private void addMap(BwLayout l) {
        if (l == null) return;
        plugin.mapEdits().applyBw(l);
        maps.add(l);
        BwChunks.prepare(plugin, l);
    }

    // ---------------------------------------------------------------- for the extras

    int elapsed() { return elapsed; }

    /** Until the beds go for everybody the Core can still bring one back. */
    boolean bedsCanReturn() { return elapsed < BEDS_AT; }

    /** Damage by a gadget: counts for the kill, but does not turn the engine up. */
    void hurt(Player by, Player to, double damage) {
        if (!fighting(to)) return;
        gadgetHit = true;
        try {
            to.damage(damage, by);
        } finally {
            gadgetHit = false;
        }
        blame(by, to);
    }

    /** Throws an enemy; whoever falls into the void afterwards was thrown there by {@code by}. */
    void push(Player by, Player to, Vector v) {
        if (!fighting(to)) return;
        blame(by, to);
        if (!redline.running(to, BwRedline.Drive.TITAN)) to.setVelocity(v);
    }

    private void blame(Player by, Player to) {
        if (by.equals(to)) return;
        lastHit.put(to.getUniqueId(), by.getUniqueId());
        lastHitAt.put(to.getUniqueId(), System.currentTimeMillis());
    }

    /** The Core brought the bed back: it stands again and the mates who were out play on. */
    void reviveBed(BwTeam t) {
        state(t).bed = true;
        for (int[] half : new int[][]{layout.bases.get(t.ordinal()).bedHead(), layout.bases.get(t.ordinal()).bedFoot()}) {
            Block b = world.getBlockAt(half[0], half[1], half[2]);
            gear.scrap(b);
            placed.remove(key(b.getX(), b.getY(), b.getZ()));
            water.remove(key(b.getX(), b.getY(), b.getZ()));
        }
        layout.placeBed(t);
        for (Player p : online()) {
            if (teamOf(p) != t || !alive.add(p.getUniqueId())) continue;
            respawning.put(p.getUniqueId(), RESPAWN_SECONDS);
        }
        redline.looks();
    }

    RedlineCore plugin() { return plugin; }
    BwLayout layout() { return layout; }
    boolean inRound() { return phase == Phase.PLAYING; }
    /** In the round, alive and not waiting to respawn. */
    boolean fighting(Player p) { return phase == Phase.PLAYING && isPlaying(p) && alive.contains(p.getUniqueId()) && !respawning.containsKey(p.getUniqueId()); }
    List<Player> players() { return online(); }
    void track(Entity e) { spawned.add(e); }
    java.util.Set<BwTeam> teamsInGame() { return teams.keySet(); }
    boolean placedBlock(Block b) { return placed.contains(key(b.getX(), b.getY(), b.getZ())); }

    void markPlaced(Block b) { placed.add(key(b.getX(), b.getY(), b.getZ())); }

    /** Takes away a block a player placed (dragons smash through bridges); false for the map's own blocks. */
    boolean breakPlaced(Block b) {
        if (!placed.remove(key(b.getX(), b.getY(), b.getZ()))) return false;
        b.setType(Material.AIR, false);
        return true;
    }

    /** A block of a bridge: only into air and never on spawns or generators; players can break it again. */
    boolean placeBridge(Block b, Material m) {
        if (!b.getType().isAir() || protectedSpot(b.getLocation())) return false;
        b.setType(m, false);
        placed.add(key(b.getX(), b.getY(), b.getZ()));
        return true;
    }

    /** Players needed to start: Solos = 2, Duos = 4, Quads = 8 (two full teams). */
    private int min() { return 2 * teamSize; }
    /** Solos 8, Duos 8, Quads 16. */
    private int max() { return teamsFor(teamSize) * teamSize; }

    /** Solos are played on the eight-island maps, Duos and Quads on the four-island ones. */
    public static int teamsFor(int size) { return size == 1 ? 8 : 4; }

    public int mode() { return teamSize; }

    public boolean mode(int size) {
        if (size == teamSize) return true;
        if (size != 1 && size != 2 && size != 4 || !queue.isEmpty() || phase != Phase.IDLE) return false;
        teamSize = size;
        return true;
    }

    private final eu.theredline.core.MapVote votes = new eu.theredline.core.MapVote();

    public eu.theredline.core.MapVote votes() { return votes; }

    public java.util.Collection<UUID> voters() { return queue; }

    public String[] mapNames() { return pool().stream().map(l -> l.name).toArray(String[]::new); }

    public org.bukkit.Material[] mapIcons() { return pool().stream().map(l -> l.icon).toArray(org.bukkit.Material[]::new); }

    public static String modeName(int size) { return size == 1 ? "Solos" : size == 2 ? "Duos" : "Quads"; }

    public World world() { return world; }
    // ---------------------------------------------------------------- server (Arena)

    public int id() { return id; }
    public int waiting() { return queue.size(); }
    public boolean open() { return phase == Phase.IDLE || phase == Phase.COUNTDOWN; }
    @Override public int startsIn() { return phase == Phase.COUNTDOWN ? countdown : -1; }
    public int capacity() { return max(); }


    /** Every map of this server; the mode decides which of them can be played. */
    private final List<BwLayout> maps = new ArrayList<>();

    /** Every map of this server (the map editor lists them). */
    public List<BwLayout> maps() { return maps; }
    private BwLayout layout;
    private int mapIndex;

    /** The maps for the chosen mode (eight teams for Solos, four otherwise). */
    private List<BwLayout> pool() {
        List<BwLayout> out = maps.stream().filter(l -> l.teams() == teamsFor(teamSize)).toList();
        return out.isEmpty() ? maps : out;
    }

    private void useMap(int index) {
        List<BwLayout> pool = pool();
        mapIndex = index;
        BwLayout pick = pool.get(Math.floorMod(index, pool.size()));
        // a map still being pasted (first start) is skipped
        if (!pick.ready) pick = pool.stream().filter(l -> l.ready).findFirst().orElse(pick);
        layout = pick;
        world = layout.world;
    }

    /** The map being played, or the next one while players wait. */
    public String mapName() {
        if (phase == Phase.IDLE || phase == Phase.COUNTDOWN) return pool().get(Math.floorMod(votes.leader(pool().size(), mapIndex + 1, queue), pool().size())).name;
        return layout.name;
    }
    public boolean inQueue(Player p) { return queue.contains(p.getUniqueId()); }
    public boolean isPlaying(Player p) { return phase != Phase.IDLE && phase != Phase.COUNTDOWN && team.containsKey(p.getUniqueId()); }
    BwTeam teamOf(Player p) { return team.get(p.getUniqueId()); }
    TeamState state(BwTeam t) { return teams.computeIfAbsent(t, k -> new TeamState()); }
    public int pickTier(Player p) { return pick.getOrDefault(p.getUniqueId(), 0); }
    public int axeTier(Player p) { return axe.getOrDefault(p.getUniqueId(), 0); }

    public int playingCount() {
        return (phase == Phase.PLAYING || phase == Phase.ENDING ? team.size() : 0) + queue.size();
    }

    public String statusLine(Player viewer) {
        return switch (phase) {
            case IDLE -> Lang.t(viewer, "queue.status.idle", queue.size(), min());
            case COUNTDOWN -> Lang.t(viewer, "queue.status.countdown", countdown);
            case PLAYING, ENDING -> Lang.t(viewer, "queue.status.ingame", alive.size());
        };
    }

    /** Team chat: this player's team (themselves included), null in solo or when not playing. */
    public List<Player> chatTeam(Player p) {
        BwTeam t = teamOf(p);
        if (teamSize <= 1 || t == null || !isPlaying(p)) return null;
        return online().stream().filter(o -> teamOf(o) == t).toList();
    }

    /** The colour tag of the player's team for the team chat prefix. */
    public String chatColor(Player p) {
        BwTeam t = teamOf(p);
        return t == null ? "<gray>" : t.tag;
    }

    private List<Player> online() {
        return team.keySet().stream().map(Bukkit::getPlayer).filter(Objects::nonNull).toList();
    }

    private List<Player> queued() {
        return queue.stream().map(Bukkit::getPlayer).filter(Objects::nonNull).toList();
    }

    /** The game lobby sidebar: what the queue is doing, without player counts. */
    public String lobbyStatus(Player viewer) {
        return switch (phase) {
            case IDLE -> Lang.t(viewer, "wl.waiting");
            case COUNTDOWN -> Lang.t(viewer, "wl.starting", countdown);
            case PLAYING, ENDING -> Lang.t(viewer, "wl.running");
        };
    }

    // ---------------------------------------------------------------- queue

    public void join(Player p) {
        if (plugin.busy(p)) return;
        plugin.duels().leaveQueue(p);
        plugin.buildBattle().leaveQueue(p);
        plugin.pillars().leaveQueue(p);
        plugin.speedBuilders().leaveQueue(p);
        plugin.partyGames().leaveQueue(p);
        plugin.spy().leaveQueue(p);
        if (!plugin.lobby().isLobby(p.getWorld())) {
            Lang.msg(p, "queue.lobbyfirst");
            return;
        }
        if (!queue.add(p.getUniqueId())) {
            Lang.msg(p, "bw.already");
            return;
        }
        Lang.msg(p, "bw.joined", queue.size(), max());
        if (phase == Phase.PLAYING || phase == Phase.ENDING) Lang.msg(p, "queue.next");
        p.showBossBar(queueBars.get(Lang.of(p)));
        p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_PLING, 0.8f, 1.5f);
        plugin.gameLobby().enter(p);
        updateQueueBar();
    }

    // ---------------------------------------------------------------- team choice

    /** Team each queued player would like; honoured as long as the teams stay even. */
    private final Map<UUID, BwTeam> prefs = new HashMap<>();

    /** The team this player asked for (null = any). */
    public BwTeam pref(Player p) {
        return prefs.get(p.getUniqueId());
    }

    /** The game lobby's item for choosing the engine, and its menu. */
    public static ItemStack driveItem(Player p) {
        BwRedline.Drive d = BwRedline.drive(p);
        return Items.tag(BwRedline.model(Items.make(Material.PAPER, d.color + "<bold>" + BwRedline.t(p, "Motor: " + d.cs, "Engine: " + d.en) + " <gray>" + BwRedline.t(p, "(pravý klik)", "(right click)"),
                "<gray>" + BwRedline.t(p, "Co se stane, když ho v boji vytočíš", "What happens when you rev it up"), "<gray>" + BwRedline.t(p, "na maximum a zmáčkneš F.", "to the limit and press F.")), d.model), "bw_drive");
    }

    public static void driveMenu(Player p) {
        BwShop.drives(p, null);
    }

    public void teamMenu(Player p) {
        eu.theredline.core.Menu m = eu.theredline.core.Menu.paint(p, teamsFor(teamSize) / 2 + 1, Lang.t(p, "bw.pick.title"));
        int count = teamsFor(teamSize);
        for (int i = 0; i < count; i++) {
            BwTeam t = BwTeam.values()[i];
            long wanting = prefs.values().stream().filter(x -> x == t).count();
            ItemStack it = Items.make(t.wool(), t.tag + "<bold>" + Lang.t(p, t.key()), Lang.lines(p, "bw.pick.lore", wanting));
            if (prefs.get(p.getUniqueId()) == t) Items.glow(it);
            m.button(i / 2 * 9 + i % 2 * 5, i % 2 == 0 ? 5 : 4, t.paint(), it, e -> {
                prefs.put(p.getUniqueId(), t);
                p.closeInventory();
                p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_PLING, 0.8f, 1.4f);
                Lang.msg(p, "bw.pick.chosen", t.tag + Lang.t(p, t.key()));
                plugin.lobby().giveLobbyItems(p);
            });
        }
        m.button(count / 2 * 9, 9, eu.theredline.core.MenuPaint.GREY, eu.theredline.core.PackIcons.model(Items.make(Material.PAPER, Lang.t(p, "bw.pick.random")), "restart"), e -> {
            prefs.remove(p.getUniqueId());
            p.closeInventory();
            Lang.msg(p, "bw.pick.randomset");
            plugin.lobby().giveLobbyItems(p);
        });
        m.fill(Material.BLACK_STAINED_GLASS_PANE);
        p.openInventory(m.getInventory());
    }

    public void leaveQueue(Player p) {
        prefs.remove(p.getUniqueId());
        if (!queue.remove(p.getUniqueId())) return;
        queueBars.values().forEach(p::hideBossBar);
        Lang.msg(p, "bw.leftqueue");
        plugin.lobby().giveLobbyItems(p);
        plugin.gameLobby().exitIfIdle(p);
        updateQueueBar();
    }

    public void forceStart(CommandSender s) {
        if (phase == Phase.PLAYING || phase == Phase.ENDING) { Lang.msg(s, "queue.err.running"); return; }
        if (queue.isEmpty()) { Lang.msg(s, "bw.err.empty"); return; }
        startGame();
    }

    public void forceStop(CommandSender s) {
        if (phase != Phase.PLAYING) { Lang.msg(s, "queue.err.norun"); return; }
        endGame(null);
    }

    private void updateQueueBar() {
        queueBars.forEach((l, bar) -> {
            String text = switch (phase) {
                case COUNTDOWN -> Lang.t(l, "bw.bar.countdown", countdown, queue.size());
                case PLAYING, ENDING -> Lang.t(l, "bw.bar.inprogress", queue.size());
                default -> Lang.t(l, "bw.bar.waiting", queue.size(), min());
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
                    if (queue.size() >= max() && countdown > 10) {
                        countdown = 10;
                        for (Player p : queued()) Lang.msg(p, "queue.full", countdown);
                    }
                    countdown--;
                    if (countdown <= 5 && countdown > 0) {
                        for (Player p : queued()) {
                            p.showTitle(Title.title(Text.mm("<yellow>" + countdown), Text.mm(Lang.t(p, "bw.starting")),
                                    Title.Times.times(Duration.ZERO, Duration.ofMillis(1100), Duration.ZERO)));
                            eu.theredline.core.Sfx.play(p, eu.theredline.core.Sfx.TICK, 1f, countdown == 1 ? 1.3f : 1f);
                        }
                    }
                    if (countdown <= 0) startGame();
                }
            }
            case PLAYING -> playing();
            case ENDING -> { if (--endTimer <= 0) finish(); }
        }
        updateQueueBar();
    }

    private void playing() {
        elapsed++;
        generators();
        for (int i = 0; i < EVENT_AT.length; i++) {
            if (elapsed != EVENT_AT[i]) continue;
            String key = EVENT_KEY[i];
            for (Player p : online()) {
                p.showTitle(Title.title(Text.mm("<yellow><bold>" + Lang.t(p, key)), Component.empty(),
                        Title.Times.times(Duration.ofMillis(200), Duration.ofSeconds(2), Duration.ofMillis(500))));
                p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_PLING, 1f, 0.7f);
            }
            if (key.equals("bw.ev.line")) redline.line();
            else if (key.equals("bw.ev.beds")) {
                for (BwTeam t : teams.keySet()) breakBed(t, null);
                if (phase != Phase.PLAYING) return;
            } else if (key.equals("bw.ev.end")) {
                endGame(strongest());
                return;
            }
        }
        redline.second();
        // respawns
        for (var it = respawning.entrySet().iterator(); it.hasNext(); ) {
            var e = it.next();
            Player p = Bukkit.getPlayer(e.getKey());
            if (p == null) { it.remove(); continue; }
            int left = e.getValue() - 1;
            if (left <= 0) {
                it.remove();
                respawn(p);
            } else {
                e.setValue(left);
                p.showTitle(Title.title(Text.mm(Lang.t(p, "bw.died")), Text.mm(Lang.t(p, "bw.respawn.in", left)),
                        Title.Times.times(Duration.ZERO, Duration.ofMillis(1100), Duration.ZERO)));
            }
        }
        // team buffs
        for (Player p : online()) {
            BwTeam t = teamOf(p);
            if (t == null || !alive.contains(p.getUniqueId()) || respawning.containsKey(p.getUniqueId())) continue;
            TeamState s = state(t);
            if (s.haste > 0) p.addPotionEffect(new PotionEffect(PotionEffectType.HASTE, 60, s.haste - 1, true, false));
            if (s.heal && p.getWorld().equals(layout.world) && p.getLocation().distanceSquared(layout.spawn(t)) < 12 * 12)
                p.addPotionEffect(new PotionEffect(PotionEffectType.REGENERATION, 60, s.heal2 ? 1 : 0, true, false));
        }
        for (Player p : online()) sidebar(p);
    }

    // ---------------------------------------------------------------- generators

    private int nearby(Location at, Material m) {
        int n = 0;
        for (Entity e : at.getWorld().getNearbyEntities(at, 2, 2, 2)) if (e instanceof Item i && i.getItemStack().getType() == m) n += i.getItemStack().getAmount();
        return n;
    }

    private void drop(Location at, Material m, int cap) {
        if (nearby(at, m) >= cap) return;
        Item i = at.getWorld().dropItem(at, new ItemStack(m));
        i.setVelocity(new Vector());
        // generator loot stays until someone takes it (the game would delete items lying for 5 minutes)
        i.setUnlimitedLifetime(true);
    }

    private int tier(int firstUpgradeAt, int secondUpgradeAt) {
        return elapsed >= secondUpgradeAt ? 3 : elapsed >= firstUpgradeAt ? 2 : 1;
    }

    private void generators() {
        Set<BwTeam> here = java.util.EnumSet.noneOf(BwTeam.class);
        for (Player p : online()) here.add(teamOf(p));
        for (BwTeam t : teams.keySet()) {
            // nobody left to collect it
            if (!here.contains(t)) continue;
            Location g = layout.generator(t);
            int forge = state(t).forge;
            int iron = forge >= 4 ? 3 : forge >= 2 ? 2 : 1;
            int twice = state(t).overdrive > elapsed ? 2 : 1;
            for (int k = 0; k < twice; k++) {
                for (int i = 0; i < iron; i++) drop(g, Material.IRON_INGOT, 48 * twice);
                if (forge == 1 && elapsed % 2 == 0) drop(g, Material.IRON_INGOT, 48 * twice);
                if (elapsed % (forge >= 2 ? 4 : 6) == 0) drop(g, Material.GOLD_INGOT, 12 * twice);
                if (forge >= 3 && elapsed % 40 == 0) drop(g, Material.EMERALD, 2 * twice);
            }
        }
        int dt = tier(EVENT_AT[0], EVENT_AT[2]), et = tier(EVENT_AT[1], EVENT_AT[3]);
        int dEvery = dt == 3 ? 15 : dt == 2 ? 23 : 30, eEvery = et == 3 ? 30 : et == 2 ? 45 : 60;
        for (int[] d : layout.diamonds) if (elapsed % dEvery == 0) drop(layout.drop(d), Material.DIAMOND, 4);
        for (int[] e : layout.emeralds) if (elapsed % eEvery == 0) drop(layout.drop(e), Material.EMERALD, 2);
        // labels above the diamond/emerald generators
        genLabels.forEach((l, list) -> {
            for (int i = 0; i < list.size(); i++) {
                boolean dia = i < layout.diamonds.size();
                int every = dia ? dEvery : eEvery, t = dia ? dt : et;
                int left = every - (elapsed % every);
                String name = dia ? "<aqua><bold>" + Lang.t(l, "bw.cur.diamond").toUpperCase() : "<green><bold>" + Lang.t(l, "bw.cur.emerald").toUpperCase();
                list.get(i).text(Text.mm(name + "</bold>\n<yellow>" + Lang.t(l, "bw.gen.tier", "I".repeat(t)) + "\n<gray>" + Lang.t(l, "bw.gen.next", left)));
            }
        });
    }

    // ---------------------------------------------------------------- round

    private void startGame() {
        List<Player> ps = new ArrayList<>(queued().stream().sorted(eu.theredline.core.Vip.QUEUE).limit(max()).toList());
        if (ps.isEmpty()) {
            phase = Phase.IDLE;
            return;
        }
        resetMap();
        useMap(votes.winner(pool().size(), mapIndex + 1, queue));
        // the voted map gets its beds back and is cleared too: the reset above was for the map played before, and a
        // round cut short (a restart, a crash) left this one with broken beds and loose items
        resetMap();
        votes.clear();
        team.clear();
        alive.clear();
        teams.clear();
        armor.clear();
        pick.clear();
        axe.clear();
        shears.clear();
        kills.clear();
        finals.clear();
        beds.clear();
        respawning.clear();
        lastHit.clear();
        lastHitAt.clear();
        safeUntil.clear();
        fireballs.clear();
        Collections.shuffle(ps);
        int teamCount = Math.max(2, Math.min(layout.teams(), (ps.size() + teamSize - 1) / teamSize));
        // wishes first (no team may get more than its fair share), then everyone else fills the smallest team
        int cap = (ps.size() + teamCount - 1) / teamCount;
        Map<BwTeam, Integer> size = new EnumMap<>(BwTeam.class);
        Map<UUID, BwTeam> chosen = new HashMap<>();
        List<Player> rest = new ArrayList<>();
        // VIP+ wishes first, then VIP, then everyone else
        for (Player p : ps.stream().sorted(eu.theredline.core.Vip.QUEUE).toList()) {
            BwTeam want = prefs.get(p.getUniqueId());
            if (want != null && want.ordinal() < teamCount && size.getOrDefault(want, 0) < cap) {
                chosen.put(p.getUniqueId(), want);
                size.merge(want, 1, Integer::sum);
            } else rest.add(p);
        }
        for (Player p : rest) {
            BwTeam best = BwTeam.values()[0];
            for (int i = 0; i < teamCount; i++) if (size.getOrDefault(BwTeam.values()[i], 0) < size.getOrDefault(best, 0)) best = BwTeam.values()[i];
            chosen.put(p.getUniqueId(), best);
            size.merge(best, 1, Integer::sum);
        }
        for (int i = 0; i < ps.size(); i++) {
            Player p = ps.get(i);
            BwTeam t = chosen.get(p.getUniqueId());
            prefs.remove(p.getUniqueId());
            queue.remove(p.getUniqueId());
            queueBars.values().forEach(p::hideBossBar);
            team.put(p.getUniqueId(), t);
            alive.add(p.getUniqueId());
            state(t);
        }
        // beds of empty teams are removed so nobody farms them
        for (BwTeam t : BwTeam.values()) if (!teams.containsKey(t)) layout.removeBed(t);
        phase = Phase.PLAYING;
        elapsed = 0;
        spawnShopsAndLabels();
        redline.begin();
        for (Player p : ps) {
            BwTeam t = teamOf(p);
            p.closeInventory();
            plugin.cosmetics().stopMorph(p);
            p.teleport(layout.spawn(t));
            p.setGameMode(GameMode.SURVIVAL);
            p.setInvulnerable(false);
            p.setAllowFlight(false);
            p.setFlying(false);
            heal(p);
            kit(p);
            plugin.names().setGameTag(p, t.letter() + " ", t.color);
            genLabels.forEach((l, list) -> list.forEach(d -> {
                if (l == Lang.of(p)) p.showEntity(plugin, d);
                else p.hideEntity(plugin, d);
            }));
            String tn = t.tag + "<bold>" + Lang.t(p, t.key());
            p.showTitle(Title.title(Text.mm("<yellow>" + eu.theredline.core.PackIcons.title("BEDWARS")), Text.mm(Lang.t(p, "bw.youare", tn)),
                    Title.Times.times(Duration.ofMillis(300), Duration.ofSeconds(3), Duration.ofMillis(800))));
            Lang.msg(p, "bw.howto");
            Lang.msg(p, "bw.howto.redline", BwRedline.t(p, BwRedline.drive(p).cs, BwRedline.drive(p).en));
            if (teamSize > 1) Lang.msg(p, "chat.team.hint");
            eu.theredline.core.Sfx.play(p, eu.theredline.core.Sfx.START_BEDWARS);
        }
    }

    private void spawnShopsAndLabels() {
        for (Entity e : spawned) e.remove();
        spawned.clear();
        extras.reset();
        genLabels.clear();
        for (BwTeam t : teams.keySet()) {
            // a team mate's bought keeper mob, else the villagers
            List<Player> mates = new ArrayList<>();
            for (Player p : online()) if (teamOf(p) == t) mates.add(p);
            org.bukkit.entity.EntityType type = BwNpcs.forTeam(mates);
            spawned.add(keeper(layout.shop(t), "<yellow><bold>SHOP • OBCHOD", Villager.Profession.WEAPONSMITH, "bw_shop", type));
            spawned.add(keeper(layout.upgrades(t), "<aqua><bold>UPGRADES • VYLEPŠENÍ", Villager.Profession.LIBRARIAN, "bw_upgrades", type));
        }
        for (Lang.Language l : Lang.Language.values()) {
            List<TextDisplay> list = new ArrayList<>();
            List<int[]> gens = new ArrayList<>(layout.diamonds);
            gens.addAll(layout.emeralds);
            for (int[] g : gens) {
                TextDisplay d = world.spawn(layout.drop(g).add(0, 2.7, 0), TextDisplay.class, x -> {
                    x.setBillboard(Display.Billboard.CENTER);
                    x.setPersistent(false);
                    x.setVisibleByDefault(false);
                    x.setBackgroundColor(Color.fromARGB(0, 0, 0, 0));
                    x.setShadowed(true);
                });
                list.add(d);
                spawned.add(d);
            }
            genLabels.put(l, list);
        }
    }

    /** A shop keeper: the villager, or the mob a team mate chose (it stands still and can't be hurt either). */
    private org.bukkit.entity.LivingEntity keeper(Location at, String name, Villager.Profession prof, String tag, org.bukkit.entity.EntityType type) {
        if (type == null || type.getEntityClass() == null) return villager(at, name, prof, tag);
        org.bukkit.entity.Entity e = world.spawnEntity(at, type);
        if (!(e instanceof org.bukkit.entity.LivingEntity le)) {
            e.remove();
            return villager(at, name, prof, tag);
        }
        if (le instanceof org.bukkit.entity.Mob mob) mob.setAI(false);
        if (le instanceof org.bukkit.entity.Ageable a) a.setAdult();
        le.setInvulnerable(true);
        le.setSilent(true);
        le.setPersistent(false);
        le.setCollidable(false);
        le.setRemoveWhenFarAway(false);
        le.setRotation(at.getYaw(), 0);
        le.customName(Text.mm(name));
        le.setCustomNameVisible(true);
        le.addScoreboardTag(tag);
        return le;
    }

    private Villager villager(Location at, String name, Villager.Profession prof, String tag) {
        return world.spawn(at, Villager.class, v -> {
            v.setAI(false);
            v.setInvulnerable(true);
            v.setSilent(true);
            v.setPersistent(false);
            v.setCollidable(false);
            v.setProfession(prof);
            v.setVillagerType(Villager.Type.TAIGA);
            v.customName(Text.mm(name));
            v.setCustomNameVisible(true);
            v.addScoreboardTag(tag);
        });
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

    // ---------------------------------------------------------------- equipment

    private ItemStack leather(Material m, BwTeam t) {
        ItemStack it = new ItemStack(m);
        LeatherArmorMeta lm = (LeatherArmorMeta) it.getItemMeta();
        lm.setColor(t.armor);
        lm.setUnbreakable(true);
        it.setItemMeta(lm);
        return it;
    }

    private void kit(Player p) {
        PlayerInventory inv = p.getInventory();
        inv.clear();
        BwTeam t = teamOf(p);
        inv.setItem(0, swordItem(t, Material.WOODEN_SWORD));
        if (pickTier(p) > 0) inv.addItem(tool(PICKS, pickTier(p)));
        if (axeTier(p) > 0) inv.addItem(tool(AXES, axeTier(p)));
        if (shears.contains(p.getUniqueId())) inv.addItem(Items.unbreakable(new ItemStack(Material.SHEARS)));
        armorUp(p);
    }

    private static ItemStack tool(Material[] tiers, int tier) {
        ItemStack tool = Items.unbreakable(new ItemStack(tiers[tier]));
        tool.addUnsafeEnchantment(Enchantment.EFFICIENCY, tier >= 3 ? 2 : 1);
        return tool;
    }

    private ItemStack swordItem(BwTeam t, Material m) {
        ItemStack s = Items.unbreakable(new ItemStack(m));
        if (state(t).sharp) s.addUnsafeEnchantment(Enchantment.SHARPNESS, 1);
        return s;
    }

    private void armorUp(Player p) {
        BwTeam t = teamOf(p);
        int tier = armor.getOrDefault(p.getUniqueId(), 0);
        PlayerInventory inv = p.getInventory();
        ItemStack[] set = {leather(Material.LEATHER_HELMET, t), leather(Material.LEATHER_CHESTPLATE, t),
                tier == 0 ? leather(Material.LEATHER_LEGGINGS, t) : Items.unbreakable(new ItemStack(new Material[]{null, Material.CHAINMAIL_LEGGINGS, Material.IRON_LEGGINGS, Material.DIAMOND_LEGGINGS}[tier])),
                tier == 0 ? leather(Material.LEATHER_BOOTS, t) : Items.unbreakable(new ItemStack(new Material[]{null, Material.CHAINMAIL_BOOTS, Material.IRON_BOOTS, Material.DIAMOND_BOOTS}[tier]))};
        int prot = state(t).prot;
        for (ItemStack it : set) if (prot > 0) it.addUnsafeEnchantment(Enchantment.PROTECTION, prot);
        if (state(t).feather > 0) set[3].addUnsafeEnchantment(Enchantment.FEATHER_FALLING, state(t).feather * 2);
        inv.setHelmet(set[0]);
        inv.setChestplate(set[1]);
        inv.setLeggings(set[2]);
        inv.setBoots(set[3]);
    }

    boolean giveSword(Player p, Material m) {
        PlayerInventory inv = p.getInventory();
        // the same sword or a better one is in the inventory: the money stays
        List<Material> order = List.of(Material.STONE_SWORD, Material.IRON_SWORD, Material.DIAMOND_SWORD);
        for (int i = order.indexOf(m); i < order.size(); i++) if (inv.contains(order.get(i))) {
            Lang.msg(p, "bw.shop.owned");
            return false;
        }
        // the new one takes the place of the weaker one
        int slot = -1;
        for (int i = 0; i < inv.getSize(); i++) {
            ItemStack it = inv.getItem(i);
            if (it == null || it.getType() != Material.WOODEN_SWORD && !order.subList(0, order.indexOf(m)).contains(it.getType())) continue;
            inv.setItem(i, null);
            if (slot < 0) slot = i;
        }
        if (slot >= 0) inv.setItem(slot, swordItem(teamOf(p), m));
        else inv.addItem(swordItem(teamOf(p), m)).values().forEach(x -> p.getWorld().dropItem(p.getLocation(), x));
        return true;
    }

    boolean upgradeArmor(Player p, int tier) {
        if (armor.getOrDefault(p.getUniqueId(), 0) >= tier) {
            Lang.msg(p, "bw.shop.owned");
            return false;
        }
        armor.put(p.getUniqueId(), tier);
        armorUp(p);
        return true;
    }

    boolean upgradeTool(Player p, boolean isPick) {
        Map<UUID, Integer> map = isPick ? pick : axe;
        Material[] tiers = isPick ? PICKS : AXES;
        int now = map.getOrDefault(p.getUniqueId(), 0);
        if (now >= 4) return false;
        PlayerInventory inv = p.getInventory();
        int slot = now > 0 ? inv.first(tiers[now]) : -1;
        if (now > 0) inv.remove(tiers[now]);
        map.put(p.getUniqueId(), now + 1);
        if (slot >= 0) inv.setItem(slot, tool(tiers, now + 1));
        else inv.addItem(tool(tiers, now + 1)).values().forEach(x -> p.getWorld().dropItem(p.getLocation(), x));
        return true;
    }

    boolean giveShears(Player p) {
        if (!shears.add(p.getUniqueId())) {
            Lang.msg(p, "bw.shop.owned");
            return false;
        }
        p.getInventory().addItem(Items.unbreakable(new ItemStack(Material.SHEARS)));
        return true;
    }

    /** After a Sharpness/Protection upgrade: update swords and armor of the whole team. */
    void refreshTeamGear(BwTeam t) {
        for (Player p : online()) {
            if (teamOf(p) != t || !alive.contains(p.getUniqueId())) continue;
            armorUp(p);
            for (ItemStack it : p.getInventory().getContents()) {
                if (it != null && it.getType().name().endsWith("_SWORD") && state(t).sharp) it.addUnsafeEnchantment(Enchantment.SHARPNESS, 1);
            }
        }
    }

    void teamMessage(BwTeam t, String key, String player, String upgKey) {
        for (Player p : online()) if (teamOf(p) == t) Lang.msg(p, key, player, Lang.t(p, upgKey));
    }

    // ---------------------------------------------------------------- beds, deaths, winning

    private void removeBed(BwTeam t) {
        layout.removeBed(t);
    }

    private BwTeam bedOwner(Block b) {
        for (BwTeam t : BwTeam.values()) if (layout.isBed(t, b.getX(), b.getY(), b.getZ())) return t;
        return null;
    }

    private void breakBed(BwTeam t, Player breaker) {
        TeamState s = state(t);
        if (!s.bed) return;
        s.bed = false;
        s.armour = 0;
        removeBed(t);
        redline.looks();
        world.strikeLightningEffect(layout.bed(t));
        if (breaker != null) {
            redline.gain(breaker, 50);
            beds.merge(breaker.getUniqueId(), 1, Integer::sum);
            plugin.gameCoins(breaker, 25, Lang.t(breaker, "bw.reason.bed"));
        }
        for (Player p : online()) {
            String tn = t.tag + "<bold>" + Lang.t(p, t.key());
            p.playSound(p.getLocation(), teamOf(p) == t ? Sound.ENTITY_WITHER_DEATH : Sound.ENTITY_ENDER_DRAGON_GROWL, 0.5f, 1.2f);
            if (teamOf(p) == t) {
                p.showTitle(Title.title(Text.mm(Lang.t(p, "bw.bed.lost.title")), Text.mm(Lang.t(p, bedsCanReturn() && !s.revived ? "bw.bed.lost.core" : "bw.bed.lost.sub")),
                        Title.Times.times(Duration.ofMillis(200), Duration.ofSeconds(3), Duration.ofMillis(800))));
            }
            Lang.msg(p, breaker == null ? "bw.bed.gone" : "bw.bed.broken", tn, breaker == null ? "" : eu.theredline.core.Disguise.shown(breaker));
        }
        checkWin();
    }

    /** A break that the plates or the Mechanic's lock stop; true = the bed holds. */
    private boolean bedHolds(BwTeam t, Player by) {
        TeamState s = state(t);
        boolean locked = s.lockedUntil > elapsed;
        if (!locked && s.armour <= 0) return false;
        if (!locked) s.armour--;
        Location b = layout.bed(t);
        world.playSound(b, Sound.ITEM_SHIELD_BREAK, 1.5f, 0.8f);
        world.spawnParticle(Particle.CRIT, b.clone().add(0, 0.6, 0), 40, 0.6, 0.4, 0.6, 0.3);
        Vector v = by.getLocation().toVector().subtract(b.toVector()).setY(0);
        by.setVelocity((v.lengthSquared() < 0.01 ? new Vector(0, 0, 1) : v.normalize()).multiply(0.9).setY(0.4));
        by.sendActionBar(Text.mm(locked ? BwRedline.t(by, "<red>Postel zamkl Mechanik, ještě " + (s.lockedUntil - elapsed) + " s", "<red>A Mechanic locked the bed for " + (s.lockedUntil - elapsed) + " s more")
                : BwRedline.t(by, "<gold>Pancíř prasknul! Zbývá: " + s.armour, "<gold>A plate broke! Left: " + s.armour)));
        for (Player o : online()) if (teamOf(o) == t) {
            Text.msg(o, "<red>🛡 " + BwRedline.t(o, "Někdo vám buší do postele!", "Somebody is hitting your bed!") + (locked ? "" : " <gray>" + BwRedline.t(o, "Pancíř: ", "Plates: ") + "<white>" + s.armour));
            o.playSound(o.getLocation(), Sound.BLOCK_ANVIL_LAND, 0.7f, 1.4f);
        }
        redline.looks();
        return true;
    }

    /** The team with the most players standing (then the most health) when the time is up; null = nobody is ahead. */
    private BwTeam strongest() {
        Map<BwTeam, Double> score = new EnumMap<>(BwTeam.class);
        for (Player p : online()) if (alive.contains(p.getUniqueId())) score.merge(teamOf(p), 1000 + p.getHealth(), Double::sum);
        double best = score.values().stream().mapToDouble(d -> d).max().orElse(0);
        List<BwTeam> top = score.keySet().stream().filter(t -> score.get(t) >= best).toList();
        return top.size() == 1 ? top.get(0) : null;
    }

    private UUID recentAttacker(Player p) {
        UUID u = lastHit.get(p.getUniqueId());
        Long at = lastHitAt.get(p.getUniqueId());
        return u != null && at != null && System.currentTimeMillis() - at < 15000 ? u : null;
    }

    private void die(Player p, boolean voidDeath) {
        if (!alive.contains(p.getUniqueId()) || respawning.containsKey(p.getUniqueId())) return;
        BwTeam t = teamOf(p);
        UUID killerId = recentAttacker(p);
        Player killer = killerId == null ? null : Bukkit.getPlayer(killerId);
        boolean fin = !state(t).bed;
        redline.died(p);
        // the killer takes your resources; what falls into the void is gone with you
        if (!voidDeath) for (Material m : CURRENCY) {
            int n = 0;
            for (ItemStack it : p.getInventory().getStorageContents()) if (it != null && it.getType() == m) n += it.getAmount();
            if (n > 0 && killer != null && isPlaying(killer)) {
                // what doesn't fit lies at the killer's feet
                killer.getInventory().addItem(new ItemStack(m, n)).values().forEach(x -> killer.getWorld().dropItem(killer.getLocation(), x));
                killer.sendMessage(Text.mm("<gray>+" + BwShop.currency(killer, m, n)));
            }
        }
        // tools drop one tier, swords go back to wood
        if (pickTier(p) > 1) pick.put(p.getUniqueId(), pickTier(p) - 1);
        if (axeTier(p) > 1) axe.put(p.getUniqueId(), axeTier(p) - 1);
        p.getInventory().clear();
        heal(p);
        p.setGameMode(GameMode.SPECTATOR);
        p.teleport(layout.above());
        if (killer != null && !killer.equals(p)) credit(killer, fin);
        for (Player o : online()) {
            String victim = t.tag + eu.theredline.core.Disguise.shown(p);
            String suffix = fin ? " " + Lang.t(o, "bw.final") : "";
            if (killer != null && !killer.equals(p)) {
                BwTeam kt = teamOf(killer);
                o.sendMessage(Text.mm(Lang.t(o, voidDeath ? "bw.death.void.by" : "bw.death.by", victim, (kt == null ? "" : kt.tag) + eu.theredline.core.Disguise.shown(killer)) + suffix));
            } else {
                o.sendMessage(Text.mm(Lang.t(o, voidDeath ? "bw.death.void" : "bw.death", victim) + suffix));
            }
        }
        lastHit.remove(p.getUniqueId());
        if (fin) {
            alive.remove(p.getUniqueId());
            p.showTitle(Title.title(Text.mm(Lang.t(p, "bw.eliminated")), Text.mm(Lang.t(p, "queue.spectating")),
                    Title.Times.times(Duration.ofMillis(200), Duration.ofSeconds(3), Duration.ofMillis(800))));
            checkWin();
        } else {
            respawning.put(p.getUniqueId(), RESPAWN_SECONDS);
        }
    }

    private void credit(Player killer, boolean fin) {
        if (fin) {
            finals.merge(killer.getUniqueId(), 1, Integer::sum);
            plugin.gameCoins(killer, 15, Lang.t(killer, "bw.reason.final"));
        } else {
            kills.merge(killer.getUniqueId(), 1, Integer::sum);
            plugin.gameCoins(killer, 5, Lang.t(killer, "reason.kill"));
        }
        redline.gain(killer, fin ? 40 : 25);
        eu.theredline.core.Sfx.play(killer, eu.theredline.core.Sfx.KILL);
        eu.theredline.core.Sfx.play(killer, eu.theredline.core.Sfx.COIN, 1f, 1f);
    }

    /** Somebody left in the middle of the round: a fight they ran from counts, and a team with nobody left loses its bed. */
    private void gone(Player p) {
        UUID u = p.getUniqueId();
        BwTeam t = team.get(u);
        UUID by = recentAttacker(p);
        Player killer = by == null ? null : Bukkit.getPlayer(by);
        if (alive.contains(u) && !respawning.containsKey(u) && killer != null && !killer.equals(p) && isPlaying(killer)) credit(killer, true);
        lastHit.remove(u);
        redline.leave(p);
        alive.remove(u);
        respawning.remove(u);
        if (team.entrySet().stream().anyMatch(e -> e.getValue() == t && !e.getKey().equals(u) && Bukkit.getPlayer(e.getKey()) != null) || !state(t).bed) return;
        state(t).bed = false;
        state(t).armour = 0;
        removeBed(t);
        redline.looks();
        for (Player o : online()) if (!o.equals(p)) Lang.msg(o, "bw.bed.gone", t.tag + "<bold>" + Lang.t(o, t.key()), "");
    }

    private void respawn(Player p) {
        if (phase != Phase.PLAYING) return;
        p.teleport(layout.spawn(teamOf(p)));
        p.setGameMode(GameMode.SURVIVAL);
        heal(p);
        kit(p);
        // a moment to look round; a blow of one's own ends it
        safeUntil.put(p.getUniqueId(), System.currentTimeMillis() + 3000);
        p.showTitle(Title.title(Text.mm(Lang.t(p, "bw.respawned")), Component.empty(),
                Title.Times.times(Duration.ZERO, Duration.ofSeconds(1), Duration.ofMillis(400))));
    }

    /** Teams that still have a bed or a living player. */
    private List<BwTeam> teamsLeft() {
        List<BwTeam> left = new ArrayList<>();
        for (BwTeam t : teams.keySet()) {
            boolean anyone = team.entrySet().stream().anyMatch(e -> e.getValue() == t && alive.contains(e.getKey()) && Bukkit.getPlayer(e.getKey()) != null);
            if (anyone) left.add(t);
        }
        return left;
    }

    private void checkWin() {
        if (phase != Phase.PLAYING) return;
        List<BwTeam> left = teamsLeft();
        if (left.size() <= 1 && teams.size() > 1) endGame(left.isEmpty() ? null : left.get(0));
        else if (teams.size() == 1 && left.isEmpty()) endGame(null);
    }

    private void endGame(BwTeam winner) {
        phase = Phase.ENDING;
        endTimer = 10;
        for (Player p : online()) redline.leave(p);
        world.getWorldBorder().reset();
        for (Player p : online()) {
            boolean won = winner != null && teamOf(p) == winner;
            String title = winner == null ? Lang.t(p, "bw.draw") : won ? Lang.t(p, "bw.victory") : Lang.t(p, "bw.gameover");
            String sub = winner == null ? "" : Lang.t(p, "bw.winner", winner.tag + "<bold>" + Lang.t(p, winner.key()));
            p.showTitle(Title.title(Text.mm(title), Text.mm(sub), Title.Times.times(Duration.ofMillis(300), Duration.ofSeconds(5), Duration.ofMillis(800))));
            if (won) { eu.theredline.core.Sfx.play(p, eu.theredline.core.Sfx.VICTORY); plugin.victory().winner(p, "bw", mode(), () -> endTimer = 1); }
            else p.playSound(p.getLocation(), Sound.ENTITY_WITHER_DEATH, 0.7f, 1f);
            Text.msg(p, "<dark_gray>-----------------------------------");
            Text.msg(p, title + (sub.isEmpty() ? "" : " <gray>- " + sub));
            Lang.msg(p, "bw.summary", kills.getOrDefault(p.getUniqueId(), 0), finals.getOrDefault(p.getUniqueId(), 0), beds.getOrDefault(p.getUniqueId(), 0));
            Text.msg(p, "<dark_gray>-----------------------------------");
            PlayerData d = plugin.data(p);
            d.bwGames++;
            d.bwKills += kills.getOrDefault(p.getUniqueId(), 0);
            d.bwFinalKills += finals.getOrDefault(p.getUniqueId(), 0);
            d.bwBeds += beds.getOrDefault(p.getUniqueId(), 0);
            if (won) d.bwWins++;
            // a minute of BedWars is worth as much as a minute of the short games: +1 per minute played (up to 30)
            long minutes = Math.min(30, elapsed / 60);
            if (won) plugin.reward(p, "bw-win", 20, 180 + 3 * minutes, 50, Lang.t(p, "reason.victory"));
            else plugin.gameCoins(p, 30 + 2 * minutes, Lang.t(p, "reason.participation"));
            if (won) for (int i = 0; i < 3; i++) world.spawn(p.getLocation().add(0, 1, 0), org.bukkit.entity.Firework.class);
        }
        plugin.dataStore().markDirty();
    }

    private void finish() {
        for (Player p : online()) {
            plugin.names().setGameTag(p, null, null);
            plugin.lobby().sendToLobby(p, true);
        }
        team.clear();
        alive.clear();
        respawning.clear();
        resetMap();
        phase = Phase.IDLE;
    }

    /** Remove everything placed during the round, put the beds back and clear items. */
    private void resetMap() {
        redline.reset();
        gear.clear();
        for (long k : placed) world.getBlockAt(unX(k), unY(k), unZ(k)).setType(Material.AIR, false);
        placed.clear();
        for (long k : water) {
            Block b = world.getBlockAt(unX(k), unY(k), unZ(k));
            if (b.getType() == Material.WATER) b.setType(Material.AIR, false);
        }
        water.clear();
        was.forEach((k, d) -> world.getBlockAt(unX(k), unY(k), unZ(k)).setBlockData(d, false));
        was.clear();
        for (BwTeam t : BwTeam.values()) layout.placeBed(t);
        for (Entity e : world.getEntities()) if (e instanceof Item || e instanceof TNTPrimed || e instanceof Projectile) e.remove();
        for (Entity e : spawned) e.remove();
        spawned.clear();
        genLabels.clear();
        layout.clearChests();
        // every chest opened this round, wherever it is on the map (loaded again if needed)
        for (long k : openedChests) {
            org.bukkit.block.BlockState s = world.getBlockAt(unX(k), unY(k), unZ(k)).getState();
            if (s instanceof org.bukkit.block.Container c) c.getInventory().clear();
        }
        openedChests.clear();
    }

    public void leaveGame(Player p) {
        if (!team.containsKey(p.getUniqueId())) return;
        if (phase == Phase.PLAYING) gone(p);
        redline.leave(p);
        team.remove(p.getUniqueId());
        plugin.names().setGameTag(p, null, null);
        plugin.lobby().sendToLobby(p, true);
        checkWin();
    }

    public void shutdown() {
        for (Player p : online()) {
            plugin.names().setGameTag(p, null, null);
            p.teleport(plugin.lobby().spawn());
        }
        resetMap();
    }

    // ---------------------------------------------------------------- scoreboard

    private void sidebar(Player p) {
        List<String> lines = new ArrayList<>();
        String next = "bw.ev.end";
        int at = EVENT_AT[EVENT_AT.length - 1];
        for (int i = 0; i < EVENT_AT.length; i++) if (elapsed < EVENT_AT[i]) { next = EVENT_KEY[i]; at = EVENT_AT[i]; break; }
        String sign = next.contains("diamond") ? "diamond" : next.contains("emerald") ? "emerald" : next.endsWith("beds") ? "bed" : next.endsWith("line") ? "warn" : "flag";
        lines.add("@" + sign + " " + Lang.t(p, next) + "\t<yellow>" + Text.mmss(at - elapsed));
        lines.add(redline.coreLine(p));
        lines.add("");
        // four teams have a line each; more of them stand in rows of four: the team's stone and how it is doing
        boolean many = layout.teams() > 4;
        StringBuilder row = new StringBuilder();
        for (BwTeam t : BwTeam.values()) {
            if (t.ordinal() >= layout.teams()) break;
            boolean in = teams.containsKey(t), my = teamOf(p) == t;
            long left = !in ? 0 : team.entrySet().stream().filter(e -> e.getValue() == t && alive.contains(e.getKey())).count();
            String stone = "{i:tile:" + (t == BwTeam.GRAY ? "#7a7a7a" : t.color.asHexString()) + "}";
            String status = !in ? "{i:none}" : state(t).bed ? "{i:check}" : left > 0 ? "<yellow>" + left : "{i:cross}";
            if (many) {
                row.append(stone).append(' ').append(status);
                if (t.ordinal() % 4 == 3 || t.ordinal() == layout.teams() - 1) {
                    lines.add(row.toString());
                    row.setLength(0);
                } else row.append("  ");
                continue;
            }
            lines.add("~" + stone + " " + (my ? "<green>" : in ? "<white>" : "<gray>") + Lang.t(p, t.key()) + (my ? eu.theredline.core.Boards.DIM + " " + Lang.t(p, "bw.you").toLowerCase() : "") + "\t"
                    + (in && state(t).bed && state(t).armour > 0 ? "<gold>+" + state(t).armour + " " : "") + status);
        }
        lines.add("");
        BwTeam mine = teamOf(p);
        lines.add(Lang.t(p, "bw.sb.kills", kills.getOrDefault(p.getUniqueId(), 0)));
        lines.add(Lang.t(p, "bw.sb.finals", finals.getOrDefault(p.getUniqueId(), 0)));
        lines.add(Lang.t(p, "bw.sb.beds", beds.getOrDefault(p.getUniqueId(), 0)));
        if (!many && mine != null) lines.add(Lang.t(p, "bw.sb.traps", state(mine).traps.size(), BwExtras.MAX_TRAPS));
        eu.theredline.core.Boards.gameBoard(p, eu.theredline.core.SideLook.BEDWARS, layout.name + (id > 1 ? " #" + id : ""), lines);
    }

    // ---------------------------------------------------------------- block rules

    private static long key(int x, int y, int z) {
        return ((long) (x + 30000) << 38) | ((long) (y + 2048) << 26) | (z + 30000);
    }

    private static int unX(long k) { return (int) (k >>> 38) - 30000; }
    private static int unY(long k) { return (int) ((k >>> 26) & 0xFFF) - 2048; }
    private static int unZ(long k) { return (int) (k & 0x3FFFFFF) - 30000; }

    private boolean inArena(Entity e) {
        return world != null && e.getWorld().equals(world);
    }

    /** No building on spawns and generators, or outside the map. */
    boolean protectedSpot(Location l) {
        if (l.getBlockX() < layout.minX || l.getBlockX() > layout.maxX || l.getBlockZ() < layout.minZ || l.getBlockZ() > layout.maxZ
                || l.getBlockY() > layout.buildTop) return true;
        for (BwTeam t : BwTeam.values()) {
            if (t.ordinal() >= layout.teams()) break;
            Location spot = l.clone().add(.5, 0, .5);
            if (layout.spawn(t).distanceSquared(spot) < 2.5 * 2.5) return true;
            if (layout.generator(t).distanceSquared(spot) < 2.5 * 2.5) return true;
        }
        List<int[]> gens = new ArrayList<>(layout.diamonds);
        gens.addAll(layout.emeralds);
        for (int[] g : gens) if (Math.abs(l.getBlockX() - g[0]) <= 1 && Math.abs(l.getBlockZ() - g[2]) <= 1 && l.getBlockY() >= g[1] - 1 && l.getBlockY() <= g[1] + 2) return true;
        return false;
    }

    /** Chests opened this round, emptied when the map resets. */
    private final java.util.Set<Long> openedChests = new java.util.HashSet<>();

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onContainerOpen(org.bukkit.event.inventory.InventoryOpenEvent e) {
        if (world == null || e.getInventory().getLocation() == null || !world.equals(e.getInventory().getLocation().getWorld())) return;
        var h = e.getInventory().getHolder(false);
        if (h instanceof org.bukkit.block.DoubleChest dc) {
            for (var side : new org.bukkit.inventory.InventoryHolder[]{dc.getLeftSide(false), dc.getRightSide(false)})
                if (side instanceof org.bukkit.block.BlockState b) openedChests.add(key(b.getX(), b.getY(), b.getZ()));
        } else if (h instanceof org.bukkit.block.BlockState b) openedChests.add(key(b.getX(), b.getY(), b.getZ()));
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onPlace(BlockPlaceEvent e) {
        if (!inArena(e.getPlayer())) return;
        Player p = e.getPlayer();
        if (!isPlaying(p) || protectedSpot(e.getBlock().getLocation())) {
            if (p.getGameMode() != GameMode.CREATIVE) e.setCancelled(true);
            return;
        }
        Block b = e.getBlock();
        if (b.getType() == Material.TNT) {
            e.setCancelled(false);
            // what stood there (grass, a flower, water) comes back with the reset
            var under = e.getBlockReplacedState();
            long at = key(b.getX(), b.getY(), b.getZ());
            if (!under.getType().isAir() && !water.contains(at) && !placed.contains(at)) was.putIfAbsent(at, under.getBlockData().clone());
            Bukkit.getScheduler().runTask(plugin, () -> {
                b.setType(Material.AIR);
                world.spawn(b.getLocation().add(.5, 0, .5), TNTPrimed.class, t -> {
                    t.setFuseTicks(50);
                    t.setSource(p);
                });
            });
            return;
        }
        e.setCancelled(false);
        long k = key(b.getX(), b.getY(), b.getZ());
        var before = e.getBlockReplacedState();
        if (!before.getType().isAir() && !water.contains(k)) was.putIfAbsent(k, before.getBlockData().clone());
        placed.add(k);
    }

    /** Water from the shop: not on spawns, generators or into the map's own blocks; it all goes when the map resets. */
    @EventHandler(priority = EventPriority.HIGH)
    public void onBucket(org.bukkit.event.player.PlayerBucketEmptyEvent e) {
        Player p = e.getPlayer();
        if (!inArena(p) || p.getGameMode() == GameMode.CREATIVE && !isPlaying(p)) return;
        Block b = e.getBlock();
        if (!fighting(p) || !b.getType().isAir() || protectedSpot(b.getLocation())) e.setCancelled(true);
        else water.add(key(b.getX(), b.getY(), b.getZ()));
    }

    /** A bucket takes back only water players poured, never the map's sea. */
    @EventHandler(priority = EventPriority.HIGH)
    public void onBucketFill(org.bukkit.event.player.PlayerBucketFillEvent e) {
        if (!inArena(e.getPlayer()) || e.getPlayer().getGameMode() == GameMode.CREATIVE && !isPlaying(e.getPlayer())) return;
        Block b = e.getBlock();
        if (!water.contains(key(b.getX(), b.getY(), b.getZ()))) e.setCancelled(true);
    }

    /** Poured water runs through the air only (it would wash the map's flowers and torches away); the map's own stands still. */
    @EventHandler(priority = EventPriority.HIGH)
    public void onFlow(org.bukkit.event.block.BlockFromToEvent e) {
        Block from = e.getBlock(), to = e.getToBlock();
        if (!from.getWorld().equals(world)) return;
        if (!water.contains(key(from.getX(), from.getY(), from.getZ())) || !to.getType().isAir() && to.getType() != Material.WATER || protectedSpot(to.getLocation())) {
            e.setCancelled(true);
            return;
        }
        if (to.getType().isAir()) water.add(key(to.getX(), to.getY(), to.getZ()));
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onBreak(BlockBreakEvent e) {
        if (!inArena(e.getPlayer())) return;
        Player p = e.getPlayer();
        if (p.getGameMode() == GameMode.CREATIVE && !isPlaying(p)) return;
        Block b = e.getBlock();
        if (b.getType().name().endsWith("_BED")) {
            e.setCancelled(true);
            BwTeam owner = bedOwner(b);
            if (owner == null) {
                Block other = b.getRelative(org.bukkit.block.BlockFace.NORTH);
                for (org.bukkit.block.BlockFace f : new org.bukkit.block.BlockFace[]{org.bukkit.block.BlockFace.NORTH, org.bukkit.block.BlockFace.SOUTH, org.bukkit.block.BlockFace.EAST, org.bukkit.block.BlockFace.WEST}) {
                    other = b.getRelative(f);
                    if (bedOwner(other) != null) { owner = bedOwner(other); break; }
                }
            }
            if (owner == null || !isPlaying(p) || phase != Phase.PLAYING) return;
            if (owner == teamOf(p)) {
                Lang.msg(p, "bw.bed.own");
                return;
            }
            if (!state(owner).bed || bedHolds(owner, p)) return;
            breakBed(owner, p);
            return;
        }
        long k = key(b.getX(), b.getY(), b.getZ());
        if (!isPlaying(p) || !placed.contains(k)) {
            e.setCancelled(true);
            if (isPlaying(p)) p.sendActionBar(Text.mm(Lang.t(p, "bw.cantbreak")));
            return;
        }
        e.setCancelled(false);
        placed.remove(k);
    }

    private void filterExplosion(List<Block> blocks) {
        blocks.removeIf(b -> !placed.contains(key(b.getX(), b.getY(), b.getZ())) || b.getType().name().endsWith("GLASS") || b.getType() == Material.OBSIDIAN);
        for (Block b : blocks) placed.remove(key(b.getX(), b.getY(), b.getZ()));
        for (Block b : blocks) b.setType(Material.AIR, false);
        blocks.clear();
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onExplode(EntityExplodeEvent e) {
        if (!inArena(e.getEntity())) return;
        e.setCancelled(false);
        filterExplosion(e.blockList());
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onBlockExplode(BlockExplodeEvent e) {
        if (e.getBlock().getWorld().equals(world)) filterExplosion(e.blockList());
    }

    // ---------------------------------------------------------------- combat

    @EventHandler(priority = EventPriority.HIGH)
    public void onDamage(EntityDamageEvent e) {
        if (!(e.getEntity() instanceof Player p) || !inArena(p)) return;
        if (!isPlaying(p) || phase != Phase.PLAYING || !alive.contains(p.getUniqueId()) || respawning.containsKey(p.getUniqueId())) {
            e.setCancelled(true);
            return;
        }
        if (e.getCause() == EntityDamageEvent.DamageCause.FALL && redline.landsSoftly(p)) {
            e.setCancelled(true);
            return;
        }
        if (safeUntil.getOrDefault(p.getUniqueId(), 0L) > System.currentTimeMillis()) {
            e.setCancelled(true);
            return;
        }
        if (e instanceof EntityDamageByEntityEvent ed) {
            Player attacker = ed.getDamager() instanceof Player a ? a
                    : ed.getDamager() instanceof Projectile pr && pr.getShooter() instanceof Player s ? s
                    : ed.getDamager() instanceof TNTPrimed tnt && tnt.getSource() instanceof Player s ? s
                    : extras.sheepOwner(ed.getDamager()) != null ? Bukkit.getPlayer(extras.sheepOwner(ed.getDamager())) : null;
            if (attacker != null && !attacker.equals(p)) {
                if (teamOf(attacker) == teamOf(p) && !(ed.getDamager() instanceof TNTPrimed) && !(ed.getDamager() instanceof Fireball) || teamOf(attacker) == teamOf(p) && ed.getDamager() instanceof org.bukkit.entity.Sheep) {
                    e.setCancelled(true);
                    return;
                }
                if (p.hasPotionEffect(PotionEffectType.INVISIBILITY)) {
                    p.removePotionEffect(PotionEffectType.INVISIBILITY);
                    p.sendActionBar(Text.mm(Lang.t(p, "bw.invis.gone")));
                }
                blame(attacker, p);
                safeUntil.remove(attacker.getUniqueId());
                if (!gadgetHit && fighting(attacker) && teamOf(attacker) != teamOf(p)) {
                    if (ed.getDamager() == attacker) e.setDamage(redline.hit(attacker, p, e.getDamage()));
                    else if (!(ed.getDamager() instanceof TNTPrimed)) redline.gain(attacker, Math.min(8, e.getDamage()) * 1.2);
                }
            }
            // explosions push hard but hurt little
            if (ed.getDamager() instanceof TNTPrimed || ed.getDamager() instanceof Fireball) e.setDamage(e.getDamage() * 0.35);
            if (ed.getDamager() instanceof org.bukkit.entity.Sheep) e.setDamage(e.getDamage() * 0.5);
        }
        e.setCancelled(false);
        if (p.getHealth() - e.getFinalDamage() <= 0) {
            e.setCancelled(true);
            die(p, e.getCause() == EntityDamageEvent.DamageCause.VOID);
        }
    }

    @EventHandler
    public void onMove(PlayerMoveEvent e) {
        Player p = e.getPlayer();
        if (!inArena(p) || e.getTo().getY() > layout.voidY) return;
        if (isPlaying(p) && alive.contains(p.getUniqueId()) && !respawning.containsKey(p.getUniqueId()) && phase == Phase.PLAYING) die(p, true);
        else if (isPlaying(p) && p.getGameMode() != GameMode.SPECTATOR) {
            // the round is over: the winners go home, not into the air over the middle
            p.setFallDistance(0);
            p.teleport(layout.spawn(teamOf(p)));
        } else p.teleport(layout.above());
    }

    /** Axes strip logs and scrape copper with a right click: not off the map. */
    @EventHandler(priority = EventPriority.HIGH)
    public void onStrip(org.bukkit.event.entity.EntityChangeBlockEvent e) {
        if (e.getEntity() instanceof Player p && inArena(p) && isPlaying(p)) e.setCancelled(true);
    }

    /** Iron and gold picked up at the generator go to the mates standing there too. */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onShare(org.bukkit.event.entity.EntityPickupItemEvent e) {
        if (teamSize == 1 || !(e.getEntity() instanceof Player p) || !inArena(p) || !fighting(p) || e.getItem().getThrower() != null) return;
        ItemStack it = e.getItem().getItemStack();
        if (it.getType() != Material.IRON_INGOT && it.getType() != Material.GOLD_INGOT) return;
        Location g = layout.generator(teamOf(p));
        if (e.getItem().getLocation().distanceSquared(g) > 9) return;
        int n = it.getAmount() - e.getRemaining();
        for (Player o : online()) if (n > 0 && !o.equals(p) && teamOf(o) == teamOf(p) && fighting(o) && o.getLocation().distanceSquared(g) < 6.25) o.getInventory().addItem(new ItemStack(it.getType(), n));
    }

    /** No throwing oneself about with pearls while carrying the Core. */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onPearl(org.bukkit.event.entity.ProjectileLaunchEvent e) {
        if (!(e.getEntity() instanceof org.bukkit.entity.EnderPearl) || !(e.getEntity().getShooter() instanceof Player p) || !inArena(p) || !redline.carries(p)) return;
        e.setCancelled(true);
        p.sendActionBar(Text.mm(BwRedline.t(p, "<red>S Jádrem na zádech perla nefunguje", "<red>Pearls don't work with the Core")));
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onInteract(PlayerInteractEvent e) {
        Player p = e.getPlayer();
        if (!inArena(p) || !isPlaying(p) || e.getHand() != EquipmentSlot.HAND) return;
        ItemStack it = e.getItem();
        if (e.getAction() == Action.LEFT_CLICK_BLOCK && e.getClickedBlock().getType() == Material.BARRIER && fighting(p) && gear.hitTurret(p, e.getClickedBlock())) return;
        // doors, levers and beds of the map stay as they are (and one can build against a bed); chests open
        if (e.getAction() == Action.RIGHT_CLICK_BLOCK && phase == Phase.PLAYING) {
            Material m = e.getClickedBlock().getType();
            if (!m.name().endsWith("CHEST") && m != Material.BARREL && m.isInteractable()) e.setUseInteractedBlock(org.bukkit.event.Event.Result.DENY);
        }
        if (it != null && e.getAction().isRightClick() && (gear.use(p, it, e.getClickedBlock(), e.getBlockFace()) || extras.use(p, it))) {
            e.setCancelled(true);
            return;
        }
        if (it != null && it.getType() == Material.FIRE_CHARGE && e.getAction().isRightClick()) {
            e.setCancelled(true);
            if (!fighting(p) || System.currentTimeMillis() - fireballs.getOrDefault(p.getUniqueId(), 0L) < 300) return;
            fireballs.put(p.getUniqueId(), System.currentTimeMillis());
            it.setAmount(it.getAmount() - 1);
            Fireball f = p.launchProjectile(Fireball.class);
            f.setYield(2.2f);
            f.setIsIncendiary(false);
            f.setDirection(p.getLocation().getDirection().multiply(1.5));
            p.playSound(p.getLocation(), Sound.ENTITY_BLAZE_SHOOT, 1f, 1f);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onVillager(PlayerInteractEntityEvent e) {
        if (!inArena(e.getPlayer()) || !(e.getRightClicked() instanceof org.bukkit.entity.LivingEntity v)
                || !v.getScoreboardTags().contains("bw_shop") && !v.getScoreboardTags().contains("bw_upgrades")) return;
        e.setCancelled(true);
        Player p = e.getPlayer();
        if (!isPlaying(p) || !alive.contains(p.getUniqueId())) return;
        if (v.getScoreboardTags().contains("bw_shop")) shop.open(p, BwShop.Cat.BLOCKS);
        else if (v.getScoreboardTags().contains("bw_upgrades")) shop.upgrades(p);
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
    public void onBed(PlayerBedEnterEvent e) {
        if (inArena(e.getPlayer())) e.setCancelled(true);
    }

    @EventHandler
    public void onArmorClick(InventoryClickEvent e) {
        if (inArena(e.getWhoClicked()) && e.getSlotType() == InventoryType.SlotType.ARMOR) e.setCancelled(true);
    }

    /** The other hand is off in BedWars (F starts the drive): no F over an item, no putting things in its slot. */
    @EventHandler(priority = EventPriority.HIGH)
    public void onOffhandClick(InventoryClickEvent e) {
        if (!inArena(e.getWhoClicked()) || e.getWhoClicked().getGameMode() == GameMode.CREATIVE) return;
        if (e.getClick() == ClickType.SWAP_OFFHAND || offhand(e.getView(), e.getRawSlot())) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onOffhandDrag(InventoryDragEvent e) {
        if (!inArena(e.getWhoClicked()) || e.getWhoClicked().getGameMode() == GameMode.CREATIVE) return;
        for (int raw : e.getRawSlots()) if (offhand(e.getView(), raw)) e.setCancelled(true);
    }

    /** Only the player's own inventory screen shows the slot of the other hand, as its last one. */
    private static boolean offhand(InventoryView v, int raw) {
        return raw == 45 && v.getType() == InventoryType.CRAFTING;
    }

    @EventHandler
    public void onDrop(PlayerDropItemEvent e) {
        if (!inArena(e.getPlayer())) return;
        String n = e.getItemDrop().getItemStack().getType().name();
        if (n.endsWith("_SWORD") && n.startsWith("WOODEN")) e.setCancelled(true);
    }

    @EventHandler
    public void onDrink(PlayerItemConsumeEvent e) {
        if (!inArena(e.getPlayer()) || e.getItem().getType() != Material.POTION) return;
        Bukkit.getScheduler().runTask(plugin, () -> e.getPlayer().getInventory().remove(Material.GLASS_BOTTLE));
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        Player p = e.getPlayer();
        queue.remove(p.getUniqueId());
        queueBars.values().forEach(p::hideBossBar);
        if (phase == Phase.PLAYING && team.containsKey(p.getUniqueId())) {
            gone(p);
            for (Player o : online()) if (!o.equals(p)) Lang.msg(o, "bw.quit", teamOf(p).tag + eu.theredline.core.Disguise.shown(p));
            Bukkit.getScheduler().runTask(plugin, this::checkWin);
        }
        redline.leave(p);
        // coming back during the round they are in the lobby and may play something else
        team.remove(p.getUniqueId());
    }

    public Set<UUID> participants() {
        return new LinkedHashSet<>(team.keySet());
    }
}
