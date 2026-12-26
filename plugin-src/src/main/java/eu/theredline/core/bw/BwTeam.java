package eu.theredline.core.bw;

import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Color;
import org.bukkit.Material;

/** The eight BedWars teams with their colours and blocks (four-team maps use the first four). */
public enum BwTeam {
    RED("<red>", NamedTextColor.RED, Color.fromRGB(0xE03030), "RED", 0, -50),
    BLUE("<blue>", NamedTextColor.BLUE, Color.fromRGB(0x3060E0), "BLUE", 50, 0),
    GREEN("<green>", NamedTextColor.GREEN, Color.fromRGB(0x40C040), "LIME", 0, 50),
    YELLOW("<yellow>", NamedTextColor.YELLOW, Color.fromRGB(0xF0D020), "YELLOW", -50, 0),
    AQUA("<aqua>", NamedTextColor.AQUA, Color.fromRGB(0x30C8D0), "CYAN", 0, 0),
    WHITE("<white>", NamedTextColor.WHITE, Color.fromRGB(0xF0F0F0), "WHITE", 0, 0),
    PINK("<light_purple>", NamedTextColor.LIGHT_PURPLE, Color.fromRGB(0xF080C0), "PINK", 0, 0),
    GRAY("<dark_gray>", NamedTextColor.DARK_GRAY, Color.fromRGB(0x606060), "GRAY", 0, 0);

    public final String tag;
    public final NamedTextColor color;
    public final Color armor;
    private final String dye;
    /** Centre of the team's base island on the maps built by code (the first four teams). */
    public final int x, z;

    /** The colour of the team's buttons in menus. */
    public int paint() {
        return switch (this) {
            case RED -> eu.theredline.core.MenuPaint.RED;
            case BLUE -> eu.theredline.core.MenuPaint.BLUE;
            case GREEN -> eu.theredline.core.MenuPaint.GREEN;
            case YELLOW -> eu.theredline.core.MenuPaint.GOLD;
            case AQUA -> eu.theredline.core.MenuPaint.TEAL;
            case PINK -> eu.theredline.core.MenuPaint.PINK;
            default -> eu.theredline.core.MenuPaint.GREY;
        };
    }

    BwTeam(String tag, NamedTextColor color, Color armor, String dye, int x, int z) {
        this.tag = tag;
        this.color = color;
        this.armor = armor;
        this.dye = dye;
        this.x = x;
        this.z = z;
    }

    public Material wool() { return Material.valueOf(dye + "_WOOL"); }
    public Material terracotta() { return Material.valueOf(dye + "_TERRACOTTA"); }
    public Material glass() { return Material.valueOf(dye + "_STAINED_GLASS"); }
    public Material bed() { return Material.valueOf((this == GREEN ? "LIME" : dye) + "_BED"); }
    public Material concrete() { return Material.valueOf(dye + "_CONCRETE"); }
    public org.bukkit.DyeColor dyeColor() { return org.bukkit.DyeColor.valueOf(dye); }

    public String key() {
        return "bw.team." + name().toLowerCase();
    }

    public String letter() {
        return tag + "<bold>" + (this == GRAY ? 'S' : name().charAt(0)) + "</bold>";
    }

    /** Unit vector from the base towards the middle of the map. */
    public int inX() { return Integer.signum(-x); }
    public int inZ() { return Integer.signum(-z); }

    /** World x/z from base-local coordinates: d = towards the middle, u = sideways. */
    public int wx(int u, int d) { return x + d * inX() + u * -inZ(); }
    public int wz(int u, int d) { return z + d * inZ() + u * inX(); }

    /** Yaw that faces the middle of the map. */
    public float yaw() {
        if (inZ() > 0) return 0;
        if (inZ() < 0) return 180;
        return inX() > 0 ? -90 : 90;
    }
}
