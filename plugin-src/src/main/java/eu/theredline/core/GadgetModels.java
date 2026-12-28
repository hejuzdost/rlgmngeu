package eu.theredline.core;

import eu.theredline.core.pl.PlModels;
import eu.theredline.core.pl.PlModels.Hold;
import eu.theredline.core.pl.PlModels.Mat;
import eu.theredline.core.pl.PlModels.Model;

import java.awt.image.BufferedImage;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Random;

import static eu.theredline.core.pl.PlModels.cloth;
import static eu.theredline.core.pl.PlModels.gem;
import static eu.theredline.core.pl.PlModels.light;
import static eu.theredline.core.pl.PlModels.metal;
import static eu.theredline.core.pl.PlModels.stone;
import static eu.theredline.core.pl.PlModels.veil;
import static eu.theredline.core.pl.PlModels.wood;

/**
 * What the lobby gadgets look like: the thing in the hand ("gd_" + the cosmetic's id) and everything they put into the
 * world, made with the kit of {@link PlModels}. The front of a model is north (low z). Things that stand on the ground
 * have their bottom at y = 0, things that fly have their middle at 8/8/8. Flat pictures (graffiti, bubbles, portals)
 * are drawn in {@link #sprites}.
 */
public final class GadgetModels {
    private GadgetModels() {}

    private static final Mat IRON = metal(0xc0c6d0), STEEL = metal(0x5c6270), BLACK = metal(0x2b2e38), GOLD = metal(0xf2bd3e), RED = metal(0xd12a34), WHITE = metal(0xeef1f6),
            YELLOW = cloth(0xffd83a), DUCK = cloth(0xffdf4a), ORANGE = cloth(0xf58a1f), PAPER = cloth(0xf7f5ee), CREAM = cloth(0xfff4de), BROWN = wood(0x7a5230), PORCELAIN = metal(0xf4f6fa);
    private static final int[] FRONT = {0}, UP = {4}, FACES = {0, 1}, AROUND = {0, 1, 2, 3}, ALL = {0, 1, 2, 3, 4, 5};
    /** The colours of the piano's keys, the balloons, the candy... */
    static final int[] HUES = {0xff4f58, 0xff8f2e, 0xffd23a, 0x9be03c, 0x35c96b, 0x33d1c6, 0x3aa0ff, 0x5b6cff, 0xa65cff, 0xff62c4};
    /** How many graffiti there are. */
    static final int GRAFFITI = 9;

    private static Map<String, Model> all;

    /** Has this gadget a thing of its own to hold? */
    static boolean has(String id) {
        return all().containsKey("gd_" + id);
    }

    public static synchronized Map<String, Model> all() {
        if (all != null) return all;
        Map<String, Model> m = new LinkedHashMap<>();
        common(m);
        rare(m);
        epic(m);
        legendary(m);
        m.forEach((id, s) -> PlModels.paint(s, id.hashCode()));
        return all = m;
    }

    /** What goes into the resource pack: path -> json text or picture. */
    public static Map<String, Object> files() {
        Map<String, Object> out = PlModels.files("gadget", all());
        sprites().forEach((id, img) -> {
            out.put("assets/rlgmng/items/" + id + ".json", "{\"model\":{\"type\":\"minecraft:model\",\"model\":\"rlgmng:item/gadget/" + id + "\"}}");
            out.put("assets/rlgmng/models/item/gadget/" + id + ".json", "{\"parent\":\"minecraft:item/generated\",\"textures\":{\"layer0\":\"rlgmng:item/gadget/" + id + "\"}}");
            out.put("assets/rlgmng/textures/item/gadget/" + id + ".png", img);
            if (img.getHeight() > img.getWidth()) out.put("assets/rlgmng/textures/item/gadget/" + id + ".png.mcmeta", "{\"animation\":{\"frametime\":2,\"interpolate\":true}}");
        });
        return out;
    }

    private static Model hand() { return new Model(Hold.HAND); }
    private static Model block() { return new Model(Hold.BLOCK); }
    private static Model gun() { return new Model(Hold.GUN); }
    private static Model tool() { return new Model(Hold.TOOL); }

    /** Eight bars round the middle: a frame from {@code in} to {@code out} (units from the middle) between two heights. */
    private static Model octagon(Model s, double out, double in, double y1, double y2, int glow, Mat... of) {
        double half = out * 0.42, w = out - in, c = (out + half) / 2 - w * 0.36, len = (out - half) * 1.42 / 2 + w * 0.2;
        s.box(8 - half, y1, 8 - out, 8 + half, y2, 8 - in, of[0]).glow(glow).box(8 - half, y1, 8 + in, 8 + half, y2, 8 + out, of[0]).glow(glow)
                .box(8 - out, y1, 8 - half, 8 - in, y2, 8 + half, of[0]).glow(glow).box(8 + in, y1, 8 - half, 8 + out, y2, 8 + half, of[0]).glow(glow);
        Mat k = of[of.length - 1];
        for (int i = 0; i < 4; i++) {
            double x = 8 + (i % 2 == 0 ? -c : c), z = 8 + (i < 2 ? -c : c);
            s.box(x - len, y1 + 0.1, z - w / 2, x + len, y2 - 0.12, z + w / 2, k).turn("y", i == 0 || i == 3 ? 45 : -45, x, 8, z).glow(glow);
        }
        return s;
    }

    /** Boxes that together read as a ball of radius r round x/y/z. */
    private static Model sphere(Model s, double x, double y, double z, double r, Mat m) {
        double[][] k = {{0.97, 0.42, 0.42}, {0.42, 0.97, 0.42}, {0.42, 0.42, 0.97}, {0.82, 0.68, 0.42}, {0.82, 0.42, 0.68}, {0.68, 0.82, 0.42}, {0.42, 0.82, 0.68}, {0.68, 0.42, 0.82}, {0.42, 0.68, 0.82}, {0.66, 0.66, 0.66}};
        for (double[] b : k) s.box(x - b[0] * r, y - b[1] * r, z - b[2] * r, x + b[0] * r, y + b[1] * r, z + b[2] * r, m);
        return s;
    }

    // ================================================================ common

