package eu.theredline.core.spy;

import java.awt.image.BufferedImage;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * The people of Find the Spy's maps, drawn pixel by pixel as 64x64 skins (classic arms): four for each map, so a
 * crowd is made of a few kinds of look-alikes and a spy wearing one of them blends in. Shipped in the pack as
 * rlgmng:entity/npc/spy_&lt;id&gt; (see {@link SpyArt}).
 */
final class SpySkins {
    private SpySkins() {}

    /** A colour for one pixel of one face of a box: face 0 right, 1 front, 2 left, 3 back, 4 top, 5 bottom; 0 = clear. */
    private interface Paint {
        int at(int f, int x, int y);
    }

    private static final class Skin {
        final BufferedImage img = new BufferedImage(64, 64, BufferedImage.TYPE_INT_ARGB);
        final int seed;

        Skin(int seed) {
            this.seed = seed;
        }

        void box(int u, int v, int w, int h, int d, Paint p) {
            int[][] sides = {{u, d}, {u + d, w}, {u + d + w, d}, {u + d + w + d, w}};
            for (int f = 0; f < 4; f++)
                for (int x = 0; x < sides[f][1]; x++)
                    for (int y = 0; y < h; y++) put(sides[f][0] + x, v + d + y, shade(p.at(f, x, y), f));
            for (int x = 0; x < w; x++)
                for (int y = 0; y < d; y++) {
                    put(u + d + x, v + y, shade(p.at(4, x, y), 4));
                    put(u + d + w + x, v + y, shade(p.at(5, x, y), 5));
                }
        }

        void put(int x, int y, int c) {
            if (c != 0) img.setRGB(x, y, c);
        }

        /** Light from above: tops brighter, backs and bottoms darker; a little grain everywhere. */
        int shade(int c, int f) {
            if (c == 0) return 0;
            if ((c >>> 24) == 0) c |= 0xFF000000;
            double k = switch (f) {
                case 4 -> 1.08;
                case 5 -> 0.78;
                case 3 -> 0.9;
                case 0, 2 -> 0.95;
                default -> 1.0;
            };
            return mul(c, k);
        }

        int grain(int c, int x, int y, int f) {
            long h = (x * 374761393L + y * 668265263L + f * 2147483647L + seed * 1442695040888963407L);
            h = (h ^ (h >>> 13)) * 1274126177L;
            double k = 0.93 + ((h ^ (h >>> 16)) & 0xFF) / 255.0 * 0.12;
            return mul(c, k);
        }
    }

    private static int mul(int c, double k) {
        int r = (int) Math.max(0, Math.min(255, ((c >> 16) & 255) * k)), g = (int) Math.max(0, Math.min(255, ((c >> 8) & 255) * k)),
                b = (int) Math.max(0, Math.min(255, (c & 255) * k));
        return 0xFF000000 | (r << 16) | (g << 8) | b;
    }

    private static int rgb(int c) {
        return 0xFF000000 | c;
    }

    // the 64x64 layout
    private static final int[] HEAD = {0, 0, 8, 8, 8}, HAT = {32, 0, 8, 8, 8}, BODY = {16, 16, 8, 12, 4}, JACKET = {16, 32, 8, 12, 4},
            RARM = {40, 16, 4, 12, 4}, RSLEEVE = {40, 32, 4, 12, 4}, LARM = {32, 48, 4, 12, 4}, LSLEEVE = {48, 48, 4, 12, 4},
            RLEG = {0, 16, 4, 12, 4}, RPANT = {0, 32, 4, 12, 4}, LLEG = {16, 48, 4, 12, 4}, LPANT = {0, 48, 4, 12, 4};

    private static void part(Skin s, int[] p, Paint paint) {
        s.box(p[0], p[1], p[2], p[3], p[4], paint);
    }

    /** Both arms (and both legs) look the same. */
    private static void arms(Skin s, Paint p) {
        part(s, RARM, p);
        part(s, LARM, p);
    }

    private static void legs(Skin s, Paint p) {
        part(s, RLEG, p);
        part(s, LLEG, p);
    }

    private static void sleeves(Skin s, Paint p) {
        part(s, RSLEEVE, p);
        part(s, LSLEEVE, p);
    }

