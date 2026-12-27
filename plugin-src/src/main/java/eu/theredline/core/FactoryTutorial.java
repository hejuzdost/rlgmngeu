package eu.theredline.core;

import net.kyori.adventure.title.Title;
import net.kyori.adventure.title.TitlePart;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerToggleSneakEvent;
import org.bukkit.scheduler.BukkitTask;

import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Redline Factory's cinematics: the player (a spectator for the time) is carried by the camera over the plaza
 * and their own factory, shot after shot, while titles explain things. The camera moves the player every tick,
 * so nothing can get stuck on an entity. Used for the tutorial (plays by itself on the first visit; the guide
 * robot by each gate plays it again) and for the story's chapter intros. Sneaking skips.
 */
final class FactoryTutorial implements Listener {
    /** One camera move: from, to and the point looked at (plot-local, or district-local for the plaza), and how long. */
    record Shot(boolean plaza, double[] from, double[] to, double[] look, int ticks) {}

    private static final List<Shot> SHOTS = List.of(
            new Shot(true, new double[]{34, 34, 74}, new double[]{12, 24, 30}, new double[]{0, 4, -60}, 90),
            // down along the street to the gate (lower than the town's roofs, in front of them)
            new Shot(false, new double[]{24, 16, 102}, new double[]{48, 9, 103}, new double[]{48, 6, 95}, 80),
            new Shot(false, new double[]{30, 8, 52}, new double[]{19, 5, 49}, new double[]{15, 1, 43}, 90),
            new Shot(false, new double[]{16, 5, 47}, new double[]{74, 5, 47}, new double[]{45, 2, 39}, 90),
            // the vault and its gold pad, from inside the hall (it used to end in the wall)
            new Shot(false, new double[]{74, 7, 57}, new double[]{81, 3.6, 57}, new double[]{84.5, 1.5, 52}, 90),
            // the cash machine by the gate
            new Shot(false, new double[]{51, 5, 84}, new double[]{47, 3, 87}, new double[]{41, 2, 89}, 90),
            // the whole plot from above: all the room to build on, the neighbours' finished factories around
            new Shot(false, new double[]{48, 50, 130}, new double[]{48, 40, 88}, new double[]{48, 0, 45}, 95),
            // the turbo's button at the head of the belt
            new Shot(false, new double[]{20, 5, 50}, new double[]{15, 3.4, 47}, new double[]{11.5, 1.8, 42}, 95));

    /** The widest subtitle and how long one page of it stays: a longer text goes on the next page. */
    static final int WIDE = 226, PAGE = 50;

    private final Tycoon ty;
    private final Map<UUID, Run> running = new HashMap<>();
    private final CameraRig rig = new CameraRig();

    private static final class Run {
        BukkitTask task;
        boolean tutorial;
        Location back;
        Runnable done;
    }

    FactoryTutorial(Tycoon ty) {
        this.ty = ty;
    }

    boolean playing(Player p) {
        return running.containsKey(p.getUniqueId());
    }

    private Location at(Tycoon.Site s, Shot shot, double[] v) {
        if (shot.plaza()) return new Location(ty.world, s.district * Tycoon.DISTRICT + v[0] + 0.5, Tycoon.Y + v[1], v[2] + 0.5);
        return new Location(ty.world, s.ox() + v[0], Tycoon.Y + v[1], s.oz() + v[2]);
    }

    private static Location facing(Location from, Location to) {
        Location l = from.clone();
        l.setDirection(to.toVector().subtract(from.toVector()));
        return l;
    }

    /** May this player go and watch a film now? Not out of a fight, a car, a chase or with stolen money: nobody can touch them meanwhile. */
    boolean calm(Player p) {
        Tycoon.Profile o = ty.profile(p.getUniqueId());
        Tycoon.Site s = ty.sites.get(p.getUniqueId());
        return s != null && s.active && !p.isDead() && !ty.combat.fighting(p) && !ty.raiders.active(s) && !ty.cars.driving(p) && o.hot < 1 && !ty.police.wanted(o);
    }

