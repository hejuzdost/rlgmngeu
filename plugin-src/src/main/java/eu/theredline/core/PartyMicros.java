package eu.theredline.core;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.Arrow;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Display;
import org.bukkit.entity.FishHook;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.ProjectileHitEvent;
import org.bukkit.event.player.PlayerFishEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.LeatherArmorMeta;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.joml.AxisAngle4f;
import org.joml.Vector3f;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;

/**
 * The second set of Party Games microgames (see {@link PartyGames} for the round, the scoring and the arena): rising
 * lava, a spinning bar, lines of fire, thin ice, a road to cross, walls with holes, boxing, the flag, the hunter, a
 * blind fight, painting the floor, an egg hunt, fishing, flying through hoops, a picture to remember and a block to find.
 */
final class PartyMicros {
    private static final int Y = PartyGames.Y;
    private static final String[] DYES = {"red", "blue", "lime", "yellow", "purple", "orange", "cyan", "pink", "black", "brown", "green", "light_blue", "magenta", "gray", "light_gray", "white"};
    private static final Color[] DYE_COLORS = {Color.RED, Color.BLUE, Color.LIME, Color.YELLOW, Color.PURPLE, Color.ORANGE, Color.fromRGB(0x169C9C), Color.fromRGB(0xF38BAA), Color.BLACK, Color.fromRGB(0x835432), Color.GREEN, Color.fromRGB(0x3AB3DA), Color.FUCHSIA, Color.GRAY, Color.SILVER, Color.WHITE};
    /** Blocks to find: chosen so that many look alike. */
    private static final Material[] FIND = {
            Material.OAK_PLANKS, Material.BIRCH_PLANKS, Material.SPRUCE_PLANKS, Material.JUNGLE_PLANKS, Material.ACACIA_PLANKS, Material.DARK_OAK_PLANKS, Material.CHERRY_PLANKS, Material.MANGROVE_PLANKS,
            Material.STONE, Material.COBBLESTONE, Material.ANDESITE, Material.DIORITE, Material.GRANITE, Material.TUFF, Material.DEEPSLATE, Material.STONE_BRICKS,
            Material.SAND, Material.SANDSTONE, Material.RED_SAND, Material.GRAVEL, Material.DIRT, Material.COARSE_DIRT, Material.CLAY,
            Material.GOLD_BLOCK, Material.IRON_BLOCK, Material.DIAMOND_BLOCK, Material.EMERALD_BLOCK, Material.LAPIS_BLOCK, Material.REDSTONE_BLOCK, Material.COPPER_BLOCK,
            Material.RED_WOOL, Material.RED_CONCRETE, Material.RED_TERRACOTTA, Material.WHITE_WOOL, Material.WHITE_CONCRETE, Material.SNOW_BLOCK, Material.BLUE_WOOL, Material.BLUE_CONCRETE, Material.PRISMARINE, Material.PURPUR_BLOCK};

    private final PartyGames g;
    private final Random rnd;
    private final List<Display> displays = new ArrayList<>();
    /** Blocks that go when the clock reaches their value (packed x/y/z). */
    private final Map<Long, Integer> crumbling = new HashMap<>();

    // the state of whichever game is on
    private int lavaY, lavaWait, spawnWait, waves, stage, step, stepTicks;
    private double swingAngle, swingSpeed;
    private final Map<UUID, Integer> cooldown = new HashMap<>(), hits = new HashMap<>(), still = new HashMap<>(), launched = new HashMap<>();
    private final Map<UUID, Long> lastBlock = new HashMap<>();
    private final Map<UUID, Set<Integer>> passed = new HashMap<>();
    private final Map<UUID, Boolean> eastward = new HashMap<>();
    private final Map<UUID, Integer> colourOf = new HashMap<>();
    private final Map<Long, UUID> owner = new HashMap<>();
    private final List<FireLine> lines = new ArrayList<>();
    private final List<Car> cars = new ArrayList<>();
    private final List<Hoop> hoops = new ArrayList<>();
    private UUID holder, hunter;
    private int immuneUntil, hunterSince;
    // the moving wall
    private boolean wallOn, wallAlongX;
    private int wallDir, wallPos, wallEvery, wallWait;
    private final Set<Integer> wallHoles = new HashSet<>();
    // the picture: the right one, the six cards and which is right
    private int[][] picture;
    private final List<int[][]> cards = new ArrayList<>();
    private int rightCard, side;
    private static final int[][] CARD_AT = {{-8, -4}, {0, -4}, {8, -4}, {-8, 5}, {0, 5}, {8, 5}};
    // the block to find
    private final Material[][] tiles = new Material[6][6];
    private Material target;
    private int reached;
    private final Set<UUID> reachedBy = new HashSet<>();
    private ItemDisplay shown;

    private record FireLine(boolean alongX, int dir, int gap, int width, int every, int[] pos) {}
    private record Car(BlockDisplay body, BlockDisplay roof, double x, double speed, double[] z) {}
    private record Hoop(int x, int y, int z, int value, List<Block> blocks) {}

    PartyMicros(PartyGames g, Random rnd) {
        this.g = g;
        this.rnd = rnd;
    }

    private World w() { return g.world(); }
    private List<Player> in() { return g.onlineIn(); }
    private int ticks() { return g.ticks; }
    private int elapsed() { return g.micro.seconds * 20 - g.ticks; }
    private static long key(int x, int y, int z) { return ((long) (x + 64) << 20) | ((long) y << 8) | (z + 64); }
    private Block fromKey(long k) { return w().getBlockAt((int) (k >> 20) - 64, (int) ((k >> 8) & 0xFFF), (int) (k & 0xFF) - 64); }
    private static long key(Block b) { return key(b.getX(), b.getY(), b.getZ()); }
    private Block under(Player p) { return p.getLocation().clone().subtract(0, 0.2, 0).getBlock(); }

    /** Everything from the last microgame goes. */
    void reset() {
        removeDisplays();
        crumbling.clear();
        cooldown.clear();
        hits.clear();
        still.clear();
        launched.clear();
        lastBlock.clear();
        passed.clear();
        eastward.clear();
        colourOf.clear();
        owner.clear();
        lines.clear();
        cars.clear();
        hoops.clear();
        cards.clear();
        reachedBy.clear();
        picture = null;
        holder = null;
        hunter = null;
        wallOn = false;
        target = null;
        shown = null;
        immuneUntil = hunterSince = waves = stage = step = stepTicks = spawnWait = reached = 0;
        lavaY = Y;
        lavaWait = 60;
        swingAngle = 0;
        swingSpeed = 2.5;
    }

    /** The microgame is over: what moves goes away. */
    void end() {
        removeDisplays();
        for (Player p : g.onlinePlaying()) {
            p.setFireTicks(0);
            if (g.micro == PartyGames.Micro.ELYTRA) p.setGliding(false);
        }
    }

    private void removeDisplays() {
        displays.forEach(Display::remove);
        displays.clear();
    }

    /** A barrier ring (half size h) from y1 to y2. */
    private void ring(int h, int y1, int y2) {
        for (int a = -h; a <= h; a++) for (int y = y1; y <= y2; y++) for (int b : new int[]{-h, h}) {
            g.put(a, y, b, "barrier");
            g.put(b, y, a, "barrier");
        }
    }

    // ---------------------------------------------------------------- building

