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
    /** Strikes and when the last one was: a day without trouble wipes them. */
    private final Map<Long, long[]> strikes = new ConcurrentHashMap<>();
    /** Invite codes known to lead to this very Discord. */
    private final java.util.Set<String> ourInvites = ConcurrentHashMap.newKeySet();
    /** Who has just been disarmed: one alert, not one for every channel they still managed to delete. */
    private final Map<Long, Long> disarmed = new ConcurrentHashMap<>();
    private final Deque<Long> joins = new ArrayDeque<>();
    private final Map<String, Deque<Long>> actions = new ConcurrentHashMap<>();
    private volatile long raidUntil;

    DiscordGuard(DiscordBot bot) {
        this.bot = bot;
    }

    // ---------------------------------------------------------------- settings

    /** Safe defaults for the server; each one only if the bot has the right to set it. */
    void harden() {
        Guild g = bot.guild;
        // the server was restarted in the middle of a raid: the strictest verification must not stay on for good
        String before = bot.plugin.getConfig().getString(RAID);
        if (before != null && System.currentTimeMillis() > raidUntil) calm(g, before);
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

    private static final String RAID = "discord.guard.before-raid";

    /** The raid is over: the verification level from before it. */
    private void calm(Guild g, String level) {
        try {
            g.getManager().setVerificationLevel(Guild.VerificationLevel.valueOf(level)).queue(ok -> rememberRaid(null), err -> {});
        } catch (IllegalArgumentException ex) {
            rememberRaid(null);
        }
    }

    private void rememberRaid(String level) {
        bot.plugin.getServer().getScheduler().runTask(bot.plugin, () -> {
            bot.plugin.getConfig().set(RAID, level);
            bot.plugin.saveConfig();
        });
    }

    /** A wave of joins is going on: no welcome cards for it. */
    boolean raid() {
        return System.currentTimeMillis() < raidUntil;
    }

    private int strike(long user) {
        long now = System.currentTimeMillis();
        return (int) strikes.compute(user, (k, v) -> v == null || now - v[1] > 24 * 3600_000L ? new long[]{1, now} : new long[]{v[0] + 1, now})[0];
    }

    /** What was deleted from whom, as long as it counts: a timeout is for all of it, not only for the last message. */
    private final Map<Long, List<String>> deleted = new ConcurrentHashMap<>();

    /** Remembers one more deleted message and gives the ones before it, ready for the log. */
    private String earlier(long user, int count, String why, String snippet) {
        StringBuilder out = new StringBuilder();
        deleted.compute(user, (k, v) -> {
            List<String> l = v == null || count <= 1 ? new java.util.ArrayList<>() : v;
            if (!l.isEmpty()) out.append("\nPředtím:");
            for (String s : l) out.append("\n> ").append(s);
            l.add("**" + why + "**: " + (snippet.length() > 150 ? snippet.substring(0, 150) + "…" : snippet).replace('\n', ' '));
            if (l.size() > 5) l.remove(0);
            return l;
        });
        return out.toString();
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
        String why = serious(msg, text);
        if (why != null) {
            punish(msg, e.getMember(), why, true);
            return;
        }
        Long counting = bot.channels.get("counting");
        if (counting == null || counting != e.getChannel().getIdLong()) {
            // only the last few seconds matter: what piled up from everybody else goes
            if (recentMessages.size() > 2000) recentMessages.clear();
            if (lastText.size() > 2000) {
                lastText.clear();
                sameText.clear();
            }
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
        if (why != null) {
            punish(msg, e.getMember(), why, false);
            return;
        }
        foreignInvite(msg, e.getMember());
        swearing(msg, u, e.getMember());
    }

    /** What nobody does by mistake. A whole word, so that an address like me@heretic.com is no ping. */
    private static final Pattern EVERYONE = Pattern.compile("(?<![\\p{L}0-9_.])@(everyone|here)\\b");

    private static String serious(Message msg, String text) {
        if (SCAM.matcher(text).find()) return "podvodný odkaz";
        if (EVERYONE.matcher(text).find()) return "ping všech";
        if (msg.getMentions().getUsers().size() >= 5 || msg.getMentions().getRoles().size() >= 2) return "hromadné pingy";
        return null;
    }

    /** Deleted and logged; an hour of silence for the serious things, ten minutes for a second small one within a day. */
    private void punish(Message msg, Member m, String why, boolean serious) {
        String text = msg.getContentRaw();
        msg.delete().queue(null, err -> {});
        int count = strike(msg.getAuthor().getIdLong());
        boolean timeout = count >= 2 || serious;
        if (timeout && m != null && bot.guild.getSelfMember().canInteract(m)) m.timeoutFor(Duration.ofMinutes(serious ? 60 : 10)).reason("Automod: " + why).queue(null, err -> {});
        String snippet = MarkdownSanitizer.escape(text.length() > 300 ? text.substring(0, 300) + "…" : text).replace("@", "@​");
        bot.logs.log("log-security", "🛡 " + msg.getAuthor().getAsMention() + " v <#" + msg.getChannel().getId() + ">: **" + why + "**" + (timeout ? ", timeout" : ", smazáno") + "\n> " + snippet
                + earlier(msg.getAuthor().getIdLong(), count, why, snippet));
    }

    /** People edit a message into something worse too. */
    @Override
    public void onMessageUpdate(net.dv8tion.jda.api.events.message.MessageUpdateEvent e) {
        if (!bot.ready || !e.isFromGuild() || e.getAuthor().isBot() || e.getMessage().isWebhookMessage() || trusted(e.getMember())) return;
        String why = serious(e.getMessage(), e.getMessage().getContentRaw());
        if (why != null) {
            punish(e.getMessage(), e.getMember(), why, true);
            return;
        }
        foreignInvite(e.getMessage(), e.getMember());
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
        int count = strike(u);
        boolean timeout = count >= 2 || hate;
        if (timeout && m != null && bot.guild.getSelfMember().canInteract(m)) m.timeoutFor(Duration.ofMinutes(hate ? 60 : 10)).reason("Automod: " + (hate ? "nenávist" : "urážka")).queue(null, err -> {});
        msg.getChannel().sendMessage("<@" + u + "> tvoje zpráva šla pryč, urážky a nenávist tu nemají místo." + (timeout ? " Máš na chvíli stopku." : " Příště dostaneš stopku."))
                .setAllowedMentions(EnumSet.of(Message.MentionType.USER)).queue(w -> w.delete().queueAfter(8, java.util.concurrent.TimeUnit.SECONDS, null, err -> {}), err -> {});
        bot.logs.log("log-security", "🛡 <@" + u + "> v <#" + msg.getChannel().getId() + ">: **" + (hate ? "nenávist" : "urážka") + "**" + (timeout ? ", timeout" : ", smazáno") + "\n> " + snippet
                + earlier(u, count, hate ? "nenávist" : "urážka", snippet));
    }

    /** Invites to other Discords go. Discord itself says where a code leads: members may share the ones to here. */
    private void foreignInvite(Message msg, Member member) {
        java.util.Set<String> codes = new java.util.LinkedHashSet<>();
        var m = INVITE.matcher(msg.getContentRaw());
        while (m.find() && codes.size() < 3) if (!ourInvites.contains(m.group(3))) codes.add(m.group(3));
        var done = new java.util.concurrent.atomic.AtomicBoolean();
        for (String code : codes) net.dv8tion.jda.api.entities.Invite.resolve(bot.jda, code).queue(inv -> {
            if (inv.getGuild() != null && inv.getGuild().getIdLong() == bot.guild.getIdLong()) ourInvites.add(code);
            else if (!done.getAndSet(true)) punish(msg, member, "pozvánka na cizí Discord", false);
        }, err -> {
            // the code leads nowhere (or Discord is not answering now)
        });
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
            // a second wave before the first one was over: the level from before both
            String saved = bot.plugin.getConfig().getString(RAID);
            String before = saved != null ? saved : g.getVerificationLevel().name();
            rememberRaid(before);
            g.getManager().setVerificationLevel(Guild.VerificationLevel.VERY_HIGH).queue(ok -> bot.plugin.getServer().getScheduler().runTaskLater(bot.plugin, () -> {
                if (!raid()) calm(g, before);
            }, 20L * 60 * 10 + 100), err -> {});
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
        if (t == ActionType.MEMBER_UPDATE) {
            var out = entry.getChangeByKey(net.dv8tion.jda.api.audit.AuditLogKey.MEMBER_TIME_OUT);
            if (out != null) bot.logs.log("log-discord", (out.getNewValue() == null ? "🔊 <@" + actor + "> zrušil timeout: " : "⏳ <@" + actor + "> dal timeout: ") + "<@" + entry.getTargetId() + ">"
                    + (entry.getReason() == null ? "" : ", " + MarkdownSanitizer.escape(entry.getReason())));
        }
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
        long now = System.currentTimeMillis();
        Long before = disarmed.get(actor);
        boolean told = before != null && now - before < 60_000;
        if (!told) disarmed.put(actor, now);
        g.retrieveMemberById(actor).queue(m -> {
            List<Role> can = m.getRoles().stream().filter(g.getSelfMember()::canInteract).toList();
            boolean all = can.size() == m.getRoles().size() && g.getSelfMember().canInteract(m);
            if (!can.isEmpty()) g.modifyMemberRoles(m, List.of(), can).reason("Ochrana: hromadná akce " + t.name()).queue(null, err -> {});
            if (!told) alert("<@" + actor + "> udělal " + n + "× **" + t.name() + "** za minutu. " + (all ? "Bot mu odebral všechny role." : "Bot nemá dost vysokou roli, aby ho zastavil, **zasáhni hned!**"));
        }, err -> {
            if (!told) alert("<@" + actor + "> udělal " + n + "× **" + t.name() + "** za minutu, ale bot ho nemůže zastavit, **zasáhni hned!**");
        });
    }
}
