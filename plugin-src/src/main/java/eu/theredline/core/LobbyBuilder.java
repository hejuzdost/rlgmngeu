package eu.theredline.core;

import org.bukkit.Bukkit;
import org.bukkit.ChunkSnapshot;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.TreeType;
import org.bukkit.World;
import org.bukkit.block.data.BlockData;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

/**
 * The spawn: floating forest islands connected by wooden rope bridges.
 * A big central island (spawn plaza, fountain, logo board, little houses) and eight islands
 * around it, one per attraction, plus small decorative islets and clouds. Built once by code (VERSION).
 *
 * Map (x = east, z = south, ground at y=100):
 *   centre (0,0) spawn + logo board north     TTT north (0,-82)       BedWars NE (58,-58)
 *   Mystery Crate east (82,0)                Hall of Fame SE (58,58)  PvP colosseum south (0,82)
 *   fishing pond SW (-58,58)                 Survival/Skyblock west (-82,0)   Casino NW (-58,-58)
 */
public final class LobbyBuilder {
    public static final int VERSION = 9;
    public static final int Y = 100;
    public static final int RING = 82, DIAG = 58;
    public static final int[] TTT = {0, -RING}, BW = {DIAG, -DIAG}, CRATE = {RING, 0}, FAME = {DIAG, DIAG},
            ARENA = {0, RING}, POND = {-DIAG, DIAG}, SURV = {-RING, 0}, CASINO = {-DIAG, -DIAG};
    /** Centre z of the PvP colosseum (x = 0). */
    public static final int ARENA_Z = RING;
    /** The logo board on the north side of the spawn plaza: 7x4 item frames facing south. */
    public static final int BOARD_X0 = -3, BOARD_Y0 = Y + 4, BOARD_Z = -14;
    static final char BUILT = 'b';

    // ---------------------------------------------------------------- layout shared with Npcs and Lobby

    /** Island radius by centre (the bridges arrive at 72 % of it). */
    public static double radius(int[] c) {
        if (c == TTT || c == POND) return 22;
        if (c == BW || c == CASINO) return 20;
        if (c == CRATE) return 17;
        if (c == FAME) return 25;
        if (c == SURV) return 24;
        return 20;
    }

    /** Unit vector from the spawn out to an island. */
    public static double[] dir(int[] c) {
        double d = Math.hypot(c[0], c[1]);
        return new double[]{c[0] / d, c[1] / d};
    }

    /** The plaza where the bridge arrives on an island (its NPC stands in the middle). */
    public static double[] plaza(int[] c) {
        double[] u = dir(c);
        double shift = radius(c) * 0.72 - 7.5;
        return new double[]{c[0] - u[0] * shift, c[1] - u[1] * shift};
    }

    /** Slime launch pad (3x3 centred on x,z) that flies you to (tx,tz). */
    public record Pad(int x, int z, double tx, double tz, String name) {}

    public static final List<Pad> PADS = new ArrayList<>();
    /** Where each NPC stands. */
    public static final Map<String, double[]> SPOTS = new java.util.LinkedHashMap<>();
    /** The tile in the casino doorway: walking onto it enters the casino. */
    public static final int[] CASINO_DOOR;

    static {
        SPOTS.put("selector", new double[]{-2.5, 4.5});
        SPOTS.put("wardrobe", new double[]{3.5, 4.5});
        SPOTS.put("blockparty", new double[]{-3.5, -8.5});
        SPOTS.put("parkour", new double[]{4.5, -8.5});
        SPOTS.put("pvp", new double[]{3.5, 22.5});
        SPOTS.put("tycoon", new double[]{-5.5, 1.5});
        for (int[] c : new int[][]{TTT, BW, CASINO}) {
            double[] p = plaza(c);
            SPOTS.put(c == TTT ? "ttt" : c == BW ? "bw" : "casino", new double[]{Math.floor(p[0]) + 0.5, Math.floor(p[1]) + 0.5});
        }
        double[] s = plaza(SURV);
        SPOTS.put("survival", new double[]{Math.floor(s[0]) + 0.5, -2.5});
        SPOTS.put("skyblock", new double[]{Math.floor(s[0]) + 0.5, 3.5});
        SPOTS.put("fisher", new double[]{POND[0] + 11.5, POND[1] - 10.5});

        // pads on the spawn island, beside each path, and one back to the spawn on every island
        Object[][] out = {{CRATE, -1, "crate"}, {FAME, 1, "fame"}, {POND, 1, "pond"}, {SURV, 1, "survival"}, {CASINO, -1, "casino"}, {BW, 1, "bw"}};
        for (Object[] o : out) {
            int[] c = (int[]) o[0];
            int side = (int) o[1];
            double[] u = dir(c), p = plaza(c);
            double px = u[0] * 14 - u[1] * 3.5 * side, pz = u[1] * 14 + u[0] * 3.5 * side;
            double tx = p[0] - u[0] * 4, tz = p[1] - u[1] * 4;
            if (c == POND) { tx = POND[0] + 11.5; tz = POND[1] - 8.5; }
            PADS.add(new Pad((int) Math.round(px), (int) Math.round(pz), tx, tz, (String) o[2]));
        }
        double[] tp = plaza(TTT);
        PADS.add(new Pad(-12, -13, tp[0], tp[1] + 4, "ttt"));
        PADS.add(new Pad(4, 14, 0.5, ARENA_Z - 26.5, "pvp"));
        Object[][] back = {{TTT}, {BW}, {FAME}, {CASINO}, {CRATE}, {POND}, {SURV}};
        for (Object[] o : back) {
            int[] c = (int[]) o[0];
            double[] u = dir(c), p = plaza(c);
            double px, pz;
            if (c == SURV) { px = p[0] + u[0] * 5; pz = p[1]; }
            else if (c == CRATE) { px = c[0] - 12; pz = 5; }
            else if (c == POND) { px = POND[0] + 14; pz = POND[1] - 2; }
            else { px = p[0] - u[1] * 4.5; pz = p[1] + u[0] * 4.5; }
            PADS.add(new Pad((int) Math.round(px), (int) Math.round(pz), u[0] * 9 + 0.5, u[1] * 9 + 0.5, "spawn"));
        }
        double[] cs = plaza(CASINO), cu = dir(CASINO);
        CASINO_DOOR = new int[]{(int) Math.floor(cs[0] + cu[0] * 6.5), (int) Math.floor(cs[1] + cu[1] * 6.5)};
    }

    private final World w;
    private final Random rnd = new Random(2026);
    private final Map<String, BlockData> cache = new HashMap<>();
    private final Map<Long, Integer> tops = new HashMap<>();
    /** Rectangles (x1,z1,x2,z2) where no trees or plants go. */
    private final List<int[]> clear = new ArrayList<>();
    /** Bridge centre lines (x1,z1,x2,z2): keep trees off them too. */
    private final List<double[]> lines = new ArrayList<>();
    private final List<int[]> trunks = new ArrayList<>();
    private final java.util.Set<Long> deck = new java.util.HashSet<>();

