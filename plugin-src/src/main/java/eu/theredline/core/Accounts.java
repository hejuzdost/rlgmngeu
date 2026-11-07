package eu.theredline.core;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.plugin.Plugin;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.UUID;

/**
 * Accounts on an offline-mode (warez) server with AuthMe.
 * Switching modes changes player UUIDs, so a player's data (coins, rank, cosmetics, survival
 * inventory, claims, punishments) follows their name to the new UUID when they join.
 * Staff ranks only move automatically for premium-verified players (Mojang UUID); anything
 * else needs /redline migrate from the console, so nobody can grab a staff rank by
 * registering a staff member's name first.
 */
public final class Accounts implements Listener {
    private final RedlineCore plugin;

    public Accounts(RedlineCore plugin) {
        this.plugin = plugin;
    }

    /** UUID an offline-mode server gives this name. */
    public static UUID offlineUuid(String name) {
        return UUID.nameUUIDFromBytes(("OfflinePlayer:" + name).getBytes(StandardCharsets.UTF_8));
    }

    private static boolean blank(PlayerData d) {
        return d == null || (!d.welcomed && d.coins == 0 && d.rank == null && d.owned.isEmpty());
    }

    /** True when AuthMe is not installed or the player has logged in (or was let in as premium). */
    public boolean authenticated(Player p) {
        Plugin authme = Bukkit.getPluginManager().getPlugin("AuthMe");
        if (authme == null || !authme.isEnabled()) return true;
        try {
            java.lang.reflect.Method m = isAuth;
            Object api = authApi;
            if (m == null || api == null) {
                Class<?> c = Class.forName("fr.xephi.authme.api.v3.AuthMeApi", true, authme.getClass().getClassLoader());
                api = c.getMethod("getInstance").invoke(null);
                m = c.getMethod("isAuthenticated", Player.class);
                authApi = api;
                isAuth = m;
            }
            return (boolean) m.invoke(api, p);
        } catch (ReflectiveOperationException | RuntimeException e) {
            if (!warned) {
                warned = true;
                plugin.getLogger().severe("Could not ask AuthMe whether players are logged in (" + e + "): ranks count as normal until it works again");
            }
            // fail closed: nobody gets staff rights without a confirmed login
            return false;
        }
    }

    private volatile java.lang.reflect.Method isAuth;
    private volatile Object authApi;
    private volatile boolean warned;

    /**
     * After /login (or the premium auto-login) the player's real rank applies: their name colour, the sidebar and
     * the staff tools are refreshed. AuthMe's LoginEvent is found by name, so the plugin builds without AuthMe.
     */
    @SuppressWarnings("unchecked")
    public void hookLogin() {
        Plugin authme = Bukkit.getPluginManager().getPlugin("AuthMe");
        if (authme == null) return;
        try {
            Class<? extends org.bukkit.event.Event> c = (Class<? extends org.bukkit.event.Event>)
                    Class.forName("fr.xephi.authme.events.LoginEvent", true, authme.getClass().getClassLoader());
            java.lang.reflect.Method getPlayer = c.getMethod("getPlayer");
            Bukkit.getPluginManager().registerEvent(c, this, EventPriority.MONITOR, (l, ev) -> {
                if (!c.isInstance(ev)) return;
                try {
                    Player p = (Player) getPlayer.invoke(ev);
                    Bukkit.getScheduler().runTask(plugin, () -> {
                        if (!p.isOnline()) return;
                        plugin.names().refreshTarget(p);
                        plugin.lobby().refreshSidebar(p);
                        // what was put on before the login (as a player without a rank) goes on again properly
                        if (plugin.lobby().isLobby(p.getWorld()) && !plugin.busy(p)) plugin.cosmetics().applyAll(p);
                        p.updateCommands();
                    });
                } catch (ReflectiveOperationException ignored) {
                }
            }, plugin);
        } catch (ReflectiveOperationException e) {
            plugin.getLogger().warning("AuthMe LoginEvent not found: names refresh on the next join only (" + e + ")");
        }
    }

