package eu.theredline.core;

import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;
import org.bukkit.plugin.Plugin;

import java.io.BufferedInputStream;
import java.io.DataInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.GZIPInputStream;

/**
 * Reads a Sponge schematic (.schem, version 2 or 3, as WorldEdit saves them) and pastes it, a slice
 * at a time so the server keeps ticking. Sign texts are copied too; other block entities (chests,
 * furnaces, beds) are placed as plain blocks.
 */
public final class Schematic {
    public final int width, height, length;
    /** WorldEdit's offset: where the schematic's corner sits relative to the player who copied it. */
    public final int[] offset;
    private final BlockData[] palette;
    private final int[] blocks;
    /** Index (x + z * width + y * width * length) -> sign text lines (front side). */
    public final Map<Integer, List<String>> signs = new HashMap<>();

    private Schematic(int w, int h, int l, int[] offset, BlockData[] palette, int[] blocks) {
        this.width = w;
        this.height = h;
        this.length = l;
        this.offset = offset;
        this.palette = palette;
        this.blocks = blocks;
    }

    /** How many blocks are not air (to check a load). */
    public int solid() {
        int n = 0;
        for (int b : blocks) if (!palette[b].getMaterial().isAir()) n++;
        return n;
    }

    public int paletteSize() {
        return palette.length;
    }

    public BlockData at(int x, int y, int z) {
        return palette[blocks[x + z * width + y * width * length]];
    }

    /**
     * Only the size (width, height, length), without turning the blocks into today's ones: an old ".schematic"
     * would otherwise start Paper's legacy block support, which costs the start some 20 seconds.
     */
    @SuppressWarnings("unchecked")
    public static int[] size(File file) throws IOException {
        Map<String, Object> root;
        try (DataInputStream in = new DataInputStream(new BufferedInputStream(new GZIPInputStream(new FileInputStream(file)), 1 << 16))) {
            int type = in.readByte();
            in.readUTF();
            root = (Map<String, Object>) read(in, type);
        }
        if (root.size() == 1 && root.containsKey("Schematic")) root = (Map<String, Object>) root.get("Schematic");
        return new int[]{((Number) root.get("Width")).intValue() & 0xFFFF, ((Number) root.get("Height")).intValue() & 0xFFFF,
                ((Number) root.get("Length")).intValue() & 0xFFFF};
    }

    @SuppressWarnings("unchecked")
    public static Schematic load(File file) throws IOException {
        Map<String, Object> root;
        try (DataInputStream in = new DataInputStream(new BufferedInputStream(new GZIPInputStream(new FileInputStream(file)), 1 << 16))) {
            int type = in.readByte();
            in.readUTF();
            root = (Map<String, Object>) read(in, type);
        }
        if (root.size() == 1 && root.containsKey("Schematic")) root = (Map<String, Object>) root.get("Schematic");
        int w = ((Number) root.get("Width")).intValue() & 0xFFFF, h = ((Number) root.get("Height")).intValue() & 0xFFFF,
                l = ((Number) root.get("Length")).intValue() & 0xFFFF;
        int[] offset = root.get("Offset") instanceof int[] o ? o : new int[3];
        if ("Alpha".equals(root.get("Materials"))) {
            // converted once and kept next to it: the conversion needs Paper's slow legacy block support
            long crc = crc(file);
            File cache = new File(file.getPath() + ".converted");
            Schematic done = cached(cache, crc);
            if (done != null) return done;
            Schematic sc = legacy(root, w, h, l);
            store(sc, cache, crc);
            return sc;
        }
        Map<String, Object> holder = root.containsKey("Blocks") ? (Map<String, Object>) root.get("Blocks") : root;
        Map<String, Object> pal = (Map<String, Object>) holder.getOrDefault("Palette", root.get("Palette"));
        byte[] data = (byte[]) holder.getOrDefault("Data", root.get("BlockData"));
        BlockData[] palette = new BlockData[pal.size()];
        BlockData air = Bukkit.createBlockData("minecraft:air");
        for (var e : pal.entrySet()) {
            BlockData bd;
            try {
                bd = Bukkit.createBlockData(renamed(e.getKey()));
            } catch (IllegalArgumentException ex) {
                // a block or state this version doesn't know: try without its states, else leave air
                int br = e.getKey().indexOf('[');
                try {
                    bd = br > 0 ? Bukkit.createBlockData(e.getKey().substring(0, br)) : air;
                } catch (IllegalArgumentException ex2) {
                    bd = air;
                }
            }
            palette[((Number) e.getValue()).intValue()] = bd;
        }
        int[] blocks = new int[w * h * l];
        int i = 0, n = 0;
        while (i < data.length && n < blocks.length) {
            int v = 0, s = 0;
            while (true) {
                int b = data[i++];
                v |= (b & 127) << s;
                if ((b & 128) == 0) break;
                s += 7;
            }
            blocks[n++] = v;
        }
        Schematic sc = new Schematic(w, h, l, offset, palette, blocks);
        Object be = holder.getOrDefault("BlockEntities", root.get("BlockEntities"));
        if (be instanceof List<?> list) for (Object o : list) {
            Map<String, Object> m = (Map<String, Object>) o;
            String id = String.valueOf(m.get("Id"));
            if (!id.endsWith("sign")) continue;
            int[] pos = (int[]) m.get("Pos");
            Map<String, Object> d = m.get("Data") instanceof Map<?, ?> dm ? (Map<String, Object>) dm : m;
            List<String> lines = new ArrayList<>();
            if (d.get("front_text") instanceof Map<?, ?> ft && ft.get("messages") instanceof List<?> msgs) for (Object msg : msgs) lines.add(plain(String.valueOf(msg)));
            else for (int k = 1; k <= 4; k++) if (d.get("Text" + k) != null) lines.add(plain(String.valueOf(d.get("Text" + k))));
            sc.signs.put(pos[0] + pos[2] * w + pos[1] * w * l, lines);
        }
        return sc;
    }

