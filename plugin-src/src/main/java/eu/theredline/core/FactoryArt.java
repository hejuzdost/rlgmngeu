package eu.theredline.core;

import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;

/**
 * Everything Redline Factory looks like, painted by code for the resource pack: the custom blocks (note block
 * states, see FactoryBlocks), the 3D models shown by item displays (droppers, products, upgraders, robots, the
 * truck...) and flat icons. Textures are 16 x 16 pixel art in the Redline colours (red, graphite, steel, hazard
 * yellow); the conveyor, screens, pads, neon and the AI core are animated.
 * Model space: 16 units = one block, the front is south (+z).
 */
public final class FactoryArt {
    private FactoryArt() {}

    // ---------------------------------------------------------------- the palette

    static final int RED = 0xE0262B, RED_DARK = 0x8E1418, BLACK = 0x18181C, GRAPHITE = 0x2E3138, STEEL = 0x7A8089, STEEL_LIGHT = 0xB8BEC6,
            YELLOW = 0xF2C230, WHITE = 0xEDEEF0, CYAN = 0x35D6E6, GREEN = 0x2FB34A, GOLD = 0xE8B73A, PURPLE = 0x8E44D9;
    /** The ten product tiers' colours (dropper bodies, lamps). */
    static final int[] TIER = {0x8A8F96, 0xC9CED6, 0x6E7B8A, 0xC8743A, 0x2F9E4F, 0x3D7BE0, 0xD9A521, 0xE0262B, 0x9B4DE0, 0x35D6E6};
    /** The plots' own colours (plot i of a district): the guide robot, the neon over the gate, the owner's name. */
    static final String[] PLOT_COLOR = {"red", "blue", "green", "yellow", "purple", "orange", "cyan", "pink"};
    static final int[] PLOT_RGB = {0xE0262B, 0x3D7BE0, 0x2FB34A, 0xF2C230, 0x9B4DE0, 0xF07A20, 0x35D6E6, 0xF06BB0};
    /** The four upgraders: smelter, polisher, laser engraver, quality control. */
    static final int[] UPG = {0xF07A20, 0x3D8BE0, 0xE0262B, 0x2FB34A};

    // ---------------------------------------------------------------- the custom blocks

    /** A block: its textures per face (null = the side texture). */
    record Block(String id, String side, String top, String bottom, String south, String north) {}

    /** In this order for ever (the order picks each block's note block state): add new ones at the end only. */
    static final List<Block> BLOCKS = List.of(
            b("rf_floor", "floor"), b("rf_epoxy", "epoxy"), b("rf_plate", "plate"), b("rf_hazard", "hazard"),
            b("rf_asphalt", "asphalt"), new Block("rf_road_x", "asphalt", "road_x", "asphalt", null, null), new Block("rf_road_z", "asphalt", "road_z", "asphalt", null, null),
            b("rf_sidewalk", "sidewalk"), b("rf_foundation", "foundation"),
            new Block("rf_wall_red", "wall_red", "metal_top", "metal_bottom", null, null), new Block("rf_wall_dark", "wall_dark", "metal_top", "metal_bottom", null, null),
            b("rf_brick", "brick"), b("rf_concrete", "concrete"),
            new Block("rf_window", "window", "metal_top", "metal_bottom", null, null), new Block("rf_window_lit", "window_lit", "metal_top", "metal_bottom", null, null),
            new Block("rf_shutter", "shutter", "metal_top", "metal_bottom", null, null),
            new Block("rf_sign_1", "sign_back", "metal_top", "metal_bottom", "sign_1", "sign_back"), new Block("rf_sign_2", "sign_back", "metal_top", "metal_bottom", "sign_2", "sign_back"),
            new Block("rf_sign_3", "sign_back", "metal_top", "metal_bottom", "sign_3", "sign_back"), new Block("rf_sign_4", "sign_back", "metal_top", "metal_bottom", "sign_4", "sign_back"),
            new Block("rf_vent", "vent", "metal_top", "metal_bottom", null, null), new Block("rf_pipes", "pipes", "metal_top", "metal_bottom", null, null),
            new Block("rf_control", "control", "metal_top", "metal_bottom", null, null), new Block("rf_server", "server", "metal_top", "metal_bottom", null, null),
            b("rf_neon_red", "neon_red"), b("rf_neon_cyan", "neon_cyan"),
            new Block("rf_lamp", "metal_top", "metal_top", "lamp", null, null), new Block("rf_roof", "roof_side", "roof", "metal_bottom", null, null),
            new Block("rf_solar", "metal_top", "solar", "metal_bottom", null, null), new Block("rf_crate", "crate", "crate_top", "crate_top", null, null),
            new Block("rf_conveyor", "conveyor_side", "conveyor", "metal_bottom", null, null), new Block("rf_rail", "conveyor_side", "rail_top", "metal_bottom", null, null),
            new Block("rf_pad_buy", "metal_top", "pad_buy", "metal_bottom", null, null), new Block("rf_pad_locked", "metal_top", "pad_locked", "metal_bottom", null, null),
            new Block("rf_pad_collect", "metal_top", "pad_collect", "metal_bottom", null, null), new Block("rf_pad_rebirth", "metal_top", "pad_rebirth", "metal_bottom", null, null),
            new Block("rf_helipad", "metal_top", "helipad", "metal_bottom", null, null), new Block("rf_helipad_h", "metal_top", "helipad_h", "metal_bottom", null, null),
            new Block("rf_skylight", "roof_side", "skylight", "skylight", null, null), new Block("rf_beam", "beam", "metal_top", "metal_top", null, null),
            new Block("rf_generator", "generator", "metal_top", "metal_bottom", null, null), new Block("rf_tank", "tank", "tank_top", "tank_top", null, null),
            new Block("rf_carpet", "concrete", "carpet", "concrete", null, null), new Block("rf_vault_wall", "vault_wall", "metal_top", "metal_bottom", null, null),
            new Block("rf_glass_door", "glass_door", "metal_top", "metal_bottom", null, null), new Block("rf_pad_research", "metal_top", "pad_research", "metal_bottom", null, null),
            b("rf_logo", "logo"), b("rf_curb", "curb"), b("rf_dark_tile", "dark_tile"), b("rf_plaza", "plaza"),
            // the sign read from the north (the plaza's board)
            new Block("rf_signn_1", "sign_back", "metal_top", "metal_bottom", "sign_back", "sign_1"), new Block("rf_signn_2", "sign_back", "metal_top", "metal_bottom", "sign_back", "sign_2"),
            new Block("rf_signn_3", "sign_back", "metal_top", "metal_bottom", "sign_back", "sign_3"), new Block("rf_signn_4", "sign_back", "metal_top", "metal_bottom", "sign_back", "sign_4"),
            // neon in the plots' colours
            b("rf_neon_c0", "neon_c0"), b("rf_neon_c1", "neon_c1"), b("rf_neon_c2", "neon_c2"), b("rf_neon_c3", "neon_c3"),
            b("rf_neon_c4", "neon_c4"), b("rf_neon_c5", "neon_c5"), b("rf_neon_c6", "neon_c6"), b("rf_neon_c7", "neon_c7"),
            // more facades for the customisation
            new Block("rf_wall_blue", "wall_blue", "metal_top", "metal_bottom", null, null), new Block("rf_wall_green", "wall_green", "metal_top", "metal_bottom", null, null),
            new Block("rf_wall_white", "wall_white", "metal_top", "metal_bottom", null, null), new Block("rf_wall_gold", "wall_gold", "metal_top", "metal_bottom", null, null),
            // the HQ tower's glass
            new Block("rf_glass_tower", "glass_tower", "metal_top", "metal_bottom", null, null),
            // the bank's big BANK sign: 8 x 2 blocks, the letters on the south face
            new Block("rf_bsign_0", "sign_back", "metal_top", "metal_bottom", "bsign_0", "sign_back"),
            new Block("rf_bsign_1", "sign_back", "metal_top", "metal_bottom", "bsign_1", "sign_back"),
            new Block("rf_bsign_2", "sign_back", "metal_top", "metal_bottom", "bsign_2", "sign_back"),
            new Block("rf_bsign_3", "sign_back", "metal_top", "metal_bottom", "bsign_3", "sign_back"),
            new Block("rf_bsign_4", "sign_back", "metal_top", "metal_bottom", "bsign_4", "sign_back"),
            new Block("rf_bsign_5", "sign_back", "metal_top", "metal_bottom", "bsign_5", "sign_back"),
            new Block("rf_bsign_6", "sign_back", "metal_top", "metal_bottom", "bsign_6", "sign_back"),
            new Block("rf_bsign_7", "sign_back", "metal_top", "metal_bottom", "bsign_7", "sign_back"),
            new Block("rf_bsign_8", "sign_back", "metal_top", "metal_bottom", "bsign_8", "sign_back"),
            new Block("rf_bsign_9", "sign_back", "metal_top", "metal_bottom", "bsign_9", "sign_back"),
            new Block("rf_bsign_10", "sign_back", "metal_top", "metal_bottom", "bsign_10", "sign_back"),
            new Block("rf_bsign_11", "sign_back", "metal_top", "metal_bottom", "bsign_11", "sign_back"),
            new Block("rf_bsign_12", "sign_back", "metal_top", "metal_bottom", "bsign_12", "sign_back"),
            new Block("rf_bsign_13", "sign_back", "metal_top", "metal_bottom", "bsign_13", "sign_back"),
            new Block("rf_bsign_14", "sign_back", "metal_top", "metal_bottom", "bsign_14", "sign_back"),
            new Block("rf_bsign_15", "sign_back", "metal_top", "metal_bottom", "bsign_15", "sign_back"),
            // the same sign read from the north, the square's setts
            northSign(0), northSign(1), northSign(2), northSign(3), northSign(4), northSign(5), northSign(6), northSign(7),
            northSign(8), northSign(9), northSign(10), northSign(11), northSign(12), northSign(13), northSign(14), northSign(15),
            b("rf_cobble", "cobble"));

