package eu.theredline.core;

import net.dv8tion.jda.api.components.actionrow.ActionRow;
import net.dv8tion.jda.api.components.buttons.Button;
import net.dv8tion.jda.api.entities.Member;
import net.dv8tion.jda.api.entities.Message;
import net.dv8tion.jda.api.entities.MessageEmbed;
import net.dv8tion.jda.api.entities.Role;
import net.dv8tion.jda.api.entities.User;
import net.dv8tion.jda.api.entities.channel.concrete.TextChannel;
import net.dv8tion.jda.api.entities.emoji.Emoji;
import net.dv8tion.jda.api.events.guild.member.GuildMemberJoinEvent;
import net.dv8tion.jda.api.events.interaction.command.SlashCommandInteractionEvent;
import net.dv8tion.jda.api.events.interaction.component.ButtonInteractionEvent;
import net.dv8tion.jda.api.events.message.MessageReceivedEvent;
import net.dv8tion.jda.api.utils.FileUpload;
import net.dv8tion.jda.api.utils.MarkdownSanitizer;
import org.bukkit.Bukkit;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;

import javax.imageio.ImageIO;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.GradientPaint;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.Ellipse2D;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.InputStream;
import java.net.URI;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.TimeUnit;

/**
 * The Discord's community side: levels for chatting (XP once a minute, roles at 5/10/20/35/50, a rank card,
 * coins in the game for linked players), roles to pick with buttons (pings and favourite games), a welcome card
 * for new members, the counting channel and quick chat games in the chat (first to answer wins).
 */
final class DiscordCommunity {
    /** Self roles: key, emoji, name; the first three are pings. */
    static final String[][] SELF_ROLES = {
            {"news", "📢", "Oznámení"}, {"events", "🎉", "Eventy"}, {"giveaway", "🎁", "Giveaways"},
            // every game on the server: the three of our own first, then the minigames, then the worlds (5 to a row, 4 rows)
            {"bublina", "🫧", "Bublina"}, {"katastrofy", "🌪", "Katastrofy"}, {"factory", "🏭", "Redline Factory"}, {"tower", "🧗", "Roguelike Tower"}, {"bw", "🛏", "BedWars"},
            {"murder", "🔪", "Murder Mystery"}, {"duels", "⚔", "Duels"}, {"pillars", "🗼", "Pillars"},
            {"speedbuilders", "🧱", "Speed Builders"}, {"buildbattle", "🏗", "Build Battle"}, {"blockparty", "🎶", "Block Party"}, {"partygames", "🎊", "Party Games"},
            {"spy", "🕵", "Find the Spy"},
            {"parkour", "🏃", "Parkour"}, {"survival", "🌲", "Survival"}, {"skyblock", "🏝", "Skyblock"}};
    /** Level roles: from level, name, colour. */
    static final Object[][] LEVEL_ROLES = {{5, "⭐ Aktivní", 0x9AD0FF}, {10, "🔥 Stálice", 0xFF9F43}, {20, "💠 Veterán", 0x48DBFB},
            {35, "👑 Legenda", 0xFECA57}, {50, "🌌 Mýtus", 0xA55EEA}};
    private static final String[] WORDS = {"REDLINE", "BEDWARS", "BUBLINA", "CREEPER", "DIAMANT", "TOVARNA", "PARKOUR", "SKYBLOCK", "NETHERIT",
            "OBSIDIAN", "ENDERMAN", "KRUMPAC", "SMARAGD", "PILLARS", "VESNICAN", "REDSTONE", "LUCERNA", "TRUHLA", "KOMPAS", "ZOMBIE"};

    private final DiscordBot bot;
    private final File file;
    /** Discord id -> xp, messages, last xp time. */
    private final Map<String, long[]> xp = new ConcurrentHashMap<>();
    private int count, record;
    private String lastCounter;
    private volatile boolean dirty;
    // the chat game
    private volatile String gameAnswer;
    private volatile long gameUntil, nextGame = System.currentTimeMillis() + 20 * 60_000, lastTalk;

