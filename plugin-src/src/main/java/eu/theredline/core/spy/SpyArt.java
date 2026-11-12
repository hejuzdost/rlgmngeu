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

    // ---------------------------------------------------------------- the police

    private static final int NAVY = 0x22345f, NAVY_DARK = 0x172440, CAP = 0x1a2747, GOLD = 0xd9b13b, BLACK = 0x161616, SILVER = 0xc8ccd2,
            REFLECT = 0xe6f04a, PIPING = 0x6f8fd0, WHITE = 0xf2f2f2, RED = 0xd22b2b, BLUE = 0x2b5fd2;

    /** Cap (helmet), shirt with badge and the POLICIE band on the back (chestplate), boots. */
    private static BufferedImage policeTop() {
        BufferedImage img = layer();
        // the cap: crown and band all round, a black peak at the front, the badge above it; the face stays clear
        box(img, 0, 0, 8, 8, 8, (f, x, y, w, h) -> {
            if (f == 4) return cloth(CAP, x, y, 9);
            if (f == 5) return 0;
            if (y <= 1) return cloth(CAP, x, y, f);
            if (y == 2) return f == 1 && (x == 3 || x == 4) ? solid(GOLD) : solid(BLACK);
            if (y == 3 && f == 1) return solid(0x0c0c0c);
            return 0;
        });
        // the shirt: collar, buttons, badge on the chest, shoulder straps; the bottom rows show the belt (leggings)
        box(img, 16, 16, 8, 12, 4, (f, x, y, w, h) -> {
            if (f == 5) return 0;
            if (f == 4) return cloth(NAVY, x, y, 4);
            if (y >= 9) return 0;
            if (f == 1) {
                if (y == 0 && (x <= 1 || x >= 6)) return solid(NAVY_DARK);
                if (y == 0) return solid(0xdfe6f2); // shirt collar under the jacket
                if (x == 4 && y % 2 == 1) return solid(SILVER);
                if ((x == 1 || x == 2) && (y == 2 || y == 3)) return solid(GOLD);
                if (y == 5 && x != 4) return solid(NAVY_DARK); // pockets
                return cloth(NAVY, x, y, f);
            }
            if (f == 3) {
                if (y == 3 || y == 5) return solid(REFLECT);
                // POLICIE in tiny dark letters on a reflective band
                if (y == 4) return x % 2 == 0 ? solid(0x2a2a2a) : solid(REFLECT);
                return cloth(NAVY, x, y, f);
            }
            return cloth(NAVY, x, y, f);
        });
        // sleeves with a flag patch on the shoulder; hands stay bare
        box(img, 40, 16, 4, 12, 4, (f, x, y, w, h) -> {
            if (f == 5) return 0;
            if (f == 4) return cloth(NAVY, x, y, 7);
            if (y >= 10) return 0;
            if (y == 9) return solid(NAVY_DARK);
            if ((f == 0 || f == 2) && y >= 1 && y <= 2 && x >= 1 && x <= 2)
                return solid(y == 1 ? WHITE : (x == 1 ? BLUE : RED));
            return cloth(NAVY, x, y, f + 10);
        });
        // boots: the lowest third of the legs
        box(img, 0, 16, 4, 12, 4, (f, x, y, w, h) -> {
            if (f == 4) return 0;
            if (f == 5) return solid(0x0b0b0b);
            if (y < 8) return 0;
            if (y == 11) return solid(0x0b0b0b);
            if (y == 8) return solid(0x2a2a2a);
            return cloth(BLACK, x, y, f + 20);
        });
        return img;
    }

    /** Trousers with light piping on the sides and a belt with a buckle and a holster. */
    private static BufferedImage policeLegs() {
        BufferedImage img = layer();
        box(img, 16, 16, 8, 12, 4, (f, x, y, w, h) -> {
            if (f >= 4 || y < 9) return 0;
            if (y == 10 && f == 1 && (x == 3 || x == 4)) return solid(SILVER);
            if (y >= 9 && f == 0 && x >= 1 && x <= 2) return solid(0x2b2b2b); // holster
            return y == 9 ? solid(0x0e0e0e) : cloth(BLACK, x, y, f + 30);
        });
        box(img, 0, 16, 4, 12, 4, (f, x, y, w, h) -> {
            if (f >= 4) return 0;
            if (f == 0 && x == 1 || f == 2 && x == 2) return solid(PIPING);
            return cloth(NAVY_DARK, x, y, f + 40);
        });
        return img;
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

    /** Two steel rings joined by a short chain, with key locks; held like a tool. */
    private static String cuffs() {
        StringBuilder e = new StringBuilder();
        for (double cx : new double[]{4.5, 11.5}) {
            double a = cx - 3, b = cx + 3;
            el(e, a, 5, 7.5, b, 6, 8.5, "m");
            el(e, a, 11, 7.5, b, 12, 8.5, "m");
            el(e, a, 6, 7.5, a + 1, 11, 8.5, "m");
            el(e, b - 1, 6, 7.5, b, 11, 8.5, "m");
            // the lock on the ring
            el(e, cx - 1, 11.5, 7.2, cx + 1, 13, 8.8, "d");
        }
        // the chain: three links
        el(e, 7.5, 8, 7.75, 8.5, 9, 8.25, "d");
        el(e, 7, 8.25, 7.6, 7.75, 8.75, 8.4, "m");
        el(e, 8.25, 8.25, 7.6, 9, 8.75, 8.4, "m");
        return "{\"textures\":{\"m\":\"minecraft:block/iron_block\",\"d\":\"minecraft:block/gray_concrete\",\"particle\":\"minecraft:block/iron_block\"},"
                + "\"elements\":[" + e.substring(0, e.length() - 1) + "],"
                + "\"display\":{"
                + "\"thirdperson_righthand\":{\"rotation\":[0,90,-35],\"translation\":[0,1.5,-1],\"scale\":[0.8,0.8,0.8]},"
                + "\"thirdperson_lefthand\":{\"rotation\":[0,-90,35],\"translation\":[0,1.5,-1],\"scale\":[0.8,0.8,0.8]},"
                + "\"firstperson_righthand\":{\"rotation\":[0,-70,20],\"translation\":[1.5,3.5,0],\"scale\":[0.7,0.7,0.7]},"
                + "\"firstperson_lefthand\":{\"rotation\":[0,70,-20],\"translation\":[1.5,3.5,0],\"scale\":[0.7,0.7,0.7]},"
                + "\"gui\":{\"rotation\":[20,-30,0],\"translation\":[0,0,0],\"scale\":[1.05,1.05,1.05]},"
                + "\"ground\":{\"rotation\":[0,0,0],\"translation\":[0,2,0],\"scale\":[0.5,0.5,0.5]},"
                + "\"fixed\":{\"rotation\":[0,0,0],\"translation\":[0,0,0],\"scale\":[1,1,1]}}}";
    }

    private static void el(StringBuilder sb, double x1, double y1, double z1, double x2, double y2, double z2, String tex) {
        sb.append("{\"from\":[").append(x1).append(',').append(y1).append(',').append(z1).append("],\"to\":[")
                .append(x2).append(',').append(y2).append(',').append(z2).append("],\"faces\":{");
        String[] faces = {"north", "south", "east", "west", "up", "down"};
        for (int i = 0; i < faces.length; i++) {
            sb.append('"').append(faces[i]).append("\":{\"texture\":\"#").append(tex).append("\"}");
            if (i < faces.length - 1) sb.append(',');
        }
        sb.append("}},");
    }
}
