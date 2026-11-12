package eu.theredline.core.spy;

import eu.theredline.core.RedlineCore;
import eu.theredline.core.Worlds;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

/**
 * A Find the Spy map: a town built by code in a void world (once; the world keeps it), flat at {@link #Y}.
 * Everything a person can walk on is a cell of a 2D grid; the NPCs find their way over it, and the
 * stations (where the spies do their tasks) stand on it.
 */
public final class SpyMap {
    /** The kinds of task; each station is one of them (its block is what you click). */
    public enum Kind {
        WIRES(Material.OBSERVER), CODE(Material.LODESTONE), ORDER(Material.LECTERN), MEMORY(Material.CARTOGRAPHY_TABLE), CATCH(Material.JUKEBOX);
        public final Material block;

        Kind(Material block) {
            this.block = block;
        }

        public String key() {
            return "spy.task." + name().toLowerCase();
        }
    }

    public record Def(String key, String name, Material icon) {}

    public static final List<Def> ALL = List.of(
            new Def("oldtown", "Staré Město", Material.BELL),
            new Def("station", "Nádraží", Material.RAIL),
            new Def("park", "Městský park", Material.OAK_SAPLING));

    /** A task station: the block (bx, bz) on the ground and the cell in front of it (sx, sz) where you stand. */
    public record Station(Kind kind, int bx, int bz, int sx, int sz) {
        public float yaw() {
            return (float) Math.toDegrees(Math.atan2(-(bx - sx), bz - sz));
        }
    }

    /** The ground's top block layer; people walk at Y + 1. */
    public static final int Y = 64;
    static final int HALF = 60, SIZE = HALF * 2 + 1;
    /** Bump to build the maps again. */
    private static final int VERSION = 2;
    private static final String[] WALLS = {"white_terracotta", "yellow_terracotta", "orange_terracotta", "pink_terracotta", "light_blue_terracotta",
            "lime_terracotta", "red_terracotta", "white_concrete", "smooth_sandstone", "bricks", "light_gray_terracotta", "cyan_terracotta"};
    private static final String[] TRIMS = {"stone_bricks", "polished_andesite", "smooth_quartz", "dark_oak_planks", "polished_diorite"};
    private static final String[] AWNINGS = {"red", "green", "blue", "orange", "purple", "cyan"};

    public final Def def;
    public final World world;
    private final boolean[] walk = new boolean[SIZE * SIZE];
    private int[] cells = new int[0];
    public final List<Station> stations = new ArrayList<>();
    private int policeX, policeZ;
    private float policeYaw;
    /** The jail cage: its inside (x1..x2, z1..z2). */
    private int jx1, jz1, jx2, jz2;
    /** The police car: its centre and whether it lies along x. */
    private double carX, carZ;
    private boolean carAlongX;

    private boolean building;
    private final Random r;
    private final Map<String, BlockData> data = new HashMap<>();

    private SpyMap(Def def, World world) {
        this.def = def;
        this.world = world;
        this.r = new Random(def.key().hashCode());
    }

    public static boolean isWorld(String name) {
        return name.startsWith("spy_");
    }

    public static SpyMap load(RedlineCore plugin, Def d, int id) {
        World w = Worlds.arena("spy_" + d.key() + (id > 1 ? "_" + id : ""), 6000);
        w.setSpawnLocation(0, Y + 1, 0);
        // the spies' stun swords hit the police (every hit is still cancelled and handled by the game)
        w.setGameRule(org.bukkit.GameRules.PVP, true);
        SpyMap m = new SpyMap(d, w);
        m.building = Worlds.needsBuild(plugin, w, "spy_version", VERSION);
        long t = System.currentTimeMillis();
        if (m.building) m.clear();
        switch (d.key()) {
            case "station" -> m.trainStation();
            case "park" -> m.park();
            default -> m.oldTown();
        }
        for (Station s : m.stations) m.placeStation(s);
        if (m.building) {
            w.save();
            plugin.getLogger().info("Built the Find the Spy map " + d.name() + " (" + w.getName() + ") in " + (System.currentTimeMillis() - t) + " ms");
        }
        m.building = false;
        m.scan();
        return m;
    }

    // ---------------------------------------------------------------- building blocks

    private BlockData bd(String s) {
        return data.computeIfAbsent(s, k -> Bukkit.createBlockData("minecraft:" + k));
    }

    private void set(int x, int y, int z, String s) {
        if (building) world.getBlockAt(x, y, z).setBlockData(bd(s), false);
    }

    private void fill(int x1, int y1, int z1, int x2, int y2, int z2, String s) {
        if (!building) return;
        BlockData b = bd(s);
        for (int x = Math.min(x1, x2); x <= Math.max(x1, x2); x++)
            for (int y = Math.min(y1, y2); y <= Math.max(y1, y2); y++)
                for (int z = Math.min(z1, z2); z <= Math.max(z1, z2); z++) world.getBlockAt(x, y, z).setBlockData(b, false);
    }

    private void clear() {
        BlockData air = bd("air");
        int e = HALF + 10;
        for (int x = -e; x <= e; x++)
            for (int z = -e; z <= e; z++)
                for (int y = Y - 3; y <= Y + 30; y++) {
                    Block b = world.getBlockAt(x, y, z);
                    if (!b.getType().isAir()) b.setBlockData(air, false);
                }
    }

