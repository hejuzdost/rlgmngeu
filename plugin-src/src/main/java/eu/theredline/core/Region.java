package eu.theredline.core;

import org.bukkit.DyeColor;
import org.bukkit.Material;
import org.bukkit.block.banner.Pattern;
import org.bukkit.block.banner.PatternType;

/** Where a player is from: the flag shown before their name (separate from the language they read). */
public enum Region {
    CZ("cz", "", "Česko", Material.WHITE_BANNER, new Pattern(DyeColor.RED, PatternType.HALF_HORIZONTAL_BOTTOM), new Pattern(DyeColor.BLUE, PatternType.TRIANGLE_TOP)),
    SK("sk", "", "Slovensko", Material.WHITE_BANNER, new Pattern(DyeColor.BLUE, PatternType.STRIPE_MIDDLE), new Pattern(DyeColor.RED, PatternType.STRIPE_BOTTOM)),
    DE("de", "", "Deutschland", Material.YELLOW_BANNER, new Pattern(DyeColor.BLACK, PatternType.STRIPE_TOP), new Pattern(DyeColor.RED, PatternType.STRIPE_MIDDLE)),
    PL("pl", "", "Polska", Material.WHITE_BANNER, new Pattern(DyeColor.RED, PatternType.HALF_HORIZONTAL_BOTTOM)),
    AT("at", "", "Österreich", Material.RED_BANNER, new Pattern(DyeColor.WHITE, PatternType.STRIPE_MIDDLE)),
    US("us", "", "USA", Material.WHITE_BANNER, new Pattern(DyeColor.RED, PatternType.SMALL_STRIPES), new Pattern(DyeColor.BLUE, PatternType.SQUARE_TOP_LEFT)),
    EN("en", "", "England", Material.WHITE_BANNER, new Pattern(DyeColor.RED, PatternType.STRAIGHT_CROSS));

    public final String code, glyph, label;
    public final Material banner;
    public final Pattern[] patterns;

    Region(String code, String glyph, String label, Material banner, Pattern... patterns) {
        this.code = code;
        this.glyph = glyph;
        this.label = label;
        this.banner = banner;
        this.patterns = patterns;
    }

    /** The player's chosen region, or a guess from their language until they pick one. */
    public static Region of(PlayerData d) {
        if (d.region != null) for (Region r : values()) if (r.code.equals(d.region)) return r;
        return "cs".equals(d.lang) ? CZ : EN;
    }
}
