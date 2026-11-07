package eu.theredline.core;

import net.kyori.adventure.title.Title;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.entity.Player;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

/**
 * Bublina grows with her player: experience for the energy she spends working, for the time together, for talking and
 * for the story. A level brings more energy, faster work and fewer mistakes, and now and then something new she can
 * make. The best of it stays slow on purpose, so that she never replaces playing the game.
 */
final class BubbleLevels {
    static final int MAX = 30;
    /** At these levels she learns something the player is told about ("bub.level.unlock.N"). */
    private static final List<Integer> MILESTONES = List.of(3, 5, 6, 8, 10, 12, 15, 20, 25, 30);

    private final RedlineCore plugin;
    private final Bubble bubble;

    BubbleLevels(RedlineCore plugin, Bubble bubble) {
        this.plugin = plugin;
        this.bubble = bubble;
    }

    static int level(PlayerData d) {
        return Math.max(1, Math.min(MAX, d.bubbleLevel));
    }

    /** Experience from this level to the next. */
    static long need(int level) {
        return 40L + 2L * level * level;
    }

    static int maxEnergy(int level) {
        return 100 + (level - 1) * 5;
    }

    /** How long a job takes against the start: down to half at level 26. */
    static double workFactor(int level) {
        return Math.max(0.5, 1 - 0.02 * (level - 1));
    }

    /** How much of her clumsiness is left: from all of it down to 30 %. */
    static double clumsy(int level) {
        return 1 - 0.7 * (level - 1) / (MAX - 1);
    }

    /** How far she feels ores. Scanning is heavy work for the server, so it stays modest. */
    static int oreRadius(int level) {
        return Math.min(24, 16 + level / 3);
    }

    void gain(Player p, Bubble.Buddy b, long xp) {
        PlayerData d = plugin.data(p);
        if (d.bubbleLevel < 1) d.bubbleLevel = 1;
        if (xp <= 0 || d.bubbleLevel >= MAX) return;
        d.bubbleXp += xp;
        boolean up = false;
        while (d.bubbleLevel < MAX && d.bubbleXp >= need(d.bubbleLevel)) {
            d.bubbleXp -= need(d.bubbleLevel);
            d.bubbleLevel++;
            up = true;
        }
        if (d.bubbleLevel >= MAX) d.bubbleXp = 0;
        plugin.dataStore().markDirty();
        if (up) levelUp(p, b, d.bubbleLevel);
    }

    private void levelUp(Player p, Bubble.Buddy b, int level) {
        p.showTitle(Title.title(Text.mm(Lang.t(p, "bub.level.title", level)), Text.mm(Lang.t(p, "bub.level.sub", bubble.nameOf(p))),
                Title.Times.times(Duration.ofMillis(200), Duration.ofSeconds(3), Duration.ofMillis(500))));
        p.playSound(p.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 0.8f, 1.3f);
        if (b.pos != null) b.pos.getWorld().spawnParticle(Particle.TOTEM_OF_UNDYING, b.pos.clone().add(0, 0.5, 0), 40, 0.3, 0.4, 0.3, 0.2);
        Lang.msg(p, "bub.level.more", level, maxEnergy(level), bubble.nameOf(p));
        if (MILESTONES.contains(level)) Lang.msg(p, "bub.level.unlock." + level);
        bubble.celebrate(p, b);
    }

    /** The level's menu icon: where she is and what comes next. */
    org.bukkit.inventory.ItemStack icon(Player p) {
        PlayerData d = plugin.data(p);
        int level = level(d);
        List<String> lore = new ArrayList<>();
        if (level >= MAX) lore.addAll(Lang.lines(p, "bub.menu.level.max"));
        else lore.addAll(Lang.lines(p, "bub.menu.level.lore", d.bubbleXp, need(level), bar(d.bubbleXp, need(level))));
        lore.addAll(Lang.lines(p, "bub.menu.level.stats", maxEnergy(level), Math.round(100 * (1 - workFactor(level))), d.bubbleMinutes / 60));
        for (int m : MILESTONES) {
            if (m <= level) continue;
            lore.add("");
            lore.add(Lang.t(p, "bub.menu.level.next", m, Lang.t(p, "bub.level.unlock." + m)));
            break;
        }
        return Items.make(Material.EXPERIENCE_BOTTLE, Lang.t(p, "bub.menu.level.name", level), lore);
    }

    private static String bar(long have, long need) {
        int full = (int) Math.min(20, have * 20 / Math.max(1, need));
        return "<light_purple>" + "|".repeat(full) + "<dark_gray>" + "|".repeat(20 - full);
    }
}
