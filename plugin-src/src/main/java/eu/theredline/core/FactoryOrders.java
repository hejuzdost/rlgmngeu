package eu.theredline.core;

import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Interaction;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.inventory.ItemStack;

import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Redline Factory: orders packed and loaded by hand. The board by the driveway (and the tablet) has three offers,
 * small to big; taking one brings a van. The products of the order that reach the collector are packed into crates;
 * somebody - the owner or their gang - carries them out to the van one by one. Every loaded crate is paid at once,
 * the last one adds the rest and a bonus for the time left, so running out of time only costs the bonus.
 * How many products a crate takes follows from how fast this factory really is, so every order can be made alone.
 */
final class FactoryOrders {
    /** Plot-local: the board, where the van stands (it backs in from the gate), where the crates come out. */
    static final double[] BOARD = {43.3, 69.5}, VAN = {45.3, 72}, CRATES = {80.6, 43.6};
    private static final double VAN_GATE = 93;
    private static final float VAN_SCALE = 2.2f;
    /** The three sizes: crates, seconds of making the products, seconds of income paid. */
    private static final int[][] SIZES = {{2, 18, 80}, {4, 35, 140}, {6, 55, 210}};
    private static final long REFRESH = 4 * 60_000, PAUSE = 45_000, URGENT = 75_000;
    private static final int CUSTOMERS = 6;

    private final Tycoon ty;
    private final Map<Tycoon.Site, State> states = new HashMap<>();
    private final Map<UUID, Crate> carried = new HashMap<>();

    /** What the board offers; how many products and how much money is worked out when somebody looks (the factory grows). */
    private record Offer(int tier, int size, int customer, boolean urgent) {}

    private static final class Crate {
        final Tycoon.Site site;
        final int spot;
        ItemDisplay model;
        Interaction hit;
        UUID by;

        Crate(Tycoon.Site site, int spot) {
            this.site = site;
            this.spot = spot;
        }
    }

    private static final class Order {
        Offer offer;
        int perCrate, crates, made, packed, loaded, left, time;
        double reward;
        ItemDisplay van;
        Interaction hit;
        TextDisplay label;
        /** From this tick on the van stands there with open doors. */
        long ready;
        BossBar bar;
        final List<Crate> waiting = new ArrayList<>();
    }

    private static final class State {
        final Offer[] offers = new Offer[SIZES.length];
        long refresh;
        Offer urgent;
        long urgentUntil;
        Order order;
        TextDisplay board;
    }

    FactoryOrders(Tycoon ty) {
        this.ty = ty;
    }

    void start() {
        Bukkit.getScheduler().runTaskTimer(ty.plugin, this::carry, 1L, 1L);
    }

    /** An order is being packed. */
    boolean busy(Tycoon.Site s) {
        State st = states.get(s);
        return st != null && st.order != null;
    }

    boolean carrying(Player p) {
        return carried.containsKey(p.getUniqueId());
    }

    // ---------------------------------------------------------------- how much, how long, for how much

    /** Products of one tier a second without any turbo (less when the production is focused on another machine): what the order must be possible with. */
    private double rate(Tycoon.Site s, int tier) {
        double normal = 20.0 / Math.max(1, ty.interval(s.owner)), now = ty.perSecond(s, tier);
        return now > 0 ? Math.min(normal, now) : normal;
    }

    private int perCrate(Tycoon.Site s, Offer f) {
        return Math.max(1, (int) Math.round(rate(s, f.tier()) * SIZES[f.size()][1] / SIZES[f.size()][0]));
    }

    /** Making the products with a reserve, a walk for each crate and the first products' way along the belt. */
    private int seconds(Tycoon.Site s, Offer f) {
        int[] z = SIZES[f.size()];
        double make = perCrate(s, f) * z[0] / rate(s, f.tier());
        return (int) Math.round((make * 1.25 + z[0] * 22 + 35) * (f.urgent() ? 0.85 : 1));
    }

    private double reward(Tycoon.Site s, Offer f) {
        int[] z = SIZES[f.size()];
        return Math.max(60.0 * z[0], ty.income(s.owner) * z[2]) * (f.urgent() ? 1.5 : 1);
    }

    private Offer offer(Tycoon.Site s, int size, boolean urgent) {
        List<Integer> own = new ArrayList<>();
        for (int t = Tycoon.TIERS - 1; t >= 0 && own.size() < 4; t--) if (s.has("d" + t)) own.add(t);
        if (own.isEmpty()) return null;
        return new Offer(own.get(ty.rnd.nextInt(own.size())), size, ty.rnd.nextInt(CUSTOMERS), urgent);
    }

