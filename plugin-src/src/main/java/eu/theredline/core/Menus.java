package eu.theredline.core;

import eu.theredline.core.Cosmetics.Cosmetic;
import eu.theredline.core.Cosmetics.Kind;
import eu.theredline.core.Lang.Language;
import org.bukkit.Bukkit;
import org.bukkit.DyeColor;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.block.banner.Pattern;
import org.bukkit.block.banner.PatternType;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.BannerMeta;
import org.bukkit.inventory.meta.SkullMeta;

import java.util.ArrayList;
import java.util.List;

/** The compass game menu, the wardrobe and the language picker. */
public final class Menus {
    private Menus() {}

    private static void click(Player p) {
        Sfx.play(p, Sfx.CLICK, 0.7f, 1f);
    }

    private static ItemStack soon(Player p, Material m, String name, String descKey) {
        List<String> lore = new ArrayList<>(Lang.lines(p, descKey));
        lore.addAll(Lang.lines(p, "menu.soon"));
        return Items.make(m, name, lore);
    }

    // ---------------------------------------------------------------- language

    /** Flag picker. With {@code forced} it reopens until a language is chosen (first join). */
    public static void language(Player p, boolean forced) {
        RedlineCore pl = RedlineCore.get();
        boolean pack = pl.pack().hasPack(p);
        Menu m = new Menu(3, "<dark_gray>Language / Jazyk");
        m.set(11, flag(p, "en", Material.BLUE_BANNER, (pack ? "<white>" + Language.EN.glyph + " " : "") + "<white><bold>English",
                "<gray>Click to play in English",
                new Pattern(DyeColor.WHITE, PatternType.CROSS), new Pattern(DyeColor.RED, PatternType.STRAIGHT_CROSS)),
                e -> choose(p, Language.EN, forced));
        m.set(15, flag(p, "cs", Material.WHITE_BANNER, (pack ? "<white>" + Language.CS.glyph + " " : "") + "<white><bold>Čeština",
                "<gray>Klikni pro hraní v češtině",
                new Pattern(DyeColor.RED, PatternType.HALF_HORIZONTAL_BOTTOM), new Pattern(DyeColor.BLUE, PatternType.TRIANGLE_TOP)),
                e -> choose(p, Language.CS, forced));
        m.fill(Material.BLACK_STAINED_GLASS_PANE);
        if (forced) {
            m.onClose = () -> Bukkit.getScheduler().runTask(pl, () -> {
                if (p.isOnline() && pl.data(p).lang == null) language(p, true);
            });
        }
        p.openInventory(m.getInventory());
    }

    /** A player head painted with the flag (resource pack), or the banner without the pack. */
    private static ItemStack flag(Player p, String key, Material banner, String name, String lore, Pattern... patterns) {
        if (!RedlineCore.get().pack().hasPack(p)) return flag(banner, name, lore, patterns);
        ItemStack it = Items.make(Material.PLAYER_HEAD, name, lore);
        var meta = it.getItemMeta();
        meta.setItemModel(new org.bukkit.NamespacedKey("rlgmng", "flag_" + key));
        it.setItemMeta(meta);
        return it;
    }

    private static ItemStack flag(Material banner, String name, String lore, Pattern... patterns) {
        ItemStack it = Items.make(banner, name, lore);
        BannerMeta bm = (BannerMeta) it.getItemMeta();
        for (Pattern pt : patterns) bm.addPattern(pt);
        it.setItemMeta(bm);
        return it;
    }

    private static void choose(Player p, Language l, boolean first) {
        RedlineCore pl = RedlineCore.get();
        PlayerData d = pl.data(p);
        boolean wasUnset = d.lang == null;
        d.lang = l.code;
        pl.dataStore().markDirty();
        Sfx.play(p, Sfx.LEVELUP, 0.7f, 1.4f);
        p.closeInventory();
        Lang.msg(p, "lang.set");
        pl.names().refreshTarget(p);
        pl.names().tab(p);
        pl.lobby().languageChanged(p);
        if (d.region == null) region(p, true);
        else if (wasUnset || first) pl.lobby().welcome(p);
    }

