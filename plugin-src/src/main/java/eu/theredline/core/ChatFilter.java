package eu.theredline.core;

import io.papermc.paper.event.player.AsyncChatEvent;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.SignChangeEvent;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;

/**
 * Chat moderation (AutoMod) for chat, private / party messages and signs, in Czech and English.
 * <ul>
 *   <li>Soft words ("sakra", "debil", "wtf"...) go through with a quiet reminder now and then; plain swearing ("kurva", "píča",
 *       "zmrd", "fuck"...) is blocked with a warning, the third time in a week a mute for an hour.</li>
 *   <li>Unsure ("your mum", a masked or misspelled word, a swear word aimed at someone): nothing is blocked, the staff get a report to judge by hand.</li>
 *   <li>Insults (1 strike) and racism / hate / "kill yourself" (2 strikes) are blocked, and the strikes escalate:
 *       1 warn, 2 mute 1 h, 3 mute 1 day, 4 ban 1 day, 5 ban 7 days, 6+ ban 30 days.</li>
 * </ul>
 * Strikes wear off after 30 days without an offence. Staff get every catch with the original text (and Discord via
 * the staff log). Staff themselves are not checked. Tricks are seen through: diacritics, leetspeak (n1gg3r),
 * repeated letters (kuuurvo) and spaced or dotted letters (n.i.g.g.e.r).
 */
public final class ChatFilter implements Listener {
    /** SWEAR: plain swearing (kurva, píča, zmrd...) not aimed at anyone: blocked, two warnings, the third time a mute. */
    public enum Level { NONE, MILD, REVIEW, SWEAR, INSULT, HATE }

    private static final String BY = "AutoMod";
    private static final long FORGET = 30L * 24 * 3600 * 1000, NOTICE_EVERY = 3 * 60_000L, STRIKE_GAP = 10_000L;

