package eu.theredline.core;

import java.util.ArrayList;
import java.util.List;

/**
 * A parkour course: the jumps in order (pads), the start, checkpoints and finish (steps), and every block of the map
 * around them (the canvas). The jumps are laid out by hand in {@link PkEasy} and {@link PkHard} with a cursor that
 * walks from pad to pad; this class holds the cursor and the parts the courses are made of. Knows nothing of the
 * server, so the same plan is built into the world, checked jump by jump and rendered to previews.
 */
final class ParkourCourses {
    static final int Y = 100;

    /** A pad the game knows about: start, checkpoint or finish. */
    record Step(int x, int y, int z, int size, String block, boolean checkpoint) {
        int cx() { return x + size / 2; }
        int cz() { return z + size / 2; }
        boolean on(int bx, int by, int bz) { return bx >= x && bx < x + size && bz >= z && bz < z + size && by == y + 1; }
    }

    /**
     * Where a player lands next, in the order of the course. {@code kind}: "jump" (a plain jump from the pad before),
     * "neo" (round a wall), "ladder" (into a ladder), "free" (reached by climbing or walking, not by a jump), "momentum"
     * (needs the speed carried in from the jumps before).
     */
    record Pad(int x1, int z1, int x2, int z2, int y, boolean free, boolean checkpoint, String kind) {
        double midX() { return (x1 + x2 + 1) / 2.0; }
        double midZ() { return (z1 + z2 + 1) / 2.0; }
    }

    final List<Step> steps = new ArrayList<>();
    final List<Pad> pads = new ArrayList<>();
    final boolean hard;
    final PkCanvas c;
    /** Where the course is: for the chunk tickets and the bounds. */
    final int originX, originZ;

    // the cursor: the heading, and the pad last landed on
    int hx = 0, hz = -1;
    Pad last;

    private ParkourCourses(boolean hard, int x0, int z0) {
        this.hard = hard;
        originX = x0;
        originZ = z0;
        c = hard ? new PkCanvas(x0 - 150, 30, z0 - 260, x0 + 150, 215, z0 + 60, 2026_2)
                : new PkCanvas(x0 - 150, 50, z0 - 230, x0 + 150, 175, z0 + 70, 2026_1);
        if (hard) PkHard.build(this, x0, z0);
        else PkEasy.build(this, x0, z0);
    }

    /** An empty little course to try single jumps on (for the checks). */
    private ParkourCourses() {
        hard = true;
        originX = originZ = 0;
        c = new PkCanvas(-10, 80, -10, 40, 130, 40, 1);
    }

    static ParkourCourses blank() {
        return new ParkourCourses();
    }

    static ParkourCourses easy(int x, int z) {
        return new ParkourCourses(false, x, z);
    }

    static ParkourCourses hard(int x, int z) {
        return new ParkourCourses(true, x, z);
    }

    // ---------------------------------------------------------------- the cursor

    int along(int x, int z) { return x * hx + z * hz; }
    int lat(int x, int z) { return -x * hz + z * hx; }
    int wx(int a, int s) { return a * hx - s * hz; }
    int wz(int a, int s) { return a * hz + s * hx; }

    int far() { return Math.max(along(last.x1, last.z1), along(last.x2, last.z2)); }
    int near() { return Math.min(along(last.x1, last.z1), along(last.x2, last.z2)); }

    /** The middle of the last pad across the heading (rounded towards the left). */
    int mid() {
        int a = lat(last.x1, last.z1), b = lat(last.x2, last.z2);
        return Math.floorDiv(a + b, 2);
    }

    void turnRight() {
        int ndx = -hz, ndz = hx;
        hx = ndx;
        hz = ndz;
    }

    void turnLeft() {
        int ndx = hz, ndz = -hx;
        hx = ndx;
        hz = ndz;
    }