    /** Region (flag) picker: where you are from. On first join it follows the language picker. */
    public static void region(Player p, boolean first) {
        RedlineCore pl = RedlineCore.get();
        boolean pack = pl.pack().hasPack(p);
        Menu m = new Menu(3, Lang.t(p, "region.title"));
        int slot = 10;
        for (Region r : Region.values()) {
            String key = r == Region.CZ ? "cs" : r == Region.EN ? "england" : r.code;
            m.set(slot++, flag(p, key, r.banner, (pack ? "<white>" + r.glyph + " " : "") + "<white><bold>" + r.label, Lang.t(p, "region.click"), r.patterns), e -> {
                PlayerData d = pl.data(p);
                d.region = r.code;
                pl.dataStore().markDirty();
                Sfx.play(p, Sfx.LEVELUP, 0.7f, 1.4f);
                p.closeInventory();
                Lang.msg(p, "region.set", r.label);
                pl.names().refreshTarget(p);
                if (first) pl.lobby().welcome(p);
            });
        }
        m.fill(Material.BLACK_STAINED_GLASS_PANE);
        if (first) {
            m.onClose = () -> Bukkit.getScheduler().runTask(pl, () -> {
                if (p.isOnline() && pl.data(p).region == null) region(p, true);
            });
        }
        p.openInventory(m.getInventory());
    }

    // ---------------------------------------------------------------- game menu

