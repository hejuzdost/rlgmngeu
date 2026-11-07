package eu.theredline.core;

import java.awt.image.BufferedImage;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Pixel art for wearable cosmetics, worn through the equippable component (no lag, the client animates them):
 * boots paint the armour "humanoid" layer (64x32, only the feet of the leg box), capes and wings paint the
 * elytra "wings" layer (64x32). Every design also gets a 16x16 menu icon.
 */
public final class WearArt {
    private WearArt() {}

    /** One pixel of a design: x across, y down (0 = top), in a w x h area; 0 = transparent. */
    private interface Paint {
        int at(int x, int y, int w, int h);
    }

    /** Boots: {@code top} is the first painted row of the 128x64 texture (the leg is rows 40-63; smaller = taller). */
    private record Boot(int top, int sole, Paint side) {}

    /** Capes and wings: a 10 x 20 wing, x = 9 is the edge at the spine, x = 0 the outer edge. */
    private record Wing(boolean cape, Paint face) {}

    // ---------------------------------------------------------------- colour helpers

    private static double n(int x, int y, int seed) {
        long h = x * 374761393L + y * 668265263L + seed * 2147483647L;
        h = (h ^ (h >>> 13)) * 1274126177L;
        return ((h ^ (h >>> 16)) & 0xFFFF) / 65536.0;
    }

    private static int rgb(int c) {
        return 0xFF000000 | c;
    }

    private static int shade(int c, double f) {
        int r = (int) Math.max(0, Math.min(255, ((c >> 16) & 255) * f));
        int g = (int) Math.max(0, Math.min(255, ((c >> 8) & 255) * f));
        int b = (int) Math.max(0, Math.min(255, (c & 255) * f));
        return 0xFF000000 | (r << 16) | (g << 8) | b;
    }

    private static int mix(int a, int b, double t) {
        t = Math.max(0, Math.min(1, t));
        int r = (int) (((a >> 16) & 255) * (1 - t) + ((b >> 16) & 255) * t);
        int g = (int) (((a >> 8) & 255) * (1 - t) + ((b >> 8) & 255) * t);
        int bl = (int) ((a & 255) * (1 - t) + (b & 255) * t);
        return 0xFF000000 | (r << 16) | (g << 8) | bl;
    }

    /** Slight random light/dark so flat colours look like a material. */
    private static int grain(int c, int x, int y, int seed, double amount) {
        return shade(c, 1 - amount + n(x, y, seed) * amount * 2);
    }

    private static int hue(double h) {
        return 0xFF000000 | (java.awt.Color.HSBtoRGB((float) h, 0.8f, 1f) & 0xFFFFFF);
    }

    // ---------------------------------------------------------------- boots

    /*
     * Boots are painted at twice the game's resolution: the leg box is 32 pixels round (outer side 0-7, front 8-15,
     * inner side 16-23, back 24-31) and 24 tall; a boot paints its bottom h rows. y = 0 is the top edge of the boot.
     */
    private static final Map<String, Boot> BOOTS = new LinkedHashMap<>();

    /** Which side of the leg: 0 outer, 1 front, 2 inner, 3 back. */
    private static int face(int x) {
        return (x / 8) & 3;
    }

    /** A rubber sole with a tread along its edge (the bottom two rows of every boot). */
    private static int sole(int c, int x, int y, int h) {
        if (y == h - 1) return x % 2 == 0 ? shade(c, 0.7) : rgb(c);
        return shade(c, 1.15);
    }

    /** A toe cap on the front, lower part. */
    private static boolean toe(int x, int y, int h) {
        return face(x) == 1 && y >= h - 7 && y < h - 2;
    }

    /** Criss-cross laces up the middle of the front. */
    private static boolean lace(int x, int y, int h, int from) {
        if (face(x) != 1 || y < from || y > h - 8) return false;
        int fx = x % 8, r = (y - from) % 4;
        return (fx == 3 || fx == 4) && r == 0 || (fx == 2 + r % 2 * 3) && r == 2;
    }