    private static Block northSign(int i) {
        return new Block("rf_bsignn_" + i, "sign_back", "metal_top", "metal_bottom", "sign_back", "bsign_" + i);
    }

    private static Block b(String id, String all) {
        return new Block(id, all, all, all, null, null);
    }

    /** Blocks that shine in the dark (neon, lamps, lit windows, signs, pads, screens): full brightness at night. */
    static final java.util.Set<String> GLOW = new java.util.HashSet<>(List.of("rf_neon_red", "rf_neon_cyan", "rf_lamp", "rf_window_lit",
            "rf_sign_1", "rf_sign_2", "rf_sign_3", "rf_sign_4", "rf_signn_1", "rf_signn_2", "rf_signn_3", "rf_signn_4", "rf_pad_buy", "rf_pad_collect",
            "rf_pad_rebirth", "rf_pad_research", "rf_control", "rf_server", "rf_generator", "rf_logo", "rf_pad_locked"));

    static {
        for (int c = 0; c < 8; c++) GLOW.add("rf_neon_c" + c);
        for (int i = 0; i < 16; i++) {
            GLOW.add("rf_bsign_" + i);
            GLOW.add("rf_bsignn_" + i);
        }
    }

    /** Block model json per block id (assets/rlgmng/models/block/factory/). */
    public static Map<String, String> blockModels() {
        Map<String, String> out = new LinkedHashMap<>();
        for (Block bl : BLOCKS) {
            String side = t(bl.side()), south = bl.south() == null ? side : t(bl.south()), north = bl.north() == null ? side : t(bl.north());
            String textures = "\"textures\":{\"particle\":\"" + side + "\",\"north\":\"" + north + "\",\"south\":\"" + south
                    + "\",\"east\":\"" + side + "\",\"west\":\"" + side + "\",\"up\":\"" + t(bl.top()) + "\",\"down\":\"" + t(bl.bottom()) + "\"}";
            if (!GLOW.contains(bl.id())) {
                out.put(bl.id(), "{\"parent\":\"minecraft:block/cube\"," + textures + "}");
                continue;
            }
            // a cube of our own with light_emission: drawn at full brightness, also at night
            StringBuilder faces = new StringBuilder();
            for (String f : new String[]{"north", "south", "east", "west", "up", "down"})
                faces.append(faces.length() > 0 ? "," : "").append('"').append(f).append("\":{\"texture\":\"#").append(f).append("\",\"cullface\":\"").append(f).append("\"}");
            out.put(bl.id(), "{\"parent\":\"minecraft:block/block\"," + textures + ",\"elements\":[{\"from\":[0,0,0],\"to\":[16,16,16],\"light_emission\":15,\"faces\":{" + faces + "}}]}");
        }
        return out;
    }

    private static String t(String name) {
        return name.startsWith("block/") ? "minecraft:" + name : "rlgmng:block/factory/" + name;
    }

    // ---------------------------------------------------------------- painting helpers

    private static BufferedImage img(int w, int h) {
        return new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
    }

    private static int argb(int rgb) {
        return 0xFF000000 | rgb;
    }

    static int scale(int rgb, double f) {
        int r = (int) Math.max(0, Math.min(255, ((rgb >> 16) & 255) * f)), g = (int) Math.max(0, Math.min(255, ((rgb >> 8) & 255) * f)),
                b = (int) Math.max(0, Math.min(255, (rgb & 255) * f));
        return (r << 16) | (g << 8) | b;
    }

    static int mix(int a, int b, double t) {
        int r = (int) (((a >> 16) & 255) * (1 - t) + ((b >> 16) & 255) * t), g = (int) (((a >> 8) & 255) * (1 - t) + ((b >> 8) & 255) * t),
                bl = (int) ((a & 255) * (1 - t) + (b & 255) * t);
        return (r << 16) | (g << 8) | bl;
    }

    static void px(BufferedImage im, int x, int y, int rgb) {
        if (x >= 0 && y >= 0 && x < im.getWidth() && y < im.getHeight()) im.setRGB(x, y, argb(rgb));
    }

    private static int get(BufferedImage im, int x, int y) {
        return im.getRGB(x, y) & 0xFFFFFF;
    }

    static void rect(BufferedImage im, int x, int y, int w, int h, int rgb) {
        for (int i = x; i < x + w; i++) for (int j = y; j < y + h; j++) px(im, i, j, rgb);
    }

    /** Brightness noise over an area (every pixel times 1 ± amount). */
    private static void noise(BufferedImage im, int x, int y, int w, int h, double amount, long seed) {
        Random r = new Random(seed);
        for (int i = x; i < x + w; i++) for (int j = y; j < y + h; j++) {
            if (i < 0 || j < 0 || i >= im.getWidth() || j >= im.getHeight()) continue;
            px(im, i, j, scale(get(im, i, j), 1 + (r.nextDouble() * 2 - 1) * amount));
        }
    }

    private static void noise(BufferedImage im, double amount, long seed) {
        noise(im, 0, 0, im.getWidth(), im.getHeight(), amount, seed);
    }

    /** Light top/left edges, dark bottom/right edges. */
    private static void bevel(BufferedImage im, int x, int y, int w, int h, double light, double dark) {
        for (int i = x; i < x + w; i++) {
            px(im, i, y, scale(get(im, i, y), light));
            px(im, i, y + h - 1, scale(get(im, i, y + h - 1), dark));
        }
        for (int j = y + 1; j < y + h - 1; j++) {
            px(im, x, j, scale(get(im, x, j), light));
            px(im, x + w - 1, j, scale(get(im, x + w - 1, j), dark));
        }
    }

    private static void bevel(BufferedImage im) {
        bevel(im, 0, 0, im.getWidth(), im.getHeight(), 1.25, 0.65);
    }

    static void outline(BufferedImage im, int x, int y, int w, int h, int rgb) {
        rect(im, x, y, w, 1, rgb);
        rect(im, x, y + h - 1, w, 1, rgb);
        rect(im, x, y, 1, h, rgb);
        rect(im, x + w - 1, y, 1, h, rgb);
    }

    private static void rivet(BufferedImage im, int x, int y) {
        px(im, x, y, STEEL_LIGHT);
        px(im, x + 1, y + 1, scale(STEEL, 0.5));
    }

    /** Diagonal stripes in two colours. */
    private static void stripes(BufferedImage im, int x, int y, int w, int h, int a, int b, int width) {
        for (int i = x; i < x + w; i++) for (int j = y; j < y + h; j++) px(im, i, j, ((i + j) / width) % 2 == 0 ? a : b);
    }

    /** A 3 x 5 pixel font for labels. */
    private static final Map<Character, String> FONT = new LinkedHashMap<>();

    static {
        String[] f = {"0", "111101101101111", "1", "010110010010111", "2", "111001111100111", "3", "111001111001111", "4", "101101111001001",
                "5", "111100111001111", "6", "111100111101111", "7", "111001010010010", "8", "111101111101111", "9", "111101111001111",
                "$", "011110010011110", "I", "111010010010111", "V", "101101101101010", "X", "101101010101101", "R", "110101110101101",
                "L", "100100100100111", "F", "111100110100100", "A", "010101111101101", "C", "011100100100011", "T", "111010010010010",
                "O", "010101101101010", "Y", "101101010010010", "E", "111100110100111", "D", "110101101101110", "N", "101111111111101",
                "H", "101101111101101", "S", "011100010001110", "K", "101101110101101", "B", "110101110101110", "G", "011100101101011",
                "P", "110101110100100", "U", "101101101101111", "M", "101111111101101", "W", "101101111111101", "Q", "010101101111011",
                "!", "010010010000010", "%", "101001010100101", ".", "000000000000010", "+", "000010111010000", "-", "000000111000000", " ", "000000000000000"};
        for (int i = 0; i < f.length; i += 2) FONT.put(f[i].charAt(0), f[i + 1]);
    }

    static void text(BufferedImage im, String s, int x, int y, int rgb) {
        for (char c : s.toUpperCase(Locale.ROOT).toCharArray()) {
            String g = FONT.getOrDefault(c, FONT.get(' '));
            for (int k = 0; k < 15; k++) if (g.charAt(k) == '1') px(im, x + k % 3, y + k / 3, rgb);
            x += 4;
        }
    }

    /** The big 5 x 7 letters: seven rows of five bits. */
    private static final Map<Character, int[]> BIG = new LinkedHashMap<>();