    /** The compass: everything on the server in three rows - minigames, worlds and the lobby. */
    public static void game(Player p) {
        RedlineCore pl = RedlineCore.get();
        Menu m = new Menu(6, Lang.t(p, "menu.game.title"));
        // the wardrobe, boosts and the daily reward are in the hotbar, the profile, settings, party and guide in the
        // inventory: the compass is only for going somewhere. Rows: the three main games, the minigames (two rows),
        // a divider, the worlds, and a bar with the spawn, quests, the daily offer, the crate and the hall of fame.

        // row 1: the three main games of the server, made by hand
        m.set(3, Items.glow(Bubble.icon(Lang.t(p, "menu.bubble.name"), Lang.lines(p, "menu.bubble.lore", pl.survival().bubbleCount()))),
                e -> { click(p); p.closeInventory(); pl.survival().enterBubble(p); });
        m.set(4, Items.glow(Items.make(Material.TNT, Lang.t(p, "menu.dis.name"), Lang.lines(p, "menu.dis.lore", pl.disasters().first().statusLine(p)))),
                e -> { click(p); p.closeInventory(); pl.disasters().join(p); });
        m.set(5, Items.glow(Items.make(Material.DROPPER, Lang.t(p, "menu.tycoon.name"), Lang.lines(p, "menu.tycoon.lore"))),
                e -> { click(p); p.closeInventory(); pl.tycoon().enter(p); });

        // rows 2 and 3: the minigames
        m.set(10, queued(p, Items.make(Material.RED_BED, "<yellow><bold>BedWars", withJoin(p, Lang.lines(p, "menu.bedwars.lore", pl.bedwars().statusLine(p)), pl.bedwars().inQueue(p))), pl.bedwars().inQueue(p)),
                e -> { click(p); Spectate.choose(p, "bw"); });
        m.set(11, queued(p, Items.make(Material.IRON_SWORD, Lang.t(p, "menu.ttt.name"), withJoin(p, Lang.lines(p, "menu.ttt.lore", pl.ttt().statusLine(p)), pl.ttt().inQueue(p))), pl.ttt().inQueue(p)),
                e -> { click(p); Spectate.choose(p, "ttt"); });
        m.set(12, queued(p, Items.make(Material.DIAMOND_SWORD, "<red><bold>Duels", Lang.lines(p, "menu.duels.lore", pl.duels().statusLine(p))), pl.duels().inQueue(p)),
                e -> { click(p); p.closeInventory(); pl.duels().toggle(p); });
        m.set(13, queued(p, Items.make(Material.FIREWORK_ROCKET, "<gradient:#ff5fd2:#ffd36a><bold>Party Games", withJoin(p, Lang.lines(p, "menu.pg.lore", pl.partyGames().statusLine(p)), pl.partyGames().inQueue(p))), pl.partyGames().inQueue(p)),
                e -> { click(p); Spectate.choose(p, "pg"); });
        m.set(14, queued(p, Items.make(Material.RED_TERRACOTTA, "<red><bold>The <blue><bold>Bridge", withJoin(p, Lang.lines(p, "menu.bridge.lore", pl.bridge().statusLine(p)), pl.bridge().inQueue(p))), pl.bridge().inQueue(p)),
                e -> { click(p); Spectate.choose(p, "br"); });
        m.set(15, queued(p, Items.make(Material.BEDROCK, "<light_purple><bold>Pillars", withJoin(p, Lang.lines(p, "menu.pillars.lore", pl.pillars().statusLine(p)), pl.pillars().inQueue(p))), pl.pillars().inQueue(p)),
                e -> { click(p); Spectate.choose(p, "pl"); });
        m.set(16, queued(p, Items.make(Material.MUSIC_DISC_CAT, "<gradient:#ff5fd2:#5fd2ff><bold>Block Party", withJoin(p, Lang.lines(p, "menu.blockparty.lore", pl.blockParty().statusLine(p)), pl.blockParty().inQueue(p))), pl.blockParty().inQueue(p)),
                e -> { click(p); Spectate.choose(p, "bp"); });
        m.set(20, queued(p, Items.make(Material.SEA_LANTERN, "<aqua><bold>Speed Builders", withJoin(p, Lang.lines(p, "menu.spb.lore", pl.speedBuilders().statusLine(p)), pl.speedBuilders().inQueue(p))), pl.speedBuilders().inQueue(p)),
                e -> { click(p); Spectate.choose(p, "spb"); });
        m.set(21, queued(p, Items.make(Material.BRICKS, "<light_purple><bold>Build Battle", withJoin(p, Lang.lines(p, "menu.bb.lore", pl.buildBattle().statusLine(p)), pl.buildBattle().inQueue(p))), pl.buildBattle().inQueue(p)),
                e -> { click(p); Spectate.choose(p, "bb"); });
        m.set(22, queued(p, Items.make(Material.SPYGLASS, "<aqua><bold>Find the Spy", withJoin(p, Lang.lines(p, "menu.spy.lore", pl.spy().statusLine(p)), pl.spy().inQueue(p))), pl.spy().inQueue(p)),
                e -> { click(p); Spectate.choose(p, "spy"); });
        m.set(23, Items.make(Material.LEATHER_BOOTS, "<green><bold>Parkour", Lang.lines(p, "menu.parkour.lore")), e -> { click(p); pl.parkour().menu(p); });
        m.set(24, Items.make(Material.FISHING_ROD, Lang.t(p, "menu.fishing.name"), Lang.lines(p, "menu.fishing.lore")), e -> { click(p); p.closeInventory(); p.teleport(pl.lobby().pondSpot()); });

        // row 5: the worlds of their own
        m.set(38, Items.make(Material.GRASS_BLOCK, Lang.t(p, "menu.survival.name"), Lang.lines(p, "menu.survival.lore")), e -> { click(p); p.closeInventory(); pl.survival().enter(p); });
        m.set(40, Items.make(Material.OAK_SAPLING, Lang.t(p, "menu.skyblock.name"), Lang.lines(p, "menu.skyblock.lore")), e -> { click(p); p.closeInventory(); pl.skyblock().enter(p); });
        m.set(42, Items.make(Material.GOLD_INGOT, Lang.t(p, "menu.casino.name"), Lang.lines(p, "menu.casino.lore")), e -> { click(p); p.closeInventory(); pl.casino().enter(p); });

        // row 6: places in the hub and what to spend coins on
        m.set(45, Items.make(Material.LODESTONE, Lang.t(p, "menu.spawn.name"), Lang.lines(p, "menu.spawn.lore")), e -> { click(p); p.closeInventory(); p.teleport(pl.lobby().spawn()); });
        m.set(48, Items.make(Material.BOOK, Lang.t(p, "menu.quests.name"), Lang.lines(p, "menu.quests.lore", pl.quests().doneToday(p), pl.quests().perDay(p))),
                e -> { click(p); pl.quests().menu(p); });
        m.set(49, Items.glow(Items.make(Material.EMERALD, Lang.t(p, "menu.dshop.name"), Lang.lines(p, "menu.dshop.lore"))), e -> { click(p); pl.dailyShop().menu(p); });
        m.set(50, Items.make(Material.CHEST, Lang.t(p, "menu.crate.name"), Lang.lines(p, "menu.crate.lore")), e -> { click(p); p.closeInventory(); p.teleport(pl.lobby().crateSpot()); });
        m.set(51, Items.glow(Items.make(Material.PAPER, Lang.t(p, "menu.vote.name"), Lang.lines(p, "menu.vote.lore"))),
                e -> { click(p); p.closeInventory(); pl.votes().command(p, new String[0]); });
        m.set(53, Items.make(Material.GOLDEN_HELMET, Lang.t(p, "menu.fame.name"), Lang.lines(p, "menu.fame.lore")), e -> { click(p); p.closeInventory(); p.teleport(pl.lobby().fameSpot()); });

        // a grey line between the games and the worlds, and under the bar
        for (int i = 27; i < 36; i++) m.set(i, Items.filler(Material.GRAY_STAINED_GLASS_PANE));
        m.fill(Material.BLACK_STAINED_GLASS_PANE);
        p.openInventory(m.getInventory());
    }

    private static List<String> withJoin(Player p, List<String> lore, boolean queued) {
        List<String> l = new ArrayList<>(lore);
        l.add(Lang.t(p, queued ? "menu.ttt.leave" : "menu.choose"));
        return l;
    }

