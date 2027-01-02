package eu.theredline.core;

import eu.theredline.core.Lang.Language;
import net.kyori.adventure.text.minimessage.MiniMessage;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;

/**
 * The messages the chat moderation stopped, kept with the player, so that every warning, mute and ban it gives says what for.
 * Stored in players.yml as "time|kind|where|text". The ones a counter still counts are STRIKE or SWEAR; once that counter
 * starts again they turn OLD and only stay in the player's profile.
 */
final class ChatProof {
    static final String STRIKE = "strike", SWEAR = "swear";
    private static final String OLD = "old";
    private static final int KEPT = 20, SHOWN = 6, LONGEST = 120;

    private ChatProof() {}

    static void add(PlayerData d, String kind, String where, String text) {
        String t = text.replace('\n', ' ').trim();
        d.chatProof.add(System.currentTimeMillis() + "|" + kind + "|" + where + "|" + (t.length() > LONGEST ? t.substring(0, LONGEST) + "…" : t));
        while (d.chatProof.size() > KEPT) d.chatProof.remove(0);
    }

    /** What the next punishment of this kind is for. */
    static List<String> of(PlayerData d, String kind) {
        return d.chatProof.stream().filter(s -> kind.equals(part(s, 1))).toList();
    }

    /** The counter starts again. */
    static void forget(PlayerData d, String kind) {
        d.chatProof.replaceAll(s -> kind.equals(part(s, 1)) ? part(s, 0) + "|" + OLD + "|" + part(s, 2) + "|" + part(s, 3) : s);
    }

    private static String part(String raw, int i) {
        String[] p = raw.split("\\|", 4);
        return i < p.length ? p[i] : "";
    }

    /** Ready to send: the newest few, the oldest of them first, each with its time and place. */
    static List<String> lines(Language l, List<String> proof) {
        List<String> out = new ArrayList<>();
        int from = Math.max(0, proof.size() - SHOWN);
        if (from > 0) out.add(Lang.t(l, "automod.proof.more", from));
        for (String raw : proof.subList(from, proof.size())) {
            String when;
            try {
                when = new SimpleDateFormat("d.M. HH:mm").format(new Date(Long.parseLong(part(raw, 0))));
            } catch (NumberFormatException ex) {
                when = "?";
            }
            String where = part(raw, 2);
            // the text goes in last, so that nothing written in it can be taken for a placeholder
            out.add(Lang.t(l, "automod.proof.line", when, where.equals("sign") ? Lang.t(l, "automod.proof.sign") : where,
                    MiniMessage.miniMessage().escapeTags(part(raw, 3))));
        }
        return out;
    }

    /** "For this message:" or "For these messages:", and the messages under it; empty when there are none. */
    static List<String> withTitle(Language l, List<String> proof) {
        if (proof.isEmpty()) return List.of();
        List<String> out = new ArrayList<>();
        out.add(Lang.t(l, proof.size() == 1 ? "automod.proof.one" : "automod.proof.many"));
        out.addAll(lines(l, proof));
        return out;
    }
}
