package eu.theredline.core;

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
import org.bukkit.block.Block;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Interaction;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Transformation;
import org.joml.AxisAngle4f;
import org.joml.Vector3f;

import java.time.Duration;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Work and shops in Redline Factory's town.
 * <ul>
 *   <li><b>Deliveries:</b> the clerk in front of the town hall has three contracts: a crate for a shop on the square, one
 *       for a shop further away, one from your own factory. The crate rides on your back (on foot or in your car), a
 *       trail of light on the pavement shows the way round the houses, the shop pays by the distance - more if you are
 *       quick, nothing if you are late, die or teleport.</li>
 *   <li><b>The market:</b> the café and the food stalls sell one treat at a time (more income, speed or extra hearts for
 *       five minutes), the robotics stall is the armoury, the drone stall the drones, the paint stall the factory's look.</li>
 *   <li><b>The bank's tellers</b> open the account ({@link FactoryLogistics#account}).</li>
 * </ul>
 */
final class FactoryDeliveries implements Listener {
    /** The clerk before the town hall's door and where a customer stands (district-local). */
    static final double[] CLERK = {0.0, 59.6};
    private static final int DESK_X = 0, DESK_Z = 57;
    /** The crate waiting in your own factory: beside the driveway, plot-local. */
    private static final double[] OWN = {41.0, 83.5};
    /** The walkable map of a district: x -232..231, z -216..80. */
    private static final int MX = 232, MZ = 216, W = 464, H = 297;

    /** Pay per block in seconds of income, its smallest share, the pause between two contracts. */
    private static final double PER_BLOCK = 0.45, LEAST = 45;
    private static final long PAUSE = 45_000, OFFER_MS = 5 * 60_000;

    static final long TREAT_MS = 5 * 60_000;
    static final double COFFEE = 0.15;

    private final Tycoon ty;
    /** Where one can walk (read once per district) and how far every spot is from the clerk. */
    private final Map<Integer, boolean[][]> maps = new HashMap<>();
    private final Map<Integer, short[][]> desk = new HashMap<>();
    private final Map<UUID, Run> runs = new HashMap<>();
    private final Map<UUID, Offers> offers = new HashMap<>();
    private final Map<UUID, Long> pause = new HashMap<>();
    private long tick;

    /** A contract: which shop, its door (district-local cell in front of it), from the own factory or the clerk, how far. */
    private record Offer(FactoryHouses.Shop shop, int x, int z, int signX, int signZ, boolean own, int dist) {
        int seconds() { return 25 + (int) Math.round(dist / 3.0); }
    }

    private record Offers(int district, List<Offer> list, long until) {}

    private static final class Run {
        Offer offer;
        int district, left, total;
        double pay;
        /** The crate is on the back (else it still waits in the factory). */
        boolean carrying;
        short[][] way;
        Location last;
        BlockDisplay crate, waiting;
        ItemDisplay arrow;
        TextDisplay sign;
        BossBar bar;
        Tycoon.Site site;
    }

    FactoryDeliveries(Tycoon ty) {
        this.ty = ty;
    }

    void start() {
        Bukkit.getPluginManager().registerEvents(this, ty.plugin);
        Bukkit.getScheduler().runTaskTimer(ty.plugin, this::follow, 1L, 1L);
        Bukkit.getScheduler().runTaskTimer(ty.plugin, this::second, 20L, 20L);
    }

    // ---------------------------------------------------------------- the town's people

