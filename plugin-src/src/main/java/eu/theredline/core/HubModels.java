package eu.theredline.core;

import eu.theredline.core.PartyModels.Model;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * The statues of the lobby for the resource pack: a race car, a rocket, a knight, a robot and so on. Model space as in
 * {@link DecorModels}: 16 units a block, the base on y = 0 (nothing above 32), the middle at x/z = 8, the front to the
 * south (+z). {@link HubStatues} puts them up.
 */
final class HubModels {
    private HubModels() {}

    private static final String WHITE = "white_concrete", BLACK = "black_concrete", RED = "red_concrete", YELLOW = "yellow_concrete", ORANGE = "orange_concrete", BLUE = "blue_concrete",
            CYAN = "light_blue_concrete", LIME = "lime_concrete", PINK = "pink_concrete", GRAY = "gray_concrete", SILVER = "light_gray_concrete", GOLD = "gold_block", IRON = "iron_block",
            IVORY = "quartz_block_bottom", COPPER = "copper_block", LIGHT = "sea_lantern", BROWN = "brown_concrete", STEEL = "smooth_stone", SKIN = "sandstone_top";

    static Map<String, String> all() {
        Map<String, Model> m = new LinkedHashMap<>();
        m.put("hub_car", car());
        m.put("hub_rocket", rocket());
        m.put("hub_knight", knight());
        m.put("hub_robot", robot());
        m.put("hub_gamepad", gamepad());
        m.put("hub_arcade", arcade());
        m.put("hub_trophy", trophy());
        m.put("hub_chest", chest());
        m.put("hub_coins", coins());
        m.put("hub_duck", duck(true));
        m.put("hub_duckling", duck(false));
        m.put("hub_capybara", capybara());
        m.put("hub_comet", comet());
        m.put("hub_bublina", bublina());
        m.put("hub_spy", spy());
        Map<String, String> out = new LinkedHashMap<>();
        m.forEach((id, model) -> out.put(id, PartyModels.json(model)));
        return out;
    }

    /** What a statue on the plaza stands on: ivory with the red line round it and a gold plate in front; its top is at 4. */
    private static Model plinth(double x1, double z1, double x2, double z2) {
        return new Model().box(x1, 0, z1, x2, 1.4, z2, IVORY).box(x1 + 0.8, 1.4, z1 + 0.8, x2 - 0.8, 2.4, z2 - 0.8, RED).box(x1 + 0.4, 2.4, z1 + 0.4, x2 - 0.4, 4, z2 - 0.4, IVORY)
                .box((x1 + x2) / 2 - 2.5, 1.1, z2 - 0.9, (x1 + x2) / 2 + 2.5, 2.9, z2 + 0.2, GOLD);
    }

    /** Something round that faces the sides: a wheel. */
    private static void wheel(Model m, double x1, double x2, double cy, double cz, double r, String tex) {
        for (double[] k : PartyModels.ROUND) m.box(x1, cy - r * k[0], cz - r * k[1], x2, cy + r * k[0], cz + r * k[1], tex);
    }

    private static Model car() {
        Model m = plinth(-6, -16, 22, 32);
        // the floor, the body narrowing to the nose, the front wing
        m.box(-1, 5.6, -12, 17, 7, 27, BLACK).box(-0.5, 7, -12.5, 16.5, 11, 14, RED).box(0.6, 7, 14, 15.4, 10.4, 25, RED).box(2.2, 7, 25, 13.8, 9.6, 29, RED);
        m.box(-2.2, 5.4, 27.4, 18.2, 6.2, 31.4, BLACK).pair(-2.2, 6.2, 28, -1.4, 8.4, 31.4, RED);
        // wings over the wheels
        m.pair(-2.2, 8.6, -10.6, 1, 12.2, 0.6, RED).pair(-2, 8.4, 15.6, 1.4, 11.2, 25.4, RED);
        // the cabin
        m.box(1.6, 11, -6, 14.4, 15, 8.4, BLACK).box(2.2, 14.6, -5, 13.8, 15.8, 5.6, RED).box(2, 11, 6.2, 14, 16.2, 7.2, "cyan_terracotta").turn(0, -45, 8, 11, 7);
        m.pair(1.4, 11.8, -3.6, 1.9, 14.2, 1, CYAN).pair(1.4, 11.8, 1.8, 1.9, 14.2, 5.4, CYAN);
        // two white stripes from the nose to the tail
        for (double x : new double[]{5.6, 8.8}) m.box(x, 9.5, 25, x + 1.6, 9.8, 29.1, WHITE).box(x, 10.3, 12, x + 1.6, 10.6, 25.1, WHITE).box(x, 15.7, -5.1, x + 1.6, 16, 5.7, WHITE).box(x, 11, -12.6, x + 1.6, 11.2, -6, WHITE);
        // air intake, lights, exhausts
        m.box(5, 7.4, 28.8, 11, 9, 29.3, BLACK).pair(2.6, 8, 28.8, 4.6, 9.2, 29.4, LIGHT).pair(0.4, 8.4, -12.9, 4, 10, -12.3, "redstone_block").box(5.5, 8, -12.8, 10.5, 9.6, -12.4, WHITE).pair(4, 6, -13.6, 5.4, 7.2, -12, IRON);
        // the spoiler
        m.pair(1.6, 11, -11.6, 2.8, 15.6, -9.8, BLACK).box(-2, 15.4, -13.4, 18, 16.4, -8.6, RED).pair(-2.6, 14.4, -13.6, -1.8, 17.4, -8.4, BLACK);
        // the start number on both doors
        for (double[] s : new double[][]{{-0.8, -0.4}, {16.4, 16.8}}) m.box(s[0], 7.4, 4.6, s[1], 10.8, 9.4, WHITE).box(s[0] - 0.1, 7.9, 6.6, s[1] + 0.1, 10.3, 7.4, BLACK);
        for (double z : new double[]{-5, 20.5}) for (int s : new int[]{0, 1}) {
            double x1 = s == 0 ? -3 : 15.6, out = s == 0 ? -3.3 : 19;
            wheel(m, x1, x1 + 3.4, 8, z, 4, BLACK);
            wheel(m, out, out + 0.3, 8, z, 2.6, SILVER);
            wheel(m, s == 0 ? -3.5 : 19.2, s == 0 ? -3.2 : 19.5, 8, z, 1, GOLD);
        }
        return m;
    }

