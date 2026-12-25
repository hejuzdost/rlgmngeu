package eu.theredline.core;

import org.bukkit.Material;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Map voting while players wait for a round: one vote each (VIP counts twice, VIP+ three times), changeable;
 * the map with the most votes of the players still waiting is played (ties are random), with no votes a random map other than the last one.
 */
public final class MapVote {
    private final Map<UUID, Integer> votes = new HashMap<>();
    private final Map<UUID, Integer> weight = new HashMap<>();
    /** The random map for a round nobody voted in, picked once per round (-1: not yet). */
    private int random = -1;

    /** How much one player's vote counts: 1, VIP 2, VIP+ 3. */
    public static int weightOf(Player p) {
        return 1 + Vip.tier(p);
    }

    public void vote(Player p, int map) {
        votes.put(p.getUniqueId(), map);
        weight.put(p.getUniqueId(), weightOf(p));
    }

    public void clear() {
        votes.clear();
        weight.clear();
        random = -1;
    }

    public int count(int map, Collection<UUID> voters) {
        int n = 0;
        for (UUID u : voters) if (Integer.valueOf(map).equals(votes.get(u))) n += weight.getOrDefault(u, 1);
        return n;
    }

    public Integer mine(Player p) {
        return votes.get(p.getUniqueId());
    }

    /**
     * The map to play: most votes among {@code voters}, ties random, nobody voted: a random map, never the one played
     * last ({@code fallback - 1}). That random pick holds until {@link #clear()}, so the sidebar shows the map that is played.
     */
    public int winner(int maps, int fallback, Collection<UUID> voters) {
        List<Integer> top = top(maps, voters);
        return top.isEmpty() ? randomMap(maps, fallback - 1) : top.get(ThreadLocalRandom.current().nextInt(top.size()));
    }

    /** The map that would win now (for the sidebar); ties go to the lowest number. */
    public int leader(int maps, int fallback, Collection<UUID> voters) {
        List<Integer> top = top(maps, voters);
        return top.isEmpty() ? randomMap(maps, fallback - 1) : top.get(0);
    }

    private int randomMap(int maps, int last) {
        if (maps <= 1) return 0;
        if (random < 0 || random >= maps) {
            int prev = Math.floorMod(last, maps);
            random = ThreadLocalRandom.current().nextInt(maps - 1);
            if (random >= prev) random++;
        }
        return random;
    }

    private List<Integer> top(int maps, Collection<UUID> voters) {
        int best = 0;
        List<Integer> top = new ArrayList<>();
        for (int i = 0; i < maps; i++) {
            int c = count(i, voters);
            if (c == 0 || c < best) continue;
            if (c > best) {
                best = c;
                top.clear();
            }
            top.add(i);
        }
        return top;
    }

    /** The voting menu of an arena: one button per map with its votes. */
    public static void menu(Player p, Arena a) {
        MapVote v = a.votes();
        String[] names = a.mapNames();
        if (v == null || names.length < 2) {
            Lang.msg(p, "vote.single");
            return;
        }
        Collection<UUID> voters = a.voters();
        // up to five maps every other slot, more of them in two rows
        boolean many = names.length > 5;
        Menu m = new Menu(many ? 4 : 3, Lang.t(p, "vote.title"));
        int row = (names.length + 1) / 2;
        Material[] icons = a.mapIcons();
        int start = 13 - names.length + 1;
        for (int i = 0; i < names.length; i++) {
            int map = i;
            boolean mine = Integer.valueOf(i).equals(v.mine(p));
            int c = v.count(i, voters);
            var item = Items.make(i < icons.length ? icons[i] : Material.MAP, (mine ? "<green>" : "<yellow>") + "<bold>" + names[i],
                    Lang.lines(p, mine ? "vote.lore.mine" : "vote.lore", c));
            if (c > 0) item.setAmount(Math.min(64, c));
            int slot = !many ? start + i * 2 : row <= 4 ? (i < row ? 10 : 19) + i % row * 2 : (i < row ? 10 : 19) + i % row;
            m.set(slot, mine ? Items.glow(item) : item, e -> {
                v.vote(p, map);
                Sfx.play(p, Sfx.CLICK);
                int w = weightOf(p);
                Lang.msg(p, w > 1 ? "vote.done.vip" : "vote.done", names[map], w);
                for (Player o : a.queuedPlayers()) if (o != p) Lang.msg(o, "vote.other", Disguise.shown(p), names[map], v.count(map, voters));
                menu(p, a);
            });
        }
        m.fill(Material.BLACK_STAINED_GLASS_PANE);
        p.openInventory(m.getInventory());
    }
}
