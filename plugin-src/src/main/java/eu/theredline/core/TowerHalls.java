package eu.theredline.core;

import eu.theredline.core.TowerArch.Bay;
import eu.theredline.core.TowerArch.Floor;
import eu.theredline.core.TowerBuild.Plan;
import eu.theredline.core.TowerBuild.Theme;

import java.util.Random;

import static eu.theredline.core.TowerArch.H;
import static eu.theredline.core.TowerArch.L;
import static eu.theredline.core.TowerArch.M;
import static eu.theredline.core.TowerArch.candles;
import static eu.theredline.core.TowerArch.stair;

/**
 * Every room of Roguelike Tower, drawn with {@link TowerArch}. Each one is a real place with one idea, laid out evenly
 * on both sides of the way from the entrance (south) to the gate (north): an open middle to fight in, cover at the
 * sides, the focal point ahead. Chance never moves anything - it only picks a cracked brick here and there.
 */
final class TowerHalls {
    private TowerHalls() {
    }

    /** Draws the plan's room. */
    static void draw(Plan pl, Random r) {
        TowerArch a = new TowerArch(pl, r);
        switch (pl.layout) {
            case GATEHOUSE -> gatehouse(a);
            case CHAPEL -> chapel(a);
            case BARRACKS -> barracks(a);
            case VARN_HALL -> varnHall(a);
            case OSSUARY -> ossuary(a);
            case FLOODED_NAVE -> floodedNave(a);
            case FAMILY_TOMB -> familyTomb(a);
            case MORRA_SANCTUM -> morraSanctum(a);
            case SMELTERY -> smeltery(a);
            case ANVIL_HALL -> anvilHall(a);
            case MAGMA_WORKS -> magmaWorks(a);
            case IGNAR_FOUNDRY -> ignarFoundry(a);
            case ORRERY -> orrery(a);
            case LIBRARY -> library(a);
            case GEODE -> geode(a);
            case KAEL_DOME -> kaelDome(a);
            case BANQUET -> banquet(a);
            case TREASURY -> treasury(a);
            case GALLERY -> gallery(a);
            case THRONE_ROOM -> throneRoom(a);
            case GAUNTLET -> gauntlet(a);
            case PARKOUR -> parkour(a, r);
            case CRYSTALS -> crystals(a);
            case RUNES -> runes(a);
            case MIRRORS -> mirrors(a);
            case SHRINE -> shrine(a);
        }
        a.finish();
    }

    /** The bays of a phase's walls: what alternates with what. */
    private static void frame(TowerArch a, Floor f) {
        switch (a.theme) {
            case RUINS, CROWN -> a.frame(f, Bay.WINDOW, Bay.BANNER);
            case CRYPT, FORGE, ASTRAL -> a.frame(f, Bay.NICHE, Bay.BANNER);
        }
    }

    /** The corners of a room, behind whatever stands there. */
    private static void cornerNooks(TowerArch a) {
        a.qnook(3, 3, 0);
        a.qnook(2, 5, 3);
        a.qnook(5, 2, 0);
    }

    // ================================================================ 1 - the fallen citadel

    /** The yard of the citadel: a watch tower in every corner, the well in the middle, low walls to duck behind. */
    private static void gatehouse(TowerArch a) {
        frame(a, Floor.GRID);
        // the towers: five by five, a door towards the yard, battlements
        a.block(5, 5, 9, 9, 8);
        a.qbox(5, 9, 5, 9, 9, 9, a.st.beam());
        for (int i = 5; i <= 9; i += 2) {
            a.q(i, 10, 5, a.st.rail());
            a.q(i, 10, 9, a.st.rail());
            a.q(5, 10, i, a.st.rail());
            a.q(9, 10, i, a.st.rail());
        }
        a.q(7, 10, 7, "campfire[lit=true]");
        a.q(9, 1, 7, "spruce_door[facing=west,half=lower,hinge=left]");
        a.q(9, 2, 7, "spruce_door[facing=west,half=upper,hinge=left]");
        a.q(10, 4, 7, a.banner("east"));
        a.q(10, 3, 6, "wall_torch[facing=east]");
        a.q(10, 3, 8, "wall_torch[facing=east]");
        a.q(7, 6, 10, a.banner("south"));
        a.q(7, 3, 9, "iron_bars");
        // the well
        a.box(M - 2, 1, M - 2, M + 2, 1, M + 2, a.st.base());
        a.box(M - 1, 1, M - 1, M + 1, 1, M + 1, "water");
        a.q(M - 2, 2, M - 2, "spruce_fence");
        a.q(M - 2, 3, M - 2, "spruce_fence");
        a.q(M - 2, 4, M - 2, "spruce_fence");
        for (int x = M - 3; x <= M + 3; x++) for (int z = M - 3; z <= M + 3; z++) a.set(x, 5, z, "spruce_slab[type=bottom]");
        for (int x = M - 1; x <= M + 1; x++) for (int z = M - 1; z <= M + 1; z++) a.set(x, 5, z, "spruce_planks");
        a.set(M, 4, M, "lantern[hanging=true]");
        // cover: an angle of low wall before every tower
        a.cover(13, 13, 15, 13);
        a.cover(13, 14, 13, 15);
        // stores by the side walls
        a.m(4, 1, M, "hay_block[axis=y]");
        a.m(4, 2, M, "hay_block[axis=y]");
        a.q(4, 1, M - 1, "hay_block[axis=y]");
        a.q(4, 1, M - 2, "barrel[facing=up]");
        a.post(12, 18);
        a.qnook(3, 7, 3);
        a.qnook(7, 3, 0);
        a.qnook(3, 3, 0);
    }

    /** The chapel: a nave between two rows of columns, pews facing the altar, the rose window over the gate. */
    private static void chapel(TowerArch a) {
        frame(a, Floor.NAVE);
        for (int z : new int[]{8, 14, 20}) a.column(11, z);
        for (int z : new int[]{8, 14, 20, 26}) a.arch(11, z, z + 6, 9);
        // the altar on its step
        a.dais(M - 5, 5, M + 5, 9, 1, a.st.accent());
        a.mbox(M - 1, 2, 6, M, 2, 6, a.st.cap());
        a.mbox(M - 1, 3, 6, M, 3, 6, "white_carpet");
        a.m(M - 1, 4, 6, "air");
        a.m(M - 3, 2, 6, a.st.cap());
        a.m(M - 3, 3, 6, candles(4));
        a.m(M - 5, 2, 8, a.st.rail());
        a.m(M - 5, 3, 8, a.lamp(false));
        // the pews, looking north, the aisle free
        for (int z : new int[]{17, 21, 25, 29})
            for (int x = 14; x <= 16; x++) a.m(x, 1, z, "spruce_stairs[facing=south,half=bottom]");
        rose(a);
        a.qnook(3, 11, 3);
        a.qnook(3, 17, 3);
        a.nook(3, 3, 0);
        a.nook(3, L - 3, 2);
    }

