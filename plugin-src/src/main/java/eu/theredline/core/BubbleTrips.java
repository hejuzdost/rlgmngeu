package eu.theredline.core;

import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Expeditions: she goes off on her own for a while (the time runs even with the player offline) and comes back with a bag
 * of small finds, coins, experience and a short story of what happened. Nothing that could replace playing: mostly basics,
 * with a rare ingot and very rarely a diamond at a higher level.
 */
final class BubbleTrips {
    private record Trip(int minutes, int energy, Material icon, int slot) {}
    private record Loot(Material material, int min, int max) {}

    private static final List<Trip> TRIPS = List.of(
            new Trip(10, 20, Material.LEATHER_BOOTS, 11), new Trip(30, 40, Material.COMPASS, 13), new Trip(60, 60, Material.FILLED_MAP, 15));
    private static final List<Loot> COMMON = List.of(new Loot(Material.COAL, 1, 4), new Loot(Material.BREAD, 1, 3), new Loot(Material.WHEAT_SEEDS, 2, 5),
            new Loot(Material.APPLE, 1, 2), new Loot(Material.ARROW, 2, 6), new Loot(Material.IRON_NUGGET, 2, 6), new Loot(Material.GOLD_NUGGET, 1, 4),
            new Loot(Material.EXPERIENCE_BOTTLE, 1, 2));
    private static final int DIAMOND_LEVEL = 10, TALES = 6;

    private final RedlineCore plugin;
    private final Bubble bubble;

    BubbleTrips(RedlineCore plugin, Bubble bubble) {
        this.plugin = plugin;
        this.bubble = bubble;
    }

    boolean away(Player p) {
        return plugin.data(p).bubbleTripEnd > 0;
    }

    /** Whole minutes she'll still be gone, at least one. */
    int minutesLeft(Player p) {
        return (int) Math.max(1, (plugin.data(p).bubbleTripEnd - System.currentTimeMillis() + 59_999) / 60_000);
    }

    /** True while she is gone. When the time is up, this is where she comes back. */
    boolean check(Player p, Bubble.Buddy b) {
        PlayerData d = plugin.data(p);
        if (d.bubbleTripEnd <= 0) return false;
        if (System.currentTimeMillis() < d.bubbleTripEnd) return true;
        back(p, b, d);
        return false;
    }

    private void go(Player p, Bubble.Buddy b, Trip t) {
        p.closeInventory();
        if (away(p)) return;
        if (b.energy < t.energy()) {
            bubble.sayLine(p, b, "bub.trip.tired", t.energy());
            return;
        }
        if (b.task != null || b.searching || b.thinking) {
            bubble.sayLine(p, b, "bub.l.busy");
            return;
        }
        bubble.setEnergy(p, b, b.energy - t.energy());
        // her last words before she goes
        bubble.sayLine(p, b, "bub.trip.go", t.minutes());
        PlayerData d = plugin.data(p);
        d.bubbleTripEnd = System.currentTimeMillis() + t.minutes() * 60_000L;
        d.bubbleTripLen = t.minutes();
        plugin.dataStore().markDirty();
        bubble.depart(p, b);
    }

    private void recall(Player p, Bubble.Buddy b) {
        p.closeInventory();
        PlayerData d = plugin.data(p);
        d.bubbleTripEnd = 0;
        d.bubbleTripLen = 0;
        plugin.dataStore().markDirty();
        bubble.sayLine(p, b, "bub.trip.recalled");
    }

    private void back(Player p, Bubble.Buddy b, PlayerData d) {
        int minutes = Math.max(10, d.bubbleTripLen), level = BubbleLevels.level(d);
        d.bubbleTripEnd = 0;
        d.bubbleTripLen = 0;
        plugin.dataStore().markDirty();

        Map<Material, Integer> bag = roll(minutes, level);
        List<ItemStack> items = new ArrayList<>();
        List<String> words = new ArrayList<>();
        List<String> forAi = new ArrayList<>();
        bag.forEach((m, n) -> {
            items.add(new ItemStack(m, n));
            words.add(n + "x " + Lang.t(p, "bub.trip.item." + m.name().toLowerCase(Locale.ROOT)));
            forAi.add(n + " " + m.name().toLowerCase(Locale.ROOT).replace('_', ' '));
        });
        bubble.give(p, items);
        long coins = minutes * 2L + level * 2L;
        int xp = minutes * 3;
        plugin.gameCoins(p, coins, Lang.t(p, "bub.trip.reason"));
        p.playSound(p.getLocation(), Sound.ENTITY_CHICKEN_EGG, 0.8f, 1.1f);
        bubble.sayLine(p, b, "bub.trip.back");
        Lang.msg(p, "bub.trip.loot", String.join(", ", words), coins, xp);
        bubble.levels().gain(p, b, xp);
        bubble.celebrate(p, b);
        String fallback = "bub.trip.tale." + (1 + ThreadLocalRandom.current().nextInt(TALES));
        bubble.tellTale(p, b, minutes, String.join(", ", forAi), fallback);
    }

    private static Map<Material, Integer> roll(int minutes, int level) {
        ThreadLocalRandom r = ThreadLocalRandom.current();
        Map<Material, Integer> bag = new LinkedHashMap<>();
        int rolls = minutes / 10 + level / 10;
        double rare = 0.06 + 0.002 * level + (minutes >= 60 ? 0.04 : 0);
        for (int i = 0; i < rolls; i++) {
            if (r.nextDouble() < rare) {
                double what = r.nextDouble();
                if (what < 0.1 && level >= DIAMOND_LEVEL) bag.merge(Material.DIAMOND, 1, Integer::sum);
                else if (what < 0.4) bag.merge(Material.GOLD_INGOT, 1, Integer::sum);
                else bag.merge(Material.IRON_INGOT, 1 + r.nextInt(2), Integer::sum);
            } else {
                Loot l = COMMON.get(r.nextInt(COMMON.size()));
                bag.merge(l.material(), l.min() + r.nextInt(l.max() - l.min() + 1), Integer::sum);
            }
        }
        return bag;
    }

    org.bukkit.inventory.ItemStack icon(Player p) {
        return away(p) ? Items.glow(Items.make(Material.FILLED_MAP, Lang.t(p, "bub.menu.trip.name"), Lang.lines(p, "bub.menu.trip.away", minutesLeft(p))))
                : Items.make(Material.FILLED_MAP, Lang.t(p, "bub.menu.trip.name"), Lang.lines(p, "bub.menu.trip.lore"));
    }

    void menu(Player p, Bubble.Buddy b) {
        Menu m = Menu.paint(p, 3, Lang.t(p, "bub.trip.title"));
        if (away(p)) {
            m.set(13, Items.make(Material.BELL, Lang.t(p, "bub.trip.recall.name"), Lang.lines(p, "bub.trip.recall.lore", minutesLeft(p))), e -> recall(p, b));
        } else {
            for (Trip t : TRIPS) {
                m.set(t.slot(), Items.make(t.icon(), Lang.t(p, "bub.trip.pick.name", t.minutes()), Lang.lines(p, "bub.trip.pick.lore", t.energy(), t.minutes() / 10)), e -> go(p, b, t));
            }
        }
        m.set(22, Items.make(Material.ARROW, Lang.t(p, "word.back")), e -> bubble.menu(p));
        m.fill(Material.GRAY_STAINED_GLASS_PANE);
        p.openInventory(m.getInventory());
    }
}
