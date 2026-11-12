package eu.theredline.core;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.SkullMeta;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Parties: friends who play together. The leader invites (/party invite), the others accept; when the
 * leader joins a minigame the whole party comes along onto the same server. /party chat (/pc) talks to
 * the party only. A party lives until it is disbanded or everyone left; a leader who leaves hands it on.
 */
public final class Parties implements Listener {
    public static final int MAX = 8, VIP_PLUS_MAX = 12;

    /** How many fit in this party: more when the leader has VIP+. */
    private int max(Party pt) {
        Player leader = Bukkit.getPlayer(pt.leader);
        return leader != null && Vip.tier(leader) == 2 ? VIP_PLUS_MAX : MAX;
    }
    private static final long INVITE_MS = 60_000;

    private static final class Party {
        UUID leader;
        final LinkedHashSet<UUID> members = new LinkedHashSet<>();
    }

    private record Invite(UUID party, long at) {}

    private final RedlineCore plugin;
    private final Map<UUID, Party> byPlayer = new HashMap<>();
    private final Map<UUID, Invite> invites = new HashMap<>();

    public Parties(RedlineCore plugin) {
        this.plugin = plugin;
    }

    public boolean inParty(Player p) {
        return byPlayer.containsKey(p.getUniqueId());
    }

    /** Everybody in the player's party, the player too; just the player when they're not in one. */
    public java.util.Set<UUID> partyOf(Player p) {
        Party pt = byPlayer.get(p.getUniqueId());
        return pt == null ? java.util.Set.of(p.getUniqueId()) : java.util.Set.copyOf(pt.members);
    }

    public boolean isLeader(Player p) {
        Party pt = byPlayer.get(p.getUniqueId());
        return pt != null && pt.leader.equals(p.getUniqueId());
    }

    private List<Player> online(Party pt) {
        List<Player> l = new ArrayList<>();
        for (UUID u : pt.members) {
            Player o = Bukkit.getPlayer(u);
            if (o != null) l.add(o);
        }
        return l;
    }

    private void tell(Party pt, String key, Object... args) {
        for (Player o : online(pt)) Lang.msg(o, key, args);
    }

    private String name(UUID u) {
        Player o = Bukkit.getPlayer(u);
        if (o != null) return o.getName();
        PlayerData d = plugin.dataStore().peek(u);
        return d != null ? d.name : "?";
    }

    // ---------------------------------------------------------------- following the leader into games

    /**
     * Can this member be taken along? Not from a running game, nor out of survival or skyblock (their own
     * long sessions with their own inventory) - those just hear where the party went.
     */
    private boolean movable(Player m, Player leader) {
        if (plugin.busy(m) || plugin.survival().isSurvival(m.getWorld()) || plugin.skyblock().isSkyblock(m.getWorld())) {
            Lang.msg(m, "party.follow.busy", Disguise.shown(leader));
            return false;
        }
        return true;
    }

    /** The members who are online, without the leader. */
    private List<Player> others(Party pt) {
        List<Player> l = new ArrayList<>(online(pt));
        l.removeIf(o -> o.getUniqueId().equals(pt.leader));
        return l;
    }

    private Party led(Player leader) {
        Party pt = byPlayer.get(leader.getUniqueId());
        return pt != null && pt.leader.equals(leader.getUniqueId()) && pt.members.size() > 1 ? pt : null;
    }

    /** The leader just joined {@code target}'s queue: the rest of the party comes along. */
    public void follow(Player leader, Arena target) {
        Party pt = led(leader);
        if (pt == null || !target.inQueue(leader)) return;
        int brought = 0;
        for (Player m : others(pt)) {
            if (target.inQueue(m)) { brought++; continue; }
            if (!movable(m, leader)) continue;
            // games are joined from the lobby: from the Duels lobby, casino or factory first back there
            if (!plugin.lobby().isLobby(m.getWorld())) plugin.lobby().sendToLobby(m, true);
            plugin.leaveQueues(m);
            target.join(m);
            if (target.inQueue(m)) {
                brought++;
                Lang.msg(m, "party.follow", Disguise.shown(leader));
            }
        }
        if (brought > 0) Lang.msg(leader, "party.brought", brought);
    }

