package eu.theredline.core;

import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.io.IOException;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.logging.Logger;

/** All player data lives in plugins/RedlineCore/players.yml. */
public final class DataStore {
    private final File file;
    private final Logger log;
    private final Map<UUID, PlayerData> players = new java.util.concurrent.ConcurrentHashMap<>();
    private volatile boolean dirty;

    public DataStore(File file, Logger log) {
        this.file = file;
        this.log = log;
    }

    /**
     * players.yml could not be read (broken by hand, half written...). Then nothing is ever saved over it: the
     * server would otherwise write the empty data it has over everyone's coins, ranks and stats.
     */
    private boolean loadFailed;

    public void load() {
        YamlConfiguration y = new YamlConfiguration();
        if (file.exists() && file.length() > 0) {
            try {
                y.load(file);
            } catch (IOException | org.bukkit.configuration.InvalidConfigurationException e) {
                loadFailed = true;
                File copy = new File(file.getParentFile(), "players.yml.broken-" + System.currentTimeMillis());
                try {
                    java.nio.file.Files.copy(file.toPath(), copy.toPath());
                } catch (IOException ignored) {
                }
                log.severe("players.yml can't be read, so player data will NOT be saved until it is fixed (a copy is in "
                        + copy.getName() + "): " + e.getMessage());
                return;
            }
        }
        for (String key : y.getKeys(false)) {
            ConfigurationSection s = y.getConfigurationSection(key);
            if (s == null) continue;
            PlayerData d = new PlayerData();
            d.name = s.getString("name", "");
            d.coins = s.getLong("coins");
            d.welcomed = s.getBoolean("welcomed");
            d.lobbyTutorial = s.getBoolean("lobby-tutorial");
            d.tourNo = s.getBoolean("lobby-tour-no");
            d.lang = s.getString("lang");
            d.region = s.getString("region");
            d.rank = s.getString("rank");
            d.nick = s.getString("nick");
            d.nickSkin = s.getString("nick-skin");
            d.nickRank = s.getString("nick-rank");
            // a nick from before nicks kept their own skin: the skin it wore was saved as the player's own
            if (d.nick != null && d.nickSkin == null && d.skin != null) { d.nickSkin = d.skin; d.skin = null; }
            d.skin = s.getString("skin");
            d.warnings = s.getInt("warnings");
            d.chatStrikes = s.getInt("chat-strikes");
            d.chatStrikeAt = s.getLong("chat-strike-at");
            d.swears = s.getInt("swears");
            d.swearAt = s.getLong("swear-at");
            d.chatProof.addAll(s.getStringList("chat-proof"));
            d.owned.addAll(s.getStringList("owned"));
            d.owned.removeIf(id -> id.startsWith("badge_")); // the wardrobe badges are gone
            // the Minecraft discs in the wardrobe became CC0 tracks and some gadgets were replaced: an owner gets one of the same rarity
            for (String old : new java.util.ArrayList<>(d.owned)) {
                String now = Cosmetics.today(old);
                if (!now.equals(old)) {
                    d.owned.remove(old);
                    d.owned.add(now);
                }
            }
            d.hat = s.getString("hat");
            d.nameColor = s.getString("name-color");
            d.hatBlock = s.getString("hat-block");
            d.trail = s.getString("trail");
            d.gadget = Cosmetics.today(s.getString("gadget"));
            d.boots = s.getString("boots");
            d.cape = s.getString("cape");
            d.freeCrates = s.getInt("free-crates");
            d.morph = s.getString("morph");
            d.cage = s.getString("cage");
            d.badge = null;
            d.winSound = s.getString("win-sound");
            d.music = Cosmetics.today(s.getString("music"));
            d.bwNpc = s.getString("bw-npc");
            d.bwDrive = s.getString("bw-drive");
            d.winAnim = s.getString("win-anim");
            d.vipUntil = s.getLong("vip-until");
            d.vipRank = s.getString("vip-rank");
            d.discordId = s.getString("discord.id");
            d.discordRewarded = s.getBoolean("discord.rewarded");
            d.adult = s.getBoolean("adult");
            d.fishCaught = s.getInt("fish-caught");
            d.cratesOpened = s.getInt("crates-opened");
            d.survMobKills = s.getInt("survival.mob-kills");
            d.survPlayerKills = s.getInt("survival.player-kills");
            d.survDeaths = s.getInt("survival.deaths");
            d.survMinutes = s.getInt("survival.minutes");
            d.claimBonus = s.getInt("survival.claim-bonus");
            for (String j : s.getStringList("survival.jobs")) {
                String[] parts = j.split(":");
                if (parts.length == 3) d.jobs.put(parts[0], new int[]{Integer.parseInt(parts[1]), Integer.parseInt(parts[2])});
            }
            d.bwGames = s.getInt("bedwars.games");
            d.bwWins = s.getInt("bedwars.wins");
            d.bwKills = s.getInt("bedwars.kills");
            d.bwFinalKills = s.getInt("bedwars.final-kills");
            d.bwBeds = s.getInt("bedwars.beds");
            for (String b : s.getStringList("boosts")) {
                String[] parts = b.split(":");
                if (parts.length == 2) d.boosts.put(Integer.parseInt(parts[0]), Integer.parseInt(parts[1]));
            }
            d.boostUntil = s.getLong("boost-until");
            d.boostFrozen = s.getLong("boost-frozen");
            for (String b : s.getStringList("xp-boosts")) {
                String[] parts = b.split(":");
                if (parts.length == 2) d.xpBoosts.put(Integer.parseInt(parts[0]), Integer.parseInt(parts[1]));
            }
            d.xpBoostUntil = s.getLong("xp-boost-until");
            d.xpBoostFrozen = s.getLong("xp-boost-frozen");
            // the boosts used to double coins and XP at once: whoever had some keeps them as both kinds
            if (!s.getBoolean("boosts-split")) {
                d.xpBoosts.putAll(d.boosts);
                d.xpBoostUntil = d.boostUntil;
                d.xpBoostFrozen = d.boostFrozen;
                dirty = true;
            }
            d.loginDay = s.getLong("login.day", -1);
            d.loginStreak = s.getInt("login.streak");
            d.level = Math.max(1, s.getInt("level.lvl", 1));
            d.levelXp = s.getLong("level.xp");
            d.skyChallenges.addAll(s.getStringList("skyblock.challenges"));
            d.jrBest = s.getInt("jumprun.best");
            d.giftsFound.addAll(s.getIntegerList("hub-gifts"));
            d.disGames = s.getInt("disasters.games");
            d.disSurvived = s.getInt("disasters.survived");
            d.disStreak = s.getInt("disasters.streak");
            d.disBestStreak = s.getInt("disasters.best-streak");
            d.disXp = s.getLong("disasters.xp");
            d.disCoins = s.getInt("disasters.coins");
            d.disMissionDay = s.getLong("disasters.mission-day", -1);
            counts(s, "disasters.skills", d.disSkills);
            counts(s, "disasters.kinds", d.disKinds);
            counts(s, "disasters.missions", d.disMissions);
            d.disGear.addAll(s.getStringList("disasters.gear"));
            d.disLoadout.addAll(s.getStringList("disasters.loadout"));
            d.sbGames = s.getInt("speedbuilders.games");
            d.sbStyle = s.getString("speedbuilders.style", "CLASSIC");
            d.sbStylesOwned.addAll(s.getStringList("speedbuilders.styles"));
            d.sbMusicOff = s.getBoolean("speedbuilders.music-off");
            d.bbStyle = s.getString("buildbattle.style", "CLASSIC");
            d.bbStylesOwned.addAll(s.getStringList("buildbattle.styles"));
            d.sbWins = s.getInt("speedbuilders.wins");
            d.sbPerfect = s.getInt("speedbuilders.perfect");
            d.plGames = s.getInt("pillars.games");
            d.plWins = s.getInt("pillars.wins");
            d.plKills = s.getInt("pillars.kills");
            d.bbGames = s.getInt("buildbattle.games");
            d.bbWins = s.getInt("buildbattle.wins");
            d.bbPoints = s.getInt("buildbattle.points");
            d.duelWins = s.getInt("lobby.duel-wins");
            d.duelLosses = s.getInt("lobby.duel-losses");
            d.duelBotWins = s.getInt("lobby.duel-bot-wins");
            d.duelBotLosses = s.getInt("lobby.duel-bot-losses");
            var elo = s.getConfigurationSection("duels.elo");
            if (elo != null) for (String k : elo.getKeys(false)) d.duelElo.put(k, elo.getInt(k));
            d.rankedElo = s.getInt("ranked.elo", DuelRank.START);
            d.rankedGames = s.getInt("ranked.games");
            d.duelRankedWins = s.getInt("duels.ranked-wins");
            d.casinoSpinDay = s.getLong("casino.spin-day", -1);
            // accounts from before playtime was counted are trusted
            d.playMinutes = s.contains("play-minutes") ? s.getInt("play-minutes") : d.welcomed ? 60 : 0;
            d.bestFishCm = s.getInt("lobby.fish-best-cm");
            d.bestFish = s.getString("lobby.fish-best");
            d.pkEasyDay = s.getLong("lobby.parkour.easy-day", -1);
            d.pkHardDay = s.getLong("lobby.parkour.hard-day", -1);
            d.pkEasyBest = s.getLong("lobby.parkour3.easy-best");
            d.pkHardBest = s.getLong("lobby.parkour3.hard-best");
            ConfigurationSection counts = s.getConfigurationSection("staff.punish-counts");
            if (counts != null) for (String k : counts.getKeys(false)) d.punishCounts.put(k, counts.getInt(k));
            d.lastSeen = s.getLong("staff.last-seen");
            d.notes.addAll(s.getStringList("staff.notes"));
            d.bubbleSkin = s.getString("bublina.skin");
            d.bubbleLevel = s.getInt("bublina.level", 1);
            d.bubbleXp = s.getLong("bublina.xp");
            d.bubbleMinutes = s.getInt("bublina.minutes");
            d.bubbleStage = s.getInt("bublina.stage");
            d.bubbleMood = s.getInt("bublina.mood", 60);
            d.bubbleSeen = s.getLong("bublina.seen");
            d.bubbleName = s.getString("bublina.name");
            d.bubbleTripEnd = s.getLong("bublina.trip-end");
            d.bubbleTripLen = s.getInt("bublina.trip-len");
            d.bubbleQuiet = s.getBoolean("bublina.quiet");
            d.bubblePersonality = s.getString("bublina.personality");
            d.bubbleHat = s.getString("bublina.hat");
            d.bubbleTrail = s.getString("bublina.trail");
            d.bubbleOwned.addAll(s.getStringList("bublina.owned"));
            d.bubbleNotes.addAll(s.getStringList("bublina.notes"));
            d.prestige = s.getInt("prestige");
            d.quests.addAll(s.getStringList("quests.daily"));
            d.weeklyQuest = s.getString("quests.weekly");
            // the wins, games and kills of games that are gone no longer count: running quests start that much lower
            int goneWins = s.getInt("ttt.wins") + s.getInt("lobby.party-wins"), goneGames = s.getInt("ttt.games"), goneKills = s.getInt("ttt.kills");
            if (goneWins + goneGames + goneKills > 0) {
                d.quests.replaceAll(q -> Quests.lower(q, goneWins, goneGames, goneKills));
                d.weeklyQuest = Quests.lower(d.weeklyQuest, goneWins, goneGames, goneKills);
            }
            d.questDay = s.getLong("quests.day", -1);
            d.questWeek = s.getLong("quests.week", -1);
            d.questRerolls = s.getInt("quests.rerolls");
            d.pgGames = s.getInt("partygames.games");
            d.pgWins = s.getInt("partygames.wins");
            d.pgPoints = s.getInt("partygames.points");
            d.spyGames = s.getInt("spy.games");
            d.spyWins = s.getInt("spy.wins");
            d.spyCatches = s.getInt("spy.catches");
            d.spyTasks = s.getInt("spy.tasks");
            try {
                players.put(UUID.fromString(key), d);
            } catch (IllegalArgumentException ignored) {
            }
        }
    }

