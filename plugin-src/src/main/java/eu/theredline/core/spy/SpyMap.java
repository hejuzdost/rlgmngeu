package eu.theredline.core.spy;

import eu.theredline.core.RedlineCore;
import eu.theredline.core.Worlds;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

/**
 * A Find the Spy map, built by code in a void world (once; the world keeps it), flat at {@link #Y}: a research
 * lab, a village, a space station, an airport and a winter town, each with rooms to walk through and its own kind
 * of people (skins). Everything a person can walk on is a cell of a 2D grid; the townspeople find their way over
 * it, work at the "spots" (desks, counters, workbenches) and the stations (where the spies do their tasks).
 * <p>
 * Every choice here comes from a random generator seeded by the map, never from the world, so the layout is the
 * same whether the map is being built or only loaded.
 */
public final class SpyMap {
    /** The kinds of task; each station is one of them (its block is what you click). */
    public enum Kind {
        WIRES(Material.OBSERVER), CODE(Material.LODESTONE), ORDER(Material.LECTERN), MEMORY(Material.CARTOGRAPHY_TABLE), CATCH(Material.JUKEBOX),
        SIMON(Material.NOTE_BLOCK), TUNE(Material.DAYLIGHT_DETECTOR), FUSES(Material.REDSTONE_LAMP), SPOT(Material.FLETCHING_TABLE),
        SORT(Material.LOOM), COUNT(Material.SMOKER), LOCK(Material.VAULT);
        public final Material block;

        Kind(Material block) {
            this.block = block;
        }

        public String key() {
            return "spy.task." + name().toLowerCase();
        }
    }

    /**
     * One map: its people ({@link SpyArt} skins, all looking alike), the robots among them (they beep now and then),
     * the time of day and the ambience played in a loop.
     */
    public record Def(String key, String name, Material icon, long time, String[] skins, String[] robots, String ambience, int ambienceSeconds) {
        public boolean robot(String skin) {
            for (String s : robots) if (s.equals(skin)) return true;
            return false;
        }
    }

    public static final List<Def> ALL = List.of(
            new Def("lab", "Laboratoř Helix", Material.BREWING_STAND, 6000, new String[]{"scientist", "hazmat", "robot", "technician"}, new String[]{"robot"}, "spy.lab", 7),
            new Def("village", "Vesnice Dubová", Material.HAY_BLOCK, 5000, new String[]{"farmer", "farmwife", "baker", "monk"}, new String[0], "spy.crowd", 12),
            new Def("space", "Stanice Orion", Material.END_ROD, 18000, new String[]{"astronaut", "droid", "alien", "engineer"}, new String[]{"droid"}, "spy.space", 20),
            new Def("airport", "Letiště Redline", Material.ELYTRA, 3000, new String[]{"pilot", "stewardess", "tourist", "groundcrew"}, new String[0], "spy.crowd", 12),
            new Def("winter", "Městečko Zimov", Material.SNOWBALL, 12400, new String[]{"elf", "santa", "skier", "lady"}, new String[0], "spy.crowd", 12));

    /** A task station: the block (bx, bz) on the floor and the cell in front of it (sx, sz) where you stand. */
    public record Station(Kind kind, int bx, int bz, int sx, int sz) {
        public float yaw() {
            return (float) Math.toDegrees(Math.atan2(-(bx - sx), bz - sz));
        }
    }

    /** Where a townsperson stands to work (at a desk, a counter...), looking at {@code yaw}. */
    public record Spot(int x, int z, float yaw) {}


    /** The floor's top block layer; people walk at Y + 1. */
    public static final int Y = 64;
    static final int HALF = 70, SIZE = HALF * 2 + 1;
    /** The outer wall of every map. */
    private static final int E = 64;
    /** Bump to build the maps again. */
    private static final int VERSION = 8;

    public final Def def;
    public final World world;
    private final boolean[] walk = new boolean[SIZE * SIZE];
    private int[] cells = new int[0];
    public final List<Station> stations = new ArrayList<>();
    public final List<Spot> spots = new ArrayList<>();

    private int policeX, policeZ;
    private float policeYaw;

    private boolean building;
    private final Random r;
    private final Map<String, BlockData> data = new HashMap<>();
    /** What stands at feet height (Y + 1), as placed by this code: furniture, walls... */
    private final boolean[] occ = new boolean[SIZE * SIZE];
    /** Places a station could go (block, stand cell, kind); some of them become stations. */
    private final List<Station> candidates = new ArrayList<>();

    private SpyMap(Def def, World world) {
        this.def = def;
        this.world = world;
        this.r = new Random(def.key().hashCode() * 31L + VERSION);
    }

    public static boolean isWorld(String name) {
        return name.startsWith("spy_");
    }

    public static SpyMap load(RedlineCore plugin, Def d, int id) {
        World w = Worlds.arena(eu.theredline.core.MapEdits.restore("spy_" + d.key() + (id > 1 ? "_" + id : "")), d.time());
        w.setSpawnLocation(0, Y + 1, 0);
        // the spies' stun swords hit the police (every hit is still cancelled and handled by the game)
        w.setGameRule(org.bukkit.GameRules.PVP, true);
        if (d.key().equals("winter")) w.setStorm(true); // it snows (the map's biome is snowy; the weather never changes)
        long t = System.currentTimeMillis();
        boolean used = w.getPersistentDataContainer().has(new org.bukkit.NamespacedKey(plugin, "spy_version"));
        boolean build = !eu.theredline.core.MapEdits.edited(w.getName()) && Worlds.needsBuild(plugin, w, "spy_version", VERSION);
        SpyMap m = draw(d, w, build, used);
        if (build) {
            if (d.key().equals("winter")) // where it snows instead of raining
                for (int x = -HALF; x <= HALF; x += 4) for (int z = -HALF; z <= HALF; z += 4) for (int y = Y - 4; y <= Y + 60; y += 4) w.setBiome(x, y, z, org.bukkit.block.Biome.SNOWY_PLAINS);
            w.save();
            plugin.getLogger().info("Built the Find the Spy map " + d.name() + " (" + w.getName() + ") in " + (System.currentTimeMillis() - t) + " ms");
        }
        return m;
    }

    /** Works the map out and, when {@code build} is set, puts its blocks into the world. */
    static SpyMap draw(Def d, World w, boolean build) {
        return draw(d, w, build, true);
    }

    /** {@code clear}: something may stand there already (a brand-new world is empty, looking through it takes a second). */
    static SpyMap draw(Def d, World w, boolean build, boolean clear) {
        SpyMap m = new SpyMap(d, w);
        m.building = build;
        if (build && clear) m.clear();
        switch (d.key()) {
            case "village" -> m.village();
            case "space" -> m.station();
            case "airport" -> m.airport();
            case "winter" -> m.winter();
            default -> m.lab();
        }
        m.pickStations(14);
        m.decor.removeIf(dc -> m.stations.stream().anyMatch(s -> Math.floor(dc.x()) == s.bx() && Math.floor(dc.z()) == s.bz()));
        for (Station s : m.stations) m.placeStation(s);
        m.building = false;
        m.scan();
        return m;
    }

    // ---------------------------------------------------------------- building blocks

    private BlockData bd(String s) {
        return data.computeIfAbsent(s, k -> Bukkit.createBlockData("minecraft:" + k));
    }

    private void set(int x, int y, int z, String s) {
        if (y == Y + 1 && in(x, z)) occ[idx(x, z)] = !passable(s);
        if (building) world.getBlockAt(x, y, z).setBlockData(bd(s), false);
    }

    private void fill(int x1, int y1, int z1, int x2, int y2, int z2, String s) {
        for (int x = Math.min(x1, x2); x <= Math.max(x1, x2); x++)
            for (int y = Math.min(y1, y2); y <= Math.max(y1, y2); y++)
                for (int z = Math.min(z1, z2); z <= Math.max(z1, z2); z++) set(x, y, z, s);
    }

    /** Blocks people walk through (for the occupancy grid; the real grid is scanned from the world). */
    private static boolean passable(String s) {
        return s.equals("air") || s.startsWith("light[") || s.endsWith("_flower") || s.equals("poppy") || s.equals("dandelion") || s.equals("short_grass")
                || s.equals("fern") || s.startsWith("wheat") || s.startsWith("carrots") || s.startsWith("potatoes") || s.endsWith("_tulip")
                || s.startsWith("rail[") || s.equals("cornflower") || s.equals("allium") || s.equals("azure_bluet") || s.equals("oxeye_daisy") || s.startsWith("lantern[hanging=true");
    }

    private static boolean in(int x, int z) {
        return Math.abs(x) <= HALF && Math.abs(z) <= HALF;
    }

    private boolean free(int x, int z) {
        return in(x, z) && !occ[idx(x, z)];
    }

    private void clear() {
        BlockData air = bd("air");
        int e = HALF + 4;
        for (int x = -e; x <= e; x++)
            for (int z = -e; z <= e; z++)
                for (int y = Y - 3; y <= Y + 30; y++) {
                    Block b = world.getBlockAt(x, y, z);
                    if (!b.getType().isAir()) b.setBlockData(air, false);
                }
    }

    private String pick(String... a) {
        return a[r.nextInt(a.length)];
    }

    private static String face(int dx, int dz) {
        return dx > 0 ? "east" : dx < 0 ? "west" : dz > 0 ? "south" : "north";
    }

    private static String opposite(String f) {
        return switch (f) {
            case "east" -> "west";
            case "west" -> "east";
            case "south" -> "north";
            default -> "south";
        };
    }

    private static float yawTo(int dx, int dz) {
        return (float) Math.toDegrees(Math.atan2(-dx, dz));
    }

    /** A piece of furniture shown by an item display (SpyModels): where its base stands, turned to {@code yaw}. */
    public record Decor(double x, double y, double z, float yaw, String model) {}

    public final List<Decor> decor = new ArrayList<>();
    /** Two blocks tall, two cells wide (the second one to the model's right), two cells long (the second in front). */
    private static final java.util.Set<String> TALL = java.util.Set.of("spy_rack", "spy_vending", "spy_cryopod", "spy_bunk", "spy_board", "spy_plant", "spy_cooler", "spy_tank", "spy_lamp", "spy_shelf",
            "spy_departures", "spy_xmastree", "spy_snowman", "spy_scarecrow", "spy_signpost", "spy_candy", "spy_mailbox"),
            WIDE = java.util.Set.of("spy_sofa", "spy_cart", "spy_piano", "spy_bench", "spy_seats", "spy_departures"), LONG = java.util.Set.of("spy_bed", "spy_bunk", "spy_treadmill");

    /**
     * Furniture standing on the floor at (x, z) with its front towards {@code yaw}; invisible barriers under it make it
     * solid (people walk round it). False when it doesn't fit there.
     */
    private boolean furniture(int x, int z, String id, float yaw, Room room) {
        double a = Math.toRadians(yaw);
        int fx = (int) Math.round(-Math.sin(a)), fz = (int) Math.round(Math.cos(a));
        int rx = (int) Math.round(Math.cos(a)), rz = (int) Math.round(Math.sin(a));
        int[][] cells = WIDE.contains(id) ? new int[][]{{x, z}, {x + rx, z + rz}} : LONG.contains(id) ? new int[][]{{x, z}, {x + fx, z + fz}} : new int[][]{{x, z}};
        for (int[] c : cells) if (!free(c[0], c[1]) || room != null && !room.ok(c[0], c[1])) return false;
        for (int[] c : cells) {
            set(c[0], Y + 1, c[1], "barrier");
            if (TALL.contains(id)) set(c[0], Y + 2, c[1], "barrier");
        }
        decor.add(new Decor(x + 0.5, Y + 1, z + 0.5, yaw, id));
        return true;
    }

    /** A flat model hanging on a wall: in the air block (x, y, z) in front of it, facing {@code yaw}; people walk past. */
    private void onWall(int x, int y, int z, String id, float yaw) {
        decor.add(new Decor(x + 0.5, y, z + 0.5, yaw, id));
    }

    /** The furniture in the middle of (x, z) that keeps other cells solid too ({@code cells} = dx, dz pairs). */
    private boolean big(int x, int z, String id, float yaw, int tall, int... cells) {
        for (int i = 0; i < cells.length; i += 2) if (!free(x + cells[i], z + cells[i + 1])) return false;
        for (int i = 0; i < cells.length; i += 2) fill(x + cells[i], Y + 1, z + cells[i + 1], x + cells[i], Y + tall, z + cells[i + 1], "barrier");
        decor.add(new Decor(x + 0.5, Y + 1, z + 0.5, yaw, id));
        return true;
    }

    /** A small model standing on a counter at (x, z). */
    private void onCounter(int x, int z, String id, float yaw) {
        decor.add(new Decor(x + 0.5, Y + 2, z + 0.5, yaw, id));
    }

    /** A spot in front of a piece of furniture at (fx, fz), standing at (x, z). */
    private void spot(int x, int z, int fx, int fz) {
        if (free(x, z)) spots.add(new Spot(x, z, yawTo(fx - x, fz - z)));
    }

    /** A place where a station could stand: its block at (bx, bz), worked from (sx, sz). */
    private void candidate(Kind k, int bx, int bz, int sx, int sz) {
        candidates.add(new Station(k, bx, bz, sx, sz));
    }

    /**
     * Keeps {@code n} candidates spread over the map as the stations, and gives them the kinds of task in turn (the
     * station's block is put in place of the furniture, so any kind fits anywhere): every kind about as often.
     */
    private void pickStations(int n) {
        List<Station> pool = new ArrayList<>(candidates);
        java.util.Collections.shuffle(pool, r);
        List<Station> spots = new ArrayList<>();
        for (Station c : pool) {
            if (spots.size() >= n) break;
            boolean near = false;
            for (Station s : spots) if (Math.abs(s.bx() - c.bx()) + Math.abs(s.bz() - c.bz()) < 20) near = true;
            if (!near) spots.add(c);
        }
        for (Station c : pool) if (spots.size() < n && !spots.contains(c)) spots.add(c);
        List<Kind> kinds = new ArrayList<>();
        while (kinds.size() < spots.size()) {
            List<Kind> round = new ArrayList<>(List.of(Kind.values()));
            java.util.Collections.shuffle(round, r);
            kinds.addAll(round);
        }
        stations.clear();
        for (int i = 0; i < spots.size(); i++) {
            Station c = spots.get(i);
            stations.add(new Station(kinds.get(i), c.bx(), c.bz(), c.sx(), c.sz()));
        }
    }

    private void placeStation(Station s) {
        String f = face(s.sx() - s.bx(), s.sz() - s.bz());
        set(s.bx(), Y + 1, s.bz(), switch (s.kind()) {
            case ORDER -> "lectern[facing=" + f + "]";
            case WIRES -> "observer[facing=" + f + "]";
            case SORT, COUNT, LOCK -> s.kind().block.name().toLowerCase() + "[facing=" + f + "]";
            default -> s.kind().block.name().toLowerCase();
        });
        fill(s.bx(), Y + 2, s.bz(), s.bx(), Y + 3, s.bz(), "air");
        fill(s.sx(), Y + 1, s.sz(), s.sx(), Y + 3, s.sz(), "air");
    }

    private void police(int x, int z, float yaw) {
        policeX = x;
        policeZ = z;
        policeYaw = yaw;
    }

    /**
     * A sign with {@code text} (one colour tag, then words; "\n" starts a new line, long names are split) on the wall:
     * a real glowing wall sign in the block at (x, y, z), facing {@code yaw}. Built into the map (no floating text).
     */
    private void label(double x, double y, double z, float yaw, String text) {

        String facing = switch (Math.floorMod(Math.round(yaw / 90f), 4)) {
            case 0 -> "south";
            case 1 -> "west";
            case 2 -> "north";
            default -> "east";
        };
        sign((int) Math.floor(x), (int) Math.floor(y), (int) Math.floor(z), wood() + "_wall_sign[facing=" + facing + "]", text);
    }

    /** The wood of the map's signs. */
    private String wood() {
        return switch (def.key()) {
            case "village", "winter" -> "spruce";
            case "space" -> "warped";
            case "airport" -> "oak";
            default -> "birch";
        };
    }

    /** Puts a sign block and writes up to four glowing lines on its front. */
    private void sign(int x, int y, int z, String block, String text) {
        if (!building) return;
        Block b = world.getBlockAt(x, y, z);
        b.setBlockData(bd(block), false);
        if (!(b.getState() instanceof org.bukkit.block.Sign s)) return;
        var side = s.getSide(org.bukkit.block.sign.Side.FRONT);
        List<String> lines = signLines(text);
        for (int i = 0; i < lines.size() && i < 4; i++) side.line(i + (lines.size() <= 2 ? 1 : 0), eu.theredline.core.Text.mm(lines.get(i)));
        side.setGlowingText(true);
        s.setWaxed(true);
        s.update(true, false);
    }

    /** "<aqua>⚗ CHEMICKÁ LABORATOŘ" -> lines of at most 15 letters, each with the colour. */
    private static List<String> signLines(String text) {
        List<String> out = new ArrayList<>();
        for (String part : text.split("\n")) {
            java.util.regex.Matcher m = java.util.regex.Pattern.compile("^((?:<[^>]+>)*)(.*)$").matcher(part);
            m.find();
            String color = m.group(1).replaceAll("</?bold>", ""), words = m.group(2).replaceAll("<[^>]+>", "");
            StringBuilder line = new StringBuilder();
            for (String w : words.trim().split(" +")) {
                if (line.length() > 0 && line.length() + 1 + w.length() > 15) {
                    out.add(color + line);
                    line.setLength(0);
                }
                if (line.length() > 0) line.append(' ');
                line.append(w);
            }
            if (line.length() > 0) out.add(color + line);
        }
        return out;
    }

