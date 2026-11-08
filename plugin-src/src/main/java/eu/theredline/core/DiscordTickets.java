package eu.theredline.core;

import net.dv8tion.jda.api.EmbedBuilder;
import net.dv8tion.jda.api.Permission;
import net.dv8tion.jda.api.components.actionrow.ActionRow;
import net.dv8tion.jda.api.components.buttons.Button;
import net.dv8tion.jda.api.components.label.Label;
import net.dv8tion.jda.api.components.textinput.TextInput;
import net.dv8tion.jda.api.components.textinput.TextInputStyle;
import net.dv8tion.jda.api.entities.Member;
import net.dv8tion.jda.api.entities.Message;
import net.dv8tion.jda.api.entities.MessageEmbed;
import net.dv8tion.jda.api.entities.User;
import net.dv8tion.jda.api.entities.channel.concrete.Category;
import net.dv8tion.jda.api.entities.channel.concrete.TextChannel;
import net.dv8tion.jda.api.entities.emoji.Emoji;
import net.dv8tion.jda.api.events.interaction.ModalInteractionEvent;
import net.dv8tion.jda.api.events.interaction.component.ButtonInteractionEvent;
import net.dv8tion.jda.api.interactions.modals.ModalMapping;
import net.dv8tion.jda.api.modals.Modal;
import net.dv8tion.jda.api.utils.FileUpload;
import net.dv8tion.jda.api.utils.MarkdownSanitizer;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;

import java.awt.Color;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

/**
 * Tickets on the Discord: a panel with a button per kind (bug, appeal, VIP, report, support, collaboration,
 * lost things). A form asks the kind's questions, then the bot opens a private channel in the TICKETY
 * category that only the player and the right part of the team see (VIP, refunds and collaborations: Admin and
 * Founder; appeals: from Moderator up; the rest: the whole team). The team claims a ticket with a button;
 * closing it saves a transcript to the ticket log for the team; the player only hears that it was closed, with the
 * reason if the team gave one.
 */
final class DiscordTickets {
    record Field(String id, String label, boolean paragraph, int min, int max, boolean required) {}

    record Type(String key, String emoji, String name, String desc, Rank[] staff, List<Field> fields) {}

    private static final Rank[] TEAM = {Rank.FOUNDER, Rank.MANAGEMENT, Rank.ADMIN, Rank.MOD, Rank.HELPER}, MODS = {Rank.FOUNDER, Rank.MANAGEMENT, Rank.ADMIN, Rank.MOD},
            ADMINS = {Rank.FOUNDER, Rank.MANAGEMENT, Rank.ADMIN};

    static final List<Type> TYPES = List.of(
            new Type("bug", "🐞", "Chyba / bug", "Něco nefunguje, jak má", TEAM, List.of(
                    new Field("where", "Kde to bylo? (hra, mapa, místo)", false, 3, 100, true),
                    new Field("what", "Co se stalo a jak to zopakovat?", true, 10, 1500, true))),
            new Type("report", "🚩", "Nahlásit hráče", "Někdo porušuje pravidla", TEAM, List.of(
                    new Field("player", "Jméno hráče ve hře", false, 3, 16, true),
                    new Field("what", "Co dělal? (kdy, kde)", true, 10, 1500, true),
                    new Field("proof", "Důkazy, odkaz na video/obrázek (nepovinné)", false, 0, 300, false))),
            new Type("appeal", "🔨", "Odvolání proti trestu", "Ban nebo mute nebyl fér", MODS, List.of(
                    new Field("player", DiscordAdmin.APPEAL_NAME, false, 3, 16, true),
                    new Field("punish", "Jaký trest a od koho?", false, 3, 100, true),
                    new Field("why", "Proč by měl být zrušen?", true, 20, 1500, true))),
            new Type("vip", "💎", "Zakoupení VIP", "VIP po zaplacení nepřišlo nebo jiný problém s ním", ADMINS, List.of(
                    new Field("which", "Které VIP a na jak dlouho?", false, 2, 60, true),
                    new Field("note", "Dotaz nebo poznámka (nepovinné)", true, 0, 1000, false))),
            new Type("refund", "📦", "Ztracené věci / vrácení", "Přišel jsi o itemy, coiny nebo rank", ADMINS, List.of(
                    new Field("lost", "O co jsi přišel?", false, 3, 150, true),
                    new Field("how", "Kdy a jak se to stalo?", true, 10, 1500, true))),
            new Type("collab", "🎥", "Spolupráce / YouTuber", "Rank YouTuber/Streamer, spolupráce", ADMINS, List.of(
                    new Field("link", "Odkaz na kanál", false, 5, 200, true),
                    new Field("about", "Kolik máš odběratelů / diváků a co nabízíš?", true, 10, 1500, true))),
            new Type("support", "❓", "Podpora / dotaz", "Cokoli jiného, účet, heslo, otázka", TEAM, List.of(
                    new Field("subject", "O co jde? (krátce)", false, 3, 100, true),
                    new Field("what", "Popiš to", true, 5, 1500, true))));