    static {
        String[] g = {"A", "0E11111F111111", "B", "1E11111E11111E", "C", "0E11101010110E", "D", "1E11111111111E", "E", "1F10101E10101F", "F", "1F10101E101010",
                "G", "0F10101711110F", "H", "1111111F111111", "I", "0E04040404040E", "K", "11121418141211", "L", "1010101010101F", "M", "111B1515111111",
                "N", "11191513111111", "O", "0E11111111110E", "P", "1E11111E101010", "R", "1E11111E141211", "S", "0F10100E01011E", "T", "1F040404040404",
                "U", "1111111111110E", "V", "1111111111 0A04".replace(" ", ""), "X", "11110A040A1111", "Y", "11110A04040404", "0", "0E11131519110E", "1", "040C040404040E", "2", "0E11010204081F",
                "3", "1F02040201110E", "4", "02060A121F0202", "5", "1F101E0101110E", "6", "0608101E11110E", "7", "1F010204080808", "8", "0E11110E11110E", "9", "0E11110F01020C",
                "+", "0004041F040400", "%", "18190204081303", "$", "040F140E051E04", "!", "04040404040004", "-", "0000001F000000", " ", "00000000000000"};
        for (int i = 0; i < g.length; i += 2) {
            int[] rows = new int[7];
            for (int y = 0; y < 7; y++) rows[y] = Integer.parseInt(g[i + 1].substring(y * 2, y * 2 + 2), 16);
            BIG.put(g[i].charAt(0), rows);
        }
    }

    /** The big letters, each pixel {@code k} times bigger. */
    static void big(BufferedImage im, String s, int x, int y, int rgb, int k) {
        for (char c : s.toUpperCase(Locale.ROOT).toCharArray()) {
            int[] g = BIG.getOrDefault(c, BIG.get(' '));
            for (int row = 0; row < 7; row++) for (int col = 0; col < 5; col++) if ((g[row] >> (4 - col) & 1) == 1) rect(im, x + col * k, y + row * k, k, k, rgb);
            x += 6 * k;
        }
    }

    static int bigWidth(String s) {
        return s.length() * 6 - 1;
    }

    static int textWidth(String s) {
        return s.length() * 4 - 1;
    }

    /** Stacks frames under each other (an animated texture strip). */
    private static BufferedImage strip(List<BufferedImage> frames) {
        BufferedImage out = img(frames.get(0).getWidth(), frames.get(0).getHeight() * frames.size());
        Graphics2D g = out.createGraphics();
        for (int i = 0; i < frames.size(); i++) g.drawImage(frames.get(i), 0, i * frames.get(0).getHeight(), null);
        g.dispose();
        return out;
    }

    private static BufferedImage solid(int rgb, double noise, long seed) {
        BufferedImage im = img(16, 16);
        rect(im, 0, 0, 16, 16, rgb);
        noise(im, noise, seed);
        return im;
    }

    // ---------------------------------------------------------------- block textures

    private static BufferedImage floor() {
        BufferedImage im = solid(0x3A3D44, 0.05, 1);
        for (int i = 0; i < 16; i++) {
            px(im, i, 0, 0x2A2C31);
            px(im, i, 8, 0x2A2C31);
            px(im, 0, i, 0x2A2C31);
            px(im, 8, i, 0x2A2C31);
            px(im, i, 1, 0x464A52);
            px(im, i, 9, 0x464A52);
        }
        Random r = new Random(3);
        for (int k = 0; k < 6; k++) px(im, r.nextInt(16), r.nextInt(16), 0x52565E);
        return im;
    }

    private static BufferedImage epoxy() {
        BufferedImage im = solid(0xA3262C, 0.03, 2);
        Random r = new Random(5);
        for (int k = 0; k < 16; k++) px(im, r.nextInt(16), r.nextInt(16), r.nextBoolean() ? 0xB8343A : 0x8C1C22);
        // a soft shine across, the joints at the edge
        for (int x = 0; x < 16; x++) for (int y = 0; y < 16; y++) if ((x + y) % 16 < 3) px(im, x, y, scale(get(im, x, y), 1.09));
        for (int i = 0; i < 16; i++) {
            px(im, i, 0, scale(get(im, i, 0), 0.82));
            px(im, 0, i, scale(get(im, 0, i), 0.82));
        }
        return im;
    }

    private static BufferedImage plate() {
        BufferedImage im = solid(0x8C9299, 0.04, 3);
        for (int y = 1; y < 16; y += 4) for (int x = (y / 4 % 2) * 2; x < 16; x += 4) {
            px(im, x, y, 0xC9CED6);
            px(im, x + 1, y + 1, 0xC9CED6);
            px(im, x + 1, y + 2, 0x5E636A);
        }
        bevel(im);
        return im;
    }

    private static BufferedImage hazard() {
        BufferedImage im = img(16, 16);
        stripes(im, 0, 0, 16, 16, YELLOW, 0x1E1E22, 4);
        noise(im, 0.07, 4);
        return im;
    }

    private static BufferedImage asphalt() {
        BufferedImage im = solid(0x2C2E33, 0.12, 6);
        Random r = new Random(7);
        for (int k = 0; k < 10; k++) px(im, r.nextInt(16), r.nextInt(16), 0x50535A);
        return im;
    }

    private static BufferedImage road(boolean alongX) {
        BufferedImage im = asphalt();
        for (int i = 2; i < 12; i++) {
            if (alongX) {
                px(im, i, 7, 0xE8E8E8);
                px(im, i, 8, 0xD6D6D6);
            } else {
                px(im, 7, i, 0xE8E8E8);
                px(im, 8, i, 0xD6D6D6);
            }
        }
        return im;
    }

    private static BufferedImage sidewalk() {
        BufferedImage im = solid(0xB9BCC1, 0.05, 8);
        for (int i = 0; i < 16; i++) {
            px(im, i, 0, 0x8E9197);
            px(im, 0, i, 0x8E9197);
            px(im, i, 8, 0x9A9DA3);
            px(im, 8, i, 0x9A9DA3);
        }
        return im;
    }

    private static BufferedImage foundation() {
        BufferedImage im = solid(0x8F9399, 0.07, 9);
        int[][] crack = {{3, 4}, {4, 5}, {5, 5}, {6, 6}, {6, 7}, {7, 8}, {11, 2}, {12, 3}, {12, 4}, {10, 12}, {11, 13}, {12, 13}};
        for (int[] c : crack) px(im, c[0], c[1], 0x5F6369);
        px(im, 2, 13, 0x7A3A1E);
        px(im, 13, 9, 0x7A3A1E);
        bevel(im, 0, 0, 16, 16, 1.1, 0.8);
        return im;
    }

    /** Corrugated metal sheet with vertical ribs. */
    private static BufferedImage corrugated(int base) {
        BufferedImage im = img(16, 16);
        double[] rib = {1.25, 1.05, 0.8, 1.0};
        for (int x = 0; x < 16; x++) for (int y = 0; y < 16; y++) px(im, x, y, scale(base, rib[x % 4]));
        noise(im, 0.05, base);
        for (int x = 1; x < 16; x += 4) {
            rivet(im, x, 1);
            rivet(im, x, 13);
        }
        return im;
    }

    private static BufferedImage metal(int base, long seed) {
        BufferedImage im = solid(base, 0.05, seed);
        bevel(im);
        rivet(im, 1, 1);
        rivet(im, 13, 1);
        rivet(im, 1, 13);
        rivet(im, 13, 13);
        return im;
    }

    /** Smooth sheet metal with a thin joint: big areas of it do not turn into a grid of rivets. */
    private static BufferedImage sheet(int base, long seed) {
        BufferedImage im = solid(base, 0.03, seed);
        for (int x = 0; x < 16; x++) for (int y = 0; y < 16; y++) if ((y * 5 + (int) seed) % 7 == 0) px(im, x, y, scale(get(im, x, y), 0.95));
        for (int i = 0; i < 16; i++) {
            px(im, i, 0, scale(get(im, i, 0), 1.12));
            px(im, i, 15, scale(get(im, i, 15), 0.82));
            px(im, 0, i, scale(get(im, 0, i), 1.07));
            px(im, 15, i, scale(get(im, 15, i), 0.86));
        }
        return im;
    }

    private static BufferedImage brick() {
        BufferedImage im = solid(0x3B3B3B, 0.03, 10);
        for (int row = 0; row < 4; row++) for (int col = -1; col < 3; col++) {
            int x = col * 8 + (row % 2) * 4, y = row * 4;
            int c = mix(0x7A2420, 0x9A3026, new Random(row * 7 + col).nextDouble());
            rect(im, x + 1, y + 1, 7, 3, c);
            for (int i = x + 1; i < x + 8; i++) px(im, i, y + 1, scale(c, 1.2));
        }
        noise(im, 0.06, 11);
        return im;
    }

    private static BufferedImage concrete() {
        BufferedImage im = solid(0xA7ABB1, 0.05, 12);
        outline(im, 0, 0, 16, 16, 0x868A90);
        for (int[] h : new int[][]{{4, 4}, {11, 4}, {4, 11}, {11, 11}}) {
            px(im, h[0], h[1], 0x6E7278);
            px(im, h[0] + 1, h[1] + 1, 0xC2C6CB);
        }
        return im;
    }

