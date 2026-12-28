package eu.theredline.core;

import java.awt.image.BufferedImage;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * What the board on the right is painted with: its panel (a head per place, a body per number of lines), its letters and
 * the pieces of lines and bars - all glyphs of four fonts of the resource pack. {@link Sidebar} lays them out.
 *
 * <p>How the game draws a board (Hud.displayScoreboardSidebar): two dark see-through boxes, the title over them, then
 * line after line, each one over the last thing it touches. The whole panel is therefore part of the title: one glyph
 * for the head, one for the coloured edge, one for the body, next to each other and never over each other, because
 * inside one text the game may draw glyphs in any order. The words on the head belong to the first line.</p>
 */
final class SideArt {
    private SideArt() {}

    /** Room for the words, in pixels. The board is always this wide, so it does not jump when a number grows. */
    static final int WIDTH = 120;
    /** The panel around the words: this much more on the left, 3 on the right (that is the edge of the screen). */
    private static final int LEFT = 5, RIGHT = 3;
    /** The head's height, how much lower than its lower edge the first line starts, the rim under the last line. */
    static final int HEAD = 28, GAP = 3, FOOT = 3;
    static final int LINES = 15;

    /** Fonts: words, labels (small capitals), and the two raised ones for the head's name and the line under it. */
    static final String WORDS = "rlgmng:side", LABELS = "rlgmng:side_label", TITLE = "rlgmng:side_title", UNDER = "rlgmng:side_under";

    private static final char BACK = 0xE400, HEADS = 0xE410, BODIES = 0xE440, EDGES = 0xE450, LINE = 0xE460, BAR = 0xE468, RULE = 0xE470, ICONS = 0xE480;

    // ---------------------------------------------------------------- letters

    /** Rows 0-6 stand on the line, 7 and 8 hang under it. */
    private static final Map<Character, String[]> LETTERS = new LinkedHashMap<>();

    private static void letters(String all, String... rows) {
        // a row of letters: every row of the drawing holds the same row of each letter, divided by spaces
        String[][] cut = new String[rows.length][];
        for (int y = 0; y < rows.length; y++) cut[y] = rows[y].trim().split(" +");
        for (int k = 0; k < all.length(); k++) {
            String[] g = new String[rows.length];
            for (int y = 0; y < rows.length; y++) g[y] = cut[y][k];
            LETTERS.put(all.charAt(k), g);
        }
    }

