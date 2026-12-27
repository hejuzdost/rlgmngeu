package eu.theredline.core;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;

/**
 * Pictures drawn into the resource pack as font glyphs: the coin icon, the RLGMNG menu panels
 * (one per chest size, laid over the vanilla GUI through the menu title) and the logo pieces.
 */
public final class PackArt {
    private PackArt() {}

    /** Glyphs: coin, logo, emblem, the menu panels (1-6 rows) and the two spacers that line a panel up with the GUI. */
    public static final char COIN = '', LOGO = '', EMBLEM = '', PANEL = '', BACK8 = '', BACK_PANEL = '';

    /** The text put in front of a menu title so the panel for {@code rows} covers the GUI. */
    public static String panel(int rows) {
        return panel(rows, Theme.DEFAULT);
    }

    public static String panel(int rows, Theme theme) {
        return "<white>" + BACK8 + glyph(rows, theme) + BACK_PANEL + "</white>";
    }

    /** Panel glyphs: 8 per theme, starting at PANEL + theme * 8 + rows - 1. */
    static char glyph(int rows, Theme theme) {
        return (char) (PANEL + theme.ordinal() * 8 + rows - 1);
    }

    /** Menu looks: colours of the body, its bevel, the accent stripe and the slots, plus the title colour. */
    public enum Theme {
        DEFAULT(0xE9E4DE, 0xFFFFFF, 0x9C948C, 0x2A1416, 0xC8102E, 0x7A0A1A, 0x8E8A86, 0x3F3B39, 0xF4F1EE, "<dark_gray>"),
        CASINO(0x1E6B3A, 0x3E9C5E, 0x0F3D20, 0x1A0E04, 0xE8B431, 0x8A6410, 0x165230, 0x08200F, 0x4FAE6E, "<#f5e6b0>"),
        SHOP(0xC89B63, 0xE8C48E, 0x8A6034, 0x2A1606, 0x2E8B3E, 0x14501E, 0xA27846, 0x4A2E12, 0xEAD2A8, "<#3a2208>"),
        CRATE(0x3B2160, 0x6A44A0, 0x22113A, 0x12061E, 0xF2C94C, 0x8A6A10, 0x2C1848, 0x10061C, 0x7A58B0, "<#f2e2ff>"),
        TYCOON(0x8A9099, 0xC2C8D0, 0x555B63, 0x1A1C20, 0xF2C230, 0x1A1A1A, 0x6E747C, 0x2E3238, 0xB8BEC6, "<#1e2228>"),
        ADMIN(0x23262B, 0x40454E, 0x111316, 0x050506, 0xC8102E, 0x5A0610, 0x30343A, 0x0A0B0D, 0x50565F, "<#f0f0f0>");

        final Color fill, light, shade, edge, accent, accentDark, slot, slotDark, slotLight;
        public final String title;

        Theme(int fill, int light, int shade, int edge, int accent, int accentDark, int slot, int slotDark, int slotLight, String title) {
            this.fill = new Color(fill);
            this.light = new Color(light);
            this.shade = new Color(shade);
            this.edge = new Color(edge);
            this.accent = new Color(accent);
            this.accentDark = new Color(accentDark);
            this.slot = new Color(slot);
            this.slotDark = new Color(slotDark);
            this.slotLight = new Color(slotLight);
            this.title = title;
        }
    }

    /** Font providers for every theme's panels (rows 1-6). */
    public static String panelProviders() {
        StringBuilder sb = new StringBuilder();
        for (Theme t : Theme.values()) for (int rows = 1; rows <= 6; rows++)
            sb.append("{\"type\":\"bitmap\",\"file\":\"redline:font/").append(panelFile(rows, t)).append(".png\",\"ascent\":13,\"height\":")
                    .append(114 + 18 * rows).append(",\"chars\":[\"").append(String.format("\\u%04X", (int) glyph(rows, t))).append("\"]},");
        return sb.toString();
    }

    public static String panelFile(int rows, Theme t) {
        return t == Theme.DEFAULT ? "panel_" + rows : "panel_" + t.name().toLowerCase() + "_" + rows;
    }

    // ---------------------------------------------------------------- coin

