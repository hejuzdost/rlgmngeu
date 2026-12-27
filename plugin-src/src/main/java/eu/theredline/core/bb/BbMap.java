package eu.theredline.core.bb;

import eu.theredline.core.VoidGenerator;
import org.bukkit.Bukkit;
import org.bukkit.Difficulty;
import org.bukkit.GameRules;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.WorldCreator;
import org.bukkit.block.data.BlockData;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;

import java.util.HashMap;
import java.util.Map;
import java.util.Random;

/**
 * "Builder's Isles": sixteen floating build plots in a 4x4 grid. Each plot is a 21x21 grass floor
 * on a little island, with a quartz rim and invisible walls and ceiling that keep builders inside.
 */
public final class BbMap {
    public static final String WORLD = "bb_isles";
    public static final String NAME = "Builder's Isles";
    private static final int VERSION = 2;
    public static final int PLOTS = 16, Y = 64, HALF = 10, HEIGHT = 30, SPACING = 48;

    private final World w;
    private final Map<String, BlockData> cache = new HashMap<>();

    private BbMap(World w) {
        this.w = w;
    }

    public static World load(Plugin plugin, int id) {
        World w = new WorldCreator(eu.theredline.core.MapEdits.restore(WORLD + (id > 1 ? "_" + id : ""))).generator(new VoidGenerator()).generateStructures(false).createWorld();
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
        w.setGameRule(GameRules.PROJECTILES_CAN_BREAK_BLOCKS, false);
        w.setGameRule(GameRules.FALL_DAMAGE, false);
        w.setGameRule(GameRules.PVP, false);
        w.setGameRule(GameRules.KEEP_INVENTORY, true);
        w.setGameRule(GameRules.IMMEDIATE_RESPAWN, true);
        w.setDifficulty(Difficulty.PEACEFUL);
        w.setTime(6000);
        w.setStorm(false);
        w.setSpawnLocation(0, Y + 10, 0);

        NamespacedKey key = new NamespacedKey(plugin, "bb_map_version");
        NamespacedKey dirty = new NamespacedKey(plugin, "bb_dirty");
        Integer built = w.getPersistentDataContainer().get(key, PersistentDataType.INTEGER);
        boolean crashed = w.getPersistentDataContainer().has(dirty, PersistentDataType.BYTE);
        if (built == null || built != VERSION) {
            long t = System.currentTimeMillis();
            w.getPersistentDataContainer().set(key, PersistentDataType.INTEGER, VERSION);
            BbMap m = new BbMap(w);
            java.util.List<Runnable> jobs = new java.util.ArrayList<>();
            for (int i = 0; i < PLOTS; i++) {
                int plot = i;
                jobs.add(() -> m.build(plot));
            }
            jobs.add(() -> BbScene.draw(m::put));
            eu.theredline.core.Worlds.spread(plugin, jobs, id == 1, () -> {
                w.save();
                plugin.getLogger().info("Built the Build Battle map " + NAME + " in " + (System.currentTimeMillis() - t) + " ms");
            });
        } else if (crashed) {
            BbMap m = new BbMap(w);
            for (int i = 0; i < PLOTS; i++) {
                m.resetPlot(i);
                biome(w, i, null);
            }
        }
        w.getPersistentDataContainer().remove(dirty);
        return w;
    }

    static void setDirty(Plugin plugin, World w, boolean on) {
        NamespacedKey dirty = new NamespacedKey(plugin, "bb_dirty");
        if (on) w.getPersistentDataContainer().set(dirty, PersistentDataType.BYTE, (byte) 1);
        else w.getPersistentDataContainer().remove(dirty);
    }

    // ---------------------------------------------------------------- positions

    /** Centre of plot i (4x4 grid around 0,0). */
    public static int[] plot(int i) {
        int gx = i % 4, gz = i / 4;
        return new int[]{(int) ((gx - 1.5) * SPACING), (int) ((gz - 1.5) * SPACING)};
    }

    /** Where the builder appears: on the floor, a little south of the middle, looking north. */
    public static Location spawn(World w, int i) {
        int[] c = plot(i);
        return new Location(w, c[0] + 0.5, Y + 1, c[1] + 6.5, 180, 0);
    }

