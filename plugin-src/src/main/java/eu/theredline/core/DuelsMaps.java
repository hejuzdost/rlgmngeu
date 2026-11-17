package eu.theredline.core;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

/**
 * The Duels maps, built from code: five standard arenas (every fighting mode, and the Mini UHC copies) and two sumo
 * platforms. Nothing here touches Bukkit: {@link #build} hands each block to a {@link Sink} as "x y z block-state"
 * relative to the map's middle (x, z) and absolute in y, so the same code lays the maps on the server and draws them
 * offline. Every map is the same each time it is built (fixed random seed per map).
 *
 * <p>Rules every map keeps, for fair fights and the AI: the fighting floor is flat (top at {@link #FLOOR}, players
 * stand on y 101) and free of anything to trip on; spawns are on the x axis, the same distance from the middle,
 * facing each other; a standard arena is closed by a low wall with barrier above it and a barrier ceiling (no pearling
 * out, no camping on roofs); round a sumo platform nothing solid is within 4 blocks under its rim (a player knocked off
 * always falls, and the AI, which looks 3 blocks down for ground, sees the edge).
 */
public final class DuelsMaps {
    private DuelsMaps() {
    }

    public interface Sink {
        void set(int x, int y, int z, String block);
    }

    /** One map: spawns at (ax, 101, 0) facing +x and (bx, 101, 0) facing -x; falling under minY loses. */
    public record Def(String id, String name, boolean sumo, int ax, int bx, double minY) {}

    public static final int FLOOR = 100;
    /** Barrier ceiling over the standard arenas (room for mace jumps and wind charges). */
    public static final int CEIL = FLOOR + 32;

    public static final List<Def> STANDARD = List.of(
            new Def("castle", "Medieval Castle", false, -14, 14, FLOOR - 7),
            new Def("sakura", "Sakura Garden", false, -14, 14, FLOOR - 7),
            new Def("nether", "Nether Fortress", false, -14, 14, FLOOR - 7),
            new Def("frozen", "Frozen Kingdom", false, -14, 14, FLOOR - 7),
            new Def("colosseum", "Roman Colosseum", false, -14, 14, FLOOR - 7));
    public static final List<Def> SUMO = List.of(
            new Def("sky", "Sky Platform", true, -4, 4, FLOOR - 1.5),
            new Def("dojo", "Imperial Dojo", true, -4, 4, FLOOR - 1.5));
    /** Radius of the sumo platforms (cells with dx² + dz² ≤ SUMO_R2 round the middle block). */
    public static final int SUMO_R2 = 56;

    public static void build(String id, Sink sink) {
        C c = new C(id.hashCode() * 31L + 7);
        switch (id) {
            case "castle" -> castle(c);
            case "sakura" -> sakura(c);
            case "nether" -> nether(c);
            case "frozen" -> frozen(c);
            case "colosseum" -> colosseum(c);
            case "sky" -> sky(c);
            case "dojo" -> dojo(c);
            default -> throw new IllegalArgumentException("No Duels map " + id);
        }
        c.connect();
        c.flush(sink);
    }

    // =================================================================================================== canvas

    interface Shape {
        boolean in(int x, int z);
    }

    static final class C {
        final Map<Long, String> m = new HashMap<>();
        final Random r;
        final long seed;

        C(long seed) {
            this.seed = seed;
            this.r = new Random(seed);
        }

        static long k(int x, int y, int z) {
            return ((long) (x + 4096) << 32) | ((long) (y + 512) << 16) | (z + 4096);
        }

        void set(int x, int y, int z, String b) {
            m.put(k(x, y, z), b);
        }

        String get(int x, int y, int z) {
            return m.getOrDefault(k(x, y, z), "air");
        }

        boolean air(int x, int y, int z) {
            return !m.containsKey(k(x, y, z));
        }

        void clear(int x, int y, int z) {
            m.remove(k(x, y, z));
        }

        void setIfAir(int x, int y, int z, String b) {
            if (air(x, y, z)) set(x, y, z, b);
        }

        void fill(int x1, int y1, int z1, int x2, int y2, int z2, String b) {
            for (int x = Math.min(x1, x2); x <= Math.max(x1, x2); x++)
                for (int y = Math.min(y1, y2); y <= Math.max(y1, y2); y++)
                    for (int z = Math.min(z1, z2); z <= Math.max(z1, z2); z++) set(x, y, z, b);
        }

        String pick(String... o) {
            return o[r.nextInt(o.length)];
        }

        /** Weighted pick: "block", weight, "block", weight ... */
        String w(Object... o) {
            int total = 0;
            for (int i = 1; i < o.length; i += 2) total += (int) o[i];
            int v = r.nextInt(total);
            for (int i = 0; i < o.length; i += 2) {
                v -= (int) o[i + 1];
                if (v < 0) return (String) o[i];
            }
            return (String) o[0];
        }

        /** Smooth noise in [0, 1]. */
        double noise(double x, double z, double scale) {
            double fx = x / scale, fz = z / scale;
            int x0 = (int) Math.floor(fx), z0 = (int) Math.floor(fz);
            double tx = fx - x0, tz = fz - z0;
            tx = tx * tx * (3 - 2 * tx);
            tz = tz * tz * (3 - 2 * tz);
            double a = h(x0, z0), b = h(x0 + 1, z0), c = h(x0, z0 + 1), d = h(x0 + 1, z0 + 1);
            return (a * (1 - tx) + b * tx) * (1 - tz) + (c * (1 - tx) + d * tx) * tz;
        }

        double h(int x, int z) {
            long v = seed ^ (x * 0x9E3779B97F4A7C15L) ^ (z * 0xC2B2AE3D27D4EB4FL);
            v ^= v >>> 31;
            v *= 0xBF58476D1CE4E5B9L;
            v ^= v >>> 29;
            return (v & 0xFFFFFF) / (double) 0xFFFFFF;
        }

        /** Fences, walls, panes and bars joined to their neighbours (blocks are laid without physics). */
        void connect() {
            Map<Long, String> fixed = new HashMap<>();
            for (var e : m.entrySet()) {
                String b = e.getValue();
                String base = b.contains("[") ? b.substring(0, b.indexOf('[')) : b;
                boolean fence = base.endsWith("_fence"), wall = base.endsWith("_wall") && !base.contains("sign") && !base.contains("banner"),
                        pane = base.endsWith("_pane") || base.equals("iron_bars");
                if (!fence && !wall && !pane) continue;
                long kk = e.getKey();
                int x = (int) (kk >> 32) - 4096, y = (int) ((kk >> 16) & 0xFFFF) - 512, z = (int) (kk & 0xFFFF) - 4096;
                String[] dir = {"north", "south", "east", "west"};
                int[][] d = {{0, -1}, {0, 1}, {1, 0}, {-1, 0}};
                StringBuilder sb = new StringBuilder(base).append('[');
                int joined = 0;
                for (int i = 0; i < 4; i++) {
                    String n = get(x + d[i][0], y, z + d[i][1]);
                    String nb = n.contains("[") ? n.substring(0, n.indexOf('[')) : n;
                    boolean j = fence ? nb.endsWith("_fence") || full(nb) && !nb.endsWith("_wall")
                            : wall ? nb.endsWith("_wall") || full(nb)
                            : nb.endsWith("_pane") || nb.equals("iron_bars") || full(nb);
                    if (j) joined++;
                    sb.append(dir[i]).append('=').append(wall ? (j ? "low" : "none") : j ? "true" : "false").append(',');
                }
                if (wall) {
                    String above = get(x, y + 1, z);
                    boolean up = joined != 2 || !above.equals("air");
                    sb.append("up=").append(up).append(',');
                }
                sb.append("waterlogged=false]");
                fixed.put(kk, sb.toString());
            }
            m.putAll(fixed);
        }

        static boolean full(String b) {
            if (b.equals("air") || b.equals("barrier") || b.contains("slab") || b.contains("stairs") || b.contains("lantern") || b.contains("leaves")
                    || b.contains("banner") || b.contains("trapdoor") || b.contains("carpet") || b.contains("petals") || b.contains("snow") && !b.contains("block")
                    || b.contains("grass") && !b.contains("block") || b.contains("fern") || b.contains("flower") || b.contains("rod") || b.contains("torch")
                    || b.contains("water") || b.contains("lava") || b.contains("glass") || b.contains("bars") || b.contains("fence") || b.contains("chain")
                    || b.contains("roots") || b.contains("fungus") || b.contains("bamboo") && !b.contains("mosaic") && !b.contains("planks") || b.contains("lily"))
                return false;
            return true;
        }

        void flush(Sink s) {
            for (var e : m.entrySet()) {
                long kk = e.getKey();
                s.set((int) (kk >> 32) - 4096, (int) ((kk >> 16) & 0xFFFF) - 512, (int) (kk & 0xFFFF) - 4096, e.getValue());
            }
        }

        // ------------------------------------------------------------------------- shared pieces