    // ---------------------------------------------------------------- indoor complexes (the lab, the station)

    /** The materials of an indoor map. */
    private record Pal(String floor, String floor2, String accent, String roomFloor, String wall, String base, String top, String ceiling, String light,
                       String outer, String window, String pane, boolean outerWindows, String frame, String lintel, String[] wings) {}

    /** Cells of the corridors right outside a door (kept free of benches and machines). */
    private final boolean[] doorway = new boolean[SIZE * SIZE];

    /** The grid of an indoor map: corridors 5 wide at these lines, blocks of rooms between them. */
    private static final int[] CORRIDORS = {-40, -14, 14, 40};
    private static final int[][] SPANS = {{-63, -43}, {-37, -17}, {-11, 11}, {17, 37}, {43, 63}};

    private final class Room {
        final String type;
        final int x1, z1, x2, z2;
        /** Doors: {x, z of the opening's middle on the wall, outward dx, dz}. */
        final List<int[]> doors = new ArrayList<>();

        Room(String type, int x1, int z1, int x2, int z2) {
            this.type = type;
            this.x1 = x1;
            this.z1 = z1;
            this.x2 = x2;
            this.z2 = z2;
        }

        int ix1() { return x1 + 1; }
        int ix2() { return x2 - 1; }
        int iz1() { return z1 + 1; }
        int iz2() { return z2 - 1; }
        int cx() { return (x1 + x2) / 2; }
        int cz() { return (z1 + z2) / 2; }

        /** Inside, and not in the way of a door. */
        boolean ok(int x, int z) {
            if (x < ix1() || x > ix2() || z < iz1() || z > iz2()) return false;
            for (int[] d : doors) if (Math.abs(x - d[0]) <= 2 && Math.abs(z - d[1]) <= 2) return false;
            return true;
        }
    }

    /**
     * A building of rooms: corridors, the outer wall, a ceiling with lights and 24 blocks of rooms around the middle
     * one (an atrium). {@code plan[row][column]} names each block's rooms: "a" one room, "a|b" north and south halves,
     * "a/b" west and east halves.
     */
    private void complex(Pal p, String[][] plan) {
        for (int x = -E; x <= E; x++)
            for (int z = -E; z <= E; z++) {
                set(x, Y, z, (Math.floorMod(x, 4) < 2) == (Math.floorMod(z, 4) < 2) ? p.floor() : p.floor2());
                set(x, Y - 1, z, "stone");
                boolean lamp = Math.floorMod(x, 4) == 2 && Math.floorMod(z, 4) == 2;
                set(x, Y + 6, z, lamp ? p.light() : p.ceiling());
            }
        // the stripe down the middle of every corridor
        for (int c : CORRIDORS)
            for (int k = -E + 1; k < E; k++) {
                set(c, Y, k, p.accent());
                set(k, Y, c, p.accent());
            }
        // the outer wall (windows to the outside on the station)
        for (int k = -E; k <= E; k++)
            for (int[] c : new int[][]{{k, -E}, {k, E}, {-E, k}, {E, k}}) {
                fill(c[0], Y + 1, c[1], c[0], Y + 5, c[1], p.outer());
                set(c[0], Y + 1, c[1], p.base());
                if (p.outerWindows() && Math.floorMod(k, 6) >= 1 && Math.floorMod(k, 6) <= 4 && Math.abs(k) < E - 1) fill(c[0], Y + 2, c[1], c[0], Y + 4, c[1], p.window());
            }
        for (int bz = 0; bz < 5; bz++)
            for (int bx = 0; bx < 5; bx++) {
                if (bx == 2 && bz == 2) continue;
                int x1 = SPANS[bx][0], x2 = SPANS[bx][1], z1 = SPANS[bz][0], z2 = SPANS[bz][1];
                String s = plan[bz][bx];
                List<Room> rooms = new ArrayList<>();
                if (s.contains("|")) {
                    int mid = (z1 + z2) / 2;
                    rooms.add(new Room(s.split("\\|")[0], x1, z1, x2, mid));
                    rooms.add(new Room(s.split("\\|")[1], x1, mid, x2, z2));
                } else if (s.contains("/")) {
                    int mid = (x1 + x2) / 2;
                    rooms.add(new Room(s.split("/")[0], x1, z1, mid, z2));
                    rooms.add(new Room(s.split("/")[1], mid, z1, x2, z2));
                } else rooms.add(new Room(s, x1, z1, x2, z2));
                for (Room room : rooms) {
                    // doors on every side that faces a corridor (not the outer wall)
                    if (room.z1 == z1 && z1 > -63) room.doors.add(new int[]{room.cx(), room.z1, 0, -1});
                    if (room.z2 == z2 && z2 < 63) room.doors.add(new int[]{room.cx(), room.z2, 0, 1});
                    if (room.x1 == x1 && x1 > -63) room.doors.add(new int[]{room.x1, room.cz(), -1, 0});
                    if (room.x2 == x2 && x2 < 63) room.doors.add(new int[]{room.x2, room.cz(), 1, 0});
                }
                // the two halves of a block open into each other (both get the door, the second one's walls would shut it)
                if (rooms.size() == 2) {
                    Room a = rooms.get(0), b = rooms.get(1);
                    if (s.contains("|")) {
                        a.doors.add(new int[]{a.cx() + 5, a.z2, 0, 1, 1});
                        b.doors.add(new int[]{a.cx() + 5, a.z2, 0, -1, 1});
                    } else {
                        a.doors.add(new int[]{a.x2, a.cz() + 5, 1, 0, 1});
                        b.doors.add(new int[]{a.x2, a.cz() + 5, -1, 0, 1});
                    }
                }
                for (Room room : rooms) shell(p, room);
                for (Room room : rooms) furnish(p, room);
            }
        corridors(p);
    }

    /**
     * Life in the corridors: pipes under the ceiling along both walls and, against the walls every few metres,
     * benches, plants, drink machines, water coolers, bins and info points (never in front of a door); fire
     * extinguishers hang on the walls between them.
     */
    private void corridors(Pal p) {
        String pipe = def.key().equals("lab") ? "waxed_cut_copper_slab[type=top]" : "polished_andesite_slab[type=top]";
        int n = 0;
        for (int c : CORRIDORS)
            for (int side : new int[]{-2, 2})
                for (boolean alongZ : new boolean[]{true, false}) {
                    int line = c + side, out = Integer.signum(side);
                    for (int k = -E + 2; k <= E - 2; k++) {
                        if (crossing(k) || Math.abs(line) <= 12 && Math.abs(k) <= 13) continue;
                        int x = alongZ ? line : k, z = alongZ ? k : line;
                        set(x, Y + 5, z, pipe);
                        if (Math.floorMod(k + c * 3 + side, 8) != 0 || nearDoor(line, k, alongZ, 2)) continue;
                        int ix = alongZ ? line - out : k, iz = alongZ ? k : line - out;   // one step into the corridor
                        int wx = alongZ ? line + out : k, wz = alongZ ? k : line + out;   // the wall behind
                        String toWall = alongZ ? face(out, 0) : face(0, out);
                        switch (n++ % 8) {
                            case 0 -> {
                                if (nearDoor(line, k + 1, alongZ, 0) || crossing(k + 1)) break;
                                set(x, Y + 1, z, "quartz_stairs[facing=" + toWall + "]");
                                set(alongZ ? x : x + 1, Y + 1, alongZ ? z + 1 : z, "quartz_stairs[facing=" + toWall + "]");
                            }
                            case 1 -> furniture(x, z, "spy_plant", yawTo(ix - x, iz - z), null);
                            case 2 -> {
                                if (furniture(x, z, "spy_vending", yawTo(ix - x, iz - z), null)) spot(ix, iz, x, z);
                            }
                            case 3 -> {
                                if (furniture(x, z, "spy_cooler", yawTo(ix - x, iz - z), null)) spot(ix, iz, x, z);
                            }
                            case 4, 6 -> furniture(x, z, "spy_bin", yawTo(ix - x, iz - z), null);
                            case 7 -> {
                                if (furniture(x, z, def.key().equals("airport") ? "spy_luggage" : "spy_lamp", yawTo(ix - x, iz - z), null)) spot(ix, iz, x, z);
                            }
                            default -> {
                                set(x, Y + 1, z, "polished_blackstone");
                                set(x, Y + 2, z, alongZ ? "light_blue_stained_glass_pane[north=true,south=true]" : "light_blue_stained_glass_pane[east=true,west=true]");
                                spot(ix, iz, x, z);
                            }
                        }
                        // on the wall a little further on: a fire extinguisher, a clock, a noticeboard or a screen
                        int fk = k + 4;
                        if (fk <= E - 2 && !crossing(fk) && !nearDoor(line, fk, alongZ, 8)) {
                            String[] hang = {"spy_extinguisher", "spy_screen", "spy_clock", "spy_notice"};
                            onWall(alongZ ? line : fk, Y + 2, alongZ ? fk : line, hang[n % 4], yawTo(ix - x, iz - z));
                        }
                    }
                }
    }

    /** Where another corridor crosses (props and pipes stop there). */
    private static boolean crossing(int k) {
        for (int c : CORRIDORS) if (Math.abs(k - c) <= 3) return true;
        return false;
    }

    /** A door within {@code range} of the corridor edge cell at k (its windows reach 7 further). */
    private boolean nearDoor(int line, int k, boolean alongZ, int range) {
        for (int d = -range; d <= range; d++) {
            int x = alongZ ? line : k + d, z = alongZ ? k + d : line;
            if (in(x, z) && doorway[idx(x, z)]) return true;
        }
        return false;
    }

    /** A room's walls, floor, doors and the windows next to its doors. */
    private void shell(Pal p, Room room) {
        for (int x = room.ix1(); x <= room.ix2(); x++)
            for (int z = room.iz1(); z <= room.iz2(); z++) set(x, Y, z, roomFloor(p, room.type, x, z));
        // the wing's colour runs along the foot of the walls (one colour per quarter of the map)
        String base = p.wings()[(room.cx() < 0 ? 0 : 1) + (room.cz() < 0 ? 0 : 2)];
        for (int x = room.x1; x <= room.x2; x++)
            for (int z = room.z1; z <= room.z2; z++) {
                if (x != room.x1 && x != room.x2 && z != room.z1 && z != room.z2) continue;
                set(x, Y + 1, z, base);
                fill(x, Y + 2, z, x, Y + 4, z, p.wall());
                set(x, Y + 5, z, p.top());
            }
        for (int[] d : room.doors) {
            // d: the opening's middle on the wall, the outward direction (along x when d[2] != 0), 1 = between two rooms
            boolean wallAlongX = d[2] == 0;
            boolean inner = d.length > 4;
            for (int k = -1; k <= 1; k++) {
                int x = d[0] + (wallAlongX ? k : 0), z = d[1] + (wallAlongX ? 0 : k);
                fill(x, Y + 1, z, x, Y + 3, z, "air");
                set(x, Y, z, p.floor());
            }
            if (inner) continue;
            // a door frame and a lintel; the corridor in front of it stays clear
            for (int k : new int[]{-2, 2}) {
                int x = d[0] + (wallAlongX ? k : 0), z = d[1] + (wallAlongX ? 0 : k);
                fill(x, Y + 1, z, x, Y + 4, z, p.frame());
            }
            for (int k = -1; k <= 1; k++) set(d[0] + (wallAlongX ? k : 0), Y + 4, d[1] + (wallAlongX ? 0 : k), p.lintel());
            for (int k = -3; k <= 3; k++)
                for (int o = 1; o <= 2; o++) {
                    int x = d[0] + (wallAlongX ? k : d[2] * o), z = d[1] + (wallAlongX ? d[3] * o : k);
                    if (in(x, z)) doorway[idx(x, z)] = true;
                }
            // windows into the corridor on both sides of the door (not at the room's corners)
            String pane = p.pane() + (wallAlongX ? "[east=true,west=true]" : "[north=true,south=true]");
            for (int k = 4; k <= 7; k++)
                for (int s : new int[]{-1, 1}) {
                    int x = d[0] + (wallAlongX ? k * s : 0), z = d[1] + (wallAlongX ? 0 : k * s);
                    if (wallAlongX ? x <= room.x1 + 1 || x >= room.x2 - 1 : z <= room.z1 + 1 || z >= room.z2 - 1) continue;
                    fill(x, Y + 2, z, x, Y + 3, z, pane);
                }
            // the room's name over the door, on the corridor side
            label(d[0] + 0.5 + d[2] * 0.55, Y + 4.4, d[1] + 0.5 + d[3] * 0.55, yawTo(d[2], d[3]), roomName(room.type));
        }
        // light inside
        for (int x = room.ix1() + 1; x < room.ix2(); x += 4)
            for (int z = room.iz1() + 1; z < room.iz2(); z += 4) set(x, Y + 6, z, p.light());
    }

    private String roomFloor(Pal p, String type, int x, int z) {
        boolean checker = Math.floorMod(x + z, 2) == 0;
        return switch (type) {
            case "chem", "lab" -> checker ? "white_concrete" : "light_gray_concrete";
            case "bio", "greenhouse", "hydro" -> checker ? "moss_block" : "mossy_stone_bricks";
            case "server", "comms" -> Math.floorMod(x, 3) == 0 ? "cyan_terracotta" : "light_blue_terracotta";
            case "office", "conference", "archive" -> "dark_oak_planks";
            case "cafeteria", "mess" -> checker ? "white_terracotta" : "red_terracotta";
            case "storage", "cargo", "docking" -> "polished_andesite";
            case "reactor", "engine" -> (Math.floorMod(x - z, 4) < 2) ? "yellow_concrete" : "black_concrete";
            case "robotics", "gym" -> "gray_concrete";
            case "medical", "medbay" -> checker ? "white_concrete" : "light_blue_concrete";
            case "lounge", "observation", "crew" -> checker ? "light_gray_wool" : "gray_wool";
            case "containment" -> "polished_deepslate";
            case "bridge" -> "polished_blackstone_bricks";
            case "detention", "brig" -> "polished_andesite";
            case "gate" -> checker ? "light_blue_wool" : "cyan_wool";
            case "checkin", "security" -> checker ? "polished_diorite" : "white_concrete";
            case "baggage" -> "smooth_stone";
            case "hangar" -> Math.floorMod(x, 7) == 0 || Math.floorMod(z, 7) == 0 ? "yellow_concrete" : "gray_concrete";
            case "shop" -> checker ? "birch_planks" : "stripped_birch_log[axis=x]";
            case "control" -> "polished_blackstone_bricks";
            default -> p.roomFloor();
        };
    }

    private static String roomName(String type) {
        return switch (type) {
            case "chem" -> "<aqua>⚗ CHEMICKÁ LABORATOŘ";
            case "lab" -> "<aqua>⚗ LABORATOŘ";
            case "bio" -> "<green>☘ BIOLOGIE";
            case "greenhouse" -> "<green>☘ SKLENÍK";
            case "hydro" -> "<green>☘ HYDROPONIE";
            case "server" -> "<blue>▤ SERVEROVNA";
            case "comms" -> "<blue>▤ SPOJOVACÍ CENTRUM";
            case "office" -> "<gray>✎ KANCELÁŘE";
            case "conference" -> "<gray>✎ ZASEDAČKA";
            case "archive" -> "<gold>✎ ARCHIV";
            case "cafeteria" -> "<gold>☕ JÍDELNA";
            case "mess" -> "<gold>☕ JÍDELNA POSÁDKY";
            case "storage" -> "<gray>▣ SKLAD";
            case "cargo" -> "<gray>▣ NÁKLADOVÝ PROSTOR";
            case "reactor" -> "<yellow>☢ REAKTOR";
            case "engine" -> "<yellow>☢ STROJOVNA";
            case "robotics" -> "<white>⚙ ROBOTIKA";
            case "gym" -> "<white>⚙ POSILOVNA";
            case "medical" -> "<red>✚ OŠETŘOVNA";
            case "medbay" -> "<red>✚ ZDRAVOTNÍ MODUL";
            case "lounge" -> "<light_purple>☺ ODPOČÍVÁRNA";
            case "observation" -> "<light_purple>✦ VYHLÍDKA";
            case "crew" -> "<light_purple>☾ KAJUTY";
            case "containment" -> "<red>⚠ IZOLACE";
            case "bridge" -> "<aqua>✦ MŮSTEK";
            case "docking" -> "<aqua>➹ DOK";
            case "gate" -> "<aqua>➹ ODLETOVÁ BRÁNA";
            case "checkin" -> "<yellow>✎ ODBAVENÍ";
            case "security" -> "<red>⚠ KONTROLA";
            case "baggage" -> "<gold>▣ VÝDEJ ZAVAZADEL";
            case "hangar" -> "<gray>⚙ HANGÁR";
            case "shop" -> "<light_purple>★ DUTY FREE";
            case "control" -> "<green>✦ ŘÍZENÍ LETŮ";
            case "detention" -> "<blue>⚑ OCHRANKA";
            case "brig" -> "<blue>⚑ BEZPEČNOST";
            default -> "<gray>" + type.toUpperCase();
        };
    }

