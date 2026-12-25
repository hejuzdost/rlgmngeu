package eu.theredline.core.pl;

import eu.theredline.core.Items;
import eu.theredline.core.Menu;
import eu.theredline.core.PackArt;
import eu.theredline.core.RedlineCore;
import eu.theredline.core.Sfx;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.List;

import static eu.theredline.core.pl.PlGear.t;

/** The menus of a player's progress in Pillars: levels, kits, hearts, missions and weapon mastery. */
public final class PlMenus {
    private PlMenus() {}

    static ItemStack icon(String model, String name, List<String> lore) {
        ItemStack it = Items.make(Material.PAPER, name, lore);
        var meta = it.getItemMeta();
        meta.setItemModel(new NamespacedKey("rlgmng", model));
        it.setItemMeta(meta);
        return it;
    }

    static ItemStack icon(String model, String name, String... lore) {
        return icon(model, name, List.of(lore));
    }

    static String bar(double part, int n) {
        int full = (int) Math.round(Math.max(0, Math.min(1, part)) * n);
        return "<light_purple>" + "▰".repeat(full) + "<dark_gray>" + "▱".repeat(n - full);
    }

    static String xpLine(PlData.Stats s) {
        int l = s.level();
        if (l >= PlData.MAX_LEVEL) return "<light_purple>" + "▰".repeat(12) + " <white>MAX";
        long have = s.xp - PlData.total(l), need = PlData.need(l);
        return bar(have / (double) need, 12) + " <white>" + have + "<gray>/" + need + " XP";
    }

    /** The button in the game lobby's hotbar. */
    public static ItemStack button(RedlineCore plugin, Player p) {
        PlData.Stats s = PlData.get(plugin).of(p);
        return icon("pl_trophy", "<light_purple><bold>" + t(p, "Můj postup v Pillars", "My Pillars progress"),
                "<gray>" + t(p, "Úroveň ", "Level ") + "<white>" + s.level(), xpLine(s), "", "<yellow>" + t(p, "Výbava, srdce, úkoly a mistrovství", "Kits, hearts, missions and mastery"));
    }

    private static Menu menu(int rows, String title) {
        return Menu.themed(PackArt.Theme.CRATE, rows, title);
    }

    private static void back(Menu m, int slot, Player p, Runnable to) {
        m.set(slot, Items.make(Material.ARROW, "<gray>" + t(p, "Zpět", "Back")), e -> to.run());
    }

