package eu.theredline.core;

import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;

import eu.theredline.core.PartyGames.Micro;

/**
 * The waiting room's menu of all the microgames of Party Games: what each one is about, and up to three votes for what
 * should be played (VIP counts twice, VIP+ three times, as with the maps). The ten games of a round start with the voted ones.
 */
final class PartyVote {
    static final int VOTES = 3;

    /** The pages of the menu, at most twelve games each: every game is on exactly one. */
    private enum Page {
        LAST(Material.FEATHER, MenuPaint.BLUE, "VYDRŽ", "SURVIVE", Micro.SPLEEF, Micro.DECAY, Micro.THINICE, Micro.LAVA, Micro.SWING, Micro.WAVE, Micro.WIND,
                Micro.COLORS, Micro.SNAKE, Micro.ANVILS, Micro.FIRE, Micro.LASERS),
        FIGHT(Material.IRON_SWORD, MenuPaint.RED, "BOJ", "FIGHT", Micro.SUMO, Micro.BOXING, Micro.TNT, Micro.SNOWBALLS, Micro.DODGE, Micro.HUNTER, Micro.INFECTION,
                Micro.FLAG, Micro.HILL, Micro.FOOTBALL, Micro.TUG, Micro.ARCHERY),
        COLLECT(Material.DIAMOND, MenuPaint.GOLD, "SBÍREJ", "COLLECT", Micro.ANIMALS, Micro.MOLES, Micro.DIAMONDS, Micro.EGGS, Micro.MAZE, Micro.MINING, Micro.STARS,
                Micro.HOARD, Micro.FISHING, Micro.PAINT, Micro.SHAFT),
        SKILL(Material.GOLDEN_BOOTS, MenuPaint.PURPLE, "ŠIKOVNOST", "SKILL", Micro.RACE, Micro.TOWER, Micro.ROAD, Micro.DIVE, Micro.SUGAR, Micro.SIMON, Micro.SUMS,
                Micro.BLOCKS, Micro.MEMORY, Micro.BLIND, Micro.ORDERS);

        final Material icon;
        final int colour;
        final String cs, en;
        final List<Micro> games;

        Page(Material icon, int colour, String cs, String en, Micro... games) {
            this.icon = icon;
            this.colour = colour;
            this.cs = cs;
            this.en = en;
            this.games = List.of(games);
        }
    }

    /** Names too long for a button. */
    private static final Map<Micro, String[]> SHORT = Map.of(Micro.SUGAR, new String[]{"CUKR,|KÁVA...", "RED LIGHT|GREEN L."}, Micro.MEMORY, new String[]{"PAMATUJ|OBRÁZEK", "PICTURE"},
            Micro.MOLES, new String[]{"KRTCI", "MOLES"});

    private final PartyGames g;
    private final Map<UUID, Set<Micro>> votes = new HashMap<>();
    private final Map<UUID, Integer> weight = new HashMap<>();

    PartyVote(PartyGames g) {
        this.g = g;
    }

    void forget(UUID u) {
        votes.remove(u);
        weight.remove(u);
    }

    private Set<Micro> mine(UUID u) {
        return votes.getOrDefault(u, Set.of());
    }

    int count(Micro m, Collection<UUID> voters) {
        int n = 0;
        for (UUID u : voters) if (mine(u).contains(m)) n += weight.getOrDefault(u, 1);
        return n;
    }

    /** What these players voted for, the most wanted first (the same number of votes: at random). */
    List<Micro> wanted(Collection<UUID> voters, Random rnd) {
        List<Micro> l = top(voters);
        Collections.shuffle(l, rnd);
        l.sort((a, b) -> count(b, voters) - count(a, voters));
        return l;
    }

    private List<Micro> top(Collection<UUID> voters) {
        List<Micro> l = new ArrayList<>();
        for (Micro m : Micro.values()) if (count(m, voters) > 0) l.add(m);
        l.sort((a, b) -> count(b, voters) - count(a, voters));
        return l;
    }

    /** One vote given or taken back; false: all of them are given already. */
    boolean toggle(UUID u, int counts, Micro m) {
        Set<Micro> my = votes.computeIfAbsent(u, k -> new LinkedHashSet<>());
        if (my.remove(m)) return true;
        if (my.size() >= VOTES) return false;
        weight.put(u, counts);
        return my.add(m);
    }

    /** The item in the hand of who waits. */
    ItemStack item(Player p) {
        return PackIcons.model(Items.make(Material.FILLED_MAP, Lang.t(p, "pg.vote.item"), Lang.lines(p, "pg.vote.item.lore", VOTES - mine(p.getUniqueId()).size(), VOTES)), "gl_vote");
    }

    void menu(Player p) {
        menu(p, Page.LAST);
    }

