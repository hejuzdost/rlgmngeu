package eu.theredline.core;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * The hard course, "Nebeská citadela": the ruins of a citadel on floating rocks above a sea of clouds. Five parts:
 * <ol>
 *   <li>the gate: out of a gatehouse between two towers over the remains of its bridge: rubble, wall posts, a neo,
 *   a four-block jump;</li>
 *   <li>the colossal bridge: along the tall balustrade pillars of a bridge on huge arches, under its arches
 *   (head hitters), a ladder up its gate tower, a run of blue ice and a long jump;</li>
 *   <li>the hanging isles: shards of rock in the air, diagonal jumps, jumps down, another neo;</li>
 *   <li>the temple: through the nave of a ruined temple on the capitals of broken columns, a ladder up the altar
 *   wall and out through the rose window;</li>
 *   <li>the spire: a spiral of single blocks round the great spire, a ladder, and out to the finish.</li>
 * </ol>
 * Pads are mostly single blocks; jumps run to three blocks, three up a block, and four with a run-up, and the
 * sections between checkpoints are long. Every jump is checked by simulation (see the course check).
 */
final class PkHard {
    private PkHard() {}

    static final String[] DEEP = {"deepslate_bricks", "deepslate_bricks", "cracked_deepslate_bricks", "deepslate_tiles", "polished_deepslate"},
            DARK = {"polished_blackstone_bricks", "polished_blackstone_bricks", "cracked_polished_blackstone_bricks", "blackstone"},
            ROCK = {"stone", "tuff", "deepslate", "andesite", "tuff", "cobbled_deepslate"},
            PALE = {"calcite", "calcite", "diorite", "smooth_basalt"},
            TILE = {"deepslate_tiles", "cracked_deepslate_tiles", "polished_deepslate"};
    static final int CLOUDS = 62;

    private static final List<int[]> falls = new ArrayList<>();

    static void build(ParkourCourses k, int x0, int z0) {
        falls.clear();
        PkCanvas c = k.c;
        k.hx = 0;
        k.hz = -1;
        ParkourCourses.Pad p;

        // ------------------------------------------------ the start: the gatehouse
        ParkourCourses.Step st = k.start(x0, ParkourCourses.Y, z0, 5, "polished_deepslate", "deepslate_tiles", "polished_deepslate");
        c.set(x0, st.y(), z0, "chiseled_deepslate");
        gatehouse(k, c, x0, st.y(), z0);

        // ------------------------------------------------ 1. the gate's broken bridge
        p = k.hop(2, 0, 0, 2, 2);
        chunk(k, c, p);
        p = k.hop(3, 0, 1, 1, 1);
        rubble(k, c, p);
        p = k.hop(3, 0, -1, 1, 1);
        rubble(k, c, p);
        p = k.hop(2, 1, 0, 1, 2);
        rubble(k, c, p);
        p = k.hop(3, 0, 0, 1, 1);
        rubble(k, c, p);
        for (int s : new int[]{1, -1, 0}) {
            p = k.hop(2, 0, s, 1, 1);
            post(c, p, "polished_blackstone_brick_wall");
        }
        p = k.hop(2, -1, 0, 2, 2);
        chunk(k, c, p);
        p = k.neo(1, 1, 3, 3, DEEP);
        rubble(k, c, p);
        neoCap(k, c, 1);
        p = k.hop(3, 0, 0, 1, 1);
        rubble(k, c, p);
        p = k.hop(2, 1, -1, 1, 1);
        rubble(k, c, p);
        p = k.hop(0, 0, 0, 3, 4);
        runway(k, c, p);
        p = k.hop(4, 0, 0, 2, 2);
        chunk(k, c, p);
        k.checkpoint(2, 1, 0, 3);
        cpRock(k, c);
        piers(k, c, 1, k.pads.size() - 1);

        // ------------------------------------------------ 2. the colossal bridge
        k.turnRight();
        int b0 = k.pads.size();
        int deckY = k.last.y() - 7;
        p = k.hop(2, 0, 0, 1, 2);
        pillar(c, p, deckY);
        p = k.hop(2, 1, 2, 1, 1);
        pillar(c, p, deckY);
        p = k.hop(2, 0, -2, 1, 1);
        pillar(c, p, deckY);
        p = k.hop(3, 0, 2, 1, 1);
        pillar(c, p, deckY);
        // under the first arch: three jumps with the arch a hand over your head
        int archA = k.far() + 1;
        p = k.hop(2, 0, -2, 1, 1);
        pillar(c, p, deckY);
        p = k.hop(2, 0, 0, 1, 1);
        pillar(c, p, deckY);
        p = k.hop(2, 0, 2, 1, 1);
        pillar(c, p, deckY);
        int archB = k.far();
        int headY = k.last.y() + 4;
        // the gate tower: a ladder two blocks out, up to its top
        int towerA = k.far() + 4, towerS = k.mid();
        k.ladder(2, 0, 9, 3, 5, DEEP);
        int towerTop = k.last.y();
        // the run of blue ice on the top, and the long jump off it
        p = k.hop(-5, 0, 0, 1, 5);
        k.paint(p, "blue_ice");
        ParkourCourses.Pad ice = p;
        p = k.hop(4, -1, 0, 1, 2);
        pillar(c, p, deckY);
        p = k.hop(3, 0, 0, 1, 1);
        pillar(c, p, deckY);
        p = k.hop(2, 1, -2, 1, 1);
        pillar(c, p, deckY);
        p = k.hop(3, 0, 2, 1, 1);
        pillar(c, p, deckY);
        p = k.hop(2, 1, 0, 1, 1);
        pillar(c, p, deckY);
        k.checkpoint(2, 1, 0, 3);
        int b1 = k.pads.size();
        bridge(k, c, b0, b1, deckY, archA, archB, headY, towerA, towerS, towerTop, ice);

        // ------------------------------------------------ 3. the hanging isles
        k.turnLeft();
        int i0 = k.pads.size();
        int[][] isles = {{3, -1, 0, 1, 1}, {2, 1, 2, 1, 1}, {3, 0, -2, 1, 1}, {4, -1, 0, 1, 2}, {2, 1, 1, 2, 2}};
        for (int[] h : isles) {
            p = k.hop(h[0], h[1], h[2], h[3], h[4]);
            shard(k, c, p);
        }
        p = k.neo(-1, 1, 3, 3, ROCK);
        shard(k, c, p);
        neoCap(k, c, -1);
        int[][] isles2 = {{3, 0, 0, 1, 1}, {2, 1, -1, 1, 1}, {3, 0, 0, 2, 1}, {1, 1, 2, 1, 1}, {3, 0, 0, 1, 1}, {2, -1, -2, 1, 1}, {2, 1, 0, 1, 1}};
        for (int[] h : isles2) {
            p = k.hop(h[0], h[1], h[2], h[3], h[4]);
            shard(k, c, p);
        }
        k.checkpoint(3, 0, 0, 3);
        cpRock(k, c);
        int i1 = k.pads.size(), ihx = k.hx, ihz = k.hz;

        // ------------------------------------------------ 4. the temple
        k.turnRight();
        int t0 = k.pads.size();
        int floorY = k.last.y() - 8;
        // in through the great door: columns of the nave, higher and lower, side to side
        int[][] cols = {{3, 0, 0}, {2, 1, 2}, {2, 0, -2}, {3, -1, 0}, {2, 1, 2}, {2, 1, -2}, {3, 0, 0}, {2, 1, 2}, {3, 0, -2}, {2, 1, 0}};
        for (int[] h : cols) {
            p = k.hop(h[0], h[1], h[2], 1, 1);
            column(c, p, floorY);
        }
        // the altar wall: a ladder two out, up to the gallery
        int altarA = k.far() + 3;
        k.ladder(2, 0, 7, 3, 2, DARK);
        int galleryY = k.last.y();
        p = k.hop(2, 0, 0, 1, 1);
        k.paint(p, "chiseled_polished_blackstone");
        k.hang(p, 3, DARK);
        k.checkpoint(3, 0, 0, 3);
        temple(k, c, t0, floorY, altarA, galleryY);

        // ------------------------------------------------ 5. the spire
        k.turnLeft();
        p = k.hop(3, 0, 0, 1, 1);
        rubble(k, c, p);
        p = k.hop(3, -1, 1, 1, 2);
        rubble(k, c, p);
        p = k.hop(2, 1, 0, 1, 1);
        rubble(k, c, p);
        int sp0 = k.pads.size();
        int[] mid = k.around(8, 17, 21, 1, 1, true, "jump", "polished_deepslate", "deepslate_tiles", "chiseled_deepslate");
        for (ParkourCourses.Pad q : k.pads.subList(sp0, k.pads.size())) k.hang(q, 3, DEEP);
        p = k.hop(2, 0, 0, 1, 1);
        rubble(k, c, p);
        k.ladder(2, 0, 6, 3, 2, DEEP);
        p = k.hop(3, 0, 0, 1, 1);
        rubble(k, c, p);
        p = k.hop(3, 1, 0, 1, 1);
        rubble(k, c, p);
        k.finish(3, 0, 0, 5);
        spire(k, c, mid[0], mid[1], sp0);
        finishTemple(k, c);

        // ------------------------------------------------ the sky round it all
        isleScenery(k, c, i0, i1, ihx, ihz);
        scenery(k, c);
    }

