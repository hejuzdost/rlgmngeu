package eu.theredline.core.pl;

import eu.theredline.core.Items;
import org.bukkit.Color;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.LeatherArmorMeta;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Random;

import static eu.theredline.core.pl.PlGear.t;

/**
 * What the island's heart sends. Unlike in other pillars games it isn't pure luck: the player says what they want next
 * ({@link Focus}, key F), and the level of their heart decides how rare it is.
 */
final class PlLoot {
    private PlLoot() {}

    enum Focus {
        BUILD("▣", "<yellow>", "Stavba", "Build"), FIGHT("⚔", "<red>", "Boj", "Fight"), TRICK("✦", "<aqua>", "Triky", "Tricks");

        final String icon, color, cs, en;

        Focus(String icon, String color, String cs, String en) {
            this.icon = icon;
            this.color = color;
            this.cs = cs;
            this.en = en;
        }

        Focus next() {
            return values()[(ordinal() + 1) % values().length];
        }
    }

    /** The lucky blocks: how good what falls out is, and how often it goes wrong (in %). */
    enum Lucky {
        COMMON("pl_lucky", 28, "<yellow>", "Lucky Block", "Lucky Block"),
        SUPER("pl_lucky_super", 18, "<aqua>", "Super Lucky Block", "Super Lucky Block"),
        LEGEND("pl_lucky_legend", 0, "<red>", "Legendární Lucky Block", "Legendary Lucky Block"),
        CURSED("pl_lucky_cursed", 50, "<dark_purple>", "Prokletý Lucky Block", "Cursed Lucky Block");

        final String model, color, cs, en;
        final int bad;

        Lucky(String model, int bad, String color, String cs, String en) {
            this.model = model;
            this.bad = bad;
            this.color = color;
            this.cs = cs;
            this.en = en;
        }

        ItemStack item(Player p) {
            List<String> lore = new ArrayList<>(PlGear.wrap(switch (this) {
                case COMMON -> t(p, "Polož ho a jednou do něj praští. Většinou tě obdaruje, občas vypeče.", "Place it and hit it once. Mostly a present, sometimes a prank.");
                case SUPER -> t(p, "Vzácnější věci a míň smůly.", "Rarer things and less bad luck.");
                case LEGEND -> t(p, "Vždycky něco velkého, nikdy smůla.", "Always something big, never bad luck.");
                case CURSED -> t(p, "Půl na půl: legendární odměna, nebo pořádný průšvih.", "Fifty-fifty: a legendary reward or real trouble.");
            }));
            // (a barrier is the one block that is see-through, so the model drawn in its place shows)
            ItemStack it = Items.make(Material.BARRIER, color + "<bold>" + t(p, cs, en), lore);
            var meta = it.getItemMeta();
            meta.setItemModel(new NamespacedKey("rlgmng", model));
            it.setItemMeta(meta);
            return Items.tag(it, "pll_" + name());
        }

        static Lucky of(ItemStack it) {
            String tag = Items.tag(it);
            return tag != null && tag.startsWith("pll_") ? valueOf(tag.substring(4)) : null;
        }
    }

    /** One delivery: what it is called on the screen, its rarity and the things. */
    record Drop(String name, PlGear.Rarity rarity, ItemStack... items) {}

    /** Common, rare, epic, legendary (in %) for heart levels 1-5. */
    static final int[][] ODDS = {{70, 25, 5, 0}, {55, 33, 11, 1}, {40, 37, 19, 4}, {27, 37, 27, 9}, {15, 34, 35, 16}};

    static final Material[] WOOL = {Material.RED_WOOL, Material.ORANGE_WOOL, Material.YELLOW_WOOL, Material.LIME_WOOL, Material.GREEN_WOOL, Material.CYAN_WOOL, Material.LIGHT_BLUE_WOOL, Material.BLUE_WOOL,
            Material.PURPLE_WOOL, Material.MAGENTA_WOOL, Material.PINK_WOOL, Material.WHITE_WOOL};
    /** The same colours in chat and as leather. */
    static final String[] COLOR = {"<#ff5555>", "<#ff9d3a>", "<#ffe14d>", "<#8cf05a>", "<#3fa648>", "<#2fb9b4>", "<#74d0ff>", "<#5b78ff>", "<#a55cff>", "<#ff6be0>", "<#ffa3c4>", "<#ffffff>"};
    private static final int[] DYE = {0xB02E26, 0xF9801D, 0xFED83D, 0x80C71F, 0x5E7C16, 0x169C9C, 0x3AB3DA, 0x3C44AA, 0x8932B8, 0xC74EBD, 0xF38BAA, 0xF9FFFE};