    static {
        // Cloud: soft white puffy boots, puffs breaking up the top edge, a hint of sky blue in the shadows
        BOOTS.put("cloud_boots", new Boot(50, 0x9FD8FF, (x, y, w, h) -> {
            if (y >= h - 2) return sole(0xBFE6FF, x, y, h);
            double puff = Math.sin(x * 0.8) * 1.5 + n(x, 0, 1) * 2;
            if (y < 3 + puff - 2) return 0;
            if (y < 4 + puff) return grain(0xFFFFFF, x, y, 2, 0.03);
            double shadow = Math.max(0, Math.sin(x * 0.8 + 1.6)) * 0.35 + (y / (double) h) * 0.25;
            return n(x, y, 3) > 0.93 ? rgb(0xFFFFFF) : mix(0xFAFAFA, 0xB9DDF5, shadow);
        }));

        // Flame: black leather boots, flames rising up the sides from the sole, orange stitching and laces
        BOOTS.put("flame_boots", new Boot(48, 0x141414, (x, y, w, h) -> {
            if (y >= h - 2) return y == h - 2 ? rgb(0xFF6A10) : sole(0x1A1A1A, x, y, h);
            if (y == 0) return rgb(0x3A3A3A);
            if (y == 2 && x % 3 != 0) return rgb(0xFF8A1E);
            if (lace(x, y, h, 4)) return rgb(0xFFB040);
            int f = face(x);
            if (f == 0 || f == 2 || f == 3) {
                int up = h - 3 - y, flame = 6 + (int) (Math.sin(x * 1.1) * 3 + n(x, 0, 7) * 6);
                if (up >= 0 && up < flame) {
                    double t = up / (double) flame;
                    return t < 0.3 ? rgb(0xFFE45C) : t < 0.6 ? rgb(0xFF9A1E) : t < 0.85 ? rgb(0xE8401A) : rgb(0x9E1E14);
                }
            }
            if (toe(x, y, h)) return grain(0x2E2E2E, x, y, 8, 0.08);
            return grain(0x202020, x, y, 9, 0.14);
        }));

        // Frost: boots of ice, crystal spikes on top, bright facets, frost sparkles and a deep blue sole
        BOOTS.put("frost_boots", new Boot(46, 0x2E6FA8, (x, y, w, h) -> {
            if (y >= h - 2) return sole(0x3A80BD, x, y, h);
            int spike = switch (x % 6) { case 0 -> 0; case 1, 5 -> 3; case 3 -> 1; default -> 5; };
            if (y < 7) return y >= spike ? (y == spike ? rgb(0xFFFFFF) : mix(0xE6FBFF, 0xA8E6FA, (y - spike) / 6.0)) : 0;
            if (n(x, y, 11) > 0.94) return rgb(0xFFFFFF);
            // facets: diagonal light and dark bands
            int band = Math.floorMod(x + y, 7);
            int base = mix(0xC8F2FF, 0x5CB8E6, (y - 7) / (double) (h - 9));
            return band == 0 ? shade(base, 1.15) : band == 3 ? shade(base, 0.86) : base;
        }));

        // Emerald: polished gold with seams, filigree, and emeralds set in the front and the sides
        BOOTS.put("emerald_boots", new Boot(51, 0x6A4A0A, (x, y, w, h) -> {
            if (y >= h - 2) return sole(0x7A5A10, x, y, h);
            int f = face(x), fx = x % 8;
            boolean gem = (f == 1 && (fx == 3 || fx == 4) && y >= 5 && y <= 8) || ((f == 0 || f == 2) && (fx == 3 || fx == 4) && y >= 7 && y <= 9);
            if (gem) return (fx == 3 && y <= 6) ? rgb(0xA6FFC0) : (fx == 4 && y >= 8) ? rgb(0x157A35) : rgb(0x2ECC55);
            if (y == 0 || y == 1) return y == 0 ? rgb(0xFFF0A0) : rgb(0xB8860B);
            if (fx == 0 && f != 1) return rgb(0x9A7010);
            if (y == 11 && x % 4 != 1) return rgb(0xB8860B);
            if (toe(x, y, h)) return shade(0xF2C94C, 1.08);
            double shine = 1.12 - y * 0.012 + Math.sin(x * 0.6) * 0.06;
            return grain(shade(0xE8B923, shine), x, y, 13, 0.05);
        }));

        // Ender: void-black boots with purple specks, a glowing purple cuff and an ender eye on each toe
        BOOTS.put("ender_boots", new Boot(50, 0x0D0812, (x, y, w, h) -> {
            if (y >= h - 2) return sole(0x170C22, x, y, h);
            int f = face(x), fx = x % 8;
            if (f == 1 && y >= h - 9 && y <= h - 4 && fx >= 2 && fx <= 5) {
                // the eye: green iris, dark pupil, a light glint
                if ((fx == 2 || fx == 5) && (y == h - 9 || y == h - 4)) return grain(0x1C1028, x, y, 14, 0.1);
                if ((fx == 3 || fx == 4) && (y == h - 7 || y == h - 6)) return fx == 3 && y == h - 7 ? rgb(0x0A2A20) : rgb(0x06140F);
                return fx == 2 && y == h - 8 ? rgb(0xB8FFE6) : rgb(0x2EA88B);
            }
            if (y <= 1) return y == 0 ? rgb(0xC48BFF) : rgb(0x7A3CC8);
            if (n(x, y, 15) > 0.9) return n(x, y, 16) > 0.5 ? rgb(0xB070FF) : rgb(0x6A2CA8);
            return grain(0x1C1028, x, y, 17, 0.15);
        }));

        // Rainbow: white sneakers with rainbow stripes running across, white laces and a rainbow sole
        BOOTS.put("rainbow_boots", new Boot(52, 0xFFFFFF, (x, y, w, h) -> {
            if (y >= h - 2) return y == h - 1 ? hue(x / 32.0) : rgb(0xFFFFFF);
            if (lace(x, y, h, 2)) return rgb(0xFFFFFF);
            if (y == 0) return rgb(0xE8E8E8);
            int f = face(x);
            if (f != 1) {
                // a swoosh: rainbow band across the side
                double d = y - (h - 6) + (x % 16) * 0.55;
                if (d >= 0 && d < 5) return hue(d / 5.0 * 0.8 + 0.0);
            }
            if (toe(x, y, h)) return rgb(0xF4F4F4);
            return grain(0xFFFFFF, x, y, 18, 0.03);
        }));

        // Santa: red leather, a puffy white fur cuff, a black belt with a gold buckle on the front, black sole
        BOOTS.put("santa_boots", new Boot(48, 0x1A1A1A, (x, y, w, h) -> {
            if (y >= h - 2) return sole(0x1E1E1E, x, y, h);
            double puff = Math.sin(x * 0.9) * 1.2 + n(x, 0, 17) * 1.5;
            if (y < 1.5 - puff + 1 && y < 2) return n(x, y, 18) < 0.6 ? grain(0xF6F6F6, x, y, 18, 0.05) : 0;
            if (y < 7) return grain(0xF2F2F2, x, y, 19, 0.06);
            int fx = x % 8;
            if (y == 9 || y == 10) {
                if (face(x) == 1 && fx >= 2 && fx <= 5) return (fx == 2 || fx == 5 || y == 9) ? rgb(0xFFD23F) : rgb(0xB8860B);
                return rgb(0x141414);
            }
            if (toe(x, y, h)) return grain(0xC8102E, x, y, 20, 0.08);
            return grain(0xB3001B, x, y, 21, 0.1);
        }));

        // Candy cane: red and white stripes twisting round, a mint cuff and a red sole
        BOOTS.put("candy_cane_boots", new Boot(51, 0x8A0A12, (x, y, w, h) -> {
            if (y >= h - 2) return sole(0xB0101C, x, y, h);
            if (y <= 2) return y == 0 ? rgb(0xBFF5DA) : rgb(0x7ADBA8);
            boolean red = Math.floorMod(x + y, 8) < 4;
            int c = red ? 0xD0101C : 0xFAFAFA;
            return Math.floorMod(x + y, 8) == 4 || Math.floorMod(x + y, 8) == 0 ? shade(c, 0.9) : rgb(c);
        }));

        // Rocket: brushed metal with red stripes, rivets, fins on the outer side and a glowing thruster sole
        BOOTS.put("rocket_boots", new Boot(49, 0xFF8A1E, (x, y, w, h) -> {
            int f = face(x), fx = x % 8;
            if (y >= h - 2) return y == h - 1 ? (x % 3 == 0 ? rgb(0xFFE45C) : rgb(0xFF8A1E)) : rgb(0x5A5F66);
            if (y == 2 || y == 3) return rgb(0xD0101C);
            if (y == h - 4 && f == 3 && fx >= 2 && fx <= 5) return fx % 2 == 0 ? rgb(0xFF8A1E) : rgb(0x2A2A2A); // vents
            if (f == 0 && y >= h - 11 && y <= h - 4 && Math.abs(fx - 3.5) <= (y - (h - 11)) * 0.45 + 0.5) return y == h - 4 ? rgb(0x7A0A12) : rgb(0xC8102E); // fin
            if ((y == 6 || y == h - 6) && x % 4 == 2) return rgb(0x6A6F76); // rivets
            if (toe(x, y, h)) return grain(0xDADDE2, x, y, 21, 0.04);
            return grain(shade(0xC8CCD2, 1.05 - (x % 8) * 0.012), x, y, 22, 0.05);
        }));

        // Slime: wobbly translucent-looking green with bubbles, drips at the top and a little slime face on the toe
        BOOTS.put("slime_boots", new Boot(52, 0x3C7A2C, (x, y, w, h) -> {
            if (y >= h - 2) return sole(0x4E9E3A, x, y, h);
            int drip = (int) (n(x, 0, 22) * 4);
            if (y < 2) return y >= 2 - (drip > 2 ? 2 : 0) ? rgb(0x9BE77A) : 0;
            int f = face(x), fx = x % 8;
            if (f == 1 && (fx == 2 || fx == 5) && (y == h - 8 || y == h - 7)) return rgb(0x1E4A16); // eyes
            if (f == 1 && fx >= 3 && fx <= 4 && y == h - 5) return rgb(0x2E6A22);                // mouth
            double v = n(x, y, 23);
            if (v > 0.9) return rgb(0xD8FFC4);
            if (v > 0.82) return rgb(0xB8F59A);
            int core = (x % 8 >= 2 && x % 8 <= 5 && y >= 6 && y <= h - 4) ? 0x6CC24A : 0x84DA62;
            return shade(core, 0.95 + Math.sin(y * 0.7 + x) * 0.05);
        }));
    }

