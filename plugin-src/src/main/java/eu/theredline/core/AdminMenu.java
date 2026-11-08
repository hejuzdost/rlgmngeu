package eu.theredline.core;

import eu.theredline.core.Lang.Language;
import eu.theredline.core.Punishments.Dur;
import eu.theredline.core.Punishments.Entry;
import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.OfflinePlayer;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.SkullMeta;
import org.bukkit.scheduler.BukkitRunnable;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.Consumer;

/**
 * /admin: players (teleport, punish, ranks, coins), announcements and server controls.
 * Helpers can warn/mute/kick/freeze, moderators can also ban, admins can do everything.
 */
public final class AdminMenu {
    private static final int TIP_COUNT = 5;
    private final RedlineCore plugin;
    private int tipIndex;
    private boolean stopping;

    public AdminMenu(RedlineCore plugin) {
        this.plugin = plugin;
    }

    public void start() {
        plugin.getConfig().addDefault("maintenance", false);
        plugin.getConfig().addDefault("announcer.enabled", true);
        plugin.getConfig().addDefault("announcer.minutes", 5);

    }

    private void tip() {
        if (!plugin.getConfig().getBoolean("announcer.enabled") || Bukkit.getOnlinePlayers().isEmpty()) return;
        tipIndex = tipIndex % TIP_COUNT + 1;
        for (Player p : Bukkit.getOnlinePlayers()) p.sendMessage(Text.mm(Lang.t(p, "tip.prefix") + Lang.t(p, "tip." + tipIndex)));
    }

    private static void click(Player p) {
        Sfx.play(p, Sfx.CLICK, 0.6f, 1.2f);
    }

    private static ItemStack item(Player p, Material m, String nameKey, String loreKey, Object... args) {
        return Items.make(m, Lang.t(p, nameKey), loreKey == null ? List.of() : Lang.lines(p, loreKey, args));
    }

    private static boolean can(Player p, int level) {
        if (Rank.level(p) >= level) return true;
        Lang.msg(p, "cmd.noperm");
        Sfx.play(p, Sfx.ERROR, 0.7f, 1f);
        return false;
    }

    // ---------------------------------------------------------------- main

    /** One button of the panel. */
    private record Btn(ItemStack item, Consumer<org.bukkit.event.inventory.InventoryClickEvent> action) {
    }

    /**
     * The staff panel, one row per area (moderation, chat, games, server) with its name on the left.
     * Everybody sees only what their rank may use: helpers moderation and chat, admins everything.
     */
    public void open(Player p) {
        if (!can(p, Rank.STAFF)) return;
        boolean admin = Rank.level(p) >= Rank.ADMINISTRATOR;
        List<Object[]> rows = new ArrayList<>(); // {header material, header key, List<Btn>}

        List<Btn> mod = new ArrayList<>();
        mod.add(new Btn(item(p, Material.PLAYER_HEAD, "admin.players.name", "admin.players.lore"), e -> { click(p); players(p); }));
        mod.add(new Btn(item(p, Material.RECOVERY_COMPASS, "staff.search.name", "staff.search.lore"), e -> { click(p); plugin.staffTools().search(p); }));
        mod.add(new Btn(item(p, Material.WRITABLE_BOOK, "admin.reports.name", "admin.reports.lore", plugin.reports().open().size()), e -> { click(p); plugin.reports().list(p); }));
        mod.add(new Btn(item(p, Material.IRON_BARS, "admin.puns.name", "admin.puns.lore",
                plugin.punishments().activeBans().size(), plugin.punishments().activeMutes().size()), e -> { click(p); punishments(p); }));
        mod.add(new Btn(item(p, Material.SPYGLASS, "admin.ac.name", "admin.ac.lore", plugin.antiCheat().recent().size()), e -> { click(p); acLog(p); }));
        mod.add(new Btn(item(p, Material.SPIDER_EYE, "admin.bugs.name", "admin.bugs.lore"), e -> { click(p); p.closeInventory(); plugin.bugs().staff(p, new String[0]); }));
        mod.add(new Btn(item(p, Material.ENDER_EYE, "admin.duty.name", "admin.duty.lore"), e -> {
            click(p);
            p.closeInventory();
            plugin.duty().command(p, new String[0]);
        }));
        rows.add(new Object[]{Material.IRON_SWORD, "admin.sec.mod", mod});

        List<Btn> chat = new ArrayList<>();
        chat.add(new Btn(item(p, Material.BELL, "admin.ann.name", "admin.ann.lore"), e -> { click(p); announcements(p); }));
        String status = Lang.t(p, plugin.chat().globalMute() ? "word.on" : "word.off");
        chat.add(new Btn(item(p, Material.BOOK, "admin.chatmute.name", "admin.chatmute.lore", status), e -> {
            click(p);
            boolean now = !plugin.chat().globalMute();
            plugin.chat().setGlobalMute(now);
            Lang.broadcast(now ? "chat.mute.on" : "chat.mute.off", p.getName());
            open(p);
        }));
        chat.add(new Btn(item(p, Material.SPONGE, "admin.clearchat.name", null), e -> {
            click(p);
            p.closeInventory();
            net.kyori.adventure.text.Component blank = net.kyori.adventure.text.Component.text(" ");
            for (Player o : Bukkit.getOnlinePlayers()) for (int i = 0; i < 150; i++) o.sendMessage(blank);
            Lang.broadcast("chat.cleared", p.getName());
        }));
        chat.add(new Btn(item(p, Material.COMPASS, "admin.tp.name", "admin.tp.lore"), e -> { click(p); teleports(p); }));
        rows.add(new Object[]{Material.OAK_SIGN, "admin.sec.chat", chat});

        if (admin) {
            List<Btn> games = new ArrayList<>();
            games.add(new Btn(item(p, Material.WOODEN_AXE, "admin.edit.name", "admin.edit.lore"), e -> { click(p); if (can(p, Rank.ADMINISTRATOR)) editing(p); }));
            // the maps built with /buildmode
            games.add(new Btn(item(p, Material.SCAFFOLDING, "admin.buildmaps.name", "admin.buildmaps.lore", plugin.buildMode().list().size()), e -> {
                click(p);
                if (can(p, Rank.ADMINISTRATOR)) plugin.buildMode().menu(p);
            }));
            games.add(new Btn(item(p, Material.FIREWORK_ROCKET, "staff.events.name", "staff.events.lore"), e -> { click(p); plugin.staffTools().events(p); }));
            long ev = plugin.eventBoostLeft();
            games.add(new Btn(item(p, ev > 0 ? Material.BEACON : Material.EXPERIENCE_BOTTLE, "admin.boost.name", "admin.boost.lore",
                    ev > 0 ? "<green>x2 · " + Boosts.left(ev) : "<red>-"), e -> { click(p); if (can(p, Rank.ADMINISTRATOR)) eventBoost(p); }));
            rows.add(new Object[]{Material.GOLDEN_SWORD, "admin.sec.games", games});

            List<Btn> server = new ArrayList<>();
            server.add(new Btn(item(p, Material.COMMAND_BLOCK, "admin.server.name", "admin.server.lore"), e -> { click(p); if (can(p, Rank.ADMINISTRATOR)) server(p); }));
            server.add(promoButton(p));
            rows.add(new Object[]{Material.REDSTONE_TORCH, "admin.sec.server", server});
        }

        Menu m = Menu.themed(PackArt.Theme.ADMIN, rows.size() + 2, Lang.t(p, "admin.title"));
        Runtime rt = Runtime.getRuntime();
        long used = (rt.totalMemory() - rt.freeMemory()) / 1048576, max = rt.maxMemory() / 1048576;
        long up = java.lang.management.ManagementFactory.getRuntimeMXBean().getUptime() / 60000;
        List<String> info = new ArrayList<>(Lang.lines(p, "admin.info.lore",
                Bukkit.getOnlinePlayers().size(), Bukkit.getMaxPlayers(), String.format("%.1f", Math.min(20, Bukkit.getTPS()[0])),
                used, max, (up / 60) + "h " + (up % 60) + "m"));
        info.add("");
        info.addAll(Lang.lines(p, "admin.info.rank", Rank.of(p).display(p)));
        m.set(4, Items.make(Material.NETHER_STAR, Lang.t(p, "admin.info.name"), info));
        for (int r = 0; r < rows.size(); r++) {
            Object[] row = rows.get(r);
            int base = (r + 1) * 9;
            m.set(base, Items.make((Material) row[0], Lang.t(p, (String) row[1]), Lang.lines(p, row[1] + ".lore")));
            @SuppressWarnings("unchecked") List<Btn> btns = (List<Btn>) row[2];
            for (int i = 0; i < btns.size() && i < 7; i++) m.set(base + 2 + i, btns.get(i).item(), btns.get(i).action());
        }
        m.set((rows.size() + 1) * 9 + 4, Items.make(Material.BARRIER, Lang.t(p, "word.close")), e -> p.closeInventory());
        m.fill(Material.BLACK_STAINED_GLASS_PANE);
        p.openInventory(m.getInventory());
    }

