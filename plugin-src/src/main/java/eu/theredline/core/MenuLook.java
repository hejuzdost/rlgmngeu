package eu.theredline.core;

import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The drawn backgrounds of the lobby's menus, in the style of the compass ({@link CompassArt}): dark panels where every
 * button has its name in the picture. One constant per menu says what is drawn where; the menu puts its items over it
 * with {@link Menu#look}, {@link Menu#card}, {@link Menu#chip} and {@link Menu#set}. The names are part of the picture,
 * so there is one per language (Czech, English; '|' starts a second line). See them all with tools/menu-check.
 */
public enum MenuLook {
    LANGUAGE(3, P.card(0, 4, 3, "@flag_cs", P.BLUE, "ČEŠTINA", "ČEŠTINA"), P.card(5, 4, 3, "@flag_en", P.RED, "ENGLISH", "ENGLISH")),
    REGION(1, P.tag(0, P.BLUE, "ODKUD?", "FROM"), P.slots(P.BLUE, 2, 7)),
    SETTINGS(3, P.card(0, 3, 2, "m_globe", P.BLUE, "JAZYK", "LANGUAGE"), P.card(3, 3, 2, "inv_skin", P.PURPLE, "MŮJ SKIN", "MY SKIN"), P.card(6, 3, 2, "tw_flag", P.RED, "VLAJKA", "FLAG"), P.back(18)),
    SKIN(3, P.tag(0, P.PURPLE, "SLAVNÉ", "FAMOUS"), P.slots(P.PURPLE, 2, 7), P.card(9, 4, 2, "gl_rolepass", P.BLUE, "PODLE JMÉNA", "BY NAME"), P.card(14, 4, 2, "restart", P.RED, "VRÁTIT MŮJ", "BACK TO MINE")),

    /** A minigame from an NPC: play or watch. */
    PLAY(2, P.card(0, 4, 2, "@play", P.GREEN, "HRÁT", "PLAY"), P.slots(P.GOLD, 4, 1), P.card(5, 4, 2, "@eye", P.BLUE, "SLEDOVAT", "WATCH")),
    BEDWARS(3, P.card(0, 3, 2, "@bed1", P.RED, "SOLOS", "SOLOS"), P.card(3, 3, 2, "@bed2", P.GREEN, "DUOS", "DUOS"), P.card(6, 3, 2, "@bed4", P.BLUE, "QUADS", "QUADS"), P.back(18)),
    PARKOUR(3, P.card(0, 4, 2, "@easy", P.GREEN, "LEHKÁ TRAŤ", "EASY COURSE"), P.card(5, 4, 2, "@hard", P.RED, "TĚŽKÁ TRAŤ", "HARD COURSE"), P.back(18)),
    MAPS(1, P.tag(0, P.GREEN, "MAPY", "MAPS"), P.slots(P.GREEN, 2, 7)),
    MAPS_MANY(2, P.tag(0, P.GREEN, "MAPY", "MAPS"), P.slots(P.GREEN, 2, 7), P.slots(P.GREEN, 9, 9)),

    /** The categories, each with its icon and name. */
    WARDROBE(5, P.chip(0, 3, P.PURPLE, "KLOBOUKY", "HATS"), P.chip(3, 3, P.PURPLE, "PLÁŠTĚ", "CAPES"), P.chip(6, 3, P.PURPLE, "BOTY", "BOOTS"),
            P.chip(9, 3, P.PINK, "STOPY", "TRAILS"), P.chip(12, 3, P.PINK, "PROMĚNY", "MORPHS"), P.chip(15, 3, P.PINK, "GADGETY", "GADGETS"),
            P.chip(18, 3, P.ORANGE, "VÝHERNÍ|ANIMACE", "WIN|SHOWS"), P.chip(21, 3, P.ORANGE, "VÝHERNÍ|ZVUKY", "WIN|SOUNDS"), P.chip(24, 3, P.ORANGE, "KLECE", "CAGES"),
            P.chip(27, 3, P.TEAL, "HUDBA", "MUSIC"), P.chip(30, 3, P.GOLD, "TAJEMNÁ|BEDNA", "MYSTERY|CRATE"), P.chip(33, 3, P.RED, "SUNDAT|VŠE", "TAKE ALL|OFF"),
            P.back(36), P.chip(38, 7, P.GREY, "KOLIK MÁŠ ODEMČENO", "WHAT YOU HAVE UNLOCKED")),
    /** One category: up to 27 pieces, the _MANY ones up to 45; the sounds and the music have a button that stops the preview. */
    COSMETICS(4, P.slots(P.PURPLE, 0, 27), P.back(27)),
    COSMETICS_MANY(6, P.slots(P.PURPLE, 0, 45), P.back(45)),
    COSMETICS_SOUND(4, P.slots(P.PURPLE, 0, 27), P.back(27), P.chip(31, 5, P.RED, "VYPNOUT UKÁZKU", "STOP THE PREVIEW")),
    COSMETICS_SOUND_MANY(6, P.slots(P.PURPLE, 0, 45), P.back(45), P.chip(49, 5, P.RED, "VYPNOUT UKÁZKU", "STOP THE PREVIEW")),
    CHRISTMAS(3, P.slots(P.RED, 0, 9), P.slots(P.GREEN, 9, 9), P.back(18)),

    CRATES(3, P.card(0, 4, 2, "m_crate", P.GOLD, "TAJEMNÁ BEDNA", "MYSTERY CRATE"), P.card(5, 4, 2, "m_relic", P.PURPLE, "RELIKVIOVÁ", "RELIC CRATE"),
            P.back(18), P.chip(20, 4, P.BLUE, "CO V NICH JE", "WHAT IS INSIDE"), P.chip(24, 3, P.PINK, "ŠATNÍK", "WARDROBE")),
    CRATES_XMAS(3, P.card(0, 3, 2, "m_crate", P.GOLD, "TAJEMNÁ", "MYSTERY"), P.card(3, 3, 2, "lobby_daily_ready", P.RED, "VÁNOČNÍ", "CHRISTMAS"), P.card(6, 3, 2, "m_relic", P.PURPLE, "RELIKVIOVÁ", "RELIC"),
            P.back(18), P.chip(20, 4, P.BLUE, "CO V NICH JE", "WHAT IS INSIDE"), P.chip(24, 3, P.PINK, "ŠATNÍK", "WARDROBE")),
    CRATE_COUNT(2, P.tag(0, P.GOLD, "KOLIK?", "COUNT"), P.slots(P.GOLD, 2, 5), P.back(9)),
    DAILY_SHOP(3, P.tag(0, P.GOLD, "JEN DNES", "TODAY"), P.slots(P.GOLD, 2, 6), P.slots(P.GREY, 8, 1), P.chip(9, 3, P.GOLD, "TVOJE|COINY", "YOUR|COINS"), P.chip(12, 3, P.PINK, "ŠATNÍK", "WARDROBE"),
            P.chip(15, 3, P.PURPLE, "TAJEMNÁ|BEDNA", "MYSTERY|CRATE"), P.back(18)),
    BOOSTS(4, P.chip(0, 9, P.GREEN, "CO TEĎ PLATÍ", "WHAT COUNTS NOW"), P.heads(12, "15M", "30M", "1H", "10H", "24H"), P.tag(18, P.GOLD, "COINY", "COINS"), P.slots(P.GOLD, 21, 5),
            P.tag(27, P.GREEN, "XP", "XP"), P.slots(P.GREEN, 30, 5)),

    LEVEL(4, P.chip(0, 9, P.GREEN, "TVŮJ LEVEL", "YOUR LEVEL"), P.track(9, 9), P.tag(18, P.GOLD, "ODMĚNY", "REWARDS"), P.slots(P.GOLD, 20, 7),
            P.chip(27, 3, P.BLUE, "JAK TO|FUNGUJE", "HOW IT|WORKS"), P.chip(30, 3, P.GREEN, "BOOSTY", "BOOSTS"), P.chip(33, 3, P.RED, "PRESTIŽ", "PRESTIGE")),
    CONFIRM(2, P.card(0, 4, 2, "m_yes", P.GREEN, "ANO", "YES"), P.card(5, 4, 2, "m_no", P.RED, "NE", "NO")),
    DAILY_READY(3, P.tag(0, P.GOLD, "7 DNÍ", "7 DAYS"), P.slots(P.GOLD, 2, 7), P.card(9, 5, 2, "lobby_daily_ready", P.GREEN, "VYZVEDNOUT", "COLLECT"), P.card(14, 4, 2, "lobby_vip", P.GOLD, "S VIP VÍC", "MORE WITH VIP")),
    DAILY_DONE(3, P.tag(0, P.GOLD, "7 DNÍ", "7 DAYS"), P.slots(P.GOLD, 2, 7), P.card(9, 5, 2, "lobby_daily_wait", P.GREY, "ZASE ZÍTRA", "COME TOMORROW"), P.card(14, 4, 2, "lobby_vip", P.GOLD, "S VIP VÍC", "MORE WITH VIP")),
    QUESTS(5, P.tall(0, 3, P.GOLD, "DENNÍ", "DAILY"), P.quest(2, P.GOLD), P.quest(11, P.GOLD), P.quest(20, P.GOLD), P.tag(27, P.PURPLE, "TÝDENNÍ", "WEEKLY"), P.quest(29, P.PURPLE),
            P.back(36), P.chip(38, 4, P.BLUE, "NOVÉ ÚKOLY ZA", "NEW ONES IN"), P.chip(42, 3, P.GREEN, "LEVELY", "LEVELS")),
    /** VIPs have a fourth one. */
    QUESTS_VIP(6, P.tall(0, 4, P.GOLD, "DENNÍ", "DAILY"), P.quest(2, P.GOLD), P.quest(11, P.GOLD), P.quest(20, P.GOLD), P.quest(29, P.GOLD), P.tag(36, P.PURPLE, "TÝDENNÍ", "WEEKLY"), P.quest(38, P.PURPLE),
            P.back(45), P.chip(47, 4, P.BLUE, "NOVÉ ÚKOLY ZA", "NEW ONES IN"), P.chip(51, 3, P.GREEN, "LEVELY", "LEVELS")),

    PARTY_NONE(3, P.card(0, 9, 2, "inv_party", P.PINK, "ZATÍM NEMÁŠ PARTU", "YOU HAVE NO PARTY YET"), P.chip(18, 5, P.GREEN, "POZVAT HRÁČE", "INVITE A PLAYER"), P.chip(23, 4, P.BLUE, "NÁPOVĚDA", "HELP")),
    PARTY_LEAD(4, P.tag(0, P.PINK, "ČLENOVÉ", "MEMBERS"), P.slots(P.PINK, 2, 7), P.slots(P.PINK, 11, 7), P.chip(18, 5, P.GREEN, "POZVAT HRÁČE", "INVITE A PLAYER"), P.chip(23, 4, P.PURPLE, "VŠECHNY|KE MNĚ", "BRING ALL|TO ME"),
            P.chip(27, 5, P.RED, "ZRUŠIT PARTU", "DISBAND"), P.chip(32, 4, P.BLUE, "NÁPOVĚDA", "HELP")),
    PARTY_MEMBER(3, P.tag(0, P.PINK, "ČLENOVÉ", "MEMBERS"), P.slots(P.PINK, 2, 7), P.slots(P.PINK, 11, 7), P.chip(18, 5, P.RED, "ODEJÍT Z PARTY", "LEAVE THE PARTY"), P.chip(23, 4, P.BLUE, "NÁPOVĚDA", "HELP")),
    PARTY_WARP(4, P.chip(0, 9, P.PURPLE, "VŠECHNY KE MNĚ", "EVERYONE TO ME"), P.tag(9, P.RED, "MINIHRY", "GAMES"), P.slots(P.RED, 11, 7), P.slots(P.RED, 18, 2), P.tag(21, P.GREEN, "SVĚTY", "WORLDS"), P.slots(P.GREEN, 23, 4),
            P.back(27), P.chip(29, 3, P.BLUE, "LOBBY", "LOBBY")),

    VIP(5, P.card(0, 4, 3, "@vip", P.GREEN, "VIP", "VIP"), P.slots(P.GREY, 13, 1), P.card(5, 4, 3, "lobby_vip", P.GOLD, "VIP+", "VIP+"),
            P.chip(27, 3, P.PURPLE, "VŠECHNY|VÝHODY", "ALL THE|PERKS"), P.chip(30, 3, P.PINK, "BARVA|JMÉNA", "NAME|COLOUR"), P.chip(33, 3, P.GREEN, "TÝDENNÍ|ODMĚNA", "WEEKLY|REWARD"),
            P.chip(36, 3, P.BLUE, "PLATBA|KARTOU", "PAY BY|CARD"), P.chip(39, 3, P.BLUE, "JAK SE|ZAPNE", "HOW IT|STARTS"), P.chip(42, 3, P.GREY, "PODMÍNKY", "TERMS")),
    VIP_PERKS(4, P.chip(0, 9, P.GOLD, "VÝHODY VŠUDE", "PERKS EVERYWHERE"), P.tag(9, P.RED, "VE HRÁCH", "IN GAMES"), P.slots(P.RED, 11, 7), P.slots(P.RED, 18, 9), P.back(27), P.chip(29, 4, P.GREEN, "TÝDENNÍ|ODMĚNA", "WEEKLY|REWARD"),
            P.chip(33, 3, P.GOLD, "KOUPIT|VIP", "BUY|VIP")),
    VIP_LIST(3, P.slots(P.GOLD, 0, 18), P.back(18), P.chip(23, 4, P.GOLD, "KOUPIT VIP", "BUY VIP")),
    VIP_COLOR(3, P.tag(0, P.GREEN, "VIP", "VIP"), P.slots(P.GREEN, 2, 6), P.tag(9, P.GOLD, "VIP+", "VIP+"), P.slots(P.GOLD, 11, 6), P.back(18), P.chip(20, 6, P.RED, "PŮVODNÍ BARVA", "ORIGINAL COLOUR")),
    NICK(2, P.chip(0, 3, P.BLUE, "JMÉNO", "NAME"), P.chip(3, 3, P.PURPLE, "SKIN", "SKIN"), P.chip(6, 3, P.GOLD, "RANK", "RANK"), P.chip(9, 5, P.GREEN, "NASADIT", "PUT IT ON"), P.chip(14, 4, P.RED, "ZRUŠIT NICK", "TAKE IT OFF")),
    REPORT(1, P.tag(0, P.RED, "DŮVOD", "REASON"), P.slots(P.RED, 2, 7)),

    // the game lobby: what is picked while waiting
    BW_TRADER(1, P.tag(0, P.GOLD, "VZHLED", "LOOK"), P.slots(P.GREY, 2, 1), P.slots(P.GREEN, 3, 3), P.slots(P.GOLD, 6, 3)),
    STYLES(1, P.tag(0, P.ORANGE, "STYL", "STYLE"), P.slots(P.ORANGE, 2, 7)),
    SPY_ROLE(3, P.card(0, 3, 2, "@police", P.BLUE, "POLICIE", "POLICE"), P.card(3, 3, 2, "@any", P.GREY, "JE MI TO|JEDNO", "I DO NOT|MIND"), P.card(6, 3, 2, "g_spy", P.RED, "ŠPION", "SPY"), P.chip(18, 9, P.PURPLE, "TVOJE ŠANCE NA ROLI", "YOUR CHANCE OF A ROLE")),
    PL_MODS(3, P.tag(0, P.PURPLE, "NABÍDKA", "ON OFFER"), P.slots(P.PURPLE, 2, 3), P.tag(9, P.GOLD, "JEN VIP", "VIP ONLY"), P.slots(P.GOLD, 11, 7), P.slots(P.GOLD, 20, 2)),
    PL_HOME(4, P.chip(0, 9, P.PURPLE, "TVOJE ÚROVEŇ", "YOUR LEVEL"), P.chip(9, 4, P.GOLD, "CESTA|ÚROVNÍ", "LEVEL|PATH"), P.chip(13, 5, P.ORANGE, "VÝBAVA", "KITS"), P.chip(18, 4, P.RED, "SRDCE", "HEARTS"),
            P.chip(22, 5, P.TEAL, "MISTROVSTVÍ|ZBRANÍ", "WEAPON|MASTERY"), P.tag(27, P.GREEN, "ÚKOLY", "MISSIONS"), P.slots(P.GREEN, 29, 3)),
    PL_PATH(4, P.road(), P.back(27), P.chip(32, 4, P.BLUE, "DALŠÍ STRANA", "OTHER PAGE")),
    PL_KITS(2, P.slots(P.ORANGE, 0, 9), P.back(9)),
    PL_HEARTS(2, P.slots(P.RED, 0, 8), P.back(9)),
    PL_MASTERY(3, P.slots(P.TEAL, 0, 13), P.back(18));

    public final int rows;
    private final P.Part[] parts;

    MenuLook(int rows, P.Part... parts) {
        this.rows = rows;
        this.parts = parts;
    }

    /** The first glyph; two per look (Czech, English), up to the badges at E300. */
    private static final int GLYPH = 0xE240;

    private char glyph(Lang.Language l) {
        return (char) (GLYPH + ordinal() * 2 + (l == Lang.Language.CS ? 0 : 1));
    }

    /** Put in front of a menu's title: the picture, lined up with the GUI. */
    String panel(Lang.Language l) {
        return "<white>" + PackArt.BACK8 + glyph(l) + PackArt.BACK_PANEL + "</white>";
    }

    String file(Lang.Language l) {
        return "panel_look_" + name().toLowerCase() + "_" + l.code;
    }

    static String providers() {
        StringBuilder sb = new StringBuilder();
        for (MenuLook k : values()) for (Lang.Language l : Lang.Language.values())
            sb.append("{\"type\":\"bitmap\",\"file\":\"redline:font/").append(k.file(l)).append(".png\",\"ascent\":13,\"height\":").append(114 + 18 * k.rows)
                    .append(",\"chars\":[\"").append(String.format("\\u%04X", (int) k.glyph(l))).append("\"]},");
        return sb.toString();
    }

    BufferedImage image(Lang.Language l, Map<String, BufferedImage> icons) {
        BufferedImage i = CompassArt.base(rows);
        for (P.Part part : parts) part.paint(i, l == Lang.Language.CS, icons);
        return i;
    }

    /** Flat icons only the menus use: the parts of a progress bar, full and empty. */
    static Map<String, BufferedImage> icons() {
        Map<String, BufferedImage> m = new LinkedHashMap<>();
        for (boolean on : new boolean[]{true, false}) {
            BufferedImage i = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
            for (int y = 4; y < 12; y++) CompassArt.rect(i, 0, y, 16, 1, on ? CompassArt.mix(0xFF9BF08A, 0xFF1E8A3C, (y - 4) / 7.0) : CompassArt.mix(0xFF2A2731, 0xFF403B4A, (y - 4) / 7.0));
            if (on) CompassArt.rect(i, 1, 5, 14, 1, 0xFFE2FFD8);
            m.put(on ? "ui_bar_on" : "ui_bar_off", i);
        }
        // locked (or not there yet), and nothing here
        BufferedImage lock = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB), none = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
        String[] l = {"....OOOOOO......", "...OsssssSO.....", "..OssOOOOsSO....", "..OsO....OsO....", "..OsO....OsO....", ".OOOOOOOOOOOO...", ".OggggggggggGO..", ".OgGGGGGGGGGDO..", ".OgGGGOOGGGGDO..", ".OgGGGOOGGGGDO..", ".OgGGGGOGGGGDO..", ".OgGGGGGGGGGDO..", ".OGDDDDDDDDDDO..", "..OOOOOOOOOOO..."};
        for (int y = 0; y < l.length; y++) for (int x = 0; x < l[y].length(); x++) switch (l[y].charAt(x)) {
            case 'O' -> CompassArt.px(lock, x + 1, y + 1, 0xFF14101A);
            case 's' -> CompassArt.px(lock, x + 1, y + 1, 0xFFC4CCD8);
            case 'S' -> CompassArt.px(lock, x + 1, y + 1, 0xFF8A94A4);
            case 'g' -> CompassArt.px(lock, x + 1, y + 1, 0xFFB4BCC8);
            case 'G' -> CompassArt.px(lock, x + 1, y + 1, 0xFF8C95A4);
            case 'D' -> CompassArt.px(lock, x + 1, y + 1, 0xFF5E6878);
            default -> {}
        }
        CompassArt.ball(none, 8, 8, 7, 0xFF14101A, 0xFF14101A, 0xFF14101A);
        CompassArt.ball(none, 8, 8, 6, 0xFFA0A8B6, 0xFF7E8696, 0xFF565E6C);
        CompassArt.rect(none, 4, 7, 8, 2, 0xFFFFFFFF);
        m.put("ui_lock", lock);
        m.put("ui_none", none);
        return m;
    }

    /** What the pictures are put together from. Slots are numbered like the menu's. */
    static final class P {
        static final int RED = 0xFFE8424E, GREEN = 0xFF3CCB5A, ORANGE = 0xFFF28A2A, BLUE = 0xFF4A9CF0, PURPLE = 0xFF9A5AF0, GOLD = 0xFFF2BE30, PINK = 0xFFE868B4, GREY = 0xFF7E8696, TEAL = 0xFF2BB3C6;
        private static final int WHITE = 0xFFFFFFFF, BLACK = 0xFF0C0A10;

        interface Part {
            void paint(BufferedImage i, boolean cs, Map<String, BufferedImage> icons);
        }

        /** Texts too long for their place, found while drawing (tools/menu-check). */
        static final List<String> TOO_LONG = new ArrayList<>();

        private static int x(int slot) {
            return 7 + 18 * (slot % 9);
        }

        private static int y(int slot) {
            return 17 + 18 * (slot / 9);
        }

        private static int dark(int c, double t) {
            return CompassArt.mix(c, BLACK, t);
        }

        /** One or two lines in the middle of a box. */
        private static void words(BufferedImage i, String s, int x, int w, int y, int h) {
            String[] l = s.split("\\|");
            for (String t : l) if (CompassArt.width(t) > w - 1) TOO_LONG.add(t + " " + CompassArt.width(t) + " > " + (w - 1));
            if (l.length == 1) CompassArt.centred(i, l[0], x, w, y + (h - 5 + (CompassArt.marked(l[0]) ? 2 : 0)) / 2, WHITE);
            else {
                boolean one = CompassArt.marked(l[0]), two = CompassArt.marked(l[1]);
                int a = y + (h - 12) / 2 + (one ? 1 : two ? -1 : 0), b = a + (!two ? 7 : one ? 8 : 9);
                CompassArt.centred(i, l[0], x, w, a, WHITE);
                CompassArt.centred(i, l[1], x, w, b, WHITE);
            }
        }

        /** {@code n} slots in a row from {@code first} (wrapping to the next row), in one colour. */
        static Part slots(int tint, int first, int n) {
            return (i, cs, icons) -> { for (int k = 0; k < n; k++) CompassArt.slot(i, (first + k) % 9, (first + k) / 9, tint); };
        }

        /** The name of the row, over two slots. */
        static Part tag(int slot, int c, String cs, String en) {
            return (i, z, icons) -> {
                String s = z ? cs : en;
                if (CompassArt.width(s) > 34) TOO_LONG.add(s + " " + CompassArt.width(s) + " > 34");
                CompassArt.label(i, slot % 9, slot / 9, s, dark(c, 0.08), dark(c, 0.58));
            };
        }

        /** A name over two slots and several rows. */
        static Part tall(int slot, int rows, int c, String cs, String en) {
            return (i, z, icons) -> {
                int x = x(slot), y = y(slot), h = 18 * rows;
                for (int k = 2; k < h - 2; k++) CompassArt.rect(i, x + 1, y + k, 32, 1, CompassArt.mix(dark(c, 0.08), dark(c, 0.6), (k - 2) / (double) (h - 5)));
                CompassArt.rect(i, x + 1, y + 2, 32, 1, CompassArt.mix(c, WHITE, 0.35));
                for (int r = 0; r < rows; r++) for (int k = 0; k < 5; k++) CompassArt.rect(i, x + 33, y + 18 * r + 9 - 2 + k, k == 2 ? 3 : k == 1 || k == 3 ? 2 : 1, 1, CompassArt.mix(dark(c, 0.08), dark(c, 0.6), (18 * r + 9) / (double) h));
                words(i, z ? cs : en, x + 1, 32, y, h);
            };
        }

        /** Texts over single slots, no slots under them. */
        static Part heads(int slot, String... texts) {
            return (i, z, icons) -> { for (int k = 0; k < texts.length; k++) CompassArt.centred(i, texts[k], x(slot) + 18 * k, 18, y(slot) + 10, 0xFFD8D4E0); };
        }

        /** A button one row high: the first slot holds its icon (an item), the name is next to it. */
        static Part chip(int slot, int cols, int c, String cs, String en) {
            return (i, z, icons) -> {
                int x = x(slot), y = y(slot), w = 18 * cols;
                for (int k = 1; k < 17; k++) CompassArt.rect(i, x + 1, y + k, w - 2, 1, CompassArt.mix(dark(c, 0.36), dark(c, 0.72), (k - 1) / 15.0));
                for (int k = 1; k < 17; k++) CompassArt.rect(i, x + 1, y + k, 17, 1, CompassArt.mix(dark(c, 0.66), dark(c, 0.8), (k - 1) / 15.0));
                CompassArt.frame(i, x, y, w, 18, CompassArt.mix(c, WHITE, 0.3), dark(c, 0.5));
                words(i, z ? cs : en, x + 18, w - 19, y, 18);
            };
        }

        /** The way back, always in the bottom left corner. */
        static Part back(int slot) {
            return (i, z, icons) -> {
                int x = x(slot), y = y(slot);
                for (int k = 1; k < 17; k++) CompassArt.rect(i, x + 1, y + k, 34, 1, CompassArt.mix(0xFF4A4654, 0xFF2A2731, (k - 1) / 15.0));
                CompassArt.frame(i, x, y, 36, 18, 0xFF7A7488, 0xFF1C1A21);
                String s = z ? "ZPĚT" : "BACK";
                CompassArt.text(i, s, x + 18, y + 7, WHITE);
            };
        }

        /** The groove under a progress bar made of items. */
        static Part track(int slot, int n) {
            return (i, z, icons) -> {
                int x = x(slot), y = y(slot);
                CompassArt.rect(i, x, y + 4, 18 * n, 10, 0xFF08070A);
                CompassArt.rect(i, x + 1, y + 5, 18 * n - 2, 8, 0xFF2E2A36);
            };
        }

        /** A quest: its icon, a progress bar of five parts and the button that swaps it. */
        static Part quest(int slot, int c) {
            return (i, z, icons) -> {
                slots(c, slot, 1).paint(i, z, icons);
                track(slot + 1, 5).paint(i, z, icons);
                slots(GREY, slot + 6, 1).paint(i, z, icons);
            };
        }

        /** Twenty levels on a winding road. */
        static Part road() {
            return (i, z, icons) -> {
                int last = -1;
                for (int k = 0; k < 20; k++) {
                    int row = k / 7, col = k % 7, slot = 1 + row * 9 + (row % 2 == 0 ? col : 6 - col);
                    if (last >= 0) {
                        int ax = x(last) + 9, ay = y(last) + 9, bx = x(slot) + 9, by = y(slot) + 9;
                        CompassArt.rect(i, Math.min(ax, bx) - 2, Math.min(ay, by) - 2, Math.abs(ax - bx) + 4, Math.abs(ay - by) + 4, dark(GOLD, 0.35));
                    }
                    last = slot;
                }
                for (int k = 0; k < 20; k++) {
                    int row = k / 7, col = k % 7;
                    slots(PURPLE, 1 + row * 9 + (row % 2 == 0 ? col : 6 - col), 1).paint(i, z, icons);
                }
            };
        }

        /** A big button: a picture (one of the pack's icons twice as big, or a drawn one with @) over a strip with its name. */
        static Part card(int slot, int cols, int rows, String art, int c, String cs, String en) {
            return (i, z, icons) -> {
                int x = x(slot), y = y(slot), w = 18 * cols, h = 18 * rows;
                String name = z ? cs : en;
                int strip = name.contains("|") ? 17 : 11, top = h - 1 - strip;
                // light behind the picture, darker to the edges
                for (int yy = 1; yy < h - 1; yy++) for (int xx = 1; xx < w - 1; xx++) {
                    double d = Math.hypot((xx - w / 2.0) / w * 1.7, (yy - top / 2.0) / top * 1.1);
                    int bands = (int) (Math.min(1, d) * 6);
                    CompassArt.px(i, x + xx, y + yy, dark(c, 0.3 + bands * 0.085));
                }
                BufferedImage pic = MenuArt.picture(art, w - 2, top - 1, icons);
                if (pic != null) {
                    int px = x + (w - pic.getWidth()) / 2, py = y + 1 + Math.max(0, (top - 1 - pic.getHeight()) / 2);
                    for (int yy = 0; yy < pic.getHeight() && py + yy < y + top; yy++) for (int xx = 0; xx < pic.getWidth(); xx++) if ((pic.getRGB(xx, yy) >>> 24) > 127) CompassArt.px(i, px + xx, py + yy, pic.getRGB(xx, yy) | 0xFF000000);
                }
                for (int yy = top; yy < h - 1; yy++) for (int xx = 1; xx < w - 1; xx++) CompassArt.px(i, x + xx, y + yy, CompassArt.mix(dark(c, 0.75), BLACK, yy == top ? 0.2 : 0.55));
                CompassArt.frame(i, x, y, w, h, CompassArt.mix(c, WHITE, 0.25), dark(c, 0.45));
                words(i, name, x + 1, w - 2, y + top, strip);
            };
        }
    }
}
