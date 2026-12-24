package eu.theredline.core;

import eu.theredline.core.TowerBuild.Plan;
import eu.theredline.core.TowerBuild.Theme;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.TreeMap;

/**
 * The builder's kit of the tower's rooms. Everything a room is made of goes through here, so every room obeys the same
 * rules:
 * <ul>
 * <li><b>even</b>: {@link #m} draws a thing on both sides of the middle line, {@link #q} in all four quarters - what is
 * on the left is on the right, block states included;</li>
 * <li><b>one rhythm</b>: pilasters, ceiling beams and floor joints all stand on the same lines, every six blocks;</li>
 * <li><b>one style</b> a phase ({@link Style}): a handful of materials, each with one job;</li>
 * <li><b>joined up</b>: {@link #join} connects fences, walls, bars and panes and turns the stairs' corners, which the
 * game would only do for blocks placed by hand.</li>
 * </ul>
 * Blocks are kept as text ("stone_brick_stairs[facing=north,half=top]") until the room is finished.
 */
final class TowerArch {

    static final int S = TowerBuild.SIZE, L = S - 1, M = TowerBuild.MID, H = TowerBuild.H;
    /** The lines everything stands on. */
    static final int[] LINES = {2, 8, 14, 20, 26, 32, 38};

    /** The materials of a phase, each with one job. */
    record Style(String wall, String worn, String base, String pilaster, String cap, String beam, String ceiling,
                 String floor, String joint, String accent, String column, String stairs, String slab, String rail,
                 String lamp, String glow, String banner, String carpet, String gate, String wood, String pane) {
    }

    static Style style(Theme t) {
        return switch (t) {
            case RUINS -> new Style("stone_bricks", "cracked_stone_bricks", "polished_andesite", "stripped_spruce_log[axis=y]", "chiseled_stone_bricks", "spruce_planks", "dark_oak_planks",
                    "stone_bricks", "polished_andesite", "smooth_stone", "stone_bricks", "stone_brick_stairs", "stone_brick_slab", "stone_brick_wall",
                    "lantern", "ochre_froglight", "brown", "brown_carpet", "iron_bars", "spruce", "glass_pane");
            case CRYPT -> new Style("tuff_bricks", "polished_tuff", "polished_tuff", "dark_prismarine", "chiseled_tuff_bricks", "dark_prismarine", "deepslate_tiles",
                    "prismarine_bricks", "dark_prismarine", "polished_tuff", "dark_prismarine", "dark_prismarine_stairs", "dark_prismarine_slab", "tuff_brick_wall",
                    "soul_lantern", "sea_lantern", "cyan", "cyan_carpet", "iron_bars", "dark_oak", "cyan_stained_glass_pane");
            case FORGE -> new Style("polished_blackstone_bricks", "cracked_polished_blackstone_bricks", "polished_blackstone", "polished_basalt[axis=y]", "chiseled_polished_blackstone", "nether_bricks", "blackstone",
                    "deepslate_tiles", "polished_blackstone", "nether_bricks", "polished_basalt[axis=y]", "polished_blackstone_brick_stairs", "polished_blackstone_brick_slab", "polished_blackstone_brick_wall",
                    "lantern", "shroomlight", "orange", "orange_carpet", "iron_bars", "dark_oak", "orange_stained_glass_pane");
            case ASTRAL -> new Style("purpur_block", "purpur_block", "smooth_quartz", "quartz_pillar[axis=y]", "chiseled_quartz_block", "obsidian", "black_concrete",
                    "calcite", "purpur_block", "amethyst_block", "quartz_pillar[axis=y]", "purpur_stairs", "purpur_slab", "diorite_wall",
                    "soul_lantern", "pearlescent_froglight", "purple", "purple_carpet", "purple_stained_glass_pane", "dark_oak", "purple_stained_glass_pane");
            case CROWN -> new Style("red_nether_bricks", "nether_bricks", "polished_blackstone", "polished_blackstone_bricks", "chiseled_polished_blackstone", "dark_oak_planks", "blackstone",
                    "polished_deepslate", "polished_blackstone", "red_nether_bricks", "quartz_pillar[axis=y]", "polished_blackstone_stairs", "polished_blackstone_slab", "polished_blackstone_wall",
                    "lantern", "shroomlight", "red", "red_carpet", "red_stained_glass_pane", "dark_oak", "red_stained_glass_pane");
        };
    }