    // ---------------------------------------------------------------- capes and wings

    private static final Map<String, Wing> WINGS = new LinkedHashMap<>();

    /** Feathered wing outline: narrow at the shoulder, feather tips of different lengths at the bottom. */
    private static boolean feathered(int x, int y) {
        int[] width = {3, 5, 7, 9};
        if (y < 4 && x < 10 - width[y]) return false;
        if (y >= 15) return y < 15 + new int[]{5, 3, 4}[x % 3] - (x >= 8 ? 1 : 0);
        return true;
    }

    /** Bat/dragon wing outline: scalloped membrane between the bones. */
    private static boolean webbed(int x, int y) {
        int[] width = {2, 4, 7, 9};
        if (y < 4 && x < 10 - width[y]) return false;
        if (y >= 15) return x % 4 == 1 ? y < 20 : x % 4 == 2 || x % 4 == 0 ? y < 18 : y < 16;
        return true;
    }

    /** Bones of a webbed wing: lines fanning from the shoulder down to the points. */
    private static boolean bone(int x, int y) {
        if (x == 9 && y < 12) return true;
        for (int tip : new int[]{1, 5}) if (Math.abs(x - (9 - (9 - tip) * y / 19.0)) < 0.6) return true;
        return y == 0 && x >= 7;
    }

