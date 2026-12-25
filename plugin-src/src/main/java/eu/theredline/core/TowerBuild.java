package eu.theredline.core;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.data.BlockData;
import org.bukkit.plugin.Plugin;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

/**
 * The rooms of Roguelike Tower as the game sees them: the five phases, which room belongs where, the {@link Plan} of a
 * room and putting it into the world a few thousand blocks a tick. What the rooms look like is drawn by
 * {@link TowerHalls} with the builder's kit of {@link TowerArch}.
 * <p>
 * Enemies' places, hidden chests, trap vents, the path over the chasm and the puzzles' places all come out of the plan,
 * so the game and the blocks always agree. Everything an enemy or a chest stands on can be walked to
 * ({@link #walkable}).
 * <p>
 * Local coordinates of a room: x and z 0..40 (walls on 0 and 40, the exit gate in the north wall z=0, the entrance in
 * the south wall z=40), y 0 is the floor, the play space y 1..15, the ceiling y 16. Behind the gate is the hall with the
 * two ways up (z -8..-1). Pits go down to y -7.
 */
final class TowerBuild {

    static final int SIZE = 41, H = 16, MID = 20;
    /** The two ways up behind the gate: their middles (x), and where one goes in (z smaller than this). */
    static final int LEFT = MID - 3, RIGHT = MID + 3, WAY_Z = -4;

    // ================================================================ the five phases

    enum Theme {
        RUINS("Rozbořená citadela", "The Fallen Citadel", "<#c9bfa8>", net.kyori.adventure.bossbar.BossBar.Color.WHITE, Material.IRON_BARS, Material.MOSSY_COBBLESTONE, Material.OCHRE_FROGLIGHT),
        CRYPT("Zaplavené krypty", "The Drowned Crypts", "<#4fd1c5>", net.kyori.adventure.bossbar.BossBar.Color.BLUE, Material.IRON_BARS, Material.POLISHED_TUFF, Material.SEA_LANTERN),
        FORGE("Pekelná kovárna", "The Infernal Forge", "<#ff7a2f>", net.kyori.adventure.bossbar.BossBar.Color.YELLOW, Material.IRON_BARS, Material.CHISELED_NETHER_BRICKS, Material.SHROOMLIGHT),
        ASTRAL("Hvězdná observatoř", "The Astral Observatory", "<#c38bff>", net.kyori.adventure.bossbar.BossBar.Color.PURPLE, Material.PURPLE_STAINED_GLASS_PANE, Material.CRYING_OBSIDIAN, Material.PEARLESCENT_FROGLIGHT),
        CROWN("Rudá koruna", "The Redline Crown", "<#ff3b3b>", net.kyori.adventure.bossbar.BossBar.Color.RED, Material.RED_STAINED_GLASS_PANE, Material.CHISELED_POLISHED_BLACKSTONE, Material.SHROOMLIGHT);

        final String cs, en, color;
        final net.kyori.adventure.bossbar.BossBar.Color bar;
        /** What closes the gates; a rune stone before and after it is lit. */
        final Material gate, runeOff, runeOn;

        Theme(String cs, String en, String color, net.kyori.adventure.bossbar.BossBar.Color bar, Material gate, Material runeOff, Material runeOn) {
            this.cs = cs;
            this.en = en;
            this.color = color;
            this.bar = bar;
            this.gate = gate;
            this.runeOff = runeOff;
            this.runeOn = runeOn;
        }

        String name(Lang.Language l) {
            return l == Lang.Language.CS ? cs : en;
        }
    }

    // ================================================================ layouts

    enum Layout {
        // the mechanical rooms, in every phase
        /** A corridor of traps. */
        GAUNTLET,
        /** A chasm with a path of platforms over it. */
        PARKOUR,
        /** The three riddles' halls ({@link TowerPuzzle}). */
        CRYSTALS, RUNES, MIRRORS,
        /** A quiet shrine: altar, chests, candles. */
        SHRINE,
        // three fighting rooms and a boss hall for every phase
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
        final List<int[]> chests = new ArrayList<>();
        /** Where a hidden chest may stand (x, z, which way it faces). */
        final List<int[]> nooks = new ArrayList<>();
        /** Hidden chests to loot once the room is clear: x, y, z, kind (0 chest, 1 barrel, 2 a rare vault). */
        final List<int[]> stashes = new ArrayList<>();
        /** Spots where the room's ambience (drips, embers, motes) comes from. */
        final List<int[]> ambience = new ArrayList<>();
        /** The models standing and floating about ({@link TowerProps}). */
        final List<TowerProps.Prop> props = new ArrayList<>();
        int[] checkpoint, altar, finish;
        /** Where the boss (or the mini-boss) stands when the party comes in. */
        int[] boss = {MID, 1, 12};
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

    // ================================================================ planning a room