    final Plan pl;
    final Theme theme;
    final Style st;
    final Random r;
    final Map<Long, String> b = new LinkedHashMap<>();

    TowerArch(Plan pl, Random r) {
        this.pl = pl;
        this.theme = pl.theme;
        this.st = style(pl.theme);
        this.r = r;
    }

    // ================================================================ placing

    void set(int x, int y, int z, String d) {
        b.put(TowerBuild.key(x, y, z), d);
    }

    String get(int x, int y, int z) {
        return b.getOrDefault(TowerBuild.key(x, y, z), "air");
    }

    /** On both sides of the middle line (x = 20). */
    void m(int x, int y, int z, String d) {
        set(x, y, z, d);
        if (x != M) set(L - x, y, z, flipX(d));
    }

    /** In all four quarters. */
    void q(int x, int y, int z, String d) {
        m(x, y, z, d);
        if (z != M) m(x, y, L - z, flipZ(d));
    }

    void box(int x1, int y1, int z1, int x2, int y2, int z2, String d) {
        for (int x = x1; x <= x2; x++) for (int y = y1; y <= y2; y++) for (int z = z1; z <= z2; z++) set(x, y, z, d);
    }

    void mbox(int x1, int y1, int z1, int x2, int y2, int z2, String d) {
        for (int x = x1; x <= x2; x++) for (int y = y1; y <= y2; y++) for (int z = z1; z <= z2; z++) m(x, y, z, d);
    }

    void qbox(int x1, int y1, int z1, int x2, int y2, int z2, String d) {
        for (int x = x1; x <= x2; x++) for (int y = y1; y <= y2; y++) for (int z = z1; z <= z2; z++) q(x, y, z, d);
    }

    /** A stair of the phase going up towards {@code facing}; upside down under an overhang. */
    String stair(String facing, boolean top) {
        return st.stairs + "[facing=" + facing + ",half=" + (top ? "top" : "bottom") + "]";
    }

    static String stair(String id, String facing, boolean top) {
        return id + "[facing=" + facing + ",half=" + (top ? "top" : "bottom") + "]";
    }

    String slab(boolean top) {
        return st.slab + "[type=" + (top ? "top" : "bottom") + "]";
    }

    String lamp(boolean hanging) {
        return st.lamp + "[hanging=" + hanging + "]";
    }

    String banner(String facing) {
        return st.banner + "_wall_banner[facing=" + facing + "]";
    }

    static String candles(int n) {
        return "candle[candles=" + n + ",lit=true]";
    }

    // ---------------------------------------------------------------- turning block states over

    static String id(String d) {
        int i = d.indexOf('[');
        return i < 0 ? d : d.substring(0, i);
    }

    static Map<String, String> props(String d) {
        Map<String, String> m = new TreeMap<>();
        int i = d.indexOf('[');
        if (i < 0) return m;
        for (String kv : d.substring(i + 1, d.length() - 1).split(",")) {
            int e = kv.indexOf('=');
            if (e > 0) m.put(kv.substring(0, e), kv.substring(e + 1));
        }
        return m;
    }

    static String make(String id, Map<String, String> p) {
        if (p.isEmpty()) return id;
        StringBuilder sb = new StringBuilder(id).append('[');
        boolean first = true;
        for (Map.Entry<String, String> e : p.entrySet()) {
            if (!first) sb.append(',');
            first = false;
            sb.append(e.getKey()).append('=').append(e.getValue());
        }
        return sb.append(']').toString();
    }

    static String flipX(String d) {
        return flip(d, "east", "west", true);
    }

    static String flipZ(String d) {
        return flip(d, "north", "south", false);
    }

    private static String flip(String d, String a, String c, boolean x) {
        if (d.indexOf('[') < 0) return d;
        Map<String, String> p = props(d);
        String f = p.get("facing");
        if (a.equals(f)) p.put("facing", c);
        else if (c.equals(f)) p.put("facing", a);
        String va = p.get(a), vc = p.get(c);
        if (va != null || vc != null) {
            p.remove(a);
            p.remove(c);
            if (va != null) p.put(c, va);
            if (vc != null) p.put(a, vc);
        }
        if (p.containsKey("rotation")) {
            int n = Integer.parseInt(p.get("rotation"));
            p.put("rotation", String.valueOf(((x ? 16 - n : 24 - n) + 16) % 16));
        }
        return make(id(d), p);
    }