    public static void open(RedlineCore plugin, Player p) {
        PlData data = PlData.get(plugin);
        PlData.Stats s = data.of(p);
        Menu m = menu(4, t(p, "Pillars: můj postup", "Pillars: my progress"));
        m.set(4, icon("pl_trophy", "<light_purple><bold>" + t(p, "Úroveň ", "Level ") + s.level(), xpLine(s), "",
                "<gray>" + t(p, "Odehraná kola: ", "Rounds played: ") + "<white>" + s.rounds, "<gray>" + t(p, "Výhry: ", "Wins: ") + "<white>" + s.wins,
                "<gray>" + t(p, "Shození hráči: ", "Players knocked off: ") + "<white>" + s.kills, "<gray>" + t(p, "Rozbitá srdce: ", "Hearts broken: ") + "<white>" + s.hearts,
                "<gray>" + t(p, "Otevřené lucky blocky: ", "Lucky blocks opened: ") + "<white>" + s.lucky, "<gray>" + t(p, "Nejdelší série výher: ", "Best win streak: ") + "<white>" + s.best), e -> {});
        m.set(10, icon("pl_nexus", "<gold><bold>" + t(p, "Cesta úrovní", "Level path"), "<gray>" + t(p, "40 úrovní, za každou coiny", "40 levels, coins for each"), "<gray>" + t(p, "a k tomu výbavy a srdce.", "plus kits and hearts."), "", "<yellow>" + t(p, "Klikni", "Click")), e -> path(plugin, p, s.level() > 20 ? 1 : 0));
        m.set(12, icon(s.kit.model, "<yellow><bold>" + t(p, "Výbava: ", "Kit: ") + "<white>" + t(p, s.kit.cs, s.kit.en), "<gray>" + t(p, "S čím začínáš kolo.", "What you start a round with."), "", "<yellow>" + t(p, "Klikni a vyber", "Click to choose")), e -> kits(plugin, p));
        m.set(14, icon(PlModels.heartId(s.heart.name()), "<red><bold>" + t(p, "Srdce: ", "Heart: ") + "<white>" + t(p, s.heart.cs, s.heart.en), "<gray>" + t(p, "Jak vypadá srdce tvého ostrova.", "How the heart of your island looks."), "", "<yellow>" + t(p, "Klikni a vyber", "Click to choose")), e -> hearts(plugin, p));
        m.set(16, icon("pl_heartblade", "<aqua><bold>" + t(p, "Mistrovství zbraní", "Weapon mastery"), "<gray>" + t(p, "Shazuj soupeře jednou zbraní", "Knock rivals off with one weapon"), "<gray>" + t(p, "a získej až 3 hvězdy.", "and earn up to 3 stars."), "", "<yellow>" + t(p, "Klikni", "Click")), e -> mastery(plugin, p));
        int slot = 21;
        for (PlData.Mission q : PlData.today()) {
            int n = s.missions.getOrDefault(q, 0);
            boolean done = n >= q.goal;
            ItemStack it = icon("pl_missions", (done ? "<green><bold>✔ " : "<gold><bold>") + q.text(p), "<gray>" + t(p, "Úkol na dnešek", "Mission for today"), bar(n / (double) q.goal, 10) + " <white>" + n + "<gray>/" + q.goal, "",
                    "<gray>" + t(p, "Odměna: ", "Reward: ") + "<light_purple>" + PlData.MISSION_XP + " XP <gray>+ <gold>" + PlData.MISSION_COINS + " :coin:", "<dark_gray>" + t(p, "Za všechny tři ještě ", "All three give another ") + PlData.ALL_COINS + " :coin:");
            m.set(slot++, done ? Items.glow(it) : it, e -> {});
        }
        m.fill(Material.PURPLE_STAINED_GLASS_PANE);
        p.openInventory(m.getInventory());
    }

    private static void path(RedlineCore plugin, Player p, int page) {
        PlData.Stats s = PlData.get(plugin).of(p);
        int mine = s.level();
        Menu m = menu(5, t(p, "Cesta úrovní ", "Level path ") + (page + 1) + "/2");
        // a winding road: left to right, then right to left
        for (int i = 0; i < 20; i++) {
            int l = page * 20 + i + 1, row = i / 7, col = i % 7, slot = 10 + row * 9 + (row % 2 == 0 ? col : 6 - col);
            String model = l <= mine ? "pl_spark" : "pl_mod_none", what = "";
            for (PlData.Kit k : PlData.Kit.values()) if (k.level == l) { model = k.model; what = t(p, "Výbava ", "Kit ") + t(p, k.cs, k.en); }
            for (PlData.Heart h : PlData.Heart.values()) if (h.level == l) { model = PlModels.heartId(h.name()); what += (what.isEmpty() ? "" : " + ") + t(p, "Srdce ", "Heart ") + t(p, h.cs, h.en); }
            List<String> lore = new ArrayList<>();
            if (l > 1) lore.add("<gray>+ <gold>" + PlData.coins(l) + " :coin:");
            if (!what.isEmpty()) lore.add("<gray>+ <white>" + what);
            lore.add("");
            lore.add(l <= mine ? "<green>✔ " + t(p, "Získáno", "Earned") : l == mine + 1 ? xpLine(s) : "<gray>" + t(p, "Ještě ", "Still ") + "<white>" + (PlData.total(l) - s.xp) + " XP");
            ItemStack it = icon(model, (l <= mine ? "<green>" : l == mine + 1 ? "<yellow>" : "<gray>") + "<bold>" + t(p, "Úroveň ", "Level ") + l, lore);
            m.set(slot, l == mine ? Items.glow(it) : it, e -> {});
        }
        back(m, 36, p, () -> open(plugin, p));
        m.set(44, icon("pl_mod_carousel", "<yellow>" + t(p, "Další strana", "Other page")), e -> path(plugin, p, 1 - page));
        m.fill(Material.PURPLE_STAINED_GLASS_PANE);
        p.openInventory(m.getInventory());
    }