    // ---------------------------------------------------------------- furniture

    /** One piece of furniture at feet height (and what stands on it), with a work spot in front. */
    private void piece(Room room, int x, int z, String block, String onTop, int fx, int fz, Kind kind) {
        piece(room, x, z, block, onTop, null, fx, fz, kind);
    }

    /** The same, three blocks high when {@code above} is set (fume hoods, racks, tall shelves). */
    private void piece(Room room, int x, int z, String block, String onTop, String above, int fx, int fz, Kind kind) {
        if (block == null || !room.ok(x, z) || !free(x, z)) return;
        float yaw = yawTo(fx, fz);
        boolean model = block.startsWith("@");
        // "@id" is a SpyModels piece: on the floor in place of the block, or standing on the counter
        if (model) {
            if (!furniture(x, z, block.substring(1), yaw, room)) return;
        } else set(x, Y + 1, z, block);
        if (onTop != null) {
            if (onTop.startsWith("@")) onCounter(x, z, onTop.substring(1), yaw);
            else set(x, Y + 2, z, onTop);
        }
        if (above != null) set(x, Y + 3, z, above);
        int sx = x + fx, sz = z + fz;
        if (room.ok(sx, sz) || inside(room, sx, sz)) {
            if (r.nextInt(3) == 0) spot(sx, sz, x, z);
            if (kind != null && !model && r.nextInt(4) == 0) candidate(kind, x, z, sx, sz);
        }
    }

    private static boolean inside(Room room, int x, int z) {
        return x >= room.ix1() && x <= room.ix2() && z >= room.iz1() && z <= room.iz2();
    }

    /** Furniture all along the inside of the walls (not in front of doors); {@code look} gives each piece. */
    private void alongWalls(Room room, java.util.function.IntFunction<String[]> look, Kind kind) {
        int i = 0;
        for (int x = room.ix1() + 1; x < room.ix2(); x++) {
            String[] a = look.apply(i++);
            piece(room, x, room.iz1(), a[0], a[1], a.length > 2 ? a[2] : null, 0, 1, kind);
            a = look.apply(i++);
            piece(room, x, room.iz2(), a[0], a[1], a.length > 2 ? a[2] : null, 0, -1, kind);
        }
        for (int z = room.iz1() + 1; z < room.iz2(); z++) {
            String[] a = look.apply(i++);
            piece(room, room.ix1(), z, a[0], a[1], a.length > 2 ? a[2] : null, 1, 0, kind);
            a = look.apply(i++);
            piece(room, room.ix2(), z, a[0], a[1], a.length > 2 ? a[2] : null, -1, 0, kind);
        }
    }

    /** Islands in the middle of a room: rows of {@code len} with aisles of 2 between them. */
    private void islands(Room room, int len, java.util.function.IntFunction<String[]> look, Kind kind) {
        int w = room.ix2() - room.ix1() + 1, d = room.iz2() - room.iz1() + 1;
        boolean alongX = w >= d;
        int a1 = (alongX ? room.iz1() : room.ix1()) + 3, a2 = (alongX ? room.iz2() : room.ix2()) - 3;
        int b1 = (alongX ? room.ix1() : room.iz1()) + 3, b2 = (alongX ? room.ix2() : room.iz2()) - 3;
        int i = 0;
        for (int a = a1; a <= a2; a += 3)
            for (int b = b1; b + len - 1 <= b2; b += len + 2)
                for (int k = 0; k < len; k++) {
                    String[] l = look.apply(i++);
                    int x = alongX ? b + k : a, z = alongX ? a : b + k;
                    piece(room, x, z, l[0], l[1], l.length > 2 ? l[2] : null, alongX ? 0 : 1, alongX ? 1 : 0, kind);
                }
    }

    private void furnish(Pal p, Room room) {
        switch (room.type) {
            case "chem", "lab" -> {
                // benches with flasks and microscopes, sinks, fume hoods (glass under a hood), cabinets, a whiteboard
                alongWalls(room, i -> switch (i % 8) {
                    case 0 -> new String[]{"iron_block", "glass", "iron_trapdoor[half=top,open=false]"};
                    case 1 -> new String[]{"white_concrete", "@spy_flasks"};
                    case 2 -> new String[]{"water_cauldron[level=3]", null};
                    case 3 -> new String[]{"white_concrete", "@spy_microscope"};
                    case 4 -> new String[]{"@spy_cabinet", null};
                    case 5 -> new String[]{"smooth_quartz", "brewing_stand"};
                    case 6 -> new String[]{"white_concrete", "decorated_pot"};
                    default -> new String[]{"@spy_board", null};
                }, Kind.MEMORY);
                islands(room, 4, i -> new String[]{"smooth_quartz", i % 4 == 0 ? "@spy_microscope" : i % 4 == 2 ? "@spy_flasks" : i % 4 == 1 ? "brewing_stand" : null}, Kind.ORDER);
            }
            case "bio" -> {
                alongWalls(room, i -> i % 4 == 3 ? new String[]{i % 8 == 3 ? "@spy_plant" : "@spy_tank", null}
                        : new String[]{"prismarine_bricks", i % 2 == 0 ? "light_blue_stained_glass" : "sea_lantern", i % 2 == 0 ? "light_blue_stained_glass" : null}, Kind.MEMORY);
                islands(room, 3, i -> new String[]{"smooth_quartz", i % 3 == 1 ? "@spy_microscope" : i % 3 == 0 ? "@spy_flasks" : "slime_block"}, Kind.ORDER);
            }
            case "greenhouse", "hydro" -> {
                for (int x = room.ix1(); x <= room.ix2(); x++)
                    for (int z = room.iz1(); z <= room.iz2(); z++) set(x, Y + 6, z, "glass");
                if (room.type.equals("hydro")) for (int x = room.ix1() + 2; x < room.ix2(); x += 4) for (int z = room.iz1() + 2; z < room.iz2(); z += 4) set(x, Y + 6, z, "glowstone");
                islands(room, 5, i -> new String[]{room.type.equals("hydro") ? "light_gray_concrete" : "rooted_dirt",
                        pick("azalea", "flowering_azalea", "fern", "sweet_berry_bush[age=3]", "potted_cactus")}, Kind.MEMORY);
                alongWalls(room, i -> i % 3 == 0 ? new String[]{"@spy_plant", null} : new String[]{"mud_bricks", i % 2 == 0 ? "moss_block" : "flowering_azalea_leaves[persistent=true]"}, Kind.MEMORY);
            }
            case "server", "comms" -> {
                // rows of tall racks, consoles and cable trays along the walls
                islands(room, 5, i -> new String[]{"@spy_rack", null}, null);
                alongWalls(room, i -> i % 3 == 0 ? new String[]{"@spy_console", null}
                        : new String[]{"black_concrete", i % 2 == 0 ? "verdant_froglight" : "polished_deepslate", "iron_bars"}, Kind.WIRES);
            }
            case "office" -> {
                islands(room, 2, i -> new String[]{"@spy_desk", null}, null);
                corner(room, "spy_lamp");
                alongWalls(room, i -> switch (i % 7) {
                    case 5 -> new String[]{"dark_oak_planks", "@spy_printer"};
                    case 6 -> new String[]{"dark_oak_planks", "@spy_coffee"};
                    case 0 -> new String[]{"@spy_cabinet", null};
                    case 1 -> new String[]{"bookshelf", "potted_oak_sapling"};
                    case 2 -> new String[]{"@spy_plant", null};
                    case 3 -> new String[]{"bookshelf", "bookshelf"};
                    default -> new String[]{"@spy_globe", null};
                }, Kind.CODE);
            }
            case "archive" -> {
                corner(room, "spy_lamp");
                islands(room, 5, i -> new String[]{"bookshelf", "bookshelf", "chiseled_bookshelf"}, Kind.ORDER);
                alongWalls(room, i -> i % 4 == 0 ? new String[]{"lectern", null} : i % 4 == 2 ? new String[]{"@spy_cabinet", null} : new String[]{"chiseled_bookshelf", "bookshelf"}, Kind.ORDER);
            }
            case "conference" -> {
                int cx = room.cx(), cz = room.cz();
                boolean alongX = room.ix2() - room.ix1() >= room.iz2() - room.iz1();
                for (int k = -4; k <= 4; k++) {
                    int x = cx + (alongX ? k : 0), z = cz + (alongX ? 0 : k);
                    piece(room, x, z, "dark_oak_slab[type=top]", k % 3 == 0 ? "potted_fern" : null, alongX ? 0 : 1, alongX ? 1 : 0, Kind.CODE);
                    if (k % 2 == 0) {
                        int ox = alongX ? 0 : 1, oz = alongX ? 1 : 0;
                        furniture(x + ox, z + oz, "spy_chair", yawTo(-ox, -oz), room);
                        furniture(x - ox, z - oz, "spy_chair", yawTo(ox, oz), room);
                    }
                }
                alongWalls(room, i -> i % 4 == 0 ? new String[]{"@spy_board", null} : i % 4 == 2 ? new String[]{"@spy_plant", null} : new String[]{"dark_oak_planks", "black_concrete"}, Kind.CODE);
            }
            case "cafeteria", "mess" -> {
                islands(room, 3, i -> new String[]{"@spy_table", null}, null);
                alongWalls(room, i -> switch (i % 6) {
                    case 0 -> new String[]{"@spy_vending", null};
                    case 1 -> new String[]{"@spy_cooler", null};
                    case 2 -> new String[]{"smoker[facing=north,lit=true]", null};
                    case 3 -> new String[]{"smooth_stone", "cake"};
                    case 4 -> new String[]{"barrel[facing=up]", null};
                    default -> new String[]{"smooth_stone", i % 12 == 5 ? "@spy_coffee" : "@spy_apples"};
                }, Kind.CATCH);
            }
            case "gate" -> {
                // rows of seats, the boarding desk with a departures board at one end, screens on the walls
                int cx = room.cx();
                furniture(cx - 1, room.iz1() + 3, "spy_checkin", 180f, room);
                furniture(cx, room.iz1() + 3, "spy_checkin", 180f, room);
                furniture(cx + 4, room.iz1() + 3, "spy_departures", 0f, room);
                furniture(cx - 6, room.iz1() + 3, "spy_departures", 0f, room);
                for (int z = room.iz1() + 6; z <= room.iz2() - 2; z += 3)
                    for (int x = room.ix1() + 3; x <= room.ix2() - 3; x += 3) {
                        if (Math.abs(x + 0.5 - cx) < 2) continue; // the aisle
                        boolean back = Math.floorMod(z / 3, 2) == 0;
                        if (furniture(back ? x + 1 : x, z, "spy_seats", back ? 180f : 0f, room) && r.nextInt(3) == 0) spot(x, z + (back ? -1 : 1), x, z + (back ? -3 : 3));
                    }
                alongWalls(room, i -> switch (i % 6) {
                    case 0 -> new String[]{"@spy_plant", null};
                    case 1 -> new String[]{"@spy_luggage", null};
                    case 2 -> new String[]{"smooth_quartz", "@spy_coffee"};
                    case 3 -> new String[]{"@spy_vending", null};
                    case 4 -> new String[]{"smooth_quartz", "potted_blue_orchid"};
                    default -> new String[]{"@spy_bin", null};
                }, Kind.CATCH);
            }
            case "checkin" -> {
                // two lines of desks, the baggage belt behind each, queues in front
                int cz = room.cz(), k = 0;
                for (int s : new int[]{-1, 1})
                    for (int x = room.ix1() + 3; x <= room.ix2() - 3; x++) {
                        int z = cz + s * 3;
                        if (Math.floorMod(x - room.cx(), 7) == 3) continue; // a way through
                        if (k++ % 2 == 0) {
                            if (furniture(x, z, "spy_checkin", s > 0 ? 0f : 180f, room)) spot(x, z + s, x, z);
                        } else furniture(x, z, "spy_belt", 0f, room);
                        furniture(x, z - s, k % 3 == 0 ? "spy_belt_red" : k % 3 == 1 ? "spy_belt" : "spy_belt_brown", s > 0 ? 0f : 180f, room);
                    }
                for (int x = room.ix1() + 4; x <= room.ix2() - 4; x += 4) for (int s : new int[]{-7, 7}) furniture(x, cz + s, x % 8 == 0 ? "spy_trolley" : "spy_luggage", s > 0 ? 180f : 0f, room);
                alongWalls(room, i -> switch (i % 6) {
                    case 0 -> new String[]{"@spy_departures", null};
                    case 2 -> new String[]{"@spy_trolley", null};
                    case 3 -> new String[]{"smooth_quartz", "@spy_printer"};
                    case 5 -> new String[]{"smooth_quartz", "potted_fern"};
                    default -> new String[]{"@spy_plant", null};
                }, Kind.ORDER);
            }
            case "security" -> {
                // a row of X-ray belts and walk-through detectors between them
                int cx = room.cx(), cz = room.cz();
                for (int x = room.ix1() + 3; x + 3 <= room.ix2() - 1; x += 6) {
                    big(x, cz, "spy_xray", 0f, 1, 0, -1, 0, 0, 0, 1);
                    set(x, Y + 2, cz, "barrier");
                    big(x + 3, cz, "spy_detector", 0f, 2, -1, 0, 1, 0);
                }
                for (int x = cx - 6; x <= cx + 6; x += 4) furniture(x, cz + 5, "spy_desk", 0f, room);
                alongWalls(room, i -> switch (i % 5) {
                    case 0 -> new String[]{"@spy_console", null};
                    case 1 -> new String[]{"iron_block", "@spy_luggage"};
                    case 2 -> new String[]{"@spy_trolley", null};
                    case 3 -> new String[]{"@spy_cabinet", null};
                    default -> new String[]{"iron_block", "black_concrete"};
                }, Kind.WIRES);
            }
            case "baggage" -> {
                // two carousels: a loop of belts round a pillar with screens
                int cx = room.cx(), cz = room.cz();
                boolean halves = room.iz2() - room.iz1() < 14;
                int w = halves ? 2 : 5, i = 0;
                for (int side : halves ? new int[]{-5, 5} : new int[]{-5, 5})
                    for (int dx = -2; dx <= 2; dx++)
                        for (int dz = -w; dz <= w; dz++) {
                            int x = cx + side + dx, z = cz + dz;
                            if (Math.abs(dx) == 2 && Math.abs(dz) == w) continue;
                            if (Math.abs(dx) == 2 || Math.abs(dz) == w) {
                                float yaw = Math.abs(dx) == 2 ? yawTo(dx, 0) : yawTo(0, dz);
                                furniture(x, z, new String[]{"spy_belt_red", "spy_belt", "spy_belt_brown", "spy_belt"}[i++ % 4], yaw, room);
                                if (r.nextInt(4) == 0) spot(x + (Math.abs(dx) == 2 ? Integer.signum(dx) : 0), z + (Math.abs(dx) == 2 ? 0 : Integer.signum(dz)), x, z);
                            } else fill(x, Y + 1, z, x, Y + (dx == 0 && dz == 0 ? 5 : 1), z, dx == 0 && dz == 0 ? "black_concrete" : "light_gray_concrete");
                        }
                alongWalls(room, k -> switch (k % 5) {
                    case 0 -> new String[]{"@spy_trolley", null};
                    case 1 -> new String[]{"@spy_luggage", null};
                    case 2 -> new String[]{"iron_block", "@spy_luggage"};
                    case 3 -> new String[]{"@spy_crates", null};
                    default -> new String[]{"iron_block", "barrel[facing=up]"};
                }, Kind.SORT);
            }
            case "shop" -> {
                islands(room, 4, i -> i % 4 == 3 ? new String[]{"smooth_quartz", "@spy_perfume"} : new String[]{"@spy_shelf", null}, Kind.COUNT);
                alongWalls(room, i -> i % 4 == 0 ? new String[]{"smooth_quartz", "@spy_perfume"} : i % 4 == 2 ? new String[]{"chiseled_bookshelf", "glass"} : new String[]{"@spy_shelf", null}, Kind.COUNT);
                corner(room, "spy_lamp");
            }
            case "control" -> {
                // the tower: arcs of consoles under a big radar on the floor
                int cx = room.cx(), cz = room.cz();
                for (int dx = -4; dx <= 4; dx++)
                    for (int dz = -4; dz <= 4; dz++) {
                        double d = Math.sqrt(dx * dx + dz * dz);
                        if (d <= 4.2) set(cx + dx, Y, cz + dz, d < 0.5 || (int) d % 2 == 1 ? "lime_concrete" : dx == 0 || dz == 0 ? "lime_terracotta" : "green_terracotta");
                    }
                for (int k = -6; k <= 6; k += 2)
                    for (int s : new int[]{-6, 6}) {
                        piece(room, cx + k, cz + s, "@spy_console", null, 0, -Integer.signum(s), null);
                        furniture(cx + k, cz + s - Integer.signum(s), "spy_chair", s > 0 ? 0f : 180f, room);
                    }
                alongWalls(room, i -> i % 4 == 0 ? new String[]{"@spy_rack", null} : i % 4 == 2 ? new String[]{"@spy_board", null} : new String[]{"polished_blackstone", i % 2 == 0 ? "light_blue_stained_glass" : "lime_stained_glass"}, Kind.TUNE);
            }
            case "hangar" -> {
                smallPlane(room.cx(), room.cz());
                alongWalls(room, i -> switch (i % 6) {
                    case 0 -> new String[]{"@spy_crates", null};
                    case 1 -> new String[]{"smithing_table", null};
                    case 2 -> new String[]{"iron_block", "barrel[facing=up]"};
                    case 3 -> new String[]{"@spy_arm", null};
                    case 4 -> new String[]{"anvil[facing=north]", null};
                    default -> new String[]{"@spy_cabinet", null};
                }, Kind.FUSES);
            }
            case "storage", "cargo" -> {
                islands(room, 5, i -> i % 2 == 0 ? new String[]{"@spy_crates", null}
                        : new String[]{"barrel[facing=up]", i % 3 == 0 ? "chest[facing=south]" : "barrel[facing=up]", "spruce_slab"}, Kind.CODE);
                alongWalls(room, i -> i % 3 == 0 ? new String[]{"@spy_sacks", null} : new String[]{"dark_oak_planks", i % 2 == 0 ? "iron_trapdoor[half=bottom,open=false]" : "barrel[facing=up]"}, Kind.CODE);
            }
            case "reactor", "engine" -> {
                int cx = room.cx(), cz = room.cz();
                for (int dx = -2; dx <= 2; dx++)
                    for (int dz = -2; dz <= 2; dz++) {
                        boolean ring = Math.abs(dx) == 2 || Math.abs(dz) == 2;
                        if (Math.abs(dx) == 2 && Math.abs(dz) == 2) {
                            fill(cx + dx, Y + 1, cz + dz, cx + dx, Y + 5, cz + dz, "iron_block");
                            continue;
                        }
                        if (ring) continue;
                        set(cx + dx, Y + 1, cz + dz, "polished_deepslate");
                        fill(cx + dx, Y + 2, cz + dz, cx + dx, Y + 4, cz + dz, dx == 0 && dz == 0 ? "sea_lantern" : "cyan_stained_glass");
                        set(cx + dx, Y + 5, cz + dz, "iron_block");
                    }
                for (int[] c : new int[][]{{-2, 0}, {2, 0}, {0, -2}, {0, 2}}) set(cx + c[0], Y + 1, cz + c[1], "end_rod[facing=up]");
                alongWalls(room, i -> i % 2 == 0 ? new String[]{"@spy_console", null} : new String[]{"target", "lever[face=floor,facing=north]"}, Kind.WIRES);
            }
            case "robotics", "gym" -> {
                if (room.type.equals("gym")) {
                    // treadmills in rows, racks of weights, mats
                    int cx = room.cx(), cz = room.cz();
                    for (int x = cx - 6; x <= cx + 6; x += 3) {
                        if (furniture(x, cz - 6, "spy_treadmill", 0f, room)) spot(x, cz - 3, x, cz - 6);
                        if (furniture(x, cz + 6, "spy_treadmill", 180f, room)) spot(x, cz + 3, x, cz + 6);
                        if (furniture(x, cz, "spy_weights", x % 2 == 0 ? 0f : 180f, room)) spot(x, cz + (x % 2 == 0 ? 1 : -1), x, cz);
                    }
                } else islands(room, 3, i -> new String[]{i % 3 == 1 ? "smithing_table" : "iron_block", i % 3 == 1 ? null : "@spy_arm"}, Kind.WIRES);
                alongWalls(room, i -> i % 3 == 0 ? new String[]{"@spy_console", null} : new String[]{i % 3 == 1 ? "anvil[facing=north]" : "crafter[orientation=north_up]", null}, Kind.WIRES);
            }
            case "medical", "medbay" -> {
                boolean space = room.type.equals("medbay");
                alongWalls(room, i -> switch (i % 4) {
                    case 0 -> new String[]{space ? "@spy_cryopod" : "@spy_bed", null};
                    case 1 -> new String[]{"quartz_bricks", "brewing_stand"};
                    case 2 -> new String[]{"@spy_cabinet", null};
                    default -> new String[]{space ? "@spy_bed" : "@spy_plant", null};
                }, Kind.MEMORY);
                islands(room, 2, i -> new String[]{"white_concrete", i % 2 == 0 ? "potted_white_tulip" : "@spy_microscope"}, Kind.ORDER);
            }
            case "lounge", "observation" -> {
                if (room.type.equals("observation")) {
                    for (int x = room.cx() - 6; x <= room.cx() + 6; x += 6) if (furniture(x, room.cz(), "spy_telescope", 0f, room)) spot(x, room.cz() + 1, x, room.cz());
                } else furniture(room.cx() - 1, room.cz(), "spy_piano", 0f, room);
                corner(room, "spy_lamp");
                alongWalls(room, i -> switch (i % 5) {
                    case 0 -> new String[]{"@spy_sofa", null};
                    case 2 -> new String[]{"@spy_plant", null};
                    case 4 -> new String[]{"@spy_vending", null};
                    default -> new String[]{"spruce_slab[type=top]", i % 2 == 0 ? "potted_red_tulip" : null};
                }, Kind.CATCH);
                islands(room, 2, i -> new String[]{"spruce_slab[type=top]", i % 2 == 0 ? "potted_azure_bluet" : null}, Kind.CATCH);
            }
            case "crew" -> alongWalls(room, i -> i % 3 == 0 ? new String[]{"iron_block", "iron_trapdoor[half=top,open=false]"} : new String[]{"@spy_bunk", null}, Kind.CATCH);
            case "containment" -> {
                islands(room, 3, i -> new String[]{"@spy_tank", null}, null);
                alongWalls(room, i -> i % 3 == 0 ? new String[]{"@spy_console", null} : new String[]{"polished_deepslate", i % 2 == 0 ? "crying_obsidian" : "sculk"}, Kind.MEMORY);
            }
            case "bridge" -> {
                int cx = room.cx(), cz = room.cz();
                for (int k = -5; k <= 5; k++) {
                    piece(room, cx + k, room.iz1() + 2, k % 2 == 0 ? "@spy_console" : "polished_blackstone_slab[type=top]", k % 2 == 0 ? null : "light_blue_stained_glass_pane[east=true,west=true]", 0, 1, Kind.CATCH);
                    piece(room, cx + k, room.iz2() - 2, k % 2 == 0 ? "@spy_console" : "polished_blackstone_slab[type=top]", k % 2 == 0 ? null : "light_blue_stained_glass_pane[east=true,west=true]", 0, -1, Kind.CATCH);
                }
                furniture(cx, cz, "spy_chair", 180f, room);
                alongWalls(room, i -> new String[]{"polished_blackstone", i % 2 == 0 ? "light_blue_stained_glass" : "black_stained_glass"}, Kind.CATCH);
            }
            case "docking" -> {
                // a shuttle in the middle of the bay
                int cx = room.cx(), cz = room.cz();
                for (int dx = -6; dx <= 6; dx++)
                    for (int dz = -2; dz <= 2; dz++) {
                        if (Math.abs(dz) == 2 && Math.abs(dx) > 4) continue;
                        fill(cx + dx, Y + 1, cz + dz, cx + dx, Y + 3, cz + dz, Math.abs(dx) == 6 ? "gray_concrete" : "white_concrete");
                        if (dx >= 4 && Math.abs(dz) <= 1) set(cx + dx, Y + 3, cz + dz, "light_blue_stained_glass");
                        if (Math.abs(dz) <= 1 && Math.abs(dx) <= 4) set(cx + dx, Y + 4, cz + dz, "light_gray_concrete");
                    }
                set(cx - 7, Y + 2, cz, "orange_concrete");
                alongWalls(room, i -> i % 2 == 0 ? new String[]{"@spy_crates", null} : new String[]{"iron_block", "barrel[facing=up]"}, Kind.CODE);
            }
            case "detention", "brig" -> detention(room);
            default -> alongWalls(room, i -> new String[]{"smooth_stone", null}, Kind.CODE);
        }
    }