    /** The tutorial: its shots with the tut titles. */
    void start(Player p) {
        if (ty.profile(p.getUniqueId()).tutorial && !calm(p)) {
            Lang.msg(p, "rf.film.notnow");
            return;
        }
        List<String[]> captions = new ArrayList<>();
        for (int i = 0; i < SHOTS.size(); i++) captions.add(new String[]{Lang.t(p, "rf.tut." + (i + 1) + ".title"), Lang.t(p, "rf.tut." + (i + 1) + ".sub")});
        play(p, SHOTS, captions, true, null);
    }

    /** A cinematic: shots with a title and subtitle each; {@code done} runs at the end (also when skipped). */
    void film(Player p, List<Shot> shots, List<String[]> captions, Runnable done) {
        play(p, shots, captions, false, done);
    }

    private void play(Player p, List<Shot> shots, List<String[]> captions, boolean tutorial, Runnable done) {
        if (playing(p) || !ty.isTycoon(p.getWorld())) return;
        Tycoon.Site s = ty.sites.get(p.getUniqueId());
        if (s == null) return;
        ty.cars.park(p);
        Run run = new Run();
        run.tutorial = tutorial;
        run.back = p.getLocation();
        run.done = done;
        p.closeInventory();
        p.setGameMode(GameMode.SPECTATOR);
        p.playSound(p.getLocation(), Sound.BLOCK_BEACON_ACTIVATE, 0.7f, 1.3f);
        int[] tick = {0};
        int[] shot = {-1};
        // the texts in pages that fit the screen; a shot lasts until its last page is read
        List<List<String>> pages = new ArrayList<>();
        int[] length = new int[shots.size()];
        for (int n = 0; n < length.length; n++) {
            pages.add(pages(captions.get(Math.min(n, captions.size() - 1))[1]));
            length[n] = Math.max(shots.get(n).ticks(), pages.get(n).size() * PAGE + 10);
        }
        running.put(p.getUniqueId(), run);
        run.task = Bukkit.getScheduler().runTaskTimer(ty.plugin, () -> {
            if (!p.isOnline() || !ty.isTycoon(p.getWorld())) {
                stop(p, false);
                return;
            }
            int t = tick[0]++, sum = 0, i = 0;
            while (i < shots.size() && t >= sum + length[i]) sum += length[i++];
            if (i >= shots.size()) {
                stop(p, true);
                return;
            }
            Shot sh = shots.get(i);
            boolean cut = i != shot[0];
            if (cut) {
                shot[0] = i;
                String[] c = captions.get(Math.min(i, captions.size() - 1));
                p.showTitle(Title.title(Text.mm(c[0]), Text.mm(pages.get(i).getFirst()),
                        Title.Times.times(Duration.ofMillis(300), Duration.ofMillis(length[i] * 50L - 600), Duration.ofMillis(300))));
                p.playSound(p.getLocation(), i == 0 ? Sound.BLOCK_NOTE_BLOCK_CHIME : Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 0.5f, 1.2f + i * 0.05f);
            }
            // the next page of the subtitle, the title stays
            int each = length[i] / pages.get(i).size(), k = t - sum;
            if (k > 0 && k % each == 0 && k / each < pages.get(i).size()) p.sendTitlePart(TitlePart.SUBTITLE, Text.mm(pages.get(i).get(k / each)));
            double f = k / (double) length[i];
            f = f * f * (3 - 2 * f);
            Location a = at(s, sh, sh.from()), b = at(s, sh, sh.to());
            Location cam = a.clone().add(b.clone().subtract(a).toVector().multiply(f));
            // a little low: the texts are in the middle of the screen, what is shown stands above them
            Location look = at(s, sh, sh.look());
            look.subtract(0, cam.distance(look) * LOW, 0);
            rig.frame(p, facing(cam, look), cut);
            if (t % 20 == 0) p.sendActionBar(Text.mm(Lang.t(p, "rf.tut.skip")));
        }, 1L, 1L);
    }

