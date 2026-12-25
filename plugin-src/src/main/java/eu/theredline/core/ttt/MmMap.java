package eu.theredline.core.ttt;

import eu.theredline.core.RedlineCore;
import eu.theredline.core.Schematic;
import org.bukkit.Bukkit;
import org.bukkit.GameRules;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.WorldCreator;
import org.bukkit.block.Block;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;

/**
 * A Murder Mystery map: a world made from a template in the jar (region files copied in before the world
 * loads, or a schematic pasted into a void world), plus every spot a player can stand on - found once by
 * walking the map from a known start and cached in plugins/RedlineCore/cache.
 */
public final class MmMap {
    /** One map. {@code (sx, sy, sz)} is a walkable spot in the middle of the playable area. */
    public record Def(String key, String name, Material icon, boolean schematic, int sx, int sy, int sz) {}

    public static final List<Def> ALL = List.of(
            new Def("cloudtown", "Cloudtown", Material.WHITE_WOOL, false, -21, 96, 19),
            new Def("excavation", "Excavation", Material.BRUSH, false, 62, 29, 19),
            new Def("sakura", "Sakura", Material.CHERRY_SAPLING, false, 18, 36, 17),
            new Def("dino", "Dino Park", Material.BONE_BLOCK, true, -4, 71, 3));