    public static BufferedImage coin() {
        String[] px = {
                "..XXXX..",
                ".XYyyyX.",
                "XYyooyoX",
                "XyoYyooX",
                "XyoyYooX",
                "XyooooyX",
                ".XoyyoX.",
                "..XXXX.."};
        BufferedImage img = new BufferedImage(8, 8, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < 8; y++) for (int x = 0; x < 8; x++) {
            int c = switch (px[y].charAt(x)) {
                case 'X' -> 0xFF8A5A00;
                case 'y' -> 0xFFF5C330;
                case 'o' -> 0xFFE09A18;
                case 'Y' -> 0xFFFFF2A8;
                default -> 0;
            };
            img.setRGB(x, y, c);
        }
        return img;
    }

    // ---------------------------------------------------------------- menu panels


    /** A chest GUI of {@code rows} rows plus the player inventory, in RLGMNG colours (176 x 114+18*rows). */
    public static BufferedImage panelImage(int rowsCount) {
        return panelImage(rowsCount, Theme.DEFAULT);
    }

    public static BufferedImage panelImage(int rowsCount, Theme t) {
        Color FILL = t.fill, LIGHT = t.light, SHADE = t.shade, EDGE = t.edge, RED = t.accent, RED_DARK = t.accentDark;
        int w = 176, h = 114 + 18 * rowsCount;
        BufferedImage img = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = img.createGraphics();
        // body with rounded corners and a bevel, like vanilla but warmer
        g.setColor(EDGE);
        g.fillRect(1, 0, w - 2, h);
        g.fillRect(0, 1, w, h - 2);
        g.setColor(FILL);
        g.fillRect(1, 1, w - 2, h - 2);
        g.setColor(LIGHT);
        g.fillRect(1, 1, w - 3, 2);
        g.fillRect(1, 1, 2, h - 3);
        g.setColor(SHADE);
        g.fillRect(3, h - 3, w - 4, 2);
        g.fillRect(w - 3, 3, 2, h - 4);
        // the red stripe along the top with a darker edge, and red corner marks
        g.setColor(RED);
        g.fillRect(3, 3, w - 6, 2);
        g.setColor(RED_DARK);
        g.fillRect(3, 5, w - 6, 1);
        for (int[] c : new int[][]{{3, h - 6}, {w - 9, h - 6}}) {
            g.setColor(RED);
            g.fillRect(c[0], c[1], 6, 2);
        }
        decorate(g, t, w, h);
        // container slots
        for (int r = 0; r < rowsCount; r++) for (int c = 0; c < 9; c++) slot(g, t, 7 + 18 * c, 17 + 18 * r);
        // a thin red divider above the player inventory label
        int inv = 17 + 18 * rowsCount;
        g.setColor(RED);
        g.fillRect(7, inv + 2, 162, 1);
        // player inventory and hotbar (vanilla positions)
        for (int r = 0; r < 3; r++) for (int c = 0; c < 9; c++) slot(g, t, 7 + 18 * c, 18 * rowsCount + 30 + 18 * r);
        for (int c = 0; c < 9; c++) slot(g, t, 7 + 18 * c, 18 * rowsCount + 88);
        g.dispose();
        return img;
    }

