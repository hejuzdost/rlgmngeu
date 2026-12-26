package eu.theredline.core;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.entity.Player;

import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Who she is: the name her player gave her (everyone near can see it, so it has to pass the same filter as the chat) and
 * her personality. The personality only changes how the AI talks, nothing she can or can't do.
 */
final class BubbleSoul {
    record Personality(String id, Material icon, String prompt) {}

    static final String DEFAULT = "excited";
    /** Her name when nobody gave her another, in either language: writing one of these gives her that name back. */
    private static final List<String> OWN_NAMES = List.of("Bublina", "Bubbles");
    static final List<Personality> PERSONALITIES = List.of(
            new Personality(DEFAULT, Material.FIREWORK_ROCKET, "over-enthusiastic, everything is the best thing that ever happened to you"),
            new Personality("sassy", Material.SPYGLASS, "sassy and cheeky, you tease the player in a friendly way and have a witty remark for everything, never mean or rude"),
            new Personality("lazy", Material.WHITE_BED, "lazy and sleepy, you yawn, grumble about having to move and would rather nap, but you still do what's asked"),
            new Personality("wise", Material.BOOK, "a calm, wise old sage, you speak in short thoughtful sentences and funny made-up proverbs"),
            new Personality("dramatic", Material.WITHER_SKELETON_SKULL, "extremely dramatic, every little thing is a tragedy or a triumph worthy of an opera"),
            new Personality("pirate", Material.OAK_BOAT, "a pirate ball, you talk like an old sea dog about treasure and storms; in Czech use a playful pirate voice too"));

    private static final int[] SLOTS = {10, 11, 12, 14, 15, 16};
    private static final long RENAME_PRICE = 500;
    private static final String RENAMED = "name:used";
    private static final Pattern VALID = Pattern.compile("[\\p{L}\\p{N}]+(?: [\\p{L}\\p{N}]+)*");
    /** Nobody's ball should look like it speaks for the server. */
    private static final Pattern RESERVED = Pattern.compile("admin|owner|moder|helper|majitel|server|rlgmng|staff|redline");

    private final RedlineCore plugin;
    private final Bubble bubble;

    BubbleSoul(RedlineCore plugin, Bubble bubble) {
        this.plugin = plugin;
        this.bubble = bubble;
    }

    String name(Player p) {
        String n = plugin.data(p).bubbleName;
        return n == null ? Lang.t(p, "bub.name.default") : n;
    }

    static Personality personality(String id) {
        for (Personality x : PERSONALITIES) if (x.id().equals(id)) return x;
        return PERSONALITIES.get(0);
    }

    String forAi(Player p) {
        PlayerData d = plugin.data(p);
        String s = "your name: " + name(p) + "; your personality: " + personality(d.bubblePersonality).prompt();
        return d.bubbleName == null ? s : s + "; your player gave you that name and you like it";
    }

    /** The price of a new name: the first one is on the house. */
    private long price(Player p) {
        // VIP+ renames for free, any time
        return Vip.tier(p) == 2 || !plugin.data(p).bubbleOwned.contains(RENAMED) ? 0 : RENAME_PRICE;
    }

    org.bukkit.inventory.ItemStack nameIcon(Player p) {
        long price = price(p);
        return Items.make(Material.NAME_TAG, Lang.t(p, "bub.menu.name.name"),
                Lang.lines(p, "bub.menu.name.lore", name(p), price == 0 ? Lang.t(p, "bub.name.free") : Lang.t(p, "bub.name.price", Text.fmt(price))));
    }

    void askName(Player p) {
        plugin.chat().ask(p, "bub.name.ask", text -> Bukkit.getScheduler().runTask(plugin, () -> rename(p, text)));
    }

    private void rename(Player p, String text) {
        if (!p.isOnline()) return;
        String name = text.trim().replaceAll("\\s+", " ");
        if (name.length() < 2 || name.length() > 16 || !VALID.matcher(name).matches()) {
            Lang.msg(p, "bub.name.format");
            return;
        }
        if (ChatFilter.check(name) != ChatFilter.Level.NONE || RESERVED.matcher(name.toLowerCase(Locale.ROOT)).find()) {
            Lang.msg(p, "bub.name.bad");
            return;
        }
        long price = price(p);
        if (price > 0 && !plugin.takeCoins(p, price)) {
            Lang.msg(p, "bub.look.poor", Text.fmt(price));
            return;
        }
        PlayerData d = plugin.data(p);
        d.bubbleName = OWN_NAMES.stream().anyMatch(name::equalsIgnoreCase) ? null : name;
        d.bubbleOwned.add(RENAMED);
        plugin.dataStore().markDirty();
        p.playSound(p.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 0.5f, 1.8f);
        bubble.renamed(p);
    }

    org.bukkit.inventory.ItemStack personalityIcon(Player p) {
        Personality now = personality(plugin.data(p).bubblePersonality);
        return Items.make(now.icon(), Lang.t(p, "bub.menu.soul.name"), Lang.lines(p, "bub.menu.soul.lore", Lang.t(p, "bub.soul." + now.id() + ".name")));
    }

    void personalityMenu(Player p) {
        Menu m = Menu.paint(p, 3, Lang.t(p, "bub.soul.title"));
        PlayerData d = plugin.data(p);
        Personality now = personality(d.bubblePersonality);
        for (int i = 0; i < PERSONALITIES.size(); i++) {
            Personality x = PERSONALITIES.get(i);
            var item = Items.make(x.icon(), "<white><bold>" + Lang.t(p, "bub.soul." + x.id() + ".name"), Lang.lines(p, "bub.soul." + x.id() + ".lore"));
            m.set(SLOTS[i], x == now ? Items.glow(item) : item, e -> {
                d.bubblePersonality = x.id().equals(DEFAULT) ? null : x.id();
                plugin.dataStore().markDirty();
                bubble.newPersonality(p);
                personalityMenu(p);
            });
        }
        m.set(22, Items.make(Material.ARROW, Lang.t(p, "word.back")), e -> bubble.settingsMenu(p));
        m.fill(Material.GRAY_STAINED_GLASS_PANE);
        p.openInventory(m.getInventory());
    }
}
