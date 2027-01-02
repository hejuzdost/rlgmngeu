package eu.theredline.core;

import java.util.LinkedHashSet;
import java.util.Set;

public final class PlayerData {
    public String name = "";
    public long coins;
    public boolean welcomed;
    /** Watched the whole lobby tutorial (and got its reward). */
    public boolean lobbyTutorial;
    /** Said "don't ask again" to the tour window after joining. */
    public boolean tourNo;
    /** "en" or "cs"; null until the player has picked a language. */
    public String lang;
    /** Region flag shown before the name ("cz", "sk", "de", ...); null = guessed from the language. */
    public String region;
    public String rank;
    /** /name disguise (null = none) and /skin choice (a player name, null = own skin). */
    public String nick, skin;
    /** While nicked: whose skin is worn and which rank is shown (DEFAULT, VIP or VIP_PLUS); the own skin stays in {@code skin}. */
    public String nickSkin, nickRank;
    public int warnings;
    /** Chat moderation: strikes for insults / hate in chat, and when the last one was (they wear off). */
    public int chatStrikes;
    public long chatStrikeAt;
    /** Plain swearing in chat (not aimed at anyone): two warnings, the third a mute. */
    public int swears;
    public long swearAt;
    /** The messages it stopped, see {@link ChatProof}. */
    public final java.util.List<String> chatProof = new java.util.ArrayList<>();
    public final Set<String> owned = new LinkedHashSet<>();
    /** Bublina: what she wears, what was bought for her ("skin:pink", "hat:top_hat", "trail:hearts"), what she remembers. */
    public String bubbleSkin, bubbleHat, bubbleTrail;
    public int bubbleLevel = 1, bubbleMinutes, bubbleStage, bubbleMood = 60, bubbleTripLen;
    public long bubbleXp, bubbleSeen, bubbleTripEnd;
    public String bubbleName, bubblePersonality;
    public boolean bubbleQuiet;
    public final Set<String> bubbleOwned = new LinkedHashSet<>();
    public final java.util.List<String> bubbleNotes = new java.util.ArrayList<>();
    public String hat;
    /** VIP: the colour of the name (a NamedTextColor name) and the block worn on the head in the lobby (/hat). */
    public String nameColor, hatBlock;
    public String trail;
    public String gadget;
    public String boots;
    /** Cape or wings. */
    public String cape;
    /** Regular crates won in games, to open for free (VIP's monthly ones are counted in vip.yml). */
    public int freeCrates;
    public String morph;
    public String cage, badge, winSound, winAnim, music;
    /** BedWars: the mob chosen for the team's shop keepers (bw.BwNpcs), null = the villager. */
    public String bwNpc;
    /** BedWars: the drive of the player's engine (bw.BwRedline.Drive), null = Turbo. */
    public String bwDrive;
    /** VIP won from a crate lasts until this time (epoch ms); 0 = none. */
    public long vipUntil;
    /** Which rank the timed VIP gives: "VIP" or "VIP_PLUS". */
    public String vipRank;
    /** Linked Discord account (user id) and whether the one-time link reward was paid. */
    public String discordId;
    public boolean discordRewarded;
    /** Confirmed being 18+ (asked once; kept from the casino the server had). */
    public boolean adult;
    public int fishCaught;
    public int cratesOpened;
    // survival
    public int survMobKills;
    public int survPlayerKills;
    public int survDeaths;
    public int survMinutes;
    public int claimBonus;
    /** job id -> {level, xp} */
    public final java.util.Map<String, int[]> jobs = new java.util.LinkedHashMap<>();
    // bedwars
    public int bwGames;
    public int bwWins;
    public int bwKills;
    public int bwFinalKills;
    public int bwBeds;
    /** Katastrofy: rounds played and survived, survived in a row and the best run. */
    public int disGames, disSurvived, disStreak, disBestStreak;
    /** Katastrofy: XP in total, coins picked up from the ground, the day the missions belong to (epoch day). */
    public long disXp, disMissionDay = -1;
    public int disCoins;
    /** Skill -> rank, disaster -> how many times survived, today's mission -> how far (-1 = done and paid). */
    public final java.util.Map<String, Integer> disSkills = new java.util.LinkedHashMap<>(), disKinds = new java.util.LinkedHashMap<>(), disMissions = new java.util.LinkedHashMap<>();
    /** Gear bought for good, and what of it the player takes along. */
    public final Set<String> disGear = new LinkedHashSet<>(), disLoadout = new LinkedHashSet<>();
    /** Speed Builders: the chosen island style and the ones bought for good. */
    public String sbStyle = "CLASSIC";
    public final Set<String> sbStylesOwned = new LinkedHashSet<>();
    /** Speed Builders: the music switched off. */
    public boolean sbMusicOff;
    /** Build Battle has its own: chosen and bought separately from Speed Builders. */
    public String bbStyle = "CLASSIC";
    public final Set<String> bbStylesOwned = new LinkedHashSet<>();
    /** Collected coin boosts (minutes -> how many) and when the running one ends (0 = none). */
    public final java.util.Map<Integer, Integer> boosts = new java.util.TreeMap<>();
    public long boostUntil;
    /** Time left (ms) of a coin boost frozen during a server event. */
    public long boostFrozen;
    /** The same for XP boosts (Boosts.Kind.XP). */
    public final java.util.Map<Integer, Integer> xpBoosts = new java.util.TreeMap<>();
    public long xpBoostUntil, xpBoostFrozen;
    // daily login bonus: epoch day of the last bonus and the streak of days in a row
    public long loginDay = -1;
    public int loginStreak;
    // network level: current level and the XP collected towards the next one
    public int level = 1;
    public long levelXp;
    /** Skyblock challenges this player has completed. */
    public final Set<String> skyChallenges = new LinkedHashSet<>();
    public int plGames, plWins, plKills;
    public int sbGames, sbWins, sbPerfect;
    /** Best score in the game lobby's endless jump'n'run. */
    public int jrBest;
    /** Hub presents this player has found (their numbers). */
    public final java.util.Set<Integer> giftsFound = new java.util.TreeSet<>();
    // build battle
    public int bbGames, bbWins, bbPoints;
    // lobby games
    public int duelWins;
    public int duelLosses;
    // duels against the AI (no ELO): wins and losses
    public int duelBotWins, duelBotLosses;
    // duels: ranked ELO per mode (default 1000) and ranked wins
    public final java.util.Map<String, Integer> duelElo = new java.util.LinkedHashMap<>();
    /** One ELO for all ranked Duels and how many ranked games were played (the first 10 place you). */
    public int rankedElo = DuelRank.START, rankedGames;
    public int duelRankedWins;
    /** The biggest fish ever caught (species id and length in cm). */
    public int bestFishCm;
    /** Epoch day of the last free wheel spin (from the casino the server had; kept so old data loads). */
    public long casinoSpinDay = -1;
    /** Minutes played on the whole server (new accounts can't send coins yet: stops alt farming). */
    public int playMinutes;
    public String bestFish;
    /** parkour: epoch day of the last paid finish, and best time in ms (0 = none) */
    public long pkEasyDay = -1, pkHardDay = -1, pkEasyBest, pkHardBest;
    /** Short hashes of the IPs used (newest last; finds alts, the IP itself is never kept). */
    /** When the player was last online (epoch ms, 0 = unknown). */
    public long lastSeen;
    /** Level prestige: how often the player went from level 100 back to 1. */
    public int prestige;
    /** Daily quests ("id:start value:done") with the day they are for, the weekly one with its week, rerolls used today. */
    public final java.util.List<String> quests = new java.util.ArrayList<>();
    public String weeklyQuest;
    public long questDay = -1, questWeek = -1;
    public int questRerolls;
    // party games
    public int pgGames, pgWins, pgPoints;
    /** Find the Spy: rounds, wins, spies cuffed (as police), tasks done (as a spy). */
    public int spyGames, spyWins, spyCatches, spyTasks;
    /** Team notes: "time|by|text". */
    public final java.util.List<String> notes = new java.util.ArrayList<>();
    /** How many punishments for each preset reason, for the templates. */
    public final java.util.Map<String, Integer> punishCounts = new java.util.HashMap<>();
}
