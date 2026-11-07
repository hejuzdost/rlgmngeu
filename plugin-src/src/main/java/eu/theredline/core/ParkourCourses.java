package eu.theredline.core;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

/**
 * The two parkour courses, laid out by hand from parts rather than rolled from jumps: winding beams, spiral stairs
 * round a tower, ladders to climb, hops from ladder to ladder, long jumps with a marked run-up, posts, jumps round a
 * wall, a cave. Knows nothing of the server: it is a plan of blocks, so {@link #problems()} can check every jump.
 */
final class ParkourCourses {
    static final int Y = 100, CHASM = Y - 16;

    /** A pad the game knows about: start, checkpoint or finish. */
    record Step(int x, int y, int z, int size, String block, boolean checkpoint) {
        int cx() { return x + size / 2; }
        int cz() { return z + size / 2; }
        boolean on(int bx, int by, int bz) { return bx >= x && bx < x + size && bz >= z && bz < z + size && by == y + 1; }
    }

    /** Where a player stands next: for the check, in the order of the course. {@code free}: not reached by a plain jump. */
    record Pad(int x1, int z1, int x2, int z2, int y, boolean free, boolean checkpoint) {}

    final List<Step> steps = new ArrayList<>();
    final Map<Long, String> blocks = new LinkedHashMap<>();
    final List<int[]> path = new ArrayList<>();
    final List<Pad> pads = new ArrayList<>();
    final boolean hard;

    private final Random r;
    // the cursor: the middle of the last row walked on, and the heading
    private int x, y, z, dx = 0, dz = -1;
    private int left, right;
    private final String[] rock;

    static long key(int x, int y, int z) {
        return ((long) (x + 4096) << 24) | ((long) y << 14) | (z + 4096);
    }

    static int kx(long k) { return (int) (k >> 24) - 4096; }
    static int ky(long k) { return (int) ((k >> 14) & 0x3FF); }
    static int kz(long k) { return (int) (k & 0x3FFF) - 4096; }

    private ParkourCourses(boolean hard, int x0, int z0) {
        this.hard = hard;
        r = new Random(hard ? 2002 : 1001);
        x = x0;
        z = z0;
        y = Y;
        rock = hard ? new String[]{"blackstone", "basalt", "deepslate", "blackstone", "tuff"} : new String[]{"stone", "andesite", "mossy_cobblestone", "stone", "dirt"};
        if (hard) hardCourse();
        else easyCourse();
    }

    static ParkourCourses easy(int x, int z) {
        return new ParkourCourses(false, x, z);
    }

    static ParkourCourses hard(int x, int z) {
        return new ParkourCourses(true, x, z);
    }

    // ---------------------------------------------------------------- the courses

    private static final String[] WOOD = {"spruce_planks", "spruce_planks", "stripped_spruce_log", "oak_planks"},
            MOSS = {"mossy_cobblestone", "moss_block", "mossy_stone_bricks", "mossy_cobblestone"},
            BRICK = {"stone_bricks", "cracked_stone_bricks", "mossy_stone_bricks", "andesite"},
            BIRCH = {"birch_planks", "stripped_birch_log", "birch_planks"},
            ROPE = {"spruce_planks", "dark_oak_planks"},
            BLACK = {"polished_blackstone_bricks", "cracked_polished_blackstone_bricks", "polished_blackstone"},
            NETHER = {"nether_bricks", "red_nether_bricks", "cracked_nether_bricks"},
            DEEP = {"deepslate_tiles", "cracked_deepslate_tiles", "polished_deepslate"},
            COPPER = {"cut_copper", "exposed_cut_copper", "weathered_cut_copper"};

