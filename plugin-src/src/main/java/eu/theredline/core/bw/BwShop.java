package eu.theredline.core.bw;

import eu.theredline.core.Items;
import eu.theredline.core.Lang;
import eu.theredline.core.Menu;
import eu.theredline.core.MenuPaint;
import org.bukkit.Color;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.PotionMeta;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;
import java.util.function.Supplier;

/** The item shop and the team upgrades menu. Items use their normal (auto-translated) names. */
final class BwShop {
    enum Cat { BLOCKS, MELEE, ARMOR, TOOLS, RANGED, UTILITY, GADGETS }

    private static final Material[] CAT_ICONS = {Material.TERRACOTTA, Material.GOLDEN_SWORD, Material.CHAINMAIL_BOOTS,
            Material.STONE_PICKAXE, Material.BOW, Material.TNT, Material.COMPARATOR};

    /** {@code give} returns false when the purchase isn't possible (e.g. armor you already have). */
    private record Offer(Cat cat, Supplier<ItemStack> icon, Material currency, int price, Function<Player, Boolean> give) {}

    private final BedWars bw;

    BwShop(BedWars bw) {
        this.bw = bw;
    }

    static String currency(Player p, Material m, int amount) {
        String key = switch (m) {
            case IRON_INGOT -> "<white>" + amount + " " + Lang.t(p, "bw.cur.iron");
            case GOLD_INGOT -> "<gold>" + amount + " " + Lang.t(p, "bw.cur.gold");
            case DIAMOND -> "<aqua>" + amount + " " + Lang.t(p, "bw.cur.diamond");
            default -> "<green>" + amount + " " + Lang.t(p, "bw.cur.emerald");
        };
        return key;
    }

    private static int count(Player p, Material m) {
        int n = 0;
        for (ItemStack it : p.getInventory().getStorageContents()) if (it != null && it.getType() == m) n += it.getAmount();
        return n;
    }

    static boolean pay(Player p, Material m, int amount) {
        if (count(p, m) < amount) return false;
        p.getInventory().removeItem(new ItemStack(m, amount));
        return true;
    }

    private static ItemStack item(Material m, int amount) {
        return new ItemStack(m, amount);
    }

    private static ItemStack ench(Material m, Enchantment e, int level) {
        ItemStack it = new ItemStack(m);
        it.addUnsafeEnchantment(e, level);
        return it;
    }

    /** The stick with a kick: a studded bat. */
    private static ItemStack bat(Player p) {
        ItemStack it = BwRedline.model(Items.make(Material.STICK, "<gold><bold>" + BwRedline.t(p, "Odpalovací pálka", "Homerun bat"), "<gray>" + BwRedline.t(p, "Odhodí soupeře z mostu.", "Knocks enemies off a bridge.")), "pl_bat");
        it.addUnsafeEnchantment(Enchantment.KNOCKBACK, 1);
        return it;
    }

    private static ItemStack potion(PotionEffectType type, int seconds, int amp, Color color) {
        ItemStack it = new ItemStack(Material.POTION);
        PotionMeta pm = (PotionMeta) it.getItemMeta();
        pm.addCustomEffect(new PotionEffect(type, seconds * 20, amp), true);
        pm.setColor(color);
        it.setItemMeta(pm);
        return it;
    }