    /** A round window high over the exit. */
    private static void rose(TowerArch a) {
        for (int dx = 0; dx <= 3; dx++)
            for (int dy = -2; dy <= 2; dy++) {
                if (dx * dx + dy * dy > 10) continue;
                a.m(M - dx, 12 + dy - 1, 0, dx == 0 && dy == 0 ? a.st.glow() : (dx + Math.abs(dy)) % 2 == 0 ? "red_stained_glass_pane" : "yellow_stained_glass_pane");
            }
    }

    /** The barracks: bunks in partitioned bays along both walls, the training ring in the middle, long tables. */
    private static void barracks(TowerArch a) {
        frame(a, Floor.GRID);
        for (int z : new int[]{8, 14, 20}) {
            for (int x = 1; x <= 6; x++) for (int y = 1; y <= 3; y++) a.q(x, y, z, x == 6 ? "stripped_spruce_log[axis=y]" : "spruce_planks");
            for (int x = 1; x <= 6; x++) a.q(x, 4, z, "spruce_slab[type=bottom]");
            a.q(6, 4, z, "lantern[hanging=false]");
        }
        // a bed, a chest and a shelf in every bay
        for (int z : new int[]{5, 11, 17}) {
            a.q(2, 1, z + 1, "red_bed[part=head,facing=west]");
            a.q(3, 1, z + 1, "red_bed[part=foot,facing=west]");
            a.q(2, 1, z - 1, "barrel[facing=up]");
            a.q(2, 2, z - 1, candles(3));
        }
        // the ring: posts with ropes, open in the middle of every side
        for (int x = M - 6; x <= M + 6; x++) for (int z = M - 6; z <= M + 6; z++) a.set(x, 0, z, Math.max(Math.abs(x - M), Math.abs(z - M)) == 6 ? "stripped_spruce_log[axis=y]" : "packed_mud");
        for (int i = 0; i <= 3; i++) {
            a.q(M - 7, 1, M - 7 + i, "spruce_fence");
            a.q(M - 7 + i, 1, M - 7, "spruce_fence");
        }
        a.q(M - 7, 2, M - 7, "spruce_fence");
        a.q(M - 7, 3, M - 7, "lantern[hanging=false]");
        // tables with stools
        for (int x = 10; x <= 12; x++) a.q(x, 1, 6, "spruce_slab[type=top]");
        for (int x = 10; x <= 12; x += 2) {
            a.q(x, 1, 5, "spruce_stairs[facing=north,half=bottom]");
            a.q(x, 1, 7, "spruce_stairs[facing=south,half=bottom]");
        }
        a.q(11, 2, 6, candles(3));
        // targets for the archers
        a.m(10, 1, M, "hay_block[axis=y]");
        a.m(10, 2, M, "target");
        a.qnook(4, 9, 0);
        a.qnook(4, 15, 0);
        a.qnook(4, 3, 0);
    }

    /** Captain Varn's hall: great columns along both sides, an open floor with his emblem, his seat on two steps. */
    private static void varnHall(TowerArch a) {
        frame(a, Floor.RINGS);
        for (int z : new int[]{8, 14, 20}) a.column(8, z);
        for (int z : new int[]{8, 14, 20, 26}) a.arch(8, z, z + 6, 9);
        a.dais(M - 4, 5, M + 4, 8, 2, a.st.accent());
        throne(a, 5, 3, a.st.base(), "spruce_stairs", "red");
        a.brazier(13, 13);
        a.chandelier(14, 14, 4);
        a.pl.boss = new int[]{M, 3, 7};
        a.qnook(3, 11, 3);
        a.qnook(3, 17, 3);
        a.nook(3, 3, 0);
    }

    /** A seat of honour facing the room, with a tall back and a banner either side. */
    private static void throne(TowerArch a, int z, int y, String frame, String seat, String cloth) {
        a.set(M, y, z, stair(seat, "north", false));
        a.m(M - 1, y, z, a.st.cap());
        for (int k = 0; k <= 4; k++) a.m(M, y + k, z - 1, k == 4 ? a.st.cap() : cloth + "_wool");
        for (int k = 0; k <= 3; k++) a.m(M - 1, y + k, z - 1, frame);
        a.m(M - 1, y + 4, z - 1, a.lamp(false));
    }

    // ================================================================ 2 - the drowned crypts

    /** The ossuary: four great piers of bones carry the vault, a ring of candles in the middle. */
    private static void ossuary(TowerArch a) {
        frame(a, Floor.CHECK);
        for (int x = 9; x <= 13; x++)
            for (int z = 9; z <= 13; z++)
                for (int y = 1; y < H; y++) {
                    boolean corner = (x == 9 || x == 13) && (z == 9 || z == 13), face = x == 9 || x == 13 || z == 9 || z == 13;
                    String d = y == 1 || y >= H - 2 ? a.st.base() : corner ? a.st.column() : !face ? a.st.wall()
                            : y == 7 ? a.st.cap() : y > 7 ? a.st.wall() : (x + z + y) % 2 == 0 ? "bone_block[axis=y]" : "bone_block[axis=" + (z == 9 || z == 13 ? "x" : "z") + "]";
                    a.q(x, y, z, d);
                }
        for (int i = 9; i <= 13; i++) {
            a.q(i, H - 3, 8, stair(a.st.stairs(), "south", true));
            a.q(i, H - 3, 14, stair(a.st.stairs(), "north", true));
            a.q(8, H - 3, i, stair(a.st.stairs(), "east", true));
            a.q(14, H - 3, i, stair(a.st.stairs(), "west", true));
        }
        // skulls on a shelf round every pier
        a.q(14, 4, 11, "skeleton_wall_skull[facing=east]");
        a.q(11, 4, 14, "skeleton_wall_skull[facing=south]");
        a.q(14, 3, 9, "soul_wall_torch[facing=east]");
        a.q(9, 3, 14, "soul_wall_torch[facing=south]");
        // the candle ring
        a.q(M - 1, 0, M - 1, a.st.glow());
        for (int i = 0; i < 16; i++) {
            double t = Math.PI * 2 * i / 16;
            int x = (int) Math.round(M + Math.cos(t) * 4), z = (int) Math.round(M + Math.sin(t) * 4);
            a.set(x, 1, z, candles(1 + i % 2 * 2));
        }
        // stone coffins in the side aisles
        coffin(a, 4, 17, true);
        coffin(a, 17, 4, false);
        a.qnook(7, 11, 1);
        a.qnook(11, 7, 2);
        cornerNooks(a);
    }