    /** The leader went to the Duels lobby, survival, skyblock, the factory or the casino: the party comes too. */
    public void followTo(Player leader, String dest) {
        Party pt = led(leader);
        if (pt == null) return;
        int brought = 0;
        for (Player m : others(pt)) {
            if (here(m).equals(dest)) { brought++; continue; }
            if (!movable(m, leader)) continue;
            if (go(m, dest)) {
                brought++;
                Lang.msg(m, "party.follow", Disguise.shown(leader));
            }
        }
        if (brought > 0) Lang.msg(leader, "party.brought", brought);
    }

    /** The leader got into the Duels lobby, survival, skyblock, the factory or the casino (any way): the party comes. */
    @EventHandler
    public void onWorld(org.bukkit.event.player.PlayerChangedWorldEvent e) {
        Player p = e.getPlayer();
        if (led(p) == null) return;
        Bukkit.getScheduler().runTask(plugin, () -> {
            String dest = p.isOnline() ? here(p) : "";
            if (!dest.isEmpty() && !dest.equals("lobby")) followTo(p, dest);
        });
    }

    // ---------------------------------------------------------------- /party warp

    /** Where one can send the party: id, icon, name (minigames by their queue, worlds by entering them). */
    private static final Object[][] WARPS = {
            {"bw", Material.RED_BED, "<yellow><bold>BedWars"}, 
            {"ttt", Material.IRON_SWORD, "<red><bold>Murder Mystery"}, {"pg", Material.FIREWORK_ROCKET, "<gradient:#ff5fd2:#ffd36a><bold>Party Games"},
            {"br", Material.RED_TERRACOTTA, "<red><bold>The <blue><bold>Bridge"}, {"pl", Material.BEDROCK, "<light_purple><bold>Pillars"},
            {"bp", Material.MUSIC_DISC_CAT, "<light_purple><bold>Block Party"}, {"spb", Material.SEA_LANTERN, "<aqua><bold>Speed Builders"},
            {"bb", Material.BRICKS, "<light_purple><bold>Build Battle"}, {"spy", Material.SPYGLASS, "<aqua><bold>Find the Spy"}, {"duels", Material.DIAMOND_SWORD, "<red><bold>Duels"},
            {"survival", Material.GRASS_BLOCK, "<green><bold>Survival"}, {"bubble", Material.HEART_OF_THE_SEA, "<light_purple><bold>Bublina Survival"}, {"skyblock", Material.OAK_SAPLING, "<aqua><bold>Skyblock"},
            {"tycoon", Material.DROPPER, "<red><bold>Redline Factory"}, {"casino", Material.GOLD_INGOT, "<gold><bold>Casino"},
            {"lobby", Material.LODESTONE, "<white><bold>Lobby"}};

    private static String alias(String s) {
        return switch (s.toLowerCase()) {
            case "bedwars" -> "bw";
            case "mm", "murder", "murdermystery" -> "ttt";
            case "partygames", "party" -> "pg";
            case "bridge", "thebridge" -> "br";
            case "pillars" -> "pl";
            case "blockparty" -> "bp";
            case "speedbuilders" -> "spb";
            case "buildbattle" -> "bb";
            case "findthespy", "fts", "spion" -> "spy";
            case "duel", "pvp" -> "duels";
            case "factory", "tovarna" -> "tycoon";
            case "kasino" -> "casino";
            case "bublina", "bubbles" -> "bubble";
            case "hub", "spawn" -> "lobby";
            case "ke", "mne", "me", "here", "tady" -> "here";
            default -> s.toLowerCase();
        };
    }

