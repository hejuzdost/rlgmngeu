package eu.theredline.core;

import static eu.theredline.core.HubArt.patch;
import static eu.theredline.core.HubArt.slab;
import static eu.theredline.core.HubArt.slabTop;
import static eu.theredline.core.HubArt.stairs;
import static eu.theredline.core.HubArt.under;

/**
 * Redline Plaza, the lobby: a floating island drawn from code (local coordinates, x east, z south, the axis of the
 * plaza is x = 0). A player arrives on the dais at z = 14 looking north, and a glowing red line in the paving leads
 * from there to everything:
 *
 * <pre>
 *            the Redline Gate (REDLINE GAMING)            z -38
 *   five stages with the Redline Originals, each with its own scenery
 *  arcade of      the medallion (R)      arcade of
 *  minigames      the spawn dais         worlds and building, the way to the lake
 *            the Mystery Crate rotunda                    z  42
 *  shops          (west and east)         community
 *            the Hall of Fame                             z  62
 * </pre>
 */
final class HubPlaza {
    /** The paving's top block; players walk at F + 1. */
    static final int F = 100;
    static final int SPAWN_Z = 14, MED_Z = -2, CRATE_Z = 42, HALL_Z = 60;
    /** The five stages of the Redline Originals: x and z of their middle. */
    static final int[][] STAGE = {{0, -22}, {-10, -21}, {10, -21}, {-20, -18}, {20, -18}};
    /** The middles of the six bays of an arcade (z) and of the podiums in them (x, mirrored). */
    static final int[] BAY = {-8, -2, 4, 10, 16, 22};
    static final int BAY_X = 28;
    /** Stalls of the south court (z); they stand at x = ±STALL_X. */
    static final int[] STALL = {33, 39, 45, 51};
    static final int STALL_X = 17;
    static final int LAKE_X = 48, LAKE_Z = 42;
    static final int GATE_Z = -38;
    /** The two boards in front of the dais (x mirrored). */
    static final int BOARD_X = 11, BOARD_Z = 1;
    /** The middle of the two signboards over the stalls (x mirrored, the row their name is on), the logo over the hall's door (its top row). */
    static final int SIGN_X = 21, SIGN_Y = 109, SIGN_Z = 42, LOGO_TOP = F + 19;

    /** The line that gives the server its name; the light in and behind things; the red windows and what lights them. */
    private static final String LINE = "redstone_block", GLOW = "shroomlight", PANE = "red_stained_glass", RED_LIGHT = "pearlescent_froglight[axis=y]", LIGHT = "light[level=15]";
    private static final long SEED = 2612;

    final HubArt a;
    final PkCanvas c;

    private HubPlaza() {
        c = new PkCanvas(-112, 50, -92, 112, 182, 112, SEED);
        a = new HubArt(c);
    }

    static PkCanvas draw() {
        HubPlaza p = new HubPlaza();
        p.island();
        p.paving();
        p.dais();
        p.terrace();
        p.stages();
        p.gate();
        p.arcades();
        p.court();
        p.hall();
        p.lake();
        p.gardens();
        p.sky();
        p.a.finish();
        return p.c;
    }

    // ---------------------------------------------------------------- the island

    /** 0 in the middle of the island, 1 on its shore. */
    private static double shore(int x, int z) {
        return Math.hypot(x / 70.0, (z - 11) / 74.0) + (PkCanvas.fbm(x * 0.045, z * 0.045, SEED, 3) - 0.5) * 0.3;
    }

    /** How far outside the paved and built parts a spot is (0 inside). */
    private static double wild(int x, int z) {
        double ax = Math.abs(x), d = 1e9;
        double[][] boxes = {{37, -44, 28}, {23, 28, 78}};
        for (double[] b : boxes) {
            double dx = Math.max(0, ax - b[0]), dz = Math.max(0, Math.max(b[1] - z, z - b[2]));
            d = Math.min(d, Math.hypot(dx, dz));
        }
        return d;
    }

    /** The y of the grass. */
    static int ground(int x, int z) {
        double w = Math.min(1, wild(x, z) / 9), h = 0;
        h += w * (PkCanvas.fbm(x * 0.06, z * 0.06, SEED + 40, 2) - 0.42) * 5;
        // the hill of the great tree
        h += 6.5 * Math.exp(-(Math.pow((x + 50) / 13.0, 2) + Math.pow((z - 42) / 14.0, 2)));
        // flat round the lake
        double l = Math.hypot((x - LAKE_X) / 19.0, (z - LAKE_Z) / 19.0);
        if (l < 1.25) h *= Math.max(0, (l - 0.95) / 0.3);
        double s = shore(x, z);
        if (s > 0.9) h -= (s - 0.9) * 22;
        return F + (int) Math.round(h);
    }

    private void island() {
        for (int x = c.x0; x < c.x0 + c.sx; x++) for (int z = c.z0; z < c.z0 + c.sz; z++) {
            double s = shore(x, z);
            if (s >= 1) continue;
            int top = ground(x, z);
            double deep = 5 + 38 * Math.pow(1 - s, 0.75) * (0.55 + PkCanvas.fbm(x * 0.09, z * 0.09, SEED + 7, 3) * 0.9);
            int bottom = (int) Math.max(c.y0 + 2, top - deep);
            double vein = 91 + (PkCanvas.fbm(x * 0.05, z * 0.05, SEED + 90, 2) - 0.5) * 9;
            for (int y = bottom; y <= top; y++) {
                String b;
                int d = top - y;
                if (d == 0) b = "grass_block";
                else if (d < 3 + (PkCanvas.hash(x, z, 4) > 0.5 ? 1 : 0)) b = "dirt";
                else if (Math.abs(y - vein) < 1.1) b = PkCanvas.pick(x, y, z, 5, "cinnabar", "cinnabar", "redstone_block", "polished_cinnabar");
                else if (y < 78 + PkCanvas.hash(x, z, 6) * 5) b = patch(x, y, z, 7, 11, "deepslate", "cobbled_deepslate", "tuff", "deepslate");
                else b = patch(x, y, z, 7, 12, "stone", "andesite", "stone", "cobblestone", "tuff");
                c.set(x, y, z, b);
            }
            // spikes and roots under it
            if (PkCanvas.hash(x, z, 13) < 0.05) {
                int len = 2 + (int) (PkCanvas.hash(z, x, 14) * 7);
                for (int k = 1; k <= len; k++) c.soft(x, bottom - k, z, k == len ? "hanging_roots" : k > len - 2 ? "pointed_dripstone[vertical_direction=down,thickness=" + (k == len - 1 ? "tip" : "frustum") + "]" : "deepslate");
            }
        }
    }

    // ---------------------------------------------------------------- the paving

    /** Where the paving lies. */
    static boolean paved(int x, int z) {
        int ax = Math.abs(x);
        if (z >= -36 && z <= 27 && ax <= 27) return true;
        if (z > 27 && z <= HALL_Z + 1 && ax <= 21) return !(z > HALL_Z - 5 && ax > 14);
        // the way through the last eastern bay to the lake
        return x > 27 && x < 37 && z >= 20 && z <= 24;
    }

    private void paving() {
        for (int x = -28; x <= 37; x++) for (int z = -36; z <= HALL_Z + 1; z++) {
            if (!paved(x, z)) continue;
            boolean rim = !paved(x + 1, z) || !paved(x - 1, z) || !paved(x, z + 1) || !paved(x, z - 1);
            c.set(x, F - 1, z, "stone_bricks");
            c.set(x, F, z, rim ? "polished_blackstone_bricks" : slabs(x, z));
        }
        // the medallion: rings, and the server's R in the middle
        a.disc(0, F, MED_Z, 10.4, (x, z, d) -> d > 9.4 ? "polished_deepslate" : d > 8.4 ? "smooth_quartz" : d > 7.4 ? "polished_blackstone" : d > 6.4 ? LINE : "black_concrete");
        String[] r = {"#####.", "######", "##..##", "##..##", "#####.", "##.##.", "##..##", "##..##"};
        for (int i = 0; i < r.length; i++) for (int k = 0; k < 6; k++) if (r[i].charAt(k) == '#') {
            int x = k - 3, z = MED_Z + i - 4;
            c.set(x, F, z, i < 4 ? "red_concrete" : "redstone_block");
        }
        // white edge on the letter's right and lower side, so it stands out of the black
        for (int i = 0; i < 9; i++) for (int k = 0; k < 7; k++) {
            boolean me = i < 8 && k < 6 && r[i].charAt(k) == '#', from = i > 0 && k > 0 && r[i - 1].charAt(k - 1) == '#';
            if (!me && from) c.set(k - 3, F, MED_Z + i - 4, "white_concrete");
        }
        // the red line: from the dais to the ring, on to the stages, along both arcades, and back to the crate
        line(0, MED_Z + 8, 0, SPAWN_Z - 5);
        line(0, MED_Z - 8, 0, -13);
        for (int sx : new int[]{-1, 1}) {
            line(8 * sx, MED_Z, 22 * sx, MED_Z);
            line(22 * sx, -7, 22 * sx, 22);
            for (int z : BAY) line(22 * sx, z, 25 * sx, z);
            line(0, SPAWN_Z + 6, 0, 34);
            for (int z : STALL) line(8 * sx, z, 12 * sx, z);
            line(8 * sx, STALL[0], 8 * sx, STALL[3]);
            line(0, 34, 8 * sx, 34);
            line(8 * sx, 34, 8 * sx, 33);
            line(8 * sx, 51, 0, 51);
        }
        line(0, 51, 0, HALL_Z);
        line(26, 22, 35, 22);
    }

    /** The great slabs of the plaza: light flags in dark joints, worn here and there. */
    private static String slabs(int x, int z) {
        int gx = Math.floorMod(x + 2, 5), gz = Math.floorMod(z + 2, 5);
        if (gx == 0 && gz == 0) return "chiseled_stone_bricks";
        if (gx == 0 || gz == 0) return patch(x, 0, z, 6, 21, "polished_andesite", "polished_andesite", "stone_bricks");
        int tile = Math.floorDiv(x + 2, 5) + Math.floorDiv(z + 2, 5) & 1;
        return tile == 0 ? patch(x, 0, z, 9, 22, "smooth_stone", "smooth_stone", "smooth_stone", "andesite") : patch(x, 0, z, 9, 23, "stone", "smooth_stone", "stone", "andesite");
    }

    /** One stretch of the red line, edged in black. */
    private void line(int x1, int z1, int x2, int z2) {
        int dx = Integer.signum(x2 - x1), dz = Integer.signum(z2 - z1);
        for (int x = x1, z = z1; ; x += dx, z += dz) {
            c.set(x, F, z, LINE);
            for (int s : new int[]{-1, 1}) {
                String o = c.get(x + dz * s, F, z + dx * s);
                if (o != null && !o.equals(LINE)) c.set(x + dz * s, F, z + dx * s, "polished_blackstone");
            }
            if (x == x2 && z == z2) break;
        }
    }

