package eu.theredline.core.spb;

import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Iterator;
import java.util.List;
import java.util.function.Predicate;
import java.util.function.ToIntFunction;

/**
 * The music of Speed Builders, played live from note blocks, so it can follow the game: a calm tune while everyone looks,
 * a band while they build that gets fuller the more of the build stands (everybody hears their own mix), faster in the
 * last seconds, silent when the Guardian wants it, a rising tremble while he judges. All tunes are our own.
 * It is in the "Jukebox/Note Blocks" volume slider, and everyone can switch it off.
 */
final class SbMusic {
    enum Tune {
        /** While looking at the build: a slow music box. */
        LOOK(new int[]{3, 3}, 16, 8, "Em7 Cmaj7 G D Em7 Cmaj7 Am7 B7",
                "B4 . . . G5 . F#5 . | E5 . . . . . G4 . | B4 . . . D5 . . . | A4 . . . F#5 . . . | B4 . . . G5 . B5 . | G5 . . . E5 . . . | C5 . . . E5 . A5 . | F#5 . . . D#5 . . .",
                Sound.BLOCK_NOTE_BLOCK_CHIME, Sound.BLOCK_NOTE_BLOCK_HARP, "a.b.c.d.c.b.a.b.", "1...............", "", "", "x...x...x...x..."),
        /** A cheerful workshop, swinging. */
        WORKSHOP(new int[]{3, 2}, 16, 8, "C Am F G C Am F G",
                "E5 . G5 E5 . C5 D5 E5 | A4 . C5 E5 . D5 C5 . | F5 . A5 F5 . E5 D5 C5 | D5 . B4 G4 . A4 B4 D5 | E5 . G5 E5 . C5 D5 E5 | A5 . G5 E5 . C5 D5 . | F5 E5 D5 C5 B4 . D5 . | C5 . G4 . C5 . . .",
                Sound.BLOCK_NOTE_BLOCK_FLUTE, Sound.BLOCK_NOTE_BLOCK_GUITAR, "....x.......x...", "1.....5.1.....5.", "x.......x.......", "....x.......x...", "x.x.x.x.x.x.x.x."),
        /** Deep water: a slow groove in a minor key. */
        DEEP(new int[]{3, 3}, 16, 8, "Dm Dm Bb C Dm Dm Gm A",
                "D5 . . F5 . E5 D5 . | A4 . C5 . D5 . . . | D5 . F5 E5 . D5 C5 . | E5 . C5 . G4 . C5 E5 | D5 . . F5 . E5 D5 . | A4 . D5 . F5 . E5 D5 | D5 . Bb4 . G4 . Bb4 D5 | C#5 . E5 . C#5 A4 . .",
                Sound.BLOCK_NOTE_BLOCK_IRON_XYLOPHONE, Sound.BLOCK_NOTE_BLOCK_GUITAR, "..a.b.c...a.b.c.", "1..1..8...1.5...", "x.....x...x.....", "....x.......x...", "x.xxx.x.x.xxx.x."),
        /** A sea shanty in six eight. */
        SHANTY(new int[]{2, 2}, 12, 6, "Em Em D D Em G B7 Em G D Em Bm C G B7 Em",
                "E5 . E5 E5 F#5 G5 | B5 . G5 E5 . . | F#5 . F#5 F#5 G5 A5 | F#5 . D5 A4 . D5 | E5 . E5 E5 F#5 G5 | B5 . G5 D5 . G5 | A5 G5 F#5 D#5 E5 F#5 | E5 . B4 E5 . . "
                        + "| B5 . B5 B5 C6 B5 | A5 . F#5 D5 . . | G5 . G5 G5 A5 G5 | F#5 . D5 B4 . . | E5 . G5 C6 . B5 | B5 . G5 D5 . G5 | F#5 . A5 G5 F#5 D#5 | E5 . . E5 . .",
                Sound.BLOCK_NOTE_BLOCK_FLUTE, Sound.BLOCK_NOTE_BLOCK_BANJO, "....x.....x.", "1.....5.....", "x.....x.....", "....x.....x.", "x...x.x...x."),
        /** For dancing, until it stops. */
        DISCO(new int[]{3, 2}, 16, 8, "Am Dm G E Am Dm E Am",
                "A4 . C5 . E5 . D5 C5 | D5 . F5 . E5 D5 . A4 | B4 . D5 . G4 . B4 D5 | C5 B4 G#4 . E4 . G#4 B4 | A4 . C5 . E5 . D5 C5 | F5 . E5 D5 . A4 D5 . | E5 D5 B4 . G#4 . B4 E5 | A4 . E5 . A4 . . .",
                Sound.BLOCK_NOTE_BLOCK_BIT, Sound.BLOCK_NOTE_BLOCK_PLING, "..x...x...x...x.", "1.8.1.8.1.8.1.8.", "x...x...x...x...", "....x.......x...", "..x...x...x...x."),
        /** A circus at full gallop: chaos, and the last two builders. */
        CIRCUS(new int[]{2, 2}, 16, 8, "C C G7 G7 G7 G7 C C",
                "G5 F#5 G5 . E5 . C5 . | E5 D#5 E5 . C5 . G4 . | F5 E5 F5 . D5 . B4 . | D5 C#5 D5 . B4 . G4 . | F5 E5 F5 . D5 . B4 . | A5 G5 F5 E5 D5 C5 B4 D5 | C5 . E5 . G5 . E5 . | C5 . G4 . C5 . . .",
                Sound.BLOCK_NOTE_BLOCK_FLUTE, Sound.BLOCK_NOTE_BLOCK_TRUMPET, "..x...x...x...x.", "1...5...1...5...", "x...x...x...x...", "..x...x...x...x.", "x.x.x.x.x.x.x.x.");

