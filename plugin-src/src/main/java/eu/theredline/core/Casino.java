package eu.theredline.core;

import io.papermc.paper.datacomponent.item.ResolvableProfile;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Mannequin;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.FoodLevelChangeEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.profile.PlayerTextures;
import org.bukkit.util.Transformation;
import org.joml.AxisAngle4f;
import org.joml.Vector3f;

import java.time.Duration;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

/**
 * The casino (world "casino"): slot machines, blackjack tables and a wheel of fortune with one
 * free spin a day. Everything is played for coins. The house edge is real but small, so players
 * win now and then: slots return about 93 %, blackjack pays 3:2 and the dealer stands on 17.
 */
public final class Casino implements Listener {
    public static final String WORLD = "casino";
    private static final int Y = 100, HALF = 34, WHEEL_R = 7;
    private static final String TAG = "rl_casino";
    private static final int[] BETS = {10, 50, 100, 500};
    private static final int[] BJ_BETS = {10, 50, 100, 500, 1000};
    /** Progressive jackpot: 3 % of every slot bet goes in; three 7s win it (a share by bet size). */
    private static final long JACKPOT_START = 5000;
    private boolean jackpotDirty;

    public long jackpot() {
        return plugin.getConfig().getLong("casino.jackpot", JACKPOT_START);
    }

    private void setJackpot(long v) {
        plugin.getConfig().set("casino.jackpot", Math.max(JACKPOT_START, v));
        jackpotDirty = true;
    }

    private final RedlineCore plugin;
    private final Random rnd = new Random();
    private World world;
    /** The roulette tables: one shared round every 30 s per table. */
    private final CasinoRoulette roulette;
    /** The bar: drinks and snacks, and being drunk. */
    private CasinoBar bar;
    private final Set<Long> slotBlocks = new HashSet<>();
    private final Set<Long> tableBlocks = new HashSet<>();
    /** The other kinds of machines. */
    private final CasinoSlots otherSlots;
    /** Which kind each machine's blocks are: 0 the classic one, then the kinds of CasinoSlots. */
    private final Map<Long, Integer> machineKind = new HashMap<>();
    private static final String[] MACHINE_NAMES = {"<gold><bold>CLASSIC", "<red><bold>OVOCNÁ SMRŠŤ", "<aqua><bold>DRAHOKAMOVÝ DŮL", "<yellow><bold>RISKUJ!", "<light_purple><bold>RAKETA", "<green><bold>STÍRACÍ LOS"};
    /** The classic machine's and the wheel's menus: closing them changes nothing, they come back as they were. */
    private final Map<UUID, Menu> slotMenus = new HashMap<>(), wheelMenus = new HashMap<>();
    private final Map<UUID, Integer> slotBet = new HashMap<>();
    private final Set<UUID> spinningSlots = new HashSet<>();
    private final Map<UUID, Hand> hands = new HashMap<>();

    public Casino(RedlineCore plugin) {
        this.plugin = plugin;
        this.otherSlots = new CasinoSlots(plugin);
        this.roulette = new CasinoRoulette(plugin);
        this.bar = new CasinoBar(plugin, this);
        // the table model's centre; its bowl's top is 5/16 above it
        for (int[] r : ROULETTES) roulette.add(r[0] + 1.0, r[1] + 0.5, Y + 1.5 + 5 / 16.0);
    }

    public boolean isCasino(World w) {
        return w.equals(world);
    }

    public Location spawn() {
        return new Location(world, 0.5, Y + 1, HALF - 3.5, 180f, 0f);
    }

    // ---------------------------------------------------------------- the hall

    private final Map<String, BlockData> cache = new HashMap<>();

    private void put(int x, int y, int z, String s) {
        world.getBlockAt(x, y, z).setBlockData(cache.computeIfAbsent(s, k -> Bukkit.createBlockData("minecraft:" + k)), false);
    }

    private static long key(int x, int y, int z) {
        return ((long) x & 0xfffff) << 40 | ((long) y & 0xfffff) << 20 | ((long) z & 0xfffff);
    }

    private static final int[] PRIZES = {10, 25, 10, 50, 10, 25, 100, 10, 25, 10, 50, 10, 250, 10, 25, 10, 50, 10, 25, 100, 10, 25, 10, 1000};

    private static String prizeBlock(int prize) {
        return switch (prize) {
            case 10 -> "light_gray_concrete";
            case 25 -> "lime_concrete";
            case 50 -> "light_blue_concrete";
            case 100 -> "purple_concrete";
            case 250 -> "orange_concrete";
            default -> "gold_block";
        };
    }

    private static int[] wheelSpot(int i, double r) {
        double a = i * Math.PI * 2 / PRIZES.length;
        return new int[]{(int) Math.round(Math.cos(a) * r), (int) Math.round(Math.sin(a) * r)};
    }

    private int[][] machines() {
        List<int[]> l = new ArrayList<>();
        // slot banks along both side walls
        for (int z = -24; z <= 24; z += 3) l.add(new int[]{-HALF + 2, z, 1});
        for (int z = -20; z <= 20; z += 4) l.add(new int[]{HALF - 2, z, -1});
        return l.toArray(new int[0][]);
    }

    private static final int[][] TABLES = {{-14, -16}, {14, -16}, {-14, 16}, {14, 16}};
    /** Roulette tables: two blocks long in x, starting at x. */
    private static final int[][] ROULETTES = {{-8, -24}, {6, -24}};
    private final Set<Long> rouletteBlocks = new HashSet<>();

    /** The bar along the north wall (counter x -10..10 at z -20), the cashier's cage by the door, the podium. */
    private static final int BAR_Z = -30, BAR_X = 10;
    /** The fountain in the foyer, between the doors and the rotunda. */
    private static final int[] FOUNTAIN = {0, 24};
    private static final int[] CASHIER = {13, 19, 28}, PODIUM = {-13, 27};
    private final Set<Long> barBlocks = new HashSet<>(), cashierBlocks = new HashSet<>();

    /** The hall itself is CasinoHall (a building of its own, checked offline); then the marquee's lights go on. */
    private void build() {
        CasinoHall.build(new CasinoHall.Sink() {
            @Override
            public void put(int x, int y, int z, String b) {
                Casino.this.put(x, y, z, b);
            }

            @Override
            public String get(int x, int y, int z) {
                return world.getBlockAt(x, y, z).getType().getKey().getKey();
            }
        }, new CasinoHall.Layout(Y, HALF, machines(), TABLES, ROULETTES, BAR_Z, BAR_X, CASHIER, PODIUM, FOUNTAIN, WHEEL_R, PRIZES));
        marquee(true);
    }

    /** The marquee's two halves (every other light), lit in turn. */
    private final List<int[]> marqueeA = new ArrayList<>(), marqueeB = new ArrayList<>();
    private boolean marqueeOn;

    private void marquee(boolean both) {
        if (marqueeA.isEmpty()) for (int x = -13; x <= 13; x++) for (int z = -13; z <= 13; z++) {
            double ring = Math.abs(Math.hypot(x, z) - 10.5);
            if (ring < 1.2 || ring >= 1.75 || Math.abs(x) <= 2 || Math.abs(z) <= 2) continue;
            double a = Math.atan2(z, x) + Math.PI;
            ((int) Math.floor(a / (Math.PI / 20)) % 2 == 0 ? marqueeA : marqueeB).add(new int[]{x, z});
        }
        marqueeOn = !marqueeOn;
        for (int[] l : marqueeA) put(l[0], Y, l[1], both || marqueeOn ? "pearlescent_froglight" : "gold_block");
        for (int[] l : marqueeB) put(l[0], Y, l[1], both || !marqueeOn ? "verdant_froglight" : "gold_block");
    }

    /** The waiters walking round the hall between the wheel's columns and the tables. */
    private final List<Mannequin> waiters = new ArrayList<>();
    private double waiterAngle;

    private void walkWaiters() {
        if (world == null || waiters.isEmpty() || world.getPlayers().isEmpty()) return;
        waiterAngle += 0.006;
        for (int i = 0; i < waiters.size(); i++) {
            Mannequin w = waiters.get(i);
            if (!w.isValid()) continue;
            double a = waiterAngle + i * Math.PI;
            double x = Math.cos(a) * 13.2 + 0.5, z = Math.sin(a) * 13.2 + 0.5;
            float yaw = (float) Math.toDegrees(Math.atan2(-Math.cos(a), -Math.sin(a))) * -1f;
            w.teleport(new Location(world, x, Y + 1, z, (float) Math.toDegrees(a) + 180f, 0f));
        }
    }