    static {
        letters("ABCDEFGHIJKLM",
                ".##. ###. .##. ###. #### #### .##. #..# ### ..## #..# #... #...#",
                "#..# #..# #..# #..# #... #... #..# #..# .#. ...# #..# #... ##.##",
                "#..# #..# #... #..# #... #... #... #..# .#. ...# #.#. #... #.#.#",
                "#### ###. #... #..# ###. ###. #.## #### .#. ...# ##.. #... #.#.#",
                "#..# #..# #... #..# #... #... #..# #..# .#. ...# #.#. #... #...#",
                "#..# #..# #..# #..# #... #... #..# #..# .#. #..# #..# #... #...#",
                "#..# ###. .##. ###. #### #... .##. #..# ### .##. #..# #### #...#");
        letters("NOPQRSTUVWXYZ",
                "#..# .##. ###. .##. ###. .### ##### #..# #...# #...# #..# #...# ####",
                "##.# #..# #..# #..# #..# #... ..#.. #..# #...# #...# #..# #...# ...#",
                "##.# #..# #..# #..# #..# #... ..#.. #..# #...# #...# .##. .#.#. ..#.",
                "#.## #..# ###. #..# ###. .##. ..#.. #..# #...# #.#.# .##. ..#.. ..#.",
                "#.## #..# #... #..# #.#. ...# ..#.. #..# .#.#. #.#.# .##. ..#.. .#..",
                "#..# #..# #... #.#. #..# ...# ..#.. #..# .#.#. ##.## #..# ..#.. #...",
                "#..# .##. #... .#.# #..# ###. ..#.. .##. ..#.. #...# #..# ..#.. ####");
        letters("abcdefghijklm",
                ".... #... .... ...# .... .## .... #... # ..# #... #. .....",
                ".... #... .... ...# .... #.. .... #... . ... #... #. .....",
                ".##. ###. .### .### .##. ### .### ###. # ..# #..# #. ##.#.",
                "...# #..# #... #..# #..# #.. #..# #..# # ..# #.#. #. #.#.#",
                ".### #..# #... #..# #### #.. #..# #..# # ..# ##.. #. #.#.#",
                "#..# #..# #... #..# #... #.. #..# #..# # ..# #.#. #. #.#.#",
                ".### ###. .### .### .### #.. .### #..# # ..# #..# .# #.#.#",
                ".... .... .... .... .... ... ...# .... . #.# .... .. .....",
                ".... .... .... .... .... ... ###. .... . .#. .... .. .....");
        letters("nopqrstuvwxyz",
                ".... .... .... .... ... .... .#. .... ... ..... ... .... ....",
                ".... .... .... .... ... .... .#. .... ... ..... ... .... ....",
                "###. .##. ###. .### #.# .### ### #..# #.# #...# #.# #..# ####",
                "#..# #..# #..# #..# ##. #... .#. #..# #.# #.#.# #.# #..# ...#",
                "#..# #..# #..# #..# #.. .##. .#. #..# #.# #.#.# .#. #..# .##.",
                "#..# #..# #..# #..# #.. ...# .#. #..# #.# #.#.# #.# #..# #...",
                "#..# .##. ###. .### #.. ###. ..# .### .#. .#.#. #.# .### ####",
                ".... .... #... ...# ... .... ... .... ... ..... ... ...# ....",
                ".... .... #... ...# ... .... ... .... ... ..... ... ###. ....");
        letters("0123456789",
                ".##. ..#. .##. ###. #..# #### .##. #### .##. .##.",
                "#..# .##. #..# ...# #..# #... #... ...# #..# #..#",
                "#..# ..#. ...# ...# #..# ###. #... ...# #..# #..#",
                "#..# ..#. ..#. .##. #### ...# ###. ..#. .##. .###",
                "#..# ..#. .#.. ...# ...# ...# #..# ..#. #..# ...#",
                "#..# ..#. #... ...# ...# #..# #..# .#.. #..# ...#",
                ".##. .### #### ###. ...# .##. .##. .#.. .##. .##.");
        letters(".,:;!?+-/\\()[]'\"#%&*=<>_@$|~`^{}",
                ". .. . .. # ##. ... ... ..# #.. .# #. ## ## # #.# .#.#. ##..# .#.. ... ... ..# #.. .... .###. ..#.. # ..... #. .#. .## ##.",
                ". .. # .# # ..# ... ... ..# #.. #. .# #. .# # #.# ##### ##.#. #.#. #.# ... .#. .#. .... #...# .#### # ..... .# #.# .#. .#.",
                ". .. . .. # ..# .#. ... ..# #.. #. .# #. .# . ... .#.#. ...#. #.#. .#. ### #.. ..# .... #.### #.#.. # .#..# .. ... .#. .#.",
                ". .. . .. # .#. ### ### .#. .#. #. .# #. .# . ... .#.#. ..#.. .#.. #.# ... .#. .#. .... #.#.# .###. # #.##. .. ... #.. ..#",
                ". .. . .. # .#. .#. ... #.. ..# #. .# #. .# . ... ##### .#... #.## ... ### ..# #.. .... #.### ..#.# # ..... .. ... .#. .#.",
                ". .# . .# . ... ... ... #.. ..# #. .# #. .# . ... .#.#. .#.## #.#. ... ... ... ... .... #.... ####. # ..... .. ... .#. .#.",
                "# .# # .# # .#. ... ... #.. ..# .# #. ## ## . ... ..... #..## .#.# ... ... ... ... .... .###. ..#.. # ..... .. ... .## ##.",
                ". #. . #. . ... ... ... ... ... .. .. .. .. . ... ..... ..... .... ... ... ... ... #### ..... ..... # ..... .. ... ... ...");
        letters("·•…×→←▸–≥✦★",
                ". ... ..... ... ..... ..... .. .... ... ..... ..#..",
                ". ... ..... ... ..#.. ..#.. #. .... #.. ..#.. ..#..",
                ". ### ..... #.# ...#. .#... ## .... .#. .###. #####",
                "# ### ..... .#. ##### ##### ## #### ..# ##### .###.",
                ". ### ..... #.# ...#. .#... ## .... .#. .###. .###.",
                ". ... ..... ... ..#.. ..#.. #. .... #.. ..#.. #...#",
                ". ... #.#.# ... ..... ..... .. .... ### ..... .....");
        // letters with a mark: the plain letter and ' v o : ^ , . /
        for (String m : ("Áa' Čcv Ďdv Éé' Ěev Íi' Ňnv Óo' Řrv Šsv Ťtv Úu' Ůuo Ýy' Žzv Ľl' Ĺl' Ŕr' Ôo^ Äa: Öo: Üu: Ąa, Ćc' Ęe, Łl/ Ńn' Śs' Źz' Żz. "
                + "áa' čcv ďdr ée' ěev íi' ňnv óo' řrv šsv ťtr úu' ůuo ýy' žzv ľlr ĺl' ŕr' ôo^ äa: öo: üu: ąa, ćc' ęe, łl/ ńn' śs' źz' żz.").split(" ")) {
            char c = m.charAt(0);
            char base = "éÉ".indexOf(m.charAt(1)) >= 0 ? 'e' : m.charAt(1);
            LETTERS.put(c, marked(LETTERS.get(Character.isUpperCase(c) ? Character.toUpperCase(base) : base), m.charAt(2), Character.isUpperCase(c)));
        }
        String[] sharp = {"....", ".##.", "#..#", "#.#.", "#..#", "#..#", "#.#."};
        LETTERS.put('ß', sharp);
    }