    /** The launch event: free VIP for the first players (admins). */
    private Btn promoButton(Player p) {
        VipPromo promo = plugin.vipPromo();
        java.util.List<String> lore = new java.util.ArrayList<>(Lang.lines(p, "admin.promo.lore", promo.given(), promo.max(), promo.days(),
                Lang.t(p, promo.enabled() ? "admin.promo.on" : "admin.promo.off")));
        java.util.List<String> got = promo.list();
        if (!got.isEmpty()) {
            lore.add("");
            lore.add(Lang.t(p, "admin.promo.last"));
            for (int i = Math.max(0, got.size() - 8); i < got.size(); i++) lore.add("<dark_gray>• <white>" + got.get(i).split("\\|")[0]);
        }
        lore.add("");
        lore.add(Lang.t(p, promo.given() >= promo.max() ? "admin.promo.done" : promo.enabled() ? "admin.promo.click.off" : "admin.promo.click.on"));
        return new Btn(Items.make(promo.enabled() ? Material.GOLD_INGOT : Material.IRON_INGOT, Lang.t(p, "admin.promo.name"), lore), e -> {
            click(p);
            if (!can(p, Rank.ADMINISTRATOR) || promo.given() >= promo.max()) return;
            promo.setEnabled(!promo.enabled());
            open(p);
        });
    }

    /** Minigame editing: pick a game, then a map to edit (MapEdits); and the builds of Speed Builders. */
    private void editing(Player p) {
        Menu m = Menu.themed(PackArt.Theme.ADMIN, 4, Lang.t(p, "admin.edit.name"));
        int[] slots = {10, 11, 12, 13, 14, 15, 16, 20, 21, 22};
        for (int i = 0; i < MapEdits.GAMES.length; i++) {
            String g = MapEdits.GAMES[i];
            m.set(slots[i], Items.make(MapEdits.GAME_ICONS[i], "<white><bold>" + Lang.t(p, "medit.game." + g),
                    Lang.lines(p, "medit.game.lore." + (g.equals("bw") ? g : "any"), plugin.mapEdits().maps(g).size())), e -> {
                click(p);
                plugin.mapEdits().menu(p, g, () -> editing(p));
            });
        }
        m.set(23, Items.make(Material.SEA_LANTERN, "<aqua><bold>Speed Builders <gray>- " + Lang.t(p, "medit.spb.builds"), Lang.lines(p, "admin.edit.spb.lore", plugin.speedBuilds().all().size())), e -> {
            click(p);
            p.closeInventory();
            plugin.speedBuilders().first().openEditor(p);
        });
        m.set(24, Items.make(Material.DIAMOND_SWORD, "<red><bold>Duels <gray>- " + Lang.t(p, "duels.ed.short"), Lang.lines(p, "admin.edit.duels.lore")), e -> {
            click(p);
            plugin.duels().editMenu(p, () -> editing(p));
        });
        m.set(31, Items.make(Material.ARROW, Lang.t(p, "word.back")), e -> open(p));
        m.fill(Material.BLACK_STAINED_GLASS_PANE);
        p.openInventory(m.getInventory());
    }