    private static BufferedImage window(boolean lit) {
        BufferedImage im = img(16, 16);
        rect(im, 0, 0, 16, 16, 0x5A6068);
        for (int y = 2; y < 14; y++) for (int x = 2; x < 14; x++) {
            double t = (x + y) / 26.0;
            px(im, x, y, lit ? mix(0xF6DA86, 0xD79A3E, t) : mix(0x2E5A7A, 0x16324A, t));
        }
        if (lit) {
            for (int y = 3; y < 14; y += 3) for (int x = 2; x < 14; x++) px(im, x, y, 0xC9853A);
        } else {
            for (int i = 0; i < 5; i++) {
                px(im, 4 + i, 11 - i, 0x7FA9C6);
                px(im, 8 + i, 12 - i, 0x5E8AA8);
            }
        }
        rect(im, 7, 2, 2, 12, 0x5A6068);
        bevel(im);
        outline(im, 1, 1, 14, 14, 0x3E434A);
        return im;
    }

    private static BufferedImage shutter() {
        BufferedImage im = img(16, 16);
        for (int y = 0; y < 16; y++) for (int x = 0; x < 16; x++) px(im, x, y, y % 2 == 0 ? 0x8B9199 : 0x6A7078);
        noise(im, 0.04, 13);
        rect(im, 6, 12, 4, 1, 0x3A3E44);
        stripes(im, 0, 14, 16, 2, YELLOW, 0x1E1E22, 2);
        return im;
    }

    /** The REDLINE / FACTORY sign, 128 x 32, cut into four blocks. */
    private static BufferedImage signWide() {
        BufferedImage im = img(128, 32);
        for (int y = 0; y < 32; y++) for (int x = 0; x < 128; x++) px(im, x, y, (x + y) % 2 == 0 ? 0x131316 : 0x17171B);
        rect(im, 0, 0, 128, 2, RED);
        rect(im, 0, 2, 128, 1, RED_DARK);
        rect(im, 0, 30, 128, 2, RED);
        rect(im, 0, 29, 128, 1, RED_DARK);
        int x = (128 - bigWidth("REDLINE") * 2) / 2;
        big(im, "REDLINE", x + 1, 6, RED_DARK, 2);
        big(im, "REDLINE", x, 5, 0xFF4A4A, 2);
        // the upper half of the letters catches the light
        for (int yy = 5; yy < 11; yy++) for (int xx = 0; xx < 128; xx++) if (get(im, xx, yy) == 0xFF4A4A) px(im, xx, yy, yy < 7 ? 0xFFA8A0 : 0xFF7068);
        int w = bigWidth("FACTORY");
        big(im, "FACTORY", (128 - w) / 2, 21, 0xE6E8EC, 1);
        for (int side = 0; side < 2; side++) for (int k = 0; k < 26; k++) {
            int xx = side == 0 ? 8 + k : 119 - k;
            px(im, xx, 24, k % 6 < 3 ? YELLOW : 0x26262A);
            px(im, xx, 25, k % 6 < 3 ? YELLOW : 0x26262A);
        }
        return im;
    }

    /** "BANK" in big gold letters (the 3 x 5 font, 5 times bigger, with a shadow) on dark red with a gold frame: 128 x 32. */
    private static BufferedImage bankSign() {
        BufferedImage im = img(128, 32);
        for (int x = 0; x < 128; x++) for (int y = 0; y < 32; y++) {
            boolean frame = x < 2 || y < 2 || x > 125 || y > 29, inner = x == 3 || y == 3 || x == 124 || y == 28;
            px(im, x, y, frame ? GOLD : inner ? 0x8E1418 : scale(0x3A0E14, 0.92 + 0.08 * ((x / 3 + y / 3) % 2)));
        }
        // its own wide 5 x 5 letters (the 3 x 5 font's N reads like an H), each pixel 4 wide and 5 high
        String[] glyphs = {"1111010001111101000111110", "0111010001111111000110001", "1000111001101011001110001", "1000110010111001001010001"};
        int x0 = 15;
        for (String g : glyphs) {
            for (int k = 0; k < 25; k++) {
                if (g.charAt(k) != '1') continue;
                int gx = x0 + (k % 5) * 4, gy = 4 + (k / 5) * 5;
                rect(im, gx + 1, gy + 1, 4, 5, 0x5A3A08);
                rect(im, gx, gy, 4, 5, YELLOW);
                rect(im, gx, gy, 4, 1, 0xFFE58A);
            }
            x0 += 26;
        }
        return im;
    }

    private static BufferedImage cut(BufferedImage wide, int i) {
        BufferedImage im = img(32, 32);
        for (int x = 0; x < 32; x++) for (int y = 0; y < 32; y++) im.setRGB(x, y, wide.getRGB(i * 32 + x, y));
        return im;
    }

    private static BufferedImage vent() {
        BufferedImage im = metal(0x6C727A, 14);
        for (int y = 3; y < 13; y += 2) rect(im, 3, y, 10, 1, 0x1E2024);
        return im;
    }

    private static BufferedImage pipes() {
        BufferedImage im = solid(0x34373E, 0.05, 15);
        int[][] p = {{2, RED}, {9, 0x8C9299}};
        for (int[] pp : p) for (int x = 0; x < 5; x++) {
            double f = new double[]{0.7, 1.05, 1.3, 1.05, 0.7}[x];
            for (int y = 0; y < 16; y++) px(im, pp[0] + x, y, scale(pp[1], f));
        }
        for (int x = 1; x < 8; x++) px(im, x, 6, 0x222428);
        rect(im, 9, 9, 5, 1, 0x222428);
        rect(im, 10, 4, 3, 3, YELLOW);
        px(im, 11, 5, 0x6B5410);
        return im;
    }

    private static List<BufferedImage> control() {
        List<BufferedImage> frames = new ArrayList<>();
        for (int f = 0; f < 4; f++) {
            BufferedImage im = metal(0x3A3E46, 16);
            rect(im, 2, 2, 12, 6, 0x0E2A16);
            for (int b = 0; b < 4; b++) {
                int h = 1 + (b * 3 + f * 2) % 5;
                rect(im, 3 + b * 3, 7 - h, 2, h, 0x3BE36A);
            }
            int[] lamps = {0xE0262B, 0x2FB34A, 0xF2C230, 0x3D8BE0};
            for (int i = 0; i < 4; i++) {
                boolean on = (i + f) % 3 != 0;
                rect(im, 2 + i * 3, 10, 2, 2, on ? lamps[i] : scale(lamps[i], 0.35));
            }
            rect(im, 2, 13, 12, 1, 0x22252A);
            frames.add(im);
        }
        return frames;
    }

    private static List<BufferedImage> server() {
        List<BufferedImage> frames = new ArrayList<>();
        Random r = new Random(17);
        boolean[][] on = new boolean[4][16];
        for (int f = 0; f < 4; f++) for (int k = 0; k < 16; k++) on[f][k] = r.nextInt(3) > 0;
        for (int f = 0; f < 4; f++) {
            BufferedImage im = solid(0x15161A, 0.03, 18);
            for (int u = 0; u < 4; u++) {
                int y = 1 + u * 4;
                rect(im, 1, y, 14, 3, 0x26282E);
                rect(im, 1, y, 14, 1, 0x34363D);
                for (int k = 0; k < 4; k++) px(im, 9 + k, y + 1, on[f][u * 4 + k] ? (k % 2 == 0 ? 0x3BE36A : 0x3DB8F0) : 0x2A3A2E);
                rect(im, 2, y + 1, 5, 1, 0x101114);
            }
            frames.add(im);
        }
        return frames;
    }

    private static List<BufferedImage> neon(int c) {
        List<BufferedImage> frames = new ArrayList<>();
        for (int f = 0; f < 2; f++) {
            BufferedImage im = img(16, 16);
            for (int x = 0; x < 16; x++) for (int y = 0; y < 16; y++) {
                // an even light with a paler core: a row of them reads as one long tube, whichever way it runs
                double d = Math.max(Math.abs(7.5 - x), Math.abs(7.5 - y)) / 7.5;
                px(im, x, y, scale(mix(c, 0xFFFFFF, 0.42 - 0.34 * d * d * d), f == 0 ? 1 : 0.72));
            }
            frames.add(im);
        }
        return frames;
    }

    private static BufferedImage lamp() {
        BufferedImage im = img(16, 16);
        rect(im, 0, 0, 16, 16, 0x5D636B);
        for (int x = 2; x < 14; x++) for (int y = 2; y < 14; y++) px(im, x, y, mix(0xFFFFFF, 0xDDE8F5, Math.abs(7.5 - y) / 8));
        outline(im, 1, 1, 14, 14, 0x9AA2AC);
        return im;
    }

    private static BufferedImage roof() {
        BufferedImage im = img(16, 16);
        double[] rib = {1.2, 1.0, 0.82, 1.0};
        for (int x = 0; x < 16; x++) for (int y = 0; y < 16; y++) px(im, x, y, scale(0x6C7178, rib[y % 4]));
        noise(im, 0.05, 19);
        Random r = new Random(20);
        for (int k = 0; k < 4; k++) px(im, r.nextInt(16), r.nextInt(16), 0x7A4A2A);
        return im;
    }

