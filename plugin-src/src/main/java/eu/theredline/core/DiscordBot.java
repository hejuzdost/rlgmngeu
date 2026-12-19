package eu.theredline.core;

import net.dv8tion.jda.api.EmbedBuilder;
import net.dv8tion.jda.api.JDA;
import net.dv8tion.jda.api.JDABuilder;
import net.dv8tion.jda.api.Permission;
import net.dv8tion.jda.api.components.actionrow.ActionRow;
import net.dv8tion.jda.api.components.buttons.Button;
import net.dv8tion.jda.api.components.label.Label;
import net.dv8tion.jda.api.components.textinput.TextInput;
import net.dv8tion.jda.api.components.textinput.TextInputStyle;
import net.dv8tion.jda.api.entities.Activity;
import net.dv8tion.jda.api.entities.Guild;
import net.dv8tion.jda.api.entities.Member;
import net.dv8tion.jda.api.entities.Message;
import net.dv8tion.jda.api.entities.MessageEmbed;
import net.dv8tion.jda.api.entities.Role;
import net.dv8tion.jda.api.entities.channel.concrete.Category;
import net.dv8tion.jda.api.entities.channel.concrete.TextChannel;
import net.dv8tion.jda.api.entities.emoji.Emoji;
import net.dv8tion.jda.api.events.guild.member.GuildMemberJoinEvent;
import net.dv8tion.jda.api.events.interaction.ModalInteractionEvent;
import net.dv8tion.jda.api.events.interaction.command.SlashCommandInteractionEvent;
import net.dv8tion.jda.api.events.interaction.component.ButtonInteractionEvent;
import net.dv8tion.jda.api.events.message.MessageReceivedEvent;
import net.dv8tion.jda.api.events.session.ReadyEvent;
import net.dv8tion.jda.api.events.session.ShutdownEvent;
import net.dv8tion.jda.api.hooks.ListenerAdapter;
import net.dv8tion.jda.api.interactions.commands.DefaultMemberPermissions;
import net.dv8tion.jda.api.interactions.commands.OptionType;
import net.dv8tion.jda.api.interactions.commands.build.SubcommandData;
import net.dv8tion.jda.api.interactions.commands.build.Commands;
import net.dv8tion.jda.api.interactions.commands.build.OptionData;
import net.dv8tion.jda.api.interactions.modals.ModalMapping;
import net.dv8tion.jda.api.modals.Modal;
import net.dv8tion.jda.api.requests.CloseCode;
import net.dv8tion.jda.api.requests.GatewayIntent;
import net.dv8tion.jda.api.utils.FileUpload;
import net.dv8tion.jda.api.utils.MarkdownSanitizer;
import net.dv8tion.jda.api.utils.messages.MessageRequest;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;

import java.awt.Color;
import java.io.File;
import java.security.SecureRandom;
import java.text.Normalizer;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.ToLongFunction;

/**
 * The RLGMNG Discord bot (JDA), running inside the plugin. On every start it puts the Discord server into
 * shape: one look for every category and channel (info, community, support, team), the roles with their
 * colours, order and moderation rights, and the info posts (welcome, rules, VIP, forms) which it keeps up to
 * date by editing them. After that it posts logs (staff actions, reports with a staff ping, bugs with the
 * screenshot, anticheat, game chat), the ban list, VIP announcements and a live status message; answers
 * questions in the helper channel (and with /pomoc); takes reports, bug reports and ban appeals through
 * forms; puts voting reactions and a discussion thread under every suggestion; links Minecraft and Discord
 * accounts (/link in game, /link on Discord, 500 coins once) and keeps the linked members' roles and
 * nicknames in step with their rank. Turned off while {@code discord.token} in config.yml is empty.
 * Reading questions needs the "Message Content Intent" (Discord developer portal - Bot); without it the
 * bot still runs and answers through /pomoc.
 */
public final class DiscordBot extends ListenerAdapter implements Listener {
    static final String INVITE = "https://discord.rlgmng.eu";
    static final Color RED = new Color(0xE0283C), DARK = new Color(0x2B2D31);
    static final String FOOTER = "RLGMNG.eu · " + Text.SITE;

    /** How a channel may be used by the public. */
    private enum Use { READ, TALK, STAFF, READ_TEAM, ADMIN }

    private record Ch(String key, String name, String topic, Use use, int slowmode, String... oldNames) {}

    /** Who sees a category: everyone (only until they link: the start), linked members, or the team. */
    private enum Vis { START, MEMBERS, TEAM, LOGS }

    private record Cat(String key, String name, Vis vis, List<Ch> channels, String... oldNames) {}

    private static final List<Cat> LAYOUT = List.of(
            new Cat("start", "🔗 START", Vis.START, List.of(
                    new Ch("joinguide", "👋・vitej-a-pripoj-se", "Vítej! Jak se připojit na server, IP adresa a co dál.", Use.READ, 0),
                    new Ch("link", "🔗・propojeni-uctu", "Propoj si účet se hrou a odemkni celý Discord: ve hře /link, tady /link <kód>.", Use.READ, 0))),
            new Cat("info", "📌 INFORMACE", Vis.MEMBERS, List.of(
                    new Ch("welcome", "👋・vitejte", "Vítej na RLGMNG.eu, adresa, jak začít a kde co najdeš.", Use.READ, 0),
                    new Ch("rules", "📜・pravidla", "Pravidla serveru i Discordu. Hraním s nimi souhlasíš.", Use.READ, 0),
                    new Ch("news", "📢・oznameni", "Novinky, aktualizace a eventy.", Use.READ, 0),
                    new Ch("changelog", "📝・changelog", "Každá změna na serveru, jak přibývá (z GitHubu).", Use.READ, 0),
                    new Ch("roles", "🎭・role", "Vyber si role, upozornění a oblíbené hry.", Use.READ, 0),
                    new Ch("status", "📊・stav-serveru", "Živý stav serveru, kdo hraje, TPS.", Use.READ, 0),
                    new Ch("vip", "💎・vip", "Ceny a výhody VIP a VIP+, jak je koupit.", Use.READ, 0),
                    new Ch("vipnew", "🎉・nove-vip", "Kdo si koupil nebo dostal VIP a VIP+. Díky za podporu!", Use.READ, 0),
                    new Ch("banlist", "🚫・banlist", "Kdo dostal ban a proč. Odvolání přes ticket.", Use.READ, 0)), "RLGMNG"),
            new Cat("community", "💬 KOMUNITA", Vis.MEMBERS, List.of(
                    new Ch("talk", "💬・chat", "Pokec o čemkoli. Buď slušný. Občas tu bot spustí minihru.", Use.TALK, 3),
                    new Ch("commands", "🤖・prikazy", "Příkazy bota: /stats, /top, /rank, /toplevel, /online, /pomoc.", Use.TALK, 0),
                    new Ch("shots", "📸・screenshoty", "Ukaž své stavby a nejlepší momenty ze hry.", Use.TALK, 10),
                    new Ch("giveaway", "🎁・giveaway", "Soutěže o VIP, coiny a další ceny.", Use.READ, 0),
                    new Ch("vote", "🗳・hlasovani", "Hlasuj za server na CraftListu každé 2 hodiny, za každý hlas bedna zdarma ve hře.", Use.READ, 0),
                    new Ch("levels", "🆙・levely", "Kdo dosáhl nového levelu za aktivitu.", Use.READ, 0),
                    new Ch("counting", "🔢・pocitani", "Počítáme společně od 1, každý jen další číslo.", Use.TALK, 0))),
            new Cat("rooms", "🔊 ROOMKY", Vis.MEMBERS, List.of(
                    new Ch("roomguide", "📖・jak-na-roomky", "Jak si udělat vlastní hlasovou roomku a pozvat do ní kamarády.", Use.READ, 0))),
            new Cat("support", "🆘 PODPORA", Vis.MEMBERS, List.of(
                    new Ch("tickets", "🎫・tickety", "Bug, odvolání, VIP, report, podpora…, otevři ticket.", Use.READ, 0, "🐞・nahlasit-bug"),
                    new Ch("helper", "❓・pomocnik", "Klikni na Zeptat se nebo napiš /pomoc, odpověď uvidíš jen ty. Když bot neví, nabídne ti ticket.", Use.READ, 0),
                    new Ch("ideas", "💡・navrhy", "Tvůj nápad na vylepšení. Hlasuj 👍/👎, diskuze ve vlákně.", Use.TALK, 60))),
            new Cat("team", "🔒 TÝM", Vis.TEAM, List.of(
                    new Ch("rights", "⚖・prava", "Co který rank může a nemůže. Vidí tým a buildeři.", Use.READ_TEAM, 0),
                    new Ch("teamcmds", "⌨・prikazy-tymu", "Příkazy týmu ve hře podle ranku. Vidí tým a buildeři.", Use.READ_TEAM, 0),
                    new Ch("admin", "🛠・admin-menu", "Ban, mute, alty a informace o hráčích, tlačítky. Odpovědi vidíš jen ty.", Use.STAFF, 0),
                    new Ch("reports", "🚩・reporty", "Reporty ze hry, převezmi tlačítkem.", Use.STAFF, 0),
                    new Ch("bugs", "🐞・bugy", "Hlášení chyb ze hry s celým záznamem. Převzít a uzavřít je jde ve hře: /bugs.", Use.STAFF, 0),
                    new Ch("appeals", "🔨・odvolani-tym", "Starší odvolání (nová chodí jako tickety).", Use.STAFF, 0),
                    new Ch("anticheat", "🛡・anticheat", "Upozornění anticheatu.", Use.STAFF, 0)), "RLGMNG・Tým"),
            new Cat("tickets", "🎫 TICKETY", Vis.TEAM, List.of()),
            new Cat("logs", "📜 LOGY", Vis.LOGS, List.of(
                    new Ch("log-security", "🚨・bezpecnost", "Automod, raidy a hromadné akce, co zachytila ochrana.", Use.STAFF, 0),
                    new Ch("log-punish", "🔨・tresty", "Bany, kicky, muty a warny ze hry.", Use.STAFF, 0),
                    new Ch("staff", "📋・staff-log", "Akce týmu ve hře. Jen pro adminy.", Use.ADMIN, 0),
                    new Ch("log-economy", "💰・ekonomika", "Platby mezi hráči, velké výhry a podezřelé částky.", Use.STAFF, 0),
                    new Ch("log-staff", "🛠・staff-mody", "Staff mód, build mód, dev mód. Jen pro adminy.", Use.ADMIN, 0),
                    new Ch("ticketlog", "📁・tickety-log", "Přepisy zavřených ticketů.", Use.STAFF, 0),
                    new Ch("log-join", "🚪・pripojeni", "Kdo se připojil a odpojil a na jakém serveru byl.", Use.STAFF, 0),
                    new Ch("log-chat", "💬・chat-log", "Veškerý chat ze hry i s týmovým, se serverem u jména.", Use.STAFF, 0),
                    new Ch("log-commands", "⌨・prikazy-log", "Příkazy hráčů (hesla a soukromé zprávy skryté).", Use.STAFF, 0),
                    new Ch("log-items", "📦・pohyb-veci", "Zahození, sebrání a truhly v Survivalu a Skyblocku.", Use.STAFF, 0),
                    new Ch("log-bubble", "🫧・bublina-log", "Co si hráči píšou s Bublinou a co jim odpovídá.", Use.STAFF, 0),
                    new Ch("log-games", "🎮・minihry", "Začátky a konce kol, vítězové.", Use.STAFF, 0),
                    new Ch("log-console", "🖥・konzole", "Varování a chyby z konzole serveru.", Use.STAFF, 0),
                    new Ch("log-discord", "🧾・discord-log", "Členové, smazané a upravené zprávy, změny na Discordu.", Use.STAFF, 0))));
    /**
     * What members who have not linked yet may read (never write): the news and rules, the server state, VIP, voting,
     * the chat to see what goes on, and help. Writing, roles, giveaways, counting, levels and own voice rooms stay
     * for linked members.
     */
    private static final java.util.Set<String> GUESTS = java.util.Set.of("welcome", "rules", "news", "changelog", "status", "vip", "vote",
            "talk", "shots", "tickets", "helper");

    /** Channels the old layout had (panels of the bot only): removed when they are still there. */
    private static final String[] GONE = {"reportform", "appealform", "chat"};

    /** The bot's roles from the top down. */
    private static final Rank[] SYNCED = {Rank.FOUNDER, Rank.MANAGEMENT, Rank.ADMIN, Rank.MOD, Rank.HELPER, Rank.BUILDER, Rank.YOUTUBER, Rank.STREAMER, Rank.VIP_PLUS, Rank.VIP};
    private static final Rank[] STAFF_RANKS = {Rank.FOUNDER, Rank.MANAGEMENT, Rank.ADMIN, Rank.MOD, Rank.HELPER};
    private static final String LINKED = "LINKED";

    final RedlineCore plugin;
    private final SecureRandom rnd = new SecureRandom();
    DiscordTickets tickets;
    DiscordCommunity community;
    DiscordGiveaways giveaways;
    DiscordLogs logs;
    DiscordGuard guard;
    DiscordAdmin admin;
    DiscordRooms rooms;
    DiscordFiles files;
    private final Map<String, Long> cats = new ConcurrentHashMap<>();
    /** In-game link codes: code -> player, and when it runs out. */
    private final Map<String, UUID> codes = new ConcurrentHashMap<>();
    private final Map<String, Long> codeExpiry = new ConcurrentHashMap<>();
    final Map<String, Long> channels = new ConcurrentHashMap<>();
    final Map<String, Long> roles = new ConcurrentHashMap<>();
    /** Discord user -> wrong link codes and when the count started (no guessing). */
    private final Map<String, long[]> linkTries = new ConcurrentHashMap<>();
    volatile JDA jda;
    volatile Guild guild;
    volatile boolean ready;
    /** The bot has finished starting (set up, failed or switched off): the server lets players in only after that. */
    volatile boolean settled;