    /** Whole words (after normalising), each letter may repeat. */
    private static final Pattern HATE = words(
            "n+i+g+g+(a+|e+r+|u+h+)(s+|z+)?", "n+e+g+r+(o+u*s*|a+|e+|i+|y+|u+|o+v+e+)?",
            "c+i+g+a+n+([aeiouy]+[a-z]{0,4})?", "c+i+g+o+s+[a-z]{0,3}",
            "f+a+g+(g+o+t+)?s*", "b+u+z+n+[aeiouy]+", "b+u+z+e+r+a+n+t+[a-z]{0,3}", "t+e+p+l+o+u+s+[a-z]{0,3}",
            "t+r+a+n+n+(y+|i+e+s+)", "s+i+e+g+h+e+i+l+",
            "c+i+k+a+n+([aeiouy]+[a-z]{0,4})?", "c+h+i+n+k+s*", "k+i+k+e+s*", "p+a+k+i+s+", "w+e+t+b+a+c+k+s*", "c+o+o+n+s+", "z+i+d+a+c+[a-z]*",
            "n+e+g+r+[o]+s*", "n+i+g+e+r+s*", "n+i+g+a+s*", "h+e+i+l+h+i+t+l+e+r+", "w+h+i+t+e+p+o+w+e+r+");
    private static final Pattern HATE_PHRASE = phrases(
            "heil hitler", "sieg heil", "white power", "kill yourself", "kill urself", "kill your self", "go die", "hope you die", "hope u die", "neck yourself", "go kys", "drink bleach",
            "zabij se", "zabijte se", "jdi se zabit", "di se zabit", "gas the", "obes se", "obeste se", "skoc z okna", "skoc pod vlak", "zastrel se", "podrizni se", "chcipni", "chcipnete",
            "zdechni", "zhebni", "at chcipnes", "at zdechnes", "at umres", "at ti umre", "at ti chcipne", "at mas rakovinu", "smrt zidum", "smrt cikanum",
            "do plynu", "smrt romum", "smrt cernochum", "white pride", "hail hitler", "cista rasa", "rasa nadrazena", "gas the jews");
    private static final Pattern INSULT = words(
            "k+u+r+v+(o+|y+|u+|e+|i+c+k+[a-z]*|i+n+[a-z]*|i+s+y+n+[a-z]*|e+n+[a-z]*)", "(z+|s+)k+u+r+v+[a-z]*", "p+i+c+(o+|u+s+[a-z]*|a+|e+|u+|i+|k+a+|k+o+|k+u+)", "z+m+r+d+[a-z]*", "m+r+d+k+[a-z]*",
            "k+o+k+o+t+[a-z]*", "c+u+r+a+k+[a-z]*", "c+h+u+j+[a-z]*", "(v+y+|z+|n+a+|o+|u+|p+o+|r+o+z+)?j+e+b+[a-z]*", "m+r+d+a+[a-z]*", "k+u+n+d+(a+|o+|u+|y+|i+c+k+[a-z]*)",
            "s+t+e+t+k+(a+|o+|u+|y+)", "d+e+v+k+(a+|o+|u+|y+)", "c+u+b+k+(a+|o+|u+|y+)", "s+r+a+c+[a-z]*", "m+o+t+h+e+r+f+u+c+k+[a-z]*", "c+u+n+t+s*", "b+i+t+c+h+[a-z]*", "a+s+s+h+o+l+e+s*",
            "r+e+t+a+r+d+[a-z]*", "w+h+o+r+e+s*", "s+l+u+t+s*", "d+i+c+k+h+e+a+d+s*", "d+u+m+b+a+s+s+", "c+o+c+k+s+u+c+k+[a-z]*", "w+a+n+k+e+r+s*", "t+w+a+t+s*", "p+r+i+c+k+s*", "p+u+s+s+y+", "d+o+u+c+h+e+[a-z]*");
    private static final Pattern INSULT_PHRASE = phrases(
            "fuck you", "fuck u", "fuck off", "fuck your", "fck you", "jdi do pice", "di do pice", "jdi do prdele", "di do prdele", "jdi do rite", "di do rite", "jdi do hajzlu", "di do hajzlu",
            "jdi se bodnout", "drz hubu", "drz picu", "drz drzku", "zavri hubu", "zavri picu", "zavri drzku", "vyser se", "vyliz mi", "kur mi", "syn kurvy", "son of a bitch", "shut the fuck up",
            "suck my");
    /** Plain swearing, said to nobody in particular: it isn't written here. */
    private static final Pattern SWEAR_WORDS = words("k+u+r+v+a+", "f+u+c+k+[a-z]*", "f+c+k+", "f+u+k+", "s+h+i+t+[a-z]*", "p+i+c+o+v+i+n+[a-z]*", "d+i+c+k+s*", "b+a+s+t+a+r+d+s*",
            "c+o+c+k+s*", "k+r+v+a+", "p+i+c+i+[a-z]*", "z+m+r+d+[a-z]*", "c+h+u+j+[a-z]*", "h+o+v+n+o+[a-z]*", "p+r+d+e+l+[a-z]*");
    private static final Pattern MILD = words(
            "s+a+k+r+a+", "d+e+b+i+l+[a-z]*", "i+d+i+o+t+[a-z]*", "d+e+m+e+n+t+[a-z]*", "i+m+b+e+c+i+l+[a-z]*", "m+a+g+o+r+[a-z]*", "t+r+o+t+l+[a-z]*",
            "k+r+e+t+e+n+[a-z]*", "b+l+b+e+c+", "b+l+b+c+[a-z]*", "p+i+t+o+m+[ce]+[a-z]*", "h+a+j+z+l+[a-z]*", "s+m+e+j+d+[a-z]*", "(z+a+|p+o+|v+y+)s+r+a+n+[a-z]*", "s+v+i+n+[a-z]*", "m+r+c+h+[a-z]*",
            "d+a+m+n+", "c+r+a+p+", "w+t+f+", "s+t+f+u+", "m+o+r+o+n+s*", "s+t+u+p+i+d+");
    /** Words that may be an insult and may be nothing: a person looks at them. */
    private static final Pattern UNSURE_WORD = words("k+y+s+", "z+i+d+([aeiuo]+|a+k+[a-z]*)?", "h+i+t+l+e+r+[a-z]*", "n+a+c+i+s+t+[a-z]*", "c+e+r+n+o+c+h+[a-z]*", "c+e+r+n+o+u+s+[a-z]*",
            "m+o+n+g+o+l+[a-z]*", "a+u+t+i+s+t+[a-z]*", "p+o+s+t+i+z+e+n+[a-z]*", "d+o+x+[a-z]*", "z+n+a+s+i+l+n+[a-z]*");
    /** Family and what can be said about them, on text with repeated letters collapsed. */
    private static final String FAM = "(?:mam[auy]|mamk[aueyo]|mamc[ei]|mami|mamin[aueyo]|maminc[ei]|matk[aueyo]|matce|mater|mati|tat[auy]|tatk[aueyo]|tatik[a-z]{0,2}|otc[eoi]|otec|fotr[a-z]{0,2}"
            + "|babick[aueyo]|babice|ded[auy]|dedk[aueyo]|sestr[aueyoi]|segr[aueyoi]|bratr[aueyoi]?|brach[aueyo]?|rodin[aueyo]|rodic[eui]|rodicu|deti|mom|mum|momy|mother|dad|father|sister|brother|family|grandma|grandpa|parents?)";
    private static final String POSS = "(?:tvoj[a-z]*|tve|tva|tvou|tvy|tvych|tvym|tvymi|tvuj|vas[a-z]*|your|ur|yo)";
    private static final String DIRTY = "(?:[a-z]{0,4}jeb[a-z]*|mrd[a-z]*|prc[a-z]+|pich[a-z]*|suk[a-z]+|ojel[a-z]*|ojiz[a-z]*|fuck[a-z]*|fck|fuk[a-z]*|bang|banged)";
    private static final String DIRT = "(?:z?kurv[a-z]*|stetk[a-z]*|dev[ck][a-z]*|cour[a-z]*|cubk[a-z]*|prostitut[a-z]*|pic[aeouy]|kund[a-z]*|tlust[a-z]*|tlst[a-z]*|hnus[a-z]*|whore[a-z]*|slut[a-z]*|hoe|hooker|bitch[a-z]*|fat|ugly"
            + "|chcip[a-z]*|zdech[a-z]*|debil[a-z]*|idiot[a-z]*|kokot[a-z]*|curak[a-z]*|zmrd[a-z]*|kreten[a-z]*|retard[a-z]*|prase|svin[a-z]*|krav[a-z]*|hovad[a-z]*|hovn[a-z]*)";
    private static final String GAP = "(?: [a-z]+)";
    private static final Pattern FAMILY_SURE = Pattern.compile("(?:^| )(?:"
            + DIRTY + GAP + "{0,3} " + FAM + "|" + FAM + GAP + "{0,2} " + DIRTY
            + "|" + POSS + GAP + "? " + FAM + GAP + "{0,4} " + DIRT + "|" + DIRT + GAP + "{0,3} " + POSS + GAP + "? " + FAM + "|" + FAM + " ti" + GAP + "{0,3} " + DIRT
            + ")(?: |$)");
    private static final Pattern MY_OWN = Pattern.compile("(?:^| )(?:moj[a-z]*|moji|mou|my|mine)(?: |$)");
    private static final Pattern FAMILY_UNSURE = Pattern.compile("(?:^| )" + POSS + GAP + "? " + FAM + "(?: |$)");
    /** Said to someone: on text with repeated letters collapsed. "Ty vole" is how people talk here, so it is not on the list. */
    private static final String SUFFIX = "(?:|e|u|i|a|o|y|ove|ku|ka|ek|ko)";
    private static final String PERSON = "(?:debil|idiot|kreten|blbec|blbc|pitomec|pitomc|magor|imbecil|dement|trotl|tupec|tupc|hovad|hnusak|ubozak|ubozack|dobyt[e]?k|hajzl|smejd|moron|autist|mongol|chcipak|cernoch)" + SUFFIX;
    private static final String PERSON_TOO = "(?:prase|prasat|svin|mrch|krav|opic|blb|sasek|sask|klaun|stupid|loser|gay|gej|postizen[yeo]?j?)" + SUFFIX;
    private static final Pattern TO_YOU = Pattern.compile("(?:^| )(?:ty|jsi|ses|jste|seste|you|youre|you re|you are|ur)" + GAP + "{0,2} (?:" + PERSON + "|" + PERSON_TOO + ")(?: |$)");
    private static final Pattern MAYBE_TO_YOU = Pattern.compile("(?:^| )(?:si|je|sou|jsou)" + GAP + "{0,2} " + PERSON + "(?: |$)");
    private static final Pattern UNSURE_PHRASE = phrases("ty kurva", "si kurva", "jsi kurva", "ses kurva", "tvoje mama", "najdu te", "vim kde bydlis", "znam tvoji adresu", "zapalim ti", "rozbiju ti hubu",
            "umlatim te", "dostanes po hube", "zabiju te irl", "at mas raka", "kys",
            // what may be racism and may be nothing: a person reads it
            "zidi do", "cigani do", "cikani do", "romy do", "bila rasa", "black people are", "cernosi jsou", "cigani jsou", "cikani jsou", "zidi jsou", "romove jsou");
    /** Strong words someone might have disguised: a swapped or extra letter, stuck in a longer word, stars instead of letters. */
    private static final List<String> STRONG = List.of("kurvo", "kurva", "kurvy", "pica", "pico", "picus", "kokot", "curak", "zmrd", "mrdka", "chuj", "debil", "kreten", "fuck", "shit", "bitch", "cunt", "nigger", "nigga", "negr", "cigan", "buzna", "buzerant", "teplous", "retard");
    private static final List<String> FUZZY = List.of("kurvo", "kurva", "kokot", "curak", "picus", "mrdka", "retard", "nigger", "nigga", "buzerant", "kreten", "cigan", "cikan", "teplous");
    private static final List<String> INSIDE = List.of("kokot", "curak", "zmrd", "kurv", "picus", "mrdk", "nigg", "buzerant");
    private static final Set<String> NOT_SWEARING = Set.of("kokos", "kokosu", "kokosy", "kokosem", "kokosovy", "kokotek", "kurvitko");
    private static final Pattern INVISIBLE = Pattern.compile("[\\u00AD\\u034F\\u061C\\u115F\\u1160\\u17B4\\u17B5\\u180E\\u200B-\\u200F\\u202A-\\u202E\\u2060-\\u206F\\u3164\\uFEFF\\uFFA0]");
    private static final Pattern MASKED = Pattern.compile("[\\p{L}\\d]*[*#]+[\\p{L}\\d*#]*");
    private static final Map<Character, Character> LEET = Map.ofEntries(Map.entry('0', 'o'), Map.entry('1', 'i'), Map.entry('3', 'e'), Map.entry('4', 'a'), Map.entry('5', 's'), Map.entry('7', 't'), Map.entry('8', 'b'),
            Map.entry('@', 'a'), Map.entry('$', 's'), Map.entry('!', 'i'), Map.entry('€', 'e'),
            // Cyrillic letters that look like Latin ones
            Map.entry('а', 'a'), Map.entry('е', 'e'), Map.entry('о', 'o'), Map.entry('р', 'p'), Map.entry('с', 'c'), Map.entry('у', 'y'), Map.entry('х', 'x'), Map.entry('і', 'i'), Map.entry('к', 'k'), Map.entry('м', 'm'), Map.entry('т', 't'),
            Map.entry('н', 'h'), Map.entry('в', 'b'), Map.entry('ј', 'j'), Map.entry('ѕ', 's'), Map.entry('ԁ', 'd'), Map.entry('ӏ', 'l'),
            Map.entry('α', 'a'), Map.entry('ε', 'e'), Map.entry('ο', 'o'), Map.entry('ρ', 'p'), Map.entry('κ', 'k'), Map.entry('ν', 'v'), Map.entry('τ', 't'), Map.entry('υ', 'u'),
            Map.entry('ι', 'i'), Map.entry('χ', 'x'), Map.entry('η', 'n'), Map.entry('μ', 'u'), Map.entry('9', 'g'), Map.entry('6', 'g'), Map.entry('2', 'z'), Map.entry('¡', 'i'), Map.entry('£', 'l'));
    /** Commands whose text is a message (the first argument of msg & co. is the receiver). */
    private static final Set<String> MSG = Set.of("msg", "tell", "w", "m", "whisper", "pm", "napis"), TEXT = Set.of("pc", "r", "reply", "odpovez", "me", "say");

