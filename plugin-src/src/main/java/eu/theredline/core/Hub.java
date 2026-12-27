package eu.theredline.core;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.block.data.BlockData;
import org.bukkit.persistence.PersistentDataType;

import java.util.ArrayList;
import java.util.List;

/**
 * The lobby: Redline Plaza, a floating island drawn by {@link HubPlaza} and laid once into the lobby world, far from
 * the old hub (which still stands at x 1000) and from the floating islands before it. This class knows where on it
 * everything belongs; switch with lobby.layout: hub | islands.
 *
 * <pre>
 *  local coordinates (world x = HX + x, z = HZ + z), x = 0 is the axis of the plaza:
 *  the spawn dais (0, 14) looking north at the five stages of the Redline Originals under the gate with the big
 *  REDLINE GAMING, the arcade of minigames in the west, the arcade of worlds and building in the east (its last
 *  arch leads to the lake), behind the spawn the Mystery Crate, shops (west), community (east) and the Hall of Fame.
 * </pre>
 */
public final class Hub {
    private Hub() {}

    public static final int HX = 0, HZ = -5000;
    /** Bump when HubPlaza draws something else: the plaza is laid again on the next start. */
    public static final int VERSION = 3;
    private static final String KEY = "plaza_version";
    private static final int F = HubPlaza.F;
    /** The part kept loaded (NPCs and displays are not saved, so their chunks must not unload). */
    private static final int[] KEEP = {HX - 48, HZ - 48, HX + 63, HZ + 79};

    public static boolean on() {
        RedlineCore p = RedlineCore.get();
        return p == null || !"islands".equalsIgnoreCase(p.getConfig().getString("lobby.layout", "hub"));
    }

    /** Config section of the NPC positions moved with /redline npc: every layout has its own. */
    public static String npcSpots() {
        return on() ? "lobby.plaza-npc-spots" : "lobby.npc-spots";
    }

    /** The middle of a block of the plaza. */
    private static double[] at(int x, int z, float yaw, double y) {
        return new double[]{HX + x + 0.5, HZ + z + 0.5, yaw, y};
    }

    public static Location loc(World w, double x, double y, double z, float yaw) {
        return new Location(w, HX + x, y, HZ + z, yaw, 0f);
    }

    /** Moves every lobby position onto the plaza. Called once on enable, before the lobby starts. */
    public static void applyLayout() {
        var s = LobbyBuilder.SPOTS;
        s.clear();
        // the Redline Originals, each on its own stage, looking south at the spawn
        String[] stage = {"dis", "tycoon", "bubble", "tower", "spy"};
        for (int i = 0; i < stage.length; i++) s.put(stage[i], at(HubPlaza.STAGE[i][0], HubPlaza.STAGE[i][1], 0, F + 4));
        // the arcades, north to south: minigames in the west, worlds and building in the east
        String[] west = {"bw", "pvp", "pillars", "pg", "parkour"}, east = {"survival", "skyblock", "bb", "spb"};
        for (int i = 0; i < west.length; i++) s.put(west[i], at(-HubPlaza.BAY_X, HubPlaza.BAY[i], -90, F + 3));
        for (int i = 0; i < east.length; i++) s.put(east[i], at(HubPlaza.BAY_X, HubPlaza.BAY[i], 90, F + 3));
        // the stalls of the south court: the shops in the west, the community in the east
        String[] shop = {"vip", "dshop", "wardrobe", "vote"}, folk = {"quests", "levels", "party", "discord"};
        for (int i = 0; i < 4; i++) {
            s.put(shop[i], at(-HubPlaza.STALL_X - 1, HubPlaza.STALL[i], -90, F + 2));
            s.put(folk[i], at(HubPlaza.STALL_X + 1, HubPlaza.STALL[i], 90, F + 2));
        }
        // the tour guide in front of the board on the right, looking at the spawn; the fisherman on the pier
        s.put("tutorial", at(HubPlaza.BOARD_X, HubPlaza.BOARD_Z + 1, 0, F + 2));
        s.put("fisher", new double[]{HX + HubPlaza.FISHER[0], HZ + HubPlaza.FISHER[2], 180, HubPlaza.FISHER[1]});
        LobbyBuilder.PADS.clear();
        LobbyBuilder.CASINO_DOOR[0] = Integer.MIN_VALUE;
        LobbyBuilder.CRATE[0] = HX;
        LobbyBuilder.CRATE[1] = HZ + HubPlaza.CRATE_Z;
        LobbyBuilder.POND[0] = HX + HubPlaza.LAKE_X;
        LobbyBuilder.POND[1] = HZ + HubPlaza.LAKE_Z;
    }

    /** Is this a block of the plaza (and not of the game lobby or the old hub in the same world)? */
    public static boolean inside(Location l) {
        return on() && Math.abs(l.getX() - HX) < 120 && Math.abs(l.getZ() - HZ) < 120;
    }

    /** Is this one of the stages of the Redline Originals (bigger characters with bigger names)? */
    public static boolean stage(double x, double z) {
        if (!on()) return false;
        for (int[] s : HubPlaza.STAGE) if (Math.hypot(x - HX - s[0] - 0.5, z - HZ - s[1] - 0.5) < 3) return true;
        return false;
    }

