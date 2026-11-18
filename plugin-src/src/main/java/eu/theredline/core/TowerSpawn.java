package eu.theredline.core;

import com.destroystokyo.paper.profile.PlayerProfile;
import com.destroystokyo.paper.profile.ProfileProperty;
import eu.theredline.core.Lang.Language;
import io.papermc.paper.datacomponent.item.ResolvableProfile;
import net.kyori.adventure.key.Key;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Mannequin;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.inventory.ItemStack;
import org.bukkit.profile.PlayerTextures;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;
import java.util.function.Consumer;

/**
 * The spawn of Roguelike Tower, built like the survival spawn: a floating island with a village at the foot of an old
 * stone tower - a square of cobble with a well, the smithy and the archive of spruce and stone, market stalls, the
 * adventurers' camp, a field, an archery range, spruces and a pond, and over a spruce bridge the tower with its ledges,
 * lit windows and a slate roof with the red flag.
 * <p>
 * Everything is done through people: the Gatekeeper at the bridge starts a run, the Forge Master in the smithy (west)
 * sells the tower upgrades for shards, the Archivist in the hall of records (east) shows the stats and the boards (with
 * statues of today's best three in their own skins) and the Guide by the arrival plays the tutorial again.
 */
final class TowerSpawn {

    /** Version 3: the island rebuilt like the survival spawn (a village of stone and spruce round one old stone tower). */
    private static final int VERSION = 3, Y = 100, OX = 0, OZ = -3000;
    private static final int TX = OX, TZ = OZ - 50, TR_OUT = 14, TR_IN = 12, TIER = 26, TOWER_TOP = Y + TIER * 5;
    private static final String HOLO = "tower_holo", NPC = "tower_npc";

    private final RedlineCore plugin;
    private final TowerGame game;
    private final World w;
    private final Map<Language, List<TextDisplay>> holos = new EnumMap<>(Language.class);
    private final Map<UUID, Consumer<Player>> actions = new HashMap<>();
    private final Mannequin[] statues = new Mannequin[3];
    private final String[] statueNames = new String[3];
    private TextDisplay[][] boards;

    TowerSpawn(RedlineCore plugin, TowerGame game, World w) {
        this.plugin = plugin;
        this.game = game;
        this.w = w;
        for (Language l : Language.values()) holos.put(l, new ArrayList<>());
        for (int cx = (OX - 50) >> 4; cx <= (OX + 50) >> 4; cx++)
            for (int cz = (TZ - 30) >> 4; cz <= (OZ + 45) >> 4; cz++) w.addPluginChunkTicket(cx, cz, plugin);
    }

    Location arrival() {
        return new Location(w, OX + 0.5, Y + 1, OZ + 24.5, 180f, -8f);
    }

    /** Where the tutorial's camera circles. */
    Location centre() {
        return new Location(w, OX + 0.5, Y + 1, OZ + 0.5);
    }

    Location towerBase() {
        return new Location(w, TX + 0.5, Y + 1, TZ + 0.5);
    }

    Location forge() {
        return new Location(w, OX - 22.5, Y + 1, OZ + 2.5);
    }

    Location records() {
        return new Location(w, OX + 23.5, Y + 1, OZ + 2.5);
    }

    Location gate() {
        return new Location(w, TX + 0.5, Y + 2, TZ + TR_OUT + 1.5);
    }

    int top() {
        return TOWER_TOP;
    }

    /** Standing in the tower's doorway. */
    boolean inGate(Location l) {
        return l.getWorld() == w && Math.abs(l.getX() - TX - 0.5) < 3 && l.getZ() > TZ + TR_IN - 2.5 && l.getZ() < TZ + TR_OUT + 1.2 && l.getY() < Y + 8;
    }

    /** One of the spawn's people was clicked. */
    boolean npc(Player p, Entity e) {
        Consumer<Player> a = actions.get(e.getUniqueId());
        if (a == null) return false;
        Sfx.play(p, Sfx.CLICK, 0.5f, 1f);
        a.accept(p);
        return true;
    }

    // ================================================================ building

    void build(TowerBuild.Queue q) {
        if (Worlds.needsBuild(plugin, w, "tower_spawn", VERSION)) rebuild(q);
        else people();
        Bukkit.getScheduler().runTaskTimer(plugin, this::refresh, 100L, 20L * 30);
        Bukkit.getScheduler().runTaskTimer(plugin, this::ambience, 40L, 4L);
    }

    void rebuild(TowerBuild.Queue q) {
        Map<Long, BlockData> b = new LinkedHashMap<>();
        Random r = new Random(11);
        island(b, r);
        square(b, r);
        tower(b, r);
        bridge(b, r);
        forgeHouse(b, r);
        hall(b, r);
        stalls(b, r);
        camp(b, r);
        farm(b, r);
        range(b, r);
        trees(b, r);
        clearOld(b);
        plugin.getLogger().info("Building the Roguelike Tower spawn (" + b.size() + " blocks)...");
        q.add(b, () -> {
            plugin.getLogger().info("Built the Roguelike Tower spawn");
            people();
        });
    }

    /** Whatever an older spawn left where the new one has nothing goes (the gold plaza, the crown, the chains...). */
    private void clearOld(Map<Long, BlockData> b) {
        BlockData air = Material.AIR.createBlockData();
        int x0 = OX - 56, x1 = OX + 56, z0 = TZ - 26, z1 = OZ + 50, y0 = Y - 32, y1 = Math.min(w.getMaxHeight() - 1, TOWER_TOP + 50);
        List<Long> stale = new ArrayList<>();
        for (int cx = x0 >> 4; cx <= x1 >> 4; cx++)
            for (int cz = z0 >> 4; cz <= z1 >> 4; cz++) {
                org.bukkit.ChunkSnapshot s = w.getChunkAt(cx, cz).getChunkSnapshot(false, false, false);
                for (int lx = 0; lx < 16; lx++)
                    for (int lz = 0; lz < 16; lz++)
                        for (int y = y0; y <= y1; y++) {
                            if (s.getBlockType(lx, y, lz).isAir()) continue;
                            long k = TowerBuild.key(cx * 16 + lx, y, cz * 16 + lz);
                            if (!b.containsKey(k)) stale.add(k);
                        }
            }
        for (long k : stale) b.put(k, air);
    }

    private static void put(Map<Long, BlockData> b, int x, int y, int z, Material m) {
        b.put(TowerBuild.key(OX + x, y, OZ + z), m.createBlockData());
    }

    private static void put(Map<Long, BlockData> b, int x, int y, int z, String data) {
        b.put(TowerBuild.key(OX + x, y, OZ + z), TowerBuild.bd(data));
    }

    private static boolean has(Map<Long, BlockData> b, int x, int y, int z) {
        BlockData d = b.get(TowerBuild.key(OX + x, y, OZ + z));
        return d != null && !d.getMaterial().isAir();
    }

    private static Material at(Map<Long, BlockData> b, int x, int y, int z) {
        BlockData d = b.get(TowerBuild.key(OX + x, y, OZ + z));
        return d == null ? Material.AIR : d.getMaterial();
    }