    private Games<? extends Arena> games(String id) {
        return switch (id) {
            case "bw" -> plugin.bedwars();
            case "ttt" -> plugin.ttt();
            case "pg" -> plugin.partyGames();
            case "br" -> plugin.bridge();
            case "pl" -> plugin.pillars();
            case "bp" -> plugin.blockParty();
            case "spb" -> plugin.speedBuilders();
            case "bb" -> plugin.buildBattle();
            case "spy" -> plugin.spy();
            default -> null;
        };
    }

    /** Where a player is now, in warp ids ("" = somewhere else, e.g. in a running game). */
    private String here(Player p) {
        org.bukkit.World w = p.getWorld();
        if (plugin.duels().isWorld(w)) return "duels";
        if (plugin.survival().isBubble(w)) return "bubble";
        if (plugin.survival().isSurvival(w)) return "survival";
        if (plugin.skyblock().isSkyblock(w)) return "skyblock";
        if (plugin.tycoon().isTycoon(w)) return "tycoon";
        if (plugin.casino().isCasino(w)) return "casino";
        if (plugin.lobby().isLobby(w) && !plugin.gameLobby().inside(p.getLocation())) return "lobby";
        return "";
    }

    /** Sends one player there (true when it worked). */
    private boolean go(Player p, String dest) {
        switch (dest) {
            case "duels" -> plugin.duels().toggle(p);
            case "survival" -> plugin.survival().enter(p);
            case "bubble" -> plugin.survival().enterBubble(p);
            case "skyblock" -> plugin.skyblock().enter(p);
            case "tycoon" -> plugin.tycoon().enter(p);
            case "casino" -> plugin.casino().enter(p);
            case "lobby" -> {
                plugin.leaveQueues(p);
                plugin.lobby().sendToLobby(p, true);
            }
            default -> {
                Games<? extends Arena> g = games(dest);
                if (g == null) return false;
                if (!plugin.lobby().isLobby(p.getWorld())) plugin.lobby().sendToLobby(p, true);
                g.join(p);
                return g.inQueue(p);
            }
        }
        return dest.equals(here(p));
    }

    /** /party warp [where]: the leader takes the whole party there (no place: a menu). */
    private void warp(Player p, String where) {
        Party pt = byPlayer.get(p.getUniqueId());
        if (pt == null) {
            Lang.msg(p, "party.none");
            return;
        }
        if (!pt.leader.equals(p.getUniqueId())) {
            Lang.msg(p, "party.notleader");
            return;
        }
        if (where == null) {
            warpMenu(p);
            return;
        }
        String dest = alias(where);
        if (dest.equals("here")) {
            // everyone to where the leader is: the same queue, the same world, or right next to them in the hub
            Arena a = plugin.queuedArena(p);
            if (a != null) follow(p, a);
            else if (!here(p).isEmpty() && !here(p).equals("lobby")) followTo(p, here(p));
            else {
                int brought = 0;
                for (Player m : others(pt)) {
                    if (!movable(m, p)) continue;
                    plugin.leaveQueues(m);
                    if (!plugin.lobby().isLobby(m.getWorld())) plugin.lobby().sendToLobby(m, true);
                    m.teleport(p.getLocation());
                    Lang.msg(m, "party.follow", Disguise.shown(p));
                    brought++;
                }
                if (brought > 0) Lang.msg(p, "party.brought", brought);
            }
            return;
        }
        boolean known = dest.equals("lobby") || games(dest) != null;
        for (Object[] w : WARPS) if (w[0].equals(dest)) known = true;
        if (!known) {
            Lang.msg(p, "party.warp.unknown", where);
            return;
        }
        if (plugin.busy(p)) {
            Lang.msg(p, "party.warp.busy");
            return;
        }
        for (Player o : online(pt)) Lang.msg(o, "party.warping", Disguise.shown(p), dest.equals("bubble") ? Lang.t(o, "server.bubble.name") : name(dest));
        // the leader goes; joining a game or entering a world takes the others along by itself
        go(p, dest);
        if (dest.equals("lobby")) {
            for (Player m : others(pt)) if (movable(m, p) && !here(m).equals("lobby")) go(m, "lobby");
        }
    }

