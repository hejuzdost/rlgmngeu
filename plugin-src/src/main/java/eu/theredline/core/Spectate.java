package eu.theredline.core;

import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Predicate;

/**
 * Picking a minigame (compass or NPC) asks first: play, or watch a round that is running. Watchers fly in
 * spectator mode among the players, the game itself never counts them, and they go back to the lobby when
 * the round ends (or with /lobby).
 */
public final class Spectate {
    /** A game as the menu sees it. */
    private record Game(SideLook look, String name, Material icon, Predicate<Player> queued, Predicate<Player> playing, java.util.function.Consumer<Player> join) {}

    /** Watcher -> the game they watch. */
    private static final Map<UUID, Game> watching = new ConcurrentHashMap<>();

    private Spectate() {}

    private static Game game(String key) {
        RedlineCore pl = RedlineCore.get();
        return switch (key) {
            case "bw" -> new Game(SideLook.BEDWARS, "<yellow><bold>BedWars", Material.RED_BED, pl.bedwars()::inQueue, pl.bedwars()::isPlaying, Menus::bwMaps);
            case "pl" -> new Game(SideLook.PILLARS, "<light_purple><bold>Pillars", Material.BEDROCK, pl.pillars()::inQueue, pl.pillars()::isPlaying, p -> pl.pillars().join(p));
            case "spb" -> new Game(SideLook.SPEED, "<aqua><bold>Speed Builders", Material.SEA_LANTERN, pl.speedBuilders()::inQueue, pl.speedBuilders()::isPlaying, p -> pl.speedBuilders().join(p));
            case "bb" -> new Game(SideLook.BUILD, "<light_purple><bold>Build Battle", Material.BRICKS, pl.buildBattle()::inQueue, pl.buildBattle()::isPlaying, p -> pl.buildBattle().join(p));
            case "pg" -> new Game(SideLook.PARTY, "<gradient:#ff5fd2:#ffd36a><bold>Party Games", Material.CAKE, pl.partyGames()::inQueue, pl.partyGames()::isPlaying, p -> pl.partyGames().join(p));
            case "dis" -> new Game(SideLook.DISASTERS, "<dark_red><bold>Katastrofy", Material.TNT, pl.disasters()::inQueue, pl.disasters()::isPlaying, p -> pl.disasters().join(p));
            default -> new Game(SideLook.SPY, "<aqua><bold>Find the Spy", Material.SPYGLASS, pl.spy()::inQueue, pl.spy()::isPlaying, p -> pl.spy().join(p));
        };
    }

    /** Every round running now on the server: the game's name, its icon and one player in it (to follow). */
    public static List<Object[]> allRounds() {
        List<Object[]> out = new ArrayList<>();
        for (String key : new String[]{"bw", "pl", "spb", "bb", "pg", "spy"}) {
            Game g = game(key);
            for (Player p : runningRounds(g)) out.add(new Object[]{g.name(), g.icon(), p});
        }
        RedlineCore pl = RedlineCore.get();
        Set<World> seen = new HashSet<>();
        for (Player o : Bukkit.getOnlinePlayers()) {
            if (pl.disasters().isPlaying(o) && seen.add(o.getWorld())) out.add(new Object[]{"<dark_red><bold>Katastrofy", Material.TNT, o});
            if (pl.duels().fighting(o) && seen.add(o.getWorld())) out.add(new Object[]{"<red><bold>Duels", Material.DIAMOND_SWORD, o});
        }
        return out;
    }

    /** Somebody still playing a round in this world, or null (not Duels: many matches share one world). */
    static Player playingIn(World w) {
        for (String key : new String[]{"bw", "pl", "spb", "bb", "pg", "spy", "dis"}) {
            Game g = game(key);
            Player out = null;
            for (Player o : w.getPlayers()) if (g.playing().test(o)) {
                if (o.getGameMode() != GameMode.SPECTATOR) return o;
                out = o;
            }
            if (out != null) return out;
        }
        return null;
    }

    /** Worlds with a round of this game running right now (one per running copy). */
    private static List<Player> runningRounds(Game g) {
        List<Player> one = new ArrayList<>();
        Set<World> seen = new HashSet<>();
        for (Player o : Bukkit.getOnlinePlayers()) if (g.playing().test(o) && seen.add(o.getWorld())) one.add(o);
        return one;
    }

    /** The compass, left click: straight into the game (its mode or map first where there is a choice); whoever waits for it already leaves the queue. */
    static void play(Player p, String key) {
        p.closeInventory();
        if (game(key).queued().test(p)) leaveQueue(p, key);
        else game(key).join().accept(p);
    }

    /** The compass, right click: watch the biggest running round. */
    static void watch(Player p, String key) {
        p.closeInventory();
        watch(p, game(key));
    }

    /** Is a round of this game running? */
    static boolean running(String key) {
        return !runningRounds(game(key)).isEmpty();
    }

    static boolean queued(Player p, String key) {
        return game(key).queued().test(p);
    }

    static String name(String key) {
        return game(key).name();
    }

    /** How many players wait for a round of this game on all its servers. */
    static int waiting(String key) {
        RedlineCore pl = RedlineCore.get();
        return switch (key) {
            case "bw" -> pl.bedwars().waiting();
            case "pl" -> pl.pillars().waiting();
            case "spb" -> pl.speedBuilders().waiting();
            case "bb" -> pl.buildBattle().waiting();
            case "pg" -> pl.partyGames().waiting();
            default -> pl.spy().waiting();
        };
    }