        /** Ticks of the odd and the even steps, steps in a bar, how many places a bar of the melody has. */
        final int[] beat;
        final int bar, places;
        final List<int[]> chords = new ArrayList<>();
        /** A pitch (as in MIDI) for every place of the tune, 0 = nothing. */
        final int[] lead;
        final Sound leadBy, chordBy;
        final String chordAt, bassAt, kickAt, snareAt, hatAt;

        Tune(int[] beat, int bar, int places, String chords, String lead, Sound leadBy, Sound chordBy, String chordAt, String bassAt, String kickAt, String snareAt, String hatAt) {
            this.beat = beat;
            this.bar = bar;
            this.places = places;
            for (String c : chords.split(" ")) this.chords.add(chord(c));
            String[] n = lead.replace("|", " ").trim().split("\\s+");
            this.lead = new int[n.length];
            for (int i = 0; i < n.length; i++) this.lead[i] = n[i].equals(".") ? 0 : note(n[i]);
            this.leadBy = leadBy;
            this.chordBy = chordBy;
            this.chordAt = chordAt;
            this.bassAt = bassAt;
            this.kickAt = kickAt;
            this.snareAt = snareAt;
            this.hatAt = hatAt;
            if (this.lead.length != places * this.chords.size()) throw new IllegalStateException(name() + ": " + this.lead.length + " notes");
        }
    }

    /** One note waiting to be played; null = for everyone who listens. */
    private record Due(long at, Player to, Sound by, int note, float volume) {}

    private final List<Due> due = new ArrayList<>();
    /** Whether this player wants music, and how much of the band they hear (0-100). */
    private final Predicate<Player> wants;
    private final ToIntFunction<Player> part;
    /** Runs on every beat: the Guardian moves to it. */
    private final Runnable onBeat;

    private Tune tune;
    private int step, wait, tremble = -1;
    private boolean held, hurry;
    private long now;

    SbMusic(Predicate<Player> wants, ToIntFunction<Player> part, Runnable onBeat) {
        this.wants = wants;
        this.part = part;
        this.onBeat = onBeat;
    }

    // ---------------------------------------------------------------- what the game says

    void play(Tune t) {
        tune = t;
        step = 0;
        wait = 1;
        held = hurry = false;
        tremble = -1;
    }

    void stop() {
        tune = null;
        tremble = -1;
        due.clear();
    }

    /** Stops dead, and goes on with the next bar. */
    void hold(boolean on) {
        if (held && !on && tune != null) {
            step = (step / tune.bar + 1) * tune.bar;
            wait = 1;
        }
        held = on;
    }

    /** The last seconds: faster and a little higher. */
    void hurry(boolean on) {
        hurry = on;
    }

    /** The judging: a tremble that keeps rising over a heart that beats faster and faster. */
    void suspense() {
        tune = null;
        tremble = 0;
    }

    /** The tones of the chord that is playing (C major when nothing is), six of them from low to high: what fits in now. */
    int[] tones() {
        int[] c = tune == null ? chord("C") : tune.chords.get(step / tune.bar % tune.chords.size());
        int[] out = new int[6];
        int n = 0;
        // from the lowest one a common note block can play
        for (int note = 54; n < 6; note++) for (int i = 0; i < 3 && n < 6; i++) if (Math.floorMod(note - c[i] - shift(), 12) == 0) out[n++] = note;
        return out;
    }

    /** A little phrase, a note every so many ticks (0 = a rest). For one player, or for all with null. */
    void phrase(Player to, Sound by, int every, float volume, int... notes) {
        for (int i = 0; i < notes.length; i++) if (notes[i] > 0) due.add(new Due(now + 1 + (long) i * every, to, by, notes[i], volume));
    }

    // ---------------------------------------------------------------- every tick