    // ---------------------------------------------------------------- the parts

    /** A chunk of the old bridge deck: tiles on top, the arch stones hanging under it. */
    private static void chunk(ParkourCourses k, PkCanvas c, ParkourCourses.Pad p) {
        k.paint(p, TILE);
        k.hang(p, 7, DEEP);
        for (int x = p.x1(); x <= p.x2(); x++) for (int z = p.z1(); z <= p.z2(); z++)
            if (PkCanvas.hash(x, z, 4) < 0.3) c.soft(x, p.y() - 8, z, "iron_chain");
    }

    /** A single block of rubble with a spike of stone under it. */
    private static void rubble(ParkourCourses k, PkCanvas c, ParkourCourses.Pad p) {
        k.paint(p, "chiseled_deepslate", "cracked_deepslate_bricks", "polished_deepslate", "deepslate_tiles");
        k.hang(p, 4 + (int) (PkCanvas.hash(p.x1(), p.z1(), 2) * 5), DEEP);
    }

    /** A wall post: the top of a broken column, its shaft going down a long way. */
    private static void post(PkCanvas c, ParkourCourses.Pad p, String wall) {
        for (int y = p.y(); y > p.y() - 7; y--) c.set(p.x1(), y, p.z1(), y == p.y() ? wall : PkCanvas.pick(p.x1(), y, p.z1(), 3, DARK));
        c.soft(p.x1(), p.y() - 7, p.z1(), "iron_chain");
        c.soft(p.x1(), p.y() - 8, p.z1(), "soul_lantern[hanging=true]");
    }

    /** The broken pillar the neo goes round: a cap and a soul lantern on top of the wall. */
    private static void neoCap(ParkourCourses k, PkCanvas c, int side) {
        ParkourCourses.Pad p = k.last;
        int a = Math.min(k.along(p.x1(), p.z1()), k.along(p.x2(), p.z2())) - 1, s = k.mid();
        for (int t = 0; t < 3; t++) {
            int x = k.wx(a, s - side * t), z = k.wz(a, s - side * t);
            int top = p.y() + 3;
            c.set(x, top + 1, z, t == 1 ? "chiseled_deepslate" : "deepslate_brick_slab[type=bottom]");
            if (t == 1) c.set(x, top + 2, z, "soul_lantern");
        }
    }

    /** A run-up: stripes of chiseled and polished stone, with rock under it. */
    private static void runway(ParkourCourses k, PkCanvas c, ParkourCourses.Pad p) {
        for (int x = p.x1(); x <= p.x2(); x++) for (int z = p.z1(); z <= p.z2(); z++)
            c.set(x, p.y(), z, Math.floorMod(k.along(x, z), 2) == 0 ? "chiseled_polished_blackstone" : "polished_blackstone");
        k.hang(p, 6, DEEP);
    }