    /**
     * Wide pads, short gaps, room for a mistake. Valley of the river: warm-up, a winding path, the ladders on the
     * cliff, the spiral round the old tower, the first long jumps, and up to the top.
     */
    private void easyCourse() {
        start();
        // warm-up, straight on and a little up
        pad(1, 0, 3, 3, WOOD);
        pad(1, 1, 3, 2, MOSS);
        pad(2, 0, 3, 3, WOOD);
        pad(1, 1, 3, 2, MOSS);
        // a winding path on posts
        pad(1, 0, 3, 2, BRICK);
        beam(18, 3, 2, ROPE);
        pad(0, 0, 3, 2, BRICK);
        checkpoint(2, 1);

        // right along the cliff, a ladder up, hops from ladder to ladder
        turn(true);
        pad(1, 0, 3, 3, MOSS);
        pad(2, 1, 3, 2, BIRCH);
        climb(1, 6, BRICK);
        pad(1, 0, 3, 2, BIRCH);
        pad(2, 0, 3, 3, MOSS);
        hops(3, 1, 2, -1, 1, BRICK);
        pad(1, 0, 3, 3, BIRCH);
        checkpoint(2, 0);

        // the spiral round the tower
        turn(true);
        pad(1, 0, 3, 2, BRICK);
        spiral(6, 15, 25, 2, 1, true, true, BRICK);
        pad(1, 1, 3, 2, BIRCH);
        checkpoint(2, 0);

        // the long jumps: red and white to run on
        turn(true);
        runway(4);
        pad(3, 0, 3, 3, MOSS);
        pad(1, 1, 3, 2, WOOD);
        // an easy curve in the air: pads coming round to the left
        spiral(7, 5, 18, 2, 0, false, false, WOOD);
        pad(1, 1, 3, 2, BRICK);
        runway(4);
        pad(3, -1, 3, 3, MOSS);
        checkpoint(2, 1);

        // the last climb: another ladder, a path to the top, the summit
        turn(false);
        pad(1, 0, 3, 2, BRICK);
        climb(1, 7, BRICK);
        beam(14, 2, 2, ROPE);
        pad(1, 1, 3, 2, MOSS);
        pad(1, 1, 3, 2, MOSS);
        finish(2, 1);
    }

    /**
     * Single blocks, the longest jumps there are, ladder hops with a real gap. The volcanic ridge: posts and a thin
     * beam, the ladder wall, the spiral, a cave, jumps round walls, and the long one at the end.
     */
    private void hardCourse() {
        start();
        // straight into it: a run and a four
        runway(4);
        pad(4, 0, 2, 2, BLACK);
        pad(3, 1, 1, 1, NETHER);
        pad(3, 0, 1, 1, NETHER);
        pad(2, 1, 2, 1, BLACK);
        posts(5, 2, "nether_brick_fence");
        pad(2, 0, 2, 1, BLACK);
        // a beam one block wide that winds both ways
        beam(22, 4, 1, DEEP);
        pad(2, 1, 1, 1, NETHER);
        pad(3, 0, 1, 1, NETHER);
        checkpoint(3, 0);

        // round the wall, up the ladder, and across the hanging ladders
        turn(false);
        pad(2, 0, 1, 1, BLACK);
        neo(1, DEEP);
        pad(2, 1, 1, 1, NETHER);
        climb(2, 8, BLACK);
        pad(3, 0, 1, 1, NETHER);
        hops(4, 2, 3, 1, 2, DEEP);
        pad(3, 0, 1, 1, NETHER);
        pad(3, 1, 1, 1, NETHER);
        checkpoint(3, 0);

        // the spiral, one block at a time
        turn(false);
        pad(2, 0, 1, 1, BLACK);
        spiral(6, 20, 32, 1, 1, false, true, COPPER);
        pad(3, 0, 1, 1, BLACK);
        checkpoint(3, 1);

        // the cave: jumps in the dark, round a wall, along posts, the way out
        turn(true);
        pad(1, 0, 2, 2, BLACK);
        cave(38, 7, 13);
        pad(2, 0, 1, 1, NETHER);
        pad(3, 1, 1, 1, NETHER);
        pad(3, 0, 1, 1, NETHER);
        neo(-1, DEEP);
        pad(3, 1, 1, 1, NETHER);
        pad(2, 0, 2, 1, BLACK);
        posts(3, 2, "nether_brick_fence");
        pad(2, 1, 1, 1, NETHER);
        pad(3, 0, 1, 1, NETHER);
        pad(2, 0, 2, 2, BLACK);
        checkpoint(3, 0);

        // the top: a curve of single blocks, one more ladder, the long jump, the summit
        turn(true);
        pad(2, 0, 1, 1, BLACK);
        spiral(8, 6, 15, 1, 0, true, false, COPPER);
        pad(3, 1, 1, 1, NETHER);
        climb(2, 6, BLACK);
        runway(3);
        pad(4, 0, 1, 2, BLACK);
        pad(3, 1, 1, 1, NETHER);
        pad(3, 1, 1, 1, NETHER);
        finish(3, 1);
    }

    // ---------------------------------------------------------------- the parts

    private int wx(int a, int s) { return x + dx * a - dz * s; }
    private int wz(int a, int s) { return z + dz * a + dx * s; }

    private void set(int bx, int by, int bz, String b) {
        blocks.put(key(bx, by, bz), b);
    }

