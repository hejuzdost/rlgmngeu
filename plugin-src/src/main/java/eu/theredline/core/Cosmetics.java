package eu.theredline.core;

import org.bukkit.Material;

import java.util.List;
import java.util.Map;
import java.util.Random;

/**
 * Every cosmetic that can drop from the Mystery Crate. Names and descriptions are in the
 * language files (cosmetic.&lt;id&gt; = "Name|Description").
 */
public final class Cosmetics {
    public enum Rarity {
        COMMON("<gray>", 55), RARE("<aqua>", 28), EPIC("<light_purple>", 13), LEGENDARY("<gold>", 4), RELIC("<#ff2a45>", 1);

        public final String color;
        public final int weight;

        Rarity(String color, int weight) {
            this.color = color;
            this.weight = weight;
        }

        /** Rarity label in the reader's language, e.g. "<aqua>Vzácné". */
        public String tag(Lang.Language l) {
            return color + Lang.t(l, "rarity." + name().toLowerCase());
        }
    }

    /** VOUCHER is not worn: VIP for a few days ({@code extra} = days), used up when won. */
    /** Wardrobe discs that were taken out -> what their owners have instead. */
    static final Map<String, String> RETIRED_MUSIC = Map.ofEntries(
            Map.entry("music_cat", "music_oldskool"),
            Map.entry("music_blocks", "music_revelation"),
            Map.entry("music_chirp", "music_start_of_rise"),
            Map.entry("music_far", "music_techno_5"),
            Map.entry("music_mall", "music_night_club"),
            Map.entry("music_mellohi", "music_oldskool"),
            Map.entry("music_stal", "music_revelation"),
            Map.entry("music_strad", "music_start_of_rise"),
            Map.entry("music_wait", "music_techno_5"),
            Map.entry("music_13", "music_glitch_stairs"),
            Map.entry("music_ward", "music_futuristic"),
            Map.entry("music_11", "music_welcome_mix"),
            Map.entry("music_5", "music_space_collisions"),
            Map.entry("music_creator_box", "music_glitch_stairs"),
            Map.entry("music_pigstep", "music_caves"),
            Map.entry("music_otherside", "music_currents"),
            Map.entry("music_relic", "music_simulation_unknown"),
            Map.entry("music_precipice", "music_caves"),
            Map.entry("music_creator", "music_moonlight_sonata"),
            Map.entry("music_tears", "music_bass_future"),
            Map.entry("music_lava_chicken", "music_anti_matter"));

    public enum Kind { HAT, TRAIL, BOOTS, CAPE, MORPH, GADGET, CAGE, BADGE, WIN_SOUND, WIN_ANIM, VOUCHER, MUSIC }

    /**
     * {@code extra}: hats - "model" (3D model from the resource pack) or "vanilla";
     * boots - "RRGGBB|PARTICLE" (the colour is only for players without the pack, the pack draws WearArt);
     * capes and wings - nothing (WearArt draws them); morphs - the mob type.
     */
    public record Cosmetic(String id, Kind kind, Rarity rarity, Material icon, String extra) {
        private String[] text(Lang.Language l) {
            String[] parts = Lang.t(l, "cosmetic." + id).split("\\|", 2);
            return parts.length == 2 ? parts : new String[]{id, ""};
        }

        public String name(Lang.Language l) {
            return text(l)[0];
        }

        public String coloredName(Lang.Language l) {
            return rarity.color + name(l);
        }

        public String desc(Lang.Language l) {
            return text(l)[1];
        }

        public String kindLabel(Lang.Language l) {
            return Lang.t(l, "kind." + kind.name().toLowerCase());
        }

        public boolean hasModel() {
            return kind == Kind.HAT && "model".equals(extra);
        }
    }

    private static Cosmetic hat(String id, Rarity r, Material icon) {
        return new Cosmetic(id, Kind.HAT, r, icon, "model");
    }

    private static Cosmetic boots(String id, Rarity r, String color, String particle) {
        return new Cosmetic(id, Kind.BOOTS, r, Material.LEATHER_BOOTS, color + "|" + particle);
    }

    private static Cosmetic cape(String id, Rarity r, Material icon) {
        return new Cosmetic(id, Kind.CAPE, r, icon, null);
    }

    private static Cosmetic morph(String id, Rarity r, Material icon, String entity) {
        return new Cosmetic(id, Kind.MORPH, r, icon, entity);
    }

