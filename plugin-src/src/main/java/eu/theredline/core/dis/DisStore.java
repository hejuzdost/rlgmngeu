package eu.theredline.core.dis;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.data.BlockData;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.Plugin;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;

/**
 * What the team built in the editor: the lobby and the maps, each a snapshot of blocks in plugins/RedlineCore/disasters.
 * A built-in map with a snapshot uses the snapshot; removing it brings the built-in one back.
 */
final class DisStore {
    static final String LOBBY = "lobby";
    /** How far a map and the lobby reach. The map stays below the lobby and inside the area the game clears. */
    static final int MAP_R = 42, MAP_Y0 = DisMaps.Y - 10, MAP_Y1 = DisMaps.Y + 45, LOBBY_R = 45, LOBBY_Y0 = DisMaps.Y + 51, LOBBY_Y1 = DisMaps.Y + 95;

    private final Plugin plugin;
    private final File dir, indexFile;
    private final YamlConfiguration index;
    private final Map<String, Map<Long, BlockData>> cache = new HashMap<>();

    DisStore(Plugin plugin) {
        this.plugin = plugin;
        dir = new File(plugin.getDataFolder(), "disasters");
        dir.mkdirs();
        indexFile = new File(dir, "maps.yml");
        index = YamlConfiguration.loadConfiguration(indexFile);
    }

    private File file(String id) {
        // the stadium replaced the old lobby: a lobby saved for the old one is left alone
        if (id.equals(LOBBY)) return new File(dir, "lobby-v2.dat");
        // a built-in map that was replaced by a new one keeps its number: the snapshot of the old one is left alone
        if (id.matches("[0-9]{1,2}") && DisMaps.replaced(Integer.parseInt(id))) return new File(dir, id + "-v2.dat");
        return new File(dir, id + ".dat");
    }

    boolean has(String id) {
        return file(id).isFile();
    }

    private void saveIndex() {
        try {
            index.save(indexFile);
        } catch (IOException e) {
            plugin.getLogger().warning("Could not save disasters/maps.yml: " + e);
        }
    }

    // ---------------------------------------------------------------- what players ordered

    /** Paid for, so it survives a restart: "KIND|uuid|name", first to come first. */
    List<String> queue() {
        return index.getStringList("queue");
    }

    void queue(List<String> lines) {
        index.set("queue", lines);
        saveIndex();
    }

    // ---------------------------------------------------------------- the team's own maps

    /** Every map the team started, finished or not. */
    List<String> customIds() {
        var s = index.getConfigurationSection("maps");
        return s == null ? List.of() : new ArrayList<>(s.getKeys(false));
    }

    /** Those saved at least once: only these get played. */
    List<String> liveIds() {
        List<String> l = new ArrayList<>();
        for (String id : customIds()) if (has(id)) l.add(id);
        return l;
    }

    String name(String id) {
        return index.getString("maps." + id + ".name", id);
    }

    String create(String name, String by) {
        String id = "c" + Long.toString(System.currentTimeMillis(), 36);
        index.set("maps." + id + ".name", name);
        index.set("maps." + id + ".by", by);
        saveIndex();
        return id;
    }

    void delete(String id) {
        index.set("maps." + id, null);
        saveIndex();
        remove(id);
    }

    /** The snapshot goes, the built-in one (if any) is back. */
    void remove(String id) {
        cache.remove(id);
        file(id).delete();
        if (id.equals(LOBBY)) {
            index.set("spots2", null);
            saveIndex();
        }
    }

    // ---------------------------------------------------------------- places in the lobby

    void spot(String what, Location l) {
        index.set("spots2." + what, List.of(l.getX(), l.getY(), l.getZ(), (double) l.getYaw()));
        saveIndex();
    }

    /** x, y, z, yaw; null when not set. */
    double[] spot(String what) {
        List<Double> v = index.getDoubleList("spots2." + what);
        return v.size() == 4 ? new double[]{v.get(0), v.get(1), v.get(2), v.get(3)} : null;
    }

    // ---------------------------------------------------------------- the blocks

    /** Takes what stands in the world and keeps it. */
    int capture(World w, String id) throws IOException {
        boolean lobby = id.equals(LOBBY);
        int r = lobby ? LOBBY_R : MAP_R, y0 = lobby ? LOBBY_Y0 : MAP_Y0, y1 = lobby ? LOBBY_Y1 : MAP_Y1;
        Map<String, Integer> palette = new LinkedHashMap<>();
        Map<Long, BlockData> plan = new HashMap<>();
        List<int[]> blocks = new ArrayList<>();
        for (int x = -r; x <= r; x++) for (int z = -r; z <= r; z++) for (int y = y0; y <= y1; y++) {
            var b = w.getBlockAt(x, y, z);
            if (b.getType() == Material.AIR || b.getType() == Material.CAVE_AIR || b.getType() == Material.VOID_AIR) continue;
            BlockData d = b.getBlockData();
            int p = palette.computeIfAbsent(d.getAsString(), k -> palette.size());
            blocks.add(new int[]{x, y, z, p});
            plan.put(DisMaps.pack(x, y, z), d);
        }
        File tmp = new File(dir, id + ".tmp");
        try (DataOutputStream o = new DataOutputStream(new BufferedOutputStream(new GZIPOutputStream(new FileOutputStream(tmp))))) {
            o.writeInt(1);
            o.writeInt(palette.size());
            for (String s : palette.keySet()) o.writeUTF(s);
            o.writeInt(blocks.size());
            for (int[] b : blocks) {
                o.writeShort(b[0]);
                o.writeShort(b[1]);
                o.writeShort(b[2]);
                o.writeInt(b[3]);
            }
        }
        File f = file(id);
        f.delete();
        if (!tmp.renameTo(f)) throw new IOException("could not write " + f);
        cache.put(id, plan);
        return blocks.size();
    }

    /** The blocks of a snapshot; empty when it can't be read. */
    Map<Long, BlockData> plan(String id) {
        Map<Long, BlockData> known = cache.get(id);
        if (known != null) return known;
        Map<Long, BlockData> plan = new HashMap<>();
        try (DataInputStream i = new DataInputStream(new BufferedInputStream(new GZIPInputStream(new FileInputStream(file(id)))))) {
            i.readInt();
            BlockData[] palette = new BlockData[i.readInt()];
            for (int k = 0; k < palette.length; k++) {
                String s = i.readUTF();
                try {
                    palette[k] = Bukkit.createBlockData(s);
                } catch (IllegalArgumentException bad) {
                    plugin.getLogger().warning("Disasters: unknown block " + s + " in " + id);
                }
            }
            int n = i.readInt();
            for (int k = 0; k < n; k++) {
                int x = i.readShort(), y = i.readShort(), z = i.readShort(), p = i.readInt();
                if (palette[p] != null) plan.put(DisMaps.pack(x, y, z), palette[p]);
            }
        } catch (IOException e) {
            plugin.getLogger().warning("Disasters: could not read " + id + ": " + e);
        }
        cache.put(id, plan);
        return plan;
    }

    static void paste(World w, Map<Long, BlockData> plan) {
        for (var e : plan.entrySet()) {
            long k = e.getKey();
            w.getBlockAt(DisMaps.x(k), DisMaps.y(k), DisMaps.z(k)).setBlockData(e.getValue(), false);
        }
    }
}