    private boolean has(int bx, int by, int bz) {
        return blocks.containsKey(key(bx, by, bz));
    }

    private String any(String... a) {
        return a[r.nextInt(a.length)];
    }

    private void point() {
        path.add(new int[]{x, z});
    }

    /** Rock hanging under a pad, thin at the edges: not a flat tile in the air. */
    private void under(int bx, int bz, int by, int depth) {
        for (int k = 1; k <= depth; k++) if (!has(bx, by - k, bz)) set(bx, by - k, bz, any(rock));
    }

    /** A column from under the course down into the valley. */
    private void pillar(int bx, int bz, int top, String m) {
        for (int k = top; k > CHASM - 6; k--) if (!has(bx, k, bz)) set(bx, k, bz, m);
    }

    private void addPad(int a1, int s1, int a2, int s2, boolean free, boolean cp) {
        int x1 = Math.min(wx(a1, s1), wx(a2, s2)), x2 = Math.max(wx(a1, s1), wx(a2, s2)), z1 = Math.min(wz(a1, s1), wz(a2, s2)), z2 = Math.max(wz(a1, s1), wz(a2, s2));
        pads.add(new Pad(x1, z1, x2, z2, y, free, cp));
    }

    /** {@code gap} free blocks ahead, {@code dy} up, a pad {@code w} across and {@code len} along; on from its far end. */
    private void pad(int gap, int dy, int w, int len, String... m) {
        y += dy;
        int lo = -(w - 1) / 2, hi = w / 2;
        addPad(gap + 1, lo, gap + len, hi, false, false);
        for (int a = gap + 1; a <= gap + len; a++) for (int s = lo; s <= hi; s++) {
            int bx = wx(a, s), bz = wz(a, s);
            set(bx, y, bz, any(m));
            boolean inner = w >= 3 && s > lo && s < hi;
            under(bx, bz, y, inner ? 3 : w >= 2 ? 1 + r.nextInt(2) : 2);
        }
        int nx = wx(gap + len, 0), nz = wz(gap + len, 0);
        x = nx;
        z = nz;
        left = -lo;
        right = hi;
        point();
    }

    /** Turns on the spot on the pad just made, ready to go on from its edge. */
    private void turn(boolean toRight) {
        int along = toRight ? right : left;
        int ndx = toRight ? -dz : dz, ndz = toRight ? dx : -dx;
        dx = ndx;
        dz = ndz;
        x += dx * along;
        z += dz * along;
        left = right = 0;
    }

    /** Red and white blocks to run on: a long jump comes after them. */
    private void runway(int len) {
        addPad(2, -1, 1 + len, 1, false, false);
        for (int a = 2; a <= 1 + len; a++) for (int s = -1; s <= 1; s++) {
            set(wx(a, s), y, wz(a, s), a % 2 == 0 ? "red_concrete" : "white_concrete");
            under(wx(a, s), wz(a, s), y, s == 0 ? 2 : 1);
        }
        int nx = wx(1 + len, 0), nz = wz(1 + len, 0);
        x = nx;
        z = nz;
        left = right = 1;
        point();
    }

    /** A narrow way that swings out to one side and the other and comes back to the line, carried on posts. */
    private void beam(int len, int swing, int w, String... m) {
        int lo = -(w - 1) / 2, hi = w / 2, prev = 0;
        addPad(1, lo, 1, hi, false, false);
        for (int a = 1; a <= len; a++) {
            int s = (int) Math.round(swing * Math.sin(2 * Math.PI * a / len));
            for (int c = Math.min(prev, s); c <= Math.max(prev, s); c++) for (int t = lo; t <= hi; t++) set(wx(a, c + t), y, wz(a, c + t), any(m));
            if (a % 6 == 0) pillar(wx(a, s), wz(a, s), y - 1, hard ? "polished_blackstone_wall" : "spruce_fence");
            path.add(new int[]{wx(a, s), wz(a, s)});
            prev = s;
        }
        int nx = wx(len, 0), nz = wz(len, 0);
        x = nx;
        z = nz;
        left = -lo;
        right = hi;
        pads.add(new Pad(x, z, x, z, y, true, false));
    }

