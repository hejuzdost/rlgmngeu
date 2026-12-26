package eu.theredline.core.bw;

import eu.theredline.core.pl.PlModels;
import eu.theredline.core.pl.PlModels.Hold;
import eu.theredline.core.pl.PlModels.Mat;
import eu.theredline.core.pl.PlModels.Model;

import java.util.LinkedHashMap;
import java.util.Map;

import static eu.theredline.core.pl.PlModels.cloth;
import static eu.theredline.core.pl.PlModels.gem;
import static eu.theredline.core.pl.PlModels.glass;
import static eu.theredline.core.pl.PlModels.light;
import static eu.theredline.core.pl.PlModels.metal;
import static eu.theredline.core.pl.PlModels.stone;
import static eu.theredline.core.pl.PlModels.wood;

/** The 3D models of BedWars, made with the kit of {@link PlModels}: the Core, the team's engine, crystals, the launch pad, gadgets and the four drives. */
public final class BwModels {
    private BwModels() {}

    private static final Mat IRON = metal(0xc0c6d0), STEEL = metal(0x5c6270), BLACK = metal(0x2b2e38), GOLD = metal(0xf2bd3e), RED = metal(0xd12a34), WHITE = metal(0xe9edf4), COPPER = metal(0xc8743e), DARK = wood(0x553620);
    private static final int[] FRONT = {0, 1}, UP = {4};
    private static Map<String, Model> all;

    public static synchronized Map<String, Model> all() {
        if (all != null) return all;
        Map<String, Model> m = new LinkedHashMap<>();
        arena(m);
        gadgets(m);
        drives(m);
        m.forEach((id, s) -> PlModels.paint(s, id.hashCode()));
        return all = m;
    }

    /** What goes into the resource pack: path -> json text or picture. */
    public static Map<String, Object> files() {
        return PlModels.files("bedwars", all());
    }

    private static Model hand() { return new Model(Hold.HAND); }
    private static Model block() { return new Model(Hold.BLOCK); }

