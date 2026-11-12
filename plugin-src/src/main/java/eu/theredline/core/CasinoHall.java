package eu.theredline.core;

/**
 * The casino's building, laid out the way a builder would rather than as one box:
 * <ul>
 *   <li>a <b>rotunda</b> round the Lucky Wheel: a colonnade of 16 cream columns with gold capitals, a lit drum with
 *       glowing windows and a coffered dome with gold ribs, bands of light and an oculus, a great chandelier hanging
 *       from its crown;</li>
 *   <li>lower <b>halls</b> round it with a coffered ceiling (dark beams, lit coffers), the side galleries of slot
 *       machines and the back bar under dropped ceilings with a cove light along their edge;</li>
 *   <li><b>walls</b> with a stone plinth, dark wood wainscot and chair rail, cream panels with crimson insets
 *       between quartz pilasters with gold capitals, a gold frieze and lamps on the pilasters;</li>
 *   <li>the <b>foyer</b> by the doors with a lit fountain, the cashier's booth and the show car's podium; the bar,
 *       the lounges, the blackjack pits and the roulettes in the north half.</li>
 * </ul>
 * Only blocks: no server objects, so it can also be drawn and checked offline. Where the games' blocks are
 * (machines, tables, roulettes, the bar, the cashier, the wheel) comes from the {@link Layout}.
 */
final class CasinoHall {
    interface Sink {
        void put(int x, int y, int z, String block);

        /** The block there now ("air" for none), without "minecraft:". */
        String get(int x, int y, int z);
    }

    record Layout(int y, int half, int[][] machines, int[][] tables, int[][] roulettes, int barZ, int barX,
                  int[] cashier, int[] podium, int[] fountain, int wheelR, int[] prizes) {}

    /** The colonnade's radius; the halls' ceiling; the dome's springing and its height (all above the floor). */
    static final int ROTUNDA = 15, CEIL = 10, DOME_BASE = 16, DOME_H = 11;
    /** Where the outer chandeliers hang. */
    static final int[][] CHANDELIERS = {{-22, 0}, {22, 0}, {0, 20}, {0, -21}, {-22, -21}, {22, -21}, {-22, 21}, {22, 21}};

    private final Sink s;
    private final Layout l;
    private final int Y, H;

    private CasinoHall(Sink s, Layout l) {
        this.s = s;
        this.l = l;
        this.Y = l.y();
        this.H = l.half();
    }

    static void build(Sink s, Layout l) {
        CasinoHall h = new CasinoHall(s, l);
        h.shell();
        h.rotunda();
        h.stage();
        h.slotBanks();
        h.pits();
        h.roulettes();
        h.bar();
        h.lounge(-22);
        h.lounge(22);
        h.cashier();
        h.podium();
        h.foyer();
        h.northPlanter();
        for (int[] c : CHANDELIERS) h.chandelier(c[0], c[1]);
        h.lights();
    }

    private void put(int x, int y, int z, String b) {
        s.put(x, y, z, b);
    }

    private boolean air(int x, int y, int z) {
        return s.get(x, y, z).equals("air");
    }

    // ---------------------------------------------------------------- floor, walls, ceilings

    /**
     * The floor: cream marble aisles (the cross to the doors) with small dark insets, edged in dark stone; in the
     * rotunda marble laid as a star of 16 rays with a dark ring at its rim, the walking ring round the stage edged
     * with the marquee's lights; in the halls a muted wine-red carpet with a fine brown lattice and gold studs.
     */
    static String floor(int x, int z) {
        double r = Math.hypot(x, z);
        double ring = Math.abs(r - 10.5);
        boolean aisle = Math.abs(x) <= 2 || Math.abs(z) <= 2;
        if (aisle || ring < 1.2) return Math.floorMod(x + z, 4) == 0 && Math.floorMod(x - z, 4) == 0 ? "polished_blackstone" : "smooth_quartz";
        if (ring < 1.75) return "gold_block";
        if (r <= ROTUNDA + 0.5) {
            if (r >= ROTUNDA - 1.2) return "polished_blackstone";
            double a = Math.atan2(z, x) + Math.PI;
            return (int) Math.floor(a / (Math.PI / 8)) % 2 == 0 ? "smooth_quartz" : "calcite";
        }
        if (Math.abs(x) == 3 || Math.abs(z) == 3) return "polished_blackstone";
        int a = Math.floorMod(x + z, 6), b = Math.floorMod(x - z, 6);
        if (a == 0 && b == 0) return "gold_block";
        if (a == 0 || b == 0) return "brown_terracotta";
        return "red_terracotta";
    }