    static {
        // the capes are below (CAPES, twice the resolution); the wings are worn on the elytra layer
        WINGS.put("wings_fairy", new Wing(false, (x, y, w, h) -> {
            if (!webbed(x, y)) return 0;
            if (n(x, y, 41) > 0.92) return rgb(0xFFFFFF);
            if ((x + y) % 5 == 0) return rgb(0xF5E9FF);
            return mix(0xF7B6E0, 0xB9A6F7, y / (double) h);
        }));
        WINGS.put("wings_bat", new Wing(false, (x, y, w, h) -> {
            if (!webbed(x, y)) return 0;
            return bone(x, y) ? rgb(0x120E14) : grain(0x2E2634, x, y, 42, 0.12);
        }));
        WINGS.put("wings_angel", new Wing(false, (x, y, w, h) -> {
            if (!feathered(x, y)) return 0;
            if (y >= 15 && !feathered(x, y + 1)) return rgb(0xFFFFFF);
            if ((y + x / 2) % 4 == 0) return rgb(0xD9DBE6);
            return x == 9 ? rgb(0xE6E7EE) : grain(0xF7F7FA, x, y, 43, 0.03);
        }));
        WINGS.put("wings_butterfly", new Wing(false, (x, y, w, h) -> {
            if (!webbed(x, y)) return 0;
            boolean edge = !webbed(x - 1, y) || !webbed(x, y + 1) || x == 0;
            if (edge) return y % 3 == 1 ? rgb(0xFFFFFF) : rgb(0x161616);
            if (bone(x, y) || y == 10 && x < 8) return rgb(0x161616);
            return mix(0xF7A83A, 0xD8641A, y / (double) h);
        }));
        WINGS.put("wings_demon", new Wing(false, (x, y, w, h) -> {
            if (!webbed(x, y)) return 0;
            if (bone(x, y)) return y == 0 && x == 7 ? rgb(0xE8E0D0) : rgb(0x1A0A0A);
            return grain(0x6B0F14, x, y, 44, 0.15);
        }));
        WINGS.put("wings_dragon", new Wing(false, (x, y, w, h) -> {
            if (!webbed(x, y)) return 0;
            if (bone(x, y)) return rgb(0x1B3A1B);
            if (y < 5 && (x + y * 2) % 3 == 0) return rgb(0x4C8A4C);
            return grain(0x2E5E2E, x, y, 45, 0.12);
        }));
        WINGS.put("wings_phoenix", new Wing(false, (x, y, w, h) -> {
            if (!feathered(x, y)) return 0;
            if ((y + x / 2) % 4 == 0) return rgb(0x9E1414);
            double t = y / (double) h;
            return t < 0.35 ? mix(0xC8102E, 0xFF5A00, t / 0.35) : mix(0xFF6A00, 0xFFD23F, (t - 0.35) / 0.65);
        }));
        // pink cherry-blossom feathers with white petals
        WINGS.put("wings_cherry", new Wing(false, (x, y, w, h) -> {
            if (!feathered(x, y)) return 0;
            if (y >= 15 && !feathered(x, y + 1)) return rgb(0xFFF4F8);
            if (n(x, y, 46) > 0.88) return rgb(0xFFFFFF);
            if ((y + x / 2) % 4 == 0) return rgb(0xE07AA8);
            return mix(0xF29CC2, 0xFFD6E6, y / (double) h);
        }));
        // ice feathers with bright facets and frosty tips
        WINGS.put("wings_ice", new Wing(false, (x, y, w, h) -> {
            if (!feathered(x, y)) return 0;
            if (y >= 15 && !feathered(x, y + 1)) return rgb(0xFFFFFF);
            if (n(x, y, 47) > 0.9) return rgb(0xFFFFFF);
            int c = mix(0xD6F6FF, 0x6CC4EC, y / (double) h);
            return (x + y) % 4 == 0 ? shade(c & 0xFFFFFF, 1.12) : c;
        }));
        // slate-grey membrane with a lightning bolt through it
        WINGS.put("wings_storm", new Wing(false, (x, y, w, h) -> {
            if (!webbed(x, y)) return 0;
            if (bone(x, y)) return rgb(0x202838);
            double bolt = 7 - y * 0.35 + ((y / 2) % 2 == 0 ? 1 : -1);
            if (Math.abs(x - bolt) < 0.6 && y > 1) return y % 5 == 0 ? rgb(0xFFFFFF) : rgb(0xBFE6FF);
            return grain(0x343E52, x, y, 48, 0.14);
        }));
    }

