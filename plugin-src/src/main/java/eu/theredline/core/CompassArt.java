package eu.theredline.core;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.util.HashMap;
import java.util.Map;

/**
 * The compass menu's own background, drawn into the resource pack (one per language, the names are part of the
 * picture): three big cards with the main games, three small ones (Tower, Spy, quick play) and rows with a label on
 * the left - minigames, worlds (two small cards), the lobby. {@link Menus#game} puts clickable items over it: the cards'
 * are invisible, the rows' are the pack's icons.
 */
final class CompassArt {
    private CompassArt() {}

    static final int W = 176, H = 114 + 18 * 6;
    /** The glyphs of the two pictures, after the panels of {@link PackArt.Theme}. */
    private static final char CS = (char) 0xE230, EN = (char) 0xE231;

    /** Put in front of the menu's title: the background, lined up with the GUI. */
    static String panel(Lang.Language l) {
        return "<white>" + PackArt.BACK8 + (l == Lang.Language.CS ? CS : EN) + PackArt.BACK_PANEL + "</white>";
    }

    static String file(Lang.Language l) {
        return "panel_compass_" + l.code;
    }

    static String providers() {
        StringBuilder sb = new StringBuilder();
        for (Lang.Language l : Lang.Language.values())
            sb.append("{\"type\":\"bitmap\",\"file\":\"redline:font/").append(file(l)).append(".png\",\"ascent\":13,\"height\":").append(H)
                    .append(",\"chars\":[\"").append(String.format("\\u%04X", (int) (l == Lang.Language.CS ? CS : EN))).append("\"]},");
        return sb.toString();
    }

    // ---------------------------------------------------------------- the letters

    private static final Map<Character, String[]> FONT = new HashMap<>();
    /** Letters with a mark over them: the plain letter and the mark (', v or o). */
    private static final Map<Character, String> MARKED = new HashMap<>();

    static {
        String[][] g = {
                {"A", ".#.", "#.#", "###", "#.#", "#.#"}, {"B", "##.", "#.#", "##.", "#.#", "##."}, {"C", ".##", "#..", "#..", "#..", ".##"},
                {"D", "##.", "#.#", "#.#", "#.#", "##."}, {"E", "###", "#..", "##.", "#..", "###"}, {"F", "###", "#..", "##.", "#..", "#.."},
                {"G", ".##", "#..", "#.#", "#.#", ".##"}, {"H", "#.#", "#.#", "###", "#.#", "#.#"}, {"I", "#", "#", "#", "#", "#"},
                {"J", "..#", "..#", "..#", "#.#", ".#."}, {"K", "#.#", "#.#", "##.", "#.#", "#.#"}, {"L", "#..", "#..", "#..", "#..", "###"},
                {"M", "#...#", "##.##", "#.#.#", "#...#", "#...#"}, {"N", "#..#", "##.#", "#.##", "#..#", "#..#"}, {"O", ".#.", "#.#", "#.#", "#.#", ".#."},
                {"P", "##.", "#.#", "##.", "#..", "#.."}, {"R", "##.", "#.#", "##.", "#.#", "#.#"}, {"S", ".##", "#..", ".#.", "..#", "##."},
                {"T", "###", ".#.", ".#.", ".#.", ".#."}, {"U", "#.#", "#.#", "#.#", "#.#", "###"}, {"V", "#.#", "#.#", "#.#", "#.#", ".#."},
                {"W", "#...#", "#...#", "#.#.#", "##.##", "#...#"}, {"Y", "#.#", "#.#", ".#.", ".#.", ".#."},
                {"Q", ".#.", "#.#", "#.#", "##.", ".##"}, {"X", "#.#", "#.#", ".#.", "#.#", "#.#"}, {"Z", "###", "..#", ".#.", "#..", "###"},
                {"0", "###", "#.#", "#.#", "#.#", "###"}, {"1", ".#", "##", ".#", ".#", ".#"}, {"2", "##.", "..#", ".#.", "#..", "###"}, {"3", "##.", "..#", ".#.", "..#", "##."},
                {"4", "#.#", "#.#", "###", "..#", "..#"}, {"5", "###", "#..", "##.", "..#", "##."}, {"6", ".##", "#..", "###", "#.#", "###"}, {"7", "###", "..#", ".#.", ".#.", ".#."},
                {"8", "###", "#.#", "###", "#.#", "###"}, {"9", "###", "#.#", "###", "..#", "##."}, {"+", "...", ".#.", "###", ".#.", "..."}, {"?", "##.", "..#", ".#.", "...", ".#."},
                {".", ".", ".", ".", ".", "#"}, {",", "..", "..", "..", ".#", "#."}, {":", ".", "#", ".", "#", "."}, {"/", "..#", "..#", ".#.", "#..", "#.."}, {"-", "..", "..", "##", "..", ".."}, {"%", "#.#", "..#", ".#.", "#..", "#.#"},
                {"!", "#", "#", "#", ".", "#"}, {"(", ".#", "#.", "#.", "#.", ".#"}, {")", "#.", ".#", ".#", ".#", "#."}, {"'", "#", "#", ".", ".", "."}, {"&", ".#..", "#.#.", ".#..", "#.#.", ".#.#"}, {"_", "...", "...", "...", "...", "###"},
                {"=", "...", "###", "...", "###", "..."}, {">", "#..", ".#.", "..#", ".#.", "#.."}, {"#", ".#.#.", "#####", ".#.#.", "#####", ".#.#."}, {"*", "...", "#.#", ".#.", "#.#", "..."},
                {"¤", ".###.", "#####", "#####", "#####", ".###."}, {"◆", "..#..", ".###.", "#####", ".###.", "..#.."}};
        for (String m : "ĚEv ÍI' ÁA' ÝY' ŠSv ČCv ŘRv ŽZv ŮUo ÚU' ÉE' ÓO' ŇNv ĎDv ŤTv".split(" ")) MARKED.put(m.charAt(0), m.substring(1));
        for (String[] row : g) FONT.put(row[0].charAt(0), java.util.Arrays.copyOfRange(row, 1, 6));
    }