    /** Under a dropped ceiling: the slot galleries along the side walls and the back bar. */
    private boolean soffit(int x, int z) {
        return Math.abs(x) >= H - 5 || z <= -H + 3;
    }

    private void shell() {
        int ceil = Y + CEIL;
        for (int x = -H; x <= H; x++) for (int z = -H; z <= H; z++) {
            put(x, Y - 1, z, "polished_blackstone");
            put(x, Y, z, floor(x, z));
            boolean wall = Math.abs(x) == H || Math.abs(z) == H;
            double r = Math.hypot(x, z);
            if (wall) {
                wall(x, z);
                continue;
            }
            if (r <= ROTUNDA + 0.5) {
                for (int y = Y + 1; y <= Y + DOME_BASE + DOME_H + 2; y++) put(x, y, z, "air");
                continue;
            }
            if (soffit(x, z)) {
                for (int y = Y + 1; y < Y + 8; y++) put(x, y, z, "air");
                for (int y = Y + 8; y <= ceil + 1; y++) put(x, y, z, "dark_oak_planks");
                continue;
            }
            for (int y = Y + 1; y < ceil; y++) put(x, y, z, "air");
            // the coffered ceiling: dark beams on a 6 grid, each coffer one block deeper with a light in its middle
            boolean beam = Math.floorMod(x, 6) == 0 || Math.floorMod(z, 6) == 0;
            boolean mid = Math.floorMod(x, 6) == 3 && Math.floorMod(z, 6) == 3;
            put(x, ceil, z, beam ? "dark_oak_planks" : "air");
            put(x, ceil + 1, z, beam ? "dark_oak_planks" : mid ? (Math.floorMod(x + z, 12) == 0 ? "pearlescent_froglight" : "ochre_froglight") : "smooth_quartz");
            put(x, ceil + 2, z, "dark_oak_planks");
        }
        // the dropped ceilings' edge: a gold trim with a light strip on top (the cove)
        for (int x = -H + 1; x < H; x++) for (int z = -H + 1; z < H; z++) {
            if (!soffit(x, z) || Math.hypot(x, z) <= ROTUNDA + 0.5) continue;
            boolean edge = !soffit(x + 1, z) || !soffit(x - 1, z) || !soffit(x, z + 1) || !soffit(x, z - 1);
            if (!edge) continue;
            put(x, Y + 8, z, "gold_block");
            for (int[] d : new int[][]{{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
                int nx = x + d[0], nz = z + d[1];
                if (!soffit(nx, nz) && Math.abs(nx) < H && Math.abs(nz) < H && Math.hypot(nx, nz) > ROTUNDA + 0.5) put(nx, Y + 9, nz, "pearlescent_froglight");
            }
        }
    }

    /** One column of the outer wall: plinth, wainscot, chair rail, framed panels or a pilaster, the frieze. */
    private void wall(int x, int z) {
        int along = Math.abs(z) == H ? x : z;
        boolean pilaster = Math.floorMod(along, 6) == 0;
        int p = Math.floorMod(along, 6);
        int top = Y + CEIL + 2;
        for (int y = Y + 1; y <= top; y++) {
            String b;
            if (y == Y + 1) b = pilaster ? "chiseled_quartz_block" : "polished_blackstone";
            else if (y == Y + 2) b = pilaster ? "quartz_pillar" : "dark_oak_planks";
            else if (y == Y + 3) b = pilaster ? "quartz_pillar" : "stripped_dark_oak_wood";
            else if (y <= Y + CEIL - 3) {
                if (pilaster) b = "quartz_pillar";
                else if (p == 1 || p == 5 || y == Y + 4 || y == Y + CEIL - 3) b = "smooth_sandstone";
                else b = "crimson_planks";
            } else if (y == Y + CEIL - 2) b = pilaster ? "gold_block" : "smooth_sandstone";
            else if (y == Y + CEIL - 1) b = "gold_block";
            else b = "dark_oak_planks";
            put(x, y, z, b);
        }
    }

    // ---------------------------------------------------------------- the rotunda

    private static double ribAngle(int k) {
        return Math.toRadians(k * 22.5 + 11.25);
    }

    private void rotunda() {
        int R = ROTUNDA;
        // the entablature ring on the colonnade: a lintel, cream, gold, cream
        for (int x = -R - 1; x <= R + 1; x++) for (int z = -R - 1; z <= R + 1; z++) {
            if (Math.abs(Math.hypot(x, z) - R) > 0.6) continue;
            put(x, Y + 9, z, "smooth_quartz_slab[type=top]");
            put(x, Y + 10, z, "smooth_quartz");
            put(x, Y + 11, z, "gold_block");
            put(x, Y + 12, z, "smooth_quartz");
            // the drum: quartz bricks, a band of glowing windows, a gold band where the dome springs
            put(x, Y + 13, z, "quartz_bricks");
            double a = Math.atan2(z, x);
            int sector = (int) Math.floor(((a + Math.PI * 2) % (Math.PI * 2)) / Math.toRadians(11.25));
            put(x, Y + 14, z, sector % 2 == 1 ? "pearlescent_froglight" : "quartz_bricks");
            put(x, Y + 15, z, "gold_block");
        }
        // the colonnade: 16 columns, none on the four aisles to the wheel
        for (int k = 0; k < 16; k++) {
            int cx = (int) Math.round(Math.cos(ribAngle(k)) * R), cz = (int) Math.round(Math.sin(ribAngle(k)) * R);
            put(cx, Y + 1, cz, "chiseled_quartz_block");
            for (int y = Y + 2; y <= Y + 8; y++) put(cx, y, cz, y == Y + 5 ? "gold_block" : "quartz_pillar");
            put(cx, Y + 9, cz, "gold_block");
        }
        // the dome: a shell from the springing up to the crown, gold ribs over the columns, bands of light, an oculus
        int base = Y + DOME_BASE;
        double rr = R + 0.5;
        int[][] top = new int[2 * R + 3][2 * R + 3];
        for (int x = -R - 1; x <= R + 1; x++) for (int z = -R - 1; z <= R + 1; z++) {
            double q = 1 - (x * x + z * z) / (rr * rr);
            top[x + R + 1][z + R + 1] = q <= 0 ? base - 1 : base + (int) Math.round(DOME_H * Math.sqrt(q));
        }
        for (int x = -R; x <= R; x++) for (int z = -R; z <= R; z++) {
            int t = top[x + R + 1][z + R + 1];
            if (t < base) continue;
            int low = t;
            for (int[] d : new int[][]{{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) low = Math.min(low, top[x + d[0] + R + 1][z + d[1] + R + 1] + 1);
            low = Math.max(base, Math.min(low, t));
            double r = Math.hypot(x, z);
            for (int y = low; y <= t; y++) {
                String b;
                if (r < 2.5) b = y == t ? "sea_lantern" : "gold_block";
                else if (onRib(x, z, r)) b = "gold_block";
                else if (Math.floorMod(y - base, 4) == 2) b = "pearlescent_froglight";
                else b = "smooth_quartz";
                put(x, y, z, b);
            }
            put(x, t + 1, z, "dark_oak_planks");
        }
        // the great chandelier, from the crown down over the wheel
        int crown = base + DOME_H;
        for (int y = Y + 19; y < crown; y++) put(0, y, 0, "iron_chain");
        put(0, Y + 18, 0, "gold_block");
        put(0, Y + 17, 0, "pearlescent_froglight");
        put(0, Y + 16, 0, "end_rod[facing=down]");
        for (int k = 0; k < 12; k++) {
            double a = Math.toRadians(k * 30);
            int x = (int) Math.round(Math.cos(a) * 3.4), z = (int) Math.round(Math.sin(a) * 3.4);
            put(x, Y + 18, z, k % 2 == 0 ? "gold_block" : "white_stained_glass");
            put(x, Y + 17, z, k % 2 == 0 ? "lantern[hanging=true]" : "end_rod[facing=down]");
        }
        for (int[] o : new int[][]{{1, 0}, {-1, 0}, {0, 1}, {0, -1}, {2, 0}, {-2, 0}, {0, 2}, {0, -2}}) put(o[0], Y + 18, o[1], "glass");
        for (int[] o : new int[][]{{1, 1}, {-1, 1}, {1, -1}, {-1, -1}}) put(o[0], Y + 19, o[1], "end_rod[facing=up]");
    }

    private static boolean onRib(int x, int z, double r) {
        double a = Math.atan2(z, x);
        for (int k = 0; k < 16; k++) {
            double d = Math.abs(Math.atan2(Math.sin(a - ribAngle(k)), Math.cos(a - ribAngle(k))));
            if (d * r < 0.55) return true;
        }
        return false;
    }

    // ---------------------------------------------------------------- the wheel's stage

    static String prizeBlock(int prize) {
        return switch (prize) {
            case 10 -> "light_gray_concrete";
            case 25 -> "lime_concrete";
            case 50 -> "light_blue_concrete";
            case 100 -> "purple_concrete";
            case 250 -> "orange_concrete";
            default -> "gold_block";
        };
    }

    private void stage() {
        int W = l.wheelR();
        int[] prizes = l.prizes();
        for (int x = -W - 2; x <= W + 2; x++) for (int z = -W - 2; z <= W + 2; z++) {
            double d = Math.hypot(x, z);
            if (d > W + 1.5) continue;
            String b;
            if (d > W + 0.5) b = "gold_block";
            else if (d < 3.5) b = d < 1.5 ? "lodestone" : "polished_blackstone_bricks";
            else {
                double a = Math.atan2(z, x);
                int i = (int) Math.floor(((a < 0 ? a + Math.PI * 2 : a) + Math.PI / prizes.length) / (Math.PI * 2 / prizes.length)) % prizes.length;
                b = prizeBlock(prizes[i]);
            }
            put(x, Y + 1, z, b);
        }
    }

    // ---------------------------------------------------------------- the games' furniture

    /** Slot banks: a dark back wall with a light over each machine, dividers with a neon tube, a stool, a dark mat. */
    private void slotBanks() {
        for (int[] m : l.machines()) {
            int x = m[0], z = m[1];
            int back = x - m[2];
            for (int dz = -1; dz <= 1; dz++) {
                put(back, Y + 1, z + dz, "polished_blackstone_bricks");
                put(back, Y + 2, z + dz, "polished_blackstone_bricks");
                put(back, Y + 3, z + dz, dz == 0 ? "sea_lantern" : "polished_blackstone");
                put(back, Y + 4, z + dz, "gold_block");
            }
            put(x, Y + 1, z, "barrier");
            put(x, Y + 2, z, "barrier");
            if (z + 2 <= H - 5) {
                for (int y = Y + 1; y <= Y + 4; y++) put(x, y, z + 2, y == Y + 4 ? "gold_block" : "polished_blackstone_wall");
                put(x, Y + 5, z + 2, "end_rod[facing=up]");
            }
            for (int dz = 0; dz <= 2 && z + dz <= H - 5; dz++) {
                put(x + m[2], Y, z + dz, "polished_blackstone");
                put(x + m[2] * 2, Y, z + dz, "black_terracotta");
            }
        }
    }

    /** Blackjack pits: felt tables, a dark border, chairs, a velvet rope, a lamp over each. */
    private void pits() {
        for (int[] t : l.tables()) {
            int side = t[0] < 0 ? 1 : -1;
            for (int dx = -1; dx <= 1; dx++) for (int dz = -2; dz <= 2; dz++) put(t[0] + dx, Y + 1, t[1] + dz, "barrier");
            for (int dx = -2; dx <= 2; dx++) for (int dz = -3; dz <= 3; dz++)
                if (Math.abs(dx) == 2 || Math.abs(dz) == 3) put(t[0] + dx, Y, t[1] + dz, "polished_blackstone_bricks");
            // the chairs are models (CasinoDecor), set by Casino
            for (int y = Y + 6; y < Y + CEIL; y++) put(t[0], y, t[1], "iron_chain");
            put(t[0], Y + 5, t[1], "lantern[hanging=true]");
            rope(t[0] - side * 3, t[1] - 4, t[0] - side * 3, t[1] + 4);
        }
    }

    private void rope(int x1, int z1, int x2, int z2) {
        put(x1, Y + 1, z1, "polished_blackstone_wall");
        put(x1, Y + 2, z1, "lantern[hanging=false]");
        put(x2, Y + 1, z2, "polished_blackstone_wall");
        put(x2, Y + 2, z2, "lantern[hanging=false]");
        for (int x = Math.min(x1, x2); x <= Math.max(x1, x2); x++) for (int z = Math.min(z1, z2); z <= Math.max(z1, z2); z++)
            if ((x != x1 || z != z1) && (x != x2 || z != z2)) put(x, Y + 1, z, "red_carpet");
    }

    /** The roulettes in front of the bar, with stools and a lamp over each. */
    private void roulettes() {
        for (int[] r : l.roulettes()) {
            for (int dx = 0; dx <= 1; dx++) {
                put(r[0] + dx, Y + 1, r[1], "barrier");
            }
            for (int dx = -1; dx <= 2; dx++) for (int dz = -1; dz <= 1; dz++)
                if (dx == -1 || dx == 2 || dz != 0) put(r[0] + dx, Y, r[1] + dz, "polished_blackstone_bricks");
            for (int y = Y + 6; y < Y + CEIL; y++) put(r[0], y, r[1], "iron_chain");
            put(r[0], Y + 5, r[1], "lantern[hanging=true]");
        }
    }

    /** The bar along the north wall: the counter with stools, the back bar of cabinets and bottles lit from behind. */
    private void bar() {
        int bz = l.barZ(), bx = l.barX();
        for (int x = -bx; x <= bx; x++) {
            put(x, Y + 1, bz, "stripped_dark_oak_wood");
            put(x, Y + 2, bz, "smooth_quartz_slab[type=bottom]");
            put(x, Y, bz + 1, "polished_blackstone");
            for (int z = bz - 2; z <= bz - 1; z++) put(x, Y, z, "dark_oak_planks");
            put(x, Y + 1, -H + 1, Math.floorMod(x, 4) == 0 ? "smoker[facing=south]" : "barrel[facing=south]");
            put(x, Y + 2, -H + 1, Math.floorMod(x, 3) == 0 ? "brewing_stand" : Math.floorMod(x, 3) == 1 ? "potted_azure_bluet" : "decorated_pot[facing=south]");
            put(x, Y + 3, -H + 1, "spruce_slab[type=top]");
            put(x, Y + 4, -H + 1, Math.floorMod(x, 2) == 0 ? "brewing_stand" : "air");
            for (int y = Y + 2; y <= Y + 4; y++) put(x, y, -H, "ochre_froglight");
            put(x, Y + 5, -H + 1, "gold_block");
        }
        for (int z = bz - 2; z <= bz; z++) {
            put(-bx - 1, Y + 1, z, "stripped_dark_oak_wood");
            put(-bx - 1, Y + 2, z, "smooth_quartz_slab[type=bottom]");
            put(bx + 1, Y + 1, z, "stripped_dark_oak_wood");
            put(bx + 1, Y + 2, z, "smooth_quartz_slab[type=bottom]");
        }
        for (int x = -8; x <= 8; x += 4) {
            for (int y = Y + 5; y < Y + CEIL; y++) put(x, y, bz, "iron_chain");
            put(x, Y + 4, bz, "lantern[hanging=true]");
        }
    }

    /** A lounge in a north corner: cream sofas round a low table on a dark rug, plants and floor lamps. */
    private void lounge(int cx) {
        int cz = -27, sx = Integer.signum(cx);
        for (int dx = -3; dx <= 3; dx++) for (int dz = -2; dz <= 2; dz++) put(cx + dx, Y, cz + dz, Math.abs(dx) == 3 || Math.abs(dz) == 2 ? "gold_block" : "black_terracotta");
        for (int dx = -2; dx <= 2; dx++) put(cx + dx, Y + 1, cz - 2, "smooth_quartz_stairs[facing=north]");
        for (int dz = -1; dz <= 1; dz++) {
            put(cx - 3, Y + 1, cz + dz, "smooth_quartz_stairs[facing=west]");
            put(cx + 3, Y + 1, cz + dz, "smooth_quartz_stairs[facing=east]");
        }
        for (int dx = -1; dx <= 1; dx++) put(cx + dx, Y + 1, cz, "dark_oak_trapdoor[facing=north,half=top]");
        put(cx + 1, Y + 2, cz, "candle[candles=3,lit=true]");
        for (int dx : new int[]{-3, 3}) {
            put(cx + dx, Y + 1, cz - 2, "potted_bamboo");
            put(cx + dx, Y + 1, cz + 2, "dark_oak_fence");
            put(cx + dx, Y + 2, cz + 2, "dark_oak_fence");
            put(cx + dx, Y + 3, cz + 2, "lantern[hanging=false]");
        }
        put(cx - sx * 4, Y + 1, cz, "potted_fern");
    }

    /** The cashier's booth by the door, like a bank teller's: counter, glass partitions, a canopy, the safe behind. */
    private void cashier() {
        int[] c = l.cashier();
        int x1 = c[0], x2 = c[1], z1 = c[2], back = H - 1;
        for (int x = x1; x <= x2; x++) for (int z = z1; z <= back; z++) {
            put(x, Y, z, z == z1 ? "polished_blackstone" : "dark_oak_planks");
            for (int y = Y + 1; y <= Y + 5; y++) put(x, y, z, "air");
        }
        for (int x = x1; x <= x2; x++) {
            boolean post = (x - x1) % 2 == 0;
            put(x, Y + 1, z1, post ? "stripped_dark_oak_wood" : "dark_oak_stairs[facing=north,half=top]");
            put(x, Y + 2, z1, post ? "dark_oak_fence" : "smooth_quartz_slab[type=bottom]");
            put(x, Y + 3, z1, post ? "dark_oak_fence" : "glass_pane[east=true,west=true]");
            put(x, Y + 4, z1, "dark_oak_stairs[facing=north,half=top]");
            put(x, Y + 1, z1 - 1, "red_carpet");
        }
        for (int z = z1 + 1; z <= back; z++) for (int x : new int[]{x1, x2}) {
            put(x, Y + 1, z, "dark_oak_planks");
            put(x, Y + 2, z, z == back ? "dark_oak_fence" : "glass_pane[north=true,south=true]");
            put(x, Y + 3, z, z == back ? "dark_oak_fence" : "glass_pane[north=true,south=true]");
            put(x, Y + 4, z, "dark_oak_slab[type=bottom]");
        }
        for (int x = x1 + 1; x < x2; x++) for (int z = z1 + 1; z <= back; z++) put(x, Y + 4, z, "dark_oak_slab[type=top]");
        for (int x = x1 + 1; x <= x2 - 1; x += 2) put(x, Y + 3, z1 + 2, "lantern[hanging=true]");
        put(x1 + 1, Y + 1, back, "barrel[facing=north]");
        put(x1 + 1, Y + 2, back, "potted_azalea_bush");
        put(x1 + 2, Y + 1, back, "chiseled_bookshelf[facing=north]");
        put(x1 + 3, Y + 1, back, "barrel[facing=north]");
        put(x1 + 3, Y + 2, back, "gold_block");
        put(x2 - 2, Y + 1, back, "iron_block");
        put(x2 - 2, Y + 2, back, "iron_block");
        put(x2 - 2, Y + 2, back - 1, "stone_button[face=wall,facing=north]");
        put(x2 - 1, Y + 1, back, "chest[facing=north]");
        put(x2 - 1, Y + 2, back, "potted_fern");
        for (int x : new int[]{x1 - 1, x2 + 1}) {
            put(x, Y + 1, z1 - 1, "polished_blackstone_wall");
            put(x, Y + 2, z1 - 1, "lantern[hanging=false]");
        }
    }

    /** The podium by the door: a turntable with a gold rim for the show car, a rope of posts round it. */
    private void podium() {
        int cx = l.podium()[0], cz = l.podium()[1];
        for (int dx = -4; dx <= 4; dx++) for (int dz = -4; dz <= 4; dz++) {
            double d = Math.hypot(dx, dz);
            if (d <= 2.6) put(cx + dx, Y + 1, cz + dz, d > 1.9 ? "gold_block" : "polished_blackstone");
            else if (d <= 4.2) put(cx + dx, Y, cz + dz, "polished_blackstone_bricks");
        }
        for (int[] o : new int[][]{{-4, 0}, {4, 0}, {0, -4}, {0, 4}, {-3, -3}, {3, -3}, {-3, 3}, {3, 3}}) {
            put(cx + o[0], Y + 1, cz + o[1], "polished_blackstone_wall");
            put(cx + o[0], Y + 2, cz + o[1], "lantern[hanging=false]");
        }
    }

    // ---------------------------------------------------------------- the foyer and the rest

    /** The doors framed in gold, a red runner to the wheel parting round the fountain, palms. */
    private void foyer() {
        put(0, Y + 1, H, "crimson_door[facing=north,half=lower,hinge=left]");
        put(0, Y + 2, H, "crimson_door[facing=north,half=upper,hinge=left]");
        put(1, Y + 1, H, "crimson_door[facing=north,half=lower,hinge=right]");
        put(1, Y + 2, H, "crimson_door[facing=north,half=upper,hinge=right]");
        for (int y = Y + 1; y <= Y + 3; y++) {
            put(-1, y, H, "gold_block");
            put(2, y, H, "gold_block");
        }
        for (int x = -1; x <= 2; x++) put(x, Y + 3, H, "gold_block");
        int fx = l.fountain()[0], fz = l.fountain()[1];
        for (int z = ROTUNDA + 2; z < H; z++) for (int x = 0; x <= 1; x++)
            if (Math.hypot(x - fx, z - fz) > 4.5) put(x, Y + 1, z, "red_carpet");
        fountain(fx, fz);
        for (int[] c : new int[][]{{-3, H - 2}, {4, H - 2}, {-6, ROTUNDA + 4}, {7, ROTUNDA + 4}}) {
            put(c[0], Y + 1, c[1], "gold_block");
            put(c[0], Y + 2, c[1], "potted_bamboo");
        }
    }

    /** A round basin of water lit from below, a column in the middle; a marble path round it. */
    private void fountain(int cx, int cz) {
        for (int dx = -4; dx <= 4; dx++) for (int dz = -4; dz <= 4; dz++) {
            double d = Math.hypot(dx, dz);
            int x = cx + dx, z = cz + dz;
            if (d > 3.4) {
                if (d <= 4.4) put(x, Y, z, "smooth_quartz");
                continue;
            }
            if (d > 2.5) {
                put(x, Y, z, "polished_blackstone_bricks");
                put(x, Y + 1, z, "smooth_quartz_slab[type=bottom]");
            } else {
                put(x, Y - 1, z, "sea_lantern");
                put(x, Y, z, "water");
                put(x, Y + 1, z, "air");
            }
        }
        // the upper bowl on a quartz shaft: water in it pours down in four streams into the basin
        put(cx, Y, cz, "dark_prismarine");
        put(cx, Y + 1, cz, "quartz_pillar");
        put(cx, Y + 2, cz, "quartz_pillar");
        put(cx, Y + 3, cz, "chiseled_quartz_block");
        put(cx, Y + 4, cz, "gold_block");
        put(cx, Y + 5, cz, "end_rod[facing=up]");
        for (int[] d : new int[][]{{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
            put(cx + d[0], Y + 3, cz + d[1], "water");
            put(cx + d[0], Y + 2, cz + d[1], "water[level=8]");
            put(cx + d[0], Y + 1, cz + d[1], "water[level=8]");
            put(cx + d[0] * 2, Y + 3, cz + d[1] * 2, "smooth_quartz_slab[type=bottom]");
        }
        for (int[] d : new int[][]{{1, 1}, {-1, 1}, {1, -1}, {-1, -1}}) put(cx + d[0], Y + 3, cz + d[1], "smooth_quartz_slab[type=top]");
    }

    /** Between the rotunda and the roulettes: a planter of flowering azaleas on a gold-rimmed bed. */
    private void northPlanter() {
        int cz = -19;
        for (int dx = -2; dx <= 2; dx++) for (int dz = -1; dz <= 1; dz++) {
            boolean rim = Math.abs(dx) == 2 || Math.abs(dz) == 1;
            put(dx, Y + 1, cz + dz, rim ? "polished_blackstone_bricks" : "moss_block");
            if (!rim) put(dx, Y + 2, cz + dz, dx == 0 ? "flowering_azalea" : "azalea");
        }
        for (int dx : new int[]{-2, 2}) put(dx, Y + 2, cz, "lantern[hanging=false]");
    }

    /** A crystal chandelier hanging from the hall's ceiling: a chain, a gold hub, glass arms with lanterns. */
    private void chandelier(int x, int z) {
        for (int y = Y + 9; y < Y + CEIL + 1; y++) put(x, y, z, "iron_chain");
        put(x, Y + 8, z, "gold_block");
        put(x, Y + 7, z, "end_rod[facing=down]");
        put(x, Y + 6, z, "white_stained_glass");
        for (int[] o : new int[][]{{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
            put(x + o[0], Y + 8, z + o[1], "glass");
            put(x + o[0] * 2, Y + 8, z + o[1] * 2, "gold_block");
            put(x + o[0] * 2, Y + 7, z + o[1] * 2, "lantern[hanging=true]");
        }
        for (int[] o : new int[][]{{1, 1}, {-1, 1}, {1, -1}, {-1, -1}}) put(x + o[0], Y + 7, z + o[1], "end_rod[facing=down]");
    }

    /**
     * Light everywhere: invisible light blocks in a grid through the halls and the rotunda (no dark corners), and
     * lamps on the pilasters of the north and south walls (not over the back bar, the cashier or the doors).
     */
    private void lights() {
        for (int x = -H + 2; x <= H - 2; x += 4) for (int z = -H + 2; z <= H - 2; z += 4) {
            if (air(x, Y + 4, z)) put(x, Y + 4, z, "light[level=15]");
            double r = Math.hypot(x, z);
            if (r <= ROTUNDA - 1) {
                if (air(x, Y + 13, z)) put(x, Y + 13, z, "light[level=15]");
                if (r <= ROTUNDA - 5 && air(x, Y + 21, z)) put(x, Y + 21, z, "light[level=15]");
            } else if (!soffit(x, z) && air(x, Y + 8, z)) put(x, Y + 8, z, "light[level=15]");
        }
        int[] c = l.cashier();
        for (int x = -H + 1; x < H; x++) {
            if (Math.floorMod(x, 6) == 0 && Math.abs(x) > l.barX() + 1 && Math.abs(x) < H - 5) put(x, Y + 5, -H + 1, "end_rod[facing=south]");
            if (Math.floorMod(x, 6) == 0 && (x < c[0] - 1 || x > c[1] + 1) && (x < -2 || x > 3) && Math.abs(x) < H - 5) put(x, Y + 5, H - 1, "end_rod[facing=north]");
        }
    }
}