    /** Adds the mark; a marked letter has two more rows on top (index 0 = two above the line of capitals). */
    private static String[] marked(String[] plain, char mark, boolean capital) {
        int w = plain[0].length() + (mark == 'r' ? 2 : 0);
        boolean[][] px = new boolean[11][w];
        for (int y = 0; y < plain.length; y++) for (int x = 0; x < plain[y].length(); x++) if (plain[y].charAt(x) == '#') {
            // a capital gives up its second row so that the mark has room above it
            int to = capital ? y == 0 ? 3 : y == 1 ? -1 : y + 2 : y + 2;
            if (to >= 0) px[to][x] = true;
        }
        if (plain == LETTERS.get('i')) px[2][0] = false;
        int mid = (w - 1) / 2, top = capital ? 0 : 1;
        if (mark != 'r' && mark != ',' && mark != '/' && w < 3) {
            // an i is too narrow for a mark
            boolean[][] wide = new boolean[11][3];
            for (int y = 0; y < 11; y++) for (int x = 0; x < w; x++) wide[y][x + 1] = px[y][x];
            px = wide;
            w = 3;
            mid = 1;
        }
        int l = Math.max(0, w == 4 ? 1 : mid - 1), r = Math.min(w - 1, l + 2);
        switch (mark) {
            case '\'' -> { px[top][mid + 1] = true; px[top + 1][mid] = true; }
            case 'v' -> { px[top][w == 4 ? 0 : l] = true; px[top][w == 4 ? 3 : r] = true; px[top + 1][mid] = true; if (w == 4) px[top + 1][mid + 1] = true; }
            case '^' -> { px[top + 1][w == 4 ? 0 : l] = true; px[top + 1][w == 4 ? 3 : r] = true; px[top][mid] = true; if (w == 4) px[top][mid + 1] = true; }
            case 'o' -> { px[top][mid] = true; px[top][mid + 1] = true; px[top + 1][mid] = true; px[top + 1][mid + 1] = true; }
            case ':' -> { px[top + 1][0] = true; px[top + 1][w - 1] = true; }
            case '.' -> px[top + 1][mid] = true;
            case 'r' -> { px[2][w - 1] = true; px[3][w - 1] = true; }
            case ',' -> { px[9][w - 1] = true; }
            case '/' -> { px[5][Math.min(w - 1, 1)] = true; px[6][0] = true; }
            default -> { }
        }
        String[] out = new String[11];
        for (int y = 0; y < 11; y++) {
            StringBuilder s = new StringBuilder();
            for (int x = 0; x < w; x++) s.append(px[y][x] ? '#' : '.');
            out[y] = s.toString();
        }
        return out;
    }