    private List<Offer> offers(Player p) {
        BwTeam team = bw.teamOf(p);
        List<Offer> o = new ArrayList<>();
        // blocks
        o.add(new Offer(Cat.BLOCKS, () -> item(team.wool(), 16), Material.IRON_INGOT, 4, x -> give(x, item(team.wool(), 16))));
        o.add(new Offer(Cat.BLOCKS, () -> item(team.terracotta(), 16), Material.IRON_INGOT, 12, x -> give(x, item(team.terracotta(), 16))));
        o.add(new Offer(Cat.BLOCKS, () -> item(team.glass(), 4), Material.IRON_INGOT, 12, x -> give(x, item(team.glass(), 4))));
        o.add(new Offer(Cat.BLOCKS, () -> item(Material.END_STONE, 12), Material.IRON_INGOT, 24, x -> give(x, item(Material.END_STONE, 12))));
        o.add(new Offer(Cat.BLOCKS, () -> item(Material.LADDER, 8), Material.IRON_INGOT, 4, x -> give(x, item(Material.LADDER, 8))));
        o.add(new Offer(Cat.BLOCKS, () -> item(Material.OAK_PLANKS, 16), Material.GOLD_INGOT, 4, x -> give(x, item(Material.OAK_PLANKS, 16))));
        o.add(new Offer(Cat.BLOCKS, () -> item(Material.OBSIDIAN, 4), Material.EMERALD, 4, x -> give(x, item(Material.OBSIDIAN, 4))));
        // melee
        o.add(new Offer(Cat.MELEE, () -> item(Material.STONE_SWORD, 1), Material.IRON_INGOT, 10, x -> bw.giveSword(x, Material.STONE_SWORD)));
        o.add(new Offer(Cat.MELEE, () -> item(Material.IRON_SWORD, 1), Material.GOLD_INGOT, 7, x -> bw.giveSword(x, Material.IRON_SWORD)));
        o.add(new Offer(Cat.MELEE, () -> item(Material.DIAMOND_SWORD, 1), Material.EMERALD, 4, x -> bw.giveSword(x, Material.DIAMOND_SWORD)));
        o.add(new Offer(Cat.MELEE, () -> bat(p), Material.GOLD_INGOT, 5, x -> give(x, bat(x))));
        // permanent armor
        o.add(new Offer(Cat.ARMOR, () -> item(Material.CHAINMAIL_BOOTS, 1), Material.IRON_INGOT, 24, x -> bw.upgradeArmor(x, 1)));
        o.add(new Offer(Cat.ARMOR, () -> item(Material.IRON_BOOTS, 1), Material.GOLD_INGOT, 12, x -> bw.upgradeArmor(x, 2)));
        o.add(new Offer(Cat.ARMOR, () -> item(Material.DIAMOND_BOOTS, 1), Material.EMERALD, 6, x -> bw.upgradeArmor(x, 3)));
        // tools: always the next tier
        int pick = bw.pickTier(p), axe = bw.axeTier(p);
        if (pick < 4) o.add(new Offer(Cat.TOOLS, () -> item(BedWars.PICKS[pick + 1], 1), pick >= 2 ? Material.GOLD_INGOT : Material.IRON_INGOT,
                new int[]{10, 10, 3, 6}[pick], x -> bw.upgradeTool(x, true)));
        if (axe < 4) o.add(new Offer(Cat.TOOLS, () -> item(BedWars.AXES[axe + 1], 1), axe >= 2 ? Material.GOLD_INGOT : Material.IRON_INGOT,
                new int[]{10, 10, 3, 6}[axe], x -> bw.upgradeTool(x, false)));
        o.add(new Offer(Cat.TOOLS, () -> item(Material.SHEARS, 1), Material.IRON_INGOT, 20, x -> bw.giveShears(x)));
        // ranged
        o.add(new Offer(Cat.RANGED, () -> item(Material.ARROW, 6), Material.GOLD_INGOT, 2, x -> give(x, item(Material.ARROW, 6))));
        o.add(new Offer(Cat.RANGED, () -> item(Material.BOW, 1), Material.GOLD_INGOT, 12, x -> give(x, item(Material.BOW, 1))));
        o.add(new Offer(Cat.RANGED, () -> ench(Material.BOW, Enchantment.POWER, 1), Material.GOLD_INGOT, 24, x -> give(x, ench(Material.BOW, Enchantment.POWER, 1))));
        o.add(new Offer(Cat.RANGED, () -> {
            ItemStack b = ench(Material.BOW, Enchantment.POWER, 1);
            b.addUnsafeEnchantment(Enchantment.PUNCH, 1);
            return b;
        }, Material.EMERALD, 6, x -> {
            ItemStack b = ench(Material.BOW, Enchantment.POWER, 1);
            b.addUnsafeEnchantment(Enchantment.PUNCH, 1);
            return give(x, b);
        }));
        // utility
        o.add(new Offer(Cat.UTILITY, () -> item(Material.GOLDEN_APPLE, 1), Material.GOLD_INGOT, 3, x -> give(x, item(Material.GOLDEN_APPLE, 1))));
        o.add(new Offer(Cat.UTILITY, () -> item(Material.FIRE_CHARGE, 1), Material.IRON_INGOT, 40, x -> give(x, item(Material.FIRE_CHARGE, 1))));
        o.add(new Offer(Cat.UTILITY, () -> item(Material.TNT, 1), Material.GOLD_INGOT, 4, x -> give(x, item(Material.TNT, 1))));
        o.add(new Offer(Cat.UTILITY, () -> item(Material.ENDER_PEARL, 1), Material.EMERALD, 4, x -> give(x, item(Material.ENDER_PEARL, 1))));
        o.add(new Offer(Cat.UTILITY, () -> item(Material.WATER_BUCKET, 1), Material.GOLD_INGOT, 3, x -> give(x, item(Material.WATER_BUCKET, 1))));
        o.add(new Offer(Cat.UTILITY, () -> potion(PotionEffectType.SPEED, 45, 1, Color.AQUA), Material.EMERALD, 1, x -> give(x, potion(PotionEffectType.SPEED, 45, 1, Color.AQUA))));
        o.add(new Offer(Cat.UTILITY, () -> potion(PotionEffectType.JUMP_BOOST, 45, 4, Color.LIME), Material.EMERALD, 1, x -> give(x, potion(PotionEffectType.JUMP_BOOST, 45, 4, Color.LIME))));
        o.add(new Offer(Cat.UTILITY, () -> potion(PotionEffectType.INVISIBILITY, 30, 0, Color.GRAY), Material.EMERALD, 2, x -> give(x, potion(PotionEffectType.INVISIBILITY, 30, 0, Color.GRAY))));
        // Redline's own things first, priced by how strong they are
        for (BwGear.Gadget g : BwGear.Gadget.values()) o.add(new Offer(Cat.GADGETS, () -> BwGear.item(p, g), g.currency, g.price, x -> give(x, BwGear.item(x, g))));
        o.add(new Offer(Cat.GADGETS, () -> BwExtras.item(p, BwExtras.BRIDGE), Material.EMERALD, 2, x -> give(x, BwExtras.item(x, BwExtras.BRIDGE))));
        o.add(new Offer(Cat.GADGETS, () -> BwExtras.item(p, BwExtras.SHEEP), Material.GOLD_INGOT, 8, x -> give(x, BwExtras.item(x, BwExtras.SHEEP))));
        o.add(new Offer(Cat.GADGETS, () -> BwExtras.item(p, BwExtras.GOLEM), Material.EMERALD, 4, x -> give(x, BwExtras.item(x, BwExtras.GOLEM))));
        o.add(new Offer(Cat.GADGETS, () -> BwExtras.item(p, BwExtras.TOWER), Material.IRON_INGOT, 24, x -> give(x, BwExtras.item(x, BwExtras.TOWER))));
        o.add(new Offer(Cat.UTILITY, () -> BwExtras.item(p, BwExtras.MILK), Material.GOLD_INGOT, 4, x -> give(x, BwExtras.item(x, BwExtras.MILK))));
        o.add(new Offer(Cat.GADGETS, () -> BwExtras.item(p, BwExtras.TRACKER), Material.EMERALD, 2, x -> give(x, BwExtras.item(x, BwExtras.TRACKER))));
        o.add(new Offer(Cat.RANGED, () -> BwExtras.item(p, BwExtras.NAPALM), Material.GOLD_INGOT, 5, x -> give(x, BwExtras.item(x, BwExtras.NAPALM))));
        return o;
    }

