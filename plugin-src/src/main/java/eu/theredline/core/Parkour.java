package eu.theredline.core;

import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.BlockData;
import org.bukkit.block.data.MultipleFacing;
import org.bukkit.block.data.type.Fence;
import org.bukkit.block.data.type.Wall;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.entity.Display;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.FoodLevelChangeEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.PlayerInventory;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;

/**
 * Two parkour maps in their own world: the easy "Údolí vodopádů" (a valley with a lake, waterfalls, giant trees,
 * cherry isles, an aqueduct and a windmill, see {@link PkEasy}) and the hard "Nebeská citadela" (the ruins of a sky
 * citadel above the clouds, see {@link PkHard}). Both are drawn from code into a {@link PkCanvas}, so the builder
 * and the game always agree where every jump is, and are built into the world a few chunks a tick the first time.
 * Teleporting to the start starts the timer, golden platforms are checkpoints, the emerald platform is the finish.
 * The reward is paid every 2 hours. (The old maps stay in the world "parkour2", which is no longer loaded.)
 */
public final class Parkour implements Listener {
    public static final String WORLD = "parkour3";
    /** Raise to rebuild the maps (into a fresh world: the old blocks are not cleared). */
    private static final int MAP_VERSION = 1;
    private static final long REWARD_EVERY_MS = 2 * 60 * 60 * 1000L;

    public enum Kind {
        EASY(0, 0, 50), HARD(400, 0, 200);

        final int x, z;
        public final int reward;

        Kind(int x, int z, int reward) {
            this.x = x;
            this.z = z;
            this.reward = reward;
        }

        public String key() {
            return "pk." + name().toLowerCase();
        }
    }

    record Course(Kind kind, ParkourCourses plan) {
        List<ParkourCourses.Step> steps() { return plan.steps; }
        ParkourCourses.Step start() { return plan.steps.get(0); }
        ParkourCourses.Step finish() { return plan.steps.get(plan.steps.size() - 1); }
        int checkpoints() { return (int) plan.steps.stream().filter(ParkourCourses.Step::checkpoint).count(); }
    }

    private static final int Y = ParkourCourses.Y;
    /** Every course starts out heading north. */
    private static final float START_YAW = 180f;
    private static final Map<Kind, Course> COURSES = new EnumMap<>(Kind.class);

    static {
        COURSES.put(Kind.EASY, new Course(Kind.EASY, ParkourCourses.easy(Kind.EASY.x, Kind.EASY.z)));
        COURSES.put(Kind.HARD, new Course(Kind.HARD, ParkourCourses.hard(Kind.HARD.x, Kind.HARD.z)));
    }

    // ---------------------------------------------------------------- building the maps

    private World world;
    /** False while the maps are still going into the world. */
    private boolean ready;

    /**
     * Puts both maps into the world, chunk by chunk, at most ~25 ms a tick so the server keeps running; remembers
     * the version in the world when done (a restart halfway just starts again).
     */
    private void buildMaps(NamespacedKey key) {
        List<int[]> jobs = new ArrayList<>(); // course, chunk x, chunk z
        Kind[] kinds = Kind.values();
        for (int i = 0; i < kinds.length; i++) {
            PkCanvas c = COURSES.get(kinds[i]).plan().c;
            for (int cx = c.x0 >> 4; cx <= (c.x0 + c.sx - 1) >> 4; cx++)
                for (int cz = c.z0 >> 4; cz <= (c.z0 + c.sz - 1) >> 4; cz++) jobs.add(new int[]{i, cx, cz});
        }
        Map<Kind, BlockData[]> palettes = new EnumMap<>(Kind.class);
        for (Kind k : kinds) palettes.put(k, palette(COURSES.get(k).plan().c));
        long started = System.currentTimeMillis();
        plugin.getLogger().info("Building the parkour maps: " + jobs.size() + " chunks");
        java.util.Iterator<int[]> it = jobs.iterator();
        Bukkit.getScheduler().runTaskTimer(plugin, task -> {
            long t0 = System.nanoTime();
            while (it.hasNext() && System.nanoTime() - t0 < 25_000_000L) {
                int[] j = it.next();
                Kind k = kinds[j[0]];
                buildChunk(COURSES.get(k).plan().c, palettes.get(k), j[1], j[2]);
            }
            if (it.hasNext()) return;
            task.cancel();
            world.getPersistentDataContainer().set(key, PersistentDataType.INTEGER, MAP_VERSION);
            world.save();
            ready = true;
            for (Course c : COURSES.values()) c.plan().c.free();
            plugin.getLogger().info("Built the parkour maps in " + (System.currentTimeMillis() - started) / 1000 + " s");
        }, 1L, 1L);
    }