    /** The rock round a checkpoint: a rim of polished stone, soul lanterns on posts, a floating rock under it. */
    private static void cpRock(ParkourCourses k, PkCanvas c) {
        ParkourCourses.Pad p = k.last;
        for (int x = p.x1() - 1; x <= p.x2() + 1; x++) for (int z = p.z1() - 1; z <= p.z2() + 1; z++)
            if (x < p.x1() || x > p.x2() || z < p.z1() || z > p.z2()) c.set(x, p.y(), z, (x + z) % 2 == 0 ? "polished_deepslate" : "deepslate_tiles");
        ParkourCourses.Pad wide = new ParkourCourses.Pad(p.x1() - 1, p.z1() - 1, p.x2() + 1, p.z2() + 1, p.y(), false, false, "deco");
        k.taper(wide, 16, null, ROCK);
        for (int[] o : new int[][]{{p.x1() - 1, p.z1() - 1}, {p.x2() + 1, p.z1() - 1}, {p.x1() - 1, p.z2() + 1}, {p.x2() + 1, p.z2() + 1}}) {
            c.set(o[0], p.y() + 1, o[1], "polished_blackstone_wall");
            c.set(o[0], p.y() + 2, o[1], "soul_lantern");
        }
    }

    /** What is left of the gate's bridge: two great piers rising from the clouds under the way, broken off below it. */
    private static void piers(ParkourCourses k, PkCanvas c, int from, int to) {
        for (int i = from + 3; i < to; i += 7) {
            ParkourCourses.Pad p = k.pads.get(i);
            int cx = (int) p.midX(), cz = (int) p.midZ();
            int top = p.y() - 10 - (int) (PkCanvas.hash(cx, cz, 1) * 4);
            for (int y = CLOUDS - 6; y <= top; y++) for (int dx = -3; dx <= 3; dx++) for (int dz = -3; dz <= 3; dz++) {
                boolean corner = Math.abs(dx) == 3 && Math.abs(dz) == 3;
                if (corner) continue;
                // broken off unevenly at the top
                if (y > top - 3 && PkCanvas.hash3(dx, y, dz, cx) < (y - top + 3) * 0.3) continue;
                c.soft(cx + dx, y, cz + dz, Math.abs(dx) == 3 || Math.abs(dz) == 3 ? PkCanvas.pick(cx + dx, y, cz + dz, 2, DEEP) : "deepslate");
            }
        }
    }

    /** The gatehouse at the start: two round towers with copper caps, a pointed arch between them, walls behind. */
    private static void gatehouse(ParkourCourses k, PkCanvas c, int x, int y, int z) {
        // the floor round the start: behind and to the sides, never in front
        for (int dx = -5; dx <= 5; dx++) for (int dz = -2; dz <= 7; dz++) {
            if (Math.abs(dx) <= 2 && dz <= 2) continue;
            c.set(x + dx, y, z + dz, Math.abs(dx) == 5 || dz == 7 ? "polished_blackstone_bricks" : (dx + dz) % 2 == 0 ? "polished_deepslate" : "deepslate_tiles");
        }
        // the rock it all stands on
        c.island(x + 0.5, y - 1, z + 9.5, 11, 34, "tuff", "deepslate", ROCK);
        for (int dx = -14; dx <= 14; dx++) for (int dz = -11; dz <= 18; dz++) {
            int xx = x + dx, zz = z + dz;
            // the island's top a step below the floor, but nothing in front of the start
            if ("tuff".equals(c.get(xx, y - 1, zz)) && dz < -2) c.clear(xx, y - 1, zz);
        }
        // the towers
        for (int s : new int[]{-1, 1}) {
            int tx = x + s * 8, tz = z;
            c.tower(tx, tz, 3.6, y - 30, y + 20, 7 + s, DEEP, "iron_bars");
            for (int yy = y - 30; yy <= y + 20; yy++) for (int dx = -2; dx <= 2; dx++) for (int dz = -2; dz <= 2; dz++)
                if (Math.hypot(dx, dz) < 2.5) c.soft(tx + dx, yy, tz + dz, "deepslate");
            // a ring of crenels and a copper spire
            for (int dx = -5; dx <= 5; dx++) for (int dz = -5; dz <= 5; dz++) {
                double d = Math.hypot(dx, dz);
                if (d <= 4.6 && d > 3.6) {
                    c.set(tx + dx, y + 20, tz + dz, "polished_blackstone_bricks");
                    if ((dx + dz) % 2 == 0) c.set(tx + dx, y + 21, tz + dz, "polished_blackstone_brick_wall");
                }
                if (d <= 3.6) c.set(tx + dx, y + 20, tz + dz, "polished_deepslate");
            }
            for (int h = 0; h <= 9; h++) {
                double rad = 3.4 * (1 - h / 10.0);
                for (int dx = -4; dx <= 4; dx++) for (int dz = -4; dz <= 4; dz++)
                    if (Math.hypot(dx, dz) <= rad) c.set(tx + dx, y + 22 + h, tz + dz, h % 3 == 2 ? "waxed_weathered_cut_copper" : "waxed_oxidized_cut_copper");
            }
            c.set(tx, y + 32, tz, "lightning_rod[facing=up]");
            for (int h = 3; h < 20; h += 6) c.set(tx - s * 4, y + h, tz, "soul_lantern[hanging=false]");
        }
        // the arch between the towers, high over the way out
        for (int dx = -5; dx <= 5; dx++) {
            double t = dx / 5.5;
            int under = y + 7 + (int) Math.round((1 - t * t) * 4);
            for (int yy = under; yy <= y + 14; yy++) for (int dz = -1; dz <= 1; dz++)
                c.set(x + dx, yy, z + dz - 1, yy == under ? "polished_deepslate" : PkCanvas.pick(x + dx, yy, z + dz, 5, DEEP));
        }
        c.set(x, y + 10, z - 1, "chiseled_deepslate");
        c.set(x, y + 9, z - 2, "iron_chain");
        c.set(x, y + 8, z - 2, "soul_lantern[hanging=true]");
        // walls from the towers back along the floor, with arrow slits, and a gate at the back
        for (int s : new int[]{-1, 1}) for (int dz = 3; dz <= 8; dz++) for (int h = 1; h <= 5; h++)
            c.set(x + s * 6, y + h, z + dz, h == 3 && dz % 3 == 0 ? "iron_bars" : PkCanvas.pick(x, y + h, z + dz, 4, DARK));
        for (int dx = -6; dx <= 6; dx++) for (int h = 1; h <= 6; h++) {
            if (Math.abs(dx) <= 1 && h <= 4) continue;
            c.set(x + dx, y + h, z + 8, PkCanvas.pick(x + dx, y + h, z + 8, 4, DARK));
        }
        for (int dx = -1; dx <= 1; dx++) for (int h = 1; h <= 4; h++) c.set(x + dx, y + h, z + 8, h == 4 ? "polished_blackstone_bricks" : "iron_bars");
        c.set(x - 4, y + 1, z + 5, "soul_campfire[lit=true]");
        c.set(x + 4, y + 1, z + 5, "soul_campfire[lit=true]");
        c.set(x - 4, y + 1, z + 1, "polished_blackstone_wall");
        c.set(x - 4, y + 2, z + 1, "soul_lantern");
        c.set(x + 4, y + 1, z + 1, "polished_blackstone_wall");
        c.set(x + 4, y + 2, z + 1, "soul_lantern");
    }

