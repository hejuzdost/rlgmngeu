package eu.theredline.core.bw;

import eu.theredline.core.ttt.VoidGenerator;
import org.bukkit.Bukkit;
import org.bukkit.GameRules;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.TreeType;
import org.bukkit.World;
import org.bukkit.WorldCreator;
import org.bukkit.block.data.BlockData;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

/**
 * The BedWars maps: four team islands, four diamond islands and a big middle island with two
 * emerald generators. Every map uses the same positions (so the game logic is shared) but has
 * its own blocks, trees, gates and centrepiece:
 * Sakura Isles (cherry blossoms and a pagoda), Frozen Harbor (snow, ice and a lighthouse) and
 * Desert Oasis (sand, sandstone and a pyramid).
 */
public final class BwMap {
    public enum Theme {
        SAKURA("Sakura Isles", "bw_sakura", 4, 6000),
        FROST("Frozen Harbor", "bw_frost", 1, 13000),
        DESERT("Desert Oasis", "bw_desert", 1, 6000);

        public final String name, world;
        final int version;
        final long time;

        Theme(String name, String world, int version, long time) {
            this.name = name;
            this.world = world;
            this.version = version;
            this.time = time;
        }
    }

    /** The first map's world (kept for code that only needs "a" BedWars world). */
    public static final String WORLD = "bw_sakura";
    public static final String NAME = "Sakura Isles";
    public static final int Y = 64, VOID_Y = 35, BUILD_TOP = 100, LIMIT = 85;
    public static final List<int[]> DIAMONDS = List.of(new int[]{32, 32}, new int[]{-32, 32}, new int[]{32, -32}, new int[]{-32, -32});
    public static final List<int[]> EMERALDS = List.of(new int[]{0, 5}, new int[]{0, -5});

    private final World w;
    private final Theme theme;
    private final Random rnd = new Random(7);
    private final Map<String, BlockData> cache = new HashMap<>();

    private BwMap(World w, Theme theme) {
        this.w = w;
        this.theme = theme;
    }

    public static boolean isWorld(String name) {
        return name.startsWith("bw_");
    }

    public static World load(Plugin plugin) {
        return load(plugin, Theme.SAKURA);
    }

    public static World load(Plugin plugin, Theme theme) {
        return load(plugin, theme, 1);
    }

    /** Server 1 uses the plain world name, the extra servers add "_2", "_3"... */
    public static World load(Plugin plugin, Theme theme, int id) {
        World w = new WorldCreator(eu.theredline.core.MapEdits.restore(theme.world + (id > 1 ? "_" + id : ""))).generator(new VoidGenerator()).generateStructures(false).createWorld();
        prepare(w, theme.time);
        w.setSpawnLocation(0, Y + 20, 0);

        NamespacedKey key = new NamespacedKey(plugin, "bw_map_version");
        Integer built = w.getPersistentDataContainer().get(key, PersistentDataType.INTEGER);
        if (built == null || built != theme.version) {
            long t = System.currentTimeMillis();
            new BwMap(w, theme).build(built != null);
            w.getPersistentDataContainer().set(key, PersistentDataType.INTEGER, theme.version);
            w.save();
            plugin.getLogger().info("Built the BedWars map " + theme.name + " (#" + id + ") in " + (System.currentTimeMillis() - t) + " ms");
        }
        return w;
    }

    /** The game rules every BedWars world uses (no mobs, weather or time, instant respawn...). */
    static void prepare(World w, long time) {
        w.setGameRule(GameRules.ADVANCE_TIME, false);
        w.setGameRule(GameRules.ADVANCE_WEATHER, false);
        w.setGameRule(GameRules.SPAWN_MOBS, false);
        w.setGameRule(GameRules.SPAWN_MONSTERS, false);
        w.setGameRule(GameRules.SPAWN_PHANTOMS, false);
        w.setGameRule(GameRules.SPAWN_PATROLS, false);
        w.setGameRule(GameRules.SPAWN_WANDERING_TRADERS, false);
        w.setGameRule(GameRules.MOB_GRIEFING, false);
        w.setGameRule(GameRules.RANDOM_TICK_SPEED, 0);
        w.setGameRule(GameRules.FIRE_SPREAD_RADIUS_AROUND_PLAYER, 0);
        w.setGameRule(GameRules.SHOW_DEATH_MESSAGES, false);
        w.setGameRule(GameRules.SHOW_ADVANCEMENT_MESSAGES, false);
        w.setGameRule(GameRules.IMMEDIATE_RESPAWN, true);
        w.setGameRule(GameRules.PROJECTILES_CAN_BREAK_BLOCKS, false);
        w.setTime(time);
        w.setStorm(false);
    }

