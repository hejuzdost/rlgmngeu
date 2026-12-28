package eu.theredline.core;

import org.bukkit.Bukkit;
import org.bukkit.HeightMap;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Interaction;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDismountEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.util.Transformation;
import org.joml.AxisAngle4f;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Furniture and attractions on the spawn, made of resource pack models: benches you can sit on
 * along the paths and around every island plaza, street lamps, planters, bins, a signpost, a gazebo,
 * picnic tables and a carousel whose horses you can ride. Everything is shown by item displays, so
 * no block of the spawn changes; every piece is only placed where the ground is free (checked
 * block by block), so nothing overlaps trees, houses, NPCs or paths. Switch: lobby.decor.
 */
public final class LobbyDecor implements Listener {
    private static final int Y = LobbyBuilder.Y;
    private static final String TAG = "rl_decor";

    private final RedlineCore plugin;
    private World w;
    /** Blocks already taken by a piece (x,z). */
    private final Set<Long> used = new HashSet<>();
    /** Interaction entity -> the seats it gives (world positions with the direction to face). */
    private final Map<UUID, List<Location>> seatsOf = new HashMap<>();
    /** Seat entity -> rider. */
    private final Map<UUID, UUID> seated = new HashMap<>();
    private final Set<UUID> seatEntities = new HashSet<>();
    // the carousel
    private Location carousel;
    private final List<ItemDisplay> horses = new ArrayList<>();
    private final List<Interaction> horseClicks = new ArrayList<>();
    private ItemDisplay canopy, platform;
    private double angle;

    public LobbyDecor(RedlineCore plugin) {
        this.plugin = plugin;
    }

    public void start() {
        // the hand-built hub is furnished already
        if (Hub.on()) return;
        plugin.getConfig().addDefault("lobby.decor", true);
        if (!plugin.getConfig().getBoolean("lobby.decor", true)) return;
        w = plugin.lobby().world();
        for (Entity e : w.getEntities()) if (e.getScoreboardTags().contains(TAG)) e.remove();
        long t = System.currentTimeMillis();
        reserveFixed();
        funPark();
        int n = place();
        try { java.nio.file.Files.writeString(plugin.cache("decor-layout.txt").toPath(), layout); } catch (java.io.IOException ignored) {}
        plugin.getLogger().info("Lobby decor: " + n + " pieces in " + (System.currentTimeMillis() - t) + " ms" + (carousel == null ? " (no room for the carousel)" : ""));
        if (carousel != null) Bukkit.getScheduler().runTaskTimer(plugin, this::spin, 40L, 2L);
    }

    // ---------------------------------------------------------------- free ground

    private static long key(int x, int z) {
        return ((long) x << 32) ^ (z & 0xffffffffL);
    }

    /** Clearings (x, z, radius) that stay without furniture. */
    private static final int[][] CLEAR = {{-12, -12, 4}, {12, -12, 4}, {12, 4, 2}, {-12, 4, 2}};