    /** How much lower than its subject the camera aims (per block of distance). */
    static final double LOW = 0.13;

    /** A text (with its colour in front) cut into pages no wider than the screen at the biggest GUI scale; a new line starts a page. */
    static List<String> pages(String text) {
        List<String> out = new ArrayList<>();
        for (String part : text.split("\n")) {
            int at = 0;
            while (at < part.length() && part.charAt(at) == '<' && part.indexOf('>', at) > 0) at = part.indexOf('>', at) + 1;
            String color = part.substring(0, at), words = part.substring(at);
            // as few pages as possible, about equally long
            int n = Math.max(1, (width(words) + WIDE - 1) / WIDE);
            List<String> cut;
            do cut = wrap(words, Math.min(WIDE, width(words) / n + 24)); while (cut.size() > n++ && n < 9);
            for (String c : cut) out.add(color + c);
        }
        return out;
    }

    private static List<String> wrap(String words, int max) {
        List<String> out = new ArrayList<>();
        StringBuilder line = new StringBuilder();
        for (String w : words.split(" ")) {
            if (!line.isEmpty() && width(line + " " + w) > max) {
                out.add(line.toString());
                line.setLength(0);
            }
            if (!line.isEmpty()) line.append(' ');
            line.append(w);
        }
        out.add(line.toString());
        return out;
    }

    /** The width of a text without tags in the game's font. */
    static int width(String s) {
        int w = 0;
        for (char c : java.text.Normalizer.normalize(s, java.text.Normalizer.Form.NFD).toCharArray()) {
            if (Character.getType(c) == Character.NON_SPACING_MARK) continue;
            w += switch (c) {
                case 'i', '.', ',', ':', '!', '\'', '|', ';' -> 2;
                case 'l' -> 3;
                case 'I', 't', ' ', '[', ']' -> 4;
                case 'f', 'k', '(', ')' -> 5;
                default -> 6;
            };
        }
        return w;
    }

    /** The end (or a skip): the tutorial puts you at your gate, a chapter intro back where you were. */
    void stop(Player p, boolean finished) {
        Run run = running.remove(p.getUniqueId());
        if (run == null) return;
        run.task.cancel();
        rig.release(p);
        if (p.isOnline()) {
            p.setGameMode(GameMode.ADVENTURE);
            Tycoon.Site s = ty.sites.get(p.getUniqueId());
            if (ty.isTycoon(p.getWorld())) {
                if (run.tutorial && s != null) p.teleport(ty.gate(s));
                else if (!run.tutorial) p.teleport(run.back);
            }
            // a skipped film's text would stay on the screen till the end of its shot
            if (!run.tutorial) p.clearTitle();
            if (run.tutorial) {
                // the first machine only for those who don't have it yet (veterans watch it again)
                p.showTitle(Title.title(Text.mm(Lang.t(p, "rf.tut.end.title")), Text.mm(s != null && s.owner.bought.isEmpty() ? Lang.t(p, "rf.tut.end.sub") : ""),
                        Title.Times.times(Duration.ofMillis(200), Duration.ofSeconds(2), Duration.ofMillis(500))));
                Sfx.play(p, Sfx.ACHIEVEMENT, 0.6f, 1.3f);
                if (!finished) Lang.msg(p, "rf.tut.skipped");
            }
        }
        if (run.tutorial) {
            Tycoon.Profile o = ty.profiles.get(p.getUniqueId());
            if (o != null && !o.tutorial) {
                o.tutorial = true;
                ty.dirty();
            }
        }
        if (run.done != null && p.isOnline()) run.done.run();
    }

    /** Shift skips. */
    @EventHandler
    public void onSneak(PlayerToggleSneakEvent e) {
        if (e.isSneaking() && playing(e.getPlayer())) stop(e.getPlayer(), false);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        stop(e.getPlayer(), false);
    }

    @EventHandler
    public void onWorld(PlayerChangedWorldEvent e) {
        if (playing(e.getPlayer())) stop(e.getPlayer(), false);
    }
}