    /** Bump to recopy the templates (and walk the maps again). */
    private static final int VERSION = 1;
    /** Bump to walk the maps again (the spot rules changed). */
    private static final int SPOTS_VERSION = 3;
    /** How far down the walk may step at once: there is no fall damage, and Excavation is left only over 4+ block ledges. */
    private static final int DROP = 8;
    private static final int[][] DIRS = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};

    public final Def def;
    public final World world;
    /** Standable spots packed as x, y, z. */
    private int[] spots = new int[0];
    /** Spots good to start or find gold on: open floor all round, not far above the map's main level. */
    private int[] good = new int[0];
    /** Set by hand in the map editor (MapEdits): when there are any, they are used instead. */
    private List<int[]> handSpawns = List.of(), handGold = List.of();
    private int voidY = -64;

    private MmMap(Def def, World world) {
        this.def = def;
        this.world = world;
    }

    public static MmMap load(RedlineCore plugin, Def d, int id) {
        String name = "ttt_" + d.key() + (id > 1 ? "_" + id : "");
        eu.theredline.core.MapEdits.restore(name);
        File dir = new File(levelFolder(), "dimensions/minecraft/" + name);
        File marker = new File(dir, "redline-map.txt");
        String stamp = d.key() + " v" + VERSION;
        boolean fresh = !stamp.equals(read(marker));
        if (fresh && !d.schematic()) copyRegions(plugin, d, dir);

        World w = new WorldCreator(name).generator(new VoidGenerator()).generateStructures(false).createWorld();
        w.setGameRule(GameRules.ADVANCE_TIME, false);
        w.setGameRule(GameRules.ADVANCE_WEATHER, false);
        w.setGameRule(GameRules.SPAWN_MOBS, false);
        w.setGameRule(GameRules.SPAWN_MONSTERS, false);
        w.setGameRule(GameRules.SPAWN_PATROLS, false);
        w.setGameRule(GameRules.SPAWN_PHANTOMS, false);
        w.setGameRule(GameRules.SPAWN_WANDERING_TRADERS, false);
        w.setGameRule(GameRules.FALL_DAMAGE, false);
        w.setGameRule(GameRules.FIRE_DAMAGE, false);
        w.setGameRule(GameRules.DROWNING_DAMAGE, false);
        w.setGameRule(GameRules.MOB_GRIEFING, false);
        w.setGameRule(GameRules.PROJECTILES_CAN_BREAK_BLOCKS, false);
        w.setGameRule(GameRules.RANDOM_TICK_SPEED, 0);
        w.setGameRule(GameRules.FIRE_SPREAD_RADIUS_AROUND_PLAYER, 0);
        w.setGameRule(GameRules.KEEP_INVENTORY, true);
        w.setGameRule(GameRules.IMMEDIATE_RESPAWN, true);
        w.setGameRule(GameRules.SHOW_DEATH_MESSAGES, false);
        w.setGameRule(GameRules.SHOW_ADVANCEMENT_MESSAGES, false);
        w.setTime(6000);
        w.setStorm(false);
        w.setSpawnLocation(d.sx(), d.sy(), d.sz());

        MmMap m = new MmMap(d, w);
        m.handSpawns = plugin.mapEdits().mmSpots(name, "spawns");
        m.handGold = plugin.mapEdits().mmSpots(name, "gold");
        Runnable ready = () -> {
            m.findSpots(plugin);
            write(marker, stamp);
        };
        if (fresh && d.schematic()) pasteSchematic(plugin, d, w, ready);
        else ready.run();
        return m;
    }

    // ---------------------------------------------------------------- templates

    private static void copyRegions(RedlineCore plugin, Def d, File dir) {
        File region = new File(dir, "region");
        for (String sub : new String[]{"region", "entities", "poi"}) deleteDir(new File(dir, sub));
        region.mkdirs();
        for (int rx = -1; rx <= 0; rx++)
            for (int rz = -1; rz <= 0; rz++) {
                String file = "r." + rx + "." + rz + ".mca";
                try (InputStream in = plugin.getResource("maps/ttt/" + d.key() + "/" + file)) {
                    if (in != null) Files.copy(in, new File(region, file).toPath(), StandardCopyOption.REPLACE_EXISTING);
                } catch (IOException e) {
                    plugin.getLogger().warning("Could not copy the Murder Mystery map " + d.name() + ": " + e);
                }
            }
    }

    private static void pasteSchematic(RedlineCore plugin, Def d, World w, Runnable done) {
        File f = plugin.cache("ttt_" + d.key() + ".schematic");
        try (InputStream in = plugin.getResource("maps/ttt/" + d.key() + ".schematic")) {
            if (in == null) throw new IOException("missing in the jar");
            Files.copy(in, f.toPath(), StandardCopyOption.REPLACE_EXISTING);
            Schematic sc = Schematic.load(f);
            sc.paste(plugin, w, -sc.width / 2, 0, -sc.length / 2, false, done);
        } catch (Exception e) {
            plugin.getLogger().warning("Could not paste the Murder Mystery map " + d.name() + ": " + e);
            done.run();
        }
    }

    /** The main level's folder (level-name in server.properties), where every world keeps its dimension. */
    private static File levelFolder() {
        java.util.Properties p = new java.util.Properties();
        try (InputStream in = new FileInputStream("server.properties")) {
            p.load(in);
        } catch (IOException ignored) {
        }
        return new File(Bukkit.getWorldContainer(), p.getProperty("level-name", "world"));
    }

    private static void deleteDir(File f) {
        File[] kids = f.listFiles();
        if (kids != null) for (File k : kids) deleteDir(k);
        f.delete();
    }

    private static String read(File f) {
        try {
            return f.exists() ? Files.readString(f.toPath()).trim() : null;
        } catch (IOException e) {
            return null;
        }
    }

    private static void write(File f, String s) {
        try {
            f.getParentFile().mkdirs();
            Files.writeString(f.toPath(), s);
        } catch (IOException ignored) {
        }
    }

    // ---------------------------------------------------------------- spots

    /** Loads the cached spots, or walks the map from its start (every instance of a map is the same). */
    private void findSpots(RedlineCore plugin) {
        File cache = plugin.cache("ttt_" + def.key() + "_v" + VERSION + "." + SPOTS_VERSION + ".spots");
        if (cache.exists()) {
            try (DataInputStream in = new DataInputStream(new FileInputStream(cache))) {
                int[] s = new int[in.readInt()];
                for (int i = 0; i < s.length; i++) s[i] = in.readInt();
                setSpots(s);
                return;
            } catch (IOException ignored) {
            }
        }
        long t = System.currentTimeMillis();
        int[] s = walk();
        setSpots(s);
        if (s.length > 0) {
            try (DataOutputStream out = new DataOutputStream(new FileOutputStream(cache))) {
                out.writeInt(s.length);
                for (int v : s) out.writeInt(v);
            } catch (IOException ignored) {
            }
        }
        plugin.getLogger().info("Murder Mystery map " + def.name() + ": " + s.length / 3 + " spots in " + (System.currentTimeMillis() - t) + " ms");
    }

    private void setSpots(int[] s) {
        spots = s;
        // the good ones: the eight around are standable at the same height too (no ledges, sills or rims), and not up
        // on the roofs (more than 8 above where the map's middle is); too few of them and every spot counts
        Set<Long> all = new HashSet<>();
        for (int i = 0; i < s.length; i += 3) all.add(pack(s[i], s[i + 1], s[i + 2]));
        List<Integer> ok = new ArrayList<>();
        for (int i = 0; i < s.length; i += 3) {
            if (s[i + 1] > def.sy() + 8) continue;
            boolean open = true;
            for (int dx = -1; dx <= 1 && open; dx++) for (int dz = -1; dz <= 1; dz++)
                if (!all.contains(pack(s[i] + dx, s[i + 1], s[i + 2] + dz))) {
                    open = false;
                    break;
                }
            if (open) ok.add(i);
        }
        if (ok.size() >= 60) {
            good = new int[ok.size() * 3];
            for (int k = 0; k < ok.size(); k++) System.arraycopy(s, ok.get(k), good, k * 3, 3);
        } else good = s;
        int min = Integer.MAX_VALUE;
        for (int i = 1; i < s.length; i += 3) min = Math.min(min, s[i]);
        voidY = s.length == 0 ? def.sy() - 20 : min - 8;
    }

    /** Flood fill over standable blocks: walk sideways, step up one block or drop down a ledge (DROP). */
    private int[] walk() {
        int[] start = null;
        search:
        for (int r = 0; r < 8; r++)
            for (int dy = -4; dy <= 4; dy++)
                for (int dx = -r; dx <= r; dx++)
                    for (int dz = -r; dz <= r; dz++)
                        if (stand(def.sx() + dx, def.sy() + dy, def.sz() + dz)) {
                            start = new int[]{def.sx() + dx, def.sy() + dy, def.sz() + dz};
                            break search;
                        }
        if (start == null) return new int[0];
        Set<Long> seen = new HashSet<>();
        ArrayDeque<int[]> queue = new ArrayDeque<>();
        List<int[]> found = new ArrayList<>();
        queue.add(start);
        seen.add(pack(start[0], start[1], start[2]));
        while (!queue.isEmpty() && found.size() < 120_000) {
            int[] c = queue.poll();
            found.add(c);
            for (int[] d : DIRS)
                for (int dy = 1; dy >= -DROP; dy--) {
                    int nx = c[0] + d[0], ny = c[1] + dy, nz = c[2] + d[1];
                    if (dy == 1 && !clear(world.getBlockAt(c[0], c[1] + 2, c[2]))) continue;
                    if (!stand(nx, ny, nz)) continue;
                    if (seen.add(pack(nx, ny, nz))) queue.add(new int[]{nx, ny, nz});
                    break;
                }
        }
        int[] out = new int[found.size() * 3];
        for (int i = 0; i < found.size(); i++) System.arraycopy(found.get(i), 0, out, i * 3, 3);
        return out;
    }

    private static long pack(int x, int y, int z) {
        return ((long) (x + 30_000) << 38) | ((long) (y + 512) << 26) | (z + 30_000);
    }

    private static boolean clear(Block b) {
        Material m = b.getType();
        return b.isPassable() && !b.isLiquid() && m != Material.COBWEB && m != Material.POWDER_SNOW && m != Material.FIRE && m != Material.LAVA;
    }

    /** Carpet, a bottom slab, snow layers...: you stand on top of it, inside its own block. */
    private static boolean low(Block b) {
        if (b.isLiquid() || b.isPassable()) return false;
        var box = b.getBoundingBox();
        return box.getHeight() > 0 && box.getMaxY() - b.getY() <= 0.5625;
    }

    private boolean stand(int x, int y, int z) {
        Block feet = world.getBlockAt(x, y, z);
        if (low(feet)) return clear(feet.getRelative(0, 1, 0)) && clear(feet.getRelative(0, 2, 0));
        if (!clear(feet) || !clear(feet.getRelative(0, 1, 0))) return false;
        Material b = feet.getRelative(0, -1, 0).getType();
        String n = b.name();
        return b.isSolid() && b != Material.BARRIER && !n.endsWith("LEAVES") && !n.endsWith("FENCE") && !n.endsWith("_WALL") && !n.endsWith("FENCE_GATE");
    }

    // ---------------------------------------------------------------- use

    /** Below this a player has fallen off the map. */
    public int voidY() {
        return voidY;
    }

    /** A random good spot on the map (open floor, not on the roofs). */
    public Location randomSpot(Random r) {
        int[] from = good.length > 0 ? good : spots;
        if (from.length == 0) return new Location(world, def.sx() + 0.5, def.sy(), def.sz() + 0.5);
        int i = r.nextInt(from.length / 3) * 3;
        return at(from[i], from[i + 1], from[i + 2], r);
    }

    private Location at(int x, int y, int z, Random r) {
        Block feet = world.getBlockAt(x, y, z);
        // on a carpet or slab the feet go on top of it
        double fy = y + (low(feet) ? feet.getBoundingBox().getMaxY() - feet.getY() : 0);
        return new Location(world, x + 0.5, fy, z + 0.5, r.nextFloat() * 360f, 0f);
    }

    /**
     * Where a gold ingot appears: one of the spots set in the editor, else a good spot - some way off the given
     * player (not at their feet, not out of reach), and not where gold already lies.
     */
    public Location goldSpot(Random r, Location near, List<Location> taken) {
        Location best = null;
        double bestOff = Double.MAX_VALUE;
        for (int k = 0; k < 60 && bestOff > 0; k++) {
            Location c;
            if (handGold.isEmpty()) c = randomSpot(r);
            else {
                int[] g = handGold.get(r.nextInt(handGold.size()));
                c = at(g[0], g[1], g[2], r);
            }
            double d = c.distance(near), off = d < 8 ? 8 - d : Math.max(0, d - 32);
            for (Location t : taken) if (t.distanceSquared(c) < 9) off += 1000;
            if (off < bestOff) {
                bestOff = off;
                best = c;
            }
        }
        return best;
    }

    /** For the map editor: n spawns spread over the map the way the game picks them when none are set by hand. */
    public List<int[]> autoSpawns(int n, Random r) {
        List<int[]> out = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            int[] best = null;
            double bestD = -1;
            for (int k = 0; k < 40; k++) {
                Location c = randomSpot(r);
                int[] b = {c.getBlockX(), c.getBlockY(), c.getBlockZ()};
                double d = Double.MAX_VALUE;
                for (int[] o : out) d = Math.min(d, Math.pow(o[0] - b[0], 2) + Math.pow(o[1] - b[1], 2) + Math.pow(o[2] - b[2], 2));
                if (d > bestD) {
                    bestD = d;
                    best = b;
                }
            }
            out.add(best);
        }
        return out;
    }

    /** n spots spread out as far as possible from each other (the editor's spawns first, shuffled, if it has any). */
    public List<Location> spawnPoints(int n, Random r) {
        List<Location> out = new ArrayList<>();
        if (!handSpawns.isEmpty()) {
            List<int[]> l = new ArrayList<>(handSpawns);
            java.util.Collections.shuffle(l, r);
            for (int i = 0; i < n; i++) {
                int[] s = l.get(i % l.size());
                out.add(at(s[0], s[1], s[2], r));
            }
            return out;
        }
        for (int i = 0; i < n; i++) {
            Location best = null;
            double bestD = -1;
            for (int k = 0; k < 25; k++) {
                Location c = randomSpot(r);
                double d = Double.MAX_VALUE;
                for (Location o : out) d = Math.min(d, o.distanceSquared(c));
                if (d > bestD) {
                    bestD = d;
                    best = c;
                }
            }
            out.add(best);
        }
        return out;
    }
}