    /** A wall with a ladder on it: jump across, climb, walk out on top. */
    private void climb(int gap, int h, String... m) {
        int ladderAt = gap + 1, wall = gap + 2;
        String face = facing(-dx, -dz);
        for (int k = y - 3; k <= y + h; k++) set(wx(ladderAt, 0), k, wz(ladderAt, 0), "ladder[facing=" + face + "]");
        for (int s = -1; s <= 1; s++) {
            for (int k = y - 4; k <= y + h; k++) set(wx(wall, s), k, wz(wall, s), any(m));
            pillar(wx(wall, s), wz(wall, s), y - 5, any(rock));
        }
        y += h;
        addPad(wall, -1, wall + 1, 1, true, false);
        for (int s = -1; s <= 1; s++) {
            set(wx(wall + 1, s), y, wz(wall + 1, s), any(m));
            under(wx(wall + 1, s), wz(wall + 1, s), y, 2);
        }
        int nx = wx(wall + 1, 0), nz = wz(wall + 1, 0);
        x = nx;
        z = nz;
        left = right = 1;
        point();
    }

    /**
     * Ladders on separate pillars side by side: climb the first, jump sideways to the next ladder, each higher than the
     * last, and from the top of the last one out onto its pillar.
     */
    private void hops(int n, int gap, int rise, int side, int ahead, String... m) {
        int ladderAt = ahead + 1, wall = ahead + 2;
        String face = facing(-dx, -dz);
        for (int c = 0; c < n; c++) {
            int s = side * c * (gap + 1), base = y + c * rise, top = base + 4;
            for (int k = base - 2; k <= top; k++) set(wx(ladderAt, s), k, wz(ladderAt, s), "ladder[facing=" + face + "]");
            for (int k = top; k > CHASM - 6; k--) set(wx(wall, s), k, wz(wall, s), k % 5 == 0 ? any(rock) : any(m));
            path.add(new int[]{wx(wall, s), wz(wall, s)});
            if (c < n - 1) set(wx(wall, s), top + 1, wz(wall, s), hard ? "soul_lantern" : "lantern");
        }
        int last = side * (n - 1) * (gap + 1);
        y = y + (n - 1) * rise + 4;
        int nx = wx(wall, last), nz = wz(wall, last);
        x = nx;
        z = nz;
        // a ledge on the last pillar to stand on
        addPad(0, -1, 1, 1, true, false);
        for (int a = 0; a <= 1; a++) for (int t = -1; t <= 1; t++) {
            set(wx(a, t), y, wz(a, t), any(m));
            under(wx(a, t), wz(a, t), y, 1);
        }
        int fx = wx(1, 0), fz = wz(1, 0);
        x = fx;
        z = fz;
        left = right = 1;
        point();
    }

    /** Posts in a row, a block each, standing on nothing else. */
    private void posts(int n, int gap, String fence) {
        for (int i = 0; i < n; i++) {
            int a = gap + 1;
            addPad(a, 0, a, 0, false, false);
            int nx = wx(a, 0), nz = wz(a, 0);
            x = nx;
            z = nz;
            for (int k = y; k > CHASM - 6; k--) set(x, k, z, fence);
            point();
        }
        left = right = 0;
    }

    /** A wall across the way, three blocks out to one side only: the jump goes round its end. */
    private void neo(int side, String... m) {
        for (int k = y; k <= y + 4; k++) for (int t = 0; t <= 3; t++) set(wx(1, -side * t), k, wz(1, -side * t), any(m));
        for (int t = 0; t <= 3; t++) pillar(wx(1, -side * t), wz(1, -side * t), y - 1, any(rock));
        addPad(2, 0, 2, 0, true, false);
        set(wx(2, 0), y, wz(2, 0), any(BLACK));
        under(wx(2, 0), wz(2, 0), y, 2);
        int nx = wx(2, 0), nz = wz(2, 0);
        x = nx;
        z = nz;
        left = right = 0;
        point();
    }

