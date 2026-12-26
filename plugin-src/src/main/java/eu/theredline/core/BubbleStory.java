package eu.theredline.core;

import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.Statistic;
import org.bukkit.Tag;
import org.bukkit.World;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.function.Predicate;

/**
 * Her story: she doesn't remember where she came from, and every step of a survival game brings a piece of it back,
 * up to the dragon whose breath she turns out to be. A chapter is checked by what the player really has or did, so
 * somebody far along doesn't have to go back to chopping wood: everything already done counts at once.
 */
final class BubbleStory {
    private record Chapter(Material icon, long coins, int xp, String skin, Predicate<Player> done, String memory) {}

    private static final Set<Material> COOKED = Set.of(Material.COOKED_BEEF, Material.COOKED_PORKCHOP, Material.COOKED_CHICKEN, Material.COOKED_MUTTON,
            Material.COOKED_RABBIT, Material.COOKED_COD, Material.COOKED_SALMON, Material.BAKED_POTATO, Material.DRIED_KELP);
    private static final Set<Material> PICKS = Set.of(Material.STONE_PICKAXE, Material.COPPER_PICKAXE, Material.IRON_PICKAXE, Material.GOLDEN_PICKAXE,
            Material.DIAMOND_PICKAXE, Material.NETHERITE_PICKAXE);
    private static final Set<Material> CHESTS = Set.of(Material.IRON_CHESTPLATE, Material.DIAMOND_CHESTPLATE, Material.NETHERITE_CHESTPLATE);
    private static final String SLEPT = "story:bed", BEGUN = "story:begun";

    private final RedlineCore plugin;
    private final Bubble bubble;
    private final List<Chapter> chapters;

    BubbleStory(RedlineCore plugin, Bubble bubble) {
        this.plugin = plugin;
        this.bubble = bubble;
        this.chapters = List.of(
                new Chapter(Material.OAK_LOG, 100, 30, null, p -> count(p, m -> Tag.LOGS.isTagged(m)) >= 8,
                        "something huge and purple, nothing else"),
                new Chapter(Material.STONE_PICKAXE, 150, 40, null, p -> count(p, PICKS::contains) >= 1,
                        "it was dark and there was no ground under you"),
                new Chapter(Material.COOKED_BEEF, 200, 50, null, p -> count(p, COOKED::contains) >= 8,
                        "you were warm, far too warm, and it smelled of smoke"),
                new Chapter(Material.RED_BED, 250, 60, null, p -> plugin.data(p).bubbleOwned.contains(SLEPT),
                        "you dreamt of a roar and of black towers"),
                new Chapter(Material.IRON_INGOT, 400, 80, null, p -> count(p, m -> m == Material.IRON_INGOT) >= 8,
                        "there were cages of iron on top of the towers"),
                new Chapter(Material.IRON_CHESTPLATE, 500, 100, "hero", p -> wears(p, CHESTS),
                        "somebody in armour came to the towers once, and you flew away"),
                new Chapter(Material.DIAMOND, 600, 130, null, p -> count(p, m -> m == Material.DIAMOND) >= 3,
                        "the sky there had no sun, just endless purple dark"),
                new Chapter(Material.NETHERRACK, 750, 160, null, p -> in(p, World.Environment.NETHER),
                        "this heat is familiar, but this is not your home, your home was cold and silent"),
                new Chapter(Material.BLAZE_ROD, 800, 200, "nether", p -> count(p, m -> m == Material.BLAZE_ROD) >= 1,
                        "you remember fire that doesn't burn: purple fire"),
                new Chapter(Material.ENDER_EYE, 1000, 250, null, p -> count(p, m -> m == Material.ENDER_EYE) >= 6,
                        "those eyes look at the place you came from"),
                new Chapter(Material.END_STONE, 1500, 320, null, p -> in(p, World.Environment.THE_END),
                        "this is home, and something enormous here is breathing"),
                new Chapter(Material.DRAGON_EGG, 3000, 500, "dragon", p -> plugin.data(p).bubbleOwned.contains(DRAGON),
                        "you are a bubble of the dragon's breath that got away, and you chose your player over the dragon"));
    }

    /**
     * The dragon of Bublina Survival's own End (set by Bubble when it dies). Not the game's kill statistic: that one
     * counts dragons from anywhere on the server, and made a fresh ball jump straight to the last chapter.
     */
    static final String DRAGON = "story:dragon";

    private static int count(Player p, Predicate<Material> what) {
        int n = 0;
        for (ItemStack it : p.getInventory().getStorageContents()) if (it != null && what.test(it.getType())) n += it.getAmount();
        return n;
    }

    private static boolean wears(Player p, Set<Material> what) {
        for (ItemStack it : p.getInventory().getArmorContents()) if (it != null && what.contains(it.getType())) return true;
        return false;
    }

    private boolean in(Player p, World.Environment where) {
        return p.getWorld().getEnvironment() == where && plugin.survival().isBubble(p.getWorld());
    }

