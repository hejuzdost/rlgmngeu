package eu.theredline.core;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * The houses of Redline Factory's town: old town houses with a shop on the ground floor (window, goods, striped awning),
 * flats above with shutters and flowers, and three kinds of roofs. A house is described by a {@link Lot} and built in
 * its own coordinates (see {@link F}), so the same house can face any side of the square.
 */
final class FactoryHouses {
    private FactoryHouses() {}

    /**
     * A building seen from the street: u goes along the front from the left to the right, y up, v inwards (0 is the
     * front wall, -1 in front of it). In the block names {f} {b} {l} {r} are the directions to the front, the back,
     * the left and the right, {a} the axis along the front and {pane} a pane's or fence's connections along it ({side}: across it).
     */
    static final class F {
        final Tycoon.Build b;
        final int x, z;
        final String front, back, left, right;
        private final boolean ns;

        F(Tycoon.Build b, int x, int z, String front) {
            this.b = b;
            this.x = x;
            this.z = z;
            this.front = front;
            switch (front) {
                case "south" -> { back = "north"; left = "west"; right = "east"; }
                case "north" -> { back = "south"; left = "east"; right = "west"; }
                case "east" -> { back = "west"; left = "south"; right = "north"; }
                default -> { back = "east"; left = "north"; right = "south"; }
            }
            ns = front.equals("south") || front.equals("north");
        }

        int wx(int u, int v) {
            return switch (front) { case "south" -> x + u; case "north" -> x - u; case "east" -> x - v; default -> x + v; };
        }

        int wz(int u, int v) {
            return switch (front) { case "south" -> z - v; case "north" -> z + v; case "east" -> z - u; default -> z + u; };
        }

        F set(int u, int y, int v, String key) {
            if (key.indexOf('{') >= 0) key = key.replace("{f}", front).replace("{b}", back).replace("{l}", left).replace("{r}", right)
                    .replace("{a}", ns ? "x" : "z").replace("{v}", ns ? "z" : "x").replace("{side}", ns ? "north=true,south=true" : "east=true,west=true").replace("{pane}", ns ? "east=true,west=true" : "north=true,south=true");
            b.set(wx(u, v), y, wz(u, v), key);
            return this;
        }

        F box(int u1, int y1, int v1, int u2, int y2, int v2, String key) {
            for (int y = y1; y <= y2; y++) for (int u = u1; u <= u2; u++) for (int v = v1; v <= v2; v++) set(u, y, v, key);
            return this;
        }
    }

    /** What the shops sell: the awning's colour, the sign, what stands in the window. */
    enum Shop {
        BAKERY("orange", "hay_block[axis={a}]", "cake", "barrel[facing={f}]"),
        BOOKS("green", "bookshelf", "chiseled_bookshelf[facing={f}]", "lectern[facing={f}]"),
        FLOWERS("pink", "flowering_azalea", "potted_red_tulip", "potted_blue_orchid"),
        TOYS("yellow", "slime_block", "red_glazed_terracotta", "light_blue_glazed_terracotta"),
        TOOLS("gray", "anvil[facing={r}]", "grindstone[face=floor,facing={f}]", "smithing_table"),
        CLOTHES("purple", "purple_wool", "loom[facing={f}]", "light_blue_wool"),
        CAFE("brown", "barrel[facing={f}]", "potted_fern", "cake"),
        SWEETS("magenta", "pink_concrete", "cake", "honeycomb_block"),
        PHARMACY("lime", "brewing_stand", "white_concrete", "potted_azure_bluet"),
        MUSIC("cyan", "jukebox", "bell[attachment=floor,facing={f}]", "jukebox");

        final String awning;
        final String[] goods;

        Shop(String awning, String... goods) {
            this.awning = awning;
            this.goods = goods;
        }

        String key() {
            return "rf.shop." + name().toLowerCase(java.util.Locale.ROOT);
        }
    }

    /** A house: its front left corner (seen from the street), where it faces, its size, looks and shop. */
    record Lot(int x, int z, String front, int w, int d, int floors, int style, int roof, Shop shop, long seed) {}