    void build(PartyGames.Micro m) {
        switch (m) {
            case LAVA -> buildLava();
            case SWING -> {
                for (int x = -11; x <= 11; x++) for (int z = -11; z <= 11; z++) {
                    double d = Math.hypot(x, z);
                    if (d <= 11.4) g.put(x, Y, z, d > 10.4 ? "red_concrete" : ((int) d) % 2 == 0 ? "white_concrete" : "light_gray_concrete");
                }
                g.put(0, Y + 1, 0, "iron_block");
                g.put(0, Y + 2, 0, "iron_block");
            }
            case FIRE -> g.floor(12, "netherrack", "red_nether_bricks");
            case THINICE -> g.floor(12, "packed_ice", "blue_concrete");
            case ROAD -> buildRoad();
            case WAVE -> {
                for (int x = -13; x <= 13; x++) for (int z = -13; z <= 13; z++) g.put(x, Y, z, ((x + z) & 1) == 0 ? "smooth_quartz" : "white_concrete");
            }
            case BOXING -> {
                for (int x = -9; x <= 9; x++) for (int z = -9; z <= 9; z++) {
                    int d = Math.max(Math.abs(x), Math.abs(z));
                    g.put(x, Y, z, d == 9 ? "red_concrete" : d == 8 ? "white_concrete" : "light_blue_concrete");
                }
                int c = 0;
                for (int[] corner : new int[][]{{-9, -9}, {9, -9}, {9, 9}, {-9, 9}}) {
                    String post = c++ % 2 == 0 ? "red_concrete" : "blue_concrete";
                    g.put(corner[0], Y + 1, corner[1], post);
                    g.put(corner[0], Y + 2, corner[1], post);
                }
            }
            case FLAG -> {
                g.floor(13, "stone_bricks", "polished_andesite");
                for (int[] c : new int[][]{{-7, -7}, {7, -7}, {-7, 7}, {7, 7}, {0, -9}, {0, 9}, {-9, 0}, {9, 0}, {-4, -3}, {4, 3}})
                    for (int dx = 0; dx <= 1; dx++) for (int dz = 0; dz <= 1; dz++) for (int y = Y + 1; y <= Y + 3; y++) g.put(c[0] + dx, y, c[1] + dz, "cracked_stone_bricks");
                g.put(0, Y + 1, 0, "red_banner");
            }
            case HUNTER -> {
                g.floor(13, "coarse_dirt", "spruce_planks");
                // short walls to hide behind, none closer than a few steps to another
                for (int i = 0; i < 18; i++) {
                    int x = (i % 6) * 4 - 10 + rnd.nextInt(2), z = (i / 6) * 8 - 8 + rnd.nextInt(3);
                    boolean along = rnd.nextBoolean();
                    for (int k = -1; k <= 1; k++) for (int y = Y + 1; y <= Y + 3; y++)
                        g.put(x + (along ? k : 0), y, z + (along ? 0 : k), y == Y + 3 ? "oak_leaves[persistent=true]" : "spruce_log");
                }
            }
            case BLIND -> {
                g.floor(10, "black_concrete", "gray_concrete");
                for (int i = 0; i < 6; i++) g.put(rnd.nextInt(15) - 7, Y + 1, rnd.nextInt(15) - 7, "gray_concrete");
            }
            case PAINT -> g.floor(12, "smooth_quartz", "white_concrete");
            case EGGS -> buildGarden();
            case FISHING -> buildPond();
            case ELYTRA -> buildHoops();
            case MEMORY -> {
                g.floor(12, "gray_concrete", "light_gray_concrete");
                for (int x = -6; x <= 5; x++) for (int y = Y + 3; y <= Y + 14; y++) g.put(x, y, -13, "black_concrete");
            }
            case BLOCKS -> {
                g.floor(12, "white_concrete", "light_gray_concrete");
                paintTiles();
            }
            default -> {}
        }
    }