    DiscordCommunity(DiscordBot bot) {
        this.bot = bot;
        this.file = new File(bot.plugin.getDataFolder(), "discord-community.yml");
        load();
        Bukkit.getScheduler().runTaskTimerAsynchronously(bot.plugin, () -> { if (dirty) save(); }, 20L * 120, 20L * 120);
        Bukkit.getScheduler().runTaskTimerAsynchronously(bot.plugin, this::gameTick, 20L * 30, 20L * 20);
    }

    private void load() {
        YamlConfiguration y = YamlConfiguration.loadConfiguration(file);
        count = y.getInt("counting.count");
        record = y.getInt("counting.record");
        lastCounter = y.getString("counting.last");
        ConfigurationSection s = y.getConfigurationSection("xp");
        if (s != null) for (String k : s.getKeys(false)) xp.put(k, new long[]{s.getLong(k + ".xp"), s.getLong(k + ".messages"), 0});
    }

    synchronized void save() {
        YamlConfiguration y = new YamlConfiguration();
        y.set("counting.count", count);
        y.set("counting.record", record);
        y.set("counting.last", lastCounter);
        for (var e : xp.entrySet()) {
            y.set("xp." + e.getKey() + ".xp", e.getValue()[0]);
            y.set("xp." + e.getKey() + ".messages", e.getValue()[1]);
        }
        try {
            y.save(file);
            dirty = false;
        } catch (Exception ex) {
            bot.plugin.getLogger().warning("Could not save discord-community.yml: " + ex.getMessage());
        }
    }

    // ---------------------------------------------------------------- roles

    /** Finds or makes the self roles and the level roles (called once the bot is ready). */
    void roles() {
        // SkyWars and The Bridge are gone from the server, and so are their roles
        for (String gone : new String[]{"☁ SkyWars", "🌉 The Bridge"}) for (Role old : bot.guild.getRolesByName(gone, true)) if (bot.guild.getSelfMember().canInteract(old)) old.delete().queue(null, err -> {});
        for (String[] r : SELF_ROLES) {
            Role role = bot.role("self:" + r[0], r[1] + " " + r[2], r[2]);
            // only the team pings these (the bot needs the right to ping them; otherwise they stay open as they were)
            boolean mentionable = !bot.guild.getSelfMember().hasPermission(net.dv8tion.jda.api.Permission.MESSAGE_MENTION_EVERYONE);
            Color grey = new Color(0x99AAB5);
            if (bot.guild.getSelfMember().canInteract(role) && (!grey.equals(role.getColor()) || role.isMentionable() != mentionable)) role.getManager().setColor(new Color(0x99AAB5)).setMentionable(mentionable).queue(null, err -> {});
            bot.roles.put("self:" + r[0], role.getIdLong());
        }
        for (Object[] r : LEVEL_ROLES) {
            Role role = role((String) r[1], new Color((int) r[2]), false);
            bot.roles.put("lvl:" + r[0], role.getIdLong());
        }
    }

    private Role role(String name, Color color, boolean mentionable) {
        List<Role> found = bot.guild.getRolesByName(name, false);
        Role role = found.isEmpty() ? bot.guild.createRole().setName(name).setColor(color).setMentionable(mentionable).complete() : found.get(0);
        if (bot.guild.getSelfMember().canInteract(role) && (role.isMentionable() != mentionable))
            role.getManager().setMentionable(mentionable).queue(null, err -> {});
        return role;
    }

    MessageEmbed rolesPanel() {
        return DiscordBot.card("🎭 Vyber si role").setDescription("Klikni na tlačítko a roli si přidáš, dalším kliknutím ji zase odebereš.\n\n"
                + "**Upozornění**: kdy tě máme pingnout:\n📢 Oznámení · 🎉 Eventy · 🎁 Giveaways\n\n"
                + "**Oblíbené hry**: ukaž ostatním, co hraješ, a najdi spoluhráče.").build();
    }

    List<ActionRow> rolesButtons() {
        List<Button> pings = new ArrayList<>(), games = new ArrayList<>();
        for (int i = 0; i < SELF_ROLES.length; i++) {
            String[] r = SELF_ROLES[i];
            Button b = (i < 3 ? Button.primary("role:" + r[0], r[2]) : Button.secondary("role:" + r[0], r[2])).withEmoji(Emoji.fromUnicode(r[1]));
            (i < 3 ? pings : games).add(b);
        }
        List<ActionRow> rows = new ArrayList<>(List.of(ActionRow.of(pings)));
        for (int i = 0; i < games.size(); i += 5) rows.add(ActionRow.of(games.subList(i, Math.min(games.size(), i + 5))));
        return rows;
    }