    /** A balustrade pillar of the bridge: the pad on top, a shaft down to the deck. */
    private static void pillar(PkCanvas c, ParkourCourses.Pad p, int deckY) {
        for (int x = p.x1(); x <= p.x2(); x++) for (int z = p.z1(); z <= p.z2(); z++) {
            c.set(x, p.y(), z, "chiseled_deepslate");
            for (int y = p.y() - 1; y > deckY; y--) c.set(x, y, z, y == p.y() - 1 ? "polished_deepslate" : y == deckY + 1 ? "deepslate_tiles" : "deepslate_brick_wall");
        }
    }

    /**
     * The colossal bridge under the second part: a deck far below the pads, on piers and great arches down into the
     * clouds, an arch over it the jumps go under, the gate tower in the middle.
     */
    private static void bridge(ParkourCourses k, PkCanvas c, int b0, int b1, int deckY, int archA, int archB, int headY, int towerA, int towerS, int towerTop,
                               ParkourCourses.Pad ice) {
        ParkourCourses.Pad first = k.pads.get(b0), lastP = k.pads.get(b1 - 1);
        int a0 = Math.min(k.along(first.x1(), first.z1()), k.along(first.x2(), first.z2())) - 6, a1 = Math.max(k.along(lastP.x1(), lastP.z1()), k.along(lastP.x2(), lastP.z2())) + 6;
        int s0 = k.mid();
        long seed = 77;
        for (int a = a0; a <= a1; a++) {
            int bay = Math.floorMod(a - a0, 14);
            for (int s = s0 - 4; s <= s0 + 4; s++) {
                int x = k.wx(a, s), z = k.wz(a, s);
                boolean edge = Math.abs(s - s0) == 4;
                // the deck
                c.soft(x, deckY, z, edge ? "polished_blackstone_bricks" : PkCanvas.pick(x, deckY, z, seed, TILE));
                if (edge) c.soft(x, deckY + 1, z, "polished_blackstone_brick_wall");
                // under the deck: piers every 14, a great round arch between them
                double t = (bay - 7) / 6.0;
                int archTop = bay <= 1 ? CLOUDS - 10 : deckY - 2 - (int) Math.round((1 - Math.sqrt(Math.max(0, 1 - t * t))) * 9) - 1;
                for (int y = deckY - 1; y >= CLOUDS - 10; y--) {
                    if (bay > 1 && y < archTop) break;
                    c.soft(x, y, z, bay <= 1 && edge && y % 4 == 0 ? "chiseled_deepslate" : PkCanvas.pick(x, y, z, seed, DEEP));
                }
            }
            // soul lanterns hanging from the arches
            if (Math.floorMod(a - a0, 14) == 7) for (int s : new int[]{s0 - 3, s0 + 3}) {
                int x = k.wx(a, s), z = k.wz(a, s), y = c.top(x, z);
                for (int yy = deckY - 2; yy > CLOUDS; yy--) if (c.empty(x, yy, z)) {
                    c.set(x, yy, z, "iron_chain");
                    c.set(x, yy - 1, z, "soul_lantern[hanging=true]");
                    break;
                }
            }
        }
        // the deck is broken through in places: holes down into the void
        for (int a = a0 + 9; a <= a1; a += 23) for (int da = 0; da < 5; da++) for (int s = s0 - 3; s <= s0 + 1; s++) {
            int x = k.wx(a + da, s), z = k.wz(a + da, s);
            for (int y = deckY - 2; y <= deckY + 1; y++) if (PkCanvas.hash3(x, y, z, 5) < 0.85) c.clear(x, y, z);
        }
        // the arch the jumps go under: its soffit a hand over the pads
        for (int a = archA - 1; a <= archB + 1; a++) for (int s = s0 - 5; s <= s0 + 5; s++) {
            int x = k.wx(a, s), z = k.wz(a, s);
            double t = (a - (archA + archB) / 2.0) / ((archB - archA) / 2.0 + 1.5);
            for (int y = headY; y <= headY + 3; y++) c.set(x, y, z, y == headY ? "polished_deepslate" : PkCanvas.pick(x, y, z, seed, DEEP));
            if (Math.abs(s - s0) == 5) for (int y = deckY + 1; y < headY; y++) c.set(x, y, z, PkCanvas.pick(x, y, z, seed, DEEP));
        }
        for (int s : new int[]{s0 - 5, s0 + 5}) {
            int a = (archA + archB) / 2;
            c.set(k.wx(a, s), headY + 4, k.wz(a, s), "soul_lantern");
        }
        // the gate tower: the ladder's wall is its face, five blocks deep, its top the ice run
        for (int a = towerA; a <= towerA + 4; a++) for (int s = towerS - 3; s <= towerS + 3; s++) {
            int x = k.wx(a, s), z = k.wz(a, s);
            boolean face = a == towerA || a == towerA + 4 || Math.abs(s - towerS) == 3;
            for (int y = deckY + 1; y <= towerTop; y++) {
                boolean slit = face && (y - deckY) % 6 == 3 && Math.abs(s - towerS) == 3 && a == towerA + 2;
                c.soft(x, y, z, slit ? "iron_bars" : face ? PkCanvas.pick(x, y, z, seed, DEEP) : "deepslate");
            }
            // crenels round the top, but not on the ice line or where it's jumped off
            if (face && Math.abs(s - towerS) >= 2) c.set(x, towerTop + 1, z, (a + s) % 2 == 0 ? "polished_blackstone_brick_wall" : "air");
        }
        for (int a = towerA; a <= towerA + 4; a++) for (int s = towerS - 1; s <= towerS + 1; s++)
            if (s != towerS) c.set(k.wx(a, s), towerTop, k.wz(a, s), "polished_deepslate");
        for (int s : new int[]{towerS - 3, towerS + 3}) for (int a : new int[]{towerA, towerA + 4}) {
            int x = k.wx(a, s), z = k.wz(a, s);
            c.set(x, towerTop + 1, z, "polished_blackstone_bricks");
            c.set(x, towerTop + 2, z, "soul_lantern");
        }
        // the ice is cold: packed ice and snow round its edge, under the crenels
        for (int a = towerA; a <= towerA + 4; a++) for (int s : new int[]{towerS - 2, towerS + 2})
            if (PkCanvas.hash(a, s, 3) < 0.6) c.set(k.wx(a, s), towerTop + 1, k.wz(a, s), "snow[layers=2]");
    }