    /** A stone coffin (three long), in all quarters. */
    private static void coffin(TowerArch a, int x, int z, boolean alongZ) {
        for (int k = -1; k <= 1; k++) {
            int cx = alongZ ? x : x + k, cz = alongZ ? z + k : z;
            a.q(cx, 1, cz, a.st.base());
            a.q(cx, 2, cz, "polished_tuff_slab[type=bottom]");
        }
    }

    /** The flooded nave: a stone way in the middle, a channel on each side, three bridges over it, columns on the bank. */
    private static void floodedNave(TowerArch a) {
        frame(a, Floor.NAVE);
        for (int x = 7; x <= 12; x++)
            for (int z = 4; z <= M; z++) {
                boolean bridge = Math.abs(z - 11) <= 1 || Math.abs(z - M) <= 1;
                if (!bridge) {
                    a.q(x, 0, z, "water");
                    a.q(x, -1, z, (x + z) % 5 == 0 ? a.st.glow() : a.st.joint());
                } else a.q(x, 0, z, z == 11 || z == M ? a.st.accent() : a.st.joint());
            }
        for (int z = 3; z <= M; z++) {
            boolean bridge = Math.abs(z - 11) <= 1 || Math.abs(z - M) <= 1;
            a.q(6, 0, z, a.st.joint());
            a.q(13, 0, z, a.st.joint());
            if (!bridge) a.q(13, 1, z, z % 2 == 0 ? a.st.rail() : a.slab(false));
        }
        for (int z : new int[]{8, 14}) a.pillar(14, z);
        a.pillar(5, 8);
        a.pillar(5, 14);
        a.chandelier(M, 11, 4);
        a.qnook(3, 8, 3);
        a.qnook(3, 14, 3);
        cornerNooks(a);
    }

    /** The family tomb: coffins under slabs in two rows, the founder's on a platform in the middle. */
    private static void familyTomb(TowerArch a) {
        frame(a, Floor.GRID);
        for (int z : new int[]{11, 17}) tomb(a, 11, z);
        tomb(a, 5, 11);
        tomb(a, 5, 17);
        a.dais(M - 2, M - 3, M + 2, M + 3, 1, a.st.accent());
        for (int z = M - 1; z <= M + 1; z++) {
            a.set(M, 2, z, a.st.cap());
            a.set(M, 3, z, "polished_tuff_slab[type=bottom]");
        }
        a.q(M - 2, 2, M - 3, a.st.rail());
        a.q(M - 2, 3, M - 3, a.lamp(false));
        a.column(8, 5);
        a.chandelier(14, 11, 4);
        a.qnook(3, 14, 3);
        a.nook(3, M, 3);
        a.qnook(3, 8, 3);
        cornerNooks(a);
    }

    /** A tomb: a stone chest three by two and a half with its lid and candles at the head. */
    private static void tomb(TowerArch a, int x, int z) {
        for (int dx = -1; dx <= 1; dx++) {
            a.q(x + dx, 1, z, a.st.cap());
            a.q(x + dx, 2, z, "polished_tuff_slab[type=bottom]");
        }
        a.q(x - 1, 1, z - 1, stair(a.st.stairs(), "south", false));
        a.q(x, 1, z - 1, stair(a.st.stairs(), "south", false));
        a.q(x + 1, 1, z - 1, stair(a.st.stairs(), "south", false));
        a.q(x - 1, 1, z + 1, stair(a.st.stairs(), "north", false));
        a.q(x, 1, z + 1, stair(a.st.stairs(), "north", false));
        a.q(x + 1, 1, z + 1, stair(a.st.stairs(), "north", false));
    }

    /** Morra's sanctum: a round island, a ring of water with four bridges, columns standing outside it. */
    private static void morraSanctum(TowerArch a) {
        frame(a, Floor.RINGS);
        for (int x = 1; x < L; x++)
            for (int z = 1; z < L; z++) {
                double d = Math.hypot(x - M, z - M);
                boolean bridge = Math.abs(x - M) <= 2 || Math.abs(z - M) <= 2;
                if (d > 12.5 && d < 15.5 && !bridge) {
                    a.set(x, 0, z, "water");
                    a.set(x, -1, z, (x * 7 + z * 7) % 6 == 0 ? a.st.glow() : a.st.joint());
                } else if (Math.abs(d - 12) <= 0.6 || Math.abs(d - 16) <= 0.6) a.set(x, 0, z, a.st.accent());
            }
        a.set(M, 0, M, a.st.glow());
        a.q(M - 6, 0, M, a.st.glow());
        a.q(M, 0, M - 6, a.st.glow());
        a.column(6, 6);
        a.pillar(4, 12);
        a.pillar(12, 4);
        a.brazier(9, 9);
        a.chandelier(14, 14, 4);
        a.pl.boss = new int[]{M, 1, 13};
        a.qnook(3, 5, 0);
        a.qnook(5, 3, 0);
        a.qnook(2, 9, 3);
    }

    // ================================================================ 3 - the infernal forge

    /** The smeltery: furnaces in the walls, lava running under glass on both sides, a crucible in every quarter. */
    private static void smeltery(TowerArch a) {
        frame(a, Floor.GRID);
        for (int z = 3; z <= M; z++) for (int x = 6; x <= 7; x++) glass(a, x, z);
        for (int z = 2; z <= M; z++) {
            a.q(5, 0, z, a.st.accent());
            a.q(8, 0, z, a.st.accent());
        }
        // the crucibles: a stone bowl of lava on legs, a chain over it
        for (int x = 11; x <= 15; x++)
            for (int z = 11; z <= 15; z++) {
                boolean rim = x == 11 || x == 15 || z == 11 || z == 15, corner = (x == 11 || x == 15) && (z == 11 || z == 15);
                if (corner) continue;
                a.q(x, 1, z, a.st.base());
                a.q(x, 2, z, rim ? a.st.wall() : "lava");
                if (rim) a.q(x, 3, z, a.slab(false));
            }
        for (int y = H - 1; y >= 8; y--) a.q(13, y, 13, "iron_chain[axis=y]");
        a.q(13, 7, 13, "cauldron");
        a.column(14, 6);
        // ore stores by the walls
        a.q(3, 1, 11, "raw_iron_block");
        a.q(3, 2, 11, "raw_iron_block");
        a.q(3, 1, 12, "raw_copper_block");
        a.q(3, 1, 10, "coal_block");
        a.qnook(3, 13, 0);
        a.qnook(13, 9, 2);
        cornerNooks(a);
    }

