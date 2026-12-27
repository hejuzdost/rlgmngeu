package eu.theredline.core.bb;

import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.World;

import java.util.List;

/** The particles builders can put on their plot: what they are, and the shapes they can make. */
final class BbParticles {
    private BbParticles() {}

    /** @param count how many in one puff, @param spread how far they fly apart, @param speed their own speed */
    record Kind(Material icon, String cs, String en, Particle particle, Object data, int count, double spread, double speed) {}

    enum Shape {
        POINT(Material.SNOWBALL, "Obláček", "Puff"), RING(Material.HEART_OF_THE_SEA, "Kruh", "Ring"), COLUMN(Material.BLAZE_ROD, "Sloup", "Column"),
        SPIRAL(Material.STRING, "Spirála", "Spiral"), AREA(Material.WHITE_CARPET, "Plocha", "Area");

        final Material icon;
        final String cs, en;

        Shape(Material icon, String cs, String en) {
            this.icon = icon;
            this.cs = cs;
            this.en = en;
        }
    }

    /** One source standing on a plot; {@code size} is 0 to 2. */
    record Emitter(Location at, Kind kind, Shape shape, int size) {}

    static final List<Kind> MAGIC = List.of(
            k(Material.RED_DYE, "Srdíčka", "Hearts", Particle.HEART, 1, 0.3), k(Material.NOTE_BLOCK, "Noty", "Notes", Particle.NOTE, 2, 0.3),
            k(Material.BLAZE_POWDER, "Plamínky", "Flames", Particle.FLAME, 3, 0.25), k(Material.SOUL_TORCH, "Modré plameny", "Soul flames", Particle.SOUL_FIRE_FLAME, 3, 0.25),
            k(Material.COPPER_TORCH, "Zelené plameny", "Copper flames", Particle.COPPER_FIRE_FLAME, 3, 0.25), k(Material.CANDLE, "Malé plamínky", "Small flames", Particle.SMALL_FLAME, 3, 0.25),
            k(Material.LAVA_BUCKET, "Lávové jiskry", "Lava sparks", Particle.LAVA, 1, 0.2), k(Material.CAMPFIRE, "Kouř z komína", "Chimney smoke", new Kind(null, null, null, Particle.CAMPFIRE_COSY_SMOKE, null, 1, 0.1, 0.005)),
            k(Material.COAL, "Černý kouř", "Black smoke", Particle.LARGE_SMOKE, 3, 0.25), k(Material.FIREWORK_ROCKET, "Jiskry ohňostroje", "Firework sparks", Particle.FIREWORK, 3, 0.25),
            k(Material.TOTEM_OF_UNDYING, "Totem", "Totem", new Kind(null, null, null, Particle.TOTEM_OF_UNDYING, null, 3, 0.25, 0.15)), k(Material.END_ROD, "Bílé hvězdičky", "White stars", Particle.END_ROD, 2, 0.3),
            k(Material.ENCHANTING_TABLE, "Kouzelná písmena", "Magic letters", new Kind(null, null, null, Particle.ENCHANT, null, 6, 0.4, 0.5)), k(Material.OBSIDIAN, "Portál", "Portal", new Kind(null, null, null, Particle.PORTAL, null, 5, 0.3, 0.4)),
            k(Material.CRYING_OBSIDIAN, "Obrácený portál", "Reverse portal", Particle.REVERSE_PORTAL, 4, 0.25), k(Material.DRAGON_BREATH, "Dračí dech", "Dragon breath", new Kind(null, null, null, Particle.DRAGON_BREATH, 1f, 4, 0.25, 0.01)),
            k(Material.CAULDRON, "Čarodějnice", "Witch magic", Particle.WITCH, 3, 0.3), k(Material.LIGHTNING_ROD, "Elektřina", "Electricity", new Kind(null, null, null, Particle.ELECTRIC_SPARK, null, 4, 0.3, 0.3)),
            k(Material.SCULK, "Duše skulku", "Sculk souls", Particle.SCULK_SOUL, 1, 0.25), k(Material.SOUL_SAND, "Duše", "Souls", Particle.SOUL, 1, 0.25),
            k(Material.IRON_SWORD, "Kritický zásah", "Critical hit", Particle.CRIT, 4, 0.3), k(Material.DIAMOND_SWORD, "Očarovaný zásah", "Enchanted hit", Particle.ENCHANTED_HIT, 4, 0.3),
            k(Material.GLOW_INK_SAC, "Záře", "Glow", Particle.GLOW, 3, 0.3), k(Material.OMINOUS_BOTTLE, "Zlé znamení", "Bad omen", Particle.RAID_OMEN, 2, 0.3));

