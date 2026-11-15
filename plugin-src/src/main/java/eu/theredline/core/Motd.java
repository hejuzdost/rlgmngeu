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
                + plugin.pillars().playingCount() + plugin.speedBuilders().playingCount()
                + plugin.blockParty().playingCount() + plugin.partyGames().playingCount() + plugin.disasters().playingCount() + plugin.spy().playingCount();
    }

    /** The second line, always the same, in small capitals. */
    private static final String TAGLINE = "<gradient:#b266ff:#ff7ad9>ʙᴜʙʟɪɴᴀ</gradient> <dark_gray>✦ <gradient:#ff5a5a:#ffd0d0>ᴋᴀᴛᴀꜱᴛʀᴏꜰʏ</gradient> <dark_gray>✦ <gradient:#ff3b3b:#ffb03b>ꜰᴀᴄᴛᴏʀʏ</gradient> <dark_gray>✦ <white>ᴠᴇʀᴢᴇ 26.3";

    /** The player limit shown everywhere: 100, and one more than online once 100 are here (no one is turned away). */
    public static int maxShown(int online) {
        return Math.max(100, online + 1);
    }

    /** The limit shown grows with the count, so it never stops anyone at the door (VIP or not). */
    @EventHandler
    public void onFull(io.papermc.paper.event.player.PlayerServerFullCheckEvent e) {
        e.allow(true);
    }

    /** The server-list icon, made once from the emblem (null = not made yet; empty = could not be made). */
    private java.util.Optional<org.bukkit.util.CachedServerIcon> icon;

    /**
     * The icon in the server list: the emblem from the web (the shield with the R and the PLAY RED ribbon), whole,
     * centred on the 64 x 64 the list allows - the same logo as in the tab and /help, instead of server-icon.png.
     */
    @EventHandler(priority = org.bukkit.event.EventPriority.LOW)
    public void onIcon(PaperServerListPingEvent e) {
        if (icon == null) {
            icon = java.util.Optional.empty();
            try (java.io.InputStream in = plugin.getResource("images/emblem.jpg")) {
                java.awt.image.BufferedImage emblem = PackArt.emblem(javax.imageio.ImageIO.read(in), 64);
                java.awt.image.BufferedImage square = new java.awt.image.BufferedImage(64, 64, java.awt.image.BufferedImage.TYPE_INT_ARGB);
                java.awt.Graphics2D g = square.createGraphics();
                g.drawImage(emblem, (64 - emblem.getWidth()) / 2, (64 - emblem.getHeight()) / 2, null);
                g.dispose();
                icon = java.util.Optional.of(Bukkit.loadServerIcon(square));
            } catch (Exception ex) {
                plugin.getLogger().warning("Could not make the server icon: " + ex);
            }
        }
        icon.ifPresent(e::setServerIcon);
    }

    @EventHandler
    public void onPing(PaperServerListPingEvent e) {
        int online = visible();
        e.setNumPlayers(online);
        e.setMaxPlayers(maxShown(online));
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
            second = centre("<gray>Vylepšujeme server, <white>brzy zpět!</white>");
        } else {
            first = centre(logo + " <dark_gray>» <gray>IP: <white>" + Text.SITE);
            second = centre(TAGLINE);
        }
        e.motd(Text.mm(first + "\n" + second));

        // hovering the player count: Discord, Instagram, the shop and who is online
        var legacy = LegacyComponentSerializer.legacySection();
        List<String> hover = new ArrayList<>();
        hover.add("<#5865F2>Discord <dark_gray>» <white>discord.rlgmng.eu");
        hover.add("<light_purple>Instagram <dark_gray>» <white>instagram.rlgmng.eu");
        hover.add("<gold>Shop <dark_gray>» <white>rlgmng.eu/shop");
        hover.add("");
        List<String> names = new ArrayList<>();
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (plugin.duty().invisible(p)) continue;
            // under a nick: the nick, as everywhere else
            names.add(plugin.disguise().shownName(p));
            if (names.size() >= 8) break;
        }
        if (!names.isEmpty()) {
            hover.add("<gray>Online: <white>" + String.join("<gray>, <white>", names) + (visible() > names.size() ? " <gray>a další" : ""));
        }
        e.getListedPlayers().clear();
        for (String h : hover) e.getListedPlayers().add(new PaperServerListPingEvent.ListedPlayerInfo(legacy.serialize(Text.mm(h)), UUID.randomUUID()));
    }
}