    private static BufferedImage solar() {
        BufferedImage im = img(16, 16);
        rect(im, 0, 0, 16, 16, 0xA8AEB6);
        for (int cx = 0; cx < 2; cx++) for (int cy = 0; cy < 2; cy++) {
            int x0 = 1 + cx * 7, y0 = 1 + cy * 7;
            for (int x = 0; x < 7; x++) for (int y = 0; y < 7; y++) px(im, x0 + x, y0 + y, mix(0x1D3C78, 0x2C5AA8, (x + y) / 14.0));
            rect(im, x0 + 3, y0, 1, 7, 0x8AA0C8);
            rect(im, x0, y0 + 3, 7, 1, 0x8AA0C8);
        }
        px(im, 3, 2, 0xCFE0FF);
        px(im, 10, 9, 0xCFE0FF);
        return im;
    }

    private static BufferedImage crate(boolean top) {
        BufferedImage im = img(16, 16);
        for (int y = 0; y < 16; y++) for (int x = 0; x < 16; x++) px(im, x, y, scale(0x9B6B3A, (top ? x : y) % 5 == 0 ? 0.8 : 1));
        noise(im, 0.07, 21);
        outline(im, 0, 0, 16, 16, 0x5C3B1C);
        outline(im, 1, 1, 14, 14, 0x7A5028);
        if (!top) for (int i = 2; i < 14; i++) {
            px(im, i, i, 0x6A4522);
            px(im, i, 15 - i, 0x6A4522);
        }
        text(im, "RL", 5, 5, RED_DARK);
        return im;
    }

    private static List<BufferedImage> conveyor() {
        List<BufferedImage> frames = new ArrayList<>();
        for (int f = 0; f < 8; f++) {
            BufferedImage im = img(16, 16);
            rect(im, 0, 0, 16, 16, 0x232326);
            for (int y = 2; y < 14; y++) for (int x = 0; x < 16; x++) {
                // chevrons pointing east (+x), sliding 2 px a frame
                int u = Math.floorMod(x - f * 2 + Math.abs(y - 7) , 8);
                if (u == 0 || u == 1) px(im, x, y, u == 0 ? 0x4A4C52 : 0x3A3C42);
            }
            rect(im, 0, 0, 16, 2, 0x8C9299);
            rect(im, 0, 14, 16, 2, 0x8C9299);
            for (int x = 0; x < 16; x += 4) {
                px(im, (x + f * 2) % 16, 0, 0xC9CED6);
                px(im, (x + f * 2) % 16, 15, 0x5E636A);
            }
            frames.add(im);
        }
        return frames;
    }

    private static BufferedImage conveyorSide() {
        BufferedImage im = solid(0x4A4F57, 0.04, 22);
        stripes(im, 0, 0, 16, 3, YELLOW, 0x1E1E22, 2);
        for (int x = 2; x < 16; x += 5) {
            rect(im, x, 7, 3, 3, 0x9AA0A8);
            px(im, x + 1, 8, 0x2A2D32);
        }
        rect(im, 0, 15, 16, 1, 0x2A2D32);
        return im;
    }

    private static BufferedImage railTop() {
        BufferedImage im = solid(0x6A7078, 0.04, 23);
        stripes(im, 0, 4, 16, 8, YELLOW, 0x1E1E22, 3);
        rect(im, 0, 3, 16, 1, 0x3A3E44);
        rect(im, 0, 12, 16, 1, 0x3A3E44);
        return im;
    }

    /** A pad on the floor with a symbol, in a few frames that pulse or shine. */
    private static List<BufferedImage> pad(int base, String symbol, int frames, boolean shine) {
        List<BufferedImage> out = new ArrayList<>();
        for (int f = 0; f < frames; f++) {
            BufferedImage im = img(16, 16);
            double pulse = shine ? 1 : 0.9 + 0.12 * Math.sin(f * Math.PI * 2 / frames);
            for (int x = 0; x < 16; x++) for (int y = 0; y < 16; y++) {
                double edge = Math.min(Math.min(x, 15 - x), Math.min(y, 15 - y));
                px(im, x, y, scale(base, (edge < 1 ? 0.55 : edge < 2 ? 0.8 : 1.0) * pulse));
            }
            if (shine) for (int k = -3; k <= 3; k++) {
                int d = f * 4 - 8 + k;
                for (int x = 0; x < 16; x++) {
                    int y = d - x + 8;
                    if (y >= 2 && y < 14 && x >= 2 && x < 14) px(im, x, y, mix(get(im, x, y), 0xFFFFFF, 0.35 - Math.abs(k) * 0.08));
                }
            }
            drawSymbol(im, symbol, scale(base, 0.4), mix(base, 0xFFFFFF, 0.75));
            out.add(im);
        }
        return out;
    }

    /** Big 8 x 8 symbols for pads and icons. */
    private static void drawSymbol(BufferedImage im, String s, int shadow, int c) {
        symbol(im, s, 4, 4, shadow, c);
    }

    /** The symbol with its top left corner at (x0, y0). */
    static void symbol(BufferedImage im, String s, int x0, int y0, int shadow, int c) {
        String[] g = switch (s) {
            case "$" -> new String[]{"...##...", "..####..", ".##.#...", "..###...", "...###..", "...#.##.", "..####..", "...##..."};
            case "coin" -> new String[]{"..####..", ".#....#.", "#..##..#", "#.#..#.#", "#.#..#.#", "#..##..#", ".#....#.", "..####.."};
            case "lock" -> new String[]{"..####..", ".#....#.", ".#....#.", "########", "###..###", "###..###", "########", "........"};
            case "rebirth" -> new String[]{"..####..", ".#....##", "#....###", "#.......", "#......#", "###....#", "##....#.", "..####.."};
            case "flask" -> new String[]{"..####..", "...##...", "...##...", "..#..#..", ".#....#.", "#.####.#", "########", ".######."};
            case "H" -> new String[]{"#......#", "#......#", "#......#", "########", "########", "#......#", "#......#", "#......#"};
            case "bolt" -> new String[]{"....###.", "...###..", "..###...", ".######.", "...###..", "..###...", ".##.....", "#......."};
            case "drop" -> new String[]{"...##...", "...##...", "..####..", ".######.", ".######.", "#######.", ".######.", "..####.."};
            default -> new String[0];
        };
        for (int y = 0; y < g.length; y++) for (int x = 0; x < 8; x++) if (g[y].charAt(x) == '#') {
            px(im, x0 + x + 1, y0 + y + 1, shadow);
            px(im, x0 + x, y0 + y, c);
        }
    }

    private static BufferedImage helipad(boolean h) {
        BufferedImage im = solid(0x2A2D33, 0.06, 24);
        if (h) {
            for (int y = 3; y < 13; y++) {
                rect(im, 4, y, 2, 1, WHITE);
                rect(im, 10, y, 2, 1, WHITE);
            }
            rect(im, 6, 7, 4, 2, WHITE);
        }
        return im;
    }

    private static BufferedImage skylight() {
        BufferedImage im = img(16, 16);
        rect(im, 0, 0, 16, 16, 0x6C7178);
        for (int x = 1; x < 15; x++) for (int y = 1; y < 15; y++) px(im, x, y, mix(0x7FB4D6, 0x3E7FA8, (x + y) / 28.0));
        rect(im, 7, 1, 2, 14, 0x6C7178);
        for (int i = 0; i < 4; i++) px(im, 2 + i, 6 - i, 0xD6ECFA);
        return im;
    }

    private static BufferedImage beam() {
        BufferedImage im = img(16, 16);
        rect(im, 0, 0, 16, 16, scale(0x9E1F24, 0.6));
        rect(im, 0, 0, 3, 16, 0x9E1F24);
        rect(im, 13, 0, 3, 16, 0x9E1F24);
        rect(im, 6, 0, 4, 16, 0x7E181C);
        for (int y = 2; y < 16; y += 6) {
            rivet(im, 1, y);
            rivet(im, 13, y);
        }
        noise(im, 0.05, 25);
        return im;
    }

    private static List<BufferedImage> generator() {
        List<BufferedImage> frames = new ArrayList<>();
        for (int f = 0; f < 4; f++) {
            BufferedImage im = metal(0x5B616A, 26);
            stripes(im, 0, 12, 16, 4, YELLOW, 0x1E1E22, 2);
            rect(im, 2, 2, 7, 7, 0xE6E8EB);
            outline(im, 2, 2, 7, 7, 0x2A2D32);
            double a = Math.PI * (0.85 + f * 0.1);
            for (int r = 0; r < 3; r++) px(im, 5 + (int) Math.round(Math.cos(a) * r), 5 - (int) Math.round(Math.sin(a) * r), RED);
            rect(im, 11, 3, 3, 2, f % 2 == 0 ? 0x3BE36A : 0x1D5A2C);
            rect(im, 11, 6, 3, 2, f == 3 ? RED : 0x5A1A1A);
            frames.add(im);
        }
        return frames;
    }

    private static BufferedImage tank(boolean top) {
        BufferedImage im = solid(0xE6E8EB, 0.03, 27);
        if (top) {
            outline(im, 4, 4, 8, 8, 0x8C9299);
            rect(im, 6, 6, 4, 4, 0xB8BEC6);
        } else {
            rect(im, 0, 6, 16, 4, RED);
            for (int x = 0; x < 16; x++) {
                px(im, x, 6, 0xF04A4F);
                px(im, x, 9, RED_DARK);
            }
            for (int x = 1; x < 16; x += 5) {
                rivet(im, x, 2);
                rivet(im, x, 12);
            }
            for (int y = 0; y < 16; y++) px(im, 0, y, 0xB8BEC6);
        }
        return im;
    }