    private static Model rocket() {
        Model m = plinth(-3, -3, 19, 19);
        // smoke and fire under it
        for (double[] p : new double[][]{{3, 4, 2.6}, {13, 5, 2.8}, {4, 12.6, 2.8}, {12.4, 12.4, 2.5}, {8, 2, 2.4}, {8, 14.6, 2.4}, {1, 8.4, 2.2}, {15, 9, 2.2}}) m.ball(p[0], 5, p[1], p[2], 1.8, WHITE);
        m.cyl(8, 8, 1.5, 4, 6, YELLOW).cyl(8, 8, 2.4, 5.4, 7.4, ORANGE).cyl(8, 8, 3, 7.4, 8.6, GRAY);
        // the body, its rings, the nose
        m.cyl(8, 8, 3.8, 8.6, 10, WHITE).cyl(8, 8, 4.4, 10, 22, WHITE).cyl(8, 8, 4.55, 11, 12.4, RED).cyl(8, 8, 4.55, 20.6, 22, RED);
        m.cyl(8, 8, 4, 22, 23.8, RED).cyl(8, 8, 3.4, 23.8, 25.6, RED).cyl(8, 8, 2.6, 25.6, 27.4, RED).cyl(8, 8, 1.7, 27.4, 29, RED).cyl(8, 8, 0.8, 29, 30.4, GOLD).box(7.8, 30.4, 7.8, 8.2, 32, 8.2, GOLD);
        // the porthole
        m.disc(8, 17, 2.5, 12, 12.7, GOLD).disc(8, 17, 1.8, 12.2, 12.9, CYAN).box(6.9, 17.4, 12.5, 7.7, 18.2, 13, WHITE);
        // four fins: a step wider towards the ground
        for (double[] f : new double[][]{{12.4, 14, 9, 15}, {14, 15.6, 7.4, 13}, {15.6, 17, 5.4, 10.6}}) {
            m.pair(16 - f[1], f[2], 7.3, 16 - f[0], f[3], 8.7, RED);
            m.box(7.3, f[2], f[0], 8.7, f[3], f[1], RED).box(7.3, f[2], 16 - f[1], 8.7, f[3], 16 - f[0], RED);
        }
        return m;
    }

