package eu.theredline.core;

import eu.theredline.core.bw.BedWars;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.Sound;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.plugin.PluginManager;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.util.Arrays;
import java.util.UUID;
import java.util.stream.Collectors;

public final class RedlineCore extends JavaPlugin {
    private static RedlineCore instance;
    private DataStore data;
    private Lobby lobby;
    private CosmeticManager cosmetics;
    private Crates crates;
    private Survival survival;
    private ResourcePack pack;
    private NameTags names;
    private Chat chat;
    private Punishments punishments;
    private AdminMenu admin;
    private Npcs npcs;
    private Jobs jobs;
    private Claims claims;
    private Games<BedWars> bedwars;
    private Games<eu.theredline.core.bb.BuildBattle> buildBattle;
    private Games<eu.theredline.core.pl.Pillars> pillars;
    private Games<eu.theredline.core.spb.SpeedBuilders> speedBuilders;
    private eu.theredline.core.spb.SbBuilds speedBuilds;
    private Duels duels;
    private Games<eu.theredline.core.spy.SpyGame> spy;
    private Games<eu.theredline.core.dis.Disasters> disasters;
    private Games<PartyGames> partyGames;
    private Quests quests;
    private DailyShop dailyShop;
    private Parties parties;
    private Tips tips;
    private WorldVotes worldVotes;
    private LobbyTutorial lobbyTutorial;
    private Parkour parkour;
    private GameLobby gameLobby;
    private JumpRun jumpRun;
    private TowerGame tower;
    private Victory victory;
    private AfterGame afterGame;
    private Shop shop;
    private AntiCheat antiCheat;
    private Reports reports;
    private Bugs bugs;
    private Vip vip;
    private CraftlistVotes votes;
    private Boosts boosts;
    private HubGifts hubGifts;
    private DiscordBot discord;
    private StaffRewards staffRewards;
    private OldPvp oldPvp;
    private Disguise disguise;
    private Duty duty;
    private Accounts accounts;
    private Afk afk;
    private Leaderboards leaderboards;
    private Help help;
    private LogoBoard logoBoard;
    private SurvivalExtras extras;
    private Market market;
    private Skyblock skyblock;
    private LaunchPads pads;
    private SurvivalSpawn sspawn;
    private PackRoom packRoom;
    private BubbleSpawn bspawn;
    private Bubble bubble;
    private Tycoon tycoon;
    private Backups backups;
    private AutoRestart autoRestart;
    private BlockLog blockLog;
    private Pregen pregen;
    private Perms perms;
    private ParkourWeekly parkourWeekly;
    private LobbyDecor lobbyDecor;
    private Ambience ambience;
    private DevMode devMode;
    private BuildMode buildMode;
    private MapEdits mapEdits;
    private StaffTools staffTools;
    private ServerHealth health;
    private EconomyLog economy;
    private WeeklyStats weekly;
    private StaffActivity staffActivity;
    private StaffTeam staffTeam;
    private Watch watch;

    public static RedlineCore get() {
        return instance;
    }

    @Override
    public void onLoad() {
        PlayerReset.runIfAsked(this);
    }

