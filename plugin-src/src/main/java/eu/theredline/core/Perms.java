package eu.theredline.core;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;

import java.util.Map;
import java.util.UUID;

/**
 * Mirrors our ranks into LuckPerms so other plugins (AuthMe, ViaVersion, spark) see them: every rank
 * is a LuckPerms group with the same weight, and a player's group follows their rank. Our own rank
 * stays the source of truth - change ranks with /rank or the admin panel, not with /lp.
 */
public final class Perms implements Listener {
    /** Bump when the group setup below changes, so it is applied again. */
    private static final int SETUP = 3;
    /** Extra permissions for other plugins, per rank. */
    private static final Map<Rank, String[]> EXTRA = Map.of(
            Rank.FOUNDER, new String[]{"*"},
            Rank.MANAGEMENT, new String[]{"*"},
            Rank.ADMIN, new String[]{"authme.admin.*", "viaversion.*", "viabackwards.*", "spark"},
            Rank.MOD, new String[]{"authme.admin.accounts", "authme.admin.lastlogin", "authme.admin.seeotheraccounts"});

    private final RedlineCore plugin;

    public Perms(RedlineCore plugin) {
        this.plugin = plugin;
    }

    private boolean on() {
        return Bukkit.getPluginManager().isPluginEnabled("LuckPerms");
    }

    private void lp(String cmd) {
        Bukkit.dispatchCommand(Bukkit.getConsoleSender(), "lp " + cmd);
    }

    public void start() {
        if (!on()) return;
        // one tick later, when LuckPerms has finished starting
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (plugin.getConfig().getInt("luckperms.setup", 0) == SETUP) return;
            for (Rank r : Rank.values()) {
                if (r == Rank.DEFAULT) continue;
                String g = group(r);
                lp("creategroup " + g);
                lp("group " + g + " setweight " + r.level);
                for (String perm : EXTRA.getOrDefault(r, new String[0])) lp("group " + g + " permission set " + perm + " true");
            }
            // moderators had this before: no IP addresses below admin
            lp("group " + group(Rank.MOD) + " permission unset authme.admin.getip");
            plugin.getConfig().set("luckperms.setup", SETUP);
            plugin.saveConfig();
            plugin.getLogger().info("LuckPerms groups created for all ranks");
        });
    }

    static String group(Rank r) {
        return r == Rank.DEFAULT ? "default" : r.name().toLowerCase().replace("_plus", "plus");
    }

    /** Puts the player in the LuckPerms group of their rank. */
    public void sync(UUID id, Rank r) {
        if (on()) lp("user " + id + " parent set " + group(r));
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onJoin(PlayerJoinEvent e) {
        Player p = e.getPlayer();
        // only when the LuckPerms group is off, so joining doesn't spam "[LP] LOG > parent set" to staff
        // (the group nodes LuckPerms actually set, not hasPermission - ops would pass every check)
        Rank r = Rank.raw(p); // the saved rank: the group must not drop while they type the password
        java.util.Set<String> groups = new java.util.HashSet<>();
        for (var info : p.getEffectivePermissions())
            if (info.getValue() && info.getPermission().startsWith("group.")) groups.add(info.getPermission().substring(6));
        boolean right = r == Rank.DEFAULT || groups.contains(group(r));
        for (Rank o : Rank.values()) if (o != r && o != Rank.DEFAULT && groups.contains(group(o))) right = false;
        if (!right) sync(p.getUniqueId(), r);
    }
}