    /** Where everyone floats while a plot is judged: south of the plot, looking at it. */
    public static Location viewpoint(World w, int i) {
        int[] c = plot(i);
        return new Location(w, c[0] + 0.5, Y + 12, c[1] + HALF + 9.5, 180, 28);
    }

    /** Inside plot i's build space (floor included). */
    public static boolean inPlot(int i, int x, int y, int z) {
        int[] c = plot(i);
        return Math.abs(x - c[0]) <= HALF && Math.abs(z - c[1]) <= HALF && y >= Y && y <= Y + HEIGHT;
    }

    /** Which plot a position belongs to (its build space), or -1. */
    public static int plotAt(int x, int y, int z) {
        for (int i = 0; i < PLOTS; i++) if (inPlot(i, x, y, z)) return i;
        return -1;
    }

    // ---------------------------------------------------------------- building

    private BlockData data(String s) {
        return cache.computeIfAbsent(s, Bukkit::createBlockData);
    }

    private void put(int x, int y, int z, String s) {
        w.getBlockAt(x, y, z).setBlockData(data(s), false);
    }

    private void build(int i) {
        int[] c = plot(i);
        Random rnd = new Random(500 + i);
        int r = HALF + 1;
        // the island under the plot
        double p1 = rnd.nextDouble() * 6.3;
        for (int dx = -r - 3; dx <= r + 3; dx++) for (int dz = -r - 3; dz <= r + 3; dz++) {
            double d = Math.sqrt(dx * dx + dz * dz), a = Math.atan2(dz, dx);
            double edge = r + 2.5 + 0.8 * Math.sin(3 * a + p1);
            boolean square = Math.abs(dx) <= r && Math.abs(dz) <= r;
            if (!square && d > edge) continue;
            int depth = 2 + (int) Math.round(Math.max(0, edge - d) * 0.9 + rnd.nextDouble() * 2);
            for (int k = 1; k <= depth; k++) put(c[0] + dx, Y - k, c[1] + dz, k <= 2 ? "dirt" : rnd.nextInt(8) == 0 ? "andesite" : "stone");
            if (!square) put(c[0] + dx, Y, c[1] + dz, "grass_block");
            if (!square && rnd.nextInt(6) == 0) put(c[0] + dx, Y + 1, c[1] + dz, rnd.nextInt(4) == 0 ? "poppy" : "short_grass");
        }
        // the quartz rim with lanterns on the corners
        for (int dx = -r; dx <= r; dx++) for (int dz = -r; dz <= r; dz++) {
            if (Math.abs(dx) != r && Math.abs(dz) != r) continue;
            put(c[0] + dx, Y, c[1] + dz, (dx + dz) % 4 == 0 ? "chiseled_quartz_block" : "smooth_quartz");
        }
        for (int[] k : new int[][]{{r, r}, {r, -r}, {-r, r}, {-r, -r}}) put(c[0] + k[0], Y + 1, c[1] + k[1], "lantern");
        // invisible walls and ceiling one block outside the rim
        int b = r + 1;
        for (int dx = -b; dx <= b; dx++) for (int dz = -b; dz <= b; dz++) {
            boolean wall = Math.abs(dx) == b || Math.abs(dz) == b;
            if (wall) for (int y = Y - 2; y <= Y + HEIGHT + 1; y++) put(c[0] + dx, y, c[1] + dz, "barrier");
            put(c[0] + dx, Y + HEIGHT + 1, c[1] + dz, "barrier");
        }
        resetPlot(i);
    }

    /** The island round plot i in a player's style. The floor, the walls and the build space stay as they are. */
    public static void style(World w, int i, eu.theredline.core.spb.SbStyle s) {
        new BbMap(w).paint(i, s);
    }