    /** wall, trim block, trim slab, trim stairs, roof stairs, roof block, shutters, the ground floor. */
    private static final String[][] STYLES = {
            {"yellow_terracotta", "smooth_quartz", "smooth_quartz_slab", "smooth_quartz_stairs", "brick_stairs", "bricks", "dark_oak_trapdoor", "smooth_sandstone"},
            {"white_terracotta", "stone_bricks", "stone_brick_slab", "stone_brick_stairs", "deepslate_tile_stairs", "deepslate_tiles", "spruce_trapdoor", "stone_bricks"},
            {"pink_terracotta", "smooth_quartz", "smooth_quartz_slab", "smooth_quartz_stairs", "deepslate_tile_stairs", "deepslate_tiles", "dark_oak_trapdoor", "polished_granite"},
            {"smooth_sandstone", "cut_sandstone", "smooth_sandstone_slab", "smooth_sandstone_stairs", "brick_stairs", "bricks", "warped_trapdoor", "cut_sandstone"},
            {"bricks", "smooth_quartz", "smooth_quartz_slab", "smooth_quartz_stairs", "deepslate_tile_stairs", "deepslate_tiles", "birch_trapdoor", "polished_andesite"},
            {"light_blue_terracotta", "smooth_quartz", "smooth_quartz_slab", "smooth_quartz_stairs", "brick_stairs", "bricks", "pale_oak_trapdoor", "polished_diorite"},
            {"white_concrete", "polished_granite", "polished_granite_slab", "polished_granite_stairs", "brick_stairs", "bricks", "mangrove_trapdoor", "polished_granite"},
            {"terracotta", "smooth_sandstone", "smooth_sandstone_slab", "smooth_sandstone_stairs", "deepslate_tile_stairs", "deepslate_tiles", "spruce_trapdoor", "smooth_sandstone"}};

    static int height(int floors) {
        return 4 + 4 * floors;
    }