    private static double noise(long seed, double x, double z) {
        int x0 = (int) Math.floor(x), z0 = (int) Math.floor(z);
        double fx = x - x0, fz = z - z0;
        fx = fx * fx * (3 - 2 * fx);
        fz = fz * fz * (3 - 2 * fz);
        double a = h(seed, x0, z0), bb = h(seed, x0 + 1, z0), c = h(seed, x0, z0 + 1), d = h(seed, x0 + 1, z0 + 1);
        double top = a + (bb - a) * fx, bot = c + (d - c) * fx;
        return top + (bot - top) * fz;
    }

    private static double h(long seed, int x, int z) {
        long v = seed ^ x * 0x9E3779B97F4A7C15L ^ z * 0xC2B2AE3D27D4EB4FL;
        v ^= v >>> 31;
        v *= 0xBF58476D1CE4E5B9L;
        v ^= v >>> 29;
        return (v >>> 11) / (double) (1L << 53);
    }

    /** The trodden ways: north to the bridge, south to the arrival, west to the smithy, east to the archive, and two side paths. */
    private static boolean path(int x, int z) {
        if (Math.abs(x) <= 1 && z <= -9 && z >= -36) return true;
        if (Math.abs(x) <= 1 && z >= 9 && z <= 30) return true;
        if (Math.abs(z - 2) <= 1 && x <= -9 && x >= -20) return true;
        if (Math.abs(z - 2) <= 1 && x >= 9 && x <= 20) return true;
        if (Math.abs(x + z) <= 1 && z >= 7 && z <= 12) return true;
        if (Math.abs(x - z) <= 1 && z >= 7 && z <= 12) return true;
        return Math.abs(x + 10 + (z + 10) * 0.2) <= 1 && z <= -6 && z >= -16;
    }

    /**
     * The island, like the survival spawn's: grass with patches of moss, coarse and rooted dirt, trodden paths of dirt,
     * packed mud and gravel, a pond, flowers and dry grass, and plain rock beneath with roots hanging off it.
     */
    private void island(Map<Long, BlockData> b, Random r) {
        int R = 34;
        for (int x = -R - 8; x <= R + 8; x++)
            for (int z = -R - 6; z <= R + 8; z++) {
                double a = Math.atan2(z, x), d = Math.hypot(x, z * 1.05);
                double edge = R + (noise(5, Math.cos(a) * 3 + 10, Math.sin(a) * 3 + 10) - 0.5) * 14;
                if (d > edge) continue;
                double toEdge = edge - d;
                double n = noise(9, x / 7.0, z / 7.0), n2 = noise(17, x / 3.0, z / 3.0);
                Material top;
                if (path(x, z)) {
                    double k = r.nextDouble();
                    top = k < 0.55 ? Material.DIRT_PATH : k < 0.75 ? Material.PACKED_MUD : k < 0.9 ? Material.COARSE_DIRT : Material.GRAVEL;
                } else if (n > 0.74) top = Material.MOSS_BLOCK;
                else if (n < 0.18) top = Material.PODZOL;
                else if (n2 > 0.78) top = Material.COARSE_DIRT;
                else if (n2 < 0.12) top = Material.ROOTED_DIRT;
                else if (toEdge < 1.5 && r.nextBoolean()) top = Material.COARSE_DIRT;
                else top = Material.GRASS_BLOCK;
                put(b, x, Y, z, top);
                int depth = (int) Math.round(Math.min(18, toEdge * 0.9 + 2 + noise(13, x / 4.0, z / 4.0) * 4));
                for (int y = 1; y <= depth; y++) {
                    Material m = y <= 2 ? Material.DIRT
                            : y > depth - 3 ? (r.nextBoolean() ? Material.TUFF : Material.DEEPSLATE) : r.nextInt(6) == 0 ? Material.ANDESITE : r.nextInt(9) == 0 ? Material.COBBLESTONE : Material.STONE;
                    put(b, x, Y - y, z, m);
                }
                if (r.nextInt(12) == 0) put(b, x, Y - depth - 1, z, r.nextBoolean() ? "hanging_roots" : "pointed_dripstone[vertical_direction=down,thickness=tip]");
                // the meadow: never on the paths or round the middle
                if ((top == Material.GRASS_BLOCK || top == Material.MOSS_BLOCK) && Math.hypot(x, z) > 12.5) {
                    double f = noise(21, x / 3.0, z / 3.0);
                    int k = r.nextInt(12);
                    if (f > 0.72) put(b, x, Y + 1, z, k < 4 ? "dandelion" : k < 7 ? "cornflower" : k < 9 ? "poppy" : "oxeye_daisy");
                    else if (f > 0.42 && r.nextInt(3) == 0) put(b, x, Y + 1, z, k < 5 ? "short_grass" : k < 7 ? "bush" : k < 9 ? "short_dry_grass" : k < 10 ? "firefly_bush" : "fern");
                } else if (top == Material.COARSE_DIRT && r.nextInt(6) == 0) put(b, x, Y + 1, z, r.nextBoolean() ? "dead_bush" : "short_dry_grass");
            }
        // the pond in the south-west, with reeds and lily pads
        for (int x = -24; x <= -14; x++)
            for (int z = 12; z <= 22; z++) {
                double d = Math.hypot((x + 19) / 1.2, z - 17);
                if (d > 4.6) continue;
                for (int y = 1; y <= 2; y++) put(b, x, Y + y, z, Material.AIR);
                if (d > 3.8) {
                    put(b, x, Y, z, r.nextBoolean() ? Material.MUD : Material.GRAVEL);
                    if (r.nextInt(3) == 0) put(b, x, Y + 1, z, Material.SUGAR_CANE);
                    continue;
                }
                put(b, x, Y, z, Material.WATER);
                put(b, x, Y - 1, z, d < 2 ? Material.WATER : Material.CLAY);
                put(b, x, Y - 2, z, Material.CLAY);
                if (r.nextInt(7) == 0) put(b, x, Y + 1, z, Material.LILY_PAD);
            }
        // a few rocks floating round it, with a little spruce or a lantern post
        int[][] rocks = {{-48, -14, 4}, {46, -20, -3}, {44, 26, 6}, {-46, 30, -5}, {-30, -54, 9}, {32, -60, 12}};
        for (int[] k : rocks) rock(b, r, k[0], Y + k[2], k[1], 3 + r.nextInt(3), r.nextBoolean());
    }

    /** A lamp post: a spruce post with a lantern hanging off an arm. */
    private void lamp(Map<Long, BlockData> b, int x, int z, String arm) {
        put(b, x, Y + 1, z, "cobblestone_wall");
        for (int y = 2; y <= 3; y++) put(b, x, Y + y, z, "spruce_fence");
        put(b, x, Y + 4, z, "stripped_spruce_log[axis=y]");
        int ax = arm.equals("east") ? 1 : arm.equals("west") ? -1 : 0, az = arm.equals("south") ? 1 : arm.equals("north") ? -1 : 0;
        put(b, x + ax, Y + 4, z + az, "spruce_trapdoor[facing=" + arm + ",half=top,open=false]");
        put(b, x + ax, Y + 3, z + az, "lantern[hanging=true]");
    }

