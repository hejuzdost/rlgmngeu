package eu.theredline.core.spy;

import eu.theredline.core.Arena;
import eu.theredline.core.Items;
import eu.theredline.core.Lang;
import eu.theredline.core.MapVote;
import eu.theredline.core.Menu;
import eu.theredline.core.PlayerData;
import eu.theredline.core.RedlineCore;
import eu.theredline.core.Sfx;
import eu.theredline.core.Text;
import io.papermc.paper.datacomponent.item.ResolvableProfile;
import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.key.Key;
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
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Mannequin;
import org.bukkit.entity.Player;
import org.bukkit.entity.Pose;
import org.bukkit.entity.TextDisplay;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.event.entity.FoodLevelChangeEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.player.PlayerAnimationEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerSwapHandItemsEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.CompassMeta;
import org.bukkit.inventory.meta.LeatherArmorMeta;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.profile.PlayerTextures;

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
 * Find the Spy: a town full of townspeople (NPCs) walking about. The spies wear the same clothes as them
 * (their real body is hidden; everyone sees a townsperson that copies their every move) and must act like
 * them while they do tasks at the stations (for tokens, coins and the spies' shared mission); a spy who does
 * none gives himself away with taunts. One policeman (two with more than six players) has five minutes to put
 * the handcuffs on every spy; cuffing a townsperson costs him: he can't cuff for 10 s, is slowed down and
 * everyone hears about it. What goes on in the town meanwhile (events, talk, animals) is in {@link SpyLife}.
 */
public final class SpyGame implements Arena {
    public enum Phase { IDLE, COUNTDOWN, HIDE, PLAYING, ENDING }

    public static final String TAG = "spy_ent";
    private static final int HIDE_SECONDS = 15, CUFF_COOLDOWN = 200, WRONG_SLOW = 200, CHUNKS = 4;
    private static final double REACH = 4.5;
    /** The townspeople's (and the spies') clothes: Minecraft's own default skins. */
    private static final Material[] HELD = {Material.PAPER, Material.BREAD, Material.BOOK, Material.APPLE, Material.POPPY, Material.COOKIE, Material.FILLED_MAP};
    private static final Color UNIFORM = Color.fromRGB(0x1d3b8f);

    final RedlineCore plugin;
    private final int id;
    final Random rnd = new Random();
    /** In the order of SpyMap.ALL; null while a map is still waiting to be loaded (see start). */
    private final SpyMap[] maps = new SpyMap[SpyMap.ALL.size()];
    private int mapIndex;
    World world;
    private final MapVote votes = new MapVote();

    private final LinkedHashSet<UUID> queue = new LinkedHashSet<>();
    private final List<UUID> players = new ArrayList<>();
    final Set<UUID> police = new LinkedHashSet<>(), spies = new LinkedHashSet<>(), caught = new LinkedHashSet<>(), allSpies = new LinkedHashSet<>();
    final Map<UUID, Body> bodies = new HashMap<>();
    /** Mannequin -> the spy it dresses. */
    private final Map<UUID, UUID> bodyOwner = new HashMap<>();
    private final Map<UUID, Npc> npcByBody = new HashMap<>();
    final List<Npc> npcs = new ArrayList<>();
    private final Map<UUID, Integer> target = new HashMap<>(), tasks = new HashMap<>(), catches = new HashMap<>(), wrong = new HashMap<>();
    /** The town's life: events, what people say, animals and machines. */
    private final SpyLife life = new SpyLife(this);
    /** Black-market tokens (one per task) and the spies being led away right now. */
    final Map<UUID, Integer> tokens = new HashMap<>();
    /** The kinds of task each spy has done (a new one is always a kind they haven't had yet, until they've had them all). */
    private final Map<UUID, Set<SpyMap.Kind>> doneKinds = new HashMap<>();
    /** Seconds since each spy last finished a task (lazy spies' disguises start taunting by themselves). */
    private final Map<UUID, Integer> idle = new HashMap<>();
    final Set<UUID> arresting = new java.util.HashSet<>();
    Phase phase = Phase.IDLE;
    int timeLeft;
    private int countdown, hideLeft, endTimer, spiesAtStart, played;
    /** Counts rounds, so timers of an old round stop. */
    private int roundNo;
    /** Seconds since the round began, for the map's ambience loop. */
    private int ambT;

    private final Map<Lang.Language, BossBar> queueBars = new EnumMap<>(Lang.Language.class);
    private final Map<Lang.Language, BossBar> gameBars = new EnumMap<>(Lang.Language.class);

    record Body(Mannequin m, TextDisplay mark, String skin) {}


    /** A skin of this map's people. */
    private String skin() {
        String[] s = map().def.skins();
        return s[rnd.nextInt(s.length)];
    }


    public SpyGame(RedlineCore plugin, int id) {
        this.plugin = plugin;
        this.id = id;
        for (Lang.Language l : Lang.Language.values()) {
            queueBars.put(l, BossBar.bossBar(Component.empty(), 0f, BossBar.Color.BLUE, BossBar.Overlay.PROGRESS));
            gameBars.put(l, BossBar.bossBar(Component.empty(), 1f, BossBar.Color.BLUE, BossBar.Overlay.NOTCHED_20));
        }
    }

    public static boolean isWorld(String name) {
        return SpyMap.isWorld(name);
    }

    /** True when {@code viewer} must not see {@code target}'s real body (a spy in disguise). */
    public static boolean hidden(RedlineCore pl, Player viewer, Player target) {
        if (pl.spy() == null) return false;
        for (SpyGame g : pl.spy().all()) if (g.hides(viewer, target)) return true;
        return false;
    }

    public boolean hides(Player viewer, Player target) {
        return (phase == Phase.HIDE || phase == Phase.PLAYING) && !viewer.equals(target)
                && (spies.contains(target.getUniqueId()) || arresting.contains(target.getUniqueId()));
    }

    public void start() {
        world = map(0).world;
        // a server opened while people play: the first map now, the others one by one, so the game doesn't stop for everybody
        for (int i = 1; i < maps.length; i++) {
            int n = i;
            if (id == 1) map(n);
            else Bukkit.getScheduler().runTaskLater(plugin, () -> map(n), 100L * n);
        }
        Bukkit.getScheduler().runTaskTimer(plugin, this::second, 20L, 20L);
        Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 1L, 1L);
    }

    SpyMap map() {
        for (SpyMap m : maps) if (m != null && m.world.equals(world)) return m;
        return map(0);
    }

    /** Map number i, loaded now when it wasn't yet. */
    private SpyMap map(int i) {
        if (maps[i] == null) {
            maps[i] = SpyMap.load(plugin, SpyMap.ALL.get(i), id);
            for (Entity e : maps[i].world.getEntities()) if (e.getScoreboardTags().contains(TAG)) e.remove();
        }
        return maps[i];
    }

    // ---------------------------------------------------------------- server (Arena)

    public int id() { return id; }
    public int waiting() { return queue.size(); }
    public boolean open() { return phase == Phase.IDLE || phase == Phase.COUNTDOWN; }
    @Override public int startsIn() { return phase == Phase.COUNTDOWN ? countdown : -1; }
    public int capacity() { return max(); }
    public World world() { return world; }
    public boolean inQueue(Player p) { return queue.contains(p.getUniqueId()); }
    public boolean isPlaying(Player p) { return !open() && players.contains(p.getUniqueId()); }
    public int playingCount() { return (open() ? 0 : players.size()) + queue.size(); }
    public boolean isArena(World w) { return w.equals(world); }

    private int min() { return Math.max(2, plugin.getConfig().getInt("spy.min-players", 3)); }
    private int max() { return plugin.getConfig().getInt("spy.max-players", 12); }
    private int round() { return plugin.getConfig().getInt("spy.round-seconds", 300); }

    @Override public MapVote votes() { return votes; }
    @Override public java.util.Collection<UUID> voters() { return queue; }
    @Override public String[] mapNames() { return SpyMap.ALL.stream().map(SpyMap.Def::name).toArray(String[]::new); }
    @Override public Material[] mapIcons() { return SpyMap.ALL.stream().map(SpyMap.Def::icon).toArray(Material[]::new); }

    public String mapName() {
        int i = open() ? votes.leader(maps.length, mapIndex + 1, queue) : mapIndex;
        return mapNames()[Math.floorMod(i, mapNames().length)];
    }

    public String statusLine(Player viewer) {
        return switch (phase) {
            case IDLE -> Lang.t(viewer, "queue.status.idle", queue.size(), min());
            case COUNTDOWN -> Lang.t(viewer, "queue.status.countdown", countdown);
            default -> Lang.t(viewer, "spy.status.ingame", spies.size());
        };
    }

    public String lobbyStatus(Player viewer) {
        return switch (phase) {
            case IDLE -> Lang.t(viewer, "wl.waiting");
            case COUNTDOWN -> Lang.t(viewer, "wl.starting", countdown);
            default -> Lang.t(viewer, "wl.running");
        };
    }

    // ---------------------------------------------------------------- queue

    public void join(Player p) {
        if (inQueue(p)) {
            Lang.msg(p, "spy.joined", queue.size(), max());
            return;
        }
        if (plugin.busy(p)) return;
        if (!plugin.lobby().isLobby(p.getWorld())) {
            Lang.msg(p, "queue.lobbyfirst");
            return;
        }
        plugin.leaveQueues(p);
        queue.add(p.getUniqueId());
        Lang.msg(p, "spy.joined", queue.size(), max());
        Lang.msg(p, "spy.wish.hint");
        if (!open()) Lang.msg(p, "queue.next");
        p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_PLING, 0.8f, 1.5f);
        p.showBossBar(queueBars.get(Lang.of(p)));
        plugin.gameLobby().enter(p);
        updateQueueBar();
    }

    // ---------------------------------------------------------------- the role wish (free)

    /** What each waiting player would like to be: 1 police, 2 spy (none = either). */
    private final Map<UUID, Integer> wish = new HashMap<>();
    /** Lot weights: wanting the police counts six times, not minding twice, wanting to be a spy once. */
    private static final int WANT_POLICE = 6, ANY = 2, WANT_SPY = 1;

    private int roleWeight(Player p) {
        Integer w = wish.get(p.getUniqueId());
        return w == null ? ANY : w == 1 ? WANT_POLICE : WANT_SPY;
    }

    private static int policeFor(int players) {
        return players > 6 ? 2 : 1;
    }

    /** The player's chance of being police among those waiting now, in percent. */
    public int policeChance(Player p) {
        List<Player> all = queued();
        if (all.size() < 2) return 0;
        int total = 0;
        for (Player o : all) total += roleWeight(o);
        int n = policeFor(Math.min(all.size(), max()));
        return Math.min(100, Math.round(100f * n * roleWeight(p) / total));
    }

    /** The lobby helper: police, spy or either; the chance shown for each. */
    public void roleMenu(Player p) {
        if (!inQueue(p)) return;
        Integer now = wish.get(p.getUniqueId());
        Menu m = Menu.look(p, eu.theredline.core.MenuLook.SPY_ROLE, Lang.t(p, "spy.wish.title"));
        m.chip(18, 9, Items.make(Material.SPYGLASS, Lang.t(p, "spy.wish.head"), Lang.lines(p, "spy.wish.head.lore", policeChance(p), 100 - policeChance(p))), null);
        Object[][] opts = {{0, 1, Material.TRIPWIRE_HOOK, "spy.wish.police"}, {3, 0, Material.PAPER, "spy.wish.any"}, {6, 2, Material.AMETHYST_SHARD, "spy.wish.spy"}};
        for (Object[] o : opts) {
            int value = (int) o[1];
            boolean chosen = value == 0 ? now == null : Integer.valueOf(value).equals(now);
            ItemStack it = Items.make((Material) o[2], Lang.t(p, (String) o[3]), Lang.lines(p, (String) o[3] + ".lore"));
            m.card((int) o[0], 3, 2, it, chosen, e -> {
                if (value == 0) wish.remove(p.getUniqueId());
                else wish.put(p.getUniqueId(), value);
                Sfx.play(p, Sfx.CONFIRM, 0.6f, 1.2f);
                Lang.msg(p, "spy.wish.set", Lang.t(p, (String) o[3]), policeChance(p));
                for (Player q : queued()) plugin.lobby().refreshSidebar(q);
                roleMenu(p);
            });
        }
        m.fill(Material.BLACK_STAINED_GLASS_PANE);
        p.openInventory(m.getInventory());
    }

    public void leaveQueue(Player p) {
        wish.remove(p.getUniqueId());
        if (!queue.remove(p.getUniqueId())) return;
        hideAll(p, queueBars);
        Lang.msg(p, "spy.leftqueue");
        plugin.lobby().giveLobbyItems(p);
        plugin.gameLobby().exitIfIdle(p);
        updateQueueBar();
    }

    public void forceStart(CommandSender s) {
        if (!open()) {
            Lang.msg(s, "queue.err.running");
            return;
        }
        if (queue.size() < 2) {
            Lang.msg(s, "spy.err.two");
            return;
        }
        startGame();
    }

    public void forceStop(CommandSender s) {
        if (phase != Phase.PLAYING && phase != Phase.HIDE) {
            Lang.msg(s, "queue.err.norun");
            return;
        }
        endGame(false, "spy.reason.admin");
    }

    private static void hideAll(Player p, Map<Lang.Language, BossBar> bars) {
        for (BossBar b : bars.values()) p.hideBossBar(b);
    }

    private List<Player> queued() {
        return queue.stream().map(Bukkit::getPlayer).filter(Objects::nonNull).toList();
    }

    List<Player> online() {
        return players.stream().map(Bukkit::getPlayer).filter(Objects::nonNull).toList();
    }

    List<Player> online(Set<UUID> of) {
        return of.stream().map(Bukkit::getPlayer).filter(Objects::nonNull).toList();
    }

    private void updateQueueBar() {
        float progress = switch (phase) {
            case COUNTDOWN -> Math.max(0f, Math.min(1f, countdown / (float) WAIT));
            case IDLE -> Math.min(1f, queue.size() / (float) min());
            default -> 1f;
        };
        queueBars.forEach((l, bar) -> {
            String text = switch (phase) {
                case COUNTDOWN -> Lang.t(l, "spy.bar.countdown", countdown, queue.size());
                case IDLE -> Lang.t(l, "spy.bar.waiting", queue.size(), min());
                default -> Lang.t(l, "spy.bar.inprogress", queue.size());
            };
            bar.name(Text.mm(text));
            bar.progress(progress);
        });
        for (Player p : queued()) plugin.lobby().refreshSidebar(p);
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
                            p.showTitle(Title.title(Text.mm("<aqua>" + countdown), Text.mm(Lang.t(p, "spy.starting")),
                                    Title.Times.times(Duration.ZERO, Duration.ofMillis(1100), Duration.ZERO)));
                            Sfx.play(p, Sfx.TICK, 1f, countdown == 1 ? 1.3f : 1f);
                        }
                    }
                    if (countdown <= 0) startGame();
                }
            }
            case HIDE -> {
                hideLeft--;
                for (Player p : online(police)) bar(p, Lang.t(p, "spy.hide.police", hideLeft));
                for (Player p : online(spies)) bar(p, Lang.t(p, "spy.hide.spy", hideLeft));
                if (hideLeft <= 0) release();
                updateGame();
            }
            case PLAYING -> playing();
            case ENDING -> {
                if (--endTimer <= 0) finish();
            }
        }
        if ((phase == Phase.HIDE || phase == Phase.PLAYING) && ambT++ % map().def.ambienceSeconds() == 0)
            for (Player p : world.getPlayers()) p.playSound(p.getLocation(), "rlgmng:" + map().def.ambience(), org.bukkit.SoundCategory.AMBIENT, 0.35f, 1f);
        updateQueueBar();
    }

    private void playing() {
        timeLeft--;
        lazySpies();
        life.second();
        for (Player p : online(spies)) {
            Integer t = target.get(p.getUniqueId());
            if (t == null || t >= map().stations.size()) continue;
            SpyMap.Station s = map().stations.get(t);
            Location at = map().at(s.bx(), s.bz());
            int dist = (int) Math.round(at.distance(p.getLocation()));
            bar(p, Lang.t(p, "spy.bar.task", Lang.t(p, s.kind().key()), dist));
            p.spawnParticle(Particle.HAPPY_VILLAGER, at.clone().add(0, 1.2, 0), 6, 0.3, 0.3, 0.3, 0);
        }
        for (Player p : online(police)) {
            int cd = p.getCooldown(Material.TRIPWIRE_HOOK);
            bar(p, cd > 0 ? Lang.t(p, "spy.bar.cuffs.wait", (cd + 19) / 20) : Lang.t(p, "spy.bar.cuffs.ready", spies.size()));
        }
        if (timeLeft == 60) {
            for (Player p : online()) Lang.msg(p, "spy.oneminute");
            siren(map().police(), 6);
            for (Player p : online()) p.playSound(p.getLocation(), "rlgmng:spy.alarm", org.bukkit.SoundCategory.BLOCKS, 0.8f, 1f);
            flash();
            announce("spy.news.minute");
        }
        // the police earn a service point every minute
        if (++played % 60 == 0)
            for (Player p : online(police)) {
                ptokens.merge(p.getUniqueId(), 1, Integer::sum);
                notice(p, Lang.t(p, "spy.pshop.point", ptokens.get(p.getUniqueId())));
            }
        updateGame();
        checkWin();
    }

    void updateGame() {
        gameBars.forEach((l, bar) -> {
            String text = phase == Phase.HIDE ? Lang.t(l, "spy.bar.hide", hideLeft)
                    : Lang.t(l, "spy.bar.game", Text.mmss(Math.max(0, timeLeft)), spies.size(), spiesAtStart);
            bar.name(Text.mm(text));
            bar.progress(phase == Phase.HIDE ? Math.max(0f, Math.min(1f, hideLeft / (float) HIDE_SECONDS))
                    : Math.max(0f, Math.min(1f, timeLeft / (float) round())));
        });
        for (Player p : online()) plugin.lobby().refreshSidebar(p);
    }

    /** The right sidebar during a round (drawn by Boards). */
    public List<String> board(Player p) {
        UUID u = p.getUniqueId();
        List<String> l = new ArrayList<>();
        String role = police.contains(u) ? Lang.t(p, "spy.role.police") : caught.contains(u) ? Lang.t(p, "spy.role.caught")
                : allSpies.contains(u) ? Lang.t(p, "spy.role.spy") : Lang.t(p, "spy.role.watching");
        l.add(Lang.t(p, "spy.sb.role", role));
        l.add(Lang.t(p, "spy.sb.time", phase == Phase.HIDE ? Text.mmss(round()) : Text.mmss(Math.max(0, timeLeft))));
        l.add(Lang.t(p, "spy.sb.spies", spies.size(), spiesAtStart));
        if (police.contains(u)) l.add(Lang.t(p, "spy.sb.catches", catches.getOrDefault(u, 0)));
        if (police.contains(u)) l.add(Lang.t(p, "spy.sb.ptokens", ptokens.getOrDefault(u, 0)));
        else if (allSpies.contains(u)) l.add(Lang.t(p, "spy.sb.tasks", tasks.getOrDefault(u, 0)));
        if (spies.contains(u)) {
            l.add(Lang.t(p, "spy.sb.tokens", tokens.getOrDefault(u, 0)));
            l.add(Lang.t(p, "spy.sb.mission", mission, missionGoal()));
        }
        String event = life.status(p);
        if (event != null) l.add(event);
        l.add("");
        l.add(Lang.t(p, "spy.sb.map", map().def.name()));
        return l;
    }

    // ---------------------------------------------------------------- round

    private int npcCount(int players) {
        int set = plugin.getConfig().getInt("spy.npcs", 0);
        return set > 0 ? set : Math.max(110, Math.min(180, 110 + players * 6));
    }

    private void startGame() {
        List<Player> ps = new ArrayList<>(queued().stream().sorted(eu.theredline.core.Vip.QUEUE).limit(max()).toList());
        if (ps.size() < 2) {
            phase = Phase.IDLE;
            return;
        }
        int voted = votes.winner(maps.length, mapIndex + 1, queue);
        votes.clear();
        for (Player p : ps) {
            queue.remove(p.getUniqueId());
            hideAll(p, queueBars);
        }
        reset();
        clearArena();
        mapIndex = Math.floorMod(voted, maps.length);
        world = map(mapIndex).world;
        clearArena();
        tickets(true);
        SpyMap m = map();

        Collections.shuffle(ps, rnd);
        int nPolice = policeFor(ps.size());
        // the police are drawn by lot, weighted by what each player wished for in the lobby
        List<Player> pool = new ArrayList<>(ps);
        for (int k = 0; k < nPolice && !pool.isEmpty(); k++) {
            int total = 0;
            for (Player o : pool) total += roleWeight(o);
            int n = rnd.nextInt(total);
            for (Player o : pool) {
                n -= roleWeight(o);
                if (n < 0) {
                    police.add(o.getUniqueId());
                    pool.remove(o);
                    break;
                }
            }
        }
        for (Player o : ps) {
            UUID u = o.getUniqueId();
            players.add(u);
            if (police.contains(u)) continue;
            spies.add(u);
            allSpies.add(u);
        }
        for (Player o : ps) wish.remove(o.getUniqueId());
        spiesAtStart = spies.size();
        phase = Phase.HIDE;
        hideLeft = HIDE_SECONDS;
        timeLeft = round();

        for (int i = 0, n = npcCount(ps.size()); i < n; i++) spawnNpc(m);

        Location ps0 = m.police();
        for (Player p : ps) {
            UUID u = p.getUniqueId();
            prepare(p);
            p.showBossBar(gameBars.get(Lang.of(p)));
            if (police.contains(u)) {
                p.teleport(ps0);
                uniform(p);
                p.setWalkSpeed(0f);
                p.addPotionEffect(new PotionEffect(PotionEffectType.BLINDNESS, HIDE_SECONDS * 20 + 30, 0, false, false));
                p.showTitle(Title.title(Text.mm(Lang.t(p, "spy.title.police")), Text.mm(Lang.t(p, "spy.title.police.sub", spiesAtStart)),
                        Title.Times.times(Duration.ofMillis(300), Duration.ofSeconds(4), Duration.ofMillis(800))));
                Text.msg(p, "<dark_gray>-----------------------------------");
                for (String line : Lang.lines(p, "spy.howto.police", HIDE_SECONDS)) Text.msg(p, line);
                Text.msg(p, "<dark_gray>-----------------------------------");
            } else {
                int[] c = m.randomCellNear(rnd, ps0.getX(), ps0.getZ(), 20, 400);
                p.teleport(m.at(c[0], c[1]).setDirection(new org.bukkit.util.Vector(rnd.nextDouble() - 0.5, 0, rnd.nextDouble() - 0.5)));
                p.showTitle(Title.title(Text.mm(Lang.t(p, "spy.title.spy")), Text.mm(Lang.t(p, "spy.title.spy.sub")),
                        Title.Times.times(Duration.ofMillis(300), Duration.ofSeconds(4), Duration.ofMillis(800))));
                Text.msg(p, "<dark_gray>-----------------------------------");
                for (String line : Lang.lines(p, "spy.howto.spy", IDLE_GRACE)) Text.msg(p, line);
                if (spiesAtStart > 1) Lang.msg(p, "spy.mates", String.join(", ", online(spies).stream().filter(o -> !o.equals(p)).map(Player::getName).toList()));
                Text.msg(p, "<dark_gray>-----------------------------------");
            }
            Sfx.play(p, Sfx.GAME_START, 0.8f, 1f);
            plugin.names().setHidden(p, true);
        }
        for (Player p : online(spies)) {
            spawnBody(p);
            assign(p, -1);
            p.getInventory().setItem(8, shopItem(p));
            p.getInventory().setItem(7, tauntItem(p));
        }

        // the furniture: resource pack models on item displays (barriers in the map make them solid)
        for (SpyMap.Decor d : m.decor)
            world.spawn(new Location(world, d.x(), d.y() + 0.5, d.z(), d.yaw() + 180f, 0f), org.bukkit.entity.ItemDisplay.class, it -> {
                ItemStack model = new ItemStack(Material.PAPER);
                var meta = model.getItemMeta();
                meta.setItemModel(new org.bukkit.NamespacedKey("rlgmng", d.model()));
                model.setItemMeta(meta);
                it.setItemStack(model);
                it.setItemDisplayTransform(org.bukkit.entity.ItemDisplay.ItemDisplayTransform.NONE);
                it.setRotation(d.yaw() + 180f, 0f); // item displays draw their model turned round
                it.setPersistent(false);
                it.addScoreboardTag(TAG);
            });
        life.start();
        announce("spy.news.start", spiesAtStart, HIDE_SECONDS);
        // the spies see the marks over each other's heads
        for (Player p : online(spies)) {
            for (UUID o : spies) {
                Body b = bodies.get(o);
                if (b != null && !o.equals(p.getUniqueId()) && b.mark() != null) p.showEntity(plugin, b.mark());
            }
        }
        plugin.gameLobby().refreshVisibility();
        for (Player v : world.getPlayers()) for (Player s : online(spies)) if (!v.equals(s)) v.hidePlayer(plugin, s);
        updateGame();
    }

    private void reset() {
        players.clear();
        police.clear();
        spies.clear();
        caught.clear();
        allSpies.clear();
        bodies.clear();
        bodyOwner.clear();
        npcByBody.clear();
        npcs.clear();
        target.clear();
        tasks.clear();
        doneKinds.clear();
        idle.clear();
        catches.clear();
        wrong.clear();
        life.reset();
        noticeUntil.clear();
        noticeText.clear();
        mission = 0;
        missions = 0;
        gameBars.values().forEach(b -> b.color(BossBar.Color.BLUE));
        tokens.clear();
        arresting.clear();
        ptokens.clear();
        jammedUntil = 0;
        played = 0;
        roundNo++;
        ambT = 0;
    }

    private void prepare(Player p) {
        p.closeInventory();
        plugin.cosmetics().turnOff(p);
        p.setGameMode(GameMode.ADVENTURE);
        p.getInventory().clear();
        p.getInventory().setArmorContents(null);
        var maxHp = p.getAttribute(Attribute.MAX_HEALTH);
        p.setHealth(maxHp != null ? maxHp.getValue() : 20);
        p.setFoodLevel(20);
        p.setWalkSpeed(0.2f);
        for (PotionEffect e : p.getActivePotionEffects()) p.removePotionEffect(e.getType());
        p.addPotionEffect(new PotionEffect(PotionEffectType.SATURATION, PotionEffect.INFINITE_DURATION, 0, false, false));
    }

    /** Clothes drawn by the pack (SpyArt): leather armour that shows the {@code asset} uniform instead of leather. */
    @SuppressWarnings("UnstableApiUsage")
    private void dress(Player p, String asset, String nameKey, boolean helmet) {
        Material[] parts = {Material.LEATHER_HELMET, Material.LEATHER_CHESTPLATE, Material.LEATHER_LEGGINGS, Material.LEATHER_BOOTS};
        EquipmentSlot[] slots = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};
        ItemStack[] armor = new ItemStack[4];
        for (int i = 0; i < 4; i++) {
            if (i == 0 && !helmet) continue;
            ItemStack it = Items.unbreakable(Items.make(parts[i], Lang.t(p, nameKey)));
            LeatherArmorMeta lm = (LeatherArmorMeta) it.getItemMeta();
            lm.setColor(UNIFORM);
            it.setItemMeta(lm);
            it.setData(io.papermc.paper.datacomponent.DataComponentTypes.EQUIPPABLE,
                    io.papermc.paper.datacomponent.item.Equippable.equippable(slots[i]).assetId(Key.key("rlgmng", asset))
                            .dispensable(false).swappable(false).damageOnHurt(false).equipOnInteract(false).build());
            armor[3 - i] = it;
        }
        p.getInventory().setArmorContents(armor);
    }

    /** The handcuffs: the pack's 3D model. */
    private ItemStack cuffs(Player p) {
        ItemStack it = Items.tag(Items.make(Material.TRIPWIRE_HOOK, p == null ? "Pouta" : Lang.t(p, "spy.cuffs.name"),
                p == null ? List.of() : Lang.lines(p, "spy.cuffs.lore")), "spy_cuffs");
        var meta = it.getItemMeta();
        meta.setItemModel(new org.bukkit.NamespacedKey("rlgmng", SpyArt.CUFFS));
        it.setItemMeta(meta);
        return it;
    }

    private void uniform(Player p) {
        dress(p, SpyArt.POLICE, "spy.uniform", true);
        p.getInventory().setItem(0, cuffs(p));
        p.getInventory().setItem(1, Items.make(Material.SPYGLASS, Lang.t(p, "spy.spyglass.name")));
        p.getInventory().setItem(2, Items.tag(Items.make(Material.RECOVERY_COMPASS, Lang.t(p, "spy.scanner.name"), Lang.lines(p, "spy.scanner.lore", scanRange(), SCAN_COOLDOWN / 20)), "spy_scanner"));
        p.getInventory().setItem(3, policeMap(p));
        p.getInventory().setItem(8, policeShopItem(p));
        ptokens.putIfAbsent(p.getUniqueId(), 2);
        p.getInventory().setHeldItemSlot(0);
    }

    // ---------------------------------------------------------------- the spies' black market: stun swords

    private static final int SWORD_PRICE = 2, STUN_TICKS = 100;

    private ItemStack sword(Player p) {
        return Items.tag(Items.unbreakable(Items.make(Material.IRON_SWORD, Lang.t(p, "spy.sword.name"), Lang.lines(p, "spy.sword.lore", STUN_TICKS / 20))), "spy_sword");
    }

    private ItemStack shopItem(Player p) {
        return Items.tag(Items.make(Material.EMERALD, Lang.t(p, "spy.shop.item"), Lang.lines(p, "spy.shop.item.lore")), "spy_shop");
    }

    private boolean hasSword(Player p) {
        for (ItemStack it : p.getInventory().getContents()) if ("spy_sword".equals(Items.tag(it))) return true;
        return false;
    }

    private void giveSword(Player p) {
        p.getInventory().setItem(1, sword(p));
        p.playSound(p.getLocation(), Sound.ITEM_ARMOR_EQUIP_IRON, 0.8f, 1.2f);
    }

    // ---------------------------------------------------------------- the shops: the spies' black market, the police store

    /** One thing for sale: what it does is {@code buy}, which says whether it went through (else nothing is paid). */
    private record Offer(int slot, Material icon, String key, int price, java.util.function.Predicate<Player> buy) {}

    /** Police service points: 2 when they set off, 1 a minute, 2 for every arrest. */
    final Map<UUID, Integer> ptokens = new HashMap<>();
    /** Until when the police scanners are jammed (a spy bought a jammer). */
    private long jammedUntil;
    private static final int SMOKE_SECONDS = 8, JAM_SECONDS = 20, MEGAPHONE_RANGE = 16, MEGAPHONE_TICKS = 80, TRACKER_RANGE = 25;

    private void shop(Player p) {
        UUID u = p.getUniqueId();
        offers(p, "spy.shop.title", tokens, "spy.shop.tokens", Material.GOLD_NUGGET, () -> spies.contains(u), List.of(
                new Offer(11, Material.IRON_SWORD, "spy.offer.sword", SWORD_PRICE, q -> {
                    if (hasSword(q)) {
                        Lang.msg(q, "spy.shop.have");
                        return false;
                    }
                    giveSword(q);
                    return true;
                }),
                new Offer(12, Material.GUNPOWDER, "spy.offer.smoke", 1, this::smoke),
                new Offer(13, Material.LEATHER_CHESTPLATE, "spy.offer.disguise", 2, this::redress),
                new Offer(14, Material.NOTE_BLOCK, "spy.offer.decoy", 1, this::decoy),
                new Offer(15, Material.REDSTONE_TORCH, "spy.offer.jammer", 3, q -> {
                    jammedUntil = System.currentTimeMillis() + JAM_SECONDS * 1000L;
                    for (Player o : online(police)) notice(o, Lang.t(o, "spy.jammer.police", JAM_SECONDS));
                    return true;
                })));
    }

    private void policeShop(Player p) {
        UUID u = p.getUniqueId();
        offers(p, "spy.pshop.title", ptokens, "spy.pshop.tokens", Material.GOLD_INGOT, () -> police.contains(u), List.of(
                new Offer(11, Material.BELL, "spy.poffer.megaphone", 2, this::megaphone),
                new Offer(12, Material.ENDER_EYE, "spy.poffer.tracker", 3, this::tracker),
                new Offer(14, Material.SUGAR, "spy.poffer.sprint", 1, q -> {
                    q.addPotionEffect(new PotionEffect(PotionEffectType.SPEED, 200, 0, false, false));
                    return true;
                }),
                new Offer(15, Material.RECOVERY_COMPASS, "spy.poffer.recharge", 1, q -> {
                    if (!q.hasCooldown(Material.RECOVERY_COMPASS)) {
                        Lang.msg(q, "spy.poffer.recharge.full");
                        return false;
                    }
                    q.setCooldown(Material.RECOVERY_COMPASS, 0);
                    return true;
                })));
    }

    /** A shop menu: the wallet on top, the offers in the middle row. */
    private void offers(Player p, String title, Map<UUID, Integer> wallet, String walletKey, Material coin, java.util.function.BooleanSupplier allowed, List<Offer> list) {
        UUID u = p.getUniqueId();
        Menu m = Menu.paint(p, 3, Lang.t(p, title));
        m.set(4, Items.make(coin, Lang.t(p, walletKey, wallet.getOrDefault(u, 0)), Lang.lines(p, walletKey + ".lore")));
        for (Offer o : list) {
            m.set(o.slot(), Items.make(o.icon(), Lang.t(p, o.key()), Lang.lines(p, o.key() + ".lore", o.price())), e -> {
                if (!allowed.getAsBoolean()) return;
                if (phase != Phase.PLAYING) {
                    if (phase == Phase.HIDE) Lang.msg(p, "spy.shop.closed", hideLeft);
                    Sfx.play(p, Sfx.ERROR, 0.6f, 1f);
                    return;
                }
                int have = wallet.getOrDefault(u, 0);
                if (have < o.price()) {
                    Lang.msg(p, "spy.shop.poor", o.price(), have);
                    Sfx.play(p, Sfx.ERROR, 0.6f, 1f);
                    return;
                }
                if (!o.buy().test(p)) {
                    Sfx.play(p, Sfx.ERROR, 0.6f, 1f);
                    return;
                }
                wallet.put(u, have - o.price());
                p.closeInventory();
                Lang.msg(p, "spy.shop.bought.any", Lang.t(p, o.key()));
                Sfx.play(p, Sfx.CONFIRM, 0.7f, 1.2f);
                updateGame();
            });
        }
        m.fill(Material.BLACK_STAINED_GLASS_PANE);
        p.openInventory(m.getInventory());
    }

    /** Smoke grenade: a thick cloud for a few seconds; police close by can't see, townspeople scatter. */
    private boolean smoke(Player p) {
        Body b = bodies.get(p.getUniqueId());
        Location at = b != null && b.m().isValid() ? b.m().getLocation() : p.getLocation();
        Sfx.at(at, "spy.smoke", 1.8f, 1f);
        int round = roundNo;
        for (int i = 0; i < SMOKE_SECONDS * 2; i++)
            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                if (round != roundNo) return;
                world.spawnParticle(Particle.CAMPFIRE_COSY_SMOKE, at.clone().add(0, 0.8, 0), 25, 2.2, 1.0, 2.2, 0.01);
                world.spawnParticle(Particle.LARGE_SMOKE, at.clone().add(0, 1, 0), 15, 2.0, 1.0, 2.0, 0.02);
            }, i * 10L);
        for (Player o : online(police))
            if (o.getWorld().equals(world) && o.getLocation().distanceSquared(at) < 8 * 8) {
                o.addPotionEffect(new PotionEffect(PotionEffectType.BLINDNESS, 60, 0, false, false));
                notice(o, Lang.t(o, "spy.smoke.police"));
            }
        for (Npc n : npcs) if (Math.hypot(n.x - at.getX(), n.z - at.getZ()) < 8) n.flee();
        return true;
    }

    /** A different suit: the disguise changes to another look of the map (whoever followed the old one loses it). */
    private boolean redress(Player p) {
        UUID u = p.getUniqueId();
        Body old = bodies.get(u);
        if (old == null) return false;
        String[] all = map().def.skins();
        String now = old.skin(), next;
        do next = all[rnd.nextInt(all.length)]; while (next.equals(now) && all.length > 1);
        Location at = old.m().getLocation();
        world.spawnParticle(Particle.POOF, at.clone().add(0, 1, 0), 12, 0.3, 0.6, 0.3, 0.02);
        removeBody(u, false);
        spawnBody(p, next);
        for (UUID o : spies) {
            Player sp = Bukkit.getPlayer(o);
            Body b = bodies.get(u);
            if (sp != null && !o.equals(u) && b != null && b.mark() != null) sp.showEntity(plugin, b.mark());
        }
        return true;
    }

    /** A decoy: a townsperson somewhere else makes a taunting sound, the police hear it. */
    private boolean decoy(Player p) {
        List<Npc> far = new ArrayList<>();
        for (Npc n : npcs) {
            double d = Math.hypot(n.x - p.getLocation().getX(), n.z - p.getLocation().getZ());
            if (d > 15 && d < 45 && n.m != null && n.m.isValid()) far.add(n);
        }
        if (far.isEmpty()) return false;
        Npc n = far.get(rnd.nextInt(far.size()));
        Location at = n.m.getLocation().add(0, 1.6, 0);
        n.m.swingMainHand();
        tauntAt(at); // the very same sounds as a real one
        return true;
    }

    /** Megaphone: "Police, everybody stop!" Townspeople close by stop and face the policeman; whoever keeps walking... */
    private boolean megaphone(Player cop) {
        Location c = cop.getLocation();
        // the recorded "Police, everybody stop!" over a siren when the pack has it, else a horn
        if (Sfx.has("spy.megaphone")) world.playSound(c, "rlgmng:spy.megaphone", org.bukkit.SoundCategory.VOICE, 2.5f, 1f);
        else world.playSound(c, Sound.EVENT_RAID_HORN, 1.2f, 1.6f);
        cop.playSound(c, "rlgmng:spy.radio_static", org.bukkit.SoundCategory.VOICE, 0.8f, 1f);
        for (Npc n : npcs) {
            if (Math.hypot(n.x - c.getX(), n.z - c.getZ()) > MEGAPHONE_RANGE) continue;
            n.wait = MEGAPHONE_TICKS;
            n.plan = 0;
            n.goalYaw = (float) Math.toDegrees(Math.atan2(-(c.getX() - n.x), c.getZ() - n.z));
        }
        for (Player o : world.getPlayers())
            if (o.getLocation().distanceSquared(c) < MEGAPHONE_RANGE * MEGAPHONE_RANGE) o.showTitle(Title.title(Text.mm(Lang.t(o, "spy.megaphone.title")),
                    Text.mm(Lang.t(o, "spy.megaphone.sub")), Title.Times.times(Duration.ofMillis(100), Duration.ofSeconds(2), Duration.ofMillis(400))));
        return true;
    }

    /** Tracker: the nearest spy within range glows red for three seconds - only this policeman sees it. */
    private boolean tracker(Player cop) {
        Body best = null;
        double bd = TRACKER_RANGE * TRACKER_RANGE;
        for (UUID u : spies) {
            Body b = bodies.get(u);
            if (b == null || !b.m().isValid()) continue;
            double d = b.m().getLocation().distanceSquared(cop.getLocation());
            if (d < bd) {
                bd = d;
                best = b;
            }
        }
        if (best == null) {
            Lang.msg(cop, "spy.tracker.none", TRACKER_RANGE);
            return false;
        }
        Mannequin m = best.m();
        for (int i = 0; i < 12; i++)
            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                if (!m.isValid() || !cop.isOnline()) return;
                for (double y = 0.2; y < 4; y += 0.4)
                    cop.spawnParticle(Particle.DUST, m.getLocation().add(0, y, 0), 2, 0.15, 0.05, 0.15, 0, new Particle.DustOptions(Color.fromRGB(0xff2020), 1.3f));
            }, i * 5L);
        notice(cop, Lang.t(cop, "spy.tracker.found"));
        return true;
    }

    private ItemStack policeShopItem(Player p) {
        return Items.tag(Items.make(Material.GOLD_INGOT, Lang.t(p, "spy.pshop.item"), Lang.lines(p, "spy.pshop.item.lore")), "spy_pshop");
    }

    /** A spy hits a policeman with the stun sword: he sees nothing and crawls for a few seconds. */
    private void stun(Player spy, Player cop) {
        if (phase != Phase.PLAYING || !spies.contains(spy.getUniqueId()) || !police.contains(cop.getUniqueId())) return;
        if (!"spy_sword".equals(Items.tag(spy.getInventory().getItemInMainHand()))) return;
        spy.getInventory().setItemInMainHand(null);
        swing(spy.getUniqueId());
        cop.addPotionEffect(new PotionEffect(PotionEffectType.BLINDNESS, STUN_TICKS, 0, false, false));
        cop.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, STUN_TICKS, 2, false, false));
        cop.setCooldown(Material.TRIPWIRE_HOOK, Math.max(cop.getCooldown(Material.TRIPWIRE_HOOK), STUN_TICKS));
        Sfx.at(cop.getLocation(), "spy.taser", 1.4f, 1f);
        world.spawnParticle(Particle.ELECTRIC_SPARK, cop.getLocation().add(0, 1, 0), 30, 0.3, 0.6, 0.3, 0.2);
        cop.showTitle(Title.title(Text.mm(Lang.t(cop, "spy.stun.title")), Text.mm(Lang.t(cop, "spy.stun.sub", STUN_TICKS / 20)),
                Title.Times.times(Duration.ofMillis(100), Duration.ofSeconds(3), Duration.ofMillis(500))));
        notice(spy, Lang.t(spy, "spy.stun.you", STUN_TICKS / 20));
        announce("spy.news.stun", cop.getName());
    }

    // ---------------------------------------------------------------- sirens, lights, announcements

    /** The police siren (a recorded European two-tone) from {@code at}, with red and blue flashes; heard faintly everywhere. */
    private void siren(Location at, int seconds) {
        int round = roundNo;
        int[] t = {0};
        Bukkit.getScheduler().runTaskTimer(plugin, task -> {
            if (round != roundNo || open() || t[0] >= seconds * 20) {
                task.cancel();
                return;
            }
            if (t[0] % 120 == 0) {
                for (Player p : world.getPlayers()) {
                    boolean near = p.getLocation().distanceSquared(at) < 48 * 48;
                    p.playSound(near ? at : p.getLocation(), "rlgmng:spy.siren", org.bukkit.SoundCategory.BLOCKS, near ? 1.6f : 0.3f, 1f);
                }
            }
            if (t[0] % 5 == 0) lights(at, (t[0] / 5) % 2 == 0);
            t[0]++;
        }, 0L, 1L);
    }

    /** Red and blue flashes in front of the jail. */
    private void lights(Location at, boolean red) {
        Particle.DustOptions c = new Particle.DustOptions(red ? Color.fromRGB(0xff2020) : Color.fromRGB(0x2050ff), 2.4f);
        world.spawnParticle(Particle.DUST, at.clone().add(0, 3.2, 0), 8, 0.9, 0.15, 0.9, 0, c);
    }

    /** The police radio: static and a beep, then a framed message in everyone's chat in the round. */
    private void announce(String key, Object... args) {
        for (Player p : online()) {
            p.playSound(p.getLocation(), "rlgmng:spy.radio_static", org.bukkit.SoundCategory.VOICE, 0.6f, 1f);
            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                if (!p.isOnline()) return;
                p.playSound(p.getLocation(), "rlgmng:spy.radio_beep", org.bukkit.SoundCategory.VOICE, 0.8f, 1f);
                Text.msg(p, Lang.t(p, "spy.news.head"));
                Text.msg(p, Lang.t(p, key, args));
            }, 18L);
        }
    }

    /** The boss bar flashes red and blue for a moment. */
    private void flash() {
        int round = roundNo;
        for (int i = 0; i <= 8; i++) {
            int k = i;
            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                if (round != roundNo) return;
                BossBar.Color c = k == 8 ? BossBar.Color.BLUE : k % 2 == 0 ? BossBar.Color.RED : BossBar.Color.BLUE;
                gameBars.values().forEach(b -> b.color(c));
            }, i * 5L);
        }
    }

    /** The hiding time is over: the police may move. */
    private void release() {
        phase = Phase.PLAYING;
        for (Player p : online(police)) {
            p.setWalkSpeed(0.2f);
            p.removePotionEffect(PotionEffectType.BLINDNESS);
            p.showTitle(Title.title(Text.mm(Lang.t(p, "spy.go.police")), Text.mm(Lang.t(p, "spy.go.police.sub")),
                    Title.Times.times(Duration.ofMillis(200), Duration.ofSeconds(2), Duration.ofMillis(600))));
            p.playSound(p.getLocation(), Sound.BLOCK_BELL_USE, 1f, 1f);
        }
        for (Player p : online(spies)) p.playSound(p.getLocation(), Sound.BLOCK_BELL_USE, 0.6f, 0.8f);
        siren(map().police(), 6);
        announce("spy.news.go");
        updateGame();
    }

    // ---------------------------------------------------------------- bodies: townspeople and disguises

    /** One of the map's people (SpySkins): the townspeople and the spies' disguises wear the same few looks. */
    private Mannequin person(Location at, String skin) {
        return world.spawn(at, Mannequin.class, m -> {
            m.setProfile(ResolvableProfile.resolvableProfile().skinPatch(s -> s.body(Key.key("rlgmng", "entity/npc/spy_" + skin))
                    .model(PlayerTextures.SkinModel.CLASSIC)).build());
            m.setImmovable(true);
            m.setAI(false);
            m.setGravity(false);
            m.setSilent(true);
            m.setCollidable(false);
            m.setPersistent(false);
            m.setDescription(null);
            m.addScoreboardTag(TAG);
            if (rnd.nextInt(4) == 0) m.getEquipment().setItemInMainHand(new ItemStack(HELD[rnd.nextInt(HELD.length)]));
        });
    }

    private void spawnNpc(SpyMap m) {
        int[] c = m.randomCell(rnd);
        Npc n = new Npc(c[0] + 0.3 + rnd.nextDouble() * 0.4, c[1] + 0.3 + rnd.nextDouble() * 0.4);
        n.yaw = n.goalYaw = rnd.nextFloat() * 360f - 180f;
        n.skin = skin();
        n.m = person(new Location(world, n.x, SpyMap.Y + 1, n.z, n.yaw, 0f), n.skin);
        n.wait = rnd.nextInt(80);
        npcs.add(n);
        npcByBody.put(n.m.getUniqueId(), n);
    }

    private void spawnBody(Player p) {
        spawnBody(p, skin());
    }

    private void spawnBody(Player p, String skin) {
        Mannequin m = person(p.getLocation(), skin);
        TextDisplay mark = world.spawn(p.getLocation().add(0, 2.3, 0), TextDisplay.class, t -> {
            t.text(Text.mm("<red>◆ <white>" + eu.theredline.core.Disguise.shown(p)));
            t.setBillboard(Display.Billboard.CENTER);
            t.setVisibleByDefault(false);
            t.setPersistent(false);
            t.setTeleportDuration(1);
            t.addScoreboardTag(TAG);
        });
        p.hideEntity(plugin, m);
        bodies.put(p.getUniqueId(), new Body(m, mark, skin));
        bodyOwner.put(m.getUniqueId(), p.getUniqueId());
    }

    private void removeBody(UUID u, boolean puff) {
        Body b = bodies.remove(u);
        if (b == null) return;
        bodyOwner.remove(b.m().getUniqueId());
        if (puff) {
            Location at = b.m().getLocation();
            world.spawnParticle(Particle.CLOUD, at.clone().add(0, 1, 0), 25, 0.3, 0.6, 0.3, 0.02);
            world.playSound(at, Sound.ENTITY_ILLUSIONER_MIRROR_MOVE, 0.6f, 1.2f);
        }
        b.m().remove();
        if (b.mark() != null) b.mark().remove();
    }

    /** Every tick: the townspeople walk, the disguises copy their spies. */
    private void tick() {
        if (phase == Phase.IDLE || phase == Phase.COUNTDOWN) return;
        boolean frozen = life.frozen();
        for (Npc n : npcs) {
            if (frozen) n.land();
            else n.tick();
        }
        life.tick();
        for (var en : bodies.entrySet()) {
            Player p = Bukkit.getPlayer(en.getKey());
            Body b = en.getValue();
            if (p == null || !p.getWorld().equals(world) || !b.m().isValid() || arresting.contains(en.getKey())) continue;
            Location l = p.getLocation();
            b.m().teleport(l);
            b.m().setBodyYaw(p.getBodyYaw());
            Pose want = p.isSneaking() ? Pose.SNEAKING : Pose.STANDING;
            if (b.m().getPose() != want) b.m().setPose(want, true);
            if (b.mark() != null) b.mark().teleport(l.clone().add(0, 2.05, 0));
            if (map().def.robot(b.skin()) && rnd.nextInt(900) == 0) world.playSound(l, "rlgmng:spy.robot", org.bukkit.SoundCategory.NEUTRAL, 0.5f, 0.9f + rnd.nextFloat() * 0.3f);
        }
        if (phase == Phase.HIDE || phase == Phase.PLAYING) {
            for (Player p : online()) {
                if (p.getWorld().equals(world) && p.getLocation().getY() < SpyMap.Y - 8) {
                    if (police.contains(p.getUniqueId())) p.teleport(map().police());
                    else if (spies.contains(p.getUniqueId())) {
                        int[] c = map().randomCell(rnd);
                        p.teleport(map().at(c[0], c[1]));
                    }
                }
            }
        }
    }

    private void swing(UUID spy) {
        Body b = bodies.get(spy);
        if (b != null && b.m().isValid()) b.m().swingMainHand();
    }

    /**
     * A townsperson. Walks to places, stops and looks round, works at desks, counters and stations (moving its arm),
     * and gets together with two or three others to chat (they turn to each other and gesture). Robots beep.
     */
    final class Npc {
        Mannequin m;
        String skin;
        double x, z, speed = 0.16 + rnd.nextDouble() * 0.06;
        float yaw, goalYaw;
        List<double[]> path;
        /** What it does on arrival: 0 nothing, 1 work at {@link #goalYaw}, 2 chat with {@link #mate}. */
        int pi, wait, plan, swingIn, panic;
        float planYaw;
        Npc mate;

        Npc(double x, double z) {
            this.x = x;
            this.z = z;
        }

        boolean busy() {
            return panic > 0 || plan >= 2 || wait > 0 && plan != 0;
        }

        /** Head pitch (looking up or down), a crouch, a hop and a burst of punches in progress (ticks left). */
        float pitch, goalPitch;
        int crouch, hop, punches, punchIn;

        void tick() {
            if (m == null || !m.isValid()) return;
            if (panic > 0) panic--;
            if (map().def.robot(skin) && rnd.nextInt(900) == 0) world.playSound(m.getLocation(), "rlgmng:spy.robot", org.bukkit.SoundCategory.NEUTRAL, 0.5f, 0.9f + rnd.nextFloat() * 0.3f);
            boolean moved = animate();
            if (wait > 0) {
                wait--;
                if (plan == PARTY) dance();
                else if (plan == GATHER) {
                    if (rnd.nextInt(60) == 0) goalYaw = yaw + rnd.nextFloat() * 80f - 40f;
                } else if (plan == 1 || plan == 2) {
                    if (--swingIn <= 0) {
                        m.swingMainHand();
                        swingIn = plan == 1 ? 12 + rnd.nextInt(40) : 30 + rnd.nextInt(70);
                    }
                    if (plan == 1 && rnd.nextInt(260) == 0) startCrouch(20 + rnd.nextInt(30)); // reaching for a low shelf
                    if (plan == 1 && rnd.nextInt(120) == 0) goalPitch = 10f + rnd.nextFloat() * 35f;
                    if (plan == 2 && mate != null && mate.m != null && rnd.nextInt(40) == 0)
                        goalYaw = (float) Math.toDegrees(Math.atan2(-(mate.x - x), mate.z - z)) + rnd.nextFloat() * 20f - 10f;
                } else fidget();
                if (turn() || moved) place();
                if (wait == 0 && path == null) {
                    plan = 0;
                    mate = null;
                }
                return;
            }
            if (path == null || pi >= path.size()) {
                decide();
                return;
            }
            // now and then stop for a moment on the way (and look round)
            if (plan == 0 && panic == 0 && rnd.nextInt(320) == 0) {
                wait = 15 + rnd.nextInt(45);
                if (rnd.nextBoolean()) goalYaw = yaw + (rnd.nextBoolean() ? 1 : -1) * (60f + rnd.nextFloat() * 120f);
                return;
            }
            double[] wp = path.get(pi);
            double dx = wp[0] - x, dz = wp[1] - z, d = Math.hypot(dx, dz);
            double step = panic > 0 ? 0.28 : crouch > 0 ? speed * 0.4 : speed;
            if (d < 1e-4) {
                pi++;
                return;
            }
            goalYaw = (float) Math.toDegrees(Math.atan2(-dx, dz));
            if (goalPitch > 20f) goalPitch = 0f;
            if (d <= step) {
                x = wp[0];
                z = wp[1];
                pi++;
            } else {
                x += dx / d * step;
                z += dz / d * step;
            }
            turn();
            place();
            if (pi >= path.size()) arrived();
        }

        /** What townspeople do at an event: dance at a party, stand together at the meeting point or by a crate. */
        static final int PARTY = 3, GATHER = 4;

        /** Walks (or runs) to (tx, tz) for an event that lasts {@code ticks} more. */
        void summon(int tx, int tz, int what, int ticks, boolean run) {
            if (m == null || !m.isValid() || !go(tx, tz)) return;
            wait = 0;
            mate = null;
            plan = what;
            eventEnd = Bukkit.getCurrentTick() + ticks;
            panic = run ? ticks : 0;
        }

        int eventEnd;

        /** Everybody stands still: only whoever is in the air comes down. */
        void land() {
            if (hop <= 0 || m == null || !m.isValid()) return;
            hop--;
            place();
        }

        /** The event is over: back to everyday life, not all at the same moment. */
        void dismiss() {
            if (plan < PARTY) return;
            plan = 0;
            panic = 0;
            path = null;
            wait = 5 + rnd.nextInt(60);
        }

        void dance() {
            int roll = rnd.nextInt(100);
            if (roll < 5 && hop == 0) hop = 8;
            else if (roll < 9 && crouch == 0) startCrouch(4 + rnd.nextInt(6));
            else if (roll < 15) m.swingMainHand();
            else if (roll < 19) goalYaw = yaw + (rnd.nextBoolean() ? 90f : -90f);
        }

        /** Standing about: turn, look up or down, turn round, crouch, punch at something, hop. */
        void fidget() {
            // a policeman walking past is worth a look
            if (rnd.nextInt(25) == 0) {
                Player cop = copNear(x, z, 4);
                if (cop != null) {
                    goalYaw = (float) Math.toDegrees(Math.atan2(-(cop.getLocation().getX() - x), cop.getLocation().getZ() - z));
                    return;
                }
            }
            int roll = rnd.nextInt(1000);
            if (roll < 14) goalYaw = yaw + rnd.nextFloat() * 140f - 70f;
            else if (roll < 18) goalYaw = yaw + 160f + rnd.nextFloat() * 40f;        // turns round
            else if (roll < 28) goalPitch = rnd.nextFloat() * 70f - 35f;              // looks up or down
            else if (roll < 31 && crouch == 0) startCrouch(15 + rnd.nextInt(45));     // crouches
            else if (roll < 34 && punches == 0) punches = 2 + rnd.nextInt(5);         // punches at something
            else if (roll < 35 && hop == 0) hop = 8;                                  // a little jump
            else if (roll < 37 && rnd.nextBoolean()) {
                m.swingMainHand();                                                    // waves
            }
        }

        void startCrouch(int ticks) {
            crouch = ticks;
            m.setPose(Pose.SNEAKING, true);
        }

        /** Runs the crouch, the hop, the punches and the head; true when the body has to move. */
        boolean animate() {
            boolean moved = false;
            if (crouch > 0 && --crouch == 0) m.setPose(Pose.STANDING, true);
            if (hop > 0) {
                hop--;
                moved = true;
            }
            if (punches > 0 && --punchIn <= 0) {
                m.swingMainHand();
                punches--;
                punchIn = 5 + rnd.nextInt(3);
                if (punches == 0) goalPitch = 0f;
                else goalPitch = 15f + rnd.nextFloat() * 20f;
            }
            float dp = goalPitch - pitch;
            if (Math.abs(dp) > 0.5f) {
                pitch += Math.max(-6f, Math.min(6f, dp));
                moved = true;
            }
            return moved;
        }

        boolean turn() {
            float diff = wrap(goalYaw - yaw);
            if (Math.abs(diff) < 0.5f) return false;
            yaw = wrap(yaw + Math.max(-18f, Math.min(18f, diff)));
            return true;
        }

        void place() {
            double y = SpyMap.Y + 1 + (hop > 0 ? Math.sin(Math.PI * hop / 8.0) * 0.45 : 0);
            m.teleport(new Location(world, x, y, z, yaw, pitch));
            m.setBodyYaw(yaw);
        }

        void arrived() {
            path = null;
            if (plan >= PARTY) {
                panic = 0;
                Location c = life.place();
                if (c != null) goalYaw = (float) Math.toDegrees(Math.atan2(-(c.getX() - x), c.getZ() - z));
                wait = Math.max(1, eventEnd - Bukkit.getCurrentTick());
            } else if (plan == 1) {
                goalYaw = planYaw;
                wait = 90 + rnd.nextInt(200);
                swingIn = 8;
            } else if (plan == 2) {
                if (mate != null) goalYaw = (float) Math.toDegrees(Math.atan2(-(mate.x - x), mate.z - z));
                wait = 120 + rnd.nextInt(180);
                swingIn = 20 + rnd.nextInt(30);
            } else wait = rnd.nextInt(5) == 0 ? 0 : 20 + rnd.nextInt(120);
        }

        void decide() {
            SpyMap mp = map();
            int roll = rnd.nextInt(100);
            plan = 0;
            mate = null;
            // (they never go to the task stations: only the spies do)
            if (roll < 40 && !mp.spots.isEmpty()) {
                // a desk, a counter, a workbench nearby
                for (int k = 0; k < 6; k++) {
                    SpyMap.Spot s = mp.spots.get(rnd.nextInt(mp.spots.size()));
                    if (Math.abs(s.x() - x) + Math.abs(s.z() - z) > 45) continue;
                    if (go(s.x(), s.z())) {
                        plan = 1;
                        planYaw = s.yaw();
                        return;
                    }
                }
            }
            if (roll < 58 && chat()) return;
            if (roll < 85) {
                int[] c = mp.randomCellNear(rnd, x, z, 6, 32);
                if (!mp.nearStation(c[0], c[1]) && go(c[0], c[1])) return;
            }
            wait = 40 + rnd.nextInt(120);
        }

        /** Finds one or two others close by who are free, and they all meet to chat. */
        boolean chat() {
            List<Npc> near = new ArrayList<>();
            for (int k = 0; k < 25 && near.size() < 2; k++) {
                Npc o = npcs.get(rnd.nextInt(npcs.size()));
                if (o == this || o.busy() || o.m == null || Math.abs(o.x - x) + Math.abs(o.z - z) > 14) continue;
                if (!near.contains(o)) near.add(o);
            }
            if (near.isEmpty()) return false;
            int cx = (int) Math.floor(x), cz = (int) Math.floor(z);
            int[][] around = {{1, 0}, {-1, 1}, {-1, -1}};
            List<Npc> group = new ArrayList<>(near);
            group.add(0, this);
            int placed = 0;
            for (int i = 0; i < group.size(); i++) {
                Npc g = group.get(i);
                int tx = cx + around[i][0], tz = cz + around[i][1];
                if (!map().walkable(tx, tz)) {
                    tx = cx;
                    tz = cz;
                }
                if (i > 0 && !g.go(tx, tz)) continue;
                if (i == 0 && !g.go(tx, tz)) return false;
                g.plan = 2;
                g.wait = 0;
                g.mate = i == 0 ? group.get(1) : this;
                placed++;
            }
            return placed > 1;
        }

        boolean go(int tx, int tz) {
            List<double[]> r = map().route(x, z, tx, tz);
            if (r == null) return false;
            path = r;
            pi = 0;
            return true;
        }

        void flee() {
            panic = 50;
            plan = 0;
            mate = null;
            wait = 0;
            int[] c = map().randomCellNear(rnd, x, z, 12, 40);
            if (!go(c[0], c[1])) path = null;
        }
    }

    /** A policeman within {@code range} blocks of (x, z), or null. */
    Player copNear(double x, double z, double range) {
        for (UUID u : police) {
            Player p = Bukkit.getPlayer(u);
            if (p != null && p.getWorld().equals(world) && Math.hypot(p.getLocation().getX() - x, p.getLocation().getZ() - z) <= range) return p;
        }
        return null;
    }

    static float wrap(float a) {
        a %= 360f;
        if (a >= 180f) a -= 360f;
        if (a < -180f) a += 360f;
        return a;
    }

    // ---------------------------------------------------------------- tasks

    /** A new station for the spy (not the one just done). */
    private void assign(Player p, int not) {
        List<SpyMap.Station> st = map().stations;
        if (st.isEmpty()) return;
        Set<SpyMap.Kind> had = doneKinds.computeIfAbsent(p.getUniqueId(), k -> java.util.EnumSet.noneOf(SpyMap.Kind.class));
        SpyMap.Kind last = not >= 0 && not < st.size() ? st.get(not).kind() : null;
        List<Integer> fresh = new ArrayList<>();
        for (int k = 0; k < st.size(); k++) if (k != not && !had.contains(st.get(k).kind())) fresh.add(k);
        if (fresh.isEmpty()) {
            // every kind done: start over, but never the same kind twice in a row
            had.clear();
            for (int k = 0; k < st.size(); k++) if (k != not && st.get(k).kind() != last) fresh.add(k);
        }
        if (fresh.isEmpty()) for (int k = 0; k < st.size(); k++) if (k != not || st.size() == 1) fresh.add(k);
        int i = fresh.get(rnd.nextInt(fresh.size()));
        target.put(p.getUniqueId(), i);
        idle.putIfAbsent(p.getUniqueId(), 0);
        SpyMap.Station s = st.get(i);
        // the task map: the whole map drawn from above, you as an arrow, a red cross where the task is
        ItemStack it = Items.tag(Items.make(Material.FILLED_MAP, Lang.t(p, "spy.compass.name", Lang.t(p, s.kind().key())), Lang.lines(p, "spy.compass.lore")), "spy_compass");
        org.bukkit.inventory.meta.MapMeta mm = (org.bukkit.inventory.meta.MapMeta) it.getItemMeta();
        mm.setMapView(taskMap());
        it.setItemMeta(mm);
        p.getInventory().setItem(0, it);
        Lang.msg(p, "spy.task.new", Lang.t(p, s.kind().key()));
    }

    // ---------------------------------------------------------------- the spies' task map

    private org.bukkit.map.MapView taskView;
    /** Which round's map each spy's canvas already shows (the floor plan is drawn once, the markers every frame). */
    private final Map<UUID, Integer> drawn = new HashMap<>();

    /** One map item for the whole game; what it shows depends on who holds it. */
    private org.bukkit.map.MapView taskMap() {
        if (taskView != null) return taskView;
        taskView = Bukkit.createMap(world);
        new ArrayList<>(taskView.getRenderers()).forEach(taskView::removeRenderer);
        taskView.setTrackingPosition(false);
        taskView.setUnlimitedTracking(false);
        taskView.setLocked(true);
        taskView.addRenderer(new org.bukkit.map.MapRenderer(true) {
            @Override
            public void render(org.bukkit.map.MapView view, org.bukkit.map.MapCanvas canvas, Player p) {
                drawTaskMap(canvas, p);
            }
        });
        return taskView;
    }

    private static final java.awt.Color PLAN_FLOOR = new java.awt.Color(0xd9cfb4), PLAN_WALL = new java.awt.Color(0x3b3a46),
            PLAN_OUT = new java.awt.Color(0x1d1c24), PLAN_STATION = new java.awt.Color(0xe0a020);

    /** The police's own map: the plan, where you are, the station and where something is going on (never the spies' stations). */
    private ItemStack policeMap(Player p) {
        ItemStack it = Items.make(Material.FILLED_MAP, Lang.t(p, "spy.pmap.name"), Lang.lines(p, "spy.pmap.lore"));
        org.bukkit.inventory.meta.MapMeta mm = (org.bukkit.inventory.meta.MapMeta) it.getItemMeta();
        mm.setMapView(taskMap());
        it.setItemMeta(mm);
        return it;
    }

    /** One pixel per block (x and z from -64 to 63), the top of the map is north. */
    private void drawTaskMap(org.bukkit.map.MapCanvas canvas, Player p) {
        boolean cop = police.contains(p.getUniqueId());
        if (open() || !cop && !spies.contains(p.getUniqueId())) return;
        SpyMap m = map();
        int stamp = (roundNo * 31 + mapIndex) * 2 + (cop ? 1 : 0);
        if (!Integer.valueOf(stamp).equals(drawn.get(p.getUniqueId()))) {
            drawn.put(p.getUniqueId(), stamp);
            for (int px = 0; px < 128; px++)
                for (int pz = 0; pz < 128; pz++) {
                    int x = px - 64, z = pz - 64;
                    boolean inside = Math.abs(x) < 64 && Math.abs(z) < 64;
                    canvas.setPixelColor(px, pz, !inside ? PLAN_OUT : m.walkable(x, z) ? PLAN_FLOOR : PLAN_WALL);
                }
            // the other stations as small dots (the spies' map only)
            if (!cop) for (SpyMap.Station s : m.stations) dot(canvas, s.bx() + 64, s.bz() + 64, PLAN_STATION);
        }
        org.bukkit.map.MapCursorCollection cursors = canvas.getCursors();
        while (cursors.size() > 0) cursors.removeCursor(cursors.getCursor(0));
        Location base = m.police();
        cursors.addCursor(new org.bukkit.map.MapCursor(cursorPos(base.getBlockX()), cursorPos(base.getBlockZ()), (byte) 8, org.bukkit.map.MapCursor.Type.BANNER_BLUE, true));
        Location ev = life.place();
        if (ev != null) cursors.addCursor(new org.bukkit.map.MapCursor(cursorPos(ev.getBlockX()), cursorPos(ev.getBlockZ()), (byte) 8, org.bukkit.map.MapCursor.Type.BANNER_YELLOW, true));
        Integer t = target.get(p.getUniqueId());
        if (!cop && t != null && t < m.stations.size()) {
            SpyMap.Station s = m.stations.get(t);
            cursors.addCursor(new org.bukkit.map.MapCursor(cursorPos(s.bx()), cursorPos(s.bz()), (byte) 0, org.bukkit.map.MapCursor.Type.RED_X, true));
        }
        Location l = p.getLocation();
        byte dir = (byte) Math.floorMod(Math.round(l.getYaw() / 22.5f), 16); // the same turn as the player's yaw (as vanilla maps do)
        cursors.addCursor(new org.bukkit.map.MapCursor(cursorPos(l.getBlockX()), cursorPos(l.getBlockZ()), dir, org.bukkit.map.MapCursor.Type.PLAYER, true));
    }

    /** Map cursors use -128..127 for the 128 pixels. */
    private static byte cursorPos(int block) {
        return (byte) Math.max(-128, Math.min(127, (block + 64) * 2 - 128 + 1));
    }

    private static void dot(org.bukkit.map.MapCanvas canvas, int px, int pz, java.awt.Color c) {
        for (int dx = 0; dx <= 1; dx++)
            for (int dz = 0; dz <= 1; dz++)
                if (px + dx >= 0 && px + dx < 128 && pz + dz >= 0 && pz + dz < 128) canvas.setPixelColor(px + dx, pz + dz, c);
    }

    private int stationAt(Block b) {
        if (b.getY() != SpyMap.Y + 1) return -1;
        List<SpyMap.Station> st = map().stations;
        for (int i = 0; i < st.size(); i++) if (st.get(i).bx() == b.getX() && st.get(i).bz() == b.getZ()) return i;
        return -1;
    }

    private void useStation(Player p, int si) {
        UUID u = p.getUniqueId();
        Integer t = target.get(u);
        if (t == null || t != si) {
            notice(p, Lang.t(p, "spy.task.notyours"));
            Sfx.play(p, Sfx.ERROR, 0.5f, 1f);
            return;
        }
        SpyMap.Station s = map().stations.get(si);
        SpyTasks.open(p, s.kind(), () -> swing(u), () -> taskDone(p, si));
    }

    private void taskDone(Player p, int si) {
        UUID u = p.getUniqueId();
        if (phase != Phase.PLAYING || !spies.contains(u) || !Objects.equals(target.get(u), si)) return;
        tasks.merge(u, 1, Integer::sum);
        tokens.merge(u, 1, Integer::sum);
        SpyMap.Station st = map().stations.get(si);
        doneKinds.computeIfAbsent(u, k -> java.util.EnumSet.noneOf(SpyMap.Kind.class)).add(st.kind());
        idle.put(u, 0);
        Lang.msg(p, "spy.task.done");
        Sfx.play(p, "spy.task", 0.9f, 1f);
        for (Player o : online()) {
            if (o.equals(p)) continue;
            notice(o, Lang.t(o, police.contains(o.getUniqueId()) ? "spy.task.done.police" : "spy.task.done.all"));
            if (police.contains(o.getUniqueId())) o.playSound(o.getLocation(), Sound.BLOCK_NOTE_BLOCK_BASS, 0.8f, 0.6f);
        }
        revealStation(st);
        missionStep();
        assign(p, si);
        updateGame();
        checkWin();
    }

    /** The spies' shared mission: so many tasks together, whoever does them; then a reward for all and a new, longer one. */
    private int mission, missions;
    private static final int MISSION_JAM = 10;

    private int missionGoal() {
        return Math.min(12, Math.max(3, spiesAtStart * 2) + missions);
    }

    private void missionStep() {
        if (++mission < missionGoal()) return;
        mission = 0;
        missions++;
        jammedUntil = Math.max(jammedUntil, System.currentTimeMillis() + MISSION_JAM * 1000L);
        for (Player o : online(spies)) {
            tokens.merge(o.getUniqueId(), 1, Integer::sum);
            Lang.msg(o, "spy.mission.done", MISSION_JAM);
            Sfx.play(o, "spy.task", 0.9f, 1.3f);
        }
        for (Player o : online(police)) {
            Lang.msg(o, "spy.mission.police", MISSION_JAM);
            o.playSound(o.getLocation(), "rlgmng:spy.radio_static", org.bukkit.SoundCategory.PLAYERS, 0.8f, 0.8f);
        }
    }

    // ---------------------------------------------------------------- the police scanner

    private static final int SCAN_COOLDOWN = 400;

    /** The scanner's range grows with the round: 30 m for two players, 50 m for twelve. */
    private int scanRange() {
        return Math.max(30, Math.min(50, 26 + 2 * players.size()));
    }

    // ---------------------------------------------------------------- the line over the hotbar

    /** A message that matters (a scan, a taunt...) stays this long; the regular status line waits for it. */
    private static final long NOTICE_MS = 3000;
    private final Map<UUID, Long> noticeUntil = new HashMap<>();
    private final Map<UUID, String> noticeText = new HashMap<>();

    /** Shows a message over the hotbar for a few seconds, whatever the game shows there every second. */
    void notice(Player p, String text) {
        noticeUntil.put(p.getUniqueId(), System.currentTimeMillis() + NOTICE_MS);
        noticeText.put(p.getUniqueId(), text);
        p.sendActionBar(Text.mm(text));
    }

    /** The regular status line (the task, the cuffs): only when no message is being shown. */
    private void bar(Player p, String text) {
        Long until = noticeUntil.get(p.getUniqueId());
        if (until != null && until > System.currentTimeMillis()) {
            p.sendActionBar(Text.mm(noticeText.get(p.getUniqueId())));
            return;
        }
        p.sendActionBar(Text.mm(text));
    }

    /** How many spies are within range: a number, not who or where (the police still have to work it out). */
    private void scan(Player cop) {
        if (System.currentTimeMillis() < jammedUntil) {
            notice(cop, Lang.t(cop, "spy.scanner.jammed", (jammedUntil - System.currentTimeMillis() + 999) / 1000));
            cop.playSound(cop.getLocation(), "rlgmng:spy.radio_static", org.bukkit.SoundCategory.PLAYERS, 0.8f, 0.8f);
            return;
        }
        if (cop.hasCooldown(Material.RECOVERY_COMPASS)) {
            notice(cop, Lang.t(cop, "spy.scanner.wait", (cop.getCooldown(Material.RECOVERY_COMPASS) + 19) / 20));
            Sfx.play(cop, Sfx.ERROR, 0.5f, 1f);
            return;
        }
        cop.setCooldown(Material.RECOVERY_COMPASS, SCAN_COOLDOWN);
        int n = 0;
        for (UUID u : spies) {
            Body b = bodies.get(u);
            if (b != null && b.m().isValid() && b.m().getLocation().distanceSquared(cop.getLocation()) <= scanRange() * scanRange()) n++;
        }
        int found = n;
        cop.swingMainHand();
        for (int i = 0; i < 3; i++) {
            int k = i;
            Bukkit.getScheduler().runTaskLater(plugin, () -> cop.playSound(cop.getLocation(), "rlgmng:spy.keypad", org.bukkit.SoundCategory.PLAYERS, 0.6f, 1.2f + k * 0.15f), i * 6L);
        }
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (!cop.isOnline()) return;
            notice(cop, Lang.t(cop, found > 0 ? "spy.scanner.found" : "spy.scanner.none", found, scanRange()));
            cop.playSound(cop.getLocation(), found > 0 ? "rlgmng:spy.alarm" : "rlgmng:spy.radio_beep", org.bukkit.SoundCategory.PLAYERS, found > 0 ? 0.5f : 0.8f, 1f);
        }, 20L);
        // a wave of light round the policeman: everyone sees that he scanned
        for (int a = 0; a < 360; a += 15) {
            double r = Math.toRadians(a);
            world.spawnParticle(Particle.DUST, cop.getLocation().add(Math.cos(r) * 2, 0.3, Math.sin(r) * 2), 1, 0, 0, 0, 0, new Particle.DustOptions(Color.fromRGB(0x40c8ff), 1f));
        }
    }

    // ---------------------------------------------------------------- the handcuffs

    private void tryCuff(Player cop, Mannequin m) {
        if (phase != Phase.PLAYING || !police.contains(cop.getUniqueId())) return;
        if (!"spy_cuffs".equals(Items.tag(cop.getInventory().getItemInMainHand()))) return;
        if (cop.hasCooldown(Material.TRIPWIRE_HOOK)) {
            Sfx.play(cop, Sfx.ERROR, 0.5f, 1f);
            return;
        }
        if (cop.getLocation().distanceSquared(m.getLocation()) > REACH * REACH) return;
        UUID spy = bodyOwner.get(m.getUniqueId());
        if (spy != null) {
            cop.setCooldown(Material.TRIPWIRE_HOOK, 20);
            Player s = Bukkit.getPlayer(spy);
            if (s != null) arrest(s, cop);
            return;
        }
        Npc n = npcByBody.get(m.getUniqueId());
        if (n != null) wrongArrest(cop, n);
    }

    private void wrongArrest(Player cop, Npc n) {
        cop.setCooldown(Material.TRIPWIRE_HOOK, CUFF_COOLDOWN);
        cop.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, WRONG_SLOW, 1, false, false));
        wrong.merge(cop.getUniqueId(), 1, Integer::sum);
        cop.showTitle(Title.title(Text.mm(Lang.t(cop, "spy.wrong.title")), Text.mm(Lang.t(cop, "spy.wrong.sub", CUFF_COOLDOWN / 20)),
                Title.Times.times(Duration.ofMillis(150), Duration.ofSeconds(2), Duration.ofMillis(500))));
        Location at = n.m.getLocation();
        world.playSound(at, Sound.ENTITY_VILLAGER_NO, 1f, 1f);
        Sfx.at(cop.getLocation(), "spy.denied", 1.2f, 1f);
        world.spawnParticle(Particle.ANGRY_VILLAGER, at.clone().add(0, 2, 0), 4, 0.3, 0.2, 0.3, 0);
        n.flee();
        for (Player o : online()) {
            if (o.equals(cop)) continue;
            Text.msg(o, Lang.t(o, "spy.news.head"));
            Lang.msg(o, "spy.wrong.all", eu.theredline.core.Disguise.shown(cop));
        }
    }

    /**
     * Caught: the disguise stops, bows its head and holds out its hands in cuffs while red and blue lights
     * spin round it and the siren wails; after two seconds it vanishes in a puff and the spy joins the police.
     */
    private void arrest(Player spy, Player cop) {
        UUID u = spy.getUniqueId();
        if (!spies.remove(u)) return;
        arresting.add(u);
        caught.add(u);
        catches.merge(cop.getUniqueId(), 1, Integer::sum);
        ptokens.merge(cop.getUniqueId(), 2, Integer::sum);
        Body b = bodies.get(u);
        Location at = b != null ? b.m().getLocation() : spy.getLocation();
        spy.closeInventory();
        spy.getInventory().clear();
        spy.setWalkSpeed(0f);
        if (b != null) {
            Location face = at.clone();
            face.setDirection(cop.getLocation().toVector().subtract(at.toVector()).setY(0));
            face.setPitch(35f);
            b.m().teleport(face);
            b.m().setBodyYaw(face.getYaw());
            b.m().setPose(Pose.SNEAKING, true);
            b.m().getEquipment().setItemInMainHand(cuffs(null));
            b.m().getEquipment().setItemInOffHand(cuffs(null));
        }
        cop.swingMainHand();
        Sfx.at(at, "spy.cuffs", 1.5f, 1f);
        world.playSound(at, "rlgmng:spy.radio_beep", org.bukkit.SoundCategory.VOICE, 1f, 1f);
        // the spy's own screen goes dark while they are led away
        spy.addPotionEffect(new PotionEffect(PotionEffectType.DARKNESS, 70, 0, false, false));
        spy.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, 60, 6, false, false));
        Map<Lang.Language, TextDisplay> tag = life.signs(at.clone().add(0, 2.4, 0), true, l -> "<red><bold>⛓ " + Lang.t(l, "spy.cuffed.tag"));
        siren(map().police(), 6);
        flash();
        spy.showTitle(Title.title(Text.mm(Lang.t(spy, "spy.caught.title")), Text.mm(Lang.t(spy, "spy.caught.sub", eu.theredline.core.Disguise.shown(cop))),
                Title.Times.times(Duration.ofMillis(100), Duration.ofSeconds(3), Duration.ofMillis(800))));
        cop.showTitle(Title.title(Text.mm(Lang.t(cop, "spy.got.title")), Text.mm(Lang.t(cop, "spy.got.sub", eu.theredline.core.Disguise.shown(spy), spies.size())),
                Title.Times.times(Duration.ofMillis(150), Duration.ofSeconds(2), Duration.ofMillis(500))));
        Sfx.play(cop, Sfx.KILL);
        for (Player o : online()) {
            if (o.equals(cop) || o.equals(spy)) continue;
            o.showTitle(Title.title(Text.mm(Lang.t(o, "spy.cuffed.all.title")), Text.mm(Lang.t(o, "spy.cuffed.all.sub", spies.size())),
                    Title.Times.times(Duration.ofMillis(100), Duration.ofMillis(1500), Duration.ofMillis(400))));
        }
        announce("spy.caught.all", eu.theredline.core.Disguise.shown(spy), eu.theredline.core.Disguise.shown(cop), spies.size());
        updateGame();

        int round = roundNo;
        int[] t = {0};
        Bukkit.getScheduler().runTaskTimer(plugin, task -> {
            if (round != roundNo) {
                task.cancel();
                tag.values().forEach(Entity::remove);
                return;
            }
            t[0]++;
            // the cuffed person: first holds out the hands, then the head goes down; a second click of the cuffs
            if (b != null && b.m().isValid()) {
                if (t[0] == 1) b.m().setPose(Pose.STANDING, true);
                if (t[0] == 10) {
                    b.m().setPose(Pose.SNEAKING, true);
                    Sfx.at(at, "spy.cuffs", 1.2f, 1.15f);
                }
                if (t[0] > 22 && t[0] < 40) {
                    // led a few steps towards the policeman
                    Location l = b.m().getLocation();
                    org.bukkit.util.Vector to = cop.getLocation().toVector().subtract(l.toVector()).setY(0);
                    if (to.lengthSquared() > 2.2) b.m().teleport(l.add(to.normalize().multiply(0.08)));
                }
            }
            if (t[0] % 10 == 0 || t[0] % 10 == 5)
                world.spawnParticle(Particle.DUST, at.clone().add(0, 2.1, 0), 3, 0.25, 0.05, 0.25, 0,
                        new Particle.DustOptions(t[0] % 10 == 0 ? Color.fromRGB(0xff2020) : Color.fromRGB(0x2050ff), 1.2f));
            if (t[0] % 5 == 0) tag.forEach((l, d) -> d.text(Text.mm(((t[0] / 5) % 2 == 0 ? "<red>" : "<blue>") + "<bold>⛓ " + Lang.t(l, "spy.cuffed.tag"))));
            if (t[0] < 45) return;
            task.cancel();
            tag.values().forEach(Entity::remove);
            removeBody(u, true);
            arresting.remove(u);
            Player s = Bukkit.getPlayer(u);
            if (s != null && players.contains(u) && !open()) turnPolice(s);
            plugin.gameLobby().refreshVisibility();
            checkWin();
        }, 1L, 1L);
    }

    /** A caught spy joins the police: they come out at the police start in uniform with cuffs and a scanner. */
    private void turnPolice(Player p) {
        SpyMap m = map();
        police.add(p.getUniqueId());
        p.closeInventory();
        p.setGameMode(GameMode.ADVENTURE);
        p.setWalkSpeed(0.2f);
        p.removePotionEffect(PotionEffectType.DARKNESS);
        p.getInventory().clear();
        p.getInventory().setArmorContents(null);
        p.teleport(m.police());
        uniform(p);
        p.removePotionEffect(PotionEffectType.SLOWNESS);
        p.showTitle(Title.title(Text.mm(Lang.t(p, "spy.turned.title")), Text.mm(Lang.t(p, "spy.turned.sub")),
                Title.Times.times(Duration.ofMillis(200), Duration.ofSeconds(3), Duration.ofMillis(700))));
        p.playSound(p.getLocation(), Sound.BLOCK_BELL_USE, 1f, 1.2f);
        announce("spy.turned.all", eu.theredline.core.Disguise.shown(p));
        updateGame();
    }

    // ---------------------------------------------------------------- the spies' taunt

    private static final int TAUNT_COOLDOWN = 300, TAUNT_COINS = 5;

    private ItemStack tauntItem(Player p) {
        return Items.tag(Items.make(Material.AMETHYST_SHARD, Lang.t(p, "spy.taunt.name"), Lang.lines(p, "spy.taunt.lore", TAUNT_COINS, TAUNT_COOLDOWN / 20)), "spy_taunt");
    }

    /** A cheeky sound from the spy's disguise: everyone near hears where it came from, the spy gets coins for the risk. */
    private void taunt(Player p) {
        if (p.hasCooldown(Material.AMETHYST_SHARD)) {
            notice(p, Lang.t(p, "spy.taunt.wait", (p.getCooldown(Material.AMETHYST_SHARD) + 19) / 20));
            return;
        }
        p.setCooldown(Material.AMETHYST_SHARD, TAUNT_COOLDOWN);
        tauntSound(p);
        plugin.gameCoins(p, TAUNT_COINS, Lang.t(p, "spy.taunt.reason"));
        notice(p, Lang.t(p, "spy.taunt.done", TAUNT_COINS));
    }

    /** The taunt itself: a sound from the spy's disguise, heard by everyone near (the police are told). */
    private void tauntSound(Player p) {
        Body b = bodies.get(p.getUniqueId());
        Location at = b != null && b.m().isValid() ? b.m().getLocation().add(0, 1.6, 0) : p.getEyeLocation();
        swing(p.getUniqueId());
        tauntAt(at);
    }

    private void tauntAt(Location at) {
        // recorded taunts (CC0, Freesound) and a few of the game's own voices
        switch (rnd.nextInt(7)) {
            case 0 -> Sfx.at(at, "spy.taunt_whistle", 2f, 1f);
            case 1 -> Sfx.at(at, "spy.taunt_horn", 2f, 1f);
            case 2 -> Sfx.at(at, "spy.taunt_laugh", 2f, 1f);
            case 3 -> Sfx.at(at, "spy.taunt_kazoo", 2f, 1f);
            case 4 -> world.playSound(at, Sound.ENTITY_VILLAGER_CELEBRATE, 2f, 1.1f);
            case 5 -> world.playSound(at, Sound.ENTITY_GOAT_SCREAMING_AMBIENT, 2f, 1f);
            default -> world.playSound(at, Sound.ENTITY_WITCH_CELEBRATE, 2f, 1.2f);
        }
        world.spawnParticle(Particle.NOTE, at.clone().add(0, 0.6, 0), 3, 0.3, 0.2, 0.3, 1);
        for (Player o : online(police)) notice(o, Lang.t(o, "spy.taunt.heard"));
    }

    /** After this long without a task, a spy's disguise starts taunting by itself, and then every {@link #IDLE_EVERY} s. */
    private static final int IDLE_GRACE = 40, IDLE_EVERY = 12;

    private void lazySpies() {
        for (Player p : online(spies)) {
            UUID u = p.getUniqueId();
            if (arresting.contains(u)) continue;
            int s = idle.merge(u, 1, Integer::sum);
            if (s == IDLE_GRACE - 10) {
                notice(p, Lang.t(p, "spy.idle.warn", 10));
                Sfx.play(p, Sfx.ERROR, 0.5f, 0.8f);
            } else if (s >= IDLE_GRACE && (s - IDLE_GRACE) % IDLE_EVERY == 0) {
                tauntSound(p);
                notice(p, Lang.t(p, "spy.idle.taunt"));
            }
        }
    }

    /** A task was just finished: the police see the station glow red through the walls for a second. */
    private void revealStation(SpyMap.Station s) {
        Location at = new Location(world, s.bx(), SpyMap.Y + 1, s.bz());
        Material block = world.getBlockAt(at).getType();
        if (block.isAir() || !block.isBlock()) block = s.kind().block;
        Material shown = block;
        org.bukkit.entity.BlockDisplay d = world.spawn(at.clone().add(-0.01, -0.01, -0.01), org.bukkit.entity.BlockDisplay.class, e -> {
            e.setBlock(shown.createBlockData());
            e.setTransformation(new org.bukkit.util.Transformation(new org.joml.Vector3f(), new org.joml.AxisAngle4f(), new org.joml.Vector3f(1.02f), new org.joml.AxisAngle4f()));
            e.setGlowing(true);
            e.setGlowColorOverride(Color.RED);
            e.setBrightness(new Display.Brightness(15, 15));
            e.setVisibleByDefault(false);
            e.setPersistent(false);
        });
        List<Player> cops = online(police);
        for (Player o : cops) o.showEntity(plugin, d);
        Location top = at.clone().add(0.5, 1, 0.5);
        Particle.DustOptions red = new Particle.DustOptions(Color.RED, 1.6f);
        for (int t = 0; t < 20; t += 4) {
            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                for (Player o : cops) if (o.isOnline() && o.getWorld().equals(world))
                    for (int y = 0; y < 14; y++) o.spawnParticle(Particle.DUST, top.clone().add(0, y * 0.6, 0), 2, 0.1, 0.1, 0.1, 0, red, true);
            }, t);
        }
        Bukkit.getScheduler().runTaskLater(plugin, d::remove, 20L);
    }

    // ---------------------------------------------------------------- the end

    private void checkWin() {
        if (phase != Phase.PLAYING && phase != Phase.HIDE) return;
        if (spies.isEmpty() && arresting.isEmpty()) endGame(true, "spy.reason.allcaught");
        else if (online(police).isEmpty()) endGame(false, "spy.reason.nopolice");
        // (time out while the last one is being led away: the arrest counts)
        else if (phase == Phase.PLAYING && timeLeft <= 0 && !spies.isEmpty()) endGame(false, "spy.reason.time");
    }

    private String name(UUID u) {
        String n = Bukkit.getOfflinePlayer(u).getName();
        return n == null ? "?" : n;
    }

    private void endGame(boolean policeWin, String reasonKey) {
        phase = Phase.ENDING;
        endTimer = 8;
        life.stop();
        // the disguises come off: everyone sees who the spies were
        for (UUID u : new ArrayList<>(bodies.keySet())) removeBody(u, true);
        plugin.gameLobby().refreshVisibility();
        for (Player p : online(spies)) {
            p.closeInventory();
            p.addPotionEffect(new PotionEffect(PotionEffectType.GLOWING, endTimer * 20, 0, false, false));
        }
        for (Player p : online(police)) {
            p.setWalkSpeed(0.2f);
            p.removePotionEffect(PotionEffectType.BLINDNESS);
        }
        for (Player p : online()) {
            String title = Lang.t(p, policeWin ? "spy.win.police" : "spy.win.spies");
            String reason = Lang.t(p, reasonKey);
            p.showTitle(Title.title(Text.mm(title), Text.mm("<gray>" + reason),
                    Title.Times.times(Duration.ofMillis(300), Duration.ofSeconds(5), Duration.ofMillis(800))));
            boolean won = policeWin == police.contains(p.getUniqueId());
            if (won) {
                Sfx.play(p, Sfx.VICTORY);
                plugin.victory().winner(p, "spy", 1, () -> endTimer = 1, policeWin ? "spy.win.police" : "spy.win.spies");
            } else p.playSound(p.getLocation(), Sound.ENTITY_WITHER_DEATH, 0.6f, 1f);
            Text.msg(p, "<dark_gray>-----------------------------------");
            Text.msg(p, title + " <gray>- " + reason);
            for (UUID c : police) Lang.msg(p, "spy.summary.police", name(c), catches.getOrDefault(c, 0), wrong.getOrDefault(c, 0));
            for (UUID s : allSpies) Lang.msg(p, caught.contains(s) ? "spy.summary.caught" : "spy.summary.free", name(s), tasks.getOrDefault(s, 0));
            Text.msg(p, "<dark_gray>-----------------------------------");
        }
        for (UUID u : players) {
            Player p = Bukkit.getPlayer(u);
            if (p == null) continue;
            PlayerData d = plugin.data(p);
            boolean cop = police.contains(u), turned = caught.contains(u);
            // a caught spy shares the police's win only with an arrest of their own, and gets less
            boolean won = policeWin == cop && (!turned || catches.getOrDefault(u, 0) > 0);
            d.spyGames++;
            d.spyCatches += catches.getOrDefault(u, 0);
            d.spyTasks += tasks.getOrDefault(u, 0);
            long coins = 15 + 5L * tasks.getOrDefault(u, 0) + 20L * catches.getOrDefault(u, 0);
            if (won) {
                d.spyWins++;
                coins += turned ? 25 : 60;
            }
            plugin.gameCoins(p, coins, Lang.t(p, won ? "reason.victory" : "reason.participation"));
        }
        plugin.dataStore().markDirty();
        updateGame();
    }

    private void finish() {
        for (Player p : online()) {
            hideAll(p, gameBars);
            p.setWalkSpeed(0.2f);
            p.getInventory().clear();
            p.getInventory().setArmorContents(null);
            plugin.lobby().sendToLobby(p, true);
        }
        reset();
        clearArena();
        tickets(false);
        phase = Phase.IDLE;
        plugin.gameLobby().refreshVisibility();
    }

    public void leaveGame(Player p) {
        UUID u = p.getUniqueId();
        if (!players.contains(u)) return;
        boolean wasSpy = spies.remove(u);
        arresting.remove(u);
        removeBody(u, wasSpy);
        police.remove(u);
        players.remove(u);
        hideAll(p, gameBars);
        p.closeInventory();
        p.setWalkSpeed(0.2f);
        p.getInventory().clear();
        p.getInventory().setArmorContents(null);
        if (p.isOnline()) {
            plugin.lobby().sendToLobby(p, true);
            Lang.msg(p, "queue.leftround");
        }
        if (phase == Phase.HIDE || phase == Phase.PLAYING) for (Player o : online()) Lang.msg(o, "spy.left.other", eu.theredline.core.Disguise.shown(p));
        plugin.gameLobby().refreshVisibility();
        checkWin();
        if (players.isEmpty() && !open()) {
            reset();
            clearArena();
            tickets(false);
            phase = Phase.IDLE;
        }
    }

    public void shutdown() {
        for (Player p : online()) {
            hideAll(p, gameBars);
            p.setWalkSpeed(0.2f);
            p.getInventory().clear();
            p.getInventory().setArmorContents(null);
            if (!open()) p.teleport(plugin.lobby().spawn());
        }
        clearArena();
    }

    private void clearArena() {
        if (world == null) return;
        for (Entity e : world.getEntities()) if (e.getScoreboardTags().contains(TAG)) e.remove();
    }

    private void tickets(boolean on) {
        World w = world;
        for (int cx = -CHUNKS; cx < CHUNKS; cx++)
            for (int cz = -CHUNKS; cz < CHUNKS; cz++) {
                if (on) eu.theredline.core.Worlds.hold(plugin, w, cx, cz, () -> !open() && world == w);
                else w.removePluginChunkTicket(cx, cz, plugin);
            }
    }

    // ---------------------------------------------------------------- events

    private boolean inArena(Entity e) {
        return world != null && e.getWorld().equals(world) && !open();
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onDamage(EntityDamageEvent e) {
        if (world == null || !e.getEntity().getWorld().equals(world)) return;
        e.setCancelled(true);
        if (e instanceof EntityDamageByEntityEvent ed && ed.getDamager() instanceof Player cop && e.getEntity() instanceof Mannequin m) tryCuff(cop, m);
        if (e instanceof EntityDamageByEntityEvent ed && ed.getDamager() instanceof Player spy && e.getEntity() instanceof Player cop) stun(spy, cop);
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onInteractEntity(PlayerInteractEntityEvent e) {
        if (!inArena(e.getPlayer()) || !e.getRightClicked().getScoreboardTags().contains(TAG)) return;
        e.setCancelled(true);
        if (e.getRightClicked() instanceof Mannequin m && e.getHand() == EquipmentSlot.HAND) tryCuff(e.getPlayer(), m);
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onInteract(PlayerInteractEvent e) {
        Player p = e.getPlayer();
        if (!inArena(p)) return;
        if (e.getAction() == Action.PHYSICAL) {
            e.setCancelled(true);
            return;
        }
        if (e.getAction() == Action.RIGHT_CLICK_BLOCK) e.setUseInteractedBlock(Event.Result.DENY);
        if (e.getHand() == EquipmentSlot.HAND && (e.getAction() == Action.RIGHT_CLICK_AIR || e.getAction() == Action.RIGHT_CLICK_BLOCK)) {
            String tag = Items.tag(p.getInventory().getItemInMainHand());
            if ("spy_taunt".equals(tag) && spies.contains(p.getUniqueId()) && phase == Phase.PLAYING) {
                e.setCancelled(true);
                taunt(p);
                return;
            }
            if ("spy_shop".equals(tag) && spies.contains(p.getUniqueId())) {
                e.setCancelled(true);
                shop(p);
                return;
            }
            if ("spy_pshop".equals(tag) && police.contains(p.getUniqueId())) {
                e.setCancelled(true);
                policeShop(p);
                return;
            }
            if ("spy_scanner".equals(tag) && police.contains(p.getUniqueId()) && phase == Phase.PLAYING) {
                e.setCancelled(true);
                scan(p);
                return;
            }

        }
        if (e.getHand() != EquipmentSlot.HAND || phase != Phase.PLAYING) return;
        if (spies.contains(p.getUniqueId()) && e.getAction() == Action.RIGHT_CLICK_BLOCK && e.getClickedBlock() != null) {
            int si = stationAt(e.getClickedBlock());
            if (si < 0) return;
            e.setCancelled(true);
            if (p.getLocation().distanceSquared(e.getClickedBlock().getLocation().add(0.5, 0, 0.5)) > 4.5 * 4.5) return;
            useStation(p, si);
        }
    }

    @EventHandler
    public void onSwing(PlayerAnimationEvent e) {
        if (spies.contains(e.getPlayer().getUniqueId())) swing(e.getPlayer().getUniqueId());
    }

    @EventHandler(ignoreCancelled = true)
    public void onMove(PlayerMoveEvent e) {
        if (phase != Phase.HIDE || !police.contains(e.getPlayer().getUniqueId())) return;
        Location f = e.getFrom(), t = e.getTo();
        if (f.getX() != t.getX() || f.getZ() != t.getZ() || t.getY() > f.getY()) {
            Location back = f.clone();
            back.setYaw(t.getYaw());
            back.setPitch(t.getPitch());
            e.setTo(back);
        }
    }

    @EventHandler
    public void onFood(FoodLevelChangeEvent e) {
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

    @EventHandler
    public void onSwap(PlayerSwapHandItemsEvent e) {
        if (inArena(e.getPlayer())) e.setCancelled(true);
    }

    @EventHandler
    public void onInventory(InventoryClickEvent e) {
        if (e.getWhoClicked() instanceof Player p && inArena(p) && !(e.getView().getTopInventory().getHolder() instanceof Menu)) e.setCancelled(true);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        if (players.contains(e.getPlayer().getUniqueId())) leaveGame(e.getPlayer());
    }
}