    private static Cosmetic simple(String id, Kind k, Rarity r, Material icon) {
        return new Cosmetic(id, k, r, icon, null);
    }

    public static final List<Cosmetic> ALL = List.of(
            // hats (3D models)
            hat("party_hat", Rarity.COMMON, Material.MAGENTA_DYE),
            hat("cat_ears", Rarity.COMMON, Material.ORANGE_DYE),
            hat("chef_hat", Rarity.COMMON, Material.WHITE_WOOL),
            hat("top_hat", Rarity.RARE, Material.BLACK_WOOL),
            hat("witch_hat", Rarity.RARE, Material.PURPLE_WOOL),
            hat("cowboy_hat", Rarity.RARE, Material.BROWN_WOOL),
            hat("headphones", Rarity.RARE, Material.NOTE_BLOCK),
            hat("flower_crown", Rarity.RARE, Material.POPPY),
            hat("ice_crown", Rarity.EPIC, Material.PACKED_ICE),
            hat("viking_helmet", Rarity.EPIC, Material.IRON_HELMET),
            hat("pirate_hat", Rarity.EPIC, Material.BLACK_BANNER),
            hat("devil_horns", Rarity.EPIC, Material.RED_DYE),
            hat("golden_crown", Rarity.LEGENDARY, Material.GOLDEN_HELMET),
            hat("royal_crown", Rarity.LEGENDARY, Material.RED_BANNER),
            hat("halo", Rarity.LEGENDARY, Material.GLOWSTONE_DUST),
            new Cosmetic("dragon_head", Kind.HAT, Rarity.LEGENDARY, Material.DRAGON_HEAD, "vanilla"),
            // trails
            simple("hearts", Kind.TRAIL, Rarity.COMMON, Material.POPPY),
            simple("notes", Kind.TRAIL, Rarity.COMMON, Material.NOTE_BLOCK),
            simple("sparkles", Kind.TRAIL, Rarity.COMMON, Material.EMERALD),
            simple("flames", Kind.TRAIL, Rarity.RARE, Material.BLAZE_POWDER),
            simple("cherry", Kind.TRAIL, Rarity.RARE, Material.CHERRY_LEAVES),
            simple("fireflies", Kind.TRAIL, Rarity.RARE, Material.FIREFLY_BUSH),
            simple("snowflakes", Kind.TRAIL, Rarity.RARE, Material.SNOWBALL),
            simple("soul_flames", Kind.TRAIL, Rarity.EPIC, Material.SOUL_LANTERN),
            simple("enchanted", Kind.TRAIL, Rarity.EPIC, Material.ENCHANTING_TABLE),
            simple("sculk_souls", Kind.TRAIL, Rarity.EPIC, Material.SCULK_CATALYST),
            simple("totem", Kind.TRAIL, Rarity.LEGENDARY, Material.TOTEM_OF_UNDYING),
            simple("redline", Kind.TRAIL, Rarity.LEGENDARY, Material.REDSTONE),
            simple("rainbow", Kind.TRAIL, Rarity.LEGENDARY, Material.PRISMARINE_CRYSTALS),
            // boots (own pixel-art boots from the pack + particles under your feet)
            boots("cloud_boots", Rarity.COMMON, "F4F4F4", "CLOUD"),
            boots("flame_boots", Rarity.RARE, "FF7A1A", "FLAME"),
            boots("frost_boots", Rarity.RARE, "9FE3FF", "SNOWFLAKE"),
            boots("emerald_boots", Rarity.EPIC, "2ECC55", "HAPPY_VILLAGER"),
            boots("ender_boots", Rarity.EPIC, "6A2CA8", "PORTAL"),
            boots("rainbow_boots", Rarity.LEGENDARY, "rainbow", "DUST"),
            boots("slime_boots", Rarity.RARE, "7BD35A", "SLIME"),
            boots("rocket_boots", Rarity.EPIC, "C8CCD2", "ROCKET"),
            // capes and wings (the elytra layer, so they hang and flap like an elytra but can't glide)
            cape("cape_crimson", Rarity.COMMON, Material.RED_BANNER),
            cape("cape_ocean", Rarity.COMMON, Material.BLUE_BANNER),
            cape("cape_checker", Rarity.RARE, Material.WHITE_BANNER),
            cape("cape_royal", Rarity.RARE, Material.PURPLE_BANNER),
            cape("cape_night", Rarity.EPIC, Material.BLACK_BANNER),
            cape("cape_flame", Rarity.EPIC, Material.ORANGE_BANNER),
            cape("cape_redline", Rarity.RELIC, Material.RED_BANNER),
            cape("wings_fairy", Rarity.RARE, Material.PINK_DYE),
            cape("wings_bat", Rarity.RARE, Material.BLACK_DYE),
            cape("wings_angel", Rarity.EPIC, Material.FEATHER),
            cape("wings_butterfly", Rarity.EPIC, Material.ORANGE_DYE),
            cape("wings_demon", Rarity.LEGENDARY, Material.NETHER_WART),
            cape("wings_dragon", Rarity.LEGENDARY, Material.DRAGON_BREATH),
            cape("wings_phoenix", Rarity.LEGENDARY, Material.BLAZE_POWDER),
            cape("wings_cherry", Rarity.RARE, Material.PINK_PETALS),
            cape("wings_ice", Rarity.EPIC, Material.PACKED_ICE),
            cape("wings_storm", Rarity.LEGENDARY, Material.LIGHTNING_ROD),
            // morphs (you turn into a mob)
            morph("pig", Rarity.COMMON, Material.PORKCHOP, "PIG"),
            morph("chicken", Rarity.COMMON, Material.FEATHER, "CHICKEN"),
            morph("cow", Rarity.COMMON, Material.LEATHER, "COW"),
            morph("sheep", Rarity.RARE, Material.PINK_WOOL, "SHEEP"),
            morph("fox", Rarity.RARE, Material.SWEET_BERRIES, "FOX"),
            morph("wolf", Rarity.RARE, Material.BONE, "WOLF"),
            morph("cat", Rarity.RARE, Material.STRING, "CAT"),
            morph("panda", Rarity.RARE, Material.BAMBOO, "PANDA"),
            morph("snow_golem", Rarity.RARE, Material.CARVED_PUMPKIN, "SNOW_GOLEM"),
            morph("bee", Rarity.EPIC, Material.HONEYCOMB, "BEE"),
            morph("axolotl", Rarity.EPIC, Material.AXOLOTL_BUCKET, "AXOLOTL"),
            morph("frog", Rarity.EPIC, Material.SLIME_BALL, "FROG"),
            morph("creeper", Rarity.EPIC, Material.GUNPOWDER, "CREEPER"),
            morph("enderman", Rarity.LEGENDARY, Material.ENDER_PEARL, "ENDERMAN"),
            morph("iron_golem", Rarity.LEGENDARY, Material.IRON_BLOCK, "IRON_GOLEM"),
            // gadgets
            simple("leap_feather", Kind.GADGET, Rarity.COMMON, Material.FEATHER),
            simple("party_popper", Kind.GADGET, Rarity.COMMON, Material.AMETHYST_SHARD),
            simple("snowball_blaster", Kind.GADGET, Rarity.RARE, Material.SNOWBALL),
            simple("paint_blaster", Kind.GADGET, Rarity.EPIC, Material.BRUSH),
            simple("firework_launcher", Kind.GADGET, Rarity.EPIC, Material.FIREWORK_ROCKET),
            simple("thunder_wand", Kind.GADGET, Rarity.LEGENDARY, Material.BLAZE_ROD),
            simple("grappling_hook", Kind.GADGET, Rarity.COMMON, Material.TRIPWIRE_HOOK),
            simple("confetti_cannon", Kind.GADGET, Rarity.COMMON, Material.PINK_DYE),
            simple("boombox", Kind.GADGET, Rarity.RARE, Material.JUKEBOX),
            simple("smoke_bomb", Kind.GADGET, Rarity.RARE, Material.GUNPOWDER),
            simple("kitty_cannon", Kind.GADGET, Rarity.EPIC, Material.CAT_SPAWN_EGG),
            simple("disco_ball", Kind.GADGET, Rarity.EPIC, Material.AMETHYST_CLUSTER),
            simple("rocket_ride", Kind.GADGET, Rarity.LEGENDARY, Material.END_ROD),
            simple("black_hole", Kind.GADGET, Rarity.LEGENDARY, Material.CRYING_OBSIDIAN),
            // Christmas 2026 - only from the Christmas Crate
            hat("elf_hat", Rarity.COMMON, Material.LIME_WOOL),
            boots("santa_boots", Rarity.COMMON, "B3001B", "SNOWFLAKE"),
            simple("jingle_bells", Kind.GADGET, Rarity.COMMON, Material.BELL),
            hat("santa_hat", Rarity.RARE, Material.RED_WOOL),
            simple("xmas_lights", Kind.TRAIL, Rarity.RARE, Material.GLOWSTONE),
            boots("candy_cane_boots", Rarity.RARE, "candycane", "CANDY"),
            hat("reindeer_antlers", Rarity.EPIC, Material.DEAD_BUSH),
            simple("candy_swirl", Kind.TRAIL, Rarity.EPIC, Material.SUGAR),
            morph("polar_bear", Rarity.EPIC, Material.SNOW_BLOCK, "POLAR_BEAR"),
            simple("present_cannon", Kind.GADGET, Rarity.EPIC, Material.RED_SHULKER_BOX),
            hat("star_topper", Rarity.LEGENDARY, Material.NETHER_STAR),
            simple("aurora", Kind.TRAIL, Rarity.LEGENDARY, Material.LIGHT_BLUE_STAINED_GLASS),
            // cages for the start of Pillars ("WALL|ROOF|PARTICLE")
            cage("ice_cage", Rarity.COMMON, Material.LIGHT_BLUE_STAINED_GLASS, "LIGHT_BLUE_STAINED_GLASS|PACKED_ICE|SNOWFLAKE"),
            cage("ruby_cage", Rarity.COMMON, Material.RED_STAINED_GLASS, "RED_STAINED_GLASS|RED_CONCRETE|RUBY"),
            cage("emerald_cage", Rarity.RARE, Material.LIME_STAINED_GLASS, "LIME_STAINED_GLASS|EMERALD_BLOCK|HAPPY_VILLAGER"),
            cage("honey_cage", Rarity.RARE, Material.ORANGE_STAINED_GLASS, "ORANGE_STAINED_GLASS|HONEYCOMB_BLOCK|DRIPPING_HONEY"),
            cage("sakura_cage", Rarity.RARE, Material.PINK_STAINED_GLASS, "PINK_STAINED_GLASS|CHERRY_LEAVES|CHERRY_LEAVES"),
            cage("ender_cage", Rarity.EPIC, Material.PURPLE_STAINED_GLASS, "PURPLE_STAINED_GLASS|PURPUR_BLOCK|PORTAL"),
            cage("lava_cage", Rarity.EPIC, Material.MAGMA_BLOCK, "ORANGE_STAINED_GLASS|MAGMA_BLOCK|LAVA"),
            cage("amethyst_cage", Rarity.EPIC, Material.AMETHYST_BLOCK, "MAGENTA_STAINED_GLASS|AMETHYST_BLOCK|END_ROD"),
            cage("soul_cage", Rarity.LEGENDARY, Material.SOUL_LANTERN, "BLACK_STAINED_GLASS|SOUL_SOIL|SOUL_FIRE_FLAME"),
            cage("rainbow_cage", Rarity.LEGENDARY, Material.PRISMARINE_CRYSTALS, "rainbow|SEA_LANTERN|RAINBOW"),
            cage("redline_cage", Rarity.RELIC, Material.REDSTONE_BLOCK, "RED_STAINED_GLASS|RED_NETHER_BRICKS|REDLINE"),
            // badges after the name (the RLGMNG shield with a pictogram)
            // the winner's sound and animation in the victory show
            // music for the lobby (CC0 electronic tracks from OpenGameArt): extra = sound key | length in seconds
            new Cosmetic("music_oldskool", Kind.MUSIC, Rarity.COMMON, Material.MUSIC_DISC_CAT, "rlgmng:music.oldskool|32"),
            new Cosmetic("music_revelation", Kind.MUSIC, Rarity.COMMON, Material.MUSIC_DISC_FAR, "rlgmng:music.revelation|60"),
            new Cosmetic("music_start_of_rise", Kind.MUSIC, Rarity.COMMON, Material.MUSIC_DISC_MALL, "rlgmng:music.start_of_rise|60"),
            new Cosmetic("music_techno_5", Kind.MUSIC, Rarity.COMMON, Material.MUSIC_DISC_BLOCKS, "rlgmng:music.techno_5|60"),
            new Cosmetic("music_night_club", Kind.MUSIC, Rarity.COMMON, Material.MUSIC_DISC_CHIRP, "rlgmng:music.night_club|60"),
            new Cosmetic("music_glitch_stairs", Kind.MUSIC, Rarity.RARE, Material.MUSIC_DISC_WARD, "rlgmng:music.glitch_stairs|60"),
            new Cosmetic("music_futuristic", Kind.MUSIC, Rarity.RARE, Material.MUSIC_DISC_13, "rlgmng:music.futuristic|51"),
            new Cosmetic("music_welcome_mix", Kind.MUSIC, Rarity.RARE, Material.MUSIC_DISC_STRAD, "rlgmng:music.welcome_mix|60"),
            new Cosmetic("music_space_collisions", Kind.MUSIC, Rarity.RARE, Material.MUSIC_DISC_STAL, "rlgmng:music.space_collisions|60"),
            new Cosmetic("music_caves", Kind.MUSIC, Rarity.EPIC, Material.MUSIC_DISC_RELIC, "rlgmng:music.caves|60"),
            new Cosmetic("music_currents", Kind.MUSIC, Rarity.EPIC, Material.MUSIC_DISC_OTHERSIDE, "rlgmng:music.currents|60"),
            new Cosmetic("music_simulation_unknown", Kind.MUSIC, Rarity.EPIC, Material.MUSIC_DISC_PRECIPICE, "rlgmng:music.simulation_unknown|60"),
            new Cosmetic("music_moonlight_sonata", Kind.MUSIC, Rarity.LEGENDARY, Material.MUSIC_DISC_CREATOR, "rlgmng:music.moonlight_sonata|60"),
            new Cosmetic("music_bass_future", Kind.MUSIC, Rarity.LEGENDARY, Material.MUSIC_DISC_PIGSTEP, "rlgmng:music.bass_future|60"),
            new Cosmetic("music_anti_matter", Kind.MUSIC, Rarity.LEGENDARY, Material.MUSIC_DISC_TEARS, "rlgmng:music.anti_matter|60"),
            // free chiptunes (CC0, Aureolus_Omicron) in the resource pack
            new Cosmetic("music_title_screen", Kind.MUSIC, Rarity.COMMON, Material.NOTE_BLOCK, "rlgmng:music.title_screen|54"),
            new Cosmetic("music_town", Kind.MUSIC, Rarity.COMMON, Material.BELL, "rlgmng:music.town|108"),
            new Cosmetic("music_pavane", Kind.MUSIC, Rarity.RARE, Material.AMETHYST_CLUSTER, "rlgmng:music.pavane|80"),
            new Cosmetic("music_castle", Kind.MUSIC, Rarity.RARE, Material.STONE_BRICKS, "rlgmng:music.castle|80"),
            new Cosmetic("music_rainy_streets", Kind.MUSIC, Rarity.EPIC, Material.BLUE_ICE, "rlgmng:music.rainy_streets|96"),
            new Cosmetic("music_airship", Kind.MUSIC, Rarity.EPIC, Material.FEATHER, "rlgmng:music.airship|92"),
            // the ids are those of the sounds these tracks replaced, so whoever had one keeps a track of the same rarity (see Sfx.FILES)
            simple("ws_fanfare", Kind.WIN_SOUND, Rarity.COMMON, Material.FIREWORK_STAR),
            simple("ws_levelup", Kind.WIN_SOUND, Rarity.COMMON, Material.MUSIC_DISC_MELLOHI),
            simple("ws_bell", Kind.WIN_SOUND, Rarity.RARE, Material.ENDER_EYE),
            simple("ws_totem", Kind.WIN_SOUND, Rarity.RARE, Material.PISTON),
            simple("ws_goat", Kind.WIN_SOUND, Rarity.EPIC, Material.CAKE),
            simple("ws_raid", Kind.WIN_SOUND, Rarity.EPIC, Material.NETHER_STAR),
            simple("ws_dragon", Kind.WIN_SOUND, Rarity.LEGENDARY, Material.MUSIC_DISC_PIGSTEP),
            simple("ws_wither", Kind.WIN_SOUND, Rarity.LEGENDARY, Material.SUSPICIOUS_STEW),
            simple("ws_melody", Kind.WIN_SOUND, Rarity.RELIC, Material.JUKEBOX),
            simple("ws_8bit", Kind.WIN_SOUND, Rarity.COMMON, Material.MUSIC_DISC_STAL),
            simple("ws_kazoo", Kind.WIN_SOUND, Rarity.COMMON, Material.COAL_BLOCK),
            simple("ws_boing", Kind.WIN_SOUND, Rarity.COMMON, Material.SLIME_BALL),
            simple("ws_jingle", Kind.WIN_SOUND, Rarity.RARE, Material.FIREWORK_ROCKET),
            simple("ws_airhorn", Kind.WIN_SOUND, Rarity.RARE, Material.REDSTONE_TORCH),
            simple("ws_crowd", Kind.WIN_SOUND, Rarity.RARE, Material.IRON_SWORD),
            simple("ws_angelic", Kind.WIN_SOUND, Rarity.EPIC, Material.REPEATER),
            simple("ws_chiptune", Kind.WIN_SOUND, Rarity.EPIC, Material.CLOCK),
            simple("ws_drop", Kind.WIN_SOUND, Rarity.EPIC, Material.BLAZE_POWDER),
            simple("ws_funk", Kind.WIN_SOUND, Rarity.LEGENDARY, Material.FEATHER),
            simple("ws_hit", Kind.WIN_SOUND, Rarity.LEGENDARY, Material.LEATHER_BOOTS),
            simple("wa_dance", Kind.WIN_ANIM, Rarity.COMMON, Material.MUSIC_DISC_CAT),
            simple("wa_hearts", Kind.WIN_ANIM, Rarity.COMMON, Material.POPPY),
            simple("wa_fireworks", Kind.WIN_ANIM, Rarity.RARE, Material.FIREWORK_ROCKET),
            simple("wa_rainbow", Kind.WIN_ANIM, Rarity.RARE, Material.PRISMARINE_SHARD),
            simple("wa_lightning", Kind.WIN_ANIM, Rarity.EPIC, Material.LIGHTNING_ROD),
            simple("wa_tnt", Kind.WIN_ANIM, Rarity.EPIC, Material.TNT),
            simple("wa_dragon", Kind.WIN_ANIM, Rarity.LEGENDARY, Material.DRAGON_BREATH),
            simple("wa_redline", Kind.WIN_ANIM, Rarity.RELIC, Material.REDSTONE_BLOCK),
            simple("wa_disco", Kind.WIN_ANIM, Rarity.RARE, Material.SEA_LANTERN),
            simple("wa_ice", Kind.WIN_ANIM, Rarity.RARE, Material.PACKED_ICE),
            simple("wa_portal", Kind.WIN_ANIM, Rarity.RARE, Material.ENDER_PEARL),
            simple("wa_totem", Kind.WIN_ANIM, Rarity.EPIC, Material.TOTEM_OF_UNDYING),
            simple("wa_meteor", Kind.WIN_ANIM, Rarity.EPIC, Material.MAGMA_BLOCK),
            simple("wa_rocket", Kind.WIN_ANIM, Rarity.LEGENDARY, Material.FIREWORK_ROCKET),
            simple("wa_money", Kind.WIN_ANIM, Rarity.LEGENDARY, Material.GOLD_INGOT),
            // VIP for a few days (used up when won)
            new Cosmetic("vip_1d", Kind.VOUCHER, Rarity.LEGENDARY, Material.PAPER, "1"),
            new Cosmetic("vip_3d", Kind.VOUCHER, Rarity.LEGENDARY, Material.PAPER, "3"),
            new Cosmetic("vip_7d", Kind.VOUCHER, Rarity.LEGENDARY, Material.PAPER, "7"),
            new Cosmetic("vip_90d", Kind.VOUCHER, Rarity.RELIC, Material.PAPER, "90"),
            new Cosmetic("vipplus_30d", Kind.VOUCHER, Rarity.RELIC, Material.GOLD_INGOT, "plus:30"),
            // double coins + XP boosts (go to /boost, switched on in the lobby)
            new Cosmetic("boost_15m", Kind.VOUCHER, Rarity.COMMON, Material.EXPERIENCE_BOTTLE, "boost:15"),
            new Cosmetic("boost_30m", Kind.VOUCHER, Rarity.RARE, Material.EXPERIENCE_BOTTLE, "boost:30"),
            new Cosmetic("boost_1h", Kind.VOUCHER, Rarity.EPIC, Material.GLOW_BERRIES, "boost:60"),
            new Cosmetic("boost_10h", Kind.VOUCHER, Rarity.LEGENDARY, Material.GOLDEN_CARROT, "boost:600"),
            new Cosmetic("boost_24h", Kind.VOUCHER, Rarity.RELIC, Material.ENCHANTED_GOLDEN_APPLE, "boost:1440"));

