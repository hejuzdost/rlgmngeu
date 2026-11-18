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
 * Local coordinates of a room: x and z 0..30 (walls on 0 and 30, the exit gate in the north wall z=0, the entrance in
 * the south wall z=30), y 0 is the floor, the play space y 1..12, the ceiling y 13. Pits go down to y -6.
 */
final class TowerBuild {

    static final int SIZE = 31, H = 13, MID = 15;

    // ================================================================ the five phases

    enum Theme {
        RUINS("Rozbořená citadela", "The Fallen Citadel", "<#b8b0a0>", net.kyori.adventure.bossbar.BossBar.Color.WHITE),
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
        Material[] floor, wall, ceiling;
        Material accent, trim, pillar, cap, light, glow, gate, rail, carpet, pit, puzzleOff, puzzleOn, altar;
        Material[] decor;
        String stairs, slab, lantern;
        Material plant, planter;
    }

    private static final Map<Theme, Palette> PALETTES = new HashMap<>();

    static {
        Palette p = new Palette();
        p.floor = new Material[]{Material.STONE_BRICKS, Material.STONE_BRICKS, Material.CRACKED_STONE_BRICKS, Material.MOSSY_STONE_BRICKS, Material.COBBLESTONE, Material.ANDESITE};
        p.wall = new Material[]{Material.STONE_BRICKS, Material.STONE_BRICKS, Material.MOSSY_STONE_BRICKS, Material.CRACKED_STONE_BRICKS, Material.MOSSY_COBBLESTONE};
        p.ceiling = new Material[]{Material.SPRUCE_PLANKS, Material.SPRUCE_PLANKS, Material.STRIPPED_SPRUCE_LOG};
        p.accent = Material.POLISHED_ANDESITE;
        p.trim = Material.CHISELED_STONE_BRICKS;
        p.pillar = Material.SPRUCE_LOG;
        p.cap = Material.STONE_BRICKS;
        p.light = Material.LANTERN;
        p.glow = Material.GLOWSTONE;
        p.gate = Material.IRON_BARS;
        p.rail = Material.COBBLESTONE_WALL;
        p.carpet = Material.BROWN_CARPET;
        p.pit = Material.WATER;
        p.puzzleOff = Material.MOSSY_COBBLESTONE;
        p.puzzleOn = Material.GLOWSTONE;
        p.altar = Material.CHISELED_STONE_BRICKS;
        p.decor = new Material[]{Material.COBWEB, Material.MOSS_CARPET, Material.SKELETON_SKULL, Material.BARREL, Material.HAY_BLOCK};
        p.stairs = "stone_brick_stairs";
        p.slab = "stone_brick_slab";
        p.lantern = "lantern";
        p.plant = Material.FERN;
        p.planter = Material.MOSS_BLOCK;
        PALETTES.put(Theme.RUINS, p);

        p = new Palette();
        p.floor = new Material[]{Material.PRISMARINE_BRICKS, Material.PRISMARINE_BRICKS, Material.DARK_PRISMARINE, Material.PRISMARINE, Material.MUD_BRICKS};
        p.wall = new Material[]{Material.DARK_PRISMARINE, Material.DARK_PRISMARINE, Material.PRISMARINE_BRICKS, Material.PRISMARINE};
        p.ceiling = new Material[]{Material.DARK_PRISMARINE, Material.PRISMARINE_BRICKS};
        p.accent = Material.WARPED_PLANKS;
        p.trim = Material.CHISELED_TUFF_BRICKS;
        p.pillar = Material.PRISMARINE_BRICKS;
        p.cap = Material.DARK_PRISMARINE;
        p.light = Material.SOUL_LANTERN;
        p.glow = Material.SEA_LANTERN;
        p.gate = Material.IRON_BARS;
        p.rail = Material.PRISMARINE_WALL;
        p.carpet = Material.CYAN_CARPET;
        p.pit = Material.WATER;
        p.puzzleOff = Material.DARK_PRISMARINE;
        p.puzzleOn = Material.SEA_LANTERN;
        p.altar = Material.CHISELED_TUFF;
        p.decor = new Material[]{Material.WITHER_SKELETON_SKULL, Material.TUBE_CORAL_BLOCK, Material.BRAIN_CORAL_FAN, Material.SKELETON_SKULL, Material.CANDLE};
        p.stairs = "dark_prismarine_stairs";
        p.slab = "prismarine_brick_slab";
        p.lantern = "soul_lantern";
        p.plant = Material.SEA_PICKLE;
        p.planter = Material.MUD;
        PALETTES.put(Theme.CRYPT, p);

        p = new Palette();
        p.floor = new Material[]{Material.POLISHED_BLACKSTONE_BRICKS, Material.POLISHED_BLACKSTONE_BRICKS, Material.CRACKED_POLISHED_BLACKSTONE_BRICKS, Material.BLACKSTONE, Material.POLISHED_BASALT};
        p.wall = new Material[]{Material.POLISHED_BLACKSTONE_BRICKS, Material.POLISHED_BLACKSTONE_BRICKS, Material.BLACKSTONE, Material.NETHER_BRICKS};
        p.ceiling = new Material[]{Material.BASALT, Material.POLISHED_BLACKSTONE};
        p.accent = Material.GILDED_BLACKSTONE;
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
        p.decor = new Material[]{Material.ANVIL, Material.BLAST_FURNACE, Material.SMITHING_TABLE, Material.GRINDSTONE, Material.CAULDRON};
        p.stairs = "polished_blackstone_brick_stairs";
        p.slab = "polished_blackstone_brick_slab";
        p.lantern = "lantern";
        p.plant = Material.CRIMSON_ROOTS;
        p.planter = Material.CRIMSON_NYLIUM;
        PALETTES.put(Theme.FORGE, p);

        p = new Palette();
        p.floor = new Material[]{Material.PURPUR_BLOCK, Material.PURPUR_BLOCK, Material.END_STONE_BRICKS, Material.CALCITE, Material.SMOOTH_QUARTZ};
        p.wall = new Material[]{Material.END_STONE_BRICKS, Material.END_STONE_BRICKS, Material.PURPUR_BLOCK, Material.CALCITE};
        p.ceiling = new Material[]{Material.PURPUR_BLOCK, Material.AMETHYST_BLOCK};
        p.accent = Material.AMETHYST_BLOCK;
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
        p.decor = new Material[]{Material.AMETHYST_CLUSTER, Material.END_ROD, Material.LARGE_AMETHYST_BUD, Material.CHORUS_FLOWER, Material.ENDER_CHEST};
        p.stairs = "purpur_stairs";
        p.slab = "purpur_slab";
        p.lantern = "soul_lantern";
        p.plant = Material.AMETHYST_CLUSTER;
        p.planter = Material.END_STONE;
        PALETTES.put(Theme.ASTRAL, p);

        p = new Palette();
        p.floor = new Material[]{Material.POLISHED_BLACKSTONE, Material.POLISHED_BLACKSTONE, Material.BLACK_CONCRETE, Material.POLISHED_DEEPSLATE};
        p.wall = new Material[]{Material.RED_NETHER_BRICKS, Material.RED_NETHER_BRICKS, Material.RED_CONCRETE, Material.NETHER_BRICKS};
        p.ceiling = new Material[]{Material.BLACK_CONCRETE, Material.POLISHED_BLACKSTONE};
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
        p.decor = new Material[]{Material.RED_BANNER, Material.DECORATED_POT, Material.GILDED_BLACKSTONE, Material.CRIMSON_FUNGUS, Material.RED_CANDLE};
        p.stairs = "red_nether_brick_stairs";
        p.slab = "red_nether_brick_slab";
        p.lantern = "lantern";
        p.plant = Material.CRIMSON_FUNGUS;
        p.planter = Material.CRIMSON_NYLIUM;
        PALETTES.put(Theme.CROWN, p);
    }