    static Type type(String key) {
        for (Type t : TYPES) if (t.key().equals(key)) return t;
        return null;
    }

    /** One open ticket. */
    static final class Ticket {
        String owner, type, claimedBy;
        int number;
        long opened;
    }

    private static final int MAX_OPEN = 3;
    private final DiscordBot bot;
    private final File file;
    final Map<Long, Ticket> open = new ConcurrentHashMap<>();
    private int counter;

    DiscordTickets(DiscordBot bot) {
        this.bot = bot;
        this.file = new File(bot.plugin.getDataFolder(), "discord-tickets.yml");
        load();
    }

    private void load() {
        YamlConfiguration y = YamlConfiguration.loadConfiguration(file);
        counter = y.getInt("counter");
        ConfigurationSection s = y.getConfigurationSection("open");
        if (s != null) for (String k : s.getKeys(false)) {
            Ticket t = new Ticket();
            t.owner = s.getString(k + ".owner");
            t.type = s.getString(k + ".type");
            t.claimedBy = s.getString(k + ".claimed");
            t.number = s.getInt(k + ".number");
            t.opened = s.getLong(k + ".opened");
            open.put(Long.parseLong(k), t);
        }
    }

    private synchronized void save() {
        YamlConfiguration y = new YamlConfiguration();
        y.set("counter", counter);
        for (var e : open.entrySet()) {
            String k = "open." + e.getKey() + ".";
            y.set(k + "owner", e.getValue().owner);
            y.set(k + "type", e.getValue().type);
            y.set(k + "claimed", e.getValue().claimedBy);
            y.set(k + "number", e.getValue().number);
            y.set(k + "opened", e.getValue().opened);
        }
        try {
            y.save(file);
        } catch (Exception ex) {
            bot.plugin.getLogger().warning("Could not save discord-tickets.yml: " + ex.getMessage());
        }
    }

    // ---------------------------------------------------------------- the panel

    MessageEmbed panel() {
        StringBuilder sb = new StringBuilder("Potřebuješ pomoct týmu? Vyber, o co jde, otevře se ti **soukromý kanál**, "
                + "kde to s tebou tým vyřeší. Vidíš ho jen ty a tým.\n\n");
        for (Type t : TYPES) sb.append(t.emoji()).append(" **").append(t.name()).append("**: ").append(t.desc()).append("\n");
        sb.append("\nMůžeš mít otevřené nejvýš ").append(MAX_OPEN).append(" tickety. Nezakládej zbytečné, tým má i jiné věci na práci. ❤");
        return DiscordBot.card("🎫 Tickety").setDescription(sb.toString()).build();
    }

    List<ActionRow> panelButtons() {
        List<Button> b = new ArrayList<>();
        for (Type t : TYPES) {
            Button btn = switch (t.key()) {
                case "report" -> Button.danger("tk:open:" + t.key(), t.name());
                case "vip" -> Button.success("tk:open:" + t.key(), t.name());
                case "bug", "support" -> Button.primary("tk:open:" + t.key(), t.name());
                default -> Button.secondary("tk:open:" + t.key(), t.name());
            };
            b.add(btn.withEmoji(Emoji.fromUnicode(t.emoji())));
        }
        return List.of(ActionRow.of(b.subList(0, 4)), ActionRow.of(b.subList(4, b.size())));
    }

    // ---------------------------------------------------------------- buttons and forms

