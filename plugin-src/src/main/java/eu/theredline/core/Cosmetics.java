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

    /** Gadgets that were taken out -> the new one of the same rarity their owners have instead. */
    static final Map<String, String> RETIRED_GADGETS = Map.of(
            "leap_feather", "trampoline",
            "party_popper", "bubbles",
            "snowball_blaster", "pie",
            "smoke_bomb", "rain_cloud",
            "boombox", "piano",
            "firework_launcher", "pinata",
            "thunder_wand", "ufo",
            "rocket_ride", "toilet");

    /** The id a saved cosmetic has today (the same one unless it was taken out). */
    static String today(String id) {
        return id == null ? null : RETIRED_GADGETS.getOrDefault(id, RETIRED_MUSIC.getOrDefault(id, id));
    }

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
            simple("trampoline", Kind.GADGET, Rarity.COMMON, Material.SLIME_BLOCK),
            simple("banana", Kind.GADGET, Rarity.COMMON, Material.YELLOW_DYE),
            simple("bubbles", Kind.GADGET, Rarity.COMMON, Material.GLASS_BOTTLE),
            simple("grappling_hook", Kind.GADGET, Rarity.COMMON, Material.TRIPWIRE_HOOK),
            simple("confetti_cannon", Kind.GADGET, Rarity.COMMON, Material.PINK_DYE),
            simple("pie", Kind.GADGET, Rarity.RARE, Material.PUMPKIN_PIE),
            simple("ducklings", Kind.GADGET, Rarity.RARE, Material.EGG),
            simple("spray", Kind.GADGET, Rarity.RARE, Material.RED_DYE),
            simple("beach_ball", Kind.GADGET, Rarity.RARE, Material.SNOWBALL),
            simple("rain_cloud", Kind.GADGET, Rarity.RARE, Material.WATER_BUCKET),
            simple("piano", Kind.GADGET, Rarity.RARE, Material.NOTE_BLOCK),
            simple("paint_blaster", Kind.GADGET, Rarity.EPIC, Material.BRUSH),
            simple("kitty_cannon", Kind.GADGET, Rarity.EPIC, Material.CAT_SPAWN_EGG),
            simple("disco_ball", Kind.GADGET, Rarity.EPIC, Material.AMETHYST_CLUSTER),
            simple("pinata", Kind.GADGET, Rarity.EPIC, Material.PINK_WOOL),
            simple("bowling", Kind.GADGET, Rarity.EPIC, Material.HEAVY_CORE),
            simple("rewind", Kind.GADGET, Rarity.EPIC, Material.CLOCK),
            simple("mushroom", Kind.GADGET, Rarity.EPIC, Material.RED_MUSHROOM),
            simple("black_hole", Kind.GADGET, Rarity.LEGENDARY, Material.CRYING_OBSIDIAN),
            simple("ufo", Kind.GADGET, Rarity.LEGENDARY, Material.BEACON),
            simple("toilet", Kind.GADGET, Rarity.LEGENDARY, Material.QUARTZ_STAIRS),
            simple("portal_gun", Kind.GADGET, Rarity.LEGENDARY, Material.ENDER_EYE),
            simple("paper_plane", Kind.GADGET, Rarity.LEGENDARY, Material.PAPER),
            simple("mirror", Kind.GADGET, Rarity.LEGENDARY, Material.GLASS_PANE),
            // Christmas 2026 - from the Christmas Crate, no longer obtainable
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
            simple("ws_fanfare", Kind.WIN_SOUND, Rarity.COMMON, Material.FEATHER),
            simple("ws_levelup", Kind.WIN_SOUND, Rarity.COMMON, Material.AMETHYST_SHARD),
            simple("ws_bell", Kind.WIN_SOUND, Rarity.RARE, Material.LIGHTNING_ROD),
            simple("ws_totem", Kind.WIN_SOUND, Rarity.RARE, Material.SPYGLASS),
            simple("ws_goat", Kind.WIN_SOUND, Rarity.EPIC, Material.OAK_SAPLING),
            simple("ws_raid", Kind.WIN_SOUND, Rarity.EPIC, Material.MANGROVE_ROOTS),
            simple("ws_dragon", Kind.WIN_SOUND, Rarity.LEGENDARY, Material.CLOCK),
            simple("ws_wither", Kind.WIN_SOUND, Rarity.LEGENDARY, Material.NETHER_STAR),
            simple("ws_melody", Kind.WIN_SOUND, Rarity.RELIC, Material.JUKEBOX),
            simple("ws_depozit", Kind.WIN_SOUND, Rarity.RELIC, Material.GOLD_INGOT),
            simple("ws_rvo", Kind.WIN_SOUND, Rarity.RELIC, Material.REDSTONE),
            simple("ws_8bit", Kind.WIN_SOUND, Rarity.COMMON, Material.SUNFLOWER),
            simple("ws_kazoo", Kind.WIN_SOUND, Rarity.COMMON, Material.YELLOW_DYE),
            simple("ws_boing", Kind.WIN_SOUND, Rarity.COMMON, Material.ENDER_PEARL),
            simple("ws_jingle", Kind.WIN_SOUND, Rarity.RARE, Material.ENDER_EYE),
            simple("ws_airhorn", Kind.WIN_SOUND, Rarity.RARE, Material.BLAZE_POWDER),
            simple("ws_crowd", Kind.WIN_SOUND, Rarity.RARE, Material.ECHO_SHARD),
            simple("ws_angelic", Kind.WIN_SOUND, Rarity.EPIC, Material.PRISMARINE_CRYSTALS),
            simple("ws_chiptune", Kind.WIN_SOUND, Rarity.EPIC, Material.HEART_OF_THE_SEA),
            simple("ws_drop", Kind.WIN_SOUND, Rarity.EPIC, Material.CRYING_OBSIDIAN),
            simple("ws_funk", Kind.WIN_SOUND, Rarity.LEGENDARY, Material.FILLED_MAP),
            simple("ws_hit", Kind.WIN_SOUND, Rarity.LEGENDARY, Material.MUSIC_DISC_PIGSTEP),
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
        return ALL.stream().filter(c -> c.kind() != Kind.VOUCHER && c.kind() != Kind.BADGE && !TEAM.contains(c.id())).toList();
    }

    /** Christmas 2026: their crate is gone and they never drop from the others; whoever has them keeps them. */
    public static final java.util.Set<String> CHRISTMAS = java.util.Set.of("elf_hat", "santa_boots", "jingle_bells", "santa_hat", "xmas_lights",
            "candy_cane_boots", "reindeer_antlers", "candy_swirl", "polar_bear", "present_cannon", "star_topper", "aurora");

    /** Only for the team (Vip.owns): no crate, shop, collection or gift has them, and nobody else sees them in the wardrobe. */
    public static final java.util.Set<String> TEAM = java.util.Set.of("ws_depozit", "ws_rvo");

    /** The team's own ones of a kind; the win sounds only once their recording is in the jar. */
    static List<Cosmetic> ofTeam(Kind k) {
        return ALL.stream().filter(c -> c.kind() == k && TEAM.contains(c.id()) && (k != Kind.WIN_SOUND || Sfx.has("win." + c.id().substring(3)))).toList();
    }

    public static boolean christmas(Cosmetic c) {
        return CHRISTMAS.contains(c.id());
    }

    private Cosmetics() {}

    public static Cosmetic byId(String id) {
        if (id == null) return null;
        for (Cosmetic c : ALL) if (c.id().equals(id)) return c;
        return null;
    }

    public static List<Cosmetic> ofKind(Kind k) {
        return ALL.stream().filter(c -> c.kind() == k && !TEAM.contains(c.id())).toList();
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
        List<Cosmetic> pool = ALL.stream().filter(c -> c.rarity() == pick && !christmas(c) && !TEAM.contains(c.id()) && c.kind() != Kind.BADGE
                && !c.id().equals("vip_90d") && !c.id().equals("vipplus_30d")).toList();
        return pool.get(r.nextInt(pool.size()));
    }
}
