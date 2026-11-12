package eu.theredline.core;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 3D casino furniture for the resource pack: three slot machine cabinets, a roulette table and a
 * blackjack table, with hand-drawn pixel-art textures (screens, felt layouts, cards, chips).
 * Model space: 16 units = one block; the front of a slot machine is south (+z).
 * Shown in the casino by ItemDisplay entities (see Casino), so nothing here is a real block.
 */
public final class CasinoModels {
    private CasinoModels() {}

    // ---------------------------------------------------------------- model builder

    private record Box(double x1, double y1, double z1, double x2, double y2, double z2, String tex, Map<String, String> faces) {}

    static final class Model {
        final List<Box> boxes = new ArrayList<>();

        Model box(double x1, double y1, double z1, double x2, double y2, double z2, String tex) {
            boxes.add(new Box(x1, y1, z1, x2, y2, z2, tex, Map.of()));
            return this;
        }

        /** A box with some faces in another texture, e.g. "south", "screen". */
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
            keys.forEach((tex, k) -> sb.append('"').append(k).append("\":\"").append(path(tex)).append("\","));
            sb.append("\"particle\":\"").append(path(boxes.get(0).tex)).append("\"},\"elements\":[");
            for (int i = 0; i < boxes.size(); i++) {
                Box b = boxes.get(i);
                if (i > 0) sb.append(',');
                sb.append(String.format(java.util.Locale.ROOT, "{\"from\":[%.2f,%.2f,%.2f],\"to\":[%.2f,%.2f,%.2f],\"faces\":{", b.x1, b.y1, b.z1, b.x2, b.y2, b.z2));
                String[] names = {"north", "south", "east", "west", "up", "down"};
                for (int f = 0; f < names.length; f++) {
                    String tex = b.faces.getOrDefault(names[f], b.tex);
                    double w = f < 2 || f >= 4 ? b.x2 - b.x1 : b.z2 - b.z1;
                    double h = f < 4 ? b.y2 - b.y1 : b.z2 - b.z1;
                    String uv = custom(tex) ? "0,0,16,16" : String.format(java.util.Locale.ROOT, "0,0,%.2f,%.2f", Math.min(16, w), Math.min(16, h));
                    if (tex.startsWith("felt:")) uv = tex.substring(5, tex.indexOf('|'));
                    if (f > 0) sb.append(',');
                    sb.append('"').append(names[f]).append("\":{\"uv\":[").append(uv).append("],\"texture\":\"#").append(keys.get(tex)).append("\"}");
                }
                sb.append("}}");
            }
            sb.append("],\"display\":{\"fixed\":{\"rotation\":[0,0,0],\"translation\":[0,0,0],\"scale\":[1,1,1]}}}");
            return sb.toString();
        }
    }

    private static boolean custom(String tex) {
        return !tex.startsWith("block/");
    }

    private static String path(String tex) {
        if (tex.startsWith("block/")) return "minecraft:" + tex;
        if (tex.startsWith("felt:")) tex = tex.substring(tex.indexOf('|') + 1);
        return "rlgmng:block/casino/" + tex;
    }

    // ---------------------------------------------------------------- the models

    /** id -> model json. */
    public static Map<String, String> models() {
        Map<String, String> out = new LinkedHashMap<>();
        for (String c : new String[]{"purple", "red", "pink"}) out.put("casino_slot_" + c, slot(c).json());
        out.put("casino_roulette", roulette().json());
        // the roulette's turning wheel (a flat disc, numbers painted on) and its ball
        out.put("casino_rwheel", roundWheel().json());
        // a little round ball: a cube with its edges cut off
        out.put("casino_ball", new Model().box(7.4, 7, 7.4, 8.6, 9, 8.6, "block/white_concrete").box(7, 7.4, 7.4, 9, 8.6, 8.6, "block/white_concrete")
                .box(7.4, 7.4, 7, 8.6, 8.6, 9, "block/white_concrete").json());
        out.put("casino_blackjack", blackjack().json());
        out.put("casino_wheel", wheel().json());
        out.put("casino_wheel_stand", wheelStand().json());
        // chairs, stools and paintings
        out.putAll(CasinoDecor.models());
        return out;
    }

    /**
     * The wheel of fortune's segments, clockwise from the top as seen from the front (south). The same
     * read backwards from the top (palindrome), so the wheel lands on the right prize whichever way the
     * game turns it. Every prize of the casino's wheel is on it at least once.
     */
    public static final int[] WHEEL = {1000, 10, 25, 10, 50, 10, 100, 10, 25, 10, 50, 25, 250, 25, 50, 10, 25, 10, 100, 10, 50, 10, 25, 10};

    /** The wheel itself (it turns): a disc in the x/y plane, its painted face to the south, a gold hub on both sides. */
    private static Model wheel() {
        String gold = "block/gold_block";
        Model m = new Model();
        m.box(0, 0, 7, 16, 16, 9, "wheel_clear", "south", "wheel_face", "north", "wheel_face");
        m.box(6.5, 6.5, 9, 9.5, 9.5, 9.8, gold);
        m.box(6.5, 6.5, 6.2, 9.5, 9.5, 7, gold);
        return m;
    }

    /** What the wheel stands in: a plinth, two posts with lamps, the axle behind it and the pointer on top. */
    private static Model wheelStand() {
        String stone = "block/polished_blackstone", gold = "block/gold_block", wood = "block/dark_oak_planks", lamp = "block/sea_lantern";
        Model m = new Model();
        m.box(-3, -3, 3, 19, -1.5, 13, stone);
        m.box(-2, -1.5, 4, 18, -1, 12, gold);
        m.box(-2.5, -1, 6.5, -0.5, 9, 9.5, wood);
        m.box(16.5, -1, 6.5, 18.5, 9, 9.5, wood);
        m.box(-3, 9, 6, 0, 11, 10, lamp);
        m.box(16, 9, 6, 19, 11, 10, lamp);
        m.box(-0.5, 7.5, 9.2, 16.5, 8.5, 10.2, gold);
        // the pointer: a gold frame with a red tip reaching into the rim
        m.box(6.5, 16.2, 7.2, 9.5, 19, 9.6, gold);
        m.box(7.25, 14.8, 7.4, 8.75, 16.2, 9.4, "block/red_concrete");
        return m;
    }

    /** A cabinet like the arcade ones: base, pedestal, button shelf, tilted screen with bezels, LED cap. */
    private static Model slot(String c) {
        String cab = "cabinet", led = "led_" + c, bezel = "bezel_" + c;
        Model m = new Model();
        m.box(0, 0, 0, 16, 2, 16, cab, "up", "cabinet_top");
        m.box(2, 2, 2, 14, 11, 12, cab, "south", "cabinet_panel");
        m.box(3, 2, 0, 13, 28, 4, cab);
        m.box(1, 11, 3, 15, 13, 16, cab, "up", "panel_" + c, "south", led, "east", led, "west", led);
        m.box(2, 13, 4, 14, 27, 10, cab);
        m.box(2.5, 13.5, 10, 13.5, 26.5, 11, bezel, "south", "screen_" + c);
        m.box(1, 13, 9, 2.5, 27, 12.5, bezel);
        m.box(13.5, 13, 9, 15, 27, 12.5, bezel);
        m.box(2.5, 26, 9, 13.5, 27, 12, bezel);
        m.box(0, 27, 0, 16, 30, 16, cab, "up", "cabinet_top", "south", led, "east", led, "west", led, "north", led);
        return m;
    }

    /**
     * The turning wheel, round: a wooden base built up row by row along a circle (no square edges), the disc with
     * its pockets on top (its corners are see-through).
     */
    private static Model roundWheel() {
        Model m = new Model();
        for (int z = 0; z < 16; z++) {
            double dz = z + 0.5 - 8, hw = Math.sqrt(Math.max(0, 64 - dz * dz));
            if (hw < 0.5) continue;
            m.box(8 - hw, 0, z, 8 + hw, 0.9, z + 1, "block/dark_oak_planks");
        }
        m.box(0, 0.95, 0, 16, 0.95, 16, "roulette_disc");
        return m;
    }

    /** Roulette: a long green table (x -8..24) with the betting layout and a wheel bowl with a spindle. */
    private static Model roulette() {
        String wood = "block/dark_oak_planks", gold = "block/gold_block", leg = "block/stripped_dark_oak_log";
        Model m = new Model();
        for (double[] l : new double[][]{{-5, 2}, {-5, 12}, {19, 2}, {19, 12}}) m.box(l[0], 0, l[1], l[0] + 2, 9, l[1] + 2, leg);
        m.box(-8, 9, 0, 24, 12, 16, wood);
        m.box(-7, 12, 1, 23, 12.4, 15, wood, "up", "felt:0,0,16,8|roulette_felt");
        m.box(-8, 12, 0, 24, 13.5, 1, wood, "up", gold);
        m.box(-8, 12, 15, 24, 13.5, 16, wood, "up", gold);
        m.box(-8, 12, 1, -7, 13.5, 15, wood, "up", gold);
        m.box(23, 12, 1, 24, 13.5, 15, wood, "up", gold);
        m.box(-2, 12.4, 2, 0, 14, 4, "chip_red");
        m.box(0.5, 12.4, 2.3, 2.5, 13.4, 4.3, "chip_blue");
        m.box(5, 12.4, 11, 7, 13.8, 13, "chip_yellow");
        m.box(9, 12.4, 4, 11, 12.9, 6, "chip_purple");
        return m;
    }

    /** Blackjack: a rounded green table (x -4..20, z -16..32) on two pedestals, with cards and chip stacks. */
    private static Model blackjack() {
        String wood = "block/dark_oak_planks", rim = "block/stripped_dark_oak_log";
        Model m = new Model();
        m.box(5, 0, -8, 11, 1, -2, wood).box(6, 1, -6, 10, 9, -4, rim);
        m.box(5, 0, 18, 11, 1, 24, wood).box(6, 1, 20, 10, 9, 22, rim);
        m.box(-2, 9, -16, 18, 12, 32, wood);
        m.box(-4, 9, -12, 20, 12, 28, wood);
        m.box(-1, 12, -14, 17, 12.4, 30, wood, "up", "felt:0,0,16,16|bj_felt");
        m.box(-2, 12, -16, 18, 13.5, -14.5, rim).box(-2, 12, 30.5, 18, 13.5, 32, rim);
        m.box(-4, 12, -12, -2.5, 13.5, 28, rim).box(18.5, 12, -12, 20, 13.5, 28, rim);
        m.box(-2.5, 12, -14.5, -1, 13.5, -12, rim).box(17, 12, -14.5, 18.5, 13.5, -12, rim);
        m.box(-2.5, 12, 28, -1, 13.5, 30.5, rim).box(17, 12, 28, 18.5, 13.5, 30.5, rim);
        m.box(4, 12.4, 5, 7.5, 12.7, 10, "card_a");
        m.box(8, 12.4, 5.5, 11.5, 12.7, 10.5, "card_k");
        m.box(10, 12.4, 16, 13.5, 12.7, 21, "card_back");
        m.box(1, 12.4, 0, 3.5, 14.2, 2.5, "chip_red");
        m.box(1.2, 12.4, 3, 3.7, 13.4, 5.5, "chip_white");
        m.box(13, 12.4, 22, 15.5, 13.8, 24.5, "chip_blue");
        return m;
    }

    // ---------------------------------------------------------------- textures

    private static BufferedImage img(int s) {
        return new BufferedImage(s, s, BufferedImage.TYPE_INT_ARGB);
    }

    private static void px(Graphics2D g, int rgb, int x, int y, int w, int h) {
        g.setColor(new Color(rgb));
        g.fillRect(x, y, w, h);
    }

    /** texture name -> png. */
    public static Map<String, BufferedImage> textures() {
        Map<String, BufferedImage> t = new LinkedHashMap<>();
        // cabinet metal: slate with a lighter frame and inset panel lines
        BufferedImage cab = img(16);
        Graphics2D g = cab.createGraphics();
        px(g, 0x2f3c42, 0, 0, 16, 16);
        px(g, 0x45565e, 0, 0, 16, 1);
        px(g, 0x45565e, 0, 0, 1, 16);
        px(g, 0x1f282c, 15, 0, 1, 16);
        px(g, 0x1f282c, 0, 15, 16, 1);
        px(g, 0x3a4a51, 3, 3, 10, 10);
        px(g, 0x26323a, 4, 4, 8, 8);
        g.dispose();
        t.put("cabinet", cab);
        BufferedImage top = img(16);
        g = top.createGraphics();
        px(g, 0x33424a, 0, 0, 16, 16);
        px(g, 0x4b5d66, 1, 1, 14, 1);
        px(g, 0x4b5d66, 1, 1, 1, 14);
        px(g, 0x253038, 2, 2, 12, 12);
        px(g, 0x3d4d55, 4, 4, 8, 8);
        g.dispose();
        t.put("cabinet_top", top);
        BufferedImage panel = img(16);
        g = panel.createGraphics();
        px(g, 0x2f3c42, 0, 0, 16, 16);
        px(g, 0x1e2a30, 2, 2, 12, 12);
        px(g, 0x111111, 6, 5, 4, 7);
        g.dispose();
        t.put("cabinet_panel", panel);

        Object[][] themes = {
                {"purple", 0x5b2ab8, 0x2a56d8, 0x8a40e0, 0xff7ad9, 0x9cff4a},
                {"red", 0xd42424, 0xf0c020, 0xc81818, 0xf2c430, 0x44c8ff},
                {"pink", 0xf0306a, 0xf0f0f0, 0xe0285c, 0xff9fc6, 0x2ad070}};
        for (Object[] th : themes) {
            String n = (String) th[0];
            int a = (int) th[1], b = (int) th[2], bez = (int) th[3], hi = (int) th[4], acc = (int) th[5];
            BufferedImage led = img(16);
            g = led.createGraphics();
            px(g, 0x1c2428, 0, 0, 16, 16);
            for (int i = 0; i < 8; i++) px(g, i % 2 == 0 ? a : b, i * 2, 5, 1, 6);
            g.dispose();
            t.put("led_" + n, led);
            BufferedImage bz = img(16);
            g = bz.createGraphics();
            px(g, bez, 0, 0, 16, 16);
            px(g, hi, 0, 0, 2, 16);
            px(g, darker(bez), 13, 0, 3, 16);
            g.dispose();
            t.put("bezel_" + n, bz);
            BufferedImage pn = img(16);
            g = pn.createGraphics();
            px(g, 0x26323a, 0, 0, 16, 16);
            px(g, 0xf2c430, 2, 4, 4, 3);
            px(g, 0xd42424, 7, 4, 3, 3);
            px(g, 0x2a56d8, 11, 4, 3, 3);
            px(g, 0xe8e8e8, 2, 10, 12, 2);
            g.dispose();
            t.put("panel_" + n, pn);
            t.put("screen_" + n, screen(n, acc));
        }
        t.put("roulette_felt", rouletteFelt());
        t.put("roulette_wheel", rouletteWheel());
        t.put("roulette_disc", rouletteDisc());
        t.put("bj_felt", blackjackFelt());
        t.put("wheel_face", wheelFace());
        t.put("wheel_clear", img(16));
        t.put("card_a", card("A", 0xd42424, true));
        t.put("card_k", card("K", 0x202020, false));
        BufferedImage back = img(16);
        g = back.createGraphics();
        px(g, 0xffffff, 0, 0, 16, 16);
        px(g, 0xc81818, 1, 1, 14, 14);
        for (int i = 0; i < 16; i += 3) px(g, 0xe85050, 1 + (i % 14), 1, 1, 14);
        g.dispose();
        t.put("card_back", back);
        int[][] chips = {{0xd42424, 0}, {0x2a56d8, 1}, {0xf2c430, 2}, {0xa040e0, 3}, {0xf0f0f0, 4}};
        String[] chipNames = {"chip_red", "chip_blue", "chip_yellow", "chip_purple", "chip_white"};
        for (int i = 0; i < chips.length; i++) {
            BufferedImage c = img(16);
            g = c.createGraphics();
            px(g, chips[i][0], 0, 0, 16, 16);
            int stripe = chips[i][0] == 0xf0f0f0 ? 0xd42424 : 0xffffff;
            for (int k = 0; k < 16; k += 4) {
                px(g, stripe, k, 0, 2, 2);
                px(g, stripe, k, 14, 2, 2);
                px(g, stripe, 0, k, 2, 2);
                px(g, stripe, 14, k, 2, 2);
            }
            px(g, darker(chips[i][0]), 5, 5, 6, 6);
            g.dispose();
            t.put(chipNames[i], c);
        }
        t.putAll(CasinoDecor.textures());
        return t;
    }

    private static int prizeColour(int prize) {
        return switch (prize) {
            case 10 -> 0xb4b8c4;
            case 25 -> 0x52c43e;
            case 50 -> 0x3a9ee6;
            case 100 -> 0x9a48dc;
            case 250 -> 0xf0861a;
            default -> 0xf2c430;
        };
    }

    /** The painted face: gold rim with bulbs, coloured segments with their prize, a red hub with the R. */
    private static BufferedImage wheelFace() {
        int s = 256;
        double c = (s - 1) / 2.0, seg = 360.0 / WHEEL.length;
        BufferedImage w = img(s);
        for (int y = 0; y < s; y++) for (int x = 0; x < s; x++) {
            double dx = x - c, dy = y - c, r = Math.hypot(dx, dy);
            // clockwise from the top, in degrees, with segment i centred on i * seg
            double a = Math.floorMod((int) Math.round(Math.toDegrees(Math.atan2(dx, -dy)) * 10 + seg * 5), 3600) / 10.0;
            int i = (int) (a / seg) % WHEEL.length;
            double edge = Math.min(a - i * seg, (i + 1) * seg - a) * Math.PI / 180 * r;
            int col;
            if (r > 127.5) continue;
            else if (r > 116) col = 0xd4a017;
            else if (r > 113.4) col = 0x5a3a0a;
            else if (r > 33) col = edge < 1.4 ? 0xd4a017 : ((i & 1) == 0 ? prizeColour(WHEEL[i]) : darker(prizeColour(WHEEL[i])) + 0x101010);
            else if (r > 27) col = 0xd4a017;
            else col = 0x8a1010;
            w.setRGB(x, y, 0xff000000 + col);
        }
        Graphics2D g = w.createGraphics();
        g.setRenderingHint(java.awt.RenderingHints.KEY_TEXT_ANTIALIASING, java.awt.RenderingHints.VALUE_TEXT_ANTIALIAS_OFF);
        // bulbs on the rim, between the segments
        for (int i = 0; i < WHEEL.length; i++) {
            double ang = Math.toRadians(i * seg + seg / 2);
            int bx = (int) Math.round(c + Math.sin(ang) * 121.5), by = (int) Math.round(c - Math.cos(ang) * 121.5);
            g.setColor(new Color(i % 2 == 0 ? 0xfff6c0 : 0xffd060));
            g.fillOval(bx - 4, by - 4, 8, 8);
        }
        // the prizes, written along the radius
        g.setFont(new java.awt.Font(java.awt.Font.SANS_SERIF, java.awt.Font.BOLD, 17));
        for (int i = 0; i < WHEEL.length; i++) {
            java.awt.geom.AffineTransform keep = g.getTransform();
            g.translate(c + 0.5, c + 0.5);
            g.rotate(Math.toRadians(i * seg - 90));
            String text = String.valueOf(WHEEL[i]);
            int tw = g.getFontMetrics().stringWidth(text);
            int tx = 76 - tw / 2;
            g.setColor(new Color(0x2a1a00));
            g.drawString(text, tx + 1, 6 + 1);
            g.setColor(Color.WHITE);
            g.drawString(text, tx, 6);
            g.setTransform(keep);
        }
        // the R on the hub
        g.setFont(new java.awt.Font(java.awt.Font.SERIF, java.awt.Font.BOLD, 38));
        int rw = g.getFontMetrics().stringWidth("R");
        g.setColor(new Color(0x3a0606));
        g.drawString("R", (int) (c - rw / 2.0) + 1, (int) c + 13 + 1);
        g.setColor(new Color(0xf2c430));
        g.drawString("R", (int) (c - rw / 2.0), (int) c + 13);
        g.dispose();
        return w;
    }

    private static int darker(int rgb) {
        Color c = new Color(rgb);
        return new Color((int) (c.getRed() * 0.7), (int) (c.getGreen() * 0.7), (int) (c.getBlue() * 0.7)).getRGB() & 0xffffff;
    }

    /** The three screens: fruit reels, a lucky-8 keypad and a fortune wheel. */
    private static BufferedImage screen(String n, int acc) {
        BufferedImage s = img(32);
        Graphics2D g = s.createGraphics();
        switch (n) {
            case "purple" -> {
                px(g, 0xe0287a, 0, 0, 32, 14);
                px(g, 0x4a1a8a, 0, 0, 32, 2);
                px(g, 0xf0c090, 4, 3, 6, 7);
                px(g, 0x3a2010, 3, 2, 8, 3);
                px(g, 0x66d8ff, 18, 3, 10, 2);
                px(g, 0x66d8ff, 20, 7, 8, 2);
                px(g, 0x111111, 0, 14, 32, 4);
                for (int i = 0; i < 5; i++) px(g, acc, 2 + i * 6, 15, 4, 2);
                px(g, 0x0d0d14, 0, 18, 32, 14);
                for (int r = 0; r < 3; r++) for (int c = 0; c < 3; c++) {
                    px(g, 0xf4f4f4, 3 + c * 9, 19 + r * 4, 8, 3);
                    int[] sym = {0xd42424, 0x2a56d8, 0xf2c430, 0x9c40e0};
                    px(g, sym[(r + c) % 4], 6 + c * 9, 20 + r * 4, 2, 1);
                }
            }
            case "red" -> {
                px(g, 0x8a0e0e, 0, 0, 32, 32);
                px(g, 0xb81c1c, 2, 2, 28, 12);
                // a big yellow 8
                px(g, 0xf2c430, 12, 3, 8, 2);
                px(g, 0xf2c430, 12, 7, 8, 2);
                px(g, 0xf2c430, 12, 11, 8, 2);
                px(g, 0xf2c430, 11, 4, 2, 8);
                px(g, 0xf2c430, 19, 4, 2, 8);
                for (int r = 0; r < 4; r++) for (int c = 0; c < 4; c++)
                    px(g, (r + c) % 3 == 0 ? 0x2a56d8 : (r * c) % 4 == 1 ? acc : 0xf2c430, 4 + c * 6, 16 + r * 4, 5, 3);
            }
            default -> {
                px(g, 0xe8c8f0, 0, 0, 32, 12);
                px(g, 0x6a1a3a, 4, 2, 24, 3);
                px(g, 0xd42456, 10, 6, 12, 2);
                px(g, 0xd42456, 13, 8, 6, 2);
                px(g, 0xf0306a, 0, 12, 32, 2);
                px(g, acc, 0, 14, 32, 18);
                // a fortune wheel: eight wedges around a gold hub
                for (int y = 0; y < 16; y++) for (int x = 0; x < 16; x++) {
                    double dx = x - 7.5, dy = y - 7.5, d = Math.hypot(dx, dy);
                    if (d > 7.5) continue;
                    int wedge = (int) Math.floor((Math.atan2(dy, dx) + Math.PI) / (Math.PI / 4)) % 8;
                    int col = d < 2 ? 0xf2c430 : d > 6.8 ? 0x5a0a20 : (wedge % 2 == 0 ? 0xd42456 : 0xf2c430);
                    s.setRGB(8 + x, 15 + y, 0xff000000 | col);
                }
            }
        }
        g.dispose();
        return s;
    }

    /** The betting layout: zero, two rows of red and black numbers and the dozen boxes underneath (top half of a 64px texture). */
    private static BufferedImage rouletteFelt() {
        BufferedImage f = img(64);
        Graphics2D g = f.createGraphics();
        px(g, 0x1f8a2e, 0, 0, 64, 64);
        px(g, 0x23a035, 0, 0, 64, 32);
        int[] reds = {1, 3, 5, 7, 9, 12, 14, 16, 18, 19, 21, 23};
        java.util.Set<Integer> red = new java.util.HashSet<>();
        for (int r : reds) red.add(r);
        px(g, 0xffffff, 3, 6, 6, 14);
        px(g, 0x1f8a2e, 4, 7, 4, 12);
        for (int c = 0; c < 12; c++) for (int r = 0; r < 2; r++) {
            int n = c * 2 + r + 1;
            int x = 10 + c * 4, y = 6 + r * 7;
            px(g, 0xffffff, x, y, 4, 7);
            px(g, red.contains(n) ? 0xd42424 : 0x262626, x + 1, y + 1, 3, 6);
        }
        for (int d = 0; d < 3; d++) {
            px(g, 0xffffff, 10 + d * 16, 21, 16, 5);
            px(g, 0x23a035, 11 + d * 16, 22, 15, 3);
        }
        g.dispose();
        return f;
    }

    /** The European wheel's order clockwise from the top (as the casino's game uses it). */
    static final int[] POCKETS = {0, 32, 15, 19, 4, 21, 2, 25, 17, 34, 6, 27, 13, 36, 11, 30, 8, 23, 10, 5, 24, 16, 33, 1, 20, 14, 31, 9, 22, 18, 29, 7, 28, 12, 35, 3, 26};
    static final java.util.Set<Integer> RED = java.util.Set.of(1, 3, 5, 7, 9, 12, 14, 16, 18, 19, 21, 23, 25, 27, 30, 32, 34, 36);

    /**
     * The real wheel seen from above (256 x 256): a wooden rim, the numbers on red / black / green, the pockets
     * with gold frets, the wooden cone and the gold turret. Pocket k sits at angle -90° + k * 360/37 (image
     * x right, y down), the same as the game computes where the ball lands.
     */
    private static BufferedImage rouletteDisc() {
        int size = 256;
        double c = size / 2.0;
        BufferedImage im = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = im.createGraphics();
        g.setRenderingHint(java.awt.RenderingHints.KEY_ANTIALIASING, java.awt.RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(java.awt.RenderingHints.KEY_TEXT_ANTIALIASING, java.awt.RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        double seg = 360.0 / POCKETS.length;
        java.util.function.BiConsumer<Double, java.awt.Color> disc = (r, col) -> {
            g.setColor(col);
            g.fill(new java.awt.geom.Ellipse2D.Double(c - r, c - r, 2 * r, 2 * r));
        };
        disc.accept(c, new java.awt.Color(0x3a2412));
        disc.accept(c * 0.95, new java.awt.Color(0xc9a227));
        disc.accept(c * 0.94, new java.awt.Color(0x2a1a0c));
        for (int k = 0; k < POCKETS.length; k++) {
            int n = POCKETS[k];
            java.awt.Color col = n == 0 ? new java.awt.Color(0x1f8a2e) : RED.contains(n) ? new java.awt.Color(0xc81e1e) : new java.awt.Color(0x1b1b1b);
            // java's arcs run counter-clockwise from 3 o'clock; our pockets clockwise from 12
            double start = -(-90 + k * seg) - seg / 2;
            g.setColor(col);
            g.fill(new java.awt.geom.Arc2D.Double(c - c * 0.92, c - c * 0.92, c * 1.84, c * 1.84, start, seg, java.awt.geom.Arc2D.PIE));
            g.setColor(col.darker());
            g.fill(new java.awt.geom.Arc2D.Double(c - c * 0.72, c - c * 0.72, c * 1.44, c * 1.44, start, seg, java.awt.geom.Arc2D.PIE));
        }
        // gold frets between the pockets
        g.setColor(new java.awt.Color(0xe0b83a));
        g.setStroke(new java.awt.BasicStroke(1.6f));
        for (int k = 0; k < POCKETS.length; k++) {
            double a = Math.toRadians(-90 + (k + 0.5) * seg);
            g.draw(new java.awt.geom.Line2D.Double(c + Math.cos(a) * c * 0.56, c + Math.sin(a) * c * 0.56, c + Math.cos(a) * c * 0.92, c + Math.sin(a) * c * 0.92));
        }
        g.setStroke(new java.awt.BasicStroke(1.4f));
        g.draw(new java.awt.geom.Ellipse2D.Double(c - c * 0.72, c - c * 0.72, c * 1.44, c * 1.44));
        // the numbers, upright when read from outside
        g.setFont(new java.awt.Font("SansSerif", java.awt.Font.BOLD, 13));
        g.setColor(java.awt.Color.WHITE);
        for (int k = 0; k < POCKETS.length; k++) {
            double a = Math.toRadians(-90 + k * seg);
            java.awt.geom.AffineTransform old = g.getTransform();
            g.rotate(a + Math.PI / 2, c, c);
            String t = String.valueOf(POCKETS[k]);
            int w = g.getFontMetrics().stringWidth(t);
            g.drawString(t, (float) (c - w / 2.0), (float) (c - c * 0.80 + 5));
            g.setTransform(old);
        }
        // the cone: wood, gold diamonds, the turret
        disc.accept(c * 0.56, new java.awt.Color(0x6a4220));
        disc.accept(c * 0.50, new java.awt.Color(0x7d5028));
        g.setColor(new java.awt.Color(0xe0b83a));
        for (int k = 0; k < 8; k++) {
            double a = Math.toRadians(k * 45);
            double x = c + Math.cos(a) * c * 0.38, y = c + Math.sin(a) * c * 0.38;
            g.fill(new java.awt.Polygon(new int[]{(int) x, (int) (x + 4), (int) x, (int) (x - 4)}, new int[]{(int) (y - 6), (int) y, (int) (y + 6), (int) y}, 4));
        }
        g.setStroke(new java.awt.BasicStroke(3f));
        for (int k = 0; k < 4; k++) {
            double a = Math.toRadians(k * 90 + 45);
            g.draw(new java.awt.geom.Line2D.Double(c, c, c + Math.cos(a) * c * 0.30, c + Math.sin(a) * c * 0.30));
        }
        disc.accept(c * 0.12, new java.awt.Color(0xc9a227));
        disc.accept(c * 0.06, new java.awt.Color(0xf2d36a));
        g.dispose();
        return im;
    }

    private static BufferedImage rouletteWheel() {
        BufferedImage w = img(32);
        for (int y = 0; y < 32; y++) for (int x = 0; x < 32; x++) {
            double dx = x - 15.5, dy = y - 15.5, d = Math.hypot(dx, dy);
            int col;
            if (d > 15.5) col = 0x3a2412;
            else if (d > 13.5) col = 0x5a3a1a;
            else if (d > 6) {
                int seg = (int) Math.floor((Math.atan2(dy, dx) + Math.PI) / (Math.PI * 2 / 18));
                col = seg == 0 ? 0x1f8a2e : seg % 2 == 0 ? 0xd42424 : 0x1a1a1a;
                if (d > 12.5) col = 0xd8d8d8;
            } else col = d < 2.5 ? 0xf2c430 : 0x6a4a22;
            w.setRGB(x, y, 0xff000000 | col);
        }
        return w;
    }

    private static BufferedImage blackjackFelt() {
        BufferedImage f = img(32);
        Graphics2D g = f.createGraphics();
        px(g, 0x2f7d2a, 0, 0, 32, 32);
        for (int i = 0; i < 32; i += 2) px(g, 0x358a2f, i, 0, 1, 32);
        // the dealer's arc and five card boxes for the players
        for (int x = 4; x < 28; x++) {
            int y = (int) Math.round(22 - Math.sqrt(Math.max(0, 144 - (x - 16) * (x - 16))) * 0.6);
            px(g, 0xe8e0a0, x, y, 1, 1);
        }
        for (int k = 0; k < 5; k++) {
            double a = Math.PI * (0.2 + k * 0.15);
            int x = (int) (16 - Math.cos(a) * 11), y = (int) (24 - Math.sin(a) * 4);
            px(g, 0xe8e0a0, x - 2, y - 3, 4, 1);
            px(g, 0xe8e0a0, x - 2, y + 2, 4, 1);
            px(g, 0xe8e0a0, x - 2, y - 3, 1, 6);
            px(g, 0xe8e0a0, x + 1, y - 3, 1, 6);
        }
        g.dispose();
        return f;
    }

    private static BufferedImage card(String rank, int color, boolean heart) {
        BufferedImage c = img(16);
        Graphics2D g = c.createGraphics();
        px(g, 0xffffff, 0, 0, 16, 16);
        px(g, 0xd0d0d0, 0, 15, 16, 1);
        px(g, color, 2, 2, 2, 4);
        if (rank.equals("A")) {
            px(g, color, 1, 2, 1, 4);
            px(g, color, 4, 2, 1, 4);
            px(g, color, 2, 1, 2, 1);
            px(g, color, 2, 3, 2, 1);
        } else {
            px(g, color, 4, 1, 1, 2);
            px(g, color, 4, 4, 1, 2);
        }
        // the suit in the middle
        if (heart) {
            px(g, color, 6, 6, 2, 2);
            px(g, color, 9, 6, 2, 2);
            px(g, color, 6, 8, 5, 2);
            px(g, color, 7, 10, 3, 1);
            px(g, color, 8, 11, 1, 1);
        } else {
            px(g, color, 8, 5, 1, 1);
            px(g, color, 7, 6, 3, 2);
            px(g, color, 6, 8, 5, 2);
            px(g, color, 8, 10, 1, 2);
        }
        g.dispose();
        return c;
    }
}
