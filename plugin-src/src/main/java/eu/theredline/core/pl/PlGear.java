package eu.theredline.core.pl;

import eu.theredline.core.Items;
import eu.theredline.core.Lang;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Player;
import org.bukkit.inventory.EquipmentSlotGroup;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** The game's own weapons and gadgets: what they are called, how they look and how strong they are. What they do is in {@link PlPowers}. */
enum PlGear {
    // weapons: damage of a hit, knockback level, cooldown of the right click in seconds
    BAT(true, Rarity.COMMON, 3, 2, 0, "Pálka", "Bat", "Každý 4. zásah je homerun: soupeř letí do vzduchu.", "Every 4th hit is a home run: the rival goes flying."),
    DAGGER(true, Rarity.COMMON, 4, 0, 0, "Střepová dýka", "Shard Dagger", "Zásah do zad dá dvojnásobek.", "A stab in the back does double damage."),
    SLING(true, Rarity.COMMON, 2, 0, 1.2, "Prak", "Slingshot", "Pravý klik: kámen, který odhodí. Střelivo nedojde.", "Right click: a stone that knocks back. Never runs out."),
    FROST_AXE(true, Rarity.RARE, 5, 0, 0, "Ledová sekera", "Frost Axe", "Zásah soupeře na 2 sekundy zpomalí.", "A hit slows the rival for 2 seconds."),
    BOOMERANG(true, Rarity.RARE, 3, 0, 5, "Bumerang", "Boomerang", "Pravý klik: letí tam i zpátky a cestou bere soupeře s sebou.", "Right click: flies out and back and hits on both ways."),
    FAN(true, Rarity.RARE, 2, 1, 7, "Větrný vějíř", "Wind Fan", "Pravý klik: poryv odfoukne všechny před tebou. Namířený dolů tě vynese nahoru.", "Right click: a gust blows away everyone in front of you. Aimed down it lifts you up."),
    HOOK(true, Rarity.RARE, 3, 0, 8, "Harpuna", "Harpoon", "Pravý klik: soupeře přitáhne k tobě, blok přitáhne tebe k němu.", "Right click: pulls a rival to you, or you to a block."),
    HAMMER(true, Rarity.EPIC, 6, 1, 12, "Gravitační kladivo", "Gravity Hammer", "Pravý klik: úder do země vyhodí všechny do 5 bloků.", "Right click: a slam throws up everyone within 5 blocks."),
    BLUNDERBUSS(true, Rarity.EPIC, 2, 0, 6, "Hromovnice", "Blunderbuss", "Pravý klik: salva zblízka. Zpětný ráz tě odhodí, dá se s ním i skákat.", "Right click: a blast at close range. The recoil throws you back, use it to jump."),
    STORM_STAFF(true, Rarity.EPIC, 3, 0, 10, "Blesková hůl", "Storm Staff", "Pravý klik: blesk na 22 bloků, přeskočí i na dva další.", "Right click: lightning up to 22 blocks, it jumps to two more rivals."),
    SCYTHE(true, Rarity.LEGENDARY, 7, 0, 9, "Kosa duší", "Soul Scythe", "Každý zásah tě vyléčí o srdíčko. Pravý klik: výpad skrz soupeře.", "Every hit heals you a heart. Right click: a dash through your rivals."),
    HEARTBLADE(true, Rarity.LEGENDARY, 5, 1, 14, "Čepel srdce", "Heartblade", "Sílí s úrovní tvého srdce (+1 za každou). Pravý klik: pulz léčí a odhazuje.", "Grows with your heart's level (+1 for each). Right click: a pulse that heals and pushes."),
    SWAPPER(true, Rarity.LEGENDARY, 2, 0, 16, "Prohazovač", "Swapper", "Pravý klik: vyměníš si místo s hráčem, na kterého míříš.", "Right click: trade places with the player you aim at."),
    // gadgets: how many come at once
    BRIDGE(false, Rarity.COMMON, 0, 0, 1, 2, "Mostomet", "Bridge Launcher", "Pravý klik: před tebou se rozvine 14 bloků mostu.", "Right click: 14 blocks of bridge roll out in front of you."),
    PLATFORM(false, Rarity.COMMON, 0, 0, 1, 1, "Záchranná plošina", "Rescue Platform", "Pravý klik i v pádu: pod nohama ti vznikne plošina na 8 sekund.", "Right click, even while falling: a platform under your feet for 8 seconds."),
    FEATHER(false, Rarity.COMMON, 0, 0, 1, 1, "Pírko", "Feather", "Pravý klik: 7 sekund pomalu padáš.", "Right click: you fall slowly for 7 seconds."),
    FREEZE(false, Rarity.COMMON, 0, 0, 0.6, 2, "Mrazivá koule", "Frost Globe", "Pravý klik: hod, který zmrazí všechny do 3 bloků.", "Right click: a throw that freezes everyone within 3 blocks."),
    HEAL(false, Rarity.COMMON, 0, 0, 1, 1, "Srdcový elixír", "Heart Elixir", "Pravý klik: hned ti vrátí 4 srdíčka.", "Right click: gives you back 4 hearts at once."),
    STICKY(false, Rarity.RARE, 0, 0, 0.8, 2, "Lepkavá bomba", "Sticky Bomb", "Pravý klik: přilepí se a za chvíli vybuchne. Rozbíjí postavené bloky.", "Right click: sticks and soon goes off. Breaks placed blocks."),
    MINE(false, Rarity.RARE, 0, 0, 0.5, 2, "Odpalovací mina", "Launch Mine", "Polož ji na blok. Kdo na ni šlápne, letí. Tebe nechá být.", "Put it on a block. Whoever steps on it takes off. It leaves you alone."),
    CLOAK(false, Rarity.RARE, 0, 0, 1, 1, "Dýmka", "Smoke Bomb", "Pravý klik: na 6 sekund zmizíš a zrychlíš. Prozradí tě zásah.", "Right click: invisible and fast for 6 seconds, until you hit someone."),
    TURRET(false, Rarity.EPIC, 0, 0, 1, 1, "Věžička", "Turret", "Polož ji na blok. 25 sekund odstřeluje soupeře do 14 bloků.", "Put it on a block. For 25 seconds it shoots at rivals within 14 blocks."),
    JETPACK(false, Rarity.EPIC, 0, 0, 3, 1, "Raketový batoh", "Jetpack", "Pravý klik: 2,5 sekundy letíš, kam se díváš.", "Right click: fly where you look for 2.5 seconds."),
    BLACKHOLE(false, Rarity.LEGENDARY, 0, 0, 1, 1, "Černá díra", "Black Hole", "Pravý klik: hod, který na 3 sekundy přitahuje všechny do 9 bloků.", "Right click: a throw that pulls in everyone within 9 blocks for 3 seconds.");

