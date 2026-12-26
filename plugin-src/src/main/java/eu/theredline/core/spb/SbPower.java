package eu.theredline.core.spb;

import org.bukkit.Material;

/** What a builder can ask the Guardian for while building, each once in a game. */
enum SbPower {
    /** What is still missing shows for three seconds, for this builder only. */
    PEEK(Material.ENDER_EYE),
    /** Blocks that don't belong turn red. */
    CHECK(Material.SPYGLASS),
    /** The Guardian puts down a few blocks himself. */
    HELP(Material.NETHER_STAR);

    final Material icon;

    SbPower(Material icon) {
        this.icon = icon;
    }

    String key() {
        return "spb.power." + name().toLowerCase();
    }
}