    /**
     * Pads round a circle whose middle is to one side. With {@code tower} a stone tower stands in the middle.
     * {@code rise} is the height gained per pad. On from the last pad in the direction the curve left off.
     */
    private void spiral(int radius, int n, double degrees, int w, int rise, boolean toRight, boolean tower, String... m) {
        int sign = toRight ? 1 : -1;
        double cx = wx(0, sign * radius), cz = wz(0, sign * radius);
        double a0 = Math.atan2(z - cz, x - cx), step = Math.toRadians(degrees) * sign;
        int y0 = y;
        int lo = -(w - 1) / 2, hi = w / 2;
        double a = a0;
        for (int k = 1; k <= n; k++) {
            a = a0 + step * k;
            int px = (int) Math.round(cx + radius * Math.cos(a)), pz = (int) Math.round(cz + radius * Math.sin(a));
            y += rise;
            pads.add(new Pad(px + lo, pz + lo, px + hi, pz + hi, y, false, false));
            for (int s = lo; s <= hi; s++) for (int t = lo; t <= hi; t++) {
                set(px + s, y, pz + t, any(m));
                under(px + s, pz + t, y, 1);
            }
            x = px;
            z = pz;
            path.add(new int[]{px, pz});
        }
        if (tower) {
            int rx = (int) Math.round(cx), rz = (int) Math.round(cz), top = y + 5;
            int rad = 2;
            for (int bx = rx - rad; bx <= rx + rad; bx++) for (int bz = rz - rad; bz <= rz + rad; bz++) {
                if (Math.hypot(bx - rx, bz - rz) > rad + 0.3) continue;
                for (int k = top; k > CHASM - 6; k--) if (!has(bx, k, bz)) set(bx, k, bz, hard ? any("deepslate_bricks", "cracked_deepslate_bricks", "basalt") : any("stone_bricks", "mossy_stone_bricks", "cracked_stone_bricks"));
            }
            set(rx, top + 1, rz, hard ? "soul_lantern" : "lantern");
            for (int k = y0 + 4; k <= top - 2; k += 6) set(rx + rad, k, rz, hard ? "shroomlight" : "glowstone");
        }
        // leave along the tangent, to the nearest of the four directions
        double tx = -Math.sin(a) * sign, tz = Math.cos(a) * sign;
        if (Math.abs(tx) >= Math.abs(tz)) {
            dx = tx > 0 ? 1 : -1;
            dz = 0;
        } else {
            dx = 0;
            dz = tz > 0 ? 1 : -1;
        }
        left = -lo;
        right = hi;
    }

    /** A hollow of rock around the next part of the way: an uneven arch with lights in its roof, open at both ends and below. */
    private void cave(int len, int half, int height) {
        String[] wall = {"blackstone", "basalt", "deepslate", "tuff", "blackstone", "gilded_blackstone"};
        for (int a = 0; a <= len; a++) {
            // the hollow breathes along its length, and the ends are ragged
            double swell = 1 + Math.sin(a * 0.31) * 0.12 + Math.sin(a * 0.11 + 2) * 0.1;
            int skin = a < 3 || a > len - 3 ? 1 : 3;
            for (int s = -half - 4; s <= half + 4; s++) {
                double e = Math.abs(s) / (half * swell);
                // inner edge of the rock: an arch over the way
                double roof = e >= 1 ? -99 : height * Math.sqrt(1 - e * e);
                int thick = skin + r.nextInt(2);
                int low = e >= 1 ? -6 - r.nextInt(5) : (int) Math.ceil(roof);
                int high = e >= 1 ? (int) (height * Math.max(0, 1.25 - (e - 1) * 5)) : (int) roof + thick;
                if (e >= 1 && high <= 0) continue;
                for (int k = low; k <= high; k++) set(wx(a, s), y + k, wz(a, s), any(wall));
                if (e < 1 && e > 0.1 && r.nextInt(9) == 0) set(wx(a, s), y + (int) Math.ceil(roof), wz(a, s), "shroomlight");
                if (e < 0.75 && r.nextInt(8) == 0) for (int d = 1; d <= 1 + r.nextInt(3); d++) set(wx(a, s), y + (int) Math.ceil(roof) - d, wz(a, s), "basalt");
            }
        }
    }

    private void start() {
        Step s = new Step(x - 2, y, z - 2, 5, "polished_andesite", false);
        for (int bx = s.x; bx < s.x + 5; bx++) for (int bz = s.z; bz < s.z + 5; bz++) {
            set(bx, y, bz, bx == x && bz == z ? "chiseled_stone_bricks" : "polished_andesite");
            under(bx, bz, y, 3);
        }
        for (int[] o : new int[][]{{0, 0}, {4, 0}, {0, 4}, {4, 4}}) {
            set(s.x + o[0], y + 1, s.z + o[1], hard ? "nether_brick_fence" : "spruce_fence");
            set(s.x + o[0], y + 2, s.z + o[1], hard ? "soul_lantern" : "lantern");
        }
        steps.add(s);
        pads.add(new Pad(s.x, s.z, s.x + 4, s.z + 4, y, false, true));
        z = s.z;
        left = right = 2;
        point();
    }

