package eu.theredline.core.bb;

import eu.theredline.core.Items;
import eu.theredline.core.Lang;
import eu.theredline.core.Menu;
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
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockExplodeEvent;
import org.bukkit.event.block.BlockFromToEvent;
import org.bukkit.event.block.BlockPistonExtendEvent;
import org.bukkit.event.block.BlockPistonRetractEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.block.BlockSpreadEvent;
import org.bukkit.event.entity.CreatureSpawnEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.entity.EntityPlaceEvent;
import org.bukkit.event.entity.EntitySpawnEvent;
import org.bukkit.event.hanging.HangingPlaceEvent;
import org.bukkit.event.player.PlayerBucketEmptyEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.ItemStack;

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
import java.util.Random;
import java.util.UUID;

/**
 * Build Battle for up to 16 players: everyone votes on a theme, builds it on their own plot in
 * creative, then everyone rates every build. The most points win.
 */
public final class BuildBattle implements Listener, eu.theredline.core.Arena {
    public enum Phase { IDLE, COUNTDOWN, THEME, BUILD, JUDGE, RESULTS }

    /** English and Czech name of every theme. */
    static final String[][] THEMES = {
            {"Castle", "Hrad"}, {"Pirate Ship", "Pirátská loď"}, {"Treehouse", "Domek na stromě"}, {"Volcano", "Sopka"},
            {"Rocket", "Raketa"}, {"Dragon", "Drak"}, {"Haunted House", "Strašidelný dům"}, {"Underwater World", "Podmořský svět"},
            {"Food Truck", "Pojízdné bistro"}, {"Robot", "Robot"}, {"Lighthouse", "Maják"}, {"Candy Land", "Sladká země"},
            {"Space Station", "Vesmírná stanice"}, {"Dinosaur", "Dinosaurus"}, {"Windmill", "Větrný mlýn"}, {"Igloo", "Iglú"},
            {"Hot Air Balloon", "Horkovzdušný balón"}, {"Fountain", "Fontána"}, {"Train", "Vlak"}, {"Giant Mushroom", "Obří houba"},
            {"Ice Cream", "Zmrzlina"}, {"Snowman", "Sněhulák"}, {"Car", "Auto"}, {"Temple", "Chrám"}, {"Farm", "Farma"},
            {"Japanese Garden", "Japonská zahrada"}, {"Wizard Tower", "Kouzelnická věž"}, {"Airplane", "Letadlo"},
            {"Christmas Tree", "Vánoční stromek"}, {"Shark", "Žralok"}, {"Birthday Cake", "Narozeninový dort"},
            {"Bridge", "Most"}, {"Jungle", "Džungle"}, {"Musical Instrument", "Hudební nástroj"}, {"Spider", "Pavouk"},
            {"Superhero", "Superhrdina"}, {"Hamburger", "Hamburger"}, {"Owl", "Sova"}, {"Submarine", "Ponorka"}, {"Mermaid", "Mořská panna"},
            {"Unicorn", "Jednorožec"}, {"Roller Coaster", "Horská dráha"}, {"Ferris Wheel", "Ruské kolo"}, {"Penguin", "Tučňák"},
            {"Knight", "Rytíř"}, {"Alien", "Mimozemšťan"}, {"Playground", "Dětské hřiště"}, {"Waterfall", "Vodopád"}, {"Cat", "Kočka"},
            {"Elephant", "Slon"}, {"Butterfly", "Motýl"}, {"Game Console", "Herní konzole"}, {"Campsite", "Kempování"}, {"Desert Island", "Pustý ostrov"},
            {"Skyscraper", "Mrakodrap"}, {"Ancient Egypt", "Starověký Egypt"}, {"Viking Village", "Vikingská vesnice"}, {"Steam Engine", "Parní stroj"},
            {"Treasure Chest", "Truhla s pokladem"}, {"Football Stadium", "Fotbalový stadion"}, {"Pizza", "Pizza"}, {"Snail", "Šnek"},
            {"Santa's Sleigh", "Santovy saně"}, {"Fire Station", "Hasičská stanice"}};

    /** The six marks for a build, worst to best, with their points. */
    private static final Material[] MARK_ICON = {Material.RED_TERRACOTTA, Material.PINK_TERRACOTTA, Material.YELLOW_TERRACOTTA,
            Material.LIME_TERRACOTTA, Material.PURPLE_TERRACOTTA, Material.ORANGE_TERRACOTTA};
    private static final String[] MARK_COLOR = {"<dark_red>", "<red>", "<yellow>", "<green>", "<light_purple>", "<gold>"};

