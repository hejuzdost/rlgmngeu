package eu.theredline.core;

import org.bukkit.World;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.event.Listener;

/** One running copy ("server") of a minigame. {@link Games} keeps several and sends players to the best one. */
public interface Arena extends Listener {
    /** Seconds from enough players in the queue to the start (a full queue starts in ten). */
    int WAIT = 40;

    void start();
    void shutdown();

    /** 1 for the first server, 2-5 for the extra ones. */
    int id();

    boolean inQueue(Player p);
    boolean isPlaying(Player p);
    void join(Player p);
    void leaveQueue(Player p);
    void leaveGame(Player p);
    void forceStart(CommandSender s);
    void forceStop(CommandSender s);

    String statusLine(Player viewer);
    String lobbyStatus(Player viewer);
    String mapName();
    int playingCount();

    /** Players waiting in this server's queue. */
    int waiting();
    /** True while no round is running (new players play the next round right away). */
    boolean open();

    /** A running round that still takes newcomers (they watch, then play from the next part of it). */
    default boolean joinsLate() { return false; }
    /** Seconds until the round starts (counting down), else -1. */
    default int startsIn() { return -1; }

    /** How many players one round can take. */
    int capacity();

    World world();

    // ---- modes and map voting (games without them keep the defaults)

    /** Players per team (1 = solo). */
    default int mode() { return 1; }

    /** Switches the mode; only works while nobody is waiting and no round runs. */
    default boolean mode(int teamSize) { return teamSize == mode(); }

    default String[] mapNames() { return new String[0]; }

    default org.bukkit.Material[] mapIcons() { return new org.bukkit.Material[0]; }

    default MapVote votes() { return null; }

    /** The players whose votes count (the queue). */
    default java.util.Collection<java.util.UUID> voters() { return java.util.List.of(); }

    default java.util.List<Player> queuedPlayers() {
        java.util.List<Player> l = new java.util.ArrayList<>();
        for (java.util.UUID u : voters()) { Player p = org.bukkit.Bukkit.getPlayer(u); if (p != null) l.add(p); }
        return l;
    }
}
