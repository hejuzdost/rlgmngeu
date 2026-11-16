package eu.theredline.core;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * The easy course, "Údolí vodopádů": a green valley with a lake, built to be walked through, not just jumped across.
 * Six parts, each its own place, each ending on a gold checkpoint:
 * <ol>
 *   <li>the lake stones: sea stacks of mossy rock rising from the lake, a fallen trunk to balance on;</li>
 *   <li>the giants' wood: giant mushrooms, a ladder up a giant oak, its branches and leaves, a tree house;</li>
 *   <li>the waterfall: ledges up a cliff past a waterfall, a ladder up to the top;</li>
 *   <li>the cherry isles: little floating islands among bigger ones with cherry trees, a shrine gate;</li>
 *   <li>the old aqueduct: the broken top of a stone aqueduct on two tiers of arches, posts, walls, the one long jump;</li>
 *   <li>the windmill: pads round a windmill, a ladder, the gazebo at the top.</li>
 * </ol>
 * Jumps start at one block with room to spare and grow to a three-block jump with a run-up at the end. Nothing is
 * smaller than a single block, and no jump needs more than a plain sprint jump.
 */
final class PkEasy {
    private PkEasy() {}

    static final int WATER = 86;
    static final String[] ROCK = {"stone", "andesite", "stone", "tuff", "cobblestone", "andesite"},
            MOSSY = {"mossy_cobblestone", "stone", "andesite", "moss_block", "mossy_stone_bricks", "stone"},
            TOP = {"grass_block", "grass_block", "grass_block", "moss_block"},
            BRICK = {"stone_bricks", "stone_bricks", "mossy_stone_bricks", "cracked_stone_bricks", "stone_bricks"},
            OLD = {"stone_bricks", "mossy_stone_bricks", "cracked_stone_bricks", "mossy_cobblestone", "cobblestone"},
            LOG = {"oak_log[axis=y]", "oak_wood[axis=y]"};

    private static final List<int[]> falls = new ArrayList<>(); // x, top y, z
    private static final List<int[]> keep = new ArrayList<>(); // x1, z1, x2, z2, ground y: places the land may rise to

    static void build(ParkourCourses k, int x0, int z0) {
        falls.clear();
        keep.clear();
        PkCanvas c = k.c;
        k.hx = 0;
        k.hz = -1;
        ParkourCourses.Pad p;

        // ------------------------------------------------ the start: a terrace on the cliff over the lake
        ParkourCourses.Step st = k.start(x0, ParkourCourses.Y, z0, 5, "polished_andesite", "polished_andesite", "smooth_stone");
        c.set(x0, st.y(), z0, "chiseled_stone_bricks");
        terrace(c, x0, st.y(), z0);

        // ------------------------------------------------ 1. the lake stones
        int[][] lake = {{1, 0, 0, 3, 3}, {1, 0, 1, 3, 2}, {2, 0, -1, 3, 3}, {1, 1, 0, 2, 3}, {2, 0, 2, 3, 3}, {1, 1, -1, 3, 2}, {2, 0, -1, 3, 3}};
        for (int[] h : lake) {
            p = k.hop(h[0], h[1], h[2], h[3], h[4]);
            k.paint(p, TOP);
            k.stack(p, 74, MOSSY, ROCK);
            dressPad(c, p, 0.35);
        }
        // a fallen trunk across to the next stack
        p = k.hop(1, 0, 0, 1, 7);
        k.paint(p, "oak_log[axis=z]");
        trunk(c, p);
        p = k.hop(1, 0, 0, 3, 3);
        k.paint(p, TOP);
        k.stack(p, 74, MOSSY, ROCK);
        dressPad(c, p, 0.3);
        k.checkpoint(3, 1, 0, 4);
        cpLake(k, c);

        // ------------------------------------------------ 2. the giants' wood
        k.turnLeft();
        p = k.hop(2, 0, 0, 3, 3);
        mushroom(c, p, true);
        p = k.hop(1, 1, 1, 3, 3);
        mushroom(c, p, false);
        p = k.hop(1, 1, -1, 3, 3);
        mushroom(c, p, true);
        // up the giant oak
        int ta = k.far() + 2, ts = k.mid();
        k.ladder(1, 0, 7, 3, 3, LOG);
        int deck = k.last.y();
        giantOak(k, c, ta, ts, deck);
        p = k.add(k.rect(ta + 1, ts - 2, ta + 4, ts + 2, deck, "free", false));
        // out along a branch, then over clumps of leaves to the tree house
        p = k.hop(0, 0, 0, 1, 6);
        k.paint(p, "oak_log[axis=" + (k.hx != 0 ? "x" : "z") + "]");
        p = k.hop(1, 0, 1, 2, 2);
        leafPad(k, c, p);
        p = k.hop(1, 0, -1, 3, 2);
        leafPad(k, c, p);
        p = k.hop(2, 0, 0, 3, 3);
        leafPad(k, c, p);
        p = k.hop(1, 1, 1, 2, 2);
        leafPad(k, c, p);
        k.checkpoint(4, 1, -1, 4);
        treeHouse(k, c);

        // ------------------------------------------------ 3. the waterfall cliff
        k.turnRight();
        int cliffStart = k.far() + 3;
        int baseS = k.mid();
        int[][] ledges = {{3, 0, 0, 2, 3}, {1, 1, 0, 2, 2}, {2, 0, 1, 2, 3}, {1, 1, 0, 2, 2}, {1, 1, -1, 2, 2}, {2, 0, 0, 2, 3}, {1, 1, 1, 2, 2}};
        List<ParkourCourses.Pad> ledgePads = new ArrayList<>();
        for (int[] h : ledges) {
            p = k.hop(h[0], h[1], h[2], h[3], h[4]);
            k.paint(p, MOSSY);
            ledgePads.add(p);
        }
        // a narrow way behind the waterfall
        p = k.hop(1, 0, -1, 1, 5);
        k.paint(p, "stone", "andesite", "mossy_cobblestone");
        ledgePads.add(p);
        p = k.hop(1, 1, 0, 2, 2);
        k.paint(p, MOSSY);
        ledgePads.add(p);
        int ladderA = k.far() + 2;
        k.ladder(1, 0, 8, 3, 2, ROCK);
        int topY = k.last.y();
        k.checkpoint(1, 0, 0, 4);
        cliff(k, c, cliffStart, ladderA, baseS, ledgePads, topY);
        cliffTop(k, c);

        // ------------------------------------------------ 4. the cherry isles
        k.turnRight();
        int[][] isles = {{2, 0, 0, 3, 3}, {2, 1, 1, 3, 2}, {2, -1, -1, 2, 3}, {2, 1, 0, 4, 4}, {2, 0, 2, 2, 2}, {2, 1, -1, 3, 3}, {3, -1, 0, 3, 3}, {2, 1, 1, 2, 3}};
        List<ParkourCourses.Pad> islePads = new ArrayList<>();
        for (int[] h : isles) {
            p = k.hop(h[0], h[1], h[2], h[3], h[4]);
            k.paint(p, "grass_block");
            k.taper(p, 4 + h[3] * 2, "dirt", ROCK);
            petals(c, p, 0);
            islePads.add(p);
        }
        k.checkpoint(2, 1, 0, 4);
        cherryIsles(k, c, islePads);

        // ------------------------------------------------ 5. the old aqueduct
        k.turnLeft();
        shrine(k, c);
        aqueduct(k, c);
        k.checkpoint(2, 0, 0, 4);
        watchTower(k, c);

        // ------------------------------------------------ 6. the windmill
        k.turnRight();
        p = k.hop(4, 1, 0, 2, 2);
        k.paint(p, BRICK);
        k.hang(p, 3, OLD);
        windmill(k, c);

        // ------------------------------------------------ the land around it all
        terrain(k, c);
    }

    // ---------------------------------------------------------------- the parts of the way

