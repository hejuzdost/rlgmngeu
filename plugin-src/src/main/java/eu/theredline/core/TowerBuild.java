package eu.theredline.core;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.data.BlockData;
import org.bukkit.plugin.Plugin;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

/**
 * The blocks of Roguelike Tower: the five phases' palettes and the rooms built from them.
 * <p>
 * A room is planned in memory first ({@link Plan}: every block it will have), then placed a few thousand blocks a tick,
 * and remembered so it can be taken down again when its cell is needed for a later floor. Spawn points, the exit, the
 * parkour path, trap vents and puzzle tiles all come out of the plan, so the game logic and the blocks always agree.
 * <p>
 * The rooms are meant to look lived in, not generated: the floor is worn in patches and cracked, the walls have
 * niches, windows, banners, sconces and creepers growing on them, some pillars stand broken in their own rubble, the
 * ceiling is vaulted with chandeliers, and every phase has its own clutter (crates and hay in the citadel, tombs and
 * puddles in the crypts, anvils and lava channels in the forge, crystals and star maps in the observatory, gold and
 * thrones in the crown) - placed by chance, never in rows.
 * <p>
 * Local coordinates of a room: x and z 0..40 (walls on 0 and 40, the exit gate in the north wall z=0, the entrance in
 * the south wall z=40), y 0 is the floor, the play space y 1..15, the ceiling y 16. Pits go down to y -6.
 */
final class TowerBuild {

    static final int SIZE = 41, H = 16, MID = 20;

    // ================================================================ the five phases

    enum Theme {
        RUINS("Rozbořená citadela", "The Fallen Citadel", "<#c9bfa8>", net.kyori.adventure.bossbar.BossBar.Color.WHITE),
        CRYPT("Zaplavené krypty", "The Drowned Crypts", "<#4fd1c5>", net.kyori.adventure.bossbar.BossBar.Color.BLUE),
        FORGE("Pekelná kovárna", "The Infernal Forge", "<#ff7a2f>", net.kyori.adventure.bossbar.BossBar.Color.YELLOW),
        ASTRAL("Hvězdná observatoř", "The Astral Observatory", "<#c38bff>", net.kyori.adventure.bossbar.BossBar.Color.PURPLE),
        CROWN("Rudá koruna", "The Redline Crown", "<#ff3b3b>", net.kyori.adventure.bossbar.BossBar.Color.RED);

        final String cs, en, color;
        final net.kyori.adventure.bossbar.BossBar.Color bar;

        Theme(String cs, String en, String color, net.kyori.adventure.bossbar.BossBar.Color bar) {
            this.cs = cs;
            this.en = en;
            this.color = color;
            this.bar = bar;
        }

        String name(Lang.Language l) {
            return l == Lang.Language.CS ? cs : en;
        }

        Palette palette() {
            return PALETTES.get(this);
        }
    }

    /** The materials of a phase. Arrays are weighted mixes (a material twice is twice as likely). */
    static final class Palette {
        Material[] floor, wall, ceiling, wear;
        Material accent, trim, pillar, cap, light, glow, gate, rail, carpet, pit, puzzleOff, puzzleOn, altar, rubble, window;
        Material[] decor;
        String stairs, slab, lantern, torch, banner, creeper;
        Material plant, planter;
    }

    private static final Map<Theme, Palette> PALETTES = new HashMap<>();

    static {
        Palette p = new Palette();
        p.floor = new Material[]{Material.STONE_BRICKS, Material.STONE_BRICKS, Material.STONE_BRICKS, Material.CRACKED_STONE_BRICKS, Material.MOSSY_STONE_BRICKS, Material.ANDESITE};
        p.wear = new Material[]{Material.MOSS_BLOCK, Material.COBBLESTONE, Material.MOSSY_COBBLESTONE, Material.GRAVEL, Material.COARSE_DIRT, Material.PACKED_MUD};
        p.wall = new Material[]{Material.STONE_BRICKS, Material.STONE_BRICKS, Material.STONE_BRICKS, Material.MOSSY_STONE_BRICKS, Material.CRACKED_STONE_BRICKS, Material.TUFF_BRICKS};
        p.ceiling = new Material[]{Material.SPRUCE_PLANKS, Material.SPRUCE_PLANKS, Material.DARK_OAK_PLANKS};
        p.accent = Material.POLISHED_ANDESITE;
        p.trim = Material.CHISELED_STONE_BRICKS;
        p.pillar = Material.STRIPPED_SPRUCE_LOG;
        p.cap = Material.STONE_BRICKS;
        p.light = Material.LANTERN;
        p.glow = Material.LANTERN;
        p.gate = Material.IRON_BARS;
        p.rail = Material.COBBLESTONE_WALL;
        p.carpet = Material.BROWN_CARPET;
        p.pit = Material.WATER;
        p.puzzleOff = Material.MOSSY_COBBLESTONE;
        p.puzzleOn = Material.GLOWSTONE;
        p.altar = Material.CHISELED_STONE_BRICKS;
        p.rubble = Material.COBBLESTONE;
        p.window = Material.GLASS_PANE;
        p.decor = new Material[]{Material.BARREL, Material.HAY_BLOCK, Material.COMPOSTER, Material.SKELETON_SKULL, Material.COBWEB};
        p.stairs = "stone_brick_stairs";
        p.slab = "stone_brick_slab";
        p.lantern = "lantern";
        p.torch = "wall_torch";
        p.banner = "brown_wall_banner";
        p.creeper = "vine";
        p.plant = Material.FERN;
        p.planter = Material.MOSS_BLOCK;
        PALETTES.put(Theme.RUINS, p);

        p = new Palette();
        p.floor = new Material[]{Material.PRISMARINE_BRICKS, Material.PRISMARINE_BRICKS, Material.DARK_PRISMARINE, Material.PRISMARINE};
        p.wear = new Material[]{Material.MUD, Material.MUDDY_MANGROVE_ROOTS, Material.CLAY, Material.SAND, Material.MOSS_BLOCK};
        p.wall = new Material[]{Material.DARK_PRISMARINE, Material.DARK_PRISMARINE, Material.PRISMARINE_BRICKS, Material.PRISMARINE, Material.MUD_BRICKS};
        p.ceiling = new Material[]{Material.DARK_PRISMARINE, Material.PRISMARINE_BRICKS, Material.MUD_BRICKS};
        p.accent = Material.CHISELED_TUFF_BRICKS;
        p.trim = Material.POLISHED_TUFF;
        p.pillar = Material.PRISMARINE_BRICKS;
        p.cap = Material.CHISELED_TUFF;
        p.light = Material.SOUL_LANTERN;
        p.glow = Material.SEA_LANTERN;
        p.gate = Material.IRON_BARS;
        p.rail = Material.PRISMARINE_WALL;
        p.carpet = Material.CYAN_CARPET;
        p.pit = Material.WATER;
        p.puzzleOff = Material.DARK_PRISMARINE;
        p.puzzleOn = Material.SEA_LANTERN;
        p.altar = Material.CHISELED_TUFF;
        p.rubble = Material.PRISMARINE;
        p.window = Material.CYAN_STAINED_GLASS_PANE;
        p.decor = new Material[]{Material.WITHER_SKELETON_SKULL, Material.SKELETON_SKULL, Material.BONE_BLOCK, Material.DECORATED_POT, Material.CANDLE};
        p.stairs = "dark_prismarine_stairs";
        p.slab = "prismarine_brick_slab";
        p.lantern = "soul_lantern";
        p.torch = "soul_wall_torch";
        p.banner = "cyan_wall_banner";
        p.creeper = "glow_lichen";
        p.plant = Material.SEA_PICKLE;
        p.planter = Material.MUD;
        PALETTES.put(Theme.CRYPT, p);

        p = new Palette();
        p.floor = new Material[]{Material.POLISHED_BLACKSTONE_BRICKS, Material.POLISHED_BLACKSTONE_BRICKS, Material.CRACKED_POLISHED_BLACKSTONE_BRICKS, Material.POLISHED_BLACKSTONE};
        p.wear = new Material[]{Material.BLACKSTONE, Material.BASALT, Material.SOUL_SOIL, Material.NETHERRACK, Material.GILDED_BLACKSTONE};
        p.wall = new Material[]{Material.POLISHED_BLACKSTONE_BRICKS, Material.POLISHED_BLACKSTONE_BRICKS, Material.BLACKSTONE, Material.NETHER_BRICKS, Material.CRACKED_POLISHED_BLACKSTONE_BRICKS};
        p.ceiling = new Material[]{Material.BASALT, Material.POLISHED_BLACKSTONE, Material.BLACKSTONE};
        p.accent = Material.POLISHED_BLACKSTONE;
        p.trim = Material.CHISELED_POLISHED_BLACKSTONE;
        p.pillar = Material.POLISHED_BASALT;
        p.cap = Material.CHISELED_NETHER_BRICKS;
        p.light = Material.LANTERN;
        p.glow = Material.SHROOMLIGHT;
        p.gate = Material.IRON_BARS;
        p.rail = Material.POLISHED_BLACKSTONE_WALL;
        p.carpet = Material.ORANGE_CARPET;
        p.pit = Material.LAVA;
        p.puzzleOff = Material.BLACKSTONE;
        p.puzzleOn = Material.OCHRE_FROGLIGHT;
        p.altar = Material.ANVIL;
        p.rubble = Material.BLACKSTONE;
        p.window = Material.ORANGE_STAINED_GLASS_PANE;
        p.decor = new Material[]{Material.ANVIL, Material.BLAST_FURNACE, Material.SMITHING_TABLE, Material.GRINDSTONE, Material.CAULDRON};
        p.stairs = "polished_blackstone_brick_stairs";
        p.slab = "polished_blackstone_brick_slab";
        p.lantern = "lantern";
        p.torch = "wall_torch";
        p.banner = "orange_wall_banner";
        p.creeper = "weeping_vines";
        p.plant = Material.CRIMSON_ROOTS;
        p.planter = Material.CRIMSON_NYLIUM;
        PALETTES.put(Theme.FORGE, p);

        p = new Palette();
        p.floor = new Material[]{Material.PURPUR_BLOCK, Material.PURPUR_BLOCK, Material.END_STONE_BRICKS, Material.CALCITE};
        p.wear = new Material[]{Material.AMETHYST_BLOCK, Material.END_STONE, Material.SMOOTH_BASALT, Material.CALCITE, Material.OBSIDIAN};
        p.wall = new Material[]{Material.END_STONE_BRICKS, Material.END_STONE_BRICKS, Material.PURPUR_BLOCK, Material.CALCITE};
        p.ceiling = new Material[]{Material.PURPUR_BLOCK, Material.OBSIDIAN, Material.CRYING_OBSIDIAN};
        p.accent = Material.SMOOTH_QUARTZ;
        p.trim = Material.PURPUR_PILLAR;
        p.pillar = Material.PURPUR_PILLAR;
        p.cap = Material.CHISELED_QUARTZ_BLOCK;
        p.light = Material.SOUL_LANTERN;
        p.glow = Material.PEARLESCENT_FROGLIGHT;
        p.gate = Material.PURPLE_STAINED_GLASS_PANE;
        p.rail = Material.END_STONE_BRICK_WALL;
        p.carpet = Material.PURPLE_CARPET;
        p.pit = Material.AIR;
        p.puzzleOff = Material.CRYING_OBSIDIAN;
        p.puzzleOn = Material.PEARLESCENT_FROGLIGHT;
        p.altar = Material.ENCHANTING_TABLE;
        p.rubble = Material.END_STONE;
        p.window = Material.PURPLE_STAINED_GLASS_PANE;
        p.decor = new Material[]{Material.AMETHYST_CLUSTER, Material.LARGE_AMETHYST_BUD, Material.LECTERN, Material.BOOKSHELF, Material.ENDER_CHEST};
        p.stairs = "purpur_stairs";
        p.slab = "purpur_slab";
        p.lantern = "soul_lantern";
        p.torch = "soul_wall_torch";
        p.banner = "purple_wall_banner";
        p.creeper = "glow_lichen";
        p.plant = Material.AMETHYST_CLUSTER;
        p.planter = Material.END_STONE;
        PALETTES.put(Theme.ASTRAL, p);

        p = new Palette();
        p.floor = new Material[]{Material.POLISHED_BLACKSTONE, Material.POLISHED_BLACKSTONE, Material.POLISHED_DEEPSLATE, Material.DEEPSLATE_TILES};
        p.wear = new Material[]{Material.RED_NETHER_BRICKS, Material.NETHER_BRICKS, Material.BLACKSTONE, Material.CRACKED_DEEPSLATE_TILES};
        p.wall = new Material[]{Material.RED_NETHER_BRICKS, Material.RED_NETHER_BRICKS, Material.RED_NETHER_BRICKS, Material.NETHER_BRICKS, Material.CRACKED_NETHER_BRICKS};
        p.ceiling = new Material[]{Material.DEEPSLATE_TILES, Material.POLISHED_BLACKSTONE, Material.BLACK_CONCRETE};
        p.accent = Material.RED_CONCRETE;
        p.trim = Material.GOLD_BLOCK;
        p.pillar = Material.QUARTZ_PILLAR;
        p.cap = Material.CHISELED_QUARTZ_BLOCK;
        p.light = Material.LANTERN;
        p.glow = Material.REDSTONE_LAMP;
        p.gate = Material.RED_STAINED_GLASS_PANE;
        p.rail = Material.RED_NETHER_BRICK_WALL;
        p.carpet = Material.RED_CARPET;
        p.pit = Material.AIR;
        p.puzzleOff = Material.BLACK_CONCRETE;
        p.puzzleOn = Material.REDSTONE_BLOCK;
        p.altar = Material.GOLD_BLOCK;
        p.rubble = Material.NETHER_BRICKS;
        p.window = Material.RED_STAINED_GLASS_PANE;
        p.decor = new Material[]{Material.DECORATED_POT, Material.GILDED_BLACKSTONE, Material.RAW_GOLD_BLOCK, Material.RED_CANDLE, Material.FLOWER_POT};
        p.stairs = "red_nether_brick_stairs";
        p.slab = "red_nether_brick_slab";
        p.lantern = "lantern";
        p.torch = "wall_torch";
        p.banner = "red_wall_banner";
        p.creeper = "weeping_vines";
        p.plant = Material.CRIMSON_FUNGUS;
        p.planter = Material.CRIMSON_NYLIUM;
        PALETTES.put(Theme.CROWN, p);
    }