    private int stage(Player p) {
        return Math.max(0, Math.min(chapters.size(), plugin.data(p).bubbleStage));
    }

    void slept(Player p) {
        if (plugin.data(p).bubbleOwned.add(SLEPT)) plugin.dataStore().markDirty();
    }

    /** Every few seconds in her world. */
    void check(Player p, Bubble.Buddy b) {
        PlayerData d = plugin.data(p);
        int stage = stage(p);
        if (stage == 0 && d.bubbleOwned.add(BEGUN)) {
            plugin.dataStore().markDirty();
            bubble.sayLine(p, b, "bub.story.1.say");
        }
        if (stage >= chapters.size()) return;
        // the furthest chapter already done: everything before it counts as well
        int reached = -1;
        for (int i = chapters.size() - 1; i >= stage; i--) {
            if (chapters.get(i).done().test(p)) {
                reached = i;
                break;
            }
        }
        if (reached < 0) return;
        long coins = 0, xp = 0;
        for (int i = stage; i <= reached; i++) {
            Chapter c = chapters.get(i);
            coins += c.coins();
            xp += c.xp();
            if (c.skin() != null && d.bubbleOwned.add("skin:" + c.skin())) Lang.msg(p, "bub.story.skin", Lang.t(p, "bub.skin." + c.skin()));
        }
        d.bubbleStage = reached + 1;
        plugin.dataStore().markDirty();
        plugin.gameCoins(p, coins, Lang.t(p, "bub.story.reason"));
        Lang.msg(p, "bub.story.finished", reached + 1, chapters.size(), coins, xp);
        p.playSound(p.getLocation(), Sound.UI_TOAST_CHALLENGE_COMPLETE, 0.6f, 1.2f);
        bubble.sayLine(p, b, "bub.story." + (reached + 1) + ".done");
        bubble.levels().gain(p, b, xp);
        bubble.celebrate(p, b);
        if (reached + 1 < chapters.size()) {
            String next = "bub.story." + (reached + 2) + ".say";
            org.bukkit.Bukkit.getScheduler().runTaskLater(plugin, () -> {
                if (p.isOnline() && plugin.survival().isBubble(p.getWorld())) bubble.sayLine(p, b, next);
            }, 120L);
        }
    }

    /** For the sidebar: the current goal in a few words. */
    String goal(Player p) {
        int stage = stage(p);
        return Lang.t(p, stage >= chapters.size() ? "bub.story.complete" : "bub.story." + (stage + 1) + ".goal");
    }

    /** For the AI: what she remembers so far and what comes next, nothing further. */
    String forAi(Player p) {
        int stage = stage(p);
        StringBuilder s = new StringBuilder("your story: chapter ").append(Math.min(stage + 1, chapters.size())).append("/").append(chapters.size());
        s.append(stage >= chapters.size() ? ", all done, the player knows everything" : ", the player's current goal: " + goal(p));
        if (stage == 0) s.append("; you remember nothing yet");
        else s.append("; what you have remembered: ").append(chapters.get(stage - 1).memory());
        return s.toString();
    }

    org.bukkit.inventory.ItemStack icon(Player p) {
        int stage = stage(p);
        return Items.make(Material.WRITTEN_BOOK, Lang.t(p, "bub.menu.story.name"), Lang.lines(p, "bub.menu.story.lore", stage, chapters.size(), goal(p)));
    }

    void menu(Player p) {
        Menu m = Menu.paint(p, 4, Lang.t(p, "bub.story.title"));
        int stage = stage(p);
        int[] slots = {10, 11, 12, 13, 14, 15, 16, 19, 20, 21, 22, 23};
        for (int i = 0; i < chapters.size(); i++) {
            Chapter c = chapters.get(i);
            int n = i + 1;
            if (i < stage) {
                List<String> lore = new ArrayList<>(Lang.lines(p, "bub.story.done.lore", Lang.t(p, "bub.story." + n + ".goal")));
                m.set(slots[i], Items.make(c.icon(), Lang.t(p, "bub.story.done.name", n), lore));
            } else if (i == stage) {
                List<String> lore = new ArrayList<>(Lang.lines(p, "bub.story.now.lore", Lang.t(p, "bub.story." + n + ".goal"), c.coins(), c.xp()));
                if (c.skin() != null) lore.addAll(Lang.lines(p, "bub.story.now.skin", Lang.t(p, "bub.skin." + c.skin())));
                m.set(slots[i], Items.glow(Items.make(c.icon(), Lang.t(p, "bub.story.now.name", n), lore)));
            } else {
                m.set(slots[i], Items.make(Material.GRAY_DYE, Lang.t(p, "bub.story.locked.name", n), Lang.lines(p, "bub.story.locked.lore")));
            }
        }
        m.set(31, Items.make(Material.ARROW, Lang.t(p, "word.back")), e -> bubble.menu(p));
        m.fill(Material.GRAY_STAINED_GLASS_PANE);
        p.openInventory(m.getInventory());
    }
}