    @Override
    public void onEnable() {
        shutdownMessage();
        instance = this;
        new File(getServer().getWorldContainer(), "restart.flag").delete();
        Items.init(this);
        // a planned fresh start of Bublina Survival moves its old files away before anything loads them
        BubbleReset bubbleReset = new BubbleReset(this);
        bubbleReset.files();
        getConfig().addDefault("welcome-coins", 100);
        // the settings of Murder Mystery and where its character stood, gone from the server
        getConfig().set("ttt", null);
        getConfig().set("lobby.npc-spots.ttt", null);
        getConfig().addDefault("spy.min-players", 3);
        getConfig().addDefault("spy.max-players", 12);
        getConfig().addDefault("spy.round-seconds", 300);
        getConfig().addDefault("spy.npcs", 0);

        Lang.load(this);
        data = new DataStore(new File(getDataFolder(), "players.yml"), getLogger());
        data.load();
        // the hand-built hub moves every lobby position before anything reads them
        if (Hub.on()) Hub.applyLayout();
        lobby = new Lobby(this);
        cosmetics = new CosmeticManager(this);
        crates = new Crates(this);
        int servers = getConfig().getInt("minigames.servers", 5);
        survival = new Survival(this);
        pack = new ResourcePack(this);
        names = new NameTags(this);
        chat = new Chat(this);
        punishments = new Punishments(this);
        admin = new AdminMenu(this);
        npcs = new Npcs(this);
        jobs = new Jobs(this);
        claims = new Claims(this);
        claims.load();
        bedwars = new Games<>(this, "BedWars", servers, id -> new BedWars(this, id));
        buildBattle = new Games<>(this, "Build Battle", servers, id -> new eu.theredline.core.bb.BuildBattle(this, id));
        pillars = new Games<>(this, "Pillars", servers, id -> new eu.theredline.core.pl.Pillars(this, id));
        speedBuilds = new eu.theredline.core.spb.SbBuilds(this);
        speedBuilders = new Games<>(this, "Speed Builders", servers, id -> new eu.theredline.core.spb.SpeedBuilders(this, id));
        duels = new Duels(this);
        disasters = new Games<>(this, "Katastrofy", 1, id -> new eu.theredline.core.dis.Disasters(this, id));
        partyGames = new Games<>(this, "Party Games", servers, id -> new PartyGames(this, id));
        // every copy builds its three towns the first time it opens, so at most two
        spy = new Games<>(this, "Find the Spy", Math.min(2, servers), id -> new eu.theredline.core.spy.SpyGame(this, id));
        quests = new Quests(this);
        dailyShop = new DailyShop(this);
        parties = new Parties(this);
        tips = new Tips(this);
        worldVotes = new WorldVotes(this);
        lobbyTutorial = new LobbyTutorial(this);
        parkour = new Parkour(this);
        gameLobby = new GameLobby(this);
        jumpRun = new JumpRun(this);
        tower = new TowerGame(this);
        victory = new Victory(this);
        afterGame = new AfterGame(this);
        shop = new Shop(this);
        antiCheat = new AntiCheat(this);
        reports = new Reports(this);
        reports.load();
        bugs = new Bugs(this);
        bugs.load();
        vip = new Vip(this);
        votes = new CraftlistVotes(this);
        loadEventBoost();
        boosts = new Boosts(this);
        boosts.start();
        discord = new DiscordBot(this);
        staffRewards = new StaffRewards(this);
        oldPvp = new OldPvp(this);
        disguise = new Disguise(this);
        duty = new Duty(this);
        accounts = new Accounts(this);
        // AuthMe's texts for the team in the RLGMNG look
        AuthMeStyle.apply(this);
        accounts.hookLogin();
        afk = new Afk(this);
        leaderboards = new Leaderboards(this);
        help = new Help();
        logoBoard = new LogoBoard(this);
        extras = new SurvivalExtras(this);
        market = new Market(this);
        market.load();
        skyblock = new Skyblock(this);
        pads = new LaunchPads(this);
        sspawn = new SurvivalSpawn(this);
        packRoom = new PackRoom(this);
        bspawn = new BubbleSpawn(this);
        bubble = new Bubble(this);
        tycoon = new Tycoon(this);
        devMode = new DevMode(this);
        buildMode = new BuildMode(this);
        mapEdits = new MapEdits(this);
        staffTools = new StaffTools(this);
        health = new ServerHealth(this);
        economy = new EconomyLog(this);
        weekly = new WeeklyStats(this);
        staffActivity = new StaffActivity(this);
        staffTeam = new StaffTeam(this);
        watch = new Watch(this);
        tournaments = new Tournaments(this);
        chatRiddle = new ChatRiddle(this);
        backups = new Backups(this);
        autoRestart = new AutoRestart(this);
        blockLog = new BlockLog(this);
        pregen = new Pregen(this);
        perms = new Perms(this);
        parkourWeekly = new ParkourWeekly(this);
        lobbyDecor = new LobbyDecor(this);
        ambience = new Ambience(this);
        punishments.load();

        removeSkyWarsLeftovers();
        PluginManager pm = getServer().getPluginManager();
        Protection protection = new Protection(this);
        for (org.bukkit.event.Listener l : new org.bukkit.event.Listener[]{afk, weekly, watch, accounts, new CommandGate(this), victory, afterGame, new Cages.NoFall(), jumpRun, tower, discord, lobby, new Menu.Listen(), new Fishing(this), crates,
                survival, protection, pack, names, chat, punishments, npcs, new Motd(this), new VanillaCommands(this), cosmetics, jobs, claims, duels, parkour, gameLobby, shop, antiCheat, reports, disguise, duty, help, extras, skyblock, pads, sspawn, bspawn, packRoom, bubble, tycoon, devMode, buildMode, mapEdits, staffTools, parties, tips, new TeamChat(this), worldVotes, lobbyTutorial, new ChatFilter(this), new GameEnderChests(this), new Seats(this), new PrivateMessages(this), new StaffChat(this), new DoubleJump(this), blockLog, perms, lobbyDecor, vip, oldPvp, staffRewards, leaderboards}) {
            pm.registerEvents(l, this);
        }

        pack.start();
        backups.start();
        autoRestart.start();
        afk.start();
        health.start();
        pm.registerEvents(new LagWatch(this), this);
        weekly.start();
        staffActivity.start();
        watch.start();
        perms.start();
        blockLog.start();
        chat.loadHistory();
        Bukkit.getScheduler().runTaskTimer(this, () -> { chat.saveHistory(); antiCheat.saveRecent(); }, 20L * 300, 20L * 300);
        // the "server links" button of the pause menu
        Bukkit.getServerLinks().addLink(Text.mm("<#5865F2><bold>Discord"), java.net.URI.create("https://discord.rlgmng.eu"));
        Bukkit.getServerLinks().addLink(Text.mm("<gold><bold>VIP a VIP+"), java.net.URI.create(Vip.SHOP_URL));
        Bukkit.getServerLinks().addLink(Text.mm("<green><bold>Hlasování"), java.net.URI.create(CraftlistVotes.VOTE_URL));
        Bukkit.getServerLinks().addLink(Text.mm("<red><bold>Web"), java.net.URI.create("https://rlgmng.eu"));
        Bukkit.getServerLinks().addLink(Text.mm("<#E1306C><bold>Instagram"), java.net.URI.create("https://instagram.rlgmng.eu"));
        Bukkit.getServerLinks().addLink(Text.mm("<#25F4EE><bold>TikTok"), java.net.URI.create("https://www.tiktok.com/@redlinegamingeu"));
        antiCheat.start();
        chatRiddle.start();
        getServer().getPluginManager().registerEvents(chatRiddle, this);
        admin.start();
        getConfig().options().copyDefaults(true);
        saveConfig();
        protection.start();
        lobby.start();
        hubGifts = new HubGifts(this);
        hubGifts.start();
        getServer().getPluginManager().registerEvents(hubGifts, this);
        getServer().getPluginManager().registerEvents(votes, this);
        votes.start();
        music = new Music(this);
        getServer().getPluginManager().registerEvents(music, this);
        music.start();
        CrateHolo crateHolo = new CrateHolo(this);
        getServer().getPluginManager().registerEvents(crateHolo, this);
        crateHolo.start();
        getServer().getPluginManager().registerEvents(new PremiumHint(this), this);
        cosmetics.start();
        survival.start();
        extras.start();
        sspawn.start();
        packRoom.start();
        bspawn.start();
        bubble.start();
        bubbleReset.data();
        tycoon.start();
        skyblock.start();
        names.start();
        npcs.start();
        SeasonCleanup.run(this);
        new HubStatues(this).start();
        parkourWeekly.start();
        lobbyDecor.start();
        oldPvp.start();
        ambience.start();
        leaderboards.start();
        logoBoard.start();
        jobs.start();
        bedwars.start();
        buildBattle.start();
        pillars.start();
        speedBuilders.start();
        mapEdits.start();
        duels.start();
        disasters.start();
        partyGames.start();
        spy.start();
        quests.start();
        tips.start();
        worldVotes.start();
        parkour.start();
        gameLobby.start();
        jumpRun.start();
        tower.start();
        victory.start();
        Cages.start(this);
        Spectate.start(this);
        discord.start();
        shop.start();
        Bukkit.getScheduler().runTaskTimer(this, Sidebar::animate, 2L, 2L);
        Bukkit.getScheduler().runTaskTimer(this, data::saveIfDirty, 20L * 60, 20L * 60);
        Bukkit.getScheduler().runTaskTimer(this, () -> {
            for (Player p : Bukkit.getOnlinePlayers()) data(p).playMinutes++;
        }, 20L * 60, 20L * 60);
        Bukkit.getScheduler().runTaskLater(this, () -> crates.ensureScene(0), 300L);
        for (Player p : Bukkit.getOnlinePlayers()) {
            lobby.sendToLobby(p, true);
            names.refreshViewer(p);
        }
    }

    /** SkyWars is gone from the server: its worlds and settings go the first time the plugin starts without it. */
    private void removeSkyWarsLeftovers() {
        File[] levels = getServer().getWorldContainer().listFiles(File::isDirectory);
        if (levels != null) for (File level : levels) {
            File[] worlds = new File(level, "dimensions/minecraft").listFiles((d, n) -> n.startsWith("sw_"));
            if (worlds == null) continue;
            for (File w : worlds) {
                try (java.util.stream.Stream<java.nio.file.Path> all = java.nio.file.Files.walk(w.toPath())) {
                    all.sorted(java.util.Comparator.reverseOrder()).forEach(p -> p.toFile().delete());
                    getLogger().info("Removed the SkyWars world " + w.getName());
                } catch (java.io.IOException ex) {
                    getLogger().warning("Could not remove " + w + ": " + ex);
                }
            }
        }
        if (getConfig().contains("skywars")) {
            getConfig().set("skywars", null);
            saveConfig();
        }
    }

    @Override
    public void onDisable() {
        // what needs the players still here: once they are kicked nobody tells a disabled plugin that they left, so after a
        // "stop" from the console the tower paid nothing and who was in the dev mode lost what they had put aside
        safely("devMode", devMode, () -> devMode.endAll());
        safely("mapEdits", mapEdits, () -> mapEdits.endAll());
        safely("buildMode", buildMode, () -> buildMode.endAll());
        safely("duty", duty, () -> duty.endAll());
        safely("survival", survival, () -> survival.saveAll());
        safely("skyblock", skyblock, () -> skyblock.saveAll());
        safely("tower", tower, () -> tower.shutdown());
        // then their message, before everything that can take long
        try {
            kickForRestart();
        } catch (Throwable t) {
            getLogger().warning("Restart kick failed: " + t);
        }
        safely("votes", votes, () -> votes.stop());
        safely("weekly", weekly, () -> weekly.save());
        safely("staffActivity", staffActivity, () -> staffActivity.save());
        safely("health", health, () -> health.cleanStop());
        safely("cosmetics", cosmetics, () -> cosmetics.removeAllMorphs());
        safely("bubble", bubble, () -> bubble.stop());
        safely("tycoon", tycoon, () -> tycoon.save());
        safely("jobs", jobs, () -> jobs.save());
        safely("claims", claims, () -> claims.save());
        safely("discord", discord, () -> discord.shutdown());
        safely("jumpRun", jumpRun, () -> jumpRun.shutdown());
        safely("bedwars", bedwars, () -> bedwars.shutdown());
        safely("buildBattle", buildBattle, () -> buildBattle.shutdown());
        safely("pillars", pillars, () -> pillars.shutdown());
        safely("speedBuilders", speedBuilders, () -> speedBuilders.shutdown());
        safely("duels", duels, () -> duels.shutdown());
        safely("spy", spy, () -> spy.shutdown());
        safely("pack", pack, () -> pack.stop());
        safely("data", data, () -> data.save());
        safely("reports", reports, () -> reports.save());
        safely("chat", chat, () -> chat.saveHistory());
        safely("antiCheat", antiCheat, () -> antiCheat.saveRecent());
        safely("blockLog", blockLog, () -> blockLog.stop());
    }

