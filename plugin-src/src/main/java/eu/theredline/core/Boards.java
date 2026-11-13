package eu.theredline.core;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

/** The sidebar contents for the lobby and survival (minigames draw their own). */
public final class Boards {
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd.MM.yyyy");

    private Boards() {}

    private static String arrow() {
        return "<dark_gray>▸ ";
    }

    private static String ping(Player p) {
        int ms = p.getPing();
        return (ms < 80 ? "<green>" : ms < 150 ? "<yellow>" : "<red>") + ms + "ms";
    }

    private static String server(Player p) {
        return Lang.t(p, "sb.server", Bukkit.getOnlinePlayers().size(), Motd.maxShown(Bukkit.getOnlinePlayers().size()), ping(p));
    }

    /** Minigame boards show no player counts, just the ping. */
    private static String pingLine(Player p) {
        return Lang.t(p, "sb.ping", ping(p));
    }

    /** "Boost: coins x3 · XP x2" when anything multiplies the player's rewards right now. */
    private static void boostLine(RedlineCore pl, Player p, List<String> l) {
        double c = pl.coinMultiplier(p), x = pl.xpMultiplier(p);
        if (c <= 1 && x <= 1) return;
        l.add(arrow() + Lang.t(p, "sb.boost", Boosts.times(c), Boosts.times(x)));
    }

    public static void waiting(RedlineCore pl, Player p) {
        PlayerData d = pl.data(p);
        boolean ttt = pl.ttt().inQueue(p), bw = pl.bedwars().inQueue(p), bb = pl.buildBattle().inQueue(p), pi = pl.pillars().inQueue(p), sp = pl.speedBuilders().inQueue(p), pg = pl.partyGames().inQueue(p), sy = pl.spy().inQueue(p);
        List<String> l = new ArrayList<>();
        l.add("<gray>" + LocalDate.now().format(DATE) + " <dark_gray>" + Lang.t(p, "sb.gamelobby"));
        l.add("");
        l.add(Lang.t(p, "sb.h.profile"));
        l.add(arrow() + Lang.t(p, "sb.rank", Rank.of(p).display(p)));
        l.add(arrow() + Lang.t(p, "sb.coins", Text.fmt(d.coins)));
        l.add(arrow() + Lang.t(p, "sb.level", Levels.label(d), Math.round(Levels.progress(d) * 100)));
        boostLine(pl, p, l);
        l.add(" ");
        l.add(Lang.t(p, "sb.h.game"));
        l.add(arrow() + Lang.t(p, "sb.game", ttt ? "<red>Murder Mystery" : bw ? "<yellow>BedWars" : bb ? "<light_purple>Build Battle" : pi ? "<light_purple>Pillars" : sp ? "<aqua>Speed Builders" : pg ? "<gold>Party Games" : sy ? "<aqua>Find the Spy" : "<light_purple>Block Party"));
        l.add(arrow() + Lang.t(p, "sb.map", ttt ? pl.ttt().mapName(p) : bw ? pl.bedwars().mapName(p) : bb ? eu.theredline.core.bb.BbMap.NAME : pi ? pl.pillars().mapName(p) : sp ? eu.theredline.core.spb.SpeedBuilders.NAME : pg ? "Party Arena" : sy ? pl.spy().mapName(p) : pl.blockParty().mapName(p)));
        l.add(arrow() + Lang.t(p, "sb.status", ttt ? pl.ttt().lobbyStatus(p) : bw ? pl.bedwars().lobbyStatus(p) : bb ? pl.buildBattle().lobbyStatus(p) : pi ? pl.pillars().lobbyStatus(p) : sp ? pl.speedBuilders().lobbyStatus(p) : pg ? pl.partyGames().lobbyStatus(p) : sy ? pl.spy().lobbyStatus(p) : pl.blockParty().lobbyStatus(p)));
        if (ttt) {
            var game = pl.ttt().of(p);
            if (game != null) {
                l.add(arrow() + Lang.t(p, "sb.ttt.killer", game.roleChance(p, eu.theredline.core.ttt.TTT.Role.KILLER)));
                l.add(arrow() + Lang.t(p, "sb.ttt.detective", game.roleChance(p, eu.theredline.core.ttt.TTT.Role.DETECTIVE)));
            }
        }
        if (sy) {
            var game = pl.spy().of(p);
            if (game != null) {
                int police = game.policeChance(p);
                l.add(arrow() + Lang.t(p, "sb.spy.police", police));
                l.add(arrow() + Lang.t(p, "sb.spy.spy", 100 - police));
            }
        }
        if (!((ttt || sy) && l.size() >= 13)) l.add("  ");
        else if (l.size() >= 14) l.remove(" ");
        l.add(pingLine(p));
        l.add("<red>" + Text.SITE);
        Sidebar.show(p, Sidebar.ANIMATED, l);
    }