        /**
         * A floating island under a footprint: {@code top} at FLOOR (unless already set), soil, then rock that thins
         * out downwards into a rough point; {@code mats} = surface, soil, rock, rock2, tip.
         */
        void island(Shape foot, int reach, String surface, String soil, String rock, String rock2, String tip, int maxDepth) {
            int n = reach * 2 + 1;
            int[][] dist = new int[n][n];
            ArrayDeque<int[]> q = new ArrayDeque<>();
            for (int x = -reach; x <= reach; x++)
                for (int z = -reach; z <= reach; z++) {
                    if (!foot.in(x, z)) {
                        dist[x + reach][z + reach] = 0;
                        q.add(new int[]{x, z});
                    } else dist[x + reach][z + reach] = Integer.MAX_VALUE;
                }
            while (!q.isEmpty()) {
                int[] p = q.poll();
                int dv = dist[p[0] + reach][p[1] + reach];
                for (int[] d : new int[][]{{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
                    int x = p[0] + d[0], z = p[1] + d[1];
                    if (x < -reach || x > reach || z < -reach || z > reach) continue;
                    if (dist[x + reach][z + reach] > dv + 1) {
                        dist[x + reach][z + reach] = dv + 1;
                        q.add(new int[]{x, z});
                    }
                }
            }
            for (int x = -reach; x <= reach; x++)
                for (int z = -reach; z <= reach; z++) {
                    int d = dist[x + reach][z + reach];
                    if (d == 0) continue;
                    double depth = Math.min(maxDepth, 1.5 + Math.pow(d, 0.85) * 0.9 + noise(x, z, 6) * 5);
                    for (int y = FLOOR; y >= FLOOR - depth; y--) {
                        if (!air(x, y, z)) continue;
                        String b;
                        int below = FLOOR - y;
                        if (below == 0) b = surface;
                        else if (below <= 3) b = soil;
                        else if (y < FLOOR - depth + 1.5) b = tip;
                        else b = r.nextInt(100) < 70 ? rock : rock2;
                        set(x, y, z, b);
                    }
                }
        }

        /** Barrier round the arena (cells next to it) from {@code from} up to the ceiling, and the ceiling over all of it. */
        void cage(Shape fight, int reach, int from) {
            for (int x = -reach; x <= reach; x++)
                for (int z = -reach; z <= reach; z++) {
                    boolean in = fight.in(x, z);
                    boolean edge = !in && (fight.in(x + 1, z) || fight.in(x - 1, z) || fight.in(x, z + 1) || fight.in(x, z - 1)
                            || fight.in(x + 1, z + 1) || fight.in(x - 1, z - 1) || fight.in(x + 1, z - 1) || fight.in(x - 1, z + 1));
                    if (edge) for (int y = from; y <= CEIL; y++) if (air(x, y, z)) set(x, y, z, "barrier");
                    if (in || edge) set(x, CEIL, z, "barrier");
                }
        }

        /** The ring of cells just outside the fighting area (where its wall stands). */
        boolean edge(Shape fight, int x, int z) {
            return !fight.in(x, z) && (fight.in(x + 1, z) || fight.in(x - 1, z) || fight.in(x, z + 1) || fight.in(x, z - 1)
                    || fight.in(x + 1, z + 1) || fight.in(x - 1, z - 1) || fight.in(x + 1, z - 1) || fight.in(x - 1, z + 1));
        }

        /** Cardinal direction of a vector. */
        static String card(double vx, double vz) {
            if (Math.abs(vx) > Math.abs(vz)) return vx > 0 ? "east" : "west";
            return vz > 0 ? "south" : "north";
        }

        static String opp(String f) {
            return switch (f) {
                case "north" -> "south";
                case "south" -> "north";
                case "east" -> "west";
                default -> "east";
            };
        }

        static String stairs(String mat, String facing, boolean top) {
            return mat + "_stairs[facing=" + facing + ",half=" + (top ? "top" : "bottom") + ",shape=straight,waterlogged=false]";
        }

        static String slab(String mat, boolean top) {
            return mat + "_slab[type=" + (top ? "top" : "bottom") + ",waterlogged=false]";
        }

        static String leaves(String kind) {
            return kind + "_leaves[distance=7,persistent=true,waterlogged=false]";
        }

        static String log(String kind, String axis) {
            return kind + "[axis=" + axis + "]";
        }

        /** A solid cylinder (vertical) of radius r round (cx, cz). */
        void cylinder(double cx, double cz, double rad, int y1, int y2, java.util.function.Supplier<String> mat) {
            for (int x = (int) Math.floor(cx - rad); x <= Math.ceil(cx + rad); x++)
                for (int z = (int) Math.floor(cz - rad); z <= Math.ceil(cz + rad); z++)
                    if (Math.hypot(x - cx, z - cz) <= rad) for (int y = y1; y <= y2; y++) set(x, y, z, mat.get());
        }

        /** A cone roof of stairs (facing the middle) round (cx, cz) from radius {@code rad} at y0 to a point. */
        void coneRoof(double cx, double cz, double rad, int y0, double slope, String mat, String full) {
            int y = y0;
            for (double rr = rad; rr > 0.3; rr -= 1.0 / slope, y++) {
                for (int x = (int) Math.floor(cx - rr - 1); x <= Math.ceil(cx + rr + 1); x++)
                    for (int z = (int) Math.floor(cz - rr - 1); z <= Math.ceil(cz + rr + 1); z++) {
                        double d = Math.hypot(x - cx, z - cz);
                        if (d > rr || d < rr - 1.2) {
                            if (d < rr - 1.2) set(x, y, z, full);
                            continue;
                        }
                        set(x, y, z, stairs(mat, card(cx - x, cz - z), false));
                    }
            }
            set((int) Math.floor(cx), y, (int) Math.floor(cz), full);
        }

        /** A lantern hanging under (x, y+1, z). */
        void hang(int x, int y, int z, boolean soul) {
            set(x, y, z, (soul ? "soul_lantern" : "lantern") + "[hanging=true,waterlogged=false]");
        }

        void lanternOn(int x, int y, int z, boolean soul) {
            set(x, y, z, (soul ? "soul_lantern" : "lantern") + "[hanging=false,waterlogged=false]");
        }

        /** A broad-leaved tree (oak or cherry): trunk, a couple of branches, a round canopy. */
        void tree(int x, int y, int z, int h, String logKind, String leafKind, boolean petals) {
            for (int i = 0; i < h; i++) set(x, y + i, z, log(logKind, "y"));
            int top = y + h;
            double rad = 2.6 + h * 0.25;
            for (int dx = -5; dx <= 5; dx++)
                for (int dz = -5; dz <= 5; dz++)
                    for (int dy = -3; dy <= 3; dy++) {
                        double d = Math.sqrt(dx * dx + dz * dz + dy * dy * 2.2) + noise(x + dx, z + dz + dy * 7, 2.5) * 1.2;
                        if (d <= rad && air(x + dx, top + dy, z + dz)) set(x + dx, top + dy, z + dz, leaves(leafKind));
                    }
            // a few drooping strands under the canopy edge
            for (int i = 0; i < 6; i++) {
                double a = r.nextDouble() * Math.PI * 2;
                int lx = x + (int) Math.round(Math.cos(a) * (rad - 0.5)), lz = z + (int) Math.round(Math.sin(a) * (rad - 0.5));
                for (int dy = 0; dy < 2; dy++) setIfAir(lx, top - 3 - dy, lz, leaves(leafKind));
            }
            if (petals) for (int dx = -4; dx <= 4; dx++)
                for (int dz = -4; dz <= 4; dz++) {
                    if (dx * dx + dz * dz > 16 || r.nextInt(3) != 0) continue;
                    String g = get(x + dx, y - 1, z + dz);
                    if ((g.startsWith("grass_block") || g.startsWith("moss_block")) && air(x + dx, y, z + dz))
                        set(x + dx, y, z + dz, "pink_petals[facing=" + pick("north", "south", "east", "west") + ",flower_amount=" + (1 + r.nextInt(4)) + "]");
                }
        }

        /** A spruce (cone of needles), with snow on it if {@code snowy}. */
        void spruce(int x, int y, int z, int h, boolean snowy) {
            for (int i = 0; i < h; i++) set(x, y + i, z, log("spruce_log", "y"));
            String l = leaves("spruce");
            for (int i = 2; i <= h + 1; i++) {
                int fromTop = h + 1 - i;
                double rad = fromTop == 0 ? 0.2 : Math.min(3.2, 0.8 + fromTop * 0.42) * (fromTop % 2 == 0 ? 0.75 : 1);
                for (int dx = -4; dx <= 4; dx++)
                    for (int dz = -4; dz <= 4; dz++) {
                        if ((dx != 0 || dz != 0 || i > h - 1) && Math.hypot(dx, dz) <= rad + 0.3 && air(x + dx, y + i, z + dz))
                            set(x + dx, y + i, z + dz, l);
                    }
            }
            set(x, y + h + 1, z, l);
            if (snowy) for (int dx = -4; dx <= 4; dx++)
                for (int dz = -4; dz <= 4; dz++)
                    for (int i = h + 2; i >= 1; i--) {
                        if (get(x + dx, y + i, z + dz).contains("leaves")) {
                            if (air(x + dx, y + i + 1, z + dz) && r.nextInt(3) > 0) set(x + dx, y + i + 1, z + dz, "snow[layers=" + (1 + r.nextInt(2)) + "]");
                            break;
                        }
                    }
        }

        /** Grass, flowers and bushes on free grass outside {@code keepOut}. */
        void meadow(Shape keepOut, int reach, int chance, String... plants) {
            for (int x = -reach; x <= reach; x++)
                for (int z = -reach; z <= reach; z++) {
                    if (keepOut.in(x, z)) continue;
                    String g = get(x, FLOOR, z);
                    if (!g.startsWith("grass_block") && !g.startsWith("moss_block") || !air(x, FLOOR + 1, z)) continue;
                    if (r.nextInt(100) < chance) set(x, FLOOR + 1, z, plants[r.nextInt(plants.length)]);
                }
        }
    }

    static Shape ellipse(double rx, double rz) {
        return (x, z) -> (x * x) / (rx * rx) + (z * z) / (rz * rz) <= 1;
    }

    static Shape rect(int hx, int hz) {
        return (x, z) -> Math.abs(x) <= hx && Math.abs(z) <= hz;
    }

    /** A rough island outline round an ellipse. */
    static Shape blob(C c, double rx, double rz, double rough) {
        return (x, z) -> {
            double e = Math.sqrt((x * x) / (rx * rx) + (z * z) / (rz * rz));
            return e <= 1 - rough + c.noise(x, z, 9) * rough * 2;
        };
    }

    /** Spawn markers and a line between them, in the floor. */
    static void spawnMarks(C c, int ax, int bx, String mark) {
        for (int s : new int[]{ax, bx})
            for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) if (dx == 0 || dz == 0) c.set(s + dx, FLOOR, dz, mark);
    }

    // =================================================================================================== 1. castle

