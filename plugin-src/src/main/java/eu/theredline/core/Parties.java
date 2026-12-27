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

    private record Invite(Party party, UUID from, long at) {}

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

    /** How bringing one member to the leader ended. */
    private enum Came { HERE, CAME, WATCHING, STAYED }

    /** What became of everybody, for the message to the leader. */
    private static final class Trip {
        int came, here;
        final List<String> watching = new ArrayList<>(), stayed = new ArrayList<>();

        void add(Player m, Came c) {
            switch (c) {
                case HERE -> here++;
                case CAME -> came++;
                case WATCHING -> watching.add(Disguise.shown(m));
                case STAYED -> stayed.add(Disguise.shown(m));
            }
        }
    }

    /**
     * Can this member be taken along? Not from a running game, nor out of survival or skyblock (their own
     * long sessions with their own inventory), nor from staff work or the AFK cell - those just hear where
     * the party went.
     */
    private boolean movable(Player m, Player leader) {
        if (m.isDead() || plugin.busy(m) || plugin.occupied(m) || plugin.survival().isSurvival(m.getWorld()) || plugin.skyblock().isSkyblock(m.getWorld())) {
            Lang.msg(m, "party.follow.busy", Disguise.shown(leader));
            return false;
        }
        return true;
    }

    /** Into the hub first, properly out of wherever they are: every game and world is entered from there. */
    private void toHub(Player m) {
        plugin.victory().letGo(m);
        plugin.leaveQueues(m);
        if (!plugin.lobby().inMainLobby(m)) plugin.toLobby(m);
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

    /** One member to the leader's game: the same queue, into the running game if it takes newcomers, else to watch it. */
    private Came bring(Player m, Player leader, Arena a) {
        if (a.inQueue(m) || a.isPlaying(m)) return Came.HERE;
        boolean waiting = a.inQueue(leader);
        if (!waiting && Spectate.watching(m) && m.getWorld().equals(leader.getWorld())) return Came.HERE;
        if (!movable(m, leader)) return Came.STAYED;
        toHub(m);
        if (waiting || a.joinsLate()) a.join(m);
        if (a.inQueue(m) || a.isPlaying(m)) {
            Lang.msg(m, "party.follow", Disguise.shown(leader));
            return Came.CAME;
        }
        if (!waiting && Spectate.watch(m, leader)) {
            Lang.msg(m, "party.follow.watch", Disguise.shown(leader));
            return Came.WATCHING;
        }
        return Came.STAYED;
    }

    /** One member to the world the leader is in. */
    private Came bring(Player m, Player leader, String dest) {
        if (here(m).equals(dest)) return Came.HERE;
        if (!movable(m, leader)) return Came.STAYED;
        toHub(m);
        if (dest.equals("parkour")) plugin.parkour().play(m, plugin.parkour().courseOf(leader));
        else go(m, dest);
        if (!here(m).equals(dest)) return Came.STAYED;
        Lang.msg(m, "party.follow", Disguise.shown(leader));
        return Came.CAME;
    }

    /** The leader hears who came; after /party warp also who couldn't and that nobody was missing. */
    private void report(Player leader, Trip t, boolean asked) {
        if (t.came > 0) Lang.msg(leader, "party.brought", t.came);
        if (!t.watching.isEmpty()) Lang.msg(leader, "party.brought.watch", String.join(", ", t.watching));
        if (!asked) return;
        if (!t.stayed.isEmpty()) Lang.msg(leader, "party.stayed", String.join(", ", t.stayed));
        else if (t.came == 0 && t.watching.isEmpty()) Lang.msg(leader, t.here > 0 ? "party.warp.allhere" : "party.warp.alone");
    }

    /** The leader just joined {@code target} (its queue, or a running game that takes newcomers): the rest of the party comes along. */
    public void follow(Player leader, Arena target) {
        Party pt = led(leader);
        if (pt == null || !target.inQueue(leader) && !target.isPlaying(leader)) return;
        Trip t = new Trip();
        for (Player m : others(pt)) {
            // still at the winners' show: they come when it lets them go (see rejoin)
            if (!plugin.victory().holds(m)) t.add(m, bring(m, leader, target));
        }
        report(leader, t, false);
    }

    /** After the winners' show: a member goes where the leader waits or plays by now. False: nowhere to follow them to. */
    public boolean rejoin(Player m) {
        Party pt = byPlayer.get(m.getUniqueId());
        Player leader = pt == null || pt.leader.equals(m.getUniqueId()) ? null : Bukkit.getPlayer(pt.leader);
        Arena a = leader == null ? null : plugin.arenaOf(leader);
        if (a == null || !a.inQueue(leader) && !a.joinsLate()) return false;
        Came c = bring(m, leader, a);
        return c == Came.CAME || c == Came.HERE;
    }

    /** The leader went to the Duels lobby, survival, skyblock, the factory or the tower: the party comes too. */
    public void followTo(Player leader, String dest) {
        Party pt = led(leader);
        if (pt == null) return;
        Trip t = new Trip();
        for (Player m : others(pt)) if (!plugin.victory().holds(m)) t.add(m, bring(m, leader, dest));
        report(leader, t, false);
    }

    /** The leader got into one of those worlds (any way): the party comes. Not for a portal inside the same survival. */
    @EventHandler
    public void onWorld(org.bukkit.event.player.PlayerChangedWorldEvent e) {
        Player p = e.getPlayer();
        if (led(p) == null || place(e.getFrom()).equals(place(p.getWorld()))) return;
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (!p.isOnline() || plugin.occupied(p) || Spectate.watching(p)) return;
            String dest = here(p);
            if (!dest.isEmpty() && !dest.equals("lobby") && !dest.equals("parkour")) followTo(p, dest);
        });
    }

    // ---------------------------------------------------------------- /party warp

    /** Where one can send the party: id, icon, name (minigames by their queue, worlds by entering them). */
    private static final Object[][] WARPS = {
            {"bw", Material.RED_BED, "<yellow><bold>BedWars"}, 
            {"pg", Material.FIREWORK_ROCKET, "<gradient:#ff5fd2:#ffd36a><bold>Party Games"},
            {"pl", Material.BEDROCK, "<light_purple><bold>Pillars"},
            {"spb", Material.SEA_LANTERN, "<aqua><bold>Speed Builders"},
            {"bb", Material.BRICKS, "<light_purple><bold>Build Battle"}, {"spy", Material.SPYGLASS, "<aqua><bold>Find the Spy"}, {"duels", Material.DIAMOND_SWORD, "<red><bold>Duels"},
            {"survival", Material.GRASS_BLOCK, "<green><bold>Survival"}, {"bubble", Material.HEART_OF_THE_SEA, "<light_purple><bold>Bublina Survival"}, {"skyblock", Material.OAK_SAPLING, "<aqua><bold>Skyblock"},
            {"tycoon", Material.DROPPER, "<red><bold>Redline Factory"},
            {"lobby", Material.LODESTONE, "<white><bold>Lobby"}};

    private static String alias(String s) {
        return switch (s.toLowerCase()) {
            case "bedwars" -> "bw";
            case "partygames", "party" -> "pg";
            case "pillars" -> "pl";
            case "speedbuilders" -> "spb";
            case "buildbattle" -> "bb";
            case "findthespy", "fts", "spion" -> "spy";
            case "duel", "pvp" -> "duels";
            case "factory", "tovarna" -> "tycoon";
            case "bublina", "bubbles" -> "bubble";
            case "hub", "spawn" -> "lobby";
            case "ke", "mne", "me", "here", "tady" -> "here";
            default -> s.toLowerCase();
        };
    }

    private Games<? extends Arena> games(String id) {
        return switch (id) {
            case "bw" -> plugin.bedwars();
            case "pg" -> plugin.partyGames();
            case "pl" -> plugin.pillars();
            case "spb" -> plugin.speedBuilders();
            case "bb" -> plugin.buildBattle();
            case "spy" -> plugin.spy();
            default -> null;
        };
    }

    /** The world of its own this is, in warp ids ("" = none of them: the lobby world, a game's map...). */
    private String place(org.bukkit.World w) {
        if (plugin.duels().isWorld(w)) return "duels";
        if (plugin.survival().isBubble(w)) return "bubble";
        if (plugin.survival().isSurvival(w)) return "survival";
        if (plugin.skyblock().isSkyblock(w)) return "skyblock";
        if (plugin.tycoon().isTycoon(w)) return "tycoon";
        if (plugin.tower().isTower(w)) return "tower";
        return "";
    }

    /** Where a player is now, in warp ids ("" = somewhere else, e.g. in a running game). */
    private String here(Player p) {
        String own = place(p.getWorld());
        if (!own.isEmpty()) return own;
        if (plugin.parkour().inRun(p)) return "parkour";
        if (plugin.lobby().isLobby(p.getWorld()) && !plugin.gameLobby().inside(p.getLocation())) return "lobby";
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
            case "tower" -> plugin.tower().enter(p);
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
            warpHere(p, pt);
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

    /**
     * Everyone to where the leader is: the same queue, the same game (playing if it takes newcomers, else watching it
     * until the round ends), the round the leader watches, the same world, or right next to them in the hub.
     */
    private void warpHere(Player p, Party pt) {
        Arena a = plugin.arenaOf(p);
        String dest = here(p);
        if (plugin.occupied(p) || plugin.crates().inSession(p) || a == null && dest.isEmpty() && !Spectate.watching(p)) {
            Lang.msg(p, "party.warp.notnow");
            return;
        }
        Trip t = new Trip();
        for (Player m : others(pt)) {
            if (a != null) t.add(m, bring(m, p, a));
            else if (Spectate.watching(p)) {
                if (Spectate.watching(m) && m.getWorld().equals(p.getWorld())) t.add(m, Came.HERE);
                else if (!movable(m, p)) t.add(m, Came.STAYED);
                else {
                    toHub(m);
                    t.add(m, Spectate.watch(m, p) ? Came.CAME : Came.STAYED);
                }
            } else if (!dest.equals("lobby")) t.add(m, bring(m, p, dest));
            else if (!movable(m, p)) t.add(m, Came.STAYED);
            else {
                toHub(m);
                m.teleport(p.getLocation());
                Lang.msg(m, "party.follow", Disguise.shown(p));
                t.add(m, Came.CAME);
            }
        }
        report(p, t, true);
    }

    private static String name(String dest) {
        for (Object[] w : WARPS) if (w[0].equals(dest)) return (String) w[2];
        return dest;
    }

    private void warpMenu(Player p) {
        Menu m = Menu.look(p, MenuLook.PARTY_WARP, Lang.t(p, "party.warp.title")).icons();
        // seven games, four worlds and the lobby, as WARPS has them
        int[] slots = {11, 12, 13, 14, 15, 16, 17, 20, 21, 22, 23, 24};
        for (int i = 0; i < WARPS.length && i < slots.length; i++) {
            String id = (String) WARPS[i][0];
            m.chip(slots[i], id.equals("lobby") ? 3 : 1, Items.make((Material) WARPS[i][1], id.equals("bubble") ? Lang.t(p, "server.bubble.name") : (String) WARPS[i][2], Lang.lines(p, "party.warp.lore")), e -> {
                p.closeInventory();
                warp(p, id);
            });
        }
        m.chip(0, 9, Items.glow(Items.make(Material.ENDER_PEARL, Lang.t(p, "party.warp.here"), Lang.lines(p, "party.warp.here.lore"))), e -> {
            p.closeInventory();
            warp(p, "here");
        });
        m.back(p, () -> menu(p));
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
        // (someone who only invited others and is still alone can be invited)
        if (byPlayer.containsKey(t.getUniqueId()) && byPlayer.get(t.getUniqueId()).members.size() > 1) {
            Lang.msg(p, "party.other", Disguise.shown(t));
            return;
        }
        if (pt.members.size() >= max(pt)) {
            Lang.msg(p, "party.full", max(pt));
            return;
        }
        invites.put(t.getUniqueId(), new Invite(pt, p.getUniqueId(), System.currentTimeMillis()));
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
        Party pt = inv.party(), mine = byPlayer.get(p.getUniqueId());
        // disbanded meanwhile, or whoever invited them is no longer in it
        if (!pt.members.contains(inv.from()) || pt == mine) {
            Lang.msg(p, "party.noinvite");
            return;
        }
        if (pt.members.size() >= max(pt)) {
            Lang.msg(p, "party.full", max(pt));
            return;
        }
        if (mine != null && mine.members.size() == 1) {
            mine.members.clear();
            byPlayer.remove(p.getUniqueId());
        } else if (mine != null) leave(p);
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
        Heads.owner(sm, Bukkit.getOfflinePlayer(u));
        it.setItemMeta(sm);
        return it;
    }

    /** /party: the members, invite, leave or disband. */
    public void menu(Player p) {
        Party pt = byPlayer.get(p.getUniqueId());
        Menu m = Menu.look(p, pt == null ? MenuLook.PARTY_NONE : isLeader(p) ? MenuLook.PARTY_LEAD : MenuLook.PARTY_MEMBER, Lang.t(p, "party.title")).icons();
        if (pt == null) {
            m.card(0, 9, 2, Items.make(Material.CAKE, Lang.t(p, "party.empty.name"), Lang.lines(p, "party.empty.lore", Vip.tier(p) == 2 ? VIP_PLUS_MAX : MAX)), null);
        } else {
            int slot = 2;
            for (UUID u : pt.members) {
                boolean leader = u.equals(pt.leader);
                Player o = Bukkit.getPlayer(u);
                String where = o == null ? Lang.t(p, "report.offline") : Lang.t(p, Spectate.watching(o) ? "party.where.watch"
                        : plugin.inAnyQueue(o) ? "party.where.queue" : plugin.busy(o) ? "party.where.game" : "party.where.free", plugin.gameLobby().serverName(o));
                List<String> lore = new ArrayList<>(Lang.lines(p, "party.member.lore", where));
                if (isLeader(p) && !leader) lore.add(Lang.t(p, "party.member.kick"));
                UUID id = u;
                m.set(slot++, head(u, (leader ? "<gold>★ " : "<white>") + name(u), lore), e -> {
                    if (isLeader(p) && !id.equals(p.getUniqueId()) && e.isRightClick()) {
                        kick(p, name(id));
                        menu(p);
                    }
                });
                if (slot == 9) slot = 11;
            }
        }
        if (pt == null || isLeader(p))
            m.chip(18, 5, PackMenuIcons.with(Items.glow(Items.make(Material.LIME_DYE, Lang.t(p, "party.btn.invite"), Lang.lines(p, "party.btn.invite.lore"))), "inv_party"),
                    e -> plugin.chat().ask(p, "party.ask.name", n -> invite(p, n.trim())));
        if (pt != null) {
            if (isLeader(p)) m.chip(27, 5, PackMenuIcons.with(Items.make(Material.TNT, Lang.t(p, "party.btn.disband")), "m_no"), e -> { p.closeInventory(); disband(p); });
            else m.chip(18, 5, Items.make(Material.OAK_DOOR, Lang.t(p, "party.btn.leave")), e -> { p.closeInventory(); leave(p); });
        }
        m.chip(pt != null && isLeader(p) ? 32 : 23, 4, Items.make(Material.BOOK, Lang.t(p, "party.btn.help"), Lang.lines(p, "party.btn.help.lore")), null);
        if (pt != null && isLeader(p))
            m.chip(23, 4, Items.glow(Items.make(Material.ENDER_PEARL, Lang.t(p, "party.btn.warp"), Lang.lines(p, "party.btn.warp.lore"))), e -> { p.closeInventory(); warp(p, "here"); });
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