    /** Each theme's own touch: felt with gold trim, wood planks, stars, hazard stripes, a dark console. */
    private static void decorate(Graphics2D g, Theme t, int w, int h) {
        switch (t) {
            case CASINO -> {
                // a gold double line inside the edge and three hearts in the top corner
                g.setColor(t.accent);
                g.drawRect(4, 7, w - 9, h - 13);
                g.setColor(t.accentDark);
                g.drawRect(5, 8, w - 11, h - 15);
                for (int sx : new int[]{148, 156, 164}) {
                    g.setColor(t.accent);
                    g.fillRect(sx, 9, 2, 1);
                    g.fillRect(sx + 3, 9, 2, 1);
                    g.fillRect(sx, 10, 5, 2);
                    g.fillRect(sx + 1, 12, 3, 1);
                    g.fillRect(sx + 2, 13, 1, 1);
                }
            }
            case SHOP -> {
                // plank seams every 9 pixels with staggered joints
                for (int y = 12; y < h - 4; y += 9) {
                    g.setColor(t.shade);
                    g.fillRect(3, y, w - 6, 1);
                    int off = (y / 9) % 2 == 0 ? 40 : 95;
                    g.fillRect(off, y - 8, 1, 8);
                    g.fillRect(off + 70 > w - 6 ? off - 30 : off + 70, y - 8, 1, 8);
                }
                // nail heads in the corners
                g.setColor(t.edge);
                for (int[] n : new int[][]{{6, 9}, {w - 8, 9}, {6, h - 9}, {w - 8, h - 9}}) g.fillRect(n[0], n[1], 2, 2);
            }
            case CRATE -> {
                // sparkles scattered over the background
                java.util.Random r = new java.util.Random(7);
                for (int k = 0; k < 40; k++) {
                    int x = 4 + r.nextInt(w - 8), y = 7 + r.nextInt(h - 12);
                    g.setColor(k % 4 == 0 ? t.accent : t.light);
                    g.fillRect(x, y, 1, 1);
                    if (k % 4 == 0) {
                        g.fillRect(x - 1, y, 3, 1);
                        g.fillRect(x, y - 1, 1, 3);
                    }
                }
            }
            case TYCOON -> {
                // yellow and black hazard stripes along the top and rivets down the sides
                for (int x = 3; x < w - 3; x++) for (int y = 3; y < 6; y++) {
                    g.setColor(((x + y) / 3) % 2 == 0 ? t.accent : t.accentDark);
                    g.fillRect(x, y, 1, 1);
                }
                g.setColor(t.shade);
                for (int y = 12; y < h - 6; y += 12) {
                    g.fillRect(3, y, 2, 2);
                    g.fillRect(w - 5, y, 2, 2);
                }
            }
            case ADMIN -> {
                // a faint grid like a control panel
                g.setColor(new Color(t.fill.getRed() + 8, t.fill.getGreen() + 8, t.fill.getBlue() + 10));
                for (int x = 8; x < w - 4; x += 8) g.fillRect(x, 7, 1, h - 11);
                for (int y = 8; y < h - 4; y += 8) g.fillRect(4, y, w - 8, 1);
            }
            default -> {}
        }
    }

    private static void slot(Graphics2D g, Theme t, int x, int y) {
        Color SLOT = t.slot, SLOT_DARK = t.slotDark, SLOT_LIGHT = t.slotLight;
        g.setColor(SLOT_DARK);
        g.fillRect(x, y, 17, 1);
        g.fillRect(x, y, 1, 17);
        g.setColor(SLOT_LIGHT);
        g.fillRect(x + 1, y + 17, 17, 1);
        g.fillRect(x + 17, y + 1, 1, 17);
        g.setColor(SLOT);
        g.fillRect(x + 1, y + 1, 16, 16);
    }

    // ---------------------------------------------------------------- rank badges

    /** First badge glyph; rank r uses BADGE + r.ordinal() (DEFAULT has none). */
    public static final char BADGE = '';

    /** A 5-pixel-high font for the badge labels. */
    private static final java.util.Map<Character, String[]> FONT = new java.util.HashMap<>();

    static {
        String[][] g = {
                {"A", ".#.", "#.#", "###", "#.#", "#.#"}, {"B", "##.", "#.#", "##.", "#.#", "##."}, {"D", "##.", "#.#", "#.#", "#.#", "##."},
                {"E", "###", "#..", "##.", "#..", "###"}, {"F", "###", "#..", "##.", "#..", "#.."}, {"H", "#.#", "#.#", "###", "#.#", "#.#"},
                {"I", "###", ".#.", ".#.", ".#.", "###"}, {"L", "#..", "#..", "#..", "#..", "###"}, {"M", "#...#", "##.##", "#.#.#", "#...#", "#...#"},
                {"N", "#..#", "##.#", "#.##", "#..#", "#..#"}, {"O", ".#.", "#.#", "#.#", "#.#", ".#."}, {"P", "##.", "#.#", "##.", "#..", "#.."},
                {"R", "##.", "#.#", "##.", "#.#", "#.#"}, {"S", ".##", "#..", ".#.", "..#", "##."}, {"T", "###", ".#.", ".#.", ".#.", ".#."},
                {"U", "#.#", "#.#", "#.#", "#.#", "###"}, {"V", "#.#", "#.#", "#.#", "#.#", ".#."}, {"Y", "#.#", "#.#", ".#.", ".#.", ".#."},
                {"G", ".##", "#..", "#.#", "#.#", ".##"}, {"+", "...", ".#.", "###", ".#.", "..."}};
        for (String[] row : g) FONT.put(row[0].charAt(0), java.util.Arrays.copyOfRange(row, 1, 6));
    }