    private final RedlineCore plugin;
    private final Map<UUID, Long> lastNotice = new ConcurrentHashMap<>(), lastStrike = new ConcurrentHashMap<>(), lastReview = new ConcurrentHashMap<>();
    private static final long REVIEW_GAP = 60_000L, SWEAR_FORGET = 7L * 24 * 3600 * 1000;
    private static final int SWEARS_TO_MUTE = 3;
    private static final Set<String> YOU = Set.of("ty", "jsi", "si", "ses", "jste", "seste", "you", "ur", "youre", "vy");

    public ChatFilter(RedlineCore plugin) {
        this.plugin = plugin;
    }

    private static Pattern words(String... w) {
        return Pattern.compile("(?:" + String.join("|", w) + ")");
    }

    private static Pattern phrases(String... p) {
        List<String> l = new ArrayList<>();
        for (String s : p) l.add(Pattern.quote(collapse(s)));
        return Pattern.compile("(?:^| )(?:" + String.join("|", l) + ")(?: |$)");
    }

    // ---------------------------------------------------------------- the check

    /** Lower case, no diacritics, leetspeak to letters, everything else a space. */
    static String normalise(String s) {
        // invisible characters out, then the fancy fonts of Unicode back to plain letters
        s = INVISIBLE.matcher(s).replaceAll("");
        s = Normalizer.normalize(s, Normalizer.Form.NFKC);
        String n = Normalizer.normalize(s.toLowerCase(), Normalizer.Form.NFD).replaceAll("\\p{M}", "");
        StringBuilder b = new StringBuilder(n.length());
        for (char c : n.toCharArray()) {
            Character l = LEET.get(c);
            if (l != null) c = l;
            b.append(c >= 'a' && c <= 'z' ? c : ' ');
        }
        return b.toString().trim().replaceAll(" +", " ");
    }