    /**
     * A face: skin, hair on top and round the sides (down to {@code hairDown} rows at the back), brows, eyes, a nose
     * and a mouth. {@code extra} may draw over the front (glasses, a beard...); return 0 to keep the face.
     */
    private static Paint face(Skin s, int skin, int hair, int eyes, int hairDown, Paint extra) {
        int mouth = mul(skin, 0.72), nose = mul(skin, 0.86);
        return (f, x, y) -> {
            if (f == 4) return s.grain(hair, x, y, 4);
            if (f == 5) return skin;
            if (f == 1) {
                int e = extra == null ? 0 : extra.at(f, x, y);
                if (e != 0) return e;
                if (y <= 1 || y == 2 && (x == 0 || x == 7)) return s.grain(hair, x, y, 1);
                if (y == 3 && (x == 1 || x == 2 || x == 5 || x == 6)) return mul(hair, 0.8);
                if (y == 4 && (x == 1 || x == 6)) return rgb(0xf4f4f4);
                if (y == 4 && (x == 2 || x == 5)) return eyes;
                if (y == 5 && (x == 3 || x == 4)) return nose;
                if (y == 6 && (x == 3 || x == 4)) return mouth;
                return s.grain(skin, x, y, 1);
            }
            int e = extra == null ? 0 : extra.at(f, x, y);
            if (e != 0) return e;
            if (f == 3) return y < hairDown ? s.grain(hair, x, y, 3) : s.grain(skin, x, y, 3);
            // the sides: hair above the ear
            if (y <= 2 || y <= hairDown - 2 && (f == 0 ? x <= 2 : x >= 5)) return s.grain(hair, x, y, f);
            if (y == 4 && (f == 0 ? x == 4 : x == 3)) return mul(skin, 0.85); // the ear
            return s.grain(skin, x, y, f);
        };
    }

    /** A plain colour with grain on every face. */
    private static Paint plain(Skin s, int c) {
        return (f, x, y) -> s.grain(c, x, y, f);
    }

    /** An arm: sleeve {@code sleeve} down to row {@code to}, then the hand. */
    private static Paint arm(Skin s, int sleeve, int to, int hand) {
        return (f, x, y) -> {
            if (f == 4) return s.grain(sleeve, x, y, 4);
            if (f == 5) return hand;
            return y <= to ? s.grain(sleeve, x, y, f) : (y == to + 1 ? mul(sleeve, 0.8) : s.grain(hand, x, y, f));
        };
    }

    /** A leg: trousers down to {@code to}, then shoes. */
    private static Paint leg(Skin s, int trousers, int to, int shoes) {
        return (f, x, y) -> {
            if (f == 4) return s.grain(trousers, x, y, 4);
            if (f == 5) return mul(shoes, 0.7);
            if (y <= to) return s.grain(trousers, x, y, f);
            if (y == 11) return mul(shoes, 0.6);
            return s.grain(shoes, x, y, f);
        };
    }

    static Map<String, BufferedImage> all() {
        Map<String, BufferedImage> m = new LinkedHashMap<>();
        m.put("scientist", scientist());
        m.put("hazmat", hazmat());
        m.put("robot", robot());
        m.put("technician", technician());
        m.put("farmer", farmer());
        m.put("farmwife", farmwife());
        m.put("baker", baker());
        m.put("monk", monk());
        m.put("astronaut", astronaut());
        m.put("droid", droid());
        m.put("alien", alien());
        m.put("engineer", engineer());
        return m;
    }

    // ---------------------------------------------------------------- the lab