    /** Label and colours (fill, border, text) of each rank's badge. */
    private static Object[] style(Rank r) {
        return switch (r) {
            case FOUNDER -> new Object[]{"FOUNDER", 0xE8402A, 0x7A1208, 0xFFFFFF};
            case MANAGEMENT -> new Object[]{"MANAGEMENT", 0x5B4BFF, 0x2A1E8A, 0xFFFFFF};
            case ADMIN -> new Object[]{"ADMIN", 0xD0202A, 0x6E0A10, 0xFFFFFF};
            case MOD -> new Object[]{"MOD", 0x2E9E48, 0x124A1E, 0xFFFFFF};
            case HELPER -> new Object[]{"HELPER", 0x2BB3D6, 0x0E4F60, 0xFFFFFF};
            case BUILDER -> new Object[]{"BUILDER", 0xF2C230, 0x7A5A00, 0x3A2A00};
            case YOUTUBER -> new Object[]{"YOUTUBER", 0xFF2020, 0x7A0000, 0xFFFFFF};
            case STREAMER -> new Object[]{"STREAMER", 0x9146FF, 0x3E1580, 0xFFFFFF};
            case VIP_PLUS -> new Object[]{"VIP+", 0xFFAA00, 0x7A4A00, 0xFFFFFF};
            case VIP -> new Object[]{"VIP", 0x3CCB5A, 0x16602A, 0xFFFFFF};
            default -> null;
        };
    }

