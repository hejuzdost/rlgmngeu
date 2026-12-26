package eu.theredline.core.bw;

/** Works out how hard a launch pad has to throw so that a player comes down where the pad points. */
final class BwPads {
    private BwPads() {}

    /**
     * The first tick's movement for a pad {x, y, z, to x, to y, to z}. The game slows a flying player by 9 % sideways and
     * 2 % up and down every tick and pulls them down by 0.08, so the flight is counted through once.
     */
    static double[] velocity(int[] pad) {
        double dx = pad[3] - pad[0], dz = pad[5] - pad[2], dist = Math.hypot(dx, dz), up = 1.05 + dist * 0.012;
        double y = pad[1], v = up;
        int t = 0;
        while (t < 200 && (v > 0 || y > pad[4])) {
            y += v;
            v = (v - 0.08) * 0.98;
            t++;
        }
        double k = (1 - 0.91) / (1 - Math.pow(0.91, t));
        return new double[]{dx * k, up, dz * k};
    }
}
