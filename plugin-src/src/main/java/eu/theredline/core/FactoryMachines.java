package eu.theredline.core;

import org.bukkit.Bukkit;
import org.bukkit.Color;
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
import org.bukkit.util.Transformation;
import org.joml.AxisAngle4f;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Redline Factory: work at the machines by hand.
 * <ul>
 *   <li>Left button: overdrive. A light runs to and fro over the machine; hit it while the light is in the gold
 *       field and the machine works at double speed for a few seconds. Three gold hits = a golden product. Every hit
 *       heats the machine, a bad one a lot: at 100 degrees it stops to cool down. So it pays to aim and to go
 *       round the machines, not to click fast.</li>
 *   <li>Right button: the machine's menu - levels Mk II to Mk V (worth more, bigger, glowing) and the focus: one
 *       machine half as fast again, the others much slower (for an order that wants one product).</li>
 * </ul>
 * Levels and the focus are kept in the profile's stats ("mk0".."mk9", "focus") and start over with a rebirth.
 */
final class FactoryMachines {
    /** What a product is worth at each level, and how many price stages above its machine the next level is. */
    static final double[] WORTH = {1, 1.4, 1.8, 2.3, 2.8}, STAGE = {0.8, 1.3, 1.8, 2.3};
    static final String[] MK = {"Mk I", "Mk II", "Mk III", "Mk IV", "Mk V"};
    private static final String[] MK_COLOR = {"<gray>", "<green>", "<aqua>", "<light_purple>", "<gold>"};
    static final double FOCUS = 1.5, REST = 0.4;
    /** The light: ticks there and back; half the width of the gold and the green field (the whole way = 1). */
    private static final int SWEEP = 56, CELLS = 17;
    private static final double GOLD = 0.11, GREEN = 0.25;
    private static final long WORK_MS = 6000, HIT_GAP = 300;

    private final Tycoon ty;
    private final Map<Tycoon.Site, State> states = new IdentityHashMap<>();

    private static final class State {
        final double[] heat = new double[Tycoon.TIERS], zone = new double[Tycoon.TIERS];
        final long[] over = new long[Tycoon.TIERS], stopped = new long[Tycoon.TIERS], lastHit = new long[Tycoon.TIERS];
        /** Gold hits in a row; golden products earned by hand, waiting for the machine's next drop. */
        final int[] stars = new int[Tycoon.TIERS], golden = new int[Tycoon.TIERS];
        final TextDisplay[] labels = new TextDisplay[Tycoon.TIERS];
        final String[] shown = new String[Tycoon.TIERS];
    }

    FactoryMachines(Tycoon ty) {
        this.ty = ty;
    }

    void start() {
        Bukkit.getScheduler().runTaskTimer(ty.plugin, this::lights, 2L, 2L);
    }

    // ---------------------------------------------------------------- what the rest of the factory asks

    /** 0 (Mk I) to 4 (Mk V). */
    int level(Tycoon.Profile o, int tier) {
        return levelOf(o, tier);
    }

    private static int levelOf(Tycoon.Profile o, int tier) {
        return (int) Math.max(0, Math.min(WORTH.length - 1, o.stat("mk" + tier)));
    }

    double worth(Tycoon.Profile o, int tier) {
        return WORTH[levelOf(o, tier)];
    }

    /** The speed the focus gives this machine (1 = no focus set). */
    double focus(Tycoon.Profile o, int tier) {
        long f = o.stat("focus");
        return f == 0 ? 1 : f == tier + 1 ? FOCUS : REST;
    }

    /** How fast a machine runs right now: focus, overdrive, 0 while it cools down after overheating. */
    double factor(Tycoon.Site s, int tier) {
        double f = focus(s.owner, tier);
        State st = states.get(s);
        if (st == null) return f;
        long now = System.currentTimeMillis();
        if (st.stopped[tier] > now) return 0;
        return st.over[tier] > now ? f * 2 : f;
    }

    boolean overdriven(Tycoon.Site s, int tier) {
        State st = states.get(s);
        return st != null && st.over[tier] > System.currentTimeMillis();
    }