    /** Where players arrive: three round steps, a red ring and four braziers. */
    private void dais() {
        int z = SPAWN_Z;
        a.disc(0, F + 1, z, 5.4, (x, q, d) -> d > 4.5 ? slab("polished_blackstone") : d > 3.5 ? "polished_deepslate" : d > 2.6 ? LINE : d > 1.5 ? "smooth_quartz" : "chiseled_quartz_block");
        // two boards ahead of it: the server's news on the left, the guide on the right
        for (int k = -3; k <= 3; k++) {
            // low, so they never stand in front of the stages
            for (int y = F + 1; y <= F + 2; y++) a.m(BOARD_X + k, y, BOARD_Z, Math.abs(k) == 3 ? "polished_cinnabar" : "black_concrete");
            a.m(BOARD_X + k, F + 3, BOARD_Z, slab(Math.abs(k) == 3 ? "waxed_cut_copper" : "polished_blackstone"));
        }
        for (int k = -1; k <= 1; k++) for (int q = 1; q <= 2; q++) c.set(BOARD_X + k, F + 1, BOARD_Z + q, k == 0 && q == 1 ? "gold_block" : q == 1 ? "polished_blackstone" : slab("polished_blackstone"));
        c.set(0, F + 1, z, "gold_block");
        for (int sx : new int[]{-1, 1}) for (int sz : new int[]{-1, 1}) {
            int x = 5 * sx, q = z + 5 * sz;
            c.set(x, F + 1, q, "polished_blackstone_bricks");
            c.set(x, F + 2, q, "lantern");
        }
    }

    // ---------------------------------------------------------------- the stages of the Originals

    /** The terrace's front edge: it curves round the plaza like the rows of a theatre. */
    private static int front(int x) {
        return -14 + (int) Math.round(Math.pow(Math.abs(x) / 24.0, 2) * 5);
    }

    private void terrace() {
        for (int x = -27; x <= 27; x++) for (int z = -37; z <= -5; z++) {
            int t = front(x) - z; // 0 = first step
            if (t < 0 || Math.abs(x) > 25 && z > -14) continue;
            boolean stem = Math.abs(x) % 10 == 0;
            if (t == 0) c.set(x, F + 1, z, slab(stem ? "polished_cinnabar" : "smooth_quartz"));
            else if (t == 1) c.set(x, F + 1, z, stem ? "polished_cinnabar" : "smooth_quartz");
            else if (t == 2) {
                c.set(x, F + 1, z, "stone_bricks");
                c.set(x, F + 2, z, slab(stem ? "polished_cinnabar" : "smooth_quartz"));
            } else {
                c.set(x, F + 1, z, "stone_bricks");
                c.set(x, F + 2, z, t == 3 ? LINE : t == 4 ? "polished_blackstone" : slabs(x, z));
            }
        }
    }

    private void stages() {
        String[][] top = {
                {"magma_block", "polished_blackstone"}, {"waxed_cut_copper", "bricks"}, {"pink_concrete", "white_concrete"},
                {"deepslate_tiles", "polished_tuff"}, {"cyan_terracotta", "gray_concrete"}};
        String[] trim = {"gold_block", "polished_cinnabar", "purpur_block", "waxed_oxidized_cut_copper", "light_blue_concrete"};
        for (int i = 0; i < STAGE.length; i++) {
            int cx = STAGE[i][0], cz = STAGE[i][1], n = i;
            // a round platform of two steps on the terrace, its ring in the game's colour
            a.disc(cx, F + 3, cz, 4.6, (x, z, d) -> d > 3.9 ? slab("polished_blackstone") : d > 3.1 ? trim[n] : d > 1.7 ? top[n][1] : top[n][0]);
            c.set(cx, F + 3, cz, "gold_block");
            for (int s : new int[]{-1, 1}) {
                c.set(cx + 3 * s, F + 4, cz + 3, "polished_blackstone_wall");
                c.set(cx + 3 * s, F + 5, cz + 3, "lantern");
            }
        }
        volcano(STAGE[0][0], STAGE[0][1] - 8);
        factory(STAGE[1][0], STAGE[1][1] - 8);
        bubbles(STAGE[2][0], STAGE[2][1] - 8);
        tower(STAGE[3][0], STAGE[3][1] - 8);
        alley(STAGE[4][0], STAGE[4][1] - 8);
    }

    private static final int T = F + 3; // the first free block on the terrace

    /** Disasters: a volcano with lava in its cracks, and what is left of a house. */
    private void volcano(int cx, int cz) {
        for (int x = -6; x <= 6; x++) for (int z = -5; z <= 4; z++) {
            double d = Math.hypot(x, z * 1.15) + (PkCanvas.fbm((x + 20) * 0.45, (z + 20) * 0.45, 31, 2) - 0.5) * 2.2;
            int h = (int) Math.round(7.4 - d * 1.32);
            for (int y = 0; y < h; y++) {
                boolean crater = d < 1.5 && y > 3;
                if (crater) continue;
                String b = patch(cx + x, y, cz + z, 3, 32, "basalt[axis=y]", "blackstone", "smooth_basalt", "blackstone", "magma_block");
                c.set(cx + x, T + y, cz + z, b);
            }
            if (d < 1.5) c.set(cx + x, T + 3, cz + z, "lava");
        }
        // a full rim, so the lava stays in
        for (int x = -3; x <= 3; x++) for (int z = -3; z <= 3; z++) if (!"lava".equals(c.get(cx + x, T + 3, cz + z))) {
            boolean rim = "lava".equals(c.get(cx + x + 1, T + 3, cz + z)) || "lava".equals(c.get(cx + x - 1, T + 3, cz + z)) || "lava".equals(c.get(cx + x, T + 3, cz + z + 1)) || "lava".equals(c.get(cx + x, T + 3, cz + z - 1));
            if (rim) for (int y = 0; y <= 3; y++) c.set(cx + x, T + y, cz + z, "blackstone");
        }
        // streams down its face
        int[][] flow = {{0, 2}, {0, 3}, {1, 3}, {1, 4}, {-2, 2}, {-3, 3}, {-3, 2}, {3, 1}, {3, 2}, {4, 2}};
        for (int[] f : flow) {
            int y = c.top(cx + f[0], cz + f[1]);
            if (y >= T && y < T + 7) c.set(cx + f[0], y, cz + f[1], "shroomlight");
        }
        c.set(cx, T + 4, cz, "campfire[lit=true,signal_fire=true]");
        c.set(cx, T + 3, cz, "magma_block");
        // rubble round it
        for (int[] r : new int[][]{{-5, 4}, {5, 4}, {-6, 1}, {6, 0}}) c.boulder(cx + r[0], T, cz + r[1], 1.1, "blackstone", "basalt[axis=y]", "magma_block");
    }

    /** Redline Factory: a brick hall with a saw-tooth roof, two smoking chimneys, pipes and a belt with gold. */
    private void factory(int cx, int cz) {
        for (int x = -4; x <= 4; x++) for (int z = -3; z <= 1; z++) for (int y = 0; y < 5; y++) {
            boolean wall = Math.abs(x) == 4 || z == -3 || z == 1;
            if (!wall) continue;
            String b = Math.abs(x) == 4 && Math.abs(z + 1) == 2 || y == 0 ? "polished_deepslate" : patch(cx + x, y, cz + z, 4, 41, "bricks", "bricks", "polished_granite", "bricks");
            if (z == 1 && y >= 2 && y <= 3 && Math.abs(x) >= 2 && Math.abs(x) <= 3) b = "yellow_stained_glass";
            c.set(cx + x, T + y, cz + z, b);
        }
        a.box(cx - 3, T + 2, cz, cx + 3, T + 3, cz, GLOW);
        // the gate the belt comes out of
        a.clear(cx - 1, T, cz + 1, cx + 1, T + 2, cz + 1);
        a.box(cx - 1, T, cz, cx + 1, T + 2, cz, "black_concrete");
        a.box(cx - 1, T + 3, cz + 1, cx + 1, T + 3, cz + 1, "waxed_cut_copper");
        // saw-tooth roof
        for (int k = 0; k < 3; k++) for (int z = -3; z <= 2; z++) {
            int x = cx - 4 + k * 3;
            c.set(x, T + 5, cz + z, stairs("waxed_cut_copper", "east"));
            c.set(x + 1, T + 5, cz + z, "waxed_cut_copper");
            c.set(x + 1, T + 6, cz + z, stairs("waxed_cut_copper", "east"));
            c.set(x + 2, T + 5, cz + z, "waxed_cut_copper");
            c.set(x + 2, T + 6, cz + z, z == 2 || z == -3 ? "waxed_cut_copper" : "light_blue_stained_glass");
        }
        for (int s : new int[]{-3, 3}) {
            int h = s < 0 ? 11 : 9;
            for (int y = 0; y < h; y++) for (int dx = 0; dx <= 1; dx++) for (int dz = -5; dz <= -4; dz++)
                c.set(cx + s + dx - (s > 0 ? 1 : 0), T + y, cz + dz, y == h - 1 ? "polished_deepslate" : y == h - 3 ? "white_concrete" : y == h - 4 ? "red_concrete" : "bricks");
            c.set(cx + s, T + h, cz - 5, "campfire[lit=true,signal_fire=true]");
            c.set(cx + s + (s > 0 ? -1 : 1), T + h, cz - 4, "campfire[lit=true,signal_fire=false]");
        }
        // belt with goods
        for (int z = 2; z <= 3; z++) for (int x = -1; x <= 1; x++) c.set(cx + x, T, cz + z, x == 0 ? "gray_glazed_terracotta" : slab("polished_blackstone"));
        c.set(cx, T + 1, cz + 2, "gold_block");
        c.set(cx, T + 1, cz + 3, "lantern");
        // a pipe along the wall
        for (int y = 0; y < 4; y++) c.set(cx + 5, T + y, cz, "waxed_copper_block");
        c.set(cx + 5, T + 4, cz, "waxed_cut_copper");
        c.set(cx - 5, T, cz + 1, "waxed_copper_block");
        c.set(cx - 5, T + 1, cz + 1, "lightning_rod[facing=up]");
        c.set(cx - 5, T, cz, "barrel[facing=up]");
    }

    /** Bublina: glass bubbles of all sizes over a bed of foam. */
    private void bubbles(int cx, int cz) {
        for (int x = -5; x <= 5; x++) for (int z = -4; z <= 3; z++) {
            double d = Math.hypot(x / 5.2, z / 4.2) + PkCanvas.hash(x + cx, z, 51) * 0.18;
            if (d < 1) c.set(cx + x, T, cz + z, d < 0.55 ? "white_concrete" : d < 0.8 ? "pink_concrete" : "snow[layers=5]");
        }
        ball(cx, T + 5, cz - 1, 4.3, "pink_stained_glass", "magenta_stained_glass");
        ball(cx - 4, T + 2, cz + 2, 1.9, "light_blue_stained_glass", "white_stained_glass");
        ball(cx + 4, T + 3, cz + 1, 2.4, "purple_stained_glass", "magenta_stained_glass");
        ball(cx + 3, T + 9, cz - 1, 1.5, "white_stained_glass", "light_blue_stained_glass");
        ball(cx - 4, T + 8, cz, 1.5, "magenta_stained_glass", "pink_stained_glass");
        // the light in the big one
        ball(cx, T + 5, cz - 1, 1.6, "pearlescent_froglight[axis=y]", "pearlescent_froglight[axis=y]");
        c.set(cx + 4, T + 3, cz + 1, "pearlescent_froglight[axis=y]");
        c.set(cx - 4, T + 2, cz + 2, "sea_lantern");
    }

