package eu.theredline.core.spb;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.block.data.BlockData;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.EntityType;
import org.bukkit.plugin.Plugin;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The Speed Builders builds: 7 x 7 x 7 (layer 0 is the floor), blocks plus mobs that stand still. Saved in
 * plugins/RedlineCore/speedbuilders.yml; the first start fills it with the built-in builds, admins add more in
 * the editor. Builds saved when the area was 5 x 5 are moved to the middle of the bigger area.
 */
public final class SbBuilds {
    public static final int SIZE = 7;
    /** Raised when built-in builds are added: a file from before gets the new ones, what admins changed or deleted stays so. */
    private static final int DEFAULTS = 4;

    /** A build's name in the viewer's language. */
    public static String label(org.bukkit.command.CommandSender viewer, String name) {
        return (eu.theredline.core.Lang.of(viewer) == eu.theredline.core.Lang.Language.EN ? SbCatalog.ENGLISH : SbCatalog.CZECH).getOrDefault(name, name);
    }

    /**
     * One build: block per cell index (x + z * SIZE + y * SIZE²), missing = air; the mobs by the cell they stand in;
     * the island floor under it (x + z * SIZE, the layer below the area; missing = the island's grass). The floor is
     * only shown, the players don't rebuild it.
     */
    public record Build(String name, Map<Integer, BlockData> blocks, Map<Integer, EntityType> mobs, Map<Integer, BlockData> floor) {
        /** Fences, walls and stairs always as they look beside each other, however they were written down. */
        public Build {
            blocks = SbJoin.all(blocks);
        }

        public Build(String name, Map<Integer, BlockData> blocks, Map<Integer, EntityType> mobs) {
            this(name, blocks, mobs, Map.of());
        }

        public Build(String name, Map<Integer, BlockData> blocks) {
            this(name, blocks, Map.of(), Map.of());
        }

        public static int index(int x, int y, int z) { return x + z * SIZE + y * SIZE * SIZE; }

        /** The most used block (the menu icon). */
        public Material icon() {
            Map<Material, Integer> n = new HashMap<>();
            for (BlockData d : blocks.values()) n.merge(d.getPlacementMaterial(), 1, Integer::sum);
            return n.entrySet().stream().max(Map.Entry.comparingByValue()).map(Map.Entry::getKey).filter(Material::isItem).orElse(Material.BRICKS);
        }
    }

    /** The spawn egg of a mob type (null = none, or one not allowed in builds). */
    public static Material egg(EntityType t) {
        if (t == null || !t.isAlive() || !t.isSpawnable()) return null;
        if (t == EntityType.WITHER || t == EntityType.ENDER_DRAGON || t == EntityType.ELDER_GUARDIAN || t == EntityType.WARDEN || t == EntityType.GIANT) return null;
        Material m = Material.matchMaterial(t.name() + "_SPAWN_EGG");
        return m != null && m.isItem() ? m : null;
    }

