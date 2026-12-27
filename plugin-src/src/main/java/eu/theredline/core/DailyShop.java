package eu.theredline.core;

import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Random;

/**
 * The daily cosmetics shop: six cosmetics a day, the same for everyone, bought straight for coins - a
 * sure way to the piece you want instead of the crate's luck, at a higher price. A new offer at midnight.
 * Relics and the Christmas set never come here (they stay crate-only); VIP pays less, like at the crates.
 */
public final class DailyShop {
    public static final int OFFERS = 6;
    private final RedlineCore plugin;

    public DailyShop(RedlineCore plugin) {
        this.plugin = plugin;
    }

    public static int price(Cosmetics.Rarity r) {
        return switch (r) {
            case COMMON -> 750;
            case RARE -> 2000;
            case EPIC -> 5000;
            default -> 12000;
        };
    }

    /** Today's offer: picked by the date, so everyone sees the same and it lasts the whole day. */
    public static List<Cosmetics.Cosmetic> today() {
        Random r = new Random(LocalDate.now().toEpochDay() * 7919L + 13);
        List<Cosmetics.Cosmetic> pool = new ArrayList<>(Cosmetics.collectible().stream()
                .filter(c -> c.rarity() != Cosmetics.Rarity.RELIC && !Cosmetics.christmas(c)).toList());
        java.util.Collections.shuffle(pool, r);
        // at most one legendary and two epics a day, the rest common and rare
        List<Cosmetics.Cosmetic> out = new ArrayList<>();
        int legendary = 0, epic = 0;
        for (Cosmetics.Cosmetic c : pool) {
            if (out.size() >= OFFERS) break;
            if (c.rarity() == Cosmetics.Rarity.LEGENDARY && legendary++ >= 1) continue;
            if (c.rarity() == Cosmetics.Rarity.EPIC && epic++ >= 2) continue;
            out.add(c);
        }
        out.sort(Comparator.comparingInt(c -> c.rarity().ordinal()));
        return out;
    }

    public void menu(Player p) {
        PlayerData d = plugin.data(p);
        Lang.Language l = Lang.of(p);
        Menu m = Menu.look(p, MenuLook.DAILY_SHOP, Lang.t(p, "dshop.title"));
        long left = ChronoUnit.MINUTES.between(LocalDateTime.now(), LocalDate.now().plusDays(1).atStartOfDay());
        m.set(8, PackMenuIcons.with(Items.make(Material.CLOCK, Lang.t(p, "dshop.info.name"), Lang.lines(p, "dshop.info.lore", left / 60, left % 60)), "m_clock"));
        int[] slots = {2, 3, 4, 5, 6, 7};
        List<Cosmetics.Cosmetic> offer = today();
        for (int i = 0; i < offer.size() && i < slots.length; i++) {
            Cosmetics.Cosmetic c = offer.get(i);
            boolean owned = d.owned.contains(c.id());
            int cost = Vip.cratePrice(p, price(c.rarity()));
            List<String> lore = new ArrayList<>();
            lore.add(c.rarity().tag(l) + " <dark_gray>· <gray>" + c.kindLabel(l));
            lore.add("<gray>" + c.desc(l));
            lore.add("");
            lore.addAll(Lang.lines(p, owned ? "dshop.owned" : d.coins >= cost ? "dshop.buy" : "dshop.poor", Text.fmt(cost), Text.fmt(d.coins)));
            ItemStack it = Items.make(c.icon(), c.coloredName(l), lore);
            if (owned) Items.glow(it);
            m.set(slots[i], it, e -> buy(p, c));
        }
        m.chip(9, 3, PackMenuIcons.with(Items.make(Material.GOLD_INGOT, Lang.t(p, "shop.balance", Text.fmt(d.coins))), "m_coins"), null);
        m.chip(15, 3, PackMenuIcons.with(Items.make(Material.CHEST, Lang.t(p, "menu.crate.name"), Lang.t(p, "word.click.open")), "m_crate"), e -> plugin.crates().openPreview(p, () -> menu(p)));
        m.chip(12, 3, PackMenuIcons.with(Items.make(Material.ARMOR_STAND, Lang.t(p, "menu.wardrobe.name"), Lang.lines(p, "menu.wardrobe.lore")), "lobby_wardrobe"), e -> Menus.wardrobe(p));
        m.back(p, () -> Menus.game(p));
        m.fill(Material.BLACK_STAINED_GLASS_PANE);
        p.openInventory(m.getInventory());
    }

    private void buy(Player p, Cosmetics.Cosmetic c) {
        PlayerData d = plugin.data(p);
        // the offer could have changed at midnight while the menu was open
        if (!today().contains(c)) {
            menu(p);
            return;
        }
        if (d.owned.contains(c.id())) {
            Lang.msg(p, "dshop.already");
            return;
        }
        int cost = Vip.cratePrice(p, price(c.rarity()));
        if (!plugin.takeCoins(p, cost)) {
            Lang.msg(p, "shop.nomoney", Text.fmt(cost), Text.fmt(d.coins));
            Sfx.play(p, Sfx.ERROR, 0.7f, 1f);
            return;
        }
        d.owned.add(c.id());
        plugin.dataStore().markDirty();
        Lang.msg(p, "dshop.bought", c.coloredName(Lang.of(p)), Text.fmt(cost));
        Sfx.play(p, Sfx.CASINO_WIN);
        menu(p);
    }
}