    private void indexBlocks() {
        int[][] all = machines();
        for (int i = 0; i < all.length; i++) {
            int[] m = all[i];
            for (int y = Y + 1; y <= Y + 4; y++) {
                slotBlocks.add(key(m[0], y, m[1]));
                machineKind.put(key(m[0], y, m[1]), i % MACHINE_NAMES.length);
            }
            slotBlocks.add(key(m[0], Y + 2, m[1] + 1));
            machineKind.put(key(m[0], Y + 2, m[1] + 1), i % MACHINE_NAMES.length);
        }
        for (int[] t : TABLES) for (int dx = -1; dx <= 1; dx++) for (int dz = -2; dz <= 2; dz++)
            for (int y = Y + 1; y <= Y + 2; y++) tableBlocks.add(key(t[0] + dx, y, t[1] + dz));
        for (int[] r : ROULETTES) for (int dx = 0; dx <= 1; dx++) rouletteBlocks.add(key(r[0] + dx, Y + 1, r[1]));
        for (int x = -BAR_X; x <= BAR_X; x++) for (int y = Y + 1; y <= Y + 2; y++) barBlocks.add(key(x, y, BAR_Z));
        for (int x = CASHIER[0]; x <= CASHIER[1]; x++) for (int y = Y + 1; y <= Y + 3; y++) cashierBlocks.add(key(x, y, CASHIER[2]));
    }