    // ---------------------------------------------------------------- migration

    /** Runs before anything else touches the joining player's data. */
    @EventHandler(priority = EventPriority.LOWEST)
    public void onJoin(PlayerJoinEvent e) {
        Player p = e.getPlayer();
        UUID to = p.getUniqueId();
        DataStore ds = plugin.dataStore();
        if (!blank(ds.peek(to))) return;
        UUID from = null;
        for (Map.Entry<UUID, PlayerData> en : ds.all().entrySet()) {
            if (!en.getKey().equals(to) && en.getValue().name.equalsIgnoreCase(p.getName()) && !blank(en.getValue())) {
                from = en.getKey();
                break;
            }
        }
        if (from == null) return;
        // all old accounts come from the premium-only era: only a premium-verified player (Mojang UUID)
        // gets them automatically, otherwise anyone could register someone's name on a warez client first
        if (to.version() != 4) {
            plugin.getLogger().warning(p.getName() + " owns a staff account under " + from
                    + " but is not premium-verified; run '/redline migrate " + p.getName() + "' in the console if this is really them.");
            Bukkit.getScheduler().runTaskLater(plugin, () -> Lang.msg(p, "account.staffmigrate"), 60L);
            return;
        }
        move(from, to, p.getName());
    }

    /** Moves everything stored under {@code from} to {@code to}. */
    public boolean move(UUID from, UUID to, String name) {
        if (from.equals(to) || !plugin.dataStore().move(from, to)) return false;
        File dir = new File(plugin.getDataFolder(), "survival");
        File oldInv = new File(dir, from + ".yml"), newInv = new File(dir, to + ".yml");
        if (oldInv.exists()) {
            if (newInv.exists()) newInv.renameTo(new File(dir, to + ".replaced-" + System.currentTimeMillis() + ".yml"));
            oldInv.renameTo(newInv);
        }
        File bubbleDir = new File(dir, "bublina");
        File oldBub = new File(bubbleDir, from + ".yml"), newBub = new File(bubbleDir, to + ".yml");
        if (oldBub.exists()) {
            if (newBub.exists()) newBub.renameTo(new File(bubbleDir, to + ".replaced-" + System.currentTimeMillis() + ".yml"));
            oldBub.renameTo(newBub);
        }
        plugin.claims().migrate(from, to);
        plugin.punishments().migrate(from, to);
        plugin.extras().migrate(from, to);
        plugin.market().migrate(from, to);
        plugin.tycoon().migrate(from, to);
        plugin.dataStore().save();
        plugin.getLogger().info("Moved the account of " + name + " from " + from + " to " + to);
        return true;
    }

    /** /redline migrate <name>: console fix for staff accounts (or anything automatic missed). */
    public void migrateCommand(org.bukkit.command.CommandSender s, String name) {
        Player online = Bukkit.getPlayerExact(name);
        UUID to = online != null ? online.getUniqueId() : offlineUuid(name);
        UUID from = null;
        for (Map.Entry<UUID, PlayerData> en : plugin.dataStore().all().entrySet())
            if (!en.getKey().equals(to) && en.getValue().name.equalsIgnoreCase(name) && !blank(en.getValue())) from = en.getKey();
        if (from == null) {
            Lang.msg(s, "acc.none", name);
            return;
        }
        if (!blank(plugin.dataStore().peek(to)) && !plugin.dataStore().peek(to).equals(plugin.dataStore().peek(from))) {
            // the new account already played a bit: keep the old (real) data
            plugin.dataStore().remove(to);
        }
        if (move(from, to, name)) {
            Lang.msg(s, "acc.moved", name, from, to);
            if (online != null) online.kick(Text.mm(Text.BRAND + "\n\n<green>Account restored - please rejoin. / Účet obnoven - připoj se znovu."));
        }
    }
}