    // ---------------------------------------------------------------- positions

    public static Location spawn(World w, BwTeam t) {
        return new Location(w, t.wx(0, 2) + 0.5, Y + 1, t.wz(0, 2) + 0.5, t.yaw(), 0);
    }

    public static Location generator(World w, BwTeam t) {
        return new Location(w, t.wx(0, 6) + 0.5, Y + 1.2, t.wz(0, 6) + 0.5);
    }

    /** Foot and head of the team's bed. */
    public static int[][] bed(BwTeam t) {
        return new int[][]{{t.wx(0, -5), t.wz(0, -5)}, {t.wx(0, -6), t.wz(0, -6)}};
    }

    public static Location shop(World w, BwTeam t) {
        return new Location(w, t.wx(5, 3) + 0.5, Y + 1, t.wz(5, 3) + 0.5, t.yaw(), 0);
    }

    public static Location upgrades(World w, BwTeam t) {
        return new Location(w, t.wx(-5, 3) + 0.5, Y + 1, t.wz(-5, 3) + 0.5, t.yaw(), 0);
    }

    // ---------------------------------------------------------------- palette

    private String grass() {
        return switch (theme) {
            case SAKURA -> pick("grass_block", "grass_block", "grass_block", "moss_block");
            case FROST -> pick("snow_block", "snow_block", "snow_block", "packed_ice");
            case DESERT -> pick("sand", "sand", "sand", "red_sand");
        };
    }

    private String sub() {
        return switch (theme) {
            case SAKURA -> "dirt";
            case FROST -> "packed_ice";
            case DESERT -> "sandstone";
        };
    }

    private String rock() {
        return switch (theme) {
            case SAKURA -> pick("stone", "stone", "andesite", "cobblestone", "mossy_cobblestone");
            case FROST -> pick("stone", "stone", "andesite", "packed_ice", "diorite");
            case DESERT -> pick("sandstone", "sandstone", "terracotta", "orange_terracotta", "smooth_sandstone");
        };
    }

    private String plank() {
        return switch (theme) {
            case SAKURA -> "cherry_planks";
            case FROST -> "spruce_planks";
            case DESERT -> "cut_sandstone";
        };
    }

    private String path() {
        return switch (theme) {
            case SAKURA -> "stone_bricks";
            case FROST -> "polished_diorite";
            case DESERT -> "smooth_sandstone";
        };
    }

    private String fence() {
        return switch (theme) {
            case SAKURA -> "cherry_fence";
            case FROST -> "spruce_fence";
            case DESERT -> "acacia_fence";
        };
    }

    // ---------------------------------------------------------------- build helpers

    private void set(int x, int y, int z, String s) {
        w.getBlockAt(x, y, z).setBlockData(cache.computeIfAbsent(s, k -> Bukkit.createBlockData(k.contains(":") ? k : "minecraft:" + k)), false);
    }

    private String pick(String... o) {
        return o[rnd.nextInt(o.length)];
    }

    /** A floating island: the map's ground on top, rock tapering into a point underneath. */
    private void island(int cx, int cz, double r, java.util.function.BiFunction<Integer, Integer, String> top) {
        int ri = (int) Math.ceil(r + 2);
        for (int x = -ri; x <= ri; x++) {
            for (int z = -ri; z <= ri; z++) {
                double d = Math.sqrt(x * x + z * z);
                double edge = r + 1.2 * Math.sin(Math.atan2(z, x) * 5 + cx);
                if (d > edge) continue;
                int depth = 2 + (int) Math.round((1 - d / edge) * r * 1.3) + rnd.nextInt(2);
                for (int k = 1; k <= depth; k++) set(cx + x, Y - k, cz + z, k <= 2 ? sub() : rock());
                set(cx + x, Y, cz + z, top.apply(x, z));
            }
        }
    }

