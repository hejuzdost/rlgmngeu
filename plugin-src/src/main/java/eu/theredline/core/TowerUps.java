package eu.theredline.core;

import org.bukkit.Material;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

/**
 * The run upgrades of Roguelike Tower: three to pick from after every floor. Each one really does what it says - the
 * numbers here are the ones {@link TowerGame} uses in its damage, heal and movement code.
 */
final class TowerUps {

    enum Rarity {
        COMMON("Běžné", "Common", "<gray>", Material.LIGHT_GRAY_STAINED_GLASS_PANE),
        RARE("Vzácné", "Rare", "<aqua>", Material.LIGHT_BLUE_STAINED_GLASS_PANE),
        EPIC("Epické", "Epic", "<light_purple>", Material.PURPLE_STAINED_GLASS_PANE),
        LEGENDARY("Legendární", "Legendary", "<gold>", Material.ORANGE_STAINED_GLASS_PANE),
        /** Cursed relics: a big gain with a price. Never rolled; one may replace an offer now and then. */
        CURSED("Prokleté", "Cursed", "<dark_red>", Material.BLACK_STAINED_GLASS_PANE);

        final String cs, en, color;
        final Material pane;

        Rarity(String cs, String en, String color, Material pane) {
            this.cs = cs;
            this.en = en;
            this.color = color;
            this.pane = pane;
        }

        String label(Player p) {
            return color + "<bold>" + (TowerGame.cs(p) ? cs : en).toUpperCase();
        }
    }