    private static Model knight() {
        Model m = plinth(-1, 1, 17, 15);
        // legs and boots
        m.pair(4.6, 4, 6, 7.4, 5.6, 11, GRAY).pair(4.8, 5.6, 6.4, 7.3, 12, 9.4, IRON).pair(4.6, 8, 6.2, 7.5, 9.4, 9.9, SILVER);
        // a red tabard over the mail, belt, chest plate, shoulders
        m.box(4.4, 10.6, 5.8, 11.6, 13.4, 10.2, RED).box(4.2, 13.4, 5.6, 11.8, 20, 10.4, IRON).box(4, 13, 5.4, 12, 14, 10.6, BROWN).box(7.2, 12.9, 10.5, 8.8, 14.1, 10.9, GOLD)
                .box(5.6, 14.4, 10.3, 10.4, 19.4, 10.8, RED).box(7.4, 15, 10.7, 8.6, 18.8, 11, GOLD).box(6.2, 16.6, 10.7, 9.8, 17.7, 11, GOLD);
        m.pair(1.2, 17.6, 5.4, 4.4, 20.8, 10.6, IRON).pair(1, 17.2, 5.2, 4.4, 17.9, 10.8, GOLD);
        // the cape
        m.box(4, 8, 4.4, 12, 20.4, 5.4, RED).box(3.2, 5.4, 3.6, 12.8, 9, 4.8, RED);
        // the helmet: a visor with a slit, a gold band, a plume
        m.box(5.2, 20.6, 5.2, 10.8, 26.4, 10.8, IRON).box(5, 23.2, 7, 11, 24.2, 11.1, BLACK).box(7.5, 20.8, 10.7, 8.5, 26.4, 11.4, GOLD).box(5, 25.6, 5, 11, 26.6, 11, GOLD)
                .box(7.2, 26.6, 4.4, 8.8, 29, 9.4, RED).box(7.2, 25, 2.8, 8.8, 28, 5, RED).box(7.2, 22, 2, 8.8, 26, 3.6, RED);
        // both hands on the sword in front of him, its point on the plinth
        m.box(1.4, 12, 7, 3.8, 17.6, 10, IRON).box(1.4, 11.4, 9, 3.8, 14, 14, IRON).box(12.2, 12, 7, 14.6, 17.6, 10, IRON).box(12.2, 11.4, 9, 14.6, 14, 14, IRON);
        m.box(12.6, 4, 12.4, 14.2, 11, 13.2, "diamond_block").box(10.6, 10.6, 12, 16.2, 11.8, 13.6, GOLD).box(12.8, 11.8, 12.2, 14, 15, 13.4, BROWN).box(12.5, 15, 11.9, 14.3, 16.6, 13.7, GOLD);
        // the shield
        m.box(-0.6, 9.6, 12.8, 5.4, 17.4, 13.8, RED).box(0.4, 7.8, 12.8, 4.4, 9.6, 13.8, RED).box(1.4, 6.6, 12.8, 3.4, 7.8, 13.8, RED).box(1.8, 7.4, 13.7, 3, 16.6, 14.2, WHITE).box(0, 12.6, 13.7, 4.8, 13.8, 14.2, WHITE)
                .box(-1, 17.2, 12.6, 5.8, 18, 14, GOLD);
        return m;
    }

    private static Model robot() {
        Model m = plinth(-1, 1, 17, 15);
        // feet, legs with joints
        m.pair(3.4, 4, 5.4, 7.2, 6, 12, GRAY).pair(4.4, 6, 7, 6.2, 10.6, 9, IRON).pair(4, 7.6, 6.6, 6.6, 8.8, 9.4, ORANGE);
        // the body: copper, a panel with gauges, a glowing core
        m.box(3, 10.6, 4.6, 13, 20, 11.4, COPPER).box(2.6, 10.2, 4.2, 13.4, 11.4, 11.8, GRAY).box(2.6, 19.2, 4.2, 13.4, 20.4, 11.8, GRAY).box(4.2, 12.2, 11.2, 11.8, 18.4, 11.9, SILVER);
        m.disc(6.6, 15.6, 1.9, 11.8, 12.3, BLACK).disc(6.6, 15.6, 1.3, 12, 12.6, LIGHT).box(9.4, 16.4, 11.8, 11.2, 17.6, 12.3, RED).box(9.4, 14.6, 11.8, 11.2, 15.8, 12.3, YELLOW).box(9.4, 12.8, 11.8, 11.2, 14, 12.3, LIME);
        // a chimney on the back
        m.box(9.6, 14, 2.4, 11.8, 24, 4.6, GRAY).box(9.2, 23.4, 2, 12.2, 24.8, 5, ORANGE);
        // the neck, the head with two eyes, a grille and an aerial
        m.box(6.4, 20.4, 6.6, 9.6, 21.8, 9.4, GRAY).box(3.8, 21.8, 4.8, 12.2, 28, 11.2, COPPER).box(3.5, 27.2, 4.5, 12.5, 28.4, 11.5, GRAY);
        for (double x : new double[]{5.9, 10.1}) m.disc(x, 25.4, 1.6, 11.1, 11.7, BLACK).disc(x, 25.4, 1, 11.4, 12, LIGHT);
        for (int i = 0; i < 4; i++) m.box(5.4 + i * 1.4, 22.4, 11.1, 6.2 + i * 1.4, 23.4, 11.6, BLACK);
        m.pair(3, 23.6, 7, 3.9, 26.2, 9, ORANGE).box(7.7, 28.4, 7.7, 8.3, 30.6, 8.3, IRON).ball(8, 31, 8, 1, "redstone_block");
        // the left arm waves, the right one holds a cog
        m.pair(0.8, 17, 6.4, 3, 19.8, 9.6, ORANGE);
        m.box(0.8, 19.4, 7, 2.6, 25, 9, IRON).box(0.2, 25, 6.4, 3.2, 26.6, 9.6, GRAY).box(0.2, 26.6, 7, 1, 29, 9, GRAY).box(2.4, 26.6, 7, 3.2, 29, 9, GRAY);
        m.box(13.4, 11.6, 7, 15.2, 17.4, 9, IRON).box(13, 10.6, 7, 15.6, 12, 14, GRAY);
        cog(m, 14.3, 11.6, 14, 3.4, GOLD);
        return m;
    }