    private void tree(int x, int z) {
        switch (theme) {
            case SAKURA -> {
                set(x, Y, z, "grass_block");
                w.generateTree(new Location(w, x, Y + 1, z), TreeType.CHERRY);
            }
            case FROST -> {
                set(x, Y, z, "podzol");
                w.generateTree(new Location(w, x, Y + 1, z), TreeType.REDWOOD);
            }
            case DESERT -> {
                // a palm: a leaning acacia over a patch of grass, or a cactus
                if (rnd.nextInt(3) == 0) {
                    set(x, Y, z, "sand");
                    for (int y = Y + 1; y <= Y + 2 + rnd.nextInt(2); y++) set(x, y, z, "cactus");
                } else {
                    set(x, Y, z, "grass_block");
                    w.generateTree(new Location(w, x, Y + 1, z), TreeType.ACACIA);
                }
            }
        }
    }

    // ---------------------------------------------------------------- build

    private void build(boolean clear) {
        // start from empty sky so nothing of an older version stays behind (a brand-new world is empty)
        if (clear) for (int x = -72; x <= 72; x++) for (int z = -72; z <= 72; z++) for (int y = Y - 26; y <= Y + 30; y++)
            if (!w.getBlockAt(x, y, z).getType().isAir()) set(x, y, z, "air");
        for (BwTeam t : List.of(BwTeam.RED, BwTeam.BLUE, BwTeam.GREEN, BwTeam.YELLOW)) base(t);
        for (int[] d : DIAMONDS) {
            island(d[0], d[1], 5.5, (x, z) -> Math.abs(x) <= 1 && Math.abs(z) <= 1 ? "diamond_block" : grass());
            set(d[0], Y, d[1], "diamond_block");
            tree(d[0] + 3 * Integer.signum(d[0]), d[1] + 3 * Integer.signum(d[1]));
            lantern(d[0] - 3 * Integer.signum(d[0]), d[1] + 2 * Integer.signum(d[1]));
        }
        middle();
    }

    private void base(BwTeam t) {
        String terra = t.concrete().name().toLowerCase();
        island(t.x, t.z, 10.5, (x, z) -> {
            double d = Math.sqrt(x * x + z * z);
            if (d <= 3.6) return terra;
            if (d <= 5) return plank();
            if (d <= 6) return path();
            return grass();
        });
        // generator pad
        for (int u = -1; u <= 1; u++) for (int d = 5; d <= 7; d++) set(t.wx(u, d), Y, t.wz(u, d), u == 0 && d == 6 ? "iron_block" : "polished_andesite");
        // bed, behind the spawn, head pointing away from the middle
        placeBed(w, t);
        // team chest and ender chest
        String chestFace = t.inZ() > 0 ? "south" : t.inZ() < 0 ? "north" : t.inX() > 0 ? "east" : "west";
        set(t.wx(3, -2), Y + 1, t.wz(3, -2), "chest[facing=" + chestFace + "]");
        set(t.wx(-3, -2), Y + 1, t.wz(-3, -2), "ender_chest[facing=" + chestFace + "]");
        // lantern posts and trees behind the base
        for (int u : new int[]{-4, 4}) {
            set(t.wx(u, 6), Y + 1, t.wz(u, 6), fence());
            set(t.wx(u, 6), Y + 2, t.wz(u, 6), fence());
            set(t.wx(u, 6), Y + 3, t.wz(u, 6), theme == Theme.FROST ? "sea_lantern" : "lantern");
        }
        tree(t.wx(-6, -6), t.wz(-6, -6));
        tree(t.wx(6, -6), t.wz(6, -6));
        gate(t);
        lantern(t.wx(-7, 0), t.wz(-7, 0));
        lantern(t.wx(7, 0), t.wz(7, 0));
    }