    private void teleports(Player p) {
        Menu m = Menu.themed(PackArt.Theme.ADMIN, 3, Lang.t(p, "admin.tp.name"));
        Object[][] spots = {
                {Material.LODESTONE, "Lobby", plugin.lobby().spawn()},
                {Material.GRASS_BLOCK, "Survival spawn", plugin.survival().spawn()},
                {Material.GOLD_INGOT, "Casino", plugin.casino().spawn()},
                {Material.DIAMOND_SWORD, "PvP arena", plugin.duels().stands()},
                {Material.MUSIC_DISC_CAT, "Block Party", plugin.blockParty().first().balcony()},
                {Material.SNOW_BLOCK, "Parkour", Bukkit.getWorld(Parkour.WORLD) == null ? null : Bukkit.getWorld(Parkour.WORLD).getSpawnLocation()},
                {Material.BRICKS, "Build Battle", plugin.buildBattle().world() == null ? null : plugin.buildBattle().world().getSpawnLocation()},
                {Material.RED_TERRACOTTA, "The Bridge", plugin.bridge().world() == null ? null : plugin.bridge().world().getSpawnLocation()},
                {Material.DROPPER, "Tycoon", Bukkit.getWorld(Tycoon.WORLD) == null ? null : Bukkit.getWorld(Tycoon.WORLD).getSpawnLocation()}};
        int slot = 10;
        for (Object[] s : spots) {
            Location to = (Location) s[2];
            if (to == null) continue;
            m.set(slot++, Items.make((Material) s[0], "<white><bold>" + s[1], Lang.lines(p, "admin.tp.lore.one")), e -> {
                p.closeInventory();
                p.teleport(to);
            });
        }
        m.set(22, Items.make(Material.ARROW, Lang.t(p, "word.back")), e -> open(p));
        m.fill(Material.BLACK_STAINED_GLASS_PANE);
        p.openInventory(m.getInventory());
    }

    /** The latest anticheat flags; click one to open that player. */
    private void acLog(Player p) {
        Menu m = Menu.themed(PackArt.Theme.ADMIN, 6, Lang.t(p, "admin.ac.name"));
        List<AntiCheat.Flag> list = new ArrayList<>(plugin.antiCheat().recent());
        java.util.Collections.reverse(list);
        java.text.SimpleDateFormat fmt = new java.text.SimpleDateFormat("HH:mm:ss");
        for (int i = 0; i < list.size() && i < 45; i++) {
            AntiCheat.Flag f = list.get(i);
            Player t = Bukkit.getPlayer(f.player());
            m.set(i, Items.make(f.vl() >= 10 ? Material.RED_DYE : Material.YELLOW_DYE, "<white>" + f.name() + " <dark_gray>- <yellow>" + f.check(),
                    Lang.lines(p, "admin.ac.entry", fmt.format(new java.util.Date(f.time())), f.vl(), f.detail(), Lang.t(p, t != null ? "report.online" : "report.offline"))),
                    e -> {
                        if (e.isRightClick()) {
                            if (can(p, Rank.ADMINISTRATOR)) acClear(p, f.player(), f.name());
                        } else if (t != null) player(p, t);
                    });
        }
        if (list.isEmpty()) m.set(22, Items.make(Material.LIME_DYE, Lang.t(p, "admin.ac.empty")));
        m.set(49, Items.make(Material.ARROW, Lang.t(p, "word.back")), e -> open(p));
        if (!list.isEmpty()) m.set(53, Items.make(Material.TNT, Lang.t(p, "admin.ac.clear"), Lang.lines(p, "admin.ac.clear.lore")), e -> {
            click(p);
            if (can(p, Rank.ADMINISTRATOR)) acClear(p, null, null);
        });
        m.fill(Material.BLACK_STAINED_GLASS_PANE);
        p.openInventory(m.getInventory());
    }

    /** Are you sure? Everything when there is no player given, else just theirs. */
    private void acClear(Player p, java.util.UUID target, String name) {
        Menu m = Menu.themed(PackArt.Theme.ADMIN, 3, name == null ? Lang.t(p, "admin.ac.clear.title.all") : Lang.t(p, "admin.ac.clear.title", name));
        m.set(11, Items.make(Material.LIME_DYE, Lang.t(p, "admin.ac.clear.no")), e -> { click(p); acLog(p); });
        m.set(15, Items.glow(Items.make(Material.TNT, Lang.t(p, "admin.ac.clear.yes"), Lang.lines(p, "admin.ac.clear.warn"))), e -> {
            if (!can(p, Rank.ADMINISTRATOR)) return;
            click(p);
            if (name == null) plugin.antiCheat().clearLogs();
            else plugin.antiCheat().clearLogs(target, name);
            plugin.punishments().staff("staff.ac.cleared", l -> new Object[]{p.getName(), name == null ? Lang.t(l, "admin.ac.clear.everyone") : name});
            acLog(p);
        });
        m.fill(Material.GRAY_STAINED_GLASS_PANE);
        p.openInventory(m.getInventory());
    }

    // ---------------------------------------------------------------- players

    private ItemStack head(Player viewer, Player target, String loreKey, Object... args) {
        ItemStack head = Items.make(Material.PLAYER_HEAD, "<" + Rank.of(target).color + ">" + target.getName(), Lang.lines(viewer, loreKey, args));
        SkullMeta sm = (SkullMeta) head.getItemMeta();
        sm.setOwningPlayer(target);
        head.setItemMeta(sm);
        return head;
    }

    private String langName(Player viewer, Player target) {
        String code = plugin.data(target).lang;
        return code == null ? "-" : Lang.t(Language.of(code), "lang.name");
    }

