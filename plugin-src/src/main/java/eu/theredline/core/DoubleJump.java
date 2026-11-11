package eu.theredline.core;

import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerToggleFlightEvent;
import org.bukkit.util.Vector;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

/**
 * Double jump in the hub: a second press of jump in the air throws the player forward and up, with a sound and a
 * puff of cloud. It works the usual way: flight is allowed while standing, and switching it on is the jump.
 * Not on the game lobby island, not in a game, not for VIPs flying with /fly, nor for the team in staff, dev or build mode.
 */
public final class DoubleJump implements Listener {
    private final RedlineCore plugin;
    /** Players whose allowed flight is ours (the double jump), not someone else's. */
    private final Set<UUID> armed = new HashSet<>();

    public DoubleJump(RedlineCore plugin) {
        this.plugin = plugin;
        Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 20L, 3L);
    }

    private boolean wanted(Player p) {
        GameMode g = p.getGameMode();
        return (g == GameMode.ADVENTURE || g == GameMode.SURVIVAL) && plugin.lobby().isLobby(p.getWorld())
                && !plugin.gameLobby().inside(p.getLocation()) && !plugin.busy(p) && !plugin.vip().flies(p)
                && !plugin.duty().isOnDuty(p) && !plugin.devMode().isActive(p) && !plugin.buildMode().isActive(p)
                && !plugin.mapEdits().isActive(p) && !plugin.victory().holds(p) && p.getVehicle() == null;
    }

    @SuppressWarnings("deprecation")
    private void tick() {
        for (Player p : Bukkit.getOnlinePlayers()) {
            UUID u = p.getUniqueId();
            if (!wanted(p)) {
                if (armed.remove(u) && plugin.lobby().isLobby(p.getWorld()) && !p.isFlying()
                        && (p.getGameMode() == GameMode.ADVENTURE || p.getGameMode() == GameMode.SURVIVAL)
                        && !plugin.vip().flies(p) && !plugin.duty().isOnDuty(p) && !plugin.devMode().isActive(p)
                        && !plugin.buildMode().isActive(p) && !plugin.mapEdits().isActive(p)) p.setAllowFlight(false);
                continue;
            }
            // ready again once back on the ground
            if (p.isOnGround() && !p.getAllowFlight()) {
                p.setAllowFlight(true);
                armed.add(u);
            }
        }
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onToggle(PlayerToggleFlightEvent e) {
        Player p = e.getPlayer();
        if (!e.isFlying() || !armed.remove(p.getUniqueId())) return;
        e.setCancelled(true);
        p.setFlying(false);
        p.setAllowFlight(false);
        if (!wanted(p)) return;
        Vector v = p.getLocation().getDirection().setY(0);
        if (v.lengthSquared() > 0) v.normalize();
        p.setVelocity(v.multiply(0.9).setY(0.95));
        p.setFallDistance(0);
        Location at = p.getLocation();
        p.getWorld().playSound(at, Sound.ENTITY_BREEZE_JUMP, 0.8f, 1.3f);
        p.getWorld().playSound(at, Sound.ENTITY_BAT_TAKEOFF, 0.4f, 1.6f);
        p.getWorld().spawnParticle(Particle.CLOUD, at, 12, 0.3, 0.05, 0.3, 0.02);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        if (armed.remove(e.getPlayer().getUniqueId())) e.getPlayer().setAllowFlight(false);
    }
}