    static void castle(C c) {
        // the courtyard, its corners cut round the towers
        Shape fight = (x, z) -> Math.abs(x) <= 30 && Math.abs(z) <= 19 && Math.hypot(Math.abs(x) - 33, Math.abs(z) - 22) > 7;
        Shape walls = rect(33, 22);
        Shape foot = blob(c, 60, 50, 0.08);
        // the courtyard floor: cobbles with a stone border, a round inlay in the middle and the jousting line
        for (int x = -30; x <= 30; x++)
            for (int z = -19; z <= 19; z++) {
                String b = c.w("cobblestone", 40, "stone_bricks", 22, "andesite", 14, "mossy_cobblestone", 10, "cracked_stone_bricks", 8, "gravel", 6);
                if (Math.abs(x) >= 29 || Math.abs(z) >= 18) b = c.w("stone_bricks", 7, "mossy_stone_bricks", 2, "cracked_stone_bricks", 1);
                double d = Math.hypot(x, z);
                if (d <= 9.5) b = d > 8.5 ? "stone_bricks" : d > 7.5 ? "polished_andesite" : d <= 1.5 ? "chiseled_stone_bricks" : (Math.floorMod(x + z, 2) == 0 ? "polished_andesite" : "andesite");
                if (z == 0 && Math.abs(x) > 9 && Math.abs(x) < 29) b = "polished_deepslate";
                if (Math.abs(z) == 1 && Math.abs(x) > 9 && Math.abs(x) < 29 && Math.floorMod(x, 4) == 0) b = "deepslate_tiles";
                c.set(x, FLOOR, z, b);
                for (int y = FLOOR - 3; y < FLOOR; y++) c.set(x, y, z, "stone");
            }
        spawnMarks(c, -14, 14, "chiseled_stone_bricks");
        // moat round the walls, a bridge over it at the gate
        for (int x = -42; x <= 42; x++)
            for (int z = -31; z <= 31; z++) {
                if (walls.in(x, z)) continue;
                double e = Math.max(Math.abs(x) - 33, Math.abs(z) - 22);
                if (e >= 2 && e <= 5) {
                    c.set(x, FLOOR - 2, z, "gravel");
                    c.set(x, FLOOR - 1, z, "water[level=0]");
                    c.set(x, FLOOR, z, "water[level=0]");
                    if (c.r.nextInt(40) == 0) c.set(x, FLOOR + 1, z, "lily_pad");
                    for (int y = FLOOR - 4; y < FLOOR - 2; y++) c.set(x, y, z, "dirt");
                } else if (e == 1 || e == 6) for (int y = FLOOR - 3; y <= FLOOR; y++) c.set(x, y, z, y == FLOOR ? "mossy_stone_bricks" : "stone_bricks");
            }
        // curtain walls: deepslate footing, stone with moss and cracks, arrow slits, crenellations
        for (int x = -33; x <= 33; x++)
            for (int z = -22; z <= 22; z++) {
                if (fight.in(x, z) || !walls.in(x, z)) continue;
                boolean outer = Math.abs(x) == 33 || Math.abs(z) == 22;
                for (int y = FLOOR - 3; y <= FLOOR + 9; y++) {
                    String b = y <= FLOOR + 1 ? "deepslate_bricks" : c.w("stone_bricks", 14, "mossy_stone_bricks", 3, "cracked_stone_bricks", 2);
                    if (y == FLOOR + 5 && outer && Math.floorMod(x + z, 7) == 0) b = "polished_blackstone";
                    c.set(x, y, z, b);
                }
                if (outer && Math.floorMod(x + z, 2) == 0) c.set(x, FLOOR + 10, z, "stone_bricks");
                if (outer && Math.floorMod(x + z, 2) != 0 && Math.floorMod(x * 3 + z, 6) == 0) c.lanternOn(x, FLOOR + 10, z, false);
            }
        // pilasters and banners on the inner face
        for (int x = -30; x <= 30; x += 6)
            for (int s : new int[]{-1, 1}) {
                int z = s * 20;
                c.set(x, FLOOR + 7, z, "chiseled_stone_bricks");
                c.set(x, FLOOR + 8, z, "chiseled_stone_bricks");
                if (x % 12 != 0) c.set(x, FLOOR + 5, s * 19, (Math.floorMod(x, 12) == 6 ? "red" : "yellow") + "_wall_banner[facing=" + (s < 0 ? "south" : "north") + "]");
                else c.lanternOn(x, FLOOR + 10, s * 20, false);
            }
        for (int z = -18; z <= 18; z += 6)
            for (int s : new int[]{-1, 1}) {
                if (z == 0) continue;
                c.set(s * 31, FLOOR + 5, z, "red_wall_banner[facing=" + (s < 0 ? "east" : "west") + "]");
                c.clear(s * 31, FLOOR + 5, z);
                c.set(s * 30, FLOOR + 5, z, "red_wall_banner[facing=" + (s < 0 ? "east" : "west") + "]");
            }
        // corner towers: round, machicolations, crenels, slate cone and a flag
        for (int sx : new int[]{-1, 1})
            for (int sz : new int[]{-1, 1}) {
                double cx = sx * 33, cz = sz * 22;
                c.cylinder(cx, cz, 5.5, FLOOR - 6, FLOOR + 16, () -> c.w("stone_bricks", 12, "mossy_stone_bricks", 2, "cracked_stone_bricks", 2));
                c.cylinder(cx, cz, 5.5, FLOOR - 6, FLOOR + 1, () -> "deepslate_bricks");
                for (int y : new int[]{FLOOR + 5, FLOOR + 11})
                    for (double a = 0; a < Math.PI * 2; a += Math.PI / 4) {
                        int x = (int) Math.floor(cx + Math.cos(a) * 5.3), z = (int) Math.floor(cz + Math.sin(a) * 5.3);
                        c.set(x, y, z, "polished_blackstone");
                        c.set(x, y + 1, z, "polished_blackstone");
                    }
                for (int x = (int) cx - 7; x <= cx + 7; x++)
                    for (int z = (int) cz - 7; z <= cz + 7; z++) {
                        double d = Math.hypot(x - cx, z - cz);
                        if (d > 5.5 && d <= 6.6) {
                            c.set(x, FLOOR + 16, z, C.stairs("stone_brick", C.card(cx - x, cz - z), true));
                            c.set(x, FLOOR + 17, z, "stone_bricks");
                            if (Math.floorMod(x + z, 2) == 0) c.set(x, FLOOR + 18, z, "stone_bricks");
                        } else if (d <= 5.5) c.set(x, FLOOR + 17, z, "stone_bricks");
                    }
                c.coneRoof(cx, cz, 5.8, FLOOR + 18, 1.25, "deepslate_tile", "deepslate_tiles");
                int fx = (int) Math.floor(cx), fz = (int) Math.floor(cz);
                int top = FLOOR + 26;
                for (int y = top; y <= top + 4; y++) c.set(fx, y, fz, "dark_oak_fence");
                c.set(fx + (sx < 0 ? 1 : -1), top + 3, fz, (sx < 0 ? "red" : "yellow") + "_wall_banner[facing=" + (sx < 0 ? "east" : "west") + "]");
            }
        // the gatehouse on the south wall: two square towers, a round arch with a portcullis
        for (int s : new int[]{-1, 1}) {
            int x0 = s * 6;
            c.fill(x0 - 2, FLOOR - 4, 21, x0 + 2, FLOOR + 14, 27, "stone_bricks");
            c.fill(x0 - 2, FLOOR - 4, 21, x0 + 2, FLOOR + 1, 27, "deepslate_bricks");
            for (int x = x0 - 3; x <= x0 + 3; x++)
                for (int z = 20; z <= 28; z++) {
                    if (x >= x0 - 2 && x <= x0 + 2 && z >= 21 && z <= 27) {
                        c.set(x, FLOOR + 15, z, "stone_bricks");
                        continue;
                    }
                    if (z == 20) continue;
                    c.set(x, FLOOR + 14, z, C.stairs("stone_brick", x < x0 - 2 ? "east" : x > x0 + 2 ? "west" : "north", true));
                    c.set(x, FLOOR + 15, z, "stone_bricks");
                    if (Math.floorMod(x + z, 2) == 0) c.set(x, FLOOR + 16, z, "stone_bricks");
                }
            for (int y : new int[]{FLOOR + 6, FLOOR + 10}) {
                c.set(x0, y, 28, "polished_blackstone");
                c.set(x0, y + 1, 28, "polished_blackstone");
            }
            c.set(x0, FLOOR + 12, 28, "red_wall_banner[facing=south]");
            c.lanternOn(x0, FLOOR + 16, 24, false);
        }
        for (int x = -3; x <= 3; x++)
            for (int z = 22; z <= 27; z++) {
                int archTop = FLOOR + 5 + (Math.abs(x) <= 1 ? 1 : 0) - (Math.abs(x) == 3 ? 1 : 0);
                for (int y = FLOOR - 3; y <= FLOOR + 10; y++) {
                    if (y > FLOOR && y <= archTop) c.clear(x, y, z);
                    else c.set(x, y, z, y <= FLOOR ? "stone_bricks" : c.w("stone_bricks", 6, "mossy_stone_bricks", 1));
                }
                c.set(x, FLOOR, z, "spruce_planks");
                if (z == 23) for (int y = FLOOR + 1; y <= archTop; y++) c.set(x, y, z, "iron_bars");
            }
        // drawbridge over the moat
        for (int x = -3; x <= 3; x++) for (int z = 28; z <= 34; z++) c.set(x, FLOOR, z, Math.abs(x) == 3 ? "dark_oak_planks" : "spruce_planks");
        for (int z = 28; z <= 34; z += 2) for (int s : new int[]{-3, 3}) c.set(s, FLOOR + 1, z, "dark_oak_fence");
        // the keep behind the north wall: stone hall, half-timbered upper floor, steep slate roof, a balcony
        for (int x = -16; x <= 16; x++)
            for (int z = -42; z <= -24; z++) {
                boolean shell = Math.abs(x) == 16 || z == -42 || z == -24;
                for (int y = FLOOR - 4; y <= FLOOR + 20; y++) {
                    if (!shell && y > FLOOR && y < FLOOR + 20) continue;
                    String b;
                    if (y <= FLOOR + 1) b = "deepslate_bricks";
                    else if (y <= FLOOR + 11) b = c.w("stone_bricks", 10, "mossy_stone_bricks", 1, "cracked_stone_bricks", 1);
                    else if (y == FLOOR + 12 || y == FLOOR + 20) b = C.log("stripped_dark_oak_log", Math.abs(x) == 16 ? "z" : "x");
                    else if (Math.floorMod(Math.abs(x) == 16 ? z : x, 4) == 0) b = C.log("stripped_dark_oak_log", "y");
                    else b = "white_terracotta";
                    // windows
                    if (z == -24 && Math.floorMod(x, 4) == 2 && (y == FLOOR + 8 || y == FLOOR + 9 || y == FLOOR + 15 || y == FLOOR + 16)) b = "glass_pane";
                    c.set(x, y, z, b);
                }
            }
        // gable roof along x: slopes from the front (z -23) and the back (z -43) up to the ridge
        for (int i = 0; ; i++) {
            int y = FLOOR + 21 + i, zs = -23 - i, zn = -43 + i;
            if (zn > zs) break;
            for (int x = -17; x <= 17; x++) {
                for (int z = zn + 1; z < zs; z++) c.set(x, y, z, Math.abs(x) == 17 ? "stone_bricks" : "deepslate_tiles");
                if (zn == zs) c.set(x, y, zn, C.slab("deepslate_tile", false));
                else {
                    c.set(x, y, zs, C.stairs("deepslate_tile", "north", false));
                    c.set(x, y, zn, C.stairs("deepslate_tile", "south", false));
                }
            }
        }
        // balcony on the keep's front, over the wall
        for (int x = -8; x <= 8; x++) {
            c.set(x, FLOOR + 12, -23, C.slab("spruce", true));
            c.set(x, FLOOR + 12, -22, C.slab("spruce", true));
            c.set(x, FLOOR + 13, -21, "spruce_fence");
            if (Math.abs(x) == 8) c.set(x, FLOOR + 13, -22, "spruce_fence");
            if (Math.floorMod(x, 4) == 0) c.set(x, FLOOR + 11, -23, C.stairs("spruce", "north", true));
        }
        c.set(-8, FLOOR + 14, -21, "lantern[hanging=false,waterlogged=false]");
        c.set(8, FLOOR + 14, -21, "lantern[hanging=false,waterlogged=false]");
        for (int x = -12; x <= 12; x += 6) c.set(x, FLOOR + 17, -23, (x == 0 ? "yellow" : "red") + "_wall_banner[facing=south]");
        // the land round it
        c.island(foot, 64, "grass_block[snowy=false]", "dirt", "stone", "andesite", "cobblestone", 16);
        int[][] trees = {{-48, -14}, {-50, 12}, {-44, 32}, {47, -20}, {50, 6}, {44, 30}, {-26, 40}, {22, 41}, {-34, -38}, {34, -36}, {-52, -2}, {53, -6}};
        for (int[] t : trees) {
            if (!foot.in(t[0], t[1]) || !c.get(t[0], FLOOR, t[1]).startsWith("grass")) continue;
            if (c.r.nextBoolean()) c.spruce(t[0], FLOOR + 1, t[1], 9 + c.r.nextInt(4), false);
            else c.tree(t[0], FLOOR + 1, t[1], 5 + c.r.nextInt(2), "oak_log", "oak", false);
        }
        // a path from the bridge, lantern posts, hay and barrels by the gate
        for (int z = 35; z <= 50; z++)
            for (int x = -2; x <= 2; x++) if (c.get(x, FLOOR, z).startsWith("grass")) c.set(x, FLOOR, z, c.pick("dirt_path", "dirt_path", "coarse_dirt", "gravel"));
        for (int z : new int[]{38, 44})
            for (int s : new int[]{-4, 4}) {
                c.set(s, FLOOR + 1, z, "cobblestone_wall");
                c.set(s, FLOOR + 2, z, "dark_oak_fence");
                c.lanternOn(s, FLOOR + 3, z, false);
            }
        c.set(7, FLOOR + 1, 36, "hay_block[axis=y]");
        c.set(8, FLOOR + 1, 36, "hay_block[axis=x]");
        c.set(7, FLOOR + 2, 36, "hay_block[axis=z]");
        c.set(-7, FLOOR + 1, 36, "barrel[facing=up,open=false]");
        c.set(-8, FLOOR + 1, 37, "barrel[facing=up,open=false]");
        c.meadow((x, z) -> Math.abs(x) <= 40 && Math.abs(z) <= 29, 64, 22, "short_grass", "short_grass", "fern", "poppy", "dandelion", "oxeye_daisy", "azure_bluet");
        c.cage(fight, 34, FLOOR + 1);
    }