    /** A rectangle given along the heading: rows {@code a1..a2}, columns {@code s1..s2}. */
    Pad rect(int a1, int s1, int a2, int s2, int y, String kind, boolean cp) {
        int xa = wx(a1, s1), xb = wx(a2, s2), za = wz(a1, s1), zb = wz(a2, s2);
        return new Pad(Math.min(xa, xb), Math.min(za, zb), Math.max(xa, xb), Math.max(za, zb), y, kind.equals("free"), cp, kind);
    }

    Pad add(Pad p) {
        pads.add(p);
        last = p;
        return p;
    }

    /**
     * The next pad: {@code gap} free blocks after the far edge of the last one, {@code dy} up, its middle {@code side}
     * blocks to the right, {@code w} across and {@code len} along. Only marks it; the caller paints it.
     */
    Pad hop(int gap, int dy, int side, int w, int len, String kind) {
        int a1 = far() + gap + 1, s1 = mid() + side - (w - 1) / 2;
        return add(rect(a1, s1, a1 + len - 1, s1 + w - 1, last.y + dy, kind, false));
    }

    Pad hop(int gap, int dy, int side, int w, int len) {
        return hop(gap, dy, side, w, len, "jump");
    }

    /** A pad at absolute coordinates. */
    Pad at(int x1, int z1, int x2, int z2, int y, String kind) {
        return add(new Pad(Math.min(x1, x2), Math.min(z1, z2), Math.max(x1, x2), Math.max(z1, z2), y, kind.equals("free"), false, kind));
    }

    /** Paints the top of a pad, picking from {@code m} by place. */
    void paint(Pad p, String... m) {
        for (int x = p.x1(); x <= p.x2(); x++) for (int z = p.z1(); z <= p.z2(); z++) c.set(x, p.y(), z, PkCanvas.pick(x, p.y(), z, 41, m));
    }

    // ---------------------------------------------------------------- under the pads

    /** Rock hanging under a pad, the footprint of the pad, thinning out downwards. */
    void hang(Pad p, int depth, String... m) {
        for (int x = p.x1(); x <= p.x2(); x++) for (int z = p.z1(); z <= p.z2(); z++) {
            boolean edge = (x == p.x1() || x == p.x2()) && (p.x2() > p.x1()) || (z == p.z1() || z == p.z2()) && (p.z2() > p.z1());
            int d = edge ? Math.max(1, depth / 2 + (int) (PkCanvas.hash(x, z, 5) * depth / 2)) : depth;
            for (int k = 1; k <= d; k++) c.soft(x, p.y() - k, z, PkCanvas.pick(x, p.y() - k, z, 9, m));
        }
    }

    /** A column under a pad all the way down to {@code toY}, flaring out at the foot like a sea stack. */
    void stack(Pad p, int toY, String[] m, String[] foot) {
        double cx = p.midX(), cz = p.midZ();
        double r0 = Math.max(p.x2() - p.x1() + 1, p.z2() - p.z1() + 1) / 2.0 + 0.2;
        long seed = p.x1() * 31L + p.z1();
        for (int y = p.y() - 1; y >= toY; y--) {
            double t = (double) (p.y() - y) / Math.max(1, p.y() - toY);
            double rad = r0 + t * t * 2.6 + (PkCanvas.noise(y * 0.3, seed, seed) - 0.5) * 0.9;
            int R = (int) Math.ceil(rad) + 1;
            for (int x = (int) Math.floor(cx) - R; x <= cx + R; x++) for (int z = (int) Math.floor(cz) - R; z <= cz + R; z++) {
                double dx = x + 0.5 - cx, dz = z + 0.5 - cz;
                // the pad's own rectangle stays straight under the top, the rest bulges out lower down
                boolean inPad = x >= p.x1() && x <= p.x2() && z >= p.z1() && z <= p.z2();
                // straight under the pad for eight blocks (a fall that far is a fall), then it flares out
                if (!inPad && (Math.hypot(dx, dz) > rad - 1.2 || p.y() - y < 8)) continue;
                c.soft(x, y, z, PkCanvas.pick(x, y, z, seed, t > 0.75 && foot != null ? foot : m));
            }
        }
    }

