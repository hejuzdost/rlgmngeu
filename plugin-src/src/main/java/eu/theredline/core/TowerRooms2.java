package eu.theredline.core;

import eu.theredline.core.TowerBuild.Plan;
import eu.theredline.core.TowerBuild.Theme;
import org.bukkit.Material;

import java.util.Random;

import static eu.theredline.core.TowerRooms.H;
import static eu.theredline.core.TowerRooms.L;
import static eu.theredline.core.TowerRooms.M;

/** The hand-designed rooms of phase 2 (the drowned crypts) and phase 3 (the infernal forge). See {@link TowerRooms}. */
final class TowerRooms2 {
    private TowerRooms2() {}

    // ==================================================================================================
    // PHASE 2 - THE DROWNED CRYPTS: sea-worn prismarine, tuff and mud, standing water, bones, soul light
    // ==================================================================================================

    private static void cryptFrame(TowerRooms d, long seed) {
        d.envelope(Theme.CRYPT, seed, Material.PRISMARINE_BRICKS, new Material[]{Material.DARK_PRISMARINE, Material.MUD, Material.PRISMARINE, Material.MUD_BRICKS},
                Material.DARK_PRISMARINE, new Material[]{Material.PRISMARINE, Material.MUD_BRICKS, Material.TUFF_BRICKS}, Material.POLISHED_TUFF, Material.TUFF_BRICKS, Material.DARK_PRISMARINE);
    }

    /**
     * The ossuary: a low vaulted hall whose walls are nothing but bones in niches. Four squat piers carry cross arches,
     * a drain of black water runs down the east side under little bridges, burial slabs with candles lie in rows, and in
     * the south-east the roots and mud have broken in.
     */
    static void ossuary(TowerRooms d, Plan pl, Random r, long seed) {
        cryptFrame(d, seed);
        // the vault comes down: the room is ten high, heavy
        d.fill(1, 11, 1, L - 1, H - 1, L - 1, Material.MUD_BRICKS);
        for (int x = 1; x < L; x++) for (int z = 1; z < L; z++) if ((x % 10 == 0 || z % 10 == 0)) d.b(x, 10, z, Material.TUFF_BRICKS);
        // the bone walls: niches all round, three rows, skulls looking out
        for (int side = 0; side < 4; side++)
            for (int a = 2; a <= L - 2; a++) {
                if (side < 2 && Math.abs(a - M) <= 4) continue;
                for (int y = 1; y <= 9; y++) {
                    int row = (y - 1) % 3;
                    if (row == 2) d.onWall(side, a, 1, y, "tuff_brick_slab[type=top]");
                    else if (a % 3 != 0) d.onWall(side, a, 1, y, row == 0 && r.nextInt(3) == 0 ? "skeleton_skull[rotation=" + new int[]{8, 0, 4, 12}[side] + "]" : "bone_block[axis=" + (side < 2 ? "x" : "z") + "]");
                    else d.onWall(side, a, 1, y, Material.TUFF_BRICKS);
                }
            }
        // four squat piers and the cross arches between them
        int[][] piers = {{11, 12}, {28, 12}, {11, 27}, {28, 27}};
        for (int[] p : piers) {
            d.fill(p[0], 1, p[1], p[0] + 1, 10, p[1] + 1, Material.TUFF_BRICKS);
            d.fill(p[0], 1, p[1], p[0] + 1, 1, p[1] + 1, Material.CHISELED_TUFF_BRICKS);
            d.b(p[0], 5, p[1] - 1, "soul_wall_torch[facing=north]");
            d.b(p[0] + 1, 5, p[1] + 2, "soul_wall_torch[facing=south]");
        }
        d.archX(12, 13, 27, 6, "mud_brick", Material.MUD_BRICKS);
        d.archX(27, 13, 27, 6, "mud_brick", Material.MUD_BRICKS);
        d.archZ(11, 14, 26, 6, "mud_brick", Material.MUD_BRICKS);
        d.archZ(28, 14, 26, 6, "mud_brick", Material.MUD_BRICKS);
        // the drain down the east side, little slab bridges over it
        for (int z = 4; z <= 36; z++) {
            d.b(33, 0, z, Material.WATER);
            d.b(33, -1, z, Material.WATER);
            d.b(32, 0, z, Material.POLISHED_TUFF);
            d.b(34, 0, z, Material.POLISHED_TUFF);
        }
        for (int z : new int[]{9, 20, 31}) {
            d.b(32, 1, z, "tuff_brick_slab[type=bottom]");
            d.b(33, 1, z, "tuff_brick_slab[type=bottom]");
            d.b(34, 1, z, "tuff_brick_slab[type=bottom]");
        }
        // burial slabs in rows west of the drain, each with a candle or a skull
        for (int x = 4; x <= 8; x += 4)
            for (int z = 5; z <= 35; z += 5) {
                d.b(x, 0, z, Material.CHISELED_TUFF);
                d.b(x, 0, z + 1, Material.POLISHED_TUFF);
                if (r.nextInt(3) == 0) d.dot(x, z, "candle[candles=" + (1 + r.nextInt(3)) + ",lit=true]");
            }
        for (int z = 6; z <= 34; z += 7) {
            d.b(16 + r.nextInt(2), 0, z, Material.CHISELED_TUFF);
            d.b(24 - r.nextInt(2), 0, z + 2, Material.CHISELED_TUFF);
        }
        // the south-east: the earth broke in - mud, roots, a mangrove tangle, water dripping
        for (int x = 34; x < L; x++) for (int z = 32; z < L; z++) {
            double dd = Math.hypot(x - L, z - L);
            if (dd < 7) {
                int h = (int) Math.round(Math.max(0, 4 - dd * 0.6 + r.nextDouble()));
                for (int y = 1; y <= h; y++) d.b(x, y, z, y == h ? Material.MUDDY_MANGROVE_ROOTS : Material.MUD);
                if (dd < 5) for (int y = 10; y > 7; y--) if (d.empty(x, y, z) && r.nextInt(3) == 0) d.b(x, y, z, Material.HANGING_ROOTS);
            }
        }
        // soul lanterns under the vault, the drain glowing
        for (int[] l : new int[][]{{20, 20}, {20, 7}, {20, 33}, {6, 20}}) {
            d.b(l[0], 10, l[1], Material.TUFF_BRICKS);
            d.b(l[0], 9, l[1], Material.IRON_CHAIN);
            d.b(l[0], 8, l[1], "soul_lantern[hanging=true]");
        }
        for (int z = 6; z <= 34; z += 7) d.glow(33, 1, z, 9);
        d.way(M - 2, 1, M + 2, L - 1);
        pl.ambience.add(new int[]{33, 2, 20});
        pl.ambience.add(new int[]{36, 6, 36});
    }