    private static BufferedImage carpet() {
        BufferedImage im = solid(0x4A5566, 0.05, 28);
        for (int x = 0; x < 16; x += 4) for (int y = 0; y < 16; y += 4) px(im, x + (y / 4 % 2) * 2, y, 0x5B6678);
        return im;
    }

    private static BufferedImage vaultWall() {
        BufferedImage im = metal(0x4E545C, 29);
        for (int y = 4; y < 13; y += 4) for (int x = 3; x < 14; x += 4) rivet(im, x, y);
        rect(im, 0, 7, 16, 1, 0x3A3E44);
        return im;
    }

    private static BufferedImage glassDoor() {
        BufferedImage im = window(false);
        rect(im, 6, 7, 1, 3, STEEL_LIGHT);
        rect(im, 9, 7, 1, 3, STEEL_LIGHT);
        return im;
    }

    private static BufferedImage logo() {
        BufferedImage im = solid(0x141416, 0.03, 30);
        for (int x = 0; x < 16; x++) for (int y = 0; y < 16; y++) {
            double d = Math.hypot(x - 7.5, y - 7.5);
            if (d > 5.6 && d < 7.2) px(im, x, y, d > 6.6 ? RED_DARK : RED);
        }
        text(im, "RL", 5, 6, 0xF2F2F2);
        return im;
    }

    private static BufferedImage curb() {
        BufferedImage im = img(16, 16);
        stripes(im, 0, 0, 16, 16, RED, 0xEDEEF0, 4);
        noise(im, 0.05, 31);
        return im;
    }

    private static BufferedImage darkTile() {
        BufferedImage im = solid(0x26282D, 0.04, 32);
        outline(im, 0, 0, 16, 16, 0x3A3D44);
        for (int i = 2; i < 14; i++) px(im, i, i, 0x2E3036);
        return im;
    }

    /** Big paving stones, a red one's corner here and there would tile badly: only the shades differ. */
    private static BufferedImage plaza() {
        BufferedImage im = img(16, 16);
        int[] stone = {0xB4B8BE, 0xA6AAB1, 0xAAAEB5, 0xBABDC3};
        for (int q = 0; q < 4; q++) {
            int x0 = q % 2 * 8, y0 = q / 2 * 8;
            rect(im, x0, y0, 8, 8, stone[q]);
            bevel(im, x0, y0, 7, 7, 1.1, 0.88);
            rect(im, x0 + 7, y0, 1, 8, 0x7C8087);
            rect(im, x0, y0 + 7, 8, 1, 0x7C8087);
        }
        noise(im, 0.035, 33);
        return im;
    }

    /** Granite setts, laid in rows shifted by half a stone, every stone in its own grey. */
    private static BufferedImage cobble() {
        BufferedImage im = img(16, 16);
        rect(im, 0, 0, 16, 16, 0x6E6A66);
        int[] tone = {0xA39D96, 0x958F89, 0xAEA79E, 0x8C8782, 0x9F968C, 0xB2ACA5};
        for (int row = 0; row < 4; row++) for (int k = 0; k < 4; k++) {
            int c = tone[(row * 7 + k * 5 + row * k) % 6];
            for (int x = 0; x < 3; x++) for (int y = 0; y < 3; y++) {
                double l = y == 0 || x == 0 ? 1.08 : y == 2 || x == 2 ? 0.9 : 1;
                px(im, (k * 4 + x + row % 2 * 2) % 16, row * 4 + y, scale(c, l));
            }
        }
        noise(im, 0.03, 41);
        return im;
    }

    // ---------------------------------------------------------------- model textures

    private static List<BufferedImage> core() {
        List<BufferedImage> frames = new ArrayList<>();
        for (int f = 0; f < 6; f++) {
            BufferedImage im = img(16, 16);
            double p = 0.75 + 0.25 * Math.sin(f * Math.PI / 3);
            for (int x = 0; x < 16; x++) for (int y = 0; y < 16; y++) {
                double d = Math.hypot(x - 7.5, y - 7.5) / 10.6;
                px(im, x, y, scale(mix(0xE8FFFF, CYAN, d), p * (1.1 - d * 0.4)));
            }
            for (int i = 0; i < 16; i += 5) {
                rect(im, i, 0, 1, 16, scale(CYAN, 0.6 * p));
                rect(im, 0, i, 16, 1, scale(CYAN, 0.6 * p));
            }
            frames.add(im);
        }
        return frames;
    }

    private static List<BufferedImage> upgEmit(int k) {
        List<BufferedImage> frames = new ArrayList<>();
        for (int f = 0; f < 4; f++) {
            BufferedImage im = img(16, 16);
            for (int x = 0; x < 16; x++) for (int y = 0; y < 16; y++) {
                double w = 0.6 + 0.4 * Math.sin((y + f * 4) * Math.PI / 8);
                px(im, x, y, scale(mix(UPG[k], 0xFFFFFF, 0.45), w));
            }
            frames.add(im);
        }
        return frames;
    }

    /** A robot's visor: 0 = two eyes and a smile, 1 = a blink, 2 = happy. */
    private static BufferedImage robotFace(int f) {
        BufferedImage im = img(16, 16);
        for (int x = 0; x < 16; x++) for (int y = 0; y < 16; y++) px(im, x, y, y % 2 == 0 ? 0x0B1C24 : 0x0E242E);
        outline(im, 0, 0, 16, 16, 0x1E2A33);
        int c = 0x5CF0FF;
        for (int e : new int[]{3, 10}) {
            if (f == 0) {
                rect(im, e, 4, 3, 5, c);
                px(im, e + 2, 4, 0xFFFFFF);
                px(im, e + 1, 5, 0xE6FCFF);
            } else if (f == 1) rect(im, e, 6, 3, 1, c);
            else {
                px(im, e, 6, c);
                px(im, e + 1, 5, c);
                px(im, e + 2, 6, c);
            }
        }
        rect(im, 6, 12, 4, 1, c);
        px(im, 5, 11, c);
        px(im, 10, 11, c);
        return im;
    }

    private static List<BufferedImage> meteor() {
        List<BufferedImage> frames = new ArrayList<>();
        for (int f = 0; f < 4; f++) {
            BufferedImage im = solid(0x3A2E2A, 0.2, 98);
            int[][] cracks = {{2, 3}, {3, 4}, {4, 4}, {5, 5}, {9, 2}, {10, 3}, {10, 4}, {11, 5}, {6, 9}, {7, 10}, {8, 10}, {9, 11}, {12, 12}, {13, 12}, {3, 12}, {4, 13}};
            double p = 0.75 + 0.25 * Math.sin(f * Math.PI / 2);
            for (int[] c : cracks) px(im, c[0], c[1], scale(0xFF8A20, p * 1.15));
            frames.add(im);
        }
        return frames;
    }

