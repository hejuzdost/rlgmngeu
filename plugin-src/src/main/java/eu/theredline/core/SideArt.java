package eu.theredline.core;

import java.awt.image.BufferedImage;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * What the board on the right is painted with: its panel, its letters and the pieces of lines and bars - all glyphs of two
 * fonts of the resource pack, one for the head and one for the lines. {@link Sidebar} lays them out.
 *
 * <p>The game draws the title and then line after line, but other clients (Lunar) draw the lines first and the title last.
 * So nothing may lie over or under another text: the title brings the head, and every line its own strip of the panel.
 * Inside one text the glyphs are drawn one after another only if they are on the same page (256 x 256) of the same font:
 * each font has to fit on one page, tools/side-check watches that.</p>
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

    /** The fonts of the lines and of the head. */
    static final String WORDS = "rlgmng:side", TOP = "rlgmng:side_head";

    private static final char BACK = 0xE400, HEAD_BACK = 0xE410, HEAD_LIGHT = 0xE411, HEAD_GAP = 0xE412, PICTURES = 0xE420, STRIP = 0xE440, EDGE = 0xE441, FOOT_STRIP = 0xE442, FOOT_EDGE = 0xE443,
            LINE = 0xE460, BAR = 0xE468, RULE = 0xE470, ICONS = 0xE480, SMALL = 0xE500;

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
        // a line has nine rows for everything on it, or the next line's strip would cover the rest: tails are one row long
        LETTERS.put('g', new String[]{"....", "....", ".###", "#..#", "#..#", ".###", "...#", "##.."});
        LETTERS.put('j', new String[]{"..#", "...", "..#", "..#", "..#", "..#", "..#", "##."});
        LETTERS.put('p', new String[]{"....", "....", "###.", "#..#", "#..#", "#..#", "###.", "#..."});
        LETTERS.put('q', new String[]{"....", "....", ".###", "#..#", "#..#", "#..#", ".###", "...#"});
        LETTERS.put('y', new String[]{"....", "....", "#..#", "#..#", "#..#", ".###", "...#", "##.."});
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
            // a capital gives up its second row for the mark
            int to = capital ? y == 0 ? 3 : y == 1 ? -1 : y + 2 : y + 2;
            // under a caron a flat top would melt into it: those give up one more
            if (capital && mark == 'v' && plain[0].contains("###")) to = y == 0 ? 4 : y == 1 || y == 5 ? -1 : y == 6 ? 8 : y + 3;
            if (to >= 0) px[to][x] = true;
        }
        if (plain == LETTERS.get('i')) px[2][0] = false;
        int mid = (w - 1) / 2, top = 1;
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
    /** How high over the title's line the parts of the head stand. The game wants a glyph at least as high as that, so some are tall and empty below. */
    private static final int HEAD_UP = 7 + GAP + HEAD - 9, TITLE_UP = HEAD_UP - 6, UNDER_UP = HEAD_UP - 14, PICTURE_UP = HEAD_UP - 5;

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

    /** The small capitals are those of the menus ({@link CompassArt}). They have letters of their own from {@link #SMALL} on, see {@link #small}. */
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

    private static final int DARK = 0xFF15131A;
    /** How much of the world the panel hides, and how much of it the game's own box under it already does. */
    private static final double COVER = 0.80, BOX = 0.30, TITLE_BOX = 0.40;

    /** The panel's colour where the game's box lies under it, so that both together come out as {@link #COVER} everywhere. */
    private static int glass(int colour, double box) {
        double own = 1 - (1 - COVER) / (1 - box), bright = COVER / own;
        int a = (int) Math.round(own * 255), r = (int) Math.min(255, (colour >> 16 & 255) * bright), g = (int) Math.min(255, (colour >> 8 & 255) * bright), b = (int) Math.min(255, (colour & 255) * bright);
        return a << 24 | r << 16 | g << 8 | b;
    }

    /** The panel without its coloured edge: as wide as this. */
    private static final int BODY = LEFT - 2 + WIDTH + RIGHT;

    /** A strip of the panel: under one line (kind 0), under the last one (1) or between the head and the first (2). */
    private static BufferedImage strip(int kind) {
        int h = kind == 0 ? 9 : kind == 1 ? FOOT + 1 : GAP - 1;
        BufferedImage i = clear(BODY, h);
        for (int y = 0; y < h; y++) for (int x = 0; x < BODY; x++) {
            double box = x < LEFT - 4 || x >= BODY - 1 || kind == 1 && y > 0 ? 0 : kind == 2 ? TITLE_BOX : BOX;
            i.setRGB(x, y, glass(kind == 1 && y == h - 1 ? 0xFF2A2731 : DARK, box));
        }
        return i;
    }

    private static int grey(double v) {
        int g = (int) Math.round(255 * v);
        return 0xFF000000 | g << 16 | g << 8 | g;
    }

    /** The coloured edge on the left, white: it gets the game's colour as text. */
    private static BufferedImage edge(int h, boolean end) {
        BufferedImage i = clear(2, h);
        for (int y = 0; y < h; y++) {
            if (!end || y < h - 1) i.setRGB(0, y, grey(1));
            i.setRGB(1, y, grey(0.6));
        }
        return i;
    }

    /** The head in shades of grey (it gets the game's colour as text): a darker field for the picture, fast stripes on the right. */
    private static BufferedImage headBack() {
        int w = LEFT + WIDTH + RIGHT, h = HEAD;
        BufferedImage i = clear(w, HEAD_UP);
        for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) {
            double v = 0.60 - 0.34 * Math.floor(y / 4.0) * 4 / h;
            // stripes leaning to the right, stronger towards the right side
            if (x > 58 && Math.floorMod(x + y, 14) < 6) v += (1 - v) * (0.05 + 0.13 * (x - 58) / (w - 58.0));
            if (x < 26) v *= 0.58;
            if (x == 26) v = 0.38;
            if (y == 0 || y == h - 3) v = 1;
            if (y == h - 2) v = 0.55;
            if (y == h - 1) v = 0.06;
            if (x == 0) v = 1;
            if (x == 1 && y > 0) v = 0.6;
            if (x > 0 || y > 0) i.setRGB(x, y, grey(v));
        }
        return i;
    }

    /** The light on the head: along the top and in the middle of the line under it. */
    private static BufferedImage headLight() {
        int w = LEFT + WIDTH + RIGHT;
        BufferedImage i = clear(w, HEAD_UP);
        for (int x = 1; x < w; x++) {
            i.setRGB(x, 0, (x < 26 ? 40 : 90) << 24 | 0xFFFFFF);
            i.setRGB(x, HEAD - 3, (int) (255 * Math.max(0.01, 0.75 - Math.abs(x - w * 0.55) / 50)) << 24 | 0xFFFFFF);
        }
        return i;
    }

    /** The game's picture with a dark shadow. */
    private static BufferedImage picture(SideLook look, Map<String, BufferedImage> icons) {
        BufferedImage i = clear(17, PICTURE_UP), pic = look == SideLook.BUBBLE ? bubble() : icons.get(look.icon);
        if (pic != null) for (int pass = 0; pass < 2; pass++) for (int y = 0; y < 16; y++) for (int x = 0; x < 16; x++) {
            int p = pic.getRGB(x * pic.getWidth() / 16, y * pic.getHeight() / 16);
            if ((p >>> 24) > 127) i.setRGB(x + 1 - pass, y + 1 - pass, pass == 0 ? 0xFF08070A : 0xFF000000 | p);
        }
        // every one takes the same room
        if ((i.getRGB(16, PICTURE_UP - 1) >>> 24) == 0) i.setRGB(16, PICTURE_UP - 1, 0x01000000);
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
        for (SideLook l : SideLook.values()) m.put("pic_" + l.name().toLowerCase(), picture(l, icons));
        m.put("head", headBack());
        m.put("light", headLight());
        for (int k = 0; k < 3; k++) m.put("strip_" + k, strip(k));
        m.put("edge", edge(9, false));
        m.put("edge_end", edge(FOOT + 1, true));
        m.put("edge_gap", edge(GAP - 1, false));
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
        for (int k = 0; k < 7; k++) {
            BufferedImage line = clear(1 << k, 3), bar = clear(1 << k, 5);
            for (int x = 0; x < 1 << k; x++) {
                line.setRGB(x, 0, 0xFFFFFFFF);
                for (int y = 0; y < 3; y++) bar.setRGB(x, y, y == 0 ? 0xFFFFFFFF : y == 1 ? 0xFFD8D8D8 : 0xFFA0A0A0);
            }
            m.put("line_" + k, line);
            m.put("bar_" + k, bar);
        }
        BufferedImage rule = clear(WIDTH - 4, 3);
        for (int x = 0; x < WIDTH - 4; x++) rule.setRGB(x, 0, Math.max(28, 130 - x) << 24 | 0xB4AEC0);
        m.put("rule", rule);
        return m;
    }

    /** The two fonts by name. */
    static Map<String, String> fonts() {
        Map<String, String> m = new LinkedHashMap<>();
        StringBuilder s = start(3);
        StringBuilder all = new StringBuilder();
        for (char c : LETTERS.keySet()) all.append(c);
        provider(s, "words", 9, 11, all.toString());
        provider(s, "labels", 8, 9, smallChars());
        StringBuilder icons = new StringBuilder();
        for (int k = 0; k < SideIcons.NAMES.size(); k++) icons.append((char) (ICONS + k));
        provider(s, "icons", 7, 8, icons.toString());
        // (the strip of a line starts one row over it, where the marks of its letters are)
        provider(s, "strip_0", 8, 9, String.valueOf(STRIP));
        provider(s, "edge", 8, 9, String.valueOf(EDGE));
        provider(s, "strip_1", -1, FOOT + 1, String.valueOf(FOOT_STRIP));
        provider(s, "edge_end", -1, FOOT + 1, String.valueOf(FOOT_EDGE));
        for (int k = 0; k < 7; k++) {
            provider(s, "line_" + k, 3, 3, String.valueOf((char) (LINE + k)));
            provider(s, "bar_" + k, 5, 5, String.valueOf((char) (BAR + k)));
        }
        provider(s, "rule", 3, 3, String.valueOf(RULE));
        // what is missing (rank badges, letters of other alphabets) comes from the game's own font
        m.put("side", s.append(",{\"type\":\"reference\",\"id\":\"minecraft:default\"}]}").toString());
        s = start(4);
        provider(s, "head", HEAD_UP, HEAD_UP, String.valueOf(HEAD_BACK));
        provider(s, "light", HEAD_UP, HEAD_UP, String.valueOf(HEAD_LIGHT));
        provider(s, "strip_2", 7 - (9 - GAP), GAP - 1, String.valueOf(HEAD_GAP));
        provider(s, "edge_gap", 7 - (9 - GAP), GAP - 1, String.valueOf(EDGE));
        for (SideLook l : SideLook.values()) provider(s, "pic_" + l.name().toLowerCase(), PICTURE_UP, PICTURE_UP, String.valueOf((char) (PICTURES + l.ordinal())));
        provider(s, "title", TITLE_UP, TITLE_UP, PackIcons.TITLE_CHARS);
        provider(s, "under", UNDER_UP, UNDER_UP, smallChars());
        m.put("side_head", s.append("]}").toString());
        return m;
    }

    private static String smallChars() {
        StringBuilder s = new StringBuilder();
        for (int k = 0; k < labelChars().length(); k++) s.append((char) (SMALL + k));
        return s.toString();
    }

    private static final Map<Character, Character> TO_SMALL = new HashMap<>();

    /** The same text in the small capitals; what they don't have stays as it is. */
    static String small(String text) {
        StringBuilder s = new StringBuilder();
        for (char c : text.toCharArray()) s.append(TO_SMALL.getOrDefault(Character.toUpperCase(c), c));
        return s.toString();
    }

    private static StringBuilder start(int space) {
        StringBuilder s = new StringBuilder("{\"providers\":[{\"type\":\"space\",\"advances\":{\" \":").append(space).append(",\"\\u00A0\":").append(space).append(",\"\\u202F\":").append(space);
        for (int k = 0; k < 8; k++) s.append(',').append(q((char) (BACK + k))).append(':').append(-(1 << k)).append(',').append(q((char) (BACK + 8 + k))).append(':').append(1 << k);
        return s.append("}}");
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
        Map<Character, Integer> words = new HashMap<>(), top = new HashMap<>();
        for (int k = 0; k < 8; k++) for (Map<Character, Integer> m : java.util.List.of(words, top)) {
            m.put((char) (BACK + k), -(1 << k));
            m.put((char) (BACK + 8 + k), 1 << k);
        }
        // (numbers may be divided by one of the other two spaces, depending on the server's language)
        for (char c : new char[]{' ', (char) 0xA0, (char) 0x202F}) {
            words.put(c, 3);
            top.put(c, 4);
        }
        int k = 0;
        for (char c : LETTERS.keySet()) words.put(c, ink(p.get("words"), k++) + 1);
        String all = labelChars();
        for (k = 0; k < all.length(); k++) {
            int w = ink(p.get("labels"), k) + 1;
            TO_SMALL.put(all.charAt(k), (char) (SMALL + k));
            words.put((char) (SMALL + k), w);
            top.put((char) (SMALL + k), w);
        }
        for (k = 0; k < PackIcons.TITLE_CHARS.length(); k++) top.put(PackIcons.TITLE_CHARS.charAt(k), ink(p.get("title"), k) + 1);
        for (k = 0; k < SideIcons.NAMES.size(); k++) words.put((char) (ICONS + k), 9);
        for (k = 0; k < 7; k++) {
            words.put((char) (LINE + k), (1 << k) + 1);
            words.put((char) (BAR + k), (1 << k) + 1);
        }
        words.put(RULE, WIDTH - 4 + 1);
        for (char c : new char[]{STRIP, FOOT_STRIP}) words.put(c, BODY + 1);
        for (char c : new char[]{EDGE, FOOT_EDGE}) words.put(c, 3);
        top.put(HEAD_BACK, LEFT + WIDTH + RIGHT + 1);
        top.put(HEAD_LIGHT, LEFT + WIDTH + RIGHT + 1);
        top.put(HEAD_GAP, BODY + 1);
        top.put(EDGE, 3);
        for (SideLook l : SideLook.values()) top.put((char) (PICTURES + l.ordinal()), 18);
        // the badges of the default font
        for (Rank r : Rank.values()) if (PackArt.hasBadge(r)) words.put((char) (PackArt.BADGE + r.ordinal()), PackArt.badge(r).getWidth() + 1);
        words.put(PackArt.COIN, 9);
        WIDTHS.put(WORDS, words);
        WIDTHS.put(TOP, top);
    }

    private static int ink(BufferedImage sheet, int cell) {
        for (int x = CELL - 1; x >= 0; x--) for (int y = 0; y < sheet.getHeight(); y++) if ((sheet.getRGB(cell * CELL + x, y) >>> 24) != 0) return x + 1;
        return 0;
    }

    /** A letter from the game's own font counts as a wide one: better too much room than too little. */
    static int width(String font, int letter) {
        Map<Character, Integer> m = WIDTHS.get(font);
        Integer w = m == null || letter > 0xFFFF ? null : m.get((char) letter);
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

    /** What the small text of the head is written with: its letters have no marks but the Czech ones. */
    static String under(String s) {
        StringBuilder out = new StringBuilder();
        for (char c : s.toUpperCase().toCharArray()) {
            if (!TO_SMALL.containsKey(c)) c = c == ' ' ? c : java.text.Normalizer.normalize(String.valueOf(c), java.text.Normalizer.Form.NFD).charAt(0);
            if (c == ' ') out.append(move(3));
            else if (TO_SMALL.containsKey(c)) out.append(TO_SMALL.get(c));
        }
        return out.toString();
    }

    /** The strip of the panel under line {@code i} of {@code n}, in front of the line's words; takes no room. */
    static String strip(SideLook look, int i, int n) {
        // the edge fades towards the end
        String colour = String.format("<#%06x>", CompassArt.mix(look.colour, 0x15131A, 0.55 * i / Math.max(1, n)) & 0xFFFFFF);
        String s = move(-LEFT) + colour + EDGE + move(-1) + "<white>" + STRIP + move(-(BODY + 1) + LEFT - 2);
        if (i == n - 1) s += move(-LEFT) + colour + FOOT_EDGE + move(-1) + "<white>" + FOOT_STRIP + move(-(BODY + 1) + LEFT - 2);
        return "<font:" + WORDS + ">" + s;
    }

    /** The head without its words; takes no room. */
    static String head(SideLook look) {
        int all = LEFT + WIDTH + RIGHT + 1;
        return "<font:" + TOP + ">" + look.tag() + move(-LEFT) + HEAD_BACK + move(-all) + EDGE + move(-1) + "<white>" + HEAD_GAP + move(-(BODY + 1) - 2) + HEAD_LIGHT + move(6 - all)
                + (char) (PICTURES + look.ordinal()) + move(-18 - 6 + LEFT);
    }
}