    public boolean settled() {
        return settled;
    }
    /** False once Discord refused the Message Content Intent: the helper then only works through /pomoc. */
    volatile boolean readsMessages = true;
    /** The server is stopping: the bot's own disconnect is no reason to log in again. */
    private volatile boolean stopping;
    private String token;

    public DiscordBot(RedlineCore plugin) {
        this.plugin = plugin;
    }

    // ---------------------------------------------------------------- start and stop

    public void start() {
        plugin.getConfig().addDefault("discord.token", "");
        plugin.getConfig().addDefault("discord.link-reward", 500);
        plugin.getConfig().options().copyDefaults(true);
        plugin.saveConfig();
        token = plugin.getConfig().getString("discord.token", "").trim();
        if (token.isEmpty()) {
            plugin.getLogger().info("Discord bot off (discord.token in config.yml is empty)");
            settled = true;
            return;
        }
        // nobody gets pinged unless a message asks for it (the report alert pings the staff roles)
        MessageRequest.setDefaultMentions(EnumSet.noneOf(Message.MentionType.class));
        tickets = new DiscordTickets(this);
        community = new DiscordCommunity(this);
        giveaways = new DiscordGiveaways(this);
        logs = new DiscordLogs(this);
        guard = new DiscordGuard(this);
        admin = new DiscordAdmin(this);
        rooms = new DiscordRooms(this);
        files = new DiscordFiles(this);
        logs.start();
        login();
        Bukkit.getScheduler().runTaskTimer(plugin, this::updateStatus, 20L * 30, 20L * 60);
        Bukkit.getScheduler().runTaskTimer(plugin, this::syncAll, 20L * 120, 20L * 60 * 10);
    }

