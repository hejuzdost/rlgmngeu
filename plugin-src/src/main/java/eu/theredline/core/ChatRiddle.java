package eu.theredline.core;

import io.papermc.paper.event.player.AsyncChatEvent;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Random;

/**
 * A word with its letters mixed up, now and then, for everyone in the lobby, survival and skyblock: whoever writes it
 * first gets the coins, and everybody sees who it was, from which world and how fast. Each player gets the word in
 * their own language and either language counts.
 */
public final class ChatRiddle implements Listener {
    private static final long PRIZE = 150;
    private static final int ANSWER_SECONDS = 60;
    /** Czech and English. */
    private static final String[][] WORDS = {
            {"diamant", "diamond"}, {"krumpáč", "pickaxe"}, {"lopata", "shovel"}, {"sekera", "axe"}, {"truhla", "chest"},
            {"pochodeň", "torch"}, {"postel", "bed"}, {"vesnice", "village"}, {"zombie", "zombie"}, {"kostlivec", "skeleton"},
            {"pavouk", "spider"}, {"slepice", "chicken"}, {"králík", "rabbit"}, {"ovečka", "sheep"}, {"prase", "pig"},
            {"smaragd", "emerald"}, {"redstone", "redstone"}, {"obsidián", "obsidian"}, {"portál", "portal"}, {"netherit", "netherite"},
            {"lektvar", "potion"}, {"kouzelný", "enchanted"}, {"dynamit", "dynamite"}, {"kovadlina", "anvil"}, {"pec", "furnace"},
            {"stůl", "table"}, {"židle", "chair"}, {"okno", "window"}, {"dveře", "door"}, {"žebřík", "ladder"},
            {"skyblock", "skyblock"}, {"bedwars", "bedwars"}, {"parkour", "parkour"}, {"turnaj", "tournament"},
            {"továrna", "factory"}, {"meteorit", "meteorite"}, {"nákladák", "truck"},
            {"hrad", "castle"}, {"věž", "tower"}, {"most", "bridge"}, {"ostrov", "island"}, {"oceán", "ocean"},
            {"poušť", "desert"}, {"džungle", "jungle"}, {"hora", "mountain"}, {"jeskyně", "cave"}, {"sopka", "volcano"},
            {"blesk", "lightning"}, {"bouřka", "storm"}, {"sluníčko", "sunshine"}, {"měsíc", "moon"}, {"hvězda", "star"},
            {"jablko", "apple"}, {"mrkev", "carrot"}, {"brambora", "potato"}, {"chleba", "bread"}, {"pšenice", "wheat"},
            {"rybaření", "fishing"}, {"udice", "fishingrod"}, {"lovec", "hunter"}, {"bojovník", "warrior"}, {"kouzelník", "wizard"},
            {"poklad", "treasure"}, {"mince", "coins"}, {"koruna", "crown"}, {"meč", "sword"}, {"štít", "shield"},
    };

    private final RedlineCore plugin;
    private final Random rnd = new Random();
    private volatile String[] current;
    private volatile String answerCs, answerEn;
    private long askedAt;
    private int minutesLeft, secondsLeft;

    public ChatRiddle(RedlineCore plugin) {
        this.plugin = plugin;
    }

    public void start() {
        plugin.getConfig().addDefault("riddle.enabled", true);
        plugin.getConfig().addDefault("riddle.every-minutes", 8);
        plugin.getConfig().addDefault("riddle.min-players", 2);
        minutesLeft = every();
        Bukkit.getScheduler().runTaskTimer(plugin, this::second, 20L, 20L);
    }

    private int every() {
        return Math.max(1, plugin.getConfig().getInt("riddle.every-minutes", 8));
    }

    /** The hub, Survival and Skyblock: not the game lobby (players there wait for a game, the riddles only got in the way). */
    private boolean counts(Player p) {
        World w = p.getWorld();
        if (plugin.lobby().isLobby(w)) return !plugin.gameLobby().inside(p.getLocation());
        return plugin.survival().isSurvival(w) || plugin.skyblock().isSkyblock(w);
    }

