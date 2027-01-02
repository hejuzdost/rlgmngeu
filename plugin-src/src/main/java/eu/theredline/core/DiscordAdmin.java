package eu.theredline.core;

import eu.theredline.core.Lang.Language;
import net.dv8tion.jda.api.EmbedBuilder;
import net.dv8tion.jda.api.components.actionrow.ActionRow;
import net.dv8tion.jda.api.components.buttons.Button;
import net.dv8tion.jda.api.components.label.Label;
import net.dv8tion.jda.api.components.selections.StringSelectMenu;
import net.dv8tion.jda.api.components.textinput.TextInput;
import net.dv8tion.jda.api.components.textinput.TextInputStyle;
import net.dv8tion.jda.api.entities.MessageEmbed;
import net.dv8tion.jda.api.entities.emoji.Emoji;
import net.dv8tion.jda.api.events.interaction.ModalInteractionEvent;
import net.dv8tion.jda.api.events.interaction.component.ButtonInteractionEvent;
import net.dv8tion.jda.api.interactions.modals.ModalMapping;
import net.dv8tion.jda.api.modals.Modal;
import net.dv8tion.jda.api.utils.MarkdownSanitizer;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.entity.Player;

import java.text.SimpleDateFormat;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Date;
import java.util.Deque;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The admin menu in the team's Discord channel: ban, mute, template punishments, unban, unmute and stats, for players
 * online or not, the server's restart, maintenance and announcements, the reports and the appeals. What someone may do is decided by the rank of their linked game account, exactly as in the game's menus
 * (a Discord role alone gives no power), the answers are seen only by them, and every action is logged.
 */
final class DiscordAdmin {
    /** Bans and mutes one person may hand out in 10 minutes: a stolen account can't empty the server. */
    private static final int LIMIT = 10;

    private record Target(UUID id, PlayerData data) {}

    private final DiscordBot bot;
    private final Map<String, Deque<Long>> done = new ConcurrentHashMap<>();

    DiscordAdmin(DiscordBot bot) {
        this.bot = bot;
    }

    MessageEmbed panel() {
        return DiscordBot.card("🛠 Admin menu").setDescription("Akce pro moderaci serveru, hráč může být online i offline. Odpověď vidíš jen ty.\n\n"
                + "**Dostupné akce**\n"
                + "🔨 **BAN**: zabanovat hráče\n"
                + "🔇 **MUTE**: umlčet hráče\n"
                + "♻️ **UNBAN**: zrušit ban\n"
                + "🔊 **UNMUTE**: zrušit umlčení\n"
                + "📊 **STATS**: informace o hráči\n"
                + "🛠 **TÝM**: co kdo tenhle týden udělal\n"
                + "📢 **OZNÁMENÍ**: jen od Administrátora\n\n"
                + "*Potřebuješ propojený účet. Platí stejná práva jako ve hře: mute a unmute od Helpera, ban a unban od Moderátora. Nikdo nepotrestá stejný ani vyšší rank.*").build();
    }

    List<ActionRow> buttons() {
        return List.of(
                ActionRow.of(Button.danger("adm:ban", "BAN").withEmoji(Emoji.fromUnicode("🔨")),
                        Button.secondary("adm:mute", "MUTE").withEmoji(Emoji.fromUnicode("🔇")),
                        Button.success("adm:unban", "UNBAN").withEmoji(Emoji.fromUnicode("♻️"))),
                ActionRow.of(Button.success("adm:unmute", "UNMUTE").withEmoji(Emoji.fromUnicode("🔊")),
                        Button.primary("adm:stats", "STATS").withEmoji(Emoji.fromUnicode("📊")),
                        Button.primary("adm:team", "TÝM").withEmoji(Emoji.fromUnicode("🛠")),
                        Button.secondary("adm:say", "OZNÁMENÍ").withEmoji(Emoji.fromUnicode("📢"))));
    }

    // ---------------------------------------------------------------- the forms

    private static Label playerField() {
        return Label.of("Jméno hráče", TextInput.create("player", TextInputStyle.SHORT).setRequiredRange(3, 16).build());
    }