    /** A district woke up: what can be clicked in it, and (once) the map of its streets. */
    void spawn(int d) {
        double x0 = d * Tycoon.DISTRICT, y = Tycoon.Y + 1;
        click(x0 + CLERK[0], y, CLERK[1], 1.6f, 2.2f, "rf_town_clerk");
        both(x0 + CLERK[0], y + 2.7, CLERK[1] - 0.6, "rf.del.clerk");
        String[] stalls = {"cafe", "robots", "drones", "cafe", "cafe", "look"};
        for (int i = 0; i < 6; i++) {
            int[] st = i < 3 ? FactoryPlaza.STALLS[i] : FactoryPlaza.STALLS2[i - 3];
            // the whole stall can be clicked, its counter included
            for (double dx : new double[]{1.3, 3.7}) click(x0 + st[0] + dx, y, st[1] + 1.5, 3.2f, 2.6f, "rf_town_" + stalls[i]);
            if (i >= 3) both(x0 + st[0] + 2.5, Tycoon.Y + 5.6, st[1] + 1.5, "rf.stall." + (i + 1));
        }
        double in = Tycoon.Y + FactoryBank.FLOOR + 1;
        for (double x : new double[]{17.5, 21.5, 30.5, 34.5}) click(x0 + x, in, 19.1, 1.6f, 3f, "rf_town_teller");
        both(x0 + 21.5, in + 5.2, 20.2, "rf.acc.sign");
        both(x0 + 30.5, in + 5.2, 20.2, "rf.acc.sign");
        if (!maps.containsKey(d)) Bukkit.getScheduler().runTaskLater(ty.plugin, () -> survey(d), 100L);
    }

    private void both(double x, double y, double z, String key) {
        ty.sign(new Location(ty.world, x, y, z), 0.8f, Lang.t(Lang.Language.CS, key) + "\n<gray>" + Lang.t(Lang.Language.EN, key), 0, null);
    }

    private void click(double x, double y, double z, float w, float h, String tag) {
        ty.world.spawn(new Location(ty.world, x, y, z), Interaction.class, i -> {
            i.setInteractionWidth(w);
            i.setInteractionHeight(h);
            i.setResponsive(true);
            i.setPersistent(false);
            i.addScoreboardTag(Tycoon.TAG);
            i.addScoreboardTag("rf_click");
            i.addScoreboardTag(tag);
        });
    }

    /** Something was clicked (either button); true = it was ours. */
    boolean clicked(Player p, Entity en) {
        String tag = null;
        for (String t : en.getScoreboardTags()) if (t.startsWith("rf_town_")) tag = t.substring(8);
        if (tag == null) return false;
        if (ty.tutorial.playing(p) || p.isDead()) return true;
        Sfx.play(p, Sfx.OPEN, 0.6f, 1.1f);
        switch (tag) {
            case "clerk" -> menu(p);
            case "robots" -> ty.combat.armory(p);
            case "drones" -> ty.drone.menu(p);
            case "look" -> ty.custom.menu(p);
            case "teller" -> ty.logistics.account(p);
            default -> cafe(p);
        }
        return true;
    }

    // ---------------------------------------------------------------- the map

    /** Reads where one can walk, a few columns a tick: streets, alleys and the town; the plots themselves are left out. */
    private void survey(int d) {
        boolean[][] m = new boolean[W][H];
        int[] col = {0};
        Bukkit.getScheduler().runTaskTimer(ty.plugin, task -> {
            if (!ty.awake(d)) {
                // the chunks are not held any more: again next time
                task.cancel();
                return;
            }
            for (int n = 0; n < 6 && col[0] < W; n++, col[0]++) {
                int x = col[0] - MX;
                for (int z = -MZ; z < H - MZ; z++) {
                    if (Tycoon.inPlot(x, z)) continue;
                    Block b = ty.world.getBlockAt(d * Tycoon.DISTRICT + x, Tycoon.Y, z);
                    m[col[0]][z + MZ] = !b.isPassable() && b.getRelative(0, 1, 0).isPassable() && b.getRelative(0, 2, 0).isPassable();
                }
            }
            if (col[0] < W) return;
            task.cancel();
            maps.put(d, m);
            desk.put(d, field(m, DESK_X, DESK_Z));
        }, 1L, 1L);
    }

