package eu.theredline.core.spy;

import java.awt.image.BufferedImage;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Find the Spy's resource pack art, drawn here: the police uniform and the prisoner's jumpsuit (worn as
 * armour through the equippable component, so they cover the player's own skin) and a 3D handcuffs model.
 * {@link #files()} maps pack paths to a text (JSON) or an image (PNG).
 */
public final class SpyArt {
    private SpyArt() {}

    public static final String POLICE = "spy_police", PRISONER = "spy_prisoner", CUFFS = "spy_cuffs";

    public static Map<String, Object> files() {
        Map<String, Object> m = new LinkedHashMap<>();
        for (String id : new String[]{POLICE, PRISONER}) {
            m.put("assets/rlgmng/equipment/" + id + ".json", "{\"layers\":{\"humanoid\":[{\"texture\":\"rlgmng:" + id + "\"}],"
                    + "\"humanoid_leggings\":[{\"texture\":\"rlgmng:" + id + "\"}]}}");
        }
        m.put("assets/rlgmng/textures/entity/equipment/humanoid/" + POLICE + ".png", policeTop());
        m.put("assets/rlgmng/textures/entity/equipment/humanoid_leggings/" + POLICE + ".png", policeLegs());
        m.put("assets/rlgmng/textures/entity/equipment/humanoid/" + PRISONER + ".png", prisonerTop());
        m.put("assets/rlgmng/textures/entity/equipment/humanoid_leggings/" + PRISONER + ".png", prisonerLegs());
        m.put("assets/rlgmng/items/" + CUFFS + ".json", "{\"model\":{\"type\":\"minecraft:model\",\"model\":\"rlgmng:item/" + CUFFS + "\"}}");
        m.put("assets/rlgmng/models/item/" + CUFFS + ".json", cuffs());
        // the furniture of the maps (shown by item displays)
        for (var model : SpyModels.all().entrySet()) {
            m.put("assets/rlgmng/items/" + model.getKey() + ".json", "{\"model\":{\"type\":\"minecraft:model\",\"model\":\"rlgmng:item/" + model.getKey() + "\"}}");
            m.put("assets/rlgmng/models/item/" + model.getKey() + ".json", model.getValue());
        }
        // the people of the maps
        for (var skin : SpySkins.all().entrySet()) m.put("assets/rlgmng/textures/entity/npc/spy_" + skin.getKey() + ".png", skin.getValue());
        return m;
    }

    // ---------------------------------------------------------------- painting a 64x32 armour layer

    /** A colour for one pixel of one face: face 0 right side, 1 front, 2 left side, 3 back, 4 top, 5 bottom; 0 = clear. */
    private interface Paint {
        int at(int face, int x, int y, int w, int h);
    }

    /** Paints a box part whose texture block starts at (u, v): w wide, h tall, d deep (the skin layout). */
    private static void box(BufferedImage img, int u, int v, int w, int h, int d, Paint p) {
        int[][] sides = {{u, d}, {u + d, w}, {u + d + w, d}, {u + d + w + d, w}};
        for (int f = 0; f < 4; f++)
            for (int x = 0; x < sides[f][1]; x++)
                for (int y = 0; y < h; y++) dot(img, sides[f][0] + x, v + d + y, p.at(f, x, y, sides[f][1], h));
        for (int x = 0; x < w; x++)
            for (int y = 0; y < d; y++) {
                dot(img, u + d + x, v + y, p.at(4, x, y, w, d));
                dot(img, u + d + w + x, v + y, p.at(5, x, y, w, d));
            }
    }

    private static void dot(BufferedImage img, int x, int y, int c) {
        if (c != 0 && x >= 0 && y >= 0 && x < img.getWidth() && y < img.getHeight()) img.setRGB(x, y, c);
    }

    private static int n(int x, int y, int f) {
        long h = x * 374761393L + y * 668265263L + f * 2147483647L;
        h = (h ^ (h >>> 13)) * 1274126177L;
        return (int) ((h ^ (h >>> 16)) & 0xFF);
    }

    /** A colour with a little grain, so cloth doesn't look flat. */
    private static int cloth(int c, int x, int y, int f) {
        double k = 0.92 + n(x, y, f) / 255.0 * 0.14;
        int r = (int) Math.min(255, ((c >> 16) & 255) * k), g = (int) Math.min(255, ((c >> 8) & 255) * k), b = (int) Math.min(255, (c & 255) * k);
        return 0xFF000000 | (r << 16) | (g << 8) | b;
    }

    private static int solid(int c) {
        return 0xFF000000 | c;
    }

    private static BufferedImage layer() {
        return new BufferedImage(64, 32, BufferedImage.TYPE_INT_ARGB);
    }

    // ---------------------------------------------------------------- the police (drawn at twice the resolution: 128x64)

    private static final int NAVY = 0x1f2f55, NAVY_DARK = 0x141f3a, CAP = 0x18264a, GOLD = 0xd9b13b, GOLD_DARK = 0x9c7a1e, BLACK = 0x151515,
            SILVER = 0xc8ccd2, REFLECT = 0xd8e84a, REFLECT_LIGHT = 0xf1f7a8, PIPING = 0x6f8fd0, WHITE = 0xf2f2f2, RED = 0xd22b2b, BLUE = 0x2b5fd2;

    /** Cap (helmet), uniform jacket with badge, radio and reflective bands (chestplate), boots. */
    private static BufferedImage policeTop() {
        BufferedImage img = new BufferedImage(128, 64, BufferedImage.TYPE_INT_ARGB);
        // the peaked cap: crown, a chequered band, a black peak at the front with the badge above it
        box(img, 0, 0, 16, 16, 16, (f, x, y, w, h) -> {
            if (f == 4) return x == 0 || x == 15 || y == 0 || y == 15 ? solid(0x101a33) : cloth(CAP, x, y, 9);
            if (f == 5) return 0;
            if (y <= 3) {
                if (f == 1 && x >= 6 && x <= 9 && y >= 0) return badge(x - 6, y);
                return cloth(CAP, x, y, f);
            }
            if (y <= 5) return ((x / 2) + (y / 2)) % 2 == 0 ? solid(WHITE) : solid(0x1d3a8a); // the chequered band
            if (f == 1 && y <= 7) return y == 6 ? solid(0x0c0c0c) : solid(0x2a2a2a); // the peak
            return 0;
        });
        // the jacket
        box(img, 32, 32, 16, 24, 8, (f, x, y, w, h) -> {
            if (f == 5) return 0;
            if (f == 4) return (x <= 2 || x >= 13) ? solid(NAVY_DARK) : cloth(NAVY, x, y, 4); // epaulettes on the shoulders
            if (y >= 18) return 0; // the belt (leggings) shows below
            // reflective bands round the chest and the waist
            if (y == 11 || y == 12 || y == 16) return (x % 4 == 0) ? solid(REFLECT_LIGHT) : solid(REFLECT);
            if (f == 1) {
                if (y <= 1) return x >= 6 && x <= 9 ? solid(0xdfe6f2) : solid(NAVY_DARK); // collar, shirt under it
                if (x == 8 && y < 18) return solid(SILVER); // the zip
                // the badge on the left chest: a golden shield with a lion
                if (x >= 2 && x <= 5 && y >= 3 && y <= 8) return shield(x - 2, y - 3);
                // the radio on the right chest with its antenna
                if (x >= 11 && x <= 13 && y >= 3 && y <= 8) return y == 3 && x == 13 ? solid(0x444444) : (y == 5 && x == 12 ? solid(0x33ff55) : solid(0x1c1c1c));
                if (x == 13 && y <= 2) return solid(0x2a2a2a);
                if (x >= 10 && x <= 14 && y == 14) return solid(WHITE); // name tag
                return cloth(NAVY, x, y, f);
            }
            if (f == 3) {
                // POLICIE on a reflective panel across the back
                if (y >= 3 && y <= 7) return letters(x, y - 3) ? solid(0x14213d) : solid(REFLECT);
                return cloth(NAVY, x, y, f);
            }
            return cloth(NAVY, x, y, f);
        });
        // sleeves: a shoulder patch with the flag, a reflective band, gloves stay bare hands
        box(img, 80, 32, 8, 24, 8, (f, x, y, w, h) -> {
            if (f == 5) return 0;
            if (f == 4) return cloth(NAVY, x, y, 7);
            if (y >= 20) return 0;
            if (y == 19) return solid(NAVY_DARK);
            if (y == 13 || y == 14) return x % 4 == 0 ? solid(REFLECT_LIGHT) : solid(REFLECT);
            if ((f == 0 || f == 2) && y >= 2 && y <= 7 && x >= 1 && x <= 6) {
                if (y == 2 || y == 7 || x == 1 || x == 6) return solid(GOLD_DARK);
                return y <= 4 ? solid(WHITE) : (x <= 3 ? solid(BLUE) : solid(RED));
            }
            return cloth(NAVY, x, y, f + 10);
        });
        // boots, laced, over the lowest third of the leg
        box(img, 0, 32, 8, 24, 8, (f, x, y, w, h) -> {
            if (f == 4) return 0;
            if (f == 5) return solid(0x0b0b0b);
            if (y < 16) return 0;
            if (y >= 22) return solid(0x0b0b0b);
            if (f == 1 && x >= 3 && x <= 4 && y % 2 == 0) return solid(0x3a3a3a);
            return y == 16 ? solid(0x2a2a2a) : cloth(BLACK, x, y, f + 20);
        });
        return img;
    }

    /** Trousers with a reflective stripe, a duty belt with buckle, holster and pouches. */
    private static BufferedImage policeLegs() {
        BufferedImage img = new BufferedImage(128, 64, BufferedImage.TYPE_INT_ARGB);
        box(img, 32, 32, 16, 24, 8, (f, x, y, w, h) -> {
            if (f >= 4 || y < 18) return 0;
            if (y >= 19 && y <= 22) {
                if (f == 1 && x >= 6 && x <= 9 && y >= 19 && y <= 21) return x == 6 || x == 9 || y == 19 || y == 21 ? solid(SILVER) : solid(0x8a8f96);
                if (f == 0 && x >= 1 && x <= 5) return y == 19 ? solid(0x0e0e0e) : solid(0x262626); // the holster
                if (f == 2 && x >= 2 && x <= 5) return solid(0x2e2e2e); // the cuff pouch
                if (f == 3 && x >= 5 && x <= 10) return solid(0x2a2a2a);
                return y == 19 || y == 22 ? solid(0x0a0a0a) : cloth(BLACK, x, y, f + 30);
            }
            return cloth(NAVY_DARK, x, y, f + 35);
        });
        box(img, 0, 32, 8, 24, 8, (f, x, y, w, h) -> {
            if (f >= 4) return 0;
            if (y >= 12 && y <= 13) return x % 4 == 0 ? solid(REFLECT_LIGHT) : solid(REFLECT);
            if ((f == 0 && (x == 2 || x == 3)) || (f == 2 && (x == 4 || x == 5))) return solid(PIPING);
            if (f == 1 && x == 4 && y < 10) return solid(0x101a33); // the crease
            return cloth(NAVY_DARK, x, y, f + 40);
        });
        return img;
    }

    /** The cap badge: a 4x4 golden emblem. */
    private static int badge(int x, int y) {
        if ((x == 0 || x == 3) && (y == 0 || y == 3)) return solid(CAP);
        return (x == 1 || x == 2) && (y == 1 || y == 2) ? solid(0xf6dc72) : solid(GOLD);
    }

    /** The chest badge: a 4x6 golden shield with a dark middle. */
    private static int shield(int x, int y) {
        if (y == 5 && (x == 0 || x == 3)) return solid(NAVY);
        if (y >= 1 && y <= 3 && (x == 1 || x == 2)) return solid(0x8a1f1f);
        return y == 0 ? solid(0xf6dc72) : solid(GOLD);
    }

    /** "POLICIE" in a 2-row-high pixel font squeezed onto a 16 x 5 panel. */
    private static boolean letters(int x, int y) {
        // 3 columns per letter would not fit 7 letters; draw a strong dark bar with gaps, so the panel reads as lettering
        if (y == 0 || y == 4) return false;
        int[] cols = {1, 1, 0, 1, 1, 0, 1, 0, 1, 0, 1, 1, 0, 1, 0, 1};
        return cols[x] == 1 && !(y == 2 && x % 3 == 0);
    }

    // ---------------------------------------------------------------- the prisoner

    private static final int ORANGE = 0xec7a1c, ORANGE_DARK = 0xc45f10;

    private static BufferedImage prisonerTop() {
        BufferedImage img = layer();
        box(img, 16, 16, 8, 12, 4, (f, x, y, w, h) -> {
            if (f == 5) return 0;
            if (f == 4) return cloth(ORANGE, x, y, 50);
            if (f == 1) {
                if (y == 0 && x >= 3 && x <= 4) return solid(ORANGE_DARK); // the neck
                // a white number patch
                if (y >= 2 && y <= 4 && x >= 4 && x <= 6) return y == 3 && x != 5 ? solid(BLACK) : solid(WHITE);
            }
            if (f == 3 && y >= 2 && y <= 6 && x >= 1 && x <= 6) return y % 2 == 0 ? solid(BLACK) : solid(WHITE);
            return cloth(ORANGE, x, y, f + 50);
        });
        box(img, 40, 16, 4, 12, 4, (f, x, y, w, h) -> {
            if (f == 5) return 0;
            if (f == 4) return cloth(ORANGE, x, y, 57);
            if (y >= 5) return 0;
            return y == 4 ? solid(ORANGE_DARK) : cloth(ORANGE, x, y, f + 60);
        });
        box(img, 0, 16, 4, 12, 4, (f, x, y, w, h) -> {
            if (f == 4) return 0;
            if (f == 5) return solid(0x3a3a3a);
            if (y < 10) return 0;
            return y == 11 ? solid(0x2a2a2a) : solid(0x9a9a9a);
        });
        return img;
    }

    private static BufferedImage prisonerLegs() {
        BufferedImage img = layer();
        box(img, 16, 16, 8, 12, 4, (f, x, y, w, h) -> f >= 4 || y < 8 ? 0 : cloth(ORANGE, x, y, f + 70));
        box(img, 0, 16, 4, 12, 4, (f, x, y, w, h) -> {
            if (f >= 4) return 0;
            return y == 9 ? solid(ORANGE_DARK) : cloth(ORANGE, x, y, f + 80);
        });
        return img;
    }

    // ---------------------------------------------------------------- handcuffs

    /**
     * Real handcuffs: two round steel rings (eight bars each, the slanted ones turned by 45 degrees), each with
     * its lock box and swing arm, joined by a short chain of three links. Held upright like a tool.
     */
    private static String cuffs() {
        StringBuilder e = new StringBuilder();
        for (double cx : new double[]{4.25, 11.75}) {
            double cy = 7.5, rad = 3.0, t = 0.45;
            // straight bars: top, bottom, outer side, inner side
            el(e, cx - 1.3, cy + rad - t, 7.55, cx + 1.3, cy + rad + t, 8.45, "m", null, 0, 0, 0);
            el(e, cx - 1.3, cy - rad - t, 7.55, cx + 1.3, cy - rad + t, 8.45, "m", null, 0, 0, 0);
            el(e, cx - rad - t, cy - 1.3, 7.55, cx - rad + t, cy + 1.3, 8.45, "m", null, 0, 0, 0);
            el(e, cx + rad - t, cy - 1.3, 7.55, cx + rad + t, cy + 1.3, 8.45, "m", null, 0, 0, 0);
            // slanted bars, each turned 45 degrees about its own middle
            double o = rad * 0.7071;
            for (int[] s : new int[][]{{1, 1}, {-1, 1}, {1, -1}, {-1, -1}}) {
                double mx = cx + s[0] * o, my = cy + s[1] * o;
                el(e, mx - 1.3, my - t, 7.6, mx + 1.3, my + t, 8.4, "m", "z", s[0] * s[1] > 0 ? -45 : 45, mx, my);
            }
            // the lock box on the outer side and the ratchet arm across the ring
            double side = cx < 8 ? -1 : 1;
            el(e, cx + side * rad - 1.0, cy - 1.6, 7.2, cx + side * rad + 1.0, cy + 1.6, 8.8, "d", null, 0, 0, 0);
            el(e, cx + side * (rad + 0.6) - 0.3, cy - 0.3, 7.1, cx + side * (rad + 0.6) + 0.3, cy + 0.3, 7.25, "k", null, 0, 0, 0);
        }
        // the chain: three links between the rings, alternately turned
        el(e, 7.0, 7.2, 7.75, 7.9, 7.8, 8.25, "m", null, 0, 0, 0);
        el(e, 7.6, 7.2, 7.7, 8.4, 7.8, 8.3, "d", "x", 45, 8, 7.5);
        el(e, 8.1, 7.2, 7.75, 9.0, 7.8, 8.25, "m", null, 0, 0, 0);
        return "{\"textures\":{\"m\":\"minecraft:block/iron_block\",\"d\":\"minecraft:block/gray_concrete\",\"k\":\"minecraft:block/black_concrete\","
                + "\"particle\":\"minecraft:block/iron_block\"},"
                + "\"elements\":[" + e.substring(0, e.length() - 1) + "],"
                + "\"display\":{"
                + "\"thirdperson_righthand\":{\"rotation\":[-20,90,0],\"translation\":[0,2.5,0.5],\"scale\":[0.6,0.6,0.6]},"
                + "\"thirdperson_lefthand\":{\"rotation\":[-20,-90,0],\"translation\":[0,2.5,0.5],\"scale\":[0.6,0.6,0.6]},"
                + "\"firstperson_righthand\":{\"rotation\":[0,-75,15],\"translation\":[1.5,3.8,0.5],\"scale\":[0.6,0.6,0.6]},"
                + "\"firstperson_lefthand\":{\"rotation\":[0,75,-15],\"translation\":[1.5,3.8,0.5],\"scale\":[0.6,0.6,0.6]},"
                + "\"gui\":{\"rotation\":[0,0,0],\"translation\":[0,0,0],\"scale\":[1.1,1.1,1.1]},"
                + "\"ground\":{\"rotation\":[0,0,0],\"translation\":[0,2,0],\"scale\":[0.5,0.5,0.5]},"
                + "\"head\":{\"rotation\":[0,0,0],\"translation\":[0,0,0],\"scale\":[1,1,1]},"
                + "\"fixed\":{\"rotation\":[0,0,0],\"translation\":[0,0,0],\"scale\":[1,1,1]}}}";
    }

    /** One box of a model; {@code axis} != null turns it by {@code angle} round (ox, oy, 8). */
    private static void el(StringBuilder sb, double x1, double y1, double z1, double x2, double y2, double z2, String tex,
                           String axis, double angle, double ox, double oy) {
        sb.append("{\"from\":[").append(r(x1)).append(',').append(r(y1)).append(',').append(r(z1)).append("],\"to\":[")
                .append(r(x2)).append(',').append(r(y2)).append(',').append(r(z2)).append("],");
        if (axis != null) sb.append("\"rotation\":{\"origin\":[").append(r(ox)).append(',').append(r(oy)).append(",8],\"axis\":\"").append(axis)
                .append("\",\"angle\":").append(angle).append("},");
        sb.append("\"faces\":{");
        String[] faces = {"north", "south", "east", "west", "up", "down"};
        for (int i = 0; i < faces.length; i++) {
            sb.append('"').append(faces[i]).append("\":{\"texture\":\"#").append(tex).append("\"}");
            if (i < faces.length - 1) sb.append(',');
        }
        sb.append("}},");
    }

    private static String r(double v) {
        return String.valueOf(Math.round(v * 1000) / 1000.0);
    }
}
