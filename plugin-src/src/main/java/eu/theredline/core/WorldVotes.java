package eu.theredline.core;

import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerQuitEvent;

import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Votes for the day and clear weather in survival and skyblock: at dusk the players of the world are asked
 * whether they want the day, when it starts raining whether they want it clear. 30 seconds, clickable in chat
 * (or /hlasovat ano|ne), a boss bar counts down; more yes than no votes wins, more than half of the world
 * voting yes ends it at once. One night vote per night, one weather vote per rain.
 */
public final class WorldVotes implements Listener {
    private enum Kind { DAY, CLEAR }

    private static final int SECONDS = 30;

    private final RedlineCore plugin;
    /** World name -> the vote running there. */
    private final Map<String, Vote> votes = new HashMap<>();
    /** The last day a night vote was held, and whether the current rain had its vote, per world. */
    private final Map<String, Long> nightAsked = new HashMap<>();
    private final Set<String> rainAsked = new HashSet<>();

    private final class Vote {
        final Kind kind;
        final World world;
        final Set<UUID> yes = new HashSet<>(), no = new HashSet<>();
        final Map<Lang.Language, BossBar> bars = new EnumMap<>(Lang.Language.class);
        int left = SECONDS;

        Vote(Kind kind, World world) {
            this.kind = kind;
            this.world = world;
            for (Lang.Language l : Lang.Language.values())
                bars.put(l, BossBar.bossBar(Component.empty(), 1f, kind == Kind.DAY ? BossBar.Color.YELLOW : BossBar.Color.BLUE, BossBar.Overlay.PROGRESS));
        }

        String key() {
            return kind == Kind.DAY ? "wvote.day" : "wvote.clear";
        }
    }

    public WorldVotes(RedlineCore plugin) {
        this.plugin = plugin;
    }

    public void start() {
        Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 40L, 20L);
    }

    private List<World> worlds() {
        return java.util.stream.Stream.of(Survival.WORLD, Survival.B_WORLD, Skyblock.WORLD).map(Bukkit::getWorld).filter(java.util.Objects::nonNull).toList();
    }

    private void tick() {
        for (World w : worlds()) {
            Vote v = votes.get(w.getName());
            if (v != null) {
                run(v);
                continue;
            }
            if (w.getPlayers().isEmpty()) continue;
            long t = w.getTime(), day = w.getFullTime() / 24000;
            if (!w.hasStorm()) rainAsked.remove(w.getName());
            // dusk: the sun is setting
            if (t >= 12300 && t < 13500 && !Long.valueOf(day).equals(nightAsked.get(w.getName()))) {
                nightAsked.put(w.getName(), day);
                open(new Vote(Kind.DAY, w));
            } else if (w.hasStorm() && rainAsked.add(w.getName())) {
                open(new Vote(Kind.CLEAR, w));
            }
        }
    }

    private void open(Vote v) {
        votes.put(v.world.getName(), v);
        for (Player p : v.world.getPlayers()) {
            Lang.msg(p, v.key() + ".ask");
            p.sendMessage(Text.mm(Lang.t(p, "wvote.buttons")));
            p.showBossBar(v.bars.get(Lang.of(p)));
            Sfx.play(p, Sfx.NOTIFY, 0.7f, 1f);
        }
        bars(v);
    }

    private void bars(Vote v) {
        v.bars.forEach((l, bar) -> {
            bar.name(Text.mm(Lang.t(l, v.key() + ".bar", v.yes.size(), v.no.size(), v.left)));
            bar.progress(Math.max(0f, Math.min(1f, v.left / (float) SECONDS)));
        });
        // whoever came into the world meanwhile sees it too
        for (Player p : v.world.getPlayers()) p.showBossBar(v.bars.get(Lang.of(p)));
    }

    private void run(Vote v) {
        // the night was slept away / the rain stopped by itself
        boolean over = v.kind == Kind.DAY ? v.world.getTime() < 12000 || v.world.getTime() > 23000 : !v.world.hasStorm();
        if (over) {
            close(v, null);
            return;
        }
        v.left--;
        int players = v.world.getPlayers().size();
        if (v.left <= 0 || v.yes.size() * 2 > players || v.no.size() * 2 >= players && players > 0) {
            close(v, v.yes.size() > v.no.size());
            return;
        }
        bars(v);
    }

    /** Ends a vote: passed = true / false, null = no longer needed (nothing is said). */
    private void close(Vote v, Boolean passed) {
        votes.remove(v.world.getName());
        for (Player p : Bukkit.getOnlinePlayers()) v.bars.values().forEach(p::hideBossBar);
        if (passed == null) return;
        if (passed) {
            if (v.kind == Kind.DAY) v.world.setTime(1000);
            else {
                v.world.setStorm(false);
                v.world.setThundering(false);
                v.world.setClearWeatherDuration(20 * 60 * (10 + (int) (Math.random() * 10)));
            }
        }
        for (Player p : v.world.getPlayers()) {
            Lang.msg(p, v.key() + (passed ? ".yes" : ".no"), v.yes.size(), v.no.size());
            Sfx.play(p, passed ? Sfx.CONFIRM : Sfx.ERROR, 0.6f, 1f);
        }
    }

    /** /hlasovat ano|ne */
    public void command(Player p, String[] args) {
        Vote v = votes.get(p.getWorld().getName());
        if (v == null) {
            Lang.msg(p, "wvote.none");
            return;
        }
        String a = args.length == 0 ? "" : args[0].toLowerCase();
        boolean yes;
        if (a.equals("ano") || a.equals("yes") || a.equals("y") || a.equals("a")) yes = true;
        else if (a.equals("ne") || a.equals("no") || a.equals("n")) yes = false;
        else {
            Lang.msg(p, "wvote.usage");
            return;
        }
        UUID u = p.getUniqueId();
        boolean changed = (yes ? v.no : v.yes).remove(u);
        if (!(yes ? v.yes : v.no).add(u) && !changed) {
            Lang.msg(p, "wvote.already");
            return;
        }
        for (Player o : v.world.getPlayers()) Lang.msg(o, yes ? "wvote.voted.yes" : "wvote.voted.no", Disguise.shown(p));
        Sfx.play(p, Sfx.CLICK, 0.6f, 1.2f);
        bars(v);
    }

    @EventHandler
    public void onWorld(PlayerChangedWorldEvent e) {
        Vote v = votes.get(e.getFrom().getName());
        if (v == null) return;
        v.bars.values().forEach(e.getPlayer()::hideBossBar);
        v.yes.remove(e.getPlayer().getUniqueId());
        v.no.remove(e.getPlayer().getUniqueId());
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        for (Vote v : votes.values()) {
            v.yes.remove(e.getPlayer().getUniqueId());
            v.no.remove(e.getPlayer().getUniqueId());
        }
    }
}