    private static BufferedImage scientist() {
        Skin s = new Skin(1);
        int skin = 0xe9bf9a, hair = 0x6b4a2f, coat = 0xf2f4f6, shirt = 0x7fa6d8, tie = 0xa3242a, trousers = 0x4b4f57;
        // glasses: a dark frame round light lenses
        part(s, HEAD, face(s, skin, hair, rgb(0x3a5f8a), 3, (f, x, y) -> {
            if (f != 1) return f == 0 && y == 4 && x >= 5 ? rgb(0x2b2b2b) : f == 2 && y == 4 && x <= 2 ? rgb(0x2b2b2b) : 0;
            if (y == 4 && (x == 1 || x == 2 || x == 5 || x == 6)) return x == 2 || x == 5 ? rgb(0x2f4f75) : rgb(0xcfe8f5);
            if (y == 4 && (x == 0 || x == 3 || x == 4 || x == 7)) return rgb(0x2b2b2b);
            return 0;
        }));
        // the shirt with a tie under an open lab coat (the coat is on the jacket layer)
        part(s, BODY, (f, x, y) -> {
            if (f == 1 && (x == 3 || x == 4)) return y == 0 ? rgb(0xffffff) : y <= 8 ? s.grain(tie, x, y, 1) : s.grain(trousers, x, y, 1);
            if (f == 1 && x >= 2 && x <= 5) return y == 0 ? rgb(0xffffff) : s.grain(shirt, x, y, 1);
            return s.grain(coat, x, y, f);
        });
        part(s, JACKET, (f, x, y) -> {
            if (f == 5) return 0;
            if (f == 1 && x >= 2 && x <= 5) return 0; // open at the front
            if (f == 1 && x == 1 && y >= 3 && y <= 5) return y == 3 ? rgb(0x2a63c9) : rgb(0xdfe3e8); // pens in the pocket
            if (f == 1 && x == 6 && y == 3) return rgb(0x9aa3ad); // name badge
            if ((f == 1 || f == 3) && y >= 7 && y <= 7) return mul(coat, 0.9);
            return s.grain(coat, x, y, f);
        });
        arms(s, arm(s, coat, 9, skin));
        legs(s, leg(s, trousers, 9, 0x24201c));
        part(s, LPANT, (f, x, y) -> y <= 3 && f != 4 && f != 5 ? s.grain(coat, x, y, f) : 0); // the coat's hem
        part(s, RPANT, (f, x, y) -> y <= 3 && f != 4 && f != 5 ? s.grain(coat, x, y, f) : 0);
        return s.img;
    }

    private static BufferedImage hazmat() {
        Skin s = new Skin(2);
        int suit = 0xe8c51e, dark = 0x2a2a2a, skin = 0xd9a87f;
        part(s, HEAD, face(s, skin, 0x3b2a1e, rgb(0x5a3d22), 2, null));
        // the hood with a clear visor, a respirator under it
        part(s, HAT, (f, x, y) -> {
            if (f == 5) return 0;
            if (f == 1) {
                if (y >= 2 && y <= 5 && x >= 1 && x <= 6) return y == 2 || x == 1 || x == 6 ? rgb(0x1e1e1e) : 0;
                if (y >= 6 && x >= 2 && x <= 5) return x == 3 || x == 4 ? rgb(0x555555) : rgb(0x333333);
            }
            if ((f == 0 || f == 2) && y == 6 && (f == 0 ? x == 6 : x == 1)) return rgb(0x444444); // filters
            return s.grain(suit, x, y, f);
        });
        part(s, BODY, (f, x, y) -> {
            if (y == 7 && f != 4) return rgb(0x3a3a3a); // a belt
            if (f == 1 && x >= 2 && x <= 5 && y >= 1 && y <= 3) return y == 2 && (x == 3 || x == 4) ? rgb(0x111111) : rgb(0xf2f2f2); // the hazard sign
            if (f == 3 && y >= 1 && y <= 5 && x >= 2 && x <= 5) return rgb(0x6a6a6a); // the air tank
            return s.grain(suit, x, y, f);
        });
        arms(s, arm(s, suit, 8, dark));
        legs(s, leg(s, suit, 8, dark));
        return s.img;
    }

