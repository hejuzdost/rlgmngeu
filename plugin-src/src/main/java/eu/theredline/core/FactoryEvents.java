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
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Interaction;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.inventory.ItemStack;
import org.bukkit.util.Transformation;
import org.joml.AxisAngle4f;
import org.joml.Vector3f;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Redline Factory's random events, so a session is never just waiting:
 * <ul>
 *   <li>Power cut (your factory, with a power plant): the machines stand still. Find the two or three fuse boxes
 *       that blew, switch them on, then start the generator: repeat the order its buttons light up in.</li>
 *   <li>Jammed belt (your factory): the pressure rises while you pull out the stuck pieces, always the glowing one;
 *       a wrong one lets the pressure jump.</li>
 *   <li>Storm (your factory, FactoryWeather): put up three lightning rods in time and the bolt charges the turbo;
 *       too late and it hits the power plant.</li>
 *   <li>Rush order (your factory): FactoryOrders.</li>
 *   <li>Meteor (the whole district): dig it apart together by hitting its hot spots, then collect the shards.</li>
 *   <li>Golden rush, stock boom, transport strike (the whole district).</li>
 * </ul>
 * Everything ends by itself after a while; what is not repaired costs only the reward. Your own events come every
 * 5-9 active minutes (research and perks: more often), the district's every 7-12.
 */
final class FactoryEvents {
    /** Plot-local spots inside the hall, clear of the pads, the belt, the truck's way and the furniture. */
    private static final double[][] BOXES = {{21.5, 28}, {34.5, 28}, {62.5, 28}, {75.5, 28}, {36.5, 48}, {57.5, 47}};
    private static final double[][] BUTTONS = {{46.7, 20.3}, {48.5, 20.3}, {50.3, 20.3}};
    private static final Material[] BUTTON = {Material.RED_CONCRETE, Material.YELLOW_CONCRETE, Material.BLUE_CONCRETE};
    private static final double[][] RODS = {{24.5, 61.9}, {43.2, 63.5}, {62, 61.9}, {80, 61.9}};
    private static final int OUTAGE = 150, RODS_TIME = 40, PIECES = 5;

    private final Tycoon ty;
    private final Map<Integer, Long> goldenUntil = new HashMap<>(), nextGlobal = new HashMap<>();
    private final Map<Integer, Meteor> meteors = new HashMap<>();
    private final Map<UUID, BossBar> bars = new HashMap<>();
    private final Map<Tycoon.Site, Trouble> troubles = new HashMap<>();

    enum Kind { OUTAGE, JAM, RODS }

    /** One thing to click: a fuse box, a stuck piece, a rod. */
    private static final class Thing {
        double[] at;
        ItemDisplay model;
        Interaction hit;
        TextDisplay label;
        boolean done;
    }

    /** What is wrong in one factory. */
    private static final class Trouble {
        final Kind kind;
        final List<Thing> things = new ArrayList<>();
        /** Seconds left and seconds it has lasted. */
        int left, lasted;
        /** Outage: the generator's buttons, the order to repeat, how far the player is; until when it is being shown. */
        final List<Thing> buttons = new ArrayList<>();
        List<Integer> order = new ArrayList<>();
        int step;
        long showing;
        TextDisplay label;
        /** Jam: the glowing piece, the pressure 0-100. */
        Thing loose;
        double pressure;
        BossBar bar;

        Trouble(Kind kind) {
            this.kind = kind;
        }
    }

    private static final class Meteor {
        ItemDisplay rock, spot;
        Interaction hit, spotHit;
        TextDisplay label;
        Location at;
        long until;
        boolean landed;
        int hp, max;
        final Map<UUID, Integer> hits = new HashMap<>();
    }

    private static final class Shard {
        ItemDisplay d;
        Location at;
        long until;
    }

    private final List<Shard> shards = new ArrayList<>();

    FactoryEvents(Tycoon ty) {
        this.ty = ty;
    }

    void start() {
        Bukkit.getScheduler().runTaskTimer(ty.plugin, this::shards, 5L, 5L);
    }

    /** When the next event of a factory comes (ms from now). */
    long delay(Tycoon.Profile o) {
        double f = 1 + 0.15 * o.level("luck") + 0.25 * o.perk("lucky");
        return (long) ((5 + Math.random() * 4) * 60_000 / f);
    }

    boolean golden(int district) {
        return goldenUntil.getOrDefault(district, 0L) > System.currentTimeMillis();
    }

    // ---------------------------------------------------------------- per factory

    /** Something is wrong here right now (power cut, jam, lightning rods). */
    boolean busy(Tycoon.Site s) {
        return troubles.containsKey(s);
    }

    /** Nothing else is going on and the owner is at home (from the town nobody makes it back in time), so something may start. */
    private boolean calm(Tycoon.Site s, Player p) {
        return s.active && !busy(s) && !ty.orders.busy(s) && !ty.raiders.active(s) && !ty.tutorial.playing(p) && !ty.combat.fighting(p)
                && ty.siteAt(p.getLocation()) == s && System.currentTimeMillis() - s.lastMove <= Tycoon.AFK_MS;
    }

    void second(Tycoon.Site s, Player p) {
        long now = System.currentTimeMillis();
        Trouble t = troubles.get(s);
        if (t != null) {
            // a film: everything waits
            if (!ty.tutorial.playing(p)) going(s, p, t);
            return;
        }
        if (s.nextEvent <= 0 || now < s.nextEvent || !calm(s, p)) return;
        List<String> can = new ArrayList<>();
        if (s.has("power1")) can.add("outage");
        if (s.has("d1")) can.add("jam");
        if (s.has("d1")) can.add("urgent");
        s.nextEvent = now + delay(s.owner);
        if (!can.isEmpty()) force(s, p, can.get(ty.rnd.nextInt(can.size())));
    }

