package eu.theredline.core;

import org.bukkit.Material;
import org.bukkit.Particle;

import java.util.List;

/**
 * What can be bought for Bublina: skins (the same ball in other block textures, see {@link DecorModels}), the hats
 * of the cosmetics on top of her, and a trail behind her. Bought for good with coins, seen by everyone near.
 */
final class BubbleLook {
    record Skin(String id, long price, String body, String tuft) {
        String model() {
            return id.equals(DEFAULT) ? "bublina_ball" : "bublina_ball_" + id;
        }

        /** The same ball without a face, for when the face is a display of its own. */
        String bodyModel() {
            return "bublina_body_" + id;
        }
    }

    record Hat(String id, long price) {}

    record Trail(String id, long price, Particle particle, Material icon) {}

    static final String DEFAULT = "purple";
    /** The skin only VIP+ can wear (price -2 in the list). */
    static final String VIP_SKIN = "royal";

    static final List<Skin> SKINS = List.of(
            new Skin(DEFAULT, 0, "block/purple_concrete", "block/magenta_concrete"),
            new Skin("pink", 500, "block/pink_concrete", "block/white_concrete"),
            new Skin("mint", 500, "block/lime_concrete", "block/green_concrete"),
            new Skin("sky", 500, "block/light_blue_concrete", "block/blue_concrete"),
            new Skin("sun", 500, "block/yellow_concrete", "block/orange_concrete"),
            new Skin("fire", 750, "block/red_concrete", "block/orange_concrete"),
            new Skin("ice", 1000, "block/packed_ice", "block/light_blue_concrete"),
            new Skin("melon", 1000, "block/melon_side", "block/lime_concrete"),
            new Skin("pumpkin", 1000, "block/pumpkin_side", "block/green_concrete"),
            new Skin("slime", 1500, "block/slime_block", "block/lime_concrete"),
            new Skin("tnt", 1500, "block/tnt_side", "block/white_concrete"),
            new Skin("lava", 2000, "block/magma", "block/orange_concrete"),
            new Skin("gold", 2500, "block/gold_block", "block/yellow_concrete"),
            new Skin("ender", 3000, "block/crying_obsidian", "block/magenta_concrete"),
            new Skin("diamond", 3000, "block/diamond_block", "block/cyan_concrete"),
            new Skin("netherite", 4000, "block/netherite_block", "block/gold_block"),
            // VIP+ only
            new Skin(VIP_SKIN, -2, "block/raw_gold_block", "block/red_concrete"),
            // only for finishing chapters of her story
            new Skin("hero", -1, "block/iron_block", "block/gold_block"),
            new Skin("nether", -1, "block/nether_wart_block", "block/shroomlight"),
            new Skin("dragon", -1, "block/dragon_egg", "block/amethyst_block"));

    static final List<Hat> HATS = List.of(
            new Hat("party_hat", 500), new Hat("cat_ears", 500), new Hat("chef_hat", 500),
            new Hat("top_hat", 1000), new Hat("witch_hat", 1000), new Hat("cowboy_hat", 1000), new Hat("flower_crown", 1000),
            new Hat("viking_helmet", 2000), new Hat("pirate_hat", 2000), new Hat("devil_horns", 2000), new Hat("ice_crown", 2000),
            new Hat("golden_crown", 4000), new Hat("royal_crown", 4000), new Hat("halo", 4000));

    static final List<Trail> TRAILS = List.of(
            new Trail("sparks", 300, Particle.CRIT, Material.FLINT),
            new Trail("hearts", 500, Particle.HEART, Material.POPPY),
            new Trail("notes", 500, Particle.NOTE, Material.NOTE_BLOCK),
            new Trail("clover", 500, Particle.HAPPY_VILLAGER, Material.LIME_DYE),
            new Trail("bubbles", 750, Particle.BUBBLE_POP, Material.HEART_OF_THE_SEA),
            new Trail("snow", 750, Particle.SNOWFLAKE, Material.SNOWBALL),
            new Trail("petals", 1000, Particle.CHERRY_LEAVES, Material.PINK_PETALS),
            new Trail("magic", 1000, Particle.ENCHANT, Material.ENCHANTING_TABLE),
            new Trail("flame", 1500, Particle.FLAME, Material.BLAZE_POWDER),
            new Trail("soul", 1500, Particle.SOUL_FIRE_FLAME, Material.SOUL_LANTERN),
            new Trail("stars", 2000, Particle.END_ROD, Material.END_ROD));

    private BubbleLook() {}

    static Skin skin(String id) {
        for (Skin s : SKINS) if (s.id().equals(id)) return s;
        return SKINS.get(0);
    }

    static Hat hat(String id) {
        for (Hat h : HATS) if (h.id().equals(id)) return h;
        return null;
    }

    static Trail trail(String id) {
        for (Trail t : TRAILS) if (t.id().equals(id)) return t;
        return null;
    }
}