    void button(ButtonInteractionEvent e) {
        // the quick check only keeps others out of the form; the real one comes when it is sent
        if (!bot.isStaff(e.getMember(), Rank.FOUNDER, Rank.MANAGEMENT, Rank.ADMIN, Rank.MOD, Rank.HELPER)) {
            e.reply("❌ Admin menu je jen pro tým.").setEphemeral(true).queue();
            return;
        }
        String action = e.getComponentId().substring(4);
        // taken out of the panel: buttons on an old copy of it do nothing
        if (action.equals("restart") || action.equals("maint") || action.equals("trest")) {
            e.reply("ℹ️ Tahle akce už v admin menu není, použij ji ve hře.").setEphemeral(true).queue();
            return;
        }
        if (action.equals("team")) {
            e.replyEmbeds(bot.plugin.weekly().teamEmbed()).setEphemeral(true).queue();
            return;
        }
        if (action.equals("maint")) {
            maintenance(e);
            return;
        }
        if (action.equals("restart") || action.equals("say")) {
            e.replyModal(serverForm(action)).queue(null, err -> {});
            return;
        }
        Modal.Builder m = Modal.create("adm:m:" + action, switch (action) {
            case "ban" -> "🔨 Ban";
            case "mute" -> "🔇 Mute";
            case "unban" -> "♻️ Zrušit ban";
            case "unmute" -> "🔊 Zrušit mute";
            case "trest" -> "📜 Trest podle šablony";
            default -> "📊 Informace o hráči";
        });
        List<Label> fields = new ArrayList<>(List.of(playerField()));
        if (action.equals("ban") || action.equals("mute")) {
            StringSelectMenu.Builder reason = StringSelectMenu.create("reason");
            for (String r : Punishments.REASONS) reason.addOption(DiscordBot.plain(Lang.t(Language.CS, "pun.reason." + r)), r);
            fields.add(Label.of("Důvod", reason.build()));
            StringSelectMenu.Builder dur = StringSelectMenu.create("dur");
            for (Punishments.Dur d : Punishments.Dur.values()) dur.addOption(DiscordBot.plain(d.label(Language.CS)), d.name());
            fields.add(Label.of("Délka", dur.build()));
            fields.add(Label.of("Vlastní důvod (nepovinné, nahradí výběr)", TextInput.create("custom", TextInputStyle.SHORT).setRequired(false).setMaxLength(100).build()));
        }
        if (action.equals("trest")) fields.add(reasonField());
        e.replyModal(m.addComponents(fields).build()).queue(null, err -> {});
    }

    private static Label reasonField() {
        StringSelectMenu.Builder reason = StringSelectMenu.create("reason");
        for (String r : Punishments.REASONS) reason.addOption(DiscordBot.plain(Lang.t(Language.CS, "pun.reason." + r)), r);
        return Label.of("Důvod", reason.build());
    }

    private static String value(ModalInteractionEvent e, String id) {
        for (ModalMapping m : e.getValues()) {
            if (!m.getCustomId().equals(id)) continue;
            if (id.equals("reason") || id.equals("dur")) return m.getAsStringList().isEmpty() ? null : m.getAsStringList().get(0);
            return m.getAsString().trim();
        }
        return null;
    }