    private static final int[][] STEPS = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}, {1, 1}, {1, -1}, {-1, 1}, {-1, -1}};

    private static boolean step(boolean[][] m, int x, int z, int[] s) {
        int nx = x + s[0], nz = z + s[1];
        return nx >= 0 && nx < W && nz >= 0 && nz < H && m[nx][nz] && (s[0] == 0 || s[1] == 0 || m[nx][z] && m[x][nz]);
    }

    /** How many steps every walkable spot is from this one (-1 = no way there). */
    private static short[][] field(boolean[][] m, int x, int z) {
        short[][] f = new short[W][H];
        for (short[] r : f) Arrays.fill(r, (short) -1);
        int[] at = near(m, x + MX, z + MZ);
        if (at == null) return f;
        ArrayDeque<int[]> q = new ArrayDeque<>();
        q.add(at);
        f[at[0]][at[1]] = 0;
        while (!q.isEmpty()) {
            int[] c = q.poll();
            for (int[] s : STEPS) {
                if (!step(m, c[0], c[1], s) || f[c[0] + s[0]][c[1] + s[1]] >= 0) continue;
                f[c[0] + s[0]][c[1] + s[1]] = (short) (f[c[0]][c[1]] + 1);
                q.add(new int[]{c[0] + s[0], c[1] + s[1]});
            }
        }
        return f;
    }

    /** The walkable spot closest to this one (within 4 blocks), map coordinates. */
    private static int[] near(boolean[][] m, int x, int z) {
        for (int r = 0; r <= 4; r++) for (int dx = -r; dx <= r; dx++) for (int dz = -r; dz <= r; dz++) {
            if (Math.max(Math.abs(dx), Math.abs(dz)) != r) continue;
            int nx = x + dx, nz = z + dz;
            if (nx >= 0 && nx < W && nz >= 0 && nz < H && m[nx][nz]) return new int[]{nx, nz};
        }
        return null;
    }

    private static int at(short[][] f, int x, int z) {
        int i = x + MX, k = z + MZ;
        return i < 0 || i >= W || k < 0 || k >= H ? -1 : f[i][k];
    }

    // ---------------------------------------------------------------- the contracts

    boolean busy(Player p) {
        return runs.containsKey(p.getUniqueId());
    }

    /** Has a crate on the back (no travelling by tablet then). */
    boolean carrying(Player p) {
        Run r = runs.get(p.getUniqueId());
        return r != null && r.carrying;
    }

    private static int[] gate(Tycoon.Site s) {
        return new int[]{s.ox() - s.district * Tycoon.DISTRICT + Tycoon.GATE_X, s.oz() + Tycoon.PLOT + 1};
    }

    /** Three contracts for a player: the square, further away, and one from their own factory. */
    private Offers offers(Player p, int d) {
        Offers old = offers.get(p.getUniqueId());
        long now = System.currentTimeMillis();
        if (old != null && old.district == d && old.until > now) return old;
        boolean[][] m = maps.get(d);
        short[][] f = desk.get(d);
        if (m == null || f == null) return null;
        List<Offer> near = new ArrayList<>(), far = new ArrayList<>(), own = new ArrayList<>();
        Tycoon.Site s = ty.sites.get(p.getUniqueId());
        short[][] mine = null;
        if (s != null && s.district == d) {
            int[] g = gate(s);
            mine = field(m, g[0], g[1]);
        }
        for (FactoryHouses.Lot l : FactoryHouses.lots(d)) {
            FactoryHouses.F h = new FactoryHouses.F(null, l.x(), l.z(), l.front());
            int door = (l.seed() & 1) == 0 ? 1 : l.w() - 2, x = h.wx(door, -1), z = h.wz(door, -1), a = at(f, x, z);
            // only doors one can really walk up to
            if (a < 0) continue;
            (a < 65 ? near : far).add(new Offer(l.shop(), x, z, h.wx(door, -2), h.wz(door, -2), false, a));
            int b = mine == null ? -1 : at(mine, x, z);
            if (b >= 90) own.add(new Offer(l.shop(), x, z, h.wx(door, -2), h.wz(door, -2), true, b));
        }
        List<Offer> three = new ArrayList<>();
        for (List<Offer> l : List.of(near, far, own)) if (!l.isEmpty()) three.add(l.get(ty.rnd.nextInt(l.size())));
        if (three.isEmpty()) return null;
        Offers o = new Offers(d, three, now + OFFER_MS);
        offers.put(p.getUniqueId(), o);
        return o;
    }

    /** What a contract pays now: seconds of income by the distance; a little more for the ones from your own factory (you have to fetch the crate). */
    private double pay(Tycoon.Profile o, Offer f) {
        double secs = Math.max(LEAST, f.dist * PER_BLOCK) * (f.own ? 1.2 : 1);
        return Tycoon.nice(Math.max(150 + 2 * f.dist, ty.income(o) * secs));
    }

    private String shop(Player p, Offer f) {
        // the boards' names without their colours
        return Lang.t(p, f.shop.key()).replaceAll("<[^>]*>", "");
    }

    /** The clerk's desk (from the tablet too: taking a crate from there brings you to the town hall). */
    void menu(Player p) {
        if (!ty.isTycoon(p.getWorld())) return;
        Tycoon.Profile o = ty.profile(p.getUniqueId());
        Run run = runs.get(p.getUniqueId());
        int d = Math.min(Tycoon.districtOf(p.getLocation()), ty.districts.size() - 1);
        Menu m = Menu.paint(p, PackArt.Theme.TYCOON, 3, Lang.t(p, "rf.del.title"));
        long wait = pause.getOrDefault(p.getUniqueId(), 0L) - System.currentTimeMillis();
        Offers list = run != null || wait > 0 ? null : offers(p, d);
        if (run != null) {
            m.set(11, Items.make(Material.CHEST, Lang.t(p, "rf.del.now", shop(p, run.offer)), Lang.lines(p, "rf.del.now.lore",
                    Lang.t(p, "rf.del.goods." + run.offer.shop.name().toLowerCase(java.util.Locale.ROOT)), Text.mmss(run.left), Tycoon.money(run.pay))), e -> {});
            m.set(15, Items.make(Material.BARRIER, Lang.t(p, "rf.del.cancel"), Lang.lines(p, "rf.del.cancel.lore")), e -> {
                if (runs.get(p.getUniqueId()) == run) fail(p, run, "rf.del.cancelled");
                p.closeInventory();
            });
        } else if (list == null) {
            m.set(13, Menu.none(wait > 0 ? Lang.t(p, "rf.del.wait", Text.mmss((int) (wait / 1000) + 1)) : Lang.t(p, "rf.del.notyet")));
        } else for (int i = 0; i < list.list.size(); i++) {
            Offer f = list.list.get(i);
            String goods = Lang.t(p, "rf.del.goods." + f.shop.name().toLowerCase(java.util.Locale.ROOT));
            m.label(11 + 2 * i, shop(p, f) + "|~" + f.dist + " M");
            var it = Items.make(f.own ? Material.PAPER : Material.CHEST, "<gold><bold>" + shop(p, f), Lang.lines(p, f.own ? "rf.del.offer.own" : "rf.del.offer", goods, f.dist, Text.mmss(f.seconds()), Tycoon.money(pay(o, f))));
            m.set(11 + 2 * i, f.own ? PackIcons.model(it, "rf_ic_home") : it, e -> {
                p.closeInventory();
                accept(p, d, f);
            });
        }
        m.set(22, Items.make(Material.ARROW, Lang.t(p, "word.back")), e -> ty.menus.tablet(p));
        m.fill(Material.GRAY_STAINED_GLASS_PANE);
        p.openInventory(m.getInventory());
    }

    private void accept(Player p, int d, Offer f) {
        Offers now = offers.get(p.getUniqueId());
        if (busy(p) || now == null || !now.list.contains(f) || !maps.containsKey(d) || ty.tutorial.playing(p) || p.isDead()) return;
        Tycoon.Site s = ty.sites.get(p.getUniqueId());
        if (f.own && (s == null || !s.active || s.district != d)) return;
        if (!f.own && far(p, d)) {
            if (!ty.mayTravel(p)) return;
            p.teleport(ty.spawn(d));
        }
        offers.remove(p.getUniqueId());
        Run r = new Run();
        r.offer = f;
        r.district = d;
        r.site = s;
        r.pay = pay(ty.profile(p.getUniqueId()), f);
        r.bar = BossBar.bossBar(Component.empty(), 1f, BossBar.Color.BLUE, BossBar.Overlay.PROGRESS);
        runs.put(p.getUniqueId(), r);
        if (f.own) {
            int[] g = gate(s);
            r.way = field(maps.get(d), g[0], g[1]);
            r.left = r.total = 5 * 60;
            Location at = new Location(ty.world, s.ox() + OWN[0], Tycoon.Y + 1, s.oz() + OWN[1]);
            r.waiting = crate(p, at, 1f);
            mark(p, r, at, Lang.t(p, "rf.del.here.crate"));
            p.showTitle(Title.title(Text.mm(Lang.t(p, "rf.del.fetch.title")), Text.mm(Lang.t(p, "rf.del.fetch.sub")), times(2500)));
        } else load(p, r);
        p.showBossBar(r.bar);
        bar(p, r);
        Sfx.play(p, Sfx.CLICK, 0.8f, 1.2f);
    }

    private boolean far(Player p, int d) {
        Location l = p.getLocation();
        return Math.hypot(l.getX() - d * Tycoon.DISTRICT - CLERK[0], l.getZ() - CLERK[1]) > 14;
    }

    private static Title.Times times(long ms) {
        return Title.Times.times(Duration.ofMillis(100), Duration.ofMillis(ms), Duration.ofMillis(300));
    }

    /** The crate goes on the back: from now on the time runs. */
    private void load(Player p, Run r) {
        r.carrying = true;
        clear(r);
        r.way = field(maps.get(r.district), r.offer.x, r.offer.z);
        r.left = r.total = r.offer.seconds();
        r.last = p.getLocation();
        r.crate = crate(null, back(p), 0.7f);
        r.crate.setTeleportDuration(1);
        mark(p, r, new Location(ty.world, r.district * Tycoon.DISTRICT + r.offer.signX + 0.5, Tycoon.Y + 1, r.offer.signZ + 0.5), "<gold><bold>📦 " + shop(p, r.offer));
        p.playSound(p.getLocation(), Sound.BLOCK_WOOD_PLACE, 1f, 0.8f);
        p.showTitle(Title.title(Text.mm("<gold><bold>📦 " + shop(p, r.offer)), Text.mm(Lang.t(p, "rf.del.go", r.offer.dist, Text.mmss(r.left))), times(2500)));
    }

    /** A crate standing on {@code at}; with a player: only they see it. */
    private BlockDisplay crate(Player only, Location at, float size) {
        return ty.world.spawn(at, BlockDisplay.class, d -> {
            d.setBlock(ty.bd("rf_crate"));
            d.setPersistent(false);
            d.addScoreboardTag(Tycoon.TAG);
            d.setBrightness(new Display.Brightness(12, 15));
            d.setTransformation(new Transformation(new Vector3f(-size / 2, 0, -size / 2), new AxisAngle4f(), new Vector3f(size, size, size), new AxisAngle4f()));
            if (only != null) only(only, d);
        });
    }

    private void only(Player p, Entity e) {
        e.setVisibleByDefault(false);
        p.showEntity(ty.plugin, e);
    }

    /** The arrow and the name over where to go, for this player's eyes. */
    private void mark(Player p, Run r, Location at, String text) {
        r.sign = ty.sign(at.clone().add(0, 2.6, 0), 1.1f, text, 0, null);
        only(p, r.sign);
        r.arrow = ty.world.spawn(at.clone().add(0, 3.6, 0), ItemDisplay.class, d -> {
            d.setItemStack(ty.modelItem("rf_arrow"));
            d.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.NONE);
            d.setPersistent(false);
            d.addScoreboardTag(Tycoon.TAG);
            d.setBrightness(new Display.Brightness(15, 15));
            d.setGlowing(true);
            d.setGlowColorOverride(Color.fromRGB(0x55C8FF));
            d.setTransformation(new Transformation(new Vector3f(), new AxisAngle4f(), new Vector3f(1f, 1f, 1f), new AxisAngle4f()));
            only(p, d);
        });
    }

    private static void clear(Run r) {
        for (Entity e : new Entity[]{r.crate, r.waiting, r.arrow, r.sign}) if (e != null) e.remove();
        r.crate = null;
        r.waiting = null;
        r.arrow = null;
        r.sign = null;
    }

    private void end(Player p, Run r) {
        runs.remove(p.getUniqueId());
        clear(r);
        p.hideBossBar(r.bar);
        pause.put(p.getUniqueId(), System.currentTimeMillis() + PAUSE);
    }

    private void fail(Player p, Run r, String why) {
        end(p, r);
        Lang.msg(p, why);
        Sfx.play(p, Sfx.ERROR, 0.6f, 0.9f);
    }

    private void delivered(Player p, Run r) {
        Tycoon.Profile o = ty.profile(p.getUniqueId());
        boolean quick = r.left * 2 >= r.total;
        // a rebirth on the way: the new factory's price, not the old one's
        double cash = Math.min(r.pay, pay(o, r.offer)) * (quick ? 1.25 : 1);
        end(p, r);
        o.cash += cash;
        ty.earn(o, cash);
        o.add("deliveries", 1);
        ty.dirty();
        p.showTitle(Title.title(Text.mm(Lang.t(p, "rf.del.done.title")), Text.mm(Lang.t(p, quick ? "rf.del.done.quick" : "rf.del.done.sub", Tycoon.money(cash))), times(2500)));
        Lang.msg(p, "rf.del.done.chat", shop(p, r.offer), Tycoon.money(cash));
        Sfx.play(p, Sfx.TYCOON_CASH);
        Location at = p.getLocation().add(0, 1, 0);
        ty.world.spawnParticle(Particle.HAPPY_VILLAGER, at, 14, 0.6, 0.6, 0.6, 0);
        ty.world.playSound(at, Sound.BLOCK_WOOD_PLACE, 1f, 0.7f);
        ty.menus.checkAchievements(p, o);
    }

    /** On the back, over the money bag if there is one; in the car: on its roof. */
    private Location back(Player p) {
        Location l = p.getLocation();
        double r = Math.toRadians(p.getBodyYaw());
        Tycoon.Profile o = ty.profiles.get(p.getUniqueId());
        double y = p.isInsideVehicle() ? 1.75 : o != null && o.carried >= 1 ? 1.5 : p.isSneaking() ? 0.65 : 0.8, off = p.isInsideVehicle() ? 0 : 0.5;
        return new Location(l.getWorld(), l.getX() + Math.sin(r) * off, l.getY() + y, l.getZ() - Math.cos(r) * off, p.getBodyYaw(), 0f);
    }

    /** Every tick, only while somebody delivers: the crate follows; four times a second: is it there yet, the light trail. */
    private void follow() {
        tick++;
        if (runs.isEmpty()) return;
        for (Map.Entry<UUID, Run> e : new ArrayList<>(runs.entrySet())) {
            Player p = Bukkit.getPlayer(e.getKey());
            Run r = e.getValue();
            if (p == null || !ty.isTycoon(p.getWorld()) || p.isDead() || ty.tutorial.playing(p)) continue;
            if (r.crate != null && r.crate.isValid()) r.crate.teleport(back(p));
            if (tick % 5 != 0) continue;
            Location l = p.getLocation();
            double reach = p.isInsideVehicle() ? 4.5 : 2.6;
            if (!r.carrying) {
                if (r.waiting != null && r.waiting.getLocation().distanceSquared(l) < reach * reach) load(p, r);
            } else if (l.getY() < Tycoon.Y + 4 && Math.hypot(l.getX() - r.district * Tycoon.DISTRICT - r.offer.x - 0.5, l.getZ() - r.offer.z - 0.5) < reach) {
                delivered(p, r);
                continue;
            }
            if (tick % 10 == 0) trail(p, r);
        }
    }

    private void second() {
        long now = System.currentTimeMillis();
        for (Map.Entry<UUID, Run> e : new ArrayList<>(runs.entrySet())) {
            Player p = Bukkit.getPlayer(e.getKey());
            Run r = e.getValue();
            if (p == null || !ty.isTycoon(p.getWorld())) {
                runs.remove(e.getKey());
                clear(r);
                continue;
            }
            // a film stops the clock (and moves the player)
            if (ty.tutorial.playing(p)) {
                r.last = null;
                continue;
            }
            if (!r.carrying && (r.site == null || !r.site.active)) {
                fail(p, r, "rf.del.cancelled");
                continue;
            }
            if (r.carrying) {
                // nobody drives 45 blocks a second: that was a teleport, the crate stayed behind
                if (r.last != null && (!r.last.getWorld().equals(p.getWorld()) || r.last.distanceSquared(p.getLocation()) > 45 * 45)) {
                    fail(p, r, "rf.del.lost");
                    continue;
                }
                r.last = p.getLocation();
            }
            if (--r.left <= 0) {
                fail(p, r, r.carrying ? "rf.del.late" : "rf.del.cancelled");
                continue;
            }
            bar(p, r);
        }
        for (Player p : ty.world.getPlayers()) {
            Tycoon.Profile o = ty.profiles.get(p.getUniqueId());
            // the lemonade's speed comes back after a death
            if (o != null && o.stat("treat") == 2 && o.stat("treatUntil") > now && !p.hasPotionEffect(PotionEffectType.SPEED) && p.getGameMode() != GameMode.SPECTATOR)
                p.addPotionEffect(new PotionEffect(PotionEffectType.SPEED, (int) ((o.stat("treatUntil") - now) / 50) + 1, 0, false, false, true));
        }
    }

    private void bar(Player p, Run r) {
        int[] c = near(maps.get(r.district), (int) Math.floor(p.getLocation().getX()) - r.district * Tycoon.DISTRICT + MX, (int) Math.floor(p.getLocation().getZ()) + MZ);
        int far = c == null ? -1 : r.way[c[0]][c[1]];
        r.bar.name(Text.mm(Lang.t(p, r.carrying ? "rf.del.bar" : "rf.del.bar.fetch", shop(p, r.offer), far < 0 ? "?" : far, Text.mmss(r.left))));
        r.bar.progress(Math.max(0f, Math.min(1f, r.left / (float) r.total)));
        r.bar.color(!r.carrying || r.left * 2 >= r.total ? BossBar.Color.BLUE : r.left * 4 >= r.total ? BossBar.Color.YELLOW : BossBar.Color.RED);
    }

    private static final Particle.DustOptions LIGHT = new Particle.DustOptions(Color.fromRGB(0x55C8FF), 1.2f);

    /** Lights on the pavement along the shortest way: out of the own factory straight to the gate (or its crate), then round the houses. */
    private void trail(Player p, Run r) {
        double x0 = r.district * Tycoon.DISTRICT;
        Location l = p.getLocation();
        Tycoon.Site in = ty.siteAt(l);
        double x = l.getX(), z = l.getZ();
        if (in != null) {
            boolean crate = !r.carrying && in == r.site;
            double gx = in.ox() + (crate ? OWN[0] : Tycoon.GATE_X), gz = in.oz() + (crate ? OWN[1] : Tycoon.PLOT + 1.5), len = Math.hypot(gx - x, gz - z);
            for (double k = 1.5; k < Math.min(len, 32); k += 1.2) light(p, x + (gx - x) * k / len, z + (gz - z) * k / len);
            if (crate || len > 24) return;
            x = gx;
            z = gz;
        }
        boolean[][] m = maps.get(r.district);
        int[] c = near(m, (int) Math.floor(x - x0) + MX, (int) Math.floor(z) + MZ);
        if (c == null || r.way[c[0]][c[1]] < 0) return;
        for (int n = 0; n < 34 && r.way[c[0]][c[1]] > 0; n++) {
            int[] best = null;
            for (int[] s : STEPS) if (step(m, c[0], c[1], s) && r.way[c[0] + s[0]][c[1] + s[1]] == r.way[c[0]][c[1]] - 1) {
                best = s;
                break;
            }
            if (best == null) return;
            c = new int[]{c[0] + best[0], c[1] + best[1]};
            if (n > 0) light(p, x0 + c[0] - MX + 0.5, c[1] - MZ + 0.5);
        }
    }

    private static void light(Player p, double x, double z) {
        p.spawnParticle(Particle.DUST, x, Tycoon.Y + 1.15, z, 1, 0, 0, 0, 0, LIGHT);
    }

    @EventHandler
    public void onDeath(PlayerDeathEvent e) {
        Run r = runs.get(e.getPlayer().getUniqueId());
        if (r != null && r.carrying) fail(e.getPlayer(), r, "rf.del.lost");
    }

    /** The player left the world. */
    void left(Player p) {
        Run r = runs.remove(p.getUniqueId());
        if (r != null) {
            clear(r);
            p.hideBossBar(r.bar);
        }
        offers.remove(p.getUniqueId());
        Tycoon.Profile o = ty.profiles.get(p.getUniqueId());
        if (o == null || o.stat("treatUntil") < System.currentTimeMillis()) return;
        if (o.stat("treat") == 2) p.removePotionEffect(PotionEffectType.SPEED);
        if (o.stat("treat") == 3) p.removePotionEffect(PotionEffectType.ABSORPTION);
    }

    // ---------------------------------------------------------------- the café

    /** Seconds of income a treat costs, and at least how much. */
    private static final double[][] TREATS = {{15, 60}, {8, 40}, {10, 50}};
    private static final String[] TREAT_IDS = {"coffee", "lemonade", "cake"};
    private static final Material[] TREAT_ICONS = {Material.HONEY_BOTTLE, Material.POTION, Material.CAKE};

    /** Coffee (more income), lemonade (speed) or a cake (extra hearts), one at a time, five minutes. */
    private void cafe(Player p) {
        Tycoon.Profile o = ty.profile(p.getUniqueId());
        Menu m = Menu.paint(p, PackArt.Theme.TYCOON, 3, Lang.t(p, "rf.cafe.title"));
        for (int i = 0; i < 3; i++) {
            int kind = i + 1;
            double price = Tycoon.nice(Math.max(TREATS[i][1], ty.income(o) * TREATS[i][0]));
            long left = o.stat("treatUntil") - System.currentTimeMillis();
            List<String> lore = new ArrayList<>(Lang.lines(p, "rf.cafe." + TREAT_IDS[i] + ".lore"));
            lore.add("");
            lore.add(left > 0 ? Lang.t(p, o.stat("treat") == kind ? "rf.cafe.on" : "rf.cafe.other", Text.mmss((int) (left / 1000)))
                    : Lang.t(p, "rf.research.price", (o.cash >= price ? "<green>" : "<red>") + Tycoon.money(price)));
            m.set(11 + 2 * i, Items.make(TREAT_ICONS[i], Lang.t(p, "rf.cafe." + TREAT_IDS[i]), lore), e -> {
                if (o.stat("treatUntil") > System.currentTimeMillis()) return;
                if (o.cash < price) {
                    Sfx.play(p, Sfx.ERROR, 0.5f, 1f);
                    Lang.msg(p, "rf.needcash", Tycoon.moneyUp(price - o.cash));
                    return;
                }
                o.cash -= price;
                o.stats.put("treat", (long) kind);
                o.stats.put("treatUntil", System.currentTimeMillis() + TREAT_MS);
                ty.dirty();
                if (kind == 3) p.addPotionEffect(new PotionEffect(PotionEffectType.ABSORPTION, (int) (TREAT_MS / 50), 1, false, false, true));
                p.closeInventory();
                p.playSound(p.getLocation(), kind == 3 ? Sound.ENTITY_GENERIC_EAT : Sound.ENTITY_GENERIC_DRINK, 1f, 1f);
                Lang.msg(p, "rf.cafe.had", Lang.t(p, "rf.cafe." + TREAT_IDS[kind - 1]));
            });
        }
        m.set(22, Items.make(Material.BARRIER, Lang.t(p, "word.close")), e -> p.closeInventory());
        m.fill(Material.GRAY_STAINED_GLASS_PANE);
        p.openInventory(m.getInventory());
    }

    /** What the stalls' buff adds to the income (1 = nothing). */
    double incomeMult(UUID id) {
        Tycoon.Profile o = ty.profiles.get(id);
        return o != null && o.stat("treat") == 1 && o.stat("treatUntil") > System.currentTimeMillis() ? 1 + COFFEE : 1;
    }

    /** The sidebar's line: the treat that is working (the delivery has its bar on top). */
    String line(Player p) {
        Tycoon.Profile o = ty.profiles.get(p.getUniqueId());
        long left = o == null ? 0 : o.stat("treatUntil") - System.currentTimeMillis();
        int kind = o == null ? 0 : (int) o.stat("treat");
        return left <= 0 || kind < 1 || kind > 3 ? null : Lang.t(p, "rf.sb.treat." + TREAT_IDS[kind - 1], Text.mmss((int) (left / 1000)));
    }
}