    private static BufferedImage robot() {
        Skin s = new Skin(3);
        int shell = 0xe6e9ee, joint = 0x6d737c, visor = 0x14181f, glow = 0x39d6ff;
        part(s, HEAD, (f, x, y) -> {
            if (f == 4) return (x == 0 || x == 7 || y == 0 || y == 7) ? mul(shell, 0.9) : s.grain(shell, x, y, 4);
            if (f == 5) return joint;
            if (f == 1) {
                if (y >= 2 && y <= 5 && x >= 1 && x <= 6) return (y == 3 || y == 4) && (x == 2 || x == 5) ? rgb(glow) : rgb(visor);
                if (y == 7 && x >= 2 && x <= 5) return x % 2 == 0 ? rgb(0x9aa0a8) : rgb(0x5a6068); // speaker grille
                return s.grain(shell, x, y, f);
            }
            if ((f == 0 || f == 2) && y >= 3 && y <= 4 && x >= 3 && x <= 4) return rgb(0x9aa0a8); // ear bolts
            if (f == 3 && y >= 2 && y <= 5 && (x == 2 || x == 5)) return rgb(joint);
            return s.grain(shell, x, y, f);
        });
        part(s, HAT, (f, x, y) -> f == 4 && x == 3 && y == 3 ? rgb(0xff3b3b) : 0); // a light on top
        part(s, BODY, (f, x, y) -> {
            if (f == 1 && x >= 3 && x <= 4 && y >= 2 && y <= 3) return rgb(glow); // the chest light
            if (f == 1 && (x == 0 || x == 7 || y == 6) && y < 9) return mul(shell, 0.85);
            if (y >= 9) return s.grain(joint, x, y, f);
            return s.grain(shell, x, y, f);
        });
        arms(s, (f, x, y) -> y == 4 || y == 5 || y >= 10 ? s.grain(joint, x, y, f) : s.grain(shell, x, y, f));
        legs(s, (f, x, y) -> y == 5 || y == 6 ? s.grain(joint, x, y, f) : y >= 10 ? rgb(0x3a3f46) : s.grain(shell, x, y, f));
        return s.img;
    }

    private static BufferedImage technician() {
        Skin s = new Skin(4);
        int skin = 0xc68a62, overall = 0x24427a, stripe = 0xf5a623, shirt = 0x8a8f96;
        part(s, HEAD, face(s, skin, 0x1d1714, rgb(0x2e1d10), 2, (f, x, y) -> f == 1 && y == 7 && x >= 1 && x <= 6 ? mul(skin, 0.75) : 0)); // stubble
        // a hard hat with a peak
        part(s, HAT, (f, x, y) -> {
            if (f == 5) return 0;
            if (f == 4) return s.grain(0xf28c18, x, y, 4);
            if (y <= 1) return s.grain(0xf28c18, x, y, f);
            if (y == 2 && f == 1) return rgb(0xd77510);
            return 0;
        });
        part(s, BODY, (f, x, y) -> {
            if (y >= 5 && y <= 6 && f != 4) return rgb(stripe);
            if (f == 1 && (x == 1 || x == 6) && y <= 4) return mul(overall, 0.8); // the straps
            if (f == 1 && x >= 2 && x <= 5 && y <= 1) return s.grain(shirt, x, y, f);
            if (f == 1 && x == 5 && y == 3) return rgb(0xffffff); // name tag
            if (y == 9 && f != 4) return rgb(0x3b2a1a); // tool belt
            return s.grain(overall, x, y, f);
        });
        arms(s, arm(s, shirt, 6, skin));
        legs(s, (f, x, y) -> y >= 7 && y <= 7 && f != 4 && f != 5 ? rgb(stripe) : leg(s, overall, 9, 0x5a3a1c).at(f, x, y));
        return s.img;
    }

    // ---------------------------------------------------------------- the village

    private static BufferedImage farmer() {
        Skin s = new Skin(5);
        int skin = 0xd9a374, tunic = 0x7a5232, rope = 0xd8c08a, trousers = 0xb9a27a;
        part(s, HEAD, face(s, skin, 0xb8873f, rgb(0x3d6b2e), 3, (f, x, y) -> f == 1 && y == 6 && (x == 2 || x == 5) ? mul(skin, 0.85) : 0));
        // a wide straw hat
        part(s, HAT, (f, x, y) -> {
            if (f == 5) return 0;
            if (f == 4) return s.grain((x + y) % 3 == 0 ? 0xc9a24a : 0xe2c06a, x, y, 4);
            if (y == 0) return s.grain(0xe2c06a, x, y, f);
            if (y == 1) return rgb(0x8a3a28); // the band
            if (y == 2) return s.grain(0xd4b25c, x, y, f);
            return 0;
        });
        part(s, BODY, (f, x, y) -> {
            if (y == 8 && f != 4) return rgb(rope);
            if (f == 1 && y == 0 && x >= 3 && x <= 4) return skin; // the neck opening
            return s.grain(tunic, x, y, f);
        });
        arms(s, arm(s, tunic, 7, skin));
        legs(s, leg(s, trousers, 8, 0x4a3420));
        return s.img;
    }