    void modal(ModalInteractionEvent e) {
        String action = e.getModalId().substring(6), userId = e.getUser().getId(), name = value(e, "player");
        String reason = value(e, "reason"), dur = value(e, "dur"), custom = value(e, "custom");
        e.deferReply(true).queue();
        // punishments and player data belong to the server thread
        Bukkit.getScheduler().runTask(bot.plugin, () -> {
            String answer;
            MessageEmbed embed = null;
            try {
                Target me = linked(userId);
                int level = me == null ? 0 : Rank.of(me.data().rank).level;
                Target t = name == null ? null : byName(name);
                if (me == null) answer = "❌ Nejdřív si propoj účet (`/link` ve hře), jinak bot neví, kdo jsi.";
                else if (level < Rank.STAFF) answer = "❌ Tvůj účet ve hře nemá tým.";
                else if (action.equals("restart") || action.equals("say")) answer = serverAction(e, action, me, level, value(e, "dur"), value(e, "text"));
                else if (t == null) answer = "❌ Hráč **" + MarkdownSanitizer.escape(String.valueOf(name)) + "** u nás ještě nehrál.";
                else {
                    String by = me.data().name;
                    switch (action) {
                        case "ban", "mute" -> answer = punish(e, action, me, level, t, reason, dur, custom);
                        case "unban" -> {
                            if (level < Rank.MODERATOR) answer = "❌ Rušit bany může až Moderátor.";
                            else if (bot.plugin.punishments().ban(t.id()) == null) answer = "ℹ️ **" + esc(t) + "** nemá ban.";
                            else {
                                bot.plugin.punishments().unban(by, t.id(), t.data().name);
                                answer = "✅ Ban hráče **" + esc(t) + "** je zrušený.";
                                audit(e, by, "unban", t);
                            }
                        }
                        case "unmute" -> {
                            if (bot.plugin.punishments().mute(t.id()) == null) answer = "ℹ️ **" + esc(t) + "** není umlčený.";
                            else {
                                bot.plugin.punishments().unmute(by, t.id(), t.data().name);
                                answer = "✅ Umlčení hráče **" + esc(t) + "** je zrušené.";
                                audit(e, by, "unmute", t);
                            }
                        }
                        case "trest" -> answer = template(e, me, level, t, reason);
                        default -> {
                            answer = null;
                            embed = stats(t);
                        }
                    }
                }
            } catch (Exception ex) {
                bot.plugin.getLogger().warning("Discord admin menu: " + ex);
                answer = "❌ Něco se pokazilo, zkus to ve hře.";
            }
            if (embed != null) e.getHook().sendMessageEmbeds(embed).setEphemeral(true).queue();
            else e.getHook().sendMessage(answer).setEphemeral(true).queue();
        });
    }

    private String punish(ModalInteractionEvent e, String action, Target me, int level, Target t, String reason, String dur, String custom) {
        boolean ban = action.equals("ban");
        if (ban && level < Rank.MODERATOR) return "❌ Banovat může až Moderátor. Použij mute nebo report.";
        if (t.id().equals(me.id())) return "❌ Sám sebe ne.";
        if (Rank.of(t.data().rank).level >= level) return "❌ **" + esc(t) + "** má stejný nebo vyšší rank než ty.";
        if (reason == null || dur == null) return "❌ Vyber důvod a délku.";
        if (!allowed(e)) return "❌ Moc trestů za krátkou dobu. Počkej pár minut, admini dostali upozornění.";
        Punishments.Dur length = Punishments.Dur.valueOf(dur);
        String why = custom == null || custom.isBlank() ? "key:" + reason : "text:" + custom;
        OfflinePlayer target = Bukkit.getOfflinePlayer(t.id());
        String by = me.data().name;
        if (ban) bot.plugin.punishments().ban(by, target, why, length);
        else bot.plugin.punishments().mute(by, target, why, length);
        audit(e, by, action, t);
        return "✅ **" + esc(t) + "**: " + (ban ? "ban" : "mute") + " na " + DiscordBot.plain(length.label(Language.CS)) + ".";
    }

    /** A sudden run of punishments stops here and the admins are told. */
    private boolean allowed(ModalInteractionEvent e) {
        long now = System.currentTimeMillis();
        Deque<Long> times = done.computeIfAbsent(e.getUser().getId(), k -> new ArrayDeque<>());
        while (!times.isEmpty() && now - times.peekFirst() > 600_000) times.removeFirst();
        if (times.size() >= LIMIT) {
            bot.guard.alert(e.getUser().getAsMention() + " dal přes admin menu " + LIMIT + " trestů za 10 minut, další jsou zablokované.");
            return false;
        }
        times.addLast(now);
        return true;
    }

    /** The template decides the punishment; a Helper can't hand out what turns out to be a ban. */
    private String template(ModalInteractionEvent e, Target me, int level, Target t, String reason) {
        if (reason == null) return "❌ Vyber důvod.";
        if (t.id().equals(me.id())) return "❌ Sám sebe ne.";
        if (Rank.of(t.data().rank).level >= level) return "❌ **" + esc(t) + "** má stejný nebo vyšší rank než ty.";
        Punishments.Step step = bot.plugin.punishments().nextStep(t.id(), reason);
        if (step.ban() && level < Rank.MODERATOR) return "❌ Podle šablony by to byl ban (" + DiscordBot.plain(step.label(Language.CS)) + "). Banovat může až Moderátor.";
        if (!allowed(e)) return "❌ Moc trestů za krátkou dobu. Počkej pár minut, admini dostali upozornění.";
        int nth = bot.plugin.punishments().offences(t.id(), reason) + 1;
        bot.plugin.punishments().applyTemplate(me.data().name, Bukkit.getOfflinePlayer(t.id()), reason);
        audit(e, me.data().name, "trest podle šablony", t);
        return "✅ **" + esc(t) + "**: " + nth + ". přestupek, " + DiscordBot.plain(step.label(Language.CS)) + ".";
    }