    private static ItemStack queued(Player p, ItemStack it, boolean queued) {
        return queued ? Items.glow(it) : it;
    }

    /** Language and flag. */
    /** The profile, settings, party and guide items in the hub inventory (top row), opened by clicking them there. */
    public static void inventoryItems(Player p) {
        RedlineCore pl = RedlineCore.get();
        PlayerData d = pl.data(p);
        var inv = p.getInventory();
        ItemStack head = Items.make(Material.PLAYER_HEAD, "<white><bold>" + p.getName(), Lang.lines(p, "menu.profile.lore",
                Rank.of(p).display(p), Text.fmt(d.coins), d.fishCaught, d.owned.size(), Cosmetics.collectible().size(),
                Levels.label(d), d.tttWins + d.bwWins + d.brWins + d.bbWins + d.plWins + d.duelWins + d.partyWins + d.pgWins));
        SkullMeta sm = (SkullMeta) head.getItemMeta();
        sm.setOwningPlayer(p);
        head.setItemMeta(sm);
        inv.setItem(10, Items.tag(head, "inv_profile"));
        inv.setItem(12, Items.tag(Items.make(Material.COMPARATOR, Lang.t(p, "menu.settings.name"), Lang.lines(p, "menu.settings.lore")), "inv_settings"));
        inv.setItem(14, Items.tag(Items.make(Material.CAKE, Lang.t(p, "menu.party.name"), Lang.lines(p, "menu.party.lore",
                pl.parties().inParty(p) ? Lang.t(p, "word.yes") : Lang.t(p, "word.no"))), "inv_party"));
        inv.setItem(16, Items.tag(Items.make(Material.KNOWLEDGE_BOOK, Lang.t(p, "menu.help.name"), Lang.lines(p, "menu.help.lore")), "inv_help"));
        // VIP: another player's skin, from a menu
        if (Vip.tier(p) > 0) inv.setItem(22, Items.tag(Items.glow(Items.make(Material.PAINTING, Lang.t(p, "skin.menu.item"), Lang.lines(p, "skin.menu.item.lore"))), "inv_skin"));
    }

    /** Famous skins to try with one click (the head shows each, the game fetches the picture by name). */
    private static final String[] SKIN_PICKS = {"Notch", "jeb_", "Dinnerbone", "Grumm", "Technoblade", "Dream", "Herobrine"};

    /** VIP skin menu: a few famous ones, any player by name, and back to your own. */
    public static void skinMenu(Player p) {
        RedlineCore pl = RedlineCore.get();
        if (Vip.tier(p) == 0) {
            Lang.msg(p, "vip.only");
            return;
        }
        Menu m = new Menu(4, Lang.t(p, "skin.menu.title"));
        for (int i = 0; i < SKIN_PICKS.length; i++) {
            String name = SKIN_PICKS[i];
            ItemStack head = Items.make(Material.PLAYER_HEAD, "<white><bold>" + name, Lang.lines(p, "skin.menu.pick.lore"));
            SkullMeta sm = (SkullMeta) head.getItemMeta();
            sm.setPlayerProfile(Bukkit.createProfile(name));
            head.setItemMeta(sm);
            m.set(10 + i, head, e -> { click(p); p.closeInventory(); pl.disguise().skinCommand(p, new String[]{name}); });
        }
        m.set(21, Items.make(Material.NAME_TAG, Lang.t(p, "skin.menu.custom"), Lang.lines(p, "skin.menu.custom.lore")),
                e -> { click(p); pl.chat().ask(p, "skin.menu.ask", n -> pl.disguise().skinCommand(p, new String[]{n.trim()})); });
        m.set(23, Items.make(Material.BARRIER, Lang.t(p, "skin.menu.reset"), Lang.lines(p, "skin.menu.reset.lore")),
                e -> { click(p); p.closeInventory(); pl.disguise().skinCommand(p, new String[]{"reset"}); });
        m.fill(Material.BLACK_STAINED_GLASS_PANE);
        p.openInventory(m.getInventory());
    }

    /** One of those was clicked: true when it was one of them. */
    public static boolean inventoryClick(Player p, String tag) {
        RedlineCore pl = RedlineCore.get();
        Runnable open = switch (tag == null ? "" : tag) {
            case "inv_profile" -> () -> Levels.menu(pl, p);
            case "inv_settings" -> () -> settings(p);
            case "inv_party" -> () -> pl.parties().menu(p);
            case "inv_help" -> () -> { p.closeInventory(); pl.help().open(p); };
            case "inv_skin" -> () -> skinMenu(p);
            default -> null;
        };
        if (open == null) return false;
        click(p);
        // the next tick: opening a menu inside the click event of another inventory is not allowed
        Bukkit.getScheduler().runTask(pl, open);
        return true;
    }

