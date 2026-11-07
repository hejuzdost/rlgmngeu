package eu.theredline.core;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockState;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockBurnEvent;
import org.bukkit.event.block.BlockExplodeEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryOpenEvent;
import org.bukkit.event.player.PlayerBucketEmptyEvent;
import org.bukkit.event.player.PlayerBucketFillEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;

import java.io.File;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentLinkedQueue;

/**
 * Who placed or broke what (and who took what out of chests) in survival and skyblock, kept in
 * {@code blocklog.db} (SQLite). Staff look things up with {@code /bl} and roll griefs back.
 * Writes are queued and flushed in the background every few seconds.
 */
public final class BlockLog implements Listener {
    /** What happened. */
    enum Act { BREAK, PLACE, EXPLODE, BURN, BUCKET, TAKE, PUT }

    private record Entry(long time, String world, int x, int y, int z, String uuid, String name, Act act, String before, String after) {}

    private final RedlineCore plugin;
    private final File file;
    private Connection db;
    private final ConcurrentLinkedQueue<Entry> pending = new ConcurrentLinkedQueue<>();
    private final Set<UUID> inspecting = new HashSet<>();
    /** Container contents when a player opened it (to log what changed on close). */
    private final Map<UUID, Map<Material, Integer>> opened = new HashMap<>();
    private final Map<UUID, Location> openedAt = new HashMap<>();