    // ---------------------------------------------------------------- every second

    void second(Tycoon.Site s, Player p) {
        if (!s.has("d0")) return;
        State st = states.computeIfAbsent(s, k -> new State());
        long now = System.currentTimeMillis();
        if (st.board == null || !st.board.isValid()) board(s, st, p);
        if (st.urgent != null && now > st.urgentUntil) st.urgent = null;
        if (st.order == null) {
            if (now >= st.refresh) {
                st.refresh = now + REFRESH;
                for (int i = 0; i < SIZES.length; i++) st.offers[i] = offer(s, i, false);
            }
            boardText(st, p);
            return;
        }
        Order o = st.order;
        // the clock stands still while the player can't work on it: a film, a raid, no power, the machine overheated
        boolean stop = ty.tutorial.playing(p) || ty.raiders.active(s) || s.outage || o.packed < o.crates && ty.perSecond(s, o.offer.tier()) <= 0;
        if (!stop) o.left--;
        if (o.bar == null) {
            o.bar = BossBar.bossBar(Component.empty(), 0f, BossBar.Color.BLUE, BossBar.Overlay.PROGRESS);
            p.showBossBar(o.bar);
        }
        String state = o.packed < o.crates ? Lang.t(p, "rf.or.bar.pack", o.made, o.perCrate, Lang.t(p, "rf.p." + Tycoon.PRODUCTS[o.offer.tier()])) : Lang.t(p, "rf.or.bar.load");
        o.bar.name(Text.mm(Lang.t(p, stop ? "rf.or.bar.stop" : "rf.or.bar", o.loaded, o.crates, state, Text.mmss(Math.max(0, o.left)))));
        o.bar.progress(Math.max(0f, Math.min(1f, o.left / (float) o.time)));
        o.bar.color(o.left < 30 ? BossBar.Color.RED : BossBar.Color.BLUE);
        boardText(st, p);
        if (o.label != null && o.label.isValid()) o.label.text(Text.mm(Lang.t(p, "rf.or.van", o.loaded, o.crates)));
        if (ty.tickNo % 40 < 20) for (Crate c : o.waiting) if (c.by == null)
            ty.world.spawnParticle(Particle.WAX_ON, at(s, spot(c.spot), 2.2), 2, 0.2, 0.2, 0.2, 0);
        if (o.left > 0) return;
        Lang.msg(p, "rf.or.late", o.loaded, o.crates);
        p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_BASS, 1f, 0.6f);
        end(s, st, p);
    }

    private Location at(Tycoon.Site s, double[] v, double up) {
        return new Location(ty.world, s.ox() + v[0], Tycoon.Y + up, s.oz() + v[1]);
    }

    /** Three in a row, the second row towards the collector (on the other side a turret stands in the way). */
    private static double[] spot(int i) {
        return new double[]{CRATES[0] + i % 3 * 1.3, CRATES[1] - i / 3 * 1.1};
    }

    private void board(Tycoon.Site s, State st, Player p) {
        ty.model(s, "rf_panel", BOARD[0], Tycoon.Y + 1, BOARD[1], -90f, 1.3f);
        ty.hitbox(s, BOARD[0], Tycoon.Y + 1, BOARD[1], 1.5f, 2.2f, "rf_order_board").addScoreboardTag("rf_click");
        st.board = ty.label(s, BOARD[0], Tycoon.Y + 3.7, BOARD[1], "", 0.8f);
        boardText(st, p);
    }

    private void boardText(State st, Player p) {
        if (st.board == null || !st.board.isValid()) return;
        st.board.text(Text.mm(st.order != null ? Lang.t(p, "rf.or.board.busy", st.order.loaded, st.order.crates)
                : st.urgent != null ? Lang.t(p, "rf.or.board.urgent", Math.max(0, (st.urgentUntil - System.currentTimeMillis()) / 1000)) : pause(st) > 0 ? Lang.t(p, "rf.or.board.pause", Text.mmss(pause(st))) : Lang.t(p, "rf.or.board")));
    }

    /** Seconds till new offers come, 0 = they are there. */
    private static int pause(State st) {
        return st.offers[0] != null ? 0 : (int) Math.max(1, (st.refresh - System.currentTimeMillis()) / 1000 + 1);
    }

    /** A rush order that announces itself (one of the factory's random events): better paid, less time, soon gone. */
    boolean urgent(Tycoon.Site s, Player p) {
        State st = states.get(s);
        if (st == null || st.order != null || st.urgent != null) return false;
        Offer f = offer(s, ty.rnd.nextInt(2), true);
        if (f == null) return false;
        st.urgent = f;
        st.urgentUntil = System.currentTimeMillis() + URGENT;
        p.showTitle(Title.title(Text.mm(Lang.t(p, "rf.or.urgent.title")), Text.mm(Lang.t(p, "rf.or.urgent.sub", SIZES[f.size()][0], Tycoon.money(reward(s, f)))),
                Title.Times.times(Duration.ofMillis(150), Duration.ofMillis(2500), Duration.ofMillis(400))));
        Lang.msg(p, "rf.or.urgent.chat", URGENT / 1000);
        p.playSound(p.getLocation(), Sound.BLOCK_BELL_USE, 1f, 1.2f);
        return true;
    }

    // ---------------------------------------------------------------- the board

    /** One line for the tablet: what is going on with the orders. */
    String state(Player p) {
        Tycoon.Site s = ty.sites.get(p.getUniqueId());
        State st = s == null ? null : states.get(s);
        if (st == null) return Lang.t(p, "rf.or.state.none");
        if (st.order != null) return Lang.t(p, "rf.or.state.busy", st.order.loaded, st.order.crates);
        return Lang.t(p, st.urgent != null ? "rf.or.state.urgent" : "rf.or.state.free");
    }

    void menu(Player p) {
        Tycoon.Site s = ty.sites.get(p.getUniqueId());
        State st = s == null ? null : states.get(s);
        if (st == null || !s.active) {
            Lang.msg(p, "rf.or.state.none");
            return;
        }
        Menu m = Menu.paint(p, PackArt.Theme.TYCOON, 3, Lang.t(p, "rf.or.menu"));
        if (st.order != null) {
            Order o = st.order;
            m.set(12, icon(o.offer, Lang.t(p, "rf.or.state.busy", o.loaded, o.crates), Lang.lines(p, "rf.or.running", Lang.t(p, "rf.p." + Tycoon.PRODUCTS[o.offer.tier()]),
                    Text.mmss(Math.max(0, o.left)), Tycoon.money(o.reward))));
            m.set(14, Items.make(Material.BARRIER, Lang.t(p, "rf.or.cancel"), Lang.lines(p, "rf.or.cancel.lore")), e -> {
                p.closeInventory();
                if (states.get(s) != st || st.order != o) return;
                Lang.msg(p, "rf.or.cancelled");
                end(s, st, p);
            });
        } else {
            if (pause(st) > 0) m.set(13, Items.make(Material.CLOCK, Lang.t(p, "rf.or.board.pause", Text.mmss(pause(st)))));
            for (int i = 0; i < SIZES.length; i++) put(m, 11 + 2 * i, s, st, st.offers[i], p);
            put(m, 4, s, st, st.urgent, p);
        }
        m.set(18, Items.make(Material.ARROW, Lang.t(p, "word.back")), e -> ty.menus.tablet(p));
        m.fill(Material.GRAY_STAINED_GLASS_PANE);
        p.openInventory(m.getInventory());
    }

    private ItemStack icon(Offer f, String name, List<String> lore) {
        return PackIcons.model(Items.make(Material.PAPER, name, lore), "rf_prod_" + f.tier());
    }

    private void put(Menu m, int slot, Tycoon.Site s, State st, Offer f, Player p) {
        if (f == null) return;
        ItemStack it = icon(f, Lang.t(p, f.urgent() ? "rf.or.offer.urgent" : "rf.or.offer." + f.size()), Lang.lines(p, "rf.or.offer.lore", Lang.t(p, "rf.or.c." + f.customer()),
                SIZES[f.size()][0], perCrate(s, f), Lang.t(p, "rf.p." + Tycoon.PRODUCTS[f.tier()]), Text.mmss(seconds(s, f)), Tycoon.money(reward(s, f))));
        m.set(slot, f.urgent() ? Items.glow(it) : it, e -> {
            p.closeInventory();
            // gone in the meantime: new offers came, the rush order's time is up, the plot was given up
            boolean there = f == st.urgent && System.currentTimeMillis() <= st.urgentUntil;
            for (Offer x : st.offers) if (x == f) there = true;
            if (states.get(s) != st || st.order != null || !there) {
                Lang.msg(p, "rf.or.gone");
                return;
            }
            if (ty.raiders.active(s) || ty.events.busy(s) || ty.combat.fighting(p)) {
                Lang.msg(p, "rf.or.notnow");
                return;
            }
            take(s, st, f, p);
        });
    }

    private void take(Tycoon.Site s, State st, Offer f, Player p) {
        Order o = new Order();
        o.offer = f;
        o.crates = SIZES[f.size()][0];
        o.perCrate = perCrate(s, f);
        o.left = o.time = seconds(s, f);
        o.reward = reward(s, f);
        st.order = o;
        st.urgent = null;
        // the van backs in from the gate, its doors to the hall
        o.van = ty.model(s, "rf_car_van", VAN[0], Tycoon.Y + 1, VAN_GATE, 0, VAN_SCALE);
        o.van.setTeleportDuration(50);
        o.ready = ty.tickNo + 55;
        Bukkit.getScheduler().runTaskLater(ty.plugin, () -> {
            if (st.order == o && o.van.isValid()) o.van.teleport(vanAt(s, VAN[1]));
        }, 3L);
        Bukkit.getScheduler().runTaskLater(ty.plugin, () -> {
            if (st.order != o || s.gone) return;
            o.hit = ty.hitbox(s, VAN[0], Tycoon.Y + 1, VAN[1] - 0.6, 3.2f, 2.6f, "rf_van");
            o.hit.addScoreboardTag("rf_click");
            o.label = ty.label(s, VAN[0], Tycoon.Y + 4.4, VAN[1], "", 1f);
            ty.world.playSound(vanAt(s, VAN[1]), Sound.BLOCK_IRON_DOOR_OPEN, 1f, 0.8f);
        }, 55L);
        Sfx.at(vanAt(s, VAN_GATE), Sfx.CAR_HORN, 0.8f, 0.8f);
        Lang.msg(p, "rf.or.taken", o.crates, o.perCrate, Lang.t(p, "rf.p." + Tycoon.PRODUCTS[f.tier()]));
        p.showTitle(Title.title(Text.mm(Lang.t(p, "rf.or.taken.title")), Text.mm(Lang.t(p, "rf.or.taken.sub")),
                Title.Times.times(Duration.ofMillis(150), Duration.ofMillis(2200), Duration.ofMillis(300))));
    }

    private Location vanAt(Tycoon.Site s, double z) {
        return new Location(ty.world, s.ox() + VAN[0], Tycoon.Y + 1 + 0.5 * VAN_SCALE, s.oz() + z, 180f, 0f);
    }

    // ---------------------------------------------------------------- packing, carrying, loading

    /** Something reached the collector (one thing on the belt may stand for several products): into the crate being packed. */
    void delivered(Tycoon.Site s, Tycoon.Product pr) {
        State st = states.get(s);
        Order o = st == null ? null : st.order;
        if (o == null || pr.tier != o.offer.tier() || o.packed >= o.crates) return;
        o.made += pr.count;
        while (o.made >= o.perCrate && o.packed < o.crates) {
            o.made -= o.perCrate;
            packed(s, o);
        }
    }

    private void packed(Tycoon.Site s, Order o) {
        Crate c = new Crate(s, o.packed++);
        o.waiting.add(c);
        show(c, o.offer.tier());
        Location l = at(s, spot(c.spot), 1.6);
        ty.world.spawnParticle(Particle.CLOUD, l, 8, 0.3, 0.3, 0.3, 0.02);
        ty.world.playSound(l, Sound.BLOCK_BARREL_CLOSE, 1f, 0.8f);
        Player p = Bukkit.getPlayer(s.owner.id);
        if (p == null || ty.tutorial.playing(p)) return;
        p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_CHIME, 0.7f, 1.5f);
        if (!carrying(p)) p.sendActionBar(Text.mm(Lang.t(p, "rf.or.packed", o.packed, o.crates)));
    }

    private void show(Crate c, int tier) {
        double[] v = spot(c.spot);
        c.model = ty.model(c.site, "rf_prod_" + tier, v[0], Tycoon.Y + 1, v[1], 0, 0.95f);
        c.model.setTeleportDuration(2);
        c.model.setGlowing(true);
        c.model.setGlowColorOverride(org.bukkit.Color.fromRGB(0x4FB4FF));
        c.hit = ty.hitbox(c.site, v[0], Tycoon.Y + 1, v[1], 1.2f, 1.4f, "rf_crate");
        c.hit.addScoreboardTag("rf_click");
    }

    private void drop(Tycoon.Site s, Entity e) {
        if (e == null) return;
        e.remove();
        s.entities.remove(e);
    }

    boolean clicked(Player p, Entity en) {
        var tags = en.getScoreboardTags();
        boolean board = tags.contains("rf_order_board"), crate = tags.contains("rf_crate"), van = tags.contains("rf_van");
        if (!board && !crate && !van) return false;
        if (ty.tutorial.playing(p)) return true;
        for (Map.Entry<Tycoon.Site, State> e : states.entrySet()) {
            Tycoon.Site s = e.getKey();
            if (!tags.contains(s.tag())) continue;
            Order o = e.getValue().order;
            boolean mine = s.owner.id.equals(p.getUniqueId());
            if (board ? !mine : !mine && !ty.gangs.ally(s.owner.id, p.getUniqueId())) p.sendActionBar(Text.mm(Lang.t(p, "rf.or.foreign")));
            else if (board) menu(p);
            else if (o != null && van) {
                Crate c = carried.get(p.getUniqueId());
                if (c != null && c.site == s) load(p, c);
                else p.sendActionBar(Text.mm(Lang.t(p, "rf.or.van.empty")));
            } else if (o != null) for (Crate c : o.waiting) if (c.by == null && en.equals(c.hit)) {
                take(p, c);
                break;
            }
            return true;
        }
        return true;
    }

    private void take(Player p, Crate c) {
        if (carrying(p)) {
            p.sendActionBar(Text.mm(Lang.t(p, "rf.or.one")));
            return;
        }
        c.by = p.getUniqueId();
        drop(c.site, c.hit);
        c.hit = null;
        c.model.setGlowing(false);
        carried.put(p.getUniqueId(), c);
        p.playSound(p.getLocation(), Sound.ITEM_ARMOR_EQUIP_LEATHER, 1f, 0.7f);
        p.sendActionBar(Text.mm(Lang.t(p, "rf.or.carry")));
    }

    /** The crate goes back to the collector: its carrier left the plot, died, went to watch a film... */
    private void back(Crate c) {
        if (c.by != null) carried.remove(c.by);
        c.by = null;
        State st = states.get(c.site);
        if (st == null || st.order == null || !st.order.waiting.contains(c)) return;
        drop(c.site, c.model);
        show(c, st.order.offer.tier());
    }

    /** Every tick: carried crates are held in front of their carriers; by the van's doors they are loaded by themselves. */
    private void carry() {
        if (carried.isEmpty()) return;
        for (Map.Entry<UUID, Crate> e : new ArrayList<>(carried.entrySet())) {
            Player p = Bukkit.getPlayer(e.getKey());
            Crate c = e.getValue();
            if (p == null || p.isDead() || p.getGameMode() == GameMode.SPECTATOR || !ty.isTycoon(p.getWorld()) || ty.siteAt(p.getLocation()) != c.site) {
                back(c);
                if (p != null && ty.isTycoon(p.getWorld()) && !ty.tutorial.playing(p)) p.sendActionBar(Text.mm(Lang.t(p, "rf.or.returned")));
                continue;
            }
            if (!c.model.isValid()) {
                back(c);
                continue;
            }
            Location l = p.getLocation();
            double r = Math.toRadians(l.getYaw());
            c.model.teleport(new Location(ty.world, l.getX() - Math.sin(r) * 0.8, l.getY() + (p.isSneaking() ? 0.7 : 0.9), l.getZ() + Math.cos(r) * 0.8, l.getYaw() + 180f, 0f));
            if (ty.tickNo % 4 == 0 && l.distanceSquared(at(c.site, new double[]{VAN[0], VAN[1] - 1.5}, 1)) < 7) load(p, c);
        }
    }

    private void load(Player p, Crate c) {
        State st = states.get(c.site);
        Order o = st == null ? null : st.order;
        if (o == null || !o.waiting.contains(c) || ty.tickNo < o.ready) return;
        // a gang mate's share comes on top, by their own income: a rich friend can't feed a poor one with it
        if (!c.site.owner.id.equals(p.getUniqueId())) {
            Tycoon.Profile me = ty.profile(p.getUniqueId());
            double share = Math.min(o.reward * 0.6 / o.crates * 0.25, Math.max(50, ty.income(me) * 30));
            me.cash += share;
            ty.earn(me, share);
            Lang.msg(p, "rf.or.helped", Tycoon.money(share));
        }
        loaded(st, c);
    }

    private void loaded(State st, Crate c) {
        Order o = st.order;
        Tycoon.Site s = c.site;
        if (c.by != null) carried.remove(c.by);
        o.waiting.remove(c);
        drop(s, c.model);
        drop(s, c.hit);
        o.loaded++;
        double pay = o.reward * 0.6 / o.crates;
        s.owner.cash += pay;
        ty.earn(s.owner, pay);
        Location van = at(s, new double[]{VAN[0], VAN[1] - 2.2}, 2.2);
        ty.world.spawnParticle(Particle.WAX_ON, van, 14, 0.5, 0.5, 0.4, 0);
        ty.world.playSound(van, Sound.BLOCK_BARREL_CLOSE, 1f, 0.7f);
        boolean all = o.loaded >= o.crates;
        double early = Math.max(0, o.left) / (double) o.time, rest = o.reward * (0.4 + 0.25 * early);
        if (all) {
            s.owner.cash += rest;
            ty.earn(s.owner, rest);
            s.owner.add("rush", 1);
            s.owner.add("orders", 1);
            s.owner.add("events", 1);
            ty.menus.progress(s.owner, "events", 1);
        }
        Player p = Bukkit.getPlayer(s.owner.id);
        if (p != null) {
            Sfx.play(p, Sfx.COIN, 0.7f, 1f + 0.1f * o.loaded);
            p.sendActionBar(Text.mm(Lang.t(p, "rf.or.loaded", o.loaded, o.crates, Tycoon.money(pay))));
            if (all) {
                p.showTitle(Title.title(Text.mm(Lang.t(p, "rf.or.done.title")), Text.mm(Lang.t(p, "rf.or.done.sub", Tycoon.money(o.reward * 0.6 + rest))),
                        Title.Times.times(Duration.ofMillis(100), Duration.ofMillis(2300), Duration.ofMillis(400))));
                Lang.msg(p, "rf.or.done.chat", Tycoon.money(rest), Text.mmss(Math.max(0, o.left)));
                Sfx.play(p, Sfx.ACHIEVEMENT, 0.7f, 1.3f);
                ty.menus.checkAchievements(p, s.owner);
            }
        }
        if (all) end(s, st, p);
    }

    /** A packed crate nobody carries (and a van that is there), or null. */
    private Crate free(Tycoon.Site s) {
        State st = states.get(s);
        if (st == null || st.order == null || ty.tickNo < st.order.ready) return null;
        for (Crate c : st.order.waiting) if (c.by == null) return c;
        return null;
    }

    /** The drone's help: it loads one packed crate by itself. */
    boolean help(Tycoon.Site s) {
        Crate c = free(s);
        if (c == null) return false;
        loaded(states.get(s), c);
        return true;
    }

    /** Where the owner should go now (plot-local), or null: the van with a crate in hand, else the packed crates. */
    double[] target(Tycoon.Site s, Player p) {
        return carrying(p) ? new double[]{VAN[0], VAN[1] - 2.5} : free(s) != null ? new double[]{CRATES[0] + 1.3, CRATES[1] + 1.8} : null;
    }

    /** The order is over: crates and the bar go, the van drives off, the board has new offers. */
    private void end(Tycoon.Site s, State st, Player p) {
        Order o = st.order;
        st.order = null;
        clear(s, o, p);
        // a short breath before the next offers: one order right after another would be worth more than the factory
        st.refresh = System.currentTimeMillis() + PAUSE;
        java.util.Arrays.fill(st.offers, null);
        ty.dirty();
        o.van.setTeleportDuration(45);
        o.van.teleport(vanAt(s, VAN_GATE + 1));
        Bukkit.getScheduler().runTaskLater(ty.plugin, () -> drop(s, o.van), 46L);
    }

    private void clear(Tycoon.Site s, Order o, Player p) {
        for (Crate c : o.waiting) {
            if (c.by != null) carried.remove(c.by);
            drop(s, c.model);
            drop(s, c.hit);
        }
        o.waiting.clear();
        drop(s, o.hit);
        drop(s, o.label);
        if (o.bar != null && p != null) p.hideBossBar(o.bar);
    }

    void release(Tycoon.Site s) {
        State st = states.remove(s);
        if (st == null || st.order == null) return;
        Order o = st.order;
        st.order = null;
        clear(s, o, Bukkit.getPlayer(s.owner.id));
        drop(s, o.van);
    }

    void left(Player p) {
        Crate c = carried.get(p.getUniqueId());
        if (c != null) back(c);
    }

    String line(Tycoon.Site s, Player p) {
        State st = states.get(s);
        return st == null || st.order == null ? null : Lang.t(p, "rf.sb.order", st.order.loaded, st.order.crates);
    }
}
