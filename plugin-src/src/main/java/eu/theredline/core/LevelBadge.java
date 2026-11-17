package eu.theredline.core;

import java.awt.image.BufferedImage;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * The network level drawn like the rank badges: a 9-pixel pill with pixel digits, coloured by the level's
 * tier. It is put together from pieces (left end, one piece per digit, right end) so any number works;
 * glyphs from U+E400 (tier * 12: 0 left end, 1 right end, 2-11 digits 0-9), joined with JOIN (-1 advance,
 * which takes back the pixel Minecraft leaves after every bitmap glyph).
 */
public final class LevelBadge {
    private LevelBadge() {}

    public static final int FIRST = 0xE400;
    public static final char JOIN = (char) 0xF003;

    /** Fill, border and digit colour of each tier: grey, green, aqua, gold, purple, red (as Levels.color). */
    private static final int[][] TIERS = {
            {0x5E5E6A, 0x26262C, 0xF2F2F2},
            {0x3CCB5A, 0x16602A, 0xFFFFFF},
            {0x2BB3D6, 0x0E4F60, 0xFFFFFF},
            {0xFFAA00, 0x7A4A00, 0xFFFFFF},
            {0xB04BE0, 0x4E1570, 0xFFFFFF},
            {0xE8402A, 0x7A1208, 0xFFE066},
    };

    private static final String[][] DIGITS = {
            {"###", "#.#", "#.#", "#.#", "###"}, {".#.", "##.", ".#.", ".#.", "###"}, {"##.", "..#", ".#.", "#..", "###"},
            {"##.", "..#", ".#.", "..#", "##."}, {"#.#", "#.#", "###", "..#", "..#"}, {"###", "#..", "##.", "..#", "##."},
            {".##", "#..", "###", "#.#", "###"}, {"###", "..#", ".#.", ".#.", ".#."}, {"###", "#.#", "###", "#.#", "###"},
            {"###", "#.#", "###", "..#", "##."}};

    public static int tier(int level) {
        if (level >= 100) return 5;
        if (level >= 75) return 4;
        if (level >= 50) return 3;
        if (level >= 25) return 2;
        if (level >= 10) return 1;
        return 0;
    }

    private static char ch(int tier, int piece) {
        return (char) (FIRST + tier * 12 + piece);
    }

    /** The badge for this level as text (wrap in white so the glyph keeps its colours). */
    public static String of(int level) {
        int t = tier(level);
        StringBuilder sb = new StringBuilder().append(ch(t, 0));
        for (char d : String.valueOf(Math.max(0, level)).toCharArray()) sb.append(JOIN).append(ch(t, 2 + d - '0'));
        return sb.append(JOIN).append(ch(t, 1)).toString();
    }

    /** piece 0: left end (border + 2 fill), 1: right end (fill + border), 2-11: digit (3 + 1 gap). */
    public static BufferedImage image(int tier, int piece) {
        int[] c = TIERS[tier];
        int fill = 0xFF000000 | c[0], edge = 0xFF000000 | c[1], text = 0xFF000000 | c[2];
        int top = 0xFF000000 | lighter(c[0]);
        int w = piece == 0 ? 3 : piece == 1 ? 2 : 4, h = 9;
        BufferedImage img = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) {
            boolean side = piece == 0 && x == 0 || piece == 1 && x == w - 1;
            if (side && (y == 0 || y == h - 1)) continue; // rounded corner
            boolean border = side || y == 0 || y == h - 1;
            img.setRGB(x, y, border ? edge : y == 1 ? top : fill);
        }
        if (piece >= 2) {
            String[] g = DIGITS[piece - 2];
            for (int gy = 0; gy < 5; gy++) for (int gx = 0; gx < 3; gx++)
                if (g[gy].charAt(gx) == '#') img.setRGB(gx, 2 + gy, text);
        }
        return img;
    }

    private static int lighter(int rgb) {
        int r = Math.min(255, ((rgb >> 16) & 255) + 40), g = Math.min(255, ((rgb >> 8) & 255) + 40), b = Math.min(255, (rgb & 255) + 40);
        return (r << 16) | (g << 8) | b;
    }

    /** file name (without .png) -> picture, for every piece of every tier. */
    public static Map<String, BufferedImage> images() {
        Map<String, BufferedImage> m = new LinkedHashMap<>();
        for (int t = 0; t < TIERS.length; t++) for (int p = 0; p < 12; p++) m.put("lvl_" + t + "_" + p, image(t, p));
        return m;
    }

    /** Font providers for every piece (pasted into default.json). */
    public static String providers() {
        StringBuilder sb = new StringBuilder();
        for (int t = 0; t < TIERS.length; t++) for (int p = 0; p < 12; p++)
            sb.append("{\"type\":\"bitmap\",\"file\":\"redline:font/lvl_").append(t).append('_').append(p)
                    .append(".png\",\"ascent\":8,\"height\":9,\"chars\":[\"\\u").append(String.format("%04X", (int) ch(t, p))).append("\"]},\n");
        return sb.toString();
    }
}