    private static String[] letter(char c) {
        String m = MARKED.get(c);
        return FONT.get(m == null ? c : m.charAt(0));
    }

    static boolean marked(String s) {
        return s.chars().anyMatch(c -> MARKED.containsKey((char) c));
    }

    static int width(String s) {
        int w = -1;
        for (char c : s.toCharArray()) w += c == ' ' ? 3 : letter(c)[0].length() + 1;
        return w;
    }

    /** Pixel letters with a dark shadow; {@code y} is the top of the plain letters, marks go two pixels above. */
    static void text(BufferedImage i, String s, int x, int y, int color) {
        for (int pass = 0; pass < 2; pass++) {
            int cx = x, o = pass == 0 ? 1 : 0, c = pass == 0 ? 0xFF0A080C : color;
            for (char ch : s.toCharArray()) {
                if (ch == ' ') {
                    cx += 3;
                    continue;
                }
                String[] g = letter(ch);
                int w = g[0].length();
                for (int gy = 0; gy < 5; gy++) for (int gx = 0; gx < w; gx++) if (g[gy].charAt(gx) == '#') px(i, cx + gx + o, y + gy + o, c);
                String m = MARKED.get(ch);
                if (m != null) {
                    int mid = cx + w / 2;
                    if (m.charAt(1) == 'o') {
                        px(i, mid + o, y - 3 + o, c);
                        px(i, mid - 1 + o, y - 2 + o, c);
                        px(i, mid + 1 + o, y - 2 + o, c);
                    } else if (m.charAt(1) == 'v') {
                        px(i, mid - 1 + o, y - 3 + o, c);
                        px(i, mid + 1 + o, y - 3 + o, c);
                        px(i, mid + o, y - 2 + o, c);
                    } else {
                        px(i, mid + 1 + o, y - 3 + o, c);
                        px(i, mid + o, y - 2 + o, c);
                    }
                }
                cx += w + 1;
            }
        }
    }

    static void centred(BufferedImage i, String s, int x0, int w, int y, int color) {
        text(i, s, x0 + (w - width(s)) / 2, y, color);
    }

    // ---------------------------------------------------------------- brushes

    static void px(BufferedImage i, int x, int y, int c) {
        if (x >= 0 && y >= 0 && x < i.getWidth() && y < i.getHeight()) i.setRGB(x, y, c);
    }

    static void rect(BufferedImage i, int x, int y, int w, int h, int c) {
        for (int yy = y; yy < y + h; yy++) for (int xx = x; xx < x + w; xx++) px(i, xx, yy, c);
    }

    static int mix(int a, int b, double t) {
        t = Math.max(0, Math.min(1, t));
        int r = (int) ((a >> 16 & 255) * (1 - t) + (b >> 16 & 255) * t), g = (int) ((a >> 8 & 255) * (1 - t) + (b >> 8 & 255) * t), bl = (int) ((a & 255) * (1 - t) + (b & 255) * t);
        return 0xFF000000 | r << 16 | g << 8 | bl;
    }

