package eu.theredline.core.spb;

import org.bukkit.Material;

/** What the Guardian offers a builder while they look at the build. Nobody has to take it. */
enum SbDeal {
    /** A life for a build without a mistake, fifteen per cent less for one with. */
    PROMISE(Material.TOTEM_OF_UNDYING),
    /** Two helpers at once, but the time is up six seconds sooner. */
    HASTE(Material.CLOCK),
    /** Heads: what is missing shows twice. Tails: the hotbar gets mixed twice. */
    COIN(Material.SUNFLOWER);

    static final int PENALTY = 15, SOONER = 6;

    final Material icon;

    SbDeal(Material icon) {
        this.icon = icon;
    }

    String key() {
        return "spb.deal." + name().toLowerCase();
    }
}