    static void build(Tycoon.Build b, Lot lot) {
        F f = new F(b, lot.x, lot.z, lot.front);
        Random r = new Random(lot.seed);
        String[] st = STYLES[lot.style];
        String wall = st[0], trim = st[1], slab = st[2], shutter = st[6], ground = st[7];
        int w = lot.w, d = lot.d, h = height(lot.floors);
        // the shell: foundation, walls, floors with a lit room behind the front windows
        f.box(0, 0, 0, w - 1, 0, d - 1, "rf_foundation");
        f.box(0, 1, 0, w - 1, 4, 0, ground);
        f.box(0, 5, 0, w - 1, h, 0, wall);
        f.box(0, 1, d - 1, w - 1, h, d - 1, wall);
        f.box(0, 1, 1, 0, h, d - 2, wall);
        f.box(w - 1, 1, 1, w - 1, h, d - 2, wall);
        f.box(1, h, 1, w - 2, h, d - 2, "spruce_planks");
        for (int s = 0; s <= lot.floors; s++) {
            f.box(1, s * 4, 1, w - 2, s * 4, 3, "spruce_planks");
            f.box(1, s * 4 + 1, 4, w - 2, s * 4 + 3, 4, s == 0 ? "birch_planks" : r.nextBoolean() ? "white_terracotta" : "birch_planks");
            for (int u = 2; u < w - 1; u += 3) f.set(u, s * 4 + 3, 2, "light[level=13]");
        }
        // back windows, so the houses are not blind from behind
        for (int s = 1; s <= lot.floors; s++) for (int u = 2; u <= w - 3; u += 3) {
            f.box(u, s * 4 + 2, d - 1, u, s * 4 + 3, d - 1, "glass_pane[{pane}]");
            f.set(u, s * 4 + 3, d - 2, "light[level=11]");
        }
        // and windows in the side walls (the ends of a row are seen from the street)
        for (int s = 1; s <= lot.floors; s++) for (int v = 6; v < d - 1; v += 3) for (int u : new int[]{0, w - 1})
            f.box(u, s * 4 + 2, v, u, s * 4 + 3, v, "glass_pane[{side}]").set(u == 0 ? 1 : w - 2, s * 4 + 3, v, "light[level=11]").set(u, s * 4 + 1, v, trim).set(u, s * 4 + 4, v, trim);
        shopFront(f, lot, st, r);
        // the corners and the band over the shop
        for (int y = 1; y <= h; y++) if (y % 2 == 1 || y > 4) {
            f.set(0, y, 0, y > 4 && y % 2 == 0 ? wall : trim);
            f.set(w - 1, y, 0, y > 4 && y % 2 == 0 ? wall : trim);
        }
        // the flats: windows with shutters, sills, flowers under some
        int first = w % 3 == 0 ? 1 : 2;
        boolean flowers = r.nextInt(3) > 0, arches = r.nextBoolean();
        for (int s = 1; s <= lot.floors; s++) for (int u = first; u <= w - 2; u += 3) {
            int y = s * 4 + 2;
            f.box(u, y, 0, u, y + 1, 0, "glass_pane[{pane}]");
            f.set(u, y + 2, 0, trim);
            if (arches) f.set(u, y + 2, -1, slab + "[type=bottom]");
            f.box(u - 1, y, -1, u - 1, y + 1, -1, shutter + "[facing={f},open=true,half=bottom]");
            f.box(u + 1, y, -1, u + 1, y + 1, -1, shutter + "[facing={f},open=true,half=bottom]");
            if (s > 0 && flowers && (s + u) % 2 == 0) f.set(u, y - 1, -1, "flowering_azalea_leaves[persistent=true]");
            else f.set(u, y - 1, -1, slab + "[type=top]");
            // curtains, a plant or a bookcase inside
            int in = r.nextInt(4);
            if (in == 0) f.box(u, y, 3, u, y + 1, 3, "bookshelf");
            else if (in == 1) f.set(u, y - 1, 1, "spruce_planks").set(u, y, 1, "potted_fern");
        }
        // the eaves
        f.box(0, h, -1, w - 1, h, -1, slab + "[type=top]");
        roof(f, lot, st, h + 1, r);
    }

    /** The ground floor: a shop window with goods under a striped awning, the door beside it, the dark sign board above. */
    private static void shopFront(F f, Lot lot, String[] st, Random r) {
        int w = lot.w;
        boolean flip = (lot.seed & 1) == 0;
        int door = flip ? 1 : w - 2, a = flip ? 3 : 1, c = flip ? w - 2 : w - 4;
        String slab = st[2];
        f.box(0, 1, 0, w - 1, 1, 0, "polished_andesite");
        f.box(a, 2, 0, c, 3, 0, "glass_pane[{pane}]");
        for (int u = a; u <= c; u++) {
            f.set(u, 1, 1, "spruce_planks");
            f.set(u, 2, 1, lot.shop.goods[Math.floorMod(u + r.nextInt(2), lot.shop.goods.length)]);
        }
        f.box(a, 3, 1, c, 3, 1, "light[level=14]");
        f.set(door, 1, 0, "dark_oak_door[facing={b},half=lower,hinge=left,open=false]").set(door, 2, 0, "dark_oak_door[facing={b},half=upper,hinge=left,open=false]");
        f.box(door, 1, 1, door, 2, 1, "spruce_planks");
        f.set(door, 3, 0, "glass_pane[{pane}]");
        // the board the shop's name stands on (the text is a display), the awning in stripes
        f.box(1, 5, 0, w - 2, 5, 0, "dark_oak_planks");
        for (int u = 1; u <= w - 2; u++) {
            String col = u % 2 == 0 ? "white" : lot.shop.awning;
            f.set(u, 4, -1, col + "_wool_stairs[facing={b},half=bottom,shape=straight]");
        }
        f.set(0, 4, -1, "lantern[hanging=false]").set(0, 3, -1, slab + "[type=top]");
        f.set(w - 1, 4, -1, "lantern[hanging=false]").set(w - 1, 3, -1, slab + "[type=top]");
        // a doorstep, something green beside the door
        f.set(flip ? w - 1 : 0, 1, -1, "potted_flowering_azalea_bush");
    }