    void button(ButtonInteractionEvent e) {
        String id = e.getComponentId();
        if (id.startsWith("tk:open:")) {
            Type t = type(id.substring(8));
            if (t == null) return;
            if (openOf(e.getUser().getId()) >= MAX_OPEN) {
                e.reply("❌ Máš otevřené už " + MAX_OPEN + " tickety. Počkej, až je tým vyřeší, nebo některý zavři.").setEphemeral(true).queue();
                return;
            }
            Modal.Builder m = Modal.create("tk:modal:" + t.key(), t.emoji() + " " + t.name());
            List<Label> labels = new ArrayList<>();
            for (Field f : t.fields()) {
                TextInput.Builder in = TextInput.create(f.id(), f.paragraph() ? TextInputStyle.PARAGRAPH : TextInputStyle.SHORT).setRequired(f.required());
                if (f.required()) in.setRequiredRange(f.min(), f.max());
                else in.setMaxLength(f.max());
                labels.add(Label.of(f.label(), in.build()));
            }
            e.replyModal(m.addComponents(labels).build()).queue(null, err -> {});
            return;
        }
        Ticket t = open.get(e.getChannel().getIdLong());
        if (t == null) {
            e.reply("Tenhle ticket už neexistuje.").setEphemeral(true).queue();
            return;
        }
        Type type = type(t.type);
        switch (id) {
            case "tk:claim" -> {
                if (!bot.isStaff(e.getMember(), type.staff())) {
                    e.reply("❌ Ticket převezme jen tým.").setEphemeral(true).queue();
                    return;
                }
                t.claimedBy = e.getUser().getId();
                save();
                String who = bot.linkedPlayer(e.getUser().getId());
                if (who != null) bot.plugin.weekly().ticket(who);
                MessageEmbed old = e.getMessage().getEmbeds().isEmpty() ? null : e.getMessage().getEmbeds().get(0);
                EmbedBuilder eb = old == null ? new EmbedBuilder() : new EmbedBuilder(old);
                eb.addField("🙋 Vyřizuje", e.getUser().getAsMention(), false).setColor(new Color(0x2ECC71));
                e.editMessageEmbeds(eb.build()).setComponents(ActionRow.of(Button.success("tk:claim", "Převzato").asDisabled(),
                        Button.danger("tk:close", "Zavřít").withEmoji(Emoji.fromUnicode("🔒")))).queue();
                e.getChannel().sendMessage("🙋 " + e.getUser().getAsMention() + " si převzal tenhle ticket a ozve se ti.").queue();
            }
            case "tk:close" -> {
                if (!e.getUser().getId().equals(t.owner) && !bot.isStaff(e.getMember(), type.staff())) {
                    e.reply("❌ Ticket může zavřít jen ten, kdo ho založil, nebo tým.").setEphemeral(true).queue();
                    return;
                }
                // the team can say why; the form is the confirmation
                if (bot.isStaff(e.getMember(), type.staff())) {
                    e.replyModal(Modal.create("tk:closing", "Zavřít ticket #" + t.number)
                            .addComponents(Label.of("Důvod pro hráče (nepovinné)", TextInput.create("reason", TextInputStyle.PARAGRAPH).setRequired(false).setMaxLength(500).build()))
                            .build()).queue(null, err -> {});
                    return;
                }
                e.reply("Opravdu zavřít? Kanál se smaže.").setEphemeral(true)
                        .addComponents(ActionRow.of(Button.danger("tk:confirm", "Ano, zavřít").withEmoji(Emoji.fromUnicode("🔒")))).queue();
            }
            case "tk:confirm" -> {
                if (!e.getUser().getId().equals(t.owner) && !bot.isStaff(e.getMember(), type.staff())) return;
                e.reply("🔒 Ticket se zavírá…").queue();
                close((TextChannel) e.getChannel(), t, e.getUser(), "");
            }
            default -> {}
        }
    }

    /** The team's closing form was sent: the reason may be empty. */
    void closing(ModalInteractionEvent e) {
        Ticket t = open.get(e.getChannel().getIdLong());
        if (t == null) {
            e.reply("Tenhle ticket už neexistuje.").setEphemeral(true).queue();
            return;
        }
        Type type = type(t.type);
        if (!bot.isStaff(e.getMember(), type.staff())) return;
        ModalMapping reason = e.getValue("reason");
        e.reply("🔒 Ticket se zavírá…").queue();
        close((TextChannel) e.getChannel(), t, e.getUser(), reason == null ? "" : reason.getAsString().trim());
    }

