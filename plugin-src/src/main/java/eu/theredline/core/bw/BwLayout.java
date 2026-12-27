package eu.theredline.core.bw;

import eu.theredline.core.RedlineCore;
import eu.theredline.core.Schematic;
import eu.theredline.core.VoidGenerator;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.WorldCreator;
import org.bukkit.block.BlockState;
import org.bukkit.block.Container;

import java.io.BufferedReader;
import java.io.File;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;

/**
 * Where everything is on one BedWars map: the team bases (bed, spawn, generator, shop, upgrades), the
 * diamond and emerald generators and the playing area. The maps built by code (BwMap) share one
 * four-team layout; the imported maps are schematics with a layout file next to them
 * (maps/bw/&lt;key&gt;.txt, worked out from the beds, islands and marker blocks of the map).
 */
public final class BwLayout {
    /** One team base, all positions in world coordinates (spawn, shop etc. are where the feet go). */
    public record Base(int[] bedHead, int[] bedFoot, int[] spawn, int[] gen, int[] shop, int[] upgrades) {}

    /** The imported maps: key (resource name), name, icon, how many teams. */
    private record Imported(String key, String name, Material icon, long time) {}

    private static final List<Imported> IMPORTED = List.of(
            new Imported("lagoon", "Lagoon", Material.TROPICAL_FISH, 6000),
            new Imported("desertmine", "Desert Mine", Material.CHISELED_SANDSTONE, 6000),
            new Imported("castle", "Castle Keep", Material.STONE_BRICKS, 6000),
            new Imported("autumn", "Autumn Falls", Material.ORANGE_TERRACOTTA, 6000));

    /** Bump to paste the imported maps again. */
    private static final int VERSION = 1;
    /** Imported maps are moved so their middle is at x/z 0 and the beds stand at this height. */
    private static final int BED_Y = 65;
    /** First start: the maps are pasted one after another, so the server never pastes several at once. */
    private static final java.util.ArrayDeque<java.util.function.Consumer<Runnable>> PASTES = new java.util.ArrayDeque<>();
    private static boolean pasting;

    private static void queuePaste(java.util.function.Consumer<Runnable> job) {
        PASTES.add(job);
        if (!pasting) nextPaste();
    }

    private static void nextPaste() {
        var job = PASTES.poll();
        pasting = job != null;
        if (job != null) job.accept(BwLayout::nextPaste);
    }

    public final String name;
    public final Material icon;
    public final World world;
    public final List<Base> bases = new ArrayList<>();
    public final List<int[]> diamonds = new ArrayList<>(), emeralds = new ArrayList<>();
    /** Launch pads (x, y, z, to x, to y, to z), only on the Redline maps. */
    public final List<int[]> pads = new ArrayList<>();
    private int[] core;
    public int voidY, buildTop, minX, maxX, minZ, maxZ;
    /** False while an imported map is still being pasted. */
    volatile boolean ready = true;

    private BwLayout(String name, Material icon, World world) {
        this.name = name;
        this.icon = icon;
        this.world = world;
    }

    public int teams() {
        return bases.size();
    }

    /** Beds, shops, spawns and generators moved in the map editor (MapEdits); null lists stay as they are. */
    public void override(List<int[][]> teams, List<int[]> dia, List<int[]> em) {
        for (int i = 0; i < teams.size() && i < bases.size(); i++) {
            int[][] t = teams.get(i);
            bases.set(i, new Base(t[0], t[1], t[2], t[3], t[4], t[5]));
        }
        if (dia != null) {
            diamonds.clear();
            diamonds.addAll(dia);
        }
        if (em != null) {
            emeralds.clear();
            emeralds.addAll(em);
        }
    }

    // ---------------------------------------------------------------- loading

