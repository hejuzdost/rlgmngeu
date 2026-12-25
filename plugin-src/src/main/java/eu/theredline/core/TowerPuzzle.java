package eu.theredline.core;

import eu.theredline.core.TowerBuild.Plan;
import eu.theredline.core.TowerProps.Prop;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.entity.Entity;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

/**
 * The tower's three riddles. Each has a hall of its own ({@link TowerHalls}), says over its middle what to do and how
 * far one is, and shows everything with things that light up, turn and sound:
 * <ul>
 * <li><b>the singing crystals</b>: they play a tune, one plays it back; three rounds, each a note longer;</li>
 * <li><b>the forgotten runes</b>: six stones show their runes, then go blank; the middle says which rune to find;</li>
 * <li><b>the mirrors</b>: a beam of light has to be led into the lamp by turning mirrors.</li>
 * </ul>
 * The first mistake is only a warning, the next ones call guards. Where things stand comes from the room's plan
 * ({@link #prepare}), so the blocks, the enemies' ways and the riddle agree.
 */
abstract class TowerPuzzle {

    enum Type {
        CRYSTALS(TowerBuild.Layout.CRYSTALS, "Zpívající krystaly", "The singing crystals", "tw_crystal_2_on"),
        RUNES(TowerBuild.Layout.RUNES, "Zapomenuté runy", "The forgotten runes", "tw_glyph_3"),
        MIRRORS(TowerBuild.Layout.MIRRORS, "Zrcadlový sál", "The hall of mirrors", "tw_mirror");

        final TowerBuild.Layout layout;
        final String cs, en, model;

        Type(TowerBuild.Layout layout, String cs, String en, String model) {
            this.layout = layout;
            this.cs = cs;
            this.en = en;
            this.model = model;
        }
    }

    /** What the riddle needs from the game. */
    interface Host {
        void solved(Player by);

        /** So many guards of the phase come out. */
        void guards(int n);

        List<Player> players();

        /** Runs later, if the party is still in this room and the riddle isn't solved. */
        void later(long ticks, Runnable job);

        boolean czech();
    }

    final World w;
    final Location origin;
    final Plan plan;
    final int phase;
    final Host host;
    final Random rnd;
    final String tag;
    private final List<Entity> mine = new ArrayList<>();
    private TextDisplay board;
    private int mistakes;
    boolean done;

    TowerPuzzle(World w, Location origin, Plan plan, int phase, long seed, Host host, String tag) {
        this.w = w;
        this.origin = origin;
        this.plan = plan;
        this.phase = phase;
        this.host = host;
        this.rnd = new Random(seed ^ 0x9E3779B9L);
        this.tag = tag;
    }

    static TowerPuzzle make(Type t, World w, Location origin, Plan plan, int phase, long seed, Host host, String tag) {
        return switch (t) {
            case CRYSTALS -> new Crystals(w, origin, plan, phase, seed, host, tag);
            case RUNES -> new Runes(w, origin, plan, phase, seed, host, tag);
            case MIRRORS -> new Mirrors(w, origin, plan, phase, seed, host, tag);
        };
    }

    abstract void start();

    /** Somebody clicked the thing number {@code i} ({@link #hit}). */
    abstract void click(Player p, int i);

    void tick(long t) {
    }

    // ================================================================ shared

    Location at(double x, double y, double z) {
        return origin.clone().add(x, y, z);
    }

    ItemDisplay show(String model, double x, double y, double z, float yaw, float scale) {
        ItemDisplay d = TowerProps.show(w, at(x, y, z), model, yaw, scale, tag);
        mine.add(d);
        return d;
    }