    private void checkpoint(int gap, int dy) {
        y += dy;
        special(gap, 4, "gold_block", true);
        Step s = steps.get(steps.size() - 1);
        set(s.x, y + 1, s.z, "lantern");
        set(s.x + 3, y + 1, s.z + 3, "lantern");
    }

    private void finish(int gap, int dy) {
        y += dy;
        special(gap, 7, "emerald_block", false);
        Step s = steps.get(steps.size() - 1);
        for (int[] o : new int[][]{{0, 0}, {6, 0}, {0, 6}, {6, 6}}) {
            for (int k = 1; k <= 4; k++) set(s.x + o[0], y + k, s.z + o[1], "gold_block");
            set(s.x + o[0], y + 5, s.z + o[1], "lantern");
        }
    }

    private void special(int gap, int size, String block, boolean cp) {
        int lo = -(size - 1) / 2, hi = size / 2;
        int x1 = Math.min(wx(gap + 1, lo), wx(gap + size, hi)), z1 = Math.min(wz(gap + 1, lo), wz(gap + size, hi));
        for (int bx = x1; bx < x1 + size; bx++) for (int bz = z1; bz < z1 + size; bz++) {
            set(bx, y, bz, block);
            under(bx, bz, y, 2 + r.nextInt(2));
        }
        steps.add(new Step(x1, y, z1, size, block, cp));
        addPad(gap + 1, lo, gap + size, hi, false, cp);
        int nx = wx(gap + size, 0), nz = wz(gap + size, 0);
        x = nx;
        z = nz;
        left = -lo;
        right = hi;
        point();
    }

    private static String facing(int fx, int fz) {
        return fx > 0 ? "east" : fx < 0 ? "west" : fz > 0 ? "south" : "north";
    }

    // ---------------------------------------------------------------- the check

    /** Everything wrong with the course: a jump nobody can make, a head against a block, a fall that wouldn't respawn. */
    List<String> problems() {
        List<String> out = new ArrayList<>();
        // what a sprint jump reaches, edge to edge, at each step in height
        double up1 = hard ? 3.3 : 2.4, level = hard ? 4.1 : 3.2, down = hard ? 4.6 : 3.8;
        int cpY = Y;
        Pad prev = null;
        for (Pad p : pads) {
            if (prev != null && !p.free) {
                int gx = Math.max(0, Math.max(p.x1 - prev.x2, prev.x1 - p.x2) - 1), gz = Math.max(0, Math.max(p.z1 - prev.z2, prev.z1 - p.z2) - 1);
                double gap = Math.hypot(gx, gz);
                int dy = p.y - prev.y;
                // nothing standing in the way of the jump
                double ax = (prev.x1 + prev.x2) / 2.0, az = (prev.z1 + prev.z2) / 2.0, bx0 = (p.x1 + p.x2) / 2.0, bz0 = (p.z1 + p.z2) / 2.0;
                for (double t = 0.1; t < 0.95; t += 0.05) {
                    int bx = (int) Math.round(ax + (bx0 - ax) * t), bz = (int) Math.round(az + (bz0 - az) * t);
                    for (int k = 1; k <= 3; k++) {
                        String b = blocks.get(key(bx, Math.max(prev.y, p.y) + k, bz));
                        if (b != null && !b.startsWith("ladder") && !b.contains("lantern") && !b.contains("gold_block") && !b.contains("spruce_fence") && !b.contains("brick_fence")) {
                            out.add("in the way: " + b + " at " + bx + "," + (Math.max(prev.y, p.y) + k) + "," + bz);
                            t = 2;
                            break;
                        }
                    }
                }
                double max = dy >= 2 ? -1 : dy == 1 ? up1 : dy == 0 ? level : down;
                if (gap > max) out.add("jump too far: gap " + String.format("%.1f", gap) + " dy " + dy + " to " + p.x1 + "," + p.y + "," + p.z1);
            }
            if (p.y < cpY - 3) out.add("below the checkpoint's reach: " + p.x1 + "," + p.y + "," + p.z1 + " checkpoint y " + cpY);
            if (p.checkpoint) cpY = p.y;
            for (int bx = p.x1; bx <= p.x2; bx++) for (int bz = p.z1; bz <= p.z2; bz++) for (int k = 1; k <= 2; k++) {
                String b = blocks.get(key(bx, p.y + k, bz));
                if (b != null && !b.startsWith("ladder") && !b.contains("lantern") && !b.contains("fence") && !b.contains("gold_block"))
                    out.add("head against " + b + " over " + bx + "," + p.y + "," + bz);
            }
            prev = p;
        }
        return out;
    }
}
