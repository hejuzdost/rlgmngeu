package eu.theredline.core;

import eu.theredline.core.Lang.Language;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.scoreboard.Scoreboard;
import org.bukkit.scoreboard.Team;

import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Flag + rank tag in front of every name, above heads and in the tab list.
 * Every player has their own scoreboard, so each viewer gets a team per online player;
 * the flag is an image for viewers with the resource pack and [EN]/[CZ] text otherwise.
 * Teams are named by rank so the tab list is sorted staff-first.
 */
public final class NameTags implements Listener {
    private final RedlineCore plugin;
    private final Set<UUID> hidden = ConcurrentHashMap.newKeySet();
    /** Minigames can replace the rank tag with a team tag and colour (e.g. BedWars). */
    private final java.util.Map<UUID, String> gamePrefix = new ConcurrentHashMap<>();
    private final java.util.Map<UUID, net.kyori.adventure.text.format.NamedTextColor> gameColor = new ConcurrentHashMap<>();

    public NameTags(RedlineCore plugin) {
        this.plugin = plugin;
    }

    public void start() {
        Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            for (Player p : Bukkit.getOnlinePlayers()) tab(p);
        }, 40L, 40L);
    }

    /** The flag of {@code target} as seen by {@code viewer} (null viewer = console). */
    public String flag(Player viewer, Player target) {
        PlayerData d = plugin.data(target);
        if (d.lang == null) return "";
        Region r = Region.of(d);
        if (viewer != null && plugin.pack().hasPack(viewer)) return "<white>" + r.glyph + "</white>";
        return "<dark_gray>[<white>" + r.code.toUpperCase() + "<dark_gray>]";
    }

    /** Flag and rank tag, with a trailing space when non-empty. */
    public String prefix(Player viewer, Player target) {
        String f = flag(viewer, target);
        Rank shown = Rank.shown(target);
        String tag = viewer != null && plugin.pack().hasPack(viewer) && PackArt.hasBadge(shown)
                ? "<white>" + (char) (PackArt.BADGE + shown.ordinal()) + "</white>" : shown.tag;
        StringBuilder sb = new StringBuilder();
        if (!f.isEmpty()) sb.append(f).append(' ');
        if (!tag.isEmpty()) sb.append(tag).append(' ');
        return sb.toString();
    }

    private static String teamName(Player target) {
        return String.format("%03d", 999 - Rank.shown(target).level) + target.getName();
    }

    /** How each name looks on a viewer's scoreboard now (by account name): what hasn't changed isn't sent again. */
    private record Seen(Scoreboard board, java.util.Map<String, String> looks) {}
    private final java.util.Map<UUID, Seen> seen = new java.util.HashMap<>();

    private void apply(Player viewer, Player target) {
        Scoreboard sb = Sidebar.board(viewer);
        Seen known = seen.get(viewer.getUniqueId());
        if (known == null || known.board != sb) seen.put(viewer.getUniqueId(), known = new Seen(sb, new java.util.HashMap<>()));
        String name = teamName(target);
        Team old = sb.getEntryTeam(target.getName());
        if (old != null && !old.getName().equals(name)) {
            old.removeEntry(target.getName());
            if (old.getEntries().isEmpty()) old.unregister();
        }
        Team t = sb.getTeam(name);
        boolean fresh = t == null;
        if (fresh) t = sb.registerNewTeam(name);
        String team = gamePrefix.get(target.getUniqueId());
        String front = team != null ? team : prefix(viewer, target);
        String badge = NameBadges.in(viewer, target);
        String back = " " + Levels.tag(viewer, target) + (badge.isEmpty() ? "" : " " + badge);
        var own = Vip.nameColor(target);
        var color = gameColor.getOrDefault(target.getUniqueId(), own != null ? own : Rank.shown(target).color);
        // a disguised player's real name stays hidden; Disguise draws the nick instead
        boolean hide = hidden.contains(target.getUniqueId()) || plugin.disguise().nicked(target);
        // nobody pushes anybody around in the lobby (the spawn gets crowded); in the games bodies collide as usual
        boolean through = plugin.lobby().isLobby(target.getWorld());
        String look = String.join("\n", name, front, back, String.valueOf(color), String.valueOf(hide), String.valueOf(through));
        String before = known.looks.put(target.getName(), look);
        if (!fresh && look.equals(before) && t.hasEntry(target.getName())) return;
        t.prefix(Text.mm(front));
        t.suffix(Text.mm(back));
        t.color(color);
        t.setOption(Team.Option.NAME_TAG_VISIBILITY, hide ? Team.OptionStatus.NEVER : Team.OptionStatus.ALWAYS);
        t.setOption(Team.Option.COLLISION_RULE, through ? Team.OptionStatus.NEVER : Team.OptionStatus.ALWAYS);
        if (!t.hasEntry(target.getName())) t.addEntry(target.getName());
    }

    /** A player's name changed (/name): drop the old name from every scoreboard. */
    public void forget(String oldName) {
        for (Player v : Bukkit.getOnlinePlayers()) {
            Team t = Sidebar.board(v).getEntryTeam(oldName);
            if (t == null) continue;
            t.removeEntry(oldName);
            if (t.getEntries().isEmpty()) t.unregister();
        }
    }

    /** Redraw every name as seen by one viewer (e.g. after they loaded the pack). */
    public void refreshViewer(Player viewer) {
        for (Player t : Bukkit.getOnlinePlayers()) apply(viewer, t);
        tab(viewer);
    }

    /** Redraw one player's name for everyone (e.g. after a rank or language change). */
    public void refreshTarget(Player target) {
        for (Player v : Bukkit.getOnlinePlayers()) apply(v, target);
    }

    /** Show a team tag instead of the rank (null clears it). */
    public void setGameTag(Player target, String prefix, net.kyori.adventure.text.format.NamedTextColor color) {
        if (prefix == null) {
            gamePrefix.remove(target.getUniqueId());
            gameColor.remove(target.getUniqueId());
        } else {
            gamePrefix.put(target.getUniqueId(), prefix);
            gameColor.put(target.getUniqueId(), color);
        }
        refreshTarget(target);
    }

    public boolean isHidden(Player target) {
        return hidden.contains(target.getUniqueId());
    }

    /** Hide or show a player's name tag above their head (Find the Spy). */
    public void setHidden(Player target, boolean hide) {
        if (hide) hidden.add(target.getUniqueId());
        else hidden.remove(target.getUniqueId());
        refreshTarget(target);
    }

    public void tab(Player p) {
        // the footer: how many play this game (every round and its queue) and how many are on the whole server
        String game = plugin.gameLobby().serverName(p);
        int inGame = 0, all = 0;
        for (Player o : Bukkit.getOnlinePlayers()) {
            if (o != p && plugin.duty().isVanished(o)) continue;
            all++;
            if (game.equals(plugin.gameLobby().serverName(o))) inGame++;
        }
        p.sendPlayerListHeaderAndFooter(Text.mm(Lang.t(p, "tab.header")), Text.mm(Lang.t(p, "tab.footer.server", game, inGame, all)));
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onJoin(PlayerJoinEvent e) {
        refreshViewer(e.getPlayer());
        refreshTarget(e.getPlayer());
    }

    /** Into or out of Duels: the Duels rank behind the names comes and goes. */
    @EventHandler
    public void onWorld(org.bukkit.event.player.PlayerChangedWorldEvent e) {
        Player p = e.getPlayer();
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (!p.isOnline()) return;
            refreshViewer(p);
            refreshTarget(p);
        }, 2L);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        Player p = e.getPlayer();
        hidden.remove(p.getUniqueId());
        gamePrefix.remove(p.getUniqueId());
        gameColor.remove(p.getUniqueId());
        seen.remove(p.getUniqueId());
        for (Seen s : seen.values()) s.looks.remove(p.getName());
        String name = teamName(p);
        for (Player v : Bukkit.getOnlinePlayers()) {
            if (v.equals(p)) continue;
            Team t = Sidebar.board(v).getTeam(name);
            if (t != null) t.unregister();
        }
    }
}