    private static void roof(F f, Lot lot, String[] st, int y, Random r) {
        int w = lot.w, d = lot.d;
        String wall = st[0], trim = st[1], slab = st[2], rs = st[4], rb = st[5];
        if (lot.roof == 2) {
            // the eaves to the street: up to the ridge along the front, dormers in it
            int half = (d + 1) / 2;
            for (int i = 0; i < half; i++) {
                for (int v = i; v <= d - 1 - i; v++) f.set(0, y + i, v, wall).set(w - 1, y + i, v, wall);
                f.box(0, y + i, i - 1, w - 1, y + i, i - 1, rs + "[facing={b},half=bottom,shape=straight]");
                f.box(0, y + i, d - i, w - 1, y + i, d - i, rs + "[facing={f},half=bottom,shape=straight]");
                if (i > 0) f.box(1, y + i - 1, i, w - 2, y + i - 1, i, rb).box(1, y + i - 1, d - 1 - i, w - 2, y + i - 1, d - 1 - i, rb);
            }
            f.box(0, y + half - 1, half - 1, w - 1, y + half - 1, d - half, rb);
            f.box(0, y + half, half - 1, w - 1, y + half, d - half, rb.equals("bricks") ? "brick_slab[type=bottom]" : "deepslate_tile_slab[type=bottom]");
            for (int u = w % 3 == 0 ? 1 : 2; u <= w - 2; u += 3) {
                f.box(u - 1, y + 1, 0, u + 1, y + 2, 1, wall);
                f.set(u, y + 1, 0, "glass_pane[{pane}]").set(u, y + 2, 0, "glass_pane[{pane}]").box(u, y + 1, 1, u, y + 2, 1, "yellow_stained_glass").set(u, y + 1, 2, "light[level=12]");
                f.set(u - 1, y + 3, 0, rs + "[facing={r},half=bottom,shape=straight]").set(u + 1, y + 3, 0, rs + "[facing={l},half=bottom,shape=straight]");
                f.set(u, y + 3, 0, rb).set(u - 1, y + 3, 1, rs + "[facing={r},half=bottom,shape=straight]").set(u + 1, y + 3, 1, rs + "[facing={l},half=bottom,shape=straight]").set(u, y + 3, 1, rb);
            }
            chimney(f, 1, y + half - 2, half + 1, r);
            return;
        }
        // the gable to the street
        int half = w / 2;
        boolean steps = lot.roof == 1;
        for (int i = 0; i < half; i++) {
            int from = steps ? 1 : -1;
            for (int v = from; v <= d; v++) {
                f.set(i, y + i, v, rs + "[facing={r},half=bottom,shape=straight]");
                f.set(w - 1 - i, y + i, v, rs + "[facing={l},half=bottom,shape=straight]");
            }
            if (i + 1 <= w - 2 - i) f.box(i + 1, y + i, 0, w - 2 - i, y + i, 0, wall).box(i + 1, y + i, d - 1, w - 2 - i, y + i, d - 1, wall);
        }
        if (w % 2 == 1) f.box(half, y + half, steps ? 1 : -1, half, y + half, d, rb.equals("bricks") ? "brick_slab[type=bottom]" : "deepslate_tile_slab[type=bottom]");
        if (steps) for (int i = 0; i < half; i++) {
            // the stepped gable stands higher than the roof behind it
            f.box(i, y + i, 0, w - 1 - i, y + i + 1, 0, wall);
            f.set(i, y + i + 1, 0, trim).set(w - 1 - i, y + i + 1, 0, trim);
            f.set(i, y + i + 2, 0, slab + "[type=bottom]").set(w - 1 - i, y + i + 2, 0, slab + "[type=bottom]");
        } else for (int i = 0; i < half - 1; i++) {
            f.set(i + 1, y + i, 0, trim).set(w - 2 - i, y + i, 0, trim);
        }
        // the attic window
        int m1 = (w - 1) / 2, m2 = w / 2;
        f.box(m1, y + 1, 0, m2, y + 1, 0, "glass_pane[{pane}]").box(m1, y + 1, 1, m2, y + 1, 1, "light[level=12]").box(m1, y + 1, 3, m2, y + 2, 3, "birch_planks");
        f.box(m1, y, -1, m2, y, -1, slab + "[type=top]");
        chimney(f, 1, y + 1, d - 4, r);
    }

