package eu.theredline.core;

import java.util.HashMap;
import java.util.Map;

/**
 * The brushes the lobby is painted with, on top of {@link PkCanvas}: mirrored drawing (the plaza is the same on both
 * sides of its axis), discs, block letters, spires, and a last pass that joins fences, walls and panes and turns the
 * corners of stairs the way the game would (the blocks go into the world without physics). Knows nothing of the
 * server, so tools/lobby-check renders exactly what gets built.
 */
final class HubArt {
    final PkCanvas c;

    HubArt(PkCanvas c) {
        this.c = c;
    }

    // ---------------------------------------------------------------- drawing

    void s(int x, int y, int z, String b) {
        c.set(x, y, z, b);
    }

    /** The block and its mirror image across the plaza's axis (x = 0); null empties the cell. */
    void m(int x, int y, int z, String b) {
        String o = b == null ? "air" : b;
        c.set(x, y, z, o);
        if (x != 0) c.set(-x, y, z, flip(o));
    }

    void box(int x1, int y1, int z1, int x2, int y2, int z2, String b) {
        c.fill(x1, y1, z1, x2, y2, z2, b);
    }

    void mbox(int x1, int y1, int z1, int x2, int y2, int z2, String b) {
        c.fill(x1, y1, z1, x2, y2, z2, b);
        c.fill(-x1, y1, z1, -x2, y2, z2, flip(b));
    }

    void clear(int x1, int y1, int z1, int x2, int y2, int z2) {
        for (int x = Math.min(x1, x2); x <= Math.max(x1, x2); x++)
            for (int y = Math.min(y1, y2); y <= Math.max(y1, y2); y++)
                for (int z = Math.min(z1, z2); z <= Math.max(z1, z2); z++) c.clear(x, y, z);
    }

    void mclear(int x1, int y1, int z1, int x2, int y2, int z2) {
        clear(x1, y1, z1, x2, y2, z2);
        clear(-x1, y1, z1, -x2, y2, z2);
    }

    /** East becomes west and the other way round. */
    static String flip(String b) {
        if (b.indexOf('[') < 0) return b;
        String o = b.replace("facing=east", "facing=\1").replace("facing=west", "facing=east").replace("facing=\1", "facing=west");
        o = o.replace("east=", "\1=").replace("west=", "east=").replace("\1=", "west=");
        int r = o.indexOf("rotation=");
        if (r >= 0) {
            int e = r + 9;
            while (e < o.length() && Character.isDigit(o.charAt(e))) e++;
            o = o.substring(0, r + 9) + (16 - Integer.parseInt(o.substring(r + 9, e))) % 16 + o.substring(e);
        }
        return o;
    }

    interface Paint {
        /** The block for a cell at distance d from the middle, or null to leave it. */
        String at(int x, int z, double d);
    }

    void disc(int cx, int y, int cz, double r, Paint p) {
        int R = (int) Math.ceil(r);
        for (int x = -R; x <= R; x++) for (int z = -R; z <= R; z++) {
            double d = Math.hypot(x, z);
            if (d > r) continue;
            String b = p.at(x, z, d);
            if (b != null) c.set(cx + x, y, cz + z, b);
        }
    }

    void disc(int cx, int y, int cz, double r, String b) {
        disc(cx, y, cz, r, (x, z, d) -> b);
    }

    static String stairs(String mat, String facing) {
        return mat + "_stairs[facing=" + facing + "]";
    }

    /** Stairs hanging upside down. */
    static String under(String mat, String facing) {
        return mat + "_stairs[facing=" + facing + ",half=top]";
    }

    static String slab(String mat) {
        return mat + "_slab[type=bottom]";
    }

    static String slabTop(String mat) {
        return mat + "_slab[type=top]";
    }

    /** One of the blocks by place (patches, not salt and pepper): {@code size} is how wide a patch is. */
    static String patch(int x, int y, int z, double size, long seed, String... a) {
        double v = PkCanvas.fbm(x / size + y * 0.31, z / size - y * 0.17, seed, 2) * 0.75 + PkCanvas.hash3(x, y, z, seed) * 0.25;
        return a[(int) Math.max(0, Math.min(a.length - 1, (v - 0.22) / 0.56 * a.length))];
    }