    /** Lava behind a glass floor: it glows, nobody falls in. */
    private static void glass(TowerArch a, int x, int z) {
        a.q(x, 0, z, "orange_stained_glass");
        a.q(x, -1, z, "lava");
        a.q(x, -2, z, a.st.floor());
    }

    /** The anvil hall: a smith's hearth in every quarter, all facing the open middle. */
    private static void anvilHall(TowerArch a) {
        frame(a, Floor.CHECK);
        // the hearth: a chimney with the fire open to the middle
        for (int x = 8; x <= 10; x++)
            for (int z = 8; z <= 10; z++)
                for (int y = 1; y < H; y++) a.q(x, y, z, y == 1 || y == 5 || y == H - 1 ? a.st.base() : y < 5 ? "nether_bricks" : (x == 9 || z == 9) ? "nether_bricks" : "air");
        a.q(10, 2, 9, "campfire[lit=true]");
        a.q(9, 2, 10, "campfire[lit=true]");
        a.q(10, 3, 9, "air");
        a.q(9, 3, 10, "air");
        a.q(11, 5, 9, stair(a.st.stairs(), "west", true));
        a.q(9, 5, 11, stair(a.st.stairs(), "north", true));
        // his things round it
        a.q(13, 1, 9, "anvil[facing=north]");
        a.q(9, 1, 13, "anvil[facing=east]");
        a.q(12, 1, 6, "water_cauldron[level=3]");
        a.q(6, 1, 12, "grindstone[face=floor,facing=north]");
        a.q(8, 1, 6, "smithing_table");
        a.q(6, 1, 8, "barrel[facing=up]");
        // the emblem of the guild in the floor
        for (int d = 0; d <= 5; d++) a.q(M - d, 0, M - 5 + d, a.st.accent());
        a.set(M, 0, M, a.st.glow());
        a.chandelier(M, 11, 4);
        a.chandelier(11, M, 4);
        a.qnook(7, 9, 1);
        a.qnook(9, 7, 2);
        a.qnook(3, 15, 3);
        cornerNooks(a);
    }

    /** The magma works: a great pool under glass in the middle, a raised gallery with steps along both sides. */
    private static void magmaWorks(TowerArch a) {
        frame(a, Floor.GRID);
        for (int x = M - 5; x <= M; x++)
            for (int z = M - 5; z <= M; z++) {
                double d = Math.hypot(x - M, z - M);
                if (d <= 4.6) glass(a, x, z);
                else if (d <= 5.9) a.q(x, 0, z, a.st.accent());
            }
        // the galleries: two high, steps at both ends and in the middle
        for (int z = 8; z <= M; z++)
            for (int x = 1; x <= 6; x++) {
                a.q(x, 1, z, x == 6 ? a.st.base() : a.st.wall());
                a.q(x, 2, z, x == 6 ? a.st.cap() : a.st.joint());
            }
        for (int x = 1; x <= 6; x++) {
            a.q(x, 2, 7, stair(a.st.stairs(), "south", false));
            a.q(x, 1, 7, a.st.base());
            a.q(x, 1, 6, stair(a.st.stairs(), "south", false));
        }
        for (int z = M - 2; z <= M; z++) {
            a.q(7, 2, z, stair(a.st.stairs(), "west", false));
            a.q(7, 1, z, a.st.base());
            a.q(8, 1, z, stair(a.st.stairs(), "west", false));
        }
        for (int z = 8; z <= M - 3; z++) a.q(6, 3, z, a.st.rail());
        a.q(6, 4, 8, a.lamp(false));
        a.q(6, 4, M - 3, a.lamp(false));
        // pilasters stand on the gallery again
        for (int z : new int[]{8, 14, 20}) for (int y = 3; y <= 7; y++) a.q(1, y, z, a.st.pilaster());
        a.column(12, 10);
        // the ladle over the pool
        for (int y = H - 1; y >= 11; y--) a.set(M, y, M, "iron_chain[axis=y]");
        for (int x = M - 1; x <= M + 1; x++) for (int z = M - 1; z <= M + 1; z++) a.set(x, 10, z, "iron_block");
        for (int x = M - 1; x <= M + 1; x++) for (int z = M - 1; z <= M + 1; z++) if (x != M || z != M) a.set(x, 11, z, "polished_blackstone_wall");
        a.set(M, 11, M, "lava");
        a.set(M, 12, M, "iron_chain[axis=y]");
        a.qnook(12, 8, 2);
        a.qnook(9, 9, 0);
        cornerNooks(a);
    }

    /** Ignar's foundry: two furnaces as tall as the hall either side of the gate, a ring of lava under the arena's edge. */
    private static void ignarFoundry(TowerArch a) {
        frame(a, Floor.RINGS);
        for (int x = 1; x < L; x++)
            for (int z = 1; z < L; z++) {
                double d = Math.hypot(x - M, z - M);
                if (d > 13.5 && d < 15.5 && x <= M && z <= M) glass(a, x, z);
                else if (Math.abs(d - 13) <= 0.5 || Math.abs(d - 16) <= 0.5) a.set(x, 0, z, a.st.accent());
            }
        // the furnaces in the northern corners, the same in the southern ones, their fires towards the arena
        for (int x = 2; x <= 7; x++)
            for (int z = 2; z <= 7; z++)
                for (int y = 1; y < H; y++) {
                    boolean out = x == 7 || z == 7;
                    int step = y > 10 ? 1 : 0;
                    if (x > 7 - step || z > 7 - step || x + z > 13 - step) continue;
                    a.q(x, y, z, y == 1 || y == 6 || y == 11 ? a.st.base() : (x + z == 13 - step || out) ? "nether_bricks" : a.st.wall());
                }
        for (int y = 2; y <= 4; y++) {
            a.q(7, y, 6, "iron_bars");
            a.q(6, y, 7, "iron_bars");
            a.q(6, y, 6, y == 2 ? "lava" : "air");
        }
        a.brazier(11, 11);
        a.pillar(8, 14);
        a.pillar(14, 8);
        a.chandelier(14, 14, 4);
        // his anvil before the gate
        a.dais(M - 3, 6, M + 3, 7, 1, a.st.accent());
        a.m(M - 3, 2, 6, a.st.cap());
        a.m(M - 3, 3, 6, a.lamp(false));
        a.pl.boss = new int[]{M, 1, 11};
        a.qnook(3, 17, 3);
        a.qnook(8, 3, 0);
        a.qnook(3, 9, 0);
    }