    static PlGear.Rarity roll(Random r, int level) {
        int[] o = ODDS[Math.max(1, Math.min(5, level)) - 1];
        int n = r.nextInt(100);
        for (int i = 0; i < 4; i++) if ((n -= o[i]) < 0) return PlGear.Rarity.values()[i];
        return PlGear.Rarity.COMMON;
    }

    /** Who gets it: their language, colour, what they carry already and their mastery of a weapon. */
    record For(Player p, int spot, java.util.function.ToIntFunction<PlGear> stars) {
        boolean has(PlGear g) {
            for (ItemStack it : p.getInventory().getContents()) if (PlGear.of(it) == g) return true;
            return false;
        }

        Drop gear(PlGear g) {
            return new Drop(t(p, g.cs, g.en) + (g.amount > 1 && !g.weapon ? " ×" + g.amount : ""), g.rarity, g.item(p, stars.applyAsInt(g)));
        }

        Drop thing(PlGear.Rarity r, Material m, int n, String cs, String en) {
            return new Drop(t(p, cs, en) + (n > 1 ? " ×" + n : ""), r, new ItemStack(m, n));
        }

        ItemStack wool(int n) {
            return new ItemStack(WOOL[spot], n);
        }
    }

    static Drop of(Random r, Focus focus, PlGear.Rarity rarity, For f) {
        return switch (focus) {
            case BUILD -> build(r, rarity, f);
            case FIGHT -> fight(r, rarity, f);
            case TRICK -> trick(r, rarity, f);
        };
    }

    /** Blocks, ways across and armour. */
    private static Drop build(Random r, PlGear.Rarity q, For f) {
        Player p = f.p;
        return switch (q) {
            case COMMON -> switch (r.nextInt(5)) {
                case 0 -> f.gear(PlGear.BRIDGE);
                case 1 -> f.gear(PlGear.PLATFORM);
                case 2 -> armour(r, f, "LEATHER", q);
                case 3 -> f.thing(q, Material.COOKED_BEEF, 4, "Steaky", "Steaks");
                default -> new Drop(t(p, "Hromada bloků", "A pile of blocks") + " ×24", q, f.wool(24));
            };
            case RARE -> switch (r.nextInt(5)) {
                case 0 -> new Drop(t(p, "Mostomety a bloky", "Bridge launchers and blocks"), q, f.gear(PlGear.BRIDGE).items[0], f.wool(16));
                case 1 -> f.thing(q, Material.WATER_BUCKET, 1, "Kbelík vody", "Water bucket");
                case 2 -> new Drop(t(p, "Slizové bloky a žebříky", "Slime blocks and ladders"), q, new ItemStack(Material.SLIME_BLOCK, 4), new ItemStack(Material.LADDER, 8));
                default -> armour(r, f, "CHAINMAIL", q);
            };
            case EPIC -> switch (r.nextInt(4)) {
                case 0 -> new Drop(t(p, "Pevné kameny", "Solid stone") + " ×12", q, new ItemStack(Material.END_STONE, 12));
                case 1 -> f.gear(PlGear.JETPACK);
                default -> armour(r, f, "IRON", q);
            };
            case LEGENDARY -> r.nextInt(4) == 0 ? new Drop(t(p, "Zlatá jablka a bloky", "Golden apples and blocks"), q, new ItemStack(Material.GOLDEN_APPLE, 3), f.wool(48)) : armour(r, f, "DIAMOND", q);
        };
    }

    /** Weapons; one the player carries already isn't sent again. */
    private static Drop fight(Random r, PlGear.Rarity q, For f) {
        Player p = f.p;
        List<PlGear> fresh = new ArrayList<>();
        for (PlGear g : PlGear.values()) if (g.weapon && g.rarity == q && !f.has(g)) fresh.add(g);
        int other = switch (q) {
            case COMMON -> 30;
            case RARE -> 25;
            default -> 12;
        };
        if (!fresh.isEmpty() && r.nextInt(100) >= other) return f.gear(fresh.get(r.nextInt(fresh.size())));
        return switch (q) {
            case COMMON -> p.getInventory().contains(Material.BOW) || p.getInventory().contains(Material.CROSSBOW) ? f.thing(q, Material.ARROW, 8, "Šípy", "Arrows")
                    : r.nextBoolean() ? new Drop(t(p, "Luk a šípy", "Bow and arrows"), q, new ItemStack(Material.BOW), new ItemStack(Material.ARROW, 6)) : f.thing(q, Material.SNOWBALL, 12, "Sněhové koule", "Snowballs");
            case RARE -> r.nextBoolean() ? new Drop(t(p, "Kuše a šípy", "Crossbow and arrows"), q, new ItemStack(Material.CROSSBOW), new ItemStack(Material.ARROW, 10)) : new Drop(t(p, "Štít", "Shield"), q, new ItemStack(Material.SHIELD));
            case EPIC -> new Drop(t(p, "Odrážecí luk", "Punch bow"), q, bow(), new ItemStack(Material.ARROW, 10));
            case LEGENDARY -> f.thing(q, Material.GOLDEN_APPLE, 3, "Zlatá jablka", "Golden apples");
        };
    }

