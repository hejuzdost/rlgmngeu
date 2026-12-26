package eu.theredline.core.ttt;

import com.destroystokyo.paper.profile.PlayerProfile;
import com.destroystokyo.paper.profile.ProfileProperty;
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
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.AbstractArrow;
import org.bukkit.entity.Arrow;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Item;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.event.entity.EntityShootBowEvent;
import org.bukkit.event.entity.FoodLevelChangeEvent;
import org.bukkit.event.entity.ProjectileHitEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerPickupArrowEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerSwapHandItemsEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.SkullMeta;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scoreboard.Team;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.joml.AxisAngle4f;
import org.joml.Vector3f;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Random;
import java.util.Set;
import java.util.UUID;

/**
 * TTT - Murder Mystery on the maps in MmMap.
 * One Killer (knife), one Detective (bow), everyone else Innocent.
 * Innocents collect gold: 8 gold buys a bow. Shooting an innocent kills the shooter too.
 * The killer can throw the knife (right click) and earns a point per kill for the killer shop
 * (C4, an invisible knife, a disguise, a fake detective bow, a sprint, a blackout) - points last one round.
 */
public final class TTT implements Listener, eu.theredline.core.Arena {
    public enum Phase { IDLE, COUNTDOWN, PLAYING, ENDING }

    public enum Role {
        KILLER("ttt.role.killer"), DETECTIVE("ttt.role.detective"), INNOCENT("ttt.role.innocent");
        final String label;

        Role(String label) {
            this.label = label;
        }
    }

    private enum Cause { KNIFE, ARROW, BOMB, SHOT_INNOCENT, VOID, LEFT }

    private static final int GRACE = 10, GOLD_FOR_BOW = 8, MAX_GOLD = 14, ARROW_RECHARGE_TICKS = 60;
    private static final int THROW_COOLDOWN_TICKS = 100, DISGUISE_SECONDS = 30, FAKE_BOW_SECONDS = 10, SPEED_SECONDS = 10, BLACKOUT_SECONDS = 5;
    /** (25 blocks through every wall was half the map: whoever had three kills had won) */
    private static final double C4_RADIUS = 9.0;
    private static final int SMOKE_SECONDS = 8, RADAR_SECONDS = 20, TELEPORT_RANGE = 25;

    private final RedlineCore plugin;
    private final Random rnd = new Random();
    private World world;

    private final LinkedHashSet<UUID> queue = new LinkedHashSet<>();
    private final List<UUID> players = new ArrayList<>();
    private final Set<UUID> alive = new HashSet<>();
    private final Map<UUID, Role> roles = new HashMap<>();
    private final Map<UUID, Integer> gold = new HashMap<>();
    private final Map<UUID, Integer> kills = new HashMap<>();
    private UUID killer, detective, hero;
    private Phase phase = Phase.IDLE;
    private int countdown, timeLeft, elapsed, endTimer;

    /** The killer shop: points (one per kill, this round only) and what was bought. */
    private int killerPoints, disguiseLeft, fakeBowLeft, radarLeft;
    private boolean invisibleKnife;
    private Location c4;
    private ItemDisplay c4Display;
    private PlayerProfile realProfile;

    /** One boss bar per language, so everyone reads it in their own. */
    private final Map<Lang.Language, BossBar> queueBars = new EnumMap<>(Lang.Language.class);
    private final Map<Lang.Language, BossBar> gameBars = new EnumMap<>(Lang.Language.class);

    {
        for (Lang.Language l : Lang.Language.values()) {
            queueBars.put(l, BossBar.bossBar(Component.empty(), 0f, BossBar.Color.YELLOW, BossBar.Overlay.PROGRESS));
            gameBars.put(l, BossBar.bossBar(Component.empty(), 1f, BossBar.Color.RED, BossBar.Overlay.NOTCHED_20));
        }
    }

    private BossBar qbar(Player p) { return queueBars.get(Lang.of(p)); }
    private BossBar gbar(Player p) { return gameBars.get(Lang.of(p)); }

    private static void hideAll(Player p, Map<Lang.Language, BossBar> bars) {
        for (BossBar b : bars.values()) p.hideBossBar(b);
    }

    private final int id;

    public TTT(RedlineCore plugin, int id) {
        this.plugin = plugin;
        this.id = id;
    }

    public void start() {
        for (MmMap.Def d : MmMap.ALL) maps.add(MmMap.load(plugin, d, id));
        world = maps.get(0).world;
        Bukkit.getScheduler().runTaskTimer(plugin, this::second, 20L, 20L);
        Bukkit.getScheduler().runTaskTimer(plugin, this::hideKnife, 1L, 1L);
    }

    /** The maps (MmMap.ALL); the players vote for the next one. */
    private final List<MmMap> maps = new ArrayList<>();

    /** For the map editor: spawns the way the game picks them on this map by itself (world "ttt_<key>"); empty when it isn't loaded. */
    public List<int[]> autoSpawns(String world, int n) {
        for (MmMap m : maps) if (world.equals("ttt_" + m.def.key())) return m.autoSpawns(n, new java.util.Random());
        return List.of();
    }

    /** The map of the world being played. */
    private MmMap map() {
        for (MmMap m : maps) if (m.world.equals(world)) return m;
        return maps.get(0);
    }
    private int mapIndex;

    private final eu.theredline.core.MapVote votes = new eu.theredline.core.MapVote();

    public eu.theredline.core.MapVote votes() { return votes; }

    public java.util.Collection<UUID> voters() { return queue; }

    public String[] mapNames() { return MmMap.ALL.stream().map(MmMap.Def::name).toArray(String[]::new); }

    public org.bukkit.Material[] mapIcons() { return MmMap.ALL.stream().map(MmMap.Def::icon).toArray(org.bukkit.Material[]::new); }

    /** The map being played, or the next one while players wait. */
    public String mapName() {
        boolean waiting = phase == Phase.IDLE || phase == Phase.COUNTDOWN;
        int i = waiting ? votes.leader(Math.max(1, maps.size()), mapIndex + 1, queue) : Math.floorMod(mapIndex, Math.max(1, maps.size()));
        return mapNames()[Math.floorMod(i, mapNames().length)];
    }

    public World world() { return world; }
    // ---------------------------------------------------------------- server (Arena)

    public int id() { return id; }
    public int waiting() { return queue.size(); }
    public boolean open() { return phase == Phase.IDLE || phase == Phase.COUNTDOWN; }
    @Override public int startsIn() { return phase == Phase.COUNTDOWN ? countdown : -1; }
    public int capacity() { return max(); }
    public static boolean isMapWorld(World w) {
        return w.getName().startsWith("ttt_");
    }

    private int min() { return Math.max(1, plugin.getConfig().getInt("ttt.min-players", 3)); }
    private int max() { return plugin.getConfig().getInt("ttt.max-players", 12); }
    private int round() { return plugin.getConfig().getInt("ttt.round-seconds", 300); }

    /** Players in the current round plus the queue (shown above the TTT character). */
    public int playingCount() {
        return (phase == Phase.PLAYING || phase == Phase.ENDING ? players.size() : 0) + queue.size();
    }

    public boolean inQueue(Player p) {
        return queue.contains(p.getUniqueId());
    }

    public boolean isPlaying(Player p) {
        return (phase == Phase.PLAYING || phase == Phase.ENDING) && players.contains(p.getUniqueId());
    }