    /**
     * The flooded nave: the sea got in. Shallow water lies over half the floor with stone sarcophagi breaking the
     * surface; a raised causeway zig-zags through it; one colonnade still stands, its twin lies broken in the water;
     * kelp and sea pickles glow, and soul lanterns hang on long chains.
     */
    static void floodedNave(TowerRooms d, Plan pl, Random r, long seed) {
        cryptFrame(d, seed);
        // the water: everywhere except the causeway and the platforms
        for (int x = 2; x < L - 1; x++)
            for (int z = 4; z < L - 4; z++) {
                double n = TowerBuild.noise(seed + 5, x / 7.0, z / 7.0);
                if (n < 0.62) {
                    d.b(x, 0, z, Material.WATER);
                    d.b(x, -1, z, n < 0.3 ? Material.MUD : Material.PRISMARINE);
                }
            }
        // the causeway: from the entrance, zig-zag to the north door, three wide, mud brick with slab edges
        int[][] legs = {{M, L - 1, M, 31}, {M, 31, 11, 31}, {11, 31, 11, 21}, {11, 21, 29, 21}, {29, 21, 29, 11}, {29, 11, M, 11}, {M, 11, M, 1}};
        for (int[] g : legs) {
            for (int x = Math.min(g[0], g[2]) - 1; x <= Math.max(g[0], g[2]) + 1; x++)
                for (int z = Math.min(g[1], g[3]) - 1; z <= Math.max(g[1], g[3]) + 1; z++) {
                    d.b(x, 0, z, r.nextInt(7) == 0 ? Material.CRACKED_STONE_BRICKS : Material.MUD_BRICKS);
                    d.b(x, -1, z, Material.MUD_BRICKS);
                }
            d.way(Math.min(g[0], g[2]) - 1, Math.min(g[1], g[3]) - 1, Math.max(g[0], g[2]) + 1, Math.max(g[1], g[3]) + 1);
        }
        // the standing colonnade (west) and the fallen one (east, lying in the water)
        for (int z = 7; z <= 33; z += 6) {
            for (int y = 1; y < H; y++) d.b(5, y, z, y == 1 || y == H - 1 ? Material.CHISELED_TUFF_BRICKS : y % 4 == 0 ? Material.DARK_PRISMARINE : Material.PRISMARINE_BRICKS);
            d.b(5, 0, z, Material.TUFF_BRICKS);
            d.b(6, 6, z, "soul_wall_torch[facing=east]");
        }
        for (int i = 0; i < 4; i++) {
            int z = 8 + i * 8, len = 3 + r.nextInt(3);
            d.b(35, 0, z, Material.TUFF_BRICKS);
            d.b(35, 1, z, Material.PRISMARINE_BRICKS);
            for (int k = 1; k <= len; k++) d.b(35 - k, 0, z + (k > 2 ? 1 : 0), k % 2 == 0 ? Material.PRISMARINE_BRICKS : Material.DARK_PRISMARINE);
        }
        // sarcophagi breaking the surface
        for (int[] s : new int[][]{{16, 26}, {24, 26}, {16, 15}, {33, 30}, {8, 9}}) {
            if (pl.kept(s[0], s[1])) continue;
            for (int k = 0; k < 3; k++) {
                d.b(s[0], 0, s[1] + k, Material.POLISHED_TUFF);
                d.b(s[0], 1, s[1] + k, k == 1 ? Material.CHISELED_TUFF : Material.TUFF_BRICK_SLAB);
            }
        }
        // life in the water: kelp, seagrass, glowing pickles
        for (int x = 2; x < L - 1; x++)
            for (int z = 4; z < L - 4; z++) {
                if (pl.get(x, 0, z) == null || pl.get(x, 0, z).getMaterial() != Material.WATER) continue;
                int k = r.nextInt(14);
                if (k == 0) d.b(x, 0, z, "sea_pickle[pickles=" + (1 + r.nextInt(4)) + ",waterlogged=true]");
                else if (k == 1) d.b(x, 0, z, Material.SEAGRASS);
                else if (k == 2) d.b(x, 0, z, "kelp[age=10]");
            }
        // the north end: a choir of tuff with the door, soul lanterns on long chains over the water
        for (int x = 12; x <= 28; x++) for (int z = 1; z <= 3; z++) d.b(x, 0, z, Material.POLISHED_TUFF);
        for (int x : new int[]{13, 27}) {
            for (int y = 1; y <= 7; y++) d.b(x, y, 2, y == 7 ? Material.CHISELED_TUFF_BRICKS : Material.TUFF_BRICK_WALL);
            d.b(x, 8, 2, "soul_campfire[lit=true]");
        }
        for (int[] l : new int[][]{{15, 6, 18}, {26, 5, 26}, {22, 8, 7}, {9, 6, 27}, {31, 7, 15}}) d.hang(l[0], l[1], l[2], true);
        for (int z = 6; z < L; z += 8) for (int x = 1; x < L; x++) d.b(x, H - 1, z, Material.TUFF_BRICKS);
        d.creepers(12, "glow_lichen");
        pl.ambience.add(new int[]{20, 2, 20});
    }