    static final List<Kind> NATURE = List.of(
            k(Material.CHERRY_LEAVES, "Třešňové květy", "Cherry petals", Particle.CHERRY_LEAVES, 1, 0.5), k(Material.PALE_OAK_LEAVES, "Bledé listí", "Pale leaves", Particle.PALE_OAK_LEAVES, 1, 0.5),
            k(Material.RED_DYE, "Červené listí", "Red leaves", Particle.RED_POPLAR_LEAVES, 1, 0.5), k(Material.ORANGE_DYE, "Oranžové listí", "Orange leaves", Particle.ORANGE_POPLAR_LEAVES, 1, 0.5),
            k(Material.YELLOW_DYE, "Žluté listí", "Yellow leaves", Particle.YELLOW_POPLAR_LEAVES, 1, 0.5), k(Material.FIREFLY_BUSH, "Světlušky", "Fireflies", Particle.FIREFLY, 1, 0.6),
            k(Material.SNOWBALL, "Sněhové vločky", "Snowflakes", Particle.SNOWFLAKE, 3, 0.4), k(Material.WHITE_WOOL, "Mráčky", "Clouds", Particle.CLOUD, 2, 0.3),
            k(Material.EMERALD, "Zelené hvězdičky", "Green sparkles", Particle.HAPPY_VILLAGER, 2, 0.4), k(Material.TNT, "Naštvané mráčky", "Angry clouds", Particle.ANGRY_VILLAGER, 1, 0.3),
            k(Material.WATER_BUCKET, "Kapky vody", "Dripping water", Particle.FALLING_WATER, 2, 0.3), k(Material.MAGMA_BLOCK, "Kapky lávy", "Dripping lava", Particle.FALLING_LAVA, 2, 0.3),
            k(Material.HONEY_BOTTLE, "Kapky medu", "Dripping honey", Particle.FALLING_HONEY, 1, 0.3), k(Material.PURPLE_DYE, "Fialové slzy", "Purple tears", Particle.FALLING_OBSIDIAN_TEAR, 1, 0.3),
            k(Material.PRISMARINE_SHARD, "Vodní tříšť", "Splash", Particle.SPLASH, 6, 0.3), k(Material.PUFFERFISH, "Bublinky", "Bubbles", Particle.BUBBLE_POP, 4, 0.3),
            k(Material.DOLPHIN_SPAWN_EGG, "Delfíní stopa", "Dolphin trail", Particle.DOLPHIN, 5, 0.3), k(Material.CONDUIT, "Mořská síla", "Conduit", Particle.NAUTILUS, 3, 0.4),
            k(Material.INK_SAC, "Inkoust", "Ink", Particle.SQUID_INK, 2, 0.2), k(Material.GLOW_SQUID_SPAWN_EGG, "Svítící inkoust", "Glowing ink", Particle.GLOW_SQUID_INK, 2, 0.2),
            k(Material.SPORE_BLOSSOM, "Zelený pyl", "Green pollen", Particle.SPORE_BLOSSOM_AIR, 2, 0.5), k(Material.CRIMSON_FUNGUS, "Červené spory", "Crimson spores", Particle.CRIMSON_SPORE, 5, 0.5),
            k(Material.WARPED_FUNGUS, "Tyrkysové spory", "Warped spores", Particle.WARPED_SPORE, 5, 0.5), k(Material.GRAY_DYE, "Popel", "Ash", Particle.ASH, 6, 0.6),
            k(Material.BONE_MEAL, "Bílý popel", "White ash", Particle.WHITE_ASH, 6, 0.6), k(Material.HONEYCOMB, "Vosk", "Wax", Particle.WAX_ON, 2, 0.3),
            k(Material.SLIME_BALL, "Kousky slizu", "Slime bits", Particle.ITEM_SLIME, 3, 0.2), k(Material.TURTLE_EGG, "Líhnoucí vejce", "Hatching egg", Particle.EGG_CRACK, 2, 0.3));