    public void players(Player p) {
        List<Player> online = new ArrayList<>(Bukkit.getOnlinePlayers());
        online.sort(Comparator.comparingInt((Player o) -> -Rank.of(o).level).thenComparing(Player::getName, String.CASE_INSENSITIVE_ORDER));
        Menu m = Menu.themed(PackArt.Theme.ADMIN, 6, Lang.t(p, "admin.playerlist.title", online.size()));
        for (int i = 0; i < Math.min(45, online.size()); i++) {
            Player t = online.get(i);
            m.set(i, head(p, t, "admin.head.lore", Rank.of(t).display(p), langName(p, t), t.getWorld().getName(), t.getPing()),
                    e -> { click(p); player(p, t); });
        }
        m.set(49, Items.make(Material.ARROW, Lang.t(p, "word.back")), e -> open(p));
        m.fill(Material.GRAY_STAINED_GLASS_PANE);
        p.openInventory(m.getInventory());
    }

    public void player(Player p, Player t) {
        if (!t.isOnline()) {
            Lang.msg(p, "staff.offline");
            players(p);
            return;
        }
        PlayerData d = plugin.data(t);
        Menu m = Menu.themed(PackArt.Theme.ADMIN, 5, Lang.t(p, "admin.player.title", t.getName()));
        boolean muted = plugin.punishments().mute(t.getUniqueId()) != null;
        m.set(4, head(p, t, "admin.player.lore", Rank.of(t).display(p), langName(p, t), Text.fmt(d.coins), d.warnings,
                Lang.t(p, muted ? "word.yes" : "word.no"), t.getWorld().getName()));
        // only what this staff member may do to this player: punishing needs a lower rank than yours
        boolean over = p.equals(t) || Rank.level(t) < Rank.level(p) || Rank.level(p) >= 100;
        boolean admin = Rank.level(p) >= Rank.ADMINISTRATOR;
        List<Btn> act = new ArrayList<>(); // moving and punishing
        act.add(new Btn(item(p, Material.ENDER_PEARL, "admin.tp", null), e -> { p.teleport(t); p.closeInventory(); }));
        if (over) {
            act.add(new Btn(item(p, Material.LEAD, "admin.bring", null), e -> {
                if (!canPunish(p, t)) return;
                t.teleport(p);
                click(p);
            }));
            act.add(new Btn(item(p, Material.PACKED_ICE, "admin.freeze", null), e -> {
                if (!canPunish(p, t)) return;
                plugin.punishments().toggleFreeze(p, t);
                click(p);
            }));
            act.add(new Btn(item(p, Material.WRITABLE_BOOK, "admin.template", "admin.template.lore"), e -> {
                if (canPunish(p, t)) { click(p); templateMenu(p, t); }
            }));
            act.add(new Btn(item(p, Material.PAPER, "admin.warn", null), e -> {
                if (canPunish(p, t)) reason(p, t, "admin.warn", r -> { plugin.punishments().warn(p, t, r); player(p, t); });
            }));
        }
        if (muted) {
            act.add(new Btn(item(p, Material.MILK_BUCKET, "admin.unmute", null), e -> { plugin.punishments().unmute(p, t.getUniqueId(), t.getName()); player(p, t); }));
        } else if (over) {
            act.add(new Btn(item(p, Material.BOOK, "admin.mute", null), e -> {
                if (canPunish(p, t)) reason(p, t, "admin.mute", r -> duration(p, dur -> { plugin.punishments().mute(p, t, r, dur); player(p, t); }));
            }));
        }
        if (over) act.add(new Btn(item(p, Material.OAK_DOOR, "admin.kick", null), e -> {
            if (canPunish(p, t)) reason(p, t, "admin.kick", r -> { plugin.punishments().kick(p, t, r); players(p); });
        }));
        if (over && Rank.level(p) >= Rank.MODERATOR) act.add(new Btn(item(p, Material.BARRIER, "admin.ban", null), e -> {
            if (canPunish(p, t) && can(p, Rank.MODERATOR))
                reason(p, t, "admin.ban", r -> duration(p, dur -> { plugin.punishments().ban(p, t, r, dur); players(p); }));
        }));

        List<Btn> acc = new ArrayList<>(); // the account
        acc.add(new Btn(item(p, Material.BOOK, "staff.profile.name", "staff.profile.name.lore"), e -> {
            click(p);
            plugin.staffTools().profile(p, t.getUniqueId(), () -> player(p, t));
        }));
        // coins only as a reward with a reason (the same menu as /odmena), so every payout is logged the same way
        acc.add(new Btn(item(p, Material.GOLD_INGOT, "admin.reward", "admin.reward.lore"), e -> {
            click(p);
            plugin.staffRewards().menu(p, t.getUniqueId(), t.getName(), null);
        }));
        if (admin) {
            acc.add(new Btn(item(p, Material.NAME_TAG, "admin.rank", "admin.rank.lore", Rank.of(t).display(p)), e -> {
                if (can(p, Rank.ADMINISTRATOR)) ranks(p, t);
            }));
            acc.add(new Btn(item(p, Material.DIAMOND, "admin.vip", "admin.vip.lore", vipStatus(p, d)), e -> {
                if (can(p, Rank.ADMINISTRATOR)) vip(p, t);
            }));
            acc.add(new Btn(item(p, Material.ARMOR_STAND, "admin.cos", "admin.cos.lore", d.owned.size(), Cosmetics.collectible().size()), e -> {
                if (can(p, Rank.ADMINISTRATOR)) cosmetics(p, t);
            }));
        }
        m.set(18, Items.make(Material.IRON_SWORD, Lang.t(p, "admin.sec.punish"), List.of()));
        for (int i = 0; i < act.size() && i < 8; i++) m.set(19 + i, act.get(i).item(), act.get(i).action());
        m.set(27, Items.make(Material.CHEST, Lang.t(p, "admin.sec.account"), List.of()));
        for (int i = 0; i < acc.size() && i < 8; i++) m.set(28 + i, acc.get(i).item(), acc.get(i).action());
        m.set(40, Items.make(Material.ARROW, Lang.t(p, "word.back")), e -> players(p));
        m.fill(Material.GRAY_STAINED_GLASS_PANE);
        p.openInventory(m.getInventory());
    }

