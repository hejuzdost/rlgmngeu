package eu.theredline.core;

import org.bukkit.Bukkit;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;
import org.bukkit.permissions.PermissionAttachment;

import java.io.File;
import java.util.Locale;
import java.util.Set;

/**
 * WorldEdit for builders: no block or size limits (the operation limit was taken away on purpose), only the commands
 * that can hurt the server or other worlds are closed to them - regen, deleting chunks, snapshots, fast/perf modes,
 * the watchdog and timeout switches, scripts, reloads and deleting schematics. Admins and up have all of it.
 */
final class WorldEditGuard implements Listener {
    /** The limits this class once wrote into WorldEdit's config: put back to "no limit" where they still stand. */
    private static final int OLD_BLOCKS = 150_000, OLD_DEFAULT_BLOCKS = 50_000, OLD_RADIUS = 40, OLD_BUTCHER = 50;

    /** Permissions a builder never gets, even with worldedit.* (more specific nodes win over the wildcard). */
    private static final String[] DENIED = {
            "worldedit.regen", "worldedit.delchunks", "worldedit.snapshots.*",
            "worldedit.snapshots.restore", "worldedit.snapshots.list", "worldedit.fast", "worldedit.perf", "worldedit.reorder",
            "worldedit.watchdog", "worldedit.timeout", "worldedit.scripting.*", "worldedit.scripting.execute",
            "worldedit.reload", "worldedit.report", "worldedit.schematic.delete",};

    /** Never for builders (the permissions above, and this list for anything that slips past them). */
    private static final Set<String> BLOCKED = Set.of("regen", "delchunks", "deletechunks", "snapshot", "snap", "restore", "fast",
            "perf", "reorder", "watchdog", "timeout", "cs", "craftscript", ".s");

    private final RedlineCore plugin;
    private final BuildMode build;

    WorldEditGuard(RedlineCore plugin, BuildMode build) {
        this.plugin = plugin;
        this.build = build;
        // after every plugin is up, so WorldEdit can be told to reload its config
        Bukkit.getScheduler().runTask(plugin, () -> {
            ensureLimits();
            ensureAxiom();
        });
    }

    static boolean unrestricted(Player p) {
        return Rank.level(p) >= Rank.ADMINISTRATOR;
    }

    /** The WorldEdit permissions of build mode: all of it for admins, all but the dangerous parts for builders. */
    static void permissions(Player p, PermissionAttachment a) {
        a.setPermission("worldedit.*", true);
        // Axiom (the builders' client mod with its AxiomPaper plugin): the features meant for public servers; admins also entities and blueprints
        a.setPermission("axiom.default", true);
        if (unrestricted(p)) {
            a.setPermission("axiom.entity.*", true);
            a.setPermission("axiom.blueprint.*", true);
            return;
        }
        // no WorldEdit limits for builders either (block count, radius)
        a.setPermission("worldedit.limit.unrestricted", true);
        for (String node : DENIED) a.setPermission(node, false);
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onCommand(PlayerCommandPreprocessEvent e) {
        Player p = e.getPlayer();
        if (unrestricted(p) || !build.hasWorldEdit(p)) return;
        String[] parts = e.getMessage().trim().split("\\s+");
        String label = parts[0].toLowerCase(Locale.ROOT);
        while (label.startsWith("/")) label = label.substring(1);
        int colon = label.indexOf(':');
        if (colon >= 0) label = label.substring(colon + 1);
        while (label.startsWith("/")) label = label.substring(1);
        String sub = parts.length > 1 ? parts[1].toLowerCase(Locale.ROOT) : "";

        boolean blocked = BLOCKED.contains(label)
                || (label.equals("worldedit") || label.equals("we")) && !(sub.isEmpty() || sub.equals("help") || sub.equals("version") || sub.equals("ver") || sub.equals("cui") || sub.equals("tz"))
                || (label.equals("schematic") || label.equals("schem")) && (sub.equals("delete") || sub.equals("d"));
        if (blocked) {
            e.setCancelled(true);
            Lang.msg(p, "build.we.blocked", parts[0]);
            return;
        }
    }

    /** Takes back the WorldEdit limits written here before (only values that are still ours; anything set by hand stays). */
    private void ensureLimits() {
        File f = new File(plugin.getDataFolder().getParentFile(), "WorldEdit/config.yml");
        if (!f.isFile()) return;
        try {
            YamlConfiguration c = YamlConfiguration.loadConfiguration(f);
            boolean changed = unset(c, "limits.max-blocks-changed.default", OLD_DEFAULT_BLOCKS)
                    | unset(c, "limits.max-blocks-changed.maximum", OLD_BLOCKS)
                    | unset(c, "limits.max-radius", OLD_RADIUS)
                    | unset(c, "limits.butcher-radius.default", OLD_BUTCHER)
                    | unset(c, "limits.butcher-radius.maximum", OLD_BUTCHER);
            if (!changed) return;
            c.save(f);
            plugin.getLogger().info("WorldEdit limits removed again, reloading WorldEdit");
            if (Bukkit.getPluginManager().isPluginEnabled("WorldEdit")) Bukkit.dispatchCommand(Bukkit.getConsoleSender(), "worldedit reload");
        } catch (Exception ex) {
            plugin.getLogger().warning("Could not reset the WorldEdit limits: " + ex);
        }
    }

    /**
     * AxiomPaper: only the build and map-edit worlds can be changed with it, no jumping between worlds through its
     * views, and a cap on the chunks it loads, sends and relights. Read by AxiomPaper when it starts (the next restart).
     */
    private void ensureAxiom() {
        org.bukkit.plugin.Plugin axiom = Bukkit.getPluginManager().getPlugin("AxiomPaper");
        if (axiom == null) return;
        File f = new File(axiom.getDataFolder(), "config.yml");
        if (!f.isFile()) return;
        try {
            YamlConfiguration c = YamlConfiguration.loadConfiguration(f);
            boolean changed = set(c, "whitelist-world-regex", "^(build_|edit_).*")
                    | set(c, "allow-teleport-between-worlds", false)
                    | set(c, "allow-large-chunk-data-request", false)
                    | set(c, "allow-large-payload-for-all-packets", false)
                    | set(c, "log-large-block-buffer-changes", true)
                    | capPositive(c, "max-chunk-load-distance", 32)
                    | capPositive(c, "max-chunk-sends-per-tick", 8)
                    | capPositive(c, "max-chunk-relights-per-tick", 8);
            if (!changed) return;
            c.save(f);
            plugin.getLogger().info("AxiomPaper limited to the build worlds (applies when AxiomPaper starts next time)");
        } catch (Exception ex) {
            plugin.getLogger().warning("Could not set the AxiomPaper limits: " + ex);
        }
    }

    private static boolean set(YamlConfiguration c, String path, Object v) {
        if (v.equals(c.get(path))) return false;
        c.set(path, v);
        return true;
    }

    /** 0 means no limit there, so 0 counts as too much too. */
    private static boolean capPositive(YamlConfiguration c, String path, int max) {
        int v = c.getInt(path, 0);
        if (v > 0 && v <= max) return false;
        c.set(path, max);
        return true;
    }

    private static boolean unset(YamlConfiguration c, String path, int ours) {
        if (c.getInt(path, -1) != ours) return false;
        c.set(path, -1);
        return true;
    }
}