    void modal(ModalInteractionEvent e) {
        Type t = type(e.getModalId().substring("tk:modal:".length()));
        if (t == null || e.getMember() == null) return;
        Map<String, String> answers = new LinkedHashMap<>();
        for (Field f : t.fields()) {
            String v = "";
            for (ModalMapping m : e.getValues()) if (m.getCustomId().equals(f.id())) v = m.getAsString().trim();
            if (!v.isEmpty()) answers.put(f.label(), MarkdownSanitizer.escape(v));
        }
        e.deferReply(true).queue();
        create(e.getMember(), t, answers, c -> e.getHook().sendMessage("✅ Ticket je založený: " + c.getAsMention()).queue(),
                err -> e.getHook().sendMessage("❌ Ticket se nepodařilo založit, zkus to znovu nebo napiš týmu.").queue());
    }

    private long openOf(String user) {
        return open.values().stream().filter(t -> user.equals(t.owner)).count();
    }

    // ---------------------------------------------------------------- opening and closing

    /** Opens a ticket channel for the member (also used by the helper when it has no answer). */
    void create(Member m, Type t, Map<String, String> answers, Consumer<TextChannel> done, Consumer<Throwable> failed) {
        Category cat = bot.category("tickets");
        if (cat == null) {
            failed.accept(new IllegalStateException("no ticket category"));
            return;
        }
        int number;
        synchronized (this) {
            number = ++counter;
        }
        // who it is in the game comes from the linked account, nobody has to type it
        String linked = bot.linkedPlayer(m.getId());
        String name = t.key() + "-" + String.format("%04d", number) + "-" + slug(m.getEffectiveName());
        EnumSet<Permission> person = EnumSet.of(Permission.VIEW_CHANNEL, Permission.MESSAGE_SEND, Permission.MESSAGE_HISTORY,
                Permission.MESSAGE_ATTACH_FILES, Permission.MESSAGE_EMBED_LINKS, Permission.MESSAGE_ADD_REACTION);
        EnumSet<Permission> staff = EnumSet.copyOf(person);
        staff.add(Permission.MESSAGE_MANAGE);
        var action = cat.createTextChannel(name).setTopic(t.emoji() + " " + t.name() + " · " + m.getEffectiveName() + " · #" + number)
                .addRolePermissionOverride(bot.guild.getPublicRole().getIdLong(), EnumSet.noneOf(Permission.class), EnumSet.of(Permission.VIEW_CHANNEL))
                .addMemberPermissionOverride(bot.guild.getSelfMember().getIdLong(), DiscordBot.SELF, EnumSet.noneOf(Permission.class))
                .addMemberPermissionOverride(m.getIdLong(), person, EnumSet.noneOf(Permission.class));
        List<String> pings = new ArrayList<>();
        for (Rank r : TEAM) {
            Long role = bot.roles.get(r.name());
            if (role == null) continue;
            boolean allowed = List.of(t.staff()).contains(r);
            action = allowed ? action.addRolePermissionOverride(role, staff, EnumSet.noneOf(Permission.class))
                    : action.addRolePermissionOverride(role, EnumSet.noneOf(Permission.class), EnumSet.of(Permission.VIEW_CHANNEL));
            if (allowed && !r.top()) pings.add("<@&" + role + ">");
        }
        action.queue(c -> {
            Ticket tk = new Ticket();
            tk.owner = m.getId();
            tk.type = t.key();
            tk.number = number;
            tk.opened = System.currentTimeMillis();
            open.put(c.getIdLong(), tk);
            save();
            EmbedBuilder eb = new EmbedBuilder().setColor(DiscordBot.RED).setTitle(t.emoji() + " " + t.name() + " · #" + number)
                    .setDescription("Ahoj " + m.getAsMention() + "! Tým se ti ozve co nejdřív. Mezitím sem klidně napiš víc nebo přilož obrázky.")
                    .setThumbnail(m.getEffectiveAvatarUrl()).setFooter(DiscordBot.FOOTER).setTimestamp(Instant.now());
            eb.addField("🎮 Hráč", linked == null ? "účet není propojený" : MarkdownSanitizer.escape(linked), false);
            for (var a : answers.entrySet()) eb.addField(a.getKey(), cut(a.getValue(), 1000), false);
            c.sendMessage(m.getAsMention() + " " + String.join(" ", pings)).setEmbeds(eb.build())
                    .setComponents(ActionRow.of(Button.primary("tk:claim", "Převzít").withEmoji(Emoji.fromUnicode("🙋")),
                            Button.danger("tk:close", "Zavřít").withEmoji(Emoji.fromUnicode("🔒"))))
                    .setAllowedMentions(EnumSet.of(Message.MentionType.USER, Message.MentionType.ROLE)).queue();
            done.accept(c);
            if (t.key().equals("appeal")) bot.admin.appeal(c, m, answers);
        }, failed);
    }