    // ---------------------------------------------------------------- shapes

    /** A pointed round roof with a slight inward curve, in rings of full blocks edged with stairs. */
    void spire(int cx, int y, int cz, double r, int h, String mat, String full, String tip) {
        for (int k = 0; k < h; k++) {
            double t = k / (double) h, rad = r * Math.pow(1 - t, 1.35) + 0.35;
            int R = (int) Math.ceil(rad);
            for (int x = -R; x <= R; x++) for (int z = -R; z <= R; z++) {
                double d = Math.hypot(x, z);
                if (d > rad + 0.2) continue;
                double up = r * Math.pow(1 - (k + 1) / (double) h, 1.35) + 0.35;
                boolean covered = k < h - 1 && d <= up + 0.2;
                if (covered) {
                    if (d > up - 1.6) s(cx + x, y + k, cz + z, full);
                } else s(cx + x, y + k, cz + z, rad < 0.9 ? full : stairs(mat, Math.abs(x) >= Math.abs(z) ? x > 0 ? "west" : "east" : z > 0 ? "north" : "south"));
            }
        }
        s(cx, y + h, cz, tip);
        s(cx, y + h + 1, cz, tip);
        s(cx, y + h + 2, cz, "lightning_rod[facing=up]");
    }

    /** A text in block letters: rows of '#', facing south, its middle at x = cx, its foot at y. Returns its width. */
    int letters(String[][] glyphs, int gap, int cx, int y, int z, String face, String side, int depth) {
        int w = -gap;
        for (String[] g : glyphs) w += g[0].length() + gap;
        int x = cx - w / 2;
        for (String[] g : glyphs) {
            for (int row = 0; row < g.length; row++) for (int i = 0; i < g[row].length(); i++) {
                if (g[row].charAt(i) != '#') continue;
                for (int k = 0; k < depth; k++) s(x + i, y + g.length - 1 - row, z - k, k == 0 ? face : side);
            }
            x += g[0].length() + gap;
        }
        return w;
    }

    // ---------------------------------------------------------------- the last pass

    private static final int[][] SIDE = {{0, -1}, {1, 0}, {0, 1}, {-1, 0}};
    private static final String[] NAME = {"north", "east", "south", "west"};

    /** Joins fences, walls, bars and panes to their neighbours and turns the stairs' corners. */
    void finish() {
        Map<Long, String> out = new HashMap<>();
        for (int x = c.x0; x < c.x0 + c.sx; x++) for (int z = c.z0; z < c.z0 + c.sz; z++) for (int y = c.y0; y < c.y0 + c.sy; y++) {
            if (c.id(x, y, z) == 0) continue;
            String b = c.get(x, y, z), n = name(b), r = null;
            if (n.endsWith("_stairs")) r = stairShape(x, y, z, b);
            else if (n.endsWith("_fence") || n.endsWith("_pane") || n.endsWith("_bars")) r = join(x, y, z, n, false);
            else if (n.endsWith("_wall")) r = join(x, y, z, n, true);
            else if (n.endsWith("_leaves") && !b.contains("persistent")) r = n + "[persistent=true]";
            if (r != null && !r.equals(b)) out.put(key(x, y, z), r);
        }
        out.forEach((k, v) -> c.set((int) (k >> 40) - 5000, (int) (k >> 28 & 0xFFF), (int) (k & 0xFFFFFFF) - 5000, v));
    }

    private static long key(int x, int y, int z) {
        return (long) (x + 5000) << 40 | (long) y << 28 | (z + 5000);
    }

    static String name(String b) {
        int i = b.indexOf('[');
        return i < 0 ? b : b.substring(0, i);
    }