    private static void chimney(F f, int u, int y, int v, Random r) {
        int top = y + 4;
        f.box(u, y, v, u, top, v, "bricks");
        f.set(u, top + 1, v, r.nextInt(3) == 0 ? "campfire[facing={f},lit=true,signal_fire=false]" : "flower_pot");
    }

    /** The town's houses: both sides of the square, its south side beside the town hall, and the boulevard. */
    static List<Lot> lots(int d) {
        List<Lot> out = new ArrayList<>();
        Random r = new Random(d * 977L + 13);
        Shop[] s = Shop.values();
        // the west side of the square (looking east), from the south to the north
        int z = 61, k = 0;
        int[] west = {9, 9, 11, 9, 11};
        Shop[] wests = {Shop.BOOKS, Shop.CAFE, Shop.BAKERY, Shop.TOYS, Shop.FLOWERS};
        int[] westRoof = {1, 2, 0, 2, 1}, westStyle = {1, 6, 0, 4, 2}, westFloors = {2, 2, 2, 3, 2};
        for (int w : west) {
            out.add(new Lot(-37, z, "east", w, 10, westFloors[k], westStyle[k], westRoof[k], wests[k], d * 100L + k));
            z -= w;
            k++;
        }
        // the east side, south of the bank (looking west), from the north to the south
        z = 33;
        int[] east = {9, 11, 9};
        Shop[] easts = {Shop.SWEETS, Shop.CLOTHES, Shop.MUSIC};
        int[] eastRoof = {1, 2, 0}, eastStyle = {3, 5, 7}, eastFloors = {2, 2, 3};
        for (int i = 0; i < 3; i++) {
            out.add(new Lot(36, z, "west", east[i], 10, eastFloors[i], eastStyle[i], eastRoof[i], easts[i], d * 100L + 20 + i));
            z += east[i];
        }
        // the south side (looking north), left and right of the town hall
        int[] south = {9, 9, 11};
        Shop[] southL = {Shop.PHARMACY, Shop.TOOLS, Shop.BAKERY}, southR = {Shop.CLOTHES, Shop.BOOKS, Shop.SWEETS};
        int[] roofL = {0, 1, 2}, roofR = {1, 0, 2}, styleL = {4, 0, 6}, styleR = {5, 3, 1};
        int xl = 45, xr = -17;
        for (int i = 0; i < 3; i++) {
            int w = south[2 - i];
            out.add(new Lot(xl, 64, "north", w, 11, 2 + i % 2, styleL[i], roofL[i], southL[i], d * 100L + 30 + i));
            xl -= w;
            w = south[i];
            out.add(new Lot(xr, 64, "north", w, 11, 3 - i % 2, styleR[i], roofR[i], southR[i], d * 100L + 40 + i));
            xr -= w;
        }
        // the boulevard: rows of three or four houses, a small gap with a tree between the rows
        for (int side : new int[]{-1, 1}) {
            int x = 47, last = -1, row = 0;
            while (true) {
                int w = new int[]{8, 9, 11, 9}[r.nextInt(4)];
                if (x + w > 222) break;
                int style;
                do style = r.nextInt(STYLES.length); while (style == last);
                last = style;
                // looking north: the front left corner is the eastern one
                int corner = side > 0 ? x + w - 1 : -x - 1;
                out.add(new Lot(corner, 14, "north", w, 11, 1 + r.nextInt(3), style, r.nextInt(3), s[r.nextInt(s.length)], r.nextInt(1 << 20)));
                x += w;
                if (++row == 3 + (x % 2)) {
                    row = 0;
                    x += 7;
                }
            }
        }
        return out;
    }
}