    private void close(TextChannel c, Ticket t, User by, String reason) {
        open.remove(c.getIdLong());
        save();
        Type type = type(t.type);
        c.getIterableHistory().takeAsync(1000).thenAccept(list -> {
            List<Message> msgs = new ArrayList<>(list);
            java.util.Collections.reverse(msgs);
            DateTimeFormatter f = DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm").withZone(ZoneId.of("Europe/Prague"));
            StringBuilder sb = new StringBuilder("Ticket #" + t.number + ", " + (type == null ? t.type : type.name()) + "\n");
            sb.append("Založil: ").append(t.owner).append(" · zavřel: ").append(by.getName()).append("\n");
            if (!reason.isEmpty()) sb.append("Důvod: ").append(reason).append("\n");
            sb.append("\n");
            for (Message m : msgs) {
                sb.append("[").append(f.format(m.getTimeCreated().toInstant())).append("] ").append(m.getAuthor().getName()).append(": ").append(m.getContentDisplay());
                for (MessageEmbed em : m.getEmbeds()) {
                    if (em.getTitle() != null) sb.append(" [").append(em.getTitle()).append("]");
                    for (MessageEmbed.Field fl : em.getFields()) sb.append("\n    ").append(fl.getName()).append(": ").append(fl.getValue());
                }
                for (Message.Attachment a : m.getAttachments()) sb.append(" <").append(a.getUrl()).append(">");
                sb.append("\n");
            }
            byte[] text = sb.toString().getBytes(StandardCharsets.UTF_8);
            String fileName = "ticket-" + t.number + ".txt";
            long minutes = (System.currentTimeMillis() - t.opened) / 60_000;
            EmbedBuilder logBuilder = new EmbedBuilder().setColor(DiscordBot.DARK).setTitle((type == null ? "🎫" : type.emoji()) + " Ticket #" + t.number + " zavřen")
                    .addField("Typ", type == null ? t.type : type.name(), true).addField("Založil", "<@" + t.owner + ">", true)
                    .addField("Zavřel", by.getAsMention(), true)
                    .addField("Vyřizoval", t.claimedBy == null ? "nikdo nepřevzal" : "<@" + t.claimedBy + ">", true)
                    .addField("Trvání", minutes >= 60 ? (minutes / 60) + " h " + (minutes % 60) + " min" : minutes + " min", true)
                    .addField("Zpráv", String.valueOf(msgs.size()), true).setTimestamp(Instant.now());
            if (!reason.isEmpty()) logBuilder.addField("Důvod", MarkdownSanitizer.escape(reason), false);
            MessageEmbed log = logBuilder.build();
            TextChannel logCh = bot.channel("ticketlog");
            if (logCh != null) logCh.sendMessageEmbeds(log).addFiles(FileUpload.fromData(text, fileName)).queue(null, err -> {});
            bot.jda.retrieveUserById(t.owner).flatMap(User::openPrivateChannel)
                    .flatMap(pc -> pc.sendMessage("🔒 Tvůj ticket **#" + t.number + "** (" + (type == null ? t.type : type.name())
                            + ") na RLGMNG.eu byl zavřen." + (reason.isEmpty() ? "" : "\n**Důvod:** " + MarkdownSanitizer.escape(reason))))
                    .queue(null, err -> {});
            c.delete().queueAfter(5, TimeUnit.SECONDS, null, err -> {});
        });
    }

    private static String slug(String s) {
        String n = java.text.Normalizer.normalize(s.toLowerCase(), java.text.Normalizer.Form.NFD).replaceAll("\\p{M}", "").replaceAll("[^a-z0-9]", "");
        return n.isEmpty() ? "hrac" : n.substring(0, Math.min(16, n.length()));
    }

    private static String cut(String s, int max) {
        return s.length() > max ? s.substring(0, max) + "…" : s;
    }

    /** Ticket channels that vanished while the server was off are forgotten. */
    void tidy() {
        open.keySet().removeIf(id -> bot.jda.getTextChannelById(id) == null);
        save();
    }
}