    void roleButton(ButtonInteractionEvent e) {
        String key = e.getComponentId().substring(5);
        Long id = bot.roles.get("self:" + key);
        Role role = id == null ? null : bot.guild.getRoleById(id);
        Member m = e.getMember();
        if (role == null || m == null) {
            e.reply("Tahle role teď nejde.").setEphemeral(true).queue();
            return;
        }
        boolean had = m.getRoles().contains(role);
        // the answer only after it is true
        e.deferReply(true).queue(null, err -> {});
        try {
            (had ? bot.guild.removeRoleFromMember(m, role) : bot.guild.addRoleToMember(m, role)).queue(
                    ok -> e.getHook().sendMessage(had ? "➖ Role **" + role.getName() + "** odebrána." : "➕ Máš roli **" + role.getName() + "**.").queue(null, err -> {}),
                    err -> e.getHook().sendMessage("❌ Nepovedlo se to, zkus to za chvíli.").queue(null, x -> {}));
        } catch (RuntimeException ex) {
            // the role was moved above the bot's own
            e.getHook().sendMessage("❌ Tuhle roli teď bot rozdávat nemůže, řekni to prosím týmu.").queue(null, err -> {});
            bot.plugin.getLogger().warning("Discord: the role " + role.getName() + " can't be given: " + ex.getMessage());
        }
    }

    String ping(String key) {
        Long id = bot.roles.get("self:" + key);
        return id == null ? "" : "<@&" + id + ">";
    }

    // ---------------------------------------------------------------- levels

    static long need(int level) {
        return 5L * level * level + 50L * level + 100;
    }

    static int level(long total) {
        int l = 0;
        while (total >= need(l)) total -= need(l++);
        return l;
    }

    /** Xp left over in the current level. */
    static long into(long total) {
        int l = 0;
        while (total >= need(l)) total -= need(l++);
        return total;
    }

    void message(MessageReceivedEvent e) {
        long ch = e.getChannel().getIdLong();
        String content = e.getMessage().getContentRaw().trim();
        if (Long.valueOf(ch).equals(bot.channels.get("counting"))) {
            if (bot.readsMessages) counting(e, content);
            return;
        }
        if (Long.valueOf(ch).equals(bot.channels.get("talk"))) {
            lastTalk = System.currentTimeMillis();
            if (guessed(content)) win(e);
        }
        // xp for talking (once a minute, not in tickets)
        if (bot.tickets.open.containsKey(ch) || content.length() < 3) return;
        long now = System.currentTimeMillis();
        long[] d = xp.computeIfAbsent(e.getAuthor().getId(), k -> new long[3]);
        d[1]++;
        dirty = true;
        if (now - d[2] < 60_000) return;
        d[2] = now;
        addXp(e.getMember(), d, 15 + ThreadLocalRandom.current().nextInt(11));
    }

    /** The right answer, once: the clock runs on another thread and must not call "time's up" at the same moment. */
    private synchronized boolean guessed(String content) {
        if (gameAnswer == null || System.currentTimeMillis() >= gameUntil || !DiscordBot.norm(content).equals(DiscordBot.norm(gameAnswer))) return false;
        gameAnswer = null;
        return true;
    }

    private void addXp(Member m, long[] d, long amount) {
        int before = level(d[0]);
        d[0] += amount;
        dirty = true;
        int after = level(d[0]);
        if (after <= before || m == null) return;
        TextChannel c = bot.channel("levels");
        int coins = after * 25;
        String linked = bot.linkedPlayer(m.getId());
        if (c != null) c.sendMessage("🆙 " + m.getAsMention() + " je teď **level " + after + "**!" + (linked != null ? " Ve hře dostal **" + coins + " coinů**." : " *(Propoj účet a dostávej za levely coiny.)*"))
                .setAllowedMentions(EnumSet.of(Message.MentionType.USER)).queue(null, err -> {});
        if (linked != null) bot.giveCoins(m.getId(), coins, "Discord level " + after);
        levelRoles(m, after);
    }

