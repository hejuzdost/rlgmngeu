package eu.theredline.core;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

/**
 * How Party Games look: the stadium with its stands round a lagoon, and the scenery round every arena (an island of its
 * own with trees, houses, sweets...). Only draws: blocks go into a canvas, models into {@link #props}, so tools/pg-check
 * renders exactly what gets built. Scenery never covers what a game has built itself, except the cells of {@link #over}
 * (floors whose material doesn't matter to the game).
 */
final class PartyArt {
    private static final int Y = PartyGames.Y;
    /** The arenas' space: x/z -21..21, this many blocks below and above the floor. */
    static final int HALF = 21, DOWN = 12, UP = 31;

    /** A model standing at x, y (its foot), z; {@code yaw} is where its back looks (as item displays go). */
    record Prop(String model, double x, double y, double z, float yaw, float scale) {}

    final PkCanvas c;
    final HubArt a;
    final List<Prop> props = new ArrayList<>();
    /** Floor cells of the game that get another block. */
    final Map<Long, String> over = new HashMap<>();
    private final Random r;

    private PartyArt(PkCanvas c) {
        this.c = c;
        this.a = new HubArt(c);
        this.r = c.r;
    }

    // ---------------------------------------------------------------- small brushes

    private void s(int x, int y, int z, String b) { c.set(x, y, z, b); }

    static long cell(int x, int y, int z) { return (long) (x + 64) << 32 | (long) y << 16 | (z + 64); }

    /** Another block for the game's own floor. */
    private void f(int x, int z, String b) { over.put(cell(x, Y, z), b); }

    /** A model with its front looking to {@code face} (0 south, 90 west, 180 north, -90 east). */
    private void p(String model, double x, double y, double z, double face, double scale) {
        props.add(new Prop(model, x + 0.5, y, z + 0.5, (float) (face + 180), (float) scale));
    }

    /** ... with its front to the middle of the arena. */
    private void in(String model, double x, double y, double z, double scale) {
        p(model, x, y, z, Math.toDegrees(Math.atan2(x, -z)), scale);
    }

    private interface At { void at(int x, int z, int i); }

    /** The four corners at this distance. */
    private void corners(int d, At w) {
        w.at(-d, -d, 0);
        w.at(d, -d, 1);
        w.at(d, d, 2);
        w.at(-d, d, 3);
    }

    /** The middles of the four sides at this distance. */
    private void sides(int d, At w) {
        w.at(0, -d, 0);
        w.at(d, 0, 1);
        w.at(0, d, 2);
        w.at(-d, 0, 3);
    }

    /** {@code n} places round a square of this half size. */
    private void round(int half, int n, double shift, At w) {
        for (int i = 0; i < n; i++) {
            double t = (i + shift) / n * 4 % 4, k = (t % 1) * 2 - 1;
            int side = (int) t, q = (int) Math.round(k * half);
            w.at(side == 0 ? q : side == 1 ? half : side == 2 ? -q : -half, side == 0 ? -half : side == 1 ? q : side == 2 ? half : -q, i);
        }
    }

    private static final String[] RAINBOW = {"red", "orange", "yellow", "lime", "light_blue", "purple", "magenta", "pink"};

    /** What the ground of an island is made of. */
    private record Ground(String[] top, String[] soil, String[] rock) {}

    private static final Ground GRASS = new Ground(new String[]{"grass_block"}, new String[]{"dirt", "coarse_dirt"}, new String[]{"stone", "andesite", "stone", "cobblestone"}),
            SNOW = new Ground(new String[]{"snow_block"}, new String[]{"snow_block", "packed_ice"}, new String[]{"packed_ice", "blue_ice", "packed_ice", "snow_block"}),
            SAND = new Ground(new String[]{"sand"}, new String[]{"sandstone"}, new String[]{"sandstone", "smooth_sandstone", "terracotta", "sandstone"}),
            NETHER = new Ground(new String[]{"netherrack", "crimson_nylium", "netherrack"}, new String[]{"netherrack"}, new String[]{"netherrack", "blackstone", "basalt", "magma_block"}),
            BASALT = new Ground(new String[]{"blackstone", "basalt", "blackstone", "magma_block"}, new String[]{"blackstone"}, new String[]{"blackstone", "basalt", "smooth_basalt", "magma_block"}),
            STONE = new Ground(new String[]{"stone", "andesite", "gravel", "cobblestone"}, new String[]{"stone"}, new String[]{"stone", "deepslate", "andesite", "tuff"}),
            RUIN = new Ground(new String[]{"grass_block", "moss_block", "mossy_cobblestone"}, new String[]{"dirt"}, new String[]{"stone", "mossy_cobblestone", "cobblestone", "stone_bricks"}),
            FOREST = new Ground(new String[]{"podzol", "grass_block", "moss_block"}, new String[]{"dirt", "rooted_dirt"}, new String[]{"stone", "tuff", "stone", "dirt"}),
            SOUL = new Ground(new String[]{"soul_soil", "soul_sand", "coarse_dirt"}, new String[]{"soul_soil"}, new String[]{"deepslate", "blackstone", "tuff", "deepslate"}),
            CANDY = new Ground(new String[]{"pink_concrete", "white_concrete", "pink_concrete"}, new String[]{"brown_terracotta"}, new String[]{"brown_terracotta", "white_terracotta", "pink_terracotta", "brown_terracotta"}),
            CRYSTAL = new Ground(new String[]{"calcite", "amethyst_block", "calcite"}, new String[]{"calcite"}, new String[]{"smooth_basalt", "amethyst_block", "calcite", "smooth_basalt"}),
            TECH = new Ground(new String[]{"gray_concrete"}, new String[]{"iron_block"}, new String[]{"gray_concrete", "light_gray_concrete", "cyan_terracotta", "black_concrete"}),
            WHITE = new Ground(new String[]{"smooth_quartz"}, new String[]{"white_concrete"}, new String[]{"calcite", "quartz_block", "white_terracotta", "calcite"}),
            WOOD = new Ground(new String[]{"spruce_planks"}, new String[]{"dark_oak_planks"}, new String[]{"stone_bricks", "stone", "cobblestone", "andesite"});

    /**
     * The island an arena of half size hx × hz stands on: a border {@code wide} blocks wide and rock hanging under it, under
     * the arena itself too when {@code under} (not where the floor goes and people fall through).
     */
    private void island(int hx, int hz, double wide, boolean under, double hills, Ground g) {
        long seed = r.nextLong();
        for (int x = -HALF; x <= HALF; x++) for (int z = -HALF; z <= HALF; z++) {
            double ox = Math.max(0, Math.abs(x) - hx), oz = Math.max(0, Math.abs(z) - hz), o = Math.hypot(ox, oz);
            double edge = wide + (PkCanvas.noise(x * 0.22, z * 0.22, seed) - 0.5) * 2.6;
            if (o > edge || o == 0 && !under) continue;
            double t = o == 0 ? 0 : o / edge, lump = PkCanvas.noise(x * 0.35, z * 0.35, seed + 7), in = Math.min(1, Math.min(hx - Math.abs(x), hz - Math.abs(z)) / 9.0);
            int deep = (int) Math.round(o == 0 ? 5 + in * 4 + lump * 4 : (1 - t) * 4 + 1 + lump * 3);
            int top = o > 1.5 && hills > 0 ? Y + (int) (PkCanvas.noise(x * 0.24, z * 0.24, seed + 3) * (hills + 1) * Math.min(1, (o - 1) / 2)) : Y;
            for (int y = Math.max(Y - DOWN, Y - deep); y <= top; y++) {
                if (o == 0 && y == Y) continue;
                s(x, y, z, y == top && o > 0 ? HubArt.patch(x, 0, z, 6, seed + 11, g.top) : y > top - 3 && o > 0 ? PkCanvas.pick(x, y, z, seed, g.soil) : HubArt.patch(x, y, z, 5, seed + 13, g.rock));
            }
            if (o > 0 && t > 0.6 && g == GRASS && c.chance(0.12)) for (int k = 1; k <= 1 + r.nextInt(3); k++) c.soft(x, Y - deep - k, z, "hanging_roots");
        }
    }

    /** The rock under a platform with open edges: always narrower than the platform, so who falls falls past it. */
    private void cone(double rad, int deep, boolean square, String... rock) {
        long seed = r.nextLong();
        for (int y = 1; y <= deep; y++) {
            double w = (rad - 1.6) * Math.pow(1 - y / (double) (deep + 1), 0.62);
            for (int x = -HALF; x <= HALF; x++) for (int z = -HALF; z <= HALF; z++) {
                double d = square ? Math.pow(Math.pow(Math.abs(x), 5) + Math.pow(Math.abs(z), 5), 0.2) : Math.hypot(x, z);
                if (d <= w + (PkCanvas.noise(x * 0.4, z * 0.4 + y, seed) - 0.6) * 1.8) s(x, Y - y, z, HubArt.patch(x, y, z, 4, seed, rock));
            }
        }
    }

    /** Four little islands lower down in the corners of an arena with open edges (landing there is out all the same). */
    private void islets(int d, int top, double rad, Ground g, At on) {
        corners(d, (x, z, i) -> {
            c.island(x, top, z, rad, 6, g.top[0], g.soil[0], g.rock);
            on.at(x, z, i);
        });
    }

    /** Grass and flowers on whatever grass there is. */
    private void meadow(double grass, double flowers) {
        for (int x = -HALF; x <= HALF; x++) for (int z = -HALF; z <= HALF; z++) for (int y = Y; y <= Y + 3; y++)
            if ("grass_block".equals(c.get(x, y, z)) || "moss_block".equals(c.get(x, y, z))) { c.dress(x, y, z, grass, flowers); break; }
    }

    /** The first free block over the ground. */
    private int up(int x, int z) {
        int g = c.ground(x, z);
        return g < c.y0 ? Y + 1 : g + 1;
    }

    private void box(int x1, int y1, int z1, int x2, int y2, int z2, String b) { c.fill(x1, y1, z1, x2, y2, z2, b); }

    /** A small tree with a round crown: the big ones would stand in the spectators' view. */
    private void tree(int x, int y, int z, String log, String leaves) {
        int h = 3 + r.nextInt(2);
        for (int k = 0; k < h; k++) s(x, y + k, z, log + "[axis=y]");
        c.blob(x + 0.5, y + h + 0.6, z + 0.5, 2.5, 1.9, 2.5, 0.3, leaves + "[persistent=true]");
        c.blob(x + 0.5 + r.nextInt(3) - 1, y + h + 1.8, z + 0.5 + r.nextInt(3) - 1, 1.7, 1.3, 1.7, 0.3, leaves + "[persistent=true]");
    }