    /** The village square: cobble and old stone, a well in the middle, benches, lamp posts and planters. */
    private void square(Map<Long, BlockData> b, Random r) {
        for (int x = -10; x <= 10; x++)
            for (int z = -10; z <= 10; z++) {
                double d = Math.hypot(x, z);
                if (d > 10.4) continue;
                double n = noise(41, x / 2.5, z / 2.5);
                Material m = d > 9.5 ? (r.nextInt(3) == 0 ? Material.MOSSY_COBBLESTONE : Material.COBBLESTONE)
                        : n > 0.7 ? Material.MOSSY_STONE_BRICKS : n < 0.25 ? Material.COBBLESTONE : r.nextInt(5) == 0 ? Material.CRACKED_STONE_BRICKS
                        : r.nextInt(4) == 0 ? Material.ANDESITE : Material.STONE_BRICKS;
                put(b, x, Y, z, m);
                // grass creeping in at the edge
                if (d > 9.5 && r.nextInt(4) == 0) put(b, x, Y, z, Material.GRASS_BLOCK);
            }
        // the well
        for (int x = -2; x <= 2; x++)
            for (int z = -2; z <= 2; z++) {
                boolean rim = Math.abs(x) == 2 || Math.abs(z) == 2;
                put(b, x, Y + 1, z, rim ? (Math.abs(x) == 2 && Math.abs(z) == 2 ? Material.STONE_BRICKS : Material.COBBLESTONE) : Material.WATER);
                if (!rim) for (int y = -3; y <= 0; y++) put(b, x, Y + y, z, y == -3 ? Material.STONE_BRICKS : Material.WATER);
                if (Math.abs(x) == 2 && Math.abs(z) == 2) for (int y = 2; y <= 3; y++) put(b, x, Y + y, z, "spruce_fence");
                put(b, x, Y + 4, z, Math.abs(x) <= 1 && Math.abs(z) <= 1 ? "spruce_planks" : "spruce_slab[type=bottom]");
            }
        put(b, 0, Y + 5, 0, "spruce_slab[type=bottom]");
        put(b, 0, Y + 3, 0, "iron_chain");
        put(b, 0, Y + 2, 0, "lantern[hanging=true]");
        put(b, 2, Y + 2, 0, Material.AIR);
        put(b, 2, Y + 1, 0, "cauldron");
        // benches facing the well, between the paths
        for (int q = 0; q < 4; q++) {
            int sx = q % 2 == 0 ? 1 : -1, sz = q < 2 ? 1 : -1;
            int bx = 6 * sx, bz = 6 * sz;
            put(b, bx, Y + 1, bz - 1 * sz, "spruce_stairs[facing=" + (sx > 0 ? "east" : "west") + "]");
            put(b, bx, Y + 1, bz, "spruce_stairs[facing=" + (sx > 0 ? "east" : "west") + "]");
            put(b, bx - sx, Y + 1, bz + sz, "spruce_stairs[facing=" + (sz > 0 ? "south" : "north") + "]");
            // a planter and a lamp in the corner
            put(b, 8 * sx, Y + 1, 8 * sz, "spruce_trapdoor[facing=" + (sx > 0 ? "east" : "west") + ",open=true]");
            put(b, 9 * sx, Y + 1, 9 * sz, "rooted_dirt");
            put(b, 9 * sx, Y + 2, 9 * sz, r.nextBoolean() ? "azalea" : "flowering_azalea");
            lamp(b, 7 * sx, 9 * sz, sx > 0 ? "west" : "east");
        }
        // crates and sacks by the square
        put(b, 4, Y + 1, -8, "barrel[facing=up]");
        put(b, 5, Y + 1, -8, "barrel[facing=north]");
        put(b, 4, Y + 2, -8, "hay_block");
        put(b, -5, Y + 1, 8, "barrel[facing=up]");
        put(b, -5, Y + 2, 8, "flower_pot");
        put(b, -6, Y + 1, 8, "composter");
    }