    /** A block meant for the north wall (looking south into the room) turned for another wall. */
    private static String turn(String d, int side) {
        return switch (side) {
            case 0 -> d;
            case 1 -> flipZ(d);
            case 2 -> across(d);
            default -> flipX(across(d));
        };
    }

    private static String across(String d) {
        if (d.indexOf('[') < 0) return d;
        Map<String, String> p = props(d);
        String f = p.get("facing");
        if (f != null) p.put("facing", switch (f) {
            case "north" -> "west";
            case "west" -> "north";
            case "south" -> "east";
            case "east" -> "south";
            default -> f;
        });
        if ("x".equals(p.get("axis"))) p.put("axis", "z");
        else if ("z".equals(p.get("axis"))) p.put("axis", "x");
        return make(id(d), p);
    }

    /** On a wall: {@code side} 0 north, 1 south, 2 west, 3 east; {@code a} along it, {@code d} in from it. Drawn for the north wall. */
    void wall(int side, int a, int d, int y, String s) {
        String t = turn(s, side);
        switch (side) {
            case 0 -> set(a, y, d, t);
            case 1 -> set(a, y, L - d, t);
            case 2 -> set(d, y, a, t);
            default -> set(L - d, y, a, t);
        }
    }

    // ================================================================ the frame of every room

    /** How the floor is laid. */
    enum Floor { GRID, CHECK, DIAMOND, RINGS, NAVE }

    /** What fills the bays between the pilasters. */
    enum Bay { WINDOW, BANNER, NICHE, PLAIN }

    /**
     * The shell every room shares: the floor, the walls with a plinth, pilasters every six blocks, a string course and a
     * cornice, the coffered ceiling with its lamps, both portals and the hall behind the exit with its two ways up.
     */
    void frame(Floor pattern, Bay first, Bay second) {
        for (int x = 1; x < L; x++)
            for (int z = 1; z < L; z++) {
                set(x, 0, z, floorAt(pattern, x, z));
                set(x, -1, z, st.floor);
                boolean bx = line(x), bz = line(z);
                set(x, H, z, st.ceiling);
                if (bx || bz) set(x, H - 1, z, st.beam);
            }
        // the walls
        for (int side = 0; side < 4; side++)
            for (int a = 0; a <= L; a++)
                for (int y = -1; y <= H; y++) {
                    String w = y <= 1 || y == 8 || y >= H - 1 ? st.base : r.nextInt(12) == 0 ? st.worn : st.wall;
                    wall(side, a, 0, y, w);
                }
        for (int side = 0; side < 4; side++) {
            // the cornice, all the way round
            for (int a = 1; a < L; a++) wall(side, a, 1, H - 1, stair("north", true));
            for (int a : LINES) {
                if (side < 2 && a == M) continue;
                for (int y = 1; y < H; y++) wall(side, a, 1, y, y == 1 || y == 8 || y == H - 1 ? st.cap : st.pilaster);
                wall(side, a, 2, H - 1, stair("north", true));
            }
            for (int i = 0; i + 1 < LINES.length; i++) {
                int mid = (LINES[i] + LINES[i + 1]) / 2;
                if (side < 2 && Math.abs(mid - M) < 6) continue;
                bay(side, mid, side < 2 ? first : (i % 2 == 0) ? first : second);
            }
        }
        portal(0);
        portal(1);
        hall();
        // the lamps: one in the middle of every other coffer
        for (int x : new int[]{5, 11, 17}) for (int z : new int[]{5, 11, 17}) if ((x + z) / 6 % 2 == 1) hanging(x, z, 3);
    }

    static boolean line(int a) {
        return (a - 2) % 6 == 0;
    }