    /** "kuuurvo" -> "kurvo". */
    private static String collapse(String s) {
        return s.replaceAll("([a-z])\\1+", "$1");
    }

    /** "t v o j e mama" -> "tvoje mama". */
    private static String joinRuns(String n) {
        List<String> out = new ArrayList<>();
        StringBuilder run = new StringBuilder();
        for (String t : (n + " ..").split(" ")) {
            if (t.length() == 1) {
                run.append(t);
                continue;
            }
            if (run.length() >= 3) out.add(run.toString());
            else for (char l : run.toString().toCharArray()) out.add(String.valueOf(l));
            run.setLength(0);
            if (!t.equals("..")) out.add(t);
        }
        return String.join(" ", out);
    }

    /** One letter swapped with its neighbour, or one too many. */
    private static boolean nearly(String t, String word) {
        if (t.length() == word.length()) {
            for (int i = 0; i + 1 < t.length(); i++) {
                if (t.charAt(i) != word.charAt(i)) return t.charAt(i) == word.charAt(i + 1) && t.charAt(i + 1) == word.charAt(i) && t.substring(i + 2).equals(word.substring(i + 2));
            }
            return false;
        }
        if (t.length() != word.length() + 1) return false;
        for (int i = 0; i < t.length(); i++) if ((t.substring(0, i) + t.substring(i + 1)).equals(word)) return true;
        return false;
    }