    private static void arena(Map<String, Model> m) {
        // the Core: a red-hot heart in a cage of steel with a golden belt
        m.put("bw_core", hand().box(4.5, 4.5, 4.5, 11.5, 11.5, 11.5, light(0xff2f3c)).glow(15).box(5.4, 3, 5.4, 10.6, 13, 10.6, light(0xff7a4a)).turn("y", 45, 8, 8, 8).glow(15).box(6.6, 5.6, 6.6, 9.4, 14, 9.4, light(0xfff0c0)).glow(15)
                .quad(2, 1.6, 2, 3.8, 14.4, 3.8, STEEL).box(1.4, 13.6, 1.4, 14.6, 15.4, 14.6, BLACK).box(1.4, 0.6, 1.4, 14.6, 2.4, 14.6, BLACK).box(4, 15.4, 4, 12, 16.4, 12, GOLD).box(4, -0.4, 4, 12, 0.6, 12, GOLD)
                .pair(1, 6.8, 1, 2.4, 9.2, 15, GOLD).box(2.4, 6.8, 1, 13.6, 9.2, 2.4, GOLD).box(2.4, 6.8, 13.6, 13.6, 9.2, 15, GOLD));
        // where it rises: a low socket with lights
        m.put("bw_core_stand", block().box(-2, 0, -2, 18, 1.6, 18, BLACK).box(0, 1.6, 0, 16, 3, 16, STEEL).box(3, 3, 3, 13, 4, 13, light(0xff3b46)).glow(13).quad(-1.4, 1.6, -1.4, 1.4, 6.4, 1.4, GOLD).quad(-0.8, 6.4, -0.8, 0.8, 7.4, 0.8, light(0xff3b46)).glow(15)
                .box(5, 1.7, -1.6, 11, 3.2, 0, RED).box(5, 1.7, 16, 11, 3.2, 17.6, RED));
        engines(m);
        // crystals over the generators
        for (String[] g : new String[][]{{"diamond", "55d8e8", "b8fbff"}, {"emerald", "25c45a", "a8ffc0"}}) {
            Mat a = gem(Integer.parseInt(g[1], 16)), b = gem(Integer.parseInt(g[2], 16));
            m.put("bw_gem_" + g[0], hand().mid(7, 7, 6, 11, a).glow(10).mid(7, 7, 6, 11, a).turn("y", 45, 8, 8, 8).glow(10).mid(5, 5, 11, 14, b).glow(12).mid(2.6, 2.6, 14, 16.4, b).glow(13).mid(5, 5, 2.4, 6, a).glow(9).mid(2.6, 2.6, -1, 2.4, a).glow(8)
                    .box(0.4, 8, 7.4, 2, 9.6, 9, b).glow(13).box(14, 5, 7, 15.4, 6.4, 8.4, b).glow(13).box(7.4, 10, 0.2, 8.8, 11.4, 1.6, b).glow(13));
        }
        // the armour of a bed
        m.put("bw_shield", hand().pixels(1, 17, 2, 6.8, 9.2, Map.of('R', RED, 'W', WHITE, 'G', GOLD), 4, "GGGGGGG", "GRRWWWG", "GRRWWWG", "GWWRRRG", "GWWRRRG", ".GWRRG.", "..GGG..", "...G...").box(6.4, 7.6, 6.2, 9.6, 10.8, 9.8, light(0xffe27a)).turn("z", 45, 8, 9.2, 8).glow(13));
        // the launch pad: a plate with arrows, a spring under it
        m.put("bw_pad", block().box(-6, 0, -6, 22, 1, 22, BLACK).box(-5, 1, -5, 21, 1.8, 21, RED).art(UP, "..........................", "..........................", "............WW............", "...........WWWW...........", "..........WWWWWW..........", ".........WWWWWWWW.........", "........WWWW..WWWW........", ".......WWWW....WWWW.......", "............GG............", "...........GGGG...........",
                "..........GGGGGG..........", ".........GGGGGGGG.........", "........GGGG..GGGG........", ".......GGGG....GGGG.......", "............WW............", "...........WWWW...........", "..........WWWWWW..........", ".........WWWWWWWW.........", "........WWWW..WWWW........", ".......WWWW....WWWW.......", "..........................", "..........................", "..........................", "..........................", "..........................", "..........................").glow(9)
                .quad(-6.6, 0.4, -6.6, -3.4, 2.6, -3.4, GOLD).pair(-6.2, 1, -2, -5, 2.4, 18, light(0xffd34d)).glow(14));
    }

    /** The engine over a team's generator, better with every level of the forge. */
    private static void engines(Map<String, Model> m) {
        Mat[] body = {STEEL, IRON, GOLD, gem(0x3fd0e6), gem(0xe02a4a)}, head = {IRON, COPPER, WHITE, WHITE, GOLD};
        for (int t = 0; t < 5; t++) {
            Model s = hand().box(3.5, 0, 1, 12.5, 6, 15, body[t]).box(5, -2, 2.4, 11, 0, 13.6, BLACK);
            // two rows of cylinders leaning apart
            for (int i = 0; i < 4; i++) {
                double z = 1.8 + i * 3.3;
                s.box(2.6, 5, z, 6.4, 11, z + 2.4, head[t]).turn("z", 22.5, 6, 5, 8).box(9.6, 5, z, 13.4, 11, z + 2.4, head[t]).turn("z", -22.5, 10, 5, 8);
            }
            s.box(2.2, 11, 1.4, 6.8, 12.6, 14.8, RED).turn("z", 22.5, 6, 5, 8).box(9.2, 11, 1.4, 13.8, 12.6, 14.8, RED).turn("z", -22.5, 10, 5, 8);
            // the fan and its belt
            s.box(4.4, 1, -0.6, 11.6, 8, 0.2, BLACK).box(7.3, 0.4, -1.4, 8.7, 9, -0.6, WHITE).box(3.8, 3.8, -1.4, 12.2, 5.2, -0.6, WHITE).box(7, 3.5, -2, 9, 5.5, -0.4, GOLD);
            // pipes
            s.pair(0.6, 3, 3, 2.4, 4.8, 17, t == 0 ? BLACK : COPPER).pair(0.4, 2.8, 17, 2.6, 5, 18.6, IRON);
            if (t >= 2) s.box(6.4, 8, 5, 9.6, 14, 11, BLACK).box(5.8, 13.4, 4.4, 10.2, 15.6, 11.6, IRON);
            if (t >= 3) s.pair(0.9, 3.2, 18.6, 2.1, 4.6, 22, light(0x5ad8ff)).glow(15);
            if (t == 4) s.box(7, 15.6, 6, 9, 18.6, 10, light(0xff5a2e)).glow(15).pair(1.1, 3.5, 22, 1.9, 4.3, 24.5, light(0xffffff)).glow(15);
            m.put("bw_engine_" + t, s);
        }
    }

