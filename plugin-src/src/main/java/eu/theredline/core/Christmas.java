package eu.theredline.core;

import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.HeightMap;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.BlockSupport;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Transformation;
import org.joml.AxisAngle4f;
import org.joml.Vector3f;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Christmas on the spawn (config lobby.christmas, /redline christmas on|off): a decorated tree on
 * the fountain with presents, snow on the islands, two snowmen, blinking fairy lights between the
 * plaza lamps, falling snow and a greeting over the logo. Every block it replaces is written to
 * christmas-restore.yml, so switching it off puts the spawn back exactly as it was.
 */
public final class Christmas {
    private static final int Y = LobbyBuilder.Y, REACH = 118;
    private static final String TAG = "rl_xmas";
    /** Bump when the block decorations change: the old ones are put back and the new ones built. */
    private static final int DESIGN = 2;
    /** Trees and snowmen (x, z, radius): LobbyDecor keeps its furniture away from them. */
    public static final int[][] SPOTS = {{-12, -12, 4}, {12, -12, 4}, {12, 4, 2}, {-12, 4, 2}};
    private int design;
    /** "plaza", "hub" (the lobby before it) or "islands": the decorations of one layout are put back before the other is decorated. */
    private String layout = "islands";

    private final RedlineCore plugin;
    private final File file;
    private final Random rnd = new Random(2026);
    /** "x,y,z" -> the block that was there before Christmas. */
    private final Map<String, String> original = new LinkedHashMap<>();
    private final List<BlockDisplay> bulbs = new ArrayList<>();
    private BukkitTask snow, blink;