    /** Stars or hashes in place of letters that hide a strong word. */
    private static boolean maskedSwear(String text) {
        String s = Normalizer.normalize(text.toLowerCase(), Normalizer.Form.NFD).replaceAll("\\p{M}", "");
        var m = MASKED.matcher(s);
        while (m.find()) {
            String w = m.group();
            String letters = w.replaceAll("[*#]", "");
            if (letters.isEmpty() || letters.length() == w.length()) continue;
            Pattern shape = Pattern.compile(String.join("[a-z]{1,4}", w.replaceAll("[^a-z*#]", "").split("[*#]+", -1)));
            for (String strong : STRONG) if (shape.matcher(strong).matches()) return true;
        }
        return false;
    }

    /** How bad a message is. */
    public static Level check(String text) {
        return check(text, false);
    }

    /** How bad a message is; aimed = it names or answers someone, so that even mild swearing may be meant for them. */
    public static Level check(String text, boolean aimed) {
        String raw = text.toLowerCase();
        if (raw.contains("1488") || raw.contains("14/88") || raw.contains("14 88")) return Level.HATE;
        String n = normalise(text);
        if (n.isEmpty()) return Level.NONE;
        // the words, plus runs of single letters joined up ("n i g g e r")
        List<String> tokens = new ArrayList<>(List.of(n.split(" ")));
        StringBuilder run = new StringBuilder();
        for (String t : n.split(" ")) {
            if (t.length() == 1) run.append(t);
            else {
                if (run.length() > 2) tokens.add(run.toString());
                run.setLength(0);
            }
        }
        if (run.length() > 2) tokens.add(run.toString());
        String c = collapse(joinRuns(n));
        if (HATE_PHRASE.matcher(c).find()) return Level.HATE;
        Level worst = Level.NONE;
        // family: what is obviously meant as an insult, unless it is your own
        boolean family = FAMILY_SURE.matcher(c).find();
        if (family && !MY_OWN.matcher(c).find()) worst = Level.INSULT;
        if (INSULT_PHRASE.matcher(c).find() || TO_YOU.matcher(c).find()) worst = Level.INSULT;
        for (String t : tokens) {
            if (HATE.matcher(t).matches()) return Level.HATE;
            // a vulgar word on its own is swearing; aimed at someone it is an insult (below)
            if (INSULT.matcher(t).matches() || SWEAR_WORDS.matcher(t).matches()) {
                if (worst.ordinal() < Level.SWEAR.ordinal()) worst = Level.SWEAR;
            } else if (worst.ordinal() < Level.REVIEW.ordinal() && UNSURE_WORD.matcher(t).matches()) worst = Level.REVIEW;
            else if (worst == Level.NONE && MILD.matcher(t).matches()) worst = Level.MILD;
        }
        // words cut in two or three to slip through: "ku rva", "n ig ger"
        String[] cut = n.split(" ");
        for (int i = 0; i < cut.length; i++) for (int len = 2; len <= 3 && i + len <= cut.length; len++) {
            StringBuilder b = new StringBuilder();
            boolean shortPart = false;
            for (int k = i; k < i + len; k++) {
                b.append(cut[k]);
                if (cut[k].length() <= 3) shortPart = true;
            }
            String joined = collapse(b.toString());
            if (!shortPart || joined.length() < 4) continue;
            if (HATE.matcher(joined).matches()) return Level.HATE;
            if (STRONG.contains(joined) && worst.ordinal() < Level.SWEAR.ordinal()) worst = Level.SWEAR;
        }
        if (worst == Level.SWEAR && aimed) return Level.INSULT;
        // "ty kokote", "jsi zmrd", "you cunt": a vulgar word said to someone is an insult ("ty kurva" is just how people talk)
        if (worst == Level.SWEAR) {
            String[] w = c.split(" ");
            for (int i = 0; i < w.length; i++) {
                if (!YOU.contains(w[i])) continue;
                for (int k = i + 1; k <= i + 2 && k < w.length; k++)
                    if ((INSULT.matcher(w[k]).matches() || SWEAR_WORDS.matcher(w[k]).matches()) && !w[k].matches("k+u+r+v+a+")) return Level.INSULT;
            }
        }
        if (worst.ordinal() >= Level.REVIEW.ordinal()) return worst;
        // not sure: a person decides
        if (family || FAMILY_UNSURE.matcher(c).find() || UNSURE_PHRASE.matcher(c).find() || MAYBE_TO_YOU.matcher(c).find()) return Level.REVIEW;
        if (maskedSwear(text)) return Level.REVIEW;
        String[] parts = n.split(" ");
        for (int i = 0; i < parts.length; i++) {
            String t = collapse(parts[i]);
            if (NOT_SWEARING.contains(t) || MILD.matcher(parts[i]).matches()) continue;
            for (String w : FUZZY) if (nearly(t, w)) return Level.REVIEW;
            for (String w : INSIDE) if (t.length() > w.length() + 1 && t.contains(w)) return Level.REVIEW;
            // split in two: "ku rvo"
            if (i + 1 < parts.length) {
                String two = collapse(parts[i] + parts[i + 1]);
                if (two.length() >= 5 && parts[i].length() > 1 && STRONG.contains(two)) return Level.REVIEW;
            }
        }
        return aimed && worst == Level.MILD ? Level.REVIEW : worst;
    }