    private static void gadgets(Map<String, Model> m) {
        // the thief: a drone with a claw and a mask over its eyes
        m.put("bw_drone", hand().box(4, 6, 4, 12, 10, 12, BLACK).box(5, 10, 5, 11, 11.2, 11, RED).box(4.6, 6.8, 3.4, 11.4, 9.2, 4.2, WHITE).art(FRONT, "KRRKRRK", "KRRKRRK").glow(9).pair(0, 8.6, 1.6, 4, 9.8, 3, STEEL).pair(0, 8.6, 13, 4, 9.8, 14.4, STEEL)
                .pair(-1.6, 10, 0.2, 4.4, 10.5, 4.6, glass(0xcfe9ff)).pair(-1.6, 10, 11.4, 4.4, 10.5, 15.8, glass(0xcfe9ff)).pair(1, 9.8, 2, 2, 11, 3, GOLD).pair(1, 9.8, 13, 2, 11, 14, GOLD)
                .box(7.4, 3, 7.4, 8.6, 6, 8.6, IRON).pair(4.6, 0.6, 7.2, 5.8, 3, 8.8, GOLD).box(4.6, 2.6, 7.2, 11.4, 3.6, 8.8, GOLD));
        // the drill
        Model drill = hand().box(4, 4, 9, 12, 12, 17, RED).box(5, 5, 16.6, 11, 11, 18, BLACK).box(3.4, 6.4, 10, 12.6, 9.6, 15, WHITE).box(6.6, 0, 12, 9.4, 4, 15, BLACK).box(5, 12, 11, 11, 13.4, 15, GOLD);
        for (int i = 0; i < 6; i++) {
            double r = 3.6 - i * 0.58;
            drill.box(8 - r, 8 - r, 7 - i * 2, 8 + r, 8 + r, 9 - i * 2, i % 2 == 0 ? IRON : STEEL).turn("z", i % 2 == 0 ? 0 : 45, 8, 8, 8);
        }
        m.put("bw_drill", drill);
        // the foam grenade: a can with a pin
        m.put("bw_foam", hand().box(4.4, 1, 4.4, 11.6, 12, 11.6, metal(0x3a9be0)).box(4, 0, 4, 12, 1.4, 12, IRON).box(4, 4, 4, 12, 9, 12, WHITE).art(new int[]{0, 1, 2, 3}, "........", "..CCC...", ".CCCCCC.", "CCCCCCCC", "........").box(5, 12, 5, 11, 13.4, 11, IRON).box(6.6, 13.4, 6.6, 9.4, 15.6, 9.4, BLACK).box(9.4, 13.6, 7.2, 13, 14.8, 8.8, RED).box(12, 9, 7.2, 13.2, 14, 8.8, RED).box(2.8, 13, 7.6, 6.6, 13.8, 8.4, GOLD).box(2, 11, 7.6, 2.8, 15.6, 8.4, GOLD));
        // the mechanic's station: a box of tools with an aerial and a green cross
        m.put("bw_station", block().box(2, 0, 3, 14, 9, 13, RED).box(1.4, 8, 2.4, 14.6, 10, 13.6, BLACK).box(5, 10, 7, 6.2, 13, 9, STEEL).box(9.8, 10, 7, 11, 13, 9, STEEL).box(5, 12.4, 7, 11, 13.6, 9, STEEL)
                .box(4, 1, 2.6, 12, 8, 3.2, WHITE).art(FRONT, "...LL...", "...LL...", ".LLLLLL.", ".LLLLLL.", "...LL...", "...LL...").glow(10).box(4, 1, 12.8, 12, 8, 13.4, WHITE).art(FRONT, "...LL...", "...LL...", ".LLLLLL.", ".LLLLLL.", "...LL...", "...LL...").glow(10)
                .box(12.6, 10, 11, 13.4, 20, 11.8, IRON).box(12, 19.6, 10.4, 14, 21.4, 12.4, light(0x7dff6a)).glow(15).quad(1, 0, 2, 2.6, 2, 3.6, GOLD));
    }