    /** A palm: a leaning trunk and drooping leaves. */
    private void palm(int x, int y, int z, int h) {
        int lx = x > 0 ? -1 : 1;
        for (int k = 0; k < h; k++) s(x + (k > h / 2 ? lx : 0), y + k, z, "stripped_jungle_log[axis=y]");
        int tx = x + lx, ty = y + h;
        String l = "jungle_leaves[persistent=true]";
        s(tx, ty, z, l);
        for (int[] d : new int[][]{{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
            for (int k = 1; k <= 3; k++) c.soft(tx + d[0] * k, ty - (k == 3 ? 1 : 0), z + d[1] * k, l);
            c.soft(tx + d[0] + d[1], ty, z + d[1] + d[0], l);
        }
    }

    /** A little round tent with a striped roof. */
    private void tent(int cx, int y, int cz, String one, String two) {
        for (int k = 0; k < 6; k++) {
            double rad = k < 2 ? 2.4 : 3.4 - (k - 2) * 0.95;
            for (int x = -4; x <= 4; x++) for (int z = -4; z <= 4; z++) {
                double d = Math.hypot(x, z);
                if (d > rad || k < 2 && d < 1.6) continue;
                s(cx + x, y + k, cz + z, Math.floorMod((int) Math.floor(Math.atan2(z, x) / Math.PI * 4 + 0.5), 2) == 0 ? one : two);
            }
        }
        s(cx, y + 6, cz, "gold_block");
    }

    /** A lamp post of blocks. */
    private void lamp(int x, int y, int z, String post, String light) {
        s(x, y, z, post);
        s(x, y + 1, z, post);
        s(x, y + 2, z, post);
        s(x, y + 3, z, light);
    }

    // ---------------------------------------------------------------- the stadium

    /** The stands: how far something is from the middle, in a square with round corners. */
    static double far(double x, double z) {
        double p = x * x, q = z * z;
        return Math.pow(p * p + q * q, 0.25);
    }

    static final int RAIL = 26, WALK = 27, SEATS = 31, WALL = 37, EDGE = 39, FLOOR = Y + 6;
    private static final String[] SEAT = {"mangrove", "acacia", "bamboo", "prismarine", "warped", "purpur", "crimson", "cherry"};

    private static int sector(int x, int z) {
        return (int) Math.floor((Math.atan2(z, x) / Math.PI / 2 + 1) * 8 + 0.5) % 8;
    }

    /** How far the angle is from the middle of a sector's border, in blocks at this distance. */
    private static double aisle(int x, int z) {
        double t = (Math.atan2(z, x) / Math.PI / 2 + 1) * 8 % 1;
        return Math.abs(t - 0.5) * Math.PI / 4 * Math.hypot(x, z);
    }

    private static String out(int x, int z) {
        return Math.abs(x) >= Math.abs(z) ? x > 0 ? "east" : "west" : z > 0 ? "south" : "north";
    }

    /** The models of the stadium (they never change, so the whole of it is drawn only once). */
    private static List<Prop> stadiumModels;

    static synchronized List<Prop> stadiumModels() {
        if (stadiumModels == null) stadiumModels = List.copyOf(stadium().props);
        return stadiumModels;
    }

    static PartyArt stadium() {
        PartyArt t = new PartyArt(new PkCanvas(-52, Y - 30, -52, 52, Y + 48, 52, 2026));
        t.crater();
        t.stands();
        t.awning();
        t.sign();
        t.towers();
        t.stadiumProps();
        t.a.finish();
        return t;
    }

    /** The floating island: cliffs round a lagoon far below the arenas. */
    private void crater() {
        int water = Y - 14;
        String[] band = {"calcite", "calcite", "white_terracotta", "smooth_sandstone", "calcite", "white_terracotta", "white_terracotta", "calcite", "pink_terracotta", "calcite"};
        for (int x = -50; x <= 50; x++) for (int z = -50; z <= 50; z++) {
            double d = far(x, z), n = PkCanvas.fbm(x * 0.12, z * 0.12, 5, 2) - 0.5, m = PkCanvas.noise(x * 0.4, z * 0.4, 9) - 0.5;
            for (int y = Y - 30; y < FLOOR; y++) {
                double down = (FLOOR - 1 - y) / 35.0;
                double outer = 45 + n * 6 - 32 * Math.pow(down, 1.7) + m * 1.6;
                // the inside goes straight down as far as the arenas reach, then runs out into a beach
                double inner = y >= Y - DOWN ? 25.6 + (PkCanvas.noise(x * 0.16, z * 0.16, 12) > 0.6 ? 0.9 : 0) : 25.6 - (Y - DOWN - y) * 2.4 + n * 5;
                if (y <= water - 3) inner = 0;
                if (d > outer || d < inner) {
                    if (d < inner && d <= outer && y <= water && y > water - 3) s(x, y, z, "water");
                    continue;
                }
                // only the skin of the rock: nobody ever digs here
                if (d > inner + 3 && d < outer - 3 && y < FLOOR - 3 && !(y <= water && d < 26)) continue;
                String b = y == FLOOR - 1 ? "grass_block" : y > FLOOR - 4 && d > 33 ? "dirt" : band[Math.floorMod((int) Math.floor(y * 0.7 + n * 2), band.length)];
                if (y <= water + 1 && d < 25) b = y <= water - 3 && PkCanvas.hash(x, z, 4) < 0.035 ? "sea_lantern" : "sand";
                s(x, y, z, b);
            }
        }
        // moss and blossom over the edge, eight waterfalls, green on the beach
        for (int x = -28; x <= 28; x++) for (int z = -28; z <= 28; z++) {
            double d = far(x, z);
            if (d < 25.2 || d > 26.4 || !c.empty(x, FLOOR - 2, z) && d < 25.6) continue;
            double v = PkCanvas.noise(x * 0.5, z * 0.5, 31);
            if (v > 0.55) for (int k = 0; k < 1 + v * 5; k++) if (c.empty(x, FLOOR - 2 - k, z) || d > 25.6) s(x, FLOOR - 2 - k, z, v > 0.75 ? "cherry_leaves[persistent=true]" : "flowering_azalea_leaves[persistent=true]");
        }
        for (int i = 0; i < 8; i++) {
            double an = Math.PI * 2 * (i + 0.5) / 8, k = 25.1 / far(Math.cos(an), Math.sin(an));
            int x = (int) Math.round(Math.cos(an) * k), z = (int) Math.round(Math.sin(an) * k);
            for (int w = 0; w < 2; w++) c.waterfall(Math.abs(x) > Math.abs(z) ? x : x + w, FLOOR - 2, Math.abs(x) > Math.abs(z) ? z + w : z, water);
        }
        for (int x = -20; x <= 20; x++) for (int z = -20; z <= 20; z++)
            if ("water".equals(c.get(x, water, z)) && PkCanvas.noise(x * 0.3, z * 0.3, 77) > 0.72 && c.chance(0.4)) s(x, water + 1, z, "lily_pad");
        // a sandy islet with palms in the middle of the water
        c.island(0, water + 1, 0, 6, 5, "sand", "sand", new String[]{"sandstone", "sand"});
        palm(-2, water + 2, 1, 5);
        palm(3, water + 2, -1, 4);
        // grass outside the wall
        for (int x = -50; x <= 50; x++) for (int z = -50; z <= 50; z++) if (far(x, z) > EDGE + 0.5 && "grass_block".equals(c.get(x, FLOOR - 1, z))) c.dress(x, FLOOR - 1, z, 0.3, 0.12);
    }

    /** The rail, the walk round and three rows of seats, a colour for every eighth, with steps between them. */
    private void stands() {
        for (int x = -45; x <= 45; x++) for (int z = -45; z <= 45; z++) {
            double d = far(x, z);
            if (d < RAIL - 0.5 || d >= EDGE) continue;
            int e = sector(x, z);
            boolean steps = aisle(x, z) < 1.5;
            if (d < WALK - 0.5) {
                boolean light = Math.floorMod(x + z, 5) == 0;
                s(x, FLOOR - 1, z, light ? "sea_lantern" : RAINBOW[e] + "_concrete");
                s(x, FLOOR, z, "white_concrete");
                s(x, FLOOR + 1, z, "white_stained_glass");
                continue;
            }
            if (d < SEATS - 0.5) {
                // fine rays of colour in a white floor
                double ray = (Math.atan2(z, x) / Math.PI / 2 + 1) * 64 % 1;
                s(x, FLOOR, z, d < WALK + 0.4 || d > SEATS - 1.4 ? "smooth_quartz" : steps ? "yellow_concrete" : ray < 0.3 ? RAINBOW[e] + "_concrete" : ((x + z) & 1) == 0 ? "white_concrete" : "smooth_quartz");
                if (steps && d >= SEATS - 1.5) s(x, FLOOR + 1, z, "smooth_quartz_slab[type=bottom]");
                if (Math.floorMod(x, 6) == 0 && Math.floorMod(z, 6) == 0) s(x, FLOOR + 4, z, "light[level=15]");
                continue;
            }
            if (d < WALL - 0.5) {
                double k = d - (SEATS - 0.5);
                int row = Math.min(2, (int) (k / 2)), top = FLOOR + 1 + row;
                boolean back = k % 2 >= 1;
                box(x, FLOOR, z, x, top - 1, z, "white_concrete");
                s(x, top, z, steps ? "yellow_concrete" : back ? "white_concrete" : "smooth_quartz");
                if (row == 1 && Math.floorMod(x, 5) == 0 && Math.floorMod(z, 5) == 0) s(x, top + 5, z, "light[level=15]");
                if (back) s(x, top + 1, z, steps ? row < 2 ? "smooth_quartz_slab[type=bottom]" : "air" : SEAT[e] + "_stairs[facing=" + out(x, z) + "]");
                continue;
            }
            // the wall: white pillars, coloured windows, a band of light
            double part = (Math.atan2(z, x) / Math.PI / 2 + 1) * 48 % 1;
            boolean pillar = part < 0.2 || part > 0.92;
            for (int y = FLOOR; y <= FLOOR + 11; y++) {
                int h = y - FLOOR;
                boolean inside = d < WALL + 0.5;
                s(x, y, z, h > 9 ? "smooth_quartz" : pillar ? "quartz_pillar" : h <= 4 ? "white_concrete" : h == 5 ? RAINBOW[e] + "_concrete" : h == 9 ? "sea_lantern" : inside ? RAINBOW[e] + "_stained_glass" : "white_stained_glass");
            }
        }
    }

    /** A striped awning over the seats, rising to the middle, with a scalloped edge and lamps under it. */
    private void awning() {
        for (int x = -46; x <= 46; x++) for (int z = -46; z <= 46; z++) {
            double d = far(x, z);
            if (d < 32.5 || d > EDGE + 1.2) continue;
            int stripe = (int) Math.floor((Math.atan2(z, x) / Math.PI / 2 + 1) * 48), y = FLOOR + 12 + (int) Math.round((EDGE + 1.2 - d) * 0.42);
            String cloth = stripe % 2 == 0 ? "white_wool" : RAINBOW[sector(x, z)] + "_wool";
            s(x, y, z, cloth);
            if (d < 33.6) {
                s(x, y - 1, z, cloth);
                if (stripe % 2 == 1) s(x, y - 2, z, cloth);
            } else if (d > 35 && d < 36.1 && Math.floorMod(x * 3 + z, 7) == 0) s(x, y - 1, z, "pearlescent_froglight");
        }
        // thin poles hold it up in front
        for (int i = 0; i < 16; i++) {
            double an = Math.PI * 2 * (i + 0.5) / 16 + 0.12, k = 33 / far(Math.cos(an), Math.sin(an));
            int x = (int) Math.round(Math.cos(an) * k), z = (int) Math.round(Math.sin(an) * k);
            int top = c.top(x, z);
            for (int y = FLOOR + 1; y < top; y++) if (c.empty(x, y, z)) s(x, y, z, "quartz_pillar");
        }
    }

    private static final Map<Character, String[]> FONT = Map.of(
            'P', new String[]{"####.", "#...#", "#...#", "####.", "#....", "#....", "#...."},
            'A', new String[]{".###.", "#...#", "#...#", "#####", "#...#", "#...#", "#...#"},
            'R', new String[]{"####.", "#...#", "#...#", "####.", "#.#..", "#..#.", "#...#"},
            'T', new String[]{"#####", "..#..", "..#..", "..#..", "..#..", "..#..", "..#.."},
            'Y', new String[]{"#...#", "#...#", ".#.#.", "..#..", "..#..", "..#..", "..#.."},
            'G', new String[]{".####", "#....", "#....", "#..##", "#...#", "#...#", ".####"},
            'M', new String[]{"#...#", "##.##", "#.#.#", "#.#.#", "#...#", "#...#", "#...#"},
            'E', new String[]{"#####", "#....", "#....", "####.", "#....", "#....", "#####"},
            'S', new String[]{".####", "#....", "#....", ".###.", "....#", "....#", "####."});

    /** PARTY GAMES over the north stand, every letter in its colour, on a frame of light. */
    private void sign() {
        int z = -42, y = FLOOR + 17;
        box(-18, FLOOR, z - 2, -17, y + 18, z - 1, "quartz_pillar");
        box(17, FLOOR, z - 2, 18, y + 18, z - 1, "quartz_pillar");
        for (int h : new int[]{y - 2, y + 8, y + 18}) {
            box(-18, h, z - 2, 18, h, z - 1, "smooth_quartz");
            for (int x = -18; x <= 18; x++) s(x, h, z, Math.floorMod(x, 3) == 0 ? "sea_lantern" : "pink_concrete");
        }
        String[] rows = {"PARTY", "GAMES"};
        for (int row = 0; row < 2; row++) for (int i = 0; i < 5; i++) {
            String[] g = FONT.get(rows[row].charAt(i));
            String col = RAINBOW[(i + row * 3) % 8];
            for (int q = 0; q < 7; q++) for (int k = 0; k < 5; k++) if (g[q].charAt(k) == '#') {
                int x = -14 + i * 6 + k, yy = y + (1 - row) * 10 + 6 - q;
                s(x, yy, z, col + "_concrete");
                s(x, yy, z - 1, "white_concrete");
            }
        }
    }

    /** Four round towers with pointed roofs in the corners. */
    private void towers() {
        corners(33, (cx, cz, i) -> {
            String col = RAINBOW[i * 2];
            for (int y = FLOOR - 1; y <= FLOOR + 21; y++) for (int x = -4; x <= 4; x++) for (int z = -4; z <= 4; z++) {
                double d = Math.hypot(x, z);
                if (d > 3.6) continue;
                int h = y - FLOOR;
                boolean skin = d > 2.6;
                if (!skin) { if (h == 21) s(cx + x, y, cz + z, "smooth_quartz"); continue; }
                boolean slit = h > 13 && h < 19 && (x == 0 || z == 0);
                s(cx + x, y, cz + z, slit ? h == 14 ? "sea_lantern" : col + "_stained_glass" : h == 12 || h == 20 ? col + "_concrete" : Math.abs(x) == Math.abs(z) || x == 0 || z == 0 ? "quartz_pillar" : "white_concrete");
            }
            a.spire(cx, FLOOR + 22, cz, 4.4, 9, new String[]{"mangrove", "bamboo", "prismarine", "crimson"}[i], new String[]{"mangrove_planks", "bamboo_planks", "prismarine", "crimson_planks"}[i], "gold_block");
        });
    }

    private void stadiumProps() {
        // along the walk, one thing in every eighth and lamps between them
        String[] stall = {"party_popcorn", "party_cake", "party_speaker", "party_icecream", "spy_vending", "party_podium", "party_cannon", "decor_planter"};
        double[] size = {2, 1.5, 1.7, 1.7, 1.5, 1.2, 1.7, 1.6};
        for (int i = 0; i < 8; i++) {
            double an = Math.PI * 2 * i / 8, k = 29.8 / far(Math.cos(an), Math.sin(an));
            in(stall[i], Math.cos(an) * k, FLOOR + 1, Math.sin(an) * k, size[i]);
            for (int q = -1; q <= 1; q += 2) {
                double an2 = an + q * 0.21, k2 = 30 / far(Math.cos(an2), Math.sin(an2));
                in(q < 0 ? "party_balloons_" + i % 3 : i % 2 == 0 ? "decor_lamp" : "party_lollipop_" + i % 3, Math.cos(an2) * k2, FLOOR + 1, Math.sin(an2) * k2, q < 0 ? 1.7 : 1.6);
            }
        }
        // the lagoon, and what floats over it all
        for (int i = 0; i < 7; i++) {
            double an = i * 0.95 + 0.3, d = 9 + i * 1.5;
            p("party_duck", Math.cos(an) * d, Y - 13.15, Math.sin(an) * d, i * 77, 1.8 + i % 3 * 0.8);
        }
        double[][] air = {{47, 26, -26}, {-49, 31, -8}, {30, 34, 46}, {-32, 28, 45}};
        for (double[] q : air) p("party_airballoon", q[0], FLOOR + q[1], q[2], q[0] * 3, 9);
        for (int i = 0; i < 6; i++) p("party_cloud", Math.cos(i * 1.05 + 0.5) * 48, FLOOR + 24 + i % 3 * 6, Math.sin(i * 1.05 + 0.5) * 48, i * 60, 6 + i % 2 * 2);
        corners(33, (x, z, i) -> p("party_balloons_" + i % 3, x, FLOOR + 33.6, z, i * 90, 3.4));
    }

    // ---------------------------------------------------------------- the arenas

    /** The scenery of one microgame; a little different every time. */
    static PartyArt arena(PartyGames.Micro m, long seed) {
        PartyArt t = new PartyArt(new PkCanvas(-HALF, Y - DOWN, -HALF, HALF, Y + UP, HALF, seed));
        t.scene(m);
        t.a.finish();
        return t;
    }

    private void scene(PartyGames.Micro m) {
        switch (m) {
            case SPLEEF -> {
                islets(17, Y - 5, 4.4, SNOW, (x, z, i) -> {
                    c.spruce(x + (x > 0 ? 1 : -1), Y - 4, z, 4);
                    in(i % 2 == 0 ? "party_penguin" : "xmas_snowman", x - Integer.signum(x), Y - 4, z - Integer.signum(z), 1.7);
                });
                sides(18, (x, z, i) -> c.island(x, Y - 6, z, 2.4, 5, "snow_block", "packed_ice", SNOW.rock));
            }
            case SUMO -> {
                islets(14, Y - 5, 5, SNOW, (x, z, i) -> {
                    in("party_penguin", x, Y - 3.5, z, 2.4);
                    in("party_penguin", x + (i % 2 == 0 ? 2.4 : -2.4), Y - 4, z + 1, 1.4);
                });
                sides(17, (x, z, i) -> {
                    c.island(x, Y - 6, z, 3.4, 6, "snow_block", "packed_ice", SNOW.rock);
                    c.spruce(x, Y - 5, z, 5);
                });
            }
            case TNT -> {
                for (int x = -11; x <= 11; x++) for (int z = -11; z <= 11; z++) f(x, z, Math.max(Math.abs(x), Math.abs(z)) == 11 ? Math.floorMod(x + z, 4) < 2 ? "yellow_concrete" : "black_concrete" : Math.abs(x) % 6 < 2 && Math.abs(z) % 6 < 2 && x * z != 0 ? "polished_deepslate" : HubArt.patch(x, 0, z, 5, 3, "smooth_stone", "stone", "smooth_stone"));
                island(12, 12, 5, true, 0, STONE);
                corners(15, (x, z, i) -> {
                    box(x - 1, Y + 1, z - 1, x + 1, Y + 2, z + 1, "tnt");
                    s(x, Y + 3, z, "tnt");
                    in("rf_tires", x * 0.82, Y + 1, z * 1.02, 1.3);
                });
                sides(15, (x, z, i) -> in(i % 2 == 0 ? "party_mole_bomb" : "pl_crate", x, i % 2 == 0 ? Y + 1 : Y + 1.6, z, i % 2 == 0 ? 2.6 : 1.4));
                round(15, 8, 0.25, (x, z, i) -> in("rf_trap", x, Y + 1, z, 1.2));
            }
            case ANIMALS -> {
                island(12, 12, 5.5, true, 0.8, GRASS);
                barn(0, -16);
                corners(16, (x, z, i) -> { if (i < 2) tree(x, up(x, z), z, "oak_log", "oak_leaves"); });
                in("spy_scarecrow", 15, Y + 1, 5, 1.4);
                in("spy_scarecrow", -15, Y + 1, 9, 1.4);
                in("spy_sacks", 6, Y + 1, 15, 1.2);
                in("spy_cart", -7, Y + 1, 15, 1.2);
                in("spy_apples", 2, Y + 1, 15, 1.1);
                for (int[] q : new int[][]{{14, -4}, {15, -5}, {-15, -5}, {-14, 14}}) s(q[0], up(q[0], q[1]), q[1], "hay_block");
                meadow(0.35, 0.12);
            }
            case HILL -> {
                for (int x = -11; x <= 11; x++) for (int z = -11; z <= 11; z++) if (Math.abs(x) <= 1 || Math.abs(z) <= 1) f(x, z, HubArt.patch(x, 0, z, 3, 8, "stone_bricks", "cobblestone", "mossy_stone_bricks"));
                island(12, 12, 5, true, 0.6, RUIN);
                corners(14, (x, z, i) -> {
                    c.tower(x, z, 2.3, Y + 1, Y + 4, 4, new String[]{"stone_bricks", "mossy_stone_bricks", "stone_bricks", "cracked_stone_bricks"}, "stone_bricks");
                    for (int[] q : new int[][]{{2, 0}, {-2, 0}, {0, 2}, {0, -2}}) s(x + q[0], Y + 5, z + q[1], "stone_bricks");
                    in("party_balloons_" + i % 3, x, Y + 5, z, 1.6);
                });
                sides(14, (x, z, i) -> in("golden_crown", x, Y + 1 - 0.9 * 2.6, z, 2.6));
                p("royal_crown", 0, Y + 6.2, 0, 0, 2.4);
                meadow(0.3, 0.1);
            }
            case DIAMONDS -> {
                for (int x = -11; x <= 11; x++) for (int z = -11; z <= 11; z++) f(x, z, HubArt.patch(x, 0, z, 6, 21, "calcite", "smooth_quartz", "quartz_bricks", "light_blue_concrete"));
                island(12, 12, 5, true, 1.2, CRYSTAL);
                round(15, 14, 0.4, (x, z, i) -> {
                    int h = 2 + r.nextInt(4), y = up(x, z);
                    for (int k = 0; k < h; k++) for (int[] q : k < h / 2 ? new int[][]{{0, 0}, {1, 0}, {0, 1}} : new int[][]{{0, 0}}) s(x + q[0], y + k, z + q[1], i % 3 == 0 ? "light_blue_stained_glass" : i % 3 == 1 ? "amethyst_block" : "purple_stained_glass");
                    s(x, y + h, z, "amethyst_cluster[facing=up]");
                });
                corners(15, (x, z, i) -> in("tw_crystal_" + i, x, Y + 1.5, z, 3.4));
                sides(14, (x, z, i) -> in("tw_chest_legendary", x, Y + 1.2, z, 1.6));
            }
            case RACE -> raceTrack();
            case ARCHERY -> {
                for (int x = -10; x <= 10; x++) for (int z = -10; z <= 10; z++) f(x, z, Math.hypot(x, z) < 4.4 ? "stripped_spruce_wood" : HubArt.patch(x, 0, z, 5, 2, "grass_block", "moss_block", "grass_block"));
                island(12, 12, 5.5, true, 0.8, GRASS);
                // the white walls get a wooden front and battlements outside
                for (int q = -12; q <= 12; q++) for (int b : new int[]{-13, 13}) {
                    for (int y = Y + 1; y <= Y + 7; y++) {
                        String w = Math.abs(q) % 4 == 0 ? "dark_oak_log" : y == Y + 1 || y == Y + 7 ? "stone_bricks" : "spruce_planks";
                        s(q, y, b, w);
                        s(b, y, q, w);
                    }
                    if (Math.floorMod(q, 2) == 0) { s(q, Y + 8, b, "stone_bricks"); s(b, Y + 8, q, "stone_bricks"); }
                }
                corners(16, (x, z, i) -> tree(x, up(x, z), z, "oak_log", "oak_leaves"));
                sides(16, (x, z, i) -> {
                    p("party_target", x + (x == 0 ? 4 : 0), Y + 1, z + (z == 0 ? 4 : 0), new double[]{180, -90, 0, 90}[i], 2);
                    p("party_target", x + (x == 0 ? -4 : 0), Y + 1, z + (z == 0 ? -4 : 0), new double[]{180, -90, 0, 90}[i], 1.6);
                });
                meadow(0.35, 0.14);
            }
            case ANVILS -> {
                for (int x = -11; x <= 11; x++) for (int z = -11; z <= 11; z++) f(x, z, Math.floorMod(x, 6) == 0 || Math.floorMod(z, 6) == 0 ? "polished_deepslate" : HubArt.patch(x, 0, z, 4, 6, "deepslate_tiles", "deepslate_bricks", "cracked_deepslate_tiles"));
                island(12, 12, 5, true, 0, new Ground(new String[]{"cobbled_deepslate", "polished_deepslate", "deepslate_bricks"}, new String[]{"deepslate"}, BASALT.rock));
                sides(16, (x, z, i) -> forge(x, z));
                corners(15, (x, z, i) -> {
                    in(i % 2 == 0 ? "tw_crucible" : "tw_hammer", x, Y + 1, z, i % 2 == 0 ? 2.2 : 3);
                    in("tw_gear", x * 0.72, Y + 2.4, z * 1.02, 2);
                    s(x + Integer.signum(x), Y + 1, z, "anvil");
                });
            }
            case COLORS -> {
                island(12, 12, 4.4, false, 0, WHITE);
                rainbowBorder(13, 17);
                corners(15, (x, z, i) -> in("party_bucket_" + new String[]{"red", "blue", "yellow", "green"}[i], x, Y + 1, z, 2.6));
                sides(15, (x, z, i) -> in("party_disco", x, Y + 4 + i % 2, z, 2.6));
                round(15, 8, 0.25, (x, z, i) -> in(i % 2 == 0 ? "party_speaker" : "party_balloons_" + i / 2 % 3, x, Y + 1, z, 1.7));
            }
            case DECAY -> {
                for (int x = -11; x <= 11; x++) for (int z = -11; z <= 11; z++) {
                    f(x, z, HubArt.patch(x, 0, z, 5, 12, "smooth_sandstone", "sandstone", "cut_sandstone"));
                    over.put(cell(x, Y - 6, z), HubArt.patch(x, 0, z, 5, 14, "smooth_red_sandstone", "red_sandstone", "cut_red_sandstone"));
                }
                island(12, 12, 5, false, 1, SAND);
                corners(15, (x, z, i) -> { if (i % 2 == 0) palm(x, up(x, z), z, 6); else pillar(x, z, 6, "cut_sandstone", "chiseled_sandstone"); });
                round(15, 10, 0.3, (x, z, i) -> {
                    int y = up(x, z);
                    if (i % 3 == 0) { s(x, y, z, "cactus"); s(x, y + 1, z, "cactus"); if (i % 2 == 0) s(x, y + 2, z, "cactus"); }
                    else if (i % 3 == 1) s(x, y, z, "dead_bush");
                });
                sides(15, (x, z, i) -> in(i % 2 == 0 ? "tw_urn" : "tw_bones", x, up(x, z), z, 1.8));
            }
            case MINING -> {
                island(12, 12, 5.5, true, 0.8, STONE);
                headframe(15, -15);
                for (int k = -13; k <= 9; k++) s(k, up(k, 15), 15, "rail[shape=east_west]");
                in("spy_cart", 3, Y + 1.2, 15, 1.3);
                corners(15, (x, z, i) -> { if (i != 1) { c.boulder(x, Y + 1, z, 2, "stone", "coal_ore", "stone", i == 0 ? "gold_ore" : "diamond_ore"); } });
                in("pl_crate", -15, Y + 1.6, 4, 1.4);
                in("pl_mine", -15, Y + 1, 0, 1.4);
                in("rf_forklift", 15, Y + 1, 3, 1.6);
                in("spy_crates", -4, Y + 1, -15, 1.6);
                in("tw_rack", 3, Y + 1, -15, 1.7);
                round(14, 8, 0.6, (x, z, i) -> lamp(x, up(x, z), z, "oak_fence", "lantern"));
            }
            case SNOWBALLS -> {
                for (int x = -11; x <= 11; x++) for (int z = -11; z <= 11; z++) f(x, z, HubArt.patch(x, 0, z, 6, 2, "snow_block", "snow_block", "white_concrete", "snow_block"));
                island(12, 12, 5.5, true, 0.8, SNOW);
                igloo(-15, 0);
                corners(16, (x, z, i) -> c.spruce(x, up(x, z), z, 5 + i % 2));
                in("spy_sleigh", 15, Y + 1, 0, 1.5);
                in("spy_snowman", 6, Y + 1, -15, 1.4);
                in("xmas_snowman", -6, Y + 1, -15, 1.7);
                in("party_penguin", 5, Y + 1, 15, 1.7);
                in("party_penguin", 7.4, Y + 1, 15, 1.2);
                in("spy_xmastree", -5, Y + 1, 15, 1.8);
                in("xmas_present_red", -2.6, Y + 1, 15, 0.9);
                in("xmas_present_blue", -7.4, Y + 1, 14.6, 0.9);
            }
            case TOWER -> {
                island(9, 9, 7, true, 0.8, GRASS);
                corners(14, (x, z, i) -> tree(x, up(x, z), z, "cherry_log", "cherry_leaves"));
                sides(13, (x, z, i) -> in(new String[]{"party_mill", "decor_bench", "party_airballoon", "decor_picnic"}[i], x, i == 2 ? Y + 7 : Y + 1, z, new double[]{3, 1.6, 3, 1.5}[i]));
                p("party_sails", 0, Y + 5.5, -11.4, 0, 3);
                round(12, 8, 0.5, (x, z, i) -> in(i % 2 == 0 ? "spy_flowerbox" : "decor_lamp", x, Y + 1, z, 1.4));
                p("pl_trophy", 0, Y + 20, 0, 0, 2.6);
                meadow(0.35, 0.16);
            }
            case MAZE -> {
                for (int x = -9; x <= 9; x++) for (int z = -9; z <= 9; z++) f(x, z, ((x + z) & 1) == 0 ? "gravel" : "dirt_path");
                island(10, 10, 7, true, 0.4, GRASS);
                for (int q = -12; q <= 12; q++) for (int b : new int[]{-12, 12}) { s(q, Y, b, "polished_andesite"); s(b, Y, q, "polished_andesite"); }
                sides(14, (x, z, i) -> fountain(x, z));
                corners(14, (x, z, i) -> topiary(x, z, i));
                round(12, 8, 0.25, (x, z, i) -> in(i % 2 == 0 ? "decor_lamp" : "decor_bench", x, Y + 1, z, i % 2 == 0 ? 1.6 : 1.3));
                meadow(0.2, 0.2);
            }
            case INFECTION -> {
                for (int x = -11; x <= 11; x++) for (int z = -11; z <= 11; z++) f(x, z, HubArt.patch(x, 0, z, 5, 6, "soul_soil", "coarse_dirt", "podzol", "crimson_nylium"));
                island(12, 12, 5.5, true, 0.8, SOUL);
                corners(15, (x, z, i) -> tree(x, up(x, z), z, "dark_oak_log", i % 2 == 0 ? "mangrove_leaves" : "pale_oak_leaves"));
                round(15, 12, 0.35, (x, z, i) -> in(i % 4 == 3 ? "tw_candelabra" : "party_grave", x, up(x, z), z, 1.3 + i % 3 * 0.2));
                sides(15, (x, z, i) -> s(x, up(x, z), z, "soul_campfire"));
            }
            case LAVA -> {
                island(11, 11, 6, true, 2, BASALT);
                round(16, 14, 0.2, (x, z, i) -> {
                    int h = 3 + r.nextInt(6);
                    for (int k = 0; k < h; k++) s(x, Y + 1 + k, z, "polished_basalt[axis=y]");
                    if (i % 3 == 0) s(x, Y + 1 + h, z, "campfire");
                });
                corners(16, (x, z, i) -> c.boulder(x, Y + 2, z, 2.6, "blackstone", "magma_block", "basalt"));
                sides(14, (x, z, i) -> in("rf_meteor", x, up(x, z), z, 2));
            }
            case SWING -> {
                for (int x = -11; x <= 11; x++) for (int z = -11; z <= 11; z++) {
                    double d = Math.hypot(x, z);
                    if (d <= 11.4 && d > 1) f(x, z, d > 10.4 ? "red_concrete" : d > 9.6 ? "gold_block" : Math.floorMod((int) Math.floor(Math.atan2(z, x) / Math.PI * 8), 2) == 0 ? "white_concrete" : "yellow_concrete");
                }
                cone(11.4, 8, false, "white_concrete", "pink_terracotta", "calcite");
                islets(17, Y - 6, 4.4, CANDY, (x, z, i) -> tent(x, Y - 5, z, "white_wool", RAINBOW[i * 2] + "_wool"));
                sides(18, (x, z, i) -> p("decor_carousel_horse", x, Y + 1, z, i * 90 + 90, 2.4));
                p("party_disco", 0, Y + 9, 0, 0, 3);
            }
            case FIRE -> {
                island(12, 12, 5.5, true, 1.4, NETHER);
                corners(15, (x, z, i) -> {
                    int y = up(x, z);
                    for (int k = 0; k < 5; k++) box(x - (k < 2 ? 1 : 0), y + k, z - (k < 2 ? 1 : 0), x + (k < 2 ? 1 : 0), y + k, z + (k < 2 ? 1 : 0), k == 4 ? "magma_block" : "polished_blackstone_bricks");
                    s(x, y + 5, z, "campfire");
                });
                round(15, 8, 0.5, (x, z, i) -> { if (i % 2 == 0) c.boulder(x, Y + 1, z, 1.5, "blackstone", "magma_block"); else in("tw_bones", x, up(x, z), z, 1.6); });
                sides(15, (x, z, i) -> in("devil_horns", x, up(x, z) - 0.9 * 4, z, 4));
            }
            case THINICE -> {
                island(12, 12, 5.5, false, 0.8, SNOW);
                corners(15, (x, z, i) -> c.spruce(x, up(x, z), z, 6 - i % 2));
                cabin(0, -16);
                in("spy_sled", 14, Y + 1, 4, 1.5);
                in("decor_bench", 14, Y + 1, -4, 1.4);
                in("party_penguin", -14, Y + 1, 3, 1.8);
                in("party_penguin", -14, Y + 1, 0, 1.3);
                in("party_penguin", -14, Y + 1, -2.6, 1.5);
                in("spy_cocoa", 4, Y + 1, 14.4, 1.3);
                in("spy_xmastree", -4, Y + 1, 15, 1.9);
            }
            case ROAD -> city();
            case WAVE -> {
                for (int x = -13; x <= 13; x++) for (int z = -13; z <= 13; z++) {
                    int d = Math.max(Math.abs(x), Math.abs(z));
                    f(x, z, d == 13 ? "white_concrete" : d == 12 ? "blue_concrete" : ((x + z) & 1) == 0 ? "light_blue_concrete" : HubArt.patch(x, 0, z, 4, 3, "cyan_concrete", "light_blue_concrete", "prismarine_bricks"));
                }
                cone(13, 9, true, "prismarine", "dark_prismarine", "prismarine_bricks");
                islets(18, Y - 6, 3.6, SAND, (x, z, i) -> {
                    palm(x, Y - 4, z, 6);
                    in(i % 2 == 0 ? "dis_umbrella" : "party_surfboard", x - Integer.signum(x) * 1.6, Y - 3.5, z, 2);
                });
                sides(18, (x, z, i) -> in("party_duck", x, Y - 3, z, 3.4));
            }
            case BOXING -> {
                for (int x = -7; x <= 7; x++) for (int z = -7; z <= 7; z++) f(x, z, Math.hypot(x, z) < 2.4 ? "yellow_concrete" : Math.hypot(x, z) < 3.3 ? "red_concrete" : "light_blue_concrete");
                sides(16, (x, z, i) -> {
                    boolean along = z != 0;
                    for (int k = 0; k < 4; k++) for (int q = -8; q <= 8; q++) for (int h = 0; h <= k; h++) {
                        int o = 14 + k, X = along ? q : Integer.signum(x) * o, Z = along ? Integer.signum(z) * o : q;
                        s(X, Y - 9 + h, Z, h == k ? RAINBOW[Math.floorMod(q / 2 + k + i, 8)] + "_wool" : "gray_concrete");
                    }
                });
                corners(16, (x, z, i) -> {
                    c.island(x, Y - 6, z, 2.6, 4, "gray_concrete", "gray_concrete", new String[]{"gray_concrete", "black_concrete"});
                    in("party_floodlight", x, Y - 5, z, 6);
                });
                p("pl_trophy", 0, Y + 10, 0, 0, 5);
                sides(17, (x, z, i) -> in("party_scoreboard", x * 1.12, Y - 4, z * 1.12, 2.2));
            }
            case FLAG -> {
                for (int x = -12; x <= 12; x++) for (int z = -12; z <= 12; z++) f(x, z, Math.hypot(x, z) < 3 ? "chiseled_stone_bricks" : HubArt.patch(x, 0, z, 5, 9, "stone_bricks", "mossy_stone_bricks", "grass_block", "cracked_stone_bricks"));
                island(13, 13, 5, true, 1, RUIN);
                corners(16, (x, z, i) -> { if (i % 2 == 0) tree(x, up(x, z), z, "oak_log", "oak_leaves"); else pillar(x, z, 7, "mossy_stone_bricks", "chiseled_stone_bricks"); });
                sides(16, (x, z, i) -> arch(x, z));
                round(15, 8, 0.2, (x, z, i) -> in(i % 2 == 0 ? "tw_swords" : "tw_rack", x, up(x, z) + (i % 2 == 0 ? 0.6 : 0), z, 1.7));
                meadow(0.35, 0.12);
            }
            case HUNTER -> {
                for (int x = -12; x <= 12; x++) for (int z = -12; z <= 12; z++) f(x, z, HubArt.patch(x, 0, z, 5, 5, "podzol", "coarse_dirt", "grass_block", "moss_block"));
                island(13, 13, 5, true, 0.8, FOREST);
                round(16, 14, 0.3, (x, z, i) -> { if (i % 4 != 3) c.spruce(x, up(x, z), z, 5 + r.nextInt(4)); });
                sides(15, (x, z, i) -> { if (i % 2 == 0) s(x, up(x, z), z, "campfire"); else in("party_target", x, up(x, z), z, 1.8); });
                meadow(0.5, 0.05);
            }
            case BLIND -> {
                for (int x = -9; x <= 9; x++) for (int z = -9; z <= 9; z++) f(x, z, HubArt.patch(x, 0, z, 4, 5, "black_concrete", "blackstone", "polished_blackstone", "sculk"));
                island(10, 10, 6, true, 1, SOUL);
                corners(14, (x, z, i) -> tree(x, up(x, z), z, "pale_oak_log", "pale_oak_leaves"));
                round(13, 12, 0.5, (x, z, i) -> { if (i % 3 == 0) lamp(x, up(x, z), z, "dark_oak_fence", "soul_lantern"); else in(i % 3 == 1 ? "party_grave" : "tw_wisp", x, up(x, z) + (i % 3 == 1 ? 0 : 1.4), z, 1.6); });
                sides(14, (x, z, i) -> in("witch_hat", x, up(x, z) - 0.9 * 2.6, z, 2.6));
            }
            case PAINT -> {
                island(12, 12, 5, true, 0, WHITE);
                puddles(13, 17);
                corners(15, (x, z, i) -> {
                    in("party_bucket_" + new String[]{"red", "blue", "yellow", "green"}[i], x, Y + 1, z, 3);
                    in("party_brush_" + new String[]{"blue", "yellow", "green", "red"}[i], x * 0.72, Y + 1, z * 1.04, 2);
                });
                sides(15, (x, z, i) -> in("party_easel", x, Y + 1, z, 2.4));
            }
            case EGGS -> {
                island(12, 12, 5.5, true, 1, GRASS);
                corners(16, (x, z, i) -> tree(x, up(x, z), z, "cherry_log", "cherry_leaves"));
                round(15, 8, 0.25, (x, z, i) -> in("party_egg_" + i % 3, x, up(x, z), z, 1.6 + i % 3 * 0.5));
                sides(15, (x, z, i) -> in(i % 2 == 0 ? "spy_flowerbox" : "flower_crown", x, i % 2 == 0 ? up(x, z) : up(x, z) - 0.9 * 2.6, z, i % 2 == 0 ? 1.8 : 2.6));
                meadow(0.35, 0.3);
            }
            case FISHING -> {
                island(14, 14, 5, true, 0.8, GRASS);
                corners(17, (x, z, i) -> { if (i % 2 == 0) tree(x, up(x, z), z, "oak_log", "oak_leaves"); else palm(x, up(x, z), z, 6); });
                for (int[] q : new int[][]{{17, 5}, {17, 4}, {17, 6}, {18, 5}}) s(q[0], up(q[0], q[1]), q[1], "barrel[facing=up]");
                in("decor_picnic", -17, Y + 1, 3, 1.3);
                in("spy_crates", 17, Y + 1, -5, 1.4);
                in("spy_signpost", 5, Y + 1, -17, 1.7);
                in("party_anchor", -5, Y + 1, -17, 1.7);
                in("decor_bench", 0, Y + 1, 17, 1.4);
                p("party_duck", 2, Y + 0.8, -2, 40, 1.4);
                p("party_duck", -3, Y + 0.8, 3, 200, 1);
                for (int x = -10; x <= 10; x++) for (int z = -10; z <= 10; z++) if (Math.hypot(x, z) > 8.4 && Math.hypot(x, z) < 9.6 && c.chance(0.14)) s(x, Y + 1, z, c.chance(0.5) ? "sugar_cane" : "short_grass");
                meadow(0.4, 0.15);
            }
            case MEMORY -> {
                island(12, 12, 5, true, 0, WOOD);
                for (int x = -8; x <= 7; x++) for (int y = Y + 1; y <= Y + 16; y++) if (x < -6 || x > 5 || y < Y + 3 || y > Y + 14) s(x, y, -13, x == -8 || x == 7 || y == Y + 16 || y == Y + 1 ? "dark_oak_planks" : "gold_block");
                for (int x = -8; x <= 7; x++) for (int y = Y + 1; y <= Y + 16; y++) s(x, y, -14, "dark_oak_planks");
                in("party_floodlight", -13, Y + 1, -15, 2.4);
                in("party_floodlight", 13, Y + 1, -15, 2.4);
                round(15, 8, 0.3, (x, z, i) -> { if (z > -10) in("party_easel", x, Y + 1, z, 2.1); });
                corners(15, (x, z, i) -> { if (i > 1) in("spy_plant", x, Y + 1, z, 2.2); });
            }
            case BLOCKS -> {
                island(12, 12, 5, false, 0, WHITE);
                rainbowBorder(13, 13);
                String[] some = {"oak_planks", "gold_block", "red_wool", "stone_bricks", "diamond_block", "bricks", "emerald_block", "lapis_block", "copper_block", "prismarine", "sandstone", "purpur_block"};
                corners(15, (x, z, i) -> { for (int q = 0; q < 14; q++) { int X = x - 1 + r.nextInt(3), Z = z - 1 + r.nextInt(3); s(X, up(X, Z), Z, some[r.nextInt(some.length)]); } });
                sides(15, (x, z, i) -> in(i % 2 == 0 ? "party_toyblocks" : "party_dice", x, Y + 1, z, i % 2 == 0 ? 1.9 : 2.4));
            }
            case SIMON -> ship();
            case SUGAR -> candyLand();
            case MOLES -> {
                island(12, 12, 5.5, true, 0.6, GRASS);
                for (int z = 14; z <= 17; z++) for (int x = -8; x <= 8; x++) if (c.get(x, Y, z) != null) {
                    c.clear(x, Y + 1, z);
                    c.clear(x, Y + 2, z);
                    s(x, Y, z, "farmland[moisture=7]");
                    s(x, Y + 1, z, new String[]{"carrots[age=7]", "wheat[age=7]", "beetroots[age=3]", "potatoes[age=7]"}[z - 14]);
                }
                barn(0, -16);
                in("spy_scarecrow", 15, Y + 1, 3, 1.6);
                in("spy_cart", -15, Y + 1, 4, 1.4);
                in("spy_apples", -15, Y + 1, -2, 1.2);
                in("spy_sacks", 15, Y + 1, -3, 1.4);
                corners(16, (x, z, i) -> { if (i < 2) tree(x, up(x, z), z, "oak_log", "oak_leaves"); else in("party_mole", x, up(x, z), z, 2.8); });
                meadow(0.35, 0.15);
            }
            case DIVE -> {
                island(12, 12, 5.5, true, 0, WHITE);
                // pools round the target, and a tower that holds the board
                for (int x = -17; x <= 17; x++) for (int z = -17; z <= 17; z++) {
                    int d = Math.max(Math.abs(x), Math.abs(z));
                    if (d >= 14 && d <= 15 && Math.min(Math.abs(x), Math.abs(z)) < 9 && c.get(x, Y, z) != null) s(x, Y, z, "water");
                }
                for (int y = Y + 1; y <= Y + 24; y++) for (int[] q : new int[][]{{-14, -14}, {-13, -14}, {-14, -13}, {-13, -13}}) s(q[0], y, q[1], y % 4 == 0 ? "orange_concrete" : "white_concrete");
                for (int k = 3; k <= 13; k++) { s(-k, Y + 24, -k, "orange_concrete"); s(-k + 1, Y + 24, -k, "white_concrete"); s(-k, Y + 23, -k, "white_concrete"); }
                corners(15, (x, z, i) -> { if (i > 0) palm(x, Y + 1, z, 6); });
                sides(17, (x, z, i) -> {
                    in("party_lounger", x + (x == 0 ? 3 : 0), Y + 1, z + (z == 0 ? 3 : 0), 1.4);
                    in("party_lounger", x + (x == 0 ? -3 : 0), Y + 1, z + (z == 0 ? -3 : 0), 1.4);
                    in("dis_umbrella", x, Y + 1.8, z, 2);
                });
                p("party_duck", 14, Y + 0.9, 3, 90, 1.5);
                p("party_duck", -4, Y + 0.9, 14, 30, 1.2);
            }
            case SUMS -> {
                island(12, 12, 5, false, 0, WOOD);
                corners(15, (x, z, i) -> in(i % 2 == 0 ? "party_pencil" : "party_books", x, Y + 1, z, i % 2 == 0 ? 2.8 : 2.4));
                sides(15, (x, z, i) -> in(i % 2 == 0 ? "party_abacus" : "party_toyblocks", x, Y + 1, z, 1.9));
                round(15, 8, 0.25, (x, z, i) -> in(i % 2 == 0 ? "spy_globe" : "spy_desk", x, Y + 1, z, 1.7));
            }
            case LASERS -> {
                for (int x = -11; x <= 11; x++) for (int z = -11; z <= 11; z++) f(x, z, x % 4 == 0 && z % 4 == 0 ? "sea_lantern" : x % 4 == 0 || z % 4 == 0 ? "gray_concrete" : "black_concrete");
                island(12, 12, 5, true, 0, TECH);
                for (int q = -16; q <= 16; q++) for (int b : new int[]{-14, 14}) { if (c.get(q, Y, b) != null) s(q, Y, b, "cyan_concrete"); if (c.get(b, Y, q) != null) s(b, Y, q, "cyan_concrete"); }
                corners(15, (x, z, i) -> {
                    box(x - 1, Y + 1, z - 1, x + 1, Y + 1, z + 1, "iron_block");
                    in("tw_emitter", x, Y + 2, z, 2.6);
                });
                sides(15, (x, z, i) -> in(new String[]{"spy_console", "rf_turbine", "spy_tank", "rf_turret"}[i], x, Y + 1, z, 2));
                round(15, 8, 0.25, (x, z, i) -> in(i % 2 == 0 ? "rf_panel" : "rf_robot", x, Y + 1, z, 1.7));
            }
            case STARS -> {
                island(12, 12, 5, true, 0, CANDY);
                corners(15, (x, z, i) -> in("party_balloons_" + i % 3, x, Y + 1, z, 3));
                sides(15, (x, z, i) -> in("xmas_star", x, Y + 3, z, 3));
                round(15, 8, 0.25, (x, z, i) -> { for (int k = 0; k < 2 + i % 2; k++) box(x - 1, Y + 1 + k, z - 1, x + 1, Y + 1 + k, z + 1, RAINBOW[(i + k) % 8] + "_wool"); });
            }
            case TUG -> {
                fields(4);
                in("spy_scarecrow", -10, Y + 1, 8, 1.6);
                in("spy_scarecrow", 10, Y + 1, -8, 1.6);
                in("spy_seats", -7, Y + 1, -7, 1.4);
                in("spy_seats", 7, Y + 1, 7, 1.4);
                in("party_scoreboard", 0, Y + 1, -12, 1.8);
                in("spy_apples", 4, Y + 1, -8, 1.2);
                for (int[] q : new int[][]{{-14, 9}, {-13, 9}, {-14, 10}, {13, -10}, {14, -10}, {14, -9}}) { s(q[0], Y + 1, q[1], "hay_block"); }
                s(-14, Y + 2, 9, "hay_block");
                s(14, Y + 2, -10, "hay_block");
                tree(-16, up(-16, -13), -13, "oak_log", "oak_leaves");
                tree(16, up(16, 13), 13, "oak_log", "oak_leaves");
                meadow(0.35, 0.14);
            }
            case DODGE -> {
                for (int x = -11; x <= 11; x++) for (int z = -11; z <= 11; z++) if (x != 0) {
                    boolean line = Math.abs(x) == 11 || Math.abs(z) == 11 || Math.abs(Math.hypot(x, z) - 3) < 0.5;
                    f(x, z, line ? "white_concrete" : (z & 1) == 0 ? x < 0 ? "red_terracotta" : "blue_terracotta" : x < 0 ? "red_concrete" : "blue_concrete");
                }
                island(12, 12, 5, true, 0, new Ground(new String[]{"birch_planks"}, new String[]{"oak_planks"}, STONE.rock));
                for (int s = -1; s <= 1; s += 2) for (int k = -1; k <= 1; k++) in("spy_seats", k * 5, Y + 1, s * 15, 1.5);
                in("party_scoreboard", 15, Y + 1, 0, 1.8);
                in("spy_weights", -15, Y + 1, 4, 1.5);
                in("spy_treadmill", -15, Y + 1, -4, 1.4);
                corners(15, (x, z, i) -> in("party_floodlight", x, Y + 1, z, 3));
            }
            case HOARD -> {
                island(12, 12, 5.5, true, 1.2, FOREST);
                corners(16, (x, z, i) -> tree(x, up(x, z), z, i % 2 == 0 ? "oak_log" : "birch_log", i % 2 == 0 ? "oak_leaves" : "birch_leaves"));
                sides(15, (x, z, i) -> burrow(x, z));
                round(14, 8, 0.25, (x, z, i) -> in(i % 2 == 0 ? "tw_chest_legendary" : "spy_sacks", x, up(x, z) + (i % 2 == 0 ? 0.1 : 0), z, 1.4));
                meadow(0.4, 0.12);
            }
            case ORDERS -> {
                island(12, 12, 5, true, 0, new Ground(new String[]{"bricks", "terracotta"}, new String[]{"bricks"}, STONE.rock));
                for (int s = -1; s <= 1; s += 2) for (int k = -1; k <= 1; k++) {
                    in("spy_table", k * 6, Y + 1, s * 15, 1.5);
                    in(k == 0 ? "party_cupcake" : k * s > 0 ? "party_donut_0" : "spy_coffee", k * 6, Y + 2.35, s * 15, k == 0 ? 0.9 : 0.8);
                }
                oven(15, -4);
                in("spy_cooler", 15, Y + 1, 4, 1.5);
                in("spy_vending", -15, Y + 1, -4, 1.6);
                in("party_cake", -15, Y + 1, 3, 1.5);
                corners(15, (x, z, i) -> in("chef_hat", x, Y + 1 - 0.875 * 3, z, 3));
            }
            case SNAKE -> {
                island(15, 15, 4.6, true, 1, new Ground(new String[]{"moss_block", "grass_block", "sand"}, new String[]{"dirt"}, STONE.rock));
                corners(18, (x, z, i) -> in("party_snake", x, up(x, z) - 0.2, z, 3.6));
                sides(18, (x, z, i) -> palm(x, up(x, z), z, 6));
                round(17, 12, 0.2, (x, z, i) -> { if (i % 2 == 0) c.bush(x, up(x, z), z, "jungle_leaves"); });
                meadow(0.45, 0.1);
            }
            case WIND -> {
                cone(9, 11, true, "stone", "andesite", "tuff", "stone");
                islets(17, Y - 6, 4, GRASS, (x, z, i) -> {
                    in("party_mill", x, Y - 4.4, z, 3.6);
                    in("party_sails", x - Integer.signum(x) * 1.9, Y + 0.4, z - Integer.signum(z) * 1.9, 3.4);
                });
                sides(18, (x, z, i) -> in("party_cloud", x, Y - 3 + i % 2 * 6, z, 4));
                round(20, 6, 0.4, (x, z, i) -> in("party_cloud", x, Y + 9 + i % 3 * 3, z, 3));
            }
            case FOOTBALL -> footballStands();
            case SHAFT -> {
                for (int x = -17; x <= 17; x++) for (int z = -17; z <= 17; z++) {
                    double d = far(x, z) + (PkCanvas.noise(x * 0.3, z * 0.3, 3) - 0.5) * 2;
                    if (d > 15.5) continue;
                    for (int y = Y - 1 - (int) ((1 - d / 16) * 8); y < Y; y++) s(x, y, z, y == Y - 1 ? HubArt.patch(x, 0, z, 4, 3, "gravel", "stone", "coarse_dirt", "andesite") : PkCanvas.pick(x, y, z, 9, "stone", "deepslate", "coal_ore", "stone", "gold_ore"));
                }
                corners(13, (x, z, i) -> in(new String[]{"pl_crate", "spy_cart", "rf_forklift", "tw_rack"}[i], x, i == 0 ? Y + 1 : Y, z, 1.9));
                round(14, 10, 0.3, (x, z, i) -> { if (c.get(x, Y - 1, z) != null) lamp(x, Y, z, "oak_fence", "lantern"); });
            }
        }
    }

    // ---------------------------------------------------------------- bigger pieces

    /** A pillar with a base and a capital, some of them broken off. */
    private void pillar(int x, int z, int h, String shaft, String cap) {
        int y = up(x, z);
        box(x - 1, y, z - 1, x + 1, y, z + 1, cap);
        for (int k = 1; k < h; k++) s(x, y + k, z, shaft);
        if (c.chance(0.6)) box(x - 1, y + h, z - 1, x + 1, y + h, z + 1, cap);
    }

    /** The front of a red barn (its door looks to the arena, south). */
    private void barn(int cx, int cz) {
        for (int x = -5; x <= 5; x++) for (int z = -2; z <= 1; z++) {
            int roof = 7 - Math.abs(x);
            for (int y = 0; y <= Math.min(6, 4 + roof); y++) {
                boolean shell = Math.abs(x) == 5 || z == -2 || z == 1;
                if (!shell || y > roof + 2 || y > 3 && Math.abs(x) > 6 - (y - 3)) continue;
                boolean door = z == 1 && Math.abs(x) <= 1 && y <= 2;
                s(cx + x, Y + 1 + y, cz + z, door ? "stripped_dark_oak_wood" : Math.abs(x) == 5 || z == 1 && (Math.abs(x) == 2 && y <= 3 || y == 3 && Math.abs(x) <= 2) ? "white_concrete" : "red_concrete");
            }
            if (Math.abs(x) <= 5) {
                int top = Math.min(8, 9 - Math.abs(x));
                s(cx + x, Y + 1 + top, cz + z, x == 0 ? "dark_oak_planks" : "dark_oak_stairs[facing=" + (x < 0 ? "east" : "west") + "]");
                if (z == 1 || z == -2) for (int y = 4; y < top; y++) s(cx + x, Y + 1 + y, cz + z, y == 5 && Math.abs(x) <= 1 ? "hay_block" : "red_concrete");
            }
        }
    }

    /** A chimney with a glowing hearth. */
    private void forge(int x, int z) {
        int dx = -Integer.signum(x), dz = -Integer.signum(z);
        for (int k = 0; k < 9; k++) {
            int w = k < 3 ? 1 : 0;
            box(x - w, Y + 1 + k, z - w, x + w, Y + 1 + k, z + w, k < 3 ? "polished_blackstone_bricks" : "bricks");
        }
        s(x + dx, Y + 1, z + dz, "magma_block");
        s(x + dx, Y + 2, z + dz, "shroomlight");
        s(x, Y + 10, z, "campfire");
    }

    /** Mine tower: four legs, a wheel on top. */
    private void headframe(int x, int z) {
        for (int k = 0; k < 9; k++) for (int[] q : new int[][]{{-1, -1}, {1, -1}, {-1, 1}, {1, 1}}) s(x + q[0], Y + 1 + k, z + q[1], "spruce_log[axis=y]");
        for (int k : new int[]{4, 9}) box(x - 1, Y + 1 + k, z - 1, x + 1, Y + 1 + k, z + 1, "spruce_planks");
        in("party_wheel", x, Y + 11, z, 2.4);
    }

    private void igloo(int cx, int cz) {
        for (int x = -3; x <= 3; x++) for (int z = -3; z <= 3; z++) for (int y = 0; y <= 3; y++) {
            double d = Math.sqrt(x * x + z * z + y * y * 1.2);
            if (d <= 3.3 && d > 2.2) s(cx + x, Y + 1 + y, cz + z, "snow_block");
        }
        for (int y = 0; y <= 1; y++) { c.clear(cx + 3, Y + 1 + y, cz); c.clear(cx + 2, Y + 1 + y, cz); }
        s(cx, Y + 1, cz, "lantern");
    }

    /** A log cabin with a snowy roof. */
    private void cabin(int cx, int cz) {
        for (int x = -4; x <= 4; x++) for (int z = -2; z <= 1; z++) for (int y = 0; y <= 3; y++)
            if (Math.abs(x) == 4 || z == -2 || z == 1) s(cx + x, Y + 1 + y, cz + z, Math.abs(x) == 4 && (z == -2 || z == 1) ? "spruce_log[axis=y]" : z == 1 && y == 2 && Math.abs(x) == 2 ? "yellow_stained_glass" : z == 1 && x == 0 && y < 2 ? "dark_oak_planks" : "spruce_planks");
        for (int k = 0; k <= 2; k++) box(cx - 5, Y + 5 + k, cz - 3 + k, cx + 5, Y + 5 + k, cz + 2 - k, k == 2 ? "snow_block" : k == 0 ? "spruce_planks" : "snow_block");
        s(cx + 3, Y + 8, cz, "bricks");
        s(cx + 3, Y + 9, cz, "campfire");
        lamp(cx + 5, Y + 1, cz + 2, "spruce_fence", "lantern");
    }

    private void fountain(int cx, int cz) {
        for (int x = -2; x <= 2; x++) for (int z = -2; z <= 2; z++) {
            double d = Math.hypot(x, z);
            if (d > 2.5) continue;
            s(cx + x, Y, cz + z, "polished_andesite");
            s(cx + x, Y + 1, cz + z, d > 1.6 ? "polished_andesite" : "water");
        }
        s(cx, Y + 1, cz, "chiseled_stone_bricks");
        s(cx, Y + 2, cz, "stone_brick_wall");
        s(cx, Y + 3, cz, "chiseled_stone_bricks");
        s(cx, Y + 4, cz, "water");
    }

    /** Trimmed trees: a ball, a cone, a spiral of balls, a cube. */
    private void topiary(int x, int z, int kind) {
        int y = up(x, z);
        String l = "azalea_leaves[persistent=true]";
        s(x, y, z, "oak_log[axis=y]");
        switch (kind) {
            case 0 -> c.blob(x + 0.5, y + 3, z + 0.5, 2.4, 2.4, 2.4, 0, l);
            case 1 -> { for (int k = 0; k < 6; k++) for (int dx = -2; dx <= 2; dx++) for (int dz = -2; dz <= 2; dz++) if (Math.hypot(dx, dz) <= 2.4 - k * 0.42) s(x + dx, y + 1 + k, z + dz, l); }
            case 2 -> { for (int k = 0; k < 3; k++) c.blob(x + 0.5, y + 2 + k * 2.3, z + 0.5, 1.9 - k * 0.4, 1.4, 1.9 - k * 0.4, 0, l); }
            default -> box(x - 1, y + 1, z - 1, x + 1, y + 4, z + 1, l);
        }
    }

    /** A broken stone arch. */
    private void arch(int x, int z) {
        boolean along = z != 0;
        String[] w = {"stone_bricks", "mossy_stone_bricks", "cracked_stone_bricks"};
        for (int q = -3; q <= 3; q++) for (int y = 0; y <= 5; y++) {
            boolean leg = Math.abs(q) >= 2, top = y >= 4 && !(q > 1 && c.chance(0.4)) || y == 3 && Math.abs(q) == 1;
            if (leg && !(q == 3 && y > 3) || top && y <= 5 - (Math.abs(q) == 3 ? 1 : 0)) s(along ? x + q : x, Y + 1 + y, along ? z : z + q, PkCanvas.pick(q, y, x + z, 5, w));
        }
    }

    /** A mound with a round door, where the hoarders live. */
    private void burrow(int cx, int cz) {
        for (int x = -3; x <= 3; x++) for (int z = -3; z <= 3; z++) for (int y = 0; y <= 3; y++)
            if (Math.sqrt(x * x + z * z + y * y * 1.5) <= 3.2) c.soft(cx + x, Y + 1 + y, cz + z, y >= 2 || Math.hypot(x, z) > 2 ? "moss_block" : "dirt");
        int dx = -Integer.signum(cx), dz = -Integer.signum(cz);
        for (int q = -1; q <= 1; q++) for (int y = 0; y <= 2; y++) {
            int X = cx + dx * 3 + (dx == 0 ? q : 0), Z = cz + dz * 3 + (dz == 0 ? q : 0);
            s(X, Y + 1 + y, Z, q == 0 && y < 2 ? "black_concrete" : "stripped_oak_wood");
        }
    }

    private void oven(int cx, int cz) {
        for (int x = -2; x <= 1; x++) for (int z = -2; z <= 2; z++) for (int y = 0; y <= 3; y++) if (y < 3 || Math.abs(z) < 2 && x > -2 && x < 1) s(cx + x, Y + 1 + y, cz + z, "bricks");
        s(cx - 2, Y + 2, cz, "shroomlight");
        s(cx - 2, Y + 1, cz, "smooth_stone");
        for (int y = 4; y <= 7; y++) s(cx, Y + 1 + y, cz, "bricks");
        s(cx, Y + 9, cz, "campfire");
    }

    /** A border in the colours of the rainbow, one after another round the arena. */
    private void rainbowBorder(int from, int to) {
        for (int x = -HALF; x <= HALF; x++) for (int z = -HALF; z <= HALF; z++) {
            int d = Math.max(Math.abs(x), Math.abs(z));
            if (d < from || d > to || c.get(x, Y, z) == null) continue;
            double t = (Math.atan2(z, x) / Math.PI / 2 + 1) * 24 % 8;
            s(x, Y, z, (d & 1) == 0 && to > from ? "smooth_quartz" : RAINBOW[(int) t] + "_concrete");
        }
    }

    /** Spilt paint. */
    private void puddles(int from, int to) {
        for (int x = -HALF; x <= HALF; x++) for (int z = -HALF; z <= HALF; z++) {
            int d = Math.max(Math.abs(x), Math.abs(z));
            if (d < from || d > to || c.get(x, Y, z) == null) continue;
            double v = PkCanvas.noise(x * 0.3, z * 0.3, 8);
            if (v > 0.5) s(x, Y, z, RAINBOW[(int) (PkCanvas.noise(x * 0.12, z * 0.12, 6) * 23) % 8] + "_concrete");
        }
    }

    /** Fields left and right of a strip along x that is {@code free} blocks wide on each side of the middle. */
    private void fields(int free) {
        long seed = r.nextLong();
        for (int x = -HALF; x <= HALF; x++) for (int z = -HALF; z <= HALF; z++) {
            int o = Math.abs(z);
            if (o < free) continue;
            double e = Math.max(o - 14.5, Math.abs(x) - 18.5) + (PkCanvas.noise(x * 0.25, z * 0.25, seed) - 0.5) * 3;
            if (e > 0) continue;
            int deep = (int) (Math.min(6, -e * 0.8) + 2 + PkCanvas.noise(x * 0.4, z * 0.4, seed + 1) * 3), top = o > free + 6 ? Y + (int) (PkCanvas.noise(x * 0.2, z * 0.2, seed + 2) * 2.4) : Y;
            for (int y = Math.max(Y - DOWN, Y - deep); y <= top; y++) s(x, y, z, y == top ? "grass_block" : y > top - 3 ? "dirt" : HubArt.patch(x, y, z, 5, seed, GRASS.rock));
        }
    }

    private void raceTrack() {
        fields(5);
        for (int x = -20; x <= 20; x++) for (int s = -1; s <= 1; s += 2) {
            s(x, Y, s * 4, "red_concrete");
            if (Math.floorMod(x, 4) < 2) s(x, Y, s * 4, "white_concrete");
            // a low stand with coloured spectators' seats
            if (Math.abs(x) <= 9) for (int k = 0; k < 3; k++) for (int h = 0; h <= k; h++) s(x, Y + 1 + h, s * (9 + k), h == k ? RAINBOW[Math.floorMod(x / 2 + k, 8)] + "_wool" : "gray_concrete");
        }
        // the start gate
        for (int side = -1; side <= 1; side += 2) {
            for (int y = Y + 1; y <= Y + 9; y++) s(-18, y, side * 4, "quartz_pillar");
            for (int y = Y + 1; y <= Y + 9; y++) s(18, y, side * 4, "quartz_pillar");
        }
        for (int z = -4; z <= 4; z++) for (int k = 0; k < 2; k++) for (int x : new int[]{-18, 18}) s(x, Y + 9 + k, z, (z + k & 1) == 0 ? "black_concrete" : "white_concrete");
        for (int s = -1; s <= 1; s += 2) {
            in("party_podium", 15, Y + 1, s * 8, 1.5);
            in("party_balloons_1", -15, Y + 1, s * 7, 2.2);
            in("spy_cooler", -12, Y + 1, s * 7, 1.4);
            in("party_floodlight", 12, Y + 1, s * 12.4, 3.4);
            in("party_floodlight", -12, Y + 1, s * 12.4, 3.4);
            tree(17 * s, up(17 * s, 13), 13, "oak_log", "oak_leaves");
            c.birch(16 * s, up(16 * s, -13), -13, 6);
        }
        meadow(0.35, 0.14);
    }

    /** Houses over the tunnels at both ends of the road, lamps and a kiosk on the grass in the middle. */
    private void city() {
        String[] walls = {"bricks", "white_terracotta", "yellow_terracotta", "cyan_terracotta", "orange_terracotta", "light_gray_terracotta"};
        for (int s = -1; s <= 1; s += 2) for (int h = 0; h < 6; h++) {
            int x0 = -20 + h * 7, w = h == 5 ? 5 : 6, tall = 2 + (int) (PkCanvas.hash(h, s, 3) * 2);
            String wall = walls[(h + (s > 0 ? 3 : 0)) % walls.length];
            for (int x = x0; x <= Math.min(20, x0 + w); x++) for (int z = 16; z <= 20; z++) for (int y = Y + 5; y <= Y + 5 + tall; y++) {
                boolean shell = z == 16 || z == 20 || x == x0 || x == Math.min(20, x0 + w) || y == Y + 5 + tall;
                if (!shell) continue;
                boolean window = z == 16 && (x - x0) % 2 == 1 && y == Y + 6 && y < Y + 5 + tall;
                s(x, y, s * z, y == Y + 5 + tall ? z == 16 || z == 20 || x == x0 ? "smooth_stone" : new String[]{"terracotta", "gray_concrete", "red_terracotta"}[h % 3] : window ? "light_blue_stained_glass" : wall);
            }
            if (h % 2 == 0) for (int x = x0 + 1; x < Math.min(20, x0 + w); x++) s(x, Y + 5, s * 15, (x & 1) == 0 ? "white_wool" : RAINBOW[(h * 2 + (s > 0 ? 1 : 0)) % 8] + "_wool");
        }
        // grass instead of green concrete, dashes between the lanes, a crossing for the look of it
        for (int z = -14; z <= 14; z++) for (int x = -20; x <= 20; x++) {
            boolean road = Math.abs(x) >= 2 && Math.abs(x) <= 16;
            if (!road) f(x, z, Math.abs(x) == 17 || Math.abs(x) <= 1 && Math.abs(x) == 1 ? "smooth_stone" : "grass_block");
            else if (Math.abs(z) <= 1) f(x, z, (x & 1) == 0 ? "white_concrete" : "gray_concrete");
            else if (Math.floorMod(Math.abs(x) - 2, 3) == 2 && Math.abs(x) < 16) f(x, z, Math.floorMod(z, 4) < 2 ? "white_concrete" : "gray_concrete");
            else f(x, z, PkCanvas.hash(x, z, 5) < 0.12 ? "cyan_terracotta" : "gray_concrete");
        }
        cone(19, 7, true, "stone", "andesite", "stone", "cobblestone");
        for (int s = -1; s <= 1; s += 2) {
            in("decor_lamp", 0, Y + 1, s * 12, 1.6);
            in("spy_bin", 0, Y + 1, s * 9.4, 1.2);
            in("spy_mailbox", -19, Y + 1, s * 13.4, 1.2);
            in("decor_bench", 19, Y + 1, s * 13, 1.2);
        }
        in("decor_signpost", 0, Y + 1, 14, 1.5);
    }

    /** The deck becomes a ship: a hull, a pointed bow, a cabin at the stern, the captain's wheel. */
    private void ship() {
        String[] hull = {"spruce_planks", "dark_oak_planks"};
        for (int x = -17; x <= 19; x++) {
            // half the width of the ship: square amidships, narrowing to the bow (+x)
            double w = x <= 10 ? 11.4 : 11.4 * Math.sqrt(Math.max(0, 1 - Math.pow((x - 10) / 9.4, 2)));
            for (int z = -12; z <= 12; z++) {
                if (Math.abs(z) > w) continue;
                boolean deck = x < -10 || x > 10 || Math.abs(z) > 10;
                boolean rim = Math.abs(z) > w - 1.2 || x == -17;
                for (int y = 1; y <= 9; y++) {
                    double at = w * Math.pow(1 - y / 11.0, 0.55) - (x < -10 ? y * 0.3 : 0);
                    if (Math.abs(z) <= at && x - 19 <= -y * 1.1 && x >= -17 + y * 0.6) s(x, Y - y, z, y == 3 ? "red_concrete" : hull[y & 1]);
                }
                if (deck) s(x, Y, z, rim ? "stripped_dark_oak_log" : "spruce_planks");
                if (deck && rim && Math.abs(z) > 10 | x < -10 | x > 10) s(x, Y + 1, z, "dark_oak_fence");
            }
        }
        // the stern cabin
        for (int x = -16; x <= -12; x++) for (int z = -8; z <= 8; z++) for (int y = 1; y <= 5; y++) {
            boolean shell = x == -16 || x == -12 || Math.abs(z) == 8 || y == 5;
            if (shell) s(x, Y + y, z, y == 5 ? "dark_oak_planks" : x == -12 && y == 3 && Math.floorMod(z, 3) == 0 ? "yellow_stained_glass" : Math.abs(z) == 8 ? "stripped_dark_oak_log[axis=y]" : "spruce_planks");
        }
        for (int z = -8; z <= 8; z++) s(-12, Y + 6, z, "dark_oak_fence");
        // the bowsprit
        for (int k = 0; k < 4; k++) s(17 + k, Y + 1 + k / 2, 0, "stripped_oak_log[axis=x]");
        in("party_wheel", -13.4, Y + 6, 0, 2.2);
        in("pirate_hat", -14.6, Y + 6 - 0.875 * 2.6, 5, 2.6);
        in("party_parrot", -11.6, Y + 6.9, -6, 1.7);
        in("party_anchor", 13, Y + 1, 5, 1.7);
        in("party_cannon", 12.6, Y + 1, -5, 1.9);
        in("spy_crates", -12, Y + 1, -9.6, 1.1);
        in("tw_chest_basic", 13, Y + 1, 0, 1.4);
        for (int i = 0; i < 5; i++) p("party_cloud", 17 * Math.cos(i * 1.26), Y - 9 + i % 2, 17 * Math.sin(i * 1.26), i * 70, 4);
    }

    private void candyLand() {
        long seed = r.nextLong();
        for (int x = -HALF; x <= HALF; x++) for (int z = -HALF; z <= HALF; z++) {
            int o = Math.abs(z);
            double e = Math.max(o - 16.5, Math.abs(x) - 19.5) + (PkCanvas.noise(x * 0.25, z * 0.25, seed) - 0.5) * 3;
            if (e > 0) continue;
            int deep = (int) (Math.min(6, -e * 0.7) + 2 + PkCanvas.noise(x * 0.4, z * 0.4, seed + 1) * 3), top = o > 12 ? Y + (int) (PkCanvas.noise(x * 0.2, z * 0.2, seed + 2) * 3) : Y;
            if (o <= 10) top = Y - 1;
            // chocolate, cream and icing
            for (int y = Math.max(Y - DOWN, Y - deep); y <= top; y++) s(x, y, z, y == top && o > 10 ? HubArt.patch(x, 0, z, 5, seed, "pink_concrete", "white_concrete", "pink_concrete") : y > top - 2 ? "white_concrete" : (y & 1) == 0 ? "brown_terracotta" : "brown_concrete");
        }
        for (int i = 0; i < 6; i++) for (int s = -1; s <= 1; s += 2) {
            int x = -16 + i * 6 + (s > 0 ? 2 : 0), z = s * 13;
            String[] what = {"party_lollipop_0", "party_cupcake", "xmas_candycane", "party_icecream", "party_lollipop_1", "party_bear_red"};
            double[] size = {3.2, 2.4, 2.8, 2.6, 2.8, 2.4};
            int k = (i + (s > 0 ? 3 : 0)) % 6;
            in(what[k], x, up(x, z), z, size[k]);
        }
        for (int s = -1; s <= 1; s += 2) {
            p("party_donut_" + (s > 0 ? 0 : 1), -9, up(-9, s * 15), s * 15, s > 0 ? 180 : 0, 3);
            in("party_bear_green", 8, up(8, s * 15), s * 15, 1.9);
            in("party_bear_yellow", 10.6, up(11, s * 15), s * 15, 1.6);
        }
        // the finish: two candy pillars
        for (int s = -1; s <= 1; s += 2) for (int y = Y + 1; y <= Y + 8; y++) box(17, y, s * 11, 18, y, s * 11, (y & 1) == 0 ? "red_concrete" : "white_concrete");
        for (int z = -11; z <= 11; z++) if (Math.abs(z) > 3) s(20, Y + 8, z, (z & 1) == 0 ? "red_concrete" : "white_concrete");
        in("party_cake", 17.4, Y + 9, 11, 1.7);
        in("party_cake", 17.4, Y + 9, -11, 1.7);
    }

    private void footballStands() {
        for (int s = -1; s <= 1; s += 2) for (int x = -15; x <= 15; x++) for (int k = 0; k < 5; k++) for (int h = -1; h <= k; h++) {
            int z = s * (13 + k);
            boolean steps = Math.floorMod(x, 8) == 4;
            s(x, Y + h, z, h == k ? steps ? "yellow_concrete" : (Math.floorMod(x / 3 + k, 2) == 0 ? "white" : x < 0 ? "red" : "blue") + "_wool" : "gray_concrete");
        }
        for (int x = -19; x <= 19; x++) for (int z = -17; z <= 17; z++) {
            double e = Math.max(Math.abs(x) - 18.4, Math.abs(z) - 16.8);
            for (int y = 1; y <= 7; y++) if (Math.max(Math.abs(x) - 18.4, Math.abs(z) - 16.8) + y * 1.5 <= 1.4) s(x, Y - y, z, y < 2 ? "dirt" : HubArt.patch(x, y, z, 5, 2, GRASS.rock));
            if (e <= 0 && Math.abs(z) == 12) s(x, Y, z, "red_terracotta");
        }
        corners(17, (x, z, i) -> in("party_floodlight", x, Y + 1, Integer.signum(z) * 14, 5));
        in("party_scoreboard", 0, Y + 5.6, -17.4, 2.2);
        for (int s = -1; s <= 1; s += 2) in("spy_bench", s * 9, Y + 1, 12, 1.1);
        in("pl_trophy", 0, Y + 5, 17, 3);
        for (int s = -1; s <= 1; s += 2) in("party_ball", s * 19, Y + 6, 0, 2.6);
    }
}
