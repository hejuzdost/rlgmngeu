package eu.theredline.core;

import net.dv8tion.jda.api.EmbedBuilder;
import net.dv8tion.jda.api.components.actionrow.ActionRow;
import net.dv8tion.jda.api.components.buttons.Button;
import net.dv8tion.jda.api.components.label.Label;
import net.dv8tion.jda.api.components.textinput.TextInput;
import net.dv8tion.jda.api.components.textinput.TextInputStyle;
import net.dv8tion.jda.api.entities.Member;
import net.dv8tion.jda.api.entities.Message;
import net.dv8tion.jda.api.entities.MessageEmbed;
import net.dv8tion.jda.api.entities.channel.concrete.TextChannel;
import net.dv8tion.jda.api.entities.emoji.Emoji;
import net.dv8tion.jda.api.events.interaction.ModalInteractionEvent;
import net.dv8tion.jda.api.events.interaction.command.SlashCommandInteractionEvent;
import net.dv8tion.jda.api.events.interaction.component.ButtonInteractionEvent;
import net.dv8tion.jda.api.interactions.modals.ModalMapping;
import net.dv8tion.jda.api.modals.Modal;
import net.dv8tion.jda.api.utils.MarkdownSanitizer;
import org.bukkit.Bukkit;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;

import java.awt.Color;
import java.io.File;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Giveaways and the changelog. The team starts a giveaway with /giveaway start (prize, duration, winners,
 * linked accounts only): a post in the giveaway channel with a button to join; when it runs out the bot draws
 * the winners. /giveaway end ends one early, /giveaway reroll draws again. /changelog (Admin+) opens a form
 * whose lines become a formatted announcement in the news channel, pinging the "Oznámení" role.
 */
final class DiscordGiveaways {
    private static final Color GOLD = new Color(0xF1C40F);

    static final class Giveaway {
        String prize, channel;
        long ends;
        int winners;
        boolean linkedOnly, ended;
        final Set<String> entrants = Collections.synchronizedSet(new LinkedHashSet<>());
        /** Everybody drawn so far: a reroll is there to find somebody else. */
        final Set<String> won = Collections.synchronizedSet(new LinkedHashSet<>());
    }

    private final DiscordBot bot;
    private final File file;
    /** Message id -> giveaway. */
    private final Map<String, Giveaway> all = new ConcurrentHashMap<>();

    DiscordGiveaways(DiscordBot bot) {
        this.bot = bot;
        this.file = new File(bot.plugin.getDataFolder(), "discord-giveaways.yml");
        load();
        Bukkit.getScheduler().runTaskTimerAsynchronously(bot.plugin, this::tick, 20L * 20, 20L * 20);
    }

    private void load() {
        ConfigurationSection s = YamlConfiguration.loadConfiguration(file).getConfigurationSection("giveaways");
        if (s == null) return;
        for (String k : s.getKeys(false)) {
            Giveaway g = new Giveaway();
            g.prize = s.getString(k + ".prize");
            g.channel = s.getString(k + ".channel");
            g.ends = s.getLong(k + ".ends");
            g.winners = s.getInt(k + ".winners", 1);
            g.linkedOnly = s.getBoolean(k + ".linked-only");
            g.ended = s.getBoolean(k + ".ended");
            g.entrants.addAll(s.getStringList(k + ".entrants"));
            g.won.addAll(s.getStringList(k + ".won"));
            all.put(k, g);
        }
    }

    private synchronized void save() {
        YamlConfiguration y = new YamlConfiguration();
        long old = System.currentTimeMillis() - 30L * 24 * 3600_000;
        for (var e : all.entrySet()) {
            Giveaway g = e.getValue();
            // finished ones are kept a month (for a reroll)
            if (g.ended && g.ends < old) continue;
            String k = "giveaways." + e.getKey() + ".";
            y.set(k + "prize", g.prize);
            y.set(k + "channel", g.channel);
            y.set(k + "ends", g.ends);
            y.set(k + "winners", g.winners);
            y.set(k + "linked-only", g.linkedOnly);
            y.set(k + "ended", g.ended);
            y.set(k + "entrants", new ArrayList<>(g.entrants));
            y.set(k + "won", new ArrayList<>(g.won));
        }
        try {
            y.save(file);
        } catch (Exception ex) {
            bot.plugin.getLogger().warning("Could not save discord-giveaways.yml: " + ex.getMessage());
        }
    }