    private static Cosmetic cage(String id, Rarity r, Material icon, String design) {
        return new Cosmetic(id, Kind.CAGE, r, icon, design);
    }

    private static Cosmetic badge(String id, Rarity r, Material icon) {
        return new Cosmetic(id, Kind.BADGE, r, icon, null);
    }

    /** Things you can own (vouchers are used up, so they never count towards a collection). */
    public static List<Cosmetic> collectible() {
        return ALL.stream().filter(c -> c.kind() != Kind.VOUCHER && c.kind() != Kind.BADGE).toList();
    }

    /** Christmas 2026: these never drop from the Mystery or Relic crate. */
    public static final java.util.Set<String> CHRISTMAS = java.util.Set.of("elf_hat", "santa_boots", "jingle_bells", "santa_hat", "xmas_lights",
            "candy_cane_boots", "reindeer_antlers", "candy_swirl", "polar_bear", "present_cannon", "star_topper", "aurora");

    public static boolean christmas(Cosmetic c) {
        return CHRISTMAS.contains(c.id());
    }

    public static List<Cosmetic> christmasAll() {
        return ALL.stream().filter(Cosmetics::christmas).toList();
    }

    /** Chances in % for the Christmas Crate (common, rare, epic, legendary). */
    public static final int[] CHRISTMAS_WEIGHTS = {40, 32, 20, 8};