    private LobbyBuilder(World w) {
        this.w = w;
    }

    /** Builds the islands if this world doesn't have the current version yet. */
    public static void ensure(Plugin plugin, World w) {
        NamespacedKey key = new NamespacedKey(plugin, "village_version");
        Integer v = w.getPersistentDataContainer().get(key, PersistentDataType.INTEGER);
        if (v != null && v == VERSION) return;
        long t = System.currentTimeMillis();
        LobbyBuilder b = new LobbyBuilder(w);
        b.clearOld();
        b.build();
        w.getPersistentDataContainer().set(key, PersistentDataType.INTEGER, VERSION);
        w.save();
        plugin.getLogger().info("Built the floating island lobby in " + (System.currentTimeMillis() - t) + " ms");
    }

    /** Top-down picture of the spawn (for /redline map), using each block's map colour with height shading. */
    public static void renderMap(World w, java.io.File out, int half, int scale) throws java.io.IOException {
        renderMap(w, out, half, scale, 0, 0);
    }

    public static void renderMap(World w, java.io.File out, int half, int scale, int cx, int cz) throws java.io.IOException {
        int n = half * 2 + 1;
        java.awt.image.BufferedImage img = new java.awt.image.BufferedImage(n * scale, n * scale, java.awt.image.BufferedImage.TYPE_INT_RGB);
        int[] prev = new int[n];
        for (int z = -half; z <= half; z++) {
            for (int x = -half; x <= half; x++) {
                org.bukkit.block.Block b = w.getHighestBlockAt(cx + x, cz + z, org.bukkit.HeightMap.WORLD_SURFACE);
                int rgb = 0x14161e;
                if (!b.getType().isAir()) {
                    org.bukkit.Color c = b.getBlockData().getMapColor();
                    double shade = b.getY() > prev[x + half] ? 1.12 : b.getY() < prev[x + half] ? 0.86 : 1.0;
                    rgb = (Math.min(255, (int) (c.getRed() * shade)) << 16) | (Math.min(255, (int) (c.getGreen() * shade)) << 8) | Math.min(255, (int) (c.getBlue() * shade));
                    prev[x + half] = b.getY();
                }
                for (int i = 0; i < scale; i++) for (int j = 0; j < scale; j++) img.setRGB((x + half) * scale + i, (z + half) * scale + j, rgb);
            }
        }
        javax.imageio.ImageIO.write(img, "png", out);
    }

    // ---------------------------------------------------------------- helpers

    private BlockData bd(String s) {
        return cache.computeIfAbsent(s, k -> Bukkit.createBlockData(k.contains(":") ? k : "minecraft:" + k));
    }

    private void set(int x, int y, int z, String s) {
        w.getBlockAt(x, y, z).setBlockData(bd(s), false);
    }

    private void fill(int x1, int y1, int z1, int x2, int y2, int z2, String s) {
        BlockData d = bd(s);
        for (int x = Math.min(x1, x2); x <= Math.max(x1, x2); x++)
            for (int y = Math.min(y1, y2); y <= Math.max(y1, y2); y++)
                for (int z = Math.min(z1, z2); z <= Math.max(z1, z2); z++)
                    w.getBlockAt(x, y, z).setBlockData(d, false);
    }

    private static long key(int x, int z) {
        return ((long) x << 32) ^ (z & 0xffffffffL);
    }

    private int top(int x, int z) {
        return tops.getOrDefault(key(x, z), Integer.MIN_VALUE);
    }

    private boolean land(int x, int z) {
        return tops.containsKey(key(x, z));
    }

    private String pick(String... o) {
        return o[rnd.nextInt(o.length)];
    }

    /** Keeps trees and plants out of this rectangle. */
    private void mark(int x1, int z1, int x2, int z2, char c) {
        clear.add(new int[]{Math.min(x1, x2), Math.min(z1, z2), Math.max(x1, x2), Math.max(z1, z2)});
    }

    private boolean free(int x, int z) {
        for (int[] r : clear) if (x >= r[0] && x <= r[2] && z >= r[1] && z <= r[3]) return false;
        for (double[] l : lines) if (segDist(x, z, l) < 4.5) return false;
        return true;
    }

    private static double segDist(double px, double pz, double[] l) {
        double dx = l[2] - l[0], dz = l[3] - l[1], len2 = dx * dx + dz * dz;
        double t = len2 == 0 ? 0 : Math.max(0, Math.min(1, ((px - l[0]) * dx + (pz - l[1]) * dz) / len2));
        return Math.hypot(px - (l[0] + t * dx), pz - (l[1] + t * dz));
    }

    /** Levels a column to y=Y with this surface block. */
    private void flatten(int x, int z, String surface) {
        int t = top(x, z);
        if (t == Integer.MIN_VALUE) {
            set(x, Y - 1, z, "dirt");
        } else {
            if (t > Y) fill(x, Y + 1, z, x, t, z, "air");
            if (t < Y) fill(x, t, z, x, Y - 1, z, "dirt");
        }
        set(x, Y, z, surface);
        tops.put(key(x, z), Y);
    }

    private void disc(int cx, int cz, double r, java.util.function.BiFunction<Integer, Double, String> surface) {
        for (int x = (int) (cx - r - 1); x <= cx + r + 1; x++)
            for (int z = (int) (cz - r - 1); z <= cz + r + 1; z++) {
                double d = Math.hypot(x - cx, z - cz);
                if (d <= r) {
                    flatten(x, z, surface.apply(x + z * 31, d));
                    fill(x, Y + 1, z, x, Y + 20, z, "air");
                }
            }
        mark((int) (cx - r - 1), (int) (cz - r - 1), (int) (cx + r + 1), (int) (cz + r + 1), BUILT);
    }

    // ---------------------------------------------------------------- clearing

    /** Wipes everything the old spawn left behind (skips empty chunk sections, so it is quick). */
    private void clearOld() {
        int minY = w.getMinHeight();
        BlockData air = bd("air");
        for (int cx = -11; cx <= 10; cx++)
            for (int cz = -11; cz <= 11; cz++) {
                ChunkSnapshot snap = w.getChunkAt(cx, cz).getChunkSnapshot();
                for (int sec = (40 - minY) >> 4; sec <= (190 - minY) >> 4; sec++) {
                    if (snap.isSectionEmpty(sec)) continue;
                    int y0 = minY + (sec << 4);
                    for (int x = 0; x < 16; x++) for (int z = 0; z < 16; z++) for (int y = y0; y < y0 + 16; y++)
                        if (!snap.getBlockType(x, y, z).isAir()) w.getBlockAt((cx << 4) + x, y, (cz << 4) + z).setBlockData(air, false);
                }
            }
    }

    // ---------------------------------------------------------------- islands

