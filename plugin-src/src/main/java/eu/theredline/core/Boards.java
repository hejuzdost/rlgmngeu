package eu.theredline.core;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

/** What the board on the right says in the lobby, the worlds and the games (how a line is written: {@link Sidebar}). */
public final class Boards {
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("d. M. yyyy");
    /** The quiet colour of the second number: 5/12, best times, notes. */
    public static final String DIM = "<#8a8496>";

    private Boards() {}

    private static String today() {
        return LocalDate.now().format(DATE);
    }

    private static String online(Player p) {
        int online = Bukkit.getOnlinePlayers().size();
        return Lang.t(p, "sb.server", online, Motd.maxShown(online));
    }

    /** The last line: the address (now and then the date or the way to Discord instead) and the connection. */
    private static String foot(Player p) {
        int ms = p.getPing(), bars = ms < 80 ? 4 : ms < 150 ? 3 : ms < 250 ? 2 : 1;
        long turn = System.currentTimeMillis() / 5000 % 6;
        String left = turn == 2 ? "<gray>" + today() : turn == 5 ? Lang.t(p, "sb.discord") : "<#ff5a62>" + Text.SITE;
        return "~" + left + "\t{i:ping" + bars + "} " + (ms < 150 ? "<gray>" : ms < 250 ? "<yellow>" : "<red>") + ms;
    }

    /** Puts the board together: no two dividers in a row, none at the ends, the foot always fits. */
    private static void show(Player p, SideLook look, String under, List<String> lines) {
        List<String> l = new ArrayList<>();
        for (String s : lines) {
            boolean divider = s.isBlank();
            if (divider && (l.isEmpty() || l.getLast().isBlank())) continue;
            // the name of a group has a line of its own
            if (s.startsWith("#") && !l.isEmpty() && l.getLast().isBlank()) l.removeLast();
            l.add(s);
        }
        while (l.size() > SideArt.LINES - 2) l.removeLast();
        if (!l.isEmpty() && (l.getLast().isBlank() || l.getLast().startsWith("#"))) l.removeLast();
        l.add("");
        l.add(foot(p));
        Sidebar.show(p, look, under.replaceAll("<[^>]+>", ""), l);
    }

    // ---------------------------------------------------------------- the player

    private static String rank(RedlineCore pl, Player p) {
        Rank r = Rank.of(p);
        boolean badge = PackArt.hasBadge(r) && Sidebar.painted(p);
        return Lang.t(p, "sb.rank", badge ? "<white>" + (char) (PackArt.BADGE + r.ordinal()) + "</white>" : r.display(p));
    }

    /** Coins, the level with a bar to the next one, and a boost when one runs. */
    private static void purse(RedlineCore pl, Player p, List<String> l) {
        PlayerData d = pl.data(p);
        l.add(Lang.t(p, "sb.coins", Text.fmt(d.coins)));
        l.add(Lang.t(p, "sb.level", Levels.label(d), Math.round(Levels.progress(d) * 100)));
        double c = pl.coinMultiplier(p), x = pl.xpMultiplier(p);
        if (c > 1 || x > 1) l.add(Lang.t(p, "sb.boost", Boosts.times(c), Boosts.times(x)));
    }

    // ---------------------------------------------------------------- the places

    /** Waiting in the game lobby: already in the colours of the game that is about to start. */
    public static void waiting(RedlineCore pl, Player p) {
        Object game;
        String map, status;
        if (pl.bedwars().inQueue(p)) {
            game = pl.bedwars().first();
            map = pl.bedwars().mapName(p);
            status = pl.bedwars().lobbyStatus(p);
        } else if (pl.buildBattle().inQueue(p)) {
            game = pl.buildBattle().first();
            map = eu.theredline.core.bb.BbMap.NAME;
            status = pl.buildBattle().lobbyStatus(p);
        } else if (pl.pillars().inQueue(p)) {
            game = pl.pillars().first();
            map = pl.pillars().mapName(p);
            status = pl.pillars().lobbyStatus(p);
        } else if (pl.speedBuilders().inQueue(p)) {
            game = pl.speedBuilders().first();
            map = eu.theredline.core.spb.SpeedBuilders.NAME;
            status = pl.speedBuilders().lobbyStatus(p);
        } else if (pl.partyGames().inQueue(p)) {
            game = pl.partyGames().first();
            map = "Party Arena";
            status = pl.partyGames().lobbyStatus(p);
        } else {
            game = pl.spy().first();
            map = pl.spy().mapName(p);
            status = pl.spy().lobbyStatus(p);
        }
        List<String> l = new ArrayList<>();
        l.add(Lang.t(p, "sb.status", status));
        l.add(Lang.t(p, "sb.map", map));
        if (pl.spy().inQueue(p)) {
            var spy = pl.spy().of(p);
            if (spy != null) {
                int police = spy.policeChance(p);
                l.add(Lang.t(p, "sb.spy.police", police));
                l.add(Lang.t(p, "sb.spy.spy", 100 - police));
            }
        }
        l.add("");
        l.add(rank(pl, p));
        purse(pl, p, l);
        show(p, SideLook.of(game), Lang.t(p, "sb.gamelobby"), l);
    }

