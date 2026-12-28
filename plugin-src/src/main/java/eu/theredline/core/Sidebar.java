package eu.theredline.core;

import io.papermc.paper.scoreboard.numbers.NumberFormat;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TextComponent;
import net.kyori.adventure.text.format.ShadowColor;
import net.kyori.adventure.text.format.Style;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.scoreboard.Criteria;
import org.bukkit.scoreboard.DisplaySlot;
import org.bukkit.scoreboard.Objective;
import org.bukkit.scoreboard.Score;
import org.bukkit.scoreboard.Scoreboard;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * The board on the right: a painted panel ({@link SideArt}) with the game's name and picture on its head and lines with a
 * little picture, a label on the left and its value on the right. {@link Boards} says what is on it.
 *
 * <pre>
 * "@clock Čas\t&lt;yellow&gt;5:30"   picture ({@link SideIcons}), label, value (lined up on the right)
 * "@eye Koukáš jako divák"       a line without a value: normal letters
 * "@book Najdi 3 diamanty\t"     the same in the small capitals of the labels
 * "@top1 ~Terka\t24"             normal letters on the left although there is a value: names of players
 * "#Práce"                       the name of a group with a thin line after it
 * ""                             a thin line between two groups
 * {bar:43:#ff5555}               a bar, 43 % full        {i:coin}  a picture inside the text
 * </pre>
 * Who doesn't have the resource pack gets the same lines as plain text.
 */
public final class Sidebar {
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

    /** Whether this player sees the painted board (has the resource pack). */
    static boolean painted(Player p) {
        ResourcePack pack = RedlineCore.get().pack();
        return pack != null && pack.hasPack(p);
    }

    /** What a player has on the board now: only what differs is sent again. */
    private static final class Shown {
        Scoreboard board;
        boolean pack;
        SideLook look;
        String title, under;
        List<String> lines = List.of();
        int glow = -1;
    }

    private static final Map<UUID, Shown> shown = new HashMap<>();

    // ---------------------------------------------------------------- one line

    private static final Key WORDS = Key.key(SideArt.WORDS), TOP = Key.key(SideArt.TOP);
    private static final TextColor LABEL = TextColor.color(0xBDB7C9), TEXT = TextColor.color(0xF2F0F6), WHITE = TextColor.color(0xFFFFFF);
    /** The right side of the panel stays empty for this much, and there is at least so much room between left and right. */
    private static final int MARGIN = 3, BETWEEN = 5, BAR = 28;

    private static Component words(String s) {
        return Component.text().color(TEXT).append(Text.mm(s)).build();
    }

    /** The same in the small capitals of the labels. */
    private static Component label(String s, TextColor colour) {
        return small(Component.text().color(colour).append(Text.mm(s)).build());
    }

    private static Component small(Component c) {
        List<Component> kids = new ArrayList<>();
        for (Component k : c.children()) kids.add(small(k));
        return (c instanceof TextComponent t ? t.content(SideArt.small(t.content())) : c).children(kids);
    }

    private static Component move(int by) {
        return Component.text(SideArt.move(by));
    }

    /**
     * Line {@code i} of {@code n} ready to send: its strip of the panel, then everything on it. It is always exactly as wide
     * as the board and in one piece, so it looks the same whatever a client draws first and whether it shows numbers or not.
     */
    static Component line(String s, SideLook look, int i, int n) {
        Component in = inside(s, look);
        return Component.text().font(WORDS).color(WHITE).shadowColor(ShadowColor.none())
                .append(Text.mm(SideArt.strip(look, i, n)), in, move(SideArt.WIDTH - width(in))).build();
    }

    private static Component inside(String s, SideLook look) {
        // these are hard to read on the dark panel
        s = s.replace("dark_gray>", "#8a8496>").replace("<blue>", "<#7f93ff>").replace("</blue>", "</#7f93ff>").replace("<dark_red>", "<#ff5a62>");
        if (s.isBlank()) return Component.text(SideArt.rule());
        if (s.charAt(0) == '#') {
            Component label = label(s.substring(1), TextColor.color(look.colour));
            int left = SideArt.WIDTH - 4 - width(label) - 3;
            if (left < 4) return label;
            return Component.text().append(label, Component.text(SideArt.move(3) + SideArt.line(left)).color(TextColor.color(CompassArt.mix(look.colour, 0x17151C, 0.62) & 0xFFFFFF))).build();
        }
        Component pic = Component.empty();
        if (s.charAt(0) == '@') {
            int e = s.indexOf(' ');
            String icon = SideArt.icon(s.substring(1, e < 0 ? s.length() : e));
            if (icon != null) pic = Component.text(icon + SideArt.move(2)).color(WHITE);
            s = e < 0 ? "" : s.substring(e + 1);
        }
        s = tokens(s, true);
        int room = SideArt.WIDTH - MARGIN - width(pic), tab = s.indexOf('\t');
        if (tab < 0) return Component.text().append(pic, fit(words(s.startsWith("~") ? s.substring(1) : s), room)).build();
        String l = s.substring(0, tab), r = s.substring(tab + 1);
        Component left = l.startsWith("~") ? words(l.substring(1)) : label(l, LABEL);
        if (r.isEmpty()) return Component.text().append(pic, fit(left, room)).build();
        Component right = words(r);
        room -= BETWEEN;
        int a = width(left), b = width(right);
        if (a + b > room) {
            // the longer side gives way
            if (b > a) right = fit(right, Math.max(room / 2, room - a));
            left = fit(left, room - width(right));
        }
        return Component.text().append(pic, left, move(room + BETWEEN - width(left) - width(right)), right).build();
    }

    /** The words in curly brackets that stand for pictures. */
    private static String tokens(String s, boolean pack) {
        if (s.indexOf('{') < 0) return s;
        StringBuilder out = new StringBuilder();
        for (int at = 0; at < s.length(); ) {
            int a = s.indexOf('{', at), b = a < 0 ? -1 : s.indexOf('}', a);
            if (b < 0) return out.append(s, at, s.length()).toString();
            out.append(s, at, a);
            String[] t = s.substring(a + 1, b).split(":");
            if (t[0].equals("i") && t.length == 2 && SideArt.icon(t[1]) != null) {
                if (pack) out.append("<white>").append(SideArt.icon(t[1])).append("</white>");
            } else if (t[0].equals("i") && t.length == 3 && SideArt.icon(t[1]) != null) {
                out.append("<").append(t[2]).append(">").append(pack ? SideArt.icon(t[1]) : "■").append("</").append(t[2]).append(">");
            } else if (t[0].equals("bar") && t.length == 3) {
                int pct = Math.max(0, Math.min(100, Integer.parseInt(t[1])));
                int full = (int) Math.round(BAR * pct / 100.0);
                if (pct > 0 && full == 0) full = 1;
                if (pack) out.append("<").append(t[2]).append(">").append(SideArt.bar(full)).append("</").append(t[2]).append("><#4a4456>").append(SideArt.bar(BAR - full)).append("</#4a4456>").append(SideArt.move(3));
                else out.append("<dark_gray>").append(pct).append(" % </dark_gray>");
            } else out.append(s, a, b + 1);
            at = b + 1;
        }
        return out.toString();
    }

    // ---------------------------------------------------------------- measuring and shortening

    static int width(Component c) {
        return width(c, SideArt.WORDS, false);
    }

    private static int width(Component c, String font, boolean bold) {
        if (c.font() != null) font = c.font().asString();
        TextDecoration.State b = c.decoration(TextDecoration.BOLD);
        if (b != TextDecoration.State.NOT_SET) bold = b == TextDecoration.State.TRUE;
        int w = 0;
        if (c instanceof TextComponent t && !t.content().isEmpty()) {
            w = SideArt.width(font, t.content());
            if (bold) w += t.content().codePointCount(0, t.content().length());
        }
        for (Component k : c.children()) w += width(k, font, bold);
        return w;
    }

    /** The same text, cut with "…" when it takes more than {@code room}. */
    private static Component fit(Component c, int room) {
        return fit(c, room, SideArt.WORDS, "…");
    }

    private static Component fit(Component c, int room, String font, String dots) {
        if (width(c, font, false) <= room) return c;
        TextComponent.Builder out = Component.text();
        int[] left = {room - SideArt.width(font, dots)};
        cut(c, Style.empty(), font, left, out);
        return out.append(Component.text(dots).color(LABEL)).build();
    }

    private static void cut(Component c, Style above, String font, int[] left, TextComponent.Builder out) {
        Style s = above.merge(c.style());
        if (left[0] >= 0 && c instanceof TextComponent t && !t.content().isEmpty()) {
            int bold = s.decoration(TextDecoration.BOLD) == TextDecoration.State.TRUE ? 1 : 0;
            StringBuilder kept = new StringBuilder();
            for (int cp : t.content().codePoints().toArray()) {
                left[0] -= SideArt.width(font, cp) + bold;
                if (left[0] < 0) break;
                kept.appendCodePoint(cp);
            }
            out.append(Component.text(kept.toString(), s));
        }
        for (Component k : c.children()) if (left[0] >= 0) cut(k, s, font, left, out);
    }

    // ---------------------------------------------------------------- the head

    /** The shine runs over the name in this many steps, then it rests. */
    private static final int STEPS = 14, REST = 56;
    private static long tick;

    private static int glow() {
        int at = (int) (tick % (STEPS + REST));
        return at < STEPS ? at : -1;
    }

    /** The board's title: the head with the game's name and the small text under it, exactly as wide as the board. */
    static Component head(SideLook look, String title, String under, int glow) {
        TextComponent.Builder b = Component.text().font(TOP).color(WHITE).shadowColor(ShadowColor.none());
        int x = 23, n = title.length();
        b.append(Text.mm(SideArt.head(look)), move(x));
        // where the middle of the shine is, in letters
        double at = glow < 0 ? -99 : (glow + 0.5) / STEPS * (n + 4) - 2;
        StringBuilder run = new StringBuilder();
        TextColor last = null;
        for (int i = 0; i < n; i++) {
            double near = Math.max(0, 1 - Math.abs(i - at) / 2.2);
            TextColor c = TextColor.color(CompassArt.mix(CompassArt.mix(look.colour, 0xFFFFFF, 0.55), 0xFFFFFF, near) & 0xFFFFFF);
            if (last != null && !c.equals(last)) {
                b.append(Component.text(run.toString()).color(last));
                run.setLength(0);
            }
            run.append(title.charAt(i));
            last = c;
        }
        if (last != null) b.append(Component.text(run.toString()).color(last));
        Component small = fit(Component.text(SideArt.under(under)).color(TextColor.color(0xEDE9F2)), SideArt.WIDTH - x - 2, SideArt.TOP, SideArt.under("..."));
        b.append(move(-SideArt.width(SideArt.TOP, title)), small);
        return b.append(move(SideArt.WIDTH - x - width(small, SideArt.TOP, false))).build();
    }

    // ---------------------------------------------------------------- showing it

    /**
     * @param under the small text on the head: the map, the place
     * @param lines at most 15, written as described above
     */
    public static void show(Player p, SideLook look, String under, List<String> lines) {
        if (lines.size() > SideArt.LINES) lines = lines.subList(0, SideArt.LINES);
        boolean pack = painted(p);
        Scoreboard sb = board(p);
        Shown s = shown.computeIfAbsent(p.getUniqueId(), k -> new Shown());
        Objective o = sb.getObjective("rl");
        if (o == null) {
            o = sb.registerNewObjective("rl", Criteria.DUMMY, Component.empty());
            o.setDisplaySlot(DisplaySlot.SIDEBAR);
            o.numberFormat(NumberFormat.blank());
            s.board = null;
        }
        String title = look.title(Lang.of(p));
        boolean fresh = s.board != sb || s.pack != pack || s.look != look, head = fresh || !title.equals(s.title) || !under.equals(s.under);
        int n = lines.size(), was = s.board == sb ? s.lines.size() : 0;
        if (head) {
            s.glow = glow();
            o.displayName(pack ? head(look, title, under, s.glow) : Text.mm(look.tag() + "<bold>" + title));
        }
        List<String> old = s.lines;
        s.board = sb;
        s.pack = pack;
        s.look = look;
        s.title = title;
        s.under = under;
        s.lines = new ArrayList<>(lines);
        for (int i = 0; i < n; i++) {
            if (!fresh && was == n && lines.get(i).equals(old.get(i))) continue;
            Score c = o.getScore("l" + i);
            if (c.getScore() != n - i || !c.isScoreSet()) c.setScore(n - i);
            c.customName(pack ? line(lines.get(i), look, i, n) : plain(lines.get(i), look));
        }
        if (s.board == sb && was == n && !fresh) return;
        // clear every line the previous board had beyond this one (boards differ in length)
        for (String e : new ArrayList<>(sb.getEntries()))
            if (e.startsWith("l") && e.length() <= 3 && e.substring(1).chars().allMatch(Character::isDigit) && e.length() > 1 && Integer.parseInt(e.substring(1)) >= n) sb.resetScores(e);
    }

    /** A line for those without the pack. */
    static Component plain(String s, SideLook look) {
        if (s.isBlank()) return Component.empty();
        if (s.charAt(0) == '#') return Text.mm(look.tag() + "<bold>" + s.substring(1));
        if (s.charAt(0) == '@') s = s.indexOf(' ') < 0 ? "" : s.substring(s.indexOf(' ') + 1);
        s = tokens(s, false);
        if (s.startsWith("~")) s = "<white>" + s.substring(1);
        if (s.endsWith("\t")) s = s.substring(0, s.length() - 1);
        int tab = s.indexOf('\t');
        return Text.mm(tab < 0 ? s : "<gray>" + s.substring(0, tab) + (tab == 0 ? "" : ": ") + "<white>" + s.substring(tab + 1));
    }

    /** Called every 2 ticks: moves the shine over the names on the heads (nothing is sent while it rests). */
    public static void animate() {
        tick++;
        int g = glow();
        for (var it = shown.entrySet().iterator(); it.hasNext(); ) {
            var en = it.next();
            Player p = Bukkit.getPlayer(en.getKey());
            if (p == null) {
                it.remove();
                continue;
            }
            Shown s = en.getValue();
            if (!s.pack || s.glow == g || p.getScoreboard() != s.board) continue;
            Objective o = s.board.getObjective("rl");
            if (o == null) continue;
            s.glow = g;
            o.displayName(head(s.look, s.title, s.under, g));
        }
    }
}