    private static final int CELL = 6;
    /** How high over the first line the two texts of the head stand. The game wants a glyph at least as high as that, so theirs are tall and empty below. */
    private static final int TITLE_UP = 7 + GAP + HEAD - 6, UNDER_UP = 7 + GAP + HEAD - 14;

    private static BufferedImage clear(int w, int h) {
        return new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
    }

    /** All the letters in one row; row 0 of the picture is two pixels above the capitals. */
    private static BufferedImage wordSheet() {
        BufferedImage i = clear(CELL * LETTERS.size(), 11);
        int k = 0;
        for (String[] g : LETTERS.values()) {
            int from = g.length == 11 ? 0 : 2;
            for (int y = 0; y < g.length; y++) for (int x = 0; x < g[y].length(); x++) if (g[y].charAt(x) == '#') i.setRGB(CELL * k + x, from + y, 0xFFFFFFFF);
            k++;
        }
        return i;
    }

    /** The small capitals are those of the menus ({@link CompassArt}); small letters look the same. */
    private static String labelChars() {
        StringBuilder s = new StringBuilder();
        for (char c : CompassArt.FONT.keySet()) if (c != '¤' && c != '◆') s.append(c);
        for (char c : CompassArt.MARKED.keySet()) s.append(c);
        return s.toString();
    }

    private static BufferedImage labelSheet(int height) {
        String all = labelChars();
        BufferedImage i = clear(CELL * all.length(), height);
        for (int k = 0; k < all.length(); k++) {
            char c = all.charAt(k);
            String[] g = CompassArt.letter(c);
            for (int y = 0; y < 5; y++) for (int x = 0; x < g[0].length(); x++) if (g[y].charAt(x) == '#') i.setRGB(CELL * k + x, 3 + y, 0xFFFFFFFF);
            String m = CompassArt.MARKED.get(c);
            if (m == null) continue;
            int mid = CELL * k + g[0].length() / 2, first = CELL * k;
            char kind = m.charAt(1);
            if (kind == '\'') {
                i.setRGB(Math.min(mid + 1, first + CELL - 1), 0, 0xFFFFFFFF);
                i.setRGB(mid, 1, 0xFFFFFFFF);
            } else for (int[] d : kind == 'v' ? new int[][]{{-1, 0}, {1, 0}, {0, 1}} : new int[][]{{0, 0}, {-1, 1}, {1, 1}})
                if (mid + d[0] >= first) i.setRGB(mid + d[0], d[1], 0xFFFFFFFF);
        }
        return i;
    }

    /** The letters of the names on the head: the title font's, each with its own shadow under it. */
    private static BufferedImage titleSheet() {
        String all = PackIcons.TITLE_CHARS;
        BufferedImage i = clear(CELL * all.length(), TITLE_UP);
        for (int k = 0; k < all.length(); k++) {
            String[] g = PackIcons.TITLE[k];
            for (int pass = 0; pass < 2; pass++) for (int y = 0; y < g.length; y++) for (int x = 0; x < g[y].length(); x++)
                if (g[y].charAt(x) == '#') i.setRGB(CELL * k + x, y + 1 - pass, pass == 0 ? 0xFF140C14 : y >= 5 ? 0xFFE2E2E2 : 0xFFFFFFFF);
        }
        return i;
    }

    // ---------------------------------------------------------------- the panel

    private static final int DARK = 0xFF17151C, DEEP = 0xFF0F0D13;
    /** How much of the world the panel hides, and how much of it the game's own box under it already does. */
    private static final double COVER = 0.80, BOX = 0.30, TITLE_BOX = 0.40;

    /** The panel's colour where the game's box lies under it, so that both together come out as {@link #COVER} everywhere. */
    private static int glass(int colour, double box) {
        double own = 1 - (1 - COVER) / (1 - box), bright = COVER / own;
        int a = (int) Math.round(own * 255), r = (int) Math.min(255, (colour >> 16 & 255) * bright), g = (int) Math.min(255, (colour >> 8 & 255) * bright), b = (int) Math.min(255, (colour & 255) * bright);
        return a << 24 | r << 16 | g << 8 | b;
    }