    /** The pictures of the four drives, and the rev counter. */
    private static void drives(Map<String, Model> m) {
        // Turbo: a snail of a turbocharger with a flame
        m.put("bw_drive_turbo", hand().box(2, 3, 4, 12, 13, 12, IRON).box(3.4, 1.6, 4.4, 10.6, 14.4, 11.6, IRON).box(4, 5, 2.6, 10, 11, 4.4, BLACK).box(6.4, 4.4, 2, 7.6, 11.6, 3, GOLD).box(3.4, 7.4, 2, 10.6, 8.6, 3, GOLD).box(10, 10, 5, 16, 14, 11, STEEL).box(15.4, 9.4, 4.4, 17, 14.6, 11.6, RED)
                .box(17, 10.6, 6, 20, 13.4, 10, light(0xff8a2e)).glow(15).box(20, 11.4, 7, 22, 12.6, 9, light(0xffe27a)).glow(15));
        // Titan: a piston like a fist
        m.put("bw_drive_titan", hand().box(3, 7, 4, 13, 15, 12, STEEL).box(2.4, 12.6, 3.4, 13.6, 14, 12.6, BLACK).box(2.4, 9.6, 3.4, 13.6, 11, 12.6, BLACK).box(3.4, 15, 4.4, 12.6, 16.4, 11.6, GOLD).box(6.4, -1, 6.4, 9.6, 7, 9.6, IRON).box(4.6, -3, 5, 11.4, 0.6, 11, IRON).box(6.6, -2.2, 4.6, 9.4, 0, 11.4, RED));
        // Ghost: an exhaust cloud with eyes
        m.put("bw_drive_ghost", hand().box(3, 4, 4, 13, 14, 12, glass(0xd9d2ff)).box(4.4, 13.4, 5, 11.6, 16, 11, glass(0xd9d2ff)).pair(3, 0.6, 4.6, 5.8, 4, 11.4, glass(0xb9adff)).box(6.6, 1.8, 4.6, 9.4, 4, 11.4, glass(0xb9adff)).pair(4.6, 8.4, 3.4, 7, 11.6, 4.4, light(0x6a3cff)).glow(15).box(6.8, 5.6, 3.4, 9.2, 7, 4.4, stone(0x2a1f45)));
        // Mechanic: a wrench over a nut
        m.put("bw_drive_mechanic", hand().box(6.6, 1, 6.8, 9.4, 12, 9.2, IRON).turn("z", 45, 8, 8, 8).box(4.6, 11.4, 6.4, 11.4, 14, 9.6, IRON).turn("z", 45, 8, 8, 8).pair(4.6, 14, 6.4, 6.6, 17.4, 9.6, IRON).turn("z", 45, 8, 8, 8)
                .box(5.4, -2, 6.4, 10.6, 1.6, 9.6, IRON).turn("z", 45, 8, 8, 8).box(9.6, 1, 5, 15.4, 6.8, 7, GOLD).box(10.8, 2.2, 4.6, 14.2, 5.6, 7.4, BLACK));
        // the rev counter
        m.put("bw_revs", hand().box(1, 1, 6, 15, 15, 10, BLACK).box(0, 3, 6.4, 16, 13, 9.6, STEEL).box(3, 0, 6.4, 13, 16, 9.6, STEEL).box(2, 2, 5.4, 14, 14, 6.2, metal(0x14161c)).art(FRONT, "....WWWW....", "..W......R..", ".W........R.", "............", "W.........RR", "W......RR..R", "W....RRR...R", ".....RR.....", ".W........R.", "..W......R..", "............", "............").glow(8));
    }
}