    private void menu(Player p, Page page) {
        UUID u = p.getUniqueId();
        Collection<UUID> voters = g.voters();
        Set<Micro> my = mine(u);
        // painted, the row with the names of the pages comes on its own
        boolean painted = Menu.backgrounds() && RedlineCore.get().pack().hasPack(p);
        Menu m = Menu.paint(p, painted ? 5 : 6, Lang.t(p, "pg.vote.title")).accent(page.colour);
        for (int i = 0; i < page.games.size(); i++) {
            Micro x = page.games.get(i);
            int c = count(x, voters);
            boolean chosen = my.contains(x);
            ItemStack it = Items.make(x.icon, (chosen ? "<green>" : "<gold>") + "<bold>" + Lang.t(p, x.key()), about(p, x, c, chosen, my.size()));
            it.setAmount(Math.max(1, Math.min(64, c)));
            m.button(i / 3 * 9 + i % 3 * 3, 3, chosen ? MenuPaint.GREEN : page.colour, chosen ? Items.glow(it) : it, SHORT.containsKey(x) ? SHORT.get(x)[0] : null, SHORT.containsKey(x) ? SHORT.get(x)[1] : null, e -> click(p, page, x));
        }
        ItemStack votesLeft = Items.make(Material.PAPER, Lang.t(p, "pg.vote.mine", my.size(), VOTES), names(p, my, "pg.vote.mine.lore"));
        m.button(36, 3, my.isEmpty() ? MenuPaint.GREY : MenuPaint.GREEN, votesLeft, "HLASY|~" + my.size() + " ze " + VOTES, "VOTES|~" + my.size() + " of " + VOTES, e -> {
            if (!g.inQueue(p) || my.isEmpty()) return;
            forget(u);
            changed(p, page);
        });
        List<Micro> top = top(voters);
        String first = top.isEmpty() ? "" : Lang.t(p, top.get(0).key());
        ItemStack leads = Items.make(Material.GOLD_INGOT, Lang.t(p, "pg.vote.top"), names(p, top, "pg.vote.top.lore"));
        m.button(39, 6, MenuPaint.GREY, leads, top.isEmpty() ? "NAJEĎ NA MINIHRU|~a uvidíš pravidla" : "NEJVÍC HLASŮ|~" + first, top.isEmpty() ? "POINT AT A GAME|~to see its rules" : "MOST VOTES|~" + first, e -> {});
        for (Page o : Page.values()) m.foot(45 + o.ordinal() * 2, o == page, Items.make(o.icon, "<white><bold>" + (Lang.of(p) == Lang.Language.EN ? o.en : o.cs)), o.cs, o.en, e -> menu(p, o));
        p.openInventory(m.getInventory());
    }

    /** What the game is about, how it is won, and what a click does. */
    private List<String> about(Player p, Micro x, int count, boolean chosen, int given) {
        List<String> l = new ArrayList<>(wrap(Lang.t(p, x.key() + ".how")));
        l.add("");
        l.add(Lang.t(p, x.elimination ? "pg.vote.last" : "pg.vote.points", x.seconds));
        if (x.players > PartyGames.MIN) l.add(Lang.t(p, "pg.vote.players", x.players));
        l.add(Lang.t(p, "pg.vote.count", count));
        l.add(Lang.t(p, chosen ? "pg.vote.back" : given >= VOTES ? "pg.vote.full" : "pg.vote.click"));
        return l;
    }

    /** Grey lines of at most 38 letters. */
    private static List<String> wrap(String s) {
        List<String> out = new ArrayList<>();
        String line = "";
        for (String w : s.split(" ")) {
            if (!line.isEmpty() && line.length() + w.length() > 38) {
                out.add("<gray>" + line);
                line = "";
            }
            line += line.isEmpty() ? w : " " + w;
        }
        out.add("<gray>" + line);
        return out;
    }

    private static List<String> names(Player p, Collection<Micro> games, String hint) {
        List<String> l = new ArrayList<>();
        for (Micro x : games) {
            if (l.size() >= PartyGames.ROUNDS) break;
            l.add("<white>" + Lang.t(p, x.key()));
        }
        if (!l.isEmpty()) l.add("");
        l.addAll(Lang.lines(p, hint));
        return l;
    }

    private void click(Player p, Page page, Micro x) {
        if (!g.inQueue(p)) {
            p.closeInventory();
            return;
        }
        if (!toggle(p.getUniqueId(), MapVote.weightOf(p), x)) {
            Sfx.play(p, Sfx.ERROR);
            Lang.msg(p, "pg.vote.nomore", VOTES);
            return;
        }
        Sfx.play(p, Sfx.CLICK);
        changed(p, page);
    }

    private void changed(Player p, Page page) {
        p.getInventory().setItem(PartyGames.VOTE_SLOT, Items.tag(item(p), "pg_vote"));
        menu(p, page);
    }
}