    /** A floating island: grass on top, a tapering rocky underside with roots hanging below. */
    private void island(int cx, int cz, double R, int topY) {
        double p1 = rnd.nextDouble() * 6.28, p2 = rnd.nextDouble() * 6.28, p3 = rnd.nextDouble() * 6.28;
        for (int x = (int) (cx - R * 1.3); x <= cx + R * 1.3; x++) {
            for (int z = (int) (cz - R * 1.3); z <= cz + R * 1.3; z++) {
                double dx = x - cx, dz = z - cz, d = Math.hypot(dx, dz), a = Math.atan2(dz, dx);
                double r = R * (1 + 0.15 * Math.sin(3 * a + p1) + 0.07 * Math.sin(7 * a + p2));
                if (d > r) continue;
                double e = d / r;
                int bump = e < 0.5 ? 0 : (int) Math.round(1.3 * Math.sin(x * 0.23 + p1) * Math.cos(z * 0.19 + p2));
                int t = topY + bump - (e > 0.93 ? 1 : 0);
                int depth = (int) (3 + Math.pow(1 - e, 0.75) * R * 0.95 + 2.5 * Math.sin(x * 0.31 + p3) * Math.cos(z * 0.27));
                for (int k = 0; k <= depth; k++) {
                    String s;
                    if (k == 0) s = rnd.nextInt(14) == 0 ? "moss_block" : rnd.nextInt(18) == 0 ? "podzol" : "grass_block";
                    else if (k <= 3) s = rnd.nextInt(6) == 0 ? "coarse_dirt" : "dirt";
                    else if (k > depth - 3) s = pick("tuff", "deepslate", "cobbled_deepslate");
                    else s = rnd.nextInt(5) == 0 ? "andesite" : rnd.nextInt(9) == 0 ? "mossy_cobblestone" : "stone";
                    set(x, t - k, z, s);
                }
                if (rnd.nextInt(5) == 0) set(x, t - depth - 1, z, rnd.nextBoolean() ? "hanging_roots" : "cave_vines[berries=" + (rnd.nextInt(4) == 0) + "]");
                tops.put(key(x, z), t);
            }
        }
    }

    /** Trees and plants on an island, away from paths, plazas and buildings. */
    private void forest(int cx, int cz, double R, int count) {
        TreeType[] types = {TreeType.REDWOOD, TreeType.REDWOOD, TreeType.TALL_REDWOOD, TreeType.TREE, TreeType.TREE, TreeType.BIRCH, TreeType.BIG_TREE, TreeType.AZALEA};
        int planted = 0;
        for (int tries = 0; tries < count * 6 && planted < count; tries++) {
            double a = rnd.nextDouble() * Math.PI * 2, d = Math.sqrt(rnd.nextDouble()) * R;
            int x = cx + (int) Math.round(Math.cos(a) * d), z = cz + (int) Math.round(Math.sin(a) * d);
            if (!land(x, z) || !free(x, z)) continue;
            boolean near = false;
            for (int[] t : trunks) if (Math.abs(t[0] - x) < 4 && Math.abs(t[1] - z) < 4) { near = true; break; }
            if (near) continue;
            int t = top(x, z);
            set(x, t, z, "grass_block");
            if (w.generateTree(new Location(w, x, t + 1, z), types[rnd.nextInt(types.length)])) {
                trunks.add(new int[]{x, z});
                planted++;
            }
        }
        // flowers, ferns, berries, mushrooms
        for (int x = (int) (cx - R * 1.2); x <= cx + R * 1.2; x++)
            for (int z = (int) (cz - R * 1.2); z <= cz + R * 1.2; z++) {
                if (!land(x, z) || !free(x, z) || rnd.nextInt(6) != 0) continue;
                int t = top(x, z);
                if (!w.getBlockAt(x, t + 1, z).getType().isAir()) continue;
                String g = w.getBlockAt(x, t, z).getType().name();
                if (!g.equals("GRASS_BLOCK") && !g.equals("PODZOL") && !g.equals("MOSS_BLOCK")) continue;
                set(x, t + 1, z, pick("short_grass", "short_grass", "fern", "short_grass", "poppy", "dandelion", "cornflower",
                        "oxeye_daisy", "azure_bluet", "red_tulip", "sweet_berry_bush[age=3]", "brown_mushroom", "lily_of_the_valley"));
            }
    }

    /** A dirt path on top of the terrain. */
    private void path(double x1, double z1, double x2, double z2, int half) {
        double len = Math.hypot(x2 - x1, z2 - z1);
        double nx = -(z2 - z1) / len, nz = (x2 - x1) / len;
        for (double t = 0; t <= len; t += 0.5)
            for (double o = -half; o <= half; o += 0.5) {
                int x = (int) Math.round(x1 + (x2 - x1) * t / len + nx * o), z = (int) Math.round(z1 + (z2 - z1) * t / len + nz * o);
                if (!land(x, z)) continue;
                int top = top(x, z);
                String cur = w.getBlockAt(x, top, z).getType().name();
                if (cur.equals("GRASS_BLOCK") || cur.equals("MOSS_BLOCK") || cur.equals("PODZOL") || cur.equals("DIRT")) {
                    set(x, top, z, rnd.nextInt(7) == 0 ? "coarse_dirt" : "dirt_path");
                    fill(x, top + 1, z, x, top + 4, z, "air");
                }
            }
        lines.add(new double[]{x1, z1, x2, z2});
    }

    /** A 3-wide wooden bridge that sags a little in the middle, with fence rails and lanterns. */
    private void bridge(double x1, double z1, double x2, double z2) {
        double len = Math.hypot(x2 - x1, z2 - z1), ux = (x2 - x1) / len, uz = (z2 - z1) / len, nx = -uz, nz = ux;
        String rail = Math.abs(ux) > Math.abs(uz) ? "spruce_fence[east=true,west=true]" : "spruce_fence[north=true,south=true]";
        String log = "stripped_spruce_log[axis=" + (Math.abs(ux) > Math.abs(uz) ? "x" : "z") + "]";
        for (double t = 0; t <= len; t += 0.35) {
            double feet = Y + 1 - 1.5 * Math.sin(Math.PI * t / len);
            double q = Math.round(feet * 2) / 2.0;
            int k = (int) Math.floor(q);
            boolean half = q - k > 0.25;
            boolean beam = ((int) t) % 6 == 0;
            for (double o = -2; o <= 2; o += 0.5) {
                int x = (int) Math.round(x1 + ux * t + nx * o), z = (int) Math.round(z1 + uz * t + nz * o);
                boolean edge = Math.abs(o) > 1.6;
                deck.add(key(x, z));
                set(x, k - 1, z, beam ? log : "spruce_planks");
                fill(x, k, z, x, k + 4, z, "air");
                if (edge) {
                    set(x, k, z, rail);
                    if (((int) t) % 9 == 4) {
                        set(x, k + 1, z, "spruce_fence");
                        set(x, k + 2, z, "lantern");
                    }
                } else if (half) {
                    set(x, k, z, "spruce_slab[type=bottom]");
                }
                if (beam && Math.abs(o) < 0.3) set(x, k - 2, z, "iron_chain");
            }
        }
        lines.add(new double[]{x1, z1, x2, z2});
    }

