package eu.theredline.core;

import eu.theredline.core.Lang.Language;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.entity.Display;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.event.entity.EntityDismountEvent;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.scheduler.BukkitRunnable;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Slime pads in the lobby: step on one and you fly in an arc to the island it points at.
 * Also the casino doorway (walking in takes you inside).
 */
public final class LaunchPads implements Listener {
    private static final String TAG = "rl_plugin_holo", SEAT = "rl_pad_seat";
    private final RedlineCore plugin;
    private final Set<UUID> flying = new HashSet<>();
    private final Map<UUID, Long> cooldown = new HashMap<>();

    public LaunchPads(RedlineCore plugin) {
        this.plugin = plugin;
    }

    /** Signs above the pads (one per language, shown by the lobby like its other signs). */
    public void spawnLabels() {
        if (Hub.on()) return; // the pads were on the old island lobby
        World w = plugin.lobby().world();
        for (LobbyBuilder.Pad pad : LobbyBuilder.PADS) {
            for (Language l : Language.values()) {
                TextDisplay d = w.spawn(new Location(w, pad.x() + 0.5, LobbyBuilder.Y + 2.4, pad.z() + 0.5), TextDisplay.class, t -> {
                    t.text(Text.mm(Lang.t(l, "pad.label", Lang.t(l, "pad." + pad.name()))));
                    t.setBillboard(Display.Billboard.CENTER);
                    t.setShadowed(true);
                    t.setBackgroundColor(Color.fromARGB(80, 0, 0, 0));
                    t.setPersistent(false);
                    t.setVisibleByDefault(false);
                    t.addScoreboardTag(TAG);
                });
                plugin.lobby().addLangHolo(l, d);
            }
        }
    }

    @EventHandler
    public void onMove(PlayerMoveEvent e) {
        if (!e.hasChangedBlock()) return;
        Player p = e.getPlayer();
        if (!plugin.lobby().isLobby(p.getWorld()) || p.getGameMode() == GameMode.SPECTATOR || flying.contains(p.getUniqueId())) return;
        int bx = e.getTo().getBlockX(), by = e.getTo().getBlockY(), bz = e.getTo().getBlockZ();
        if (by == LobbyBuilder.Y + 1 && bx == LobbyBuilder.CASINO_DOOR[0] && bz == LobbyBuilder.CASINO_DOOR[1]) {
            if (!plugin.busy(p)) plugin.casino().enter(p);
            return;
        }
        if (by != LobbyBuilder.Y + 1 || e.getTo().clone().add(0, -0.5, 0).getBlock().getType() != Material.SLIME_BLOCK) return;
        for (LobbyBuilder.Pad pad : LobbyBuilder.PADS) {
            if (Math.abs(bx - pad.x()) > 1 || Math.abs(bz - pad.z()) > 1) continue;
            long now = System.currentTimeMillis();
            if (now - cooldown.getOrDefault(p.getUniqueId(), 0L) < 1500 || plugin.busy(p)) return;
            cooldown.put(p.getUniqueId(), now);
            fly(p, new Location(p.getWorld(), pad.tx(), LobbyBuilder.Y + 1, pad.tz()));
            return;
        }
    }

    /**
     * Flies the player along an arc to the target. They ride an invisible display entity that is moved
     * every tick with client-side smoothing, so the flight is smooth and can't be steered or cut short.
     */
    private void fly(Player p, Location target) {
        Location start = p.getLocation().clone();
        double dist = Math.hypot(target.getX() - start.getX(), target.getZ() - start.getZ());
        int total = (int) (20 + dist * 0.6);
        double height = 6 + dist * 0.22;
        float yaw = (float) Math.toDegrees(Math.atan2(-(target.getX() - start.getX()), target.getZ() - start.getZ()));
        flying.add(p.getUniqueId());
        World w = p.getWorld();
        ItemDisplay seat = w.spawn(start, ItemDisplay.class, d -> {
            d.setPersistent(false);
            d.setTeleportDuration(2);
            d.addScoreboardTag(SEAT);
        });
        seat.addPassenger(p);
        w.playSound(start, Sound.BLOCK_SLIME_BLOCK_FALL, 1f, 0.8f);
        w.playSound(start, Sound.ENTITY_FIREWORK_ROCKET_LAUNCH, 0.8f, 1.2f);
        w.spawnParticle(Particle.ITEM_SLIME, start, 25, .5, .2, .5, .1);
        new BukkitRunnable() {
            int t;

            @Override
            public void run() {
                if (!p.isOnline() || !seat.isValid()) {
                    stop(false);
                    return;
                }
                t++;
                if (t > total) {
                    stop(true);
                    return;
                }
                double s = (double) t / total;
                Location at = new Location(w, start.getX() + (target.getX() - start.getX()) * s,
                        start.getY() + (target.getY() - start.getY()) * s + height * 4 * s * (1 - s),
                        start.getZ() + (target.getZ() - start.getZ()) * s, yaw, 0);
                seat.teleport(at); // passengers stay on by default since 1.21.10
                if (t % 2 == 0) w.spawnParticle(Particle.CLOUD, at, 2, .15, .1, .15, 0);
            }

            private void stop(boolean landed) {
                cancel();
                flying.remove(p.getUniqueId());
                seat.eject();
                seat.remove();
                if (!p.isOnline()) return;
                Location land = target.clone();
                land.setYaw(yaw);
                land.setPitch(p.getLocation().getPitch());
                if (landed) {
                    p.teleport(land);
                    w.playSound(land, Sound.BLOCK_SLIME_BLOCK_STEP, 1f, 1f);
                }
                p.setFallDistance(0);
                cooldown.put(p.getUniqueId(), System.currentTimeMillis());
            }
        }.runTaskTimer(plugin, 1L, 1L);
    }

    /** No jumping off mid-flight. */
    @EventHandler
    public void onDismount(EntityDismountEvent e) {
        if (e.getEntity() instanceof Player p && flying.contains(p.getUniqueId()) && e.getDismounted().getScoreboardTags().contains(SEAT)) e.setCancelled(true);
    }
}
