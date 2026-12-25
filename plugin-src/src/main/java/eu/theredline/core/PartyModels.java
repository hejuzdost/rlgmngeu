package eu.theredline.core;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Models of the Party Games stadium and its arenas for the resource pack: sweets, balloons, moles, penguins, paint pots
 * and so on. Made of boxes with vanilla block textures; model space as in {@link DecorModels}: 16 units a block, the
 * base on y = 0, the middle at x/z = 8, the front to the south (+z).
 */
final class PartyModels {
    private PartyModels() {}

    private record Box(double[] a, double[] b, String tex, int axis, double angle, double[] pivot) {}

    private static final String WHITE = "white_concrete", BLACK = "black_concrete", RED = "red_concrete", BLUE = "blue_concrete", YELLOW = "yellow_concrete", LIME = "lime_concrete",
            PINK = "pink_concrete", ORANGE = "orange_concrete", CYAN = "light_blue_concrete", PURPLE = "purple_concrete", MAGENTA = "magenta_concrete", GRAY = "gray_concrete", SILVER = "light_gray_concrete",
            GOLD = "gold_block", LIGHT = "glowstone", WOOD = "spruce_planks", BROWN = "brown_wool", IRON = "iron_block";

    private static final class Model {
        final List<Box> boxes = new ArrayList<>();

        Model box(double x1, double y1, double z1, double x2, double y2, double z2, String tex) {
            boxes.add(new Box(new double[]{x1, y1, z1}, new double[]{x2, y2, z2}, tex, -1, 0, null));
            return this;
        }

        /** The same on both sides (x -> 16 - x). */
        Model pair(double x1, double y1, double z1, double x2, double y2, double z2, String tex) {
            return box(x1, y1, z1, x2, y2, z2, tex).box(16 - x2, y1, z1, 16 - x1, y2, z2, tex);
        }

        /** Turns the last box round an axis (0 x, 1 y, 2 z) at a point; the game takes steps of 22.5 up to 45. */
        Model turn(int axis, double angle, double px, double py, double pz) {
            Box b = boxes.removeLast();
            boxes.add(new Box(b.a, b.b, b.tex, axis, angle, new double[]{px, py, pz}));
            return this;
        }

        /** Something round standing up. */
        Model cyl(double cx, double cz, double r, double y1, double y2, String tex) {
            for (double[] k : ROUND) box(cx - r * k[0], y1, cz - r * k[1], cx + r * k[0], y2, cz + r * k[1], tex);
            return this;
        }

        /** Something round facing the front. */
        Model disc(double cx, double cy, double r, double z1, double z2, String tex) {
            for (double[] k : ROUND) box(cx - r * k[0], cy - r * k[1], z1, cx + r * k[0], cy + r * k[1], z2, tex);
            return this;
        }

        Model ball(double cx, double cy, double cz, double r, String tex) {
            return ball(cx, cy, cz, r, r, tex);
        }

        /** A ball, taller or flatter when {@code h} differs from {@code r}. */
        Model ball(double cx, double cy, double cz, double r, double h, String tex) {
            double a = 0.96, b = 0.8, c = 0.42;
            box(cx - r * a, cy - h * c, cz - r * c, cx + r * a, cy + h * c, cz + r * c, tex);
            box(cx - r * c, cy - h * a, cz - r * c, cx + r * c, cy + h * a, cz + r * c, tex);
            box(cx - r * c, cy - h * c, cz - r * a, cx + r * c, cy + h * c, cz + r * a, tex);
            box(cx - r * b, cy - h * b, cz - r * c * 0.9, cx + r * b, cy + h * b, cz + r * c * 0.9, tex);
            box(cx - r * b, cy - h * c * 0.9, cz - r * b, cx + r * b, cy + h * c * 0.9, cz + r * b, tex);
            box(cx - r * c * 0.9, cy - h * b, cz - r * b, cx + r * c * 0.9, cy + h * b, cz + r * b, tex);
            return box(cx - r * 0.68, cy - h * 0.68, cz - r * 0.68, cx + r * 0.68, cy + h * 0.68, cz + r * 0.68, tex);
        }
    }

    private static final double[][] ROUND = {{1, 0.3}, {0.9, 0.52}, {0.72, 0.72}, {0.52, 0.9}, {0.3, 1}};

    /** One balloon with its knot, a shine and the string down to (sx, 0, 8). */
    private static void balloon(Model m, double x, double y, double z, double r, String tex, double sx) {
        m.ball(x, y, z, r, r * 1.15, tex).box(x - 0.8, y - r * 1.3, z - 0.8, x + 0.8, y - r, z + 0.8, tex);
        m.box(x + r * 0.35, y + r * 0.35, z + r * 0.6, x + r * 0.6, y + r * 0.75, z + r * 0.82, WHITE);
        double top = y - r * 1.2;
        for (int i = 0; i < 4; i++) {
            double t = i / 4.0, px = sx + (x - sx) * (t + 0.125), pz = 8 + (z - 8) * (t + 0.125);
            m.box(px - 0.2, top * t, pz - 0.2, px + 0.2, top * (t + 0.27), pz + 0.2, "white_wool");
        }
    }