    private static boolean give(Player p, ItemStack it) {
        p.getInventory().addItem(it).values().forEach(left -> p.getWorld().dropItem(p.getLocation(), left));
        return true;
    }

    void open(Player p, Cat cat) {
        Menu m = Menu.paint(p, eu.theredline.core.PackArt.Theme.SHOP, 6, Lang.t(p, "bw.shop.title"));
        Cat[] cats = Cat.values();
        // the sections on top, the name of the open one next to them; below each thing with its price
        for (int i = 0; i < cats.length; i++) {
            Cat c = cats[i];
            ItemStack it = Items.make(CAT_ICONS[i], (c == cat ? "<green><bold>" : "<yellow>") + Lang.t(p, "bw.cat." + c.name().toLowerCase()));
            if (c == cat) Items.glow(it);
            m.button(i, 1, c == cat ? MenuPaint.GOLD : MenuPaint.GREY, it, e -> open(p, c));
        }
        // at the bottom the name of the open section and the engine
        BwRedline.Drive d = BwRedline.drive(p);
        m.button(50, 4, MenuPaint.RED, BwRedline.icon(p, d, true), "MOTOR|~" + d.cs.toUpperCase(), "ENGINE|~" + d.en.toUpperCase(), e -> drives(p, () -> open(p, cat)));
        m.button(45, 5, MenuPaint.GREY, Items.make(CAT_ICONS[cat.ordinal()], "<yellow><bold>" + Lang.t(p, "bw.cat." + cat.name().toLowerCase())), null);
        int i = 0;
        for (Offer o : offers(p)) {
            if (o.cat != cat || i >= 12) continue;
            ItemStack shown = o.icon.get();
            ItemMeta meta = shown.getItemMeta();
            boolean afford = count(p, o.currency) >= o.price;
            meta.lore(List.of(eu.theredline.core.Text.item(Lang.t(p, "bw.shop.cost", currency(p, o.currency, o.price))),
                    eu.theredline.core.Text.item(""),
                    eu.theredline.core.Text.item(Lang.t(p, afford ? "bw.shop.click" : "bw.shop.poor"))));
            shown.setItemMeta(meta);
            String[] cur = switch (o.currency) { case IRON_INGOT -> new String[]{"ŽELEZO", "IRON"}; case GOLD_INGOT -> new String[]{"ZLATO", "GOLD"}; case DIAMOND -> new String[]{"DIAMANT", "DIAMOND"}; default -> new String[]{"SMARAGD", "EMERALD"}; };
            int colour = !afford ? MenuPaint.GREY : switch (o.currency) { case GOLD_INGOT -> MenuPaint.GOLD; case DIAMOND -> MenuPaint.TEAL; case EMERALD -> MenuPaint.GREEN; default -> MenuPaint.BLUE; };
            m.button(9 + 3 * i++, 3, colour, shown, o.price + "|~" + cur[0], o.price + "|~" + cur[1], e -> {
                if (count(p, o.currency) < o.price) {
                    eu.theredline.core.Sfx.play(p, eu.theredline.core.Sfx.ERROR, 0.7f, 1f);
                    Lang.msg(p, "bw.shop.need", currency(p, o.currency, o.price));
                    return;
                }
                if (!o.give.apply(p)) {
                    eu.theredline.core.Sfx.play(p, eu.theredline.core.Sfx.ERROR, 0.7f, 1f);
                    return;
                }
                pay(p, o.currency, o.price);
                p.playSound(p.getLocation(), Sound.ENTITY_ITEM_PICKUP, 0.8f, 1.4f);
                open(p, cat);
            });
        }
        m.fill(org.bukkit.Material.BLACK_STAINED_GLASS_PANE);
        p.openInventory(m.getInventory());
    }

