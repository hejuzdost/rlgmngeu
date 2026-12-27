package eu.theredline.core;

import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitTask;

import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;

/**
 * A tournament in any minigame: staff pick the game and the number of rounds, players sign up with /turnaj for a
 * minute, then everybody plays the rounds together. A round played is worth 1 point, a win 3 more; most points at the
 * end takes the prizes. (Duels has its own knock-out tournament in {@link StaffTools}.)
 */
public final class Tournaments {
    private static final int SIGNUP_SECONDS = 60, WIN_POINTS = 3, PLAY_POINTS = 1, ROUND_LIMIT_SECONDS = 30 * 60, QUEUE_LIMIT_SECONDS = 10 * 60;
    private static final long[] PRIZES = {1000, 500, 250};

    /** A game that can be played: its key in {@link Victory}, its name, its icon. */
    public record Game(String key, String name, Material icon, Supplier<Games<? extends Arena>> games) {}

    private enum Stage { SIGNUP, STARTING, PLAYING, BETWEEN }

    private final RedlineCore plugin;
    private final BossBar bar = BossBar.bossBar(Component.empty(), 1f, BossBar.Color.YELLOW, BossBar.Overlay.PROGRESS);
    private Game game;
    private int rounds, round, timer;
    private Stage stage;
    /** Somebody has been seen playing this round (before that they may still be waiting for a free server). */
    private boolean begun;
    private BukkitTask task;
    private final Set<UUID> players = new LinkedHashSet<>(), wonThisRound = new HashSet<>();
    private final Map<UUID, Integer> points = new HashMap<>();

    public Tournaments(RedlineCore plugin) {
        this.plugin = plugin;
    }

    public List<Game> games() {
        return List.of(
                new Game("bw", "BedWars", Material.RED_BED, plugin::bedwars),
                new Game("pl", "Pillars", Material.BEDROCK, plugin::pillars),
                new Game("spb", "Speed Builders", Material.BRICKS, plugin::speedBuilders),
                new Game("bb", "Build Battle", Material.CRAFTING_TABLE, plugin::buildBattle),
                new Game("pg", "Party Games", Material.FIREWORK_ROCKET, plugin::partyGames),
                new Game("spy", "Find the Spy", Material.SPYGLASS, plugin::spy));
    }

    public boolean running() {
        return game != null;
    }

    public String gameName() {
        return game == null ? "" : game.name();
    }

    public int signedUp() {
        return players.size();
    }

    // ---------------------------------------------------------------- the start

    public void start(Player by, Game g, int howMany) {
        if (running()) return;
        game = g;
        rounds = howMany;
        round = 0;
        stage = Stage.SIGNUP;
        timer = SIGNUP_SECONDS;
        players.clear();
        points.clear();
        for (Player o : Bukkit.getOnlinePlayers()) {
            Lang.msg(o, "tour.announce", g.name(), howMany, SIGNUP_SECONDS, PRIZES[0], PRIZES[1], PRIZES[2]);
            Sfx.play(o, Sfx.ACHIEVEMENT, 0.8f, 1f);
            o.showBossBar(bar);
        }
        plugin.punishments().staff("tour.staff", l -> new Object[]{by.getName(), g.name()});
        plugin.discord().gameLog("🏆 **" + by.getName() + "** spustil turnaj, " + g.name() + ", kol: " + howMany);
        task = Bukkit.getScheduler().runTaskTimer(plugin, this::second, 20L, 20L);
    }

    public void cancel(Player by) {
        if (!running()) return;
        for (Player o : Bukkit.getOnlinePlayers()) Lang.msg(o, "tour.cancelled", Disguise.shown(by));
        close();
    }

    private void close() {
        if (task != null) task.cancel();
        task = null;
        game = null;
        stage = null;
        players.clear();
        points.clear();
        for (Player o : Bukkit.getOnlinePlayers()) o.hideBossBar(bar);
    }

    /** /turnaj: sign up or off while sign-up runs. */
    public void signUp(Player p) {
        if (stage != Stage.SIGNUP) {
            Lang.msg(p, "staff.tour.started");
            return;
        }
        if (players.remove(p.getUniqueId())) {
            Lang.msg(p, "staff.tour.left");
            return;
        }
        players.add(p.getUniqueId());
        Lang.msg(p, "staff.tour.joined", game.name(), players.size());
        Sfx.play(p, Sfx.LEVELUP, 0.7f, 1.4f);
    }

    // ---------------------------------------------------------------- the clock