    // ---------------------------------------------------------------- rewards

    /** /reward: the same as /odmena in the game, also for players who are offline: they get it when they next join. */
    void rewardCommand(net.dv8tion.jda.api.events.interaction.command.SlashCommandInteractionEvent e) {
        String userId = e.getUser().getId(), mention = e.getUser().getAsMention();
        String name = e.getOption("hrac").getAsString().trim(), why = e.getOption("duvod").getAsString();
        int amount = e.getOption("castka").getAsInt();
        e.deferReply(true).queue();
        Bukkit.getScheduler().runTask(bot.plugin, () -> {
            String answer;
            try {
                Target me = linked(userId);
                Target t = byName(name);
                StaffRewards.Kind kind = StaffRewards.kind(why);
                if (me == null) answer = "❌ Nejdřív si propoj účet (`/link` ve hře), jinak bot neví, kdo jsi.";
                else if (Rank.of(me.data().rank).level < Rank.STAFF) answer = "❌ Tvůj účet ve hře nemá tým.";
                else if (t == null) answer = "❌ Hráč **" + MarkdownSanitizer.escape(name) + "** u nás ještě nehrál.";
                else {
                    String no = bot.plugin.staffRewards().giveFromDiscord(me.data().name, me.id(), Rank.of(me.data().rank).level, t.id(), t.data().name, amount, kind);
                    if (no != null) answer = no;
                    else {
                        boolean online = Bukkit.getPlayer(t.id()) != null;
                        answer = "✅ **" + esc(t) + "** dostal **" + Text.fmt(amount) + " coinů** " + (online ? "právě teď." : "při příštím připojení.");
                        bot.logs.log("log-discord", "🎁 " + mention + " (" + MarkdownSanitizer.escape(me.data().name) + ") /reward: " + esc(t) + ", " + Text.fmt(amount) + " coinů (" + kind + ")");
                    }
                }
            } catch (Exception ex) {
                bot.plugin.getLogger().warning("Discord /reward: " + ex);
                answer = "❌ Něco se pokazilo, zkus to ve hře.";
            }
            e.getHook().sendMessage(answer).setEphemeral(true).queue();
        });
    }

    // ---------------------------------------------------------------- the server, from Administrator up

    private Modal serverForm(String action) {
        if (action.equals("restart")) {
            StringSelectMenu.Builder when = StringSelectMenu.create("dur");
            for (String[] o : new String[][]{{"Za 1 minutu", "1"}, {"Za 5 minut", "5"}, {"Za 15 minut", "15"}, {"Za 30 minut", "30"}, {"Zrušit plánovaný restart", "cancel"}}) when.addOption(o[0], o[1]);
            return Modal.create("adm:m:restart", "🔁 Restart serveru").addComponents(Label.of("Kdy?", when.build())).build();
        }
        return Modal.create("adm:m:say", "📢 Oznámení na serveru").addComponents(
                Label.of("Text pro všechny hráče", TextInput.create("text", TextInputStyle.PARAGRAPH).setRequiredRange(3, 200).build())).build();
    }