    /** Look up a player who has joined before by name (case-insensitive). */
    public UUID find(String name) {
        if (name == null) return null;
        // a name can have more than one record (the old premium-only UUID and the current one): the one in use wins.
        // Online now, else the UUID this offline-mode server gives the name, else whoever played last.
        org.bukkit.entity.Player on = org.bukkit.Bukkit.getPlayerExact(name);
        if (on != null && players.containsKey(on.getUniqueId())) return on.getUniqueId();
        UUID best = null;
        long seen = -1;
        for (Map.Entry<UUID, PlayerData> e : players.entrySet()) {
            PlayerData d = e.getValue();
            if (d.name == null || !d.name.equalsIgnoreCase(name)) continue;
            if (e.getKey().equals(Accounts.offlineUuid(d.name))) return e.getKey();
            if (d.lastSeen > seen) {
                seen = d.lastSeen;
                best = e.getKey();
            }
        }
        return best;
    }

    /** Everyone who has ever joined (for leaderboards). */
    public Map<UUID, PlayerData> all() {
        return java.util.Collections.unmodifiableMap(players);
    }

    public PlayerData peek(UUID id) {
        return players.get(id);
    }

    public PlayerData get(UUID id) {
        return players.computeIfAbsent(id, k -> {
            dirty = true;
            return new PlayerData();
        });
    }

