package eu.theredline.core;

import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * The casino's furnishings for the resource pack (shown by item displays, see Casino): a velvet armchair for the
 * card tables, round stools for the slots and the roulettes, tall bar stools, and six framed paintings for the
 * walls, all with textures drawn here pixel by pixel. Model space: 16 units = one block, the front is south (+z).
 */
final class CasinoDecor {
    private CasinoDecor() {}

    /** The paintings, in the order they hang round the walls. */
    static final String[] PAINTINGS = {"royal", "dice", "sevens", "skyline", "chips", "crown"};

    static Map<String, String> models() {
        Map<String, String> out = new LinkedHashMap<>();
        out.put("casino_chair", chair().json());
        out.put("casino_stool", stool(8.5).json());
        out.put("casino_barstool", stool(17).json());
        for (String p : PAINTINGS) out.put("casino_painting_" + p, painting(p).json());
        return out;
    }

    /** An armchair: turned dark legs, a buttoned red velvet seat and back in a dark wood frame, a gold top rail. */
    private static CasinoModels.Model chair() {
        String wood = "block/dark_oak_planks", leg = "block/stripped_dark_oak_log", gold = "block/gold_block";
        CasinoModels.Model m = new CasinoModels.Model();
        for (double[] l : new double[][]{{1.5, 1.5}, {12.5, 1.5}, {1.5, 12.5}, {12.5, 12.5}}) m.box(l[0], 0, l[1], l[0] + 2, 6, l[1] + 2, leg);
        m.box(1, 6, 1, 15, 7.5, 15, wood);
        m.box(1.5, 7.5, 3, 14.5, 9, 14.5, "velvet", "up", "velvet_tufted");
        m.box(1, 7.5, 0.5, 15, 22, 2.5, wood);
        m.box(2, 9, 2.5, 14, 21, 3.5, "velvet", "south", "velvet_tufted");
        m.box(0.5, 9, 2, 2.5, 12.5, 14, wood, "up", "velvet");
        m.box(13.5, 9, 2, 15.5, 12.5, 14, wood, "up", "velvet");
        m.box(0.5, 22, 0.5, 15.5, 23.5, 2.5, gold);
        return m;
    }

    /** A round stool: a gold foot and pole, a red velvet cushion with a gold rim; {@code top} = the seat's height. */
    private static CasinoModels.Model stool(double top) {
        String gold = "block/gold_block";
        CasinoModels.Model m = new CasinoModels.Model();
        m.box(4, 0, 4, 12, 0.8, 12, gold).box(5, 0, 3, 11, 0.8, 13, gold).box(3, 0, 5, 13, 0.8, 11, gold);
        m.box(7, 0.8, 7, 9, top - 2, 9, gold);
        if (top > 12) m.box(4.5, 7, 4.5, 11.5, 7.6, 11.5, gold);
        m.box(3.5, top - 2.5, 3.5, 12.5, top - 2, 12.5, gold);
        m.box(3.5, top - 2, 4.5, 12.5, top, 11.5, "velvet", "up", "velvet_tufted");
        m.box(4.5, top - 2, 3.5, 11.5, top, 12.5, "velvet", "up", "velvet_tufted");
        return m;
    }

    /** A painting: a canvas in a gold frame, 1.5 blocks square, its back on the wall (z 0) and its face to the south. */
    private static CasinoModels.Model painting(String name) {
        String gold = "block/gold_block", dark = "block/dark_oak_planks";
        CasinoModels.Model m = new CasinoModels.Model();
        m.box(-4, -4, 0, 20, 20, 0.6, dark);
        m.box(-2, -2, 0.6, 18, 18, 1, "painting_" + name);
        m.box(-4, -4, 0.6, 20, -2, 1.8, gold).box(-4, 18, 0.6, 20, 20, 1.8, gold);
        m.box(-4, -2, 0.6, -2, 18, 1.8, gold).box(18, -2, 0.6, 20, 18, 1.8, gold);
        return m;
    }

    // ---------------------------------------------------------------- textures

    private static BufferedImage img(int s) {
        return new BufferedImage(s, s, BufferedImage.TYPE_INT_ARGB);
    }

    private static void px(Graphics2D g, int rgb, int x, int y, int w, int h) {
        g.setColor(new java.awt.Color(rgb));
        g.fillRect(x, y, w, h);
    }