    // ================================================================ 4 - the astral observatory

    /** The orrery: the orbits in the floor, the sun and the planets hanging over them, eight pillars round. */
    private static void orrery(TowerArch a) {
        frame(a, Floor.RINGS);
        // the sun
        ball(a, M, 10, M, 2, "ochre_froglight");
        for (int y = H - 1; y > 12; y--) a.set(M, y, M, "iron_chain[axis=y]");
        // four planets on the second orbit, four small ones on the first
        planet(a, 11, 11, 9, "amethyst_block", 1);
        planet(a, M - 6, M, 8, "lapis_block", 0);
        planet(a, M, M - 6, 8, "smooth_quartz", 0);
        a.pillar(8, 14);
        a.pillar(14, 8);
        a.set(M, 0, M, a.st.glow());
        for (int[] p : new int[][]{{M - 12, M}, {M, M - 12}, {M - 6, M}, {M, M - 6}}) a.q(p[0], 0, p[1], a.st.glow());
        a.cover(5, 5, 7, 5);
        a.cover(5, 6, 5, 7);
        a.qnook(3, 14, 3);
        a.nook(3, M, 3);
        cornerNooks(a);
    }

    private static void ball(TowerArch a, int cx, int cy, int cz, int rad, String d) {
        for (int x = -rad; x <= rad; x++) for (int y = -rad; y <= rad; y++) for (int z = -rad; z <= rad; z++) if (x * x + y * y + z * z <= rad * rad + 1) a.set(cx + x, cy + y, cz + z, d);
    }

    private static void planet(TowerArch a, int x, int z, int y, String d, int rad) {
        for (int yy = H - 1; yy > y + rad; yy--) a.q(x, yy, z, "iron_chain[axis=y]");
        for (int dx = -rad; dx <= rad; dx++) for (int dy = -rad; dy <= rad; dy++) for (int dz = -rad; dz <= rad; dz++) if (Math.abs(dx) + Math.abs(dy) + Math.abs(dz) <= rad + 1) a.q(x + dx, y + dy, z + dz, d);
    }

    /** The library: shelves in straight rows on both sides, a reading room with desks down the middle. */
    private static void library(TowerArch a) {
        frame(a, Floor.NAVE);
        for (int x : new int[]{6, 11})
            for (int z = 7; z <= 16; z++) {
                boolean end = z == 7 || z == 16;
                for (int dx = 0; dx <= 1; dx++) {
                    for (int y = 1; y <= 5; y++) a.q(x + dx, y, z, y == 1 || end ? (y == 5 || y == 1 ? a.st.cap() : a.st.column()) : y == 5 ? "dark_oak_planks" : "bookshelf");
                    if (end) a.q(x + dx, 6, z, a.lamp(false));
                    else a.q(x + dx, 6, z, "dark_oak_slab[type=bottom]");
                }
            }
        // the desks
        for (int z : new int[]{10, 14}) {
            a.q(15, 1, z, "dark_oak_slab[type=top]");
            a.q(16, 1, z, "dark_oak_slab[type=top]");
            a.q(15, 2, z, candles(3));
            a.q(16, 1, z + 1, "dark_oak_stairs[facing=south,half=bottom]");
        }
        a.m(15, 1, M, "lectern[facing=east]");
        a.chandelier(M, 14, 4);
        a.chandelier(M, 8, 4);
        a.qnook(9, 9, 3);
        a.qnook(4, 11, 1);
        cornerNooks(a);
    }

    /** The geode: a crystal grows in every quarter and by the walls, their light runs along the veins in the floor. */
    private static void geode(TowerArch a) {
        frame(a, Floor.DIAMOND);
        crystal(a, 10, 10, 5);
        for (int d = 3; d <= 7; d++) a.q(10 + d, 0, 10 + d, d % 2 == 0 ? a.st.glow() : "amethyst_block");
        a.m(4, 1, M, "amethyst_block");
        a.m(4, 2, M, "amethyst_block");
        a.m(4, 3, M, "amethyst_cluster[facing=up]");
        a.q(4, 1, M - 1, "amethyst_block");
        a.q(4, 2, M - 1, "large_amethyst_bud[facing=up]");
        a.m(5, 1, M, "amethyst_cluster[facing=east]");
        a.set(M, 0, M, a.st.glow());
        a.chandelier(M, 11, 4);
        a.qnook(8, 6, 2);
        a.qnook(6, 8, 1);
        cornerNooks(a);
    }

    /** A crystal: a stepped foot of calcite, the amethyst rising out of it. In all quarters. */
    private static void crystal(TowerArch a, int cx, int cz, int h) {
        for (int x = -3; x <= 3; x++)
            for (int z = -3; z <= 3; z++) {
                int d = Math.abs(x) + Math.abs(z);
                if (d > 4 || Math.abs(x) == 3 && Math.abs(z) > 1 || Math.abs(z) == 3 && Math.abs(x) > 1) continue;
                a.q(cx + x, 0, cz + z, "smooth_basalt");
                if (d <= 2) {
                    int top = d == 0 ? h + 2 : d == 1 ? h : 2;
                    for (int y = 1; y <= top; y++) a.q(cx + x, y, cz + z, "amethyst_block");
                    a.q(cx + x, top + 1, cz + z, "amethyst_cluster[facing=up]");
                }
            }
    }