    private String pick(String... a) {
        return a[r.nextInt(a.length)];
    }

    /** A closed house with windows, doors on every side, a cornice and a flat roof with a parapet. */
    private void house(int x1, int z1, int x2, int z2, int h, String wall, String trim, boolean awning) {
        int ax = Math.min(x1, x2), bx = Math.max(x1, x2), az = Math.min(z1, z2), bz = Math.max(z1, z2);
        int top = Y + h;
        for (int x = ax; x <= bx; x++)
            for (int z = az; z <= bz; z++) {
                boolean edge = x == ax || x == bx || z == az || z == bz;
                if (edge) fill(x, Y + 1, z, x, top, z, wall);
                set(x, top + 1, z, trim);
            }
        for (int x = ax; x <= bx; x++) {
            set(x, top + 2, az, trim.endsWith("planks") ? "dark_oak_slab" : "stone_brick_slab");
            set(x, top + 2, bz, trim.endsWith("planks") ? "dark_oak_slab" : "stone_brick_slab");
        }
        for (int z = az; z <= bz; z++) {
            set(ax, top + 2, z, trim.endsWith("planks") ? "dark_oak_slab" : "stone_brick_slab");
            set(bx, top + 2, z, trim.endsWith("planks") ? "dark_oak_slab" : "stone_brick_slab");
        }
        // windows, the cornice between the floors and a door in the middle of each side
        for (int side = 0; side < 4; side++) {
            boolean alongX = side < 2;
            int fixed = side == 0 ? az : side == 1 ? bz : side == 2 ? ax : bx;
            int from = alongX ? ax : az, to = alongX ? bx : bz;
            String face = side == 0 ? "north" : side == 1 ? "south" : side == 2 ? "west" : "east";
            String pane = alongX ? "glass_pane[east=true,west=true]" : "glass_pane[north=true,south=true]";
            int mid = (from + to) / 2;
            for (int c = from + 1; c < to; c++) {
                int x = alongX ? c : fixed, z = alongX ? fixed : c;
                set(x, Y + 4, z, trim);
                if (Math.floorMod(c - from, 3) == 1 || Math.floorMod(c - from, 3) == 2) {
                    if (c != mid && c != mid - 1 && c != mid + 1) set(x, Y + 2, z, pane);
                    for (int fy = Y + 5; fy + 1 < top; fy += 3) {
                        set(x, fy, z, pane);
                        set(x, fy + 1, z, pane);
                    }
                }
            }
            if (to - from >= 4) {
                int x = alongX ? mid : fixed, z = alongX ? fixed : mid;
                set(x, Y + 1, z, "dark_oak_door[facing=" + face + ",half=lower,hinge=left,open=false]");
                set(x, Y + 2, z, "dark_oak_door[facing=" + face + ",half=upper,hinge=left,open=false]");
                set(x, Y + 3, z, trim);
                if (awning) {
                    int ox = side == 2 ? -1 : side == 3 ? 1 : 0, oz = side == 0 ? -1 : side == 1 ? 1 : 0;
                    String col = AWNINGS[Math.floorMod(x * 7 + z * 13, AWNINGS.length)];
                    for (int k = -1; k <= 1; k++) {
                        int wx = x + ox + (alongX ? k : 0), wz = z + oz + (alongX ? 0 : k);
                        set(wx, Y + 4, wz, (k == 0 ? "white" : col) + "_wool");
                    }
                }
            }
        }
    }

    /** A row of houses filling a rectangle, split along its long side. */
    private void houses(int x1, int z1, int x2, int z2, int minH, int maxH, boolean awnings) {
        int ax = Math.min(x1, x2), bx = Math.max(x1, x2), az = Math.min(z1, z2), bz = Math.max(z1, z2);
        boolean alongX = bx - ax >= bz - az;
        int from = alongX ? ax : az, end = alongX ? bx : bz;
        while (from <= end) {
            int w = 6 + r.nextInt(4);
            int to = end - (from + w) < 5 ? end : from + w;
            int h = minH + r.nextInt(maxH - minH + 1);
            if (alongX) house(from, az, to, bz, h, pick(WALLS), pick(TRIMS), awnings && r.nextInt(3) == 0);
            else house(ax, from, bx, to, h, pick(WALLS), pick(TRIMS), awnings && r.nextInt(3) == 0);
            from = to + 1;
        }
    }

    private void lamp(int x, int z) {
        fill(x, Y + 1, z, x, Y + 3, z, "dark_oak_fence");
        set(x, Y + 4, z, "lantern[hanging=false]");
    }

    private void tree(int x, int z, int h, String log, String leaves) {
        fill(x, Y + 1, z, x, Y + h, z, log);
        for (int dx = -2; dx <= 2; dx++)
            for (int dz = -2; dz <= 2; dz++)
                for (int dy = -1; dy <= 2; dy++) {
                    int d = dx * dx + dz * dz + dy * dy;
                    if (d > 6 || dx == 0 && dz == 0 && dy <= 0) continue;
                    if (Y + h + dy < Y + 3) continue;
                    set(x + dx, Y + h + dy, z + dz, leaves + "[persistent=true]");
                }
    }