    private String serverAction(ModalInteractionEvent e, String action, Target me, int level, String when, String text) {
        if (level < Rank.ADMINISTRATOR) return "❌ Tohle může až Administrátor.";
        String by = me.data().name;
        if (action.equals("say")) {
            String safe = net.kyori.adventure.text.minimessage.MiniMessage.miniMessage().escapeTags(text == null ? "" : text);
            for (Player o : Bukkit.getOnlinePlayers()) {
                Lang.msg(o, "admin.discord.say", safe);
                o.playSound(o.getLocation(), org.bukkit.Sound.BLOCK_NOTE_BLOCK_BELL, 0.8f, 1f);
            }
            bot.logs.log("log-discord", "📢 " + e.getUser().getAsMention() + " (" + MarkdownSanitizer.escape(by) + ") oznámení: " + MarkdownSanitizer.escape(String.valueOf(text)));
            return "✅ Oznámení dostalo " + Bukkit.getOnlinePlayers().size() + " hráčů.";
        }
        if (when == null) return "❌ Vyber, kdy.";
        if (when.equals("cancel")) {
            if (!bot.plugin.staffTools().restartPlanned()) return "ℹ️ Žádný restart není naplánovaný.";
            bot.plugin.staffTools().cancelRestart(by);
            bot.logs.log("log-discord", "🔁 " + e.getUser().getAsMention() + " (" + MarkdownSanitizer.escape(by) + ") zrušil restart");
            return "✅ Restart je zrušený.";
        }
        int minutes = Integer.parseInt(when);
        bot.plugin.staffTools().planRestart(by, minutes);
        bot.logs.log("log-discord", "🔁 " + e.getUser().getAsMention() + " (" + MarkdownSanitizer.escape(by) + ") naplánoval restart za " + minutes + " min");
        return "✅ Restart za " + minutes + " min. Hráči vidí odpočet a server se sám znovu spustí.";
    }

    private void maintenance(ButtonInteractionEvent e) {
        String userId = e.getUser().getId();
        String mention = e.getUser().getAsMention();
        e.deferReply(true).queue();
        Bukkit.getScheduler().runTask(bot.plugin, () -> {
            Target me = linked(userId);
            if (me == null || Rank.of(me.data().rank).level < Rank.ADMINISTRATOR) {
                e.getHook().sendMessage("❌ Tohle může až Administrátor s propojeným účtem.").setEphemeral(true).queue();
                return;
            }
            boolean on = bot.plugin.admin().toggleMaintenance();
            bot.logs.log("log-discord", "🚧 " + mention + " (" + MarkdownSanitizer.escape(me.data().name) + ") údržba: **" + (on ? "zapnutá" : "vypnutá") + "**");
            e.getHook().sendMessage(on ? "🚧 Údržba je **zapnutá**, hráči bez týmu byli odpojeni." : "✅ Údržba je **vypnutá**, server je zase otevřený.").setEphemeral(true).queue();
        });
    }

    // ---------------------------------------------------------------- reports

    void reportButton(ButtonInteractionEvent e) {
        if (!bot.isStaff(e.getMember(), Rank.FOUNDER, Rank.MANAGEMENT, Rank.ADMIN, Rank.MOD, Rank.HELPER)) {
            e.reply("❌ Jen pro tým.").setEphemeral(true).queue();
            return;
        }
        String[] v = e.getComponentId().split(":");
        String action = v[1];
        int id = Integer.parseInt(v[2]);
        String userId = e.getUser().getId();
        if (action.equals("pun")) {
            e.replyModal(Modal.create("rep:m:" + id, "🔨 Trest podle šablony").addComponents(reasonField()).build()).queue(null, err -> {});
            return;
        }
        e.deferReply(true).queue();
        Bukkit.getScheduler().runTask(bot.plugin, () -> {
            Reports reports = bot.plugin.reports();
            Reports.Report r = reports.byId(id);
            Target me = linked(userId);
            String answer;
            // done with: the buttons go, so nobody else clicks on them
            if (r == null || !r.open && !action.equals("logs")) e.getMessage().editMessageComponents(List.of()).queue(null, err -> {});
            if (me == null) answer = "❌ Nejdřív si propoj účet (`/link` ve hře), jinak bot neví, kdo jsi.";
            else if (Rank.of(me.data().rank).level < Rank.STAFF) answer = "❌ Tvůj účet ve hře nemá tým.";
            else if (r == null) answer = "❌ Tenhle report už neexistuje.";
            else if (r.target.equals(me.id()) && !action.equals("logs")) answer = "❌ Report na sebe si vyřešit nemůžeš, nech ho někomu jinému.";
            else if (action.equals("logs")) {
                if (r.open) reports.touch(r);
                answer = evidence(r);
            }
            else if (!r.open) answer = "ℹ️ Report už vyřídil " + MarkdownSanitizer.escape(String.valueOf(r.handledBy)) + ".";
            else if (!reports.mayHandle(r, me.data().name)) answer = "❌ Report vyřizuje **" + MarkdownSanitizer.escape(r.claimedBy) + "**, řešit ho může jen on.";
            else switch (action) {
                case "claim" -> {
                    boolean taking = r.claimedBy == null;
                    reports.claim(r, me.data().name);
                    answer = taking ? "🙋 Report je tvůj, ostatní ho teď nemůžou řešit." : "↩️ Report je zase volný.";
                }
                case "ok" -> {
                    reports.closeBy(me.data().name, r, "report.resolved");
                    answer = "✅ Report je vyřešený a hráč dostal zprávu.";
                }
                default -> {
                    reports.closeBy(me.data().name, r, "report.rejected");
                    answer = "🚫 Report je zamítnutý a hráč dostal zprávu.";
                }
            }
            e.getHook().sendMessage(answer).setEphemeral(true).queue();
        });
    }