    /** A golden product made by hand is due: taken by the machine's next drop. */
    boolean takeGolden(Tycoon.Site s, int tier) {
        State st = states.get(s);
        if (st == null || st.golden[tier] <= 0) return false;
        st.golden[tier]--;
        return true;
    }

    /** The next level's price (0 = there is none). */
    static long price(Tycoon.Profile o, int tier) {
        int l = levelOf(o, tier);
        return l >= STAGE.length ? 0 : Tycoon.price(o, tier + STAGE[l]);
    }

    /** A rebirth: every machine is Mk I again. */
    void reset(Tycoon.Profile o) {
        for (int t = 0; t < Tycoon.TIERS; t++) o.stats.remove("mk" + t);
        o.stats.remove("focus");
    }

    /** The model's scale: bigger with every level. */
    float size(Tycoon.Profile o, int tier) {
        return 2.2f * (1 + 0.045f * levelOf(o, tier));
    }

    // ---------------------------------------------------------------- the machine's hitbox, label and look

    /** A machine stands: its hitbox and its label (for the owner only). */
    void spawn(Tycoon.Site s, int t) {
        State st = states.computeIfAbsent(s, k -> new State());
        if (st.labels[t] != null) return;
        double x = Tycoon.dropperX(t) + 0.5;
        Interaction hit = ty.hitbox(s, x, Tycoon.Y + 2, Tycoon.BELT_Z + 0.5, 2.4f, 2.4f, "rf_machine");
        hit.addScoreboardTag("rf_m" + t);
        TextDisplay l = ty.label(s, x, Tycoon.Y + 4.75, Tycoon.BELT_Z + 0.5, "", 0.6f);
        l.setVisibleByDefault(false);
        l.setViewRange(0.4f);
        st.labels[t] = l;
        st.shown[t] = "";
        Player p = Bukkit.getPlayer(s.owner.id);
        if (p != null) p.showEntity(ty.plugin, l);
        look(s, t);
    }

    /** Better machines look it: bigger with every level, Mk IV glows blue and Mk V gold. */
    private void look(Tycoon.Site s, int t) {
        ItemDisplay d = s.droppers.get(t);
        if (d == null || !d.isValid()) return;
        int l = levelOf(s.owner, t);
        float z = size(s.owner, t);
        d.setTransformation(new Transformation(new Vector3f(), new AxisAngle4f(), new Vector3f(z, z, z), new AxisAngle4f()));
        d.setGlowing(l >= 3);
        d.setGlowColorOverride(l >= 4 ? Color.fromRGB(0xFFC830) : Color.fromRGB(0x35D6E6));
    }

    void release(Tycoon.Site s) {
        states.remove(s);
    }

    /** Every second for a running factory whose owner is in the world: cooling, smoke, labels. */
    void second(Tycoon.Site s, Player p) {
        State st = states.get(s);
        if (st == null) return;
        long now = System.currentTimeMillis();
        double cool = s.has("water_tower") ? 7.5 : 5;
        for (int t = 0; t < Tycoon.TIERS; t++) {
            if (st.labels[t] == null) continue;
            st.heat[t] = Math.max(0, st.heat[t] - cool);
            double x = s.ox() + Tycoon.dropperX(t) + 0.5, z = s.oz() + Tycoon.BELT_Z + 0.5;
            if (st.stopped[t] > now) ty.world.spawnParticle(Particle.LARGE_SMOKE, x, Tycoon.Y + 4, z, 6, 0.4, 0.3, 0.4, 0.02);
            else if (st.heat[t] >= 65) ty.world.spawnParticle(Particle.SMOKE, x, Tycoon.Y + 4, z, 5, 0.4, 0.2, 0.4, 0.02);
            int l = levelOf(s.owner, t);
            if (l >= 2) ty.world.spawnParticle(l >= 4 ? Particle.WAX_ON : Particle.ELECTRIC_SPARK, x, Tycoon.Y + 3.4, z, l - 1, 0.7, 0.6, 0.7, 0.01);
            if (now - st.lastHit[t] > WORK_MS) idle(s, p, st, t, now);
        }
    }