    /** A bench of stairs; the sitter looks the other way than {@code back}. */
    private void bench(int x, int z, int len, boolean alongX, String back) {
        for (int i = 0; i < len; i++) set(x + (alongX ? i : 0), Y + 1, z + (alongX ? 0 : i), "spruce_stairs[facing=" + back + "]");
    }

    /** A market stall: a counter at (x, z) three wide, posts, a striped roof; customers come from {@code dir}. */
    private void stall(int x, int z, int dx, int dz, String color) {
        boolean alongX = dz != 0;
        for (int k = -1; k <= 1; k++) {
            int cx = x + (alongX ? k : 0), cz = z + (alongX ? 0 : k);
            set(cx, Y + 1, cz, k == 0 ? "barrel[facing=up]" : "spruce_planks");
            set(cx, Y + 2, cz, pick("melon", "pumpkin", "hay_block", "air", "air"));
        }
        for (int k : new int[]{-2, 2})
            for (int d : new int[]{0, 2}) {
                int px = x + (alongX ? k : dx * d), pz = z + (alongX ? dz * d : k);
                fill(px, Y + 1, pz, px, Y + 3, pz, "spruce_fence");
            }
        for (int k = -2; k <= 2; k++)
            for (int d = -1; d <= 2; d++) {
                int px = x + (alongX ? k : dx * d), pz = z + (alongX ? dz * d : k);
                set(px, Y + 4, pz, (Math.floorMod(k, 2) == 0 ? color : "white") + "_wool");
            }
    }

    private void fountain(int cx, int cz, int rad) {
        for (int x = -rad; x <= rad; x++)
            for (int z = -rad; z <= rad; z++) {
                double d = Math.sqrt(x * x + z * z);
                if (d > rad + 0.5) continue;
                if (d > rad - 0.5) set(cx + x, Y + 1, cz + z, "stone_brick_wall");
                else {
                    set(cx + x, Y - 1, cz + z, "stone_bricks");
                    set(cx + x, Y, cz + z, "water");
                    set(cx + x, Y + 1, cz + z, "water");
                }
            }
        fill(cx, Y, cz, cx, Y + 3, cz, "chiseled_stone_bricks");
        set(cx, Y + 4, cz, "water");
    }

    private void station(Kind kind, int bx, int bz, int dx, int dz) {
        stations.add(new Station(kind, bx, bz, bx + dx, bz + dz));
    }

    private void placeStation(Station s) {
        set(s.bx(), Y + 1, s.bz(), switch (s.kind()) {
            case ORDER -> "lectern[facing=" + face(s.sx() - s.bx(), s.sz() - s.bz()) + "]";
            case WIRES -> "observer[facing=" + face(s.sx() - s.bx(), s.sz() - s.bz()) + "]";
            default -> s.kind().block.name().toLowerCase();
        });
        fill(s.bx(), Y + 2, s.bz(), s.bx(), Y + 3, s.bz(), "air");
        fill(s.sx(), Y + 1, s.sz(), s.sx(), Y + 3, s.sz(), "air");
        if (building && !world.getBlockAt(s.sx(), Y, s.sz()).getType().isSolid()) set(s.sx(), Y, s.sz(), "stone_bricks");
    }

    private static String face(int dx, int dz) {
        return dx > 0 ? "east" : dx < 0 ? "west" : dz > 0 ? "south" : "north";
    }

    private void police(int x, int z, float yaw) {
        policeX = x;
        policeZ = z;
        policeYaw = yaw;
    }

    /** A jail cage of iron bars with a 5 x 5 inside whose corner is (x, z); the bars face the street. */
    private void jail(int x, int z) {
        jx1 = x + 1;
        jz1 = z + 1;
        jx2 = x + 5;
        jz2 = z + 5;
        for (int a = x; a <= x + 6; a++)
            for (int b = z; b <= z + 6; b++) {
                set(a, Y, b, "polished_andesite");
                boolean cornerPost = (a == x || a == x + 6) && (b == z || b == z + 6);
                boolean edgeX = b == z || b == z + 6, edgeZ = a == x || a == x + 6;
                if (cornerPost) fill(a, Y + 1, b, a, Y + 3, b, "polished_deepslate");
                else if (edgeX) fill(a, Y + 1, b, a, Y + 3, b, "iron_bars[east=true,west=true]");
                else if (edgeZ) fill(a, Y + 1, b, a, Y + 3, b, "iron_bars[north=true,south=true]");
                else fill(a, Y + 1, b, a, Y + 3, b, "air");
                set(a, Y + 4, b, cornerPost ? "sea_lantern" : "polished_deepslate_slab");
            }
        set(x + 3, Y, z + 3, "polished_deepslate");
    }

    /** A parked police car (the factory's model): barriers under it, so people walk round it. */
    private void car(double cx, double cz, boolean alongX) {
        carX = cx;
        carZ = cz;
        carAlongX = alongX;
        double hw = 0.8, hl = 1.8;
        double ax = alongX ? hl : hw, az = alongX ? hw : hl;
        for (int x = (int) Math.floor(cx - ax); x <= (int) Math.floor(cx + ax - 0.01); x++)
            for (int z = (int) Math.floor(cz - az); z <= (int) Math.floor(cz + az - 0.01); z++) {
                set(x, Y + 1, z, "barrier");
                set(x, Y + 2, z, "barrier");
            }
    }