    private static BufferedImage farmwife() {
        Skin s = new Skin(6);
        int skin = 0xf0c8a8, hair = 0x8a4b2a, dress = 0x3f7a4a, apron = 0xf1ece0, scarf = 0xb3322c;
        part(s, HEAD, face(s, skin, hair, rgb(0x2e6b8a), 8, (f, x, y) -> f == 1 && y == 5 && (x == 1 || x == 6) ? rgb(0xe8a8a0) : 0)); // rosy cheeks
        part(s, HAT, (f, x, y) -> {
            if (f == 5) return 0;
            if (f == 4) return s.grain(scarf, x, y, 4);
            if (y <= 1) return (x + y) % 4 == 0 ? rgb(0xf2f2f2) : s.grain(scarf, x, y, f);
            if (f == 3 && y <= 7) return y >= 6 ? s.grain(hair, x, y, f) : 0; // a braid at the back
            return 0;
        });
        part(s, BODY, (f, x, y) -> f == 1 && y == 0 && x >= 2 && x <= 5 ? skin : s.grain(dress, x, y, f));
        part(s, JACKET, (f, x, y) -> f == 1 && x >= 1 && x <= 6 && y >= 3 ? (y == 3 ? mul(apron, 0.9) : s.grain(apron, x, y, f)) : 0);
        arms(s, arm(s, dress, 4, skin));
        // the long skirt
        legs(s, (f, x, y) -> y <= 7 ? s.grain(dress, x, y, f) : y <= 9 ? s.grain(skin, x, y, f) : rgb(0x3e2a1c));
        sleeves(s, (f, x, y) -> 0);
        part(s, LPANT, (f, x, y) -> f == 1 && y <= 5 ? s.grain(apron, x, y, f) : 0);
        part(s, RPANT, (f, x, y) -> f == 1 && y <= 5 ? s.grain(apron, x, y, f) : 0);
        return s.img;
    }

    private static BufferedImage baker() {
        Skin s = new Skin(7);
        int skin = 0xf2c09b, white = 0xf6f4ef, check1 = 0x222222, check2 = 0xeeeeee;
        part(s, HEAD, face(s, skin, 0x2c1d14, rgb(0x4a3a2a), 2, (f, x, y) -> f == 1 && y == 6 && x >= 2 && x <= 5 ? rgb(0x2c1d14) : 0)); // a moustache
        // the chef's hat: puffy on top
        part(s, HAT, (f, x, y) -> {
            if (f == 5) return 0;
            if (f == 4) return s.grain(white, x, y, 4);
            return y <= 2 ? s.grain(y == 2 ? mul(white, 0.92) : white, x, y, f) : 0;
        });
        part(s, BODY, (f, x, y) -> {
            if (f == 1 && x == 4 && (y == 2 || y == 5)) return rgb(0xb0b0b0); // buttons
            if (f == 1 && (x == 2 || x == 6) && y == 6) return rgb(0xe0d6c0); // flour
            return s.grain(white, x, y, f);
        });
        part(s, JACKET, (f, x, y) -> f == 1 && x >= 1 && x <= 6 && y >= 7 ? s.grain(0xe9e1d0, x, y, f) : 0);
        arms(s, arm(s, white, 7, skin));
        legs(s, (f, x, y) -> y >= 10 ? rgb(0x1b1b1b) : f == 4 ? rgb(check1) : ((x + y) % 2 == 0 ? rgb(check1) : rgb(check2)));
        return s.img;
    }