    /** Bridge from the central island to a satellite island (centre cx,cz, radius r). */
    private void link(int[] c, double r) {
        double d = Math.hypot(c[0], c[1]), ux = c[0] / d, uz = c[1] / d;
        bridge(ux * 27, uz * 27, c[0] - ux * (r * 0.72), c[1] - uz * (r * 0.72));
        if (c != TTT) path(ux * 11, uz * 11, ux * 28, uz * 28, 1);
    }

    /** A plaza on a satellite island, on the side facing the spawn. */
    private int[] plazaToward(int[] c, double r) {
        double[] pl = plaza(c);
        int px = (int) Math.floor(pl[0]), pz = (int) Math.floor(pl[1]);
        disc(px, pz, r, (h, dd) -> dd > r - 1 ? "polished_andesite" : h % 7 == 0 ? "mossy_stone_bricks" : h % 3 == 0 ? "cracked_stone_bricks" : "stone_bricks");
        return new int[]{px, pz};
    }

    private void lampPost(int x, int z) {
        set(x, Y + 1, z, "spruce_fence");
        set(x, Y + 2, z, "spruce_fence");
        set(x, Y + 3, z, "spruce_fence");
        set(x, Y + 4, z, "lantern");
    }

    // ---------------------------------------------------------------- the build

    private void build() {
        central();
        island(TTT[0], TTT[1], 22, Y);
        island(BW[0], BW[1], 20, Y);
        island(CRATE[0], CRATE[1], 17, Y);
        island(FAME[0], FAME[1], 25, Y);
        island(POND[0], POND[1], 22, Y);
        island(SURV[0], SURV[1], 24, Y);
        island(CASINO[0], CASINO[1], 20, Y);
        colosseum();
        islets();

        tttIsland();
        bedwarsIsland();
        monument(CRATE[0], CRATE[1]);
        hallOfFame();
        pondIsland();
        survivalIsland();
        casinoIsland();

        link(TTT, 22);
        link(BW, 20);
        link(CRATE, 17);
        link(FAME, 25);
        link(POND, 22);
        link(SURV, 24);
        link(CASINO, 20);
        bridge(0, 27, 0, ARENA_Z - 23);
        path(0, 11, 0, 28, 1);

        // waterfalls off the spawn island and a few of the others (between the bridges)
        waterfall(0, 0, 157.5);
        waterfall(0, 0, 337.5);
        waterfall(POND[0], POND[1], 180);
        waterfall(SURV[0], SURV[1], 200);
        waterfall(TTT[0], TTT[1], 250);
        waterfall(FAME[0], FAME[1], 20);
        pads();
        spots();
        forest(0, 0, 36, 40);
        for (int[] c : new int[][]{TTT, BW, CRATE, FAME, POND, SURV, CASINO}) forest(c[0], c[1], 24, 22);
        railings();
        clouds();
    }

    /** A spring by the edge of an island in direction {@code deg}, and a curtain of water down its cliff. */
    private void waterfall(int cx, int cz, double deg) {
        double a = Math.toRadians(deg), ux = Math.cos(a), uz = Math.sin(a), px = -uz, pz = ux;
        double t = 4;
        while (t < 60 && land((int) Math.round(cx + ux * (t + 1)), (int) Math.round(cz + uz * (t + 1)))) t++;
        for (int s = -1; s <= 1; s++) {
            for (double k = t - 2; k <= t; k++) {
                int x = (int) Math.round(cx + ux * k + px * s), z = (int) Math.round(cz + uz * k + pz * s);
                if (!land(x, z)) continue;
                int top = top(x, z);
                set(x, top, z, (Math.abs(s) == 1 && k == t - 2) ? "mossy_cobblestone" : "water");
                fill(x, top + 1, z, x, top + 3, z, "air");
            }
            int ox = (int) Math.round(cx + ux * (t + 1) + px * s), oz = (int) Math.round(cz + uz * (t + 1) + pz * s);
            for (int y = Y; y >= Y - 40; y--) if (w.getBlockAt(ox, y, oz).getType().isAir()) set(ox, y, oz, "water");
        }
        int mx = (int) Math.round(cx + ux * (t - 1)), mz = (int) Math.round(cz + uz * (t - 1));
        mark(mx - 3, mz - 3, mx + 3, mz + 3, BUILT);
    }