    public String statusLine(Player viewer) {
        return switch (phase) {
            case IDLE -> Lang.t(viewer, "ttt.status.idle", queue.size(), min());
            case COUNTDOWN -> Lang.t(viewer, "ttt.status.countdown", countdown);
            case PLAYING, ENDING -> Lang.t(viewer, "ttt.status.ingame", alive.size());
        };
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
        if (!plugin.lobby().isLobby(p.getWorld())) {
            Lang.msg(p, "ttt.lobbyfirst");
            return;
        }
        if (!queue.add(p.getUniqueId())) {
            Lang.msg(p, "ttt.already");
            return;
        }
        plugin.bedwars().leaveQueue(p);
        plugin.buildBattle().leaveQueue(p);
        plugin.pillars().leaveQueue(p);
        plugin.speedBuilders().leaveQueue(p);
        plugin.duels().leaveQueue(p);
        plugin.blockParty().leaveQueue(p);
        plugin.partyGames().leaveQueue(p);
        plugin.spy().leaveQueue(p);
        Lang.msg(p, "ttt.joined", queue.size(), max());
        if (phase == Phase.PLAYING || phase == Phase.ENDING) Lang.msg(p, "ttt.next");
        p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_PLING, 0.8f, 1.5f);
        p.showBossBar(qbar(p));
        plugin.gameLobby().enter(p);
        updateQueueBar();
    }

    // ---------------------------------------------------------------- role passes

    private static final long KILLER_PASS = 300, DETECTIVE_PASS = 150;
    private static final int MAX_LUCK = 30;
    /** Bought for the next round: 3x the chance of getting that role. Refunded when you leave the queue. */
    private final java.util.Map<UUID, Role> passes = new java.util.HashMap<>();

    public void passMenu(Player p) {
        Role has = passes.get(p.getUniqueId());
        eu.theredline.core.Menu m = eu.theredline.core.Menu.paint(p, 4, Lang.t(p, "ttt.pass.title"));
        m.big(0, 0, 3, eu.theredline.core.MenuPaint.RED, "iron_sword", Items.make(Material.IRON_SWORD, Lang.t(p, "ttt.pass.killer"), Lang.lines(p, has == Role.KILLER ? "ttt.pass.owned" : "ttt.pass.lore", eu.theredline.core.Vip.discount(p, KILLER_PASS))),
                "PRŮKAZ VRAHA|~" + (has == Role.KILLER ? "MÁŠ KOUPENO" : eu.theredline.core.Vip.discount(p, KILLER_PASS) + " ¤"), "KILLER PASS|~" + (has == Role.KILLER ? "BOUGHT" : eu.theredline.core.Vip.discount(p, KILLER_PASS) + " ¤"),
                e -> buyPass(p, Role.KILLER, eu.theredline.core.Vip.discount(p, KILLER_PASS)));
        m.big(5, -1, 3, eu.theredline.core.MenuPaint.BLUE, "bow", Items.make(Material.BOW, Lang.t(p, "ttt.pass.detective"), Lang.lines(p, has == Role.DETECTIVE ? "ttt.pass.owned" : "ttt.pass.lore", eu.theredline.core.Vip.discount(p, DETECTIVE_PASS))),
                "PRŮKAZ DETEKTIVA|~" + (has == Role.DETECTIVE ? "MÁŠ KOUPENO" : eu.theredline.core.Vip.discount(p, DETECTIVE_PASS) + " ¤"), "DETECTIVE PASS|~" + (has == Role.DETECTIVE ? "BOUGHT" : eu.theredline.core.Vip.discount(p, DETECTIVE_PASS) + " ¤"),
                e -> buyPass(p, Role.DETECTIVE, eu.theredline.core.Vip.discount(p, DETECTIVE_PASS)));
        m.button(27, 9, eu.theredline.core.MenuPaint.GOLD, Items.make(Material.GOLD_INGOT, Lang.t(p, "shop.balance", Text.fmt(plugin.data(p).coins))), null);
        m.fill(Material.BLACK_STAINED_GLASS_PANE);
        p.openInventory(m.getInventory());
    }

    private void buyPass(Player p, Role role, long price) {
        if (!inQueue(p)) return;
        if (passes.containsKey(p.getUniqueId())) {
            Lang.msg(p, "ttt.pass.already");
            return;
        }
        if (!plugin.takeCoins(p, price)) {
            Lang.msg(p, "shop.nomoney", Text.fmt(price), Text.fmt(plugin.data(p).coins));
            return;
        }
        passes.put(p.getUniqueId(), role);
        p.closeInventory();
        eu.theredline.core.Sfx.play(p, eu.theredline.core.Sfx.LEVELUP, 0.7f, 1.4f);
        Lang.msg(p, "ttt.pass.bought", Lang.t(p, role.label));
    }

    /** Picks a player for a role; a pass for that role counts three times. */
    private Player weighted(List<Player> from, Role role) {
        int total = 0;
        for (Player p : from) total += roleWeight(p, role);
        int n = rnd.nextInt(total);
        for (Player p : from) {
            n -= roleWeight(p, role);
            if (n < 0) return p;
        }
        return from.get(0);
    }

    /** One ticket, one more for every game without that role, all of it three times with a pass. */
    private int roleWeight(Player p, Role role) {
        var d = plugin.data(p);
        int luck = role == Role.KILLER ? d.tttKillerLuck : d.tttDetectiveLuck;
        return (1 + Math.min(luck, MAX_LUCK)) * (passes.get(p.getUniqueId()) == role ? 3 : 1);
    }

    /** The player's chance of the role among those waiting now, in percent. */
    public int roleChance(Player p, Role role) {
        int total = 0;
        List<Player> all = queued();
        for (Player o : all) total += roleWeight(o, role);
        return total == 0 ? 0 : Math.min(100, Math.round(100f * roleWeight(p, role) / total));
    }

    /** Those who didn't get a role are closer to it next time; those who did start over. */
    private void updateLuck(List<Player> ps) {
        for (Player p : ps) {
            var d = plugin.data(p);
            d.tttKillerLuck = p.getUniqueId().equals(killer) ? 0 : d.tttKillerLuck + 1;
            d.tttDetectiveLuck = p.getUniqueId().equals(detective) ? 0 : d.tttDetectiveLuck + 1;
        }
        plugin.dataStore().markDirty();
    }

    public void leaveQueue(Player p) {
        if (!queue.remove(p.getUniqueId())) return;
        Role pass = passes.remove(p.getUniqueId());
        if (pass != null) plugin.addCoins(p, eu.theredline.core.Vip.discount(p, pass == Role.KILLER ? KILLER_PASS : DETECTIVE_PASS), Lang.t(p, "ttt.pass.refund"));
        hideAll(p, queueBars);
        Lang.msg(p, "ttt.leftqueue");
        plugin.lobby().giveLobbyItems(p);
        plugin.gameLobby().exitIfIdle(p);
        updateQueueBar();
    }

    public void forceStart(CommandSender s) {
        if (phase == Phase.PLAYING || phase == Phase.ENDING) {
            Lang.msg(s, "ttt.err.running");
            return;
        }
        if (queue.isEmpty()) {
            Lang.msg(s, "ttt.err.empty");
            return;
        }
        startGame();
    }

    public void forceStop(CommandSender s) {
        if (phase != Phase.PLAYING) {
            Lang.msg(s, "ttt.err.norun");
            return;
        }
        endGame(false, "ttt.reason.admin");
    }

    // ---------------------------------------------------------------- clock

    private void second() {
        queue.removeIf(u -> Bukkit.getPlayer(u) == null);
        switch (phase) {
            case IDLE -> {
                if (queue.size() >= min()) {
                    phase = Phase.COUNTDOWN;
                    countdown = WAIT;
                    queueMsg("ttt.enough", countdown);
                }
            }
            case COUNTDOWN -> {
                if (queue.size() < min()) {
                    phase = Phase.IDLE;
                    queueMsg("ttt.notenough");
                } else {
                    if (queue.size() >= max() && countdown > 10) {
                        countdown = 10;
                        queueMsg("queue.full", countdown);
                    }
                    countdown--;
                    if (countdown <= 5 && countdown > 0) {
                        for (Player p : queued()) {
                            p.showTitle(Title.title(Text.mm("<red>" + countdown), Text.mm(Lang.t(p, "ttt.starting")),
                                    Title.Times.times(Duration.ZERO, Duration.ofMillis(1100), Duration.ZERO)));
                            eu.theredline.core.Sfx.play(p, eu.theredline.core.Sfx.TICK, 1f, countdown == 1 ? 1.3f : 1f);
                        }
                    }
                    if (countdown <= 0) startGame();
                }
            }
            case PLAYING -> playing();
            case ENDING -> {
                if (--endTimer <= 0) finish();
            }
        }
        updateQueueBar();
    }

    private List<Player> queued() {
        return queue.stream().map(Bukkit::getPlayer).filter(Objects::nonNull).toList();
    }

    private List<Player> online() {
        return players.stream().map(Bukkit::getPlayer).filter(Objects::nonNull).toList();
    }

    private void queueMsg(String key, Object... args) {
        for (Player p : queued()) Lang.msg(p, key, args);
    }

    private void updateQueueBar() {
        float progress = switch (phase) {
            case COUNTDOWN -> Math.max(0f, Math.min(1f, countdown / (float) WAIT));
            case PLAYING, ENDING -> 1f;
            default -> Math.min(1f, queue.size() / (float) min());
        };
        queueBars.forEach((l, bar) -> {
            String text = switch (phase) {
                case COUNTDOWN -> Lang.t(l, "ttt.bar.countdown", countdown, queue.size());
                case PLAYING, ENDING -> Lang.t(l, "ttt.bar.inprogress", queue.size());
                default -> Lang.t(l, "ttt.bar.waiting", queue.size(), min());
            };
            bar.name(Text.mm(text));
            bar.progress(progress);
        });
        for (Player p : queued()) refreshLobbySidebar(p);
    }

    private void refreshLobbySidebar(Player p) {
        plugin.lobby().refreshSidebar(p);
    }

    // ---------------------------------------------------------------- round

    private void startGame() {
        List<Player> ps = new ArrayList<>(queued().stream().sorted(eu.theredline.core.Vip.QUEUE).limit(max()).toList());
        if (ps.isEmpty()) {
            phase = Phase.IDLE;
            return;
        }
        int voted = votes.winner(Math.max(1, maps.size()), mapIndex + 1, queue);
        votes.clear();
        for (Player p : ps) {
            queue.remove(p.getUniqueId());
            hideAll(p, queueBars);
        }
        players.clear();
        alive.clear();
        roles.clear();
        gold.clear();
        kills.clear();
        hero = null;
        killerPoints = 0;
        radarLeft = 0;
        disguiseLeft = 0;
        fakeBowLeft = 0;
        invisibleKnife = false;
        c4 = null;
        c4Display = null;
        realProfile = null;
        clearArena();
        mapIndex = voted;
        world = maps.get(Math.floorMod(mapIndex, maps.size())).world;
        clearArena();

        Collections.shuffle(ps, rnd);
        Player k = weighted(ps, Role.KILLER);
        killer = k.getUniqueId();
        List<Player> rest = new ArrayList<>(ps);
        rest.remove(k);
        detective = rest.isEmpty() ? null : weighted(rest, Role.DETECTIVE).getUniqueId();
        updateLuck(ps);
        for (Player p : ps) passes.remove(p.getUniqueId());
        for (Player p : ps) eu.theredline.core.Sfx.play(p, eu.theredline.core.Sfx.START_MURDER, 0.8f, 1f);
        List<Location> spawns = map().spawnPoints(ps.size(), rnd);
        phase = Phase.PLAYING;
        timeLeft = round();
        elapsed = 0;

        for (int i = 0; i < ps.size(); i++) {
            Player p = ps.get(i);
            UUID u = p.getUniqueId();
            Role role = u.equals(killer) ? Role.KILLER : u.equals(detective) ? Role.DETECTIVE : Role.INNOCENT;
            players.add(u);
            alive.add(u);
            roles.put(u, role);
            gold.put(u, 0);

            p.closeInventory();
            p.teleport(spawns.get(i));
            p.setGameMode(GameMode.ADVENTURE);
            p.getInventory().clear();
            var maxHp = p.getAttribute(Attribute.MAX_HEALTH);
            p.setHealth(maxHp != null ? maxHp.getValue() : 20);
            p.setFoodLevel(20);
            for (PotionEffect e : p.getActivePotionEffects()) p.removePotionEffect(e.getType());
            p.addPotionEffect(new PotionEffect(PotionEffectType.SATURATION, PotionEffect.INFINITE_DURATION, 0, false, false));
            p.showBossBar(gbar(p));

            String sub = switch (role) {
                case KILLER -> Lang.t(p, "ttt.role.sub.killer", GRACE);
                case DETECTIVE -> Lang.t(p, "ttt.role.sub.detective");
                case INNOCENT -> Lang.t(p, "ttt.role.sub.innocent", GOLD_FOR_BOW);
            };
            String roleName = Lang.t(p, role.label);
            p.showTitle(Title.title(Text.mm("<bold>" + roleName), Text.mm(sub),
                    Title.Times.times(Duration.ofMillis(300), Duration.ofSeconds(4), Duration.ofMillis(800))));
            p.playSound(p.getLocation(), role == Role.KILLER ? Sound.ENTITY_WITHER_SPAWN : Sound.BLOCK_BELL_USE, 0.6f, 1f);
            Text.msg(p, "<dark_gray>-----------------------------------");
            Lang.msg(p, "ttt.youare", roleName, sub);
            if (role != Role.KILLER) Lang.msg(p, "ttt.warnshoot");
            else {
                p.getInventory().setItem(8, shopItem(p));
                Lang.msg(p, "ttt.shop.hint");
            }
            Lang.msg(p, "ttt.trust");
            Text.msg(p, "<dark_gray>-----------------------------------");
        }
        // nobody in the round can see name tags above heads
        for (Player p : ps) plugin.names().setHidden(p, true);
        updateGame();
    }

    private void playing() {
        elapsed++;
        timeLeft--;
        if (elapsed < GRACE) {
            for (Player p : online()) p.sendActionBar(Text.mm(Lang.t(p, "ttt.knife.in", GRACE - elapsed)));
        } else if (elapsed == GRACE) {
            Player k = Bukkit.getPlayer(killer);
            if (k != null && alive.contains(killer)) {
                // in the inventory only: nobody sees it until the killer takes it in hand
                if (k.getInventory().getHeldItemSlot() == 1) k.getInventory().setHeldItemSlot(0);
                k.getInventory().setItem(1, knife(k));
            }
            Player d = detective == null ? null : Bukkit.getPlayer(detective);
            if (d != null && alive.contains(detective)) giveBow(d);
            for (Player p : online()) {
                p.sendActionBar(Text.mm(Lang.t(p, "ttt.knife.now")));
                p.playSound(p.getLocation(), Sound.ENTITY_ELDER_GUARDIAN_CURSE, 0.4f, 1.2f);
            }
        }
        if (elapsed % 4 == 0) spawnGold();
        perkSecond();
        if (timeLeft == 60) for (Player p : online()) Lang.msg(p, "ttt.oneminute");
        updateGame();
        if (timeLeft <= 0) endGame(false, "ttt.reason.time");
    }

    private void updateGame() {
        gameBars.forEach((l, bar) -> {
            bar.name(Text.mm(Lang.t(l, "ttt.bar.game", Text.mmss(timeLeft), alive.size())));
            bar.progress(Math.max(0f, Math.min(1f, timeLeft / (float) round())));
        });
        for (Player p : online()) gameSidebar(p);
    }

    private void gameSidebar(Player p) {
        UUID u = p.getUniqueId();
        Role r = roles.get(u);
        if (r == null) return;
        List<String> lines = new ArrayList<>();
        lines.add(Lang.t(p, "ttt.sb.role", Lang.t(p, r.label) + (alive.contains(u) ? "" : Lang.t(p, "ttt.sb.dead"))));
        lines.add(Lang.t(p, "ttt.sb.time", Text.mmss(timeLeft)));
        if (r == Role.KILLER) {
            lines.add(Lang.t(p, "ttt.sb.kills", kills.getOrDefault(u, 0)));
            lines.add(Lang.t(p, "ttt.sb.points", killerPoints));
        }
        else lines.add(Lang.t(p, "ttt.sb.gold", gold.getOrDefault(u, 0), GOLD_FOR_BOW));
        lines.add(" ");
        lines.add(Lang.t(p, "ttt.sb.detective", Lang.t(p, detective == null ? "ttt.sb.none" : alive.contains(detective) ? "ttt.sb.isalive" : "ttt.sb.isdead")));
        eu.theredline.core.Boards.gameBoard(p, map().def.name(), "<red><bold>☠ MURDER MYSTERY", lines);
    }

    private void spawnGold() {
        List<Player> living = online().stream().filter(p -> alive.contains(p.getUniqueId()) && inArena(p)).toList();
        if (living.isEmpty()) return;
        List<Item> lying = new ArrayList<>();
        for (Item i : world.getEntitiesByClass(Item.class)) if (isGold(i)) lying.add(i);
        if (lying.size() >= MAX_GOLD) {
            // the map is full: the ingot nobody is anywhere near makes room for a new one
            Item far = null;
            double farD = 40 * 40;
            for (Item i : lying) {
                double d = Double.MAX_VALUE;
                for (Player p : living) d = Math.min(d, p.getLocation().distanceSquared(i.getLocation()));
                if (d > farD) {
                    farD = d;
                    far = i;
                }
            }
            if (far == null) return;
            far.remove();
            lying.remove(far);
        }
        Location near = living.get(rnd.nextInt(living.size())).getLocation();
        Location at = map().goldSpot(rnd, near, lying.stream().map(Item::getLocation).toList()).add(0, 0.2, 0);
        Item it = world.dropItem(at, Items.tag(Items.make(Material.GOLD_INGOT, "<gold>Gold"), "ttt_gold"));
        it.setVelocity(new Vector());
        it.setUnlimitedLifetime(true);
        // never saved with the world: gold of old rounds used to pile up there and count towards MAX_GOLD
        it.setPersistent(false);
    }

    private static boolean isGold(Entity e) {
        return e instanceof Item i && "ttt_gold".equals(Items.tag(i.getItemStack()));
    }

    /** Gold saved with the map in older rounds goes as soon as its part of the map loads. */
    @EventHandler
    public void onEntitiesLoad(org.bukkit.event.world.EntitiesLoadEvent e) {
        if (maps.stream().noneMatch(m -> m.world.equals(e.getWorld()))) return;
        for (Entity x : e.getEntities()) if (x.isPersistent() && (isGold(x) || x instanceof Item i && "ttt_bow_drop".equals(Items.tag(i.getItemStack())))) x.remove();
    }

    // ---------------------------------------------------------------- items

    private ItemStack knife(Player p) {
        return Items.tag(Items.unbreakable(Items.make(Material.IRON_SWORD, Lang.t(p, "ttt.knife.name"), Lang.lines(p, "ttt.knife.lore"))), "knife");
    }

    private boolean hasBow(Player p) {
        for (ItemStack it : p.getInventory().getContents()) if ("ttt_bow".equals(Items.tag(it))) return true;
        return false;
    }

    private void giveBow(Player p) {
        p.getInventory().setItem(1, Items.tag(Items.unbreakable(Items.make(Material.BOW, Lang.t(p, "ttt.bow.name"),
                Lang.lines(p, "ttt.bow.lore"))), "ttt_bow"));
        p.getInventory().setItem(8, new ItemStack(Material.ARROW));
        p.getInventory().setHeldItemSlot(1);
        p.playSound(p.getLocation(), Sound.ITEM_CROSSBOW_LOADING_END, 1f, 1f);
    }

    // ---------------------------------------------------------------- death & winning

    private void kill(Player victim, Player attacker, Cause cause) {
        UUID v = victim.getUniqueId();
        if (!alive.remove(v)) return;
        Location loc = victim.getLocation();
        boolean hadBow = hasBow(victim);
        victim.getInventory().clear();
        if (cause != Cause.LEFT) {
            victim.setGameMode(GameMode.SPECTATOR);
            String sub = switch (cause) {
                case KNIFE -> Lang.t(victim, "ttt.died.knife");
                case ARROW -> Lang.t(victim, "ttt.died.arrow");
                case SHOT_INNOCENT -> Lang.t(victim, "ttt.died.innocent");
                case BOMB -> Lang.t(victim, "ttt.died.bomb");
                case VOID -> Lang.t(victim, "ttt.died.void");
                default -> "";
            };
            victim.showTitle(Title.title(Text.mm(Lang.t(victim, "ttt.died")), Text.mm(sub),
                    Title.Times.times(Duration.ofMillis(200), Duration.ofSeconds(3), Duration.ofMillis(800))));
            Lang.msg(victim, "ttt.spectating");
            // a body in the void would never be found
            if (cause != Cause.VOID) corpse(victim, loc);
        }
        world.spawnParticle(Particle.BLOCK, loc.clone().add(0, 1, 0), 40, .3, .5, .3, Material.REDSTONE_BLOCK.createBlockData());
        world.playSound(loc, Sound.ENTITY_PLAYER_DEATH, 1f, 0.8f);
        // the detective's bow must stay in the game, also when they fell into the void
        if (hadBow) dropBow(cause == Cause.VOID ? map().randomSpot(rnd) : loc);
        if (v.equals(killer)) undisguise();
        if (attacker != null && attacker.getUniqueId().equals(killer) && (cause == Cause.KNIFE || cause == Cause.ARROW || cause == Cause.BOMB)) {
            kills.merge(killer, 1, Integer::sum);
            plugin.gameCoins(attacker, 10, Lang.t(attacker, "reason.kill"));
            eu.theredline.core.Sfx.play(attacker, eu.theredline.core.Sfx.KILL);
            killerPoints++;
            Lang.msg(attacker, "ttt.shop.point", killerPoints);
        }
        for (Player p : online()) {
            p.sendActionBar(Text.mm(Lang.t(p, "ttt.someonedied", alive.size())));
            if (v.equals(detective)) Text.msg(p, Lang.t(p, "ttt.detectivedied") + (hadBow ? Lang.t(p, "ttt.bowonfloor") : ""));
        }
        checkWin();
    }

    private void corpse(Player victim, Location loc) {
        corpse(victim.getPlayerProfile(), eu.theredline.core.Disguise.shown(victim), loc, victim.getLocation().getYaw());
    }

    /** A body lying on its back on the ground (a mannequin wearing the skin), with the name over it. */
    private void corpse(com.destroystokyo.paper.profile.PlayerProfile profile, String name, Location loc, float yaw) {
        Location at = loc.clone();
        at.setY(Math.floor(at.getY()));
        // killed in a jump: the body drops to the ground below (a few blocks at most)
        for (int i = 0; i < 6 && at.getBlock().getRelative(org.bukkit.block.BlockFace.DOWN).isPassable() && at.getY() > map().voidY(); i++) at.subtract(0, 1, 0);
        at.setPitch(0);
        at.setYaw(yaw);
        world.spawn(at, org.bukkit.entity.Mannequin.class, m -> {
            m.setProfile(eu.theredline.core.Heads.look(profile));
            m.setPose(org.bukkit.entity.Pose.SLEEPING, true);
            m.setAI(false);
            m.setImmovable(true);
            m.setInvulnerable(true);
            m.setSilent(true);
            m.setCollidable(false);
            m.setPersistent(false);
            m.setDescription(null);
            m.addScoreboardTag("ttt_corpse");
        });
        world.spawn(at.clone().add(0, 0.9, 0), TextDisplay.class, d -> {
            d.text(Text.mm("<gray>☠ <white>" + name));
            d.setBillboard(Display.Billboard.CENTER);
            d.setPersistent(false);
            d.addScoreboardTag("ttt_corpse");
        });
        world.spawnParticle(Particle.BLOCK, at.clone().add(0, 0.2, 0), 25, .5, .05, .5, Material.REDSTONE_BLOCK.createBlockData());
    }

    private void dropBow(Location loc) {
        // shot in a jump over a gap: the bow must not fall out of the map, or nobody could stop the killer any more
        if (world.rayTraceBlocks(loc.clone().add(0, 0.5, 0), new Vector(0, -1, 0), 12, org.bukkit.FluidCollisionMode.NEVER, true) == null) loc = map().randomSpot(rnd);
        Item it = world.dropItem(loc.clone().add(0, 0.5, 0), Items.tag(Items.make(Material.BOW, "<blue><bold>Bow"), "ttt_bow_drop"));
        it.setPersistent(false);
        it.setGlowing(true);
        it.setUnlimitedLifetime(true);
        it.setVelocity(new Vector());
    }

    private void checkWin() {
        if (phase != Phase.PLAYING) return;
        if (!alive.contains(killer)) {
            if (hero != null) endGame(false, "ttt.reason.hero", name(hero));
            else endGame(false, "ttt.reason.killerdead");
        } else if (players.size() > 1 && alive.size() <= 1) {
            endGame(true, "ttt.reason.alldead");
        }
    }

    private String name(UUID u) {
        if (u == null) return "nobody";
        Player on = Bukkit.getPlayer(u);
        if (on != null) return eu.theredline.core.Disguise.shown(on);
        String n = Bukkit.getOfflinePlayer(u).getName();
        return n == null ? "?" : n;
    }

    private void endGame(boolean killerWins, String reasonKey, Object... reasonArgs) {
        phase = Phase.ENDING;
        undisguise();
        invisibleKnife = false;
        endTimer = 8;
        for (Player p : online()) {
            String title = Lang.t(p, killerWins ? "ttt.win.killer" : "ttt.win.innocents");
            String reason = Lang.t(p, reasonKey, reasonArgs);
            p.showTitle(Title.title(Text.mm(title), Text.mm("<gray>" + reason),
                    Title.Times.times(Duration.ofMillis(300), Duration.ofSeconds(5), Duration.ofMillis(800))));
            if (killerWins == p.getUniqueId().equals(killer)) { eu.theredline.core.Sfx.play(p, eu.theredline.core.Sfx.VICTORY); plugin.victory().winner(p, "ttt", 1, () -> endTimer = 1, killerWins ? "ttt.win.killer" : "ttt.win.innocents"); }
            else p.playSound(p.getLocation(), Sound.ENTITY_WITHER_DEATH, 0.7f, 1f);
            Text.msg(p, "<dark_gray>-----------------------------------");
            Text.msg(p, title + " <gray>- " + reason);
            Lang.msg(p, "ttt.summary.killer", name(killer), kills.getOrDefault(killer, 0));
            if (detective != null) Lang.msg(p, "ttt.summary.detective", name(detective));
            if (hero != null) Lang.msg(p, "ttt.summary.hero", name(hero));
            Text.msg(p, "<dark_gray>-----------------------------------");
        }
        // rewards
        for (UUID u : players) {
            Player p = Bukkit.getPlayer(u);
            if (p == null) continue;
            PlayerData d = plugin.data(p);
            d.tttGames++;
            d.tttKills += u.equals(killer) ? kills.getOrDefault(u, 0) : 0;
            long coins = 15;
            boolean won = killerWins == u.equals(killer);
            if (won) {
                d.tttWins++;
                if (u.equals(killer)) coins += 70;
                else coins += alive.contains(u) ? 40 : 15;
            }
            if (!killerWins && u.equals(detective)) coins += 20;
            if (u.equals(hero)) coins += 50;
            plugin.gameCoins(p, coins, Lang.t(p, won ? "reason.victory" : "reason.participation"));
        }
        plugin.dataStore().markDirty();
        clearArena();
    }

    private void finish() {
        for (Player p : online()) {
            hideAll(p, gameBars);
            plugin.lobby().sendToLobby(p, true);
        }
        players.clear();
        alive.clear();
        roles.clear();
        phase = Phase.IDLE;
    }

    /** Called from /lobby or /ttt leave during a round. */
    public void leaveGame(Player p) {
        if (!players.contains(p.getUniqueId())) return;
        if (phase == Phase.PLAYING) kill(p, null, Cause.LEFT);
        players.remove(p.getUniqueId());
        hideAll(p, gameBars);
        plugin.lobby().sendToLobby(p, true);
        Lang.msg(p, "ttt.leftround");
    }

    public void shutdown() {
        if (phase == Phase.PLAYING || phase == Phase.ENDING) {
            for (Player p : online()) {
                hideAll(p, gameBars);
                p.teleport(plugin.lobby().spawn());
            }
        }
        clearArena();
    }

    private void clearArena() {
        if (world == null) return;
        for (Entity e : world.getEntities()) {
            if (e instanceof Item || e instanceof AbstractArrow || e.getScoreboardTags().contains("ttt_corpse")) e.remove();
        }
    }

    // ---------------------------------------------------------------- events

    private boolean inArena(Entity e) {
        return world != null && e.getWorld().equals(world);
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onDamage(EntityDamageEvent e) {
        if (!(e.getEntity() instanceof Player victim) || !inArena(victim)) return;
        e.setCancelled(true);
        if (phase != Phase.PLAYING || !alive.contains(victim.getUniqueId())) return;
        if (!(e instanceof EntityDamageByEntityEvent ed)) return;
        if (ed.getDamager() instanceof Player attacker) {
            if (attacker.getUniqueId().equals(killer) && alive.contains(killer) && !attacker.equals(victim)
                    && "knife".equals(Items.tag(attacker.getInventory().getItemInMainHand()))) {
                kill(victim, attacker, Cause.KNIFE);
            }
        } else if (ed.getDamager() instanceof Arrow arrow && arrow.getShooter() instanceof Player shooter) {
            arrow.remove();
            if (!alive.contains(shooter.getUniqueId()) || shooter.equals(victim)) return;
            if (shooter.getUniqueId().equals(killer)) {
                kill(victim, shooter, Cause.ARROW); // the fake detective bow
            } else if (victim.getUniqueId().equals(killer)) {
                hero = shooter.getUniqueId();
                kill(victim, shooter, Cause.ARROW);
            } else {
                kill(victim, shooter, Cause.ARROW);
                kill(shooter, null, Cause.SHOT_INNOCENT);
            }
        }
    }

    @EventHandler
    public void onShoot(EntityShootBowEvent e) {
        if (!(e.getEntity() instanceof Player p) || !inArena(p)) return;
        if (e.getProjectile() instanceof AbstractArrow a) a.setPickupStatus(AbstractArrow.PickupStatus.DISALLOWED);
        UUID u = p.getUniqueId();
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (phase == Phase.PLAYING && alive.contains(u) && p.isOnline() && hasBow(p) && !p.getInventory().contains(Material.ARROW)) {
                p.getInventory().setItem(8, new ItemStack(Material.ARROW));
                p.playSound(p.getLocation(), Sound.ITEM_CROSSBOW_LOADING_END, 0.6f, 1.4f);
            }
        }, ARROW_RECHARGE_TICKS);
    }

    @EventHandler
    public void onProjectileHit(ProjectileHitEvent e) {
        if (inArena(e.getEntity()) && e.getEntity() instanceof AbstractArrow a) Bukkit.getScheduler().runTaskLater(plugin, a::remove, 1L);
    }

    @EventHandler
    public void onPickup(EntityPickupItemEvent e) {
        if (!(e.getEntity() instanceof Player p) || !inArena(p)) return;
        e.setCancelled(true);
        UUID u = p.getUniqueId();
        if (phase != Phase.PLAYING || !alive.contains(u) || u.equals(killer)) return;
        Item item = e.getItem();
        String tag = Items.tag(item.getItemStack());
        if ("ttt_gold".equals(tag)) {
            item.remove();
            int g = gold.merge(u, item.getItemStack().getAmount(), Integer::sum);
            eu.theredline.core.Sfx.play(p, eu.theredline.core.Sfx.COIN, 0.6f, 1.8f);
            if (!hasBow(p) && g >= GOLD_FOR_BOW) {
                gold.put(u, g - GOLD_FOR_BOW);
                giveBow(p);
                Lang.msg(p, "ttt.bow.traded", GOLD_FOR_BOW);
            } else {
                p.sendActionBar(Text.mm(Lang.t(p, "ttt.gold.plus", g, GOLD_FOR_BOW)));
            }
            gameSidebar(p);
        } else if ("ttt_bow_drop".equals(tag) && !hasBow(p)) {
            item.remove();
            giveBow(p);
            Lang.msg(p, "ttt.bow.picked");
            for (Player o : online()) if (!o.equals(p)) o.sendActionBar(Text.mm(Lang.t(o, "ttt.bow.someone")));
        }
    }

    @EventHandler
    public void onPickupArrow(PlayerPickupArrowEvent e) {
        if (inArena(e.getPlayer())) e.setCancelled(true);
    }

    @EventHandler
    public void onInteract(PlayerInteractEvent e) {
        if (!inArena(e.getPlayer())) return;
        if (e.getAction() == Action.PHYSICAL) e.setCancelled(true);
        else if (e.getAction() == Action.RIGHT_CLICK_BLOCK) e.setUseInteractedBlock(Event.Result.DENY);
        if (e.getHand() != EquipmentSlot.HAND || (e.getAction() != Action.RIGHT_CLICK_AIR && e.getAction() != Action.RIGHT_CLICK_BLOCK)) return;
        Player p = e.getPlayer();
        if (phase != Phase.PLAYING || !p.getUniqueId().equals(killer) || !alive.contains(killer)) return;
        String tag = Items.tag(p.getInventory().getItemInMainHand());
        if (tag == null) return;
        switch (tag) {
            case "knife" -> {
                e.setCancelled(true);
                if (p.hasCooldown(Material.IRON_SWORD)) return;
                p.setCooldown(Material.IRON_SWORD, THROW_COOLDOWN_TICKS);
                throwKnife(p);
            }
            case "ttt_shop" -> {
                e.setCancelled(true);
                shop(p);
            }
            case "ttt_c4" -> {
                e.setCancelled(true);
                placeC4(p);
            }
            case "ttt_detonator" -> {
                e.setCancelled(true);
                detonate(p);
            }
            case "ttt_tp" -> {
                e.setCancelled(true);
                teleport(p);
            }
            case "ttt_smoke" -> {
                e.setCancelled(true);
                smoke(p);
            }
            default -> {}
        }
    }

    // ---------------------------------------------------------------- the killer's tricks

    /** The knife flies 40 blocks (a little drop), stops in walls and kills the first player it touches. */
    private void throwKnife(Player k) {
        Location eye = k.getEyeLocation();
        Vector dir = eye.getDirection().normalize().multiply(0.35);
        Location pos = eye.clone().add(dir.clone().multiply(1.5));
        ItemDisplay d = world.spawn(pos, ItemDisplay.class, x -> {
            x.setItemStack(new ItemStack(Material.IRON_SWORD));
            x.setPersistent(false);
            x.addScoreboardTag("ttt_corpse");
            x.setTeleportDuration(1);
            x.setInterpolationDuration(1);
            x.setRotation(eye.getYaw(), 0);
        });
        world.playSound(pos, Sound.ITEM_TRIDENT_THROW, 1f, 1.3f);
        UUID ku = k.getUniqueId();
        int[] age = {0};
        Bukkit.getScheduler().runTaskTimer(plugin, task -> {
            boolean stop = phase != Phase.PLAYING || !d.isValid() || age[0]++ > 30;
            for (int s = 0; s < 4 && !stop; s++) {
                pos.add(dir);
                if (!pos.getBlock().isPassable()) {
                    world.playSound(pos, Sound.ITEM_TRIDENT_HIT_GROUND, 1f, 1.2f);
                    stop = true;
                    break;
                }
                for (UUID u : new ArrayList<>(alive)) {
                    Player v = u.equals(ku) ? null : Bukkit.getPlayer(u);
                    if (v == null || !v.getWorld().equals(world) || !v.getBoundingBox().expand(0.25).contains(pos.toVector())) continue;
                    kill(v, Bukkit.getPlayer(ku), Cause.KNIFE);
                    stop = true;
                    break;
                }
            }
            if (stop) {
                task.cancel();
                Bukkit.getScheduler().runTaskLater(plugin, d::remove, 20L);
                return;
            }
            dir.setY(dir.getY() - 0.004);
            d.teleport(pos);
            d.setTransformation(new Transformation(new Vector3f(), new AxisAngle4f(age[0] * 0.9f, 1, 0, 0), new Vector3f(1, 1, 1), new AxisAngle4f()));
        }, 1L, 1L);
    }

    /** Invisible knife: every tick the others are told the killer's hand is empty. */
    private void hideKnife() {
        if (phase != Phase.PLAYING || !invisibleKnife || killer == null) return;
        Player k = Bukkit.getPlayer(killer);
        if (k == null || !alive.contains(killer) || !"knife".equals(Items.tag(k.getInventory().getItemInMainHand()))) return;
        ItemStack air = new ItemStack(Material.AIR);
        for (Player o : world.getPlayers()) if (!o.equals(k)) o.sendEquipmentChange(k, EquipmentSlot.HAND, air);
    }

    /** Once a second during the round: disguise and fake bow run out. */
    private void perkSecond() {
        if (disguiseLeft > 0 && --disguiseLeft == 0) undisguise();
        if (radarLeft > 0) {
            radarLeft--;
            radar();
        }
        if (fakeBowLeft > 0 && --fakeBowLeft == 0) {
            Player k = Bukkit.getPlayer(killer);
            if (k != null) {
                for (int i = 0; i < k.getInventory().getSize(); i++) {
                    ItemStack it = k.getInventory().getItem(i);
                    if (it != null && ("ttt_fakebow".equals(Items.tag(it)) || it.getType() == Material.ARROW)) k.getInventory().setItem(i, null);
                }
                Lang.msg(k, "ttt.fakebow.gone");
            }
        }
    }

    private ItemStack shopItem(Player p) {
        return Items.tag(Items.make(Material.REDSTONE, Lang.t(p, "ttt.shop.item"), Lang.lines(p, "ttt.shop.item.lore")), "ttt_shop");
    }

    private void shop(Player p) {
        eu.theredline.core.Menu m = eu.theredline.core.Menu.paint(p, 4, Lang.t(p, "ttt.shop.title")).accent(eu.theredline.core.MenuPaint.RED);
        m.set(4, Items.make(Material.REDSTONE, Lang.t(p, "ttt.shop.points", killerPoints), Lang.lines(p, "ttt.shop.points.lore")));
        perk(m, p, 10, Material.TNT, "c4", 3, (int) C4_RADIUS, () -> {
            if (c4 != null || has(p, "ttt_c4") || has(p, "ttt_detonator")) return false;
            p.getInventory().setItem(2, Items.tag(Items.make(Material.TNT, Lang.t(p, "ttt.shop.c4.name"), Lang.lines(p, "ttt.c4.lore")), "ttt_c4"));
            return true;
        });
        perk(m, p, 11, Material.GLASS_PANE, "invis", 2, 0, () -> {
            if (invisibleKnife) return false;
            invisibleKnife = true;
            return true;
        });
        perk(m, p, 12, Material.LEATHER_CHESTPLATE, "disguise", 2, DISGUISE_SECONDS, () -> disguiseLeft == 0 && disguise(p));
        perk(m, p, 14, Material.BOW, "fakebow", 2, FAKE_BOW_SECONDS, () -> {
            if (fakeBowLeft > 0) return false;
            p.getInventory().setItem(3, Items.tag(Items.unbreakable(Items.make(Material.BOW, Lang.t(p, "ttt.bow.name"), Lang.lines(p, "ttt.bow.lore"))), "ttt_fakebow"));
            p.getInventory().setItem(7, new ItemStack(Material.ARROW));
            fakeBowLeft = FAKE_BOW_SECONDS;
            return true;
        });
        perk(m, p, 15, Material.SUGAR, "speed", 1, SPEED_SECONDS, () -> {
            p.addPotionEffect(new PotionEffect(PotionEffectType.SPEED, SPEED_SECONDS * 20, 1, false, false));
            return true;
        });
        perk(m, p, 16, Material.BLACK_DYE, "blackout", 2, BLACKOUT_SECONDS, () -> {
            for (UUID u : alive) {
                Player o = Bukkit.getPlayer(u);
                if (o == null || u.equals(killer)) continue;
                o.addPotionEffect(new PotionEffect(PotionEffectType.BLINDNESS, BLACKOUT_SECONDS * 20, 0, false, false));
                o.playSound(o.getLocation(), Sound.BLOCK_LEVER_CLICK, 1f, 0.5f);
                Lang.msg(o, "ttt.blackout");
            }
            return true;
        });
        perk(m, p, 19, Material.ENDER_PEARL, "tp", 1, TELEPORT_RANGE, () -> {
            if (has(p, "ttt_tp")) return false;
            p.getInventory().addItem(Items.tag(Items.make(Material.ENDER_PEARL, Lang.t(p, "ttt.shop.tp.name"), Lang.lines(p, "ttt.tp.lore", TELEPORT_RANGE)), "ttt_tp"));
            return true;
        });
        perk(m, p, 20, Material.GUNPOWDER, "smoke", 1, SMOKE_SECONDS, () -> {
            if (has(p, "ttt_smoke")) return false;
            p.getInventory().addItem(Items.tag(Items.make(Material.GRAY_DYE, Lang.t(p, "ttt.shop.smoke.name"), Lang.lines(p, "ttt.smoke.lore")), "ttt_smoke"));
            return true;
        });
        perk(m, p, 21, Material.COMPASS, "radar", 1, RADAR_SECONDS, () -> {
            if (radarLeft > 0) return false;
            radarLeft = RADAR_SECONDS;
            return true;
        });
        perk(m, p, 23, Material.CHORUS_FRUIT, "swap", 2, 0, () -> swap(p));
        perk(m, p, 24, Material.SKELETON_SKULL, "decoy", 1, 0, () -> decoy(p));
        m.fill(Material.BLACK_STAINED_GLASS_PANE);
        p.openInventory(m.getInventory());
    }

    /** Teleport where the killer looks (a block they can stand on, up to the range). */
    private void teleport(Player k) {
        var hit = k.getWorld().rayTraceBlocks(k.getEyeLocation(), k.getEyeLocation().getDirection(), TELEPORT_RANGE, org.bukkit.FluidCollisionMode.NEVER, true);
        if (hit == null || hit.getHitBlock() == null || hit.getHitBlockFace() == null) {
            k.sendActionBar(Text.mm(Lang.t(k, "ttt.tp.fail")));
            return;
        }
        org.bukkit.block.Block to = hit.getHitBlock().getRelative(hit.getHitBlockFace());
        if (!to.isPassable() || !to.getRelative(org.bukkit.block.BlockFace.UP).isPassable()) {
            k.sendActionBar(Text.mm(Lang.t(k, "ttt.tp.fail")));
            return;
        }
        Location from = k.getLocation();
        Location at = to.getLocation().add(0.5, 0, 0.5);
        at.setYaw(from.getYaw());
        at.setPitch(from.getPitch());
        k.getInventory().setItemInMainHand(null);
        world.spawnParticle(Particle.PORTAL, from.clone().add(0, 1, 0), 40, .3, .6, .3, 0.2);
        k.teleport(at);
        world.playSound(at, Sound.ENTITY_ENDERMAN_TELEPORT, 0.6f, 1.2f);
    }

    /** A cloud of smoke where the killer stands: everyone else inside goes blind while it lasts. */
    private void smoke(Player k) {
        k.getInventory().setItemInMainHand(null);
        Location at = k.getLocation();
        world.playSound(at, Sound.BLOCK_FIRE_EXTINGUISH, 1.2f, 0.6f);
        new org.bukkit.scheduler.BukkitRunnable() {
            int t;

            @Override
            public void run() {
                if (phase != Phase.PLAYING || (t += 5) > SMOKE_SECONDS * 20) {
                    cancel();
                    return;
                }
                world.spawnParticle(Particle.CAMPFIRE_COSY_SMOKE, at.clone().add(0, 1, 0), 30, 2.2, 1.2, 2.2, 0.01);
                world.spawnParticle(Particle.LARGE_SMOKE, at.clone().add(0, 0.5, 0), 20, 2.5, 0.6, 2.5, 0.01);
                for (UUID u : alive) {
                    Player o = Bukkit.getPlayer(u);
                    if (o != null && !u.equals(killer) && o.getWorld().equals(world) && o.getLocation().distanceSquared(at) < 16)
                        o.addPotionEffect(new PotionEffect(PotionEffectType.BLINDNESS, 40, 0, false, false));
                }
            }
        }.runTaskTimer(plugin, 0L, 5L);
    }

    /** Swaps places with a random living player (they only learn that someone did). */
    private boolean swap(Player k) {
        List<Player> others = new ArrayList<>();
        for (UUID u : alive) {
            Player o = Bukkit.getPlayer(u);
            if (o != null && !o.equals(k) && o.getWorld().equals(world)) others.add(o);
        }
        if (others.isEmpty()) return false;
        Player o = others.get(rnd.nextInt(others.size()));
        Location a = k.getLocation(), b = o.getLocation();
        k.teleport(b);
        o.teleport(a);
        k.playSound(b, Sound.ENTITY_ENDERMAN_TELEPORT, 0.8f, 0.8f);
        o.playSound(a, Sound.ENTITY_ENDERMAN_TELEPORT, 0.8f, 0.8f);
        Lang.msg(o, "ttt.swap.victim");
        return true;
    }

    /** A fake body of a random living player where the killer stands. */
    private boolean decoy(Player k) {
        List<Player> others = new ArrayList<>();
        for (UUID u : alive) {
            Player o = Bukkit.getPlayer(u);
            if (o != null && !o.equals(k)) others.add(o);
        }
        if (others.isEmpty()) return false;
        Player as = others.get(rnd.nextInt(others.size()));
        corpse(as.getPlayerProfile(), eu.theredline.core.Disguise.shown(as), k.getLocation(), k.getLocation().getYaw());
        Lang.msg(k, "ttt.decoy.placed", eu.theredline.core.Disguise.shown(as));
        return true;
    }

    /** The radar: where the nearest other living player is (distance and an arrow), for the killer only. */
    private void radar() {
        Player k = killer == null ? null : Bukkit.getPlayer(killer);
        if (k == null) return;
        Player best = null;
        double bd = Double.MAX_VALUE;
        for (UUID u : alive) {
            Player o = Bukkit.getPlayer(u);
            if (o == null || u.equals(killer) || !o.getWorld().equals(world)) continue;
            double d = o.getLocation().distanceSquared(k.getLocation());
            if (d < bd) {
                bd = d;
                best = o;
            }
        }
        if (best == null) {
            k.sendActionBar(Text.mm(Lang.t(k, "ttt.radar.none")));
            return;
        }
        Vector to = best.getLocation().toVector().subtract(k.getLocation().toVector());
        double angle = Math.toDegrees(Math.atan2(-to.getX(), to.getZ())) - k.getLocation().getYaw();
        String[] arrows = {"↑", "↗", "→", "↘", "↓", "↙", "←", "↖"};
        String arrow = arrows[(int) Math.floorMod(Math.round(angle / 45.0), 8)];
        k.sendActionBar(Text.mm(Lang.t(k, "ttt.radar.bar", arrow, (int) Math.sqrt(bd), radarLeft)));
    }

    /** One shop button; {@code buy} hands the perk over, or says no (already owned). */
    private void perk(eu.theredline.core.Menu m, Player p, int slot, Material icon, String key, int cost, Object arg, java.util.function.BooleanSupplier buy) {
        String[] n = switch (key) {
            case "c4" -> new String[]{"BOMBA", "BOMB"};
            case "invis" -> new String[]{"NŮŽ", "KNIFE"};
            case "disguise" -> new String[]{"PŘEVLEK", "DISGUISE"};
            case "fakebow" -> new String[]{"LUK", "BOW"};
            case "speed" -> new String[]{"SPRINT", "SPEED"};
            case "blackout" -> new String[]{"TMA", "BLACKOUT"};
            case "tp" -> new String[]{"TELEPORT", "TELEPORT"};
            case "smoke" -> new String[]{"DÝM", "SMOKE"};
            case "radar" -> new String[]{"RADAR", "RADAR"};
            case "swap" -> new String[]{"VÝMĚNA", "SWAP"};
            default -> new String[]{"NÁVNADA", "DECOY"};
        };
        m.label(slot, n[0] + "|~" + cost + (cost == 1 ? " BOD" : " BODY"), n[1] + "|~" + cost + (cost == 1 ? " POINT" : " POINTS"));
        List<String> lore = new ArrayList<>(Lang.lines(p, "ttt.shop." + key + ".lore", arg));
        lore.add("");
        lore.add(Lang.t(p, killerPoints >= cost ? "ttt.shop.cost" : "ttt.shop.cost.no", cost));
        m.set(slot, Items.make(icon, Lang.t(p, "ttt.shop." + key + ".name"), lore), e -> {
            if (phase != Phase.PLAYING || !p.getUniqueId().equals(killer) || !alive.contains(killer)) {
                p.closeInventory();
                return;
            }
            if (killerPoints < cost) {
                Lang.msg(p, "ttt.shop.nopoints", killerPoints, cost);
                p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_BASS, 1f, 0.6f);
                return;
            }
            if (!buy.getAsBoolean()) {
                Lang.msg(p, "ttt.shop.owned");
                p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_BASS, 1f, 0.6f);
                return;
            }
            killerPoints -= cost;
            Lang.msg(p, "ttt.shop.bought", Lang.t(p, "ttt.shop." + key + ".name"));
            eu.theredline.core.Sfx.play(p, eu.theredline.core.Sfx.COIN, 1f, 0.8f);
            p.closeInventory();
            gameSidebar(p);
        });
    }

    private static boolean has(Player p, String tag) {
        for (ItemStack it : p.getInventory().getContents()) if (tag.equals(Items.tag(it))) return true;
        return false;
    }

    /** Wears the skin of a random living player (names are hidden in the round anyway). */
    private boolean disguise(Player k) {
        List<Player> others = new ArrayList<>();
        for (UUID u : alive) {
            Player o = Bukkit.getPlayer(u);
            if (o != null && !o.equals(k)) others.add(o);
        }
        if (others.isEmpty()) return false;
        Player as = others.get(rnd.nextInt(others.size()));
        if (realProfile == null) realProfile = k.getPlayerProfile();
        PlayerProfile prof = Bukkit.createProfile(k.getUniqueId(), k.getName());
        for (ProfileProperty pp : as.getPlayerProfile().getProperties()) if (pp.getName().equals("textures")) prof.setProperty(pp);
        try {
            k.setPlayerProfile(prof);
        } catch (RuntimeException ex) {
            realProfile = null;
            return false;
        }
        disguiseLeft = DISGUISE_SECONDS;
        Lang.msg(k, "ttt.disguise.on", eu.theredline.core.Disguise.shown(as), DISGUISE_SECONDS);
        return true;
    }

    private void undisguise() {
        disguiseLeft = 0;
        if (realProfile == null) return;
        Player k = killer == null ? null : Bukkit.getPlayer(killer);
        if (k != null) {
            try {
                k.setPlayerProfile(realProfile);
            } catch (RuntimeException ignored) {
            }
            Lang.msg(k, "ttt.disguise.off");
        }
        realProfile = null;
    }

    /** C4 goes on the ground where the killer stands; the TNT becomes the detonator. */
    private void placeC4(Player k) {
        Location at = k.getLocation().getBlock().getLocation().add(0.5, 0.15, 0.5);
        c4 = at;
        c4Display = world.spawn(at, ItemDisplay.class, d -> {
            d.setItemStack(new ItemStack(Material.TNT));
            d.setPersistent(false);
            d.addScoreboardTag("ttt_corpse");
            d.setTransformation(new Transformation(new Vector3f(), new AxisAngle4f(), new Vector3f(0.35f, 0.35f, 0.35f), new AxisAngle4f()));
        });
        k.getInventory().setItemInMainHand(Items.tag(Items.make(Material.LEVER, Lang.t(k, "ttt.c4.detonator"), Lang.lines(k, "ttt.c4.detonator.lore")), "ttt_detonator"));
        k.playSound(at, Sound.BLOCK_STONE_BUTTON_CLICK_ON, 1f, 0.7f);
        Lang.msg(k, "ttt.c4.placed");
    }

    private void detonate(Player k) {
        k.getInventory().setItemInMainHand(null);
        if (c4 == null) return;
        Location at = c4;
        c4 = null;
        if (c4Display != null) c4Display.remove();
        c4Display = null;
        world.spawnParticle(Particle.EXPLOSION_EMITTER, at, 1);
        world.playSound(at, Sound.ENTITY_GENERIC_EXPLODE, 2f, 1f);
        List<Player> hit = new ArrayList<>();
        for (UUID u : alive) {
            Player v = Bukkit.getPlayer(u);
            if (v == null || u.equals(killer) || !v.getWorld().equals(world)) continue;
            // a wall takes half of the blast
            boolean wall = world.rayTraceBlocks(at.clone().add(0, 0.6, 0), v.getEyeLocation().toVector().subtract(at.toVector().add(new Vector(0, 0.6, 0))),
                    v.getEyeLocation().distance(at), org.bukkit.FluidCollisionMode.NEVER, true) != null;
            if (v.getLocation().distance(at) <= (wall ? C4_RADIUS / 2 : C4_RADIUS)) hit.add(v);
        }
        for (Player v : hit) kill(v, k, Cause.BOMB);
        for (Player p : online()) Lang.msg(p, "ttt.c4.boom");
    }

    @EventHandler
    public void onDrop(PlayerDropItemEvent e) {
        if (inArena(e.getPlayer())) e.setCancelled(true);
    }

    @EventHandler
    public void onInventoryClick(InventoryClickEvent e) {
        if (inArena(e.getWhoClicked()) && e.getWhoClicked().getGameMode() != GameMode.CREATIVE) e.setCancelled(true);
    }

    @EventHandler
    public void onSwap(PlayerSwapHandItemsEvent e) {
        if (!inArena(e.getPlayer())) return;
        e.setCancelled(true);
        Player p = e.getPlayer();
        if (phase == Phase.PLAYING && p.getUniqueId().equals(killer) && alive.contains(killer)) shop(p); // F opens the killer shop
    }

    @EventHandler
    public void onHunger(FoodLevelChangeEvent e) {
        if (inArena(e.getEntity())) e.setCancelled(true);
    }

    @EventHandler
    public void onMove(PlayerMoveEvent e) {
        if (!e.hasChangedBlock() || !inArena(e.getPlayer())) return;
        if (e.getTo().getY() >= map().voidY()) return;
        Player p = e.getPlayer();
        if (phase == Phase.PLAYING && alive.contains(p.getUniqueId())) kill(p, null, Cause.VOID);
        p.teleport(map().randomSpot(rnd));
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        Player p = e.getPlayer();
        queue.remove(p.getUniqueId());
        hideAll(p, queueBars);
        hideAll(p, gameBars);
        if (!players.contains(p.getUniqueId())) return;
        if (phase == Phase.PLAYING) kill(p, null, Cause.LEFT);
        // out for good: coming back during the round they are in the lobby and may play something else
        players.remove(p.getUniqueId());
    }
}