    /** A cog facing the front: a disc, eight teeth, a hole. */
    private static void cog(Model m, double cx, double cy, double z, double r, String tex) {
        double t = r * 0.24, o = r * 1.32;
        m.disc(cx, cy, r, z, z + 1.4, tex);
        for (int a : new int[]{0, 45}) m.box(cx - o, cy - t, z + 0.1, cx + o, cy + t, z + 1.3, tex).turn(2, a, cx, cy, z).box(cx - t, cy - o, z + 0.1, cx + t, cy + o, z + 1.3, tex).turn(2, a, cx, cy, z);
        m.disc(cx, cy, r * 0.42, z - 0.1, z + 1.6, GRAY);
    }

    private static Model gamepad() {
        Model m = plinth(-5, 0, 21, 16);
        m.box(5.5, 4, 5, 10.5, 5.4, 11, GRAY).box(7, 5.4, 6.6, 9, 12, 9.4, IRON);
        // the pad stands upright: the middle, both grips, the shoulder buttons
        m.box(-3, 14, 5, 19, 24, 10, BLACK).box(-5, 15.4, 5.3, 21, 22.6, 9.7, BLACK).box(0, 12.6, 5.3, 16, 25, 9.7, BLACK);
        m.box(-7, 9.4, 5.4, -1.2, 18, 9.6, BLACK).turn(2, -22.5, -4, 14, 7.5).box(17.2, 9.4, 5.4, 23, 18, 9.6, BLACK).turn(2, 22.5, 20, 14, 7.5).pair(-2, 24, 5.6, 4.4, 25.8, 9.4, RED);
        // the cross on the left, four coloured buttons on the right
        m.box(-1.6, 18.8, 9.8, 4.4, 20.8, 11, SILVER).box(0.4, 16.8, 9.8, 2.4, 22.8, 11, SILVER);
        m.disc(14.6, 22, 1.15, 9.8, 11.1, YELLOW).disc(14.6, 17.6, 1.15, 9.8, 11.1, LIME).disc(12.4, 19.8, 1.15, 9.8, 11.1, BLUE).disc(16.8, 19.8, 1.15, 9.8, 11.1, RED);
        // two sticks, start and select, the light in the middle
        for (double x : new double[]{5, 11}) m.disc(x, 15.4, 2, 9.8, 10.6, GRAY).disc(x, 15.4, 0.9, 10.5, 12, GRAY).disc(x, 15.4, 1.6, 11.8, 12.8, SILVER);
        m.pair(5.6, 20.6, 9.8, 7.2, 21.3, 10.5, SILVER).disc(8, 18.4, 0.9, 9.8, 10.6, "redstone_block");
        return m;
    }