    /** The older maps for one server, each loaded when it is asked for (null: it could not be). */
    static List<java.util.function.Supplier<BwLayout>> loaders(RedlineCore plugin, int id) {
        List<java.util.function.Supplier<BwLayout>> out = new ArrayList<>();
        for (BwMap.Theme t : BwMap.Theme.values()) out.add(() -> built(BwMap.load(plugin, t, id), t));
        for (Imported m : IMPORTED) out.add(() -> {
            try {
                return imported(plugin, m, id);
            } catch (Exception e) {
                plugin.getLogger().warning("Could not load the BedWars map " + m.name() + ": " + e);
                return null;
            }
        });
        return out;
    }

    /** A Redline map (BwMaps). While the server starts it is built at once, later in small pieces. */
    static BwLayout redline(RedlineCore plugin, BwMaps.Kind k, BwMaps m, int id) {
        World w = new WorldCreator(eu.theredline.core.MapEdits.restore(k.world + (id > 1 ? "_" + id : ""))).generator(new VoidGenerator()).generateStructures(false).createWorld();
        BwMap.prepare(w, k.time);
        w.setSpawnLocation(0, BwMaps.Y + 20, 0);
        BwLayout l = new BwLayout(k.name, k.icon, w);
        l.bases.addAll(m.bases);
        l.diamonds.addAll(m.diamonds);
        l.emeralds.addAll(m.emeralds);
        l.pads.addAll(m.pads);
        l.core = m.core;
        l.voidY = 45;
        l.buildTop = BwMaps.Y + 32;
        l.minX = l.minZ = -m.limit;
        l.maxX = l.maxZ = m.limit;
        plugin.mapEdits().applyBw(l);
        org.bukkit.NamespacedKey key = new org.bukkit.NamespacedKey(plugin, "bw_redline_version");
        Integer built = w.getPersistentDataContainer().get(key, org.bukkit.persistence.PersistentDataType.INTEGER);
        if (eu.theredline.core.MapEdits.edited(w.getName()) || built != null && built == k.version) return l;
        long t = System.currentTimeMillis();
        List<Runnable> jobs = new ArrayList<>();
        // an older version goes first (a new world is empty)
        if (built != null) for (int x = -BwMaps.R; x <= BwMaps.R; x++) {
            int xx = x;
            jobs.add(() -> {
                for (int z = -BwMaps.R; z <= BwMaps.R; z++) for (int y = BwMaps.MIN; y <= BwMaps.MAX; y++) if (!m.plan.containsKey(BwMaps.key(xx, y, z)) && !world(w, xx, y, z).getType().isAir()) world(w, xx, y, z).setType(Material.AIR, false);
            });
        }
        java.util.Map<String, org.bukkit.block.data.BlockData> same = new java.util.HashMap<>();
        // chunk by chunk, from below
        List<Long> keys = new ArrayList<>(m.plan.keySet());
        keys.sort(java.util.Comparator.comparingLong((Long q) -> (long) (BwMaps.x(q) >> 4) * 4096 + (BwMaps.z(q) >> 4)).thenComparingInt(BwMaps::y));
        for (int i = 0; i < keys.size(); i += 400) {
            List<Long> part = keys.subList(i, Math.min(keys.size(), i + 400));
            jobs.add(() -> {
                for (long q : part) world(w, BwMaps.x(q), BwMaps.y(q), BwMaps.z(q)).setBlockData(same.computeIfAbsent(m.plan.get(q), s -> Bukkit.createBlockData("minecraft:" + s)), false);
            });
        }
        l.ready = false;
        eu.theredline.core.Worlds.spread(plugin, jobs, id == 1, () -> {
            for (BwTeam team : BwTeam.values()) l.placeBed(team);
            w.getPersistentDataContainer().set(key, org.bukkit.persistence.PersistentDataType.INTEGER, k.version);
            w.save();
            l.ready = true;
            plugin.getLogger().info("Built the BedWars map " + k.name + " (#" + id + ") in " + (System.currentTimeMillis() - t) + " ms");
        });
        return l;
    }