    public static void settings(Player p) {
        Menu m = new Menu(3, Lang.t(p, "menu.settings.name"));
        m.set(11, Items.make(Material.BOOK, Lang.t(p, "menu.language.name"), Lang.lines(p, "menu.language.lore")), e -> { click(p); language(p, false); });
        m.set(15, Items.make(Material.RED_BANNER, Lang.t(p, "menu.region.name"), Lang.lines(p, "menu.region.lore")), e -> { click(p); region(p, false); });
        // back to your own skin (for everyone; changing it is a VIP perk, in the skin menu)
        m.set(13, Items.make(Material.PLAYER_HEAD, Lang.t(p, "skin.menu.reset"), Lang.lines(p, "skin.settings.reset.lore")), e -> {
            click(p);
            p.closeInventory();
            RedlineCore.get().disguise().skinCommand(p, new String[]{"reset"});
        });
        m.set(22, Items.make(Material.ARROW, Lang.t(p, "word.back")), e -> game(p));
        m.fill(Material.BLACK_STAINED_GLASS_PANE);
        p.openInventory(m.getInventory());
    }

    // ---------------------------------------------------------------- map & server pickers

    /** Murder Mystery has one mode: join straight away (the map is voted in the game lobby). */
    public static void tttMaps(Player p) {
        RedlineCore pl = RedlineCore.get();
        p.closeInventory();
        if (pl.ttt().inQueue(p)) pl.ttt().leaveQueue(p);
        else pl.ttt().join(p);
    }

    /** One mode button: players waiting for it, a click joins (or leaves) it. */
    private static ItemStack modeItem(Player p, Material icon, String name, String loreKey, int waiting, boolean mine, Object... args) {
        List<String> lore = new ArrayList<>(Lang.lines(p, loreKey, args));
        lore.add("");
        lore.add(Lang.t(p, "mode.waiting", waiting));
        lore.add(Lang.t(p, "mode.vote"));
        lore.add(Lang.t(p, mine ? "menu.ttt.leave" : "menu.ttt.join"));
        ItemStack it = Items.make(icon, name, lore);
        return mine ? Items.glow(it) : it;
    }

    /** BedWars: Solos (8 x 1), Duos (4 x 2) or Quads (4 x 4). */
    public static void bwMaps(Player p) {
        RedlineCore pl = RedlineCore.get();
        Menu m = new Menu(3, Lang.t(p, "bw.modes.title"));
        var mine = pl.bedwars().of(p);
        int[] sizes = {1, 2, 4};
        Material[] icons = {Material.RED_BED, Material.LIME_BED, Material.LIGHT_BLUE_BED};
        for (int i = 0; i < sizes.length; i++) {
            int size = sizes[i];
            boolean queued = mine != null && mine.inQueue(p) && mine.mode() == size;
            ItemStack it = modeItem(p, icons[i], "<yellow><bold>BedWars " + eu.theredline.core.bw.BedWars.modeName(size), "bw.mode.lore." + size,
                    pl.bedwars().waiting(size), queued, size * eu.theredline.core.bw.BedWars.teamsFor(size));
            it.setAmount(size);
            m.set(11 + i * 2, it, e -> {
                click(p);
                p.closeInventory();
                if (queued) pl.bedwars().leaveQueue(p);
                else {
                    pl.bedwars().join(p, size);
                    if (pl.bedwars().inQueue(p)) Lang.msg(p, "mode.joined", "BedWars " + eu.theredline.core.bw.BedWars.modeName(size));
                }
            });
        }
        m.set(22, Items.make(Material.ARROW, Lang.t(p, "word.back")), e -> game(p));
        m.fill(Material.BLACK_STAINED_GLASS_PANE);
        p.openInventory(m.getInventory());
    }