    /** A shard of floating rock: the pad on top, a jagged point under it, amethyst on its flanks now and then. */
    private static void shard(ParkourCourses k, PkCanvas c, ParkourCourses.Pad p) {
        k.paint(p, "moss_block", "tuff", "polished_tuff", "moss_block");
        k.hang(p, 6 + (int) (PkCanvas.hash(p.x1(), p.z1(), 9) * 5), ROCK);
        for (int x = p.x1(); x <= p.x2(); x++) for (int z = p.z1(); z <= p.z2(); z++) {
            if (PkCanvas.hash(x, z, 31) < 0.5) c.set(x, p.y() + 1, z, "short_grass");
            c.soft(x, p.y() - 9, z, "hanging_roots");
        }
    }

    /**
     * Round the hanging isles: big islands far off on both sides (too far to reach) with ruined arches, dark trees,
     * amethyst geodes and water falling into the clouds.
     */
    private static void isleScenery(ParkourCourses k, PkCanvas c, int i0, int i1, int hx, int hz) {
        Random r = new Random(5150);
        for (int i = i0; i < i1; i += 2) {
            ParkourCourses.Pad p = k.pads.get(i);
            int side = (i / 2) % 2 == 0 ? 1 : -1;
            double rad = 7 + r.nextInt(6);
            double off = rad + 13 + r.nextInt(6);
            double cx = p.midX() + (-hz) * side * off, cz = p.midZ() + hx * side * off;
            if (!clearOfCourse(k, cx, cz, rad, 9)) {
                cx = p.midX() - (-hz) * side * off;
                cz = p.midZ() - hx * side * off;
                if (!clearOfCourse(k, cx, cz, rad, 9)) continue;
            }
            int top = p.y() - 8 + r.nextInt(16);
            c.island(cx, top, cz, rad, rad * 2.2, "grass_block", "dirt", ROCK);
            for (int x = (int) (cx - rad); x <= cx + rad; x++) for (int z = (int) (cz - rad); z <= cz + rad; z++)
                for (int y = top; y <= top + 2; y++) if ("grass_block".equals(c.get(x, y, z))) c.dress(x, y, z, 0.35, 0.03);
            int tx = (int) cx, tz = (int) cz;
            switch (r.nextInt(3)) {
                case 0 -> c.darkOak(tx, c.top(tx, tz) + 1, tz, 5 + r.nextInt(3), r.nextBoolean() ? "azalea_leaves" : "dark_oak_leaves");
                case 1 -> ruinArch(c, tx, c.top(tx, tz) + 1, tz, r);
                default -> geode(c, tx, top + 6 + r.nextInt(6), tz, 4 + r.nextInt(2));
            }
            if (rad > 9) {
                int fx = (int) (cx + rad - 1), fz = tz;
                int g = c.top(fx, fz);
                if (g > top - 3) {
                    c.set(fx, g, fz, "water");
                    for (int d = 1; d < 5; d++) if (c.empty(fx + d, g, fz)) {
                        falls.add(new int[]{fx + d, g, fz});
                        break;
                    }
                }
            }
        }
    }

    /** True when a thing of {@code rad} at cx,cz stays {@code margin} clear of every pad of the course. */
    static boolean clearOfCourse(ParkourCourses k, double cx, double cz, double rad, double margin) {
        for (ParkourCourses.Pad p : k.pads) {
            double dx = Math.max(0, Math.max(p.x1() - cx, cx - p.x2() - 1)), dz = Math.max(0, Math.max(p.z1() - cz, cz - p.z2() - 1));
            if (Math.hypot(dx, dz) < rad + margin) return false;
        }
        return true;
    }

    /** A ruined arch: two columns, one broken, and the arch stones that are left. */
    private static void ruinArch(PkCanvas c, int x, int y, int z, Random r) {
        int h = 7 + r.nextInt(3);
        for (int k = 0; k < h; k++) {
            c.set(x - 3, y + k, z, k == 0 ? "chiseled_deepslate" : "polished_deepslate");
            if (k < h - 3) c.set(x + 3, y + k, z, k == 0 ? "chiseled_deepslate" : "polished_deepslate");
        }
        for (int dx = -3; dx <= 1; dx++) c.set(x + dx, y + h - (Math.abs(dx + 1) >= 2 ? 0 : -1), z, "deepslate_bricks");
        c.set(x + 3, y + h - 3, z, "deepslate_brick_slab[type=bottom]");
        c.set(x + 1, y, z + 1, "cobbled_deepslate");
        c.set(x + 2, y, z - 1, "deepslate_brick_slab[type=bottom]");
    }