    private static String evidence(Reports.Report r) {
        StringBuilder sb = new StringBuilder("**Report #" + r.id + "**\n");
        for (String line : r.logs) sb.append(MarkdownSanitizer.escape(DiscordBot.plain(line))).append('\n');
        return sb.length() > 1900 ? sb.substring(0, 1900) + "…" : sb.toString();
    }

    void reportModal(ModalInteractionEvent e) {
        int id = Integer.parseInt(e.getModalId().substring(6));
        String userId = e.getUser().getId(), reason = value(e, "reason");
        e.deferReply(true).queue();
        Bukkit.getScheduler().runTask(bot.plugin, () -> {
            Reports reports = bot.plugin.reports();
            Reports.Report r = reports.byId(id);
            Target me = linked(userId);
            String answer;
            if (me == null) answer = "❌ Nejdřív si propoj účet (`/link` ve hře), jinak bot neví, kdo jsi.";
            else if (Rank.of(me.data().rank).level < Rank.STAFF) answer = "❌ Tvůj účet ve hře nemá tým.";
            else if (r == null || !r.open) answer = "ℹ️ Tenhle report už je vyřízený.";
            else if (!reports.mayHandle(r, me.data().name)) answer = "❌ Report vyřizuje **" + MarkdownSanitizer.escape(r.claimedBy) + "**, řešit ho může jen on.";
            else {
                PlayerData d = bot.plugin.dataStore().peek(r.target);
                if (d == null) answer = "❌ Hráče nemůžu najít.";
                else {
                    answer = template(e, me, Rank.of(me.data().rank).level, new Target(r.target, d), reason);
                    if (answer.startsWith("✅")) reports.closeBy(me.data().name, r, "report.resolved");
                }
            }
            e.getHook().sendMessage(answer).setEphemeral(true).queue();
        });
    }

    // ---------------------------------------------------------------- appeals

    static final String APPEAL_NAME = "Tvoje jméno ve hře";

    /** A new appeal ticket: the team sees the punishment next to it and votes in their own channel, unseen by the player. */
    void appeal(net.dv8tion.jda.api.entities.channel.concrete.TextChannel ticket, net.dv8tion.jda.api.entities.Member m, Map<String, String> answers) {
        String given = null;
        StringBuilder why = new StringBuilder();
        for (var a : answers.entrySet()) {
            if (a.getKey().equals(APPEAL_NAME)) given = a.getValue().replace("\\", "").trim(); // the ticket escaped it for Discord: names have underscores
            else why.append("**").append(a.getKey()).append("**\n").append(a.getValue()).append('\n');
        }
        String name = given == null ? "" : given;
        String text = why.length() > 1000 ? why.substring(0, 1000) + "…" : why.toString();
        String ticketId = ticket.getId(), mention = m.getAsMention(), userId = m.getId();
        Bukkit.getScheduler().runTask(bot.plugin, () -> {
            var c = bot.channel("appeals");
            if (c == null) return;
            Target t = byName(name);
            Punishments.Entry ban = t == null ? null : bot.plugin.punishments().ban(t.id()), mute = t == null ? null : bot.plugin.punishments().mute(t.id());
            String now = t == null ? "Hráč s tímhle jménem u nás nehrál." : ban != null ? "🚫 Ban: " + entry(ban) : mute != null ? "🔇 Mute: " + entry(mute) : "Teď nemá žádný trest.";
            EmbedBuilder eb = DiscordBot.card("⚖️ Odvolání: " + MarkdownSanitizer.escape(name)).setDescription(text)
                    .addField("Trest", now, false).addField("Kdo to píše", whose(linked(userId), t), false).addField("Ticket", "<#" + ticketId + "> · " + mention, false)
                    .addField(VOTE_YES, "-", true).addField(VOTE_NO, "-", true);
            String key = ticketId + ":" + name;
            c.sendMessageEmbeds(eb.build()).setComponents(ActionRow.of(
                    Button.success("apl:yes", "Pro").withEmoji(Emoji.fromUnicode("👍")), Button.danger("apl:no", "Proti").withEmoji(Emoji.fromUnicode("👎")),
                    Button.success("apl:ok:" + key, "Zrušit trest").withEmoji(Emoji.fromUnicode("♻️")), Button.secondary("apl:deny:" + key, "Zamítnout").withEmoji(Emoji.fromUnicode("🚫")))).queue(null, err -> {});
        });
    }