    private static void common(Map<String, Model> m) {
        // the trampoline: blue pads round a black net, on iron legs
        Mat pad = cloth(0x2f74e8), pad2 = cloth(0xffd23a), net = cloth(0x23252e);
        String[] star = {"..........WWWWWW..........", ".......WWW......WWW.......", ".....WW............WW.....", "....W................W....", "...W........GG........W...", "..W.........GG.........W..", "..W........GGGG........W..", ".W.....GGGGGGGGGGGG.....W.", ".W......GGGGGGGGGG......W.", ".W........GGGGGG........W.",
                ".W.......GGGGGGGG.......W.", ".W.......GGG..GGG.......W.", "..W.....GG......GG.....W..", "..W....................W..", "...W..................W...", "....W................W....", ".....WW............WW.....", ".......WWW......WWW.......", "..........WWWWWW.........."};
        m.put("gd_tramp_frame", legs(octagon(block(), 21, 16, 10, 12, 0, pad, pad2)));
        m.put("gd_tramp_net", hand().box(-8.6, 7.6, -1, 24.6, 8.2, 17, net).box(-1, 7.5, -8.6, 17, 8.1, 24.6, net).box(-5.4, 7.7, -5.4, 21.4, 8.3, 21.4, net).art(UP, star));
        m.put("gd_trampoline", legs(octagon(block(), 21, 16, 10, 12, 0, pad, pad2)).box(-8.6, 10.6, -1, 24.6, 11.2, 17, net).box(-1, 10.5, -8.6, 17, 11.1, 24.6, net).box(-5.4, 10.7, -5.4, 21.4, 11.3, 21.4, net).art(UP, star));

        // a banana, and the peel that is left of it
        m.put("gd_banana", hand().pixels(0, 16, 1.25, 6.6, 9.4, Map.of('Y', YELLOW, 'y', cloth(0xe0ae1c), 'B', BROWN, 'L', cloth(0xffef9a)), 0,
                "...........B.", "..........BB.", "..........YB.", ".........YYy.", ".........LYy.", "........LYYy.", ".......LYYYy.", "......LYYYy..", "...LLLYYYYy..", ".BLYYYYYYy...", ".BYYYYYyy....", "..yyyyyy.....").box(9, 6, 6, 11, 11, 10, YELLOW).box(5, 3.4, 6, 10, 6.4, 10, YELLOW));
        Model peel = hand().box(6.4, 1, 6.4, 9.6, 4.4, 9.6, YELLOW).box(7.2, 4.4, 7.2, 8.8, 7, 8.8, cloth(0xe0ae1c)).box(7.4, 7, 7.4, 8.6, 7.8, 8.6, BROWN);
        for (int i = 0; i < 4; i++) {
            boolean x = i % 2 == 0, plus = i > 1;
            double a = plus ? 9 : 0, b = plus ? 16 : 7, t = plus ? 16 : -1.4, t2 = plus ? 17.4 : 0;
            if (x) peel.box(a, 2, 6.4, b, 3, 9.6, YELLOW).turn("z", plus ? -22.5 : 22.5, plus ? 9 : 7, 3, 8).box(a, 1.4, 6.8, b, 2, 9.2, CREAM).turn("z", plus ? -22.5 : 22.5, plus ? 9 : 7, 3, 8).box(t, 1.8, 7, t2, 3, 9, BROWN).turn("z", plus ? -22.5 : 22.5, plus ? 9 : 7, 3, 8);
            else peel.box(6.4, 2, a, 9.6, 3, b, YELLOW).turn("x", plus ? 22.5 : -22.5, 8, 3, plus ? 9 : 7).box(6.8, 1.4, a, 9.2, 2, b, CREAM).turn("x", plus ? 22.5 : -22.5, 8, 3, plus ? 9 : 7).box(7, 1.8, t, 9, 3, t2, BROWN).turn("x", plus ? 22.5 : -22.5, 8, 3, plus ? 9 : 7);
        }
        m.put("gd_peel", peel);

        // a bottle of soap with the wand in it
        Mat soap = cloth(0xff6fb5), film = veil(0x9fe8ff);
        m.put("gd_bubbles", hand().mid(8, 6, 0, 8.4, soap).mid(6, 8, 0, 8.4, soap).mid(7.4, 7.4, 0.4, 8.4, soap).mid(8.4, 8.4, 2.4, 6.4, WHITE).art(AROUND, "..CC....", ".C..C.C.", ".C..C...", "..CC....").mid(5, 5, 8.4, 10, WHITE)
                .box(7.4, 10, 7.4, 8.6, 14, 8.6, GOLD).box(5, 13.6, 7.3, 11, 14.8, 8.7, GOLD).box(5, 19.6, 7.3, 11, 20.8, 8.7, GOLD).pair(3.8, 14.6, 7.3, 5, 19.8, 8.7, GOLD).box(5, 14.8, 7.8, 11, 19.6, 8.2, film).glow(6));

        // the grappling gun and its flying hook
        Mat rope = cloth(0xb98a52);
        m.put("gd_grappling_hook", gun().box(5, 2, 5.6, 11, 11, 10.4, STEEL).box(0.6, 2.6, 6.8, 5, 5, 9.2, BROWN).box(4.4, 4, 4.4, 10, 8.6, 11.6, rope).box(5.4, 3.4, 4, 9, 9.2, 4.6, BLACK).box(5.4, 3.4, 11.4, 9, 9.2, 12, BLACK).box(6, 11, 6.4, 10, 14, 9.6, BLACK)
                .box(7.2, 14, 7.2, 8.8, 20, 8.8, IRON).box(3.4, 18.6, 7.4, 12.6, 20, 8.6, IRON).box(7.4, 18.6, 3.4, 8.6, 20, 12.6, IRON).pair(3, 15.4, 7.2, 4.4, 19.4, 8.8, IRON).box(7.2, 15.4, 3, 8.8, 19.4, 4.4, IRON).box(7.2, 15.4, 11.6, 8.8, 19.4, 13, IRON).box(6.8, 20, 6.8, 9.2, 21, 9.2, RED));
        m.put("gd_hook", hand().box(7.2, 7.2, 4, 8.8, 8.8, 15, IRON).box(3, 7.4, 4, 13, 8.6, 5.4, IRON).box(7.4, 3, 4, 8.6, 13, 5.4, IRON).pair(2.6, 7.2, 5, 4, 8.8, 9.4, IRON).box(7.2, 2.6, 5, 8.8, 4, 9.4, IRON).box(7.2, 12, 5, 8.8, 13.4, 9.4, IRON).box(6.8, 6.8, 2.8, 9.2, 9.2, 4, RED).box(6.8, 6.8, 14, 9.2, 9.2, 16, rope));

        // the confetti cannon: a striped cone full of paper
        Model cone = gun();
        for (int i = 0; i < 8; i++) cone.mid(3 + i, 3 + i, 1 + i * 1.7, 2.7 + i * 1.7, i % 2 == 0 ? cloth(0xff4f9a) : cloth(0xfff2f8));
        cone.mid(11.4, 11.4, 14.2, 15.4, GOLD).box(7.4, -3, 7.4, 8.6, 1, 8.6, GOLD);
        double[][] bits = {{4, 16.6, 5}, {9, 18, 4}, {11, 16.4, 9}, {6, 19, 9}, {4.6, 17, 11}, {8.4, 16.2, 7}, {10, 20, 11}, {7, 21.4, 6}, {3, 19.6, 8}};
        for (int i = 0; i < bits.length; i++) cone.box(bits[i][0], bits[i][1], bits[i][2], bits[i][0] + 1.8, bits[i][1] + 1.2, bits[i][2] + 1.8, cloth(HUES[i])).turn(i % 2 == 0 ? "x" : "z", 22.5, bits[i][0], bits[i][1], bits[i][2]);
        m.put("gd_confetti_cannon", cone);
    }