    /** Starts one event of a factory now (also for the story, which can't wait for chance): "outage", "jam" or "urgent". */
    boolean force(Tycoon.Site s, Player p, String kind) {
        if (!calm(s, p)) return false;
        switch (kind) {
            case "outage" -> {
                if (!s.has("power1")) return false;
                outage(s, p);
            }
            case "jam" -> {
                if (!s.has("d0")) return false;
                jam(s, p);
            }
            default -> {
                if (!ty.orders.urgent(s, p)) return false;
            }
        }
        return true;
    }

    private void announce(Player p, String key, Object... args) {
        p.showTitle(Title.title(Text.mm(Lang.t(p, key + ".title")), Text.mm(Lang.t(p, key + ".sub", args)),
                Title.Times.times(Duration.ofMillis(150), Duration.ofMillis(2500), Duration.ofMillis(400))));
        Lang.msg(p, key + ".chat", args);
    }

    /** A thing to click, with its label (null = none). */
    private Thing thing(Tycoon.Site s, double x, double y, double z, ItemStack look, float scale, float w, float h, String tag, String text) {
        Thing t = new Thing();
        t.at = new double[]{x, z};
        t.model = ty.model(s, "rf_panel", x, y, z, 0, scale);
        t.model.setItemStack(look);
        t.hit = ty.hitbox(s, x, y, z, w, h, tag);
        if (text != null) t.label = ty.label(s, x, y + h + 0.5, z, text, 0.8f);
        return t;
    }

    private static void glow(Thing t, Color c) {
        if (t.model == null || !t.model.isValid()) return;
        t.model.setGlowing(c != null);
        if (c != null) t.model.setGlowColorOverride(c);
    }

    private void remove(Tycoon.Site s, Entity e) {
        if (e == null) return;
        e.remove();
        s.entities.remove(e);
    }

    private void remove(Tycoon.Site s, Thing t) {
        remove(s, t.model);
        remove(s, t.hit);
        remove(s, t.label);
    }

    private Location at(Tycoon.Site s, double x, double up, double z) {
        return new Location(ty.world, s.ox() + x, Tycoon.Y + up, s.oz() + z);
    }

    private static List<double[]> some(double[][] of, int n) {
        List<double[]> l = new ArrayList<>(List.of(of));
        Collections.shuffle(l);
        return l.subList(0, n);
    }

    private static final Color RED = Color.fromRGB(0xFF3B3B), GREEN = Color.fromRGB(0x5CFF7A);

    // ---------------------------------------------------------------- the power cut

    private void outage(Tycoon.Site s, Player p) {
        Trouble t = new Trouble(Kind.OUTAGE);
        t.left = OUTAGE;
        troubles.put(s, t);
        s.outage = true;
        for (double[] b : some(BOXES, s.has("power2") ? 3 : 2)) {
            Thing th = thing(s, b[0], Tycoon.Y + 1, b[1], ty.modelItem("rf_panel"), 1.2f, 1.5f, 2.1f, "rf_fix", Lang.t(p, "rf.ev.outage.box"));
            glow(th, RED);
            t.things.add(th);
        }
        t.label = ty.label(s, 48.5, Tycoon.Y + 4.6, 20.5, Lang.t(p, "rf.ev.outage.label", 0, t.things.size()), 1.1f);
        announce(p, "rf.ev.outage", t.things.size());
        p.playSound(p.getLocation(), Sound.BLOCK_BEACON_DEACTIVATE, 1f, 0.6f);
    }

    private static int left(Trouble t) {
        int n = 0;
        for (Thing x : t.things) if (!x.done) n++;
        return n;
    }

    /** A fuse box is on again; after the last one the generator's buttons light up. */
    private void box(Tycoon.Site s, Trouble t, Thing th, Player p) {
        th.done = true;
        glow(th, GREEN);
        remove(s, th.hit);
        remove(s, th.label);
        th.label = null;
        Location l = at(s, th.at[0], 2.2, th.at[1]);
        ty.world.spawnParticle(Particle.ELECTRIC_SPARK, l, 20, 0.4, 0.5, 0.4, 0.1);
        ty.world.playSound(l, Sound.BLOCK_LEVER_CLICK, 1f, 1.4f);
        ty.world.playSound(l, Sound.BLOCK_BEACON_POWER_SELECT, 0.6f, 1.6f);
        int n = left(t);
        t.label.text(Text.mm(Lang.t(p, "rf.ev.outage.label", t.things.size() - n, t.things.size())));
        if (n > 0) {
            p.sendActionBar(Text.mm(Lang.t(p, "rf.ev.outage.next", n)));
            return;
        }
        for (int i = 0; i < BUTTONS.length; i++) t.buttons.add(thing(s, BUTTONS[i][0], Tycoon.Y + 1.9, BUTTONS[i][1], new ItemStack(BUTTON[i]), 0.6f, 1.1f, 1.0f, "rf_fix", null));
        for (int i = 0; i < 4; i++) t.order.add(ty.rnd.nextInt(BUTTONS.length));
        p.sendActionBar(Text.mm(Lang.t(p, "rf.ev.outage.generator")));
        t.label.text(Text.mm(Lang.t(p, "rf.ev.outage.wait")));
        // shown once the player stands there (going)
    }