    // ---------------------------------------------------------------- capes (elytra layer, twice the resolution)

    /*
     * A cape is worn like an elytra (it hangs and moves with the body), painted at twice the game's resolution.
     * The game uses the same picture for the left and the right half, mirrored, so a design is symmetric:
     * u = distance from the spine (0 at the spine, 19 at the outer edge), y = 0 at the shoulders down to 39.
     */
    private interface CapePaint {
        int at(int u, int y);
    }

    private static final Map<String, CapePaint> CAPES = new LinkedHashMap<>();

    private static double folds(int u, int y) {
        return 1 + 0.11 * Math.sin(u * 0.8 + 0.4) + 0.04 * Math.sin(u * 2.1 + y * 0.2) - 0.1 * y / 40.0;
    }

    private static int cloth(int c, int u, int y, int seed) {
        return shade(c, folds(u, y) * (0.96 + n(u, y, seed) * 0.08));
    }

    private static int goldThread(int u, int y) {
        double v = n(u, y, 91);
        return v > 0.85 ? rgb(0xFFF0A0) : v < 0.25 ? rgb(0xB8860B) : rgb(0xE3B536);
    }

    static {
        // Crimson: red velvet with folds, gold-trimmed edge and hem, an embroidered band and a gold clasp at the neck
        CAPES.put("cape_crimson", (u, y) -> {
            if (y <= 3) return y == 3 ? rgb(0x5A0C10) : cloth(0x7A1218, u, y, 1);
            if (u <= 1 && y >= 4 && y <= 6) return goldThread(u, y);
            if (u >= 18 || y >= 37) return y == 36 ? rgb(0x8A6A10) : goldThread(u, y);
            int band = 29;
            if (y >= band - 1 && y <= band + 2 && y - band + 1 == 3 - Math.abs((u % 6) - 3)) return goldThread(u, y);
            return cloth(0xA5161E, u, y, 2);
        });
        // Ocean: deep blue to turquoise, rolling waves, white foam on the hem, a few bubbles
        CAPES.put("cape_ocean", (u, y) -> {
            int foam = 36 + (int) Math.round(Math.sin(u * 0.7) * 1.3);
            if (y >= foam) return y == foam ? rgb(0xFFFFFF) : n(u, y, 3) > 0.5 ? rgb(0xE6F7FF) : rgb(0xB9E6F7);
            if ((u == 4 && y == 22) || (u == 11 && y == 14) || (u == 15 && y == 27) || (u == 7 && y == 8)) return rgb(0xD8F3FF);
            int c = mix(0x0A2550, 0x1E8CC4, y / 40.0);
            if (y > 3 && Math.floorMod(y + (int) Math.round(Math.sin(u * 0.55 + y * 0.25) * 1.6), 7) == 0) return shade(mix(c, 0x7FD6F5, 0.6) & 0xFFFFFF, 1.05);
            if (y <= 2) return rgb(0x06162F);
            return shade(c & 0xFFFFFF, folds(u, y));
        });
        // Checker: a waving racing flag, red and white collar, a fringe on the hem
        CAPES.put("cape_checker", (u, y) -> {
            if (y <= 4) return y == 2 ? rgb(0xFFFFFF) : rgb(0xC8102E);
            if (y >= 38) return u % 2 == 0 ? rgb(0xE8E8E8) : (y == 39 ? 0 : rgb(0x2A2A2A));
            int su = u + (int) Math.round(Math.sin(y * 0.3) * 1.2);
            boolean black = (Math.floorMod(su, 8) < 4) ^ (((y - 5) % 8) < 4);
            return shade(black ? 0x161616 : 0xF2F2F2, folds(u, y));
        });
        // Royal: purple velvet, ermine collar and hem, gold edges and a jewelled crown at the spine
        CAPES.put("cape_royal", (u, y) -> {
            if (y <= 4 || y >= 33) {
                boolean tail = y <= 4 ? (u % 5 == 2 && y == 2) : ((u + (y / 3) * 2) % 5 == 1 && y % 3 >= 1 && y < 39);
                if (tail) return rgb(0x141414);
                return shade(0xF8F8F8, 0.93 + n(u, y, 5) * 0.09);
            }
            if (u >= 18 || y == 5 || y == 32) return goldThread(u, y);
            int cy = y - 15;
            boolean crown = cy >= 0 && cy <= 6 && u <= 5 && (cy >= 3 || u == 0 || u == 3 || u == 5 && cy >= 1);
            if (crown) {
                if (cy == 4 && (u == 0 || u == 3)) return u == 0 ? rgb(0xE0283C) : rgb(0x3A86FF);
                return goldThread(u, y);
            }
            return cloth(0x5B2A86, u, y, 6);
        });
        // Night: a starry sky fading to violet, a big shining star at the spine and two smaller ones
        CAPES.put("cape_night", (u, y) -> {
            int sy = y - 11;
            if ((u == 0 && Math.abs(sy) <= 4) || (sy == 0 && u <= 4) || (u <= 1 && Math.abs(sy) <= 1)) return Math.abs(sy) + u <= 1 ? rgb(0xFFFFFF) : rgb(0xFFF2B0);
            if ((u == 12 && (y == 24 || y == 26)) || (y == 25 && (u == 11 || u == 13))) return rgb(0xFFF6C8);
            if (u == 12 && y == 25) return rgb(0xFFFFFF);
            double s = n(u, y, 8);
            if (s > 0.965) return rgb(0xFFFFFF);
            if (s > 0.95) return rgb(0x8A96D8);
            if (y <= 2) return rgb(0x05081A);
            return shade(mix(0x0A0E26, 0x2A1650, y / 40.0) & 0xFFFFFF, folds(u, y));
        });
        // Flame: charcoal cloth glowing at the bottom, fire licking up from the hem, sparks flying up
        CAPES.put("cape_flame", (u, y) -> {
            int up = 39 - y;
            int flame = 8 + (int) (Math.sin(u * 0.9) * 3 + n(u, 0, 9) * 6);
            if (up < flame) {
                double t = up / (double) flame;
                return t < 0.3 ? rgb(0xFFF1A0) : t < 0.55 ? rgb(0xFFC23A) : t < 0.8 ? rgb(0xFF7A1A) : rgb(0xC8261A);
            }
            if (n(u, y, 10) > 0.975 && y > 14) return rgb(0xFFB040);
            if (y <= 2) return rgb(0x0E0E0E);
            double glow = Math.max(0, (y - 14) / 26.0);
            return shade(mix(0x1C1C1C, 0x5A1A0E, glow * glow) & 0xFFFFFF, folds(u, y) * (0.9 + n(u, y, 12) * 0.15));
        });
        // Redline: carbon weave, red neon edges, a red V across the back and a glowing diamond at the bottom
        CAPES.put("cape_redline", (u, y) -> {
            if (u >= 18 || y == 0 || y >= 38) return rgb(0xE0283C);
            if (u == 17 || y == 1 || y == 37) return rgb(0x5A0A12);
            double v = y - (6 + u * 1.15);
            if (Math.abs(v) <= 1.2) return rgb(0xE0283C);
            if (Math.abs(v - 4) <= 0.6) return rgb(0x9E1420);
            int dy = y - 31;
            if (Math.abs(dy) + u <= 3) return Math.abs(dy) + u <= 1 ? rgb(0xFF8A96) : rgb(0xE0283C);
            boolean weave = ((u / 2) + (y / 2)) % 2 == 0;
            return shade(weave ? 0x1E1E22 : 0x141417, folds(u, y) * (0.94 + n(u, y, 13) * 0.1));
        });
    }

