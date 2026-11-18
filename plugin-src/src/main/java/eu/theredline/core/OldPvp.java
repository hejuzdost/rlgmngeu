package eu.theredline.core;

import org.bukkit.Bukkit;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;

/**
 * 1.7-style combat in the minigames (BedWars, Murder Mystery, Build Battle and
 * the PvP duels): no attack cooldown, so every click hits at full strength, and no sword sweep.
 * Survival, Skyblock and everything else keep the modern combat.
 */
public final class OldPvp implements Listener {
    /** Attack speed high enough that the cooldown is always full; 4.0 is the vanilla value. */
    private static final double FAST = 1024, VANILLA = 4.0;
    private final RedlineCore plugin;

    public OldPvp(RedlineCore plugin) {
        this.plugin = plugin;
    }

    public void start() {
        // duels happen in the lobby world, so the check also runs while nobody changes worlds
        Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            for (Player p : Bukkit.getOnlinePlayers()) apply(p);
        }, 20L, 20L);
    }

    /** True where the old combat is used. */
    public boolean oldCombat(Player p) {
        if (!plugin.getConfig().getBoolean("pvp.old-combat", true)) return false;
        String w = p.getWorld().getName();
        return eu.theredline.core.bw.BwMap.isWorld(w)
                || w.startsWith("ttt_") || w.startsWith("bb_") || eu.theredline.core.pl.Pillars.isWorld(w) || plugin.duels().oldCombat(p)
                || plugin.tower() != null && plugin.tower().isTower(p.getWorld());
    }

    private void apply(Player p) {
        AttributeInstance a = p.getAttribute(Attribute.ATTACK_SPEED);
        if (a == null) return;
        double want = oldCombat(p) ? FAST : VANILLA;
        if (a.getBaseValue() != want) a.setBaseValue(want);
    }

    @EventHandler
    public void onWorld(PlayerChangedWorldEvent e) {
        apply(e.getPlayer());
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent e) {
        apply(e.getPlayer());
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        AttributeInstance a = e.getPlayer().getAttribute(Attribute.ATTACK_SPEED);
        if (a != null) a.setBaseValue(VANILLA);
    }

    /** No sweeping edge hits around the target, as before 1.9. */
    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onSweep(EntityDamageByEntityEvent e) {
        if (e.getCause() == EntityDamageEvent.DamageCause.ENTITY_SWEEP_ATTACK && e.getDamager() instanceof Player p && oldCombat(p)) e.setCancelled(true);
    }
}