    /** A random spot inside the jail. */
    public Location jailSpot(Random rnd) {
        return new Location(world, jx1 + 0.5 + rnd.nextInt(jx2 - jx1 + 1), Y + 1, jz1 + 0.5 + rnd.nextInt(jz2 - jz1 + 1), rnd.nextFloat() * 360f, 0f);
    }

    /** Over the middle of the jail's roof. */
    public Location jailTop() {
        return new Location(world, (jx1 + jx2) / 2.0 + 0.5, Y + 5.6, (jz1 + jz2) / 2.0 + 0.5);
    }

    /** The jail's four roof corners (where its lamps flash). */
    public List<Location> jailCorners() {
        List<Location> l = new ArrayList<>();
        for (int a : new int[]{jx1 - 1, jx2 + 1}) for (int b : new int[]{jz1 - 1, jz2 + 1}) l.add(new Location(world, a + 0.5, Y + 5.2, b + 0.5));
        return l;
    }

    /** Where the police car model stands (on the ground), turned along its length. */
    public Location carSpot() {
        return new Location(world, carX, Y + 1, carZ, carAlongX ? 90f : 0f, 0f);
    }

    // ---------------------------------------------------------------- map 1: the old town square

    private void oldTown() {
        int e = 56;
        for (int x = -e; x <= e; x++)
            for (int z = -e; z <= e; z++) {
                boolean plaza = Math.abs(x) <= 20 && Math.abs(z) <= 20;
                String g = plaza ? ((x + z) % 4 == 0 || (x - z) % 4 == 0 ? "polished_diorite" : "polished_andesite")
                        : pick("stone_bricks", "stone_bricks", "andesite", "cracked_stone_bricks", "cobblestone");
                set(x, Y, z, g);
            }
        // the town wall of houses all round, and the blocks between the streets
        houses(-e, -e, e, -51, 9, 15, false);
        houses(-e, 51, e, e, 9, 15, false);
        houses(-e, -50, -51, 50, 9, 15, false);
        houses(51, -50, e, 50, 9, 15, false);
        int[][] xs = {{-44, -24}, {24, 44}}, zs = {{-44, -24}, {-20, -6}, {6, 20}, {24, 44}}, mids = {{-20, -6}, {6, 20}};
        for (int[] bx : xs)
            for (int[] bz : zs) {
                if (bx[0] == 24 && bz[0] == 6) continue; // the police station
                houses(bx[0], bz[0], bx[1], bz[1], 8, 13, true);
            }
        for (int[] bx : mids)
            for (int[] bz : new int[][]{{-44, -24}, {24, 44}}) houses(bx[0], bz[0], bx[1], bz[1], 8, 13, true);
        // the police station, its jail cage and a police car in the yard in front of it
        house(31, 6, 44, 20, 9, "light_blue_concrete", "white_concrete", false);
        fill(31, Y + 6, 6, 31, Y + 6, 20, "blue_concrete");
        for (int x = 24; x <= 30; x++) for (int z = 6; z <= 20; z++) set(x, Y, z, "smooth_stone");
        jail(24, 10);
        car(27.5, 18.5, true);
        police(22, 13, 90f);
        // the square: a fountain, market stalls, trees, benches and lamps
        fountain(0, 0, 4);
        String[] cols = {"red", "yellow", "green", "blue", "orange", "purple", "cyan", "lime"};
        int[][] st = {{0, -14, 0, 1}, {0, 14, 0, -1}, {-14, 0, 1, 0}, {14, 0, -1, 0}, {-10, -15, 0, 1}, {10, 15, 0, -1}, {-15, 10, 1, 0}, {15, -10, -1, 0}};
        for (int i = 0; i < st.length; i++) stall(st[i][0], st[i][1], st[i][2], st[i][3], cols[i]);
        for (int sx : new int[]{-16, 16}) for (int sz : new int[]{-16, 16}) tree(sx, sz, 5, "oak_log", "oak_leaves");
        bench(-1, -7, 3, true, "north");
        bench(-1, 7, 3, true, "south");
        bench(-7, -1, 3, false, "west");
        bench(7, -1, 3, false, "east");
        for (int k = -20; k <= 20; k += 10) {
            lamp(k, -20);
            lamp(k, 20);
            lamp(-20, k);
            lamp(20, k);
        }
        for (int k = 26; k <= 46; k += 10) {
            for (int s : new int[]{-1, 1}) {
                lamp(-5, k * s);
                lamp(5, k * s);
                lamp(k * s, -5);
                lamp(k * s, 5);
            }
        }
        for (int k = -40; k <= 40; k += 20) {
            set(k, Y + 1, -48, "potted_red_tulip");
            set(k, Y + 1, 48, "potted_poppy");
        }
        station(Kind.WIRES, -5, 32, 1, 0);
        station(Kind.CODE, 5, -32, -1, 0);
        station(Kind.ORDER, -18, 6, 1, 0);
        station(Kind.MEMORY, 18, -6, -1, 0);
        station(Kind.CATCH, 32, -5, 0, 1);
        station(Kind.CODE, -32, 5, 0, -1);
        station(Kind.ORDER, 50, 30, -1, 0);
        station(Kind.MEMORY, -50, -30, 1, 0);
        station(Kind.CATCH, -8, -20, 0, 1);
        station(Kind.WIRES, 30, 50, 0, -1);
    }