    private void ball(int cx, int cy, int cz, double r, String b, String b2) {
        int R = (int) Math.ceil(r);
        for (int x = -R; x <= R; x++) for (int y = -R; y <= R; y++) for (int z = -R; z <= R; z++) {
            double d = Math.sqrt(x * x + y * y + z * z);
            if (d > r || d < r - 1.15) continue;
            // a brighter patch up on the left, like light on a bubble
            c.set(cx + x, cy + y, cz + z, x - y * 0.9 - z * 0.6 < -r * 1.05 ? b.startsWith("pearl") ? b : "white_stained_glass" : y < -r * 0.35 ? b2 : b);
        }
    }

    /** Roguelike Tower: the tower itself, a storey of it lit after another, with a red cap. */
    private void tower(int cx, int cz) {
        int h = 13;
        for (int x = -4; x <= 4; x++) for (int z = -4; z <= 4; z++) {
            double d = Math.hypot(x, z);
            for (int y = 0; y < h; y++) {
                double r = y == 0 ? 4.3 : y < 2 ? 3.8 : y >= h - 2 ? 4.2 : 3.3;
                if (d > r) continue;
                boolean band = y % 4 == 1;
                String b = band ? "polished_tuff" : patch(cx + x, y, cz + z, 4, 61, "deepslate_bricks", "tuff_bricks", "deepslate_bricks", "cracked_deepslate_bricks", "tuff_bricks");
                if (y >= h - 2) b = y == h - 1 && (x + z & 1) == 0 && d > 3.2 ? null : "polished_deepslate";
                if (b != null && (y < h - 1 || d > 3.2)) c.set(cx + x, T + y, cz + z, b);
            }
        }
        // lit windows, the door with a red carpet
        for (int y = 4; y < h - 3; y += 4) for (int[] w : new int[][]{{0, 3}, {3, 0}, {-3, 0}}) {
            c.set(cx + w[0], T + y - 1, cz + w[1], GLOW);
            c.set(cx + w[0], T + y, cz + w[1], GLOW);
            int ox = Integer.signum(w[0]), oz = Integer.signum(w[1]);
            c.set(cx + w[0] + ox, T + y - 1, cz + w[1] + oz, "iron_bars");
            c.set(cx + w[0] + ox, T + y, cz + w[1] + oz, "iron_bars");
        }
        a.box(cx - 1, T, cz + 3, cx + 1, T + 2, cz + 4, "polished_blackstone_bricks");
        a.box(cx, T, cz + 3, cx, T + 1, cz + 4, "air");
        a.clear(cx, T, cz + 3, cx, T + 1, cz + 4);
        c.set(cx, T, cz + 2, "crying_obsidian");
        c.set(cx, T + 1, cz + 2, "crying_obsidian");
        c.set(cx, T + 2, cz + 4, "chiseled_polished_blackstone");
        for (int s : new int[]{-1, 1}) c.set(cx + 2 * s, T + 1, cz + 5, "redstone_torch[lit=true]");
        for (int s : new int[]{-1, 1}) c.set(cx + 2 * s, T, cz + 5, "polished_blackstone_wall");
        a.spire(cx, T + h, cz, 3.4, 6, "polished_cinnabar", "polished_cinnabar", "gold_block");
    }

    /** Find the Spy: a dark street corner with a lamp, a red telephone box and somebody still up on the first floor. */
    private void alley(int cx, int cz) {
        for (int x = -5; x <= 5; x++) for (int y = 0; y < 11; y++) for (int z = -3; z <= -1; z++) {
            boolean left = x < 0;
            int h = left ? 11 : 8;
            if (y >= h) continue;
            boolean face = z == -1;
            String b = left ? patch(cx + x, y, cz, 4, 71, "bricks", "bricks", "mud_bricks", "bricks") : patch(cx + x, y, cz, 4, 72, "gray_concrete", "cyan_terracotta", "gray_concrete", "light_gray_terracotta");
            if (y == h - 1) b = left ? "polished_deepslate" : "smooth_stone";
            if (y == 0) b = "polished_blackstone_bricks";
            boolean win = face && (y % 3 == 0 && y > 0 || y % 3 == 1 && y > 1) && y < h - 2 && (x == -4 || x == -2 || x == 2 || x == 4);
            if (win) b = PkCanvas.hash(x, y / 3, 73) < 0.55 ? "yellow_stained_glass" : "black_stained_glass";
            c.set(cx + x, T + y, cz + z, b);
            if (win && b.startsWith("yellow")) c.set(cx + x, T + y, cz + z - 1, GLOW);
        }
        // cornices, a water tank on the roof
        for (int x = -5; x <= 5; x++) c.set(cx + x, T + (x < 0 ? 10 : 7), cz, under(x < 0 ? "polished_deepslate" : "stone_brick", "north"));
        a.box(cx + 2, T + 9, cz - 3, cx + 4, T + 10, cz - 1, "barrel[facing=up]");
        a.box(cx + 2, T + 8, cz - 3, cx + 4, T + 8, cz - 1, "dark_oak_fence");
        a.box(cx + 2, T + 11, cz - 3, cx + 4, T + 11, cz - 1, slab("dark_oak"));
        // the telephone box
        for (int y = 0; y < 5; y++) for (int x = 0; x <= 2; x++) for (int z = 0; z <= 2; z++) {
            boolean corner = x != 1 && z != 1;
            c.set(cx - 5 + x, T + y, cz + 1 + z, y == 4 ? x == 1 && z == 1 ? GLOW : slab("red_concrete") : corner || y == 0 ? "red_concrete" : x == 1 && z == 1 ? y == 3 ? "sea_lantern" : "air" : "light_blue_stained_glass_pane");
        }
        // street lamp, bin, fire escape
        for (int y = 0; y < 5; y++) c.set(cx + 4, T + y, cz + 3, y == 0 ? "polished_blackstone_wall" : "iron_bars");
        c.set(cx + 4, T + 5, cz + 3, "polished_blackstone");
        c.set(cx + 3, T + 5, cz + 3, slabTop("polished_blackstone"));
        c.set(cx + 3, T + 4, cz + 3, "lantern[hanging=true]");
        c.set(cx + 1, T, cz, "cauldron");
        c.set(cx + 2, T, cz + 1, "barrel[facing=up]");
        for (int y = 3; y <= 6; y += 3) for (int x = -4; x <= -2; x++) c.set(cx + x, T + y - 1, cz, "iron_trapdoor[half=top,facing=south]");
    }

    // ---------------------------------------------------------------- the Redline Gate

    private static final String[] R9 = {"#####.", "######", "##..##", "##..##", "#####.", "#####.", "##.##.", "##..##", "##..##"},
            E9 = {"######", "######", "##....", "#####.", "#####.", "##....", "##....", "######", "######"},
            D9 = {"#####.", "######", "##..##", "##..##", "##..##", "##..##", "##..##", "######", "#####."},
            L9 = {"##....", "##....", "##....", "##....", "##....", "##....", "##....", "######", "######"},
            I9 = {"##", "##", "##", "##", "##", "##", "##", "##", "##"},
            N9 = {"##...##", "###..##", "###..##", "####.##", "##.#.##", "##.####", "##..###", "##..###", "##...##"};
    private static final String[] G7 = {"#####", "#####", "##...", "##.##", "##..#", "#####", "#####"}, A7 = {".###.", "#####", "##.##", "##.##", "#####", "##.##", "##.##"},
            M7 = {"##...##", "###.###", "#######", "##.#.##", "##...##", "##...##", "##...##"}, I7 = {"##", "##", "##", "##", "##", "##", "##"},
            N7 = {"##..##", "###.##", "###.##", "######", "##.###", "##.###", "##..##"};
    /** Foot of the two words on the gate. */
    static final int REDLINE_Y = 128, GAMING_Y = 119;
    /** The middle of the crest on the gable above them. */
    static final int CREST_Y = 147;

    private void gate() {
        int z = GATE_Z, base = F - 6, top = 139;
        // the body: seven deep, dark where the letters stand
        for (int x = -28; x <= 28; x++) for (int y = base; y <= top; y++) for (int d = 0; d < 7; d++) {
            boolean face = d == 0 || d == 6;
            if (!face && Math.abs(x) < 27 && y > F + 2 && y < top - 1) continue;
            String b;
            if (y > 117 && y < 138) b = d == 0 ? patch(x, y, z, 8, 81, "polished_blackstone_bricks", "polished_blackstone", "polished_blackstone_bricks", "deepslate_tiles") : patch(x, y, z - d, 6, 82, "deepslate_bricks", "deepslate_tiles");
            else if (y >= 138) b = "quartz_bricks";
            else if (y < F + 5) b = patch(x, y, z - d, 5, 83, "deepslate_bricks", "polished_deepslate", "deepslate_tiles");
            else b = patch(x, y, z - d, 7, 84, "quartz_bricks", "smooth_quartz", "quartz_bricks");
            c.set(x, y, z - d, b);
        }
        // cornices under and over the letters, gold between
        for (int x = -28; x <= 28; x++) {
            c.set(x, 117, z + 1, under("quartz", "north"));
            c.set(x, 118, z + 1, slab("polished_blackstone"));
            c.set(x, 138, z + 1, under("quartz", "north"));
            c.set(x, 139, z + 1, "quartz_bricks");
            c.set(x, 140, z + 1, x % 4 == 0 ? "quartz_bricks" : slab("quartz"));
            c.set(x, 127, z, x % 2 == 0 ? "gold_block" : "gilded_blackstone");
            c.set(x, 137, z, "polished_cinnabar");
            c.set(x, 118, z, "polished_cinnabar");
            c.set(x, 117, z - 7, under("quartz", "south"));
            c.set(x, 138, z - 7, under("quartz", "south"));
        }
        a.letters(new String[][]{R9, E9, D9, L9, I9, N9, E9}, 2, 0, REDLINE_Y, z + 1, "red_concrete", "red_nether_bricks", 1);
        a.letters(new String[][]{G7, A7, M7, I7, N7, G7}, 2, 0, GAMING_Y, z + 1, "smooth_quartz", "quartz_bricks", 1);
        // pilasters on the light part
        for (int x : new int[]{10, 18, 26}) for (int y = F + 3; y < 117; y++) a.mbox(x, y, z + 1, x + 1, y, z + 1, y == F + 3 || y == 116 ? "chiseled_quartz_block" : y < F + 5 ? "polished_deepslate" : "quartz_pillar[axis=y]");
        // the arch, black inside with the red line round it: the crest hangs in it
        for (int x = -9; x <= 9; x++) for (int y = F + 3; y <= 116; y++) {
            double d = y <= 107 ? Math.abs(x) : Math.hypot(x, y - 107);
            if (d <= 8.4) {
                for (int k = 0; k < 3; k++) c.clear(x, y, z - k);
                c.set(x, y, z - 3, "black_concrete");
                if (d > 7) c.set(x, y, z - 2, LINE);
            } else if (d <= 9.4) c.set(x, y, z + 1, "polished_blackstone");
        }
        // windows between the pilasters
        for (int x : new int[]{14, 15, 22, 23}) for (int y = 105; y <= 113; y++) {
            boolean arch = y == 113;
            a.m(x, y, z, arch ? under("quartz", x % 2 == 0 ? "west" : "east") : PANE);
            if (!arch) a.m(x, y, z - 1, RED_LIGHT);
        }
        roof(z);
        gateTowers(z);
    }

