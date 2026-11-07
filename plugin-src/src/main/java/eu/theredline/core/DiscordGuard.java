package eu.theredline.core;

import net.dv8tion.jda.api.Permission;
import net.dv8tion.jda.api.audit.ActionType;
import net.dv8tion.jda.api.audit.AuditLogEntry;
import net.dv8tion.jda.api.entities.Guild;
import net.dv8tion.jda.api.entities.Member;
import net.dv8tion.jda.api.entities.Message;
import net.dv8tion.jda.api.entities.Role;
import net.dv8tion.jda.api.entities.channel.concrete.TextChannel;
import net.dv8tion.jda.api.events.guild.GuildAuditLogEntryCreateEvent;
import net.dv8tion.jda.api.events.guild.member.GuildMemberJoinEvent;
import net.dv8tion.jda.api.events.message.MessageReceivedEvent;
import net.dv8tion.jda.api.hooks.ListenerAdapter;
import net.dv8tion.jda.api.utils.MarkdownSanitizer;

import java.time.Duration;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;

/**
 * What the bot can do to keep the Discord safe. Stricter server settings on start; for members: spam, mass pings,
 * invite and scam links are deleted and repeat offenders timed out; a wave of joins raises the verification level;
 * and anyone with rights who starts deleting channels and roles, banning or making webhooks in bulk (a stolen
 * account or bot) loses their roles at once. Everything goes to the security log with a ping for the admins.
 * The team is never affected by the message filters, the owner never by anything.
 */
final class DiscordGuard extends ListenerAdapter {
    private static final Pattern INVITE = Pattern.compile("(?i)(discord\\.gg|discord(app)?\\.com/invite)/([a-z0-9-]+)");
    private static final Pattern SCAM = Pattern.compile("(?i)(free\\s*nitro|nitro\\s*zdarma|nitro\\s*free|steam\\s*gift|gift\\s*steam|d[il1]sc[o0]rd-?(nitro|gift|app)\\.|stea[mn]c[o0]mm?un[il1]ty\\.(?!com)|airdrop.*(claim|wallet))");
    /** Rights @everyone must never have. */
    private static final EnumSet<Permission> NEVER = EnumSet.of(Permission.ADMINISTRATOR, Permission.MANAGE_SERVER, Permission.MANAGE_ROLES, Permission.MANAGE_CHANNEL,
            Permission.MANAGE_WEBHOOKS, Permission.BAN_MEMBERS, Permission.KICK_MEMBERS, Permission.MODERATE_MEMBERS, Permission.MESSAGE_MENTION_EVERYONE, Permission.MESSAGE_MANAGE, Permission.VIEW_AUDIT_LOGS);

    private final DiscordBot bot;
    private final Map<Long, Deque<Long>> recentMessages = new ConcurrentHashMap<>();
    private final Map<Long, String> lastText = new ConcurrentHashMap<>();
    private final Map<Long, Integer> sameText = new ConcurrentHashMap<>();
    private final Map<Long, Integer> strikes = new ConcurrentHashMap<>();
    private final Deque<Long> joins = new ArrayDeque<>();
    private final Map<String, Deque<Long>> actions = new ConcurrentHashMap<>();
    private volatile long raidUntil;
    private Guild.VerificationLevel beforeRaid;

    DiscordGuard(DiscordBot bot) {
        this.bot = bot;
    }

    // ---------------------------------------------------------------- settings