    /** Things that must stay free: NPC spots, the spawn point and the area in front of the logo board. */
    private void reserveFixed() {
        for (double[] s : LobbyBuilder.SPOTS.values()) for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++)
            used.add(key((int) Math.floor(s[0]) + dx, (int) Math.floor(s[1]) + dz));
        for (int dx = -2; dx <= 2; dx++) for (int dz = 4; dz <= 9; dz++) used.add(key(dx, dz));
        for (int dx = -8; dx <= 8; dx++) for (int dz = -16; dz <= -9; dz++) used.add(key(dx, dz));
        for (int[] s : CLEAR) for (int dx = -s[2]; dx <= s[2]; dx++) for (int dz = -s[2]; dz <= s[2]; dz++) used.add(key(s[0] + dx, s[1] + dz));
    }

    /** Top of the ground (a layer of snow on it does not count). */
    private int ground(int x, int z) {
        int g = w.getHighestBlockYAt(x, z, HeightMap.MOTION_BLOCKING_NO_LEAVES);
        return w.getBlockAt(x, g, z).getType() == Material.SNOW ? g - 1 : g;
    }

    private static boolean passable(Block b) {
        Material m = b.getType();
        if (m.isAir() || m == Material.SNOW || m == Material.SHORT_GRASS || m == Material.TALL_GRASS || m == Material.FERN || m == Material.LARGE_FERN) return true;
        String n = m.name();
        return !m.isSolid() && !n.contains("LANTERN") && !n.contains("TORCH") && !n.contains("SIGN") && !n.contains("BANNER") && !n.contains("FENCE")
                && !n.contains("WALL") && !n.contains("WATER") && !n.contains("LAVA") && !n.contains("BUTTON") && !n.contains("PLATE") && b.getBlockData().getMaterial() != Material.LIGHT;
    }

    /**
     * Ground height if the square of radius r around (x,z) is flat, solid, unused and clear for h
     * blocks; otherwise null. Paths are allowed only when {@code onPath}.
     */
    private Integer free(int x, int z, int r, int h, boolean onPath) {
        // the piece stands on the middle block; the ground around it may be one block higher or lower
        int g0 = ground(x, z);
        if (g0 < Y - 2 || g0 > Y + 2) return null;
        for (int dx = -r; dx <= r; dx++) for (int dz = -r; dz <= r; dz++) {
            int bx = x + dx, bz = z + dz;
            if (used.contains(key(bx, bz))) return null;
            int g = ground(bx, bz);
            if (Math.abs(g - g0) > (r >= 3 ? 0 : 1)) return null;
            Material top = w.getBlockAt(bx, g, bz).getType();
            if (!top.isSolid() || top == Material.SLIME_BLOCK || top == Material.WATER || top == Material.LODESTONE) return null;
            if (!onPath && (top == Material.DIRT_PATH || top == Material.COARSE_DIRT)) return null;
            for (int y = g + 1; y <= g + h; y++) if (!passable(w.getBlockAt(bx, y, bz))) return null;
        }
        return g0;
    }

    private void take(int x, int z, int r) {
        for (int dx = -r; dx <= r; dx++) for (int dz = -r; dz <= r; dz++) used.add(key(x + dx, z + dz));
        w.addPluginChunkTicket(x >> 4, z >> 4, plugin);
    }

    // ---------------------------------------------------------------- displays

    /** Minecraft yaw for looking along (fx, fz). */
    private static float yaw(double fx, double fz) {
        return (float) Math.toDegrees(Math.atan2(-fx, fz));
    }

    private ItemStack model(String id) {
        ItemStack it = new ItemStack(Material.PAPER);
        var meta = it.getItemMeta();
        meta.setItemModel(new NamespacedKey("rlgmng", id));
        it.setItemMeta(meta);
        return it;
    }

    /** Where every piece went (written to decor-layout.txt for checking). */
    private final StringBuilder layout = new StringBuilder();

    private ItemDisplay show(String id, double x, double groundTop, double z, float facing, float scale) {
        layout.append(id).append(' ').append(x).append(' ').append(z).append(' ').append(facing).append('\n');
        // item displays draw item models turned 180 degrees, so +180 keeps the model's front (south) on the facing
        return w.spawn(new Location(w, x, groundTop + 0.5 * scale, z, facing + 180f, 0f), ItemDisplay.class, d -> {
            d.setItemStack(model(id));
            d.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.NONE);
            d.setTransformation(new Transformation(new Vector3f(), new AxisAngle4f(), new Vector3f(scale, scale, scale), new AxisAngle4f()));
            d.setPersistent(false);
            d.addScoreboardTag(TAG);
            d.setViewRange(1.6f);
        });
    }

    private Interaction clickBox(double x, double y, double z, float width, float height, List<Location> seats) {
        Interaction i = w.spawn(new Location(w, x, y, z), Interaction.class, it -> {
            it.setInteractionWidth(width);
            it.setInteractionHeight(height);
            it.setResponsive(true);
            it.setPersistent(false);
            it.addScoreboardTag(TAG);
        });
        if (seats != null) seatsOf.put(i.getUniqueId(), seats);
        return i;
    }

    // ---------------------------------------------------------------- pieces

    /** A bench whose front faces (fx, fz); two seats. */
    private boolean bench(int x, int z, double fx, double fz) {
        Integer g = free(x, z, 1, 2, false);
        if (g == null) return false;
        take(x, z, 1);
        double cx = x + 0.5, cz = z + 0.5, top = g + 1;
        show("decor_bench", cx, top, cz, yaw(fx, fz), 1f);
        // the bench runs sideways to its facing; the seats are half a block either side of the middle
        double sx = -fz, sz = fx;
        List<Location> seats = new ArrayList<>();
        for (double s : new double[]{-0.5, 0.5}) {
            Location l = new Location(w, cx + sx * s - fx * 0.05, top + 0.25, cz + sz * s - fz * 0.05, yaw(fx, fz), 0);
            seats.add(l);
        }
        clickBox(cx, top, cz, 1.6f, 0.9f, seats);
        return true;
    }

    private boolean single(String model, int x, int z, float facing, float scale, int height) {
        Integer g = free(x, z, 0, height, false);
        if (g == null) return false;
        take(x, z, 0);
        show(model, x + 0.5, g + 1, z + 0.5, facing, scale);
        return true;
    }

    private int place() {
        int n = 0;
        // along the paths from the plaza to every bridge (north is the logo board)
        for (int k = 0; k < 8; k++) {
            if (k == 6) continue;
            double a = k * Math.PI / 4, dx = Math.cos(a), dz = Math.sin(a), px = -dz, pz = dx;
            // planters where the path leaves the plaza
            for (int s : new int[]{-1, 1}) if (single("decor_planter", (int) Math.round(dx * 12.5 + px * s * 2.6), (int) Math.round(dz * 12.5 + pz * s * 2.6), yaw(dx, dz), 1f, 1)) n++;
            int side = 1;
            for (double r : new double[]{15, 21}) {
                int bx = (int) Math.round(dx * r + px * side * 4.3), bz = (int) Math.round(dz * r + pz * side * 4.3);
                if (bench(bx, bz, -px * side, -pz * side)) {
                    n++;
                    if (r == 15 && single("decor_bin", (int) Math.round(bx + dx * 1.8), (int) Math.round(bz + dz * 1.8), 0f, 1f, 1)) n++;
                }
                side = -side;
            }
            for (double r : new double[]{18, 25}) {
                int s = r == 18 ? 1 : -1;
                if (single("decor_lamp", (int) Math.round(dx * r + px * s * 2.8), (int) Math.round(dz * r + pz * s * 2.8), yaw(dx, dz), 1.5f, 3)) n++;
            }
        }
        // a signpost south of the plaza
        if (single("decor_signpost", 4, 13, 0f, 1.2f, 3)) n++;
        // benches and lamps around every island's plaza
        for (int[] c : new int[][]{LobbyBuilder.NORTH, LobbyBuilder.BW, LobbyBuilder.CRATE, LobbyBuilder.FAME, LobbyBuilder.ARENA, LobbyBuilder.POND, LobbyBuilder.SURV, LobbyBuilder.CASINO}) {
            double[] p = LobbyBuilder.plaza(c), u = LobbyBuilder.dir(c);
            double px = -u[1], pz = u[0];
            for (int s : new int[]{-1, 1}) {
                int bx = (int) Math.round(p[0] + px * s * 5), bz = (int) Math.round(p[1] + pz * s * 5);
                if (bench(bx, bz, -px * s, -pz * s)) n++;
                if (single("decor_lamp", (int) Math.round(p[0] + px * s * 5 - u[0] * 3), (int) Math.round(p[1] + pz * s * 5 - u[1] * 3), yaw(u[0], u[1]), 1.5f, 3)) n++;
            }
        }
        // the fun park: carousel in the middle, benches and lamps round the ring path, a gazebo and picnic tables
        if (carousel()) n++;
        n += parkFurniture();
        if (gazebo()) n++;
        for (int i = 0; i < 3; i++) if (picnic()) n++;
        return n;
    }

    /** Free spots of radius r around the spawn, nearest first. */
    private List<int[]> spots(int r, int h, double minDist, double maxDist) {
        List<int[]> out = new ArrayList<>();
        for (int x = (int) -maxDist; x <= maxDist; x += 2) for (int z = (int) -maxDist; z <= maxDist; z += 2) {
            double d = Math.hypot(x, z);
            if (d < minDist || d > maxDist) continue;
            Integer g = free(x, z, r, h, false);
            if (g != null) out.add(new int[]{x, z, g});
        }
        out.sort((a, b) -> Double.compare(Math.hypot(a[0], a[1]), Math.hypot(b[0], b[1])));
        return out;
    }

    private boolean gazebo() {
        List<int[]> s = parkSpots(2, 6, 9, 11);
        if (s.isEmpty()) s = spots(2, 6, 14, 34);
        if (s.isEmpty()) return false;
        int[] c = s.get(0);
        take(c[0], c[1], 2);
        double x = c[0] + 0.5, z = c[1] + 0.5, top = c[2] + 1;
        show("decor_gazebo_floor", x, top, z, 0f, 2.4f);
        for (double[] o : new double[][]{{2.0, 2.0}, {2.0, -2.0}, {-2.0, 2.0}, {-2.0, -2.0}}) show("decor_gazebo_post", x + o[0], top, z + o[1], 0f, 1.5f);
        show("decor_gazebo_roof", x, top + 3, z, 0f, 2.4f);
        // two benches inside, facing each other
        for (int side : new int[]{-1, 1}) {
            double bz = z + side * 1.1;
            float face = yaw(0, -side);
            w.spawn(new Location(w, x, top + 0.5, bz, face + 180f, 0f), ItemDisplay.class, d -> {
                d.setItemStack(model("decor_bench"));
                d.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.NONE);
                d.setPersistent(false);
                d.addScoreboardTag(TAG);
            });
            List<Location> seats = new ArrayList<>();
            for (double sx : new double[]{-0.5, 0.5}) seats.add(new Location(w, x + sx, top + 0.25, bz, face, 0));
            clickBox(x, top, bz, 1.6f, 0.9f, seats);
        }
        return true;
    }

    private boolean picnic() {
        List<int[]> s = parkSpots(2, 2, 9, 11);
        if (s.isEmpty()) s = spots(2, 2, 12, 34);
        if (s.isEmpty()) return false;
        int[] c = s.get(s.size() > 2 ? 2 : 0);
        take(c[0], c[1], 2);
        double x = c[0] + 0.5, z = c[1] + 0.5, top = c[2] + 1;
        show("decor_picnic", x, top, z, 0f, 1f);
        List<Location> seats = new ArrayList<>();
        for (double sx : new double[]{-0.5, 0.5}) {
            seats.add(new Location(w, x + sx, top + 0.2, z - 0.75, yaw(0, 1), 0));
            seats.add(new Location(w, x + sx, top + 0.2, z + 1.75, yaw(0, -1), 0));
        }
        clickBox(x, top, z + 0.5, 2.2f, 1f, seats);
        return true;
    }

    // ---------------------------------------------------------------- the fun park island

    private static final int PARK_R = 13;
    /** Centre of the fun park island (x, z, ground top y), or null when there was no room. */
    private int[] park;

    private void setBlock(int x, int y, int z, String data) {
        w.getBlockAt(x, y, z).setBlockData(Bukkit.createBlockData("minecraft:" + data), false);
    }

    /**
     * The fun park: a small round island beside the east bridge, joined to it by a short footbridge.
     * Built once (remembered in the world), and only where the whole space is empty sky.
     */
    private void funPark() {
        NamespacedKey key = new NamespacedKey(plugin, "funpark");
        Integer built = w.getPersistentDataContainer().get(key, org.bukkit.persistence.PersistentDataType.INTEGER);
        String at = plugin.getConfig().getString("lobby.funpark-at", "");
        if (built != null && built == LobbyBuilder.VERSION && !at.isEmpty()) {
            String[] p = at.split(",");
            park = new int[]{Integer.parseInt(p[0]), Integer.parseInt(p[1]), Integer.parseInt(p[2])};
            return;
        }
        for (int[] cand : new int[][]{{56, 1}, {52, 1}, {56, -1}, {52, -1}, {60, 1}, {60, -1}}) {
            int bx = cand[0], side = cand[1];
            Integer deck = deck(bx);
            if (deck == null) continue;
            int cz = side * (2 + 5 + PARK_R), top = deck;
            if (!emptySky(bx, cz, PARK_R + 2, top - 16, top + 14)) continue;
            buildPark(bx, cz, top, side, deck);
            park = new int[]{bx, cz, top};
            w.getPersistentDataContainer().set(key, org.bukkit.persistence.PersistentDataType.INTEGER, LobbyBuilder.VERSION);
            plugin.getConfig().set("lobby.funpark-at", bx + "," + cz + "," + top);
            plugin.saveConfig();
            plugin.getLogger().info("Built the fun park island at " + bx + " " + cz);
            return;
        }
        plugin.getLogger().info("No empty sky for the fun park island");
    }

    /** The deck (planks) height of the east bridge at x, or null. */
    private Integer deck(int x) {
        for (int y = Y + 2; y >= Y - 4; y--) {
            Material m = w.getBlockAt(x, y, 0).getType();
            if (m == Material.SPRUCE_PLANKS || m == Material.STRIPPED_SPRUCE_LOG) return y;
        }
        return null;
    }

    private boolean emptySky(int cx, int cz, int r, int y0, int y1) {
        for (int x = cx - r; x <= cx + r; x++) for (int z = cz - r; z <= cz + r; z++) {
            if (Math.hypot(x - cx, z - cz) > r) continue;
            for (int y = y0; y <= y1; y++) {
                Material m = w.getBlockAt(x, y, z).getType();
                // the decorative clouds (white wool, maybe with snow) may be built over
                if (!m.isAir() && m != Material.WHITE_WOOL && m != Material.SNOW) return false;
            }
        }
        return true;
    }

    private void buildPark(int cx, int cz, int top, int side, int deck) {
        java.util.Random rnd = new java.util.Random(77);
        // the island: flat grass with a stone underside tapering into a point
        for (int x = cx - PARK_R - 2; x <= cx + PARK_R + 2; x++) for (int z = cz - PARK_R - 2; z <= cz + PARK_R + 2; z++) {
            double d = Math.hypot(x - cx, z - cz), a = Math.atan2(z - cz, x - cx);
            double edge = PARK_R + 0.8 * Math.sin(3 * a + 1) + 0.4 * Math.sin(7 * a);
            if (d > edge) continue;
            int depth = 3 + (int) ((1 - d / edge) * 11) + rnd.nextInt(2);
            for (int k = 1; k <= depth; k++) setBlock(x, top - k, z, k <= 2 ? "dirt" : rnd.nextInt(6) == 0 ? "andesite" : k > depth - 2 ? "tuff" : "stone");
            boolean rim = d > edge - 1;
            setBlock(x, top, z, rim ? "polished_andesite" : rnd.nextInt(12) == 0 ? "moss_block" : "grass_block");
            if (rim) setBlock(x, top + 1, z, "spruce_fence");
            else if (d > edge - 2.5 && rnd.nextInt(4) == 0) setBlock(x, top + 1, z, new String[]{"poppy", "dandelion", "azure_bluet", "oxeye_daisy", "cornflower"}[rnd.nextInt(5)]);
        }
        // a ring path round the middle and a path to the footbridge
        for (int x = cx - PARK_R; x <= cx + PARK_R; x++) for (int z = cz - PARK_R; z <= cz + PARK_R; z++) {
            double d = Math.hypot(x - cx, z - cz);
            boolean ring = false;
            boolean spoke = Math.abs(x - cx) <= 1 && (z - cz) * side < 0 && d >= 6;
            if (ring || spoke) {
                setBlock(x, top, z, "dirt_path");
                if (!w.getBlockAt(x, top + 1, z).getType().isAir() && w.getBlockAt(x, top + 1, z).getType() != Material.SPRUCE_FENCE) setBlock(x, top + 1, z, "air");
            }
        }
        // the footbridge: an opening in the bridge rail and planks across the gap, with rails
        for (int x = cx - 1; x <= cx + 1; x++) {
            setBlock(x, deck + 1, side * 2, "air");
            setBlock(x, deck + 2, side * 2, "air");
        }
        int edgeZ = cz - side * PARK_R;
        for (int z = side * 2; z != edgeZ + side; z += side) {
            for (int x = cx - 1; x <= cx + 1; x++) {
                setBlock(x, deck, z, "spruce_planks");
                if (w.getBlockAt(x, deck + 1, z).getType() == Material.SPRUCE_FENCE || w.getBlockAt(x, deck + 1, z).getType() == Material.POPPY) setBlock(x, deck + 1, z, "air");
            }
            if (Math.abs(z) > 2) for (int x : new int[]{cx - 2, cx + 2}) {
                setBlock(x, deck, z, "stripped_spruce_log[axis=z]");
                setBlock(x, deck + 1, z, "spruce_fence[north=true,south=true]");
            }
        }
        // a welcome arch over the entrance
        int az = edgeZ + side;
        for (int x : new int[]{cx - 2, cx + 2}) for (int y = top + 1; y <= top + 4; y++) setBlock(x, y, az, "red_concrete");
        for (int x = cx - 2; x <= cx + 2; x++) setBlock(x, top + 5, az, x == cx ? "gold_block" : "red_concrete");
        setBlock(cx, top + 4, az, "lantern[hanging=true]");
    }

    /** Benches facing the carousel and lamps round the ring path, planters by the entrance. */
    private int parkFurniture() {
        if (park == null) return 0;
        int n = 0;
        for (int k = 0; k < 8; k++) {
            double a = k * Math.PI / 4, dx = Math.cos(a), dz = Math.sin(a);
            // the entrance spoke points from the middle towards the bridge
            boolean entrance = Math.abs(dx) < 0.2 && Math.signum(dz) == -Math.signum(park[1]);
            if (entrance) continue;
            if (bench((int) Math.round(park[0] + dx * 7.6), (int) Math.round(park[1] + dz * 7.6), -dx, -dz)) n++;
            double b = a + Math.PI / 8;
            if (single("decor_lamp", (int) Math.round(park[0] + Math.cos(b) * 7.4), (int) Math.round(park[1] + Math.sin(b) * 7.4), yaw(-Math.cos(b), -Math.sin(b)), 1.5f, 3)) n++;
        }
        int ez = park[1] - (int) Math.signum(park[1]) * (PARK_R - 3);
        // (the entrance path runs along x = park[0])
        for (int s : new int[]{-1, 1}) if (single("decor_planter", park[0] + s * 2, ez, 0f, 1f, 1)) n++;
        if (single("decor_signpost", park[0] + 3, ez, 0f, 1.2f, 3)) n++;
        return n;
    }

    /** Free spots of radius r inside the fun park, nearest to its middle first. */
    private List<int[]> parkSpots(int r, int h, double minDist, double maxDist) {
        List<int[]> out = new ArrayList<>();
        if (park == null) return out;
        for (int x = park[0] - (int) maxDist; x <= park[0] + maxDist; x++) for (int z = park[1] - (int) maxDist; z <= park[1] + maxDist; z++) {
            double d = Math.hypot(x - park[0], z - park[1]);
            if (d < minDist || d > maxDist) continue;
            Integer g = free(x, z, r, h, false);
            if (g != null) out.add(new int[]{x, z, g});
        }
        out.sort((a, b) -> Double.compare(Math.hypot(a[0] - park[0], a[1] - park[1]), Math.hypot(b[0] - park[0], b[1] - park[1])));
        return out;
    }

    // ---------------------------------------------------------------- the carousel

    private static final int HORSES = 6;
    private static final double RIDE_R = 2.9;

    private boolean carousel() {
        List<int[]> s = parkSpots(5, 7, 0, 2);
        if (s.isEmpty()) return false;
        int[] c = s.get(0);
        take(c[0], c[1], 5);
        carousel = new Location(w, c[0] + 0.5, c[2] + 1, c[1] + 0.5);
        platform = show("decor_carousel_base", carousel.getX(), carousel.getY(), carousel.getZ(), 0f, 4f);
        show("decor_carousel_pole", carousel.getX(), carousel.getY(), carousel.getZ(), 0f, 2f);
        canopy = show("decor_carousel_canopy", carousel.getX(), carousel.getY() + 4.2, carousel.getZ(), 0f, 4.5f);
        platform.setTeleportDuration(2);
        canopy.setTeleportDuration(2);
        for (int i = 0; i < HORSES; i++) {
            ItemDisplay h = show("decor_carousel_horse", carousel.getX(), carousel.getY() + 0.35, carousel.getZ(), 0f, 1.2f);
            h.setTeleportDuration(2);
            horses.add(h);
            Interaction click = clickBox(carousel.getX(), carousel.getY() + 0.3, carousel.getZ(), 1.1f, 1.6f, null);
            horseClicks.add(click);
        }
        spin();
        return true;
    }

    /** Every 2 ticks: the horses go round and up and down; platform and canopy turn with them. */
    private void spin() {
        if (carousel == null) return;
        angle += 0.03;
        double bx = carousel.getX(), bz = carousel.getZ(), by = carousel.getY();
        for (int i = 0; i < horses.size(); i++) {
            ItemDisplay h = horses.get(i);
            if (!h.isValid()) continue;
            double a = angle + i * Math.PI * 2 / HORSES;
            double x = bx + Math.cos(a) * RIDE_R, z = bz + Math.sin(a) * RIDE_R;
            double y = by + 0.35 + 0.6 + 0.25 * Math.sin(angle * 4 + i * 1.7);
            // the horse looks along its way round (counter-clockwise seen from above)
            float face = yaw(-Math.sin(a), Math.cos(a));
            h.teleport(new Location(w, x, y, z, face + 180f, 0f)); // riders stay seated by default
            Interaction click = horseClicks.get(i);
            if (click.isValid()) click.teleport(new Location(w, x, y - 0.6, z));
        }
        float turn = (float) Math.toDegrees(-angle);
        if (platform != null && platform.isValid()) platform.teleport(new Location(w, bx, by + 2, bz, turn, 0f));
        if (canopy != null && canopy.isValid()) canopy.teleport(new Location(w, bx, by + 4.2 + 0.5 * 4.5f, bz, turn, 0f));
    }

    // ---------------------------------------------------------------- sitting and riding

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onClick(PlayerInteractEntityEvent e) {
        Entity t = e.getRightClicked();
        if (!t.getScoreboardTags().contains(TAG) || !(t instanceof Interaction)) return;
        e.setCancelled(true);
        Player p = e.getPlayer();
        if (p.isInsideVehicle() || plugin.busy(p)) return;
        int horse = horseClicks.indexOf(t);
        if (horse >= 0) {
            ItemDisplay h = horses.get(horse);
            if (!h.getPassengers().isEmpty()) return;
            h.addPassenger(p);
            p.playSound(p.getLocation(), Sound.ENTITY_HORSE_SADDLE, 0.6f, 1.2f);
            return;
        }
        List<Location> seats = seatsOf.get(t.getUniqueId());
        if (seats == null) return;
        // the free seat nearest to the player
        Location best = null;
        for (Location s : seats) {
            boolean taken = false;
            for (UUID id : seatEntities) {
                Entity se = Bukkit.getEntity(id);
                if (se != null && se.getWorld().equals(s.getWorld()) && se.getLocation().distanceSquared(s) < 0.05) { taken = true; break; }
            }
            if (!taken && (best == null || s.distanceSquared(p.getLocation()) < best.distanceSquared(p.getLocation()))) best = s;
        }
        if (best == null) return;
        ItemDisplay seat = w.spawn(best, ItemDisplay.class, d -> {
            d.setPersistent(false);
            d.addScoreboardTag(TAG);
        });
        seatEntities.add(seat.getUniqueId());
        seated.put(seat.getUniqueId(), p.getUniqueId());
        seat.addPassenger(p);
        p.sendActionBar(Text.mm(Lang.t(p, "decor.sit")));
    }

    @EventHandler
    public void onDismount(EntityDismountEvent e) {
        if (!(e.getEntity() instanceof Player p)) return;
        Entity v = e.getDismounted();
        if (seatEntities.remove(v.getUniqueId())) {
            seated.remove(v.getUniqueId());
            Location up = v.getLocation().add(0, 0.6, 0);
            up.setYaw(p.getLocation().getYaw());
            up.setPitch(p.getLocation().getPitch());
            v.remove();
            Bukkit.getScheduler().runTask(plugin, () -> { if (p.isOnline()) p.teleport(up); });
        } else if (horses.contains(v) && carousel != null) {
            // off the carousel, just outside the platform where you were
            Location at = v.getLocation();
            double dx = at.getX() - carousel.getX(), dz = at.getZ() - carousel.getZ(), d = Math.max(0.1, Math.hypot(dx, dz));
            Location off = new Location(w, carousel.getX() + dx / d * 5.6, carousel.getY() + 0.1, carousel.getZ() + dz / d * 5.6, p.getLocation().getYaw(), 0);
            Bukkit.getScheduler().runTask(plugin, () -> { if (p.isOnline()) p.teleport(off); });
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        Entity v = e.getPlayer().getVehicle();
        if (v != null && (seatEntities.contains(v.getUniqueId()) || horses.contains(v))) e.getPlayer().leaveVehicle();
    }
}