    /** The same piece in the four inner corners of a room, where it fits. */
    private void corner(Room room, String id) {
        for (int x : new int[]{room.ix1(), room.ix2()}) for (int z : new int[]{room.iz1(), room.iz2()}) furniture(x, z, id, x == room.ix1() ? -90f : 90f, room);
    }

    /** A small propeller plane standing in a hangar, its nose to the east. */
    private void smallPlane(int cx, int cz) {
        for (int dx = -6; dx <= 5; dx++) {
            fill(cx + dx, Y + 2, cz, cx + dx, Y + 3, cz, dx >= 1 && dx <= 2 ? "white_concrete" : dx == -1 ? "red_concrete" : "white_concrete");
            if (dx > -4) fill(cx + dx, Y + 2, cz - 1, cx + dx, Y + 2, cz + 1, dx > 3 ? "red_concrete" : "white_concrete");
        }
        fill(cx + 1, Y + 4, cz, cx + 2, Y + 4, cz, "light_blue_stained_glass");
        fill(cx, Y + 5, cz - 7, cx + 2, Y + 5, cz + 7, "red_concrete");              // the wing on top
        for (int s : new int[]{-7, 7}) fill(cx, Y + 5, cz + s, cx + 2, Y + 5, cz + s, "white_concrete");
        fill(cx - 6, Y + 3, cz - 2, cx - 5, Y + 3, cz + 2, "red_concrete");           // the tail
        fill(cx - 6, Y + 4, cz, cx - 6, Y + 5, cz, "red_concrete");
        set(cx + 6, Y + 2, cz, "gray_concrete");
        for (int s : new int[]{-1, 1}) set(cx + 6, Y + 2, cz + s, "end_rod[facing=" + (s < 0 ? "north" : "south") + "]");
        set(cx + 6, Y + 3, cz, "end_rod[facing=up]");
        set(cx + 2, Y + 1, cz - 1, "black_concrete");
        set(cx + 2, Y + 1, cz + 1, "black_concrete");
        set(cx - 6, Y + 1, cz, "black_concrete");
        fill(cx - 5, Y + 1, cz, cx + 5, Y + 1, cz, "barrier");                       // nobody crawls under it
        fill(cx - 3, Y + 1, cz - 1, cx + 1, Y + 1, cz - 1, "barrier");
        fill(cx - 3, Y + 1, cz + 1, cx + 1, Y + 1, cz + 1, "barrier");
    }

    /** The security office: two rows of desks with computers facing a wall of consoles, cabinets; the police start here. */
    private void detention(Room room) {
        int cx = room.cx(), cz = room.cz();
        boolean alongX = room.ix2() - room.ix1() >= room.iz2() - room.iz1();
        for (int row : new int[]{-3, 3})
            for (int k = -6; k <= 6; k += 2) {
                int x = cx + (alongX ? k : row), z = cz + (alongX ? row : k);
                furniture(x, z, "spy_desk", alongX ? yawTo(0, -Integer.signum(row)) : yawTo(-Integer.signum(row), 0), room);
            }
        alongWalls(room, i -> switch (i % 4) {
            case 0 -> new String[]{"@spy_console", null};
            case 1 -> new String[]{"@spy_cabinet", null};
            case 2 -> new String[]{"@spy_board", null};
            default -> new String[]{"@spy_plant", null};
        }, null);
        police(cx, cz, 180f);
    }