    /** An appeal for somebody else's account is worth a second look. */
    private static String whose(Target writer, Target about) {
        if (writer == null) return "⚠️ Nemá propojený účet, není jisté, že je to jeho trest.";
        if (about == null || writer.id().equals(about.id())) return "✅ Propojený účet **" + esc(writer) + "**";
        return "⚠️ Propojený účet je **" + esc(writer) + "**, odvolává se za jiného hráče.";
    }

    private static final String VOTE_YES = "👍 Pro", VOTE_NO = "👎 Proti";

    void appealButton(ButtonInteractionEvent e) {
        if (!bot.isStaff(e.getMember(), Rank.FOUNDER, Rank.MANAGEMENT, Rank.ADMIN, Rank.MOD, Rank.HELPER)) {
            e.reply("❌ Jen pro tým.").setEphemeral(true).queue();
            return;
        }
        String[] v = e.getComponentId().split(":", 4);
        if (v[1].equals("yes") || v[1].equals("no")) {
            vote(e, v[1].equals("yes"));
            return;
        }
        boolean lift = v[1].equals("ok");
        String ticketId = v[2], name = v[3], userId = e.getUser().getId(), mention = e.getUser().getAsMention();
        MessageEmbed old = e.getMessage().getEmbeds().isEmpty() ? null : e.getMessage().getEmbeds().get(0);
        var message = e.getMessage();
        e.deferReply(true).queue();
        Bukkit.getScheduler().runTask(bot.plugin, () -> {
            Target me = linked(userId);
            if (me == null || Rank.of(me.data().rank).level < Rank.MODERATOR) {
                e.getHook().sendMessage("❌ O odvolání rozhoduje až Moderátor s propojeným účtem. Můžeš hlasovat.").setEphemeral(true).queue();
                return;
            }
            String by = me.data().name;
            Target t = byName(name);
            if (lift) {
                if (t == null) {
                    e.getHook().sendMessage("❌ Hráč **" + MarkdownSanitizer.escape(name) + "** u nás ještě nehrál.").setEphemeral(true).queue();
                    return;
                }
                if (bot.plugin.punishments().ban(t.id()) != null) bot.plugin.punishments().unban(by, t.id(), t.data().name);
                if (bot.plugin.punishments().mute(t.id()) != null) bot.plugin.punishments().unmute(by, t.id(), t.data().name);
            }
            bot.logs.log("log-punish", "⚖️ " + mention + " (" + MarkdownSanitizer.escape(by) + ") odvolání hráče " + MarkdownSanitizer.escape(name) + ": **" + (lift ? "trest zrušen" : "zamítnuto") + "**");
            EmbedBuilder eb = old == null ? new EmbedBuilder() : new EmbedBuilder(old);
            eb.addField(lift ? "♻️ Trest zrušil" : "🚫 Zamítl", MarkdownSanitizer.escape(by), false);
            message.editMessageEmbeds(eb.build()).setComponents(List.of()).queue(null, err -> {});
            var ticket = bot.guild.getTextChannelById(ticketId);
            if (ticket != null) ticket.sendMessage(lift ? "✅ Tým tvoje odvolání přijal, trest je zrušený. Můžeš se vrátit do hry." : "❌ Tým tvoje odvolání zamítl, trest zůstává.").queue(null, err -> {});
            e.getHook().sendMessage(lift ? "✅ Trest je zrušený a hráč se to dozvěděl v ticketu." : "🚫 Zamítnuto, hráč se to dozvěděl v ticketu.").setEphemeral(true).queue();
        });
    }