    /**
     * A floating rock under a pad: the pad is its whole top, and under it soil, then rock narrowing to a ragged
     * point. Never wider than the pad, so it adds nothing to land on.
     */
    void taper(Pad p, int depth, String soil, String... rock) {
        double cx = p.midX(), cz = p.midZ();
        double hw = (p.x2() - p.x1() + 1) / 2.0, hd = (p.z2() - p.z1() + 1) / 2.0;
        long seed = p.x1() * 131L + p.z1() * 7L + p.y();
        for (int x = p.x1(); x <= p.x2(); x++) for (int z = p.z1(); z <= p.z2(); z++) {
            double ex = Math.abs(x + 0.5 - cx) / hw, ez = Math.abs(z + 0.5 - cz) / hd;
            double e = Math.sqrt(ex * ex + ez * ez) / 1.25;
            int d = 1 + (int) Math.round(depth * Math.pow(Math.max(0, 1 - e * e), 1.3) * (0.7 + 0.6 * PkCanvas.hash(x, z, seed)));
            for (int k = 1; k <= d; k++) c.soft(x, p.y() - k, z, soil != null && k <= 2 && d > 3 ? soil : PkCanvas.pick(x, p.y() - k, z, seed, rock));
            if (d > 2 && PkCanvas.hash(z, x, seed) < 0.15) c.soft(x, p.y() - d - 1, z, "hanging_roots");
        }
    }

    // ---------------------------------------------------------------- parts

    /** The start: a pad of {@code size} with the cursor on it, heading as set. */
    Step start(int x, int y, int z, int size, String... m) {
        Step s = new Step(x - size / 2, y, z - size / 2, size, m[0], false);
        steps.add(s);
        Pad p = new Pad(s.x(), s.z(), s.x() + size - 1, s.z() + size - 1, y, false, true, "start");
        add(p);
        paint(p, m);
        return s;
    }

    /** A checkpoint: a square of gold in the next place along. */
    Step checkpoint(int gap, int dy, int side, int size) {
        return special(gap, dy, side, size, "gold_block", true);
    }

    Step finish(int gap, int dy, int side, int size) {
        return special(gap, dy, side, size, "emerald_block", false);
    }

    private Step special(int gap, int dy, int side, int size, String block, boolean cp) {
        Pad p = hop(gap, dy, side, size, size);
        pads.set(pads.size() - 1, last = new Pad(p.x1(), p.z1(), p.x2(), p.z2(), p.y(), false, cp, p.kind()));
        Step s = new Step(p.x1(), p.y(), p.z1(), size, block, cp);
        steps.add(s);
        for (int x = p.x1(); x <= p.x2(); x++) for (int z = p.z1(); z <= p.z2(); z++) c.set(x, p.y(), z, block);
        return s;
    }

    /**
     * A ladder on the near face of a wall: jump {@code gap} blocks into it, its foot {@code below} under the pad you
     * jump from, climb {@code height} above that pad and walk out on top of the wall, which is {@code deep} blocks
     * along. The top of the wall is the next pad.
     */
    Pad ladder(int gap, int side, int height, int below, int deep, String[] wall) {
        int a = far() + gap + 1, s = mid() + side;
        int yTop = last.y + height;
        String face = facing(-hx, -hz);
        Pad ld = rect(a, s, a, s, last.y + 1, "ladder", false);
        for (int y = last.y - below; y <= yTop; y++) c.set(wx(a, s), y, wz(a, s), "ladder[facing=" + face + "]");
        add(ld);
        for (int d = 1; d <= deep; d++) for (int t = -1; t <= 1; t++)
            for (int y = last.y - below - 3; y <= yTop; y++) c.set(wx(a + d, s + t), y, wz(a + d, s + t), PkCanvas.pick(wx(a + d, s + t), y, wz(a + d, s + t), 3, wall));
        return add(rect(a + 1, s - 1, a + deep, s + 1, yTop, "free", false));
    }