    /** The mob a spawn egg makes (null = not a spawn egg, or one not allowed). */
    public static EntityType mobOf(Material egg) {
        if (egg == null || !egg.name().endsWith("_SPAWN_EGG")) return null;
        try {
            EntityType t = EntityType.valueOf(egg.name().substring(0, egg.name().length() - "_SPAWN_EGG".length()));
            return egg(t) == null ? null : t;
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    private final File file;
    private final Map<String, Build> builds = new LinkedHashMap<>();
    /** Difficulty set in the editor: 0 easy, 1 medium, 2 hard. Builds without one get a guess from their size. */
    private final Map<String, Integer> difficulty = new HashMap<>();

    public static final String[] LEVELS = {"EASY", "MEDIUM", "HARD"};

    /** 0 easy, 1 medium, 2 hard: as set in the editor, else guessed from how much there is to remember and to place. */
    public int difficulty(Build b) {
        Integer set = difficulty.get(b.name());
        if (set != null) return set;
        int n = effort(b);
        return n <= 38 ? 0 : n <= 68 ? 1 : 2;
    }

    /** What has to be placed, more for every material, and for everything that has to face the right way. */
    static int effort(Build b) {
        java.util.Set<Object> kinds = new java.util.HashSet<>(b.mobs().values());
        double n = b.mobs().size() * 2;
        for (BlockData d : b.blocks().values()) {
            if (SpeedBuilders.secondary(d)) continue;
            kinds.add(d.getMaterial());
            n += d instanceof org.bukkit.block.data.Directional ? 1.5 : 1;
        }
        return (int) Math.round(n + 3 * Math.max(0, kinds.size() - 1));
    }

    public boolean difficultySet(Build b) {
        return difficulty.containsKey(b.name());
    }

    /** Easy, medium, hard and round again. */
    public int nextDifficulty(Build b) {
        int d = (difficulty(b) + 1) % 3;
        difficulty.put(b.name(), d);
        save();
        return d;
    }

    public SbBuilds(Plugin plugin) {
        this.file = new File(plugin.getDataFolder(), "speedbuilders.yml");
        int version = load();
        if (upgrade(version)) save();
    }

    /** Adds the built-in builds this file has never had; true when something changed. */
    private boolean upgrade(int version) {
        boolean fresh = builds.isEmpty();
        if (!fresh && version >= DEFAULTS) return false;
        if (fresh) for (Build b : defaults()) builds.put(b.name(), b);
        // (only those newer than the file: the others it has had, and somebody may have deleted one)
        for (SbCatalog.Entry e : SbCatalog.all()) if ((fresh || e.since() > version) && builds.putIfAbsent(e.build().name(), e.build()) == null) difficulty.put(e.build().name(), e.level());
        // the older ones sorted anew (admins can still change it in the editor)
        if (fresh || version < 3) for (String name : builds.keySet()) if (SbCatalog.LEVEL.containsKey(name)) difficulty.put(name, SbCatalog.LEVEL.get(name));
        return true;
    }

    public List<Build> all() {
        return new ArrayList<>(builds.values());
    }

    public Build get(String name) {
        return builds.get(name);
    }

    public void put(Build b) {
        builds.put(b.name(), b);
        save();
    }

    public void remove(String name) {
        builds.remove(name);
        save();
    }

    /** Reads the file; returns the version of the built-in builds it has (0 = old file or none). */
    private int load() {
        YamlConfiguration y = YamlConfiguration.loadConfiguration(file);
        // builds from the 5 x 5 area go to the middle of the 7 x 7 one
        int size = y.getInt("size", 5), shift = Math.max(0, (SIZE - size) / 2);
        var sec = y.getConfigurationSection("builds");
        if (sec == null) return 0;
        var mobSec = y.getConfigurationSection("mobs");
        var floorSec = y.getConfigurationSection("floor");
        for (String name : sec.getKeys(false)) {
            Map<Integer, BlockData> m = new HashMap<>();
            for (String line : sec.getStringList(name)) {
                int[] c = cell(line, shift);
                if (c == null) continue;
                try {
                    m.put(Build.index(c[0], c[1], c[2]), Bukkit.createBlockData(line.substring(line.indexOf('|') + 1)));
                } catch (RuntimeException ignored) {
                    // a block this version doesn't know: skip it
                }
            }
            Map<Integer, EntityType> mobs = new HashMap<>();
            if (mobSec != null) for (String line : mobSec.getStringList(name)) {
                int[] c = cell(line, shift);
                if (c == null) continue;
                try {
                    EntityType t = EntityType.valueOf(line.substring(line.indexOf('|') + 1));
                    if (egg(t) != null) mobs.put(Build.index(c[0], c[1], c[2]), t);
                } catch (IllegalArgumentException ignored) {
                    // a mob this version doesn't know
                }
            }
            Map<Integer, BlockData> floor = new HashMap<>();
            if (floorSec != null) for (String line : floorSec.getStringList(name)) {
                int bar = line.indexOf('|');
                if (bar < 0) continue;
                try {
                    String[] xz = line.substring(0, bar).split(",");
                    int x = Integer.parseInt(xz[0].trim()) + shift, z = Integer.parseInt(xz[1].trim()) + shift;
                    if (x >= 0 && z >= 0 && x < SIZE && z < SIZE) floor.put(x + z * SIZE, Bukkit.createBlockData(line.substring(bar + 1)));
                } catch (RuntimeException ignored) {
                    // broken line or a block this version doesn't know
                }
            }
            if (!m.isEmpty() || !mobs.isEmpty() || !floor.isEmpty()) builds.put(name, new Build(name, m, mobs, floor));
        }
        var diff = y.getConfigurationSection("difficulty");
        if (diff != null) for (String name : diff.getKeys(false)) difficulty.put(name, Math.max(0, Math.min(2, diff.getInt(name))));
        return y.getInt("defaults", 0);
    }

    /** "x,y,z|..." -> the cell (moved by shift on x and z), null when broken or outside the area. */
    private static int[] cell(String line, int shift) {
        int bar = line.indexOf('|');
        if (bar < 0) return null;
        String[] xyz = line.substring(0, bar).split(",");
        try {
            int x = Integer.parseInt(xyz[0].trim()) + shift, y = Integer.parseInt(xyz[1].trim()), z = Integer.parseInt(xyz[2].trim()) + shift;
            if (x < 0 || y < 0 || z < 0 || x >= SIZE || y >= SIZE || z >= SIZE) return null;
            return new int[]{x, y, z};
        } catch (RuntimeException e) {
            return null;
        }
    }

    private static String xyz(int i) {
        return (i % SIZE) + "," + (i / (SIZE * SIZE)) + "," + ((i / SIZE) % SIZE);
    }

    private void save() {
        YamlConfiguration y = new YamlConfiguration();
        y.options().setHeader(List.of("Speed Builders builds (7x7x7, layer y=0 is the first layer; mobs stand in a cell; floor: is the island floor under the area, x,z). Add and edit them in game: /admin -> Minigame editing."));
        y.set("size", SIZE);
        y.set("defaults", DEFAULTS);
        difficulty.forEach((name, d) -> { if (builds.containsKey(name)) y.set("difficulty." + name, d); });
        for (Build b : builds.values()) {
            List<String> lines = new ArrayList<>();
            b.blocks().forEach((i, d) -> lines.add(xyz(i) + "|" + d.getAsString()));
            y.set("builds." + b.name(), lines);
            if (!b.floor().isEmpty()) {
                List<String> fl = new ArrayList<>();
                b.floor().forEach((i, d) -> fl.add((i % SIZE) + "," + (i / SIZE) + "|" + d.getAsString()));
                y.set("floor." + b.name(), fl);
            }
            if (!b.mobs().isEmpty()) {
                List<String> mobs = new ArrayList<>();
                b.mobs().forEach((i, t) -> mobs.add(xyz(i) + "|" + t.name()));
                y.set("mobs." + b.name(), mobs);
            }
        }
        try {
            y.save(file);
        } catch (IOException e) {
            Bukkit.getLogger().warning("Could not save speedbuilders.yml: " + e.getMessage());
        }
    }

    // ---------------------------------------------------------------- built-in builds

    /**
     * Layers bottom to top, 7 rows (z, north first) of 7 chars (x); '.' = air, others from the palette.
     * A palette value "mob:PIG" puts a mob in that cell instead of a block.
     */
    private static Build make(String name, Map<Character, String> palette, String[]... layers) {
        Map<Integer, BlockData> m = new HashMap<>();
        Map<Integer, EntityType> mobs = new HashMap<>();
        for (int y = 0; y < layers.length; y++) for (int z = 0; z < SIZE; z++) for (int x = 0; x < SIZE; x++) {
            char c = layers[y][z].charAt(x);
            if (c == '.') continue;
            String v = palette.get(c);
            if (v.startsWith("mob:")) mobs.put(Build.index(x, y, z), EntityType.valueOf(v.substring(4)));
            else m.put(Build.index(x, y, z), Bukkit.createBlockData("minecraft:" + v));
        }
        return new Build(name, m, mobs);
    }

    private static Map<Character, String> pal(String... kv) {
        Map<Character, String> m = new HashMap<>();
        for (int i = 0; i < kv.length; i += 2) m.put(kv[i].charAt(0), kv[i + 1]);
        return m;
    }

    /** A layer of one char everywhere. */
    private static String[] all(char c) {
        String row = String.valueOf(c).repeat(SIZE);
        return new String[]{row, row, row, row, row, row, row};
    }

    /** A layer with one char in the middle. */
    private static String[] mid(char c) {
        String e = ".......";
        return new String[]{e, e, e, "..." + c + "...", e, e, e};
    }

    private static List<Build> defaults() {
        String e = ".......";
        List<Build> l = new ArrayList<>();
        l.add(make("Strom", pal("g", "grass_block", "l", "oak_log[axis=y]", "f", "oak_leaves[persistent=true]", "C", "mob:CHICKEN"),
                all('g'),
                new String[]{e, ".C.....", e, "...l...", e, e, e},
                mid('l'),
                new String[]{e, ".fffff.", ".fffff.", ".fflff.", ".fffff.", ".fffff.", e},
                new String[]{e, "..fff..", ".fffff.", ".fflff.", ".fffff.", "..fff..", e},
                new String[]{e, e, "..fff..", "..fff..", "..fff..", e, e},
                mid('f')));
        l.add(make("Houba", pal("p", "podzol", "s", "mushroom_stem", "r", "red_mushroom_block", "M", "mob:MOOSHROOM"),
                all('p'),
                new String[]{e, e, e, "...s...", e, ".M.....", e},
                mid('s'),
                mid('s'),
                new String[]{e, ".rrrrr.", ".rrrrr.", ".rrrrr.", ".rrrrr.", ".rrrrr.", e},
                new String[]{e, e, "..rrr..", "..rrr..", "..rrr..", e, e}));
        l.add(make("Fontána", pal("b", "stone_bricks", "w", "water", "c", "chiseled_stone_bricks", "l", "sea_lantern"),
                all('b'),
                new String[]{"bbbbbbb", "bwwwwwb", "bwwwwwb", "bwwcwwb", "bwwwwwb", "bwwwwwb", "bbbbbbb"},
                mid('c'),
                mid('c'),
                mid('l')));
        l.add(make("Sněhulák", pal("s", "snow_block", "w", "white_concrete", "o", "oak_fence", "p", "carved_pumpkin[facing=south]", "c", "coal_block", "G", "mob:SNOW_GOLEM"),
                all('s'),
                new String[]{"G......", e, "..www..", "..www..", "..www..", e, e},
                new String[]{e, e, "..www..", "..www..", "..www..", e, e},
                new String[]{e, e, e, "..owo..", e, e, e},
                mid('p'),
                mid('c')));
        l.add(make("Barevná věž", pal("w", "white_wool", "r", "red_wool", "o", "orange_wool", "y", "yellow_wool", "l", "lime_wool", "b", "light_blue_wool", "m", "magenta_wool"),
                new String[]{"wrwrwrw", "rwrwrwr", "wrwrwrw", "rwrwrwr", "wrwrwrw", "rwrwrwr", "wrwrwrw"},
                new String[]{"b.....b", e, e, "...r...", e, e, "b.....b"},
                mid('o'),
                mid('y'),
                mid('l'),
                mid('b'),
                mid('m')));
        l.add(make("Květinový záhon", pal("g", "grass_block", "p", "poppy", "d", "dandelion", "c", "cornflower", "a", "allium", "o", "oak_fence",
                        "r", "rose_bush[half=lower]", "R", "rose_bush[half=upper]", "E", "mob:BEE"),
                all('g'),
                new String[]{"ooooooo", "opdcdpo", "odpapdo", "ocaraco", "odpapdo", "opdcdpo", "ooo.ooo"},
                new String[]{e, ".E.....", e, "...R...", e, e, e}));
        l.add(make("Lampa", pal("g", "gravel", "s", "stone_bricks", "f", "dark_oak_fence", "l", "glowstone", "b", "stone_brick_slab[type=bottom]",
                        "n", "lantern[hanging=true]", "C", "mob:CAT"),
                new String[]{"ggggggg", "gsssssg", "gsssssg", "gsssssg", "gsssssg", "gsssssg", "ggggggg"},
                new String[]{e, e, e, "...f...", e, ".C.....", e},
                mid('f'),
                new String[]{e, e, e, "..nfn..", e, e, e},
                new String[]{e, e, e, "..flf..", e, e, e},
                mid('b')));
        l.add(make("Domeček", pal("p", "oak_planks", "c", "oak_log[axis=y]", "w", "oak_planks", "g", "glass", "r", "spruce_planks", "s", "spruce_slab[type=bottom]",
                        "d", "oak_door[half=lower,facing=north,hinge=left]", "D", "oak_door[half=upper,facing=north,hinge=left]",
                        "B", "red_bed[part=head,facing=north]", "b", "red_bed[part=foot,facing=north]", "t", "crafting_table"),
                all('p'),
                new String[]{"cwwwwwc", "wB....w", "wb...tw", "w.....w", "w.....w", "w.....w", "cwwdwwc"},
                new String[]{"cwgggwc", "w.....w", "g.....g", "g.....g", "g.....g", "w.....w", "cwwDwwc"},
                new String[]{"cwwwwwc", "w.....w", "w.....w", "w.....w", "w.....w", "w.....w", "cwwwwwc"},
                all('r'),
                new String[]{e, ".sssss.", ".sssss.", ".sssss.", ".sssss.", ".sssss.", e},
                new String[]{e, e, e, "..sss..", e, e, e}));
        l.add(make("Dýňové pole", pal("d", "coarse_dirt", "f", "farmland", "p", "pumpkin", "m", "melon", "h", "hay_block[axis=y]", "w", "wheat[age=7]", "P", "mob:PIG"),
                new String[]{"ddddddd", "dffpffd", "dmfffmd", "dfpfpfd", "dffmffd", "dpfffpd", "ddddddd"},
                new String[]{"h.....h", ".ww.ww.", "..www..", ".w.P.w.", ".ww.ww.", "..www..", "h.....h"},
                new String[]{"h......", e, e, e, e, e, "......h"}));
        l.add(make("Ohniště", pal("g", "grass_block", "c", "cobblestone", "f", "campfire[facing=north,lit=true]", "l", "oak_log[axis=x]", "z", "oak_log[axis=z]", "S", "mob:SHEEP"),
                new String[]{"ggggggg", "ggcccgg", "gcccccg", "gcccccg", "gcccccg", "ggcccgg", "ggggggg"},
                new String[]{".lllll.", "zS....z", "z.....z", "z..f..z", "z.....z", "z.....z", ".lllll."}));
        l.add(make("Studna", pal("g", "grass_block", "c", "cobblestone", "w", "water", "f", "oak_fence", "s", "spruce_slab[type=bottom]"),
                new String[]{"ggggggg", "gcccccg", "gcwwwcg", "gcwwwcg", "gcwwwcg", "gcccccg", "ggggggg"},
                new String[]{e, ".ccccc.", ".c...c.", ".c...c.", ".c...c.", ".ccccc.", e},
                new String[]{e, ".f...f.", e, e, e, ".f...f.", e},
                new String[]{e, ".f...f.", e, e, e, ".f...f.", e},
                new String[]{e, ".sssss.", ".sssss.", ".sssss.", ".sssss.", ".sssss.", e},
                new String[]{e, e, "..sss..", "..sss..", "..sss..", e, e}));
        l.add(make("Tržní stánek", pal("p", "spruce_planks", "l", "oak_log[axis=y]", "b", "barrel[facing=up]", "m", "melon", "q", "pumpkin",
                        "r", "red_wool", "w", "white_wool", "V", "mob:VILLAGER"),
                all('p'),
                new String[]{"l.....l", "...V...", e, ".bbbbb.", "l.....l", e, e},
                new String[]{"l.....l", e, e, ".m.q.m.", "l.....l", e, e},
                new String[]{"l.....l", e, e, e, "l.....l", e, e},
                new String[]{"rwrwrwr", "rwrwrwr", "rwrwrwr", "rwrwrwr", "rwrwrwr", e, e}));
        l.add(make("Hřbitov", pal("g", "grass_block", "c", "coarse_dirt", "i", "iron_bars", "t", "mossy_cobblestone_wall", "n", "lantern",
                        "Z", "mob:ZOMBIE", "K", "mob:SKELETON"),
                new String[]{"gggcggg", "gggcggg", "gggcggg", "gggcggg", "gggcggg", "gggcggg", "gggcggg"},
                new String[]{"iiiiiii", "it.t.ti", "i.....i", "iK.Z..i", "i.....i", "it.t.ti", "iii.iii"},
                new String[]{"n.....n", e, e, e, e, e, "n.....n"}));
        return l;
    }
}
