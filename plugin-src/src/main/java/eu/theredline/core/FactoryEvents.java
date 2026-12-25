package eu.theredline.core;

import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Interaction;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.util.Transformation;
import org.joml.AxisAngle4f;
import org.joml.Vector3f;

import java.time.Duration;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Redline Factory's random events, so a session is never just waiting:
 * <ul>
 *   <li>Golden rush (the whole district, 60 s): every product is golden and worth x3.</li>
 *   <li>Meteor (the whole district): it crashes onto the plaza; everyone who hits it gets 2 minutes of income, the first 4.</li>
 *   <li>Power cut (your factory, with a power plant): the droppers stop until you hit the generator 8 times.</li>
 *   <li>Jammed belt (your factory): the products pile up until you clear the jam (3 hits).</li>
 *   <li>Rush order (your factory): deliver N of one product in 90 s for a big bonus.</li>
 * </ul>
 * Your own events come every 7-13 active minutes (research and perks: more often), the district's every 12-20.
 */
final class FactoryEvents {
    private final Tycoon ty;
    private final Map<Integer, Long> goldenUntil = new HashMap<>(), nextGlobal = new HashMap<>();
    private final Map<Integer, Meteor> meteors = new HashMap<>();
    private final Map<Lang.Language, BossBar> goldenBars = new EnumMap<>(Lang.Language.class);

    private static final class Meteor {
        ItemDisplay rock;
        Interaction hit;
        TextDisplay label;
        Location at;
        long until;
        boolean landed;
        final Set<UUID> mined = new HashSet<>();
    }

    FactoryEvents(Tycoon ty) {
        this.ty = ty;
        for (Lang.Language l : Lang.Language.values())
            goldenBars.put(l, BossBar.bossBar(Component.empty(), 1f, BossBar.Color.YELLOW, BossBar.Overlay.NOTCHED_10));
    }

    void start() {}

    /** When the next event of a factory comes (ms from now). */
    long delay(Tycoon.Profile o) {
        double f = 1 + 0.15 * o.level("luck") + 0.25 * o.perk("lucky");
        return (long) ((5 + Math.random() * 4) * 60_000 / f);
    }

    boolean golden(int district) {
        return goldenUntil.getOrDefault(district, 0L) > System.currentTimeMillis();
    }

    // ---------------------------------------------------------------- per factory