    // ---------------------------------------------------------------- map 2: the railway station

    private void trainStation() {
        int e = 56;
        for (int x = -e; x <= e; x++)
            for (int z = -e; z <= e; z++) {
                String g = z < -5 ? (z % 2 == 0 ? "smooth_stone" : "polished_andesite") : pick("stone_bricks", "polished_andesite", "polished_andesite", "andesite");
                set(x, Y, z, g);
            }
        // north: a wall with houses behind it; three tracks with platforms between them
        houses(-e, -e, e, -49, 10, 16, false);
        fill(-e, Y + 1, -48, e, Y + 3, -48, "stone_brick_wall");
        // houses close both ends of the platforms
        houses(-62, -48, -57, 6, 10, 16, false);
        houses(57, -48, 62, 6, 10, 16, false);
        int[] tracks = {-46, -34, -22};
        for (int t : tracks) {
            for (int x = -e; x <= e; x++) {
                for (int dz = -1; dz <= 1; dz++) {
                    set(x, Y - 1, t + dz, "gravel");
                    set(x, Y, t + dz, "air");
                }
                set(x, Y, t, "rail[shape=east_west]");
                set(x, Y, t - 2, "yellow_concrete");
                set(x, Y, t + 2, "yellow_concrete");
            }
            // level crossings
            for (int cx : new int[]{-36, 0, 36})
                for (int x = cx - 1; x <= cx + 1; x++)
                    for (int dz = -1; dz <= 1; dz++) set(x, Y, t + dz, "spruce_planks");
        }
        // a train waits at the middle platform (between the level crossings)
        for (int x = -32; x <= -4; x++) {
            boolean gap = Math.floorMod(x + 32, 14) == 13;
            if (gap) continue;
            for (int dz = -1; dz <= 1; dz++) {
                fill(x, Y, -34 + dz, x, Y + 3, -34 + dz, "white_concrete");
                set(x, Y + 2, -34 + dz, dz == 0 ? "white_concrete" : (x % 2 == 0 ? "glass" : "red_concrete"));
                set(x, Y + 4, -34 + dz, "light_gray_concrete");
            }
        }
        // canopies over the platforms
        int[][] platforms = {{-44, -36}, {-32, -24}, {-20, -6}};
        for (int[] pf : platforms) {
            int mid = (pf[0] + pf[1]) / 2;
            for (int x = -50; x <= 50; x += 10) fill(x, Y + 1, mid, x, Y + 5, mid, "polished_deepslate_wall");
            for (int x = -e; x <= e; x++)
                for (int z = pf[0]; z <= pf[1]; z++) set(x, Y + 6, z, (x % 6 == 0) ? "glass" : "smooth_stone_slab");
            for (int x = -45; x <= 45; x += 10) {
                bench(x, mid, 3, true, "north");
            }
        }
        // the station building with three passages to the platforms, a tower over the middle one
        house(-e, -4, e, 4, 11, "bricks", "stone_bricks", false);
        house(-5, -4, 5, 4, 17, "bricks", "stone_bricks", false);
        for (int[] p : new int[][]{{-24, -20}, {-2, 2}, {20, 24}}) {
            fill(p[0], Y + 1, -4, p[1], Y + 4, 4, "air");
            fill(p[0] - 1, Y + 1, -4, p[0] - 1, Y + 5, 4, "stone_bricks");
            fill(p[1] + 1, Y + 1, -4, p[1] + 1, Y + 5, 4, "stone_bricks");
            fill(p[0], Y + 5, -4, p[1], Y + 5, 4, "stone_bricks");
            for (int z = -4; z <= 4; z++) for (int x = p[0]; x <= p[1]; x++) set(x, Y, z, "polished_granite");
        }
        // the square in front: houses around it, trees, a bus stop, a taxi rank, a kiosk and a clock column
        houses(-e, 51, e, e, 9, 14, true);
        houses(-e, 7, -51, 50, 9, 14, true);
        houses(51, 7, e, 50, 9, 14, true);
        for (int x : new int[]{-12, 12})
            for (int z = 18; z <= 42; z += 12) tree(x, z, 5, "birch_log", "birch_leaves");
        fill(0, Y + 1, 28, 0, Y + 6, 28, "chiseled_stone_bricks");
        set(0, Y + 7, 28, "lantern[hanging=false]");
        for (int k : new int[]{-1, 1}) {
            set(k, Y + 1, 28, "stone_brick_stairs[facing=" + (k < 0 ? "east" : "west") + "]");
            set(0, Y + 1, 28 + k, "stone_brick_stairs[facing=" + (k < 0 ? "south" : "north") + "]");
        }
        // bus stop
        fill(-40, Y + 1, 10, -34, Y + 3, 10, "glass");
        fill(-40, Y + 4, 10, -34, Y + 4, 12, "smooth_stone_slab");
        fill(-40, Y + 1, 12, -40, Y + 3, 12, "iron_bars");
        fill(-34, Y + 1, 12, -34, Y + 3, 12, "iron_bars");
        bench(-38, 11, 3, true, "north");
        // taxis
        for (int tx = 30; tx <= 42; tx += 6) {
            fill(tx, Y + 1, 12, tx + 3, Y + 1, 13, "yellow_concrete");
            fill(tx + 1, Y + 2, 12, tx + 2, Y + 2, 13, "glass");
        }
        // kiosk
        house(-22, 30, -18, 34, 3, "green_terracotta", "dark_oak_planks", true);
        for (int x = -40; x <= 40; x += 16) {
            lamp(x, 8);
            lamp(x, 48);
        }
        for (int z = 16; z <= 44; z += 14) {
            lamp(-48, z);
            lamp(48, z);
        }
        // police booth
        house(42, 34, 47, 40, 4, "light_blue_concrete", "white_concrete", false);
        jail(40, 42);
        car(36.5, 45, false);
        police(40, 37, 90f);
        station(Kind.CODE, -2, 0, 1, 0);
        station(Kind.CODE, 24, 0, -1, 0);
        station(Kind.WIRES, -48, -38, 1, 0);
        station(Kind.MEMORY, 22, -26, 0, -1);
        station(Kind.ORDER, -15, -10, 0, -1);
        station(Kind.CATCH, 30, -12, -1, 0);
        station(Kind.ORDER, -30, 20, 0, -1);
        station(Kind.MEMORY, 15, 40, 0, -1);
        station(Kind.WIRES, -48, 40, 1, 0);
        station(Kind.CATCH, 5, -42, 0, 1);
    }