    /** One step of the shutdown: whatever goes wrong in it, the steps after it (the saves above all) still run. */
    private void safely(String what, Object part, Runnable step) {
        if (part == null) return;
        try {
            step.run();
        } catch (Throwable t) {
            getLogger().log(java.util.logging.Level.WARNING, "Shutdown of " + what + " failed, going on with the rest", t);
        }
    }

    /** Instead of the bare "Server closed": what is going on and roughly when to come back, in each player's language. */
    public void kickForRestart() {
        long ms = lobby != null ? lobby.expectedStartMs() : 90_000L;
        long min = Math.max(1, Math.round((ms + 30_000L) / 60_000.0));
        for (Player p : new java.util.ArrayList<>(getServer().getOnlinePlayers())) {
            try {
                String text;
                try {
                    text = Lang.t(p, "server.restart.kick", min);
                } catch (RuntimeException langGone) {
                    text = "<yellow><bold>Server se restartuje / The server is restarting</bold>\n\n<white>~" + min + " min";
                }
                p.kick(Text.mm(Text.BRAND + "\n\n" + text));
            } catch (RuntimeException ex) {
                getLogger().warning("Could not kick " + p.getName() + " for the restart: " + ex);
            }
        }
    }

    /**
     * The server's own text when it closes the connections (a stop from the console, a crash): bukkit.yml says
     * "Server closed" out of the box. Takes effect from the next start.
     */
    private void shutdownMessage() {
        File f = new File(getServer().getWorldContainer(), "bukkit.yml");
        if (!f.isFile()) return;
        org.bukkit.configuration.file.YamlConfiguration y = org.bukkit.configuration.file.YamlConfiguration.loadConfiguration(f);
        if (!"Server closed".equals(y.getString("settings.shutdown-message"))) return;
        y.set("settings.shutdown-message", "Server se restartuje, za chvilku jsme zpátky! / The server is restarting, back in a moment!");
        try {
            y.save(f);
        } catch (java.io.IOException ex) {
            getLogger().warning("Could not set the shutdown message in bukkit.yml: " + ex);
        }
    }

    public DataStore dataStore() { return data; }
    public Lobby lobby() { return lobby; }
    public GameLobby gameLobby() { return gameLobby; }
    public JumpRun jumpRun() { return jumpRun; }
    public TowerGame tower() { return tower; }
    public Victory victory() { return victory; }
    public AfterGame afterGame() { return afterGame; }
    public Shop shop() { return shop; }
    public Reports reports() { return reports; }
    public Bugs bugs() { return bugs; }
    public Vip vip() { return vip; }
    private Music music;
    public Music music() { return music; }
    public CraftlistVotes votes() { return votes; }
    public Boosts boosts() { return boosts; }
    private final CoinLedger ledger = new CoinLedger(this);
    /** What each player earned in the game they are in (the table at the victory show). */
    public CoinLedger ledger() { return ledger; }
    public HubGifts hubGifts() { return hubGifts; }
    public DiscordBot discord() { return discord; }

    /** plugins/RedlineCore/cache: copies of the maps and the resource pack, rebuilt on every start (safe to delete). */
    public java.io.File cache(String name) {
        java.io.File dir = new java.io.File(getDataFolder(), "cache");
        dir.mkdirs();
        return new java.io.File(dir, name);
    }
    public StaffRewards staffRewards() { return staffRewards; }
    public Disguise disguise() { return disguise; }
    public Duty duty() { return duty; }
    public Accounts accounts() { return accounts; }
    public Afk afk() { return afk; }
    public Leaderboards leaderboards() { return leaderboards; }
    public SurvivalExtras extras() { return extras; }
    public Market market() { return market; }
    public Skyblock skyblock() { return skyblock; }
    public LaunchPads pads() { return pads; }
    public SurvivalSpawn sspawn() { return sspawn; }
    public PackRoom packRoom() { return packRoom; }
    public BubbleSpawn bubbleSpawn() { return bspawn; }
    public Bubble bubble() { return bubble; }
    public Tycoon tycoon() { return tycoon; }
    public LobbyTutorial lobbyTutorial() { return lobbyTutorial; }
    public DevMode devMode() { return devMode; }
    public BuildMode buildMode() { return buildMode; }
    public MapEdits mapEdits() { return mapEdits; }
    public StaffTools staffTools() { return staffTools; }
    public ServerHealth health() { return health; }
    public EconomyLog economy() { return economy; }
    public WeeklyStats weekly() { return weekly; }
    public StaffActivity staffActivity() { return staffActivity; }
    public StaffTeam staffTeam() { return staffTeam; }
    public Watch watch() { return watch; }
    public Tournaments tournaments() { return tournaments; }
    private Tournaments tournaments;
    private ChatRiddle chatRiddle;
    public Backups backups() { return backups; }
    public AutoRestart autoRestart() { return autoRestart; }
    public Perms perms() { return perms; }
    public ParkourWeekly parkourWeekly() { return parkourWeekly; }
    public BlockLog blockLog() { return blockLog; }
    public Help help() { return help; }
    public AntiCheat antiCheat() { return antiCheat; }
    public AdminMenu admin() { return admin; }
    public CosmeticManager cosmetics() { return cosmetics; }
    public LogoBoard logoBoard() { return logoBoard; }
    public Crates crates() { return crates; }
    public Survival survival() { return survival; }
    public ResourcePack pack() { return pack; }
    public NameTags names() { return names; }
    public Chat chat() { return chat; }
    public Punishments punishments() { return punishments; }
    public Npcs npcs() { return npcs; }
    public Jobs jobs() { return jobs; }
    public Claims claims() { return claims; }
    public Games<BedWars> bedwars() { return bedwars; }
    public Games<eu.theredline.core.bb.BuildBattle> buildBattle() { return buildBattle; }
    public Games<eu.theredline.core.pl.Pillars> pillars() { return pillars; }
    public Games<eu.theredline.core.spb.SpeedBuilders> speedBuilders() { return speedBuilders; }
    public eu.theredline.core.spb.SbBuilds speedBuilds() { return speedBuilds; }

    /** "/bw join 2": players per team from a number or a name. */
    private static int parseMode(String s, int fallback) {
        return switch (s.toLowerCase()) {
            case "solo", "solos", "1" -> 1;
            case "duo", "duos", "doubles", "2" -> 2;
            case "squad", "squads", "4" -> 4;
            default -> fallback;
        };
    }

    /** The minigame server this player is waiting for, or null. */
    public Arena queuedArena(Player p) {
        for (Games<?> g : java.util.List.of(bedwars, buildBattle, pillars, speedBuilders, partyGames, spy)) {
            Arena a = g.of(p);
            if (a != null && a.inQueue(p)) return a;
        }
        return null;
    }
    public Duels duels() { return duels; }
    public Games<eu.theredline.core.dis.Disasters> disasters() { return disasters; }
    public Games<PartyGames> partyGames() { return partyGames; }
    public Games<eu.theredline.core.spy.SpyGame> spy() { return spy; }
    public Quests quests() { return quests; }
    public DailyShop dailyShop() { return dailyShop; }
    public Parties parties() { return parties; }
    public Parkour parkour() { return parkour; }

    /** The arena of any minigame this player waits for, plays in or was knocked out of (Katastrofy too), or null. */
    public Arena arenaOf(Player p) {
        for (Games<?> g : java.util.List.of(bedwars, buildBattle, pillars, speedBuilders, partyGames, spy, disasters)) {
            Arena a = g.of(p);
            if (a != null) return a;
        }
        return null;
    }