    enum Rarity {
        COMMON("<white>", "běžné", "common"), RARE("<aqua>", "vzácné", "rare"), EPIC("<light_purple>", "epické", "epic"), LEGENDARY("<gold>", "legendární", "legendary");

        final String color, cs, en;

        Rarity(String color, String cs, String en) {
            this.color = color;
            this.cs = cs;
            this.en = en;
        }

        String name(Player p) {
            return color + t(p, cs, en);
        }
    }

    final boolean weapon;
    final Rarity rarity;
    final double damage, cooldown;
    final int knockback, amount;
    final String cs, en, dcs, den;

    PlGear(boolean weapon, Rarity rarity, double damage, int knockback, double cooldown, String cs, String en, String dcs, String den) {
        this(weapon, rarity, damage, knockback, cooldown, 1, cs, en, dcs, den);
    }

    PlGear(boolean weapon, Rarity rarity, double damage, int knockback, double cooldown, int amount, String cs, String en, String dcs, String den) {
        this.weapon = weapon;
        this.rarity = rarity;
        this.damage = damage;
        this.knockback = knockback;
        this.cooldown = cooldown;
        this.amount = amount;
        this.cs = cs;
        this.en = en;
        this.dcs = dcs;
        this.den = den;
    }

    /** Czech or English, as the player reads. */
    static String t(Player p, String cs, String en) {
        return Lang.of(p) == Lang.Language.CS ? cs : en;
    }

    String model() {
        return "pl_" + name().toLowerCase(Locale.ROOT);
    }

    String name(Player p) {
        return rarity.color + t(p, cs, en);
    }

    /** The item for this player, in their language, with the stars of their mastery. */
    ItemStack item(Player p, int stars) {
        List<String> lore = new ArrayList<>();
        lore.add(rarity.name(p) + " <dark_gray>· <gray>" + (weapon ? t(p, "zbraň", "weapon") : t(p, "vychytávka", "gadget")));
        lore.add("");
        lore.addAll(wrap(t(p, dcs, den)));
        if (weapon) {
            lore.add("");
            lore.add("<gray>" + t(p, "Poškození", "Damage") + ": <red>" + (int) damage + (knockback > 0 ? "  <gray>" + t(p, "Odhození", "Knockback") + ": <yellow>" + knockback : ""));
            if (cooldown > 0) lore.add("<gray>" + t(p, "Nabíjení", "Cooldown") + ": <white>" + (cooldown == Math.rint(cooldown) ? String.valueOf((int) cooldown) : String.valueOf(cooldown)) + " s");
        }
        ItemStack it = Items.make(weapon ? Material.IRON_SWORD : Material.PAPER, rarity.color + "<bold>" + t(p, cs, en) + "</bold>" + (stars > 0 ? " <yellow>" + "★".repeat(stars) : ""), lore);
        var meta = it.getItemMeta();
        meta.setItemModel(new NamespacedKey("rlgmng", model()));
        if (weapon) {
            meta.setUnbreakable(true);
            meta.addAttributeModifier(Attribute.ATTACK_DAMAGE, new AttributeModifier(new NamespacedKey("rlgmng", "pl_damage"), damage - 1, AttributeModifier.Operation.ADD_NUMBER, EquipmentSlotGroup.MAINHAND));
            if (knockback > 0) meta.addEnchant(Enchantment.KNOCKBACK, knockback, true);
        }
        meta.setEnchantmentGlintOverride(rarity == Rarity.LEGENDARY);
        // the recharge shows on the item itself, each kind on its own
        if (cooldown > 0) {
            var cd = meta.getUseCooldown();
            cd.setCooldownSeconds((float) cooldown);
            cd.setCooldownGroup(new NamespacedKey("rlgmng", model()));
            meta.setUseCooldown(cd);
        }
        it.setItemMeta(meta);
        if (!weapon) it.setAmount(amount);
        return Items.tag(it, "plg_" + name());
    }

    static PlGear of(ItemStack it) {
        String tag = Items.tag(it);
        if (tag == null || !tag.startsWith("plg_")) return null;
        try {
            return valueOf(tag.substring(4));
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    /** Grey lines of at most 38 letters. */
    static List<String> wrap(String s) {
        List<String> out = new ArrayList<>();
        StringBuilder line = new StringBuilder();
        for (String w : s.split(" ")) {
            if (line.length() + w.length() > 38 && !line.isEmpty()) {
                out.add("<gray>" + line);
                line.setLength(0);
            }
            if (!line.isEmpty()) line.append(' ');
            line.append(w);
        }
        if (!line.isEmpty()) out.add("<gray>" + line);
        return out;
    }
}