    /** Converts an old ".schematic" now if it hasn't been yet, so that loading it later is quick. */
    public static void prepare(File file) throws IOException {
        if (cached(new File(file.getPath() + ".converted"), crc(file)) == null) load(file);
    }

    private static long crc(File file) throws IOException {
        java.util.zip.CRC32 c = new java.util.zip.CRC32();
        try (InputStream in = new BufferedInputStream(new FileInputStream(file), 1 << 16)) {
            byte[] buf = new byte[1 << 16];
            for (int n; (n = in.read(buf)) > 0; ) c.update(buf, 0, n);
        }
        return c.getValue() ^ file.length() << 32;
    }

    private static Schematic cached(File cache, long crc) {
        if (!cache.isFile()) return null;
        try (DataInputStream in = new DataInputStream(new BufferedInputStream(new GZIPInputStream(new FileInputStream(cache)), 1 << 16))) {
            if (in.readInt() != 1 || in.readLong() != crc) return null;
            int w = in.readInt(), h = in.readInt(), l = in.readInt();
            int[] offset = {in.readInt(), in.readInt(), in.readInt()};
            BlockData[] palette = new BlockData[in.readInt()];
            for (int i = 0; i < palette.length; i++) palette[i] = Bukkit.createBlockData(in.readUTF());
            int[] blocks = new int[w * h * l];
            for (int i = 0; i < blocks.length; i++) blocks[i] = in.readUnsignedShort();
            return new Schematic(w, h, l, offset, palette, blocks);
        } catch (IOException | RuntimeException e) {
            return null;
        }
    }

    private static void store(Schematic sc, File cache, long crc) {
        if (sc.palette.length > 65535) return;
        try (java.io.DataOutputStream out = new java.io.DataOutputStream(new java.io.BufferedOutputStream(new java.util.zip.GZIPOutputStream(new java.io.FileOutputStream(cache)), 1 << 16))) {
            out.writeInt(1);
            out.writeLong(crc);
            out.writeInt(sc.width);
            out.writeInt(sc.height);
            out.writeInt(sc.length);
            for (int o : sc.offset) out.writeInt(o);
            out.writeInt(sc.palette.length);
            for (BlockData b : sc.palette) out.writeUTF(b.getAsString());
            for (int b : sc.blocks) out.writeShort(b);
        } catch (IOException e) {
            cache.delete();
        }
    }