    /** 3x3 slime pads in the ground. */
    private void pads() {
        for (Pad p : PADS) {
            for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) {
                flatten(p.x() + dx, p.z() + dz, "slime_block");
                fill(p.x() + dx, Y + 1, p.z() + dz, p.x() + dx, Y + 4, p.z() + dz, "air");
            }
            for (int[] o : new int[][]{{-2, -2}, {2, -2}, {-2, 2}, {2, 2}}) set(p.x() + o[0], Y, p.z() + o[1], "lime_concrete");
            mark(p.x() - 2, p.z() - 2, p.x() + 2, p.z() + 2, BUILT);
        }
    }

    /** A small stone podium under every NPC. */
    private void spots() {
        for (double[] s : SPOTS.values()) {
            int x = (int) Math.floor(s[0]), z = (int) Math.floor(s[1]);
            for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) {
                flatten(x + dx, z + dz, dx == 0 && dz == 0 ? "chiseled_stone_bricks" : "polished_andesite");
                fill(x + dx, Y + 1, z + dz, x + dx, Y + 3, z + dz, "air");
            }
            mark(x - 2, z - 2, x + 2, z + 2, BUILT);
        }
    }

    /** Fences along every island edge (except where a bridge starts), so nobody walks off by accident. */
    private void railings() {
        java.util.Set<Long> fences = new java.util.HashSet<>();
        List<int[]> spots = new ArrayList<>();
        int[][] n4 = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
        for (Map.Entry<Long, Integer> e : tops.entrySet()) {
            int x = (int) (e.getKey() >> 32), z = (int) (long) e.getKey(), t = e.getValue();
            if (Math.abs(t - Y) > 2 || deck.contains(e.getKey())) continue;
            if (Math.hypot(x, z - ARENA_Z) < 24) continue;
            boolean rim = false;
            for (int[] o : n4) {
                long k = key(x + o[0], z + o[1]);
                if (!tops.containsKey(k) && !deck.contains(k)) { rim = true; break; }
            }
            if (!rim) continue;
            var b = w.getBlockAt(x, t + 1, z);
            if (!b.getType().isAir() && !b.isPassable()) continue;
            if (!w.getBlockAt(x, t, z).getType().isSolid()) continue;
            spots.add(new int[]{x, t + 1, z});
            fences.add(((long) x & 0xfffff) << 40 | ((long) (t + 1) & 0xfffff) << 20 | ((long) z & 0xfffff));
        }
        for (int[] s : spots) {
            StringBuilder st = new StringBuilder("spruce_fence[");
            String[] names = {"east", "west", "south", "north"};
            for (int i = 0; i < 4; i++) {
                long k = ((long) (s[0] + n4[i][0]) & 0xfffff) << 40 | ((long) s[1] & 0xfffff) << 20 | ((long) (s[2] + n4[i][1]) & 0xfffff);
                st.append(i > 0 ? "," : "").append(names[i]).append("=").append(fences.contains(k));
            }
            set(s[0], s[1], s[2], st.append("]").toString());
        }
    }

    private void central() {
        island(0, 0, 37, Y);
        // round plaza with a red ring and a fountain
        disc(0, 0, 11.5, (h, d) -> d > 10.5 ? "polished_andesite" : d > 7.6 && d < 8.6 ? "red_concrete"
                : h % 9 == 0 ? "mossy_stone_bricks" : h % 4 == 0 ? "cracked_stone_bricks" : "stone_bricks");
        for (int x = -3; x <= 3; x++) for (int z = -3; z <= 3; z++) {
            double d = Math.hypot(x, z);
            if (d <= 1.6) set(x, Y, z, "water");
            else if (d <= 2.7) set(x, Y + 1, z, "polished_andesite");
        }
        fill(0, Y, 0, 0, Y + 2, 0, "red_nether_bricks");
        set(0, Y + 3, 0, "lantern");
        // benches around the ring, lamps between the paths
        for (int k = 0; k < 8; k++) {
            double a = k * Math.PI / 4 + Math.PI / 8;
            int x = (int) Math.round(Math.cos(a) * 10), z = (int) Math.round(Math.sin(a) * 10);
            if (z < -8 && Math.abs(x) < 8) continue; // keep the board in view
            lampPost(x, z);
        }
        logoWall();
        // the north bridge is reached around both sides of the logo wall
        path(-8, -9, -2, -27, 1);
        path(8, -9, 2, -27, 1);
        // three little houses around the plaza
        house(15, 4, 22, 11, 'W', "spruce", 2, true);
        house(-22, -11, -15, -4, 'E', "dark_oak", 1, true);
        house(-11, 15, -4, 22, 'N', "mangrove", 2, false);
        // paths to every bridge
        for (int k = 0; k < 8; k++) {
            double a = k * Math.PI / 4;
            if (k == 6) continue; // north: the logo board
            path(Math.cos(a) * 11, Math.sin(a) * 11, Math.cos(a) * 28, Math.sin(a) * 28, 1);
        }
    }

    /** The big framed wall for the logo (item frames with map art are hung by LogoBoard). */
    private void logoWall() {
        int z = BOARD_Z - 1;
        mark(-8, z - 2, 8, z + 3, BUILT);
        for (int x = -6; x <= 6; x++) {
            fill(x, Y + 1, z, x, Y + 9, z, "polished_blackstone_bricks");
            set(x, Y + 10, z, x % 2 == 0 ? "polished_blackstone_brick_wall" : "air");
        }
        for (int x = -4; x <= 4; x++) {
            set(x, BOARD_Y0 - 1, z + 1, "polished_blackstone_brick_slab[type=top]");
            set(x, BOARD_Y0 + 4, z + 1, "polished_blackstone_brick_slab[type=bottom]");
        }
        for (int y = BOARD_Y0 - 1; y <= BOARD_Y0 + 4; y++) {
            set(-4, y, z + 1, "polished_blackstone_brick_wall");
            set(4, y, z + 1, "polished_blackstone_brick_wall");
        }
        fill(-6, Y + 9, z, 6, Y + 9, z, "red_concrete");
        for (int x : new int[]{-7, 7}) {
            fill(x, Y + 1, z, x, Y + 10, z, "red_nether_bricks");
            set(x, Y + 11, z, "gold_block");
            set(x, Y + 12, z, "lantern");
        }
        for (int x = -2; x <= 2; x++) set(x, Y + 1, z + 1, "red_carpet");
    }

    private void tttIsland() {
        int[] p = plazaToward(TTT, 7);
        // a dark little manor behind the plaza
        house(-6, -95, 6, -86, 'S', "deepslate_brick", 2, true);
        lampPost(p[0] - 5, p[1] + 3);
        lampPost(p[0] + 5, p[1] + 3);
        set(p[0] - 3, Y + 1, p[1] - 4, "carved_pumpkin[facing=south]");
        set(p[0] + 3, Y + 1, p[1] - 4, "jack_o_lantern[facing=south]");
        set(p[0] - 6, Y + 1, p[1], "cobweb");
    }

    private void bedwarsIsland() {
        int[] p = plazaToward(BW, 9);
        String[] colors = {"red", "blue", "lime", "yellow"};
        int[][] spots = {{-6, -6}, {6, -6}, {6, 6}, {-6, 6}};
        for (int i = 0; i < 4; i++) {
            int x = p[0] + spots[i][0], z = p[1] + spots[i][1];
            fill(x - 1, Y, z - 1, x + 1, Y, z + 1, colors[i] + "_concrete");
            set(x, Y + 1, z, colors[i] + "_bed[facing=south,part=foot]");
            set(x, Y + 1, z - 1, colors[i] + "_bed[facing=south,part=head]");
        }
        set(p[0], Y + 1, p[1] - 3, "end_stone");
        set(p[0], Y + 2, p[1] - 3, "gold_block");
    }

    private void pondIsland() {
        int cx = POND[0], cz = POND[1];
        mark(cx - 11, cz - 11, cx + 11, cz + 11, BUILT);
        for (int x = cx - 10; x <= cx + 10; x++) for (int z = cz - 10; z <= cz + 10; z++) {
            double d = Math.hypot(x - cx, z - cz);
            if (d > 10) continue;
            flatten(x, z, d > 7.5 ? (d > 9 ? "grass_block" : pick("sand", "gravel", "sand")) : "water");
            fill(x, Y + 1, z, x, Y + 12, z, "air");
            if (d <= 7.5) {
                int deep = d < 4 ? 3 : d < 6 ? 2 : 1;
                fill(x, Y - deep, z, x, Y, z, "water");
                set(x, Y - deep - 1, z, pick("sand", "clay", "gravel"));
                if (rnd.nextInt(14) == 0 && d > 5) set(x, Y + 1, z, "lily_pad");
            }
        }
        // a dock reaching in from the spawn side
        for (int i = 0; i < 6; i++) {
            int x = cx + 9 - i, z = cz - 9 + i;
            fill(x, Y, z, x + 1, Y, z, "spruce_planks");
            set(x, Y - 1, z, "spruce_fence");
        }
        lampPost(cx + 11, cz - 6);
    }

    private void survivalIsland() {
        int[] p = plazaToward(SURV, 7);
        house(SURV[0] - 14, SURV[1] - 16, SURV[0] - 6, SURV[1] - 8, 'E', "jungle", 2, true);
        house(SURV[0] - 14, SURV[1] + 8, SURV[0] - 6, SURV[1] + 16, 'E', "waxed_weathered_cut_copper", 1, false);
        lampPost(p[0], p[1] - 6);
        lampPost(p[0], p[1] + 6);
        set(p[0] - 4, Y + 1, p[1], "crafting_table");
        set(p[0] - 4, Y + 1, p[1] + 1, "furnace[facing=east]");
    }

    private void casinoIsland() {
        int[] p = plazaToward(CASINO, 6);
        double[] u = dir(CASINO);
        int bx = (int) Math.round(CASINO[0] + u[0] * 4), bz = (int) Math.round(CASINO[1] + u[1] * 4);
        int R = 8;
        mark(bx - R - 2, bz - R - 2, bx + R + 2, bz + R + 2, BUILT);
        for (int x = bx - R - 1; x <= bx + R + 1; x++) for (int z = bz - R - 1; z <= bz + R + 1; z++) {
            double d = Math.hypot(x - bx, z - bz);
            if (d > R + 0.5) continue;
            flatten(x, z, d > R - 0.5 ? "polished_blackstone" : ((x + z) & 1) == 0 ? "red_concrete" : "black_concrete");
            fill(x, Y + 1, z, x, Y + 16, z, "air");
            if (d > R - 0.5) {
                double a = Math.atan2(z - bz, x - bx);
                boolean pillar = Math.abs(Math.sin(a * 4)) < 0.2;
                for (int y = Y + 1; y <= Y + 7; y++)
                    set(x, y, z, pillar ? (y == Y + 7 ? "gold_block" : "polished_blackstone_bricks")
                            : y == Y + 1 ? "polished_blackstone_bricks" : y == Y + 7 ? "gold_block" : (y % 2 == 0 ? "orange_stained_glass" : "red_nether_bricks"));
            }
            // a stepped golden dome
            int dome = (int) Math.round(Math.sqrt(Math.max(0, R * R - d * d)) * 0.7);
            if (d <= R) set(x, Y + 8 + dome, z, d < 2 ? "gold_block" : (dome % 2 == 0 ? "red_terracotta" : "orange_terracotta"));
        }
        set(bx, Y + 9 + (int) Math.round(R * 0.7), bz, "lantern");
        // the entrance faces the plaza: an opening in the wall with a gold arch
        double ax = bx - u[0] * R, az = bz - u[1] * R;
        for (int s = -1; s <= 1; s++) for (int y = Y + 1; y <= Y + 4; y++) {
            int x = (int) Math.round(ax - u[1] * s), z = (int) Math.round(az + u[0] * s);
            set(x, y, z, "air");
            set((int) Math.round(ax - u[0]), y, (int) Math.round(az - u[1]), "air");
        }
        for (int s = -2; s <= 2; s++) set((int) Math.round(ax - u[1] * s), Y + 5, (int) Math.round(az + u[0] * s), "gold_block");
        for (int s : new int[]{-2, 2}) for (int y = Y + 1; y <= Y + 4; y++)
            set((int) Math.round(ax - u[1] * s), y, (int) Math.round(az + u[0] * s), "gold_block");
        set(CASINO_DOOR[0], Y, CASINO_DOOR[1], "gold_block");
        // red carpet from the plaza to the door
        for (double t = 0; t <= 12; t += 0.5) {
            int x = (int) Math.floor(p[0] + 0.5 + u[0] * t), z = (int) Math.floor(p[1] + 0.5 + u[1] * t);
            if (x == CASINO_DOOR[0] && z == CASINO_DOOR[1]) continue;
            if (w.getBlockAt(x, Y + 1, z).getType().isAir()) set(x, Y + 1, z, "red_carpet");
        }
        lampPost(p[0] - 4, p[1] + 4);
        lampPost(p[0] + 4, p[1] - 4);
    }

    /** Small islands floating around, some lower down, each with a tree or two. */
    private void islets() {
        for (int i = 0; i < 16; i++) {
            double a = i * Math.PI / 8 + Math.PI / 16 + rnd.nextDouble() * 0.2;
            double d = i % 2 == 0 ? 112 + rnd.nextInt(18) : 44 + rnd.nextInt(6);
            int cx = (int) (Math.cos(a) * d), cz = (int) (Math.sin(a) * d);
            // the inner ones hang well below the bridges
            int y = i % 2 == 0 ? Y - 7 + rnd.nextInt(16) : Y - 9 - rnd.nextInt(5);
            double r = 4 + rnd.nextInt(4);
            island(cx, cz, r, y);
            int t = top(cx, cz);
            if (t != Integer.MIN_VALUE) {
                set(cx, t, cz, "grass_block");
                w.generateTree(new Location(w, cx, t + 1, cz), rnd.nextBoolean() ? TreeType.REDWOOD : TreeType.TREE);
            }
        }
    }

    private void clouds() {
        for (int i = 0; i < 18; i++) {
            double a = rnd.nextDouble() * Math.PI * 2, d = 30 + rnd.nextDouble() * 110;
            int cx = (int) (Math.cos(a) * d), cz = (int) (Math.sin(a) * d), cy = rnd.nextBoolean() ? Y - 14 - rnd.nextInt(6) : Y + 26 + rnd.nextInt(8);
            int rx = 5 + rnd.nextInt(6), rz = 3 + rnd.nextInt(4);
            for (int x = -rx; x <= rx; x++) for (int z = -rz; z <= rz; z++) for (int y = -1; y <= 1; y++) {
                double e = (x * x) / (double) (rx * rx) + (z * z) / (double) (rz * rz) + (y * y) / 2.5;
                if (e <= 1 && rnd.nextInt(9) != 0 && w.getBlockAt(cx + x, cy + y, cz + z).getType().isAir())
                    set(cx + x, cy + y, cz + z, "white_wool");
            }
        }
    }

    // ---------------------------------------------------------------- attractions

    /** The PvP colosseum on its own island, with stands so the lobby can watch. */
    private void colosseum() {
        int cz = ARENA_Z;
        for (int x = -24; x <= 24; x++) for (int z = cz - 24; z <= cz + 24; z++) {
            double d = Math.hypot(x, z - cz);
            if (d > 22) continue;
            int depth = (int) (4 + (1 - d / 22) * 22 + 2 * Math.sin(x * 0.4));
            for (int k = 1; k <= depth; k++) set(x, Y - k, z, k < 3 ? "stone_bricks" : pick("stone", "andesite", "cobblestone"));
            String top;
            if (d <= 13) top = pick("coarse_dirt", "packed_mud", "coarse_dirt", "gravel", "grass_block");
            else if (d <= 14) top = "chiseled_stone_bricks";
            else top = "stone_bricks";
            set(x, Y, z, top);
            tops.put(key(x, z), Y);
            if (d > 13 && d <= 14.5) {
                fill(x, Y + 1, z, x, Y + 4, z, (int) (Math.atan2(z - cz, x) * 6) % 2 == 0 ? "stone_bricks" : "mossy_stone_bricks");
                fill(x, Y + 5, z, x, Y + 20, z, "barrier");
            }
            if (d > 14.5 && d <= 21.5) {
                int tier = (int) Math.min(5, d - 14.5);
                fill(x, Y + 1, z, x, Y + tier, z, "stone_bricks");
                String f = Math.abs(x) > Math.abs(z - cz) ? (x > 0 ? "east" : "west") : (z > cz ? "south" : "north");
                set(x, Y + tier + 1, z, tier % 2 == 0 ? "stone_brick_stairs[facing=" + f + "]" : "polished_andesite_slab");
            }
            if (d > 21.5) {
                fill(x, Y + 1, z, x, Y + 7, z, "stone_bricks");
                set(x, Y + 8, z, ((int) (Math.atan2(z - cz, x) * 20)) % 2 == 0 ? "stone_brick_wall" : "air");
            }
        }
        mark(-24, cz - 24, 24, cz + 24, BUILT);
        for (int k = 0; k < 12; k++) {
            double a = k * Math.PI / 6;
            set((int) Math.round(Math.cos(a) * 21), Y + 8, cz + (int) Math.round(Math.sin(a) * 21), "lantern");
        }
        for (int x = -1; x <= 1; x++) {
            set(x, Y + 5, cz - 14, "red_wool");
            set(x, Y + 5, cz + 14, "blue_wool");
        }
        // entrance into the stands from the bridge
        fill(-1, Y + 1, cz - 23, 1, Y + 5, cz - 21, "air");
        for (int i = 0; i < 5; i++) fill(-1, Y + 1 + i, cz - 21 + i, 1, Y + 1 + i, cz - 21 + i, "stone_brick_stairs[facing=south]");
    }

    /** The Mystery Crate monument (the floating chest is spawned by Npcs). */
    private void monument(int cx, int cz) {
        mark(cx - 9, cz - 9, cx + 9, cz + 9, BUILT);
        for (int x = cx - 9; x <= cx + 9; x++) for (int z = cz - 9; z <= cz + 9; z++) {
            double d = Math.hypot(x - cx, z - cz);
            if (d <= 8.5) {
                flatten(x, z, d <= 7.5 ? "polished_blackstone_bricks" : "mossy_stone_bricks");
                fill(x, Y + 1, z, x, Y + 20, z, "air");
            }
            if (d <= 6) set(x, Y + 1, z, "polished_blackstone");
            else if (d <= 7) {
                int ddx = x - cx, ddz = z - cz;
                String f = Math.abs(ddx) > Math.abs(ddz) ? (ddx > 0 ? "west" : "east") : (ddz > 0 ? "north" : "south");
                set(x, Y + 1, z, "polished_blackstone_brick_stairs[facing=" + f + "]");
            }
        }
        for (int k = 0; k < 8; k++) {
            double a = k * Math.PI / 4 + Math.PI / 8;
            set(cx + (int) Math.round(Math.cos(a) * 5), Y + 1, cz + (int) Math.round(Math.sin(a) * 5), "gold_block");
        }
        fill(cx - 1, Y, cz - 1, cx + 1, Y, cz + 1, "gold_block");
        set(cx, Y + 1, cz, "beacon");
        for (int[] o : new int[][]{{1, 0}, {-1, 0}, {0, 1}, {0, -1}, {1, 1}, {1, -1}, {-1, 1}, {-1, -1}}) set(cx + o[0], Y + 1, cz + o[1], "chiseled_polished_blackstone");
        set(cx, Y + 2, cz, "yellow_stained_glass");
        for (int[] o : new int[][]{{4, 4}, {4, -4}, {-4, 4}, {-4, -4}}) {
            int x = cx + o[0], z = cz + o[1];
            fill(x, Y + 2, z, x, Y + 9, z, "polished_blackstone_bricks");
            set(x, Y + 2, z, "chiseled_polished_blackstone");
            set(x, Y + 6, z, "chiseled_polished_blackstone");
            set(x, Y + 10, z, "gold_block");
            set(x, Y + 11, z, "lantern");
        }
    }

    /** Hall of Fame: five leaderboards with podiums for the top 3 statues (see Leaderboards). */
    private void hallOfFame() {
        int x0 = Leaderboards.PLAZA_X0, x1 = Leaderboards.PLAZA_X1, zc = Leaderboards.ZC;
        int z0 = zc - Leaderboards.PLAZA_HALF, z1 = zc + Leaderboards.PLAZA_HALF;
        mark(x0 - 2, z0 - 2, x1 + 2, z1 + 2, BUILT);
        for (int x = x0; x <= x1; x++) for (int z = z0; z <= z1; z++) {
            boolean edge = x == x0 || x == x1 || z == z0 || z == z1;
            flatten(x, z, edge ? "polished_deepslate" : (x + z & 1) == 0 ? "polished_andesite" : "stone_bricks");
            fill(x, Y + 1, z, x, Y + 18, z, "air");
        }
        for (int x = x0 + 1; x < Leaderboards.X - 1; x++) set(x, Y, zc, "red_concrete");
        for (int x = x0; x <= x1; x++) {
            set(x, Y + 1, z0, "azalea_leaves[persistent=true]");
            set(x, Y + 1, z1, "azalea_leaves[persistent=true]");
        }
        for (int z = z0; z <= z1; z++) set(x1, Y + 1, z, "flowering_azalea_leaves[persistent=true]");
        // entrance in the west hedge and in the north hedge (the bridge arrives from the north-west)
        fill(x0, Y + 1, zc - 1, x0, Y + 1, zc + 1, "air");
        fill(x0 + 1, Y + 1, z0, x0 + 3, Y + 1, z0, "air");
        for (int i = 0; i < Leaderboards.Z.length; i++) {
            int z = Leaderboards.Z[i], x = Leaderboards.X;
            set(x, Y + 1, z, "quartz_block");
            set(x, Y + 2, z, "gold_block");
            set(x, Y + 1, z - 1, "iron_block");
            set(x, Y + 1, z + 1, "waxed_cut_copper_slab[type=bottom]");
            for (int dz = -2; dz <= 2; dz++) {
                fill(x + 2, Y + 1, z + dz, x + 2, Y + 4, z + dz, "polished_blackstone_bricks");
                set(x + 2, Y + 5, z + dz, Leaderboards.STRIPES[i]);
            }
            if (i < Leaderboards.Z.length - 1) {
                int lz = z + 3;
                set(x + 1, Y + 1, lz, "polished_blackstone_wall");
                set(x + 1, Y + 2, lz, "polished_blackstone_wall");
                set(x + 1, Y + 3, lz, "lantern");
            }
        }
    }

    // ---------------------------------------------------------------- houses

    private void house(int x0, int z0, int x1, int z1, char door, String roof, int floors, boolean chimney) {
        for (int x = x0 - 3; x <= x1 + 3; x++) for (int z = z0 - 3; z <= z1 + 3; z++) flatten(x, z, top(x, z) == Y ? w.getBlockAt(x, Y, z).getBlockData().getAsString().replace("minecraft:", "") : "grass_block");
        fill(x0 - 3, Y + 1, z0 - 3, x1 + 3, Y + 30, z1 + 3, "air");
        mark(x0 - 3, z0 - 3, x1 + 3, z1 + 3, BUILT);

        fill(x0, Y, z0, x1, Y, z1, "cobblestone");
        fill(x0 + 1, Y, z0 + 1, x1 - 1, Y, z1 - 1, "spruce_planks");
        // ground floor
        frameBox(x0, z0, x1, z1, Y + 1, Y + 4, true);
        int roofBase;
        int X0 = x0, Z0 = z0, X1 = x1, Z1 = z1;
        if (floors >= 2) {
            fill(x0 - 1, Y + 5, z0 - 1, x1 + 1, Y + 5, z1 + 1, "dark_oak_planks");
            fill(x0 + 1, Y + 5, z0 + 1, x1 - 1, Y + 5, z1 - 1, "spruce_planks");
            X0 = x0 - 1; Z0 = z0 - 1; X1 = x1 + 1; Z1 = z1 + 1;
            frameBox(X0, Z0, X1, Z1, Y + 6, Y + 8, false);
            roofBase = Y + 9;
        } else {
            roofBase = Y + 5;
        }
        fill(X0, roofBase, Z0, X1, roofBase, Z1, "dark_oak_planks");
        boolean alongX = (X1 - X0) >= (Z1 - Z0);
        String stair = roof + "_stairs";
        String full = roof.endsWith("cut_copper") ? roof : roof.endsWith("brick") ? roof + "s" : roof + "_planks";
        if (alongX) {
            for (int k = 0; Z0 - 1 + k <= Z1 + 1 - k; k++) {
                int y = roofBase + k, a = Z0 - 1 + k, b = Z1 + 1 - k;
                if (a == b) { fill(X0 - 1, y, a, X1 + 1, y, a, full); break; }
                fill(X0 - 1, y, a, X1 + 1, y, a, stair + "[facing=south]");
                fill(X0 - 1, y, b, X1 + 1, y, b, stair + "[facing=north]");
                if (b - a > 1) for (int gx : new int[]{X0, X1}) fill(gx, y, a + 1, gx, y, b - 1, k % 3 == 2 ? "stripped_dark_oak_log[axis=z]" : "calcite");
            }
        } else {
            for (int k = 0; X0 - 1 + k <= X1 + 1 - k; k++) {
                int y = roofBase + k, a = X0 - 1 + k, b = X1 + 1 - k;
                if (a == b) { fill(a, y, Z0 - 1, a, y, Z1 + 1, full); break; }
                fill(a, y, Z0 - 1, a, y, Z1 + 1, stair + "[facing=east]");
                fill(b, y, Z0 - 1, b, y, Z1 + 1, stair + "[facing=west]");
                if (b - a > 1) for (int gz : new int[]{Z0, Z1}) fill(a + 1, y, gz, b - 1, y, gz, k % 3 == 2 ? "stripped_dark_oak_log[axis=x]" : "calcite");
            }
        }
        // door + a little step
        int dx = (x0 + x1) / 2, dz = (z0 + z1) / 2;
        String facing = switch (door) { case 'N' -> "north"; case 'S' -> "south"; case 'E' -> "east"; default -> "west"; };
        int doorX = door == 'E' ? x1 : door == 'W' ? x0 : dx, doorZ = door == 'S' ? z1 : door == 'N' ? z0 : dz;
        set(doorX, Y + 1, doorZ, "spruce_door[facing=" + facing + ",half=lower,hinge=left]");
        set(doorX, Y + 2, doorZ, "spruce_door[facing=" + facing + ",half=upper,hinge=left]");
        int ox = door == 'E' ? 1 : door == 'W' ? -1 : 0, oz = door == 'S' ? 1 : door == 'N' ? -1 : 0;
        set(doorX + ox, Y, doorZ + oz, "stone_bricks");
        set(doorX + ox + (oz != 0 ? 1 : 0), Y + 1, doorZ + oz + (ox != 0 ? 1 : 0), "lantern");
        set(doorX + ox + (oz != 0 ? 1 : 0), Y, doorZ + oz + (ox != 0 ? 1 : 0), "stone_bricks");
        // interior: light, a few props
        set(dx, Y + 4, dz, "light[level=13]");
        if (floors >= 2) set(dx, Y + 8, dz, "light[level=13]");
        set(x0 + 1, Y + 1, z0 + 1, "barrel[facing=up]");
        set(x1 - 1, Y + 1, z0 + 1, "crafting_table");
        set(x0 + 1, Y + 1, z1 - 1, "bookshelf");
        set(x0 + 1, Y + 2, z0 + 1, "potted_fern");
        // chimney with smoke
        if (chimney) {
            int cx = alongX ? x1 - 1 : dx, cz = alongX ? dz : z1 - 1;
            int ridge = roofBase + (alongX ? (Z1 - Z0 + 2) / 2 : (X1 - X0 + 2) / 2);
            fill(cx, Y + 1, cz, cx, ridge + 2, cz, "bricks");
            set(cx, ridge + 3, cz, "campfire[lit=true]");
        }
        // flower boxes under the ground floor windows
        for (int x = x0 + 2; x <= x1 - 2; x += 3) {
            if (door != 'S' || Math.abs(x - dx) > 1) { set(x, Y + 1, z1 + 1, "spruce_trapdoor[half=top,facing=south,open=false]"); set(x, Y + 2, z1 + 1, pick("potted_red_tulip", "potted_poppy", "potted_blue_orchid")); }
        }
    }

    /** Walls with a stone base row (ground floor), plaster, dark oak posts and glass windows. */
    private void frameBox(int x0, int z0, int x1, int z1, int y0, int y1, boolean stoneBase) {
        for (int y = y0; y <= y1; y++) {
            String m = stoneBase && y == y0 ? "stone_bricks" : "calcite";
            fill(x0, y, z0, x1, y, z0, m);
            fill(x0, y, z1, x1, y, z1, m);
            fill(x0, y, z0, x0, y, z1, m);
            fill(x1, y, z0, x1, y, z1, m);
        }
        fill(x0 + 1, y0, z0 + 1, x1 - 1, y1, z1 - 1, "air");
        int py0 = stoneBase ? y0 + 1 : y0;
        // window rows: above the stone base, below the top beam
        int wy0 = stoneBase ? y0 + 1 : y0, wy1 = y1 - 1;
        for (int x = x0; x <= x1; x++) {
            boolean post = x == x0 || x == x1 || (x - x0) % 3 == 0;
            for (int z : new int[]{z0, z1}) {
                if (post) fill(x, py0, z, x, y1, z, "stripped_dark_oak_log");
                else if (((x - x0) / 3) % 2 == 1) fill(x, wy0, z, x, wy1, z, "glass_pane[east=true,west=true]");
            }
        }
        for (int z = z0; z <= z1; z++) {
            boolean post = z == z0 || z == z1 || (z - z0) % 3 == 0;
            for (int x : new int[]{x0, x1}) {
                if (post) fill(x, py0, z, x, y1, z, "stripped_dark_oak_log");
                else if (((z - z0) / 3) % 2 == 1) fill(x, wy0, z, x, wy1, z, "glass_pane[north=true,south=true]");
            }
        }
        // horizontal beam on top
        fill(x0, y1, z0, x1, y1, z0, "stripped_dark_oak_log[axis=x]");
        fill(x0, y1, z1, x1, y1, z1, "stripped_dark_oak_log[axis=x]");
        fill(x0, y1, z0, x0, y1, z1, "stripped_dark_oak_log[axis=z]");
        fill(x1, y1, z0, x1, y1, z1, "stripped_dark_oak_log[axis=z]");
    }
}