    /** "30m", "2h", "1d", "1d12h" -> milliseconds (0 when it makes no sense). */
    static long duration(String s) {
        var m = java.util.regex.Pattern.compile("(\\d+)\\s*([mhdt])").matcher(s.toLowerCase());
        long ms = 0;
        while (m.find()) {
            if (m.group(1).length() > 6) return 0;
            long n = Long.parseLong(m.group(1));
            ms += switch (m.group(2)) {
                case "m" -> n * 60_000;
                case "h" -> n * 3600_000;
                case "d" -> n * 24 * 3600_000;
                default -> n * 7 * 24 * 3600_000;
            };
        }
        return ms;
    }

    private MessageEmbed embed(Giveaway g, List<String> winners) {
        EmbedBuilder eb = new EmbedBuilder().setColor(g.ended ? DiscordBot.DARK : GOLD).setTitle("🎁 GIVEAWAY: " + (g.prize.length() > 200 ? g.prize.substring(0, 200) + "…" : g.prize)).setFooter(DiscordBot.FOOTER);
        long secs = g.ends / 1000;
        if (!g.ended) eb.setDescription("Klikni na tlačítko a jsi ve hře o **" + g.prize + "**!\n\n⏰ Konec: <t:" + secs + ":R> (<t:" + secs + ":f>)\n🏆 Výherců: **" + g.winners + "**\n"
                + "👥 Účastníků: **" + g.entrants.size() + "**" + (g.linkedOnly ? "\n🔗 Jen pro hráče s propojeným účtem" : ""));
        else eb.setDescription("Giveaway skončil <t:" + secs + ":R>.\n👥 Účastníků: **" + g.entrants.size() + "**\n\n🏆 "
                + (winners == null || winners.isEmpty() ? "Nikdo se nezúčastnil." : "Výherci: " + String.join(", ", winners.stream().map(w -> "<@" + w + ">").toList())));
        return eb.build();
    }

    private ActionRow button(Giveaway g) {
        Button b = Button.success("gw:join", "Zúčastnit se (" + g.entrants.size() + ")").withEmoji(Emoji.fromUnicode("🎉"));
        return ActionRow.of(g.ended ? b.asDisabled() : b);
    }

    // ---------------------------------------------------------------- commands

