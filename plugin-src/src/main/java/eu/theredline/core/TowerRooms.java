package eu.theredline.core;

import eu.theredline.core.TowerBuild.Plan;
import eu.theredline.core.TowerBuild.Theme;
import org.bukkit.Material;

import java.util.Random;

/**
 * The hand-designed rooms of Roguelike Tower: three fighting rooms and one boss hall for each of the five phases, every
 * one its own building with its own story - a gatehouse yard, a chapel, barracks; an ossuary, a flooded nave, a family
 * tomb; a smeltery, an anvil hall, magma works; an orrery, a library, a crystal geode; a banquet hall, a treasury, a
 * gallery of champions - and the five arenas of the bosses.
 * <p>
 * Each is drawn deliberately, like a builder would: a composition with a focal point seen from the entrance, room to
 * fight in the middle, depth at the sides, light where it makes sense. Seeded chance only weathers what is drawn (a
 * crack here, moss there, a missing pew), it never decides the layout. Every room keeps the same frame the game needs:
 * 41 x 41, the entrance in the south wall at x 19..21, the exit gate in the north wall at x 19..21, a clear way between
 * them, solid floor where enemies stand.
 */
final class TowerRooms {

    static final int S = TowerBuild.SIZE, L = S - 1, M = TowerBuild.MID, H = TowerBuild.H;

    private final Plan pl;
    private final Random r;

    private TowerRooms(Plan pl, Random r) {
        this.pl = pl;
        this.r = r;
    }

    // ================================================================ the tools

    void b(int x, int y, int z, String d) {
        pl.set(x, y, z, TowerBuild.bd(d));
    }

    void b(int x, int y, int z, Material m) {
        pl.set(x, y, z, m);
    }

    void fill(int x1, int y1, int z1, int x2, int y2, int z2, Material m) {
        for (int x = Math.min(x1, x2); x <= Math.max(x1, x2); x++)
            for (int y = Math.min(y1, y2); y <= Math.max(y1, y2); y++)
                for (int z = Math.min(z1, z2); z <= Math.max(z1, z2); z++) b(x, y, z, m);
    }

    void fill(int x1, int y1, int z1, int x2, int y2, int z2, String d) {
        for (int x = Math.min(x1, x2); x <= Math.max(x1, x2); x++)
            for (int y = Math.min(y1, y2); y <= Math.max(y1, y2); y++)
                for (int z = Math.min(z1, z2); z <= Math.max(z1, z2); z++) b(x, y, z, d);
    }

    /** A weathered fill: the materials mixed by weight (earlier = more). */
    void mix(int x1, int y1, int z1, int x2, int y2, int z2, Material... ms) {
        for (int x = Math.min(x1, x2); x <= Math.max(x1, x2); x++)
            for (int y = Math.min(y1, y2); y <= Math.max(y1, y2); y++)
                for (int z = Math.min(z1, z2); z <= Math.max(z1, z2); z++) b(x, y, z, pickW(ms));
    }

    Material pickW(Material... ms) {
        // the first material is the main one; the rest are the weathering
        int roll = r.nextInt(100);
        if (roll < 62 || ms.length == 1) return ms[0];
        return ms[1 + r.nextInt(ms.length - 1)];
    }

    void air(int x1, int y1, int z1, int x2, int y2, int z2) {
        fill(x1, y1, z1, x2, y2, z2, Material.AIR);
    }

    void stairs(int x, int y, int z, String mat, String facing, boolean top) {
        b(x, y, z, mat + "_stairs[facing=" + facing + ",half=" + (top ? "top" : "bottom") + "]");
    }

    void slab(int x, int y, int z, String mat, boolean top) {
        b(x, y, z, mat + "_slab[type=" + (top ? "top" : "bottom") + "]");
    }

    boolean empty(int x, int y, int z) {
        return pl.empty(x, y, z);
    }

    /** A hanging light: chain from the ceiling down to {@code y}, the lantern under it. */
    void hang(int x, int y, int z, boolean soul) {
        for (int yy = H - 1; yy > y; yy--) b(x, yy, z, Material.IRON_CHAIN);
        b(x, y, z, (soul ? "soul_lantern" : "lantern") + "[hanging=true]");
    }