    private static final int MIN_DEFAULT = 2, THEME_SECONDS = 15, JUDGE_SECONDS = 12, RESULT_SECONDS = 12;

    private final RedlineCore plugin;
    private final Random rnd = new Random();
    private World world;
    private Phase phase = Phase.IDLE;
    private int countdown;

    private final LinkedHashSet<UUID> queue = new LinkedHashSet<>();
    /** Everyone in the round -> their plot. */
    private final java.util.Set<Integer> styledPlots = new java.util.HashSet<>();
    private final Map<UUID, Integer> players = new LinkedHashMap<>();
    private final Map<UUID, String> names = new HashMap<>();
    private final java.util.Set<Integer> usedPlots = new java.util.HashSet<>();
    private final List<Integer> themeChoices = new ArrayList<>();
    private final Map<UUID, Integer> themeVotes = new HashMap<>();
    private int theme = -1, startedWith;
    /** Plots still to be judged, the one being judged now, and the marks given to it. */
    private final List<UUID> judgeOrder = new ArrayList<>();
    private UUID judged;
    private final Map<UUID, Integer> marks = new HashMap<>();
    private final Map<UUID, Integer> score = new HashMap<>();
    private final Map<Lang.Language, BossBar> bars = new EnumMap<>(Lang.Language.class);

    private final int id;

    public BuildBattle(RedlineCore plugin, int id) {
        this.plugin = plugin;
        this.id = id;
        for (Lang.Language l : Lang.Language.values())
            bars.put(l, BossBar.bossBar(Component.empty(), 0f, BossBar.Color.PINK, BossBar.Overlay.PROGRESS));
    }

    private BbOptions options;

    public void start() {
        world = BbMap.load(plugin, id);
        options = new BbOptions(this);
        Bukkit.getScheduler().runTaskTimer(plugin, this::second, 20L, 20L);
        // particle emitters puff while building and while the plots are judged
        Bukkit.getScheduler().runTaskTimer(plugin, () -> { if (phase == Phase.BUILD || phase == Phase.JUDGE) options.tick(); }, 5L, 5L);
    }

    /** The plot this player builds on, or -1. */
    int plotOf(Player p) {
        return players.getOrDefault(p.getUniqueId(), -1);
    }

    /** Build options: the whole floor of a plot becomes {@code m}. */
    void setFloor(int plot, Material m) {
        int[] c = BbMap.plot(plot);
        for (int dx = -BbMap.HALF; dx <= BbMap.HALF; dx++) for (int dz = -BbMap.HALF; dz <= BbMap.HALF; dz++)
            world.getBlockAt(c[0] + dx, BbMap.Y, c[1] + dz).setType(m, false);
    }

    private ItemStack optionsItem(Player p) {
        return Items.tag(Items.make(Material.NETHER_STAR, Lang.t(p, "bb.item.options"), Lang.lines(p, "bb.item.options.lore")), "bb_options");
    }

    private int min() { return Math.max(1, plugin.getConfig().getInt("buildbattle.min-players", MIN_DEFAULT)); }
    private int max() { return BbMap.PLOTS; }
    private int buildSeconds() { return Math.max(60, plugin.getConfig().getInt("buildbattle.build-seconds", 300)); }

    public World world() { return world; }
    // ---------------------------------------------------------------- server (Arena)

    public int id() { return id; }
    public int waiting() { return queue.size(); }
    public boolean open() { return phase == Phase.IDLE || phase == Phase.COUNTDOWN; }
    @Override public int startsIn() { return phase == Phase.COUNTDOWN ? countdown : -1; }
    public int capacity() { return max(); }
    public String mapName() { return BbMap.NAME; }
    public boolean inQueue(Player p) { return queue.contains(p.getUniqueId()); }
    public boolean isPlaying(Player p) { return phase != Phase.IDLE && phase != Phase.COUNTDOWN && players.containsKey(p.getUniqueId()); }

    public int playingCount() {
        return (phase == Phase.IDLE || phase == Phase.COUNTDOWN ? 0 : players.size()) + queue.size();
    }