    private BlockData[] palette(PkCanvas c) {
        BlockData[] out = new BlockData[c.palette.size()];
        for (int i = 1; i < out.length; i++) {
            try {
                out[i] = Bukkit.createBlockData("minecraft:" + c.palette.get(i));
            } catch (IllegalArgumentException ex) {
                plugin.getLogger().warning("Parkour map: unknown block " + c.palette.get(i));
            }
        }
        return out;
    }

    private void buildChunk(PkCanvas c, BlockData[] pal, int cx, int cz) {
        int xa = Math.max(c.x0, cx << 4), xb = Math.min(c.x0 + c.sx - 1, (cx << 4) + 15);
        int za = Math.max(c.z0, cz << 4), zb = Math.min(c.z0 + c.sz - 1, (cz << 4) + 15);
        for (int x = xa; x <= xb; x++) for (int z = za; z <= zb; z++) for (int y = c.y0; y < c.y0 + c.sy; y++) {
            short id = c.id(x, y, z);
            if (id == 0 || pal[id] == null) continue;
            BlockData d = pal[id];
            if (d instanceof Wall || d instanceof Fence || d.getMaterial() == Material.IRON_BARS || d.getMaterial().name().endsWith("_PANE"))
                d = connect(c, pal, x, y, z, d.clone());
            world.getBlockAt(x, y, z).setBlockData(d, false);
        }
    }

    private static final BlockFace[] SIDES = {BlockFace.NORTH, BlockFace.EAST, BlockFace.SOUTH, BlockFace.WEST};

    /** Fences, walls and panes joined to what is next to them (placing without physics leaves them unjoined). */
    private static BlockData connect(PkCanvas c, BlockData[] pal, int x, int y, int z, BlockData d) {
        for (BlockFace f : SIDES) {
            BlockData o = pal[c.id(x + f.getModX(), y, z + f.getModZ())];
            boolean joins;
            if (o == null) joins = false;
            else if (d instanceof Fence) joins = o instanceof Fence || o.getMaterial().isOccluding();
            else joins = o instanceof Wall || o.getMaterial() == Material.IRON_BARS || o.getMaterial().name().endsWith("_PANE") || o.getMaterial().isOccluding();
            if (d instanceof Wall w) w.setHeight(f, joins ? Wall.Height.LOW : Wall.Height.NONE);
            else if (d instanceof MultipleFacing mf) mf.setFace(f, joins);
        }
        return d;
    }

    // ---------------------------------------------------------------- runtime

    private static final class Run {
        final Kind kind;
        long started;
        int checkpoint;
        Location respawn;
        int falls;

        Run(Kind kind) {
            this.kind = kind;
        }
    }

    private final RedlineCore plugin;
    private final Map<UUID, Run> runs = new HashMap<>();
    private final Map<Kind, Map<Lang.Language, TextDisplay>> boards = new EnumMap<>(Kind.class);

    public Parkour(RedlineCore plugin) {
        this.plugin = plugin;
    }

