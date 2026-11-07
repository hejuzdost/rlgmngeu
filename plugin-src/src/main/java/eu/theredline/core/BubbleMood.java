package eu.theredline.core;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.entity.Player;

import java.util.List;
import java.util.Locale;
import java.util.concurrent.ThreadLocalRandom;

/**
 * How she feels about her player. Care lifts it: feeding, a kind word, finished work, a pat. Being ignored, hungry or
 * insulted brings it down, and so do days without a visit. Sulking she works slower and now and then won't do a job,
 * but she never refuses to stop, to come or to eat: a bad mood is flavour, not a way to lock anybody out of the game.
 */
final class BubbleMood {
    enum Stage {
        SULKY(0, 1.3), GRUMPY(25, 1.1), CONTENT(50, 1.0), HAPPY(80, 0.9);

        final int from;
        final double work;

        Stage(int from, double work) {
            this.from = from;
            this.work = work;
        }

        String id() {
            return name().toLowerCase(Locale.ROOT);
        }
    }

    private static final int MAX = 100, NEGLECT_FLOOR = 10;
    private static final double REFUSE_CHANCE = 0.25;
    private static final long IGNORED_MS = 15 * 60_000, IGNORED_AGAIN_MS = 5 * 60_000, HUNGRY_MS = 5 * 60_000,
            PET_MS = 60_000, TALK_MS = 2 * 60_000, WORDS_MS = 30_000, DAY_MS = 24 * 3600_000L;

    private final RedlineCore plugin;
    private final Bubble bubble;

    BubbleMood(RedlineCore plugin, Bubble bubble) {
        this.plugin = plugin;
        this.bubble = bubble;
    }

    int value(Player p) {
        return Math.max(0, Math.min(MAX, plugin.data(p).bubbleMood));
    }

    Stage stage(Player p) {
        int v = value(p);
        Stage now = Stage.SULKY;
        for (Stage s : Stage.values()) if (v >= s.from) now = s;
        return now;
    }

    /** The mood changes, and she says so when it crosses into another stage. */
    void change(Player p, Bubble.Buddy b, int by) {
        Stage before = stage(p);
        PlayerData d = plugin.data(p);
        d.bubbleMood = Math.max(0, Math.min(MAX, value(p) + by));
        plugin.dataStore().markDirty();
        Stage after = stage(p);
        if (after != before) bubble.sayLine(p, b, "bub.mood.to." + after.id());
    }

    /** Somebody took care of her. */
    void cared(Player p, Bubble.Buddy b, int by) {
        b.lastCared = System.currentTimeMillis();
        change(p, b, by);
    }

    /** Every few seconds: time passing with nobody paying attention, and an empty stomach. */
    void check(Player p, Bubble.Buddy b, boolean hungry) {
        long now = System.currentTimeMillis();
        if (b.lastCared == 0) b.lastCared = now;
        if (now - b.lastCared >= IGNORED_MS) {
            b.lastCared = now - IGNORED_MS + IGNORED_AGAIN_MS;
            if (value(p) > NEGLECT_FLOOR) change(p, b, -1);
        }
        if (hungry && now >= b.nextHungerMood) {
            b.nextHungerMood = now + HUNGRY_MS;
            if (value(p) > NEGLECT_FLOOR) change(p, b, -1);
        }
    }

    /** A word with her now and then helps. Writing a lot doesn't help more, in mood or in experience. */
    void talked(Player p, Bubble.Buddy b) {
        long now = System.currentTimeMillis();
        if (now < b.nextTalkMood) return;
        b.nextTalkMood = now + TALK_MS;
        cared(p, b, 1);
        bubble.levels().gain(p, b, 2);
    }

    void kindWords(Player p, Bubble.Buddy b) {
        long now = System.currentTimeMillis();
        if (now < b.nextWords) return;
        b.nextWords = now + WORDS_MS;
        cared(p, b, 4);
    }

    void insulted(Player p, Bubble.Buddy b) {
        long now = System.currentTimeMillis();
        if (now < b.nextWords) return;
        b.nextWords = now + WORDS_MS;
        change(p, b, -6);
    }

    /** The menu's pat. Hearts for everyone to see. */
    void pet(Player p, Bubble.Buddy b) {
        long now = System.currentTimeMillis();
        if (now < b.nextPet) {
            bubble.sayLine(p, b, "bub.mood.petwait");
            return;
        }
        b.nextPet = now + PET_MS;
        Location at = b.stowed || b.pos == null ? p.getLocation().add(0, 1, 0) : b.pos.clone().add(0, 0.6, 0);
        at.getWorld().spawnParticle(Particle.HEART, at, 6, 0.3, 0.25, 0.3, 0);
        at.getWorld().playSound(at, Sound.ENTITY_CAT_PURR, 0.9f, 1.3f);
        cared(p, b, 3);
        bubble.sayLine(p, b, "bub.mood.pet");
        bubble.celebrate(p, b);
    }

    /** Coming back: how many whole days she waited, the mood already lowered for them. */
    int welcome(Player p) {
        PlayerData d = plugin.data(p);
        long seen = d.bubbleSeen, now = System.currentTimeMillis();
        d.bubbleSeen = now;
        plugin.dataStore().markDirty();
        int days = seen <= 0 ? 0 : (int) ((now - seen) / DAY_MS);
        if (days > 0) d.bubbleMood = Math.max(NEGLECT_FLOOR, value(p) - Math.min(30, days * 5));
        return days;
    }

    double workFactor(Player p) {
        return stage(p).work;
    }

    boolean refuses(Player p) {
        return stage(p) == Stage.SULKY && ThreadLocalRandom.current().nextDouble() < REFUSE_CHANCE;
    }

    /** Happy, she regains energy a bit faster: steps for one point (a step is a tenth of a second). */
    int regenSteps(Player p) {
        return stage(p) == Stage.HAPPY ? 200 : 300;
    }

    String sidebar(Player p) {
        return Lang.t(p, "bub.sb.mood", Lang.t(p, "bub.mood." + stage(p).id()));
    }

    String forAi(Player p) {
        Stage s = stage(p);
        return "your mood towards the player: " + s.id() + " (" + value(p) + "/100), let it colour your tone, but stay useful and never be cruel";
    }

    org.bukkit.inventory.ItemStack icon(Player p) {
        Stage s = stage(p);
        Material icon = switch (s) {
            case SULKY -> Material.WITHER_ROSE;
            case GRUMPY -> Material.DEAD_BUSH;
            case CONTENT -> Material.DANDELION;
            case HAPPY -> Material.POPPY;
        };
        int v = value(p), full = v / 5;
        String bar = "<light_purple>" + "|".repeat(full) + "<dark_gray>" + "|".repeat(20 - full);
        List<String> lore = Lang.lines(p, "bub.menu.mood.lore", Lang.t(p, "bub.mood." + s.id()), v, bar);
        return Items.make(icon, Lang.t(p, "bub.menu.mood.name"), lore);
    }
}