    // ---------------------------------------------------------------- event boost

    /** Double coins and XP for everyone: what runs now on top, the lengths in the middle, off and back below. */
    private void eventBoost(Player p) {
        Menu m = Menu.themed(PackArt.Theme.ADMIN, 4, Lang.t(p, "admin.boost.title"));
        long ev = plugin.eventBoostLeft();
        m.set(4, Items.make(ev > 0 ? Material.BEACON : Material.GLASS_BOTTLE, Lang.t(p, ev > 0 ? "admin.boost.now.on" : "admin.boost.now.off"),
                ev > 0 ? Lang.lines(p, "admin.boost.now.lore", Boosts.left(ev)) : List.of()));
        long[] lengths = {30, 60, 120, 360, 1440};
        Material[] icons = {Material.EXPERIENCE_BOTTLE, Material.EXPERIENCE_BOTTLE, Material.EMERALD, Material.DIAMOND, Material.NETHER_STAR};
        for (int i = 0; i < lengths.length; i++) {
            long min = lengths[i];
            m.set(11 + i, Items.make(icons[i], Lang.t(p, "admin.boost.pick", Boosts.left(min)), Lang.lines(p, "admin.boost.pick.lore")), e -> {
                plugin.eventBoost(2, min);
                plugin.punishments().staff("staff.boost", l -> new Object[]{p.getName(), Boosts.left(min)});
                open(p);
            });
        }
        if (ev > 0) m.set(22, Items.make(Material.BARRIER, Lang.t(p, "admin.boost.off")), e -> {
            plugin.eventBoost(1, 0);
            plugin.punishments().staff("staff.boost.off", l -> new Object[]{p.getName()});
            open(p);
        });
        m.set(31, Items.make(Material.ARROW, Lang.t(p, "word.back")), e -> open(p));
        m.fill(Material.GRAY_STAINED_GLASS_PANE);
        p.openInventory(m.getInventory());
    }

    // ---------------------------------------------------------------- cosmetics

    /** The wardrobe categories, with how much of each the player owns. */
    private void cosmetics(Player p, Player t) {
        if (!t.isOnline()) {
            Lang.msg(p, "staff.offline");
            players(p);
            return;
        }
        PlayerData d = plugin.data(t);
        Menu m = Menu.themed(PackArt.Theme.ADMIN, 3, Lang.t(p, "admin.cos.title", t.getName()));
        for (int i = 0; i < Menus.KINDS.length; i++) {
            Cosmetics.Kind k = Menus.KINDS[i];
            List<Cosmetics.Cosmetic> all = Cosmetics.ofKind(k);
            long owned = all.stream().filter(c -> d.owned.contains(c.id())).count();
            m.set(10 + i, Items.make(Menus.KIND_ICONS[i], Lang.t(p, "wardrobe." + k.name().toLowerCase()), Lang.t(p, "admin.cos.cat", owned, all.size())),
                    e -> { click(p); cosmeticKind(p, t, k); });
        }
        m.set(22, Items.make(Material.ARROW, Lang.t(p, "word.back")), e -> player(p, t));
        m.fill(Material.GRAY_STAINED_GLASS_PANE);
        p.openInventory(m.getInventory());
    }

    /** Every cosmetic of a kind: click gives it (or takes it away). */
    private void cosmeticKind(Player p, Player t, Cosmetics.Kind kind) {
        if (!t.isOnline()) {
            Lang.msg(p, "staff.offline");
            players(p);
            return;
        }
        PlayerData d = plugin.data(t);
        Language l = Lang.of(p);
        List<Cosmetics.Cosmetic> list = Cosmetics.ofKind(kind);
        Menu m = Menu.themed(PackArt.Theme.ADMIN, 6, Lang.t(p, "admin.cos.title", t.getName()));
        int[] grid = {10, 11, 12, 13, 14, 15, 16, 19, 20, 21, 22, 23, 24, 25, 28, 29, 30, 31, 32, 33, 34, 37, 38, 39, 40, 41, 42, 43};
        for (int i = 0; i < Math.min(list.size(), grid.length); i++) {
            Cosmetics.Cosmetic c = list.get(i);
            boolean has = d.owned.contains(c.id());
            ItemStack it = plugin.cosmetics().displayItem(p, c);
            var meta = it.getItemMeta();
            meta.lore(List.of(Text.item(c.rarity().tag(l) + " " + c.kindLabel(l)), Text.item(""),
                    Text.item(Lang.t(p, has ? "admin.cos.has" : "admin.cos.missing"))));
            it.setItemMeta(meta);
            m.set(grid[i], has ? Items.glow(it) : it, e -> {
                click(p);
                if (d.owned.contains(c.id())) {
                    d.owned.remove(c.id());
                    // take it off too, if they were wearing it
                    if (c.id().equals(d.hat)) d.hat = null;
                    if (c.id().equals(d.trail)) d.trail = null;
                    if (c.id().equals(d.boots)) d.boots = null;
                    if (c.id().equals(d.cape)) d.cape = null;
                    if (c.id().equals(d.morph)) d.morph = null;
                    if (c.id().equals(d.gadget)) d.gadget = null;
                    if (c.id().equals(d.cage)) d.cage = null;
                    if (c.id().equals(d.badge)) d.badge = null;
                    plugin.punishments().staff("staff.cos.take", lg -> new Object[]{p.getName(), t.getName(), c.coloredName(lg)});
                } else {
                    d.owned.add(c.id());
                    Lang.msg(t, "admin.cos.gift", c.coloredName(Lang.of(t)), c.rarity().tag(Lang.of(t)));
                    Sfx.play(t, Sfx.LEVELUP, 0.7f, 1.4f);
                    plugin.punishments().staff("staff.cos.give", lg -> new Object[]{p.getName(), t.getName(), c.coloredName(lg)});
                }
                plugin.dataStore().markDirty();
                plugin.names().refreshTarget(t);
                if (plugin.lobby().isLobby(t.getWorld()) && !plugin.busy(t)) plugin.lobby().giveLobbyItems(t);
                cosmeticKind(p, t, kind);
            });
        }
        m.set(48, Items.make(Material.LIME_DYE, Lang.t(p, "admin.cos.all")), e -> {
            click(p);
            int added = 0;
            for (Cosmetics.Cosmetic c : list) if (d.owned.add(c.id())) added++;
            plugin.dataStore().markDirty();
            if (added > 0) {
                Lang.msg(t, "admin.cos.giftall", added, Lang.t(t, "wardrobe." + kind.name().toLowerCase()));
                int n = added;
                plugin.punishments().staff("staff.cos.all", lg -> new Object[]{p.getName(), t.getName(), n, Lang.t(lg, "wardrobe." + kind.name().toLowerCase())});
            }
            cosmeticKind(p, t, kind);
        });
        m.set(49, Items.make(Material.ARROW, Lang.t(p, "word.back")), e -> cosmetics(p, t));
        m.fill(Material.GRAY_STAINED_GLASS_PANE);
        p.openInventory(m.getInventory());
    }

