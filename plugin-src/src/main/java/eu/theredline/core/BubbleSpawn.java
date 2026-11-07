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
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.FoodLevelChangeEvent;
import org.bukkit.event.player.PlayerBucketEmptyEvent;
import org.bukkit.event.player.PlayerBucketFillEvent;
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
 * Bublina Survival's spawn: a floating island of its own (world "bublina_spawn"), the sister of the survival spawn. A plaza
 * with a pool and a giant statue of the ball looking at whoever arrives, two boards explaining how it all works, and the
 * portal into the wild. Nothing here can be broken or changed, and the real ball isn't allowed to dig it up either.
 */
public final class BubbleSpawn implements Listener {
    public static final String WORLD = "bublina_spawn";
    /** The ground level, the island's radius, the plaza's radius and the middle of the statue. */
    private static final int Y = 100, R = 36, PLAZA = 15, BALL_Y = Y + 10, SPAWN_Z = 26, PORTAL_X = 25;
    private static final double BALL_R = 7.4;
    private static final String TAG = "rl_bspawn", NPC_TAG = "rl_bspawn_tutorial";
    /** A little ball beside the spawn point: click it and the tutorial plays again. */
    private static final int NPC_X = 5;
    private final RedlineCore plugin;
    private final Map<String, BlockData> cache = new HashMap<>();
    private World world;
    private org.bukkit.entity.ItemDisplay npcBall;
    private boolean npcBobs;

    public BubbleSpawn(RedlineCore plugin) {
        this.plugin = plugin;
    }

    public World create() {
        world = Worlds.arena(WORLD, 6000);
        if (Worlds.needsBuild(plugin, world, "bspawn_version", 1)) {
            build();
            world.save();
        }
        // no flowers through the ball on the tutorial's meadow
        if (Worlds.needsBuild(plugin, world, "bspawn_stage", 1)) {
            for (int dx = -5; dx <= 5; dx++) for (int dz = -5; dz <= 5; dz++) {
                var b = world.getBlockAt(18 + dx, Y + 1, 18 + dz);
                if (!b.getType().isAir() && !b.getType().isSolid() && !b.getType().name().contains("FENCE")) put(b.getX(), Y + 1, b.getZ(), "air");
            }
            world.save();
        }
        // added after the island was first built: a pedestal and a bit of path for the tutorial NPC
        if (Worlds.needsBuild(plugin, world, "bspawn_npc", 1)) {
            for (int x = 2; x < NPC_X; x++) for (int z = SPAWN_Z - 1; z <= SPAWN_Z + 1; z++) {
                put(x, Y + 1, z, "air");
                put(x, Y, z, "dirt_path");
            }
            for (int x = NPC_X - 1; x <= NPC_X + 1; x++) for (int z = SPAWN_Z - 1; z <= SPAWN_Z + 1; z++) {
                put(x, Y + 1, z, "air");
                put(x, Y, z, "purpur_block");
            }
            put(NPC_X, Y + 1, SPAWN_Z, "purpur_slab[type=bottom]");
            world.save();
        }
        for (int cx = -3; cx <= 2; cx++) for (int cz = -3; cz <= 2; cz++) world.addPluginChunkTicket(cx, cz, plugin);
        return world;
    }

    public void start() {
        Bukkit.getScheduler().runTaskLater(plugin, this::signs, 60L);
    }

    public boolean is(World w) {
        return w.equals(world);
    }

    /** Where the tutorial's show takes place: a meadow to the south-east, away from the boards and the arch, the statue behind it. */
    public Location tutorialSpot() {
        return new Location(world, 18.5, Y + 1, 18.5);
    }

    /** At the south end, looking north along the path at the statue. */
    public Location spawn() {
        return new Location(world, 0.5, Y + 1, SPAWN_Z + 0.5, 180f, 0f);
    }

    // ---------------------------------------------------------------- the island

    private void put(int x, int y, int z, String s) {
        world.getBlockAt(x, y, z).setBlockData(cache.computeIfAbsent(s, k -> Bukkit.createBlockData("minecraft:" + k)), false);
    }

    private void build() {
        Random r = new Random(23);
        ground(r);
        plaza();
        statue();
        paths();
        portal();
        boards();
        snacks();
        lamps();
        waterfalls();
        garden(r);
        world.setSpawnLocation(0, Y + 1, SPAWN_Z);
    }