    enum Up {
        // ---- common
        HEART(Rarity.COMMON, 5, Material.APPLE, "Silné srdce", "Strong Heart", "+2 srdce maximálního zdraví (a hned je doplní).", "+2 hearts of max health (filled at once)."),
        EDGE(Rarity.COMMON, 5, Material.IRON_SWORD, "Ostří", "Edge", "+10 % poškození na blízko.", "+10% melee damage."),
        HIDE(Rarity.COMMON, 5, Material.LEATHER_CHESTPLATE, "Tvrdá kůže", "Thick Skin", "-6 % přijatého poškození.", "-6% damage taken."),
        SWIFT(Rarity.COMMON, 3, Material.FEATHER, "Lehký krok", "Light Step", "+6 % rychlosti pohybu.", "+6% movement speed."),
        QUIVER(Rarity.COMMON, 3, Material.ARROW, "Toulec", "Quiver", "+12 šípů hned a +3 navíc po každém patře.", "+12 arrows now and +3 more after every floor."),
        STANCE(Rarity.COMMON, 2, Material.IRON_BOOTS, "Pevný postoj", "Steady Stance", "O 25 % menší odhoz od úderů (méně komb).", "25% less knockback from hits (fewer combos)."),
        BOUNTY(Rarity.COMMON, 3, Material.CHEST, "Lovec pokladů", "Treasure Hunter", "+25 % coinů a +50 % střepů ze skrytých truhel.", "+25% coins and +50% shards from hidden chests."),
        MEND(Rarity.COMMON, 3, Material.PAPER, "Obvazy", "Bandages", "Po vyčištění místnosti +3 zdraví navíc.", "+3 health more after clearing a room."),
        GREED(Rarity.COMMON, 3, Material.GOLD_NUGGET, "Zlatá ruka", "Golden Hand", "+10 % coinů z tohoto runu.", "+10% coins from this run."),
        FOCUS(Rarity.COMMON, 5, Material.BOW, "Soustředění", "Focus", "+12 % poškození lukem.", "+12% bow damage."),
        // ---- rare
        VAMP(Rarity.RARE, 3, Material.REDSTONE, "Vampirismus", "Vampirism", "Vyléčí 6 % způsobeného poškození na blízko.", "Heals 6% of the melee damage you deal."),
        CRIT(Rarity.RARE, 3, Material.FLINT, "Kritické zásahy", "Critical Hits", "+10 % šance na zásah za 160 %.", "+10% chance to hit for 160%."),
        FURY(Rarity.RARE, 3, Material.GOLDEN_SWORD, "Smršť", "Flurry", "Každý další zásah do stejného nepřítele bez přerušení +3 % poškození (až 5×).", "Every further hit on the same enemy without a break: +3% damage (up to 5 times)."),
        FIRE(Rarity.RARE, 2, Material.BLAZE_POWDER, "Ohnivé čepele", "Flaming Blades", "Zásahy zapálí nepřítele na 3 s (+2 s za úroveň).", "Hits set enemies on fire for 3 s (+2 s a level)."),
        FROST(Rarity.RARE, 2, Material.SNOWBALL, "Mrazivý úder", "Frost Strike", "25 % šance (+15 %) zpomalit nepřítele na 2 s.", "25% chance (+15%) to slow the enemy for 2 s."),
        VENOM(Rarity.RARE, 2, Material.SPIDER_EYE, "Jedovaté ostří", "Venom Edge", "30 % šance otrávit nepřítele na 3 s.", "30% chance to poison the enemy for 3 s."),
        REGEN(Rarity.RARE, 3, Material.GHAST_TEAR, "Regenerace", "Regeneration", "Každých 6 s +1 zdraví (4 s, 3 s).", "+1 health every 6 s (4 s, 3 s)."),
        THORNS(Rarity.RARE, 3, Material.CACTUS, "Trny", "Thorns", "Vrátí útočníkovi 20 % poškození na blízko.", "Reflects 20% of melee damage to the attacker."),
        JUMP(Rarity.RARE, 1, Material.RABBIT_FOOT, "Dvojitý skok", "Double Jump", "Ve vzduchu znovu stiskni skok.", "Press jump again in the air."),
        DODGE(Rarity.RARE, 3, Material.PHANTOM_MEMBRANE, "Úhyb", "Evasion", "7 % šance, že se rána úplně mine.", "7% chance that a blow misses you completely."),
        SWEEP(Rarity.RARE, 2, Material.IRON_SWORD, "Čistý řez", "Clean Cut", "Zásah zraní i nepřátele hned vedle cíle (35 %, +15 %).", "A hit also wounds enemies right by the target (35%, +15%)."),
        ICE_ARROWS(Rarity.RARE, 1, Material.TIPPED_ARROW, "Ledové šípy", "Ice Arrows", "Zásah šípem nepřítele na 3 s zpomalí.", "Arrow hits slow the enemy for 3 s."),
        // ---- epic
        BOOM(Rarity.EPIC, 2, Material.TNT, "Explozivní šípy", "Explosive Arrows", "Šípy vybuchnou: 5 poškození v okruhu 2,5 bloku (+2).", "Arrows explode: 5 damage within 2.5 blocks (+2)."),
        SHIELD(Rarity.EPIC, 2, Material.SHIELD, "Runový štít", "Rune Shield", "Na začátku každé místnosti 3 srdce štítu (+2).", "3 hearts of shield at the start of every room (+2)."),
        SLAYER(Rarity.EPIC, 2, Material.WITHER_SKELETON_SKULL, "Lovec bossů", "Boss Hunter", "+25 % poškození elitám a bossům.", "+25% damage to elites and bosses."),
        BERSERK(Rarity.EPIC, 1, Material.NETHER_WART, "Krvavé šílenství", "Blood Frenzy", "+30 % poškození, když máš pod polovinou zdraví.", "+30% damage while under half health."),
        CHAIN(Rarity.EPIC, 2, Material.LIGHTNING_ROD, "Řetězový blesk", "Chain Lightning", "Každý 4. zásah přeskočí na 2 blízké nepřátele (4 poškození).", "Every 4th hit jumps to 2 nearby enemies (4 damage)."),
        SECOND(Rarity.EPIC, 1, Material.GOLDEN_APPLE, "Druhý dech", "Second Wind", "Jednou za patro tě smrtelná rána nechá na 2 srdcích.", "Once a floor a deadly blow leaves you on 2 hearts."),
        GIANT(Rarity.EPIC, 1, Material.GOLDEN_CARROT, "Obr", "Giant", "+6 srdcí, ale o 6 % pomalejší.", "+6 hearts, but 6% slower."),
        GLASS(Rarity.EPIC, 1, Material.GLASS, "Skleněný kanón", "Glass Cannon", "+35 % poškození, ale -4 srdce.", "+35% damage, but -4 hearts."),
        EXECUTE(Rarity.EPIC, 1, Material.IRON_AXE, "Popravčí", "Executioner", "+50 % poškození nepřátelům pod 20 % zdraví.", "+50% damage to enemies under 20% health."),
        // ---- legendary
        PHOENIX(Rarity.LEGENDARY, 1, Material.TOTEM_OF_UNDYING, "Fénix", "Phoenix", "Jednou za run vstaneš z mrtvých s plným zdravím a ohnivou vlnou.", "Once a run you rise again at full health in a wave of fire."),
        STORM(Rarity.LEGENDARY, 1, Material.TRIDENT, "Pán bouře", "Storm Lord", "Kritický zásah sešle blesk (6 poškození kolem cíle).", "Critical hits call lightning (6 damage around the target)."),
        LORD(Rarity.LEGENDARY, 1, Material.REDSTONE_BLOCK, "Upíří lord", "Vampire Lord", "Léčíš se 12 % poškození; přebytek se mění ve štít (max 4 srdce).", "Heal 12% of damage dealt; the excess becomes shield (max 4 hearts)."),
        AEGIS(Rarity.LEGENDARY, 1, Material.NETHERITE_CHESTPLATE, "Egida", "Aegis", "Odolnost I napořád a 4 s nesmrtelnosti na začátku místnosti.", "Resistance I for good and 4 s of immunity when a room starts."),
        MIDAS(Rarity.LEGENDARY, 1, Material.GOLD_BLOCK, "Midasův dotek", "Midas Touch", "+40 % coinů a každé zabití tě vyléčí o 1 srdce.", "+40% coins and every kill heals 1 heart."),
        // ---- cursed relics
        BLOOD_PACT(Rarity.CURSED, 1, Material.WITHER_ROSE, "Krvavý pakt", "Blood Pact", "+50 % poškození na blízko, ale každé patro tě stojí 1 srdce (max 5).", "+50% melee damage, but every floor costs you 1 heart (max 5)."),
        GREED_CROWN(Rarity.CURSED, 1, Material.GOLDEN_HELMET, "Chamtivá koruna", "Crown of Greed", "Dvojnásob coinů a střepů z runu, ale nepřátelé tě zraní o 25 % víc.", "Double coins and shards from the run, but enemies hurt you 25% more."),
        SHADOW_CLOAK(Rarity.CURSED, 1, Material.ECHO_SHARD, "Stínový plášť", "Shadow Cloak", "+25 % rychlosti a 15 % šance na úhyb, ale po místnosti se nevyléčíš.", "+25% speed and 15% dodge chance, but no healing after rooms."),
        STORM_EYE(Rarity.CURSED, 1, Material.ENDER_EYE, "Oko bouře", "Eye of the Storm", "+40 % šance na kritický zásah, ale přijímáš o 30 % víc poškození.", "+40% critical hit chance, but you take 30% more damage.");