    /** An amethyst geode hanging in the air: a shell of calcite and smooth basalt, crystals inside, cracked open. */
    private static void geode(PkCanvas c, int cx, int cy, int cz, int rad) {
        for (int x = -rad - 1; x <= rad + 1; x++) for (int y = -rad - 1; y <= rad + 1; y++) for (int z = -rad - 1; z <= rad + 1; z++) {
            double d = Math.sqrt(x * x + y * y + z * z);
            if (d > rad + 0.5) continue;
            // cracked open on one side
            if (x > rad * 0.3 && Math.abs(y) < rad * 0.6) continue;
            String b = d > rad - 0.5 ? "smooth_basalt" : d > rad - 1.5 ? "calcite" : d > rad - 2.5 ? (PkCanvas.hash3(x, y, z, 8) < 0.15 ? "budding_amethyst" : "amethyst_block") : null;
            if (b != null) c.set(cx + x, cy + y, cz + z, b);
            else if (d > rad - 3.5 && PkCanvas.hash3(x, y, z, 9) < 0.3) c.set(cx + x, cy + y, cz + z, "amethyst_cluster[facing=up]");
        }
    }

    /** A column of the nave: the pad is its capital; the shaft goes down to the temple floor. */
    private static void column(PkCanvas c, ParkourCourses.Pad p, int floorY) {
        int x = p.x1(), z = p.z1();
        for (int y = p.y(); y > floorY; y--) {
            String b = y == p.y() ? "chiseled_quartz_block" : y == p.y() - 1 ? "quartz_bricks" : y == floorY + 1 ? "chiseled_quartz_block" : "quartz_pillar[axis=y]";
            c.set(x, y, z, b);
        }
        // a broken drum lying at its foot
        c.soft(x + 1, floorY + 1, z, "quartz_pillar[axis=x]");
    }

    /**
     * The temple round the fourth part: a nave of white columns on a dark floor, walls with tall windows, a vault
     * open to the sky where it fell in, the altar wall with its ladder, the gallery, the rose window it leaves by.
     */
    private static void temple(ParkourCourses k, PkCanvas c, int t0, int floorY, int altarA, int galleryY) {
        ParkourCourses.Pad first = k.pads.get(t0);
        // the temple is drawn along the heading the nave had (the turn after it came later)
        int hx = k.hx, hz = k.hz;
        int a0 = Math.min(k.along(first.x1(), first.z1()), k.along(first.x2(), first.z2())) - 2;
        int s0 = k.lat(first.x1(), first.z1());
        int a1 = altarA + 2;
        int W = 8, roofY = galleryY + 4;
        long seed = 404;
        for (int a = a0; a <= a1; a++) for (int s = s0 - W; s <= s0 + W; s++) {
            int x = k.wx(a, s), z = k.wz(a, s);
            boolean wall = Math.abs(s - s0) == W || a == a0 || a == a1;
            // floor
            c.soft(x, floorY, z, (a + s) % 2 == 0 ? "polished_blackstone" : "polished_deepslate");
            if (Math.abs(s - s0) == 2 && a % 2 == 0) c.set(x, floorY, z, "chiseled_polished_blackstone");
            for (int y = floorY - 1; y > floorY - 6; y--) c.soft(x, y, z, PkCanvas.pick(x, y, z, seed, ROCK));
            if (wall) {
                for (int y = floorY + 1; y <= roofY; y++) {
                    boolean window = Math.abs(s - s0) == W && Math.floorMod(a - a0, 6) == 3 && y > floorY + 4 && y < roofY - 3;
                    c.soft(x, y, z, window ? "iron_bars" : (y - floorY) % 7 == 0 ? "polished_blackstone_bricks" : PkCanvas.pick(x, y, z, seed, DEEP));
                }
            }
            // the vault: a pointed roof, fallen in over the middle
            int rise = (int) ((W - Math.abs(s - s0)) * 0.9);
            boolean fallen = PkCanvas.fbm(a * 0.15, s * 0.15, seed, 2) > 0.52 && Math.abs(s - s0) < W - 1;
            if (!fallen) {
                c.soft(x, roofY + rise, z, Math.abs(s - s0) < 2 ? "waxed_oxidized_cut_copper" : "waxed_weathered_cut_copper");
                c.soft(x, roofY + rise - 1, z, "deepslate_tiles");
            }
        }
        // the gables: the end walls go up to the roof line, a round window in the front one
        for (int a : new int[]{a0, a1}) for (int s = s0 - W; s <= s0 + W; s++) {
            int rise = (int) ((W - Math.abs(s - s0)) * 0.9);
            int x = k.wx(a, s), z = k.wz(a, s);
            for (int y = roofY + 1; y < roofY + rise; y++) c.soft(x, y, z, PkCanvas.pick(x, y, z, seed, DEEP));        }
        for (int s = s0 - 1; s <= s0 + 1; s++) for (int y = roofY + 2; y <= roofY + 4; y++)
            c.set(k.wx(a0, s), y, k.wz(a0, s), s == s0 && y == roofY + 3 ? "soul_lantern" : "iron_bars");
        // buttresses outside the side walls: upright piers, no ledges, a copper pinnacle on each
        for (int a = a0; a <= a1; a += 6) for (int side : new int[]{-1, 1}) {
            for (int d = 1; d <= 2; d++) {
                int s = s0 + side * (W + d), x = k.wx(a, s), z = k.wz(a, s);
                int top = roofY + (d == 1 ? 2 : 0);
                for (int y = floorY - 6; y <= top; y++) c.soft(x, y, z, PkCanvas.pick(x, y, z, seed, DARK));
                if (d == 1) {
                    c.set(x, top + 1, z, "polished_blackstone_brick_wall");
                    c.set(x, top + 2, z, "waxed_oxidized_cut_copper");
                    c.set(x, top + 3, z, "lightning_rod[facing=up]");
                }
            }
        }
        // the front: pilasters either side of the door, a frame of chiseled stone round it
        for (int s : new int[]{s0 - 4, s0 + 4, s0 - 7, s0 + 7}) for (int y = floorY + 1; y <= roofY; y++) {
            int x = k.wx(a0 - 1, s), z = k.wz(a0 - 1, s);
            c.soft(x, y, z, y == floorY + 1 || y == roofY ? "chiseled_polished_blackstone" : "polished_blackstone_bricks");
        }
        // the inner colonnade along both walls (pillars from floor to roof)
        for (int a = a0 + 3; a < a1; a += 6) for (int s : new int[]{s0 - W + 2, s0 + W - 2}) {
            int x = k.wx(a, s), z = k.wz(a, s);
            for (int y = floorY + 1; y < roofY + 1; y++) c.soft(x, y, z, y == floorY + 1 ? "chiseled_quartz_block" : "quartz_pillar[axis=y]");
            c.set(x, roofY + 1, z, "quartz_bricks");
            c.set(x, floorY + 6, z + 0, "quartz_pillar[axis=y]");
        }
        // the great door: the way in, open from the floor to high up
        int ma = a0, ms = k.lat(first.x1(), first.z1());
        for (int s = ms - 2; s <= ms + 2; s++) for (int y = floorY + 1; y <= galleryY + 1; y++) {
            int top = galleryY + 1 - Math.abs(s - ms);
            if (y <= top) c.clear(k.wx(ma, s), y, k.wz(ma, s));
        }
        // the altar wall: the ladder goes up it; the gallery and the rose window above, opening to the left
        int lx = k.hz, lz = -k.hx;
        for (int s = s0 - W; s <= s0 + W; s++) {
            int x = k.wx(altarA + 2, s), z = k.wz(altarA + 2, s);
            c.set(x, galleryY + 2, z, "polished_blackstone_bricks");
        }
        // a big candle-lit altar at the foot of the wall
        for (int s = s0 - 2; s <= s0 + 2; s++) {
            int x = k.wx(altarA - 1, s), z = k.wz(altarA - 1, s);
            if (Math.abs(s - k.mid()) <= 1) continue;
            c.set(x, floorY + 1, z, "polished_blackstone_bricks");
            c.set(x, floorY + 2, z, "candle[candles=3,lit=true]");
        }
        // soul lanterns hanging in the nave on long chains
        for (int a = a0 + 6; a < a1 - 3; a += 6) {
            int x = k.wx(a, s0 - 5), z = k.wz(a, s0 - 5);
            for (int y = roofY + 3; y > roofY - 3; y--) c.soft(x, y, z, "iron_chain");
            c.soft(x, roofY - 3, z, "soul_lantern[hanging=true]");
        }
        // the way out: through the side wall at the gallery (the course turns left there)
        ParkourCourses.Pad cp = k.last;
        for (int x = Math.min(cp.x1(), cp.x2()) - 1; x <= Math.max(cp.x1(), cp.x2()) + 1; x++)
            for (int z = Math.min(cp.z1(), cp.z2()) - 1; z <= Math.max(cp.z1(), cp.z2()) + 1; z++)
                for (int y = cp.y() + 1; y <= cp.y() + 4; y++) if (!c.empty(x, y, z) && !c.get(x, y, z).startsWith("soul_lantern")) c.clear(x, y, z);
        // the rose window in the end wall: a round opening over the top of the ladder, a ring of stone round it
        int rs = k.mid();
        double rcy = galleryY + 2.5;
        for (int s = rs - 4; s <= rs + 4; s++) for (int y = galleryY - 1; y <= galleryY + 6; y++) {
            double d = Math.hypot(s - rs, (y - rcy) * 1.0);
            int x = k.wx(a1, s), z = k.wz(a1, s);
            if (y > galleryY && (d < 2.6 || Math.abs(s - rs) <= 1 && y <= galleryY + 3)) c.clear(x, y, z);
            else if (d < 3.6 && y > galleryY) c.set(x, y, z, "chiseled_polished_blackstone");
        }
    }

