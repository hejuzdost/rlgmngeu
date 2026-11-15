package eu.theredline.core;

import org.bukkit.Axis;
import org.bukkit.Bukkit;
import org.bukkit.ChunkSnapshot;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.data.Orientable;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Hanging;
import org.bukkit.entity.Player;
import org.bukkit.entity.Vehicle;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockExplodeEvent;
import org.bukkit.event.block.BlockIgniteEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.block.SignChangeEvent;
import org.bukkit.event.entity.EntityChangeBlockEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.entity.EntityInteractEvent;
import org.bukkit.event.entity.FoodLevelChangeEvent;
import org.bukkit.event.hanging.HangingBreakEvent;
import org.bukkit.event.hanging.HangingPlaceEvent;
import org.bukkit.event.player.PlayerArmorStandManipulateEvent;
import org.bukkit.event.player.PlayerBucketEmptyEvent;
import org.bukkit.event.player.PlayerBucketFillEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerPortalEvent;
import org.bukkit.event.vehicle.VehicleDamageEvent;
import org.bukkit.event.vehicle.VehicleDestroyEvent;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The survival spawn: its own floating island (world "survival_spawn"). The island is the map built with
 * /buildmode as "survhub": when that map has changed, it is copied over this world at start. The spawn point
 * is its bedrock block, the crying obsidian frame in the ruined arch becomes the portal into the wilds
 * (a random spot), and falling into the void brings you back. Nothing here can be broken or changed.
 */
public final class SurvivalSpawn implements Listener {
    public static final String WORLD = "survival_spawn";
    /** The /buildmode map the island comes from. */
    private static final String SOURCE = "build_survhub";
    private static final String CFG = "survival.spawn-island.";
    private final RedlineCore plugin;
    private World world;
    private Location spawnAt;
    private final List<int[]> portal = new ArrayList<>();
    private Axis portalAxis = Axis.X;
    private int voidY = 0;

    public SurvivalSpawn(RedlineCore plugin) {
        this.plugin = plugin;
    }

    public World create() {
        boolean copied = copyFromBuild();
        world = Worlds.arena(WORLD, 6000);
        // the old island built by code is gone: never build it again over the copied map
        Worlds.needsBuild(plugin, world, "sspawn_version", 2);
        if (copied || !plugin.getConfig().isString(CFG + "spawn")) scan();
        load();
        fillPortal();
        int[] c = plugin.getConfig().getIntegerList(CFG + "chunks").stream().mapToInt(Integer::intValue).toArray();
        if (c.length == 4) {
            for (int cx = c[0]; cx <= c[1]; cx++) for (int cz = c[2]; cz <= c[3]; cz++) world.addPluginChunkTicket(cx, cz, plugin);
        }
        return world;
    }

    public void start() {
        Bukkit.getScheduler().runTaskTimer(plugin, this::keepMarket, 100L, 100L);
        // the portal blocks sit in a frame the game doesn't know as one: if something knocks them out, back they go
        Bukkit.getScheduler().runTaskTimer(plugin, this::fillPortal, 100L, 100L);
    }

    public boolean is(World w) {
        return w.equals(world);
    }

    public Location spawn() {
        return spawnAt.clone();
    }

    // ---------------------------------------------------------------- the survival NPCs (shop and market)

    private static final String NPC_CFG = "survival.spawn-npcs.", MARKET_TAG = "rl_sspawn", SHOP_TAG = "rl_shop_npc";
    private static final List<String> NPC_IDS = List.of("shop", "market");
    private org.bukkit.entity.Villager market;

    /** Where the shopkeeper stands (see Shop), or null until an admin puts him somewhere. */
    public Location shopSpot() {
        return npcSpot("shop");
    }

    private Location npcSpot(String id) {
        String[] v = plugin.getConfig().getString(NPC_CFG + id, "").split(",");
        if (v.length != 4 || world == null) return null;
        return new Location(world, Double.parseDouble(v[0]), Double.parseDouble(v[1]), Double.parseDouble(v[2]), Float.parseFloat(v[3]), 0f);
    }