    /** Blocks renamed by Mojang since the schematic was saved (older WorldEdit versions). */
    private static String renamed(String id) {
        int br = id.indexOf('[');
        String name = br < 0 ? id : id.substring(0, br), states = br < 0 ? "" : id.substring(br);
        String now = switch (name) {
            case "minecraft:grass" -> "minecraft:short_grass";
            case "minecraft:chain" -> "minecraft:iron_chain";
            case "minecraft:grass_path" -> "minecraft:dirt_path";
            default -> name;
        };
        return now + states;
    }

    /**
     * MCEdit / old WorldEdit ".schematic" (Minecraft 1.12 and older): numeric block ids and data
     * values, turned into today's blocks through Paper's legacy table.
     */
    @SuppressWarnings({"deprecation", "removal"})
    private static Schematic legacy(Map<String, Object> root, int w, int h, int l) {
        byte[] ids = (byte[]) root.get("Blocks"), meta = (byte[]) root.get("Data");
        byte[] add = root.get("AddBlocks") instanceof byte[] a ? a : null;
        int[] offset = {((Number) root.getOrDefault("WEOffsetX", 0)).intValue(), ((Number) root.getOrDefault("WEOffsetY", 0)).intValue(),
                ((Number) root.getOrDefault("WEOffsetZ", 0)).intValue()};
        java.util.Map<Integer, org.bukkit.Material> byId = new HashMap<>();
        // the LEGACY_ constants are hidden from values() on new servers, but still there as fields
        for (java.lang.reflect.Field f : org.bukkit.Material.class.getFields()) {
            if (!f.getName().startsWith("LEGACY_") || f.getType() != org.bukkit.Material.class) continue;
            try {
                org.bukkit.Material m = (org.bukkit.Material) f.get(null);
                byId.putIfAbsent(m.getId(), m);
            } catch (ReflectiveOperationException | RuntimeException ignored) {
            }
        }
        Map<Integer, Integer> paletteIndex = new HashMap<>();
        List<BlockData> palette = new ArrayList<>();
        int[] blocks = new int[w * h * l];
        int failures = 0;
        Bukkit.getLogger().info("Legacy schematic: " + byId.size() + " legacy materials known");
        BlockData air = Bukkit.createBlockData("minecraft:air");
        for (int i = 0; i < blocks.length; i++) {
            int id = ids[i] & 0xFF;
            if (add != null && (i >> 1) < add.length) id |= ((i & 1) == 0 ? (add[i >> 1] & 0x0F) : ((add[i >> 1] >> 4) & 0x0F)) << 8;
            int key = id << 4 | (meta[i] & 0x0F);
            Integer idx = paletteIndex.get(key);
            if (idx == null) {
                BlockData bd = air;
                org.bukkit.Material m = byId.get(id);
                if (m != null) {
                    try {
                        bd = Bukkit.getUnsafe().fromLegacy(m, (byte) (meta[i] & 0x0F));
                    } catch (RuntimeException ex) {
                        if (failures++ < 3) Bukkit.getLogger().warning("Legacy block " + id + ":" + meta[i] + " (" + m + "): " + ex);
                        bd = air;
                    }
                }
                idx = palette.size();
                palette.add(bd == null ? air : bd);
                paletteIndex.put(key, idx);
            }
            blocks[i] = idx;
        }
        return new Schematic(w, h, l, offset, palette.toArray(new BlockData[0]), blocks);
    }

    /** Sign lines are stored as JSON text ({"text":"..."} or "\"...\""); keep the words. */
    private static String plain(String json) {
        String s = json.trim();
        StringBuilder out = new StringBuilder();
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("\"text\"\\s*:\\s*\"((?:[^\"\\\\]|\\\\.)*)\"").matcher(s);
        while (m.find()) out.append(m.group(1));
        if (out.length() == 0 && s.startsWith("\"") && s.endsWith("\"") && s.length() >= 2) out.append(s, 1, s.length() - 1);
        if (out.length() == 0 && !s.startsWith("{") && !s.startsWith("[")) out.append(s);
        return out.toString().replace("\\\"", "\"").replace("\\\\", "\\");
    }