    /** The body under {@code n} lines. The coloured edge on its left is a glyph of its own. */
    private static BufferedImage body(int n) {
        int w = LEFT - 2 + WIDTH + RIGHT, h = GAP + 9 * n + FOOT;
        BufferedImage i = clear(w, h);
        for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) {
            double box = x < LEFT - 4 || x >= w - 1 || y >= h - FOOT ? 0 : y < GAP - 1 ? TITLE_BOX : BOX;
            int c = CompassArt.mix(DARK, DEEP, y / (double) h);
            // a shade right under the head, a lighter hairline along the right side
            if (y == 0) c = 0xFF08070A;
            else if (y == h - 1) c = 0xFF2A2731;
            i.setRGB(x, y, glass(c, box));
        }
        return i;
    }

    private static BufferedImage edge(int n) {
        int h = GAP + 9 * n + FOOT;
        BufferedImage i = clear(2, h);
        for (int y = 0; y < h; y++) {
            int v = (int) Math.round(255 - 150.0 * y / h);
            i.setRGB(0, y, y == h - 1 ? 0x01000000 : 0xFF000000 | v << 16 | v << 8 | v);
            v = v * 6 / 10;
            i.setRGB(1, y, 0xFF000000 | v << 16 | v << 8 | v);
        }
        return i;
    }

    /** The head: the game's colour with fast stripes, its picture on the left in a darker field. */
    static BufferedImage head(SideLook look, Map<String, BufferedImage> icons) {
        int w = LEFT + WIDTH + RIGHT, h = HEAD, c = 0xFF000000 | look.colour, black = 0xFF0C0A10;
        // (empty rows under it, see TITLE_UP)
        BufferedImage i = clear(w, h + GAP);
        for (int y = 0; y < h - 1; y++) for (int x = 0; x < w; x++) {
            double t = Math.floor(y / 4.0) * 4 / h;
            int p = CompassArt.mix(CompassArt.mix(c, black, 0.40), CompassArt.mix(c, black, 0.74), t);
            // stripes leaning to the right, stronger towards the right side
            int s = Math.floorMod(x + y, 14);
            if (x > 58 && s < 6) p = CompassArt.mix(p, c, 0.05 + 0.13 * (x - 58) / (w - 58.0));
            if (x < 26) p = CompassArt.mix(p, black, 0.42);
            if (x == 26) p = CompassArt.mix(c, black, 0.62);
            i.setRGB(x, y, p);
        }
        // light along the top, the line under the head with a shine in it, the edge on the left
        for (int x = 1; x < w; x++) i.setRGB(x, 0, CompassArt.mix(c, 0xFFFFFFFF, x < 26 ? 0.1 : 0.35));
        for (int x = 0; x < w; x++) {
            i.setRGB(x, h - 3, CompassArt.mix(0xFFFFFFFF, c, 0.25 + Math.min(0.75, Math.abs(x - w * 0.55) / 50)));
            i.setRGB(x, h - 2, CompassArt.mix(c, black, 0.45));
            i.setRGB(x, h - 1, 0xFF08070A);
        }
        for (int y = 1; y < h; y++) {
            i.setRGB(0, y, c);
            i.setRGB(1, y, CompassArt.mix(c, black, 0.4));
        }
        i.setRGB(0, 0, 0);
        i.setRGB(1, 0, c);
        BufferedImage pic = look == SideLook.BUBBLE ? bubble() : icons.get(look.icon);
        if (pic != null) for (int pass = 0; pass < 2; pass++) for (int y = 0; y < 16; y++) for (int x = 0; x < 16; x++) {
            int p = pic.getRGB(x * pic.getWidth() / 16, y * pic.getHeight() / 16);
            if ((p >>> 24) > 127) CompassArt.px(i, 6 + x + 1 - pass, 5 + y + 1 - pass, pass == 0 ? 0xFF08070A : 0xFF000000 | p);
        }
        return i;
    }

    /** Bublina's face. */
    private static BufferedImage bubble() {
        BufferedImage i = clear(16, 16);
        CompassArt.ball(i, 8, 8, 7.9, 0xFF2A0F4A, 0xFF2A0F4A, 0xFF2A0F4A);
        CompassArt.ball(i, 8, 8, 7, 0xFFDDA8FF, 0xFFA25AF0, 0xFF6A2CB8);
        CompassArt.rect(i, 4, 3, 2, 1, 0xFFFFFFFF);
        CompassArt.px(i, 3, 4, 0xFFFFFFFF);
        for (int x : new int[]{4, 9}) {
            CompassArt.rect(i, x, 6, 3, 4, 0xFFFFFFFF);
            CompassArt.rect(i, x + 1, 7, 2, 3, 0xFF20102E);
        }
        CompassArt.rect(i, 7, 12, 2, 1, 0xFF3A1258);
        CompassArt.px(i, 3, 11, 0xFFFF9AD8);
        CompassArt.px(i, 12, 11, 0xFFFF9AD8);
        return i;
    }

    // ---------------------------------------------------------------- the pack

    /** Pictures of the fonts by file name (under textures/side/). */
    static Map<String, BufferedImage> textures(Map<String, BufferedImage> icons) {
        Map<String, BufferedImage> m = new LinkedHashMap<>(plain());
        for (SideLook l : SideLook.values()) m.put("head_" + l.name().toLowerCase(), head(l, icons));
        for (int n = 1; n <= LINES; n++) {
            m.put("body_" + n, body(n));
            m.put("edge_" + n, edge(n));
        }
        return m;
    }

    /** The pictures whose glyphs differ in width (needed without the pack too, to measure with). */
    private static Map<String, BufferedImage> plain() {
        Map<String, BufferedImage> m = new LinkedHashMap<>();
        m.put("words", wordSheet());
        m.put("labels", labelSheet(9));
        m.put("under", labelSheet(UNDER_UP));
        m.put("title", titleSheet());
        m.put("icons", SideIcons.sheet());
        // (empty rows under them: the game wants a glyph at least as high as it stands over the line)
        BufferedImage line = clear(64, 7 * 3), bar = clear(64, 7 * 5), rule = clear(WIDTH - 4, 3);
        for (int k = 0; k < 7; k++) for (int x = 0; x < 1 << k; x++) {
            line.setRGB(x, 3 * k, 0xFFFFFFFF);
            for (int y = 0; y < 3; y++) bar.setRGB(x, 5 * k + y, y == 0 ? 0xFFFFFFFF : y == 1 ? 0xFFD8D8D8 : 0xFFA0A0A0);
        }
        for (int x = 0; x < WIDTH - 4; x++) rule.setRGB(x, 0, Math.max(28, 130 - x) << 24 | 0xB4AEC0);
        m.put("line", line);
        m.put("bar", bar);
        m.put("rule", rule);
        return m;
    }

    /** The four fonts by name. */
    static Map<String, String> fonts() {
        Map<String, String> m = new LinkedHashMap<>();
        StringBuilder s = start(3);
        StringBuilder all = new StringBuilder();
        for (char c : LETTERS.keySet()) all.append(c);
        provider(s, "words", 9, 11, all.toString());
        for (SideLook l : SideLook.values()) provider(s, "head_" + l.name().toLowerCase(), 7 - (9 - GAP - HEAD), HEAD + GAP, String.valueOf((char) (HEADS + l.ordinal())));
        for (int n = 1; n <= LINES; n++) {
            provider(s, "body_" + n, 7 - (9 - GAP), GAP + 9 * n + FOOT, String.valueOf((char) (BODIES + n)));
            provider(s, "edge_" + n, 7 - (9 - GAP), GAP + 9 * n + FOOT, String.valueOf((char) (EDGES + n)));
        }
        String[] lines = new String[7], bars = new String[7];
        for (int k = 0; k < 7; k++) {
            lines[k] = String.valueOf((char) (LINE + k));
            bars[k] = String.valueOf((char) (BAR + k));
        }
        provider(s, "line", 3, 3, lines);
        provider(s, "bar", 5, 5, bars);
        provider(s, "rule", 3, 3, String.valueOf(RULE));
        StringBuilder icons = new StringBuilder();
        for (int k = 0; k < SideIcons.NAMES.size(); k++) icons.append((char) (ICONS + k));
        provider(s, "icons", 7, 8, icons.toString());
        m.put("side", end(s, "minecraft:default"));
        String labels = labelChars();
        s = start(3);
        provider(s, "labels", 8, 9, labels);
        provider(s, "labels", 8, 9, small(labels));
        m.put("side_label", end(s, WORDS));
        // the head's words belong to the first line, which starts GAP under the head
        s = start(3);
        provider(s, "under", UNDER_UP, UNDER_UP, labels);
        provider(s, "under", UNDER_UP, UNDER_UP, small(labels));
        m.put("side_under", end(s, WORDS));
        s = start(4);
        provider(s, "title", TITLE_UP, TITLE_UP, PackIcons.TITLE_CHARS);
        m.put("side_title", end(s, WORDS));
        return m;
    }

    /** The same letters small, "\0" (nothing) for those that have none. */
    private static String small(String all) {
        StringBuilder s = new StringBuilder();
        for (char c : all.toCharArray()) s.append(Character.toLowerCase(c) == c ? '\0' : Character.toLowerCase(c));
        return s.toString();
    }

    private static StringBuilder start(int space) {
        StringBuilder s = new StringBuilder("{\"providers\":[{\"type\":\"space\",\"advances\":{\" \":").append(space).append(",\"\\u00A0\":").append(space).append(",\"\\u202F\":").append(space);
        for (int k = 0; k < 8; k++) s.append(',').append(q((char) (BACK + k))).append(':').append(-(1 << k)).append(',').append(q((char) (BACK + 8 + k))).append(':').append(1 << k);
        return s.append("}}");
    }

    /** What a font doesn't have comes from another: the labels' from the words', theirs (badges, other alphabets) from the game's own. */
    private static String end(StringBuilder s, String other) {
        return s.append(",{\"type\":\"reference\",\"id\":\"").append(other).append("\"}]}").toString();
    }

    private static String q(char c) {
        return String.format("\"\\u%04X\"", (int) c);
    }

    private static void provider(StringBuilder s, String file, int ascent, int height, String... rows) {
        s.append(",{\"type\":\"bitmap\",\"file\":\"rlgmng:side/").append(file).append(".png\",\"ascent\":").append(ascent).append(",\"height\":").append(height).append(",\"chars\":[");
        for (int r = 0; r < rows.length; r++) {
            s.append(r == 0 ? "\"" : ",\"");
            for (char c : rows[r].toCharArray()) s.append(String.format("\\u%04X", (int) c));
            s.append('"');
        }
        s.append("]}");
    }

    // ---------------------------------------------------------------- measuring

    /** How far each letter of each font moves the pen, worked out from the pictures the way the game does it. */
    private static final Map<String, Map<Character, Integer>> WIDTHS = new HashMap<>();

    static {
        Map<String, BufferedImage> p = plain();
        Map<Character, Integer> words = new HashMap<>(), labels = new HashMap<>(), title = new HashMap<>();
        for (int k = 0; k < 8; k++) for (Map<Character, Integer> m : java.util.List.of(words, labels, title)) {
            m.put((char) (BACK + k), -(1 << k));
            m.put((char) (BACK + 8 + k), 1 << k);
        }
        // (numbers may be divided by one of the other two spaces, depending on the server's language)
        for (char c : new char[]{' ', (char) 0xA0, (char) 0x202F}) {
            words.put(c, 3);
            labels.put(c, 3);
            title.put(c, 4);
        }
        int k = 0;
        for (char c : LETTERS.keySet()) words.put(c, ink(p.get("words"), k++) + 1);
        String all = labelChars();
        for (k = 0; k < all.length(); k++) {
            int w = ink(p.get("labels"), k) + 1;
            labels.put(all.charAt(k), w);
            labels.put(Character.toLowerCase(all.charAt(k)), w);
        }
        for (k = 0; k < PackIcons.TITLE_CHARS.length(); k++) title.put(PackIcons.TITLE_CHARS.charAt(k), ink(p.get("title"), k) + 1);
        for (k = 0; k < SideIcons.NAMES.size(); k++) words.put((char) (ICONS + k), 9);
        for (k = 0; k < 7; k++) {
            words.put((char) (LINE + k), (1 << k) + 1);
            words.put((char) (BAR + k), (1 << k) + 1);
        }
        words.put(RULE, WIDTH - 4 + 1);
        // the badges of the default font
        for (Rank r : Rank.values()) if (PackArt.hasBadge(r)) words.put((char) (PackArt.BADGE + r.ordinal()), PackArt.badge(r).getWidth() + 1);
        for (char c : new char[]{PackArt.COIN}) words.put(c, 9);
        WIDTHS.put(WORDS, words);
        WIDTHS.put(LABELS, labels);
        WIDTHS.put(UNDER, labels);
        WIDTHS.put(TITLE, title);
    }

    private static int ink(BufferedImage sheet, int cell) {
        for (int x = CELL - 1; x >= 0; x--) for (int y = 0; y < sheet.getHeight(); y++) if ((sheet.getRGB(cell * CELL + x, y) >>> 24) != 0) return x + 1;
        return 0;
    }

    /** A letter from the game's own font counts as a wide one: better too much room than too little. */
    static int width(String font, int letter) {
        Map<Character, Integer> m = WIDTHS.get(font);
        Integer w = m == null || letter > 0xFFFF ? null : m.get((char) letter);
        if (w == null && !WORDS.equals(font) && letter <= 0xFFFF) w = WIDTHS.get(WORDS).get((char) letter);
        return w == null ? 9 : w;
    }

    static int width(String font, String text) {
        return text.codePoints().map(c -> width(font, c)).sum();
    }

    // ---------------------------------------------------------------- pieces for the lines

    /** Moves the pen: letters without a picture. */
    static String move(int by) {
        StringBuilder s = new StringBuilder();
        int d = Math.abs(by);
        for (int k = 7; k >= 0; k--) while (d >= 1 << k) {
            s.append((char) (BACK + (by < 0 ? 0 : 8) + k));
            d -= 1 << k;
        }
        return s.toString();
    }

    private static String pieces(char first, int length) {
        StringBuilder s = new StringBuilder();
        for (int k = 6; k >= 0; k--) while (length >= 1 << k) {
            s.append((char) (first + k)).append((char) BACK);
            length -= 1 << k;
        }
        return s.toString();
    }

    /** A thin line this many pixels long (takes exactly that much room). */
    static String line(int length) {
        return pieces(LINE, length);
    }

    /** A thick one, for bars. */
    static String bar(int length) {
        return pieces(BAR, length);
    }

    /** The line between two groups. */
    static String rule() {
        return RULE + move(-1);
    }

    /** The picture of this name, or null. */
    static String icon(String name) {
        int k = SideIcons.NAMES.indexOf(name);
        return k < 0 ? null : String.valueOf((char) (ICONS + k));
    }

    /** What the small text of the head can be written with: its letters have no marks but the Czech ones. */
    static String under(String s) {
        StringBuilder out = new StringBuilder();
        for (char c : s.toCharArray()) {
            if (c != ' ' && !WIDTHS.get(LABELS).containsKey(c)) c = java.text.Normalizer.normalize(String.valueOf(c), java.text.Normalizer.Form.NFD).charAt(0);
            if (c == ' ' || WIDTHS.get(LABELS).containsKey(c)) out.append(c);
        }
        return out.toString();
    }

    /** The whole panel as the board's title: exactly as wide as the words, so it stays where the lines are. */
    static String panel(SideLook look, int lines) {
        int n = Math.max(1, Math.min(LINES, lines));
        return "<white><font:" + WORDS + ">" + move(-LEFT) + (char) (HEADS + look.ordinal()) + move(-(LEFT + WIDTH + RIGHT + 1))
                + look.tag() + (char) (EDGES + n) + move(-1) + "<white>" + (char) (BODIES + n) + move(-(WIDTH + RIGHT + LEFT - 2 + 1) - 2 + LEFT + WIDTH);
    }
}
