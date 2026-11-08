package eu.theredline.core;

import com.destroystokyo.paper.event.server.PaperServerListPingEvent;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * The server in the multiplayer list, alive: the first line is the moving RLGMNG logo with the address to connect to,
 * the second what there is to play, and
 * hovering the player count shows how many play which game and who is online.
 */
public final class Motd implements Listener {
    /** About how many pixels wide the MOTD is, to centre the lines. */
    private static final int WIDTH = 270;

    private final RedlineCore plugin;

    public Motd(RedlineCore plugin) {
        this.plugin = plugin;
    }

    /** Pads a line with spaces so it sits in the middle (Minecraft's font: ~6 px a character, 4 px a space). */
    private static String centre(String mm) {
        String plain = PlainTextComponentSerializer.plainText().serialize(Text.mm(mm));
        int px = 0;
        for (char c : plain.toCharArray()) px += c == ' ' ? 4 : "il.,:;'!|".indexOf(c) >= 0 ? 2 : 6;
        int pad = Math.max(0, (WIDTH - px) / 2 / 4);
        return " ".repeat(pad) + mm;
    }

    /** Online and not hidden (on duty or vanished). */
    private int visible() {
        int n = 0;
        for (Player p : Bukkit.getOnlinePlayers()) if (!plugin.duty().invisible(p)) n++;
        return n;
    }

    private int playing() {
        return plugin.ttt().playingCount() + plugin.bedwars().playingCount() + plugin.buildBattle().playingCount()
                + plugin.bridge().playingCount() + plugin.pillars().playingCount() + plugin.speedBuilders().playingCount()
                + plugin.blockParty().playingCount() + plugin.partyGames().playingCount() + plugin.disasters().playingCount();
    }

    /** The second line, always the same, in small capitals. */
    private static final String TAGLINE = "<gradient:#b266ff:#ff7ad9>ʙᴜʙʟɪɴᴀ</gradient> <dark_gray>✦ <gradient:#ff5a5a:#ffd0d0>ᴋᴀᴛᴀꜱᴛʀᴏꜰʏ</gradient> <dark_gray>✦ <gradient:#ff3b3b:#ffb03b>ꜰᴀᴄᴛᴏʀʏ</gradient> <dark_gray>✦ <white>ᴠᴇʀᴢᴇ 26.3";

    @EventHandler
    public void onPing(PaperServerListPingEvent e) {
        e.setNumPlayers(visible());
        long now = System.currentTimeMillis();
        // the logo's light runs across it (the gradient's phase goes from -1 to 1 and round again)
        double phase = ((now / 150) % 40) / 20.0 - 1;
        String logo = "<gradient:#ff1f1f:#ffb0b0:#ff1f1f:" + String.format(java.util.Locale.ROOT, "%.2f", phase) + "><bold>RLGMNG</bold></gradient><gray>.eu";
        String first, second;
        if (!plugin.lobby().ready()) {
            // starting: a bar of how far along it is, from how long the last start took
            long up = java.lang.management.ManagementFactory.getRuntimeMXBean().getUptime(), exp = plugin.lobby().expectedStartMs();
            double done = Math.min(0.97, (double) up / exp);
            int cells = 24, full = (int) Math.round(done * cells);
            long left = Math.max(1, (exp - up + 999) / 1000);
            String bar = "<green>" + "|".repeat(full) + "<dark_gray>" + "|".repeat(cells - full);
            first = centre(logo + " <dark_gray>» <yellow><bold>SPOUŠTÍ SE");
            second = centre("<dark_gray>[" + bar + "<dark_gray>] <white>" + (int) (done * 100) + " %</white> <gray>" + (up >= exp ? "už jen chvilku" : "ještě ~" + left + " s"));
        } else if (plugin.getConfig().getBoolean("maintenance")) {
            first = centre(logo + " <dark_gray>» <red><bold>ÚDRŽBA");
            second = centre("<gray>Vylepšujeme server, <white>brzy jsme zpět!</white>");
        } else {
            first = centre(logo + " <dark_gray>» <gray>IP: <white>" + Text.SITE);
            second = centre(TAGLINE);
        }
        e.motd(Text.mm(first + "\n" + second));

        // hovering the player count: the games and who is online
        var legacy = LegacyComponentSerializer.legacySection();
        List<String> hover = new ArrayList<>();
        hover.add(Text.BRAND + " <dark_gray>» <gray>Bublina, Katastrofy, Redline Factory");
        hover.add("<gray>IP: <white>" + Text.SITE);
        hover.add("<gray>Verze: <white>26.3");
        hover.add("");
        String[][] games = {
                {"<light_purple>Bublina", String.valueOf(plugin.survival().bubbleCount())}, {"<dark_red>Katastrofy", String.valueOf(plugin.disasters().playingCount())},
                {"<red>Redline Factory", String.valueOf(plugin.tycoon().playingCount())},
                {"<yellow>BedWars", String.valueOf(plugin.bedwars().playingCount())}, 
                {"<red>Murder Mystery", String.valueOf(plugin.ttt().playingCount())}, {"<gradient:#ff5fd2:#ffd36a>Party Games", String.valueOf(plugin.partyGames().playingCount())},
                {"<light_purple>Pillars", String.valueOf(plugin.pillars().playingCount())}, {"<red>The Bridge", String.valueOf(plugin.bridge().playingCount())},
                {"<light_purple>Block Party", String.valueOf(plugin.blockParty().playingCount())}, {"<light_purple>Build Battle", String.valueOf(plugin.buildBattle().playingCount())},
                {"<aqua>Speed Builders", String.valueOf(plugin.speedBuilders().playingCount())}};
        int shown = 0;
        for (String[] g : games) {
            if (g[1].equals("0")) continue;
            hover.add(g[0] + " <dark_gray>» <white>" + g[1] + " <gray>hraje");
            shown++;
        }
        if (shown == 0) hover.add("<gray>Zrovna se nehraje, <white>začni hru ty!");
        hover.add("");
        List<String> names = new ArrayList<>();
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (plugin.disguise().nicked(p) || plugin.duty().invisible(p)) continue;
            names.add(p.getName());
            if (names.size() >= 8) break;
        }
        if (!names.isEmpty()) {
            hover.add("<gray>Online: <white>" + String.join("<gray>, <white>", names) + (visible() > names.size() ? " <gray>a další" : ""));
            hover.add("");
        }
        hover.add("<red>▶ <white>Připoj se a hraj!");
        e.getListedPlayers().clear();
        for (String h : hover) e.getListedPlayers().add(new PaperServerListPingEvent.ListedPlayerInfo(legacy.serialize(Text.mm(h)), UUID.randomUUID()));
    }
}
