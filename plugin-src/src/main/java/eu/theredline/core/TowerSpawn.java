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
 * The spawn of Roguelike Tower: a floating island in the sky with red-leaved trees, meadows and paths, a pond, market
 * stalls by the arrival, and north of it, over a bridge, the tower itself - five tiers in the stone of the five phases,
 * balconies on the ledges, glowing windows, chains down to little rocks floating round it, and a red and gold crown.
 * <p>
 * Everything is done through people: the Gatekeeper at the bridge starts a run, the Forge Master in the smithy (west)
 * sells the tower upgrades for shards, the Archivist in the hall of records (east) shows the stats and the boards (with
 * statues of today's best three in their own skins) and the Guide by the arrival plays the tutorial again.
 */
final class TowerSpawn {

    /** Version 2: the new island (the old plaza at 0,0 is simply left behind out of sight). */
    private static final int VERSION = 2, Y = 100, OX = 0, OZ = -3000;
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
        tower(b, r);
        forgeHouse(b, r);
        hall(b);
        stalls(b, r);
        plugin.getLogger().info("Building the Roguelike Tower spawn (" + b.size() + " blocks)...");
        q.add(b, () -> {
            plugin.getLogger().info("Built the Roguelike Tower spawn");
            people();
        });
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

    /** The island: an uneven shore, grass and meadow, paths, the round plaza, a pond, trees and the rock under it. */
    private void island(Map<Long, BlockData> b, Random r) {
        int R = 34;
        for (int x = -R - 8; x <= R + 8; x++)
            for (int z = -R - 6; z <= R + 8; z++) {
                double a = Math.atan2(z, x), d = Math.hypot(x, z * 1.05);
                double edge = R + (noise(5, Math.cos(a) * 3 + 10, Math.sin(a) * 3 + 10) - 0.5) * 14;
                if (d > edge) continue;
                double toEdge = edge - d;
                double n = noise(9, x / 7.0, z / 7.0);
                // the top: the plaza, the paths, else grass with patches of moss, podzol and coarse dirt
                Material top;
                double pd = Math.hypot(x, z);
                boolean path = Math.abs(x) <= 1 && z < 0 || Math.abs(x) <= 1 && z > 0 || Math.abs(z - 2) <= 1 && Math.abs(x) > 12;
                path = path || Math.abs(Math.abs(x) - Math.abs(z)) <= 1 && pd > 13 && pd < 22 && z > 0;
                if (pd <= 12.5) top = pd <= 2.5 ? Material.GOLD_BLOCK : pd <= 3.5 ? Material.RED_CONCRETE : pd <= 4.5 ? Material.CHISELED_QUARTZ_BLOCK
                        : Math.abs(pd - 9) < 0.7 ? Material.RED_NETHER_BRICKS : pd > 11.6 ? Material.POLISHED_BLACKSTONE_BRICKS
                        : r.nextInt(5) == 0 ? Material.POLISHED_BLACKSTONE_BRICKS : Material.POLISHED_BLACKSTONE;
                else if (path) top = r.nextInt(6) == 0 ? Material.COBBLESTONE : r.nextInt(3) == 0 ? Material.PACKED_MUD : Material.DIRT_PATH;
                else if (n > 0.72) top = Material.MOSS_BLOCK;
                else if (n < 0.2) top = Material.PODZOL;
                else if (toEdge < 1.5 && r.nextBoolean()) top = Material.COARSE_DIRT;
                else top = Material.GRASS_BLOCK;
                put(b, x, Y, z, top);
                // the rock beneath, deeper in the middle, ragged at the bottom
                int depth = (int) Math.round(Math.min(18, toEdge * 0.9 + 2 + noise(13, x / 4.0, z / 4.0) * 4));
                for (int y = 1; y <= depth; y++) {
                    Material m = y <= 2 ? (top == Material.GRASS_BLOCK || top == Material.MOSS_BLOCK || top == Material.PODZOL ? Material.DIRT : Material.STONE)
                            : y > depth - 3 ? (r.nextBoolean() ? Material.TUFF : Material.DEEPSLATE) : r.nextInt(6) == 0 ? Material.ANDESITE : Material.STONE;
                    put(b, x, Y - y, z, m);
                }
                // roots and moss hanging from the underside
                if (r.nextInt(14) == 0) put(b, x, Y - depth - 1, z, r.nextBoolean() ? "hanging_roots" : "pointed_dripstone[vertical_direction=down,thickness=tip]");
                // the meadow: flowers in clusters, grass, never on the plaza or the paths
                if ((top == Material.GRASS_BLOCK || top == Material.MOSS_BLOCK) && pd > 13.5) {
                    double f = noise(21, x / 3.0, z / 3.0);
                    if (f > 0.7) put(b, x, Y + 1, z, r.nextInt(3) == 0 ? Material.RED_TULIP : r.nextBoolean() ? Material.POPPY : Material.OXEYE_DAISY);
                    else if (f > 0.45 && r.nextInt(3) == 0) put(b, x, Y + 1, z, r.nextInt(4) == 0 ? Material.FERN : Material.SHORT_GRASS);
                }
            }
        // the plaza's ring of benches and lamp posts with banners
        for (int i = 0; i < 8; i++) {
            double a = Math.PI * 2 * i / 8 + Math.PI / 8;
            int x = (int) Math.round(Math.cos(a) * 11.5), z = (int) Math.round(Math.sin(a) * 11.5);
            for (int y = 1; y <= 3; y++) put(b, x, Y + y, z, Material.POLISHED_BLACKSTONE_WALL);
            put(b, x, Y + 4, z, Material.GOLD_BLOCK);
            put(b, x, Y + 5, z, "lantern[hanging=false]");
            String face = Math.abs(x) > Math.abs(z) ? (x > 0 ? "east" : "west") : (z > 0 ? "south" : "north");
            put(b, x + (face.equals("east") ? 1 : face.equals("west") ? -1 : 0), Y + 3, z + (face.equals("south") ? 1 : face.equals("north") ? -1 : 0), "red_wall_banner[facing=" + face + "]");
        }
        // a fountain in the middle: a basin, a column of quartz, the RLGMNG gold on top
        for (int x = -2; x <= 2; x++)
            for (int z = -2; z <= 2; z++) {
                double d = Math.hypot(x, z);
                if (d > 2.6) continue;
                put(b, x, Y + 1, z, d > 1.6 ? Material.RED_NETHER_BRICKS : Material.WATER);
            }
        put(b, 0, Y + 1, 0, Material.CHISELED_QUARTZ_BLOCK);
        put(b, 0, Y + 2, 0, Material.QUARTZ_PILLAR);
        put(b, 0, Y + 3, 0, Material.QUARTZ_PILLAR);
        put(b, 0, Y + 4, 0, Material.GOLD_BLOCK);
        put(b, 0, Y + 5, 0, "lantern[hanging=false]");
        // the pond in the south-west, with reeds and lily pads
        for (int x = -24; x <= -14; x++)
            for (int z = 12; z <= 22; z++) {
                double d = Math.hypot((x + 19) / 1.2, z - 17);
                if (d > 4.6) continue;
                if (d > 3.8) {
                    put(b, x, Y, z, Material.MUD);
                    if (r.nextInt(3) == 0) put(b, x, Y + 1, z, Material.SUGAR_CANE);
                    continue;
                }
                put(b, x, Y, z, Material.WATER);
                put(b, x, Y - 1, z, d < 2 ? Material.WATER : Material.CLAY);
                put(b, x, Y - 2, z, Material.CLAY);
                if (r.nextInt(7) == 0) put(b, x, Y + 1, z, Material.LILY_PAD);
            }
        // red-leaved trees (the Redline colours) and a few green ones, round the edges
        int[][] trees = {{-26, -10}, {-14, -22}, {14, -22}, {27, -12}, {28, 14}, {-28, 4}, {-9, 28}, {11, 27}, {-30, -18}, {24, 24}, {-22, 26}, {30, -2}};
        for (int i = 0; i < trees.length; i++) tree(b, r, trees[i][0], trees[i][1], i % 3 != 2);
        // small floating rocks round the island, a few with a lantern or a tree
        int[][] rocks = {{-48, -14, 4}, {46, -20, -3}, {44, 26, 6}, {-46, 30, -5}, {-30, -54, 9}, {32, -60, 12}};
        for (int[] k : rocks) rock(b, r, k[0], Y + k[2], k[1], 3 + r.nextInt(3), r.nextBoolean());
    }

    private void tree(Map<Long, BlockData> b, Random r, int x, int z, boolean red) {
        int h = 5 + r.nextInt(3);
        String log = red ? "dark_oak_log[axis=y]" : "oak_log[axis=y]";
        for (int y = 1; y <= h; y++) put(b, x, Y + y, z, log);
        for (int dx = -3; dx <= 3; dx++)
            for (int dz = -3; dz <= 3; dz++)
                for (int dy = -1; dy <= 2; dy++) {
                    double d = Math.hypot(dx, dz) + Math.abs(dy - 0.5) * 0.9;
                    if (d > 3.2 || r.nextInt(7) == 0) continue;
                    if (dx == 0 && dz == 0 && dy <= 0) continue;
                    Material leaf = red ? (r.nextInt(12) == 0 ? Material.SHROOMLIGHT : Material.NETHER_WART_BLOCK) : Material.AZALEA_LEAVES;
                    if (leaf == Material.AZALEA_LEAVES) put(b, x + dx, Y + h + dy, z + dz, r.nextInt(4) == 0 ? "flowering_azalea_leaves[persistent=true]" : "azalea_leaves[persistent=true]");
                    else put(b, x + dx, Y + h + dy, z + dz, leaf);
                }
        if (red) for (int i = 0; i < 4; i++) {
            int vx = x + r.nextInt(5) - 2, vz = z + r.nextInt(5) - 2;
            put(b, vx, Y + h - 2, vz, "weeping_vines");
        }
    }

    /** A little rock floating in the sky. */
    private void rock(Map<Long, BlockData> b, Random r, int x, int y, int z, int rad, boolean tree) {
        for (int dx = -rad; dx <= rad; dx++)
            for (int dz = -rad; dz <= rad; dz++) {
                double d = Math.hypot(dx, dz);
                if (d > rad + 0.3) continue;
                put(b, x + dx, y, z + dz, Material.GRASS_BLOCK);
                int depth = (int) Math.round((rad - d) * 1.4) + 1;
                for (int k = 1; k <= depth; k++) put(b, x + dx, y - k, z + dz, k > depth - 1 ? Material.TUFF : Material.STONE);
            }
        if (tree) tree2(b, r, x, y, z);
        else {
            put(b, x, y + 1, z, Material.POLISHED_BLACKSTONE_WALL);
            put(b, x, y + 2, z, "lantern[hanging=false]");
        }
    }

    private void tree2(Map<Long, BlockData> b, Random r, int x, int y, int z) {
        for (int k = 1; k <= 4; k++) put(b, x, y + k, z, "dark_oak_log[axis=y]");
        for (int dx = -2; dx <= 2; dx++) for (int dz = -2; dz <= 2; dz++) for (int dy = 3; dy <= 5; dy++)
            if (Math.hypot(dx, dz) + Math.abs(dy - 4) < 2.8 && !(dx == 0 && dz == 0 && dy < 5)) put(b, x + dx, y + dy, z + dz, r.nextInt(10) == 0 ? Material.SHROOMLIGHT : Material.NETHER_WART_BLOCK);
    }

    /** Five tiers, one per phase, balconies on the ledges, windows, banners, chains, then the crown and the spire. */
    private void tower(Map<Long, BlockData> b, Random r) {
        int tz = TZ - OZ, tx = TX - OX;
        TowerBuild.Theme[] themes = TowerBuild.Theme.values();
        for (int y = Y - 10; y <= TOWER_TOP; y++) {
            int tier = Math.max(0, Math.min(4, (y - Y) / TIER));
            TowerBuild.Palette p = themes[tier].palette();
            int inTier = (y - Y) - tier * TIER;
            boolean ledge = y >= Y && inTier <= 1 && tier > 0;
            for (int x = -TR_OUT - 4; x <= TR_OUT + 4; x++)
                for (int z = -TR_OUT - 4; z <= TR_OUT + 4; z++) {
                    double d = Math.hypot(x, z);
                    if (y < Y) {
                        if (d <= TR_OUT + 3 - (Y - y) * 0.7) put(b, tx + x, y, tz + z, r.nextInt(4) == 0 ? Material.TUFF : Material.DEEPSLATE_BRICKS);
                        continue;
                    }
                    // the balconies: a walk round the ledge with a railing
                    if (ledge && d > TR_OUT - 0.5 && d <= TR_OUT + 3.2) {
                        put(b, tx + x, y, tz + z, inTier == 0 ? p.cap : p.trim);
                        continue;
                    }
                    if (tier > 0 && inTier == 2 && d > TR_OUT + 2.2 && d <= TR_OUT + 3.2) {
                        put(b, tx + x, y, tz + z, p.rail);
                        continue;
                    }
                    if (d < TR_IN - 0.5 || d > TR_OUT + 0.5) continue;
                    double a = Math.toDegrees(Math.atan2(z, x)) + 180;
                    boolean window = inTier >= 7 && inTier <= 16 && (int) Math.floor(a / 22.5) % 2 == 0 && Math.abs(a % 22.5 - 11.25) < 3.5 && d > TR_OUT - 0.6;
                    boolean buttress = Math.abs(((a + 22.5) % 45) - 22.5) < 2.2;
                    double wear = noise(31 + tier, a / 12.0, y / 4.0);
                    Material m;
                    if (window) m = inTier == 7 || inTier == 16 ? p.cap : p.glow == Material.REDSTONE_LAMP ? Material.SHROOMLIGHT : p.glow;
                    else if (inTier == 20) m = p.trim;
                    else if (buttress) m = p.pillar;
                    else if (wear > 0.75 && p.wear != null) m = p.wear[r.nextInt(p.wear.length)];
                    else m = p.wall[r.nextInt(p.wall.length)];
                    put(b, tx + x, y, tz + z, m);
                }
            if (inTier == 0) for (int x = -TR_IN; x <= TR_IN; x++) for (int z = -TR_IN; z <= TR_IN; z++)
                if (Math.hypot(x, z) < TR_IN - 0.4) put(b, tx + x, y, tz + z, p.floor[0]);
            // banners down the walls of each tier, lanterns on the balconies
            if (tier > 0 && inTier == 3) for (int i = 0; i < 8; i++) {
                double a = Math.PI * 2 * i / 8;
                int x = (int) Math.round(Math.cos(a) * (TR_OUT + 2.6)), z = (int) Math.round(Math.sin(a) * (TR_OUT + 2.6));
                put(b, tx + x, y, tz + z, p.glow == Material.REDSTONE_LAMP ? "lantern[hanging=false]" : p.lantern + "[hanging=false]");
            }
            if (inTier == 14) for (int i = 0; i < 4; i++) {
                double a = Math.PI / 2 * i + Math.PI / 4;
                int x = (int) Math.round(Math.cos(a) * (TR_OUT + 1)), z = (int) Math.round(Math.sin(a) * (TR_OUT + 1));
                String face = Math.abs(x) > Math.abs(z) ? (x > 0 ? "east" : "west") : (z > 0 ? "south" : "north");
                put(b, tx + x, y, tz + z, p.banner + "[facing=" + face + "]");
            }
        }
        // chains from the balconies down to the floating rocks round the tower
        int[][] chains = {{-24, -10, 2}, {24, -6, 3}, {-20, 16, 1}, {22, 18, 4}};
        for (int[] c : chains) {
            int cx = tx + c[0], cz = tz + c[1], top = Y + TIER * c[2];
            rock(b, r, cx, Y + 6 + c[2] * 4, cz, 2, false);
            // from the rock up to the balcony edge
            for (int y = Y + 7 + c[2] * 4; y < top; y++) put(b, cx, y, cz, "iron_chain");
        }
        // roof and crown
        for (int x = -TR_OUT; x <= TR_OUT; x++)
            for (int z = -TR_OUT; z <= TR_OUT; z++) {
                double d = Math.hypot(x, z);
                if (d <= TR_OUT + 0.5) put(b, tx + x, TOWER_TOP, tz + z, Math.abs(d - 10) < 0.7 ? Material.GOLD_BLOCK : d > TR_OUT - 0.5 ? Material.RED_CONCRETE : Material.BLACK_CONCRETE);
            }
        for (int i = 0; i < 16; i++) {
            double a = Math.PI * 2 * i / 16;
            int x = (int) Math.round(Math.cos(a) * (TR_OUT - 1)), z = (int) Math.round(Math.sin(a) * (TR_OUT - 1));
            int h = i % 2 == 0 ? 9 : 5;
            for (int y = 1; y <= h; y++) {
                Material m = y == h ? Material.GOLD_BLOCK : y % 3 == 0 ? Material.RED_CONCRETE : Material.RED_NETHER_BRICKS;
                put(b, tx + x, TOWER_TOP + y, tz + z, m);
                put(b, tx + x + (x > 0 ? -1 : x < 0 ? 1 : 0), TOWER_TOP + y, tz + z, m);
            }
            put(b, tx + x, TOWER_TOP + h + 1, tz + z, "end_rod[facing=up]");
        }
        for (int y = 0; y <= 30; y++) {
            double rad = 7 - y * 0.23;
            for (int x = -7; x <= 7; x++)
                for (int z = -7; z <= 7; z++) {
                    double d = Math.hypot(x, z);
                    if (d > rad + 0.5 || d < rad - 1.2) continue;
                    put(b, tx + x, TOWER_TOP + y, tz + z, y % 6 == 5 ? Material.GOLD_BLOCK : (x + z + y) % 7 == 0 ? Material.SHROOMLIGHT : Material.RED_NETHER_BRICKS);
                }
        }
        put(b, tx, TOWER_TOP + 31, tz, Material.GOLD_BLOCK);
        put(b, tx, TOWER_TOP + 32, tz, Material.SEA_LANTERN);
        put(b, tx, TOWER_TOP + 33, tz, "lightning_rod[facing=up]");
        // the gate on the south side: an arch of gold and quartz, a dark shimmering plane inside, braziers
        int gz = tz + TR_OUT;
        for (int x = -4; x <= 4; x++)
            for (int y = 1; y <= 9; y++)
                for (int z = tz + TR_IN - 2; z <= gz + 1; z++) {
                    boolean inside = Math.abs(x) <= 2 && y <= 6 + (Math.abs(x) <= 1 ? 1 : 0);
                    boolean frame = !inside && (Math.abs(x) <= 3 && y <= 8);
                    if (z == gz + 1) {
                        if (frame) put(b, tx + x, Y + y, z, y == 8 || Math.abs(x) == 3 ? Material.GOLD_BLOCK : Material.CHISELED_QUARTZ_BLOCK);
                        continue;
                    }
                    if (inside) put(b, tx + x, Y + y, z, z == tz + TR_IN - 2 ? Material.CRYING_OBSIDIAN : Material.AIR);
                }
        for (int x = -2; x <= 2; x++) for (int z = tz + TR_IN - 2; z <= gz + 1; z++) put(b, tx + x, Y, z, x == 0 ? Material.RED_CONCRETE : Material.GOLD_BLOCK);
        for (int sx : new int[]{-5, 5}) {
            put(b, tx + sx, Y + 1, gz + 2, Material.POLISHED_BLACKSTONE_BRICKS);
            put(b, tx + sx, Y + 2, gz + 2, "soul_campfire[lit=true]");
        }
        // the bridge from the island to the gate
        for (int z = gz + 2; z <= -16; z++)
            for (int x = -3; x <= 3; x++) {
                if (has(b, x, Y, z) && Math.abs(x) < 3) continue;
                put(b, x, Y, z, Math.abs(x) == 3 ? Material.RED_NETHER_BRICKS : x == 0 ? Material.RED_CONCRETE : Material.POLISHED_BLACKSTONE_BRICKS);
                put(b, x, Y - 1, z, "polished_blackstone_brick_slab[type=top]");
                if (Math.abs(x) == 3) {
                    boolean post = Math.floorMod(z, 4) == 0;
                    put(b, x, Y + 1, z, post ? Material.POLISHED_BLACKSTONE_BRICKS : Material.RED_NETHER_BRICK_WALL);
                    if (post) put(b, x, Y + 2, z, "lantern[hanging=false]");
                }
            }
    }

    /** West: the smithy where the Forge Master sells the tower upgrades. */
    private void forgeHouse(Map<Long, BlockData> b, Random r) {
        int cx = -24, cz = 2;
        for (int x = cx - 4; x <= cx + 4; x++)
            for (int z = cz - 4; z <= cz + 4; z++) {
                boolean wall = Math.abs(x - cx) == 4 || Math.abs(z - cz) == 4;
                put(b, x, Y, z, wall ? Material.STONE_BRICKS : r.nextInt(4) == 0 ? Material.COBBLESTONE : Material.POLISHED_ANDESITE);
                // three walls, open to the plaza (east)
                if (wall && x != cx + 4) for (int y = 1; y <= 4; y++) put(b, x, Y + y, z, Math.abs(x - cx) == 4 && Math.abs(z - cz) == 4 ? Material.STRIPPED_SPRUCE_LOG : y == 4 ? Material.SPRUCE_PLANKS : r.nextInt(5) == 0 ? Material.MOSSY_STONE_BRICKS : Material.STONE_BRICKS);
                if (x == cx + 4 && Math.abs(z - cz) == 4) for (int y = 1; y <= 4; y++) put(b, x, Y + y, z, Material.STRIPPED_SPRUCE_LOG);
            }
        // a pitched roof of dark oak stairs
        for (int k = 0; k <= 5; k++)
            for (int x = cx - 5; x <= cx + 5; x++) {
                put(b, x, Y + 5 + k, cz - 5 + k, "dark_oak_stairs[facing=south]");
                put(b, x, Y + 5 + k, cz + 5 - k, "dark_oak_stairs[facing=north]");
            }
        for (int x = cx - 5; x <= cx + 5; x++) put(b, x, Y + 10, cz, Material.DARK_OAK_SLAB);
        // the chimney with smoke, the hearth, anvils and tools
        for (int y = 1; y <= 12; y++) put(b, cx - 3, Y + y, cz - 3, y <= 2 ? Material.BRICKS : Material.BRICKS);
        put(b, cx - 3, Y + 13, cz - 3, "campfire[lit=true,signal_fire=true]");
        put(b, cx - 3, Y + 1, cz - 2, "blast_furnace[facing=east,lit=true]");
        put(b, cx - 3, Y + 1, cz, Material.LAVA_CAULDRON);
        put(b, cx - 1, Y + 1, cz + 2, "anvil[facing=north]");
        put(b, cx - 3, Y + 1, cz + 2, Material.SMITHING_TABLE);
        put(b, cx - 3, Y + 1, cz + 3, Material.GRINDSTONE);
        put(b, cx - 2, Y + 1, cz - 3, "barrel[facing=up]");
        put(b, cx - 1, Y + 1, cz - 3, Material.CHISELED_BOOKSHELF);
        put(b, cx, Y + 4, cz, "lantern[hanging=true]");
        put(b, cx + 4, Y + 4, cz - 2, "red_wall_banner[facing=east]");
        put(b, cx + 4, Y + 4, cz + 2, "red_wall_banner[facing=east]");
        // a rack of shards (amethyst) in the window
        put(b, cx - 4, Y + 2, cz, Material.AIR);
        put(b, cx - 4, Y + 2, cz + 1, Material.AIR);
        put(b, cx - 3, Y + 2, cz + 1, "amethyst_cluster[facing=up]");
    }

    /** East: the hall of records - quartz columns, a roof, three podiums for today's best and the boards. */
    private void hall(Map<Long, BlockData> b) {
        int cx = 24, cz = 2;
        for (int x = cx - 4; x <= cx + 4; x++)
            for (int z = cz - 7; z <= cz + 7; z++) {
                put(b, x, Y, z, Math.abs(x - cx) == 4 || Math.abs(z - cz) == 7 ? Material.RED_NETHER_BRICKS : (x + z) % 2 == 0 ? Material.SMOOTH_QUARTZ : Material.POLISHED_BLACKSTONE);
                if ((Math.abs(x - cx) == 4) && Math.abs(z - cz) % 4 == 3) for (int y = 1; y <= 6; y++) put(b, x, Y + y, z, y == 6 ? Material.CHISELED_QUARTZ_BLOCK : Material.QUARTZ_PILLAR);
                put(b, x, Y + 7, z, Math.abs(x - cx) == 4 || Math.abs(z - cz) == 7 ? Material.GOLD_BLOCK : Material.QUARTZ_SLAB);
            }
        // the back wall with banners
        for (int z = cz - 6; z <= cz + 6; z++) for (int y = 1; y <= 6; y++) put(b, cx + 4, Y + y, z, y == 6 ? Material.GOLD_BLOCK : Material.RED_NETHER_BRICKS);
        for (int z = cz - 5; z <= cz + 5; z += 5) put(b, cx + 3, Y + 5, z, "red_wall_banner[facing=west]");
        // podiums: gold (#1, middle, higher), iron and copper
        int[][] pods = {{cx + 2, cz, 3, 0}, {cx + 2, cz - 4, 2, 1}, {cx + 2, cz + 4, 1, 2}};
        Material[] tops = {Material.GOLD_BLOCK, Material.IRON_BLOCK, Material.WAXED_COPPER_BLOCK};
        for (int[] p : pods) for (int y = 1; y <= p[2]; y++) put(b, p[0], Y + y, p[1], y == p[2] ? tops[p[3]] : Material.POLISHED_BLACKSTONE_BRICKS);
        put(b, cx - 2, Y + 1, cz - 6, "lectern[facing=east]");
        put(b, cx - 3, Y + 6, cz, "lantern[hanging=true]");
    }

    /** Market stalls by the arrival: striped awnings, barrels and crates, a campfire with benches. */
    private void stalls(Map<Long, BlockData> b, Random r) {
        int[][] st = {{-9, 20, 0}, {9, 20, 1}};
        for (int[] s : st) {
            String wool = s[2] == 0 ? "red_wool" : "white_wool";
            for (int x = s[0] - 2; x <= s[0] + 2; x++)
                for (int z = s[1] - 1; z <= s[1] + 1; z++) {
                    put(b, x, Y + 4, z, (x + s[0]) % 2 == 0 ? wool : (s[2] == 0 ? "white_wool" : "red_wool"));
                    if (Math.abs(x - s[0]) == 2 && Math.abs(z - s[1]) == 1) for (int y = 1; y <= 3; y++) put(b, x, Y + y, z, Material.SPRUCE_FENCE);
                }
            for (int x = s[0] - 1; x <= s[0] + 1; x++) put(b, x, Y + 1, s[1] - 1, x == s[0] ? "barrel[facing=up]" : "spruce_slab[type=top]");
            put(b, s[0] - 1, Y + 2, s[1] - 1, s[2] == 0 ? Material.POTTED_POPPY : Material.CAKE);
            put(b, s[0] + 1, Y + 2, s[1] - 1, "lantern[hanging=false]");
            put(b, s[0] + 1, Y + 1, s[1] + 1, Material.HAY_BLOCK);
            put(b, s[0] - 2, Y + 1, s[1] + 1, "barrel[facing=up]");
        }
        // a campfire with log seats between the stalls and the pond
        put(b, -15, Y + 1, 8, "campfire[lit=true]");
        put(b, -17, Y + 1, 8, "spruce_log[axis=z]");
        put(b, -13, Y + 1, 8, "spruce_log[axis=z]");
        put(b, -15, Y + 1, 10, "spruce_log[axis=x]");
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
        w.spawnParticle(Particle.DUST, new Location(w, TX + 0.5, Y + 3.5, TZ + TR_OUT + 0.5), 6, 1.6, 2, 0.2, 0, new Particle.DustOptions(Color.fromRGB(255, 50, 50), 1.2f));
        for (int i = 0; i < 3; i++) w.spawnParticle(Particle.FIREFLY, OX + r.nextInt(60) - 30 + 0.5, Y + 1.5 + r.nextDouble() * 2, OZ + r.nextInt(60) - 28 + 0.5, 1, 0.3, 0.3, 0.3, 0);
        w.spawnParticle(Particle.CRIMSON_SPORE, new Location(w, OX + 0.5, Y + 6, OZ + 0.5), 6, 26, 4, 26, 0);
        w.spawnParticle(Particle.SPLASH, new Location(w, OX + 0.5, Y + 2.2, OZ + 0.5), 4, 0.8, 0.1, 0.8, 0.05);
        // water dripping off the island's edge
        w.spawnParticle(Particle.FALLING_WATER, new Location(w, OX - 30.5, Y - 4, OZ + 18.5), 3, 1.5, 0.5, 1.5, 0);
        // motes rising round the tower
        w.spawnParticle(Particle.END_ROD, new Location(w, TX + 0.5, Y + 30 + r.nextInt(90), TZ + 0.5), 2, 15, 3, 15, 0.01);
    }
}