    /** texture name -> png (assets/rlgmng/textures/block/factory/). */
    public static Map<String, BufferedImage> textures() {
        Map<String, BufferedImage> m = new LinkedHashMap<>();
        m.put("floor", floor());
        m.put("epoxy", epoxy());
        m.put("plate", plate());
        m.put("hazard", hazard());
        m.put("asphalt", asphalt());
        m.put("road_x", road(true));
        m.put("road_z", road(false));
        m.put("sidewalk", sidewalk());
        m.put("foundation", foundation());
        m.put("wall_red", corrugated(0xB0242A));
        m.put("wall_dark", corrugated(0x34373E));
        m.put("wall_blue", corrugated(0x2E5FB8));
        m.put("wall_green", corrugated(0x2F8A4A));
        m.put("wall_white", corrugated(0xD8DCE2));
        m.put("wall_gold", corrugated(0xC9A23A));
        BufferedImage tower = img(16, 16);
        for (int x = 0; x < 16; x++) for (int y = 0; y < 16; y++) px(tower, x, y, mix(0x5A8FB8, 0x1E3A52, (x + y) / 30.0));
        for (int i = 0; i < 16; i++) {
            px(tower, i, 0, 0x8C9299);
            px(tower, 0, i, 0x8C9299);
            px(tower, i, 8, 0x6E747C);
        }
        for (int i = 0; i < 5; i++) px(tower, 3 + i, 6 - i, 0xBFDDF2);
        m.put("glass_tower", tower);
        m.put("metal_top", sheet(0x5D636B, 34));
        m.put("metal_bottom", sheet(0x40454C, 35));
        m.put("brick", brick());
        m.put("concrete", concrete());
        m.put("window", window(false));
        m.put("window_lit", window(true));
        m.put("shutter", shutter());
        BufferedImage wide = signWide();
        for (int i = 0; i < 4; i++) m.put("sign_" + (i + 1), cut(wide, i));
        BufferedImage bank = bankSign();
        for (int i = 0; i < 16; i++) {
            BufferedImage t = img(16, 16);
            for (int x = 0; x < 16; x++) for (int y = 0; y < 16; y++) t.setRGB(x, y, bank.getRGB((i % 8) * 16 + x, (i / 8) * 16 + y));
            m.put("bsign_" + i, t);
        }
        m.put("sign_back", sheet(0x26282D, 36));
        m.put("vent", vent());
        m.put("pipes", pipes());
        m.put("control", strip(control()));
        m.put("server", strip(server()));
        m.put("neon_red", strip(neon(0xFF3030)));
        m.put("neon_cyan", strip(neon(0x30E0F0)));
        m.put("lamp", lamp());
        m.put("roof", roof());
        m.put("roof_side", metal(0x6C7178, 37));
        m.put("solar", solar());
        m.put("crate", crate(false));
        m.put("crate_top", crate(true));
        m.put("conveyor", strip(conveyor()));
        m.put("conveyor_side", conveyorSide());
        m.put("rail_top", railTop());
        m.put("pad_buy", strip(pad(GREEN, "$", 6, false)));
        m.put("pad_locked", strip(pad(0xB3302F, "lock", 1, false)));
        m.put("pad_collect", strip(pad(GOLD, "coin", 8, true)));
        m.put("pad_rebirth", strip(pad(PURPLE, "rebirth", 6, false)));
        m.put("pad_research", strip(pad(0x2AA8C0, "flask", 6, false)));
        m.put("helipad", helipad(false));
        m.put("helipad_h", helipad(true));
        m.put("skylight", skylight());
        m.put("beam", beam());
        m.put("generator", strip(generator()));
        m.put("tank", tank(false));
        m.put("tank_top", tank(true));
        m.put("carpet", carpet());
        m.put("vault_wall", vaultWall());
        m.put("glass_door", glassDoor());
        m.put("logo", logo());
        m.put("curb", curb());
        m.put("dark_tile", darkTile());
        m.put("plaza", plaza());
        m.put("cobble", cobble());
        // the models' animated faces, then every model's own picture
        m.put("core", strip(core()));
        for (int k = 0; k < 4; k += 3) m.put("upg_emit_" + k, strip(upgEmit(k)));
        List<BufferedImage> face = new ArrayList<>();
        for (int f = 0; f < 3; f++) face.add(robotFace(f));
        m.put("robot_face", strip(face));
        for (int c = 0; c < PLOT_RGB.length; c++) m.put("neon_c" + c, strip(neon(mix(PLOT_RGB[c], 0xFFFFFF, 0.15))));
        m.put("meteor", strip(meteor()));
        List<BufferedImage> lights = new ArrayList<>();
        for (int f = 0; f < 2; f++) {
            BufferedImage li = img(16, 16);
            rect(li, 0, 0, 8, 16, f == 0 ? 0xFF3030 : 0x6A1010);
            rect(li, 8, 0, 8, 16, f == 0 ? 0x10206A : 0x3060FF);
            rect(li, f == 0 ? 2 : 10, 4, 4, 8, f == 0 ? 0xFFB0B0 : 0xB0C8FF);
            lights.add(li);
        }
        m.put("police_light", strip(lights));
        FactoryModels.all().forEach((id, b) -> m.put("m_" + id, b.texture()));
        return m;
    }

    /** Animated textures: name -> .mcmeta. */
    public static Map<String, String> animations() {
        Map<String, String> m = new LinkedHashMap<>();
        m.put("control", "{\"animation\":{\"frametime\":8}}");
        m.put("server", "{\"animation\":{\"frametime\":6}}");
        String flicker = "{\"animation\":{\"frametime\":3,\"frames\":[0,0,0,0,0,0,0,0,0,0,1,0,0,0,0,0,0,0,1,0,0,0,0,0,0,0,0,0,0,0,0,0]}}";
        m.put("neon_red", flicker);
        m.put("neon_cyan", flicker);
        for (int c = 0; c < PLOT_RGB.length; c++) m.put("neon_c" + c, flicker);
        m.put("conveyor", "{\"animation\":{\"frametime\":1}}");
        m.put("pad_buy", "{\"animation\":{\"frametime\":3,\"interpolate\":true}}");
        m.put("pad_collect", "{\"animation\":{\"frametime\":3,\"frames\":[0,1,2,3,4,5,6,7,7,7,7,7,7,7,7,7,7,7,7,7]}}");
        m.put("pad_rebirth", "{\"animation\":{\"frametime\":3,\"interpolate\":true}}");
        m.put("pad_research", "{\"animation\":{\"frametime\":3,\"interpolate\":true}}");
        m.put("generator", "{\"animation\":{\"frametime\":5}}");
        m.put("core", "{\"animation\":{\"frametime\":3,\"interpolate\":true}}");
        for (int k = 0; k < 4; k += 3) m.put("upg_emit_" + k, "{\"animation\":{\"frametime\":2,\"interpolate\":true}}");
        m.put("robot_face", "{\"animation\":{\"frametime\":10,\"frames\":[0,0,0,0,0,0,0,0,1,0,0,0,0,2,2,2,0,0,0,1]}}");
        m.put("meteor", "{\"animation\":{\"frametime\":4,\"interpolate\":true}}");
        m.put("police_light", "{\"animation\":{\"frametime\":5}}");
        return m;
    }

    // ---------------------------------------------------------------- 3D models

    /** id -> item model json (assets/rlgmng/models/item/factory/); the models themselves are in {@link FactoryModels}. */
    public static Map<String, String> itemModels() {
        Map<String, String> m = new LinkedHashMap<>();
        FactoryModels.all().forEach((id, b) -> m.put(id, b.json()));
        return m;
    }

    // ---------------------------------------------------------------- flat icons (menus, hotbar, pads)

    /** The icons' 10 x 10 drawings: # = white, + = the accent. */
    private static final Map<String, String> GLYPHS = new LinkedHashMap<>();

    static {
        GLYPHS.put("hammer", "..######..|.########.|.########.|.###++###.|....++....|....++....|....++....|....++....|....++....|....++....");
        GLYPHS.put("bolt", ".....####.|....####..|...####...|..####....|.########.|.#######..|....###...|...###....|..###.....|..#.......");
        GLYPHS.put("flask", "...####...|....##....|....##....|...#..#...|...#..#...|..#....#..|..#++++#..|.#++++++#.|.#++++++#.|..######..");
        GLYPHS.put("rebirth", "...####...|..######.#|.##....###|.##...####|##........|........##|####...##.|###....##.|#.######..|...####...");
        GLYPHS.put("dollar", "....##....|..######..|.##.##.##.|.##.##....|..######..|....##.##.|.##.##.##.|..######..|....##....|..........");
        GLYPHS.put("coin", "...####...|..#++++#..|.#++##++#.|#++#++++#.|#++#++++##|#++#++++##|#++#++++#.|.#++##++#.|..#++++#..|...####...");
        GLYPHS.put("lock", "...####...|..##..##..|..##..##..|..##..##..|.########.|.###++###.|.###++###.|.####+###.|.########.|..........");
        GLYPHS.put("trophy", ".########.|##++++++##|#.++++++.#|#.++++++.#|.#++++++#.|...++++...|....##....|....##....|...####...|..######..");
        GLYPHS.put("heart", "..........|.###..###.|##+######+|#+########|##########|.########.|..######..|...####...|....##....|..........");
        GLYPHS.put("brush", "........##|.......###|......###.|.....###..|....###...|..+++#....|.+++++....|.+++++....|++++++....|++++......");
        GLYPHS.put("gate", ".########.|##......##|#..#..#..#|#..#..#..#|##########|#..#..#..#|#..#..#..#|##########|#..#..#..#|#..#..#..#");
        GLYPHS.put("gateopen", ".########.|##......##|##......##|#++....++#|#.++..++.#|#..+..+..#|#..+..+..#|#..+..+..#|#..+..+..#|#..+..+..#");
        GLYPHS.put("turbo", "....+.....|...++..+..|..+++.++..|..+##+++..|.++####++.|.+#####++.|.+######+.|.+##++##+.|..+#++#+..|...++++...");
        GLYPHS.put("list", "...####...|.########.|.#......#.|.#+.####.#|.#......#.|.#+.####.#|.#......#.|.#+.##..#.|.#......#.|.########.");
        GLYPHS.put("book", "..........|####..####|#..#..#..#|#++#..#++#|#..#..#..#|#++#..#++#|#..#..#..#|####..####|...####...|..........");
        GLYPHS.put("medal", "...####...|..######..|.###++###.|.##++++##.|.##++++##.|.###++###.|..######..|...####...|..++..++..|..++..++..");
        GLYPHS.put("bars", ".......++.|.......++.|.......++.|....##.++.|....##.++.|....##.++.|.++.##.++.|.++.##.++.|.++.##.++.|##########");
        GLYPHS.put("swords", "##......##|###....###|.###..###.|..######..|...####...|...####...|.#######+.|++##..##++|.++....++.|++.+..+.++");
        GLYPHS.put("people", "..........|....##....|...####...|.+.####.+.|+++.##.+++|+++....+++|.+.####.+.|++######++|++######++|++######++");
        GLYPHS.put("target", "...####...|.##.##.##.|.#..##..#.|#...##...#|####++####|####++####|#...##...#|.#..##..#.|.##.##.##.|...####...");
        GLYPHS.put("eye", "..........|...####...|.########.|##..++..##|#..++++..#|#..++++..#|##..++..##|.########.|...####...|..........");
        GLYPHS.put("house", "....##....|...####...|..######..|.########.|##########|.########.|.##....##.|.##.++.##.|.##.++.##.|.##.++.##.");
        GLYPHS.put("city", "...####...|...#++#...|...####...|####++####|#+######+#|####++####|#+######+#|####++####|#+##..##+#|####..####");
        GLYPHS.put("help", "..######..|.##....##.|.##....##.|......###.|.....##...|....##....|....##....|..........|....##....|....##....");
        GLYPHS.put("value", "....##....|...####...|..######..|.########.|....##....|....##....|..........|..++++++..|.++++++++.|..++++++..");
        GLYPHS.put("speed", "##...##...|.##...##..|..##...##.|...##...##|....##...#|...##...##|..##...##.|.##...##..|##...##...|..........");
        GLYPHS.put("crit", "....##....|.#..##..#.|..######..|..######..|####++####|####++####|..######..|..######..|.#..##..#.|....##....");
        GLYPHS.put("moon", "...####...|..###.....|.###....+.|.###...+++|.###....+.|.###......|.####...#.|..#######.|...#####..|..........");
        GLYPHS.put("clover", "..##..##..|.####.###.|.########.|..######..|.####.###.|####.#####|.###+.###.|..#.+..#..|.....+....|......+...");
        GLYPHS.put("robot", "....++....|....##....|.########.|.#......#.|.#.+..+.#.|.#.+..+.#.|.#......#.|.########.|...#..#...|.########.");
        GLYPHS.put("chart", "#.......++|#......+++|#.....++.+|#.#..++...|#.##++....|#.+++.....|#++..##...|#.##.##.##|#.##.##.##|##########");
        GLYPHS.put("flag", ".#........|.#+++++...|.#++++++++|.#++++++++|.#++++++..|.#...+++..|.#........|.#........|.#........|###.......");
        GLYPHS.put("golden", "....++....|....++....|...++++...|++++++++++|.++++++++.|..++++++..|..++++++..|.++++++++.|.+++..+++.|.+......+.");
        GLYPHS.put("gauge", "...####...|..#....#..|.#......#.|#......+.#|#.....+..#|#....+...#|#...++...#|#...++...#|.#......#.|.########.");
        GLYPHS.put("dice", ".########.|#........#|#.++..++.#|#.++..++.#|#........#|#...++...#|#...++...#|#.++..++.#|#.++..++.#|.########.");
        GLYPHS.put("truck", "..........|.######...|.######...|.######.##|.######.##|.######+##|.#########|.#########|..oo...oo.|..oo...oo.");
    }

