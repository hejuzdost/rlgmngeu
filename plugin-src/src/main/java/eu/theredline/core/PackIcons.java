package eu.theredline.core;

import org.bukkit.NamespacedKey;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.awt.Color;
import java.awt.image.BufferedImage;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Pixel art drawn into the resource pack by code: playing cards and casino chips, tycoon ores,
 * the boss bar skins, the HUD icons (timer, checkpoint, cash) and the RLGMNG title font.
 */
public final class PackIcons {
    private PackIcons() {}

    /** HUD glyphs in the default font. */
    public static final char CLOCK = (char) 0xE140, FLAG = (char) 0xE141, CASH = (char) 0xE142, STAR = (char) 0xE143, PERSON = (char) 0xE144;

    /** Gives an item one of the flat icons below (rlgmng:&lt;id&gt;). */
    public static ItemStack model(ItemStack it, String id) {
        ItemMeta m = it.getItemMeta();
        m.setItemModel(new NamespacedKey("rlgmng", id));
        it.setItemMeta(m);
        return it;
    }

    public static String card(int rank, int suit) {
        return "card_" + SUIT_ID[suit] + "_" + RANK_ID[rank];
    }

    public static String chip(int value) {
        return "chip_" + value;
    }

    public static String ore(int tier) {
        return "ore_" + tier;
    }

    /** Wraps text in the RLGMNG title font (capitals, digits and a little punctuation). */
    public static String title(String s) {
        return "<font:rlgmng:title>" + s.toUpperCase() + "</font>";
    }

    // ---------------------------------------------------------------- item icons

    private static final String[] SUIT_ID = {"hearts", "diamonds", "spades", "clubs"};
    private static final String[] RANK_ID = {"a", "2", "3", "4", "5", "6", "7", "8", "9", "10", "j", "q", "k"};
    public static final int[] CHIPS = {10, 50, 100, 500, 1000};

    /** Every flat item icon: id -> 16x16 texture. */
    public static Map<String, BufferedImage> icons() {
        Map<String, BufferedImage> m = new LinkedHashMap<>();
        for (int s = 0; s < 4; s++) for (int r = 0; r < 13; r++) m.put(card(r, s), cardImage(r, s));
        m.put("card_back", cardBack());
        for (int v : CHIPS) m.put(chip(v), chipImage(v));
        for (int t = 0; t < 8; t++) m.put(ore(t), oreImage(t));
        m.put("crest", crest());
        m.put("duels_lobby", duelsBack());
        m.put("duels_unranked", crossedSwords(new int[]{0xFFF4F7FA, 0xFFC4CCD6, 0xFF8C96A4}, 0xFF3A6BD8, 0xFF7A4A24, 0xFFC4CCD6, false));
        m.put("duels_ranked", crossedSwords(new int[]{0xFFFFF2A8, 0xFFFFC628, 0xFFC08A00}, 0xFFE0283C, 0xFF5A1A6E, 0xFFFF3A4C, true));
        m.put("duels_bot", robotHead());
        m.put("duels_stats", statsBoard());
        return m;
    }

    // ---------------------------------------------------------------- the Duels lobby hotbar