    private static BufferedImage capeTexture(CapePaint c) {
        BufferedImage img = new BufferedImage(128, 64, BufferedImage.TYPE_INT_ARGB);
        for (int x = 0; x < 20; x++)
            for (int y = 0; y < 40; y++) {
                int col = c.at(19 - x, y); // x = 19 is the spine edge
                if (col == 0) continue;
                img.setRGB(72 + x, 4 + y, col);                    // back
                img.setRGB(67 - x, 4 + y, shade(col, 0.7));        // front (the lining, in shadow)
                if (x == 0) for (int u = 68; u < 72; u++) img.setRGB(u, 4 + y, shade(col, 0.8));
                if (x == 19) for (int u = 44; u < 48; u++) img.setRGB(u, 4 + y, shade(col, 0.8));
            }
        for (int x = 0; x < 20; x++) {
            int top = c.at(19 - x, 0), bot = c.at(19 - x, 39);
            if (bot == 0) bot = c.at(19 - x, 38);
            for (int v = 0; v < 4; v++) {
                if (top != 0) img.setRGB(48 + x, v, shade(top, 0.9));
                if (bot != 0) img.setRGB(68 + x, v, shade(bot, 0.8));
            }
        }
        return img;
    }

    /** Menu icon: the whole cape seen from behind (both halves). */
    private static BufferedImage hdCapeIcon(CapePaint c) {
        BufferedImage img = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
        for (int iy = 1; iy < 16; iy++) {
            int half = 4 + (iy - 1) * 3 / 14;
            for (int ix = 8 - half; ix < 8 + half; ix++) {
                int fromSpine = ix < 8 ? 7 - ix : ix - 8;
                int u = Math.min(19, fromSpine * 20 / half), y = Math.min(39, (iy - 1) * 40 / 15);
                int col = c.at(u, y);
                if (col != 0) img.setRGB(ix, iy, col);
            }
        }
        return outline(img);
    }