    /**
     * The tower: one old stone tower, not five colours - a dark deepslate foot, then stone brick weathered with moss and
     * cracks, a ledge with a railing at each of the five stages, windows lit warm from inside, red banners of Redline,
     * and a cone of slate on top with a flag.
     */
    private void tower(Map<Long, BlockData> b, Random r) {
        int tz = TZ - OZ, tx = TX - OX;
        for (int y = Y - 12; y <= TOWER_TOP; y++) {
            int tier = Math.max(0, Math.min(4, (y - Y) / TIER));
            int inTier = (y - Y) - tier * TIER;
            for (int x = -TR_OUT - 4; x <= TR_OUT + 4; x++)
                for (int z = -TR_OUT - 4; z <= TR_OUT + 4; z++) {
                    double d = Math.hypot(x, z);
                    if (y < Y) {
                        // the rock it stands on, joined to the island by the bridge
                        if (d <= TR_OUT + 3 - (Y - y) * 0.75) put(b, tx + x, y, tz + z, y == Y - 1 ? Material.STONE : r.nextInt(4) == 0 ? Material.TUFF : r.nextInt(3) == 0 ? Material.ANDESITE : Material.STONE);
                        continue;
                    }
                    if (y == Y && d > TR_OUT + 0.5 && d <= TR_OUT + 3.4) {
                        put(b, tx + x, y, tz + z, r.nextInt(3) == 0 ? Material.MOSSY_COBBLESTONE : Material.COBBLESTONE);
                        continue;
                    }
                    // the ledge of each stage: a stone walk round the tower, a slab under it, a spruce railing
                    if (tier > 0 && inTier == 0 && d > TR_OUT + 0.5 && d <= TR_OUT + 3.2) {
                        put(b, tx + x, y, tz + z, Material.STONE_BRICKS);
                        put(b, tx + x, y - 1, tz + z, "stone_brick_slab[type=top]");
                        continue;
                    }
                    if (tier > 0 && inTier == 1 && d > TR_OUT + 2.2 && d <= TR_OUT + 3.2) {
                        put(b, tx + x, y, tz + z, "spruce_fence");
                        continue;
                    }
                    if (d < TR_IN - 0.5 || d > TR_OUT + 0.5) continue;
                    double a = Math.toDegrees(Math.atan2(z, x)) + 180;
                    boolean window = inTier >= 8 && inTier <= 13 && (int) Math.floor(a / 22.5) % 2 == 0 && Math.abs(a % 22.5 - 11.25) < 3 && d > TR_OUT - 0.6;
                    boolean buttress = Math.abs(((a + 22.5) % 45) - 22.5) < 2.2 && d > TR_OUT - 0.6;
                    double wear = noise(31 + tier, a / 10.0, y / 4.0);
                    Material m;
                    if (window) m = inTier == 8 || inTier == 13 ? Material.STONE_BRICKS : Material.GLASS;
                    else if (y <= Y + 3 || buttress) m = r.nextInt(5) == 0 ? Material.COBBLED_DEEPSLATE : Material.DEEPSLATE_BRICKS;
                    else if (inTier == 0 || inTier == 21) m = Material.TUFF_BRICKS;
                    else if (wear > 0.72) m = tier <= 1 ? Material.MOSSY_STONE_BRICKS : Material.CRACKED_STONE_BRICKS;
                    else m = r.nextInt(12) == 0 ? Material.ANDESITE : Material.STONE_BRICKS;
                    put(b, tx + x, y, tz + z, m);
                    // the warm light behind each window
                    if (window && inTier != 8 && inTier != 13) {
                        double ux = x / d, uz = z / d;
                        put(b, tx + (int) Math.round(ux * (TR_IN - 1)), y, tz + (int) Math.round(uz * (TR_IN - 1)), Material.SHROOMLIGHT);
                    }
                }
            if (inTier == 0) for (int x = -TR_IN; x <= TR_IN; x++) for (int z = -TR_IN; z <= TR_IN; z++)
                if (Math.hypot(x, z) < TR_IN - 0.4) put(b, tx + x, y, tz + z, Material.SPRUCE_PLANKS);
            // lanterns on the ledge posts, banners on the walls
            if (tier > 0 && inTier == 1) for (int i = 0; i < 8; i++) {
                double a = Math.PI * 2 * i / 8;
                int x = (int) Math.round(Math.cos(a) * (TR_OUT + 2.7)), z = (int) Math.round(Math.sin(a) * (TR_OUT + 2.7));
                put(b, tx + x, y, tz + z, "stripped_spruce_log[axis=y]");
                put(b, tx + x, y + 1, tz + z, "lantern[hanging=false]");
            }
            if (tier > 0 && inTier == 17) for (int i = 0; i < 4; i++) {
                double a = Math.PI / 2 * i + Math.PI / 4;
                int x = (int) Math.round(Math.cos(a) * (TR_OUT + 1)), z = (int) Math.round(Math.sin(a) * (TR_OUT + 1));
                String face = Math.abs(x) > Math.abs(z) ? (x > 0 ? "east" : "west") : (z > 0 ? "south" : "north");
                put(b, tx + x, y, tz + z, "red_wall_banner[facing=" + face + "]");
            }
        }
        // the roof: a cone of deepslate tiles with eaves, a spruce pole and the red flag
        int roofH = 26;
        for (int k = 0; k <= roofH; k++) {
            double rad = TR_OUT + 2 - k * (TR_OUT + 2) / (double) roofH;
            for (int x = -TR_OUT - 3; x <= TR_OUT + 3; x++)
                for (int z = -TR_OUT - 3; z <= TR_OUT + 3; z++) {
                    double d = Math.hypot(x, z);
                    if (d > rad + 0.5 || d < rad - 1.3 && k > 0) continue;
                    if (k == 0 && d > TR_OUT + 0.5) {
                        put(b, tx + x, TOWER_TOP, tz + z, "deepslate_tile_slab[type=top]");
                        continue;
                    }
                    put(b, tx + x, TOWER_TOP + k, tz + z, k % 7 == 6 ? Material.POLISHED_DEEPSLATE : Material.DEEPSLATE_TILES);
                }
        }
        int pole = TOWER_TOP + roofH + 1;
        for (int y = pole; y <= pole + 6; y++) put(b, tx, y, tz, "stripped_spruce_log[axis=y]");
        for (int y = pole + 3; y <= pole + 5; y++) for (int x = 1; x <= 4; x++) put(b, tx + x, y, tz, "red_wool");
        put(b, tx, pole + 7, tz, "lightning_rod[facing=up]");
        // the gate on the south side: a deep stone arch, a dark way in, braziers and banners
        int gz = tz + TR_OUT;
        for (int x = -4; x <= 4; x++)
            for (int y = 1; y <= 9; y++)
                for (int z = tz + TR_IN - 2; z <= gz + 1; z++) {
                    boolean inside = Math.abs(x) <= 2 && y <= 6 + (Math.abs(x) <= 1 ? 1 : 0);
                    boolean frame = !inside && Math.abs(x) <= 3 && y <= 8;
                    if (z == gz + 1) {
                        if (frame) put(b, tx + x, Y + y, z, y == 8 && x == 0 ? Material.CHISELED_STONE_BRICKS : Math.abs(x) == 3 ? Material.DEEPSLATE_BRICKS : Material.STONE_BRICKS);
                        continue;
                    }
                    if (inside) put(b, tx + x, Y + y, z, z == tz + TR_IN - 2 ? Material.BLACK_CONCRETE : Material.AIR);
                }
        for (int x = -2; x <= 2; x++) for (int z = tz + TR_IN - 2; z <= gz + 1; z++) put(b, tx + x, Y, z, Material.STONE_BRICKS);
        for (int sx : new int[]{-5, 5}) {
            put(b, tx + sx, Y + 1, gz + 2, "cobblestone_wall");
            put(b, tx + sx, Y + 2, gz + 2, "campfire[lit=true]");
            put(b, tx + sx / 5 * 3, Y + 6, gz + 2, "red_wall_banner[facing=south]");
        }
        put(b, tx, Y + 8, gz + 2, "lantern[hanging=true]");
    }

    /** A spruce bridge over the gap on stone piers, with a railing and lanterns. */
    private void bridge(Map<Long, BlockData> b, Random r) {
        int gz = TZ - OZ + TR_OUT;
        for (int z = gz + 2; z <= -18; z++)
            for (int x = -3; x <= 3; x++) {
                if (has(b, x, Y, z) && Math.abs(x) < 3 && !at(b, x, Y, z).name().contains("STONE")) continue;
                put(b, x, Y, z, Math.abs(x) == 3 ? "stripped_spruce_log[axis=z]" : "spruce_planks");
                if (Math.abs(x) == 3) {
                    boolean post = Math.floorMod(z, 5) == 0;
                    put(b, x, Y + 1, z, post ? "stripped_spruce_log[axis=y]" : "spruce_fence");
                    if (post) put(b, x, Y + 2, z, "lantern[hanging=false]");
                }
                // piers every few blocks
                if (Math.floorMod(z, 7) == 0 && Math.abs(x) >= 2)
                    for (int y = 1; y <= 7; y++) put(b, x, Y - y, z, y == 7 ? "stone_brick_slab[type=top]" : y % 3 == 0 ? "mossy_stone_bricks" : "stone_bricks");
            }
    }