    /** A gradient from top to bottom in {@code steps} flat bands, as pixel art has it. */
    private static void sky(BufferedImage i, int top, int bottom, int steps) {
        for (int y = 0; y < i.getHeight(); y++) {
            int c = mix(top, bottom, (double) (y * steps / i.getHeight()) / (steps - 1));
            for (int x = 0; x < i.getWidth(); x++) i.setRGB(x, y, c);
        }
    }

    /** A ball lit from the top left. */
    static void ball(BufferedImage i, double cx, double cy, double r, int light, int mid, int dark) {
        for (int y = 0; y < i.getHeight(); y++) for (int x = 0; x < i.getWidth(); x++) {
            double dx = x + 0.5 - cx, dy = y + 0.5 - cy, d = Math.hypot(dx, dy);
            if (d > r) continue;
            double l = Math.hypot(dx + r * 0.35, dy + r * 0.4) / r;
            px(i, x, y, l < 0.45 ? light : l < 1.05 ? mid : dark);
        }
    }

    // ---------------------------------------------------------------- the three scenes (52 x 34)

    private static BufferedImage scene() {
        return new BufferedImage(52, 34, BufferedImage.TYPE_INT_ARGB);
    }

    /** Bubbles in her meadow at dusk. */
    private static BufferedImage bubble() {
        BufferedImage i = scene();
        sky(i, 0xFF3A1C78, 0xFFF08CC8, 8);
        for (int[] s : new int[][]{{4, 3}, {11, 7}, {46, 4}, {40, 9}, {17, 2}, {34, 3}, {49, 12}}) px(i, s[0], s[1], 0xFFFFF2D8);
        // far hills, trees, the meadow
        for (int x = 0; x < 52; x++) {
            int far = 19 - (int) Math.round(2.5 * Math.sin(x / 7.0) + 1.5 * Math.sin(x / 3.1 + 1)), near = 24 - (int) Math.round(1.2 * Math.sin(x / 6.0 + 2));
            for (int y = far; y < 34; y++) px(i, x, y, 0xFF7A3A9C);
            for (int y = near; y < 34; y++) px(i, x, y, y == near ? 0xFF8BE06A : 0xFF3F9A48);
        }
        for (int[] t : new int[][]{{6, 13}, {45, 12}}) {
            rect(i, t[0], t[1] + 5, 2, 7, 0xFF5A3418);
            rect(i, t[0] - 3, t[1], 8, 6, 0xFFE05AA8);
            rect(i, t[0] - 2, t[1] - 2, 6, 2, 0xFFFF8CCB);
            rect(i, t[0] - 3, t[1] + 4, 8, 2, 0xFFA83A86);
        }
        // herself
        for (int x = 17; x < 36; x++) px(i, x, 25, 0xFF2C6E36);
        ball(i, 26, 15.5, 10.6, 0xFF2A0F4A, 0xFF2A0F4A, 0xFF2A0F4A);
        ball(i, 26, 15.5, 9.6, 0xFFDDA8FF, 0xFFA25AF0, 0xFF6A2CB8);
        rect(i, 20, 9, 3, 2, 0xFFFFFFFF);
        px(i, 19, 11, 0xFFFFFFFF);
        for (int ex : new int[]{21, 28}) {
            rect(i, ex, 13, 3, 4, 0xFFFFFFFF);
            rect(i, ex + 1, 14, 2, 3, 0xFF20102E);
            px(i, ex + 1, 14, 0xFFFFFFFF);
        }
        for (int[] m : new int[][]{{24, 19}, {25, 20}, {26, 20}, {27, 19}}) px(i, m[0], m[1], 0xFF3A1258);
        px(i, 20, 18, 0xFFFF9AD8);
        px(i, 31, 18, 0xFFFF9AD8);
        return i;
    }