    /** Keeps only the highest level role the member has reached. */
    private void levelRoles(Member m, int level) {
        List<Role> add = new ArrayList<>(), remove = new ArrayList<>();
        Object[] best = null;
        for (Object[] r : LEVEL_ROLES) if (level >= (int) r[0]) best = r;
        for (Object[] r : LEVEL_ROLES) {
            Role role = bot.guild.getRoleById(bot.roles.getOrDefault("lvl:" + r[0], 0L));
            if (role == null || !bot.guild.getSelfMember().canInteract(role)) continue;
            boolean want = r == best;
            if (want && !m.getRoles().contains(role)) add.add(role);
            if (!want && m.getRoles().contains(role)) remove.add(role);
        }
        if (!add.isEmpty() || !remove.isEmpty()) bot.guild.modifyMemberRoles(m, add, remove).queue(null, err -> {});
    }

    void rank(SlashCommandInteractionEvent e) {
        var opt = e.getOption("uzivatel");
        User u = opt == null ? e.getUser() : opt.getAsUser();
        Member m = opt == null ? e.getMember() : opt.getAsMember();
        e.deferReply().queue();
        long[] d = xp.getOrDefault(u.getId(), new long[3]);
        List<Map.Entry<String, long[]>> all = new ArrayList<>(xp.entrySet());
        all.sort((a, b) -> Long.compare(b.getValue()[0], a.getValue()[0]));
        int pos = 1;
        for (var en : all) {
            if (en.getKey().equals(u.getId())) break;
            pos++;
        }
        String name = m != null ? m.getEffectiveName() : u.getName();
        String avatar = (m != null ? m.getEffectiveAvatarUrl() : u.getEffectiveAvatarUrl()) + "?size=256";
        int lvl = level(d[0]);
        long have = into(d[0]), next = need(lvl);
        int place = d[0] == 0 ? 0 : pos;
        Bukkit.getScheduler().runTaskAsynchronously(bot.plugin, () -> {
            try {
                byte[] png = rankCard(name, avatar, lvl, have, next, place, d[1]);
                e.getHook().sendFiles(FileUpload.fromData(png, "rank.png")).queue();
            } catch (Exception ex) {
                e.getHook().sendMessage("📊 **" + MarkdownSanitizer.escape(name) + "**: level " + lvl + " (" + have + "/" + next + " XP)").queue();
            }
        });
    }

    void top(SlashCommandInteractionEvent e) {
        List<Map.Entry<String, long[]>> all = new ArrayList<>(xp.entrySet());
        all.sort((a, b) -> Long.compare(b.getValue()[0], a.getValue()[0]));
        StringBuilder sb = new StringBuilder();
        String[] medal = {"🥇", "🥈", "🥉"};
        for (int i = 0; i < Math.min(10, all.size()); i++) {
            long total = all.get(i).getValue()[0];
            sb.append(i < 3 ? medal[i] : "`#" + (i + 1) + "`").append(" <@").append(all.get(i).getKey()).append(">, level **").append(level(total)).append("** (")
                    .append(total).append(" XP)\n");
        }
        e.replyEmbeds(DiscordBot.card("🏆 Nejaktivnější na Discordu").setDescription(sb.length() == 0 ? "*zatím nikdo*" : sb.toString()).build()).queue();
    }

    // ---------------------------------------------------------------- images

    private static BufferedImage avatar(String url) {
        try {
            var c = URI.create(url).toURL().openConnection();
            c.setConnectTimeout(5000);
            c.setReadTimeout(5000);
            try (InputStream in = c.getInputStream()) {
                return ImageIO.read(in);
            }
        } catch (Exception e) {
            return null;
        }
    }

    private static Graphics2D canvas(BufferedImage img) {
        Graphics2D g = img.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
        g.setPaint(new GradientPaint(0, 0, new Color(0x1B1113), img.getWidth(), img.getHeight(), new Color(0x3A0D14)));
        g.fill(new RoundRectangle2D.Double(0, 0, img.getWidth(), img.getHeight(), 40, 40));
        // diagonal red stripes in the corner, like the server's banners
        g.setColor(new Color(224, 40, 60, 40));
        for (int i = 0; i < 6; i++) g.fillPolygon(new int[]{img.getWidth() - 260 + i * 46, img.getWidth() - 236 + i * 46, img.getWidth() - 386 + i * 46, img.getWidth() - 410 + i * 46},
                new int[]{0, 0, img.getHeight(), img.getHeight()}, 4);
        g.setColor(new Color(0xE0283C));
        g.fillRect(0, 0, 12, img.getHeight());
        return g;
    }