    private static Model arcade() {
        Model m = new Model().box(1, 0, 0, 15, 1.4, 15, BLACK);
        // the cabinet: two red sides with a yellow edge, the back, the coin door
        m.box(1.8, 1.4, 0.6, 14.2, 30, 9, BLACK).box(1.8, 1.4, 9, 14.2, 11, 13, GRAY);
        m.pair(0.6, 0.6, 0.2, 1.9, 12.6, 14.4, RED).pair(0.6, 12.6, 0.2, 1.9, 24, 10.8, RED).pair(0.6, 24, 0.2, 1.9, 31.4, 13.4, RED);
        m.pair(0.4, 12.4, 10.8, 2, 13, 14.6, YELLOW).pair(0.4, 13, 10.4, 2, 24, 11, YELLOW).pair(0.4, 23.6, 11, 2, 24.2, 13.6, YELLOW);
        m.box(5, 3, 12.9, 11, 9, 13.3, BLACK).pair(5.8, 6, 13.2, 7, 8, 13.6, "redstone_block").box(6, 3.6, 13.2, 10, 4.6, 13.5, SILVER);
        // the board with the stick and the buttons
        m.box(1.8, 11, 8.6, 14.2, 12.4, 15, BLACK).box(4.2, 12.4, 11.6, 4.8, 14.6, 12.2, IRON).ball(4.5, 15, 11.9, 0.95, RED);
        for (int i = 0; i < 3; i++) m.box(7.6 + i * 2, 12.4, 10.8, 8.8 + i * 2, 12.9, 12, new String[]{YELLOW, LIME, CYAN}[i]).box(7.6 + i * 2, 12.4, 12.9, 8.8 + i * 2, 12.9, 14.1, new String[]{PINK, WHITE, ORANGE}[i]);
        // the screen: a maze chase in eight colours
        m.box(2.4, 13.6, 8.9, 13.6, 23.4, 9.4, "blue_terracotta").box(2.9, 14.1, 9.3, 13.1, 22.9, 9.6, BLACK);
        m.box(3.4, 14.6, 9.5, 12.6, 15, 9.8, BLUE).box(3.4, 22, 9.5, 12.6, 22.4, 9.8, BLUE).box(5.4, 16.6, 9.5, 10.6, 17, 9.8, BLUE).box(5.4, 20, 9.5, 10.6, 20.4, 9.8, BLUE);
        m.box(3.6, 17.6, 9.5, 5.4, 19.4, 9.9, YELLOW).box(4.7, 18.2, 9.6, 5.5, 18.8, 10, BLACK);
        for (int i = 0; i < 2; i++) m.box(6.2 + i * 0.9, 18.3, 9.5, 6.6 + i * 0.9, 18.7, 9.8, WHITE);
        for (int i = 0; i < 2; i++) {
            double x = 8.4 + i * 2.3;
            m.box(x, 17.5, 9.5, x + 1.8, 19.5, 9.8, i == 0 ? RED : CYAN).box(x + 0.3, 18.5, 9.7, x + 0.7, 19, 9.95, WHITE).box(x + 1.1, 18.5, 9.7, x + 1.5, 19, 9.95, WHITE);
        }
        // the sign on top, lit
        m.box(1.8, 24.4, 8.6, 14.2, 30.8, 12.6, RED).box(2.6, 25.2, 12.5, 13.4, 30, 13, YELLOW).box(1.8, 30, 0.6, 14.2, 31.2, 13, BLACK);
        String[] r = {"###.", "#..#", "###.", "#.#.", "#..#"}, l = {"#...", "#...", "#...", "#...", "####"};
        letter(m, r, 4.2, 25.8, 12.9, 0.8, RED);
        letter(m, l, 8.8, 25.8, 12.9, 0.8, RED);
        return m;
    }

    /** A letter of little squares, its lower left corner at (x, y). */
    private static void letter(Model m, String[] rows, double x, double y, double z, double k, String tex) {
        for (int i = 0; i < rows.length; i++) for (int a = 0; a < rows[i].length(); a++) {
            if (rows[i].charAt(a) != '#') continue;
            int b = a;
            while (b + 1 < rows[i].length() && rows[i].charAt(b + 1) == '#') b++;
            double q = y + (rows.length - 1 - i) * k;
            m.box(x + a * k, q, z, x + (b + 1) * k, q + k, z + 0.4, tex);
            a = b;
        }
    }

    private static Model trophy() {
        Model m = plinth(0, 0, 16, 16);
        m.cyl(8, 8, 4.4, 4, 6, BLACK).cyl(8, 8, 3.2, 6, 7.4, GOLD).cyl(8, 8, 1.3, 7.4, 11.4, GOLD).cyl(8, 8, 2, 9, 10, GOLD);
        // the cup widens upwards; dark inside
        m.cyl(8, 8, 2.8, 11.4, 13, GOLD).cyl(8, 8, 4.2, 13, 15, GOLD).cyl(8, 8, 5.2, 15, 23, GOLD).cyl(8, 8, 5.7, 23, 24.4, GOLD).cyl(8, 8, 4.8, 24.3, 24.6, "raw_gold_block");
        // the handles
        m.pair(0.2, 20.6, 7.2, 3.4, 22, 8.8, GOLD).pair(0.2, 16, 7.2, 1.6, 21, 8.8, GOLD).pair(0.8, 14.8, 7.2, 4, 16.2, 8.8, GOLD);
        // a red R on it and a star over it
        letter(m, new String[]{"####.", "#..##", "####.", "#.##.", "#..##"}, 5.6, 16.6, 13, 0.96, RED);
        m.box(7.3, 24.6, 7.5, 8.7, 31.6, 8.5, "glowstone").box(4.6, 27.4, 7.5, 11.4, 28.8, 8.5, "glowstone").box(6, 26, 7.4, 10, 30.2, 8.6, YELLOW).turn(2, 45, 8, 28.1, 8);
        return m;
    }