    /**
     * The great spire: a round tower from the clouds to far above the spiral, with ribs, slit windows and a copper
     * roof, on its own floating rock.
     */
    private static void spire(ParkourCourses k, PkCanvas c, int cx, int cz, int sp0) {
        int y0 = k.pads.get(sp0).y(), yTop = k.pads.get(sp0 + 16).y();
        long seed = 909;
        c.island(cx + 0.5, y0 - 30, cz + 0.5, 16, 30, "moss_block", "tuff", ROCK);
        for (int y = y0 - 32; y <= yTop + 16; y++) {
            double rad = 4.6 + (y < y0 - 10 ? (y0 - 10 - y) * 0.18 : 0);
            int R = (int) Math.ceil(rad) + 1;
            for (int dx = -R; dx <= R; dx++) for (int dz = -R; dz <= R; dz++) {
                double d = Math.hypot(dx, dz);
                if (d > rad) continue;
                double ang = Math.atan2(dz, dx);
                boolean rib = Math.floorMod((int) Math.round(ang / (Math.PI / 4)), 2) == 0 && d > rad - 1 && Math.abs(ang % (Math.PI / 4)) < 0.2;
                boolean slit = d > rad - 1 && (y - y0) % 9 == 4 && Math.abs(Math.sin(ang * 2)) > 0.95;
                c.soft(cx + dx, y, cz + dz, slit ? "soul_lantern" : rib ? "polished_blackstone_bricks" : d > rad - 1 ? PkCanvas.pick(cx + dx, y, cz + dz, seed, DEEP) : "deepslate");
            }
        }
        // the roof: a tall copper cone
        for (int h = 0; h <= 16; h++) {
            double rad = 5.6 * (1 - h / 17.0);
            for (int dx = -6; dx <= 6; dx++) for (int dz = -6; dz <= 6; dz++)
                if (Math.hypot(dx, dz) <= rad) c.set(cx + dx, yTop + 17 + h, cz + dz, h % 4 == 3 ? "waxed_weathered_cut_copper" : "waxed_oxidized_cut_copper");
        }
        c.set(cx, yTop + 34, cz, "lightning_rod[facing=up]");
        for (int dx = -6; dx <= 6; dx++) for (int dz = -6; dz <= 6; dz++) {
            double d = Math.hypot(dx, dz);
            if (d <= 5.8 && d > 4.6) {
                c.set(cx + dx, yTop + 16, cz + dz, "polished_blackstone_bricks");
                if ((dx + dz) % 2 == 0) c.set(cx + dx, yTop + 17, cz + dz, "polished_blackstone_brick_wall");
            }
        }
    }