    // ---------------------------------------------------------------- textures

    /** Equipment textures: id -> (layer, 64x32 image). Layer is "humanoid" for boots and "wings" for capes/wings. */
    public static Map<String, Map.Entry<String, BufferedImage>> textures() {
        Map<String, Map.Entry<String, BufferedImage>> out = new LinkedHashMap<>();
        BOOTS.forEach((id, b) -> out.put(id, Map.entry("humanoid", bootTexture(b))));
        WINGS.forEach((id, w) -> out.put(id, Map.entry("wings", wingTexture(w))));
        CAPES.forEach((id, c) -> out.put(id, Map.entry("wings", capeTexture(c))));
        return out;
    }

    public static Map<String, BufferedImage> icons() {
        Map<String, BufferedImage> out = new LinkedHashMap<>();
        BOOTS.forEach((id, b) -> out.put(id, bootIcon(b)));
        WINGS.forEach((id, w) -> out.put(id, w.cape() ? capeIcon(w) : wingsIcon(w)));
        CAPES.forEach((id, c) -> out.put(id, hdCapeIcon(c)));
        return out;
    }

    public static boolean has(String id) {
        return BOOTS.containsKey(id) || WINGS.containsKey(id) || CAPES.containsKey(id);
    }

    private static BufferedImage bootTexture(Boot b) {
        // twice the game's resolution: the game scales the texture onto the same box, so every block pixel is 2x2 here
        BufferedImage img = new BufferedImage(128, 64, BufferedImage.TYPE_INT_ARGB);
        int h = 64 - b.top();
        // the leg box (u 0..31, v 40..63): outer side, front, inner side, back
        for (int x = 0; x < 32; x++)
            for (int y = 0; y < h; y++) {
                int c = b.side().at(x, y, 32, h);
                if (c != 0) img.setRGB(x, b.top() + y, c);
            }
        // the sole underneath (u 16..23, v 32..39), with a tread
        for (int x = 16; x < 24; x++) for (int y = 32; y < 40; y++) img.setRGB(x, y, (x + y) % 3 == 0 ? shade(b.sole(), 0.75) : rgb(b.sole()));
        return img;
    }