    private static void kits(RedlineCore plugin, Player p) {
        PlData data = PlData.get(plugin);
        PlData.Stats s = data.of(p);
        Menu m = menu(4, t(p, "S čím začínáš", "What you start with"));
        int[] slots = {10, 11, 12, 13, 14, 15, 16, 21, 23};
        for (PlData.Kit k : PlData.Kit.values()) {
            boolean has = s.level() >= k.level, mine = s.kit == k;
            List<String> lore = new ArrayList<>(PlGear.wrap(t(p, k.dcs, k.den)));
            lore.add("");
            lore.add(state(p, has, mine, k.level));
            ItemStack it = icon(k.model, (has ? "<yellow>" : "<gray>") + "<bold>" + t(p, k.cs, k.en), lore);
            m.set(slots[k.ordinal()], mine ? Items.glow(it) : it, e -> {
                if (!has) {
                    Sfx.play(p, Sfx.ERROR, 0.7f, 1f);
                    return;
                }
                data.of(p).kit = k;
                data.changed();
                Sfx.play(p, Sfx.CONFIRM);
                kits(plugin, p);
            });
        }
        back(m, 27, p, () -> open(plugin, p));
        m.fill(Material.PURPLE_STAINED_GLASS_PANE);
        p.openInventory(m.getInventory());
    }

    private static String state(Player p, boolean has, boolean mine, int level) {
        return mine ? "<green>✔ " + t(p, "Vybráno", "Selected") : has ? "<yellow>" + t(p, "Klikni a vyber", "Click to choose") : "<red>" + t(p, "Odemkneš na úrovni ", "Unlocks at level ") + level;
    }

    private static void hearts(RedlineCore plugin, Player p) {
        PlData data = PlData.get(plugin);
        PlData.Stats s = data.of(p);
        Menu m = menu(3, t(p, "Srdce ostrova", "Heart of the island"));
        int[] slots = {9, 10, 11, 12, 14, 15, 16, 17};
        for (PlData.Heart h : PlData.Heart.values()) {
            boolean has = s.level() >= h.level, mine = s.heart == h;
            ItemStack it = icon(PlModels.heartId(h.name()), (has ? "<red>" : "<gray>") + "<bold>" + t(p, h.cs, h.en), "<gray>" + t(p, "Jen vzhled, uvidí ho všichni.", "Just the look, everyone sees it."), "", state(p, has, mine, h.level));
            m.set(slots[h.ordinal()], mine ? Items.glow(it) : it, e -> {
                if (!has) {
                    Sfx.play(p, Sfx.ERROR, 0.7f, 1f);
                    return;
                }
                data.of(p).heart = h;
                data.changed();
                Sfx.play(p, Sfx.CONFIRM);
                hearts(plugin, p);
            });
        }
        back(m, 18, p, () -> open(plugin, p));
        m.fill(Material.PURPLE_STAINED_GLASS_PANE);
        p.openInventory(m.getInventory());
    }

    private static void mastery(RedlineCore plugin, Player p) {
        PlData.Stats s = PlData.get(plugin).of(p);
        Menu m = menu(4, t(p, "Mistrovství zbraní", "Weapon mastery"));
        int[] slots = {10, 11, 12, 13, 14, 15, 16, 19, 20, 21, 23, 24, 25};
        int i = 0;
        for (PlGear g : PlGear.values()) {
            if (!g.weapon) continue;
            int n = s.mastery.getOrDefault(g, 0), stars = s.stars(g);
            List<String> lore = new ArrayList<>(PlGear.wrap(t(p, g.dcs, g.den)));
            lore.add("");
            lore.add("<yellow>" + "★".repeat(stars) + "<dark_gray>" + "☆".repeat(3 - stars));
            lore.add(stars == 3 ? "<green>" + t(p, "Mistr! Shozeno ", "Master! Knocked off ") + n : "<gray>" + t(p, "Shozeno: ", "Knocked off: ") + "<white>" + n + "<gray>/" + PlData.STARS[stars]);
            if (stars < 3) lore.add("<gray>" + t(p, "Další hvězda: ", "Next star: ") + "<gold>" + 50 * (stars + 1) + " :coin:");
            m.set(slots[i++], icon(g.model(), g.rarity.color + "<bold>" + t(p, g.cs, g.en), lore), e -> {});
        }
        back(m, 27, p, () -> open(plugin, p));
        m.fill(Material.PURPLE_STAINED_GLASS_PANE);
        p.openInventory(m.getInventory());
    }
}
