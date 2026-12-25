package eu.theredline.core;

import net.dv8tion.jda.api.EmbedBuilder;
import net.dv8tion.jda.api.entities.channel.concrete.TextChannel;
import net.dv8tion.jda.api.events.interaction.command.SlashCommandInteractionEvent;
import net.dv8tion.jda.api.interactions.commands.OptionType;
import net.dv8tion.jda.api.interactions.commands.build.Commands;
import net.dv8tion.jda.api.interactions.commands.build.OptionData;
import net.dv8tion.jda.api.interactions.commands.build.SlashCommandData;
import net.dv8tion.jda.api.utils.FileUpload;
import org.bukkit.Bukkit;

import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.zip.GZIPOutputStream;

/**
 * The server's files on Discord, now that the server sits on a VPS: /soubory sends a log or a data file (admins only,
 * only to the asker), and crash reports and failed starts go to the console log channel by themselves.
 * Files with passwords, tokens or keys (config.yml, authme.db, server.properties) are never offered.
 */
final class DiscordFiles {
    /** Discord's limit for a bot upload without boosts is 10 MB; bigger text goes gzipped. */
    private static final int LIMIT = 9 * 1024 * 1024;

    private record Entry(String key, String label, String path) {}

    private static final List<Entry> FILES = List.of(
            new Entry("log", "Konzole teď (latest.log)", "logs/latest.log"),
            new Entry("log-prev", "Konzole minulého běhu (nejnovější .log.gz)", "logs/*.log.gz"),
            new Entry("crash", "Poslední pád serveru (crash report)", "crash-reports/*.txt"),
            new Entry("anticheat", "Anticheat log", "plugins/RedlineCore/anticheat.log"),
            new Entry("authme", "AuthMe log (přihlášení, IP)", "plugins/AuthMe/authme.log"),
            new Entry("reports", "Reporty (reports.yml)", "plugins/RedlineCore/reports.yml"),
            new Entry("punishments", "Tresty (punishments.yml)", "plugins/RedlineCore/punishments.yml"),
            new Entry("bugs", "Seznam bugů (bugs/bugs.yml)", "plugins/RedlineCore/bugs/bugs.yml"),
            new Entry("vip", "VIP (vip.yml, vip-pending.yml)", "plugins/RedlineCore/vip*.yml"),
            new Entry("rewards", "Odměny týmu (staff-rewards.yml)", "plugins/RedlineCore/staff-rewards.yml"),
            new Entry("ai", "Bublina: zprávy s AI (ai-usage.yml)", "plugins/RedlineCore/survival/bublina/ai-usage.yml"));

    private final DiscordBot bot;

    DiscordFiles(DiscordBot bot) {
        this.bot = bot;
    }

    static SlashCommandData command() {
        OptionData o = new OptionData(OptionType.STRING, "soubor", "Který soubor", true);
        for (Entry f : FILES) o.addChoice(f.label(), f.key());
        return Commands.slash("soubory", "Soubor ze serveru (Admin)")
                .setDefaultPermissions(net.dv8tion.jda.api.interactions.commands.DefaultMemberPermissions.enabledFor(net.dv8tion.jda.api.Permission.BAN_MEMBERS))
                .addOptions(o);
    }

    void slash(SlashCommandInteractionEvent e) {
        String key = e.getOption("soubor") == null ? "" : e.getOption("soubor").getAsString();
        String userId = e.getUser().getId();
        e.deferReply(true).queue();
        Bukkit.getScheduler().runTask(bot.plugin, () -> {
            // the in-game rank of the linked account decides, not the Discord role alone
            int level = 0;
            for (PlayerData d : bot.plugin.dataStore().all().values()) if (userId.equals(d.discordId)) level = Math.max(level, Rank.of(d.rank).level);
            if (level < Rank.ADMINISTRATOR) {
                e.getHook().sendMessage("❌ Soubory ze serveru jsou jen pro Admina a výš (podle propojeného účtu ve hře).").queue(null, err -> {});
                return;
            }
            Entry f = FILES.stream().filter(x -> x.key().equals(key)).findFirst().orElse(null);
            if (f == null) {
                e.getHook().sendMessage("❌ Takový soubor neznám.").queue(null, err -> {});
                return;
            }
            Bukkit.getScheduler().runTaskAsynchronously(bot.plugin, () -> {
                List<File> found = resolve(f.path());
                if (found.isEmpty()) {
                    e.getHook().sendMessage("ℹ️ **" + f.label() + "**: soubor zatím neexistuje.").queue(null, err -> {});
                    return;
                }
                List<FileUpload> ups = new ArrayList<>();
                for (File x : found) {
                    FileUpload u = upload(x);
                    if (u != null) ups.add(u);
                }
                if (ups.isEmpty()) {
                    e.getHook().sendMessage("❌ Soubor **" + f.label() + "** se nepovedlo přečíst.").queue(null, err -> {});
                    return;
                }
                e.getHook().sendMessage("📁 **" + f.label() + "**").addFiles(ups).queue(null,
                        err -> e.getHook().sendMessage("❌ Nepovedlo se poslat: " + err.getMessage()).queue(null, x -> {}));
                bot.logs.log("log-discord", "📁 <@" + userId + "> si stáhl soubor **" + f.label() + "**");
            });
        });
    }