        final Rarity rarity;
        final int max;
        final Material icon;
        final String cs, en, dcs, den;

        Up(Rarity rarity, int max, Material icon, String cs, String en, String dcs, String den) {
            this.rarity = rarity;
            this.max = max;
            this.icon = icon;
            this.cs = cs;
            this.en = en;
            this.dcs = dcs;
            this.den = den;
        }

        String name(Player p) {
            return TowerGame.cs(p) ? cs : en;
        }

        String desc(Player p) {
            return TowerGame.cs(p) ? dcs : den;
        }
    }

    /** Two upgrades that work better together. */
    record Synergy(Up a, Up b, String cs, String en, String dcs, String den) {
        boolean has(Map<Up, Integer> ups) {
            return ups.getOrDefault(a, 0) > 0 && ups.getOrDefault(b, 0) > 0;
        }

        String name(Player p) {
            return TowerGame.cs(p) ? cs : en;
        }

        String desc(Player p) {
            return TowerGame.cs(p) ? dcs : den;
        }
    }

    static final List<Synergy> SYNERGIES = List.of(
            new Synergy(Up.FIRE, Up.VENOM, "Spalující jed", "Searing Venom", "Hořící a otrávení nepřátelé dostanou +25 % poškození.", "Burning, poisoned enemies take +25% damage."),
            new Synergy(Up.FROST, Up.BOOM, "Roztříštění", "Shatter", "Výbuchy na zpomalené nepřátele dávají 150 %.", "Explosions deal 150% to slowed enemies."),
            new Synergy(Up.CRIT, Up.VAMP, "Krvavý kritik", "Blood Critic", "Kritické zásahy léčí dvojnásob.", "Critical hits heal double."),
            new Synergy(Up.THORNS, Up.HIDE, "Ježek", "Hedgehog", "Trny vracejí dvojnásob.", "Thorns reflect double."),
            new Synergy(Up.CHAIN, Up.STORM, "Supravodič", "Superconductor", "Řetězový blesk zasáhne o 2 nepřátele víc.", "Chain lightning hits 2 more enemies."),
            new Synergy(Up.REGEN, Up.MEND, "Bylinkář", "Herbalist", "Léčení po místnosti je dvojnásobné.", "Healing after a room is doubled."));