    /** Safe defaults for the server; each one only if the bot has the right to set it. */
    void harden() {
        Guild g = bot.guild;
        try {
            var m = g.getManager();
            boolean change = false;
            if (g.getVerificationLevel().getKey() < Guild.VerificationLevel.MEDIUM.getKey()) {
                m = m.setVerificationLevel(Guild.VerificationLevel.MEDIUM);
                change = true;
            }
            if (g.getExplicitContentLevel() != Guild.ExplicitContentLevel.ALL) {
                m = m.setExplicitContentLevel(Guild.ExplicitContentLevel.ALL);
                change = true;
            }
            if (g.getDefaultNotificationLevel() != Guild.NotificationLevel.MENTIONS_ONLY) {
                m = m.setDefaultNotificationLevel(Guild.NotificationLevel.MENTIONS_ONLY);
                change = true;
            }
            if (change) m.complete();
        } catch (Exception ex) {
            bot.plugin.getLogger().info("Discord: could not tighten the server settings (the bot needs Manage Server): " + ex.getMessage());
        }
        try {
            Role everyone = g.getPublicRole();
            EnumSet<Permission> bad = EnumSet.copyOf(NEVER);
            bad.retainAll(everyone.getPermissions());
            if (!bad.isEmpty()) everyone.getManager().revokePermissions(bad).complete();
        } catch (Exception ex) {
            bot.plugin.getLogger().info("Discord: could not limit @everyone: " + ex.getMessage());
        }
        // who could wreck the server: for the owner to check
        StringBuilder admins = new StringBuilder();
        for (Role r : g.getRoles()) if (r.hasPermission(Permission.ADMINISTRATOR) && !r.isManaged()) admins.append(MarkdownSanitizer.escape(r.getName())).append(", ");
        // only when it changed (it used to be repeated on every start)
        String list = admins.length() > 0 ? admins.substring(0, admins.length() - 2) : "";
        if (!list.equals(bot.plugin.getConfig().getString("discord.guard.admin-roles", ""))) {
            if (!list.isEmpty()) bot.logs.log("log-security", "ℹ Role s právem Administrator: " + list);
            bot.plugin.getServer().getScheduler().runTask(bot.plugin, () -> {
                bot.plugin.getConfig().set("discord.guard.admin-roles", list);
                bot.plugin.saveConfig();
            });
        }
    }

    /** The same alert again within this time is dropped. */
    private static final long ALERT_REPEAT_MS = 30 * 60_000L;
    private final Map<String, Long> lastAlert = new ConcurrentHashMap<>();

    void alert(String text) {
        TextChannel c = bot.channel("log-security");
        if (c == null) return;
        long now = System.currentTimeMillis();
        Long before = lastAlert.put(text, now);
        if (before != null && now - before < ALERT_REPEAT_MS) return;
        StringBuilder ping = new StringBuilder();
        for (Rank r : new Rank[]{Rank.FOUNDER, Rank.MANAGEMENT, Rank.ADMIN}) if (bot.roles.containsKey(r.name())) ping.append("<@&").append(bot.roles.get(r.name())).append("> ");
        c.sendMessage(ping + "\n🚨 " + text).setAllowedMentions(EnumSet.of(Message.MentionType.ROLE)).queue(null, err -> {});
    }

    private boolean trusted(Member m) {
        return m == null || m.isOwner() || m.hasPermission(Permission.ADMINISTRATOR) || bot.isStaff(m, Rank.FOUNDER, Rank.MANAGEMENT, Rank.ADMIN, Rank.MOD, Rank.HELPER);
    }

    // ---------------------------------------------------------------- messages

    @Override
    public void onMessageReceived(MessageReceivedEvent e) {
        if (!bot.ready || !e.isFromGuild()) return;
        Message msg = e.getMessage();
        // webhooks don't have rights of their own: a ping from one is an attack
        if (e.isWebhookMessage()) {
            if (msg.getContentRaw().contains("@everyone") || msg.getContentRaw().contains("@here")) {
                msg.delete().queue(null, err -> {});
                alert("Webhook v <#" + e.getChannel().getId() + "> se pokusil pingnout všechny. Zpráva smazána, zkontroluj webhooky toho kanálu.");
            }
            return;
        }
        if (e.getAuthor().isBot() || trusted(e.getMember())) return;
        long u = e.getAuthor().getIdLong(), now = System.currentTimeMillis();
        String text = msg.getContentRaw();
        String why = null;
        boolean serious = false;
        if (SCAM.matcher(text).find()) {
            why = "podvodný odkaz";
            serious = true;
        } else if (text.contains("@everyone") || text.contains("@here")) {
            why = "ping všech";
            serious = true;
        } else if (msg.getMentions().getUsers().size() >= 5 || msg.getMentions().getRoles().size() >= 2) {
            why = "hromadné pingy";
            serious = true;
        } else if (foreignInvite(text)) {
            why = "pozvánka na cizí Discord";
        }
        Long counting = bot.channels.get("counting");
        if (why == null && (counting == null || counting != e.getChannel().getIdLong())) {
            Deque<Long> times = recentMessages.computeIfAbsent(u, k -> new ArrayDeque<>());
            synchronized (times) {
                times.addLast(now);
                while (!times.isEmpty() && now - times.peekFirst() > 6000) times.removeFirst();
                if (times.size() >= 6) why = "spam";
            }
            if (!text.isBlank() && text.equalsIgnoreCase(lastText.get(u))) {
                if (sameText.merge(u, 1, Integer::sum) >= 3) why = "opakování stejné zprávy";
            } else sameText.remove(u);
            lastText.put(u, text);
        }
        if (why == null) {
            swearing(msg, e.getAuthor().getIdLong(), e.getMember());
            return;
        }
        msg.delete().queue(null, err -> {});
        int s = strikes.merge(u, 1, Integer::sum);
        Member m = e.getMember();
        boolean timeout = serious || s >= 2;
        if (timeout && m != null && bot.guild.getSelfMember().canInteract(m)) m.timeoutFor(Duration.ofMinutes(serious ? 60 : 10)).reason("Automod: " + why).queue(null, err -> {});
        String snippet = MarkdownSanitizer.escape(text.length() > 300 ? text.substring(0, 300) + "…" : text).replace("@", "@​");
        bot.logs.log("log-security", "🛡 " + e.getAuthor().getAsMention() + " v <#" + e.getChannel().getId() + ">: **" + why + "**" + (timeout ? ", timeout" : ", smazáno") + "\n> " + snippet);
    }

