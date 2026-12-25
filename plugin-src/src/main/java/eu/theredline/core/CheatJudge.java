package eu.theredline.core;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Decides what GrimAC's flags are worth. One flag proves nothing: a single lag spike or knock-back makes dozens of
 * them within a second. So the flags of one player are sorted into kinds of cheating, all flags of one second count
 * once (the strongest), and only evidence that keeps coming, in many separate seconds, makes the team hear of it.
 * <p>Knows nothing of Bukkit, so that tools/ac-check can replay the live server's log through it.</p>
 */
final class CheatJudge {
    /** A kind of cheating: how long evidence lasts, how long one moment is, and how much of it is proof. */
    enum Kind {
        MOVE(120_000, 1000, 14, 8),
        TIMER(20_000, 1000, 14, 14),
        KNOCKBACK(300_000, 1000, 6, 6),
        REACH(180_000, 500, 8, 5),
        BUILD(180_000, 1000, 12, 12),
        PACKETS(300_000, 1000, 15, 3);

        final long window, moment;
        final double points;
        final int moments;

        Kind(long window, long moment, double points, int moments) {
            this.window = window;
            this.moment = moment;
            this.points = points;
            this.moments = moments;
        }

        String key() {
            return "ac.kind." + name().toLowerCase(Locale.ROOT);
        }
    }

    /**
     * What is known about the player at that moment.
     * @param lag    their connection or the server stood still a moment ago
     * @param pushed something else moved them: a hit, a launch, a teleport, a vehicle, flight
     * @param gliding on an elytra, where the prediction is less exact
     */
    record Context(boolean lag, boolean pushed, boolean gliding) {
        static final Context CALM = new Context(false, false, false);
    }

    /**
     * @param ignored why the flag means nothing, null if it counts
     * @param fresh   the first evidence of this moment (the rest of it is not worth listing)
     * @param percent how close the evidence is to proof
     */
    record Verdict(Kind kind, String ignored, boolean fresh, int percent, boolean alert, boolean report, int moments, int seconds, double peak) {
        static Verdict ignore(Kind kind, String why) {
            return new Verdict(kind, why, false, 0, false, false, 0, 0, 0);
        }
    }

    private static final long ALERT_EVERY = 10 * 60_000L, REPORT_EVERY = 30 * 60_000L;
    /** Movement this far off (blocks per tick) can't be told from rounding and the tail of a push. */
    private static final double NOISE = 0.05;

    private static final class Moment {
        final long slot;
        double points, peak;

        Moment(long slot) {
            this.slot = slot;
        }
    }

    private static final class Track {
        final Deque<Moment> moments = new ArrayDeque<>();
        long alerted = Long.MIN_VALUE / 2;
    }

    private static final class Suspect {
        final Map<Kind, Track> tracks = new EnumMap<>(Kind.class);
        double lastOffset;
        long lastOffsetAt = Long.MIN_VALUE / 2, reported = Long.MIN_VALUE / 2;
    }

    private record Seen(long time, UUID player) {}

    private final Map<UUID, Suspect> suspects = new HashMap<>();
    /** Who had movement flags in the last moments: many at once means the server, not the players. */
    private final Deque<Seen> movers = new ArrayDeque<>();

    /** The kind a Grim check belongs to, null for the ones that prove nothing. */
    static Kind kind(String check) {
        if (check.equals("Timer") || check.equals("TimerLimit") || check.equals("TickTimer") || check.equals("VehicleTimer")) return Kind.TIMER;
        if (check.equals("AntiKB") || check.equals("AntiExplosion")) return Kind.KNOCKBACK;
        if (check.equals("Reach") || check.equals("Hitboxes")) return Kind.REACH;
        if (check.equals("Simulation") || check.equals("GroundSpoof") || check.equals("NoFall") || check.equals("Phase") || check.equals("NoSlow")
                || check.contains("Elytra") || check.endsWith("Sprint")) return Kind.MOVE;
        if (check.endsWith("Break") || check.startsWith("PositionBreak") || check.endsWith("Place") || check.startsWith("InvalidPlace")) return Kind.BUILD;
        if (check.startsWith("BadPackets") || check.startsWith("Crash") || check.startsWith("Exploit") || check.startsWith("MultiActions")
                || check.equals("SelfInteract") || check.equals("InvalidInteractCursor")) return Kind.PACKETS;
        // Post, TransactionOrder, PacketOrder*, Aim*, Chat*, ClientBrand: mods and bad lines set them off
        return null;
    }