    private void text(State st, int t, String text) {
        if (text.equals(st.shown[t]) || !st.labels[t].isValid()) return;
        st.shown[t] = text;
        st.labels[t].text(Text.mm(text));
    }

    private void idle(Tycoon.Site s, Player p, State st, int t, long now) {
        int l = levelOf(s.owner, t);
        String head = MK_COLOR[l] + "<bold>" + MK[l] + "</bold>" + (s.owner.stat("focus") == t + 1 ? " <yellow>◎" : "");
        if (st.stopped[t] > now) head += "\n" + Lang.t(p, "rf.mach.stopped", (st.stopped[t] - now) / 1000 + 1);
        else if (st.heat[t] >= 10) head += "\n" + degrees(st.heat[t]);
        // how it works, until they have got the hang of it
        else if (s.owner.stat("overdrives") < 5) head += "\n" + Lang.t(p, "rf.mach.hint");
        text(st, t, head);
    }

    private static String degrees(double heat) {
        return (heat >= 75 ? "<red>" : heat >= 45 ? "<gold>" : "<gray>") + Math.round(heat) + " °C";
    }

    // ---------------------------------------------------------------- overdrive

    /** Where the light is (0..1, there and back) at a tick. */
    private static double light(long tick) {
        double f = Math.floorMod(tick, SWEEP) / (double) SWEEP;
        return f < 0.5 ? f * 2 : 2 - f * 2;
    }

    /** Every 2 ticks: the lights over the machines somebody works at. */
    private void lights() {
        if (states.isEmpty()) return;
        long now = System.currentTimeMillis();
        int at = (int) Math.round(light(ty.tickNo) * (CELLS - 1));
        for (State st : states.values()) for (int t = 0; t < Tycoon.TIERS; t++) {
            if (st.labels[t] == null || now - st.lastHit[t] > WORK_MS || st.stopped[t] > now) continue;
            StringBuilder b = new StringBuilder();
            String before = "";
            for (int i = 0; i < CELLS; i++) {
                double d = Math.abs(i / (CELLS - 1.0) - st.zone[t]);
                String c = i == at ? "<white>" : d <= GOLD ? "<gold>" : d <= GREEN ? "<dark_green>" : "<dark_gray>";
                if (!c.equals(before)) b.append(c);
                before = c;
                b.append('■');
            }
            b.append("\n<yellow>").append("★".repeat(st.stars[t])).append("<dark_gray>").append("★".repeat(3 - st.stars[t])).append("  ").append(degrees(st.heat[t]));
            text(st, t, b.toString());
        }
    }

    /** Something was clicked: true = one of the machines. */
    boolean clicked(Player p, Entity en, boolean left) {
        Set<String> tags = en.getScoreboardTags();
        if (!tags.contains("rf_machine")) return false;
        Tycoon.Site s = ty.sites.get(p.getUniqueId());
        if (s == null || !s.active || !tags.contains(s.tag()) || ty.tutorial.playing(p)
                || p.getGameMode() != GameMode.ADVENTURE && p.getGameMode() != GameMode.SURVIVAL) return true;
        for (int t = 0; t < Tycoon.TIERS; t++) if (tags.contains("rf_m" + t)) {
            if (left) hit(p, s, t);
            else menu(p, s, t);
            return true;
        }
        return true;
    }