    /** People edit a message into something worse too. */
    @Override
    public void onMessageUpdate(net.dv8tion.jda.api.events.message.MessageUpdateEvent e) {
        if (!bot.ready || !e.isFromGuild() || e.getAuthor().isBot() || e.getMessage().isWebhookMessage() || trusted(e.getMember())) return;
        swearing(e.getMessage(), e.getAuthor().getIdLong(), e.getMember());
    }

    private final Map<Long, Long> lastReview = new ConcurrentHashMap<>();

    /** The same judge as the game's chat: sure = deleted and counted, unsure = a report for the team, the message stays. */
    private void swearing(Message msg, long u, Member m) {
        // what isn't the person's own words: links, pings, custom emoji
        String words = msg.getContentRaw().replaceAll("https?://\\S+|<a?:\\w+:\\d+>|<[@#][!&]?\\d+>", " ");
        boolean aimed = !msg.getMentions().getUsers().isEmpty() || msg.getReferencedMessage() != null;
        ChatFilter.Level lv = ChatFilter.check(words, aimed);
        String snippet = MarkdownSanitizer.escape(words.length() > 300 ? words.substring(0, 300) + "…" : words).replace("@", "@​");
        if (lv == ChatFilter.Level.REVIEW) {
            long now = System.currentTimeMillis();
            Long last = lastReview.get(u);
            if (last != null && now - last < 60_000L) return;
            lastReview.put(u, now);
            bot.reviewSwearing(u, msg.getChannel().getIdLong(), msg.getIdLong(), msg.getJumpUrl(), snippet);
            return;
        }
        if (lv != ChatFilter.Level.INSULT && lv != ChatFilter.Level.HATE) return;
        boolean hate = lv == ChatFilter.Level.HATE;
        msg.delete().queue(null, err -> {});
        int s = strikes.merge(u, 1, Integer::sum);
        boolean timeout = hate || s >= 2;
        if (timeout && m != null && bot.guild.getSelfMember().canInteract(m)) m.timeoutFor(Duration.ofMinutes(hate ? 60 : 10)).reason("Automod: " + (hate ? "nenávist" : "urážka")).queue(null, err -> {});
        msg.getChannel().sendMessage("<@" + u + "> tvoje zpráva šla pryč, urážky a nenávist tu nemají místo." + (timeout ? " Máš na chvíli stopku." : " Příště dostaneš stopku."))
                .setAllowedMentions(EnumSet.of(Message.MentionType.USER)).queue(w -> w.delete().queueAfter(8, java.util.concurrent.TimeUnit.SECONDS, null, err -> {}), err -> {});
        bot.logs.log("log-security", "🛡 <@" + u + "> v <#" + msg.getChannel().getId() + ">: **" + (hate ? "nenávist" : "urážka") + "**" + (timeout ? ", timeout" : ", smazáno") + "\n> " + snippet);
    }

    private boolean foreignInvite(String text) {
        var m = INVITE.matcher(text);
        while (m.find()) if (!DiscordBot.INVITE.endsWith("/" + m.group(3))) return true;
        return false;
    }

    // ---------------------------------------------------------------- raids