    /** The terrace at the start: smooth stone with a stone-brick rim, a timber pergola, benches and flowers. */
    private static void terrace(PkCanvas c, int x, int y, int z) {
        for (int dx = -5; dx <= 5; dx++) for (int dz = -2; dz <= 6; dz++) {
            if (Math.abs(dx) <= 2 && dz <= 2) continue;
            boolean rim = Math.abs(dx) == 5 || dz == 6;
            c.set(x + dx, y, z + dz, rim ? "stone_bricks" : (dx + dz) % 2 == 0 ? "polished_andesite" : "smooth_stone");
        }
        // the rim: a low wall with flower boxes, open at the front
        for (int dx = -5; dx <= 5; dx++) {
            c.set(x + dx, y + 1, z + 6, Math.floorMod(dx, 2) == 1 ? "stone_brick_wall" : "spruce_trapdoor[half=top,facing=north,open=false]");
            if (Math.floorMod(dx, 2) == 0) c.set(x + dx, y + 2, z + 6, "flowering_azalea_leaves[persistent=true]");
        }
        for (int dz = -2; dz <= 6; dz++) for (int s : new int[]{-5, 5}) {
            c.set(x + s, y + 1, z + dz, dz % 3 == 0 ? "stone_brick_wall" : "azalea_leaves[persistent=true]");
            if (dz % 3 == 0) c.set(x + s, y + 2, z + dz, "lantern");
        }
        // the pergola: four posts and beams, open at the front, four blocks over the floor
        for (int[] o : new int[][]{{-4, -1}, {4, -1}, {-4, 5}, {4, 5}}) {
            for (int k = 1; k <= 4; k++) c.set(x + o[0], y + k, z + o[1], "stripped_spruce_log[axis=y]");
        }
        for (int dx = -5; dx <= 5; dx++) for (int dz : new int[]{-1, 5}) c.set(x + dx, y + 5, z + dz, "spruce_log[axis=x]");
        for (int dz = 0; dz <= 4; dz++) for (int dx : new int[]{-4, -2, 0, 2, 4}) c.set(x + dx, y + 5, z + dz, "spruce_slab[type=bottom]");
        for (int dz = -1; dz <= 5; dz++) for (int dx = -4; dx <= 4; dx++)
            if (c.empty(x + dx, y + 5, z + dz) && PkCanvas.hash(dx, dz, 3) < 0.45) c.set(x + dx, y + 5, z + dz, "flowering_azalea_leaves[persistent=true]");
        for (int dx : new int[]{-3, 3}) c.set(x + dx, y + 4, z + 1, "lantern[hanging=true]");
        // benches and pots at the back
        for (int dx = -3; dx <= 3; dx++) if (dx != 0) c.set(x + dx, y + 1, z + 5, "spruce_stairs[facing=south,half=bottom]");
        c.set(x - 4, y + 1, z + 3, "potted_red_tulip");
        c.set(x + 4, y + 1, z + 3, "potted_blue_orchid");
        c.set(x - 4, y + 1, z + 1, "barrel[facing=up]");
        c.set(x + 4, y + 1, z + 1, "composter[level=0]");
        // the crag under the terrace: straight down for the first blocks, then flaring out to the lake bottom,
        // moss and grass on its ledges well below (too low to stand on without falling back to the start)
        long seed = 12;
        for (int yy = y - 1; yy >= 74; yy--) {
            int d = y - yy;
            double grow = d < 9 ? 0 : (d - 9) * 0.22;
            for (int dx = -9; dx <= 9; dx++) for (int dz = -5; dz <= 10; dz++) {
                double ex = Math.abs(dx) / (5.5 + grow), ez = (dz < 2 ? (2 - dz) / (4.5 + grow) : (dz - 2) / (4.5 + grow));
                if (ex * ex + ez * ez + (PkCanvas.noise((x + dx) * 0.3, yy * 0.2, seed) - 0.5) * 0.4 > 1) continue;
                if (d < 9 && (dz < -2 || Math.abs(dx) > 5 || dz > 6)) continue;
                c.soft(x + dx, yy, z + dz, PkCanvas.pick(x + dx, yy, z + dz, seed, MOSSY));
            }
        }
    }

    /** Grass and flowers on a pad's top (plants have no collision). */
    private static void dressPad(PkCanvas c, ParkourCourses.Pad p, double amount) {
        for (int x = p.x1(); x <= p.x2(); x++) for (int z = p.z1(); z <= p.z2(); z++) {
            String b = c.get(x, p.y(), z);
            if ("grass_block".equals(b) || "moss_block".equals(b)) c.dress(x, p.y(), z, amount, amount * 0.25);
        }
    }

    /** Moss on the fallen trunk, and the rocks its ends rest on. */
    private static void trunk(PkCanvas c, ParkourCourses.Pad p) {
        for (int x = p.x1(); x <= p.x2(); x++) for (int z = p.z1(); z <= p.z2(); z++)
            if (PkCanvas.hash(x, z, 8) < 0.3) c.soft(x, p.y() + 1, z, "moss_carpet");
        for (int z : new int[]{p.z1(), p.z2()}) for (int k = 1; k <= 9; k++) c.soft(p.x1(), p.y() - k, z, PkCanvas.pick(p.x1(), k, z, 4, MOSSY));
        c.soft(p.x1() + 1, p.y(), (p.z1() + p.z2()) / 2, "oak_log[axis=x]"); // a stub of a branch
        c.soft(p.x1() + 2, p.y() + 1, (p.z1() + p.z2()) / 2, "oak_leaves[persistent=true]");
    }

    /** The checkpoint of the lake: a rim of stone, an island under it with an oak, lamp posts, a dock on the water. */
    private static void cpLake(ParkourCourses k, PkCanvas c) {
        ParkourCourses.Pad p = k.last;
        rim(c, p, "stone_bricks", "mossy_stone_bricks");
        k.stack(new ParkourCourses.Pad(p.x1() - 1, p.z1() - 1, p.x2() + 1, p.z2() + 1, p.y(), false, false, "deco"), 74, MOSSY, ROCK);
        // the island at the foot of the stack, down near the water, with an oak leaning over
        c.island(p.midX() + 6, WATER + 2, p.midZ() + 2, 8, 6, "grass_block", "dirt", ROCK);
        for (int x = p.x1() - 4; x <= p.x2() + 14; x++) for (int z = p.z1() - 6; z <= p.z2() + 10; z++)
            if ("grass_block".equals(c.get(x, WATER + 2, z))) c.dress(x, WATER + 2, z, 0.5, 0.15);
        c.oak(p.x2() + 9, WATER + 3, p.z1() + 3, 7, "oak_log", "oak_leaves");
        lampPost(c, p.x1() - 1, p.y(), p.z2() + 1);
        lampPost(c, p.x2() + 1, p.y(), p.z2() + 1);
        // the dock
        for (int z = p.z2() + 3; z <= p.z2() + 11; z++) for (int x = p.x2() + 11; x <= p.x2() + 12; x++) c.set(x, WATER + 1, z, "spruce_planks");
        for (int z = p.z2() + 3; z <= p.z2() + 11; z += 4) for (int y = WATER - 4; y <= WATER + 1; y++) c.set(p.x2() + 13, y, z, "spruce_log[axis=y]");
        c.set(p.x2() + 13, WATER + 2, p.z2() + 11, "lantern");
        c.set(p.x2() + 12, WATER + 2, p.z2() + 10, "barrel[facing=up]");
    }

    /** A ring of stone round a checkpoint, on its level. */
    private static void rim(PkCanvas c, ParkourCourses.Pad p, String... m) {
        for (int x = p.x1() - 1; x <= p.x2() + 1; x++) for (int z = p.z1() - 1; z <= p.z2() + 1; z++)
            if (x < p.x1() || x > p.x2() || z < p.z1() || z > p.z2()) c.set(x, p.y(), z, PkCanvas.pick(x, p.y(), z, 6, m));
    }

    private static void lampPost(PkCanvas c, int x, int y, int z) {
        c.set(x, y + 1, z, "stone_brick_wall");
        c.set(x, y + 2, z, "spruce_fence");
        c.set(x, y + 3, z, "lantern");
    }