    private static Model legs(Model s) {
        s.quad(-6.6, 0, -6.6, -4.6, 10.2, -4.6, IRON);
        return s.pair(-13, 0, 2, -11, 10, 4, IRON).pair(-13, 0, 12, -11, 10, 14, IRON).quad(-7.2, 0, -7.2, -4, 1, -4, BLACK);
    }

    // ================================================================ rare

    private static void rare(Map<String, Model> m) {
        // the cream pie, and what it leaves on a face
        Mat crust = cloth(0xd99a4e), cherry = metal(0xe02438);
        m.put("gd_pie", hand().mid(16, 10, 1, 4.4, crust).mid(10, 16, 1, 4.4, crust).mid(14, 14, 0.6, 4.2, crust).mid(13, 9, 4, 6.4, CREAM).mid(9, 13, 4, 6.4, CREAM).mid(11.4, 11.4, 4, 6.2, CREAM).mid(8, 8, 6.2, 8, CREAM).mid(5, 5, 8, 9.2, CREAM).mid(3, 3, 9.2, 12, cherry).box(7.6, 12, 7.6, 8.4, 14, 8.4, wood(0x4a7a2a)).turn("z", 22.5, 8, 12, 8)
                .quad(3.2, 6, 3.2, 5, 7.6, 5, CREAM));
        Map<Character, Mat> cream = Map.of('W', CREAM, 'w', cloth(0xe9d6b4), 'K', BLACK, 'R', cherry);
        m.put("gd_cream", hand().pixels(2.6, 14, 0.9, 6.4, 8.6, cream, 0, "...WWWW.....", ".WWWWWWWW.W.", ".WWWWWWWWWW.", "WWWWWWWWWWW.", "WWKKWWWKKWWW", "WWKKWWWKKWWW", "WWWWWWWWWWWW", ".WWWWWWWWWW.", ".wWWWWWWWWw.", "..WWwWWWwW..", "..wW.wWw.W..", "...w..w..w..").box(6.8, 7, 4.6, 9, 9.2, 6.6, cherry)
                .box(4.6, 11.4, 5.6, 9, 13, 6.6, CREAM).box(8.4, 4.4, 5.7, 11.4, 6.2, 6.6, CREAM));

        // the ducklings
        m.put("gd_duck", duck());
        m.put("gd_duck_cool", duck().box(4.8, 8, 1.4, 11.2, 9.8, 2.2, BLACK).pair(4.8, 8.8, 2.2, 5.4, 9.6, 6, BLACK));
        m.put("gd_duck_bow", duck().box(7.4, 10.4, 3.6, 8.6, 11.8, 5, cloth(0xff4f9a)).pair(5, 10.2, 3.8, 7.4, 12.6, 4.8, cloth(0xff4f9a)));
        m.put("gd_ducklings", duck());

        // a spray can
        m.put("gd_spray", hand().mid(6, 8, 0, 11, RED).mid(8, 6, 0, 11, RED).mid(7.2, 7.2, 0, 11.2, RED).mid(8.4, 8.4, 2.4, 8, WHITE).art(AROUND, ".RR.R...", ".R.RR...", ".RR.R...", ".R.RRRR.", "........").mid(6, 6, 11, 12.4, IRON).mid(3.4, 3.4, 12.4, 15, WHITE).box(7.4, 13.4, 5.2, 8.6, 14.4, 6.4, BLACK)
                .box(7, 12.8, 1.4, 9, 15, 4.6, cloth(0xff4f9a)).box(5.4, 11.8, -1.6, 10.6, 16, 1.4, cloth(0xff8fc0)));

        // the beach ball: four coloured quarters with white caps
        Model ball = hand();
        int[] quarter = {0xff4048, 0xfdfdf8, 0x2f8cff, 0xffd23a};
        double[][] k = {{7.8, 3.2, 3.2}, {3.2, 7.6, 3.2}, {3.2, 3.2, 7.8}, {6.6, 5.2, 3.6}, {6.6, 3.2, 5.4}, {5.4, 6.4, 3.4}, {3.4, 6.4, 5.4}, {5.4, 3.2, 6.6}, {3.6, 5.2, 6.6}, {5.3, 5.3, 5.3}};
        for (int q = 0; q < 4; q++) for (double[] b : k) {
            double x1 = q == 0 || q == 3 ? 8 - b[0] : 8, x2 = q == 0 || q == 3 ? 8 : 8 + b[0], z1 = q < 2 ? 8 - b[2] : 8, z2 = q < 2 ? 8 : 8 + b[2];
            ball.box(x1, 8 - b[1], z1, x2, 8 + b[1], z2, cloth(quarter[q]));
        }
        m.put("gd_beach_ball", ball.box(6, -0.1, 6, 10, 16.1, 10, WHITE));

        // the grumpy cloud, and the happy one it turns into
        for (boolean happy : new boolean[]{false, true}) {
            Mat a = cloth(happy ? 0xffffff : 0x7d8597), b = cloth(happy ? 0xe6f1ff : 0x626a7c), c = cloth(happy ? 0xf6faff : 0x959db0);
            Model s = hand().box(-1, 4, 3, 17, 11, 13, a).box(-5, 5, 5, 21, 10, 11.6, b).box(2, 10, 4, 9, 15.6, 12, c).box(8, 10, 3.6, 14.6, 14, 12.4, a).box(4, 9, 1.6, 12, 12, 14.4, c).box(1, 3, 4, 15, 5, 12, b);
            if (happy) s.pair(4, 7, 2.2, 5.6, 9.6, 3, BLACK).pair(1.8, 5.6, 2.4, 3.8, 6.8, 3, cloth(0xffa3b8)).box(6, 5.4, 2.4, 10, 6.4, 3, BLACK).pair(5, 6, 2.4, 6, 7, 3, BLACK);
            else s.pair(3.8, 6.4, 2.2, 6, 8.6, 3, WHITE).pair(4.6, 6.4, 1.9, 6, 8, 2.8, BLACK).box(2.8, 8.4, 1.6, 6.8, 9.6, 3, BLACK).turn("z", -22.5, 5, 9, 2).box(9.2, 8.4, 1.6, 13.2, 9.6, 3, BLACK).turn("z", 22.5, 11, 9, 2).box(6.4, 4.6, 2.2, 9.6, 5.4, 3, BLACK);
            m.put(happy ? "gd_cloud_happy" : "gd_cloud", s);
        }
        m.put("gd_rain_cloud", hand().box(0, 7, 3, 16, 13, 12, cloth(0x7d8597)).box(-3, 8, 5, 19, 12, 11, cloth(0x626a7c)).box(3, 12, 4, 9, 16.4, 11, cloth(0x959db0)).box(8, 12, 4, 13.6, 15, 11, cloth(0x7d8597)).pair(3.8, 9, 2.4, 6, 11, 3.2, BLACK)
                .box(7, 1.6, 7, 10, 7, 9, light(0xffe14a)).glow(15).box(5.6, -2, 7.2, 8.6, 2.6, 8.8, light(0xffe14a)).glow(15).box(1.6, 2, 7, 2.8, 5, 8.2, gem(0x4ab4ff)).box(12.4, 0.6, 7, 13.6, 3.8, 8.2, gem(0x4ab4ff)).box(14, 3.6, 7, 15, 6, 8.2, gem(0x4ab4ff)));

        // the giant piano: its keys, dark and lit
        m.put("gd_key", block().box(0.3, 0, -14, 15.7, 1.8, 30, WHITE).box(0.6, 1.8, -13.6, 15.4, 2, 29.6, metal(0xfdfdfa)));
        m.put("gd_key_black", block().box(3, 0, -4, 13, 3.6, 20, BLACK).box(3.6, 3.6, -3.4, 12.4, 4, 19.4, metal(0x3b3f4c)));
        m.put("gd_key_black_on", block().box(3, 0, -4, 13, 3.6, 20, light(0xc07bff)).glow(15));
        for (int i = 0; i < HUES.length; i++) m.put("gd_key_on_" + i, block().box(0.3, 0, -14, 15.7, 2, 30, light(HUES[i])).glow(15));
        m.put("gd_note", hand().box(7.6, 2, 7, 12, 5.6, 9, GOLD).box(7.4, 4, 7.2, 8.8, 14, 8.8, GOLD).box(4, 11.6, 7.2, 7.6, 14, 8.8, GOLD).box(4, 9.4, 7.2, 5.2, 12, 8.8, GOLD));
        m.put("gd_piano", hand().box(-2, 5, 4, 18, 9, 16, BLACK).box(-2, 9, 11, 18, 14, 16, BLACK).box(-1, 9, 4.6, 17, 9.6, 11, WHITE).art(UP, "S.KK.KK.S.KK.KK.S.", "S.KK.KK.S.KK.KK.S.", "S.KK.KK.S.KK.KK.S.", "S..S..S.S..S..S.S.", "S..S..S.S..S..S.S.", "S..S..S.S..S..S.S.")
                .box(-1, 10.4, 10.4, 17, 13.4, 11.2, RED).art(FRONT, "..................", "...G..G..G..G.....", "..................").quad(-1.6, 0, 4.4, 0.4, 5, 6.4, GOLD));
    }