    public void start() {
        roulette.start();
        bar.start();
        Bukkit.getScheduler().runTaskTimer(plugin, this::ambience, 100L, 10L);
        Bukkit.getScheduler().runTaskTimer(plugin, this::walkWaiters, 100L, 2L);
        Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            if (jackpotDirty) { jackpotDirty = false; plugin.saveConfig(); }
        }, 20L * 60, 20L * 60);
        world = Worlds.arena(WORLD, 18000);
        if (Worlds.needsBuild(plugin, world, "casino_version", 10)) {
            build();
            world.save();
        }
        indexBlocks();
        for (int cx = -3; cx <= 2; cx++) for (int cz = -3; cz <= 2; cz++) world.addPluginChunkTicket(cx, cz, plugin);
        Bukkit.getScheduler().runTaskLater(plugin, this::decorate, 60L);
    }

    private TextDisplay sign(Location at, float scale, String text) {
        return world.spawn(at, TextDisplay.class, d -> {
            d.text(Text.mm(text));
            d.setBillboard(Display.Billboard.CENTER);
            d.setShadowed(true);
            d.setBackgroundColor(Color.fromARGB(120, 20, 0, 0));
            d.setPersistent(false);
            d.addScoreboardTag(TAG);
            d.setTransformation(new Transformation(new Vector3f(), new AxisAngle4f(), new Vector3f(scale, scale, scale), new AxisAngle4f()));
        });
    }

    /** One piece of casino furniture: a resource pack model shown by an item display. */
    private void furniture(String model, double x, double y, double z, float yaw, float sx, float sy, float sz) {
        ItemStack item = new ItemStack(Material.PAPER);
        var meta = item.getItemMeta();
        meta.setItemModel(new org.bukkit.NamespacedKey("rlgmng", model));
        item.setItemMeta(meta);
        // item displays draw item models turned 180°, so +180 keeps the model's front (south) facing the yaw
        world.spawn(new Location(world, x, y, z, yaw + 180f, 0f), ItemDisplay.class, d -> {
            d.setItemStack(item);
            d.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.NONE);
            d.setPersistent(false);
            d.addScoreboardTag(TAG);
            d.setBrightness(new Display.Brightness(14, 14));
            d.setTransformation(new Transformation(new Vector3f(), new AxisAngle4f(), new Vector3f(sx, sy, sz), new AxisAngle4f()));
        });
    }

    /** Signs, dealers and the furniture models (not saved; spawned on start). */
    private void decorate() {
        for (Entity e : world.getEntities()) if (e.getScoreboardTags().contains(TAG)) e.remove();
        String[] colours = {"purple", "red", "pink"};
        int i = 0;
        for (int[] m : machines()) {
            // west wall machines look east, east wall machines look west
            sign(new Location(world, m[0] + 0.5 + m[2] * 0.8, Y + 3.3, m[1] + 0.5), 0.55f, MACHINE_NAMES[i % MACHINE_NAMES.length]);
            furniture("casino_slot_" + colours[i++ % 3], m[0] + 0.5, Y + 1.5, m[1] + 0.5, m[2] > 0 ? -90f : 90f, 1f, 1f, 1f);
        }
        for (int[] t : TABLES) furniture("casino_blackjack", t[0] + 0.5, Y + 1 + 0.5 * 1.15, t[1] + 0.5, 0f, 1.6f, 1.15f, 1.6f);
        for (int[] r : ROULETTES) furniture("casino_roulette", r[0] + 1.0, Y + 1.5, r[1] + 0.5, 0f, 1f, 1f, 1f);
        // the signs are seen by everyone, so they speak both languages
        for (int[] r : ROULETTES) sign(new Location(world, r[0] + 1.0, Y + 3.8, r[1] + 0.5), 0.8f, "<red><bold>ROULETTE • RULETA</bold>\n<gray>10 - 1000 :coin:");
        sign(new Location(world, 0.5, Y + 9, HALF - 1.5), 3f, "<gradient:#ffd36a:#ff7a1a><bold>RLGMNG CASINO</bold></gradient>");
        sign(new Location(world, 0.5, Y + 9.9, 0.5), 1.4f, "<gold><bold>WHEEL OF FORTUNE • KOLO ŠTĚSTÍ</bold>\n<yellow>Right-click the wheel / Pravý klik na kolo");
        spawnWheel();
        roulette.spawn(world);
        furnish();
        sign(new Location(world, -HALF + 4.5, Y + 6, 0.5), 1.6f, "<red><bold>SLOTS • AUTOMATY</bold>\n<gray>10 - 500 :coin:");
        sign(new Location(world, HALF - 3.5, Y + 6, 0.5), 1.6f, "<red><bold>SLOTS • AUTOMATY</bold>\n<gray>10 - 500 :coin:");
        for (int[] t : TABLES) {
            sign(new Location(world, t[0] + 0.5, Y + 4.5, t[1] + 0.5), 1f, "<dark_green><bold>BLACKJACK</bold>\n<gray>10 - 1000 :coin:");
            int side = t[0] < 0 ? -1 : 1;
            Location at = new Location(world, t[0] + side * 2 + 0.5, Y + 1, t[1] + 0.5, side > 0 ? 90f : -90f, 0);
            world.spawn(at, Mannequin.class, m -> {
                m.setProfile(ResolvableProfile.resolvableProfile().skinPatch(s -> s.body(Key.key("minecraft", "entity/player/wide/steve"))
                        .model(PlayerTextures.SkinModel.CLASSIC)).build());
                m.setImmovable(true);
                m.setAI(false);
                m.setInvulnerable(true);
                m.setSilent(true);
                m.setCollidable(false);
                m.setPersistent(false);
                m.setDescription(null);
                m.addScoreboardTag(TAG);
                m.addScoreboardTag("casino_dealer");
                m.customName(Text.mm("<gold>Dealer"));
                m.setCustomNameVisible(false);
                m.getEquipment().setChestplate(Items.make(Material.LEATHER_CHESTPLATE, "Dealer"));
                m.getEquipment().setItemInMainHand(new ItemStack(Material.PAPER));
            });
        }
        people();
        // the podium car, turning slowly
        podiumCar = world.spawn(new Location(world, PODIUM[0] + 0.5, Y + 2 + 1.4, PODIUM[1] + 0.5, 0f, 0f), ItemDisplay.class, d -> {
            d.setItemStack(model("rf_car_super"));
            d.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.NONE);
            d.setPersistent(false);
            d.addScoreboardTag(TAG);
            d.setBrightness(new Display.Brightness(15, 15));
            d.setTeleportDuration(3);
            d.setTransformation(new Transformation(new Vector3f(), new AxisAngle4f(), new Vector3f(2.8f, 2.8f, 2.8f), new AxisAngle4f()));
        });
        sign(new Location(world, PODIUM[0] + 0.5, Y + 5.2, PODIUM[1] + 0.5), 1.2f, "<gradient:#ffd36a:#ff4d5e><bold>RLGMNG SUPERSPORT</bold></gradient>\n<gray>Podium • Pódium");
        sign(new Location(world, 0.5, Y + 6.2, -HALF + 1.6), 2.2f, "<gradient:#ffe08a:#ff9a3c><bold>🍸 BAR</bold></gradient>\n<gray>Drinks & food • Pití a jídlo");
        sign(new Location(world, (CASHIER[0] + CASHIER[1]) / 2.0 + 0.5, Y + 5.3, CASHIER[2] + 0.5), 1.1f, "<gold><bold>CASHIER • POKLADNA</bold>");
    }

    /**
     * The furnishings (CasinoDecor's models): armchairs at the blackjack tables, round stools at the slots and the
     * roulettes, tall stools at the bar - each one a seat a player can take - and paintings on the walls.
     */
    private void furnish() {
        seatSpots.clear();
        for (int[] t : TABLES) {
            int side = t[0] < 0 ? 1 : -1;
            for (int dz = -2; dz <= 2; dz += 2) seat("casino_chair", t[0] + side * 3, t[1] + dz, side > 0 ? 90f : -90f, 1.31);
        }
        for (int[] m : machines()) seat("casino_stool", m[0] + m[2] * 2, m[1], m[2] > 0 ? -90f : 90f, 1.28);
        for (int[] r : ROULETTES) for (int dx = 0; dx <= 1; dx++) seat("casino_stool", r[0] + dx, r[1] + 2, 180f, 1.28);
        for (int x = -BAR_X + 1; x < BAR_X; x++) if (Math.floorMod(x, 2) == 0) seat("casino_barstool", x, BAR_Z + 1, 180f, 1.81);
        // paintings in the middle of the wall bays: north (facing south) and south (facing north), not by the cashier or the doors
        int k = 0;
        for (int x : new int[]{-27, -21, -15, 15, 21, 27})
            furniture("casino_painting_" + CasinoDecor.PAINTINGS[k++ % CasinoDecor.PAINTINGS.length], x + 0.5, Y + 5.5, -HALF + 1.5, 0f, 1f, 1f, 1f);
        for (int x : new int[]{-27, -21, -15, -9, 9, 21, 27})
            furniture("casino_painting_" + CasinoDecor.PAINTINGS[k++ % CasinoDecor.PAINTINGS.length], x + 0.5, Y + 5.5, HALF - 0.5, 180f, 1f, 1f, 1f);
    }

    /** Seat interaction -> {x, height of the mount, z, yaw}. */
    private final Map<UUID, double[]> seatSpots = new HashMap<>();

    /** One piece to sit on at block (x, z): its model, and a box to click with where the sitter goes. */
    private void seat(String model, int x, int z, float yaw, double mount) {
        furniture(model, x + 0.5, Y + 1.5, z + 0.5, yaw, 1f, 1f, 1f);
        boolean tall = model.equals("casino_barstool");
        org.bukkit.entity.Interaction i = world.spawn(new Location(world, x + 0.5, Y + 1, z + 0.5), org.bukkit.entity.Interaction.class, e -> {
            e.setInteractionWidth(0.8f);
            e.setInteractionHeight(tall ? 1.1f : 0.7f);
            e.setResponsive(true);
            e.setPersistent(false);
            e.addScoreboardTag(TAG);
            e.addScoreboardTag("casino_seat");
        });
        seatSpots.put(i.getUniqueId(), new double[]{x + 0.5, Y + mount, z + 0.5, yaw});
    }

    /** Sits the player down, unless someone (a guest of the casino too) is already there. */
    private void sit(Player p, Entity box) {
        double[] s = seatSpots.get(box.getUniqueId());
        if (s == null || p.getVehicle() != null || plugin.busy(p)) return;
        Location at = new Location(world, s[0], s[1], s[2], (float) s[3], 0f);
        for (Entity e : world.getNearbyEntities(at, 0.45, 0.9, 0.45))
            if (e instanceof Mannequin || e instanceof Player && !e.equals(p) || e.getScoreboardTags().contains("casino_mount")) return;
        ItemDisplay mount = world.spawn(at, ItemDisplay.class, d -> {
            d.setPersistent(false);
            d.addScoreboardTag("casino_mount");
        });
        p.setRotation((float) s[3], 0f);
        mount.addPassenger(p);
        p.sendActionBar(Text.mm(Lang.t(p, "seat.up")));
    }

    @EventHandler
    public void onStandUp(org.bukkit.event.entity.EntityDismountEvent e) {
        Entity v = e.getDismounted();
        if (!v.getScoreboardTags().contains("casino_mount")) return;
        Location up = v.getLocation().add(0, 0.7, 0);
        v.remove();
        if (e.getEntity() instanceof Player p) Bukkit.getScheduler().runTask(plugin, () -> {
            if (p.isOnline() && p.getVehicle() == null && p.getWorld().equals(world) && p.getLocation().distanceSquared(up) < 4) {
                up.setYaw(p.getLocation().getYaw());
                up.setPitch(p.getLocation().getPitch());
                p.teleport(up);
            }
        });
    }

    private ItemDisplay podiumCar;

    /** Where a blackout ends: on a lounge sofa. */
    Location wakeUp() {
        return new Location(world, -21.5, Y + 1, -25.5);
    }

    private static final String[] SKINS = {"steve", "alex", "ari", "efe", "kai", "makena", "noor", "sunny", "zuri"};

    /** A person of the casino: the bartender, the cashier, guards and guests, in one of the default skins. */
    private Mannequin person(Location at, String skin, String tag, String name) {
        boolean slim = skin.equals("alex") || skin.equals("ari") || skin.equals("noor") || skin.equals("sunny") || skin.equals("zuri") || skin.equals("makena");
        return world.spawn(at, Mannequin.class, m -> {
            m.setProfile(ResolvableProfile.resolvableProfile().skinPatch(s -> s.body(Key.key("minecraft", "entity/player/" + (slim ? "slim/" : "wide/") + skin))
                    .model(slim ? PlayerTextures.SkinModel.SLIM : PlayerTextures.SkinModel.CLASSIC)).build());
            m.setImmovable(true);
            m.setAI(false);
            m.setInvulnerable(true);
            m.setSilent(true);
            m.setCollidable(false);
            m.setPersistent(false);
            m.setDescription(null);
            m.addScoreboardTag(TAG);
            m.addScoreboardTag(tag);
            if (name != null) {
                m.customName(Text.mm(name));
                m.setCustomNameVisible(true);
            }
        });
    }

    /** A guest sitting: riding an invisible marker on a seat whose top is at {@code seatY}. */
    private void seated(double x, double seatY, double z, float yaw, String skin, Material holding) {
        org.bukkit.entity.ArmorStand seat = world.spawn(new Location(world, x, seatY, z, yaw, 0), org.bukkit.entity.ArmorStand.class, a -> {
            a.setMarker(true);
            a.setInvisible(true);
            a.setGravity(false);
            a.setPersistent(false);
            a.addScoreboardTag(TAG);
        });
        Mannequin m = person(new Location(world, x, seatY, z, yaw, 0), skin, "casino_guest", null);
        if (holding != null) m.getEquipment().setItemInMainHand(new ItemStack(holding));
        seat.addPassenger(m);
        guests.add(m);
    }

    private final List<Mannequin> guests = new ArrayList<>();

    /** Who makes the casino feel alive. */
    private void people() {
        guests.clear();
        Mannequin barman = person(new Location(world, 0.5, Y + 1, BAR_Z - 1.5, 0f, 0f), "kai", "casino_bar", "<gold><bold>Barman</bold> <gray>(klik / click)");
        barman.getEquipment().setChestplate(Items.make(Material.LEATHER_CHESTPLATE, "Barman"));
        barman.getEquipment().setItemInMainHand(new ItemStack(Material.GLASS_BOTTLE));
        Mannequin barmaid = person(new Location(world, -6.5, Y + 1, BAR_Z - 1.5, 0f, 0f), "zuri", "casino_bar", null);
        barmaid.getEquipment().setItemInMainHand(new ItemStack(Material.POTION));
        guests.add(barmaid);
        person(new Location(world, (CASHIER[0] + CASHIER[1]) / 2.0 + 0.5, Y + 1, CASHIER[2] + 1.6, 180f, 0f), "noor", "casino_cashier", "<gold><bold>Pokladna</bold> <gray>(klik / click)");
        for (double gx : new double[]{-2.5, 3.5}) {
            Mannequin guard = person(new Location(world, gx, Y + 1, HALF - 1.5, 180f, 0f), "efe", "casino_guest", "<dark_gray>Security");
            guard.getEquipment().setChestplate(Items.make(Material.LEATHER_CHESTPLATE, "Security"));
            guard.getEquipment().setLeggings(Items.make(Material.LEATHER_LEGGINGS, "Security"));
        }
        // guests: at the bar, on the lounge sofas, at a few slot machines and the roulette
        seated(-3.5, Y + 2.06, BAR_Z + 1.5, 180f, "alex", Material.POTION);
        seated(4.5, Y + 2.06, BAR_Z + 1.5, 180f, "steve", Material.POTION);
        seated(-22.5, Y + 1.5, -28.5, 0f, "sunny", Material.POTION);
        seated(-20.5, Y + 1.5, -28.5, 0f, "ari", null);
        seated(25.5, Y + 1.5, -26.5, 90f, "makena", Material.POTION);
        seated(22.5, Y + 1.5, -28.5, 0f, "steve", null);
        int k = 0;
        for (int[] m : machines()) {
            if (k++ % 4 != 1) continue;
            seated(m[0] + m[2] * 2 + 0.5, Y + 1.5, m[1] + 0.5, m[2] > 0 ? 90f : -90f, SKINS[k % SKINS.length], null);
        }
        seated(ROULETTES[0][0] + 0.5, Y + 1.5, ROULETTES[0][1] + 2.5, 180f, "noor", null);
        seated(ROULETTES[1][0] + 1.5, Y + 1.5, ROULETTES[1][1] + 2.5, 180f, "kai", null);
        // standing guests: round the wheel, by the fountain and watching the blackjack {x, z, yaw}
        double[][] stand = {{-6.5, 8.5, 200}, {7.5, 8.0, 150}, {-10.0, -2.5, 250}, {10.5, 1.5, 100}, {-5.5, 24.5, 270}, {6.5, 23.5, 90},
                {-10.5, -12.5, 135}, {11.5, 12.5, 315}, {-11.5, 12.5, 45}, {-11.5, -19.5, 45}};
        for (int i = 0; i < stand.length; i++) {
            Mannequin g = person(new Location(world, stand[i][0], Y + 1, stand[i][1], (float) stand[i][2], 0f), SKINS[(i * 5 + 2) % SKINS.length], "casino_guest", null);
            g.getEquipment().setItemInMainHand(new ItemStack(i % 3 == 0 ? Material.POTION : i % 3 == 1 ? Material.GOLD_NUGGET : Material.PAPER));
            guests.add(g);
        }
        // two waiters going round the hall with drinks
        waiters.clear();
        for (int i = 0; i < 2; i++) {
            Mannequin w = person(new Location(world, 13.7, Y + 1, 0.5), i == 0 ? "makena" : "kai", "casino_guest", null);
            w.getEquipment().setChestplate(Items.make(Material.LEATHER_CHESTPLATE, "Waiter"));
            w.getEquipment().setItemInMainHand(new ItemStack(Material.POTION));
            waiters.add(w);
        }
    }

    /** Twice a second: the car turns; now and then a slot machine rings, a guest cheers or looks round. */
    private void ambience() {
        if (world == null || world.getPlayers().isEmpty()) return;
        // the marquee blinks, the fountain sprays, sparkles fall from the chandeliers, now and then confetti over the wheel
        if (rnd.nextInt(2) == 0) marquee(false);
        world.spawnParticle(Particle.FALLING_WATER, new Location(world, FOUNTAIN[0] + 0.5, Y + 3.6, FOUNTAIN[1] + 0.5), 10, 0.6, 0.3, 0.6, 0);
        world.spawnParticle(Particle.SPLASH, new Location(world, FOUNTAIN[0] + 0.5, Y + 1.1, FOUNTAIN[1] + 0.5), 8, 1.2, 0.05, 1.2, 0);
        int[][] lustres = CasinoHall.CHANDELIERS;
        int[] c = lustres[rnd.nextInt(lustres.length)];
        world.spawnParticle(Particle.END_ROD, new Location(world, c[0] + 0.5, Y + 6.5, c[1] + 0.5), 3, 1.2, 0.3, 1.2, 0.005);
        if (rnd.nextInt(30) == 0) for (org.bukkit.Color col : new org.bukkit.Color[]{org.bukkit.Color.RED, org.bukkit.Color.YELLOW, org.bukkit.Color.AQUA, org.bukkit.Color.FUCHSIA})
            world.spawnParticle(Particle.DUST, new Location(world, 0.5, Y + 9, 0.5), 25, 3, 0.5, 3, 0, new Particle.DustOptions(col, 1.4f));
        if (podiumCar != null && podiumCar.isValid()) {
            Location l = podiumCar.getLocation();
            l.setYaw(l.getYaw() + 3f);
            podiumCar.teleport(l);
            if (rnd.nextInt(4) == 0) world.spawnParticle(Particle.WAX_ON, l.clone().add(rnd.nextDouble() * 4 - 2, rnd.nextDouble() * 1.5, rnd.nextDouble() * 4 - 2), 1, 0, 0, 0, 0);
        }
        if (rnd.nextInt(6) == 0) {
            int[][] ms = machines();
            int[] m = ms[rnd.nextInt(ms.length)];
            Location at = new Location(world, m[0] + 0.5, Y + 2, m[1] + 0.5);
            world.playSound(at, rnd.nextBoolean() ? Sound.BLOCK_NOTE_BLOCK_CHIME : Sound.BLOCK_NOTE_BLOCK_BELL, 0.25f, 1.2f + rnd.nextFloat() * 0.8f);
            world.spawnParticle(Particle.WAX_ON, at.add(0, 1, 0), 4, 0.3, 0.3, 0.3, 0);
        }
        if (!guests.isEmpty() && rnd.nextInt(3) == 0) {
            Mannequin g = guests.get(rnd.nextInt(guests.size()));
            if (!g.isValid()) return;
            if (rnd.nextBoolean()) g.swingMainHand();
            else g.setRotation(g.getLocation().getYaw() + (rnd.nextFloat() * 60 - 30), rnd.nextFloat() * 20 - 10);
        }
    }

    /** The cashier: your coins, the jackpot and today's free wheel spin. */
    private final Map<UUID, Long> cashierAt = new HashMap<>();

    private void cashier(Player p) {
        long now = System.currentTimeMillis();
        if (now - cashierAt.getOrDefault(p.getUniqueId(), 0L) < 1500) return;
        cashierAt.put(p.getUniqueId(), now);
        Lang.msg(p, "casino.cashier", Text.fmt(plugin.data(p).coins), Text.fmt(jackpot()));
        p.playSound(p.getLocation(), Sound.ENTITY_VILLAGER_TRADE, 0.6f, 1.2f);
    }

    // ---------------------------------------------------------------- entering

    /** The 18+ question: yes is remembered for good, no keeps them out (they can ask again any time). */
    private void askAge(Player p) {
        var yes = io.papermc.paper.registry.data.dialog.ActionButton.builder(Text.mm("<green><bold>" + Lang.t(p, "casino.age.yes")))
                .width(120)
                .action(io.papermc.paper.registry.data.dialog.action.DialogAction.customClick((view, audience) -> {
                    if (!(audience instanceof Player pl)) return;
                    plugin.data(pl).adult = true;
                    plugin.dataStore().markDirty();
                    enter(pl);
                }, net.kyori.adventure.text.event.ClickCallback.Options.builder().uses(1).build()))
                .build();
        var no = io.papermc.paper.registry.data.dialog.ActionButton.builder(Text.mm("<red><bold>" + Lang.t(p, "casino.age.no")))
                .width(120)
                .action(io.papermc.paper.registry.data.dialog.action.DialogAction.customClick((view, audience) -> {
                    if (audience instanceof Player pl) Lang.msg(pl, "casino.age.denied");
                }, net.kyori.adventure.text.event.ClickCallback.Options.builder().uses(1).build()))
                .build();
        p.showDialog(io.papermc.paper.dialog.Dialog.create(b -> b.empty()
                .base(io.papermc.paper.registry.data.dialog.DialogBase.builder(Text.mm("<gradient:#ffd36a:#ff7a1a>" + PackIcons.title("CASINO")))
                        .canCloseWithEscape(true)
                        .body(java.util.List.of(io.papermc.paper.registry.data.dialog.body.DialogBody.plainMessage(Text.mm(Lang.t(p, "casino.age.question")), 300)))
                        .build())
                .type(io.papermc.paper.registry.data.dialog.type.DialogType.confirmation(yes, no))));
    }

    public void enter(Player p) {
        if (plugin.busy(p)) return;
        if (!plugin.lobby().isLobby(p.getWorld()) && !isCasino(p.getWorld())) {
            Lang.msg(p, "ttt.lobbyfirst");
            return;
        }
        if (!plugin.data(p).adult) {
            askAge(p);
            return;
        }
        plugin.leaveQueues(p);
        plugin.cosmetics().stopMorph(p);
        p.teleport(spawn());
        p.getInventory().clear();
        p.getInventory().setItem(8, Items.tag(Items.make(Material.OAK_DOOR, Lang.t(p, "casino.item.exit")), "casino_exit"));
        // the wardrobe works here too (everything but the gadgets): what the player wears goes back on
        p.getInventory().setItem(7, Items.tag(Items.make(Material.ARMOR_STAND, Lang.t(p, "item.wardrobe.name"), Lang.lines(p, "item.wardrobe.lore")), "wardrobe"));
        p.setGameMode(GameMode.ADVENTURE);
        plugin.cosmetics().applyAll(p);
        p.showTitle(Title.title(Text.mm("<gradient:#ffd36a:#ff7a1a>" + PackIcons.title("CASINO")), Text.mm(Lang.t(p, "casino.welcome.sub")),
                Title.Times.times(Duration.ofMillis(300), Duration.ofSeconds(2), Duration.ofMillis(600))));
        Sfx.play(p, Sfx.CASINO_JINGLE, 0.7f, 1f);
        Lang.msg(p, "casino.welcome");
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onClick(PlayerInteractEvent e) {
        Player p = e.getPlayer();
        if (!isCasino(p.getWorld()) || e.getHand() == EquipmentSlot.OFF_HAND) return;
        // food and drinks from the bar: eaten and drunk as usual (only the clicked block does nothing)
        String held = Items.tag(e.getItem());
        if (held != null && held.startsWith("casino_bar:")) {
            Block cb = e.getClickedBlock();
            long ck = cb == null ? 0 : key(cb.getX(), cb.getY(), cb.getZ());
            if (cb == null || !barBlocks.contains(ck) && !slotBlocks.contains(ck) && !tableBlocks.contains(ck) && !rouletteBlocks.contains(ck) && !cashierBlocks.contains(ck)) {
                e.setUseInteractedBlock(org.bukkit.event.Event.Result.DENY);
                return;
            }
        }
        if (p.getGameMode() != GameMode.CREATIVE) e.setCancelled(true);
        if ("casino_exit".equals(Items.tag(e.getItem())) && e.getAction().isRightClick()) {
            plugin.lobby().sendToLobby(p, true);
            return;
        }
        if ("wardrobe".equals(Items.tag(e.getItem())) && e.getAction().isRightClick()) {
            Menus.wardrobe(p);
            return;
        }
        Block b = e.getClickedBlock();
        if (b == null || !e.getAction().isRightClick()) return;
        long k = key(b.getX(), b.getY(), b.getZ());
        if (slotBlocks.contains(k)) machine(p, machineKind.getOrDefault(k, 0));
        else if (tableBlocks.contains(k)) blackjack(p);
        else if (rouletteBlocks.contains(k)) roulette.open(p, roulette.nearest(b.getLocation()));
        else if (barBlocks.contains(k)) bar.open(p);
        else if (cashierBlocks.contains(k)) cashier(p);
        else if (Math.abs(b.getX()) <= 3 && Math.abs(b.getZ()) <= 3 && b.getY() >= Y + 1 && b.getY() <= Y + 3) wheel(p);
    }

    @EventHandler
    public void onEntityClick(PlayerInteractEntityEvent e) {
        if (isCasino(e.getPlayer().getWorld()) && e.getRightClicked().getScoreboardTags().contains(TAG)) {
            e.setCancelled(true);
            Set<String> tags = e.getRightClicked().getScoreboardTags();
            if (tags.contains("casino_wheel")) wheel(e.getPlayer());
            else if (tags.contains("casino_bar")) bar.open(e.getPlayer());
            else if (tags.contains("casino_cashier")) cashier(e.getPlayer());
            else if (tags.contains("casino_dealer")) blackjack(e.getPlayer());
            else if (tags.contains("casino_seat")) sit(e.getPlayer(), e.getRightClicked());
            else if (tags.contains("casino_guest")) e.getPlayer().sendActionBar(Text.mm(Lang.t(e.getPlayer(), "casino.guest." + rnd.nextInt(5))));
        }
    }

    @EventHandler
    public void onBreak(BlockBreakEvent e) {
        if (isCasino(e.getBlock().getWorld()) && e.getPlayer().getGameMode() != GameMode.CREATIVE) e.setCancelled(true);
    }

    @EventHandler
    public void onPlace(BlockPlaceEvent e) {
        if (isCasino(e.getBlock().getWorld()) && e.getPlayer().getGameMode() != GameMode.CREATIVE) e.setCancelled(true);
    }

    @EventHandler
    public void onInvClick(org.bukkit.event.inventory.InventoryClickEvent e) {
        // the exit door and the other items stay where they are (menus cancel their own clicks)
        if (e.getWhoClicked() instanceof Player p && isCasino(p.getWorld()) && p.getGameMode() != GameMode.CREATIVE) e.setCancelled(true);
    }

    @EventHandler
    public void onSwap(org.bukkit.event.player.PlayerSwapHandItemsEvent e) {
        if (isCasino(e.getPlayer().getWorld()) && e.getPlayer().getGameMode() != GameMode.CREATIVE) e.setCancelled(true);
    }

    @EventHandler
    public void onDrop(PlayerDropItemEvent e) {
        if (isCasino(e.getPlayer().getWorld())) e.setCancelled(true);
    }

    @EventHandler
    public void onDamage(EntityDamageEvent e) {
        if (isCasino(e.getEntity().getWorld())) e.setCancelled(true);
    }

    @EventHandler
    public void onHunger(FoodLevelChangeEvent e) {
        if (isCasino(e.getEntity().getWorld()) && e.getFoodLevel() < e.getEntity().getFoodLevel()) e.setCancelled(true);
    }

    // ---------------------------------------------------------------- slots

    private enum Sym {
        CHERRY(Material.SWEET_BERRIES, "<red>Cherry", 30, 10), BELL(Material.BELL, "<yellow>Bell", 22, 12),
        MELON(Material.MELON_SLICE, "<green>Melon", 20, 8), STAR(Material.NETHER_STAR, "<white>Star", 10, 30),
        DIAMOND(Material.DIAMOND, "<aqua>Diamond", 6, 80), SEVEN(Material.REDSTONE_BLOCK, "<dark_red><bold>7", 3, 250);
        final Material icon;
        final String name;
        final int weight, triple;

        Sym(Material icon, String name, int weight, int triple) {
            this.icon = icon;
            this.name = name;
            this.weight = weight;
            this.triple = triple;
        }

        ItemStack item() {
            return Items.make(icon, name);
        }

        static Sym roll(Random r) {
            int n = r.nextInt(91);
            for (Sym s : values()) {
                if (n < s.weight) return s;
                n -= s.weight;
            }
            return CHERRY;
        }
    }

    /** What three symbols pay, as a multiple of the bet: 3 of a kind, two cherries 2x, any other pair on reels 1+2 gives the bet back. */
    private static int multiplier(Sym a, Sym b, Sym c) {
        if (a == b && b == c) return a.triple;
        if (a == Sym.CHERRY && b == Sym.CHERRY) return 2;
        if (a == b) return 1;
        return 0;
    }

    /** A machine of one of the kinds. */
    private void machine(Player p, int kind) {
        if (kind == 0) slots(p);
        else otherSlots.open(p, CasinoSlots.Kind.values()[kind - 1]);
    }

    public void slots(Player p) {
        // the machine as it was left: still spinning, or with the last result
        Menu left = slotMenus.get(p.getUniqueId());
        if (left != null) {
            left.set(42, Items.make(Material.GOLD_INGOT, Lang.t(p, "shop.balance", Text.fmt(plugin.data(p).coins))));
            p.openInventory(left.getInventory());
            return;
        }
        int bet = slotBet.getOrDefault(p.getUniqueId(), BETS[0]);
        Menu m = Menu.themed(PackArt.Theme.CASINO, 5, Lang.t(p, "casino.slots.title"));
        int[] cols = {11, 13, 15};
        for (int c : cols) {
            m.set(c - 9, Sym.roll(rnd).item());
            m.set(c, Sym.roll(rnd).item());
            m.set(c + 9, Sym.roll(rnd).item());
        }
        m.set(10, Items.make(Material.YELLOW_STAINED_GLASS_PANE, " "));
        m.set(16, Items.make(Material.YELLOW_STAINED_GLASS_PANE, " "));
        m.set(4, Items.make(Material.OAK_SIGN, Lang.t(p, "casino.slots.paytable"), Lang.lines(p, "casino.slots.paytable.lore")));
        for (int i = 0; i < BETS.length; i++) {
            int b = BETS[i];
            m.set(37 + i, chip(b, b == bet, Lang.t(p, "casino.bet", b)), e -> {
                if (spinningSlots.contains(p.getUniqueId())) return;
                slotBet.put(p.getUniqueId(), b);
                slotMenus.remove(p.getUniqueId());
                slots(p);
            });
        }
        m.set(42, Items.make(Material.GOLD_INGOT, Lang.t(p, "shop.balance", Text.fmt(plugin.data(p).coins))));
        m.set(31, Items.glow(Items.make(Material.GOLD_BLOCK, Lang.t(p, "casino.jackpot.name", Text.fmt(jackpot())), Lang.lines(p, "casino.jackpot.lore", BETS[BETS.length - 1]))));
        m.set(43, Items.make(Material.LEVER, Lang.t(p, "casino.slots.spin", bet)), e -> spinSlots(p, m, bet));
        m.fill(Material.BLACK_STAINED_GLASS_PANE);
        slotMenus.put(p.getUniqueId(), m);
        p.openInventory(m.getInventory());
    }

    private void spinSlots(Player p, Menu m, int bet) {
        if (spinningSlots.contains(p.getUniqueId())) return;
        if (!plugin.takeCoins(p, bet)) {
            Lang.msg(p, "shop.nomoney", Text.fmt(bet), Text.fmt(plugin.data(p).coins));
            Sfx.play(p, Sfx.ERROR, 0.7f, 1f);
            return;
        }
        spinningSlots.add(p.getUniqueId());
        setJackpot(jackpot() + Math.max(1, Math.round(bet * 0.03)));
        Sym[] result = {Sym.roll(rnd), Sym.roll(rnd), Sym.roll(rnd)};
        int[] cols = {11, 13, 15};
        int[] stopAt = {12, 18, 24};
        p.playSound(p.getLocation(), Sound.BLOCK_LEVER_CLICK, 1f, 0.8f);
        Sfx.play(p, Sfx.CHIPS);
        new org.bukkit.scheduler.BukkitRunnable() {
            int tick;

            @Override
            public void run() {
                tick++;
                if (!p.isOnline()) {
                    cancel();
                    spinningSlots.remove(p.getUniqueId());
                    // the spin was paid: a win still counts when they left halfway (like the roulette)
                    int mult = multiplier(result[0], result[1], result[2]);
                    if (mult > 0) {
                        plugin.dataStore().get(p.getUniqueId()).coins += (long) bet * mult;
                        plugin.economy().gain(p.getName(), (long) bet * mult, "Casino");
                        plugin.dataStore().markDirty();
                    }
                    return;
                }
                for (int r = 0; r < 3; r++) {
                    if (tick > stopAt[r]) continue;
                    int c = cols[r];
                    m.getInventory().setItem(c + 9, m.getInventory().getItem(c));
                    m.getInventory().setItem(c, m.getInventory().getItem(c - 9));
                    m.getInventory().setItem(c - 9, tick == stopAt[r] - 1 ? result[r].item() : Sym.roll(rnd).item());
                    if (tick == stopAt[r]) {
                        m.getInventory().setItem(c, result[r].item());
                        p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_BASEDRUM, 1f, 1f);
                    }
                }
                if (tick % 2 == 0) p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_HAT, 0.5f, 1.6f);
                if (tick >= stopAt[2]) {
                    cancel();
                    spinningSlots.remove(p.getUniqueId());
                    int mult = multiplier(result[0], result[1], result[2]);
                    if (mult > 0) {
                        long win = (long) bet * mult;
                        plugin.addCoins(p, win, Lang.t(p, "casino.reason"));
                        boolean big = mult >= 30;
                        Sfx.play(p, big ? Sfx.JACKPOT : Sfx.CASINO_WIN);
                        Lang.msg(p, "casino.slots.win", Text.fmt(win), mult);
                        if (big) for (Player o : plugin.gameLobby().around(p)) Lang.msg(o, "casino.slots.jackpot", Disguise.shown(p), Text.fmt(win));
                        if (result[0] == Sym.SEVEN && result[1] == Sym.SEVEN && result[2] == Sym.SEVEN) {
                            // the progressive pool on top: the full pool at the highest bet, a share below it
                            long pool = jackpot(), share = Math.round(pool * Math.min(1.0, bet / (double) BETS[BETS.length - 1]));
                            plugin.addCoins(p, share, Lang.t(p, "casino.jackpot.reason"));
                            setJackpot(pool - share);
                            plugin.saveConfig();
                            for (Player o : plugin.gameLobby().around(p)) {
                                Lang.msg(o, "casino.jackpot.won", Disguise.shown(p), Text.fmt(share));
                                Sfx.play(o, o == p ? Sfx.CASINO_FANFARE : Sfx.JACKPOT);
                            }
                        }
                    } else {
                        p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_BASS, 0.8f, 0.6f);
                    }
                    m.set(42, Items.make(Material.GOLD_INGOT, Lang.t(p, "shop.balance", Text.fmt(plugin.data(p).coins))));
                    m.set(31, Items.glow(Items.make(Material.GOLD_BLOCK, Lang.t(p, "casino.jackpot.name", Text.fmt(jackpot())), Lang.lines(p, "casino.jackpot.lore", BETS[BETS.length - 1]))));
                }
            }
        }.runTaskTimer(plugin, 1L, 2L);
    }

    // ---------------------------------------------------------------- blackjack

    private static final String[] SUITS = {"<red>♥", "<red>♦", "<white>♠", "<white>♣"};
    private static final String[] RANKS = {"A", "2", "3", "4", "5", "6", "7", "8", "9", "10", "J", "Q", "K"};

    private record Card(int rank, int suit) {
        int value() { return rank == 0 ? 11 : Math.min(10, rank + 1); }

        ItemStack item() {
            ItemStack it = Items.make(suit < 2 ? Material.RED_DYE : Material.INK_SAC, SUITS[suit] + " <bold>" + RANKS[rank]);
            it.setAmount(Math.max(1, Math.min(10, rank + 1)));
            return PackIcons.model(it, PackIcons.card(rank, suit));
        }
    }

    private static final class Hand {
        final List<Card> player = new ArrayList<>(), dealer = new ArrayList<>();
        int bet;
        boolean done;
        Menu menu;
    }

    private Card draw() {
        return new Card(rnd.nextInt(13), rnd.nextInt(4));
    }

    private static int total(List<Card> cards) {
        int t = 0, aces = 0;
        for (Card c : cards) {
            t += c.value();
            if (c.rank == 0) aces++;
        }
        while (t > 21 && aces-- > 0) t -= 10;
        return t;
    }

    public void blackjack(Player p) {
        Hand h = hands.get(p.getUniqueId());
        if (h != null && !h.done) {
            p.openInventory(h.menu.getInventory());
            return;
        }
        Menu m = Menu.themed(PackArt.Theme.CASINO, 3, Lang.t(p, "casino.bj.title"));
        for (int i = 0; i < BJ_BETS.length; i++) {
            int b = BJ_BETS[i];
            m.set(11 + i, PackIcons.model(Items.make(Material.GOLD_NUGGET, Lang.t(p, "casino.bj.deal", b), Lang.lines(p, "casino.bj.rules")), PackIcons.chip(b)), e -> deal(p, b));
        }
        m.set(22, Items.make(Material.GOLD_INGOT, Lang.t(p, "shop.balance", Text.fmt(plugin.data(p).coins))));
        m.fill(Material.GREEN_STAINED_GLASS_PANE);
        p.openInventory(m.getInventory());
    }

    private void deal(Player p, int bet) {
        if (!plugin.takeCoins(p, bet)) {
            Lang.msg(p, "shop.nomoney", Text.fmt(bet), Text.fmt(plugin.data(p).coins));
            return;
        }
        Hand h = new Hand();
        h.bet = bet;
        h.player.add(draw());
        h.dealer.add(draw());
        h.player.add(draw());
        h.dealer.add(draw());
        hands.put(p.getUniqueId(), h);
        Sfx.play(p, Sfx.SHUFFLE);
        Sfx.play(p, Sfx.CARD);
        if (total(h.player) == 21) {
            finish(p, h);
            return;
        }
        table(p, h);
    }

    private void table(Player p, Hand h) {
        Menu m = Menu.themed(PackArt.Theme.CASINO, 6, Lang.t(p, "casino.bj.table", h.bet));
        h.menu = m;
        for (int i = 0; i < h.dealer.size() && i < 7; i++)
            m.set(10 + i, i == 1 && !h.done ? PackIcons.model(Items.make(Material.PAPER, "<gray><bold>?"), "card_back") : h.dealer.get(i).item());
        for (int i = 0; i < h.player.size() && i < 7; i++) m.set(28 + i, h.player.get(i).item());
        m.set(4, Items.make(Material.SKELETON_SKULL, Lang.t(p, "casino.bj.dealer", h.done ? total(h.dealer) : h.dealer.get(0).value())));
        m.set(22, Items.make(Material.PLAYER_HEAD, Lang.t(p, "casino.bj.you", total(h.player))));
        if (!h.done) {
            m.set(47, Items.make(Material.LIME_CONCRETE, Lang.t(p, "casino.bj.hit")), e -> {
                h.player.add(draw());
                Sfx.play(p, Sfx.CARD);
                if (total(h.player) >= 21) finish(p, h);
                else table(p, h);
            });
            m.set(49, Items.make(Material.RED_CONCRETE, Lang.t(p, "casino.bj.stand")), e -> finish(p, h));
            if (h.player.size() == 2) m.set(51, Items.make(Material.GOLD_BLOCK, Lang.t(p, "casino.bj.double", h.bet)), e -> {
                if (!plugin.takeCoins(p, h.bet)) {
                    Lang.msg(p, "shop.nomoney", Text.fmt(h.bet), Text.fmt(plugin.data(p).coins));
                    return;
                }
                h.bet *= 2;
                h.player.add(draw());
                finish(p, h);
            });
        } else {
            m.set(49, Items.make(Material.GOLD_NUGGET, Lang.t(p, "casino.bj.again")), e -> blackjack(p));
        }
        m.fill(Material.GREEN_STAINED_GLASS_PANE);
        p.openInventory(m.getInventory());
    }

    /** Dealer draws to 17, then pay out: blackjack 3:2, win 1:1, push returns the bet. */
    private void finish(Player p, Hand h) {
        h.done = true;
        int you = total(h.player);
        boolean bj = you == 21 && h.player.size() == 2;
        if (you <= 21 && !bj) while (total(h.dealer) < 17) h.dealer.add(draw());
        int dealer = total(h.dealer);
        boolean dealerBj = dealer == 21 && h.dealer.size() == 2;
        long pay;
        String result;
        if (you > 21) { pay = 0; result = "casino.bj.bust"; }
        else if (bj && !dealerBj) { pay = h.bet + h.bet * 3L / 2; result = "casino.bj.blackjack"; }
        else if (dealer > 21 || you > dealer) { pay = h.bet * 2L; result = "casino.bj.win"; }
        else if (you == dealer) { pay = h.bet; result = "casino.bj.push"; }
        else { pay = 0; result = "casino.bj.lose"; }
        if (pay > 0) plugin.addCoins(p, pay, Lang.t(p, "casino.reason"));
        if (pay > h.bet) Sfx.play(p, Sfx.CASINO_WIN);
        else p.playSound(p.getLocation(), pay == 0 ? Sound.BLOCK_NOTE_BLOCK_BASS : Sound.BLOCK_NOTE_BLOCK_PLING, 1f, 1f);
        Lang.msg(p, result, Text.fmt(pay), you, dealer);
        table(p, h);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        Hand h = hands.remove(e.getPlayer().getUniqueId());
        if (h != null && !h.done) {
            // leaving mid-hand counts as standing
            Player p = e.getPlayer();
            int you = total(h.player);
            while (total(h.dealer) < 17) h.dealer.add(draw());
            int dealer = total(h.dealer);
            long pay = you > 21 ? 0 : dealer > 21 || you > dealer ? h.bet * 2L : you == dealer ? h.bet : 0;
            if (pay > 0) {
                plugin.dataStore().get(p.getUniqueId()).coins += pay;
                plugin.economy().gain(p.getName(), pay, "Casino");
                plugin.dataStore().markDirty();
            }
        }
        slotBet.remove(e.getPlayer().getUniqueId());
        spinningSlots.remove(e.getPlayer().getUniqueId());
        slotMenus.remove(e.getPlayer().getUniqueId());
        wheelMenus.remove(e.getPlayer().getUniqueId());
        otherSlots.quit(e.getPlayer());
    }

    // ---------------------------------------------------------------- the spinning strip (wheel + roulette)

    private final Set<UUID> spinning = new HashSet<>();

    /**
     * Scrolls a row of the menu and stops with item {@code result} in the middle (column 4).
     * {@code itemAt(i)} draws item i of a cycle of {@code len} items.
     */
    private int strip(Player p, Menu m, int row, java.util.function.IntFunction<ItemStack> itemAt, int len, int result, Runnable done) {
        int start = rnd.nextInt(len);
        int steps = len * 2 + Math.floorMod(result - start, len) + len;
        int[] delays = new int[steps];
        int total = 0;
        for (int s = 0; s < steps; s++) {
            delays[s] = (int) (7.0 * s * s * s / ((double) steps * steps * steps));
            total += delays[s] + 1;
        }
        spinning.add(p.getUniqueId());
        new org.bukkit.scheduler.BukkitRunnable() {
            int s, wait, pos = start;

            void draw() {
                for (int c = 0; c < 9; c++) m.getInventory().setItem(row * 9 + c, itemAt.apply(Math.floorMod(pos - 4 + c, len)));
            }

            @Override
            public void run() {
                if (!p.isOnline()) {
                    cancel();
                    spinning.remove(p.getUniqueId());
                    done.run();
                    return;
                }
                if (wait-- > 0) return;
                pos++;
                draw();
                p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_HAT, 0.6f, 1.6f + (s % 2) * 0.2f);
                if (++s >= steps) {
                    cancel();
                    spinning.remove(p.getUniqueId());
                    done.run();
                    return;
                }
                wait = delays[s];
            }
        }.runTaskTimer(plugin, 1L, 1L);
        return total;
    }

    // ---------------------------------------------------------------- the wheel model in the middle

    /** Model scale (blocks across) and where its centre is: the plinth stands on the stage. */
    private static final float WHEEL_SCALE = 5f;
    private static final double WHEEL_CY = Y + 2 + 11 / 16.0 * WHEEL_SCALE;
    private ItemDisplay wheelModel;
    /** Degrees the wheel is turned clockwise (as seen from the front). */
    private double wheelAngle;
    private boolean wheelTurning;

    private static ItemStack model(String id) {
        ItemStack item = new ItemStack(Material.PAPER);
        var meta = item.getItemMeta();
        meta.setItemModel(new org.bukkit.NamespacedKey("rlgmng", id));
        item.setItemMeta(meta);
        return item;
    }

    private Transformation wheelPose(double degrees) {
        return new Transformation(new Vector3f(), new org.joml.Quaternionf().rotateZ((float) Math.toRadians(degrees)),
                new Vector3f(WHEEL_SCALE, WHEEL_SCALE, WHEEL_SCALE), new org.joml.Quaternionf());
    }

    /** The big wheel on the stage: the stand, the turning wheel and a hit box to click it. */
    private void spawnWheel() {
        // the old centre decoration (a gold block and an end rod) makes way for the model, once
        if (Worlds.needsBuild(plugin, world, "casino_wheel_model", 1)) {
            put(0, Y + 2, 0, "air");
            put(0, Y + 3, 0, "air");
        }
        furniture("casino_wheel_stand", 0.5, WHEEL_CY, 0.5, 0f, WHEEL_SCALE, WHEEL_SCALE, WHEEL_SCALE);
        wheelModel = world.spawn(new Location(world, 0.5, WHEEL_CY, 0.5, 180f, 0f), ItemDisplay.class, d -> {
            d.setItemStack(model("casino_wheel"));
            d.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.NONE);
            d.setPersistent(false);
            d.addScoreboardTag(TAG);
            d.setBrightness(new Display.Brightness(15, 15));
            d.setTransformation(wheelPose(wheelAngle));
        });
        world.spawn(new Location(world, 0.5, Y + 2, 0.5), org.bukkit.entity.Interaction.class, i -> {
            i.setInteractionWidth(WHEEL_SCALE);
            i.setInteractionHeight(WHEEL_SCALE + 1.5f);
            i.setResponsive(true);
            i.setPersistent(false);
            i.addScoreboardTag(TAG);
            i.addScoreboardTag("casino_wheel");
        });
    }

    /** Turns the wheel for everyone to see, stopping on a segment worth {@code prize} after about {@code ticks} ticks, then {@code done}. */
    private void turnWheel(Player p, int prize, int ticks, Runnable done) {
        List<Integer> spots = new ArrayList<>();
        for (int i = 0; i < CasinoModels.WHEEL.length; i++) if (CasinoModels.WHEEL[i] == prize) spots.add(i);
        if (wheelModel == null || !wheelModel.isValid() || spots.isEmpty()) {
            done.run();
            return;
        }
        double seg = 360.0 / CasinoModels.WHEEL.length;
        int j = spots.get(rnd.nextInt(spots.size()));
        double target = Math.floorMod((int) Math.round(-j * seg), 360);
        double start = wheelAngle, end = start + 4 * 360 + Math.floorMod((int) Math.round(target - start), 360);
        int total = Math.max(40, ticks);
        wheelTurning = true;
        for (Player o : world.getPlayers()) if (!o.equals(p)) Lang.msg(o, "casino.wheel.spinning", Disguise.shown(p));
        new org.bukkit.scheduler.BukkitRunnable() {
            int t;
            int lastSeg = (int) Math.floor(start / seg);

            @Override
            public void run() {
                if (wheelModel == null || !wheelModel.isValid()) {
                    wheelTurning = false;
                    cancel();
                    done.run();
                    return;
                }
                t = Math.min(total, t + 2);
                double f = 1 - Math.pow(1 - t / (double) total, 3);
                double angle = start + (end - start) * f;
                wheelModel.setInterpolationDelay(0);
                wheelModel.setInterpolationDuration(2);
                wheelModel.setTransformation(wheelPose(angle));
                int nowSeg = (int) Math.floor(angle / seg);
                if (nowSeg != lastSeg) {
                    lastSeg = nowSeg;
                    world.playSound(wheelModel.getLocation(), Sound.BLOCK_NOTE_BLOCK_HAT, 0.8f, 1.8f);
                }
                if (t >= total) {
                    wheelAngle = Math.floorMod((int) Math.round(end), 360);
                    wheelTurning = false;
                    cancel();
                    Location at = wheelModel.getLocation().add(0, WHEEL_SCALE / 2.0, 0);
                    world.playSound(at, prize >= 250 ? Sound.UI_TOAST_CHALLENGE_COMPLETE : Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 1f, 1.2f);
                    world.spawnParticle(prize >= 250 ? Particle.TOTEM_OF_UNDYING : Particle.HAPPY_VILLAGER, at, prize >= 250 ? 80 : 20, 1.5, 0.5, 0.5, 0.3);
                    done.run();
                }
            }
        }.runTaskTimer(plugin, 2L, 2L);
    }

    // ---------------------------------------------------------------- wheel of fortune (one free spin a day)

    private static ItemStack prizeItem(Player p, int prize) {
        Material m = switch (prize) {
            case 10 -> Material.GOLD_NUGGET;
            case 25 -> Material.GOLD_INGOT;
            case 50 -> Material.EMERALD;
            case 100 -> Material.DIAMOND;
            case 250 -> Material.NETHER_STAR;
            default -> Material.GOLD_BLOCK;
        };
        ItemStack it = Items.make(m, (prize >= 250 ? "<gold><bold>" : "<yellow>") + Lang.t(p, "casino.wheel.prize", prize));
        if (prize >= 250) Items.glow(it);
        return it;
    }

    /** Who is turning the wheel right now (one player at a time). */
    private UUID wheelOwner;

    /**
     * The Lucky Wheel: right-click it and it turns, everyone sees it; the prize is the segment it stops on. One
     * player at a time, one free spin a day. No menu: the amounts are on the wheel itself.
     */
    public void wheel(Player p) {
        if (wheelOwner != null || wheelTurning) {
            Player other = wheelOwner == null ? null : Bukkit.getPlayer(wheelOwner);
            if (!p.getUniqueId().equals(wheelOwner)) Lang.msg(p, "casino.wheel.busy", other == null ? "?" : Disguise.shown(other));
            return;
        }
        PlayerData d = plugin.data(p);
        long today = LocalDate.now().toEpochDay();
        if (d.casinoSpinDay == today) {
            Lang.msg(p, "casino.wheel.used");
            p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_BASS, 0.6f, 0.8f);
            return;
        }
        d.casinoSpinDay = today;
        plugin.dataStore().markDirty();
        int prize = PRIZES[rnd.nextInt(PRIZES.length)];
        wheelOwner = p.getUniqueId();
        Lang.msg(p, "casino.wheel.go");
        turnWheel(p, prize, 140, () -> {
            wheelOwner = null;
            if (p.isOnline()) {
                plugin.addCoins(p, prize, Lang.t(p, "casino.wheel.reason"));
                Sfx.play(p, prize >= 250 ? Sfx.JACKPOT : Sfx.CASINO_WIN);
                p.showTitle(Title.title(Text.mm("<gold><bold>+" + prize), Text.mm(Lang.t(p, "casino.wheel.won")),
                        Title.Times.times(Duration.ofMillis(200), Duration.ofSeconds(2), Duration.ofMillis(500))));
            } else {
                plugin.dataStore().get(p.getUniqueId()).coins += prize;
                plugin.economy().gain(p.getName(), prize, "Casino");
                plugin.dataStore().markDirty();
            }
            if (prize >= 250) for (Player o : plugin.gameLobby().around(p)) Lang.msg(o, "casino.wheel.result", Disguise.shown(p), prize);
        });
    }

    // ---------------------------------------------------------------- roulette (European, 0-36)

    private static final int[] WHEEL = {0, 32, 15, 19, 4, 21, 2, 25, 17, 34, 6, 27, 13, 36, 11, 30, 8, 23, 10, 5, 24, 16, 33, 1, 20, 14, 31, 9, 22, 18, 29, 7, 28, 12, 35, 3, 26};
    private static final Set<Integer> REDS = Set.of(1, 3, 5, 7, 9, 12, 14, 16, 18, 19, 21, 23, 25, 27, 30, 32, 34, 36);
    private static final int[] CHIPS = {10, 50, 100, 500, 1000};
    private final Map<UUID, Integer> chip = new HashMap<>();

    /** A casino chip icon for a bet value; the chosen one glows. */
    private static ItemStack chip(int value, boolean chosen, String name) {
        ItemStack it = PackIcons.model(Items.make(chosen ? Material.GOLD_BLOCK : Material.GOLD_NUGGET, name), PackIcons.chip(value));
        return chosen ? Items.glow(it) : it;
    }

    private static ItemStack pocket(int n) {
        Material m = n == 0 ? Material.LIME_STAINED_GLASS_PANE : REDS.contains(n) ? Material.RED_STAINED_GLASS_PANE : Material.BLACK_STAINED_GLASS_PANE;
        ItemStack it = Items.make(m, (n == 0 ? "<green>" : REDS.contains(n) ? "<red>" : "<dark_gray>") + "<bold>" + n);
        it.setAmount(Math.max(1, n));
        return it;
    }

    /** A bet: what it covers and how much it pays back (stake included). */
    private record Bet(String key, java.util.function.IntPredicate wins, int pays) {}

    /** The roulette table nearest to the player (its shared round). */
    public void roulette(Player p) {
        roulette.open(p, roulette.nearest(p.getLocation()));
    }

    World world() {
        return world;
    }
}
