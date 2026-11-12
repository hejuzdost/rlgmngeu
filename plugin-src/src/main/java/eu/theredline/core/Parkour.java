package eu.theredline.core;

import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.TreeType;
import org.bukkit.World;
import org.bukkit.block.data.BlockData;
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
 * Two parkour courses in the mountains (world "parkour"): rock ledges over deep chasms between
 * snowy peaks and spruce forest. Courses come from a fixed seed, so the builder and the game
 * always agree where every jump is. Teleporting to the start starts the timer, golden platforms
 * are checkpoints, the emerald platform is the finish. The reward is paid every 2 hours.
 */
public final class Parkour implements Listener {
    public static final String WORLD = "parkour2";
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

    // ---------------------------------------------------------------- the mountains

    private World world;
    private final Map<String, BlockData> cache = new HashMap<>();

    private void put(int x, int y, int z, String s) {
        world.getBlockAt(x, y, z).setBlockData(cache.computeIfAbsent(s, k -> Bukkit.createBlockData("minecraft:" + k)), false);
    }

    private static double ridge(double x, double z) {
        double v = Math.sin(x * 0.045) * Math.cos(z * 0.05) * 0.5 + Math.sin(x * 0.11 + z * 0.07) * 0.25
                + Math.cos(z * 0.13 - x * 0.04) * 0.15 + Math.sin(x * 0.27) * Math.sin(z * 0.23) * 0.1;
        return (v + 1) / 2; // 0..1
    }

    /**
     * The land around a course, a valley along its whole way, then the course itself: a green valley with a river and
     * snowy peaks for the easy one, a black volcanic ridge with lava in the deep for the hard one.
     */
    private void buildCourse(Course c) {
        boolean hard = c.plan().hard;
        Random r = new Random(hard ? 14014 : 7007);
        List<int[]> path = c.plan().path;
        int minX = Integer.MAX_VALUE, maxX = Integer.MIN_VALUE, minZ = Integer.MAX_VALUE, maxZ = Integer.MIN_VALUE;
        for (int[] p : path) {
            minX = Math.min(minX, p[0]); maxX = Math.max(maxX, p[0]);
            minZ = Math.min(minZ, p[1]); maxZ = Math.max(maxZ, p[1]);
        }
        int m = 34, chasm = ParkourCourses.CHASM;
        for (int x = minX - m; x <= maxX + m; x++) {
            for (int z = minZ - m; z <= maxZ + m; z++) {
                double near = Double.MAX_VALUE;
                for (int i = 1; i < path.size() && near > 0.5; i++) {
                    int[] a = path.get(i - 1), b = path.get(i);
                    near = Math.min(near, seg(x, z, a[0], a[1], b[0], b[1]));
                }
                double edge = Math.min(Math.min(x - (minX - m), (maxX + m) - x), Math.min(z - (minZ - m), (maxZ + m) - z));
                int h = (int) (Y - 6 + ridge(x, z) * 70 * Math.min(1, edge / 10.0));
                if (near < 10) h = Math.min(h, chasm - (int) (2 * ridge(z, x)));
                else if (near < 17) h = Math.min(h, chasm + (int) ((near - 10) * 5));
                for (int y = 60; y <= h; y++) {
                    String b;
                    if (hard) {
                        if (y == h) b = h > Y + 30 ? (r.nextInt(3) == 0 ? "tuff" : "basalt") : h > chasm + 4 ? (r.nextInt(4) == 0 ? "blackstone" : "basalt") : (r.nextInt(5) == 0 ? "magma_block" : "blackstone");
                        else b = r.nextInt(5) == 0 ? "basalt" : r.nextInt(7) == 0 ? "tuff" : "blackstone";
                    } else {
                        if (y == h) b = h > Y + 38 ? "snow_block" : h > Y + 22 ? (r.nextInt(3) == 0 ? "stone" : "andesite") : h < chasm + 2 ? "gravel" : "grass_block";
                        else if (y > h - 3 && h <= Y + 22) b = "dirt";
                        else b = r.nextInt(6) == 0 ? "andesite" : r.nextInt(9) == 0 ? "tuff" : "stone";
                    }
                    put(x, y, z, b);
                }
                // the river or the lava along the bottom
                if (near < 7) put(x, Math.max(h, chasm - 3) + 1, z, hard ? "lava" : "water");
                if (!hard && h > Y + 38 && r.nextInt(3) == 0) put(x, h + 1, z, "snow[layers=" + (1 + r.nextInt(3)) + "]");
                if (!hard && h <= Y + 18 && h > chasm + 2 && near > 13 && r.nextInt(45) == 0)
                    world.generateTree(new Location(world, x, h + 1, z), r.nextBoolean() ? TreeType.REDWOOD : TreeType.TALL_REDWOOD);
            }
        }
        for (Map.Entry<Long, String> e : c.plan().blocks.entrySet()) {
            long k = e.getKey();
            put(ParkourCourses.kx(k), ParkourCourses.ky(k), ParkourCourses.kz(k), e.getValue());
        }
    }

    private static double seg(double px, double pz, double x1, double z1, double x2, double z2) {
        double dx = x2 - x1, dz = z2 - z1, len2 = dx * dx + dz * dz;
        double t = len2 == 0 ? 0 : Math.max(0, Math.min(1, ((px - x1) * dx + (pz - z1) * dz) / len2));
        return Math.hypot(px - (x1 + t * dx), pz - (z1 + t * dz));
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
        if (Worlds.needsBuild(plugin, world, "parkour_version", 1)) {
            long t = System.currentTimeMillis();
            for (Course c : COURSES.values()) buildCourse(c);
            world.save();
            plugin.getLogger().info("Built the mountain parkour in " + (System.currentTimeMillis() - t) + " ms");
        }
        for (Course c : COURSES.values()) world.addPluginChunkTicket(c.start().cx() >> 4, c.start().cz() >> 4, plugin);
        Bukkit.getScheduler().runTaskTimer(plugin, this::timers, 2L, 2L);
        Bukkit.getScheduler().runTaskTimer(plugin, this::refreshBoards, 100L, 600L);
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
                if (d.isValid()) d.text(Text.mm(sb.toString()));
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
        if (!plugin.lobby().isLobby(p.getWorld()) && !p.getWorld().equals(world)) {
            Lang.msg(p, "ttt.lobbyfirst");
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
            l.add(Lang.t(p, "sb.pk.reward", wait == 0 ? Lang.t(p, "pk.reward.ready") : hm(wait)));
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
        Menu m = new Menu(3, Lang.t(p, "pk.menu.title"));
        int slot = 11;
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
            m.set(slot, Items.make(k == Kind.EASY ? Material.LIME_CONCRETE : Material.RED_CONCRETE, Lang.t(p, k.key() + ".title"), lore), e -> {
                p.closeInventory();
                if (plugin.busy(p)) return;
                play(p, k);
            });
            slot += 4;
        }
        m.fill(Material.BLACK_STAINED_GLASS_PANE);
        p.openInventory(m.getInventory());
    }
}