    private static Model chest() {
        String wood = "spruce_planks", dark = "dark_oak_planks";
        Model m = new Model().box(-4, 0, 1, 20, 10, 15, wood);
        for (double x : new double[]{-4.4, 6.6, 17.6}) m.box(x, 0, 0.6, x + 2.8, 10.3, 15.4, GOLD);
        m.box(-4.4, 0, 0.6, 20.4, 1.6, 15.4, dark).box(-4.4, 8.8, 0.6, 20.4, 10.2, 1.8, GOLD).box(-4.4, 8.8, 14.2, 20.4, 10.2, 15.4, GOLD).box(5.8, 5.6, 15.2, 10.2, 10.4, 16.2, GOLD).box(7.4, 6.8, 16, 8.6, 9, 16.5, BLACK);
        // the lid, thrown back
        for (double[] k : new double[][]{{10, 21, -1.6, 0.8}, {11, 20, -3.6, -1.6}, {12.4, 18.6, -5, -3.6}}) m.box(-4, k[0], k[2], 20, k[1], k[3], wood);
        for (double x : new double[]{-4.4, 6.6, 17.6}) m.box(x, 10, -2, x + 2.8, 21.4, 1.2, GOLD).box(x, 10.8, -4, x + 2.8, 20.4, -1.8, GOLD);
        // what is in it
        m.box(-2.8, 9, 2, 18.8, 10.8, 14, GOLD).box(-0.6, 10.8, 3, 16, 12.6, 12.6, "raw_gold_block").box(2.4, 12.6, 4, 13, 14.2, 11, GOLD);
        for (double[] p : new double[][]{{-1.6, 10.8, 11.4}, {3.6, 12.6, 11.2}, {14.6, 12.6, 5}, {9.4, 14.2, 6}, {16.4, 10.8, 10.6}}) m.cyl(p[0], p[2], 1.7, p[1], p[1] + 0.7, GOLD);
        gem(m, 1, 12.6, 6, 1.5, "redstone_block");
        gem(m, 12.6, 12.6, 11, 1.7, "emerald_block");
        gem(m, 6.4, 14.2, 8.4, 1.8, "diamond_block");
        // a crown on the heap
        m.box(8.6, 14.2, 6.6, 12.8, 15.4, 10.6, GOLD);
        for (double x : new double[]{8.6, 10.3, 12}) m.box(x, 15.4, 9.9, x + 0.8, 16.8, 10.6, GOLD).box(x, 15.4, 6.6, x + 0.8, 16.8, 7.3, GOLD);
        // what fell out
        for (double[] p : new double[][]{{-2, 19}, {4, 20}, {12, 18.6}, {17, 20.4}, {22.6, 14}}) m.cyl(p[0], p[1], 1.8, 0, 0.8, GOLD);
        gem(m, 8.4, 0, 20.2, 1.4, "emerald_block");
        return m;
    }

    private static void gem(Model m, double x, double y, double z, double r, String tex) {
        m.box(x - r, y, z - r, x + r, y + r * 1.5, z + r, tex).turn(1, 45, x, y, z).box(x - r * 0.6, y + r * 1.5, z - r * 0.6, x + r * 0.6, y + r * 2, z + r * 0.6, tex).turn(1, 45, x, y, z);
    }

    /** Stacks of coins of different heights, one big coin standing against them. */
    private static Model coins() {
        Model m = new Model();
        double[][] stacks = {{2, 4, 9}, {8.4, 1.6, 14}, {14.4, 4.4, 7}, {4.6, 10, 5}, {12.4, 10.4, 4}, {-2.6, 8.6, 3}, {18.4, 9.6, 3}};
        for (double[] s : stacks) for (int i = 0; i < s[2]; i++) {
            double w = i * 7 % 5 * 0.16 - 0.3;
            m.cyl(s[0] + w, s[1] - w, 3, i * 1.3, i * 1.3 + 1.1, i % 2 == 0 ? GOLD : "raw_gold_block");
        }
        // the big one: a rim, a raised middle and a red R
        m.disc(8, 8.6, 8.4, 14, 16, GOLD).disc(8, 8.6, 6.8, 15.8, 16.4, "raw_gold_block");
        letter(m, new String[]{"####.", "##.##", "####.", "##.#.", "##.##"}, 4.4, 4.9, 16.3, 1.5, RED);
        return m;
    }