    /** The steep red roof behind the letters. */
    private void roof(int z) {
        for (int k = 0; k <= 3; k++) for (int x = -27; x <= 27; x++) {
            c.set(x, 140 + k, z - k, k == 3 ? "polished_cinnabar" : stairs("polished_cinnabar", "north"));
            c.set(x, 140 + k, z - 6 + k, k == 3 ? "polished_cinnabar" : stairs("polished_cinnabar", "south"));
            for (int q = z - 5 + k; q < z - k; q++) if (Math.abs(x) == 27) c.set(x, 140 + k, q, "quartz_bricks");
        }
        for (int x = -27; x <= 27; x++) c.set(x, 144, z - 3, x % 9 == 0 ? "gold_block" : slab("polished_blackstone"));
        for (int x = 18; x <= 27; x += 9) a.m(x, 145, z - 3, "lightning_rod[facing=up]");
        // the gable the crest hangs on, over the middle of the letters
        for (int y = 140; y <= CREST_Y + 5; y++) for (int x = 0; x <= 9; x++) {
            int half = y <= CREST_Y ? 7 : 7 - (y - CREST_Y);
            if (x > half) continue;
            boolean edge = x == half;
            for (int q = z - 3; q <= z; q++) a.m(x, y, q, edge ? "polished_cinnabar" : q == z ? "polished_blackstone_bricks" : "deepslate_bricks");
            if (edge) a.m(x, y + 1, z + 1, y > CREST_Y ? slab("polished_blackstone") : null);
        }
        for (int y = 140; y <= CREST_Y; y++) a.m(7, y, z + 1, y == 140 || y == CREST_Y ? "chiseled_quartz_block" : "quartz_pillar[axis=y]");
        c.set(0, CREST_Y + 6, z - 1, "gold_block");
        c.set(0, CREST_Y + 7, z - 1, "lightning_rod[facing=up]");
    }

    private void gateTowers(int z) {
        int cx = 34, cz = z - 3, r = 6;
        for (int x = -r; x <= r; x++) for (int q = -r; q <= r; q++) {
            int ax = Math.abs(x), aq = Math.abs(q);
            if (ax + aq > 9) continue;
            boolean edge = ax == r || aq == r || ax + aq == 9, corner = ax + aq == 9;
            for (int y = base(cx + x, cz + q); y <= 146; y++) {
                if (!edge && y > F + 2 && y < 145) continue;
                String b = y < F + 5 ? patch(cx + x, y, cz + q, 5, 91, "deepslate_bricks", "polished_deepslate", "deepslate_tiles")
                        : corner ? "polished_deepslate" : y == 117 || y == 127 || y == 138 ? "polished_cinnabar" : patch(cx + x, y, cz + q, 7, 92, "quartz_bricks", "smooth_quartz", "quartz_bricks");
                boolean slit = !corner && (ax == r && aq <= 1 || aq == r && ax <= 1);
                if (slit && y >= 130 && y <= 135) b = y == 135 ? "polished_blackstone" : PANE;
                a.m(cx + x, y, cz + q, b);
            }
        }
        // light behind the windows
        for (int y = 130; y <= 134; y++) for (int k = -1; k <= 1; k++) {
            a.m(cx + k, y, cz + r - 1, RED_LIGHT);
            a.m(cx + k, y, cz - r + 1, RED_LIGHT);
            a.m(cx + r - 1, y, cz + k, RED_LIGHT);
            a.m(cx - r + 1, y, cz + k, RED_LIGHT);
        }
        // the gallery that juts out on top, then the spire
        for (int x = -r - 2; x <= r + 2; x++) for (int q = -r - 2; q <= r + 2; q++) {
            int ax = Math.abs(x), aq = Math.abs(q);
            if (ax + aq > 12) continue;
            boolean rim = ax == r + 2 || aq == r + 2 || ax + aq == 12, inner = ax == r + 1 || aq == r + 1 || ax + aq >= 10;
            String out = ax >= aq ? x > 0 ? "west" : "east" : q > 0 ? "north" : "south";
            if (rim) {
                a.m(cx + x, 144, cz + q, under("quartz", out));
                a.m(cx + x, 145, cz + q, "quartz_bricks");
                a.m(cx + x, 146, cz + q, "polished_blackstone_wall");
                a.m(cx + x, 147, cz + q, (ax == r + 2 && aq == 0 || aq == r + 2 && ax == 0 || ax + aq == 12 && ax == aq) ? "lantern" : null);
            } else if (inner) {
                a.m(cx + x, 143, cz + q, under("quartz", out));
                a.m(cx + x, 144, cz + q, "quartz_bricks");
                a.m(cx + x, 145, cz + q, "polished_andesite");
            }
        }
        for (int s : new int[]{-1, 1}) a.spire(cx * s, 147, cz, 6.6, 17, "polished_cinnabar", "polished_cinnabar", "gold_block");
    }

    private int base(int x, int z) {
        return Math.min(F - 4, ground(x, z) - 6);
    }

    // ---------------------------------------------------------------- the arcades

    private void arcades() {
        int z0 = -11, z1 = 25;
        // floor, back wall, ceiling
        a.mbox(26, F - 2, z0 - 1, 34, F, z1 + 1, "stone_bricks");
        a.mbox(26, F + 1, z0, 33, F + 1, z1, "polished_andesite");
        for (int z = z0; z <= z1; z++) {
            a.m(25, F + 1, z, slab("smooth_quartz"));
            for (int y = F + 2; y <= 113; y++) a.m(33, y, z, y < F + 4 ? "polished_deepslate" : patch(33, y, z, 6, 101, "quartz_bricks", "smooth_quartz", "quartz_bricks"));
            for (int x = 27; x <= 32; x++) a.m(x, 108, z, (z - z0) % 6 == 0 ? "stripped_dark_oak_log[axis=x]" : "dark_oak_planks");
        }
        // the front: pillars, arches, the band with the banners, the cornice
        for (int z = z0; z <= z1; z++) {
            int k = Math.floorMod(z - z0, 6);
            boolean pillar = k == 0;
            if (pillar) {
                a.m(26, F + 2, z, "polished_deepslate");
                a.m(25, F + 1, z, "polished_deepslate");
                a.m(25, F + 2, z, stairs("polished_deepslate", "east"));
                for (int y = F + 3; y <= 105; y++) a.m(26, y, z, "quartz_pillar[axis=y]");
                a.m(26, 106, z, "chiseled_quartz_block");
                a.m(25, 106, z, under("quartz", "east"));
                a.m(25, 104, z, "red_wall_banner[facing=west]");
                for (int x = 27; x <= 32; x++) a.m(x, 107, z, "stripped_dark_oak_log[axis=x]");
                a.m(32, F + 2, z, "polished_deepslate");
                for (int y = F + 3; y <= 106; y++) a.m(32, y, z, "quartz_pillar[axis=y]");
            } else if (k == 1 || k == 5) {
                a.m(26, 106, z, under("quartz", k == 1 ? "north" : "south"));
            }
            a.m(26, 107, z, pillar ? "chiseled_quartz_block" : "quartz_bricks");
            for (int y = 108; y <= 112; y++) a.m(26, y, z, y == 108 || y == 112 ? "polished_cinnabar" : "polished_blackstone");
            a.m(25, 107, z, pillar ? under("polished_blackstone", "east") : slabTop("polished_blackstone"));
            a.m(26, 113, z, "quartz_bricks");
            a.m(25, 113, z, under("quartz", "east"));
            a.m(24, 114, z, stairs("polished_cinnabar", "east"));
            // the roof
            for (int i = 0; i <= 4; i++) {
                a.m(25 + i, 114 + i, z, i == 0 ? "polished_cinnabar" : stairs("polished_cinnabar", "east"));
                if (i > 0) a.m(25 + i, 113 + i, z, "polished_cinnabar");
                a.m(34 - i + 1, 114 + i, z, stairs("polished_cinnabar", "west"));
                if (i > 0) a.m(34 - i + 1, 113 + i, z, "polished_cinnabar");
            }
            a.m(30, 118, z, "polished_cinnabar");
            a.m(30, 119, z, slab("polished_blackstone"));
            a.m(34, 113, z, under("quartz", "west"));
        }
        // the gable in the middle, the turrets at both ends
        gable(7);
        for (int z : new int[]{z0 - 2, z1 + 2}) turret(z);
        podiums();
        west();
        east();
    }

    /** A pediment over the middle of the arcade, gold in the middle: the arcade's name hangs on it. */
    private void gable(int z) {
        for (int k = 0; k <= 6; k++) for (int q = z - 6 + k; q <= z + 6 - k; q++) {
            int y = 114 + k;
            boolean edge = q == z - 6 + k || q == z + 6 - k;
            for (int x = 26; x <= 29; x++) a.m(x, y, q, edge ? "polished_cinnabar" : x == 26 ? "smooth_quartz" : "polished_cinnabar");
            if (edge) {
                a.m(25, y, q, "polished_cinnabar");
                a.m(24, y, q, k == 6 ? "gold_block" : stairs("polished_cinnabar", q < z ? "south" : "north"));
                a.m(25, y + 1, q, k == 6 ? slab("polished_blackstone") : stairs("polished_cinnabar", q < z ? "south" : "north"));
            } else a.m(25, y, q, null);
        }
        a.m(26, 116, z, "gold_block");
        a.m(26, 117, z, "gold_block");
    }

    private void turret(int z) {
        for (int x = -2; x <= 2; x++) for (int q = -2; q <= 2; q++) {
            boolean edge = Math.abs(x) == 2 || Math.abs(q) == 2, corner = Math.abs(x) == 2 && Math.abs(q) == 2;
            for (int y = F - 2; y <= 119; y++) {
                if (!edge && y > F + 1 && y < 118) continue;
                boolean win = edge && !corner && (x == 0 || q == 0) && (y >= 104 && y <= 106 || y >= 111 && y <= 114);
                a.m(28 + x, y, z + q, win ? PANE : corner ? "polished_deepslate" : y < F + 3 ? "deepslate_bricks" : y == 109 || y == 117 ? "polished_cinnabar" : patch(28 + x, y, z + q, 5, 111, "quartz_bricks", "smooth_quartz", "quartz_bricks"));
            }
        }
        for (int y = 104; y <= 114; y++) if (y < 107 || y > 110) for (int[] d : new int[][]{{0, 1}, {0, -1}, {1, 0}, {-1, 0}}) a.m(28 + d[0], y, z + d[1], RED_LIGHT);
        for (int x = -3; x <= 3; x++) for (int q = -3; q <= 3; q++) {
            int ax = Math.abs(x), aq = Math.abs(q);
            if (Math.max(ax, aq) != 3 || ax + aq == 6) continue;
            a.m(28 + x, 119, z + q, under("quartz", ax == 3 ? x > 0 ? "west" : "east" : q > 0 ? "north" : "south"));
            a.m(28 + x, 120, z + q, "polished_blackstone_wall");
        }
        a.mbox(26, 120, z - 2, 30, 120, z + 2, "quartz_bricks");
        for (int s : new int[]{-1, 1}) a.spire(28 * s, 121, z, 3.2, 9, "polished_cinnabar", "polished_cinnabar", "gold_block");
    }