    /** The buttons light up one after another. */
    private void show(Tycoon.Site s, Trouble t, Player p) {
        t.step = 0;
        int each = 13;
        t.showing = ty.tickNo + 12 + (long) each * t.order.size();
        t.label.text(Text.mm(Lang.t(p, "rf.ev.outage.watch")));
        List<Integer> order = List.copyOf(t.order);
        for (int i = 0; i < order.size(); i++) {
            int b = order.get(i);
            Bukkit.getScheduler().runTaskLater(ty.plugin, () -> { if (troubles.get(s) == t) flash(s, t, b); }, 12L + (long) i * each);
        }
        Bukkit.getScheduler().runTaskLater(ty.plugin, () -> {
            if (troubles.get(s) == t && t.label.isValid()) t.label.text(Text.mm(Lang.t(p, "rf.ev.outage.repeat", t.step, t.order.size())));
        }, 12L + (long) each * order.size());
    }

    private void flash(Tycoon.Site s, Trouble t, int b) {
        Thing th = t.buttons.get(b);
        if (!th.model.isValid()) return;
        glow(th, Color.WHITE);
        ty.world.playSound(at(s, th.at[0], 2.3, th.at[1]), Sound.BLOCK_NOTE_BLOCK_BIT, 1f, 0.8f + 0.35f * b);
        ty.world.spawnParticle(Particle.END_ROD, at(s, th.at[0], 2.3, th.at[1] + 0.5), 4, 0.15, 0.15, 0.05, 0.01);
        Bukkit.getScheduler().runTaskLater(ty.plugin, () -> glow(th, null), 8L);
    }