    /** Kael's dome: a ring of columns under a stepped dome, the great telescope behind him. */
    private static void kaelDome(TowerArch a) {
        frame(a, Floor.RINGS);
        // the dome: three rings stepping up under the ceiling
        for (int x = 1; x < L; x++)
            for (int z = 1; z < L; z++) {
                double d = Math.hypot(x - M, z - M);
                if (d > 17.4) for (int y = 11; y < H; y++) if (a.get(x, y, z).equals("air") || y == H - 1) a.set(x, y, z, a.st.wall());
                if (d > 15.4 && d <= 17.4) for (int y = 13; y < H; y++) a.set(x, y, z, a.st.wall());
            }
        for (int[] c : new int[][]{{6, 14}, {14, 6}, {9, 9}}) a.pillar(c[0], c[1]);
        a.q(6, 0, M, a.st.glow());
        a.q(M, 0, 8, a.st.glow());
        a.set(M, 0, M, a.st.glow());
        // the telescope on its step
        a.dais(M - 3, 5, M + 3, 7, 1, a.st.accent());
        a.box(M - 1, 2, 5, M + 1, 2, 5, a.st.cap());
        a.set(M, 3, 5, "polished_blackstone_wall");
        a.set(M, 4, 5, "copper_block");
        a.set(M, 5, 6, "copper_block");
        a.set(M, 6, 7, "copper_block");
        a.set(M, 7, 8, "purple_stained_glass");
        a.m(M - 3, 2, 5, a.st.cap());
        a.m(M - 3, 3, 5, "amethyst_cluster[facing=up]");
        a.qnook(3, 11, 3);
        a.pl.boss = new int[]{M, 1, 12};
        a.qnook(3, 17, 3);
        a.qnook(4, 4, 0);
    }

    // ================================================================ 5 - the redline crown

    /** The banquet: two long tables laid for a feast that never came, the red carpet between them. */
    private static void banquet(TowerArch a) {
        frame(a, Floor.GRID);
        runner(a, 2, L - 2, 2);
        for (int z = 7; z <= 16; z++) {
            a.q(11, 1, z, z == 7 || z == 16 ? "dark_oak_planks" : "dark_oak_slab[type=top]");
            a.q(12, 1, z, z == 7 || z == 16 ? "dark_oak_planks" : "dark_oak_slab[type=top]");
            if (z % 2 == 0 && z != 16) {
                a.q(10, 1, z, "dark_oak_stairs[facing=west,half=bottom]");
                a.q(13, 1, z, "dark_oak_stairs[facing=east,half=bottom]");
            }
        }
        for (int z : new int[]{8, 12}) a.q(11, 2, z, "red_candle[candles=4,lit=true]");
        a.q(12, 2, 10, "cake");
        a.q(12, 2, 14, "decorated_pot");
        a.pillar(7, 11);
        // a hearth in the middle of both side walls
        for (int z = M - 2; z <= M + 2; z++)
            for (int y = 1; y <= 7; y++) {
                boolean mouth = Math.abs(z - M) <= 1 && y >= 2 && y <= 4;
                a.m(2, y, z, mouth ? "air" : y == 5 || y == 7 ? a.st.cap() : a.st.base());
                if (mouth) a.m(1, y, z, y == 2 ? "campfire[lit=true]" : "nether_bricks");
            }
        a.chandelier(M, 11, 4);
        a.chandelier(11, M, 4);
        a.qnook(5, 11, 3);
        a.qnook(3, 16, 0);
        cornerNooks(a);
    }

    /** A carpet down the middle, {@code half} blocks to each side, with a border. */
    private static void runner(TowerArch a, int z1, int z2, int half) {
        for (int z = z1; z <= z2; z++) for (int x = M - half; x <= M + half; x++) a.set(x, 0, z, Math.abs(x - M) == half ? a.st.joint() : a.theme == Theme.CROWN ? "red_wool" : a.st.accent());
    }