    private static BufferedImage monk() {
        Skin s = new Skin(8);
        int skin = 0xe2b48c, robe = 0x5c3b22, rope = 0xe6d7b0;
        part(s, HEAD, face(s, skin, 0x8a8a8a, rgb(0x2b2b2b), 1, (f, x, y) -> f == 1 && y >= 6 && x >= 1 && x <= 6 && !(y == 6 && (x == 3 || x == 4)) ? rgb(0x9a9a9a) : 0)); // a grey beard
        // the hood, open at the face
        part(s, HAT, (f, x, y) -> {
            if (f == 5) return 0;
            if (f == 1) return y <= 1 || x == 0 || x == 7 ? s.grain(robe, x, y, f) : 0;
            return s.grain(robe, x, y, f);
        });
        part(s, BODY, (f, x, y) -> {
            if (y == 7 && f != 4) return rgb(rope);
            if (f == 1 && x == 3 && y >= 8 && y <= 10) return rgb(rope); // the rope's end
            if (f == 1 && x == 5 && y >= 2 && y <= 4) return y == 3 || x == 5 ? rgb(0xc9a54a) : 0; // a cross
            return s.grain(robe, x, y, f);
        });
        arms(s, (f, x, y) -> y >= 10 ? s.grain(skin, x, y, f) : y == 9 ? mul(robe, 0.8) : s.grain(robe, x, y, f));
        legs(s, (f, x, y) -> y >= 11 ? (x % 2 == 0 ? rgb(0x6a4a2a) : s.grain(skin, x, y, f)) : s.grain(robe, x, y, f)); // sandals
        return s.img;
    }

    // ---------------------------------------------------------------- the space station

    private static BufferedImage astronaut() {
        Skin s = new Skin(9);
        int suit = 0xeef0f2, panel = 0xb8bec6, visor = 0x1c2d4a;
        part(s, HEAD, plain(s, suit));
        // the helmet with a dark, golden-edged visor
        part(s, HAT, (f, x, y) -> {
            if (f == 5) return 0;
            if (f == 1 && y >= 1 && y <= 6 && x >= 1 && x <= 6) {
                if (y == 1 || x == 1 || x == 6 || y == 6) return rgb(0xc9a54a);
                return (x + y) % 5 == 0 ? rgb(0x4a6a9a) : rgb(visor);
            }
            return s.grain(suit, x, y, f);
        });
        part(s, BODY, (f, x, y) -> {
            if (f == 1 && x >= 2 && x <= 5 && y >= 2 && y <= 5) return y == 3 && x == 2 ? rgb(0xe23b3b) : y == 3 && x == 4 ? rgb(0x3be26a) : y == 4 && x == 3 ? rgb(0x3b8be2) : rgb(0x8a9099);
            if ((f == 0 || f == 2) && y <= 2) return x >= 1 && x <= 2 ? (y == 1 ? rgb(0x2b4ec2) : rgb(0xd23b3b)) : s.grain(suit, x, y, f); // a flag patch
            if (f == 3 && y <= 8 && x >= 1 && x <= 6) return s.grain(panel, x, y, f); // the life support pack
            return s.grain(suit, x, y, f);
        });
        arms(s, (f, x, y) -> y >= 10 ? rgb(0x4a4f57) : y == 6 ? s.grain(panel, x, y, f) : s.grain(suit, x, y, f));
        legs(s, (f, x, y) -> y >= 9 ? s.grain(0x5a5f67, x, y, f) : y == 4 ? s.grain(panel, x, y, f) : s.grain(suit, x, y, f));
        return s.img;
    }

    private static BufferedImage droid() {
        Skin s = new Skin(10);
        int metal = 0x4a5059, light = 0x7a828d, eye = 0xff3030, accent = 0xe8892a;
        part(s, HEAD, (f, x, y) -> {
            if (f == 4) return s.grain(light, x, y, 4);
            if (f == 5) return rgb(0x2a2e33);
            if (f == 1) {
                if (y == 3 && x >= 1 && x <= 6) return x == 3 || x == 4 ? rgb(eye) : rgb(0x1a1d22);
                if (y == 4 && (x == 3 || x == 4)) return rgb(0xa82020);
                if (y == 6 && x >= 2 && x <= 5) return x % 2 == 0 ? rgb(0x1a1d22) : rgb(light); // a vent
            }
            if (y == 1 && f != 3) return rgb(accent);
            return s.grain(metal, x, y, f);
        });
        part(s, BODY, (f, x, y) -> {
            if (f == 1 && y >= 2 && y <= 5 && x >= 2 && x <= 5) return (y + x) % 2 == 0 ? rgb(0x2a2e33) : rgb(light);
            if (f == 1 && (y == 0 || y == 7) || (f == 0 || f == 2) && y == 3) return rgb(accent);
            return s.grain(metal, x, y, f);
        });
        arms(s, (f, x, y) -> y == 5 ? rgb(0x2a2e33) : y >= 10 ? rgb(light) : s.grain(metal, x, y, f));
        legs(s, (f, x, y) -> y == 4 ? rgb(0x2a2e33) : y >= 10 ? rgb(0x2a2e33) : y == 7 ? rgb(accent) : s.grain(metal, x, y, f));
        return s.img;
    }