    /** The finish: a little open temple of white columns with a copper dome, on a rock of its own. */
    private static void finishTemple(ParkourCourses k, PkCanvas c) {
        ParkourCourses.Pad f = k.last;
        ParkourCourses.Pad wide = new ParkourCourses.Pad(f.x1() - 2, f.z1() - 2, f.x2() + 2, f.z2() + 2, f.y(), false, false, "deco");
        k.taper(wide, 24, null, ROCK);
        for (int x = wide.x1(); x <= wide.x2(); x++) for (int z = wide.z1(); z <= wide.z2(); z++)
            if (x < f.x1() || x > f.x2() || z < f.z1() || z > f.z2()) c.set(x, f.y(), z, (x + z) % 2 == 0 ? "polished_deepslate" : "chiseled_deepslate");
        for (int[] o : new int[][]{{-2, -2}, {6, -2}, {-2, 6}, {6, 6}, {2, -2}, {2, 6}, {-2, 2}, {6, 2}}) {
            int x = f.x1() + o[0], z = f.z1() + o[1];
            if (o[0] == 2 || o[1] == 2) continue;
            for (int h = 1; h <= 5; h++) c.set(x, f.y() + h, z, h == 1 ? "chiseled_quartz_block" : "quartz_pillar[axis=y]");
        }
        for (int x = wide.x1(); x <= wide.x2(); x++) for (int z = wide.z1(); z <= wide.z2(); z++)
            if (x == wide.x1() || x == wide.x2() || z == wide.z1() || z == wide.z2()) c.set(x, f.y() + 6, z, "quartz_bricks");
        double cx = f.midX(), cz = f.midZ();
        for (int h = 0; h <= 5; h++) {
            double rad = Math.sqrt(Math.max(0, 25 - h * h * 1.0)) + 0.3;
            for (int x = wide.x1(); x <= wide.x2(); x++) for (int z = wide.z1(); z <= wide.z2(); z++)
                if (Math.hypot(x + 0.5 - cx, z + 0.5 - cz) <= rad && Math.hypot(x + 0.5 - cx, z + 0.5 - cz) > rad - 1.3) c.set(x, f.y() + 7 + h, z, "waxed_oxidized_cut_copper");
        }
        c.set((int) cx, f.y() + 13, (int) cz, "lightning_rod[facing=up]");
        c.set((int) cx, f.y() + 6, (int) cz, "iron_chain");
        c.set((int) cx, f.y() + 5, (int) cz, "soul_lantern[hanging=true]");
    }

    // ---------------------------------------------------------------- the sky

    /** The sea of clouds far below, a few islands far off on the horizon, and the waterfalls. */
    private static void scenery(ParkourCourses k, PkCanvas c) {
        long seed = 31337;
        for (int x = c.x0; x < c.x0 + c.sx; x++) for (int z = c.z0; z < c.z0 + c.sz; z++) {
            double v = PkCanvas.fbm(x * 0.025, z * 0.025, seed, 4);
            // thinning out towards the edges of the world, so the clouds have no straight border
            double edge = Math.min(Math.min(x - c.x0, c.x0 + c.sx - 1 - x), Math.min(z - c.z0, c.z0 + c.sz - 1 - z));
            v -= Math.max(0, 45 - edge) / 45.0 * 0.35;
            if (v < 0.47) continue;
            int th = (int) ((v - 0.47) * 22);
            for (int y = CLOUDS - th / 2; y <= CLOUDS + th / 2; y++)
                c.soft(x, y, z, y == CLOUDS + th / 2 && PkCanvas.hash(x, z, 2) < 0.3 ? "white_concrete_powder" : "white_wool");
            if (th > 4 && PkCanvas.hash(x, z, 3) < 0.25) c.soft(x, CLOUDS - th / 2 - 1, z, "light_gray_wool");
        }
        // far islands on the horizon
        Random r = new Random(seed);
        double mx = 0, mz = 0;
        for (ParkourCourses.Pad p : k.pads) {
            mx += p.midX();
            mz += p.midZ();
        }
        mx /= k.pads.size();
        mz /= k.pads.size();
        for (int i = 0; i < 9; i++) {
            double ang = i * Math.PI * 2 / 9 + r.nextDouble() * 0.4;
            double dist = 105 + r.nextInt(30);
            double cx = mx + Math.cos(ang) * dist, cz = mz + Math.sin(ang) * dist;
            if (cx < c.x0 + 20 || cx > c.x0 + c.sx - 20 || cz < c.z0 + 20 || cz > c.z0 + c.sz - 20) continue;
            double rad = 12 + r.nextInt(10);
            if (!clearOfCourse(k, cx, cz, rad, 14)) continue;
            int top = 95 + r.nextInt(50);
            c.island(cx, top, cz, rad, rad * 2.4, "grass_block", "dirt", ROCK);
            int tx = (int) cx, tz = (int) cz;
            if (r.nextBoolean()) {
                int ty = top + 18 + r.nextInt(10);
                c.tower(tx, tz, 4, top + 1, ty, 3, DEEP, "iron_bars");
                for (int h = 0; h <= 6; h++) for (int dx = -5; dx <= 5; dx++) for (int dz = -5; dz <= 5; dz++)
                    if (Math.hypot(dx, dz) <= 4.6 * (1 - h / 7.0)) c.set(tx + dx, ty + 1 + h, tz + dz, "waxed_oxidized_cut_copper");
            } else {
                for (int t = 0; t < 4; t++) c.darkOak(tx - 5 + r.nextInt(10), top + 1, tz - 5 + r.nextInt(10), 5 + r.nextInt(3), r.nextBoolean() ? "azalea_leaves" : "dark_oak_leaves");
            }
            falls.add(new int[]{(int) (cx + rad - 1), top, tz});
        }
        for (int[] f : falls) {
            int x = f[0], z = f[2];
            int g = f[1];
            if (c.empty(x, g, z)) {
                // find the island's edge nearest
                c.set(x, g, z, "water");
            }
            for (int y = g - 1; y > CLOUDS + 2; y--) {
                if (!c.empty(x, y, z)) break;
                c.set(x, y, z, "water[level=8]");
            }
        }
    }
}