    /**
     * The family tomb: a sunken burial chamber in the middle reached by four stairs, the great sarcophagus of the house
     * lying in it among candles; around it a walk with statues of the dead, and behind an inner wall of arches the burial
     * alcoves with coffins and urns.
     */
    static void familyTomb(TowerRooms d, Plan pl, Random r, long seed) {
        cryptFrame(d, seed);
        // the sunken chamber: two down, stairs in the middle of each side
        for (int x = 13; x <= 27; x++) for (int z = 13; z <= 27; z++) {
            d.b(x, 0, z, Material.AIR);
            d.b(x, -1, z, Material.AIR);
            d.b(x, -2, z, (x + z) % 2 == 0 ? Material.POLISHED_TUFF : Material.TUFF_BRICKS);
            d.b(x, -3, z, Material.TUFF);
        }
        for (int k = -1; k <= 1; k++) {
            // (a stair faces the way up: these lead up out of the chamber)
            d.stairs(M + k, 0, 13, "tuff_brick", "north", false);
            d.stairs(M + k, -1, 14, "tuff_brick", "north", false);
            d.stairs(M + k, 0, 27, "tuff_brick", "south", false);
            d.stairs(M + k, -1, 26, "tuff_brick", "south", false);
            d.stairs(13, 0, M + k, "tuff_brick", "west", false);
            d.stairs(14, -1, M + k, "tuff_brick", "west", false);
            d.stairs(27, 0, M + k, "tuff_brick", "east", false);
            d.stairs(26, -1, M + k, "tuff_brick", "east", false);
        }
        // the rim: a low balustrade with gaps at the stairs
        for (int i = 12; i <= 28; i++)
            for (int[] e : new int[][]{{i, 12}, {i, 28}, {12, i}, {28, i}}) {
                boolean gap = Math.abs(e[0] - M) <= 1 || Math.abs(e[1] - M) <= 1;
                d.b(e[0], 0, e[1], Material.CHISELED_TUFF_BRICKS);
                if (!gap) d.b(e[0], 1, e[1], i % 4 == 0 ? Material.CHISELED_TUFF_BRICKS : Material.TUFF_BRICK_WALL);
                if (!gap && i % 4 == 0) d.b(e[0], 2, e[1], "soul_lantern[hanging=false]");
            }
        // the great sarcophagus, the effigy, the candles round it
        for (int x = 18; x <= 22; x++) for (int z = 18; z <= 22; z++) {
            boolean body = x >= 19 && x <= 21 && z >= 18 && z <= 22;
            if (body) {
                d.b(x, -1, z, Material.POLISHED_TUFF);
                d.b(x, 0, z, x == 20 ? Material.CHISELED_TUFF : Material.POLISHED_TUFF);
            }
        }
        d.b(20, 1, 18, "skeleton_skull[rotation=8]");
        d.b(20, 1, 21, "tuff_brick_slab[type=bottom]");
        d.b(20, 1, 20, "tuff_brick_slab[type=bottom]");
        for (int i = 0; i < 10; i++) {
            double a = Math.PI * 2 * i / 10;
            int x = (int) Math.round(20 + Math.cos(a) * 4.5), z = (int) Math.round(20 + Math.sin(a) * 4.5);
            if (d.empty(x, -1, z) && Math.abs(x - M) > 1 && Math.abs(z - M) > 1) d.b(x, -1, z, "candle[candles=" + (2 + r.nextInt(3)) + ",lit=true]");
        }
        // the walk: statues of the dead on the corners
        for (int[] s : new int[][]{{9, 9}, {31, 9}, {9, 31}, {31, 31}}) {
            d.b(s[0], 1, s[1], Material.CHISELED_TUFF_BRICKS);
            d.b(s[0], 2, s[1], Material.POLISHED_TUFF);
            d.b(s[0], 3, s[1], Material.TUFF_BRICK_WALL);
            d.b(s[0], 4, s[1], "skeleton_skull[rotation=" + r.nextInt(16) + "]");
        }
        // the inner wall of arches and the alcoves behind it, west and east
        for (int side : new int[]{0, 1}) {
            int wx = side == 0 ? 6 : 34;
            for (int z = 4; z <= 36; z++) for (int y = 1; y <= 8; y++) d.b(wx, y, z, y == 8 ? Material.TUFF_BRICKS : Material.MUD_BRICKS);
            for (int z = 6; z <= 33; z += 7) {
                d.air(wx, 1, z, wx, 4, z + 2);
                d.stairs(wx, 4, z, "mud_brick", "south", true);
                d.stairs(wx, 4, z + 2, "mud_brick", "north", true);
                // the alcove: a coffin, an urn, a candle
                int cx = side == 0 ? 3 : 37;
                d.b(cx, 1, z, "spruce_trapdoor[facing=north,half=bottom,open=false]");
                d.b(cx, 1, z + 1, "spruce_trapdoor[facing=north,half=bottom,open=false]");
                d.b(cx + (side == 0 ? -1 : 1), 1, z + 2, Material.DECORATED_POT);
                d.b(cx, 1, z + 2, "candle[candles=1,lit=true]");
                d.b(side == 0 ? 5 : 35, 3, z + 1, "soul_wall_torch[facing=" + (side == 0 ? "west" : "east") + "]");
            }
        }
        for (int[] l : new int[][]{{20, 20, 9}, {14, 6, 7}, {26, 6, 33}}) d.hang(l[0], l[2], l[1], true);
        d.glow(20, 3, 20, 10);
        for (int z = 10; z < L; z += 10) for (int x = 7; x <= 33; x++) d.b(x, H - 1, z, Material.TUFF_BRICKS);
        d.way(M - 1, 1, M + 1, 12);
        d.way(M - 1, 28, M + 1, L - 1);
        d.creepers(10, "glow_lichen");
        pl.ambience.add(new int[]{20, 1, 20});
    }

