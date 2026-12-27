package eu.theredline.core.spb;

import org.bukkit.Material;

/** Mischief done to a builder: by whoever finishes first, or by the red button. */
enum SbTrick {
    /** Ink in the eyes for three seconds. */
    INK(Material.INK_SAC),
    /** Hens land on the island and get in the way. */
    HENS(Material.EGG),
    /** Turned round. */
    SPIN(Material.ENDER_PEARL),
    /** The hotbar mixed. */
    MIX(Material.SLIME_BALL),
    /** Thrown up in the air (the button only). */
    HOP(Material.RABBIT_FOOT);

    final Material icon;

    SbTrick(Material icon) {
        this.icon = icon;
    }

    String key() {
        return "spb.trick." + name().toLowerCase();
    }
}