    private static Model duck() {
        Mat wing = cloth(0xf0c12c);
        return hand().box(4.8, 1, 4.4, 11.2, 5.6, 12.4, DUCK).box(5.4, 1.6, 3.8, 10.6, 5, 13, DUCK).box(6, 4, 12.4, 10, 6.6, 14.6, DUCK).box(5.2, 5, 2.2, 10.8, 10.6, 7.4, DUCK).box(6, 10.4, 3, 10, 11.4, 6.6, DUCK)
                .box(6.2, 6.4, 0, 9.8, 7.8, 2.4, ORANGE).box(6.6, 5.8, 0.6, 9.4, 6.4, 2.4, cloth(0xd9701a)).pair(4.9, 8, 2.9, 5.6, 9.6, 4.4, BLACK).pair(4.8, 8.9, 2.8, 5.2, 9.5, 3.4, WHITE).pair(4, 2.2, 5.8, 5, 5, 11.6, wing).pair(5.4, 0, 6, 7.4, 1, 9.4, ORANGE);
    }

    // ================================================================ epic

    private static void epic(Map<String, Model> m) {
        // the piñata: a llama in paper stripes; balloons hold it up, candy is inside
        Model s = hand();
        int[] stripe = {0xff4f9a, 0xffd23a, 0x33c9e8, 0x7bdc4a, 0xff8f2e, 0xa65cff};
        for (int i = 0; i < 4; i++) s.box(3 - (i % 2) * 0.4, 4 + i * 2, 2, 13 + (i % 2) * 0.4, 6 + i * 2, 16, cloth(stripe[i]));
        for (int i = 0; i < 3; i++) s.quad(3.4 - (i % 2) * 0.3, -2 + i * 2, 2.8 - (i % 2) * 0.3, 6.4, i * 2, 5.8, cloth(stripe[(i + 3) % 6]));
        for (int i = 0; i < 5; i++) s.box(5 - (i % 2) * 0.3, 11 + i * 2, 0.6 - (i % 2) * 0.3, 11 + (i % 2) * 0.3, 13 + i * 2, 5.6, cloth(stripe[(i + 4) % 6]));
        s.box(5.4, 16, -4, 10.6, 20, 1, cloth(0xffd23a)).box(5.8, 16.4, -4.8, 10.2, 18.4, -4, WHITE).pair(4.6, 18.8, -1.6, 5.4, 20.4, 0, BLACK).pair(5, 21, 2, 6.8, 24.4, 3.6, cloth(0xff4f9a)).box(6, 11, 16, 10, 14, 18, cloth(0xff4f9a)).box(3, 12, 6, 13, 13, 12, cloth(0xe02438));
        m.put("gd_pinata", s);
        int[] bal = {0, 2, 6};
        for (int i = 0; i < 3; i++) {
            Mat c = metal(HUES[bal[i]]);
            m.put("gd_balloon_" + i, hand().mid(9, 9, 5, 15, c).mid(10.6, 7, 6.4, 14, c).mid(7, 10.6, 6.4, 14, c).mid(6.6, 6.6, 3.4, 16.4, c).mid(2, 2, 2, 3.4, c).box(5.4, 11, 3.2, 6.8, 13.4, 3.7, WHITE).box(7.8, -16, 7.8, 8.2, 2, 8.2, PAPER));
            Mat d = metal(HUES[(bal[i] * 2 + 5) % 10]);
            m.put("gd_candy_" + i, hand().box(4.6, 5, 5, 11.4, 11, 11, d).box(6.6, 4.8, 4.8, 9.4, 11.2, 11.2, WHITE).pair(2.6, 6.4, 6.4, 4.6, 9.6, 9.6, d).pair(0.6, 4.6, 5.4, 2.6, 11.4, 10.6, d));
        }

        // bowling: the ball, a pin, and both for the hand
        Mat glossy = metal(0x5b2aa8);
        m.put("gd_bowl_ball", sphere(hand(), 8, 8, 8, 8, glossy).box(6, 15, 6, 7.2, 15.9, 7.2, BLACK).box(8.8, 15, 6, 10, 15.9, 7.2, BLACK).box(7.3, 15, 9, 8.7, 15.9, 10.4, BLACK));
        m.put("gd_pin", pin(hand(), 8, 8, 1));
        m.put("gd_bowling", sphere(pin(pin(hand(), 3.4, 11, 1), 12, 12, 1), 8.6, 5.6, 4, 5.6, glossy).box(6.8, 9.6, 0.4, 7.8, 10.6, 1.4, BLACK).box(9, 9.6, 0.4, 10, 10.6, 1.4, BLACK));

        // the rewind: a video cassette; the clock that runs backwards
        m.put("gd_rewind", hand().box(-2, 2, 5.4, 18, 14, 10.6, BLACK).box(-1, 8.6, 4.8, 17, 13.4, 5.6, PAPER).art(FRONT, "RRRRRRRRRRRRRRRRRR", "....R...R.........", "...RR..RR..KK.KKK.", "..RRR.RRR.........", "...RR..RR..KKK.KK.").box(0, 3, 5, 5.6, 7.6, 5.6, veil(0xbfd4e6)).box(10.4, 3, 5, 16, 7.6, 5.6, veil(0xbfd4e6)).pair(1.8, 4.2, 4.8, 3.8, 6.4, 5.6, WHITE).box(6.4, 3.4, 5, 9.6, 7.2, 5.6, STEEL));
        String[] face = {"....GGGGGG....", "..GGWWWWWWGG..", ".GWWWWKWWWWWG.", ".GWWWWWWWWWWG.", "GWWWWWWWWWWWWG", "GWWWWWWWWWWWWG", "GWKWWWWWWWWKWG", "GWWWWWWWWWWWWG", "GWWWWWWWWWWWWG", "GWWWWWWWWWWWWG", ".GWWWWWWWWWWG.", ".GWWWWKWWWWWG.", "..GGWWWWWWGG..", "....GGGGGG...."};
        m.put("gd_clock", hand().pixels(1, 15, 1, 7, 9, Map.of('G', GOLD, 'W', cloth(0xfffbea), 'K', BLACK), 0, face).box(6.4, 15, 7, 9.6, 17, 9, GOLD));
        m.put("gd_clock_hand", hand().box(7.4, 7.4, 7.6, 8.6, 13, 8.4, RED).box(7, 7, 7.4, 9, 9, 8.6, BLACK));

        // the size mushroom: one half to grow, the other to shrink
        Mat dot = cloth(0xfffaf0);
        m.put("gd_mushroom", hand().mid(5, 5, 0, 7, cloth(0xf3e4c4)).mid(6, 6, 0, 1.6, cloth(0xe6d2a8)).box(1, 6, 1, 8, 10, 15, metal(0xe0303a)).box(8, 6, 1, 15, 10, 15, metal(0x2f86ff)).box(2.4, 10, 2.4, 8, 12.6, 13.6, metal(0xe0303a)).box(8, 10, 2.4, 13.6, 12.6, 13.6, metal(0x2f86ff)).box(4.4, 12.6, 4.4, 8, 14, 11.6, metal(0xe0303a)).box(8, 12.6, 4.4, 11.6, 14, 11.6, metal(0x2f86ff))
                .box(2.6, 7, 0.7, 5.2, 9.4, 1.2, dot).box(10, 6.8, 0.7, 12.4, 9.2, 1.2, dot).box(0.7, 7, 5, 1.2, 9.6, 8, dot).box(14.8, 7, 8, 15.3, 9.6, 11, dot).box(4, 12.4, 5, 6.4, 13, 7, dot).box(9.4, 13.8, 7, 11, 14.3, 9, dot).box(5.4, 13.8, 8.4, 7.4, 14.3, 10.4, dot));

        // the paint gun: a glass tank and paint running down the nozzle
        m.put("gd_paint_blaster", gun().box(5, 1, 5.4, 11, 12, 10.6, WHITE).box(0.6, 2, 6.8, 5, 4.6, 9.2, BLACK).box(3.2, 4.6, 6.8, 5, 8, 7.6, BLACK).box(11, 2, 5, 16, 9.4, 11, veil(0xd8f0ff)).box(11.6, 2.4, 5.6, 15.4, 5, 10.4, cloth(0xff4f9a)).box(11.6, 5, 5.6, 15.4, 7, 10.4, cloth(0x3aa0ff)).box(11.6, 7, 5.6, 15.4, 8.8, 10.4, cloth(0xffd23a)).box(12, 9.4, 6.4, 15, 10.6, 9.6, BLACK)
                .box(5.6, 12, 6, 10.4, 17, 10, STEEL).box(5, 17, 5.4, 11, 19, 10.6, cloth(0xff4f9a)).box(5.8, 19, 6.2, 10.2, 20.2, 9.8, cloth(0xff8fc0)).box(4.4, 14.6, 7, 5.6, 17.6, 8.4, cloth(0xff4f9a)).box(7, 15, 4.6, 8.4, 18, 5.8, cloth(0xff4f9a)));

        // the cat cannon: a pink barrel with a cat's face round its mouth
        Mat pink = metal(0xff9ec7);
        m.put("gd_kitty_cannon", gun().mid(8, 8, 0, 4, BLACK).mid(9, 9, 4, 15, pink).mid(10.4, 10.4, 13, 16.6, pink).mid(9.4, 9.4, 6, 7.4, GOLD).box(-0.4, 3, 6.8, 4, 5.6, 9.2, BROWN).mid(7, 7, 16.4, 16.8, BLACK).box(4.6, 13.6, 2.2, 6.4, 15.6, 2.9, BLACK).box(9.6, 13.6, 2.2, 11.4, 15.6, 2.9, BLACK).box(7.3, 13, 2.2, 8.7, 14, 2.9, RED)
                .pair(2.6, 16.6, 5, 5.8, 19, 8, pink).pair(3.2, 19, 5.6, 5.2, 21, 7.4, pink).pair(3.4, 16.8, 4.8, 5, 18.6, 5.2, cloth(0xff5c93)).pair(0.6, 12.8, 2.6, 3.6, 13.3, 3.1, WHITE).pair(0.6, 14.4, 2.6, 3.6, 14.9, 3.1, WHITE));

        // the mirror ball
        Model disco = sphere(hand(), 8, 8, 8, 8, gem(0xc9d3e6));
        Random r = new Random(7);
        double[][] f = {{0.42, 0.42, 0.985}, {0.66, 0.66, 0.67}};
        for (double[] b : f) for (int axis = 0; axis < 3; axis++) {
            double[] h = axis == 0 ? new double[]{b[2], b[0], b[1]} : axis == 1 ? new double[]{b[0], b[2], b[1]} : new double[]{b[0], b[1], b[2]};
            String[] rows = new String[8];
            for (int y = 0; y < 8; y++) {
                StringBuilder q = new StringBuilder();
                for (int x = 0; x < 8; x++) q.append((x + y) % 2 == 0 ? '.' : "WSCPWSW".charAt(r.nextInt(7)));
                rows[y] = q.toString();
            }
            disco.box(8 - h[0] * 8, 8 - h[1] * 8, 8 - h[2] * 8, 8 + h[0] * 8, 8 + h[1] * 8, 8 + h[2] * 8, gem(0xdfe7f5)).art(ALL, rows);
        }
        m.put("gd_disco_ball", disco.box(7.2, 15.6, 7.2, 8.8, 18, 8.8, GOLD).box(7.7, 18, 7.7, 8.3, 26, 8.3, STEEL));
    }