    // ================================================================ layouts

    enum Layout {
        /** A long hall with pillars, some of them broken: cover from arrows. */
        HALL,
        /** Raised corner terraces with stairs. */
        TERRACE,
        /** A round arena with a dais in the middle and columns round it. */
        RING,
        /** Planters, low walls to hide behind and a fountain. */
        COURT,
        /** Four solid blocks leave a cross of corridors and a plaza. */
        CROSS,
        /** A sunken middle with bridges over it. */
        BRIDGES,
        /** Boss arena: open floor, a throne, great columns. */
        ARENA,
        /** A corridor between walls with trap vents. */
        GAUNTLET,
        /** A pit with a path of platforms over it. */
        PARKOUR,
        /** Hall with a puzzle board. */
        PUZZLE,
        /** A quiet shrine: altar, chests, candles. */
        SHRINE,
        // the hand-designed rooms (TowerRooms): three fighting rooms and a boss hall for every phase
        GATEHOUSE, CHAPEL, BARRACKS, VARN_HALL,
        OSSUARY, FLOODED_NAVE, FAMILY_TOMB, MORRA_SANCTUM,
        SMELTERY, ANVIL_HALL, MAGMA_WORKS, IGNAR_FOUNDRY,
        ORRERY, LIBRARY, GEODE, KAEL_DOME,
        BANQUET, TREASURY, GALLERY, THRONE_ROOM
    }

    /** The fighting rooms of a phase. */
    static Layout[] designs(Theme t) {
        return switch (t) {
            case RUINS -> new Layout[]{Layout.GATEHOUSE, Layout.CHAPEL, Layout.BARRACKS};
            case CRYPT -> new Layout[]{Layout.OSSUARY, Layout.FLOODED_NAVE, Layout.FAMILY_TOMB};
            case FORGE -> new Layout[]{Layout.SMELTERY, Layout.ANVIL_HALL, Layout.MAGMA_WORKS};
            case ASTRAL -> new Layout[]{Layout.ORRERY, Layout.LIBRARY, Layout.GEODE};
            case CROWN -> new Layout[]{Layout.BANQUET, Layout.TREASURY, Layout.GALLERY};
        };
    }

    /** The boss hall of a phase. */
    static Layout bossArena(Theme t) {
        return switch (t) {
            case RUINS -> Layout.VARN_HALL;
            case CRYPT -> Layout.MORRA_SANCTUM;
            case FORGE -> Layout.IGNAR_FOUNDRY;
            case ASTRAL -> Layout.KAEL_DOME;
            case CROWN -> Layout.THRONE_ROOM;
        };
    }

    /** What a planned room offers the game. */
    static final class Plan {
        final Map<Long, BlockData> blocks = new LinkedHashMap<>();
        final List<int[]> spawns = new ArrayList<>();
        final List<int[]> vents = new ArrayList<>();
        final List<int[]> arrowSlits = new ArrayList<>();
        final List<int[]> path = new ArrayList<>();
        final List<int[]> tiles = new ArrayList<>();
        final List<int[]> chests = new ArrayList<>();
        /** Hidden chests to loot once the room is clear: x, y, z, kind (0 chest, 1 barrel, 2 a rare vault). */
        final List<int[]> stashes = new ArrayList<>();
        /** Spots where the room's ambience (drips, embers, motes) comes from. */
        final List<int[]> ambience = new ArrayList<>();
        int[] checkpoint, altar, finish;
        int pitTop = Integer.MIN_VALUE;
        final Theme theme;
        final Layout layout;
        /** Kept clear: the way from the entrance to the exit and round the gates. */
        final boolean[][] keep = new boolean[SIZE][SIZE];

        Plan(Theme theme, Layout layout) {
            this.theme = theme;
            this.layout = layout;
        }

        void set(int x, int y, int z, BlockData d) {
            blocks.put(key(x, y, z), d);
        }

        void set(int x, int y, int z, Material m) {
            set(x, y, z, m.createBlockData());
        }

        BlockData get(int x, int y, int z) {
            return blocks.get(key(x, y, z));
        }

        boolean solid(int x, int y, int z) {
            BlockData d = get(x, y, z);
            return d != null && d.getMaterial().isSolid();
        }

        boolean empty(int x, int y, int z) {
            BlockData d = get(x, y, z);
            return d == null || d.getMaterial().isAir();
        }

        boolean free(int x, int y, int z) {
            BlockData d = get(x, y, z);
            if (d == null || d.getMaterial().isAir()) return true;
            Material m = d.getMaterial();
            String n = m.name();
            return !m.isSolid() && m != Material.WATER && m != Material.LAVA && !n.endsWith("_WALL") && !n.endsWith("FENCE") && !n.endsWith("PANE")
                    && m != Material.IRON_BARS && m != Material.COBWEB && !n.contains("CAMPFIRE");
        }

        boolean kept(int x, int z) {
            return x >= 0 && z >= 0 && x < SIZE && z < SIZE && keep[x][z];
        }
    }

    static long key(int x, int y, int z) {
        return ((long) (x + 30_000_000) & 0x3FFFFFFL) << 38 | ((long) (z + 30_000_000) & 0x3FFFFFFL) << 12 | (y + 2048) & 0xFFFL;
    }

    static int kx(long k) {
        return (int) (k >>> 38 & 0x3FFFFFFL) - 30_000_000;
    }

    static int kz(long k) {
        return (int) (k >>> 12 & 0x3FFFFFFL) - 30_000_000;
    }

    static int ky(long k) {
        return (int) (k & 0xFFFL) - 2048;
    }

    static BlockData bd(String s) {
        try {
            return Bukkit.createBlockData("minecraft:" + s);
        } catch (IllegalArgumentException e) {
            return Material.AIR.createBlockData();
        }
    }

    private static Material pick(Material[] arr, Random r) {
        return arr[r.nextInt(arr.length)];
    }

