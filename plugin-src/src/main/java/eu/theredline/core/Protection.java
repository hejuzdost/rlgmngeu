package eu.theredline.core;

import org.bukkit.GameMode;
import org.bukkit.GameRules;
import org.bukkit.World;
import org.bukkit.entity.Entity;
import org.bukkit.entity.FallingBlock;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockBurnEvent;
import org.bukkit.event.block.BlockExplodeEvent;
import org.bukkit.event.block.BlockIgniteEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.block.LeavesDecayEvent;
import org.bukkit.event.entity.EntityChangeBlockEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.hanging.HangingBreakByEntityEvent;
import org.bukkit.event.hanging.HangingBreakEvent;
import org.bukkit.event.player.PlayerArmorStandManipulateEvent;
import org.bukkit.event.player.PlayerBucketEmptyEvent;
import org.bukkit.event.player.PlayerBucketFillEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;

/**
 * Nothing in the lobby or a Find the Spy town can be broken, placed, burned or blown up.
 * Players in creative mode (admins building) are the only exception.
 */
public final class Protection implements Listener {
    private final RedlineCore plugin;

    public Protection(RedlineCore plugin) {
        this.plugin = plugin;
    }

    public void start() {
        plugin.lobby().world().setGameRule(GameRules.PROJECTILES_CAN_BREAK_BLOCKS, false);
        plugin.lobby().world().setGameRule(GameRules.MOB_GRIEFING, false);
        // nothing grows, melts or weathers there: the lobby stays as it was drawn
        plugin.lobby().world().setGameRule(GameRules.RANDOM_TICK_SPEED, 0);
        // PvP is on for the duel arena; everywhere else in the lobby damage is cancelled by the lobby code
        plugin.lobby().world().setGameRule(GameRules.PVP, true);
    }

    private boolean protectedWorld(World w) {
        return plugin.lobby().isLobby(w) || eu.theredline.core.spy.SpyGame.isWorld(w.getName());
    }

    private static boolean builder(Entity e) {
        return e instanceof Player p && p.getGameMode() == GameMode.CREATIVE;
    }

    /** The player behind an action, also when they used a projectile. */
    private static Entity source(Entity e) {
        if (e instanceof Projectile pr && pr.getShooter() instanceof Entity shooter) return shooter;
        return e;
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onBreak(BlockBreakEvent e) {
        if (protectedWorld(e.getBlock().getWorld()) && !builder(e.getPlayer())) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onPlace(BlockPlaceEvent e) {
        if (protectedWorld(e.getBlock().getWorld()) && !builder(e.getPlayer())) e.setCancelled(true);
    }

    @EventHandler
    public void onBucketEmpty(PlayerBucketEmptyEvent e) {
        if (protectedWorld(e.getBlock().getWorld()) && !builder(e.getPlayer())) e.setCancelled(true);
    }

    @EventHandler
    public void onBucketFill(PlayerBucketFillEvent e) {
        if (protectedWorld(e.getBlock().getWorld()) && !builder(e.getPlayer())) e.setCancelled(true);
    }

    @EventHandler
    public void onHangingBreak(HangingBreakEvent e) {
        if (!protectedWorld(e.getEntity().getWorld())) return;
        if (e instanceof HangingBreakByEntityEvent be && be.getRemover() != null && builder(source(be.getRemover()))) return;
        e.setCancelled(true);
    }

    @EventHandler
    public void onArmorStand(PlayerArmorStandManipulateEvent e) {
        if (protectedWorld(e.getPlayer().getWorld()) && !builder(e.getPlayer())) e.setCancelled(true);
    }

    @EventHandler
    public void onEntityInteract(PlayerInteractEntityEvent e) {
        if (protectedWorld(e.getPlayer().getWorld()) && !builder(e.getPlayer()) && !(e.getRightClicked() instanceof Player)) e.setCancelled(true);
    }

    /** Item frames, armor stands, paintings, animals... players are handled by the lobby and the games. */
    @EventHandler
    public void onEntityDamage(EntityDamageEvent e) {
        if (e.getEntity() instanceof Player || !protectedWorld(e.getEntity().getWorld())) return;
        if (e instanceof EntityDamageByEntityEvent be && builder(source(be.getDamager()))) return;
        e.setCancelled(true);
    }

    @EventHandler
    public void onIgnite(BlockIgniteEvent e) {
        if (protectedWorld(e.getBlock().getWorld()) && !builder(e.getPlayer())) e.setCancelled(true);
    }

    @EventHandler
    public void onBurn(BlockBurnEvent e) {
        if (protectedWorld(e.getBlock().getWorld())) e.setCancelled(true);
    }

    @EventHandler
    public void onEntityExplode(EntityExplodeEvent e) {
        if (protectedWorld(e.getEntity().getWorld())) e.blockList().clear();
    }

    @EventHandler
    public void onBlockExplode(BlockExplodeEvent e) {
        if (protectedWorld(e.getBlock().getWorld())) e.blockList().clear();
    }

    @EventHandler
    public void onEntityChangeBlock(EntityChangeBlockEvent e) {
        if (protectedWorld(e.getBlock().getWorld()) && !(e.getEntity() instanceof FallingBlock) && !builder(e.getEntity())) e.setCancelled(true);
    }

    @EventHandler
    public void onLeavesDecay(LeavesDecayEvent e) {
        if (protectedWorld(e.getBlock().getWorld())) e.setCancelled(true);
    }
}