    /** The four drives; in a round and in the game lobby. */
    static void drives(Player p, Runnable back) {
        Menu m = Menu.paint(p, eu.theredline.core.PackArt.Theme.SHOP, 5, BwRedline.t(p, "Vyber si motor", "Choose your engine"));
        int[] colours = {MenuPaint.GOLD, MenuPaint.RED, MenuPaint.PURPLE, MenuPaint.GREEN};
        BwRedline.Drive mine = BwRedline.drive(p);
        for (BwRedline.Drive d : BwRedline.Drive.values()) {
            int i = d.ordinal();
            m.tile(i / 2 * 18 + i % 2 * 5, -(i % 2), d == mine ? colours[i] : MenuPaint.GREY, null, BwRedline.icon(p, d, d == mine), d.cs.toUpperCase(), d.en.toUpperCase(), d == mine ? BwRedline.t(p, "tvůj motor", "yours") : "", e -> {
                var bw = eu.theredline.core.RedlineCore.get().bedwars().of(p);
                if (bw != null) bw.redline.choose(p, d);
                eu.theredline.core.Sfx.play(p, eu.theredline.core.Sfx.CLICK, 0.6f, 1.2f);
                drives(p, back);
            });
        }
        if (back != null) m.back(p, back);
        else m.close(p);
        m.fill(Material.BLACK_STAINED_GLASS_PANE);
        p.openInventory(m.getInventory());
    }