    public Christmas(RedlineCore plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "christmas-restore.yml");
    }

    private World w() {
        return plugin.lobby().world();
    }

    public boolean on() {
        return plugin.getConfig().getBoolean("lobby.christmas", true);
    }

    public void start() {
        plugin.getConfig().addDefault("lobby.christmas", true);
        load();
        if (on()) enable();
        else if (!original.isEmpty()) restore();
    }

    public void command(CommandSender s, String[] a) {
        if (a.length < 2) {
            Lang.msg(s, "xmas.status", Lang.t(s, on() ? "word.on" : "word.off"));
            return;
        }
        boolean want = a[1].equalsIgnoreCase("on");
        plugin.getConfig().set("lobby.christmas", want);
        plugin.saveConfig();
        if (want) enable();
        else disable();
        Lang.msg(s, want ? "xmas.on" : "xmas.off");
    }

    // ---------------------------------------------------------------- on / off

    private void enable() {
        if (Hub.on() && !hubReady()) {
            // the hub is still being pasted (first start): decorate it once it stands
            Bukkit.getScheduler().runTaskLater(plugin, () -> { if (on()) enable(); }, 100L);
            return;
        }
        String want = Hub.on() ? "plaza" : "islands";
        if (!original.isEmpty() && (design != DESIGN || !layout.equals(want))) restore();
        if (original.isEmpty()) {
            long t = System.currentTimeMillis();
            build();
            save();
            plugin.getLogger().info("Christmas decorations built (" + original.size() + " blocks) in " + (System.currentTimeMillis() - t) + " ms");
        }
        spawnEntities();
        if (snow == null) snow = Bukkit.getScheduler().runTaskTimer(plugin, this::snowfall, 20L, 4L);
        if (blink == null) blink = Bukkit.getScheduler().runTaskTimer(plugin, this::blink, 20L, 10L);
    }

    private void disable() {
        if (snow != null) snow.cancel();
        if (blink != null) blink.cancel();
        snow = blink = null;
        removeEntities();
        restore();
    }

    private void restore() {
        World w = w();
        for (var e : original.entrySet()) {
            String[] p = e.getKey().split(",");
            w.getBlockAt(Integer.parseInt(p[0]), Integer.parseInt(p[1]), Integer.parseInt(p[2])).setBlockData(Bukkit.createBlockData(e.getValue()), false);
        }
        original.clear();
        file.delete();
    }

    // ---------------------------------------------------------------- memory

    private void load() {
        if (!file.exists()) return;
        YamlConfiguration y = YamlConfiguration.loadConfiguration(file);
        // the spawn was rebuilt since: the remembered blocks are stale, never put them back
        if (y.getInt("lobby-version") != LobbyBuilder.VERSION) {
            file.delete();
            return;
        }
        design = y.getInt("design", 1);
        layout = y.getString("layout", "islands");
        // the plaza is laid again from scratch, snow and trees with it: decorate the new one
        if (layout.equals("plaza") && y.getInt("plaza-version", 1) != Hub.VERSION) {
            file.delete();
            return;
        }
        for (String line : y.getStringList("blocks")) {
            int i = line.indexOf(' ');
            if (i > 0) original.put(line.substring(0, i), line.substring(i + 1));
        }
    }

    private void save() {
        YamlConfiguration y = new YamlConfiguration();
        y.set("lobby-version", LobbyBuilder.VERSION);
        y.set("design", DESIGN);
        design = DESIGN;
        layout = Hub.on() ? "plaza" : "islands";
        y.set("layout", layout);
        y.set("plaza-version", Hub.VERSION);
        List<String> lines = new ArrayList<>();
        original.forEach((k, v) -> lines.add(k + " " + v));
        y.set("blocks", lines);
        try {
            y.save(file);
        } catch (IOException ex) {
            plugin.getLogger().warning("Could not save " + file.getName() + ": " + ex.getMessage());
        }
    }

    /** Sets a block, remembering the first thing that was there. */
    private void put(int x, int y, int z, String data) {
        Block b = w().getBlockAt(x, y, z);
        original.putIfAbsent(x + "," + y + "," + z, b.getBlockData().getAsString());
        b.setBlockData(Bukkit.createBlockData(data.contains(":") ? data : "minecraft:" + data), false);
    }

    // ---------------------------------------------------------------- the build

    private void build() {
        if (Hub.on()) {
            snowCover(Hub.HX - 112, Hub.HZ - 92, Hub.HX + 112, Hub.HZ + 112);
            for (int s : new int[]{-1, 1}) tree(Hub.HX + s * TREE_X, Hub.HZ + TREE_Z);
            return;
        }
        snowCover();
        tree(-12, -12);
        tree(12, -12);
    }

    /** The two trees behind the spawn, at the start of the south court. */
    private static final int TREE_X = 14, TREE_Z = 24;

    private boolean hubReady() {
        return Hub.ready(plugin, w());
    }

    /** A thin layer of snow on every grassy or leafy top across the spawn islands. */
    private void snowCover() {
        snowCover(-REACH, -REACH, REACH, REACH);
    }

    /** What the plaza's roofs, spires and gables are made of (every shape of it: stairs and slabs too). */
    private static final String[] ROOF = {"MANGROVE", "CINNABAR_BRICK", "POLISHED_CINNABAR", "OXIDIZED_CUT_COPPER", "OXIDIZED_COPPER", "WEATHERED_CUT_COPPER", "QUARTZ_BRICKS", "SMOOTH_QUARTZ", "CALCITE", "MUSHROOM_STEM"};

    /** A roof snow can lie on: its whole top is flat, so a layer never hangs in the air over the low half of a stair. */
    private static boolean roof(Block top, String name) {
        for (String m : ROOF) if (name.contains(m)) return top.getBlockData().isFaceSturdy(BlockFace.UP, BlockSupport.FULL);
        return false;
    }

    /** A layer of snow on grass, leaves and (in the hub) sand, rocks and the roofs; the paving stays swept. */
    private void snowCover(int x0, int z0, int x1, int z1) {
        World w = w();
        boolean hub = Hub.on();
        for (int x = x0; x <= x1; x++) for (int z = z0; z <= z1; z++) {
            int y = w.getHighestBlockYAt(x, z, HeightMap.MOTION_BLOCKING);
            if (y < Y - (hub ? 60 : 30) || y > Y + (hub ? 140 : 60)) continue;
            Block top = w.getBlockAt(x, y, z);
            String n = top.getType().name();
            boolean soft = n.equals("GRASS_BLOCK") || n.equals("PODZOL") || n.equals("MOSS_BLOCK") || n.endsWith("_LEAVES") || n.equals("COARSE_DIRT")
                    || hub && (n.equals("SAND") || !HubPlaza.paved(x - Hub.HX, z - Hub.HZ) && y < Y + 12 && (n.equals("STONE") || n.equals("ANDESITE") || n.equals("COBBLESTONE") || n.equals("MOSSY_COBBLESTONE"))
                    || y > Y + 6 && roof(top, n));
            if (soft && w.getBlockAt(x, y + 1, z).getType().isAir()) put(x, y + 1, z, "snow[layers=1]");
        }
    }

    /** Only empty space (or plants and snow) is decorated, so a tree never cuts into a house or a wall. */
    private boolean free(int x, int y, int z) {
        Material m = w().getBlockAt(x, y, z).getType();
        return m.isAir() || m == Material.SNOW || m == Material.SHORT_GRASS || m == Material.TALL_GRASS || m.name().endsWith("_LEAVES") || !m.isSolid() && !m.name().contains("LANTERN");
    }

    private void decorate(int x, int y, int z, String data) {
        if (free(x, y, z)) put(x, y, z, data);
    }

    /** A decorated spruce beside the logo board (one on each side, so the board stays in view from the spawn). */
    private void tree(int cx, int cz) {
        int g = w().getHighestBlockYAt(cx, cz, HeightMap.MOTION_BLOCKING_NO_LEAVES);
        if (g < Y - 3 || g > Y + 3) g = Y;
        int base = g + 1;
        for (int y = base; y <= base + 18; y++) decorate(cx, y, cz, "spruce_log");
        String[] balls = {"red_concrete", "gold_block", "blue_concrete", "white_concrete", "red_concrete", "purple_concrete"};
        String[] lights = {"shroomlight", "sea_lantern", "glowstone"};
        for (int t = 0; t <= 15; t++) {
            int tier = t / 5, k = t % 5;
            double r = 3.4 - tier * 0.8 - k * 0.5;
            if (r < 0.8) r = 0.8;
            int y = base + 3 + t, R = (int) Math.ceil(r);
            for (int dx = -R; dx <= R; dx++) for (int dz = -R; dz <= R; dz++) {
                double d = Math.hypot(dx, dz);
                if (d > r + 0.25 || (dx == 0 && dz == 0)) continue;
                boolean edge = d > r - 1.1;
                String b = "spruce_leaves[persistent=true]";
                // no baubles on the narrow top, where they would cover the whole tip
                if (edge && r >= 1.6) {
                    int roll = rnd.nextInt(100);
                    if (roll < 11) b = balls[rnd.nextInt(balls.length)];
                    else if (roll < 18) b = lights[rnd.nextInt(lights.length)];
                }
                decorate(cx + dx, y, cz + dz, b);
            }
        }
        // the tip; the star and the presents are models (spawnEntities)
        decorate(cx, base + 19, cz, "spruce_leaves[persistent=true]");
    }

    /** Little parcels around the foot of a tree. */
    private void presents(int cx, int cz, int base) {
        String[][] kinds = {{"red_concrete", "white_carpet"}, {"lime_concrete", "red_carpet"}, {"white_concrete", "red_carpet"},
                {"blue_concrete", "yellow_carpet"}, {"yellow_concrete", "red_carpet"}, {"purple_concrete", "lime_carpet"}};
        int[] angles = {10, 70, 130, 190, 250, 310};
        for (int i = 0; i < angles.length; i++) {
            double a = Math.toRadians(angles[i]);
            int x = cx + (int) Math.round(Math.cos(a) * 2), z = cz + (int) Math.round(Math.sin(a) * 2);
            if (!free(x, base, z) || !free(x, base + 1, z) || !w().getBlockAt(x, base - 1, z).getType().isSolid()) continue;
            String[] k = kinds[i % kinds.length];
            put(x, base, z, k[0]);
            put(x, base + 1, z, k[1]);
        }
    }

    private void snowman(int x, int z, int faceX) {
        World w = w();
        int y = w.getHighestBlockYAt(x, z, HeightMap.MOTION_BLOCKING_NO_LEAVES);
        if (y < Y - 3 || y > Y + 4) return;
        put(x, y + 1, z, "snow_block");
        put(x, y + 2, z, "snow_block");
        put(x, y + 3, z, "carved_pumpkin[facing=" + (faceX > 0 ? "east" : "west") + "]");
    }

    // ---------------------------------------------------------------- lights, greeting, snowfall

    private static final Color[] BULB = {Color.fromRGB(0xFF2A2A), Color.fromRGB(0x2EE05A), Color.fromRGB(0xFFD23F), Color.fromRGB(0x3A86FF), Color.fromRGB(0xFF6AD5)};
    private static final Material[] BULB_BLOCK = {Material.RED_STAINED_GLASS, Material.LIME_STAINED_GLASS, Material.YELLOW_STAINED_GLASS,
            Material.LIGHT_BLUE_STAINED_GLASS, Material.MAGENTA_STAINED_GLASS};

    private void spawnEntities() {
        removeEntities();
        World w = w();
        if (Hub.on()) {
            hubModels();
            greeting(Hub.loc(w, 0.5, Y + 16.9, HubPlaza.GATE_Z + 3.1, 0f), Display.Billboard.FIXED, 5f);
            return;
        }
        // the lamp posts around the plaza, as LobbyBuilder places them
        List<int[]> lamps = new ArrayList<>();
        for (int k = 0; k < 8; k++) {
            double a = k * Math.PI / 4 + Math.PI / 8;
            int x = (int) Math.round(Math.cos(a) * 10), z = (int) Math.round(Math.sin(a) * 10);
            if (z < -8 && Math.abs(x) < 8) continue;
            lamps.add(new int[]{x, z});
        }
        // a sagging string of bulbs from each lamp to the next one
        for (int i = 0; i < lamps.size(); i++) {
            int[] a = lamps.get(i), b = lamps.get((i + 1) % lamps.size());
            double len = Math.hypot(b[0] - a[0], b[1] - a[1]);
            if (len > 12) continue;
            int n = (int) (len / 0.7);
            for (int s = 1; s < n; s++) {
                double f = s / (double) n;
                double x = a[0] + 0.5 + (b[0] - a[0]) * f, z = a[1] + 0.5 + (b[1] - a[1]) * f;
                double y = Y + 4.3 - Math.sin(f * Math.PI) * 0.9;
                int c = (s + i) % BULB_BLOCK.length;
                bulbs.add(w.spawn(new Location(w, x, y, z), BlockDisplay.class, d -> {
                    d.setBlock(BULB_BLOCK[c].createBlockData());
                    d.setTransformation(new Transformation(new Vector3f(-0.11f, -0.11f, -0.11f), new AxisAngle4f(), new Vector3f(0.22f, 0.22f, 0.22f), new AxisAngle4f()));
                    d.setBrightness(new Display.Brightness(15, 15));
                    d.setGlowing(false);
                    d.setPersistent(false);
                    d.addScoreboardTag(TAG);
                }));
            }
        }
        models();
        // the greeting above the RLGMNG.eu title over the logo board
        greeting(new Location(w, 0.5, LobbyBuilder.Y + 13.6, LobbyBuilder.BOARD_Z - 0.6), Display.Billboard.FIXED, 1.8f);
    }

    /** One sign per language; each player sees the one in theirs. */
    private void greeting(Location at, Display.Billboard billboard, float scale) {
        for (Lang.Language l : Lang.Language.values()) {
            TextDisplay td = greeting(at, billboard, scale, Lang.t(l, "xmas.greeting"));
            plugin.lobby().addLangHolo(l, td);
        }
        for (org.bukkit.entity.Player p : org.bukkit.Bukkit.getOnlinePlayers()) plugin.lobby().applyHolograms(p);
    }

    private TextDisplay greeting(Location at, Display.Billboard billboard, float scale, String text) {
        return at.getWorld().spawn(at, TextDisplay.class, t -> {
            t.text(Text.mm("<gradient:#ff2a2a:#ffb400:#1fae45><bold>" + text + "</bold></gradient>"));
            t.setVisibleByDefault(false);
            t.setBillboard(billboard);
            t.setRotation(0, 0);
            t.setBackgroundColor(Color.fromARGB(0, 0, 0, 0));
            t.setShadowed(true);
            t.setTransformation(new Transformation(new Vector3f(), new AxisAngle4f(), new Vector3f(scale, scale, scale), new AxisAngle4f()));
            t.setViewRange(2f);
            t.setPersistent(false);
            t.addScoreboardTag(TAG);
        });
    }

    // ---------------------------------------------------------------- Christmas models

    /** Top of the ground at (x, z): a snow layer counts as part of the ground. */
    private double groundTop(int x, int z) {
        World w = w();
        int g = w.getHighestBlockYAt(x, z, HeightMap.MOTION_BLOCKING_NO_LEAVES);
        return w.getBlockAt(x, g, z).getType() == Material.SNOW ? g + 0.125 : g + 1;
    }

    private void model(String id, double x, double groundTop, double z, float facing, float scale, boolean bright) {
        org.bukkit.inventory.ItemStack it = new org.bukkit.inventory.ItemStack(Material.PAPER);
        var meta = it.getItemMeta();
        meta.setItemModel(new org.bukkit.NamespacedKey("rlgmng", id));
        it.setItemMeta(meta);
        World w = w();
        // item displays draw item models turned 180 degrees, so +180 keeps the model's front (south) on the facing
        w.spawn(new Location(w, x, groundTop + 0.5 * scale, z, facing + 180f, 0f), org.bukkit.entity.ItemDisplay.class, d -> {
            d.setItemStack(it);
            d.setItemDisplayTransform(org.bukkit.entity.ItemDisplay.ItemDisplayTransform.NONE);
            d.setTransformation(new Transformation(new Vector3f(), new AxisAngle4f(), new Vector3f(scale, scale, scale), new AxisAngle4f()));
            if (bright) d.setBrightness(new Display.Brightness(15, 15));
            d.setPersistent(false);
            d.addScoreboardTag(TAG);
            d.setViewRange(1.6f);
        });
    }

    /** Yaw that looks along (fx, fz). */
    private static float yaw(double fx, double fz) {
        return (float) Math.toDegrees(Math.atan2(-fx, fz));
    }

    /** On the plaza: the trees' stars and presents, more presents and a reindeer round the Mystery Crate, snowmen by the stages, candy canes by the hall. */
    private void hubModels() {
        String[] colours = {"red", "green", "blue", "gold"};
        Random r = new Random(25);
        double cx = LobbyBuilder.CRATE[0] + 0.5, cz = LobbyBuilder.CRATE[1] + 0.5;
        for (int i = 0; i < 5; i++) {
            double a = Math.toRadians(200 + i * 40);
            double x = cx + Math.cos(a) * 2.4, z = cz + Math.sin(a) * 2.4;
            model("xmas_present_" + colours[i % colours.length], x, Y + 1, z, r.nextInt(360), 0.8f + r.nextFloat() * 0.3f, false);
        }
        model("xmas_reindeer", cx + 0.2, Y + 1, cz + 3.4, yaw(1, 0), 1.3f, false);
        for (int s : new int[]{-1, 1}) {
            model("xmas_snowman", Hub.HX + 0.5 + s * 17, Y + 1, Hub.HZ - 5.5, yaw(-s, 1.4), 1.8f, false);
            model("xmas_candycane", Hub.HX + 0.5 + s * 5, Y + 1, Hub.HZ + HubPlaza.HALL_Z - 5.5, s < 0 ? 180f : 0f, 1.6f, false);
            int tx = Hub.HX + s * TREE_X, tz = Hub.HZ + TREE_Z;
            model("xmas_star", tx + 0.5, Y + 1 + 19.6, tz + 0.5, 0f, 1.6f, true);
            for (int i = 0; i < 6; i++) {
                double a = Math.toRadians(20 + i * 60 + r.nextInt(20));
                model("xmas_present_" + colours[(i + (s > 0 ? 1 : 0)) % colours.length], tx + 0.5 + Math.cos(a) * 2.1, Y + 1, tz + 0.5 + Math.sin(a) * 2.1, r.nextInt(360), 0.7f + r.nextFloat() * 0.35f, false);
            }
        }
    }

    private void models() {
        World w = w();
        String[] colours = {"red", "green", "blue", "gold"};
        Random r = new Random(24);
        for (int cx : new int[]{-12, 12}) {
            int cz = -12;
            // the bottom of the trunk (tree() builds it from base to base + 18)
            int base = Y + 1;
            for (int y = Y - 6; y <= Y + 8; y++) if (w.getBlockAt(cx, y, cz).getType() == Material.SPRUCE_LOG) { base = y; break; }
            model("xmas_star", cx + 0.5, base + 19.6, cz + 0.5, 0f, 1.6f, true);
            // presents round the foot, under the lowest branches
            int[] angles = {20, 80, 140, 200, 260, 320};
            for (int i = 0; i < angles.length; i++) {
                double a = Math.toRadians(angles[i] + r.nextInt(20));
                double x = cx + 0.5 + Math.cos(a) * 2.1, z = cz + 0.5 + Math.sin(a) * 2.1;
                float s = 0.7f + r.nextFloat() * 0.35f;
                model("xmas_present_" + colours[(i + (cx > 0 ? 1 : 0)) % colours.length], x, base, z, r.nextInt(360), s, false);
            }
            // two candy canes in front and a reindeer on the outer side
            model("xmas_candycane", cx + 0.5 - 2.6, groundTop(cx - 3, cz + 3), cz + 3.5, 0f, 1.3f, false);
            model("xmas_candycane", cx + 0.5 + 2.6, groundTop(cx + 3, cz + 3), cz + 3.5, 180f, 1.3f, false);
            int side = cx > 0 ? 1 : -1;
            model("xmas_reindeer", cx + 0.5 + side * 3.6, groundTop(cx + side * 4, cz), cz + 0.5, yaw(0, 1), 1.3f, false);
        }
        // the snowmen look towards the middle of the plaza
        for (int[] s : new int[][]{{12, 4}, {-12, 4}})
            model("xmas_snowman", s[0] + 0.5, groundTop(s[0], s[1]), s[1] + 0.5, yaw(-s[0], -s[1]), 1.6f, false);
    }

    private void removeEntities() {
        for (Entity e : w().getEntities()) if (e.getScoreboardTags().contains(TAG)) e.remove();
        bulbs.clear();
    }

    private int tick;

    /** The bulbs chase each other: every half second each one moves to the next colour. */
    private void blink() {
        tick++;
        for (int i = 0; i < bulbs.size(); i++) {
            BlockDisplay d = bulbs.get(i);
            if (!d.isValid()) continue;
            d.setBlock(BULB_BLOCK[(i + tick) % BULB_BLOCK.length].createBlockData());
        }
    }

    /** Gentle snow around everyone on the spawn (only they see their own flakes, so it stays light). */
    private void snowfall() {
        World w = w();
        ThreadLocalRandom r = ThreadLocalRandom.current();
        for (Player p : w.getPlayers()) {
            if (plugin.gameLobby().inside(p.getLocation())) continue;
            Location l = p.getLocation();
            for (int i = 0; i < 5; i++) {
                Location at = l.clone().add(r.nextDouble(-12, 12), r.nextDouble(4, 11), r.nextDouble(-12, 12));
                p.spawnParticle(Particle.SNOWFLAKE, at, 0, r.nextDouble(-0.02, 0.02), -0.06, r.nextDouble(-0.02, 0.02), 1);
            }
        }
    }

    /** For a clean shutdown (blocks stay; entities are not saved anyway). */
    public void stop() {
        if (snow != null) snow.cancel();
        if (blink != null) blink.cancel();
    }
}