    /**
     * A neo: a wall right in front of the last pad, across the line and {@code len} blocks out to the other side
     * from {@code side}, open on {@code side}; the next pad (1x1) is straight on behind it, {@code gap} rows on.
     * The jump swings out round the wall's end and back in.
     */
    Pad neo(int side, int gap, int len, int height, String... wall) {
        int a = far() + 1, s = mid();
        for (int t = 0; t < len; t++) for (int y = last.y - 5; y <= last.y + height; y++)
            c.set(wx(a, s - side * t), y, wz(a, s - side * t), PkCanvas.pick(a, y, t, 13, wall));
        return add(rect(a + gap, s, a + gap, s, last.y, "neo", false));
    }

    static String facing(int fx, int fz) {
        return fx > 0 ? "east" : fx < 0 ? "west" : fz > 0 ? "south" : "north";
    }

    /** The facing of a block that looks back along the heading (a ladder you climb going forward, stairs going up). */
    String back() { return facing(-hx, -hz); }

    String ahead() { return facing(hx, hz); }

    /**
     * Pads round a circle whose middle is {@code radius} to one side of the last pad: {@code n} of them, {@code step}
     * degrees apart, {@code rise} up each. Ends heading along the tangent. Returns the middle of the circle.
     */
    int[] around(int radius, int n, double degrees, int rise, int w, boolean toRight, String kind, String... m) {
        int sign = toRight ? 1 : -1;
        double px = (last.x1() + last.x2()) / 2.0, pz = (last.z1() + last.z2()) / 2.0;
        double cx = px + (-hz) * sign * radius, cz = pz + hx * sign * radius;
        double a0 = Math.atan2(pz - cz, px - cx), step = Math.toRadians(degrees) * sign;
        int lo = -(w - 1) / 2, hi = w / 2;
        double a = a0;
        for (int k = 1; k <= n; k++) {
            a = a0 + step * k;
            int x = (int) Math.round(cx + radius * Math.cos(a)), z = (int) Math.round(cz + radius * Math.sin(a));
            Pad p = at(x + lo, z + lo, x + hi, z + hi, last.y + rise, kind);
            paint(p, m);
        }
        double tx = -Math.sin(a) * sign, tz = Math.cos(a) * sign;
        if (Math.abs(tx) >= Math.abs(tz)) {
            hx = tx > 0 ? 1 : -1;
            hz = 0;
        } else {
            hx = 0;
            hz = tz > 0 ? 1 : -1;
        }
        return new int[]{(int) Math.round(cx), (int) Math.round(cz)};
    }

    // ---------------------------------------------------------------- the quick check (the full one simulates every jump)

    /** Pads below the reach of the checkpoint before them (a fall there wouldn't bring you back) and heads against blocks. */
    List<String> problems() {
        List<String> out = new ArrayList<>();
        int cpY = steps.get(0).y();
        for (Pad p : pads) {
            if (p.y() < cpY - 3) out.add("below the checkpoint's reach: " + p);
            if (p.checkpoint()) cpY = p.y();
            if (p.kind().equals("ladder")) continue;
            for (int x = p.x1(); x <= p.x2(); x++) for (int z = p.z1(); z <= p.z2(); z++) {
                if (c.empty(x, p.y(), z)) out.add("nothing to stand on at " + x + "," + p.y() + "," + z);
                for (int k = 1; k <= 2; k++) {
                    String b = c.get(x, p.y() + k, z);
                    if (b != null && !PkCanvas.plant(b) && !b.startsWith("ladder") && !b.startsWith("water") && !b.contains("_fence") && !b.contains("_wall")
                            && !b.contains("lantern") && !b.contains("carpet") && !b.startsWith("snow"))
                        out.add("head against " + b + " over " + x + "," + p.y() + "," + z);
                }
            }
        }
        return out;
    }
}