    /** A rubber duck; the big one wears sunglasses and a crown. The water is at its y = 3. */
    private static Model duck(boolean cool) {
        Model m = new Model().ball(8, 6.5, 5, 9.6, 6.6, YELLOW).ball(8, 7, 1, 7, 6, YELLOW);
        m.box(5, 9, -7, 11, 12.4, -2.4, YELLOW).box(6, 11.4, -9, 10, 14.4, -5, YELLOW);
        m.ball(-0.4, 8, 3.4, 4.4, 3.6, "yellow_wool").ball(16.4, 8, 3.4, 4.4, 3.6, "yellow_wool");
        m.ball(8, 18, 10, 6.6, 6.4, YELLOW).box(4.6, 15.2, 15.6, 11.4, 17, 20, ORANGE).box(5.2, 14.2, 15.4, 10.8, 15.2, 18.8, ORANGE);
        if (cool) {
            m.pair(1.6, 18.2, 15.6, 7.4, 21.6, 17, BLACK).box(7, 20.2, 15.8, 9, 21.4, 16.8, BLACK).pair(1.1, 20.2, 9, 1.8, 21.4, 16.6, BLACK).pair(2.6, 20, 16.9, 4, 21, 17.2, WHITE);
            m.box(4, 24, 6, 12, 26, 14, GOLD);
            for (double x : new double[]{4, 7.2, 10.4}) m.box(x, 26, 12.8, x + 1.6, 28.4, 14, GOLD).box(x, 26, 6, x + 1.6, 28.4, 7.2, GOLD);
            for (double z : new double[]{9.2}) m.pair(4, 26, z, 5.2, 28.4, z + 1.6, GOLD);
            m.box(7.3, 24.4, 13.9, 8.7, 25.6, 14.4, "redstone_block");
        } else m.pair(3.4, 18.6, 15.2, 5.6, 21, 16.4, BLACK).pair(3.7, 20, 16.2, 4.5, 20.7, 16.7, WHITE);
        return m;
    }

    private static Model capybara() {
        String fur = "brown_terracotta", dark = BROWN;
        Model m = new Model().box(2.4, 3, -6, 13.6, 13.4, 13, fur).box(3.2, 13.2, -5, 12.8, 14.4, 11.6, fur).box(3, 2.2, -5, 13, 3.2, 12, dark);
        m.pair(2.8, 0, -5, 5.6, 3.4, -1.6, dark).pair(2.8, 0, 8.6, 5.6, 3.4, 12, dark);
        // the head: a long blunt nose, small ears, eyes half shut
        m.box(3.8, 9, 11.6, 12.2, 17, 19.4, fur).box(4.4, 9, 19.2, 11.6, 14.8, 24, fur).box(4.8, 9.4, 23.8, 11.2, 13.8, 24.6, dark).pair(5.6, 12, 24.4, 7, 13, 24.9, BLACK).box(6.4, 10, 24.4, 9.6, 10.4, 24.8, BLACK);
        m.pair(3.6, 16.4, 12.2, 5.4, 18.4, 13.6, dark).pair(3.5, 14.2, 17, 4, 15.4, 18.8, BLACK).pair(3.4, 15.1, 16.8, 4.1, 15.7, 19, dark);
        // an orange on the head, a duckling on the back
        m.ball(8, 19.6, 15.4, 2.7, ORANGE).box(7.7, 22, 15.1, 8.3, 23, 15.7, dark).box(8.2, 22.2, 15, 10, 22.7, 16, LIME);
        m.ball(8, 16.6, -0.6, 2.9, 2.3, YELLOW).ball(8, 20, 1, 2, YELLOW).box(7.2, 19.2, 2.7, 8.8, 19.9, 4, ORANGE).pair(6.5, 20.1, 2.5, 7.1, 20.8, 3, BLACK);
        return m;
    }

    /** A comet stuck in the ground, its tail still burning. */
    private static Model comet() {
        Model m = new Model();
        for (int i = 0; i < 10; i++) {
            double a = Math.PI * 2 * i / 10 + 0.2, r = 13.4 + i % 3;
            m.ball(8 + Math.cos(a) * r, 0.6, 8 + Math.sin(a) * r, 2.6 + i % 3 * 0.6, 1.9 + i % 2, i % 3 == 0 ? "coarse_dirt" : i % 3 == 1 ? "blackstone" : "cobblestone");
        }
        m.cyl(8, 8, 12, 0, 0.7, "coarse_dirt").cyl(8, 8, 9, 0.6, 1, "magma");
        m.ball(8, 6.4, 8, 7.6, "blackstone").box(1.4, 3.6, 1.4, 14.6, 9.6, 14.6, "blackstone").turn(1, 45, 8, 6, 8);
        for (double[] p : new double[][]{{4, 7.4, 14.2}, {11.4, 4.6, 14}, {14, 8, 6.6}, {2, 5, 8}, {8.4, 11, 13.2}, {8, 5.4, 1.4}}) m.ball(p[0], p[1], p[2], 1.9, "magma");
        // the tail: flames that thin out up and back
        String[] fire = {RED, ORANGE, ORANGE, YELLOW, YELLOW};
        for (int i = 0; i < 5; i++) {
            double r = 5.6 - i * 1.05, y = 11.4 + i * 3.6, z = 5 - i * 3.4;
            m.ball(8, y, z, r, fire[i]);
            if (i < 4) m.ball(8 + (i % 2 == 0 ? 1 : -1) * r, y + 1.6, z - 1, r * 0.5, fire[Math.min(4, i + 1)]);
        }
        return m;
    }