    /** Compass / NPC: someone already waiting just leaves the queue as before, everyone else gets the choice. */
    public static void choose(Player p, String key) {
        Game g = game(key);
        if (g.queued().test(p)) {
            p.closeInventory();
            leaveQueue(p, key);
            return;
        }
        List<Player> rounds = runningRounds(g);
        Menu m = Menu.look(p, MenuLook.PLAY, "<dark_gray>" + g.name().replaceAll("<[^>]+>", "")).icons();
        m.card(0, 4, 2, Items.make(Material.LIME_DYE, Lang.t(p, "play.join"), Lang.lines(p, "play.join.lore")), e -> {
            Sfx.play(p, Sfx.CLICK, 0.5f, 1.2f);
            p.closeInventory();
            g.join().accept(p);
        });
        m.set(4, Items.make(g.icon(), g.name()));
        m.card(5, 4, 2, Items.make(rounds.isEmpty() ? Material.GRAY_DYE : Material.ENDER_EYE, Lang.t(p, "play.watch"),
                Lang.lines(p, rounds.isEmpty() ? "play.watch.none" : "play.watch.lore", rounds.size())), e -> {
            p.closeInventory();
            if (rounds.isEmpty()) {
                Lang.msg(p, "play.watch.nothing");
                return;
            }
            watch(p, g);
        });
        m.fill(Material.BLACK_STAINED_GLASS_PANE);
        p.openInventory(m.getInventory());
    }

    private static void leaveQueue(Player p, String key) {
        RedlineCore pl = RedlineCore.get();
        switch (key) {
            case "bw" -> pl.bedwars().leaveQueue(p);
            case "pl" -> pl.pillars().leaveQueue(p);
            case "bb" -> pl.buildBattle().leaveQueue(p);
            case "spb" -> pl.speedBuilders().leaveQueue(p);
            case "pg" -> pl.partyGames().leaveQueue(p);
            case "spy" -> pl.spy().leaveQueue(p);
            default -> {}
        }
    }

    private static void watch(Player p, Game g) {
        List<Player> rounds = runningRounds(g);
        if (rounds.isEmpty()) {
            Lang.msg(p, "play.watch.nothing");
            return;
        }
        // the round with the most players
        Player target = rounds.get(0);
        int best = -1;
        for (Player r : rounds) {
            int n = (int) r.getWorld().getPlayers().stream().filter(g.playing()).count();
            if (n > best) { best = n; target = r; }
        }
        watch(p, g, target);
    }

    /** The round {@code target} plays in (or watches). False when they are in none. */
    static boolean watch(Player p, Player target) {
        Game g = watching.get(target.getUniqueId());
        if (g == null) for (String key : new String[]{"bw", "pl", "spb", "bb", "pg", "spy", "dis"}) if (game(key).playing().test(target)) g = game(key);
        if (g == null) return false;
        watch(p, g, target);
        return true;
    }

    private static void watch(Player p, Game g, Player target) {
        RedlineCore pl = RedlineCore.get();
        pl.leaveQueues(p);
        pl.cosmetics().stopMorph(p);
        p.getInventory().clear();
        p.setGameMode(GameMode.SPECTATOR);
        p.teleport(target.getLocation().add(0, 2.5, 0));
        watching.put(p.getUniqueId(), g);
        pl.gameLobby().refreshVisibility();
        pl.lobby().refreshSidebar(p);
        p.showTitle(net.kyori.adventure.title.Title.title(Text.mm(g.name()), Text.mm(Lang.t(p, "play.watching.sub"))));
        Lang.msg(p, "play.watching", g.name());
    }

    public static boolean watching(Player p) {
        return watching.containsKey(p.getUniqueId());
    }

    /** Out of watching (to the lobby, to the winners' show). */
    static void forget(Player p) {
        watching.remove(p.getUniqueId());
    }

    /** The watcher's sidebar: the game's own ones are only for its players, so the lobby's stayed on the screen. */
    static void board(Player p) {
        Game g = watching.get(p.getUniqueId());
        if (g == null) return;
        List<String> l = new ArrayList<>();
        l.add(Lang.t(p, "play.sb.you"));
        String map = "";
        RedlineCore pl = RedlineCore.get();
        for (Games<?> all : List.of(pl.bedwars(), pl.pillars(), pl.speedBuilders(), pl.buildBattle(), pl.partyGames(), pl.spy(), pl.disasters()))
            for (Arena a : all.all()) if (p.getWorld().equals(a.world())) {
                map = a.mapName();
                l.add("@hourglass <gray>" + a.statusLine(p));
            }
        l.add(Lang.t(p, "play.sb.back"));
        Boards.gameBoard(p, g.look(), map, l);
    }

    /** Every 2 s: watchers whose round ended (or who left the game's world) go back to the lobby. */
    public static void start(RedlineCore pl) {
        Bukkit.getScheduler().runTaskTimer(pl, () -> watching.entrySet().removeIf(en -> {
            Player p = Bukkit.getPlayer(en.getKey());
            if (p == null) return true;
            if (p.getGameMode() != GameMode.SPECTATOR) return true; // /lobby or anything else took them out
            boolean running = p.getWorld().getPlayers().stream().anyMatch(en.getValue().playing());
            if (running) return false;
            pl.lobby().sendToLobby(p, true);
            Lang.msg(p, "play.watch.ended");
            return true;
        }), 40L, 40L);
    }
}