    /** At something nobody may be pulled out of although it is no game: staff work, building, the lobby tour, the AFK cell, not logged in. */
    public boolean occupied(Player p) {
        return !accounts.authenticated(p) || duty.isOnDuty(p) || devMode.isActive(p) || buildMode.isActive(p) || mapEdits.isActive(p)
                || watch.isWatching(p) || lobbyTutorial.playing(p) || afk.isJail(p.getWorld())
                || speedBuilders.all().stream().anyMatch(a -> a.editing(p));
    }

    /** /lobby: out of wherever the player is, the proper way (saved, left the game...). */
    public void toLobby(Player p) {
        if (watch.end(p)) return;
        if (crates.inSession(p)) Lang.msg(p, "crate.wait");
        else if (survival.isSurvival(p.getWorld())) survival.leave(p);
        else if (skyblock.isSkyblock(p.getWorld())) skyblock.leave(p);
        else if (bedwars.isPlaying(p)) bedwars.leaveGame(p);
        else if (buildBattle.isPlaying(p)) buildBattle.leaveGame(p);
        else if (pillars.isPlaying(p)) pillars.leaveGame(p);
        else if (speedBuilders.isPlaying(p)) speedBuilders.leaveGame(p);
        else if (duels.fighting(p)) duels.forfeit(p);
        else if (disasters.isPlaying(p)) disasters.leaveGame(p);
        else if (partyGames.isPlaying(p)) partyGames.leaveGame(p);
        else if (spy.isPlaying(p)) spy.leaveGame(p);
        else if (parkour.inRun(p)) parkour.leave(p);
        else if (tower.isTower(p.getWorld())) tower.toHub(p);
        else {
            if (gameLobby.inside(p.getLocation())) leaveQueues(p);
            lobby.sendToLobby(p, true);
        }
    }

    /** In a game, a crate opening or a parkour run (can't join anything else). */
    public boolean busy(Player p) {
        return disasters.isPlaying(p) || bedwars.isPlaying(p) || buildBattle.isPlaying(p) || pillars.isPlaying(p) || speedBuilders.isPlaying(p) || duels.fighting(p) || partyGames.isPlaying(p) || spy.isPlaying(p) || parkour.inRun(p) || tower.inRun(p) || crates.inSession(p);
    }

    public boolean inAnyQueue(Player p) {
        return bedwars.inQueue(p) || buildBattle.inQueue(p) || pillars.inQueue(p) || speedBuilders.inQueue(p) || duels.inQueue(p) || partyGames.inQueue(p) || spy.inQueue(p);
    }

    /** Leave every lobby queue (joining one game leaves the others). */
    public void leaveQueues(Player p) {
        bedwars.leaveQueue(p);
        buildBattle.leaveQueue(p);
        pillars.leaveQueue(p);
        speedBuilders.leaveQueue(p);
        duels.leaveQueue(p);
        partyGames.leaveQueue(p);
        spy.leaveQueue(p);
    }

    public PlayerData data(Player p) {
        PlayerData d = data.get(p.getUniqueId());
        d.name = disguise.realName(p);
        return d;
    }

    /** Set by gameCoins for the addCoins it calls: the reason without the boost tags and the amount before the boosts. */
    private String ledgerReason;
    private long ledgerBase = -1;

    /** {@code reason} is already in the player's language. */
    public void addCoins(Player p, long amount, String reason) {
        PlayerData d = data(p);
        d.coins += amount;
        economy.gain(p.getName(), amount, reason);
        // every coin gained goes on the table of the game the player is in (quests and levels too)
        if (amount > 0) ledger.record(p, ledgerReason != null ? ledgerReason : reason, ledgerBase >= 0 ? ledgerBase : amount, amount);
        ledgerReason = null;
        ledgerBase = -1;
        data.markDirty();
        p.sendActionBar(Text.mm(Lang.t(p, "coins.gain", amount, reason)));
        Sfx.play(p, Sfx.COIN, 0.5f, 1.5f);
        lobby.refreshSidebar(p);
    }

    private final java.util.Map<String, long[]> daily = new java.util.HashMap<>();

    /**
     * Daily allowance for farmable rewards: adds {@code amount} to today's total of {@code what} and
     * returns how much of it is still allowed (0 once the player hit {@code max} today).
     */
    public long dailyAllowance(Player p, String what, long max, long amount) {
        long today = java.time.LocalDate.now().toEpochDay();
        long[] e = daily.computeIfAbsent(p.getUniqueId() + ":" + what, k -> new long[]{today, 0});
        if (e[0] != today) { e[0] = today; e[1] = 0; }
        long allowed = Math.max(0, Math.min(amount, max - e[1]));
        e[1] += allowed;
        return allowed;
    }

    private double manualBoost = 1;
    private long manualBoostUntil;

    /** The admin's event is kept here, so that it goes on after a restart (every night, and with every new version). */
    private File eventBoostFile() {
        return new File(getDataFolder(), "event-boost.yml");
    }

    private void loadEventBoost() {
        if (!eventBoostFile().exists()) return;
        var y = org.bukkit.configuration.file.YamlConfiguration.loadConfiguration(eventBoostFile());
        manualBoost = y.getDouble("times", 1);
        manualBoostUntil = manualBoost > 1 ? y.getLong("until") : 0;
    }

    private void saveEventBoost() {
        if (manualBoostUntil == 0) {
            eventBoostFile().delete();
            return;
        }
        var y = new org.bukkit.configuration.file.YamlConfiguration();
        y.set("times", manualBoost);
        y.set("until", manualBoostUntil);
        try {
            y.save(eventBoostFile());
        } catch (java.io.IOException ex) {
            getLogger().warning("Could not save event-boost.yml: " + ex.getMessage());
        }
    }

    /** Every second (Boosts): the admin's event has run out. */
    void eventBoostTick() {
        if (manualBoostUntil == 0 || System.currentTimeMillis() < manualBoostUntil) return;
        endEventBoost();
    }

    private void endEventBoost() {
        manualBoostUntil = 0;
        saveEventBoost();
        // at the weekend the x2 goes on without it
        double now = boost();
        for (Player o : Bukkit.getOnlinePlayers()) Lang.msg(o, now > 1 ? "event.boost" : "event.boost.off", times(now));
    }

    /** Server-wide multiplier for coins and XP: an admin's event boost (/admin), else x2 on Saturdays and Sundays. */
    public double boost() {
        if (System.currentTimeMillis() < manualBoostUntil) return manualBoost;
        java.time.DayOfWeek d = java.time.LocalDate.now().getDayOfWeek();
        boolean weekend = d == java.time.DayOfWeek.SATURDAY || d == java.time.DayOfWeek.SUNDAY;
        return weekend && getConfig().getBoolean("events.weekend-double-coins", true) ? 2 : 1;
    }

    private static String times(double b) {
        return b == Math.floor(b) ? String.valueOf((long) b) : String.valueOf(b);
    }

    /** Admin event: x{@code mult} coins and XP for everyone for {@code minutes} (0 = off), announced to all. */
    public void eventBoost(double mult, long minutes) {
        if (minutes <= 0 || mult <= 1) {
            endEventBoost();
            return;
        }
        manualBoost = mult;
        manualBoostUntil = System.currentTimeMillis() + minutes * 60_000L;
        saveEventBoost();
        for (Player o : Bukkit.getOnlinePlayers()) {
            Lang.msg(o, "event.boost.on", times(mult), minutes >= 60 ? (minutes / 60) + " h" : minutes + " min");
            Sfx.play(o, Sfx.ACHIEVEMENT, 0.7f, 1.2f);
        }
    }

    /** Minutes left of the admin's event boost (0 = none). */
    public long eventBoostLeft() {
        long left = manualBoostUntil - System.currentTimeMillis();
        return left <= 0 ? 0 : (left + 59_999) / 60_000;
    }

    /** The most any mix of boosts can give, so nobody earns several times what others do. */
    public static final double MAX_MULTIPLIER = 4;