    public void start() {
        world = Worlds.arena(WORLD, 6000);
        NamespacedKey key = new NamespacedKey(plugin, "parkour_map");
        Integer built = world.getPersistentDataContainer().get(key, PersistentDataType.INTEGER);
        if (built != null && built == MAP_VERSION) {
            ready = true;
            for (Course c : COURSES.values()) c.plan().c.free();
        } else buildMaps(key);
        for (Course c : COURSES.values()) world.addPluginChunkTicket(c.start().cx() >> 4, c.start().cz() >> 4, plugin);
        Bukkit.getScheduler().runTaskTimer(plugin, this::timers, 2L, 2L);
        Bukkit.getScheduler().runTaskTimer(plugin, this::refreshBoards, 100L, 600L);
    }

    /** The course this player is running (null when none). */
    public Kind courseOf(Player p) {
        Run r = runs.get(p.getUniqueId());
        return r == null ? null : r.kind;
    }

    public boolean inRun(Player p) {
        return runs.containsKey(p.getUniqueId());
    }

    private Location standOn(ParkourCourses.Step s, float yaw) {
        return new Location(world, s.cx() + 0.5, s.y() + 1, s.cz() + 0.5, yaw, 0);
    }

    /** Leaderboards above both starts (spawned with the other lobby signs). */
    public void spawnLabels() {
        for (Map<Lang.Language, TextDisplay> per : boards.values()) per.values().forEach(TextDisplay::remove);
        boards.clear();
        for (Kind k : Kind.values()) {
            ParkourCourses.Step s = COURSES.get(k).start();
            Map<Lang.Language, TextDisplay> per = new EnumMap<>(Lang.Language.class);
            for (Lang.Language l : Lang.Language.values()) {
                TextDisplay d = world.spawn(new Location(world, s.cx() + 0.5, s.y() + 4.2, s.cz() + 0.5), TextDisplay.class, x -> {
                    x.setBillboard(Display.Billboard.CENTER);
                    x.setPersistent(false);
                    x.setVisibleByDefault(false);
                    x.setShadowed(true);
                    x.setBackgroundColor(Color.fromARGB(90, 0, 0, 0));
                    x.addScoreboardTag("rl_plugin_holo");
                });
                plugin.lobby().addLangHolo(l, d);
                per.put(l, d);
            }
            boards.put(k, per);
        }
        refreshBoards();
    }

    /** What each board says now: writing the same text again is work for the server and for everybody who sees it. */
    private final Map<TextDisplay, String> written = new java.util.WeakHashMap<>();

    private void refreshBoards() {
        boards.forEach((k, per) -> {
            List<Map.Entry<UUID, PlayerData>> top = plugin.dataStore().all().entrySet().stream()
                    .filter(e -> best(e.getValue(), k) > 0)
                    .sorted(Comparator.comparingLong(e -> best(e.getValue(), k))).limit(5).toList();
            per.forEach((l, d) -> {
                StringBuilder sb = new StringBuilder(Lang.t(l, k.key() + ".title")).append("\n").append(Lang.t(l, "pk.reward", k.reward)).append("\n");
                if (top.isEmpty()) sb.append("\n").append(Lang.t(l, "pk.board.empty"));
                for (int i = 0; i < top.size(); i++) {
                    var e = top.get(i);
                    sb.append("\n<yellow>").append(i + 1).append(". <white>").append(e.getValue().name).append(" <gray>").append(time(best(e.getValue(), k)));
                }
                String s = sb.toString();
                if (d.isValid() && !s.equals(written.put(d, s))) d.text(Text.mm(s));
            });
        });
    }

    private static long best(PlayerData d, Kind k) {
        return k == Kind.EASY ? d.pkEasyBest : d.pkHardBest;
    }

    static String time(long ms) {
        return String.format("%d:%02d.%02d", ms / 60000, (ms / 1000) % 60, (ms / 10) % 100);
    }