    static Map<String, String> all() {
        Map<String, Model> m = new LinkedHashMap<>();

        // ---- the stadium
        String[][] bunch = {{RED, YELLOW, CYAN}, {MAGENTA, LIME, ORANGE}, {PURPLE, WHITE, PINK}};
        for (int i = 0; i < 3; i++) {
            Model b = new Model();
            balloon(b, 2.5, 21, 6, 4.4, bunch[i][0], 8);
            balloon(b, 13, 23.5, 7, 4.6, bunch[i][1], 8);
            balloon(b, 8, 26.5, 11.5, 4.2, bunch[i][2], 8);
            m.put("party_balloons_" + i, b.box(6.5, 0, 6.5, 9.5, 2, 9.5, bunch[i][0]));
        }
        Model cake = new Model().cyl(8, 8, 15.5, 0, 1, WHITE).cyl(8, 8, 13.5, 1, 9, PINK).cyl(8, 8, 13.8, 8, 9.6, WHITE).cyl(8, 8, 9.5, 9.6, 16.5, WHITE).cyl(8, 8, 9.8, 15.5, 17.1, MAGENTA)
                .cyl(8, 8, 5.8, 17.1, 22.5, YELLOW).cyl(8, 8, 6.1, 21.6, 23, WHITE);
        for (int i = 0; i < 8; i++) {
            double a = Math.PI * i / 4, x = 8 + Math.cos(a) * 11.6, z = 8 + Math.sin(a) * 11.6;
            cake.ball(x, 10.6, z, 1.3, RED);
            double fx = 8 + Math.cos(a + 0.4) * 13.2, fz = 8 + Math.sin(a + 0.4) * 13.2;
            cake.box(fx - 1.3, 5.5 - i % 2 * 1.5, fz - 1.3, fx + 1.3, 9, fz + 1.3, WHITE);
        }
        for (double[] k : new double[][]{{5, 5}, {11, 5}, {8, 8}, {5, 11}, {11, 11}}) cake.box(k[0] - 0.5, 23, k[1] - 0.5, k[0] + 0.5, 27, k[1] + 0.5, k[0] == 8 ? RED : CYAN).box(k[0] - 0.4, 27, k[1] - 0.4, k[0] + 0.4, 28.6, k[1] + 0.4, LIGHT);
        m.put("party_cake", cake);
        Model speaker = new Model().box(2, 0, 3, 14, 26, 13, BLACK).box(1.6, 0, 2.8, 2.6, 26.4, 13.4, GRAY).box(13.4, 0, 2.8, 14.4, 26.4, 13.4, GRAY).box(1.6, 25.6, 2.8, 14.4, 26.6, 13.4, GRAY);
        speaker.disc(8, 8, 5, 13, 13.6, SILVER).disc(8, 8, 4.2, 13.1, 13.9, GRAY).disc(8, 8, 1.6, 13.2, 14.6, MAGENTA).disc(8, 19, 3.6, 13, 13.6, SILVER).disc(8, 19, 2.9, 13.1, 13.9, GRAY).disc(8, 19, 1.2, 13.2, 14.4, CYAN);
        m.put("party_speaker", speaker);
        Model corn = new Model().box(1, 5, 3, 15, 13, 13, RED).box(0.6, 12.4, 2.6, 15.4, 13.4, 13.4, GOLD).pair(1, 13, 3, 2, 25, 4, GOLD).pair(1, 13, 12, 2, 25, 13, GOLD).box(2, 13.4, 4, 14, 17.5, 12, "bone_block_side")
                .ball(5, 18, 7, 2, YELLOW).ball(9, 18.6, 9, 2.2, "bone_block_side").ball(11.5, 18, 6.5, 1.8, YELLOW).ball(7, 18.4, 10, 1.8, WHITE);
        for (int i = 0; i < 7; i++) corn.box(-1 + i * 2.57, 25, 1, -1 + (i + 1) * 2.57, 27, 15, i % 2 == 0 ? RED : WHITE).box(1 + i * 2, 27, 3, 1 + (i + 1) * 2, 29, 13, i % 2 == 0 ? RED : WHITE);
        for (double x : new double[]{0.2, 14.8}) for (double z : new double[]{4.5, 11.5}) corn.box(x, 0.4, z - 3.2, x + 1, 6.8, z + 3.2, BLACK).box(x - 0.1, 2.6, z - 1, x + 1.1, 4.6, z + 1, GOLD);
        for (int i = 0; i < 3; i++) corn.box(3 + i * 4, 6, 13, 5 + i * 4, 12, 13.2, WHITE);
        m.put("party_popcorn", corn);
        Model cannon = new Model().pair(2.5, 0, 4, 4.5, 8, 12, PURPLE).box(4, 1, 5, 12, 3, 11, PURPLE);
        for (int i = 0; i < 6; i++) cannon.box(4.5, 4 + i * 3, 4.5, 11.5, 7 + i * 3, 11.5, i % 2 == 0 ? MAGENTA : YELLOW).turn(0, 45, 8, 7, 8);
        cannon.box(4, 21.5, 4, 12, 23, 12, WHITE).turn(0, 45, 8, 7, 8);
        m.put("party_cannon", cannon);
        m.put("party_disco", mosaic(new Model().box(7.6, 15, 7.6, 8.4, 26, 8.4, GRAY).box(6.5, 14.4, 6.5, 9.5, 16, 9.5, GRAY)));
        Model air = new Model();
        // rings of silk, one colour over another
        String[] silk = {RED, YELLOW, RED, WHITE, RED, YELLOW, WHITE, RED, YELLOW, RED};
        for (int i = 0; i < silk.length; i++) {
            double y = 1 + i * 3.05, mid = (y + 1.5 - 17) / 15.4, rad = Math.max(3.4, 15.4 * Math.sqrt(Math.max(0, 1 - mid * mid)));
            air.cyl(8, 8, i < 4 ? Math.min(rad, 5 + i * 3.4) : rad, y, y + 3.05, silk[i]);
        }
        air.cyl(8, 8, 4.5, -1, 1, YELLOW);
        for (double x : new double[]{5, 10.6}) for (double z : new double[]{5, 10.6}) air.box(x, -9, z, x + 0.4, -1, z + 0.4, "stripped_oak_log");
        air.box(4, -15, 4, 12, -9.5, 12, "stripped_oak_log").box(3.6, -10, 3.6, 12.4, -9, 12.4, "dark_oak_planks").box(3.6, -15.5, 3.6, 12.4, -14.6, 12.4, "dark_oak_planks").box(7, -8, 7, 9, -5, 9, LIGHT);
        m.put("party_airballoon", air);
        Model podium = new Model().box(3, 0, 3, 13, 14, 13, GOLD).box(-9, 0, 3, 3, 10, 13, IRON).box(13, 0, 3, 25, 7, 13, "copper_block");
        podium.box(7.3, 4, 13, 8.7, 11, 13.4, WHITE).box(6, 8.5, 13, 7.3, 9.8, 13.4, WHITE).box(-5, 7, 13, -1, 8, 13.4, WHITE).box(-2, 5, 13, -1, 7, 13.4, WHITE).box(-5, 4.4, 13, -1, 5.4, 13.4, WHITE).box(-5, 2.6, 13, -4, 4.4, 13.4, WHITE).box(-5, 1.8, 13, -1, 2.8, 13.4, WHITE)
                .box(17, 5, 13, 21, 5.8, 13.4, WHITE).box(18, 3.3, 13, 21, 4.1, 13.4, WHITE).box(17, 1.4, 13, 21, 2.2, 13.4, WHITE).box(20.2, 1.4, 13, 21, 5.8, 13.4, WHITE);
        m.put("party_podium", podium);
        Model flood = new Model().box(5, 0, 5, 11, 1.5, 11, GRAY).box(7.2, 1.5, 7.2, 8.8, 24, 8.8, SILVER).box(-1, 23, 7, 17, 31, 9, GRAY);
        for (int i = 0; i < 4; i++) for (int j = 0; j < 2; j++) flood.box(i * 4 + 0.4, 23.8 + j * 3.6, 9, i * 4 + 3.6, 26.8 + j * 3.6, 9.8, "sea_lantern");
        m.put("party_floodlight", flood);
        Model board = new Model().pair(-10, 0, 7, -8.5, 8, 9, GRAY).box(-14, 8, 6.5, 30, 27, 9, BLACK).box(-14.6, 26.6, 6, 30.6, 28, 9.6, SILVER).box(-14.6, 7, 6, 30.6, 8.4, 9.6, SILVER)
                .box(-12, 10.5, 9, 6.5, 21, 9.4, RED).box(9.5, 10.5, 9, 28, 21, 9.4, BLUE).box(7.4, 12.4, 9, 8.6, 13.8, 9.6, YELLOW).box(7.4, 17, 9, 8.6, 18.4, 9.6, YELLOW).box(-12, 22.4, 9, 28, 25.4, 9.4, YELLOW);
        m.put("party_scoreboard", board);

        // ---- sweets
        String[][] lolly = {{RED, WHITE}, {MAGENTA, YELLOW}, {CYAN, WHITE}};
        for (int i = 0; i < 3; i++) {
            Model l = new Model().box(7.3, 0, 7.3, 8.7, 16, 8.7, WHITE);
            for (int k = 0; k < 4; k++) l.disc(8, 23, 8 - k * 2, 6.6 - k * 0.25, 9.4 + k * 0.25, lolly[i][k % 2]);
            m.put("party_lollipop_" + i, l);
        }
        Model ice = new Model();
        for (int i = 0; i < 6; i++) ice.cyl(8, 8, 1 + i * 0.8, i * 2.2, i * 2.2 + 2.2, "stripped_oak_log");
        ice.cyl(8, 8, 5.6, 12.6, 14, "stripped_oak_log").ball(5.4, 17, 8, 4.4, PINK).ball(10.8, 17, 8, 4.4, "brown_terracotta").ball(8, 22.4, 8, 4.4, WHITE).ball(8, 27.4, 8, 1.5, RED);
        m.put("party_icecream", ice);
        String[][] donut = {{"brown_terracotta", PINK}, {"terracotta", CYAN}};
        for (int i = 0; i < 2; i++) {
            Model d = new Model();
            for (int k = 0; k < 2; k++) {
                double z1 = k == 0 ? 5 : 9.4, z2 = k == 0 ? 10 : 11, in = k == 0 ? 0 : 0.7;
                String t = donut[i][k];
                d.box(4.4, 0 + in, z1, 11.6, 5 - in * 0.4, z2, t).box(4.4, 11 + in * 0.4, z1, 11.6, 16 - in, z2, t).box(0 + in, 4.4, z1, 5 - in * 0.4, 11.6, z2, t).box(11 + in * 0.4, 4.4, z1, 16 - in, 11.6, z2, t);
                for (double[] q : new double[][]{{4.7, 0.2}, {4.7, 11}}) d.box(q[0], q[1] + in, z1, 11.3, q[1] + 4.8 - in * 0.4, z2, t).turn(2, 45, 8, 8, 8);
                d.box(0.2 + in, 4.7, z1, 5 - in * 0.4, 11.3, z2, t).turn(2, 45, 8, 8, 8).box(11 + in * 0.4, 4.7, z1, 15.8 - in, 11.3, z2, t).turn(2, 45, 8, 8, 8);
            }
            double[][] crumbs = {{2.2, 7}, {4, 11.4}, {7, 13.2}, {11, 12.6}, {13, 9}, {12.6, 4.6}, {8.4, 2}, {4.4, 3.4}};
            String[] cs = {YELLOW, WHITE, LIME, RED, WHITE, YELLOW, PURPLE, LIME};
            for (int k = 0; k < 8; k++) d.box(crumbs[k][0], crumbs[k][1], 11, crumbs[k][0] + (k % 2 == 0 ? 1.6 : 0.6), crumbs[k][1] + (k % 2 == 0 ? 0.6 : 1.6), 11.4, cs[k]);
            m.put("party_donut_" + i, d);
        }
        for (String[] g : new String[][]{{"red", RED}, {"green", LIME}, {"yellow", YELLOW}}) {
            String t = g[1];
            m.put("party_bear_" + g[0], new Model().ball(8, 7, 8, 5.4, 6.4, t).ball(8, 16, 8, 4.6, 4.2, t).ball(4.6, 19.8, 8, 1.8, t).ball(11.4, 19.8, 8, 1.8, t).ball(4.8, 1.8, 11, 2.4, 2.2, t).ball(11.2, 1.8, 11, 2.4, 2.2, t)
                    .ball(3.2, 9, 11, 1.8, 2.4, t).ball(12.8, 9, 11, 1.8, 2.4, t).ball(8, 15, 12, 1.8, 1.4, t).box(7.4, 15.4, 13.4, 8.6, 16.2, 14, BLACK).pair(5.6, 17, 11.6, 6.6, 18, 12.4, BLACK));
        }
        Model cup = new Model().cyl(8, 8, 5, 0, 3, "red_terracotta").cyl(8, 8, 5.8, 3, 7, "red_terracotta").cyl(8, 8, 7.4, 7, 10, PINK).cyl(8, 8, 5.6, 10, 13, WHITE).cyl(8, 8, 3.6, 13, 15.6, PINK).ball(8, 17.4, 8, 2, RED);
        for (int i = 0; i < 8; i++) cup.box(8 + Math.cos(i * 0.785) * 5.6 - 0.5, 0.4, 8 + Math.sin(i * 0.785) * 5.6 - 0.5, 8 + Math.cos(i * 0.785) * 5.6 + 0.5, 7, 8 + Math.sin(i * 0.785) * 5.6 + 0.5, WHITE);
        m.put("party_cupcake", cup);

        // ---- the moles (and what else comes out of a hole)
        for (String[] g : new String[][]{{"mole", BROWN, "brown_terracotta"}, {"mole_gold", GOLD, "raw_gold_block"}}) {
            m.put("party_" + g[0], new Model().cyl(8, 8, 6.4, 0, 9, g[1]).cyl(8, 8, 5.6, 9, 12.5, g[1]).cyl(8, 8, 4, 12.5, 14, g[1]).cyl(8, 11, 4.4, 5.4, 9.4, g[2]).ball(8, 8.6, 15, 1.5, PINK)
                    .pair(4, 9.4, 13, 6.6, 12.2, 13.9, WHITE).pair(5, 9.8, 13.9, 6.4, 11.4, 14.3, BLACK).pair(5.2, 10.7, 14.3, 5.7, 11.2, 14.5, WHITE).box(6.9, 4, 14.4, 7.9, 6, 15.2, WHITE).box(8.1, 4, 14.4, 9.1, 6, 15.2, WHITE)
                    .pair(0.4, 2.6, 9, 3.4, 5, 14, PINK).pair(0.4, 2.8, 14, 1.1, 4.4, 15.2, WHITE).pair(1.6, 2.8, 14, 2.3, 4.4, 15.2, WHITE).pair(2.7, 2.8, 14, 3.4, 4.4, 15.2, WHITE));
        }
        m.put("party_mole_bomb", new Model().ball(8, 7, 8, 6.8, BLACK).cyl(8, 8, 2.4, 13, 15, GRAY).box(7.6, 15, 7.6, 8.4, 17.5, 8.4, "white_wool").box(8, 17, 7.6, 10, 17.8, 8.4, "white_wool").ball(10.6, 18, 8, 1.3, ORANGE).box(10.2, 17.6, 7.6, 11, 19.8, 8.4, YELLOW)
                .pair(3.6, 7.4, 13.4, 6.8, 9.8, 14.6, RED).pair(5, 7.8, 14.6, 6.4, 9, 15, YELLOW).box(3, 10, 13.2, 7, 11, 15, GRAY).turn(2, -22.5, 5, 10.5, 14).box(9, 10, 13.2, 13, 11, 15, GRAY).turn(2, 22.5, 11, 10.5, 14)
                .box(5, 3.6, 13.4, 11, 4.8, 14.4, WHITE));

        // ---- animals and toys
        m.put("party_penguin", new Model().ball(8, 7.5, 8, 5.6, 7.4, BLACK).ball(8, 6.8, 9.6, 4.6, 6, WHITE).ball(8, 16.6, 8, 4.4, BLACK).pair(4.6, 14.6, 11, 7.4, 18, 12.4, WHITE).pair(5.6, 16, 12.4, 6.8, 17.4, 12.8, BLACK)
                .box(6.4, 14, 12, 9.6, 15.4, 15.4, ORANGE).pair(3.4, 0, 8, 7, 1.2, 14, ORANGE).box(1, 4, 6, 2.4, 12, 10, BLACK).turn(2, -22.5, 2, 12, 8).box(13.6, 4, 6, 15, 12, 10, BLACK).turn(2, 22.5, 14, 12, 8)
                .box(3.4, 12, 3.6, 12.6, 13.6, 12.6, RED).box(9.4, 8.4, 12.2, 11.4, 12.4, 13.4, RED));
        m.put("party_duck", new Model().ball(8, 5.4, 6.6, 7.4, 5.4, YELLOW).ball(8, 13, 10.6, 4.6, YELLOW).box(5.6, 11, 14.6, 10.4, 12.6, 18, ORANGE).box(6, 12.6, 14.6, 10, 13.4, 17, ORANGE).pair(4.4, 13.4, 13.6, 6, 15.4, 14.6, BLACK).pair(4.7, 14.6, 14.6, 5.3, 15.2, 14.8, WHITE)
                .pair(0, 4.6, 2.6, 1.6, 8.6, 9.6, "yellow_wool").box(6, 7, -2.4, 10, 10, 1, YELLOW).box(6.6, 9.4, -3, 9.4, 11.6, -0.4, YELLOW));
        m.put("party_parrot", new Model().ball(8, 7, 7, 4, 5.4, RED).ball(8, 14, 8.4, 3.4, RED).box(6.8, 12.4, 11, 9.2, 15, 13.8, "bone_block_side").box(7, 11.4, 12.6, 9, 13, 14, GRAY).pair(4.6, 14, 9.6, 5.6, 15.4, 11, WHITE).pair(4.4, 14.4, 10, 4.7, 15, 10.6, BLACK)
                .pair(3, 4, 3, 4.6, 11, 9.6, CYAN).pair(2.8, 7, 4, 3.2, 10.6, 9, YELLOW).box(6.4, -4, 0.6, 9.6, 3.6, 3, BLUE).box(7, 16.8, 5, 9, 19, 9, YELLOW).pair(5.6, 0.6, 7.4, 6.8, 2.4, 9.6, GRAY));
        Model snake = new Model().ball(8, 8, 8, 8, 6.6, LIME).ball(8, 6.6, 14.6, 6, 4.6, LIME).box(3.4, 3.6, 13, 12.6, 4.8, 20.4, "pink_wool").pair(2, 11, 9, 6, 15.6, 13.6, WHITE).pair(3.2, 12, 13.6, 5, 14.6, 14.2, BLACK).pair(5.4, 7.8, 19.8, 6.4, 8.8, 20.6, BLACK)
                .box(7.4, 3.8, 20, 8.6, 4.6, 26, RED).box(5.8, 3.8, 25, 7.4, 4.6, 28, RED).box(8.6, 3.8, 25, 10.2, 4.6, 28, RED);
        for (int i = 0; i < 4; i++) snake.box(5.4 + i % 2, 14, 1 + i * 2.6, 10.6 - i % 2, 14.8 - i * 0.1, 2.8 + i * 2.6, "green_concrete");
        snake.ball(8, 7, 0, 6.6, 5.6, LIME).ball(8, 6, -7, 5.6, 5, "green_concrete").ball(8, 5, -13, 3, 4, LIME);
        m.put("party_snake", snake);
        Model ball = new Model().ball(8, 8, 8, 8, WHITE);
        for (double[] k : new double[][]{{8, 15.75, 8}, {8, 0.25, 8}, {15.75, 8, 8}, {0.25, 8, 8}, {8, 8, 15.75}, {8, 8, 0.25}}) ball.box(k[0] - (k[0] == 8 ? 2.2 : 0.3), k[1] - (k[1] == 8 ? 2.2 : 0.3), k[2] - (k[2] == 8 ? 2.2 : 0.3), k[0] + (k[0] == 8 ? 2.2 : 0.3), k[1] + (k[1] == 8 ? 2.2 : 0.3), k[2] + (k[2] == 8 ? 2.2 : 0.3), BLACK);
        for (int x = -1; x <= 1; x += 2) for (int y = -1; y <= 1; y += 2) for (int z = -1; z <= 1; z += 2) ball.box(8 + x * 4.6 - 1.2, 8 + y * 4.6 - 1.2, 8 + z * 4.6 - 1.2, 8 + x * 4.6 + 1.2, 8 + y * 4.6 + 1.2, 8 + z * 4.6 + 1.2, BLACK);
        m.put("party_ball", ball);
        String[][] eggs = {{CYAN, WHITE, YELLOW}, {PINK, YELLOW, WHITE}, {LIME, PURPLE, WHITE}};
        for (int i = 0; i < 3; i++) {
            Model e = new Model().ball(8, 9, 8, 7, 9, eggs[i][0]).cyl(8, 8, 7.2, 7.4, 10.4, eggs[i][1]).cyl(8, 8, 6.2, 12.6, 14, eggs[i][2]).cyl(8, 8, 6.2, 3.6, 5, eggs[i][2]);
            for (int k = 0; k < 8; k++) e.box(8 + Math.cos(k * 0.785) * 6.9 - 0.8, 8.1, 8 + Math.sin(k * 0.785) * 6.9 - 0.8, 8 + Math.cos(k * 0.785) * 6.9 + 0.8, 9.7, 8 + Math.sin(k * 0.785) * 6.9 + 0.8, eggs[i][0]);
            m.put("party_egg_" + i, e);
        }
        Model dice = new Model().box(1, 1, 1, 15, 15, 15, RED);
        for (double[] k : new double[][]{{8, 8}}) dice.box(k[0] - 1.5, k[1] - 1.5, 15, k[0] + 1.5, k[1] + 1.5, 15.2, WHITE);
        for (double[] k : new double[][]{{4, 4}, {12, 12}, {4, 12}, {12, 4}}) dice.box(k[0] - 1.4, 15, k[1] - 1.4, k[0] + 1.4, 15.2, k[1] + 1.4, WHITE);
        for (double[] k : new double[][]{{4, 4}, {8, 8}, {12, 12}}) dice.box(15, k[0] - 1.4, k[1] - 1.4, 15.2, k[0] + 1.4, k[1] + 1.4, WHITE).box(0.8, k[0] - 1.4, k[1] - 1.4, 1, k[0] + 1.4, k[1] + 1.4, WHITE);
        m.put("party_dice", dice);
        Model toys = new Model().box(-3, 0, 2, 9, 12, 14, RED).box(9.5, 0, 3, 21.5, 12, 15, CYAN).box(3, 12, 3, 15, 24, 15, YELLOW).turn(1, 22.5, 9, 18, 9);
        toys.box(-1, 2, 14, 0.6, 10, 14.4, WHITE).box(5.4, 2, 14, 7, 10, 14.4, WHITE).box(0.6, 8.4, 14, 5.4, 10, 14.4, WHITE).box(0.6, 5, 14, 5.4, 6.4, 14.4, WHITE)
                .box(12, 2, 15, 13.6, 10, 15.4, WHITE).box(13.6, 8.6, 15, 17.6, 10, 15.4, WHITE).box(13.6, 5.2, 15, 17.6, 6.6, 15.4, WHITE).box(13.6, 2, 15, 17.6, 3.4, 15.4, WHITE).box(17.6, 6.4, 15, 19, 8.8, 15.4, WHITE).box(17.6, 3.2, 15, 19, 5.4, 15.4, WHITE);
        m.put("party_toyblocks", toys);

        // ---- paint and school
        for (String[] g : new String[][]{{"red", RED}, {"blue", CYAN}, {"yellow", YELLOW}, {"green", LIME}}) {
            m.put("party_bucket_" + g[0], new Model().cyl(8, 8, 6, 0, 11, SILVER).cyl(8, 8, 6.4, 10.4, 11.6, IRON).cyl(8, 8, 5.2, 11, 12, g[1]).box(4, 5, 13.2, 6.4, 12, 14.6, g[1]).box(7, 7.4, 13.4, 8.6, 12, 14.7, g[1]).box(9.4, 3, 13.2, 11.4, 12, 14.5, g[1]).cyl(12, 15.6, 2.6, 0, 0.5, g[1]).pair(1, 11, 7.5, 2, 16, 8.5, IRON).box(1, 16, 7.5, 15, 17, 8.5, IRON));
            m.put("party_brush_" + g[0], new Model().box(6.8, 14, 7, 9.2, 32, 9, "stripped_spruce_log").box(4.4, 9, 6.4, 11.6, 14, 9.6, IRON).box(4.6, 4, 6.6, 11.4, 9, 9.4, "stripped_oak_log").box(4.4, 0, 6.4, 11.6, 5, 9.6, g[1]).box(5, 5, 6.3, 7, 7, 9.7, g[1]));
        }
        m.put("party_pencil", new Model().box(7.4, 0, 7.4, 8.6, 1.6, 8.6, BLACK).cyl(8, 8, 1.6, 1.6, 3.6, "stripped_birch_log").cyl(8, 8, 2.8, 3.6, 6, "stripped_birch_log").cyl(8, 8, 3.6, 6, 26, YELLOW).box(6.8, 6, 4.2, 9.2, 26, 11.8, ORANGE).cyl(8, 8, 3.8, 26, 28.4, IRON).cyl(8, 8, 3.5, 28.4, 31.4, PINK));
        Model books = new Model();
        String[] covers = {RED, BLUE, LIME, PURPLE};
        for (int i = 0; i < 4; i++) {
            double y = i * 3.6, o = i % 2 == 0 ? 0 : 1.4;
            books.box(0 + o, y, 2, 16 - o, y + 0.6, 14, covers[i]).box(0 + o, y + 2.9, 2, 16 - o, y + 3.5, 14, covers[i]).box(0 + o, y, 1.6, 16 - o, y + 3.5, 2.4, covers[i]).box(0.6 + o, y + 0.6, 2.4, 15.4 - o, y + 2.9, 13.4, "bone_block_side");
        }
        m.put("party_books", books.ball(8, 17, 8, 2.8, RED).box(7.7, 19, 7.7, 8.3, 21, 8.3, "dark_oak_planks").box(8.3, 19.8, 7.4, 10.4, 20.6, 8.6, LIME));
        Model abacus = new Model().pair(-6, 0, 6, -4, 28, 10, WOOD).box(-6, 26, 6, 22, 28, 10, WOOD).box(-8, 0, 3, 24, 2, 13, WOOD);
        String[] beads = {RED, YELLOW, LIME, CYAN};
        for (int r = 0; r < 4; r++) {
            double y = 6 + r * 5.6;
            abacus.box(-4, y - 0.3, 7.7, 20, y + 0.3, 8.3, IRON);
            for (int k = 0; k < 7; k++) abacus.box(k < 3 + r % 3 ? -3.6 + k * 2.5 : 1 + k * 2.6, y - 1.9, 6.1, (k < 3 + r % 3 ? -3.6 + k * 2.5 : 1 + k * 2.6) + 2, y + 1.9, 9.9, beads[r]);
        }
        m.put("party_abacus", abacus);
        Model easel = new Model().box(1, 0, 9, 2.2, 24, 10, WOOD).box(13.8, 0, 9, 15, 24, 10, WOOD).box(7.4, 0, 2, 8.6, 25, 3.2, WOOD).turn(0, 22.5, 8, 24, 5).box(-1, 7, 10, 17, 8.4, 12.6, WOOD).box(-1, 8.4, 10, 17, 24, 11, WHITE);
        String[][] art = {{CYAN, CYAN, YELLOW, CYAN}, {CYAN, WHITE, CYAN, CYAN}, {LIME, CYAN, LIME, LIME}, {LIME, LIME, RED, LIME}};
        for (int r = 0; r < 4; r++) for (int k = 0; k < 4; k++) easel.box(0.6 + k * 3.7, 19.6 - r * 3.4, 11, 4.3 + k * 3.7, 23 - r * 3.4, 11.3, art[r][k]);
        m.put("party_easel", easel);

        // ---- the sea, the wind, the sun
        m.put("party_anchor", new Model().box(7, 3, 7, 9, 24, 9, IRON).box(2, 19, 7, 14, 21, 9, IRON).box(5, 24, 7, 11, 25.6, 9, IRON).box(5, 28, 7, 11, 29.6, 9, IRON).box(5, 25, 7, 6.6, 29, 9, IRON).box(9.4, 25, 7, 11, 29, 9, IRON)
                .box(3, 1, 7, 13, 3.4, 9, IRON).pair(0, 2.6, 7, 3.4, 5, 9, IRON).pair(-2, 4.6, 6.6, 1, 9, 9.4, IRON).pair(-3, 7, 6.6, 0, 8.4, 9.4, IRON));
        Model wheel = new Model().disc(8, 8, 2.4, 6.4, 9.6, GOLD);
        for (int i = 0; i < 4; i++) wheel.box(7.3, -3, 7.3, 8.7, 19, 8.7, WOOD).turn(2, i == 3 ? -45 : i * 45, 8, 8, 8);
        wheel.boxes.removeLast();
        wheel.box(-3, 7.3, 7.3, 19, 8.7, 8.7, WOOD);
        for (double[] k : new double[][]{{4.6, 14.4, 11.4, 16.2}, {4.6, -0.2, 11.4, 1.6}, {-0.2, 4.6, 1.6, 11.4}, {14.4, 4.6, 16.2, 11.4}}) wheel.box(k[0], k[1], 7, k[2], k[3], 9, "stripped_dark_oak_log").box(k[0] + 0.01, k[1] + 0.01, 7.01, k[2] - 0.01, k[3] - 0.01, 8.99, "stripped_dark_oak_log").turn(2, 45, 8, 8, 8);
        m.put("party_wheel", wheel);
        Model lounger = new Model().pair(2, 0, 0, 3.4, 5, 1.4, WHITE).pair(2, 0, 20, 3.4, 5, 21.4, WHITE).box(2, 5, -2, 14, 6.4, 22, WHITE).box(2.6, 6.4, 5, 13.4, 7.6, 21.6, CYAN).box(2.6, 6.4, 9, 13.4, 7.7, 12, WHITE).box(2.6, 6.4, 16, 13.4, 7.7, 19, WHITE)
                .box(2, 6, -8, 14, 7.4, 5, WHITE).turn(0, -45, 8, 6, 4).box(2.6, 7.4, -7.6, 13.4, 8.4, 4.6, CYAN).turn(0, -45, 8, 6, 4);
        m.put("party_lounger", lounger);
        m.put("party_surfboard", new Model().box(4.6, 2, 7.4, 11.4, 26, 8.6, YELLOW).box(5.4, 0, 7.4, 10.6, 28, 8.6, YELLOW).box(6.6, -1.4, 7.4, 9.4, 30, 8.6, YELLOW).box(7.4, -1.4, 7.2, 8.6, 30, 8.8, RED).box(4.6, 18, 7.2, 11.4, 20, 8.8, CYAN).box(4.6, 21, 7.2, 11.4, 22, 8.8, WHITE));
        Model cloud = new Model().ball(8, 7, 8, 8, 6.6, "white_wool").ball(-2, 5, 8, 6, 4.6, "white_wool").ball(18, 5.4, 8, 6.4, 5, "white_wool").ball(3, 9, 5, 5.4, 4.4, "white_wool").ball(13.4, 9.6, 10, 5, 4.4, "white_wool").ball(8, 4, 13, 6, 3.8, "white_wool");
        m.put("party_cloud", cloud);
        Model mill = new Model();
        for (int i = 0; i < 6; i++) mill.cyl(8, 8, 7.4 - i * 0.6, i * 4.4, i * 4.4 + 4.4, i % 2 == 0 ? WHITE : "calcite");
        mill.cyl(8, 8, 5.4, 26.4, 28, RED).cyl(8, 8, 4, 28, 30, RED).cyl(8, 8, 2, 30, 31.6, RED).box(6.2, 0, 14, 9.8, 7, 15.6, WOOD).box(6.8, 15, 12, 9.2, 18, 13.6, CYAN).box(7, 21, 12, 9, 23, 16.5, WOOD);
        m.put("party_mill", mill);
        Model sails = new Model().disc(8, 8, 1.8, 7, 10, WOOD);
        for (int i = 0; i < 2; i++) {
            boolean v = i == 0;
            sails.box(v ? 7.4 : -14, v ? -14 : 7.4, 8, v ? 8.6 : 30, v ? 30 : 8.6, 9, WOOD);
        }
        sails.box(8.6, 11, 8.3, 13, 29, 8.7, "white_wool").box(3, -13, 8.3, 7.4, 5, 8.7, "white_wool").box(11, 3, 8.3, 29, 7.4, 8.7, "white_wool").box(-13, 8.6, 8.3, 5, 13, 8.7, "white_wool");
        m.put("party_sails", sails);
        Model stand = new Model().box(1, 0, 9, 3, 14, 10.4, WOOD).box(13, 0, 9, 15, 14, 10.4, WOOD).box(7, 0, 0, 9, 18, 1.6, WOOD).turn(0, 22.5, 8, 17, 4);
        String[] rings = {WHITE, RED, WHITE, RED, GOLD};
        for (int i = 0; i < 5; i++) stand.disc(8, 16, 9 - i * 1.9, 7 - i * 0.02, 10.4 + i * 0.25, rings[i]);
        stand.disc(8, 16, 9.4, 6.4, 9.8, "hay_block_side").box(10, 17, 11, 10.5, 17.5, 18, WOOD).box(9.6, 17, 16.4, 10.9, 17.5, 18, RED);
        m.put("party_target", stand);
        Model stone = new Model().box(1, 0, 5, 15, 2, 13, "mossy_cobblestone").box(2.6, 2, 6.6, 13.4, 14, 10, "stone").box(3.8, 14, 6.6, 12.2, 16.4, 10, "stone").box(5.6, 16.4, 6.6, 10.4, 17.8, 10, "stone").box(7.3, 6, 10, 8.7, 14, 10.4, "deepslate").box(5.4, 10.6, 10, 10.6, 12, 10.4, "deepslate").box(2.4, 2, 6.4, 6, 4.4, 10.3, "moss_block").box(11, 12, 6.4, 13.6, 14.3, 10.2, "moss_block");
        m.put("party_grave", stone);
        Model firework = new Model().box(7.6, 0, 7.6, 8.4, 14, 8.4, "stripped_oak_log").cyl(8, 8, 3, 9, 22, RED).cyl(8, 8, 3.1, 12, 14, WHITE).cyl(8, 8, 3.1, 17, 19, WHITE).cyl(8, 8, 3.6, 22, 23.6, YELLOW).cyl(8, 8, 2.4, 23.6, 25.6, YELLOW).cyl(8, 8, 1.2, 25.6, 27.6, YELLOW);
        m.put("party_firework", firework);

        Map<String, String> out = new LinkedHashMap<>();
        m.forEach((id, model) -> out.put(id, json(model)));
        return out;
    }