    private String floorAt(Floor p, int x, int z) {
        int dx = Math.abs(x - M), dz = Math.abs(z - M), edge = Math.min(Math.min(x, L - x), Math.min(z, L - z));
        if (edge <= 1) return st.joint;
        return switch (p) {
            case GRID -> line(x) || line(z) ? st.joint : st.floor;
            case CHECK -> ((x + 1) / 3 + (z + 1) / 3) % 2 == 0 ? st.floor : st.joint;
            case DIAMOND -> (dx + dz) % 6 == 0 ? st.joint : (dx + dz) < 6 ? st.accent : st.floor;
            case RINGS -> {
                double d = Math.hypot(dx, dz);
                yield d < 2.5 ? st.accent : Math.abs(d - 6) < 0.6 || Math.abs(d - 12) < 0.6 || Math.abs(d - 17) < 0.6 ? st.joint : st.floor;
            }
            case NAVE -> dx <= 2 ? st.accent : dx == 3 ? st.joint : line(z) ? st.joint : st.floor;
        };
    }

    /** One bay (five wide) between two pilasters. */
    private void bay(int side, int mid, Bay kind) {
        // an arch over it, whatever is in it
        wall(side, mid - 2, 1, 13, stair("west", true));
        wall(side, mid + 2, 1, 13, stair("east", true));
        for (int a = mid - 2; a <= mid + 2; a++) wall(side, a, 1, 14, slab(true));
        switch (kind) {
            case WINDOW -> {
                for (int a = mid - 1; a <= mid + 1; a++) for (int y = 9; y <= 12; y++) wall(side, a, 0, y, st.pane);
                for (int a = mid - 1; a <= mid + 1; a++) wall(side, a, 1, 8, stair("north", true));
            }
            case BANNER -> {
                wall(side, mid - 1, 1, 6, banner("south"));
                wall(side, mid + 1, 1, 6, banner("south"));
                wall(side, mid, 1, 9, slab(true));
                wall(side, mid, 1, 10, lamp(false));
            }
            case NICHE -> niche(side, mid);
            default -> {
            }
        }
    }

    /** A niche three wide in the wall with the phase's own thing in it. */
    private void niche(int side, int mid) {
        for (int a = mid - 1; a <= mid + 1; a++)
            for (int y = 2; y <= 5; y++) {
                wall(side, a, -1, y, st.wall);
                wall(side, a, 0, y, "air");
            }
        for (int a = mid - 1; a <= mid + 1; a++) {
            wall(side, a, -1, 1, st.base);
            wall(side, a, -1, 6, st.base);
        }
        wall(side, mid - 1, 0, 5, stair("west", true));
        wall(side, mid + 1, 0, 5, stair("east", true));
        switch (theme) {
            case RUINS -> {
                wall(side, mid, 0, 2, st.cap);
                wall(side, mid, 0, 3, lamp(false));
                wall(side, mid - 1, 0, 2, "barrel[facing=up]");
                wall(side, mid + 1, 0, 2, "barrel[facing=up]");
            }
            case CRYPT -> {
                for (int a = mid - 1; a <= mid + 1; a++) wall(side, a, 0, 2, "bone_block[axis=x]");
                wall(side, mid, 0, 3, "skeleton_skull[rotation=" + new int[]{8, 0, 4, 12}[side] + "]");
                wall(side, mid - 1, 0, 3, candles(2));
                wall(side, mid + 1, 0, 3, candles(2));
            }
            case FORGE -> {
                // a furnace mouth: lava behind bars
                for (int a = mid - 1; a <= mid + 1; a++) {
                    wall(side, a, -2, 1, st.base);
                    for (int y = 2; y <= 5; y++) wall(side, a, -2, y, st.wall);
                    for (int y = 2; y <= 4; y++) wall(side, a, -1, y, y == 2 ? "lava" : "air");
                    for (int y = 2; y <= 4; y++) wall(side, a, 0, y, "iron_bars");
                }
                for (int y = 1; y <= 5; y++) {
                    wall(side, mid - 2, -1, y, st.wall);
                    wall(side, mid + 2, -1, y, st.wall);
                }
                for (int a = mid - 1; a <= mid + 1; a++) wall(side, a, -1, 5, st.wall);
                for (int a = mid - 1; a <= mid + 1; a++) wall(side, a, 0, 5, st.wall);
            }
            case ASTRAL -> {
                wall(side, mid, 0, 2, "amethyst_block");
                wall(side, mid, 0, 3, "amethyst_cluster[facing=up]");
                wall(side, mid - 1, 0, 2, "chiseled_quartz_block");
                wall(side, mid + 1, 0, 2, "chiseled_quartz_block");
                wall(side, mid - 1, 0, 3, candles(3));
                wall(side, mid + 1, 0, 3, candles(3));
            }
            case CROWN -> {
                wall(side, mid, 0, 2, st.cap);
                wall(side, mid, 0, 3, "decorated_pot");
                wall(side, mid - 1, 0, 2, "red_candle[candles=4,lit=true]");
                wall(side, mid + 1, 0, 2, "red_candle[candles=4,lit=true]");
            }
        }
    }