    // =================================================================================================== 2. sakura

    static void sakura(C c) {
        Shape fight = (x, z) -> {
            int ax = Math.abs(x), az = Math.abs(z);
            if (ax > 29 || az > 19) return false;
            if (ax > 22 && az > 12) return Math.hypot(ax - 22, az - 12) <= 7;
            return true;
        };
        Shape foot = blob(c, 62, 52, 0.07);
        // floor: grass and moss, a raked gravel circle in the middle, a stepping-stone path, cherry petals
        for (int x = -30; x <= 30; x++)
            for (int z = -20; z <= 20; z++) {
                if (!fight.in(x, z)) continue;
                double d = Math.hypot(x, z);
                String b = c.w("grass_block[snowy=false]", 6, "moss_block", 3);
                if (d <= 9) b = (Math.round(d) % 3 == 0 && d > 2) ? "smooth_stone" : "gravel";
                if (d > 9 && d <= 10) b = "mossy_cobblestone";
                if (z == 0 && Math.abs(x) > 10 && Math.floorMod(x, 2) == 0) b = "polished_andesite";
                c.set(x, FLOOR, z, b);
                for (int y = FLOOR - 3; y < FLOOR; y++) c.set(x, y, z, "dirt");
                if ((b.startsWith("grass") || b.startsWith("moss")) && c.r.nextInt(5) == 0)
                    c.set(x, FLOOR + 1, z, "pink_petals[facing=" + c.pick("north", "south", "east", "west") + ",flower_amount=" + (1 + c.r.nextInt(4)) + "]");
            }
        spawnMarks(c, -14, 14, "polished_andesite");
        // the low garden wall (you see the garden over it): mossy stone, slate cap, stone lanterns every few blocks
        for (int x = -31; x <= 31; x++)
            for (int z = -21; z <= 21; z++) {
                if (!c.edge(fight, x, z)) continue;
                for (int y = FLOOR - 3; y <= FLOOR + 1; y++) c.set(x, y, z, y == FLOOR + 1 ? c.w("mossy_stone_bricks", 3, "stone_bricks", 2) : "stone_bricks");
                c.set(x, FLOOR + 2, z, C.slab("deepslate_tile", false));
            }
        int n = 0;
        for (int x = -31; x <= 31; x++)
            for (int z = -21; z <= 21; z++) {
                if (!c.edge(fight, x, z) || Math.floorMod(x * 7 + z * 3, 9) != 0) continue;
                if (n++ % 2 != 0) continue;
                c.set(x, FLOOR + 2, z, "polished_andesite");
                c.lanternOn(x, FLOOR + 3, z, false);
                c.set(x, FLOOR + 4, z, C.slab("stone_brick", false));
            }
        // the island
        c.island(foot, 66, "grass_block[snowy=false]", "dirt", "stone", "tuff", "mossy_cobblestone", 15);
        // pond in the north with a red arched bridge, lily pads, rocks
        Shape pond = (x, z) -> Math.pow((x + 6) / 26.0, 2) + Math.pow((z + 33) / 8.0, 2) + (c.noise(x, z, 5) - 0.5) * 0.35 <= 1;
        for (int x = -34; x <= 22; x++)
            for (int z = -44; z <= -23; z++) {
                if (!pond.in(x, z) || fight.in(x, z) || c.edge(fight, x, z)) continue;
                c.set(x, FLOOR - 2, z, c.pick("clay", "gravel", "mud"));
                c.set(x, FLOOR - 1, z, "water[level=0]");
                c.set(x, FLOOR, z, "water[level=0]");
                if (c.r.nextInt(14) == 0) c.set(x, FLOOR + 1, z, "lily_pad");
            }
        for (int x = -34; x <= 22; x++)
            for (int z = -44; z <= -23; z++) {
                if (pond.in(x, z) || !c.get(x, FLOOR, z).startsWith("grass")) continue;
                boolean shore = pond.in(x + 1, z) || pond.in(x - 1, z) || pond.in(x, z + 1) || pond.in(x, z - 1);
                if (shore && c.r.nextInt(3) == 0) c.set(x, FLOOR, z, c.pick("mossy_cobblestone", "stone", "andesite"));
                if (shore && c.r.nextInt(9) == 0) c.set(x, FLOOR + 1, z, c.pick("mossy_cobblestone", "andesite"));
            }
        for (int z = -42; z <= -24; z++) {
            int y = FLOOR + 1 + (int) Math.round(2.6 * Math.sin(Math.PI * (z + 42) / 18.0));
            for (int x = -9; x <= -3; x++) {
                boolean rail = x == -9 || x == -3;
                c.set(x, y, z, rail ? C.log("stripped_mangrove_log", "z") : "mangrove_planks");
                if (rail) {
                    c.set(x, y + 1, z, "mangrove_fence");
                    if (Math.floorMod(z, 6) == 0) c.lanternOn(x, y + 2, z, false);
                }
            }
        }
        // the pagoda (five storeys) in the north-east
        pagoda(c, 36, -34);
        // the temple hall in the south
        int hz0 = 27, hz1 = 39;
        c.fill(-15, FLOOR + 1, hz0, 15, FLOOR + 2, hz1, "stone_bricks");
        for (int x = -15; x <= 15; x++) {
            c.set(x, FLOOR + 2, hz0, C.stairs("stone_brick", "north", false));
            c.set(x, FLOOR + 1, hz0 - 1, C.stairs("stone_brick", "north", false));
        }
        for (int x = -13; x <= 13; x++)
            for (int z = hz0 + 1; z <= hz1 - 1; z++) {
                boolean wall = Math.abs(x) == 13 || z == hz1 - 1 || z == hz0 + 3;
                for (int y = FLOOR + 3; y <= FLOOR + 9; y++) {
                    if (wall) c.set(x, y, z, Math.floorMod(x, 4) == 1 || Math.abs(x) == 13 || y == FLOOR + 9 ? C.log("dark_oak_log", "y") : (y == FLOOR + 6 ? "dark_oak_planks" : "white_terracotta"));
                }
            }
        for (int x = -13; x <= 13; x += 2) for (int y = FLOOR + 3; y <= FLOOR + 9; y++) c.set(x, y, hz0 + 1, C.log("stripped_mangrove_log", "y"));
        for (int x = -12; x <= 12; x += 4) c.hang(x, FLOOR + 8, hz0 + 2, false);
        hipRoof(c, -16, hz0 - 2, 16, hz1 + 2, FLOOR + 10, "deepslate_tile", "dark_oak_planks");
        // torii gates at the two ends, behind the spawns
        for (int s : new int[]{-1, 1}) torii(c, s * 41, 0);
        // cherry trees round the garden (canopies lean over the wall), bamboo groves, azaleas
        int[][] cherries = {{-37, -14}, {-40, 12}, {-34, 26}, {37, 14}, {40, -8}, {30, 28}, {-22, 30}, {21, -27}, {-44, -2}, {46, 2}, {-28, -44}, {12, -46}, {-50, 22}, {50, -22}};
        for (int[] t : cherries) if (c.get(t[0], FLOOR, t[1]).startsWith("grass") && c.air(t[0], FLOOR + 1, t[1]))
            c.tree(t[0], FLOOR + 1, t[1], 5 + c.r.nextInt(3), "cherry_log", "cherry", true);
        for (int i = 0; i < 70; i++) {
            int x = c.r.nextInt(26) + 30, z = c.r.nextInt(20) - 50;
            if (i % 2 == 0) x = -x;
            if (!c.get(x, FLOOR, z).startsWith("grass") || !c.air(x, FLOOR + 1, z)) continue;
            int h = 4 + c.r.nextInt(6);
            for (int y = 1; y <= h; y++) c.set(x, FLOOR + y, z, "bamboo[age=1,leaves=" + (y > h - 2 ? "large" : y > h - 4 ? "small" : "none") + ",stage=0]");
        }
        c.meadow((x, z) -> fight.in(x, z) || c.edge(fight, x, z), 66, 18, "short_grass", "fern", "azalea", "flowering_azalea", "lily_of_the_valley", "allium",
                "pink_petals[facing=north,flower_amount=4]", "pink_petals[facing=east,flower_amount=2]");
        c.cage(fight, 33, FLOOR + 3);
    }

    /** A hipped roof over a rectangle: slate stairs stepping in from every side, a ridge on top. */
    static void hipRoof(C c, int x0, int z0, int x1, int z1, int y0, String mat, String under) {
        for (int i = 0; ; i++) {
            int ax = x0 + i, bx = x1 - i, az = z0 + i, bz = z1 - i;
            if (ax > bx || az > bz) break;
            int y = y0 + i;
            for (int x = ax; x <= bx; x++)
                for (int z = az; z <= bz; z++) {
                    boolean onEdge = x == ax || x == bx || z == az || z == bz;
                    if (!onEdge) continue;
                    String f = z == az ? "south" : z == bz ? "north" : x == ax ? "east" : "west";
                    if ((x == ax || x == bx) && (z == az || z == bz)) {
                        c.set(x, y, z, C.stairs(mat, f, false).replace("shape=straight", "shape=outer_" + (x == ax ^ z == az ? "left" : "right")));
                        if (i == 0) c.set(x, y + 1, z, C.slab(mat, false));
                    } else c.set(x, y, z, C.stairs(mat, f, false));
                    if (i > 0) c.set(x, y - 1, z, under);
                }
            if (ax == bx || az == bz) {
                for (int x = ax; x <= bx; x++) for (int z = az; z <= bz; z++) c.set(x, y + 1, z, C.slab(mat, false));
                break;
            }
        }
    }