    /** The gate where the team bridges out towards the middle: a torii, an ice arch or a sandstone arch. */
    private void gate(BwTeam t) {
        String pillar = switch (theme) {
            case SAKURA -> "red_concrete";
            case FROST -> "packed_ice";
            case DESERT -> "chiseled_sandstone";
        };
        String beam = switch (theme) {
            case SAKURA -> "polished_blackstone";
            case FROST -> "blue_ice";
            case DESERT -> "cut_red_sandstone";
        };
        String beamEnd = switch (theme) {
            case SAKURA -> "polished_blackstone_slab[type=top]";
            case FROST -> "snow_block";
            case DESERT -> "red_sandstone_slab[type=top]";
        };
        for (int u : new int[]{-3, 3}) {
            set(t.wx(u, 8), Y, t.wz(u, 8), beam);
            for (int y = Y + 1; y <= Y + 5; y++) set(t.wx(u, 8), y, t.wz(u, 8), pillar);
        }
        for (int u = -3; u <= 3; u++) set(t.wx(u, 8), Y + 4, t.wz(u, 8), theme == Theme.DESERT ? "orange_terracotta" : pillar);
        for (int u = -4; u <= 4; u++) set(t.wx(u, 8), Y + 6, t.wz(u, 8), Math.abs(u) == 4 ? beamEnd : beam);
        set(t.wx(0, 8), Y + 5, t.wz(0, 8), theme == Theme.FROST ? "sea_lantern" : pillar);
    }

    /** A stone lantern (toro), an ice lantern or a sandstone torch pillar. */
    private void lantern(int x, int z) {
        switch (theme) {
            case SAKURA -> {
                set(x, Y, z, "stone_bricks");
                set(x, Y + 1, z, "stone_brick_wall");
                set(x, Y + 2, z, "chiseled_stone_bricks");
                set(x, Y + 3, z, "lantern[hanging=true]");
                set(x, Y + 4, z, "stone_brick_slab[type=bottom]");
            }
            case FROST -> {
                set(x, Y, z, "packed_ice");
                set(x, Y + 1, z, "packed_ice");
                set(x, Y + 2, z, "sea_lantern");
                set(x, Y + 3, z, "snow_block");
            }
            case DESERT -> {
                set(x, Y, z, "smooth_sandstone");
                set(x, Y + 1, z, "sandstone_wall");
                set(x, Y + 2, z, "chiseled_sandstone");
                set(x, Y + 3, z, "torch");
            }
        }
    }

    /** Also used to put the beds back after a game. */
    public static void placeBed(World w, BwTeam t) {
        String facing = t.inZ() > 0 ? "north" : t.inZ() < 0 ? "south" : t.inX() > 0 ? "west" : "east";
        int[][] b = bed(t);
        String bed = t.bed().name().toLowerCase();
        w.getBlockAt(b[1][0], Y + 1, b[1][1]).setBlockData(Bukkit.createBlockData("minecraft:" + bed + "[facing=" + facing + ",part=head]"), false);
        w.getBlockAt(b[0][0], Y + 1, b[0][1]).setBlockData(Bukkit.createBlockData("minecraft:" + bed + "[facing=" + facing + ",part=foot]"), false);
    }