    private List<Player> audience() {
        List<Player> l = new ArrayList<>();
        for (Player p : Bukkit.getOnlinePlayers()) if (counts(p)) l.add(p);
        return l;
    }

    private int ticker;

    private void second() {
        if (current != null) {
            if (--secondsLeft > 0) return;
            String[] word = current;
            clear();
            for (Player p : audience()) Lang.msg(p, "riddle.timeout", word[Lang.of(p) == Lang.Language.CS ? 0 : 1]);
            return;
        }
        if (++ticker < 60) return;
        ticker = 0;
        if (--minutesLeft > 0) return;
        minutesLeft = every();
        if (plugin.getConfig().getBoolean("riddle.enabled", true) && audience().size() >= plugin.getConfig().getInt("riddle.min-players", 2)) ask();
    }

    /** A new riddle now. False when one is running. */
    public boolean ask() {
        if (current != null) return false;
        String[] word = WORDS[rnd.nextInt(WORDS.length)];
        String mixedCs = mixed(word[0]), mixedEn = mixed(word[1]);
        answerCs = plain(word[0]);
        answerEn = plain(word[1]);
        askedAt = System.currentTimeMillis();
        secondsLeft = ANSWER_SECONDS;
        current = word;
        for (Player p : audience()) {
            Lang.msg(p, "riddle.ask", Lang.of(p) == Lang.Language.CS ? mixedCs : mixedEn, PRIZE);
            p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_CHIME, 0.7f, 1.4f);
        }
        return true;
    }

    private void clear() {
        current = null;
        answerCs = answerEn = null;
    }

    /** The letters in another order, always different from the word itself. */
    private String mixed(String word) {
        List<String> letters = new ArrayList<>();
        word.codePoints().forEach(c -> letters.add(new String(Character.toChars(c))));
        String out = word;
        for (int i = 0; i < 20 && out.equals(word); i++) {
            Collections.shuffle(letters, rnd);
            out = String.join("", letters);
        }
        return out.toUpperCase(Locale.ROOT);
    }

    /** Lower case without accents: "pochoden" counts for "pochodeň". */
    static String plain(String s) {
        return Normalizer.normalize(s.trim().toLowerCase(Locale.ROOT), Normalizer.Form.NFD).replaceAll("\\p{M}", "");
    }

    /** Not what was typed into a prompt (Chat, registered before this, has taken it by now). */
    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onChat(AsyncChatEvent e) {
        String cs = answerCs, en = answerEn;
        if (cs == null) return;
        Player p = e.getPlayer();
        String said = plain(PlainTextComponentSerializer.plainText().serialize(e.message()));
        if (!said.equals(cs) && !said.equals(en)) return;
        // a muted player's answer is like any other message of theirs: it goes nowhere
        if (!counts(p) || plugin.punishments().mute(p.getUniqueId()) != null) return;
        // the answer doesn't give itself away in the chat
        e.setCancelled(true);
        Bukkit.getScheduler().runTask(plugin, () -> win(p, cs));
    }

    /** On the main thread, so that of two answers in one moment only the first wins. */
    private void win(Player p, String expected) {
        String[] word = current;
        if (word == null || !expected.equals(answerCs) || !p.isOnline() || !counts(p)) return;
        String seconds = String.format(Locale.ROOT, "%.1f", (System.currentTimeMillis() - askedAt) / 1000.0);
        clear();
        String where = plugin.lobby().isLobby(p.getWorld()) ? "Lobby" : plugin.survival().isBubble(p.getWorld()) ? null : plugin.survival().isSurvival(p.getWorld()) ? "Survival" : "Skyblock";
        plugin.addCoins(p, PRIZE, Lang.t(p, "riddle.reason"));
        Sfx.play(p, Sfx.LEVELUP, 0.8f, 1.4f);
        for (Player o : audience()) Lang.msg(o, "riddle.won", Disguise.shown(p), word[Lang.of(o) == Lang.Language.CS ? 0 : 1], seconds, where != null ? where : Lang.t(o, "bub.surv.plain"), PRIZE);
    }
}