    static void pagoda(C c, int cx, int cz) {
        c.fill(cx - 6, FLOOR + 1, cz - 6, cx + 6, FLOOR + 1, cz + 6, "stone_bricks");
        int y = FLOOR + 2;
        int[] half = {4, 4, 3, 3, 2};
        for (int t = 0; t < half.length; t++) {
            int h = half[t];
            int storey = t == 0 ? 5 : 4;
            for (int x = cx - h; x <= cx + h; x++)
                for (int z = cz - h; z <= cz + h; z++) {
                    boolean shell = Math.abs(x - cx) == h || Math.abs(z - cz) == h;
                    for (int yy = y; yy < y + storey; yy++) {
                        if (!shell) {
                            c.set(x, yy, z, "dark_oak_planks");
                            continue;
                        }
                        boolean corner = Math.abs(x - cx) == h && Math.abs(z - cz) == h;
                        c.set(x, yy, z, corner ? C.log("stripped_mangrove_log", "y") : (yy == y + storey - 1 ? "dark_oak_planks" : (Math.floorMod(x + z, 2) == 0 ? "white_terracotta" : "dark_oak_planks")));
                    }
                }
            y += storey;
            // eaves: a ring two blocks out, corners turned up
            int e = h + 2;
            for (int x = cx - e; x <= cx + e; x++)
                for (int z = cz - e; z <= cz + e; z++) {
                    int dx = Math.abs(x - cx), dz = Math.abs(z - cz);
                    if (Math.max(dx, dz) > e || Math.max(dx, dz) <= h) {
                        if (Math.max(dx, dz) <= h) c.set(x, y, z, "deepslate_tiles");
                        continue;
                    }
                    String f = C.card(cx - x, cz - z);
                    if (dx == e && dz == e) c.set(x, y + 1, z, C.slab("deepslate_tile", false));
                    else c.set(x, y, z, Math.max(dx, dz) == e ? C.stairs("deepslate_tile", f, false) : "deepslate_tiles");
                }
            for (int s1 : new int[]{-1, 1}) for (int s2 : new int[]{-1, 1}) c.hang(cx + s1 * (h + 1), y - 1, cz + s2 * (h + 1), false);
            y += 1;
        }
        for (int i = 0; i < 5; i++) c.set(cx, y + i, cz, i == 4 ? "gold_block" : "end_rod[facing=up]");
    }

    static void torii(C c, int x, int z) {
        for (int s : new int[]{-4, 4}) {
            c.set(x, FLOOR + 1, z + s, "stone_bricks");
            for (int y = FLOOR + 2; y <= FLOOR + 9; y++) c.set(x, y, z + s, C.log("stripped_mangrove_log", "y"));
        }
        for (int dz = -5; dz <= 5; dz++) c.set(x, FLOOR + 7, z + dz, "mangrove_planks");
        for (int dz = -6; dz <= 6; dz++) c.set(x, FLOOR + 10, z + dz, Math.abs(dz) == 6 ? C.slab("polished_blackstone", false) : "polished_blackstone");
        for (int dz = -5; dz <= 5; dz++) c.set(x, FLOOR + 9, z + dz, Math.abs(dz) <= 4 && Math.abs(dz) != 4 ? "mangrove_planks" : c.get(x, FLOOR + 9, z + dz));
        c.set(x, FLOOR + 8, z, "mangrove_planks");
        c.hang(x, FLOOR + 6, z - 2, false);
        c.hang(x, FLOOR + 6, z + 2, false);
    }

    // =================================================================================================== 3. nether

    static void nether(C c) {
        Shape fight = (x, z) -> Math.abs(x) <= 30 && Math.abs(z) <= 19 && Math.abs(x) + Math.abs(z) <= 43;
        Shape foot = blob(c, 60, 50, 0.12);
        for (int x = -31; x <= 31; x++)
            for (int z = -20; z <= 20; z++) {
                if (!fight.in(x, z)) continue;
                double d = Math.hypot(x, z);
                String b = c.w("polished_blackstone_bricks", 10, "cracked_polished_blackstone_bricks", 3, "polished_blackstone", 2);
                if (Math.floorMod(x, 6) == 0 || Math.floorMod(z, 6) == 0) b = "nether_bricks";
                if (d <= 7) b = d <= 1.5 ? "chiseled_polished_blackstone" : d > 6 ? "gilded_blackstone" : (Math.floorMod((int) Math.floor(Math.atan2(z, x) * 4 / Math.PI), 2) == 0 ? "red_nether_bricks" : "nether_bricks");
                c.set(x, FLOOR, z, b);
                for (int y = FLOOR - 3; y < FLOOR; y++) c.set(x, y, z, "blackstone");
            }
        spawnMarks(c, -14, 14, "chiseled_polished_blackstone");
        // the parapet: blackstone with a nether-brick railing
        for (int x = -32; x <= 32; x++)
            for (int z = -21; z <= 21; z++) {
                if (!c.edge(fight, x, z)) continue;
                for (int y = FLOOR - 3; y <= FLOOR + 1; y++) c.set(x, y, z, y == FLOOR + 1 ? "polished_blackstone_bricks" : "blackstone");
                c.set(x, FLOOR + 2, z, "nether_brick_fence");
                if (Math.floorMod(x + 2 * z, 8) == 0) {
                    c.set(x, FLOOR + 2, z, "polished_blackstone_bricks");
                    c.lanternOn(x, FLOOR + 3, z, true);
                }
            }
        // the lava moat round the parapet
        for (int x = -42; x <= 42; x++)
            for (int z = -31; z <= 31; z++) {
                if (fight.in(x, z) || c.edge(fight, x, z)) continue;
                int dx = Math.abs(x) - 30, dz = Math.abs(z) - 19, dd = Math.abs(x) + Math.abs(z) - 43;
                int out = Math.max(Math.max(dx, dz), dd);
                if (out >= 3 && out <= 6) {
                    c.set(x, FLOOR - 2, z, "magma_block");
                    c.set(x, FLOOR - 1, z, "lava[level=0]");
                    c.set(x, FLOOR - 0, z, out == 3 || out == 6 ? "blackstone" : "lava[level=0]");
                    if (out == 3 || out == 6) c.set(x, FLOOR - 0, z, "polished_blackstone_bricks");
                } else if (out == 2 || out == 7) for (int y = FLOOR - 3; y <= FLOOR; y++) c.set(x, y, z, "polished_blackstone_bricks");
            }
        c.island(foot, 64, "netherrack", "netherrack", "blackstone", "basalt[axis=y]", "magma_block", 18);
        // crimson growth on the outer ground
        for (int x = -64; x <= 64; x++)
            for (int z = -64; z <= 64; z++) {
                if (!c.get(x, FLOOR, z).equals("netherrack")) continue;
                double v = c.noise(x, z, 7);
                if (v > 0.58) c.set(x, FLOOR, z, "crimson_nylium");
                else if (v < 0.2) c.set(x, FLOOR, z, "soul_soil");
                if (c.get(x, FLOOR, z).equals("crimson_nylium") && c.r.nextInt(5) == 0)
                    c.set(x, FLOOR + 1, z, c.pick("crimson_roots", "crimson_roots", "crimson_fungus", "nether_sprouts"));
            }
        // four fortress towers with lava windows, bridges between them over the long sides
        int[][] towers = {{-38, -26}, {38, -26}, {-38, 26}, {38, 26}};
        for (int[] t : towers) {
            int tx = t[0], tz = t[1];
            for (int x = tx - 5; x <= tx + 5; x++)
                for (int z = tz - 5; z <= tz + 5; z++) {
                    boolean edgeX = Math.abs(x - tx) == 5, edgeZ = Math.abs(z - tz) == 5;
                    for (int y = FLOOR - 10; y <= FLOOR + 22; y++) {
                        String b = c.w("polished_blackstone_bricks", 8, "cracked_polished_blackstone_bricks", 2, "blackstone", 1);
                        if ((edgeX && edgeZ)) b = C.log("basalt", "y");
                        if ((edgeX || edgeZ) && !(edgeX && edgeZ) && Math.floorMod((edgeX ? z : x) - (edgeX ? tz : tx), 3) == 0 && y >= FLOOR + 6 && y <= FLOOR + 18 && Math.floorMod(y, 6) < 3)
                            b = "shroomlight";
                        c.set(x, y, z, b);
                    }
                }
            for (int x = tx - 6; x <= tx + 6; x++)
                for (int z = tz - 6; z <= tz + 6; z++) {
                    boolean ring = Math.abs(x - tx) == 6 || Math.abs(z - tz) == 6;
                    c.set(x, FLOOR + 23, z, ring ? "nether_bricks" : "red_nether_bricks");
                    if (ring && Math.floorMod(x + z, 2) == 0) c.set(x, FLOOR + 24, z, "nether_bricks");
                    else if (ring) c.set(x, FLOOR + 24, z, "nether_brick_fence");
                }
            c.fill(tx - 1, FLOOR + 24, tz - 1, tx + 1, FLOOR + 24, tz + 1, "magma_block");
            c.set(tx, FLOOR + 25, tz, "shroomlight");
            for (int x = tx - 4; x <= tx + 4; x++) for (int z = tz - 4; z <= tz + 4; z++) if (Math.max(Math.abs(x - tx), Math.abs(z - tz)) == 4 && Math.floorMod(x + z, 4) == 0)
                c.set(x, FLOOR + 25, z, "nether_brick_fence");
        }
        for (int s : new int[]{-1, 1}) {
            int z = s * 26;
            for (int x = -32; x <= 32; x++) {
                int arch = (int) Math.round(6 * Math.sqrt(Math.max(0, 1 - Math.pow(x / 32.0, 2))));
                for (int dz = -2; dz <= 2; dz++) {
                    c.set(x, FLOOR + 18, z + dz, Math.abs(dz) == 2 ? "nether_bricks" : "red_nether_bricks");
                    if (Math.abs(dz) == 2) c.set(x, FLOOR + 19, z + dz, "nether_brick_fence");
                    for (int y = FLOOR + 17; y > FLOOR + 17 - (int) (8 - arch * 1.2); y--) if (Math.abs(dz) <= 2) c.set(x, y, z + dz, "nether_bricks");
                }
                if (Math.floorMod(x, 8) == 0) for (int y = FLOOR - 6; y <= FLOOR + 17; y++) for (int dz = -1; dz <= 1; dz++) c.set(x, y, z + dz, "nether_bricks");
                if (Math.floorMod(x, 8) == 4) c.hang(x, FLOOR + 17 - (int) (8 - arch * 1.2), z, true);
            }
        }
        // the gates behind the spawns: dark doorways between basalt columns, braziers on top
        for (int s : new int[]{-1, 1}) {
            int x0 = s * 40;
            for (int z = -9; z <= 9; z++)
                for (int y = FLOOR - 6; y <= FLOOR + 16; y++)
                    for (int dx = 0; dx <= 2; dx++) {
                        int x = x0 + s * dx;
                        boolean door = Math.abs(z) <= 3 && y > FLOOR && y <= FLOOR + 7 + (Math.abs(z) <= 1 ? 2 : Math.abs(z) == 2 ? 1 : 0);
                        String b = door ? (dx == 2 ? "black_concrete" : "air") : Math.abs(z) == 5 || Math.abs(z) == 9 ? C.log("polished_basalt", "y") : c.w("polished_blackstone_bricks", 6, "cracked_polished_blackstone_bricks", 2);
                        if (b.equals("air")) c.clear(x, y, z);
                        else c.set(x, y, z, b);
                    }
            for (int z : new int[]{-9, -5, 5, 9}) {
                c.set(x0 + s, FLOOR + 17, z, "magma_block");
                c.set(x0 + s, FLOOR + 18, z, "shroomlight");
            }
            for (int z = -2; z <= 2; z++) c.set(x0 - s, FLOOR + 12, z, "crying_obsidian");
            c.set(x0 - s, FLOOR + 13, 0, "gilded_blackstone");
            for (int y = FLOOR + 1; y <= FLOOR + 6; y++) for (int z = -3; z <= 3; z++) if (c.air(x0, y, z)) c.set(x0, y, z, "iron_bars");
        }
        // basalt spikes and nether wart growth on the land, glowstone under the island
        for (int i = 0; i < 26; i++) {
            int x = c.r.nextInt(120) - 60, z = c.r.nextInt(100) - 50;
            if (!c.get(x, FLOOR, z).matches("netherrack|crimson_nylium|soul_soil") || Math.abs(x) < 44 && Math.abs(z) < 33) continue;
            int h = 3 + c.r.nextInt(7);
            for (int y = 1; y <= h; y++) c.set(x, FLOOR + y, z, y == h ? "magma_block" : C.log("basalt", "y"));
            if (c.r.nextBoolean()) for (int y = 1; y <= h / 2; y++) c.set(x + 1, FLOOR + y, z, "nether_wart_block");
        }
        for (int x = -60; x <= 60; x += 3)
            for (int z = -50; z <= 50; z += 3) {
                if (c.r.nextInt(6) != 0) continue;
                for (int y = FLOOR - 1; y > FLOOR - 30; y--) {
                    if (!c.air(x, y, z)) continue;
                    if (!c.air(x, y + 1, z)) c.set(x, y, z, "glowstone");
                    break;
                }
            }
        c.cage(fight, 33, FLOOR + 2);
    }