    private static Drop trick(Random r, PlGear.Rarity q, For f) {
        Player p = f.p;
        if (r.nextInt(100) < 22) {
            Lucky l = q == PlGear.Rarity.LEGENDARY ? Lucky.LEGEND : q == PlGear.Rarity.EPIC ? r.nextBoolean() ? Lucky.CURSED : Lucky.SUPER : q == PlGear.Rarity.RARE ? Lucky.SUPER : Lucky.COMMON;
            return new Drop(t(p, l.cs, l.en), q, l.item(p));
        }
        List<PlGear> fit = new ArrayList<>();
        for (PlGear g : PlGear.values()) if (!g.weapon && g.rarity == q && g != PlGear.BRIDGE && g != PlGear.JETPACK) fit.add(g);
        if (q == PlGear.Rarity.EPIC) fit.add(PlGear.JETPACK);
        int n = r.nextInt(fit.size() + 1);
        if (n < fit.size()) return f.gear(fit.get(n));
        return switch (q) {
            case COMMON -> f.thing(q, Material.WIND_CHARGE, 4, "Větrné náboje", "Wind charges");
            case RARE -> f.thing(q, Material.ENDER_PEARL, 1, "Ender perla", "Ender pearl");
            case EPIC -> f.thing(q, Material.ENDER_PEARL, 3, "Ender perly", "Ender pearls");
            case LEGENDARY -> new Drop(t(p, "Arzenál triků", "Bag of tricks"), q, PlGear.JETPACK.item(p, 0), PlGear.TURRET.item(p, 0), new ItemStack(Material.ENDER_PEARL, 2));
        };
    }

    /** A piece the player is missing if there is one; leather comes in the colour of their island. */
    private static Drop armour(Random r, For f, String kind, PlGear.Rarity q) {
        String[] parts = {"HELMET", "CHESTPLATE", "LEGGINGS", "BOOTS"};
        ItemStack[] worn = {f.p.getInventory().getHelmet(), f.p.getInventory().getChestplate(), f.p.getInventory().getLeggings(), f.p.getInventory().getBoots()};
        List<Integer> better = new ArrayList<>();
        for (int i = 0; i < 4; i++) if (worn[i] == null || tier(worn[i].getType()) < tier(Material.valueOf(kind + "_" + parts[i]))) better.add(i);
        // nothing to improve: something to heal with instead
        if (better.isEmpty()) return f.thing(q, Material.GOLDEN_APPLE, 1 + q.ordinal() / 2, "Zlaté jablko", "Golden apple");
        int i = better.get(r.nextInt(better.size()));
        ItemStack it = new ItemStack(Material.valueOf(kind + "_" + parts[i]));
        if (it.getItemMeta() instanceof LeatherArmorMeta m) {
            m.setColor(Color.fromRGB(DYE[f.spot]));
            it.setItemMeta(m);
        }
        String[] cs = {"helma", "zbroj", "kalhoty", "boty"}, en = {"helmet", "chestplate", "leggings", "boots"};
        String k = switch (kind) {
            case "LEATHER" -> t(f.p, "Kožená", "Leather");
            case "CHAINMAIL" -> t(f.p, "Kroužková", "Chainmail");
            case "IRON" -> t(f.p, "Železná", "Iron");
            default -> t(f.p, "Diamantová", "Diamond");
        };
        // (Czech: "Kožené kalhoty", "Kožené boty")
        if (i >= 2 && k.endsWith("á")) k = k.substring(0, k.length() - 1) + "é";
        return new Drop(k + " " + t(f.p, cs[i], en[i]), q, it);
    }

    static int tier(Material m) {
        String n = m.name();
        return n.startsWith("LEATHER") ? 1 : n.startsWith("CHAINMAIL") || n.startsWith("GOLDEN") ? 2 : n.startsWith("IRON") ? 3 : n.startsWith("DIAMOND") ? 4 : 0;
    }

    /** 0-3 for a helmet, chestplate, leggings, boots, else -1. */
    static int slot(ItemStack it) {
        String n = it.getType().name().toUpperCase(Locale.ROOT);
        return n.endsWith("_HELMET") ? 0 : n.endsWith("_CHESTPLATE") ? 1 : n.endsWith("_LEGGINGS") ? 2 : n.endsWith("_BOOTS") ? 3 : -1;
    }

    static ItemStack bow() {
        ItemStack b = new ItemStack(Material.BOW);
        var meta = b.getItemMeta();
        meta.addEnchant(Enchantment.PUNCH, 1, true);
        meta.addEnchant(Enchantment.POWER, 1, true);
        b.setItemMeta(meta);
        return b;
    }
}