    private void middle() {
        String centre = switch (theme) {
            case SAKURA -> "chiseled_stone_bricks";
            case FROST -> "blue_ice";
            case DESERT -> "chiseled_sandstone";
        };
        String ringA = theme == Theme.SAKURA ? "stone_bricks" : theme == Theme.FROST ? "packed_ice" : "smooth_sandstone";
        String ringB = theme == Theme.SAKURA ? "polished_andesite" : theme == Theme.FROST ? "snow_block" : "cut_sandstone";
        island(0, 0, 12.5, (x, z) -> {
            double d = Math.sqrt(x * x + z * z);
            if (d <= 2.5) return centre;
            if (d <= 8) return ((int) d) % 2 == 0 ? ringA : ringB;
            return grass();
        });
        for (int[] e : EMERALDS) {
            set(e[0], Y, e[1], "emerald_block");
            for (int[] o : new int[][]{{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) set(e[0] + o[0], Y, e[1] + o[1], "polished_diorite");
        }
        switch (theme) {
            case SAKURA -> pagoda();
            case FROST -> lighthouse();
            case DESERT -> pyramid();
        }
        lantern(9, 0);
        lantern(-9, 0);
        for (int[] o : new int[][]{{7, 7}, {-7, -7}, {7, -7}, {-7, 7}}) tree(o[0], o[1]);
    }

    /** A three-tier pagoda: open ground floor, roofs stepping in, a golden finial on top. */
    private void pagoda() {
        int[][] tiers = {{3, 1, 4, 4}, {2, 6, 3, 3}, {1, 10, 2, 2}}; // pillar offset, first pillar y, roof half-size, pillar height
        for (int[] tier : tiers) {
            int p = tier[0], y0 = Y + tier[1], r = tier[2];
            for (int[] o : new int[][]{{p, p}, {p, -p}, {-p, p}, {-p, -p}})
                for (int y = y0; y < y0 + tier[3]; y++) set(o[0], y, o[1], "stripped_cherry_log");
            int ry = y0 + tier[3];
            for (int x = -r; x <= r; x++) for (int z = -r; z <= r; z++) {
                boolean edge = Math.abs(x) == r || Math.abs(z) == r;
                set(x, ry, z, edge ? "deepslate_tile_slab[type=bottom]" : (Math.abs(x) == r - 1 || Math.abs(z) == r - 1) ? "deepslate_tiles" : "cherry_planks");
            }
            for (int[] o : new int[][]{{r, r}, {r, -r}, {-r, r}, {-r, -r}}) {
                set(o[0], ry, o[1], "deepslate_tile_stairs[facing=" + (o[1] > 0 ? "north" : "south") + "]");
                set(o[0], ry - 1, o[1], "lantern[hanging=true]");
            }
        }
        for (int y = Y + 13; y <= Y + 14; y++) set(0, y, 0, "gold_block");
        set(0, Y + 15, 0, "end_rod");
        set(0, Y + 4, 0, "lantern[hanging=true]");
    }

    /** A red and white lighthouse on four legs, so players can walk through underneath. */
    private void lighthouse() {
        for (int[] o : new int[][]{{2, 2}, {2, -2}, {-2, 2}, {-2, -2}})
            for (int y = Y + 1; y <= Y + 3; y++) set(o[0], y, o[1], "spruce_log");
        for (int x = -2; x <= 2; x++) for (int z = -2; z <= 2; z++) set(x, Y + 4, z, "spruce_planks");
        for (int y = Y + 5; y <= Y + 15; y++) {
            String c = ((y - Y) / 2) % 2 == 0 ? "red_concrete" : "white_concrete";
            for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++) set(x, y, z, (x == 0 && z == 0) ? "air" : c);
        }
        for (int x = -2; x <= 2; x++) for (int z = -2; z <= 2; z++) set(x, Y + 16, z, Math.abs(x) == 2 || Math.abs(z) == 2 ? "spruce_slab[type=bottom]" : "spruce_planks");
        for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++) set(x, Y + 17, z, x == 0 && z == 0 ? "sea_lantern" : "light_blue_stained_glass");
        for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++) set(x, Y + 18, z, "red_concrete");
        set(0, Y + 19, 0, "lightning_rod");
    }

    /** A stepped sandstone pyramid on pillars (walk-through ground floor) with a golden cap. */
    private void pyramid() {
        for (int[] o : new int[][]{{3, 3}, {3, -3}, {-3, 3}, {-3, -3}})
            for (int y = Y + 1; y <= Y + 3; y++) set(o[0], y, o[1], "chiseled_sandstone");
        for (int step = 0; step <= 4; step++) {
            int r = 4 - step, y = Y + 4 + step;
            for (int x = -r; x <= r; x++) for (int z = -r; z <= r; z++)
                set(x, y, z, Math.abs(x) == r || Math.abs(z) == r ? (step % 2 == 0 ? "smooth_sandstone" : "cut_sandstone") : "sandstone");
        }
        set(0, Y + 9, 0, "gold_block");
        set(0, Y + 10, 0, "end_rod");
        for (int[] o : new int[][]{{4, 0}, {-4, 0}, {0, 4}, {0, -4}}) set(o[0], Y + 4, o[1], "orange_terracotta");
        set(0, Y + 3, 0, "lantern[hanging=true]");
    }
}
