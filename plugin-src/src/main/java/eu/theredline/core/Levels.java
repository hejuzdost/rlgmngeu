package eu.theredline.core;

import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.entity.Player;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

/**
 * Network levels: every coin earned by playing (gameCoins, before boosts) is also one XP. The level
 * shows after the name ([24]), in chat, the tab list, the sidebar and the XP bar in the lobby.
 *
 * <pre>
 * XP to go from level L to L+1:  100 + 25 * L   (level 10 ~ 2 100 XP in total, level 50 ~ 35 600)
 * reward for reaching level L:   15 + 4 * L coins, at most 200
 *                                every 5th level +250, every 10th level +750 instead
 *                                25 / 50 / 75 / 100: announced to everyone
 * </pre>
 * Every minigame pays roughly 8-12 coins (= XP) per minute played (a win pays 150-250), so level 10 takes
 * about four hours of play and level 50 a few weeks; the rewards stay well below what the games pay.
 */
public final class Levels {
    private Levels() {}

    /** From this level on the player can prestige: back to level 1 with a star, bigger level rewards and a prize. */
    public static final int PRESTIGE_AT = 100;
    /** Each prestige adds this much to the coins of every level reached (up to 5 prestiges). */
    private static final double PRESTIGE_BONUS = 0.2;
    private static final String[] STAR_COLOURS = {"<#c0c0c0>", "<gold>", "<aqua>", "<light_purple>", "<red>", "<gradient:#ff3b3b:#ffb03b>"};

    /** The prestige star in front of the level ("" before the first prestige). */
    public static String star(int prestige) {
        if (prestige <= 0) return "";
        return STAR_COLOURS[Math.min(prestige, STAR_COLOURS.length) - 1] + "✦" + (prestige > 1 ? prestige : "") + " ";
    }

    /** Level as shown everywhere: the prestige star and the level in its colour. */
    public static String label(PlayerData d) {
        return star(d.prestige) + color(d.level) + d.level;
    }

    public static long need(int level) {
        return 120 + 30L * level;
    }

    public static long reward(int level) {
        long coins = Math.min(120, 10 + 2L * level);
        if (level % 10 == 0) coins += 1000;
        else if (level % 5 == 0) coins += 300;
        return coins;
    }

    /** Colour of the level tag: grey, green, aqua, gold, purple, red as it grows. */
    public static String color(int level) {
        if (level >= 100) return "<gradient:#ff3b3b:#ffb03b>";
        if (level >= 75) return "<light_purple>";
        if (level >= 50) return "<gold>";
        if (level >= 25) return "<aqua>";
        if (level >= 10) return "<green>";
        return "<gray>";
    }

    /** "[24]" in the level's colour (empty while disguised with /name). */
    public static String tag(Player p) {
        RedlineCore pl = RedlineCore.get();
        if (pl.disguise().nicked(p)) {
            // a nick shows a made-up level like everyone else's (the real one could give them away), no prestige
            int fake = pl.disguise().fakeLevel(p);
            return "<dark_gray>[" + color(fake) + fake + "<dark_gray>]";
        }
        int lv = pl.data(p).level;
        return "<dark_gray>[" + star(pl.data(p).prestige) + color(lv) + lv + "<dark_gray>]";
    }

    /** The level as {@code viewer} sees it: the pill badge from the resource pack, or "[24]" without the pack. */
    public static String tag(Player viewer, Player target) {
        if (viewer == null || !RedlineCore.get().pack().hasPack(viewer)) return tag(target);
        RedlineCore pl = RedlineCore.get();
        if (pl.disguise().nicked(target)) return "<white>" + LevelBadge.of(pl.disguise().fakeLevel(target)) + "</white>";
        PlayerData d = pl.data(target);
        String star = star(d.prestige);
        return (star.isEmpty() ? "" : star + "<reset>") + "<white>" + LevelBadge.of(d.level) + "</white>";
    }

    public static float progress(PlayerData d) {
        return Math.max(0f, Math.min(0.999f, d.levelXp / (float) need(d.level)));
    }