    // ---------------------------------------------------------------- timed VIP

    /** Per admin: VIP or VIP+, and whether it was bought (else a gift). */
    private final java.util.Map<java.util.UUID, Rank> vipTier = new java.util.HashMap<>();
    private final java.util.Set<java.util.UUID> vipGift = new java.util.HashSet<>();

    private String vipStatus(Player viewer, PlayerData d) {
        Rank perm = Rank.of(d.rank);
        if (perm != Rank.DEFAULT) return Lang.t(viewer, "admin.vip.perm", "<" + perm.color + ">" + Lang.t(viewer, perm.key()));
        Rank timed = Rank.timedVip(d);
        if (timed == Rank.DEFAULT) return Lang.t(viewer, "admin.vip.none");
        return Lang.t(viewer, "admin.vip.until", "<" + timed.color + ">" + (timed == Rank.VIP_PLUS ? "VIP+" : "VIP"), Vip.until(d.vipUntil), Vip.left(d.vipUntil));
    }

    private void vip(Player p, Player t) {
        if (!t.isOnline()) {
            Lang.msg(p, "staff.offline");
            players(p);
            return;
        }
        PlayerData d = plugin.data(t);
        Rank tier = vipTier.getOrDefault(p.getUniqueId(), Rank.VIP);
        boolean bought = !vipGift.contains(p.getUniqueId());
        Menu m = Menu.themed(PackArt.Theme.ADMIN, 5, Lang.t(p, "admin.vip.title", t.getName()));
        m.set(4, head(p, t, "admin.vip.head", vipStatus(p, d)));
        // what to give
        for (Rank r : new Rank[]{Rank.VIP, Rank.VIP_PLUS}) {
            ItemStack it = Items.make(r == Rank.VIP ? Material.DIAMOND : Material.NETHERITE_INGOT,
                    "<" + r.color + "><bold>" + (r == Rank.VIP ? "VIP" : "VIP+"), Lang.t(p, r == tier ? "admin.vip.selected" : "admin.vip.select"));
            m.set(r == Rank.VIP ? 11 : 12, r == tier ? Items.glow(it) : it, e -> { click(p); vipTier.put(p.getUniqueId(), r); vip(p, t); });
        }
        m.set(14, Items.make(bought ? Material.EMERALD : Material.CAKE, Lang.t(p, bought ? "admin.vip.bought" : "admin.vip.gift"), Lang.t(p, "admin.vip.mode.lore")), e -> {
            click(p);
            if (!vipGift.remove(p.getUniqueId())) vipGift.add(p.getUniqueId());
            vip(p, t);
        });
        m.set(15, Items.make(Material.BARRIER, Lang.t(p, "admin.vip.remove"), Lang.t(p, "admin.vip.remove.lore")), e -> {
            click(p);
            if (Rank.timedVip(d) == Rank.DEFAULT) return;
            plugin.vip().take(p.getName(), t);
            vip(p, t);
        });
        // how long: left click adds, right click takes away
        int[] days = {1, 3, 7, 14, 30, 90, 365};
        for (int i = 0; i < days.length; i++) {
            int n = days[i];
            m.set(28 + i, Items.make(Material.CLOCK, Lang.t(p, "admin.vip.days", n), Lang.lines(p, "admin.vip.days.lore", "<" + tier.color + ">" + (tier == Rank.VIP ? "VIP" : "VIP+"))), e -> {
                click(p);
                plugin.vip().addDays(p.getName(), t, tier, e.isRightClick() ? -n : n, bought);
                vip(p, t);
            });
        }
        m.set(40, Items.make(Material.ARROW, Lang.t(p, "word.back")), e -> player(p, t));
        m.fill(Material.GRAY_STAINED_GLASS_PANE);
        p.openInventory(m.getInventory());
    }

    private boolean canPunish(Player staff, Player target) {
        if (staff.equals(target) || Rank.level(target) < Rank.level(staff) || Rank.level(staff) >= 100) return true;
        Lang.msg(staff, "staff.cantpunish");
        Sfx.play(staff, Sfx.ERROR, 0.7f, 1f);
        return false;
    }

    /** The punishment follows from the reason and how many times it happened before, so that it is the same from everyone. */
    private void templateMenu(Player p, Player t) {
        Menu m = Menu.themed(PackArt.Theme.ADMIN, 3, Lang.t(p, "admin.template.title", t.getName()));
        Material[] icons = {Material.DIAMOND_SWORD, Material.MAGMA_CREAM, Material.PAPER, Material.OAK_SIGN, Material.FLINT_AND_STEEL, Material.ARMOR_STAND};
        Language l = Lang.of(p);
        for (int i = 0; i < Punishments.REASONS.size(); i++) {
            String key = Punishments.REASONS.get(i);
            Punishments.Step step = plugin.punishments().nextStep(t.getUniqueId(), key);
            m.set(10 + i, Items.make(icons[i], "<white>" + Lang.t(p, "pun.reason." + key), Lang.lines(p, "admin.template.step",
                    plugin.punishments().offences(t.getUniqueId(), key) + 1, step.label(l))), e -> {
                if (step.ban() && !can(p, Rank.MODERATOR)) return;
                click(p);
                p.closeInventory();
                plugin.punishments().applyTemplate(p.getName(), t, key);
                players(p);
            });
        }
        m.set(22, Items.make(Material.ARROW, Lang.t(p, "word.back")), e -> player(p, t));
        m.fill(Material.GRAY_STAINED_GLASS_PANE);
        p.openInventory(m.getInventory());
    }