    /** A giant mushroom under a pad: the cap is the pad, the skirt hangs below it, a pale stem down into the ground. */
    private static void mushroom(PkCanvas c, ParkourCourses.Pad p, boolean red) {
        String cap = red ? "red_mushroom_block" : "brown_mushroom_block";
        for (int x = p.x1(); x <= p.x2(); x++) for (int z = p.z1(); z <= p.z2(); z++) c.set(x, p.y(), z, red && (x * 3 + z) % 5 == 0 ? "mushroom_stem" : cap);
        // the cap is thick, its rim rolled under (inside the pad, so it adds nothing to land on)
        for (int x = p.x1(); x <= p.x2(); x++) for (int z = p.z1(); z <= p.z2(); z++) {
            boolean ring = x == p.x1() || x == p.x2() || z == p.z1() || z == p.z2();
            c.soft(x, p.y() - 1, z, cap);
            if (ring && red) c.soft(x, p.y() - 2, z, cap);
        }
        int sx = (p.x1() + p.x2()) / 2, sz = (p.z1() + p.z2()) / 2;
        for (int y = p.y() - 2; y > 70; y--) {
            c.soft(sx, y, sz, "mushroom_stem");
            if (y < p.y() - 10) c.soft(sx + 1, y, sz, "mushroom_stem");
        }
    }

