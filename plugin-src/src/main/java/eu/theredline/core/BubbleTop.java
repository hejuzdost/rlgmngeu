package eu.theredline.core;

import org.bukkit.Material;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.ToLongFunction;

/**
 * Who has the best ball: the highest level, the most time together and the biggest collection of looks. The same level
 * table stands in the hub among the other boards; this one is in her menu. A finished story earns a star next to the name.
 */
final class BubbleTop {
    private record Board(String id, Material icon, int slot, ToLongFunction<PlayerData> score) {}

    private static final List<Board> BOARDS = List.of(
            new Board("level", Material.EXPERIENCE_BOTTLE, 2, BubbleTop::levelScore),
            new Board("time", Material.CLOCK, 4, d -> d.bubbleMinutes),
            new Board("looks", Material.ARMOR_STAND, 6, BubbleTop::looks));
    private static final int[] SLOTS = {20, 21, 22, 23, 24, 29, 30, 31, 32, 33};
    private static final int STORY_CHAPTERS = 12;

    private final RedlineCore plugin;
    private final Bubble bubble;

    BubbleTop(RedlineCore plugin, Bubble bubble) {
        this.plugin = plugin;
        this.bubble = bubble;
    }

    /** Level first, experience within it; nothing at all for somebody who never met her. */
    static long levelScore(PlayerData d) {
        return d.bubbleLevel <= 1 && d.bubbleXp == 0 ? 0 : d.bubbleLevel * 1_000_000L + d.bubbleXp;
    }

    static long looks(PlayerData d) {
        return d.bubbleOwned.stream().filter(k -> k.startsWith("skin:") || k.startsWith("hat:") || k.startsWith("trail:")).count();
    }

    org.bukkit.inventory.ItemStack icon(Player p) {
        return Items.make(Material.GOLD_INGOT, Lang.t(p, "bub.menu.top.name"), Lang.lines(p, "bub.menu.top.lore"));
    }

    void menu(Player p, int which) {
        Board board = BOARDS.get(which);
        Menu m = Menu.paint(p, 5, Lang.t(p, "bub.top.title." + board.id()));
        for (int i = 0; i < BOARDS.size(); i++) {
            Board b = BOARDS.get(i);
            int pick = i;
            var item = Items.make(b.icon(), Lang.t(p, "bub.top.title." + b.id()), Lang.lines(p, "bub.top.pick"));
            m.set(b.slot(), i == which ? Items.glow(item) : item, e -> menu(p, pick));
        }
        List<PlayerData> rows = new ArrayList<>();
        for (PlayerData d : plugin.dataStore().all().values()) if (d.name != null && !d.name.isEmpty() && board.score().applyAsLong(d) > 0) rows.add(d);
        rows.sort(Comparator.comparingLong(board.score()).reversed());
        for (int i = 0; i < Math.min(SLOTS.length, rows.size()); i++) {
            m.set(SLOTS[i], row(p, rows.get(i), i + 1));
        }
        PlayerData mine = plugin.data(p);
        int place = rows.indexOf(mine) + 1;
        m.set(36, row(p, mine, place));
        m.set(40, Items.make(Material.ARROW, Lang.t(p, "word.back")), e -> bubble.menu(p));
        m.fill(Material.GRAY_STAINED_GLASS_PANE);
        p.openInventory(m.getInventory());
    }

    private org.bukkit.inventory.ItemStack row(Player p, PlayerData d, int place) {
        Material icon = place == 1 ? Material.GOLD_BLOCK : place == 2 ? Material.IRON_BLOCK : place == 3 ? Material.COPPER_BLOCK : Material.PAPER;
        String star = d.bubbleStage >= STORY_CHAPTERS ? " <gold>★" : "";
        String ball = d.bubbleName == null ? Lang.t(p, "bub.name.default") : d.bubbleName;
        String head = place > 0 ? "<yellow>#" + place + " <white><bold>" + d.name + "</bold>" + star : "<white><bold>" + d.name + "</bold>" + star;
        return Items.make(icon, head, Lang.lines(p, "bub.top.row", ball, BubbleLevels.level(d), d.bubbleMinutes / 60, looks(d)));
    }
}
