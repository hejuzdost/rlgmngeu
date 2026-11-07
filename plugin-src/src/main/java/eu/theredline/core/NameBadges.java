package eu.theredline.core;

import eu.theredline.core.Cosmetics.Cosmetic;
import org.bukkit.entity.Player;

import java.awt.image.BufferedImage;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Badges shown after a player's name (chat, tab, name tag): the RLGMNG shield - dark inside, a red rim
 * (gold for relics) - with a pictogram. Each is a 16x16 glyph from U+E300 in the resource pack.
 */
public final class NameBadges {
    public static final char FIRST = '';

    /** id -> 8x8 pictogram. Palette: W white, K black, R red, r dark red, O orange, Y yellow, D dark gold,
     *  G green, g dark green, b light blue, B blue, S silver, A brown, P purple, p pink. */
    static final Map<String, String[]> ART = new LinkedHashMap<>();
    static {
        // the wardrobe badges are gone from the server; only the Duels rank emblems stay (DuelRank)
    }

    private NameBadges() {}

    public static char glyph(String id) {
        int i = 0;
        for (String k : ART.keySet()) {
            if (k.equals(id)) return (char) (FIRST + i);
            i++;
        }
        return 0;
    }

    /** The emblem after this player's name: their ranked Duels rank (the wardrobe badges are retired). */
    public static String of(Player p) {
        return DuelRank.emblem(p);
    }

    /** The Duels rank only means something in Duels: shown only when both are there (not in the lobby or other games). */
    public static String in(Player viewer, Player target) {
        Duels d = RedlineCore.get().duels();
        if (d == null || !d.isWorld(target.getWorld()) || viewer != null && !d.isWorld(viewer.getWorld())) return "";
        return of(target);
    }

    private static int color(char c) {
        return switch (c) {
            case 'W' -> 0xFFF4F4F4; case 'K' -> 0xFF15101A; case 'R' -> 0xFFE0283C; case 'r' -> 0xFF8A0C1E;
            case 'O' -> 0xFFFF8A1A; case 'Y' -> 0xFFFFD23F; case 'D' -> 0xFFB8861B; case 'G' -> 0xFF4CC24A;
            case 'g' -> 0xFF2E7A2C; case 'b' -> 0xFF8FE3FF; case 'B' -> 0xFF3A6FE0; case 'S' -> 0xFFC8CDD3;
            case 'A' -> 0xFF7A5230; case 'P' -> 0xFF9B4BD8; case 'p' -> 0xFFFF8AC8;
            default -> 0;
        };
    }

    private static boolean inShield(int x, int y, double inset) {
        double top = inset, bottom = 15.5 - inset * 1.3, straight = 8.5;
        double cy = y + 0.5;
        if (cy < top || cy > bottom) return false;
        double hw = 7.5 - inset;
        if (cy > straight) {
            double t = (cy - straight) / (bottom - straight);
            hw *= Math.sqrt(Math.max(0, 1 - t * t));
        }
        return Math.abs(x + 0.5 - 8) <= hw;
    }

    public static BufferedImage image(String id, boolean relic) {
        BufferedImage img = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
        int rim = relic ? 0xFFFFC23A : 0xFFE0283C, rimDark = relic ? 0xFFA8740C : 0xFFA80C22;
        for (int y = 0; y < 16; y++) for (int x = 0; x < 16; x++) {
            if (!inShield(x, y, 0)) continue;
            int c;
            if (!inShield(x, y, 1)) c = 0xFF2A0508;
            else if (!inShield(x, y, 2)) c = x + y < 15 ? rim : rimDark;
            else c = (x * 7 + y * 13) % 11 == 0 ? 0xFF2B1F3A : 0xFF1A1424;
            img.setRGB(x, y, c);
        }
        String[] art = ART.get(id);
        for (int y = 0; y < 8; y++) for (int x = 0; x < 8; x++) {
            int c = color(art[y].charAt(x));
            if (c != 0) img.setRGB(4 + x, 3 + y, c);
        }
        return img;
    }

    /** Font providers for every badge (for minecraft:default). */
    public static String providers() {
        StringBuilder sb = new StringBuilder();
        for (String id : ART.keySet())
            sb.append("{\"type\":\"bitmap\",\"file\":\"redline:font/").append(id).append(".png\",\"ascent\":8,\"height\":9,\"chars\":[\"\\u")
                    .append(String.format("%04X", (int) glyph(id))).append("\"]},\n");
        return sb.toString();
    }
}