    private void hit(Player p, Tycoon.Site s, int t) {
        State st = states.get(s);
        if (st == null || st.labels[t] == null) return;
        long now = System.currentTimeMillis();
        if (now - st.lastHit[t] < HIT_GAP) return;
        Location at = new Location(ty.world, s.ox() + Tycoon.dropperX(t) + 0.5, Tycoon.Y + 3.2, s.oz() + Tycoon.BELT_Z + 0.5);
        if (st.stopped[t] > now) {
            p.sendActionBar(Text.mm(Lang.t(p, "rf.mach.hot", (st.stopped[t] - now) / 1000 + 1)));
            Sfx.play(p, Sfx.ERROR, 0.4f, 1f);
            return;
        }
        if (s.outage) {
            p.sendActionBar(Text.mm(Lang.t(p, "rf.mach.nopower")));
            return;
        }
        boolean fresh = now - st.lastHit[t] > WORK_MS;
        st.lastHit[t] = now;
        if (fresh) {
            // the first hit only switches it on, the light starts
            st.stars[t] = 0;
            newZone(st, t);
            st.over[t] = now + 2500;
            st.heat[t] += 8;
            p.playSound(at, Sound.BLOCK_PISTON_EXTEND, 0.6f, 1.2f);
            p.sendActionBar(Text.mm(Lang.t(p, "rf.mach.start")));
        } else {
            // where the light was for the player when they clicked: their ping, and the label's own step back
            double d = Math.abs(light(ty.tickNo - 1 - Math.min(10, p.getPing() / 50)) - st.zone[t]);
            if (d <= GOLD + 0.02) {
                st.over[t] = now + 4000;
                st.heat[t] += 10;
                st.stars[t]++;
                s.owner.add("overdrives", 1);
                ty.dirty();
                p.playSound(at, Sound.BLOCK_NOTE_BLOCK_BELL, 0.8f, 1f + 0.25f * st.stars[t]);
                ty.world.spawnParticle(Particle.WAX_ON, at, 10, 0.6, 0.5, 0.6, 0);
                if (st.stars[t] >= 3) {
                    st.stars[t] = 0;
                    st.golden[t]++;
                    p.sendActionBar(Text.mm(Lang.t(p, "rf.mach.golden")));
                    p.playSound(at, Sound.BLOCK_AMETHYST_BLOCK_CHIME, 1f, 1.4f);
                } else p.sendActionBar(Text.mm(Lang.t(p, "rf.mach.perfect")));
                newZone(st, t);
            } else if (d <= GREEN + 0.02) {
                st.over[t] = now + 3000;
                st.heat[t] += 13;
                p.playSound(at, Sound.BLOCK_ANVIL_LAND, 0.25f, 1.7f);
                ty.world.spawnParticle(Particle.CRIT, at, 6, 0.5, 0.4, 0.5, 0.1);
                p.sendActionBar(Text.mm(Lang.t(p, "rf.mach.good")));
            } else {
                st.stars[t] = 0;
                st.heat[t] += 30;
                p.playSound(at, Sound.BLOCK_FIRE_EXTINGUISH, 0.3f, 1.2f);
                ty.world.spawnParticle(Particle.SMOKE, at, 10, 0.5, 0.4, 0.5, 0.02);
                p.sendActionBar(Text.mm(Lang.t(p, "rf.mach.miss")));
            }
        }
        if (st.heat[t] < 100) return;
        int secs = s.has("water_tower") ? 10 : 20;
        st.stopped[t] = now + secs * 1000L;
        st.over[t] = 0;
        st.heat[t] = 0;
        st.stars[t] = 0;
        st.lastHit[t] = 0;
        p.playSound(at, Sound.ENTITY_GENERIC_EXTINGUISH_FIRE, 0.9f, 0.7f);
        ty.world.spawnParticle(Particle.LARGE_SMOKE, at, 25, 0.6, 0.5, 0.6, 0.04);
        p.sendActionBar(Text.mm(Lang.t(p, "rf.mach.overheated", secs)));
    }

    /** The gold field jumps somewhere else, so a steady clicker never keeps hitting it. */
    private void newZone(State st, int t) {
        double old = st.zone[t];
        do st.zone[t] = 0.12 + ty.rnd.nextDouble() * 0.76; while (Math.abs(st.zone[t] - old) < 0.2);
    }

    // ---------------------------------------------------------------- the machine's menu

