package eu.theredline.core;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.Bukkit;
import org.bukkit.command.CommandSender;

/** MiniMessage helpers: every message on the server goes through here. */
public final class Text {
    private static final MiniMessage MM = MiniMessage.miniMessage();
    /** Server name with its red gradient, used in titles, signs and the tab list. */
    public static final String BRAND = "<gradient:#ff1f1f:#ff8080><bold>RLGMNG</bold></gradient><gray>.eu";
    public static final String SITE = "play.rlgmng.eu";
    public static final String PREFIX = ":emblem: <gradient:#ff1f1f:#ff8080><bold>RLGMNG</bold></gradient> <dark_gray>»</dark_gray> <gray>";

    private Text() {}

    public static Component mm(String s) {
        return MM.deserialize(glyphs(s));
    }

    /** :coin:, :logo: and :emblem: become the pictures from the resource pack (white, so they keep their colours). */
    public static String glyphs(String s) {
        if (s.indexOf(':') < 0) return s;
        return s.replace(":coin:", "<white>" + PackArt.COIN + "</white>").replace(":logo:", "<white>" + PackArt.LOGO + "</white>")
                .replace(":emblem:", "<white>" + PackArt.EMBLEM + "</white>");
    }

    /** Item names and lore: same as mm() but not italic by default. */
    public static Component item(String s) {
        return MM.deserialize(glyphs(s)).decorationIfAbsent(TextDecoration.ITALIC, TextDecoration.State.FALSE);
    }

    public static void msg(CommandSender to, String s) {
        to.sendMessage(mm(PREFIX + s));
    }

    public static void broadcast(String s) {
        Bukkit.broadcast(mm(PREFIX + s));
    }

    public static String fmt(long n) {
        return String.format("%,d", n);
    }

    public static String mmss(int seconds) {
        seconds = Math.max(0, seconds);
        return (seconds / 60) + ":" + String.format("%02d", seconds % 60);
    }
}