    /** Smooth value noise 0..1 (for worn patches that look grown, not scattered). */
    static double noise(long seed, double x, double z) {
        int x0 = (int) Math.floor(x), z0 = (int) Math.floor(z);
        double fx = x - x0, fz = z - z0;
        fx = fx * fx * (3 - 2 * fx);
        fz = fz * fz * (3 - 2 * fz);
        double a = hash(seed, x0, z0), b = hash(seed, x0 + 1, z0), c = hash(seed, x0, z0 + 1), d = hash(seed, x0 + 1, z0 + 1);
        return (a + (b - a) * fx) + ((c + (d - c) * fx) - (a + (b - a) * fx)) * fz;
    }

    private static double hash(long seed, int x, int z) {
        long h = seed ^ x * 0x9E3779B97F4A7C15L ^ z * 0xC2B2AE3D27D4EB4FL;
        h ^= h >>> 31;
        h *= 0xBF58476D1CE4E5B9L;
        h ^= h >>> 29;
        return (h >>> 11) / (double) (1L << 53);
    }

    // ================================================================ planning a room

    /** Plans a whole room (shell, gates, layout, clutter, life) in local coordinates. */
    static Plan plan(Theme theme, Layout layout, long seed) {
        Random r = new Random(seed);
        Plan pl = new Plan(theme, layout);
        Palette p = theme.palette();
        // a hand-designed room: drawn completely by TowerRooms, then only its hidden chests and the enemies' places
        if (TowerRooms.design(pl, r, seed)) {
            stash(pl, r);
            spawnPoints(pl);
            return pl;
        }
        // the walkway from the entrance to the exit stays clear, and round both gates
        for (int z = 0; z < SIZE; z++) for (int x = MID - 2; x <= MID + 2; x++) pl.keep[x][z] = true;
        for (int x = MID - 5; x <= MID + 5; x++) for (int z : new int[]{1, 2, 3, 4, SIZE - 5, SIZE - 4, SIZE - 3, SIZE - 2}) pl.keep[x][z] = true;
        // the mechanical rooms get the phase's own frame; the old generic layouts keep the old shell
        boolean mechanical = layout == Layout.GAUNTLET || layout == Layout.PARKOUR || layout == Layout.PUZZLE || layout == Layout.SHRINE;
        if (mechanical) TowerRooms.frame(pl, r, seed);
        else shell(pl, p, r, seed);
        switch (layout) {
            case HALL -> hall(pl, p, r);
            case TERRACE -> terrace(pl, p, r);
            case RING -> ring(pl, p, r, false);
            case COURT -> court(pl, p, r);
            case CROSS -> cross(pl, p, r);
            case BRIDGES -> bridges(pl, p, r);
            case ARENA -> ring(pl, p, r, true);
            case GAUNTLET -> gauntlet(pl, p, r);
            case PARKOUR -> parkour(pl, p, r);
            case PUZZLE -> puzzle(pl, p, r);
            case SHRINE -> shrine(pl, p, r);
        }
        if (!mechanical) {
            clutter(pl, p, r);
            life(pl, p, r);
        }
        stash(pl, r);
        if (layout != Layout.PARKOUR && layout != Layout.GAUNTLET) spawnPoints(pl);
        return pl;
    }

    /** Floor, walls with buttresses, niches, windows and banners, a vaulted ceiling with chandeliers, the gates. */
    private static void shell(Plan pl, Palette p, Random r, long seed) {
        int last = SIZE - 1;
        // the floor: the phase's stone, worn into patches where people walked and water stood, cracks, a border
        for (int x = 1; x < last; x++)
            for (int z = 1; z < last; z++) {
                double n = noise(seed, x / 6.0, z / 6.0), n2 = noise(seed + 7, x / 2.5, z / 2.5);
                Material m;
                if (x == 1 || z == 1 || x == last - 1 || z == last - 1) m = p.trim;
                else if (n > 0.68) m = p.wear[(int) (n2 * p.wear.length) % p.wear.length];
                else if (n > 0.6 && n2 > 0.5) m = pick(p.wear, r);
                else if (n2 > 0.9) m = p.accent;
                else m = pick(p.floor, r);
                pl.set(x, 0, z, m);
                pl.set(x, -1, z, p.floor[0]);
            }
        // the walls: a base course, a string course at 7, the rest the phase's masonry with some weathering
        for (int i = 0; i < SIZE; i++)
            for (int y = -1; y <= H; y++) {
                double n = noise(seed + 3, i / 3.0, y / 3.0);
                Material m = y <= 1 || y == 8 || y == H ? p.trim : n > 0.72 ? pick(p.wear, r) : pick(p.wall, r);
                pl.set(i, y, 0, m);
                pl.set(i, y, last, m);
                pl.set(0, y, i, m);
                pl.set(last, y, i, m);
            }
        // buttresses with arches between them; between every pair either a niche, a window, a banner or plain wall
        int[] posts = {4, 9, 14, 26, 31, 36};
        for (int side = 0; side < 4; side++) {
            for (int k = 0; k < posts.length; k++) {
                int a = posts[k];
                for (int y = 1; y < H; y++) {
                    Material m = y == 1 || y == H - 1 ? p.cap : y == 8 ? p.trim : p.pillar;
                    wallSet(pl, side, a, 1, y, m);
                }
                // a corbel stair under the vault and a light on the buttress
                wallSet(pl, side, a, 2, H - 1, bd(p.stairs + "[facing=" + inward(side) + ",half=top]"));
                if (r.nextInt(3) > 0) wallSet(pl, side, a, 2, 5, bd(p.torch + "[facing=" + inwardFacing(side) + "]"));
            }
            // the bays between the buttresses
            int[][] bays = {{5, 8}, {10, 13}, {27, 30}, {32, 35}};
            for (int[] bay : bays) {
                int mid = (bay[0] + bay[1]) / 2;
                // an arch along the top of the bay
                for (int a = bay[0]; a <= bay[1]; a++) wallSet(pl, side, a, 1, H - 2, bd(p.stairs + "[facing=" + inward(side) + ",half=top]"));
                int kind = r.nextInt(6);
                switch (kind) {
                    case 0, 1 -> {
                        // a tall window with a sill
                        for (int a = mid; a <= mid + 1; a++) {
                            for (int y = 9; y <= 13; y++) wallSet(pl, side, a, 0, y, p.window);
                            wallSet(pl, side, a, 1, 8, bd(p.slab + "[type=top]"));
                        }
                    }
                    case 2 -> {
                        // a niche with something in it
                        for (int a = mid; a <= mid + 1; a++) for (int y = 2; y <= 4; y++) wallSet(pl, side, a, 0, y, Material.AIR);
                        for (int a = mid; a <= mid + 1; a++) wallSet(pl, side, a, -1, 2, p.cap);
                        for (int a = mid; a <= mid + 1; a++) for (int y = 2; y <= 5; y++) wallSet(pl, side, a, -1, y + 1, y == 5 ? p.trim : pick(p.wall, r));
                        wallSet(pl, side, mid, 0, 2, p.decor[r.nextInt(p.decor.length)] == Material.COBWEB ? Material.CANDLE.createBlockData() : decor(p, r));
                        wallSet(pl, side, mid + 1, 0, 2, bd("candle[candles=" + (1 + r.nextInt(4)) + ",lit=true]"));
                    }
                    case 3 -> {
                        // banners
                        wallSet(pl, side, mid, 1, 7, bd(p.banner + "[facing=" + inwardFacing(side) + "]"));
                        wallSet(pl, side, mid + 1, 1, 7, bd(p.banner + "[facing=" + inwardFacing(side) + "]"));
                    }
                    case 4 -> {
                        // a crack with rubble at its foot
                        for (int y = 2 + r.nextInt(3); y < 10; y += 1 + r.nextInt(2)) wallSet(pl, side, mid + r.nextInt(2), 0, y, p.rubble);
                        wallSet(pl, side, mid, 1, 1, bd(p.slab + "[type=bottom]"));
                        if (r.nextBoolean()) wallSet(pl, side, mid + 1, 1, 1, p.rubble);
                    }
                    default -> {
                        // something leaning on the wall
                        wallSet(pl, side, mid, 1, 1, decor(p, r));
                        if (r.nextBoolean()) wallSet(pl, side, mid + 1, 1, 1, decor(p, r));
                    }
                }
            }
        }
        // a vaulted ceiling: it steps in along the walls, ribs across, a skylight or a chandelier in the bays
        for (int x = 0; x < SIZE; x++)
            for (int z = 0; z < SIZE; z++) {
                int edge = Math.min(Math.min(x, z), Math.min(last - x, last - z));
                boolean rib = x % 10 == 0 || z % 10 == 0;
                pl.set(x, H, z, rib ? p.trim : pick(p.ceiling, r));
                if (edge == 2 && x > 1 && z > 1 && x < last - 1 && z < last - 1) pl.set(x, H - 1, z, bd(p.slab + "[type=top]"));
            }
        for (int cx = 10; cx < SIZE - 1; cx += 10)
            for (int cz = 10; cz < SIZE - 1; cz += 10) chandelier(pl, p, r, cx, cz, 3 + r.nextInt(2));
        // the north exit: a three-wide gate in an arch, the vestibule behind it
        for (int x = MID - 3; x <= MID + 3; x++) for (int y = 1; y <= 6; y++) pl.set(x, y, 0, Math.abs(x - MID) == 3 || y == 6 ? p.cap : p.trim);
        for (int x = MID - 1; x <= MID + 1; x++) for (int y = 1; y <= 4; y++) pl.set(x, y, 0, p.gate);
        for (int x = MID - 2; x <= MID + 2; x += 4) pl.set(x, 5, 1, bd(p.lantern + "[hanging=true]"));
        for (int x = MID - 2; x <= MID + 2; x++)
            for (int z = -5; z <= -1; z++)
                for (int y = 0; y <= 6; y++) {
                    boolean edge = x == MID - 2 || x == MID + 2 || z == -5 || y == 0 || y == 6;
                    pl.set(x, y, z, edge ? (y == 0 ? p.trim : p.cap) : Material.AIR);
                }
        pl.set(MID, 5, -3, bd(p.lantern + "[hanging=true]"));
        pl.set(MID, 6, -3, Material.IRON_CHAIN);
        // the south entrance, closed behind the party
        for (int x = MID - 3; x <= MID + 3; x++) for (int y = 1; y <= 6; y++) pl.set(x, y, last, Math.abs(x - MID) == 3 || y == 6 ? p.cap : p.trim);
        for (int x = MID - 1; x <= MID + 1; x++) for (int y = 1; y <= 4; y++) pl.set(x, y, last, p.gate);
        // a worn runner from the entrance
        for (int z = last - 1; z >= last - 6; z--) if (r.nextInt(5) > 0) pl.set(MID, 1, z, p.carpet);
    }