    void second(Tycoon.Site s, Player p) {
        long now = System.currentTimeMillis();
        boolean afk = now - s.lastMove > Tycoon.AFK_MS;
        boolean busy = s.outage || s.jamX > 0 || s.rushTier >= 0;
        if (!busy && !afk && now >= s.nextEvent && s.nextEvent > 0) {
            List<String> can = new ArrayList<>();
            if (s.has("power1")) can.add("outage");
            if (s.has("d1")) can.add("jam");
            if (s.has("d2")) can.add("rush");
            s.nextEvent = now + delay(s.owner);
            if (!can.isEmpty()) switch (can.get(ty.rnd.nextInt(can.size()))) {
                case "outage" -> outage(s, p);
                case "jam" -> jam(s, p);
                default -> rush(s, p);
            }
        }
        if (s.outage && ty.tickNo % 40 < 20) {
            if ((ty.tickNo / 20) % 3 == 0) Sfx.play(p, Sfx.F_ALARM, 0.6f, 0.9f);
            for (int x = 10; x <= 86; x += 8)
                ty.world.spawnParticle(Particle.DUST, s.ox() + x + 0.5, Tycoon.Y + 8, s.oz() + Tycoon.BELT_Z + 0.5, 4, 0.4, 0.2, 0.4, 0, new Particle.DustOptions(org.bukkit.Color.RED, 1.4f));
        }
        if (s.jamX > 0) {
            ty.world.spawnParticle(Particle.SMOKE, s.ox() + s.jamX, Tycoon.Y + 2.6, s.oz() + Tycoon.BELT_Z + 0.5, 3, 0.15, 0.1, 0.15, 0.01);
            if (now > s.jamUntil) {
                clearJam(s);
                Lang.msg(p, "rf.ev.jam.auto");
            }
        }
        if (s.rushTier >= 0) {
            long left = (s.rushUntil - now) / 1000;
            if (s.rushBar != null) {
                s.rushBar.name(Text.mm(Lang.t(p, "rf.ev.rush.bar", s.rushCount, s.rushGoal, Lang.t(p, "rf.p." + Tycoon.PRODUCTS[s.rushTier]), Math.max(0, left))));
                s.rushBar.progress(Math.min(1f, s.rushCount / (float) s.rushGoal));
            }
            if (left <= 0) {
                Lang.msg(p, "rf.ev.rush.failed");
                p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_BASS, 1f, 0.6f);
                endRush(s, p);
            }
        }
    }

    private void announce(Player p, String key, Object... args) {
        p.showTitle(Title.title(Text.mm(Lang.t(p, key + ".title")), Text.mm(Lang.t(p, key + ".sub", args)),
                Title.Times.times(Duration.ofMillis(150), Duration.ofMillis(2500), Duration.ofMillis(400))));
        Lang.msg(p, key + ".chat", args);
    }

    private void outage(Tycoon.Site s, Player p) {
        s.outage = true;
        s.outageClicks = 0;
        s.fix = ty.hitbox(s, 48.5, Tycoon.Y + 1, 20.0, 5.2f, 3.2f, "rf_fix");
        s.fixLabel = ty.label(s, 48.5, Tycoon.Y + 4.6, 20.5, Lang.t(p, "rf.ev.outage.label", 0, 8), 1.2f);
        announce(p, "rf.ev.outage");
        p.playSound(p.getLocation(), Sound.BLOCK_BEACON_DEACTIVATE, 1f, 0.6f);
    }

    private void jam(Tycoon.Site s, Player p) {
        s.jamX = Tycoon.dropperX(0) + 2 + ty.rnd.nextInt(Tycoon.dropperX(9) - Tycoon.dropperX(0) - 2) + 0.5;
        s.jamClicks = 0;
        s.jamUntil = System.currentTimeMillis() + 90_000;
        s.fix = ty.hitbox(s, s.jamX, Tycoon.Y + 2, Tycoon.BELT_Z + 0.5, 1.6f, 1.4f, "rf_jam");
        s.fixLabel = ty.label(s, s.jamX, Tycoon.Y + 3.8, Tycoon.BELT_Z + 0.5, Lang.t(p, "rf.ev.jam.label", 0, 3), 1f);
        announce(p, "rf.ev.jam");
        p.playSound(p.getLocation(), Sound.ENTITY_IRON_GOLEM_HURT, 0.8f, 0.6f);
    }

    private void rush(Tycoon.Site s, Player p) {
        int best = -1;
        for (int t = 0; t < Tycoon.TIERS; t++) if (s.has("d" + t)) best = t;
        if (best < 0) return;
        // the best dropper or one below it, so the goal can be reached
        s.rushTier = Math.max(0, best - ty.rnd.nextInt(2));
        double perSec = 20.0 / ty.interval(s.owner);
        s.rushGoal = Math.max(10, (int) Math.round(perSec * 70));
        s.rushCount = 0;
        s.rushUntil = System.currentTimeMillis() + 90_000;
        s.rushBar = BossBar.bossBar(Component.empty(), 0f, BossBar.Color.BLUE, BossBar.Overlay.PROGRESS);
        p.showBossBar(s.rushBar);
        announce(p, "rf.ev.rush", s.rushGoal, Lang.t(p, "rf.p." + Tycoon.PRODUCTS[s.rushTier]));
        p.playSound(p.getLocation(), Sound.BLOCK_BELL_USE, 1f, 1.2f);
    }

    /** A product reached the collector (rush orders count it). */
    void delivered(Tycoon.Site s, Tycoon.Product pr) {
        if (s.rushTier < 0 || pr.tier != s.rushTier) return;
        s.rushCount++;
        if (s.rushCount < s.rushGoal) return;
        Player p = Bukkit.getPlayer(s.owner.id);
        if (p == null) return;
        double reward = Tycoon.VALUE[s.rushTier] * ty.valueMult(s.owner) * ty.upgMult(s.owner) * s.rushGoal * 3;
        s.owner.cash += reward;
        ty.earn(s.owner, reward);
        s.owner.add("rush", 1);
        done(s, p, "rf.ev.rush.done", Tycoon.money(reward));
        endRush(s, p);
    }

    private void endRush(Tycoon.Site s, Player p) {
        s.rushTier = -1;
        if (s.rushBar != null && p != null) p.hideBossBar(s.rushBar);
        s.rushBar = null;
    }

    private void clearJam(Tycoon.Site s) {
        s.jamX = -1;
        removeFix(s);
    }

    private void removeFix(Tycoon.Site s) {
        if (s.fix != null) s.fix.remove();
        if (s.fixLabel != null) s.fixLabel.remove();
        s.fix = null;
        s.fixLabel = null;
    }

    /** An event of your own factory done: the reward message, sounds, quest and stats. */
    private void done(Tycoon.Site s, Player p, String key, String reward) {
        s.owner.add("events", 1);
        ty.menus.progress(s.owner, "events", 1);
        ty.dirty();
        p.showTitle(Title.title(Text.mm(Lang.t(p, "rf.ev.done.title")), Text.mm(Lang.t(p, key, reward)),
                Title.Times.times(Duration.ofMillis(100), Duration.ofSeconds(2), Duration.ofMillis(400))));
        Sfx.play(p, Sfx.ACHIEVEMENT, 0.7f, 1.4f);
        ty.menus.checkAchievements(p, s.owner);
    }

    void endAll(Tycoon.Site s) {
        Player p = Bukkit.getPlayer(s.owner.id);
        s.outage = false;
        s.jamX = -1;
        removeFix(s);
        endRush(s, p);
    }

    void hideBars(Player p) {
        goldenBars.values().forEach(p::hideBossBar);
    }

    String line(Tycoon.Site s, Player p) {
        if (golden(s.district)) return Lang.t(p, "rf.sb.ev.golden");
        if (s.outage) return Lang.t(p, "rf.sb.ev.outage");
        if (s.jamX > 0) return Lang.t(p, "rf.sb.ev.jam");
        if (s.rushTier >= 0) return Lang.t(p, "rf.sb.ev.rush", s.rushCount, s.rushGoal);
        return null;
    }

    // ---------------------------------------------------------------- clicks

    void clicked(Player p, Entity en) {
        Set<String> tags = en.getScoreboardTags();
        Tycoon.Site s = ty.sites.get(p.getUniqueId());
        if (tags.contains("rf_meteor")) {
            for (Map.Entry<Integer, Meteor> e : meteors.entrySet()) if (e.getValue().hit != null && e.getValue().hit.getUniqueId().equals(en.getUniqueId())) mine(p, e.getKey(), e.getValue());
            return;
        }
        if (s == null || !tags.contains(s.tag())) return;
        if (tags.contains("rf_fix") && s.outage) {
            s.outageClicks++;
            ty.world.spawnParticle(Particle.ELECTRIC_SPARK, en.getLocation().add(0, 1.5, 0), 12, 0.6, 0.6, 0.6, 0.1);
            p.playSound(en.getLocation(), Sound.BLOCK_ANVIL_LAND, 0.4f, 1.4f + s.outageClicks * 0.05f);
            if (s.fixLabel != null) s.fixLabel.text(Text.mm(Lang.t(p, "rf.ev.outage.label", s.outageClicks, 8)));
            if (s.outageClicks >= 8) {
                s.outage = false;
                removeFix(s);
                s.owner.add("outages", 1);
                double reward = ty.income(s.owner) * 45;
                s.owner.cash += reward;
                ty.earn(s.owner, reward);
                p.playSound(p.getLocation(), Sound.BLOCK_BEACON_ACTIVATE, 1f, 1.2f);
                done(s, p, "rf.ev.outage.done", Tycoon.money(reward));
            }
        } else if (tags.contains("rf_jam") && s.jamX > 0) {
            s.jamClicks++;
            ty.world.spawnParticle(Particle.CRIT, en.getLocation().add(0, 0.6, 0), 10, 0.3, 0.3, 0.3, 0.1);
            p.playSound(en.getLocation(), Sound.ENTITY_ZOMBIE_ATTACK_IRON_DOOR, 0.4f, 1.3f);
            if (s.fixLabel != null) s.fixLabel.text(Text.mm(Lang.t(p, "rf.ev.jam.label", s.jamClicks, 3)));
            if (s.jamClicks >= 3) {
                clearJam(s);
                double reward = ty.income(s.owner) * 20;
                s.owner.cash += reward;
                ty.earn(s.owner, reward);
                done(s, p, "rf.ev.jam.done", Tycoon.money(reward));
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
                else if (r < 0.8) city(d, boomUntil, "rf.ev.boom");
                else city(d, strikeUntil, "rf.ev.strike");
            }
            Meteor m = meteors.get(d);
            if (m != null && (now > m.until)) {
                if (m.rock != null) m.rock.remove();
                if (m.hit != null) m.hit.remove();
                if (m.label != null) m.label.remove();
                meteors.remove(d);
            } else if (m != null && m.landed) {
                ty.world.spawnParticle(Particle.LAVA, m.at.clone().add(0, 1, 0), 1, 0.6, 0.3, 0.6, 0);
                // a column of smoke over it, seen from the whole plaza
                for (int y = 3; y <= 24; y += 3) ty.world.spawnParticle(Particle.CAMPFIRE_COSY_SMOKE, m.at.clone().add(0, y, 0), 1, 0.2, 0.5, 0.2, 0.01);
            }
        }
        // the bar of the district's event (golden rush, stock boom, transport strike)
        for (Player p : ty.world.getPlayers()) {
            BossBar bar = goldenBars.get(Lang.of(p));
            int d = Tycoon.districtOf(p.getLocation());
            String key = golden(d) ? "rf.ev.golden.bar" : boom(d) ? "rf.ev.boom.bar" : strike(d) ? "rf.ev.strike.bar" : null;
            if (key == null) {
                p.hideBossBar(bar);
                continue;
            }
            Map<Integer, Long> m = golden(d) ? goldenUntil : boom(d) ? boomUntil : strikeUntil;
            long left = (m.get(d) - now) / 1000;
            bar.name(Text.mm(Lang.t(p, key, left)));
            bar.progress(Math.max(0f, Math.min(1f, left / (golden(d) ? 60f : 120f))));
            p.showBossBar(bar);
        }
    }

    private final Map<Integer, Long> boomUntil = new HashMap<>(), strikeUntil = new HashMap<>();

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
            p.showTitle(Title.title(Text.mm(Lang.t(p, key + ".title")), Text.mm(Lang.t(p, key + ".sub")),
                    Title.Times.times(Duration.ofMillis(150), Duration.ofMillis(2500), Duration.ofMillis(400))));
            p.playSound(p.getLocation(), Sound.BLOCK_BELL_USE, 1f, key.endsWith("boom") ? 1.4f : 0.7f);
        }
    }

    /** A storm knocked the power out (if the factory has a plant and nothing else is going on). */
    void forceOutage(Tycoon.Site s) {
        Player p = Bukkit.getPlayer(s.owner.id);
        if (p == null || !s.has("power1") || s.outage || s.jamX > 0 || s.rushTier >= 0) return;
        outage(s, p);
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
            p.showTitle(Title.title(Text.mm(Lang.t(p, "rf.ev.golden.title")), Text.mm(Lang.t(p, "rf.ev.golden.sub")),
                    Title.Times.times(Duration.ofMillis(150), Duration.ofMillis(2500), Duration.ofMillis(400))));
            Sfx.play(p, Sfx.CASINO_FANFARE);
        }
    }

    private void meteor(int d) {
        Meteor m = new Meteor();
        m.at = landing(d);
        m.until = System.currentTimeMillis() + 120_000;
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
            p.showTitle(Title.title(Text.mm(Lang.t(p, "rf.ev.meteor.title")), Text.mm(Lang.t(p, "rf.ev.meteor.sub")),
                    Title.Times.times(Duration.ofMillis(150), Duration.ofMillis(2500), Duration.ofMillis(400))));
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
            if (!m.rock.isValid()) return;
            m.landed = true;
            ty.world.spawnParticle(Particle.EXPLOSION_EMITTER, m.at, 2, 1, 0.5, 1, 0);
            ty.world.spawnParticle(Particle.LAVA, m.at, 30, 2, 0.5, 2, 0);
            ty.world.playSound(m.at, Sound.ENTITY_GENERIC_EXPLODE, 3f, 0.7f);
            ty.world.playSound(m.at, Sound.BLOCK_ANVIL_LAND, 2f, 0.5f);
            m.hit = ty.world.spawn(m.at.clone().add(0, 0, 0), Interaction.class, e -> {
                e.setInteractionWidth(3.2f);
                e.setInteractionHeight(3f);
                e.setResponsive(true);
                e.setPersistent(false);
                e.addScoreboardTag(Tycoon.TAG);
                e.addScoreboardTag("rf_meteor");
            });
            for (Player p : playersIn(d)) Lang.msg(p, "rf.ev.meteor.where", m.at.getBlockX() - d * Tycoon.DISTRICT, m.at.getBlockZ());
            m.label = ty.sign(m.at.clone().add(0, 4.2, 0), 1.4f, Lang.t(Lang.Language.CS, "rf.ev.meteor.label") + "\n<gray>" + Lang.t(Lang.Language.EN, "rf.ev.meteor.label"), 0, null);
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

    private void mine(Player p, int d, Meteor m) {
        if (!m.landed) return;
        if (!m.mined.add(p.getUniqueId())) {
            p.sendActionBar(Text.mm(Lang.t(p, "rf.ev.meteor.already")));
            return;
        }
        Tycoon.Profile o = ty.profile(p.getUniqueId());
        boolean first = m.mined.size() == 1;
        double reward = Math.max(250, ty.income(o) * 120) * (first ? 2 : 1);
        o.cash += reward;
        ty.earn(o, reward);
        o.add("meteors", 1);
        o.add("events", 1);
        ty.menus.progress(o, "events", 1);
        ty.dirty();
        ty.world.spawnParticle(Particle.LAVA, m.at.clone().add(0, 1, 0), 15, 1, 0.5, 1, 0);
        p.playSound(p.getLocation(), Sound.BLOCK_ANCIENT_DEBRIS_BREAK, 1f, 0.8f);
        Sfx.play(p, Sfx.COIN, 1f, 1.2f);
        Lang.msg(p, first ? "rf.ev.meteor.first" : "rf.ev.meteor.got", Tycoon.money(reward));
        if (first) for (Player o2 : playersIn(d)) if (o2 != p) Lang.msg(o2, "rf.ev.meteor.firstother", Disguise.shown(p));
        ty.menus.checkAchievements(p, o);
    }
}
