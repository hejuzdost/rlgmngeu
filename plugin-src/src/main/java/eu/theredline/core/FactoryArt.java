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
            new Block("rf_bsign_15", "sign_back", "metal_top", "metal_bottom", "bsign_15", "sign_back"));

    private static Block b(String id, String all) {
        return new Block(id, all, all, all, null, null);
    }

    /** Blocks that shine in the dark (neon, lamps, lit windows, signs, pads, screens): full brightness at night. */
    static final java.util.Set<String> GLOW = new java.util.HashSet<>(List.of("rf_neon_red", "rf_neon_cyan", "rf_lamp", "rf_window_lit",
            "rf_sign_1", "rf_sign_2", "rf_sign_3", "rf_sign_4", "rf_signn_1", "rf_signn_2", "rf_signn_3", "rf_signn_4", "rf_pad_buy", "rf_pad_collect",
            "rf_pad_rebirth", "rf_pad_research", "rf_control", "rf_server", "rf_generator", "rf_logo", "rf_pad_locked"));

    static {
        for (int c = 0; c < 8; c++) GLOW.add("rf_neon_c" + c);
        for (int i = 0; i < 16; i++) GLOW.add("rf_bsign_" + i);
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

    private static void px(BufferedImage im, int x, int y, int rgb) {
        if (x >= 0 && y >= 0 && x < im.getWidth() && y < im.getHeight()) im.setRGB(x, y, argb(rgb));
    }

    private static int get(BufferedImage im, int x, int y) {
        return im.getRGB(x, y) & 0xFFFFFF;
    }

    private static void rect(BufferedImage im, int x, int y, int w, int h, int rgb) {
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

    private static void outline(BufferedImage im, int x, int y, int w, int h, int rgb) {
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
        BufferedImage im = solid(0x9E2328, 0.04, 2);
        Random r = new Random(5);
        for (int k = 0; k < 18; k++) px(im, r.nextInt(16), r.nextInt(16), r.nextBoolean() ? 0xC23A3F : 0x6E161A);
        for (int i = 0; i < 16; i++) px(im, i, (i + 4) % 16, scale(get(im, i, (i + 4) % 16), 1.15));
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

    /** The REDLINE / FACTORY sign, 64 x 16, cut into four blocks. */
    private static BufferedImage signWide() {
        BufferedImage im = img(64, 16);
        rect(im, 0, 0, 64, 16, 0x141416);
        rect(im, 0, 0, 64, 1, RED);
        rect(im, 0, 15, 64, 1, RED);
        Graphics2D g = im.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_OFF);
        g.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 10));
        FontMetrics fm = g.getFontMetrics();
        String s = "REDLINE";
        int x = (64 - fm.stringWidth(s)) / 2;
        g.setColor(new java.awt.Color(RED_DARK));
        g.drawString(s, x + 1, 10);
        g.setColor(new java.awt.Color(0xFF4A4A));
        g.drawString(s, x, 9);
        g.dispose();
        text(im, "FACTORY", (64 - textWidth("FACTORY")) / 2, 10, 0xCFCFD4);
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
        BufferedImage im = img(16, 16);
        for (int x = 0; x < 16; x++) for (int y = 0; y < 16; y++) im.setRGB(x, y, wide.getRGB(i * 16 + x, y));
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
                double d = Math.min(Math.min(x, 15 - x), Math.min(y, 15 - y)) / 7.0;
                px(im, x, y, scale(mix(c, 0xFFFFFF, Math.max(0, d - 0.35) * 0.9), f == 0 ? 1 : 0.72));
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
        String[] g = switch (s) {
            case "$" -> new String[]{"...##...", "..####..", ".##.#...", "..###...", "...###..", "...#.##.", "..####..", "...##..."};
            case "coin" -> new String[]{"..####..", ".#....#.", "#..##..#", "#.#..#.#", "#.#..#.#", "#..##..#", ".#....#.", "..####.."};
            case "lock" -> new String[]{"..####..", ".#....#.", ".#....#.", "########", "###..###", "###..###", "########", "........"};
            case "rebirth" -> new String[]{"..####..", ".#....##", "#....###", "#.......", "#......#", "###....#", "##....#.", "..####.."};
            case "flask" -> new String[]{"..####..", "...##...", "...##...", "..#..#..", ".#....#.", "#.####.#", "########", ".######."};
            case "H" -> new String[]{"#......#", "#......#", "#......#", "########", "########", "#......#", "#......#", "#......#"};
            case "bolt" -> new String[]{"....###.", "...###..", "..###...", ".######.", "...###..", "..###...", ".##.....", "#......."};
            default -> new String[0];
        };
        for (int y = 0; y < g.length; y++) for (int x = 0; x < 8; x++) if (g[y].charAt(x) == '#') {
            px(im, 4 + x + 1, 4 + y + 1, shadow);
            px(im, 4 + x, 4 + y, c);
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

    private static BufferedImage plaza() {
        BufferedImage im = img(16, 16);
        for (int x = 0; x < 16; x++) for (int y = 0; y < 16; y++) {
            boolean dark = ((x / 4) + (y / 4)) % 2 == 0;
            px(im, x, y, dark ? 0x7E8288 : 0xC4C7CC);
        }
        noise(im, 0.05, 33);
        for (int i = 0; i < 16; i += 4) for (int j = 0; j < 16; j++) {
            px(im, i, j, scale(get(im, i, j), 0.85));
            px(im, j, i, scale(get(im, j, i), 0.85));
        }
        return im;
    }

    // ---------------------------------------------------------------- model textures

    private static BufferedImage dropperBody(int tier) {
        int c = TIER[tier];
        BufferedImage im = solid(c, 0.05, 40 + tier);
        bevel(im);
        rect(im, 0, 5, 16, 5, 0xE9EBEE);
        rect(im, 0, 5, 16, 1, 0xFFFFFF);
        rect(im, 0, 9, 16, 1, 0xA8ADB4);
        String num = new String[]{"I", "II", "III", "IV", "V", "VI", "VII", "VIII", "IX", "X"}[tier];
        text(im, num, (16 - textWidth(num)) / 2, 5, 0x1E1E22);
        rivet(im, 1, 1);
        rivet(im, 13, 1);
        rivet(im, 1, 12);
        rivet(im, 13, 12);
        stripes(im, 0, 13, 16, 3, YELLOW, 0x1E1E22, 2);
        return im;
    }

    private static BufferedImage dropperTop(int tier) {
        BufferedImage im = metal(scale(TIER[tier], 0.8), 50 + tier);
        outline(im, 4, 4, 8, 8, 0x2A2D32);
        rect(im, 5, 5, 6, 6, scale(TIER[tier], 0.55));
        return im;
    }

    private static BufferedImage tierLamp(int tier) {
        BufferedImage im = solid(mix(TIER[tier], 0xFFFFFF, 0.35), 0.03, 60 + tier);
        rect(im, 5, 5, 6, 6, mix(TIER[tier], 0xFFFFFF, 0.7));
        return im;
    }

    private static BufferedImage scrap() {
        BufferedImage im = solid(0x777C83, 0.18, 70);
        Random r = new Random(71);
        for (int k = 0; k < 14; k++) px(im, r.nextInt(16), r.nextInt(16), r.nextBoolean() ? 0x8A4A24 : 0x5A5E64);
        return im;
    }

    private static BufferedImage rust() {
        BufferedImage im = solid(0x8A4A24, 0.2, 72);
        return im;
    }

    private static BufferedImage thread() {
        BufferedImage im = img(16, 16);
        for (int y = 0; y < 16; y++) for (int x = 0; x < 16; x++) px(im, x, y, (y + x / 4) % 3 == 0 ? 0x6E747C : 0xB8BEC6);
        return im;
    }

    private static BufferedImage gear() {
        BufferedImage im = solid(0x9AA0A8, 0.05, 73);
        for (int x = 0; x < 16; x++) for (int y = 0; y < 16; y++) if (Math.hypot(x - 7.5, y - 7.5) < 2.5) px(im, x, y, 0x3A3E44);
        bevel(im);
        return im;
    }

    private static BufferedImage coil() {
        BufferedImage im = img(16, 16);
        for (int y = 0; y < 16; y++) for (int x = 0; x < 16; x++) px(im, x, y, scale(0xC8743A, y % 2 == 0 ? 1.2 : 0.85));
        noise(im, 0.05, 74);
        return im;
    }

    private static BufferedImage pcb() {
        BufferedImage im = solid(0x1F7A3A, 0.04, 75);
        for (int k = 0; k < 6; k++) rect(im, 1 + k * 2, 2 + (k * 5) % 9, 1, 6, 0xD9B44A);
        for (int k = 0; k < 4; k++) rect(im, 2, 3 + k * 3, 10, 1, 0x2E9A4E);
        outline(im, 0, 0, 16, 16, 0x145226);
        return im;
    }

    private static BufferedImage chip() {
        BufferedImage im = solid(0x1C1D21, 0.04, 76);
        for (int x = 1; x < 16; x += 3) {
            px(im, x, 0, STEEL_LIGHT);
            px(im, x, 15, STEEL_LIGHT);
        }
        px(im, 3, 3, 0x6E747C);
        return im;
    }

    private static BufferedImage battery() {
        BufferedImage im = solid(0x22242A, 0.04, 77);
        rect(im, 0, 0, 16, 5, RED);
        rect(im, 0, 5, 16, 1, 0xFFFFFF);
        text(im, "+", 6, 8, YELLOW);
        for (int x = 0; x < 16; x++) px(im, x, 0, 0xF04A4F);
        return im;
    }

    private static BufferedImage engine() {
        BufferedImage im = metal(0x505660, 78);
        for (int y = 3; y < 14; y += 3) rect(im, 2, y, 12, 1, 0x30343A);
        rect(im, 6, 6, 4, 4, RED);
        return im;
    }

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

    private static BufferedImage upgFrame(int k) {
        BufferedImage im = solid(0x3A3E46, 0.05, 80 + k);
        rect(im, 0, 0, 4, 16, UPG[k]);
        rect(im, 12, 0, 4, 16, UPG[k]);
        stripes(im, 4, 0, 8, 3, YELLOW, 0x1E1E22, 2);
        bevel(im);
        return im;
    }

    private static BufferedImage upgSign(int k) {
        BufferedImage im = solid(0x18181C, 0.03, 85 + k);
        String s = new String[]{"+25%", "+50%", "+75%", "X2"}[k];
        rect(im, 0, 0, 16, 2, UPG[k]);
        rect(im, 0, 14, 16, 2, UPG[k]);
        text(im, s, (16 - textWidth(s)) / 2, 6, mix(UPG[k], 0xFFFFFF, 0.5));
        return im;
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

    private static BufferedImage collectorFront() {
        BufferedImage im = metal(0x2E3138, 90);
        rect(im, 2, 2, 12, 8, 0x141416);
        text(im, "RL", 5, 4, RED);
        rect(im, 2, 10, 12, 1, RED);
        stripes(im, 0, 12, 16, 4, YELLOW, 0x1E1E22, 2);
        return im;
    }

    private static BufferedImage intake() {
        BufferedImage im = metal(0x2E3138, 91);
        rect(im, 3, 3, 10, 10, 0x0A0A0C);
        outline(im, 2, 2, 12, 12, YELLOW);
        for (int y = 4; y < 12; y += 2) rect(im, 4, y, 8, 1, 0x1E1E22);
        return im;
    }

    private static BufferedImage vaultDoor() {
        BufferedImage im = metal(0x5B616A, 92);
        for (int x = 0; x < 16; x++) for (int y = 0; y < 16; y++) {
            double d = Math.hypot(x - 7.5, y - 7.5);
            if (d < 5.5) px(im, x, y, d < 2 ? 0x2A2D32 : d < 3 ? GOLD : 0x8C9299);
        }
        for (int i = 0; i < 8; i++) {
            double a = i * Math.PI / 4;
            px(im, 7 + (int) Math.round(Math.cos(a) * 4.5), 7 + (int) Math.round(Math.sin(a) * 4.5), 0x3A3E44);
        }
        rect(im, 13, 6, 2, 4, STEEL_LIGHT);
        return im;
    }

    private static BufferedImage cash(boolean top) {
        BufferedImage im = img(16, 16);
        for (int y = 0; y < 16; y++) for (int x = 0; x < 16; x++) px(im, x, y, top ? 0x4E9A4E : (y % 2 == 0 ? 0xDDEBD6 : 0x6AAE62));
        if (top) {
            outline(im, 1, 1, 14, 14, 0x2E6E32);
            text(im, "$", 6, 5, 0xCDEBC4);
        }
        return im;
    }

    private static BufferedImage robotFace(int f) {
        BufferedImage im = solid(0x1A1C20, 0.03, 93);
        rect(im, 2, 3, 12, 8, 0x0E2A2E);
        int eye = f == 3 ? 1 : 3;
        rect(im, 4, 5 + (3 - eye) / 2, 3, eye, CYAN);
        rect(im, 9, 5 + (3 - eye) / 2, 3, eye, CYAN);
        rect(im, 5, 9, 6, 1, scale(CYAN, 0.7));
        return im;
    }

    private static BufferedImage robotBody(boolean chest) {
        return robotBody(chest, 0xE6E8EB, RED);
    }

    /** A robot's body in a colour, with a stripe and the chest plate. */
    private static BufferedImage robotBody(boolean chest, int base, int stripe) {
        BufferedImage im = solid(base, 0.04, 94);
        bevel(im);
        if (chest) {
            rect(im, 4, 3, 8, 6, 0x2E3138);
            text(im, "RL", 5, 4, stripe == RED ? RED : 0xF2F2F2);
            rect(im, 4, 11, 8, 2, stripe);
        } else {
            rect(im, 0, 7, 16, 2, stripe);
        }
        return im;
    }

    private static BufferedImage truckCab() {
        BufferedImage im = solid(RED, 0.04, 95);
        bevel(im);
        rect(im, 2, 2, 12, 6, 0x2E5A7A);
        px(im, 4, 3, 0x9FC8E6);
        px(im, 5, 3, 0x9FC8E6);
        return im;
    }

    private static BufferedImage truckFront() {
        BufferedImage im = solid(RED, 0.04, 96);
        rect(im, 1, 1, 14, 6, 0x2E5A7A);
        for (int i = 0; i < 4; i++) px(im, 3 + i, 5 - i, 0x9FC8E6);
        rect(im, 3, 9, 10, 4, 0x2A2D32);
        for (int x = 4; x < 12; x += 2) rect(im, x, 10, 1, 2, 0x8C9299);
        rect(im, 1, 9, 2, 2, 0xFFF2B0);
        rect(im, 13, 9, 2, 2, 0xFFF2B0);
        return im;
    }

    private static BufferedImage truckBox(boolean logo) {
        BufferedImage im = solid(0xEDEEF0, 0.03, 97);
        rect(im, 0, 11, 16, 3, RED);
        rect(im, 0, 14, 16, 1, RED_DARK);
        if (logo) {
            rect(im, 3, 2, 10, 7, 0x141416);
            text(im, "RL", 5, 3, RED);
        }
        return im;
    }

    private static BufferedImage car(int c) {
        BufferedImage im = solid(c, 0.04, c);
        bevel(im);
        rect(im, 0, 12, 16, 1, scale(c, 0.6));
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

    private static BufferedImage heart() {
        BufferedImage im = solid(0xE0303C, 0.04, 99);
        for (int i = 2; i < 6; i++) px(im, i, 3, 0xFF8A94);
        return im;
    }

    private static BufferedImage heliBody() {
        BufferedImage im = solid(0xEDEEF0, 0.03, 100);
        rect(im, 0, 9, 16, 3, RED);
        text(im, "RL", 5, 2, RED_DARK);
        return im;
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
        m.put("gold", solid(0xE8B73A, 0.05, 114));
        BufferedImage rocket = img(16, 16);
        for (int x = 0; x < 16; x++) for (int y = 0; y < 16; y++) px(rocket, x, y, scale(0xEDEEF0, x < 4 ? 0.8 : x > 12 ? 0.85 : 1.0));
        rect(rocket, 0, 6, 16, 2, RED);
        text(rocket, "RL", 5, 9, RED);
        m.put("rocket", rocket);
        m.put("metal_top", metal(0x5D636B, 34));
        m.put("metal_bottom", metal(0x40454C, 35));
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
        m.put("sign_back", metal(0x26282D, 36));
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
        // models
        for (int t = 0; t < 10; t++) {
            m.put("dr_body_" + t, dropperBody(t));
            m.put("dr_top_" + t, dropperTop(t));
            m.put("lamp_" + t, tierLamp(t));
        }
        m.put("dr_metal", metal(0x8C9299, 41));
        m.put("dr_dark", solid(0x22242A, 0.05, 42));
        m.put("scrap", scrap());
        m.put("rust", rust());
        m.put("steel", metal(0xB0B6BE, 43));
        m.put("thread", thread());
        m.put("gear", gear());
        m.put("coil", coil());
        m.put("pcb", pcb());
        m.put("chip", chip());
        m.put("battery", battery());
        m.put("engine", engine());
        m.put("arm_red", solid(RED, 0.05, 44));
        m.put("arm_dark", solid(0x2E3138, 0.05, 45));
        m.put("drone", metal(0x2E3138, 46));
        m.put("rotor", solid(0x9AA0A8, 0.05, 47));
        m.put("lens", solid(0x0E0E10, 0.02, 48));
        m.put("core", strip(core()));
        for (int k = 0; k < 4; k++) {
            m.put("upg_frame_" + k, upgFrame(k));
            m.put("upg_sign_" + k, upgSign(k));
            m.put("upg_emit_" + k, strip(upgEmit(k)));
        }
        m.put("col_side", metal(0x3A3E46, 49));
        m.put("col_front", collectorFront());
        m.put("col_intake", intake());
        m.put("vault_side", vaultWall());
        m.put("vault_door", vaultDoor());
        m.put("cash", cash(false));
        m.put("cash_top", cash(true));
        m.put("robot_body", robotBody(false));
        m.put("robot_chest", robotBody(true));
        for (int c = 0; c < PLOT_RGB.length; c++) {
            m.put("robot_body_c" + c, robotBody(false, PLOT_RGB[c], scale(PLOT_RGB[c], 0.55)));
            m.put("robot_chest_c" + c, robotBody(true, PLOT_RGB[c], scale(PLOT_RGB[c], 0.55)));
            m.put("neon_c" + c, strip(neon(mix(PLOT_RGB[c], 0xFFFFFF, 0.15))));
        }
        m.put("robot_head", solid(0xE6E8EB, 0.04, 101));
        List<BufferedImage> face = new ArrayList<>();
        for (int f = 0; f < 4; f++) face.add(robotFace(f));
        m.put("robot_face", strip(face));
        m.put("robot_dark", solid(0x2A2D32, 0.05, 102));
        m.put("lamp_red", solid(0xFF4040, 0.03, 103));
        m.put("truck_cab", truckCab());
        m.put("truck_front", truckFront());
        m.put("truck_box", truckBox(false));
        m.put("truck_logo", truckBox(true));
        m.put("tire", solid(0x141416, 0.08, 104));
        m.put("car_red", car(0xC8262B));
        m.put("car_blue", car(0x2E5FB8));
        m.put("car_white", car(0xE6E8EB));
        m.put("car_glass", solid(0x2E4A60, 0.05, 105));
        m.put("meteor", strip(meteor()));
        m.put("heart", heart());
        m.put("heli", heliBody());
        m.put("turbine", metal(0x7A8089, 106));
        m.put("gun_metal", metal(0x3A3D44, 107));
        BufferedImage canvas = solid(0x7A5232, 0.08, 121);
        for (int y = 0; y < 16; y += 4) rect(canvas, 0, y, 16, 1, 0x6A4528);
        m.put("bag_canvas", canvas);
        BufferedImage pocket = solid(0x7A5232, 0.08, 122);
        rect(pocket, 2, 3, 12, 11, 0x8E6440);
        rect(pocket, 2, 3, 12, 1, 0x5A3B22);
        text(pocket, "S", 7, 6, 0xF2C230);
        rect(pocket, 8, 5, 1, 7, 0xF2C230);
        m.put("bag_pocket", pocket);
        BufferedImage strap = solid(0x4A3020, 0.06, 123);
        rect(strap, 0, 7, 16, 2, 0xB8BEC6);
        m.put("bag_strap", strap);
        BufferedImage ps = solid(0x22252B, 0.03, 120);
        rect(ps, 2, 2, 12, 6, 0x0E3B2A);
        rect(ps, 3, 3, 10, 1, 0x35E07A);
        rect(ps, 3, 5, 6, 1, 0x35E07A);
        rect(ps, 2, 10, 3, 3, 0xE0262B);
        rect(ps, 6, 10, 3, 3, 0x2FB34A);
        rect(ps, 10, 10, 4, 3, 0xF2C230);
        m.put("panel_screen", ps);
        BufferedImage tface = solid(0x2A2D32, 0.04, 115);
        rect(tface, 6, 5, 4, 4, RED);
        rect(tface, 7, 6, 2, 2, 0xFF9090);
        stripes(tface, 0, 13, 16, 3, YELLOW, 0x1E1E22, 2);
        m.put("turret_face", tface);
        BufferedImage plate = metal(0x6E747C, 116);
        for (int y = 3; y < 16; y += 5) rect(plate, 0, y, 16, 1, 0x4A4F57);
        m.put("armor_plate", plate);
        BufferedImage af = metal(0x5A6068, 117);
        rect(af, 2, 2, 12, 3, 0x1A1C20);
        rect(af, 3, 9, 10, 4, 0x2A2D32);
        m.put("armor_front", af);
        BufferedImage al = metal(0x6E747C, 118);
        rect(al, 3, 3, 10, 7, 0x141416);
        text(al, "RL", 5, 4, RED);
        m.put("armor_logo", al);
        BufferedImage pb = solid(0xEDEEF0, 0.03, 119);
        rect(pb, 0, 7, 16, 3, 0x2E5FB8);
        m.put("police_body", pb);
        List<BufferedImage> lights = new ArrayList<>();
        for (int fr = 0; fr < 2; fr++) {
            BufferedImage li = img(16, 16);
            rect(li, 0, 0, 8, 16, fr == 0 ? 0xFF3030 : 0x6A1010);
            rect(li, 8, 0, 8, 16, fr == 0 ? 0x10206A : 0x3060FF);
            lights.add(li);
        }
        m.put("police_light", strip(lights));
        BufferedImage fork = solid(YELLOW, 0.05, 111);
        bevel(fork);
        stripes(fork, 0, 13, 16, 3, YELLOW, 0x1E1E22, 2);
        m.put("forklift", fork);
        BufferedImage tireTop = solid(0x141416, 0.08, 112);
        for (int x = 0; x < 16; x++) for (int y = 0; y < 16; y++) if (Math.hypot(x - 7.5, y - 7.5) < 2.5) px(tireTop, x, y, 0x3A3D44);
        m.put("tire_top", tireTop);
        BufferedImage pumpFront = solid(RED, 0.04, 113);
        rect(pumpFront, 3, 2, 10, 5, 0x0E2A16);
        text(pumpFront, "88", 5, 2, 0x3BE36A);
        rect(pumpFront, 5, 10, 6, 3, 0x2A2D32);
        m.put("pump_front", pumpFront);
        BufferedImage rustCar = car(0x8A5A3A);
        Random rr = new Random(110);
        for (int k = 0; k < 20; k++) px(rustCar, rr.nextInt(16), rr.nextInt(16), rr.nextBoolean() ? 0x6E3A1E : 0xA87850);
        m.put("car_rust", rustCar);
        BufferedImage vanTex = car(0xEDEEF0);
        rect(vanTex, 0, 9, 16, 3, RED);
        m.put("car_van", vanTex);
        m.put("car_van_front", truckFront());
        BufferedImage sup = car(0xD81E28);
        rect(sup, 6, 0, 4, 16, 0x1A1B1F);
        m.put("car_super", sup);
        m.put("gun_dark", solid(0x1A1B1F, 0.06, 108));
        BufferedImage grip = solid(0x24262B, 0.05, 120);
        for (int y = 1; y < 16; y += 3) for (int x = (y / 3) % 2; x < 16; x += 2) px(grip, x, y, 0x15161A);
        m.put("gun_grip", grip);
        BufferedImage grille = solid(0x1A1B1F, 0.03, 121);
        for (int y = 2; y < 15; y += 3) rect(grille, 1, y, 14, 1, 0x5A6068);
        outline(grille, 0, 0, 16, 16, 0x8C9299);
        m.put("grille", grille);
        BufferedImage tail = solid(0xC81E1E, 0.04, 122);
        rect(tail, 2, 4, 12, 8, 0xFF5050);
        m.put("tail_light", tail);
        BufferedImage rim = solid(0x8C9299, 0.03, 123);
        for (int x = 0; x < 16; x++) for (int y = 0; y < 16; y++) {
            double r = Math.hypot(x - 7.5, y - 7.5);
            if (r > 7) px(rim, x, y, 0x141416);
            else if (r < 2) px(rim, x, y, 0x3A3D44);
            else if ((x + y) % 5 == 0 || Math.abs(x - y) % 5 == 0) px(rim, x, y, 0xC8CDD3);
        }
        m.put("rim", rim);
        BufferedImage lic = solid(0xF2F2EE, 0.02, 124);
        outline(lic, 0, 0, 16, 16, 0x1A1B1F);
        rect(lic, 1, 1, 2, 14, 0x2E5FB8);
        text(lic, "RL", 5, 5, 0x1A1B1F);
        m.put("car_plate", lic);
        m.put("chrome", metal(0xD8DCE2, 125));
        BufferedImage wire = img(16, 16);
        for (int x = 0; x < 16; x++) for (int y = 0; y < 16; y++) px(wire, x, y, (x + y) % 4 == 0 ? 0xD8DCE2 : 0x8C9299);
        m.put("wire", wire);
        BufferedImage trap = solid(0x4A4F57, 0.08, 109);
        stripes(trap, 0, 0, 16, 2, YELLOW, 0x1E1E22, 2);
        stripes(trap, 0, 14, 16, 2, YELLOW, 0x1E1E22, 2);
        m.put("trap", trap);
        BufferedImage arrow = img(16, 16);
        for (int x = 0; x < 16; x++) for (int y = 0; y < 16; y++) px(arrow, x, y, mix(0x9CFFB0, 0x2FB34A, y / 15.0));
        outline(arrow, 0, 0, 16, 16, 0x1E7A30);
        m.put("arrow", arrow);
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
        for (int k = 0; k < 4; k++) m.put("upg_emit_" + k, "{\"animation\":{\"frametime\":2,\"interpolate\":true}}");
        m.put("robot_face", "{\"animation\":{\"frametime\":10,\"frames\":[0,0,0,0,0,0,0,0,3,0,0,0,0,0,0,0,0,0,0,3]}}");
        m.put("meteor", "{\"animation\":{\"frametime\":4,\"interpolate\":true}}");
        m.put("police_light", "{\"animation\":{\"frametime\":5}}");
        return m;
    }

    // ---------------------------------------------------------------- 3D models

    private record Box(double x1, double y1, double z1, double x2, double y2, double z2, String tex, Map<String, String> faces) {}

    private static final class Model {
        final List<Box> boxes = new ArrayList<>();
        /** How it is held (guns); null = only the item display transform. */
        String display;

        Model box(double x1, double y1, double z1, double x2, double y2, double z2, String tex, String... faceTex) {
            Map<String, String> f = new LinkedHashMap<>();
            for (int i = 0; i < faceTex.length; i += 2) f.put(faceTex[i], faceTex[i + 1]);
            boxes.add(new Box(x1, y1, z1, x2, y2, z2, tex, f));
            return this;
        }

        String json() {
            Map<String, String> keys = new LinkedHashMap<>();
            for (Box b : boxes) {
                keys.putIfAbsent(b.tex, "t" + keys.size());
                for (String t : b.faces.values()) keys.putIfAbsent(t, "t" + keys.size());
            }
            StringBuilder sb = new StringBuilder("{\"textures\":{");
            keys.forEach((tex, k) -> sb.append('"').append(k).append("\":\"").append(t(tex)).append("\","));
            sb.append("\"particle\":\"").append(t(boxes.get(0).tex)).append("\"},\"elements\":[");
            for (int i = 0; i < boxes.size(); i++) {
                Box b = boxes.get(i);
                if (i > 0) sb.append(',');
                sb.append(String.format(Locale.ROOT, "{\"from\":[%.2f,%.2f,%.2f],\"to\":[%.2f,%.2f,%.2f],\"faces\":{", b.x1, b.y1, b.z1, b.x2, b.y2, b.z2));
                String[] names = {"north", "south", "east", "west", "up", "down"};
                for (int f = 0; f < names.length; f++) {
                    String tex = b.faces.getOrDefault(names[f], b.tex);
                    if (f > 0) sb.append(',');
                    sb.append('"').append(names[f]).append("\":{\"uv\":[0,0,16,16],\"texture\":\"#").append(keys.get(tex)).append("\"}");
                }
                sb.append("}}");
            }
            sb.append("],\"display\":").append(display != null ? display : "{\"fixed\":{\"rotation\":[0,0,0],\"translation\":[0,0,0],\"scale\":[1,1,1]}}").append('}');
            return sb.toString();
        }
    }

    /** A dropper: legs on the belt rails, a funnel and nozzle over the belt, the body, a cap with a lamp; more parts higher up. */
    private static Model dropper(int t) {
        String body = "dr_body_" + t, top = "dr_top_" + t, lamp = "lamp_" + t, metal = "dr_metal", dark = "dr_dark";
        Model m = new Model();
        for (double[] l : new double[][]{{0.5, 0.5}, {13.5, 0.5}, {0.5, 13.5}, {13.5, 13.5}}) m.box(l[0], 0, l[1], l[0] + 2, 12, l[1] + 2, metal);
        m.box(0.5, 10, 0.5, 15.5, 11, 15.5, dark);
        m.box(5, 6, 5, 11, 10, 11, metal);
        m.box(6.5, 3.5, 6.5, 9.5, 6, 9.5, dark);
        m.box(2, 11, 2, 14, 23, 14, body, "up", top);
        m.box(1.5, 22.5, 1.5, 14.5, 24, 14.5, metal);
        m.box(7, 24, 7, 9, 26, 9, lamp);
        if (t >= 3) {
            m.box(12.5, 14, 6, 15.5, 25, 9, "steel");
            m.box(12.5, 25, 6, 15.5, 26, 9, dark);
        }
        if (t >= 6) {
            m.box(2.5, 24, 2.5, 5.5, 28, 5.5, "coil");
            m.box(3.5, 28, 3.5, 4.5, 30, 4.5, lamp);
        }
        if (t >= 8) m.box(9.5, 24, 9.5, 13, 27.5, 13, lamp);
        if (t == 9) m.box(6, 26, 6, 10, 30, 10, "core");
        return m;
    }

    private static Model product(int t) {
        Model m = new Model();
        switch (t) {
            case 0 -> m.box(3, 0, 4, 12, 5, 11, "scrap").box(5, 5, 5, 10, 8, 9, "scrap").box(9, 1, 2, 13, 6, 6, "rust");
            case 1 -> m.box(4, 10, 4, 12, 14, 12, "steel").box(6.5, 0, 6.5, 9.5, 10, 9.5, "thread");
            case 2 -> m.box(3, 0, 3, 13, 4, 13, "gear").box(1, 0, 6, 15, 4, 10, "gear").box(6, 0, 1, 10, 4, 15, "gear");
            case 3 -> m.box(4, 1, 4, 12, 11, 12, "coil").box(3.5, 0, 3.5, 12.5, 1, 12.5, "dr_dark").box(3.5, 11, 3.5, 12.5, 12, 12.5, "dr_dark");
            case 4 -> m.box(1, 0, 2, 15, 1, 14, "pcb").box(3, 1, 4, 7, 2, 8, "chip").box(9, 1, 5, 13, 2.5, 9, "chip").box(5, 1, 10, 11, 1.6, 12, "chip");
            case 5 -> m.box(4, 0, 4, 12, 13, 12, "battery").box(6.5, 13, 6.5, 9.5, 15, 9.5, "steel");
            case 6 -> m.box(2, 0, 3, 14, 9, 13, "engine").box(3, 9, 4, 6, 12, 12, "steel").box(10, 9, 4, 13, 12, 12, "steel").box(14, 2, 6, 15.5, 6, 10, "dr_dark");
            case 7 -> m.box(4, 0, 4, 12, 3, 12, "arm_dark").box(6.5, 3, 6.5, 9.5, 11, 9.5, "arm_red").box(5.5, 11, 5.5, 10.5, 14, 10.5, "arm_dark")
                    .box(9, 12, 6.5, 15, 14.5, 9.5, "arm_red").box(14, 10.5, 6, 16, 13, 10, "steel");
            case 8 -> m.box(5, 4, 5, 11, 7, 11, "drone").box(1, 5, 7, 15, 6, 9, "dr_dark").box(7, 5, 1, 9, 6, 15, "dr_dark")
                    .box(0, 6, 0, 4, 6.5, 4, "rotor").box(12, 6, 0, 16, 6.5, 4, "rotor").box(0, 6, 12, 4, 6.5, 16, "rotor").box(12, 6, 12, 16, 6.5, 16, "rotor")
                    .box(7, 3, 10.5, 9, 4.5, 11.5, "lens");
            default -> m.box(2, 0, 2, 14, 2, 14, "dr_dark").box(4, 2, 4, 12, 10, 12, "core").box(2, 10, 2, 14, 12, 14, "dr_dark")
                    .box(2, 2, 2, 3.5, 10, 3.5, "steel").box(12.5, 2, 2, 14, 10, 3.5, "steel").box(2, 2, 12.5, 3.5, 10, 14, "steel").box(12.5, 2, 12.5, 14, 10, 14, "steel");
        }
        return m;
    }

    /** An upgrader: an arch across the belt (the belt runs along x; posts on the rails north and south), the emitter shining down, the multiplier on a plate facing the player. */
    private static Model upgrader(int k) {
        String frame = "upg_frame_" + k, emit = "upg_emit_" + k, sign = "upg_sign_" + k;
        Model m = new Model();
        m.box(5, 0, 0, 11, 22, 3, frame);
        m.box(5, 0, 13, 11, 22, 16, frame);
        m.box(4, 22, 0, 12, 27, 16, frame);
        m.box(4.5, 9, 16, 11.5, 16, 16.6, sign, "north", "dr_dark");
        m.box(6, 18, 3.5, 10, 22, 12.5, emit);
        if (k == 2) m.box(7.5, 14, 7, 8.5, 18, 9, "lamp_red");
        if (k == 0) m.box(6, 27, 5, 10, 31, 11, "dr_dark");
        return m;
    }

    private static Model collector() {
        Model m = new Model();
        m.box(0, 0, 0, 16, 18, 16, "col_side", "south", "col_front", "north", "col_front", "west", "col_intake", "up", "metal_top");
        m.box(3, 18, 3, 13, 22, 13, "dr_metal");
        m.box(5, 22, 5, 11, 26, 11, "dr_dark");
        m.box(-1, 0, -1, 17, 2, 17, "hazard");
        return m;
    }

    private static Model vault() {
        return new Model().box(1, 0, 1, 15, 15, 15, "vault_side", "south", "vault_door").box(0, 15, 0, 16, 16, 16, "dr_dark").box(2, 0, 15, 4, 1, 16, "dr_dark");
    }

    private static Model cashStack() {
        return new Model().box(2, 0, 4, 14, 4, 12, "cash", "up", "cash_top").box(3, 4, 5, 13, 6, 11, "cash", "up", "cash_top");
    }

    private static Model robot() {
        return robot("robot_body", "robot_chest");
    }

    private static Model robot(String body, String chest) {
        Model m = new Model();
        m.box(4, 0, 5, 12, 3, 11, "robot_dark");
        m.box(4, 3, 4, 12, 11, 12, body, "south", chest);
        m.box(5, 11, 5, 11, 16, 11, "robot_head", "south", "robot_face");
        m.box(7.5, 16, 7.5, 8.5, 19, 8.5, "robot_dark");
        m.box(7, 19, 7, 9, 20.5, 9, "lamp_red");
        m.box(2.5, 5, 6.5, 4, 10, 9.5, "robot_dark");
        m.box(12, 5, 6.5, 13.5, 10, 9.5, "robot_dark");
        return m;
    }

    private static Model truck() {
        Model m = new Model();
        m.box(2, 1, -14, 14, 2.5, 16, "dr_dark");
        m.box(2, 2.5, 9, 14, 12, 16, "truck_cab", "south", "truck_front");
        m.box(1, 2.5, -14, 15, 15, 8.5, "truck_box", "east", "truck_logo", "west", "truck_logo");
        for (double z : new double[]{-11, -5, 11}) {
            m.box(0.5, 0, z, 2.5, 4, z + 4, "tire");
            m.box(13.5, 0, z, 15.5, 4, z + 4, "tire");
        }
        return m;
    }

    private static Model car(String c) {
        Model m = new Model();
        m.box(2, 1, -6, 14, 6, 22, "car_" + c);
        m.box(3, 6, 1, 13, 10, 14, "car_glass", "up", "car_" + c);
        for (double z : new double[]{-4, 16}) {
            m.box(1, 0, z, 3, 3.5, z + 4, "tire");
            m.box(13, 0, z, 15, 3.5, z + 4, "tire");
        }
        m.box(3, 2, 21.9, 5, 4, 22.2, "lamp_9").box(11, 2, 21.9, 13, 4, 22.2, "lamp_9");
        return m;
    }

    private static Model meteorModel() {
        return new Model().box(2, 0, 3, 14, 10, 13, "meteor").box(4, 8, 2, 12, 14, 11, "meteor").box(0, 2, 5, 4, 8, 11, "meteor").box(11, 3, 9, 16, 9, 15, "meteor");
    }

    private static Model turbine() {
        Model m = new Model();
        m.box(1, 0, 1, 15, 3, 15, "dr_dark");
        m.box(2, 3, 2, 14, 13, 14, "turbine");
        for (int y = 4; y < 13; y += 2) m.box(1.5, y, 1.5, 14.5, y + 0.6, 14.5, "dr_metal");
        m.box(5, 13, 5, 11, 18, 11, "steel");
        m.box(6, 18, 6, 10, 20, 10, "lamp_red");
        return m;
    }

    private static Model heli() {
        Model m = new Model();
        m.box(4, 3, -2, 12, 11, 14, "heli", "south", "car_glass");
        m.box(7, 7, -15, 9, 9.5, -2, "heli");
        m.box(6, 7, -16, 10, 12, -14, "heli");
        m.box(-12, 12, 5, 28, 12.5, 7, "rotor").box(7, 12, -11, 9, 12.5, 23, "rotor");
        m.box(7.5, 11, 5.5, 8.5, 12, 6.5, "dr_dark");
        m.box(3, 0, 0, 4, 1, 12, "dr_dark").box(12, 0, 0, 13, 1, 12, "dr_dark");
        m.box(3.5, 1, 2, 4, 3, 3, "dr_dark").box(12, 1, 2, 12.5, 3, 3, "dr_dark").box(3.5, 1, 9, 4, 3, 10, "dr_dark").box(12, 1, 9, 12.5, 3, 10, "dr_dark");
        return m;
    }

    private static Model heartModel() {
        return new Model().box(2, 7, 6, 8, 13, 10, "heart").box(8, 7, 6, 14, 13, 10, "heart").box(4, 3, 6, 12, 8, 10, "heart").box(6, 1, 6, 10, 4, 10, "heart").box(7, 0, 6, 9, 1.5, 10, "heart");
    }

    private static Model camera() {
        return new Model().box(6, 0, 6, 10, 6, 10, "dr_dark").box(4, 6, 3, 12, 11, 14, "robot_head", "south", "lens").box(6.5, 7, 13.5, 9.5, 10, 15, "lens");
    }

    /** Held like a gun: the barrel (+x in the model) points forward. */
    private static final String HELD = "{\"thirdperson_righthand\":{\"rotation\":[0,-90,0],\"translation\":[0,3,1],\"scale\":[0.85,0.85,0.85]},"
            + "\"thirdperson_lefthand\":{\"rotation\":[0,90,0],\"translation\":[0,3,1],\"scale\":[0.85,0.85,0.85]},"
            + "\"firstperson_righthand\":{\"rotation\":[0,-90,0],\"translation\":[1.5,3.5,-1],\"scale\":[0.8,0.8,0.8]},"
            + "\"firstperson_lefthand\":{\"rotation\":[0,90,0],\"translation\":[1.5,3.5,-1],\"scale\":[0.8,0.8,0.8]},"
            + "\"gui\":{\"rotation\":[0,90,0],\"translation\":[0,0,0],\"scale\":[0.9,0.9,0.9]},"
            + "\"ground\":{\"rotation\":[0,0,0],\"translation\":[0,2,0],\"scale\":[0.5,0.5,0.5]},"
            + "\"fixed\":{\"rotation\":[0,90,0],\"translation\":[0,0,0],\"scale\":[0.9,0.9,0.9]}}";

    /** A pistol: slide with grip serrations, frame, grip, trigger guard, sights and a red line. */
    private static Model pistol() {
        Model m = new Model()
                .box(2, 5.5, 7, 13, 8.5, 9, "gun_metal").box(2.5, 6, 6.9, 4.5, 8, 9.1, "gun_dark")
                .box(6, 6.4, 6.95, 12, 6.9, 9.05, "arm_red")
                .box(3, 4.5, 7.1, 13, 5.5, 8.9, "gun_dark").box(13, 6.3, 7.5, 13.6, 7.7, 8.5, "lens")
                .box(2.5, 0.3, 7, 5.5, 4.5, 9, "gun_grip").box(2.3, -0.3, 6.9, 5.7, 0.3, 9.1, "gun_dark")
                .box(5.5, 3, 7.6, 8.5, 3.4, 8.4, "gun_dark").box(8.1, 3.4, 7.6, 8.5, 4.5, 8.4, "gun_dark")
                .box(6.4, 3.4, 7.8, 6.9, 4.5, 8.2, "steel")
                .box(12, 8.5, 7.7, 12.6, 9.1, 8.3, "gun_dark").box(2.4, 8.5, 7.3, 3.2, 9.1, 8.7, "gun_dark")
                .box(1.5, 7, 7.6, 2, 8.4, 8.4, "steel");
        m.display = HELD;
        return m;
    }

    /** An assault rifle: stock, receiver, handguard with a rail, barrel and muzzle brake, a curved magazine and a scope. */
    private static Model rifle() {
        Model m = new Model()
                .box(-4.5, 2.5, 7, -4, 7, 9, "gun_grip").box(-4, 3, 7.1, 0, 6.5, 8.9, "gun_dark").box(0, 5, 7.4, 1.5, 6.5, 8.6, "steel")
                .box(1.5, 4.5, 7, 10.5, 8, 9, "gun_metal").box(1.5, 6.8, 6.95, 10.5, 7.2, 9.05, "arm_red")
                .box(2, 7, 9, 3, 7.5, 9.6, "steel")
                .box(10.5, 4.8, 6.9, 17, 7.6, 9.1, "gun_dark").box(10.5, 7.6, 7.5, 17, 8, 8.5, "steel")
                .box(17, 5.6, 7.6, 21, 6.8, 8.4, "gun_dark").box(21, 5.3, 7.3, 23, 7.1, 8.7, "steel")
                .box(6, 1, 7.3, 8.5, 4.5, 8.7, "gun_dark").box(6.6, -1, 7.3, 9, 1, 8.7, "gun_dark")
                .box(2.5, 1, 7.2, 4.5, 4.5, 8.8, "gun_grip")
                .box(4.5, 3.4, 7.6, 6, 3.8, 8.4, "gun_dark").box(4.8, 3.8, 7.8, 5.2, 4.5, 8.2, "steel")
                .box(4, 8, 7.6, 4.6, 8.8, 8.4, "gun_dark").box(8, 8, 7.6, 8.6, 8.8, 8.4, "gun_dark")
                .box(3, 8.8, 7.3, 10, 10.4, 8.7, "gun_dark").box(2.9, 9, 7.4, 3, 10.2, 8.6, "lens").box(10, 9, 7.4, 10.1, 10.2, 8.6, "lens");
        m.display = HELD;
        return m;
    }

    /** A compact SMG: short barrel with a suppressor, a long straight magazine, a folding stock and a fore grip. */
    private static Model smg() {
        Model m = new Model()
                .box(-2, 5, 7.4, 0.5, 6, 8.6, "steel").box(-2.5, 3.5, 7.2, -2, 6.5, 8.8, "gun_grip")
                .box(0.5, 4.5, 7, 9, 7.8, 9, "gun_metal").box(0.5, 6.6, 6.95, 9, 7, 9.05, "arm_red")
                .box(9, 5.3, 7.4, 11, 7, 8.6, "gun_dark").box(11, 5.1, 7.2, 15.5, 7.2, 8.8, "gun_dark").box(15.5, 5.6, 7.6, 15.7, 6.7, 8.4, "lens")
                .box(1.5, 1, 7.2, 3.5, 4.5, 8.8, "gun_grip")
                .box(4.5, -1.5, 7.4, 6.3, 4.5, 8.6, "gun_dark")
                .box(8, 2.5, 7.4, 9.2, 4.5, 8.6, "gun_grip")
                .box(3.5, 3.4, 7.6, 4.5, 3.8, 8.4, "gun_dark").box(3.7, 3.8, 7.8, 4.1, 4.5, 8.2, "steel")
                .box(2, 7.8, 7.6, 7, 8.4, 8.4, "steel").box(6, 8.4, 7.7, 6.6, 9, 8.3, "gun_dark");
        m.display = HELD;
        return m;
    }

    /** A pump shotgun: wooden stock and pump, a fat double tube, brass-lit shells on the side. */
    private static Model shotgun() {
        Model m = new Model()
                .box(-5, 2.5, 7.1, 1, 6.5, 8.9, "crate").box(-5.5, 2, 7, -5, 7, 9, "gun_grip")
                .box(1, 4.5, 7, 7, 8, 9, "gun_metal")
                .box(7, 6, 7.2, 21, 7.8, 8.8, "gun_dark").box(7, 4.6, 7.3, 18, 6, 8.7, "steel")
                .box(10, 4.2, 6.9, 14.5, 6.4, 9.1, "crate")
                .box(20.5, 6.1, 7.4, 21.1, 7.7, 8.6, "lens")
                .box(1.5, 1, 7.2, 3.5, 4.5, 8.8, "gun_grip")
                .box(3.5, 3.4, 7.6, 5, 3.8, 8.4, "gun_dark").box(3.9, 3.8, 7.8, 4.3, 4.5, 8.2, "steel")
                .box(2, 5.2, 6.85, 2.6, 7.2, 7, "arm_red").box(3, 5.2, 6.85, 3.6, 7.2, 7, "arm_red").box(4, 5.2, 6.85, 4.6, 7.2, 7, "arm_red")
                .box(19.5, 7.8, 7.8, 20.1, 8.4, 8.2, "chrome");
        m.display = HELD;
        return m;
    }

    /** The sniper: a long thin barrel with a brake, a big scope on rings, a bipod folded under, a cheek rest. */
    private static Model sniper() {
        Model m = new Model()
                .box(-6, 2.5, 7.1, -1, 6.5, 8.9, "gun_dark").box(-6.5, 2, 7, -6, 7, 9, "gun_grip").box(-4, 6.5, 7.3, -1, 7.3, 8.7, "gun_grip")
                .box(-1, 4.5, 7, 9, 7.6, 9, "gun_metal").box(-1, 6.4, 6.95, 9, 6.8, 9.05, "arm_red")
                .box(9, 4.8, 7.1, 14, 7, 8.9, "gun_dark")
                .box(14, 5.4, 7.6, 25, 6.5, 8.4, "gun_dark").box(25, 5.1, 7.3, 27, 6.8, 8.7, "steel")
                .box(16, 3.4, 7.5, 16.6, 5.4, 8.5, "steel").box(16, 3, 7.2, 22, 3.4, 8.8, "steel")
                .box(1, 1, 7.2, 3, 4.5, 8.8, "gun_grip").box(4, 2, 7.4, 6, 4.5, 8.6, "gun_dark")
                .box(3, 3.4, 7.6, 4.3, 3.8, 8.4, "gun_dark").box(3.3, 3.8, 7.8, 3.7, 4.5, 8.2, "steel")
                .box(1, 7.6, 7.6, 1.6, 8.6, 8.4, "gun_dark").box(7, 7.6, 7.6, 7.6, 8.6, 8.4, "gun_dark")
                .box(-1, 8.6, 7.1, 10, 10.6, 8.9, "gun_dark").box(-1.6, 8.4, 6.9, -1, 10.8, 9.1, "gun_dark").box(10, 8.4, 6.9, 10.8, 10.8, 9.1, "gun_dark")
                .box(-1.7, 8.8, 7.3, -1.6, 10.4, 8.7, "lens").box(10.8, 8.8, 7.3, 10.9, 10.4, 8.7, "core")
                .box(4, 10.6, 7.7, 5, 11.2, 8.3, "steel");
        m.display = HELD;
        return m;
    }

    /** The laser: a glowing energy cell on top, cooling fins, emitter rings round a glowing core. */
    private static Model laserGun() {
        Model m = new Model()
                .box(3, 0, 7.1, 5.5, 5, 8.9, "gun_grip").box(0, 5, 7, 1, 8, 9, "gun_dark")
                .box(1, 4.5, 6.5, 12, 8.5, 9.5, "upg_frame_2")
                .box(6, 4.2, 9.5, 10, 7.6, 9.9, "gun_dark").box(6, 4.2, 6.1, 10, 7.6, 6.5, "gun_dark")
                .box(3.2, 8.5, 7.2, 8.8, 10, 8.8, "core").box(2.6, 8.3, 7, 3.2, 10.2, 9, "steel").box(8.8, 8.3, 7, 9.4, 10.2, 9, "steel")
                .box(12, 5, 6.8, 13, 8, 9.2, "steel").box(13, 5.7, 7.3, 16, 7.3, 8.7, "core")
                .box(14.2, 5.3, 6.9, 14.8, 7.7, 9.1, "steel").box(16, 5.3, 6.9, 17, 7.7, 9.1, "steel").box(17, 6, 7.6, 18, 7, 8.4, "core")
                .box(5.5, 3, 7.6, 8.5, 3.4, 8.4, "gun_dark").box(8.1, 3.4, 7.6, 8.5, 4.5, 8.4, "gun_dark").box(6.4, 3.4, 7.8, 6.9, 4.5, 8.2, "core");
        m.display = HELD;
        return m;
    }

    /** The warehouse's forklift: yellow body, a seat, the mast and forks in front (south), a crate on them. */
    private static Model forklift() {
        Model m = new Model();
        m.box(3, 1.5, 0, 13, 7, 12, "forklift", "up", "dr_dark");
        m.box(4, 7, 1, 12, 8, 6, "dr_dark");
        m.box(4, 8, 0, 5, 16, 1, "dr_metal").box(11, 8, 0, 12, 16, 1, "dr_metal").box(4, 15, 0, 12, 16, 7, "dr_metal");
        m.box(4, 1, 12, 5, 16, 13, "dr_metal").box(11, 1, 12, 12, 16, 13, "dr_metal");
        m.box(5, 2, 13, 6, 3, 21, "steel").box(10, 2, 13, 11, 3, 21, "steel");
        m.box(5, 3, 14, 11, 8, 20, "crate", "up", "crate_top");
        for (double z : new double[]{1, 9}) {
            m.box(2, 0, z, 3.5, 3.5, z + 3, "tire");
            m.box(12.5, 0, z, 14, 3.5, z + 3, "tire");
        }
        return m;
    }

    /** The pet drone: a body in the factory's colour, an eye, four rotors on arms. */
    private static Model petDrone(String body) {
        Model m = new Model();
        m.box(5, 5, 5, 11, 9, 11, body, "south", "robot_face");
        m.box(1, 7, 7.5, 15, 8, 8.5, "dr_dark").box(7.5, 7, 1, 8.5, 8, 15, "dr_dark");
        for (double[] r : new double[][]{{0, 0}, {12, 0}, {0, 12}, {12, 12}}) m.box(r[0], 8, r[1], r[0] + 4, 8.4, r[1] + 4, "rotor");
        m.box(7, 3.5, 7, 9, 5, 9, "lamp_red");
        return m;
    }

    /** The export rocket: a white body, a red band, fins and a nose (tall: it is shown big). */
    private static Model rocketModel() {
        Model m = new Model();
        m.box(5, 2, 5, 11, 22, 11, "rocket");
        m.box(6, 22, 6, 10, 26, 10, "arm_red").box(7, 26, 7, 9, 28, 9, "arm_red");
        m.box(3, 0, 7, 5, 6, 9, "arm_red").box(11, 0, 7, 13, 6, 9, "arm_red").box(7, 0, 3, 9, 6, 5, "arm_red").box(7, 0, 11, 9, 6, 13, "arm_red");
        m.box(6, 0, 6, 10, 2, 10, "dr_dark");
        return m;
    }

    /** The money backpack worn on the back: a stuffed canvas bag, straps on the player's side (north),
     *  a pocket with a gold dollar facing back (south), banknotes sticking out of the top. */
    private static Model backpack() {
        Model m = new Model();
        m.box(3, 0, 5, 13, 12, 11, "bag_canvas", "south", "bag_pocket");
        m.box(2.5, 10, 4.5, 13.5, 13, 11.5, "bag_strap");
        m.box(4, 1, 4.4, 5.5, 12, 5, "bag_strap").box(10.5, 1, 4.4, 12, 12, 5, "bag_strap");
        m.box(1.5, 2, 6, 3, 8, 10, "bag_canvas").box(13, 2, 6, 14.5, 8, 10, "bag_canvas");
        m.box(4, 13, 6, 8, 16, 9, "cash", "up", "cash_top").box(8.5, 13, 7, 12, 15, 10, "cash", "up", "cash_top");
        m.box(6, 13, 8.5, 10, 15.5, 11, "cash", "up", "cash_top");
        return m;
    }

    /** A lock / door control desk: a post and a box with a screen and buttons, facing south. */
    private static Model controlPanel() {
        Model m = new Model();
        m.box(5, 0, 5, 11, 1, 11, "dr_dark").box(7, 1, 7, 9, 12, 9, "gun_metal");
        m.box(2, 12, 5, 14, 22, 11, "gun_metal", "south", "panel_screen", "up", "dr_dark");
        m.box(3, 22, 6, 13, 23, 10, "arm_red");
        return m;
    }

    /** A defence turret: a base, a turning head, two barrels to the front (south), a red eye. */
    private static Model turret() {
        Model m = new Model();
        m.box(3, 0, 3, 13, 3, 13, "dr_dark").box(5, 3, 5, 11, 8, 11, "gun_metal");
        m.box(3, 8, 3, 13, 13, 13, "gun_metal", "south", "turret_face");
        m.box(5, 9.5, 13, 7, 11.5, 22, "gun_dark").box(9, 9.5, 13, 11, 11.5, 22, "gun_dark");
        m.box(7, 13, 6, 9, 15, 10, "dr_dark").box(7.5, 15, 7.5, 8.5, 16.5, 8.5, "lamp_red");
        return m;
    }

    /** A guard drone: bigger than the pet, black and red, with a stun gun under it. */
    private static Model guardDrone() {
        Model m = new Model();
        m.box(4, 5, 4, 12, 10, 12, "gun_metal", "south", "turret_face", "up", "arm_red");
        m.box(0, 8, 7, 16, 9, 9, "dr_dark").box(7, 8, 0, 9, 9, 16, "dr_dark");
        for (double[] r : new double[][]{{-2, -2}, {12, -2}, {-2, 12}, {12, 12}}) m.box(r[0], 9, r[1], r[0] + 6, 9.4, r[1] + 6, "rotor");
        m.box(7, 2, 9, 9, 5, 13, "gun_dark").box(7.5, 2.5, 13, 8.5, 3.5, 14, "lamp_9");
        return m;
    }

    /** The armoured truck: the truck with grey plates, a reinforced front and slits. */
    private static Model armoredTruck() {
        Model m = new Model();
        m.box(2, 1, -14, 14, 2.5, 16, "dr_dark");
        m.box(1.5, 2.5, 9, 14.5, 12.5, 16.5, "armor_plate", "south", "armor_front");
        m.box(0.5, 2.5, -14, 15.5, 15.5, 8.5, "armor_plate", "east", "armor_logo", "west", "armor_logo");
        m.box(3, 15.5, -10, 13, 16.5, 4, "gun_metal");
        for (double z : new double[]{-11, -5, 11}) {
            m.box(0, 0, z, 2.5, 4.5, z + 4, "tire");
            m.box(13.5, 0, z, 16, 4.5, z + 4, "tire");
        }
        return m;
    }

    /** The truck's escort: a low black car with a gun on the roof. */
    private static Model escortCar() {
        Model m = new Model();
        m.box(1.5, 1, -6, 14.5, 5.5, 22, "gun_metal");
        m.box(3, 5.5, 1, 13, 9, 14, "car_glass", "up", "gun_dark");
        m.box(7, 9, 5, 9, 10.5, 9, "dr_dark").box(7.5, 9.5, 9, 8.5, 10.2, 16, "gun_dark");
        for (double z : new double[]{-4, 16}) {
            m.box(0.5, 0, z, 2.5, 3.5, z + 4, "tire");
            m.box(13.5, 0, z, 15.5, 3.5, z + 4, "tire");
        }
        m.box(3, 2, 21.9, 5, 4, 22.2, "lamp_9").box(11, 2, 21.9, 13, 4, 22.2, "lamp_9");
        return m;
    }

    /** A police car: white with a blue stripe, the light bar (red / blue, flashing) on the roof. */
    private static Model policeCar() {
        Model m = new Model();
        m.box(2, 1, -6, 14, 6, 22, "police_body");
        m.box(3, 6, 1, 13, 10, 14, "car_glass", "up", "police_body");
        m.box(3.5, 10, 6, 12.5, 11.5, 9, "police_light");
        for (double z : new double[]{-4, 16}) {
            m.box(1, 0, z, 3, 3.5, z + 4, "tire");
            m.box(13, 0, z, 15, 3.5, z + 4, "tire");
        }
        m.box(3, 2, 21.9, 5, 4, 22.2, "lamp_9").box(11, 2, 21.9, 13, 4, 22.2, "lamp_9");
        return m;
    }

    /** A stack of tyres. */
    private static Model tires() {
        Model m = new Model();
        for (int i = 0; i < 4; i++) {
            double o = i % 2 == 0 ? 2.5 : 3.5;
            m.box(o, i * 3.4, o, 16 - o, i * 3.4 + 2.6, 16 - o, "tire", "up", "tire_top");
            m.box(5, i * 3.4 + 2.6, 5, 11, i * 3.4 + 3.4, 11, "dr_metal");
        }
        return m;
    }

    /** A fuel pump: a red body with a screen and a hose. */
    private static Model pump() {
        Model m = new Model();
        m.box(4, 0, 5, 12, 18, 11, "arm_red", "south", "pump_front");
        m.box(3.5, 18, 4.5, 12.5, 20, 11.5, "dr_dark");
        m.box(12, 6, 7, 13, 14, 8, "dr_dark");
        return m;
    }

    /** Four wheels (a tyre and a rim on its outer side) at the given axles; {@code w} the tyre's length, {@code h} its height. */
    private static void wheels(Model m, double[] axles, double w, double h, double inX, double outX) {
        for (double z : axles) {
            m.box(outX, 0, z, inX, h, z + w, "tire");
            m.box(16 - inX, 0, z, 16 - outX, h, z + w, "tire");
            m.box(outX - 0.15, h * 0.2, z + w * 0.2, outX, h * 0.8, z + w * 0.8, "rim");
            m.box(16 - outX, h * 0.2, z + w * 0.2, 16 - outX + 0.15, h * 0.8, z + w * 0.8, "rim");
        }
    }

    /** An old banger: a rusty hatchback, one door from another car, a dent and a broken headlight, an exhaust. */
    private static Model junker() {
        Model m = new Model();
        m.box(1.5, 2, -7, 14.5, 6.5, 21, "car_rust");
        m.box(2, 6.5, 13.5, 14, 7.2, 21, "car_rust").box(5, 6.6, 16, 9, 7.4, 19, "rust");
        m.box(2.5, 6.5, 0, 13.5, 11.2, 13.5, "car_glass", "up", "car_rust");
        m.box(2.2, 11.2, -0.5, 13.8, 12, 13, "car_rust");
        m.box(2.4, 6.5, -7, 13.6, 9, 0, "car_rust");
        m.box(1.4, 2.5, 4, 1.6, 6, 11, "car_blue");
        m.box(1, 1.8, 21, 15, 3.8, 22.4, "dr_dark").box(1, 1.8, -8.4, 15, 3.8, -7, "dr_dark");
        m.box(5, 4, 21, 11, 6, 21.3, "grille");
        m.box(2.3, 4.2, 21, 4.6, 5.8, 21.4, "lamp_6").box(11.4, 4.2, 21, 13.7, 5.8, 21.4, "dr_dark");
        m.box(2, 4.5, -7.3, 4, 6, -7, "tail_light").box(12, 4.5, -7.3, 14, 6, -7, "tail_light");
        m.box(6, 2.2, -8.7, 10, 3.6, -8.4, "car_plate");
        m.box(11, 1.4, -9, 12, 2.4, -7, "steel");
        m.box(0.6, 7.5, 12.5, 1.5, 8.5, 14, "car_rust").box(14.5, 7.5, 12.5, 15.4, 8.5, 14, "car_rust");
        wheels(m, new double[]{-5, 15}, 4, 4, 3, 0.8);
        return m;
    }

    /** The van: a tall cargo box with the Redline stripe and logo, a cab with a windscreen, a roof rack and a beacon. */
    private static Model van() {
        Model m = new Model();
        m.box(1.5, 3, -8, 14.5, 14.5, 15, "car_van", "east", "truck_logo", "west", "truck_logo");
        m.box(1.8, 3, 15, 14.2, 12, 19.5, "car_van");
        m.box(2.5, 8, 19.5, 13.5, 11.8, 19.8, "car_glass");
        m.box(1.6, 8, 15.5, 1.8, 11.5, 19, "car_glass").box(14.2, 8, 15.5, 14.4, 11.5, 19, "car_glass");
        m.box(1.8, 3, 19.5, 14.2, 8, 22.5, "car_van", "south", "car_van_front");
        m.box(1.2, 2, 22.3, 14.8, 3.8, 23.3, "dr_dark").box(1.2, 2, -8.8, 14.8, 3.8, -7.8, "dr_dark");
        m.box(2.2, 5.6, 22.5, 4.6, 7, 22.8, "lamp_6").box(11.4, 5.6, 22.5, 13.8, 7, 22.8, "lamp_6");
        m.box(1.8, 8, -8.3, 3.2, 12, -8, "tail_light").box(12.8, 8, -8.3, 14.2, 12, -8, "tail_light");
        m.box(7.9, 4, -8.2, 8.1, 13.5, -8, "dr_dark");
        m.box(6, 2.3, -9.1, 10, 3.5, -8.8, "car_plate");
        m.box(3, 14.5, -6, 3.6, 15.3, 13, "steel").box(12.4, 14.5, -6, 13, 15.3, 13, "steel").box(3, 15.3, 4, 13, 15.6, 4.6, "steel");
        m.box(7, 14.5, 13.5, 9, 15.6, 14.8, "lamp_6");
        m.box(0.4, 9, 18.5, 1.6, 10.5, 19.5, "dr_dark").box(14.4, 9, 18.5, 15.6, 10.5, 19.5, "dr_dark");
        wheels(m, new double[]{-6, 16}, 4.2, 4.2, 3, 0.8);
        return m;
    }

    /** The supercar: low and wide with a splitter, side intakes, an engine deck behind the cabin, a big wing and four exhausts. */
    private static Model supercar() {
        Model m = new Model();
        m.box(1, 1.2, -8, 15, 4.5, 21, "car_super");
        m.box(1.5, 1.2, 21, 14.5, 3.4, 23, "car_super").box(1, 0.6, 21.5, 15, 1.2, 24, "dr_dark");
        m.box(1.5, 4.5, 12, 14.5, 5.1, 20.5, "car_super").box(6.5, 5.1, 13, 9.5, 5.4, 20, "dr_dark");
        m.box(3, 4.5, 1, 13, 7.6, 12, "car_glass", "up", "car_super");
        m.box(0.8, 2, 0, 1, 4, 6, "grille").box(15, 2, 0, 15.2, 4, 6, "grille");
        m.box(2, 4.5, -6.5, 14, 5.4, 1, "grille");
        m.box(1, 7.6, -8.4, 15, 8.2, -5.6, "car_super").box(0.8, 5.6, -8.4, 1.2, 8.6, -5.6, "dr_dark").box(14.8, 5.6, -8.4, 15.2, 8.6, -5.6, "dr_dark");
        m.box(3.5, 4.5, -7.6, 4.5, 7.6, -6.4, "dr_dark").box(11.5, 4.5, -7.6, 12.5, 7.6, -6.4, "dr_dark");
        m.box(2, 0.6, -8.8, 14, 2, -7.8, "dr_dark").box(2, 3, -8.3, 14, 3.8, -7.9, "tail_light");
        m.box(5, 1.2, -9.2, 6.2, 2.2, -8, "chrome").box(6.6, 1.2, -9.2, 7.8, 2.2, -8, "chrome").box(8.2, 1.2, -9.2, 9.4, 2.2, -8, "chrome").box(9.8, 1.2, -9.2, 11, 2.2, -8, "chrome");
        m.box(1.8, 3, 22.8, 5, 3.6, 23.2, "lamp_9").box(11, 3, 22.8, 14.2, 3.6, 23.2, "lamp_9");
        m.box(0.3, 6, 11, 1.2, 6.8, 12.2, "car_super").box(14.8, 6, 11, 15.7, 6.8, 12.2, "car_super");
        wheels(m, new double[]{-6.5, 14.5}, 5, 3.6, 2.5, 0.3);
        return m;
    }

    /** Barbed wire: two posts, three strands, spikes. */
    private static Model wire() {
        Model m = new Model().box(0, 0, 7, 1.5, 10, 9, "dr_dark").box(14.5, 0, 7, 16, 10, 9, "dr_dark");
        for (double y : new double[]{2.5, 5.5, 8.5}) m.box(0, y, 7.6, 16, y + 0.6, 8.4, "wire");
        for (int x = 2; x < 14; x += 3) for (double y : new double[]{2.5, 5.5, 8.5}) m.box(x, y - 0.6, 7.2, x + 0.8, y + 1.2, 8.8, "wire");
        return m;
    }

    /** A pressure trap: a steel plate with spikes, nearly flat. */
    private static Model trap() {
        Model m = new Model().box(1, 0, 1, 15, 0.8, 15, "trap");
        for (int x = 3; x < 14; x += 4) for (int z = 3; z < 14; z += 4) m.box(x, 0.8, z, x + 1, 2.2, z + 1, "steel");
        return m;
    }

    /** id -> item model json (assets/rlgmng/models/item/factory/). */
    public static Map<String, String> itemModels() {
        Map<String, String> m = new LinkedHashMap<>();
        for (int t = 0; t < 10; t++) {
            m.put("rf_dropper_" + t, dropper(t).json());
            m.put("rf_prod_" + t, product(t).json());
        }
        for (int k = 0; k < 4; k++) m.put("rf_upg_" + k, upgrader(k).json());
        m.put("rf_collector", collector().json());
        m.put("rf_vault", vault().json());
        m.put("rf_cash", cashStack().json());
        m.put("rf_robot", robot().json());
        for (int c = 0; c < PLOT_RGB.length; c++) m.put("rf_robot_c" + c, robot("robot_body_c" + c, "robot_chest_c" + c).json());
        m.put("rf_truck", truck().json());
        for (String c : new String[]{"red", "blue", "white"}) m.put("rf_car_" + c, car(c).json());
        m.put("rf_meteor", meteorModel().json());
        m.put("rf_turbine", turbine().json());
        m.put("rf_heli", heli().json());
        m.put("rf_heart", heartModel().json());
        m.put("rf_camera", camera().json());
        m.put("rf_pistol", pistol().json());
        m.put("rf_car_junker", junker().json());
        m.put("rf_forklift", forklift().json());
        for (int c = 0; c < PLOT_RGB.length; c++) m.put("rf_pet_c" + c, petDrone("robot_body_c" + c).json());
        m.put("rf_pet_gold", petDrone("gold").json());
        m.put("rf_rocket", rocketModel().json());
        m.put("rf_turret", turret().json());
        m.put("rf_panel", controlPanel().json());
        m.put("rf_backpack", backpack().json());
        m.put("rf_bill", new Model().box(4, 7.8, 5, 12, 8.2, 11, "cash", "up", "cash_top", "down", "cash_top").json());
        m.put("rf_guard_drone", guardDrone().json());
        m.put("rf_truck_armored", armoredTruck().json());
        m.put("rf_car_escort", escortCar().json());
        m.put("rf_car_police", policeCar().json());
        m.put("rf_tires", tires().json());
        m.put("rf_pump", pump().json());
        m.put("rf_car_van", van().json());
        m.put("rf_car_super", supercar().json());
        m.put("rf_rifle", rifle().json());
        m.put("rf_laser", laserGun().json());
        m.put("rf_smg", smg().json());
        m.put("rf_shotgun", shotgun().json());
        m.put("rf_sniper", sniper().json());
        m.put("rf_wire", wire().json());
        m.put("rf_trap", trap().json());
        m.put("rf_arrow", new Model().box(6, 9, 6, 10, 16, 10, "arrow").box(3, 6, 3, 13, 9, 13, "arrow").box(5, 3, 5, 11, 6, 11, "arrow").box(7, 0, 7, 9, 3, 9, "arrow").json());
        return m;
    }

    // ---------------------------------------------------------------- flat icons (menus, hotbar, pads)

    private static BufferedImage icon(int bg, String symbol) {
        BufferedImage im = img(16, 16);
        for (int x = 1; x < 15; x++) for (int y = 1; y < 15; y++) px(im, x, y, scale(bg, 0.9 + 0.2 * (15 - y) / 14.0));
        outline(im, 1, 1, 14, 14, scale(bg, 0.5));
        drawSymbol(im, symbol, scale(bg, 0.35), 0xFFFFFF);
        return im;
    }

    private static BufferedImage tablet() {
        BufferedImage im = img(16, 16);
        rect(im, 2, 1, 12, 14, 0x1A1C20);
        outline(im, 2, 1, 12, 14, 0x5D636B);
        rect(im, 4, 3, 8, 9, 0x2A0E10);
        rect(im, 5, 4, 6, 1, RED);
        rect(im, 5, 6, 4, 1, 0xCFCFD4);
        rect(im, 5, 8, 5, 1, 0xCFCFD4);
        rect(im, 5, 10, 3, 1, GREEN);
        px(im, 7, 13, 0x8C9299);
        px(im, 8, 13, 0x8C9299);
        return im;
    }

    /** id -> 16 x 16 icon (rlgmng:item/factory/<id>). */
    public static Map<String, BufferedImage> icons() {
        Map<String, BufferedImage> m = new LinkedHashMap<>();
        m.put("rf_ic_tablet", tablet());
        m.put("rf_ic_build", icon(0x8C6A3A, "H"));
        m.put("rf_ic_power", icon(0xD9A521, "bolt"));
        m.put("rf_ic_research", icon(0x2AA8C0, "flask"));
        m.put("rf_ic_rebirth", icon(PURPLE, "rebirth"));
        m.put("rf_ic_cash", icon(GREEN, "$"));
        m.put("rf_ic_coin", icon(GOLD, "coin"));
        m.put("rf_ic_lock", icon(0x6A6E75, "lock"));
        return m;
    }
}