    /** /redline survnpc &lt;shop|market&gt; [remove]: the NPC now stands where you stand, facing your way. */
    public void npcCommand(Player p, String[] args) {
        String id = args.length >= 2 ? args[1].toLowerCase(java.util.Locale.ROOT) : "";
        if (!NPC_IDS.contains(id)) {
            Lang.msg(p, "npc.move.list", String.join(", ", NPC_IDS));
            return;
        }
        boolean remove = args.length >= 3 && args[2].equalsIgnoreCase("remove");
        if (remove) plugin.getConfig().set(NPC_CFG + id, null);
        else {
            if (!is(p.getWorld())) {
                Lang.msg(p, "snpc.notthere");
                return;
            }
            Location l = p.getLocation();
            float yaw = Math.round(l.getYaw() / 45f) * 45f;
            plugin.getConfig().set(NPC_CFG + id, String.format(java.util.Locale.ROOT, "%.1f,%.2f,%.1f,%.0f", l.getBlockX() + 0.5, l.getY(), l.getBlockZ() + 0.5, yaw));
        }
        plugin.saveConfig();
        // the old one goes; the shop and the market put theirs back at the new spot within a few seconds
        String tag = id.equals("shop") ? SHOP_TAG : MARKET_TAG;
        for (Entity e : world.getEntities()) if (e.getScoreboardTags().contains(tag)) e.remove();
        keepMarket();
        Lang.msg(p, remove ? "snpc.removed" : "npc.move.done", id);
    }

