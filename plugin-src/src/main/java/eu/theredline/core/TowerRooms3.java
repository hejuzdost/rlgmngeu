package eu.theredline.core;

import eu.theredline.core.TowerBuild.Plan;
import eu.theredline.core.TowerBuild.Theme;
import org.bukkit.Material;

import java.util.Random;

import static eu.theredline.core.TowerRooms.H;
import static eu.theredline.core.TowerRooms.L;
import static eu.theredline.core.TowerRooms.M;

/** The hand-designed rooms of phase 4 (the astral observatory) and phase 5 (the Redline Crown). See {@link TowerRooms}. */
final class TowerRooms3 {
    private TowerRooms3() {}

    // ==================================================================================================
    // PHASE 4 - THE ASTRAL OBSERVATORY: purpur and calcite, obsidian night, amethyst, starlight
    // ==================================================================================================

    private static void astralFrame(TowerRooms d, long seed) {
        d.envelope(Theme.ASTRAL, seed, Material.PURPUR_BLOCK, new Material[]{Material.END_STONE_BRICKS, Material.CALCITE},
                Material.END_STONE_BRICKS, new Material[]{Material.PURPUR_BLOCK, Material.CALCITE}, Material.PURPUR_PILLAR, Material.SMOOTH_QUARTZ, Material.OBSIDIAN);
        // the ceiling is the night sky: obsidian with stars
        Random sr = new Random(seed ^ 0x51A7);
        for (int x = 1; x < L; x++) for (int z = 1; z < L; z++) if (sr.nextInt(23) == 0) d.b(x, H, z, sr.nextInt(4) == 0 ? Material.OCHRE_FROGLIGHT : Material.PEARLESCENT_FROGLIGHT);
    }