    void upgrades(Player p) {
        BwTeam t = bw.teamOf(p);
        BedWars.TeamState s = bw.state(t);
        Menu m = Menu.paint(p, eu.theredline.core.PackArt.Theme.SHOP, 6, Lang.t(p, "bw.upg.title"));
        up(m, p, 0, 3, Material.IRON_SWORD, "bw.upg.sharp", s.sharp ? 1 : 0, 1, new int[]{4}, () -> { s.sharp = true; bw.refreshTeamGear(t); });
        up(m, p, 3, 3, Material.IRON_CHESTPLATE, "bw.upg.prot", s.prot, 4, new int[]{2, 4, 8, 16}, () -> { s.prot++; bw.refreshTeamGear(t); });
        up(m, p, 6, 3, Material.GOLDEN_PICKAXE, "bw.upg.haste", s.haste, 2, new int[]{2, 4}, () -> s.haste++);
        up(m, p, 12, 3, Material.FURNACE, "bw.upg.forge", s.forge, 4, new int[]{2, 4, 6, 8}, () -> s.forge++);
        up(m, p, 15, 3, Material.BEACON, "bw.upg.heal", s.heal ? s.heal2 ? 2 : 1 : 0, 2, new int[]{1, 3}, () -> {
            if (s.heal) s.heal2 = true;
            else s.heal = true;
        });
        up(m, p, 9, 3, Material.FEATHER, "bw.upg.feather", s.feather, 2, new int[]{2, 4}, () -> { s.feather++; bw.refreshTeamGear(t); });
        up(m, p, 18, 5, Material.BLAZE_POWDER, "bw.upg.nitro", s.nitro, 2, new int[]{2, 4}, () -> s.nitro++);
        if (s.bed) up(m, p, 23, 4, Material.SHIELD, "bw.upg.plate", s.armour, BwRedline.MAX_ARMOUR, new int[]{3, 5}, () -> s.armour++);
        else m.button(23, 4, MenuPaint.GREY, Items.make(Material.SHIELD, "<gray>" + Lang.t(p, "bw.upg.plate"), Lang.lines(p, "bw.upg.plate.nobed")), "PANCÍŘ|~BEZ POSTELE", "PLATES|~NO BED", null);
        // traps: up to three wait by the bed, each one goes off once
        Material[] icons = {Material.COBWEB, Material.SPIDER_EYE, Material.INK_SAC, Material.BELL};
        for (int i = 0; i < BwExtras.TRAPS.length; i++) {
            String trap = BwExtras.TRAPS[i];
            int price = BwExtras.TRAP_PRICE[i];
            boolean full = s.traps.size() >= BwExtras.MAX_TRAPS;
            List<String> lore = new ArrayList<>(Lang.lines(p, "bw.trap." + trap + ".desc"));
            lore.add("");
            lore.add(full ? Lang.t(p, "bw.trap.full") : Lang.t(p, "bw.shop.cost", currency(p, Material.DIAMOND, price)));
            String[][] shorts = {{"SÍŤ", "SLOW"}, {"JED", "POISON"}, {"SLEPOTA", "BLIND"}, {"ALARM", "ALARM"}};
            m.button(27 + (i / 2 * 9) + (i % 2 == 0 ? 2 : 5), i % 2 == 0 ? 3 : 4, full ? MenuPaint.GREY : MenuPaint.RED, Items.make(icons[i], "<red><bold>" + Lang.t(p, "bw.trap." + trap), lore),
                    shorts[i][0] + "|~" + price + " DIA", shorts[i][1] + "|~" + price + " DIA", e -> {
                if (s.traps.size() >= BwExtras.MAX_TRAPS) {
                    eu.theredline.core.Sfx.play(p, eu.theredline.core.Sfx.ERROR, 0.7f, 1f);
                    Lang.msg(p, "bw.trap.fullmsg");
                    return;
                }
                if (!pay(p, Material.DIAMOND, price)) {
                    eu.theredline.core.Sfx.play(p, eu.theredline.core.Sfx.ERROR, 0.7f, 1f);
                    Lang.msg(p, "bw.shop.need", currency(p, Material.DIAMOND, price));
                    return;
                }
                bw.extras.addTrap(t, trap);
                bw.teamMessage(t, "bw.upg.bought", eu.theredline.core.Disguise.shown(p), "bw.trap." + trap);
                upgrades(p);
            });
        }
        List<String> queue = new ArrayList<>();
        for (int i = 0; i < BwExtras.MAX_TRAPS; i++)
            queue.add(i < s.traps.size() ? "<white>" + (i + 1) + ". " + Lang.t(p, "bw.trap." + s.traps.get(i)) : "<dark_gray>" + (i + 1) + ". " + Lang.t(p, "bw.trap.empty"));
        m.tag(27, 2, MenuPaint.RED, "PASTI", "TRAPS");
        m.button(45, 9, MenuPaint.GREY, Items.make(Material.TRIPWIRE_HOOK, Lang.t(p, "bw.trap.queue"), queue), null);
        m.fill(org.bukkit.Material.BLACK_STAINED_GLASS_PANE);
        p.openInventory(m.getInventory());
    }