    private static org.bukkit.block.Block world(World w, int x, int y, int z) {
        return w.getBlockAt(x, y, z);
    }

    /** The four-team layout shared by the maps built by code. */
    private static BwLayout built(World w, BwMap.Theme theme) {
        Material icon = switch (theme) {
            case SAKURA -> Material.CHERRY_SAPLING;
            case FROST -> Material.PACKED_ICE;
            case DESERT -> Material.SAND;
        };
        BwLayout l = new BwLayout(theme.name, icon, w);
        int y = BwMap.Y + 1;
        for (BwTeam t : List.of(BwTeam.RED, BwTeam.BLUE, BwTeam.GREEN, BwTeam.YELLOW)) {
            int[][] bed = BwMap.bed(t);
            l.bases.add(new Base(new int[]{bed[1][0], y, bed[1][1]}, new int[]{bed[0][0], y, bed[0][1]}, xyz(BwMap.spawn(w, t)),
                    xyz(BwMap.generator(w, t)), xyz(BwMap.shop(w, t)), xyz(BwMap.upgrades(w, t))));
        }
        for (int[] d : BwMap.DIAMONDS) l.diamonds.add(new int[]{d[0], y, d[1]});
        for (int[] e : BwMap.EMERALDS) l.emeralds.add(new int[]{e[0], y, e[1]});
        l.voidY = BwMap.VOID_Y;
        l.buildTop = BwMap.BUILD_TOP;
        l.minX = l.minZ = -BwMap.LIMIT;
        l.maxX = l.maxZ = BwMap.LIMIT;
        return l;
    }

    private static int[] xyz(Location at) {
        return new int[]{at.getBlockX(), at.getBlockY(), at.getBlockZ()};
    }

