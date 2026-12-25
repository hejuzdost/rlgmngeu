package eu.theredline.core;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;

import java.io.File;
import java.io.IOException;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * VIP and VIP+ perks. Tier 1 = VIP, tier 2 = VIP+ (YouTubers, streamers, builders and staff get the
 * VIP+ perks too). Other classes ask {@link #tier}; this class handles /vip, /fly in the lobby,
 * the weekly reward, chat colours, the join effect and the reserved slots on a full server.
 *
 * <pre>
 *                         player   VIP     VIP+
 * coins from games          -      +25 %   +50 %
 * daily login bonus         x1     x1.5    x2
 * weekly reward (/vip)      -      500     1500
 * crate price               -      -10 %   -20 %
 * gadget cooldown           -      -25 %   -50 %
 * homes / market / claims   2/5/+0 4/8/+2500 6/12/+5000
 * /fly in the lobby         -      yes     yes
 * chat colours (&a, &l..)   -      colours colours + bold/italic/underline
 * join a full server        -      yes     yes
 * join effect in the lobby  -      -       yes
 * </pre>
 */
public final class Vip implements Listener {
    /** Coins and XP from every minigame: VIP x1.5, VIP+ x2. */
    public static final double[] MULTIPLIER = {1, 1.5, 2};
    public static final double[] DAILY_MULT = {1, 1.5, 2}, CRATE_DISCOUNT = {0, 0.10, 0.20}, GADGET_MULT = {1, 0.75, 0.5};
    public static final int[] WEEKLY = {0, 500, 1500};
    /** Kits and role passes: VIP -25 %, VIP+ -50 %. */
    public static final double[] SHOP_DISCOUNT = {0, 0.25, 0.5};
    /** VIPs are picked first when more players wait than a round takes (stable: same tier keeps queue order). */
    public static final java.util.Comparator<Player> QUEUE = java.util.Comparator.comparingInt(p -> -tier(p));
    private static final long WEEK_MS = 7L * 24 * 3600 * 1000;

    private final RedlineCore plugin;
    private final File file;
    private final YamlConfiguration weekly;
    private final Set<UUID> flying = new HashSet<>();

    public Vip(RedlineCore plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "vip.yml");
        this.weekly = YamlConfiguration.loadConfiguration(file);
        for (String s : weekly.getStringList("lobby-fly")) flying.add(UUID.fromString(s));
        this.webShop = new ShopDelivery(plugin);
    }

    /** Coins and boosts from the web shop (rlshop, run by Tebex). */
    private final ShopDelivery webShop;

    /** 0 = no perks, 1 = VIP, 2 = VIP+. */
    /** Cosmetics every VIP+ can wear while it lasts (anyone can still win them in crates for good). */
    static final Set<String> PLUS_COSMETICS = Set.of("golden_crown", "wings_phoenix", "wa_redline", "ws_melody");
    /** Free regular crates a month: nothing, VIP, VIP+. */
    private static final int[] FREE_CRATES = {0, 1, 3};

    /** Owns the cosmetic, or may wear it as VIP+. */
    public static boolean owns(Player p, PlayerData d, String id) {
        return d.owned.contains(id) || PLUS_COSMETICS.contains(id) && tier(p) == 2;
    }

    public static int tier(Player p) {
        return tier(Rank.of(p), p.isOp());
    }

    /** The tier of a player who may be offline (their saved rank and timed VIP). */
    public static int tier(PlayerData d) {
        Rank r = Rank.of(d.rank);
        return tier(r == Rank.DEFAULT ? Rank.timedVip(d) : r, false);
    }

    // ---------------------------------------------------------------- name colour

    /** The colours: the first six for VIP, all twelve for VIP+. */
    static final String[] COLORS = {"green", "aqua", "yellow", "light_purple", "gold", "white", "red", "blue", "dark_aqua", "dark_green", "dark_purple", "dark_red"};
    static final Material[] COLOR_ICONS = {Material.LIME_DYE, Material.LIGHT_BLUE_DYE, Material.YELLOW_DYE, Material.PINK_DYE, Material.ORANGE_DYE, Material.WHITE_DYE,
            Material.RED_DYE, Material.BLUE_DYE, Material.CYAN_DYE, Material.GREEN_DYE, Material.PURPLE_DYE, Material.BROWN_DYE};

    /** The colour this player's name has (null = the rank's own): only while they still have the VIP it needs. */
    public static net.kyori.adventure.text.format.NamedTextColor nameColor(Player p) {
        PlayerData d = RedlineCore.get().data(p);
        if (d.nameColor == null || RedlineCore.get().disguise().nicked(p)) return null;
        int i = java.util.Arrays.asList(COLORS).indexOf(d.nameColor);
        if (i < 0 || tier(p) < (i < 6 ? 1 : 2)) return null;
        return net.kyori.adventure.text.format.NamedTextColor.NAMES.value(d.nameColor);
    }

    /** /barva: the name colour in tab, over the head and in chat. */
    public void colorMenu(Player p) {
        int t = tier(p);
        Menu m = Menu.themed(PackArt.Theme.CRATE, 4, Lang.t(p, "vip.color.title"));
        PlayerData d = plugin.data(p);
        int[] slots = {10, 11, 12, 13, 14, 15, 19, 20, 21, 22, 23, 24};
        for (int i = 0; i < COLORS.length; i++) {
            String c = COLORS[i];
            int need = i < 6 ? 1 : 2;
            boolean chosen = c.equals(d.nameColor), allowed = t >= need;
            org.bukkit.inventory.ItemStack it = Items.make(COLOR_ICONS[i], "<" + c + "><bold>" + p.getName(),
                    Lang.lines(p, chosen ? "vip.color.chosen" : allowed ? "vip.color.pick" : need == 2 ? "vip.color.plus" : "vip.color.vip"));
            m.set(slots[i] + (i >= 6 ? 0 : 0), chosen ? Items.glow(it) : it, e -> {
                if (!allowed) {
                    Sfx.play(p, Sfx.ERROR, 0.7f, 1f);
                    Lang.msg(p, need == 2 ? "vip.need.plus" : "vip.need", Lang.t(p, "vip.color.name"));
                    return;
                }
                d.nameColor = c;
                plugin.dataStore().markDirty();
                plugin.names().refreshTarget(p);
                Sfx.play(p, Sfx.CLICK, 0.7f, 1.3f);
                colorMenu(p);
            });
        }
        m.set(16, Items.make(Material.BARRIER, Lang.t(p, "vip.color.reset"), Lang.lines(p, "vip.color.reset.lore")), e -> {
            d.nameColor = null;
            plugin.dataStore().markDirty();
            plugin.names().refreshTarget(p);
            colorMenu(p);
        });
        m.set(31, Items.make(Material.ARROW, Lang.t(p, "word.back")), e -> overview(p));
        m.fill(Material.BLACK_STAINED_GLASS_PANE);
        p.openInventory(m.getInventory());
    }

    static int tier(Rank r, boolean op) {
        if (op || r.level >= Rank.BUILDER.level) return 2;
        return switch (r) {
            case VIP -> 1;
            case VIP_PLUS, YOUTUBER, STREAMER -> 2;
            default -> 0;
        };
    }

    public static double multiplier(Player p) {
        return MULTIPLIER[tier(p)];
    }

    public static int cratePrice(Player p, int price) {
        return (int) Math.round(price * (1 - CRATE_DISCOUNT[tier(p)]));
    }

    public static long discount(Player p, long price) {
        return Math.round(price * (1 - SHOP_DISCOUNT[tier(p)]));
    }

    /** Daily coin limits of the endless activities (jump run, fishing, skyblock, factory): +50 % / +100 %. */
    public static long cap(Player p, long cap) {
        return Math.round(cap * (1 + 0.5 * tier(p)));
    }

    /** How many full-size game rewards a day: +50 % / +100 %. */
    public static int fullPerDay(Player p, int n) {
        return (int) Math.round(n * (1 + 0.5 * tier(p)));
    }

    public static long gadgetCooldown(Player p, long ms) {
        return Math.round(ms * GADGET_MULT[tier(p)]);
    }

    public static int dailyBonus(Player p, int coins) {
        return (int) Math.round(coins * DAILY_MULT[tier(p)]);
    }

    private void save() {
        List<String> f = flying.stream().map(UUID::toString).toList();
        weekly.set("lobby-fly", f);
        try {
            weekly.save(file);
        } catch (IOException e) {
            plugin.getLogger().warning("Could not save vip.yml: " + e.getMessage());
        }
    }

    // ---------------------------------------------------------------- /vip

    public void command(Player p, String[] args) {
        if (args.length > 0 && args[0].equalsIgnoreCase("claim")) {
            claim(p);
            return;
        }
        if (args.length > 0 && args[0].equalsIgnoreCase("callback")) {
            showCallbacks(p);
            return;
        }
        if (args.length > 0 && (args[0].equalsIgnoreCase("zprava") || args[0].equalsIgnoreCase("message"))) {
            joinMessage(p, String.join(" ", java.util.Arrays.copyOfRange(args, 1, args.length)).trim());
            return;
        }
        overview(p);
    }

    /** "@key" is a language key, anything else is shown as it is (numbers, names of games). */
    private static String text(Player p, String s) {
        return s.startsWith("@") ? Lang.t(p, s.substring(1)) : s;
    }

    /** One perk: language key (vip.perk.KEY), icon, what VIP and VIP+ get. */
    private record Perk(String key, Material icon, String vip, String plus) {}

    /** A minigame or mode in the VIP menu and its perks. */
    private record Game(String name, Material icon, List<Perk> perks) {}

    private static final Perk COINS = new Perk("coins", Material.SUNFLOWER, "1,5×", "2×"),
            REWARDS = new Perk("rewards", Material.GOLD_INGOT, "+50 %", "+100 %"),
            PRIORITY = new Perk("priority", Material.IRON_DOOR, "✔", "@vip.value.beforevip"),
            VOTES = new Perk("votes", Material.FILLED_MAP, "2×", "3×"),
            STYLES = new Perk("styles", Material.BLUE_ICE, "3", "6");

    private static List<Game> games() {
        return List.of(
                new Game("@menu.vip.bubble", Material.HEART_OF_THE_SEA, List.of(COINS, new Perk("aimsg", Material.WRITABLE_BOOK, "100", "200"),
                        new Perk("bubskin", Material.RAW_GOLD_BLOCK, "✘", "✔"), new Perk("rename", Material.NAME_TAG, "✘", "✔"))),
                new Game("<dark_red><bold>Katastrofy", Material.TNT, List.of(COINS, REWARDS,
                        new Perk("disleap", Material.FEATHER, "✔", "✔"), new Perk("disballoon", Material.RED_DYE, "✘", "✔"))),
                new Game("<red><bold>Redline Factory", Material.REDSTONE_BLOCK, List.of(COINS, new Perk("idlecap", Material.CLOCK, "450", "600"))),
                new Game("<yellow><bold>BedWars", Material.RED_BED, List.of(COINS, REWARDS, PRIORITY, VOTES,
                        new Perk("teamwish", Material.WHITE_WOOL, "✔", "@vip.value.beforevip"))),
                new Game("<red><bold>Murder Mystery", Material.IRON_SWORD, List.of(COINS, REWARDS, PRIORITY, VOTES,
                        new Perk("pass", Material.NAME_TAG, "-25 %", "-50 %"))),
                new Game("<light_purple><bold>Pillars", Material.BEDROCK, List.of(COINS, REWARDS, PRIORITY, VOTES,
                        new Perk("plmod", Material.NETHER_STAR, "✔", "✔"))),
                new Game("<light_purple><bold>Build Battle", Material.BRICKS, List.of(COINS, REWARDS, PRIORITY, STYLES)),
                new Game("<aqua><bold>Speed Builders", Material.SEA_LANTERN, List.of(COINS, REWARDS, PRIORITY, STYLES)),
                new Game("<gradient:#ff5fd2:#ffd36a><bold>Party Games", Material.FIREWORK_ROCKET, List.of(COINS, REWARDS, PRIORITY)),
                new Game("<aqua><bold>Find the Spy", Material.SPYGLASS, List.of(COINS, REWARDS, PRIORITY)),
                new Game("<gradient:#ff5fd2:#5fd2ff><bold>Block Party", Material.MUSIC_DISC_CAT, List.of(COINS, REWARDS)),
                new Game("<gold><bold>Duels", Material.DIAMOND_SWORD, List.of(COINS, REWARDS)),
                new Game("<green><bold>Parkour", Material.LIGHT_WEIGHTED_PRESSURE_PLATE, List.of(COINS, REWARDS,
                        new Perk("jumprun", Material.GOLD_BLOCK, "225", "300"))),
                new Game("@menu.fishing.name", Material.FISHING_ROD, List.of(COINS, new Perk("fishcap", Material.COD, "900", "1200"))),
                new Game("<green><bold>Survival", Material.GRASS_BLOCK, List.of(COINS, new Perk("homes", Material.RED_BED, "4", "6"),
                        new Perk("market", Material.EMERALD, "8", "12"), new Perk("claims", Material.GOLDEN_SHOVEL, "+2500", "+5000"))),
                new Game("<aqua><bold>Skyblock", Material.OAK_SAPLING, List.of(COINS, new Perk("idlecap", Material.CLOCK, "450", "600"))));
    }

    /** Perks that count everywhere (lobby, chat, crates...). */
    private List<Perk> everywhere(Player p) {
        return List.of(COINS, new Perk("daily", Material.CLOCK, "1,5×", "2×"), new Perk("weekly", Material.CHEST, "500", "1500"),
                new Perk("crates", Material.ENDER_CHEST, "-10 %", "-20 %"), new Perk("gadgets", Material.BLAZE_ROD, "-25 %", "-50 %"),
                new Perk("fly", Material.FEATHER, "✔", "✔"), new Perk("rerolls", Material.BOOK, "2", "3"), new Perk("skin", Material.PLAYER_HEAD, "✔", "✔"), new Perk("chat", Material.NAME_TAG, Lang.t(p, "vip.chat.vip"), Lang.t(p, "vip.chat.plus")),
                new Perk("full", Material.OAK_DOOR, "✔", "✔"), new Perk("join", Material.FIREWORK_ROCKET, "✘", "✔"),
                new Perk("badge", Material.NETHER_STAR, "<green>VIP", "<gold>VIP+"),
                new Perk("freecrates", Material.ENDER_CHEST, "1", "3"), new Perk("pluscosmetics", Material.GOLDEN_HELMET, "✘", "4"),
                new Perk("gradient", Material.ORANGE_DYE, "✘", "✔"), new Perk("joinmsg", Material.OAK_SIGN, "✘", "✔"),
                new Perk("party", Material.CAKE, "8", "12"));
    }

    private static org.bukkit.inventory.ItemStack perkItem(Player p, Perk k) {
        return Items.make(k.icon(), "<white>" + Lang.t(p, "vip.perk." + k.key()),
                List.of(Lang.t(p, "vip.perk." + k.key() + ".lore"), "", "<green>VIP<dark_gray>: <white>" + text(p, k.vip()), "<gold>VIP+<dark_gray>: <white>" + text(p, k.plus())));
    }

    /** /vip: your status, the perks everywhere, one button per minigame, the weekly reward and how to buy. */
    public void menu(Player p) {
        int t = tier(p);
        Menu m = Menu.themed(PackArt.Theme.CRATE, 6, Lang.t(p, "vip.title")).icons();
        m.set(4, Items.make(t == 2 ? Material.GOLD_INGOT : t == 1 ? Material.EMERALD : Material.IRON_INGOT,
                Lang.t(p, "vip.you", t == 0 ? Lang.t(p, "vip.none") : Rank.of(p).tag), Lang.lines(p, t == 0 ? "vip.you.none" : "vip.you.lore")));
        m.set(13, Items.glow(Items.make(Material.NETHER_STAR, Lang.t(p, "vip.everywhere"), Lang.lines(p, "vip.everywhere.lore"))),
                e -> perks(p, Lang.t(p, "vip.everywhere"), everywhere(p)));
        List<Game> games = games();
        int[] slots = {19, 20, 21, 22, 23, 24, 25, 28, 29, 30, 31, 32, 33, 34, 39, 40, 41};
        for (int i = 0; i < games.size() && i < slots.length; i++) {
            Game g = games.get(i);
            m.set(slots[i], Items.make(g.icon(), text(p, g.name()), Lang.lines(p, "vip.game.lore", g.perks().size())), e -> perks(p, text(p, g.name()), g.perks()));
        }
        long left = weeklyLeft(p);
        m.set(48, Items.make(left == 0 && t > 0 ? Material.CHEST_MINECART : Material.MINECART, Lang.t(p, "vip.claim.name"),
                Lang.lines(p, t == 0 ? "vip.claim.novip" : left == 0 ? "vip.claim.ready" : "vip.claim.wait", WEEKLY[Math.max(1, t)], hours(left))), e -> claim(p));
        m.set(50, Items.glow(Items.make(Material.GOLD_BLOCK, Lang.t(p, "vip.buy.name"), Lang.lines(p, "vip.buy.lore"))), e -> buy(p));
        m.fill(Material.PURPLE_STAINED_GLASS_PANE);
        p.openInventory(m.getInventory());
    }

    /** The perks of one minigame (or the ones that count everywhere). */
    private void perks(Player p, String title, List<Perk> perks) {
        Sfx.play(p, Sfx.CLICK);
        int rows = perks.size() > 14 ? 5 : 4;
        Menu m = Menu.themed(PackArt.Theme.CRATE, rows, Lang.t(p, "vip.title") + " <dark_gray>- " + title.replaceAll("<[^>]+>", "")).icons();
        int[] slots = perks.size() <= 5 ? new int[]{11, 12, 13, 14, 15} : perks.size() <= 14 ? new int[]{10, 11, 12, 13, 14, 15, 16, 19, 20, 21, 22, 23, 24, 25}
                : new int[]{10, 11, 12, 13, 14, 15, 16, 19, 20, 21, 22, 23, 24, 25, 28, 29, 30, 31, 32, 33, 34};
        if (perks.size() == 4) slots = new int[]{10, 12, 14, 16};
        for (int i = 0; i < perks.size() && i < slots.length; i++) m.set(slots[i], perkItem(p, perks.get(i)));
        m.set(rows * 9 - 6, Items.make(Material.ARROW, Lang.t(p, "word.back")), e -> menu(p));
        m.set(rows * 9 - 4, Items.glow(Items.make(Material.GOLD_BLOCK, Lang.t(p, "vip.buy.name"), Lang.lines(p, "vip.buy.lore"))), e -> buy(p));
        m.fill(Material.PURPLE_STAINED_GLASS_PANE);
        p.openInventory(m.getInventory());
    }

    /** "Koupit VIP" in the perk menus: the overview with prices and how to pay. */
    private void buy(Player p) {
        Sfx.play(p, Sfx.CLICK);
        overview(p);
    }

    /** Where VIP is bought: the shop on our website (card through Tebex, the SMS codes too). */
    static final String SHOP_URL = "https://rlgmng.eu/shop";

    /**
     * /store: a window with the RLGMNG shop - what is in it and one button that opens it in the browser (Minecraft
     * asks before it leaves the game); the link goes to the chat too, for clients that don't show the window.
     */
    public void store(Player p) {
        Lang.msg(p, "store.chat", SHOP_URL);
        try {
            var open = io.papermc.paper.registry.data.dialog.ActionButton.builder(Text.mm(Lang.t(p, "store.button")))
                    .tooltip(Text.mm("<gray>" + SHOP_URL.replace("https://", "")))
                    .width(200)
                    .action(io.papermc.paper.registry.data.dialog.action.DialogAction.staticAction(net.kyori.adventure.text.event.ClickEvent.openUrl(SHOP_URL)))
                    .build();
            io.papermc.paper.dialog.Dialog d = io.papermc.paper.dialog.Dialog.create(b -> b.empty()
                    .base(io.papermc.paper.registry.data.dialog.DialogBase.builder(Text.mm(Text.BRAND + " <dark_gray>· <gold>" + Lang.t(p, "store.title")))
                            .canCloseWithEscape(true)
                            .body(List.of(io.papermc.paper.registry.data.dialog.body.DialogBody.plainMessage(Text.mm(Lang.t(p, "store.body")), 300)))
                            .build())
                    .type(io.papermc.paper.registry.data.dialog.type.DialogType.notice(open)));
            p.showDialog(d);
        } catch (RuntimeException ex) {
            plugin.getLogger().warning("Could not show the store window: " + ex);
        }
        p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_CHIME, 0.7f, 1.4f);
    }

    /**
     * The gold ingot in the lobby: VIP and VIP+ side by side with their price and main perks, every perk by game,
     * paying by card, how VIP gets switched on and the terms.
     */
    public void overview(Player p) {
        int t = tier(p);
        Menu m = Menu.themed(PackArt.Theme.CRATE, 5, Lang.t(p, "vip.info.title")).icons();
        m.set(4, Items.make(t == 2 ? Material.GOLD_INGOT : t == 1 ? Material.EMERALD : Material.IRON_INGOT,
                Lang.t(p, "vip.you", t == 0 ? Lang.t(p, "vip.none") : Rank.of(p).tag),
                Lang.lines(p, t == 0 ? "vip.info.you.none" : "vip.info.you.has", t > 0 ? left(plugin.data(p).vipUntil) : "")));
        m.set(20, Items.make(Material.EMERALD_BLOCK, Lang.t(p, "vip.info.vip.name"), Lang.lines(p, "vip.info.vip.lore")), e -> howToPay(p, false));
        m.set(24, Items.glow(Items.make(Material.GOLD_BLOCK, Lang.t(p, "vip.info.plus.name"), Lang.lines(p, "vip.info.plus.lore"))), e -> howToPay(p, true));
        m.set(22, Items.make(Material.NETHER_STAR, Lang.t(p, "vip.info.all.name"), Lang.lines(p, "vip.info.all.lore")), e -> menu(p));
        // the VIP extras to set up
        m.set(31, Items.make(Material.NAME_TAG, Lang.t(p, "vip.color.name"), Lang.lines(p, "vip.color.lore")), e -> colorMenu(p));
        m.set(38, Items.make(Material.PAPER, Lang.t(p, "vip.info.card.name"), Lang.lines(p, "vip.info.card.lore")), e -> {
            p.closeInventory();
            Lang.msg(p, "vip.info.card.chat", SHOP_URL);
        });
        m.set(40, Items.make(Material.WRITABLE_BOOK, Lang.t(p, "vip.info.activate.name"), Lang.lines(p, "vip.info.activate.lore")), e -> {
            p.closeInventory();
            Lang.msg(p, "vip.info.activate.chat");
        });
        m.set(42, Items.make(Material.BOOK, Lang.t(p, "vip.info.terms.name"), Lang.lines(p, "vip.info.terms.lore")), e -> {
            p.closeInventory();
            Lang.msg(p, "vip.info.terms.chat", SHOP_URL);
        });
        m.fill(Material.PURPLE_STAINED_GLASS_PANE);
        p.openInventory(m.getInventory());
    }

    /** The SMS for this player, nick filled in (a click copies it), the web shop and what to do after paying. */
    private void howToPay(Player p, boolean plus) {
        p.closeInventory();
        Sfx.play(p, Sfx.CONFIRM);
        String nick = p.getName();
        String cz = plus ? "GSP 123559 199 PRO " + nick : "GSP 123559 60 PRO " + nick;
        String sk = plus ? "SERVER PRO 123559 8 " + nick : "SERVER PRO 123559 2.5 " + nick;
        Lang.msg(p, plus ? "vip.pay.head.plus" : "vip.pay.head.vip");
        p.sendMessage(Text.mm(Lang.t(p, "vip.pay.sms", "CZ", cz, "90210", plus ? "199 Kč" : "60 Kč")));
        p.sendMessage(Text.mm(Lang.t(p, "vip.pay.sms", "SK", sk, "8866", plus ? "8 €" : "2,5 €")));
        p.sendMessage(Text.mm(Lang.t(p, "vip.pay.card", SHOP_URL)));
        p.sendMessage(Text.mm(Lang.t(p, "vip.pay.after")));
    }

    private long weeklyLeft(Player p) {
        long last = weekly.getLong("weekly." + p.getUniqueId(), 0);
        return Math.max(0, last + WEEK_MS - System.currentTimeMillis());
    }

    private static long hours(long ms) {
        return (ms + 3_599_999) / 3_600_000;
    }

    private void claim(Player p) {
        int t = tier(p);
        if (t == 0) {
            Lang.msg(p, "vip.only");
            Sfx.play(p, Sfx.ERROR);
            return;
        }
        long left = weeklyLeft(p);
        if (left > 0) {
            Lang.msg(p, "vip.claim.later", hours(left));
            Sfx.play(p, Sfx.ERROR);
            return;
        }
        weekly.set("weekly." + p.getUniqueId(), System.currentTimeMillis());
        save();
        plugin.addCoins(p, WEEKLY[t], Lang.t(p, "vip.claim.reason"));
        Sfx.play(p, Sfx.CONFIRM);
        Lang.msg(p, "vip.claim.done", WEEKLY[t]);
        if (p.getOpenInventory().getTopInventory().getHolder() instanceof Menu) menu(p);
    }

    // ---------------------------------------------------------------- /fly in the lobby

    public void fly(Player p) {
        if (tier(p) == 0) {
            Lang.msg(p, "vip.only");
            return;
        }
        if (!plugin.lobby().isLobby(p.getWorld())) {
            Lang.msg(p, "vip.fly.lobby");
            return;
        }
        boolean on = flying.add(p.getUniqueId());
        if (!on) flying.remove(p.getUniqueId());
        save();
        apply(p);
        Lang.msg(p, on ? "vip.fly.on" : "vip.fly.off");
    }

    /** Flying with /fly in the hub right now (the double jump keeps out of the way). */
    public boolean flies(Player p) {
        return flying.contains(p.getUniqueId()) && tier(p) > 0;
    }

    /** Flight as it should be where the player is now (same world, other place: hub and game lobby). */
    public void refresh(Player p) {
        // the team too (they used to keep flying on the game lobby island); staff, dev and build mode keep theirs
        if (plugin.duty().isOnDuty(p) || plugin.devMode().isActive(p) || plugin.buildMode().isActive(p) || plugin.mapEdits().isActive(p)) return;
        if (flying.contains(p.getUniqueId()) || p.getAllowFlight()) apply(p);
    }

    private void apply(Player p) {
        if (p.getGameMode() == GameMode.CREATIVE || p.getGameMode() == GameMode.SPECTATOR) return;
        // the hub only: not on the waiting island of the game lobby
        boolean allow = flying.contains(p.getUniqueId()) && tier(p) > 0 && plugin.lobby().isLobby(p.getWorld()) && !plugin.gameLobby().inside(p.getLocation()) && !plugin.busy(p);
        p.setAllowFlight(allow);
        if (!allow) p.setFlying(false);
    }

    @EventHandler
    public void onWorld(PlayerChangedWorldEvent e) {
        Player p = e.getPlayer();
        if (flying.contains(p.getUniqueId())) Bukkit.getScheduler().runTaskLater(plugin, () -> { if (p.isOnline()) apply(p); }, 5L);
        // out of the lobby the lobby's flight goes, for the team too (a founder could fly in Pillars and come back up
        // after being knocked off); only someone building or on duty keeps it
        else if (!plugin.lobby().isLobby(p.getWorld()) && p.getAllowFlight()
                && (p.getGameMode() == GameMode.ADVENTURE || p.getGameMode() == GameMode.SURVIVAL)
                && !plugin.duty().isOnDuty(p) && !plugin.devMode().isActive(p) && !plugin.buildMode().isActive(p) && !plugin.mapEdits().isActive(p)) {
            p.setAllowFlight(false);
            p.setFlying(false);
        }
    }

    // ---------------------------------------------------------------- timed VIP (admin panel)

    private static final java.time.format.DateTimeFormatter WHEN = java.time.format.DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm");

    /** "25.10.2026 18:30" for an end time. */
    public static String until(long ms) {
        return java.time.Instant.ofEpochMilli(ms).atZone(java.time.ZoneId.systemDefault()).format(WHEN);
    }

    /** "6 d 4 h" left. */
    public static String left(long ms) {
        long m = Math.max(0, ms - System.currentTimeMillis()) / 60_000;
        return m >= 1440 ? (m / 1440) + " d " + (m % 1440) / 60 + " h" : (m / 60) + " h " + (m % 60) + " min";
    }

    /**
     * Adds {@code days} (negative takes them away) of VIP or VIP+ to the player. Granting or extending shows them
     * a big title and tells the whole server ({@code bought}: "bought" instead of "received").
     */
    public void addDays(String by, Player t, Rank tier, int days, boolean bought) {
        addDays(by, t, tier, days, bought, true);
    }

    /** {@code announce} false: VIP bought before the first join, already announced when it was bought. */
    private void addDays(String by, Player t, Rank tier, int days, boolean bought, boolean announce) {
        PlayerData d = plugin.data(t);
        long now = System.currentTimeMillis();
        boolean active = Rank.timedVip(d) != Rank.DEFAULT;
        if (days < 0 && !active) return;
        String was = d.vipRank;
        d.vipRank = tier.name();
        long base = active && tier.name().equals(was) ? d.vipUntil : now;
        d.vipUntil = base + days * 86_400_000L;
        if (d.vipUntil <= now) {
            take(by, t);
            return;
        }
        plugin.dataStore().markDirty();
        plugin.perms().sync(t.getUniqueId(), Rank.of(t));
        plugin.names().refreshTarget(t);
        plugin.lobby().refreshSidebar(t);
        String rank = "<" + tier.color + "><bold>" + (tier == Rank.VIP_PLUS ? "VIP+" : "VIP") + "</bold>";
        plugin.punishments().staff("staff.vip", l -> new Object[]{by, t.getName(), rank, (days > 0 ? "+" : "") + days, until(d.vipUntil)});
        if (days <= 0) return;
        t.showTitle(net.kyori.adventure.title.Title.title(Text.mm(rank),
                Text.mm(Lang.t(t, bought ? "vip.got.bought" : "vip.got.gift", days, until(d.vipUntil))),
                net.kyori.adventure.title.Title.Times.times(java.time.Duration.ofMillis(400), java.time.Duration.ofSeconds(5), java.time.Duration.ofSeconds(1))));
        Sfx.play(t, Sfx.ACHIEVEMENT, 1f, 1f);
        joinEffect(t);
        plugin.discord().sync(d);
        if (!announce) return;
        if (bought) {
            // the shop's purchase line (with whatever else came in the same package)
            webShop.purchased(t.getName(), List.of(ShopDelivery.vip(tier, days)));
            return;
        }
        plugin.discord().vip(Disguise.shown(t), tier, days, false);
        for (Player o : Bukkit.getOnlinePlayers()) {
            Lang.msg(o, "vip.announce.gift", Disguise.shown(t), rank, days);
            if (o != t) Sfx.play(o, Sfx.LEVELUP, 0.5f, 1.4f);
        }
    }

    /** Ends the timed VIP now. */
    public void take(String by, Player t) {
        PlayerData d = plugin.data(t);
        d.vipUntil = 0;
        d.vipRank = null;
        plugin.dataStore().markDirty();
        plugin.perms().sync(t.getUniqueId(), Rank.of(t));
        plugin.names().refreshTarget(t);
        plugin.lobby().refreshSidebar(t);
        Lang.msg(t, "vip.removed");
        plugin.discord().sync(d);
        plugin.punishments().staff("staff.vip.removed", l -> new Object[]{by, t.getName()});
    }

    // ---------------------------------------------------------------- crew.sk URL callback

    /** The same purchase called twice this soon is a retry, not a second purchase. */
    private final java.util.Map<String, Long> recentCallbacks = new java.util.concurrent.ConcurrentHashMap<>();

    /** The secret part of the callback address, made on first use and kept in the config. */
    String shopSecret() {
        String s = plugin.getConfig().getString("shop.callback-secret", "");
        if (s == null || s.length() < 24) {
            byte[] b = new byte[24];
            new java.security.SecureRandom().nextBytes(b);
            s = java.util.Base64.getUrlEncoder().withoutPadding().encodeToString(b);
            plugin.getConfig().set("shop.callback-secret", s);
            plugin.saveConfig();
        }
        return s;
    }

    /** The address for one kind of VIP (crew.sk adds action, key, days, code and variables[nick] itself). */
    String shopUrl(Rank tier) {
        return "http://185.32.183.56:" + plugin.getConfig().getInt("resource-pack.port", 8164) + "/shop/" + shopSecret()
                + "/" + (tier == Rank.VIP_PLUS ? "vipplus" : "vip");
    }

    private static boolean same(String a, String b) {
        return a != null && b != null && java.security.MessageDigest.isEqual(a.getBytes(java.nio.charset.StandardCharsets.UTF_8), b.getBytes(java.nio.charset.StandardCharsets.UTF_8));
    }

    /**
     * crew.sk URL callback (web thread), see github.com/martingalovic/crew.sk-url:
     * GET or POST /shop/&lt;secret&gt;/vip|vipplus with action=activate|deactivate, key, days, code, method, price,
     * variables[nick]. Activation is the same as {@code rank <nick> vip <days>} from the console (counted as bought and
     * announced); deactivation is ignored, our VIP runs out on its own. The secret in the path and the key must match.
     */
    void shopCallback(com.sun.net.httpserver.HttpExchange ex) throws java.io.IOException {
        // the website's top spender and recent supporters (public, no secret)
        if ("/shop/top.json".equals(ex.getRequestURI().getRawPath()) && "GET".equalsIgnoreCase(ex.getRequestMethod())) {
            webShop.topJson(ex);
            return;
        }
        int code;
        String answer;
        try {
            String[] parts = ex.getRequestURI().getRawPath().substring("/shop/".length()).split("/");
            String secret = shopSecret();
            java.util.Map<String, String> q = new java.util.HashMap<>();
            String raw = ex.getRequestURI().getRawQuery();
            if ("POST".equalsIgnoreCase(ex.getRequestMethod())) {
                String body = new String(ex.getRequestBody().readNBytes(8192), java.nio.charset.StandardCharsets.UTF_8);
                raw = raw == null || raw.isEmpty() ? body : raw + "&" + body;
            }
            // a second "?" (crew.sk adding its own query to an address that has one) is just another separator
            if (raw != null) for (String kv : raw.replace('?', '&').split("&")) {
                int i = kv.indexOf('=');
                if (i > 0) q.put(java.net.URLDecoder.decode(kv.substring(0, i), java.nio.charset.StandardCharsets.UTF_8).toLowerCase(java.util.Locale.ROOT),
                        java.net.URLDecoder.decode(kv.substring(i + 1), java.nio.charset.StandardCharsets.UTF_8).trim());
            }
            String key = q.remove("key");
            if (!same(parts[0], secret) || key != null && !same(key, secret)) {
                code = 403;
                answer = "Wrong key";
                plugin.getLogger().warning("Shop callback with a wrong secret/key from " + ex.getRemoteAddress().getAddress().getHostAddress());
            } else if (!"activate".equalsIgnoreCase(q.getOrDefault("action", "activate"))) {
                code = 200;
                answer = "OK";
                plugin.getLogger().info("Shop callback '" + q.get("action") + "' ignored (VIP runs out by itself): " + q);
            } else {
                String nick = q.getOrDefault("variables[nick]", q.getOrDefault("nick", q.getOrDefault("variables[name]", "")));
                String t = (parts.length > 1 ? parts[1] : q.getOrDefault("tier", "")).toLowerCase(java.util.Locale.ROOT);
                Rank tier = t.equals("vipplus") || t.equals("vip+") ? Rank.VIP_PLUS : t.equals("vip") ? Rank.VIP : null;
                String d = q.getOrDefault("days", "");
                int days = d.matches("\\d{1,4}") ? Integer.parseInt(d) : 0;
                if (!nick.matches("[A-Za-z0-9_]{3,16}") || tier == null || days < 1 || days > 3650) {
                    code = 400;
                    answer = "bad request";
                    plugin.getLogger().warning("Shop callback with bad values: " + q);
                } else {
                    String dup = nick.toLowerCase(java.util.Locale.ROOT) + "|" + tier + "|" + days;
                    long now = System.currentTimeMillis();
                    Long last = recentCallbacks.put(dup, now);
                    code = 200;
                    answer = "OK";
                    if (last != null && now - last < 120_000L) {
                        plugin.getLogger().info("Shop callback repeated within 2 min (ignored): " + dup);
                    } else {
                        plugin.getLogger().info("Shop callback: " + (tier == Rank.VIP_PLUS ? "VIP+" : "VIP") + " " + days + " days for " + nick);
                        Bukkit.getScheduler().runTask(plugin, () -> grant(Bukkit.getConsoleSender(), nick, tier, days));
                    }
                }
            }
        } catch (Exception e) {
            code = 500;
            answer = "error";
            plugin.getLogger().warning("Shop callback failed: " + e);
        }
        byte[] out = answer.getBytes(java.nio.charset.StandardCharsets.UTF_8);
        ex.getResponseHeaders().add("Content-Type", "text/plain; charset=utf-8");
        ex.sendResponseHeaders(code, out.length);
        try (java.io.OutputStream o = ex.getResponseBody()) {
            o.write(out);
        }
    }

    /** /vip callback (founders, in game only: console output is logged and the logs go to Discord). */
    void showCallbacks(Player p) {
        if (Rank.level(p) < 100) {
            Lang.msg(p, "cmd.noperm");
            return;
        }
        p.sendMessage(Text.mm("<gold><bold>crew.sk URL callback</bold> <gray>(klikni a zkopíruj, nikomu neukazuj)"));
        for (Rank r : new Rank[]{Rank.VIP, Rank.VIP_PLUS}) {
            String url = shopUrl(r);
            String label = r == Rank.VIP_PLUS ? "VIP+" : "VIP";
            p.sendMessage(Text.mm("<gray>• URL pro " + label + ": <click:copy_to_clipboard:'" + url + "'><hover:show_text:'Klikni a zkopíruj'><yellow><u>zkopírovat</u></yellow></hover></click>"));
        }
        String s = shopSecret();
        p.sendMessage(Text.mm("<gray>• Kľúč (stejný pro všechny): <click:copy_to_clipboard:'" + s + "'><hover:show_text:'Klikni a zkopíruj'><yellow><u>zkopírovat</u></yellow></hover></click>"));
        p.sendMessage(Text.mm("<dark_gray>Akce: Aktivácia VIP · Metóda: GET · počet dní vezme z produktu na crew.sk."));
    }

    // ---------------------------------------------------------------- RCON: the shop may only hand out VIP

    /**
     * RCON is opened for the crew.sk shop only. Its password is a full console, so anything other than
     * {@code rank <nick> vip|vip+ <days>} (and {@code list}) is refused: a leaked password can't op anyone or stop the server.
     */
    @EventHandler(priority = EventPriority.LOWEST)
    public void onRcon(org.bukkit.event.server.RemoteServerCommandEvent e) {
        String cmd = e.getCommand().trim();
        if (cmd.startsWith("/")) cmd = cmd.substring(1);
        String[] a = cmd.split("\\s+");
        String head = a[0].toLowerCase(java.util.Locale.ROOT);
        boolean ok = head.equals("list") && a.length == 1
                || (head.equals("rank") || head.equals("redlinecore:rank")) && a.length == 4
                && a[1].matches("[A-Za-z0-9_]{3,16}") && a[2].matches("(?i)vip\\+?") && a[3].matches("(?i)\\d{1,4}d?");
        plugin.getLogger().info("RCON " + (ok ? "" : "REFUSED ") + cmd);
        if (ok) return;
        e.setCancelled(true);
        e.getSender().sendMessage("Over RCON only: rank <nick> vip|vip+ <days>");
    }

    // ---------------------------------------------------------------- /rank <player> vip|vip+ <days> (the shop's automation)

    private final File pendingFile = new File(RedlineCore.get().getDataFolder(), "vip-pending.yml");

    /**
     * VIP or VIP+ for {@code days} from a command: online players get it at once (with the title and the
     * announcement), offline ones on their data, and a nick that has never played gets it when they first join.
     * From the console it counts as bought (the shop), from a player as a gift.
     */
    public void grant(org.bukkit.command.CommandSender by, String name, Rank tier, int days) {
        boolean bought = !(by instanceof Player);
        String label = tier == Rank.VIP_PLUS ? "VIP+" : "VIP";
        Player online = Bukkit.getPlayerExact(name);
        if (online != null) {
            addDays(by.getName(), online, tier, days, bought);
            Lang.msg(by, "cmd.rank.vip.done", online.getName(), label, days, until(plugin.data(online).vipUntil));
            return;
        }
        UUID id = plugin.dataStore().find(name);
        PlayerData d = id == null ? null : plugin.dataStore().peek(id);
        if (d == null) {
            // never played: kept until that nick joins (adds up if bought twice)
            YamlConfiguration y = YamlConfiguration.loadConfiguration(pendingFile);
            String key = name.toLowerCase(java.util.Locale.ROOT);
            if (!tier.name().equals(y.getString(key + ".tier"))) y.set(key + ".days", 0);
            y.set(key + ".tier", tier.name());
            y.set(key + ".days", y.getInt(key + ".days") + days);
            y.set(key + ".name", name);
            savePending(y);
            Lang.msg(by, "cmd.rank.vip.pending", name, label, y.getInt(key + ".days"));
            if (bought) webShop.purchased(name, List.of(ShopDelivery.vip(tier, days)));
            plugin.getLogger().info(by.getName() + " gave " + label + " for " + days + " days to " + name + " (not joined yet: waits for them)");
            return;
        }
        addDays(by.getName(), id, tier, days, bought);
        Lang.msg(by, "cmd.rank.vip.done", d.name, label, days, until(d.vipUntil));
    }

    /** The same for anyone who has played here: whoever is offline finds it when they come back. */
    public void addDays(String by, UUID id, Rank tier, int days, boolean bought) {
        Player online = Bukkit.getPlayer(id);
        PlayerData d = plugin.dataStore().peek(id);
        if (online != null) {
            addDays(by, online, tier, days, bought);
            return;
        }
        if (d == null) return;
        long now = System.currentTimeMillis();
        boolean active = Rank.timedVip(d) != Rank.DEFAULT;
        if (days < 0 && !active) return;
        long base = active && tier.name().equals(d.vipRank) ? d.vipUntil : now;
        if (base + days * 86_400_000L <= now) {
            take(by, id);
            return;
        }
        d.vipRank = tier.name();
        d.vipUntil = base + days * 86_400_000L;
        plugin.dataStore().markDirty();
        Rank shown = Rank.of(d.rank);
        plugin.perms().sync(id, shown == Rank.DEFAULT ? Rank.timedVip(d) : shown);
        String rank = "<" + tier.color + "><bold>" + (tier == Rank.VIP_PLUS ? "VIP+" : "VIP") + "</bold>";
        plugin.punishments().staff("staff.vip", l -> new Object[]{by, d.name, rank, (days > 0 ? "+" : "") + days, until(d.vipUntil)});
        plugin.discord().sync(d);
        if (days <= 0) return;
        if (bought) webShop.purchased(d.name, List.of(ShopDelivery.vip(tier, days)));
        else {
            plugin.discord().vip(d.name, tier, days, false);
            for (Player o : Bukkit.getOnlinePlayers()) Lang.msg(o, "vip.announce.gift", d.name, rank, days);
        }
    }

    /** Ends the timed VIP now, online or not. */
    public void take(String by, UUID id) {
        Player online = Bukkit.getPlayer(id);
        PlayerData d = plugin.dataStore().peek(id);
        if (online != null) {
            take(by, online);
            return;
        }
        if (d == null) return;
        d.vipUntil = 0;
        d.vipRank = null;
        plugin.dataStore().markDirty();
        plugin.perms().sync(id, Rank.of(d.rank));
        plugin.discord().sync(d);
        plugin.punishments().staff("staff.vip.removed", l -> new Object[]{by, d.name});
    }

    private void savePending(YamlConfiguration y) {
        try {
            y.save(pendingFile);
        } catch (java.io.IOException e) {
            plugin.getLogger().warning("Could not save vip-pending.yml: " + e.getMessage());
        }
    }

    /** VIP bought before the player's first join. */
    private void claimPending(Player p) {
        if (!pendingFile.exists()) return;
        YamlConfiguration y = YamlConfiguration.loadConfiguration(pendingFile);
        String key = p.getName().toLowerCase(java.util.Locale.ROOT);
        if (!y.isConfigurationSection(key)) return;
        Rank tier = "VIP_PLUS".equals(y.getString(key + ".tier")) ? Rank.VIP_PLUS : Rank.VIP;
        int days = y.getInt(key + ".days");
        y.set(key, null);
        savePending(y);
        if (days > 0) addDays("shop", p, tier, days, true, false);
    }

    // ---------------------------------------------------------------- join

    @EventHandler(priority = EventPriority.MONITOR)
    public void onJoin(PlayerJoinEvent e) {
        afterLogin(e.getPlayer(), 0);
    }

    /**
     * Everything that depends on the rank waits for the login (AuthMe): until then the rank counts as none, and
     * this used to take VIP+ cosmetics off VIP+ players and staff who had not typed their password yet.
     */
    private void afterLogin(Player p, int tries) {
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (!p.isOnline()) return;
            if (!plugin.accounts().authenticated(p)) {
                if (tries < 300) afterLogin(p, tries + 1);
                return;
            }
            claimPending(p);
            webShop.claim(p);
            PlayerData d = plugin.data(p);
            if (d.vipUntil > 0 && d.vipUntil <= System.currentTimeMillis()) {
                // the timed VIP ran out while they were away
                d.vipUntil = 0;
                d.vipRank = null;
                plugin.dataStore().markDirty();
                Lang.msg(p, "vip.expired");
            }
            if (flying.contains(p.getUniqueId())) apply(p);
            dropPlusOnly(p, d);
            greet(p);
            // every VIP+ (bought for days too, not only the rank itself), in the hub
            if (tier(p) == 2 && plugin.lobby().isLobby(p.getWorld()) && !plugin.gameLobby().inside(p.getLocation()) && !plugin.disguise().nicked(p)) joinEffect(p);
            if (tier(p) > 0 && weeklyLeft(p) == 0) Lang.msg(p, "vip.claim.remind", WEEKLY[tier(p)]);
        }, tries == 0 ? 40L : 20L);
    }

    /** VIP+ ran out: its cosmetics and Bublina's VIP+ skin come off (what was won in crates stays). */
    private void dropPlusOnly(Player p, PlayerData d) {
        if (tier(p) == 2) return;
        boolean changed = false;
        if (d.hat != null && !owns(p, d, d.hat)) { d.hat = null; changed = true; }
        if (d.cape != null && !owns(p, d, d.cape)) { d.cape = null; changed = true; }
        if (d.winAnim != null && !owns(p, d, d.winAnim)) { d.winAnim = null; changed = true; }
        if (d.winSound != null && !owns(p, d, d.winSound)) { d.winSound = null; changed = true; }
        if (BubbleLook.VIP_SKIN.equals(d.bubbleSkin)) { d.bubbleSkin = null; changed = true; }
        if (changed) {
            plugin.dataStore().markDirty();
            plugin.cosmetics().applyAll(p);
        }
    }

    // ---------------------------------------------------------------- free crates every month

    private String month() {
        return java.time.YearMonth.now().toString();
    }

    public int freeCratesLeft(Player p) {
        String base = "free-crates." + p.getUniqueId();
        int used = month().equals(weekly.getString(base + ".month")) ? weekly.getInt(base + ".used") : 0;
        return Math.max(0, FREE_CRATES[tier(p)] - used);
    }

    /** Takes one of this month's free regular crates (true) or there is none left. */
    public boolean freeCrate(Player p) {
        if (freeCratesLeft(p) <= 0) return false;
        String base = "free-crates." + p.getUniqueId();
        int used = month().equals(weekly.getString(base + ".month")) ? weekly.getInt(base + ".used") : 0;
        weekly.set(base + ".month", month());
        weekly.set(base + ".used", used + 1);
        save();
        return true;
    }

    // ---------------------------------------------------------------- the VIP+ greeting in the lobby

    /** /vip zprava <text>: a short greeting everyone in the lobby sees when this VIP+ arrives ("off" removes it). */
    private void joinMessage(Player p, String text) {
        if (tier(p) < 2) {
            Lang.msg(p, "vip.joinmsg.plusonly");
            return;
        }
        String key = "join-message." + p.getUniqueId();
        if (text.isEmpty()) {
            String now = weekly.getString(key);
            Lang.msg(p, "vip.joinmsg.usage", now == null ? Lang.t(p, "vip.joinmsg.none") : now);
            return;
        }
        if (text.equalsIgnoreCase("off") || text.equalsIgnoreCase("vypnout")) {
            weekly.set(key, null);
            save();
            Lang.msg(p, "vip.joinmsg.off");
            return;
        }
        // letters, numbers and ordinary punctuation only (no colour codes), short, and nothing the chat filter wouldn't let through
        if (text.length() > 40 || !text.matches("[\\p{L}\\p{N} .,!?:;()'\\-❤♥★☆]+") || ChatFilter.check(text) != ChatFilter.Level.NONE) {
            Lang.msg(p, "vip.joinmsg.bad");
            return;
        }
        weekly.set(key, text);
        save();
        Lang.msg(p, "vip.joinmsg.set", text);
    }

    private void greet(Player p) {
        String text = weekly.getString("join-message." + p.getUniqueId());
        if (text == null || tier(p) < 2 || !plugin.lobby().isLobby(p.getWorld()) || plugin.disguise().nicked(p)) return;
        String safe = net.kyori.adventure.text.minimessage.MiniMessage.miniMessage().escapeTags(text);
        for (Player o : p.getWorld().getPlayers()) Lang.msg(o, "vip.joinmsg.show", Disguise.shown(p), safe);
    }

    /** Rockets of the VIP+ arrival: they only light up the sky, never hurt anyone. */
    private static final String ROCKET = "vip_join_rocket";

    @EventHandler(priority = EventPriority.LOWEST)
    public void onRocket(org.bukkit.event.entity.EntityDamageByEntityEvent e) {
        if (e.getDamager() instanceof org.bukkit.entity.Firework f && f.getScoreboardTags().contains(ROCKET)) e.setCancelled(true);
    }

    /** Gold sparkles, three real fireworks in gold and red over the player and the sound of them for everyone nearby. */
    private void joinEffect(Player p) {
        var l = p.getLocation().add(0, 1, 0);
        org.bukkit.Color[][] colours = {{org.bukkit.Color.fromRGB(0xFFD24A), org.bukkit.Color.fromRGB(0xFF8A00)}, {org.bukkit.Color.fromRGB(0xFF2A2A), org.bukkit.Color.WHITE},
                {org.bukkit.Color.fromRGB(0xFFD24A), org.bukkit.Color.fromRGB(0xFF2A2A)}};
        for (int i = 0; i < 3; i++) {
            int n = i;
            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                if (!p.isOnline() || !plugin.lobby().isLobby(p.getWorld())) return;
                double a = n * Math.PI * 2 / 3;
                var at = p.getLocation().add(Math.cos(a) * 1.5, 0.5, Math.sin(a) * 1.5);
                p.getWorld().spawn(at, org.bukkit.entity.Firework.class, f -> {
                    f.addScoreboardTag(ROCKET);
                    f.setPersistent(false);
                    var meta = f.getFireworkMeta();
                    meta.addEffect(org.bukkit.FireworkEffect.builder().with(n == 1 ? org.bukkit.FireworkEffect.Type.STAR : org.bukkit.FireworkEffect.Type.BALL_LARGE)
                            .withColor(colours[n]).withFade(org.bukkit.Color.fromRGB(0xFFF3C0)).trail(true).flicker(true).build());
                    meta.setPower(1);
                    f.setFireworkMeta(meta);
                });
            }, 6L + i * 8L);
        }
        p.getWorld().spawnParticle(Particle.TOTEM_OF_UNDYING, l, 80, 0.6, 0.9, 0.6, 0.35);
        p.getWorld().spawnParticle(Particle.FIREWORK, l.clone().add(0, 1.5, 0), 40, 0.4, 0.4, 0.4, 0.15);
        p.getWorld().playSound(l, Sound.ENTITY_FIREWORK_ROCKET_LARGE_BLAST, 0.8f, 1f);
        p.getWorld().playSound(l, Sound.ENTITY_FIREWORK_ROCKET_TWINKLE, 0.8f, 1.2f);
    }

    /** VIPs get in even when the server is full (they take the place of nobody; the limit is just raised). */
    // (Paper's full check: listening to the old PlayerLoginEvent turns off parts of the login for everyone)
    @EventHandler(priority = EventPriority.HIGHEST)
    public void onFullCheck(io.papermc.paper.event.player.PlayerServerFullCheckEvent e) {
        if (e.isAllowed() || e.getPlayerProfile().getId() == null) return;
        java.util.UUID id = e.getPlayerProfile().getId();
        PlayerData d = plugin.dataStore().peek(id);
        if (d != null && tier(Rank.of(d.rank) == Rank.DEFAULT ? Rank.timedVip(d) : Rank.of(d.rank), Bukkit.getOfflinePlayer(id).isOp()) > 0) e.allow(true);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        // flight is set again on the next join
        if (e.getPlayer().getGameMode() == GameMode.ADVENTURE) e.getPlayer().setAllowFlight(false);
    }

    // ---------------------------------------------------------------- chat colours

    /** Turns &-colour codes into colours: VIP gets colours, VIP+ also bold, italic, underline and strike. */
    public static Component chat(Player p, Component message) {
        int t = tier(p);
        if (t == 0) return message;
        String plain = net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer.plainText().serialize(message);
        if (plain.indexOf('&') < 0) return message;
        String allowed = t >= 2 ? "0123456789abcdeflmnor" : "0123456789abcdefr";
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < plain.length(); i++) {
            char c = plain.charAt(i);
            if (c == '&' && i + 1 < plain.length()) {
                char code = Character.toLowerCase(plain.charAt(i + 1));
                if (allowed.indexOf(code) >= 0) {
                    sb.append('&').append(code);
                    i++;
                    continue;
                }
                if (code == 'k') {
                    i++;
                    continue;
                }
            }
            sb.append(c);
        }
        return LegacyComponentSerializer.legacyAmpersand().deserialize(sb.toString());
    }
}