    /** The treasury: the crown's gold stands locked in four cages, the vault's columns between them. */
    private static void treasury(TowerArch a) {
        frame(a, Floor.CHECK);
        for (int x = 8; x <= 12; x++)
            for (int z = 8; z <= 12; z++) {
                boolean rim = x == 8 || x == 12 || z == 8 || z == 12, corner = (x == 8 || x == 12) && (z == 8 || z == 12);
                a.q(x, 1, z, a.st.base());
                for (int y = 2; y <= 5; y++) a.q(x, y, z, corner ? a.st.pilaster() : rim ? "iron_bars" : "air");
                a.q(x, 6, z, rim ? a.st.base() : "iron_bars");
            }
        a.q(10, 2, 10, "gold_block");
        a.q(10, 3, 10, "gold_block");
        for (int[] d : new int[][]{{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) a.q(10 + d[0], 2, 10 + d[1], "gold_block");
        for (int i : new int[]{8, 12}) for (int k : new int[]{8, 12}) a.q(i, 7, k, a.lamp(false));
        a.column(14, 5);
        a.column(5, 14);
        // the seal in the middle of the floor
        for (int x = M - 3; x <= M + 3; x++) for (int z = M - 3; z <= M + 3; z++) {
            int d = Math.max(Math.abs(x - M), Math.abs(z - M));
            a.set(x, 0, z, d == 3 ? a.st.joint() : d == 0 ? a.st.glow() : a.st.accent());
        }
        a.chandelier(M, 14, 4);
        a.qnook(7, 10, 1);
        a.qnook(10, 7, 2);
        cornerNooks(a);
    }

    /** The gallery: relics under glass in two rows, a carpet to walk between them, columns behind. */
    private static void gallery(TowerArch a) {
        frame(a, Floor.GRID);
        runner(a, 2, L - 2, 2);
        String[] relic = {"heavy_core", "dragon_egg", "lodestone"};
        int i = 0;
        for (int z : new int[]{8, 14, 20}) {
            a.column(6, z);
            // a case: a plinth, glass on all sides, a slab over it
            for (int x = 12; x <= 14; x++)
                for (int dz = -1; dz <= 1; dz++) {
                    boolean mid = x == 13 && dz == 0;
                    a.q(x, 1, z + dz, mid || (x + dz) % 2 != 1 ? a.st.base() : a.st.cap());
                    if (mid) {
                        a.q(x, 2, z, relic[i]);
                        a.q(x, 3, z, "air");
                    } else {
                        a.q(x, 2, z + dz, "glass");
                        a.q(x, 3, z + dz, "glass");
                    }
                    a.q(x, 4, z + dz, mid ? a.st.glow() : a.slab(false));
                }
            i++;
        }
        a.chandelier(M, 11, 4);
        a.qnook(4, 8, 1);
        a.qnook(4, 14, 1);
        a.nook(3, M, 3);
        cornerNooks(a);
    }

    /** The throne room of the Redline Champion: the longest carpet, the tallest columns, the throne on three steps. */
    private static void throneRoom(TowerArch a) {
        frame(a, Floor.GRID);
        runner(a, 12, L - 2, 3);
        for (int z : new int[]{8, 14, 20}) a.column(8, z);
        for (int z : new int[]{8, 14, 20, 26}) a.arch(8, z, z + 6, 9);
        a.dais(M - 4, 5, M + 4, 7, 2, "red_wool");
        throne(a, 5, 3, "gold_block", "polished_blackstone_stairs", "red");
        a.brazier(12, 11);
        a.pl.boss = new int[]{M, 3, 7};
        a.chandelier(14, 14, 4);
        a.qnook(3, 11, 3);
        a.qnook(3, 17, 3);
        a.nook(3, 3, 0);
        a.nook(3, L - 3, 2);
    }

    // ================================================================ the mechanical rooms (every phase)

    /**
     * The corridor of traps: walls from end to end (no way round), seven grates across the floor whose halves burn in
     * turns, arrow slits between them.
     */
    private static void gauntlet(TowerArch a) {
        a.frame(Floor.GRID, Bay.PLAIN, Bay.PLAIN);
        int w = 12;
        for (int z = 1; z < L; z++)
            for (int y = 1; y < H; y++)
                for (int x = 1; x <= w; x++) {
                    if (x < w && x > 1 && y > 1) continue;
                    a.m(x, y, z, y == 1 || y == 8 || y == H - 1 ? a.st.base() : x == w && TowerArch.line(z) ? a.st.pilaster() : a.st.wall());
                }
        for (int x = 1; x < w; x++) for (int z = 1; z < L; z++) for (int y = 2; y < H; y++) a.m(x, y, z, "air");
        for (int z = 1; z < L; z++) {
            a.m(w + 1, H - 1, z, stair(a.st.stairs(), "west", true));
            for (int x = w + 1; x <= M; x++) a.m(x, 0, z, x == w + 1 ? a.st.joint() : a.st.floor());
        }
        int n = 0;
        for (int z = 6; z <= 30; z += 4, n++) {
            for (int x = w + 1; x < L - w; x++) {
                a.set(x, 0, z, "iron_trapdoor[half=top,open=false,facing=north]");
                a.set(x, -1, z, "magma_block");
                a.pl.vents.add(new int[]{x, 1, z, n, x < M ? 0 : x > M ? 1 : 2});
            }
            for (int x = w + 1; x < L - w; x++) for (int d = -1; d <= 1; d += 2) a.set(x, 0, z + d, a.st.joint());
            // a light marks the row at both walls
            a.m(w, 2, z, a.st.glow());
        }
        for (int z = 8; z <= 32; z += 4) {
            boolean west = z / 4 % 2 == 0;
            int x = west ? w : L - w;
            a.set(x, 2, z, "dispenser[facing=" + (west ? "east" : "west") + "]");
            a.pl.arrowSlits.add(new int[]{west ? x + 1 : x - 1, 2, z, west ? 1 : -1});
        }
        for (int z = 5; z <= 35; z += 6) {
            a.m(w + 1, 5, z, a.banner("east"));
            a.m(w + 1, 6, z + 3 > 35 ? z : z + 3, (a.theme == Theme.CRYPT || a.theme == Theme.ASTRAL ? "soul_wall_torch" : "wall_torch") + "[facing=east]");
        }
        // the start and the finish
        for (int x = w + 1; x < L - w; x++) for (int z = 34; z < L; z++) a.set(x, 0, z, a.st.accent());
        for (int x = w + 1; x < L - w; x++) for (int z = 1; z <= 4; z++) a.set(x, 0, z, a.st.accent());
        a.set(M, 1, 3, "heavy_weighted_pressure_plate");
        a.pl.finish = new int[]{M, 1, 3};
        a.nook(w + 1, 2, 0);
    }

    /**
     * The chasm: a bank at both ends and a path of platforms between them. Every jump is one a player can make (at most
     * three blocks of air, at most one up), the platform in the middle is the checkpoint.
     */
    private static void parkour(TowerArch a, Random r) {
        frame(a, Floor.GRID);
        int z0 = 7, z1 = L - 7;
        String deep = switch (a.theme) {
            case RUINS, CRYPT -> "water";
            case FORGE -> "lava";
            default -> "black_concrete";
        };
        for (int x = 1; x < L; x++)
            for (int z = z0; z <= z1; z++) {
                for (int y = -5; y <= 0; y++) a.set(x, y, z, "air");
                a.set(x, -7, z, a.st.base());
                a.set(x, -6, z, deep);
                boolean glow = deep.equals("black_concrete") && TowerArch.line(x + 3) && TowerArch.line(z + 3);
                if (glow) a.set(x, -6, z, a.st.glow());
            }
        for (int y = -7; y <= 0; y++) {
            for (int z = z0 - 1; z <= z1 + 1; z++) {
                a.m(0, y, z, y == 0 || y == -4 ? a.st.base() : a.st.wall());
                a.m(1, y, z, TowerArch.line(z) && y > -6 ? a.st.pilaster() : a.get(1, y, z));
            }
            for (int x = 0; x <= L; x++) {
                a.set(x, y, z0 - 1, y == 0 ? a.st.cap() : a.st.wall());
                a.set(x, y, z1 + 1, y == 0 ? a.st.cap() : a.st.wall());
            }
        }
        // the path: five platforms three by three, two blocks of air between them, a step to the side each time; one of
        // three ways (or its mirror image); from the forge on the steps are wider and climb
        int s = r.nextBoolean() ? 1 : -1, k = a.theme.ordinal() >= 2 ? 5 : 4, up = a.theme.ordinal() >= 2 ? 1 : 0;
        int[][] path = switch (r.nextInt(3)) {
            case 0 -> new int[][]{{0, 0, 30}, {k * s, up, 25}, {0, 1, 20}, {-k * s, 1 + up, 15}, {0, up, 10}};
            case 1 -> new int[][]{{k * s, 0, 30}, {0, up, 25}, {-k * s, 1, 20}, {0, 1 + up, 15}, {k * s, 1, 10}};
            default -> new int[][]{{-k * s, 0, 30}, {-k * s, 1, 25}, {0, 1, 20}, {k * s, 1 + up, 15}, {k * s, up, 10}};
        };
        for (int i = 0; i < path.length; i++) {
            int cx = M + path[i][0], y = path[i][1], cz = path[i][2];
            boolean cp = i == 2;
            for (int dx = -1; dx <= 1; dx++)
                for (int dz = -1; dz <= 1; dz++) {
                    a.set(cx + dx, y, cz + dz, cp ? (dx == 0 && dz == 0 ? a.st.glow() : "gold_block") : dx == 0 && dz == 0 ? a.st.cap() : a.st.base());
                    a.set(cx + dx, y - 1, cz + dz, dx == 0 && dz == 0 ? a.st.base() : stair(a.st.stairs(), dz < 0 ? "south" : dz > 0 ? "north" : dx < 0 ? "east" : "west", true));
                }
            // it hangs on chains from the ceiling
            if (!cp) for (int yy = y + 6; yy < H; yy++) a.set(cx, yy, cz, yy == y + 6 ? a.lamp(true) : "iron_chain[axis=y]");
            a.pl.path.add(new int[]{cx, y, cz});
            if (cp) a.pl.checkpoint = new int[]{cx, y + 1, cz};
        }
        a.pl.finish = new int[]{M, 1, 3};
        a.pl.pitTop = -1;
        a.nook(3, 3, 0);
        a.nook(9, 2, 0);
        a.pl.ambience.add(new int[]{M, -3, M});
    }

    // the riddles' halls: aisles behind columns on both sides, the riddle in the open middle, the floor leading to it

    private static void riddle(TowerArch a, Floor f) {
        frame(a, f);
        for (int z : new int[]{8, 14, 20}) a.column(8, z);
        for (int z : new int[]{8, 14, 20, 26}) a.arch(8, z, z + 6, 9);
        a.qnook(3, 8, 3);
        a.qnook(3, 14, 3);
        cornerNooks(a);
    }

    /** A line of floor stones from the middle to (x, z). */
    private static void ray(TowerArch a, int x, int z, String d) {
        int n = Math.max(Math.abs(x - M), Math.abs(z - M));
        for (int i = 3; i < n; i++) a.set(M + Math.round((x - M) * i / (float) n), 0, M + Math.round((z - M) * i / (float) n), d);
    }

    /** A round inlay in the floor. */
    private static void disc(TowerArch a, double r, String d, String rim) {
        for (int x = M - (int) r - 1; x <= M + r + 1; x++)
            for (int z = M - (int) r - 1; z <= M + r + 1; z++) {
                double q = Math.hypot(x - M, z - M);
                if (q <= r + 0.3) a.set(x, 0, z, q > r - 0.7 ? rim : d);
            }
    }

    /** The singing crystals: four over their pedestals in a half circle, whoever plays stands in the round in front of them. */
    private static void crystals(TowerArch a) {
        riddle(a, Floor.GRID);
        disc(a, 11, a.st.floor(), a.st.joint());
        int[][] at = {{12, 16}, {16, 12}, {24, 12}, {28, 16}};
        for (int[] c : at) ray(a, c[0], c[1], a.st.accent());
        disc(a, 3, a.st.accent(), a.st.cap());
        a.set(M, 0, M, a.st.glow());
        for (int i = 0; i < 4; i++) {
            int x = at[i][0], z = at[i][1];
            for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) a.set(x + dx, 0, z + dz, a.st.joint());
            a.set(x, 1, z, a.st.cap());
            a.set(x - 1, 1, z, stair(a.st.stairs(), "east", false));
            a.set(x + 1, 1, z, stair(a.st.stairs(), "west", false));
            a.set(x, 1, z - 1, stair(a.st.stairs(), "south", false));
            a.set(x, 1, z + 1, stair(a.st.stairs(), "north", false));
            a.pl.chests.add(new int[]{x, 1, z, i});
        }
        a.post(13, 7);
    }

    /** The forgotten runes: six stones in a ring looking at the middle, where the wanted rune floats over a low stone. */
    private static void runes(TowerArch a) {
        riddle(a, Floor.GRID);
        disc(a, 11, a.st.floor(), a.st.joint());
        int[][] at = {{13, 14}, {27, 14}, {29, M}, {27, 26}, {13, 26}, {11, M}};
        for (int i = 0; i < 6; i++) {
            ray(a, at[i][0], at[i][1], a.st.accent());
            for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) a.set(at[i][0] + dx, 0, at[i][1] + dz, dx == 0 && dz == 0 ? a.st.cap() : a.st.joint());
            a.pl.chests.add(new int[]{at[i][0], 1, at[i][1], i});
        }
        disc(a, 2, a.st.accent(), a.st.accent());
        a.set(M, 0, M, a.st.glow());
        a.dais(M, M, M, M, 1, a.st.cap());
        a.post(13, 7);
    }