    /** Pick a preset reason, or type a custom one in chat. */
    private void reason(Player p, Player t, String actionKey, Consumer<String> then) {
        reason(p, () -> player(p, t), actionKey, then);
    }

    /** Pick a preset reason, or type a custom one in chat ({@code back}: the arrow). */
    void reason(Player p, Runnable back, String actionKey, Consumer<String> then) {
        Menu m = Menu.themed(PackArt.Theme.ADMIN, 3, Lang.t(p, "admin.reason.title", Lang.t(p, actionKey).replaceAll("<[^>]+>", "")));
        Material[] icons = {Material.DIAMOND_SWORD, Material.MAGMA_CREAM, Material.PAPER, Material.OAK_SIGN, Material.FLINT_AND_STEEL, Material.ARMOR_STAND};
        for (int i = 0; i < Punishments.REASONS.size(); i++) {
            String key = Punishments.REASONS.get(i);
            m.set(10 + i, Items.make(icons[i], "<white>" + Lang.t(p, "pun.reason." + key)), e -> { click(p); then.accept("key:" + key); });
        }
        m.set(16, item(p, Material.WRITABLE_BOOK, "admin.reason.custom", "admin.reason.custom.lore"),
                e -> plugin.chat().ask(p, "input.what.reason", text -> then.accept("text:" + text)));
        m.set(22, Items.make(Material.ARROW, Lang.t(p, "word.back")), e -> back.run());
        m.fill(Material.GRAY_STAINED_GLASS_PANE);
        p.openInventory(m.getInventory());
    }

    void duration(Player p, Consumer<Dur> then) {
        Menu m = Menu.themed(PackArt.Theme.ADMIN, 3, Lang.t(p, "admin.duration.title"));
        Language l = Lang.of(p);
        Material[] icons = {Material.CLOCK, Material.CLOCK, Material.SUNFLOWER, Material.COMPASS, Material.RECOVERY_COMPASS, Material.BEDROCK};
        Dur[] durs = Dur.values();
        for (int i = 0; i < durs.length; i++) {
            Dur d = durs[i];
            m.set(10 + i + (i >= 3 ? 1 : 0), Items.make(icons[i], (d == Dur.PERM ? "<dark_red><bold>" : "<white>") + d.label(l)), e -> { click(p); then.accept(d); });
        }
        m.fill(Material.GRAY_STAINED_GLASS_PANE);
        p.openInventory(m.getInventory());
    }

    private void ranks(Player p, Player t) {
        Menu m = Menu.themed(PackArt.Theme.ADMIN, 3, Lang.t(p, "admin.rankmenu.title", t.getName()));
        Rank current = Rank.of(t);
        Rank[] all = Rank.values();
        for (int i = 0; i < all.length; i++) {
            Rank r = all[i];
            boolean allowed = Rank.level(p) >= 100 || r.level < Rank.level(p) && Rank.level(t) < Rank.level(p);
            ItemStack it = Items.make(r.icon, r.display(p) + (r.tag.isEmpty() ? "" : "  " + r.tag),
                    Lang.lines(p, r == current ? "admin.rank.current" : "admin.rank.click"));
            if (r == current) Items.glow(it);
            m.set(i < 9 ? i : 9 + i, it, e -> {
                if (!allowed) {
                    Lang.msg(p, "cmd.noperm");
                    return;
                }
                setRank(p.getName(), t, r);
                ranks(p, t);
            });
        }
        m.set(22, Items.make(Material.ARROW, Lang.t(p, "word.back")), e -> player(p, t));
        m.fill(Material.GRAY_STAINED_GLASS_PANE);
        p.openInventory(m.getInventory());
    }

    /** Used by the menu and by /rank (also from the console). */
    public void setRank(String by, OfflinePlayer target, Rank r) {
        PlayerData d = plugin.dataStore().get(target.getUniqueId());
        d.rank = r == Rank.DEFAULT ? null : r.name();
        plugin.dataStore().markDirty();
        plugin.perms().sync(target.getUniqueId(), r);
        plugin.discord().sync(d);
        Player online = target.getPlayer();
        if (online != null) {
            plugin.names().refreshTarget(online);
            plugin.lobby().refreshSidebar(online);
            Lang.msg(online, "rank.set.you", r.display(online));
            Sfx.play(online, Sfx.LEVELUP, 0.7f, 1.4f);
        }
        String name = target.getName() == null ? d.name : target.getName();
        plugin.punishments().staff("staff.rank", l -> new Object[]{by, name, "<" + r.color + ">" + Lang.t(l, r.key())});
    }

    // ---------------------------------------------------------------- punishments list

    public void punishments(Player p) {
        Menu m = Menu.themed(PackArt.Theme.ADMIN, 6, Lang.t(p, "admin.puns.title"));
        Language l = Lang.of(p);
        List<Entry> all = new ArrayList<>(plugin.punishments().activeBans());
        all.addAll(plugin.punishments().activeMutes());
        for (int i = 0; i < Math.min(45, all.size()); i++) {
            Entry en = all.get(i);
            boolean ban = en.type().equals("ban");
            m.set(i, Items.make(ban ? Material.BARRIER : Material.BOOK, "<white>" + en.name(),
                    Lang.lines(p, "admin.pun.lore", Lang.t(l, ban ? "pun.type.ban" : "pun.type.mute"),
                            Punishments.reasonText(l, en.reason()), en.by(), Punishments.expires(l, en))), e -> {
                if (ban) {
                    if (!can(p, Rank.MODERATOR)) return;
                    plugin.punishments().unban(p, en.target(), en.name());
                } else {
                    plugin.punishments().unmute(p, en.target(), en.name());
                }
                click(p);
                punishments(p);
            });
        }
        m.set(49, Items.make(Material.ARROW, Lang.t(p, "word.back")), e -> open(p));
        m.fill(Material.GRAY_STAINED_GLASS_PANE);
        p.openInventory(m.getInventory());
    }