    /** A block on one of the four walls: {@code a} along the wall, {@code d} how far in from it (0 = in the wall). */
    private static void wallSet(Plan pl, int side, int a, int d, int y, Object m) {
        int last = SIZE - 1, x, z;
        switch (side) {
            case 0 -> { x = a; z = d; }
            case 1 -> { x = a; z = last - d; }
            case 2 -> { x = d; z = a; }
            default -> { x = last - d; z = a; }
        }
        // the gates stay as they are
        if ((side == 0 || side == 1) && Math.abs(x - MID) <= 3 && y <= 6) return;
        if (m instanceof Material mm) pl.set(x, y, z, mm);
        else pl.set(x, y, z, (BlockData) m);
    }

    /** The direction pointing away from the wall into the room (stairs' facing for a corbel). */
    private static String inward(int side) {
        return switch (side) {
            case 0 -> "north";
            case 1 -> "south";
            case 2 -> "west";
            default -> "east";
        };
    }

    /** What faces into the room from a wall (torches, banners). */
    private static String inwardFacing(int side) {
        return switch (side) {
            case 0 -> "south";
            case 1 -> "north";
            case 2 -> "east";
            default -> "west";
        };
    }

    private static BlockData decor(Palette p, Random r) {
        Material m = pick(p.decor, r);
        if (m == Material.CANDLE || m == Material.RED_CANDLE) return bd(m.getKey().getKey() + "[candles=" + (1 + r.nextInt(4)) + ",lit=true]");
        if (m == Material.SKELETON_SKULL || m == Material.WITHER_SKELETON_SKULL) return bd(m.getKey().getKey() + "[rotation=" + r.nextInt(16) + "]");
        if (m == Material.FLOWER_POT) return Material.POTTED_CRIMSON_FUNGUS.createBlockData();
        if (m == Material.AMETHYST_CLUSTER || m == Material.LARGE_AMETHYST_BUD) return bd(m.getKey().getKey() + "[facing=up]");
        if (m == Material.BARREL) return bd("barrel[facing=up]");
        if (m == Material.ANVIL) return bd("anvil[facing=" + (r.nextBoolean() ? "north" : "east") + "]");
        return m.createBlockData();
    }