    /** The hall of mirrors: the lanes the light may run along are laid in the floor, the mirrors stand where they cross. */
    private static void mirrors(TowerArch a) {
        riddle(a, Floor.GRID);
        for (int x = 10; x <= L - 10; x++) for (int z = TowerPuzzle.TO_Z - 2; z <= TowerPuzzle.FROM_Z + 2; z++) a.set(x, 0, z, a.st.floor());
        for (int l : TowerPuzzle.LANE) {
            for (int z = TowerPuzzle.TO_Z; z <= TowerPuzzle.FROM_Z; z++) a.set(l, 0, z, a.st.joint());
            for (int x = 10; x <= L - 10; x++) a.set(x, 0, l, a.st.joint());
        }
        int n = 0;
        for (int z : TowerPuzzle.LANE)
            for (int x : TowerPuzzle.LANE) {
                for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) a.set(x + dx, 0, z + dz, dx == 0 && dz == 0 ? a.st.cap() : a.st.accent());
                a.pl.chests.add(new int[]{x, 1, z, n++});
            }
    }

    /** The shrine: a round floor under one light, columns round it, the altar in the middle, three places for chests. */
    private static void shrine(TowerArch a) {
        frame(a, Floor.RINGS);
        a.column(9, 9);
        a.pillar(6, 15);
        a.pillar(15, 6);
        a.dais(M - 2, M - 2, M + 2, M + 2, 1, a.st.accent());
        a.set(M, 2, M, a.st.cap());
        // (what stands on it is a model and depends on what the room is for: TowerGame)
        a.set(M, 3, M, "barrier");
        a.pl.altar = new int[]{M, 3, M};
        a.q(M - 2, 2, M - 2, candles(4));
        for (int[] c : new int[][]{{M - 8, M}, {M, M - 8}, {M + 8, M}}) {
            for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) a.set(c[0] + dx, 0, c[1] + dz, a.st.accent());
            a.pl.chests.add(new int[]{c[0], 1, c[1]});
        }
        a.chandelier(M, M, 4);
        a.pl.ambience.add(new int[]{M, 5, M});
        cornerNooks(a);
    }
}