    /** The right sidebar for wherever the player is (TTT and BedWars draw their own). */
    public static void refresh(RedlineCore pl, Player p) {
        org.bukkit.World w = p.getWorld();
        String n = w.getName();
        if (n.startsWith("ttt_") || eu.theredline.core.bw.BwMap.isWorld(n) || n.startsWith("bb_") || eu.theredline.core.pl.Pillars.isWorld(n) || eu.theredline.core.spb.SpeedBuilders.isWorld(n) || n.equals(Duels.WORLD)) return;
        if (pl.ttt().isPlaying(p) || pl.bedwars().isPlaying(p) || pl.buildBattle().isPlaying(p) || pl.pillars().isPlaying(p) || pl.speedBuilders().isPlaying(p)) return;
        if (pl.survival().isSurvival(w)) survival(pl, p);
        else if (pl.skyblock().isSkyblock(w)) section(pl, p, "Skyblock", "<aqua><bold>☁ SKYBLOCK", pl.skyblock().board(p));
        else if (pl.tycoon().isTycoon(w)) section(pl, p, "Factory", "<red><bold>⚙ REDLINE FACTORY", pl.tycoon().board(p));
        else if (pl.casino().isCasino(w)) section(pl, p, "Casino", "<gold><bold>♦ CASINO", casinoLines(pl, p));
        else if (pl.parkour().isCourseWorld(w)) section(pl, p, "Parkour", "<green><bold>⛰ PARKOUR", pl.parkour().board(p));
        else if (PartyGames.isWorld(w.getName())) {
            for (PartyGames a : pl.partyGames().all()) if (a.isArena(w)) game(p, "Party Games", "<gold><bold>★ PARTY GAMES", a.board(p));
        }
        else if (eu.theredline.core.spy.SpyGame.isWorld(w.getName())) {
            for (eu.theredline.core.spy.SpyGame a : pl.spy().all()) if (a.isArena(w)) game(p, "Find the Spy", "<aqua><bold>✦ FIND THE SPY", a.board(p));
        }
        else if (eu.theredline.core.dis.Disasters.isWorld(w.getName())) {
            game(p, "Katastrofy", "<dark_red><bold>☄ KATASTROFY", pl.disasters().first().board(p));
        }
        else if (pl.afk().isJail(w)) game(p, "AFK", "<gray><bold>⛓ AFK", pl.afk().board(p));
        else if (BlockParty.isWorld(w.getName())) {
            for (BlockParty a : pl.blockParty().all()) if (a.isArena(w)) game(p, "Block Party", "<light_purple><bold>♫ BLOCK PARTY", a.board(p));
        }
        else if (pl.lobby().isLobby(w)) {
            if (pl.gameLobby().inside(p.getLocation())) waiting(pl, p);
            else lobby(pl, p);
        }
    }

    private static List<String> casinoLines(RedlineCore pl, Player p) {
        boolean free = pl.data(p).casinoSpinDay != LocalDate.now().toEpochDay();
        List<String> l = new ArrayList<>();
        l.add(Lang.t(p, "sb.casino.wheel", Lang.t(p, free ? "sb.casino.ready" : "sb.casino.used")));
        l.add(Lang.t(p, "sb.casino.jackpot", Text.fmt(pl.casino().jackpot())));
        l.add(Lang.t(p, "sb.casino.games"));
        return l;
    }

    /**
     * The one look of every game's sidebar, the same in all of them: the date and the place, the game's own lines
     * (at most ten), the ping and the address; the title is the game's name in its colour with its sign.
     */
    public static void gameBoard(Player p, String place, String title, List<String> lines) {
        game(p, place, title, lines);
    }

    /** A game's own sidebar (no profile, so the standings fit): the game's lines, the ping and the address. */
    private static void game(Player p, String place, String title, List<String> lines) {
        List<String> l = new ArrayList<>();
        l.add("<gray>" + LocalDate.now().format(DATE) + " <dark_gray>" + place);
        l.add("");
        for (String s : lines) if (l.size() < 12) l.add(s);
        l.add("  ");
        l.add(pingLine(p));
        l.add("<red>" + Text.SITE);
        Sidebar.show(p, title, l);
    }