    /** One path, or the newest file matching "dir/*.ext" (all of them for "vip*.yml"). */
    private static List<File> resolve(String path) {
        int star = path.indexOf('*');
        if (star < 0) {
            File f = new File(path);
            return f.isFile() ? List.of(f) : List.of();
        }
        File dir = new File(path.substring(0, path.lastIndexOf('/')));
        String name = path.substring(path.lastIndexOf('/') + 1), pre = name.substring(0, name.indexOf('*')), post = name.substring(name.indexOf('*') + 1);
        File[] all = dir.listFiles((d, n) -> n.startsWith(pre) && n.endsWith(post));
        if (all == null || all.length == 0) return List.of();
        if (!pre.isEmpty()) return Arrays.asList(all);
        return List.of(Arrays.stream(all).max(Comparator.comparingLong(File::lastModified)).get());
    }

    /** The file as an attachment: text with passwords masked, gzipped when too big. */
    static FileUpload upload(File f) {
        return upload(f, f.getName());
    }

    static FileUpload upload(File f, String as) {
        try {
            byte[] data = Files.readAllBytes(f.toPath());
            String name = as;
            // an older log comes packed: the passwords in it have to be masked all the same
            if (name.endsWith(".log.gz")) {
                try (var in = new java.util.zip.GZIPInputStream(new java.io.ByteArrayInputStream(data))) {
                    data = in.readAllBytes();
                }
                name = name.substring(0, name.length() - 3);
            }
            boolean text = name.endsWith(".txt") || name.endsWith(".log") || name.endsWith(".yml") || name.endsWith(".yaml");
            if (!text) return FileUpload.fromData(data, name);
            data = mask(new String(data, StandardCharsets.UTF_8)).getBytes(StandardCharsets.UTF_8);
            if (data.length > LIMIT) {
                // only the end: that's what matters in a log
                data = Arrays.copyOfRange(data, data.length - LIMIT, data.length);
            }
            if (data.length > 2 * 1024 * 1024) {
                ByteArrayOutputStream out = new ByteArrayOutputStream();
                try (GZIPOutputStream gz = new GZIPOutputStream(out)) {
                    gz.write(data);
                }
                data = out.toByteArray();
                name = name + ".gz";
            }
            return FileUpload.fromData(data, name);
        } catch (IOException e) {
            return null;
        }
    }

    /** Text as an attachment (passwords masked). */
    static FileUpload text(String name, String text) {
        return FileUpload.fromData(mask(text).getBytes(StandardCharsets.UTF_8), name);
    }

    /** Nothing typed after /login, /register or /changepassword ever leaves the server. */
    static String mask(String s) {
        return s.replaceAll("(?i)(/(?:\\w+:)?(?:l|log|login|reg|register|unreg|unregister|changepassword|changepass|cp|premium|email|totp|2fa|authme|am)\\s)\\S.*", "$1***");
    }


    /** Bug reports from before they went to Discord (folders with report.txt): sent once, then the folder goes. */
    void leftoverBugs() {
        TextChannel c = bot.channel("bugs");
        File[] dirs = new File(bot.plugin.getDataFolder(), "bugs").listFiles(File::isDirectory);
        if (c == null || dirs == null) return;
        Arrays.sort(dirs, Comparator.comparingInt(d -> d.getName().matches("[0-9]+") ? Integer.parseInt(d.getName()) : 0));
        for (File d : dirs) {
            File report = new File(d, "report.txt"), shot = new File(d, "screenshot.png");
            if (!report.isFile()) continue;
            List<FileUpload> ups = new ArrayList<>();
            FileUpload r = upload(report, "bug" + d.getName() + ".txt");
            if (r == null) continue;
            ups.add(r);
            EmbedBuilder e = new EmbedBuilder().setColor(new Color(0xFFAA00)).setTitle("🐞 Bug #" + d.getName() + " (starší)")
                    .setDescription("Nahlášený ještě před přesunem na Discord. Celý záznam je v příloze.");
            if (shot.isFile()) {
                FileUpload sh = upload(shot, "bug" + d.getName() + ".png");
                if (sh != null) {
                    ups.add(sh);
                    e.setImage("attachment://bug" + d.getName() + ".png");
                }
            }
            c.sendMessageEmbeds(e.build()).addFiles(ups).queue(ok -> {
                report.delete();
                shot.delete();
                d.delete();
            }, err -> {});
        }
    }

    // ---------------------------------------------------------------- crashes, by themselves

    /** After a start: new crash reports and failed starts since the last look go to the console log channel. */
    void crashes() {
        long last = bot.plugin.getConfig().getLong("discord.files.last-crash", 0);
        List<File> fresh = new ArrayList<>();
        for (String dir : new String[]{"crash-reports", "logs"}) {
            File[] all = new File(dir).listFiles((d, n) -> dir.equals("crash-reports") ? n.endsWith(".txt") : n.startsWith("failed-start") && n.endsWith(".log"));
            if (all != null) for (File f : all) if (f.lastModified() > last) fresh.add(f);
        }
        long now = System.currentTimeMillis();
        Bukkit.getScheduler().runTask(bot.plugin, () -> {
            bot.plugin.getConfig().set("discord.files.last-crash", now);
            bot.plugin.saveConfig();
        });
        if (last == 0 || fresh.isEmpty()) return; // the first time: only what comes from now on
        TextChannel c = bot.channel("log-console");
        if (c == null) return;
        fresh.sort(Comparator.comparingLong(File::lastModified));
        for (File f : fresh.subList(Math.max(0, fresh.size() - 3), fresh.size())) {
            FileUpload u = upload(f);
            if (u == null) continue;
            c.sendMessageEmbeds(new EmbedBuilder().setColor(new Color(0xE0283C)).setTitle(f.getParentFile().getName().equals("crash-reports") ? "💥 Server spadl" : "⚠️ Server se nespustil")
                    .setDescription("`" + f.getName() + "`: celý záznam je v příloze.").setTimestamp(Instant.ofEpochMilli(f.lastModified())).build())
                    .addFiles(u).queue(null, err -> {});
        }
    }
}