    /** Coloured dust in every dye. */
    static final List<Kind> COLOURS = List.of(dust(Material.WHITE_DYE, "Bílý prach", "White dust", 0xFFFFFF), dust(Material.LIGHT_GRAY_DYE, "Světle šedý prach", "Light grey dust", 0xB4B4B4),
            dust(Material.GRAY_DYE, "Šedý prach", "Grey dust", 0x606060), dust(Material.BLACK_DYE, "Černý prach", "Black dust", 0x111111), dust(Material.BROWN_DYE, "Hnědý prach", "Brown dust", 0x8A5128),
            dust(Material.RED_DYE, "Červený prach", "Red dust", 0xE8281E), dust(Material.ORANGE_DYE, "Oranžový prach", "Orange dust", 0xFF8A14), dust(Material.YELLOW_DYE, "Žlutý prach", "Yellow dust", 0xFFE02A),
            dust(Material.LIME_DYE, "Limetkový prach", "Lime dust", 0x86F02A), dust(Material.GREEN_DYE, "Zelený prach", "Green dust", 0x2E8A24), dust(Material.CYAN_DYE, "Tyrkysový prach", "Cyan dust", 0x16B4B4),
            dust(Material.LIGHT_BLUE_DYE, "Světle modrý prach", "Light blue dust", 0x5AC8FF), dust(Material.BLUE_DYE, "Modrý prach", "Blue dust", 0x2A4AE8), dust(Material.PURPLE_DYE, "Fialový prach", "Purple dust", 0x9A3AE0),
            dust(Material.MAGENTA_DYE, "Purpurový prach", "Magenta dust", 0xE046D8), dust(Material.PINK_DYE, "Růžový prach", "Pink dust", 0xFF9AC4),
            shift(Material.MAGMA_CREAM, "Oheň a zlato", "Fire and gold", 0xFF3A14, 0xFFE02A), shift(Material.AMETHYST_SHARD, "Růžová a fialová", "Pink and purple", 0xFF7AC8, 0x6A2AE0),
            shift(Material.DIAMOND, "Led", "Ice", 0xFFFFFF, 0x3AA0FF), shift(Material.EMERALD, "Jedovatá", "Toxic", 0xE0FF2A, 0x1E8A1E));

    private static Kind k(Material icon, String cs, String en, Particle p, int count, double spread) {
        return new Kind(icon, cs, en, p, null, count, spread, 0.01);
    }

    private static Kind k(Material icon, String cs, String en, Kind like) {
        return new Kind(icon, cs, en, like.particle, like.data, like.count, like.spread, like.speed);
    }

    private static Kind dust(Material icon, String cs, String en, int rgb) {
        return new Kind(icon, cs, en, Particle.DUST, new Particle.DustOptions(Color.fromRGB(rgb), 1.3f), 3, 0.25, 0);
    }

    private static Kind shift(Material icon, String cs, String en, int from, int to) {
        return new Kind(icon, cs, en, Particle.DUST_COLOR_TRANSITION, new Particle.DustTransition(Color.fromRGB(from), Color.fromRGB(to), 1.4f), 3, 0.25, 0);
    }

    // ---------------------------------------------------------------- drawing

    private static final double[] RADIUS = {1, 2, 3.5}, HEIGHT = {2, 4, 8};

    /** One puff of a source; {@code tick} counts the puffs, so rings and spirals go round. */
    static void puff(Emitter e, long tick) {
        double r = RADIUS[e.size], h = HEIGHT[e.size], a = tick * 0.35;
        Kind k = e.kind;
        switch (e.shape) {
            case POINT -> spawn(e, 0, 0, 0, k.count + e.size * 2, k.spread * (1 + e.size * 0.8), k.spread * (1 + e.size * 0.8));
            case RING -> {
                int n = 4 + 2 * e.size;
                for (int i = 0; i < n; i++) spawn(e, Math.cos(a + i * Math.PI * 2 / n) * r, 0, Math.sin(a + i * Math.PI * 2 / n) * r, 1, 0.02, 0.02);
            }
            case COLUMN -> {
                for (int i = 0; i <= e.size; i++) spawn(e, 0, h * (i + 0.5) / (e.size + 1), 0, k.count, 0.08, h / (e.size + 1) / 3);
            }
            case SPIRAL -> {
                for (int i = 0; i < 4; i++) {
                    double t = (tick * 4 + i) % 48 / 48.0, w = t * Math.PI * 6;
                    spawn(e, Math.cos(w) * r * 0.6, t * h, Math.sin(w) * r * 0.6, 1, 0.02, 0.02);
                }
            }
            case AREA -> spawn(e, 0, 0, 0, k.count + 3 + e.size * 4, r * 0.75, 0.15);
        }
    }

    private static void spawn(Emitter e, double x, double y, double z, int count, double wide, double high) {
        World w = e.at.getWorld();
        // forced: whoever judges floats further away than particles are normally seen
        w.spawnParticle(e.kind.particle, e.at.getX() + x, e.at.getY() + y, e.at.getZ() + z, count, wide, high, wide, e.kind.speed, e.kind.data, true);
    }
}