    private static Model pin(Model s, double x, double z, double k) {
        double[][] w = {{0, 1.4, 3.4}, {1.4, 7, 4.8}, {7, 9, 4}, {9, 10.6, 3}, {12.4, 13.4, 2.6}, {14.2, 17.2, 3.4}, {17.2, 18, 2.4}};
        for (double[] b : w) for (int t = 0; t < 2; t++) {
            double h = b[2] * k / 2;
            s.box(x - h, b[0] * k, z - h, x + h, b[1] * k, z + h, PORCELAIN);
            if (t == 1) s.turn("y", 45, x, 8, z);
        }
        for (double y : new double[]{10.6, 13.3}) s.box(x - 1.5 * k, y * k, z - 1.5 * k, x + 1.5 * k, (y + 1.8 - (y > 11 ? 0.9 : 0)) * k, z + 1.5 * k, RED);
        return s;
    }

    // ================================================================ legendary

    private static void legendary(Map<String, Model> m) {
        // the flying saucer with somebody in it, and its beam
        Mat hull = metal(0xaeb8cc), belly = metal(0x70798f);
        Model u = hand();
        octagon(u, 22, 14, 6, 9, 0, hull, hull).mid(32, 20, 5, 10, hull).mid(20, 32, 5, 10, hull).mid(27, 27, 5.2, 9.8, hull).mid(20, 20, 3, 5.2, belly).mid(12, 12, 1.6, 3, light(0x8affc8)).glow(15).mid(20, 20, 10, 11.6, belly);
        for (int i = 0; i < 4; i++) {
            Mat l = light(i % 2 == 0 ? 0xffe14a : 0xff5ad0);
            double d = 20.8;
            if (i < 2) u.box(8 - 1.6, 8.6, 8 + (i == 0 ? -d - 1 : d - 1), 8 + 1.6, 10, 8 + (i == 0 ? -d + 1 : d + 1), l).glow(15);
            else u.box(8 + (i == 2 ? -d - 1 : d - 1), 8.6, 8 - 1.6, 8 + (i == 2 ? -d + 1 : d + 1), 10, 8 + 1.6, l).glow(15);
        }
        u.quad(-6.8, 8.6, -6.8, -4.6, 10, -4.6, light(0x5af0ff)).glow(15);
        Mat alien = cloth(0x7be04a);
        u.box(6.4, 11, 6.8, 9.6, 14, 9.2, alien).box(4.8, 13.6, 5, 11.2, 18, 11, alien).pair(5, 14.6, 4.4, 7.4, 16.8, 5.2, BLACK).pair(5.4, 16, 4.2, 6.2, 16.6, 4.6, WHITE);
        u.mid(16, 16, 11.6, 17.6, veil(0x9fe8ff)).mid(12.4, 12.4, 17.6, 20.4, veil(0x9fe8ff));
        m.put("gd_ufo", u);
        m.put("gd_beam", hand().mid(16, 16, 0, 16, veil(0x9dffcf)).glow(15).mid(15.6, 15.6, 0, 16, veil(0x9dffcf)).turn("y", 45, 8, 8, 8).glow(15));

        // the rocket toilet
        m.put("gd_toilet", hand().box(5, 1, 4, 11, 4, 13, PORCELAIN).box(4, 0, 3, 12, 1.4, 14, PORCELAIN).box(3.4, 4, 0.6, 12.6, 8, 12.4, PORCELAIN).box(4.2, 3, 1.6, 11.8, 4.6, 12, PORCELAIN).box(5, 7.9, 2, 11, 8.3, 10, light(0x4ab4ff)).glow(6).box(3, 8, 0, 13, 9, 2, WHITE).pair(3, 8, 2, 5, 9, 10, WHITE).box(3, 8, 10, 13, 9, 12, WHITE)
                .box(2, 7, 12, 14, 17, 16, PORCELAIN).box(1.4, 17, 11.4, 14.6, 18.4, 16.4, WHITE).box(3, 14.4, 11.2, 5.6, 15.4, 12, GOLD).box(3, 9, 10.8, 13, 16, 12, WHITE)
                .pair(-3, 2, 5.4, 1.6, 11, 10, RED).pair(-2.4, 11, 6, 1, 13.4, 9.4, WHITE).pair(-1.6, 13.4, 6.8, 0.2, 15.4, 8.6, RED).pair(-2.6, 0, 5.8, 1.2, 2, 9.6, BLACK).pair(-4.4, 1.6, 7, -3, 6, 8.4, WHITE).pair(1.6, 6, 7, 3.6, 7.4, 8.4, STEEL).pair(-3.2, 7, 5.2, 1.8, 8.4, 10.2, GOLD));
        // the portal gun
        m.put("gd_portal_gun", gun().box(4.6, 2, 4.6, 11.4, 11, 11.4, WHITE).box(5.4, 0, 5.4, 10.6, 2, 10.6, BLACK).box(0.4, 3, 6.8, 4.6, 5.6, 9.2, BLACK).box(4.2, 6, 4.2, 11.8, 7.2, 11.8, BLACK).box(6.4, 11, 6.4, 9.6, 17, 9.6, light(0x4ab4ff)).glow(15).box(5.6, 11, 5.6, 10.4, 12.4, 10.4, BLACK)
                .pair(3.4, 9, 7.2, 5, 18, 8.8, WHITE).pair(4.6, 17, 7.2, 6.4, 19.4, 8.8, WHITE).box(7.2, 9, 3.4, 8.8, 18, 5, WHITE).box(7.2, 17, 4.6, 8.8, 19.4, 6.4, WHITE).box(7.2, 9, 11, 8.8, 18, 12.6, WHITE).box(7.2, 17, 9.6, 8.8, 19.4, 11.4, WHITE).box(6.8, 17, 6.8, 9.2, 18.4, 9.2, light(0xff9a2e)).glow(15).box(5.6, 7.8, 4.3, 7.4, 10, 4.6, light(0x4ab4ff)).glow(12).box(8.6, 7.8, 4.3, 10.4, 10, 4.6, light(0xff9a2e)).glow(12));

        // the paper plane: folded wings getting wider to the back, the edges of an airmail letter
        Model p = hand().box(7.5, 2.4, -6, 8.5, 8, 26, cloth(0xdedace)).box(7.6, 4.6, -12, 8.4, 8, -6, cloth(0xdedace));
        for (int i = 0; i < 10; i++) {
            double z = -15 + i * 4.1, w = 1.2 + i * 2.05;
            p.pair(8 - w, 8 + i * 0.04, z, 8, 8.8 + i * 0.04, z + 4.1, i % 3 == 2 ? cloth(0xeeebe0) : PAPER);
            p.pair(8 - w - 1, 8.1 + i * 0.04, z + 0.6, 8 - w, 8.7 + i * 0.04, z + 4.1, i % 2 == 0 ? RED : metal(0x2f6fe0));
        }
        m.put("gd_paper_plane", p.pair(6, 8.4, 6, 7.4, 10.4, 26, cloth(0xe6e3d8)));

        // the mirror the doubles come out of
        Map<Character, Mat> mir = Map.of('G', GOLD, 'C', gem(0xa9e6ff), 'W', gem(0xe9fbff), 'K', BLACK, 'R', RED);
        m.put("gd_mirror", tool().mid(2, 2, -3, 5, BLACK).mid(3, 3, -4, -2.6, GOLD).mid(4, 2.4, 5, 6.4, GOLD).pixels(1, 21, 1, 7, 9, mir, 0, "....GGGGGG....", "..GGCCCCWWGG..", ".GCCCCCWWCCCG.", ".GCCCCWWCCCCG.", "GCCKCCCCCKCCCG", "GCCKCCCCCKCCCG", "GCCCCCCCCCCWCG", "GCKCCCCCCCKWCG", "GCCKKKKKKKWCCG", ".GCCCCCCCWCCG.", ".GCCCCCCCCCCG.", "..GGCCCCCCGG..", "....GGGGGG....", "......GG......").box(6.6, 20.6, 6.6, 9.4, 22.4, 9.4, RED));

        // the black hole: the ball of nothing and the burning disc round it
        Mat dark = metal(0x0c0a14);
        m.put("gd_hole_core", sphere(hand(), 8, 8, 8, 8, dark));
        Model disc = octagon(octagon(hand(), 22, 17.6, 7.8, 8.2, 13, light(0x8a3cff), light(0x6a2be0)), 18, 13, 7.7, 8.3, 15, light(0xff7a2e), light(0xff9a4a));
        m.put("gd_hole_disc", octagon(disc, 13, 10, 7.6, 8.4, 15, light(0xfff0c0), light(0xffd98a)));
        m.put("gd_black_hole", octagon(octagon(sphere(hand(), 8, 8, 8, 6.4, dark), 15, 11.6, 7.6, 8.4, 14, light(0x9a4cff), light(0x7a3bf0)), 11.6, 8.4, 7.5, 8.5, 15, light(0xff8a3e), light(0xffb35a)));
    }