    /** A 32 x 32 tile with round corners in a colour, the drawing twice as big on it with a shadow. */
    private static BufferedImage icon(int bg, String glyph, int accent) {
        BufferedImage im = img(32, 32);
        for (int x = 1; x < 31; x++) for (int y = 1; y < 31; y++) {
            int cx = Math.min(x - 1, 30 - x), cy = Math.min(y - 1, 30 - y);
            if (cx + cy < 3) continue;
            boolean edge = cx == 0 || cy == 0 || cx + cy == 3;
            double g = 1.18 - 0.42 * (y / 31.0) + ((x + y) % 32 < 5 ? 0.05 : 0);
            px(im, x, y, edge ? scale(bg, y < 16 && (cy == 0 || cx + cy == 3) ? 1.5 : 0.5) : cx == 1 || cy == 1 ? scale(bg, y < 16 ? 1.3 : 0.62) : scale(bg, g));
        }
        String[] rows = GLYPHS.get(glyph).split("\\|");
        for (int pass = 0; pass < 2; pass++) for (int y = 0; y < 10; y++) for (int x = 0; x < 10; x++) {
            char c = rows[y].charAt(x);
            if (c == '.') continue;
            if (pass == 0) rect(im, 6 + x * 2 + 1, 6 + y * 2 + 1, 2, 2, scale(bg, 0.32));
            else {
                int ink = scale(c == '#' ? 0xFFFFFF : c == 'o' ? 0x1C1E23 : accent, 1.0 - y * 0.018);
                rect(im, 6 + x * 2, 6 + y * 2, 2, 2, ink);
                if (y == 0 || rows[y - 1].charAt(x) == '.') rect(im, 6 + x * 2, 6 + y * 2, 2, 1, mix(ink, 0xFFFFFF, 0.6));
            }
        }
        return im;
    }

    private static BufferedImage tablet() {
        BufferedImage im = img(32, 32);
        rect(im, 5, 1, 22, 30, 0x17181C);
        outline(im, 5, 1, 22, 30, 0x767D87);
        rect(im, 6, 2, 20, 1, 0xB8BEC6);
        rect(im, 5, 1, 1, 1, 0x3A3D44);
        for (int y = 4; y < 26; y++) rect(im, 7, y, 18, 1, mix(0x3A1014, 0x14080A, y / 26.0));
        rect(im, 7, 4, 18, 4, RED);
        text(im, "RL", 9, 4, 0xFFFFFF);
        int[] c = {GREEN, GOLD, CYAN, PURPLE, 0xF07A20, 0x3D8BE0};
        for (int k = 0; k < 6; k++) {
            int x = 8 + k % 3 * 6, y = 10 + k / 3 * 6;
            rect(im, x, y, 4, 4, c[k]);
            rect(im, x, y, 4, 1, mix(c[k], 0xFFFFFF, 0.5));
        }
        for (int k = 0; k < 8; k++) rect(im, 8 + k * 2, 25 - (k * 5 % 4) - 1, 1, k * 5 % 4 + 1, 0x3BE36A);
        rect(im, 14, 28, 4, 1, 0xB8BEC6);
        return im;
    }

    /** id -> icon (rlgmng:item/factory/<id>). */
    public static Map<String, BufferedImage> icons() {
        Map<String, BufferedImage> m = new LinkedHashMap<>();
        m.put("rf_ic_tablet", tablet());
        m.put("rf_ic_build", icon(0x9A6E36, "hammer", 0xF0C070));
        m.put("rf_ic_power", icon(0xD99A1A, "bolt", 0xFFFFFF));
        m.put("rf_ic_research", icon(0x1F93AC, "flask", 0x8CF5FF));
        m.put("rf_ic_rebirth", icon(PURPLE, "rebirth", 0xFFFFFF));
        m.put("rf_ic_cash", icon(0x2B9C44, "dollar", 0xFFFFFF));
        m.put("rf_ic_coin", icon(0xB87E16, "coin", 0xFFD862));
        m.put("rf_ic_lock", icon(0x5C6169, "lock", 0x3A3E44));
        m.put("rf_ic_top", icon(0xB57A12, "trophy", 0xFFDC5E));
        m.put("rf_ic_heart", icon(0xC4243A, "heart", 0xFFB4BE));
        m.put("rf_ic_custom", icon(0xC2489A, "brush", 0xFFD862));
        m.put("rf_ic_gate", icon(0xA8262C, "gate", 0xFFFFFF));
        m.put("rf_ic_gate_open", icon(0x2B9C44, "gateopen", 0xBFFFC9));
        m.put("rf_ic_turbo", icon(0xA3180F, "turbo", 0xFFA030));
        m.put("rf_ic_quests", icon(0x3A6FC4, "list", 0x6BFF8E));
        m.put("rf_ic_story", icon(0x7A4A2A, "book", 0xF0C070));
        m.put("rf_ic_ach", icon(0x4B52C0, "medal", 0xFFD862));
        m.put("rf_ic_stats", icon(0x2E7F86, "bars", 0x8CF5FF));
        m.put("rf_ic_armory", icon(0x5A3038, "swords", 0xE8A23A));
        m.put("rf_ic_gang", icon(0x3E4A66, "people", 0xFF6A6A));
        m.put("rf_ic_wanted", icon(0x9C2A18, "target", 0xFFD862));
        m.put("rf_ic_visit", icon(0x2C8F6C, "eye", 0x123C30));
        m.put("rf_ic_home", icon(0x2F72B8, "house", 0xFFD862));
        m.put("rf_ic_plaza", icon(0x67707E, "city", 0xFFD862));
        m.put("rf_ic_help", icon(0x2A84D8, "help", 0xFFFFFF));
        m.put("rf_ic_r_value", icon(0x2B9C44, "value", 0xFFD862));
        m.put("rf_ic_r_speed", icon(0xD06A18, "speed", 0xFFFFFF));
        m.put("rf_ic_r_crit", icon(0xC02A2A, "crit", 0xFFD862));
        m.put("rf_ic_r_offline", icon(0x34408C, "moon", 0xFFE68A));
        m.put("rf_ic_r_luck", icon(0x2C8A3C, "clover", 0xC8FF8A));
        m.put("rf_ic_r_robots", icon(0x5A6470, "robot", 0x5CF0FF));
        m.put("rf_ic_p_investor", icon(0x1F7A5A, "chart", 0x7CFFB0));
        m.put("rf_ic_p_head_start", icon(0x2F72B8, "flag", 0xFF5A5A));
        m.put("rf_ic_p_golden", icon(0xB87E16, "golden", 0xFFE27A));
        m.put("rf_ic_p_overclock", icon(0xB03A1A, "gauge", 0xFFD862));
        m.put("rf_ic_p_lucky", icon(0x8A3AB8, "dice", 0xFFD862));
        m.put("rf_ic_p_auto_truck", icon(0x4A5A74, "truck", 0xFF6A6A));
        return m;
    }
}
