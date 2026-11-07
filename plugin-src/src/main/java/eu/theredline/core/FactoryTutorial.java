package eu.theredline.core;

import net.kyori.adventure.title.Title;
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
            new Shot(true, new double[]{0, 32, 80}, new double[]{0, 24, 30}, new double[]{0, 4, -60}, 120),
            // over the town's roofs down onto the street in front of the gate
            new Shot(false, new double[]{30, 26, 110}, new double[]{48, 9, 103}, new double[]{48, 6, 95}, 110),
            new Shot(false, new double[]{30, 8, 52}, new double[]{19, 5, 49}, new double[]{15, 1, 43}, 110),
            new Shot(false, new double[]{16, 5, 47}, new double[]{74, 5, 47}, new double[]{45, 2, 39}, 130),
            // the vault and its gold pad, from inside the hall (they used to end in the wall)
            new Shot(false, new double[]{74, 7, 57}, new double[]{80, 5, 56}, new double[]{84.5, 2, 49}, 110),
            new Shot(false, new double[]{78, 4.5, 58}, new double[]{82, 3.2, 57}, new double[]{85, 1, 54}, 100),
            // along the pads in front of the hall, on the pavement
            new Shot(false, new double[]{48, 7, 71}, new double[]{74, 7, 70}, new double[]{68, 1, 65}, 110),
            new Shot(false, new double[]{48, 64, 140}, new double[]{48, 56, 60}, new double[]{48, 0, 40}, 130),
            new Shot(true, new double[]{-26, 12, 58}, new double[]{26, 10, 58}, new double[]{0, 2, 36}, 120),
            new Shot(false, new double[]{48, 6, 78}, new double[]{48, 2.6, 92.5}, new double[]{48, 2, 50}, 110));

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

    /** The tutorial: its shots with the tut titles. */
    void start(Player p) {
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
        running.put(p.getUniqueId(), run);
        run.task = Bukkit.getScheduler().runTaskTimer(ty.plugin, () -> {
            if (!p.isOnline() || !ty.isTycoon(p.getWorld())) {
                stop(p, false);
                return;
            }
            int t = tick[0]++, sum = 0, i = 0;
            while (i < shots.size() && t >= sum + shots.get(i).ticks()) sum += shots.get(i++).ticks();
            if (i >= shots.size()) {
                stop(p, true);
                return;
            }
            Shot sh = shots.get(i);
            boolean cut = i != shot[0];
            if (cut) {
                shot[0] = i;
                String[] c = captions.get(Math.min(i, captions.size() - 1));
                p.showTitle(Title.title(Text.mm(c[0]), Text.mm(c[1]),
                        Title.Times.times(Duration.ofMillis(400), Duration.ofMillis(sh.ticks() * 50L - 900), Duration.ofMillis(400))));
                p.playSound(p.getLocation(), i == 0 ? Sound.BLOCK_NOTE_BLOCK_CHIME : Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 0.5f, 1.2f + i * 0.05f);
            }
            double f = (t - sum) / (double) sh.ticks();
            f = f * f * (3 - 2 * f);
            Location a = at(s, sh, sh.from()), b = at(s, sh, sh.to());
            Location cam = a.clone().add(b.clone().subtract(a).toVector().multiply(f));
            rig.frame(p, facing(cam, at(s, sh, sh.look())), cut);
            if (t % 20 == 0) p.sendActionBar(Text.mm(Lang.t(p, "rf.tut.skip")));
        }, 1L, 1L);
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
            if (run.tutorial) {
                p.showTitle(Title.title(Text.mm(Lang.t(p, "rf.tut.end.title")), Text.mm(Lang.t(p, "rf.tut.end.sub")),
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
