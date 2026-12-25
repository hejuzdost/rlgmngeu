package eu.theredline.core;

import net.dv8tion.jda.api.EmbedBuilder;
import net.dv8tion.jda.api.Permission;
import net.dv8tion.jda.api.components.actionrow.ActionRow;
import net.dv8tion.jda.api.components.buttons.Button;
import net.dv8tion.jda.api.entities.Message;
import net.dv8tion.jda.api.entities.MessageEmbed;
import net.dv8tion.jda.api.entities.MessageReaction;
import net.dv8tion.jda.api.entities.channel.concrete.TextChannel;
import net.dv8tion.jda.api.entities.channel.concrete.ThreadChannel;
import net.dv8tion.jda.api.entities.emoji.Emoji;
import net.dv8tion.jda.api.events.interaction.command.MessageContextInteractionEvent;
import net.dv8tion.jda.api.events.interaction.component.ButtonInteractionEvent;
import net.dv8tion.jda.api.events.message.MessageReceivedEvent;
import net.dv8tion.jda.api.interactions.commands.DefaultMemberPermissions;
import net.dv8tion.jda.api.interactions.commands.build.CommandData;
import net.dv8tion.jda.api.interactions.commands.build.Commands;
import net.dv8tion.jda.api.utils.MarkdownSanitizer;

import java.awt.Color;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.concurrent.TimeUnit;

/**
 * Suggestions: every one gets 👍/👎 and a thread. An admin answers it with a right click - Apps - "Stav návrhu"
 * (accepted, being worked on, done, rejected): the state shows as a reaction and in the thread's name, and the author
 * is told in the thread, so nobody writes ideas into the void.
 */
final class DiscordIdeas {
    static final String COMMAND = "Stav návrhu";
    private static final Rank[] ADMINS = {Rank.FOUNDER, Rank.MANAGEMENT, Rank.ADMIN};

    private record State(String key, String emoji, String name, String text, int color) {}

    private static final List<State> STATES = List.of(
            new State("ok", "✅", "Přijato", "Tvůj nápad se nám líbí a chceme ho udělat.", 0x2ECC71),
            new State("wip", "🚧", "Pracujeme na tom", "Na tvém nápadu už pracujeme.", 0x3498DB),
            new State("done", "🎉", "Hotovo", "Tvůj nápad je hotový, najdeš ho na serveru. Díky!", 0xF1C40F),
            new State("no", "❌", "Zamítnuto", "Tenhle nápad dělat nebudeme. Díky, že ses ozval, a klidně pošli další.", 0x7F8C8D));

    private final DiscordBot bot;

    DiscordIdeas(DiscordBot bot) {
        this.bot = bot;
    }

    static CommandData command() {
        return Commands.message(COMMAND).setDefaultPermissions(DefaultMemberPermissions.enabledFor(Permission.BAN_MEMBERS));
    }

    /** A new suggestion. A moment later, so that one the automod has just deleted gets no votes and no thread. */
    void message(MessageReceivedEvent e) {
        if (e.getMessage().getType().isSystem()) return;
        String who = e.getMember() == null ? e.getAuthor().getName() : e.getMember().getEffectiveName();
        e.getChannel().retrieveMessageById(e.getMessageId()).queueAfter(2, TimeUnit.SECONDS, m -> {
            m.addReaction(Emoji.fromUnicode("👍")).queue(null, err -> {});
            m.addReaction(Emoji.fromUnicode("👎")).queue(null, err -> {});
            m.createThreadChannel(cut("💬 Diskuze, " + who)).queue(null, err -> {});
        }, err -> {});
    }

    void command(MessageContextInteractionEvent e) {
        if (!bot.isStaff(e.getMember(), ADMINS)) {
            e.reply("❌ O návrzích rozhoduje Admin a výš.").setEphemeral(true).queue(null, err -> {});
            return;
        }
        Message m = e.getTarget();
        if (!Long.valueOf(m.getChannel().getIdLong()).equals(bot.channels.get("ideas")) || m.getAuthor().isBot()) {
            e.reply("ℹ️ Tohle funguje jen na zprávy hráčů v " + bot.mention("ideas") + ".").setEphemeral(true).queue(null, err -> {});
            return;
        }
        List<Button> b = new ArrayList<>();
        for (State s : STATES) b.add(Button.secondary("idea:" + s.key() + ":" + m.getId(), s.name()).withEmoji(Emoji.fromUnicode(s.emoji())));
        e.reply("💡 Jak na tom návrh je? Autor se to dozví ve vlákně.").setEphemeral(true).addComponents(ActionRow.of(b)).queue(null, err -> {});
    }

    void button(ButtonInteractionEvent e) {
        String[] v = e.getComponentId().split(":");
        State state = v.length < 3 ? null : STATES.stream().filter(s -> s.key().equals(v[1])).findFirst().orElse(null);
        TextChannel c = bot.channel("ideas");
        if (state == null || c == null || !bot.isStaff(e.getMember(), ADMINS)) {
            e.reply("❌ Tohle teď nejde.").setEphemeral(true).queue(null, err -> {});
            return;
        }
        e.deferEdit().queue(null, err -> {});
        String by = e.getMember().getEffectiveName();
        c.retrieveMessageById(v[2]).queue(m -> {
            for (State s : STATES) if (s != state && mine(m, s.emoji())) m.removeReaction(Emoji.fromUnicode(s.emoji())).queue(null, err -> {});
            m.addReaction(Emoji.fromUnicode(state.emoji())).queue(null, err -> {});
            MessageEmbed told = new EmbedBuilder().setColor(new Color(state.color())).setTitle(state.emoji() + " " + state.name()).setDescription(state.text())
                    .setFooter("Rozhodl " + by).build();
            // the thread has the same id as the message it hangs on
            ThreadChannel t = bot.guild.getThreadChannelById(m.getId());
            if (t != null) t.sendMessage(m.getAuthor().getAsMention()).setEmbeds(told).setAllowedMentions(EnumSet.of(Message.MentionType.USER)).queue(ok ->
                    t.getManager().setName(cut(state.emoji() + " " + state.name() + " · " + bare(t.getName()))).queue(null, err -> {}), err -> {});
            else m.replyEmbeds(told).setAllowedMentions(EnumSet.of(Message.MentionType.USER)).mentionRepliedUser(true).queue(null, err -> {});
            bot.logs.log("log-discord", "💡 " + e.getUser().getAsMention() + " označil návrh od " + m.getAuthor().getAsMention() + ": **" + state.name() + "** " + m.getJumpUrl());
            e.getHook().editOriginal("✅ Návrh od **" + MarkdownSanitizer.escape(m.getAuthor().getName()) + "** je teď: " + state.emoji() + " **" + state.name() + "**").setComponents(List.of()).queue(null, err -> {});
        }, err -> e.getHook().editOriginal("❌ Ten návrh už neexistuje.").setComponents(List.of()).queue(null, x -> {}));
    }

    private static boolean mine(Message m, String emoji) {
        MessageReaction r = m.getReaction(Emoji.fromUnicode(emoji));
        return r != null && r.isSelf();
    }

    /** The thread's name without the state it had before. */
    private static String bare(String name) {
        for (State s : STATES) {
            String p = s.emoji() + " " + s.name() + " · ";
            if (name.startsWith(p)) return name.substring(p.length());
        }
        return name;
    }

    private static String cut(String s) {
        return s.length() > 100 ? s.substring(0, 99) + "…" : s;
    }
}
