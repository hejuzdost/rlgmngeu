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

    private static List<String> withOnline(Player p, List<String> lines) {
        RedlineCore pl = RedlineCore.get();
        String game = pl.gameLobby().serverName(p);
        int here = 0, all = 0;
        for (Player o : org.bukkit.Bukkit.getOnlinePlayers()) {
            if (o != p && pl.duty().isVanished(o)) continue;
            all++;
            if (game.equals(pl.gameLobby().serverName(o))) here++;
        }
        List<String> out = new java.util.ArrayList<>(lines);
        // the game shows at most 15 lines: a full board gives up an empty spacer line for the count, or goes without it
        if (out.size() >= 15) {
            int blank = -1;
            for (int i = out.size() - 2; i > 0; i--) if (out.get(i).isBlank()) { blank = i; break; }
            if (blank < 0) return lines;
            out.remove(blank);
        }
        int at = !out.isEmpty() && out.get(out.size() - 1).contains(Text.SITE) ? out.size() - 1 : out.size();
        if (out.size() >= 13) out.add(at, Lang.t(p, "sb.online.both", game, here, all));
        else {
            out.add(at, Lang.t(p, "sb.online.server", all));
            out.add(at, Lang.t(p, "sb.online.game", game, here));
        }
        return out;
    }

    public static void show(Player p, String title, List<String> lines) {
        boolean anim = ANIMATED.equals(title);
        if (anim) animated.add(p.getUniqueId());
        else animated.remove(p.getUniqueId());
        String t = anim ? frame() : title;
        // the game boards show how many play this game and how many are on the server (above the address line)
        if (!anim) lines = withOnline(p, lines);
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

    /** Called every 2 ticks: moves the shine on everyone's animated logo. */
    public static void animate() {
        tick++;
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