    /**
     * What a player's coins from minigames are multiplied by: the event, VIP and the coin boost. The boosts add up
     * instead of multiplying each other (VIP+ x2 with a personal x2 boost = x3), and the total stops at MAX_MULTIPLIER.
     */
    public double coinMultiplier(Player p) {
        return Math.min(MAX_MULTIPLIER, 1 + (boost() - 1) + (Vip.multiplier(p) - 1) + (boosts.personal(p, Boosts.Kind.COINS) - 1));
    }

    /** The same for the level XP from minigames, with the XP boost. */
    public double xpMultiplier(Player p) {
        return Math.min(MAX_MULTIPLIER, 1 + (boost() - 1) + (Vip.multiplier(p) - 1) + (boosts.personal(p, Boosts.Kind.XP) - 1));
    }

    /** The coin multiplier (what most places mean by "the boost"). */
    public double multiplier(Player p) {
        return coinMultiplier(p);
    }

    /**
     * Coins earned by playing, and the same amount of level XP - both multiplied by the event boost, VIP and
     * the player's own boost. Shop sales and refunds use addCoins (no XP, no boosts).
     */
    public void gameCoins(Player p, long amount, String reason) {
        double ev = boost(), vip = Vip.multiplier(p), own = boosts.personal(p, Boosts.Kind.COINS), all = coinMultiplier(p);
        long total = Math.round(amount * all);
        // the XP: the same base, with the XP boost instead of the coin boost
        Levels.add(this, p, Math.round(amount * xpMultiplier(p)));
        String tag = (ev == 1 ? "" : " <gold>(⚡x" + times(ev) + ")") + (vip == 1 ? "" : " <green>(VIP x" + times(vip) + ")")
                + (own == 1 ? "" : " <aqua>(boost x" + times(own) + ")")
                + (all < ev + vip + own - 2 ? " <gray>(max x" + times(all) + ")" : "");
        ledgerReason = reason;
        ledgerBase = amount;
        addCoins(p, total, reason + tag);
        if (total > 0) crates.maybeDrop(p);
    }

    /** "x2 coins" notice for players who join during a boost. */
    public void announceBoost(Player p) {
        double b = boost();
        if (b > 1) Lang.msg(p, "event.boost", times(b));
    }

    /**
     * A minigame reward: {@code full} for the first {@code fullPerDay} times today, {@code reduced} after
     * that, so playing always pays something but farming with an alt doesn't pay much.
     */
    public void reward(Player p, String what, int fullPerDay, long full, long reduced, String reason) {
        long amount = dailyAllowance(p, what, Vip.fullPerDay(p, fullPerDay), 1) == 1 ? full : reduced;
        if (amount > 0) gameCoins(p, amount, reason);
    }

    /** New accounts must play an hour before they can hand coins to others (no farming with alts). */
    public boolean canTransfer(Player p) {
        int played = data(p).playMinutes;
        if (played >= 60 || Rank.level(p) >= Rank.STAFF) return true;
        Lang.msg(p, "eco.newaccount", 60 - played);
        return false;
    }

    public boolean takeCoins(Player p, long amount) {
        PlayerData d = data(p);
        if (d.coins < amount) return false;
        d.coins -= amount;
        economy.spent(amount);
        data.markDirty();
        lobby.refreshSidebar(p);
        return true;
    }

    /** A player who has joined before, by name (online or not). */
    private OfflinePlayer known(String name) {
        Player online = Bukkit.getPlayerExact(name);
        if (online != null) return online;
        UUID u = data.find(name);
        return u == null ? null : Bukkit.getOfflinePlayer(u);
    }