    /** Adds XP and pays the rewards of every level reached. */
    public static void add(RedlineCore pl, Player p, long xp) {
        if (xp <= 0) return;
        PlayerData d = pl.data(p);
        d.levelXp += xp;
        boolean up = false;
        while (d.levelXp >= need(d.level)) {
            d.levelXp -= need(d.level);
            d.level++;
            up = true;
            levelUp(pl, p, d.level);
        }
        pl.dataStore().markDirty();
        if (up) {
            pl.names().refreshTarget(p);
            pl.lobby().refreshSidebar(p);
        }
        if (pl.lobby().isLobby(p.getWorld()) && !pl.busy(p)) bar(p, d);
    }

    private static void levelUp(RedlineCore pl, Player p, int level) {
        long coins = Math.round(reward(level) * (1 + PRESTIGE_BONUS * Math.min(5, pl.data(p).prestige)));
        pl.addCoins(p, coins, Lang.t(p, "level.reason", level));
        p.showTitle(Title.title(Text.mm(Lang.t(p, "level.up.title")), Text.mm(Lang.t(p, "level.up.sub", color(level) + level)),
                Title.Times.times(Duration.ofMillis(200), Duration.ofSeconds(3), Duration.ofMillis(700))));
        Lang.msg(p, "level.up", color(level) + level, Text.fmt(coins));
        Sfx.play(p, Sfx.LEVELUP, 1f, 1f);
        Sfx.play(p, Sfx.CRATE_RARE, 0.7f, 1.1f);
        p.getWorld().spawnParticle(Particle.TOTEM_OF_UNDYING, p.getLocation().add(0, 1, 0), 40, 0.5, 0.8, 0.5, 0.3);
        if (level % 25 == 0) for (Player o : pl.gameLobby().around(p)) if (o != p) Lang.msg(o, "level.broadcast", Disguise.shown(p), color(level) + level);
        if (level % 25 == 0) pl.boosts().give(p, Boosts.Kind.XP, 600, 1, "boost.src.level");
        else if (level % 10 == 0) pl.boosts().give(p, Boosts.Kind.XP, 60, 1, "boost.src.level");
    }

    /** The vanilla XP bar shows the network level in the lobby. */
    public static void bar(Player p, PlayerData d) {
        p.setLevel(d.level);
        p.setExp(progress(d));
    }

    /** /level: progress and the next rewards. */
    public static void menu(RedlineCore pl, Player p) {
        PlayerData d = pl.data(p);
        // a column down the middle: the level on top, the bar under it, the next levels, the buttons at the bottom
        Menu m = Menu.themed(PackArt.Theme.CRATE, 6, Lang.t(p, "level.title")).icons();
        int pct = Math.round(progress(d) * 100);
        StringBuilder bar = new StringBuilder("<green>");
        for (int i = 0; i < 20; i++) {
            if (i == pct / 5) bar.append("<dark_gray>");
            bar.append('|');
        }
        String xp = Text.fmt(d.levelXp) + " / " + Text.fmt(need(d.level));
        m.set(4, Items.glow(Items.make(Material.EXPERIENCE_BOTTLE, Lang.t(p, "level.current", label(d)),
                Lang.lines(p, "level.current.lore", Text.fmt(d.levelXp), Text.fmt(need(d.level)), pct, bar.toString()))));
        // the progress bar: seven panes, green as far as the level has got
        int filled = Math.round(progress(d) * 7);
        for (int i = 0; i < 7; i++) {
            m.set(10 + i, Items.make(i < filled ? Material.LIME_STAINED_GLASS_PANE : Material.GRAY_STAINED_GLASS_PANE,
                    Lang.t(p, "level.bar", pct), List.of("<gray>" + xp + " XP")));
        }
        // the next seven levels; every 5th and 10th stand out
        for (int i = 0; i < 7; i++) {
            int lv = d.level + 1 + i;
            Material icon = lv % 10 == 0 ? Material.GOLD_BLOCK : lv % 5 == 0 ? Material.GOLD_INGOT : Material.GOLD_NUGGET;
            List<String> lore = new ArrayList<>(Lang.lines(p, "level.next.lore", Text.fmt(reward(lv))));
            if (lv % 5 == 0) lore.add(Lang.t(p, "level.next.milestone"));
            if (lv % 25 == 0) lore.add(Lang.t(p, "level.next.announce"));
            if (i == 0) lore.add(Lang.t(p, "level.next.left", Text.fmt(Math.max(0, need(d.level) - d.levelXp))));
            org.bukkit.inventory.ItemStack it = Items.make(icon, Lang.t(p, "level.next", color(lv) + lv), lore);
            if (lv % 5 == 0) Items.glow(it);
            m.set(28 + i, it);
        }
        m.set(47, Items.make(Material.BOOK, Lang.t(p, "level.how"), Lang.lines(p, "level.how.lore")));
        m.set(49, Items.make(Material.BEACON, Lang.t(p, "boost.open"), Lang.lines(p, "boost.open.lore", "x" + String.valueOf(pl.multiplier(p)).replace(".0", "").replace('.', ','))),
                e -> pl.boosts().menu(p));
        // prestige: from level 100, back to 1 with a star
        boolean can = d.level >= PRESTIGE_AT;
        org.bukkit.inventory.ItemStack pr = Items.make(can ? Material.NETHER_STAR : Material.GRAY_DYE, Lang.t(p, "level.prestige.name"),
                Lang.lines(p, can ? "level.prestige.ready" : "level.prestige.lore", PRESTIGE_AT, star(d.prestige + 1) + "<white>", Math.round(PRESTIGE_BONUS * 100 * Math.min(5, d.prestige + 1)), Text.fmt(prestigeCoins(d.prestige + 1))));
        if (can) Items.glow(pr);
        m.set(51, pr, e -> {
            if (d.level < PRESTIGE_AT) {
                Lang.msg(p, "level.prestige.notyet", PRESTIGE_AT);
                return;
            }
            confirmPrestige(pl, p);
        });
        m.fill(Material.PURPLE_STAINED_GLASS_PANE);
        p.openInventory(m.getInventory());
    }