    /** A rounded pill with the rank name in pixel letters, 9 pixels high. */
    public static BufferedImage badge(Rank r) {
        Object[] s = style(r);
        String label = (String) s[0];
        int textW = 0;
        for (char c : label.toCharArray()) textW += FONT.get(c)[0].length() + 1;
        textW -= 1;
        int w = textW + 6, h = 9;
        BufferedImage img = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        int fill = 0xFF000000 | (int) s[1], edge = 0xFF000000 | (int) s[2], text = 0xFF000000 | (int) s[3];
        int top = 0xFF000000 | lighter((int) s[1]);
        for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) {
            boolean corner = (x == 0 || x == w - 1) && (y == 0 || y == h - 1);
            if (corner) continue;
            boolean border = x == 0 || y == 0 || x == w - 1 || y == h - 1;
            img.setRGB(x, y, border ? edge : y == 1 ? top : fill);
        }
        int x = 3;
        for (char c : label.toCharArray()) {
            String[] g = FONT.get(c);
            for (int gy = 0; gy < 5; gy++) for (int gx = 0; gx < g[gy].length(); gx++)
                if (g[gy].charAt(gx) == '#') img.setRGB(x + gx, 2 + gy, text);
            x += g[0].length() + 1;
        }
        return img;
    }

    private static int lighter(int rgb) {
        int r = Math.min(255, ((rgb >> 16) & 255) + 40), g = Math.min(255, ((rgb >> 8) & 255) + 40), b = Math.min(255, (rgb & 255) + 40);
        return (r << 16) | (g << 8) | b;
    }

    /** A button of the game's own menus: 0 normal, 1 under the mouse, 2 greyed out. */
    public static java.awt.image.BufferedImage button(int kind) {
        int w = 200, h = 20;
        java.awt.image.BufferedImage i = new java.awt.image.BufferedImage(w, h, java.awt.image.BufferedImage.TYPE_INT_ARGB);
        int[] top = {0xFF24242E, 0xFF8E1616, 0xFF33333A}, bottom = {0xFF14141A, 0xFF560C0C, 0xFF232328}, edge = {0xFF9E1F1F, 0xFFFF6A6A, 0xFF4A4A50}, light = {0xFF3A3A48, 0xFFC23A3A, 0xFF404046};
        for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) {
            boolean border = x == 0 || y == 0 || x == w - 1 || y == h - 1;
            boolean corner = (x == 0 || x == w - 1) && (y == 0 || y == h - 1);
            if (corner) continue;
            int c;
            if (border) c = edge[kind];
            else if (y == 1) c = light[kind];
            else {
                double t = y / (double) (h - 1);
                int a = top[kind], b = bottom[kind];
                int r = (int) (((a >> 16) & 255) * (1 - t) + ((b >> 16) & 255) * t), g = (int) (((a >> 8) & 255) * (1 - t) + ((b >> 8) & 255) * t), bl = (int) ((a & 255) * (1 - t) + (b & 255) * t);
                c = 0xFF000000 | r << 16 | g << 8 | bl;
            }
            i.setRGB(x, y, c);
        }
        return i;
    }

    /** Font providers for all badges (pasted into default.json). */
    public static String badgeProviders() {
        StringBuilder sb = new StringBuilder();
        for (Rank r : Rank.values()) {
            if (style(r) == null) continue;
            sb.append("{\"type\":\"bitmap\",\"file\":\"redline:font/badge_").append(r.name().toLowerCase())
                    .append(".png\",\"ascent\":8,\"height\":9,\"chars\":[\"\\u").append(String.format("%04X", (int) (BADGE + r.ordinal()))).append("\"]},\n");
        }
        return sb.toString();
    }

    public static boolean hasBadge(Rank r) {
        return style(r) != null;
    }

    // ---------------------------------------------------------------- logo

    /**
     * The emblem (the shield with the R and the PLAY RED ribbon, the same as on the web) from its picture on a
     * near-black backdrop: the backdrop becomes see-through, the picture is cut to the emblem and scaled to
     * {@code height} pixels, halving step by step so the pixel edges stay clean.
     */
    public static BufferedImage emblem(BufferedImage src, int height) {
        int w = src.getWidth(), h = src.getHeight();
        BufferedImage clear = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        int minX = w, minY = h, maxX = 0, maxY = 0;
        for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) {
            int rgb = src.getRGB(x, y);
            int bright = Math.max((rgb >> 16) & 255, Math.max((rgb >> 8) & 255, rgb & 255));
            int a = Math.round(Math.min(1f, Math.max(0f, (bright - 24) / 46f)) * 255);
            clear.setRGB(x, y, (a << 24) | (rgb & 0xFFFFFF));
            if (a > 40) {
                minX = Math.min(minX, x); maxX = Math.max(maxX, x);
                minY = Math.min(minY, y); maxY = Math.max(maxY, y);
            }
        }
        if (maxX <= minX || maxY <= minY) return clear;
        int pad = Math.round(w * 0.01f);
        int x0 = Math.max(0, minX - pad), y0 = Math.max(0, minY - pad);
        BufferedImage img = clear.getSubimage(x0, y0, Math.min(w, maxX + pad + 1) - x0, Math.min(h, maxY + pad + 1) - y0);
        while (img.getHeight() / 2 >= height) img = scaled(img, img.getWidth() / 2, img.getHeight() / 2);
        return scaled(img, Math.max(1, Math.round(img.getWidth() * height / (float) img.getHeight())), height);
    }

    private static BufferedImage scaled(BufferedImage src, int w, int h) {
        BufferedImage out = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = out.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
        g.drawImage(src, 0, 0, w, h, null);
        g.dispose();
        return out;
    }

    /** A piece of the logo picture, scaled to {@code width} pixels wide. */
    public static BufferedImage crop(BufferedImage src, int x, int y, int w, int h, int width) {
        int height = Math.max(1, Math.round(width * h / (float) w));
        BufferedImage out = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = out.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
        g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
        g.drawImage(src, 0, 0, width, height, x, y, x + w, y + h, null);
        g.dispose();
        // the dark backdrop around the letters becomes see-through
        for (int py = 0; py < height; py++) for (int px = 0; px < width; px++) {
            int argb = out.getRGB(px, py);
            int r = (argb >> 16) & 255, gr = (argb >> 8) & 255, b = argb & 255;
            int bright = Math.max(r, Math.max(gr, b));
            if (bright < 70) out.setRGB(px, py, 0);
            else if (bright < 100) out.setRGB(px, py, ((bright - 70) * 8 << 24) | (argb & 0xFFFFFF));
        }
        return out;
    }

    /** Plain glass: a light tint, a clear frame (bright from the top left, blue-grey from the bottom right) and two glints. */
    static BufferedImage glass() {
        BufferedImage im = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < 16; y++) for (int x = 0; x < 16; x++) {
            int c = 0x38BFE3F2;
            int d = x + y;
            boolean glint = x >= 2 && x <= 7 && y >= 2 && y <= 7 && (d == 8 || d == 9 && x > 2 && y > 2)
                    || x >= 9 && x <= 13 && y >= 9 && y <= 13 && d == 22;
            if (glint) c = 0xC0FFFFFF;
            if (x == 15 || y == 15) c = 0xF083AEC2;
            if (x == 0 || y == 0) c = 0xF0E4F6FC;
            im.setRGB(x, y, c);
        }
        return im;
    }
}