    @Override
    public void onGuildMemberJoin(GuildMemberJoinEvent e) {
        if (!bot.ready) return;
        long now = System.currentTimeMillis();
        int n;
        synchronized (joins) {
            joins.addLast(now);
            while (!joins.isEmpty() && now - joins.peekFirst() > 30_000) joins.removeFirst();
            n = joins.size();
        }
        if (n >= 8 && now > raidUntil) {
            raidUntil = now + 10 * 60_000L;
            Guild g = e.getGuild();
            beforeRaid = g.getVerificationLevel();
            g.getManager().setVerificationLevel(Guild.VerificationLevel.VERY_HIGH).queue(ok -> bot.plugin.getServer().getScheduler().runTaskLater(bot.plugin, () -> {
                if (beforeRaid != null) g.getManager().setVerificationLevel(beforeRaid).queue(null, err -> {});
            }, 20L * 60 * 10), err -> {});
            alert("Možný raid: " + n + " nových členů za 30 sekund. Na 10 minut je zapnuté nejvyšší ověření (telefon).");
        }
    }

    // ---------------------------------------------------------------- bulk damage by someone with rights

    private static int limit(ActionType t) {
        return switch (t) {
            case CHANNEL_DELETE, ROLE_DELETE -> 3;
            case WEBHOOK_CREATE -> 3;
            case BAN, KICK -> 5;
            default -> 0;
        };
    }

    @Override
    public void onGuildAuditLogEntryCreate(GuildAuditLogEntryCreateEvent e) {
        if (!bot.ready) return;
        AuditLogEntry entry = e.getEntry();
        long actor = entry.getUserIdLong();
        boolean self = actor == e.getJDA().getSelfUser().getIdLong();
        ActionType t = entry.getType();
        // the bot makes and deletes ticket channels all the time: only what others do is logged
        if (!self && logged(t)) bot.logs.log("log-discord", "📝 <@" + actor + ">, " + t.name() + " (`" + entry.getTargetId() + "`)" + (entry.getReason() == null ? "" : ", " + MarkdownSanitizer.escape(entry.getReason())));
        if (self) return;
        if (t == ActionType.ROLE_UPDATE || t == ActionType.ROLE_CREATE) {
            Role r = e.getGuild().getRoleById(entry.getTargetIdLong());
            if (r != null && r.hasPermission(Permission.ADMINISTRATOR) && !isOwner(e.getGuild(), actor)) alert("<@" + actor + "> dal roli **" + MarkdownSanitizer.escape(r.getName()) + "** právo Administrator.");
        }
        int max = limit(t);
        if (max == 0 || isOwner(e.getGuild(), actor)) return;
        long now = System.currentTimeMillis();
        Deque<Long> times = actions.computeIfAbsent(actor + ":" + t.name(), k -> new ArrayDeque<>());
        int n;
        synchronized (times) {
            times.addLast(now);
            while (!times.isEmpty() && now - times.peekFirst() > 60_000) times.removeFirst();
            n = times.size();
        }
        if (n >= max) disarm(e.getGuild(), actor, t, n);
    }

    private static boolean logged(ActionType t) {
        return List.of(ActionType.BAN, ActionType.UNBAN, ActionType.KICK, ActionType.CHANNEL_CREATE, ActionType.CHANNEL_DELETE, ActionType.CHANNEL_UPDATE, ActionType.ROLE_CREATE,
                ActionType.ROLE_DELETE, ActionType.ROLE_UPDATE, ActionType.MEMBER_ROLE_UPDATE, ActionType.WEBHOOK_CREATE, ActionType.WEBHOOK_REMOVE, ActionType.GUILD_UPDATE,
                ActionType.BOT_ADD, ActionType.INVITE_CREATE, ActionType.MESSAGE_BULK_DELETE).contains(t);
    }

    private static boolean isOwner(Guild g, long id) {
        return g.getOwnerIdLong() == id;
    }

    /** Takes away every role the bot can, so the damage stops; the owner decides the rest. */
    private void disarm(Guild g, long actor, ActionType t, int n) {
        g.retrieveMemberById(actor).queue(m -> {
            List<Role> can = m.getRoles().stream().filter(g.getSelfMember()::canInteract).toList();
            boolean all = can.size() == m.getRoles().size() && g.getSelfMember().canInteract(m);
            if (!can.isEmpty()) g.modifyMemberRoles(m, List.of(), can).reason("Ochrana: hromadná akce " + t.name()).queue(null, err -> {});
            alert("<@" + actor + "> udělal " + n + "× **" + t.name() + "** za minutu. " + (all ? "Bot mu odebral všechny role." : "Bot nemá dost vysokou roli, aby ho zastavil, **zasáhni hned!**"));
        }, err -> alert("<@" + actor + "> udělal " + n + "× **" + t.name() + "** za minutu, ale bot ho nemůže zastavit, **zasáhni hned!**"));
    }
}
