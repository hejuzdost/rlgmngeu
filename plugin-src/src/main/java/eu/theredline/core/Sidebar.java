package eu.theredline.core;

import io.papermc.paper.scoreboard.numbers.NumberFormat;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TextComponent;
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
        /** The first line without the words of the head, which move over it. */
        Component first;
        int glow = -1;
    }

    private static final Map<UUID, Shown> shown = new HashMap<>();

    // ---------------------------------------------------------------- one line

    /** A line ready to send: the left part and the right one. */
    record Line(Component left, Component right) {}

    private static final Key WORDS = Key.key(SideArt.WORDS), LABELS = Key.key(SideArt.LABELS), UNDER = Key.key(SideArt.UNDER);
    private static final TextColor LABEL = TextColor.color(0xBDB7C9), TEXT = TextColor.color(0xF2F0F6);
    /** The right side of the panel stays empty for this much; the game puts two letters' room between left and right. */
    private static final int MARGIN = 5, BETWEEN = 6, BAR = 28;

    private static Component words(String s) {
        return Component.text().font(WORDS).color(TEXT).append(Text.mm(s)).build();
    }

    static Line line(String s, SideLook look) {
        // these are hard to read on the dark panel
        s = s.replace("dark_gray>", "#8a8496>").replace("<blue>", "<#7f93ff>").replace("</blue>", "</#7f93ff>").replace("<dark_red>", "<#ff5a62>");
        if (s.isBlank()) return new Line(Text.mm("<font:" + SideArt.WORDS + "><white>" + SideArt.rule()), null);
        if (s.charAt(0) == '#') {
            String name = s.substring(1);
            Component label = Component.text().font(LABELS).color(TextColor.color(look.colour)).append(Text.mm(name)).build();
            int left = SideArt.WIDTH - 4 - width(label) - 3;
            Component rule = left < 4 ? Component.empty() : Component.text(SideArt.move(3) + SideArt.line(left)).font(WORDS).color(TextColor.color(CompassArt.mix(look.colour, 0x17151C, 0.62) & 0xFFFFFF));
            return new Line(Component.text().append(label, rule).build(), null);
        }
        String icon = null;
        if (s.charAt(0) == '@') {
            int e = s.indexOf(' ');
            icon = SideArt.icon(s.substring(1, e < 0 ? s.length() : e).replaceAll("[^a-z0-9]", ""));
            s = e < 0 ? "" : s.substring(e + 1);
        }
        s = tokens(s, true);
        int tab = s.indexOf('\t');
        boolean plain = s.startsWith("~");
        if (plain) {
            s = s.substring(1);
            tab--;
        }
        Component pic = icon == null ? Component.empty() : Component.text(icon + SideArt.move(2)).font(WORDS).color(TextColor.color(0xFFFFFF));
        int room = SideArt.WIDTH - width(pic);
        if (s.indexOf('\t') < 0) return new Line(Component.text().append(pic, fit(words(s), room - 3)).build(), null);
        Component left = plain ? words(s.substring(0, tab)) : Component.text().font(LABELS).color(LABEL).append(Text.mm(s.substring(0, tab))).build();
        if (tab == s.length() - 1) return new Line(Component.text().append(pic, fit(left, room - 3)).build(), null);
        Component right = Component.text().append(words(s.substring(tab + 1)), Component.text(SideArt.move(MARGIN)).font(WORDS)).build();
        room -= BETWEEN + MARGIN;
        int r = width(right) - MARGIN, l = width(left);
        if (l + r > room) {
            // the longer side gives way
            if (r > l) right = Component.text().append(fit(words(s.substring(tab + 1)), Math.max(room / 2, room - l)), Component.text(SideArt.move(MARGIN)).font(WORDS)).build();
            left = fit(left, room - (width(right) - MARGIN));
        }
        return new Line(Component.text().append(pic, left).build(), right);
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
        return fit(c, room, WORDS, "…");
    }

    private static Component fit(Component c, int room, Key font, String dots) {
        if (width(c) <= room) return c;
        TextComponent.Builder out = Component.text();
        int[] left = {room - SideArt.width(font.asString(), dots)};
        cut(c, Style.empty(), left, out);
        return out.append(Component.text(dots).font(font).color(LABEL)).build();
    }

    private static void cut(Component c, Style above, int[] left, TextComponent.Builder out) {
        Style s = above.merge(c.style());
        if (left[0] >= 0 && c instanceof TextComponent t && !t.content().isEmpty()) {
            String font = s.font() == null ? SideArt.WORDS : s.font().asString();
            int bold = s.decoration(TextDecoration.BOLD) == TextDecoration.State.TRUE ? 1 : 0;
            StringBuilder kept = new StringBuilder();
            for (int cp : t.content().codePoints().toArray()) {
                left[0] -= SideArt.width(font, cp) + bold;
                if (left[0] < 0) break;
                kept.appendCodePoint(cp);
            }
            out.append(Component.text(kept.toString(), s));
        }
        for (Component k : c.children()) if (left[0] >= 0) cut(k, s, left, out);
    }

    // ---------------------------------------------------------------- the head

    /** The shine runs over the name in this many steps, then it rests. */
    private static final int STEPS = 14, REST = 56;
    private static long tick;

    private static int glow() {
        int at = (int) (tick % (STEPS + REST));
        return at < STEPS ? at : -1;
    }

    /** The two texts of the head, drawn from the first line and back again (they take no room in it). */
    static Component head(SideLook look, String title, String under, int glow) {
        TextComponent.Builder b = Component.text();
        int x = 23;
        b.append(Component.text(SideArt.move(x)).font(WORDS));
        int n = title.length();
        // where the middle of the shine is, in letters
        double at = glow < 0 ? -99 : (glow + 0.5) / STEPS * (n + 4) - 2;
        StringBuilder run = new StringBuilder();
        TextColor last = null;
        Key font = Key.key(SideArt.TITLE);
        for (int i = 0; i < n; i++) {
            double near = Math.max(0, 1 - Math.abs(i - at) / 2.2);
            TextColor c = TextColor.color(CompassArt.mix(CompassArt.mix(look.colour, 0xFFFFFF, 0.55), 0xFFFFFF, near) & 0xFFFFFF);
            if (last != null && !c.equals(last)) {
                b.append(Component.text(run.toString()).font(font).color(last));
                run.setLength(0);
            }
            run.append(title.charAt(i));
            last = c;
        }
        if (last != null) b.append(Component.text(run.toString()).font(font).color(last));
        int back = x + SideArt.width(SideArt.TITLE, title);
        b.append(Component.text(SideArt.move(x - back)).font(WORDS));
        Component small = fit(Component.text(SideArt.under(under)).font(UNDER).color(TextColor.color(0xEDE9F2)), SideArt.WIDTH - x - 2, UNDER, "...");
        b.append(small);
        return b.append(Component.text(SideArt.move(-x - width(small))).font(WORDS)).build();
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
        if (head || was != n) o.displayName(pack ? Text.mm(SideArt.panel(look, n)) : Text.mm(look.tag() + "<bold>" + title));
        List<String> old = s.lines;
        s.board = sb;
        s.pack = pack;
        s.look = look;
        s.title = title;
        s.under = under;
        s.lines = new ArrayList<>(lines);
        for (int i = 0; i < n; i++) {
            boolean same = !fresh && was == n && lines.get(i).equals(old.get(i));
            if (same && !(i == 0 && head)) continue;
            Score c = o.getScore("l" + i);
            Line l = pack ? line(lines.get(i), look) : new Line(plain(lines.get(i), look), null);
            if (c.getScore() != n - i || !c.isScoreSet()) c.setScore(n - i);
            if (i == 0) {
                s.first = l.left;
                s.glow = glow();
                c.customName(pack ? Component.text().append(head(look, title, under, s.glow), l.left).build() : l.left);
            } else c.customName(l.left);
            c.numberFormat(l.right == null ? NumberFormat.blank() : NumberFormat.fixed(l.right));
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
            if (!s.pack || s.glow == g || s.first == null || p.getScoreboard() != s.board) continue;
            Objective o = s.board.getObjective("rl");
            if (o == null) continue;
            s.glow = g;
            o.getScore("l0").customName(Component.text().append(head(s.look, s.title, s.under, g), s.first).build());
        }
    }
}