    /** Every clear pixel next to a drawn one becomes the outline colour (the dark Minecraft item edge). */
    private static void outline(BufferedImage i, int c) {
        int w = i.getWidth(), h = i.getHeight();
        boolean[][] solid = new boolean[w][h];
        for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) solid[x][y] = (i.getRGB(x, y) >>> 24) != 0;
        for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) {
            if (solid[x][y]) continue;
            boolean near = x > 0 && solid[x - 1][y] || x < w - 1 && solid[x + 1][y] || y > 0 && solid[x][y - 1] || y < h - 1 && solid[x][y + 1];
            if (near) i.setRGB(x, y, c);
        }
    }

    /** A picture from rows of letters ('.' = clear) and a palette of letter -> colour. */
    private static BufferedImage grid(Map<Character, Integer> pal, String... rows) {
        BufferedImage i = new BufferedImage(rows[0].length(), rows.length, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < rows.length; y++) for (int x = 0; x < rows[y].length(); x++) {
            Integer c = pal.get(rows[y].charAt(x));
            if (c != null) i.setRGB(x, y, c);
        }
        return i;
    }

    /** Back to the lobby: a red arrow turning back, with a light top edge. */
    private static BufferedImage duelsBack() {
        Map<Character, Integer> pal = Map.of('O', 0xFF3A0006, 'R', 0xFFD81E2C, 'L', 0xFFFF7A7A, 'D', 0xFF8E0A18);
        return grid(pal,
                "................",
                "................",
                "....O...........",
                "...ORO..........",
                "..ORRROOOOOO....",
                ".ORLLLLLLLLLLO..",
                "ORRRRRRRRRRRRRO.",
                ".ORDDOOOOOODRRRO",
                "..ODO......ORRDO",
                "...O.......ORRDO",
                "...........ORRDO",
                "..........ORRDO.",
                ".....OOOOORRRDO.",
                ".....OLLLRRRDO..",
                ".....OOOOOOOO...",
                "................");
    }

    /** Two swords crossed: tips in the top corners, hilts in the bottom ones; blade colours (light, middle, dark), guard, grip, pommel; {@code gem} adds a jewel between the tips. */
    private static BufferedImage crossedSwords(int[] blade, int guard, int grip, int pommel, boolean gem) {
        BufferedImage i = img();
        // the right one first, so the left one lies on top where they cross
        for (int side = 1; side >= 0; side--) {
            boolean flip = side == 1;
            java.util.function.IntUnaryOperator fx = x -> flip ? 15 - x : x;
            for (int k = 0; k <= 9; k++) {
                px(i, fx.applyAsInt(1 + k), 1 + k, k < 2 ? blade[0] : blade[1]);
                px(i, fx.applyAsInt(2 + k), 1 + k, k > 6 ? blade[2] : blade[0]);
            }
            // a short guard close to the corner, so the two hilts stay apart
            for (int[] g : new int[][]{{10, 12}, {11, 11}, {12, 10}}) px(i, fx.applyAsInt(g[0]), g[1], guard);
            px(i, fx.applyAsInt(12), 12, grip);
            px(i, fx.applyAsInt(13), 13, grip);
            px(i, fx.applyAsInt(14), 14, pommel);
        }
        if (gem) {
            for (int[] d : new int[][]{{7, 0}, {8, 0}, {6, 1}, {9, 1}, {7, 2}, {8, 2}}) px(i, d[0], d[1], 0xFFFFC21A);
            for (int[] d : new int[][]{{7, 1}, {8, 1}}) px(i, d[0], d[1], 0xFFFF3A4C);
        }
        outline(i, 0xFF141018);
        return i;
    }

    /** A robot's head: grey metal, glowing cyan eyes, a grille mouth, bolts at the sides and an antenna with a red light. */
    private static BufferedImage robotHead() {
        Map<Character, Integer> pal = Map.of('M', 0xFF9AA4B2, 'H', 0xFFCDD5DF, 'S', 0xFF5E6878, 'E', 0xFF4FF0FF, 'G', 0xFFB8FBFF,
                'K', 0xFF1C2230, 'A', 0xFF7E8898, 'R', 0xFFFF3040, 'B', 0xFF3A4252);
        BufferedImage i = grid(pal,
                ".......R........",
                "......RRR.......",
                ".......A........",
                ".......A........",
                "..HHHHHHHHHHHH..",
                "..HMMMMMMMMMMS..",
                "..HMMMMMMMMMMS..",
                ".BHMGEEMMGEEMSB.",
                ".BHMEEEMMEEEMSB.",
                "..HMMMMMMMMMMS..",
                "..HMMMMMMMMMMS..",
                "..HMMKMKMKMKMS..",
                "..HMMKMKMKMKMS..",
                "..HMMMMMMMMMMS..",
                "..SSSSSSSSSSSS..",
                "................");
        outline(i, 0xFF10141C);
        return i;
    }

    /** Statistics: a dark board with three rising bars (red, gold, green) and an arrow going up. */
    private static BufferedImage statsBoard() {
        Map<Character, Integer> pal = Map.of('F', 0xFF2A2E3A, 'B', 0xFF4A5164, 'R', 0xFFE0283C, 'r', 0xFFFF7A7A, 'Y', 0xFFFFC21A,
                'y', 0xFFFFE99A, 'G', 0xFF3CCB5A, 'g', 0xFFAEF5BE, 'W', 0xFFF2F2F2, 'L', 0xFF8C94A8);
        BufferedImage i = grid(pal,
                "................",
                ".BBBBBBBBBBBBBB.",
                ".BFFFFFFFFFFWWB.",
                ".BFFFFFFFFFFFWB.",
                ".BFFFFFFFgGFWFB.",
                ".BFFFFFFFGGWFFB.",
                ".BFFFFyYFGGFFFB.",
                ".BFFFFYYFGGFFFB.",
                ".BFFFFYYFGGFFFB.",
                ".BFrRFYYFGGFFFB.",
                ".BFRRFYYFGGFFFB.",
                ".BFRRFYYFGGFFFB.",
                ".BLLLLLLLLLLLLB.",
                ".BFFFFFFFFFFFFB.",
                ".BBBBBBBBBBBBBB.",
                "................");
        outline(i, 0xFF0E1018);
        return i;
    }

    // ---------------------------------------------------------------- the crest (R in the shield, as in the logo)

    /** Half-width of the shield at row y, shrunk by {@code inset}; negative = outside. */
    private static double shieldHalf(double y, double inset) {
        double top = 2 + inset, bottom = 61 - inset * 1.4, straight = 38;
        if (y < top || y > bottom) return -1;
        double hw = 28 - inset;
        if (y <= straight) return hw;
        double t = (y - straight) / (bottom - straight);
        return hw * Math.sqrt(Math.max(0, 1 - t * t));
    }

    private static boolean inShield(int x, int y, double inset) {
        double hw = shieldHalf(y + 0.5, inset);
        return hw >= 0 && Math.abs(x + 0.5 - 32) <= hw;
    }

    /** 64x64: red-edged stone rim, obsidian with redstone specks, a red R with a white bevel. */
    private static BufferedImage crest() {
        BufferedImage i = new BufferedImage(64, 64, BufferedImage.TYPE_INT_ARGB);
        java.util.Random rnd = new java.util.Random(7);
        for (int y = 0; y < 64; y++) for (int x = 0; x < 64; x++) {
            if (!inShield(x, y, 0)) continue;
            int c;
            if (!inShield(x, y, 1)) c = 0xFF2A0508;
            else if (!inShield(x, y, 2.5)) c = x + y < 60 ? 0xFFE0283C : 0xFFA80C22;
            else if (!inShield(x, y, 6)) {
                int g = (x < 32 ? 0xA8 : 0x86) + rnd.nextInt(18) - 9;
                if (rnd.nextInt(9) == 0) g -= 30;
                c = 0xFF000000 | g << 16 | g << 8 | g;
            } else if (!inShield(x, y, 7)) c = 0xFF2E2E34;
            else {
                int r = rnd.nextInt(100);
                c = r < 6 ? 0xFFE01818 : r < 9 ? 0xFFFF5050 : r < 30 ? 0xFF2B1F3A : r < 45 ? 0xFF140F1C : 0xFF1C1626;
            }
            i.setRGB(x, y, c);
        }
        String[] R = {
                "#######.",
                "##....##",
                "##....##",
                "##....##",
                "#######.",
                "##..##..",
                "##...##.",
                "##....##",
                "##....##"};
        int s = 4, ox = 16, oy = 12;
        boolean[][] on = new boolean[64][64];
        for (int r = 0; r < R.length; r++) for (int c = 0; c < R[r].length(); c++) if (R[r].charAt(c) == '#')
            for (int dy = 0; dy < s; dy++) for (int dx = 0; dx < s; dx++) on[ox + c * s + dx][oy + r * s + dy] = true;
        for (int y = 1; y < 63; y++) for (int x = 1; x < 63; x++) {
            if (on[x][y]) {
                boolean edgeR = !on[x + 1][y] || !on[x + 2 < 64 ? x + 2 : x][y], edgeB = !on[x][y + 1] || !on[x][y + 2 < 64 ? y + 2 : y];
                boolean edgeTL = !on[x - 1][y] || !on[x][y - 1];
                int c = edgeR || edgeB ? (edgeR && !on[x + 1][y] || edgeB && !on[x][y + 1] ? 0xFFF2F2F2 : 0xFFC8C8C8)
                        : edgeTL ? 0xFFFF5A5A : 0xFFD81E1E;
                i.setRGB(x, y, c);
            } else if (on[x - 1][y] || on[x + 1][y] || on[x][y - 1] || on[x][y + 1]) {
                i.setRGB(x, y, 0xFF3A0000);
            }
        }
        return i;
    }

    private static BufferedImage img() {
        return new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
    }

    private static void px(BufferedImage i, int x, int y, int c) {
        if (x >= 0 && y >= 0 && x < i.getWidth() && y < i.getHeight()) i.setRGB(x, y, c);
    }

    private static void rect(BufferedImage i, int x, int y, int w, int h, int c) {
        for (int a = 0; a < w; a++) for (int b = 0; b < h; b++) px(i, x + a, y + b, c);
    }

    /** Draws rows of '#' pixels in colour c. */
    private static void pattern(BufferedImage i, int x, int y, int c, String... rows) {
        for (int r = 0; r < rows.length; r++) for (int k = 0; k < rows[r].length(); k++) if (rows[r].charAt(k) == '#') px(i, x + k, y + r, c);
    }

    private static final String[][] SUIT_BIG = {
            {".#.#.", "#####", "#####", ".###.", "..#.."},
            {"..#..", ".###.", "#####", ".###.", "..#.."},
            {"..#..", ".###.", "#####", "#####", "..#.."},
            {".###.", ".###.", "#####", "#####", "..#.."}};
    private static final String[][] SUIT_SMALL = {{"#.#", "###", ".#."}, {".#.", "###", ".#."}, {".#.", "###", "#.#"}, {"###", "###", ".#."}};
    private static final Map<String, String[]> DIGITS = new java.util.HashMap<>();

    static {
        String[][] d = {{"A", ".#.", "#.#", "###", "#.#", "#.#"}, {"2", "##.", "..#", ".#.", "#..", "###"}, {"3", "##.", "..#", ".#.", "..#", "##."},
                {"4", "#.#", "#.#", "###", "..#", "..#"}, {"5", "###", "#..", "##.", "..#", "##."}, {"6", ".##", "#..", "###", "#.#", "###"},
                {"7", "###", "..#", ".#.", ".#.", ".#."}, {"8", "###", "#.#", "###", "#.#", "###"}, {"9", "###", "#.#", "###", "..#", "##."},
                {"10", "#.###", "#.#.#", "#.#.#", "#.#.#", "#.###"}, {"J", "..#", "..#", "..#", "#.#", ".#."}, {"Q", ".#.", "#.#", "#.#", "#.#", ".##"},
                {"K", "#.#", "#.#", "##.", "#.#", "#.#"}};
        for (String[] row : d) DIGITS.put(row[0], java.util.Arrays.copyOfRange(row, 1, 6));
    }

    private static final String[] RANK_TEXT = {"A", "2", "3", "4", "5", "6", "7", "8", "9", "10", "J", "Q", "K"};

    private static BufferedImage cardImage(int rank, int suit) {
        BufferedImage i = img();
        int ink = suit < 2 ? 0xFFD3202A : 0xFF1C1C22;
        cardBody(i, 0xFFFFFFFF, 0xFF8A8580);
        String[] digit = DIGITS.get(RANK_TEXT[rank]);
        pattern(i, 3, 2, ink, digit);
        pattern(i, 3, 8, ink, SUIT_SMALL[suit]);
        if (rank >= 10) {
            // face cards: a little gold crown above the big suit
            pattern(i, 8, 3, 0xFFE8B431, "#.#.#", "#####");
            pattern(i, 8, 6, ink, SUIT_BIG[suit]);
        } else {
            pattern(i, 8, 5, ink, SUIT_BIG[suit]);
        }
        // the suit again in the bottom corner, upside down
        String[] flipped = SUIT_SMALL[suit].clone();
        java.util.Collections.reverse(java.util.Arrays.asList(flipped));
        pattern(i, 10, 11, ink, flipped);
        return i;
    }

    /** A card, 12x16 with rounded corners and a soft edge, filled with {@code face}. */
    private static void cardBody(BufferedImage i, int face, int edge) {
        rect(i, 2, 0, 12, 16, edge);
        px(i, 2, 0, 0);
        px(i, 13, 0, 0);
        px(i, 2, 15, 0);
        px(i, 13, 15, 0);
        rect(i, 3, 1, 10, 14, face);
        rect(i, 3, 14, 10, 1, (face & 0xFFFFFF) == 0xFFFFFF ? 0xFFE2DDD6 : darker(face, 0.8));
    }

    private static BufferedImage cardBack() {
        BufferedImage i = img();
        cardBody(i, 0xFFC8102E, 0xFF5A0610);
        for (int y = 2; y < 14; y++) for (int x = 4; x < 12; x++) if ((x + y) % 3 == 0) px(i, x, y, 0xFF8E0A20);
        rect(i, 4, 2, 8, 1, 0xFFF2D7A0);
        rect(i, 4, 13, 8, 1, 0xFFF2D7A0);
        // the R emblem in the middle
        pattern(i, 6, 5, 0xFFFFFFFF, "###.", "#..#", "###.", "#.#.", "#..#");
        return i;
    }

    private static BufferedImage chipImage(int value) {
        int base = switch (value) {
            case 10 -> 0xFFEDEDED;
            case 50 -> 0xFFD3202A;
            case 100 -> 0xFF2C64D8;
            case 500 -> 0xFF7B3FC4;
            default -> 0xFFE8A317;
        };
        int stripe = value == 10 ? 0xFF2C64D8 : 0xFFFFFFFF, edge = darker(base, 0.55);
        BufferedImage i = img();
        for (int y = 0; y < 16; y++) for (int x = 0; x < 16; x++) {
            double dx = x - 7.5, dy = y - 7.5, d = Math.sqrt(dx * dx + dy * dy);
            if (d > 7.6) continue;
            int c = base;
            if (d > 6.6) c = edge;
            else if (d > 4.8) {
                // six edge stripes around the rim
                double a = Math.toDegrees(Math.atan2(dy, dx)) + 360;
                if ((int) (a / 30) % 2 == 0) c = stripe;
            } else if (d > 4.0) c = darker(base, 0.8);
            else if (d < 3.4 && y < 8 && x < 8) c = lighter(base, 1.18);
            px(i, x, y, c);
        }
        // a small gold or dark dot marks the value
        px(i, 7, 7, value >= 500 ? 0xFFFFF2A8 : darker(base, 0.6));
        px(i, 8, 8, value >= 500 ? 0xFFFFF2A8 : darker(base, 0.6));
        return i;
    }

    private static final int[][] ORE_COLORS = {
            {0xFFE07B4F, 0xFFB4532E, 0xFF6E2E15, 0xFFFFB08A},   // copper
            {0xFFDCD3CB, 0xFFA89A90, 0xFF5E5650, 0xFFFFFFFF},   // iron
            {0xFFFFD84A, 0xFFE0A21A, 0xFF8A5A00, 0xFFFFF7C0},   // gold
            {0xFFFF3A2A, 0xFFC0100A, 0xFF6A0000, 0xFFFFB0A0},   // redstone
            {0xFF4FE88A, 0xFF17A84E, 0xFF0A5A28, 0xFFC8FFD8},   // emerald
            {0xFF7FF0F0, 0xFF2CC0C8, 0xFF10666C, 0xFFE8FFFF},   // diamond
            {0xFF6A5A5E, 0xFF443A3C, 0xFF201A1C, 0xFFA8969A},   // netherite
            {0xFFFF4060, 0xFFC8102E, 0xFF5A0010, 0xFFFFD0DA}};  // redline crystal

    private static BufferedImage oreImage(int tier) {
        int[] c = ORE_COLORS[tier];
        BufferedImage i = img();
        String[] shape = tier >= 4
                ? new String[]{"................", "......####......", ".....######.....", "....########....", "...##########...", "..############..",
                "..############..", "...##########...", "....########....", ".....######.....", "......####......", ".......##.......",
                "................", "................", "................", "................"}
                : new String[]{"................", "................", ".....#####......", "...#########....", "..###########...", "..############..",
                ".#############..", ".##############.", ".##############.", "..############..", "..###########...", "...#########....",
                ".....######.....", "................", "................", "................"};
        int top = tier >= 4 ? 1 : 2;
        for (int y = 0; y < 16; y++) for (int x = 0; x < 16; x++) {
            if (shape[y].charAt(x) != '#') continue;
            boolean edge = x == 0 || shape[y].charAt(x - 1) != '#' || x == 15 || shape[y].charAt(x + 1) != '#'
                    || y == 0 || shape[y - 1].charAt(x) != '#' || y == 15 || shape[y + 1].charAt(x) != '#';
            int col = edge ? c[2] : (x + y < 14 ? c[0] : c[1]);
            if (tier < 4 && !edge && (x * 7 + y * 3) % 11 == 0) col = c[1];
            px(i, x, y, col);
        }
        // shine and facets
        if (tier >= 4) {
            for (int y = top + 2; y < top + 6; y++) px(i, 7, y, c[3]);
            px(i, 6, top + 3, c[3]);
            for (int x = 4; x < 12; x++) px(i, x, top + 5, c[1]);
        } else {
            px(i, 5, 5, c[3]);
            px(i, 6, 4, c[3]);
            px(i, 4, 6, c[3]);
            px(i, 9, 6, c[3]);
        }
        if (tier == 7) {
            px(i, 2, 2, 0xFFFFFFFF);
            px(i, 13, 9, 0xFFFFFFFF);
        }
        return i;
    }

    // ---------------------------------------------------------------- HUD glyphs (8x8)

    public static Map<Character, BufferedImage> hud() {
        Map<Character, BufferedImage> m = new LinkedHashMap<>();
        m.put(CLOCK, small(new int[]{0xFF2A1416, 0xFFFFFFFF, 0xFFC8102E, 0xFFE9E4DE},
                "..1111..", ".133331.", "13332331", "13332331", "13322231", "13333331", ".133331.", "..1111.."));
        m.put(FLAG, small(new int[]{0xFF2A1416, 0xFFC8102E, 0xFFFFFFFF, 0xFF7A0A1A},
                "1222....", "12222...", "122222..", "12224...", "1.......", "1.......", "1.......", "11......"));
        m.put(CASH, small(new int[]{0xFF14501E, 0xFF3CCB5A, 0xFFB8F5C4, 0xFF1E7A30},
                "........", "11111111", "12232221", "12322321", "12232221", "11111111", "........", "........"));
        m.put(STAR, small(new int[]{0xFF8A5A00, 0xFFFFD84A, 0xFFFFF7C0, 0xFFE0A21A},
                "...11...", "...22...", "11122111", ".122221.", "..1221..", ".12..21.", ".1....1.", "........"));
        m.put(PERSON, small(new int[]{0xFF1E7A30, 0xFF3CCB5A, 0xFFAEF5BE, 0xFF145020},
                "...22...", "..2112..", "..2112..", "...22...", ".222222.", "21111112", "21111112", "........"));
        return m;
    }

    /** '1'..'4' pick colours from the palette, anything else is clear. */
    private static BufferedImage small(int[] pal, String... rows) {
        BufferedImage i = new BufferedImage(8, 8, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < 8; y++) for (int x = 0; x < 8; x++) {
            char ch = rows[y].charAt(x);
            int k = ch - '1';
            if (k >= 0 && k < pal.length) i.setRGB(x, y, pal[k]);
        }
        return i;
    }

    // ---------------------------------------------------------------- boss bars

    private static final Map<String, int[]> BAR_COLORS = new LinkedHashMap<>();

    static {
        // fill, highlight, shadow
        BAR_COLORS.put("pink", new int[]{0xFFFF5FD2, 0xFFFFB8EC, 0xFFB02A8A});
        BAR_COLORS.put("blue", new int[]{0xFF3FA0FF, 0xFFA8D6FF, 0xFF1A5CB0});
        BAR_COLORS.put("red", new int[]{0xFFE8202E, 0xFFFF8A8A, 0xFF8E0A18});
        BAR_COLORS.put("green", new int[]{0xFF3CCB5A, 0xFFAEF5BE, 0xFF187A30});
        BAR_COLORS.put("yellow", new int[]{0xFFFFC21A, 0xFFFFE99A, 0xFFB07800});
        BAR_COLORS.put("purple", new int[]{0xFF9B4BFF, 0xFFD2B0FF, 0xFF5A1EB0});
        BAR_COLORS.put("white", new int[]{0xFFF2F2F2, 0xFFFFFFFF, 0xFFA0A0A0});
    }

    /** Sprite file name (e.g. "red_progress") -> 182x5 image, for every boss bar colour. */
    public static Map<String, BufferedImage> bossBars() {
        Map<String, BufferedImage> m = new LinkedHashMap<>();
        BAR_COLORS.forEach((name, c) -> {
            m.put(name + "_background", bar(c, false));
            m.put(name + "_progress", bar(c, true));
        });
        return m;
    }

    private static BufferedImage bar(int[] c, boolean progress) {
        int w = 182, h = 5;
        BufferedImage i = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        int frame = 0xFF1A0C0E;
        for (int x = 0; x < w; x++) for (int y = 0; y < h; y++) {
            boolean corner = (x == 0 || x == w - 1) && (y == 0 || y == h - 1);
            if (corner) continue;
            boolean border = x == 0 || x == w - 1 || y == 0 || y == h - 1;
            int col;
            if (!progress) col = border ? frame : (y == 1 ? 0xFF3A2A2C : 0xFF2A1C1E);
            else if (border) col = 0;   // the background's frame stays visible around the fill
            else col = y == 1 ? c[1] : y == 3 ? c[2] : c[0];
            // little notches every 10 % on the empty bar
            if (!progress && !border && x % 18 == 0) col = 0xFF4A3638;
            // a glossy dash pattern along the fill
            if (progress && y == 2 && (x / 3) % 6 == 0) col = lighter(c[0], 1.12);
            if (col != 0) i.setRGB(x, y, col);
        }
        return i;
    }

    // ---------------------------------------------------------------- title font

    private static final String TITLE_CHARS = "ABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789.!+-:'?&/";
    private static final String[][] TITLE = {
            {".###.", "#...#", "#...#", "#####", "#...#", "#...#", "#...#"}, {"####.", "#...#", "#...#", "####.", "#...#", "#...#", "####."},
            {".###.", "#...#", "#....", "#....", "#....", "#...#", ".###."}, {"####.", "#...#", "#...#", "#...#", "#...#", "#...#", "####."},
            {"#####", "#....", "#....", "####.", "#....", "#....", "#####"}, {"#####", "#....", "#....", "####.", "#....", "#....", "#...."},
            {".###.", "#...#", "#....", "#.###", "#...#", "#...#", ".####"}, {"#...#", "#...#", "#...#", "#####", "#...#", "#...#", "#...#"},
            {"###", ".#.", ".#.", ".#.", ".#.", ".#.", "###"}, {"..###", "...#.", "...#.", "...#.", "#..#.", "#..#.", ".##.."},
            {"#...#", "#..#.", "#.#..", "##...", "#.#..", "#..#.", "#...#"}, {"#....", "#....", "#....", "#....", "#....", "#....", "#####"},
            {"#...#", "##.##", "#.#.#", "#.#.#", "#...#", "#...#", "#...#"}, {"#...#", "##..#", "#.#.#", "#..##", "#...#", "#...#", "#...#"},
            {".###.", "#...#", "#...#", "#...#", "#...#", "#...#", ".###."}, {"####.", "#...#", "#...#", "####.", "#....", "#....", "#...."},
            {".###.", "#...#", "#...#", "#...#", "#.#.#", "#..#.", ".##.#"}, {"####.", "#...#", "#...#", "####.", "#.#..", "#..#.", "#...#"},
            {".####", "#....", "#....", ".###.", "....#", "....#", "####."}, {"#####", "..#..", "..#..", "..#..", "..#..", "..#..", "..#.."},
            {"#...#", "#...#", "#...#", "#...#", "#...#", "#...#", ".###."}, {"#...#", "#...#", "#...#", "#...#", ".#.#.", ".#.#.", "..#.."},
            {"#...#", "#...#", "#...#", "#.#.#", "#.#.#", "##.##", "#...#"}, {"#...#", "#...#", ".#.#.", "..#..", ".#.#.", "#...#", "#...#"},
            {"#...#", "#...#", ".#.#.", "..#..", "..#..", "..#..", "..#.."}, {"#####", "....#", "...#.", "..#..", ".#...", "#....", "#####"},
            {".###.", "#...#", "#..##", "#.#.#", "##..#", "#...#", ".###."}, {"..#..", ".##..", "..#..", "..#..", "..#..", "..#..", ".###."},
            {".###.", "#...#", "....#", "...#.", "..#..", ".#...", "#####"}, {"####.", "....#", "....#", ".###.", "....#", "....#", "####."},
            {"...#.", "..##.", ".#.#.", "#..#.", "#####", "...#.", "...#."}, {"#####", "#....", "####.", "....#", "....#", "#...#", ".###."},
            {".###.", "#....", "#....", "####.", "#...#", "#...#", ".###."}, {"#####", "....#", "...#.", "..#..", ".#...", ".#...", ".#..."},
            {".###.", "#...#", "#...#", ".###.", "#...#", "#...#", ".###."}, {".###.", "#...#", "#...#", ".####", "....#", "....#", ".###."},
            {".", ".", ".", ".", ".", ".", "#"}, {"#", "#", "#", "#", "#", ".", "#"}, {"...", "...", ".#.", "###", ".#.", "...", "..."},
            {"...", "...", "...", "###", "...", "...", "..."}, {".", ".", "#", ".", ".", "#", "."}, {"#", "#", ".", ".", ".", ".", "."},
            {".###.", "#...#", "....#", "...#.", "..#..", ".....", "..#.."}, {".##..", "#..#.", ".##..", ".#..#", "#.##.", "#..#.", ".##.#"},
            {"....#", "...#.", "...#.", "..#..", ".#...", ".#...", "#...."}};

    /** The title font sheet: one row of 8x10 cells, white letters with a dark outline (text colour tints them). */
    public static BufferedImage titleSheet() {
        int n = TITLE_CHARS.length(), cw = 8, ch = 10;
        BufferedImage i = new BufferedImage(n * cw, ch, BufferedImage.TYPE_INT_ARGB);
        for (int k = 0; k < n; k++) {
            String[] g = TITLE[k];
            int ox = k * cw + 1, oy = 1;
            // outline first, then the letter on top
            for (int y = 0; y < g.length; y++) for (int x = 0; x < g[y].length(); x++) if (g[y].charAt(x) == '#')
                for (int dx = -1; dx <= 1; dx++) for (int dy = -1; dy <= 1; dy++) {
                    int px = ox + x + dx, py = oy + y + dy;
                    if (px >= k * cw && px < k * cw + cw && py >= 0 && py < ch && (i.getRGB(px, py) >>> 24) == 0) i.setRGB(px, py, 0xFF3A1014);
                }
            for (int y = 0; y < g.length; y++) for (int x = 0; x < g[y].length(); x++) if (g[y].charAt(x) == '#')
                i.setRGB(ox + x, oy + y, y >= 5 ? 0xFFE6E6E6 : 0xFFFFFFFF);
        }
        return i;
    }

    /** Czech capitals: the base letter of the font with an accent drawn above (a = acute, c = caron, r = ring). */
    private static final String ACCENT_CHARS = "ÁČĎÉĚÍŇÓŘŠŤÚŮÝŽ", ACCENT_BASE = "ACDEEINORSTUUYZ", ACCENT_KIND = "accacacaccc" + "arac";

    /** Accented sheet: cells 8x13, the accent in rows 1-2 and the letter in rows 4-10 (same baseline as the main sheet). */
    public static BufferedImage titleAccentSheet() {
        int n = ACCENT_CHARS.length(), cw = 8, ch = 13;
        BufferedImage i = new BufferedImage(n * cw, ch, BufferedImage.TYPE_INT_ARGB);
        for (int k = 0; k < n; k++) {
            String[] base = TITLE[TITLE_CHARS.indexOf(ACCENT_BASE.charAt(k))];
            int w = base[0].length(), mid = (w - 1) / 2;
            boolean[][] px = new boolean[11][w];
            for (int y = 0; y < 7; y++) for (int x = 0; x < w; x++) px[y + 4][x] = base[y].charAt(x) == '#';
            switch (ACCENT_KIND.charAt(k)) {
                case 'a' -> { px[1][Math.min(w - 1, mid + 1)] = true; px[2][mid] = true; }
                case 'c' -> { px[1][Math.max(0, mid - 1)] = true; px[1][Math.min(w - 1, mid + 1)] = true; px[2][mid] = true; }
                default -> { px[1][mid] = true; px[2][Math.max(0, mid - 1)] = true; px[2][Math.min(w - 1, mid + 1)] = true; }
            }
            int ox = k * cw + 1;
            for (int y = 0; y < 11; y++) for (int x = 0; x < w; x++) if (px[y][x])
                for (int dx = -1; dx <= 1; dx++) for (int dy = -1; dy <= 1; dy++) {
                    int qx = ox + x + dx, qy = y + dy;
                    if (qx >= k * cw && qx < k * cw + cw && qy >= 0 && qy < ch && (i.getRGB(qx, qy) >>> 24) == 0) i.setRGB(qx, qy, 0xFF3A1014);
                }
            for (int y = 0; y < 11; y++) for (int x = 0; x < w; x++) if (px[y][x]) i.setRGB(ox + x, y, y >= 8 ? 0xFFE6E6E6 : 0xFFFFFFFF);
        }
        return i;
    }

    /** rlgmng:title font definition. */
    public static String titleFont() {
        StringBuilder chars = new StringBuilder();
        for (char c : TITLE_CHARS.toCharArray()) {
            if (c == '\'' ) chars.append("'");
            else if (c == '"' || c == '\\') chars.append('\\').append(c);
            else chars.append(c);
        }
        return "{\"providers\":[{\"type\":\"space\",\"advances\":{\" \":4}},"
                + "{\"type\":\"bitmap\",\"file\":\"rlgmng:font/title.png\",\"ascent\":8,\"height\":10,\"chars\":[\"" + chars + "\"]},"
                + "{\"type\":\"bitmap\",\"file\":\"rlgmng:font/title_accents.png\",\"ascent\":11,\"height\":13,\"chars\":[\"" + ACCENT_CHARS + "\"]}]}";
    }

    // ---------------------------------------------------------------- colours

    private static int darker(int argb, double f) {
        Color c = new Color(argb, true);
        return new Color((int) (c.getRed() * f), (int) (c.getGreen() * f), (int) (c.getBlue() * f), 255).getRGB();
    }

    private static int lighter(int argb, double f) {
        Color c = new Color(argb, true);
        return new Color(Math.min(255, (int) (c.getRed() * f)), Math.min(255, (int) (c.getGreen() * f)), Math.min(255, (int) (c.getBlue() * f)), 255).getRGB();
    }
}
