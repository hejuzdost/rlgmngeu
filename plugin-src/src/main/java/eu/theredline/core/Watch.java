package eu.theredline.core;

import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * /sledovat: a team member follows a suspect unseen, from their eyes, across worlds, and comes back to the lobby when
 * done. Only starts from the main lobby, so that nobody's survival or skyblock inventory is ever at stake.
 */
public final class Watch implements Listener {
    private final RedlineCore plugin;
    private final Map<UUID, UUID> watching = new HashMap<>();
    private final Set<UUID> madeVanished = new HashSet<>();

    public Watch(RedlineCore plugin) {
        this.plugin = plugin;
    }

    public void start() {
        Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 20L, 20L);
    }

    /** Who they are watching, or null. */
    public Player target(Player p) {
        UUID t = watching.get(p.getUniqueId());
        return t == null ? null : Bukkit.getPlayer(t);
    }

    public boolean isWatching(Player p) {
        return watching.containsKey(p.getUniqueId());
    }

    public void command(Player p, String[] args) {
        if (Rank.level(p) < Rank.STAFF) {
            Lang.msg(p, "cmd.noperm");
            return;
        }
        if (args.length == 0) {
            if (isWatching(p)) stop(p, "watch.stopped");
            else Lang.msg(p, "watch.usage");
            return;
        }
        Player t = Bukkit.getPlayerExact(args[0]);
        if (t == null) {
            Lang.msg(p, "cmd.player.unknown", args[0]);
            return;
        }
        begin(p, t);
    }

    public void begin(Player p, Player t) {
        if (t.equals(p)) return;
        if (isWatching(p)) {
            // on to somebody else
            watching.put(p.getUniqueId(), t.getUniqueId());
            lockOn(p, t);
            return;
        }
        if (plugin.duty().isOnDuty(p) || plugin.busy(p) || plugin.devMode().isActive(p) || plugin.buildMode().isActive(p) || plugin.mapEdits().isActive(p) || !plugin.lobby().isLobby(p.getWorld())) {
            Lang.msg(p, "watch.lobby");
            return;
        }
        plugin.leaveQueues(p);
        p.closeInventory();
        plugin.cosmetics().stopMorph(p);
        watching.put(p.getUniqueId(), t.getUniqueId());
        if (!plugin.duty().isVanished(p)) {
            plugin.duty().setVanished(p, true);
            madeVanished.add(p.getUniqueId());
        }
        p.getInventory().clear();
        p.setGameMode(GameMode.SPECTATOR);
        lockOn(p, t);
        Lang.msg(p, "watch.started", t.getName());
        plugin.punishments().staff("watch.staff", l -> new Object[]{p.getName(), t.getName()});
    }

    private void lockOn(Player p, Player t) {
        p.teleport(t);
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            // they must be able to see who they watch (a Duels match hides its players from everyone else)
            plugin.gameLobby().refreshVisibility();
            if (isWatching(p) && t.isOnline() && p.getGameMode() == GameMode.SPECTATOR && p.getWorld().equals(t.getWorld())) p.setSpectatorTarget(t);
        }, 5L);
    }

    private void tick() {
        for (Map.Entry<UUID, UUID> e : new HashMap<>(watching).entrySet()) {
            Player p = Bukkit.getPlayer(e.getKey()), t = Bukkit.getPlayer(e.getValue());
            if (p == null) continue;
            if (t == null) {
                stop(p, "watch.left");
                continue;
            }
            // shift gets off the player to look around; too far away or another world brings them back
            if (!p.getWorld().equals(t.getWorld()) || p.getLocation().distanceSquared(t.getLocation()) > 64 * 64) lockOn(p, t);
            p.sendActionBar(Text.mm(Lang.t(p, "watch.bar", t.getName(), plugin.gameLobby().serverName(t))));
        }
    }

    private void stop(Player p, String key) {
        UUID u = p.getUniqueId();
        watching.remove(u);
        if (p.getGameMode() == GameMode.SPECTATOR) p.setSpectatorTarget(null);
        p.setGameMode(GameMode.ADVENTURE);
        plugin.lobby().sendToLobby(p, true);
        if (madeVanished.remove(u) && plugin.duty().isVanished(p)) plugin.duty().setVanished(p, false);
        Lang.msg(p, key);
    }

    /** Last of all: until then saves on the way out must see they are only watching, see Survival.save. */
    @EventHandler(priority = EventPriority.MONITOR)
    public void onQuit(PlayerQuitEvent e) {
        UUID u = e.getPlayer().getUniqueId();
        watching.remove(u);
        madeVanished.remove(u);
    }
}