    /** Two spirals of platforms up a shaft: one step up and one small jump across each, the same column never closer than 4 up. */
    private void buildLava() {
        g.floor(11, "blackstone", "polished_blackstone_bricks");
        ring(11, Y + 9, Y + 30);
        int[][] columns = {{6, 0}, {4, 4}, {0, 6}, {-4, 4}, {-6, 0}, {-4, -4}, {0, -6}, {4, -4}};
        for (int s = 0; s < 2; s++) for (int k = 0; k <= 25; k++) {
            int[] c = columns[(k + s * 4) % 8];
            String block = k < 8 ? "stone_bricks" : k < 16 ? "mossy_stone_bricks" : "cracked_stone_bricks";
            for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) g.put(c[0] + dx, Y + 1 + k, c[1] + dz, k == 25 ? "gold_block" : block);
        }
    }

    /** Tunnels at both ends, ten lanes in two halves, grass at the start, in the middle and at the far side. */
    private void buildRoad() {
        for (int x = -20; x <= 20; x++) for (int z = -20; z <= 20; z++) {
            if (Math.abs(z) >= 15) {
                for (int y = Y; y <= Y + 4; y++) g.put(x, y, z, y == Y + 4 ? "smooth_stone" : "stone_bricks");
                if (Math.abs(z) == 15 && laneAt(x) >= 0) {
                    g.put(x, Y + 1, z, "black_concrete");
                    g.put(x, Y + 2, z, "black_concrete");
                }
                continue;
            }
            int lane = laneAt(x);
            g.put(x, Y, z, lane < 0 ? "lime_concrete" : lane % 2 == 0 ? "gray_concrete" : "black_concrete");
        }
        // the ends of the lanes and the ends of the arena
        for (int z = -15; z <= 15; z++) for (int y = Y + 1; y <= Y + 8; y++) {
            g.put(-21, y, z, "barrier");
            g.put(21, y, z, "barrier");
        }
        for (int x = -21; x <= 21; x++) for (int y = Y + 5; y <= Y + 8; y++) {
            g.put(x, y, -15, "barrier");
            g.put(x, y, 15, "barrier");
        }
    }

    /** Lane number at this x, -1 on grass. */
    private static int laneAt(int x) {
        if (x >= -16 && x <= -2) return (x + 16) / 3;
        if (x >= 2 && x <= 16) return 5 + (x - 2) / 3;
        return -1;
    }

    private void buildGarden() {
        g.floor(12, "grass_block", "oak_fence");
        String[] flowers = {"poppy", "dandelion", "cornflower", "oxeye_daisy", "allium", "azure_bluet", "short_grass", "short_grass", "short_grass"};
        for (int i = 0; i < 90; i++) g.put(rnd.nextInt(23) - 11, Y + 1, rnd.nextInt(23) - 11, flowers[rnd.nextInt(flowers.length)]);
        for (int i = 0; i < 24; i++) {
            int x = rnd.nextInt(21) - 10, z = rnd.nextInt(21) - 10, tall = rnd.nextInt(3) == 0 ? 2 : 1;
            for (int dx = 0; dx <= 1; dx++) for (int dz = 0; dz <= 1; dz++) for (int y = Y + 1; y <= Y + tall; y++)
                g.put(x + dx, y, z + dz, (i % 2 == 0 ? "oak_leaves" : "azalea_leaves") + "[persistent=true]");
        }
        for (int i = 0; i < 4; i++) {
            int x = rnd.nextBoolean() ? 6 + rnd.nextInt(4) : -6 - rnd.nextInt(4), z = rnd.nextBoolean() ? 6 + rnd.nextInt(4) : -6 - rnd.nextInt(4);
            for (int y = Y + 1; y <= Y + 3; y++) g.put(x, y, z, "oak_log");
            for (int dx = -2; dx <= 2; dx++) for (int dz = -2; dz <= 2; dz++) for (int y = Y + 4; y <= Y + 5; y++)
                if (Math.abs(dx) + Math.abs(dz) < 4) g.put(x + dx, y, z + dz, "flowering_azalea_leaves[persistent=true]");
        }
    }

    private void buildPond() {
        g.floor(14, "sand", "spruce_fence");
        for (int x = -8; x <= 8; x++) for (int z = -8; z <= 8; z++) {
            if (Math.hypot(x, z) > 8.4) continue;
            for (int y = Y - 2; y <= Y; y++) g.put(x, y, z, "water");
            g.put(x, Y - 3, z, "sand");
            if (rnd.nextInt(14) == 0) g.put(x, Y + 1, z, "lily_pad");
        }
    }

    /** Hoops on a spiral going down round the arena; every third is a smaller gold one. */
    private void buildHoops() {
        for (int x = -21; x <= 21; x++) for (int z = -21; z <= 21; z++) g.put(x, Y, z, ((x + 64) / 4 + (z + 64) / 4) % 2 == 0 ? "white_wool" : "light_blue_wool");
        for (int x = -2; x <= 2; x++) for (int z = -2; z <= 2; z++) g.put(x, Y + 26, z, "white_stained_glass");
        for (int y = Y + 1; y < Y + 26; y++) g.put(0, y, 0, "quartz_pillar");
        for (int i = 0; i < 12; i++) {
            double a = Math.toRadians(i * 30);
            int cx = (int) Math.round(Math.cos(a) * 15), cz = (int) Math.round(Math.sin(a) * 15), cy = Y + 23 - (i * 18) / 11;
            boolean gold = i % 3 == 2;
            int radius = gold ? 2 : 3;
            List<Block> blocks = new ArrayList<>();
            for (int d = 0; d < 360; d += 12) {
                double t = Math.toRadians(d), out = Math.cos(t) * radius;
                Block b = w().getBlockAt((int) Math.round(cx + Math.cos(a) * out), (int) Math.round(cy + Math.sin(t) * radius), (int) Math.round(cz + Math.sin(a) * out));
                if (!blocks.contains(b)) {
                    b.setType(gold ? Material.GOLD_BLOCK : Material.LIME_CONCRETE, false);
                    blocks.add(b);
                }
            }
            hoops.add(new Hoop(cx, cy, cz, gold ? 3 : 1, blocks));
        }
    }

    /** Six rows of six 4x4 tiles out of a dozen or so look-alike blocks. */
    private void paintTiles() {
        List<Material> all = new ArrayList<>(List.of(FIND));
        Collections.shuffle(all, rnd);
        List<Material> few = all.subList(0, 14);
        for (int tx = 0; tx < 6; tx++) for (int tz = 0; tz < 6; tz++) {
            Material m = few.get(rnd.nextInt(few.size()));
            tiles[tx][tz] = m;
            for (int dx = 0; dx < 4; dx++) for (int dz = 0; dz < 4; dz++) {
                int x = -11 + tx * 4 + dx, z = -11 + tz * 4 + dz;
                if (x <= 11 && z <= 11) w().getBlockAt(x, Y, z).setType(m, false);
            }
        }
    }

    // ---------------------------------------------------------------- where they stand, what they hold

    /** A special starting place, or null for the circle of {@link #radius()}. */
    Location spawn(int i, int n) {
        return switch (g.micro) {
            case ROAD -> new Location(w(), -18.5, Y + 1, -12.5 + (i * 3) % 25, -90, 0);
            case ELYTRA -> {
                double a = Math.PI * 2 * i / Math.max(1, n);
                yield new Location(w(), Math.cos(a) * 1.5 + 0.5, Y + 27, Math.sin(a) * 1.5 + 0.5, 0, 0);
            }
            // in a row, looking at the screen on the north wall
            case MEMORY -> new Location(w(), (i % 9) * 2 - 8 + 0.5, Y + 1, 9.5 + (i / 9), 180, 0);
            default -> null;
        };
    }

    /** How far from the middle the circle of starting places is; 0 when this isn't one of these games. */
    double radius() {
        return switch (g.micro) {
            case LAVA, FIRE, THINICE, PAINT, EGGS -> 9;
            case SWING, BLIND -> 7;
            case WAVE, BLOCKS -> 6;
            case BOXING -> 5;
            case FLAG, HUNTER -> 10;
            case FISHING -> 11;
            default -> 0;
        };
    }

    private static ItemStack dyed(Material m, Color c) {
        ItemStack it = new ItemStack(m);
        it.editMeta(meta -> {
            if (meta instanceof LeatherArmorMeta lm) lm.setColor(c);
            meta.setUnbreakable(true);
        });
        return it;
    }

    private void speed(Player p) {
        p.addPotionEffect(new PotionEffect(PotionEffectType.SPEED, 20 * 200, 0, false, false));
    }

    void kit(Player p) {
        var inv = p.getInventory();
        switch (g.micro) {
            case BOXING -> inv.setItem(0, PartyGames.named(Material.RED_WOOL, Lang.t(p, "pg.item.gloves")));
            case FLAG -> speed(p);
            case BLIND -> {
                // blind and invisible: only the coloured armour shows, and only up close (no name tags over the fog)
                p.addPotionEffect(new PotionEffect(PotionEffectType.BLINDNESS, 20 * 200, 0, false, false));
                p.addPotionEffect(new PotionEffect(PotionEffectType.INVISIBILITY, 20 * 200, 0, false, false));
                inv.setHelmet(dyed(Material.LEATHER_HELMET, Color.RED));
                inv.setChestplate(dyed(Material.LEATHER_CHESTPLATE, Color.RED));
                inv.setItem(0, PartyGames.named(Material.IRON_SWORD, Lang.t(p, "pg.item.sword")));
            }
            case PAINT -> {
                int c = colourOf.computeIfAbsent(p.getUniqueId(), u -> colourOf.size() % DYES.length);
                inv.setHelmet(dyed(Material.LEATHER_HELMET, DYE_COLORS[c]));
                inv.setChestplate(dyed(Material.LEATHER_CHESTPLATE, DYE_COLORS[c]));
            }
            case FISHING -> inv.setItem(0, PartyGames.named(Material.FISHING_ROD, Lang.t(p, "pg.item.rod")));
            case ELYTRA -> {
                inv.setChestplate(PartyGames.named(Material.ELYTRA, "<white>Elytra"));
                inv.setItem(0, new ItemStack(Material.FIREWORK_ROCKET, 2));
            }
            default -> {}
        }
    }

    // ---------------------------------------------------------------- the start

    void run() {
        switch (g.micro) {
            case SWING -> displays.add(bar(0));
            case ROAD -> startCars();
            case EGGS -> { for (int i = 0; i < 45; i++) egg(); }
            case PAINT -> spawnWait = 100;
            case FIRE -> spawnWait = 30;
            case WAVE -> wallWait = 30;
            case HUNTER -> newHunter(null);
            case ELYTRA -> { for (Player p : in()) launch(p); }
            case MEMORY -> newPicture();
            case BLOCKS -> newTarget();
            default -> {}
        }
    }

    private BlockDisplay bar(double yaw) {
        Location at = new Location(w(), 0.5, Y + 1.05, 0.5, (float) yaw, 0);
        return w().spawn(at, BlockDisplay.class, d -> {
            d.setBlock(Material.RED_CONCRETE.createBlockData());
            d.setTransformation(new Transformation(new Vector3f(-11.4f, 0, -0.25f), new AxisAngle4f(), new Vector3f(22.8f, 0.45f, 0.5f), new AxisAngle4f()));
            d.setBrightness(new Display.Brightness(15, 15));
            d.setTeleportDuration(1);
            d.setPersistent(false);
        });
    }

    private void startCars() {
        String[] paint = {"red", "blue", "yellow", "lime", "orange", "white", "purple", "cyan"};
        double[] centres = {-14.5, -11.5, -8.5, -5.5, -2.5, 3.5, 6.5, 9.5, 12.5, 15.5};
        for (int lane = 0; lane < centres.length; lane++) {
            double speed = (0.2 + rnd.nextDouble() * 0.22) * (lane % 2 == 0 ? 1 : -1);
            int n = rnd.nextInt(3) == 0 ? 3 : 2;
            double first = rnd.nextDouble() * 35;
            for (int i = 0; i < n; i++) {
                double[] z = {-17.5 + (first + i * 35.0 / n) % 35};
                Material colour = Material.valueOf(paint[rnd.nextInt(paint.length)].toUpperCase() + "_CONCRETE");
                BlockDisplay body = carPart(centres[lane], z[0], colour, new Vector3f(1.8f, 0.7f, 3.4f), 0.15f);
                BlockDisplay roof = carPart(centres[lane], z[0], Material.LIGHT_BLUE_STAINED_GLASS, new Vector3f(1.5f, 0.55f, 1.7f), 0.85f);
                displays.add(body);
                displays.add(roof);
                cars.add(new Car(body, roof, centres[lane], speed, z));
            }
        }
    }

    private BlockDisplay carPart(double x, double z, Material m, Vector3f size, float lift) {
        return w().spawn(new Location(w(), x, Y + 1, z), BlockDisplay.class, d -> {
            d.setBlock(m.createBlockData());
            d.setTransformation(new Transformation(new Vector3f(-size.x / 2, lift, -size.z / 2), new AxisAngle4f(), size, new AxisAngle4f()));
            d.setTeleportDuration(2);
            d.setPersistent(false);
        });
    }

    // ---------------------------------------------------------------- every tick

    void tick() {
        // the shared clock for what crumbles
        if (!crumbling.isEmpty()) for (var it = crumbling.entrySet().iterator(); it.hasNext(); ) {
            var en = it.next();
            if (ticks() > en.getValue()) continue;
            Block b = fromKey(en.getKey());
            if (!b.getType().isAir() && b.getType() != Material.LAVA) {
                w().spawnParticle(Particle.BLOCK, b.getLocation().add(0.5, 0.5, 0.5), 6, 0.3, 0.3, 0.3, b.getBlockData());
                b.setType(Material.AIR, false);
            }
            it.remove();
        }
        switch (g.micro) {
            case LAVA -> lavaTick();
            case SWING -> swingTick();
            case FIRE -> fireTick();
            case THINICE -> iceTick();
            case ROAD -> roadTick();
            case WAVE -> waveTick();
            case BOXING -> g.shrink(30, 4, 9, 3);
            case FLAG -> flagTick();
            case HUNTER -> hunterTick();
            case BLIND -> blindTick();
            case PAINT -> paintTick();
            case EGGS -> { if (ticks() % 15 == 0 && w().getEntitiesByClass(org.bukkit.entity.Item.class).size() < 50) egg(); }
            case ELYTRA -> elytraTick();
            case MEMORY -> memoryTick();
            case BLOCKS -> blocksTick();
            default -> {}
        }
    }

    private void lavaTick() {
        if (--lavaWait <= 0 && lavaY < Y + 30) {
            lavaY++;
            for (int x = -10; x <= 10; x++) for (int z = -10; z <= 10; z++) w().getBlockAt(x, lavaY, z).setType(Material.LAVA, false);
            lavaWait = Math.max(35, 70 - elapsed() / 30);
            for (Player p : g.onlinePlaying()) p.playSound(p.getLocation(), Sound.BLOCK_LAVA_POP, 0.8f, 0.8f);
        }
        Player top = null;
        for (Player p : in()) {
            Location l = p.getLocation();
            if (l.getY() < lavaY + 0.9) {
                w().spawnParticle(Particle.LAVA, l, 12, 0.3, 0.2, 0.3);
                g.out(p);
                continue;
            }
            // the gold on top is the goal: the first one standing on it wins
            if (top == null && under(p).getType() == Material.GOLD_BLOCK && ((org.bukkit.entity.Entity) p).isOnGround()) top = p;
        }
        if (top != null) {
            for (Player o : g.onlinePlaying()) {
                Lang.msg(o, "pg.lava.top", Disguise.shown(top));
                o.playSound(o.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 0.8f, 1.2f);
            }
            // the lowest go first, so whoever climbed higher ranks better
            List<Player> rest = new ArrayList<>(in());
            rest.remove(top);
            rest.sort(java.util.Comparator.comparingDouble(o -> o.getLocation().getY()));
            for (Player o : rest) g.out(o);
            return;
        }
        for (Player p : in()) {
            // a platform crumbles a little after someone stood on it
            Block b = under(p);
            if (b.getY() > Y && !b.getType().isAir() && b.getType() != Material.GOLD_BLOCK && !crumbling.containsKey(key(b))) crumbling.put(key(b), ticks() - 50);
        }
    }

    private void swingTick() {
        int e = elapsed();
        if (e == 30 * 20) {
            displays.add(bar(swingAngle + 90));
            swingSpeed = Math.copySign(2.2, swingSpeed);
            for (Player p : g.onlinePlaying()) p.playSound(p.getLocation(), Sound.ENTITY_WITHER_SPAWN, 0.4f, 1.6f);
        } else if (e % 100 == 0 && e > 0) {
            swingSpeed = Math.copySign(Math.min(5.5, Math.abs(swingSpeed) + 0.45), swingSpeed);
        }
        // now and then it turns back, with a warning
        if (e % 260 == 240) for (Player p : g.onlinePlaying()) p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_BIT, 1f, 0.6f);
        if (e % 260 == 0 && e > 0) swingSpeed = -swingSpeed;
        swingAngle = (swingAngle + swingSpeed + 360) % 360;
        for (int i = 0; i < displays.size(); i++) {
            Location l = displays.get(i).getLocation();
            l.setYaw((float) (swingAngle + i * 90));
            displays.get(i).teleport(l);
        }
        for (Player p : in()) {
            Location l = p.getLocation();
            Integer last = cooldown.get(p.getUniqueId());
            if (l.getY() >= Y + 1.55 || l.getY() < Y + 0.5 || last != null && last - ticks() < 20) continue;
            double px = l.getX() - 0.5, pz = l.getZ() - 0.5;
            for (int i = 0; i < displays.size(); i++) {
                double a = Math.toRadians(swingAngle + i * 90), dx = Math.cos(a), dz = Math.sin(a);
                if (Math.abs(px * dz - pz * dx) >= 0.75) continue;
                // thrown the way the bar is going, and a bit outwards
                double along = px * dx + pz * dz, spin = Math.signum(swingSpeed) * (along >= 0 ? 1 : -1);
                Vector push = new Vector(-dz * spin, 0, dx * spin).multiply(1.1).add(new Vector(px, 0, pz).normalize().multiply(0.45)).setY(0.5);
                p.setVelocity(push);
                cooldown.put(p.getUniqueId(), ticks());
                p.playSound(l, Sound.ENTITY_PLAYER_ATTACK_KNOCKBACK, 1f, 0.8f);
                break;
            }
        }
    }

    private void fireTick() {
        int e = elapsed();
        if (--spawnWait <= 0) {
            newLine();
            if (e > 30 * 20) newLine();
            spawnWait = Math.max(22, 55 - e / 30);
        }
        for (var it = lines.iterator(); it.hasNext(); ) {
            FireLine line = it.next();
            if (ticks() % line.every != 0) continue;
            drawLine(line, "air");
            line.pos[0] += line.dir;
            if (Math.abs(line.pos[0]) > 11) {
                it.remove();
                continue;
            }
            drawLine(line, "fire");
        }
        for (Player p : in()) {
            Location l = p.getLocation();
            if (l.getY() >= Y + 1.7) continue;
            for (FireLine line : lines) {
                int at = line.alongX ? l.getBlockZ() : l.getBlockX(), along = line.alongX ? l.getBlockX() : l.getBlockZ();
                if (at != line.pos[0] || along >= line.gap && along < line.gap + line.width) continue;
                w().spawnParticle(Particle.FLAME, l.clone().add(0, 1, 0), 20, 0.3, 0.5, 0.3, 0.03);
                g.out(p);
                break;
            }
        }
    }

    private void newLine() {
        int width = elapsed() > 35 * 20 ? 2 : 3, every = elapsed() > 35 * 20 ? 3 : 4;
        int dir = rnd.nextBoolean() ? 1 : -1;
        lines.add(new FireLine(rnd.nextBoolean(), dir, rnd.nextInt(23 - width) - 11, width, every, new int[]{-dir * 12}));
    }

    /** A line runs from wall to wall at a fixed x or z, with a gap to go through. */
    private void drawLine(FireLine line, String block) {
        if (Math.abs(line.pos[0]) > 11) return;
        for (int a = -11; a <= 11; a++) {
            if (a >= line.gap && a < line.gap + line.width) continue;
            int x = line.alongX ? a : line.pos[0], z = line.alongX ? line.pos[0] : a;
            g.put(x, Y + 1, z, block);
        }
    }

    private void iceTick() {
        for (Player p : in()) {
            UUID u = p.getUniqueId();
            Block b = under(p);
            if (b.getType().isAir() || Math.abs(b.getX()) >= 12 || Math.abs(b.getZ()) >= 12) continue;
            long k = key(b);
            if (Long.valueOf(k).equals(lastBlock.get(u))) {
                // standing still wears it out too
                if (still.merge(u, 1, Integer::sum) >= 40) {
                    still.put(u, 0);
                    crack(b);
                }
                continue;
            }
            lastBlock.put(u, k);
            still.put(u, 0);
            crack(b);
        }
        // in the second half cracks open by themselves
        if (ticks() < g.micro.seconds * 10 && ticks() % 5 == 0) for (int i = 0; i < 2; i++) crack(w().getBlockAt(rnd.nextInt(23) - 11, Y, rnd.nextInt(23) - 11));
    }

    private void crack(Block b) {
        if (b.getType() == Material.PACKED_ICE) {
            b.setType(Material.LIGHT_BLUE_STAINED_GLASS, false);
            w().playSound(b.getLocation(), Sound.BLOCK_GLASS_HIT, 0.5f, 1.3f);
        } else if (b.getType() == Material.LIGHT_BLUE_STAINED_GLASS && !crumbling.containsKey(key(b))) {
            crumbling.put(key(b), ticks() - 6);
            w().playSound(b.getLocation(), Sound.BLOCK_GLASS_BREAK, 0.6f, 1.2f);
        }
    }

    private void roadTick() {
        double boost = 1 + elapsed() / (double) (g.micro.seconds * 20) * 0.4;
        boolean draw = ticks() % 2 == 0;
        for (Car c : cars) {
            c.z[0] += c.speed * boost;
            if (c.z[0] > 17.5) c.z[0] -= 35;
            if (c.z[0] < -17.5) c.z[0] += 35;
            if (draw) {
                Location at = new Location(w(), c.x, Y + 1, c.z[0]);
                c.body.teleport(at);
                c.roof.teleport(at);
            }
        }
        for (Player p : in()) {
            UUID u = p.getUniqueId();
            Location l = p.getLocation();
            boolean east = eastward.getOrDefault(u, true);
            // over the road: a point, and back again
            if (east ? l.getX() >= 17 : l.getX() <= -17) {
                eastward.put(u, !east);
                int s = g.score.merge(u, 1, Integer::sum);
                Sfx.play(p, Sfx.COIN, 0.8f, 1.5f);
                p.showTitle(Title.title(Component.empty(), Text.mm(Lang.t(p, "pg.road.safe", s)), Title.Times.times(Duration.ZERO, Duration.ofMillis(900), Duration.ofMillis(200))));
                continue;
            }
            if (l.getY() > Y + 2.5) continue;
            for (Car c : cars) {
                if (Math.abs(l.getX() - c.x) >= 1.2 || Math.abs(l.getZ() - c.z[0]) >= 2.1) continue;
                // back to the last grass on the way
                double safe = east ? (l.getX() > 0 ? 0.5 : -18.5) : (l.getX() < 0 ? 0.5 : 18.5);
                w().spawnParticle(Particle.CLOUD, l.clone().add(0, 1, 0), 10, 0.3, 0.4, 0.3, 0.05);
                w().playSound(l, Sound.ENTITY_PLAYER_ATTACK_KNOCKBACK, 1f, 0.7f);
                p.teleport(new Location(w(), safe, Y + 1, Math.max(-13.5, Math.min(13.5, l.getZ())), east ? -90 : 90, 0));
                p.sendActionBar(Text.mm(Lang.t(p, "pg.road.hit")));
                break;
            }
        }
    }

    private void waveTick() {
        if (!wallOn) {
            if (--wallWait > 0) return;
            wallAlongX = rnd.nextBoolean();
            wallDir = rnd.nextBoolean() ? 1 : -1;
            wallPos = -wallDir * 15;
            wallEvery = Math.max(2, 6 - waves / 2);
            wallHoles.clear();
            int holes = Math.max(1, 3 - waves / 3), width = Math.max(1, 3 - waves / 3);
            for (int h = 0; h < holes; h++) {
                int start = rnd.nextInt(25 - width) - 12;
                for (int a = 0; a < width; a++) wallHoles.add(start + a);
            }
            wallOn = true;
            drawWall(true);
            for (Player p : g.onlinePlaying()) p.playSound(p.getLocation(), Sound.BLOCK_PISTON_EXTEND, 0.8f, 0.6f);
            return;
        }
        if (ticks() % wallEvery != 0) return;
        drawWall(false);
        wallPos += wallDir;
        if (Math.abs(wallPos) > 15) {
            wallOn = false;
            waves++;
            wallWait = 25;
            return;
        }
        drawWall(true);
        for (Player p : in()) {
            Location l = p.getLocation();
            double c = wallAlongX ? l.getZ() : l.getX();
            if (c + 0.3 <= wallPos || c - 0.3 >= wallPos + 1 || l.getY() > Y + 3.9) continue;
            if (wallHoles.contains(wallAlongX ? l.getBlockX() : l.getBlockZ()) && l.getY() < Y + 1.5) continue;
            // the wall takes them along, in the end over the edge
            double pushed = wallDir > 0 ? wallPos + 1.31 : wallPos - 0.31;
            Location to = l.clone();
            if (wallAlongX) to.setZ(pushed);
            else to.setX(pushed);
            p.teleport(to);
        }
    }

    /** The wall spans the whole floor, three high; a hole is the two lower blocks. */
    private void drawWall(boolean on) {
        if (Math.abs(wallPos) > 15) return;
        String glass = waves % 2 == 0 ? "orange_stained_glass" : "magenta_stained_glass";
        for (int a = -15; a <= 15; a++) for (int y = Y + 1; y <= Y + 3; y++) {
            boolean hole = y < Y + 3 && wallHoles.contains(a);
            g.put(wallAlongX ? a : wallPos, y, wallAlongX ? wallPos : a, on && !hole ? glass : "air");
        }
    }

    private void giveFlag(Player p) {
        Player old = holder == null ? null : Bukkit.getPlayer(holder);
        if (old != null) {
            old.getInventory().setHelmet(null);
            old.setGlowing(false);
            speed(old);
        }
        holder = p.getUniqueId();
        immuneUntil = ticks() - 30;
        p.getInventory().setHelmet(new ItemStack(Material.RED_BANNER));
        p.setGlowing(true);
        p.removePotionEffect(PotionEffectType.SPEED);
        p.playSound(p.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 0.7f, 1.6f);
        for (Player o : g.onlinePlaying()) Lang.msg(o, "pg.flag.got", Disguise.shown(p));
    }

    private void flagTick() {
        Player h = holder == null ? null : Bukkit.getPlayer(holder);
        if (holder != null && (h == null || !g.in.contains(holder))) {
            // the holder left: the flag goes back on its stand
            holder = null;
            g.put(0, Y + 1, 0, "red_banner");
            h = null;
        }
        if (holder == null) {
            for (Player p : in()) if (p.getLocation().distanceSquared(new Location(w(), 0.5, Y + 1, 0.5)) < 2.5) {
                g.put(0, Y + 1, 0, "air");
                giveFlag(p);
                break;
            }
            return;
        }
        if (h == null) return;
        w().spawnParticle(Particle.DUST, h.getLocation().add(0, 2.2, 0), 3, 0.2, 0.2, 0.2, 0, new Particle.DustOptions(Color.RED, 1.3f));
        if (ticks() % 20 == 0) {
            int s = g.score.merge(holder, 1, Integer::sum);
            Sfx.play(h, Sfx.COIN, 0.3f, 1.7f);
            h.sendActionBar(Text.mm(Lang.t(h, "pg.flag.you", s)));
            for (Player p : in()) if (!p.equals(h)) p.sendActionBar(Text.mm(Lang.t(p, "pg.flag.holder", h.getName())));
        }
    }

    private void newHunter(Player next) {
        Player old = hunter == null ? null : Bukkit.getPlayer(hunter);
        if (next == null) {
            List<Player> all = new ArrayList<>(in());
            all.remove(old);
            if (all.isEmpty()) return;
            next = all.get(rnd.nextInt(all.size()));
        }
        if (old != null) {
            old.getInventory().clear();
            old.setGlowing(false);
            old.removePotionEffect(PotionEffectType.SPEED);
        }
        hunter = next.getUniqueId();
        hunterSince = ticks();
        ItemStack bow = PartyGames.named(Material.BOW, Lang.t(next, "pg.item.huntbow"));
        bow.editMeta(meta -> {
            meta.addEnchant(Enchantment.INFINITY, 1, true);
            meta.addEnchant(Enchantment.POWER, 3, true);
        });
        next.getInventory().setItem(0, bow);
        next.getInventory().setItem(9, new ItemStack(Material.ARROW));
        next.setGlowing(true);
        speed(next);
        next.showTitle(Title.title(Text.mm("<red><bold>" + Lang.t(next, "pg.hunter.title")), Text.mm(Lang.t(next, "pg.hunter.sub")), Title.Times.times(Duration.ZERO, Duration.ofMillis(1500), Duration.ofMillis(300))));
        next.playSound(next.getLocation(), Sound.ENTITY_WITHER_SHOOT, 0.6f, 1.4f);
    }

    private void hunterTick() {
        if (hunter == null || !g.in.contains(hunter)) {
            newHunter(null);
            return;
        }
        // nobody hit in 15 seconds: somebody else has a go
        if (hunterSince - ticks() >= 15 * 20) {
            for (Player p : g.onlinePlaying()) Lang.msg(p, "pg.hunter.time");
            newHunter(null);
        }
        // staying alive pays
        if (ticks() % 60 == 0) for (Player p : in()) if (!p.getUniqueId().equals(hunter)) {
            int s = g.score.merge(p.getUniqueId(), 1, Integer::sum);
            p.sendActionBar(Text.mm(Lang.t(p, "pg.diamonds.score", s)));
        }
    }

    private void blindTick() {
        int e = elapsed();
        // every 12 seconds everybody lights up for a moment
        if (e > 0 && e % 240 == 0) for (Player p : in()) {
            p.setGlowing(true);
            p.playSound(p.getLocation(), Sound.BLOCK_BEACON_ACTIVATE, 0.7f, 1.8f);
            p.sendActionBar(Text.mm(Lang.t(p, "pg.blind.sonar")));
        }
        if (e > 0 && e % 240 == 30) for (Player p : in()) p.setGlowing(false);
        if (ticks() % 40 == 0) for (Player p : in()) p.playSound(p.getLocation(), Sound.ENTITY_WARDEN_HEARTBEAT, 0.4f, 1f);
    }

    private void paintTick() {
        if (--spawnWait <= 0) {
            spawnWait = 140;
            g.drop(new Location(w(), rnd.nextInt(21) - 10 + 0.5, Y + 1.3, rnd.nextInt(21) - 10 + 0.5), Material.MAGENTA_DYE);
        }
        for (Player p : in()) {
            Location l = p.getLocation();
            if (l.getY() < Y + 3) paint(p, l.getBlockX(), l.getBlockZ(), 1);
            if (ticks() % 20 == 0) p.sendActionBar(Text.mm(Lang.t(p, "pg.paint.score", g.score.getOrDefault(p.getUniqueId(), 0))));
        }
    }

    private void paint(Player p, int cx, int cz, int r) {
        UUID u = p.getUniqueId();
        Integer c = colourOf.get(u);
        if (c == null) return;
        for (int x = cx - r; x <= cx + r; x++) for (int z = cz - r; z <= cz + r; z++) {
            if (Math.abs(x) >= 12 || Math.abs(z) >= 12) continue;
            UUID had = owner.put(key(x, Y, z), u);
            if (u.equals(had)) continue;
            if (had != null) g.score.merge(had, -1, Integer::sum);
            g.score.merge(u, 1, Integer::sum);
            g.put(x, Y, z, DYES[c] + "_concrete");
        }
    }

    private void egg() {
        int r = rnd.nextInt(100);
        Material m = r < 60 ? Material.EGG : r < 80 ? Material.BLUE_EGG : r < 85 ? Material.SNIFFER_EGG : Material.BROWN_EGG;
        int x = rnd.nextInt(23) - 11, z = rnd.nextInt(23) - 11;
        // on top of whatever grows there
        int y = Y + 1;
        while (y < Y + 7 && w().getBlockAt(x, y, z).getType().isSolid()) y++;
        g.drop(new Location(w(), x + 0.5, y + 0.2, z + 0.5), m);
    }

    /** Flying: launched into a glide along the spiral; a landing or leaving the arena starts the next flight. */
    private void launch(Player p) {
        UUID u = p.getUniqueId();
        double a = Math.toRadians(-25);
        Vector along = new Vector(-Math.sin(a), 0, Math.cos(a));
        Location at = new Location(w(), Math.cos(a) * 15 + 0.5, Y + 25, Math.sin(a) * 15 + 0.5, (float) Math.toDegrees(Math.atan2(-along.getX(), along.getZ())), 8);
        Set<Integer> done = passed.remove(u);
        if (done != null) for (int i : done) for (Block b : hoops.get(i).blocks) p.sendBlockChange(b.getLocation(), b.getBlockData());
        p.teleport(at);
        p.setFallDistance(0);
        p.setGliding(true);
        p.setVelocity(along.multiply(1.1).setY(-0.05));
        p.getInventory().setItem(0, new ItemStack(Material.FIREWORK_ROCKET, 2));
        launched.put(u, ticks());
    }

    private void elytraTick() {
        for (Player p : in()) {
            UUID u = p.getUniqueId();
            Location l = p.getLocation();
            boolean gone = Math.max(Math.abs(l.getX()), Math.abs(l.getZ())) > 23 || l.getY() > Y + 30;
            // a moment's grace after each launch, then not gliding means they've come down
            if (gone || launched.getOrDefault(u, 0) - ticks() > 10 && !p.isGliding()) {
                launch(p);
                continue;
            }
            for (int i = 0; i < hoops.size(); i++) {
                Hoop h = hoops.get(i);
                if (l.clone().add(0, 0.9, 0).distanceSquared(new Location(w(), h.x + 0.5, h.y + 0.5, h.z + 0.5)) > (h.value > 1 ? 4 : 7.5)) continue;
                if (!passed.computeIfAbsent(u, x -> new HashSet<>()).add(i)) continue;
                int s = g.score.merge(u, h.value, Integer::sum);
                p.playSound(l, Sound.BLOCK_NOTE_BLOCK_PLING, 1f, 1f + i * 0.08f);
                p.sendActionBar(Text.mm(Lang.t(p, "pg.animals.got", h.value, s)));
                // grey for this player: done on this flight
                for (Block b : h.blocks) p.sendBlockChange(b.getLocation(), Material.GRAY_CONCRETE.createBlockData());
            }
        }
    }

    // ---------------------------------------------------------------- the picture

    private static final String[] PIXELS = {"red", "yellow", "lime", "light_blue", "purple"};

    private int pictureSize() { return Math.min(5, 3 + stage / 2); }

    /** A new picture on the screen: step 0 show, 1 find it on the floor, 2 the rest falls away. */
    private void newPicture() {
        int n = pictureSize(), colours = Math.min(PIXELS.length, 3 + stage / 2);
        picture = new int[n][n];
        for (int[] row : picture) for (int i = 0; i < n; i++) row[i] = rnd.nextInt(colours);
        cards.clear();
        rightCard = rnd.nextInt(CARD_AT.length);
        for (int i = 0; i < CARD_AT.length; i++) {
            int[][] card = new int[n][];
            for (int r = 0; r < n; r++) card[r] = picture[r].clone();
            if (i != rightCard) {
                // one to three pixels differ; never the same as another card
                do {
                    for (int r = 0; r < n; r++) card[r] = picture[r].clone();
                    for (int c = 1 + rnd.nextInt(3); c > 0; c--) {
                        int a = rnd.nextInt(n), b = rnd.nextInt(n);
                        card[a][b] = (card[a][b] + 1 + rnd.nextInt(colours - 1)) % colours;
                    }
                } while (sameAsAny(card));
            }
            cards.add(card);
        }
        for (int x = -11; x <= 11; x++) for (int z = -11; z <= 11; z++) g.put(x, Y, z, "gray_concrete");
        for (int[] at : CARD_AT) for (int x = at[0] - 3; x <= at[0] + 3; x++) for (int z = at[1] - 3; z <= at[1] + 3; z++) g.put(x, Y, z, "white_concrete");
        side = n;
        drawScreen(true);
        step = 0;
        stepTicks = Math.max(50, 110 - stage * 10);
        for (Player p : g.onlinePlaying()) {
            p.showTitle(Title.title(Text.mm("<gold><bold>" + Lang.t(p, "pg.memory.show")), Component.empty(), Title.Times.times(Duration.ZERO, Duration.ofMillis(stepTicks * 50L), Duration.ofMillis(100))));
            p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_BELL, 1f, 1.5f);
        }
    }

    private boolean sameAsAny(int[][] card) {
        if (java.util.Arrays.deepEquals(card, picture)) return true;
        for (int[][] c : cards) if (java.util.Arrays.deepEquals(card, c)) return true;
        return false;
    }

    /** Two blocks a pixel, top of the picture = north on the floor cards. */
    private void drawScreen(boolean on) {
        for (int x = -6; x <= 5; x++) for (int y = Y + 3; y <= Y + 14; y++) g.put(x, y, -13, "black_concrete");
        if (!on) return;
        int left = -side, top = Y + 3 + side * 2 - 1;
        for (int r = 0; r < side; r++) for (int c = 0; c < side; c++) for (int dx = 0; dx < 2; dx++) for (int dy = 0; dy < 2; dy++)
            g.put(left + c * 2 + dx, top - r * 2 - dy, -13, PIXELS[picture[r][c]] + "_concrete");
    }

    private void memoryTick() {
        if (picture == null || --stepTicks > 0) return;
        switch (step) {
            case 0 -> {
                drawScreen(false);
                for (int i = 0; i < CARD_AT.length; i++) {
                    int x0 = CARD_AT[i][0] - side / 2, z0 = CARD_AT[i][1] - side / 2;
                    for (int r = 0; r < side; r++) for (int c = 0; c < side; c++) g.put(x0 + c, Y, z0 + r, PIXELS[cards.get(i)[r][c]] + "_concrete");
                }
                step = 1;
                stepTicks = Math.max(80, 130 - stage * 8);
                for (Player p : g.onlinePlaying()) {
                    p.showTitle(Title.title(Text.mm("<green><bold>" + Lang.t(p, "pg.memory.pick")), Component.empty(), Title.Times.times(Duration.ZERO, Duration.ofMillis(1500), Duration.ofMillis(200))));
                    p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_PLING, 1f, 1.2f);
                }
            }
            case 1 -> {
                int cx = CARD_AT[rightCard][0], cz = CARD_AT[rightCard][1];
                boolean anyone = false;
                for (Player p : in()) if (Math.abs(p.getLocation().getX() - cx - 0.5) <= 3.5 && Math.abs(p.getLocation().getZ() - cz - 0.5) <= 3.5) anyone = true;
                // show the right picture again, and only drop the floor if somebody got it
                drawScreen(true);
                if (anyone) {
                    for (int x = -11; x <= 11; x++) for (int z = -11; z <= 11; z++)
                        if (Math.abs(x - cx) > 3 || Math.abs(z - cz) > 3) g.put(x, Y, z, "air");
                    for (Player p : g.onlinePlaying()) p.playSound(p.getLocation(), Sound.BLOCK_GLASS_BREAK, 1f, 0.8f);
                } else {
                    for (Player p : g.onlinePlaying()) Lang.msg(p, "pg.memory.none");
                }
                step = 2;
                stepTicks = 50;
            }
            default -> {
                stage++;
                newPicture();
            }
        }
    }

    // ---------------------------------------------------------------- the block to find

    private void newTarget() {
        Material m = tiles[rnd.nextInt(6)][rnd.nextInt(6)];
        target = m;
        reached = 0;
        reachedBy.clear();
        step = 0;
        stepTicks = Math.max(45, 90 - stage * 7);
        Component name = Component.translatable(m.translationKey()).color(NamedTextColor.GOLD);
        for (Player p : g.onlinePlaying()) {
            p.showTitle(Title.title(name, Text.mm(Lang.t(p, "pg.blocks.find")), Title.Times.times(Duration.ZERO, Duration.ofMillis(stepTicks * 50L), Duration.ofMillis(100))));
            p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_BELL, 1f, 1.5f);
        }
        for (Player p : in()) for (int i = 0; i < 9; i++) p.getInventory().setItem(i, new ItemStack(m));
        if (shown == null) {
            shown = w().spawn(new Location(w(), 0.5, Y + 9, 0.5), ItemDisplay.class, d -> {
                d.setTransformation(new Transformation(new Vector3f(), new AxisAngle4f(), new Vector3f(6, 6, 6), new AxisAngle4f()));
                d.setBrightness(new Display.Brightness(15, 15));
                d.setTeleportDuration(1);
                d.setPersistent(false);
            });
            displays.add(shown);
        }
        shown.setItemStack(new ItemStack(m));
    }

    private void blocksTick() {
        if (target == null) return;
        if (shown != null) {
            Location l = shown.getLocation();
            l.setYaw(l.getYaw() + 5);
            shown.teleport(l);
        }
        if (step == 0) for (Player p : in()) {
            if (reachedBy.contains(p.getUniqueId()) || under(p).getType() != target) continue;
            reachedBy.add(p.getUniqueId());
            int value = Math.max(1, 3 - reached++);
            int s = g.score.merge(p.getUniqueId(), value, Integer::sum);
            Sfx.play(p, Sfx.COIN, 0.8f, 1f + value * 0.2f);
            p.sendActionBar(Text.mm(Lang.t(p, "pg.animals.got", value, s)));
        }
        if (--stepTicks > 0) return;
        if (step == 0) {
            // all but the right tiles go
            for (int x = -11; x <= 11; x++) for (int z = -11; z <= 11; z++) {
                Block b = w().getBlockAt(x, Y, z);
                if (b.getType() != target) b.setType(Material.AIR, false);
            }
            for (Player p : g.onlinePlaying()) p.playSound(p.getLocation(), Sound.BLOCK_GLASS_BREAK, 1f, 0.8f);
            step = 1;
            stepTicks = 30;
        } else {
            stage++;
            paintTiles();
            newTarget();
        }
    }

    // ---------------------------------------------------------------- what players do

    /** A fall below the arena that doesn't count as out. */
    boolean fall(Player p) {
        if (g.micro != PartyGames.Micro.BLOCKS) return g.micro == PartyGames.Micro.ELYTRA;
        // the floor is gone but for the right tiles: put them on the nearest one (no points for it), or they would
        // fall again and again until the next floor
        if (step == 1 && target != null) {
            Block best = null;
            double bestD = Double.MAX_VALUE;
            Location at = p.getLocation();
            for (int x = -11; x <= 11; x++) for (int z = -11; z <= 11; z++) {
                Block b = w().getBlockAt(x, Y, z);
                if (b.getType() != target) continue;
                double d = (x - at.getX()) * (x - at.getX()) + (z - at.getZ()) * (z - at.getZ());
                if (d < bestD) { bestD = d; best = b; }
            }
            if (best != null) {
                p.teleport(new Location(w(), best.getX() + 0.5, Y + 1.1, best.getZ() + 0.5, at.getYaw(), 0));
                p.setFallDistance(0);
                p.setVelocity(new org.bukkit.util.Vector(0, 0, 0));
                return true;
            }
        }
        double a = rnd.nextDouble() * Math.PI * 2;
        p.teleport(new Location(w(), Math.cos(a) * 6 + 0.5, Y + 4, Math.sin(a) * 6 + 0.5, p.getLocation().getYaw(), 0));
        p.setFallDistance(0);
        return true;
    }

    /** A punch between two players still in. True when this game decides it. */
    boolean melee(Player a, Player v, EntityDamageEvent e) {
        switch (g.micro) {
            case BOXING -> {
                e.setDamage(0);
                int n = hits.merge(v.getUniqueId(), 1, Integer::sum);
                Vector dir = v.getLocation().toVector().subtract(a.getLocation().toVector()).setY(0);
                if (dir.lengthSquared() < 0.01) dir = a.getLocation().getDirection().setY(0);
                Vector push = dir.normalize().multiply(Math.min(2.4, 0.4 + 0.24 * n)).setY(Math.min(0.75, 0.33 + 0.04 * n));
                // after the vanilla knockback has been applied
                Bukkit.getScheduler().runTask(RedlineCore.get(), () -> { if (v.isOnline()) v.setVelocity(push); });
                g.score.merge(a.getUniqueId(), 1, Integer::sum);
                a.playSound(a.getLocation(), Sound.ENTITY_PLAYER_ATTACK_STRONG, 1f, 1f);
                v.sendActionBar(Text.mm(Lang.t(v, "pg.boxing.hit", n)));
                return true;
            }
            case FLAG -> {
                // a push, never damage: players shove each other off the flag and away from it
                e.setDamage(0);
                if (v.getUniqueId().equals(holder) && ticks() <= immuneUntil) giveFlag(a);
                return true;
            }
            case BLIND -> {
                e.setCancelled(true);
                g.score.merge(a.getUniqueId(), 1, Integer::sum);
                a.playSound(a.getLocation(), Sound.ENTITY_PLAYER_ATTACK_CRIT, 1f, 1f);
                g.out(v);
                return true;
            }
            default -> { return false; }
        }
    }

    /** An arrow in the hunter's game. True when handled. */
    boolean projectile(Player shooter, ProjectileHitEvent e) {
        if (g.micro != PartyGames.Micro.HUNTER) return false;
        if (e.getEntity() instanceof Arrow) e.getEntity().remove();
        if (shooter.getUniqueId().equals(hunter) && e.getHitEntity() instanceof Player victim && !victim.equals(shooter) && g.in.contains(victim.getUniqueId())) {
            int s = g.score.merge(shooter.getUniqueId(), 5, Integer::sum);
            shooter.sendActionBar(Text.mm(Lang.t(shooter, "pg.diamonds.score", s)));
            shooter.playSound(shooter.getLocation(), Sound.ENTITY_ARROW_HIT_PLAYER, 1f, 1.2f);
            for (Player o : g.onlinePlaying()) Lang.msg(o, "pg.hunter.msg", Disguise.shown(shooter), Disguise.shown(victim));
            newHunter(victim);
        }
        return true;
    }

    /** One of the eggs or paint pots. True if picked up. */
    boolean pickup(Player p, ItemStack it) {
        if (g.micro == PartyGames.Micro.PAINT && it.getType() == Material.MAGENTA_DYE) {
            paint(p, p.getLocation().getBlockX(), p.getLocation().getBlockZ(), 3);
            p.playSound(p.getLocation(), Sound.ITEM_BUCKET_EMPTY, 1f, 1.2f);
            return true;
        }
        if (g.micro != PartyGames.Micro.EGGS) return false;
        int value = switch (it.getType()) {
            case EGG -> 1;
            case BLUE_EGG -> 2;
            case SNIFFER_EGG -> 5;
            case BROWN_EGG -> -3;
            default -> 0;
        };
        if (value == 0) return false;
        int s = g.score.merge(p.getUniqueId(), value, Integer::sum);
        if (value < 0) p.playSound(p.getLocation(), Sound.ENTITY_VILLAGER_NO, 1f, 0.8f);
        else Sfx.play(p, Sfx.COIN, 0.7f, 0.9f + value * 0.15f);
        p.sendActionBar(Text.mm(Lang.t(p, value < 0 ? "pg.animals.lost" : "pg.animals.got", Math.abs(value), s)));
        return true;
    }

    /** Fishing: quick bites, the catch counts and never reaches the inventory. */
    void fish(PlayerFishEvent e) {
        Player p = e.getPlayer();
        if (g.micro != PartyGames.Micro.FISHING || !g.in.contains(p.getUniqueId())) {
            e.setCancelled(true);
            return;
        }
        FishHook hook = e.getHook();
        switch (e.getState()) {
            case FISHING -> {
                hook.setApplyLure(false);
                hook.setWaitTime(25, 70);
                hook.setLureTime(10, 25);
            }
            case CAUGHT_FISH -> {
                if (e.getCaught() != null) e.getCaught().remove();
                e.setExpToDrop(0);
                int r = rnd.nextInt(100);
                String kind = r < 42 ? "cod" : r < 68 ? "salmon" : r < 82 ? "puffer" : r < 90 ? "tropical" : r < 93 ? "gold" : "boot";
                int value = switch (kind) {
                    case "cod" -> 1;
                    case "salmon" -> 2;
                    case "puffer" -> 3;
                    case "tropical" -> 5;
                    case "gold" -> 10;
                    default -> -2;
                };
                int s = g.score.merge(p.getUniqueId(), value, Integer::sum);
                if (value < 0) p.playSound(p.getLocation(), Sound.ENTITY_VILLAGER_NO, 1f, 0.8f);
                else Sfx.play(p, Sfx.COIN, 0.7f, 0.9f + Math.min(value, 5) * 0.15f);
                p.sendActionBar(Text.mm(Lang.t(p, "pg.fish.line", Lang.t(p, "pg.fish." + kind), (value > 0 ? "+" : "") + value, s)));
            }
            case CAUGHT_ENTITY -> {
                // no pulling each other about
                e.setCancelled(true);
                hook.remove();
            }
            default -> {}
        }
    }
}