    /** The middle of an indoor map: a tall hall open to the corridors with a showpiece in the middle. */
    private void atrium(Pal p, String show) {
        int a = 12;
        for (int x = -a; x <= a; x++)
            for (int z = -a; z <= a; z++) {
                set(x, Y + 6, z, "air");
                double d = Math.sqrt(x * x + z * z);
                set(x, Y, z, d < 4 ? "polished_diorite" : ((int) d) % 3 == 0 ? p.accent() : p.floor());
                set(x, Y + 11, z, Math.floorMod(x, 4) == 0 || Math.floorMod(z, 4) == 0 ? "iron_block" : "glass");
                if (Math.abs(x) == a || Math.abs(z) == a) fill(x, Y + 7, z, x, Y + 10, z, Math.floorMod(x + z, 2) == 0 ? p.window() : "iron_block");
            }
        if (show.equals("plane")) {
            // the information desk under a passenger plane hanging from the glass roof
            for (int dx = -2; dx <= 2; dx++)
                for (int dz = -2; dz <= 2; dz++) {
                    int d = dx * dx + dz * dz;
                    if (d == 8 || d < 4) set(dx, Y + 1, dz, d == 8 ? "smooth_quartz" : "blue_concrete");
                    else set(dx, Y + 1, dz, "smooth_quartz");
                }
            fill(0, Y + 2, 0, 0, Y + 3, 0, "black_concrete");
            for (int[] c : new int[][]{{0, 1}, {0, -1}, {1, 0}, {-1, 0}}) onWall(c[0], Y + 2, c[1], "spy_screen", yawTo(c[0], c[1]));
            for (int[] c : new int[][]{{2, 0}, {-2, 0}}) onCounter(c[0], c[1], "spy_printer", yawTo(c[0], c[1]));
            for (int[] c : new int[][]{{0, 2}, {0, -2}}) onCounter(c[0], c[1], "spy_globe", yawTo(c[0], c[1]));
            fill(-6, Y + 8, 0, 6, Y + 8, 0, "white_concrete");
            fill(-5, Y + 8, -1, 5, Y + 8, 1, "white_concrete");
            fill(-6, Y + 9, 0, 5, Y + 9, 0, "white_concrete");
            set(6, Y + 9, 0, "light_blue_stained_glass");
            for (int k = 2; k <= 7; k++) for (int s : new int[]{-1, 1}) fill(-k / 2, Y + 8, k * s, 2 - k / 2, Y + 8, k * s, k >= 6 ? "red_concrete" : "light_gray_concrete");
            fill(-7, Y + 9, 0, -7, Y + 10, 0, "red_concrete");
            fill(-7, Y + 9, -2, -7, Y + 9, 2, "red_concrete");
            for (int s : new int[]{-3, 3}) set(1, Y + 7, s, "gray_concrete");
            for (int x : new int[]{-4, 3}) set(x, Y + 10, 0, "iron_chain[axis=y]");
        } else if (show.equals("helix")) {
            // the Helix: a DNA double strand around a glass column
            fill(0, Y + 1, 0, 0, Y + 10, 0, "glass");
            for (int y = 1; y <= 10; y++) {
                double ang = y * Math.PI / 4.5;
                int ax = (int) Math.round(Math.cos(ang) * 2), az = (int) Math.round(Math.sin(ang) * 2);
                set(ax, Y + y, az, "lime_concrete");
                set(-ax, Y + y, -az, "magenta_concrete");
                if (y % 2 == 0) {
                    set(ax / 2, Y + y, az / 2, "white_concrete");
                    set(-ax / 2, Y + y, -az / 2, "white_concrete");
                }
            }
            for (int dx = -3; dx <= 3; dx++) for (int dz = -3; dz <= 3; dz++) if (dx * dx + dz * dz <= 10 && dx * dx + dz * dz > 4) set(dx, Y + 1, dz, "smooth_quartz_slab");
        } else {
            // a hologram of the planet over a round console
            for (int dx = -2; dx <= 2; dx++) for (int dz = -2; dz <= 2; dz++) if (dx * dx + dz * dz <= 5) set(dx, Y + 1, dz, "polished_blackstone");
            for (int dx = -2; dx <= 2; dx++)
                for (int dy = -2; dy <= 2; dy++)
                    for (int dz = -2; dz <= 2; dz++)
                        if (dx * dx + dy * dy + dz * dz <= 5) set(dx, Y + 6 + dy, dz, dy > 0 ? "light_blue_stained_glass" : "cyan_stained_glass");
        }
        // planters with trees in the corners, benches round the middle
        for (int sx : new int[]{-8, 8})
            for (int sz : new int[]{-8, 8}) {
                for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) set(sx + dx, Y + 1, sz + dz, "mud_bricks");
                set(sx, Y + 1, sz, "moss_block");
                fill(sx, Y + 2, sz, sx, Y + 4, sz, "stripped_birch_log");
                for (int dx = -2; dx <= 2; dx++)
                    for (int dz = -2; dz <= 2; dz++)
                        for (int dy = 4; dy <= 6; dy++) if (dx * dx + dz * dz + (dy - 5) * (dy - 5) <= 5 && !(dx == 0 && dz == 0 && dy < 6)) set(sx + dx, Y + dy, sz + dz, "flowering_azalea_leaves[persistent=true]");
                spot(sx + (sx < 0 ? 2 : -2), sz, sx, sz);
            }
        for (int k = -1; k <= 1; k++) {
            set(k, Y + 1, -5, "quartz_stairs[facing=north]");
            set(k, Y + 1, 5, "quartz_stairs[facing=south]");
            set(-5, Y + 1, k, "quartz_stairs[facing=west]");
            set(5, Y + 1, k, "quartz_stairs[facing=east]");
        }
        for (int[] c : new int[][]{{0, -7}, {0, 7}, {-7, 0}, {7, 0}}) spot(c[0], c[1], 0, 0);
    }

    // ---------------------------------------------------------------- map 1: the lab

    private void lab() {
        Pal p = new Pal("light_gray_concrete", "smooth_stone", "cyan_terracotta", "white_concrete", "white_concrete", "light_gray_concrete", "smooth_quartz",
                "smooth_quartz", "sea_lantern", "white_concrete", "glass", "glass_pane", false, "quartz_pillar[axis=y]", "light_blue_stained_glass",
                new String[]{"cyan_terracotta", "lime_terracotta", "orange_terracotta", "purple_terracotta"});
        complex(p, new String[][]{
                {"storage", "chem|office", "greenhouse", "server", "reactor"},
                {"office|office", "bio", "cafeteria", "chem", "robotics"},
                {"conference|medical", "chem", "", "detention", "server|storage"},
                {"robotics", "containment", "archive", "office/office", "bio"},
                {"reactor", "storage|office", "lounge", "greenhouse", "chem|medical"}});
        atrium(p, "helix");
    }

    // ---------------------------------------------------------------- map 4: the airport

    private void airport() {
        Pal p = new Pal("white_concrete", "light_gray_concrete", "yellow_concrete", "white_concrete", "smooth_quartz", "light_gray_concrete", "white_concrete",
                "smooth_quartz", "pearlescent_froglight", "quartz_bricks", "light_blue_stained_glass", "glass_pane", true, "quartz_pillar[axis=y]", "blue_stained_glass",
                new String[]{"blue_concrete", "red_concrete", "orange_concrete", "cyan_concrete"});
        complex(p, new String[][]{
                {"baggage", "checkin", "hangar", "checkin", "storage|baggage"},
                {"office|office", "shop", "cafeteria", "security", "gate"},
                {"conference|medical", "security", "", "detention", "lounge|office"},
                {"gate", "lounge", "control", "shop", "gate"},
                {"hangar", "gate", "gate", "baggage", "storage|cafeteria"}});
        atrium(p, "plane");
        if (!building) return;
        // outside the windows: grass, the runway in the south, the apron with planes
        int o = 118;
        for (int x = -o; x <= o; x++)
            for (int z = -o; z <= o; z++) {
                if (Math.abs(x) <= E && Math.abs(z) <= E) continue;
                boolean apron = Math.abs(x) <= 90 && Math.abs(z) <= 90, runway = z >= 100 && z <= 112;
                String s = runway ? (z == 106 && Math.floorMod(x, 10) < 5 || z == 101 || z == 111 ? "white_concrete" : "gray_concrete")
                        : apron ? (Math.floorMod(x, 24) == 0 && z > 0 || Math.abs(z) == 90 || Math.abs(x) == 90 ? "yellow_concrete" : "light_gray_concrete") : "grass_block";
                world.getBlockAt(x, Y, z).setBlockData(bd(s), false);
            }
        airliner(-36, 80, "red_concrete");
        airliner(12, 80, "blue_concrete");
        airliner(54, 80, "orange_concrete");
        airliner(-30, -80, "cyan_concrete");
        airliner(24, -80, "red_concrete");
    }

    /** A block outside the grid (never walked on). */
    private void far(int x, int y, int z, String s) {
        if (building) world.getBlockAt(x, y, z).setBlockData(bd(s), false);
    }

    /** A passenger plane on the apron, 33 blocks long, its nose to the east. */
    private void airliner(int cx, int cz, String tail) {
        for (int dx = -16; dx <= 16; dx++) {
            double rad = dx > 12 ? 2.6 - (dx - 12) * 0.45 : dx < -9 ? 2.6 - (-9 - dx) * 0.27 : 2.6;
            for (int dy = -3; dy <= 3; dy++)
                for (int dz = -3; dz <= 3; dz++) {
                    if (dy * dy + dz * dz > rad * rad) continue;
                    boolean skin = Math.abs(dz) >= 2 && dy == 1 && dx > -11 && dx < 11 && Math.floorMod(dx, 2) == 0;
                    far(cx + dx, Y + 5 + dy, cz + dz, dx >= 13 && dy >= 1 ? "light_blue_stained_glass" : skin ? "light_blue_stained_glass" : dy == 0 && Math.abs(dz) >= 2 ? tail : dy < -1 ? "light_gray_concrete" : "white_concrete");
                }
        }
        for (int k = 3; k <= 9; k++)
            for (int s : new int[]{-1, 1}) {
                for (int w = 0; w < 5 - k / 3; w++) far(cx + 3 - k / 2 - w, Y + 4, cz + k * s, "light_gray_concrete");
                if (k == 5) for (int e = 0; e < 4; e++) far(cx + 2 - e, Y + 3, cz + k * s, e == 0 ? "black_concrete" : tail);
                if (k <= 6) far(cx - 14 - k / 4, Y + 6, cz + k * s, tail);
            }
        for (int h = 1; h <= 5; h++) for (int w = 0; w < 4 - h / 2; w++) far(cx - 16 + w, Y + 6 + h, cz, tail);
        for (int[] g : new int[][]{{12, 0}, {-1, -2}, {-1, 2}}) for (int y = 1; y <= 2; y++) far(cx + g[0], Y + y, cz + g[1], y == 1 ? "black_concrete" : "gray_concrete");
    }

    // ---------------------------------------------------------------- map 5: the winter town

    /** Rectangles with a building on them (trees and snowmen keep away). */
    private final List<int[]> built = new ArrayList<>();

    private boolean nearBuilt(int x, int z, int gap) {
        for (int[] b : built) if (x >= b[0] - gap && x <= b[2] + gap && z >= b[1] - gap && z <= b[3] + gap) return true;
        return false;
    }

    private static boolean winterRoad(int x, int z, int gap) {
        double d = Math.sqrt(x * x + z * z);
        return Math.abs(x) <= 2 + gap || Math.abs(z) <= 2 + gap || Math.abs(d - 40) <= 1.6 + gap || d <= 17 + gap;
    }

    private void home(int x1, int z1, int x2, int z2, char door, String kind) {
        built.add(new int[]{x1, z1, x2, z2});
        cottage(x1, z1, x2, z2, door, kind);
    }

    private void winter() {

        // snow, four avenues, a round square and a ring street
        for (int x = -E; x <= E; x++)
            for (int z = -E; z <= E; z++) {
                set(x, Y - 1, z, "dirt");
                double d = Math.sqrt(x * x + z * z);
                boolean ring = Math.abs(d - 16) < 0.8 || Math.abs(d - 8) < 0.7;
                set(x, Y, z, d <= 17 ? (ring ? "red_nether_bricks" : pick("stone_bricks", "polished_andesite", "stone_bricks", "stone", "snow_block"))
                        : winterRoad(x, z, 0) ? pick("andesite", "stone_bricks", "cobblestone", "snow_block", "polished_andesite") : "snow_block");
            }
        // the town wall with snow on top
        for (int k = -E; k <= E; k++)
            for (int[] c : new int[][]{{k, -E}, {k, E}, {-E, k}, {E, k}}) {
                fill(c[0], Y + 1, c[1], c[0], Y + 5, c[1], Math.floorMod(k, 8) == 0 ? "polished_deepslate" : "stone_bricks");
                set(c[0], Y + 6, c[1], Math.floorMod(k, 8) == 0 ? "lantern[hanging=false]" : "snow_block");
            }
        bigTree();
        // the market round the tree
        String[] cols = {"red", "green", "red", "green"};
        int[][] st = {{-9, -10, 0, 1}, {9, -10, 0, 1}, {-9, 10, 0, -1}, {9, 10, 0, -1}};
        for (int i = 0; i < st.length; i++) stall(st[i][0], st[i][1], st[i][2], st[i][3], cols[i]);
        big(-12, 0, "spy_sleigh", -90f, 1, 0, 0, 1, 0, -1, 0, 0, 1, 1, 1, -1, 1, 0, -1, 1, -1, -1, -1);
        for (int[] c : new int[][]{{4, -15}, {-4, -15}, {4, 15}, {-4, 15}, {15, 4}, {15, -4}, {-15, 4}, {-15, -4}}) furniture(c[0], c[1], "spy_candy", yawTo(-Integer.signum(c[0]), 0), null);
        furniture(11, 1, "spy_bench", 90f, null);
        furniture(-6, 12, "spy_mailbox", 180f, null);
        furniture(6, -13, "spy_signpost", 0f, null);
        furniture(5, 12, "spy_bin", 180f, null);

        // the police on the square, shops round it
        built.add(new int[]{21, 5, 33, 17});
        jailhouse(21, 5, 33, 17);
        home(16, -27, 27, -16, 'W', "bakery");
        home(-27, -27, -16, -16, 'E', "toys");
        home(-27, 16, -16, 27, 'E', "cafe");
        home(14, 20, 25, 31, 'W', "post");
        home(5, -33, 14, -21, 'W', "home");
        home(-14, -33, -5, -21, 'E', "home");
        home(-14, 21, -5, 33, 'E', "home");
        home(21, -14, 33, -5, 'S', "home");
        home(-33, -14, -21, -5, 'S', "home");
        home(-33, 5, -21, 14, 'N', "home");
        // beyond the ring street
        home(5, -61, 20, -46, 'W', "hotel");
        home(-20, -61, -5, -46, 'E', "library");
        home(44, -60, 60, -45, 'S', "workshop");
        home(46, -36, 58, -25, 'W', "home");
        home(46, -17, 58, -5, 'S', "home");
        home(46, 5, 58, 17, 'N', "home");
        home(46, 24, 58, 35, 'W', "home");
        home(45, 42, 58, 52, 'W', "home");
        home(-58, -36, -46, -25, 'E', "home");
        home(-58, -17, -46, -5, 'S', "home");
        home(-58, 5, -46, 17, 'N', "home");
        home(25, -58, 37, -46, 'S', "home");
        home(-37, -58, -25, -46, 'S', "home");
        home(5, 44, 18, 53, 'W', "home");
        rink(-52, -52, 9);
        railway();
        // a bonfire among the trees in the south-west
        int fx = -47, fz = 34;
        for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) set(fx + dx, Y + 1, fz + dz, dx == 0 && dz == 0 ? "campfire[lit=true,signal_fire=true,facing=north]" : "cobblestone_slab[type=bottom]");
        for (int[] c : new int[][]{{fx - 1, fz - 4, 0}, {fx + 1, fz + 4, 180}}) furniture(c[0], c[1], "spy_bench", c[2], null);
        for (int[] c : new int[][]{{0, -3}, {0, 3}, {-3, 0}, {3, 0}}) spot(fx + c[0], fz + c[1], fx, fz);
        candidate(Kind.CATCH, fx + 4, fz, fx + 3, fz);
        built.add(new int[]{fx - 4, fz - 4, fx + 4, fz + 4});
        // lamps along the streets
        for (int k = -58; k <= 50; k += 8)
            for (int s : new int[]{-1, 1}) {
                if (Math.abs(k) <= 18 || Math.abs(Math.abs(k) - 40) <= 3) continue;
                if (free(3 * s, k) && !nearBuilt(3 * s, k, 0)) lamp(3 * s, k);
                if (free(k, 3 * s) && !nearBuilt(k, 3 * s, 0)) lamp(k, 3 * s);
            }
        for (int a = 0; a < 16; a++) {
            double t = Math.PI * 2 * (a + 0.5) / 16;
            int x = (int) Math.round(Math.cos(t) * 43), z = (int) Math.round(Math.sin(t) * 43);
            if (free(x, z) && !nearBuilt(x, z, 1)) lamp(x, z);
        }
        // spruces, snowmen, sleds and piles of presents in the gardens
        for (int i = 0; i < 1200; i++) {
            int x = r.nextInt(121) - 60, z = r.nextInt(111) - 60, h = 6 + r.nextInt(5), what = r.nextInt(10);
            if (winterRoad(x, z, 2) || nearBuilt(x, z, 3)) continue;
            built.add(new int[]{x, z, x, z});
            if (what < 6) fir(x, z, h);
            else furniture(x, z, what < 8 ? "spy_snowman" : what == 8 ? "spy_sled" : "spy_xmastree", 90f * r.nextInt(4), null);
        }
        for (int i = 0; i < 400; i++) {
            int x = r.nextInt(121) - 60, z = r.nextInt(111) - 60;
            if (!winterRoad(x, z, 1) && !nearBuilt(x, z, 1)) set(x, Y + 1, z, "snow[layers=1]");
        }
    }

    /** The town's Christmas tree in the middle of the square: 19 blocks tall, lit and decorated, presents round it. */
    private void bigTree() {
        for (int dx = -3; dx <= 3; dx++) for (int dz = -3; dz <= 3; dz++) if (dx * dx + dz * dz <= 10) set(dx, Y + 1, dz, dx * dx + dz * dz > 4 ? "red_nether_brick_slab[type=bottom]" : "snow_block");
        fill(0, Y + 1, 0, 0, Y + 18, 0, "spruce_log[axis=y]");
        String[] balls = {"red_concrete", "gold_block", "shroomlight", "light_blue_concrete", "ochre_froglight", "magenta_concrete", "sea_lantern"};
        for (int y = 4; y <= 19; y++) {
            // three tiers, each a cone
            int in = Math.floorMod(y - 4, 5);
            double rad = Math.max(0.9, 5.2 - (y - 4) / 5 * 1.3 - in * 0.75);
            for (int dx = -5; dx <= 5; dx++)
                for (int dz = -5; dz <= 5; dz++) {
                    double d = Math.sqrt(dx * dx + dz * dz);
                    if (d > rad || dx == 0 && dz == 0 && y <= 18) continue;
                    boolean rim = d > rad - 1;
                    int h = Math.floorMod(dx * 31 + dz * 17 + y * 7, 9);
                    set(dx, Y + y, dz, rim && h == 0 ? balls[Math.floorMod(dx + dz * 3 + y, balls.length)] : "spruce_leaves[persistent=true]");
                }
        }
        set(0, Y + 20, 0, "glowstone");
        for (String f : new String[]{"east", "west", "north", "south", "up"})
            set(f.equals("east") ? 1 : f.equals("west") ? -1 : 0, Y + (f.equals("up") ? 21 : 20), f.equals("south") ? 1 : f.equals("north") ? -1 : 0, "end_rod[facing=" + f + "]");
        int i = 0;
        for (int[] c : new int[][]{{4, 2}, {2, 4}, {-4, 2}, {-2, 4}, {4, -2}, {2, -4}, {-4, -2}, {-2, -4}}) furniture(c[0], c[1], i++ % 4 == 3 ? "spy_horse" : "spy_gifts", c[0] > 0 ? -90f : 90f, null);
        for (int[] c : new int[][]{{0, -6}, {0, 6}, {-6, 0}, {6, 0}, {5, 5}, {-5, -5}}) spot(c[0], c[1], 0, 0);
    }

    /** A spruce with snow on its top. */
    private void fir(int x, int z, int h) {
        fill(x, Y + 1, z, x, Y + h - 1, z, "spruce_log[axis=y]");
        for (int y = 3; y <= h; y++) {
            int rad = y == h ? 0 : (h - y) % 2 == 0 ? 1 : Math.min(2, (h - y + 1) / 2);
            for (int dx = -rad; dx <= rad; dx++)
                for (int dz = -rad; dz <= rad; dz++) {
                    if (rad > 0 && Math.abs(dx) == rad && Math.abs(dz) == rad || dx == 0 && dz == 0 && y < h) continue;
                    set(x + dx, Y + y, z + dz, "spruce_leaves[persistent=true]");
                    if (rad > 0 && Math.max(Math.abs(dx), Math.abs(dz)) == rad && rad == 2) set(x + dx, Y + y + 1, z + dz, "snow[layers=1]");
                }
        }
        set(x, Y + h + 1, z, "snow[layers=2]");
    }

    /** The ice rink: ice, a low fence with four ways in, benches and lights round it. */
    private void rink(int cx, int cz, int rad) {
        built.add(new int[]{cx - rad - 1, cz - rad - 1, cx + rad + 1, cz + rad + 1});
        for (int dx = -rad; dx <= rad; dx++)
            for (int dz = -rad; dz <= rad; dz++) {
                double d = Math.sqrt(dx * dx + dz * dz);
                if (d > rad + 0.4) continue;
                boolean gate = Math.abs(dx) <= 1 || Math.abs(dz) <= 1;
                if (d <= rad - 1) set(cx + dx, Y, cz + dz, dz == 0 ? "red_concrete" : d < 2.5 && d >= 1.5 ? "blue_ice" : "packed_ice");
                else if (!gate) set(cx + dx, Y + 1, cz + dz, "spruce_planks");
            }
        for (int[] c : new int[][]{{-7, -7}, {7, -7}, {-7, 7}, {7, 7}}) lamp(cx + c[0], cz + c[1]);
        for (int[] c : new int[][]{{0, -3}, {3, 0}, {-3, 0}, {0, 3}}) spot(cx + c[0], cz + c[1], cx, cz);
    }

    /** The railway along the south wall: a platform with benches, a steam engine and three carriages. */
    private void railway() {
        built.add(new int[]{-60, 55, 60, 63});
        for (int x = -62; x <= 62; x++) {
            for (int z = 60; z <= 62; z++) set(x, Y, z, "gravel");
            set(x, Y + 1, 61, "rail[shape=east_west]");
        }
        for (int x = -30; x <= 30; x++) for (int z = 56; z <= 59; z++) set(x, Y, z, z == 59 ? "yellow_terracotta" : "polished_andesite");
        for (int x = -24; x <= 24; x += 12) {
            lamp(x, 56);
            if (furniture(x + 3, 56, "spy_bench", 0f, null)) spot(x + 4, 57, x + 4, 61);
        }
        furniture(9, 56, "spy_departures", 0f, null);
        furniture(-6, 56, "spy_luggage", 0f, null);
        furniture(20, 56, "spy_trolley", 0f, null);
        candidate(Kind.TUNE, -20, 56, -20, 57);
        candidate(Kind.CODE, 14, 56, 14, 57);
        // the engine (facing east) and the carriages
        int e = 14;
        fill(e, Y + 1, 60, e + 8, Y + 1, 62, "black_concrete");
        fill(e + 3, Y + 2, 60, e + 8, Y + 3, 62, "green_concrete");
        fill(e + 3, Y + 4, 61, e + 8, Y + 4, 61, "green_concrete");
        fill(e, Y + 2, 60, e + 2, Y + 4, 62, "red_concrete");
        fill(e + 1, Y + 3, 60, e + 1, Y + 3, 62, "light_blue_stained_glass");
        fill(e - 1, Y + 5, 60, e + 3, Y + 5, 62, "black_concrete");
        fill(e + 7, Y + 5, 61, e + 7, Y + 6, 61, "black_concrete");
        set(e + 7, Y + 7, 61, "campfire[lit=true,signal_fire=true,facing=north]");
        set(e + 5, Y + 5, 61, "gold_block");
        set(e + 9, Y + 2, 61, "sea_lantern");
        String[] paint = {"red_concrete", "green_concrete", "blue_concrete"};
        for (int c = 0; c < 3; c++) {
            int x1 = e - 12 - c * 12;
            fill(x1, Y + 1, 60, x1 + 10, Y + 1, 62, "black_concrete");
            fill(x1, Y + 2, 60, x1 + 10, Y + 4, 62, paint[c]);
            for (int x = x1 + 1; x < x1 + 10; x += 2) fill(x, Y + 3, 60, x, Y + 3, 62, "yellow_stained_glass");
            fill(x1 + 1, Y + 3, 61, x1 + 9, Y + 3, 61, "glowstone");
            fill(x1, Y + 5, 60, x1 + 10, Y + 5, 62, "snow_block");
            set(x1 + 11, Y + 1, 61, "gray_concrete");
        }
    }

    // ---------------------------------------------------------------- map 3: the space station

    private void station() {
        Pal p = new Pal("gray_concrete", "polished_andesite", "light_blue_concrete", "light_gray_concrete", "light_gray_concrete", "iron_block", "polished_andesite",
                "polished_andesite", "verdant_froglight", "white_concrete", "light_blue_stained_glass", "light_gray_stained_glass_pane", true, "iron_block", "cyan_stained_glass",
                new String[]{"light_blue_concrete", "yellow_concrete", "red_concrete", "lime_concrete"});
        complex(p, new String[][]{
                {"cargo", "observation", "bridge", "comms", "engine"},
                {"crew|crew", "hydro", "mess", "lab", "docking"},
                {"medbay|crew", "lab", "", "brig", "cargo|comms"},
                {"gym", "containment", "observation", "crew/crew", "hydro"},
                {"engine", "cargo|crew", "mess", "docking", "lab|medbay"}});
        atrium(p, "planet");
        // a planet and its moon outside the windows
        sphere(0, Y + 30, 150, 40, new String[]{"blue_concrete", "light_blue_concrete", "lime_concrete", "white_concrete"});
        sphere(-120, Y + 60, -40, 14, new String[]{"light_gray_concrete", "gray_concrete", "white_concrete"});
    }

    /** A hollow ball (a planet seen through the windows). */
    private void sphere(int cx, int cy, int cz, int rad, String[] mats) {
        if (!building) return;
        for (int x = -rad; x <= rad; x++)
            for (int y = -rad; y <= rad; y++)
                for (int z = -rad; z <= rad; z++) {
                    double d = Math.sqrt(x * x + y * y + z * z);
                    if (d > rad || d < rad - 1.5) continue;
                    long h = (long) (x * 73856093L ^ y * 19349663L ^ z * 83492791L);
                    String m = mats[(int) Math.floorMod(h / 7 + (y / 4), mats.length)];
                    world.getBlockAt(cx + x, cy + y, cz + z).setBlockData(bd(m), false);
                }
    }

    // ---------------------------------------------------------------- map 2: the village

    private void village() {
        // meadow, roads, the square
        for (int x = -E; x <= E; x++)
            for (int z = -E; z <= E; z++) {
                set(x, Y - 1, z, "dirt");
                boolean square = Math.abs(x) <= 14 && Math.abs(z) <= 14;
                boolean road = Math.abs(x) <= 2 || Math.abs(z) <= 2 || Math.abs(Math.abs(x) - 34) <= 1 && Math.abs(z) <= 50 || Math.abs(Math.abs(z) - 34) <= 1 && Math.abs(x) <= 50;
                set(x, Y, z, square ? pick("cobblestone", "stone_bricks", "andesite", "mossy_cobblestone", "cobblestone")
                        : road ? pick("coarse_dirt", "gravel", "packed_mud", "coarse_dirt") : "grass_block");
            }
        // the palisade round the village
        for (int k = -E; k <= E; k++)
            for (int[] c : new int[][]{{k, -E}, {k, E}, {-E, k}, {E, k}}) {
                fill(c[0], Y + 1, c[1], c[0], Y + 4, c[1], "spruce_log");
                set(c[0], Y + 5, c[1], Math.floorMod(k, 2) == 0 ? "spruce_fence" : "air");
            }
        // the well in the middle of the square, market stalls round it
        for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) set(dx, Y + 1, dz, dx == 0 && dz == 0 ? "water" : "cobblestone");
        set(0, Y, 0, "water");
        for (int[] c : new int[][]{{-1, -1}, {1, -1}, {-1, 1}, {1, 1}}) fill(c[0], Y + 2, c[1], c[0], Y + 3, c[1], "oak_fence");
        fill(-1, Y + 4, -1, 1, Y + 4, 1, "spruce_slab");
        set(0, Y + 4, 0, "spruce_planks");
        for (int[] c : new int[][]{{0, -3}, {0, 3}, {-3, 0}, {3, 0}}) spot(c[0], c[1], 0, 0);
        String[] cols = {"red", "yellow", "green", "blue", "orange", "purple"};
        int[][] st = {{-9, -10, 0, 1}, {9, -10, 0, 1}, {-9, 10, 0, -1}, {9, 10, 0, -1}, {-11, 0, 1, 0}, {11, 6, -1, 0}};
        for (int i = 0; i < st.length; i++) stall(st[i][0], st[i][1], st[i][2], st[i][3], cols[i]);
        for (int[] c : new int[][]{{-14, -14}, {14, -14}, {-14, 14}, {14, 14}}) lamp(c[0], c[1]);
        // carts and crates of goods round the market
        furniture(-6, -13, "spy_cart", 0f, null);
        furniture(5, 12, "spy_cart", 180f, null);
        furniture(-13, -6, "spy_crates", 90f, null);
        furniture(12, -3, "spy_sacks", -90f, null);
        furniture(-12, 8, "spy_sacks", 90f, null);

        // the church (north), the jail (east of the square), the tavern (west), shops and houses
        church(-9, -56, 9, -30);
        jailhouse(17, -10, 31, 10);
        cottage(-31, -9, -18, 9, 'E', "tavern");
        cottage(-31, 18, -18, 30, 'N', "bakery");
        forge(18, 18, 30, 28);
        cottage(-56, -56, -44, -46, 'S', "home");
        cottage(-40, -56, -28, -46, 'S', "home");
        cottage(-56, -26, -44, -16, 'E', "home");
        cottage(-56, 18, -44, 28, 'E', "home");
        cottage(-56, 40, -44, 50, 'N', "home");
        cottage(-40, 40, -28, 50, 'N', "home");
        cottage(18, 40, 28, 50, 'N', "home");
        cottage(44, 18, 56, 28, 'W', "home");
        cottage(18, -56, 30, -46, 'S', "home");
        cottage(-40, -38, -28, -28, 'S', "home");
        cottage(18, -30, 30, -20, 'S', "home");
        cottage(40, -6, 52, 6, 'W', "home");
        cottage(-14, 36, -5, 46, 'E', "home");
        cottage(5, 22, 14, 32, 'W', "home");
        barn(40, -56, 58, -40);
        // fields with wheat and carrots, fenced
        for (int x = 40; x <= 58; x++)
            for (int z = -28; z <= -12; z++) {
                boolean edge = x == 40 || x == 58 || z == -28 || z == -12;
                if (edge) {
                    set(x, Y + 1, z, z == -12 && x >= 48 && x <= 50 ? "air" : "oak_fence");
                    continue;
                }
                if (z == -13) { // the path behind the gate, to every strip
                    set(x, Y, z, "packed_mud");
                    continue;
                }
                if (Math.floorMod(x, 4) == 0) {
                    set(x, Y, z, "water");
                    continue;
                }
                set(x, Y, z, "farmland[moisture=7]");
                set(x, Y + 1, z, x < 49 ? "wheat[age=7]" : "carrots[age=7]");
            }
        furniture(46, -20, "spy_scarecrow", 0f, null);
        furniture(54, -20, "spy_scarecrow", 180f, null);
        windmill(-20, -44);
        // benches, signposts, flower boxes and a playground corner
        for (int[] c : new int[][]{{6, -14, 0}, {-8, 14, 180}, {-37, 20, -90}, {37, -10, 90}, {4, 53, 90}, {-4, -58, -90}}) furniture(c[0], c[1], "spy_bench", c[2], null);
        for (int[] c : new int[][]{{4, 17}, {-37, 37}, {37, 31}, {-32, -31}}) furniture(c[0], c[1], "spy_signpost", 0f, null);
        for (int[] c : new int[][]{{-17, -6, -90}, {-17, 6, -90}, {16, -6, 90}, {16, 6, 90}, {-5, -29, 0}, {5, -29, 0}, {-26, 17, 180}, {-20, 17, 180}}) furniture(c[0], c[1], "spy_flowerbox", c[2], null);
        for (int[] c : new int[][]{{8, 3}, {-8, 5}, {33, 12}}) furniture(c[0], c[1], "spy_bin", 0f, null);
        // a bonfire with benches where people meet in the evening
        for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) set(24 + dx, Y + 1, 56 + dz, dx == 0 && dz == 0 ? "campfire[lit=true,signal_fire=true,facing=north]" : "cobblestone_slab[type=bottom]");
        furniture(23, 52, "spy_bench", 0f, null);
        furniture(25, 60, "spy_bench", 180f, null);
        for (int[] c : new int[][]{{21, 56}, {27, 56}, {24, 53}, {24, 59}}) spot(c[0], c[1], 24, 56);
        // the pond with a jetty
        for (int x = 36; x <= 60; x++)
            for (int z = 36; z <= 60; z++) {
                double dx = (x - 48) / 11.0, dz = (z - 48) / 10.0, d = dx * dx + dz * dz;
                if (d > 1.2) continue;
                if (d > 1.0) set(x, Y, z, "sand");
                else {
                    set(x, Y - 1, z, "clay");
                    set(x, Y, z, "water");
                    if (r.nextInt(14) == 0) set(x, Y + 1, z, "lily_pad");
                }
            }
        for (int z = 38; z <= 48; z++) {
            set(48, Y, z, "spruce_planks");
            set(48, Y + 1, z, "air");
        }
        for (int z = 40; z <= 48; z += 4) spot(48, z, 49, z);
        // the orchard and trees round the village
        for (int x = -58; x <= -40; x += 5) for (int z = 2; z <= 14; z += 5) tree(x, z, 4, "oak_log", "oak_leaves");
        int[][] trees = {{-13, -36}, {22, -36}, {-22, 44}, {6, 40}, {-6, 56}, {58, 8}, {60, -6}, {-60, -36}, {-30, 58}, {30, 58}, {-58, -4}, {40, 4}};
        for (int[] t : trees) tree(t[0], t[1], 5, r.nextBoolean() ? "oak_log" : "birch_log", r.nextBoolean() ? "oak_leaves" : "birch_leaves");
        // hay, carts, barrels and lamps along the roads
        for (int k = -50; k <= 50; k += 10)
            for (int s : new int[]{-1, 1}) {
                if (Math.abs(k) <= 16) continue;
                if (free(4 * s, k) && free(4 * s, k + 1)) lamp(4 * s, k);
                if (free(k, 4 * s) && free(k + 1, 4 * s)) lamp(k, 4 * s);
            }
        for (int[] h : new int[][]{{36, -36}, {37, -36}, {36, -35}, {-14, 22}, {14, -24}, {-36, 34}, {16, -18}}) if (free(h[0], h[1])) set(h[0], Y + 1, h[1], r.nextBoolean() ? "hay_block" : "barrel[facing=up]");
        // flowers on the meadow
        String[] flowers = {"poppy", "dandelion", "cornflower", "allium", "azure_bluet", "oxeye_daisy", "short_grass", "short_grass", "fern"};
        for (int i = 0; i < 1400; i++) {
            int x = r.nextInt(E * 2 - 1) - E + 1, z = r.nextInt(E * 2 - 1) - E + 1;
            String f = pick(flowers);
            if (Math.abs(x) <= 15 && Math.abs(z) <= 15 || Math.abs(x) <= 2 || Math.abs(z) <= 2) continue;
            if (Math.abs(Math.abs(x) - 34) <= 1 || Math.abs(Math.abs(z) - 34) <= 1) continue;
            if (!free(x, z) || grass[idx(x, z)]) continue;
            grass[idx(x, z)] = true;
            if (building && world.getBlockAt(x, Y, z).getType() == Material.GRASS_BLOCK && world.getBlockAt(x, Y + 1, z).getType().isAir())
                world.getBlockAt(x, Y + 1, z).setBlockData(bd(f), false);
        }
    }

    /** A windmill: a round stone tower with a wooden cap and four sails on its south side. */
    private void windmill(int cx, int cz) {
        for (int y = 1; y <= 13; y++) {
            double rad = 3.6 - y * 0.08;
            for (int dx = -4; dx <= 4; dx++)
                for (int dz = -4; dz <= 4; dz++) {
                    double d = Math.sqrt(dx * dx + dz * dz);
                    if (d <= rad && d > rad - 1.1) set(cx + dx, Y + y, cz + dz, y <= 2 ? "cobblestone" : y == 7 ? "stripped_spruce_wood" : "white_terracotta");
                }
        }
        for (int k = 0; k <= 4; k++)
            for (int dx = -4 + k; dx <= 4 - k; dx++) for (int dz = -4 + k; dz <= 4 - k; dz++) if (dx * dx + dz * dz <= (4 - k) * (4 - k) + 1) set(cx + dx, Y + 14 + k, cz + dz, "dark_oak_planks");
        // the doorway in the south and flour sacks inside
        fill(cx, Y + 1, cz + 3, cx, Y + 2, cz + 4, "air");
        fill(cx, Y + 1, cz + 2, cx, Y + 2, cz + 3, "air");
        set(cx, Y + 3, cz, "light[level=12]");
        furniture(cx - 1, cz - 1, "spy_sacks", 0f, null);
        candidate(Kind.SORT, cx + 1, cz - 1, cx, cz - 1);
        // the sails
        fill(cx, Y + 11, cz + 3, cx, Y + 11, cz + 5, "dark_oak_log[axis=z]");
        for (int k = 1; k <= 7; k++)
            for (int[] d : new int[][]{{1, 1}, {-1, -1}, {1, -1}, {-1, 1}}) {
                set(cx + d[0] * k, Y + 11 + d[1] * k, cz + 5, "spruce_fence");
                if (k >= 2) set(cx + d[0] * k - d[1] * d[0], Y + 11 + d[1] * k, cz + 5, "white_wool");
            }
    }

    private final boolean[] grass = new boolean[SIZE * SIZE];

    private void lamp(int x, int z) {
        fill(x, Y + 1, z, x, Y + 3, z, "spruce_fence");
        set(x, Y + 4, z, "lantern[hanging=false]");
    }

    private void tree(int x, int z, int h, String log, String leaves) {
        if (!free(x, z)) return;
        fill(x, Y + 1, z, x, Y + h, z, log);
        for (int dx = -2; dx <= 2; dx++)
            for (int dz = -2; dz <= 2; dz++)
                for (int dy = -1; dy <= 2; dy++) {
                    int d = dx * dx + dz * dz + dy * dy;
                    if (d > 6 || dx == 0 && dz == 0 && dy <= 0 || Y + h + dy < Y + 3) continue;
                    if (building && !world.getBlockAt(x + dx, Y + h + dy, z + dz).getType().isAir()) continue;
                    set(x + dx, Y + h + dy, z + dz, leaves + "[persistent=true]");
                }
        spot(x + 1, z + 1, x, z);
    }

    /** A market stall: a counter at (x, z) three wide, posts and a striped roof; customers come from (dx, dz). */
    private void stall(int x, int z, int dx, int dz, String color) {
        boolean alongX = dz != 0;
        for (int k = -1; k <= 1; k++) {
            int cx = x + (alongX ? k : 0), cz = z + (alongX ? 0 : k);
            set(cx, Y + 1, cz, k == 0 ? "barrel[facing=up]" : "spruce_planks");
            boolean cold = def.key().equals("winter");
            if (k == 0) set(cx, Y + 2, cz, cold ? pick("cake", "candle[candles=4,lit=true]") : pick("melon", "pumpkin", "hay_block"));
            else onCounter(cx, cz, cold ? pick("spy_cocoa", "spy_toys", "spy_gifts") : pick("spy_apples", "spy_sacks", "spy_apples"), yawTo(dx, dz));
            spot(cx + dx, cz + dz, cx, cz);
            spot(cx - dx, cz - dz, cx, cz);
            if (k == 0) candidate(Kind.CATCH, cx, cz, cx + dx, cz + dz);
        }
        for (int k : new int[]{-2, 2})
            for (int d : new int[]{-1, 1}) {
                int px = x + (alongX ? k : dx * d), pz = z + (alongX ? dz * d : k);
                fill(px, Y + 1, pz, px, Y + 3, pz, "spruce_fence");
            }
        for (int k = -2; k <= 2; k++)
            for (int d = -1; d <= 1; d++) {
                int px = x + (alongX ? k : dx * d), pz = z + (alongX ? dz * d : k);
                set(px, Y + 4, pz, (Math.floorMod(k, 2) == 0 ? color : "white") + "_wool");
            }
    }

    /**
     * A cottage with a pitched roof, a doorway on side {@code door} (N, S, E, W) and a real inside: a home, the
     * tavern or the bakery. Light comes from invisible light blocks.
     */
    private void cottage(int x1, int z1, int x2, int z2, char door, String kind) {
        String plaster = pick("white_terracotta", "smooth_sandstone", "white_concrete", "light_gray_terracotta", "mud_bricks");
        String frame = pick("spruce_log", "oak_log", "dark_oak_log");
        String roof = pick("dark_oak", "spruce", "brick", "mangrove");
        boolean cold = def.key().equals("winter");
        if (cold) {
            // the winter town: painted houses under snow-white roofs
            plaster = pick("red_terracotta", "yellow_terracotta", "light_blue_terracotta", "white_terracotta", "green_terracotta", "orange_terracotta", "pink_terracotta");
            roof = "smooth_quartz";
        }
        for (int x = x1; x <= x2; x++)
            for (int z = z1; z <= z2; z++) {
                boolean edge = x == x1 || x == x2 || z == z1 || z == z2;
                boolean corner = (x == x1 || x == x2) && (z == z1 || z == z2);
                set(x, Y, z, edge ? "cobblestone" : "spruce_planks");
                if (edge) {
                    fill(x, Y + 1, z, x, Y + 4, z, corner ? frame + "[axis=y]" : plaster);
                    set(x, Y + 1, z, corner ? frame + "[axis=y]" : "cobblestone");
                } else fill(x, Y + 1, z, x, Y + 4, z, "air");
            }
        // half-timbering: dark posts every three blocks and a beam under the roof
        String beam = frame.replace("_log", "");
        for (int x = x1; x <= x2; x++)
            for (int z = z1; z <= z2; z++) {
                boolean edge = x == x1 || x == x2 || z == z1 || z == z2, corner = (x == x1 || x == x2) && (z == z1 || z == z2);
                if (!edge || corner) continue;
                boolean alongWallX = z == z1 || z == z2;
                int along = alongWallX ? x - x1 : z - z1;
                if (along % 3 == 0) fill(x, Y + 2, z, x, Y + 3, z, frame + "[axis=y]");
                set(x, Y + 4, z, "stripped_" + beam + "_log[axis=" + (alongWallX ? "x" : "z") + "]");
            }
        // windows
        for (int x = x1 + 2; x < x2 - 1; x += 3) {
            fill(x, Y + 2, z1, x, Y + 3, z1, "glass_pane[east=true,west=true]");
            fill(x, Y + 2, z2, x, Y + 3, z2, "glass_pane[east=true,west=true]");
        }
        for (int z = z1 + 2; z < z2 - 1; z += 3) {
            fill(x1, Y + 2, z, x1, Y + 3, z, "glass_pane[north=true,south=true]");
            fill(x2, Y + 2, z, x2, Y + 3, z, "glass_pane[north=true,south=true]");
        }
        // the doorway (2 wide) with a lamp beside it
        int dx = door == 'E' ? 1 : door == 'W' ? -1 : 0, dz = door == 'S' ? 1 : door == 'N' ? -1 : 0;
        int mx = door == 'E' ? x2 : door == 'W' ? x1 : (x1 + x2) / 2, mz = door == 'S' ? z2 : door == 'N' ? z1 : (z1 + z2) / 2;
        for (int k = 0; k <= 1; k++) {
            int x = mx + (dz != 0 ? k : 0), z = mz + (dx != 0 ? k : 0);
            fill(x, Y + 1, z, x, Y + 3, z, "air");
            set(x, Y, z, "spruce_planks");
        }
        set(mx + (dz != 0 ? -1 : 0), Y + 3, mz + (dx != 0 ? -1 : 0), "lantern[hanging=false]");
        // a gable roof along the longer side
        boolean alongX = x2 - x1 >= z2 - z1;
        int a1 = alongX ? z1 - 1 : x1 - 1, a2 = alongX ? z2 + 1 : x2 + 1, b1 = alongX ? x1 - 1 : z1 - 1, b2 = alongX ? x2 + 1 : z2 + 1;
        // a brick chimney at one gable end, smoke from a campfire on top
        {
            int top = Y + 5 + (a2 - a1) / 2 + 2;
            int chx = alongX ? x2 : (x1 + x2) / 2, chz = alongX ? (z1 + z2) / 2 : z2;
            fill(chx, Y + 4, chz, chx, top, chz, "bricks");
            set(chx, top + 1, chz, "campfire[lit=true,signal_fire=false,facing=north]");
        }
        for (int k = 0; a1 + k <= a2 - k; k++) {
            int y = Y + 5 + k;
            for (int b = b1; b <= b2; b++) {
                int lo = a1 + k, hi = a2 - k;
                if (lo == hi) {
                    set(alongX ? b : lo, y, alongX ? lo : b, roof.equals("brick") ? "brick_slab[type=bottom]" : roof + "_slab[type=bottom]");
                    continue;
                }
                set(alongX ? b : lo, y, alongX ? lo : b, roof + "_stairs[facing=" + (alongX ? "south" : "east") + "]");
                set(alongX ? b : hi, y, alongX ? hi : b, roof + "_stairs[facing=" + (alongX ? "north" : "west") + "]");
                if (b == b1 || b == b2) continue;
                for (int m = lo + 1; m < hi; m++) if (b == b1 + 1 || b == b2 - 1) set(alongX ? b : m, y, alongX ? m : b, plaster);
            }
        }
        if (cold) {
            // lanterns under the eaves, a wreath beside the door
            for (int b = b1 + 2; b <= b2 - 2; b += 3)
                for (int a : new int[]{a1, a2}) set(alongX ? b : a, Y + 4, alongX ? a : b, Math.floorMod(b, 2) == 0 ? "lantern[hanging=true]" : "soul_lantern[hanging=true]");
            onWall(mx + dx + (dz != 0 ? 2 : 0), Y + 2, mz + dz + (dx != 0 ? 2 : 0), "spy_wreath", yawTo(dx, dz));
        }
        // the inside
        int ix1 = x1 + 1, ix2 = x2 - 1, iz1 = z1 + 1, iz2 = z2 - 1;
        set((x1 + x2) / 2, Y + 4, (z1 + z2) / 2, "light[level=13]");
        Room room = new Room(kind, x1, z1, x2, z2);
        room.doors.add(new int[]{mx, mz, dx, dz});
        room.doors.add(new int[]{mx + (dz != 0 ? 1 : 0), mz + (dx != 0 ? 1 : 0), dx, dz});
        switch (kind) {
            case "tavern" -> {
                // the bar along the back wall, tables with stools
                alongWalls(room, i -> new String[]{i % 3 == 0 ? "barrel[facing=east]" : "spruce_planks", i % 4 == 1 ? "potted_red_mushroom" : null}, Kind.ORDER);
                // wooden tables with stools round them
                for (int x = ix1 + 2; x <= ix2 - 2; x += 4)
                    for (int z = iz1 + 2; z <= iz2 - 2; z += 4) {
                        if (!furniture(x, z, "spy_table", 0f, room)) continue;
                        furniture(x + 1, z, "spy_stool", 90f, room);
                        furniture(x - 1, z, "spy_stool", -90f, room);
                        spot(x, z + 1, x, z);
                        spot(x, z - 1, x, z);
                    }
                label(mx + 0.5 + dx * 0.6, Y + 4.2, mz + 0.5 + dz * 0.6, yawTo(dx, dz), "<gold>HOSPODA\n<gold>U DUBU");
            }
            case "bakery" -> {
                alongWalls(room, i -> new String[]{i % 3 == 0 ? "furnace[facing=north,lit=true]" : i % 3 == 1 ? "smoker[facing=north,lit=true]" : "smooth_stone", i % 3 == 2 ? "cake" : null}, Kind.MEMORY);
                islands(room, 3, i -> i % 3 == 1 ? new String[]{"@spy_sacks", null} : new String[]{"spruce_slab[type=top]", i % 2 == 0 ? "cake" : null}, Kind.ORDER);
                label(mx + 0.5 + dx * 0.6, Y + 4.2, mz + 0.5 + dz * 0.6, yawTo(dx, dz), "<gold>PEKAŘSTVÍ");
            }
            case "toys" -> {
                alongWalls(room, i -> i % 4 == 0 ? new String[]{"@spy_horse", null} : i % 4 == 2 ? new String[]{"spruce_planks", "@spy_toys"} : new String[]{"@spy_shelf", null}, Kind.SORT);
                islands(room, 2, i -> new String[]{"spruce_planks", i % 2 == 0 ? "@spy_toys" : "@spy_gifts"}, Kind.COUNT);
                label(mx + 0.5 + dx * 0.6, Y + 4.2, mz + 0.5 + dz * 0.6, yawTo(dx, dz), "<gold>HRAČKÁŘSTVÍ");
            }
            case "cafe" -> {
                alongWalls(room, i -> switch (i % 4) {
                    case 0 -> new String[]{"spruce_planks", "@spy_cocoa"};
                    case 1 -> new String[]{"spruce_planks", "cake"};
                    case 2 -> new String[]{"@spy_plant", null};
                    default -> new String[]{"spruce_planks", "@spy_coffee"};
                }, Kind.ORDER);
                for (int x = ix1 + 3; x <= ix2 - 2; x += 4)
                    for (int z = iz1 + 3; z <= iz2 - 2; z += 4) {
                        if (!furniture(x, z, "spy_table", 0f, room)) continue;
                        furniture(x + 1, z, "spy_stool", 90f, room);
                        furniture(x - 1, z, "spy_stool", -90f, room);
                        spot(x, z + 1, x, z);
                    }
                label(mx + 0.5 + dx * 0.6, Y + 4.2, mz + 0.5 + dz * 0.6, yawTo(dx, dz), "<gold>KAVÁRNA\n<gold>U KAKAA");
            }
            case "post" -> {
                alongWalls(room, i -> switch (i % 5) {
                    case 0 -> new String[]{"@spy_cabinet", null};
                    case 1 -> new String[]{"spruce_planks", "@spy_gifts"};
                    case 2 -> new String[]{"@spy_crates", null};
                    case 3 -> new String[]{"barrel[facing=up]", "@spy_printer"};
                    default -> new String[]{"chiseled_bookshelf", null};
                }, Kind.SORT);
                islands(room, 3, i -> i % 3 == 1 ? new String[]{"@spy_mailbox", null} : new String[]{"spruce_planks", "@spy_gifts"}, Kind.CODE);
                label(mx + 0.5 + dx * 0.6, Y + 4.2, mz + 0.5 + dz * 0.6, yawTo(dx, dz), "<gold>POŠTA");
            }
            case "library" -> {
                corner(room, "spy_lamp");
                islands(room, 4, i -> new String[]{"bookshelf", i % 4 == 0 ? "lantern[hanging=false]" : "bookshelf"}, Kind.ORDER);
                alongWalls(room, i -> i % 5 == 0 ? new String[]{"@spy_globe", null} : i % 5 == 3 ? new String[]{"spruce_planks", "candle[candles=3,lit=true]"} : new String[]{"bookshelf", "bookshelf", "chiseled_bookshelf"}, Kind.MEMORY);
                label(mx + 0.5 + dx * 0.6, Y + 4.2, mz + 0.5 + dz * 0.6, yawTo(dx, dz), "<gold>KNIHOVNA");
            }
            case "hotel" -> {
                furniture((ix1 + ix2) / 2, (iz1 + iz2) / 2, "spy_piano", 0f, room);
                furniture(ix2 - 3, iz2 - 3, "spy_xmastree", 0f, room);
                furniture(ix2 - 4, iz2 - 3, "spy_gifts", 0f, room);
                corner(room, "spy_lamp");
                alongWalls(room, i -> switch (i % 5) {
                    case 0 -> new String[]{"@spy_sofa", null};
                    case 2 -> new String[]{"@spy_bed", null};
                    case 3 -> new String[]{"spruce_planks", "@spy_cocoa"};
                    default -> new String[]{"spruce_planks", "potted_spruce_sapling"};
                }, Kind.CATCH);
                label(mx + 0.5 + dx * 0.6, Y + 4.2, mz + 0.5 + dz * 0.6, yawTo(dx, dz), "<gold>HORSKÝ HOTEL\n<gold>VLOČKA");
            }
            case "workshop" -> {
                // the elves' toy factory: a belt with presents down the middle, workbenches round it
                for (int x = ix1 + 3; x <= ix2 - 3; x++) {
                    int z = (iz1 + iz2) / 2;
                    if (Math.abs(x - (ix1 + ix2) / 2) <= 0) continue;
                    if (furniture(x, z, "spy_belt", 0f, room) && x % 2 == 0) decor.add(new Decor(x + 0.5, Y + 1.44, z + 0.5, 0f, "spy_gifts"));
                    if (x % 3 == 0) {
                        spot(x, z + 1, x, z);
                        spot(x, z - 1, x, z);
                    }
                }
                alongWalls(room, i -> switch (i % 6) {
                    case 0 -> new String[]{"@spy_arm", null};
                    case 1 -> new String[]{"smithing_table", null};
                    case 2 -> new String[]{"spruce_planks", "@spy_toys"};
                    case 3 -> new String[]{"@spy_horse", null};
                    case 4 -> new String[]{"spruce_planks", "@spy_gifts"};
                    default -> new String[]{"@spy_sacks", null};
                }, Kind.WIRES);
                label(mx + 0.5 + dx * 0.6, Y + 4.2, mz + 0.5 + dz * 0.6, yawTo(dx, dz), "<gold>DÍLNA SKŘÍTKŮ");
            }
            default -> {
                if (cold && furniture(ix1 + 2, iz1, "spy_xmastree", 0f, room)) furniture(ix1 + 3, iz1, "spy_gifts", 0f, room);
                else if (!cold) furniture(ix1 + 3, iz1, "spy_lamp", 0f, room);
                // a bed, a table, a chest, a stove
                int bx = ix1, bz = iz1;
                String bed = pick("red", "blue", "green", "yellow");
                if (room.ok(bx, bz) && room.ok(bx, bz + 1)) {
                    set(bx, Y + 1, bz, bed + "_bed[facing=north,part=head]");
                    set(bx, Y + 1, bz + 1, bed + "_bed[facing=north,part=foot]");
                }
                piece(room, ix2, iz1, "crafting_table", null, -1, 0, Kind.MEMORY);
                piece(room, ix2, iz2, "furnace[facing=west,lit=true]", null, -1, 0, Kind.CODE);
                piece(room, ix1, iz2, "chest[facing=east]", null, 1, 0, Kind.CODE);
                int tx = (ix1 + ix2) / 2, tz = (iz1 + iz2) / 2;
                if (furniture(tx, tz, "spy_table", 0f, room)) {
                    furniture(tx + 1, tz, "spy_stool", 90f, room);
                    furniture(tx - 1, tz, "spy_stool", -90f, room);
                    spot(tx, tz + 1, tx, tz);
                }
                if (room.ok(ix1 + 1, iz2)) furniture(ix1 + 1, iz2, r.nextBoolean() ? "spy_sacks" : "spy_crates", 180f, room);
                piece(room, ix2, (iz1 + iz2) / 2, "bookshelf", null, -1, 0, null);
            }
        }
    }

    /** The church: nave with pews and an altar, a bell tower over the door. */
    private void church(int x1, int z1, int x2, int z2) {
        for (int x = x1; x <= x2; x++)
            for (int z = z1; z <= z2; z++) {
                boolean edge = x == x1 || x == x2 || z == z1 || z == z2;
                set(x, Y, z, edge ? "stone_bricks" : (x == (x1 + x2) / 2 ? "red_concrete" : "polished_andesite"));
                if (edge) fill(x, Y + 1, z, x, Y + 7, z, "stone_bricks");
                else fill(x, Y + 1, z, x, Y + 7, z, "air");
                set(x, Y + 8, z, "dark_oak_planks");
            }
        // stained glass windows
        String[] glass = {"red_stained_glass_pane", "blue_stained_glass_pane", "yellow_stained_glass_pane", "purple_stained_glass_pane"};
        for (int z = z1 + 3; z < z2 - 2; z += 4)
            for (int x : new int[]{x1, x2}) fill(x, Y + 2, z, x, Y + 6, z, glass[Math.floorMod(z, 4)] + "[north=true,south=true]");
        // a steep roof
        for (int k = 0; x1 - 1 + k <= x2 + 1 - k; k++)
            for (int z = z1 - 1; z <= z2 + 1; z++) {
                int lo = x1 - 1 + k, hi = x2 + 1 - k;
                if (lo == hi) set(lo, Y + 9 + k, z, "dark_oak_slab[type=bottom]");
                else {
                    set(lo, Y + 9 + k, z, "dark_oak_stairs[facing=east]");
                    set(hi, Y + 9 + k, z, "dark_oak_stairs[facing=west]");
                }
            }
        // the door (south), the tower over it with a bell
        int cx = (x1 + x2) / 2;
        for (int k = -1; k <= 1; k++) {
            fill(cx + k, Y + 1, z2, cx + k, Y + 4, z2, "air");
            set(cx + k, Y, z2, "stone_bricks");
        }
        for (int x = cx - 2; x <= cx + 2; x++)
            for (int z = z2 - 4; z <= z2; z++) {
                boolean edge = x == cx - 2 || x == cx + 2 || z == z2 - 4 || z == z2;
                if (edge) fill(x, Y + 9, z, x, Y + 20, z, "stone_bricks");
            }
        fill(cx - 1, Y + 16, z2 - 4, cx + 1, Y + 18, z2 - 4, "air");
        fill(cx - 1, Y + 16, z2, cx + 1, Y + 18, z2, "air");
        set(cx, Y + 18, z2 - 2, "bell[attachment=ceiling,facing=south]");
        set(cx, Y + 19, z2 - 2, "stone_bricks");
        for (int y = 21; y <= 25; y++) {
            int s = Math.max(0, 2 - (y - 21) / 2);
            for (int x = cx - s; x <= cx + s; x++) for (int z = z2 - 2 - s; z <= z2 - 2 + s; z++) set(x, Y + y, z, "dark_oak_planks");
        }
        set(cx, Y + 26, z2 - 2, "lightning_rod");
        // pews and the altar
        Room room = new Room("church", x1, z1, x2, z2);
        room.doors.add(new int[]{cx, z2, 0, 1});
        for (int z = z1 + 6; z <= z2 - 4; z += 2)
            for (int x = x1 + 2; x <= x2 - 2; x++) {
                if (Math.abs(x - cx) <= 1) continue;
                set(x, Y + 1, z, "spruce_stairs[facing=south]");
                if (r.nextInt(5) == 0) spot(x, z + 1, x, z1);
            }
        for (int x = cx - 2; x <= cx + 2; x++) set(x, Y + 1, z1 + 3, "quartz_block");
        set(cx, Y + 2, z1 + 3, "candle[candles=4,lit=true]");
        set(cx - 2, Y + 2, z1 + 3, "candle[candles=2,lit=true]");
        set(cx + 2, Y + 2, z1 + 3, "candle[candles=2,lit=true]");
        candidate(Kind.ORDER, cx - 3, z1 + 3, cx - 3, z1 + 4);
        candidate(Kind.MEMORY, cx + 3, z1 + 3, cx + 3, z1 + 4);
        spot(cx, z1 + 5, cx, z1 + 3);
        for (int z = z1 + 3; z < z2; z += 6) set(cx, Y + 6, z, "light[level=14]");
        for (int z = z1 + 3; z < z2; z += 6) for (int x : new int[]{x1 + 2, x2 - 2}) set(x, Y + 5, z, "light[level=12]");
        label(cx + 0.5, Y + 5.3, z2 + 1.1, 0, "<gold>✝ KOSTEL\n<gold>SV. VÁCLAVA");
    }

    /** The police station on the square: a stone house with a door and windows towards the square, desks inside. */
    private void jailhouse(int x1, int z1, int x2, int z2) {
        for (int x = x1; x <= x2; x++)
            for (int z = z1; z <= z2; z++) {
                boolean edge = x == x1 || x == x2 || z == z1 || z == z2, corner = (x == x1 || x == x2) && (z == z1 || z == z2);
                set(x, Y, z, edge ? "stone_bricks" : "polished_andesite");
                fill(x, Y + 1, z, x, Y + 5, z, edge ? (corner ? "polished_deepslate" : "stone_bricks") : "air");
                set(x, Y + 6, z, edge ? "stone_brick_wall" : "stone_brick_slab[type=bottom]");
            }
        // the door towards the square (west) and windows on every side
        int cz = (z1 + z2) / 2;
        for (int k = -1; k <= 1; k++) {
            fill(x1, Y + 1, cz + k, x1, Y + 3, cz + k, "air");
            set(x1, Y, cz + k, "polished_andesite");
        }
        set(x1, Y + 4, cz, "blue_concrete");
        for (int z = z1 + 2; z < z2 - 1; z += 3) {
            if (Math.abs(z - cz) <= 2) continue;
            fill(x1, Y + 2, z, x1, Y + 3, z, "glass_pane[north=true,south=true]");
            fill(x2, Y + 2, z, x2, Y + 3, z, "glass_pane[north=true,south=true]");
        }
        for (int x = x1 + 2; x < x2 - 1; x += 3) {
            fill(x, Y + 2, z1, x, Y + 3, z1, "glass_pane[east=true,west=true]");
            fill(x, Y + 2, z2, x, Y + 3, z2, "glass_pane[east=true,west=true]");
        }
        Room room = new Room("detention", x1, z1, x2, z2);
        room.doors.add(new int[]{x1, cz, -1, 0});
        for (int z = z1 + 3; z <= z2 - 3; z += 3) furniture(x2 - 3, z, "spy_desk", yawTo(-1, 0), room);
        alongWalls(room, i -> i % 3 == 0 ? new String[]{"@spy_cabinet", null} : i % 3 == 1 ? new String[]{"barrel[facing=up]", "lantern[hanging=false]"} : new String[]{"@spy_crates", null}, null);
        for (int z = z1 + 3; z < z2; z += 5) set((x1 + x2) / 2, Y + 4, z, "light[level=14]");
        police(x1 + 3, cz, yawTo(-1, 0));
        label(x1 - 0.6, Y + 4.4, cz + 0.5, 90, "<blue>⚑ POLICIE");
    }

    /** The blacksmith: an open workshop (north side open) with an anvil, a forge and tools. */
    private void forge(int x1, int z1, int x2, int z2) {
        for (int x = x1; x <= x2; x++)
            for (int z = z1; z <= z2; z++) {
                boolean back = z == z2, side = x == x1 || x == x2;
                set(x, Y, z, "cobblestone");
                if (back || side) fill(x, Y + 1, z, x, Y + 4, z, (side && (z == z1 || z == z2)) ? "dark_oak_log" : back ? "cobblestone" : "air");
                if (side && z == z1) fill(x, Y + 1, z, x, Y + 4, z, "dark_oak_log");
                set(x, Y + 5, z, "dark_oak_slab[type=bottom]");
            }
        Room room = new Room("forge", x1, z1 - 1, x2, z2);
        piece(room, x1 + 3, z2 - 1, "blast_furnace[facing=north,lit=true]", null, 0, -1, Kind.WIRES);
        piece(room, x1 + 4, z2 - 1, "lava_cauldron", null, 0, -1, null);
        piece(room, x1 + 5, z2 - 1, "blast_furnace[facing=north,lit=true]", null, 0, -1, Kind.WIRES);
        piece(room, x1 + 8, z2 - 1, "smithing_table", null, 0, -1, Kind.WIRES);
        piece(room, x1 + 10, z2 - 1, "grindstone[face=floor,facing=north]", null, 0, -1, Kind.CODE);
        piece(room, (x1 + x2) / 2, (z1 + z2) / 2, "anvil[facing=east]", null, 0, -1, Kind.WIRES);
        piece(room, x1 + 2, z1 + 2, "barrel[facing=up]", null, 1, 0, null);
        set((x1 + x2) / 2, Y + 4, (z1 + z2) / 2, "light[level=13]");
        sign((x1 + x2) / 2, Y + 4, z1, "spruce_hanging_sign[rotation=8,attached=false]", "<gold>⚒ KOVÁRNA");
    }

    /** A big barn with hay bales, open to the south. */
    private void barn(int x1, int z1, int x2, int z2) {
        for (int x = x1; x <= x2; x++)
            for (int z = z1; z <= z2; z++) {
                boolean edge = x == x1 || x == x2 || z == z1 || z == z2;
                set(x, Y, z, "spruce_planks");
                fill(x, Y + 1, z, x, Y + 6, z, edge ? "stripped_spruce_log" : "air");
                set(x, Y + 7, z, "red_terracotta");
            }
        int cx = (x1 + x2) / 2;
        for (int k = -2; k <= 2; k++) {
            fill(cx + k, Y + 1, z2, cx + k, Y + 4, z2, "air");
            set(cx + k, Y, z2, "spruce_planks");
        }
        Room room = new Room("barn", x1, z1, x2, z2);
        room.doors.add(new int[]{cx, z2, 0, 1});
        alongWalls(room, i -> i % 4 == 0 ? new String[]{"@spy_sacks", null} : new String[]{"hay_block", i % 2 == 0 ? "hay_block" : null}, Kind.CATCH);
        islands(room, 3, i -> new String[]{i % 3 == 1 ? "composter" : "hay_block", null}, Kind.MEMORY);
        furniture(cx - 4, z2 - 3, "spy_cart", 0f, room);
        set(cx, Y + 5, (z1 + z2) / 2, "light[level=12]");
        label(cx + 0.5, Y + 5.5, z2 + 1.1, 0, "<gold>STODOLA");
    }

    // ---------------------------------------------------------------- the walking grid

    static int idx(int x, int z) {
        return (x + HALF) * SIZE + (z + HALF);
    }

    public boolean walkable(int x, int z) {
        return in(x, z) && walk[idx(x, z)];
    }

    private static boolean clear(Block b) {
        return b.isPassable() && !b.isLiquid() && b.getType() != Material.COBWEB && b.getType() != Material.POWDER_SNOW;
    }

    /** Every cell people can stand on that is reachable from the police start. */
    private void scan() {
        boolean[] can = new boolean[SIZE * SIZE];
        for (int x = -HALF; x <= HALF; x++)
            for (int z = -HALF; z <= HALF; z++) {
                Block ground = world.getBlockAt(x, Y, z);
                can[idx(x, z)] = ground.getType().isSolid() && clear(world.getBlockAt(x, Y + 1, z)) && clear(world.getBlockAt(x, Y + 2, z));
            }
        Arrays.fill(walk, false);
        ArrayDeque<int[]> q = new ArrayDeque<>();
        if (can[idx(policeX, policeZ)]) {
            walk[idx(policeX, policeZ)] = true;
            q.add(new int[]{policeX, policeZ});
        }
        List<Integer> list = new ArrayList<>();
        while (!q.isEmpty()) {
            int[] c = q.poll();
            list.add(idx(c[0], c[1]));
            for (int[] d : DIRS4) {
                int nx = c[0] + d[0], nz = c[1] + d[1];
                if (!in(nx, nz)) continue;
                int i = idx(nx, nz);
                if (!can[i] || walk[i]) continue;
                walk[i] = true;
                q.add(new int[]{nx, nz});
            }
        }
        cells = list.stream().mapToInt(Integer::intValue).toArray();
        stations.removeIf(s -> !walkable(s.sx(), s.sz()));
        spots.removeIf(s -> !walkable(s.x(), s.z()));
        // the townspeople never stand at the stations: only the spies do
        spots.removeIf(s -> nearStation(s.x(), s.z()));
    }

    private static final int[][] DIRS4 = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
    private static final int[][] DIRS8 = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}, {1, 1}, {1, -1}, {-1, 1}, {-1, -1}};

    /** Within two blocks of a station (its block or where it is worked from). */
    public boolean nearStation(int x, int z) {
        for (Station s : stations)
            if (Math.abs(s.sx() - x) <= 2 && Math.abs(s.sz() - z) <= 2 || Math.abs(s.bx() - x) <= 2 && Math.abs(s.bz() - z) <= 2) return true;
        return false;
    }

    public int cellCount() {
        return cells.length;
    }

    /** A random cell {x, z}. */
    public int[] randomCell(Random rnd) {
        if (cells.length == 0) return new int[]{policeX, policeZ};
        int i = cells[rnd.nextInt(cells.length)];
        return new int[]{i / SIZE - HALF, i % SIZE - HALF};
    }

    /** A random cell between {@code min} and {@code max} blocks away from (x, z), else any. */
    public int[] randomCellNear(Random rnd, double x, double z, double min, double max) {
        for (int k = 0; k < 40; k++) {
            int[] c = randomCell(rnd);
            double d = Math.hypot(c[0] + 0.5 - x, c[1] + 0.5 - z);
            if (d >= min && d <= max) return c;
        }
        return randomCell(rnd);
    }

    public Location police() {
        return new Location(world, policeX + 0.5, Y + 1, policeZ + 0.5, policeYaw, 0f);
    }

    public Location at(int x, int z) {
        return new Location(world, x + 0.5, Y + 1, z + 0.5);
    }

    /** A random cell within {@code rad} blocks of (x, z), or null. */
    public int[] cellWithin(Random rnd, double x, double z, double rad) {
        for (int k = 0; k < 40; k++) {
            int cx = (int) Math.floor(x + (rnd.nextDouble() * 2 - 1) * rad), cz = (int) Math.floor(z + (rnd.nextDouble() * 2 - 1) * rad);
            if (walkable(cx, cz) && Math.hypot(cx + 0.5 - x, cz + 0.5 - z) <= rad) return new int[]{cx, cz};
        }
        return null;
    }

    /** Where the whole town meets: the open ground by the middle of the map. */
    public Location meet() {
        for (int d = 7; d < 40; d++) for (int[] c : new int[][]{{0, d}, {0, -d}, {d, 0}, {-d, 0}}) if (walkable(c[0], c[1])) return at(c[0], c[1]);
        return police();
    }

    private int[] prev = new int[SIZE * SIZE];
    private int[] seen = new int[SIZE * SIZE];
    private int stamp;

    /** The way from (fx, fz) to the cell (tx, tz): a few straight legs over walkable ground, or null. */
    public List<double[]> route(double fx, double fz, int tx, int tz) {
        int sx = (int) Math.floor(fx), sz = (int) Math.floor(fz);
        if (!walkable(sx, sz) || !walkable(tx, tz)) return null;
        int start = idx(sx, sz), goal = idx(tx, tz);
        stamp++;
        ArrayDeque<Integer> q = new ArrayDeque<>();
        q.add(start);
        seen[start] = stamp;
        prev[start] = -1;
        boolean found = start == goal;
        while (!q.isEmpty() && !found) {
            int c = q.poll();
            int cx = c / SIZE - HALF, cz = c % SIZE - HALF;
            for (int[] d : DIRS8) {
                int nx = cx + d[0], nz = cz + d[1];
                if (!walkable(nx, nz)) continue;
                // no cutting corners
                if (d[0] != 0 && d[1] != 0 && (!walkable(cx + d[0], cz) || !walkable(cx, cz + d[1]))) continue;
                int n = idx(nx, nz);
                if (seen[n] == stamp) continue;
                seen[n] = stamp;
                prev[n] = c;
                if (n == goal) {
                    found = true;
                    break;
                }
                q.add(n);
            }
        }
        if (!found) return null;
        List<int[]> raw = new ArrayList<>();
        for (int c = goal; c != -1; c = prev[c]) raw.add(0, new int[]{c / SIZE - HALF, c % SIZE - HALF});
        // keep only the corners that a straight line can't skip
        List<double[]> out = new ArrayList<>();
        double cx = fx, cz = fz;
        int i = 0;
        while (i < raw.size() - 1) {
            int j = raw.size() - 1;
            while (j > i + 1 && !sight(cx, cz, raw.get(j)[0] + 0.5, raw.get(j)[1] + 0.5)) j--;
            double nx = raw.get(j)[0] + 0.5 + (walkRnd.nextDouble() - 0.5) * 0.4, nz = raw.get(j)[1] + 0.5 + (walkRnd.nextDouble() - 0.5) * 0.4;
            if (j == raw.size() - 1) {
                nx = raw.get(j)[0] + 0.5;
                nz = raw.get(j)[1] + 0.5;
            }
            out.add(new double[]{nx, nz});
            cx = nx;
            cz = nz;
            i = j;
        }
        if (out.isEmpty()) out.add(new double[]{tx + 0.5, tz + 0.5});
        return out;
    }

    private final Random walkRnd = new Random();

    /** A straight walk from a to b stays on walkable cells (with a little room to the sides). */
    private boolean sight(double ax, double az, double bx, double bz) {
        double d = Math.hypot(bx - ax, bz - az);
        int n = (int) Math.ceil(d / 0.25);
        for (int k = 0; k <= n; k++) {
            double t = n == 0 ? 0 : k / (double) n;
            double x = ax + (bx - ax) * t, z = az + (bz - az) * t;
            for (double[] o : CORNERS)
                if (!walkable((int) Math.floor(x + o[0]), (int) Math.floor(z + o[1]))) return false;
        }
        return true;
    }

    private static final double[][] CORNERS = {{0.3, 0.3}, {-0.3, 0.3}, {0.3, -0.3}, {-0.3, -0.3}};
}