    private void menu(Player p, Tycoon.Site s, int t) {
        Tycoon.Profile o = s.owner;
        int l = levelOf(o, t);
        long price = price(o, t);
        double base = Tycoon.VALUE[t] * ty.valueMult(o);
        Menu m = Menu.paint(p, PackArt.Theme.TYCOON, 3, Lang.t(p, "rf.i.d" + t) + " " + MK[l]);
        List<String> lore = new ArrayList<>(Lang.lines(p, "rf.mach.up.lore", Tycoon.money(base * WORTH[l])));
        lore.add("");
        if (price == 0) lore.add(Lang.t(p, "rf.research.max"));
        else {
            lore.add(Lang.t(p, "rf.mach.up.next", MK[l + 1], Tycoon.money(base * WORTH[l + 1])));
            lore.add(Lang.t(p, "rf.research.price", (o.cash >= price ? "<green>" : "<red>") + Tycoon.money(price)));
        }
        ItemStack up = PackIcons.model(Items.make(Material.PAPER, price == 0 ? Lang.t(p, "rf.mach.up.max") : Lang.t(p, "rf.mach.up", MK[l + 1]), lore), "rf_dropper_" + t);
        m.label(11, "VYLEPŠIT", "UPGRADE");
        m.set(11, price > 0 && o.cash >= price ? Items.glow(up) : up, e -> upgrade(p, s, t, l, price));
        boolean on = o.stat("focus") == t + 1;
        ItemStack fo = PackIcons.model(Items.make(Material.PAPER, Lang.t(p, on ? "rf.mach.focus.on" : "rf.mach.focus"),
                Lang.lines(p, "rf.mach.focus.lore", Math.round((FOCUS - 1) * 100), Math.round((1 - REST) * 100))), "rf_prod_" + t);
        m.label(13, "ZAMĚŘIT", "FOCUS");
        m.set(13, on ? Items.glow(fo) : fo, e -> {
            if (ty.sites.get(p.getUniqueId()) != s || !s.active) return;
            // with one or two machines it would just be a free boost
            if (!on && !o.bought.contains("d2")) {
                Lang.msg(p, "rf.mach.focus.need");
                Sfx.play(p, Sfx.ERROR, 0.5f, 1f);
                return;
            }
            if (on) o.stats.remove("focus");
            else o.stats.put("focus", t + 1L);
            ty.dirty();
            Sfx.play(p, Sfx.CONFIRM, 0.6f, 1.2f);
            menu(p, s, t);
        });
        m.label(15, "ROZJET", "OVERDRIVE");
        m.set(15, PackIcons.model(Items.make(Material.PAPER, Lang.t(p, "rf.mach.how"), Lang.lines(p, "rf.mach.how.lore")), "rf_ic_turbo"), e -> {});
        m.fill(Material.GRAY_STAINED_GLASS_PANE);
        p.openInventory(m.getInventory());
        Sfx.play(p, Sfx.OPEN, 0.5f, 1.2f);
    }

    private void upgrade(Player p, Tycoon.Site s, int t, int from, long price) {
        Tycoon.Profile o = s.owner;
        // an old menu must not sell a level twice
        if (ty.sites.get(p.getUniqueId()) != s || !s.active || price == 0 || levelOf(o, t) != from) return;
        if (o.cash < price) {
            Sfx.play(p, Sfx.ERROR, 0.5f, 1f);
            Lang.msg(p, "rf.needcash", Tycoon.moneyUp(price - o.cash));
            return;
        }
        o.cash -= price;
        o.stats.put("mk" + t, from + 1L);
        o.add("machineUps", 1);
        ty.dirty();
        look(s, t);
        Location at = new Location(ty.world, s.ox() + Tycoon.dropperX(t) + 0.5, Tycoon.Y + 3.4, s.oz() + Tycoon.BELT_Z + 0.5);
        ty.world.spawnParticle(Particle.FIREWORK, at, 35, 0.7, 0.8, 0.7, 0.08);
        p.playSound(at, Sound.BLOCK_SMITHING_TABLE_USE, 1f, 1f);
        Sfx.play(p, Sfx.LEVELUP, 0.6f, 1.3f);
        Lang.msg(p, "rf.mach.up.done", Lang.t(p, "rf.i.d" + t), MK[from + 1]);
        menu(p, s, t);
    }
}
