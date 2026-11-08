package eu.theredline.core;

import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryOpenEvent;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * The game's own ender chest everywhere outside survival and skyblock. The player's real ender chest belongs to
 * survival: in BedWars (or a placed ender chest in Pillars) it used to carry items into the next game and mix them
 * with the survival one. Here each player gets an empty one for as long as they stay in that world.
 */
public final class GameEnderChests implements Listener {
    private final RedlineCore plugin;
    private final Map<UUID, Inventory> chests = new HashMap<>();
    private final Map<UUID, UUID> chestWorld = new HashMap<>();

    public GameEnderChests(RedlineCore plugin) {
        this.plugin = plugin;
    }

    private static final class Holder implements InventoryHolder {
        Inventory inv;

        @Override
        public Inventory getInventory() {
            return inv;
        }
    }

    private boolean ownChest(World w) {
        return plugin.survival().isSurvival(w) || plugin.skyblock().isSkyblock(w);
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onOpen(InventoryOpenEvent e) {
        if (!(e.getPlayer() instanceof Player p) || e.getInventory().getType() != InventoryType.ENDER_CHEST) return;
        if (e.getInventory().getHolder() instanceof Holder || ownChest(p.getWorld())) return;
        e.setCancelled(true);
        UUID w = p.getWorld().getUID();
        Inventory inv = chests.get(p.getUniqueId());
        if (inv == null || !w.equals(chestWorld.get(p.getUniqueId()))) {
            Holder h = new Holder();
            inv = Bukkit.createInventory(h, InventoryType.ENDER_CHEST);
            h.inv = inv;
            chests.put(p.getUniqueId(), inv);
            chestWorld.put(p.getUniqueId(), w);
        }
        Inventory open = inv;
        Bukkit.getScheduler().runTask(plugin, () -> { if (p.isOnline()) p.openInventory(open); });
    }

    /** Leaving the world (the game ends, back to the lobby) empties it. */
    @EventHandler
    public void onWorld(PlayerChangedWorldEvent e) {
        forget(e.getPlayer());
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        forget(e.getPlayer());
    }

    private void forget(Player p) {
        Inventory inv = chests.remove(p.getUniqueId());
        chestWorld.remove(p.getUniqueId());
        if (inv != null) {
            for (var v : new java.util.ArrayList<>(inv.getViewers())) v.closeInventory();
            inv.clear();
        }
    }
}
