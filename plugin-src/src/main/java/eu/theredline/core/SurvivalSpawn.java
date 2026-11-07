package eu.theredline.core;

import eu.theredline.core.Lang.Language;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.TreeType;
import org.bukkit.World;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.entity.Villager;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.FoodLevelChangeEvent;
import org.bukkit.event.player.PlayerBucketEmptyEvent;
import org.bukkit.event.player.PlayerBucketFillEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerPortalEvent;
import org.bukkit.util.Transformation;
import org.joml.AxisAngle4f;
import org.joml.Vector3f;

import java.util.HashMap;
import java.util.Map;
import java.util.Random;

/**
 * The survival spawn: its own floating island (world "survival_spawn"), away from the map.
 * A plaza with a fountain, the big portal into the wilds (random spot), the shop and the
 * marketplace stalls and a "how to start" board. Nothing here can be broken or changed.
 */
public final class SurvivalSpawn implements Listener {
    public static final String WORLD = "survival_spawn";
    private static final int Y = 100, R = 32;
    private static final String TAG = "rl_sspawn";
    private final RedlineCore plugin;
    private World world;
    private Villager market;

    public SurvivalSpawn(RedlineCore plugin) {
        this.plugin = plugin;
    }

    public World create() {
        world = Worlds.arena(WORLD, 6000);
        if (Worlds.needsBuild(plugin, world, "sspawn_version", 2)) {
            build();
            world.save();
        }
        for (int cx = -2; cx <= 1; cx++) for (int cz = -2; cz <= 1; cz++) world.addPluginChunkTicket(cx, cz, plugin);
        return world;
    }

    public void start() {
        Bukkit.getScheduler().runTaskLater(plugin, this::signs, 60L);
        Bukkit.getScheduler().runTaskTimer(plugin, this::keepNpcs, 100L, 100L);
    }

    public boolean is(World w) {
        return w.equals(world);
    }

    public Location spawn() {
        return new Location(world, 0.5, Y + 1, 15.5, 180f, 0f);
    }

    public Location shopSpot() {
        return new Location(world, -11.5, Y + 1, 0.5, -90f, 0f);
    }

    private Location marketSpot() {
        return new Location(world, 12.5, Y + 1, 0.5, 90f, 0f);
    }

    // ---------------------------------------------------------------- the island

    private final Map<String, BlockData> cache = new HashMap<>();

    private void put(int x, int y, int z, String s) {
        world.getBlockAt(x, y, z).setBlockData(cache.computeIfAbsent(s, k -> Bukkit.createBlockData("minecraft:" + k)), false);
    }