    /** The Bridge: Solos (1v1) or Duos (2v2). */
    public static void brMenu(Player p) {
        RedlineCore pl = RedlineCore.get();
        Menu m = new Menu(3, Lang.t(p, "br.modes.title"));
        var mine = pl.bridge().of(p);
        Material[] icons = {Material.RED_TERRACOTTA, Material.BLUE_TERRACOTTA};
        for (int i = 0; i < 2; i++) {
            int size = i + 1;
            String name = "The Bridge " + eu.theredline.core.br.Bridge.modeName(size);
            boolean queued = mine != null && mine.inQueue(p) && mine.mode() == size;
            ItemStack it = modeItem(p, icons[i], "<red><bold>" + name, "br.mode.lore." + size, pl.bridge().waiting(size), queued);
            it.setAmount(size);
            m.set(11 + i * 4, it, e -> {
                click(p);
                p.closeInventory();
                if (queued) pl.bridge().leaveQueue(p);
                else {
                    pl.bridge().join(p, size);
                    if (pl.bridge().inQueue(p)) Lang.msg(p, "mode.joined", name);
                }
            });
        }
        m.set(22, Items.make(Material.ARROW, Lang.t(p, "word.back")), e -> game(p));
        m.fill(Material.BLACK_STAINED_GLASS_PANE);
        p.openInventory(m.getInventory());
    }

    /** Survival: choose a server. */
    public static void survivalServers(Player p) {
        RedlineCore pl = RedlineCore.get();
        Menu m = new Menu(3, Lang.t(p, "servers.title"));
        m.set(11, Items.make(Material.GRASS_BLOCK, Lang.t(p, "server.survival1.name"),
                Lang.lines(p, "server.survival1.lore", pl.survival().classicCount())), e -> {
            click(p);
            p.closeInventory();
            pl.survival().enter(p);
        });
        m.set(15, Bubble.icon(Lang.t(p, "server.bubble.name"), Lang.lines(p, "server.bubble.lore", pl.survival().bubbleCount())), e -> {
            click(p);
            p.closeInventory();
            pl.survival().enterBubble(p);
        });
        m.set(22, Items.make(Material.ARROW, Lang.t(p, "word.back")), e -> game(p));
        m.fill(Material.BLACK_STAINED_GLASS_PANE);
        p.openInventory(m.getInventory());
    }

    // ---------------------------------------------------------------- wardrobe

    static final Kind[] KINDS = {Kind.HAT, Kind.TRAIL, Kind.BOOTS, Kind.CAPE, Kind.MORPH, Kind.GADGET, Kind.CAGE, Kind.WIN_SOUND, Kind.WIN_ANIM, Kind.MUSIC};
    static final Material[] KIND_ICONS = {Material.GOLDEN_HELMET, Material.BLAZE_POWDER, Material.LEATHER_BOOTS, Material.ELYTRA, Material.CREEPER_HEAD, Material.FIREWORK_STAR,
            Material.GLASS, Material.JUKEBOX, Material.FIREWORK_ROCKET, Material.MUSIC_DISC_CAT};

    /** Wardrobe home: one button per category plus what you are wearing. */
    public static void wardrobe(Player p) {
        RedlineCore pl = RedlineCore.get();
        if (!pl.lobby().inMainLobby(p) && !pl.cosmetics().wardrobeHere(p)) {
            Lang.msg(p, "lobby.only");
            return;
        }
        PlayerData d = pl.data(p);
        Language l = Lang.of(p);
        Menu m = Menu.themed(PackArt.Theme.CRATE, 5, Lang.t(p, "wardrobe.title"));
        int[] slots = {10, 11, 12, 13, 14, 15, 16, 21, 22, 23};
        for (int i = 0; i < KINDS.length; i++) {
            Kind k = KINDS[i];
            List<Cosmetic> all = Cosmetics.ofKind(k);
            long owned = all.stream().filter(c -> Vip.owns(p, d, c.id())).count();
            Cosmetic on = Cosmetics.byId(current(d, k));
            ItemStack it = Items.make(KIND_ICONS[i], Lang.t(p, "wardrobe." + k.name().toLowerCase()),
                    Lang.lines(p, "wardrobe.category.lore", owned, all.size(), on == null ? Lang.t(p, "wardrobe.none") : on.coloredName(l)));
            if (on != null) Items.glow(it);
            m.set(slots[i], it, e -> { click(p); category(p, k); });
        }
        m.set(29, Items.make(Material.GOLD_INGOT, Lang.t(p, "wardrobe.coins", Text.fmt(d.coins)),
                Lang.t(p, "wardrobe.unlocked", d.owned.size(), Cosmetics.collectible().size())));
        m.set(31, Items.make(Material.BARRIER, Lang.t(p, "wardrobe.unequip")), e -> {
            d.hat = null;
            d.trail = null;
            d.gadget = null;
            d.boots = null;
            d.cape = null;
            d.morph = null;
            d.cage = null;
            d.badge = null;
            d.winSound = null;
            d.winAnim = null;
            d.music = null;
            pl.music().stop(p);
            pl.dataStore().markDirty();
            pl.names().refreshTarget(p);
            click(p);
            refreshWorn(p);
            wardrobe(p);
        });
        m.set(33, Items.make(Material.CHEST, Lang.t(p, "menu.crate.name"), Lang.t(p, "word.click.open")), e -> {
            click(p);
            pl.crates().openPreview(p);
        });
        m.set(36, Items.make(Material.ARROW, Lang.t(p, "word.back")), e -> { click(p); game(p); });
        m.fill(Material.GRAY_STAINED_GLASS_PANE);
        p.openInventory(m.getInventory());
    }