    public BlockLog(RedlineCore plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "blocklog.db");
    }

    public void start() {
        try {
            Class.forName("org.sqlite.JDBC");
            db = DriverManager.getConnection("jdbc:sqlite:" + file.getAbsolutePath());
            try (Statement s = db.createStatement()) {
                s.execute("PRAGMA journal_mode=WAL");
                s.execute("CREATE TABLE IF NOT EXISTS log (id INTEGER PRIMARY KEY AUTOINCREMENT, time INTEGER, world TEXT, x INTEGER, y INTEGER, z INTEGER,"
                        + " uuid TEXT, name TEXT, act INTEGER, before TEXT, after TEXT, rolled INTEGER DEFAULT 0)");
                s.execute("CREATE INDEX IF NOT EXISTS log_pos ON log (world, x, z, y)");
                s.execute("CREATE INDEX IF NOT EXISTS log_player ON log (uuid, time)");
                s.execute("CREATE INDEX IF NOT EXISTS log_time ON log (time)");
            }
            plugin.getLogger().info("Block log ready (" + file.getName() + ")");
        } catch (Exception ex) {
            plugin.getLogger().warning("Block log disabled: " + ex);
            db = null;
            return;
        }
        Bukkit.getScheduler().runTaskTimerAsynchronously(plugin, this::flush, 100L, 100L);
        // keep 60 days
        Bukkit.getScheduler().runTaskTimerAsynchronously(plugin, () -> exec("DELETE FROM log WHERE time < " + (System.currentTimeMillis() - 60L * 86_400_000L)), 20L * 60, 20L * 3600 * 6);
    }

    public void stop() {
        flush();
        try {
            if (db != null) db.close();
        } catch (SQLException ignored) {
        }
    }

    private boolean logged(World w) {
        return db != null && (plugin.survival().isSurvival(w) || plugin.skyblock().isSkyblock(w));
    }

    private void add(Block b, Player p, String name, Act act, String before, String after) {
        pending.add(new Entry(System.currentTimeMillis(), b.getWorld().getName(), b.getX(), b.getY(), b.getZ(),
                p == null ? "" : p.getUniqueId().toString(), p == null ? name : plugin.disguise().realName(p), act, before, after));
    }

    private synchronized void flush() {
        if (db == null || pending.isEmpty()) return;
        try (PreparedStatement ps = db.prepareStatement("INSERT INTO log (time, world, x, y, z, uuid, name, act, before, after) VALUES (?,?,?,?,?,?,?,?,?,?)")) {
            db.setAutoCommit(false);
            Entry e;
            while ((e = pending.poll()) != null) {
                ps.setLong(1, e.time());
                ps.setString(2, e.world());
                ps.setInt(3, e.x());
                ps.setInt(4, e.y());
                ps.setInt(5, e.z());
                ps.setString(6, e.uuid());
                ps.setString(7, e.name());
                ps.setInt(8, e.act().ordinal());
                ps.setString(9, e.before());
                ps.setString(10, e.after());
                ps.addBatch();
            }
            ps.executeBatch();
            db.commit();
            db.setAutoCommit(true);
        } catch (SQLException ex) {
            plugin.getLogger().warning("Block log write failed: " + ex.getMessage());
        }
    }

    private synchronized void exec(String sql) {
        if (db == null) return;
        try (Statement s = db.createStatement()) {
            s.execute(sql);
        } catch (SQLException ex) {
            plugin.getLogger().warning("Block log: " + ex.getMessage());
        }
    }

    // ---------------------------------------------------------------- recording

    /** And the ones she conjures. */
    public void bubblePlaced(Block b, Player p) {
        if (logged(b.getWorld())) add(b, p, null, Act.PLACE, "minecraft:air", b.getBlockData().getAsString());
    }

    /** Blocks Bublina breaks for a player go in the log under that player. */
    public void bubbleBroke(Block b, Player p) {
        if (logged(b.getWorld())) add(b, p, null, Act.BREAK, b.getBlockData().getAsString(), "minecraft:air");
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBreak(BlockBreakEvent e) {
        if (!logged(e.getBlock().getWorld())) return;
        add(e.getBlock(), e.getPlayer(), null, Act.BREAK, e.getBlock().getBlockData().getAsString(), "minecraft:air");
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent e) {
        if (!logged(e.getBlock().getWorld())) return;
        add(e.getBlock(), e.getPlayer(), null, Act.PLACE, e.getBlockReplacedState().getBlockData().getAsString(), e.getBlock().getBlockData().getAsString());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onExplode(EntityExplodeEvent e) {
        if (!logged(e.getLocation().getWorld())) return;
        String by = "#" + e.getEntityType().name().toLowerCase();
        if (e.getEntity() instanceof org.bukkit.entity.TNTPrimed t && t.getSource() instanceof Player p) by = "#tnt:" + plugin.disguise().realName(p);
        for (Block b : e.blockList()) add(b, null, by, Act.EXPLODE, b.getBlockData().getAsString(), "minecraft:air");
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBlockExplode(BlockExplodeEvent e) {
        if (!logged(e.getBlock().getWorld())) return;
        for (Block b : e.blockList()) add(b, null, "#explosion", Act.EXPLODE, b.getBlockData().getAsString(), "minecraft:air");
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBurn(BlockBurnEvent e) {
        if (!logged(e.getBlock().getWorld())) return;
        add(e.getBlock(), null, "#fire", Act.BURN, e.getBlock().getBlockData().getAsString(), "minecraft:air");
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBucket(PlayerBucketEmptyEvent e) {
        if (!logged(e.getBlock().getWorld())) return;
        String liquid = e.getBucket() == Material.LAVA_BUCKET ? "minecraft:lava" : e.getBucket() == Material.WATER_BUCKET ? "minecraft:water" : e.getBucket().name().toLowerCase();
        add(e.getBlock(), e.getPlayer(), null, Act.BUCKET, e.getBlock().getBlockData().getAsString(), liquid);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBucketFill(PlayerBucketFillEvent e) {
        if (!logged(e.getBlock().getWorld())) return;
        add(e.getBlock(), e.getPlayer(), null, Act.BUCKET, e.getBlock().getBlockData().getAsString(), "minecraft:air");
    }

    private static Map<Material, Integer> count(Inventory inv) {
        Map<Material, Integer> m = new HashMap<>();
        for (ItemStack it : inv.getContents()) if (it != null && !it.getType().isAir()) m.merge(it.getType(), it.getAmount(), Integer::sum);
        return m;
    }

    private static Location where(Inventory inv) {
        InventoryHolder h = inv.getHolder(false);
        if (h instanceof BlockState s) return s.getLocation();
        if (h instanceof org.bukkit.block.DoubleChest d) return d.getLocation();
        return null;
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onOpen(InventoryOpenEvent e) {
        if (!(e.getPlayer() instanceof Player p) || !logged(p.getWorld())) return;
        Location at = where(e.getInventory());
        if (at == null) return;
        opened.put(p.getUniqueId(), count(e.getInventory()));
        openedAt.put(p.getUniqueId(), at);
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onClose(InventoryCloseEvent e) {
        if (!(e.getPlayer() instanceof Player p)) return;
        Map<Material, Integer> before = opened.remove(p.getUniqueId());
        Location at = openedAt.remove(p.getUniqueId());
        if (before == null || at == null) return;
        Map<Material, Integer> after = count(e.getInventory());
        Set<Material> all = new HashSet<>(before.keySet());
        all.addAll(after.keySet());
        for (Material m : all) {
            int d = after.getOrDefault(m, 0) - before.getOrDefault(m, 0);
            if (d != 0) add(at.getBlock(), p, null, d > 0 ? Act.PUT : Act.TAKE, m.name().toLowerCase(), String.valueOf(Math.abs(d)));
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        inspecting.remove(e.getPlayer().getUniqueId());
        opened.remove(e.getPlayer().getUniqueId());
        openedAt.remove(e.getPlayer().getUniqueId());
    }

    // ---------------------------------------------------------------- looking things up

    private static final SimpleDateFormat FMT = new SimpleDateFormat("dd.MM. HH:mm");

    private static String ago(long time) {
        long s = (System.currentTimeMillis() - time) / 1000;
        if (s < 60) return s + "s";
        if (s < 3600) return s / 60 + "m";
        if (s < 86400) return s / 3600 + "h";
        return s / 86400 + "d";
    }

    private static String pretty(String data) {
        String s = data.startsWith("minecraft:") ? data.substring(10) : data;
        int b = s.indexOf('[');
        return (b > 0 ? s.substring(0, b) : s).replace('_', ' ');
    }

    private String line(org.bukkit.command.CommandSender to, ResultSet r) throws SQLException {
        Act act = Act.values()[r.getInt("act")];
        String who = r.getString("name");
        String what = switch (act) {
            case BREAK -> Lang.t(to, "bl.act.break", pretty(r.getString("before")));
            case PLACE -> Lang.t(to, "bl.act.place", pretty(r.getString("after")));
            case EXPLODE -> Lang.t(to, "bl.act.explode", pretty(r.getString("before")));
            case BURN -> Lang.t(to, "bl.act.burn", pretty(r.getString("before")));
            case BUCKET -> Lang.t(to, "bl.act.bucket", pretty(r.getString("before")), pretty(r.getString("after")));
            case TAKE -> Lang.t(to, "bl.act.take", r.getString("after"), pretty(r.getString("before")));
            case PUT -> Lang.t(to, "bl.act.put", r.getString("after"), pretty(r.getString("before")));
        };
        String rolled = r.getInt("rolled") == 1 ? " " + Lang.t(to, "bl.rolled.tag") : "";
        return "<gray>" + Lang.t(to, "bl.ago", ago(r.getLong("time"))) + " <dark_gray>" + FMT.format(new Date(r.getLong("time"))) + " <yellow>" + who + " " + what + rolled;
    }

    private void query(Player to, String title, String sql, Object... args) {
        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
            flush();
            List<String> out = new ArrayList<>();
            synchronized (this) {
                try (PreparedStatement ps = db.prepareStatement(sql)) {
                    for (int i = 0; i < args.length; i++) ps.setObject(i + 1, args[i]);
                    try (ResultSet r = ps.executeQuery()) {
                        while (r.next()) out.add(line(to, r));
                    }
                } catch (SQLException ex) {
                    out.add("<red>" + ex.getMessage());
                }
            }
            Bukkit.getScheduler().runTask(plugin, () -> {
                Text.msg(to, "<dark_gray>----- <gold>" + title + " <dark_gray>-----");
                if (out.isEmpty()) Text.msg(to, "<gray>" + Lang.t(to, "bl.nothing"));
                for (int i = out.size() - 1; i >= 0; i--) Text.msg(to, out.get(i));
            });
        });
    }

    /** Inspector: left-click a block for its history, right-click for the spot next to it (or a chest's log). */
    @EventHandler(priority = EventPriority.LOWEST)
    public void onInspect(PlayerInteractEvent e) {
        Player p = e.getPlayer();
        if (!inspecting.contains(p.getUniqueId()) || e.getClickedBlock() == null || e.getHand() != org.bukkit.inventory.EquipmentSlot.HAND) return;
        e.setCancelled(true);
        Block b = e.getClickedBlock();
        if (e.getAction() == Action.RIGHT_CLICK_BLOCK && !(b.getState() instanceof InventoryHolder)) b = b.getRelative(e.getBlockFace());
        query(p, b.getX() + " " + b.getY() + " " + b.getZ(),
                "SELECT * FROM log WHERE world=? AND x=? AND z=? AND y=? ORDER BY time DESC LIMIT 10", b.getWorld().getName(), b.getX(), b.getZ(), b.getY());
    }

    /** "30m", "2h", "3d" -> milliseconds (0 if it can't be read). */
    static long duration(String s) {
        try {
            long n = Long.parseLong(s.substring(0, s.length() - 1));
            return switch (Character.toLowerCase(s.charAt(s.length() - 1))) {
                case 's' -> n * 1000;
                case 'm' -> n * 60_000;
                case 'h' -> n * 3_600_000;
                case 'd' -> n * 86_400_000;
                default -> 0;
            };
        } catch (Exception ex) {
            return 0;
        }
    }

    public void command(Player p, String[] a) {
        if (Rank.level(p) < Rank.STAFF) {
            Lang.msg(p, "cmd.noperm");
            return;
        }
        if (db == null) {
            Lang.msg(p, "bl.off");
            return;
        }
        String sub = a.length > 0 ? a[0].toLowerCase() : "help";
        switch (sub) {
            case "i", "inspect" -> {
                if (inspecting.remove(p.getUniqueId())) Lang.msg(p, "bl.inspect.off");
                else {
                    inspecting.add(p.getUniqueId());
                    Lang.msg(p, "bl.inspect.on");
                }
            }
            case "near" -> {
                int r = a.length > 1 ? Math.min(30, Math.max(1, parse(a[1], 5))) : 5;
                Location l = p.getLocation();
                query(p, Lang.t(p, "bl.near", r), "SELECT * FROM log WHERE world=? AND x BETWEEN ? AND ? AND z BETWEEN ? AND ? AND y BETWEEN ? AND ? ORDER BY time DESC LIMIT 15",
                        l.getWorld().getName(), l.getBlockX() - r, l.getBlockX() + r, l.getBlockZ() - r, l.getBlockZ() + r, l.getBlockY() - r, l.getBlockY() + r);
            }
            case "player", "p" -> {
                if (a.length < 2) { Lang.msg(p, "bl.usage"); return; }
                long since = a.length > 2 ? duration(a[2]) : 86_400_000L;
                query(p, a[1] + " (" + (a.length > 2 ? a[2] : "1d") + ")", "SELECT * FROM log WHERE name = ? COLLATE NOCASE AND time > ? ORDER BY time DESC LIMIT 20",
                        a[1], System.currentTimeMillis() - since);
            }
            case "rollback", "rb" -> {
                if (Rank.level(p) < Rank.MODERATOR) { Lang.msg(p, "cmd.noperm"); return; }
                if (a.length < 3) { Lang.msg(p, "bl.usage"); return; }
                long since = duration(a[2]);
                if (since <= 0) { Lang.msg(p, "bl.usage"); return; }
                int r = a.length > 3 ? parse(a[3], 0) : 0;
                rollback(p, a[1], since, r);
            }
            default -> Lang.msg(p, "bl.usage");
        }
    }

    private static int parse(String s, int def) {
        try {
            return Integer.parseInt(s);
        } catch (NumberFormatException e) {
            return def;
        }
    }

    /**
     * Puts back what {@code name} changed in this world within {@code since} ms (and {@code radius}
     * blocks of the staff member, 0 = everywhere). Newest changes are undone first.
     */
    private void rollback(Player staff, String name, long since, int radius) {
        World w = staff.getWorld();
        Location l = staff.getLocation();
        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
            flush();
            List<long[]> ids = new ArrayList<>();
            List<String[]> blocks = new ArrayList<>();
            synchronized (this) {
                String sql = "SELECT id, x, y, z, before FROM log WHERE world=? AND name = ? COLLATE NOCASE AND time > ? AND rolled=0 AND act IN (0,1,4)"
                        + (radius > 0 ? " AND x BETWEEN ? AND ? AND z BETWEEN ? AND ?" : "") + " ORDER BY time DESC";
                try (PreparedStatement ps = db.prepareStatement(sql)) {
                    ps.setString(1, w.getName());
                    ps.setString(2, name);
                    ps.setLong(3, System.currentTimeMillis() - since);
                    if (radius > 0) {
                        ps.setInt(4, l.getBlockX() - radius);
                        ps.setInt(5, l.getBlockX() + radius);
                        ps.setInt(6, l.getBlockZ() - radius);
                        ps.setInt(7, l.getBlockZ() + radius);
                    }
                    try (ResultSet r = ps.executeQuery()) {
                        while (r.next()) {
                            ids.add(new long[]{r.getLong(1), r.getInt(2), r.getInt(3), r.getInt(4)});
                            blocks.add(new String[]{r.getString(5)});
                        }
                    }
                } catch (SQLException ex) {
                    Bukkit.getScheduler().runTask(plugin, () -> Text.msg(staff, "<red>" + ex.getMessage()));
                    return;
                }
            }
            Bukkit.getScheduler().runTask(plugin, () -> {
                int done = 0;
                for (int i = 0; i < ids.size(); i++) {
                    long[] row = ids.get(i);
                    try {
                        BlockData data = Bukkit.createBlockData(blocks.get(i)[0]);
                        w.getBlockAt((int) row[1], (int) row[2], (int) row[3]).setBlockData(data, false);
                        done++;
                    } catch (IllegalArgumentException ignored) {
                    }
                }
                int count = done;
                Lang.msg(staff, "bl.rolledback", count, name);
                plugin.punishments().staff("bl.rolledback.staff", lang -> new Object[]{staff.getName(), count, name});
                StringBuilder in = new StringBuilder();
                for (long[] row : ids) in.append(in.isEmpty() ? "" : ",").append(row[0]);
                if (!in.isEmpty()) Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> exec("UPDATE log SET rolled=1 WHERE id IN (" + in + ")"));
            });
        });
    }
}