    private void build() {
        Random r = new Random(11);
        // clean sky first, so an older version leaves nothing behind (nobody can build here)
        for (int x = -R - 10; x <= R + 10; x++) for (int z = -R - 10; z <= R + 10; z++) for (int y = Y - 40; y <= Y + 25; y++)
            if (!world.getBlockAt(x, y, z).getType().isAir()) put(x, y, z, "air");
        // the island itself
        for (int x = -R - 6; x <= R + 6; x++) for (int z = -R - 6; z <= R + 6; z++) {
            double d = Math.hypot(x, z), a = Math.atan2(z, x);
            double rr = R * (1 + 0.1 * Math.sin(3 * a + 1) + 0.05 * Math.sin(7 * a));
            if (d > rr) continue;
            double e = d / rr;
            int depth = (int) (3 + Math.pow(1 - e, 0.75) * R * 0.9);
            for (int k = 0; k <= depth; k++) {
                String b = k == 0 ? "grass_block" : k <= 3 ? "dirt" : k > depth - 3 ? "deepslate" : r.nextInt(5) == 0 ? "andesite" : "stone";
                put(x, Y - k, z, b);
            }
            if (e > 0.93) {
                // railing on the rim
                boolean edge = false;
                for (int[] o : new int[][]{{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) if (Math.hypot(x + o[0], z + o[1]) > rr) edge = true;
                if (edge) put(x, Y + 1, z, "spruce_fence");
            }
        }
        // the plaza with a red ring and a fountain
        for (int x = -13; x <= 13; x++) for (int z = -13; z <= 13; z++) {
            double d = Math.hypot(x, z);
            if (d > 12.5) continue;
            put(x, Y, z, d > 11.5 ? "polished_andesite" : d > 8 && d < 9 ? "red_concrete" : (x * 7 + z * 13) % 9 == 0 ? "mossy_stone_bricks" : "stone_bricks");
            if (d <= 1.6) put(x, Y, z, "water");
            else if (d <= 2.7) put(x, Y + 1, z, "polished_andesite");
        }
        for (int y = Y; y <= Y + 2; y++) put(0, y, 0, "red_nether_bricks");
        put(0, Y + 3, 0, "lantern");
        // paths: south to the spawn point, west to the shop, east to the market, north to the portal
        for (int t = 12; t <= 22; t++) for (int w = -1; w <= 1; w++) {
            put(w, Y, t, "dirt_path");
            put(-t, Y, w, "dirt_path");
            put(t, Y, w, "dirt_path");
        }
        // the portal into the wilds
        int pz = -15;
        for (int dx = -5; dx <= 5; dx++) for (int dy = 0; dy <= 11; dy++) {
            boolean frame = Math.abs(dx) == 5 || dy == 0 || dy == 11;
            if (frame) put(dx, Y + 1 + dy, pz, (dx + dy) % 3 == 0 ? "crying_obsidian" : Math.abs(dx) == 5 && dy % 4 == 0 ? "gold_block" : "polished_blackstone_bricks");
            else put(dx, Y + 1 + dy, pz, "nether_portal[axis=x]");
        }
        for (int dx = -4; dx <= 4; dx++) put(dx, Y + 13, pz, "polished_blackstone_brick_slab[type=bottom]");
        put(0, Y + 13, pz, "gold_block");
        for (int dx = -4; dx <= 4; dx++) put(dx, Y, pz + 1, "polished_blackstone_brick_stairs[facing=north]");
        for (int dx : new int[]{-7, 7}) {
            for (int dy = 1; dy <= 8; dy++) put(dx, Y + dy, pz, "polished_blackstone_brick_wall");
            put(dx, Y + 9, pz, "lantern");
        }
        stall(-11, "red", "barrel[facing=up]");
        stall(12, "light_blue", "chest[facing=west]");
        // lamps, benches, trees and flowers
        for (int k = 0; k < 8; k++) {
            double a = k * Math.PI / 4 + Math.PI / 8;
            int x = (int) Math.round(Math.cos(a) * 10.5), z = (int) Math.round(Math.sin(a) * 10.5);
            for (int dy = 1; dy <= 3; dy++) put(x, Y + dy, z, "spruce_fence");
            put(x, Y + 4, z, "lantern");
            int bx = (int) Math.round(Math.cos(a) * 7), bz = (int) Math.round(Math.sin(a) * 7);
            String f = Math.abs(Math.cos(a)) > Math.abs(Math.sin(a)) ? (Math.cos(a) > 0 ? "east" : "west") : (Math.sin(a) > 0 ? "south" : "north");
            put(bx, Y + 1, bz, "spruce_stairs[facing=" + f + "]");
        }
        for (int k = 0; k < 14; k++) {
            double a = k * Math.PI * 2 / 14 + 0.2, d = 19 + r.nextInt(7);
            int x = (int) (Math.cos(a) * d), z = (int) (Math.sin(a) * d);
            if (Math.abs(x) <= 3 || Math.abs(z) <= 3) continue;
            world.generateTree(new Location(world, x, Y + 1, z), k % 3 == 0 ? TreeType.BIRCH : k % 3 == 1 ? TreeType.TREE : TreeType.REDWOOD);
        }
        for (int x = -R; x <= R; x++) for (int z = -R; z <= R; z++) {
            double d = Math.hypot(x, z);
            if (d < 14 || d > R - 3 || Math.abs(x) <= 2 || Math.abs(z) <= 2 || r.nextInt(6) != 0) continue;
            if (world.getBlockAt(x, Y, z).getType() == Material.GRASS_BLOCK && world.getBlockAt(x, Y + 1, z).getType().isAir())
                put(x, Y + 1, z, new String[]{"short_grass", "fern", "poppy", "dandelion", "cornflower", "azure_bluet", "short_grass"}[r.nextInt(7)]);
        }
        // the "how to start" board beside the spawn point
        for (int x = -9; x <= -4; x++) for (int y = Y + 1; y <= Y + 4; y++) put(x, y, 18, y == Y + 4 ? "dark_oak_slab[type=bottom]" : "dark_oak_planks");
        put(-10, Y + 1, 18, "lantern");
        put(-3, Y + 1, 18, "lantern");
        // waterfalls pouring off the east and west cliffs, each from a little spring
        for (int side : new int[]{-1, 1}) {
            int ex = side * 26, ez = side * 9;
            while (Math.abs(ex) < R + 6 && world.getBlockAt(ex + side, Y, ez).getType() != Material.AIR) ex += side;
            for (int dx = -2; dx <= 0; dx++) for (int dz = -1; dz <= 1; dz++) {
                int x = ex + dx * side;
                put(x, Y, ez + dz, Math.abs(dz) == 1 && dx == -2 ? "mossy_cobblestone" : "water");
                put(x, Y + 1, ez + dz, "air");
            }
            for (int dz = -1; dz <= 1; dz++) for (int y = Y; y >= Y - 30; y--)
                if (world.getBlockAt(ex + side, y, ez + dz).getType().isAir()) put(ex + side, y, ez + dz, "water");
        }
        // a welcome arch over the walkway from the spawn point
        for (int x : new int[]{-3, 3}) {
            put(x, Y + 1, 21, "stone_bricks");
            for (int y = Y + 2; y <= Y + 4; y++) put(x, y, 21, "stripped_spruce_log");
            put(x, Y + 5, 21, "lantern");
        }
        for (int x = -3; x <= 3; x++) put(x, Y + 5, 21, Math.abs(x) == 3 ? "spruce_planks" : "spruce_slab[type=bottom]");
        for (int x = -2; x <= 2; x++) put(x, Y + 4, 21, x % 2 == 0 ? "red_wool" : "white_wool");
        put(-3, Y + 6, 21, "lantern");
        put(3, Y + 6, 21, "lantern");
        // a well south-east and crates around the stalls
        int wx = 9, wz = 10;
        for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++) {
            boolean rim = Math.abs(x) == 1 || Math.abs(z) == 1;
            put(wx + x, Y, wz + z, rim ? "cobblestone" : "water");
            if (rim) put(wx + x, Y + 1, wz + z, "cobblestone_wall");
            if (Math.abs(x) == 1 && Math.abs(z) == 1) {
                put(wx + x, Y + 2, wz + z, "spruce_fence");
                put(wx + x, Y + 3, wz + z, "spruce_fence");
            }
            put(wx + x, Y + 4, wz + z, "spruce_slab[type=bottom]");
        }
        put(wx, Y + 3, wz, "lantern[hanging=true]");
        for (int[] c : new int[][]{{-14, -5}, {-15, -5}, {-14, 5}, {15, -5}, {16, -5}, {15, 5}}) {
            put(c[0], Y + 1, c[1], (c[0] + c[1]) % 2 == 0 ? "barrel[facing=up]" : "spruce_planks");
            if (Math.abs(c[0]) == 14 || Math.abs(c[0]) == 15) put(c[0], Y + 2, c[1], "potted_red_tulip");
        }
        world.setSpawnLocation(0, Y + 1, 15);
    }

    /** A market stall: log posts, a striped canopy and a counter, open towards the plaza. */
    private void stall(int cx, String color, String counter) {
        int side = cx < 0 ? -1 : 1;
        for (int x = cx - 2; x <= cx + 2; x++) for (int z = -3; z <= 3; z++) {
            put(x, Y, z, "spruce_planks");
            boolean post = Math.abs(x - cx) == 2 && Math.abs(z) == 3;
            if (post) for (int y = Y + 1; y <= Y + 3; y++) put(x, y, z, "stripped_spruce_log");
            put(x, Y + 4, z, (z & 1) == 0 ? color + "_wool" : "white_wool");
        }
        for (int z = -2; z <= 2; z++) {
            put(cx - side * 2, Y + 1, z, "spruce_planks");
            put(cx - side * 2, Y + 2, z, z == 0 ? counter : "spruce_trapdoor[half=bottom,facing=" + (side < 0 ? "east" : "west") + ",open=false]");
            put(cx + side * 2, Y + 1, z, "barrel[facing=up]");
            put(cx + side * 2, Y + 2, z, z % 2 == 0 ? "lantern" : "air");
        }
    }

    // ---------------------------------------------------------------- signs and traders

    private TextDisplay sign(Location at, float scale, String text, Language l) {
        TextDisplay d = world.spawn(at, TextDisplay.class, t -> {
            t.text(Text.mm(text));
            t.setBillboard(Display.Billboard.VERTICAL);
            t.setShadowed(true);
            t.setLineWidth(240);
            t.setBackgroundColor(Color.fromARGB(110, 10, 10, 14));
            t.setPersistent(false);
            t.setVisibleByDefault(l == null);
            t.addScoreboardTag(TAG);
            t.setTransformation(new Transformation(new Vector3f(), new AxisAngle4f(), new Vector3f(scale, scale, scale), new AxisAngle4f()));
        });
        if (l != null) plugin.lobby().addLangHolo(l, d);
        return d;
    }

    private void signs() {
        for (Entity e : world.getEntities()) if (e.getScoreboardTags().contains(TAG)) e.remove();
        for (Language l : Language.values()) {
            sign(new Location(world, -6, Y + 2.2, 17.4, 0f, 0f), 0.62f, Lang.t(l, "sspawn.guide"), l);
            sign(new Location(world, 0.5, Y + 14.3, -15.5), 1.6f, Lang.t(l, "sspawn.portal"), l);
            sign(new Location(world, -11.5, Y + 5.4, 0.5), 1.1f, Lang.t(l, "sspawn.shop"), l);
            sign(new Location(world, 12.5, Y + 5.4, 0.5), 1.1f, Lang.t(l, "sspawn.market"), l);
        }
        for (Player p : Bukkit.getOnlinePlayers()) plugin.lobby().applyHolograms(p);
    }

    private void keepNpcs() {
        if (market != null && market.isValid()) return;
        Location at = marketSpot();
        if (!world.isChunkLoaded(at.getBlockX() >> 4, at.getBlockZ() >> 4)) return;
        market = world.spawn(at, Villager.class, v -> {
            v.setPersistent(false);
            v.addScoreboardTag(TAG);
            v.setAI(false);
            v.setInvulnerable(true);
            v.setSilent(true);
            v.setCollidable(false);
            v.setProfession(Villager.Profession.LIBRARIAN);
            v.customName(Text.mm("<aqua><bold>MARKET</bold> <gray>/market"));
            v.setCustomNameVisible(true);
        });
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onNpc(PlayerInteractEntityEvent e) {
        if (!e.getRightClicked().getScoreboardTags().contains(TAG)) return;
        e.setCancelled(true);
        plugin.market().command(e.getPlayer(), new String[0]);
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
        // looking at things is fine, using or changing them is not (eating, bows etc. still work in the air)
        e.setUseInteractedBlock(org.bukkit.event.Event.Result.DENY);
        if (e.getItem() != null && e.getItem().getType().isBlock()) e.setCancelled(true);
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

    /** The portal sends you somewhere random in the survival world; falling off brings you back. */
    @EventHandler
    public void onMove(PlayerMoveEvent e) {
        if (!e.hasChangedBlock() || !is(e.getTo().getWorld())) return;
        Player p = e.getPlayer();
        if (e.getTo().getY() < Y - 40) {
            p.teleport(spawn());
            return;
        }
        if (e.getTo().getBlock().getType() == Material.NETHER_PORTAL && p.getGameMode() != GameMode.SPECTATOR) plugin.extras().rtp(p, true);
    }
}