    private static long prestigeCoins(int prestige) {
        return 5000L * Math.min(prestige, 5);
    }

    private static void confirmPrestige(RedlineCore pl, Player p) {
        Menu m = Menu.themed(PackArt.Theme.CRATE, 3, Lang.t(p, "level.prestige.confirm")).icons();
        m.set(11, Items.make(Material.LIME_CONCRETE, Lang.t(p, "admin.confirm.yes")), e -> {
            p.closeInventory();
            prestige(pl, p);
        });
        m.set(15, Items.make(Material.RED_CONCRETE, Lang.t(p, "admin.confirm.no")), e -> menu(pl, p));
        m.fill(Material.PURPLE_STAINED_GLASS_PANE);
        p.openInventory(m.getInventory());
    }

    /** Back to level 1 with one more star, a coin prize and a 24 h boost. */
    public static void prestige(RedlineCore pl, Player p) {
        PlayerData d = pl.data(p);
        if (d.level < PRESTIGE_AT) return;
        d.prestige++;
        d.level = 1;
        d.levelXp = 0;
        pl.dataStore().markDirty();
        long coins = prestigeCoins(d.prestige);
        pl.addCoins(p, coins, Lang.t(p, "level.prestige.reason"));
        pl.boosts().give(p, Boosts.Kind.XP, 1440, 1, "boost.src.prestige");
        p.showTitle(Title.title(Text.mm(Lang.t(p, "level.prestige.title")), Text.mm(Lang.t(p, "level.prestige.sub", star(d.prestige))),
                Title.Times.times(Duration.ofMillis(300), Duration.ofSeconds(4), Duration.ofMillis(800))));
        Sfx.play(p, Sfx.CASINO_FANFARE);
        p.getWorld().spawnParticle(Particle.TOTEM_OF_UNDYING, p.getLocation().add(0, 1, 0), 120, 0.6, 1, 0.6, 0.5);
        for (Player o : pl.gameLobby().around(p)) Lang.msg(o, "level.prestige.broadcast", Disguise.shown(p), star(d.prestige));
        pl.names().refreshTarget(p);
        pl.lobby().refreshSidebar(p);
        if (pl.lobby().isLobby(p.getWorld()) && !pl.busy(p)) bar(p, d);
    }
}