    // ---------------------------------------------------------------- what happens

    private boolean exempt(Player p) {
        // staff aren't checked; the muted are stopped by the mute itself (no more strikes meanwhile)
        return Rank.level(p) >= Rank.STAFF || plugin.punishments().mute(p.getUniqueId()) != null;
    }

    /** Handles a message; true = it must not be sent. */
    private boolean handle(Player p, String text, String where) {
        if (exempt(p)) return false;
        Level lv = check(text, namesSomeone(p, text));
        if (lv == Level.NONE) return false;
        if (lv == Level.REVIEW) {
            Bukkit.getScheduler().runTask(plugin, () -> review(p, text, where));
            return false;
        }
        if (lv == Level.SWEAR) {
            Bukkit.getScheduler().runTask(plugin, () -> swear(p, text, where));
            return true;
        }
        if (lv == Level.MILD) {
            long now = System.currentTimeMillis();
            Long last = lastNotice.get(p.getUniqueId());
            if (last == null || now - last > NOTICE_EVERY) {
                lastNotice.put(p.getUniqueId(), now);
                Bukkit.getScheduler().runTask(plugin, () -> {
                    if (p.isOnline()) Lang.msg(p, "automod.mild");
                });
            }
            return false;
        }
        Bukkit.getScheduler().runTask(plugin, () -> strike(p, lv, text, where));
        return true;
    }