    /** West: the smithy - stone below, a timber frame above, open to the square, a chimney, the forge and its tools. */
    private void forgeHouse(Map<Long, BlockData> b, Random r) {
        int cx = -24, cz = 2;
        for (int x = cx - 4; x <= cx + 4; x++)
            for (int z = cz - 4; z <= cz + 4; z++) {
                boolean wall = Math.abs(x - cx) == 4 || Math.abs(z - cz) == 4, corner = Math.abs(x - cx) == 4 && Math.abs(z - cz) == 4;
                put(b, x, Y, z, wall ? Material.COBBLESTONE : r.nextInt(4) == 0 ? Material.GRAVEL : r.nextInt(3) == 0 ? Material.COBBLESTONE : Material.PACKED_MUD);
                if (corner) for (int y = 1; y <= 4; y++) put(b, x, Y + y, z, "stripped_spruce_log[axis=y]");
                else if (wall && x != cx + 4) for (int y = 1; y <= 4; y++) {
                    String m = y <= 2 ? (r.nextInt(4) == 0 ? "mossy_cobblestone" : "cobblestone") : y == 4 ? "stripped_spruce_log[axis=" + (Math.abs(x - cx) == 4 ? "z" : "x") + "]" : "spruce_planks";
                    put(b, x, Y + y, z, m);
                }
                if (x == cx + 4 && !corner) put(b, x, Y + 4, z, "stripped_spruce_log[axis=z]");
            }
        // windows in the back wall
        put(b, cx - 4, Y + 3, cz - 1, "spruce_trapdoor[facing=west,open=true]");
        put(b, cx - 4, Y + 3, cz + 1, "spruce_trapdoor[facing=west,open=true]");
        // a pitched roof of spruce
        for (int k = 0; k <= 5; k++)
            for (int x = cx - 5; x <= cx + 5; x++) {
                put(b, x, Y + 5 + k, cz - 5 + k, "spruce_stairs[facing=south]");
                put(b, x, Y + 5 + k, cz + 5 - k, "spruce_stairs[facing=north]");
                if (k < 5) for (int z = cz - 4 + k; z <= cz + 4 - k; z++) if (x == cx - 4 || x == cx + 4) put(b, x, Y + 5 + k, z, "spruce_planks");
            }
        for (int x = cx - 5; x <= cx + 5; x++) put(b, x, Y + 10, cz, "spruce_slab[type=bottom]");
        // the chimney with smoke, the forge, the tools
        for (int y = 1; y <= 12; y++) put(b, cx - 3, Y + y, cz - 3, y % 4 == 0 ? Material.STONE_BRICKS : Material.COBBLESTONE);
        put(b, cx - 3, Y + 13, cz - 3, "campfire[lit=true,signal_fire=true]");
        put(b, cx - 3, Y + 1, cz - 2, "blast_furnace[facing=east,lit=true]");
        put(b, cx - 2, Y + 1, cz - 3, "furnace[facing=south,lit=true]");
        put(b, cx - 3, Y + 1, cz, Material.LAVA_CAULDRON);
        put(b, cx - 3, Y + 1, cz + 1, "water_cauldron[level=3]");
        put(b, cx - 1, Y + 1, cz + 2, "anvil[facing=north]");
        put(b, cx - 3, Y + 1, cz + 3, Material.SMITHING_TABLE);
        put(b, cx - 2, Y + 1, cz + 3, "grindstone[face=floor,facing=north]");
        put(b, cx - 1, Y + 1, cz - 3, "barrel[facing=up]");
        put(b, cx, Y + 1, cz - 3, "barrel[facing=up]");
        put(b, cx - 1, Y + 2, cz - 3, "coal_block");
        put(b, cx, Y + 4, cz, "lantern[hanging=true]");
        put(b, cx + 1, Y + 1, cz + 3, "stonecutter[facing=north]");
        // a woodpile and a cart outside
        for (int y = 1; y <= 2; y++) for (int z = cz - 3; z <= cz - 1; z++) put(b, cx + 5, Y + y, z - 4, "spruce_log[axis=z]");
        put(b, cx + 4, Y + 3, cz - 2, "red_wall_banner[facing=east]");
        put(b, cx + 4, Y + 3, cz + 2, "red_wall_banner[facing=east]");
    }

    /** East: the archive - a timber hall open to the square, shelves of books, lecterns, and the podiums of today's best. */
    private void hall(Map<Long, BlockData> b, Random r) {
        int cx = 24, cz = 2;
        for (int x = cx - 4; x <= cx + 4; x++)
            for (int z = cz - 7; z <= cz + 7; z++) {
                boolean edge = Math.abs(x - cx) == 4 || Math.abs(z - cz) == 7;
                put(b, x, Y, z, edge ? Material.COBBLESTONE : r.nextInt(5) == 0 ? Material.MOSSY_STONE_BRICKS : Material.STONE_BRICKS);
                boolean post = edge && (Math.abs(z - cz) == 7 || Math.abs(z - cz) % 4 == 3) && (Math.abs(x - cx) == 4 || Math.abs(z - cz) == 7 && Math.abs(x - cx) % 4 == 0);
                if (post) for (int y = 1; y <= 5; y++) put(b, x, Y + y, z, "stripped_spruce_log[axis=y]");
                // the roof: a flat spruce roof with a beam round it
                put(b, x, Y + 6, z, edge ? "stripped_spruce_log[axis=" + (Math.abs(x - cx) == 4 ? "z" : "x") + "]" : "spruce_planks");
                if (!edge) put(b, x, Y + 7, z, "spruce_slab[type=bottom]");
            }
        // the back wall: books between the posts
        for (int z = cz - 6; z <= cz + 6; z++)
            for (int y = 1; y <= 5; y++) {
                if (Math.abs(z - cz) % 4 == 3) continue;
                put(b, cx + 4, Y + y, z, y == 1 ? "cobblestone" : y == 5 ? "spruce_planks" : "bookshelf");
            }
        // the side walls half closed: a low wall with windows
        for (int x = cx - 3; x <= cx + 3; x++)
            for (int zs : new int[]{cz - 7, cz + 7}) {
                if (Math.abs(x - cx) % 4 == 0) continue;
                put(b, x, Y + 1, zs, "cobblestone");
                put(b, x, Y + 2, zs, "spruce_planks");
                put(b, x, Y + 5, zs, "spruce_planks");
            }
        for (int z = cz - 5; z <= cz + 5; z += 5) put(b, cx + 3, Y + 4, z, "red_wall_banner[facing=west]");
        // podiums: stone steps, the first the highest
        int[][] pods = {{cx + 2, cz, 3}, {cx + 2, cz - 4, 2}, {cx + 2, cz + 4, 1}};
        for (int[] p : pods)
            for (int y = 1; y <= p[2]; y++) put(b, p[0], Y + y, p[1], y == p[2] ? (p[2] == 3 ? "chiseled_stone_bricks" : "polished_andesite") : "stone_bricks");
        put(b, cx - 2, Y + 1, cz - 6, "lectern[facing=east]");
        put(b, cx - 2, Y + 1, cz + 6, "lectern[facing=east]");
        put(b, cx + 3, Y + 1, cz - 2, "chiseled_bookshelf[facing=west]");
        put(b, cx + 3, Y + 1, cz + 2, "barrel[facing=up]");
        put(b, cx + 3, Y + 2, cz + 2, "candle[candles=3,lit=true]");
        put(b, cx, Y + 5, cz - 3, "lantern[hanging=true]");
        put(b, cx, Y + 5, cz + 3, "lantern[hanging=true]");
    }

    /** Market stalls by the arrival: striped awnings, barrels and crates. */
    private void stalls(Map<Long, BlockData> b, Random r) {
        int[][] st = {{-9, 20, 0}, {9, 20, 1}};
        for (int[] s : st) {
            for (int x = s[0] - 2; x <= s[0] + 2; x++)
                for (int z = s[1] - 1; z <= s[1] + 1; z++) {
                    put(b, x, Y + 4, z, (x + s[0]) % 2 == 0 ? "red_wool" : "white_wool");
                    if (Math.abs(x - s[0]) == 2 && Math.abs(z - s[1]) == 1) for (int y = 1; y <= 3; y++) put(b, x, Y + y, z, "spruce_fence");
                }
            for (int x = s[0] - 1; x <= s[0] + 1; x++) put(b, x, Y + 1, s[1] - 1, x == s[0] ? "barrel[facing=up]" : "spruce_slab[type=top]");
            put(b, s[0] - 1, Y + 2, s[1] - 1, s[2] == 0 ? "flower_pot" : "cake");
            put(b, s[0] + 1, Y + 2, s[1] - 1, "lantern[hanging=false]");
            put(b, s[0] + 1, Y + 1, s[1] + 1, Material.HAY_BLOCK);
            put(b, s[0] - 2, Y + 1, s[1] + 1, "barrel[facing=up]");
        }
        lamp(b, -3, 25, "east");
        lamp(b, 3, 15, "west");
    }