    // ================================================================ flat pictures

    private static Map<String, BufferedImage> sprites;

    static synchronized Map<String, BufferedImage> sprites() {
        if (sprites != null) return sprites;
        Map<String, BufferedImage> m = new LinkedHashMap<>();
        m.put("gd_bubble", bubble(false));
        m.put("gd_bubble_gold", bubble(true));
        m.put("gd_portal_blue", portal(0x1d7bff, 0x8fe0ff));
        m.put("gd_portal_orange", portal(0xff6a10, 0xffd98a));
        for (int i = 0; i < GRAFFITI; i++) m.put("gd_spray_" + i, graffiti(ART[i], i));
        return sprites = m;
    }

    private static int argb(int a, double r, double g, double b) {
        return Math.max(0, Math.min(255, a)) << 24 | (int) Math.max(0, Math.min(255, r)) << 16 | (int) Math.max(0, Math.min(255, g)) << 8 | (int) Math.max(0, Math.min(255, b));
    }

    /** A soap bubble: a thin rainbow skin, brighter to the edge, with a glint. */
    private static BufferedImage bubble(boolean gold) {
        int n = 32;
        BufferedImage i = new BufferedImage(n, n, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < n; y++) for (int x = 0; x < n; x++) {
            double dx = x - 15.5, dy = y - 15.5, d = Math.sqrt(dx * dx + dy * dy) / 15.5;
            if (d > 1) continue;
            java.awt.Color c = gold ? new java.awt.Color(0xffd84a) : java.awt.Color.getHSBColor((float) (0.5 + 0.28 * Math.sin(Math.atan2(dy, dx) * 1.5 + 0.6)), 0.42f, 1f);
            double a = 26 + 205 * Math.pow(d, 6);
            i.setRGB(x, y, argb((int) a, c.getRed(), c.getGreen(), c.getBlue()));
        }
        for (int[] g : new int[][]{{9, 6, 3}, {8, 7, 3}, {7, 8, 3}, {6, 9, 2}, {6, 11, 1}, {23, 22, 2}, {22, 23, 2}}) for (int k = 0; k < g[2]; k++) i.setRGB(g[0] + k, g[1], argb(235, 255, 255, 255));
        return i;
    }