    /** Another player online is named in the message. */
    private boolean namesSomeone(Player p, String text) {
        String t = " " + text.toLowerCase().replaceAll("[^a-z0-9_]", " ") + " ";
        for (Player o : Bukkit.getOnlinePlayers()) {
            if (o != p && o.getName().length() >= 3 && t.contains(" " + o.getName().toLowerCase() + " ")) return true;
        }
        return false;
    }

    /** Not sure: the message goes out, the player knows nothing, and the team gets a report to judge by hand. */
    private void review(Player p, String text, String where) {
        if (!p.isOnline()) return;
        long now = System.currentTimeMillis();
        Long last = lastReview.get(p.getUniqueId());
        if (last != null && now - last < REVIEW_GAP) return;
        lastReview.put(p.getUniqueId(), now);
        String shown = MiniMessage.miniMessage().escapeTags(text.length() > 180 ? text.substring(0, 180) + "…" : text);
        plugin.reports().autoMod(p, "Nejistá nadávka (" + where + "): " + shown);
    }

    /** Plain swearing: the message stays unsent, the first two times a warning, the third a mute for an hour. */
    private void swear(Player p, String text, String where) {
        if (!p.isOnline()) return;
        String shown = MiniMessage.miniMessage().escapeTags(text.length() > 120 ? text.substring(0, 120) + "…" : text);
        long now = System.currentTimeMillis();
        Long last = lastStrike.get(p.getUniqueId());
        // a burst of messages counts once
        PlayerData d = plugin.data(p);
        if (last != null && now - last < STRIKE_GAP) {
            ChatProof.add(d, ChatProof.SWEAR, where, text);
            plugin.dataStore().markDirty();
            Lang.msg(p, "automod.swear.again");
            return;
        }
        lastStrike.put(p.getUniqueId(), now);
        if (d.swearAt > 0 && now - d.swearAt > SWEAR_FORGET) {
            d.swears = 0;
            ChatProof.forget(d, ChatProof.SWEAR);
        }
        ChatProof.add(d, ChatProof.SWEAR, where, text);
        d.swears++;
        d.swearAt = now;
        plugin.dataStore().markDirty();
        int n = d.swears;
        p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_BASS, 1f, 0.6f);
        plugin.punishments().staff("staff.automod.swear", l -> new Object[]{p.getName(), where, shown, Math.min(n, SWEARS_TO_MUTE), SWEARS_TO_MUTE});
        if (n < SWEARS_TO_MUTE) {
            Lang.msg(p, "automod.swear.warn", n, SWEARS_TO_MUTE);
            plugin.punishments().showProof(p, ChatProof.of(d, ChatProof.SWEAR));
            p.showTitle(net.kyori.adventure.title.Title.title(Text.mm(Lang.t(p, "automod.swear.title")), Text.mm(Lang.t(p, "automod.swear.sub", n, SWEARS_TO_MUTE)),
                    net.kyori.adventure.title.Title.Times.times(java.time.Duration.ofMillis(200), java.time.Duration.ofSeconds(2), java.time.Duration.ofMillis(500))));
            return;
        }
        List<String> proof = ChatProof.of(d, ChatProof.SWEAR);
        d.swears = 0;
        ChatProof.forget(d, ChatProof.SWEAR);
        plugin.dataStore().markDirty();
        plugin.punishments().mute(BY, p, "key:toxicity", Punishments.Dur.H1, proof);
    }

    private void strike(Player p, Level lv, String text, String where) {
        if (!p.isOnline()) return;
        String reason = lv == Level.HATE ? "key:hate" : "key:toxicity";
        String shown = MiniMessage.miniMessage().escapeTags(text.length() > 120 ? text.substring(0, 120) + "…" : text);
        long now = System.currentTimeMillis();
        Long last = lastStrike.get(p.getUniqueId());
        // several bad messages in a row count once (the first one already blocked and punished)
        PlayerData d = plugin.data(p);
        if (last != null && now - last < STRIKE_GAP) {
            ChatProof.add(d, ChatProof.STRIKE, where, text);
            plugin.dataStore().markDirty();
            Lang.msg(p, "automod.blocked");
            plugin.punishments().staff("staff.automod.again", l -> new Object[]{p.getName(), where, shown});
            return;
        }
        lastStrike.put(p.getUniqueId(), now);
        if (d.chatStrikeAt > 0 && now - d.chatStrikeAt > FORGET) {
            d.chatStrikes = 0;
            ChatProof.forget(d, ChatProof.STRIKE);
        }
        ChatProof.add(d, ChatProof.STRIKE, where, text);
        d.chatStrikes += lv == Level.HATE ? 2 : 1;
        d.chatStrikeAt = now;
        plugin.dataStore().markDirty();
        int s = d.chatStrikes;
        Lang.msg(p, "automod.blocked");
        plugin.punishments().staff("staff.automod", l -> new Object[]{p.getName(), Lang.t(l, "automod.level." + lv.name().toLowerCase()), where, shown, s});
        p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_BASS, 1f, 0.5f);
        Punishments pun = plugin.punishments();
        // everything that is being counted, not only the last message
        List<String> proof = ChatProof.of(d, ChatProof.STRIKE);
        if (s <= 1) pun.warn(BY, p, reason, proof);
        else if (s == 2) pun.mute(BY, p, reason, Punishments.Dur.H1, proof);
        else if (s == 3) pun.mute(BY, p, reason, Punishments.Dur.D1, proof);
        else if (s == 4) pun.ban(BY, p, reason, Punishments.Dur.D1, proof);
        else if (s == 5) pun.ban(BY, p, reason, Punishments.Dur.D7, proof);
        else pun.ban(BY, p, reason, Punishments.Dur.D30, proof);
        if (s >= 1 && s < 4 && p.isOnline()) Lang.msg(p, "automod.next", s);
    }

    // ---------------------------------------------------------------- where

    /** After the input prompts (they cancel), before everything else sees the message. */
    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onChat(AsyncChatEvent e) {
        String text = PlainTextComponentSerializer.plainText().serialize(e.message());
        if (handle(e.getPlayer(), text, "chat")) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onCommand(PlayerCommandPreprocessEvent e) {
        String[] parts = e.getMessage().substring(1).split(" ", 3);
        String cmd = parts[0].toLowerCase();
        int colon = cmd.indexOf(':');
        if (colon >= 0) cmd = cmd.substring(colon + 1);
        String text;
        if (MSG.contains(cmd)) text = parts.length > 2 ? parts[2] : "";
        else if (TEXT.contains(cmd)) text = parts.length > 1 ? e.getMessage().substring(1 + parts[0].length()).trim() : "";
        else if ((cmd.equals("party") || cmd.equals("parta")) && parts.length > 2 && parts[1].equalsIgnoreCase("chat")) text = parts[2];
        else return;
        if (!text.isEmpty() && handle(e.getPlayer(), text, "/" + cmd)) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onSign(SignChangeEvent e) {
        StringBuilder b = new StringBuilder();
        for (var line : e.lines()) b.append(PlainTextComponentSerializer.plainText().serialize(line)).append(' ');
        String text = b.toString().trim();
        if (text.isEmpty()) return;
        if (handle(e.getPlayer(), text, "sign")) e.setCancelled(true);
    }
}