    /** The adventurers' camp: two tents, a campfire with log seats, a weapon rack. */
    private void camp(Map<Long, BlockData> b, Random r) {
        put(b, -15, Y + 1, 8, "campfire[lit=true]");
        put(b, -17, Y + 1, 8, "spruce_log[axis=z]");
        put(b, -13, Y + 1, 8, "spruce_log[axis=z]");
        put(b, -15, Y + 1, 10, "spruce_log[axis=x]");
        int[][] tents = {{-13, -13, 0}, {-20, -12, 1}};
        for (int[] t : tents) {
            String wool = t[2] == 0 ? "white_wool" : "light_gray_wool";
            for (int z = t[1] - 2; z <= t[1] + 2; z++) {
                for (int k = 0; k <= 2; k++) {
                    put(b, t[0] - 2 + k, Y + 1 + k, z, wool);
                    put(b, t[0] + 2 - k, Y + 1 + k, z, wool);
                }
                if (Math.abs(z - t[1]) < 2) for (int y = 1; y <= 2; y++) for (int x = t[0] - 1; x <= t[0] + 1; x++) if (!(y == 2 && x != t[0])) put(b, x, Y + y, z, Material.AIR);
            }
            put(b, t[0], Y + 3, t[1] + 2, "red_wool");
            put(b, t[0], Y + 1, t[1] + 2, Material.AIR);
            put(b, t[0], Y + 2, t[1] + 2, Material.AIR);
            put(b, t[0] - 1, Y + 1, t[1] - 1, "barrel[facing=up]");
            put(b, t[0] + 1, Y + 1, t[1] - 1, "red_carpet");
            put(b, t[0] + 1, Y + 1, t[1], "red_carpet");
            put(b, t[0], Y + 1, t[1] + 3, "lantern[hanging=false]");
        }
        // a weapon rack: fence posts, the blades are the armour stands' business - here hay targets and a chest of arrows
        for (int x = -18; x <= -15; x++) put(b, x, Y + 1, -8, "spruce_fence");
        put(b, -16, Y + 2, -8, "spruce_slab[type=bottom]");
        put(b, -17, Y + 2, -8, "spruce_slab[type=bottom]");
        put(b, -14, Y + 1, -8, "chest[facing=south]");
    }

    /** South-east: a little field of wheat with a water channel, a scarecrow and hay. */
    private void farm(Map<Long, BlockData> b, Random r) {
        for (int x = 13; x <= 21; x++)
            for (int z = 11; z <= 17; z++) {
                boolean border = x == 13 || x == 21 || z == 11 || z == 17;
                if (border) {
                    put(b, x, Y, z, "stripped_spruce_log[axis=" + (x == 13 || x == 21 ? "z" : "x") + "]");
                    if ((x == 13 || x == 21) && (z == 11 || z == 17)) put(b, x, Y + 1, z, "spruce_fence");
                    continue;
                }
                if (z == 14) {
                    put(b, x, Y, z, Material.WATER);
                    continue;
                }
                put(b, x, Y, z, "farmland[moisture=7]");
                put(b, x, Y + 1, z, "wheat[age=" + (4 + r.nextInt(4)) + "]");
            }
        // the scarecrow
        put(b, 17, Y + 1, 12, Material.AIR);
        put(b, 17, Y + 1, 13, Material.AIR);
        put(b, 17, Y, 12, "coarse_dirt");
        put(b, 17, Y + 1, 12, "spruce_fence");
        put(b, 17, Y + 2, 12, "hay_block");
        put(b, 17, Y + 3, 12, "carved_pumpkin[facing=south]");
        for (int[] hb : new int[][]{{22, 12}, {22, 13}, {23, 12}}) put(b, hb[0], Y + 1, hb[1], "hay_block");
        put(b, 22, Y + 2, 12, "hay_block");
        put(b, 22, Y + 1, 16, "composter");
    }

    /** North-east: an archery range - a shooting line and targets on hay bales. */
    private void range(Map<Long, BlockData> b, Random r) {
        for (int z = -16; z <= -10; z++) put(b, 11, Y, z, "stripped_spruce_log[axis=z]");
        for (int z : new int[]{-15, -12}) {
            put(b, 21, Y + 1, z, "hay_block");
            put(b, 21, Y + 2, z, "target");
        }
        put(b, 21, Y + 1, -9, "hay_block");
        put(b, 12, Y + 1, -16, "barrel[facing=up]");
        put(b, 12, Y + 2, -16, "spruce_slab[type=bottom]");
        lamp(b, 12, -9, "east");
    }

    /** Spruces and a few oaks round the edge, only where the ground is. */
    private void trees(Map<Long, BlockData> b, Random r) {
        int[][] trees = {{-26, -10}, {-14, -22}, {14, -22}, {27, -12}, {28, 16}, {-28, 4}, {-9, 28}, {11, 28}, {-30, -18}, {24, 24}, {-22, 26}, {-4, -28}, {31, 4}};
        for (int i = 0; i < trees.length; i++) {
            int x = trees[i][0], z = trees[i][1];
            if (!has(b, x, Y, z) || has(b, x, Y + 1, z) && !at(b, x, Y + 1, z).name().matches(".*(GRASS|BUSH|DANDELION|CORNFLOWER|POPPY|DAISY|FERN).*")) continue;
            if (i % 4 == 3) oak(b, r, x, Y, z);
            else spruce(b, r, x, Y, z, 7 + r.nextInt(4));
        }
    }

    private void spruce(Map<Long, BlockData> b, Random r, int x, int base, int z, int h) {
        put(b, x, base, z, Material.PODZOL);
        for (int y = 1; y <= h; y++) put(b, x, base + y, z, "spruce_log[axis=y]");
        for (int y = 3; y <= h + 1; y++) {
            int k = h + 1 - y;
            double rad = (y % 2 == 0 ? 1.2 : 2.3) * Math.min(1, k / 3.0 + 0.4);
            for (int dx = -3; dx <= 3; dx++)
                for (int dz = -3; dz <= 3; dz++) {
                    if (dx == 0 && dz == 0 && y <= h) continue;
                    if (Math.hypot(dx, dz) > rad) continue;
                    if (!has(b, x + dx, base + y, z + dz)) put(b, x + dx, base + y, z + dz, "spruce_leaves[persistent=true]");
                }
        }
        put(b, x, base + h + 1, z, "spruce_leaves[persistent=true]");
        put(b, x, base + h + 2, z, "spruce_leaves[persistent=true]");
    }

    private void oak(Map<Long, BlockData> b, Random r, int x, int base, int z) {
        int h = 5 + r.nextInt(2);
        for (int y = 1; y <= h; y++) put(b, x, base + y, z, "oak_log[axis=y]");
        for (int dx = -3; dx <= 3; dx++)
            for (int dz = -3; dz <= 3; dz++)
                for (int dy = -1; dy <= 2; dy++) {
                    double d = Math.hypot(dx, dz) + Math.abs(dy - 0.5) * 0.9;
                    if (d > 3.2 || r.nextInt(7) == 0 || dx == 0 && dz == 0 && dy <= 0) continue;
                    put(b, x + dx, base + h + dy, z + dz, r.nextInt(5) == 0 ? "flowering_azalea_leaves[persistent=true]" : "oak_leaves[persistent=true]");
                }
    }

