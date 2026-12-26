package eu.theredline.core.spb;

import org.bukkit.Material;

/** How a round of Speed Builders is played: what the queue votes for. */
public enum SbMode {
    /** The Guardian has a whim in some rounds, everyone has their three helpers. */
    WHIMS(Material.SEA_LANTERN, 0.6, 1, 1, true),
    /** Only looking and building. */
    CLASSIC(Material.BRICKS, 0, 1, 1, false),
    /** A whim in every round. */
    CHAOS(Material.TNT, 1, 1, 1, true),
    /** Short looks, short building. */
    BLITZ(Material.CLOCK, 0, 0.6, 0.7, true);

    final Material icon;
    /** The chance of a whim in a round; how much of the usual time there is to look and to build. */
    final double whims, look, build;
    final boolean powers;

    SbMode(Material icon, double whims, double look, double build, boolean powers) {
        this.icon = icon;
        this.whims = whims;
        this.look = look;
        this.build = build;
        this.powers = powers;
    }

    String key() {
        return "spb.mode." + name().toLowerCase();
    }
}