    /** The right sidebar for wherever the player is (BedWars and the others draw their own). */
    public static void refresh(RedlineCore pl, Player p) {
        if (Spectate.watching(p)) {
            Spectate.board(p);
            return;
        }
        org.bukkit.World w = p.getWorld();
        String n = w.getName();
        if (eu.theredline.core.bw.BwMap.isWorld(n) || n.startsWith("bb_") || eu.theredline.core.pl.Pillars.isWorld(n) || eu.theredline.core.spb.SpeedBuilders.isWorld(n) || n.equals(Duels.WORLD)) return;
        if (pl.bedwars().isPlaying(p) || pl.buildBattle().isPlaying(p) || pl.pillars().isPlaying(p) || pl.speedBuilders().isPlaying(p)) return;
        if (pl.survival().isSurvival(w)) survival(pl, p);
        else if (pl.skyblock().isSkyblock(w)) world(pl, p, SideLook.SKYBLOCK, pl.skyblock().place(p), pl.skyblock().board(p));
        else if (pl.tycoon().isTycoon(w)) show(p, SideLook.FACTORY, Lang.t(p, "rf.sb.place"), pl.tycoon().board(p));
        else if (pl.parkour().isCourseWorld(w)) world(pl, p, SideLook.PARKOUR, today(), pl.parkour().board(p));
        else if (PartyGames.isWorld(n)) {
            for (PartyGames a : pl.partyGames().all()) if (a.isArena(w)) show(p, SideLook.PARTY, "Party Arena", a.board(p));
        }
        else if (eu.theredline.core.spy.SpyGame.isWorld(n)) {
            for (eu.theredline.core.spy.SpyGame a : pl.spy().all()) if (a.isArena(w)) show(p, SideLook.SPY, a.mapName(), a.board(p));
        }
        else if (eu.theredline.core.dis.Disasters.isWorld(n)) show(p, SideLook.DISASTERS, pl.disasters().first().place(p), pl.disasters().first().board(p));
        else if (pl.afk().isJail(w)) show(p, SideLook.AFK, Lang.t(p, "afk.sb.place"), pl.afk().board(p));
        else if (pl.tower() != null && pl.tower().isTower(w)) {
            if (pl.tower().inRun(p)) show(p, SideLook.TOWER, pl.tower().place(p), pl.tower().runBoard(p));
            else world(pl, p, SideLook.TOWER, today(), pl.tower().spawnBoard(p));
        }
        else if (pl.lobby().isLobby(w)) {
            if (pl.gameLobby().inside(p.getLocation())) waiting(pl, p);
            else lobby(pl, p);
        }
    }

    /** A game's own board: its look, the map (or whatever the small text on the head says) and its lines, at most 13. */
    public static void gameBoard(Player p, SideLook look, String place, List<String> lines) {
        show(p, look, place, lines);
    }

    /** A world to stay in: its lines, then the player's coins and level. */
    private static void world(RedlineCore pl, Player p, SideLook look, String place, List<String> lines) {
        List<String> l = new ArrayList<>(lines.size() > 9 ? lines.subList(0, 9) : lines);
        l.add("");
        purse(pl, p, l);
        show(p, look, place, l);
    }

    public static void lobby(RedlineCore pl, Player p) {
        List<String> l = new ArrayList<>();
        l.add(rank(pl, p));
        purse(pl, p, l);
        l.add(Lang.t(p, "sb.h.games"));
        // a compact summary; the compass and the NPCs have the details
        int inGames = pl.bedwars().playingCount() + pl.buildBattle().playingCount()
                + pl.pillars().playingCount() + pl.speedBuilders().playingCount()
                + pl.partyGames().playingCount() + pl.disasters().playingCount() + pl.spy().playingCount();
        l.add(online(p));
        l.add(Lang.t(p, "sb.games.playing", inGames));
        l.add(Lang.t(p, "sb.games.survival", pl.survival().playingCount() + pl.skyblock().playingCount()));
        show(p, SideLook.LOBBY, Lang.t(p, "sb.lobby"), l);
    }

    public static void survival(RedlineCore pl, Player p) {
        PlayerData d = pl.data(p);
        List<String> l = new ArrayList<>();
        boolean bubble = pl.survival().isBubble(p.getWorld());
        purse(pl, p, l);
        if (bubble) {
            l.add(Lang.t(p, "sb.h.bubble"));
            l.addAll(pl.bubble().board(p));
        } else {
            l.add(Lang.t(p, "sb.h.jobs"));
            List<Jobs.Job> jobs = pl.jobs().jobsOf(p);
            if (jobs.isEmpty()) l.add(Lang.t(p, "sb.nojob"));
            for (Jobs.Job j : jobs) if (l.size() < 8) l.add("@pick " + j.display(Lang.of(p)) + "\t{bar:" + pl.jobs().percent(p, j) + ":#3ccb5a}" + pl.jobs().level(p, j));
        }
        l.add("");
        Claims.Claim c = pl.claims().at(p.getLocation());
        l.add(c == null ? Lang.t(p, "sb.wild") : Lang.t(p, "sb.claim", c.name(), c.name().length() + c.ownerName().length() > 19 ? "" : c.ownerName()));
        l.add(Lang.t(p, "sb.stats", d.survMobKills + d.survPlayerKills, d.survDeaths));
        l.add(Lang.t(p, "sb.played", (d.survMinutes / 60) + " h " + (d.survMinutes % 60) + " m"));
        show(p, bubble ? SideLook.BUBBLE : SideLook.SURVIVAL, bubble ? Lang.t(p, "bub.surv.plain") : "Survival #1", l);
    }
}