    /** All cosmetics of one category (locked ones show how to get them). */
    public static void category(Player p, Kind kind) {
        RedlineCore pl = RedlineCore.get();
        if (!pl.lobby().inMainLobby(p) && !pl.cosmetics().wardrobeHere(p)) {
            Lang.msg(p, "lobby.only");
            p.closeInventory();
            return;
        }
        PlayerData d = pl.data(p);
        Menu m = Menu.themed(PackArt.Theme.CRATE, 6, Lang.t(p, "wardrobe.title") + " <dark_gray>- " + Lang.t(p, "wardrobe." + kind.name().toLowerCase()).replaceAll("<[^>]+>", ""));
        // the same rarity side by side, from common up to relic
        List<Cosmetic> list = new java.util.ArrayList<>(Cosmetics.ofKind(kind));
        list.sort(java.util.Comparator.comparingInt(c -> c.rarity().ordinal()));
        int[] grid = {10, 11, 12, 13, 14, 15, 16, 19, 20, 21, 22, 23, 24, 25, 28, 29, 30, 31, 32, 33, 34, 37, 38, 39, 40, 41, 42, 43};
        for (int i = 0; i < Math.min(list.size(), grid.length); i++) {
            Cosmetic c = list.get(i);
            m.set(grid[i], icon(p, d, c), e -> {
                // right click on a win animation or sound you have: see / hear it first
                if (e.isRightClick() && Vip.owns(p, d, c.id()) && (c.kind() == Kind.WIN_ANIM || c.kind() == Kind.WIN_SOUND || c.kind() == Kind.MUSIC)) {
                    click(p);
                    if (c.kind() == Kind.MUSIC) pl.music().preview(p, c.id());
                    else if (c.kind() == Kind.WIN_SOUND) pl.victory().previewSound(p, c.id());
                    else pl.victory().preview(p, c.id(), d.winSound);
                } else toggle(p, d, c);
            });
        }
        m.set(49, Items.make(Material.ARROW, Lang.t(p, "word.back")), e -> { click(p); pl.victory().stopPreview(p); pl.music().stopPreview(p); wardrobe(p); });
        // the win sounds and the music: a button that silences the preview
        if (kind == Kind.WIN_SOUND || kind == Kind.MUSIC)
            m.set(53, Items.make(Material.NOTE_BLOCK, Lang.t(p, "wardrobe.sound.stop"), Lang.lines(p, "wardrobe.sound.stop.lore")), e -> {
                pl.victory().stopPreview(p);
                pl.music().stopPreview(p);
                Sfx.play(p, Sfx.CLICK, 0.4f, 0.8f);
            });
        m.fill(Material.GRAY_STAINED_GLASS_PANE);
        p.openInventory(m.getInventory());
    }

    /** A list of cosmetics in one menu (the Christmas collection preview). */
    public static void collection(Player p, List<Cosmetic> list, String title) {
        RedlineCore pl = RedlineCore.get();
        PlayerData d = pl.data(p);
        Menu m = new Menu(4, title);
        int[] grid = {10, 11, 12, 13, 14, 15, 16, 19, 20, 21, 22, 23, 24, 25};
        for (int i = 0; i < Math.min(list.size(), grid.length); i++) {
            Cosmetic c = list.get(i);
            m.set(grid[i], icon(p, d, c), e -> { if (Vip.owns(p, d, c.id())) toggle(p, d, c); });
        }
        m.set(31, Items.make(Material.ARROW, Lang.t(p, "word.back")), e -> { click(p); pl.crates().openPreview(p); });
        m.fill(Material.RED_STAINED_GLASS_PANE);
        p.openInventory(m.getInventory());
    }

