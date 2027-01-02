package eu.theredline.core.dis;

import java.util.Random;

/**
 * The lobby of Katastrofy: the Disaster Observatory, a station on a rocky island beside the map (south of it). A stand
 * is cut into the cliff towards the map, with nothing but air between the watchers and the disaster; behind it lie a
 * square with two big boards, a hall with four stands and the winners' podium, a lookout on its roof and the copper dome
 * with the telescope. {@link DisLobbyLand} builds the island with the stand and the square, {@link DisLobbyHall} the
 * hall and the dome. Plain Java (no server), so that it can be drawn and checked from every side.
 */
final class DisLobby {
    interface Put {
        void put(int x, int y, int z, String block);
    }

    /** The middle of the area, how far the lobby reaches from it, its lowest and highest block. */
    static final int CZ = 86, R = 32, Y0 = DisMaps.Y + 2, Y1 = DisMaps.Y + 66;
    /** The floor of the square (also the grass of the island), of the lowest row of the stand, of the lookout on the roof. */
    static final int T = DisMaps.Y + 32, G = T - 4, ROOF = T + 8;
    /** Whoever is below this fell off. */
    static final int FALL = DisMaps.Y + 4;

    /** The stands in the hall: what they are for, x; their block is at z = {@link #STAND_Z}, people come from the north. */
    static final String[] STANDS = {"skills", "gear", "missions", "order"};
    static final int[] STAND_X = {-16, -10, 10, 16};
    static final int STAND_Z = 84;

    /** The hall: half its width, its open front, its back wall. */
    static final int HALL_X = 19, HALL_Z0 = 79, HALL_Z1 = 90;
    /** The podium in the middle of the hall: x of the first, second and third, the height people on it stand at, z. */
    static final int[] PODIUM_X = {0, 3, -3}, PODIUM_Y = {T + 4, T + 3, T + 2};
    static final int PODIUM_Z = 85;
    /** The boards of the room of records under the dome: the middle of the lower edge of each text and where it looks (yaw). */
    static final double[][] RECORDS = {{-4.95, T + 3.15, 99.5, -90}, {-2, T + 3.15, 95.05, 0}, {3, T + 3.15, 95.05, 0}, {5.95, T + 3.15, 99.5, 90}};
    /** Over the bays of the hall, on the frieze: the height of their names and the plane of its face. */
    static final double NAME_Y = T + 6.7, NAME_Z = HALL_Z0 - 1;
    /** The middle of the dome and its radius. */
    static final int DOME_Z = 99, DOME_R = 8;

    /** The boards at both sides of the square: the plane of their face is at x = -+SCREEN_X, they look at each other. */
    static final int SCREEN_X = 23, SCREEN_Z0 = 63, SCREEN_Z1 = 75, SCREEN_Y0 = T + 1, SCREEN_Y1 = T + 7;

    private DisLobby() {}

    /** The edge of the stand towards the map at this x. */
    static double front(int x) {
        return 56 + 6 * (x / 20.0) * (x / 20.0);
    }

    /** The floor of the stand and the square at this place: four rows, two blocks deep each but the first. */
    static int floor(int x, int z) {
        double d = z - front(x);
        return d < 4.5 ? G : d < 6.5 ? G + 1 : d < 8.5 ? G + 2 : d < 10.5 ? G + 3 : T;
    }

    /** Where people appear: one long row right at the edge, x from -FRONT_X to FRONT_X; the z of its blocks. */
    static final int FRONT_X = 14;

    static int frontZ(int x) {
        return Math.max(57, (int) Math.ceil(front(x)));
    }

    /** Which stand a block of the hall belongs to, or -1. */
    static int stand(int x, int y, int z) {
        // the invisible blocks over the counter too: people click what turns and is written there
        if (z != STAND_Z || y < T + 1 || y > T + 5) return -1;
        for (int i = 0; i < STANDS.length; i++) if (Math.abs(x - STAND_X[i]) <= 2) return i;
        return -1;
    }

    static void build(Put p) {
        Random r = new Random(7);
        DisLobbyLand.build(p, r);
        DisLobbyHall.build(p, r);
    }

    static void box(Put p, int x1, int y1, int z1, int x2, int y2, int z2, String b) {
        for (int x = Math.min(x1, x2); x <= Math.max(x1, x2); x++) for (int y = Math.min(y1, y2); y <= Math.max(y1, y2); y++) for (int z = Math.min(z1, z2); z <= Math.max(z1, z2); z++) p.put(x, y, z, b);
    }
}