    private static BwLayout imported(RedlineCore plugin, Imported m, int id) throws Exception {
        List<String> lines = new ArrayList<>();
        try (InputStream in = plugin.getResource("maps/bw/" + m.key() + ".txt")) {
            if (in == null) throw new IllegalStateException("no layout in the jar");
            new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8)).lines().forEach(lines::add);
        }
        int cx = 0, cz = 0, minY = 0, bedY = BED_Y;
        for (String s : lines) {
            String[] p = s.trim().split(" ");
            if (p[0].equals("centre")) { cx = Integer.parseInt(p[1]); cz = Integer.parseInt(p[2]); }
            if (p[0].equals("miny")) minY = Integer.parseInt(p[1]);
        }
        for (String s : lines) if (s.startsWith("team")) { bedY = pos(s.split(" ")[1], 0, 0, 0)[1]; break; }
        int ox = -cx, oy = BED_Y - bedY, oz = -cz;

        World w = new WorldCreator(eu.theredline.core.MapEdits.restore("bw_" + m.key() + (id > 1 ? "_" + id : ""))).generator(new VoidGenerator()).generateStructures(false).createWorld();
        BwMap.prepare(w, m.time());
        w.setSpawnLocation(0, BED_Y + 20, 0);
        BwLayout l = new BwLayout(m.name(), m.icon(), w);
        for (String s : lines) {
            String[] p = s.trim().split(" ");
            switch (p[0]) {
                case "team" -> l.bases.add(new Base(pos(p[1], ox, oy, oz), pos(p[2], ox, oy, oz), pos(p[3], ox, oy, oz),
                        pos(p[4], ox, oy, oz), pos(p[5], ox, oy, oz), pos(p[6], ox, oy, oz)));
                case "diamond" -> l.diamonds.add(pos(p[1], ox, oy, oz));
                case "emerald" -> l.emeralds.add(pos(p[1], ox, oy, oz));
                default -> {}
            }
        }
        File f = plugin.cache("bw_" + m.key() + ".schematic");
        try (InputStream in = plugin.getResource("maps/bw/" + m.key() + ".schematic")) {
            if (in == null) throw new IllegalStateException("no schematic in the jar");
            Files.copy(in, f.toPath(), StandardCopyOption.REPLACE_EXISTING);
        }
        // the first server starts before anyone is on: an old schematic is turned into today's blocks then (once, it is
        // kept in the cache), or opening another server later would stop the game for everybody for some 20 seconds
        if (id == 1) Schematic.prepare(f);
        // the blocks are read only when the map has to be pasted (an old .schematic makes that slow)
        int[] size = Schematic.size(f);
        l.voidY = minY + oy - 12;
        l.buildTop = BED_Y + 30;
        l.minX = ox - 8;
        l.maxX = ox + size[0] + 8;
        l.minZ = oz - 8;
        l.maxZ = oz + size[2] + 8;
        if (!eu.theredline.core.MapEdits.edited(w.getName()) && eu.theredline.core.Worlds.needsBuild(plugin, w, "bw_import_version", VERSION)) {
            l.ready = false;
            Schematic sc = Schematic.load(f);
            queuePaste(next -> {
                long t = System.currentTimeMillis();
                sc.paste(plugin, w, ox, oy, oz, false, () -> {
                    // the map's own (red) beds make way for the team beds
                    for (BwTeam team : BwTeam.values()) if (team.ordinal() < l.teams()) l.placeBed(team);
                    w.save();
                    l.ready = true;
                    plugin.getLogger().info("Pasted the BedWars map " + m.name() + " (#" + id + ") in " + (System.currentTimeMillis() - t) / 1000 + " s");
                    next.run();
                });
            });
        }
        return l;
    }

    private static int[] pos(String s, int ox, int oy, int oz) {
        String[] c = s.split(",");
        return new int[]{Integer.parseInt(c[0]) + ox, Integer.parseInt(c[1]) + oy, Integer.parseInt(c[2]) + oz};
    }

    // ---------------------------------------------------------------- positions

    private Base base(BwTeam t) {
        return bases.get(t.ordinal());
    }

    /** Yaw from a spot towards the middle of the map. */
    private static float faceMiddle(int[] at) {
        return (float) Math.toDegrees(Math.atan2(-(0.5 - (at[0] + 0.5)), 0.5 - (at[2] + 0.5)));
    }

    public Location spawn(BwTeam t) {
        int[] s = base(t).spawn();
        return new Location(world, s[0] + .5, s[1], s[2] + .5, faceMiddle(s), 0);
    }

    public Location generator(BwTeam t) {
        int[] g = base(t).gen();
        return new Location(world, g[0] + .5, g[1] + .2, g[2] + .5);
    }

    /** A shop keeper looking at the team's spawn. */
    private Location keeper(int[] at, BwTeam t) {
        int[] s = base(t).spawn();
        float yaw = (float) Math.toDegrees(Math.atan2(-(s[0] - at[0]), s[2] - at[2]));
        return new Location(world, at[0] + .5, at[1], at[2] + .5, yaw, 0);
    }

    public Location shop(BwTeam t) {
        return keeper(base(t).shop(), t);
    }

    public Location upgrades(BwTeam t) {
        return keeper(base(t).upgrades(), t);
    }

    public Location drop(int[] gen) {
        return new Location(world, gen[0] + .5, gen[1] + .2, gen[2] + .5);
    }

    /** Where the Core rises: set by the map, else the free spot nearest to the middle at the height of the emeralds. */
    public Location core() {
        if (core == null) {
            int y0 = emeralds.isEmpty() ? spawnY() : emeralds.stream().mapToInt(e -> e[1]).min().orElse(spawnY());
            double best = 1e9;
            for (int x = -14; x <= 14; x++) for (int z = -14; z <= 14; z++) for (int y = y0 - 2; y <= y0 + 3; y++) {
                double d = Math.hypot(x, z) + Math.abs(y - y0) * 2;
                if (d >= best || !stands(x, y, z)) continue;
                boolean free = true;
                for (int[] e : emeralds) free &= Math.abs(e[0] - x) > 2 || Math.abs(e[2] - z) > 2;
                // room to walk round it
                int open = 0;
                for (int[] o : new int[][]{{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) if (stands(x + o[0], y, z + o[1])) open++;
                if (!free || open < 3) continue;
                best = d;
                core = new int[]{x, y, z};
            }
            if (core == null) core = emeralds.isEmpty() ? new int[]{0, y0, 0} : emeralds.get(0).clone();
        }
        return new Location(world, core[0] + .5, core[1], core[2] + .5);
    }

    private int spawnY() {
        return bases.isEmpty() ? BED_Y : bases.get(0).spawn()[1];
    }

    private boolean stands(int x, int y, int z) {
        return world.getBlockAt(x, y - 1, z).getType().isOccluding() && world.getBlockAt(x, y, z).isPassable() && !world.getBlockAt(x, y, z).isLiquid() && world.getBlockAt(x, y + 1, z).isPassable() && world.getBlockAt(x, y + 2, z).isPassable();
    }

    /** Where the dead and the watchers float. */
    public Location above() {
        int y = bases.isEmpty() ? BED_Y : bases.get(0).spawn()[1];
        return new Location(world, 0.5, y + 25, 0.5, 0, 60);
    }

    /** The middle of the team's bed (also when it is gone). */
    public Location bed(BwTeam t) {
        Base b = base(t);
        return new Location(world, (b.bedHead()[0] + b.bedFoot()[0]) / 2.0 + 0.5, b.bedHead()[1], (b.bedHead()[2] + b.bedFoot()[2]) / 2.0 + 0.5);
    }

    public boolean isBed(BwTeam t, int x, int y, int z) {
        if (t.ordinal() >= bases.size()) return false;
        Base b = base(t);
        return y == b.bedHead()[1] && (x == b.bedHead()[0] && z == b.bedHead()[2] || x == b.bedFoot()[0] && z == b.bedFoot()[2]);
    }

    public void removeBed(BwTeam t) {
        if (t.ordinal() >= bases.size()) return;
        Base b = base(t);
        world.getBlockAt(b.bedHead()[0], b.bedHead()[1], b.bedHead()[2]).setType(Material.AIR, false);
        world.getBlockAt(b.bedFoot()[0], b.bedFoot()[1], b.bedFoot()[2]).setType(Material.AIR, false);
    }

    /** The team's bed in its colour, head where the map had it. */
    public void placeBed(BwTeam t) {
        if (t.ordinal() >= bases.size()) return;
        Base b = base(t);
        int dx = b.bedHead()[0] - b.bedFoot()[0], dz = b.bedHead()[2] - b.bedFoot()[2];
        String facing = dz < 0 ? "north" : dz > 0 ? "south" : dx > 0 ? "east" : "west";
        String bed = t.bed().name().toLowerCase();
        world.getBlockAt(b.bedHead()[0], b.bedHead()[1], b.bedHead()[2]).setBlockData(Bukkit.createBlockData("minecraft:" + bed + "[facing=" + facing + ",part=head]"), false);
        world.getBlockAt(b.bedFoot()[0], b.bedFoot()[1], b.bedFoot()[2]).setBlockData(Bukkit.createBlockData("minecraft:" + bed + "[facing=" + facing + ",part=foot]"), false);
    }

    /** Empties every chest, barrel etc. around the team bases (the team chests). */
    public void clearChests() {
        for (Base b : bases)
            for (int dx = -1; dx <= 1; dx++)
                for (int dz = -1; dz <= 1; dz++) {
                    int cx = (b.spawn()[0] >> 4) + dx, cz = (b.spawn()[2] >> 4) + dz;
                    if (!world.isChunkLoaded(cx, cz)) continue;
                    for (BlockState s : world.getChunkAt(cx, cz).getTileEntities()) if (s instanceof Container c) c.getInventory().clear();
                }
    }
}