    private static BufferedImage wingTexture(Wing w) {
        BufferedImage img = new BufferedImage(64, 32, BufferedImage.TYPE_INT_ARGB);
        for (int x = 0; x < 10; x++)
            for (int y = 0; y < 20; y++) {
                int c = w.face().at(x, y, 10, 20);
                if (c == 0) continue;
                img.setRGB(36 + x, 2 + y, c);   // back
                img.setRGB(33 - x, 2 + y, c);   // front
                if (x == 0) for (int u = 34; u < 36; u++) img.setRGB(u, 2 + y, shade(c, 0.8));
                if (x == 9) for (int u = 22; u < 24; u++) img.setRGB(u, 2 + y, shade(c, 0.8));
                if (y == 0 || w.face().at(x, y - 1, 10, 20) == 0) for (int v = 0; v < 2; v++) img.setRGB(24 + x, v, shade(c, 0.9));
            }
        for (int x = 0; x < 10; x++) {
            int c = w.face().at(x, 19, 10, 20);
            if (c != 0) for (int v = 0; v < 2; v++) img.setRGB(34 + x, v, shade(c, 0.8));
        }
        return img;
    }

    // ---------------------------------------------------------------- icons

    /** Darker pixels where the shape meets transparency, so icons read on any menu background. */
    private static BufferedImage outline(BufferedImage img) {
        BufferedImage out = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
        for (int x = 0; x < 16; x++)
            for (int y = 0; y < 16; y++) {
                int c = img.getRGB(x, y);
                if ((c >>> 24) == 0) continue;
                boolean edge = x == 0 || y == 0 || x == 15 || y == 15 || (img.getRGB(x - 1, y) >>> 24) == 0 || (img.getRGB(x + 1, y) >>> 24) == 0
                        || (img.getRGB(x, y - 1) >>> 24) == 0 || (img.getRGB(x, y + 1) >>> 24) == 0;
                out.setRGB(x, y, edge ? shade(c, 0.6) : c);
            }
        return out;
    }

    private static BufferedImage bootIcon(Boot b) {
        BufferedImage img = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
        int h = 64 - b.top();
        for (int ix = 0; ix < 16; ix++)
            for (int iy = 1; iy < 16; iy++) {
                boolean shaft = ix >= 6 && ix <= 11 && iy <= 10, foot = ix >= 2 && ix <= 11 && iy >= 10 && iy <= 14;
                if (!shaft && !foot) continue;
                int row = Math.min(h - 1, (iy - 1) * h / 14);
                // the side of the boot as seen from the outside: shaft from the back half, foot along the whole side
                int x = shaft && !foot ? (ix - 6) + 1 : Math.min(7, (ix - 2) * 8 / 10);
                int c = b.side().at(x, row, 32, h);
                for (int k = 1; c == 0 && k < 4; k++) c = b.side().at(x, Math.min(h - 1, row + k), 32, h);
                if (c == 0) continue;
                img.setRGB(ix, iy, c);
            }
        return outline(img);
    }

    private static BufferedImage capeIcon(Wing w) {
        BufferedImage img = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
        for (int iy = 1; iy < 15; iy++) {
            int half = 4 + (iy - 1) * 3 / 13;
            for (int ix = 8 - half; ix < 8 + half; ix++) {
                int fromSpine = ix < 8 ? 7 - ix : ix - 8;
                int x = 9 - fromSpine * 10 / Math.max(1, half), y = (iy - 1) * 20 / 14;
                int c = w.face().at(Math.max(0, x), y, 10, 20);
                if (c != 0) img.setRGB(ix, iy, c);
            }
        }
        return outline(img);
    }

    private static BufferedImage wingsIcon(Wing w) {
        BufferedImage img = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
        for (int ix = 0; ix < 16; ix++)
            for (int iy = 0; iy < 16; iy++) {
                int fromSpine = ix < 8 ? 7 - ix : ix - 8;
                int x = 9 - fromSpine * 10 / 8, y = iy * 20 / 16;
                int c = w.face().at(Math.max(0, x), y, 10, 20);
                if (c != 0) img.setRGB(ix, iy, c);
            }
        return outline(img);
    }
}
