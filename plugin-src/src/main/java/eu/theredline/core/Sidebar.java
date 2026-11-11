package eu.theredline.core;

import io.papermc.paper.scoreboard.numbers.NumberFormat;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.scoreboard.Criteria;
import org.bukkit.scoreboard.DisplaySlot;
import org.bukkit.scoreboard.Objective;
import org.bukkit.scoreboard.Score;
import org.bukkit.scoreboard.Scoreboard;

import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** Per-player scoreboard with a sidebar made of hidden-number lines. */
public final class Sidebar {
    /** Pass as the title to get the animated RLGMNG.eu logo. */
    public static final String ANIMATED = "\u0000animated";
    private static final Set<UUID> animated = ConcurrentHashMap.newKeySet();
    private static long tick;

    private Sidebar() {}

    public static Scoreboard board(Player p) {
        Scoreboard main = Bukkit.getScoreboardManager().getMainScoreboard();
        if (p.getScoreboard() == main) {
            Scoreboard sb = Bukkit.getScoreboardManager().getNewScoreboard();
            p.setScoreboard(sb);
            return sb;
        }
        return p.getScoreboard();
    }

    /** A white shine sweeping over the red logo. */
    private static String frame() {
        double phase = (tick % 50) / 25.0 - 1;
        return "<gradient:#ff1f1f:#ffd0d0:#ff1f1f:" + String.format(Locale.ROOT, "%.2f", phase) + ">" + PackIcons.title("RLGMNG") + "</gradient><gray>.eu";
    }

    public static void show(Player p, String title, List<String> lines) {
        boolean anim = ANIMATED.equals(title);
        if (anim) animated.add(p.getUniqueId());
        else animated.remove(p.getUniqueId());
        String t = anim ? frame() : title;
        Scoreboard sb = board(p);
        Objective o = sb.getObjective("rl");
        if (o == null) {
            o = sb.registerNewObjective("rl", Criteria.DUMMY, Text.mm(t));
            o.setDisplaySlot(DisplaySlot.SIDEBAR);
            o.numberFormat(NumberFormat.blank());
        } else {
            o.displayName(Text.mm(t));
        }
        for (int i = 0; i < lines.size(); i++) {
            Score s = o.getScore("l" + i);
            s.setScore(lines.size() - i);
            s.customName(Text.mm(lines.get(i)));
        }
        // clear every line the previous board had beyond this one (boards differ in length)
        for (String e : new java.util.ArrayList<>(sb.getEntries()))
            if (e.startsWith("l") && e.length() <= 3 && e.substring(1).chars().allMatch(Character::isDigit) && Integer.parseInt(e.substring(1)) >= lines.size()) sb.resetScores(e);
    }

    /**
     * Every 2 s: each player's ping as a number in the tab list, in place of the four signal bars
     * (a score in the player-list slot replaces them).
     */
    private static void tabPing() {
        var online = new java.util.ArrayList<Player>(Bukkit.getOnlinePlayers());
        java.util.Map<String, Integer> ms = new java.util.HashMap<>();
        java.util.Map<String, NumberFormat> shown = new java.util.HashMap<>();
        for (Player t : online) {
            int ping = t.getPing();
            ms.put(t.getName(), ping);
            shown.put(t.getName(), NumberFormat.fixed(Text.mm((ping < 80 ? "<green>" : ping < 150 ? "<yellow>" : "<red>") + ping + "ms")));
        }
        for (Player v : online) {
            Scoreboard sb = board(v);
            Objective o = sb.getObjective("ping");
            if (o == null) {
                o = sb.registerNewObjective("ping", Criteria.DUMMY, Text.mm("Ping"));
                o.setDisplaySlot(DisplaySlot.PLAYER_LIST);
            }
            for (var e : ms.entrySet()) {
                Score s = o.getScore(e.getKey());
                s.setScore(e.getValue());
                s.numberFormat(shown.get(e.getKey()));
            }
            // whoever left goes from the list
            for (String e : new java.util.ArrayList<>(sb.getEntries()))
                if (!ms.containsKey(e) && o.getScore(e).isScoreSet()) o.getScore(e).resetScore();
        }
    }

    /** Called every 2 ticks: moves the shine on everyone's animated logo. */
    public static void animate() {
        tick++;
        if (tick % 20 == 0) tabPing();
        String t = frame();
        for (UUID u : animated) {
            Player p = Bukkit.getPlayer(u);
            if (p == null) {
                animated.remove(u);
                continue;
            }
            Objective o = p.getScoreboard().getObjective("rl");
            if (o != null) o.displayName(Text.mm(t));
        }
    }
}