    // ---------------------------------------------------------------- map 3: the city park

    private void park() {
        int e = 52;
        boolean[] path = new boolean[SIZE * SIZE];
        for (int x = -e; x <= e; x++)
            for (int z = -e; z <= e; z++) {
                double d = Math.sqrt(x * x + z * z);
                boolean p = Math.abs(x) <= 2 || Math.abs(z) <= 2 || d >= 25 && d <= 29 || Math.abs(x) >= 44 && Math.abs(x) <= 47 || Math.abs(z) >= 44 && Math.abs(z) <= 47
                        || Math.abs(Math.abs(x) - Math.abs(z)) <= 1 && d > 29 && d < 62;
                path[idx(x, z)] = p;
                set(x, Y, z, p ? pick("gravel", "gravel", "coarse_dirt") : "grass_block");
                set(x, Y - 1, z, "dirt");
            }
        // a hedge and an iron fence round the park, the town behind it
        for (int k = -e - 2; k <= e + 2; k++)
            for (int[] c : new int[][]{{k, -e - 1}, {k, e + 1}, {-e - 1, k}, {e + 1, k}}) {
                set(c[0], Y, c[1], "grass_block");
                fill(c[0], Y + 1, c[1], c[0], Y + 2, c[1], "oak_leaves[persistent=true]");
                set(c[0], Y + 3, c[1], "oak_leaves[persistent=true]");
            }
        houses(-62, -62, 62, -56, 10, 16, false);
        houses(-62, 56, 62, 62, 10, 16, false);
        houses(-62, -55, -56, 55, 10, 16, false);
        houses(56, -55, 62, 55, 10, 16, false);
        for (int k = -60; k <= 60; k++)
            for (int[] c : new int[][]{{k, -55}, {k, 55}, {-55, k}, {55, k}}) set(c[0], Y, c[1], "stone_bricks");
        // the pond with a bridge
        for (int x = 14; x <= 38; x++)
            for (int z = -38; z <= -14; z++) {
                double dx = (x - 26) / 9.0, dz = (z + 26) / 7.0;
                double d = dx * dx + dz * dz;
                if (d > 1.25 || path[idx(x, z)]) continue;
                if (d > 1.0) set(x, Y, z, "sand");
                else {
                    set(x, Y - 1, z, "clay");
                    set(x, Y, z, "water");
                    if (r.nextInt(12) == 0) set(x, Y + 1, z, "lily_pad");
                }
            }
        for (int x = 15; x <= 37; x++) for (int z = -27; z <= -25; z++) {
            set(x, Y, z, "spruce_planks");
            set(x, Y + 1, z, "air");
        }
        for (int x = 15; x <= 37; x += 2) {
            set(x, Y + 1, -28, "spruce_fence");
            set(x, Y + 1, -24, "spruce_fence");
        }
        // the gazebo
        int gx = -26, gz = 26;
        for (int x = gx - 3; x <= gx + 3; x++) for (int z = gz - 3; z <= gz + 3; z++) set(x, Y, z, "spruce_planks");
        for (int[] c : new int[][]{{-3, -3}, {3, -3}, {-3, 3}, {3, 3}}) fill(gx + c[0], Y + 1, gz + c[1], gx + c[0], Y + 3, gz + c[1], "oak_fence");
        for (int x = gx - 4; x <= gx + 4; x++) for (int z = gz - 4; z <= gz + 4; z++) set(x, Y + 4, z, "dark_oak_slab");
        for (int x = gx - 2; x <= gx + 2; x++) for (int z = gz - 2; z <= gz + 2; z++) set(x, Y + 5, z, "dark_oak_slab");
        set(gx, Y + 6, gz, "lantern[hanging=false]");
        // the playground
        int px = 26, pz = 26;
        for (int x = px - 6; x <= px + 6; x++)
            for (int z = pz - 6; z <= pz + 6; z++) {
                set(x, Y, z, "sand");
                boolean edge = Math.abs(x - px) == 6 || Math.abs(z - pz) == 6;
                if (edge && Math.abs(x - px) > 1 && Math.abs(z - pz) > 1) set(x, Y + 1, z, "oak_fence");
            }
        fill(px - 2, Y + 1, pz, px - 2, Y + 3, pz, "oak_fence");
        fill(px + 2, Y + 1, pz, px + 2, Y + 3, pz, "oak_fence");
        fill(px - 2, Y + 4, pz, px + 2, Y + 4, pz, "oak_slab");
        set(px - 1, Y + 3, pz, "oak_fence");
        set(px + 1, Y + 3, pz, "oak_fence");
        set(px + 3, Y + 1, pz + 3, "oak_log");
        set(px - 3, Y + 1, pz - 3, "oak_log");
        // a fountain in the middle, benches, lamps
        fountain(0, 0, 5);
        for (int s : new int[]{-1, 1}) {
            bench(-1, 8 * s, 3, true, s < 0 ? "north" : "south");
            bench(8 * s, -1, 3, false, s < 0 ? "west" : "east");
        }
        for (int k = 10; k <= 40; k += 10)
            for (int s : new int[]{-1, 1}) {
                lamp(3, k * s);
                lamp(k * s, 3);
            }
        for (int a = 0; a < 360; a += 30) {
            int lx = (int) Math.round(Math.cos(Math.toRadians(a)) * 30), lz = (int) Math.round(Math.sin(Math.toRadians(a)) * 30);
            if (!path[idx(lx, lz)]) lamp(lx, lz);
        }
        // stations (before the trees, so no tree grows on them)
        station(Kind.CATCH, -4, 12, 1, 0);
        station(Kind.WIRES, 40, -3, 0, -1);
        station(Kind.CODE, -36, 4, 0, 1);
        station(Kind.ORDER, -26, 22, 0, 1);
        station(Kind.MEMORY, 22, 26, -1, 0);
        station(Kind.CODE, 26, -16, 0, -1);
        station(Kind.ORDER, 4, -35, 1, 0);
        station(Kind.MEMORY, -30, -30, 1, 0);
        station(Kind.WIRES, 30, 42, 0, 1);
        station(Kind.CATCH, -42, -48, 0, 1);
        police(0, 49, 180f);
        jail(6, 36);
        car(15.5, 39.5, false);
        // trees and bushes on the grass, flowers along the paths
        String[] flowers = {"poppy", "dandelion", "cornflower", "allium", "azure_bluet", "oxeye_daisy", "red_tulip", "orange_tulip"};
        for (int i = 0; i < 900; i++) {
            int x = r.nextInt(e * 2 + 1) - e, z = r.nextInt(e * 2 + 1) - e;
            if (!grassFree(path, x, z, 3)) continue;
            int kind = r.nextInt(10);
            if (kind < 2 && grassFree(path, x, z, 4)) tree(x, z, 5 + r.nextInt(2), r.nextBoolean() ? "oak_log" : "birch_log", r.nextBoolean() ? "oak_leaves" : "birch_leaves");
            else if (kind < 3) set(x, Y + 1, z, "azalea_leaves[persistent=true]");
            else if (kind < 7 && building && world.getBlockAt(x, Y + 1, z).getType().isAir()) set(x, Y + 1, z, pick(flowers));
        }
    }

