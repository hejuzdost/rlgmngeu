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
 * WorldEdit for builders without the risk of a builder (or a slip of the hand) bringing the server down. Admins and up
 * keep WorldEdit unlimited; everyone below (the Builder rank) gets:
 * <ul>
 *   <li>WorldEdit's own limits (plugins/WorldEdit/config.yml, set here on start if they are looser): at most
 *       {@link #MAX_BLOCKS} changed blocks per command, radius {@link #MAX_RADIUS}, butcher radius
 *       {@link #MAX_BUTCHER} - the permission that skips them (worldedit.limit.unrestricted) is never given;</li>
 *   <li>no commands that can hurt the server or other worlds: regen, deleting chunks, snapshots, fast/perf modes,
 *       the watchdog and timeout switches, scripts, reloads and deleting schematics;</li>
 *   <li>a selection of at most {@link #MAX_SELECTION} blocks for the commands that work on the whole selection
 *       (set, replace, copy, stack, smooth...): copying a huge area eats the memory before any block is changed.</li>
 * </ul>
 */
final class WorldEditGuard implements Listener {
    static final long MAX_SELECTION = 250_000;
    static final int MAX_BLOCKS = 150_000, DEFAULT_BLOCKS = 50_000, MAX_RADIUS = 40, MAX_BUTCHER = 50;

    /** Permissions a builder never gets, even with worldedit.* (more specific nodes win over the wildcard). */
    private static final String[] DENIED = {
            "worldedit.limit.unrestricted", "worldedit.regen", "worldedit.delchunks", "worldedit.snapshots.*",
            "worldedit.snapshots.restore", "worldedit.snapshots.list", "worldedit.fast", "worldedit.perf", "worldedit.reorder",
            "worldedit.watchdog", "worldedit.timeout", "worldedit.scripting.*", "worldedit.scripting.execute",
            "worldedit.reload", "worldedit.report", "worldedit.schematic.delete",};

    /** Never for builders (the permissions above, and this list for anything that slips past them). */
    private static final Set<String> BLOCKED = Set.of("regen", "delchunks", "deletechunks", "snapshot", "snap", "restore", "fast",
            "perf", "reorder", "watchdog", "timeout", "cs", "craftscript", ".s");

    /** The commands that work on everything selected: refused while the selection is too big. */
    private static final Set<String> REGION = Set.of("set", "replace", "re", "rep", "overlay", "center", "middle", "naturalize",
            "walls", "outline", "faces", "smooth", "move", "stack", "deform", "hollow", "forest", "flora", "line", "curve", "copy",
            "cut", "count", "distr", "setbiome", "generate", "gen", "g", "generatebiome", "genbiome", "gb");

    private final RedlineCore plugin;
    private final BuildMode build;

    WorldEditGuard(RedlineCore plugin, BuildMode build) {
        this.plugin = plugin;
        this.build = build;
        // after every plugin is up, so WorldEdit can be told to reload its tightened config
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
        if (REGION.contains(label)) {
            long volume = selection(p);
            if (volume > MAX_SELECTION) {
                e.setCancelled(true);
                Lang.msg(p, "build.we.toobig", Text.fmt(volume), Text.fmt(MAX_SELECTION));
            }
        }
    }

    /** The size of the player's WorldEdit selection in this world (0 when there is none), read through WorldEdit's API. */
    private static long selection(Player p) {
        try {
            Class<?> adapter = Class.forName("com.sk89q.worldedit.bukkit.BukkitAdapter");
            Object actor = adapter.getMethod("adapt", Player.class).invoke(null, p);
            Object world = adapter.getMethod("adapt", org.bukkit.World.class).invoke(null, p.getWorld());
            Class<?> we = Class.forName("com.sk89q.worldedit.WorldEdit");
            Object sessions = we.getMethod("getSessionManager").invoke(we.getMethod("getInstance").invoke(null));
            Object session = Class.forName("com.sk89q.worldedit.session.SessionManager")
                    .getMethod("get", Class.forName("com.sk89q.worldedit.session.SessionOwner")).invoke(sessions, actor);
            Class<?> local = Class.forName("com.sk89q.worldedit.LocalSession");
            Class<?> weWorld = Class.forName("com.sk89q.worldedit.world.World");
            if (!(boolean) local.getMethod("isSelectionDefined", weWorld).invoke(session, world)) return 0;
            Object region = local.getMethod("getSelection", weWorld).invoke(session, world);
            Class<?> regionClass = Class.forName("com.sk89q.worldedit.regions.Region");
            Object v;
            try {
                v = regionClass.getMethod("getVolume").invoke(region);
            } catch (NoSuchMethodException old) {
                v = regionClass.getMethod("getArea").invoke(region);
            }
            return ((Number) v).longValue();
        } catch (Throwable t) {
            // no selection, or a WorldEdit we can't read: WorldEdit's own block limit still holds
            return 0;
        }
    }

    /** Tightens WorldEdit's limits for everyone without worldedit.limit.unrestricted (looser values only, ours stay). */
    private void ensureLimits() {
        File f = new File(plugin.getDataFolder().getParentFile(), "WorldEdit/config.yml");
        if (!f.isFile()) return;
        try {
            YamlConfiguration c = YamlConfiguration.loadConfiguration(f);
            boolean changed = cap(c, "limits.max-blocks-changed.default", DEFAULT_BLOCKS)
                    | cap(c, "limits.max-blocks-changed.maximum", MAX_BLOCKS)
                    | cap(c, "limits.max-radius", MAX_RADIUS)
                    | cap(c, "limits.butcher-radius.default", MAX_BUTCHER)
                    | cap(c, "limits.butcher-radius.maximum", MAX_BUTCHER);
            if (!changed) return;
            c.save(f);
            plugin.getLogger().info("WorldEdit limits for builders set (" + MAX_BLOCKS + " blocks, radius " + MAX_RADIUS + "), reloading WorldEdit");
            if (Bukkit.getPluginManager().isPluginEnabled("WorldEdit")) Bukkit.dispatchCommand(Bukkit.getConsoleSender(), "worldedit reload");
        } catch (Exception ex) {
            plugin.getLogger().warning("Could not set the WorldEdit limits: " + ex);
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

    private static boolean cap(YamlConfiguration c, String path, int max) {
        int v = c.getInt(path, -1);
        if (v >= 0 && v <= max) return false;
        c.set(path, max);
        return true;
    }
}