    private void keepMarket() {
        if (market != null && market.isValid()) return;
        Location at = npcSpot("market");
        if (at == null || !world.isChunkLoaded(at.getBlockX() >> 4, at.getBlockZ() >> 4)) return;
        market = world.spawn(at, org.bukkit.entity.Villager.class, v -> {
            v.setPersistent(false);
            v.addScoreboardTag(MARKET_TAG);
            v.setAI(false);
            v.setInvulnerable(true);
            v.setSilent(true);
            v.setCollidable(false);
            v.setProfession(org.bukkit.entity.Villager.Profession.LIBRARIAN);
            v.customName(Text.mm("<aqua><bold>MARKET</bold> <gray>/market"));
            v.setCustomNameVisible(true);
        });
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onMarket(PlayerInteractEntityEvent e) {
        if (!e.getRightClicked().getScoreboardTags().contains(MARKET_TAG)) return;
        e.setCancelled(true);
        plugin.market().command(e.getPlayer(), new String[0]);
    }

    // ---------------------------------------------------------------- the island from /buildmode

    private static File dimensions() {
        return new File(Bukkit.getWorldContainer(), Bukkit.getWorlds().get(0).getName() + "/dimensions/minecraft");
    }

    /** The build map over this world, when it has changed since the last copy. Before the world loads. */
    private boolean copyFromBuild() {
        File src = new File(dimensions(), SOURCE), dst = new File(dimensions(), WORLD);
        if (Bukkit.getWorld(WORLD) != null || !new File(src, "region").isDirectory()) return false;
        World open = Bukkit.getWorld(SOURCE);
        if (open != null) open.save();
        long stamp = 0;
        for (String sub : new String[]{"region", "entities", "poi"}) {
            File[] files = new File(src, sub).listFiles();
            if (files != null) for (File f : files) stamp = Math.max(stamp, f.lastModified());
        }
        if (stamp == plugin.getConfig().getLong(CFG + "copied")) return false;
        try {
            // the blocks are replaced; entities only when the map has some (keeps things placed on the island since)
            for (String sub : new String[]{"region", "poi"}) deleteDir(new File(dst, sub));
            for (String sub : new String[]{"region", "poi", "entities"}) copyDir(new File(src, sub), new File(dst, sub));
        } catch (IOException e) {
            plugin.getLogger().warning("Survival spawn: could not copy the map " + SOURCE + ": " + e);
            return false;
        }
        plugin.getConfig().set(CFG + "copied", stamp);
        plugin.saveConfig();
        plugin.getLogger().info("Survival spawn: the island was copied from the build map " + SOURCE);
        return true;
    }

    private static void copyDir(File from, File to) throws IOException {
        File[] kids = from.listFiles();
        if (kids == null) return;
        to.mkdirs();
        for (File k : kids) {
            File t = new File(to, k.getName());
            if (k.isDirectory()) copyDir(k, t);
            else Files.copy(k.toPath(), t.toPath(), StandardCopyOption.REPLACE_EXISTING);
        }
    }

    private static void deleteDir(File f) {
        File[] kids = f.listFiles();
        if (kids != null) for (File k : kids) deleteDir(k);
        f.delete();
    }

    /** Finds the bedrock (spawn point), the crying obsidian frame (portal) and how far the island reaches. */
    private void scan() {
        List<int[]> bedrock = new ArrayList<>(), frame = new ArrayList<>();
        int minX = Integer.MAX_VALUE, maxX = Integer.MIN_VALUE, minY = Integer.MAX_VALUE, minZ = Integer.MAX_VALUE, maxZ = Integer.MIN_VALUE;
        int min = world.getMinHeight(), sections = (world.getMaxHeight() - min) >> 4;
        for (int cx = -16; cx <= 16; cx++) for (int cz = -16; cz <= 16; cz++) {
            if (!world.isChunkGenerated(cx, cz)) continue;
            ChunkSnapshot s = world.getChunkAt(cx, cz).getChunkSnapshot(false, false, false);
            for (int sec = 0; sec < sections; sec++) {
                if (s.isSectionEmpty(sec)) continue;
                for (int y = sec * 16; y < sec * 16 + 16; y++) for (int x = 0; x < 16; x++) for (int z = 0; z < 16; z++) {
                    Material m = s.getBlockType(x, y + min, z);
                    if (m.isAir()) continue;
                    int bx = cx * 16 + x, by = y + min, bz = cz * 16 + z;
                    minX = Math.min(minX, bx); maxX = Math.max(maxX, bx); minY = Math.min(minY, by); minZ = Math.min(minZ, bz); maxZ = Math.max(maxZ, bz);
                    if (m == Material.BEDROCK) bedrock.add(new int[]{bx, by, bz});
                    else if (m == Material.CRYING_OBSIDIAN) frame.add(new int[]{bx, by, bz});
                }
            }
        }
        if (minY == Integer.MAX_VALUE) {
            plugin.getLogger().warning("Survival spawn: the island is empty");
            return;
        }
        // the portal: the crying obsidian in one upright plane, filled inside its frame
        List<String> cells = new ArrayList<>();
        String axis = "x";
        if (frame.size() >= 4) {
            Map<Integer, Integer> byZ = new HashMap<>(), byX = new HashMap<>();
            for (int[] f : frame) { byZ.merge(f[2], 1, Integer::sum); byX.merge(f[0], 1, Integer::sum); }
            var bestZ = byZ.entrySet().stream().max(Map.Entry.comparingByValue()).get();
            var bestX = byX.entrySet().stream().max(Map.Entry.comparingByValue()).get();
            boolean alongX = bestZ.getValue() >= bestX.getValue();
            int plane = alongX ? bestZ.getKey() : bestX.getKey();
            axis = alongX ? "x" : "z";
            int lo = Integer.MAX_VALUE, hi = Integer.MIN_VALUE, bottom = Integer.MAX_VALUE, top = Integer.MIN_VALUE;
            for (int[] f : frame) {
                if ((alongX ? f[2] : f[0]) != plane) continue;
                int h = alongX ? f[0] : f[2];
                lo = Math.min(lo, h); hi = Math.max(hi, h); bottom = Math.min(bottom, f[1]); top = Math.max(top, f[1]);
            }
            for (int h = lo + 1; h < hi; h++) for (int y = bottom + 1; y < top; y++) {
                int x = alongX ? h : plane, z = alongX ? plane : h;
                Material m = world.getBlockAt(x, y, z).getType();
                if (m.isAir() || m == Material.NETHER_PORTAL) cells.add(x + "," + y + "," + z);
            }
        }
        // the spawn point: the bedrock (with several, the one farthest from the portal - the start of the way to it)
        double px = 0, pz = 0;
        for (String c : cells) { String[] v = c.split(","); px += Integer.parseInt(v[0]); pz += Integer.parseInt(v[2]); }
        if (!cells.isEmpty()) { px /= cells.size(); pz /= cells.size(); }
        int[] best = null;
        for (int[] b : bedrock)
            if (best == null || cells.isEmpty() || Math.hypot(b[0] + .5 - px, b[2] + .5 - pz) > Math.hypot(best[0] + .5 - px, best[2] + .5 - pz)) best = b;
        double sx, sy, sz;
        if (best != null) { sx = best[0] + .5; sy = best[1] + 1; sz = best[2] + .5; }
        else {
            sx = (minX + maxX) / 2.0 + .5; sz = (minZ + maxZ) / 2.0 + .5;
            sy = world.getHighestBlockYAt((int) Math.floor(sx), (int) Math.floor(sz)) + 1;
            plugin.getLogger().warning("Survival spawn: no bedrock on the island, the spawn is in its middle");
        }
        // facing the portal
        float yaw = cells.isEmpty() ? 0f : (float) Math.toDegrees(Math.atan2(-(px + .5 - sx), pz + .5 - sz));
        plugin.getConfig().set(CFG + "spawn", sx + "," + sy + "," + sz + "," + yaw);
        plugin.getConfig().set(CFG + "portal", cells);
        plugin.getConfig().set(CFG + "portal-axis", axis);
        plugin.getConfig().set(CFG + "void-y", minY - 15);
        plugin.getConfig().set(CFG + "chunks", List.of(minX >> 4, maxX >> 4, minZ >> 4, maxZ >> 4));
        plugin.saveConfig();
        world.setSpawnLocation((int) Math.floor(sx), (int) sy, (int) Math.floor(sz));
        plugin.getLogger().info("Survival spawn: spawn " + sx + " " + sy + " " + sz + " (" + bedrock.size() + " bedrock), portal " + cells.size() + " blocks");
    }

    private void load() {
        String[] v = plugin.getConfig().getString(CFG + "spawn", "0.5,101,15.5,180").split(",");
        spawnAt = new Location(world, Double.parseDouble(v[0]), Double.parseDouble(v[1]), Double.parseDouble(v[2]), Float.parseFloat(v[3]), 0f);
        portal.clear();
        for (String c : plugin.getConfig().getStringList(CFG + "portal")) {
            String[] p = c.split(",");
            portal.add(new int[]{Integer.parseInt(p[0]), Integer.parseInt(p[1]), Integer.parseInt(p[2])});
        }
        portalAxis = "z".equals(plugin.getConfig().getString(CFG + "portal-axis")) ? Axis.Z : Axis.X;
        voidY = plugin.getConfig().getInt(CFG + "void-y", 60);
    }

    private void fillPortal() {
        for (int[] c : portal) {
            if (!world.isChunkLoaded(c[0] >> 4, c[2] >> 4)) continue;
            Block b = world.getBlockAt(c[0], c[1], c[2]);
            if (b.getType() == Material.NETHER_PORTAL || !b.getType().isAir()) continue;
            Orientable o = (Orientable) Material.NETHER_PORTAL.createBlockData();
            o.setAxis(portalAxis);
            b.setBlockData(o, false);
        }
    }

    // ---------------------------------------------------------------- rules

    private boolean locked(Player p) {
        return !(p.getGameMode() == GameMode.CREATIVE && Rank.level(p) >= Rank.ADMINISTRATOR);
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onBreak(BlockBreakEvent e) {
        if (is(e.getBlock().getWorld()) && locked(e.getPlayer())) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onPlace(BlockPlaceEvent e) {
        if (is(e.getBlock().getWorld()) && locked(e.getPlayer())) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onBucket(PlayerBucketEmptyEvent e) {
        if (is(e.getBlock().getWorld()) && locked(e.getPlayer())) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onFill(PlayerBucketFillEvent e) {
        if (is(e.getBlock().getWorld()) && locked(e.getPlayer())) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.LOW)
    public void onUse(PlayerInteractEvent e) {
        if (e.getClickedBlock() == null || !is(e.getClickedBlock().getWorld()) || !locked(e.getPlayer())) return;
        // jumping on the wheat, pressure plates and the like: nothing gets trampled
        if (e.getAction() == Action.PHYSICAL) {
            e.setCancelled(true);
            return;
        }
        // looking at things is fine, using or changing them is not (chests, doors, signs, pots...)
        e.setUseInteractedBlock(Event.Result.DENY);
        // nor anything used on a block (blocks, spawn eggs, flint and steel, bone meal, hoes, boats...); food still works
        if (e.getItem() != null && !e.getItem().getType().isEdible()) e.setUseItemInHand(Event.Result.DENY);
    }

    /** Mobs and anything else changing blocks (trampling farmland, an enderman, a falling block). */
    @EventHandler(priority = EventPriority.LOWEST)
    public void onEntityBlock(EntityChangeBlockEvent e) {
        if (is(e.getBlock().getWorld()) && !(e.getEntity() instanceof Player p && !locked(p))) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onEntityTrample(EntityInteractEvent e) {
        if (is(e.getBlock().getWorld())) e.setCancelled(true);
    }

    /** Item frames, armor stands, leads and minecarts stay as they are. */
    @EventHandler(priority = EventPriority.LOW)
    public void onEntityUse(PlayerInteractEntityEvent e) {
        Entity t = e.getRightClicked();
        if (is(t.getWorld()) && locked(e.getPlayer()) && (t instanceof Hanging || t instanceof ArmorStand || t instanceof Vehicle)) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onStand(PlayerArmorStandManipulateEvent e) {
        if (is(e.getRightClicked().getWorld()) && locked(e.getPlayer())) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onHangingBreak(HangingBreakEvent e) {
        if (!is(e.getEntity().getWorld())) return;
        if (e instanceof org.bukkit.event.hanging.HangingBreakByEntityEvent b && b.getRemover() instanceof Player p && !locked(p)) return;
        e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onHangingPlace(HangingPlaceEvent e) {
        if (is(e.getEntity().getWorld()) && (e.getPlayer() == null || locked(e.getPlayer()))) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onVehicleDamage(VehicleDamageEvent e) {
        if (is(e.getVehicle().getWorld()) && !(e.getAttacker() instanceof Player p && !locked(p))) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onVehicleDestroy(VehicleDestroyEvent e) {
        if (is(e.getVehicle().getWorld()) && !(e.getAttacker() instanceof Player p && !locked(p))) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onSign(SignChangeEvent e) {
        if (is(e.getBlock().getWorld()) && locked(e.getPlayer())) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onIgnite(BlockIgniteEvent e) {
        if (is(e.getBlock().getWorld()) && !(e.getPlayer() != null && !locked(e.getPlayer()))) e.setCancelled(true);
    }

    /** Wind charges, fireballs and the like move or break nothing. */
    @EventHandler(priority = EventPriority.LOWEST)
    public void onExplode(EntityExplodeEvent e) {
        if (is(e.getEntity().getWorld())) e.blockList().clear();
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onBlockExplode(BlockExplodeEvent e) {
        if (is(e.getBlock().getWorld())) e.blockList().clear();
    }

    @EventHandler
    public void onDamage(EntityDamageEvent e) {
        if (is(e.getEntity().getWorld())) e.setCancelled(true);
    }

    @EventHandler
    public void onHunger(FoodLevelChangeEvent e) {
        if (is(e.getEntity().getWorld())) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onPortal(PlayerPortalEvent e) {
        if (is(e.getFrom().getWorld())) e.setCancelled(true);
    }

    /** The portal sends you somewhere random in the survival world; falling into the void brings you back. */
    @EventHandler
    public void onMove(PlayerMoveEvent e) {
        if (!e.hasChangedBlock() || !is(e.getTo().getWorld())) return;
        Player p = e.getPlayer();
        if (e.getTo().getY() < voidY) {
            p.setFallDistance(0);
            p.teleport(spawn());
            return;
        }
        if (e.getTo().getBlock().getType() == Material.NETHER_PORTAL && p.getGameMode() != GameMode.SPECTATOR) plugin.extras().rtp(p, true);
    }
}