    /** Grass with no path, pond, station or building within {@code d} blocks. */
    private boolean grassFree(boolean[] path, int x, int z, int d) {
        if (!building) return false;
        for (int dx = -d; dx <= d; dx++)
            for (int dz = -d; dz <= d; dz++) {
                int ax = x + dx, az = z + dz;
                if (Math.abs(ax) > HALF || Math.abs(az) > HALF || path[idx(ax, az)]) return false;
                if (world.getBlockAt(ax, Y, az).getType() != Material.GRASS_BLOCK) return false;
                if (dx * dx + dz * dz <= 4 && !world.getBlockAt(ax, Y + 1, az).getType().isAir() && !world.getBlockAt(ax, Y + 1, az).isPassable()) return false;
            }
        for (Station s : stations) if (Math.abs(s.bx() - x) <= d + 1 && Math.abs(s.bz() - z) <= d + 1) return false;
        return true;
    }

    // ---------------------------------------------------------------- the walking grid

    static int idx(int x, int z) {
        return (x + HALF) * SIZE + (z + HALF);
    }

    public boolean walkable(int x, int z) {
        return Math.abs(x) <= HALF && Math.abs(z) <= HALF && walk[idx(x, z)];
    }

    private static boolean clear(Block b) {
        return b.isPassable() && !b.isLiquid() && b.getType() != Material.COBWEB && b.getType() != Material.POWDER_SNOW;
    }

    /** Every cell people can stand on that is reachable from the police spawn. */
    private void scan() {
        boolean[] can = new boolean[SIZE * SIZE];
        for (int x = -HALF; x <= HALF; x++)
            for (int z = -HALF; z <= HALF; z++) {
                Block ground = world.getBlockAt(x, Y, z);
                can[idx(x, z)] = ground.getType().isSolid() && clear(world.getBlockAt(x, Y + 1, z)) && clear(world.getBlockAt(x, Y + 2, z));
            }
        Arrays.fill(walk, false);
        ArrayDeque<int[]> q = new ArrayDeque<>();
        if (can[idx(policeX, policeZ)]) {
            walk[idx(policeX, policeZ)] = true;
            q.add(new int[]{policeX, policeZ});
        }
        List<Integer> list = new ArrayList<>();
        while (!q.isEmpty()) {
            int[] c = q.poll();
            list.add(idx(c[0], c[1]));
            for (int[] d : DIRS4) {
                int nx = c[0] + d[0], nz = c[1] + d[1];
                if (Math.abs(nx) > HALF || Math.abs(nz) > HALF) continue;
                int i = idx(nx, nz);
                if (!can[i] || walk[i]) continue;
                walk[i] = true;
                q.add(new int[]{nx, nz});
            }
        }
        cells = list.stream().mapToInt(Integer::intValue).toArray();
        stations.removeIf(s -> !walkable(s.sx(), s.sz()));
    }