    private static BufferedImage alien() {
        Skin s = new Skin(11);
        int skin = 0x7fc96b, suit = 0x5a3a8a, belt = 0xbfc6cf;
        part(s, HEAD, (f, x, y) -> {
            if (f == 4) return s.grain(mul(skin, 1.05), x, y, 4);
            if (f == 1) {
                // big black almond eyes with a glint, a tiny mouth
                if ((y == 3 || y == 4) && (x >= 1 && x <= 2 || x >= 5 && x <= 6)) return (y == 3 && (x == 1 || x == 5)) ? rgb(0x8ab0ff) : rgb(0x0b0b0b);
                if (y == 5 && (x == 2 || x == 5)) return rgb(0x0b0b0b);
                if (y == 6 && (x == 3 || x == 4)) return mul(skin, 0.7);
            }
            if (f == 0 || f == 2) if (y == 2 && x == (f == 0 ? 5 : 2)) return mul(skin, 0.8);
            return s.grain(skin, x, y, f);
        });
        part(s, BODY, (f, x, y) -> {
            if (y == 8 && f != 4) return rgb(belt);
            if (f == 1 && x >= 3 && x <= 4 && y >= 2 && y <= 3) return rgb(0xd8f05a); // an emblem
            return s.grain(suit, x, y, f);
        });
        arms(s, arm(s, suit, 8, skin));
        legs(s, leg(s, suit, 9, 0x2a1a44));
        return s.img;
    }

    private static BufferedImage engineer() {
        Skin s = new Skin(12);
        int skin = 0xf0c4a0, hair = 0xb5481e, suit = 0xe3661f, patch = 0x2b4ec2;
        part(s, HEAD, face(s, skin, hair, rgb(0x3f6b3a), 4, (f, x, y) -> f == 1 && y == 5 && (x == 1 || x == 6) ? rgb(0xd99a74) : 0)); // freckles
        // a headset: band over the top, a microphone at the side
        part(s, HAT, (f, x, y) -> {
            if (f == 4 && x >= 3 && x <= 4) return rgb(0x222222);
            if ((f == 0 || f == 2) && (y <= 1 && x >= 3 && x <= 4 || y >= 3 && y <= 5 && x >= 3 && x <= 5)) return rgb(0x222222);
            if (f == 1 && y == 6 && x == 1) return rgb(0x444444);
            return 0;
        });
        part(s, BODY, (f, x, y) -> {
            if (f == 1 && x >= 1 && x <= 2 && y >= 2 && y <= 3) return rgb(patch);
            if (f == 1 && x == 4 && y <= 7) return mul(suit, 0.8); // the zip
            if (f == 1 && x >= 5 && x <= 6 && y == 2) return rgb(0xffffff);
            if (y == 9 && f != 4) return rgb(0x3a3a3a);
            return s.grain(suit, x, y, f);
        });
        arms(s, (f, x, y) -> (f == 0 || f == 2) && y >= 1 && y <= 2 && x >= 1 && x <= 2 ? rgb(patch) : arm(s, suit, 9, 0x3a3a3a).at(f, x, y));
        legs(s, (f, x, y) -> (f == 0 || f == 2) && y >= 3 && y <= 5 && x >= 1 && x <= 2 ? mul(suit, 0.8) : leg(s, suit, 9, 0x2a2a2a).at(f, x, y));
        return s.img;
    }
}