    private static String prop(String b, String key, String def) {
        int i = b.indexOf(key + "=");
        if (i < 0) return def;
        int e = i + key.length() + 1, j = e;
        while (j < b.length() && b.charAt(j) != ',' && b.charAt(j) != ']') j++;
        return b.substring(e, j);
    }

    /** A full cube things join to. */
    static boolean full(String b) {
        if (b == null) return false;
        String n = name(b);
        for (String t : new String[]{"_stairs", "_slab", "_fence", "_wall", "_pane", "_bars", "_gate", "_leaves", "glass", "water", "lava", "lantern", "chain", "torch", "carpet", "banner", "trapdoor",
                "_door", "button", "_rod", "end_rod", "candle", "snow", "flower", "campfire", "ladder", "_bed", "anvil", "pot", "rail", "sign", "head", "coral", "petals", "litter", "grate", "scaffolding", "chest", "plate"})
            if (n.contains(t)) return n.equals("sea_lantern") || n.equals("jack_o_lantern") || n.equals("snow_block") || n.equals("flowering_azalea");
        return !PkCanvas.plant(b) && !n.equals("air") && !n.equals("light") && !n.equals("barrier") && !n.equals("cake") && !n.equals("bell") && !n.equals("lectern");
    }

    private String join(int x, int y, int z, String n, boolean wall) {
        StringBuilder sb = new StringBuilder(n).append('[');
        boolean[] j = new boolean[4];
        boolean fence = n.endsWith("_fence");
        for (int i = 0; i < 4; i++) {
            String o = c.get(x + SIDE[i][0], y, z + SIDE[i][1]);
            String on = o == null ? "" : name(o);
            j[i] = full(o) || (fence ? on.endsWith("_fence") : on.endsWith("_wall") || on.endsWith("_pane") || on.endsWith("_bars"));
        }
        String above = c.get(x, y + 1, z);
        boolean covered = above != null && (full(above) || name(above).endsWith("_wall"));
        for (int i = 0; i < 4; i++) sb.append(i > 0 ? "," : "").append(NAME[i]).append('=').append(wall ? j[i] ? covered && full(above) ? "tall" : "low" : "none" : String.valueOf(j[i]));
        if (wall) sb.append(",up=").append(above != null || !(j[0] && j[2] && !j[1] && !j[3] || j[1] && j[3] && !j[0] && !j[2]));
        return sb.append(']').toString();
    }

    private static int side(String facing) {
        return facing.equals("north") ? 0 : facing.equals("east") ? 1 : facing.equals("south") ? 2 : 3;
    }

    private boolean sameHalf(String o, String half) {
        return o != null && name(o).endsWith("_stairs") && prop(o, "half", "bottom").equals(half);
    }

    /** No stairs of the same facing and half beside it on that side, so the corner may turn. */
    private boolean free(int x, int y, int z, int dir, int f, String half) {
        String o = c.get(x + SIDE[dir][0], y, z + SIDE[dir][1]);
        return !(sameHalf(o, half) && side(prop(o, "facing", "north")) == f);
    }

    private String stairShape(int x, int y, int z, String b) {
        int f = side(prop(b, "facing", "north"));
        String half = prop(b, "half", "bottom"), shape = "straight";
        String front = c.get(x + SIDE[f][0], y, z + SIDE[f][1]), back = c.get(x + SIDE[(f + 2) % 4][0], y, z + SIDE[(f + 2) % 4][1]);
        if (sameHalf(front, half)) {
            int g = side(prop(front, "facing", "north"));
            if (g % 2 != f % 2 && free(x, y, z, (g + 2) % 4, f, half)) shape = g == (f + 3) % 4 ? "outer_left" : "outer_right";
        }
        if (shape.equals("straight") && sameHalf(back, half)) {
            int g = side(prop(back, "facing", "north"));
            if (g % 2 != f % 2 && free(x, y, z, g, f, half)) shape = g == (f + 3) % 4 ? "inner_left" : "inner_right";
        }
        return name(b) + "[facing=" + NAME[f] + ",half=" + half + ",shape=" + shape + "]";
    }
}