    /** A chandelier: chains, a ring of slabs with candles or lanterns. */
    void chandelier(int x, int y, int z, String slabMat, boolean candles, boolean soul) {
        for (int yy = H - 1; yy > y; yy--) b(x, yy, z, Material.IRON_CHAIN);
        b(x, y, z, slabMat.equals("gold") ? Material.GOLD_BLOCK : Material.IRON_BLOCK);
        for (int[] d : new int[][]{{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
            if (slabMat.equals("gold")) b(x + d[0], y, z + d[1], "smooth_quartz_slab[type=bottom]");
            else slab(x + d[0], y, z + d[1], slabMat, false);
            if (candles) b(x + d[0], y + 1, z + d[1], "candle[candles=3,lit=true]");
            else b(x + d[0], y - 1, z + d[1], (soul ? "soul_lantern" : "lantern") + "[hanging=true]");
        }
        b(x, y - 1, z, (soul ? "soul_lantern" : "lantern") + "[hanging=true]");
    }

    /** Invisible light (the sun through a crack, the glow of a forge): lights without a lamp. */
    void glow(int x, int y, int z, int level) {
        if (empty(x, y, z)) b(x, y, z, "light[level=" + level + "]");
    }

    /** A round column of {@code rad} from y0 to y1. */
    void cylinder(int cx, int cz, double rad, int y0, int y1, Material m) {
        for (int x = (int) Math.floor(cx - rad); x <= Math.ceil(cx + rad); x++)
            for (int z = (int) Math.floor(cz - rad); z <= Math.ceil(cz + rad); z++)
                if (Math.hypot(x - cx, z - cz) <= rad + 0.25) for (int y = y0; y <= y1; y++) b(x, y, z, m);
    }

    void disc(double cx, int y, double cz, double rad, Material m) {
        for (int x = (int) Math.floor(cx - rad); x <= Math.ceil(cx + rad); x++)
            for (int z = (int) Math.floor(cz - rad); z <= Math.ceil(cz + rad); z++)
                if (Math.hypot(x - cx, z - cz) <= rad + 0.25) b(x, y, z, m);
    }

    void ring(double cx, int y, double cz, double r1, double r2, Material m) {
        for (int x = (int) Math.floor(cx - r2); x <= Math.ceil(cx + r2); x++)
            for (int z = (int) Math.floor(cz - r2); z <= Math.ceil(cz + r2); z++) {
                double d = Math.hypot(x - cx, z - cz);
                if (d >= r1 - 0.25 && d <= r2 + 0.25) b(x, y, z, m);
            }
    }

    void sphere(int cx, int cy, int cz, double rad, Material m) {
        for (int x = (int) Math.floor(cx - rad); x <= Math.ceil(cx + rad); x++)
            for (int y = (int) Math.floor(cy - rad); y <= Math.ceil(cy + rad); y++)
                for (int z = (int) Math.floor(cz - rad); z <= Math.ceil(cz + rad); z++)
                    if (Math.sqrt((x - cx) * (x - cx) + (y - cy) * (y - cy) + (z - cz) * (z - cz)) <= rad + 0.2) b(x, y, z, m);
    }

    /** An arch across x (in the plane z) from x1 to x2, springing at {@code spring}, of upside-down stairs and a keystone. */
    void archX(int z, int x1, int x2, int spring, String mat, Material key) {
        int mid = (x1 + x2) / 2;
        for (int x = x1; x <= x2; x++) {
            int rise = Math.min(x - x1, x2 - x);
            int y = spring + Math.min(rise, 3);
            if (x == mid) b(x, y, z, key);
            else stairs(x, y, z, mat, x < mid ? "east" : "west", true);
            for (int yy = y + 1; yy <= spring + 4; yy++) b(x, yy, z, key);
        }
    }

    void archZ(int x, int z1, int z2, int spring, String mat, Material key) {
        int mid = (z1 + z2) / 2;
        for (int z = z1; z <= z2; z++) {
            int rise = Math.min(z - z1, z2 - z);
            int y = spring + Math.min(rise, 3);
            if (z == mid) b(x, y, z, key);
            else stairs(x, y, z, mat, z < mid ? "south" : "north", true);
            for (int yy = y + 1; yy <= spring + 4; yy++) b(x, yy, z, key);
        }
    }

    /** Marks a way the stashes and the weathering keep off. */
    void way(int x1, int z1, int x2, int z2) {
        for (int x = Math.max(0, Math.min(x1, x2)); x <= Math.min(L, Math.max(x1, x2)); x++)
            for (int z = Math.max(0, Math.min(z1, z2)); z <= Math.min(L, Math.max(z1, z2)); z++) pl.keep[x][z] = true;
    }

    /** Small things on the floor where there is nothing. */
    void dot(int x, int z, String d) {
        if (empty(x, 1, z) && pl.solid(x, 0, z) && !pl.kept(x, z)) b(x, 1, z, d);
    }

    void dot(int x, int z, Material m) {
        if (empty(x, 1, z) && pl.solid(x, 0, z) && !pl.kept(x, z)) b(x, 1, z, m);
    }

    /** Creepers down a wall from the ceiling (vines, lichen, weeping vines), some short, some long. */
    void creepers(int count, String kind) {
        for (int i = 0; i < count; i++) {
            int side = r.nextInt(4), a = 2 + r.nextInt(S - 4), len = 2 + r.nextInt(7);
            for (int y = H - 1; y > H - 1 - len && y > 1; y--) {
                int x = side < 2 ? a : side == 2 ? 1 : L - 1, z = side >= 2 ? a : side == 0 ? 1 : L - 1;
                if (!empty(x, y, z)) break;
                String face = side == 0 ? "north" : side == 1 ? "south" : side == 2 ? "west" : "east";
                if (kind.equals("weeping_vines")) b(x, y, z, y == H - len ? "weeping_vines" : "weeping_vines_plant");
                else b(x, y, z, kind + "[" + face + "=true]");
            }
        }
    }

    // ================================================================ the frame every room shares

    /**
     * The shell: an outer box in the phase's masonry (a plinth, the wall weathered in patches, a cornice), the floor and
     * ceiling, both gates and the vestibule behind the exit. The designs do everything else.
     */
    void envelope(Theme t, long seed, Material floor, Material[] floorWear, Material wall, Material[] wallWear, Material plinth, Material cornice, Material ceiling) {
        TowerBuild.Palette p = t.palette();
        for (int x = 1; x < L; x++)
            for (int z = 1; z < L; z++) {
                double n = TowerBuild.noise(seed, x / 5.0, z / 5.0);
                b(x, 0, z, n > 0.66 && floorWear.length > 0 ? floorWear[(int) (TowerBuild.noise(seed + 9, x / 2.0, z / 2.0) * floorWear.length) % floorWear.length]
                        : r.nextInt(9) == 0 && floorWear.length > 0 ? floorWear[r.nextInt(floorWear.length)] : floor);
                b(x, -1, z, floor);
                b(x, H, z, ceiling);
            }
        for (int i = 0; i < S; i++)
            for (int y = -1; y <= H; y++) {
                double n = TowerBuild.noise(seed + 3, i / 4.0, y / 3.0);
                Material m = y <= 1 ? plinth : y == H - 1 || y == H ? cornice : n > 0.7 && wallWear.length > 0 ? wallWear[r.nextInt(wallWear.length)] : wall;
                b(i, y, 0, m);
                b(i, y, L, m);
                b(0, y, i, m);
                b(L, y, i, m);
            }
        // the exit gate in the north wall and the vestibule behind it
        for (int x = M - 3; x <= M + 3; x++) for (int y = 1; y <= 6; y++) b(x, y, 0, Math.abs(x - M) == 3 || y >= 5 ? p.cap : p.trim);
        for (int x = M - 1; x <= M + 1; x++) for (int y = 1; y <= 4; y++) b(x, y, 0, p.gate);
        for (int x = M - 2; x <= M + 2; x++)
            for (int z = -5; z <= -1; z++)
                for (int y = 0; y <= 6; y++) {
                    boolean edge = x == M - 2 || x == M + 2 || z == -5 || y == 0 || y == 6;
                    b(x, y, z, edge ? (y == 0 ? p.trim : p.cap) : Material.AIR);
                }
        b(M, 5, -3, p.lantern + "[hanging=true]");
        // the entrance behind the party, closed
        for (int x = M - 3; x <= M + 3; x++) for (int y = 1; y <= 6; y++) b(x, y, L, Math.abs(x - M) == 3 || y >= 5 ? p.cap : p.trim);
        for (int x = M - 1; x <= M + 1; x++) for (int y = 1; y <= 4; y++) b(x, y, L, p.gate);
        // the ways in and out stay open
        way(M - 4, 1, M + 4, 5);
        way(M - 4, L - 5, M + 4, L - 1);
    }

    /** Plans a hand-designed room; false if this layout isn't one. */
    static boolean design(Plan pl, Random r, long seed) {
        TowerRooms d = new TowerRooms(pl, r);
        switch (pl.layout) {
            case GATEHOUSE -> d.gatehouse(seed);
            case CHAPEL -> d.chapel(seed);
            case BARRACKS -> d.barracks(seed);
            case VARN_HALL -> d.varnHall(seed);
            case OSSUARY -> d.ossuary(seed);
            case FLOODED_NAVE -> d.floodedNave(seed);
            case FAMILY_TOMB -> d.familyTomb(seed);
            case MORRA_SANCTUM -> d.morraSanctum(seed);
            case SMELTERY -> d.smeltery(seed);
            case ANVIL_HALL -> d.anvilHall(seed);
            case MAGMA_WORKS -> d.magmaWorks(seed);
            case IGNAR_FOUNDRY -> d.ignarFoundry(seed);
            case ORRERY -> d.orrery(seed);
            case LIBRARY -> d.library(seed);
            case GEODE -> d.geode(seed);
            case KAEL_DOME -> d.kaelDome(seed);
            case BANQUET -> d.banquet(seed);
            case TREASURY -> d.treasury(seed);
            case GALLERY -> d.gallery(seed);
            case THRONE_ROOM -> d.throneRoom(seed);
            default -> {
                return false;
            }
        }
        return true;
    }

    /** The mechanical rooms (traps, parkour, puzzle, shrine) get the phase's frame and its walls, then their mechanism. */
    static void frame(Plan pl, Random r, long seed) {
        TowerRooms d = new TowerRooms(pl, r);
        d.themeFrame(pl.theme, seed);
    }

    void themeFrame(Theme t, long seed) {
        switch (t) {
            case RUINS -> {
                envelope(t, seed, Material.STONE_BRICKS, new Material[]{Material.CRACKED_STONE_BRICKS, Material.MOSSY_STONE_BRICKS, Material.COBBLESTONE, Material.GRAVEL},
                        Material.STONE_BRICKS, new Material[]{Material.MOSSY_STONE_BRICKS, Material.CRACKED_STONE_BRICKS}, Material.POLISHED_ANDESITE, Material.STONE_BRICKS, Material.SPRUCE_PLANKS);
                ruinsWalls();
            }
            case CRYPT -> {
                envelope(t, seed, Material.PRISMARINE_BRICKS, new Material[]{Material.DARK_PRISMARINE, Material.MUD, Material.PRISMARINE},
                        Material.DARK_PRISMARINE, new Material[]{Material.PRISMARINE, Material.MUD_BRICKS}, Material.POLISHED_TUFF, Material.TUFF_BRICKS, Material.DARK_PRISMARINE);
                cryptWalls();
            }
            case FORGE -> {
                envelope(t, seed, Material.POLISHED_BLACKSTONE_BRICKS, new Material[]{Material.BLACKSTONE, Material.BASALT, Material.CRACKED_POLISHED_BLACKSTONE_BRICKS},
                        Material.POLISHED_BLACKSTONE_BRICKS, new Material[]{Material.BLACKSTONE, Material.NETHER_BRICKS}, Material.POLISHED_BASALT, Material.CHISELED_POLISHED_BLACKSTONE, Material.BASALT);
                forgeWalls();
            }
            case ASTRAL -> {
                envelope(t, seed, Material.PURPUR_BLOCK, new Material[]{Material.END_STONE_BRICKS, Material.CALCITE},
                        Material.END_STONE_BRICKS, new Material[]{Material.PURPUR_BLOCK, Material.CALCITE}, Material.PURPUR_PILLAR, Material.SMOOTH_QUARTZ, Material.OBSIDIAN);
                astralWalls();
            }
            case CROWN -> {
                envelope(t, seed, Material.POLISHED_BLACKSTONE, new Material[]{Material.POLISHED_DEEPSLATE, Material.DEEPSLATE_TILES},
                        Material.RED_NETHER_BRICKS, new Material[]{Material.NETHER_BRICKS}, Material.POLISHED_BLACKSTONE_BRICKS, Material.GOLD_BLOCK, Material.DEEPSLATE_TILES);
                crownWalls();
            }
        }
    }

    // ---- the walls of each phase (used by the mechanical rooms and as the base of some designs)

    /** The citadel: buttresses at uneven spacing, arrow slits, torches, ivy. */
    void ruinsWalls() {
        int[] posts = {3, 8, 14, 26, 31, 37};
        for (int side = 0; side < 4; side++)
            for (int a : posts) {
                if (r.nextInt(7) == 0) continue;
                int top = 6 + r.nextInt(H - 7);
                for (int y = 1; y <= top; y++) onWall(side, a, 1, y, y == 1 ? Material.CHISELED_STONE_BRICKS : r.nextInt(6) == 0 ? Material.MOSSY_STONE_BRICKS : Material.STONE_BRICKS);
                onWall(side, a, 1, top + 1, "stone_brick_stairs[facing=" + inward(side) + ",half=bottom]");
                if (r.nextBoolean()) onWall(side, a, 2, 4, "wall_torch[facing=" + facing(side) + "]");
            }
        for (int side = 0; side < 4; side++) for (int a : new int[]{6, 11, 29, 34}) if (r.nextInt(3) == 0) for (int y = 5; y <= 8; y++) onWall(side, a, 0, y, Material.IRON_BARS);
        creepers(14, "vine");
    }

    /** The crypts: rows of burial niches with bones and skulls, soul torches. */
    void cryptWalls() {
        for (int side = 0; side < 4; side++)
            for (int a = 3; a <= L - 3; a += 4) {
                if (side < 2 && Math.abs(a - M) <= 4) continue;
                for (int y : new int[]{2, 5}) {
                    onWall(side, a, 0, y, Material.AIR);
                    onWall(side, a + 1, 0, y, Material.AIR);
                    onWall(side, a, -1, y, Material.BONE_BLOCK);
                    onWall(side, a + 1, -1, y, Material.BONE_BLOCK);
                    if (r.nextInt(3) > 0) onWall(side, a + r.nextInt(2), 0, y, "skeleton_skull[rotation=" + new int[]{8, 0, 4, 12}[side] + "]");
                    onWall(side, a, 0, y + 1, "tuff_brick_slab[type=top]");
                    onWall(side, a + 1, 0, y + 1, "tuff_brick_slab[type=top]");
                }
                if (r.nextInt(3) == 0) onWall(side, a + 2, 1, 8, "soul_wall_torch[facing=" + facing(side) + "]");
            }
        creepers(10, "glow_lichen");
    }

    /** The forge: furnace banks between basalt pilasters, chains hanging, lava glimpsed behind bars. */
    void forgeWalls() {
        for (int side = 0; side < 4; side++)
            for (int a = 2; a <= L - 2; a += 6) {
                if (side < 2 && Math.abs(a - M) <= 4) continue;
                for (int y = 1; y < H; y++) onWall(side, a, 1, y, y == 8 ? Material.GILDED_BLACKSTONE : Material.POLISHED_BASALT);
                int k = r.nextInt(3);
                if (k == 0) {
                    onWall(side, a + 2, 1, 1, "blast_furnace[facing=" + facing(side) + ",lit=true]");
                    onWall(side, a + 3, 1, 1, "blast_furnace[facing=" + facing(side) + ",lit=true]");
                    onWall(side, a + 2, 1, 2, "polished_blackstone_brick_stairs[facing=" + inward(side) + ",half=bottom]");
                    onWall(side, a + 3, 1, 2, "polished_blackstone_brick_stairs[facing=" + inward(side) + ",half=bottom]");
                } else if (k == 1) {
                    onWall(side, a + 2, -1, 4, Material.LAVA);
                    onWall(side, a + 3, -1, 4, Material.LAVA);
                    onWall(side, a + 2, 0, 4, Material.IRON_BARS);
                    onWall(side, a + 3, 0, 4, Material.IRON_BARS);
                    onWall(side, a + 2, -1, 3, Material.BLACKSTONE);
                    onWall(side, a + 3, -1, 3, Material.BLACKSTONE);
                    onWall(side, a + 2, -1, 5, Material.BLACKSTONE);
                    onWall(side, a + 3, -1, 5, Material.BLACKSTONE);
                } else onWall(side, a + 3, 1, 6, "wall_torch[facing=" + facing(side) + "]");
            }
    }

    /** The observatory: bookcases and lecterns along the walls, veins of amethyst, star windows. */
    void astralWalls() {
        for (int side = 0; side < 4; side++)
            for (int a = 2; a <= L - 2; a++) {
                if (side < 2 && Math.abs(a - M) <= 4) continue;
                double n = TowerBuild.noise(side * 31L + 5, a / 4.0, 0);
                if (n > 0.6) for (int y = 1; y <= 3; y++) onWall(side, a, 1, y, y == 3 ? Material.PURPUR_SLAB : Material.BOOKSHELF);
                if (n < 0.25) for (int y = 2 + r.nextInt(3); y < 10; y += 2) onWall(side, a, 0, y, Material.AMETHYST_BLOCK);
                if (a % 8 == 4) for (int y = 8; y <= 12; y++) onWall(side, a, 0, y, y == 10 ? Material.PEARLESCENT_FROGLIGHT : Material.PURPLE_STAINED_GLASS_PANE);
            }
        creepers(6, "glow_lichen");
    }

    /** The crown: gold-banded quartz pilasters, red banners between them, wall lamps. */
    void crownWalls() {
        for (int side = 0; side < 4; side++)
            for (int a = 4; a <= L - 4; a += 6) {
                if (side < 2 && Math.abs(a - M) <= 4) continue;
                for (int y = 1; y < H; y++) onWall(side, a, 1, y, y == 1 ? Material.CHISELED_QUARTZ_BLOCK : y % 5 == 0 ? Material.GOLD_BLOCK : Material.QUARTZ_PILLAR);
                onWall(side, a + 3, 1, 7, "red_wall_banner[facing=" + facing(side) + "]");
                onWall(side, a + 3, 1, 10, "lantern[hanging=false]");
                onWall(side, a + 3, 0, 9, Material.GOLD_BLOCK);
            }
    }

    /** A block against one of the walls: {@code a} along it, {@code d} in from it (0 = in the wall, -1 behind it). */
    void onWall(int side, int a, int d, int y, Object m) {
        int x, z;
        switch (side) {
            case 0 -> { x = a; z = d; }
            case 1 -> { x = a; z = L - d; }
            case 2 -> { x = d; z = a; }
            default -> { x = L - d; z = a; }
        }
        if ((side == 0 || side == 1) && Math.abs(x - M) <= 3 && y <= 6) return;
        if (m instanceof Material mm) b(x, y, z, mm);
        else b(x, y, z, (String) m);
    }

    static String inward(int side) {
        return switch (side) {
            case 0 -> "north";
            case 1 -> "south";
            case 2 -> "west";
            default -> "east";
        };
    }

    static String facing(int side) {
        return switch (side) {
            case 0 -> "south";
            case 1 -> "north";
            case 2 -> "east";
            default -> "west";
        };
    }

    // ==================================================================================================
    // PHASE 1 - THE FALLEN CITADEL: grey stone, spruce timber, moss and ivy, daylight through the cracks
    // ==================================================================================================

    private void ruinsFrame(long seed) {
        envelope(Theme.RUINS, seed, Material.STONE_BRICKS, new Material[]{Material.CRACKED_STONE_BRICKS, Material.MOSSY_STONE_BRICKS, Material.COBBLESTONE, Material.ANDESITE},
                Material.STONE_BRICKS, new Material[]{Material.MOSSY_STONE_BRICKS, Material.CRACKED_STONE_BRICKS, Material.COBBLESTONE}, Material.POLISHED_ANDESITE, Material.STONE_BRICKS, Material.SPRUCE_PLANKS);
    }

    /**
     * The gatehouse yard: the inner bailey of the citadel. A winding paved road from the gate to the keep door, a broken
     * curtain wall cutting the yard (its breach full of rubble), a timber watch platform in the north-east, a well in the
     * south-west, an old oak that has grown through the roof in the north-west, hay carts and a sun shaft through the
     * broken roof.
     */
    private void gatehouse(long seed) {
        ruinsFrame(seed);
        // the yard ground: grass, coarse dirt and podzol where the stone gave way
        for (int x = 2; x < L - 1; x++)
            for (int z = 2; z < L - 1; z++) {
                double n = TowerBuild.noise(seed + 41, x / 6.0, z / 6.0);
                if (n > 0.45) b(x, 0, z, n > 0.7 ? Material.MOSS_BLOCK : n > 0.58 ? Material.GRASS_BLOCK : Material.COARSE_DIRT);
                if (n > 0.55 && r.nextInt(4) == 0) dot(x, z, r.nextInt(5) == 0 ? Material.FERN : Material.SHORT_GRASS);
            }
        // the road: three wide, winding a little, paved with what was at hand
        for (int z = 1; z < L; z++) {
            int cx = M + (int) Math.round(Math.sin(z / 6.5) * 2.5);
            for (int x = cx - 1; x <= cx + 1; x++) b(x, 0, z, r.nextInt(5) == 0 ? Material.GRAVEL : r.nextBoolean() ? Material.STONE_BRICKS : Material.COBBLESTONE);
            b(cx - 2, 0, z, r.nextInt(3) == 0 ? Material.GRAVEL : Material.COARSE_DIRT);
            b(cx + 2, 0, z, r.nextInt(3) == 0 ? Material.GRAVEL : Material.COARSE_DIRT);
            way(cx - 1, z, cx + 1, z);
        }
        // the old curtain wall, west, with its breach
        for (int x = 2; x <= 15; x++) {
            boolean breach = x >= 8 && x <= 11;
            int top = breach ? (x == 8 || x == 11 ? 2 : 0) : 6 + (x % 3 == 0 ? 1 : 0);
            for (int y = 1; y <= top; y++) for (int z = 15; z <= 16; z++) b(x, y, z, r.nextInt(5) == 0 ? Material.MOSSY_STONE_BRICKS : r.nextInt(7) == 0 ? Material.CRACKED_STONE_BRICKS : Material.STONE_BRICKS);
            if (!breach && x % 2 == 0) b(x, top + 1, 15, Material.STONE_BRICK_WALL);
        }
        for (int i = 0; i < 9; i++) dot(7 + r.nextInt(6), 13 + r.nextInt(6), r.nextBoolean() ? "stone_brick_slab[type=bottom]" : "cobblestone");
        b(15, 7, 15, "stone_brick_stairs[facing=west,half=bottom]");
        // the east curtain fragment with an arched gateway
        for (int x = 26; x <= L - 1; x++) for (int y = 1; y <= 6; y++) for (int z = 25; z <= 26; z++) b(x, y, z, r.nextInt(6) == 0 ? Material.MOSSY_STONE_BRICKS : Material.STONE_BRICKS);
        air(29, 1, 25, 32, 4, 26);
        for (int z = 25; z <= 26; z++) {
            stairs(29, 4, z, "stone_brick", "east", true);
            stairs(32, 4, z, "stone_brick", "west", true);
        }
        b(30, 7, 25, Material.STONE_BRICK_WALL);
        b(34, 7, 25, Material.STONE_BRICK_WALL);
        b(37, 7, 25, Material.STONE_BRICK_WALL);
        // the watch platform, north-east: posts, a plank deck, a railing, a stair up from the south
        int px0 = 28, px1 = 37, pz0 = 3, pz1 = 10, deck = 5;
        for (int x = px0; x <= px1; x++) for (int z = pz0; z <= pz1; z++) b(x, deck, z, r.nextInt(8) == 0 ? Material.SPRUCE_SLAB : Material.SPRUCE_PLANKS);
        for (int[] c : new int[][]{{px0, pz0}, {px1, pz0}, {px0, pz1}, {px1, pz1}, {px0, 6}, {33, pz1}}) for (int y = 1; y < deck; y++) b(c[0], y, c[1], "spruce_log[axis=y]");
        for (int x = px0; x <= px1; x++) if (x < 33 || x > 35) b(x, deck + 1, pz1, Material.SPRUCE_FENCE);
        for (int z = pz0; z <= pz1; z++) b(px0, deck + 1, z, Material.SPRUCE_FENCE);
        for (int i = 0; i < deck; i++) for (int x = 33; x <= 35; x++) {
            stairs(x, i + 1, pz1 + deck - i, "spruce", "north", false);
            for (int y = 1; y <= i; y++) b(x, y, pz1 + deck - i, Material.SPRUCE_PLANKS);
        }
        b(36, deck + 1, 4, "barrel[facing=up]");
        b(35, deck + 1, 4, "lantern[hanging=false]");
        b(31, deck + 1, 5, Material.TARGET);
        // under the deck: stores
        for (int[] s : new int[][]{{30, 4, 0}, {31, 4, 1}, {34, 7, 0}, {36, 8, 2}, {29, 8, 1}})
            b(s[0], 1, s[1], s[2] == 0 ? "barrel[facing=up]" : s[2] == 1 ? "hay_block[axis=y]" : "composter");
        b(30, 2, 4, "hay_block[axis=x]");
        // the well, south-west
        int wx = 9, wz = 30;
        ring(wx, 1, wz, 1.4, 2.2, Material.COBBLESTONE);
        disc(wx, 0, wz, 1.3, Material.WATER);
        disc(wx, -1, wz, 1.3, Material.WATER);
        b(wx - 2, 2, wz, Material.SPRUCE_FENCE);
        b(wx + 2, 2, wz, Material.SPRUCE_FENCE);
        b(wx - 2, 3, wz, Material.SPRUCE_FENCE);
        b(wx + 2, 3, wz, Material.SPRUCE_FENCE);
        for (int x = wx - 2; x <= wx + 2; x++) slab(x, 4, wz, "spruce", false);
        b(wx, 3, wz, Material.IRON_CHAIN);
        b(wx, 2, wz, "lantern[hanging=true]");
        // the hay cart by the road
        for (int x = 14; x <= 16; x++) for (int z = 21; z <= 22; z++) b(x, 1, z, "dark_oak_slab[type=top]");
        b(14, 2, 21, "hay_block[axis=x]");
        b(15, 2, 21, "hay_block[axis=x]");
        b(15, 2, 22, Material.BARREL);
        b(13, 1, 21, "dark_oak_trapdoor[facing=west,half=bottom,open=true]");
        b(17, 1, 22, "dark_oak_fence");
        // the old oak in the north-west, grown through the roof
        int ox = 6, oz = 6;
        for (int y = 1; y <= H - 2; y++) for (int dx = 0; dx <= 1; dx++) for (int dz = 0; dz <= 1; dz++) b(ox + dx, y, oz + dz, "oak_log[axis=y]");
        for (int[] rt : new int[][]{{-1, 0}, {2, 1}, {0, -1}, {1, 2}}) b(ox + rt[0], 1, oz + rt[1], "oak_log[axis=" + (rt[0] != 0 && rt[0] != 1 ? "x" : "z") + "]");
        disc(ox + 0.5, 0, oz + 0.5, 3.2, Material.ROOTED_DIRT);
        for (int y = 10; y <= H - 1; y++) {
            double rad = y < 12 ? 2.5 : y < 14 ? 4.5 : 5.5;
            for (int x = ox - 6; x <= ox + 7; x++)
                for (int z = oz - 6; z <= oz + 7; z++) {
                    if (x < 1 || z < 1 || x > L - 1 || z > L - 1) continue;
                    double d = Math.hypot(x - ox - 0.5, z - oz - 0.5);
                    if (d <= rad && r.nextInt(6) > 0 && empty(x, y, z)) b(x, y, z, "oak_leaves[persistent=true]");
                }
        }
        for (int i = 0; i < 6; i++) {
            int x = ox - 3 + r.nextInt(8), z = oz - 3 + r.nextInt(8);
            for (int y = 9; y >= 6 && empty(x, y, z); y--) b(x, y, z, "vine[" + (r.nextBoolean() ? "north" : "east") + "=true]");
        }
        // the broken roof over the middle: a jagged hole glazed over, the sun coming through
        for (int x = 14; x <= 27; x++)
            for (int z = 14; z <= 25; z++) {
                double n = TowerBuild.noise(seed + 77, x / 3.0, z / 3.0);
                if (Math.hypot((x - 20.5) / 1.3, z - 19.5) + n * 3 < 6.5) {
                    b(x, H, z, Material.GLASS);
                    glow(x, H - 1, z, 15);
                } else if (Math.hypot((x - 20.5) / 1.3, z - 19.5) + n * 3 < 8) b(x, H, z, Material.COBBLESTONE);
            }
        for (int i = 0; i < 10; i++) {
            int x = 15 + r.nextInt(12), z = 15 + r.nextInt(10);
            for (int y = H - 1; y > H - 3 - r.nextInt(3) && empty(x, y, z); y--) b(x, y, z, Material.HANGING_ROOTS);
        }
        // the roof timbers
        for (int z = 6; z < L - 1; z += 9) for (int x = 1; x < L; x++) if (!pl.get(x, H, z).getMaterial().equals(Material.GLASS)) b(x, H - 1, z, "spruce_log[axis=x]");
        // light: torches on the walls of the bailey, lanterns at the platform
        for (int[] t : new int[][]{{1, 6, 22, 2}, {1, 4, 33, 2}, {39, 4, 17, 3}, {39, 4, 33, 3}, {12, 4, 39, 1}, {28, 4, 39, 1}})
            b(t[0] + (t[3] == 2 ? 0 : 0), t[1], t[2], "wall_torch[facing=" + facing(t[3]) + "]");
        b(2, 5, 22, "wall_torch[facing=east]");
        b(38, 5, 17, "wall_torch[facing=west]");
        b(28, 1, 12, Material.SPRUCE_FENCE);
        b(28, 2, 12, "lantern[hanging=false]");
        // a few things left lying about
        dot(24, 8, "barrel[facing=up]");
        dot(25, 8, "hay_block[axis=y]");
        dot(12, 35, "spruce_log[axis=x]");
        dot(13, 35, "spruce_log[axis=x]");
        dot(31, 33, "composter");
        dot(32, 34, "barrel[facing=up]");
        dot(4, 22, "campfire[lit=false]");
        creepers(10, "vine");
    }

    /**
     * The chapel: a nave between two arcades, low side aisles, pews facing a raised chancel with the altar before the
     * north door, lancet windows of coloured glass, a column fallen across the east aisle and tomb niches in the aisles.
     */
    private void chapel(long seed) {
        ruinsFrame(seed);
        // the nave floor: a worn chequer of andesite and stone
        for (int x = 13; x <= 27; x++) for (int z = 10; z <= 38; z++) b(x, 0, z, (x + z) % 2 == 0 ? Material.POLISHED_ANDESITE : r.nextInt(6) == 0 ? Material.CRACKED_STONE_BRICKS : Material.STONE_BRICKS);
        for (int z = 10; z <= 38; z++) for (int x = 19; x <= 21; x++) b(x, 0, z, Material.STONE_BRICKS);
        way(18, 1, 22, L - 1);
        // the arcades: columns with arches between, the side aisles under a lower roof
        int[] cz = {9, 15, 21, 27, 33};
        for (int x : new int[]{12, 28}) {
            for (int z : cz) {
                boolean fallen = x == 28 && z == 21;
                int top = fallen ? 3 : 10;
                for (int y = 1; y <= top; y++) b(x, y, z, y == 1 ? Material.CHISELED_STONE_BRICKS : y == top && !fallen ? Material.CHISELED_STONE_BRICKS : Material.POLISHED_ANDESITE);
                if (!fallen) for (int[] d : new int[][]{{1, 0, 0}, {-1, 0, 1}, {0, 1, 2}, {0, -1, 3}})
                    stairs(x + d[0], 1, z + d[1], "stone_brick", new String[]{"west", "east", "north", "south"}[d[2]], false);
            }
            for (int i = 0; i < cz.length - 1; i++) {
                if (x == 28 && (i == 1 || i == 2)) continue;
                archZ(x, cz[i], cz[i + 1], 8, "stone_brick", Material.STONE_BRICKS);
            }
            for (int z = 8; z <= 34; z++) for (int y = 12; y < H; y++) b(x, y, z, Material.STONE_BRICKS);
        }
        // the fallen column lying across the east aisle, its drums broken apart
        for (int i = 0; i < 7; i++) b(29 + i, 1, 20 + (i > 3 ? 1 : 0), i % 3 == 2 ? "polished_andesite_slab[type=bottom]" : "polished_andesite");
        b(28, 1, 22, "stone_brick_slab[type=bottom]");
        b(30, 2, 21, "stone_brick_stairs[facing=east,half=bottom]");
        // the aisles' low roofs (vaulted under the slabs)
        for (int z = 1; z < L; z++) {
            for (int x = 1; x <= 11; x++) b(x, 11, z, x == 11 ? Material.STONE_BRICKS : Material.STONE_BRICK_SLAB);
            for (int x = 29; x < L; x++) b(x, 11, z, x == 29 ? Material.STONE_BRICKS : Material.STONE_BRICK_SLAB);
        }
        for (int z = 1; z < L; z++) for (int y = 12; y < H; y++) {
            for (int x = 1; x <= 11; x++) b(x, y, z, Material.STONE_BRICKS);
            for (int x = 29; x < L; x++) b(x, y, z, Material.STONE_BRICKS);
        }
        // the chancel: two steps up, the altar, candlesticks, a lectern
        for (int x = 13; x <= 27; x++) for (int z = 2; z <= 8; z++) b(x, 1, z, Material.POLISHED_ANDESITE);
        for (int x = 13; x <= 27; x++) stairs(x, 1, 9, "polished_andesite", "north", false);
        for (int x = 17; x <= 23; x++) for (int z = 4; z <= 6; z++) b(x, 2, z, x == 17 || x == 23 ? Material.POLISHED_ANDESITE_SLAB : Material.POLISHED_ANDESITE);
        for (int x = 19; x <= 21; x++) b(x, 3, 5, Material.CHISELED_STONE_BRICKS);
        b(19, 4, 5, "candle[candles=3,lit=true]");
        b(21, 4, 5, "candle[candles=2,lit=true]");
        b(20, 4, 5, "lectern[facing=south]");
        for (int x : new int[]{15, 25}) {
            b(x, 2, 7, Material.STONE_BRICK_WALL);
            b(x, 3, 7, Material.STONE_BRICK_WALL);
            b(x, 4, 7, "candle[candles=4,lit=true]");
        }
        // the north windows either side of the door: tall lancets of coloured glass
        for (int x : new int[]{15, 16, 24, 25}) for (int y = 6; y <= 13; y++) b(x, y, 0, y == 13 && (x == 15 || x == 25) ? Material.STONE_BRICKS : (y % 3 == 0 ? Material.YELLOW_STAINED_GLASS_PANE : Material.RED_STAINED_GLASS_PANE));
        for (int y = 9; y <= 13; y++) b(20, y, 0, y == 11 ? Material.ORANGE_STAINED_GLASS_PANE : Material.WHITE_STAINED_GLASS_PANE);
        for (int x : new int[]{15, 16, 20, 24, 25}) glow(x, 9, 1, 12);
        // the pews: rows each side of the aisle, facing the altar; the odd one gone or knocked over
        for (int z = 13; z <= 34; z += 3) {
            for (int x = 14; x <= 26; x++) {
                if (x >= 18 && x <= 22) continue;
                if (r.nextInt(9) == 0) continue;
                stairs(x, 1, z, "dark_oak", "south", false);
            }
            if (r.nextInt(3) == 0) b(14 + r.nextInt(3), 1, z + 1, "dark_oak_slab[type=bottom]");
        }
        // the aisles: tomb niches, candles, cobwebs, lancet windows in the outer walls
        for (int side = 2; side <= 3; side++)
            for (int z = 6; z <= 34; z += 7) {
                for (int y = 4; y <= 9; y++) onWall(side, z, 0, y, y == 9 ? Material.STONE_BRICKS : (y % 2 == 0 ? Material.BLUE_STAINED_GLASS_PANE : Material.LIGHT_BLUE_STAINED_GLASS_PANE));
                glow(side == 2 ? 2 : L - 2, 6, z, 11);
                // a tomb with an effigy under the window
                onWall(side, z - 1, 1, 1, Material.STONE_BRICKS);
                onWall(side, z, 1, 1, Material.CHISELED_STONE_BRICKS);
                onWall(side, z + 1, 1, 1, Material.STONE_BRICKS);
                onWall(side, z - 1, 1, 2, "stone_brick_slab[type=bottom]");
                onWall(side, z, 1, 2, "skeleton_skull[rotation=" + (side == 2 ? 12 : 4) + "]");
                onWall(side, z + 1, 1, 2, "stone_brick_slab[type=bottom]");
                if (r.nextBoolean()) onWall(side, z + 3, 1, 1, "candle[candles=" + (1 + r.nextInt(4)) + ",lit=true]");
            }
        for (int[] c : new int[][]{{1, 10, 1}, {11, 10, 1}, {1, 10, 39}, {39, 10, 39}, {29, 10, 1}}) if (empty(c[0], c[1], c[2])) b(c[0], c[1], c[2], Material.COBWEB);
        // the nave's chandeliers and the vault's ribs
        for (int z : new int[]{15, 27}) chandelier(20, 12, z, "stone_brick", true, false);
        for (int z : cz) for (int x = 13; x <= 27; x++) b(x, H - 1, z, Material.STONE_BRICKS);
        glow(20, 6, 20, 10);
        glow(20, 6, 30, 10);
        // a sun shaft through a hole above the crossing
        b(22, H, 12, Material.GLASS);
        b(23, H, 12, Material.GLASS);
        glow(22, H - 1, 12, 15);
        creepers(8, "vine");
    }

    /**
     * The barracks and armoury: a timber mezzanine of bunks along the west wall, reached by two stairs, the training yard
     * to the east with straw dummies, archery butts and a sand ring, and the north-east corner where the roof came down.
     */
    private void barracks(long seed) {
        ruinsFrame(seed);
        int deck = 5, edge = 13;
        // the mezzanine deck on posts
        for (int x = 1; x <= edge; x++) for (int z = 3; z <= 37; z++) b(x, deck, z, r.nextInt(10) == 0 ? Material.STRIPPED_SPRUCE_LOG : Material.SPRUCE_PLANKS);
        for (int z = 3; z <= 37; z += 6) for (int y = 1; y < deck; y++) b(edge, y, z, "spruce_log[axis=y]");
        for (int z = 3; z <= 37; z++) if (z < 11 || z > 13) if (z < 27 || z > 29) b(edge, deck + 1, z, Material.SPRUCE_FENCE);
        // two stairs down into the yard
        for (int zs : new int[]{11, 27})
            for (int i = 0; i < deck; i++)
                for (int z = zs; z <= zs + 2; z++) {
                    stairs(edge + deck - i, i + 1, z, "spruce", "west", false);
                    for (int y = 1; y <= i; y++) b(edge + deck - i, y, z, Material.SPRUCE_PLANKS);
                }
        // the bunks on the deck and under it: beds head to the wall, chests at their feet
        String[] colours = {"red", "brown", "gray", "light_gray"};
        for (int z = 4; z <= 36; z += 3) {
            if (z >= 10 && z <= 14 || z >= 26 && z <= 30) continue;
            String c = colours[r.nextInt(colours.length)];
            b(2, deck + 1, z, c + "_bed[facing=west,part=head]");
            b(3, deck + 1, z, c + "_bed[facing=west,part=foot]");
            if (r.nextBoolean()) b(4, deck + 1, z, "chest[facing=east]");
            b(2, 1, z, c + "_bed[facing=west,part=head]");
            b(3, 1, z, c + "_bed[facing=west,part=foot]");
        }
        for (int z = 6; z <= 34; z += 7) b(1, deck + 3, z, "wall_torch[facing=east]");
        // the war table on the deck, maps and candles
        b(8, deck + 1, 20, Material.CARTOGRAPHY_TABLE);
        b(9, deck + 1, 20, Material.CARTOGRAPHY_TABLE);
        b(8, deck + 2, 20, "candle[candles=2,lit=true]");
        b(10, deck + 1, 20, "spruce_stairs[facing=west,half=bottom]");
        b(7, deck + 1, 20, "spruce_stairs[facing=east,half=bottom]");
        hang(8, deck + 4, 20, false);
        // the yard: training dummies, archery butts, a sand ring
        for (int[] d : new int[][]{{23, 9}, {27, 13}, {31, 9}}) {
            b(d[0], 1, d[1], Material.SPRUCE_FENCE);
            b(d[0], 2, d[1], "hay_block[axis=y]");
            b(d[0], 3, d[1], "carved_pumpkin[facing=south]");
            b(d[0] - 1, 2, d[1], "spruce_trapdoor[facing=west,half=bottom,open=true]");
            b(d[0] + 1, 2, d[1], "spruce_trapdoor[facing=east,half=bottom,open=true]");
        }
        for (int z : new int[]{16, 19, 22}) {
            b(L - 1, 2, z, Material.TARGET);
            b(L - 1, 3, z, Material.TARGET);
            b(L - 2, 1, z, "hay_block[axis=y]");
        }
        ring(29, 0, 30, 0, 4.6, Material.SAND);
        ring(29, 0, 30, 4.6, 5.4, Material.SMOOTH_SANDSTONE);
        for (int i = 0; i < 6; i++) {
            double a = Math.PI * 2 * i / 6;
            b((int) Math.round(29 + Math.cos(a) * 5.5), 1, (int) Math.round(30 + Math.sin(a) * 5.5), Material.SPRUCE_FENCE);
        }
        // weapon racks along the south wall, a grindstone, barrels
        for (int x = 24; x <= 36; x += 4) {
            b(x, 1, L - 1, Material.SPRUCE_FENCE);
            b(x, 2, L - 1, "lightning_rod[facing=up]");
            b(x + 1, 1, L - 1, Material.GRINDSTONE);
        }
        dot(36, 36, "barrel[facing=up]");
        dot(37, 35, "barrel[facing=up]");
        dot(37, 36, "hay_block[axis=x]");
        // the corner where the roof fell in: a slope of rubble, a broken beam, daylight
        for (int x = 29; x <= L - 1; x++)
            for (int z = 1; z <= 9; z++) {
                int h = (int) Math.round(Math.max(0, 4.5 - Math.hypot(x - L + 1, z - 1) * 0.55 + r.nextDouble()));
                for (int y = 1; y <= h; y++) b(x, y, z, r.nextInt(4) == 0 ? Material.MOSSY_COBBLESTONE : r.nextInt(3) == 0 ? Material.STONE_BRICKS : Material.COBBLESTONE);
                if (h > 0 && empty(x, h + 1, z) && r.nextInt(3) == 0) b(x, h + 1, z, r.nextBoolean() ? "cobblestone_slab[type=bottom]" : "stone_brick_stairs[facing=west,half=bottom]");
            }
        for (int i = 0; i < 6; i++) b(31 + i, 3 + i, 6, "spruce_log[axis=x]");
        for (int x = 33; x < L; x++) for (int z = 1; z <= 5; z++) {
            if (r.nextInt(3) > 0) {
                b(x, H, z, Material.GLASS);
                glow(x, H - 1, z, 15);
            }
        }
        // the roof beams, a lantern over the yard
        for (int z = 5; z < L; z += 8) for (int x = 14; x < L; x++) if (pl.get(x, H, z).getMaterial() != Material.GLASS) b(x, H - 1, z, "spruce_log[axis=x]");
        for (int[] l : new int[][]{{23, 18}, {31, 22}, {24, 30}}) hang(l[0], 9 + r.nextInt(3), l[1], false);
        way(M - 2, 1, M + 2, L - 1);
        creepers(9, "vine");
    }

    /**
     * Varn's great hall: the citadel's hall of arms. Raised galleries along both long walls behind broken balustrades,
     * four great piers (two whole, two broken in their rubble), a dais of three steps with the captain's blue banners
     * before the north door, hammer-beam trusses, and an oak that cracked the floor in the south-west.
     */
    private void varnHall(long seed) {
        ruinsFrame(seed);
        // the floor: a broad worn compass in the middle
        ring(20, 0, 20, 6.5, 7.4, Material.POLISHED_ANDESITE);
        ring(20, 0, 20, 2.5, 3.3, Material.CHISELED_STONE_BRICKS);
        for (int i = 0; i < 4; i++) for (int t = 4; t <= 10; t++) {
            int[] d = {i == 0 ? t : i == 1 ? -t : 0, i == 2 ? t : i == 3 ? -t : 0};
            b(20 + d[0], 0, 20 + d[1], Material.POLISHED_ANDESITE);
        }
        // the galleries: ledges 4 high along the long walls, broken balustrade, stairs up at the south ends
        for (int side : new int[]{0, 1}) {
            int x0 = side == 0 ? 1 : 36, x1 = side == 0 ? 4 : 39, rail = side == 0 ? 5 : 35;
            for (int x = x0; x <= x1; x++) for (int z = 2; z <= 30; z++) for (int y = 1; y <= 4; y++) b(x, y, z, y == 4 ? Material.STONE_BRICKS : r.nextInt(6) == 0 ? Material.MOSSY_STONE_BRICKS : Material.STONE_BRICKS);
            for (int z = 2; z <= 30; z++) {
                if (r.nextInt(5) == 0) continue;
                b(rail, 4, z, z % 4 == 0 ? Material.STONE_BRICKS : Material.STONE_BRICK_WALL);
                b(rail, 5, z, z % 4 == 0 ? "stone_brick_slab[type=bottom]" : "stone_brick_wall");
            }
            for (int z = 2; z <= 30; z++) for (int y = 1; y <= 3; y++) b(rail, y, z, z % 4 == 0 ? Material.STONE_BRICKS : Material.STONE_BRICKS);
            for (int i = 0; i < 4; i++) for (int x = x0; x <= x1; x++) {
                stairs(x, i + 1, 31 + 3 - i, "stone_brick", "north", false);
                for (int y = 1; y <= i; y++) b(x, y, 31 + 3 - i, Material.STONE_BRICKS);
            }
            for (int z = 6; z <= 28; z += 7) b(side == 0 ? 1 : 39, 7, z, "wall_torch[facing=" + (side == 0 ? "east" : "west") + "]");
            for (int z = 8; z <= 24; z += 8) {
                b(side == 0 ? 2 : 38, 5, z, "barrel[facing=up]");
                b(side == 0 ? 3 : 37, 5, z, Material.TARGET);
            }
        }
        // the four great piers: two whole, two broken
        int[][] piers = {{11, 12, 1}, {27, 12, 0}, {11, 27, 0}, {27, 27, 1}};
        for (int[] pr : piers) {
            boolean whole = pr[2] == 1;
            int top = whole ? H - 1 : 5 + r.nextInt(3);
            for (int dx = 0; dx <= 2; dx++) for (int dz = 0; dz <= 2; dz++) for (int y = 1; y <= top; y++) {
                if (!whole && y == top && (dx + dz) % 2 == 0) continue;
                b(pr[0] + dx, y, pr[1] + dz, y == 1 || y == 9 ? Material.CHISELED_STONE_BRICKS : r.nextInt(8) == 0 ? Material.CRACKED_STONE_BRICKS : Material.STONE_BRICKS);
            }
            if (whole) {
                b(pr[0] + 1, 6, pr[1] - 1, "wall_torch[facing=north]");
                b(pr[0] + 1, 6, pr[1] + 3, "wall_torch[facing=south]");
            } else for (int i = 0; i < 10; i++) {
                int x = pr[0] - 2 + r.nextInt(7), z = pr[1] - 2 + r.nextInt(7);
                if (empty(x, 1, z) && !pl.kept(x, z)) b(x, 1, z, r.nextBoolean() ? "stone_brick_slab[type=bottom]" : r.nextBoolean() ? "cobblestone" : "mossy_cobblestone");
            }
        }
        // the captain's dais before the north door
        for (int x = 14; x <= 26; x++) for (int z = 2; z <= 9; z++) {
            int y = z <= 7 ? 2 : z == 8 ? 1 : 0;
            if (y >= 1) b(x, 1, z, Material.POLISHED_ANDESITE);
            if (y >= 2) b(x, 2, z, z == 7 ? Material.POLISHED_ANDESITE : Material.STONE_BRICKS);
        }
        for (int x = 14; x <= 26; x++) {
            stairs(x, 1, 9, "polished_andesite", "north", false);
            stairs(x, 2, 8, "polished_andesite", "north", false);
        }
        for (int x : new int[]{15, 25}) {
            b(x, 3, 4, Material.STONE_BRICK_WALL);
            b(x, 4, 4, "campfire[lit=true]");
            pl.ambience.add(new int[]{x, 5, 4});
        }
        for (int x : new int[]{16, 17, 23, 24}) b(x, 6, 1, "blue_wall_banner[facing=south]");
        for (int x : new int[]{14, 26}) {
            b(x, 3, 3, "andesite_wall");
            b(x, 4, 3, "lightning_rod[facing=up]");
        }
        // the oak through the cracked floor, south-west
        int ox = 6, oz = 34;
        disc(ox, 0, oz, 3.2, Material.ROOTED_DIRT);
        disc(ox, 0, oz, 2, Material.GRASS_BLOCK);
        for (int y = 1; y <= 11; y++) b(ox, y, oz, "oak_log[axis=y]");
        for (int y = 8; y <= 14; y++) for (int x = ox - 4; x <= ox + 4; x++) for (int z = oz - 4; z <= oz + 4; z++)
            if (x > 0 && z > 0 && z < L && Math.hypot(x - ox, z - oz) + Math.abs(y - 11) * 0.8 < 4 && empty(x, y, z) && r.nextInt(5) > 0) b(x, y, z, "oak_leaves[persistent=true]");
        // hammer-beam trusses
        for (int z : new int[]{8, 16, 24, 32}) {
            for (int x = 1; x < L; x++) b(x, H - 1, z, "spruce_log[axis=x]");
            for (int x : new int[]{1, L - 1}) for (int y = H - 4; y < H - 1; y++) b(x == 1 ? 2 : L - 2, y, z, "spruce_log[axis=y]");
            stairs(3, H - 2, z, "spruce", "west", true);
            stairs(L - 3, H - 2, z, "spruce", "east", true);
        }
        for (int[] c : new int[][]{{20, 16}, {20, 28}}) chandelier(c[0], 11, c[1], "spruce", false, false);
        for (int[] g : new int[][]{{8, 11, 20}, {32, 11, 20}, {20, 12, 20}}) glow(g[0], g[1], g[2], 13);
        way(M - 2, 9, M + 2, L - 1);
        creepers(12, "vine");
    }

    // ===== the remaining phases are in TowerRooms2 (kept apart so each file stays readable) =====

    private void ossuary(long seed) {
        TowerRooms2.ossuary(this, pl, r, seed);
    }

    private void floodedNave(long seed) {
        TowerRooms2.floodedNave(this, pl, r, seed);
    }

    private void familyTomb(long seed) {
        TowerRooms2.familyTomb(this, pl, r, seed);
    }

    private void morraSanctum(long seed) {
        TowerRooms2.morraSanctum(this, pl, r, seed);
    }

    private void smeltery(long seed) {
        TowerRooms2.smeltery(this, pl, r, seed);
    }

    private void anvilHall(long seed) {
        TowerRooms2.anvilHall(this, pl, r, seed);
    }

    private void magmaWorks(long seed) {
        TowerRooms2.magmaWorks(this, pl, r, seed);
    }

    private void ignarFoundry(long seed) {
        TowerRooms2.ignarFoundry(this, pl, r, seed);
    }

    private void orrery(long seed) {
        TowerRooms3.orrery(this, pl, r, seed);
    }

    private void library(long seed) {
        TowerRooms3.library(this, pl, r, seed);
    }

    private void geode(long seed) {
        TowerRooms3.geode(this, pl, r, seed);
    }

    private void kaelDome(long seed) {
        TowerRooms3.kaelDome(this, pl, r, seed);
    }

    private void banquet(long seed) {
        TowerRooms3.banquet(this, pl, r, seed);
    }

    private void treasury(long seed) {
        TowerRooms3.treasury(this, pl, r, seed);
    }

    private void gallery(long seed) {
        TowerRooms3.gallery(this, pl, r, seed);
    }

    private void throneRoom(long seed) {
        TowerRooms3.throneRoom(this, pl, r, seed);
    }
}