    static Map<String, BufferedImage> textures() {
        Map<String, BufferedImage> t = new LinkedHashMap<>();
        // velvet: deep red with a soft diagonal sheen
        BufferedImage v = img(16);
        Graphics2D g = v.createGraphics();
        for (int y = 0; y < 16; y++) for (int x = 0; x < 16; x++) {
            int k = Math.floorMod(x + y, 6);
            px(g, k == 0 ? 0x9a1c2c : k < 3 ? 0x7c1220 : 0x6c0e1a, x, y, 1, 1);
        }
        g.dispose();
        t.put("velvet", v);
        // tufted: the same with gold buttons in a diamond pattern and the folds between them
        BufferedImage tu = img(16);
        g = tu.createGraphics();
        g.drawImage(v, 0, 0, null);
        for (int[] b : new int[][]{{3, 3}, {11, 3}, {7, 7}, {3, 11}, {11, 11}, {15, 7}, {-1, 7}, {7, -1}, {7, 15}}) {
            px(g, 0x5a0a14, b[0] - 1, b[1], 3, 1);
            px(g, 0x5a0a14, b[0], b[1] - 1, 1, 3);
            px(g, 0xf2c94c, b[0], b[1], 1, 1);
        }
        g.dispose();
        t.put("velvet_tufted", tu);
        t.put("painting_royal", royal());
        t.put("painting_dice", dice());
        t.put("painting_sevens", sevens());
        t.put("painting_skyline", skyline());
        t.put("painting_chips", chips());
        t.put("painting_crown", crown());
        return t;
    }

    /** A royal flush fanned out on green felt. */
    private static BufferedImage royal() {
        BufferedImage im = img(64);
        Graphics2D g = im.createGraphics();
        px(g, 0x0e5a32, 0, 0, 64, 64);
        for (int y = 0; y < 64; y += 2) for (int x = (y / 2) % 2; x < 64; x += 2) px(g, 0x0c5230, x, y, 1, 1);
        String[] ranks = {"10", "J", "Q", "K", "A"};
        for (int i = 0; i < 5; i++) {
            int x = 6 + i * 10, y = 14 + Math.abs(2 - i) * 3;
            px(g, 0x1a1a1a, x - 1, y - 1, 16, 24);
            px(g, 0xfaf6ea, x, y, 14, 22);
            px(g, 0xd42424, x + 2, y + 2, 2, 2);
            heart(g, x + 5, y + 9, 0xd42424);
            g.setColor(new java.awt.Color(0xd42424));
            g.setFont(new java.awt.Font("Monospaced", java.awt.Font.BOLD, 7));
            g.drawString(ranks[i], x + 1, y + 20);
        }
        px(g, 0xd4af37, 0, 0, 64, 2);
        px(g, 0xd4af37, 0, 62, 64, 2);
        g.dispose();
        return im;
    }

    private static void heart(Graphics2D g, int x, int y, int c) {
        px(g, c, x, y, 2, 1);
        px(g, c, x + 3, y, 2, 1);
        px(g, c, x - 1, y + 1, 7, 2);
        px(g, c, x, y + 3, 5, 1);
        px(g, c, x + 1, y + 4, 3, 1);
        px(g, c, x + 2, y + 5, 1, 1);
    }

    /** Two dice rolling under a spotlight on a dark red cloth. */
    private static BufferedImage dice() {
        BufferedImage im = img(64);
        Graphics2D g = im.createGraphics();
        for (int y = 0; y < 64; y++) for (int x = 0; x < 64; x++) {
            double d = Math.hypot(x - 32, y - 30) / 40.0;
            int r = (int) (0x80 * (1 - d * 0.7)), gg = (int) (0x10 * (1 - d * 0.5));
            px(g, (Math.max(20, r) << 16) | (Math.max(4, gg) << 8) | 0x18, x, y, 1, 1);
        }
        die(g, 10, 22, 18, new double[][]{{0.25, 0.25}, {0.75, 0.25}, {0.5, 0.5}, {0.25, 0.75}, {0.75, 0.75}});
        die(g, 36, 16, 18, new double[][]{{0.25, 0.25}, {0.75, 0.25}, {0.25, 0.5}, {0.75, 0.5}, {0.25, 0.75}, {0.75, 0.75}});
        px(g, 0x2a0a0a, 12, 41, 18, 2);
        px(g, 0x2a0a0a, 38, 35, 18, 2);
        g.dispose();
        return im;
    }

    private static void die(Graphics2D g, int x, int y, int s, double[][] pips) {
        px(g, 0xb8b0a0, x + 1, y + 1, s, s);
        px(g, 0xfaf6ea, x, y, s, s);
        px(g, 0xe8e2d4, x + s - 2, y, 2, s);
        px(g, 0xe8e2d4, x, y + s - 2, s, 2);
        for (double[] p : pips) px(g, 0x1a1a1a, x + (int) (p[0] * s) - 1, y + (int) (p[1] * s) - 1, 3, 3);
    }

    /** Three slot reels showing 7 7 7 in a gold machine front, lights round it. */
    private static BufferedImage sevens() {
        BufferedImage im = img(64);
        Graphics2D g = im.createGraphics();
        px(g, 0x1a0a2a, 0, 0, 64, 64);
        px(g, 0xd4af37, 4, 14, 56, 36);
        px(g, 0x8a6a1a, 6, 16, 52, 32);
        for (int i = 0; i < 3; i++) {
            int x = 8 + i * 17;
            px(g, 0xfaf6ea, x, 18, 14, 28);
            px(g, 0xd8d0c0, x, 18, 14, 3);
            px(g, 0xd8d0c0, x, 43, 14, 3);
            px(g, 0xd42424, x + 3, 24, 9, 3);
            for (int k = 0; k < 13; k++) px(g, 0xd42424, x + 10 - k / 2, 27 + k, 3, 1);
        }
        for (int i = 0; i < 64; i += 6) {
            px(g, i % 12 == 0 ? 0xffe066 : 0xff5fd2, i + 1, 6, 3, 3);
            px(g, i % 12 == 0 ? 0xff5fd2 : 0xffe066, i + 1, 55, 3, 3);
        }
        g.dispose();
        return im;
    }

