package eu.theredline.core;

import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.data.Bisected;
import org.bukkit.block.data.type.Stairs;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.util.Vector;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Sitting on stairs in the lobby and the casino: right click a stair (the right way up) and the player sits on it,
 * looking away from its back; sneak to get up. One player per stair. The seat is an empty item display that is never
 * saved, so a restart leaves nothing behind.
 */
public final class Seats implements Listener {
    private static final String TAG = "rlgmng_seat";
    private final RedlineCore plugin;
    /** Seat entity -> the stair it stands on. */
    private final Map<UUID, Block> seats = new HashMap<>();

    public Seats(RedlineCore plugin) {
        this.plugin = plugin;
        // seats from before a crash: gone
        org.bukkit.Bukkit.getScheduler().runTaskLater(plugin, () -> {
            for (World w : org.bukkit.Bukkit.getWorlds())
                for (ItemDisplay a : w.getEntitiesByClass(ItemDisplay.class)) if (a.getScoreboardTags().contains(TAG)) a.remove();
        }, 40L);
    }

    private boolean here(Player p) {
        World w = p.getWorld();
        GameMode g = p.getGameMode();
        return (plugin.lobby().isLobby(w) || plugin.casino().isCasino(w)) && (g == GameMode.ADVENTURE || g == GameMode.SURVIVAL)
                && !plugin.busy(p) && p.getVehicle() == null && !p.isSneaking() && !p.isFlying()
                && !plugin.buildMode().isActive(p) && !plugin.mapEdits().isActive(p);
    }

    @EventHandler(priority = EventPriority.LOW)
    public void onClick(PlayerInteractEvent e) {
        if (e.getAction() != Action.RIGHT_CLICK_BLOCK || e.getHand() != EquipmentSlot.HAND || e.getClickedBlock() == null) return;
        Block b = e.getClickedBlock();
        if (!(b.getBlockData() instanceof Stairs st) || st.getHalf() != Bisected.Half.BOTTOM) return;
        Player p = e.getPlayer();
        if (!here(p) || seats.containsValue(b)) return;
        // room for a sitting player above it, and not across the room
        if (!b.getRelative(0, 1, 0).isPassable() || p.getLocation().distanceSquared(b.getLocation().add(.5, .5, .5)) > 9) return;
        e.setCancelled(true);
        e.setUseItemInHand(org.bukkit.event.Event.Result.DENY);
        sit(p, b, st);
    }

    private void sit(Player p, Block b, Stairs st) {
        // the stair's back is its facing side: sit looking the other way
        Vector look = st.getFacing().getOppositeFace().getDirection();
        // as high as the benches on the spawn sit (LobbyDecor): a quarter below the step's top
        Location at = b.getLocation().add(.5, 0.25, .5).setDirection(look);
        at.setPitch(0);
        ItemDisplay seat = b.getWorld().spawn(at, ItemDisplay.class, a -> {
            a.setPersistent(false);
            a.addScoreboardTag(TAG);
        });
        seats.put(seat.getUniqueId(), b);
        Location face = p.getLocation();
        face.setYaw(at.getYaw());
        p.setRotation(at.getYaw(), face.getPitch());
        seat.addPassenger(p);
        p.sendActionBar(Text.mm(Lang.t(p, "seat.up")));
    }

    /** Off the seat: the seat goes, and the player stands on the stair, not inside it. */
    private void stand(Entity seat, Player p) {
        Block b = seats.remove(seat.getUniqueId());
        seat.remove();
        if (b != null && p != null && p.isOnline()) {
            Location up = b.getLocation().add(.5, 1, .5);
            up.setYaw(p.getLocation().getYaw());
            up.setPitch(p.getLocation().getPitch());
            // only if still by the stair (a teleport that took them off the seat wins)
            org.bukkit.Bukkit.getScheduler().runTask(plugin, () -> {
                if (p.isOnline() && p.getVehicle() == null && p.getWorld().equals(up.getWorld()) && p.getLocation().distanceSquared(up) < 4) p.teleport(up);
            });
        }
    }

    @EventHandler
    public void onDismount(org.bukkit.event.entity.EntityDismountEvent e) {
        if (seats.containsKey(e.getDismounted().getUniqueId())) stand(e.getDismounted(), e.getEntity() instanceof Player p ? p : null);
    }

    private void leave(Player p) {
        Entity v = p.getVehicle();
        if (v != null && seats.containsKey(v.getUniqueId())) {
            v.eject();
            seats.remove(v.getUniqueId());
            v.remove();
        }
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onTeleport(PlayerTeleportEvent e) {
        // a teleport of a seated player (a game starting, /spawn) takes them off the seat first
        if (e.getPlayer().getVehicle() != null && seats.containsKey(e.getPlayer().getVehicle().getUniqueId())) leave(e.getPlayer());
    }

    @EventHandler
    public void onWorld(PlayerChangedWorldEvent e) {
        leave(e.getPlayer());
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        leave(e.getPlayer());
    }
}
