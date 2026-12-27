package eu.theredline.core;

import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.IntFunction;

/**
 * Up to {@code max} servers (copies) of one minigame. Joining sends the player to the server that
 * hasn't started yet and has the most players waiting (ties: random), so rounds fill up quickly.
 * When every server is busy or full, the next one is opened - extra servers only exist once needed.
 */
public final class Games<T extends Arena> {
    private final RedlineCore plugin;
    private final String name;
    private final int max;
    private final IntFunction<T> factory;
    private final List<T> list = new ArrayList<>();

    public Games(RedlineCore plugin, String name, int max, IntFunction<T> factory) {
        this.plugin = plugin;
        this.name = name;
        this.max = Math.max(1, max);
        this.factory = factory;
    }

    public void start() {
        create();
        // every 5 s (spread out so the games don't all check at the same moment): a spare server ready in advance
        long first = 200L + ThreadLocalRandom.current().nextInt(100);
        Bukkit.getScheduler().runTaskTimer(plugin, this::keepSpare, first, 100L);
    }

    /**
     * Opening a server loads (and maybe builds) its maps, which takes a while: done when someone wants to play, they
     * waited for it. So the next one is opened ahead: as soon as no server can take a new player soon (every one is
     * playing, full, or starts within ten seconds), one more is made while nobody waits for it yet.
     */
    private void keepSpare() {
        if (list.size() >= max || Bukkit.getOnlinePlayers().isEmpty()) return;
        for (T a : list) {
            boolean takes = (a.open() || a.joinsLate()) && a.waiting() < a.capacity();
            int in = a.startsIn();
            if (takes && (in < 0 || in > 10)) return;
        }
        create();
    }

    private T create() {
        T a = factory.apply(list.size() + 1);
        Bukkit.getPluginManager().registerEvents(a, plugin);
        a.start();
        list.add(a);
        if (a.id() > 1) plugin.getLogger().info("Opened " + name + " server #" + a.id());
        return a;
    }

    public List<T> all() {
        return list;
    }

    public T first() {
        return list.get(0);
    }

    /** The server this player is queued for or playing on, or null. */
    public T of(Player p) {
        for (T a : list) if (a.inQueue(p) || a.isPlaying(p)) return a;
        return null;
    }

    /** The best server to join right now (without opening a new one); null if all are busy or full. */
    private T best() {
        return best(-1);
    }

    /** Same, for one mode (-1: any); an empty idle server of another mode switches over. */
    private T best(int mode) {
        List<T> top = new ArrayList<>();
        int most = -1;
        for (T a : list) {
            if (!(a.open() || a.joinsLate()) || a.waiting() >= a.capacity() || mode > 0 && a.mode() != mode) continue;
            if (a.waiting() > most) {
                most = a.waiting();
                top.clear();
            }
            if (a.waiting() == most) top.add(a);
        }
        if (top.isEmpty() && mode > 0) for (T a : list) if (a.open() && a.waiting() == 0 && a.mode(mode)) return a;
        return top.isEmpty() ? null : top.get(ThreadLocalRandom.current().nextInt(top.size()));
    }

    public void join(Player p) {
        join(p, -1);
    }

    /** Joins a server playing {@code mode} (players per team; -1 = whatever is open). */
    public void join(Player p, int mode) {
        // the lobby tour's camera would keep pulling them back out of the queue
        if (plugin.lobbyTutorial().playing(p)) return;
        T mine = of(p);
        if (mine != null && mode > 0 && mine.mode() != mode && mine.inQueue(p)) {
            mine.leaveQueue(p);
            mine = null;
        }
        if (mine != null) {
            mine.join(p); // "you're already queued"
            return;
        }
        T target = best(mode);
        if (target == null) {
            if (list.size() < max) {
                target = create();
                if (mode > 0) target.mode(mode);
            }
            else {
                // everything is running: wait for the server whose queue is shortest
                target = list.get(0);
                for (T a : list) if (a.waiting() < target.waiting()) target = a;
            }
        }
        target.join(p);
        plugin.parties().follow(p, target);
        if (list.size() > 1 && target.inQueue(p)) Lang.msg(p, "games.server", name, target.id());
    }

    /** Players waiting for a round on any server. */
    public int waiting() {
        int n = 0;
        for (T a : list) n += a.waiting();
        return n;
    }

    /** Players waiting for a round of this mode on any server. */
    public int waiting(int mode) {
        int n = 0;
        for (T a : list) if (a.open() && a.mode() == mode) n += a.waiting();
        return n;
    }

    public boolean inQueue(Player p) {
        for (T a : list) if (a.inQueue(p)) return true;
        return false;
    }

    public boolean isPlaying(Player p) {
        for (T a : list) if (a.isPlaying(p)) return true;
        return false;
    }

    public void leaveQueue(Player p) {
        for (T a : list) a.leaveQueue(p);
    }

    public void leaveGame(Player p) {
        T a = of(p);
        if (a != null) a.leaveGame(p);
    }

    /** Admins: start the server with the most players waiting. */
    public void forceStart(CommandSender s) {
        T target = null;
        for (T a : list) if (a.open() && a.waiting() > 0 && (target == null || a.waiting() > target.waiting())) target = a;
        (target == null ? first() : target).forceStart(s);
    }

    /** Admins: stop the admin's own game, else every running one. */
    public void forceStop(CommandSender s) {
        if (s instanceof Player p && of(p) != null) {
            of(p).forceStop(s);
            return;
        }
        boolean any = false;
        for (T a : list) if (!a.open()) { a.forceStop(s); any = true; }
        if (!any) first().forceStop(s);
    }

    public void shutdown() {
        for (T a : list) {
            try {
                a.shutdown();
            } catch (RuntimeException ex) {
                RedlineCore.get().getLogger().log(java.util.logging.Level.WARNING, "A game server could not be shut down cleanly", ex);
            }
        }
    }

    public int playingCount() {
        int n = 0;
        for (T a : list) n += a.playingCount();
        return n;
    }

    /** The viewer's own server, else a summary of all of them. */
    public String statusLine(Player viewer) {
        T mine = viewer == null ? null : of(viewer);
        if (mine != null || list.size() == 1) return (mine != null ? mine : first()).statusLine(viewer);
        int running = 0, waiting = 0;
        for (T a : list) {
            if (!a.open()) running++;
            waiting += a.waiting();
        }
        return Lang.t(viewer, "games.status", running, waiting, list.size());
    }

    public String lobbyStatus(Player viewer) {
        T mine = of(viewer);
        return (mine != null ? mine : first()).lobbyStatus(viewer);
    }

    /** The map the viewer is about to play (or is playing). */
    public String mapName(Player viewer) {
        T mine = viewer == null ? null : of(viewer);
        if (mine == null) mine = best();
        return (mine != null ? mine : first()).mapName();
    }

    public World world() {
        return first().world();
    }
}