    private void ground(Random r) {
        for (int x = -R - 6; x <= R + 6; x++) for (int z = -R - 6; z <= R + 6; z++) {
            double d = Math.hypot(x, z), a = Math.atan2(z, x);
            double rr = R * (1 + 0.1 * Math.sin(3 * a + 2) + 0.05 * Math.sin(7 * a + 1));
            if (d > rr) continue;
            double e = d / rr;
            int depth = (int) (3 + Math.pow(1 - e, 0.75) * R * 0.9);
            for (int k = 0; k <= depth; k++) {
                // the underside gets amethyst veins, as if the island had grown around them
                String b = k == 0 ? "grass_block" : k <= 3 ? "dirt" : k > depth - 3 ? "deepslate" : r.nextInt(14) == 0 ? "amethyst_block" : r.nextInt(5) == 0 ? "andesite" : "stone";
                put(x, Y - k, z, b);
            }
            if (e > 0.93) {
                boolean edge = false;
                for (int[] o : new int[][]{{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) if (Math.hypot(x + o[0], z + o[1]) > rr) edge = true;
                if (edge) put(x, Y + 1, z, "cherry_fence");
            }
        }
    }

    /** A round plaza with a purple ring and a pool under the statue. */
    private void plaza() {
        for (int x = -PLAZA - 1; x <= PLAZA + 1; x++) for (int z = -PLAZA - 1; z <= PLAZA + 1; z++) {
            double d = Math.hypot(x, z);
            if (d > PLAZA + 0.5) continue;
            put(x, Y, z, d > PLAZA - 0.6 ? "polished_deepslate" : d > 12 && d < 13 ? "purpur_block" : (x * 7 + z * 13) % 11 == 0 ? "amethyst_block" : "calcite");
            if (d <= 10.4) {
                put(x, Y, z, d > 9.4 ? "purpur_block" : "water");
                put(x, Y - 1, z, d > 9.4 ? "stone" : (x + z) % 2 == 0 ? "purple_concrete" : "magenta_concrete");
                if (d > 9.4) put(x, Y + 1, z, "purpur_slab[type=bottom]");
            }
        }
        // light in the pool
        for (int k = 0; k < 8; k++) {
            double a = k * Math.PI / 4;
            int x = (int) Math.round(Math.cos(a) * 8), z = (int) Math.round(Math.sin(a) * 8);
            put(x, Y - 1, z, "sea_lantern");
        }
    }

    /** The giant ball: the same face as the real one at one block per model unit, hollow inside, standing on a pedestal in the pool. */
    private void statue() {
        for (int x = -4; x <= 4; x++) for (int z = -4; z <= 4; z++) {
            double d = Math.hypot(x, z);
            if (d > 4.2) continue;
            put(x, Y, z, d > 3.2 ? "purpur_block" : "polished_deepslate");
            put(x, Y + 1, z, d > 3.2 ? "purpur_stairs[facing=north]" : "polished_deepslate");
            if (d <= 3.2) put(x, Y + 2, z, "purpur_block");
        }
        for (int[] c : new int[][]{{4, 2}, {-4, 2}, {2, 4}, {-2, 4}, {4, -2}, {-4, -2}, {2, -4}, {-2, -4}}) put(c[0], Y + 2, c[1], "amethyst_cluster[facing=up]");
        double lx = -0.45, ly = 0.7, lz = 0.55;
        int c = (int) Math.ceil(BALL_R);
        for (int dx = -c; dx <= c; dx++) for (int dy = -c; dy <= c; dy++) for (int dz = -c; dz <= c; dz++) {
            double d = Math.sqrt(dx * dx + dy * dy + dz * dz);
            if (d > BALL_R || d < BALL_R - 2) continue;
            String b = (dx * lx + dy * ly + dz * lz) / d > 0.92 ? "magenta_concrete" : "purple_concrete";
            // what's seen from the front gets the face
            boolean front = dz > 0 && Math.sqrt(dx * dx + dy * dy + (dz + 1) * (dz + 1)) > BALL_R;
            String f = front ? face(Math.abs(dx), dx, dy) : null;
            put(dx, BALL_Y + dy, dz, f != null ? f : b);
        }
        // her tuft
        for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) {
            put(dx, BALL_Y + 7, dz, "magenta_concrete");
            put(dx, BALL_Y + 8, dz, "magenta_concrete");
        }
        put(0, BALL_Y + 9, 0, "magenta_concrete");
    }

    /** Eyes with a glint, a smile and rosy cheeks, on the front of the ball. */
    private static String face(int side, int dx, int dy) {
        if (side >= 1 && side <= 4 && dy >= -1 && dy <= 3 && !((side == 1 || side == 4) && (dy == 3 || dy == -1))) {
            if (side >= 2 && side <= 3 && dy >= -1 && dy <= 1) return side == 2 && dy == 1 ? "white_concrete" : "black_concrete";
            return "white_concrete";
        }
        if (dy == -4 && side <= 2) return "black_concrete";
        if (dy == -3 && side == 3) return "black_concrete";
        if (side >= 5 && side <= 6 && dy >= -2 && dy <= -1) return "pink_concrete";
        return null;
    }

    private void paths() {
        for (int t = PLAZA; t <= SPAWN_Z + 3; t++) for (int w = -1; w <= 1; w++) put(w, Y, t, "dirt_path");
        for (int t = PLAZA; t <= PORTAL_X - 1; t++) for (int w = -1; w <= 1; w++) put(t, Y, w, "dirt_path");
        for (int t = PLAZA; t <= 24; t++) for (int w = -1; w <= 1; w++) put(-t, Y, w, "dirt_path");
        // an arch over the walkway from the spawn point
        for (int x : new int[]{-3, 3}) {
            put(x, Y + 1, SPAWN_Z - 3, "purpur_block");
            for (int y = Y + 2; y <= Y + 4; y++) put(x, y, SPAWN_Z - 3, "stripped_cherry_log");
            put(x, Y + 6, SPAWN_Z - 3, "lantern");
        }
        for (int x = -3; x <= 3; x++) put(x, Y + 5, SPAWN_Z - 3, Math.abs(x) == 3 ? "cherry_planks" : "cherry_slab[type=bottom]");
        for (int x = -2; x <= 2; x++) put(x, Y + 4, SPAWN_Z - 3, x % 2 == 0 ? "purple_wool" : "white_wool");
    }

    /** The way into the wild, on the east side: nether portal in a frame of purpur and amethyst. */
    private void portal() {
        for (int dz = -5; dz <= 5; dz++) for (int dy = 0; dy <= 11; dy++) {
            boolean frame = Math.abs(dz) == 5 || dy == 0 || dy == 11;
            if (frame) put(PORTAL_X, Y + 1 + dy, dz, (dz + dy) % 3 == 0 ? "amethyst_block" : Math.abs(dz) == 5 && dy % 4 == 0 ? "gold_block" : "purpur_block");
            else put(PORTAL_X, Y + 1 + dy, dz, "nether_portal[axis=z]");
        }
        for (int dz = -4; dz <= 4; dz++) {
            put(PORTAL_X, Y + 13, dz, "purpur_slab[type=bottom]");
            put(PORTAL_X - 1, Y, dz, "purpur_stairs[facing=east]");
        }
        put(PORTAL_X, Y + 13, 0, "gold_block");
        for (int dz : new int[]{-7, 7}) {
            for (int dy = 1; dy <= 8; dy++) put(PORTAL_X, Y + dy, dz, "cherry_fence");
            put(PORTAL_X, Y + 9, dz, "lantern");
        }
    }

    /** Two boards either side of the path, facing whoever arrives. */
    private void boards() {
        for (int side : new int[]{-1, 1}) {
            for (int dx = 5; dx <= 12; dx++) for (int y = Y + 1; y <= Y + 6; y++) {
                boolean rim = dx == 5 || dx == 12 || y == Y + 6;
                put(side * dx, y, SPAWN_Z - 4, rim ? "stripped_cherry_log" : "cherry_planks");
            }
            for (int dx = 5; dx <= 12; dx++) put(side * dx, Y + 7, SPAWN_Z - 4, "cherry_slab[type=bottom]");
            put(side * 4, Y + 1, SPAWN_Z - 4, "lantern");
            put(side * 13, Y + 1, SPAWN_Z - 4, "lantern");
        }
    }

    /** Her snack corner at the end of the west path: a heap of coal and a barrel of it. */
    private void snacks() {
        int cx = -26;
        for (int x = -2; x <= 2; x++) for (int z = -2; z <= 2; z++) {
            put(cx + x, Y, z, "polished_deepslate");
            if (Math.abs(x) + Math.abs(z) <= 2) put(cx + x, Y + 1, z, "coal_block");
            if (Math.abs(x) + Math.abs(z) <= 1) put(cx + x, Y + 2, z, "coal_block");
        }
        put(cx, Y + 3, 0, "coal_block");
        for (int z : new int[]{-3, 3}) put(cx, Y + 1, z, "barrel[facing=up]");
    }

    private void lamps() {
        for (int k = 0; k < 8; k++) {
            double a = k * Math.PI / 4 + Math.PI / 8;
            int x = (int) Math.round(Math.cos(a) * 13.8), z = (int) Math.round(Math.sin(a) * 13.8);
            for (int dy = 1; dy <= 3; dy++) put(x, Y + dy, z, "cherry_fence");
            put(x, Y + 4, z, "lantern");
            int bx = (int) Math.round(Math.cos(a) * 11.6), bz = (int) Math.round(Math.sin(a) * 11.6);
            String f = Math.abs(Math.cos(a)) > Math.abs(Math.sin(a)) ? (Math.cos(a) > 0 ? "west" : "east") : (Math.sin(a) > 0 ? "north" : "south");
            put(bx, Y + 1, bz, "cherry_stairs[facing=" + f + "]");
        }
    }

    /** Waterfalls off the north-east and north-west cliffs, each from a little spring. */
    private void waterfalls() {
        for (int side : new int[]{-1, 1}) {
            int ex = side * 26, ez = -15;
            while (Math.abs(ex) < R + 6 && world.getBlockAt(ex + side, Y, ez).getType() != Material.AIR) ex += side;
            for (int dx = -2; dx <= 0; dx++) for (int dz = -1; dz <= 1; dz++) {
                int x = ex + dx * side;
                put(x, Y, ez + dz, Math.abs(dz) == 1 && dx == -2 ? "mossy_cobblestone" : "water");
                put(x, Y + 1, ez + dz, "air");
            }
            for (int dz = -1; dz <= 1; dz++) for (int y = Y; y >= Y - 30; y--)
                if (world.getBlockAt(ex + side, y, ez + dz).getType().isAir()) put(ex + side, y, ez + dz, "water");
        }
    }

    /** Cherry trees and flowers on the grass, away from the paths, the boards and the portal. */
    private void garden(Random r) {
        for (int k = 0; k < 18; k++) {
            double a = k * Math.PI * 2 / 18 + 0.2, d = 21 + r.nextInt(8);
            int x = (int) (Math.cos(a) * d), z = (int) (Math.sin(a) * d);
            // nothing between the spawn point and the portal, so that the way out is in sight on arrival
            boolean busy = Math.abs(x) <= 15 && z >= 15 || x >= 0 && z >= -10 || x <= -18 && Math.abs(z) <= 6;
            if (busy || world.getBlockAt(x, Y, z).getType() != Material.GRASS_BLOCK) continue;
            world.generateTree(new Location(world, x, Y + 1, z), k % 4 == 3 ? TreeType.BIRCH : TreeType.CHERRY);
        }
        String[] flowers = {"short_grass", "allium", "pink_petals[flower_amount=3,facing=north]", "short_grass", "azure_bluet", "pink_tulip", "pink_petals[flower_amount=4,facing=east]", "fern"};
        for (int x = -R; x <= R; x++) for (int z = -R; z <= R; z++) {
            double d = Math.hypot(x, z);
            if (d <= PLAZA + 1 || d > R - 3 || r.nextInt(5) != 0) continue;
            if (world.getBlockAt(x, Y, z).getType() == Material.GRASS_BLOCK && world.getBlockAt(x, Y + 1, z).getType().isAir())
                put(x, Y + 1, z, flowers[r.nextInt(flowers.length)]);
        }
    }

    // ---------------------------------------------------------------- what the signs say

    private void sign(Location at, float scale, int width, String text, Language l) {
        TextDisplay d = world.spawn(at, TextDisplay.class, t -> {
            t.text(Text.mm(text));
            t.setBillboard(Display.Billboard.VERTICAL);
            t.setShadowed(true);
            t.setLineWidth(width);
            t.setBackgroundColor(Color.fromARGB(150, 18, 8, 28));
            t.setPersistent(false);
            t.setVisibleByDefault(false);
            t.addScoreboardTag(TAG);
            t.setTransformation(new Transformation(new Vector3f(), new AxisAngle4f(), new Vector3f(scale, scale, scale), new AxisAngle4f()));
        });
        plugin.lobby().addLangHolo(l, d);
    }

    private void signs() {
        for (Entity e : world.getEntities()) if (e.getScoreboardTags().contains(TAG)) e.remove();
        double front = SPAWN_Z - 3.2;
        for (Language l : Language.values()) {
            sign(new Location(world, -8, Y + 1.4, front), 0.72f, 260, Lang.t(l, "bspawn.guide"), l);
            sign(new Location(world, 9, Y + 1.4, front), 0.72f, 260, Lang.t(l, "bspawn.ball"), l);
            // what she learns level by level, on the plaza on the left of the path
            sign(new Location(world, -11.5, Y + 1.5, 12.5), 0.7f, 280, Lang.t(l, "bspawn.levels"), l);
            sign(new Location(world, 0.5, BALL_Y + 10.5, 0.5), 3f, 200, Lang.t(l, "bspawn.title"), l);
            sign(new Location(world, PORTAL_X + 0.5, Y + 14.3, 0.5), 1.6f, 240, Lang.t(l, "bspawn.portal"), l);
            sign(new Location(world, -25.5, Y + 4.4, 0.5), 1f, 200, Lang.t(l, "bspawn.snack"), l);
            sign(new Location(world, NPC_X + 0.5, Y + 3.3, SPAWN_Z + 0.5), 0.8f, 200, Lang.t(l, "bspawn.npc"), l);
        }
        tutorialNpc();
        for (Player p : Bukkit.getOnlinePlayers()) plugin.lobby().applyHolograms(p);
    }

    /** Her little copy floating on its pedestal, looking at the spawn point, and an invisible box that takes the clicks. */
    private void tutorialNpc() {
        Location at = new Location(world, NPC_X + 0.5, Y + 2.3, SPAWN_Z + 0.5, 270f, 0f);
        npcBall = world.spawn(at, org.bukkit.entity.ItemDisplay.class, d -> {
            d.setItemStack(Bubble.bodyItem());
            d.setItemDisplayTransform(org.bukkit.entity.ItemDisplay.ItemDisplayTransform.NONE);
            d.setTransformation(new Transformation(new Vector3f(), new AxisAngle4f(), new Vector3f(1.1f, 1.1f, 1.1f), new AxisAngle4f()));
            d.setTeleportDuration(2);
            d.setPersistent(false);
            d.addScoreboardTag(TAG);
        });
        world.spawn(new Location(world, NPC_X + 0.5, Y + 1.5, SPAWN_Z + 0.5), org.bukkit.entity.Interaction.class, i -> {
            i.setInteractionWidth(1.5f);
            i.setInteractionHeight(1.7f);
            i.setPersistent(false);
            i.addScoreboardTag(TAG);
            i.addScoreboardTag(NPC_TAG);
        });
        if (npcBobs) return;
        npcBobs = true;
        Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            if (npcBall != null && npcBall.isValid()) npcBall.teleport(at.clone().add(0, Math.sin(System.currentTimeMillis() / 700.0) * 0.1, 0));
        }, 2L, 2L);
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onNpc(org.bukkit.event.player.PlayerInteractEntityEvent e) {
        if (!e.getRightClicked().getScoreboardTags().contains(NPC_TAG)) return;
        e.setCancelled(true);
        if (e.getHand() == org.bukkit.inventory.EquipmentSlot.HAND) plugin.bubble().tutorial().replay(e.getPlayer());
    }

    /** Hitting it counts too: not everybody tries the other button first. */
    @EventHandler(priority = EventPriority.LOWEST)
    public void onNpcHit(io.papermc.paper.event.player.PrePlayerAttackEntityEvent e) {
        if (!e.getAttacked().getScoreboardTags().contains(NPC_TAG)) return;
        e.setCancelled(true);
        plugin.bubble().tutorial().replay(e.getPlayer());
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

    /** The portal sends you somewhere random in the wild; falling off brings you back. */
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