    private static String name(String dest) {
        for (Object[] w : WARPS) if (w[0].equals(dest)) return (String) w[2];
        return dest;
    }

    private void warpMenu(Player p) {
        Menu m = Menu.themed(PackArt.Theme.DEFAULT, 4, Lang.t(p, "party.warp.title"));
        int[] slots = {10, 11, 12, 13, 14, 15, 16, 19, 20, 21, 22, 23, 24, 25, 31};
        for (int i = 0; i < WARPS.length && i < slots.length; i++) {
            String id = (String) WARPS[i][0];
            m.set(slots[i], Items.make((Material) WARPS[i][1], id.equals("bubble") ? Lang.t(p, "server.bubble.name") : (String) WARPS[i][2], Lang.lines(p, "party.warp.lore")), e -> {
                p.closeInventory();
                warp(p, id);
            });
        }
        m.set(4, Items.glow(Items.make(Material.ENDER_PEARL, Lang.t(p, "party.warp.here"), Lang.lines(p, "party.warp.here.lore"))), e -> {
            p.closeInventory();
            warp(p, "here");
        });
        m.set(27, Items.make(Material.ARROW, Lang.t(p, "word.back")), e -> menu(p));
        m.fill(Material.GRAY_STAINED_GLASS_PANE);
        p.openInventory(m.getInventory());
    }

    // ---------------------------------------------------------------- commands

    public void command(Player p, String[] a) {
        String sub = a.length == 0 ? "" : a[0].toLowerCase();
        switch (sub) {
            case "invite", "pozvat", "add" -> {
                if (a.length < 2) Lang.msg(p, "party.usage");
                else invite(p, a[1]);
            }
            case "accept", "prijmout", "join" -> accept(p, a.length > 1 ? a[1] : null);
            case "deny", "odmitnout" -> {
                if (invites.remove(p.getUniqueId()) != null) Lang.msg(p, "party.denied");
            }
            case "leave", "odejit" -> leave(p);
            case "kick", "vyhodit" -> {
                if (a.length < 2) Lang.msg(p, "party.usage");
                else kick(p, a[1]);
            }
            case "disband", "zrusit" -> disband(p);
            case "promote", "leader" -> {
                if (a.length < 2) Lang.msg(p, "party.usage");
                else promote(p, a[1]);
            }
            case "warp", "tp", "teleport" -> warp(p, "here");
            case "chat", "c" -> chat(p, String.join(" ", java.util.Arrays.copyOfRange(a, Math.min(1, a.length), a.length)));
            case "help", "pomoc" -> Lang.msg(p, "party.usage");
            case "" -> menu(p);
            default -> invite(p, a[0]); // "/party Name" invites
        }
    }

    private void invite(Player p, String targetName) {
        Player t = Bukkit.getPlayerExact(targetName);
        if (t == null || plugin.disguise().nicked(t) && !t.getName().equalsIgnoreCase(targetName)) {
            Lang.msg(p, "cmd.player.offline", targetName);
            return;
        }
        if (t.equals(p)) {
            Lang.msg(p, "party.self");
            return;
        }
        Party pt = byPlayer.get(p.getUniqueId());
        if (pt == null) {
            pt = new Party();
            pt.leader = p.getUniqueId();
            pt.members.add(p.getUniqueId());
            byPlayer.put(p.getUniqueId(), pt);
        } else if (!pt.leader.equals(p.getUniqueId())) {
            Lang.msg(p, "party.notleader");
            return;
        }
        if (pt.members.contains(t.getUniqueId())) {
            Lang.msg(p, "party.already", Disguise.shown(t));
            return;
        }
        if (byPlayer.containsKey(t.getUniqueId())) {
            Lang.msg(p, "party.other", Disguise.shown(t));
            return;
        }
        if (pt.members.size() >= max(pt)) {
            Lang.msg(p, "party.full", max(pt));
            return;
        }
        invites.put(t.getUniqueId(), new Invite(p.getUniqueId(), System.currentTimeMillis()));
        Lang.msg(p, "party.invited", Disguise.shown(t));
        Lang.msg(t, "party.invite", Disguise.shown(p));
        Sfx.play(t, Sfx.NOTIFY, 1f, 1f);
    }