    /**
     * A giant oak whose trunk is the ladder wall: flared roots, a thick trunk, the deck on top and a crown far above
     * it. {@code ta, ts}: the ladder's row and column along the heading.
     */
    private static void giantOak(ParkourCourses k, PkCanvas c, int ta, int ts, int deck) {
        int tx = k.wx(ta + 2, ts), tz = k.wz(ta + 2, ts);
        for (int y = 72; y < deck; y++) {
            double rad = 2.6 + (y < 92 ? (92 - y) * 0.13 : 0);
            int R = (int) Math.ceil(rad);
            for (int dx = -R; dx <= R; dx++) for (int dz = -R; dz <= R; dz++) {
                if (Math.hypot(dx, dz) > rad) continue;
                c.soft(tx + dx, y, tz + dz, PkCanvas.hash3(dx, y, dz, 4) < 0.08 ? "moss_block" : "oak_wood[axis=y]");
            }
        }
        // the deck: planks over the trunk, from the ladder's wall to the branch
        for (int a = ta + 1; a <= ta + 4; a++) for (int s = ts - 2; s <= ts + 2; s++) c.set(k.wx(a, s), deck, k.wz(a, s), "spruce_planks");
        for (int a = ta + 1; a <= ta + 4; a++) for (int s : new int[]{ts - 2, ts + 2}) c.set(k.wx(a, s), deck, k.wz(a, s), "stripped_oak_log[axis=" + (k.hx != 0 ? "x" : "z") + "]");
        // the railing on the sides, a lantern on each corner post
        for (int a = ta + 1; a <= ta + 4; a++) for (int s : new int[]{ts - 3, ts + 3}) {
            c.set(k.wx(a, s), deck, k.wz(a, s), "oak_planks");
            c.set(k.wx(a, s), deck + 1, k.wz(a, s), "oak_fence");
            if (a == ta + 1 || a == ta + 4) c.set(k.wx(a, s), deck + 2, k.wz(a, s), "lantern");
        }
        // the trunk goes on up through the middle, limbs to the crown, high over the deck
        int crownY = deck + 9;
        for (int y = deck + 1; y <= crownY; y++) {
            c.set(tx, y, tz, "oak_log[axis=y]");
            if (y >= deck + 4) for (int[] d : new int[][]{{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) c.set(tx + d[0], y, tz + d[1], "oak_log[axis=y]");
        }
        for (double a = 0.4; a < Math.PI * 2; a += Math.PI * 2 / 5) {
            double ex = tx + Math.cos(a) * 6.5, ez = tz + Math.sin(a) * 6.5;
            c.branch(tx + Math.cos(a) * 1.5, deck + 5, tz + Math.sin(a) * 1.5, ex, crownY, ez, "oak_log");
            c.blob(ex, crownY + 2, ez, 4.5, 3, 4.5, 0.3, "oak_leaves[persistent=true]");
        }
        c.blob(tx + 0.5, crownY + 4, tz + 0.5, 7.5, 4, 7.5, 0.25, "oak_leaves[persistent=true]");
        // spore blossoms under the crown (nothing to climb)
        for (int i = 0; i < 14; i++) {
            int x = tx - 7 + (int) (PkCanvas.hash(i, 3, 9) * 15), z = tz - 7 + (int) (PkCanvas.hash(3, i, 9) * 15);
            for (int y = crownY + 2; y > deck + 4; y--) if (!c.empty(x, y, z)) {
                if (c.get(x, y, z).startsWith("oak_leaves")) c.soft(x, y - 1, z, "spore_blossom");
                break;
            }
        }
    }

    /** A clump of leaves to land on, on a crooked twig from below. */
    private static void leafPad(ParkourCourses k, PkCanvas c, ParkourCourses.Pad p) {
        k.paint(p, "oak_leaves[persistent=true]", "oak_leaves[persistent=true]", "flowering_azalea_leaves[persistent=true]");
        for (int x = p.x1(); x <= p.x2(); x++) for (int z = p.z1(); z <= p.z2(); z++) c.soft(x, p.y() - 1, z, "oak_leaves[persistent=true]");
        int mx = (p.x1() + p.x2()) / 2, mz = (p.z1() + p.z2()) / 2;
        c.set(mx, p.y() - 1, mz, "oak_log[axis=y]");
        c.branch(mx + 0.5, p.y() - 2, mz + 0.5, mx + 0.5 - k.hx * 3, p.y() - 10, mz + 0.5 - k.hz * 3, "oak_log");
    }

    /** The tree house round the second checkpoint: plank walls in a log frame, windows, doorways both ways, a roof. */
    private static void treeHouse(ParkourCourses k, PkCanvas c) {
        ParkourCourses.Pad p = k.last;
        int x1 = p.x1() - 2, x2 = p.x2() + 2, z1 = p.z1() - 2, z2 = p.z2() + 2, y = p.y();
        for (int x = x1; x <= x2; x++) for (int z = z1; z <= z2; z++) {
            boolean wall = x == x1 || x == x2 || z == z1 || z == z2;
            if (!"gold_block".equals(c.get(x, y, z))) c.set(x, y, z, wall ? "stripped_spruce_log[axis=y]" : "spruce_planks");
            if (!wall) continue;
            boolean corner = (x == x1 || x == x2) && (z == z1 || z == z2);
            for (int h = 1; h <= 4; h++)
                c.set(x, y + h, z, corner ? "spruce_log[axis=y]" : h == 4 ? "stripped_spruce_log[axis=" + (x == x1 || x == x2 ? "z" : "x") + "]" : "spruce_planks");
        }
        // doorways: in from the east (the way you came), out to the north; windows on the other walls
        for (int h = 1; h <= 3; h++) {
            for (int z = p.z1(); z <= p.z2(); z++) c.clear(x2, y + h, z);
            for (int x = p.x1(); x <= p.x2(); x++) c.clear(x, y + h, z1);
        }
        for (int h = 2; h <= 3; h++) {
            c.set(x1, y + h, p.z1() + 1, "glass_pane");
            c.set(x1, y + h, p.z2() - 1, "glass_pane");
            c.set(p.x1() + 1, y + h, z2, "glass_pane");
            c.set(p.x2() - 1, y + h, z2, "glass_pane");
        }
        c.set(x1 + 1, y + 1, z2 - 1, "barrel[facing=up]");
        c.set(x1 + 1, y + 2, z2 - 1, "potted_fern");
        c.set(x2 - 1, y + 1, z2 - 1, "crafting_table");
        c.set((x1 + x2) / 2, y + 4, (z1 + z2) / 2, "lantern[hanging=true]");
        c.roof(x1, z1, x2, z2, y + 5, true, "spruce", "spruce_planks");
        // the tree it is built in
        int tx = (x1 + x2) / 2, tz = (z1 + z2) / 2;
        for (int yy = 72; yy < y; yy++) for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++)
            if (Math.abs(dx) + Math.abs(dz) < 2 || yy < 94) c.soft(tx + dx, yy, tz + dz, "oak_log[axis=y]");
        for (int s : new int[]{-1, 1}) c.branch(tx + 0.5, y - 7, tz + 0.5, tx + 0.5 + s * 4, y - 1, tz + 0.5 + s * 3, "oak_log");
        c.branch(tx + 0.5, y + 7, tz + 0.5, tx + 0.5, y + 12, tz + 0.5, "oak_log");
        for (int x = x1; x <= x2; x++) c.set(x, y + 7, tz, "oak_log[axis=x]");
        c.blob(tx + 0.5, y + 13, tz + 0.5, 6.5, 3.5, 6.5, 0.3, "oak_leaves[persistent=true]");
        // a little balcony on the west side with a rail
        for (int z = z1 + 1; z < z2; z++) {
            c.set(x1 - 1, y, z, "spruce_slab[type=top]");
            c.set(x1 - 2, y, z, "spruce_slab[type=top]");
            c.set(x1 - 2, y + 1, z, "spruce_fence");
        }
    }

    /**
     * The cliff the third part climbs: rock from the valley up past the top, to the left of the ledges, its face
     * right behind them, and a waterfall pouring past them from an overhang high above.
     */
    private static void cliff(ParkourCourses k, PkCanvas c, int a0, int ladderA, int baseS, List<ParkourCourses.Pad> ledges, int topY) {
        long seed = 991;
        int a1 = ladderA + 12;
        for (int a = a0; a <= a1; a++) {
            // the face follows the ledges: right behind their left edge
            int faceS = baseS - 3;
            for (ParkourCourses.Pad p : ledges) {
                int pa1 = Math.min(k.along(p.x1(), p.z1()), k.along(p.x2(), p.z2())), pa2 = Math.max(k.along(p.x1(), p.z1()), k.along(p.x2(), p.z2()));
                if (a >= pa1 - 2 && a <= pa2 + 2) faceS = Math.min(faceS, Math.min(k.lat(p.x1(), p.z1()), k.lat(p.x2(), p.z2())) - 1);
            }
            // the cliff is a ridge with an uneven back, rounded off at its ends
            int ends = Math.min(a - a0, a1 - a);
            int back = Math.min(10 + (int) (PkCanvas.fbm(a * 0.06, 3, seed + 1, 2) * 18), 6 + ends * 2);
            for (int s = faceS - back; s <= faceS; s++) {
                int wx = k.wx(a, s), wz = k.wz(a, s);
                double rough = PkCanvas.noise(a * 0.3, s * 0.3, seed);
                // higher than the ledges all along, level with the checkpoint at the top end, falling away behind
                int top = a >= ladderA - 1 ? topY + (s < faceS - 6 ? (int) (PkCanvas.fbm(a * 0.07, s * 0.07, seed, 3) * 6) : 0)
                        : topY + 3 + (int) (PkCanvas.fbm(a * 0.08, s * 0.08, seed, 3) * 9);
                top -= (int) (Math.max(0, faceS - s - 7) * 1.4 + Math.max(0, s - (faceS - back) < 3 ? 3 - (s - (faceS - back)) : 0) * 3);
                if (s == faceS - back && rough > 0.5) continue;
                for (int y = 70; y <= top; y++) {
                    // the face is never flat: upright ribs and grooves (no ledges to climb on) and an overhang at
                    // its foot; where a ledge stands out, the face is right behind it
                    int recess = (ledgeAt(k, ledges, a) ? 0 : (int) (PkCanvas.fbm(a * 0.35, 7, seed + 5, 2) * 5) - 1) + (y < 100 ? (100 - y) / 5 : 0);
                    if (s > faceS - recess) continue;
                    String b = PkCanvas.pick(wx, y, wz, seed, ROCK);
                    if (y == top) b = s < faceS - 1 ? "grass_block" : "mossy_cobblestone";
                    else if (y > top - 3 && s < faceS - 1) b = "dirt";
                    else if (PkCanvas.noise(wx * 0.2, y * 0.25, seed + wz) < 0.2) b = "mossy_cobblestone";
                    else if ((y + (int) (rough * 3)) % 7 == 0) b = "tuff";
                    c.soft(wx, y, wz, b);
                }
                if (s < faceS - 1) c.dress(wx, top, wz, 0.4, 0.1);
                // glow lichen and moss on the face (nothing to climb)
            }
        }
        // spruces on the back of the ridge
        for (int i = 0; i < 40; i++) {
            int a = a0 + 3 + (int) (PkCanvas.hash(i, 1, seed) * (a1 - a0 - 6)), s = baseS - 12 - (int) (PkCanvas.hash(1, i, seed) * 16);
            int wx = k.wx(a, s), wz = k.wz(a, s), t = c.top(wx, wz);
            if ("grass_block".equals(c.get(wx, t, wz)) && t < topY - 2) c.spruce(wx, t + 1, wz, 6 + (int) (PkCanvas.hash(i, i, seed) * 6));
        }
        // the overhang the waterfall pours from, high above the narrow way
        ParkourCourses.Pad mid = ledges.get(ledges.size() - 2);
        int ma = (k.along(mid.x1(), mid.z1()) + k.along(mid.x2(), mid.z2())) / 2;
        int ms = Math.max(k.lat(mid.x1(), mid.z1()), k.lat(mid.x2(), mid.z2())) + 3;
        int lipY = topY + 6;
        for (int a = ma - 4; a <= ma + 4; a++) for (int s = ms - 10; s <= ms + 1; s++) {
            int depth = 2 + (int) (PkCanvas.hash(a, s, 4) * 2);
            for (int y = lipY - depth; y <= lipY + 1; y++) c.set(k.wx(a, s), y, k.wz(a, s), PkCanvas.pick(a, y, s, 5, ROCK));
        }
        for (int a = ma - 1; a <= ma; a++) {
            for (int s = ms - 10; s <= ms + 1; s++) c.set(k.wx(a, s), lipY + 1, k.wz(a, s), "water");
            falls.add(new int[]{k.wx(a, ms + 2), lipY + 1, k.wz(a, ms + 2)});
        }
        for (int a = ma - 2; a <= ma + 1; a++) c.set(k.wx(a, ms + 2), lipY, k.wz(a, ms + 2), "mossy_cobblestone");
        // each ledge is a rock standing out of the face: under it, and back into the face a little lower down
        for (ParkourCourses.Pad p : ledges) {
            for (int x = p.x1(); x <= p.x2(); x++) for (int z = p.z1(); z <= p.z2(); z++)
                for (int d = 1; d <= 3; d++) c.soft(x, p.y() - d, z, PkCanvas.pick(x, p.y() - d, z, 6, ROCK));
        }
        // lichen and moss on the face (nothing to climb)
        for (int a = a0; a <= a1; a++) for (int y = 92; y < topY; y++) for (int s = baseS + 1; s > baseS - 12; s--) {
            int wx = k.wx(a, s), wz = k.wz(a, s);
            if (!c.empty(wx, y, wz)) {
                int ox = k.wx(a, s + 1), oz = k.wz(a, s + 1);
                if (c.empty(ox, y, oz) && PkCanvas.hash3(wx, y, wz, 7) < 0.025) c.set(ox, y, oz, "glow_lichen[" + leftSide(k) + "=true]");
                break;
            }
        }
    }

    private static boolean ledgeAt(ParkourCourses k, List<ParkourCourses.Pad> ledges, int a) {
        for (ParkourCourses.Pad p : ledges) {
            int pa1 = Math.min(k.along(p.x1(), p.z1()), k.along(p.x2(), p.z2())), pa2 = Math.max(k.along(p.x1(), p.z1()), k.along(p.x2(), p.z2()));
            if (a >= pa1 - 1 && a <= pa2 + 1) return true;
        }
        return false;
    }

    private static String leftSide(ParkourCourses k) {
        int fx = k.hz, fz = -k.hx; // the left of the heading
        return ParkourCourses.facing(fx, fz);
    }

    /** The top of the cliff round the third checkpoint: a stone floor, lanterns on posts, spruces and a birch. */
    private static void cliffTop(ParkourCourses k, PkCanvas c) {
        ParkourCourses.Pad p = k.last;
        rim(c, p, "stone_bricks", "mossy_stone_bricks", "cracked_stone_bricks");
        for (int x = p.x1() - 1; x <= p.x2() + 1; x++) for (int z = p.z1() - 1; z <= p.z2() + 1; z++) {
            for (int h = 1; h <= 4; h++) if (!c.empty(x, p.y() + h, z) && !c.get(x, p.y() + h, z).startsWith("ladder")) c.clear(x, p.y() + h, z);
            for (int d = 1; d <= 4; d++) c.soft(x, p.y() - d, z, "stone");
        }
        int[][] corners = {{p.x1() - 1, p.z1() - 1}, {p.x2() + 1, p.z1() - 1}, {p.x1() - 1, p.z2() + 1}, {p.x2() + 1, p.z2() + 1}};
        for (int[] o : corners) lampPost(c, o[0], p.y(), o[1]);
        int lx = k.hz, lz = -k.hx; // to the left, on the cliff
        int cx = (p.x1() + p.x2()) / 2, cz = (p.z1() + p.z2()) / 2;
        c.spruce(cx + lx * 7, c.top(cx + lx * 7, cz + lz * 7) + 1, cz + lz * 7, 10);
        c.spruce(cx + lx * 10 + k.hx * 4, c.top(cx + lx * 10 + k.hx * 4, cz + lz * 10 + k.hz * 4) + 1, cz + lz * 10 + k.hz * 4, 12);
        c.birch(cx + lx * 6 - k.hx * 6, c.top(cx + lx * 6 - k.hx * 6, cz + lz * 6 - k.hz * 6) + 1, cz + lz * 6 - k.hz * 6, 7);
    }

    private static void petals(PkCanvas c, ParkourCourses.Pad p, int margin) {
        for (int x = p.x1() - margin; x <= p.x2() + margin; x++) for (int z = p.z1() - margin; z <= p.z2() + margin; z++) {
            int y = p.y();
            if ("grass_block".equals(c.get(x, y, z)) && c.empty(x, y + 1, z)) {
                double v = PkCanvas.hash(x, z, 12);
                if (v < 0.45) c.set(x, y + 1, z, "pink_petals[flower_amount=" + (1 + (int) (PkCanvas.hash(z, x, 3) * 4)) + ",facing=north]");
                else if (v < 0.6) c.set(x, y + 1, z, "short_grass");
            }
        }
    }

    /**
     * The bigger islands round the cherry isles: well off the way (too far to jump to), higher and lower, with
     * cherry trees, flowers and water running off their edges.
     */
    private static void cherryIsles(ParkourCourses k, PkCanvas c, List<ParkourCourses.Pad> path) {
        Random r = new Random(77);
        // all to the south, but the first: the aqueduct goes on north of the shrine
        int[][] spots = {{0, -17, 4, 8}, {2, 17, -4, 8}, {4, 19, 7, 10}, {6, 16, -7, 7}, {7, 30, 2, 9}};
        for (int[] sp : spots) {
            ParkourCourses.Pad p = path.get(sp[0]);
            double ax = p.midX(), az = p.midZ();
            double cx = ax + (-k.hz) * sp[1], cz = az + k.hx * sp[1];
            int top = p.y() + sp[2];
            c.island(cx, top, cz, sp[3], sp[3] * 1.6, "grass_block", "dirt", ROCK);
            for (int x = (int) cx - sp[3]; x <= cx + sp[3]; x++) for (int z = (int) cz - sp[3]; z <= cz + sp[3]; z++)
                for (int y = top; y <= top + 2; y++) if ("grass_block".equals(c.get(x, y, z)) && c.empty(x, y + 1, z)) {
                    double v = r.nextDouble();
                    if (v < 0.3) c.set(x, y + 1, z, "pink_petals[flower_amount=" + (1 + r.nextInt(4)) + ",facing=" + (r.nextBoolean() ? "east" : "south") + "]");
                    else if (v < 0.5) c.set(x, y + 1, z, "short_grass");
                    else if (v < 0.54) c.set(x, y + 1, z, PkCanvas.FLOWERS[r.nextInt(PkCanvas.FLOWERS.length)]);
                }
            c.cherry((int) cx, top + 1, (int) cz, 6 + r.nextInt(3));
            if (sp[3] >= 8) c.cherry((int) cx + 3, top + 1, (int) cz - 3, 5);
            // a spring: water over the island's edge
            int fx = (int) Math.round(cx + (cx > ax ? -1 : 1) * 0.0 + (sp[1] > 0 ? 1 : -1) * (-k.hz) * (sp[3] - 1));
            int fz = (int) Math.round(cz + (sp[1] > 0 ? 1 : -1) * k.hx * (sp[3] - 1));
            int g = c.top(fx, fz);
            if (g > top - 3 && sp[3] >= 8) {
                c.set(fx, g, fz, "water");
                int ox = (sp[1] > 0 ? 1 : -1) * (-k.hz), oz = (sp[1] > 0 ? 1 : -1) * k.hx;
                for (int d = 1; d <= 3; d++) if (c.empty(fx + ox * d, g, fz + oz * d)) {
                    falls.add(new int[]{fx + ox * d, g, fz + oz * d});
                    break;
                }
            }
        }
    }

    /** The shrine round the fourth checkpoint: a floating rock under it, a red gate over the way on, stone lanterns. */
    private static void shrine(ParkourCourses k, PkCanvas c) {
        ParkourCourses.Pad p = k.last;
        rim(c, p, "packed_mud", "mud_bricks", "packed_mud");
        ParkourCourses.Pad wide = new ParkourCourses.Pad(p.x1() - 1, p.z1() - 1, p.x2() + 1, p.z2() + 1, p.y(), false, false, "deco");
        k.taper(wide, 16, "dirt", ROCK);
        // the gate (a torii): posts beside the way, the beams high over it
        int a = k.far() - 1, s1 = k.mid() - 3, s2 = k.mid() + 3, y = p.y();
        for (int s : new int[]{s1, s2}) {
            for (int h = -3; h <= 5; h++) c.set(k.wx(a, s), y + h, k.wz(a, s), "mangrove_log[axis=y]");
            c.set(k.wx(a, s), y - 4, k.wz(a, s), "hanging_roots");
        }
        for (int s = s1 - 1; s <= s2 + 1; s++) {
            if (s != s1 - 1 && s != s2 + 1) c.set(k.wx(a, s), y + 5, k.wz(a, s), "mangrove_planks");
            c.set(k.wx(a, s), y + 7, k.wz(a, s), s == s1 - 1 || s == s2 + 1 ? "dark_oak_slab[type=bottom]" : "dark_oak_planks");
        }
        for (int s : new int[]{s1, s2}) for (int h = 6; h <= 7; h++) c.set(k.wx(a, s), y + h, k.wz(a, s), "mangrove_log[axis=y]");
        c.set(k.wx(a, k.mid()), y + 6, k.wz(a, k.mid()), "mangrove_planks");
        c.set(k.wx(a, k.mid()), y + 4, k.wz(a, k.mid()), "lantern[hanging=true]");
        // stone lanterns on the rim's back corners
        for (int s : new int[]{k.mid() - 3, k.mid() + 3}) {
            int x = k.wx(k.near(), s), z = k.wz(k.near(), s);
            c.set(x, y - 1, z, "stone_bricks");
            c.set(x, y, z, "stone_bricks");
            c.set(x, y + 1, z, "stone_brick_wall");
            c.set(x, y + 2, z, "lantern");
            c.set(x, y + 3, z, "stone_brick_slab[type=bottom]");
        }
    }

    /**
     * The aqueduct: a stone bridge on two tiers of arches across the valley. Only bits of its channel still stand:
     * stretches to walk, a lone pillar, the low walls to hop along, and at the end a run-up and the course's one
     * long jump.
     */
    private static void aqueduct(ParkourCourses k, PkCanvas c) {
        ParkourCourses.Pad p;
        int a0 = k.far() + 1, s0 = k.mid(), y = k.last.y();
        List<ParkourCourses.Pad> top = new ArrayList<>();
        p = k.hop(2, 0, 0, 3, 5);
        top.add(p);
        p = k.hop(2, 0, 0, 3, 4);
        top.add(p);
        p = k.hop(1, 1, 0, 3, 2);
        top.add(p);
        p = k.hop(2, 0, 0, 3, 3);
        top.add(p);
        for (ParkourCourses.Pad t : top) k.paint(t, OLD);
        // a lone pillar or two, then the low walls of the channel
        p = k.hop(2, 0, -1, 1, 1);
        k.paint(p, "chiseled_stone_bricks");
        top.add(p);
        p = k.hop(2, 0, 1, 1, 1);
        k.paint(p, "chiseled_stone_bricks");
        top.add(p);
        p = k.hop(1, 0, 0, 3, 2);
        k.paint(p, OLD);
        top.add(p);
        p = k.hop(1, 0, -1, 1, 3);
        k.paint(p, "stone_brick_wall");
        top.add(p);
        p = k.hop(1, 0, 1, 1, 3);
        k.paint(p, "mossy_stone_brick_wall");
        top.add(p);
        p = k.hop(1, 0, -1, 3, 2);
        k.paint(p, OLD);
        top.add(p);
        // the run-up: white and grey stripes, then three blocks over the gap
        p = k.hop(0, 0, 0, 3, 5);
        for (int x = p.x1(); x <= p.x2(); x++) for (int z = p.z1(); z <= p.z2(); z++)
            c.set(x, p.y(), z, Math.floorMod(k.along(x, z), 2) == 0 ? "smooth_stone" : "polished_diorite");
        top.add(p);
        p = k.hop(3, 0, 0, 3, 3);
        k.paint(p, OLD);
        top.add(p);
        int a1 = k.far() + 3;
        int sMin = s0 - 3, sMax = s0 + 3;
        // under each pad, stone down to the bridge's deck six blocks below
        for (ParkourCourses.Pad t : top)
            for (int x = t.x1(); x <= t.x2(); x++) for (int z = t.z1(); z <= t.z2(); z++)
                for (int d = 1; d <= 6; d++) c.soft(x, t.y() - d, z, PkCanvas.pick(x, t.y() - d, z, 8, OLD));
        // the bridge: a deck six under the way, arches under it, a second tier of arches, piers down into the valley
        int deck = y - 7, tier = deck - 17;
        for (int a = a0 - 2; a <= a1; a++) {
            int pier = Math.floorMod(a - a0, 10);
            double t = (pier - 5.5) / 4.0;
            int arch = pier <= 1 ? 99 : (int) Math.round((1 - Math.sqrt(Math.max(0, 1 - t * t))) * 5);
            for (int s = sMin + 1; s <= sMax - 1; s++) {
                int x = k.wx(a, s), z = k.wz(a, s);
                for (int yy = 70; yy <= deck; yy++) {
                    // between the piers: the spandrel over each arch (higher in the middle of the span), open below
                    boolean solid = pier <= 1 || (yy > tier ? yy > deck - 3 - arch : yy > tier - 3 - arch);
                    if (!solid) continue;
                    boolean face = s == sMin + 1 || s == sMax - 1;
                    c.soft(x, yy, z, yy == deck && face ? "stone_brick_slab[type=top]" : PkCanvas.pick(x, yy, z, 4, OLD));
                }
            }
            // a cornice under the deck, lanterns on the pier heads
            if (pier == 0) for (int s : new int[]{sMin, sMax}) {
                c.set(k.wx(a, s), deck - 1, k.wz(a, s), "stone_bricks");
                c.set(k.wx(a, s), deck - 2, k.wz(a, s), "lantern[hanging=true]");
            }
        }
        // the deck between the remains of the channel: rubble and moss, broken through where the top fell in
        for (int a = a0 - 2; a <= a1; a++) for (int s = sMin + 1; s <= sMax - 1; s++) {
            int x = k.wx(a, s), z = k.wz(a, s);
            if (!c.empty(x, deck + 1, z)) continue;
            double v = PkCanvas.hash(x, z, 22);
            if (v < 0.25) c.set(x, deck + 1, z, "mossy_cobblestone");
            else if (v < 0.45) c.set(x, deck + 1, z, "moss_carpet");
            else if (v < 0.5) c.set(x, deck + 1, z, "short_grass");
        }
        for (int i = 1; i < top.size(); i++) {
            ParkourCourses.Pad prev = top.get(i - 1), cur = top.get(i);
            int g1 = Math.max(k.along(prev.x1(), prev.z1()), k.along(prev.x2(), prev.z2())) + 1;
            int g2 = Math.min(k.along(cur.x1(), cur.z1()), k.along(cur.x2(), cur.z2())) - 1;
            if (g2 - g1 < 1) continue;
            for (int a = g1; a <= g2; a++) for (int s = s0 - 1; s <= s0 + 1; s++) for (int yy = deck - 2; yy <= deck + 1; yy++)
                c.clear(k.wx(a, s), yy, k.wz(a, s));
        }
        // moss and lichen down the faces
        for (int a = a0 - 2; a <= a1; a++) for (int s : new int[]{sMin, sMax}) for (int yy = 80; yy < deck; yy++) {
            int x = k.wx(a, s), z = k.wz(a, s);
            int inX = k.wx(a, s < s0 ? s + 1 : s - 1), inZ = k.wz(a, s < s0 ? s + 1 : s - 1);
            if (c.empty(x, yy, z) && !c.empty(inX, yy, inZ) && PkCanvas.hash3(x, yy, z, 3) < 0.07)
                c.set(x, yy, z, "glow_lichen[" + ParkourCourses.facing(inX - x, inZ - z) + "=true]");
        }
    }

    /** The ruined watch tower the aqueduct ends at: round, roofless, its wall broken, the checkpoint on its floor. */
    private static void watchTower(ParkourCourses k, PkCanvas c) {
        ParkourCourses.Pad p = k.last;
        double cx = p.midX(), cz = p.midZ();
        int y = p.y();
        for (int x = p.x1() - 5; x <= p.x2() + 5; x++) for (int z = p.z1() - 5; z <= p.z2() + 5; z++) {
            double d = Math.hypot(x + 0.5 - cx, z + 0.5 - cz);
            if (d > 5.2) continue;
            boolean inPad = x >= p.x1() && x <= p.x2() && z >= p.z1() && z <= p.z2();
            for (int yy = 74; yy < y; yy++) c.soft(x, yy, z, PkCanvas.pick(x, yy, z, 6, OLD));
            if (!inPad) c.set(x, y, z, d > 4.2 ? "stone_bricks" : "polished_andesite");
            if (d > 4.2) {
                int h = 2 + (int) (PkCanvas.noise(x * 0.4, z * 0.4, 21) * 8);
                for (int yy = y + 1; yy <= y + h; yy++) c.set(x, yy, z, PkCanvas.pick(x, yy, z, 6, OLD));
                if (PkCanvas.hash(x, z, 23) < 0.3) c.set(x, y + h + 1, z, "moss_carpet");
            }
        }
        // openings: the way in (behind) and the way on (to the right, after the turn)
        int icx = (int) Math.floor(cx), icz = (int) Math.floor(cz);
        for (int d = 0; d <= 7; d++) for (int t = -2; t <= 2; t++) for (int h = 1; h <= 10; h++) {
            c.clear(icx - k.hx * d + (-k.hz) * t, y + h, icz - k.hz * d + k.hx * t);
            c.clear(icx + (-k.hz) * d + k.hx * t, y + h, icz + k.hx * d + k.hz * t);
        }
        c.set(icx - 3, y + 1, icz - 3, "lantern");
        c.set(icx + 3, y + 1, icz + 3, "lantern");
    }

    /**
     * The windmill: a stone mill on a rocky hill, a timber cap and sails; pads wind round it, a ladder climbs to the
     * gallery and the finish is a gazebo with a copper roof beyond.
     */
    private static void windmill(ParkourCourses k, PkCanvas c) {
        ParkourCourses.Pad p;
        // round the mill: a pad every 36 degrees, a block up each
        int[] mid = k.around(6, 9, 36, 1, 2, false, "jump", BRICK);
        int mx = mid[0], mz = mid[1];
        for (ParkourCourses.Pad q : k.pads.subList(k.pads.size() - 9, k.pads.size())) k.hang(q, 3, OLD);
        int yTop = k.last.y();
        long seed = 31;
        // the hill under it
        c.island(mx + 0.5, 96, mz + 0.5, 10, 26, "grass_block", "dirt", ROCK);
        keep.add(new int[]{mx - 14, mz - 14, mx + 14, mz + 14, 95});
        // the mill: a stone tower, a timber top storey
        for (int y = 90; y <= yTop + 14; y++) {
            double rad = 3.5 + Math.max(0, yTop - 10 - y) * 0.05;
            int R = (int) Math.ceil(rad);
            for (int dx = -R; dx <= R; dx++) for (int dz = -R; dz <= R; dz++) {
                double d = Math.hypot(dx, dz);
                if (d > rad) continue;
                String b = y > yTop + 1 ? (d > rad - 1 ? ((y % 4 == 0 || Math.abs(dx) == 0 || Math.abs(dz) == 0) ? "stripped_spruce_log[axis=y]" : "white_terracotta") : "spruce_planks")
                        : PkCanvas.pick(mx + dx, y, mz + dz, seed, "stone_bricks", "stone_bricks", "cobblestone", "andesite", "mossy_stone_bricks");
                c.soft(mx + dx, y, mz + dz, b);
            }
            if (y % 7 == 3 && y < yTop) {
                c.set(mx + 3, y, mz, "spruce_trapdoor[facing=east,half=bottom,open=true]");
                c.set(mx - 3, y, mz, "spruce_trapdoor[facing=west,half=bottom,open=true]");
            }
        }
        // the cap: a cone of dark planks
        for (int h = 0; h <= 4; h++) {
            double rad = 4.4 - h;
            for (int dx = -5; dx <= 5; dx++) for (int dz = -5; dz <= 5; dz++)
                if (Math.hypot(dx, dz) <= rad) c.set(mx + dx, yTop + 15 + h, mz + dz, "dark_oak_planks");
        }
        c.set(mx, yTop + 20, mz, "lightning_rod[facing=up]");
        // the sails: four arms on an axle, on the side away from the way on, all of them above the pads
        int sx = -k.hx, sz = -k.hz;
        String axle = "spruce_log[axis=" + (sx != 0 ? "x" : "z") + "]";
        int hubY = yTop + 12;
        for (int d = 3; d <= 6; d++) c.set(mx + sx * d, hubY, mz + sz * d, axle);
        int hubX = mx + sx * 6, hubZ = mz + sz * 6;
        for (int[] d : new int[][]{{1, 1}, {1, -1}, {-1, 1}, {-1, -1}}) {
            for (int i = 1; i <= 9; i++) {
                int ox = sz != 0 ? d[0] * i : 0, oz = sx != 0 ? d[0] * i : 0, oy = d[1] * i;
                c.set(hubX + ox, hubY + oy, hubZ + oz, "stripped_spruce_log[axis=y]");
                if (i > 2) for (int w = 1; w <= 2; w++) {
                    int px = sz != 0 ? -d[0] * w : 0, pz = sx != 0 ? -d[0] * w : 0;
                    c.set(hubX + ox + px, hubY + oy, hubZ + oz + pz, i % 3 == 0 ? "spruce_planks" : "white_wool");
                }
            }
        }
        // a ladder up a stone stump to the gallery, the gallery, the finish beyond
        p = k.hop(1, 0, 0, 2, 2);
        k.paint(p, BRICK);
        k.hang(p, 3, OLD);
        k.ladder(1, 0, 4, 2, 2, new String[]{"stone_bricks", "cobblestone", "mossy_stone_bricks"});
        p = k.hop(2, 1, 0, 2, 2);
        k.paint(p, "spruce_planks");
        k.hang(p, 2, "stripped_spruce_log[axis=y]");
        ParkourCourses.Step fin = k.finish(2, 1, 0, 7);
        ParkourCourses.Pad f = k.last;
        ParkourCourses.Pad wide = new ParkourCourses.Pad(f.x1() - 1, f.z1() - 1, f.x2() + 1, f.z2() + 1, f.y(), false, false, "deco");
        k.taper(wide, 22, "dirt", ROCK);
        for (int x = wide.x1(); x <= wide.x2(); x++) for (int z = wide.z1(); z <= wide.z2(); z++)
            if (x < f.x1() || x > f.x2() || z < f.z1() || z > f.z2()) c.set(x, f.y(), z, "smooth_quartz");
        // the gazebo: quartz pillars at the corners, a copper roof
        for (int[] o : new int[][]{{-1, -1}, {7, -1}, {-1, 7}, {7, 7}}) {
            int x = f.x1() + o[0], z = f.z1() + o[1];
            for (int h = 1; h <= 4; h++) c.set(x, f.y() + h, z, h == 1 ? "chiseled_quartz_block" : "quartz_pillar[axis=y]");
        }
        for (int x = wide.x1(); x <= wide.x2(); x++) for (int z = wide.z1(); z <= wide.z2(); z++)
            if (x == wide.x1() || x == wide.x2() || z == wide.z1() || z == wide.z2()) c.set(x, f.y() + 5, z, "smooth_quartz");
        for (int h = 0; h <= 4; h++) for (int x = wide.x1() + h; x <= wide.x2() - h; x++) for (int z = wide.z1() + h; z <= wide.z2() - h; z++)
            if (x == wide.x1() + h || x == wide.x2() - h || z == wide.z1() + h || z == wide.z2() - h) c.set(x, f.y() + 6 + h, z, h == 0 ? "waxed_weathered_cut_copper" : "waxed_oxidized_cut_copper");
        c.set(fin.cx(), f.y() + 10, fin.cz(), "waxed_oxidized_cut_copper");
        c.set(fin.cx(), f.y() + 11, fin.cz(), "lightning_rod[facing=up]");
        c.set(fin.cx(), f.y() + 9, fin.cz(), "lantern[hanging=true]");
        for (int[] o : new int[][]{{0, 3}, {6, 3}, {3, 0}, {3, 6}}) c.set(f.x1() + o[0], f.y() + 5, f.z1() + o[1], "lantern[hanging=true]");
    }

    // ---------------------------------------------------------------- the land

    /**
     * The valley: a lake in the middle, meadows round it, hills climbing to snowy peaks at the edges. The ground keeps
     * well under the course everywhere (eleven blocks under a pad, more further off), so nothing in the land is a way round.
     */
    private static void terrain(ParkourCourses k, PkCanvas c) {
        long seed = 4242;
        int X0 = c.x0, Z0 = c.z0, SX = c.sx, SZ = c.sz;
        int[] h = new int[SX * SZ];
        // everything built up at the height of the course (pads, rims, lamps, trees, islands): the land keeps well
        // under all of it, so no hill is ever within a jump of anything a player can stand on
        int[] built = new int[SX * SZ];
        for (int i = 0; i < SX; i++) for (int j = 0; j < SZ; j++) built[i * SZ + j] = c.top(X0 + i, Z0 + j);
        double[] allowMap = new double[SX * SZ];
        java.util.Arrays.fill(allowMap, 999);
        int R = 16;
        for (int i = 0; i < SX; i++) for (int j = 0; j < SZ; j++) {
            int t = built[i * SZ + j];
            if (t < 93) continue;
            for (int di = -R; di <= R; di++) for (int dj = -R; dj <= R; dj++) {
                int ii = i + di, jj = j + dj;
                if (ii < 0 || jj < 0 || ii >= SX || jj >= SZ) continue;
                double d = Math.hypot(di, dj);
                if (d > R) continue;
                double a = t - 13 + Math.max(0, d - 4) * 1.6;
                if (a < allowMap[ii * SZ + jj]) allowMap[ii * SZ + jj] = a;
            }
        }
        for (int i = 0; i < SX; i++) for (int j = 0; j < SZ; j++) {
            int x = X0 + i, z = Z0 + j;
            double edge = Math.min(Math.min(i, SX - 1 - i), Math.min(j, SZ - 1 - j));
            double hills = PkCanvas.fbm(x * 0.012, z * 0.012, seed, 5);
            double ridges = 1 - Math.abs(PkCanvas.fbm(x * 0.02, z * 0.02, seed + 7, 3) * 2 - 1);
            // a wide basin round the lake, ringed by real mountains: peaks and saddles, not a wall
            double rimF = Math.max(0, Math.min(1, (95 - edge + (PkCanvas.fbm(x * 0.02, z * 0.02, seed + 21, 3) - 0.5) * 60) / 95));
            double peaks = PkCanvas.fbm(x * 0.035, z * 0.035, seed + 33, 4);
            double base = 70 + hills * 20 + ridges * ridges * 10 + Math.pow(rimF, 1.7) * (45 + peaks * 70);
            double allow = allowMap[i * SZ + j];
            if (allow > 900) allow = 999;
            for (int[] kp : keep)
                if (x >= kp[0] && x <= kp[2] && z >= kp[1] && z <= kp[3]) allow = Math.max(allow, Math.min(kp[4], base));
            h[i * SZ + j] = (int) Math.round(Math.min(Math.min(base, allow), c.y0 + c.sy - 3));
        }
        for (int i = 0; i < SX; i++) for (int j = 0; j < SZ; j++) {
            int x = X0 + i, z = Z0 + j, top = h[i * SZ + j];
            int slope = 0;
            for (int[] d : new int[][]{{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
                int ii = i + d[0], jj = j + d[1];
                if (ii >= 0 && jj >= 0 && ii < SX && jj < SZ) slope = Math.max(slope, Math.abs(h[ii * SZ + jj] - top));
            }
            boolean cliff = slope >= 3, under = top < WATER, shore = top <= WATER + 1, snow = top > 136 + PkCanvas.noise(x * 0.1, z * 0.1, 3) * 6;
            for (int y = c.y0; y <= top; y++) {
                String b;
                if (y == top) {
                    if (under) b = PkCanvas.noise(x * 0.15, z * 0.15, 8) < 0.5 ? "sand" : PkCanvas.hash(x, z, 1) < 0.3 ? "clay" : "gravel";
                    else if (snow) b = cliff ? "stone" : "snow_block";
                    else if (cliff) b = PkCanvas.pick(x, y, z, seed, "stone", "andesite", "stone", "tuff", "mossy_cobblestone");
                    else if (shore) b = PkCanvas.hash(x, z, 4) < 0.6 ? "sand" : "gravel";
                    else if (top > 120) b = PkCanvas.hash(x, z, 5) < 0.3 ? "coarse_dirt" : PkCanvas.hash(x, z, 6) < 0.3 ? "podzol" : "grass_block";
                    else b = PkCanvas.noise(x * 0.08, z * 0.08, 9) > 0.74 ? "moss_block" : PkCanvas.hash(x, z, 7) < 0.03 ? "coarse_dirt" : "grass_block";
                } else if (y > top - 4 && !cliff && !snow) b = under || shore ? "sand" : "dirt";
                else {
                    double v = PkCanvas.noise(x * 0.07 + y * 0.11, z * 0.07, seed + 13);
                    b = v < 0.2 ? "andesite" : v > 0.82 ? "tuff" : (y + (int) (v * 8)) % 11 == 0 ? "diorite" : "stone";
                }
                c.soft(x, y, z, b);
            }
            for (int y = top + 1; y <= WATER; y++) c.soft(x, y, z, "water");
            if (under && top < WATER - 1 && PkCanvas.hash(x, z, 30) < 0.2) {
                if (c.empty(x, top + 1, z) || "water".equals(c.get(x, top + 1, z))) c.set(x, top + 1, z, "seagrass");
            }
            if (top == WATER - 1 && PkCanvas.hash(x, z, 31) < 0.06) c.soft(x, WATER + 1, z, "lily_pad");
            if (snow && !cliff && PkCanvas.hash(x, z, 32) < 0.5) c.soft(x, top + 1, z, "snow[layers=" + (1 + (int) (PkCanvas.hash(z, x, 3) * 3)) + "]");
            if (!under && !shore && !cliff && !snow && "grass_block".equals(c.get(x, top, z)))
                c.dress(x, top, z, top > 120 ? 0.25 : 0.45, top > 120 ? 0.02 : 0.05 + PkCanvas.noise(x * 0.05, z * 0.05, 66) * 0.14);
        }
        // trees: woods on the hills, birch at the edges of the meadows, spruce high up; never near the way
        Random r = new Random(seed);
        for (int t = 0; t < 3200; t++) {
            int i = 4 + r.nextInt(SX - 8), j = 4 + r.nextInt(SZ - 8);
            int x = X0 + i, z = Z0 + j, top = h[i * SZ + j];
            if (top <= WATER + 1 || top > 142 || c.top(x, z) != top && !PkCanvas.plant(String.valueOf(c.get(x, top + 1, z)))) continue;
            String g = c.get(x, top, z);
            if (!"grass_block".equals(g) && !"podzol".equals(g) && !"moss_block".equals(g) && !"coarse_dirt".equals(g)) continue;
            double near = 999;
            for (ParkourCourses.Pad p : k.pads) {
                double dx = Math.max(0, Math.max(p.x1() - x, x - p.x2())), dz = Math.max(0, Math.max(p.z1() - z, z - p.z2()));
                near = Math.min(near, Math.hypot(dx, dz) + Math.max(0, p.y() - top - 18) * 0.6);
            }
            if (near < 10) continue;
            // the whole crown well under anything up at the course's height, even its near edge
            if (top + 17 > allowMap[i * SZ + j] - 7) continue;
            double forest = PkCanvas.fbm(x * 0.03, z * 0.03, seed + 99, 2);
            if (forest < 0.47 && r.nextInt(5) != 0) continue;
            c.clear(x, top + 1, z);
            c.clear(x, top + 2, z);
            if (top > 117) c.spruce(x, top + 1, z, 8 + r.nextInt(7));
            else if (forest > 0.6) c.oak(x, top + 1, z, 5 + r.nextInt(3), "oak_log", "oak_leaves");
            else if (r.nextInt(3) == 0) c.birch(x, top + 1, z, 5 + r.nextInt(3));
            else if (r.nextInt(4) == 0) c.bush(x, top + 1, z, "oak_leaves");
            else if (r.nextInt(5) == 0) c.darkOak(x, top + 1, z, 5, "dark_oak_leaves");
            else c.oak(x, top + 1, z, 4 + r.nextInt(2), "oak_log", "oak_leaves");
        }
        // boulders by the shore
        for (int t = 0; t < 140; t++) {
            int i = 4 + r.nextInt(SX - 8), j = 4 + r.nextInt(SZ - 8);
            int top = h[i * SZ + j];
            if (top < WATER - 1 || top > WATER + 8) continue;
            c.boulder(X0 + i, top, Z0 + j, 1.3 + r.nextDouble() * 1.5, "stone", "andesite", "mossy_cobblestone", "cobblestone");
        }
        // the waterfalls, down to the water or the ground under them
        for (int[] f : falls) {
            int i = f[0] - X0, j = f[2] - Z0;
            if (i < 0 || j < 0 || i >= SX || j >= SZ) continue;
            int g = Math.max(h[i * SZ + j], WATER);
            int bottom = g + 1;
            for (int y = f[1] - 1; y > g; y--) if (!c.empty(f[0], y, f[2]) && !"water".equals(c.get(f[0], y, f[2]))) { bottom = y + 1; break; }
            c.waterfall(f[0], f[1], f[2], bottom);
        }
    }
}
