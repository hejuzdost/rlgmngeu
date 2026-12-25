package eu.theredline.core;

import org.bukkit.SoundCategory;
import org.bukkit.entity.Player;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Our own sounds from the resource pack (CC0 sounds from Freesound.org, picked by rating; see the pack's credits.txt).
 * They are stereo, so they are always played to one player at their own position, in the UI category
 * (players turn them down with the Interface slider), and sounds.json scales them down to vanilla loudness.
 */
public final class Sfx {
    private Sfx() {}

    public static final String GAME_START = "game.start", VICTORY = "game.victory", CASINO_WIN = "casino.win", JACKPOT = "casino.jackpot",
            CHIPS = "casino.chips", CARD = "casino.card", SHUFFLE = "casino.shuffle", ROULETTE = "casino.roulette",
            CRATE = "crate.reveal", CRATE_BIG = "crate.legendary", CLICK = "ui.click", CONFIRM = "ui.confirm", ERROR = "ui.error",
            CASINO_JINGLE = "casino.jingle", CASINO_FANFARE = "casino.fanfare", TYCOON_CASH = "tycoon.cash", START_BEDWARS = "start.bedwars",
            START_MURDER = "start.murder", DJ_INTRO = "blockparty.dj",
            PK_CHECKPOINT = "parkour.checkpoint", PK_FINISH = "parkour.finish", OPEN = "ui.open", TICK = "ui.tick",
            CRATE_COMMON = "crate.common", CRATE_RARE = "crate.rare", CRATE_EPIC = "crate.epic", CRATE_OPEN = "crate.open", CRATE_PICK = "crate.pick", CRATE_TICK = "crate.tick",
            F_MUSIC = "factory.music", F_HUM = "factory.hum", F_PRESS = "factory.press", F_ALARM = "factory.alarm", F_ZAP = "factory.zap",
            GUN_LASER = "gun.laser", GUN_PISTOL = "gun.pistol", GUN_RIFLE = "gun.rifle", CAR_HORN = "car.horn", CAR_START = "car.start", BANK = "bank.coins",
            KILL = "game.kill", OUT = "game.out", NOTIFY = "ui.notify", ACHIEVEMENT = "ui.achievement", COIN = "ui.coin", LEVELUP = "ui.levelup";

    /** Long ones, streamed (music, ambience). */
    private static final java.util.Set<String> STREAM = java.util.Set.of(F_MUSIC, F_HUM);

    /** Sound event -> its .ogg files (in the plugin jar under sounds/, in the pack under rlgmng:sfx/). */
    static final Map<String, List<String>> FILES = new LinkedHashMap<>();

    /** Beats a minute of the win music, by cosmetic id. */
    private static final Map<String, Double> BPM = new java.util.HashMap<>();

    /** Whether the pack has this sound (some are only there once their recording has been added). */
    public static boolean has(String sound) {
        return FILES.containsKey(sound);
    }

    /** Loudness in the pack (sounds.json); the files are mastered much louder than Minecraft's own sounds. */
    private static final float VOLUME = 0.45f;
    private static final Map<String, Float> LOUDER_THAN_REST = Map.of(
            VICTORY, 0.3f, JACKPOT, 0.3f, CRATE_BIG, 0.35f, START_MURDER, 0.35f, START_BEDWARS, 0.3f,
            CASINO_FANFARE, 0.35f, CASINO_JINGLE, 0.35f, TYCOON_CASH, 0.35f, DJ_INTRO, 0.4f);

    static {
        // lobby music from the wardrobe (CC0: chiptunes by Aureolus_Omicron, electronic tracks from OpenGameArt), streamed
        FILES.put("music.oldskool", List.of("music_oldskool"));
        FILES.put("music.revelation", List.of("music_revelation"));
        FILES.put("music.start_of_rise", List.of("music_start_of_rise"));
        FILES.put("music.techno_5", List.of("music_techno_5"));
        FILES.put("music.night_club", List.of("music_night_club"));
        FILES.put("music.glitch_stairs", List.of("music_glitch_stairs"));
        FILES.put("music.futuristic", List.of("music_futuristic"));
        FILES.put("music.welcome_mix", List.of("music_welcome_mix"));
        FILES.put("music.space_collisions", List.of("music_space_collisions"));
        FILES.put("music.caves", List.of("music_caves"));
        FILES.put("music.currents", List.of("music_currents"));
        FILES.put("music.simulation_unknown", List.of("music_simulation_unknown"));
        FILES.put("music.moonlight_sonata", List.of("music_moonlight_sonata"));
        FILES.put("music.bass_future", List.of("music_bass_future"));
        FILES.put("music.anti_matter", List.of("music_anti_matter"));
        // Block Party: every track in parts of 10 s, one a round
        for (String[] t : BlockParty.TRACKS) for (int k = 1; k <= BlockParty.PARTS; k++) FILES.put("music.bp." + t[0] + "." + k, List.of("bp_" + t[0] + "_" + k));
        FILES.put("music.title_screen", List.of("music_title_screen"));
        FILES.put("music.town", List.of("music_town"));
        FILES.put("music.pavane", List.of("music_pavane"));
        FILES.put("music.castle", List.of("music_castle"));
        FILES.put("music.rainy_streets", List.of("music_rainy_streets"));
        FILES.put("music.airship", List.of("music_airship"));
        // the lobby tour's calm background (CC0, "Ambient Relaxing Loop" by isaiah658, OpenGameArt)
        FILES.put("music.tour", List.of("music_tour"));
        FILES.put(GAME_START, List.of("game_start"));
        FILES.put(VICTORY, List.of("game_victory"));
        FILES.put(CASINO_WIN, List.of("casino_win"));
        FILES.put(JACKPOT, List.of("casino_jackpot"));
        FILES.put(CHIPS, List.of("casino_chips_1", "casino_chips_2", "casino_chips_3", "casino_chips_4"));
        FILES.put(CARD, List.of("casino_card_1", "casino_card_2", "casino_card_3", "casino_card_4"));
        FILES.put(SHUFFLE, List.of("casino_shuffle"));
        FILES.put(ROULETTE, List.of("casino_roulette"));
        FILES.put(CRATE, List.of("crate_reveal"));
        FILES.put(CRATE_BIG, List.of("crate_legendary"));
        FILES.put(CLICK, List.of("ui_click"));
        FILES.put(CONFIRM, List.of("ui_confirm"));
        FILES.put(ERROR, List.of("ui_error"));
        FILES.put(CASINO_JINGLE, List.of("casino_jingle"));
        FILES.put(CASINO_FANFARE, List.of("casino_fanfare"));
        FILES.put(TYCOON_CASH, List.of("tycoon_cash_1", "tycoon_cash_2"));
        FILES.put(START_BEDWARS, List.of("start_bedwars"));
        FILES.put(START_MURDER, List.of("start_murder"));
        FILES.put(DJ_INTRO, List.of("blockparty_dj"));
        FILES.put(PK_CHECKPOINT, List.of("pk_checkpoint"));
        FILES.put(PK_FINISH, List.of("pk_finish"));
        FILES.put(OPEN, List.of("ui_open"));
        FILES.put(TICK, List.of("countdown_tick"));
        FILES.put(CRATE_COMMON, List.of("crate_common"));
        FILES.put(CRATE_RARE, List.of("crate_rare"));
        FILES.put(CRATE_EPIC, List.of("crate_epic"));
        FILES.put(CRATE_OPEN, List.of("crate_open"));
        FILES.put(CRATE_PICK, List.of("crate_pick"));
        FILES.put(CRATE_TICK, List.of("crate_tick"));
        FILES.put(F_MUSIC, List.of("factory_music"));
        FILES.put(F_HUM, List.of("factory_hum"));
        FILES.put(F_PRESS, List.of("factory_press"));
        FILES.put(F_ALARM, List.of("factory_alarm"));
        FILES.put(F_ZAP, List.of("factory_zap"));
        FILES.put(GUN_LASER, List.of("gun_laser"));
        FILES.put(GUN_PISTOL, List.of("gun_pistol"));
        FILES.put(GUN_RIFLE, List.of("gun_rifle"));
        FILES.put(CAR_HORN, List.of("car_horn"));
        FILES.put(CAR_START, List.of("car_start"));
        FILES.put(BANK, List.of("bank_coins"));
        FILES.put(KILL, List.of("game_kill"));
        FILES.put(OUT, List.of("game_out"));
        FILES.put(NOTIFY, List.of("ui_notify"));
        FILES.put(ACHIEVEMENT, List.of("ui_achievement"));
        FILES.put(COIN, List.of("pk_checkpoint"));
        FILES.put(LEVELUP, List.of("pk_finish"));
        // Find the Spy (CC0, Freesound.org; see credits.txt)
        for (String s : new String[]{"siren", "cuffs", "cell", "taser", "radio_beep", "radio_static", "alarm", "task", "keypad", "denied", "robot", "lab", "crowd", "space", "taunt_whistle", "taunt_horn", "taunt_laugh", "taunt_kazoo", "smoke"})
            FILES.put("spy." + s, List.of("spy_" + s));
        // the megaphone voice ("Police, everybody stop!") once its recording is in the jar
        if (Sfx.class.getClassLoader().getResource("sounds/spy_megaphone.ogg") != null) FILES.put("spy.megaphone", List.of("spy_megaphone"));
        // Bublina's tutorial, one recording a shot
        for (int i = 1; i <= 11; i++) {
            FILES.put("voice.bub." + i, List.of(String.format("bub_tut_%02d", i)));
            FILES.put("voice.bub.en." + i, List.of(String.format("bub_tut_en_%02d", i)));
        }
        // Roguelike Tower's tutorial: one recording a shot, used as soon as the files are in the jar
        for (int i = 1; i <= 7; i++) {
            String cs = String.format("tower_tut_%02d", i), en = String.format("tower_tut_en_%02d", i);
            if (Sfx.class.getClassLoader().getResource("sounds/" + cs + ".ogg") != null) FILES.put("voice.tower." + i, List.of(cs));
            if (Sfx.class.getClassLoader().getResource("sounds/" + en + ".ogg") != null) FILES.put("voice.tower.en." + i, List.of(en));
        }
        // win music (cosmetics ws_*): ten seconds of each track, cut so that the first beat is the start of the show.
        // CC BY and CC0 only, credited in sounds/credits.txt; NCS music may not be used in games
        win("fanfare", "victory", 128);
        win("levelup", "hardstyler", 140);
        win("8bit", "vengeance", 128);
        win("kazoo", "diamond", 143);
        win("boing", "bouncer", 128);
        win("bell", "ndim", 137);
        win("totem", "movement", 126);
        win("jingle", "thrust", 127);
        win("airhorn", "raving", 134);
        win("crowd", "fighting", 130);
        win("goat", "party", 117);
        win("raid", "colossus", 82);
        win("angelic", "pixelland", 115);
        win("chiptune", "underclocked", 89.42);
        win("drop", "placeonfire", 140);
        win("dragon", "rockthing", 114);
        win("wither", "dizzy", 101.2);
        win("funk", "nightowl", 129);
        win("hit", "sneaky", 87);
        win("melody", "monkeys", 144);
        FILES.put("tour.boing", List.of("ws_boing"));
    }

    /** Ticks between two beats of a win sound: the lights and the dancing of the victory show follow it. */
    static double beat(String winSound) {
        return 1200.0 / BPM.getOrDefault(winSound, 128.0);
    }

    private static void win(String id, String track, double bpm) {
        FILES.put("win." + id, List.of("win_" + track));
        BPM.put("ws_" + id, bpm);
    }

    /** A sound at a place in the world, heard by everyone near (the mono ones come from there). */
    public static void at(org.bukkit.Location l, String sound, float volume, float pitch) {
        l.getWorld().playSound(l, "rlgmng:" + sound, SoundCategory.BLOCKS, volume, pitch);
    }

    /** Speech (the Voice slider), following the player. */
    public static void voice(Player p, String sound) {
        p.playSound(p, "rlgmng:" + sound, SoundCategory.VOICE, 1f, 1f);
    }

    public static void stopVoice(Player p, String sound) {
        p.stopSound("rlgmng:" + sound, SoundCategory.VOICE);
    }

    /** Background music (the Music slider). */
    public static void music(Player p, String sound, float volume) {
        p.playSound(p, "rlgmng:" + sound, SoundCategory.MUSIC, volume, 1f);
    }

    public static void stopMusic(Player p, String sound) {
        p.stopSound("rlgmng:" + sound, SoundCategory.MUSIC);
    }

    public static void play(Player p, String sound) {
        play(p, sound, 1f, 1f);
    }

    public static void play(Player p, String sound, float volume, float pitch) {
        p.playSound(p, "rlgmng:" + sound, SoundCategory.UI, volume, pitch);
    }

    /** sounds.json for the pack. */
    static String json() {
        StringBuilder sb = new StringBuilder("{");
        int i = 0;
        for (var e : FILES.entrySet()) {
            if (i++ > 0) sb.append(',');
            sb.append('"').append(e.getKey()).append("\":{\"sounds\":[");
            // speech isn't mastered loud like the effects: it plays as it is
            // speech isn't mastered loud, and the Block Party music plays under its own slider (Jukebox/Note Blocks)
            float vol = e.getKey().startsWith("voice.") ? 1f : e.getKey().startsWith("music.bp.") ? 0.7f : LOUDER_THAN_REST.getOrDefault(e.getKey(), VOLUME);
            for (int k = 0; k < e.getValue().size(); k++)
                sb.append(k > 0 ? "," : "").append("{\"name\":\"rlgmng:sfx/").append(e.getValue().get(k)).append("\",\"volume\":").append(vol)
                        .append((STREAM.contains(e.getKey()) || e.getKey().startsWith("music.")) ? ",\"stream\":true" : "").append('}');
            sb.append("]}");
        }
        return sb.append('}').toString();
    }
}