    /** Bublina with a crown, waving from a cloud of foam. */
    private static Model bublina() {
        Model m = plinth(-3, -2, 19, 18);
        for (double[] p : new double[][]{{2, 4, 3}, {8, 2.6, 3.2}, {14, 4, 3}, {1.6, 11, 2.8}, {14.4, 11, 2.8}, {8, 13.4, 3}, {4.4, 14, 2.2}, {11.8, 14.2, 2.2}}) m.ball(p[0], 5.4, p[1], p[2], 2.6, "white_wool");
        m.ball(8, 15, 8, 8.8, PINK);
        m.pair(3.6, 14.6, 14.6, 7, 20, 16.6, WHITE).pair(4.8, 15.2, 16.4, 6.8, 18.6, 17, BLACK).pair(5, 17.4, 16.8, 5.8, 18.2, 17.3, WHITE);
        m.box(6, 11.6, 15.6, 10, 12.6, 16.8, BLACK).pair(5.2, 12.4, 15.6, 6.2, 13.4, 16.8, BLACK).pair(1.6, 12.4, 14, 3.8, 13.8, 15, "magenta_concrete");
        // little hands
        m.ball(-1.6, 18, 10.4, 2.2, PINK).ball(17.4, 13, 10.4, 2.2, PINK);
        m.box(4.4, 22.6, 4.4, 11.6, 25, 11.6, GOLD);
        for (double x : new double[]{4.4, 7.3, 10.2}) m.box(x, 25, 10.4, x + 1.4, 27.4, 11.6, GOLD).box(x, 25, 4.4, x + 1.4, 27.4, 5.6, GOLD);
        m.pair(4.4, 25, 7.3, 5.6, 27.4, 8.7, GOLD).box(7.3, 23.2, 11.5, 8.7, 24.4, 12, "redstone_block");
        // bubbles round her
        m.ball(18.6, 23, 4, 2, CYAN).ball(-3.4, 25, 5, 1.6, CYAN).ball(20, 18.4, 7.4, 1.2, CYAN);
        return m;
    }

    private static Model spy() {
        String coat = "terracotta", hat = "gray_terracotta";
        Model m = plinth(-1, 0, 17, 16);
        m.pair(4.8, 4, 6.2, 7.4, 5.4, 11, BLACK).pair(5, 5.4, 6.6, 7.2, 10, 9.4, GRAY);
        // the coat with its collar turned up, belt, tie
        m.box(4, 8.4, 5.4, 12, 20, 10.6, coat).box(3.6, 7.4, 5, 12.4, 10, 11, coat).box(3.8, 12.8, 5.2, 12.2, 14, 10.8, BROWN).box(7.3, 12.6, 10.7, 8.7, 14.2, 11.1, GOLD);
        m.box(6.6, 16, 10.5, 9.4, 20, 10.9, WHITE).box(7.5, 15.4, 10.8, 8.5, 19.6, 11.2, RED).pair(4, 19, 5, 6.2, 22, 11.4, coat).box(4, 19, 4.8, 12, 22.4, 5.8, coat);
        m.pair(9.8, 10.8, 10.5, 10.4, 11.4, 10.9, BLACK).pair(9.8, 15.4, 10.5, 10.4, 16, 10.9, BLACK);
        // the head, dark glasses, the hat pulled down
        m.box(5.2, 20.4, 5.8, 10.8, 26, 10.6, SKIN).box(5, 23.2, 10.4, 7.6, 24.8, 11.1, BLACK).box(8.4, 23.2, 10.4, 11, 24.8, 11.1, BLACK).box(7.4, 24, 10.5, 8.6, 24.6, 11, BLACK).box(7.5, 22, 10.5, 8.5, 23.4, 11.4, SKIN);
        m.box(2.8, 25.6, 3.4, 13.2, 26.5, 13, hat).box(5, 26.5, 5.6, 11, 30, 10.8, hat).box(4.9, 26.5, 5.5, 11.1, 27.8, 10.9, BLACK).box(7, 29.8, 5.8, 9, 30.4, 10.6, hat);
        // one hand in the pocket, the other holds a magnifying glass
        m.box(1.4, 11, 6.4, 4, 19.4, 9.6, coat).box(12, 14, 6.4, 14.6, 19.4, 9.6, coat).box(12, 14, 9.4, 14.6, 16.6, 13.6, coat).box(12.2, 14.2, 13.6, 14.4, 16.4, 15.4, SKIN);
        m.box(12.8, 16, 14, 13.8, 19, 15, BROWN).disc(13.3, 22, 3.4, 14, 15, GOLD).disc(13.3, 22, 2.6, 13.8, 15.2, CYAN).box(11.8, 22.6, 15.1, 12.8, 23.8, 15.4, WHITE);
        return m;
    }
}