    private void paint(int i, eu.theredline.core.spb.SbStyle s) {
        boolean classic = s == eu.theredline.core.spb.SbStyle.CLASSIC;
        String top = classic ? "grass_block" : s.top(), under = classic ? "dirt" : s.under(), deep = classic ? "stone" : s.deep(), deep2 = classic ? "andesite" : s.deep2();
        int[] c = plot(i);
        Random rnd = new Random(500 + i);
        int r = HALF + 1, b = r + 1;
        double p1 = rnd.nextDouble() * 6.3;
        for (int dx = -r - 3; dx <= r + 3; dx++) for (int dz = -r - 3; dz <= r + 3; dz++) {
            boolean inWalls = Math.abs(dx) <= b && Math.abs(dz) <= b, wall = inWalls && (Math.abs(dx) == b || Math.abs(dz) == b);
            for (int y = Y - 22; y <= Y + 6; y++) {
                if (y >= Y - 2 && inWalls) continue;
                var at = w.getBlockAt(c[0] + dx, y, c[1] + dz);
                if (!at.getType().isAir()) at.setType(Material.AIR, false);
            }
            double d = Math.sqrt(dx * dx + dz * dz), a = Math.atan2(dz, dx);
            double edge = r + 2.5 + 0.8 * Math.sin(3 * a + p1);
            boolean square = Math.abs(dx) <= r && Math.abs(dz) <= r;
            if (!square && d > edge) continue;
            int depth = 2 + (int) Math.round(Math.max(0, edge - d) * 0.9 + rnd.nextDouble() * 2);
            for (int k = 1; k <= depth; k++) {
                if (wall && k <= 2) continue;
                put(c[0] + dx, Y - k, c[1] + dz, k <= 2 ? under : rnd.nextInt(8) == 0 ? deep2 : deep);
            }
            if (square || wall) continue;
            put(c[0] + dx, Y, c[1] + dz, top);
            if (classic) {
                if (rnd.nextInt(6) == 0) put(c[0] + dx, Y + 1, c[1] + dz, rnd.nextInt(4) == 0 ? "poppy" : "short_grass");
            } else if (rnd.nextInt(100) < s.smallChance()) {
                String small = s.small(rnd);
                if (small != null) put(c[0] + dx, Y + 1, c[1] + dz, small);
            }
        }
        for (int dx = -r; dx <= r; dx++) for (int dz = -r; dz <= r; dz++) {
            if (Math.abs(dx) != r && Math.abs(dz) != r) continue;
            put(c[0] + dx, Y, c[1] + dz, classic ? ((dx + dz) % 4 == 0 ? "chiseled_quartz_block" : "smooth_quartz") : s.frame());
        }
        // the bigger things in the middle of each side, outside the walls
        if (!classic) for (int[] at : new int[][]{{r + 2, 0}, {-r - 2, 0}, {0, r + 2}, {0, -r - 2}}) s.corner(w, c[0] + at[0], Y + 1, c[1] + at[1]);
    }

    /** Empties a plot's build space and lays a fresh grass floor. */
    void resetPlot(int i) {
        int[] c = plot(i);
        for (int dx = -HALF; dx <= HALF; dx++) for (int dz = -HALF; dz <= HALF; dz++) {
            put(c[0] + dx, Y, c[1] + dz, "grass_block");
            for (int y = Y + 1; y <= Y + HEIGHT; y++) {
                var b = w.getBlockAt(c[0] + dx, y, c[1] + dz);
                if (!b.getType().isAir()) b.setType(Material.AIR, false);
            }
        }
    }

    /** Empties the plot; its biome stays. */
    static void clear(World w, int i) {
        new BbMap(w).resetPlot(i);
    }

    static void reset(World w, int i) {
        new BbMap(w).resetPlot(i);
        biome(w, i, null);
    }

    /** The biome of plot i (null: the one the world has everywhere else): the colours of grass, leaves, water and sky. */
    static void biome(World w, int i, org.bukkit.block.Biome b) {
        int[] c = plot(i);
        // the middle of the map belongs to no plot
        if (b == null) b = w.getBiome(0, Y, 0);
        if (w.getBiome(c[0], Y, c[1]).equals(b)) return;
        int r = HALF + 2;
        for (int x = c[0] - r; x <= c[0] + r; x += 4) for (int z = c[1] - r; z <= c[1] + r; z += 4) for (int y = Y - 4; y <= Y + HEIGHT + 4; y += 4) w.setBiome(x, y, z, b);
        for (int x = c[0] - r >> 4; x <= c[0] + r >> 4; x++) for (int z = c[1] - r >> 4; z <= c[1] + r >> 4; z++) w.refreshChunk(x, z);
    }
}