    void command(SlashCommandInteractionEvent e) {
        if (!bot.isStaff(e.getMember(), Rank.FOUNDER, Rank.MANAGEMENT, Rank.ADMIN, Rank.MOD)) {
            e.reply("❌ Giveawaye spouští jen tým (Moderátor a výš).").setEphemeral(true).queue();
            return;
        }
        String sub = e.getSubcommandName();
        if ("start".equals(sub)) {
            long ms = duration(e.getOption("doba").getAsString());
            if (ms < 60_000 || ms > 30L * 24 * 3600_000) {
                e.reply("❌ Doba třeba `30m`, `2h`, `1d` nebo `1d12h` (1 minuta až 30 dní).").setEphemeral(true).queue();
                return;
            }
            TextChannel c = bot.channel("giveaway");
            if (c == null) {
                e.reply("❌ Kanál pro giveawaye chybí.").setEphemeral(true).queue();
                return;
            }
            Giveaway g = new Giveaway();
            g.prize = MarkdownSanitizer.escape(e.getOption("cena").getAsString());
            g.ends = System.currentTimeMillis() + ms;
            var w = e.getOption("vitezu");
            g.winners = w == null ? 1 : (int) Math.max(1, Math.min(10, w.getAsLong()));
            var l = e.getOption("jen_propojeni");
            g.linkedOnly = l != null && l.getAsBoolean();
            g.channel = c.getId();
            // sending can take longer than the three seconds Discord waits for an answer
            e.deferReply(true).queue(null, err -> {});
            c.sendMessage(bot.community.ping("giveaway")).setEmbeds(embed(g, null)).setComponents(button(g))
                    .setAllowedMentions(EnumSet.of(Message.MentionType.ROLE)).queue(m -> {
                        all.put(m.getId(), g);
                        save();
                        e.getHook().sendMessage("✅ Giveaway běží v " + c.getAsMention() + ". (id `" + m.getId() + "`)").setEphemeral(true).queue(null, err -> {});
                    }, err -> e.getHook().sendMessage("❌ Nepodařilo se ho poslat: " + err.getMessage()).setEphemeral(true).queue(null, x -> {}));
            return;
        }
        String id = e.getOption("id") == null ? null : e.getOption("id").getAsString().trim();
        Giveaway g = id == null ? null : all.get(id);
        if (g == null) {
            e.reply("❌ Giveaway s tímhle id neznám (id je číslo zprávy, pravý klik → Kopírovat ID).").setEphemeral(true).queue();
            return;
        }
        if ("end".equals(sub)) {
            if (g.ended) {
                e.reply("Ten už skončil.").setEphemeral(true).queue();
                return;
            }
            g.ends = System.currentTimeMillis();
            finish(id, g);
            e.reply("✅ Ukončeno a vylosováno.").setEphemeral(true).queue();
        } else if ("reroll".equals(sub)) {
            if (!g.ended) {
                e.reply("Ten ještě běží.").setEphemeral(true).queue();
                return;
            }
            List<String> win = draw(g);
            TextChannel c = bot.jda.getTextChannelById(g.channel);
            save();
            if (win.isEmpty()) {
                e.reply("ℹ️ Už není z koho losovat: všichni, kdo se zúčastnili, už byli vylosovaní.").setEphemeral(true).queue(null, err -> {});
                return;
            }
            if (c != null) c.sendMessage("🔁 Nové losování **" + g.prize + "**: " + String.join(", ", win.stream().map(w -> "<@" + w + ">").toList()) + " 🎉")
                    .setAllowedMentions(EnumSet.of(Message.MentionType.USER)).queue();
            e.reply("✅ Vylosováno znovu.").setEphemeral(true).queue();
        }
    }

    void join(ButtonInteractionEvent e) {
        Giveaway g = all.get(e.getMessageId());
        if (g == null || g.ended) {
            e.reply("Tenhle giveaway už skončil.").setEphemeral(true).queue();
            return;
        }
        String u = e.getUser().getId();
        if (g.linkedOnly && bot.linkedPlayer(u) == null) {
            e.reply("🔗 Tenhle giveaway je jen pro hráče s propojeným účtem, ve hře napiš `/link`.").setEphemeral(true).queue();
            return;
        }
        boolean in = g.entrants.add(u);
        if (!in) g.entrants.remove(u);
        save();
        e.editMessageEmbeds(embed(g, null)).setComponents(button(g))
                .flatMap(hook -> hook.sendMessage(in ? "🎉 Jsi ve hře! Klikni znovu, pokud se chceš odhlásit." : "➖ Odhlášen z giveawaye.").setEphemeral(true)).queue();
    }

    private List<String> draw(Giveaway g) {
        List<String> pool = new ArrayList<>(g.entrants);
        pool.removeAll(new ArrayList<>(g.won));
        Collections.shuffle(pool, new java.security.SecureRandom());
        List<String> win = new ArrayList<>(pool.subList(0, Math.min(g.winners, pool.size())));
        g.won.addAll(win);
        return win;
    }

    private void tick() {
        // one that ran out while the server was off waits for the connection: drawn before it, nobody would hear who won
        if (!bot.connected()) return;
        long now = System.currentTimeMillis();
        for (var e : all.entrySet()) if (!e.getValue().ended && e.getValue().ends <= now) finish(e.getKey(), e.getValue());
    }