    /** A volcano, a tornado and a meteor over a little house. */
    private static BufferedImage disasters() {
        BufferedImage i = scene();
        sky(i, 0xFF1E1018, 0xFFD8481C, 8);
        for (int[] c : new int[][]{{0, 2, 14}, {9, 4, 12}, {24, 1, 12}, {33, 3, 18}}) {
            rect(i, c[0], c[1], c[2], 2, 0xFF4A2430);
            rect(i, c[0] + 2, c[1] - 1, c[2] - 5, 1, 0xFF6A3440);
        }
        // the volcano with its lava
        for (int y = 11; y < 34; y++) {
            int half = 3 + (y - 11) * 13 / 16;
            for (int x = 26 - half; x <= 26 + half; x++) px(i, x, y, x < 26 - half / 3 ? 0xFF5A3A3A : x > 26 + half / 3 ? 0xFF2A181C : 0xFF43282C);
        }
        rect(i, 23, 11, 7, 1, 0xFFFFE24A);
        rect(i, 24, 12, 5, 1, 0xFFFF8A1A);
        for (int y = 12; y < 26; y++) {
            int x = 25 + (int) Math.round(1.4 * Math.sin(y / 2.2));
            rect(i, x, y, 2, 1, y % 4 == 0 ? 0xFFFFE24A : 0xFFFF7A1A);
            if (y > 16) px(i, 29 + (y - 16) / 3, y, 0xFFFF5A1A);
        }
        for (int[] s : new int[][]{{26, 9}, {25, 7}, {28, 8}, {23, 8}, {30, 6}, {21, 6}, {27, 5}, {32, 9}, {20, 10}}) px(i, s[0], s[1], (s[0] & 1) == 0 ? 0xFFFFE24A : 0xFFFF8A1A);
        // the tornado
        for (int y = 5; y < 26; y++) {
            double half = 7.5 - (y - 5) * 0.31;
            int mid = 43 + (int) Math.round(1.6 * Math.sin(y / 2.6));
            for (int x = (int) Math.round(mid - half); x <= mid + half; x++) px(i, x, y, (x + y * 2) % 7 < 2 ? 0xFFE4DEE6 : (x + y) % 3 == 0 ? 0xFF8E8496 : 0xFFB4AABA);
        }
        // the meteor
        for (int k = 0; k < 9; k++) {
            int c = k < 3 ? 0xFFFFE24A : k < 6 ? 0xFFFF8A1A : 0xFFC8341A;
            px(i, 9 - k, 11 - k, c);
            px(i, 10 - k, 11 - k, c);
            if (k < 6) px(i, 9 - k, 12 - k, c);
        }
        ball(i, 11, 13, 3, 0xFFB08070, 0xFF6E4840, 0xFF3A2222);
        // the ground and the house
        rect(i, 0, 25, 52, 9, 0xFF2E4A26);
        rect(i, 0, 25, 52, 1, 0xFF5A8A3A);
        rect(i, 5, 20, 8, 6, 0xFFC8A070);
        rect(i, 8, 22, 2, 4, 0xFF5A3418);
        for (int k = 0; k < 4; k++) rect(i, 4 + k, 19 - k, 10 - 2 * k, 1, 0xFF9A2A22);
        return i;
    }

    /** A factory in the sunset, gold riding the belt in front of it. */
    private static BufferedImage factory() {
        BufferedImage i = scene();
        sky(i, 0xFF24446E, 0xFFFFC46A, 8);
        ball(i, 43, 11, 4.5, 0xFFFFF4C0, 0xFFFFE27A, 0xFFFFD25A);
        // smoke from the two chimneys
        for (double[] s : new double[][]{{10, 5, 2.6}, {14, 3, 3.2}, {19, 2, 2.4}, {20, 7, 2.2}, {24, 5, 2.8}, {29, 4, 2.2}}) ball(i, s[0], s[1], s[2], 0xFFF2EEF0, 0xFFCFC8D0, 0xFFA8A0AC);
        for (int x : new int[]{7, 17}) {
            rect(i, x, 7 + (x == 17 ? 2 : 0), 4, 17, 0xFFB03A34);
            rect(i, x + 3, 7 + (x == 17 ? 2 : 0), 1, 17, 0xFF74201E);
            rect(i, x, 10, 4, 2, 0xFFF0ECE8);
        }
        // the hall with its saw-tooth roof and lit windows
        rect(i, 4, 17, 36, 9, 0xFF6C7480);
        rect(i, 4, 17, 36, 1, 0xFF9AA4B2);
        for (int k = 0; k < 4; k++) for (int y = 0; y < 5; y++) rect(i, 4 + k * 9 + (4 - y) * 2, 12 + y, 9 - (4 - y) * 2, 1, y == 0 ? 0xFFC8D0DA : 0xFF8A3A34);
        for (int x : new int[]{7, 14, 21, 28}) {
            rect(i, x, 19, 5, 3, 0xFFFFE27A);
            rect(i, x + 2, 19, 1, 3, 0xFF5A6068);
        }
        rect(i, 34, 19, 4, 7, 0xFF2C3038);
        // the belt
        rect(i, 0, 25, 52, 9, 0xFF3A3E46);
        for (int x = 0; x < 52; x++) px(i, x, 25, (x / 2) % 2 == 0 ? 0xFF14161A : 0xFFF2C230);
        for (int x : new int[]{4, 23, 43}) {
            rect(i, x, 20, 6, 5, 0xFF8A5E00);
            rect(i, x + 1, 21, 4, 3, 0xFFFFC21A);
            rect(i, x + 1, 21, 3, 1, 0xFFFFF0A0);
        }
        return i;
    }

