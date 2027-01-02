package eu.theredline.core;

import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.OfflinePlayer;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.entity.Item;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.SkullMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.scheduler.BukkitTask;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.text.SimpleDateFormat;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.EnumMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

/**
 * More for the staff panel: a player's profile (stats, accounts on the same IP, team notes) for online
 * and offline players alike, the events (drop party at the spawn, a Duels tournament) and a restart
 * planned a few minutes ahead.  never shown.
 */
public final class StaffTools implements Listener {
    private static final int MAX_IPS = 10;
    private final RedlineCore plugin;
    private final SimpleDateFormat dateFmt = new SimpleDateFormat("dd.MM.yyyy HH:mm");

    public StaffTools(RedlineCore plugin) {
        this.plugin = plugin;
    }

    private static void click(Player p) {
        Sfx.play(p, Sfx.CLICK, 0.6f, 1.2f);
    }

    private static boolean can(Player p, int level) {
        if (Rank.level(p) >= level) return true;
        Lang.msg(p, "cmd.noperm");
        Sfx.play(p, Sfx.ERROR, 0.7f, 1f);
        return false;
    }

    // ---------------------------------------------------------------- IPs and last seen

    static String hash(String ip) {
        try {
            byte[] h = MessageDigest.getInstance("SHA-256").digest(("rlgmng:" + ip).getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < 8; i++) sb.append(String.format("%02x", h[i]));
            return sb.toString();
        } catch (Exception e) {
            return Integer.toHexString(ip.hashCode());
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onJoin(PlayerJoinEvent e) {
        Player p = e.getPlayer();
        PlayerData d = plugin.data(p);
        d.lastSeen = System.currentTimeMillis();
        plugin.dataStore().markDirty();
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        plugin.data(e.getPlayer()).lastSeen = System.currentTimeMillis();
        plugin.dataStore().markDirty();
    }

    private String name(UUID u) {
        PlayerData d = plugin.dataStore().peek(u);
        if (d != null && !d.name.isEmpty()) return d.name;
        String n = Bukkit.getOfflinePlayer(u).getName();
        return n == null ? u.toString().substring(0, 8) : n;
    }

    /** {@code title}: the item's name, with colours. */
    ItemStack head(UUID u, String title, List<String> lore) {
        ItemStack head = Items.make(Material.PLAYER_HEAD, title, lore);
        SkullMeta sm = (SkullMeta) head.getItemMeta();
        Heads.owner(sm, u, name(u));
        head.setItemMeta(sm);
        return head;
    }

    private String seen(Player viewer, UUID u, PlayerData d) {
        if (Bukkit.getPlayer(u) != null) return Lang.t(viewer, "staff.profile.online");
        return d.lastSeen == 0 ? "?" : dateFmt.format(new Date(d.lastSeen));
    }

    // ---------------------------------------------------------------- the last 50 who left

    private static final int OFFLINE = 50;

    /** Who was here last and is not any more, newest first: a click opens the profile, a right click (admins) the ranks. */
    public void offline(Player p) {
        if (!can(p, Rank.STAFF)) return;
        // a name can have an older record under another UUID: the one used last counts
        Map<String, Map.Entry<UUID, PlayerData>> byName = new java.util.HashMap<>();
        for (Map.Entry<UUID, PlayerData> e : plugin.dataStore().all().entrySet()) {
            PlayerData d = e.getValue();
            if (d.lastSeen == 0 || d.name == null || d.name.isEmpty() || Bukkit.getPlayerExact(d.name) != null) continue;
            byName.merge(d.name.toLowerCase(java.util.Locale.ROOT), e, (a, b) -> a.getValue().lastSeen >= b.getValue().lastSeen ? a : b);
        }
        List<Map.Entry<UUID, PlayerData>> list = byName.values().stream()
                .sorted(java.util.Comparator.comparingLong((Map.Entry<UUID, PlayerData> e) -> -e.getValue().lastSeen)).limit(OFFLINE).toList();
        boolean admin = Rank.level(p) >= Rank.ADMINISTRATOR;
        Menu m = Menu.paint(p, PackArt.Theme.ADMIN, 6, Lang.t(p, "admin.offline.title", list.size()));
        for (int i = 0; i < list.size(); i++) {
            UUID u = list.get(i).getKey();
            PlayerData d = list.get(i).getValue();
            Rank rank = Rank.of(d.rank) == Rank.DEFAULT ? Rank.timedVip(d) : Rank.of(d.rank);
            List<String> lore = new ArrayList<>(Lang.lines(p, "admin.offline.lore", rank.display(p), dateFmt.format(new Date(d.lastSeen)), ago(d.lastSeen),
                    d.playMinutes / 60 + "h " + d.playMinutes % 60 + "m", Text.fmt(d.coins)));
            if (plugin.punishments().ban(u) != null) lore.add(Lang.t(p, "admin.offline.banned"));
            lore.add("");
            lore.addAll(Lang.lines(p, admin ? "admin.offline.click.admin" : "admin.offline.click"));
            m.set(i, head(u, "<" + rank.color + ">" + d.name, lore), e -> {
                if (admin && e.isRightClick()) ranks(p, u, () -> offline(p));
                else profile(p, u, () -> offline(p));
            });
        }
        if (list.isEmpty()) m.set(22, Menu.none(Lang.t(p, "admin.offline.empty")));
        m.set(51, Items.make(Material.RECOVERY_COMPASS, Lang.t(p, "staff.search.name"), Lang.lines(p, "staff.search.lore")), e -> search(p));
        m.set(53, Items.make(Material.ARROW, Lang.t(p, "word.back")), e -> plugin.admin().open(p));
        m.fill(Material.GRAY_STAINED_GLASS_PANE);
        p.openInventory(m.getInventory());
    }

    /** "3d 4h", "2h 10m", "5m" since then. */
    private static String ago(long at) {
        long min = Math.max(0, System.currentTimeMillis() - at) / 60_000, h = min / 60, d = h / 24;
        return d > 0 ? d + "d " + h % 24 + "h" : h > 0 ? h + "h " + min % 60 + "m" : min + "m";
    }

    // ---------------------------------------------------------------- the profile

    /** Type a name: the profile of anyone who has ever played here. */
    public void search(Player p) {
        plugin.chat().ask(p, "staff.search.ask", text -> {
            UUID u = plugin.dataStore().find(text.trim());
            if (u == null) {
                Lang.msg(p, "staff.search.none", text.trim());
                return;
            }
            profile(p, u, () -> plugin.admin().open(p));
        });
    }

    public void profile(Player p, UUID u, Runnable back) {
        if (!can(p, Rank.STAFF)) return;
        PlayerData d = plugin.dataStore().peek(u);
        if (d == null) {
            Lang.msg(p, "staff.search.none", u);
            return;
        }
        String name = name(u);
        Player online = Bukkit.getPlayer(u);
        Rank rank = Rank.of(d.rank) == Rank.DEFAULT ? Rank.timedVip(d) : Rank.of(d.rank);
        Punishments.Entry ban = plugin.punishments().ban(u), mute = plugin.punishments().mute(u);
        Menu m = Menu.paint(p, PackArt.Theme.ADMIN, 5, Lang.t(p, "staff.profile.title", name));
        List<String> about = new ArrayList<>(Lang.lines(p, "staff.profile.lore", rank == Rank.DEFAULT ? "-" : rank.display(p),
                Text.fmt(d.coins), d.level, DuelRank.label(p, d), d.playMinutes / 60 + "h " + d.playMinutes % 60 + "m", seen(p, u, d),
                d.warnings, ban == null ? Lang.t(p, "word.no") : "<red>" + Punishments.remaining(Lang.of(p), ban),
                mute == null ? Lang.t(p, "word.no") : "<red>" + Punishments.remaining(Lang.of(p), mute)));
        if (!d.chatProof.isEmpty()) {
            about.add("");
            about.add(Lang.t(p, "automod.proof.profile"));
            about.addAll(ChatProof.lines(Lang.of(p), d.chatProof));
        }
        m.set(4, head(u, "<" + rank.color + ">" + name, about));
        m.set(19, Items.make(Material.BOOK, Lang.t(p, "staff.stats.name"), Lang.lines(p, "staff.stats.lore",
                d.bwWins, d.bwGames, d.bwFinalKills, d.bwBeds,
                d.plWins, d.plGames, d.bbWins, d.bbGames, d.sbWins, d.sbGames, d.duelWins, d.duelLosses,
                d.cratesOpened)));
        String last = d.notes.isEmpty() ? "-" : note(d.notes.get(d.notes.size() - 1))[2];
        m.set(21, Items.make(Material.WRITABLE_BOOK, Lang.t(p, "staff.notes.name"), Lang.lines(p, "staff.notes.lore", d.notes.size(), last)),
                e -> { click(p); notes(p, u, back); });

        if (online != null) {
            m.set(23, Items.glow(Items.make(Material.PLAYER_HEAD, Lang.t(p, "staff.profile.manage"), Lang.lines(p, "staff.profile.manage.lore"))),
                    e -> { click(p); plugin.admin().player(p, online); });
        } else {
            OfflinePlayer off = Bukkit.getOfflinePlayer(u);
            if (ban == null) m.set(23, Items.make(Material.BARRIER, Lang.t(p, "admin.ban")), e -> {
                if (canPunish(p, d) && can(p, Rank.MODERATOR))
                    plugin.admin().reason(p, () -> profile(p, u, back), "admin.ban",
                            r -> plugin.admin().duration(p, dur -> { plugin.punishments().ban(p, off, r, dur); profile(p, u, back); }));
            });
            else m.set(23, Items.make(Material.LIME_DYE, Lang.t(p, "staff.unban.btn")), e -> {
                if (can(p, Rank.MODERATOR)) { plugin.punishments().unban(p, u, name); profile(p, u, back); }
            });
            if (mute == null) m.set(24, Items.make(Material.BOOK, Lang.t(p, "admin.mute")), e -> {
                if (canPunish(p, d))
                    plugin.admin().reason(p, () -> profile(p, u, back), "admin.mute",
                            r -> plugin.admin().duration(p, dur -> { plugin.punishments().mute(p, off, r, dur); profile(p, u, back); }));
            });
            else m.set(24, Items.make(Material.MILK_BUCKET, Lang.t(p, "admin.unmute")), e -> { plugin.punishments().unmute(p, u, name); profile(p, u, back); });
            m.set(25, Items.make(Material.NAME_TAG, Lang.t(p, "admin.rank"), Lang.lines(p, "admin.rank.lore", rank.display(p))), e -> {
                if (can(p, Rank.ADMINISTRATOR)) ranks(p, u, () -> profile(p, u, back));
            });
            m.set(32, Items.make(Material.GOLD_INGOT, Lang.t(p, "admin.reward"), Lang.lines(p, "admin.reward.lore")),
                    e -> { click(p); plugin.staffRewards().menu(p, u, name, null); });
            if (Rank.level(p) >= Rank.ADMINISTRATOR) {
                m.set(33, Items.make(Material.DIAMOND, Lang.t(p, "admin.vip"), Lang.lines(p, "admin.vip.lore", plugin.admin().vipStatus(p, d))),
                        e -> { click(p); plugin.admin().vip(p, u, () -> profile(p, u, back)); });
                m.set(34, Items.make(Material.ARMOR_STAND, Lang.t(p, "admin.cos"), Lang.lines(p, "admin.cos.lore", d.owned.size(), Cosmetics.collectible().size())),
                        e -> { click(p); plugin.admin().cosmetics(p, u, () -> profile(p, u, back)); });
            }
        }
        m.set(40, Items.make(Material.ARROW, Lang.t(p, "word.back")), e -> back.run());
        m.fill(Material.GRAY_STAINED_GLASS_PANE);
        p.openInventory(m.getInventory());
    }

    private boolean canPunish(Player staff, PlayerData target) {
        if (Rank.level(staff) >= 100 || Rank.of(target.rank).level < Rank.level(staff)) return true;
        Lang.msg(staff, "staff.cantpunish");
        Sfx.play(staff, Sfx.ERROR, 0.7f, 1f);
        return false;
    }

    /** The rank of anyone, online or not ({@code back}: the arrow). */
    void ranks(Player p, UUID u, Runnable back) {
        if (!can(p, Rank.ADMINISTRATOR)) return;
        PlayerData d = plugin.dataStore().peek(u);
        if (d == null) {
            back.run();
            return;
        }
        Menu m = Menu.paint(p, PackArt.Theme.ADMIN, 3, Lang.t(p, "admin.rankmenu.title", name(u)));
        Rank current = Rank.of(d.rank);
        Rank[] all = Rank.values();
        for (int i = 0; i < all.length; i++) {
            Rank r = all[i];
            boolean allowed = Rank.level(p) >= 100 || r.level < Rank.level(p) && current.level < Rank.level(p);
            ItemStack it = Items.make(r.icon, r.display(p), Lang.lines(p, r == current ? "admin.rank.current" : "admin.rank.click"));
            if (r == current) Items.glow(it);
            m.set(i < 9 ? i : 9 + i, it, e -> {
                if (!allowed) {
                    Lang.msg(p, "cmd.noperm");
                    return;
                }
                plugin.admin().setRank(p.getName(), Bukkit.getOfflinePlayer(u), r);
                ranks(p, u, back);
            });
        }
        m.set(22, Items.make(Material.ARROW, Lang.t(p, "word.back")), e -> back.run());
        m.fill(Material.GRAY_STAINED_GLASS_PANE);
        p.openInventory(m.getInventory());
    }

    /** "time|by|text" */
    private static String[] note(String s) {
        String[] parts = s.split("\\|", 3);
        return parts.length == 3 ? parts : new String[]{"0", "?", s};
    }

    private void notes(Player p, UUID u, Runnable back) {
        PlayerData d = plugin.dataStore().peek(u);
        Menu m = Menu.paint(p, PackArt.Theme.ADMIN, 6, Lang.t(p, "staff.notes.title", name(u)));
        for (int i = 0; i < Math.min(45, d.notes.size()); i++) {
            int index = d.notes.size() - 1 - i;
            String[] n = note(d.notes.get(index));
            String when = dateFmt.format(new Date(Long.parseLong(n[0])));
            List<String> lore = new ArrayList<>();
            for (String line : wrap(n[2], 34)) lore.add("<white>" + line);
            lore.addAll(Lang.lines(p, "staff.notes.entry", n[1], when));
            m.set(i, Items.make(Material.PAPER, "<yellow>" + n[1] + " <dark_gray>· <gray>" + when, lore), e -> {
                if (!e.isRightClick()) return;
                if (!n[1].equals(p.getName()) && Rank.level(p) < Rank.ADMINISTRATOR) {
                    Lang.msg(p, "cmd.noperm");
                    return;
                }
                if (index < d.notes.size()) d.notes.remove(index);
                plugin.dataStore().markDirty();
                notes(p, u, back);
            });
        }
        m.set(49, Items.glow(Items.make(Material.LIME_DYE, Lang.t(p, "staff.notes.add"), Lang.lines(p, "staff.notes.add.lore"))),
                e -> plugin.chat().ask(p, "staff.notes.ask", text -> {
                    d.notes.add(System.currentTimeMillis() + "|" + p.getName() + "|" + text.replace("|", "/"));
                    plugin.dataStore().markDirty();
                    Lang.msg(p, "staff.notes.added", name(u));
                    notes(p, u, back);
                }));
        m.set(48, Items.make(Material.ARROW, Lang.t(p, "word.back")), e -> profile(p, u, back));
        m.fill(Material.GRAY_STAINED_GLASS_PANE);
        p.openInventory(m.getInventory());
    }

    private static List<String> wrap(String s, int width) {
        List<String> out = new ArrayList<>();
        StringBuilder line = new StringBuilder();
        for (String w : s.split(" ")) {
            if (line.length() + w.length() + 1 > width && !line.isEmpty()) {
                out.add(line.toString());
                line.setLength(0);
            }
            line.append(line.isEmpty() ? "" : " ").append(w);
        }
        if (!line.isEmpty()) out.add(line.toString());
        return out;
    }

    // ---------------------------------------------------------------- events

    public void events(Player p) {
        if (!can(p, Rank.ADMINISTRATOR)) return;
        Menu m = Menu.paint(p, PackArt.Theme.ADMIN, 3, Lang.t(p, "staff.events.title"));
        m.set(10, Items.make(Material.GOLD_NUGGET, Lang.t(p, "staff.drop.name"), Lang.lines(p, "staff.drop.lore")), e -> {
            click(p);
            p.closeInventory();
            dropParty(p);
        });
        m.set(12, Items.make(Material.SUNFLOWER, Lang.t(p, "staff.coinparty.name"), Lang.lines(p, "staff.coinparty.lore", plugin.lobby().world().getPlayers().size() * COIN_PARTY_PER_PLAYER)), e -> {
            click(p);
            p.closeInventory();
            coinParty(p);
        });
        Tournaments ts = plugin.tournaments();
        if (!ts.running()) m.set(14, Items.make(Material.NETHER_STAR, Lang.t(p, "tour.menu.name"), Lang.lines(p, "tour.menu.lore")), e -> { click(p); tourGames(p); });
        else m.set(14, Items.glow(Items.make(Material.BARRIER, Lang.t(p, "staff.tour.cancel"), Lang.lines(p, "staff.tour.cancel.lore", ts.gameName(), ts.signedUp()))), e -> {
            click(p);
            p.closeInventory();
            ts.cancel(p);
        });
        if (tour == null) m.set(16, Items.make(Material.GOLDEN_SWORD, Lang.t(p, "staff.tour.name"), Lang.lines(p, "staff.tour.lore")), e -> { click(p); tourModes(p); });
        else m.set(16, Items.glow(Items.make(Material.BARRIER, Lang.t(p, "staff.tour.cancel"), Lang.lines(p, "staff.tour.cancel.lore", tour.mode.name, tour.alive.size()))), e -> {
            click(p);
            p.closeInventory();
            cancelTour(p);
        });
        m.set(22, Items.make(Material.ARROW, Lang.t(p, "word.back")), e -> plugin.admin().open(p));
        m.fill(Material.GRAY_STAINED_GLASS_PANE);
        p.openInventory(m.getInventory());
    }

    // ---- a tournament in any game

    private void tourGames(Player p) {
        Menu m = Menu.paint(p, PackArt.Theme.ADMIN, 3, Lang.t(p, "tour.menu.title"));
        int slot = 9;
        for (Tournaments.Game g : plugin.tournaments().games()) {
            m.set(slot++, Items.make(g.icon(), "<white><bold>" + g.name(), Lang.lines(p, "tour.menu.game")), e -> { click(p); tourRounds(p, g); });
        }
        m.set(22, Items.make(Material.ARROW, Lang.t(p, "word.back")), e -> events(p));
        m.fill(Material.GRAY_STAINED_GLASS_PANE);
        p.openInventory(m.getInventory());
    }

    private void tourRounds(Player p, Tournaments.Game g) {
        Menu m = Menu.paint(p, PackArt.Theme.ADMIN, 3, Lang.t(p, "tour.menu.rounds", g.name()));
        int[] counts = {1, 3, 5};
        for (int i = 0; i < counts.length; i++) {
            int n = counts[i];
            ItemStack it = Items.make(g.icon(), Lang.t(p, "tour.menu.round", n), Lang.lines(p, "tour.menu.round.lore"));
            it.setAmount(n);
            m.set(11 + i * 2, it, e -> {
                click(p);
                p.closeInventory();
                if (tour != null) Lang.msg(p, "tour.other");
                else plugin.tournaments().start(p, g, n);
            });
        }
        m.set(22, Items.make(Material.ARROW, Lang.t(p, "word.back")), e -> tourGames(p));
        m.fill(Material.GRAY_STAINED_GLASS_PANE);
        p.openInventory(m.getInventory());
    }

    // ---- coin party: as many coins as there are players in the lobby are thrown out of the spawn

    private static final int COIN_PARTY_PER_PLAYER = 500, COIN_PIECE = 25, COIN_PARTY_SECONDS = 30;
    private final NamespacedKey coinKey = new NamespacedKey("redlinecore", "coin_party");
    private boolean coinParty;

    private void coinParty(Player by) {
        if (coinParty) {
            Lang.msg(by, "staff.coinparty.running");
            return;
        }
        World w = plugin.lobby().world();
        int count = w.getPlayers().size();
        if (count == 0) {
            Lang.msg(by, "staff.coinparty.empty");
            return;
        }
        coinParty = true;
        int total = count * COIN_PARTY_PER_PLAYER;
        for (Player o : hub()) {
            Lang.msg(o, "staff.coinparty.started", total, count, COIN_PARTY_PER_PLAYER, Disguise.shown(by));
            if (!o.getWorld().equals(w)) continue;
            o.showTitle(Title.title(Text.mm(Lang.t(o, "staff.coinparty.title")), Text.mm(Lang.t(o, "staff.coinparty.sub", total)),
                    Title.Times.times(Duration.ofMillis(300), Duration.ofSeconds(3), Duration.ofMillis(600))));
            o.playSound(o.getLocation(), Sound.ENTITY_FIREWORK_ROCKET_LAUNCH, 1f, 1f);
        }
        Location centre = plugin.lobby().spawn();
        List<Item> spawned = new ArrayList<>();
        int pieces = total / COIN_PIECE, batches = COIN_PARTY_SECONDS * 4;
        BukkitTask[] task = new BukkitTask[1];
        task[0] = Bukkit.getScheduler().runTaskTimer(plugin, new Runnable() {
            int thrown, batch;

            @Override
            public void run() {
                if (batch++ >= batches) {
                    task[0].cancel();
                    coinParty = false;
                    Bukkit.getScheduler().runTaskLater(plugin, () -> spawned.forEach(Item::remove), 20L * 25);
                    for (Player o : w.getPlayers()) Lang.msg(o, "staff.coinparty.over");
                    return;
                }
                ThreadLocalRandom r = ThreadLocalRandom.current();
                // an even share of what is left in each throw: exactly the promised sum in the end
                int now = (pieces - thrown) / (batches - batch + 1);
                Location at = centre.clone().add(0, 3, 0);
                for (int i = 0; i < now; i++) {
                    ItemStack it = new ItemStack(Material.GOLD_NUGGET);
                    it.editMeta(meta -> meta.getPersistentDataContainer().set(coinKey, PersistentDataType.STRING, UUID.randomUUID().toString()));
                    double a = r.nextDouble(Math.PI * 2), speed = r.nextDouble(0.15, 0.55);
                    Item drop = w.dropItem(at, it, d -> {
                        d.setPickupDelay(10);
                        d.setCanMobPickup(false);
                        d.setPersistent(false);
                        d.setVelocity(new org.bukkit.util.Vector(Math.cos(a) * speed, r.nextDouble(0.45, 0.8), Math.sin(a) * speed));
                    });
                    spawned.add(drop);
                }
                thrown += now;
                w.spawnParticle(Particle.FIREWORK, at, 6, 0.3, 0.3, 0.3, 0.05);
                w.playSound(at, Sound.ENTITY_ITEM_PICKUP, 0.8f, 0.6f + r.nextFloat());
            }
        }, 0L, 5L);
    }

    // ---- drop party: coins and now and then a boost rain down on the spawn for 30 seconds

    private static final int DROP_SECONDS = 30;
    private final NamespacedKey dropKey = new NamespacedKey("redlinecore", "drop_party");
    private boolean dropping;

    private void dropParty(Player by) {
        if (dropping) {
            Lang.msg(by, "staff.drop.running");
            return;
        }
        dropping = true;
        Location centre = plugin.lobby().spawn();
        World w = centre.getWorld();
        for (Player o : hub()) {
            o.showTitle(Title.title(Text.mm(Lang.t(o, "staff.drop.title")), Text.mm(Lang.t(o, "staff.drop.sub")),
                    Title.Times.times(Duration.ofMillis(300), Duration.ofSeconds(3), Duration.ofMillis(600))));
            Lang.msg(o, "staff.drop.started", Disguise.shown(by));
            o.playSound(o.getLocation(), Sound.ENTITY_FIREWORK_ROCKET_LAUNCH, 1f, 1f);
        }
        List<Item> spawned = new ArrayList<>();
        BukkitTask[] task = new BukkitTask[1];
        task[0] = Bukkit.getScheduler().runTaskTimer(plugin, new Runnable() {
            int ticks;

            @Override
            public void run() {
                if (ticks >= DROP_SECONDS * 20) {
                    task[0].cancel();
                    dropping = false;
                    Bukkit.getScheduler().runTaskLater(plugin, () -> spawned.forEach(Item::remove), 20L * 20);
                    for (Player o : hub()) Lang.msg(o, "staff.drop.over");
                    return;
                }
                ThreadLocalRandom r = ThreadLocalRandom.current();
                for (int i = 0; i < 3; i++) {
                    int roll = r.nextInt(1000);
                    Material mat = roll < 5 ? Material.NETHER_STAR : roll < 60 ? Material.EMERALD : roll < 300 ? Material.GOLD_INGOT : Material.GOLD_NUGGET;
                    Location at = centre.clone().add(r.nextDouble(-9, 9), 12 + r.nextDouble(3), r.nextDouble(-9, 9));
                    ItemStack it = new ItemStack(mat);
                    it.editMeta(meta -> meta.getPersistentDataContainer().set(dropKey, PersistentDataType.STRING, UUID.randomUUID().toString()));
                    Item drop = w.dropItem(at, it, d -> {
                        d.setPickupDelay(5);
                        d.setCanMobPickup(false);
                        d.setGlowing(mat != Material.GOLD_NUGGET);
                        d.setPersistent(false);
                    });
                    spawned.add(drop);
                    w.spawnParticle(Particle.FIREWORK, at, 3, 0.2, 0.2, 0.2, 0.02);
                }
                ticks += 10;
            }
        }, 0L, 10L);
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onPickup(EntityPickupItemEvent e) {
        ItemStack it = e.getItem().getItemStack();
        if (it.hasItemMeta() && it.getItemMeta().getPersistentDataContainer().has(coinKey)) {
            e.setCancelled(true);
            if (!(e.getEntity() instanceof Player cp) || plugin.duty().isOnDuty(cp)) return;
            e.getItem().remove();
            plugin.addCoins(cp, COIN_PIECE, Lang.t(cp, "staff.coinparty.reason"));
            cp.playSound(cp.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 0.5f, 1.4f);
            return;
        }
        if (!it.hasItemMeta() || !it.getItemMeta().getPersistentDataContainer().has(dropKey)) return;
        e.setCancelled(true);
        if (!(e.getEntity() instanceof Player p) || plugin.duty().isOnDuty(p) || plugin.staffTools() == null) return;
        e.getItem().remove();
        String reason = Lang.t(p, "staff.drop.reason");
        switch (it.getType()) {
            case NETHER_STAR -> plugin.boosts().give(p, 15, 1, "staff.drop.reason");
            case EMERALD -> plugin.addCoins(p, 40, reason);
            case GOLD_INGOT -> plugin.addCoins(p, 15, reason);
            default -> plugin.addCoins(p, 5, reason);
        }
    }

    // ---- Duels tournament: sign up with /turnaj for a minute, then knock-out rounds

    private static final int SIGNUP_SECONDS = 60;
    private static final long FIRST_PRIZE = 1000, SECOND_PRIZE = 300;

    private static final class Tour {
        final Duels.Mode mode;
        final Set<UUID> alive = new LinkedHashSet<>();
        final List<UUID> winners = new ArrayList<>();
        final Map<Lang.Language, BossBar> bars = new EnumMap<>(Lang.Language.class);
        int signup = SIGNUP_SECONDS, round, pending;
        UUID runnerUp;
        BukkitTask timer;

        Tour(Duels.Mode mode) {
            this.mode = mode;
        }
    }

    private Tour tour;

    private void tourModes(Player p) {
        Menu m = Menu.paint(p, PackArt.Theme.ADMIN, 3, Lang.t(p, "staff.tour.mode"));
        Duels.Mode[] modes = Duels.Mode.values();
        for (int i = 0; i < modes.length; i++) {
            Duels.Mode mode = modes[i];
            m.set(10 + i, Items.make(mode.icon(), "<white><bold>" + mode.name, Lang.lines(p, "staff.tour.pick")), e -> {
                click(p);
                p.closeInventory();
                startTour(p, mode);
            });
        }
        m.set(22, Items.make(Material.ARROW, Lang.t(p, "word.back")), e -> events(p));
        m.fill(Material.GRAY_STAINED_GLASS_PANE);
        p.openInventory(m.getInventory());
    }

    private void startTour(Player by, Duels.Mode mode) {
        if (tour != null) return;
        if (plugin.tournaments().running()) {
            Lang.msg(by, "tour.other");
            return;
        }
        Tour t = new Tour(mode);
        tour = t;
        for (Player o : tourAudience(t)) {
            Lang.msg(o, "staff.tour.announce", mode.name, SIGNUP_SECONDS, FIRST_PRIZE, SECOND_PRIZE);
            Sfx.play(o, Sfx.ACHIEVEMENT, 0.8f, 1f);
        }
        t.timer = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            if (tour != t) return;
            t.signup--;
            for (Player o : tourAudience(t))
                show(t.bars, o, BossBar.Color.YELLOW, Lang.t(o, "staff.tour.bar", mode.name, t.alive.size(), t.signup), t.signup / (float) SIGNUP_SECONDS);
            if (t.signup == 30 || t.signup == 10)
                for (Player o : tourAudience(t)) if (!t.alive.contains(o.getUniqueId())) Lang.msg(o, "staff.tour.reminder", mode.name, t.signup);
            if (t.signup <= 0) {
                t.timer.cancel();
                hide(t.bars);
                t.alive.removeIf(u -> Bukkit.getPlayer(u) == null);
                if (t.alive.size() < 2) {
                    for (Player o : tourAudience(t)) Lang.msg(o, "staff.tour.few");
                    tour = null;
                    return;
                }
                round(t);
            }
        }, 20L, 20L);
        plugin.punishments().staff("staff.tour.staff", l -> new Object[]{by.getName(), mode.name});
    }

    /** /turnaj: sign up (or off again). */
    public void join(Player p) {
        if (plugin.tournaments().running()) {
            plugin.tournaments().signUp(p);
            return;
        }
        if (tour == null || tour.signup <= 0) {
            Lang.msg(p, tour == null ? "staff.tour.none" : "staff.tour.started");
            return;
        }
        if (tour.alive.remove(p.getUniqueId())) {
            Lang.msg(p, "staff.tour.left");
            return;
        }
        tour.alive.add(p.getUniqueId());
        Lang.msg(p, "staff.tour.joined", tour.mode.name, tour.alive.size());
        Sfx.play(p, Sfx.LEVELUP, 0.7f, 1.4f);
    }

    /** For everybody to read: under a nick the nick. */
    private String shown(UUID u) {
        Player p = Bukkit.getPlayer(u);
        return p != null ? Disguise.shown(p) : name(u);
    }

    private void tourMsg(String key, Object... args) {
        for (Player o : tour == null ? hub() : tourAudience(tour)) Lang.msg(o, key, args);
    }

    /** Staff events (drop party, tournament) are news for the whole server. */
    private java.util.List<Player> hub() {
        return new java.util.ArrayList<>(Bukkit.getOnlinePlayers());
    }

    private java.util.List<Player> tourAudience(Tour t) {
        return hub();
    }

    private void round(Tour t) {
        if (tour != t) return;
        t.round++;
        List<UUID> list = new ArrayList<>(t.alive);
        Collections.shuffle(list);
        t.winners.clear();
        t.pending = 0;
        tourMsg(list.size() == 2 ? "staff.tour.final" : "staff.tour.round", t.round, list.size());
        if (list.size() % 2 == 1) {
            UUID bye = list.remove(list.size() - 1);
            t.winners.add(bye);
            tourMsg("staff.tour.bye", shown(bye));
        }
        List<UUID[]> pairs = new ArrayList<>();
        for (int i = 0; i + 1 < list.size(); i += 2) pairs.add(new UUID[]{list.get(i), list.get(i + 1)});
        t.pending = pairs.size();
        for (UUID[] pair : pairs) {
            Player a = Bukkit.getPlayer(pair[0]), b = Bukkit.getPlayer(pair[1]);
            boolean aOk = a != null && !plugin.busy(a) && !plugin.occupied(a), bOk = b != null && !plugin.busy(b) && !plugin.occupied(b);
            tourMsg("staff.tour.pair", shown(pair[0]), shown(pair[1]));
            if (!aOk || !bOk) {
                UUID w = aOk ? pair[0] : bOk ? pair[1] : null;
                tourMsg("staff.tour.noshow", shown(!aOk ? pair[0] : pair[1]));
                matchDone(t, pair, w);
                continue;
            }
            // the dead can't be teleported: they would get the kit over their own things where they lie
            for (Player p : new Player[]{a, b}) if (p.isDead()) p.spigot().respawn();
            if (!plugin.duels().tournamentMatch(a, b, t.mode, w -> matchDone(t, pair, w)))
                matchDone(t, pair, ThreadLocalRandom.current().nextBoolean() ? pair[0] : pair[1]);
        }
    }

    private void matchDone(Tour t, UUID[] pair, UUID winner) {
        if (tour != t) return;
        if (winner == null) winner = ThreadLocalRandom.current().nextBoolean() ? pair[0] : pair[1]; // a draw: a coin decides
        UUID loser = winner.equals(pair[0]) ? pair[1] : pair[0];
        t.winners.add(winner);
        t.alive.remove(loser);
        if (t.pending == 1) t.runnerUp = loser;
        tourMsg("staff.tour.result", shown(winner), shown(loser));
        if (--t.pending > 0) return;
        t.alive.clear();
        t.alive.addAll(t.winners);
        if (t.alive.size() == 1) finishTour(t, t.alive.iterator().next());
        else Bukkit.getScheduler().runTaskLater(plugin, () -> round(t), 20L * 6);
    }

    private void finishTour(Tour t, UUID champion) {
        tour = null;
        for (Player o : tourAudience(t)) {
            o.showTitle(Title.title(Text.mm(Lang.t(o, "staff.tour.won.title")), Text.mm(Lang.t(o, "staff.tour.won.sub", shown(champion), t.mode.name)),
                    Title.Times.times(Duration.ofMillis(300), Duration.ofSeconds(4), Duration.ofMillis(800))));
            Lang.msg(o, "staff.tour.won", shown(champion), t.mode.name, t.runnerUp == null ? "-" : shown(t.runnerUp));
            Sfx.play(o, Sfx.ACHIEVEMENT, 1f, 1f);
        }
        prize(champion, FIRST_PRIZE);
        if (t.runnerUp != null) prize(t.runnerUp, SECOND_PRIZE);
    }

    private void prize(UUID u, long coins) {
        Player p = Bukkit.getPlayer(u);
        if (p != null) plugin.addCoins(p, coins, Lang.t(p, "staff.tour.reason"));
        else {
            PlayerData d = plugin.dataStore().peek(u);
            if (d != null) d.coins += coins;
            plugin.dataStore().markDirty();
        }
    }

    private void cancelTour(Player by) {
        Tour t = tour;
        if (t == null) return;
        tour = null;
        if (t.timer != null) t.timer.cancel();
        hide(t.bars);
        tourMsg("staff.tour.cancelled", Disguise.shown(by));
    }

    // ---------------------------------------------------------------- planned restart

    private BukkitTask restartTask;
    private final Map<Lang.Language, BossBar> restartBars = new EnumMap<>(Lang.Language.class);

    /** The player's language's bar (made on first use), with this text and progress. */
    private static void show(Map<Lang.Language, BossBar> bars, Player o, BossBar.Color color, String text, float progress) {
        BossBar b = bars.computeIfAbsent(Lang.of(o), l -> BossBar.bossBar(net.kyori.adventure.text.Component.empty(), 1f, color, BossBar.Overlay.PROGRESS));
        b.name(Text.mm(text));
        b.progress(Math.max(0f, Math.min(1f, progress)));
        o.showBossBar(b);
    }

    private static void hide(Map<Lang.Language, BossBar> bars) {
        for (Player o : Bukkit.getOnlinePlayers()) for (BossBar b : bars.values()) o.hideBossBar(b);
    }

    public boolean restartPlanned() {
        return restartTask != null;
    }

    public void restartMenu(Player p) {
        if (!can(p, Rank.ADMINISTRATOR)) return;
        Menu m = Menu.paint(p, PackArt.Theme.ADMIN, 3, Lang.t(p, "staff.restart.title"));
        int[] mins = {1, 5, 15, 30};
        for (int i = 0; i < mins.length; i++) {
            int min = mins[i];
            m.set(10 + i, Items.make(Material.CLOCK, Lang.t(p, "staff.restart.in", min), Lang.lines(p, "staff.restart.in.lore")), e -> {
                click(p);
                p.closeInventory();
                planRestart(p.getName(), min);
            });
        }
        if (restartTask != null) m.set(16, Items.make(Material.BARRIER, Lang.t(p, "staff.restart.cancel")), e -> {
            click(p);
            p.closeInventory();
            cancelRestart(p.getName());
        });
        m.set(22, Items.make(Material.ARROW, Lang.t(p, "word.back")), e -> plugin.admin().server(p));
        m.fill(Material.GRAY_STAINED_GLASS_PANE);
        p.openInventory(m.getInventory());
    }

    public void planRestart(String by, int minutes) {
        planRestart(by, minutes * 60, null);
    }

    /** A restart in {@code seconds}; {@code before} (if any) runs at the end and gets the stop to call when it is done (the daily backup). */
    public void planRestart(String by, int seconds, java.util.function.Consumer<Runnable> before) {
        if (restartTask != null) restartTask.cancel();
        int minutes = (seconds + 59) / 60;
        int total = seconds;
        int[] left = {total};
        plugin.punishments().staff("staff.restart.staff", l -> new Object[]{by, minutes});
        restartTask = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            int s = left[0];
            for (Player o : Bukkit.getOnlinePlayers()) show(restartBars, o, BossBar.Color.RED, Lang.t(o, "staff.restart.bar", Text.mmss(s)), s / (float) total);
            if (s == total || s == 1800 || s == 900 || s == 600 || s == 300 || s == 120 || s == 60 || s == 30)
                for (Player o : Bukkit.getOnlinePlayers()) {
                    Lang.msg(o, "staff.restart.warn", s >= 60 ? s / 60 + " min" : s + " s");
                    o.playSound(o.getLocation(), Sound.BLOCK_NOTE_BLOCK_BELL, 0.8f, 0.8f);
                }
            if (s <= 10) {
                restartTask.cancel();
                restartTask = null;
                hide(restartBars);
                if (before != null) before.accept(() -> plugin.admin().restartAndComeBack());
                else plugin.admin().restartAndComeBack();
                return;
            }
            left[0]--;
        }, 0L, 20L);
    }

    public void cancelRestart(String by) {
        if (restartTask == null) return;
        restartTask.cancel();
        restartTask = null;
        hide(restartBars);
        for (Player o : Bukkit.getOnlinePlayers()) Lang.msg(o, "staff.restart.cancelled", by);
    }

}