    // =================================================================================================== 4. frozen

    static void frozen(C c) {
        Shape fight = ellipse(31.5, 21.5);
        Shape foot = blob(c, 62, 52, 0.08);
        for (int x = -32; x <= 32; x++)
            for (int z = -22; z <= 22; z++) {
                if (!fight.in(x, z)) continue;
                double e = Math.sqrt(x * x / (31.5 * 31.5) + z * z / (21.5 * 21.5));
                double d = Math.hypot(x, z);
                String b = c.w("snow_block", 12, "calcite", 2);
                if (e > 0.9) b = "polished_diorite";
                else if (Math.abs(e - 0.6) < 0.03) b = "light_blue_terracotta";
                // a six-armed snowflake in the middle
                double a = Math.atan2(z, x);
                double arm = Math.abs(Math.sin(3 * a));
                if (d <= 8 && (arm < 0.12 * 8 / Math.max(d, 1) || d <= 1.5)) b = d <= 1.5 ? "light_blue_concrete" : "light_blue_terracotta";
                if (d <= 8.6 && d > 7.6) b = "calcite";
                c.set(x, FLOOR, z, b);
                for (int y = FLOOR - 3; y < FLOOR; y++) c.set(x, y, z, "packed_ice");
            }
        spawnMarks(c, -14, 14, "light_blue_concrete");
        // a low wall of ice, snow on top
        for (int x = -33; x <= 33; x++)
            for (int z = -23; z <= 23; z++) {
                if (!c.edge(fight, x, z)) continue;
                for (int y = FLOOR - 3; y <= FLOOR + 1; y++) c.set(x, y, z, y == FLOOR + 1 ? "packed_ice" : "polished_diorite");
                c.set(x, FLOOR + 2, z, "snow[layers=3]");
                if (Math.floorMod(x * 5 + z, 11) == 0) {
                    c.set(x, FLOOR + 2, z, "blue_ice");
                    c.lanternOn(x, FLOOR + 3, z, true);
                }
            }
        c.island(foot, 66, "snow_block", "dirt", "stone", "packed_ice", "ice", 16);
        // snow layers on the land
        for (int x = -66; x <= 66; x++)
            for (int z = -66; z <= 66; z++)
                if (c.get(x, FLOOR, z).equals("snow_block") && !fight.in(x, z) && c.air(x, FLOOR + 1, z) && c.r.nextInt(3) == 0)
                    c.set(x, FLOOR + 1, z, "snow[layers=" + (1 + c.r.nextInt(2)) + "]");
        // the ice palace in the north: a hall, four towers with glass spires, a tall middle spire
        for (int x = -18; x <= 18; x++)
            for (int z = -46; z <= -30; z++) {
                boolean shell = Math.abs(x) == 18 || z == -46 || z == -30;
                for (int y = FLOOR - 2; y <= FLOOR + 14; y++) {
                    if (!shell && y > FLOOR && y < FLOOR + 14) continue;
                    String b = y <= FLOOR + 1 ? "polished_diorite" : c.w("packed_ice", 6, "blue_ice", 1);
                    if (z == -30 && Math.floorMod(x, 4) == 2 && y >= FLOOR + 4 && y <= FLOOR + 10) b = "light_blue_stained_glass";
                    if (z == -30 && Math.floorMod(x, 4) == 0) b = "quartz_pillar[axis=y]";
                    c.set(x, y, z, b);
                }
            }
        for (int x = -19; x <= 19; x++) for (int z = -47; z <= -29; z++) if (Math.abs(x) == 19 || z == -47 || z == -29) {
            c.set(x, FLOOR + 15, z, C.slab("smooth_quartz", false));
            if (Math.floorMod(x + z, 2) == 0) c.set(x, FLOOR + 15, z, "quartz_bricks");
        }
        int[][] spires = {{-18, -46, 4}, {18, -46, 4}, {-18, -30, 4}, {18, -30, 4}, {0, -38, 6}};
        for (int[] sp : spires) {
            int sx = sp[0], sz = sp[1], rad = sp[2];
            int top = FLOOR + (rad == 6 ? 30 : 22);
            c.cylinder(sx, sz, rad - 0.5, FLOOR - 2, top, () -> c.w("packed_ice", 5, "blue_ice", 1));
            for (int y = FLOOR + 6; y < top; y += 6) for (double a = 0; a < Math.PI * 2; a += Math.PI / 3) {
                int x = (int) Math.floor(sx + Math.cos(a) * (rad - 0.6)), z = (int) Math.floor(sz + Math.sin(a) * (rad - 0.6));
                c.set(x, y, z, "sea_lantern");
            }
            // tapering glass spire
            int y = top + 1;
            for (double rr = rad + 0.5; rr > 0.4; rr -= 0.45, y++)
                for (int x = sx - rad - 1; x <= sx + rad + 1; x++)
                    for (int z = sz - rad - 1; z <= sz + rad + 1; z++) {
                        double d = Math.hypot(x - sx, z - sz);
                        if (d <= rr) c.set(x, y, z, d > rr - 1 ? "light_blue_stained_glass" : "blue_ice");
                    }
            for (int i = 0; i < 4; i++) c.set(sx, y + i, sz, i == 3 ? "sea_lantern" : "end_rod[facing=up]");
        }
        // frozen lake in the south with ice spikes
        Shape lake = (x, z) -> Math.pow(x / 30.0, 2) + Math.pow((z - 38) / 9.0, 2) + (c.noise(x, z, 6) - 0.5) * 0.4 <= 1;
        for (int x = -32; x <= 32; x++)
            for (int z = 26; z <= 50; z++) {
                if (!lake.in(x, z) || !foot.in(x, z)) continue;
                c.set(x, FLOOR, z, c.w("ice", 5, "packed_ice", 1));
                c.clear(x, FLOOR + 1, z);
                c.set(x, FLOOR - 1, z, "water[level=0]");
            }
        for (int i = 0; i < 18; i++) {
            int x = c.r.nextInt(110) - 55, z = c.r.nextInt(90) - 45;
            if (Math.abs(x) < 38 && Math.abs(z) < 27 || !foot.in(x, z)) continue;
            int h = 4 + c.r.nextInt(12);
            for (int y = 1; y <= h; y++) {
                c.set(x, FLOOR + y, z, "packed_ice");
                if (y < h * 0.4) for (int[] d : new int[][]{{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) c.set(x + d[0], FLOOR + y, z + d[1], "packed_ice");
            }
        }
        // snowy spruce forest round the edges, lantern posts
        for (int i = 0; i < 46; i++) {
            int x = c.r.nextInt(124) - 62, z = c.r.nextInt(104) - 52;
            if (Math.abs(x) < 40 && Math.abs(z) < 28 || Math.abs(x) < 22 && z < -26 || lake.in(x, z)) continue;
            if (!c.get(x, FLOOR, z).equals("snow_block") || !foot.in(x + 2, z) || !foot.in(x - 2, z)) continue;
            c.clear(x, FLOOR + 1, z);
            c.spruce(x, FLOOR + 1, z, 6 + c.r.nextInt(7), true);
        }
        for (int s : new int[]{-1, 1})
            for (int z : new int[]{-8, 8}) {
                int x = s * 37;
                c.clear(x, FLOOR + 1, z);
                c.set(x, FLOOR + 1, z, "polished_diorite");
                c.set(x, FLOOR + 2, z, "spruce_fence");
                c.set(x, FLOOR + 3, z, "spruce_fence");
                c.lanternOn(x, FLOOR + 4, z, true);
            }
        c.cage(fight, 34, FLOOR + 2);
    }

    // =================================================================================================== 5. colosseum

    static void colosseum(C c) {
        double rx = 32.5, rz = 22.5;
        Shape fight = ellipse(rx, rz);
        Shape foot = blob(c, 66, 56, 0.05);
        for (int x = -33; x <= 33; x++)
            for (int z = -23; z <= 23; z++) {
                if (!fight.in(x, z)) continue;
                double d = Math.hypot(x, z);
                String b = c.r.nextInt(9) == 0 ? "red_sand" : "sand";
                if (d <= 5.5) b = d > 4.5 ? "cut_red_sandstone" : d <= 1.5 ? "chiseled_red_sandstone" : "smooth_sandstone";
                c.set(x, FLOOR, z, b);
                for (int y = FLOOR - 3; y < FLOOR; y++) c.set(x, y, z, "sandstone");
            }
        spawnMarks(c, -14, 14, "smooth_red_sandstone");
        // e = elliptic "distance": 1 at the arena edge; the building is laid out in rings of it
        double unit = 1.0 / rz;
        for (int x = -66; x <= 66; x++)
            for (int z = -56; z <= 56; z++) {
                if (fight.in(x, z)) continue;
                double e = Math.sqrt(x * x / (rx * rx) + z * z / (rz * rz));
                double ring = (e - 1) / unit; // blocks out from the arena (along the short axis)
                if (ring > 21) continue;
                String towards = C.card(-x, -z), away = C.opp(towards);
                if (ring <= 3) {
                    // the podium wall: smooth sandstone, a cut cornice, red banners
                    for (int y = FLOOR - 3; y <= FLOOR + 4; y++) c.set(x, y, z, y == FLOOR + 4 ? "cut_sandstone" : y == FLOOR + 1 ? "chiseled_sandstone" : "smooth_sandstone");
                    if (ring <= 1 && c.edge(fight, x, z)) c.set(x, FLOOR + 5, z, C.slab("smooth_sandstone", false));
                } else if (ring <= 15) {
                    // the stands: one step up each block out
                    int tier = (int) Math.round(ring - 3);
                    int y = FLOOR + 4 + tier;
                    for (int yy = FLOOR - 3; yy < y; yy++) c.set(x, yy, z, yy < FLOOR + 3 ? "sandstone" : "smooth_sandstone");
                    double ang = Math.toDegrees(Math.atan2(z, x));
                    boolean aisle = Math.floorMod((int) Math.round(ang), 30) < 3;
                    c.set(x, y, z, aisle ? C.stairs("sandstone", away, false) : C.stairs(tier % 4 == 0 ? "smooth_red_sandstone" : "smooth_sandstone", away, false));
                } else if (ring <= 17) {
                    // the gallery round the top of the stands
                    for (int yy = FLOOR - 3; yy <= FLOOR + 16; yy++) c.set(x, yy, z, yy == FLOOR + 16 ? "cut_sandstone" : "smooth_sandstone");
                } else {
                    // the outer facade: three storeys of arches between columns, an attic on top
                    double ang = Math.atan2(z / rz, x / rx);
                    double per = ang * 26 / Math.PI;
                    double frac = per - Math.floor(per);
                    boolean column = frac < 0.28;
                    for (int yy = FLOOR - 3; yy <= FLOOR + 27; yy++) {
                        int storey = (yy - FLOOR) / 8;
                        int inStorey = (yy - FLOOR) % 8;
                        String b;
                        if (yy <= FLOOR) b = "sandstone";
                        else if (yy >= FLOOR + 24) b = yy == FLOOR + 27 ? "cut_sandstone" : (yy == FLOOR + 25 && Math.floorMod((int) Math.round(per * 2), 3) == 0 ? "air" : "smooth_sandstone");
                        else if (inStorey == 0) b = "cut_sandstone";
                        else if (column) b = inStorey == 7 ? "chiseled_sandstone" : "quartz_pillar[axis=y]";
                        else if (ring > 19.5) b = inStorey >= 6 ? "smooth_sandstone" : "air";
                        else b = inStorey >= 6 ? "smooth_sandstone" : (storey == 0 ? "sandstone" : "air");
                        if (b.equals("air")) c.clear(x, yy, z);
                        else c.set(x, yy, z, b);
                    }
                    if (!column && ring > 20 && Math.floorMod((int) Math.round(per), 2) == 0 && c.r.nextInt(4) == 0) c.lanternOn(x, FLOOR + 1, z, false);
                }
            }
        // banners on the podium wall
        for (double a = 0; a < Math.PI * 2; a += Math.PI / 14) {
            int x = (int) Math.round(Math.cos(a) * (rx + 0.6)), z = (int) Math.round(Math.sin(a) * (rz + 0.6));
            if (Math.abs(z) <= 2) continue;
            if (!c.edge(fight, x, z)) continue;
            String f = C.card(-x, -z);
            int bx = x - (f.equals("east") ? -1 : f.equals("west") ? 1 : 0) * 0, bz = z;
            int ix = x + (f.equals("east") ? 1 : f.equals("west") ? -1 : 0), iz = z + (f.equals("south") ? 1 : f.equals("north") ? -1 : 0);
            if (fight.in(ix, iz)) c.set(ix, FLOOR + 3, iz, (Math.floorMod((int) Math.round(a * 10), 2) == 0 ? "red" : "yellow") + "_wall_banner[facing=" + f + "]");
        }
        // the emperor's box on the north side: purple canopy on columns
        for (int x = -6; x <= 6; x++) {
            for (int z = -27; z >= -30; z--) {
                for (int y = FLOOR + 5; y <= FLOOR + 7; y++) c.set(x, y, z, "smooth_sandstone");
                c.set(x, FLOOR + 8, z, "purple_carpet");
                c.set(x, FLOOR + 13, z, "purple_wool");
            }
            c.set(x, FLOOR + 8, -26, C.slab("smooth_sandstone", false));
            c.set(x, FLOOR + 13, -26, C.slab("cut_sandstone", false));
        }
        for (int x : new int[]{-6, -2, 2, 6}) for (int y = FLOOR + 8; y <= FLOOR + 12; y++) c.set(x, y, -26, "quartz_pillar[axis=y]");
        for (int x : new int[]{-4, 0, 4}) c.set(x, FLOOR + 12, -25, "purple_wall_banner[facing=south]");
        c.set(0, FLOOR + 9, -29, "gold_block");
        // gladiator gates (behind the spawns) and the two monumental entrances outside
        for (int s : new int[]{-1, 1}) {
            for (int z = -2; z <= 2; z++)
                for (int y = FLOOR + 1; y <= FLOOR + 3 + (Math.abs(z) <= 1 ? 1 : 0); y++) {
                    int x = s * 33;
                    while (!c.edge(fight, x, z) && Math.abs(x) > 30) x -= s;
                    c.set(x, y, z, "iron_bars");
                }
            int x0 = s * 58;
            for (int dx = -2; dx <= 6; dx++)
                for (int z = -9; z <= 9; z++)
                    for (int y = FLOOR - 3; y <= FLOOR + 30; y++) {
                        int x = x0 + s * dx;
                        boolean arch = Math.abs(z) <= 4 && y > FLOOR && y <= FLOOR + 12 + (int) Math.round(Math.sqrt(Math.max(0, 16 - z * z)) * 0.9);
                        boolean col = (Math.abs(z) == 6 || Math.abs(z) == 8) && dx == 6 && y > FLOOR && y < FLOOR + 22;
                        String b;
                        if (arch) b = "air";
                        else if (col) b = "quartz_pillar[axis=y]";
                        else if (dx == 6 && (Math.abs(z) == 7 || Math.abs(z) == 9) && y > FLOOR && y < FLOOR + 22) b = "air";
                        else if (y >= FLOOR + 22 && y <= FLOOR + 23) b = "cut_sandstone";
                        else if (y >= FLOOR + 24 && y <= FLOOR + 27 && dx == 6 && Math.abs(z) <= 5) b = y == FLOOR + 25 && Math.abs(z) <= 4 ? "gold_block" : "smooth_sandstone";
                        else if (y > FLOOR + 27) b = dx == 6 && Math.abs(z) <= 2 && y <= FLOOR + 29 ? "chiseled_sandstone" : "air";
                        else b = dx == 6 ? "smooth_sandstone" : "sandstone";
                        if (dx < 6 && y > FLOOR + 21) b = y <= FLOOR + 23 ? "cut_sandstone" : "air";
                        if (b.equals("air")) c.clear(x, y, z);
                        else c.set(x, y, z, b);
                    }
            for (int z : new int[]{-3, 3}) c.set(x0 + s * 7, FLOOR + 18, z, "red_wall_banner[facing=" + (s < 0 ? "west" : "east") + "]");
            for (int dx = 7; dx <= 18; dx++) for (int z = -3; z <= 3; z++) if (foot.in(x0 + s * dx, z)) c.set(x0 + s * dx, FLOOR, z, Math.abs(z) == 3 ? "cut_sandstone" : "smooth_sandstone");
        }
        c.island(foot, 70, "grass_block[snowy=false]", "dirt", "sandstone", "stone", "terracotta", 14);
        // a ring road of stone, cypresses and braziers round the building
        for (int x = -70; x <= 70; x++)
            for (int z = -70; z <= 70; z++) {
                double e = Math.sqrt(x * x / (rx * rx) + z * z / (rz * rz));
                double ring = (e - 1) / unit;
                if (ring > 21 && ring <= 24 && c.get(x, FLOOR, z).startsWith("grass")) c.set(x, FLOOR, z, c.w("smooth_sandstone", 5, "sandstone", 2, "gravel", 1));
            }
        for (double a = 0; a < Math.PI * 2; a += Math.PI / 10) {
            int x = (int) Math.round(Math.cos(a) * (rx + 26 * unit * rx)), z = (int) Math.round(Math.sin(a) * (rz + 26));
            if (!c.get(x, FLOOR, z).startsWith("grass")) continue;
            if (Math.abs(z) < 10) continue;
            int h = 7 + c.r.nextInt(4);
            for (int y = 1; y <= h; y++) {
                c.set(x, FLOOR + y, z, y < 3 ? C.log("spruce_log", "y") : C.leaves("dark_oak"));
                if (y >= 3 && y < h - 1) for (int[] d : new int[][]{{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) c.setIfAir(x + d[0], FLOOR + y, z + d[1], C.leaves("dark_oak"));
            }
        }
        c.meadow((x, z) -> Math.sqrt(x * x / (rx * rx) + z * z / (rz * rz)) < 1 + 25 * unit, 70, 15, "short_grass", "short_grass", "poppy", "dandelion", "fern");
        c.cage(fight, 36, FLOOR + 5);
    }

    // =================================================================================================== sumo 1: sky platform

    static void sky(C c) {
        // the platform: quartz, a gold ring, sky-blue rays, a chiseled rim
        for (int x = -8; x <= 8; x++)
            for (int z = -8; z <= 8; z++) {
                int d2 = x * x + z * z;
                if (d2 > SUMO_R2) continue;
                double d = Math.sqrt(d2);
                String b = "smooth_quartz";
                if (d > 6.6) b = "chiseled_quartz_block";
                else if (d > 3.4 && d <= 4.3) b = "gold_block";
                else if (d <= 1.2) b = "light_blue_concrete";
                else if (d <= 3.4 && (x == 0 || z == 0)) b = "quartz_bricks";
                else if ((Math.abs(x) == Math.abs(z)) && d > 4.3) b = "light_blue_concrete";
                c.set(x, FLOOR, z, b);
                c.set(x, FLOOR - 1, z, "quartz_bricks");
            }
        // underneath: a rock that thins out to a crystal point (well inside the rim: nothing to land on)
        for (int y = FLOOR - 2; y >= FLOOR - 22; y--) {
            double rad = 6.6 * Math.pow((y - (FLOOR - 23)) / 21.0, 0.8);
            for (int x = -8; x <= 8; x++)
                for (int z = -8; z <= 8; z++) {
                    double d = Math.hypot(x, z) + c.noise(x * 3 + y, z * 3, 3) * 1.4;
                    if (d > rad) continue;
                    String b = c.w("stone", 6, "andesite", 3, "calcite", 2, "raw_gold_block", 1);
                    if (y < FLOOR - 16) b = c.w("amethyst_block", 3, "calcite", 1);
                    c.set(x, y, z, b);
                }
        }
        c.set(0, FLOOR - 23, 0, "amethyst_cluster[facing=down,waterlogged=false]");
        // four crystal obelisks on their own floating rocks, out of reach
        for (int sx : new int[]{-1, 1})
            for (int sz : new int[]{-1, 1}) {
                int ox = sx * 12, oz = sz * 12;
                for (int y = FLOOR - 12; y <= FLOOR - 8; y++) {
                    double rad = 2.6 - (FLOOR - 8 - y) * 0.45;
                    c.cylinder(ox, oz, rad, y, y, () -> c.w("stone", 3, "calcite", 2, "andesite", 1));
                }
                for (int y = FLOOR - 7; y <= FLOOR + 10; y++) {
                    c.set(ox, y, oz, y % 4 == 0 ? "gold_block" : "amethyst_block");
                    if (y < FLOOR + 6) for (int[] d : new int[][]{{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) c.set(ox + d[0], y, oz + d[1], "quartz_pillar[axis=y]");
                }
                for (int[] d : new int[][]{{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) c.set(ox + d[0], FLOOR + 6, oz + d[1], C.slab("smooth_quartz", false));
                c.set(ox, FLOOR + 11, oz, "sea_lantern");
                c.set(ox, FLOOR + 12, oz, "end_rod[facing=up]");
            }
        // a ring of glass and gold floating high above, like a halo
        for (double a = 0; a < Math.PI * 2; a += Math.PI / 48) {
            int x = (int) Math.round(Math.cos(a) * 10), z = (int) Math.round(Math.sin(a) * 10);
            c.set(x, FLOOR + 14, z, Math.floorMod((int) Math.round(a * 48 / Math.PI), 6) == 0 ? "gold_block" : "white_stained_glass");
        }
        // little floating islands with trees, below the platform
        int[][] isles = {{20, -6, -14}, {-19, 9, -12}, {6, 22, -18}, {-8, -22, -16}, {26, 18, -24}, {-27, -15, -22}};
        for (int[] is : isles) {
            int ix = is[0], iz = is[1], iy = FLOOR + is[2];
            for (int dy = 0; dy <= 5; dy++) {
                double rad = 4.2 - dy * 0.75;
                for (int x = ix - 5; x <= ix + 5; x++)
                    for (int z = iz - 5; z <= iz + 5; z++)
                        if (Math.hypot(x - ix, z - iz) + c.noise(x, z, 2) <= rad) c.set(x, iy - dy, z, dy == 0 ? "grass_block[snowy=false]" : c.pick("dirt", "stone", "stone"));
            }
            if (c.r.nextBoolean()) c.tree(ix, iy + 1, iz, 4, "birch_log", "birch", false);
            else c.tree(ix, iy + 1, iz, 4, "cherry_log", "cherry", false);
        }
        // clouds below and around
        for (int i = 0; i < 16; i++) {
            double a = c.r.nextDouble() * Math.PI * 2, dist = 16 + c.r.nextInt(26);
            int cx = (int) (Math.cos(a) * dist), cz = (int) (Math.sin(a) * dist), cy = FLOOR - 10 - c.r.nextInt(18);
            if (i % 5 == 0) cy = FLOOR + 18 + c.r.nextInt(8);
            int lx = 4 + c.r.nextInt(6), lz = 3 + c.r.nextInt(4);
            for (int x = -lx; x <= lx; x++)
                for (int z = -lz; z <= lz; z++)
                    for (int y = 0; y <= 2; y++)
                        if (x * x / (double) (lx * lx) + z * z / (double) (lz * lz) + (y - 0.6) * (y - 0.6) / 2.2 + c.noise(cx + x, cz + z, 2) * 0.35 <= 1)
                            c.set(cx + x, cy + y, cz + z, y == 0 ? "white_concrete" : "white_wool");
        }
        clearRim(c);
    }

    // =================================================================================================== sumo 2: imperial dojo

    static void dojo(C c) {
        // the floor: bamboo mat in the middle, a red ring, spruce boards, a dark oak rim
        for (int x = -8; x <= 8; x++)
            for (int z = -8; z <= 8; z++) {
                int d2 = x * x + z * z;
                if (d2 > SUMO_R2) continue;
                double d = Math.sqrt(d2);
                String b = Math.floorMod(x, 2) == 0 ? "spruce_planks" : "stripped_spruce_wood[axis=x]";
                if (d > 6.6) b = "dark_oak_planks";
                else if (d > 3.6 && d <= 4.4) b = "mangrove_planks";
                else if (d <= 3.6) b = "bamboo_mosaic";
                c.set(x, FLOOR, z, b);
                c.set(x, FLOOR - 1, z, "dark_oak_planks");
            }
        // under the floor: beams and a stone foundation narrowing down, lanterns hanging under it
        for (int y = FLOOR - 2; y >= FLOOR - 9; y--) {
            double rad = y >= FLOOR - 3 ? 6.4 : 6.0 - (FLOOR - 3 - y) * 0.7;
            for (int x = -8; x <= 8; x++)
                for (int z = -8; z <= 8; z++) {
                    double d = Math.hypot(x, z);
                    if (d > rad) continue;
                    c.set(x, y, z, y >= FLOOR - 3 ? (d > rad - 1 ? C.log("stripped_dark_oak_log", "y") : "dark_oak_planks") : c.w("stone_bricks", 4, "mossy_stone_bricks", 1, "cracked_stone_bricks", 1));
                }
        }
        for (double a = 0; a < Math.PI * 2; a += Math.PI / 4) c.hang((int) Math.round(Math.cos(a) * 4.5), FLOOR - 4, (int) Math.round(Math.sin(a) * 4.5), false);
        // the lower terrace (far below the rim) the pillars stand on, with cherry trees and stone lanterns
        int ty = FLOOR - 9;
        for (int x = -20; x <= 20; x++)
            for (int z = -20; z <= 20; z++) {
                double d = Math.hypot(x, z) + c.noise(x, z, 4) * 1.5;
                if (d > 18.5 || d < 6.5) continue;
                c.set(x, ty, z, d < 14 ? c.w("stone_bricks", 3, "mossy_stone_bricks", 1) : "grass_block[snowy=false]");
                for (int y = ty - 1; y >= ty - 1 - (int) ((19 - d) * 0.7); y--) c.set(x, y, z, c.pick("stone", "stone", "andesite", "dirt"));
            }
        for (int x = -20; x <= 20; x++)
            for (int z = -20; z <= 20; z++) {
                double d = Math.hypot(x, z);
                if (d <= 18.5 && d >= 6.5 && c.get(x, ty, z).startsWith("grass") && c.air(x, ty + 1, z) && c.r.nextInt(4) == 0)
                    c.set(x, ty + 1, z, c.pick("short_grass", "fern", "pink_petals[facing=north,flower_amount=3]", "azalea"));
            }
        for (double a = Math.PI / 8; a < Math.PI * 2; a += Math.PI / 2) {
            int x = (int) Math.round(Math.cos(a) * 16), z = (int) Math.round(Math.sin(a) * 16);
            c.tree(x, ty + 1, z, 5, "cherry_log", "cherry", true);
        }
        // eight red pillars round the floor (well past the rim) up to the roof beams
        int beam = FLOOR + 9;
        List<int[]> pillars = new ArrayList<>();
        for (int i = 0; i < 8; i++) {
            double a = Math.PI / 8 + i * Math.PI / 4;
            int x = (int) Math.round(Math.cos(a) * 12), z = (int) Math.round(Math.sin(a) * 12);
            pillars.add(new int[]{x, z});
            c.set(x, ty, z, "chiseled_stone_bricks");
            for (int y = ty + 1; y < beam; y++) c.set(x, y, z, C.log("stripped_mangrove_log", "y"));
        }
        // beams joining the pillars, and the roof
        for (int i = 0; i < 8; i++) {
            int[] p = pillars.get(i), q = pillars.get((i + 1) % 8);
            int steps = Math.max(Math.abs(q[0] - p[0]), Math.abs(q[1] - p[1]));
            for (int s = 0; s <= steps; s++) {
                int x = p[0] + Math.round((q[0] - p[0]) * s / (float) steps), z = p[1] + Math.round((q[1] - p[1]) * s / (float) steps);
                c.set(x, beam, z, "dark_oak_planks");
                if (s == steps / 2) c.hang(x, beam - 1, z, false);
            }
        }
        for (int[] p : pillars) {
            String f = C.card(p[0], p[1]);
            int bx = p[0] + (f.equals("east") ? 1 : f.equals("west") ? -1 : 0), bz = p[1] + (f.equals("south") ? 1 : f.equals("north") ? -1 : 0);
            c.set(bx, beam - 2, bz, "red_wall_banner[facing=" + f + "]");
        }
        hipRoof(c, -15, -15, 15, 15, beam + 1, "deepslate_tile", "dark_oak_planks");
        // upturned corners
        for (int sx : new int[]{-1, 1}) for (int sz : new int[]{-1, 1}) {
            c.set(sx * 16, beam + 1, sz * 16, C.slab("deepslate_tile", false));
            c.set(sx * 16, beam, sz * 16, "red_wall_banner[facing=" + (sz < 0 ? "north" : "south") + "]");
            c.clear(sx * 16, beam, sz * 16);
        }
        for (int x = -15; x <= 15; x++) for (int z = -15; z <= 15; z++) if (c.air(x, beam, z) && Math.max(Math.abs(x), Math.abs(z)) <= 13 && Math.hypot(x, z) > 11.5) c.set(x, beam, z, "dark_oak_planks");
        c.set(0, beam + 17, 0, "gold_block");
        // a torii floating in front of each spawn's back, out of reach
        for (int s : new int[]{-1, 1}) {
            int x = s * 24;
            for (int dz : new int[]{-4, 4}) for (int y = FLOOR - 6; y <= FLOOR + 6; y++) c.set(x, y, dz, C.log("stripped_mangrove_log", "y"));
            for (int dz = -6; dz <= 6; dz++) c.set(x, FLOOR + 7, dz, "polished_blackstone");
            for (int dz = -5; dz <= 5; dz++) c.set(x, FLOOR + 4, dz, "mangrove_planks");
            for (int y = FLOOR - 10; y <= FLOOR - 7; y++) {
                double rad = 3 - (FLOOR - 7 - y) * 0.7;
                for (int dz : new int[]{-4, 4}) c.cylinder(x, dz, rad, y, y, () -> c.pick("stone", "mossy_cobblestone", "andesite"));
            }
            c.hang(x, FLOOR + 3, 0, false);
        }
        clearRim(c);
    }

    /**
     * Sumo safety: no solid block from 4 under the floor to 3 over it anywhere off the platform within 10 blocks of
     * the middle - a player knocked off cannot land on anything, and the AI sees the edge where it is. (The dojo's
     * pillars stand at 12: bare posts, nothing on them to stand on.)
     */
    static void clearRim(C c) {
        for (int x = -10; x <= 10; x++)
            for (int z = -10; z <= 10; z++) {
                if (x * x + z * z <= SUMO_R2 || x * x + z * z > 100) continue;
                for (int y = FLOOR - 4; y <= FLOOR + 3; y++) c.clear(x, y, z);
            }
    }
}