    // ================================================================ layouts

    enum Layout {
        /** Two rows of pillars: cover from arrows. */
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
        /** Boss arena: open floor, a throne, eight great columns. */
        ARENA,
        /** A corridor between walls with trap vents. */
        GAUNTLET,
        /** A pit with a path of platforms over it. */
        PARKOUR,
        /** Hall with a puzzle board. */
        PUZZLE,
        /** A quiet shrine: altar, chests, candles. */
        SHRINE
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
        int[] checkpoint, altar, finish;
        /** The y of the pit (falling under it = fell off). */
        int pitTop = Integer.MIN_VALUE;
        final Theme theme;
        final Layout layout;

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

        void air(int x, int y, int z) {
            set(x, y, z, Material.AIR);
        }

        BlockData get(int x, int y, int z) {
            return blocks.get(key(x, y, z));
        }

        boolean solid(int x, int y, int z) {
            BlockData d = get(x, y, z);
            return d != null && d.getMaterial().isSolid();
        }

        boolean free(int x, int y, int z) {
            BlockData d = get(x, y, z);
            return d == null || d.getMaterial().isAir() || !d.getMaterial().isSolid() && !d.getMaterial().name().contains("LAVA") && !d.getMaterial().name().contains("WATER")
                    && !d.getMaterial().name().endsWith("_WALL") && !d.getMaterial().name().endsWith("FENCE") && !d.getMaterial().name().endsWith("PANE") && d.getMaterial() != Material.IRON_BARS
                    && d.getMaterial() != Material.COBWEB;
        }