    private void accept(Player p, String fromName) {
        Invite inv = invites.remove(p.getUniqueId());
        if (inv == null || System.currentTimeMillis() - inv.at() > INVITE_MS) {
            Lang.msg(p, "party.noinvite");
            return;
        }
        Party pt = byPlayer.get(inv.party());
        if (pt == null || !pt.leader.equals(inv.party()) && !pt.members.contains(inv.party())) {
            Lang.msg(p, "party.noinvite");
            return;
        }
        if (byPlayer.containsKey(p.getUniqueId())) leave(p);
        if (pt.members.size() >= max(pt)) {
            Lang.msg(p, "party.full", max(pt));
            return;
        }
        pt.members.add(p.getUniqueId());
        byPlayer.put(p.getUniqueId(), pt);
        tell(pt, "party.joined", p.getName(), pt.members.size(), max(pt));
        // the leader already waits for a game: straight into the same queue
        Player leader = Bukkit.getPlayer(pt.leader);
        Arena a = leader == null ? null : plugin.queuedArena(leader);
        if (a != null) follow(leader, a);
    }

    public void leave(Player p) {
        Party pt = byPlayer.remove(p.getUniqueId());
        if (pt == null) {
            Lang.msg(p, "party.none");
            return;
        }
        pt.members.remove(p.getUniqueId());
        Lang.msg(p, "party.left.you");
        afterLeave(pt, p.getName());
    }

    private void afterLeave(Party pt, String who) {
        if (pt.members.size() <= 1) {
            for (UUID u : pt.members) {
                byPlayer.remove(u);
                Player o = Bukkit.getPlayer(u);
                if (o != null) Lang.msg(o, "party.disbanded");
            }
            pt.members.clear();
            return;
        }
        tell(pt, "party.left", who);
        if (!pt.members.contains(pt.leader)) {
            pt.leader = pt.members.iterator().next();
            tell(pt, "party.newleader", name(pt.leader));
        }
    }

    private void kick(Player p, String targetName) {
        Party pt = byPlayer.get(p.getUniqueId());
        if (pt == null || !pt.leader.equals(p.getUniqueId())) {
            Lang.msg(p, "party.notleader");
            return;
        }
        UUID t = null;
        for (UUID u : pt.members) if (name(u).equalsIgnoreCase(targetName)) t = u;
        if (t == null || t.equals(p.getUniqueId())) {
            Lang.msg(p, "party.notmember", targetName);
            return;
        }
        pt.members.remove(t);
        byPlayer.remove(t);
        Player o = Bukkit.getPlayer(t);
        if (o != null) Lang.msg(o, "party.kicked.you");
        afterLeave(pt, name(t));
    }

    private void promote(Player p, String targetName) {
        Party pt = byPlayer.get(p.getUniqueId());
        if (pt == null || !pt.leader.equals(p.getUniqueId())) {
            Lang.msg(p, "party.notleader");
            return;
        }
        for (UUID u : pt.members)
            if (name(u).equalsIgnoreCase(targetName) && !u.equals(p.getUniqueId())) {
                pt.leader = u;
                tell(pt, "party.newleader", name(u));
                return;
            }
        Lang.msg(p, "party.notmember", targetName);
    }

    private void disband(Player p) {
        Party pt = byPlayer.get(p.getUniqueId());
        if (pt == null || !pt.leader.equals(p.getUniqueId())) {
            Lang.msg(p, "party.notleader");
            return;
        }
        tell(pt, "party.disbanded");
        for (UUID u : pt.members) byPlayer.remove(u);
        pt.members.clear();
    }