    // ---------------------------------------------------------------- putting it together

    private static final int BODY = 0xFF1C1A21, BODY_L = 0xFF38343F, BODY_D = 0xFF100E14, EDGE = 0xFF08070A, RED = 0xFFD81E2C, RED_D = 0xFF7A0A14;

    /** A frame round a card with cut corners. */
    static void frame(BufferedImage i, int x, int y, int w, int h, int light, int dark) {
        for (int k = 1; k < w - 1; k++) {
            px(i, x + k, y, light);
            px(i, x + k, y + h - 1, dark);
        }
        for (int k = 1; k < h - 1; k++) {
            px(i, x, y + k, light);
            px(i, x + w - 1, y + k, dark);
        }
        for (int[] c : new int[][]{{0, 0}, {w - 1, 0}, {0, h - 1}, {w - 1, h - 1}}) px(i, x + c[0], y + c[1], BODY);
        for (int[] c : new int[][]{{1, 1}, {w - 2, 1}, {1, h - 2}, {w - 2, h - 2}}) px(i, x + c[0], y + c[1], mix(light, dark, 0.5));
    }

    /** A big card: the scene, its frame and the name on a dark strip. */
    private static void card(BufferedImage i, int col, BufferedImage scene, String name, int light, int dark) {
        int x = 7 + 54 * col, y = 17;
        for (int yy = 0; yy < 34; yy++) for (int xx = 0; xx < 52; xx++) {
            int c = scene.getRGB(xx, yy);
            px(i, x + 1 + xx, y + 1 + yy, yy >= 24 ? mix(c, 0xFF0C0A10, yy == 24 ? 0.55 : 0.82) : c);
        }
        frame(i, x, y, 54, 36, light, dark);
        centred(i, name, x, 54, y + 28, 0xFFFFFFFF);
    }

    /** A small card, one row high: an icon and a name in one or two lines on a coloured strip. */
    private static void strip(BufferedImage i, int slot, int row, BufferedImage icon, String name, String second, int light, int mid, int dark) {
        int x = 7 + 18 * slot, y = 17 + 18 * row;
        for (int yy = 0; yy < 16; yy++) rect(i, x + 1, y + 1 + yy, 52, 1, mix(mid, dark, yy / 15.0));
        frame(i, x, y, 54, 18, light, dark);
        if (icon != null) for (int yy = 0; yy < 16; yy++) for (int xx = 0; xx < 16; xx++) {
            int c = icon.getRGB(xx, yy);
            if ((c >>> 24) > 127) px(i, x + 2 + xx, y + 1 + yy, c);
        }
        centred(i, name, x + 18, 35, second == null ? y + 7 : y + 3, 0xFFFFFFFF);
        if (second != null) centred(i, second, x + 18, 35, y + 10, 0xFFFFFFFF);
    }

    /** A row's name over two slots: a coloured tab pointing at its games. */
    static void label(BufferedImage i, int col, int row, String name, int light, int dark) {
        int x = 7 + 18 * col, y = 17 + 18 * row;
        for (int yy = 2; yy < 16; yy++) {
            int tip = Math.min(yy - 2, 15 - yy) / 2;
            rect(i, x + 1, y + yy, 32 + Math.min(2, tip), 1, mix(light, dark, (yy - 2) / 13.0));
        }
        rect(i, x + 1, y + 2, 32, 1, mix(light, 0xFFFFFFFF, 0.35));
        centred(i, name, x, 35, y + 7, 0xFFFFFFFF);
    }

    /** A slot in the colour of its row. */
    static void slot(BufferedImage i, int col, int row, int tint) {
        int x = 7 + 18 * col, y = 17 + 18 * row, fill = mix(BODY, tint, 0.26), light = mix(BODY, tint, 0.62), dark = mix(BODY_D, tint, 0.18);
        rect(i, x + 1, y + 1, 16, 16, fill);
        for (int k = 1; k < 17; k++) {
            px(i, x + k, y, dark);
            px(i, x, y + k, dark);
            px(i, x + k, y + 17, light);
            px(i, x + 17, y + k, light);
        }
    }