    /** One flag from Grim. */
    synchronized Verdict flag(UUID player, String check, String detail, boolean experimental, Context c, long now) {
        Kind kind = kind(check);
        if (kind == null) return Verdict.ignore(null, "nic neznamená");
        if (experimental) return Verdict.ignore(kind, "zkušební kontrola");
        Suspect s = suspects.computeIfAbsent(player, u -> new Suspect());

        double size = number(detail), points = points(check, detail, size);
        if (check.equals("Simulation")) {
            // after one push the difference fades tick by tick: that is the same push, not twenty new ones
            boolean echo = size < s.lastOffset * 0.97 && now - s.lastOffsetAt <= 1000 && size < 0.3;
            s.lastOffset = size;
            s.lastOffsetAt = now;
            if (echo) return Verdict.ignore(kind, "dozvuk");
        }
        if (c.lag() && kind != Kind.PACKETS) return Verdict.ignore(kind, "lag");
        if (c.pushed() && kind == Kind.MOVE) return Verdict.ignore(kind, "odhození");
        if (kind == Kind.MOVE || kind == Kind.TIMER) {
            movers.addLast(new Seen(now, player));
            while (!movers.isEmpty() && now - movers.peekFirst().time() > 2000) movers.pollFirst();
            Set<UUID> who = new HashSet<>();
            for (Seen m : movers) who.add(m.player());
            if (who.size() >= 3) return Verdict.ignore(kind, "víc hráčů naráz");
        }
        if (c.gliding() && kind == Kind.MOVE) points /= 2;

        Track t = s.tracks.computeIfAbsent(kind, k -> new Track());
        long slot = now / kind.moment;
        t.moments.removeIf(m -> (slot - m.slot) * kind.moment > kind.window);
        Moment m = t.moments.peekLast();
        boolean fresh = m == null || m.slot != slot;
        if (fresh) t.moments.addLast(m = new Moment(slot));
        m.points = Math.max(m.points, points);
        m.peak = Math.max(m.peak, size);

        double sum = 0, peak = 0;
        int solid = 0;
        for (Moment x : t.moments) {
            sum += x.points;
            peak = Math.max(peak, x.peak);
            if (x.points >= 0.5) solid++;
        }
        double sure = Math.min(sum / kind.points, (double) solid / kind.moments);
        int percent = (int) Math.min(100, Math.floor(sure * 100 + 1e-6));
        boolean report = percent >= 100 && now - s.reported > REPORT_EVERY;
        if (report) s.reported = now;
        // a report tells the team itself
        boolean alert = !report && percent >= 60 && now - t.alerted > ALERT_EVERY && now - s.reported > REPORT_EVERY;
        if (alert || report) t.alerted = now;
        int seconds = (int) ((slot - t.moments.peekFirst().slot) * kind.moment / 1000) + 1;
        return new Verdict(kind, null, fresh, percent, alert, report, solid, seconds, peak);
    }

    /** How much one flag weighs (1 = a clear one). */
    private static double points(String check, String detail, double size) {
        return switch (check) {
            case "Simulation" -> size < NOISE ? 0.2 : size < 0.3 ? 1 : size < 1 ? 2 : 3;
            // "claimed false" wins them nothing, "claimed true" is how falls are made harmless
            case "GroundSpoof" -> detail.contains("true") ? 1 : 0.2;
            case "Phase" -> 1.5;
            case "AntiKB", "AntiExplosion" -> detail.contains("ignored") ? 1.5 : size >= 0.1 ? 1 : 0.2;
            case "Reach" -> {
                double p = size < 3.05 ? 0.2 : size < 3.2 ? 1 : size < 3.6 ? 1.5 : 2;
                // mobs and props that our games move about themselves
                yield detail.contains("player") ? p : p / 2;
            }
            case "Hitboxes" -> 0.6;
            case "InvalidInteractCursor" -> 0.5;
            default -> check.startsWith("Crash") || check.startsWith("Exploit") ? 5 : 1;
        };
    }

    /** The first number in Grim's detail (".606297", "o: .21", "3.41200 blocks, type=player"), 0 without one. */
    static double number(String detail) {
        int i = 0, n = detail.length();
        while (i < n && !Character.isDigit(detail.charAt(i))) i++;
        if (i == n) return 0;
        if (i > 0 && detail.charAt(i - 1) == '.') i--;
        int j = i;
        while (j < n && (Character.isDigit(detail.charAt(j)) || detail.charAt(j) == '.' || detail.charAt(j) == 'E' || detail.charAt(j) == '-' && detail.charAt(j - 1) == 'E')) j++;
        try {
            return Double.parseDouble(detail.substring(i, j));
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    synchronized void forget(UUID player) {
        suspects.remove(player);
    }

    synchronized void forgetAll() {
        suspects.clear();
    }

    /** Drops everyone whose evidence has run out (a rejoin alone doesn't clear them). */
    synchronized void clean(long now) {
        suspects.values().removeIf(s -> now - s.reported > REPORT_EVERY && s.tracks.entrySet().stream().allMatch(e ->
                now - e.getValue().alerted > ALERT_EVERY
                        && (e.getValue().moments.isEmpty() || now - e.getValue().moments.peekLast().slot * e.getKey().moment > e.getKey().window)));
    }
}