    /** /pc and /party chat: only the party reads it. */
    public void chat(Player p, String text) {
        Party pt = byPlayer.get(p.getUniqueId());
        if (pt == null) {
            Lang.msg(p, "party.none");
            return;
        }
        if (text.isBlank()) {
            Lang.msg(p, "party.usage");
            return;
        }
        if (plugin.punishments().mute(p.getUniqueId()) != null) {
            Lang.msg(p, "chat.muted");
            return;
        }
        String clean = net.kyori.adventure.text.minimessage.MiniMessage.miniMessage().escapeTags(text);
        for (Player o : online(pt)) o.sendMessage(Text.mm(Lang.t(o, "party.chat", Disguise.shown(p), clean)));
        plugin.getLogger().info("[Party] " + p.getName() + ": " + text);
    }

    // ---------------------------------------------------------------- menu

    private ItemStack head(UUID u, String title, List<String> lore) {
        ItemStack it = Items.make(Material.PLAYER_HEAD, title, lore);
        SkullMeta sm = (SkullMeta) it.getItemMeta();
        sm.setOwningPlayer(Bukkit.getOfflinePlayer(u));
        it.setItemMeta(sm);
        return it;
    }

    /** /party: the members, invite, leave or disband. */
    public void menu(Player p) {
        Party pt = byPlayer.get(p.getUniqueId());
        Menu m = Menu.themed(PackArt.Theme.DEFAULT, 4, Lang.t(p, "party.title"));
        if (pt == null) {
            m.set(13, Items.make(Material.CAKE, Lang.t(p, "party.empty.name"), Lang.lines(p, "party.empty.lore", Vip.tier(p) == 2 ? VIP_PLUS_MAX : MAX)));
        } else {
            int slot = 10;
            for (UUID u : pt.members) {
                boolean leader = u.equals(pt.leader);
                Player o = Bukkit.getPlayer(u);
                String where = o == null ? Lang.t(p, "report.offline") : plugin.busy(o) ? Lang.t(p, "party.where.game") : Lang.t(p, "party.where.lobby");
                List<String> lore = new ArrayList<>(Lang.lines(p, "party.member.lore", where));
                if (isLeader(p) && !leader) lore.add(Lang.t(p, "party.member.kick"));
                UUID id = u;
                m.set(slot++, head(u, (leader ? "<gold>★ " : "<white>") + name(u), lore), e -> {
                    if (isLeader(p) && !id.equals(p.getUniqueId()) && e.isRightClick()) {
                        kick(p, name(id));
                        menu(p);
                    }
                });
                if (slot == 17) slot = 19;
            }
        }
        if (pt == null || isLeader(p))
            m.set(30, Items.glow(Items.make(Material.LIME_DYE, Lang.t(p, "party.btn.invite"), Lang.lines(p, "party.btn.invite.lore"))),
                    e -> plugin.chat().ask(p, "party.ask.name", n -> invite(p, n.trim())));
        if (pt != null) {
            if (isLeader(p)) m.set(32, Items.make(Material.TNT, Lang.t(p, "party.btn.disband")), e -> { p.closeInventory(); disband(p); });
            else m.set(32, Items.make(Material.OAK_DOOR, Lang.t(p, "party.btn.leave")), e -> { p.closeInventory(); leave(p); });
        }
        m.set(31, Items.make(Material.BOOK, Lang.t(p, "party.btn.help"), Lang.lines(p, "party.btn.help.lore")));
        if (pt != null && isLeader(p) && pt.members.size() > 1)
            m.set(28, Items.glow(Items.make(Material.ENDER_PEARL, Lang.t(p, "party.btn.warp"), Lang.lines(p, "party.btn.warp.lore"))), e -> { p.closeInventory(); warp(p, "here"); });
        m.fill(Material.GRAY_STAINED_GLASS_PANE);
        p.openInventory(m.getInventory());
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        Player p = e.getPlayer();
        invites.remove(p.getUniqueId());
        Party pt = byPlayer.remove(p.getUniqueId());
        if (pt == null) return;
        pt.members.remove(p.getUniqueId());
        afterLeave(pt, p.getName());
    }
}