    private void podiums() {
        String[] west = {"red_concrete", "orange_concrete", "purple_concrete", "gray_concrete", "magenta_concrete", "yellow_concrete"};
        String[] east = {"green_concrete", "light_blue_concrete", "brick", "cyan_concrete", "lime_concrete", null};
        for (int i = 0; i < 6; i++) for (int s : new int[]{-1, 1}) {
            String col = s < 0 ? west[i] : east[i];
            if (col == null) continue;
            if (col.equals("brick")) col = "orange_terracotta";
            int x = BAY_X * s, z = BAY[i];
            for (int dx = -1; dx <= 1; dx++) for (int dz = -2; dz <= 2; dz++) {
                boolean rim = Math.abs(dz) == 2;
                c.set(x + dx, F + 2, z + dz, rim ? slab("polished_blackstone") : dx == 0 && dz == 0 ? "gold_block" : dx * s < 0 && dz == 0 ? col : dx == 0 || dz == 0 ? col : "polished_blackstone");
            }
            // a step in front of it, lanterns from the beams
            for (int dz = -1; dz <= 1; dz++) c.set((BAY_X - 2) * s, F + 2, z + dz, dz == 0 ? slab("red_concrete") : slab("polished_blackstone"));
            for (int dz : new int[]{-2, 2}) c.set(28 * s, 107, z + dz, "lantern[hanging=true]");
            for (int dz = -1; dz <= 1; dz++) c.set(30 * s, 108, z + dz, GLOW);
            for (int dz = -2; dz <= 2; dz += 2) for (int y : new int[]{104, 106}) c.set(30 * s, y, z + dz, LIGHT);
            c.set(28 * s, 106, z, LIGHT);
        }
    }

    private interface Scene {
        /** What stands at w (-2..2 along the wall), y (0..4 up), d (0 front, 1 at the wall); null for nothing. */
        String at(int w, int y, int d);
    }

    /** The back of a bay: two deep, five wide, five high. */
    private void scene(int side, int bay, Scene sc) {
        for (int w = -2; w <= 2; w++) for (int y = 0; y < 5; y++) for (int d = 0; d < 2; d++) {
            String b = sc.at(w, y, d);
            if (b != null) c.set((31 + d) * side, F + 2 + y, BAY[bay] + w, side < 0 ? HubArt.flip(b) : b);
        }
    }

    /** The minigames. */
    private void west() {
        // BedWars: a wool wall with a bed's colours over an island of end stone
        scene(-1, 0, (w, y, d) -> d == 1 ? y == 0 ? "end_stone" : (w + y & 1) == 0 ? "red_wool" : y > 2 ? "white_wool" : "blue_wool"
                : y == 0 ? w == 0 ? "end_stone_bricks" : slab("end_stone_brick") : y == 1 && w == 0 ? "red_wool" : null);
        // Duels: the armoury
        scene(-1, 1, (w, y, d) -> d == 1 ? y == 0 || y == 4 ? "polished_blackstone_bricks" : Math.abs(w) == 2 ? "red_nether_bricks" : "chiseled_nether_bricks"
                : y == 0 && Math.abs(w) == 2 ? "anvil[facing=east]" : y == 0 && w == 0 ? "smithing_table" : y >= 2 && y <= 3 && Math.abs(w) == 1 ? "iron_bars" : y == 4 ? under("polished_blackstone_brick", "east") : null);
        // Murder Mystery: the library where it happened
        scene(-1, 2, (w, y, d) -> d == 1 ? y == 4 ? "dark_oak_planks" : Math.abs(w) == 2 ? "stripped_dark_oak_log[axis=y]" : (w + y) % 3 == 0 ? "chiseled_bookshelf[facing=west,slot_0_occupied=true,slot_2_occupied=true,slot_4_occupied=true]" : "bookshelf"
                : y == 0 && w == -2 ? "lectern[facing=west]" : y == 0 && w == 2 ? "decorated_pot" : y == 4 && Math.abs(w) == 2 ? "cobweb" : y == 0 ? "red_carpet" : null);
        // Pillars: bedrock columns of all heights over the void
        scene(-1, 3, (w, y, d) -> d == 1 ? w == 0 && y < 5 || Math.abs(w) == 2 && y < 3 ? "bedrock" : y < 1 ? "crying_obsidian" : "black_concrete"
                : Math.abs(w) == 1 ? y < (w < 0 ? 4 : 2) ? "bedrock" : null : null);
        // Block Party: the floor stood up as a wall
        String[] col = {"magenta_concrete", "lime_concrete", "light_blue_concrete", "yellow_concrete", "orange_concrete", "purple_concrete", "red_concrete", "cyan_concrete"};
        scene(-1, 4, (w, y, d) -> d == 1 ? col[Math.floorMod(w * 3 + y * 5 + 7, 8)] : y == 0 && Math.abs(w) == 2 ? "jukebox" : y == 1 && Math.abs(w) == 2 ? "note_block" : null);
        // Party Games: balloons and a cake
        scene(-1, 5, (w, y, d) -> d == 1 ? y == 0 ? "yellow_terracotta" : (w & 1) == 0 ? "white_concrete" : "yellow_concrete"
                : y == 0 && w == 0 ? "pink_concrete" : y == 1 && w == 0 ? "cake" : Math.abs(w) == 2 ? y == 4 ? w < 0 ? "red_concrete" : "light_blue_concrete" : y == 3 ? w < 0 ? "red_concrete" : "light_blue_concrete" : "iron_chain[axis=y]" : null);
    }

    /** Worlds and building; the last bay is the way to the lake. */
    private void east() {
        // Survival: a cut through the ground, with ore
        scene(1, 0, (w, y, d) -> d == 1 ? y == 4 ? "grass_block" : y == 3 ? "dirt" : w == -1 && y == 1 ? "diamond_ore" : w == 1 && y == 2 ? "iron_ore" : w == 2 && y == 0 ? "gold_ore" : w == -2 && y == 2 ? "coal_ore" : y == 0 ? "deepslate" : "stone"
                : y == 0 ? w == -2 ? "crafting_table" : w == 2 ? "furnace[facing=west,lit=true]" : null : null);
        // Skyblock: the island in the sky
        scene(1, 1, (w, y, d) -> d == 1 ? y > 2 && w == -2 || y == 4 && w == -1 ? "white_concrete" : "light_blue_concrete"
                : y == 1 && Math.abs(w) <= 1 ? "grass_block" : y == 0 && w == 0 ? "dirt" : y == 2 && w == 1 || y == 3 && w == 1 ? "oak_log[axis=y]" : y == 4 && w >= 0 || y == 3 && (w == 0 || w == 2) ? "oak_leaves" : null);
        // Build Battle: a wall half finished
        scene(1, 2, (w, y, d) -> d == 1 ? y < 3 - (w + 2) / 2 + 1 ? "bricks" : "light_gray_concrete" : w == 2 ? "scaffolding[distance=0]" : y == 0 && w == -2 ? "crafting_table" : y == 0 && w == 0 ? slab("brick") : null);
        // Speed Builders: the pattern and its copy
        String[] pat = {"cyan_concrete", "white_concrete", "sea_lantern", "blue_concrete"};
        scene(1, 3, (w, y, d) -> d == 1 ? w == 0 ? "polished_blackstone" : y == 0 || y == 4 ? "polished_deepslate" : pat[(Math.abs(w) * 2 + y * 3) % 4] : y == 0 && Math.abs(w) == 2 ? "white_concrete" : null);
        // Parkour: steps in the air
        scene(1, 4, (w, y, d) -> d == 1 ? y == 0 ? "slime_block" : (w + y & 1) == 0 ? "lime_terracotta" : "green_terracotta"
                : w == -2 && y == 0 || w == 0 && y == 2 || w == 2 && y == 4 ? slab("quartz") : w == -1 && y == 1 || w == 1 && y == 3 ? slabTop("quartz") : null);
        // the way out to the lake
        for (int z = BAY[5] - 2; z <= BAY[5] + 2; z++) for (int y = F + 1; y <= 106; y++) for (int x = 26; x <= 34; x++) {
            if (y == F + 1 && x < 33) continue;
            boolean arch = y == 106 && Math.abs(z - BAY[5]) == 2 || y == 106 && x > 32;
            if (!arch && x > 26) c.clear(x, y, z);
        }
        for (int z = BAY[5] - 2; z <= BAY[5] + 2; z++) {
            c.set(33, F + 1, z, stairs("polished_andesite", "west"));
            for (int x = 26; x <= 32; x++) c.set(x, F + 1, z, z == BAY[5] ? LINE : Math.abs(z - BAY[5]) == 1 ? "polished_blackstone" : "polished_andesite");
            c.set(26, F, z, GLOW);
        }
        for (int x = 26; x <= 32; x++) c.set(x, F, BAY[5], GLOW);
    }

    // ---------------------------------------------------------------- the south court

    private void court() {
        rotunda();
        String[][] cloth = {{"red_wool", "white_wool"}, {"orange_wool", "white_wool"}, {"purple_wool", "white_wool"}, {"red_wool", "light_gray_wool"},
                {"yellow_wool", "white_wool"}, {"lime_wool", "white_wool"}, {"magenta_wool", "white_wool"}, {"blue_wool", "white_wool"}};
        for (int i = 0; i < 4; i++) for (int s : new int[]{-1, 1}) stall(s, STALL[i], cloth[i + (s < 0 ? 0 : 4)], i + (s < 0 ? 0 : 4));
        // a signboard over each row, its name hangs on it
        for (int s : new int[]{-1, 1}) {
            for (int y = F + 1; y < SIGN_Y - 1; y++) c.set(SIGN_X * s, y, SIGN_Z, y == F + 1 || y == SIGN_Y - 2 ? "polished_deepslate" : "stripped_dark_oak_log[axis=y]");
            for (int k = -4; k <= 4; k++) for (int y = SIGN_Y - 1; y <= SIGN_Y + 1; y++) c.set(SIGN_X * s, y, SIGN_Z + k, Math.abs(k) == 4 || y != SIGN_Y ? "polished_cinnabar" : "black_concrete");
            for (int k = -4; k <= 4; k++) c.set(SIGN_X * s, SIGN_Y + 2, SIGN_Z + k, k == 0 ? "gold_block" : slab("polished_blackstone"));
        }
        // lamps along the way and in the corners
        for (int z : new int[]{30, 36, 48, 55}) for (int s : new int[]{-1, 1}) lamp(s * (z == 30 || z == 55 ? 5 : 11), z);
        for (int z : new int[]{-3, 13}) for (int s : new int[]{-1, 1}) planter(s * 16, z == -3 ? 4 : 13);
    }