    private void login() {
        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
            try {
                EnumSet<GatewayIntent> intents = EnumSet.of(GatewayIntent.GUILD_MEMBERS, GatewayIntent.GUILD_MESSAGES, GatewayIntent.GUILD_MODERATION, GatewayIntent.GUILD_VOICE_STATES);
                if (readsMessages) intents.add(GatewayIntent.MESSAGE_CONTENT);
                jda = JDABuilder.createLight(token, intents)
                        // JDA would close itself on SIGTERM, before our shutdown has sent the last logs and the offline status
                        .setEnableShutdownHook(false)
                        // own rooms need to know who sits in which voice channel
                        .enableCache(net.dv8tion.jda.api.utils.cache.CacheFlag.VOICE_STATE)
                        .setMemberCachePolicy(net.dv8tion.jda.api.utils.MemberCachePolicy.VOICE)
                        .addEventListeners(this, logs, guard).build();
            } catch (Exception e) {
                plugin.getLogger().warning("Discord bot could not log in: " + e.getMessage());
                settled = true;
            }
        });
    }

    /** Discord refused the Message Content Intent: log in again without it. */
    @Override
    public void onShutdown(ShutdownEvent e) {
        if (stopping) return;
        if (e.getCloseCode() == CloseCode.DISALLOWED_INTENTS && readsMessages) {
            readsMessages = false;
            plugin.getLogger().warning("Discord: turn on \"Message Content Intent\" for the bot in the Discord developer portal so it can answer in the helper channel. Running without it for now.");
            login();
        }
    }

    public void shutdown() {
        stopping = true;
        if (community != null) community.save();
        if (logs != null) logs.stop();
        JDA j = jda;
        if (j == null) return;
        TextChannel status = channel("status");
        String id = plugin.getConfig().getString("discord.status-message");
        if (status != null && id != null) {
            try {
                status.editMessageEmbedsById(id, new EmbedBuilder().setTitle("RLGMNG.eu").setColor(new Color(0x555555))
                        .setDescription("🔴 **Server je offline**").setTimestamp(Instant.now()).build()).complete();
            } catch (Exception ignored) {
            }
        }
        j.shutdown();
    }

    @Override
    public void onReady(ReadyEvent e) {
        // setup blocks on REST calls, so it runs off the event thread
        new Thread(this::setup, "RLGMNG-Discord-setup").start();
    }

    private void setup() {
        try {
            List<Guild> guilds = jda.getGuilds();
            if (guilds.isEmpty()) {
                plugin.getLogger().warning("Discord bot is in no server - invite it first");
                settled = true;
                return;
            }
            guild = guilds.get(0);
            roles();
            community.roles();
            List<Category> cats = new ArrayList<>();
            for (Cat c : LAYOUT) cats.add(category(c));
            orderCategories(cats);
            for (String key : GONE) {
                Long id = savedId("ch." + key);
                TextChannel old = id == null ? null : guild.getTextChannelById(id);
                if (old != null) old.delete().complete();
            }
            commands();
            ready = true;
            guard.harden();
            tickets.tidy();
            posts();
            try {
                rooms.setup();
            } catch (Exception ex) {
                plugin.getLogger().warning("Discord rooms setup failed: " + ex);
            }
            try {
                files.crashes();
                files.leftoverBugs();
            } catch (Exception ex) {
                plugin.getLogger().warning("Discord: could not check for crash reports: " + ex);
            }
            removeOldChangelogs();
            rightsPosts();
            commandsPosts();
            reportLeftovers();
            plugin.getLogger().info("Discord bot ready in " + guild.getName() + (readsMessages ? "" : " (helper only through /pomoc)"));
            settled = true;
            Bukkit.getScheduler().runTask(plugin, () -> {
                updateStatus();
                syncAll();
            });
        } catch (Exception ex) {
            plugin.getLogger().warning("Discord bot setup failed (does it have Manage Channels and Manage Roles?): " + ex);
            settled = true;
        }
    }

    // ---------------------------------------------------------------- roles

    /** The name a role had before it got its emoji. */
    private static String plainRoleName(Rank r) {
        return switch (r) {
            case MOD -> "Moderátor";
            case VIP_PLUS -> "VIP+";
            case YOUTUBER -> "YouTuber";
            default -> r.name().charAt(0) + r.name().substring(1).toLowerCase();
        };
    }

    private static String roleName(Rank r) {
        return switch (r) {
            case FOUNDER -> "👑 Zakladatel";
            case MANAGEMENT -> "💼 Management";
            case ADMIN -> "🛡️ Admin";
            case MOD -> "⚔️ Moderátor";
            case HELPER -> "💬 Helper";
            case BUILDER -> "🧱 Builder";
            case YOUTUBER -> "🎬 YouTuber";
            case STREAMER -> "📺 Streamer";
            case VIP_PLUS -> "💎 VIP+";
            default -> "⭐ VIP";
        };
    }

    private static Color roleColor(Rank r) {
        return switch (r) {
            case FOUNDER -> new Color(0xE0283C);
            case MANAGEMENT -> new Color(0x5B7CFF);
            case ADMIN -> new Color(0xFF5555);
            case MOD -> new Color(0x2ECC71);
            case HELPER -> new Color(0x55D6FF);
            case BUILDER -> new Color(0xF1C40F);
            case YOUTUBER -> new Color(0xFF3030);
            case STREAMER -> new Color(0x9B59B6);
            case VIP_PLUS -> new Color(0xFFAA00);
            default -> new Color(0x55FF55);
        };
    }

    /** Moderation rights of the team roles on Discord (everyone else gets none from the bot). */
    private static EnumSet<Permission> rolePerms(Rank r) {
        return switch (r) {
            case FOUNDER, MANAGEMENT, ADMIN -> EnumSet.of(Permission.KICK_MEMBERS, Permission.BAN_MEMBERS, Permission.MODERATE_MEMBERS, Permission.MESSAGE_MANAGE,
                    Permission.NICKNAME_MANAGE, Permission.MANAGE_THREADS, Permission.VIEW_AUDIT_LOGS, Permission.MESSAGE_MENTION_EVERYONE);
            case MOD -> EnumSet.of(Permission.KICK_MEMBERS, Permission.MODERATE_MEMBERS, Permission.MESSAGE_MANAGE, Permission.MANAGE_THREADS, Permission.VIEW_AUDIT_LOGS);
            case HELPER -> EnumSet.of(Permission.MODERATE_MEMBERS, Permission.MESSAGE_MANAGE);
            default -> EnumSet.noneOf(Permission.class);
        };
    }

    /** Finds or makes every role, gives it one look and puts them in order just under the bot's own role. */
    private void roles() {
        List<Role> ordered = new ArrayList<>();
        for (Rank r : SYNCED) {
            Role role = role(r.name(), roleName(r), plainRoleName(r));
            roles.put(r.name(), role.getIdLong());
            ordered.add(role);
            style(role, roleColor(r), true, rolePerms(r));
        }
        Role linked = role(LINKED, "🔗 Propojený účet", "Propojený účet");
        roles.put(LINKED, linked.getIdLong());
        ordered.add(linked);
        style(linked, new Color(0x9AA0A6), false, EnumSet.noneOf(Permission.class));
        try {
            Member self = guild.getSelfMember();
            var action = guild.modifyRolePositions(false); // index 0 = highest
            List<Role> current = new ArrayList<>(action.getCurrentOrder());
            List<Role> mine = ordered.stream().filter(self::canInteract).toList();
            if (mine.isEmpty()) return;
            current.removeAll(mine);
            // first role the bot can manage = where our block starts
            int at = 0;
            while (at < current.size() && !self.canInteract(current.get(at))) at++;
            current.addAll(at, mine);
            for (int i = 0; i < current.size(); i++) action.selectPosition(current.get(i)).moveTo(i);
            action.complete();
        } catch (Exception ex) {
            plugin.getLogger().info("Discord: could not reorder the roles (" + ex.getMessage() + ") - move the bot's role to the top");
        }
    }

    /** A role by its saved id, its name or its old name (renamed when needed), else a new one. */
    Role role(String key, String name, String oldName) {
        Long saved = savedId("role." + key.replace(':', '_'));
        Role r = saved == null ? null : guild.getRoleById(saved);
        for (String n : new String[]{name, oldName}) if (r == null && !guild.getRolesByName(n, false).isEmpty()) r = guild.getRolesByName(n, false).get(0);
        if (r == null) r = guild.createRole().setName(name).complete();
        else if (!r.getName().equals(name) && guild.getSelfMember().canInteract(r)) r.getManager().setName(name).complete();
        saveId("role." + key.replace(':', '_'), r.getIdLong());
        return r;
    }

    /** Colour and hoisting; the team's moderation rights are added (nothing a role already has is taken away). */
    private void style(Role role, Color color, boolean hoisted, EnumSet<Permission> perms) {
        if (!guild.getSelfMember().canInteract(role)) return;
        try {
            var m = role.getManager().setColor(color).setHoisted(hoisted).setMentionable(false);
            if (!perms.isEmpty() && !role.getPermissions().containsAll(perms)) m = m.setPermissions(union(role.getPermissions(), perms));
            m.complete();
        } catch (Exception ex) {
            // the bot can only hand out rights it has itself: keep the look at least
            try {
                role.getManager().setColor(color).setHoisted(hoisted).complete();
            } catch (Exception ignored) {
            }
        }
    }

    // ---------------------------------------------------------------- categories and channels

    static final EnumSet<Permission> SELF = EnumSet.of(Permission.VIEW_CHANNEL, Permission.MESSAGE_SEND, Permission.MESSAGE_EMBED_LINKS,
            Permission.MESSAGE_ATTACH_FILES, Permission.MESSAGE_HISTORY, Permission.MESSAGE_ADD_REACTION, Permission.MESSAGE_MANAGE,
            Permission.CREATE_PUBLIC_THREADS, Permission.MESSAGE_SEND_IN_THREADS, Permission.MANAGE_THREADS);
    private static final EnumSet<Permission> SEE = EnumSet.of(Permission.VIEW_CHANNEL, Permission.MESSAGE_HISTORY);
    private static final EnumSet<Permission> WRITE = EnumSet.of(Permission.MESSAGE_SEND, Permission.MESSAGE_ADD_REACTION,
            Permission.CREATE_PUBLIC_THREADS, Permission.CREATE_PRIVATE_THREADS, Permission.MESSAGE_SEND_IN_THREADS);

    private Category category(Cat spec) {
        Category cat = null;
        Long saved = savedId("cat." + spec.key());
        if (saved != null) cat = guild.getCategoryById(saved);
        List<String> names = new ArrayList<>(List.of(spec.name()));
        names.addAll(List.of(spec.oldNames()));
        for (String n : names) if (cat == null && !guild.getCategoriesByName(n, false).isEmpty()) cat = guild.getCategoriesByName(n, false).get(0);
        if (cat == null) cat = guild.createCategory(spec.name()).complete();
        saveId("cat." + spec.key(), cat.getIdLong());
        cats.put(spec.key(), cat.getIdLong());
        long everyone = guild.getPublicRole().getIdLong();
        Long linked = roles.get(LINKED);
        var m = cat.getManager().setName(spec.name()).putMemberPermissionOverride(guild.getSelfMember().getIdLong(), SELF, EnumSet.noneOf(Permission.class));
        switch (spec.vis()) {
            case TEAM -> {
                m = m.putRolePermissionOverride(everyone, EnumSet.noneOf(Permission.class), EnumSet.of(Permission.VIEW_CHANNEL));
                for (Rank r : STAFF_RANKS) if (roles.containsKey(r.name())) m = m.putRolePermissionOverride(roles.get(r.name()), SEE, EnumSet.noneOf(Permission.class));
            }
            case START -> {
                // everyone sees it until they link; then it goes away
                m = m.putRolePermissionOverride(everyone, SEE, WRITE);
                if (linked != null) m = m.putRolePermissionOverride(linked, EnumSet.noneOf(Permission.class), EnumSet.of(Permission.VIEW_CHANNEL));
            }
            case LOGS -> {
                // read only, for moderators up: nobody can write into a log or tidy it away
                m = m.putRolePermissionOverride(everyone, EnumSet.noneOf(Permission.class), EnumSet.of(Permission.VIEW_CHANNEL));
                EnumSet<Permission> noTouch = EnumSet.of(Permission.MESSAGE_SEND, Permission.MESSAGE_MANAGE, Permission.MESSAGE_ADD_REACTION, Permission.CREATE_PUBLIC_THREADS);
                for (Rank r : STAFF_RANKS) {
                    if (!roles.containsKey(r.name())) continue;
                    m = r == Rank.HELPER ? m.putRolePermissionOverride(roles.get(r.name()), EnumSet.noneOf(Permission.class), EnumSet.of(Permission.VIEW_CHANNEL))
                            : m.putRolePermissionOverride(roles.get(r.name()), SEE, noTouch);
                }
            }
            default -> {
                m = m.putRolePermissionOverride(everyone, EnumSet.noneOf(Permission.class), EnumSet.of(Permission.VIEW_CHANNEL));
                if (linked != null) m = m.putRolePermissionOverride(linked, SEE, EnumSet.noneOf(Permission.class));
                for (Rank r : STAFF_RANKS) if (roles.containsKey(r.name())) m = m.putRolePermissionOverride(roles.get(r.name()), SEE, EnumSet.noneOf(Permission.class));
            }
        }
        m.complete();
        List<TextChannel> inOrder = new ArrayList<>();
        for (Ch ch : spec.channels()) {
            TextChannel c = textChannel(cat, ch);
            channels.put(ch.key(), c.getIdLong());
            inOrder.add(c);
        }
        try {
            var order = cat.modifyTextChannelPositions();
            for (int i = 0; i < inOrder.size(); i++) order.selectPosition(inOrder.get(i)).moveTo(i);
            order.complete();
        } catch (Exception ignored) {
            // other channels in the category: the order stays as it is
        }
        return cat;
    }

    private TextChannel textChannel(Category cat, Ch spec) {
        TextChannel c = null;
        Long saved = savedId("ch." + spec.key());
        if (saved != null) c = guild.getTextChannelById(saved);
        List<String> names = new ArrayList<>(List.of(spec.name()));
        names.addAll(List.of(spec.oldNames()));
        for (String n : names) if (c == null && !guild.getTextChannelsByName(n, false).isEmpty()) c = guild.getTextChannelsByName(n, false).get(0);
        if (c == null) c = cat.createTextChannel(spec.name()).complete();
        saveId("ch." + spec.key(), c.getIdLong());
        if (c.getParentCategory() == null || c.getParentCategory().getIdLong() != cat.getIdLong()) c.getManager().setParent(cat).complete();
        c.getManager().sync(cat).complete();
        var m = c.getManager().setName(spec.name()).setTopic(spec.topic()).setSlowmode(spec.slowmode());
        // members (linked) talk or read; in the start channel everyone reads
        long audience = "start".equals(catKey(cat)) || roles.get(LINKED) == null ? guild.getPublicRole().getIdLong() : roles.get(LINKED);
        if (spec.use() == Use.TALK) m = m.putRolePermissionOverride(audience, union(SEE, WRITE, EnumSet.of(Permission.MESSAGE_ATTACH_FILES, Permission.MESSAGE_EMBED_LINKS)), EnumSet.noneOf(Permission.class));
        else if (spec.use() == Use.READ) m = m.putRolePermissionOverride(audience, SEE, WRITE);
        // not linked yet: a look in, read only
        if (GUESTS.contains(spec.key()) && audience != guild.getPublicRole().getIdLong())
            m = m.putRolePermissionOverride(guild.getPublicRole().getIdLong(), SEE,
                    union(WRITE, EnumSet.of(Permission.MESSAGE_ADD_REACTION, Permission.CREATE_PUBLIC_THREADS, Permission.CREATE_PRIVATE_THREADS)));
        else if (spec.use() == Use.ADMIN) {
            // moderators and helpers see the rest of the logs, not this
            for (Rank r : new Rank[]{Rank.MOD, Rank.HELPER}) if (roles.containsKey(r.name()))
                m = m.putRolePermissionOverride(roles.get(r.name()), EnumSet.noneOf(Permission.class), EnumSet.of(Permission.VIEW_CHANNEL));
        } else if (spec.use() == Use.READ_TEAM) {
            // the team only reads it, and the builders (who see nothing else of the team's) too
            for (Rank r : STAFF_RANKS) if (roles.containsKey(r.name())) m = m.putRolePermissionOverride(roles.get(r.name()), SEE, WRITE);
            if (roles.containsKey(Rank.BUILDER.name())) m = m.putRolePermissionOverride(roles.get(Rank.BUILDER.name()), SEE, WRITE);
        }
        m.complete();
        return c;
    }

    private String catKey(Category cat) {
        for (var e : cats.entrySet()) if (e.getValue() == cat.getIdLong()) return e.getKey();
        return null;
    }

    Category category(String key) {
        Long id = cats.get(key);
        return id == null || guild == null ? null : guild.getCategoryById(id);
    }

    @SafeVarargs
    private static EnumSet<Permission> union(Collection<Permission>... sets) {
        EnumSet<Permission> out = EnumSet.noneOf(Permission.class);
        for (Collection<Permission> s : sets) out.addAll(s);
        return out;
    }

    /** Our categories at the top, in the layout's order. */
    private void orderCategories(List<Category> cats) {
        try {
            var order = guild.modifyCategoryPositions();
            for (int i = 0; i < cats.size(); i++) order.selectPosition(cats.get(i)).moveTo(i);
            order.complete();
        } catch (Exception ignored) {
        }
    }

    /** Channels that are not part of the layout are left alone, just listed in the console. */
    private void reportLeftovers() {
        List<String> ours = new ArrayList<>(channels.values().stream().map(String::valueOf).toList());
        List<String> other = new ArrayList<>();
        for (TextChannel c : guild.getTextChannels()) if (!ours.contains(c.getId())) other.add("#" + c.getName());
        if (!other.isEmpty()) plugin.getLogger().info("Discord: channels outside the RLGMNG layout (left as they are): " + String.join(", ", other));
    }

    Long savedId(String key) {
        String s = plugin.getConfig().getString("discord.ids." + key);
        try {
            return s == null ? null : Long.parseLong(s);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    void saveId(String key, long id) {
        String path = "discord.ids." + key, value = String.valueOf(id);
        if (value.equals(plugin.getConfig().getString(path))) return;
        Bukkit.getScheduler().runTask(plugin, () -> {
            plugin.getConfig().set(path, value);
            plugin.saveConfig();
        });
    }

    TextChannel channel(String key) {
        Long id = channels.get(key);
        return id == null || jda == null ? null : jda.getTextChannelById(id);
    }

    String mention(String key) {
        Long id = channels.get(key);
        return id == null ? "#" + key : "<#" + id + ">";
    }

    // ---------------------------------------------------------------- info posts

    static EmbedBuilder card(String title) {
        return new EmbedBuilder().setColor(RED).setTitle(title).setFooter(FOOTER);
    }

    /** The bot's own posts: sent once, then edited on every start so they stay current. */
    private void posts() {
        post("joinguide", card("👋 Vítej na RLGMNG.eu!").setDescription("Český a slovenský Minecraft server s minihrami, Survivalem, Skyblockem a Redline Factory. Jsme rádi, že jsi tu!")
                .addField("🌐 IP adresa", "```" + Text.SITE + "```", false)
                .addField("🎮 Jak se připojit", "**1.** Spusť **Minecraft: Java Edition** (ideálně nejnovější verzi).\n"
                        + "**2.** Klikni na **Multiplayer → Add Server**.\n"
                        + "**3.** Do pole *Server Address* vlož adresu výše a dej **Done**.\n"
                        + "**4.** Připoj se a povol stažení **resource packu**: bez něj to nejde.\n"
                        + "**5.** Zaregistruj se: `/register heslo heslo`, příště stačí `/login heslo`.", false)
                .addField("🔓 Co dál", "Novinky, pravidla a chat si můžeš přečíst hned, psát a zbytek Discordu se ti odemkne po propojení účtu: ve hře napiš `/link` a kód vlož v " + mention("link") + " příkazem `/link`.", false)
                .build(), List.of(Button.primary("tk:open:support", "Nejde mi to, potřebuji pomoc").withEmoji(Emoji.fromUnicode("❓"))));
        post("link", card("🔗 Propoj si účet a odemkni Discord").setDescription("Zatím můžeš jen **číst** novinky, pravidla, chat a pár dalších kanálů. "
                        + "Psát, vybrat si role, hrát o ceny v giveaway a dělat si vlastní hlasové roomky můžeš, až si **propojíš účet se hrou**. Trvá to minutu:\n\n"
                        + "**1.** Připoj se na server **`" + Text.SITE + "`** (Minecraft Java).\n"
                        + "**2.** Ve hře napiš **`/link`**: dostaneš 6místný kód (platí 10 minut).\n"
                        + "**3.** Tady na Discordu napiš **`/link`** a do pole `kod` vlož ten kód.\n"
                        + "**4.** Hotovo! Dostaneš **" + plugin.getConfig().getInt("discord.link-reward", 500) + " coinů**, roli podle ranku a přezdívku ze hry.\n\n"
                        + "Nejde to? Klikni na tlačítko níž a tým ti pomůže.")
                .setImage("https://mc-heads.net/body/Steve/120").build(),
                List.of(Button.primary("tk:open:support", "Nejde mi propojení").withEmoji(Emoji.fromUnicode("❓")), Button.link(INVITE, "Pozvat kamaráda")));
        post("welcome", card("👋 Vítej na RLGMNG.eu!")
                .setDescription("Český a slovenský Minecraft server s minihrami, Survivalem, Skyblockem a Redline Factory.\n\n"
                        + "🎮 **Adresa:** `" + Text.SITE + "`\n"
                        + "🆕 **Jak začít:** připoj se, zaregistruj se (`/register heslo heslo`) a v lobby otevři **kompas**.")
                .addField("📌 Kde co najdeš", mention("rules") + " pravidla\n" + mention("news") + " novinky\n" + mention("roles") + " role\n" + mention("status") + " kdo hraje\n"
                        + mention("vip") + " výhody VIP", true)
                .addField("🆘 Pomoc", mention("helper") + " zeptej se bota\n" + mention("tickets") + " tickety\n" + mention("ideas") + " tvoje nápady", true)
                .addField("🎉 Zábava", mention("giveaway") + " soutěže\n" + mention("levels") + " levely za aktivitu\n" + mention("counting") + " počítání", true)
                .addField("⭐ Redline Originals", "Tři hry, které jsme vyrobili ručně: **Bublina** · **Katastrofy** · **Redline Factory**", false)
                .addField("🎲 Další hry", "BedWars · Murder Mystery · Find the Spy · Pillars · Speed Builders · Build Battle · Party Games · Block Party · Duels · Parkour · Survival · Skyblock", false)
                .build(), List.of(Button.link(INVITE, "Pozvat kamarády")));
        post("rules", card("📜 Pravidla").setDescription(plain(Lang.t(Lang.Language.CS, "help.page.rules"))
                + "\n\n**Discord:** žádný spam, reklama, NSFW ani urážky. Piš do správných kanálů. Tým má poslední slovo.").build(), List.of());
        // the same as the gold ingot in the lobby (Vip.overview): prices, perks, the SMS, paying by card, switching it on
        post("vip", card("💎 VIP a VIP+").setColor(new Color(0xFFAA00))
                .setDescription("Podpoř server a získej výhody ve všech hrách. Ve hře najdeš všechno i pod **zlatým ingotem** v lobby.")
                .addField("🟩 VIP na měsíc · 60 Kč / 2,5 €",
                        "• coiny **1,5×** ve všech hrách\n• denní odměna **1,5×**, týdně **500** coinů\n• **1** bedna zdarma každý měsíc\n• bedny **-10 %**, gadgety **-25 %**\n"
                        + "• létání v lobby, vlastní skin\n• barevný chat a znak **VIP**\n• přednost ve frontě, **2×** hlas pro mapu\n"
                        + "• vstup i na plný server\n• survival: **4** domovy, **+2500** bloků pozemku\n• Bublina: **100** zpráv s AI denně", true)
                .addField("🟨 VIP+ na měsíc · 199 Kč / 8 €",
                        "**Všechno z VIP, a k tomu:**\n• coiny **2×** ve všech hrách\n• denní odměna **2×**, týdně **1500** coinů\n• **3** bedny zdarma každý měsíc\n• bedny **-20 %**, gadgety **-50 %**\n"
                        + "• **4 exkluzivní kosmetiky**: zlatá koruna, fénixí křídla, výherní animace a zvuk\n• zlaté jméno přechodem v chatu, znak **VIP+**\n"
                        + "• vlastní uvítání v lobby (`/vip zprava`)\n• ohňostroj při příchodu do lobby\n• parta až **12** lidí\n• ve frontě před VIP, **3×** hlas pro mapu\n"
                        + "• survival: **6** domovů, **+5000** bloků pozemku\n• Bublina: **200** zpráv s AI, **zlatý skin**, přejmenování zdarma", true)
                .addField("📱 Platba přes SMS (místo NICK napiš svůj nick ze hry)",
                        "**VIP 🇨🇿** `GSP 123559 60 PRO NICK` na **90210** (60 Kč)\n"
                        + "**VIP+ 🇨🇿** `GSP 123559 199 PRO NICK` na **90210** (199 Kč)\n"
                        + "**VIP 🇸🇰** `SERVER PRO 123559 2.5 NICK` na **8866** (2,5 €)\n"
                        + "**VIP+ 🇸🇰** `SERVER PRO 123559 8 NICK` na **8866** (8 €)", false)
                .addField("💳 Platba kartou", "Kartou bezpečně přes Tebex v [shopu na webu](" + Vip.SHOP_URL + "). Přihlásíš se nickem ze hry.", false)
                .addField("🛒 Nově v shopu: coiny, boosty a starter packy",
                        "• **Starter pack**: VIP na 30 dní, 5 000 coinů a 4 boosty, nejlevnější start na serveru (jen jednou na hráče)\n"
                        + "• **Coiny**: 2 500 až 30 000 coinů na bedny a kosmetiku\n"
                        + "• **Boosty**: coin a XP boost ×2 na 1 nebo 10 hodin, zapneš je v lobby přes `/boost`\n"
                        + "Všechno dorazí do hry samo hned po zaplacení: [rlgmng.eu/shop](" + Vip.SHOP_URL + ")", false)
                .addField("✅ Jak se VIP aktivuje", "VIP se zapne **automaticky** hned po zaplacení, ticket **nepotřebuješ**.\n"
                        + "• nick napiš **přesně jako ve hře** (i velká a malá písmena)\n• online být **nemusíš**, VIP se ti zapne i když zrovna nehraješ\n"
                        + "Kdyby VIP do 15 minut nepřišlo, až pak otevři ticket **💎 Zakoupení VIP** v " + mention("tickets") + ".", false)
                .addField("📄 Podmínky", "Nákupem souhlasíš s podmínkami v [shopu na webu](" + Vip.SHOP_URL + "). "
                        + "VIP můžeš vyhrát i v **bednách** v lobby nebo v " + mention("giveaway") + ".", false)
                .build(),
                List.of(Button.link(Vip.SHOP_URL, "Koupit v shopu").withEmoji(Emoji.fromUnicode("💳")),
                        Button.secondary("tk:open:vip", "VIP nepřišlo? Otevřít ticket").withEmoji(Emoji.fromUnicode("💎"))));
        post("roomguide", card("🔊 Vlastní roomka").setColor(new Color(0x5865F2))
                .setDescription("Chceš si s kamarády pokecat v soukromí? Udělej si **vlastní hlasovou roomku**, trvá to vteřinu.")
                .addField("1️⃣ Vytvoř si ji", "Připoj se do hlasového kanálu **➕ Vytvořit roomku** (v téhle kategorii). Bot ti hned udělá "
                        + "roomku s tvým jménem a **přesune tě do ní**.", false)
                .addField("2️⃣ Nastav, kdo může dovnitř", "V chatu roomky (ikona 💬 u kanálu) máš **panel s tlačítky**:\n"
                        + "🔓 **Otevřít**: připojit se může každý\n"
                        + "🔒 **Zamknout**: roomku všichni vidí, ale připojí se jen pozvaní\n"
                        + "🙈 **Skrýt**: roomku vidí jen ti, koho pozveš", false)
                .addField("3️⃣ Pozvi kamarády", "➕ **Pozvat**: vybereš lidi a bot je v roomce označí, ať o ní ví\n"
                        + "➖ **Vyhodit**: ztratí přístup a odpojí se\n"
                        + "👥 **Limit**: kolik lidí se vejde (0 = bez limitu)\n"
                        + "✏ **Přejmenovat**: vlastní název (2× za 10 minut)\n"
                        + "👑 **Předat**: roomku převezme někdo, kdo v ní je", false)
                .addField("ℹ Dobré vědět", "• Každý může mít **jednu** roomku. Když se znovu připojíš do ➕, vrátí tě do ní.\n"
                        + "• Odejdeš-li, roomku převezme někdo, kdo v ní zůstal. **Prázdná roomka se sama smaže.**\n"
                        + "• Platí normální pravidla serveru. Tým vidí všechny roomky a může zasáhnout.", false)
                .build(), List.of());
        post("banlist", card("🚫 Banlist").setColor(DARK).setDescription("Sem bot zapisuje každý ban ze hry.\n"
                + "Nesouhlasíš s banem? Otevři ticket **🔨 Odvolání** v " + mention("tickets") + ".").build(), List.of());
        post("helper", card("❓ Pomocník").setColor(new Color(0x55D6FF)).setDescription("Klikni na **Zeptat se** nebo napiš **`/pomoc`**: odpověď přijde přímo sem a **uvidíš ji jen ty**.\n\nTřeba:\n"
                + "• *jak se připojím?* • *jak získám VIP?* • *kolik lidí hraje?* • *jak propojím účet?* • *statistiky Notch*\n\n"
                + "Když bot odpověď nezná, **nabídne ti ticket** a ty si vybereš, jestli ho chceš.").build(),
                List.of(Button.primary("help:ask", "Zeptat se").withEmoji(Emoji.fromUnicode("❓"))));
        post("ideas", card("💡 Návrhy na zlepšení").setColor(new Color(0xF1C40F)).setDescription("Jeden návrh = jedna zpráva. Bot přidá hlasování 👍/👎 "
                + "a vlákno na diskuzi.\nNejlepší nápady posíláme do hry, sleduj " + mention("news") + ".").build(), List.of());
        post("commands", card("🤖 Příkazy bota").setColor(DARK).setDescription("`/stats <hráč>`: statistiky ze hry\n`/top <žebříček>`: TOP 10 ve hře\n"
                + "`/rank`: tvoje karta levelu na Discordu\n`/toplevel`: nejaktivnější na Discordu\n"
                + "`/online`: kdo hraje\n`/link <kód>`: propojení účtu (kód: `/link` ve hře)\n`/pomoc <otázka>`: zeptej se bota").build(), List.of());
        // the old bug form in what is now the tickets channel goes
        String oldBug = plugin.getConfig().getString("discord.messages.bugform");
        TextChannel tc = channel("tickets");
        if (oldBug != null && tc != null) {
            tc.deleteMessageById(oldBug).queue(null, err -> {});
            Bukkit.getScheduler().runTask(plugin, () -> {
                plugin.getConfig().set("discord.messages.bugform", null);
                plugin.saveConfig();
            });
        }
        postRows("tickets", tickets.panel(), tickets.panelButtons());
        postRows("admin", admin.panel(), admin.buttons());
        postRows("roles", community.rolesPanel(), community.rolesButtons());
        post("levels", community.levelsInfo(), List.of());
        post("counting", community.countingInfo(), List.of());
        post("giveaway", giveaways.info(), List.of());
    }

    /** One rank's rights as a card in the rights channel. */
    private void rights(int n, Rank r, String can, String cannot) {
        post("rights-" + n, "rights", new EmbedBuilder().setColor(roleColor(r)).setTitle(r == Rank.FOUNDER ? roleName(r) + " a " + roleName(Rank.MANAGEMENT) : roleName(r))
                .addField("✅ Může", can, false).addField("❌ Nemůže", cannot, false).setFooter(FOOTER).build(), List.of());
    }

    /** One card of team commands in the team-commands channel. */
    private void commands(int n, Rank r, String title, String body) {
        post("teamcmds-" + n, "teamcmds", new EmbedBuilder().setColor(roleColor(r)).setTitle(title).setDescription(body).setFooter(FOOTER).build(), List.of());
    }

    /** The team's commands in the game, by rank (each rank also has everything above it in the list); kept up to date on every start. */
    private void commandsPosts() {
        commands(1, Rank.BUILDER, "🧱 Builder a výš", """
                `@zpráva` · `/a <zpráva>`: admin chat napříč servery, u zprávy je server pisatele
                `/a`: admin chat natrvalo zapnout / vypnout
                `/buildmode`: stavební mapy (nová mapa, uložit, označit pro minihru, spawn mapy)
                `/tools`: nástroje mapy, kterou upravuješ
                Ve stavění: `/tp x y z`, `/time`, `/day`, `/night`, `/weather`, `/gm` (jen pro sebe)
                WorldEdit (`//wand`, `//set`…) a Axiom: jen v build módu a při úpravě map""");
        commands(2, Rank.HELPER, "🛡 Helper a výš", """
                `/admin` (`/staff`): admin menu: hráči, warn, kick, mute, freeze, profil, alty, poznámky
                `/reports`: otevřené reporty, převzít a uzavřít
                `/bugs`: nahlášené chyby (`list`, `all`, `tp <id>`, `done <id>`, `reopen <id>`)
                `/duty` (`/staffmode`): staff mód v survivalu
                `/vanish` (`/v`): neviditelnost
                `/sledovat <hráč>`: sledovat hráče nenápadně (znovu bez jména = konec)
                `/bl`: log bloků, kdo co rozbil nebo položil
                `/odmena <hráč> [100-1000] [chyba|report|vernost]`: odměna coiny za pomoc
                `/name <jméno> [skin]` (`/nick`), `/skin <hráč>`: hrát pod jiným jménem a skinem""");
        commands(3, Rank.MOD, "⚔ Moderátor a výš", """
                `/unban <jméno>`: zrušit ban
                `/bl`: vrácení změn (rollback) v logu bloků
                Bany přes `/admin` (důvody a délky podle pravidel, všechno se loguje)""");
        commands(4, Rank.ADMIN, "🔧 Admin a výš", """
                `/rank <hráč> <rank>` · `/rank <hráč> vip|vip+ <dny>`: ranky a VIP
                `/coins <give|take|set> <hráč> <počet>`: coiny
                `/redline giveboost <hráč> <coins|xp> <minuty> [počet]`: boosty (i pro Tebex)
                `/redline boost <násobek> <hodiny>` · `/redline boost off`: akce serveru (dvojnásobek)
                `/redline backup` · `/redline backup list`: zálohy
                `/redline npc <id>`: přesunout NPC v lobby na tvoje místo
                `/restart`: restart s odpočtem 10 s
                `/setwarp` · `/delwarp`: warpy v survivalu
                `/darky`: dárky na spawnu (seznam, tp, přesun)
                WorldEdit a Axiom bez omezení""");
        commands(5, Rank.FOUNDER, "👑 Founder a Management", """
                `/start`: hned spustit hru, na kterou čekáš
                `/katastrofa next <katastrofa>` · `/partygames next <hra>`: vybrat další kolo
                `/devmode` (`/dev`): creative v jakémkoli světě
                `/tp`, `/time`, `/weather`, `/gm`, `/give`, `/heal`, `/kill`: jen Founder""");
    }

    /** What every rank may do; kept up to date by editing on every start. */
    private void rightsPosts() {
        rights(1, Rank.BUILDER, """
                • Build mód: vlastní mapy a WorldEdit jen v nich
                • WorldEdit bez limitu bloků a Axiom
                • Výhody VIP+""", """
                • Žádná moderace ve hře ani na Discordu
                • Admin menu, reporty, logy, staff mód
                • WorldEdit a stavění mimo build mód
                • Regen, mazání chunků, snapshoty, //fast a skripty ve WorldEditu""");
        rights(2, Rank.HELPER, """
                **Hra**
                • Admin menu, reporty, bugy, anticheat log, staff mód, vanish
                • Warn, kick, mute a freeze hráče s nižším rankem, unmute
                • Teleport k hráči, přivolat hráče s nižším rankem
                • Profil hráče, alty, poznámky, log bloků
                • Globální mute a smazání chatu, oznámení
                • Odměna 100–1000 coinů (ne sobě)
                **Discord**
                • Kanály týmu, tickety bug / report / podpora
                • Mazat zprávy, `/clear`, timeout
                • Admin menu: mute, unmute, alt, stats""", """
                • Ban a unban, rollback bloků
                • Kanály s logy, kick z Discordu
                • Tickety odvolání, VIP, vrácení věcí, spolupráce
                • Ranky, VIP, `/coins`, editace map, nastavení serveru""");
        rights(3, Rank.MOD, """
                **Vše jako Helper, navíc:**
                • Ban hráče s nižším rankem, unban
                • Rollback bloků
                • AuthMe: účty a poslední přihlášení
                **Discord**
                • Admin menu: ban, unban
                • Kanály s logy (jen čtení), audit log, kick
                • Tickety odvolání""", """
                • IP adresy hráčů
                • Ranky, VIP, kosmetika, `/coins`
                • `/tp`, `/give`, `/gamemode` a další příkazy serveru
                • Editace map, build mód, údržba, restart, boosty, eventy, zálohy
                • Ban z Discordu, tickety VIP, vrácení věcí, spolupráce""");
        rights(4, Rank.ADMIN, """
                **Vše jako Moderátor, navíc:**
                • Měnit ranky pod svůj rank, jen hráčům s nižším rankem
                • VIP, kosmetika, `/coins`, odměna i sobě
                • `/tp`, `/give`, `/gamemode`, `/time`, `/weather`
                • Editace map, build mód, hry příkazem
                • Údržba, restart, boosty, eventy, zálohy, anticheat
                • AuthMe správa účtů, IP adresy
                **Discord**
                • Ban, ping všech, přezdívky
                • Tickety VIP, vrácení věcí, spolupráce""", """
                • Trestat nebo měnit rank stejnému a vyššímu ranku
                • Dát rank Admin, Management nebo Founder
                • Vynucený start kola (`/start`), dev mód
                • LuckPerms""");
        rights(5, Rank.FOUNDER, """
                • Všechno, i na stejný rank
                • Dát jakýkoli rank
                • Vynucený start kola (`/start`), dev mód
                • LuckPerms a práva všech pluginů""", "• Nic, omezuje ho jen ochrana Discordu před hromadnými akcemi (mimo majitele serveru)");
    }

    /** The news the bot itself once posted are deleted; news are written by hand with /changelog now. */
    private void removeOldChangelogs() {
        TextChannel news = channel("news");
        if (news == null) return;
        List<String> gone = new ArrayList<>();
        for (int i = 1; i <= 30; i++) {
            String path = "discord.messages.post-changelog-" + i, id = plugin.getConfig().getString(path);
            if (id == null) continue;
            news.deleteMessageById(id).queue(null, err -> {});
            gone.add(path);
        }
        if (gone.isEmpty()) return;
        Bukkit.getScheduler().runTask(plugin, () -> {
            gone.forEach(p -> plugin.getConfig().set(p, null));
            plugin.saveConfig();
        });
    }

    /** A post that is not the channel's own panel (several posts in one channel, keyed apart). */
    private void post(String key, String channelKey, MessageEmbed embed, List<Button> buttons) {
        Long ch = channels.get(channelKey);
        if (ch == null) return;
        channels.put("post:" + key, ch);
        post("post:" + key, embed, buttons);
    }

    private void postRows(String key, MessageEmbed embed, List<ActionRow> rows) {
        TextChannel c = channel(key);
        if (c == null) return;
        String path = "discord.messages." + key;
        String id = plugin.getConfig().getString(path);
        String hash = hash(embed, rows.toString());
        try {
            if (id != null) {
                // unchanged since the last start: no edit (dozens of edits at once only hit Discord's rate limit)
                if (hash.equals(plugin.getConfig().getString(path + "-hash")) && c.retrieveMessageById(id).complete() != null) return;
                c.editMessageEmbedsById(id, embed).setComponents(rows).complete();
                remember(path + "-hash", hash);
                return;
            }
        } catch (Exception ignored) {
            // the message was deleted: post it again
        }
        Message m = c.sendMessageEmbeds(embed).setComponents(rows).complete();
        Bukkit.getScheduler().runTask(plugin, () -> {
            plugin.getConfig().set(path, m.getId());
            plugin.getConfig().set(path + "-hash", hash);
            plugin.saveConfig();
        });
    }

    private static String hash(MessageEmbed embed, String extra) {
        // the footer's timestamp would change it every time
        return Integer.toHexString((embed.toData().remove("timestamp").toString() + "|" + extra).hashCode());
    }

    private void remember(String path, String value) {
        Bukkit.getScheduler().runTask(plugin, () -> {
            plugin.getConfig().set(path, value);
            plugin.saveConfig();
        });
    }

    private void post(String key, MessageEmbed embed, List<Button> buttons) {
        TextChannel c = channel(key);
        if (c == null) return;
        String path = "discord.messages." + key.replace(':', '-');
        String id = plugin.getConfig().getString(path);
        String hash = hash(embed, buttons.toString());
        try {
            if (id != null) {
                if (hash.equals(plugin.getConfig().getString(path + "-hash")) && c.retrieveMessageById(id).complete() != null) return;
                var edit = c.editMessageEmbedsById(id, embed);
                edit.setComponents(buttons.isEmpty() ? List.of() : List.of(ActionRow.of(buttons))).complete();
                remember(path + "-hash", hash);
                return;
            }
        } catch (Exception ignored) {
            // the message was deleted: post it again
        }
        var send = c.sendMessageEmbeds(embed);
        if (!buttons.isEmpty()) send = send.addComponents(ActionRow.of(buttons));
        Message m = send.complete();
        Bukkit.getScheduler().runTask(plugin, () -> {
            plugin.getConfig().set(path, m.getId());
            plugin.getConfig().set(path + "-hash", hash);
            plugin.saveConfig();
        });
    }

    // ---------------------------------------------------------------- logs

    /** MiniMessage -> plain text without the resource pack's private glyphs. */
    static String plain(String mini) {
        return PlainTextComponentSerializer.plainText().serialize(Text.mm(mini)).replaceAll("[\\uE000-\\uF8FF]", "").trim();
    }

    private void send(String key, String text) {
        TextChannel c = ready ? channel(key) : null;
        if (c == null || text.isBlank()) return;
        c.sendMessage(text.length() > 1900 ? text.substring(0, 1900) + "…" : text).queue(null, err -> {});
    }

    private void send(String key, MessageEmbed embed) {
        TextChannel c = ready ? channel(key) : null;
        if (c != null) c.sendMessageEmbeds(embed).queue(null, err -> {});
    }

    /** Every staff notice (punishments, ranks, coins, VIP...); anticheat notices go to their own channel. */
    public void staffLog(String key, String czechText) {
        String text = MarkdownSanitizer.escape(plain(czechText));
        if (logs == null) return;
        String tagged = logs.tag(text);
        if (key.startsWith("ac.")) send("anticheat", "🛡 " + tagged);
        else if (key.startsWith("staff.warn") || key.startsWith("staff.mute") || key.startsWith("staff.unmute") || key.startsWith("staff.kick") || key.startsWith("staff.ban") || key.startsWith("staff.unban"))
            logs.log("log-punish", "🔨 " + tagged);
        else if (key.startsWith("duty.") || key.startsWith("dev.") || key.startsWith("build.")) logs.log("log-staff", "🛠 " + tagged);
        else send("staff", "📋 " + tagged);
    }

    private String staffPing() {
        List<String> ping = new ArrayList<>();
        for (Rank r : new Rank[]{Rank.HELPER, Rank.MOD, Rank.ADMIN}) if (roles.containsKey(r.name())) ping.add("<@&" + roles.get(r.name()) + ">");
        return String.join(" ", ping);
    }

    /** A line of a chat with Bublina: the player (to her) or her answer. */
    public void bubbleLog(String player, boolean fromPlayer, String text) {
        if (logs == null) return;
        String t = MarkdownSanitizer.escape(text.length() > 300 ? text.substring(0, 300) + "…" : text);
        logs.log("log-bubble", fromPlayer ? "🧑 **" + MarkdownSanitizer.escape(player) + "** → " + t : "🫧 *Bublina hráče " + MarkdownSanitizer.escape(player) + "*: " + t);
    }

    /** A line for the minigames log (winners, duels). */
    public void gameLog(String line) {
        if (logs != null) logs.log("log-games", line);
    }

    /** A new report: an embed and a ping for the staff roles. */
    public void report(int id, String reporter, String target, String reason, java.util.function.Consumer<String> message) {
        TextChannel c = ready ? channel("reports") : null;
        if (c == null) return;
        MessageEmbed e = new EmbedBuilder().setTitle("🚩 Report #" + id).setColor(RED)
                .addField("Nahlásil", MarkdownSanitizer.escape(reporter), true).addField("Hráč", MarkdownSanitizer.escape(target), true)
                .addField("Důvod", MarkdownSanitizer.escape(plain(reason)), false).setTimestamp(Instant.now()).build();
        c.sendMessage(staffPing()).setEmbeds(e).setComponents(reportRow(id, null)).setAllowedMentions(EnumSet.of(Message.MentionType.ROLE))
                .queue(m -> Bukkit.getScheduler().runTask(plugin, () -> message.accept(m.getId())), err -> {});
    }

    private static ActionRow reportRow(int id, String claimed) {
        return ActionRow.of(claimed == null ? Button.primary("rep:claim:" + id, "Převzít").withEmoji(Emoji.fromUnicode("🙋"))
                        : Button.secondary("rep:claim:" + id, "Uvolnit").withEmoji(Emoji.fromUnicode("↩️")),
                Button.danger("rep:pun:" + id, "Potrestat").withEmoji(Emoji.fromUnicode("🔨")),
                Button.success("rep:ok:" + id, "Vyřešeno").withEmoji(Emoji.fromUnicode("✅")),
                Button.secondary("rep:no:" + id, "Zamítnout").withEmoji(Emoji.fromUnicode("🚫")),
                Button.secondary("rep:logs:" + id, "Důkazy").withEmoji(Emoji.fromUnicode("📄")));
    }

    /** Somebody took a report or let it go, in the game or here: the message says so either way. */
    public void reportClaimed(String messageId, int id, String claimedBy) {
        TextChannel c = ready && messageId != null ? channel("reports") : null;
        if (c == null) return;
        c.retrieveMessageById(messageId).queue(m -> {
            if (m.getEmbeds().isEmpty()) return;
            EmbedBuilder eb = new EmbedBuilder(m.getEmbeds().get(0));
            eb.getFields().removeIf(f -> f.getName() != null && f.getName().startsWith("🙋"));
            if (claimedBy != null) eb.addField("🙋 Vyřizuje", MarkdownSanitizer.escape(claimedBy), false).setColor(new Color(0x3498DB));
            else eb.setColor(RED);
            m.editMessageEmbeds(eb.build()).setComponents(reportRow(id, claimedBy)).queue(null, err -> {});
        }, err -> {});
    }

    public void reportClosed(String messageId, String by, boolean solved) {
        TextChannel c = ready && messageId != null ? channel("reports") : null;
        if (c == null) return;
        c.retrieveMessageById(messageId).queue(m -> {
            if (m.getEmbeds().isEmpty()) return;
            EmbedBuilder eb = new EmbedBuilder(m.getEmbeds().get(0));
            eb.getFields().removeIf(f -> f.getName() != null && f.getName().startsWith("🙋"));
            boolean auto = Reports.AUTO.equals(by);
            eb.addField(auto ? "⏰ Uzavřeno" : solved ? "✅ Vyřešil" : "🚫 Zamítl", (auto ? "Hodinu se na něm nic nedělo" : MarkdownSanitizer.escape(by)) + " · <t:" + Instant.now().getEpochSecond() + ":R>", false)
                    .setColor(solved ? new Color(0x2ECC71) : new Color(0x7F8C8D));
            m.editMessageEmbeds(eb.build()).setComponents(List.of()).queue(null, err -> {});
        }, err -> {});
    }

    /** Trouble with the server: the admins get pinged. */
    void adminAlert(String text) {
        TextChannel c = ready ? channel("staff") : null;
        if (c == null) return;
        Long role = roles.get(Rank.ADMIN.name());
        c.sendMessage((role == null ? "" : "<@&" + role + "> ") + text).setAllowedMentions(EnumSet.of(Message.MentionType.ROLE)).queue(null, err -> {});
    }

    void adminEmbed(MessageEmbed embed) {
        send("staff", embed);
    }

    /** The filter is not sure about a Discord message: the team looks at it, and punishes with one click if it was meant badly. */
    void reviewSwearing(long user, long channelId, long messageId, String link, String text) {
        TextChannel c = ready ? channel("reports") : null;
        if (c == null) return;
        MessageEmbed e = new EmbedBuilder().setTitle("🤔 Nejistá nadávka na Discordu").setColor(new Color(0xFFAA00))
                .addField("Kdo", "<@" + user + ">", true).addField("Kde", "<#" + channelId + "> · [zpráva](" + link + ")", true)
                .addField("Zpráva", text.isBlank() ? "(prázdná)" : text, false)
                .setFooter("Zpráva zůstala viset, automod si nebyl jistý. Rozhodni ty.").setTimestamp(Instant.now()).build();
        c.sendMessage(staffPing()).setEmbeds(e).setComponents(ActionRow.of(
                Button.danger("case:punish:" + channelId + ":" + messageId + ":" + user, "Smazat a stopka na 1 h").withEmoji(Emoji.fromUnicode("🔨")),
                Button.success("case:done", "V pohodě").withEmoji(Emoji.fromUnicode("✅")))).setAllowedMentions(EnumSet.of(Message.MentionType.ROLE)).queue(null, err -> {});
    }

    /** The team claims a report or bug from the game, then marks it solved. */
    private void caseButton(ButtonInteractionEvent e) {
        if (!isStaff(e.getMember(), STAFF_RANKS)) {
            e.reply("❌ Jen pro tým.").setEphemeral(true).queue();
            return;
        }
        MessageEmbed old = e.getMessage().getEmbeds().isEmpty() ? null : e.getMessage().getEmbeds().get(0);
        EmbedBuilder eb = old == null ? new EmbedBuilder() : new EmbedBuilder(old);
        // bugs are claimed and closed in the game only (/bugs): older bug posts lose their buttons
        if (old != null && old.getTitle() != null && old.getTitle().startsWith("🐞")) {
            e.editComponents(List.of()).queue(null, err -> {});
            e.getHook().sendMessage("ℹ️ Bugy se převezmou a uzavřou jen ve hře: **/bugs**.").setEphemeral(true).queue(null, err -> {});
            return;
        }
        if (e.getComponentId().startsWith("case:punish:")) {
            String[] v = e.getComponentId().split(":");
            var channel = guild.getChannelById(net.dv8tion.jda.api.entities.channel.middleman.GuildMessageChannel.class, v[2]);
            if (channel != null) channel.deleteMessageById(v[3]).queue(null, err -> {});
            guild.retrieveMemberById(v[4]).queue(m -> {
                if (guild.getSelfMember().canInteract(m)) m.timeoutFor(java.time.Duration.ofHours(1)).reason("Nadávka, potvrdil " + e.getUser().getName()).queue(null, err -> {});
            }, err -> {});
            eb.addField("🔨 Potrestal", e.getUser().getAsMention() + " · <t:" + Instant.now().getEpochSecond() + ":R>", false).setColor(RED);
            e.editMessageEmbeds(eb.build()).setComponents(List.of()).queue();
            return;
        }
        if (e.getComponentId().equals("case:claim")) {
            eb.addField("🙋 Vyřizuje", e.getUser().getAsMention(), false).setColor(new Color(0x3498DB));
            e.editMessageEmbeds(eb.build()).setComponents(ActionRow.of(Button.secondary("case:claim", "Převzato").asDisabled(),
                    Button.success("case:done", "Vyřešeno").withEmoji(Emoji.fromUnicode("✅")))).queue();
        } else {
            eb.addField("✅ Vyřešil", e.getUser().getAsMention() + " · <t:" + Instant.now().getEpochSecond() + ":R>", false).setColor(new Color(0x2ECC71));
            e.editMessageEmbeds(eb.build()).setComponents(List.of()).queue();
        }
    }

    /** A new /bug with its screenshot. */
    /** The bug with its picture and the whole report (player, server, console) as a file. False when Discord is off. */
    public boolean bug(int id, String player, String text, String where, File screenshot, String report, Runnable sent) {
        TextChannel c = ready ? channel("bugs") : null;
        if (c == null) return false;
        EmbedBuilder e = new EmbedBuilder().setTitle("🐞 Bug #" + id).setColor(new Color(0xFFAA00))
                .addField("Hráč", MarkdownSanitizer.escape(player), true).addField("Kde", where, true)
                .setDescription(MarkdownSanitizer.escape(text) + "\n\n📄 Celý záznam (hráč, server, konzole) je v příloze **bug" + id + ".txt**.").setTimestamp(Instant.now());
        List<FileUpload> files = new ArrayList<>();
        files.add(DiscordFiles.text("bug" + id + ".txt", report));
        if (screenshot != null && screenshot.isFile()) {
            e.setImage("attachment://bug" + id + ".png");
            try {
                files.add(FileUpload.fromData(java.nio.file.Files.readAllBytes(screenshot.toPath()), "bug" + id + ".png"));
            } catch (java.io.IOException ignored) {
            }
        }
        c.sendMessageEmbeds(e.build()).addFiles(files).queue(ok -> sent.run(), err -> {});
        return true;
    }

    /** Public ban list: who, why and for how long. */
    public void banned(String player, String reason, String length, String staff) {
        send("banlist", new EmbedBuilder().setColor(DARK).setTitle("🚫 " + MarkdownSanitizer.escape(player))
                .setThumbnail("https://mc-heads.net/avatar/" + player + "/64")
                .addField("Důvod", MarkdownSanitizer.escape(plain(reason)), false)
                .addField("Délka", MarkdownSanitizer.escape(plain(length)), true).addField("Udělil", MarkdownSanitizer.escape(staff), true)
                .setFooter("Odvolání: ticket v kanálu tickety").setTimestamp(Instant.now()).build());
    }

    public void unbanned(String player, String staff) {
        send("banlist", new EmbedBuilder().setColor(new Color(0x2ECC71)).setTitle("✅ " + MarkdownSanitizer.escape(player) + ", ban zrušen")
                .setDescription("Zrušil: " + MarkdownSanitizer.escape(staff)).setTimestamp(Instant.now()).build());
    }

    /** Game chat on Discord: only VIP and VIP+ arriving are announced (as in the game). */
    public void joined(String player, Rank rank) {
        send("chat", (rank == Rank.VIP_PLUS ? "🟨" : "🟩") + " **" + MarkdownSanitizer.escape(player) + "** (" + (rank == Rank.VIP_PLUS ? "VIP+" : "VIP") + ") se připojil");
    }

    public void chat(String player, String message) {
        send("chat", "**" + MarkdownSanitizer.escape(player) + "** » " + MarkdownSanitizer.escape(message));
    }

    /** Public: one purchase in the web shop (Tebex) or by SMS, everything that came in it. */
    public void shop(String player, List<String> items) {
        TextChannel c = ready ? channel("vipnew") : null;
        if (c == null || items.isEmpty()) return;
        StringBuilder sb = new StringBuilder();
        for (String i : items) sb.append("• ").append(MarkdownSanitizer.escape(plain(i))).append('\n');
        c.sendMessageEmbeds(new EmbedBuilder().setColor(new Color(0xE0283C))
                        .setTitle("🛒 " + MarkdownSanitizer.escape(player) + " si koupil v shopu")
                        .setDescription(sb + "\nDíky za podporu serveru! ❤")
                        .setThumbnail("https://mc-heads.net/avatar/" + player + "/64").setTimestamp(Instant.now()).build())
                .addComponents(ActionRow.of(Button.link(Vip.SHOP_URL, "Otevřít shop").withEmoji(Emoji.fromUnicode("🛒"))))
                .queue(null, err -> {});
    }

    /** Public: someone bought or received VIP. */
    public void vip(String player, Rank tier, int days, boolean bought) {
        String rank = tier == Rank.VIP_PLUS ? "VIP+" : "VIP";
        send("vipnew", new EmbedBuilder().setColor(tier == Rank.VIP_PLUS ? new Color(0xFFAA00) : new Color(0x55FF55))
                .setTitle("💎 " + MarkdownSanitizer.escape(player) + (bought ? " si koupil " : " obdržel ") + rank)
                .setDescription("Na **" + days + " " + (days == 1 ? "den" : days < 5 ? "dny" : "dní") + "**" + (bought ? ", děkujeme za podporu serveru! ❤" : "!"))
                .setThumbnail("https://mc-heads.net/avatar/" + player + "/64").setTimestamp(Instant.now()).build());
    }

    /** A vote on CraftList: who voted, and a button for everybody else. */
    public void vote(String player) {
        TextChannel c = ready ? channel("vote") : null;
        if (c == null) return;
        c.sendMessageEmbeds(new EmbedBuilder().setColor(new Color(0xE0242E))
                .setTitle("🗳 " + MarkdownSanitizer.escape(player) + " hlasoval za server!")
                .setDescription("Za hlas dostal **bednu zdarma** v lobby. Hlasuj taky, jde to každé **2 hodiny** a každý hlas = 1 bedna. 🎁")
                .setThumbnail("https://mc-heads.net/avatar/" + player + "/64").setTimestamp(Instant.now()).build())
                .addComponents(ActionRow.of(Button.link(CraftlistVotes.VOTE_URL, "Hlasovat na CraftListu").withEmoji(Emoji.fromUnicode("🗳"))))
                .queue(null, err -> {});
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onJoin(PlayerJoinEvent e) {
        PlayerData d = plugin.data(e.getPlayer());
        if (d.discordId != null) sync(d);
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onQuit(PlayerQuitEvent e) {
    }

    /** A new member gets a short welcome in the chat. */
    @Override
    public void onGuildMemberJoin(GuildMemberJoinEvent e) {
        if (!ready || e.getUser().isBot()) return;
        community.join(e);
    }

    // ---------------------------------------------------------------- status message

    private void updateStatus() {
        if (ready && jda != null && jda.getStatus() == JDA.Status.CONNECTED) jda.getPresence().setActivity(Activity.playing(Bukkit.getOnlinePlayers().size() + " hráčů · " + Text.SITE));
        TextChannel c = ready ? channel("status") : null;
        if (c == null) return;
        List<String> names = new ArrayList<>();
        for (Player p : Bukkit.getOnlinePlayers()) if (!plugin.duty().invisible(p)) names.add(MarkdownSanitizer.escape(plugin.disguise().shownName(p)));
        names.sort(String.CASE_INSENSITIVE_ORDER);
        String list = names.isEmpty() ? "*nikdo*" : String.join(", ", names.size() > 40 ? names.subList(0, 40) : names) + (names.size() > 40 ? " …" : "");
        MessageEmbed embed = new EmbedBuilder().setTitle("RLGMNG.eu: stav serveru").setColor(RED)
                .setDescription("🟢 **Online**\nAdresa: `" + Text.SITE + "`")
                .addField("Hráči", names.size() + " / " + Motd.maxShown(Bukkit.getOnlinePlayers().size()), true)
                .addField("TPS", String.format("%.1f", Math.min(20, Bukkit.getTPS()[0])), true)
                .addField("Kdo hraje", list, false)
                .setFooter("Aktualizuje se každou minutu").setTimestamp(Instant.now()).build();
        String id = plugin.getConfig().getString("discord.status-message");
        if (id != null) {
            c.editMessageEmbedsById(id, embed).queue(null, err -> postStatus(c, embed));
        } else postStatus(c, embed);
    }

    private void postStatus(TextChannel c, MessageEmbed embed) {
        c.sendMessageEmbeds(embed).queue(m -> Bukkit.getScheduler().runTask(plugin, () -> {
            plugin.getConfig().set("discord.status-message", m.getId());
            plugin.saveConfig();
        }), err -> {});
    }

    // ---------------------------------------------------------------- messages: helper and suggestions

    @Override
    public void onMessageReceived(MessageReceivedEvent e) {
        if (!ready || e.getAuthor().isBot() || !e.isFromGuild()) return;
        long ch = e.getChannel().getIdLong();
        if (!Long.valueOf(ch).equals(channels.get("helper"))) community.message(e);
        if (Long.valueOf(ch).equals(channels.get("ideas"))) {
            Message m = e.getMessage();
            m.addReaction(Emoji.fromUnicode("👍")).queue(null, err -> {});
            m.addReaction(Emoji.fromUnicode("👎")).queue(null, err -> {});
            m.createThreadChannel("💬 Diskuze, " + e.getMember().getEffectiveName()).queue(null, err -> {});
            return;
        }
    }

    private static boolean unknown(MessageEmbed answer) {
        return answer.getTitle() != null && answer.getTitle().startsWith("🤔");
    }

    /** Questions the bot could not answer, until the asker says whether they want a ticket. The oldest go first. */
    private final Map<String, String> unanswered = java.util.Collections.synchronizedMap(new java.util.LinkedHashMap<>() {
        @Override protected boolean removeEldestEntry(Map.Entry<String, String> eldest) {
            return size() > 500;
        }
    });

    /** The answer in a message only the asker sees; without one the bot offers a ticket first. On the server thread. */
    private void answerPrivately(net.dv8tion.jda.api.interactions.InteractionHook hook, Member member, String question) {
        Bukkit.getScheduler().runTask(plugin, () -> {
            MessageEmbed answer = answer(question);
            if (!unknown(answer) || member == null) {
                hook.sendMessageEmbeds(answer).setEphemeral(true).queue();
                return;
            }
            String token = java.util.UUID.randomUUID().toString().substring(0, 8);
            unanswered.put(token, question);
            MessageEmbed offer = new net.dv8tion.jda.api.EmbedBuilder(answer).appendDescription("\n\n**Chceš na to založit ticket?** Přečte si to někdo z týmu."
                    + "\n⚠️ Jestli to bude nějaká kravina, ticket ti rovnou zavřeme.").build();
            hook.sendMessageEmbeds(offer).setEphemeral(true).addComponents(ActionRow.of(
                    Button.success("help:ticket:" + token, "Založit ticket").withEmoji(Emoji.fromUnicode("🎫")),
                    Button.secondary("help:noticket:" + token, "Ne, díky"))).queue(null, err -> unanswered.remove(token));
        });
    }

    /** The asker's answer to the offer above. */
    private void ticketOffer(ButtonInteractionEvent e) {
        String[] id = e.getComponentId().split(":");
        boolean wants = id[1].equals("ticket");
        String question = unanswered.remove(id[2]);
        if (!wants) {
            e.editMessage("👍 Dobrý, ticket nezakládám. Klidně se zeptej jinak.").setEmbeds(List.of()).setComponents(List.of()).queue(null, err -> {});
            return;
        }
        Member member = e.getMember();
        if (question == null || member == null) {
            e.editMessage("⌛ Tahle nabídka už neplatí, zeptej se prosím znovu.").setEmbeds(List.of()).setComponents(List.of()).queue(null, err -> {});
            return;
        }
        e.deferEdit().queue(null, err -> {});
        var hook = e.getHook();
        Bukkit.getScheduler().runTask(plugin, () -> tickets.create(member, DiscordTickets.type("support"), Map.of("Otázka z pomocníka", MarkdownSanitizer.escape(question)),
                c -> hook.editOriginal("🎫 Hotovo, tvůj ticket: " + c.getAsMention() + ". Ozve se ti někdo z týmu.").setEmbeds(List.of()).setComponents(List.of()).queue(null, err -> {}),
                err -> hook.editOriginal("❌ Ticket se nepovedlo založit, zkus to tlačítkem v " + mention("tickets") + ".").setEmbeds(List.of()).setComponents(List.of()).queue(null, x -> {})));
    }

    /** One topic of the helper: words that point at it, and the answer. */
    private record Faq(String[] words, String title, String text) {}

    private List<Faq> faqs() {
        return List.of(
                new Faq(new String[]{"ip", "adresa", "pripoj", "jak se dostanu", "verze", "server adresa"}, "🎮 Jak se připojit",
                        "Adresa: **`" + Text.SITE + "`** (Minecraft Java Edition).\nPo připojení se zaregistruj: `/register heslo heslo`, příště `/login heslo`."),
                new Faq(new String[]{"registr", "login", "heslo", "zapomnel"}, "🔐 Registrace a heslo",
                        "Při prvním připojení: `/register heslo heslo`. Pak vždy `/login heslo`.\nZapomenuté heslo? Napiš sem nebo do " + mention("talk") + " a ozve se tým."),
                new Faq(new String[]{"vip", "vip+", "vyhod", "koupit", "rank", "shop", "obchod", "starter", "boost", "koupit coin"}, "💎 VIP a shop",
                        "**VIP** stojí 60 Kč (2,5 €) a **VIP+** 199 Kč (8 €) na měsíc. Platí se kartou v [shopu na webu](" + Vip.SHOP_URL + ") nebo přes SMS, VIP se pak zapne samo. V shopu jsou i **coiny, boosty a starter packy**. "
                        + "Ceny, výhody a přesné SMS najdeš v " + mention("vip") + ", ve hře pod zlatým ingotem v lobby. VIP se dá vyhrát i v **bednách**."),
                new Faq(new String[]{"propoj", "link", "discord ucet", "role", "500 coin"}, "🔗 Propojení účtu",
                        "Ve hře napiš `/link`: dostaneš 6místný kód. Tady pak `/link <kód>`.\nDostaneš **500 coinů** (jednou), roli podle ranku a přezdívku ze hry.\nNávod je v " + mention("link") + "."),
                new Faq(new String[]{"pravidl", "smim", "zakaz", "povolen"}, "📜 Pravidla", "Všechna pravidla najdeš v " + mention("rules") + ". Ve hře `/pravidla`."),
                new Faq(new String[]{"ban", "odvol", "unban", "zabanova"}, "🔨 Ban a odvolání",
                        "Seznam banů je v " + mention("banlist") + ". Pokud nesouhlasíš, podej odvolání tlačítkem v " + mention("tickets") + "."),
                new Faq(new String[]{"report", "nahlas", "cheat", "hack", "podvad", "uraz"}, "🚩 Nahlášení hráče",
                        "Ve hře `/report <hráč>`, nebo tlačítko v " + mention("tickets") + ". Hlášení vidí jen tým."),
                new Faq(new String[]{"bug", "chyb", "nefunguje", "zasekl", "glitch"}, "🐞 Chyba ve hře",
                        "Ve hře `/chyba <popis>` (pošle i obrázek místa), nebo tlačítko v " + mention("tickets") + ". Za užitečná hlášení bývá odměna."),
                new Faq(new String[]{"hry", "minihr", "co hrat", "hlavni", "original", "redline original", "bublina", "katastrofy", "factory", "bedwars", "murder", "pillars", "speed builders", "build battle", "block party", "duel", "spy", "spion", "party games"}, "🎲 Hry",
                        "Redline Originals, naše ručně vyrobené hry: **Bublina** (survival s mluvící koulí), **Katastrofy** a **Redline Factory**.\nDalší hry: BedWars (Solos/Duos/Quads), Murder Mystery, Find the Spy, Pillars, Speed Builders, Build Battle, Party Games, Block Party, Duels, Parkour, "
                                + "Survival a Skyblock.\nVšechno najdeš v lobby přes **kompas** nebo u NPC."),
                new Faq(new String[]{"coin", "penize", "vydelat", "gg"}, "🪙 Coiny",
                        "Coiny dostáváš za hry (výhry, zabití), denní odměnu u kurýra, za GG po hře (25), za propojení Discordu (500) a za úrovně.\nVIP dává víc coinů z her."),
                new Faq(new String[]{"bedn", "crate", "kosmetik", "klobou", "kridl", "plast", "gadget", "satnik"}, "🎁 Bedny a kosmetika",
                        "Bedny jsou v lobby, padají z nich klobouky, boty, pláště a křídla, gadgety, proměny a VIP.\n"
                                + "Bedny **zdarma** občas padnou ze her (VIP mají víc štěstí) a VIP dostává bedny zdarma každý měsíc, nad bednou v lobby uvidíš, kolik jich máš.\nNasadíš je v **šatníku** (armor stand v hotbaru)."),
                new Faq(new String[]{"resource", "textur", "pack", "balicek"}, "🖼 Resource pack",
                        "Server používá vlastní resource pack (ikony, kosmetika, zvuky). Při připojení ho **přijmi**: bez něj tě server nepustí."),
                new Faq(new String[]{"survival", "residenc", "claim", "pozemek"}, "🌲 Survival",
                        "Survival má ochranu pozemků, joby, trh a domovy. Pozemek zabereš přes `/res`. VIP má větší rezidence a víc domovů."),
                new Faq(new String[]{"skyblock", "ostrov"}, "☁ Skyblock", "Skyblock najdeš v kompasu. Ostrov se ti uloží, můžeš se kdykoli vrátit."),
                new Faq(new String[]{"vez", "veze", "tower", "roguelike"}, "🧗 Roguelike Tower",
                        "Naše nová Redline Original minihra: věž o 25 patrech (5 fází, na vrcholu každé boss). Po každém patře si vybereš 1 ze 3 vylepšení. **Denní výzva** = stejná věž pro všechny, denní a týdenní žebříček s odměnami. Ve hře `/vez` nebo hvězda v kompasu."),
                new Faq(new String[]{"parkour", "skakani"}, "⛰ Parkour", "V lobby je parkour i týdenní výzva. V herní čekárně zlatá deska = nekonečný parkour (1 coin za skok, max 150 denně)."),
                new Faq(new String[]{"helper", "nabor", "stat se", "admin", "moderator", "tym", "staff"}, "🛡 Tým serveru",
                        "Tým poznáš podle role: Helper, Moderátor, Admin. Nábor vždy oznamujeme v " + mention("news") + "."),
                new Faq(new String[]{"jazyk", "anglict", "english", "language"}, "🌍 Jazyk", "Jazyk ve hře přepneš příkazem `/lang`."),
                new Faq(new String[]{"denni", "odmena", "daily", "kuryr"}, "📅 Denní odměna", "Kurýr u spawnu v lobby ti každý den dá odměnu. VIP má bonus x1,5 / x2."),
                new Faq(new String[]{"navrh", "napad", "zlepsen"}, "💡 Návrhy", "Svůj nápad napiš do " + mention("ideas") + ", ostatní hlasují a diskutují ve vlákně."));
    }

    static String norm(String s) {
        return Normalizer.normalize(s.toLowerCase(), Normalizer.Form.NFD).replaceAll("\\p{M}", "").replaceAll("[^a-z0-9+ ]", " ").replaceAll(" +", " ").trim();
    }

    /** The helper: live data for some questions, otherwise the best matching topic (called on the server thread). */
    private MessageEmbed answer(String question) {
        String q = " " + norm(question) + " ";
        // live answers
        java.util.regex.Matcher stat = java.util.regex.Pattern.compile("(?:stat\\w*|staty)\\s+([a-z0-9_]{3,16})").matcher(q);
        if (stat.find()) return stats(stat.group(1));
        for (String[] board : new String[][]{{"bedwars", "bw"}, {"pillars", "pl"}, {"duel", "duels"}, {"parkour", "jr"}, {"level", "level"}})
            if (q.contains(" top ") && q.contains(board[0])) return top(board[1]);
        if (q.contains("kolik") && (q.contains("hrac") || q.contains("lidi") || q.contains("online")) || q.contains(" kdo hraje") || q.contains(" online ")) {
            int n = 0;
            for (Player p : Bukkit.getOnlinePlayers()) if (!plugin.duty().invisible(p)) n++;
            return card("🟢 Právě hraje " + n + " " + (n == 1 ? "hráč" : n < 5 && n > 0 ? "hráči" : "hráčů")).setDescription("Seznam je v " + mention("status") + ". Připoj se: `" + Text.SITE + "`").build();
        }
        if (q.contains(" lag") || q.contains(" tps") || q.contains("seka")) {
            double tps = Math.min(20, Bukkit.getTPS()[0]);
            return card("📈 Výkon serveru").setDescription("TPS je teď **" + String.format("%.1f", tps) + "** z 20 " + (tps > 18 ? "– server jede v pohodě. Lag bude spíš u tebe (internet, FPS)." : "– server má teď víc práce, už se na to díváme."))
                    .build();
        }
        Faq best = null;
        int bestScore = 0;
        for (Faq f : faqs()) {
            int score = 0;
            // matched at the start of a word, so "ip" is not found in "vip"
            for (String w : f.words()) if (q.contains(" " + norm(w))) score += norm(w).length() > 3 ? 2 : 1;
            if (score > bestScore) {
                bestScore = score;
                best = f;
            }
        }
        if (best != null) return card(best.title()).setDescription(best.text()).build();
        return card("🤔 Tohle nevím").setColor(DARK).setDescription("Na tohle zatím odpověď nemám. Zkus to říct jinak, třeba *jak se připojím*, *VIP*, *coiny*, "
                + "*bedny*, *propojení účtu*, *ban*, *bug*.").build();
    }

    // ---------------------------------------------------------------- buttons and forms

    @Override
    public void onButtonInteraction(ButtonInteractionEvent e) {
        if (!ready) return;
        String id = e.getComponentId();
        if (id.startsWith("tk:")) tickets.button(e);
        else if (id.startsWith("adm:")) admin.button(e);
        else if (id.startsWith("rep:")) admin.reportButton(e);
        else if (id.startsWith("apl:")) admin.appealButton(e);
        else if (id.startsWith("role:")) community.roleButton(e);
        else if (id.startsWith("help:ticket:") || id.startsWith("help:noticket:")) ticketOffer(e);
        else if (id.equals("gw:join")) giveaways.join(e);
        else if (id.startsWith("case:")) caseButton(e);
        else if (id.startsWith("room:")) rooms.button(e);
        else if (id.equals("help:ask")) e.replyModal(Modal.create("help:ask", "❓ Zeptej se").addComponents(
                Label.of("Tvoje otázka", TextInput.create("q", TextInputStyle.PARAGRAPH).setRequiredRange(3, 500).build())).build()).queue(null, err -> {});
    }

    @Override
    public void onEntitySelectInteraction(net.dv8tion.jda.api.events.interaction.component.EntitySelectInteractionEvent e) {
        if (ready && e.getComponentId().startsWith("room:sel:")) rooms.select(e);
    }

    @Override
    public void onGuildVoiceUpdate(net.dv8tion.jda.api.events.guild.voice.GuildVoiceUpdateEvent e) {
        if (ready && rooms != null) rooms.voice(e);
    }

    @Override
    public void onModalInteraction(ModalInteractionEvent e) {
        if (!ready) return;
        String id = e.getModalId();
        if (id.startsWith("tk:modal:")) tickets.modal(e);
        else if (id.equals("tk:closing")) tickets.closing(e);
        else if (id.startsWith("adm:m:")) admin.modal(e);
        else if (id.startsWith("rep:m:")) admin.reportModal(e);
        else if (id.equals("cl:post")) giveaways.changelogModal(e);
        else if (id.startsWith("room:m:")) rooms.modal(e);
        else if (id.equals("help:ask")) {
            String q = "";
            for (ModalMapping m : e.getValues()) if (m.getCustomId().equals("q")) q = m.getAsString();
            String question = q;
            e.deferReply(true).queue();
            answerPrivately(e.getHook(), e.getMember(), question);
        }
    }

    // ---------------------------------------------------------------- helpers for the other Discord parts

    /** The member has one of these team roles (or is a Discord administrator). */
    boolean isStaff(Member m, Rank... ranks) {
        if (m == null) return false;
        if (m.hasPermission(Permission.ADMINISTRATOR)) return true;
        for (Rank r : ranks) {
            Long id = roles.get(r.name());
            if (id != null && m.getRoles().stream().anyMatch(x -> x.getIdLong() == id)) return true;
        }
        return false;
    }

    /** The game name linked to this Discord user, or null. */
    String linkedPlayer(String discordId) {
        if (Bukkit.isPrimaryThread()) return linkedNow(discordId);
        // Discord's threads must not walk the player data while the server changes it: ask the server thread
        try {
            return Bukkit.getScheduler().callSyncMethod(plugin, () -> linkedNow(discordId)).get(3, java.util.concurrent.TimeUnit.SECONDS);
        } catch (Exception e) {
            return null;
        }
    }

    private String linkedNow(String discordId) {
        for (PlayerData d : plugin.dataStore().all().values()) if (discordId.equals(d.discordId)) return d.name;
        return null;
    }

    /** Coins in the game for a linked Discord user (on the server thread). */
    void giveCoins(String discordId, int coins, String reason) {
        Bukkit.getScheduler().runTask(plugin, () -> {
            for (var en : plugin.dataStore().all().entrySet()) {
                PlayerData d = en.getValue();
                if (!discordId.equals(d.discordId)) continue;
                d.coins += coins;
                plugin.dataStore().markDirty();
                Player p = Bukkit.getPlayer(en.getKey());
                if (p != null) {
                    Lang.msg(p, "discord.coins", coins, reason);
                    plugin.lobby().refreshSidebar(p);
                }
                return;
            }
        });
    }

    // ---------------------------------------------------------------- linking and roles

    /** /link in game: a six-digit code, valid for 10 minutes. */
    public void linkCode(Player p) {
        if (!ready) {
            Lang.msg(p, "discord.link.off");
            return;
        }
        PlayerData d = plugin.data(p);
        if (d.discordId != null) {
            Lang.msg(p, "discord.link.already");
            return;
        }
        codes.values().removeIf(u -> u.equals(p.getUniqueId()));
        String code;
        do code = String.format("%06d", rnd.nextInt(1_000_000)); while (codes.containsKey(code));
        codes.put(code, p.getUniqueId());
        codeExpiry.put(code, System.currentTimeMillis() + 10 * 60_000);
        Lang.msg(p, "discord.link.code", code, plugin.getConfig().getInt("discord.link-reward", 500));
    }

    /** /discord unlink in game. */
    public void unlink(Player p) {
        PlayerData d = plugin.data(p);
        if (d.discordId == null) {
            Lang.msg(p, "discord.link.none");
            return;
        }
        String old = d.discordId;
        d.discordId = null;
        plugin.dataStore().markDirty();
        Lang.msg(p, "discord.unlinked");
        if (guild != null) guild.retrieveMemberById(old).queue(m -> applyRoles(m, null, null), err -> {});
    }

    /** Keeps one linked member's roles (rank + "linked") and nickname in step with the game. */
    public void sync(PlayerData d) {
        if (!ready || guild == null || d.discordId == null) return;
        Rank rank = Rank.of(d.rank) == Rank.DEFAULT ? Rank.timedVip(d) : Rank.of(d.rank);
        String name = d.name;
        guild.retrieveMemberById(d.discordId).queue(m -> applyRoles(m, rank, name), err -> {});
    }

    private void syncAll() {
        if (!ready) return;
        for (PlayerData d : plugin.dataStore().all().values()) if (d.discordId != null) sync(d);
    }

    /** {@code rank} null = the member is no longer linked: every bot role comes off. */
    private void applyRoles(Member m, Rank rank, String name) {
        List<Role> add = new ArrayList<>(), remove = new ArrayList<>();
        for (Rank r : SYNCED) {
            Role role = guild.getRoleById(roles.getOrDefault(r.name(), 0L));
            if (role == null) continue;
            boolean want = rank == r;
            if (want && !m.getRoles().contains(role)) add.add(role);
            if (!want && m.getRoles().contains(role)) remove.add(role);
        }
        Role linked = guild.getRoleById(roles.getOrDefault(LINKED, 0L));
        if (linked != null) {
            if (rank != null && !m.getRoles().contains(linked)) add.add(linked);
            if (rank == null && m.getRoles().contains(linked)) remove.add(linked);
        }
        // roles above the bot (Founder) can't be handed out by it: JDA refuses the whole change, so they are left alone
        add.removeIf(r -> !guild.getSelfMember().canInteract(r));
        remove.removeIf(r -> !guild.getSelfMember().canInteract(r));
        if (!add.isEmpty() || !remove.isEmpty()) guild.modifyMemberRoles(m, add, remove).queue(null, err -> {});
        // the server owner's nickname can't be changed by a bot - that just fails quietly
        if (name != null && !name.equals(m.getNickname()) && guild.getSelfMember().canInteract(m))
            m.modifyNickname(name).queue(null, err -> {});
    }

    // ---------------------------------------------------------------- slash commands

    private void commands() {
        guild.updateCommands().addCommands(
                Commands.slash("link", "Propoj svůj Minecraft účet (kód získáš ve hře příkazem /link)")
                        .addOption(OptionType.STRING, "kod", "Šestimístný kód ze hry", true),
                Commands.slash("clear", "Smazat zprávy v tomhle kanálu (tým)").setDefaultPermissions(DefaultMemberPermissions.enabledFor(Permission.MESSAGE_MANAGE))
                        .addOptions(new OptionData(OptionType.INTEGER, "pocet", "Kolik zpráv smazat (1-100)", true).setRequiredRange(1, 100)),
                Commands.slash("reward", "Odměnit hráče coiny (tým)").setDefaultPermissions(DefaultMemberPermissions.enabledFor(Permission.MODERATE_MEMBERS)).addOptions(
                        new OptionData(OptionType.STRING, "hrac", "Jméno ve hře", true),
                        new OptionData(OptionType.STRING, "duvod", "Za co", true).addChoice("Nahlášení chyby", "bug").addChoice("Nahlášení hráče", "report").addChoice("Věrnost", "loyalty"),
                        new OptionData(OptionType.INTEGER, "castka", "Kolik coinů (100 až 1000)", true).setRequiredRange(StaffRewards.MIN, StaffRewards.MAX)),
                Commands.slash("online", "Kdo je teď na serveru"),
                Commands.slash("pomoc", "Zeptej se bota na cokoli o serveru").addOption(OptionType.STRING, "otazka", "Tvoje otázka", true),
                Commands.slash("stats", "Statistiky hráče").addOption(OptionType.STRING, "hrac", "Jméno ve hře", true),
                Commands.slash("top", "Nejlepší hráči").addOptions(new OptionData(OptionType.STRING, "zebricek", "Který žebříček", true)
                        .addChoice("Level", "level").addChoice("Bublina", "bublina").addChoice("BedWars", "bw").addChoice("Pillars", "pl")
                        .addChoice("Duels", "duels").addChoice("Nekonečný parkour", "jr")),
                Commands.slash("rank", "Tvoje karta levelu na Discordu").addOption(OptionType.USER, "uzivatel", "Čí kartu ukázat", false),
                Commands.slash("toplevel", "Nejaktivnější na Discordu"),
                Commands.slash("giveaway", "Giveawaye (tým)").setDefaultPermissions(DefaultMemberPermissions.enabledFor(Permission.MODERATE_MEMBERS)).addSubcommands(
                        new SubcommandData("start", "Spustit giveaway").addOption(OptionType.STRING, "cena", "Co se vyhrává", true)
                                .addOption(OptionType.STRING, "doba", "Jak dlouho: 30m, 2h, 1d, 1d12h", true)
                                .addOption(OptionType.INTEGER, "vitezu", "Kolik výherců (1-10)", false)
                                .addOption(OptionType.BOOLEAN, "jen_propojeni", "Jen hráči s propojeným účtem", false),
                        new SubcommandData("end", "Ukončit a vylosovat hned").addOption(OptionType.STRING, "id", "ID zprávy s giveawayem", true),
                        new SubcommandData("reroll", "Vylosovat znovu").addOption(OptionType.STRING, "id", "ID zprávy s giveawayem", true)),
                DiscordFiles.command(),
                Commands.slash("changelog", "Oznámit novinky (Admin)").setDefaultPermissions(DefaultMemberPermissions.enabledFor(Permission.BAN_MEMBERS))).complete();
    }

    @Override
    public void onSlashCommandInteraction(SlashCommandInteractionEvent e) {
        String name = e.getName();
        if (!ready) {
            e.reply("Bot se ještě spouští, zkus to za chvíli.").setEphemeral(true).queue();
            return;
        }
        switch (name) {
            case "clear" -> {
                clear(e);
                return;
            }
            case "pomoc" -> {
                e.deferReply(true).queue();
                answerPrivately(e.getHook(), e.getMember(), e.getOption("otazka").getAsString());
                return;
            }
            case "rank" -> {
                community.rank(e);
                return;
            }
            case "toplevel" -> {
                community.top(e);
                return;
            }
            case "giveaway" -> {
                giveaways.command(e);
                return;
            }
            case "changelog" -> {
                giveaways.changelogCommand(e);
                return;
            }
            case "reward" -> {
                admin.rewardCommand(e);
                return;
            }
            case "soubory" -> {
                files.slash(e);
                return;
            }
            default -> {}
        }
        long ch = e.getChannel().getIdLong();
        boolean botChannel = Long.valueOf(ch).equals(channels.get("commands")) || Long.valueOf(ch).equals(channels.get("helper"));
        // the public commands belong in the bot channels; elsewhere only the asker sees the answer
        boolean secret = name.equals("link") || !botChannel;
        e.deferReply(secret).queue();
        String user = e.getUser().getId();
        // game data is read and changed on the server thread
        Bukkit.getScheduler().runTask(plugin, () -> {
            try {
                switch (name) {
                    case "link" -> e.getHook().sendMessage(link(user, e.getOption("kod").getAsString().trim())).queue();
                    case "online" -> {
                        List<String> names = new ArrayList<>();
                        for (Player p : Bukkit.getOnlinePlayers()) if (!plugin.duty().invisible(p)) names.add(MarkdownSanitizer.escape(plugin.disguise().shownName(p)));
                        e.getHook().sendMessage("🟢 **" + names.size() + "** hráčů online" + (names.isEmpty() ? "" : ": " + String.join(", ", names))).queue();
                    }
                    case "stats" -> e.getHook().sendMessageEmbeds(stats(e.getOption("hrac").getAsString().trim())).queue();
                    case "top" -> e.getHook().sendMessageEmbeds(top(e.getOption("zebricek").getAsString())).queue();
                    default -> e.getHook().sendMessage("?").queue();
                }
            } catch (Exception ex) {
                e.getHook().sendMessage("Něco se pokazilo, zkus to znovu.").queue();
            }
        });
    }

    /** /clear: checked again here (the command's default rights can be changed in the server settings); logs stay untouchable. */
    private void clear(SlashCommandInteractionEvent e) {
        Member m = e.getMember();
        if (m == null || !e.getChannelType().isGuild() || !m.hasPermission(e.getGuildChannel(), Permission.MESSAGE_MANAGE)) {
            e.reply("❌ Na tohle nemáš právo.").setEphemeral(true).queue();
            return;
        }
        Category logsCat = category("logs");
        if (e.getChannelType() != net.dv8tion.jda.api.entities.channel.ChannelType.TEXT || logsCat != null && logsCat.equals(e.getChannel().asTextChannel().getParentCategory())) {
            e.reply("❌ Tady mazat nejde (logy zůstávají, jak jsou).").setEphemeral(true).queue();
            return;
        }
        int n = e.getOption("pocet").getAsInt();
        TextChannel c = e.getChannel().asTextChannel();
        e.deferReply(true).queue();
        c.getIterableHistory().takeAsync(n).thenAccept(list -> {
            // posts of the bot with buttons (panels) stay
            List<Message> gone = list.stream().filter(x -> x.getAuthor().getIdLong() != jda.getSelfUser().getIdLong() || x.getComponents().isEmpty()).toList();
            c.purgeMessages(gone);
            e.getHook().sendMessage("🧹 Smazáno zpráv: **" + gone.size() + "**").setEphemeral(true).queue();
            logs.log("log-discord", "🧹 " + e.getUser().getAsMention() + " smazal " + gone.size() + " zpráv v " + c.getAsMention());
        });
    }

    private String link(String discordId, String code) {
        // six digits can't be guessed in 5 tries per 10 minutes
        long now = System.currentTimeMillis();
        long[] tries = linkTries.computeIfAbsent(discordId, k -> new long[]{0, now});
        if (now - tries[1] > 600_000) {
            tries[0] = 0;
            tries[1] = now;
        }
        if (tries[0] >= 5) return "⏳ Moc pokusů. Zkus to znovu za pár minut.";
        if (!codes.containsKey(code)) tries[0]++;
        Long exp = codeExpiry.get(code);
        UUID id = codes.get(code);
        if (id == null || exp == null || exp < System.currentTimeMillis()) return "❌ Neplatný nebo prošlý kód. Ve hře napiš `/link` a zkus to znovu.";
        for (PlayerData other : plugin.dataStore().all().values())
            if (discordId.equals(other.discordId)) return "❌ Tento Discord už je propojený s účtem **" + MarkdownSanitizer.escape(other.name) + "**. Ve hře napiš `/discord unlink`.";
        codes.remove(code);
        codeExpiry.remove(code);
        PlayerData d = plugin.dataStore().get(id);
        d.discordId = discordId;
        int reward = plugin.getConfig().getInt("discord.link-reward", 500);
        boolean paid = !d.discordRewarded && reward > 0;
        if (paid) {
            d.discordRewarded = true;
            d.coins += reward;
        }
        plugin.dataStore().markDirty();
        sync(d);
        Player p = Bukkit.getPlayer(id);
        if (p != null) {
            Lang.msg(p, "discord.linked", paid ? reward : 0);
            Sfx.play(p, Sfx.ACHIEVEMENT, 0.8f, 1.2f);
            plugin.lobby().refreshSidebar(p);
        }
        return "✅ Propojeno s **" + MarkdownSanitizer.escape(d.name) + "**!" + (paid ? " Ve hře jsi dostal **" + reward + " coinů**." : "");
    }

    private PlayerData byName(String name) {
        UUID id = plugin.dataStore().find(name);
        return id == null ? null : plugin.dataStore().peek(id);
    }

    private MessageEmbed stats(String name) {
        PlayerData d = byName(name);
        if (d == null) return new EmbedBuilder().setColor(RED).setDescription("Hráč **" + MarkdownSanitizer.escape(name) + "** u nás ještě nehrál.").build();
        Rank r = Rank.of(d.rank) == Rank.DEFAULT ? Rank.timedVip(d) : Rank.of(d.rank);
        return new EmbedBuilder().setTitle("📈 " + MarkdownSanitizer.escape(d.name)).setColor(RED).setFooter(FOOTER)
                .setThumbnail("https://mc-heads.net/avatar/" + d.name + "/64")
                .addField("Rank", r == Rank.DEFAULT ? "Hráč" : roleName(r), true)
                .addField("Level", String.valueOf(d.level), true)
                .addField("Odehráno", (d.playMinutes / 60) + " h", true)
                .addField("BedWars", d.bwWins + " výher · " + d.bwKills + " zabití", true)
                .addField("Pillars", d.plWins + " výher · " + d.plKills + " zabití", true)
                .addField("Duels", d.duelWins + " výher · " + d.duelRankedWins + " ranked", true)
                .addField("Parkour", "rekord " + d.jrBest, true).build();
    }

    private MessageEmbed top(String board) {
        String title;
        ToLongFunction<PlayerData> f;
        switch (board) {
            case "bublina" -> { title = "Bublina: level"; f = d -> BubbleTop.levelScore(d) > 0 ? d.bubbleLevel : 0; }
            case "bw" -> { title = "BedWars: výhry"; f = d -> d.bwWins; }
            case "pl" -> { title = "Pillars: výhry"; f = d -> d.plWins; }
            case "duels" -> { title = "Duels: výhry"; f = d -> d.duelWins; }
            case "jr" -> { title = "Nekonečný parkour: rekord"; f = d -> d.jrBest; }
            default -> { title = "Level"; f = d -> d.level; }
        }
        List<PlayerData> all = new ArrayList<>();
        for (PlayerData d : plugin.dataStore().all().values()) if (d.name != null && f.applyAsLong(d) > 0) all.add(d);
        all.sort(Comparator.comparingLong(f).reversed());
        StringBuilder sb = new StringBuilder();
        String[] medal = {"🥇", "🥈", "🥉"};
        for (int i = 0; i < Math.min(10, all.size()); i++)
            sb.append(i < 3 ? medal[i] : "`#" + (i + 1) + "`").append(" **").append(MarkdownSanitizer.escape(all.get(i).name)).append("**: ").append(f.applyAsLong(all.get(i))).append("\n");
        return new EmbedBuilder().setTitle("🏆 TOP 10: " + title).setColor(RED).setFooter(FOOTER).setDescription(sb.length() == 0 ? "*zatím nikdo*" : sb.toString()).build();
    }
}