    /** Profile on top, then a section of lines for the current place, then the ping. */
    private static void section(RedlineCore pl, Player p, String place, String header, List<String> lines) {
        PlayerData d = pl.data(p);
        List<String> l = new ArrayList<>();
        l.add("<gray>" + LocalDate.now().format(DATE) + " <dark_gray>" + place);
        l.add("");
        l.add(Lang.t(p, "sb.h.profile"));
        l.add(arrow() + Lang.t(p, "sb.rank", Rank.of(p).display(p)));
        l.add(arrow() + Lang.t(p, "sb.coins", Text.fmt(d.coins)));
        l.add(arrow() + Lang.t(p, "sb.level", Levels.label(d), Math.round(Levels.progress(d) * 100)));
        boostLine(pl, p, l);
        l.add(" ");
        l.add(header);
        for (String s : lines) if (l.size() < 12) l.add(arrow() + s);
        l.add("  ");
        l.add(pingLine(p));
        l.add("<red>" + Text.SITE);
        Sidebar.show(p, Sidebar.ANIMATED, l);
    }

    public static void lobby(RedlineCore pl, Player p) {
        PlayerData d = pl.data(p);
        List<String> l = new ArrayList<>();
        l.add("<gray>" + LocalDate.now().format(DATE) + " <dark_gray>" + Lang.t(p, "sb.lobby"));
        l.add("");
        l.add(Lang.t(p, "sb.h.profile"));
        l.add(arrow() + Lang.t(p, "sb.rank", Rank.of(p).display(p)));
        l.add(arrow() + Lang.t(p, "sb.coins", Text.fmt(d.coins)));
        l.add(arrow() + Lang.t(p, "sb.level", Levels.label(d), Math.round(Levels.progress(d) * 100)));
        boostLine(pl, p, l);
        l.add(" ");
        l.add(Lang.t(p, "sb.h.games"));
        // a compact summary (a sidebar shows at most 15 lines); the compass and the NPCs have the details
        int inGames = pl.ttt().playingCount() + pl.bedwars().playingCount() + pl.buildBattle().playingCount()
                + pl.pillars().playingCount() + pl.speedBuilders().playingCount() + pl.blockParty().playingCount()
                + pl.partyGames().playingCount() + pl.disasters().playingCount() + pl.spy().playingCount();
        l.add(arrow() + Lang.t(p, "sb.games.playing", inGames));
        l.add(arrow() + Lang.t(p, "sb.games.survival", pl.survival().playingCount() + pl.skyblock().playingCount()));
        l.add("  ");
        l.add(server(p));
        l.add("<red>" + Text.SITE);
        Sidebar.show(p, Sidebar.ANIMATED, l);
    }

    public static void survival(RedlineCore pl, Player p) {
        PlayerData d = pl.data(p);
        List<String> l = new ArrayList<>();
        boolean bubble = pl.survival().isBubble(p.getWorld());
        l.add("<gray>" + LocalDate.now().format(DATE) + " <dark_gray>" + (bubble ? Lang.t(p, "bub.surv.plain") : "Survival #1"));
        l.add("");
        l.add(Lang.t(p, "sb.h.profile"));
        l.add(arrow() + Lang.t(p, "sb.rank", Rank.of(p).display(p)));
        l.add(arrow() + Lang.t(p, "sb.coins", Text.fmt(d.coins)));
        l.add(arrow() + Lang.t(p, "sb.level", Levels.label(d), Math.round(Levels.progress(d) * 100)));
        boostLine(pl, p, l);
        l.add(" ");
        if (bubble) {
            l.add(Lang.t(p, "sb.h.bubble"));
            l.add(arrow() + pl.bubble().status(p));
            l.add(arrow() + pl.bubble().moodLine(p));
            l.add(arrow() + "<gray>" + pl.bubble().goal(p));
        } else {
        l.add(Lang.t(p, "sb.h.jobs"));
        List<Jobs.Job> jobs = pl.jobs().jobsOf(p);
        if (jobs.isEmpty()) l.add(arrow() + Lang.t(p, "sb.nojob"));
        for (Jobs.Job j : jobs) l.add(arrow() + j.display(Lang.of(p)) + " <white>" + pl.jobs().level(p, j) + " " + pl.jobs().bar(p, j));
        }
        l.add("  ");
        Claims.Claim c = pl.claims().at(p.getLocation());
        l.add(arrow() + (c == null ? Lang.t(p, "claim.leave") : "<green>" + c.name() + " <dark_gray>(" + c.ownerName() + ")"));
        l.add(arrow() + Lang.t(p, "sb.stats", d.survMobKills + d.survPlayerKills, d.survDeaths, (d.survMinutes / 60) + "h " + (d.survMinutes % 60) + "m"));
        l.add("   ");
        l.add(pingLine(p));
        l.add("<red>" + Text.SITE);
        Sidebar.show(p, Sidebar.ANIMATED, l);
    }
}