    /**
     * Pastes with the schematic's corner at (x0, y0, z0), one chunk at a time (each chunk is loaded once
     * and held by a ticket while it is filled), about 25 ms per tick; air is skipped unless
     * {@code clearAir}. Runs {@code done} at the end. Chunk tickets of this plugin in the area are
     * released, so callers re-add the ones they want to keep in {@code done}.
     */
    public void paste(Plugin plugin, World w, int x0, int y0, int z0, boolean clearAir, Runnable done) {
        // every world column of the schematic, grouped by chunk
        List<int[]> order = new ArrayList<>(width * length);
        for (int cx = Math.floorDiv(x0, 16); cx <= Math.floorDiv(x0 + width - 1, 16); cx++)
            for (int cz = Math.floorDiv(z0, 16); cz <= Math.floorDiv(z0 + length - 1, 16); cz++)
                for (int dx = 0; dx < 16; dx++) for (int dz = 0; dz < 16; dz++) {
                    int x = cx * 16 + dx - x0, z = cz * 16 + dz - z0;
                    if (x >= 0 && z >= 0 && x < width && z < length) order.add(new int[]{x, z});
                }
        int[] col = {0};
        int columns = order.size();
        long[] held = {Long.MIN_VALUE};
        Bukkit.getScheduler().runTaskTimer(plugin, task -> {
            long until = System.nanoTime() + 25_000_000L;
            while (col[0] < columns && System.nanoTime() < until) {
                int x = order.get(col[0])[0], z = order.get(col[0])[1];
                int cx = Math.floorDiv(x0 + x, 16), cz = Math.floorDiv(z0 + z, 16);
                long key = ((long) cx << 32) ^ (cz & 0xFFFFFFFFL);
                if (key != held[0]) {
                    if (held[0] != Long.MIN_VALUE) w.removePluginChunkTicket((int) (held[0] >> 32), (int) held[0], plugin);
                    w.addPluginChunkTicket(cx, cz, plugin);
                    held[0] = key;
                }
                for (int y = 0; y < height; y++) {
                    int idx = x + z * width + y * width * length;
                    BlockData bd = palette[blocks[idx]];
                    if (bd.getMaterial().isAir() && !clearAir) continue;
                    Block b = w.getBlockAt(x0 + x, y0 + y, z0 + z);
                    b.setBlockData(bd, false);
                    List<String> lines = signs.get(idx);
                    if (lines != null && b.getState() instanceof org.bukkit.block.Sign sign) {
                        var side = sign.getSide(org.bukkit.block.sign.Side.FRONT);
                        for (int k = 0; k < Math.min(4, lines.size()); k++) side.line(k, net.kyori.adventure.text.Component.text(lines.get(k)));
                        sign.update(false, false);
                    }
                }
                col[0]++;
            }
            if (col[0] >= columns) {
                task.cancel();
                if (held[0] != Long.MIN_VALUE) w.removePluginChunkTicket((int) (held[0] >> 32), (int) held[0], plugin);
                done.run();
            }
        }, 1L, 1L);
    }

    // ---------------------------------------------------------------- NBT

    private static Object read(DataInputStream in, int type) throws IOException {
        switch (type) {
            case 1: return in.readByte();
            case 2: return in.readShort();
            case 3: return in.readInt();
            case 4: return in.readLong();
            case 5: return in.readFloat();
            case 6: return in.readDouble();
            case 7: { byte[] b = new byte[in.readInt()]; in.readFully(b); return b; }
            case 8: return in.readUTF();
            case 9: {
                int t = in.readByte(), n = in.readInt();
                List<Object> l = new ArrayList<>(n);
                for (int i = 0; i < n; i++) l.add(read(in, t));
                return l;
            }
            case 10: {
                Map<String, Object> m = new LinkedHashMap<>();
                while (true) {
                    int t = in.readByte();
                    if (t == 0) return m;
                    m.put(in.readUTF(), read(in, t));
                }
            }
            case 11: { int[] a = new int[in.readInt()]; for (int i = 0; i < a.length; i++) a[i] = in.readInt(); return a; }
            case 12: { long[] a = new long[in.readInt()]; for (int i = 0; i < a.length; i++) a[i] = in.readLong(); return a; }
            default: throw new IOException("Unknown NBT tag " + type);
        }
    }
}