    public static Location spawn(World w) {
        return loc(w, 0.5, F + 2, HubPlaza.SPAWN_Z + 0.5, 180f);
    }

    public static Location crateSpot(World w) {
        return loc(w, 0.5, F + 1, HubPlaza.CRATE_Z - 8.5, 0f);
    }

    /** Height of the paving round the lake. */
    public static final int LAKE_Y = F;

    public static Location pondSpot(World w) {
        Location l = loc(w, HubPlaza.PIER[0], HubPlaza.PIER[1], HubPlaza.PIER[2], -60f);
        l.setPitch(15f);
        return l;
    }

    // ---------------------------------------------------------------- building

    private static void keepLoaded(RedlineCore plugin, World w) {
        for (int cx = KEEP[0] >> 4; cx <= KEEP[2] >> 4; cx++) for (int cz = KEEP[1] >> 4; cz <= KEEP[3] >> 4; cz++) w.addPluginChunkTicket(cx, cz, plugin);
    }

    public static boolean ready(RedlineCore plugin, World w) {
        Integer v = w.getPersistentDataContainer().get(new NamespacedKey(plugin, KEY), PersistentDataType.INTEGER);
        return v != null && v == VERSION;
    }

    /** Lays the plaza if this world doesn't have the current one; {@code done} runs after that (not when it already stood). */
    public static void ensure(RedlineCore plugin, World w, Runnable done) {
        keepLoaded(plugin, w);
        if (ready(plugin, w)) return;
        plugin.getLogger().info("Building the lobby (first start, takes a moment)...");
        long started = System.currentTimeMillis();
        // drawing knows nothing of the server, so it doesn't hold it up
        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
            PkCanvas c = HubPlaza.draw();
            Bukkit.getScheduler().runTask(plugin, () -> lay(plugin, w, c, started, done));
        });
    }

    private static void lay(RedlineCore plugin, World w, PkCanvas c, long started, Runnable done) {
        NamespacedKey key = new NamespacedKey(plugin, KEY);
        // over an older plaza the empty space has to be emptied too
        boolean wipe = w.getPersistentDataContainer().has(key, PersistentDataType.INTEGER);
        BlockData air = Bukkit.createBlockData("minecraft:air");
        BlockData[] pal = new BlockData[c.palette.size()];
        for (int i = 1; i < pal.length; i++) {
            try {
                pal[i] = Bukkit.createBlockData("minecraft:" + c.palette.get(i));
            } catch (IllegalArgumentException ex) {
                plugin.getLogger().warning("Lobby: unknown block " + c.palette.get(i));
            }
        }
        List<int[]> chunks = new ArrayList<>();
        for (int cx = (HX + c.x0) >> 4; cx <= (HX + c.x0 + c.sx - 1) >> 4; cx++) for (int cz = (HZ + c.z0) >> 4; cz <= (HZ + c.z0 + c.sz - 1) >> 4; cz++) chunks.add(new int[]{cx, cz});
        // the ground under the spawn first
        int sx = HX >> 4, sz = (HZ + HubPlaza.SPAWN_Z) >> 4;
        chunks.sort(java.util.Comparator.comparingInt(q -> (q[0] - sx) * (q[0] - sx) + (q[1] - sz) * (q[1] - sz)));
        int[] at = {0, 0}; // the chunk and the column in it that come next
        Bukkit.getScheduler().runTaskTimer(plugin, task -> {
            long t0 = System.nanoTime();
            // column by column, so that no tick takes much longer than its share (a whole chunk took 200 ms)
            while (at[0] < chunks.size() && System.nanoTime() - t0 < 30_000_000L) {
                int[] q = chunks.get(at[0]);
                int x = (q[0] << 4) + (at[1] >> 4) - HX, z = (q[1] << 4) + (at[1] & 15) - HZ;
                if (++at[1] == 256) {
                    at[0]++;
                    at[1] = 0;
                }
                if (x < c.x0 || x >= c.x0 + c.sx || z < c.z0 || z >= c.z0 + c.sz) continue;
                for (int y = c.y0; y < c.y0 + c.sy; y++) {
                    BlockData b = pal[c.id(x, y, z)];
                    if (b == null && !wipe) continue;
                    // what already stands there stays: over an older plaza most cells are the same air or rock
                    org.bukkit.block.Block cell = w.getBlockAt(HX + x, y, HZ + z);
                    if (b == null ? !cell.getType().isAir() : !wipe || !b.equals(cell.getBlockData())) cell.setBlockData(b == null ? air : b, false);
                }
            }
            if (at[0] < chunks.size()) return;
            task.cancel();
            c.free();
            w.getPersistentDataContainer().set(key, PersistentDataType.INTEGER, VERSION);
            w.save();
            plugin.getLogger().info("Built the lobby (" + chunks.size() + " chunks) in " + (System.currentTimeMillis() - started) / 1000 + " s");
            done.run();
        }, 1L, 1L);
    }
}