    /** An empty menu of {@code rows} rows: the dark body with the red line, no slots but the player's own. */
    static BufferedImage base(int rows) {
        int H = 114 + 18 * rows;
        BufferedImage i = new BufferedImage(W, H, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = i.createGraphics();
        g.setColor(new Color(EDGE));
        g.fillRect(1, 0, W - 2, H);
        g.fillRect(0, 1, W, H - 2);
        g.dispose();
        rect(i, 1, 1, W - 2, H - 2, BODY);
        rect(i, 1, 1, W - 3, 1, BODY_L);
        rect(i, 1, 1, 1, H - 3, BODY_L);
        rect(i, 2, H - 2, W - 3, 1, BODY_D);
        rect(i, W - 2, 2, 1, H - 3, BODY_D);
        // the red line along the top and a shine in its middle
        for (int x = 3; x < W - 3; x++) {
            px(i, x, 3, mix(0xFFFF8088, RED, Math.abs(x - W / 2.0) / 60));
            px(i, x, 4, RED_D);
        }
        // a thin line and the player's own slots, quieter than the menu
        rect(i, 7, 17 + 18 * rows + 3, 162, 1, RED_D);
        for (int r = 0; r < 4; r++) for (int c = 0; c < 9; c++) {
            int x = 7 + 18 * c, y = 18 * rows + (r < 3 ? 30 + 18 * r : 88);
            rect(i, x + 1, y + 1, 16, 16, 0xFF2A2731);
            for (int k = 1; k < 17; k++) {
                px(i, x + k, y, BODY_D);
                px(i, x, y + k, BODY_D);
                px(i, x + k, y + 17, 0xFF46414F);
                px(i, x + 17, y + k, 0xFF46414F);
            }
        }
        return i;
    }

    /** The compass; {@code icons} = the pack's flat icons (PackIcons). */
    static BufferedImage image(Lang.Language l, Map<String, BufferedImage> icons) {
        boolean cs = l == Lang.Language.CS;
        BufferedImage i = base(6);
        card(i, 0, bubble(), cs ? "BUBLINA" : "BUBBLES", 0xFFE0A0FF, 0xFF6A2CB8);
        card(i, 1, disasters(), cs ? "KATASTROFY" : "DISASTERS", 0xFFFFA04A, 0xFF9A2414);
        card(i, 2, factory(), "FACTORY", 0xFFFFE07A, 0xFF9A6A10);
        strip(i, 0, 2, icons.get("tw_tower"), "ROGUELIKE", "TOWER", 0xFFFF9A6A, 0xFF8A2A22, 0xFF3E1016);
        strip(i, 3, 2, icons.get("g_spy"), "FIND THE", "SPY", 0xFF8AD8F0, 0xFF1E5A78, 0xFF0E2438);
        BufferedImage play = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
        for (int x = 0; x < 9; x++) for (int y = -5 + (x + 1) / 2; y <= 5 - (x + 1) / 2; y++) {
            px(play, 5 + x, 9 + y, 0xFF0A3A18);
            px(play, 4 + x, 8 + y, y < 0 ? 0xFFFFFFFF : 0xFFD8F6DC);
        }
        strip(i, 6, 2, play, cs ? "HRAJ" : "PLAY", cs ? "HNED" : "NOW", 0xFFA8F0A0, 0xFF2E9E48, 0xFF125424);

        int games = 0xFFE8424E, worlds = 0xFF3CCB5A, lobby = 0xFF4A9CF0;
        label(i, 0, 3, cs ? "MINIHRY" : "GAMES", games, 0xFF7A1420);
        for (int c = 2; c < 9; c++) slot(i, c, 3, games);
        label(i, 0, 4, cs ? "SVĚTY" : "WORLDS", worlds, 0xFF14602A);
        strip(i, 2, 4, icons.get("g_survival"), "SURVIVAL", null, 0xFF8AE08A, 0xFF2E7A3A, 0xFF12381C);
        strip(i, 6, 4, icons.get("g_skyblock"), "SKYBLOCK", null, 0xFF9ADCF8, 0xFF2A6E9A, 0xFF10304A);
        label(i, 0, 5, "LOBBY", lobby, 0xFF164A8A);
        for (int c = 2; c < 9; c++) slot(i, c, 5, lobby);
        return i;
    }
}