    /** The portal round a gate: two pilasters, a stepped arch, a banner on either side. */
    private void portal(int side) {
        for (int a = M - 4; a <= M + 4; a++) for (int y = 1; y <= 7; y++) wall(side, a, 0, y, y == 1 ? st.base : st.wall);
        for (int s = -1; s <= 1; s += 2) {
            for (int y = 1; y <= 6; y++) wall(side, M + 2 * s, 0, y, st.base);
            for (int y = 1; y <= 7; y++) wall(side, M + 3 * s, 1, y, y == 1 || y == 7 ? st.cap : st.pilaster);
            wall(side, M + 2 * s, 1, 6, stair(s < 0 ? "west" : "east", true));
            wall(side, M + 5 * s, 1, 6, banner("south"));
        }
        for (int a = M - 2; a <= M + 2; a++) wall(side, a, 1, 7, a == M ? st.cap : st.base);
        for (int a = M - 1; a <= M + 1; a++) {
            for (int y = 1; y <= 4; y++) wall(side, a, 0, y, st.gate);
            wall(side, a, 0, 5, st.cap);
        }
        for (int a = M - 3; a <= M + 3; a++) wall(side, a, 1, 8, slab(Math.abs(a - M) == 3));
        wall(side, M - 3, 1, 9, lamp(false));
        wall(side, M + 3, 1, 9, lamp(false));
    }

    /** The hall behind the exit: a pier in the middle parts it into the two ways up. */
    private void hall() {
        for (int x = M - 6; x <= M + 6; x++)
            for (int z = -8; z <= -1; z++)
                for (int y = -1; y <= 6; y++) {
                    boolean edge = x == M - 6 || x == M + 6 || z == -8;
                    set(x, y, z, y <= 0 ? (y == 0 && z >= -6 && !edge && Math.abs(x - M) >= 2 && Math.abs(x - M) <= 4 && z <= -4 ? st.accent : st.joint) : y == 6 ? st.beam : edge ? (y == 1 ? st.base : st.wall) : "air");
                }
        for (int x = M - 1; x <= M + 1; x++) for (int z = -7; z <= -4; z++) for (int y = 1; y <= 5; y++) set(x, y, z, y == 1 || y == 5 ? st.cap : st.column);
        for (int x = M - 6; x <= M + 6; x++) for (int y = 1; y <= 6; y++) if (Math.abs(x - M) > 1 || y > 4) if (!b.containsKey(TowerBuild.key(x, y, 0))) set(x, y, 0, st.wall);
        m(M - 3, 5, -2, lamp(true));
        // the two alcoves at the end, lit from the wall behind
        for (int s = -1; s <= 1; s += 2) {
            int c = M + 3 * s;
            for (int y = 1; y <= 4; y++) set(c, y, -8, y == 1 ? st.base : st.glow);
            set(c, 1, -6, st.carpet);
            set(c - 1, 1, -6, st.carpet);
            set(c + 1, 1, -6, st.carpet);
        }
    }

    // ================================================================ pieces

    /** A lamp on a chain from the ceiling, in all four quarters. */
    void hanging(int x, int z, int chain) {
        for (int y = H - 1; y > H - 1 - chain; y--) q(x, y, z, "iron_chain[axis=y]");
        q(x, H - 1 - chain, z, lamp(true));
    }