    /** A portal, eight frames: a glowing rim and light swirling into the dark. */
    private static BufferedImage portal(int rim, int lit) {
        int n = 32, frames = 8;
        BufferedImage i = new BufferedImage(n, n * frames, BufferedImage.TYPE_INT_ARGB);
        for (int f = 0; f < frames; f++) for (int y = 0; y < n; y++) for (int x = 0; x < n; x++) {
            double dx = (x - 15.5) / 8.4, dy = (y - 15.5) / 15.6, d = Math.sqrt(dx * dx + dy * dy);
            if (d > 1) continue;
            double an = Math.atan2(dy, dx), swirl = 0.5 + 0.5 * Math.sin(an * 2 + d * 7 - f * Math.PI * 2 / frames);
            double k = d > 0.94 ? 0.75 : d > 0.8 ? 1.25 : 0.18 + 0.55 * swirl * (0.35 + d * 0.7);
            int c = d > 0.8 && d <= 0.9 || d < 0.8 && swirl > 0.86 ? lit : rim;
            i.setRGB(x, y + f * n, argb(d > 0.8 ? 255 : 225, (c >> 16 & 255) * k, (c >> 8 & 255) * k, (c & 255) * k));
        }
        return i;
    }

    private static final Map<Character, Integer> CAN = Map.ofEntries(Map.entry('R', 0xf0283c), Map.entry('r', 0xa3142c), Map.entry('W', 0xffffff), Map.entry('K', 0x17141d), Map.entry('Y', 0xffd62e), Map.entry('y', 0xf09a18), Map.entry('G', 0x5fe04a), Map.entry('g', 0x1f9a3c),
            Map.entry('B', 0x35a8ff), Map.entry('b', 0x1f5fe0), Map.entry('P', 0xff62c4), Map.entry('p', 0xa03cf0), Map.entry('S', 0xc4cad4), Map.entry('C', 0x4ff0e6));