    /** The disco ball: a ball of little mirrors. */
    private static Model mosaic(Model m) {
        String[] t = {IRON, "diamond_block", SILVER, "white_concrete"};
        for (int i = 0; i < 7; i++) {
            double y = 0.6 + i * 2, mid = y + 1 - 7.6, r = Math.sqrt(Math.max(0.5, 7.6 * 7.6 - mid * mid));
            int n = Math.max(4, (int) Math.round(r * 1.6));
            m.cyl(8, 8, r * 0.9, y, y + 2, GRAY);
            for (int k = 0; k < n; k++) {
                double a = Math.PI * 2 * (k + (i % 2) * 0.5) / n, x = 8 + Math.cos(a) * r * 0.86, z = 8 + Math.sin(a) * r * 0.86;
                m.box(x - 1.1, y + 0.1, z - 1.1, x + 1.1, y + 1.9, z + 1.1, t[(k * 3 + i) % t.length]);
            }
        }
        return m;
    }

    private static String num(double d) {
        // the game takes only -16 to 32
        d = Math.max(-16, Math.min(32, d));
        return d == Math.floor(d) ? String.valueOf((long) d) : String.format(Locale.ROOT, "%.2f", d);
    }

    private static String json(Model model) {
        Map<String, Integer> ids = new LinkedHashMap<>();
        for (Box b : model.boxes) ids.putIfAbsent(b.tex, ids.size());
        StringBuilder sb = new StringBuilder("{\"textures\":{");
        ids.forEach((tex, id) -> sb.append('"').append(id).append("\":\"minecraft:block/").append(tex).append("\","));
        sb.append("\"particle\":\"minecraft:block/").append(model.boxes.getFirst().tex).append("\"},\"elements\":[");
        boolean first = true;
        for (Box b : model.boxes) {
            if (!first) sb.append(',');
            first = false;
            sb.append("{\"from\":[").append(num(b.a[0])).append(',').append(num(b.a[1])).append(',').append(num(b.a[2])).append("],\"to\":[")
                    .append(num(b.b[0])).append(',').append(num(b.b[1])).append(',').append(num(b.b[2])).append(']');
            if (b.axis >= 0 && b.angle != 0) sb.append(",\"rotation\":{\"origin\":[").append(num(b.pivot[0])).append(',').append(num(b.pivot[1])).append(',').append(num(b.pivot[2]))
                    .append("],\"axis\":\"").append("xyz".charAt(b.axis)).append("\",\"angle\":").append(b.angle).append('}');
            // the texture runs along the box: plain colours, wood and wool need no more
            double w = Math.min(16, Math.max(1, b.b[0] - b.a[0])), h = Math.min(16, Math.max(1, b.b[1] - b.a[1])), d = Math.min(16, Math.max(1, b.b[2] - b.a[2]));
            sb.append(",\"faces\":{");
            String[] faces = {"north", "south", "east", "west", "up", "down"};
            for (int f = 0; f < 6; f++) {
                double u = f == 2 || f == 3 ? d : w, v = f < 4 ? h : d;
                if (f > 0) sb.append(',');
                sb.append('"').append(faces[f]).append("\":{\"uv\":[0,0,").append(num(u)).append(',').append(num(v)).append("],\"texture\":\"#").append(ids.get(b.tex)).append("\"}");
            }
            sb.append("}}");
        }
        return sb.append("],\"display\":{\"gui\":{\"rotation\":[25,200,0],\"translation\":[0,-2,0],\"scale\":[0.5,0.5,0.5]}}}").toString();
    }
}