    /** A game's command typed in the lobby does what its NPC does: the menu to play or watch. False anywhere else. */
    private boolean gameMenu(Player p, String key) {
        if (!lobby.isLobby(p.getWorld()) || busy(p)) return false;
        Spectate.choose(p, key);
        return true;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command cmd, String label, String[] args) {
        String name = cmd.getName().toLowerCase();
        boolean admin = !(sender instanceof Player p) || Rank.level(p) >= Rank.ADMINISTRATOR;
        switch (name) {
            case "coins" -> {
                if (args.length >= 3 && admin) {
                    OfflinePlayer target = known(args[1]);
                    if (target == null) {
                        Lang.msg(sender, "cmd.player.unknown", args[1]);
                        return true;
                    }
                    long amount;
                    try {
                        amount = Long.parseLong(args[2]);
                    } catch (NumberFormatException e) {
                        Lang.msg(sender, "cmd.nan", args[2]);
                        return true;
                    }
                    PlayerData d = data.get(target.getUniqueId());
                    switch (args[0].toLowerCase()) {
                        case "give" -> d.coins += amount;
                        case "take" -> d.coins = Math.max(0, d.coins - amount);
                        case "set" -> d.coins = Math.max(0, amount);
                        default -> {
                            Lang.msg(sender, "cmd.coins.usage");
                            return true;
                        }
                    }
                    data.markDirty();
                    if (target.getPlayer() != null) lobby.refreshSidebar(target.getPlayer());
                    Lang.msg(sender, "cmd.coins.set", args[1], Text.fmt(d.coins));
                    return true;
                }
                if (args.length == 1) {
                    OfflinePlayer target = known(args[0]);
                    if (target == null) Lang.msg(sender, "cmd.player.unknown", args[0]);
                    else Lang.msg(sender, "cmd.coins.other", args[0], Text.fmt(data.get(target.getUniqueId()).coins));
                    return true;
                }
                if (sender instanceof Player p) Lang.msg(p, "cmd.coins.self", Text.fmt(data(p).coins));
                return true;
            }
            case "lobby" -> {
                if (!(sender instanceof Player p)) return true;
                toLobby(p);
                return true;
            }
            case "sledovat" -> {
                if (sender instanceof Player p) watch.command(p, args);
                return true;
            }
            case "afk" -> {
                if (sender instanceof Player p) afk.command(p);
                return true;
            }
            case "survival" -> {
                if (sender instanceof Player p) survival.enter(p);
                return true;
            }
            case "bublina" -> {
                if (sender instanceof Player p) bubble.command(p, args);
                return true;
            }
            case "wardrobe" -> {
                if (sender instanceof Player p) Menus.wardrobe(p);
                return true;
            }
            case "redline" -> {
                if (!admin) return noPerm(sender);
                if (args.length >= 1 && args[0].equalsIgnoreCase("survnpc") && sender instanceof Player pp) {
                    sspawn.npcCommand(pp, args);
                    return true;
                }
                if (args.length >= 2 && args[0].equalsIgnoreCase("npc") && sender instanceof Player pp) {
                    // /redline npc <id>: the hub NPC now stands where you stand, facing your way
                    String id = args[1].toLowerCase();
                    if (!LobbyBuilder.SPOTS.containsKey(id)) {
                        Lang.msg(sender, "npc.move.list", String.join(", ", new java.util.TreeSet<>(LobbyBuilder.SPOTS.keySet())));
                        return true;
                    }
                    org.bukkit.Location l = pp.getLocation();
                    float yaw = Math.round(l.getYaw() / 45f) * 45f;
                    getConfig().set(Hub.npcSpots() + "." + id, String.format(java.util.Locale.ROOT, "%.1f,%.1f,%.1f,%.0f",
                            l.getBlockX() + 0.5, (double) l.getBlockY(), l.getBlockZ() + 0.5, yaw));
                    saveConfig();
                    npcs.spawnAll();
                    Lang.msg(sender, "npc.move.done", id);
                    return true;
                }
                if (args.length >= 1 && args[0].equalsIgnoreCase("backup")) {
                    if (sender instanceof Player pp && Rank.level(pp) < Rank.ADMINISTRATOR) return noPerm(sender);
                    if (args.length > 1 && args[1].equalsIgnoreCase("list")) {
                        Lang.msg(sender, "backup.list");
                        for (String b : backups.list()) Text.msg(sender, "<gray>- <white>" + b);
                    } else backups.run(sender);
                    return true;
                }
                if (args.length >= 1 && args[0].equalsIgnoreCase("giveboost")) {
                    // /redline giveboost <player> <coins|xp> <minutes> [count]: the shop (Tebex) hands over boosts to switch on later
                    if (sender instanceof Player pp && Rank.level(pp) < Rank.ADMINISTRATOR) return noPerm(sender);
                    Player t = args.length >= 4 ? Bukkit.getPlayerExact(args[1]) : null;
                    Boosts.Kind kind = args.length >= 4 ? switch (args[2].toLowerCase(java.util.Locale.ROOT)) {
                        case "coins", "coin" -> Boosts.Kind.COINS;
                        case "xp" -> Boosts.Kind.XP;
                        default -> null;
                    } : null;
                    int minutes = args.length >= 4 && args[3].matches("[0-9]{1,5}") ? Integer.parseInt(args[3]) : -1;
                    int count = args.length >= 5 && args[4].matches("[0-9]{1,2}") ? Integer.parseInt(args[4]) : 1;
                    if (kind == null || java.util.Arrays.stream(Boosts.LENGTHS).noneMatch(l -> l == minutes) || count < 1 || count > 20) {
                        Text.msg(sender, "<gray>Použití: <white>/redline giveboost <hráč> <coins|xp> <15|30|60|600|1440> [počet]");
                        return true;
                    }
                    if (t == null) {
                        Lang.msg(sender, "cmd.player.offline", args[1]);
                        return true;
                    }
                    for (int i = 0; i < count; i++) boosts.give(t, kind, minutes, 1, "boost.src.shop");
                    getLogger().info("giveboost: " + count + "x " + kind + " " + minutes + " min for " + t.getName() + " (" + sender.getName() + ")");
                    Text.msg(sender, "<green>✔ <white>" + t.getName() + "</white> <gray>dostal <white>" + count + "× " + kind + " " + Boosts.length(minutes));
                    return true;
                }
                if (args.length >= 1 && args[0].equalsIgnoreCase("boost")) {
                    if (sender instanceof Player pp && Rank.level(pp) < Rank.ADMINISTRATOR) return noPerm(sender);
                    if (args.length >= 2 && args[1].equalsIgnoreCase("off")) {
                        manualBoostUntil = 0;
                        Lang.msg(sender, "boostcmd.off");
                    } else if (args.length >= 3) {
                        try {
                            manualBoost = Math.max(1, Math.min(5, Double.parseDouble(args[1])));
                            manualBoostUntil = System.currentTimeMillis() + (long) (Double.parseDouble(args[2]) * 3_600_000L);
                            for (Player o : Bukkit.getOnlinePlayers()) announceBoost(o);
                            Lang.msg(sender, "boostcmd.on", times(manualBoost), args[2]);
                        } catch (NumberFormatException ex) {
                            Lang.msg(sender, "boostcmd.usage");
                        }
                    } else Lang.msg(sender, "boostcmd.now", times(boost()));
                    return true;
                }
                if (args.length >= 1 && args[0].equalsIgnoreCase("pregen")) {
                    if (sender instanceof Player pp && Rank.level(pp) < Rank.ADMINISTRATOR) return noPerm(sender);
                    pregen.command(sender, args);
                    return true;
                }
                if (args.length >= 3 && args[0].equalsIgnoreCase("schem")) {
                    // /redline schem <file in plugins/RedlineCore> <world> [groundY]: pastes a schematic into a (new, empty) world
                    if (sender instanceof Player pp && Rank.level(pp) < Rank.ADMINISTRATOR) return noPerm(sender);
                    File f = new File(getDataFolder(), args[1]);
                    int ground = args.length > 3 && args[3].matches("-?\\d{1,4}") ? Integer.parseInt(args[3]) : 100;
                    org.bukkit.World w = Bukkit.getWorld(args[2]);
                    if (w == null) w = new org.bukkit.WorldCreator(args[2]).generator(new VoidGenerator()).generateStructures(false).createWorld();
                    org.bukkit.World world = w;
                    try {
                        long t = System.currentTimeMillis();
                        Schematic sc = Schematic.load(f);
                        int x0 = -sc.width / 2, z0 = -sc.length / 2, y0 = ground + sc.offset[1];
                        Text.msg(sender, "<gray>Loaded " + sc.width + "x" + sc.height + "x" + sc.length + " (" + sc.solid() + " blocks, palette " + sc.paletteSize() + ")" + " in " + (System.currentTimeMillis() - t) + " ms, pasting at " + x0 + " " + y0 + " " + z0 + "...");
                        sc.paste(this, world, x0, y0, z0, false, () -> Text.msg(sender, "<green>Pasted " + args[1] + " into " + world.getName() + " in " + (System.currentTimeMillis() - t) / 1000 + " s"));
                    } catch (Exception ex) {
                        Text.msg(sender, "<red>" + ex);
                    }
                    return true;
                }
                if (args.length >= 7 && args[0].equalsIgnoreCase("iso")) {
                    org.bukkit.World w = Bukkit.getWorld(args[1]);
                    if (w == null) { Lang.msg(sender, "cmd.noworld", args[1]); return true; }
                    int view = args.length > 7 ? Integer.parseInt(args[7]) : 0;
                    File out = new File(getDataFolder(), "iso-" + w.getName() + "-" + args[2] + "_" + args[3] + "-v" + view + ".png");
                    try {
                        IsoRender.render(w, Integer.parseInt(args[2]), Integer.parseInt(args[3]), Integer.parseInt(args[4]), Integer.parseInt(args[5]), Integer.parseInt(args[6]), view, out);
                        Text.msg(sender, "Saved " + out.getPath());
                    } catch (java.io.IOException ex) {
                        Text.msg(sender, "<red>" + ex.getMessage());
                    }
                    return true;
                }
                if (args.length > 0 && args[0].equalsIgnoreCase("tycoon-preview")) {
                    Text.msg(sender, "Tycoon preview built at " + tycoon.preview());
                    return true;
                }
                if (args.length > 1 && args[0].equalsIgnoreCase("migrate")) {
                    accounts.migrateCommand(sender, args[1]);
                    return true;
                }
                if (args.length > 0 && args[0].equalsIgnoreCase("map")) {
                    org.bukkit.World w = args.length > 1 && Bukkit.getWorld(args[1]) != null ? Bukkit.getWorld(args[1]) : lobby.world();
                    File out = new File(getDataFolder(), w.getName() + "-map.png");
                    try {
                        int half = args.length > 2 ? Integer.parseInt(args[2]) : 72;
                        int cx = args.length > 4 ? Integer.parseInt(args[3]) : 0, cz = args.length > 4 ? Integer.parseInt(args[4]) : 0;
                        LobbyBuilder.renderMap(w, out, half, half > 100 ? 2 : 4, cx, cz);
                        Text.msg(sender, "Saved " + out.getPath());
                    } catch (java.io.IOException e) {
                        Text.msg(sender, "<red>" + e.getMessage());
                    }
                }
                return true;
            }
            case "jobs" -> {
                if (sender instanceof Player p) {
                    if (survival.isBubble(p.getWorld())) Lang.msg(p, "bub.nojobs");
                    else if (survival.isSurvival(p.getWorld())) jobs.menu(p);
                    else Lang.msg(p, "claim.onlysurvival");
                }
                return true;
            }
            case "bw" -> {
                String sub = args.length > 0 ? args[0].toLowerCase() : "join";
                boolean mod = !(sender instanceof Player pp) || Rank.level(pp) >= Rank.MODERATOR;
                switch (sub) {
                    case "join" -> { if (sender instanceof Player p && (args.length > 1 || !gameMenu(p, "bw"))) bedwars.join(p, args.length > 1 ? parseMode(args[1], 2) : -1); }
                    case "npc", "obchodnik" -> { if (sender instanceof Player p) eu.theredline.core.bw.BwNpcs.menu(p); }
                    case "leave" -> {
                        if (sender instanceof Player p) {
                            if (bedwars.isPlaying(p)) bedwars.leaveGame(p);
                            else bedwars.leaveQueue(p);
                        }
                    }
                    default -> Lang.msg(sender, "bw.usage");
                }
                return true;
            }
            case "novahra" -> {
                if (sender instanceof Player p && args.length > 0) afterGame.requeue(p, args[0].toLowerCase());
                return true;
            }
            case "speedbuilders" -> {
                String sub = args.length > 0 ? args[0].toLowerCase() : "join";
                switch (sub) {
                    case "join" -> { if (sender instanceof Player p && !gameMenu(p, "spb")) speedBuilders.join(p); }
                    case "leave" -> {
                        if (sender instanceof Player p) {
                            if (speedBuilders.isPlaying(p)) speedBuilders.leaveGame(p);
                            else speedBuilders.leaveQueue(p);
                        }
                    }
                    default -> Lang.msg(sender, "spb.usage");
                }
                return true;
            }
            case "pillars" -> {
                String sub = args.length > 0 ? args[0].toLowerCase() : "join";
                boolean mod = !(sender instanceof Player pp) || Rank.level(pp) >= Rank.MODERATOR;
                switch (sub) {
                    case "join" -> { if (sender instanceof Player p && !gameMenu(p, "pl")) pillars.join(p); }
                    case "leave" -> {
                        if (sender instanceof Player p) {
                            if (pillars.isPlaying(p)) pillars.leaveGame(p);
                            else pillars.leaveQueue(p);
                        }
                    }
                    case "menu", "postup", "progress", "kit" -> {
                        if (!(sender instanceof Player p)) break;
                        if (pillars.isPlaying(p)) Lang.msg(p, "pl.menu.later");
                        else eu.theredline.core.pl.PlMenus.open(this, p);
                    }
                    default -> Lang.msg(sender, "pl.usage");
                }
                return true;
            }
            case "bb" -> {
                String sub = args.length > 0 ? args[0].toLowerCase() : "join";
                boolean mod = !(sender instanceof Player pp) || Rank.level(pp) >= Rank.MODERATOR;
                switch (sub) {
                    case "join" -> { if (sender instanceof Player p && !gameMenu(p, "bb")) buildBattle.join(p); }
                    case "leave" -> {
                        if (sender instanceof Player p) {
                            if (buildBattle.isPlaying(p)) buildBattle.leaveGame(p);
                            else buildBattle.leaveQueue(p);
                        }
                    }
                    case "head", "hlava" -> {
                        if (sender instanceof Player p) {
                            var g = buildBattle.of(p);
                            if (g == null) Lang.msg(p, "bb.head.where");
                            else g.headCommand(p, args.length > 1 ? args[1] : null);
                        }
                    }
                    default -> Lang.msg(sender, "bb.usage");
                }
                return true;
            }
            case "duel" -> {
                if (sender instanceof Player p) duels.command(p, args);
                return true;
            }
            case "vez" -> {
                if (sender instanceof Player p) tower.command(p, args);
                return true;
            }
            case "parkour" -> {
                if (sender instanceof Player p) parkour.menu(p);
                return true;
            }
            case "partygames" -> {
                if (args.length > 1 && args[0].equalsIgnoreCase("next")) {
                    if (sender instanceof Player p && !Rank.of(p).top()) return noPerm(sender);
                    partyGames.first().forceNext(sender, Arrays.asList(args).subList(1, args.length));
                    return true;
                }
                if (sender instanceof Player p && !gameMenu(p, "pg")) {
                    if (partyGames.inQueue(p)) partyGames.leaveQueue(p);
                    else partyGames.join(p);
                }
                return true;
            }
            case "party" -> {
                if (sender instanceof Player p) parties.command(p, args);
                return true;
            }
            case "tutorial" -> {
                if (sender instanceof Player p) lobbyTutorial.start(p);
                return true;
            }
            case "hlasovat" -> {
                if (sender instanceof Player p) worldVotes.command(p, args);
                return true;
            }
            case "pc" -> {
                if (sender instanceof Player p) parties.chat(p, String.join(" ", args));
                return true;
            }
            case "ukoly" -> {
                if (sender instanceof Player p) quests.menu(p);
                return true;
            }
            case "nabidka" -> {
                if (sender instanceof Player p) dailyShop.menu(p);
                return true;
            }
            case "unban" -> {
                if (sender instanceof Player pp && Rank.level(pp) < Rank.MODERATOR) return noPerm(sender);
                if (args.length != 1) {
                    Lang.msg(sender, "pun.unban.usage");
                    return true;
                }
                String by = sender instanceof Player pp ? pp.getName() : "Konzole";
                Lang.msg(sender, punishments.unbanByName(by, args[0]) ? "pun.unban.done" : "pun.unban.none", args[0]);
                return true;
            }
            case "katastrofa" -> {
                if (args.length > 1 && args[0].equalsIgnoreCase("next")) {
                    if (sender instanceof Player p && !Rank.of(p).top()) return noPerm(sender);
                    disasters.first().forceNext(sender, Arrays.copyOfRange(args, 1, args.length));
                    return true;
                }
                if (sender instanceof Player p) {
                    if (disasters.isPlaying(p)) disasters.leaveGame(p);
                    else disasters.join(p);
                }
                return true;
            }
            case "spy" -> {
                if (sender instanceof Player p && !gameMenu(p, "spy")) {
                    if (spy.isPlaying(p)) spy.leaveGame(p);
                    else if (spy.inQueue(p)) spy.leaveQueue(p);
                    else spy.join(p);
                }
                return true;
            }
            case "skin" -> {
                if (sender instanceof Player p) disguise.skinCommand(p, args);
                return true;
            }
            case "name" -> {
                if (sender instanceof Player p) disguise.nameCommand(p, args);
                return true;
            }
            case "duty" -> {
                if (sender instanceof Player p) duty.command(p, args);
                return true;
            }
            case "start" -> {
                if (!(sender instanceof Player p) || !Rank.of(p).top()) return noPerm(sender);
                Arena a = queuedArena(p);
                if (a != null) a.forceStart(p);
                else Lang.msg(p, "start.noqueue");
                return true;
            }
            case "vanish" -> {
                if (sender instanceof Player p) duty.toggleVanish(p);
                return true;
            }
            case "report" -> {
                if (sender instanceof Player p) reports.command(p, args);
                return true;
            }
            case "bug" -> {
                if (sender instanceof Player p) bugs.command(p, args);
                return true;
            }
            case "turnaj" -> {
                if (sender instanceof Player p) staffTools.join(p);
                return true;
            }
            case "bugs" -> {
                if (sender instanceof Player p) bugs.staff(p, args);
                return true;
            }
            case "reports" -> {
                if (sender instanceof Player p) reports.list(p);
                return true;
            }
            case "daily" -> {
                if (sender instanceof Player p) lobby.dailyMenu(p);
                return true;
            }
            case "level" -> {
                if (sender instanceof Player p) Levels.menu(this, p);
                return true;
            }
            case "darky" -> {
                if (sender instanceof Player p) hubGifts.command(p, args);
                return true;
            }
            case "boost" -> {
                if (sender instanceof Player p) boosts.menu(p);
                return true;
            }
            case "odmena" -> {
                if (sender instanceof Player p) staffRewards.command(p, args);
                return true;
            }
            case "vip" -> {
                if (sender instanceof Player p) vip.command(p, args);
                return true;
            }
            case "store" -> {
                if (sender instanceof Player p) vip.store(p);
                else sender.sendMessage(Vip.SHOP_URL);
                return true;
            }
            case "fly" -> {
                if (sender instanceof Player p) vip.fly(p);
                return true;
            }
            case "pravidla" -> {
                if (sender instanceof Player p) help.rules(p);
                return true;
            }
            case "barva" -> {
                if (sender instanceof Player p) vip.colorMenu(p);
                return true;
            }
            case "vote" -> {
                votes.command(sender, args);
                return true;
            }
            case "link" -> {
                if (sender instanceof Player p) discord.linkCode(p);
                return true;
            }
            case "discord" -> {
                String sub = args.length > 0 ? args[0].toLowerCase() : "";
                if (sender instanceof Player p && (sub.equals("link") || sub.equals("propojit"))) discord.linkCode(p);
                else if (sender instanceof Player p && (sub.equals("unlink") || sub.equals("odpojit"))) discord.unlink(p);
                else {
                    Lang.msg(sender, "discord.msg");
                    Lang.msg(sender, "discord.link.hint");
                }
                return true;
            }
            case "tpa", "tpahere" -> {
                if (sender instanceof Player p) extras.tpa(p, args, name.equals("tpahere"));
                return true;
            }
            case "tpaccept", "tpdeny" -> {
                if (sender instanceof Player p) extras.tpaccept(p, name.equals("tpaccept"));
                return true;
            }
            case "sethome" -> {
                if (sender instanceof Player p) extras.setHome(p, args);
                return true;
            }
            case "home" -> {
                if (sender instanceof Player p) extras.home(p, args);
                return true;
            }
            case "delhome" -> {
                if (sender instanceof Player p) extras.delHome(p, args);
                return true;
            }
            case "homes" -> {
                if (sender instanceof Player p) extras.homesMenu(p);
                return true;
            }
            case "warp" -> {
                if (sender instanceof Player p) extras.warp(p, args);
                return true;
            }
            case "setwarp", "delwarp" -> {
                if (sender instanceof Player p) extras.setWarp(p, args, name.equals("delwarp"));
                return true;
            }
            case "spawn" -> {
                if (sender instanceof Player p) extras.spawn(p);
                return true;
            }
            case "rtp" -> {
                if (sender instanceof Player p) extras.rtp(p, false);
                return true;
            }
            case "market" -> {
                if (sender instanceof Player p) market.command(p, args);
                return true;
            }
            case "is" -> {
                if (sender instanceof Player p) skyblock.command(p, args);
                return true;
            }
            case "bl" -> {
                if (sender instanceof Player p) blockLog.command(p, args);
                return true;
            }
            case "tools" -> {
                if (sender instanceof Player p) {
                    boolean given = mapEdits.giveTools(p) || buildMode.giveTools(p) || speedBuilders.first().giveEditorTools(p);
                    Lang.msg(p, given ? "tools.given" : "tools.none");
                }
                return true;
            }
            case "buildmode" -> {
                if (sender instanceof Player p) buildMode.command(p);
                return true;
            }
            case "devmode" -> {
                if (sender instanceof Player p) devMode.command(p);
                return true;
            }
            case "tycoon" -> {
                if (sender instanceof Player p && args.length > 0 && args[0].equalsIgnoreCase("top")) tycoon.top(p);
                else if (sender instanceof Player p) tycoon.enter(p);
                return true;
            }
            case "shop" -> {
                if (sender instanceof Player p) shop.open(p);
                return true;
            }
            case "sell" -> {
                if (sender instanceof Player p) {
                    if (args.length > 0 && args[0].equalsIgnoreCase("all")) shop.sellAll(p);
                    else if (args.length > 0 && args[0].equalsIgnoreCase("hand")) shop.sellHand(p);
                    else Lang.msg(p, "shop.sell.usage");
                }
                return true;
            }
            case "pay" -> {
                if (!(sender instanceof Player p)) return true;
                if (args.length < 2) {
                    Lang.msg(p, "pay.usage");
                    return true;
                }
                OfflinePlayer target = known(args[0]);
                if (target == null) {
                    Lang.msg(p, "cmd.player.unknown", args[0]);
                    return true;
                }
                if (target.getUniqueId().equals(p.getUniqueId())) {
                    Lang.msg(p, "pay.self");
                    return true;
                }
                long amount;
                try {
                    amount = Long.parseLong(args[1]);
                } catch (NumberFormatException e) {
                    Lang.msg(p, "cmd.nan", args[1]);
                    return true;
                }
                if (amount <= 0 || amount > 1_000_000_000L) {
                    Lang.msg(p, "cmd.nan", args[1]);
                    return true;
                }
                if (!canTransfer(p)) return true;
                if (!takeCoins(p, amount)) {
                    Lang.msg(p, "shop.nomoney", Text.fmt(amount), Text.fmt(data(p).coins));
                    return true;
                }
                PlayerData td = data.get(target.getUniqueId());
                td.coins += amount;
                data.markDirty();
                String tname = target.getName() != null ? target.getName() : args[0];
                economy.pay(p.getName(), tname, amount);
                Lang.msg(p, "pay.sent", Text.fmt(amount), tname);
                Player tp = target.getPlayer();
                if (tp != null) {
                    Lang.msg(tp, "pay.received", Text.fmt(amount), p.getName());
                    Sfx.play(tp, Sfx.COIN, 0.6f, 1.4f);
                    lobby.refreshSidebar(tp);
                }
                return true;
            }
            case "baltop" -> {
                var top = data.all().values().stream().filter(d -> d.name != null && !d.name.isEmpty())
                        .sorted((a, b) -> Long.compare(b.coins, a.coins)).limit(10).toList();
                Lang.msg(sender, "baltop.header");
                for (int i = 0; i < top.size(); i++) Lang.msg(sender, "baltop.line", i + 1, top.get(i).name, Text.fmt(top.get(i).coins));
                return true;
            }
            case "res" -> {
                if (sender instanceof Player p) claims.command(p, args);
                return true;
            }
            case "region" -> {
                if (sender instanceof Player p) Menus.region(p, false);
                return true;
            }
            case "lang" -> {
                if (sender instanceof Player p) Menus.language(p, false);
                return true;
            }
            case "admin" -> {
                if (sender instanceof Player p) this.admin.open(p);
                return true;
            }
            case "rank" -> {
                if (!admin) return noPerm(sender);
                String all = Arrays.stream(Rank.values()).map(r -> r.name().toLowerCase()).collect(Collectors.joining(", "));
                if (args.length < 2) {
                    Lang.msg(sender, "cmd.rank.usage", all);
                    return true;
                }
                OfflinePlayer target = known(args[0]);
                boolean timed = args.length >= 3 && (Rank.of(args[1]) == Rank.VIP || Rank.of(args[1]) == Rank.VIP_PLUS);
                if (target == null && !timed) {
                    Lang.msg(sender, "cmd.player.unknown", args[0]);
                    return true;
                }
                Rank r = Rank.of(args[1]);
                if (r == Rank.DEFAULT && !args[1].equalsIgnoreCase("default")) {
                    Lang.msg(sender, "cmd.rank.unknown", args[1]);
                    return true;
                }
                // /rank <player> vip|vip+ <days>: timed VIP, also for players who are offline or haven't joined yet
                if (args.length >= 3 && (r == Rank.VIP || r == Rank.VIP_PLUS)) {
                    String n = args[2].toLowerCase().replaceAll("d$", "");
                    int days = n.matches("\\d{1,4}") ? Integer.parseInt(n) : 0;
                    if (days < 1 || days > 3650) {
                        Lang.msg(sender, "cmd.rank.vip.days", args[2]);
                        return true;
                    }
                    this.vip.grant(sender, args[0], r, days);
                    return true;
                }
                // only the console or a founder can hand out founder/admin
                if (sender instanceof Player p && Rank.level(p) < 100) {
                    PlayerData old = dataStore().peek(target.getUniqueId());
                    if (r.level >= Rank.level(p) || old != null && Rank.of(old.rank).level >= Rank.level(p)) return noPerm(sender);
                }
                this.admin.setRank(sender.getName(), target, r);
                return true;
            }
            default -> {
                return false;
            }
        }
    }

    private boolean noPerm(CommandSender s) {
        Lang.msg(s, "cmd.noperm");
        return true;
    }
}