    /** The words over the middle of the hall. */
    void board(String cs, String en) {
        String text = host.czech() ? cs : en;
        if (board == null || !board.isValid()) {
            board = w.spawn(at(TowerBuild.MID + 0.5, 6.2, TowerBuild.MID + 0.5), TextDisplay.class, d -> {
                d.setBillboard(org.bukkit.entity.Display.Billboard.CENTER);
                d.setBackgroundColor(org.bukkit.Color.fromARGB(120, 8, 6, 14));
                d.setLineWidth(240);
                d.setBrightness(new org.bukkit.entity.Display.Brightness(15, 15));
                d.setTransformation(new org.bukkit.util.Transformation(new Vector3f(), new Quaternionf(), new Vector3f(1.25f, 1.25f, 1.25f), new Quaternionf()));
                d.setPersistent(false);
                d.addScoreboardTag(tag);
            });
            mine.add(board);
        }
        board.text(Text.mm(text));
    }

    static String dots(int full, int of) {
        return "<gold>" + "●".repeat(full) + "<dark_gray>" + "●".repeat(Math.max(0, of - full));
    }

    void sound(double x, double y, double z, Sound s, float vol, float pitch) {
        w.playSound(at(x, y, z), s, vol, pitch);
    }

    /** True when guards were called: the first mistake is free. */
    boolean mistake() {
        mistakes++;
        for (Player p : host.players()) p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_BASS, 1f, 0.5f);
        if (mistakes < 2) return false;
        host.guards(phase >= 2 ? 2 : 1);
        return true;
    }

    void win(Player p) {
        if (done) return;
        done = true;
        for (Player o : host.players()) o.playSound(o.getLocation(), Sound.UI_TOAST_CHALLENGE_COMPLETE, 0.6f, 1.3f);
        w.spawnParticle(Particle.TOTEM_OF_UNDYING, at(TowerBuild.MID + 0.5, 3.5, TowerBuild.MID + 0.5), 60, 1.5, 1, 1.5, 0.3);
        board("<green><bold>Vyřešeno!</bold>\n<gray>Brána na severu je otevřená", "<green><bold>Solved!</bold>\n<gray>The north gate is open");
        host.solved(p);
    }

    /** Which of the riddle's things a clicked block belongs to, or -1. */
    int hit(int x, int y, int z) {
        if (y < 1 || y > 4) return -1;
        for (int[] c : plan.chests) if (c[3] >= 0 && Math.abs(c[0] - x) + Math.abs(c[2] - z) <= (y == 1 ? 1 : 0)) return c[3];
        return -1;
    }

    void remove() {
        for (Entity e : mine) if (e.isValid()) e.remove();
        mine.clear();
    }

    /** A thing's invisible body, so it can be clicked and nobody walks through it. */
    private static void solid(Plan pl, int x, int z, int from, int to) {
        for (int y = from; y <= to; y++) pl.set(x, y, z, TowerBuild.bd("barrier"));
        pl.spawns.removeIf(s -> Math.abs(s[0] - x) <= 1 && Math.abs(s[2] - z) <= 1);
    }

    /** What the hall needs before it is put into the world. */
    static void prepare(Type t, Plan pl, int phase, long seed) {
        switch (t) {
            case CRYSTALS -> {
                for (int[] c : pl.chests) solid(pl, c[0], c[2], 2, 4);
            }
            case RUNES -> {
                for (int[] c : pl.chests) solid(pl, c[0], c[2], 1, 3);
            }
            case MIRRORS -> {
                Way way = way(phase, seed);
                // only the crossings with a mirror stay
                for (int[] c : pl.chests) {
                    if (way.mirror[c[3]] < 0) c[3] = -1;
                    else solid(pl, c[0], c[2], 1, 3);
                }
                solid(pl, LANE[way.from], FROM_Z, 1, 2);
                solid(pl, LANE[way.to], TO_Z, 1, 2);
            }
        }
    }

    // ================================================================ 1 - the singing crystals

    private static final class Crystals extends TowerPuzzle {
        private static final float[] PITCH = {0.7f, 0.94f, 1.19f, 1.41f};
        private static final int ROUNDS = 3, BEAT = 13;
        private final ItemDisplay[] stones = new ItemDisplay[4];
        private final int[] tune;
        private final int first;
        private int round, pos;
        private boolean listening = true;
        private long lastClick, now;

        Crystals(World w, Location o, Plan plan, int phase, long seed, Host host, String tag) {
            super(w, o, plan, phase, seed, host, tag);
            first = phase >= 2 ? 3 : 2;
            tune = new int[first + ROUNDS - 1];
            for (int i = 0; i < tune.length; i++) do tune[i] = rnd.nextInt(4); while (i > 0 && tune[i] == tune[i - 1]);
        }

        @Override
        void start() {
            for (int[] c : plan.chests) stones[c[3]] = show("tw_crystal_" + c[3], c[0] + 0.5, 3.4, c[2] + 0.5, 0, 1.9f);
            board("<gradient:#7ef7ea:#d9a6ff><bold>Zpívající krystaly</bold></gradient>\n<gray>Poslechni si melodii a zahraj ji znovu", "<gradient:#7ef7ea:#d9a6ff><bold>The singing crystals</bold></gradient>\n<gray>Listen to the tune, then play it back");
            host.later(70, this::play);
        }

        private int length() {
            return first + round;
        }

        /** The crystals play this round's tune. */
        private void play() {
            listening = true;
            pos = 0;
            board("<yellow><bold>Poslouchej...</bold>\n" + dots(round, ROUNDS), "<yellow><bold>Listen...</bold>\n" + dots(round, ROUNDS));
            for (int i = 0; i < length(); i++) {
                int c = tune[i];
                host.later(12 + (long) i * BEAT, () -> ring(c, 9));
            }
            host.later(12 + (long) length() * BEAT, () -> {
                listening = false;
                lastClick = now;
                yourTurn();
            });
        }

        private void yourTurn() {
            board("<green><bold>Teď ty! Klikej na krystaly</bold>\n" + dots(round, ROUNDS) + " <dark_gray>| <white>" + pos + "/" + length(), "<green><bold>Your turn! Click the crystals</bold>\n" + dots(round, ROUNDS) + " <dark_gray>| <white>" + pos + "/" + length());
        }

        /** One crystal lights up, swells and sounds. */
        private void ring(int c, int ticks) {
            ItemDisplay d = stones[c];
            if (d == null || !d.isValid()) return;
            d.setItemStack(TowerProps.stack("tw_crystal_" + c + "_on"));
            TowerProps.pose(d, new Vector3f(0, 0.15f, 0), turn(), new Vector3f(2.35f, 2.35f, 2.35f), 3);
            Location l = d.getLocation();
            w.playSound(l, Sound.BLOCK_AMETHYST_BLOCK_RESONATE, 1.4f, PITCH[c]);
            w.playSound(l, Sound.BLOCK_NOTE_BLOCK_BELL, 1f, PITCH[c]);
            int rgb = TowerModels.CRYSTAL[c];
            w.spawnParticle(Particle.DUST, l, 26, 0.6, 0.8, 0.6, 0, new Particle.DustOptions(org.bukkit.Color.fromRGB(rgb), 1.3f));
            host.later(ticks, () -> {
                if (!d.isValid()) return;
                d.setItemStack(TowerProps.stack("tw_crystal_" + c));
                TowerProps.pose(d, new Vector3f(), turn(), new Vector3f(1.9f, 1.9f, 1.9f), 5);
            });
        }

        private Quaternionf turn() {
            return new Quaternionf().rotateY((float) Math.toRadians(now * 1.2 % 360));
        }

        @Override
        void tick(long t) {
            now = t;
            if (done) return;
            if (t % 10 == 0) for (int i = 0; i < 4; i++) {
                ItemDisplay d = stones[i];
                // (one that is ringing keeps its pose)
                if (d != null && d.isValid() && d.getTransformation().getScale().x < 2f)
                    TowerProps.pose(d, new Vector3f(0, (float) (0.08 * Math.sin(t / 14.0 + i)), 0), turn(), new Vector3f(1.9f, 1.9f, 1.9f), 10);
            }
            // nobody knows how it went: it plays again by itself
            if (!listening && t - lastClick > 240) play();
        }

        @Override
        void click(Player p, int c) {
            if (done || listening || now - lastClick < 3) return;
            lastClick = now;
            ring(c, 6);
            if (tune[pos] != c) {
                listening = true;
                boolean guards = mistake();
                board("<red><bold>Falešný tón!</bold>\n<gray>" + (guards ? "Přiběhly stráže. " : "") + "Poslechni si to znovu", "<red><bold>A wrong note!</bold>\n<gray>" + (guards ? "Guards are coming. " : "") + "Listen once more");
                host.later(50, this::play);
                return;
            }
            pos++;
            if (pos < length()) {
                yourTurn();
                return;
            }
            round++;
            listening = true;
            if (round >= ROUNDS) {
                for (int i = 0; i < 4; i++) stones[i].setItemStack(TowerProps.stack("tw_crystal_" + i + "_on"));
                win(p);
                return;
            }
            sound(TowerBuild.MID, 3, TowerBuild.MID, Sound.ENTITY_PLAYER_LEVELUP, 0.7f, 1.5f);
            board("<green><bold>Správně!</bold>\n" + dots(round, ROUNDS), "<green><bold>Right!</bold>\n" + dots(round, ROUNDS));
            host.later(30, this::play);
        }
    }

    // ================================================================ 2 - the forgotten runes

    private static final class Runes extends TowerPuzzle {
        private final ItemDisplay[] stones = new ItemDisplay[6];
        private final boolean[] lit = new boolean[6];
        /** Which rune a stone carries, and in what order they are wanted. */
        private final int[] rune = new int[6];
        private final List<Integer> wanted = new ArrayList<>();
        private final int need;
        private ItemDisplay middle;
        private int found;
        private boolean open = true;

        Runes(World w, Location o, Plan plan, int phase, long seed, Host host, String tag) {
            super(w, o, plan, phase, seed, host, tag);
            List<Integer> l = new ArrayList<>(List.of(0, 1, 2, 3, 4, 5));
            Collections.shuffle(l, rnd);
            for (int i = 0; i < 6; i++) rune[i] = l.get(i);
            for (int i = 0; i < 6; i++) wanted.add(i);
            Collections.shuffle(wanted, rnd);
            need = phase >= 2 ? 5 : 4;
        }

        @Override
        void start() {
            for (int[] c : plan.chests) {
                float yaw = (float) Math.toDegrees(Math.atan2(-(TowerBuild.MID - c[0]), TowerBuild.MID - c[2]));
                stones[c[3]] = show("tw_stele_" + rune[c[3]] + "_on", c[0] + 0.5, 1 + 0.5 * 2, c[2] + 0.5, yaw, 2f);
            }
            board("<gradient:#ffd166:#7ef7ea><bold>Zapomenuté runy</bold></gradient>\n<gray>Zapamatuj si, který kámen nese kterou runu!", "<gradient:#ffd166:#7ef7ea><bold>The forgotten runes</bold></gradient>\n<gray>Remember which stone carries which rune!");
            host.later(Math.max(90, 150 - 15L * phase), () -> {
                blank();
                next();
            });
        }

        private void look(int i, boolean shown) {
            if (stones[i] != null && stones[i].isValid()) stones[i].setItemStack(TowerProps.stack(lit[i] || shown ? "tw_stele_" + rune[i] + "_on" : "tw_stele_blank"));
        }

        private void blank() {
            open = false;
            for (int i = 0; i < 6; i++) look(i, false);
            sound(TowerBuild.MID, 2, TowerBuild.MID, Sound.BLOCK_BEACON_DEACTIVATE, 0.8f, 1.3f);
        }

        /** The middle shows the next rune to find. */
        private void next() {
            int g = rune[wanted.get(found)];
            if (middle == null) middle = show("tw_glyph_" + g, TowerBuild.MID + 0.5, 3.6, TowerBuild.MID + 0.5, 0, 1.7f);
            else middle.setItemStack(TowerProps.stack("tw_glyph_" + g));
            w.spawnParticle(Particle.END_ROD, middle.getLocation(), 16, 0.5, 0.5, 0.5, 0.03);
            ask();
        }

        private void ask() {
            board("<aqua><bold>Kde je tahle runa?</bold>\n<gray>Klikni na její kámen  " + dots(found, need), "<aqua><bold>Where is this rune?</bold>\n<gray>Click its stone  " + dots(found, need));
        }

        @Override
        void tick(long t) {
            if (middle != null && middle.isValid() && t % 10 == 0)
                TowerProps.pose(middle, new Vector3f(0, (float) (0.1 * Math.sin(t / 15.0)), 0), new Quaternionf().rotateY((float) Math.toRadians(t * 2.4 % 360)), new Vector3f(1.7f, 1.7f, 1.7f), 10);
        }

        @Override
        void click(Player p, int i) {
            if (done || open || lit[i]) return;
            Location l = stones[i].getLocation();
            if (wanted.get(found) == i) {
                lit[i] = true;
                look(i, true);
                w.playSound(l, Sound.BLOCK_AMETHYST_BLOCK_CHIME, 1.2f, 0.8f + 0.15f * found);
                w.playSound(l, Sound.BLOCK_BEACON_POWER_SELECT, 0.5f, 1.4f + 0.1f * found);
                w.spawnParticle(Particle.DUST, l, 30, 0.5, 0.8, 0.5, 0, new Particle.DustOptions(org.bukkit.Color.fromRGB(TowerModels.GLYPH_COLOR[rune[i]]), 1.3f));
                found++;
                if (found >= need) {
                    for (int k = 0; k < 6; k++) look(k, true);
                    if (middle != null) middle.remove();
                    win(p);
                } else next();
                return;
            }
            // the wrong stone: all of them show themselves for a moment
            open = true;
            boolean guards = mistake();
            for (int k = 0; k < 6; k++) look(k, true);
            board("<red><bold>To není ona!</bold>\n<gray>" + (guards ? "Přiběhly stráže. " : "") + "Podívej se znovu", "<red><bold>Not this one!</bold>\n<gray>" + (guards ? "Guards are coming. " : "") + "Look once more");
            host.later(60, () -> {
                blank();
                ask();
            });
        }
    }

    // ================================================================ 3 - the mirrors

    /** The lanes the light runs along (x and z of the crossings), where it comes from and where it should get to. */
    static final int[] LANE = {14, 20, 26};
    static final int FROM_Z = 31, TO_Z = 9;
    /** North, east, south, west. */
    private static final int[] DX = {0, 1, 0, -1}, DZ = {-1, 0, 1, 0};

    /** A riddle with a solution: the mirrors ({@code -1} none, 0 leaning \, 1 leaning /) and how they stand at first. */
    static final class Way {
        int from, to;
        final int[] mirror = new int[9], start = new int[9];
    }

    /** Which way light goes on from a mirror. */
    static int bounce(int dir, int lean) {
        // '/' turns north to east and south to west, '\' north to west and south to east (and back)
        return lean == 1 ? new int[]{1, 0, 3, 2}[dir] : new int[]{3, 2, 1, 0}[dir];
    }

    /** Walks a way through the crossings, puts a mirror on every turn, some more beside it, and turns them wrong. */
    static Way way(int phase, long seed) {
        Random r = new Random(seed * 31 + 17);
        int least = phase == 0 ? 2 : 4, most = phase <= 1 ? 4 : 6;
        while (true) {
            Way w = new Way();
            java.util.Arrays.fill(w.mirror, -1);
            w.from = r.nextInt(3);
            int col = w.from, row = 2, dir = 0, turns = 0;
            boolean[] seen = new boolean[9];
            boolean ok = false;
            while (true) {
                int c = row * 3 + col;
                if (seen[c]) break;
                seen[c] = true;
                int k = r.nextInt(5);
                if (k > 0) {
                    int lean = k % 2;
                    w.mirror[c] = lean;
                    dir = bounce(dir, lean);
                    turns++;
                }
                col += DX[dir];
                row += DZ[dir];
                if (row < 0) {
                    ok = true;
                    break;
                }
                if (row > 2 || col < 0 || col > 2) break;
            }
            if (!ok || turns < least || turns > most) continue;
            w.to = col;
            // one or two that lead nowhere
            int extra = 1 + r.nextInt(2);
            for (int t = 0; t < 30 && extra > 0; t++) {
                int c = r.nextInt(9);
                if (seen[c]) continue;
                w.mirror[c] = r.nextInt(2);
                seen[c] = true;
                extra--;
            }
            int wrong = 0;
            for (int c = 0; c < 9; c++) {
                w.start[c] = w.mirror[c];
                if (w.mirror[c] >= 0 && r.nextInt(3) > 0) {
                    w.start[c] = 1 - w.mirror[c];
                    wrong++;
                }
            }
            if (wrong >= 2 && !trace(w.from, w.to, w.start, null)) return w;
        }
    }

    /**
     * Follows the light. {@code path} gets every piece of it (x1, z1, x2, z2 in the room); true when it ends in the lamp.
     */
    static boolean trace(int from, int to, int[] lean, List<double[]> path) {
        int col = from, row = 2, dir = 0;
        double x = LANE[from] + 0.5, z = FROM_Z - 0.2;
        for (int i = 0; i < 40; i++) {
            if (row < 0 || row > 2 || col < 0 || col > 2) {
                boolean home = row < 0 && col == to;
                double ex = dir == 1 ? 31 : dir == 3 ? 10 : x, ez = dir == 0 ? (home ? TO_Z + 0.5 : 2) : dir == 2 ? 37.8 : z;
                // back where it came from
                if (dir == 2 && col == from) ez = FROM_Z;
                if (path != null) path.add(new double[]{x, z, ex, ez});
                return home;
            }
            double nx = LANE[col] + 0.5, nz = LANE[row] + 0.5;
            int m = lean[row * 3 + col];
            if (m >= 0) {
                if (path != null) path.add(new double[]{x, z, nx, nz});
                x = nx;
                z = nz;
                dir = bounce(dir, m);
            }
            col += DX[dir];
            row += DZ[dir];
        }
        return false;
    }

    private static final class Mirrors extends TowerPuzzle {
        private static final float SIZE = 1.7f;
        /** The height of the light: the middle of the mirrors. */
        private static final double BEAM = 1 + 11.5 / 16 * SIZE;
        private final Way way;
        private final int[] lean;
        private final Map<Integer, ItemDisplay> mirrors = new HashMap<>();
        private final List<ItemDisplay> beams = new ArrayList<>();
        private ItemDisplay lamp;
        private List<double[]> path = new ArrayList<>();
        private int turns;
        private long now, lastClick;

        Mirrors(World w, Location o, Plan plan, int phase, long seed, Host host, String tag) {
            super(w, o, plan, phase, seed, host, tag);
            way = way(phase, seed);
            lean = way.start.clone();
        }

        @Override
        void start() {
            for (int[] c : plan.chests) {
                if (c[3] < 0) continue;
                ItemDisplay d = show("tw_mirror", c[0] + 0.5, 1 + 0.5 * SIZE, c[2] + 0.5, 0, SIZE);
                mirrors.put(c[3], d);
                TowerProps.pose(d, new Vector3f(), angle(c[3]), new Vector3f(SIZE, SIZE, SIZE), 0);
            }
            // (their eyes are as high as the light)
            float s = (float) ((BEAM - 1) * 16 / 10);
            show("tw_emitter", LANE[way.from] + 0.5, 1 + 0.5 * s, FROM_Z + 0.5, 180, s);
            lamp = show("tw_receiver", LANE[way.to] + 0.5, 1 + 0.5 * s, TO_Z + 0.5, 0, s);
            board("<gradient:#ffe27a:#ff9a35><bold>Zrcadlový sál</bold></gradient>\n<gray>Klikáním otáčej zrcadla a doveď světlo do lampy u brány", "<gradient:#ffe27a:#ff9a35><bold>The hall of mirrors</bold></gradient>\n<gray>Click the mirrors to turn them and lead the light into the lamp by the gate");
            shine(null);
        }

        private Quaternionf angle(int c) {
            return new Quaternionf().rotateY((float) Math.toRadians(lean[c] == 1 ? 90 : 0));
        }

        /** Draws the light as it runs now. */
        private void shine(Player by) {
            path = new ArrayList<>();
            boolean home = trace(way.from, way.to, lean, path);
            for (int i = 0; i < path.size(); i++) {
                double[] q = path.get(i);
                double len = Math.abs(q[0] - q[2]) + Math.abs(q[1] - q[3]);
                boolean alongX = Math.abs(q[0] - q[2]) > 0.01;
                Location mid = at((q[0] + q[2]) / 2, BEAM, (q[1] + q[3]) / 2);
                ItemDisplay d;
                if (i < beams.size() && beams.get(i).isValid()) {
                    d = beams.get(i);
                    d.teleport(mid);
                } else {
                    d = show("tw_beam", mid.getX() - origin.getX(), BEAM, mid.getZ() - origin.getZ(), 0, 1f);
                    beams.add(d);
                }
                // (no gliding: light is simply somewhere else)
                TowerProps.pose(d, new Vector3f(), new Quaternionf().rotateY(alongX ? (float) (Math.PI / 2) : 0), new Vector3f(2, 2, (float) len), 0);
            }
            while (beams.size() > path.size()) beams.remove(beams.size() - 1).remove();
            if (home) {
                lamp.setItemStack(TowerProps.stack("tw_receiver_on"));
                w.playSound(lamp.getLocation(), Sound.BLOCK_BEACON_ACTIVATE, 1f, 1.4f);
                w.spawnParticle(Particle.END_ROD, lamp.getLocation(), 50, 0.6, 0.8, 0.6, 0.08);
                win(by);
            }
        }

        @Override
        void tick(long t) {
            now = t;
            if (t % 8 != 0 || path.isEmpty()) return;
            double[] end = path.get(path.size() - 1);
            w.spawnParticle(Particle.DUST, at(end[2], BEAM, end[3]), 5, 0.12, 0.12, 0.12, 0, new Particle.DustOptions(org.bukkit.Color.fromRGB(0xffe27a), 0.9f));
        }

        @Override
        void click(Player p, int c) {
            ItemDisplay d = mirrors.get(c);
            if (done || d == null || now - lastClick < 4) return;
            lastClick = now;
            lean[c] = 1 - lean[c];
            turns++;
            TowerProps.pose(d, new Vector3f(), angle(c), new Vector3f(SIZE, SIZE, SIZE), 4);
            w.playSound(d.getLocation(), Sound.BLOCK_GRINDSTONE_USE, 0.5f, 1.7f);
            w.playSound(d.getLocation(), Sound.BLOCK_AMETHYST_BLOCK_CHIME, 0.9f, lean[c] == 1 ? 1.3f : 1f);
            board("<gradient:#ffe27a:#ff9a35><bold>Zrcadlový sál</bold></gradient>\n<gray>Doveď světlo do lampy u brány <dark_gray>· otočení: <white>" + turns, "<gradient:#ffe27a:#ff9a35><bold>The hall of mirrors</bold></gradient>\n<gray>Lead the light into the lamp by the gate <dark_gray>· turns: <white>" + turns);
            shine(p);
        }
    }
}