        void fill(int x1, int y1, int z1, int x2, int y2, int z2, Material m) {
            for (int x = Math.min(x1, x2); x <= Math.max(x1, x2); x++)
                for (int y = Math.min(y1, y2); y <= Math.max(y1, y2); y++)
                    for (int z = Math.min(z1, z2); z <= Math.max(z1, z2); z++) set(x, y, z, m);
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

    private static BlockData bd(String s) {
        try {
            return Bukkit.createBlockData("minecraft:" + s);
        } catch (IllegalArgumentException e) {
            return Material.STONE_BRICKS.createBlockData();
        }
    }

    private static Material pick(Material[] arr, Random r) {
        return arr[r.nextInt(arr.length)];
    }

    // ================================================================ planning a room

    /** Plans a whole room (shell, gates, layout) in local coordinates. */
    static Plan plan(Theme theme, Layout layout, long seed) {
        Random r = new Random(seed);
        Plan pl = new Plan(theme, layout);
        Palette p = theme.palette();
        shell(pl, p, r);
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
        if (layout != Layout.PARKOUR && layout != Layout.GAUNTLET) spawnPoints(pl);
        return pl;
    }

    /** Floor, walls with pilasters and bands, a beamed ceiling with hanging lights, the two gates and the vestibule. */
    private static void shell(Plan pl, Palette p, Random r) {
        // the floor: a border in the accent, an inlaid ring in the middle, the rest a weathered mix
        for (int x = 1; x < SIZE - 1; x++)
            for (int z = 1; z < SIZE - 1; z++) {
                double d = Math.hypot(x - MID, z - MID);
                Material m;
                if (x <= 2 || z <= 2 || x >= SIZE - 3 || z >= SIZE - 3) m = p.accent;
                else if (Math.abs(d - 6.5) < 0.6 || Math.abs(d - 3) < 0.5) m = p.trim;
                else m = pick(p.floor, r);
                pl.set(x, 0, z, m);
                pl.set(x, -1, z, p.floor[0]);
            }
        // walls
        for (int i = 0; i < SIZE; i++)
            for (int y = -1; y <= H; y++) {
                Material m = y <= 0 || y == 1 || y == 7 || y == H ? p.trim : pick(p.wall, r);
                pl.set(i, y, 0, m);
                pl.set(i, y, SIZE - 1, m);
                pl.set(0, y, i, m);
                pl.set(SIZE - 1, y, i, m);
            }
        // pilasters every 5 blocks along the walls, a light set into each
        for (int i = 5; i < SIZE - 1; i += 5) {
            // (not in front of the two gates)
            boolean ns = i != MID;
            for (int y = 1; y < H; y++) {
                Material m = y == H - 1 ? p.cap : y == 4 || y == 9 ? p.glow : p.pillar;
                if (ns) pl.set(i, y, 1, m);
                if (ns) pl.set(i, y, SIZE - 2, m);
                pl.set(1, y, i, m);
                pl.set(SIZE - 2, y, i, m);
            }
        }
        // ceiling with beams and hanging lanterns on chains
        for (int x = 0; x < SIZE; x++)
            for (int z = 0; z < SIZE; z++) pl.set(x, H, z, x % 5 == 0 || z % 5 == 0 ? p.trim : pick(p.ceiling, r));
        for (int x = 5; x < SIZE - 1; x += 5)
            for (int z = 5; z < SIZE - 1; z += 5) {
                if (x == 5 || x == 25 || z == 5 || z == 25 || (x == MID && z == MID)) continue;
                pl.set(x, H - 1, z, Material.IRON_CHAIN);
                pl.set(x, H - 2, z, bd(p.lantern + "[hanging=true]"));
            }
        // the north exit: a gate three wide, four high, in a trim arch
        for (int x = MID - 2; x <= MID + 2; x++) for (int y = 1; y <= 5; y++) pl.set(x, y, 0, p.cap);
        for (int x = MID - 1; x <= MID + 1; x++) for (int y = 1; y <= 4; y++) pl.set(x, y, 0, p.gate);
        // the vestibule behind it: where stepping in takes the party up
        for (int x = MID - 2; x <= MID + 2; x++)
            for (int z = -4; z <= -1; z++)
                for (int y = 0; y <= 6; y++) {
                    boolean edge = x == MID - 2 || x == MID + 2 || z == -4 || y == 0 || y == 6;
                    pl.set(x, y, z, edge ? (y == 0 ? p.trim : p.cap) : Material.AIR);
                }
        pl.set(MID, 5, -3, p.glow);
        // the south entrance: a closed gate the party came through (decorative)
        for (int x = MID - 2; x <= MID + 2; x++) for (int y = 1; y <= 5; y++) pl.set(x, y, SIZE - 1, p.cap);
        for (int x = MID - 1; x <= MID + 1; x++) for (int y = 1; y <= 4; y++) pl.set(x, y, SIZE - 1, p.gate);
        // a runner of carpet from the entrance
        for (int z = SIZE - 2; z >= SIZE - 5; z--) pl.set(MID, 1, z, p.carpet);
        // some wear: decor along the walls
        for (int i = 0; i < 10; i++) {
            int side = r.nextInt(4), a = 3 + r.nextInt(SIZE - 6);
            int x = side == 0 ? 2 : side == 1 ? SIZE - 3 : a, z = side == 2 ? 2 : side == 3 ? SIZE - 3 : a;
            if (Math.abs(x - MID) <= 2 && (z <= 3 || z >= SIZE - 4)) continue;
            if (pl.free(x, 1, z)) pl.set(x, 1, z, decor(p, r));
        }
    }

    private static BlockData decor(Palette p, Random r) {
        Material m = pick(p.decor, r);
        if (m == Material.CANDLE || m == Material.RED_CANDLE) return bd(m.getKey().getKey() + "[candles=" + (1 + r.nextInt(4)) + ",lit=true]");
        if (m == Material.CHORUS_FLOWER || m == Material.CRIMSON_FUNGUS) return Material.FLOWER_POT.createBlockData();
        return m.createBlockData();
    }

    /** A thick pillar (2x2) with a capital and base, from the floor to the ceiling. */
    private static void pillar(Plan pl, Palette p, int x, int z) {
        for (int dx = 0; dx <= 1; dx++)
            for (int dz = 0; dz <= 1; dz++)
                for (int y = 1; y < H; y++) pl.set(x + dx, y, z + dz, y == 1 || y == H - 1 ? p.cap : y == 6 ? p.trim : p.pillar);
    }

    private static void hall(Plan pl, Palette p, Random r) {
        for (int z : new int[]{7, 13, 19}) {
            pillar(pl, p, 8, z);
            pillar(pl, p, 21, z);
        }
        // braziers between the pillars
        for (int z : new int[]{10, 16}) {
            brazier(pl, p, 9, z);
            brazier(pl, p, 21, z);
        }
        // a long rug down the middle
        for (int z = 4; z <= 26; z++) pl.set(MID, 1, z, p.carpet);
    }

    private static void brazier(Plan pl, Palette p, int x, int z) {
        pl.set(x, 1, z, p.rail);
        pl.set(x, 2, z, p == PALETTES.get(Theme.CRYPT) || p == PALETTES.get(Theme.ASTRAL) ? bd("soul_campfire[lit=true]") : bd("campfire[lit=true]"));
    }

    private static void terrace(Plan pl, Palette p, Random r) {
        int[][] corners = {{3, 3}, {SIZE - 10, 3}, {3, SIZE - 10}, {SIZE - 10, SIZE - 10}};
        for (int[] c : corners) {
            for (int x = c[0]; x < c[0] + 7; x++)
                for (int z = c[1]; z < c[1] + 7; z++) {
                    pl.set(x, 1, z, pick(p.wall, r));
                    pl.set(x, 2, z, p.accent);
                }
            // railing on the two inner sides, broken by the stairs
            boolean west = c[0] < MID, north = c[1] < MID;
            int railX = west ? c[0] + 6 : c[0], railZ = north ? c[1] + 6 : c[1];
            for (int i = 0; i < 7; i++) {
                if (i < 2 || i > 4) {
                    pl.set(railX, 3, c[1] + i, p.rail);
                    pl.set(c[0] + i, 3, railZ, p.rail);
                }
            }
            // stairs down to the floor in the middle of both inner sides
            String fx = west ? "west" : "east", fz = north ? "north" : "south";
            for (int i = 2; i <= 4; i++) {
                pl.set(railX + (west ? 1 : -1), 1, c[1] + i, bd(p.stairs + "[facing=" + fx + ",half=bottom]"));
                pl.set(railX, 2, c[1] + i, bd(p.stairs + "[facing=" + fx + ",half=bottom]"));
                pl.set(c[0] + i, 1, railZ + (north ? 1 : -1), bd(p.stairs + "[facing=" + fz + ",half=bottom]"));
                pl.set(c[0] + i, 2, railZ, bd(p.stairs + "[facing=" + fz + ",half=bottom]"));
            }
            // a lamp post on each terrace
            int lx = c[0] + 3, lz = c[1] + 3;
            pl.set(lx, 3, lz, p.rail);
            pl.set(lx, 4, lz, p.rail);
            pl.set(lx, 5, lz, p.glow);
        }
        brazier(pl, p, MID, MID);
    }

    private static void ring(Plan pl, Palette p, Random r, boolean arena) {
        int radius = arena ? 14 : 12;
        for (int x = 1; x < SIZE - 1; x++)
            for (int z = 1; z < SIZE - 1; z++) {
                double d = Math.hypot(x - MID, z - MID);
                if (d > radius + 0.5 && !(Math.abs(x - MID) <= 1 && (z < 4 || z > SIZE - 5))) {
                    // outside the ring: planted beds and rubble a step up
                    pl.set(x, 1, z, d > radius + 2 ? pick(p.wall, r) : p.planter);
                    if (d <= radius + 2 && r.nextInt(3) == 0) pl.set(x, 2, z, p.plant.createBlockData());
                }
            }
        int cols = 8;
        for (int i = 0; i < cols; i++) {
            double a = Math.PI * 2 * i / cols + Math.PI / cols;
            int x = (int) Math.round(MID + Math.cos(a) * (radius - 1.5)), z = (int) Math.round(MID + Math.sin(a) * (radius - 1.5));
            for (int y = 1; y < H; y++) pl.set(x, y, z, y == 1 || y == H - 1 ? p.cap : y % 4 == 0 ? p.trim : p.pillar);
            pl.set(x, 5, z, p.glow);
        }
        if (arena) {
            // the throne at the north side
            for (int x = MID - 3; x <= MID + 3; x++) for (int z = 3; z <= 5; z++) pl.set(x, 1, z, p.trim);
            for (int x = MID - 1; x <= MID + 1; x++) for (int y = 2; y <= 5; y++) pl.set(x, y, 3, y == 5 ? p.cap : p.accent);
            pl.set(MID, 2, 4, bd(p.stairs + "[facing=south,half=bottom]"));
            pl.set(MID - 1, 2, 4, p.rail);
            pl.set(MID + 1, 2, 4, p.rail);
            for (int x = MID - 3; x <= MID + 3; x += 6) for (int y = 2; y <= 4; y++) pl.set(x, y, 4, p.rail);
            pl.set(MID - 3, 5, 4, p.glow);
            pl.set(MID + 3, 5, 4, p.glow);
            // the floor emblem: a star of the accent
            for (int i = 0; i < 8; i++) {
                double a = Math.PI * i / 4;
                for (double t = 1; t < 8; t += 0.5) pl.set((int) Math.round(MID + Math.cos(a) * t), 0, (int) Math.round(MID + Math.sin(a) * t), p.accent);
            }
        } else {
            // the dais in the middle
            for (int x = MID - 3; x <= MID + 3; x++)
                for (int z = MID - 3; z <= MID + 3; z++) {
                    double d = Math.hypot(x - MID, z - MID);
                    if (d <= 2.2) pl.set(x, 1, z, p.trim);
                    else if (d <= 3.3) pl.set(x, 1, z, bd(p.slab + "[type=bottom]"));
                }
            brazier(pl, p, MID, MID);
            pl.set(MID, 1, MID, p.trim);
        }
    }

    private static void court(Plan pl, Palette p, Random r) {
        // low walls to hide behind, a fountain in the middle and planters
        int[][] covers = {{6, 8, 4, 0}, {20, 8, 4, 0}, {6, 21, 4, 0}, {20, 21, 4, 0}, {9, 14, 0, 3}, {21, 14, 0, 3}};
        for (int[] c : covers) {
            for (int i = 0; i <= Math.max(c[2], c[3]); i++) {
                int x = c[0] + (c[2] > 0 ? i : 0), z = c[1] + (c[3] > 0 ? i : 0);
                pl.set(x, 1, z, pick(p.wall, r));
                if (r.nextInt(3) > 0) pl.set(x, 2, z, p.rail);
            }
        }
        // fountain
        for (int x = MID - 2; x <= MID + 2; x++)
            for (int z = MID - 2; z <= MID + 2; z++) {
                boolean rim = Math.abs(x - MID) == 2 || Math.abs(z - MID) == 2;
                pl.set(x, 1, z, rim ? p.trim : centerFill(p));
            }
        pl.set(MID, 2, MID, p.cap);
        pl.set(MID, 3, MID, p.glow);
        // corner planters with plants
        for (int[] c : new int[][]{{3, 3}, {SIZE - 5, 3}, {3, SIZE - 5}, {SIZE - 5, SIZE - 5}}) {
            for (int x = c[0]; x < c[0] + 2; x++)
                for (int z = c[1]; z < c[1] + 2; z++) {
                    pl.set(x, 1, z, p.planter);
                    pl.set(x, 2, z, p.plant.createBlockData());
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
        // four blocks of masonry in the corners, windows in them, a cross of corridors 9 wide
        int[][] q = {{2, 2}, {19, 2}, {2, 19}, {19, 19}};
        for (int[] c : q) {
            for (int x = c[0]; x < c[0] + 10; x++)
                for (int z = c[1]; z < c[1] + 10; z++)
                    for (int y = 1; y < H; y++) {
                        boolean face = x == c[0] || z == c[1] || x == c[0] + 9 || z == c[1] + 9;
                        if (!face) pl.set(x, y, z, p.wall[0]);
                        else pl.set(x, y, z, y == 1 || y == 7 ? p.trim : y == 4 && (x + z) % 3 == 0 ? p.glow : pick(p.wall, r));
                    }
        }
        // the corridors' braziers
        brazier(pl, p, MID, 6);
        brazier(pl, p, MID, 24);
        brazier(pl, p, 6, MID);
        brazier(pl, p, 24, MID);
    }

    private static void bridges(Plan pl, Palette p, Random r) {
        // a sunken middle (3 deep) with three bridges over it; stairs down at the sides
        Material fill = p.pit == Material.AIR ? Material.MAGMA_BLOCK : p.pit;
        for (int x = 6; x <= 24; x++)
            for (int z = 7; z <= 23; z++) {
                boolean bridge = Math.abs(x - MID) <= 1 || Math.abs(z - MID) <= 1 && x > 8 && x < 22;
                if (bridge) continue;
                // one block down (a jump gets out), shallow water in the wet phases
                pl.set(x, 0, z, Material.AIR);
                pl.set(x, -1, z, fill == Material.WATER ? Material.WATER : pick(p.floor, r));
                pl.set(x, -2, z, p.floor[0]);
            }
        // railings along the bridges
        for (int z = 7; z <= 23; z++) {
            if (Math.abs(z - MID) > 1) {
                pl.set(MID - 2, 1, z, p.rail);
                pl.set(MID + 2, 1, z, p.rail);
            }
        }
        for (int x = 9; x <= 21; x++) if (Math.abs(x - MID) > 2) {
            pl.set(x, 1, MID - 2, p.rail);
            pl.set(x, 1, MID + 2, p.rail);
        }
        for (int i = 0; i < 4; i++) pillar(pl, p, i % 2 == 0 ? 3 : SIZE - 5, i < 2 ? 4 : SIZE - 6);
    }

    /** Arrow slits along both walls, fire vents across the floor; the finish plate at the north end. */
    private static void gauntlet(Plan pl, Palette p, Random r) {
        for (int z = 2; z <= 28; z++)
            for (int y = 1; y < H; y++) {
                pl.set(8, y, z, y == 1 || y == 7 ? p.trim : pick(p.wall, r));
                pl.set(22, y, z, y == 1 || y == 7 ? p.trim : pick(p.wall, r));
            }
        // the arrow slits: every 4 blocks, at chest height, both sides
        for (int z = 6; z <= 24; z += 4) {
            pl.set(8, 2, z, Material.DISPENSER.createBlockData(d -> ((org.bukkit.block.data.Directional) d).setFacing(org.bukkit.block.BlockFace.EAST)));
            pl.arrowSlits.add(new int[]{9, 2, z, 1});
            pl.set(22, 2, z + 2, Material.DISPENSER.createBlockData(d -> ((org.bukkit.block.data.Directional) d).setFacing(org.bukkit.block.BlockFace.WEST)));
            pl.arrowSlits.add(new int[]{21, 2, z + 2, -1});
        }
        // the vents: rows across the corridor
        for (int z = 8; z <= 24; z += 5)
            for (int x = 9; x <= 21; x++) {
                pl.set(x, 0, z, Material.IRON_TRAPDOOR.createBlockData());
                pl.set(x, -1, z, Material.MAGMA_BLOCK);
                pl.vents.add(new int[]{x, 1, z});
            }
        // safe alcoves and the finish
        for (int x = 12; x <= 18; x++) for (int z = 2; z <= 4; z++) pl.set(x, 0, z, p.trim);
        pl.finish = new int[]{MID, 1, 3};
        pl.set(MID, 1, 3, Material.HEAVY_WEIGHTED_PRESSURE_PLATE);
        for (int z = 26; z <= 28; z++) for (int x = 9; x <= 21; x++) pl.set(x, 0, z, p.accent);
    }

    /** A pit across the room and a path of platforms over it, safe distances only, with a checkpoint halfway. */
    private static void parkour(Plan pl, Palette p, Random r) {
        Material fill = p.pit == Material.AIR ? Material.BLACK_STAINED_GLASS : p.pit;
        for (int x = 1; x < SIZE - 1; x++)
            for (int z = 5; z <= 25; z++) {
                for (int y = -6; y <= 0; y++) pl.set(x, y, z, Material.AIR);
                pl.set(x, -6, z, p.floor[0]);
                pl.set(x, -5, z, fill);
            }
        // the pit's own walls, so nothing flows out into the void
        for (int y = -6; y <= -1; y++) {
            for (int z = 4; z <= 26; z++) {
                pl.set(0, y, z, p.wall[0]);
                pl.set(SIZE - 1, y, z, p.wall[0]);
            }
            for (int x = 0; x < SIZE; x++) {
                pl.set(x, y, 4, p.wall[0]);
                pl.set(x, y, 26, p.wall[0]);
            }
        }
        pl.pitTop = -1;
        // start and finish ledges are the floor at z 26..29 and 1..4
        int x = MID, y = 0, z = 26;
        int[] last = {x, y, z};
        int n = 0;
        while (z > 6) {
            int dz = 2 + r.nextInt(2), dx = r.nextInt(5) - 2, dy = r.nextInt(3) - 1;
            if (dz == 3 && dy > 0) dy = 0; // never a long jump up
            int nx = Math.max(4, Math.min(SIZE - 5, x + dx)), ny = Math.max(-1, Math.min(3, y + dy)), nz = z - dz;
            if (Math.hypot(nx - x, nz - z) > 3.6) nx = x + Integer.signum(nx - x);
            x = nx;
            y = ny;
            z = nz;
            if (z <= 5) break;
            Material m = n % 2 == 0 ? p.accent : p.trim;
            pl.set(x, y, z, m);
            if (r.nextInt(3) == 0) pl.set(x + (r.nextBoolean() ? 1 : -1), y, z, m);
            pl.path.add(new int[]{x, y, z});
            if (pl.checkpoint == null && z <= MID) {
                // the checkpoint: a wider block of gold
                pl.set(x - 1, y, z, Material.GOLD_BLOCK);
                pl.set(x, y, z, Material.GOLD_BLOCK);
                pl.set(x + 1, y, z, Material.GOLD_BLOCK);
                pl.checkpoint = new int[]{x, y + 1, z};
            }
            n++;
            last = new int[]{x, y, z};
        }
        // a last step onto the finish ledge must be reachable: close a too-wide gap with one more block
        if (last[2] - 4 > 3) {
            int mz = last[2] - 3;
            pl.set(last[0], Math.min(last[1], 0), mz, p.accent);
            pl.path.add(new int[]{last[0], Math.min(last[1], 0), mz});
        }
        if (pl.checkpoint == null) pl.checkpoint = new int[]{MID, 1, 27};
        pl.finish = new int[]{MID, 1, 3};
        // hanging lights over the pit
        for (int[] s : pl.path) if (s[2] % 4 == 0) pl.set(s[0], H - 2, s[2], bd(p.lantern + "[hanging=true]"));
    }

    /** A hall with a 4x4 board of light tiles in the middle and a four-colour Simon panel by the exit. */
    private static void puzzle(Plan pl, Palette p, Random r) {
        hall(pl, p, r);
        for (int z = 4; z <= 26; z++) pl.set(MID, 1, z, Material.AIR);
        // the board: 4x4 tiles two apart, framed
        for (int x = MID - 5; x <= MID + 5; x++) for (int z = MID - 5; z <= MID + 5; z++) pl.set(x, 0, z, p.trim);
        for (int i = 0; i < 4; i++)
            for (int j = 0; j < 4; j++) {
                int x = MID - 3 + i * 2, z = MID - 3 + j * 2;
                pl.set(x, 1, z, p.puzzleOff);
                pl.tiles.add(new int[]{x, 1, z});
            }
        // the Simon panel: four coloured blocks on the north wall
        Material[] simon = {Material.RED_CONCRETE, Material.LIME_CONCRETE, Material.LIGHT_BLUE_CONCRETE, Material.YELLOW_CONCRETE};
        for (int i = 0; i < 4; i++) {
            int x = MID - 6 + i * 4 + (i >= 2 ? 1 : 0);
            pl.set(x, 2, 2, simon[i]);
            pl.set(x, 3, 2, Material.REDSTONE_LAMP);
            pl.chests.add(new int[]{x, 2, 2, i});
        }
    }

    /** An altar under a dome of light, three chests, candles round it. */
    private static void shrine(Plan pl, Palette p, Random r) {
        for (int x = MID - 4; x <= MID + 4; x++)
            for (int z = MID - 4; z <= MID + 4; z++) {
                double d = Math.hypot(x - MID, z - MID);
                if (d <= 4.4) pl.set(x, 0, z, d <= 1.5 ? p.trim : p.accent);
            }
        for (int x = MID - 1; x <= MID + 1; x++) for (int z = MID - 1; z <= MID + 1; z++) pl.set(x, 1, z, bd(p.slab + "[type=bottom]"));
        pl.set(MID, 1, MID, p.altar);
        pl.altar = new int[]{MID, 2, MID};
        pl.set(MID, H - 1, MID, p.glow);
        pl.set(MID, H - 2, MID, Material.IRON_CHAIN);
        pl.set(MID, H - 3, MID, bd(p.lantern + "[hanging=true]"));
        int[][] chests = {{MID - 5, MID}, {MID, MID - 5}, {MID + 5, MID}};
        for (int[] c : chests) {
            String face = c[0] < MID ? "east" : c[0] > MID ? "west" : "south";
            pl.set(c[0], 1, c[1], bd("chest[facing=" + face + "]"));
            pl.chests.add(new int[]{c[0], 1, c[1]});
        }
        for (int i = 0; i < 12; i++) {
            double a = Math.PI * 2 * i / 12;
            int x = (int) Math.round(MID + Math.cos(a) * 7), z = (int) Math.round(MID + Math.sin(a) * 7);
            if (pl.free(x, 1, z)) pl.set(x, 1, z, bd("candle[candles=" + (1 + r.nextInt(4)) + ",lit=true]"));
        }
        for (int[] c : new int[][]{{4, 4}, {26, 4}, {4, 26}, {26, 26}}) pillar(pl, p, c[0] - 1, c[1] - 1);
    }

    /** Places to put enemies: floor with three free blocks above, not by the entrance, not in a pit. */
    private static void spawnPoints(Plan pl) {
        for (int x = 3; x <= SIZE - 4; x++)
            for (int z = 3; z <= SIZE - 7; z++)
                for (int y = 3; y >= -2; y--) {
                    if (pl.solid(x, y, z) && pl.free(x, y + 1, z) && pl.free(x, y + 2, z) && pl.free(x, y + 3, z)) {
                        BlockData d = pl.get(x, y, z);
                        if (d.getMaterial() == Material.MAGMA_BLOCK || d.getMaterial() == Material.CAMPFIRE || d.getMaterial() == Material.SOUL_CAMPFIRE) break;
                        if (y >= 0 && Math.hypot(x - MID, z - (SIZE - 2)) > 8) pl.spawns.add(new int[]{x, y + 1, z});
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

        /** Places {@code blocks} (world coordinates), then runs {@code done}. */
        void add(Map<Long, BlockData> blocks, Runnable done) {
            jobs.add(new Object[]{new ArrayList<>(blocks.entrySet()).iterator(), done});
        }

        boolean busy() {
            return !jobs.isEmpty();
        }

        @SuppressWarnings("unchecked")
        private void tick() {
            int budget = 6000;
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
        // solid blocks first, then the ones that hang on others (lanterns, carpets, candles)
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

    /** Air over every block of a placed plan (taking a room down). Fluids first so nothing flows. */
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