    private static void drawAvatar(Graphics2D g, BufferedImage av, int x, int y, int size) {
        g.setColor(new Color(0xE0283C));
        g.fill(new Ellipse2D.Double(x - 6, y - 6, size + 12, size + 12));
        g.setColor(new Color(0x1B1113));
        g.fill(new Ellipse2D.Double(x - 2, y - 2, size + 4, size + 4));
        if (av == null) return;
        var clip = g.getClip();
        g.setClip(new Ellipse2D.Double(x, y, size, size));
        g.drawImage(av, x, y, size, size, null);
        g.setClip(clip);
    }

    private static byte[] png(BufferedImage img) throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(img, "png", out);
        return out.toByteArray();
    }

    static byte[] rankCard(String name, String avatarUrl, int level, long have, long next, int place, long messages) throws Exception {
        BufferedImage img = new BufferedImage(934, 282, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = canvas(img);
        drawAvatar(g, avatar(avatarUrl), 44, 51, 180);
        g.setColor(Color.WHITE);
        g.setFont(new Font("SansSerif", Font.BOLD, 44));
        String n = name.length() > 18 ? name.substring(0, 18) + "…" : name;
        g.drawString(n, 262, 112);
        g.setFont(new Font("SansSerif", Font.BOLD, 30));
        g.setColor(new Color(0xBBBBBB));
        g.drawString(place > 0 ? "#" + place : "–", 262, 160);
        g.setColor(new Color(0xE0283C));
        g.setFont(new Font("SansSerif", Font.BOLD, 64));
        String lv = "LVL " + level;
        g.drawString(lv, 890 - g.getFontMetrics().stringWidth(lv), 112);
        // the bar
        int bx = 262, by = 186, bw = 620, bh = 36;
        g.setColor(new Color(0x2B2D31));
        g.fill(new RoundRectangle2D.Double(bx, by, bw, bh, bh, bh));
        double f = next == 0 ? 0 : Math.min(1, have / (double) next);
        g.setPaint(new GradientPaint(bx, 0, new Color(0xE0283C), bx + bw, 0, new Color(0xFF7A45)));
        if (f > 0) g.fill(new RoundRectangle2D.Double(bx, by, Math.max(bh, bw * f), bh, bh, bh));
        g.setColor(Color.WHITE);
        g.setFont(new Font("SansSerif", Font.BOLD, 22));
        String xpText = have + " / " + next + " XP";
        g.drawString(xpText, bx + bw - g.getFontMetrics().stringWidth(xpText), by - 12);
        g.setColor(new Color(0xBBBBBB));
        g.drawString(messages + " zpráv", bx, by - 12);
        g.setColor(new Color(255, 255, 255, 90));
        g.setFont(new Font("SansSerif", Font.BOLD, 18));
        g.drawString("RLGMNG.eu", 890 - g.getFontMetrics().stringWidth("RLGMNG.eu"), 262);
        g.dispose();
        return png(img);
    }

    static byte[] welcomeCard(String name, String avatarUrl, int member) throws Exception {
        BufferedImage img = new BufferedImage(1000, 320, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = canvas(img);
        drawAvatar(g, avatar(avatarUrl), 60, 70, 180);
        g.setColor(new Color(0xE0283C));
        g.setFont(new Font("SansSerif", Font.BOLD, 30));
        g.drawString("VÍTEJ NA RLGMNG.eu", 290, 105);
        g.setColor(Color.WHITE);
        g.setFont(new Font("SansSerif", Font.BOLD, 58));
        String n = name.length() > 16 ? name.substring(0, 16) + "…" : name;
        g.drawString(n, 288, 172);
        g.setColor(new Color(0xCCCCCC));
        g.setFont(new Font("SansSerif", Font.PLAIN, 28));
        g.drawString("Jsi náš " + member + ". člen", 290, 222);
        g.setColor(new Color(0xE0283C));
        g.setStroke(new BasicStroke(4));
        g.drawLine(290, 244, 560, 244);
        g.setColor(new Color(255, 255, 255, 120));
        g.setFont(new Font("SansSerif", Font.BOLD, 22));
        g.drawString("Hraj na " + Text.SITE, 290, 282);
        g.dispose();
        return png(img);
    }

    /** A new member: their welcome card in the chat, and a pointer to the link channel (deleted after a while). */
    void join(GuildMemberJoinEvent e) {
        Member m = e.getMember();
        int n = e.getGuild().getMemberCount();
        TextChannel talk = bot.channel("talk"), link = bot.channel("link");
        // during a raid nobody is welcomed: the cards would flood the chat
        if (bot.guard.raid()) return;
        Bukkit.getScheduler().runTaskAsynchronously(bot.plugin, () -> {
            // somebody who was here before gets everything back at once
            long[] d = xp.get(m.getId());
            if (d != null) levelRoles(m, level(d[0]));
            if (bot.linkedPlayer(m.getId()) != null) {
                bot.syncMember(m.getId());
                if (talk != null) talk.sendMessage("👋 Vítej zpátky, " + m.getAsMention() + "! Účet máš pořád propojený, role už ti naskočily.")
                        .setAllowedMentions(EnumSet.of(Message.MentionType.USER)).queue(null, err -> {});
                return;
            }
            if (link != null) link.sendMessage("👋 " + m.getAsMention() + ", vítej! Propoj si účet se hrou podle návodu výše, pak uvidíš celý Discord.")
                    .setAllowedMentions(EnumSet.of(Message.MentionType.USER)).queue(msg -> msg.delete().queueAfter(3, TimeUnit.MINUTES, null, err -> {}), err -> {});
            try {
                byte[] png = welcomeCard(m.getEffectiveName(), m.getEffectiveAvatarUrl() + "?size=256", n);
                if (talk != null) talk.sendMessage("👋 Vítej " + m.getAsMention() + "!").addFiles(FileUpload.fromData(png, "vitej.png"))
                        .setAllowedMentions(EnumSet.of(Message.MentionType.USER)).queue(null, err -> {});
            } catch (Exception ignored) {
            }
        });
    }

    // ---------------------------------------------------------------- counting

    private synchronized void counting(MessageReceivedEvent e, String content) {
        if (!content.matches("\\d{1,7}")) {
            e.getMessage().delete().queue(null, err -> {});
            return;
        }
        int n = Integer.parseInt(content);
        String who = e.getAuthor().getId();
        if (n == count + 1 && !who.equals(lastCounter)) {
            count = n;
            lastCounter = who;
            lastCount = e.getMessageIdLong();
            boolean newRecord = n > record;
            if (newRecord) record = n;
            dirty = true;
            e.getMessage().addReaction(Emoji.fromUnicode(newRecord && n > 10 ? "🏆" : "✅")).queue(null, err -> {});
            if (n % 100 == 0) e.getChannel().sendMessage("🎉 **" + n + "!** Skvělá práce, počítejte dál!").queue(null, err -> {});
            return;
        }
        e.getMessage().addReaction(Emoji.fromUnicode("❌")).queue(null, err -> {});
        String why = who.equals(lastCounter) ? "nesmíš počítat dvakrát za sebou" : "další číslo bylo **" + (count + 1) + "**";
        e.getChannel().sendMessage("💥 " + e.getAuthor().getAsMention() + " to pokazil na **" + count + "** (" + why + "). Rekord: **" + record + "**. Začínáme znovu od **1**!")
                .setAllowedMentions(EnumSet.of(Message.MentionType.USER)).queue(null, err -> {});
        count = 0;
        lastCounter = null;
        lastCount = 0;
        dirty = true;
    }

    /** The message with the last number: deleting or changing it is a trap for the next one, so the bot says where the count is. */
    private volatile long lastCount;

    /** The text still is the last number. */
    boolean isCount(String text) {
        return text.trim().equals(String.valueOf(count));
    }

    void countTouched(long message) {
        if (message == 0 || message != lastCount) return;
        lastCount = 0;
        TextChannel c = bot.channel("counting");
        if (c != null) c.sendMessage("👀 Poslední číslo někdo smazal nebo upravil. Bylo to **" + count + "**, pokračuje se **" + (count + 1) + "**.").queue(null, err -> {});
    }

    MessageEmbed countingInfo() {
        return DiscordBot.card("🔢 Počítání").setColor(new Color(0x55D6FF)).setDescription("Počítáme společně od **1** nahoru, každý napíše jen další číslo.\n"
                + "• Nesmíš psát dvakrát za sebou.\n• Kdo se splete, začíná se znovu od 1.\n• Jiné zprávy než čísla bot maže.\n\nRekord: **" + record + "**").build();
    }

    // ---------------------------------------------------------------- the chat game

    private synchronized void gameTick() {
        if (!bot.connected() || !bot.readsMessages) return;
        TextChannel talk = bot.channel("talk");
        if (talk == null) return;
        long now = System.currentTimeMillis();
        if (gameAnswer != null && now > gameUntil) {
            String a = gameAnswer;
            gameAnswer = null;
            talk.sendMessage("⏰ Nikdo to nestihl. Správně bylo: **" + a + "**").queue(null, err -> {});
            return;
        }
        // only when people are actually chatting
        if (gameAnswer != null || now < nextGame || now - lastTalk > 15 * 60_000) return;
        nextGame = now + (40 + ThreadLocalRandom.current().nextInt(41)) * 60_000L;
        ThreadLocalRandom r = ThreadLocalRandom.current();
        String question;
        switch (r.nextInt(3)) {
            case 0 -> {
                String w = WORDS[r.nextInt(WORDS.length)];
                gameAnswer = w;
                question = "⚡ **Rychlík!** Kdo první napíše: `" + w + "`";
            }
            case 1 -> {
                String w = WORDS[r.nextInt(WORDS.length)];
                List<Character> c = new ArrayList<>();
                for (char ch : w.toCharArray()) c.add(ch);
                String mixed;
                do {
                    java.util.Collections.shuffle(c);
                    StringBuilder sb = new StringBuilder();
                    for (char ch : c) sb.append(ch);
                    mixed = sb.toString();
                } while (mixed.equals(w));
                gameAnswer = w;
                question = "🔀 **Přesmyčka!** Rozlušti slovo: `" + mixed + "`";
            }
            default -> {
                int a = 10 + r.nextInt(90), b = 10 + r.nextInt(90);
                boolean times = r.nextInt(3) == 0;
                if (times) b = 2 + r.nextInt(8);
                gameAnswer = String.valueOf(times ? a * b : a + b);
                question = "🧮 **Počty!** Kolik je `" + a + (times ? " × " : " + ") + b + "`?";
            }
        }
        gameUntil = now + 60_000;
        talk.sendMessage(question + "\n*Kdo odpoví první, dostane +50 XP (a s propojeným účtem 50 coinů). Máte minutu!*").queue(null, err -> {});
    }

    private void win(MessageReceivedEvent e) {
        e.getMessage().addReaction(Emoji.fromUnicode("🎉")).queue(null, err -> {});
        long[] d = xp.computeIfAbsent(e.getAuthor().getId(), k -> new long[3]);
        addXp(e.getMember(), d, 50);
        boolean linked = bot.linkedPlayer(e.getAuthor().getId()) != null;
        if (linked) bot.giveCoins(e.getAuthor().getId(), 50, "Discord minihra");
        e.getChannel().sendMessage("🎉 " + e.getAuthor().getAsMention() + " byl nejrychlejší! **+50 XP**" + (linked ? " a **50 coinů** ve hře." : "."))
                .setAllowedMentions(EnumSet.of(Message.MentionType.USER)).queue(null, err -> {});
    }

    MessageEmbed levelsInfo() {
        StringBuilder roles = new StringBuilder();
        for (Object[] r : LEVEL_ROLES) roles.append("Level **").append(r[0]).append("**: ").append(r[1]).append("\n");
        return DiscordBot.card("🆙 Levely").setColor(new Color(0xFECA57)).setDescription("Za psaní na Discordu dostáváš **XP** (jednou za minutu 15 až 25 XP).\n"
                + "Za každý nový level dostaneš ve hře **level × 25 coinů**: když máš propojený účet.\n\n" + roles
                + "\n`/rank`: tvoje karta · `/toplevel`: nejaktivnější\n\nV chatu se občas objeví **minihra**: kdo odpoví první, vyhrává.").build();
    }
}