    private synchronized void finish(String id, Giveaway g) {
        if (g.ended) return;
        g.ended = true;
        List<String> win = draw(g);
        save();
        TextChannel c = bot.jda == null ? null : bot.jda.getTextChannelById(g.channel);
        if (c == null) return;
        c.editMessageEmbedsById(id, embed(g, win)).setComponents(button(g)).queue(null, err -> {});
        c.sendMessage(win.isEmpty() ? "😢 Giveaway **" + g.prize + "** skončil a nikdo se nezúčastnil."
                        : "🎉 Gratulujeme " + String.join(", ", win.stream().map(w -> "<@" + w + ">").toList()) + ", vyhráváte **" + g.prize + "**! "
                        + "Pro výhru si založte ticket v " + bot.mention("tickets") + ".")
                .setAllowedMentions(EnumSet.of(Message.MentionType.USER)).queue(null, err -> {});
    }

    MessageEmbed info() {
        return DiscordBot.card("🎁 Giveawaye").setColor(GOLD).setDescription("Tady běží soutěže o VIP, coiny a další ceny.\n"
                + "Klikni pod giveawayem na **🎉 Zúčastnit se**: víc nic.\nChceš o nových vědět hned? Vezmi si roli 🎁 **Giveaways** v " + bot.mention("roles") + ".").build();
    }

    // ---------------------------------------------------------------- changelog

    void changelogCommand(SlashCommandInteractionEvent e) {
        if (!bot.isStaff(e.getMember(), Rank.FOUNDER, Rank.MANAGEMENT, Rank.ADMIN)) {
            e.reply("❌ Changelog posílá jen Admin, Management a Founder.").setEphemeral(true).queue();
            return;
        }
        e.replyModal(Modal.create("cl:post", "📢 Novinky").addComponents(
                Label.of("Nadpis", TextInput.create("title", TextInputStyle.SHORT).setRequiredRange(3, 100).build()),
                Label.of("Co je nového? (každý řádek = jedna novinka)", TextInput.create("text", TextInputStyle.PARAGRAPH).setRequiredRange(5, 3500).build()),
                Label.of("Obrázek, odkaz (nepovinné)", TextInput.create("image", TextInputStyle.SHORT).setRequired(false).setMaxLength(300).build())).build()).queue();
    }

    void changelogModal(ModalInteractionEvent e) {
        if (!bot.isStaff(e.getMember(), Rank.FOUNDER, Rank.MANAGEMENT, Rank.ADMIN)) {
            e.reply("❌ Changelog posílá jen Admin, Management a Founder.").setEphemeral(true).queue();
            return;
        }
        String title = "", text = "", image = "";
        for (ModalMapping m : e.getValues()) switch (m.getCustomId()) {
            case "title" -> title = m.getAsString().trim();
            case "text" -> text = m.getAsString().trim();
            case "image" -> image = m.getAsString().trim();
            default -> {}
        }
        TextChannel c = bot.channel("news");
        if (c == null) {
            e.reply("❌ Kanál oznámení chybí.").setEphemeral(true).queue();
            return;
        }
        Member m = e.getMember();
        c.sendMessage(bot.community.ping("news")).setEmbeds(changelog(title, text, image, m == null ? null : m.getEffectiveName()))
                .setAllowedMentions(EnumSet.of(Message.MentionType.ROLE)).queue();
        e.reply("✅ Odesláno do " + c.getAsMention() + ".").setEphemeral(true).queue();
    }

    /** Lines become bullets; a line ending with ':' is a heading. */
    static MessageEmbed changelog(String title, String text, String image, String author) {
        StringBuilder sb = new StringBuilder();
        for (String line : text.split("\\R")) {
            String l = line.strip();
            if (l.isEmpty()) {
                sb.append("\n");
                continue;
            }
            if (l.endsWith(":")) sb.append("\n**").append(l, 0, l.length() - 1).append("**\n");
            else sb.append("▸ ").append(l.replaceFirst("^[-•*▸]\\s*", "")).append("\n");
        }
        EmbedBuilder eb = new EmbedBuilder().setColor(DiscordBot.RED).setTitle("📢 " + title).setDescription(sb.toString().trim())
                .setFooter(author == null ? DiscordBot.FOOTER : "Napsal " + author + " · " + DiscordBot.FOOTER).setTimestamp(Instant.now());
        if (image != null && image.startsWith("http")) eb.setImage(image);
        return eb.build();
    }
}