    /** A chandelier: chains from the ceiling and a ring of lanterns, or candles on a slab. */
    private static void chandelier(Plan pl, Palette p, Random r, int x, int z, int drop) {
        for (int y = H - 1; y > H - 1 - drop; y--) pl.set(x, y, z, Material.IRON_CHAIN);
        int y = H - 1 - drop;
        pl.set(x, y, z, p.glow == Material.REDSTONE_LAMP ? Material.GOLD_BLOCK : p.cap);
        for (int[] d : new int[][]{{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
            pl.set(x + d[0], y, z + d[1], bd(p.slab + "[type=bottom]"));
            pl.set(x + d[0], y - 1, z + d[1], bd(p.lantern + "[hanging=true]"));
        }
        pl.set(x, y - 1, z, bd(p.lantern + "[hanging=true]"));
    }

    /** A pillar (2x2), from floor to vault, with a base and a capital; broken ones lie in their own rubble. */
    private static void pillar(Plan pl, Palette p, Random r, int x, int z, boolean mayBreak) {
        boolean broken = mayBreak && r.nextInt(4) == 0;
        int top = broken ? 3 + r.nextInt(4) : H - 1;
        for (int dx = 0; dx <= 1; dx++)
            for (int dz = 0; dz <= 1; dz++)
                for (int y = 1; y <= top; y++) {
                    if (broken && y == top && (dx + dz) % 2 == 1) continue;
                    pl.set(x + dx, y, z + dz, y == 1 || y == H - 1 ? p.cap : y == 8 ? p.trim : p.pillar);
                }
        if (!broken) {
            for (int[] d : new int[][]{{-1, 0, 1}, {2, 0, 1}, {0, -1, 0}, {0, 2, 0}}) {
                int bx = x + d[0], bz = z + d[1];
                String face = d[0] < 0 ? "east" : d[0] > 1 ? "west" : d[1] < 0 ? "south" : "north";
                for (int k = 0; k <= 1; k++) {
                    int px = d[2] == 1 ? bx : x + k, pz = d[2] == 1 ? z + k : bz;
                    if (!pl.kept(px, pz)) pl.set(px, 1, pz, bd(p.stairs + "[facing=" + face + ",half=bottom]"));
                }
            }
            return;
        }
        // the fallen part: rubble and a drum of the pillar lying beside it
        for (int i = 0; i < 6; i++) {
            int rx = x - 2 + r.nextInt(6), rz = z - 2 + r.nextInt(6);
            if (pl.kept(rx, rz) || !pl.empty(rx, 1, rz)) continue;
            pl.set(rx, 1, rz, r.nextBoolean() ? bd(p.slab + "[type=bottom]") : p.rubble.createBlockData());
        }
    }

    private static void hall(Plan pl, Palette p, Random r) {
        for (int z : new int[]{8, 16, 24, 31}) {
            pillar(pl, p, r, 9, z, true);
            pillar(pl, p, r, 30, z, true);
        }
        for (int z = 6; z <= SIZE - 8; z += 2 + r.nextInt(3)) if (r.nextInt(3) > 0) pl.set(MID, 1, z, p.carpet);
        brazier(pl, p, 15, 12);
        brazier(pl, p, 25, 28);
    }

    private static void brazier(Plan pl, Palette p, int x, int z) {
        boolean soul = p == PALETTES.get(Theme.CRYPT) || p == PALETTES.get(Theme.ASTRAL);
        pl.set(x, 1, z, p.cap);
        pl.set(x, 2, z, bd((soul ? "soul_campfire" : "campfire") + "[lit=true]"));
        for (int[] d : new int[][]{{1, 0, 0}, {-1, 0, 1}, {0, 1, 2}, {0, -1, 3}})
            pl.set(x + d[0], 1, z + d[1], bd(p.stairs + "[facing=" + new String[]{"west", "east", "north", "south"}[d[2]] + ",half=bottom]"));
        pl.ambience.add(new int[]{x, 3, z});
    }

    private static void terrace(Plan pl, Palette p, Random r) {
        int s = 11;
        int[][] corners = {{3, 3}, {SIZE - 3 - s, 3}, {3, SIZE - 3 - s}, {SIZE - 3 - s, SIZE - 3 - s}};
        for (int[] c : corners) {
            int h = 2 + r.nextInt(2);
            for (int x = c[0]; x < c[0] + s; x++)
                for (int z = c[1]; z < c[1] + s; z++) {
                    for (int y = 1; y < h; y++) pl.set(x, y, z, pick(p.wall, r));
                    pl.set(x, h, z, r.nextInt(5) == 0 ? pick(p.wear, r) : p.accent);
                }
            boolean west = c[0] < MID, north = c[1] < MID;
            int railX = west ? c[0] + s - 1 : c[0], railZ = north ? c[1] + s - 1 : c[1];
            String fx = west ? "west" : "east", fz = north ? "north" : "south";
            for (int i = 0; i < s; i++) {
                boolean gap = i >= 4 && i <= 6;
                if (!gap) {
                    pl.set(railX, h + 1, c[1] + i, p.rail);
                    pl.set(c[0] + i, h + 1, railZ, p.rail);
                }
            }
            // stairs down the middle of both inner sides
            for (int i = 4; i <= 6; i++)
                for (int step = 0; step < h; step++) {
                    pl.set(railX + (west ? 1 : -1) * (h - step), step + 1, c[1] + i, bd(p.stairs + "[facing=" + fx + ",half=bottom]"));
                    for (int y = 1; y <= step; y++) pl.set(railX + (west ? 1 : -1) * (h - step), y, c[1] + i, pick(p.wall, r));
                    pl.set(c[0] + i, step + 1, railZ + (north ? 1 : -1) * (h - step), bd(p.stairs + "[facing=" + fz + ",half=bottom]"));
                    for (int y = 1; y <= step; y++) pl.set(c[0] + i, y, railZ + (north ? 1 : -1) * (h - step), pick(p.wall, r));
                }
            // a lamp post, a table and a couple of things up there
            int lx = c[0] + 2 + r.nextInt(s - 4), lz = c[1] + 2 + r.nextInt(s - 4);
            pl.set(lx, h + 1, lz, p.rail);
            pl.set(lx, h + 2, lz, p.rail);
            pl.set(lx, h + 3, lz, bd(p.lantern + "[hanging=false]"));
            for (int i = 0; i < 3; i++) {
                int dx = c[0] + 1 + r.nextInt(s - 2), dz = c[1] + 1 + r.nextInt(s - 2);
                if (pl.empty(dx, h + 1, dz)) pl.set(dx, h + 1, dz, decor(p, r));
            }
        }
        brazier(pl, p, MID, MID);
    }

    private static void ring(Plan pl, Palette p, Random r, boolean arena) {
        int radius = arena ? 18 : 15;
        for (int x = 1; x < SIZE - 1; x++)
            for (int z = 1; z < SIZE - 1; z++) {
                double d = Math.hypot(x - MID, z - MID);
                if (d > radius + 0.5 && !pl.kept(x, z)) {
                    // outside the ring: raised beds, rubble and plants, uneven
                    int h = d > radius + 3 ? 2 : 1;
                    for (int y = 1; y <= h; y++) pl.set(x, y, z, y == h && d <= radius + 3 ? p.planter : pick(p.wall, r));
                    if (d <= radius + 3 && r.nextInt(3) == 0) pl.set(x, h + 1, z, plant(p, r));
                }
            }
        int cols = arena ? 10 : 8;
        for (int i = 0; i < cols; i++) {
            double a = Math.PI * 2 * i / cols + Math.PI / cols;
            int x = (int) Math.round(MID + Math.cos(a) * (radius - 2)), z = (int) Math.round(MID + Math.sin(a) * (radius - 2));
            if (pl.kept(x, z) || pl.kept(x + 1, z + 1)) continue;
            pillar(pl, p, r, x, z, !arena);
        }
        if (arena) {
            // the throne at the north side, on steps, banners behind it
            for (int x = MID - 5; x <= MID + 5; x++) for (int z = 5; z <= 8; z++) pl.set(x, 1, z, z == 8 ? bd(p.stairs + "[facing=north,half=bottom]") : p.trim.createBlockData());
            for (int x = MID - 3; x <= MID + 3; x++) for (int z = 5; z <= 6; z++) pl.set(x, 2, z, z == 6 ? bd(p.stairs + "[facing=north,half=bottom]") : p.accent.createBlockData());
            for (int x = MID - 1; x <= MID + 1; x++) for (int y = 3; y <= 7; y++) pl.set(x, y, 5, y == 7 ? p.cap : p.accent);
            pl.set(MID, 3, 6, bd(p.stairs + "[facing=north,half=bottom]"));
            pl.set(MID - 1, 3, 6, p.rail);
            pl.set(MID + 1, 3, 6, p.rail);
            for (int x : new int[]{MID - 4, MID + 4}) {
                for (int y = 2; y <= 5; y++) pl.set(x, y, 5, p.rail);
                pl.set(x, 6, 5, bd(p.lantern + "[hanging=false]"));
            }
            for (int x = MID - 3; x <= MID + 3; x += 2) pl.set(x, 9, 2, bd(p.banner.replace("_wall_", "_wall_") + "[facing=south]"));
            // the floor emblem: a star of the accent
            for (int i = 0; i < 8; i++) {
                double a = Math.PI * i / 4;
                for (double t = 2; t < 10; t += 0.5) {
                    int ex = (int) Math.round(MID + Math.cos(a) * t), ez = (int) Math.round(MID + Math.sin(a) * t);
                    pl.set(ex, 0, ez, p.accent);
                }
            }
            for (int[] b : new int[][]{{MID - 8, MID + 6}, {MID + 8, MID + 6}, {MID - 8, MID - 4}, {MID + 8, MID - 4}}) brazier(pl, p, b[0], b[1]);
        } else {
            for (int x = MID - 4; x <= MID + 4; x++)
                for (int z = MID - 4; z <= MID + 4; z++) {
                    double d = Math.hypot(x - MID, z - MID);
                    if (d <= 3) pl.set(x, 1, z, p.trim);
                    else if (d <= 4.3) pl.set(x, 1, z, bd(p.slab + "[type=bottom]"));
                }
            brazier(pl, p, MID, MID);
            pl.set(MID, 1, MID, p.trim);
        }
    }

    private static BlockData plant(Palette p, Random r) {
        if (p.plant == Material.AMETHYST_CLUSTER) return bd("amethyst_cluster[facing=up]");
        if (p.plant == Material.SEA_PICKLE) return bd("sea_pickle[pickles=" + (1 + r.nextInt(4)) + ",waterlogged=false]");
        if (p.plant == Material.FERN) return (r.nextBoolean() ? Material.FERN : r.nextBoolean() ? Material.SHORT_GRASS : Material.AZURE_BLUET).createBlockData();
        return p.plant.createBlockData();
    }

    private static void court(Plan pl, Palette p, Random r) {
        // low walls to hide behind, broken here and there, in no particular pattern
        for (int i = 0; i < 9; i++) {
            int x = 5 + r.nextInt(SIZE - 10), z = 6 + r.nextInt(SIZE - 14), len = 3 + r.nextInt(4);
            boolean alongX = r.nextBoolean();
            for (int k = 0; k < len; k++) {
                int cx = x + (alongX ? k : 0), cz = z + (alongX ? 0 : k);
                if (pl.kept(cx, cz) || cx >= SIZE - 2 || cz >= SIZE - 2) continue;
                pl.set(cx, 1, cz, pick(p.wall, r));
                if (r.nextInt(3) > 0) pl.set(cx, 2, cz, r.nextInt(4) == 0 ? bd(p.slab + "[type=bottom]") : p.rail.createBlockData());
            }
        }
        // the fountain (or the phase's own centrepiece)
        for (int x = MID - 3; x <= MID + 3; x++)
            for (int z = MID - 3; z <= MID + 3; z++) {
                double d = Math.hypot(x - MID, z - MID);
                if (d > 3.4) continue;
                pl.set(x, 1, z, d > 2.4 ? p.trim : centerFill(p));
            }
        pl.set(MID, 2, MID, p.cap);
        pl.set(MID, 3, MID, p.cap);
        pl.set(MID, 4, MID, p.glow == Material.REDSTONE_LAMP ? Material.GOLD_BLOCK : p.glow);
        pl.ambience.add(new int[]{MID, 4, MID});
        // planters with plants, of different sizes
        for (int i = 0; i < 6; i++) {
            int x = 3 + r.nextInt(SIZE - 8), z = 3 + r.nextInt(SIZE - 8), w = 2 + r.nextInt(2), d = 2 + r.nextInt(2);
            boolean ok = true;
            for (int a = x - 1; a <= x + w; a++) for (int b = z - 1; b <= z + d; b++) if (pl.kept(a, b) || !pl.empty(a, 1, b)) ok = false;
            if (!ok) continue;
            for (int a = x; a < x + w; a++)
                for (int b = z; b < z + d; b++) {
                    pl.set(a, 1, b, p.planter);
                    if (r.nextInt(3) > 0) pl.set(a, 2, b, plant(p, r));
                }
        }
    }

    private static Material centerFill(Palette p) {
        if (p == PALETTES.get(Theme.FORGE)) return Material.MAGMA_BLOCK;
        if (p == PALETTES.get(Theme.ASTRAL)) return Material.AMETHYST_BLOCK;
        if (p == PALETTES.get(Theme.CROWN)) return Material.GOLD_BLOCK;
        return Material.WATER;
    }

    private static void cross(Plan pl, Palette p, Random r) {
        // four blocks of building in the corners, with doors and windows painted on, a cross of streets between
        int s = 14;
        int[][] q = {{2, 2}, {SIZE - 2 - s, 2}, {2, SIZE - 2 - s}, {SIZE - 2 - s, SIZE - 2 - s}};
        for (int[] c : q) {
            int top = 6 + r.nextInt(5);
            for (int x = c[0]; x < c[0] + s; x++)
                for (int z = c[1]; z < c[1] + s; z++)
                    for (int y = 1; y <= top; y++) {
                        boolean face = x == c[0] || z == c[1] || x == c[0] + s - 1 || z == c[1] + s - 1;
                        Material m = !face ? p.wall[0] : y == 1 || y == top ? p.trim : y == 4 && (x + z) % 4 == 0 ? p.window : pick(p.wall, r);
                        if (m == p.window) pl.set(x, y, z, p.glow == Material.REDSTONE_LAMP ? Material.SHROOMLIGHT : p.glow);
                        else pl.set(x, y, z, m);
                    }
            // a battlement on top and a lantern at each corner
            for (int x = c[0]; x < c[0] + s; x += 2) {
                pl.set(x, top + 1, c[1], p.rail);
                pl.set(x, top + 1, c[1] + s - 1, p.rail);
            }
            pl.set(c[0], top + 1, c[1], bd(p.lantern + "[hanging=false]"));
            pl.set(c[0] + s - 1, top + 1, c[1] + s - 1, bd(p.lantern + "[hanging=false]"));
        }
        brazier(pl, p, MID, 8);
        brazier(pl, p, 8, MID);
        brazier(pl, p, SIZE - 9, MID);
    }

    private static void bridges(Plan pl, Palette p, Random r) {
        Material fill = p.pit == Material.AIR ? Material.MAGMA_BLOCK : p.pit;
        for (int x = 7; x <= SIZE - 8; x++)
            for (int z = 8; z <= SIZE - 10; z++) {
                boolean bridge = Math.abs(x - MID) <= 1 || Math.abs(z - MID) <= 1 && x > 10 && x < SIZE - 11;
                if (bridge) continue;
                pl.set(x, 0, z, Material.AIR);
                pl.set(x, -1, z, fill == Material.WATER ? Material.WATER : r.nextInt(3) == 0 ? pick(p.wear, r) : pick(p.floor, r));
                pl.set(x, -2, z, p.floor[0]);
            }
        for (int z = 8; z <= SIZE - 10; z++) if (Math.abs(z - MID) > 1 && r.nextInt(6) > 0) {
            pl.set(MID - 2, 1, z, p.rail);
            pl.set(MID + 2, 1, z, p.rail);
        }
        for (int x = 11; x <= SIZE - 12; x++) if (Math.abs(x - MID) > 2 && r.nextInt(6) > 0) {
            pl.set(x, 1, MID - 2, p.rail);
            pl.set(x, 1, MID + 2, p.rail);
        }
        for (int[] c : new int[][]{{3, 4}, {SIZE - 5, 4}, {3, SIZE - 7}, {SIZE - 5, SIZE - 7}}) pillar(pl, p, r, c[0], c[1], true);
    }

    /** Arrow slits along both walls, fire vents across the floor; the finish plate at the north end. */
    private static void gauntlet(Plan pl, Palette p, Random r) {
        int w0 = MID - 7, w1 = MID + 7;
        for (int z = 2; z <= SIZE - 2; z++)
            for (int y = 1; y < H; y++) {
                pl.set(w0, y, z, y == 1 || y == 8 ? p.trim : pick(p.wall, r));
                pl.set(w1, y, z, y == 1 || y == 8 ? p.trim : pick(p.wall, r));
            }
        for (int z = 8; z <= SIZE - 8; z += 5) {
            pl.set(w0, 2, z, Material.DISPENSER.createBlockData(d -> ((org.bukkit.block.data.Directional) d).setFacing(org.bukkit.block.BlockFace.EAST)));
            pl.arrowSlits.add(new int[]{w0 + 1, 2, z, 1});
            pl.set(w1, 2, z + 2, Material.DISPENSER.createBlockData(d -> ((org.bukkit.block.data.Directional) d).setFacing(org.bukkit.block.BlockFace.WEST)));
            pl.arrowSlits.add(new int[]{w1 - 1, 2, z + 2, -1});
            pl.set(w0, 5, z + 1, bd(p.torch + "[facing=east]"));
            pl.set(w1, 5, z + 3, bd(p.torch + "[facing=west]"));
        }
        for (int z = 10; z <= SIZE - 8; z += 6)
            for (int x = w0 + 1; x < w1; x++) {
                pl.set(x, 0, z, Material.IRON_TRAPDOOR.createBlockData());
                pl.set(x, -1, z, Material.MAGMA_BLOCK);
                pl.vents.add(new int[]{x, 1, z});
            }
        // bones and scorch marks of those who didn't make it
        for (int i = 0; i < 10; i++) {
            int x = w0 + 1 + r.nextInt(w1 - w0 - 1), z = 6 + r.nextInt(SIZE - 12);
            if (!pl.empty(x, 1, z) || pl.get(x, 0, z) != null && pl.get(x, 0, z).getMaterial() == Material.IRON_TRAPDOOR) continue;
            pl.set(x, 1, z, r.nextBoolean() ? bd("skeleton_skull[rotation=" + r.nextInt(16) + "]") : Material.BONE_BLOCK.createBlockData());
            pl.set(x, 0, z, Material.BLACKSTONE);
        }
        for (int x = MID - 3; x <= MID + 3; x++) for (int z = 2; z <= 5; z++) pl.set(x, 0, z, p.trim);
        pl.finish = new int[]{MID, 1, 3};
        pl.set(MID, 1, 3, Material.HEAVY_WEIGHTED_PRESSURE_PLATE);
        for (int z = SIZE - 6; z <= SIZE - 2; z++) for (int x = w0 + 1; x < w1; x++) pl.set(x, 0, z, p.accent);
    }

    /** A pit across the room and a path of platforms over it, safe distances only, with a checkpoint halfway. */
    private static void parkour(Plan pl, Palette p, Random r) {
        int last = SIZE - 1, z0 = 7, z1 = SIZE - 9;
        Material fill = p.pit == Material.AIR ? Material.BLACK_STAINED_GLASS : p.pit;
        for (int x = 1; x < last; x++)
            for (int z = z0; z <= z1; z++) {
                for (int y = -6; y <= 0; y++) pl.set(x, y, z, Material.AIR);
                pl.set(x, -6, z, p.floor[0]);
                pl.set(x, -5, z, fill);
            }
        for (int y = -6; y <= -1; y++) {
            for (int z = z0 - 1; z <= z1 + 1; z++) {
                pl.set(0, y, z, p.wall[0]);
                pl.set(last, y, z, p.wall[0]);
            }
            for (int x = 0; x < SIZE; x++) {
                pl.set(x, y, z0 - 1, p.wall[0]);
                pl.set(x, y, z1 + 1, p.wall[0]);
            }
        }
        pl.pitTop = -1;
        int x = MID, y = 0, z = z1 + 1;
        int[] last2 = {x, y, z};
        int n = 0;
        while (true) {
            int dz = 2 + r.nextInt(2), dx = r.nextInt(5) - 2, dy = r.nextInt(3) - 1;
            if (dz == 3 && dy > 0) dy = 0;
            int nx = Math.max(5, Math.min(SIZE - 6, x + dx)), ny = Math.max(-1, Math.min(3, y + dy)), nz = z - dz;
            if (Math.hypot(nx - x, nz - z) > 3.6) nx = x + Integer.signum(nx - x);
            if (nz < z0) break;
            x = nx;
            y = ny;
            z = nz;
            Material m = n % 3 == 0 ? p.trim : p.accent;
            pl.set(x, y, z, m);
            if (r.nextInt(3) == 0) pl.set(x + (r.nextBoolean() ? 1 : -1), y, z, m);
            pl.path.add(new int[]{x, y, z});
            if (pl.checkpoint == null && z <= MID) {
                pl.set(x - 1, y, z, Material.GOLD_BLOCK);
                pl.set(x, y, z, Material.GOLD_BLOCK);
                pl.set(x + 1, y, z, Material.GOLD_BLOCK);
                pl.checkpoint = new int[]{x, y + 1, z};
            }
            n++;
            last2 = new int[]{x, y, z};
        }
        if (last2[2] - (z0 - 1) > 3) {
            int mz = last2[2] - 2;
            pl.set(last2[0], Math.min(last2[1], 0), mz, p.accent);
            pl.path.add(new int[]{last2[0], Math.min(last2[1], 0), mz});
        }
        if (pl.checkpoint == null) pl.checkpoint = new int[]{MID, 1, SIZE - 4};
        pl.finish = new int[]{MID, 1, 3};
        // chains and lanterns hanging over the pit, at odd heights
        for (int[] s : pl.path) if (r.nextInt(3) == 0) {
            int drop = 2 + r.nextInt(4);
            for (int yy = H - 1; yy > H - 1 - drop; yy--) pl.set(s[0] + 2, yy, s[2], Material.IRON_CHAIN);
            pl.set(s[0] + 2, H - 1 - drop, s[2], bd(p.lantern + "[hanging=true]"));
        }
        pl.ambience.add(new int[]{MID, -3, MID});
    }

    /** A hall with a 4x4 board of light tiles in the middle and a four-colour Simon panel by the exit. */
    private static void puzzle(Plan pl, Palette p, Random r) {
        for (int z : new int[]{8, 30}) {
            pillar(pl, p, r, 9, z, false);
            pillar(pl, p, r, 30, z, false);
        }
        for (int x = MID - 6; x <= MID + 6; x++) for (int z = MID - 6; z <= MID + 6; z++) pl.set(x, 0, z, Math.abs(x - MID) == 6 || Math.abs(z - MID) == 6 ? p.cap : p.trim);
        for (int i = 0; i < 4; i++)
            for (int j = 0; j < 4; j++) {
                int x = MID - 3 + i * 2, z = MID - 3 + j * 2;
                pl.set(x, 1, z, p.puzzleOff);
                pl.tiles.add(new int[]{x, 1, z});
            }
        Material[] simon = {Material.RED_CONCRETE, Material.LIME_CONCRETE, Material.LIGHT_BLUE_CONCRETE, Material.YELLOW_CONCRETE};
        int[] xs = {MID - 9, MID - 5, MID + 5, MID + 9};
        for (int i = 0; i < 4; i++) {
            pl.set(xs[i], 1, 3, p.cap);
            pl.set(xs[i], 2, 3, simon[i]);
            pl.set(xs[i], 3, 3, Material.REDSTONE_LAMP);
            pl.chests.add(new int[]{xs[i], 2, 3, i});
        }
        // a few lecterns and bookshelves: somebody studied this
        for (int i = 0; i < 4; i++) {
            int x = 4 + r.nextInt(SIZE - 8), z = 6 + r.nextInt(SIZE - 12);
            if (pl.kept(x, z) || !pl.empty(x, 1, z) || Math.abs(x - MID) < 8 && Math.abs(z - MID) < 8) continue;
            pl.set(x, 1, z, i % 2 == 0 ? Material.BOOKSHELF : Material.LECTERN);
        }
    }

    /** An altar under a dome of light, three chests, candles round it. */
    private static void shrine(Plan pl, Palette p, Random r) {
        for (int x = MID - 6; x <= MID + 6; x++)
            for (int z = MID - 6; z <= MID + 6; z++) {
                double d = Math.hypot(x - MID, z - MID);
                if (d <= 6.4) pl.set(x, 0, z, d <= 2 ? p.trim : d > 5.5 ? p.cap : p.accent);
            }
        for (int x = MID - 1; x <= MID + 1; x++) for (int z = MID - 1; z <= MID + 1; z++) pl.set(x, 1, z, bd(p.slab + "[type=bottom]"));
        pl.set(MID, 1, MID, p.altar);
        pl.altar = new int[]{MID, 2, MID};
        for (int y = H - 1; y >= H - 4; y--) pl.set(MID, y, MID, Material.IRON_CHAIN);
        pl.set(MID, H - 5, MID, bd(p.lantern + "[hanging=true]"));
        pl.ambience.add(new int[]{MID, 3, MID});
        int[][] chests = {{MID - 7, MID}, {MID, MID - 7}, {MID + 7, MID}};
        for (int[] c : chests) {
            String face = c[0] < MID ? "east" : c[0] > MID ? "west" : "south";
            pl.set(c[0], 1, c[1], bd("chest[facing=" + face + "]"));
            pl.chests.add(new int[]{c[0], 1, c[1]});
            pl.set(c[0], 0, c[1], p.trim);
        }
        for (int i = 0; i < 14; i++) {
            double a = Math.PI * 2 * i / 14;
            int x = (int) Math.round(MID + Math.cos(a) * 9), z = (int) Math.round(MID + Math.sin(a) * 9);
            if (pl.empty(x, 1, z) && !pl.kept(x, z)) pl.set(x, 1, z, bd("candle[candles=" + (1 + r.nextInt(4)) + ",lit=true]"));
        }
        for (int[] c : new int[][]{{5, 5}, {SIZE - 7, 5}, {5, SIZE - 7}, {SIZE - 7, SIZE - 7}}) pillar(pl, p, r, c[0], c[1], false);
    }

    /**
     * The phase's clutter, in small groups placed by chance where there is room: never on the walkway, never in rows.
     */
    private static void clutter(Plan pl, Palette p, Random r) {
        Theme t = pl.theme;
        int groups = 7 + r.nextInt(5);
        for (int g = 0; g < groups; g++) {
            int cx = 3 + r.nextInt(SIZE - 6), cz = 4 + r.nextInt(SIZE - 10);
            if (pl.kept(cx, cz) || !pl.empty(cx, 1, cz) || pl.get(cx, 0, cz) == null || !pl.solid(cx, 0, cz)) continue;
            switch (t) {
                case RUINS -> {
                    switch (r.nextInt(4)) {
                        case 0 -> stack(pl, cx, cz, r, Material.BARREL, Material.SPRUCE_PLANKS, Material.HAY_BLOCK);
                        case 1 -> rubble(pl, p, cx, cz, r);
                        case 2 -> {
                            // a cold campfire ring with logs to sit on
                            pl.set(cx, 1, cz, bd("campfire[lit=false]"));
                            put(pl, cx + 2, 1, cz, bd("spruce_log[axis=z]"));
                            put(pl, cx - 2, 1, cz, bd("spruce_log[axis=z]"));
                        }
                        default -> overgrowth(pl, cx, cz, r, "oak_leaves[persistent=true]", Material.FERN);
                    }
                }
                case CRYPT -> {
                    switch (r.nextInt(4)) {
                        case 0 -> {
                            // a sarcophagus
                            boolean ax = r.nextBoolean();
                            for (int k = 0; k < 3; k++) put(pl, cx + (ax ? k : 0), 1, cz + (ax ? 0 : k), k == 1 ? Material.CHISELED_TUFF_BRICKS.createBlockData() : Material.POLISHED_TUFF.createBlockData());
                            for (int k = 0; k < 3; k++) put(pl, cx + (ax ? k : 0), 2, cz + (ax ? 0 : k), bd("tuff_brick_slab[type=bottom]"));
                        }
                        case 1 -> {
                            // a puddle
                            for (int a = -1; a <= 1; a++) for (int b = -1; b <= 1; b++) if (!pl.kept(cx + a, cz + b) && r.nextInt(4) > 0 && pl.empty(cx + a, 1, cz + b)) pl.set(cx + a, 0, cz + b, Material.WATER);
                        }
                        case 2 -> stack(pl, cx, cz, r, Material.BONE_BLOCK, Material.DECORATED_POT, Material.MUD_BRICKS);
                        default -> {
                            pl.set(cx, 1, cz, bd("candle[candles=4,lit=true]"));
                            put(pl, cx + 1, 1, cz, bd("candle[candles=2,lit=true]"));
                            put(pl, cx, 1, cz + 1, bd("skeleton_skull[rotation=" + r.nextInt(16) + "]"));
                        }
                    }
                }
                case FORGE -> {
                    switch (r.nextInt(4)) {
                        case 0 -> {
                            // a work bench: an anvil, a grindstone, a cauldron of lava
                            put(pl, cx, 1, cz, bd("anvil[facing=north]"));
                            put(pl, cx + 1, 1, cz, Material.GRINDSTONE.createBlockData());
                            put(pl, cx - 1, 1, cz, Material.LAVA_CAULDRON.createBlockData());
                            pl.ambience.add(new int[]{cx - 1, 2, cz});
                        }
                        case 1 -> {
                            // a little furnace stack, glowing
                            put(pl, cx, 1, cz, bd("blast_furnace[facing=south,lit=true]"));
                            put(pl, cx, 2, cz, bd("blast_furnace[facing=south,lit=true]"));
                            put(pl, cx + 1, 1, cz, bd("furnace[facing=south,lit=true]"));
                            pl.ambience.add(new int[]{cx, 3, cz});
                        }
                        case 2 -> {
                            // a chain with a hook hanging into the room
                            int drop = 5 + r.nextInt(5);
                            for (int y = H - 1; y > H - 1 - drop; y--) pl.set(cx, y, cz, Material.IRON_CHAIN);
                            pl.set(cx, H - 1 - drop, cz, Material.HEAVY_CORE);
                        }
                        default -> rubble(pl, p, cx, cz, r);
                    }
                }
                case ASTRAL -> {
                    switch (r.nextInt(4)) {
                        case 0 -> {
                            // a crystal growing out of the floor
                            put(pl, cx, 1, cz, Material.AMETHYST_BLOCK.createBlockData());
                            put(pl, cx, 2, cz, Material.BUDDING_AMETHYST.createBlockData());
                            put(pl, cx, 3, cz, bd("amethyst_cluster[facing=up]"));
                            put(pl, cx + 1, 1, cz, bd("large_amethyst_bud[facing=up]"));
                            put(pl, cx, 1, cz + 1, bd("medium_amethyst_bud[facing=up]"));
                            pl.ambience.add(new int[]{cx, 3, cz});
                        }
                        case 1 -> {
                            // a telescope on a tripod
                            put(pl, cx, 1, cz, Material.DARK_OAK_FENCE.createBlockData());
                            put(pl, cx, 2, cz, bd("lightning_rod[facing=north]"));
                            put(pl, cx + 1, 1, cz, Material.LECTERN.createBlockData());
                        }
                        case 2 -> {
                            // a star map in the floor
                            for (int a = -2; a <= 2; a++) for (int b = -2; b <= 2; b++) if (!pl.kept(cx + a, cz + b) && Math.abs(a) + Math.abs(b) <= 3)
                                pl.set(cx + a, 0, cz + b, (a + b) % 2 == 0 ? Material.PURPLE_GLAZED_TERRACOTTA : Material.OBSIDIAN);
                            pl.set(cx, 0, cz, Material.PEARLESCENT_FROGLIGHT);
                        }
                        default -> stack(pl, cx, cz, r, Material.BOOKSHELF, Material.PURPLE_SHULKER_BOX, Material.CHISELED_BOOKSHELF);
                    }
                }
                case CROWN -> {
                    switch (r.nextInt(4)) {
                        case 0 -> {
                            // a little hoard of gold
                            put(pl, cx, 1, cz, Material.RAW_GOLD_BLOCK.createBlockData());
                            put(pl, cx + 1, 1, cz, bd("light_weighted_pressure_plate"));
                            put(pl, cx, 1, cz + 1, Material.GOLD_BLOCK.createBlockData());
                            put(pl, cx - 1, 1, cz, bd("decorated_pot"));
                        }
                        case 1 -> {
                            // a statue: a quartz figure on a plinth
                            put(pl, cx, 1, cz, Material.CHISELED_QUARTZ_BLOCK.createBlockData());
                            put(pl, cx, 2, cz, Material.QUARTZ_PILLAR.createBlockData());
                            put(pl, cx, 3, cz, Material.QUARTZ_PILLAR.createBlockData());
                            put(pl, cx, 4, cz, bd("player_head[rotation=" + r.nextInt(16) + "]"));
                        }
                        case 2 -> {
                            // a banquet table
                            for (int k = -2; k <= 2; k++) put(pl, cx + k, 1, cz, bd("dark_oak_slab[type=top]"));
                            put(pl, cx - 1, 2, cz, bd("candle[candles=3,lit=true]"));
                            put(pl, cx + 1, 2, cz, Material.CAKE.createBlockData());
                        }
                        default -> overgrowth(pl, cx, cz, r, "nether_wart_block", Material.CRIMSON_ROOTS);
                    }
                }
            }
        }
    }

    /** Places only on free floor off the walkway. */
    private static void put(Plan pl, int x, int y, int z, BlockData d) {
        if (x < 2 || z < 2 || x > SIZE - 3 || z > SIZE - 3 || pl.kept(x, z) || !pl.empty(x, y, z)) return;
        pl.set(x, y, z, d);
    }

    private static void stack(Plan pl, int cx, int cz, Random r, Material a, Material b, Material c) {
        Material[] ms = {a, b, c};
        for (int i = 0; i < 4 + r.nextInt(3); i++) {
            int x = cx + r.nextInt(3) - 1, z = cz + r.nextInt(3) - 1;
            int y = 1;
            while (y < 3 && !pl.empty(x, y, z)) y++;
            Material m = ms[r.nextInt(3)];
            put(pl, x, y, z, m == Material.BARREL ? bd("barrel[facing=up]") : m.createBlockData());
        }
    }

    private static void rubble(Plan pl, Palette p, int cx, int cz, Random r) {
        for (int i = 0; i < 6 + r.nextInt(4); i++) {
            int x = cx + r.nextInt(5) - 2, z = cz + r.nextInt(5) - 2;
            put(pl, x, 1, z, r.nextInt(3) == 0 ? p.rubble.createBlockData() : bd(p.slab + "[type=bottom]"));
        }
        put(pl, cx, 2, cz, bd(p.stairs + "[facing=" + new String[]{"north", "south", "east", "west"}[r.nextInt(4)] + ",half=bottom]"));
    }

    private static void overgrowth(Plan pl, int cx, int cz, Random r, String leaves, Material ground) {
        for (int i = 0; i < 5 + r.nextInt(4); i++) {
            int x = cx + r.nextInt(3) - 1, z = cz + r.nextInt(3) - 1;
            put(pl, x, 1, z, i < 3 ? bd(leaves) : ground.createBlockData());
        }
    }

    /**
     * What makes it look alive: creepers down the walls, cobwebs and roots in the corners of the vault, moss carpets,
     * hanging things, and the spots the ambience particles come from.
     */
    private static void life(Plan pl, Palette p, Random r) {
        int last = SIZE - 1;
        for (int side = 0; side < 4; side++)
            for (int a = 2; a < last - 1; a++) {
                if (r.nextInt(5) != 0) continue;
                int len = 2 + r.nextInt(6);
                for (int y = H - 2; y > H - 2 - len; y--) {
                    int x = side == 0 || side == 1 ? a : side == 2 ? 1 : last - 1;
                    int z = side == 2 || side == 3 ? a : side == 0 ? 1 : last - 1;
                    if (!pl.empty(x, y, z)) break;
                    String face = side == 0 ? "north" : side == 1 ? "south" : side == 2 ? "west" : "east";
                    if (p.creeper.equals("weeping_vines")) {
                        pl.set(x, y, z, bd(y == H - 1 - len ? "weeping_vines" : "weeping_vines_plant"));
                    } else pl.set(x, y, z, bd(p.creeper + "[" + face + "=true]"));
                }
            }
        // cobwebs high in the corners, roots or spore blossoms in the vault
        for (int[] c : new int[][]{{1, 1}, {last - 1, 1}, {1, last - 1}, {last - 1, last - 1}})
            for (int i = 0; i < 3; i++) {
                int x = c[0] + (c[0] == 1 ? i % 2 : -(i % 2)), z = c[1] + (c[1] == 1 ? i / 2 : -(i / 2));
                if (pl.empty(x, H - 1, z)) pl.set(x, H - 1, z, Material.COBWEB);
            }
        for (int i = 0; i < 8; i++) {
            int x = 3 + r.nextInt(SIZE - 6), z = 3 + r.nextInt(SIZE - 6);
            if (!pl.empty(x, H - 1, z)) continue;
            Material hang = pl.theme == Theme.RUINS ? Material.HANGING_ROOTS : pl.theme == Theme.CRYPT ? Material.SPORE_BLOSSOM
                    : pl.theme == Theme.ASTRAL ? Material.END_ROD : pl.theme == Theme.FORGE ? Material.POINTED_DRIPSTONE : Material.IRON_CHAIN;
            if (hang == Material.POINTED_DRIPSTONE) pl.set(x, H - 1, z, bd("pointed_dripstone[vertical_direction=down,thickness=tip]"));
            else if (hang == Material.END_ROD) pl.set(x, H - 1, z, bd("end_rod[facing=down]"));
            else pl.set(x, H - 1, z, hang);
        }
        // moss and carpets on the floor, never on the walkway
        for (int i = 0; i < 25; i++) {
            int x = 2 + r.nextInt(SIZE - 4), z = 2 + r.nextInt(SIZE - 4);
            if (pl.kept(x, z) || !pl.empty(x, 1, z) || !pl.solid(x, 0, z)) continue;
            Material m = switch (pl.theme) {
                case RUINS -> r.nextBoolean() ? Material.MOSS_CARPET : Material.SHORT_GRASS;
                case CRYPT -> r.nextBoolean() ? Material.MOSS_CARPET : Material.LILY_PAD;
                case FORGE -> Material.CRIMSON_ROOTS;
                case ASTRAL -> Material.SMALL_AMETHYST_BUD;
                case CROWN -> Material.RED_CARPET;
            };
            if (m == Material.LILY_PAD) continue;
            if (m == Material.SMALL_AMETHYST_BUD) pl.set(x, 1, z, bd("small_amethyst_bud[facing=up]"));
            else pl.set(x, 1, z, m);
        }
        for (int i = 0; i < 6; i++) pl.ambience.add(new int[]{3 + r.nextInt(SIZE - 6), 2 + r.nextInt(H - 5), 3 + r.nextInt(SIZE - 6)});
    }

    /**
     * One to three hidden chests, tucked into corners, behind pillars and by the walls (never on the walkway): a chest,
     * a barrel, or now and then a rare vault. The game lets them be opened once the room is clear.
     */
    private static void stash(Plan pl, Random r) {
        List<int[]> spots = new ArrayList<>();
        boolean corridor = pl.layout == Layout.GAUNTLET;
        for (int x = 2; x <= SIZE - 3; x++)
            for (int z = 2; z <= SIZE - 3; z++) {
                if (pl.kept(x, z) || !pl.solid(x, 0, z) || !pl.empty(x, 1, z) || !pl.empty(x, 2, z)) continue;
                if (corridor && Math.abs(x - MID) > 6) continue;
                // tucked away: next to a wall or something standing
                int near = 0;
                for (int[] d : new int[][]{{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) if (pl.solid(x + d[0], 1, z + d[1])) near++;
                if (near >= 1 && near <= 3) spots.add(new int[]{x, z});
            }
        if (spots.isEmpty()) return;
        int n = 1 + (r.nextInt(3) == 0 ? 1 : 0) + (r.nextInt(8) == 0 ? 1 : 0);
        for (int i = 0; i < n && !spots.isEmpty(); i++) {
            int[] s = spots.remove(r.nextInt(spots.size()));
            // 0 basic, 1 rare, 2 legendary: the game shows the chest as a model over an invisible (but clickable) block
            int roll = r.nextInt(100), kind = roll < 10 ? 2 : roll < 35 ? 1 : 0;
            // facing away from the wall it stands by (0 south, 1 west, 2 north, 3 east)
            int face = pl.solid(s[0], 1, s[1] + 1) ? 2 : pl.solid(s[0], 1, s[1] - 1) ? 0 : pl.solid(s[0] + 1, 1, s[1]) ? 1 : pl.solid(s[0] - 1, 1, s[1]) ? 3 : r.nextInt(4);
            pl.set(s[0], 1, s[1], bd("barrier"));
            pl.stashes.add(new int[]{s[0], 1, s[1], kind, face});
            // keep the neighbours of the stash free of new stashes
            spots.removeIf(o -> Math.abs(o[0] - s[0]) < 6 && Math.abs(o[1] - s[1]) < 6);
        }
    }

    // ---------------------------------------------------------------- walking the room (for enemies and for checks)

    private static boolean blocks(BlockData d) {
        if (d == null) return false;
        Material m = d.getMaterial();
        if (m.isAir()) return false;
        if (m == Material.LAVA) return true;
        String n = m.name();
        if (n.endsWith("_WALL") || n.endsWith("FENCE") || n.endsWith("PANE") || m == Material.IRON_BARS) return true;
        return m.isSolid();
    }

    private static boolean supports(BlockData d) {
        if (d == null) return false;
        Material m = d.getMaterial();
        return m.isSolid() || m == Material.WATER;
    }

    /** Somebody can stand here: room for feet and head, something under the feet. */
    static boolean standable(Plan pl, int x, int y, int z) {
        return !blocks(pl.get(x, y, z)) && !blocks(pl.get(x, y + 1, z)) && supports(pl.get(x, y - 1, z))
                && (pl.get(x, y - 1, z) == null || pl.get(x, y - 1, z).getMaterial() != Material.LAVA);
    }

    /**
     * Every place a player (or an enemy) can walk to from the entrance: steps up one block, drops down up to three. The
     * key is {@link #key}; the exit's vestibule is part of it when the room can be crossed.
     */
    static java.util.Set<Long> walkable(Plan pl) {
        java.util.Set<Long> seen = new java.util.HashSet<>();
        java.util.ArrayDeque<int[]> q = new java.util.ArrayDeque<>();
        int sy = 1;
        while (sy > -4 && !standable(pl, MID, sy, SIZE - 3)) sy--;
        q.add(new int[]{MID, sy, SIZE - 3});
        seen.add(key(MID, sy, SIZE - 3));
        while (!q.isEmpty()) {
            int[] c = q.poll();
            for (int[] d : new int[][]{{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
                int nx = c[0] + d[0], nz = c[2] + d[1];
                if (nx < 1 || nx > SIZE - 2 || nz < -4 || nz > SIZE - 2) continue;
                for (int dy = 1; dy >= -3; dy--) {
                    int ny = c[1] + dy;
                    if (dy == 1 && blocks(pl.get(c[0], c[1] + 2, c[2]))) continue;
                    if (dy < 0 && (blocks(pl.get(nx, c[1], nz)) || blocks(pl.get(nx, c[1] + 1, nz)))) break;
                    if (standable(pl, nx, ny, nz)) {
                        if (seen.add(key(nx, ny, nz))) q.add(new int[]{nx, ny, nz});
                        break;
                    }
                }
            }
        }
        return seen;
    }

    /** Places to put enemies: floor with three free blocks above, not by the entrance, not in a pit. */
    private static void spawnPoints(Plan pl) {
        // only where one can walk to from the entrance: no enemy on a ledge it can't leave, none walled in
        java.util.Set<Long> reach = walkable(pl);
        for (int x = 3; x <= SIZE - 4; x++)
            for (int z = 3; z <= SIZE - 9; z++)
                for (int y = 7; y >= -3; y--) {
                    if (pl.solid(x, y, z) && pl.free(x, y + 1, z) && pl.free(x, y + 2, z) && pl.free(x, y + 3, z)) {
                        BlockData d = pl.get(x, y, z);
                        Material m = d.getMaterial();
                        if (m == Material.MAGMA_BLOCK || m.name().contains("CAMPFIRE") || m.name().endsWith("_LEAVES")) break;
                        if (Math.hypot(x - MID, z - (SIZE - 2)) > 10 && reach.contains(key(x, y + 1, z))) pl.spawns.add(new int[]{x, y + 1, z});
                        break;
                    }
                }
    }

    // ================================================================ placing

    /** Blocks waiting to go into the world, a few thousand a tick. */
    static final class Queue {
        private final java.util.ArrayDeque<Object[]> jobs = new java.util.ArrayDeque<>();
        private final World world;

        Queue(Plugin plugin, World world) {
            this.world = world;
            Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 1L, 1L);
        }

        void add(Map<Long, BlockData> blocks, Runnable done) {
            jobs.add(new Object[]{new ArrayList<>(blocks.entrySet()).iterator(), done});
        }

        boolean busy() {
            return !jobs.isEmpty();
        }

        @SuppressWarnings("unchecked")
        private void tick() {
            int budget = 7000;
            while (budget > 0 && !jobs.isEmpty()) {
                Object[] j = jobs.peek();
                var it = (java.util.Iterator<Map.Entry<Long, BlockData>>) j[0];
                while (budget-- > 0 && it.hasNext()) {
                    Map.Entry<Long, BlockData> e = it.next();
                    long k = e.getKey();
                    world.getBlockAt(kx(k), ky(k), kz(k)).setBlockData(e.getValue(), false);
                }
                if (!it.hasNext()) {
                    jobs.poll();
                    if (j[1] != null) ((Runnable) j[1]).run();
                }
            }
        }
    }

    /** The plan moved to world coordinates (origin = the room's north-west corner at floor height). */
    static Map<Long, BlockData> world(Plan pl, int ox, int oy, int oz) {
        Map<Long, BlockData> out = new LinkedHashMap<>(pl.blocks.size() * 2);
        // solid blocks first, then the ones that hang on others (lanterns, carpets, candles, vines)
        List<Map.Entry<Long, BlockData>> later = new ArrayList<>();
        for (Map.Entry<Long, BlockData> e : pl.blocks.entrySet()) {
            Material m = e.getValue().getMaterial();
            if (m.isSolid() || m.isAir() || m == Material.WATER || m == Material.LAVA) out.put(shift(e.getKey(), ox, oy, oz), e.getValue());
            else later.add(e);
        }
        for (Map.Entry<Long, BlockData> e : later) out.put(shift(e.getKey(), ox, oy, oz), e.getValue());
        return out;
    }

    private static long shift(long k, int ox, int oy, int oz) {
        return key(kx(k) + ox, ky(k) + oy, kz(k) + oz);
    }

    /** Air over every block of a placed plan (taking a room down). Loose things and fluids first so nothing drops. */
    static Map<Long, BlockData> clear(Map<Long, BlockData> placed) {
        Map<Long, BlockData> out = new LinkedHashMap<>();
        BlockData air = Material.AIR.createBlockData();
        List<Long> rest = new ArrayList<>();
        for (Map.Entry<Long, BlockData> e : placed.entrySet()) {
            Material m = e.getValue().getMaterial();
            if (m.isAir()) continue;
            if (m == Material.WATER || m == Material.LAVA || !m.isSolid()) out.put(e.getKey(), air);
            else rest.add(e.getKey());
        }
        for (long k : rest) out.put(k, air);
        return out;
    }
}