    /** A little rock floating in the sky. */
    private void rock(Map<Long, BlockData> b, Random r, int x, int y, int z, int rad, boolean tree) {
        for (int dx = -rad; dx <= rad; dx++)
            for (int dz = -rad; dz <= rad; dz++) {
                double d = Math.hypot(dx, dz);
                if (d > rad + 0.3) continue;
                put(b, x + dx, y, z + dz, r.nextInt(4) == 0 ? Material.COARSE_DIRT : Material.GRASS_BLOCK);
                int depth = (int) Math.round((rad - d) * 1.4) + 1;
                for (int k = 1; k <= depth; k++) put(b, x + dx, y - k, z + dz, k > depth - 1 ? Material.TUFF : Material.STONE);
            }
        if (tree) spruce(b, r, x, y, z, 5);
        else {
            put(b, x, y + 1, z, "cobblestone_wall");
            put(b, x, y + 2, z, "spruce_fence");
            put(b, x, y + 3, z, "lantern[hanging=false]");
        }
    }

    // ================================================================ the people, the boards, the statues

    private Mannequin person(Location at, String skin, Material hand, String nameCs, String nameEn, String subCs, String subEn, Consumer<Player> action) {
        Mannequin m = w.spawn(at, Mannequin.class, e -> {
            e.setProfile(ResolvableProfile.resolvableProfile().skinPatch(s -> s.body(Key.key("rlgmng", "entity/npc/" + skin)).model(PlayerTextures.SkinModel.CLASSIC)).build());
            e.setImmovable(true);
            e.setAI(false);
            e.setSilent(true);
            e.setInvulnerable(true);
            e.setCollidable(false);
            e.setPersistent(false);
            e.setDescription(null);
            e.addScoreboardTag(NPC);
            if (hand != null) e.getEquipment().setItemInMainHand(new ItemStack(hand));
        });
        if (action != null) actions.put(m.getUniqueId(), action);
        for (Language l : Language.values()) {
            boolean c = l == Language.CS;
            holo(at.clone().add(0, 2.35, 0), l, 160, 0.9f).text(Text.mm((c ? nameCs : nameEn) + (subCs == null ? "" : "\n" + (c ? subCs : subEn))));
        }
        return m;
    }

    private TextDisplay holo(Location at, Language l, int width, float scale) {
        TextDisplay d = w.spawn(at, TextDisplay.class, x -> {
            x.setPersistent(false);
            x.setVisibleByDefault(false);
            x.setBillboard(Display.Billboard.CENTER);
            x.setShadowed(true);
            x.setLineWidth(width);
            x.setBackgroundColor(Color.fromARGB(110, 10, 8, 12));
            x.addScoreboardTag(HOLO);
            x.setTransformation(new org.bukkit.util.Transformation(new org.joml.Vector3f(), new org.joml.AxisAngle4f(), new org.joml.Vector3f(scale, scale, scale), new org.joml.AxisAngle4f()));
        });
        holos.get(l).add(d);
        return d;
    }

    /** The people, the signs and the boards (not saved: made again on every start). */
    private void people() {
        for (Entity e : w.getEntities()) if (e.getScoreboardTags().contains(HOLO) || e.getScoreboardTags().contains(NPC)) e.remove();
        for (List<TextDisplay> l : holos.values()) l.clear();
        actions.clear();
        java.util.Arrays.fill(statues, null);
        java.util.Arrays.fill(statueNames, null);
        Location gk = new Location(w, OX - 1.5, Y + 1, OZ - 22.5, 0f, 0);
        person(gk, "tw_keeper", Material.NETHER_STAR, "<gradient:#ff3b3b:#ffb03b><bold>Strážce brány", "<gradient:#ff3b3b:#ffb03b><bold>The Gatekeeper",
                "<gray>Začni run", "<gray>Start a run", game::startMenu);
        person(new Location(w, OX - 18.5, Y + 1, OZ + 2.5, -90f, 0), "tw_smith", Material.AMETHYST_SHARD, "<gold><bold>Mistr kovář", "<gold><bold>The Forge Master",
                "<gray>Vylepšení věže za <aqua>⬢ střepy", "<gray>Tower upgrades for <aqua>⬢ shards", game::perkMenu);
        person(new Location(w, OX + 18.5, Y + 1, OZ - 1.5, 90f, 0), "tw_scribe", Material.WRITABLE_BOOK, "<aqua><bold>Archivář", "<aqua><bold>The Archivist",
                "<gray>Statistiky a žebříčky", "<gray>Stats and leaderboards", p -> game.recordsMenu(p));
        person(new Location(w, OX + 4.5, Y + 1, OZ + 19.5, 160f, 0), "tw_guide", Material.MAP, "<green><bold>Průvodce", "<green><bold>The Guide",
                "<gray>Jak se hraje? (tutoriál)", "<gray>How to play? (tutorial)", game::guide);
        // adventurers resting round the campfire and at the stalls: life, nothing to click
        String[][] idle = {{"tw_archer", "-17", "9.5", "90"}, {"tw_brawler", "-13", "10", "-120"}, {"tw_duelist", "-9", "18", "0"}, {"tw_alchemist", "9.5", "18", "0"}, {"tw_leaper", "16", "-14", "-150"}};
        for (String[] s : idle) {
            Location at = new Location(w, OX + Double.parseDouble(s[1]) + 0.5, Y + 1, OZ + Double.parseDouble(s[2]) + 0.5, Float.parseFloat(s[3]), 0);
            Mannequin m = w.spawn(at, Mannequin.class, e -> {
                e.setProfile(ResolvableProfile.resolvableProfile().skinPatch(sp -> sp.body(Key.key("rlgmng", "entity/npc/" + s[0])).model(PlayerTextures.SkinModel.CLASSIC)).build());
                e.setImmovable(true);
                e.setAI(false);
                e.setSilent(true);
                e.setInvulnerable(true);
                e.setPersistent(false);
                e.setDescription(null);
                e.addScoreboardTag(NPC);
            });
            m.setCustomNameVisible(false);
        }
        for (Language l : Language.values()) {
            boolean c = l == Language.CS;
            holo(new Location(w, TX + 0.5, Y + 10.5, TZ + TR_OUT + 2.5), l, 260, 1.3f).text(Text.mm("<gradient:#ff3b3b:#ffb03b><bold>" + PackIcons.title("ROGUELIKE TOWER") + "</bold></gradient>\n"
                    + (c ? "<white>25 pater · 5 fází · 5 bossů" : "<white>25 floors · 5 phases · 5 bosses")));
            holo(new Location(w, OX + 0.5, Y + 7, OZ + 0.5), l, 240, 1f).text(Text.mm("<gradient:#ff3b3b:#ffb03b><bold>" + PackIcons.title("ROGUELIKE TOWER") + "</bold></gradient>\n"
                    + (c ? "<gray>Kolik pater zvládneš?\n<white>▲ <gray>Brána věže je na severu" : "<gray>How high can you climb?\n<white>▲ <gray>The tower gate is north")));
            int li = l.ordinal();
            if (boards == null) boards = new TextDisplay[Language.values().length][3];
            boards[li][0] = holo(new Location(w, OX + 24.5, Y + 10.2, OZ - 4.5), l, 170, 0.9f);
            boards[li][1] = holo(new Location(w, OX + 24.5, Y + 10.8, OZ + 2.5), l, 170, 0.9f);
            boards[li][2] = holo(new Location(w, OX + 24.5, Y + 10.2, OZ + 9.5), l, 170, 0.9f);
        }
        refresh();
        for (Player p : w.getPlayers()) show(p);
    }