    /** Re-keys a player's data (UUID change after switching online/offline mode). */
    public boolean move(UUID from, UUID to) {
        PlayerData d = players.remove(from);
        if (d == null) return false;
        players.put(to, d);
        dirty = true;
        return true;
    }

    public void remove(UUID id) {
        if (players.remove(id) != null) dirty = true;
    }

    public void markDirty() {
        dirty = true;
    }

    /** Every minute: put together here, written beside the main thread (turning it into text is what takes the time). */
    public void saveIfDirty() {
        if (!dirty || loadFailed) return;
        dirty = false;
        YamlConfiguration y = snapshot();
        long turn = ++saves;
        java.util.concurrent.CompletableFuture.runAsync(() -> {
            if (!write(y, turn)) dirty = true;
        });
    }

    /** Counts the saves: an older one finishing late never replaces a newer one. */
    private long saves, written;

    private synchronized boolean write(YamlConfiguration y, long turn) {
        if (turn < written) return true;
        try {
            file.getParentFile().mkdirs();
            // into a file beside it first: a crash in the middle must not leave half of everybody's data
            File part = new File(file.getParentFile(), file.getName() + ".part");
            java.nio.file.Files.writeString(part.toPath(), y.saveToString());
            java.nio.file.Files.move(part.toPath(), file.toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            written = turn;
            return true;
        } catch (IOException | RuntimeException e) {
            log.severe("Could not save players.yml: " + e);
            return false;
        }
    }

    /** Now, and it is on the disk when this returns. */
    public void save() {
        if (loadFailed) {
            log.severe("Not saving players.yml: it couldn't be read at startup, saving now would replace everyone's data");
            return;
        }
        if (write(snapshot(), ++saves)) dirty = false;
    }

    private YamlConfiguration snapshot() {
        YamlConfiguration y = new YamlConfiguration();
        players.forEach((id, d) -> {
            ConfigurationSection s = y.createSection(id.toString());
            s.set("name", d.name);
            s.set("coins", d.coins);
            s.set("staff.ips", null);
            s.set("staff.punish-counts", null);
            d.punishCounts.forEach((k, v) -> s.set("staff.punish-counts." + k, v));
            s.set("staff.last-seen", d.lastSeen == 0 ? null : d.lastSeen);
            s.set("staff.notes", d.notes.isEmpty() ? null : java.util.List.copyOf(d.notes));
            s.set("bublina.skin", d.bubbleSkin);
            s.set("bublina.level", d.bubbleLevel);
            s.set("bublina.xp", d.bubbleXp);
            s.set("bublina.minutes", d.bubbleMinutes);
            s.set("bublina.stage", d.bubbleStage);
            s.set("bublina.mood", d.bubbleMood);
            s.set("bublina.seen", d.bubbleSeen);
            s.set("bublina.name", d.bubbleName);
            s.set("bublina.trip-end", d.bubbleTripEnd > 0 ? d.bubbleTripEnd : null);
            s.set("bublina.trip-len", d.bubbleTripEnd > 0 ? d.bubbleTripLen : null);
            s.set("bublina.quiet", d.bubbleQuiet ? true : null);
            s.set("bublina.personality", d.bubblePersonality);
            s.set("bublina.hat", d.bubbleHat);
            s.set("bublina.trail", d.bubbleTrail);
            s.set("bublina.owned", d.bubbleOwned.isEmpty() ? null : java.util.List.copyOf(d.bubbleOwned));
            s.set("bublina.notes", d.bubbleNotes.isEmpty() ? null : java.util.List.copyOf(d.bubbleNotes));
            s.set("welcomed", d.welcomed);
            s.set("lobby-tutorial", d.lobbyTutorial ? true : null);
            s.set("lobby-tour-no", d.tourNo ? true : null);
            s.set("lang", d.lang);
            s.set("region", d.region);
            s.set("rank", d.rank);
            s.set("nick", d.nick);
            s.set("nick-skin", d.nick == null ? null : d.nickSkin);
            s.set("nick-rank", d.nick == null ? null : d.nickRank);
            s.set("skin", d.skin);
            s.set("warnings", d.warnings);
            s.set("chat-strikes", d.chatStrikes == 0 ? null : d.chatStrikes);
            s.set("chat-strike-at", d.chatStrikeAt == 0 ? null : d.chatStrikeAt);
            s.set("swears", d.swears == 0 ? null : d.swears);
            s.set("swear-at", d.swearAt == 0 ? null : d.swearAt);
            s.set("chat-proof", d.chatProof.isEmpty() ? null : java.util.List.copyOf(d.chatProof));
            s.set("owned", d.owned.stream().toList());
            s.set("hat", d.hat);
            s.set("name-color", d.nameColor);
            s.set("hat-block", d.hatBlock);
            s.set("trail", d.trail);
            s.set("gadget", d.gadget);
            s.set("boots", d.boots);
            s.set("cape", d.cape);
            s.set("free-crates", d.freeCrates > 0 ? d.freeCrates : null);
            s.set("morph", d.morph);
            s.set("cage", d.cage);
            s.set("badge", d.badge);
            s.set("win-sound", d.winSound);
            s.set("music", d.music);
            s.set("bw-npc", d.bwNpc);
            s.set("bw-drive", d.bwDrive);
            s.set("win-anim", d.winAnim);
            s.set("vip-until", d.vipUntil == 0 ? null : d.vipUntil);
            s.set("vip-rank", d.vipUntil == 0 ? null : d.vipRank);
            s.set("discord.id", d.discordId);
            s.set("discord.rewarded", d.discordRewarded ? true : null);
            s.set("adult", d.adult ? true : null);
            s.set("fish-caught", d.fishCaught);
            s.set("crates-opened", d.cratesOpened);
            s.set("survival.mob-kills", d.survMobKills);
            s.set("survival.player-kills", d.survPlayerKills);
            s.set("survival.deaths", d.survDeaths);
            s.set("survival.minutes", d.survMinutes);
            s.set("survival.claim-bonus", d.claimBonus);
            s.set("survival.jobs", d.jobs.entrySet().stream().map(j -> j.getKey() + ":" + j.getValue()[0] + ":" + j.getValue()[1]).toList());
            s.set("bedwars.games", d.bwGames);
            s.set("bedwars.wins", d.bwWins);
            s.set("bedwars.kills", d.bwKills);
            s.set("bedwars.final-kills", d.bwFinalKills);
            s.set("bedwars.beds", d.bwBeds);
            s.set("skywars", null);
            s.set("boosts", d.boosts.isEmpty() ? null : d.boosts.entrySet().stream().map(u -> u.getKey() + ":" + u.getValue()).toList());
            s.set("boost-until", d.boostUntil > System.currentTimeMillis() ? d.boostUntil : null);
            s.set("boost-frozen", d.boostFrozen > 0 ? d.boostFrozen : null);
            s.set("xp-boosts", d.xpBoosts.isEmpty() ? null : d.xpBoosts.entrySet().stream().map(u -> u.getKey() + ":" + u.getValue()).toList());
            s.set("xp-boost-until", d.xpBoostUntil > System.currentTimeMillis() ? d.xpBoostUntil : null);
            s.set("xp-boost-frozen", d.xpBoostFrozen > 0 ? d.xpBoostFrozen : null);
            s.set("boosts-split", true);
            s.set("login.day", d.loginDay);
            s.set("login.streak", d.loginStreak);
            s.set("level.lvl", d.level);
            s.set("level.xp", d.levelXp);
            s.set("skyblock.challenges", d.skyChallenges.stream().toList());
            s.set("jumprun.best", d.jrBest);
            s.set("hub-gifts", d.giftsFound.isEmpty() ? null : new java.util.ArrayList<>(d.giftsFound));
            s.set("disasters.games", d.disGames);
            s.set("disasters.survived", d.disSurvived);
            s.set("disasters.streak", d.disStreak);
            s.set("disasters.best-streak", d.disBestStreak);
            s.set("disasters.xp", d.disXp > 0 ? d.disXp : null);
            s.set("disasters.coins", d.disCoins > 0 ? d.disCoins : null);
            s.set("disasters.mission-day", d.disMissionDay >= 0 ? d.disMissionDay : null);
            s.set("disasters.skills", d.disSkills.isEmpty() ? null : new java.util.LinkedHashMap<>(d.disSkills));
            s.set("disasters.kinds", d.disKinds.isEmpty() ? null : new java.util.LinkedHashMap<>(d.disKinds));
            s.set("disasters.missions", d.disMissions.isEmpty() ? null : new java.util.LinkedHashMap<>(d.disMissions));
            s.set("disasters.gear", d.disGear.isEmpty() ? null : new java.util.ArrayList<>(d.disGear));
            s.set("disasters.loadout", d.disLoadout.isEmpty() ? null : new java.util.ArrayList<>(d.disLoadout));
            s.set("speedbuilders.games", d.sbGames);
            s.set("speedbuilders.style", d.sbStyle);
            s.set("speedbuilders.styles", d.sbStylesOwned.stream().toList());
            s.set("speedbuilders.music-off", d.sbMusicOff ? true : null);
            s.set("buildbattle.style", d.bbStyle);
            s.set("buildbattle.styles", d.bbStylesOwned.stream().toList());
            s.set("speedbuilders.wins", d.sbWins);
            s.set("speedbuilders.perfect", d.sbPerfect);
            s.set("pillars.games", d.plGames);
            s.set("pillars.wins", d.plWins);
            s.set("pillars.kills", d.plKills);
            s.set("buildbattle.games", d.bbGames);
            s.set("buildbattle.wins", d.bbWins);
            s.set("buildbattle.points", d.bbPoints);
            s.set("lobby.duel-wins", d.duelWins);
            s.set("lobby.duel-losses", d.duelLosses);
            s.set("lobby.duel-bot-wins", d.duelBotWins);
            s.set("lobby.duel-bot-losses", d.duelBotLosses);
            s.set("duels.elo", null);
            d.duelElo.forEach((k, v) -> s.set("duels.elo." + k, v));
            s.set("ranked.elo", d.rankedElo);
            s.set("ranked.games", d.rankedGames);
            s.set("duels.ranked-wins", d.duelRankedWins);
            s.set("casino.spin-day", d.casinoSpinDay);
            s.set("play-minutes", d.playMinutes);
            s.set("prestige", d.prestige == 0 ? null : d.prestige);
            s.set("quests.daily", d.quests.isEmpty() ? null : java.util.List.copyOf(d.quests));
            s.set("quests.weekly", d.weeklyQuest);
            s.set("quests.day", d.questDay < 0 ? null : d.questDay);
            s.set("quests.week", d.questWeek < 0 ? null : d.questWeek);
            s.set("quests.rerolls", d.questRerolls == 0 ? null : d.questRerolls);
            s.set("partygames.games", d.pgGames == 0 ? null : d.pgGames);
            s.set("partygames.wins", d.pgWins == 0 ? null : d.pgWins);
            s.set("partygames.points", d.pgPoints == 0 ? null : d.pgPoints);
            s.set("spy.games", d.spyGames == 0 ? null : d.spyGames);
            s.set("spy.wins", d.spyWins == 0 ? null : d.spyWins);
            s.set("spy.catches", d.spyCatches == 0 ? null : d.spyCatches);
            s.set("spy.tasks", d.spyTasks == 0 ? null : d.spyTasks);
            s.set("lobby.fish-best-cm", d.bestFishCm);
            s.set("lobby.fish-best", d.bestFish);
            s.set("lobby.parkour.easy-day", d.pkEasyDay);
            s.set("lobby.parkour.hard-day", d.pkHardDay);
            s.set("lobby.parkour3.easy-best", d.pkEasyBest);
            s.set("lobby.parkour3.hard-best", d.pkHardBest);
        });
        return y;
    }

    /** name -> number, as kept under this path. */
    private static void counts(ConfigurationSection s, String path, java.util.Map<String, Integer> into) {
        ConfigurationSection c = s.getConfigurationSection(path);
        if (c != null) for (String k : c.getKeys(false)) into.put(k, c.getInt(k));
    }
}