    /** The votes live in the message itself: a vote moves the voter from one list to the other. */
    private void vote(ButtonInteractionEvent e, boolean yes) {
        if (e.getMessage().getEmbeds().isEmpty()) return;
        MessageEmbed old = e.getMessage().getEmbeds().get(0);
        String me = e.getUser().getAsMention(), pro = "-", contra = "-";
        EmbedBuilder eb = new EmbedBuilder(old);
        for (MessageEmbed.Field f : old.getFields()) {
            if (VOTE_YES.equals(f.getName())) pro = f.getValue();
            if (VOTE_NO.equals(f.getName())) contra = f.getValue();
        }
        eb.getFields().removeIf(f -> VOTE_YES.equals(f.getName()) || VOTE_NO.equals(f.getName()));
        List<String> a = voters(pro), b = voters(contra);
        a.remove(me);
        b.remove(me);
        (yes ? a : b).add(me);
        eb.addField(VOTE_YES, a.isEmpty() ? "-" : String.join(" ", a), true).addField(VOTE_NO, b.isEmpty() ? "-" : String.join(" ", b), true);
        e.editMessageEmbeds(eb.build()).queue();
    }

    private static List<String> voters(String field) {
        List<String> l = new ArrayList<>();
        if (field != null && !field.equals("-")) l.addAll(List.of(field.split(" ")));
        return l;
    }

    private void audit(ModalInteractionEvent e, String by, String action, Target t) {
        bot.logs.log("log-discord", "🛠 " + e.getUser().getAsMention() + " (" + MarkdownSanitizer.escape(by) + ") admin menu: **" + action + "**: " + esc(t));
    }

    // ---------------------------------------------------------------- what it shows

    private MessageEmbed stats(Target t) {
        PlayerData d = t.data();
        Player online = Bukkit.getPlayer(t.id());
        Punishments.Entry ban = bot.plugin.punishments().ban(t.id()), mute = bot.plugin.punishments().mute(t.id());
        Rank r = Rank.of(d.rank);
        EmbedBuilder eb = DiscordBot.card("📊 " + esc(t)).setThumbnail("https://mc-heads.net/avatar/" + d.name + "/64")
                .addField("Stav", online != null ? "🟢 online, " + bot.logs.where(online) : "⚫ offline" + (d.lastSeen > 0 ? ", naposledy " + new SimpleDateFormat("dd.MM.yyyy HH:mm").format(new Date(d.lastSeen)) : ""), false)
                .addField("Rank", r == Rank.DEFAULT ? "Hráč" : r.name(), true)
                .addField("Level", String.valueOf(d.level), true)
                .addField("Odehráno", (d.playMinutes / 60) + " h", true)
                .addField("Coiny", Text.fmt(d.coins), true)
                .addField("Varování", String.valueOf(d.warnings), true)
                .addField("Discord", d.discordId == null ? "nepropojený" : "<@" + d.discordId + ">", true);
        if (ban != null) eb.addField("🚫 Ban", entry(ban), false);
        if (mute != null) eb.addField("🔇 Mute", entry(mute), false);
        if (!d.chatProof.isEmpty()) {
            String said = MarkdownSanitizer.escape(DiscordBot.plain(String.join("\n", ChatProof.lines(Language.CS, List.copyOf(d.chatProof)))));
            eb.addField("💬 Co zachytil AutoMod", said.length() > 1000 ? said.substring(0, 1000) + "…" : said, false);
        }
        return eb.build();
    }

    private static String entry(Punishments.Entry e) {
        return DiscordBot.plain(Punishments.reasonText(Language.CS, e.reason())) + " · od " + MarkdownSanitizer.escape(e.by()) + " · zbývá " + DiscordBot.plain(Punishments.remaining(Language.CS, e));
    }

    private static String esc(Target t) {
        return MarkdownSanitizer.escape(t.data().name);
    }

    private Target byName(String name) {
        UUID id = bot.plugin.dataStore().find(name);
        PlayerData d = id == null ? null : bot.plugin.dataStore().peek(id);
        return d == null ? null : new Target(id, d);
    }

    private Target linked(String discordId) {
        for (var en : bot.plugin.dataStore().all().entrySet())
            if (discordId.equals(en.getValue().discordId)) return new Target(en.getKey(), en.getValue());
        return null;
    }
}