    void tick(Collection<Player> all) {
        now++;
        List<Player> here = new ArrayList<>();
        for (Player p : all) if (wants.test(p)) here.add(p);
        for (Iterator<Due> it = due.iterator(); it.hasNext(); ) {
            Due d = it.next();
            if (d.at > now) continue;
            it.remove();
            for (Player p : here) if (d.to == null || d.to.equals(p)) note(p, d.by, d.note, d.volume);
        }
        if (tremble >= 0) tremble(here);
        if (tune == null || held || --wait > 0) return;
        Tune t = tune;
        wait = Math.max(2, t.beat[step % 2] - (hurry ? 1 : 0));
        int at = step % t.bar, bar = step / t.bar % t.chords.size(), up = shift(), quarter = t.bar == 12 ? 6 : 4;
        int[] c = t.chords.get(bar);
        int lead = step % (t.bar / t.places) == 0 ? t.lead[(bar * t.bar + at) / (t.bar / t.places)] : 0;
        for (Player p : here) {
            int much = part.applyAsInt(p);
            char b = at(t.bassAt, at), h = at(t.chordAt, at);
            if (b != '.') note(p, Sound.BLOCK_NOTE_BLOCK_BASS, (b == '5' ? c[2] : b == '8' ? c[0] + 12 : c[0]) - 12 + up, 0.55f);
            if (at(t.hatAt, at) != '.' || hurry) note(p, Sound.BLOCK_NOTE_BLOCK_HAT, 66, at % quarter == 0 ? 0.22f : 0.13f);
            if (much >= 8 && at(t.kickAt, at) != '.') note(p, Sound.BLOCK_NOTE_BLOCK_BASEDRUM, 56, 0.45f);
            if (much >= 18) {
                if (h == 'x') for (int n : c) note(p, t.chordBy, n + up, 0.17f);
                else if (h != '.') note(p, t.chordBy, (h == 'd' ? c.length > 3 ? c[3] : c[0] + 12 : c[h - 'a']) + up, 0.3f);
            }
            if (much >= 30 && lead > 0) note(p, t.leadBy, lead + up, 0.42f);
            if (much >= 35 && at(t.snareAt, at) != '.') note(p, Sound.BLOCK_NOTE_BLOCK_SNARE, 64, 0.2f);
            // nearly there: a glockenspiel joins in
            if (much >= 75 && lead > 0) note(p, Sound.BLOCK_NOTE_BLOCK_BELL, lead + 12 + up, 0.16f);
        }
        if (at % quarter == 0) onBeat.run();
        step++;
    }

    private void tremble(List<Player> here) {
        int t = tremble++;
        int up = Math.min(20, t / 7);
        for (Player p : here) {
            if (t % 2 == 0) note(p, Sound.BLOCK_NOTE_BLOCK_PLING, 57 + up + (t / 2 % 2), 0.14f + Math.min(0.16f, t / 700f));
            int gap = t < 40 ? 20 : t < 80 ? 14 : 10;
            if (t % gap == 0 || t % gap == 4) note(p, Sound.BLOCK_NOTE_BLOCK_BASEDRUM, 54, t % gap == 0 ? 0.7f : 0.45f);
        }
    }

    private int shift() {
        return hurry ? 2 : 0;
    }

    private static char at(String pattern, int i) {
        return pattern.isEmpty() ? '.' : pattern.charAt(i % pattern.length());
    }

    // ---------------------------------------------------------------- notes

    /** The lowest note of an instrument (its pitch 0.5); two octaves up from there is all a note block can. */
    private static int lowest(Sound s) {
        if (s == Sound.BLOCK_NOTE_BLOCK_BASS || s == Sound.BLOCK_NOTE_BLOCK_DIDGERIDOO) return 30;
        if (s == Sound.BLOCK_NOTE_BLOCK_GUITAR) return 42;
        if (s == Sound.BLOCK_NOTE_BLOCK_FLUTE || s == Sound.BLOCK_NOTE_BLOCK_COW_BELL) return 66;
        if (s == Sound.BLOCK_NOTE_BLOCK_BELL || s == Sound.BLOCK_NOTE_BLOCK_CHIME || s == Sound.BLOCK_NOTE_BLOCK_XYLOPHONE) return 78;
        return 54;
    }

    static float pitch(Sound s, int note) {
        int n = note - lowest(s);
        while (n < 0) n += 12;
        while (n > 24) n -= 12;
        return (float) Math.pow(2, (n - 12) / 12.0);
    }

    private static void note(Player p, Sound s, int note, float volume) {
        p.playSound(p, s, SoundCategory.RECORDS, volume, pitch(s, note));
    }

    /** "F#5", "Bb4". */
    static int note(String s) {
        int n = switch (s.charAt(0)) { case 'C' -> 0; case 'D' -> 2; case 'E' -> 4; case 'F' -> 5; case 'G' -> 7; case 'A' -> 9; case 'B' -> 11; default -> throw new IllegalArgumentException(s); };
        if (s.charAt(1) == '#') n++;
        if (s.charAt(1) == 'b') n--;
        return n + 12 * (s.charAt(s.length() - 1) - '0' + 1);
    }

    /** "Am", "G7", "Cmaj7": its tones from the third octave up. */
    private static int[] chord(String s) {
        int cut = s.length() > 1 && (s.charAt(1) == '#' || s.charAt(1) == 'b') ? 2 : 1;
        int root = note(s.substring(0, cut) + "3");
        return switch (s.substring(cut)) {
            case "" -> new int[]{root, root + 4, root + 7};
            case "m" -> new int[]{root, root + 3, root + 7};
            case "7" -> new int[]{root, root + 4, root + 7, root + 10};
            case "m7" -> new int[]{root, root + 3, root + 7, root + 10};
            case "maj7" -> new int[]{root, root + 4, root + 7, root + 11};
            default -> throw new IllegalArgumentException(s);
        };
    }
}