    private static final int[][] PODIUM = {{26, 2, 3}, {26, -2, 2}, {26, 6, 1}};

    void refresh() {
        if (boards == null) return;
        for (Language l : Language.values()) {
            boolean c = l == Language.CS;
            TextDisplay[] bs = boards[l.ordinal()];
            text(bs[0], c ? "<yellow><bold>TENTO TÝDEN" : "<yellow><bold>THIS WEEK", game.data.top(true, 8));
            text(bs[1], c ? "<gold><bold>DNES</bold> <gray>Denní výzva" : "<gold><bold>TODAY</bold> <gray>Daily", game.data.top(false, 8));
            text(bs[2], c ? "<aqua><bold>NAVŽDY</bold> <gray>Volný výstup" : "<aqua><bold>ALL TIME</bold> <gray>Free Climb", game.data.topFree(8));
        }
        // statues of today's best three, in their own skins
        List<Map.Entry<UUID, Long>> top = game.data.top(false, 3);
        for (int i = 0; i < 3; i++) statue(i, i < top.size() ? game.data.name(top.get(i).getKey()) : null, i < top.size() ? TowerData.floorOf(top.get(i).getValue()) : 0);
    }

    private void statue(int place, String name, int floor) {
        Mannequin m = statues[place];
        if (m == null || !m.isValid()) {
            int[] s = PODIUM[place];
            Location at = new Location(w, OX + s[0] + 0.5, Y + s[2] + 1, OZ + s[1] + 0.5, 90f, 0);
            m = w.spawn(at, Mannequin.class, e -> {
                e.setImmovable(true);
                e.setAI(false);
                e.setSilent(true);
                e.setInvulnerable(true);
                e.setCollidable(false);
                e.setPersistent(false);
                e.setDescription(null);
                e.addScoreboardTag(NPC);
                var scale = e.getAttribute(Attribute.SCALE);
                if (scale != null) scale.setBaseValue(place == 0 ? 0.9 : 0.8);
                e.getEquipment().setItemInMainHand(new ItemStack(place == 0 ? Material.NETHER_STAR : Material.IRON_SWORD));
                if (place == 0) e.getEquipment().setHelmet(new ItemStack(Material.GOLDEN_HELMET));
            });
            statues[place] = m;
            statueNames[place] = null;
        }
        Mannequin st = m;
        String[] medal = {"<gold><bold>#1", "<#c0c0c0><bold>#2", "<#cd7f32><bold>#3"};
        st.setCustomNameVisible(true);
        if (name == null) {
            st.customName(Text.mm(medal[place] + "</bold> <dark_gray>???"));
            return;
        }
        st.customName(Text.mm(medal[place] + "</bold> <white>" + name + " <dark_gray>· <yellow>" + floor));
        if (name.equals(statueNames[place])) return;
        statueNames[place] = name;
        plugin.leaderboards().skinOf(name).thenAccept(skin -> Bukkit.getScheduler().runTask(plugin, () -> {
            if (!st.isValid() || !name.equals(statueNames[place])) return;
            // no known skin: a Mojang lookup for an offline name is only refused (HTTP 429 in the console)
            if (skin == null) {
                st.setProfile(io.papermc.paper.datacomponent.item.ResolvableProfile.resolvableProfile().skinPatch(sp -> sp.body(net.kyori.adventure.key.Key.key("minecraft", "entity/player/wide/steve"))).build());
                return;
            }
            PlayerProfile prof = Bukkit.createProfile(UUID.nameUUIDFromBytes(("towerstatue:" + name).getBytes()), name);
            prof.setProperty(new ProfileProperty("textures", skin.value(), skin.signature()));
            st.setProfile(ResolvableProfile.resolvableProfile(prof));
        }));
    }

    private void text(TextDisplay d, String title, List<Map.Entry<UUID, Long>> top) {
        if (d == null || !d.isValid()) return;
        StringBuilder sb = new StringBuilder(title);
        String[] medal = {"<gold>", "<#c0c0c0>", "<#cd7f32>"};
        for (int i = 0; i < 8; i++) {
            sb.append("\n").append(i < 3 ? medal[i] : "<gray>").append("#").append(i + 1).append(" ");
            if (i < top.size()) sb.append("<white>").append(game.data.name(top.get(i).getKey())).append(" <dark_gray>· <yellow>").append(TowerData.floorOf(top.get(i).getValue()))
                    .append(" <dark_gray>").append(Text.mmss((int) TowerData.secondsOf(top.get(i).getValue())));
            else sb.append("<dark_gray>???");
        }
        d.text(Text.mm(sb.toString()));
    }

    void show(Player p) {
        Language mine = Lang.of(p);
        for (Map.Entry<Language, List<TextDisplay>> e : holos.entrySet())
            for (TextDisplay d : e.getValue()) {
                if (!d.isValid()) continue;
                if (e.getKey() == mine) p.showEntity(plugin, d);
                else p.hideEntity(plugin, d);
            }
    }

    void hide(Player p) {
        for (List<TextDisplay> l : holos.values()) for (TextDisplay d : l) if (d.isValid()) p.hideEntity(plugin, d);
    }

    /** Fireflies over the meadow, spores round the red trees, the gate shimmering, the fountain splashing, smoke. */
    private void ambience() {
        if (w.getPlayers().isEmpty()) return;
        Random r = new Random();
        w.spawnParticle(Particle.REVERSE_PORTAL, new Location(w, TX + 0.5, Y + 3.5, TZ + TR_IN - 0.5), 18, 1.4, 1.8, 0.6, 0.02);
        w.spawnParticle(Particle.DUST, new Location(w, TX + 0.5, Y + 3.5, TZ + TR_OUT + 0.5), 6, 1.6, 2, 0.2, 0, new Particle.DustOptions(Color.fromRGB(200, 60, 50), 1.0f));
        for (int i = 0; i < 3; i++) w.spawnParticle(Particle.FIREFLY, OX + r.nextInt(60) - 30 + 0.5, Y + 1.5 + r.nextDouble() * 2, OZ + r.nextInt(60) - 28 + 0.5, 1, 0.3, 0.3, 0.3, 0);
        // water dripping off the island's edge
        w.spawnParticle(Particle.FALLING_WATER, new Location(w, OX - 30.5, Y - 4, OZ + 18.5), 3, 1.5, 0.5, 1.5, 0);
        // motes rising round the tower
        w.spawnParticle(Particle.END_ROD, new Location(w, TX + 0.5, Y + 30 + r.nextInt(90), TZ + 0.5), 2, 15, 3, 15, 0.01);
    }
}