    private static ItemStack icon(Player p, PlayerData d, Cosmetic c) {
        Language l = Lang.of(p);
        List<String> lore = new ArrayList<>(List.of(c.rarity().tag(l) + " " + c.kindLabel(l), "<dark_gray>" + c.desc(l)));
        if (Cosmetics.christmas(c)) lore.add(Lang.t(p, "crate.xmas.only"));
        if (Vip.PLUS_COSMETICS.contains(c.id()) && !d.owned.contains(c.id())) lore.add(Lang.t(p, Vip.owns(p, d, c.id()) ? "vip.cosmetic.plus" : "vip.cosmetic.plus.locked"));
        if (!Vip.owns(p, d, c.id())) {
            lore.addAll(Lang.lines(p, "wardrobe.locked.lore"));
            return Items.make(Material.GRAY_DYE, Lang.t(p, "wardrobe.locked", c.name(l)), lore);
        }
        boolean on = c.id().equals(current(d, c.kind()));
        lore.addAll(Lang.lines(p, on ? "wardrobe.equipped" : "wardrobe.equip"));
        if (c.kind() == Kind.WIN_ANIM || c.kind() == Kind.WIN_SOUND) lore.addAll(Lang.lines(p, c.kind() == Kind.WIN_ANIM ? "wardrobe.preview.anim" : "wardrobe.preview.sound"));
        ItemStack it = RedlineCore.get().cosmetics().displayItem(p, c);
        var meta = it.getItemMeta();
        meta.lore(lore.stream().map(Text::item).toList());
        it.setItemMeta(meta);
        return on ? Items.glow(it) : it;
    }

    private static String current(PlayerData d, Kind k) {
        return switch (k) {
            case HAT -> d.hat;
            case TRAIL -> d.trail;
            case BOOTS -> d.boots;
            case CAPE -> d.cape;
            case MORPH -> d.morph;
            case GADGET -> d.gadget;
            case CAGE -> d.cage;
            case BADGE -> d.badge;
            case WIN_SOUND -> d.winSound;
            case WIN_ANIM -> d.winAnim;
            case MUSIC -> d.music;
            case VOUCHER -> null;
        };
    }

    private static void refreshWorn(Player p) {
        refreshWorn(p, true);
    }

    /** Puts the choice on: only the worn pieces when {@code items} is false (a gadget needs the hotbar redone too). */
    private static void refreshWorn(Player p, boolean items) {
        RedlineCore pl = RedlineCore.get();
        boolean lobby = pl.lobby().isLobby(p.getWorld()) && !pl.ttt().isPlaying(p) && !pl.crates().inSession(p);
        if (lobby && items) pl.lobby().giveLobbyItems(p);
        else if (lobby || pl.duels().isWorld(p.getWorld()) && !pl.duels().fighting(p) || pl.casino().isCasino(p.getWorld())) pl.cosmetics().applyAll(p);
        // the client sometimes keeps a stale armour slot: send the inventory again next tick
        Bukkit.getScheduler().runTaskLater(pl, () -> { if (p.isOnline()) p.updateInventory(); }, 2L);
    }

    private static void toggle(Player p, PlayerData d, Cosmetic c) {
        RedlineCore pl = RedlineCore.get();
        if (!Vip.owns(p, d, c.id())) {
            Sfx.play(p, Sfx.ERROR, 0.7f, 1f);
            return;
        }
        String value = c.id().equals(current(d, c.kind())) ? null : c.id();
        switch (c.kind()) {
            case HAT -> d.hat = value;
            case TRAIL -> d.trail = value;
            case BOOTS -> d.boots = value;
            case CAPE -> d.cape = value;
            case MORPH -> d.morph = value;
            case GADGET -> d.gadget = value;
            case CAGE -> d.cage = value;
            case BADGE -> d.badge = value;
            case WIN_SOUND -> d.winSound = value;
            case WIN_ANIM -> d.winAnim = value;
            case MUSIC -> {
                d.music = value;
                pl.music().stopPreview(p);
                if (value == null) pl.music().stop(p);
            }
            case VOUCHER -> {}
        }
        pl.dataStore().markDirty();
        if (c.kind() == Kind.BADGE) pl.names().refreshTarget(p);
        p.playSound(p.getLocation(), c.kind() == Kind.MORPH && value != null ? Sound.ENTITY_ILLUSIONER_MIRROR_MOVE : Sound.ITEM_ARMOR_EQUIP_LEATHER, 0.8f, 1.2f);
        if (c.kind() == Kind.GADGET) {
            // only the gadget's hotbar slot changes: handing out the whole lobby inventory again used to take the
            // worn cosmetics off (they only came back after the gadget was used)
            Cosmetic g = Cosmetics.byId(d.gadget);
            boolean here = pl.lobby().isLobby(p.getWorld()) || pl.duels().isWorld(p.getWorld()) && !pl.duels().fighting(p);
            if (here && !pl.cosmetics().isOff(p)) p.getInventory().setItem(4, g == null ? null : pl.cosmetics().gadgetItem(p, g));
            refreshWorn(p, false);
        } else refreshWorn(p, false);
        category(p, c.kind());
    }
}