    /**
     * Morra's sanctum: a round island of pale prismarine in a moat of black water, three bridges across, six pillars
     * banded with sea lanterns round the island, the drowned priestess's altar with a conduit at the north, and a ring
     * walk behind arches along the outer wall.
     */
    static void morraSanctum(TowerRooms d, Plan pl, Random r, long seed) {
        cryptFrame(d, seed);
        double cx = 20, cz = 21;
        for (int x = 1; x < L; x++)
            for (int z = 1; z < L; z++) {
                double dd = Math.hypot(x - cx, z - cz);
                if (dd > 13.5 && dd < 18.5) {
                    d.b(x, 0, z, Material.WATER);
                    d.b(x, -1, z, Material.WATER);
                    d.b(x, -2, z, Material.DARK_PRISMARINE);
                } else if (dd <= 13.5) {
                    double a = Math.atan2(z - cz, x - cx);
                    boolean spoke = Math.abs(Math.sin(a * 3)) < 0.12 && dd > 4;
                    d.b(x, 0, z, dd < 2.5 ? Material.SEA_LANTERN : Math.abs(dd - 6) < 0.6 || Math.abs(dd - 12.8) < 0.7 ? Material.DARK_PRISMARINE : spoke ? Material.PRISMARINE : Material.PRISMARINE_BRICKS);
                }
            }
        // three bridges: south (entrance), north (the door), east
        for (int z = 1; z < L; z++) for (int x = M - 1; x <= M + 1; x++) if (pl.get(x, 0, z) != null && pl.get(x, 0, z).getMaterial() == Material.WATER) {
            d.b(x, 0, z, Material.TUFF_BRICKS);
            d.b(x, -1, z, Material.TUFF_BRICKS);
        }
        for (int x = 30; x < L; x++) for (int z = 20; z <= 22; z++) {
            d.b(x, 0, z, Material.TUFF_BRICKS);
            d.b(x, -1, z, Material.TUFF_BRICKS);
        }
        for (int z = 3; z < L - 1; z++) for (int x : new int[]{M - 2, M + 2}) if (Math.hypot(x - cx, z - cz) > 13.6 && Math.hypot(x - cx, z - cz) < 18.4) d.b(x, 1, z, Material.PRISMARINE_WALL);
        // the six banded pillars round the island
        for (int i = 0; i < 6; i++) {
            double a = Math.PI * 2 * i / 6 + Math.PI / 6;
            int px = (int) Math.round(cx + Math.cos(a) * 10), pz = (int) Math.round(cz + Math.sin(a) * 10);
            for (int y = 1; y < H; y++) d.b(px, y, pz, y % 4 == 2 ? Material.SEA_LANTERN : y == 1 ? Material.CHISELED_TUFF_BRICKS : Material.DARK_PRISMARINE);
            for (int[] dd : new int[][]{{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) d.b(px + dd[0], 1, pz + dd[1], "dark_prismarine_stairs[facing=" + (dd[0] == 1 ? "west" : dd[0] == -1 ? "east" : dd[1] == 1 ? "north" : "south") + ",half=bottom]");
        }
        // the altar at the north: steps up to y2, a pedestal with a conduit, kelp-green banners
        for (int x = 15; x <= 25; x++) for (int z = 3; z <= 9; z++) {
            d.b(x, 0, z, Material.PRISMARINE_BRICKS);
            d.b(x, -1, z, Material.DARK_PRISMARINE);
            d.b(x, 1, z, Material.PRISMARINE_BRICKS);
            if (z <= 7) d.b(x, 2, z, Material.DARK_PRISMARINE);
        }
        for (int x = 15; x <= 25; x++) {
            d.stairs(x, 1, 9, "prismarine_brick", "north", false);
            d.stairs(x, 2, 8, "dark_prismarine", "north", false);
        }
        for (int x : new int[]{16, 24}) {
            d.b(x, 3, 4, Material.CHISELED_TUFF_BRICKS);
            d.b(x, 4, 4, Material.PRISMARINE_WALL);
            d.b(x, 5, 4, Material.CONDUIT);
        }
        for (int x : new int[]{17, 18, 22, 23}) d.b(x, 7, 1, "cyan_wall_banner[facing=south]");
        // the outer walk behind arches
        for (int i = 0; i < 16; i++) {
            double a = Math.PI * 2 * i / 16;
            int x = (int) Math.round(cx + Math.cos(a) * 19.4), z = (int) Math.round(cz + Math.sin(a) * 19.4);
            if (x < 2 || z < 2 || x > L - 2 || z > L - 2 || Math.abs(x - M) <= 3 && (z < 6 || z > L - 6)) continue;
            for (int y = 1; y <= 9; y++) d.b(x, y, z, y == 9 ? Material.TUFF_BRICKS : Material.PRISMARINE_BRICKS);
            d.b(x, 5, z, Material.SEA_LANTERN);
        }
        for (int[] l : new int[][]{{20, 21}, {12, 15}, {28, 27}}) d.chandelier(l[0], 11, l[1], "prismarine_brick", false, true);
        d.way(M - 1, 1, M + 1, L - 1);
        d.creepers(14, "glow_lichen");
        pl.ambience.add(new int[]{20, 2, 21});
        pl.ambience.add(new int[]{8, 1, 8});
    }

    // ==================================================================================================
    // PHASE 3 - THE INFERNAL FORGE: blackstone and basalt, iron and gold, chains, the glow of lava
    // ==================================================================================================

    private static void forgeFrame(TowerRooms d, long seed) {
        d.envelope(Theme.FORGE, seed, Material.POLISHED_BLACKSTONE_BRICKS, new Material[]{Material.BLACKSTONE, Material.BASALT, Material.CRACKED_POLISHED_BLACKSTONE_BRICKS, Material.GILDED_BLACKSTONE},
                Material.POLISHED_BLACKSTONE_BRICKS, new Material[]{Material.BLACKSTONE, Material.NETHER_BRICKS, Material.CRACKED_POLISHED_BLACKSTONE_BRICKS}, Material.POLISHED_BASALT, Material.CHISELED_POLISHED_BLACKSTONE, Material.BASALT);
    }

    /**
     * The smeltery: a bank of blast furnaces under smoke hoods along the west wall with a lava gutter in front of it, the
     * great crucible on its basalt plinth hung on chains in the north, ingots stacked on pallets in the east, coal heaps,
     * grates over glowing pits.
     */
    static void smeltery(TowerRooms d, Plan pl, Random r, long seed) {
        forgeFrame(d, seed);
        // the furnace bank and its hoods
        for (int z = 3; z <= 37; z++) {
            boolean furnace = z % 5 != 0;
            for (int x = 1; x <= 3; x++) for (int y = 1; y <= 3; y++) {
                if (furnace && x == 3 && y <= 2) d.b(x, y, z, "blast_furnace[facing=east,lit=true]");
                else d.b(x, y, z, Material.POLISHED_BLACKSTONE_BRICKS);
            }
            d.stairs(4, 4, z, "polished_blackstone_brick", "west", true);
            for (int y = 4; y < H; y++) for (int x = 1; x <= 3; x++) d.b(x, y, z, y > 5 && x == 2 && z % 5 == 2 ? Material.AIR : Material.POLISHED_BLACKSTONE_BRICKS);
            if (!furnace) for (int y = 1; y < H; y++) d.b(4, y, z, Material.POLISHED_BASALT);
        }
        // the lava gutter in front of the furnaces, a rail on its open side
        for (int z = 3; z <= 37; z++) {
            d.b(5, 0, z, Material.LAVA);
            d.b(5, -1, z, Material.BLACKSTONE);
            if (z % 5 != 0) d.b(6, 1, z, z % 4 == 0 ? Material.POLISHED_BLACKSTONE_BRICKS : Material.POLISHED_BLACKSTONE_WALL);
        }
        for (int z = 5; z <= 35; z += 10) d.glow(6, 3, z, 13);
        // the crucible: a basalt plinth, a ring of lava cauldrons, four chains to the roof, a hood over it
        for (int x = 15; x <= 25; x++) for (int z = 6; z <= 12; z++) d.b(x, 0, z, Material.POLISHED_BASALT);
        for (int x = 17; x <= 23; x++) for (int z = 7; z <= 11; z++) d.b(x, 1, z, Material.POLISHED_BLACKSTONE);
        for (int x = 18; x <= 22; x++) d.stairs(x, 1, 12, "polished_blackstone", "north", false);
        for (int x = 18; x <= 22; x++) for (int z = 8; z <= 10; z++) d.b(x, 2, z, (x == 18 || x == 22 || z == 8 || z == 10) ? Material.IRON_BLOCK : Material.MAGMA_BLOCK);
        d.b(19, 3, 9, Material.LAVA_CAULDRON);
        d.b(20, 3, 9, Material.LAVA_CAULDRON);
        d.b(21, 3, 9, Material.LAVA_CAULDRON);
        for (int[] c : new int[][]{{18, 8}, {22, 8}, {18, 10}, {22, 10}}) for (int y = 3; y < H - 3; y++) d.b(c[0], y, c[1], Material.IRON_CHAIN);
        for (int x = 17; x <= 23; x++) for (int z = 7; z <= 11; z++) d.b(x, H - 3, z, (x == 17 || x == 23 || z == 7 || z == 11) ? "polished_blackstone_brick_stairs[facing=" + (z == 7 ? "south" : z == 11 ? "north" : x == 17 ? "east" : "west") + ",half=top]" : "polished_blackstone_bricks");
        d.fill(19, H - 2, 8, 21, H - 1, 10, Material.POLISHED_BLACKSTONE_BRICKS);
        d.glow(20, 5, 9, 15);
        pl.ambience.add(new int[]{20, 4, 9});
        // the ingot store in the east: pallets with gold and iron, a crane hook
        for (int[] s : new int[][]{{31, 14}, {35, 14}, {31, 22}, {35, 22}}) {
            for (int x = s[0]; x <= s[0] + 2; x++) for (int z = s[1]; z <= s[1] + 2; z++) d.b(x, 1, z, "spruce_slab[type=bottom]");
            d.b(s[0], 1, s[1], r.nextBoolean() ? Material.GOLD_BLOCK : Material.IRON_BLOCK);
            d.b(s[0] + 1, 1, s[1], Material.RAW_IRON_BLOCK);
            d.b(s[0], 1, s[1] + 1, Material.RAW_GOLD_BLOCK);
            if (r.nextBoolean()) d.b(s[0], 2, s[1], Material.GOLD_BLOCK);
        }
        for (int y = 6; y < H; y++) d.b(33, y, 18, Material.IRON_CHAIN);
        d.b(33, 5, 18, Material.HEAVY_CORE);
        // coal heaps along the south wall
        for (int x = 26; x <= 37; x++) {
            int h = (int) Math.round(Math.max(0, 2.6 - Math.abs(x - 31.5) * 0.4 + r.nextDouble() * 0.6));
            for (int y = 1; y <= h; y++) d.b(x, y, L - 1, Material.COAL_BLOCK);
            if (h > 0) d.b(x, 1, L - 2, h > 1 ? Material.COAL_BLOCK : Material.BLACKSTONE_SLAB);
        }
        // grates over glowing pits in the floor
        for (int[] g : new int[][]{{12, 20}, {12, 30}, {26, 30}}) {
            for (int x = g[0] - 1; x <= g[0] + 1; x++) for (int z = g[1] - 1; z <= g[1] + 1; z++) {
                d.b(x, -1, z, Material.MAGMA_BLOCK);
                d.b(x, 0, z, "iron_trapdoor[facing=north,half=top,open=false]");
            }
            pl.ambience.add(new int[]{g[0], 1, g[1]});
        }
        for (int[] l : new int[][]{{12, 9, 26}, {28, 10, 30}, {30, 9, 8}}) d.hang(l[0], l[1], l[2], false);
        for (int x = 6; x < L; x += 8) for (int z = 1; z < L; z++) d.b(x, H - 1, z, "polished_basalt[axis=z]");
        d.way(M - 2, 13, M + 2, L - 1);
        d.way(13, 1, 27, 5);
    }

    /**
     * The anvil hall: a long workshop. Four smithing bays along the west side behind low walls, each its own forge, anvil
     * and tools; a quenching trough of water down the east side; coal and iron stores; an overhead crane beam with its
     * hook, and chains with lanterns over the benches.
     */
    static void anvilHall(TowerRooms d, Plan pl, Random r, long seed) {
        forgeFrame(d, seed);
        // the bays: low walls between them, each a hearth, an anvil, a grindstone or a smithing table, a tool rack
        for (int i = 0; i < 4; i++) {
            int z0 = 3 + i * 9;
            for (int x = 1; x <= 12; x++) {
                d.b(x, 1, z0, Material.POLISHED_BLACKSTONE_BRICKS);
                d.b(x, 2, z0, x == 12 ? Material.POLISHED_BLACKSTONE_BRICKS : Material.POLISHED_BLACKSTONE_BRICK_WALL);
            }
            // the hearth against the outer wall: a campfire under a brick hood
            d.b(1, 1, z0 + 4, Material.BRICKS);
            d.b(2, 1, z0 + 4, "campfire[lit=true]");
            d.b(2, 2, z0 + 4, Material.BRICKS);
            d.b(2, 3, z0 + 4, "brick_stairs[facing=west,half=bottom]");
            for (int y = 2; y < H; y++) d.b(1, y, z0 + 4, Material.BRICKS);
            d.b(2, 1, z0 + 3, Material.BRICKS);
            d.b(2, 1, z0 + 5, Material.BRICKS);
            d.b(6, 1, z0 + 4, "anvil[facing=" + (i % 2 == 0 ? "north" : "east") + "]");
            d.b(4, 1, z0 + 2, i % 2 == 0 ? "grindstone[face=floor,facing=north]" : "smithing_table");
            d.b(1, 4, z0 + 2, "lightning_rod[facing=east]");
            d.b(1, 4, z0 + 6, "lightning_rod[facing=east]");
            d.b(5, 1, z0 + 6, "barrel[facing=up]");
            d.b(7, 1, z0 + 6, i == 2 ? Material.LAVA_CAULDRON : Material.WATER_CAULDRON);
            d.hang(6, 6, z0 + 4, false);
            pl.ambience.add(new int[]{2, 2, z0 + 4});
        }
        // the quenching trough down the east side
        for (int z = 6; z <= 34; z++) {
            for (int x = 29; x <= 31; x++) {
                boolean rim = x == 29 || x == 31 || z == 6 || z == 34;
                d.b(x, 1, z, rim ? Material.POLISHED_BLACKSTONE_BRICK_SLAB : Material.WATER);
                if (!rim) d.b(x, 0, z, Material.WATER);
            }
        }
        // stores along the east wall: coal, raw iron, barrels
        for (int z = 4; z <= 36; z += 4) {
            d.b(L - 1, 1, z, r.nextBoolean() ? Material.COAL_BLOCK : Material.RAW_IRON_BLOCK);
            d.b(L - 2, 1, z, "barrel[facing=up]");
            if (r.nextBoolean()) d.b(L - 1, 2, z, Material.COAL_BLOCK);
        }
        // the crane: a basalt beam across the hall, a trolley and a hook on a chain
        for (int x = 1; x < L; x++) d.b(x, 11, 20, "polished_basalt[axis=x]");
        d.b(24, 10, 20, Material.IRON_BLOCK);
        for (int y = 5; y < 10; y++) d.b(24, y, 20, Material.IRON_CHAIN);
        d.b(24, 4, 20, Material.HEAVY_CORE);
        // the central bench row under lanterns
        for (int z : new int[]{10, 28}) {
            for (int x = 22; x <= 25; x++) d.b(x, 1, z, x == 22 || x == 25 ? "polished_blackstone_brick_wall" : "smooth_stone_slab[type=top]");
            d.b(23, 2, z, Material.SMITHING_TABLE);
            d.hang(23, 7, z, false);
        }
        for (int z = 4; z < L; z += 9) for (int x = 1; x < L; x++) d.b(x, H - 1, z, "polished_basalt[axis=x]");
        d.way(M - 2, 1, M + 2, L - 1);
        d.glow(20, 8, 15, 12);
        d.glow(20, 8, 27, 12);
    }

    /**
     * The magma works: the floor of the middle has sunk into a glowing pit; two causeways cross it in an X of a plus,
     * basalt columns rise from the pit to the roof, stairs lead down at its corners and chains hang with buckets.
     */
    static void magmaWorks(TowerRooms d, Plan pl, Random r, long seed) {
        forgeFrame(d, seed);
        int x0 = 6, x1 = 34, z0 = 8, z1 = 31;
        for (int x = x0; x <= x1; x++)
            for (int z = z0; z <= z1; z++) {
                boolean causeway = Math.abs(x - M) <= 1 || Math.abs(z - 19) <= 1;
                if (causeway) continue;
                d.b(x, 0, z, Material.AIR);
                d.b(x, -1, z, Material.AIR);
                d.b(x, -2, z, r.nextInt(4) == 0 ? Material.MAGMA_BLOCK : r.nextBoolean() ? Material.BLACKSTONE : Material.BASALT);
                d.b(x, -3, z, Material.BLACKSTONE);
            }
        // the causeways' edges: a kerb and posts
        for (int z = z0; z <= z1; z++) for (int x : new int[]{M - 2, M + 2}) if (Math.abs(z - 19) > 2 && z % 3 == 0) d.b(x, 0, z, Material.POLISHED_BLACKSTONE_BRICKS);
        for (int z = z0; z <= z1; z++) for (int x : new int[]{M - 1, M, M + 1}) d.b(x, 0, z, x == M ? Material.POLISHED_BLACKSTONE_BRICKS : Material.POLISHED_BASALT);
        for (int x = x0; x <= x1; x++) for (int z : new int[]{18, 19, 20}) d.b(x, 0, z, z == 19 ? Material.POLISHED_BLACKSTONE_BRICKS : Material.POLISHED_BASALT);
        // stairs down into the pit in its four corners (whoever falls can climb out)
        for (int[] c : new int[][]{{x0, z0, 1, 1}, {x1, z0, -1, 1}, {x0, z1, 1, -1}, {x1, z1, -1, -1}}) {
            String face = c[3] == 1 ? "north" : "south";
            d.stairs(c[0], 0, c[1], "polished_blackstone_brick", face, false);
            d.stairs(c[0], -1, c[1] + c[3], "polished_blackstone_brick", face, false);
            d.stairs(c[0] + c[2], 0, c[1], "polished_blackstone_brick", face, false);
            d.stairs(c[0] + c[2], -1, c[1] + c[3], "polished_blackstone_brick", face, false);
        }
        // basalt columns from the pit to the roof, rough and uneven
        for (int[] c : new int[][]{{10, 12}, {29, 13}, {12, 27}, {28, 26}, {15, 15}, {25, 24}}) {
            for (int y = -2; y < H; y++) {
                d.b(c[0], y, c[1], y % 5 == 0 ? Material.POLISHED_BASALT : Material.BASALT);
                if (y < 3 || r.nextInt(3) == 0) d.b(c[0] + 1, y, c[1], Material.BASALT);
                if (y < 1) d.b(c[0], y, c[1] + 1, Material.BASALT);
            }
            d.glow(c[0], -1, c[1] + 2, 12);
        }
        // chains with buckets of molten metal over the pit
        for (int[] c : new int[][]{{9, 23}, {31, 10}, {24, 29}}) {
            for (int y = 5; y < H; y++) d.b(c[0], y, c[1], Material.IRON_CHAIN);
            d.b(c[0], 4, c[1], Material.LAVA_CAULDRON);
            pl.ambience.add(new int[]{c[0], 3, c[1]});
        }
        // the edges of the room: the stair-down at the entrance side, workbenches, a tool wall
        for (int x = 2; x <= 5; x++) for (int z = 10; z <= 30; z += 5) d.dot(x, z, x == 2 ? "barrel[facing=up]" : "anvil[facing=north]");
        for (int z = 10; z <= 30; z += 6) d.b(L - 1, 4, z, "lightning_rod[facing=west]");
        for (int x = 4; x < L - 3; x += 7) d.hang(x, 9, 4, false);
        for (int x = 1; x < L; x += 5) for (int z = 1; z < L; z++) d.b(x, H - 1, z, "polished_basalt[axis=z]");
        d.way(M - 1, 1, M + 1, L - 1);
        pl.ambience.add(new int[]{20, -1, 12});
        pl.ambience.add(new int[]{8, -1, 25});
    }

    /**
     * Ignar's foundry: an octagon. The corners of the square are filled with raised forges whose lava falls glow behind
     * bars; the north is the great hearth around the door, two eyes of lava and a dais for the smith; four chains hang
     * cauldrons over the floor, gold lines radiate from the middle.
     */
    static void ignarFoundry(TowerRooms d, Plan pl, Random r, long seed) {
        forgeFrame(d, seed);
        // the octagon: the corners raised as forge banks
        for (int x = 1; x < L; x++)
            for (int z = 1; z < L; z++) {
                int cut = Math.min(Math.min(x, z), Math.min(L - x, L - z));
                int dc = Math.min(x + z, Math.min((L - x) + z, Math.min(x + (L - z), (L - x) + (L - z))));
                if (dc < 12) for (int y = 1; y <= 3; y++) d.b(x, y, z, y == 3 ? Material.POLISHED_BLACKSTONE_BRICKS : Material.BLACKSTONE);
                if (dc == 12) d.b(x, 1, z, Material.POLISHED_BLACKSTONE_BRICK_WALL);
            }
        // lava falls behind bars in the four corner faces
        for (int[] c : new int[][]{{4, 4}, {L - 4, 4}, {4, L - 4}, {L - 4, L - 4}}) {
            for (int y = 4; y <= 10; y++) d.b(c[0], y, c[1], Material.LAVA);
            for (int y = 4; y <= 10; y++) for (int[] dd : new int[][]{{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
                int x = c[0] + dd[0], z = c[1] + dd[1];
                if (x > 0 && z > 0 && x < L && z < L) d.b(x, y, z, Math.abs(x - M) + Math.abs(z - M) < Math.abs(c[0] - M) + Math.abs(c[1] - M) ? Material.IRON_BARS : Material.BLACKSTONE);
            }
            d.b(c[0], 11, c[1], Material.BLACKSTONE);
            pl.ambience.add(new int[]{c[0], 6, c[1]});
        }
        // the great hearth: the north wall dressed, two eyes of lava flanking the door, the dais
        for (int x = 8; x <= 32; x++) for (int y = 1; y <= H - 1; y++) d.b(x, y, 1, y == 9 ? Material.GILDED_BLACKSTONE : Material.POLISHED_BLACKSTONE_BRICKS);
        for (int x = M - 3; x <= M + 3; x++) for (int y = 1; y <= 6; y++) d.b(x, y, 1, Math.abs(x - M) <= 1 && y <= 4 ? Material.AIR : Material.GOLD_BLOCK);
        for (int x : new int[]{12, 28}) {
            for (int y = 7; y <= 9; y++) for (int dx = 0; dx <= 1; dx++) {
                d.b(x + dx, y, 0, Material.LAVA);
                d.b(x + dx, y, 1, Material.IRON_BARS);
            }
            pl.ambience.add(new int[]{x, 8, 2});
        }
        for (int x = 15; x <= 25; x++) for (int z = 3; z <= 9; z++) {
            d.b(x, 1, z, Material.POLISHED_BLACKSTONE_BRICKS);
            if (z <= 7) d.b(x, 2, z, z == 7 ? Material.GILDED_BLACKSTONE : Material.POLISHED_BLACKSTONE);
        }
        for (int x = 15; x <= 25; x++) {
            d.stairs(x, 1, 9, "polished_blackstone_brick", "north", false);
            d.stairs(x, 2, 8, "polished_blackstone", "north", false);
        }
        for (int x : new int[]{16, 24}) {
            d.b(x, 3, 4, "anvil[facing=east]");
            d.b(x, 3, 6, Material.LAVA_CAULDRON);
        }
        // the floor: gold lines radiating from the middle
        for (int i = 0; i < 8; i++) {
            double a = Math.PI * i / 4;
            for (double t = 3; t < 13; t += 0.5) d.b((int) Math.round(20 + Math.cos(a) * t), 0, (int) Math.round(22 + Math.sin(a) * t), Material.GILDED_BLACKSTONE);
        }
        d.ring(20, 0, 22, 2.2, 3, Material.GOLD_BLOCK);
        d.b(20, 0, 22, Material.MAGMA_BLOCK);
        // four chains with hanging cauldrons
        for (int[] c : new int[][]{{12, 14}, {28, 14}, {12, 30}, {28, 30}}) {
            for (int y = 7; y < H; y++) d.b(c[0], y, c[1], Material.IRON_CHAIN);
            d.b(c[0], 6, c[1], Material.LAVA_CAULDRON);
            d.glow(c[0], 5, c[1], 14);
        }
        for (int i = 0; i < 8; i++) {
            double a = Math.PI * i / 4 + Math.PI / 8;
            int x = (int) Math.round(20 + Math.cos(a) * 17), z = (int) Math.round(22 + Math.sin(a) * 17);
            if (x > 0 && z > 0 && x < L && z < L && d.empty(x, 4, z)) d.b(x, 4, z, "lantern[hanging=false]");
        }
        for (int x = 4; x < L; x += 9) for (int z = 1; z < L; z++) d.b(x, H - 1, z, "polished_basalt[axis=z]");
        d.way(M - 2, 9, M + 2, L - 1);
    }
}