    public String statusLine(Player viewer) {
        return switch (phase) {
            case IDLE -> Lang.t(viewer, "queue.status.idle", queue.size(), min());
            case COUNTDOWN -> Lang.t(viewer, "queue.status.countdown", countdown);
            default -> Lang.t(viewer, "bb.status.ingame", players.size());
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

    private String themeName(Player p, int t) {
        return THEMES[t][Lang.of(p) == Lang.Language.CS ? 1 : 0];
    }

    // ---------------------------------------------------------------- queue

    public void join(Player p) {
        if (plugin.busy(p)) return;
        if (!plugin.lobby().isLobby(p.getWorld())) {
            Lang.msg(p, "queue.lobbyfirst");
            return;
        }
        if (inQueue(p)) {
            Lang.msg(p, "bb.already");
            return;
        }
        plugin.leaveQueues(p);
        queue.add(p.getUniqueId());
        Lang.msg(p, "bb.joined", queue.size(), max());
        if (phase != Phase.IDLE && phase != Phase.COUNTDOWN) Lang.msg(p, "queue.next");
        p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_PLING, 0.8f, 1.5f);
        plugin.gameLobby().enter(p);
    }

    public void leaveQueue(Player p) {
        if (!queue.remove(p.getUniqueId())) return;
        Lang.msg(p, "bb.leftqueue");
        plugin.lobby().giveLobbyItems(p);
        plugin.gameLobby().exitIfIdle(p);
    }

    public void forceStart(CommandSender s) {
        if (phase != Phase.IDLE && phase != Phase.COUNTDOWN) { Lang.msg(s, "queue.err.running"); return; }
        if (queue.isEmpty()) { Lang.msg(s, "bw.err.empty"); return; }
        startGame();
    }

    public void forceStop(CommandSender s) {
        if (phase == Phase.IDLE || phase == Phase.COUNTDOWN) { Lang.msg(s, "queue.err.norun"); return; }
        finish();
    }

    // ---------------------------------------------------------------- clock

    private void second() {
        queue.removeIf(u -> Bukkit.getPlayer(u) == null);
        // everybody else has gone home: no building for nobody, the last one has won
        if ((phase == Phase.THEME || phase == Phase.BUILD) && startedWith > 1 && players.size() == 1) {
            if (theme < 0) theme = themeChoices.get(0);
            score.clear();
            score.put(players.keySet().iterator().next(), 0);
            for (Player p : online()) {
                p.closeInventory();
                p.setGameMode(GameMode.ADVENTURE);
                p.setAllowFlight(true);
                Lang.msg(p, "bb.alone");
            }
            results();
        }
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
                    if (--countdown <= 0) startGame();
                    else if (countdown <= 5) for (Player p : queued()) {
                        p.showTitle(Title.title(Text.mm("<light_purple>" + countdown), Text.mm(Lang.t(p, "bb.starting")),
                                Title.Times.times(Duration.ZERO, Duration.ofMillis(1100), Duration.ZERO)));
                        eu.theredline.core.Sfx.play(p, eu.theredline.core.Sfx.TICK, 1f, countdown == 1 ? 1.3f : 1f);
                    }
                }
            }
            case THEME -> { if (--countdown <= 0) startBuilding(); }
            case BUILD -> {
                countdown--;
                // the build options item comes back if it got lost in the creative inventory
                for (Player p : online())
                    if (java.util.Arrays.stream(p.getInventory().getContents()).noneMatch(it -> "bb_options".equals(Items.tag(it))))
                        p.getInventory().addItem(optionsItem(p));
                if (countdown == 60 || countdown == 30 || countdown == 10 || (countdown <= 5 && countdown > 0))
                    for (Player p : online()) {
                        Lang.msg(p, "bb.timeleft", countdown);
                        p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_HAT, 1f, countdown <= 5 ? 1.5f : 1f);
                    }
                if (countdown <= 0) startJudging();
            }
            case JUDGE -> {
                // everybody has given their mark: on to the next build
                if (countdown > 2 && judges().count() <= marks.size()) countdown = 2;
                if (--countdown <= 0) nextJudge();
            }
            case RESULTS -> { if (--countdown <= 0) finish(); }
        }
        if (phase != Phase.IDLE && phase != Phase.COUNTDOWN) {
            updateBars();
            for (Player p : online()) sidebar(p);
        }
    }

    private int phaseLength() {
        return switch (phase) {
            case THEME -> THEME_SECONDS;
            case BUILD -> buildSeconds();
            case JUDGE -> JUDGE_SECONDS;
            default -> RESULT_SECONDS;
        };
    }

    private void updateBars() {
        float progress = Math.max(0f, Math.min(1f, countdown / (float) phaseLength()));
        bars.forEach((l, bar) -> {
            String key = switch (phase) {
                case THEME -> "bb.bar.theme";
                case BUILD -> "bb.bar.build";
                case JUDGE -> "bb.bar.judge";
                default -> "bb.bar.results";
            };
            String themeText = theme < 0 ? "?" : THEMES[theme][l == Lang.Language.CS ? 1 : 0];
            bar.name(Text.mm(Lang.t(l, key, Text.mmss(countdown), themeText)));
            bar.progress(progress);
        });
    }

    // ---------------------------------------------------------------- round

    private void startGame() {
        List<Player> ps = new ArrayList<>(queued().stream().sorted(eu.theredline.core.Vip.QUEUE).limit(max()).toList());
        if (ps.isEmpty()) {
            phase = Phase.IDLE;
            return;
        }
        players.clear();
        // the islands of the last game back to normal
        for (int plot : styledPlots) BbMap.style(world, plot, eu.theredline.core.spb.SbStyle.CLASSIC);
        styledPlots.clear();
        names.clear();
        themeVotes.clear();
        usedPlots.clear();
        score.clear();
        judgeOrder.clear();
        theme = -1;
        BbMap.setDirty(plugin, world, true);
        // five themes to choose from
        List<Integer> all = new ArrayList<>();
        for (int i = 0; i < THEMES.length; i++) all.add(i);
        Collections.shuffle(all, rnd);
        themeChoices.clear();
        themeChoices.addAll(all.subList(0, 5));
        Collections.shuffle(ps, rnd);
        phase = Phase.THEME;
        startedWith = ps.size();
        countdown = THEME_SECONDS;
        for (int i = 0; i < ps.size(); i++) {
            Player p = ps.get(i);
            queue.remove(p.getUniqueId());
            players.put(p.getUniqueId(), i);
            usedPlots.add(i);
            eu.theredline.core.spb.SbStyle style = plugin.speedBuilders().first().styleOf(p, true);
            if (style != eu.theredline.core.spb.SbStyle.CLASSIC) {
                BbMap.style(world, i, style);
                styledPlots.add(i);
            }
            names.put(p.getUniqueId(), eu.theredline.core.Disguise.shown(p));
            p.closeInventory();
            plugin.cosmetics().stopMorph(p);
            p.teleport(BbMap.spawn(world, i));
            p.setGameMode(GameMode.ADVENTURE);
            p.getInventory().clear();
            p.getInventory().setItem(4, Items.tag(Items.make(Material.NAME_TAG, Lang.t(p, "bb.item.theme")), "bb_theme"));
            p.showBossBar(bars.get(Lang.of(p)));
            p.showTitle(Title.title(Text.mm("<light_purple>" + eu.theredline.core.PackIcons.title("BUILD BATTLE")), Text.mm(Lang.t(p, "bb.vote.theme.sub")),
                    Title.Times.times(Duration.ofMillis(300), Duration.ofSeconds(3), Duration.ofMillis(800))));
            Lang.msg(p, "bb.howto");
            themeMenu(p);
        }
    }

    public void themeMenu(Player p) {
        if (phase != Phase.THEME || !players.containsKey(p.getUniqueId())) return;
        Menu m = Menu.paint(p, 3, Lang.t(p, "bb.theme.title"));
        Integer mine = themeVotes.get(p.getUniqueId());
        for (int i = 0; i < themeChoices.size(); i++) {
            int t = themeChoices.get(i);
            ItemStack it = Items.make(Material.PAPER, "<light_purple><bold>" + themeName(p, t), Lang.lines(p, mine != null && mine == t ? "bb.theme.voted" : "bb.theme.click"));
            if (mine != null && mine == t) Items.glow(it);
            m.set(11 + i, it, e -> {
                themeVotes.put(p.getUniqueId(), t);
                p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_PLING, 0.8f, 1.5f);
                Lang.msg(p, "bb.theme.chosen", themeName(p, t));
                p.closeInventory();
            });
        }
        m.fill(Material.MAGENTA_STAINED_GLASS_PANE);
        p.openInventory(m.getInventory());
    }

    private void startBuilding() {
        // the theme with the most votes (ties: random among them)
        Map<Integer, Integer> count = new HashMap<>();
        for (int t : themeVotes.values()) count.merge(t, 1, Integer::sum);
        int best = -1;
        List<Integer> top = new ArrayList<>();
        for (int t : themeChoices) {
            int n = count.getOrDefault(t, 0);
            if (n > best) { best = n; top.clear(); }
            if (n == best) top.add(t);
        }
        theme = top.get(rnd.nextInt(top.size()));
        phase = Phase.BUILD;
        countdown = buildSeconds();
        for (Player p : online()) {
            p.closeInventory();
            p.getInventory().clear();
            p.teleport(BbMap.spawn(world, players.get(p.getUniqueId())));
            p.setGameMode(GameMode.CREATIVE);
            p.setAllowFlight(true);
            p.getInventory().setItem(8, optionsItem(p));
            p.showTitle(Title.title(Text.mm("<light_purple><bold>" + themeName(p, theme)), Text.mm(Lang.t(p, "bb.build.sub", buildSeconds() / 60)),
                    Title.Times.times(Duration.ofMillis(300), Duration.ofSeconds(4), Duration.ofMillis(800))));
            Lang.msg(p, "bb.theme.is", themeName(p, theme), buildSeconds() / 60);
            eu.theredline.core.Sfx.play(p, eu.theredline.core.Sfx.GAME_START);
        }
    }

    private void startJudging() {
        judgeOrder.clear();
        for (UUID u : players.keySet()) if (Bukkit.getPlayer(u) != null) judgeOrder.add(u);
        Collections.shuffle(judgeOrder, rnd);
        for (Player p : online()) {
            p.closeInventory();
            p.getInventory().clear();
            p.setGameMode(GameMode.ADVENTURE);
            p.setAllowFlight(true);
            p.setFlying(true);
            Lang.msg(p, "bb.judge.start");
        }
        // entities from the build (armor stands, frames) stay; dropped items go
        for (Entity e : world.getEntities()) if (e instanceof org.bukkit.entity.Item) e.remove();
        phase = Phase.JUDGE;
        nextJudge();
    }

    /** Those who mark the build being judged: everyone but its builder. */
    private java.util.stream.Stream<Player> judges() {
        return online().stream().filter(p -> !p.getUniqueId().equals(judged));
    }

    /** Scores the build just judged and moves everyone to the next one (or to the results). */
    private void nextJudge() {
        if (judged != null) {
            int sum = 0;
            for (int m : marks.values()) sum += m;
            // who didn't vote counts as the middle: else everybody but them would be short of their points
            sum += 3 * (int) judges().filter(p -> !marks.containsKey(p.getUniqueId())).count();
            score.put(judged, sum);
        }
        marks.clear();
        judged = null;
        while (!judgeOrder.isEmpty() && judged == null) {
            UUID u = judgeOrder.remove(0);
            if (players.containsKey(u)) judged = u;
        }
        if (judged == null) {
            results();
            return;
        }
        countdown = JUDGE_SECONDS;
        int plot = players.get(judged);
        for (Player p : online()) {
            p.teleport(BbMap.viewpoint(world, plot));
            options.apply(p, plot);
            p.setAllowFlight(true);
            p.setFlying(true);
            p.getInventory().clear();
            if (p.getUniqueId().equals(judged)) {
                p.showTitle(Title.title(Text.mm(Lang.t(p, "bb.judge.yours")), Text.mm(Lang.t(p, "bb.judge.yours.sub")),
                        Title.Times.times(Duration.ofMillis(200), Duration.ofSeconds(2), Duration.ofMillis(400))));
            } else {
                for (int i = 0; i < 6; i++)
                    p.getInventory().setItem(i + 1, Items.tag(Items.make(MARK_ICON[i], MARK_COLOR[i] + "<bold>" + Lang.t(p, "bb.mark." + i), Lang.t(p, "bb.mark.lore", i + 1)), "bb_mark_" + i));
                p.getInventory().setHeldItemSlot(3);
                p.showTitle(Title.title(Text.mm(Lang.t(p, "bb.judge.title")), Text.mm(Lang.t(p, "bb.judge.sub")),
                        Title.Times.times(Duration.ofMillis(200), Duration.ofSeconds(2), Duration.ofMillis(400))));
            }
            p.playSound(p.getLocation(), Sound.ENTITY_ENDERMAN_TELEPORT, 0.5f, 1.4f);
        }
    }

    private void mark(Player p, int m) {
        if (phase != Phase.JUDGE || judged == null || p.getUniqueId().equals(judged) || !players.containsKey(p.getUniqueId())) return;
        marks.put(p.getUniqueId(), m + 1);
        p.sendActionBar(Text.mm(Lang.t(p, "bb.marked", MARK_COLOR[m] + Lang.t(p, "bb.mark." + m))));
        p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_PLING, 0.7f, 0.8f + m * 0.15f);
        for (int i = 0; i < 6; i++) {
            ItemStack it = p.getInventory().getItem(i + 1);
            if (it == null) continue;
            if (i == m) Items.glow(it);
            else it.removeEnchantments();
        }
    }

    private void results() {
        phase = Phase.RESULTS;
        countdown = RESULT_SECONDS;
        List<UUID> ranking = new ArrayList<>(score.keySet());
        ranking.sort((a, b) -> score.getOrDefault(b, 0) - score.getOrDefault(a, 0));
        UUID winner = ranking.isEmpty() ? null : ranking.get(0);
        // the same points: they share the win (with two players that happens all the time)
        int best = winner == null ? 0 : score.get(winner);
        List<UUID> winners = ranking.stream().filter(u -> score.get(u) == best).toList();
        if (winner != null) {
            int plot = players.getOrDefault(winner, 0);
            for (Player p : online()) p.teleport(BbMap.viewpoint(world, plot));
        }
        for (Player p : online()) {
            p.getInventory().clear();
            Text.msg(p, "<dark_gray>-----------------------------------");
            Text.msg(p, Lang.t(p, "bb.results.title", themeName(p, theme)));
            for (int i = 0; i < Math.min(3, ranking.size()); i++) {
                UUID u = ranking.get(i);
                Text.msg(p, Lang.t(p, "bb.results.line", i + 1, names.getOrDefault(u, "?"), score.getOrDefault(u, 0)));
            }
            int mine = score.getOrDefault(p.getUniqueId(), -1);
            int place = mine < 0 ? 0 : 1 + (int) ranking.stream().filter(u -> score.get(u) > mine).count();
            if (place > 3) Lang.msg(p, "bb.results.you", place, score.getOrDefault(p.getUniqueId(), 0));
            Text.msg(p, "<dark_gray>-----------------------------------");
            boolean won = winners.contains(p.getUniqueId());
            String w = winner == null ? "?" : String.join(", ", winners.stream().map(u -> names.getOrDefault(u, "?")).toList());
            p.showTitle(Title.title(Text.mm(won ? Lang.t(p, "bw.victory") : Lang.t(p, "bb.results.over")), Text.mm(Lang.t(p, "bb.results.winner", w)),
                    Title.Times.times(Duration.ofMillis(300), Duration.ofSeconds(5), Duration.ofMillis(800))));
            if (won) { eu.theredline.core.Sfx.play(p, eu.theredline.core.Sfx.VICTORY); plugin.victory().winner(p, "bb", mode(), () -> countdown = 1); }
            else eu.theredline.core.Sfx.play(p, eu.theredline.core.Sfx.LEVELUP, 0.8f, 1f);
            // coins: the top three and everyone who took part
            PlayerData d = plugin.data(p);
            d.bbGames++;
            d.bbPoints += score.getOrDefault(p.getUniqueId(), 0);
            if (won) {
                d.bbWins++;
                plugin.reward(p, "bb-win", 20, 130, 40, Lang.t(p, "reason.victory"));
            } else if (place == 2) plugin.reward(p, "bb-2nd", 20, 85, 25, Lang.t(p, "bb.reason.place", 2));
            else if (place == 3) plugin.reward(p, "bb-3rd", 20, 60, 20, Lang.t(p, "bb.reason.place", 3));
            else plugin.gameCoins(p, 40, Lang.t(p, "reason.participation"));
        }
        if (winner != null) {
            Player w = Bukkit.getPlayer(winner);
            if (w != null) for (int i = 0; i < 3; i++) world.spawn(BbMap.spawn(world, players.get(winner)).add(rnd.nextInt(9) - 4, 2, rnd.nextInt(9) - 4), org.bukkit.entity.Firework.class);
        }
        plugin.dataStore().markDirty();
    }

    /** Everyone back to the lobby, plots cleaned. */
    private void finish() {
        for (Player p : online()) release(p);
        for (int plot : usedPlots) BbMap.reset(world, plot);
        usedPlots.clear();
        for (Entity e : world.getEntities()) if (!(e instanceof Player)) e.remove();
        players.clear();
        themeVotes.clear();
        marks.clear();
        judgeOrder.clear();
        judged = null;
        theme = -1;
        BbMap.setDirty(plugin, world, false);
        options.clear();
        phase = Phase.IDLE;
    }

    /** Takes creative and flight away (the lobby keeps whatever game mode it gets) and sends them back. */
    private void release(Player p) {
        bars.values().forEach(p::hideBossBar);
        BbOptions.reset(p);
        p.closeInventory();
        p.getInventory().clear();
        p.setGameMode(GameMode.ADVENTURE);
        p.setFlying(false);
        p.setAllowFlight(false);
        plugin.lobby().sendToLobby(p, true);
    }

    public void leaveGame(Player p) {
        if (!players.containsKey(p.getUniqueId())) return;
        players.remove(p.getUniqueId());
        judgeOrder.remove(p.getUniqueId());
        release(p);
        if (players.isEmpty() && phase != Phase.IDLE) finish();
    }

    public void shutdown() {
        for (Player p : online()) release(p);
        for (int plot : usedPlots) BbMap.reset(world, plot);
        BbMap.setDirty(plugin, world, false);
    }

    // ---------------------------------------------------------------- scoreboard

    private void sidebar(Player p) {
        List<String> l = new ArrayList<>();
        l.add(Lang.t(p, "bb.sb.theme", theme < 0 ? "<gray>?" : themeName(p, theme)));
        l.add(Lang.t(p, "bb.sb.time", Text.mmss(Math.max(0, countdown))));
        l.add(Lang.t(p, "bb.sb.players", players.size()));
        if (phase == Phase.JUDGE) l.add(Lang.t(p, "bb.sb.left", judgeOrder.size() + 1));
        eu.theredline.core.Boards.gameBoard(p, BbMap.NAME, "<light_purple><bold>✎ BUILD BATTLE", l);
    }

    // ---------------------------------------------------------------- rules

    private boolean inArena(Entity e) {
        return world != null && e.getWorld().equals(world);
    }

    /** May this player change the block at b right now? Only their own plot, only while building. */
    private boolean canBuild(Player p, Block b) {
        Integer plot = players.get(p.getUniqueId());
        return phase == Phase.BUILD && plot != null && BbMap.inPlot(plot, b.getX(), b.getY(), b.getZ());
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onPlace(BlockPlaceEvent e) {
        if (!inArena(e.getPlayer())) return;
        if (plugin.devMode().isActive(e.getPlayer())) return;
        e.setCancelled(!canBuild(e.getPlayer(), e.getBlock()) || e.getBlock().getType() == Material.TNT);
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onBreak(BlockBreakEvent e) {
        if (!inArena(e.getPlayer())) return;
        if (plugin.devMode().isActive(e.getPlayer())) return;
        e.setCancelled(!canBuild(e.getPlayer(), e.getBlock()));
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onBucket(PlayerBucketEmptyEvent e) {
        if (inArena(e.getPlayer()) && !plugin.devMode().isActive(e.getPlayer()) && !canBuild(e.getPlayer(), e.getBlock())) e.setCancelled(true);
    }

    /** Water and lava stay inside the plot they were poured in. */
    @EventHandler(ignoreCancelled = true)
    public void onFlow(BlockFromToEvent e) {
        if (!e.getBlock().getWorld().equals(world)) return;
        Block from = e.getBlock(), to = e.getToBlock();
        int plot = BbMap.plotAt(from.getX(), from.getY(), from.getZ());
        if (plot < 0 || !BbMap.inPlot(plot, to.getX(), to.getY(), to.getZ())) e.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onSpread(BlockSpreadEvent e) {
        if (e.getBlock().getWorld().equals(world)) e.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onPiston(BlockPistonExtendEvent e) {
        if (!e.getBlock().getWorld().equals(world)) return;
        int plot = BbMap.plotAt(e.getBlock().getX(), e.getBlock().getY(), e.getBlock().getZ());
        for (Block b : e.getBlocks()) {
            Block to = b.getRelative(e.getDirection());
            if (plot < 0 || !BbMap.inPlot(plot, to.getX(), to.getY(), to.getZ())) { e.setCancelled(true); return; }
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onPistonBack(BlockPistonRetractEvent e) {
        if (!e.getBlock().getWorld().equals(world)) return;
        int plot = BbMap.plotAt(e.getBlock().getX(), e.getBlock().getY(), e.getBlock().getZ());
        for (Block b : e.getBlocks()) if (plot < 0 || !BbMap.inPlot(plot, b.getX(), b.getY(), b.getZ())) { e.setCancelled(true); return; }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onExplode(EntityExplodeEvent e) {
        if (inArena(e.getEntity())) { e.blockList().clear(); e.setCancelled(true); }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onBlockExplode(BlockExplodeEvent e) {
        if (e.getBlock().getWorld().equals(world)) { e.blockList().clear(); e.setCancelled(true); }
    }

    /** No mobs (spawn eggs) - armor stands, frames, paintings and vehicles are fine on your own plot. */
    @EventHandler(ignoreCancelled = true)
    public void onCreature(CreatureSpawnEvent e) {
        if (inArena(e.getEntity())) e.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onEntityPlace(EntityPlaceEvent e) {
        if (!inArena(e.getEntity()) || e.getPlayer() == null) return;
        if (!canBuild(e.getPlayer(), e.getBlock()) || e.getEntity() instanceof org.bukkit.entity.EnderCrystal) e.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onHanging(HangingPlaceEvent e) {
        if (inArena(e.getEntity()) && e.getPlayer() != null && !canBuild(e.getPlayer(), e.getBlock())) e.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onSpawn(EntitySpawnEvent e) {
        if (!inArena(e.getEntity())) return;
        if (e.getEntity() instanceof org.bukkit.entity.TNTPrimed || e.getEntity() instanceof org.bukkit.entity.Wither
                || e.getEntity() instanceof org.bukkit.entity.EnderDragon || e.getEntity() instanceof org.bukkit.entity.Projectile) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onDamage(EntityDamageEvent e) {
        if (inArena(e.getEntity())) e.setCancelled(true);
    }

    @EventHandler
    public void onDrop(PlayerDropItemEvent e) {
        if (inArena(e.getPlayer()) && phase != Phase.BUILD) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onUse(PlayerInteractEvent e) {
        Player p = e.getPlayer();
        if (!inArena(p) || !players.containsKey(p.getUniqueId())) return;
        String tag = Items.tag(e.getItem());
        if (tag == null) {
            // nobody presses buttons or opens chests on someone else's plot
            if (e.getClickedBlock() != null && !canBuild(p, e.getClickedBlock()) && phase != Phase.BUILD) e.setCancelled(true);
            return;
        }
        e.setCancelled(true);
        if (tag.equals("bb_theme")) themeMenu(p);
        else if (tag.equals("bb_options") && phase == Phase.BUILD) options.open(p, plotOf(p));
        else if (tag.startsWith("bb_mark_")) mark(p, Integer.parseInt(tag.substring(8)));
    }

    /** Builders stay on their plot, judges near the build they look at. */
    @EventHandler
    public void onMove(PlayerMoveEvent e) {
        Player p = e.getPlayer();
        if (!inArena(p) || !e.hasChangedBlock()) return;
        Integer plot = players.get(p.getUniqueId());
        if (plot == null) {
            if (!plugin.devMode().isActive(p) && p.getGameMode() != GameMode.SPECTATOR && e.getTo().getY() < BbMap.Y - 40) plugin.lobby().sendToLobby(p, true);
            return;
        }
        Location to = e.getTo();
        int[] c = BbMap.plot(phase == Phase.JUDGE && judged != null ? players.getOrDefault(judged, plot) : plot);
        double dx = to.getX() - c[0], dz = to.getZ() - c[1];
        boolean far = Math.abs(dx) > BbMap.HALF + 14 || Math.abs(dz) > BbMap.HALF + 14 || to.getY() < BbMap.Y - 10 || to.getY() > BbMap.Y + BbMap.HEIGHT + 10;
        if (far) p.teleport(phase == Phase.JUDGE || phase == Phase.RESULTS ? BbMap.viewpoint(world, judged != null ? players.getOrDefault(judged, plot) : plot) : BbMap.spawn(world, plot));
    }

    /** Somebody who quit in the middle of a round (or a crash) never keeps creative. */
    @EventHandler(priority = EventPriority.LOWEST)
    public void onJoin(PlayerJoinEvent e) {
        Player p = e.getPlayer();
        if (inArena(p) && p.getGameMode() == GameMode.CREATIVE) {
            p.getInventory().clear();
            p.setGameMode(GameMode.ADVENTURE);
            p.setAllowFlight(false);
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        Player p = e.getPlayer();
        queue.remove(p.getUniqueId());
        if (players.containsKey(p.getUniqueId())) {
            bars.values().forEach(p::hideBossBar);
            p.getInventory().clear();
            p.setGameMode(GameMode.ADVENTURE);
            p.setAllowFlight(false);
            // the plot stays for judging if they built something; their name stays in the results
            if (phase == Phase.THEME || phase == Phase.BUILD) {
                int plot = players.remove(p.getUniqueId());
                BbMap.reset(world, plot);
            } else players.remove(p.getUniqueId());
            judgeOrder.remove(p.getUniqueId());
            if (players.isEmpty()) Bukkit.getScheduler().runTask(plugin, this::finish);
        }
    }
}
