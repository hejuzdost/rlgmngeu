package eu.theredline.core;

import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Player;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * A smooth cutscene camera. Teleporting the player every tick stutters (the client can't smooth its own
 * position); instead the player (a spectator) watches an invisible marker armour stand that the server moves
 * every tick - the client glides other entities between updates. A cut moves the player there first and
 * starts watching the new stand two ticks later, once the client knows it (watching an entity the client
 * hasn't seen yet does nothing - that is how the camera used to get stuck).
 */
final class CameraRig {
    private static final int SETTLE = 2;
    private final Map<UUID, ArmorStand> stands = new HashMap<>();
    private final Map<UUID, Integer> settling = new HashMap<>();

    /** The camera at {@code eye} (with its yaw and pitch); {@code cut} jumps there instead of gliding. */
    void frame(Player p, Location eye, boolean cut) {
        UUID id = p.getUniqueId();
        ArmorStand s = stands.get(id);
        if (cut || s == null || !s.isValid() || !s.getWorld().equals(eye.getWorld())) {
            if (p.getSpectatorTarget() != null) p.setSpectatorTarget(null);
            if (s != null) s.remove();
            p.teleport(under(p, eye));
            s = eye.getWorld().spawn(eye, ArmorStand.class, a -> {
                a.setMarker(true);
                a.setInvisible(true);
                a.setGravity(false);
                a.setInvulnerable(true);
                a.setSilent(true);
                a.setPersistent(false);
                a.setCollidable(false);
                a.addScoreboardTag("rl_camera");
            });
            stands.put(id, s);
            settling.put(id, SETTLE);
            return;
        }
        s.teleport(feet(s, eye));
        Integer wait = settling.get(id);
        if (wait != null) {
            p.teleport(under(p, eye));
            if (wait > 0) settling.put(id, wait - 1);
            else {
                settling.remove(id);
                if (p.getGameMode() == GameMode.SPECTATOR) p.setSpectatorTarget(s);
            }
        } else if (p.getGameMode() == GameMode.SPECTATOR && p.getSpectatorTarget() != s) p.setSpectatorTarget(s);
    }

    /** Where the player stands so that their own eyes are at {@code eye}: without it the picture jumped 1.6 blocks at every cut. */
    private static Location under(Player p, Location eye) {
        return eye.clone().subtract(0, p.getEyeHeight(), 0);
    }

    /** The stand's position so that its eyes are at {@code eye}. */
    private static Location feet(ArmorStand s, Location eye) {
        Location l = eye.clone().subtract(0, s.getEyeHeight(), 0);
        l.setYaw(eye.getYaw());
        l.setPitch(eye.getPitch());
        return l;
    }

    /** The end: the player stops watching and the stand goes. */
    void release(Player p) {
        UUID id = p.getUniqueId();
        settling.remove(id);
        ArmorStand s = stands.remove(id);
        if (p.isOnline() && p.getSpectatorTarget() != null) p.setSpectatorTarget(null);
        if (s != null) s.remove();
    }
}