    private static final int[][] DIRS4 = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
    private static final int[][] DIRS8 = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}, {1, 1}, {1, -1}, {-1, 1}, {-1, -1}};

    public int cellCount() {
        return cells.length;
    }

    /** A random cell {x, z}. */
    public int[] randomCell(Random rnd) {
        if (cells.length == 0) return new int[]{policeX, policeZ};
        int i = cells[rnd.nextInt(cells.length)];
        return new int[]{i / SIZE - HALF, i % SIZE - HALF};
    }

    /** A random cell between {@code min} and {@code max} blocks away from (x, z), else any. */
    public int[] randomCellNear(Random rnd, double x, double z, double min, double max) {
        for (int k = 0; k < 40; k++) {
            int[] c = randomCell(rnd);
            double d = Math.hypot(c[0] + 0.5 - x, c[1] + 0.5 - z);
            if (d >= min && d <= max) return c;
        }
        return randomCell(rnd);
    }

    public Location police() {
        return new Location(world, policeX + 0.5, Y + 1, policeZ + 0.5, policeYaw, 0f);
    }

    public Location at(int x, int z) {
        return new Location(world, x + 0.5, Y + 1, z + 0.5);
    }

    private int[] prev = new int[SIZE * SIZE];
    private int[] seen = new int[SIZE * SIZE];
    private int stamp;

    /** The way from (fx, fz) to the cell (tx, tz): a few straight legs over walkable ground, or null. */
    public List<double[]> route(double fx, double fz, int tx, int tz) {
        int sx = (int) Math.floor(fx), sz = (int) Math.floor(fz);
        if (!walkable(sx, sz) || !walkable(tx, tz)) return null;
        int start = idx(sx, sz), goal = idx(tx, tz);
        stamp++;
        ArrayDeque<Integer> q = new ArrayDeque<>();
        q.add(start);
        seen[start] = stamp;
        prev[start] = -1;
        boolean found = start == goal;
        while (!q.isEmpty() && !found) {
            int c = q.poll();
            int cx = c / SIZE - HALF, cz = c % SIZE - HALF;
            for (int[] d : DIRS8) {
                int nx = cx + d[0], nz = cz + d[1];
                if (!walkable(nx, nz)) continue;
                // no cutting corners
                if (d[0] != 0 && d[1] != 0 && (!walkable(cx + d[0], cz) || !walkable(cx, cz + d[1]))) continue;
                int n = idx(nx, nz);
                if (seen[n] == stamp) continue;
                seen[n] = stamp;
                prev[n] = c;
                if (n == goal) {
                    found = true;
                    break;
                }
                q.add(n);
            }
        }
        if (!found) return null;
        List<int[]> raw = new ArrayList<>();
        for (int c = goal; c != -1; c = prev[c]) raw.add(0, new int[]{c / SIZE - HALF, c % SIZE - HALF});
        // keep only the corners that a straight line can't skip
        List<double[]> out = new ArrayList<>();
        double cx = fx, cz = fz;
        int i = 0;
        while (i < raw.size() - 1) {
            int j = raw.size() - 1;
            while (j > i + 1 && !sight(cx, cz, raw.get(j)[0] + 0.5, raw.get(j)[1] + 0.5)) j--;
            double nx = raw.get(j)[0] + 0.5 + (r.nextDouble() - 0.5) * 0.4, nz = raw.get(j)[1] + 0.5 + (r.nextDouble() - 0.5) * 0.4;
            if (j == raw.size() - 1) {
                nx = raw.get(j)[0] + 0.5;
                nz = raw.get(j)[1] + 0.5;
            }
            out.add(new double[]{nx, nz});
            cx = nx;
            cz = nz;
            i = j;
        }
        if (out.isEmpty()) out.add(new double[]{tx + 0.5, tz + 0.5});
        return out;
    }

    /** A straight walk from a to b stays on walkable cells (with a little room to the sides). */
    private boolean sight(double ax, double az, double bx, double bz) {
        double d = Math.hypot(bx - ax, bz - az);
        int n = (int) Math.ceil(d / 0.25);
        for (int k = 0; k <= n; k++) {
            double t = n == 0 ? 0 : k / (double) n;
            double x = ax + (bx - ax) * t, z = az + (bz - az) * t;
            for (double[] o : CORNERS)
                if (!walkable((int) Math.floor(x + o[0]), (int) Math.floor(z + o[1]))) return false;
        }
        return true;
    }

    private static final double[][] CORNERS = {{0.3, 0.3}, {-0.3, 0.3}, {0.3, -0.3}, {-0.3, -0.3}};
}