    /** A star of the floor map: a light with a cross of purple around it. */
    private static void star(TowerRooms d, int x, int z) {
        d.b(x, 0, z, Material.PEARLESCENT_FROGLIGHT);
        for (int[] dd : new int[][]{{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) d.b(x + dd[0], 0, z + dd[1], Material.PURPLE_GLAZED_TERRACOTTA);
    }

    private static void line(TowerRooms d, int x1, int z1, int x2, int z2, Material m) {
        int n = Math.max(Math.abs(x2 - x1), Math.abs(z2 - z1));
        for (int i = 0; i <= n; i++) d.b(x1 + (x2 - x1) * i / Math.max(1, n), 0, z1 + (z2 - z1) * i / Math.max(1, n), m);
    }

    /**
     * The orrery: the floor is a map of the night - obsidian with stars joined into constellations; in the middle on a
     * stepped dais of calcite the great model of the heavens: a burning sun on a quartz column and planets riding on arms
     * at different heights; galleries of books and a telescope along the sides.
     */
    static void orrery(TowerRooms d, Plan pl, Random r, long seed) {
        astralFrame(d, seed);
        for (int x = 2; x < L - 1; x++) for (int z = 2; z < L - 1; z++) d.b(x, 0, z, r.nextInt(30) == 0 ? Material.CRYING_OBSIDIAN : Material.OBSIDIAN);
        // constellations: lines of calcite between stars
        int[][] stars = {{6, 8}, {11, 6}, {14, 11}, {9, 14}, {30, 7}, {34, 11}, {29, 13}, {33, 30}, {28, 34}, {7, 30}, {12, 34}, {5, 25}};
        int[][] lines = {{0, 1}, {1, 2}, {2, 3}, {3, 0}, {4, 5}, {5, 6}, {7, 8}, {9, 10}, {9, 11}};
        for (int[] ln : lines) line(d, stars[ln[0]][0], stars[ln[0]][1], stars[ln[1]][0], stars[ln[1]][1], Material.CALCITE);
        for (int[] s : stars) star(d, s[0], s[1]);
        // the walkway: a band of purpur through the night
        for (int z = 1; z < L; z++) for (int x = M - 1; x <= M + 1; x++) d.b(x, 0, z, x == M ? Material.PURPUR_PILLAR : Material.PURPUR_BLOCK);
        // the orbits drawn on the floor
        d.ring(20, 0, 20, 7.5, 7.9, Material.AMETHYST_BLOCK);
        d.ring(20, 0, 20, 11.5, 11.9, Material.AMETHYST_BLOCK);
        // the dais: two rings of calcite steps
        d.disc(20, 1, 20, 4.4, Material.CALCITE);
        d.disc(20, 2, 20, 2.8, Material.SMOOTH_QUARTZ);
        for (int i = 0; i < 16; i++) {
            double a = Math.PI * 2 * i / 16;
            int x = (int) Math.round(20 + Math.cos(a) * 4.6), z = (int) Math.round(20 + Math.sin(a) * 4.6);
            if (d.empty(x, 1, z)) d.b(x, 1, z, "smooth_quartz_slab[type=bottom]");
        }
        // the column and the sun
        for (int y = 3; y <= 6; y++) d.b(20, y, 20, Material.QUARTZ_PILLAR);
        d.sphere(20, 9, 20, 2.2, Material.SHROOMLIGHT);
        d.sphere(20, 9, 20, 1.3, Material.OCHRE_FROGLIGHT);
        // the planets on their arms (end rods), at different heights and in different directions
        Object[][] planets = {{7.5, 0.4, 8, Material.PRISMARINE, 1.0}, {11.5, 2.3, 10, Material.WAXED_EXPOSED_COPPER, 1.4}, {11.5, 4.4, 7, Material.AMETHYST_BLOCK, 0.9}, {7.5, 3.6, 11, Material.TERRACOTTA, 0.6}};
        for (Object[] pt : planets) {
            double rad = (double) pt[0], a = (double) pt[1];
            int y = (int) pt[2];
            int px = (int) Math.round(20 + Math.cos(a) * rad), pz = (int) Math.round(20 + Math.sin(a) * rad);
            int steps = (int) Math.ceil(rad);
            for (int t = 3; t < steps; t++) {
                int x = (int) Math.round(20 + Math.cos(a) * t), z = (int) Math.round(20 + Math.sin(a) * t);
                if (d.empty(x, y, z)) d.b(x, y, z, "end_rod[facing=" + (Math.abs(Math.cos(a)) > Math.abs(Math.sin(a)) ? (Math.cos(a) > 0 ? "east" : "west") : (Math.sin(a) > 0 ? "south" : "north")) + "]");
            }
            d.sphere(px, y, pz, (double) pt[4], (Material) pt[3]);
        }
        // a ring hung round the whole model
        for (int i = 0; i < 40; i++) {
            double a = Math.PI * 2 * i / 40;
            d.b((int) Math.round(20 + Math.cos(a) * 9.5), 13, (int) Math.round(20 + Math.sin(a) * 9.5), Material.PURPUR_SLAB);
        }
        // the galleries: bookcases and lecterns on both long sides, a telescope in the south-west
        for (int side : new int[]{2, 3}) for (int a = 4; a <= 36; a++) {
            if (a % 6 == 0) {
                for (int y = 1; y <= 6; y++) d.onWall(side, a, 1, y, y == 6 ? Material.SMOOTH_QUARTZ : Material.PURPUR_PILLAR);
                continue;
            }
            for (int y = 1; y <= 4; y++) d.onWall(side, a, 1, y, y == 4 ? Material.PURPUR_SLAB : r.nextInt(5) == 0 ? Material.CHISELED_BOOKSHELF : Material.BOOKSHELF);
            if (a % 6 == 3) d.onWall(side, a, 2, 1, "lectern[facing=" + (side == 2 ? "east" : "west") + "]");
        }
        d.b(6, 1, 34, Material.DARK_OAK_FENCE);
        d.b(5, 1, 35, Material.DARK_OAK_FENCE);
        d.b(7, 1, 35, Material.DARK_OAK_FENCE);
        d.b(6, 2, 35, Material.WAXED_COPPER_BLOCK);
        d.b(6, 3, 34, "lightning_rod[facing=north]");
        d.b(6, 3, 35, "lightning_rod[facing=north]");
        for (int[] l : new int[][]{{8, 20}, {32, 20}, {20, 6}, {20, 34}}) d.glow(l[0], 6, l[1], 11);
        d.way(M - 1, 1, M + 1, 14);
        d.way(M - 1, 26, M + 1, L - 1);
        pl.ambience.add(new int[]{20, 9, 20});
        pl.ambience.add(new int[]{10, 3, 10});
    }

    /**
     * The library: tall stacks of books in rows with reading aisles between them, a gallery with a railing along both
     * side walls reached by stairs, reading tables with candles, globes of light hanging over the middle aisle, and a
     * round window of coloured glass over the entrance.
     */
    static void library(TowerRooms d, Plan pl, Random r, long seed) {
        astralFrame(d, seed);
        for (int x = 1; x < L; x++) for (int z = 1; z < L; z++) d.b(x, 0, z, (x / 2 + z / 2) % 2 == 0 ? Material.PURPUR_BLOCK : Material.CALCITE);
        for (int z = 1; z < L; z++) for (int x = M - 2; x <= M + 2; x++) d.b(x, 0, z, Math.abs(x - M) == 2 ? Material.PURPUR_PILLAR : Material.SMOOTH_QUARTZ);
        for (int z = 2; z < L - 1; z++) d.b(M, 1, z, Material.PURPLE_CARPET);
        // the stacks: rows of shelves, five high, with gaps to pass and lecterns at their ends
        int[] rows = {8, 14, 26, 32};
        for (int zRow : rows)
            for (int[] span : new int[][]{{7, 15}, {25, 33}}) {
                int gap = span[0] + 2 + r.nextInt(span[1] - span[0] - 3);
                for (int x = span[0]; x <= span[1]; x++) {
                    if (x == gap) continue;
                    for (int y = 1; y <= 5; y++) d.b(x, y, zRow, y == 5 ? Material.PURPUR_SLAB : r.nextInt(6) == 0 ? Material.CHISELED_BOOKSHELF : Material.BOOKSHELF);
                }
                d.b(span[0] - 1, 1, zRow, "lectern[facing=west]");
                d.b(span[1] + 1, 1, zRow, "lectern[facing=east]");
            }
        // the side galleries: a deck six up along the walls with a railing, stairs from the south
        for (int side : new int[]{0, 1}) {
            int x0 = side == 0 ? 1 : 36, x1 = side == 0 ? 4 : L - 1, rail = side == 0 ? 4 : 36;
            for (int x = x0; x <= x1; x++) for (int z = 2; z <= 32; z++) d.b(x, 6, z, Material.PURPUR_BLOCK);
            for (int z = 2; z <= 32; z++) d.b(rail, 7, z, z % 5 == 0 ? Material.PURPUR_PILLAR : Material.END_STONE_BRICK_WALL);
            for (int z = 2; z <= 32; z += 5) for (int y = 1; y < 6; y++) d.b(rail, y, z, Material.PURPUR_PILLAR);
            for (int i = 0; i < 6; i++) for (int x = x0; x <= x1; x++) {
                d.stairs(x, i + 1, 33 + 5 - i, "purpur", "north", false);
                for (int y = 1; y <= i; y++) d.b(x, y, 33 + 5 - i, Material.PURPUR_BLOCK);
            }
            for (int z = 3; z <= 31; z++) {
                int wx = side == 0 ? 1 : L - 1;
                for (int y = 7; y <= 11; y++) d.b(wx, y, z, z % 5 == 0 ? Material.PURPUR_PILLAR : Material.BOOKSHELF);
            }
        }
        // reading tables with candles on both sides of the middle
        for (int[] t : new int[][]{{11, 20}, {29, 20}}) {
            for (int x = t[0] - 2; x <= t[0] + 2; x++) d.b(x, 1, t[1], "dark_oak_slab[type=top]");
            d.b(t[0] - 1, 2, t[1], "candle[candles=3,lit=true]");
            d.b(t[0] + 1, 2, t[1], "candle[candles=1,lit=true]");
            for (int x = t[0] - 2; x <= t[0] + 2; x += 2) {
                d.stairs(x, 1, t[1] - 1, "dark_oak", "north", false);
                d.stairs(x, 1, t[1] + 1, "dark_oak", "south", false);
            }
        }
        // light globes over the middle aisle, the round window over the entrance
        for (int z : new int[]{8, 16, 24, 32}) {
            for (int y = 10; y < H; y++) d.b(M, y, z, Material.IRON_CHAIN);
            d.b(M, 9, z, Material.PEARLESCENT_FROGLIGHT);
            for (int[] dd : new int[][]{{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) d.b(M + dd[0], 9, z + dd[1], "purple_stained_glass");
        }
        for (int x = 14; x <= 26; x++) for (int y = 8; y <= 14; y++) {
            double dd = Math.hypot(x - 20, (y - 11) * 1.0);
            if (dd < 4.4) d.b(x, y, L, dd < 1.4 ? Material.YELLOW_STAINED_GLASS : dd < 2.8 ? Material.PURPLE_STAINED_GLASS : Material.MAGENTA_STAINED_GLASS);
        }
        d.glow(20, 11, L - 1, 12);
        d.way(M - 2, 1, M + 2, L - 1);
    }

    /**
     * The crystal geode: the room is a split stone. Its walls are layered basalt, calcite and amethyst grown thick and
     * uneven, crystal clusters spring from every surface, mounds of end stone rise from the floor with chorus growing on
     * them, and a still pool reflects the glow at the west.
     */
    static void geode(TowerRooms d, Plan pl, Random r, long seed) {
        astralFrame(d, seed);
        // the geode shell grown inward from the walls and ceiling
        for (int x = 1; x < L; x++)
            for (int z = 1; z < L; z++)
                for (int y = 1; y < H; y++) {
                    int edge = Math.min(Math.min(x, z), Math.min(L - x, L - z));
                    double n = TowerBuild.noise(seed + 13 + y * 7L, x / 4.0, z / 4.0);
                    int thick = 1 + (int) (n * 3) + (y > 10 ? (y - 10) : 0);
                    if (Math.abs(x - M) <= 4 && (z < 6 || z > L - 6) && y <= 7) continue;
                    if (edge <= thick) {
                        int layer = thick - edge;
                        d.b(x, y, z, layer == 0 ? Material.AMETHYST_BLOCK : layer == 1 ? Material.CALCITE : Material.SMOOTH_BASALT);
                    }
                }
        // crystals growing from the walls and floor
        for (int i = 0; i < 180; i++) {
            int x = 2 + r.nextInt(L - 3), z = 2 + r.nextInt(L - 3), y = 1 + r.nextInt(H - 2);
            if (!d.empty(x, y, z)) continue;
            for (int[] dd : new int[][]{{0, -1, 0, 0}, {1, 0, 0, 1}, {-1, 0, 0, 2}, {0, 0, 1, 3}, {0, 0, -1, 4}, {0, 1, 0, 5}}) {
                if (pl.get(x + dd[0], y + dd[1], z + dd[2]) != null && pl.get(x + dd[0], y + dd[1], z + dd[2]).getMaterial() == Material.AMETHYST_BLOCK) {
                    String face = new String[]{"up", "west", "east", "north", "south", "down"}[dd[3]];
                    if (y == 1 && pl.kept(x, z)) break;
                    d.b(x, y, z, (r.nextInt(3) == 0 ? "amethyst_cluster" : r.nextBoolean() ? "large_amethyst_bud" : "medium_amethyst_bud") + "[facing=" + face + "]");
                    break;
                }
            }
        }
        // mounds of end stone with chorus on them
        for (int[] m : new int[][]{{10, 10, 3}, {30, 12, 2}, {12, 29, 2}, {29, 30, 3}}) {
            for (int x = m[0] - 4; x <= m[0] + 4; x++) for (int z = m[1] - 4; z <= m[1] + 4; z++) {
                int h = (int) Math.round(m[2] - Math.hypot(x - m[0], z - m[1]) * 0.75);
                for (int y = 1; y <= h; y++) d.b(x, y, z, y == h ? Material.END_STONE : Material.CALCITE);
            }
            int top = m[2];
            d.b(m[0], top + 1, m[1], Material.CHORUS_PLANT);
            d.b(m[0], top + 2, m[1], Material.CHORUS_PLANT);
            d.b(m[0], top + 3, m[1], Material.CHORUS_FLOWER);
            d.b(m[0] + 1, top + 2, m[1], Material.CHORUS_FLOWER);
        }
        // the still pool at the west, rimmed with crying obsidian, lit from below
        for (int x = 4; x <= 11; x++) for (int z = 17; z <= 23; z++) {
            double dd = Math.hypot((x - 7.5) / 1.3, z - 20);
            if (dd < 3.2) {
                d.b(x, 0, z, Material.WATER);
                d.b(x, -1, z, Material.SEA_LANTERN);
            } else if (dd < 3.9) d.b(x, 0, z, Material.CRYING_OBSIDIAN);
        }
        // light: froglights buried in the shell, a soft glow over the middle
        for (int i = 0; i < 14; i++) {
            int x = 2 + r.nextInt(L - 3), z = 2 + r.nextInt(L - 3), y = 3 + r.nextInt(10);
            if (pl.get(x, y, z) != null && pl.get(x, y, z).getMaterial() == Material.CALCITE) d.b(x, y, z, Material.PEARLESCENT_FROGLIGHT);
        }
        for (int[] g : new int[][]{{20, 8, 20}, {12, 6, 12}, {28, 6, 28}}) d.glow(g[0], g[1], g[2], 12);
        d.way(M - 2, 1, M + 2, L - 1);
        pl.ambience.add(new int[]{20, 4, 20});
        pl.ambience.add(new int[]{8, 2, 20});
    }

    /**
     * Kael's dome: a round chamber under a dome of stepped purpur with glass stars, the floor in rings of calcite and
     * amethyst, the great copper telescope in the north-east aimed at the sky, four crystal pillars floating in pieces,
     * and the astronomer's dais before the door.
     */
    static void kaelDome(TowerRooms d, Plan pl, Random r, long seed) {
        astralFrame(d, seed);
        double cx = 20, cz = 21;
        // the dome: everything outside the circle and above the curve is filled
        for (int x = 1; x < L; x++)
            for (int z = 1; z < L; z++) {
                double dd = Math.hypot(x - cx, z - cz);
                int curve = (int) Math.round(H - 1 - Math.max(0, dd - 9) * 0.55);
                for (int y = curve + 1; y < H; y++) d.b(x, y, z, y == curve + 1 && r.nextInt(14) == 0 ? Material.PEARLESCENT_FROGLIGHT : Material.PURPUR_BLOCK);
                boolean gateway = Math.abs(x - M) <= 3 && (z < 5 || z > L - 5);
                if (dd > 19.2 && !gateway) for (int y = 1; y <= curve; y++) d.b(x, y, z, y == 1 ? Material.PURPUR_PILLAR : Material.END_STONE_BRICKS);
                // the floor in rings
                if (dd <= 19.2) d.b(x, 0, z, dd < 3 ? Material.AMETHYST_BLOCK : (int) dd % 4 == 0 ? Material.AMETHYST_BLOCK : (int) dd % 4 == 2 ? Material.CALCITE : Material.PURPUR_BLOCK);
            }
        // ribs of the dome
        for (int i = 0; i < 8; i++) {
            double a = Math.PI * i / 4;
            for (double t = 9; t <= 19; t += 0.5) {
                int x = (int) Math.round(cx + Math.cos(a) * t), z = (int) Math.round(cz + Math.sin(a) * t);
                int y = (int) Math.round(H - 1 - Math.max(0, t - 9) * 0.55);
                if (x > 0 && z > 0 && x < L && z < L) d.b(x, y, z, Material.QUARTZ_PILLAR);
            }
        }
        // the four crystal pillars, broken into floating pieces
        for (int i = 0; i < 4; i++) {
            double a = Math.PI / 4 + Math.PI / 2 * i;
            int px = (int) Math.round(cx + Math.cos(a) * 12), pz = (int) Math.round(cz + Math.sin(a) * 12);
            for (int y = 1; y <= 12; y++) {
                if (y == 4 || y == 8) continue;
                d.b(px, y, pz, y % 3 == 0 ? Material.PEARLESCENT_FROGLIGHT : Material.AMETHYST_BLOCK);
            }
            d.b(px, 4, pz, "amethyst_cluster[facing=up]");
            d.b(px, 8, pz, "amethyst_cluster[facing=up]");
        }
        // the telescope: a copper tube rising from a base in the north-east, aimed over the room
        int tx = 31, tz = 9;
        d.cylinder(tx, tz, 1.6, 1, 2, Material.WAXED_COPPER_BLOCK);
        for (int i = 0; i < 10; i++) {
            int x = tx - i, y = 3 + i, z = tz + i / 3;
            if (x < 2) break;
            d.b(x, y, z, i % 3 == 0 ? Material.WAXED_EXPOSED_COPPER : Material.WAXED_COPPER_BLOCK);
            d.b(x, y + 1, z, Material.WAXED_COPPER_BLOCK);
            if (i == 9) d.b(x - 1, y + 1, z, Material.TINTED_GLASS);
        }
        // the dais before the door: steps to y2, the astronomer's star map lectern
        for (int x = 15; x <= 25; x++) for (int z = 3; z <= 9; z++) {
            d.b(x, 1, z, Material.CALCITE);
            if (z <= 7) d.b(x, 2, z, Material.SMOOTH_QUARTZ);
        }
        for (int x = 15; x <= 25; x++) {
            d.stairs(x, 1, 9, "purpur", "north", false);
            d.stairs(x, 2, 8, "smooth_quartz", "north", false);
        }
        d.b(17, 3, 4, "lectern[facing=south]");
        d.b(23, 3, 4, Material.ENCHANTING_TABLE);
        for (int x : new int[]{16, 24}) {
            d.b(x, 3, 6, Material.END_ROD);
            d.b(x, 4, 6, Material.END_ROD);
        }
        d.glow(20, 7, 21, 13);
        d.way(M - 2, 9, M + 2, L - 1);
        pl.ambience.add(new int[]{20, 6, 21});
    }

    // ==================================================================================================
    // PHASE 5 - THE REDLINE CROWN: red brick and black stone, gold and quartz, banners, candles, velvet
    // ==================================================================================================

    private static void crownFrame(TowerRooms d, long seed) {
        d.envelope(Theme.CROWN, seed, Material.POLISHED_BLACKSTONE, new Material[]{Material.POLISHED_DEEPSLATE},
                Material.RED_NETHER_BRICKS, new Material[]{Material.NETHER_BRICKS}, Material.POLISHED_BLACKSTONE_BRICKS, Material.GOLD_BLOCK, Material.DEEPSLATE_TILES);
    }

    private static void banner(TowerRooms d, int x, int y, int z, String facing, boolean black) {
        d.b(x, y, z, (black ? "black" : "red") + "_wall_banner[facing=" + facing + "]");
    }

    /**
     * The banquet hall: two long tables laid for a feast, a head table on a step at the north, a great fireplace with a
     * gold mantel in the west wall, the musicians' balcony along the east, three gold chandeliers and red and black
     * banners down the walls.
     */
    static void banquet(TowerRooms d, Plan pl, Random r, long seed) {
        crownFrame(d, seed);
        for (int z = 1; z < L; z++) for (int x = M - 1; x <= M + 1; x++) d.b(x, 0, z, Material.RED_CONCRETE);
        for (int z = 2; z < L - 1; z++) d.b(M, 1, z, Material.RED_CARPET);
        // the long tables
        for (int tx : new int[]{11, 29}) {
            for (int z = 10; z <= 32; z++) {
                d.b(tx, 1, z, "dark_oak_slab[type=top]");
                d.b(tx + 1, 1, z, "dark_oak_slab[type=top]");
                if (z % 2 == 0) {
                    d.stairs(tx - 1, 1, z, "dark_oak", "west", false);
                    d.stairs(tx + 2, 1, z, "dark_oak", "east", false);
                }
                int k = r.nextInt(9);
                if (k == 0) d.b(tx, 2, z, "candle[candles=" + (2 + r.nextInt(3)) + ",lit=true]");
                else if (k == 1) d.b(tx + 1, 2, z, Material.CAKE);
                else if (k == 2) d.b(tx, 2, z, Material.DECORATED_POT);
                else if (k == 3) d.b(tx + 1, 2, z, "red_candle[candles=1,lit=true]");
            }
            d.hang(tx, 8, 15, false);
            d.hang(tx + 1, 8, 27, false);
        }
        // the head table on its step at the north
        for (int x = 13; x <= 27; x++) for (int z = 3; z <= 7; z++) d.b(x, 1, z, Material.POLISHED_BLACKSTONE_BRICKS);
        for (int x = 13; x <= 27; x++) d.stairs(x, 1, 8, "polished_blackstone_brick", "north", false);
        for (int x = 14; x <= 26; x++) {
            if (Math.abs(x - M) <= 1) continue;
            d.b(x, 2, 5, "dark_oak_slab[type=top]");
            d.stairs(x, 2, 4, "dark_oak", "north", false);
            if (x % 3 == 0) d.b(x, 3, 5, "candle[candles=3,lit=true]");
        }
        // the fireplace in the west wall
        for (int z = 16; z <= 24; z++) for (int y = 1; y <= H - 1; y++) for (int x = 1; x <= 3; x++) d.b(x, y, z, y == 6 ? Material.GOLD_BLOCK : Material.POLISHED_BLACKSTONE_BRICKS);
        d.air(2, 1, 18, 3, 4, 22);
        for (int z = 18; z <= 22; z++) {
            d.b(2, 1, z, z == 20 ? "campfire[lit=true]" : "netherrack");
            d.b(3, 4, z, "polished_blackstone_brick_stairs[facing=west,half=top]");
        }
        d.b(2, 2, 20, Material.AIR);
        d.b(2, 2, 19, "fire");
        d.b(2, 2, 21, "fire");
        for (int z : new int[]{17, 23}) d.b(4, 7, z, "lantern[hanging=false]");
        d.b(4, 7, 20, Material.GOLD_BLOCK);
        pl.ambience.add(new int[]{2, 2, 20});
        // the musicians' balcony along the east wall
        for (int x = 35; x < L; x++) for (int z = 10; z <= 30; z++) d.b(x, 5, z, Material.POLISHED_BLACKSTONE_BRICKS);
        for (int z = 10; z <= 30; z++) d.b(35, 6, z, z % 4 == 2 ? Material.GOLD_BLOCK : Material.RED_NETHER_BRICK_WALL);
        for (int z = 10; z <= 30; z += 5) for (int y = 1; y < 5; y++) d.b(35, y, z, Material.QUARTZ_PILLAR);
        d.b(37, 6, 14, Material.NOTE_BLOCK);
        d.b(37, 6, 20, Material.JUKEBOX);
        d.b(37, 6, 26, Material.NOTE_BLOCK);
        d.b(38, 6, 17, "spruce_stairs[facing=east,half=bottom]");
        d.b(38, 6, 23, "spruce_stairs[facing=east,half=bottom]");
        // banners down the walls, chandeliers of gold
        for (int z = 6; z <= 34; z += 4) {
            if (z >= 16 && z <= 24) continue;
            banner(d, 1, 9, z, "east", z % 8 == 2);
        }
        for (int x = 6; x <= 34; x += 4) if (Math.abs(x - M) > 3) banner(d, x, 9, 1, "south", x % 8 == 2);
        for (int z : new int[]{12, 21, 30}) d.chandelier(M, 10, z, "gold", true, false);
        d.way(M - 1, 1, M + 1, L - 1);
        d.way(14, 2, 26, 9);
    }

    /**
     * The treasury: the crown's hoard. Four sunken vaults of gold behind iron railings round a red carpet, pillars banded
     * in gold carrying arches, trophies on pedestals, shelves of strongboxes along the walls and gold chandeliers.
     */
    static void treasury(TowerRooms d, Plan pl, Random r, long seed) {
        crownFrame(d, seed);
        for (int z = 1; z < L; z++) for (int x = M - 1; x <= M + 1; x++) d.b(x, 0, z, Material.RED_CONCRETE);
        for (int x = 1; x < L; x++) for (int z = 19; z <= 21; z++) d.b(x, 0, z, Material.RED_CONCRETE);
        // the four hoards: a gold-edged dais in each quarter with a heap of gold on it (open all round, nothing to fall
        // into or get stuck behind - the fight goes round them)
        for (int[] q : new int[][]{{9, 9}, {31, 9}, {9, 31}, {31, 31}}) {
            for (int x = q[0] - 3; x <= q[0] + 3; x++) for (int z = q[1] - 3; z <= q[1] + 3; z++) {
                boolean edge = Math.abs(x - q[0]) == 3 || Math.abs(z - q[1]) == 3;
                d.b(x, 0, z, edge ? Material.GOLD_BLOCK : Material.POLISHED_BLACKSTONE_BRICKS);
            }
            for (int x = q[0] - 2; x <= q[0] + 2; x++) for (int z = q[1] - 2; z <= q[1] + 2; z++) {
                double dd = Math.hypot(x - q[0], z - q[1]);
                if (dd < 1.2) {
                    d.b(x, 1, z, Material.GOLD_BLOCK);
                    d.b(x, 2, z, r.nextBoolean() ? "light_weighted_pressure_plate" : "gold_block");
                } else if (dd < 2.3 && r.nextInt(3) > 0) d.b(x, 1, z, r.nextBoolean() ? Material.RAW_GOLD_BLOCK : Material.GOLD_BLOCK);
                else if (r.nextInt(3) == 0) d.b(x, 1, z, "light_weighted_pressure_plate");
            }
            for (int[] c : new int[][]{{-3, -3}, {3, -3}, {-3, 3}, {3, 3}}) {
                d.b(q[0] + c[0], 1, q[1] + c[1], Material.CHISELED_QUARTZ_BLOCK);
                d.b(q[0] + c[0], 2, q[1] + c[1], "gold_block");
                d.b(q[0] + c[0], 3, q[1] + c[1], "candle[candles=3,lit=true]");
            }
        }
        // pillars banded in gold at the crossing, arches over the carpets
        for (int[] p : new int[][]{{17, 17}, {23, 17}, {17, 23}, {23, 23}}) {
            for (int y = 1; y < H; y++) d.b(p[0], y, p[1], y % 4 == 0 ? Material.GOLD_BLOCK : Material.QUARTZ_PILLAR);
            d.b(p[0], 1, p[1], Material.CHISELED_QUARTZ_BLOCK);
        }
        d.archX(17, 18, 22, 8, "quartz", Material.QUARTZ_BLOCK);
        d.archX(23, 18, 22, 8, "quartz", Material.QUARTZ_BLOCK);
        d.archZ(17, 18, 22, 8, "quartz", Material.QUARTZ_BLOCK);
        d.archZ(23, 18, 22, 8, "quartz", Material.QUARTZ_BLOCK);
        // trophies on pedestals along the carpets
        for (int[] t : new int[][]{{M - 3, 9}, {M + 3, 31}, {9, M - 3}, {31, M + 3}}) {
            d.b(t[0], 1, t[1], Material.CHISELED_QUARTZ_BLOCK);
            d.b(t[0], 2, t[1], r.nextBoolean() ? "player_head[rotation=" + r.nextInt(16) + "]" : "dragon_head[rotation=8]");
        }
        // shelves of treasure along the walls (gold, pots, candles: nothing that looks like a chest to open)
        for (int side = 0; side < 4; side++) for (int a = 3; a <= 37; a++) {
            if (side < 2 && Math.abs(a - M) <= 4 || side >= 2 && Math.abs(a - M) <= 2) continue;
            d.onWall(side, a, 1, 2, "dark_oak_slab[type=top]");
            int k = r.nextInt(6);
            d.onWall(side, a, 1, 3, k == 0 ? "decorated_pot" : k == 1 ? "gold_block" : k == 2 ? "candle[candles=2,lit=true]" : k == 3 ? "light_weighted_pressure_plate" : "air");
        }
        for (int[] c : new int[][]{{10, 10}, {30, 10}, {10, 30}, {30, 30}, {20, 20}}) d.chandelier(c[0], 11, c[1], "gold", false, false);
        d.way(M - 1, 1, M + 1, L - 1);
    }

    /**
     * The gallery of champions: alcoves down both long walls each framed in quartz on a red ground with the statue of a
     * champion on a plinth and a candle at its feet; a diamond mosaic on the floor; a great statue of the first champion
     * east of the middle; light through red glass high up.
     */
    static void gallery(TowerRooms d, Plan pl, Random r, long seed) {
        crownFrame(d, seed);
        for (int x = 2; x < L - 1; x++) for (int z = 2; z < L - 1; z++) {
            int k = (Math.abs(x - M) + Math.abs(z - 20)) % 6;
            d.b(x, 0, z, k == 0 ? Material.RED_CONCRETE : k == 3 ? Material.SMOOTH_QUARTZ : Material.POLISHED_BLACKSTONE);
        }
        // the alcoves with their statues
        for (int side : new int[]{2, 3}) for (int a = 5; a <= 35; a += 6) {
            for (int y = 1; y <= 7; y++) {
                d.onWall(side, a - 2, 1, y, y == 7 ? Material.CHISELED_QUARTZ_BLOCK : Material.QUARTZ_PILLAR);
                d.onWall(side, a + 2, 1, y, y == 7 ? Material.CHISELED_QUARTZ_BLOCK : Material.QUARTZ_PILLAR);
            }
            for (int k = -1; k <= 1; k++) {
                d.onWall(side, a + k, 1, 7, Material.QUARTZ_BLOCK);
                for (int y = 1; y <= 6; y++) d.onWall(side, a + k, 0, y, Material.RED_WOOL);
            }
            d.onWall(side, a, 1, 1, Material.CHISELED_QUARTZ_BLOCK);
            d.onWall(side, a, 1, 2, Material.QUARTZ_PILLAR);
            d.onWall(side, a, 1, 3, Material.QUARTZ_PILLAR);
            d.onWall(side, a, 1, 4, "player_head[rotation=" + (side == 2 ? 12 : 4) + "]");
            d.onWall(side, a - 1, 2, 1, "candle[candles=" + (1 + r.nextInt(3)) + ",lit=true]");
            d.glow(side == 2 ? 3 : L - 3, 5, a, 10);
        }
        // the great statue of the first champion: a figure of quartz and gold on a stepped plinth
        int sx = 28, sz = 18;
        for (int x = sx - 2; x <= sx + 2; x++) for (int z = sz - 2; z <= sz + 2; z++) d.b(x, 1, z, Material.POLISHED_BLACKSTONE_BRICKS);
        for (int x = sx - 1; x <= sx + 1; x++) for (int z = sz - 1; z <= sz + 1; z++) d.b(x, 2, z, Material.CHISELED_QUARTZ_BLOCK);
        d.b(sx, 3, sz, Material.QUARTZ_PILLAR);
        d.b(sx, 4, sz, Material.QUARTZ_PILLAR);
        d.b(sx, 5, sz, Material.QUARTZ_BLOCK);
        d.b(sx - 1, 5, sz, "quartz_stairs[facing=east,half=top]");
        d.b(sx + 1, 5, sz, "quartz_stairs[facing=west,half=top]");
        d.b(sx, 6, sz, Material.GOLD_BLOCK);
        d.b(sx, 7, sz, "player_head[rotation=4]");
        d.b(sx - 2, 6, sz, "lightning_rod[facing=up]");
        for (int[] c : new int[][]{{sx - 3, sz - 3}, {sx + 3, sz - 3}, {sx - 3, sz + 3}, {sx + 3, sz + 3}}) {
            d.b(c[0], 1, c[1], Material.GOLD_BLOCK);
            d.b(c[0], 2, c[1], "red_candle[candles=4,lit=true]");
        }
        d.glow(sx, 9, sz, 13);
        // red glass high up in the end walls, chandeliers
        for (int x = 6; x <= 34; x += 4) if (Math.abs(x - M) > 3) for (int y = 10; y <= 13; y++) d.b(x, y, 0, Material.RED_STAINED_GLASS_PANE);
        for (int x = 6; x <= 34; x += 4) if (Math.abs(x - M) > 3) for (int y = 10; y <= 13; y++) d.b(x, y, L, Material.RED_STAINED_GLASS_PANE);
        for (int z : new int[]{10, 30}) d.chandelier(M, 11, z, "gold", true, false);
        d.way(M - 1, 1, M + 1, L - 1);
    }

    /**
     * The throne room of the Redline Champion: a red carpet from the door to a dais of four steps, the throne of gold
     * and red under a canopy, colonnades of quartz with gold capitals and arches, balconies above the side aisles, great
     * chandeliers, braziers by the dais and the banners of the crown.
     */
    static void throneRoom(TowerRooms d, Plan pl, Random r, long seed) {
        crownFrame(d, seed);
        // the carpet
        for (int z = 9; z < L; z++) for (int x = M - 2; x <= M + 2; x++) {
            d.b(x, 0, z, Math.abs(x - M) == 2 ? Material.GOLD_BLOCK : Material.RED_CONCRETE);
            if (Math.abs(x - M) <= 1) d.b(x, 1, z, Material.RED_CARPET);
        }
        // the dais: four steps to y2 near the throne (the boss stands at y3 on it)
        for (int x = 12; x <= 28; x++) for (int z = 2; z <= 10; z++) {
            d.b(x, 1, z, Material.POLISHED_BLACKSTONE_BRICKS);
            if (z <= 8) d.b(x, 2, z, z <= 4 ? Material.RED_CONCRETE : Material.POLISHED_BLACKSTONE);
        }
        for (int x = 12; x <= 28; x++) {
            d.stairs(x, 1, 10, "polished_blackstone_brick", "north", false);
            d.stairs(x, 2, 8, "polished_blackstone", "north", false);
        }
        // the throne before the door's arch, a canopy over it
        for (int x : new int[]{16, 24}) {
            d.b(x, 3, 3, Material.GOLD_BLOCK);
            d.b(x, 4, 3, Material.GOLD_BLOCK);
            d.stairs(x, 3, 4, "red_nether_brick", "north", false);
            d.b(x, 5, 3, "red_candle[candles=3,lit=true]");
        }
        for (int x = 14; x <= 26; x++) for (int z = 2; z <= 6; z++) if (Math.abs(x - M) > 3 || z > 2) d.b(x, 9, z, (x + z) % 2 == 0 ? Material.RED_WOOL : Material.GOLD_BLOCK);
        for (int[] c : new int[][]{{14, 6}, {26, 6}}) for (int y = 3; y <= 8; y++) d.b(c[0], y, c[1], y % 3 == 0 ? Material.GOLD_BLOCK : Material.QUARTZ_PILLAR);
        for (int x = 17; x <= 23; x++) if (Math.abs(x - M) > 1) for (int y = 7; y <= 12; y++) d.b(x, y, 1, Material.RED_WOOL);
        for (int x : new int[]{18, 22}) banner(d, x, 12, 2, "south", false);
        // braziers either side of the dais
        for (int x : new int[]{10, 30}) {
            d.b(x, 1, 11, Material.GOLD_BLOCK);
            d.b(x, 2, 11, "campfire[lit=true]");
            pl.ambience.add(new int[]{x, 3, 11});
        }
        // the colonnades, arches between the columns, balconies over the aisles
        int[] cz = {12, 18, 24, 30, 36};
        for (int x : new int[]{9, 31}) {
            for (int z : cz) {
                for (int y = 1; y <= 10; y++) d.b(x, y, z, y == 1 ? Material.CHISELED_QUARTZ_BLOCK : y == 10 ? Material.GOLD_BLOCK : Material.QUARTZ_PILLAR);
                for (int[] dd : new int[][]{{1, 0, 0}, {-1, 0, 1}, {0, 1, 2}, {0, -1, 3}}) d.stairs(x + dd[0], 1, z + dd[1], "quartz", new String[]{"west", "east", "north", "south"}[dd[2]], false);
            }
            for (int i = 0; i < cz.length - 1; i++) d.archZ(x, cz[i], cz[i + 1], 7, "quartz", Material.QUARTZ_BLOCK);
            int bx0 = x == 9 ? 1 : 32, bx1 = x == 9 ? 8 : L - 1;
            for (int bx = bx0; bx <= bx1; bx++) for (int z = 11; z <= 37; z++) d.b(bx, 11, z, Material.POLISHED_BLACKSTONE_BRICKS);
            for (int z = 11; z <= 37; z++) d.b(x == 9 ? 8 : 32, 12, z, z % 3 == 0 ? Material.GOLD_BLOCK : Material.RED_NETHER_BRICK_WALL);
        }
        // banners down the aisle walls, great chandeliers
        for (int z = 13; z <= 35; z += 4) {
            banner(d, 1, 7, z, "east", z % 8 == 1);
            banner(d, L - 1, 7, z, "west", z % 8 == 1);
        }
        for (int z : new int[]{16, 28}) {
            d.chandelier(M, 11, z, "gold", true, false);
            for (int[] dd : new int[][]{{2, 0}, {-2, 0}, {0, 2}, {0, -2}}) d.b(M + dd[0], 10, z + dd[1], "lantern[hanging=true]");
        }
        d.glow(20, 6, 6, 13);
        d.way(M - 2, 9, M + 2, L - 1);
    }
}