    /** Plans a whole room in local coordinates: the architecture, then the hidden chests and the enemies' places. */
    static Plan plan(Theme theme, Layout layout, long seed) {
        Random r = new Random(seed);
        Plan pl = new Plan(theme, layout);
        TowerHalls.draw(pl, r);
        stash(pl, r);
        TowerProps.dress(pl);
        spawnPoints(pl);
        return pl;
    }

    /**
     * One to three hidden chests in the nooks the room was drawn with (behind the columns, in the corners): a basic one,
     * a rare one, or now and then a legendary one. The game lets them be opened once the room is clear.
     */
    private static void stash(Plan pl, Random r) {
        java.util.Set<Long> reach = walkable(pl);
        List<int[]> spots = new ArrayList<>();
        for (int[] n : pl.nooks) {
            if (!pl.solid(n[0], 0, n[1]) || !pl.empty(n[0], 1, n[1]) || !pl.empty(n[0], 2, n[1])) continue;
            int fx = n[0] + (n[2] == 1 ? -1 : n[2] == 3 ? 1 : 0), fz = n[1] + (n[2] == 0 ? 1 : n[2] == 2 ? -1 : 0);
            if (pl.layout == Layout.PARKOUR || reach.contains(key(fx, 1, fz))) spots.add(n);
        }
        int n = 1 + (r.nextInt(3) == 0 ? 1 : 0) + (r.nextInt(8) == 0 ? 1 : 0);
        for (int i = 0; i < n && !spots.isEmpty(); i++) {
            int[] s = spots.remove(r.nextInt(spots.size()));
            // 0 basic, 1 rare, 2 legendary: the game shows the chest as a model over an invisible (but clickable) block
            int roll = r.nextInt(100), kind = roll < 10 ? 2 : roll < 35 ? 1 : 0;
            pl.set(s[0], 1, s[1], bd("barrier"));
            pl.stashes.add(new int[]{s[0], 1, s[1], kind, s[2]});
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
        // (candles stand in the way on tables and altars: nobody walks over those)
        if (n.endsWith("_WALL") || n.endsWith("FENCE") || n.endsWith("PANE") || n.endsWith("CANDLE") || m == Material.IRON_BARS) return true;
        return m.isSolid();
    }

    private static boolean supports(BlockData d) {
        if (d == null) return false;
        Material m = d.getMaterial();
        String n = m.name();
        // a fence or a wall is a block and a half high: nobody steps up on it
        if (n.endsWith("_WALL") || n.endsWith("FENCE") || n.endsWith("PANE") || m == Material.IRON_BARS || n.contains("CAMPFIRE")) return false;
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
                if (nx < 1 || nx > SIZE - 2 || nz < -7 || nz > SIZE - 2) continue;
                for (int dy = 1; dy >= -3; dy--) {
                    int ny = c[1] + dy;
                    if (dy == 1 && blocks(pl.get(c[0], c[1] + 2, c[2]))) continue;
                    // one wades in the water, a block lower: out of it only onto its edge
                    if (dy == 1 && pl.get(c[0], c[1] - 1, c[2]) != null && pl.get(c[0], c[1] - 1, c[2]).getMaterial() == Material.WATER) continue;
                    if (dy < 0 && (blocks(pl.get(nx, c[1], nz)) || blocks(pl.get(nx, c[1] + 1, nz)))) break;
                    // a cloth on a table or an altar is no step either
                    if (dy == 1 && pl.get(nx, ny, nz) != null && pl.get(nx, ny, nz).getMaterial().name().endsWith("CARPET")) continue;
                    if (standable(pl, nx, ny, nz)) {
                        if (seen.add(key(nx, ny, nz))) q.add(new int[]{nx, ny, nz});
                        break;
                    }
                }
            }
        }
        return seen;
    }

    /** Places to put enemies: on whole blocks one can walk to, with room above, not by the entrance, not on the furniture. */
    private static void spawnPoints(Plan pl) {
        java.util.Set<Long> reach = walkable(pl);
        for (int x = 3; x <= SIZE - 4; x++)
            for (int z = 3; z <= SIZE - 9; z++) {
                if (Math.hypot(x - MID, z - (SIZE - 2)) <= 10) continue;
                for (int y = 3; y >= 0; y--) {
                    if (!pl.solid(x, y, z)) continue;
                    if (pl.get(x, y, z).getMaterial().name().endsWith("_SLAB")) break;
                    // (what stands alone, like a table, is no floor: its neighbours must be as high)
                    int level = 0;
                    for (int[] d : new int[][]{{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) if (pl.solid(x + d[0], y, z + d[1]) && pl.empty(x + d[0], y + 1, z + d[1])) level++;
                    if (level >= 3 && pl.empty(x, y + 1, z) && pl.empty(x, y + 2, z) && pl.empty(x, y + 3, z) && reach.contains(key(x, y + 1, z))) pl.spawns.add(new int[]{x, y + 1, z});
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