    /** A Christmas cosmetic: rarity by weight, then one of that rarity. */
    public static Cosmetic rollChristmas(Random r) {
        int n = r.nextInt(100);
        Rarity rarity = Rarity.COMMON;
        for (int i = 0; i < CHRISTMAS_WEIGHTS.length; i++) {
            if (n < CHRISTMAS_WEIGHTS[i]) { rarity = Rarity.values()[i]; break; }
            n -= CHRISTMAS_WEIGHTS[i];
        }
        Rarity pick = rarity;
        List<Cosmetic> pool = christmasAll().stream().filter(c -> c.rarity() == pick).toList();
        return pool.get(r.nextInt(pool.size()));
    }

    private Cosmetics() {}

    public static Cosmetic byId(String id) {
        if (id == null) return null;
        for (Cosmetic c : ALL) if (c.id().equals(id)) return c;
        return null;
    }

    public static List<Cosmetic> ofKind(Kind k) {
        return ALL.stream().filter(c -> c.kind() == k).toList();
    }

    /** Chances in % (common, rare, epic, legendary, relic). The Relic crate has 4x the epic, legendary and relic chance. */
    public static int[] weights(boolean relic) {
        return relic ? new int[]{6, 24, 50, 16, 4} : new int[]{54, 28, 13, 4, 1};
    }

    /** Pick a rarity by weight, then a cosmetic of that rarity. */
    /** VIP for 3 months and VIP+ for a month are a lottery of their own: 1 in 10 000 and 1 in 25 000 a crate. */
    public static final int VIP_ODDS = 10_000, VIP_PLUS_ODDS = 25_000;

    public static Cosmetic roll(Random r, boolean relic) {
        if (r.nextInt(VIP_PLUS_ODDS) == 0) return byId("vipplus_30d");
        if (r.nextInt(VIP_ODDS) == 0) return byId("vip_90d");
        int[] w = weights(relic);
        int n = r.nextInt(100);
        Rarity rarity = Rarity.COMMON;
        for (int i = 0; i < w.length; i++) {
            if (n < w[i]) {
                rarity = Rarity.values()[i];
                break;
            }
            n -= w[i];
        }
        Rarity pick = rarity;
        // the badges are retired (the ranked emblem is shown after the name instead)
        List<Cosmetic> pool = ALL.stream().filter(c -> c.rarity() == pick && !christmas(c) && c.kind() != Kind.BADGE
                && !c.id().equals("vip_90d") && !c.id().equals("vipplus_30d")).toList();
        return pool.get(r.nextInt(pool.size()));
    }
}