    static boolean synergy(Map<Up, Integer> ups, Up a, Up b) {
        return ups.getOrDefault(a, 0) > 0 && ups.getOrDefault(b, 0) > 0;
    }

    /**
     * Three different upgrades the player can still take. {@code luck} 0..4 moves the odds to the better rarities,
     * {@code boss} is the pick after a boss (no commons, much better odds), {@code minRarity} for reward rooms.
     */
    static List<Up> offer(Random r, Map<Up, Integer> owned, int luck, boolean boss, Rarity minRarity, int floor) {
        List<Up> out = new ArrayList<>();
        for (int slot = 0; slot < 3; slot++) {
            for (int attempt = 0; attempt < 40; attempt++) {
                Rarity want = roll(r, luck, boss, floor);
                if (want.ordinal() < minRarity.ordinal()) want = minRarity;
                List<Up> pool = new ArrayList<>();
                for (Up u : Up.values())
                    if (u.rarity == want && u.rarity != Rarity.CURSED && owned.getOrDefault(u, 0) < u.max && !out.contains(u)) pool.add(u);
                if (pool.isEmpty()) continue;
                out.add(pool.get(r.nextInt(pool.size())));
                break;
            }
        }
        // everything taken (a very long run): fill with whatever is left
        if (out.size() < 3) for (Up u : Up.values()) if (out.size() < 3 && u.rarity != Rarity.CURSED && owned.getOrDefault(u, 0) < u.max && !out.contains(u)) out.add(u);
        // now and then (from the third floor) a cursed relic tempts in place of the last one
        if (floor >= 3 && out.size() == 3 && r.nextDouble() < 0.15) {
            List<Up> cursed = new ArrayList<>();
            for (Up u : Up.values()) if (u.rarity == Rarity.CURSED && owned.getOrDefault(u, 0) < u.max) cursed.add(u);
            if (!cursed.isEmpty()) out.set(2, cursed.get(r.nextInt(cursed.size())));
        }
        return out;
    }

    private static Rarity roll(Random r, int luck, boolean boss, int floor) {
        double[] w = boss ? new double[]{0, 45, 38, 17} : new double[]{62, 27, 9, 2};
        // legendaries only from the first boss on (or after one)
        if (floor < 5 && !boss) w[3] = 0;
        w[0] = Math.max(0, w[0] - luck * 5);
        w[1] += luck * 2;
        w[2] += luck * 2;
        w[3] += luck * 1;
        double sum = 0;
        for (double v : w) sum += v;
        double x = r.nextDouble() * sum;
        for (int i = 0; i < 4; i++) {
            x -= w[i];
            if (x < 0) return Rarity.values()[i];
        }
        return Rarity.COMMON;
    }

    static Map<Up, Integer> empty() {
        return new EnumMap<>(Up.class);
    }
}