    /** A chandelier: a ring of lamps under a cross of slabs (in all quarters its place is mirrored to). */
    void chandelier(int x, int z, int drop) {
        for (int y = H - 1; y > H - 1 - drop; y--) q(x, y, z, "iron_chain[axis=y]");
        int y = H - 1 - drop;
        q(x, y, z, st.cap);
        for (int[] d : new int[][]{{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
            q(x + d[0], y, z + d[1], slab(true));
        }
        for (int[] d : new int[][]{{1, 1}, {-1, 1}, {1, -1}, {-1, -1}}) q(x + d[0], y, z + d[1], slab(true));
        for (int[] d : new int[][]{{2, 0}, {-2, 0}, {0, 2}, {0, -2}}) {
            q(x + d[0], y, z + d[1], slab(true));
            q(x + d[0], y + 1, z + d[1], candles(4));
        }
        q(x, y - 1, z, lamp(true));
    }

    /** A round column (a cross of five) from the floor to the ceiling on a square base, with a capital. In all quarters. */
    void column(int x, int z) {
        for (int y = 1; y < H; y++)
            for (int dx = -1; dx <= 1; dx++)
                for (int dz = -1; dz <= 1; dz++) {
                    boolean corner = dx != 0 && dz != 0;
                    if (y == 1) q(x + dx, y, z + dz, st.base);
                    else if (!corner) q(x + dx, y, z + dz, y == 2 || y == H - 2 ? st.cap : st.column);
                    else if (y == H - 1) q(x + dx, y, z + dz, st.beam);
                    else if (y == H - 2) q(x + dx, y, z + dz, stair(dx < 0 ? "east" : "west", true));
                }
    }

    /** A slim pillar, one block thick, with a collar of steps at its foot. In all quarters. */
    void pillar(int x, int z) {
        for (int y = 1; y < H; y++) q(x, y, z, y == 1 || y == H - 1 ? st.cap : st.column);
        q(x - 1, 1, z, stair("east", false));
        q(x + 1, 1, z, stair("west", false));
        q(x, 1, z - 1, stair("south", false));
        q(x, 1, z + 1, stair("north", false));
        q(x - 1, H - 2, z, stair("east", true));
        q(x + 1, H - 2, z, stair("west", true));
        q(x, H - 2, z - 1, stair("south", true));
        q(x, H - 2, z + 1, stair("north", true));
    }

    /** An arch along z between two columns at {@code z1} and {@code z2} (their middles), springing at {@code y}; on both sides. */
    void arch(int x, int z1, int z2, int y) {
        int a = z1 + 2, c = z2 - 2;
        m(x, y, a, stair("north", true));
        m(x, y, c, stair("south", true));
        for (int z = a; z <= c; z++) {
            m(x, y + 1, z, z == a + 1 ? stair("north", true) : z == c - 1 ? stair("south", true) : z == a || z == c ? st.wall : slab(true));
            m(x, y + 2, z, st.base);
        }
    }

    /** A step-up platform: {@code h} high, steps on its south side, and rails on the others where it is higher than one. */
    void dais(int x1, int z1, int x2, int z2, int h, String top) {
        for (int y = 1; y <= h; y++)
            for (int x = x1 - (h - y); x <= x2 + (h - y); x++)
                for (int z = z1 - (h - y); z <= z2 + (h - y); z++) set(x, y, z, y == h ? top : st.base);
        for (int y = 1; y <= h; y++) {
            int o = h - y + 1, ax = x1 - o, cx = x2 + o, az = z1 - o, cz = z2 + o;
            for (int x = ax; x <= cx; x++) {
                set(x, y, cz, stair("north", false));
                set(x, y, az, stair("south", false));
            }
            for (int z = az + 1; z < cz; z++) {
                set(ax, y, z, stair("east", false));
                set(cx, y, z, stair("west", false));
            }
        }
    }

    /** A fire bowl on a foot, in all quarters. */
    void brazier(int x, int z) {
        boolean soul = theme == Theme.CRYPT || theme == Theme.ASTRAL;
        q(x, 1, z, st.cap);
        q(x, 2, z, (soul ? "soul_campfire" : "campfire") + "[lit=true]");
        q(x - 1, 1, z, stair("east", false));
        q(x + 1, 1, z, stair("west", false));
        q(x, 1, z - 1, stair("south", false));
        q(x, 1, z + 1, stair("north", false));
        pl.ambience.add(new int[]{x, 3, z});
        pl.ambience.add(new int[]{L - x, 3, L - z});
    }

    /** A lamp post, in all quarters. */
    void post(int x, int z) {
        q(x, 1, z, st.cap);
        q(x, 2, z, st.rail);
        q(x, 3, z, st.rail);
        q(x, 4, z, lamp(false));
    }

    /** A low wall to take cover behind (two high), in all quarters. */
    void cover(int x1, int z1, int x2, int z2) {
        for (int x = x1; x <= x2; x++)
            for (int z = z1; z <= z2; z++) {
                q(x, 1, z, st.base);
                q(x, 2, z, st.rail);
            }
    }

    /** A solid block of masonry with a plinth and a coping, in all quarters. */
    void block(int x1, int z1, int x2, int z2, int h) {
        for (int x = x1; x <= x2; x++)
            for (int z = z1; z <= z2; z++)
                for (int y = 1; y <= h; y++) {
                    boolean corner = (x == x1 || x == x2) && (z == z1 || z == z2);
                    q(x, y, z, y == 1 || y == h ? st.base : corner ? st.pilaster : st.wall);
                }
    }

    /** A place where a hidden chest may stand (0 facing south, 1 west, 2 north, 3 east), and its mirror image. */
    void nook(int x, int z, int face) {
        pl.nooks.add(new int[]{x, z, face});
        if (x != M) pl.nooks.add(new int[]{L - x, z, face == 1 ? 3 : face == 3 ? 1 : face});
    }

    void qnook(int x, int z, int face) {
        nook(x, z, face);
        nook(x, L - z, face == 0 ? 2 : face == 2 ? 0 : face);
    }

    // ================================================================ finishing

    /** Soft light everywhere (invisible), so no corner is black; then everything joined and handed to the plan. */
    void finish() {
        for (int x = 5; x <= 35; x += 6)
            for (int z = 5; z <= 35; z += 6)
                for (int y : new int[]{4, 9}) if (get(x, y, z).equals("air")) set(x, y, z, "light[level=11]");
        join(b);
        Map<String, org.bukkit.block.data.BlockData> known = new java.util.HashMap<>();
        for (Map.Entry<Long, String> e : b.entrySet()) {
            long k = e.getKey();
            pl.set(TowerBuild.kx(k), TowerBuild.ky(k), TowerBuild.kz(k), known.computeIfAbsent(e.getValue(), TowerBuild::bd));
        }
    }

    private static final String[] SOFT = {"_carpet", "torch", "lantern", "candle", "banner", "vine", "lichen", "roots", "fern", "grass", "tulip", "poppy", "daisy", "lily", "cobweb", "chain",
            "end_rod", "pressure_plate", "water", "lava", "sapling", "fungus", "sea_pickle", "amethyst_cluster", "amethyst_bud", "dripstone", "skull", "_head", "button", "lever", "flower",
            "campfire", "_bed", "_slab", "_stairs", "_fence", "_wall", "_pane", "iron_bars", "trapdoor", "_door", "anvil", "lectern", "pot", "cake", "bell", "grindstone", "stonecutter", "hopper",
            "enchanting_table", "brewing_stand", "heavy_core", "lightning_rod", "decorated_pot", "chest", "conduit", "leaves", "snow", "cauldron", "ladder", "sign", "composter", "dirt_path", "farmland",
            "wheat", "beetroots", "carrots", "sweet_berry", "sugar_cane", "scaffolding", "barrier", "rail", "bush", "azalea", "petals", "propagule", "frogspawn", "egg"};

    /** A whole block other things can hold on to. */
    static boolean full(String d) {
        String n = id(d);
        if (n.equals("air") || n.equals("light")) return false;
        if (n.equals("sea_lantern") || n.equals("jack_o_lantern") || n.equals("grass_block") || n.equals("nether_wart_block") || n.equals("snow_block") || n.equals("muddy_mangrove_roots")) return true;
        for (String s : SOFT) if (n.contains(s)) return false;
        return true;
    }

    private static final int[][] DIRS = {{0, -1}, {1, 0}, {0, 1}, {-1, 0}};
    private static final String[] NAMES = {"north", "east", "south", "west"};

    private static int dir(String f) {
        for (int i = 0; i < 4; i++) if (NAMES[i].equals(f)) return i;
        return 0;
    }

    /**
     * What the game does when a player places these by hand and doesn't do when a plugin places them: fences, walls, bars
     * and panes reach out to their neighbours, stairs turn the corner.
     */
    static void join(Map<Long, String> b) {
        List<Map.Entry<Long, String>> out = new ArrayList<>();
        for (Map.Entry<Long, String> e : b.entrySet()) {
            String d = e.getValue(), n = id(d);
            boolean stairs = n.endsWith("_stairs"), fence = n.endsWith("_fence"), wall = n.endsWith("_wall"), pane = n.endsWith("_pane") || n.equals("iron_bars");
            if (!stairs && !fence && !wall && !pane) continue;
            long k = e.getKey();
            int x = TowerBuild.kx(k), y = TowerBuild.ky(k), z = TowerBuild.kz(k);
            Map<String, String> p = props(d);
            if (stairs) {
                p.put("shape", shape(b, x, y, z, p.getOrDefault("facing", "north"), p.getOrDefault("half", "bottom")));
                out.add(Map.entry(k, make(n, p)));
                continue;
            }
            boolean[] c = new boolean[4];
            for (int i = 0; i < 4; i++) {
                String o = at(b, x + DIRS[i][0], y, z + DIRS[i][1]), on = id(o);
                boolean f = full(o);
                boolean sturdyStair = on.endsWith("_stairs") && dir(props(o).getOrDefault("facing", "north")) == (i + 2) % 4;
                if (fence) c[i] = f || sturdyStair || on.endsWith("_fence") && on.equals("nether_brick_fence") == n.equals("nether_brick_fence");
                else c[i] = f || sturdyStair || on.endsWith("_wall") || on.endsWith("_pane") || on.equals("iron_bars");
            }
            if (!wall) for (int i = 0; i < 4; i++) p.put(NAMES[i], String.valueOf(c[i]));
            else {
                String above = at(b, x, y + 1, z);
                boolean covered = full(above) || id(above).endsWith("_wall");
                for (int i = 0; i < 4; i++) p.put(NAMES[i], !c[i] ? "none" : covered ? "tall" : "low");
                boolean straight = c[0] && c[2] && !c[1] && !c[3] || c[1] && c[3] && !c[0] && !c[2];
                boolean onTop = !above.equals("air") && !id(above).equals("light") && !id(above).endsWith("_wall");
                p.put("up", String.valueOf(!straight || onTop));
            }
            out.add(Map.entry(k, make(n, p)));
        }
        for (Map.Entry<Long, String> e : out) b.put(e.getKey(), e.getValue());
    }

    private static String at(Map<Long, String> b, int x, int y, int z) {
        return b.getOrDefault(TowerBuild.key(x, y, z), "air");
    }

    /** The shape of a stair among its neighbours (the game's own rule). */
    private static String shape(Map<Long, String> b, int x, int y, int z, String facing, String half) {
        int f = dir(facing);
        String s1 = at(b, x + DIRS[f][0], y, z + DIRS[f][1]);
        int d1 = stairDir(s1, half);
        if (d1 >= 0 && d1 % 2 != f % 2 && canTurn(b, x, y, z, facing, half, (d1 + 2) % 4)) return d1 == (f + 3) % 4 ? "outer_left" : "outer_right";
        String s2 = at(b, x - DIRS[f][0], y, z - DIRS[f][1]);
        int d2 = stairDir(s2, half);
        if (d2 >= 0 && d2 % 2 != f % 2 && canTurn(b, x, y, z, facing, half, d2)) return d2 == (f + 3) % 4 ? "inner_left" : "inner_right";
        return "straight";
    }

    private static int stairDir(String d, String half) {
        if (!id(d).endsWith("_stairs")) return -1;
        Map<String, String> p = props(d);
        return p.getOrDefault("half", "bottom").equals(half) ? dir(p.getOrDefault("facing", "north")) : -1;
    }

    private static boolean canTurn(Map<Long, String> b, int x, int y, int z, String facing, String half, int side) {
        String o = at(b, x + DIRS[side][0], y, z + DIRS[side][1]);
        return stairDir(o, half) != dir(facing);
    }
}