    /** Time until the next reward for this course (0 = available). pkEasyDay/pkHardDay hold the last payout (epoch ms). */
    private static long cooldown(PlayerData d, Kind k) {
        long last = k == Kind.EASY ? d.pkEasyDay : d.pkHardDay;
        return Math.max(0, last + REWARD_EVERY_MS - System.currentTimeMillis());
    }

    private static String hm(long ms) {
        long min = (ms + 59_999) / 60_000;
        return (min / 60) + "h " + (min % 60) + "m";
    }

    /** Teleports to the start and starts the timer straight away. */
    public void play(Player p, Kind k) {
        if (plugin.busy(p) && !inRun(p)) return;
        if (!ready) {
            Lang.msg(p, "pk.building");
            return;
        }
        if (!plugin.lobby().isLobby(p.getWorld()) && !p.getWorld().equals(world)) {
            Lang.msg(p, "queue.lobbyfirst");
            return;
        }
        plugin.leaveQueues(p);
        ParkourCourses.Step s = COURSES.get(k).start();
        p.teleport(standOn(s, START_YAW));
        Run run = new Run(k);
        run.started = System.currentTimeMillis();
        run.respawn = standOn(s, START_YAW);
        runs.put(p.getUniqueId(), run);
        plugin.cosmetics().stopMorph(p);
        PlayerInventory inv = p.getInventory();
        inv.clear();
        inv.setItem(0, Items.tag(Items.make(Material.GOLD_BLOCK, Lang.t(p, "pk.item.checkpoint")), "pk_cp"));
        inv.setItem(4, Items.tag(Items.make(Material.OAK_DOOR, Lang.t(p, "pk.item.restart")), "pk_restart"));
        inv.setItem(8, Items.tag(Items.make(Material.RED_BED, Lang.t(p, "pk.item.leave")), "pk_leave"));
        p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_PLING, 1f, 1.6f);
        p.showTitle(Title.title(Text.mm(Lang.t(p, k.key() + ".title")), Text.mm(Lang.t(p, "pk.started", Lang.t(p, k.key()))),
                Title.Times.times(Duration.ofMillis(200), Duration.ofSeconds(2), Duration.ofMillis(500))));
    }

    public void toCheckpoint(Player p) {
        Run r = runs.get(p.getUniqueId());
        if (r != null) p.teleport(r.respawn);
    }

    public void restart(Player p) {
        Run r = runs.remove(p.getUniqueId());
        if (r != null) play(p, r.kind);
    }

    public void leave(Player p) {
        if (runs.remove(p.getUniqueId()) == null) return;
        plugin.lobby().sendToLobby(p, true);
        Lang.msg(p, "pk.left");
    }

    private void finish(Player p, Run r) {
        runs.remove(p.getUniqueId());
        Sfx.play(p, Sfx.PK_FINISH);
        long ms = System.currentTimeMillis() - r.started;
        PlayerData d = plugin.data(p);
        boolean easy = r.kind == Kind.EASY;
        long prevBest = easy ? d.pkEasyBest : d.pkHardBest;
        boolean record = prevBest == 0 || ms < prevBest;
        if (record) {
            if (easy) d.pkEasyBest = ms;
            else d.pkHardBest = ms;
        }
        long wait = cooldown(d, r.kind);
        p.showTitle(Title.title(Text.mm(Lang.t(p, "pk.finish.title")), Text.mm(Lang.t(p, "pk.finish.sub", time(ms), r.falls)),
                Title.Times.times(Duration.ofMillis(200), Duration.ofSeconds(3), Duration.ofMillis(700))));
        Sfx.play(p, Sfx.ACHIEVEMENT, 1f, 1.2f);
        p.getWorld().spawnParticle(Particle.TOTEM_OF_UNDYING, p.getLocation().add(0, 1, 0), 60, .5, 1, .5, .4);
        if (record) Lang.msg(p, "pk.record", time(ms));
        int week = plugin.parkourWeekly().record(p, r.kind, ms);
        Lang.msg(p, "pk.weekly.place", week, time(plugin.parkourWeekly().best(p.getUniqueId(), r.kind)));
        if (wait == 0) {
            if (easy) d.pkEasyDay = System.currentTimeMillis();
            else d.pkHardDay = System.currentTimeMillis();
            plugin.gameCoins(p, r.kind.reward, Lang.t(p, r.kind.key()));
        } else {
            Lang.msg(p, "pk.paidtoday", hm(wait));
            plugin.reward(p, "pk-finish", 6, easy ? 10 : 25, 0, Lang.t(p, r.kind.key()));
        }
        if (!easy) for (Player o : plugin.gameLobby().around(p)) if (!o.equals(p)) Lang.msg(o, "pk.broadcast", Disguise.shown(p), Lang.t(o, r.kind.key()), time(ms));
        plugin.dataStore().markDirty();
        refreshBoards();
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (p.isOnline() && !inRun(p)) plugin.lobby().sendToLobby(p, true);
        }, 40L);
    }

    private void timers() {
        for (var e : runs.entrySet()) {
            Player p = Bukkit.getPlayer(e.getKey());
            if (p == null) continue;
            Run r = e.getValue();
            p.sendActionBar(Text.mm(Lang.t(p, "pk.timer", Lang.t(p, r.kind.key()), time(System.currentTimeMillis() - r.started), r.checkpoint,
                    COURSES.get(r.kind).checkpoints())));
        }
    }

    @EventHandler
    public void onMove(PlayerMoveEvent e) {
        Player p = e.getPlayer();
        if (!p.getWorld().equals(world) || p.getGameMode() == GameMode.SPECTATOR) return;
        Run r = runs.get(p.getUniqueId());
        if (r == null) {
            if (e.getTo().getY() < Y - 30 && p.getGameMode() != GameMode.CREATIVE) plugin.lobby().sendToLobby(p, true);
            return;
        }
        if (e.getTo().getY() < r.respawn.getY() - 5) {
            r.falls++;
            p.teleport(r.respawn);
            p.playSound(p.getLocation(), Sound.ENTITY_ENDERMAN_TELEPORT, 0.6f, 1.4f);
            return;
        }
        if (!e.hasChangedBlock()) return;
        int bx = e.getTo().getBlockX(), by = e.getTo().getBlockY(), bz = e.getTo().getBlockZ();
        Course c = COURSES.get(r.kind);
        int n = 0;
        for (ParkourCourses.Step s : c.steps()) {
            if (!s.checkpoint()) continue;
            n++;
            if (r.checkpoint < n && s.on(bx, by, bz)) {
                r.checkpoint = n;
                r.respawn = standOn(s, p.getLocation().getYaw());
                Sfx.play(p, Sfx.PK_CHECKPOINT);
                p.getWorld().spawnParticle(Particle.HAPPY_VILLAGER, p.getLocation().add(0, 1, 0), 20, .6, .4, .6, 0);
                Lang.msg(p, "pk.checkpoint", n, c.checkpoints());
            }
        }
        if (c.finish().on(bx, by, bz)) finish(p, r);
    }

    /** The hotbar: back to checkpoint, restart, leave. */
    @EventHandler(priority = org.bukkit.event.EventPriority.HIGH)
    public void onUse(org.bukkit.event.player.PlayerInteractEvent e) {
        Player p = e.getPlayer();
        if (!p.getWorld().equals(world)) return;
        if (p.getGameMode() != GameMode.CREATIVE) e.setCancelled(true);
        if (!e.getAction().isRightClick() || e.getHand() == org.bukkit.inventory.EquipmentSlot.OFF_HAND) return;
        String tag = Items.tag(e.getItem());
        if (tag == null) return;
        switch (tag) {
            case "pk_cp" -> toCheckpoint(p);
            case "pk_restart" -> restart(p);
            case "pk_leave" -> {
                if (inRun(p)) leave(p);
                else plugin.lobby().sendToLobby(p, true);
            }
            default -> {}
        }
    }

    @EventHandler
    public void onInventory(org.bukkit.event.inventory.InventoryClickEvent e) {
        if (e.getWhoClicked() instanceof Player p && p.getWorld().equals(world) && p.getGameMode() != GameMode.CREATIVE
                && !(e.getView().getTopInventory().getHolder() instanceof Menu)) e.setCancelled(true);
    }

    @EventHandler
    public void onDrop(org.bukkit.event.player.PlayerDropItemEvent e) {
        if (e.getPlayer().getWorld().equals(world)) e.setCancelled(true);
    }

    @EventHandler
    public void onHunger(FoodLevelChangeEvent e) {
        if (e.getEntity().getWorld().equals(world)) e.setCancelled(true);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        runs.remove(e.getPlayer().getUniqueId());
    }

    /** Leaving the mountains in any way ends the run. */
    @EventHandler
    public void onWorldChange(org.bukkit.event.player.PlayerChangedWorldEvent e) {
        if (e.getFrom().equals(world)) runs.remove(e.getPlayer().getUniqueId());
    }

    public List<String> board(Player p) {
        List<String> l = new ArrayList<>();
        Run r = runs.get(p.getUniqueId());
        PlayerData d = plugin.data(p);
        if (r != null) {
            l.add(Lang.t(p, "sb.pk.course", Lang.t(p, r.kind.key())));
            l.add(Lang.t(p, "sb.pk.time", time(System.currentTimeMillis() - r.started)));
            l.add(Lang.t(p, "sb.pk.cp", r.checkpoint, COURSES.get(r.kind).checkpoints()));
            long best = best(d, r.kind);
            l.add(Lang.t(p, "sb.pk.best", best > 0 ? time(best) : "-"));
            long wait = cooldown(d, r.kind);
            l.add(Lang.t(p, "sb.pk.reward", wait == 0 ? Lang.t(p, "sb.pk.ready") : hm(wait)));
        } else {
            l.add(Lang.t(p, "sb.pk.none"));
        }
        return l;
    }

    public boolean isCourseWorld(World w) {
        return w.equals(world);
    }

    // ---------------------------------------------------------------- menu

    public void menu(Player p) {
        PlayerData d = plugin.data(p);
        Menu m = Menu.look(p, MenuLook.PARKOUR, Lang.t(p, "pk.menu.title"));
        int slot = 0;
        for (Kind k : Kind.values()) {
            long wait = cooldown(d, k), best = best(d, k);
            List<String> lore = new ArrayList<>(Lang.lines(p, k.key() + ".lore", k.reward, best > 0 ? time(best) : "-",
                    wait == 0 ? Lang.t(p, "pk.reward.ready") : Lang.t(p, "pk.reward.taken", hm(wait))));
            // this week's speedrun ranking
            lore.add("");
            lore.add(Lang.t(p, "pk.weekly.head"));
            var top = plugin.parkourWeekly().top(k);
            if (top.isEmpty()) lore.add(Lang.t(p, "pk.weekly.none"));
            for (int i = 0; i < top.size(); i++) {
                PlayerData td = plugin.dataStore().peek(top.get(i).getKey());
                lore.add("<gold>#" + (i + 1) + " <white>" + (td == null ? "?" : td.name) + " <gray>" + time(top.get(i).getValue()));
            }
            m.card(slot, 4, 2, Items.make(k == Kind.EASY ? Material.LIME_CONCRETE : Material.RED_CONCRETE, Lang.t(p, k.key() + ".title"), lore), e -> {
                p.closeInventory();
                if (plugin.busy(p)) return;
                play(p, k);
            });
            slot += 5;
        }
        if (plugin.lobby().isLobby(p.getWorld())) m.back(p, () -> Menus.game(p));
        m.fill(Material.BLACK_STAINED_GLASS_PANE);
        p.openInventory(m.getInventory());
    }
}