    /** The pictures the can knows, 16 x 16. */
    private static final String[][] ART = {
            {"................", "................", "..RRRRR..RRRRR..", ".RRRRRR.RRRRRR..", ".RR.....RR......", ".RR.....RR......", ".rr.rrr.rr.rrr..", ".rr..rr.rr..rr..", ".rr..rr.rr..rr..", ".rrrrrr.rrrrrr..", "..rrrr...rrrr...", "................", "..YYYYYYYYYYYY..", "...yyyyyyyyyy...", "................", "................"},
            {"................", ".....YYYYYY.....", "...YYYYYYYYYY...", "..YYYYYYYYYYYY..", "..YYKKYYYYKKYY..", ".YYYKKYYYYKKYYY.", ".YYYKKYYYYKKYYY.", ".YYYYYYYYYYYYYY.", ".YYKYYYYYYYYKYY.", ".YYKKYYYYYYKKYY.", ".YYYKKKKKKKKYYY.", "..YYYKRRRRKYYY..", "..YYYYKRRKYYYY..", "...yyyyyyyyyy...", ".....yyyyyy.....", "................"},
            {"................", "................", ".Y.....YY.....Y.", ".Y.....YY.....Y.", ".YY...YYYY...YY.", ".YYY..YYYY..YYY.", ".YYYYYYYYYYYYYY.", ".YYYYYYYYYYYYYY.", ".YYYYYYYYYYYYYY.", ".YRRYYYBBYYYRRY.", ".YRRYYYBBYYYRRY.", ".yyyyyyyyyyyyyy.", "................", ".yyyyyyyyyyyyyy.", "................", "................"},
            {"................", "................", "..GGGGGGGGGGGG..", "..GgGGGGGGgGGG..", "..GKKKGGGGKKKG..", "..GKKKGGGGKKKG..", "..GKKKGGGGKKKG..", "..GGGGKKKKGGGG..", "..gGGGKKKKGGGG..", "..GGKKKKKKKKGG..", "..GGKKKKKKKKGG..", "..GGKKGggGKKGG..", "..GgKKGGGGKKgG..", "..GGGGGGGGGGGG..", "................", "................"},
            {"................", "................", "...RRR....RRR...", "..RWWRR..RRRRR..", ".RWWRRRRRRRRRRR.", ".RWRRRRRRRRRRRR.", ".RRRRRRRRRRRRRR.", ".RRRRRRRRRRRRRR.", "..RRRRRRRRRRRR..", "...RRRRRRRRRR...", "....rRRRRRRr....", ".....rRRRRr.....", "......rrrr......", ".......rr.......", "................", "................"},
            {"................", "....WWWWWWWW....", "...WWWWWWWWWW...", "..WWWWWWWWWWWW..", "..WWWWWWWWWWWW..", "..WKKKWWWWKKKW..", "..WKKRKWWKRKKW..", "..WKKKKWWKKKKW..", "..WWKKWWWWKKWW..", "..SWWWWKKWWWWS..", "...SWWWKKWWWS...", "....WWWWWWWW....", "....WKWKKWKW....", "....WKWKKWKW....", ".....S.SS.S.....", "................"},
            {"................", ".......YYYYYY...", "......YYYYYY....", ".....YYYYYY.....", "....YYYYYY......", "...YYYYYY.......", "..YYYYYYYYYY....", "..YYYYYYYYY.....", "......YYYY......", ".....YYYY.......", "....YYYY........", "...yYYY.........", "...yYY..........", "..yYY...........", "..yy............", "................"},
            {"................", ".....YYYY.......", "....YYYYYY......", "...YYYYKKY......", "...YYYYKKYY.....", ".yyyYYYYYYY.....", "yyyyyYYYYYY.....", "...YYYYYYY......", "....YYYYYYYY..Y.", "...YYYYYYYYYYYY.", "..YYYYYyyyYYYYY.", "..YYYYYYyyyYYYY.", "..YYYYYYYYYYYY..", "...yyyyyyyyyy...", ".BBBBBBBBBBBBBB.", "...bbbb..bbbb..."},
            {"................", "................", "P...P..PP..P...P", "P...P.PPPP.P...P", "P...P.P..P.P...P", "P.P.P.P..P.P.P.P", "p.p.p.p..p.p.p.p", "ppppp.p..p.ppppp", "ppppp.pppp.ppppp", ".p.p...pp...p.p.", "................", "CCCCCCCCCCCCCCCC", ".CCCCCCCCCCCCCC.", "................", "................", "................"},
    };

    /** Sprayed on: a dark rim, light from the upper left, paint running down and specks round it. */
    private static BufferedImage graffiti(String[] art, long seed) {
        int n = 32;
        Random r = new Random(seed * 31 + 5);
        int[][] on = new int[n][n];
        for (int y = 0; y < n; y++) for (int x = 0; x < n; x++) {
            Integer c = CAN.get(art[y / 2].charAt(x / 2));
            on[y][x] = c == null ? -1 : c;
        }
        // the paint runs
        for (int k = 0; k < 7; k++) {
            int x = 3 + r.nextInt(26), y = 31;
            while (y > 0 && on[y][x] < 0) y--;
            if (y <= 0) continue;
            int c = on[y][x];
            for (int l = 1; l <= 2 + r.nextInt(5) && y + l < n; l++) on[y + l][x] = c;
        }
        BufferedImage i = new BufferedImage(n, n, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < n; y++) for (int x = 0; x < n; x++) {
            int c = on[y][x];
            if (c >= 0) {
                double k = 0.94 + r.nextDouble() * 0.1 + (y > 0 && on[y - 1][x] < 0 ? 0.12 : 0);
                i.setRGB(x, y, argb(255, (c >> 16 & 255) * k, (c >> 8 & 255) * k, (c & 255) * k));
                continue;
            }
            boolean rim = false;
            int near = -1;
            for (int dy = -2; dy <= 2; dy++) for (int dx = -2; dx <= 2; dx++) {
                int yy = y + dy, xx = x + dx;
                if (yy < 0 || xx < 0 || yy >= n || xx >= n || on[yy][xx] < 0) continue;
                near = on[yy][xx];
                if (Math.abs(dx) + Math.abs(dy) <= 1) rim = true;
            }
            if (rim) i.setRGB(x, y, 0xFF17141D);
            else if (near >= 0 && r.nextInt(5) == 0) i.setRGB(x, y, 170 << 24 | near);
        }
        return i;
    }
}
