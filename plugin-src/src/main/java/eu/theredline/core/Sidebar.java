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
    /** Every other board's title as the game gave it: a shine of its own colour runs over it too. */
    private static final java.util.Map<UUID, String> titles = new ConcurrentHashMap<>();
    private static final java.util.Map<String, String> NAMED = java.util.Map.ofEntries(
            java.util.Map.entry("red", "#ff5555"), java.util.Map.entry("dark_red", "#c81e1e"), java.util.Map.entry("gold", "#ffaa00"),
            java.util.Map.entry("yellow", "#ffff55"), java.util.Map.entry("green", "#55ff55"), java.util.Map.entry("dark_green", "#1fa01f"),
            java.util.Map.entry("aqua", "#55ffff"), java.util.Map.entry("dark_aqua", "#1fb0b0"), java.util.Map.entry("blue", "#5f6bff"),
            java.util.Map.entry("dark_blue", "#2a3ad0"), java.util.Map.entry("light_purple", "#ff55ff"), java.util.Map.entry("dark_purple", "#b030b0"),
            java.util.Map.entry("white", "#ffffff"), java.util.Map.entry("gray", "#aaaaaa"), java.util.Map.entry("dark_gray", "#6a6a6a"));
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

    /** The colour a title starts with (a named colour, a #hex, or the first colour of a gradient); null = none. */
    private static String colourOf(String title) {
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("<(?:gradient:|color:)?(#[0-9a-fA-F]{6}|[a-z_]+)[:>]").matcher(title);
        while (m.find()) {
            String c = m.group(1);
            if (c.startsWith("#")) return c;
            if (NAMED.containsKey(c)) return NAMED.get(c);
        }
        return null;
    }

    /** A colour mixed towards white. */
    private static String light(String hex) {
        int c = Integer.parseInt(hex.substring(1), 16);
        int r = (c >> 16) & 255, g = (c >> 8) & 255, b = c & 255;
        r += (255 - r) * 3 / 4; g += (255 - g) * 3 / 4; b += (255 - b) * 3 / 4;
        return String.format("#%02x%02x%02x", r, g, b);
    }

    /** A game's title with a light shine moving over it in its own colour (as is when it has a font or no colour). */
    private static String shine(String title) {
        String c = title.contains("<font:") ? null : colourOf(title);
        if (c == null) return title;
        String plain = net.kyori.adventure.text.minimessage.MiniMessage.miniMessage().stripTags(title);
        double phase = (tick % 50) / 25.0 - 1;
        return (title.contains("<bold>") ? "<bold>" : "") + "<gradient:" + c + ":" + light(c) + ":" + c + ":" + String.format(Locale.ROOT, "%.2f", phase) + ">"
                + net.kyori.adventure.text.minimessage.MiniMessage.miniMessage().escapeTags(plain) + "</gradient>";
    }

    public static void show(Player p, String title, List<String> lines) {
        boolean anim = ANIMATED.equals(title);
        if (anim) {
            animated.add(p.getUniqueId());
            titles.remove(p.getUniqueId());
        } else {
            animated.remove(p.getUniqueId());
            titles.put(p.getUniqueId(), title);
        }
        String t = anim ? frame() : shine(title);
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

    /** Called every 2 ticks: moves the shine on everyone's logo and on every game's title. */
    public static void animate() {
        tick++;
        for (var en : titles.entrySet()) {
            Player p = Bukkit.getPlayer(en.getKey());
            if (p == null) {
                titles.remove(en.getKey());
                continue;
            }
            Objective o = p.getScoreboard().getObjective("rl");
            if (o != null) o.displayName(Text.mm(shine(en.getValue())));
        }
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