    private void second() {
        if (!running()) return;
        timer--;
        switch (stage) {
            case SIGNUP -> {
                bar.name(Text.mm("<gold><bold>" + game.name() + "</bold> <gray>/turnaj · <white>" + players.size() + " <gray>· <white>" + timer + " s"));
                bar.progress(Math.max(0f, timer / (float) SIGNUP_SECONDS));
                for (Player o : Bukkit.getOnlinePlayers()) o.showBossBar(bar);
                if (timer == 30 || timer == 10) for (Player o : Bukkit.getOnlinePlayers())
                    if (!players.contains(o.getUniqueId())) Lang.msg(o, "staff.tour.reminder", game.name(), timer);
                if (timer > 0) return;
                players.removeIf(u -> Bukkit.getPlayer(u) == null);
                if (players.size() < 2) {
                    for (Player o : Bukkit.getOnlinePlayers()) Lang.msg(o, "staff.tour.few");
                    close();
                    return;
                }
                for (Player o : Bukkit.getOnlinePlayers()) o.hideBossBar(bar);
                nextRound();
            }
            case STARTING -> {
                // everyone had time to get into the queue: this round starts now, whoever else is waiting plays too
                if (timer > 0) return;
                for (Arena a : game.games().get().all()) if (a.open() && a.waiting() > 0) a.forceStart(Bukkit.getConsoleSender());
                stage = Stage.PLAYING;
                timer = ROUND_LIMIT_SECONDS;
            }
            case PLAYING -> {
                boolean playing = false, waiting = false;
                Games<? extends Arena> g = game.games().get();
                for (Player p : online()) {
                    playing |= g.isPlaying(p);
                    waiting |= g.inQueue(p);
                }
                if (playing) begun = true;
                // who queues again after the round (or their party does it for them) doesn't keep it going
                if (timer > 0 && (playing || !begun && waiting && timer > ROUND_LIMIT_SECONDS - QUEUE_LIMIT_SECONDS)) return;
                finishRound();
            }
            case BETWEEN -> {
                // the winners' show has to end before they can play again
                boolean waiting = false;
                for (Player p : online()) if (plugin.busy(p)) waiting = true;
                if (timer > 0 && (waiting || timer > 45)) return;
                if (round >= rounds) finish();
                else nextRound();
            }
        }
    }

    private List<Player> online() {
        List<Player> l = new ArrayList<>();
        for (UUID u : players) {
            Player p = Bukkit.getPlayer(u);
            if (p != null) l.add(p);
        }
        return l;
    }

    private void nextRound() {
        round++;
        wonThisRound.clear();
        begun = false;
        Games<? extends Arena> g = game.games().get();
        List<Player> in = new ArrayList<>();
        for (Player p : online()) {
            if (plugin.busy(p) || plugin.occupied(p)) {
                Lang.msg(p, "tour.busy");
                continue;
            }
            // the dead can't be teleported
            if (p.isDead()) p.spigot().respawn();
            plugin.leaveQueues(p);
            if (!plugin.lobby().isLobby(p.getWorld())) plugin.lobby().sendToLobby(p, true);
            g.join(p);
            if (g.inQueue(p) || g.isPlaying(p)) in.add(p);
            else Lang.msg(p, "tour.busy");
        }
        if (in.size() < 2) {
            for (Player p : in) plugin.leaveQueues(p);
            for (Player p : online()) Lang.msg(p, "tour.ended.few");
            // no round was played: nobody has won anything
            if (round == 1) close();
            else finish();
            return;
        }
        for (Player p : in) {
            Lang.msg(p, "tour.round", round, rounds, game.name());
            points.merge(p.getUniqueId(), PLAY_POINTS, Integer::sum);
        }
        stage = Stage.STARTING;
        timer = 5;
    }

    /** From {@link Victory}: a player won a round of a game. */
    void won(Player p, String key) {
        if (game == null || stage != Stage.PLAYING || !game.key().equals(key) || !players.contains(p.getUniqueId())) return;
        if (wonThisRound.add(p.getUniqueId())) points.merge(p.getUniqueId(), WIN_POINTS, Integer::sum);
    }

    private void finishRound() {
        List<UUID> table = table();
        for (Player o : online()) {
            Lang.msg(o, "tour.table", round, rounds);
            for (int i = 0; i < Math.min(5, table.size()); i++) Lang.msg(o, "tour.table.line", i + 1, name(table.get(i)), points.getOrDefault(table.get(i), 0));
        }
        stage = Stage.BETWEEN;
        timer = 60;
    }

    private List<UUID> table() {
        List<UUID> l = new ArrayList<>(points.keySet());
        l.sort((a, b) -> points.get(b) - points.get(a));
        return l;
    }

    private static String name(UUID u) {
        Player p = Bukkit.getPlayer(u);
        if (p != null) return Disguise.shown(p);
        var o = Bukkit.getOfflinePlayer(u);
        return o.getName() == null ? "?" : o.getName();
    }

    private void finish() {
        List<UUID> table = table();
        String first = table.isEmpty() ? "-" : name(table.get(0));
        String gameName = game.name();
        for (Player o : Bukkit.getOnlinePlayers()) {
            o.showTitle(Title.title(Text.mm(Lang.t(o, "staff.tour.won.title")), Text.mm(Lang.t(o, "tour.won.sub", first, gameName)),
                    Title.Times.times(Duration.ofMillis(300), Duration.ofSeconds(4), Duration.ofMillis(800))));
            Lang.msg(o, "tour.won", first, gameName, table.isEmpty() ? 0 : points.get(table.get(0)));
            Sfx.play(o, Sfx.ACHIEVEMENT, 1f, 1f);
        }
        for (int i = 0; i < Math.min(PRIZES.length, table.size()); i++) {
            UUID u = table.get(i);
            Player p = Bukkit.getPlayer(u);
            if (p != null) plugin.addCoins(p, PRIZES[i], Lang.t(p, "staff.tour.reason"));
            else {
                PlayerData d = plugin.dataStore().peek(u);
                if (d != null) d.coins += PRIZES[i];
                plugin.dataStore().markDirty();
            }
        }
        plugin.discord().gameLog("🏆 Turnaj " + gameName + " vyhrál **" + first + "**");
        close();
    }
}