    // ---------------------------------------------------------------- announcements

    public void announcements(Player p) {
        Menu m = Menu.themed(PackArt.Theme.ADMIN, 3, Lang.t(p, "admin.ann.title"));
        m.set(11, item(p, Material.OAK_SIGN, "admin.ann.chat.name", "admin.ann.chat.lore"),
                e -> plugin.chat().ask(p, "input.what.announcement", text -> announce(text, false)));
        m.set(15, item(p, Material.GLOW_ITEM_FRAME, "admin.ann.title.name", "admin.ann.title.lore"),
                e -> plugin.chat().ask(p, "input.what.announcement", text -> announce(text, true)));
        m.set(22, Items.make(Material.ARROW, Lang.t(p, "word.back")), e -> open(p));
        m.fill(Material.GRAY_STAINED_GLASS_PANE);
        p.openInventory(m.getInventory());
    }

    /** Staff-typed text, shown to everyone (MiniMessage colours allowed). */
    private void announce(String text, boolean title) {
        for (Player o : Bukkit.getOnlinePlayers()) show(o, text, title);
    }

    /** A preset announcement, shown to everyone in their own language. */
    private void announceKey(String key) {
        for (Player o : Bukkit.getOnlinePlayers()) show(o, Lang.t(o, key), true);
    }

    private void show(Player o, String text, boolean title) {
        o.sendMessage(Text.mm(""));
        o.sendMessage(Text.mm(Lang.t(o, "ann.prefix") + " <dark_gray>» <white>" + text));
        o.sendMessage(Text.mm(""));
        Sfx.play(o, Sfx.NOTIFY, 1f, 1f);
        if (title) {
            o.showTitle(Title.title(Text.mm(Lang.t(o, "ann.prefix")), Text.mm("<white>" + text),
                    Title.Times.times(Duration.ofMillis(300), Duration.ofSeconds(5), Duration.ofMillis(800))));
        }
    }

    // ---------------------------------------------------------------- server

    public void server(Player p) {
        Menu m = Menu.themed(PackArt.Theme.ADMIN, 3, Lang.t(p, "admin.server.title"));
        boolean maint = plugin.getConfig().getBoolean("maintenance");
        m.set(11, item(p, maint ? Material.REDSTONE_BLOCK : Material.IRON_BLOCK, "admin.maint.name", "admin.maint.lore",
                Lang.t(p, maint ? "word.on" : "word.off")), e -> {
            toggleMaintenance();
            server(p);
        });
        m.set(15, item(p, Material.TNT, "admin.stop.name", "admin.stop.lore"), e -> confirm(p, this::restartAndComeBack));
        boolean ac = plugin.getConfig().getBoolean("anticheat.enabled", true);
        m.set(10, item(p, ac ? Material.SHIELD : Material.BARRIER, "admin.actoggle.name", "admin.actoggle.lore", Lang.t(p, ac ? "word.on" : "word.off")), e -> {
            plugin.getConfig().set("anticheat.enabled", !ac);
            plugin.saveConfig();
            click(p);
            server(p);
        });
        m.set(13, item(p, Material.CLOCK, "staff.restart.name", "staff.restart.lore",
                Lang.t(p, plugin.staffTools().restartPlanned() ? "word.on" : "word.off")), e -> { click(p); plugin.staffTools().restartMenu(p); });
        m.set(22, Items.make(Material.ARROW, Lang.t(p, "word.back")), e -> open(p));
        m.fill(Material.GRAY_STAINED_GLASS_PANE);
        p.openInventory(m.getInventory());
    }

    private void confirm(Player p, Runnable then) {
        Menu m = Menu.themed(PackArt.Theme.ADMIN, 3, Lang.t(p, "admin.confirm.title"));
        m.set(11, Items.make(Material.LIME_CONCRETE, Lang.t(p, "admin.confirm.yes")), e -> { p.closeInventory(); then.run(); });
        m.set(15, Items.make(Material.RED_CONCRETE, Lang.t(p, "admin.confirm.no")), e -> server(p));
        m.fill(Material.GRAY_STAINED_GLASS_PANE);
        p.openInventory(m.getInventory());
    }

    /** Maintenance on or off: true when it is now on. */
    boolean toggleMaintenance() {
        boolean on = !plugin.getConfig().getBoolean("maintenance");
        plugin.getConfig().set("maintenance", on);
        plugin.saveConfig();
        plugin.punishments().staff(on ? "admin.maint.on" : "admin.maint.off", l -> new Object[0]);
        if (on) plugin.punishments().kickNonStaff();
        return on;
    }

    /** A stop that start.bat turns into a new start: it looks for this file. */
    void restartAndComeBack() {
        try {
            new java.io.File(Bukkit.getWorldContainer(), "restart.flag").createNewFile();
        } catch (java.io.IOException ex) {
            plugin.getLogger().warning("Could not ask for a restart: " + ex);
        }
        restart();
    }

    void restart() {
        if (stopping) return;
        stopping = true;
        new BukkitRunnable() {
            int left = 10;

            @Override
            public void run() {
                if (left <= 0) {
                    cancel();
                    Bukkit.shutdown();
                    return;
                }
                if (left == 10 || left <= 5) {
                    for (Player o : Bukkit.getOnlinePlayers()) {
                        Lang.msg(o, "server.stopping", left);
                        o.playSound(o.getLocation(), Sound.BLOCK_NOTE_BLOCK_BASS, 1f, 0.8f);
                    }
                }
                left--;
            }
        }.runTaskTimer(plugin, 0L, 20L);
    }
}