    private boolean stale(Player p, String key, int level) {
        BedWars.TeamState s = bw.state(bw.teamOf(p));
        return level != switch (key) {
            case "bw.upg.sharp" -> s.sharp ? 1 : 0;
            case "bw.upg.prot" -> s.prot;
            case "bw.upg.haste" -> s.haste;
            case "bw.upg.feather" -> s.feather;
            case "bw.upg.forge" -> s.forge;
            case "bw.upg.heal" -> s.heal ? s.heal2 ? 2 : 1 : 0;
            case "bw.upg.plate" -> s.bed ? s.armour : -1;
            default -> s.nitro;
        };
    }

    private void up(Menu m, Player p, int slot, int cols, Material icon, String key, int level, int max, int[] prices, Runnable apply) {
        boolean maxed = level >= max;
        List<String> lore = new ArrayList<>(Lang.lines(p, key + ".desc"));
        lore.add("");
        lore.add(Lang.t(p, "bw.upg.level", level, max));
        lore.add(maxed ? Lang.t(p, "bw.upg.maxed") : Lang.t(p, "bw.shop.cost", currency(p, Material.DIAMOND, prices[level])));
        ItemStack it = Items.make(icon, "<aqua><bold>" + Lang.t(p, key), lore);
        if (level > 0) Items.glow(it);
        String[] n = switch (key) {
            case "bw.upg.sharp" -> new String[]{"MEČE", "SWORDS"};
            case "bw.upg.prot" -> new String[]{"BRNĚNÍ", "ARMOR"};
            case "bw.upg.haste" -> new String[]{"KOPÁNÍ", "MINING"};
            case "bw.upg.feather" -> new String[]{"DOPAD", "FALLING"};
            case "bw.upg.forge" -> new String[]{"KOVÁRNA", "FORGE"};
            case "bw.upg.heal" -> new String[]{"LÉČENÍ", "HEALING"};
            case "bw.upg.plate" -> new String[]{"PANCÍŘ", "PLATES"};
            default -> new String[]{"NITRO", "NITRO"};
        };
        String sub = maxed ? "|~MAX" : "|~" + prices[level] + " DIA";
        m.button(slot, cols, maxed ? MenuPaint.GREEN : MenuPaint.TEAL, it, n[0] + sub, n[1] + sub, e -> {
            // a mate may have bought it (or the bed may be gone) while this menu was open
            if (maxed || stale(p, key, level)) {
                if (!maxed) upgrades(p);
                return;
            }
            if (!pay(p, Material.DIAMOND, prices[level])) {
                eu.theredline.core.Sfx.play(p, eu.theredline.core.Sfx.ERROR, 0.7f, 1f);
                Lang.msg(p, "bw.shop.need", currency(p, Material.DIAMOND, prices[level]));
                return;
            }
            apply.run();
            bw.redline.looks();
            bw.teamMessage(bw.teamOf(p), "bw.upg.bought", eu.theredline.core.Disguise.shown(p), key);
            upgrades(p);
        });
    }
}