    /** A city of casinos at night: a deep sky with stars, towers with lit windows, a pink neon sign. */
    private static BufferedImage skyline() {
        BufferedImage im = img(64);
        Graphics2D g = im.createGraphics();
        for (int y = 0; y < 64; y++) {
            int c = y < 40 ? (0x0a << 16) | ((0x10 + y / 2) << 8) | (0x30 + y * 2) : 0x120a20;
            px(g, c, 0, y, 64, 1);
        }
        java.util.Random r = new java.util.Random(7);
        for (int i = 0; i < 26; i++) px(g, 0xf0f0ff, r.nextInt(64), r.nextInt(30), 1, 1);
        px(g, 0xf4f0d0, 48, 6, 6, 6);
        px(g, 0x0a1230, 50, 6, 4, 4);
        int[][] towers = {{2, 34, 9}, {12, 22, 8}, {21, 30, 7}, {29, 14, 10}, {40, 26, 8}, {49, 32, 7}, {57, 20, 7}};
        for (int[] t : towers) {
            px(g, 0x1c1430, t[0], t[1], t[2], 64 - t[1]);
            for (int y = t[1] + 2; y < 60; y += 3) for (int x = t[0] + 1; x < t[0] + t[2] - 1; x += 2)
                if (r.nextInt(3) > 0) px(g, r.nextInt(5) == 0 ? 0xff9a3c : 0xffe08a, x, y, 1, 1);
        }
        px(g, 0x29d0ff, 30, 11, 8, 1);
        for (int x = 26; x < 42; x++) if (x % 2 == 0) px(g, 0xff5fd2, x, 9, 1, 1);
        px(g, 0x2a1a3a, 0, 60, 64, 4);
        g.dispose();
        return im;
    }

    /** Stacks of chips in four colours on felt. */
    private static BufferedImage chips() {
        BufferedImage im = img(64);
        Graphics2D g = im.createGraphics();
        px(g, 0x0e4a2a, 0, 0, 64, 64);
        int[] cols = {0xd42424, 0x2a56d8, 0xf2c430, 0x1a1a1a, 0xf0f0f0};
        int[][] stacks = {{6, 40, 7}, {20, 44, 10}, {34, 38, 6}, {46, 46, 12}, {13, 22, 4}, {38, 18, 5}};
        for (int s = 0; s < stacks.length; s++) {
            int c = cols[s % cols.length];
            for (int k = 0; k < stacks[s][2]; k++) {
                int y = stacks[s][1] - k * 3;
                px(g, darker(c), stacks[s][0], y + 1, 12, 2);
                px(g, c, stacks[s][0], y, 12, 2);
                px(g, 0xffffff, stacks[s][0] + 2 + (k % 3) * 3, y, 2, 1);
            }
        }
        g.dispose();
        return im;
    }

    private static int darker(int rgb) {
        int r = (rgb >> 16 & 255) * 2 / 3, g = (rgb >> 8 & 255) * 2 / 3, b = (rgb & 255) * 2 / 3;
        return r << 16 | g << 8 | b;
    }

    /** A gold crown with red jewels on deep purple velvet, rays behind it. */
    private static BufferedImage crown() {
        BufferedImage im = img(64);
        Graphics2D g = im.createGraphics();
        px(g, 0x2a0a3a, 0, 0, 64, 64);
        for (int i = 0; i < 16; i++) {
            double a = i * Math.PI / 8;
            for (int k = 8; k < 40; k++) px(g, i % 2 == 0 ? 0x3a1450 : 0x32104a, 32 + (int) (Math.cos(a) * k), 30 + (int) (Math.sin(a) * k), 1, 1);
        }
        px(g, 0xd4af37, 14, 34, 36, 10);
        px(g, 0xb08a20, 14, 42, 36, 2);
        for (int[] p : new int[][]{{14, 18}, {23, 24}, {32, 14}, {41, 24}, {50, 18}}) {
            for (int y = p[1]; y < 34; y++) {
                int w = Math.max(1, (y - p[1]) / 2);
                px(g, 0xd4af37, p[0] - w / 2 - (p[0] == 14 ? 0 : 0), y, w + 2, 1);
            }
            px(g, 0xfaf0a0, p[0], p[1] - 2, 2, 2);
        }
        for (int x = 18; x < 48; x += 8) px(g, 0xd42424, x, 37, 3, 3);
        px(g, 0x2a56d8, 31, 37, 3, 3);
        g.dispose();
        return im;
    }
}