    private void button(Tycoon.Site s, Trouble t, int b, Player p) {
        if (t.showing <= 0 || ty.tickNo < t.showing) return;
        flash(s, t, b);
        if (t.order.get(t.step) != b) {
            // wrong: a shorter order next time, so nobody is stuck on it
            p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_BASS, 1f, 0.6f);
            ty.world.spawnParticle(Particle.ELECTRIC_SPARK, at(s, 48.5, 2.5, 20.6), 25, 1, 0.5, 0.2, 0.2);
            p.sendActionBar(Text.mm(Lang.t(p, "rf.ev.outage.wrong")));
            if (t.order.size() > 2) t.order.removeLast();
            show(s, t, p);
            return;
        }
        if (++t.step < t.order.size()) {
            t.label.text(Text.mm(Lang.t(p, "rf.ev.outage.repeat", t.step, t.order.size())));
            return;
        }
        end(s, t);
        s.owner.add("outages", 1);
        ty.world.playSound(at(s, 48.5, 2, 20.5), Sound.BLOCK_BEACON_ACTIVATE, 1f, 1.2f);
        repaired(s, "rf.ev.outage.done", 75, t.lasted <= 45);
    }

    // ---------------------------------------------------------------- the jammed belt

    private void jam(Tycoon.Site s, Player p) {
        Trouble t = new Trouble(Kind.JAM);
        troubles.put(s, t);
        s.jamX = Tycoon.dropperX(0) + 3 + ty.rnd.nextInt(Tycoon.dropperX(8) - Tycoon.dropperX(0) - 3) + 0.5;
        int best = 0;
        for (int k = 0; k < Tycoon.TIERS; k++) if (s.has("d" + k)) best = k;
        for (int i = 0; i < PIECES; i++) {
            Thing th = thing(s, s.jamX + (i - 2) * 1.15, Tycoon.Y + 1.9, 41.0, ty.modelItem("rf_prod_" + Math.max(0, best - i % 3)), 0.8f, 1.05f, 1.1f, "rf_jam", null);
            t.things.add(th);
        }
        t.label = ty.label(s, s.jamX, Tycoon.Y + 4.6, 41.0, Lang.t(p, "rf.ev.jam.label", 0, PIECES), 1f);
        t.bar = BossBar.bossBar(Component.empty(), 0f, BossBar.Color.RED, BossBar.Overlay.NOTCHED_10);
        loose(t);
        announce(p, "rf.ev.jam");
        p.playSound(p.getLocation(), Sound.ENTITY_IRON_GOLEM_HURT, 0.8f, 0.6f);
    }

    /** Another piece comes loose (glows). */
    private void loose(Trouble t) {
        List<Thing> l = new ArrayList<>(t.things);
        l.removeIf(x -> x.done);
        t.loose = l.isEmpty() ? null : l.get(ty.rnd.nextInt(l.size()));
        for (Thing x : l) glow(x, x == t.loose ? GREEN : null);
    }

    private void piece(Tycoon.Site s, Trouble t, Thing th, Player p) {
        Location l = at(s, th.at[0], 2.4, th.at[1]);
        if (th != t.loose) {
            t.pressure += 10;
            ty.world.spawnParticle(Particle.CLOUD, l, 10, 0.2, 0.2, 0.2, 0.1);
            p.playSound(l, Sound.BLOCK_FIRE_EXTINGUISH, 0.7f, 1.2f);
            p.sendActionBar(Text.mm(Lang.t(p, "rf.ev.jam.wrong")));
            return;
        }
        th.done = true;
        remove(s, th.hit);
        // it flies out over the player's head
        th.model.setTeleportDuration(12);
        glow(th, null);
        th.model.teleport(th.model.getLocation().add(0, 2.2, 3.5));
        Bukkit.getScheduler().runTaskLater(ty.plugin, () -> remove(s, th.model), 14L);
        ty.world.spawnParticle(Particle.CRIT, l, 12, 0.3, 0.3, 0.3, 0.1);
        p.playSound(l, Sound.ENTITY_ZOMBIE_ATTACK_IRON_DOOR, 0.4f, 1.3f);
        int n = PIECES - left(t);
        t.label.text(Text.mm(Lang.t(p, "rf.ev.jam.label", n, PIECES)));
        if (n < PIECES) {
            loose(t);
            return;
        }
        end(s, t);
        repaired(s, "rf.ev.jam.done", 45, t.pressure <= 50);
    }

    // ---------------------------------------------------------------- the lightning rods

    /** A storm over this factory (FactoryWeather): the rods. False when something else is going on. */
    boolean rods(Tycoon.Site s) {
        Player p = Bukkit.getPlayer(s.owner.id);
        if (p == null || !s.has("d1") || !calm(s, p)) return false;
        Trouble t = new Trouble(Kind.RODS);
        t.left = RODS_TIME;
        troubles.put(s, t);
        for (double[] r : some(RODS, 3)) {
            Thing th = thing(s, r[0], Tycoon.Y + 1, r[1], new ItemStack(Material.LIGHTNING_ROD), 1.4f, 1.3f, 2f, "rf_fix", Lang.t(p, "rf.ev.rods.rod"));
            glow(th, Color.fromRGB(0xFFC83C));
            t.things.add(th);
        }
        announce(p, "rf.ev.rods", RODS_TIME);
        p.playSound(p.getLocation(), Sound.ENTITY_LIGHTNING_BOLT_THUNDER, 0.7f, 1.2f);
        return true;
    }

    private void rod(Tycoon.Site s, Trouble t, Thing th, Player p) {
        th.done = true;
        remove(s, th.hit);
        remove(s, th.label);
        th.label = null;
        glow(th, GREEN);
        th.model.setTeleportDuration(8);
        th.model.teleport(th.model.getLocation().add(0, 1.6, 0));
        p.playSound(th.model.getLocation(), Sound.BLOCK_COPPER_PLACE, 1f, 1.2f);
        int n = left(t);
        if (n > 0) {
            p.sendActionBar(Text.mm(Lang.t(p, "rf.ev.rods.next", n)));
            return;
        }
        // up in time: the bolt comes down it and charges the turbo
        t.showing = -1;
        Bukkit.getScheduler().runTaskLater(ty.plugin, () -> {
            if (troubles.get(s) != t) return;
            end(s, t);
            ty.world.strikeLightningEffect(at(s, th.at[0], 3, th.at[1]));
            s.turboUntil = Math.max(s.turboUntil, System.currentTimeMillis()) + 30_000;
            s.owner.add("rods", 1);
            reward(s, "rf.ev.rods.done", 30, false);
        }, 30L);
    }

    // ---------------------------------------------------------------- going on, ending

    private void going(Tycoon.Site s, Player p, Trouble t) {
        t.lasted++;
        switch (t.kind) {
            case OUTAGE -> {
                if (t.lasted % 6 == 1) Sfx.play(p, Sfx.F_ALARM, 0.6f, 0.9f);
                if (t.lasted % 2 == 0) for (int x = 10; x <= 86; x += 8)
                    ty.world.spawnParticle(Particle.DUST, at(s, x + 0.5, 8, Tycoon.BELT_Z + 0.5), 4, 0.4, 0.2, 0.4, 0, new Particle.DustOptions(RED, 1.4f));
                for (Thing x : t.things) if (!x.done) ty.world.spawnParticle(Particle.ELECTRIC_SPARK, at(s, x.at[0], 2.5, x.at[1]), 10, 0.4, 0.5, 0.4, 0.15);
                // the generator shows its order once somebody stands in front of it
                if (!t.buttons.isEmpty() && t.showing == 0 && p.getLocation().getWorld() == ty.world && p.getLocation().distanceSquared(at(s, 48.5, 1, 22)) < 36) show(s, t, p);
                if (--t.left > 0) return;
                end(s, t);
                Lang.msg(p, "rf.ev.outage.auto");
            }
            case JAM -> {
                ty.world.spawnParticle(Particle.SMOKE, at(s, s.jamX, 2.6, Tycoon.BELT_Z + 0.5), 4 + (int) (t.pressure / 10), 0.8, 0.2, 0.3, 0.02);
                t.pressure += 2;
                t.bar.name(Text.mm(Lang.t(p, "rf.ev.jam.bar", Math.min(100, Math.round(t.pressure)))));
                t.bar.progress((float) Math.min(1, t.pressure / 100));
                p.showBossBar(t.bar);
                if (t.pressure > 70) p.playSound(at(s, s.jamX, 2, 41), Sound.BLOCK_NOTE_BLOCK_HAT, 1f, 0.8f);
                if (t.pressure < 100) return;
                Location l = at(s, s.jamX, 2.5, 40.5);
                end(s, t);
                ty.world.spawnParticle(Particle.CLOUD, l, 60, 2, 0.6, 1, 0.15);
                ty.world.playSound(l, Sound.ENTITY_GENERIC_EXPLODE, 0.7f, 1.5f);
                Lang.msg(p, "rf.ev.jam.auto");
            }
            case RODS -> {
                if (t.showing < 0) return;
                p.sendActionBar(Text.mm(Lang.t(p, "rf.ev.rods.time", t.left)));
                if (--t.left > 0) return;
                end(s, t);
                ty.world.strikeLightningEffect(at(s, 73.5, 12, 8.5));
                if (s.has("power1") && calm(s, p)) outage(s, p);
                else Lang.msg(p, "rf.ev.rods.late");
            }
        }
    }

    /** Everything of the trouble goes; the machines run again. */
    private void end(Tycoon.Site s, Trouble t) {
        troubles.remove(s);
        s.outage = false;
        s.jamX = -1;
        for (Thing x : t.things) if (t.kind != Kind.JAM || !x.done) remove(s, x);
        for (Thing x : t.buttons) remove(s, x);
        remove(s, t.label);
        Player p = Bukkit.getPlayer(s.owner.id);
        if (t.bar != null && p != null) p.hideBossBar(t.bar);
        s.nextEvent = Math.max(s.nextEvent, System.currentTimeMillis() + 120_000);
    }

    private void repaired(Tycoon.Site s, String key, int seconds, boolean quick) {
        s.owner.add("repairs", 1);
        reward(s, key, seconds, quick);
    }

    /** An event of a factory done: so many seconds of its income (half as much again when it was quick), quest and stats. */
    private void reward(Tycoon.Site s, String key, int seconds, boolean quick) {
        double reward = Math.max(100, ty.income(s.owner) * seconds) * (quick ? 1.5 : 1);
        s.owner.cash += reward;
        ty.earn(s.owner, reward);
        s.owner.add("events", 1);
        ty.menus.progress(s.owner, "events", 1);
        ty.dirty();
        Player p = Bukkit.getPlayer(s.owner.id);
        if (p == null) return;
        p.showTitle(Title.title(Text.mm(Lang.t(p, quick ? "rf.ev.done.quick" : "rf.ev.done.title")), Text.mm(Lang.t(p, key, Tycoon.money(reward))),
                Title.Times.times(Duration.ofMillis(100), Duration.ofSeconds(2), Duration.ofMillis(400))));
        Sfx.play(p, Sfx.ACHIEVEMENT, 0.7f, 1.4f);
        ty.menus.checkAchievements(p, s.owner);
    }

    void endAll(Tycoon.Site s) {
        Trouble t = troubles.get(s);
        if (t != null) end(s, t);
    }

    void hideBars(Player p) {
        BossBar b = bars.remove(p.getUniqueId());
        if (b != null) p.hideBossBar(b);
    }

    String line(Tycoon.Site s, Player p) {
        Trouble t = troubles.get(s);
        if (t != null) return Lang.t(p, t.kind == Kind.OUTAGE ? "rf.sb.ev.outage" : t.kind == Kind.JAM ? "rf.sb.ev.jam" : "rf.sb.ev.rods");
        return golden(s.district) ? Lang.t(p, "rf.sb.ev.golden") : null;
    }

    /** Where the repair goes on (plot-local), or null. */
    double[] target(Tycoon.Site s, Player p) {
        Trouble t = troubles.get(s);
        if (t == null) return null;
        if (t.kind == Kind.JAM) return new double[]{s.jamX, 42.6};
        double[] best = null;
        double near = Double.MAX_VALUE;
        for (Thing x : t.things) if (!x.done) {
            double d = p.getLocation().distanceSquared(at(s, x.at[0], 1, x.at[1]));
            if (d >= near) continue;
            near = d;
            best = x.at;
        }
        return best != null ? best : t.kind == Kind.OUTAGE ? new double[]{48.5, 22} : null;
    }

    /** The drone's help: one step of the repair (not the generator's order, that is for people). */
    boolean help(Tycoon.Site s, Player p) {
        Trouble t = troubles.get(s);
        if (t == null) return false;
        if (t.kind == Kind.JAM) {
            piece(s, t, t.loose, p);
            return true;
        }
        for (Thing x : t.things) if (!x.done) {
            if (t.kind == Kind.OUTAGE) box(s, t, x, p);
            else rod(s, t, x, p);
            return true;
        }
        return false;
    }

    // ---------------------------------------------------------------- clicks

    void clicked(Player p, Entity en) {
        Set<String> tags = en.getScoreboardTags();
        if (ty.tutorial.playing(p)) return;
        if (tags.contains("rf_meteor")) {
            for (Map.Entry<Integer, Meteor> e : meteors.entrySet()) {
                Meteor m = e.getValue();
                if (en.equals(m.spotHit)) {
                    dig(p, e.getKey(), m);
                    return;
                }
                if (en.equals(m.hit)) p.sendActionBar(Text.mm(Lang.t(p, "rf.ev.meteor.spot")));
            }
            return;
        }
        if (!tags.contains("rf_fix") && !tags.contains("rf_jam")) return;
        for (Tycoon.Site s : new ArrayList<>(troubles.keySet())) {
            if (!tags.contains(s.tag()) || !ty.gangs.ally(s.owner.id, p.getUniqueId())) continue;
            Trouble t = troubles.get(s);
            for (Thing x : t.things) if (!x.done && en.equals(x.hit)) {
                switch (t.kind) {
                    case OUTAGE -> box(s, t, x, p);
                    case JAM -> piece(s, t, x, p);
                    case RODS -> rod(s, t, x, p);
                }
                return;
            }
            for (int i = 0; i < t.buttons.size(); i++) if (en.equals(t.buttons.get(i).hit)) {
                button(s, t, i, p);
                return;
            }
        }
    }

    // ---------------------------------------------------------------- the whole district

    void districtSecond() {
        long now = System.currentTimeMillis();
        for (int d = 0; d < ty.districts.size(); d++) {
            boolean anyone = false;
            for (Tycoon.Site s : ty.districts.get(d)) if (s != null && s.active) anyone = true;
            long next = nextGlobal.computeIfAbsent(d, k -> now + 3 * 60_000L);
            if (anyone && now >= next) {
                nextGlobal.put(d, now + (long) ((7 + Math.random() * 5) * 60_000));
                double r = Math.random();
                if (r < 0.25) goldenRush(d);
                else if (r < 0.65 && !meteors.containsKey(d)) meteor(d);
                else if (r < 0.8 || !trucks(d)) city(d, boomUntil, "rf.ev.boom");
                else city(d, strikeUntil, "rf.ev.strike");
            }
            Meteor m = meteors.get(d);
            if (m != null && now > m.until) {
                // nobody finished it: whoever dug still gets their part
                if (m.landed) pay(d, m, false);
                remove(m);
                meteors.remove(d);
            } else if (m != null && m.landed) {
                ty.world.spawnParticle(Particle.LAVA, m.at.clone().add(0, 1, 0), 1, 0.6, 0.3, 0.6, 0);
                // a column of smoke over it, seen from the whole plaza
                for (int y = 3; y <= 24; y += 3) ty.world.spawnParticle(Particle.CAMPFIRE_COSY_SMOKE, m.at.clone().add(0, y, 0), 1, 0.2, 0.5, 0.2, 0.01);
            }
        }
        // the bar of the district's event (golden rush, stock boom, transport strike)
        for (Player p : ty.world.getPlayers()) {
            int d = Tycoon.districtOf(p.getLocation());
            String key = golden(d) ? "rf.ev.golden.bar" : boom(d) ? "rf.ev.boom.bar" : strike(d) ? "rf.ev.strike.bar" : null;
            if (key == null) {
                hideBars(p);
                continue;
            }
            Map<Integer, Long> m = golden(d) ? goldenUntil : boom(d) ? boomUntil : strikeUntil;
            long left = (m.get(d) - now) / 1000;
            BossBar bar = bars.computeIfAbsent(p.getUniqueId(), k -> BossBar.bossBar(Component.empty(), 1f, BossBar.Color.YELLOW, BossBar.Overlay.NOTCHED_10));
            bar.name(Text.mm(Lang.t(p, key, left)));
            bar.progress(Math.max(0f, Math.min(1f, left / (golden(d) ? 60f : 120f))));
            p.showBossBar(bar);
        }
    }

    private final Map<Integer, Long> boomUntil = new HashMap<>(), strikeUntil = new HashMap<>();

    /** Does anybody here have a truck (else a strike would mean nothing)? */
    private boolean trucks(int d) {
        for (Tycoon.Site s : ty.districts.get(d)) if (s != null && s.active && ty.logistics.truckOn(s)) return true;
        return false;
    }

    /** Stock boom: money deposited in the bank counts 1.5 times. */
    boolean boom(int district) {
        return boomUntil.getOrDefault(district, 0L) > System.currentTimeMillis();
    }

    /** Transport strike: the trucks stay home, carry your money yourself. */
    boolean strike(int district) {
        return strikeUntil.getOrDefault(district, 0L) > System.currentTimeMillis();
    }

    private void city(int d, Map<Integer, Long> until, String key) {
        until.put(d, System.currentTimeMillis() + 120_000);
        for (Player p : playersIn(d)) {
            title(p, key);
            p.playSound(p.getLocation(), Sound.BLOCK_BELL_USE, 1f, key.endsWith("boom") ? 1.4f : 0.7f);
        }
    }

    /** The title of a district's event - not over a film (its bar and the chat say it too). */
    private void title(Player p, String key) {
        if (ty.tutorial.playing(p)) return;
        p.showTitle(Title.title(Text.mm(Lang.t(p, key + ".title")), Text.mm(Lang.t(p, key + ".sub")),
                Title.Times.times(Duration.ofMillis(150), Duration.ofMillis(2500), Duration.ofMillis(400))));
    }

    private List<Player> playersIn(int d) {
        List<Player> out = new ArrayList<>();
        for (Player p : ty.world.getPlayers()) {
            int pd = (int) Math.floor((p.getLocation().getX() + Tycoon.DISTRICT / 2.0) / Tycoon.DISTRICT);
            if (Math.max(0, pd) == d) out.add(p);
        }
        return out;
    }

    private void goldenRush(int d) {
        goldenUntil.put(d, System.currentTimeMillis() + 60_000);
        for (Player p : playersIn(d)) {
            title(p, "rf.ev.golden");
            Sfx.play(p, Sfx.CASINO_FANFARE);
        }
    }

    /** The story needs a meteor now. */
    boolean forceMeteor(int d) {
        if (meteors.containsKey(d) || !ty.awake(d)) return false;
        meteor(d);
        return true;
    }

    private void meteor(int d) {
        Meteor m = new Meteor();
        m.at = landing(d);
        m.until = System.currentTimeMillis() + 180_000;
        meteors.put(d, m);
        Location sky = m.at.clone().add(-18, 60, -10);
        m.rock = ty.world.spawn(sky, ItemDisplay.class, e -> {
            e.setItemStack(ty.modelItem("rf_meteor"));
            e.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.NONE);
            e.setPersistent(false);
            e.addScoreboardTag(Tycoon.TAG);
            e.setBrightness(new Display.Brightness(15, 15));
            e.setTeleportDuration(59);
            e.setTransformation(new Transformation(new Vector3f(), new AxisAngle4f(0.6f, 1, 0, 1), new Vector3f(3f, 3f, 3f), new AxisAngle4f()));
        });
        for (Player p : playersIn(d)) {
            title(p, "rf.ev.meteor");
            Lang.msg(p, "rf.ev.meteor.chat");
            p.playSound(p.getLocation(), Sound.ENTITY_ENDER_DRAGON_GROWL, 0.4f, 1.6f);
        }
        Bukkit.getScheduler().runTaskLater(ty.plugin, () -> {
            if (m.rock.isValid()) m.rock.teleport(m.at.clone().add(0, 1.4, 0));
        }, 1L);
        for (int i = 1; i <= 58; i += 3) {
            int n = i;
            Bukkit.getScheduler().runTaskLater(ty.plugin, () -> {
                if (!m.rock.isValid()) return;
                double f = n / 59.0;
                Location l = sky.clone().add((m.at.getX() - sky.getX()) * f, (m.at.getY() + 1.4 - sky.getY()) * f, (m.at.getZ() - sky.getZ()) * f);
                ty.world.spawnParticle(Particle.FLAME, l, 10, 0.6, 0.6, 0.6, 0.02);
                ty.world.spawnParticle(Particle.LARGE_SMOKE, l, 4, 0.5, 0.5, 0.5, 0.01);
            }, n);
        }
        Bukkit.getScheduler().runTaskLater(ty.plugin, () -> {
            if (!m.rock.isValid() || meteors.get(d) != m) return;
            m.landed = true;
            int people = 0;
            for (Player p : playersIn(d)) if (ty.sites.containsKey(p.getUniqueId())) people++;
            m.hp = m.max = Math.min(20, 8 + 4 * Math.max(0, people - 1));
            ty.world.spawnParticle(Particle.EXPLOSION_EMITTER, m.at, 2, 1, 0.5, 1, 0);
            ty.world.spawnParticle(Particle.LAVA, m.at, 30, 2, 0.5, 2, 0);
            ty.world.playSound(m.at, Sound.ENTITY_GENERIC_EXPLODE, 3f, 0.7f);
            ty.world.playSound(m.at, Sound.BLOCK_ANVIL_LAND, 2f, 0.5f);
            m.hit = ty.world.spawn(m.at.clone().add(0, 0, 0), Interaction.class, e -> {
                e.setInteractionWidth(2.4f);
                e.setInteractionHeight(2.6f);
                e.setResponsive(true);
                e.setPersistent(false);
                e.addScoreboardTag(Tycoon.TAG);
                e.addScoreboardTag("rf_meteor");
            });
            for (Player p : playersIn(d)) Lang.msg(p, "rf.ev.meteor.where", m.at.getBlockX(), m.at.getBlockZ());
            m.label = ty.sign(m.at.clone().add(0, 4.2, 0), 1.4f, meteorText(m), 0, null);
            spot(m, Math.random() * Math.PI * 2);
        }, 61L);
    }

    /**
     * Where a meteor comes down: an open spot of the plaza (the town has stalls, trees and houses all round, so a
     * random point often put the rock inside one, out of sight and out of reach). A 5x5 patch with nothing above
     * the ground up to 6 blocks, away from the fountain; the avenue south of it if no try finds one.
     */
    private Location landing(int d) {
        int cx = d * Tycoon.DISTRICT;
        for (int i = 0; i < 60; i++) {
            int x = cx - 36 + ty.rnd.nextInt(72), z = 14 + ty.rnd.nextInt(46);
            if (Math.hypot(x - cx - FactoryTown.FX, z - FactoryTown.FZ) < 9) continue;
            if (open(x, z)) return new Location(ty.world, x + 0.5, Tycoon.Y + 1, z + 0.5);
        }
        return new Location(ty.world, cx + FactoryTown.FX + 0.5, Tycoon.Y + 1, FactoryTown.C2Z + 6.5);
    }

    private boolean open(int x, int z) {
        for (int dx = -2; dx <= 2; dx++) for (int dz = -2; dz <= 2; dz++) {
            if (!ty.world.getBlockAt(x + dx, Tycoon.Y, z + dz).getType().isSolid()) return false;
            for (int dy = 1; dy <= 6; dy++) if (!ty.world.getBlockAt(x + dx, Tycoon.Y + dy, z + dz).isPassable()) return false;
        }
        return true;
    }

    private String meteorText(Meteor m) {
        int left = (int) Math.ceil(10.0 * m.hp / m.max);
        return Lang.t(Lang.Language.CS, "rf.ev.meteor.label") + "\n<gray>" + Lang.t(Lang.Language.EN, "rf.ev.meteor.label") + "\n<red>" + "■".repeat(left) + "<dark_gray>" + "■".repeat(10 - left);
    }

    /** The next hot spot on the rock's side, somewhere around this direction. */
    private void spot(Meteor m, double angle) {
        Location l = m.at.clone().add(Math.cos(angle) * 1.75, 0.5 + Math.random() * 1.3, Math.sin(angle) * 1.75);
        if (m.spot == null) {
            m.spot = display(l, new ItemStack(Material.MAGMA_BLOCK), 0.55f, 0xFF8A20);
            m.spotHit = ty.world.spawn(l.clone().subtract(0, 0.5, 0), Interaction.class, e -> {
                e.setInteractionWidth(1f);
                e.setInteractionHeight(1f);
                e.setResponsive(true);
                e.setPersistent(false);
                e.addScoreboardTag(Tycoon.TAG);
                e.addScoreboardTag("rf_meteor");
            });
        } else {
            m.spot.teleport(l);
            m.spotHit.teleport(l.clone().subtract(0, 0.5, 0));
        }
    }

    private ItemDisplay display(Location l, ItemStack look, float scale, int glow) {
        return ty.world.spawn(l, ItemDisplay.class, e -> {
            e.setItemStack(look);
            e.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.NONE);
            e.setPersistent(false);
            e.addScoreboardTag(Tycoon.TAG);
            e.setBrightness(new Display.Brightness(15, 15));
            e.setGlowing(true);
            e.setGlowColorOverride(Color.fromRGB(glow));
            e.setTransformation(new Transformation(new Vector3f(), new AxisAngle4f(), new Vector3f(scale, scale, scale), new AxisAngle4f()));
        });
    }

    private void remove(Meteor m) {
        for (Entity e : new Entity[]{m.rock, m.spot, m.hit, m.spotHit, m.label}) if (e != null) e.remove();
    }

    /** A hit on the hot spot: it moves on, towards whoever is digging; the last one breaks the rock. */
    private void dig(Player p, int d, Meteor m) {
        if (!m.landed || m.hp <= 0) return;
        m.hits.merge(p.getUniqueId(), 1, Integer::sum);
        m.hp--;
        ty.world.spawnParticle(Particle.LAVA, m.spot.getLocation(), 8, 0.2, 0.2, 0.2, 0);
        ty.world.playSound(m.at, Sound.BLOCK_ANCIENT_DEBRIS_BREAK, 1f, 0.7f + 0.6f * (1 - m.hp / (float) m.max));
        if (m.hp > 0) {
            Location l = p.getLocation();
            spot(m, Math.atan2(l.getZ() - m.at.getZ(), l.getX() - m.at.getX()) + (Math.random() - 0.5) * 2.2);
            if (m.label != null) m.label.text(Text.mm(meteorText(m)));
            return;
        }
        ty.world.spawnParticle(Particle.EXPLOSION_EMITTER, m.at.clone().add(0, 1, 0), 1);
        ty.world.playSound(m.at, Sound.ENTITY_GENERIC_EXPLODE, 2f, 1.1f);
        pay(d, m, true);
        remove(m);
        meteors.remove(d);
        // the shards: for everybody, whoever runs over them
        for (int i = 0; i < 4 + 2 * m.hits.size(); i++) {
            Location to = null;
            for (int k = 0; k < 12 && to == null; k++) {
                double a = Math.random() * Math.PI * 2, r = 3 + Math.random() * 6;
                Location l = m.at.clone().add(Math.cos(a) * r, 0, Math.sin(a) * r);
                if (l.getBlock().isPassable() && l.clone().add(0, 1, 0).getBlock().isPassable() && l.clone().subtract(0, 1, 0).getBlock().getType().isSolid()) to = l;
            }
            if (to == null) to = m.at.clone();
            Shard sh = new Shard();
            sh.at = to;
            sh.until = System.currentTimeMillis() + 40_000;
            sh.d = display(m.at.clone().add(0, 2, 0), ty.modelItem("rf_meteor"), 0.6f, 0xFFC83C);
            sh.d.setTeleportDuration(14);
            shards.add(sh);
            Location goal = to.clone().add(0, 0.5, 0);
            Bukkit.getScheduler().runTaskLater(ty.plugin, () -> { if (sh.d.isValid()) sh.d.teleport(goal); }, 2L);
        }
    }

    /** Everybody who dug is paid: half for being there, the rest by how much they dug. */
    private void pay(int d, Meteor m, boolean broken) {
        for (Map.Entry<UUID, Integer> e : m.hits.entrySet()) {
            Player p = Bukkit.getPlayer(e.getKey());
            if (p == null || !ty.isTycoon(p.getWorld())) continue;
            Tycoon.Profile o = ty.profile(e.getKey());
            double reward = Math.max(250, ty.income(o) * 90) * Math.min(1, (broken ? 0.5 : 0) + e.getValue() / (double) m.max);
            o.cash += reward;
            ty.earn(o, reward);
            o.add("meteors", 1);
            o.add("events", 1);
            ty.menus.progress(o, "events", 1);
            ty.dirty();
            Sfx.play(p, Sfx.COIN, 1f, 1.2f);
            Lang.msg(p, broken ? "rf.ev.meteor.got" : "rf.ev.meteor.part", Tycoon.money(reward));
            ty.menus.checkAchievements(p, o);
        }
    }

    /** Four times a second: shards on the plaza are picked up by walking over them. */
    private void shards() {
        if (shards.isEmpty()) return;
        long now = System.currentTimeMillis();
        shards.removeIf(sh -> {
            if (!sh.d.isValid()) return true;
            for (Player p : ty.world.getPlayers()) {
                if (p.isDead() || p.getGameMode() == GameMode.SPECTATOR || p.getLocation().distanceSquared(sh.at) > 2.6) continue;
                Tycoon.Profile o = ty.profile(p.getUniqueId());
                double reward = Math.max(60, ty.income(o) * 10);
                o.cash += reward;
                ty.earn(o, reward);
                Sfx.play(p, Sfx.COIN, 0.8f, 1.6f);
                p.sendActionBar(Text.mm(Lang.t(p, "rf.ev.meteor.shard", Tycoon.money(reward))));
                sh.d.remove();
                return true;
            }
            if (now < sh.until) return false;
            sh.d.remove();
            return true;
        });
    }
}