    /** A lamp post with two lanterns. */
    private void lamp(int x, int z) {
        int y = F + 1;
        c.set(x, y, z, "polished_blackstone_bricks");
        for (int k = 1; k <= 3; k++) c.set(x, y + k, z, "polished_blackstone_wall");
        c.set(x, y + 4, z, "polished_blackstone_bricks");
        for (int s : new int[]{-1, 1}) {
            c.set(x + s, y + 4, z, slabTop("polished_blackstone"));
            c.set(x + s, y + 3, z, "lantern[hanging=true]");
        }
        c.set(x, y + 5, z, slab("polished_cinnabar"));
    }

    /** A round bed with benches: low, so the arcades stay in view. */
    private void planter(int cx, int cz) {
        a.disc(cx, F + 1, cz, 2.4, (x, z, d) -> d > 1.5 ? stairs("smooth_quartz", Math.abs(x) >= Math.abs(z) ? x > 0 ? "west" : "east" : z > 0 ? "north" : "south") : "grass_block");
        for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++) c.set(cx + x, F + 2, cz + z, x == 0 && z == 0 ? "torchflower" : (x + z & 1) == 0 ? "red_tulip" : "white_tulip");
    }

    /** The Mystery Crate under a red dome on eight columns. */
    private void rotunda() {
        int cz = CRATE_Z;
        a.disc(0, F, cz, 7.4, (x, z, d) -> d > 6.5 ? "polished_blackstone" : d > 5.5 ? "smooth_quartz" : d > 4.4 ? LINE : d > 3.5 ? "polished_blackstone" : (x + z & 1) == 0 ? "smooth_quartz" : "polished_deepslate");
        a.disc(0, F + 1, cz, 1.5, (x, z, d) -> d < 0.5 ? "gold_block" : d < 1.1 ? "chiseled_quartz_block" : stairs("quartz", z > 0 ? "north" : "south"));
        for (int i = 0; i < 8; i++) {
            double an = Math.PI / 8 + i * Math.PI / 4;
            int x = (int) Math.round(Math.cos(an) * 6.5), z = cz + (int) Math.round(Math.sin(an) * 6.5);
            c.set(x, F + 1, z, "polished_deepslate");
            for (int y = F + 2; y <= F + 7; y++) c.set(x, y, z, "quartz_pillar[axis=y]");
            c.set(x, F + 8, z, "chiseled_quartz_block");
        }
        a.disc(0, F + 9, cz, 7.6, (x, z, d) -> d > 6.6 ? under("quartz", Math.abs(x) >= Math.abs(z) ? x > 0 ? "west" : "east" : z > 0 ? "north" : "south") : d > 5.6 ? "quartz_bricks" : null);
        a.disc(0, F + 10, cz, 7.6, (x, z, d) -> d > 5.6 ? d > 6.6 ? slab("polished_blackstone") : "polished_cinnabar" : null);
        // the dome
        for (int k = 0; k < 6; k++) {
            double r = Math.sqrt(Math.max(0, 6.7 * 6.7 - k * k * 1.35)), up = Math.sqrt(Math.max(0, 6.7 * 6.7 - (k + 1) * (k + 1) * 1.35));
            int y = F + 11 + k;
            a.disc(0, y, cz, r, (x, z, d) -> d > up - 1.2 ? d > up ? stairs("polished_cinnabar", Math.abs(x) >= Math.abs(z) ? x > 0 ? "west" : "east" : z > 0 ? "north" : "south") : (Math.abs(x) == 0 || Math.abs(z) == 0) ? "gold_block" : "polished_cinnabar" : null);
        }
        a.disc(0, F + 17, cz, 1.6, "polished_cinnabar");
        c.set(0, F + 18, cz, "gold_block");
        c.set(0, F + 19, cz, "gold_block");
        c.set(0, F + 20, cz, "lightning_rod[facing=up]");
        c.set(0, F + 16, cz, "sea_lantern");
    }

    /** A market stall facing the middle of the court: a counter-less stage with a striped awning and its own goods. */
    private void stall(int s, int z, String[] cloth, int kind) {
        int x = STALL_X;
        for (int dz = -2; dz <= 2; dz++) for (int dx = -1; dx <= 3; dx++) c.set((x + dx) * s, F + 1, z + dz, dx == -1 ? slab("polished_blackstone") : dx == 3 || Math.abs(dz) == 2 ? "polished_deepslate" : dx == 1 && dz == 0 ? "gold_block" : "dark_oak_planks");
        for (int dz : new int[]{-2, 2}) {
            for (int y = F + 2; y <= F + 5; y++) c.set((x + 3) * s, y, z + dz, "stripped_dark_oak_log[axis=y]");
            for (int y = F + 2; y <= F + 4; y++) c.set(x * s, y, z + dz, "dark_oak_fence");
            c.set(x * s, F + 5, z + dz, "stripped_dark_oak_log[axis=y]");
        }
        for (int dz = -1; dz <= 1; dz++) for (int y = F + 2; y <= F + 5; y++) c.set((x + 3) * s, y, z + dz, y == F + 5 ? "dark_oak_planks" : "spruce_planks");
        // the awning slopes to the front
        for (int dz = -3; dz <= 3; dz++) {
            String w = cloth[Math.floorMod(dz, 2)];
            c.set((x + 3) * s, F + 7, z + dz, slab2(w));
            c.set((x + 2) * s, F + 6, z + dz, slabTop2(w));
            c.set((x + 1) * s, F + 6, z + dz, slabTop2(w));
            c.set(x * s, F + 6, z + dz, slab2(w));
            c.set((x - 1) * s, F + 5, z + dz, slabTop2(w));
        }
        c.set((x + 1) * s, F + 5, z, "lantern[hanging=true]");
        String[][] goods = {
                {"gold_block", "gold_block", "raw_gold_block"}, {"emerald_block", "barrel[facing=up]", "barrel[facing=up]"}, {"loom[facing=east]", "white_wool", "red_wool"}, {"cartography_table", "barrel[facing=up]", "chest[facing=east]"},
                {"lectern[facing=west]", "bookshelf", "chiseled_bookshelf[facing=west]"}, {"enchanting_table", "bookshelf", "bookshelf"}, {"cake", "pink_concrete", "note_block"}, {"blue_concrete", "jukebox", "light_blue_concrete"}};
        c.set((x + 2) * s, F + 2, z - 1, goods[kind][1]);
        c.set((x + 2) * s, F + 2, z + 1, goods[kind][2]);
        c.set((x + 2) * s, F + 3, z + 1, goods[kind][0].startsWith("lectern") || goods[kind][0].startsWith("enchanting") || goods[kind][0].equals("cake") || goods[kind][0].endsWith("_block") || goods[kind][0].endsWith("concrete") ? goods[kind][0] : goods[kind][0]);
    }

    private static String slab2(String wool) {
        return wool + "_slab[type=bottom]";
    }

    private static String slabTop2(String wool) {
        return wool + "_slab[type=top]";
    }

    // ---------------------------------------------------------------- the Hall of Fame

    /** Middle of the podium in the hall and the height players stand at in it. */
    static final int POD_Z = 72, HALL_FLOOR = F + 2;

    private static final String[] T7 = {"######", "######", "..##..", "..##..", "..##..", "..##..", "..##.."}, O7 = {".####.", "######", "##..##", "##..##", "##..##", "######", ".####."},
            P7 = {"#####.", "######", "##..##", "######", "#####.", "##....", "##...."};

    private void hall() {
        int z0 = HALL_Z + 2, z1 = 77, w = 13;
        a.box(-w - 1, F - 4, z0 - 1, w + 1, F, z1 + 1, "deepslate_bricks");
        for (int x = -w; x <= w; x++) for (int z = z0; z <= z1; z++) {
            boolean wall = Math.abs(x) == w || z == z0 || z == z1;
            c.set(x, F + 1, z, Math.abs(x) <= 1 ? "red_wool" : Math.abs(x) == 2 ? "gold_block" : (x + z & 1) == 0 ? "polished_deepslate" : "smooth_quartz");
            for (int y = F + 2; y <= F + 14; y++) {
                if (wall) c.set(x, y, z, y < F + 4 ? "polished_deepslate" : y == F + 12 ? "polished_cinnabar" : patch(x, y, z, 7, 121, "quartz_bricks", "smooth_quartz", "quartz_bricks"));
                else c.clear(x, y, z);
            }
            if (!wall) c.set(x, F + 14, z, Math.floorMod(x, 6) == 0 || Math.floorMod(z, 6) == 0 ? "stripped_dark_oak_log[axis=x]" : "dark_oak_planks");
        }
        // columns inside and out, windows between
        for (int z = z0 + 3; z < z1; z += 5) {
            for (int y = F + 2; y <= F + 13; y++) {
                a.m(w - 1, y, z, y == F + 2 ? "polished_deepslate" : y == F + 13 ? "chiseled_quartz_block" : "quartz_pillar[axis=y]");
                a.m(w + 1, y - 1, z, y == F + 2 ? "polished_deepslate" : y == F + 13 ? "chiseled_quartz_block" : "quartz_pillar[axis=y]");
            }
            if (z + 2 < z1 - 1) for (int y = F + 5; y <= F + 10; y++) for (int k = 2; k <= 3; k++) a.m(w, y, z + k, PANE);
            a.m(w - 2, F + 11, z, "lantern[hanging=true]");
            a.m(w - 2, F + 12, z, "iron_chain[axis=y]");
            a.m(w - 2, F + 13, z, "iron_chain[axis=y]");
        }
        // the portico: steps, six columns, a pediment
        for (int x = -w - 1; x <= w + 1; x++) {
            c.set(x, F + 1, z0 - 1, "polished_andesite");
            c.set(x, F + 1, z0 - 2, "polished_andesite");
            c.set(x, F + 1, z0 - 3, slab("smooth_quartz"));
            c.set(x, F + 13, z0 - 1, "quartz_bricks");
            c.set(x, F + 13, z0 - 2, "quartz_bricks");
            c.set(x, F + 13, z0 - 3, under("quartz", "south"));
            c.set(x, F + 14, z0 - 1, "polished_blackstone");
            c.set(x, F + 14, z0 - 2, "polished_blackstone");
            c.set(x, F + 14, z0 - 3, "polished_cinnabar");
        }
        for (int x : new int[]{6, 10, 14}) {
            for (int y = F + 2; y <= F + 12; y++) a.m(x, y, z0 - 2, y == F + 2 ? "polished_deepslate" : y == F + 12 ? "chiseled_quartz_block" : "quartz_pillar[axis=y]");
        }
        // door
        for (int x = -5; x <= 5; x++) for (int y = F + 2; y <= F + 11; y++) {
            boolean frame = Math.abs(x) == 5 || y == F + 11;
            if (frame) c.set(x, y, z0, y == F + 11 && x == 0 ? "gold_block" : "polished_blackstone");
            else c.clear(x, y, z0);
        }
        for (int s : new int[]{-4, 4}) c.set(s, F + 10, z0, under("polished_blackstone", s < 0 ? "west" : "east"));
        // the roof with its gables
        for (int k = 0; k <= 8; k++) for (int z = z0 - 3; z <= z1 + 1; z++) {
            int x = w + 2 - k * 2;
            if (x < 0) break;
            a.m(x, F + 15 + k, z, stairs("polished_cinnabar", "west"));
            if (x > 0) a.m(x - 1, F + 15 + k, z, "polished_cinnabar");
            if (x > 1) a.m(x - 1, F + 16 + k, z, slab("polished_cinnabar"));
            if (z == z0 - 2 || z == z1) for (int q = 0; q < x - 1; q++) a.m(q, F + 15 + k, z, "smooth_quartz");
        }
        for (int z = z0 - 3; z <= z1 + 1; z++) c.set(0, F + 23, z, slab("polished_blackstone"));
        c.set(0, F + 23, z0 - 3, "gold_block");
        c.set(0, F + 24, z0 - 3, "lightning_rod[facing=up]");
        // the podium: the first in the middle, highest (heights as Leaderboards.POD wants them)
        String[] col = {"gold_block", "iron_block", "waxed_copper_block", "polished_deepslate", "polished_deepslate"};
        int[][] pod = {{0, 3}, {3, 2}, {-3, 2}, {6, 1}, {-6, 1}};
        for (int i = 0; i < 5; i++) for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) for (int y = 0; y < pod[i][1]; y++) {
            boolean head = y == pod[i][1] - 1;
            c.set(pod[i][0] + dx, HALL_FLOOR + y, POD_Z + dz, head ? dx == 0 && dz == 0 ? col[i] : "smooth_quartz" : dz == -1 && dx == 0 ? col[i] : "polished_blackstone");
        }
        for (int s : new int[]{0, 3, -3, 6, -6}) c.set(s, F + 9, POD_Z - 3, LIGHT);
        // a light, even room: the red windows alone would leave it dark
        for (int x = 0; x <= 10; x += 5) for (int z = z0 + 2; z < z1 - 2; z += 4) for (int y : new int[]{F + 3, F + 6, F + 10}) if (c.empty(x, y, z) && c.empty(-x, y, z)) a.m(x, y, z, LIGHT);
        // the wall behind it: TOP in gold on black
        a.box(-11, F + 4, z1 - 1, 11, F + 13, z1 - 1, "black_concrete");
        for (int x = -11; x <= 11; x++) {
            c.set(x, F + 3, z1 - 1, "polished_cinnabar");
        }
        // mirrored: this wall is read looking south
        String[][] top = {P7, O7, T7};
        int x = -10;
        for (String[] g : top) {
            for (int r = 0; r < 7; r++) for (int i = 0; i < 6; i++) if (g[r].charAt(5 - i) == '#') c.set(x + i, F + 13 - r, z1 - 2, "gold_block");
            x += 7;
        }
        for (int s : new int[]{-8, 0, 8}) for (int z : new int[]{66, 70, 74}) c.set(s, F + 14, z, GLOW);
    }

    // ---------------------------------------------------------------- the lake

    private static double lakeEdge(int x, int z) {
        return Math.hypot((x - LAKE_X) / 13.5, (z - LAKE_Z) / 14.5) + (PkCanvas.fbm(x * 0.12, z * 0.12, 131, 2) - 0.5) * 0.28;
    }

    private void lake() {
        for (int x = 28; x <= 68; x++) for (int z = 20; z <= 64; z++) {
            double e = lakeEdge(x, z);
            if (e > 1.12 || shore(x, z) > 0.98 || paved(x, z)) continue;
            int g = ground(x, z);
            for (int y = F; y <= g + 2; y++) c.clear(x, y, z);
            if (e < 1) {
                int depth = 1 + (int) ((1 - e) * 7);
                for (int y = F - 1 - depth; y <= F - 1; y++) c.set(x, y, z, y == F - 1 - depth ? patch(x, y, z, 4, 132, "sand", "gravel", "clay", "sand") : "water");
                if (e > 0.75 && PkCanvas.hash(x, z, 133) < 0.12) c.set(x, F, z, "lily_pad");
                if (depth > 1 && PkCanvas.hash(x, z, 134) < 0.15) c.set(x, F - depth, z, "seagrass");
            } else {
                c.set(x, F, z, c.empty(x, F - 1, z) ? "grass_block" : patch(x, F, z, 4, 135, "sand", "grass_block", "gravel", "grass_block"));
                if (PkCanvas.hash(x, z, 136) < 0.14 && lakeEdge(x - 1, z) < 1 && c.get(x, F, z).equals("sand")) for (int k = 1; k <= 2 + (int) (PkCanvas.hash(z, x, 137) * 2); k++) c.set(x, F + k, z, "sugar_cane");
            }
        }
        // the path from the arcade and the pier
        int[][] way = {{36, 22}, {37, 24}, {38, 27}, {39, 30}, {39, 32}};
        for (int i = 0; i + 1 < way.length; i++) for (int k = 0; k <= 4; k++) {
            double t = k / 4.0;
            int px = (int) Math.round(way[i][0] + (way[i + 1][0] - way[i][0]) * t), pz = (int) Math.round(way[i][1] + (way[i + 1][1] - way[i][1]) * t);
            for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) {
                for (int y = F + 1; y <= F + 4; y++) c.clear(px + dx, y, pz + dz);
                if (!paved(px + dx, pz + dz)) c.set(px + dx, F, pz + dz, patch(px + dx, F, pz + dz, 3, 138, "gravel", "stone_bricks", "polished_andesite", "coarse_dirt"));
            }
        }
        for (int k = 0; k <= 12; k++) for (int w = -1; w <= 1; w++) {
            int x = 39 + (k > 5 ? k - 5 : 0), z = 33 + Math.min(k, 5) + w * 0;
            int px = k <= 5 ? 39 + w : x, pz = k <= 5 ? z : 38 + w;
            c.set(px, F, pz, "spruce_planks");
            for (int y = F + 1; y <= F + 3; y++) c.clear(px, y, pz);
        }
        for (int[] p : new int[][]{{37, 33}, {41, 35}, {37, 39}, {42, 40}, {46, 36}, {46, 40}}) {
            for (int y = F - 4; y <= F + 1; y++) c.set(p[0], y, p[1], "stripped_spruce_log[axis=y]");
            c.set(p[0], F + 2, p[1], "lantern");
        }
        for (int z = 37; z <= 39; z++) for (int x = 46; x <= 48; x++) c.set(x, F, z, "spruce_planks");
        hut(33, 31);
        boat(52, 47);
    }

    /** Position the fisherman and the players who fish stand at. */
    static final double[] FISHER = {40.5, F + 1, 36.5}, PIER = {47.5, F + 1, 38.5};

    /** The fisherman's hut on the shore. */
    private void hut(int cx, int cz) {
        for (int x = -3; x <= 3; x++) for (int z = -2; z <= 3; z++) {
            for (int y = F - 2; y <= F; y++) c.set(cx + x, y, cz + z, "cobblestone");
            for (int y = F + 1; y <= F + 9; y++) c.clear(cx + x, y, cz + z);
            boolean wall = Math.abs(x) == 3 || z == -2 || z == 3, corner = Math.abs(x) == 3 && (z == -2 || z == 3);
            c.set(cx + x, F, cz + z, "spruce_planks");
            if (wall) for (int y = F + 1; y <= F + 4; y++) c.set(cx + x, y, cz + z, corner ? "spruce_log[axis=y]" : y == F + 1 ? "cobblestone" : (x == 0 || z == 0 || z == 1) && y == F + 3 && x != 3 ? "glass_pane" : "stripped_spruce_log[axis=" + (Math.abs(x) == 3 ? "z" : "x") + "]");
        }
        c.clear(cx + 3, F + 1, cz);
        c.clear(cx + 3, F + 2, cz);
        c.clear(cx + 3, F + 1, cz + 1);
        c.clear(cx + 3, F + 2, cz + 1);
        c.roof(cx - 3, cz - 2, cx + 3, cz + 3, F + 5, false, "spruce", "stripped_spruce_log[axis=y]");
        c.set(cx - 2, F + 1, cz + 2, "barrel[facing=up]");
        c.set(cx - 2, F + 2, cz + 2, "barrel[facing=east]");
        c.set(cx - 1, F + 1, cz + 2, "barrel[facing=up]");
        c.set(cx - 2, F + 1, cz - 1, "smoker[facing=south,lit=true]");
        c.set(cx, F + 4, cz, "lantern[hanging=true]");
        c.set(cx, F + 5, cz, "spruce_planks");
        c.set(cx + 4, F + 1, cz + 3, "barrel[facing=up]");
        c.set(cx + 4, F + 1, cz - 1, "composter");
    }

    /** A small fishing boat at anchor. */
    private void boat(int cx, int cz) {
        int[] half = {0, 1, 2, 2, 2, 2, 1};
        for (int i = 0; i < half.length; i++) for (int w = -half[i]; w <= half[i]; w++) {
            int x = cx - 3 + i;
            c.set(x, F - 1, cz + w, "dark_oak_planks");
            if (Math.abs(w) == half[i] || i == 0 || i == half.length - 1) c.set(x, F, cz + w, i == 0 || i == 6 ? "red_concrete" : slab("red_concrete"));
            else c.clear(x, F, cz + w);
        }
        for (int y = F; y <= F + 6; y++) c.set(cx, y, cz, "stripped_dark_oak_log[axis=y]");
        for (int y = F + 2; y <= F + 6; y++) for (int k = 1; k <= F + 7 - y; k++) c.set(cx + k, y, cz, y % 2 == 0 ? "white_wool" : "red_wool");
        c.set(cx, F + 7, cz, "lantern");
    }

    // ---------------------------------------------------------------- gardens

    private void gardens() {
        greatTree(-50, 42);
        path(-24, 36, -40, 41);
        path(-40, 41, -46, 30);
        path(-46, 30, -45, 5);
        path(-45, 5, -44, -20);
        path(38, 20, 46, 6);
        path(46, 6, 45, -20);
        // a grove on both sides, denser to the shore
        int[][] t = {{40, -10}, {43, -28}, {53, -14}, {56, 2}, {52, 14}, {42, 8}, {60, 18}, {28, 60}, {36, 60}, {30, 70}, {46, 62}, {24, 77}, {55, 60}, {62, 30}, {50, -2}, {61, -8}, {47, -36}, {40, 0}};
        for (int i = 0; i < t.length; i++) for (int s : new int[]{-1, 1}) {
            int x = t[i][0] * s + c.r.nextInt(3) - 1, z = t[i][1] + c.r.nextInt(3) - 1;
            if (s < 0 && Math.hypot(x + 50, z - 42) < 14 || shore(x, z) > 0.9 || s > 0 && lakeEdge(x, z) < 1.25 || !grass(x, z)) continue;
            int y = c.ground(x, z) + 1;
            switch ((i + (s < 0 ? 1 : 0)) % 4) {
                case 0 -> poplar(x, y, z, 12 + c.r.nextInt(5));
                case 1 -> c.spruce(x, y, z, 10 + c.r.nextInt(5));
                case 2 -> maple(x, y, z, 6 + c.r.nextInt(2));
                default -> c.birch(x, y, z, 7 + c.r.nextInt(2));
            }
        }
        // spruces behind the gate
        for (int x = -24; x <= 24; x += 8) if (shore(x, -50) < 0.88 && grass(x, -51)) c.spruce(x, c.ground(x, -51) + 1, -51, 11 + c.r.nextInt(4));
        // rocks, bushes, flowers and grass where nothing else is
        for (int i = 0; i < 46; i++) {
            int x = c.r.nextInt(130) - 65, z = c.r.nextInt(140) - 58;
            if (shore(x, z) > 0.93 || wild(x, z) < 3 || !grass(x, z)) continue;
            int y = c.ground(x, z);
            if (i % 3 == 0) c.boulder(x, y, z, 1.2 + c.r.nextDouble(), "stone", "andesite", "mossy_cobblestone", "cobblestone");
            else c.bush(x, y, z, i % 3 == 1 ? "red_poplar_leaves" : "spruce_leaves");
        }
        for (int x = -72; x <= 72; x++) for (int z = -66; z <= 88; z++) {
            int y = ground(x, z);
            if ("grass_block".equals(c.get(x, y, z)) && c.empty(x, y + 1, z)) c.dress(x, y, z, 0.16, 0.035);
        }
        // hedges along the arcades' outer walls and the court
        for (int z = -10; z <= 24; z++) if (z % 7 != 0) for (int s : new int[]{-1, 1}) c.set(35 * s, ground(35 * s, z) + 1, z, "spruce_leaves");
        for (int z = 29; z <= 54; z++) a.m(22, F + 1, z, z % 5 == 0 ? "polished_blackstone_bricks" : "azalea_leaves");
        for (int z = 30; z <= 54; z += 5) a.m(22, F + 2, z, "lantern");
        // an opening to the garden with the great tree
        a.clear(-22, F + 1, 34, -21, F + 3, 38);
        for (int z = 34; z <= 38; z++) c.set(-22, F, z, "polished_andesite");
    }

    private boolean grass(int x, int z) {
        int y = c.ground(x, z);
        String b = c.get(x, y, z);
        return b != null && b.equals("grass_block") && c.empty(x, y + 1, z) && c.empty(x, y + 5, z);
    }

    private void path(int x1, int z1, int x2, int z2) {
        int n = (int) Math.hypot(x2 - x1, z2 - z1);
        for (int i = 0; i <= n; i++) {
            double t = i / (double) n, bend = Math.sin(t * Math.PI) * 2.5;
            int px = (int) Math.round(x1 + (x2 - x1) * t + (z2 - z1) / (double) n * bend), pz = (int) Math.round(z1 + (z2 - z1) * t - (x2 - x1) / (double) n * bend);
            for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) {
                if (Math.abs(dx) + Math.abs(dz) == 2 && PkCanvas.hash(px + dx, pz + dz, 141) < 0.5) continue;
                int y = ground(px + dx, pz + dz);
                String b = c.get(px + dx, y, pz + dz);
                if ("grass_block".equals(b)) c.set(px + dx, y, pz + dz, patch(px + dx, y, pz + dz, 3, 142, "gravel", "dirt_path", "stone_bricks", "dirt_path", "polished_andesite"));
            }
            if (i % 9 == 4 && i < n - 3) {
                int lx = px + (Math.abs(z2 - z1) > Math.abs(x2 - x1) ? 2 : 0), lz = pz + (Math.abs(z2 - z1) > Math.abs(x2 - x1) ? 0 : 2), y = ground(lx, lz);
                c.set(lx, y + 1, lz, "polished_blackstone_wall");
                c.set(lx, y + 2, lz, "lantern");
            }
        }
    }

    /** A slim red poplar. */
    private void poplar(int x, int y, int z, int h) {
        for (int k = 0; k < h; k++) c.set(x, y + k, z, "poplar_log[axis=y]");
        c.blob(x + 0.5, y + h * 0.62, z + 0.5, 2.3, h * 0.48, 2.3, 0.35, "red_poplar_leaves[persistent=true]");
        c.set(x, y + h, z, "red_poplar_leaves[persistent=true]");
        c.soft(x, y + h + 1, z, "red_poplar_leaves[persistent=true]");
    }

    /** A broad red tree. */
    private void maple(int x, int y, int z, int h) {
        c.oak(x, y, z, h, "poplar_log", "red_poplar_leaves");
    }

    /** The old tree on the hill, with benches and lanterns under it. */
    private void greatTree(int cx, int cz) {
        int y = ground(cx, cz) + 1, h = 13;
        for (int k = -3; k < h; k++) {
            double r = k < 1 ? 3.1 : k < 3 ? 2.4 : k < 8 ? 1.8 : 1.5;
            for (int x = -3; x <= 3; x++) for (int z = -3; z <= 3; z++) if (Math.hypot(x, z) + PkCanvas.hash(x, z, 151) * 0.5 <= r) c.set(cx + x, y + k, cz + z, "poplar_log[axis=y]");
        }
        for (int i = 0; i < 7; i++) {
            double an = i * Math.PI * 2 / 7 + 0.3, len = 7 + (i % 3) * 1.6, up = h + 1 + (i % 2) * 3;
            double ex = cx + 0.5 + Math.cos(an) * len, ez = cz + 0.5 + Math.sin(an) * len, ey = y + up;
            c.branch(cx + 0.5, y + h - 4 - i % 3, cz + 0.5, ex, ey, ez, "poplar_log");
            c.branch(cx + 0.5, y + h - 3 - i % 3, cz + 0.5, ex, ey + 1, ez, "poplar_log");
            c.blob(ex, ey + 1, ez, 4.6, 2.7, 4.6, 0.38, "red_poplar_leaves[persistent=true]");
            // lanterns on chains under the crown
            int lx = (int) Math.floor(cx + 0.5 + Math.cos(an) * len * 0.8), lz = (int) Math.floor(cz + 0.5 + Math.sin(an) * len * 0.8);
            int ly = (int) ey - 2;
            while (ly > y && c.empty(lx, ly + 1, lz)) ly++;
            if (c.empty(lx, ly, lz)) {
                int drop = 2 + i % 3;
                for (int k = 0; k < drop; k++) if (c.empty(lx, ly - k, lz)) c.set(lx, ly - k, lz, k == drop - 1 ? "lantern[hanging=true]" : "iron_chain[axis=y]");
            }
        }
        c.blob(cx + 0.5, y + h + 4, cz + 0.5, 6.5, 3.6, 6.5, 0.35, "red_poplar_leaves[persistent=true]");
        // benches round the trunk
        for (int[] b : new int[][]{{5, 0}, {-5, 0}, {0, 5}, {0, -5}}) for (int k = -1; k <= 1; k++) {
            int x = cx + b[0] + (b[0] == 0 ? k : 0), z = cz + b[1] + (b[1] == 0 ? k : 0), g = ground(x, z);
            c.set(x, g + 1, z, stairs("dark_oak", b[0] > 0 ? "west" : b[0] < 0 ? "east" : b[1] > 0 ? "north" : "south"));
        }
    }

    // ---------------------------------------------------------------- the sky round it

    private void sky() {
        // little islands drifting round, each with a tree
        int[][] isle = {{-92, 96, -34, 9}, {90, 104, -44, 8}, {94, 92, 26, 10}, {-96, 106, 34, 8}, {74, 88, 92, 9}, {-70, 94, 94, 10}, {58, 112, -78, 7}, {-60, 108, -80, 7}};
        String[] rock = {"stone", "andesite", "tuff", "cobblestone"};
        for (int i = 0; i < isle.length; i++) {
            int[] o = isle[i];
            c.island(o[0], o[1], o[2], o[3], o[3] * 1.5, "grass_block", "dirt", rock);
            int y = c.ground(o[0], o[2]) + 1;
            if (i % 3 == 0) maple(o[0], y, o[2], 5);
            else if (i % 3 == 1) c.spruce(o[0], y, o[2], 10);
            else {
                poplar(o[0] - 1, y, o[2], 11);
                c.birch(o[0] + 3, c.ground(o[0] + 3, o[2] + 1) + 1, o[2] + 1, 6);
            }
        }
        airship(-62, 142, 2);
    }

    /** The Redline airship over the western garden, its nose to the north. */
    private void airship(int cx, int cy, int cz) {
        int L = 21;
        for (int z = -L; z <= L; z++) {
            double t = z / (double) L, r = 7.2 * Math.sqrt(Math.max(0, 1 - Math.pow(Math.abs(t), 2.4)));
            for (int x = -8; x <= 8; x++) for (int y = -8; y <= 8; y++) {
                double d = Math.hypot(x, y);
                if (d > r || d < r - 1.6 && Math.abs(z) < L - 2) continue;
                double an = Math.toDegrees(Math.atan2(y, x));
                boolean stripe = Math.abs(y) <= 1;
                c.set(cx + x, cy + y, cz + z, Math.abs(z) > L - 4 ? "polished_cinnabar" : stripe ? "white_wool" : ((int) Math.floor((an + 360) / 30) & 1) == 0 ? "red_wool" : "red_concrete");
            }
        }
        // fins
        for (int k = 0; k < 6; k++) for (int q = 0; q <= k; q++) {
            c.set(cx, cy + 3 + q, cz + L - 5 + k, "white_wool");
            c.set(cx, cy - 3 - q, cz + L - 5 + k, "white_wool");
            c.set(cx + 3 + q, cy, cz + L - 5 + k, "red_concrete");
            c.set(cx - 3 - q, cy, cz + L - 5 + k, "red_concrete");
        }
        // the gondola on chains
        for (int z = -6; z <= 6; z++) for (int x = -2; x <= 2; x++) {
            boolean edge = Math.abs(x) == 2 || Math.abs(z) == 6;
            if (Math.abs(x) == 2 && Math.abs(z) == 6) continue;
            c.set(cx + x, cy - 12, cz + z, "dark_oak_planks");
            if (Math.abs(x) < 2 && Math.abs(z) < 5) c.set(cx + x, cy - 13, cz + z, "dark_oak_planks");
            if (edge) {
                c.set(cx + x, cy - 11, cz + z, "dark_oak_planks");
                c.set(cx + x, cy - 10, cz + z, z % 3 == 0 ? "stripped_dark_oak_log[axis=y]" : "yellow_stained_glass");
            }
            c.set(cx + x, cy - 9, cz + z, slab("dark_oak"));
        }
        for (int z : new int[]{-5, 0, 5}) for (int s : new int[]{-1, 1}) c.set(cx + s, cy - 8, cz + z, "iron_chain[axis=y]");
        for (int z = -4; z <= 4; z += 4) c.set(cx, cy - 11, cz + z, GLOW);
        // engines
        for (int s : new int[]{-1, 1}) {
            for (int z = 0; z <= 3; z++) c.set(cx + 4 * s, cy - 11, cz + z, z == 3 ? "polished_blackstone" : "waxed_copper_block");
            c.set(cx + 3 * s, cy - 11, cz + 1, "polished_blackstone");
            for (int k = -2; k <= 2; k++) if (k != 0) c.set(cx + 4 * s, cy - 11 + k, cz + 4, "dark_oak_fence");
        }
    }
}
