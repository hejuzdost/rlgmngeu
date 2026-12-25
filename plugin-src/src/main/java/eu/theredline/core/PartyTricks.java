package eu.theredline.core;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.title.Title;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.ProjectileHitEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.joml.AxisAngle4f;
import org.joml.Vector3f;

import java.time.Duration;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;

/**
 * The third set of Party Games microgames (see {@link PartyGames} for the round, the scoring and the arena): the
 * captain's orders, sugar-coffee-lemonade, moles, a dive onto a target, sums, laser beams, trampolines, tug of war,
 * dodgeball, hoarding, the cook, the snake, the gale, football and digging down a shaft.
 */
final class PartyTricks {
    private static final int Y = PartyGames.Y;
    private static final String[] DYES = PartyMicros.DYES;

    private final PartyGames g;
    private final Random rnd;
    private final List<Display> displays = new ArrayList<>();

    /** The step of the current cycle, ticks left in it, and how many cycles have gone. */
    int step, stepTicks, stage;
    /** Team games: 0 red (at -x), 1 blue (at +x); who won, -1 nobody yet or a draw. */
    final Map<UUID, Integer> team = new HashMap<>();
    private int won = -1;
    private boolean over;
    private final Map<UUID, Location> spot = new HashMap<>();
    private final Map<UUID, Integer> still = new HashMap<>(), cooldown = new HashMap<>(), hits = new HashMap<>();

    PartyTricks(PartyGames g, Random rnd) {
        this.g = g;
        this.rnd = rnd;
    }

    private World w() { return g.world(); }
    private List<Player> in() { return g.onlineIn(); }
    private int ticks() { return g.ticks; }
    private int elapsed() { return g.micro.seconds * 20 - g.ticks; }
    private Location at(double x, double y, double z, float yaw) { return new Location(w(), x, y, z, yaw, 0); }

    /** Everything from the last microgame goes. */
    void reset() {
        removeDisplays();
        team.clear();
        spot.clear();
        still.clear();
        cooldown.clear();
        hits.clear();
        swung.clear();
        armed.clear();
        did.clear();
        moved.clear();
        spin.clear();
        moles.clear();
        beams.clear();
        stars.clear();
        base.clear();
        carry.clear();
        tags.clear();
        order.clear();
        orders.clear();
        stands.clear();
        trail.clear();
        cell.clear();
        pillars.clear();
        shaft.clear();
        arrived.clear();
        numbers.clear();
        rope = 0;
        marker = null;
        ball = null;
        question = null;
        goals[0] = goals[1] = 0;
        step = stepTicks = stage = 0;
        won = -1;
        over = false;
    }

    /** The microgame is over: what moves goes away, and the team games say who won. */
    void end() {
        removeDisplays();
        switch (g.micro) {
            case TUG -> { if (!over) won = rope > 0.4 ? 1 : rope < -0.4 ? 0 : -1; }
            case FOOTBALL -> won = goals[0] > goals[1] ? 0 : goals[1] > goals[0] ? 1 : -1;
            case DODGE -> {
                int red = left(0), blue = left(1);
                won = red > blue ? 0 : blue > red ? 1 : -1;
            }
            default -> { return; }
        }
        if (g.micro != PartyGames.Micro.DODGE) for (var en : team.entrySet()) g.score.put(en.getKey(), en.getValue() == won ? 2 : 1);
        for (Player p : g.onlinePlaying())
            Lang.msg(p, won < 0 ? "pg.team.draw" : won == 0 ? "pg.team.red" : "pg.team.blue");
    }

    /** Dodgeball: the whole winning team comes first, also those who were hit. */
    int rank(UUID u, boolean in, int out) {
        if (won < 0) return in ? 1000 : out;
        return team.getOrDefault(u, -1) == won ? 1000 : in ? 900 : out;
    }

    /** A game that is decided before its time is up. */
    boolean done() {
        return over && stepTicks <= 0;
    }

    private void removeDisplays() {
        displays.forEach(Display::remove);
        displays.clear();
    }

    private void ring(int h, int y1, int y2) {
        for (int a = -h; a <= h; a++) for (int y = y1; y <= y2; y++) for (int b : new int[]{-h, h}) {
            g.put(a, y, b, "barrier");
            g.put(b, y, a, "barrier");
        }
    }

    private static void title(Player p, String main, String sub, int ticks) {
        p.showTitle(Title.title(main.isEmpty() ? Component.empty() : Text.mm(main), sub.isEmpty() ? Component.empty() : Text.mm(sub),
                Title.Times.times(Duration.ZERO, Duration.ofMillis(ticks * 50L), Duration.ofMillis(150))));
    }

    /** Points up or down, with a sound and the total over the hotbar. */
    private void give(Player p, int value) {
        int s = g.score.merge(p.getUniqueId(), value, Integer::sum);
        if (value < 0) p.playSound(p.getLocation(), Sound.ENTITY_VILLAGER_NO, 1f, 0.8f);
        else Sfx.play(p, Sfx.COIN, 0.7f, 0.9f + Math.min(value, 6) * 0.12f);
        p.sendActionBar(Text.mm(Lang.t(p, value < 0 ? "pg.animals.lost" : "pg.animals.got", Math.abs(value), s)));
    }

    private void sound(Sound s, float volume, float pitch) {
        for (Player p : g.onlinePlaying()) p.playSound(p.getLocation(), s, volume, pitch);
    }

    private TextDisplay text(double x, double y, double z, float size, Component c) {
        TextDisplay t = w().spawn(new Location(w(), x, y, z), TextDisplay.class, d -> {
            d.text(c);
            d.setBillboard(Display.Billboard.CENTER);
            d.setTransformation(new Transformation(new Vector3f(), new AxisAngle4f(), new Vector3f(size, size, size), new AxisAngle4f()));
            d.setBrightness(new Display.Brightness(15, 15));
            d.setPersistent(false);
        });
        displays.add(t);
        return t;
    }

    private ItemDisplay item(double x, double y, double z, float size, Material m, boolean glow) {
        ItemDisplay t = w().spawn(new Location(w(), x, y, z), ItemDisplay.class, d -> {
            d.setItemStack(new ItemStack(m));
            d.setBillboard(Display.Billboard.VERTICAL);
            d.setTransformation(new Transformation(new Vector3f(), new AxisAngle4f(), new Vector3f(size, size, size), new AxisAngle4f()));
            d.setBrightness(new Display.Brightness(15, 15));
            d.setGlowing(glow);
            d.setPersistent(false);
        });
        displays.add(t);
        return t;
    }

    private BlockDisplay box(double x, double y, double z, Material m, Vector3f from, Vector3f size) {
        BlockDisplay t = w().spawn(new Location(w(), x, y, z), BlockDisplay.class, d -> {
            d.setBlock(m.createBlockData());
            d.setTransformation(new Transformation(from, new AxisAngle4f(), size, new AxisAngle4f()));
            d.setBrightness(new Display.Brightness(15, 15));
            d.setTeleportDuration(1);
            d.setPersistent(false);
        });
        displays.add(t);
        return t;
    }

    // ---------------------------------------------------------------- teams

    private void teams() {
        List<Player> all = new ArrayList<>(g.onlinePlaying());
        Collections.shuffle(all, rnd);
        int first = rnd.nextInt(2);
        for (int i = 0; i < all.size(); i++) team.put(all.get(i).getUniqueId(), (i + first) % 2);
    }

    private int left(int t) {
        return (int) g.in.stream().filter(u -> team.getOrDefault(u, -1) == t).count();
    }

    /** How many of the same team come before this player: their place in the row. */
    private int row(Player p) {
        int k = 0;
        for (Player o : g.onlinePlaying()) {
            if (o.equals(p)) return k;
            if (team.get(o.getUniqueId()) == team.get(p.getUniqueId())) k++;
        }
        return k;
    }

    private void shirt(Player p) {
        Color c = team.getOrDefault(p.getUniqueId(), 0) == 0 ? Color.RED : Color.BLUE;
        p.getInventory().setHelmet(PartyMicros.dyed(Material.LEATHER_HELMET, c));
        p.getInventory().setChestplate(PartyMicros.dyed(Material.LEATHER_CHESTPLATE, c));
        p.getInventory().setLeggings(PartyMicros.dyed(Material.LEATHER_LEGGINGS, c));
    }

    // ---------------------------------------------------------------- building

    void build(PartyGames.Micro m) {
        switch (m) {
            case SIMON -> buildShip();
            case SUGAR -> buildMeadow();
            case MOLES -> {
                g.floor(12, "grass_block", "oak_fence");
                for (int[] h : HOLES) for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++)
                    g.put(h[0] + dx, Y, h[1] + dz, dx == 0 && dz == 0 ? "podzol" : "coarse_dirt");
            }
            case DIVE -> {
                g.floor(12, "gray_concrete", null);
                ring(12, Y + 1, Y + 30);
                for (int x = -2; x <= 2; x++) for (int z = -2; z <= 2; z++) g.put(x, Y + TOP, z, Math.abs(x) == 2 || Math.abs(z) == 2 ? "orange_concrete" : "white_stained_glass");
                newBull();
            }
            case SUMS -> {
                g.floor(12, "white_concrete", "light_gray_concrete");
                paintQuarters(-1);
            }
            case LASERS -> {
                g.floor(12, "black_concrete", "gray_concrete");
                for (int a = -11; a <= 11; a++) for (int b : new int[]{-8, -4, 0, 4, 8}) {
                    g.put(a, Y, b, "gray_concrete");
                    g.put(b, Y, a, "gray_concrete");
                }
            }
            case STARS -> {
                g.floor(12, "slime_block", "pink_concrete");
                ring(12, Y + 9, Y + 15);
            }
            case TUG -> buildRope();
            case DODGE -> {
                g.floor(12, "white_concrete", "light_gray_concrete");
                for (int x = -11; x <= 11; x++) for (int z = -11; z <= 11; z++) if (x != 0) g.put(x, Y, z, x < 0 ? "red_terracotta" : "blue_terracotta");
                for (int x : new int[]{-5, 5}) for (int z : new int[]{-7, 0, 6}) for (int k = 0; k <= 1; k++) g.put(x, Y + 1, z + k, "hay_block");
                teams();
            }
            case HOARD -> buildNests();
            case ORDERS -> buildKitchen();
            case SNAKE -> g.floor(15, "birch_planks", "gray_concrete");
            case WIND -> buildCliff();
            case FOOTBALL -> buildPitch();
            case SHAFT -> buildShafts();
            default -> {}
        }
    }

    /** A special starting place, or null for the circle of {@link #radius()}. */
    Location spawn(Player p, int i, int n) {
        UUID u = p.getUniqueId();
        return switch (g.micro) {
            case SUGAR -> at(-18.5, Y + 1, -8 + (i * 2) % 17 + 0.5, -90);
            case DIVE -> onTower();
            case TUG -> {
                int k = row(p);
                yield team.get(u) == 0 ? at(-3 - k * 1.5, Y + 1, 0.5, -90) : at(4 + k * 1.5, Y + 1, 0.5, 90);
            }
            case DODGE -> {
                int t = team.get(u);
                double z = (row(p) - ((n + 1) / 2 - 1) / 2.0) * 2.4 + 0.5;
                yield at(t == 0 ? -8.5 : 9.5, Y + 1, Math.max(-10, Math.min(11, z)), t == 0 ? -90 : 90);
            }
            case FOOTBALL -> kickOff(p);
            case HOARD -> {
                int[] b = base.get(u);
                yield b == null ? null : at(b[0] + 0.5, Y + 1, b[1] + 0.5, (float) Math.toDegrees(Math.atan2(b[0], -b[1])));
            }
            case SHAFT -> {
                int s = shaft.getOrDefault(u, 0);
                yield at(shaftX(s) + 0.5, Y + DEEP + 1, shaftZ(s) + 0.5, 0);
            }
            default -> null;
        };
    }

    double radius() {
        return switch (g.micro) {
            case SIMON, LASERS, ORDERS -> 6;
            case SNAKE -> 11;
            case WIND -> 4;
            default -> 0;
        };
    }

    void kit(Player p) {
        var inv = p.getInventory();
        switch (g.micro) {
            case STARS -> p.addPotionEffect(new PotionEffect(PotionEffectType.JUMP_BOOST, 20 * 200, 5, false, false));
            case DODGE -> {
                shirt(p);
                inv.setItem(0, new ItemStack(Material.SNOWBALL, 1));
            }
            case TUG, FOOTBALL -> shirt(p);
            // or the whole meadow is behind them in two goes
            case SUGAR -> p.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, 20 * 200, 0, false, false));
            case MOLES -> inv.setItem(0, PartyGames.named(Material.WOODEN_SWORD, Lang.t(p, "pg.item.mallet")));
            case ORDERS -> newOrder(p, 2);
            case SHAFT -> {
                inv.setItem(0, PartyGames.named(Material.IRON_SHOVEL, Lang.t(p, "pg.item.shovel")));
                inv.setItem(1, PartyGames.named(Material.IRON_PICKAXE, Lang.t(p, "pg.item.pickaxe")));
                inv.setItem(2, PartyGames.named(Material.IRON_AXE, Lang.t(p, "pg.item.axe")));
            }
            case SNAKE -> {
                int c = colour(p);
                inv.setHelmet(PartyMicros.dyed(Material.LEATHER_HELMET, PartyMicros.DYE_COLORS[c]));
                inv.setChestplate(PartyMicros.dyed(Material.LEATHER_CHESTPLATE, PartyMicros.DYE_COLORS[c]));
            }
            default -> {}
        }
    }

    /** A colour of their own. */
    private int colour(Player p) {
        return Math.max(0, new ArrayList<>(g.onlinePlaying()).indexOf(p)) % DYES.length;
    }

    void run() {
        switch (g.micro) {
            case SIMON -> stepTicks = 20;
            case SUGAR -> { step = 0; word = 0; pace = 7; stepTicks = 5; }
            case SUMS -> newSum();
            case LASERS -> { alongX = rnd.nextBoolean(); stepTicks = 20; left = 4; }
            case STARS -> { for (int i = 12 + in().size(); i > 0; i--) newStar(); }
            case TUG -> {
                box(0.5, Y + 2, 0.5, Material.STRIPPED_OAK_LOG, new Vector3f(-14f, 0, -0.08f), new Vector3f(28f, 0.16f, 0.16f));
                marker = box(0.5, Y + 2, 0.5, Material.YELLOW_WOOL, new Vector3f(-0.25f, -0.35f, -0.25f), new Vector3f(0.5f, 0.85f, 0.5f));
                for (Player p : in()) title(p, "<yellow><bold>SHIFT! SHIFT! SHIFT!", "", 60);
            }
            case WIND -> newGale();
            case FOOTBALL -> {
                ball = g.show("party_ball", new Location(w(), 0.5, Y + 1.5, 0.5), 1);
                ball.setTeleportDuration(1);
                ball.setGlowing(true);
                displays.add(ball);
                centre();
            }
            default -> {}
        }
    }

    void tick() {
        switch (g.micro) {
            case SIMON -> simonTick();
            case SUGAR -> sugarTick();
            case MOLES -> molesTick();
            case DIVE -> diveTick();
            case SUMS -> sumsTick();
            case LASERS -> lasersTick();
            case STARS -> starsTick();
            case TUG -> tugTick();
            case DODGE -> dodgeTick();
            case HOARD -> hoardTick();
            case ORDERS -> ordersTick();
            case SNAKE -> snakeTick();
            case WIND -> windTick();
            case FOOTBALL -> footballTick();
            case SHAFT -> shaftTick();
            default -> {}
        }
    }

    // ---------------------------------------------------------------- the captain's orders

    enum Order { JUMP, SNEAK, STILL, UP, DOWN, SPIN, PUNCH }

    Order said;
    boolean real;
    private int window;
    private final Set<UUID> swung = new HashSet<>(), armed = new HashSet<>(), did = new HashSet<>(), moved = new HashSet<>();
    /** Yaw last tick and how far they have turned since the order. */
    private final Map<UUID, float[]> spin = new HashMap<>();

    /** The deck of a ship with a mast and a sail. */
    private void buildShip() {
        g.floor(10, "spruce_planks", "stripped_dark_oak_log");
        for (int x = -9; x <= 9; x += 3) for (int z = -9; z <= 9; z++) g.put(x, Y, z, "dark_oak_planks");
        for (int y = Y + 1; y <= Y + 14; y++) g.put(0, y, 0, "stripped_oak_log");
        for (int x = -5; x <= 5; x++) {
            g.put(x, Y + 12, 0, "stripped_oak_log[axis=x]");
            for (int y = Y + 7; y <= Y + 11; y++) if (x != 0) g.put(x, y, 0, y == Y + 9 ? "red_wool" : "white_wool");
        }
        g.put(0, Y + 15, 0, "red_wool");
    }

    private void simonTick() {
        if (step == 0) {
            if (--stepTicks > 0) return;
            // the captain is most often the real one, and "stand still" is always his
            real = rnd.nextInt(100) < 62;
            Order next;
            do next = Order.values()[rnd.nextInt(Order.values().length)]; while (next == said || !real && next == Order.STILL);
            said = next;
            window = stepTicks = Math.max(32, 58 - stage * 2);
            step = 1;
            armed.clear();
            did.clear();
            moved.clear();
            swung.clear();
            spin.clear();
            spot.clear();
            int who = 1 + rnd.nextInt(4);
            for (Player p : g.onlinePlaying()) {
                title(p, "<yellow><bold>" + Lang.t(p, "pg.simon." + said.name().toLowerCase()), "<white>" + Lang.t(p, real ? "pg.simon.captain" : "pg.simon.fake." + who), window);
                p.playSound(p.getLocation(), Sound.BLOCK_BELL_USE, 1f, 1.4f);
            }
            return;
        }
        int since = window - stepTicks;
        for (Player p : in()) {
            UUID u = p.getUniqueId();
            Location l = p.getLocation();
            if (said == Order.STILL) {
                if (since == 12) spot.put(u, l);
                else if (since > 12 && spot.containsKey(u) && spot.get(u).distanceSquared(l) > 0.03 && moved.add(u)) p.sendActionBar(Text.mm(Lang.t(p, "pg.simon.moved")));
                continue;
            }
            float[] turn = spin.computeIfAbsent(u, k -> new float[]{l.getYaw(), 0});
            float d = ((l.getYaw() - turn[0]) % 360 + 540) % 360 - 180;
            turn[0] = l.getYaw();
            turn[1] += Math.abs(d);
            if (did.contains(u)) continue;
            boolean now = switch (said) {
                case JUMP -> l.getY() > Y + 1.3;
                case SNEAK -> p.isSneaking();
                case UP -> l.getPitch() < -60;
                case DOWN -> l.getPitch() > 60;
                case SPIN -> turn[1] >= 330;
                case PUNCH -> swung.contains(u);
                default -> false;
            };
            // who was doing it already has to stop first
            if (!now) armed.add(u);
            else if (armed.contains(u)) {
                did.add(u);
                give(p, real ? did.size() == 1 ? 2 : 1 : -2);
                if (!real) title(p, "<red><bold>" + Lang.t(p, "pg.simon.fooled"), "", 25);
            }
        }
        if (--stepTicks > 0) return;
        if (said == Order.STILL) for (Player p : in()) if (!moved.contains(p.getUniqueId())) give(p, 1);
        step = 0;
        stepTicks = Math.max(14, 26 - stage);
        stage++;
    }

    // ---------------------------------------------------------------- sugar, coffee, lemonade

    private int word, pace;

    private void buildMeadow() {
        for (int x = -20; x <= 20; x++) for (int z = -10; z <= 10; z++) {
            if (Math.abs(z) == 10) {
                g.put(x, Y, z, "white_concrete");
                for (int y = Y + 1; y <= Y + 8; y++) g.put(x, y, z, "barrier");
            } else g.put(x, Y, z, x <= -17 ? "white_concrete" : x >= 17 ? "gold_block" : Math.floorMod(x, 8) < 4 ? "lime_concrete" : "green_concrete");
        }
        for (int z = -10; z <= 10; z++) for (int y = Y + 1; y <= Y + 8; y++) {
            g.put(-21, y, z, "barrier");
            g.put(21, y, z, "barrier");
        }
        // something to run round (or hop over)
        for (int i = 0; i < 22; i++) g.put(rnd.nextInt(28) - 13, Y + 1, rnd.nextInt(17) - 8, i % 3 == 0 ? "pumpkin" : "hay_block");
        lamp("lime");
    }

    /** The big light over the finish: green go, red stand. */
    private void lamp(String colour) {
        for (int z = -3; z <= 3; z++) for (int y = Y + 4; y <= Y + 8; y++)
            g.put(20, y, z, Math.abs(z) == 3 || y == Y + 4 || y == Y + 8 ? "black_concrete" : colour + "_concrete");
    }

    private void sugarTick() {
        List<Player> run = in().stream().filter(p -> !g.finished(p)).toList();
        for (Player p : run) {
            g.score.put(p.getUniqueId(), (int) Math.max(0, p.getLocation().getX() + 19));
            if (p.getLocation().getX() >= 17) g.finish(p);
        }
        if (step == 1) {
            for (Player p : run) {
                if (g.finished(p)) continue;
                Location l = p.getLocation(), was = spot.get(p.getUniqueId());
                // a moment to stop in, then every step counts
                if (stepTicks == 30 || was == null) {
                    if (stepTicks <= 30) spot.put(p.getUniqueId(), l);
                    continue;
                }
                if (Math.abs(l.getX() - was.getX()) + Math.abs(l.getZ() - was.getZ()) < 0.25) continue;
                Location back = l.clone();
                back.setX(Math.max(-18.5, l.getX() - 9));
                back.setY(Y + 1);
                while (back.getBlock().getType().isSolid()) back.add(0, 1, 0);
                w().spawnParticle(Particle.CLOUD, l.clone().add(0, 1, 0), 12, 0.3, 0.5, 0.3, 0.05);
                p.teleport(back);
                p.setVelocity(new Vector());
                spot.put(p.getUniqueId(), back);
                title(p, "<red><bold>" + Lang.t(p, "pg.sugar.moved"), "", 20);
                p.playSound(back, Sound.ENTITY_VILLAGER_NO, 1f, 0.9f);
            }
            if (--stepTicks > 0) return;
            step = 0;
            word = 0;
            pace = 3 + rnd.nextInt(6);
            stepTicks = 1;
            spot.clear();
            lamp("lime");
            return;
        }
        if (--stepTicks > 0) return;
        if (word < 5) {
            for (Player p : g.onlinePlaying()) {
                title(p, "", "<green>" + Lang.t(p, "pg.sugar." + word), pace + 4);
                p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_XYLOPHONE, 1f, 0.8f + word * 0.15f);
            }
            word++;
            stepTicks = pace;
            return;
        }
        step = 1;
        stepTicks = 42;
        spot.clear();
        lamp("red");
        for (Player p : g.onlinePlaying()) {
            title(p, "<red><bold>" + Lang.t(p, "pg.sugar.stop"), "", 30);
            p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_BASEDRUM, 1f, 0.6f);
            p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_BASS, 1f, 0.5f);
        }
    }

    // ---------------------------------------------------------------- moles

    private static final int[][] HOLES = holes();
    private final List<Mole> moles = new ArrayList<>();

    record Mole(int x, int z, int value, int until, TextDisplay tag, ItemDisplay body) {}

    private static int[][] holes() {
        List<int[]> l = new ArrayList<>();
        for (int x = -8; x <= 8; x += 4) for (int z = -8; z <= 8; z += 4) l.add(new int[]{x, z});
        return l.toArray(int[][]::new);
    }

    List<Mole> moles() { return moles; }

    private void molesTick() {
        for (Mole m : moles) if (m.body.getLocation().getY() < Y + 1.5) {
            Location l = m.body.getLocation();
            l.setY(Y + 1.6);
            m.body.teleport(l);
        }
        for (Iterator<Mole> it = moles.iterator(); it.hasNext(); ) {
            Mole m = it.next();
            if (ticks() > m.until) continue;
            it.remove();
            hide(m);
        }
        if (ticks() % Math.max(4, 9 - in().size() / 2) != 0 || moles.size() >= Math.min(14, 4 + in().size())) return;
        int[] h = HOLES[rnd.nextInt(HOLES.length)];
        for (Mole m : moles) if (m.x == h[0] && m.z == h[1]) return;
        // never under somebody's feet
        for (Player p : in()) if (Math.abs(p.getLocation().getX() - h[0] - 0.5) < 1 && Math.abs(p.getLocation().getZ() - h[1] - 0.5) < 1) return;
        int r = rnd.nextInt(100), value = r < 64 ? 1 : r < 78 ? 3 : -3, life = Math.max(24, 50 - elapsed() / 40) + (value < 0 ? 15 : value > 1 ? -8 : 0);
        // something to click on that can't be seen, the mole itself comes up out of the ground
        g.put(h[0], Y + 1, h[1], "barrier");
        ItemDisplay body = g.show(value < 0 ? "party_mole_bomb" : value > 1 ? "party_mole_gold" : "party_mole", new Location(w(), h[0] + 0.5, Y + 0.9, h[1] + 0.5, rnd.nextInt(360), 0), 1.3f);
        body.setTeleportDuration(4);
        displays.add(body);
        TextDisplay tag = text(h[0] + 0.5, Y + 2.5, h[1] + 0.5, 1.2f, Text.mm(value < 0 ? "<red><bold>" + value : value > 1 ? "<gold><bold>+" + value : "<green><bold>+" + value));
        moles.add(new Mole(h[0], h[1], value, ticks() - life, tag, body));
        Location l = new Location(w(), h[0] + 0.5, Y + 1.2, h[1] + 0.5);
        w().spawnParticle(Particle.BLOCK, l, 12, 0.4, 0.2, 0.4, Material.COARSE_DIRT.createBlockData());
        w().playSound(l, Sound.BLOCK_GRAVEL_BREAK, 0.6f, 1.3f);
    }

    private void hide(Mole m) {
        g.put(m.x, Y + 1, m.z, "air");
        m.tag.remove();
        m.body.remove();
        displays.remove(m.tag);
        displays.remove(m.body);
    }

    /** A left click on a block. True when this game used it. */
    boolean click(Player p, Block b) {
        if (g.micro != PartyGames.Micro.MOLES || b.getY() != Y + 1) return false;
        for (Iterator<Mole> it = moles.iterator(); it.hasNext(); ) {
            Mole m = it.next();
            if (m.x != b.getX() || m.z != b.getZ()) continue;
            it.remove();
            hide(m);
            Location l = b.getLocation().add(0.5, 0.5, 0.5);
            if (m.value < 0) {
                w().spawnParticle(Particle.EXPLOSION, l, 1);
                w().playSound(l, Sound.ENTITY_GENERIC_EXPLODE, 0.7f, 1.4f);
                p.setVelocity(p.getLocation().toVector().subtract(l.toVector()).setY(0).add(new Vector(0.01, 0, 0)).normalize().multiply(0.8).setY(0.45));
            } else w().spawnParticle(Particle.CRIT, l, 14, 0.3, 0.3, 0.3, 0.2);
            give(p, m.value);
            return true;
        }
        return false;
    }

    // ---------------------------------------------------------------- the dive

    private static final int TOP = 25;
    int bullX, bullZ;

    private void newBull() {
        double a = rnd.nextDouble() * Math.PI * 2, r = 4 + rnd.nextDouble() * 4;
        bullX = (int) Math.round(Math.cos(a) * r);
        bullZ = (int) Math.round(Math.sin(a) * r);
        for (int x = -11; x <= 11; x++) for (int z = -11; z <= 11; z++) {
            double d = Math.hypot(x - bullX, z - bullZ);
            g.put(x, Y, z, d < 0.6 ? "gold_block" : d < 2.3 ? "red_concrete" : d < 4.3 ? "white_concrete" : d < 6.4 ? "light_blue_concrete" : "gray_concrete");
        }
    }

    private Location onTower() {
        return at(rnd.nextInt(3) - 0.5, Y + TOP + 1, rnd.nextInt(3) - 0.5, rnd.nextInt(360));
    }

    private void diveTick() {
        if (elapsed() > 0 && elapsed() % 180 == 0) {
            newBull();
            for (Player p : g.onlinePlaying()) {
                p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_PLING, 1f, 0.7f);
                title(p, "", Lang.t(p, "pg.dive.moved"), 25);
            }
        }
        for (Player p : in()) {
            Location l = p.getLocation();
            if (l.getY() > Y + 1.6 || !((Entity) p).isOnGround()) continue;
            int value = switch (w().getBlockAt(l.getBlockX(), Y, l.getBlockZ()).getType()) {
                case GOLD_BLOCK -> 10;
                case RED_CONCRETE -> 5;
                case WHITE_CONCRETE -> 3;
                case LIGHT_BLUE_CONCRETE -> 1;
                default -> 0;
            };
            w().spawnParticle(value >= 5 ? Particle.HAPPY_VILLAGER : Particle.CLOUD, l.add(0, 0.3, 0), 14, 0.5, 0.2, 0.5, 0.02);
            if (value > 0) give(p, value);
            else p.sendActionBar(Text.mm(Lang.t(p, "pg.dive.miss")));
            p.teleport(onTower());
            p.setFallDistance(0);
        }
    }

    // ---------------------------------------------------------------- sums

    private static final String[] QUARTERS = {"red", "blue", "lime", "yellow"};
    /** Which of the quarters has the right answer. */
    int rightQuarter;
    /** The quarter they stand in and since when. */
    private final Map<UUID, int[]> arrived = new HashMap<>();
    private final List<TextDisplay> numbers = new ArrayList<>();
    private TextDisplay question;

    private static int quarter(Location l) {
        int x = l.getBlockX(), z = l.getBlockZ();
        if (Math.abs(x) <= 1 || Math.abs(z) <= 1 || Math.abs(x) > 11 || Math.abs(z) > 11) return -1;
        return (x > 0 ? 1 : 0) + (z > 0 ? 2 : 0);
    }

    static double quarterX(int q) { return (q & 1) == 1 ? 7 : -6; }
    static double quarterZ(int q) { return (q & 2) == 2 ? 7 : -6; }

    /** The floor in four colours with a white cross between them; only quarter {@code only} when it isn't -1. */
    private void paintQuarters(int only) {
        for (int x = -11; x <= 11; x++) for (int z = -11; z <= 11; z++) {
            int q = Math.abs(x) <= 1 || Math.abs(z) <= 1 ? -1 : (x > 0 ? 1 : 0) + (z > 0 ? 2 : 0);
            g.put(x, Y, z, only >= 0 && q != only ? "air" : q < 0 ? "white_concrete" : QUARTERS[q] + "_concrete");
        }
    }

    private void newSum() {
        int a, b, c, right;
        String text;
        if (stage < 2) {
            a = 4 + rnd.nextInt(16);
            b = 3 + rnd.nextInt(15);
            right = a + b;
            text = a + " + " + b;
        } else if (stage < 4) {
            a = 25 + rnd.nextInt(60);
            b = 6 + rnd.nextInt(18);
            boolean plus = rnd.nextBoolean();
            right = plus ? a + b : a - b;
            text = a + (plus ? " + " : " - ") + b;
        } else if (stage < 6) {
            a = 3 + rnd.nextInt(7);
            b = 3 + rnd.nextInt(7);
            right = a * b;
            text = a + " × " + b;
        } else {
            a = 3 + rnd.nextInt(7);
            b = 3 + rnd.nextInt(7);
            c = 2 + rnd.nextInt(9);
            boolean plus = rnd.nextBoolean();
            right = a * b + (plus ? c : -c);
            text = a + " × " + b + (plus ? " + " : " - ") + c;
        }
        Set<Integer> answers = new HashSet<>(Set.of(right));
        int[] off = {1, -1, 2, -2, 3, -3, 10, -10};
        int[] shown = new int[4];
        rightQuarter = rnd.nextInt(4);
        for (int i = 0; i < 4; i++) {
            int v = right;
            while (i != rightQuarter && (v < 0 || answers.contains(v))) v = right + off[rnd.nextInt(off.length)];
            answers.add(v);
            shown[i] = v;
        }
        if (question == null) {
            question = text(0.5, Y + 6, 0.5, 6, Component.empty());
            for (int i = 0; i < 4; i++) numbers.add(text(quarterX(i), Y + 3, quarterZ(i), 6, Component.empty()));
        }
        question.text(Text.mm("<yellow><bold>" + text + " = ?"));
        for (int i = 0; i < 4; i++) numbers.get(i).text(Text.mm("<white><bold>" + shown[i]));
        arrived.clear();
        step = 0;
        stepTicks = Math.max(70, 120 - stage * 5);
        for (Player p : g.onlinePlaying()) {
            title(p, "<yellow><bold>" + text + " = ?", "", 40);
            p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_BELL, 1f, 1.5f);
        }
    }

    private void sumsTick() {
        if (step == 0) {
            for (Player p : in()) {
                int q = quarter(p.getLocation());
                int[] was = arrived.get(p.getUniqueId());
                if (was == null || was[0] != q) arrived.put(p.getUniqueId(), new int[]{q, ticks()});
            }
            if (stepTicks <= 60 && stepTicks % 20 == 0) sound(Sound.BLOCK_NOTE_BLOCK_HAT, 1f, 1.6f);
        }
        if (--stepTicks > 0) return;
        if (step == 0) {
            int first = arrived.values().stream().filter(a -> a[0] == rightQuarter).mapToInt(a -> a[1]).max().orElse(-1);
            for (Player p : in()) {
                int[] a = arrived.get(p.getUniqueId());
                if (a != null && a[0] == rightQuarter) give(p, a[1] == first ? 3 : 2);
            }
            paintQuarters(rightQuarter);
            sound(Sound.BLOCK_GLASS_BREAK, 1f, 0.8f);
            step = 1;
            stepTicks = 35;
            return;
        }
        stage++;
        paintQuarters(-1);
        newSum();
    }

    // ---------------------------------------------------------------- lasers

    static final int LIVES = 3;
    private final List<Beam> beams = new ArrayList<>();
    private boolean alongX;
    private int left;

    /** A beam from wall to wall ({@code alongX}: it lies along x and moves along z): low ones to jump, high ones to duck. */
    static final class Beam {
        BlockDisplay shown;
        boolean alongX, high;
        int dir;
        double pos, speed;
    }

    List<Beam> beams() { return beams; }

    private void lasersTick() {
        int e = elapsed();
        if (--stepTicks <= 0) {
            boolean echo = !beams.isEmpty() && e > 400 && rnd.nextInt(3) == 0;
            Beam b = new Beam();
            b.high = echo ? !beams.getLast().high : rnd.nextInt(5) < 2;
            b.dir = echo ? beams.getLast().dir : rnd.nextBoolean() ? 1 : -1;
            b.alongX = alongX;
            b.speed = 0.22 + e / 1200.0 * 0.32;
            b.pos = -b.dir * 11.4;
            float y = b.high ? 1.55f : 0.3f;
            b.shown = box(0.5 + (alongX ? 0 : b.pos), Y + 1, 0.5 + (alongX ? b.pos : 0), b.high ? Material.LIGHT_BLUE_CONCRETE : Material.ORANGE_CONCRETE,
                    alongX ? new Vector3f(-11.5f, y, -0.12f) : new Vector3f(-0.12f, y, -11.5f), alongX ? new Vector3f(23, 0.22f, 0.24f) : new Vector3f(0.24f, 0.22f, 23));
            beams.add(b);
            sound(Sound.BLOCK_BEACON_POWER_SELECT, 0.35f, b.high ? 2f : 1.2f);
            stepTicks = Math.max(18, 46 - e / 36);
            // the other pair of walls takes over now and then, once the floor is clear
            if (--left <= 0) {
                left = 3 + rnd.nextInt(4);
                alongX = !alongX;
                stepTicks = (int) (23 / b.speed) + 5;
            }
        }
        List<Player> all = in();
        for (Iterator<Beam> it = beams.iterator(); it.hasNext(); ) {
            Beam b = it.next();
            double old = b.pos;
            b.pos += b.dir * b.speed;
            if (Math.abs(b.pos) > 11.5) {
                it.remove();
                b.shown.remove();
                displays.remove(b.shown);
                continue;
            }
            b.shown.teleport(new Location(w(), 0.5 + (b.alongX ? 0 : b.pos), Y + 1, 0.5 + (b.alongX ? b.pos : 0)));
            for (Player p : all) {
                Location l = p.getLocation(), was = spot.get(p.getUniqueId());
                if (was == null) continue;
                // the one moment it goes through them decides
                double before = (b.alongX ? was.getZ() : was.getX()) - 0.5 - old, now = (b.alongX ? l.getZ() : l.getX()) - 0.5 - b.pos;
                if (before == 0 || before * now > 0) continue;
                double feet = l.getY() - Y - 1;
                if (b.high ? feet + p.getHeight() < 1.62 || feet > 1.77 : feet > 0.45) continue;
                hurt(p);
            }
        }
        for (Player p : all) spot.put(p.getUniqueId(), p.getLocation());
    }

    private void hurt(Player p) {
        if (!g.in.contains(p.getUniqueId())) return;
        int n = hits.merge(p.getUniqueId(), 1, Integer::sum);
        w().spawnParticle(Particle.ELECTRIC_SPARK, p.getLocation().add(0, 1, 0), 25, 0.3, 0.6, 0.3, 0.1);
        p.playSound(p.getLocation(), Sound.ENTITY_PLAYER_HURT, 1f, 1f);
        if (n >= LIVES) {
            g.out(p);
            return;
        }
        title(p, "", "<red>" + "❤ ".repeat(LIVES - n) + "<dark_gray>" + "❤ ".repeat(n), 25);
    }

    // ---------------------------------------------------------------- trampolines

    private final List<Star> stars = new ArrayList<>();

    record Star(ItemDisplay shown, double x, double y, double z, int value) {}

    List<Star> stars() { return stars; }

    /** The higher it hangs, the more it is worth. */
    private void newStar() {
        int r = rnd.nextInt(100), value = r < 45 ? 1 : r < 80 ? 2 : 5;
        double x = rnd.nextInt(21) - 10 + 0.5, z = rnd.nextInt(21) - 10 + 0.5, y = Y + 1 + (value == 1 ? 3.2 : value == 2 ? 5 : 6.8) + rnd.nextDouble() * 0.6;
        ItemDisplay shown = g.show(value == 1 ? "dis_coin_silver" : value == 2 ? "dis_coin_gold" : "xmas_star", new Location(w(), x, y, z), value == 5 ? 1.5f : 1);
        shown.setBillboard(Display.Billboard.VERTICAL);
        shown.setGlowing(value == 5);
        displays.add(shown);
        stars.add(new Star(shown, x, y, z, value));
    }

    private void starsTick() {
        int taken = 0;
        List<Player> all = in();
        for (Iterator<Star> it = stars.iterator(); it.hasNext(); ) {
            Star s = it.next();
            for (Player p : all) {
                Location l = p.getLocation();
                if (Math.hypot(l.getX() - s.x, l.getZ() - s.z) > 1.3 || Math.abs(l.getY() + 1 - s.y) > 1.5) continue;
                it.remove();
                s.shown.remove();
                displays.remove(s.shown);
                w().spawnParticle(Particle.FIREWORK, s.x, s.y, s.z, 10, 0.2, 0.2, 0.2, 0.06);
                give(p, s.value);
                taken++;
                break;
            }
        }
        while (taken-- > 0) newStar();
    }

    // ---------------------------------------------------------------- tug of war

    /** Where the ribbon is: at -8 red has won, at 8 blue. */
    private double rope;
    private BlockDisplay marker;

    private void buildRope() {
        for (int x = -15; x <= 15; x++) for (int z = -2; z <= 2; z++) {
            boolean pool = Math.abs(x) <= 2;
            if (pool) {
                g.put(x, Y - 3, z, "mud");
                g.put(x, Y - 2, z, "water");
                g.put(x, Y - 1, z, "water");
            } else {
                g.put(x, Y, z, Math.abs(z) == 2 ? "white_concrete" : x < 0 ? "red_concrete" : "blue_concrete");
                if (Math.abs(x) == 3) for (int y = Y - 3; y < Y; y++) g.put(x, y, z, "packed_mud");
            }
        }
        for (int x = -3; x <= 3; x++) for (int z : new int[]{-3, 3}) for (int y = Y - 3; y <= Y; y++) g.put(x, y, z, "packed_mud");
        teams();
    }

    private void tugTick() {
        if (over) {
            stepTicks--;
            return;
        }
        if (marker != null) marker.teleport(new Location(w(), 0.5 + rope, Y + 2, 0.5));
        if (ticks() % 10 == 0) for (Player p : in()) {
            int n = (int) Math.round((rope + 8) / 16 * 20);
            p.sendActionBar(Text.mm("<red>" + "|".repeat(Math.max(0, Math.min(20, 20 - n))) + "<yellow><bold>◆</bold><blue>" + "|".repeat(Math.max(0, Math.min(20, n)))));
        }
        if (Math.abs(rope) < 8) return;
        over = true;
        stepTicks = 40;
        won = rope > 0 ? 1 : 0;
        // the ones who lost fly into the mud
        for (Player p : in()) {
            if (team.getOrDefault(p.getUniqueId(), -1) == won) {
                title(p, "<green><bold>" + Lang.t(p, "pg.tug.won"), "", 40);
                continue;
            }
            double to = 0.5 - p.getLocation().getX();
            p.setVelocity(new Vector(Math.signum(to) * Math.min(1.5, 0.3 + Math.abs(to) * 0.09), 0.5, 0));
            title(p, "<red><bold>" + Lang.t(p, "pg.tug.lost"), "", 40);
            p.playSound(p.getLocation(), Sound.ENTITY_PLAYER_SPLASH, 1f, 0.8f);
        }
    }

    /** Shift went down: a pull on the rope, or the start of a catch. */
    void sneak(Player p) {
        UUID u = p.getUniqueId();
        if (g.micro == PartyGames.Micro.TUG && !over && team.containsKey(u)) {
            Integer last = cooldown.get(u);
            if (last != null && last - ticks() < 2) return;
            cooldown.put(u, ticks());
            int t = team.get(u);
            // a smaller team pulls as hard as a bigger one, and everything counts more as time goes by
            rope += (t == 1 ? 1 : -1) * 0.32 * (1 + elapsed() / 350.0) / Math.max(1, left(t));
            p.playSound(p.getLocation(), Sound.ITEM_LEAD_TIED, 0.6f, 0.8f + rnd.nextFloat() * 0.4f);
        } else if (g.micro == PartyGames.Micro.DODGE) {
            Integer last = cooldown.get(u);
            if (last == null || last - ticks() >= 30) cooldown.put(u, ticks());
        }
    }

    /** Whoever holds the rope stays where they are. */
    boolean frozen(Player p) {
        return g.micro == PartyGames.Micro.TUG && !over && g.in.contains(p.getUniqueId());
    }

    // ---------------------------------------------------------------- dodgeball

    private void dodgeTick() {
        for (Player p : in()) {
            Location l = p.getLocation();
            int t = team.getOrDefault(p.getUniqueId(), 0);
            // everybody stays in their own half
            if (t == 0 ? l.getX() > 0.1 : l.getX() < 0.9) {
                l.setX(t == 0 ? -0.2 : 1.2);
                p.teleport(l);
                p.setVelocity(new Vector(t == 0 ? -0.2 : 0.2, 0, 0));
            }
            if (ticks() % (elapsed() > 35 * 20 ? 14 : 26) != 0) continue;
            ItemStack s = p.getInventory().getItem(0);
            int n = s == null || s.getType() != Material.SNOWBALL ? 0 : s.getAmount();
            if (n < 3) p.getInventory().setItem(0, new ItemStack(Material.SNOWBALL, n + 1));
        }
        if (g.onlinePlaying().size() > 1 && (left(0) == 0 || left(1) == 0)) over = true;
    }

    /** A ball hit somebody. True when handled. */
    boolean projectile(Player shooter, ProjectileHitEvent e) {
        if (g.micro != PartyGames.Micro.DODGE) return false;
        if (!(e.getHitEntity() instanceof Player v) || !g.in.contains(v.getUniqueId()) || team.get(v.getUniqueId()) == team.get(shooter.getUniqueId())) return true;
        Integer ready = cooldown.get(v.getUniqueId());
        if (v.isSneaking() && ready != null && ready - ticks() <= 10) {
            // ducked at the right moment: the ball is caught and the thrower is the one who goes
            w().playSound(v.getLocation(), Sound.ENTITY_ITEM_PICKUP, 1f, 0.7f);
            for (Player o : g.onlinePlaying()) Lang.msg(o, "pg.dodge.caught", Disguise.shown(v), Disguise.shown(shooter));
            Sfx.play(v, Sfx.COIN, 0.8f, 1.6f);
            g.out(shooter);
        } else {
            w().spawnParticle(Particle.ITEM_SNOWBALL, v.getLocation().add(0, 1, 0), 20, 0.3, 0.5, 0.3, 0.05);
            shooter.playSound(shooter.getLocation(), Sound.ENTITY_ARROW_HIT_PLAYER, 0.8f, 1.5f);
            g.out(v);
        }
        return true;
    }

    // ---------------------------------------------------------------- hoarding

    private static final int CARRY = 3;
    final Map<UUID, int[]> base = new HashMap<>();
    final Map<UUID, Integer> carry = new HashMap<>();
    private final Map<UUID, TextDisplay> tags = new HashMap<>();

    /** A heap of gold in the middle and a nest for everyone along the walls. */
    private void buildNests() {
        g.floor(12, "moss_block", "spruce_fence");
        for (int x = -3; x <= 3; x++) for (int z = -3; z <= 3; z++) g.put(x, Y, z, Math.max(Math.abs(x), Math.abs(z)) == 3 ? "raw_gold_block" : "gold_block");
        int[][] places = new int[16][];
        for (int i = 0; i < 4; i++) {
            int a = -6 + i * 4;
            places[i] = new int[]{a, -10};
            places[4 + i] = new int[]{10, a};
            places[8 + i] = new int[]{-a, 10};
            places[12 + i] = new int[]{-10, -a};
        }
        List<Player> all = g.onlinePlaying();
        for (int i = 0; i < all.size() && i < 16; i++) {
            int[] b = places[i * 16 / Math.max(1, Math.min(16, all.size()))];
            base.put(all.get(i).getUniqueId(), b);
            for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) g.put(b[0] + dx, Y, b[1] + dz, DYES[i % DYES.length] + "_concrete");
            tags.put(all.get(i).getUniqueId(), text(b[0] + 0.5, Y + 3.4, b[1] + 0.5, 1.4f, Component.empty()));
            tag(all.get(i).getUniqueId(), Disguise.shown(all.get(i)));
        }
    }

    private void tag(UUID u, String name) {
        TextDisplay t = tags.get(u);
        if (t != null) t.text(Text.mm("<white>" + name + "\n<gold><bold>" + g.score.getOrDefault(u, 0)));
    }

    private void tag(Player p) { tag(p.getUniqueId(), Disguise.shown(p)); }

    private void hoardTick() {
        for (Player p : in()) {
            UUID u = p.getUniqueId();
            Location l = p.getLocation();
            int has = carry.getOrDefault(u, 0);
            double x = l.getX() - 0.5, z = l.getZ() - 0.5;
            if (Math.abs(x) < 3 && Math.abs(z) < 3) {
                if (has < CARRY && ticks() % 10 == 0) hold(p, has + 1);
                continue;
            }
            for (var en : base.entrySet()) {
                int[] b = en.getValue();
                if (Math.abs(x - b[0]) > 1.6 || Math.abs(z - b[1]) > 1.6) continue;
                if (en.getKey().equals(u)) {
                    if (has == 0) break;
                    hold(p, 0);
                    give(p, has);
                    tag(p);
                    break;
                }
                int there = g.score.getOrDefault(en.getKey(), 0);
                if (there <= 0 || has >= CARRY || ticks() % 14 != 0) break;
                g.score.merge(en.getKey(), -1, Integer::sum);
                hold(p, has + 1);
                Player owner = org.bukkit.Bukkit.getPlayer(en.getKey());
                if (owner != null) {
                    tag(owner);
                    owner.sendActionBar(Text.mm(Lang.t(owner, "pg.hoard.robbed", Disguise.shown(p))));
                    owner.playSound(owner.getLocation(), Sound.BLOCK_NOTE_BLOCK_BIT, 1f, 0.6f);
                }
                break;
            }
        }
    }

    private void hold(Player p, int n) {
        carry.put(p.getUniqueId(), n);
        p.getInventory().setItem(0, n == 0 ? null : new ItemStack(Material.GOLD_NUGGET, n));
        if (n == 0) return;
        p.playSound(p.getLocation(), Sound.ENTITY_ITEM_PICKUP, 0.7f, 0.8f + n * 0.2f);
        p.sendActionBar(Text.mm(Lang.t(p, n == CARRY ? "pg.hoard.full" : "pg.hoard.carry", n, CARRY)));
    }

    /** A punch between two players still in. True when this game decides it. */
    boolean melee(Player a, Player v, EntityDamageEvent e) {
        if (g.micro != PartyGames.Micro.HOARD) return false;
        // a push, and a nugget falls into the other one's hands
        e.setDamage(0);
        int has = carry.getOrDefault(v.getUniqueId(), 0), mine = carry.getOrDefault(a.getUniqueId(), 0);
        if (has > 0) {
            hold(v, has - 1);
            if (mine < CARRY) hold(a, mine + 1);
        }
        return true;
    }

    // ---------------------------------------------------------------- the cook

    private static final Material[] FOOD = {Material.BREAD, Material.COOKED_BEEF, Material.CARROT, Material.APPLE, Material.COD, Material.CAKE, Material.HONEY_BOTTLE, Material.PUMPKIN_PIE};
    /** Which food lies on which of the eight barrels. */
    private final Integer[] lies = {0, 1, 2, 3, 4, 5, 6, 7};
    private final List<ItemDisplay> stands = new ArrayList<>();
    /** What is still missing, how long the order was, and how many they have done. */
    final Map<UUID, List<Integer>> order = new HashMap<>();
    private final Map<UUID, int[]> orders = new HashMap<>();

    static int standX(int i) { return (int) Math.round(Math.cos(Math.toRadians(i * 45)) * 9); }
    static int standZ(int i) { return (int) Math.round(Math.sin(Math.toRadians(i * 45)) * 9); }

    int standOf(int food) { return Arrays.asList(lies).indexOf(food); }

    private void buildKitchen() {
        g.floor(12, "white_concrete", "bricks");
        for (int x = -11; x <= 11; x++) for (int z = -11; z <= 11; z++) if (((x + z) & 1) == 0) g.put(x, Y, z, "light_gray_concrete");
        for (int x = -2; x <= 2; x++) for (int z = -2; z <= 2; z++) g.put(x, Y, z, "red_concrete");
        g.put(0, Y + 1, 0, "smoker[lit=true]");
        Collections.shuffle(Arrays.asList(lies), rnd);
        for (int i = 0; i < 8; i++) {
            g.put(standX(i), Y + 1, standZ(i), "barrel[facing=up]");
            stands.add(item(standX(i) + 0.5, Y + 2.9, standZ(i) + 0.5, 1.6f, FOOD[lies[i]], false));
        }
    }

    private void newOrder(Player p, int size) {
        List<Integer> all = new ArrayList<>(List.of(0, 1, 2, 3, 4, 5, 6, 7));
        Collections.shuffle(all, rnd);
        order.put(p.getUniqueId(), new ArrayList<>(all.subList(0, size)));
        orders.computeIfAbsent(p.getUniqueId(), k -> new int[2])[0] = size;
        showOrder(p);
    }

    /** What is still to be fetched lies in their hotbar. */
    private void showOrder(Player p) {
        p.getInventory().clear();
        List<Integer> l = order.get(p.getUniqueId());
        if (l.isEmpty()) p.getInventory().setItem(4, PartyGames.named(Material.SMOKER, Lang.t(p, "pg.orders.bring")));
        else for (int i = 0; i < l.size(); i++) p.getInventory().setItem(i, new ItemStack(FOOD[l.get(i)]));
    }

    private void ordersTick() {
        if (elapsed() == g.micro.seconds * 10) {
            // half way through somebody tidied up
            Collections.shuffle(Arrays.asList(lies), rnd);
            for (int i = 0; i < 8; i++) stands.get(i).setItemStack(new ItemStack(FOOD[lies[i]]));
            for (Player p : g.onlinePlaying()) {
                title(p, "<gold><bold>" + Lang.t(p, "pg.orders.moved"), "", 30);
                p.playSound(p.getLocation(), Sound.BLOCK_BARREL_OPEN, 1f, 0.8f);
            }
        }
        for (Player p : in()) {
            List<Integer> l = order.get(p.getUniqueId());
            if (l == null) continue;
            double x = p.getLocation().getX() - 0.5, z = p.getLocation().getZ() - 0.5;
            if (l.isEmpty()) {
                if (Math.hypot(x, z) > 2.4) continue;
                int[] n = orders.get(p.getUniqueId());
                give(p, n[0]);
                n[1]++;
                w().spawnParticle(Particle.CAMPFIRE_COSY_SMOKE, 0.5, Y + 2.2, 0.5, 4, 0.1, 0.1, 0.1, 0.02);
                newOrder(p, n[1] < 2 ? 2 : n[1] < 5 ? 3 : 4);
                continue;
            }
            for (int i = 0; i < 8; i++) {
                if (Math.hypot(x - standX(i), z - standZ(i)) > 2 || !l.remove(lies[i])) continue;
                p.playSound(p.getLocation(), Sound.ENTITY_ITEM_PICKUP, 0.8f, 1.2f);
                showOrder(p);
                if (l.isEmpty()) p.sendActionBar(Text.mm(Lang.t(p, "pg.orders.bring")));
                break;
            }
        }
    }

    // ---------------------------------------------------------------- the snake

    /** Whose body lies on which tile, and every body from its tail to its head. */
    private final Map<Integer, UUID> cell = new HashMap<>();
    private final Map<UUID, ArrayDeque<Integer>> trail = new HashMap<>();

    private static int tile(int x, int z) { return (x + 32) << 8 | (z + 32); }

    boolean taken(int x, int z) { return cell.containsKey(tile(x, z)); }

    private void clearTile(int t) {
        cell.remove(t);
        g.put((t >> 8) - 32, Y, (t & 0xFF) - 32, "birch_planks");
    }

    private void snakeTick() {
        // the body of whoever is out goes with them
        for (var it = trail.entrySet().iterator(); it.hasNext(); ) {
            var en = it.next();
            if (g.in.contains(en.getKey())) continue;
            en.getValue().forEach(this::clearTile);
            it.remove();
        }
        List<Player> all = in();
        int length = Math.min(Math.max(20, 420 / Math.max(1, all.size())), 6 + elapsed() / 9);
        for (Player p : all) {
            UUID u = p.getUniqueId();
            int x = p.getLocation().getBlockX(), z = p.getLocation().getBlockZ();
            if (Math.abs(x) > 14 || Math.abs(z) > 14) continue;
            ArrayDeque<Integer> body = trail.computeIfAbsent(u, k -> new ArrayDeque<>());
            int t = tile(x, z);
            UUID whose = cell.get(t);
            if (whose == null) {
                still.put(u, 0);
                body.addLast(t);
                cell.put(t, u);
                g.put(x, Y, z, DYES[colour(p)] + "_concrete");
                while (body.size() > length) clearTile(body.pollFirst());
                continue;
            }
            // the last few tiles are still under their own feet
            if (whose.equals(u) && neck(body, t)) {
                int s = still.merge(u, 1, Integer::sum);
                if (elapsed() < 50 || s < 20) continue;
                if (s < 45) {
                    if (s % 5 == 0) {
                        p.sendActionBar(Text.mm(Lang.t(p, "pg.snake.move")));
                        p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_HAT, 1f, 2f);
                    }
                    continue;
                }
            }
            w().spawnParticle(Particle.EXPLOSION, p.getLocation().add(0, 1, 0), 1);
            g.out(p);
        }
    }

    private static boolean neck(ArrayDeque<Integer> body, int t) {
        Iterator<Integer> it = body.descendingIterator();
        for (int i = 0; i < 4 && it.hasNext(); i++) if (it.next() == t) return true;
        return false;
    }

    // ---------------------------------------------------------------- the gale

    private final List<int[]> pillars = new ArrayList<>();
    /** Where the wind blows to. */
    int windX, windZ;

    private void buildCliff() {
        for (int x = -9; x <= 9; x++) for (int z = -9; z <= 9; z++) {
            g.put(x, Y, z, rnd.nextInt(6) == 0 ? "andesite" : "stone");
            if (Math.hypot(x, z) < 8) g.put(x, Y - 1, z, "stone");
        }
        for (int x : new int[]{-7, 0, 6}) for (int z : new int[]{-7, 0, 6}) pillars.add(new int[]{x, z});
        Collections.shuffle(pillars, rnd);
        int keep = Math.min(9, 4 + g.onlinePlaying().size() / 3);
        while (pillars.size() > keep) pillars.removeLast();
        for (int[] c : pillars) pillar(c, "mossy_cobblestone");
    }

    private void pillar(int[] c, String block) {
        for (int dx = 0; dx <= 1; dx++) for (int dz = 0; dz <= 1; dz++) for (int y = Y + 1; y <= Y + 3; y++) g.put(c[0] + dx, y, c[1] + dz, block);
    }

    /** The side the wind comes from turns red a moment before it blows. */
    private void newGale() {
        int side = rnd.nextInt(4);
        windX = side == 0 ? 1 : side == 1 ? -1 : 0;
        windZ = side == 2 ? 1 : side == 3 ? -1 : 0;
        edge("red_concrete");
        step = 0;
        stepTicks = Math.max(24, 80 - stage * 8);
        for (Player p : g.onlinePlaying()) {
            title(p, "", Lang.t(p, "pg.wind.warn"), stepTicks);
            p.playSound(p.getLocation(), Sound.ITEM_GOAT_HORN_SOUND_0, 0.5f, 1.3f);
        }
    }

    private void edge(String block) {
        for (int a = -9; a <= 9; a++) g.put(windX != 0 ? -windX * 9 : a, Y, windX != 0 ? a : -windZ * 9, block);
    }

    /** A stone within a few steps on the side the wind comes from. */
    boolean sheltered(double x, double y, double z) {
        for (double d = 0.5; d <= 3.6; d += 0.5)
            if (w().getBlockAt((int) Math.floor(x - windX * d), (int) Math.floor(y + 0.5), (int) Math.floor(z - windZ * d)).getType().isSolid()) return true;
        return false;
    }

    private void windTick() {
        if (ticks() % 2 == 0) for (int i = step == 0 ? 2 : 14; i > 0; i--) {
            double across = rnd.nextDouble() * 19 - 9, along = rnd.nextDouble() * 19 - 12;
            w().spawnParticle(Particle.CLOUD, windX != 0 ? windX * along + 0.5 : across, Y + 1.2 + rnd.nextDouble() * 2.5, windX != 0 ? across : windZ * along + 0.5, 0, windX, 0.02, windZ, step == 0 ? 0.3 : 1);
        }
        if (step == 1) {
            if (ticks() % 3 == 0) for (Player p : in()) {
                Location l = p.getLocation();
                if (l.getY() < Y + 0.5 || sheltered(l.getX(), l.getY(), l.getZ())) continue;
                double f = Math.min(1.0, 0.5 + stage * 0.06);
                p.setVelocity(new Vector(windX * f, ((Entity) p).isOnGround() ? 0.1 : -0.1, windZ * f));
            }
            if (ticks() % 12 == 0) sound(Sound.ENTITY_BREEZE_WIND_BURST, 0.5f, 0.7f);
        }
        if (--stepTicks > 0) return;
        if (step == 0) {
            step = 1;
            stepTicks = 46;
            return;
        }
        edge("stone");
        stage++;
        // the wind takes a stone with it, in the end all but one
        if (pillars.size() > (stage < 7 ? 2 : 1)) {
            int[] c = pillars.remove(rnd.nextInt(pillars.size()));
            pillar(c, "air");
            w().spawnParticle(Particle.BLOCK, c[0] + 1, Y + 2, c[1] + 1, 60, 0.6, 1, 0.6, Material.MOSSY_COBBLESTONE.createBlockData());
            sound(Sound.BLOCK_STONE_BREAK, 1f, 0.6f);
        }
        newGale();
    }

    // ---------------------------------------------------------------- football

    private ItemDisplay ball;
    /** The ball, measured from the middle of the pitch (its height from the grass). */
    double ballX, ballY, ballZ;
    private double velX, velY, velZ;
    private static final int GOALS = 5;
    private final int[] goals = new int[2];
    private int untouched;

    private void buildPitch() {
        for (int x = -19; x <= 19; x++) for (int z = -11; z <= 11; z++) {
            boolean goal = Math.abs(x) >= 17 && Math.abs(z) <= 3;
            if (Math.abs(x) > 17 && Math.abs(z) > 4) continue;
            if (Math.abs(x) <= 16 && Math.abs(z) <= 10) {
                boolean line = x == 0 || Math.abs(Math.hypot(x, z) - 4) < 0.5;
                g.put(x, Y, z, line ? "white_concrete" : Math.floorMod(x, 8) < 4 ? "lime_concrete" : "green_concrete");
                continue;
            }
            String side = x < 0 ? "red" : "blue";
            g.put(x, Y, z, goal ? side + "_concrete" : "white_concrete");
            if (goal && Math.abs(x) < 19) {
                // the net over the goal, and nothing gets over the bar
                g.put(x, Y + 5, z, side + "_stained_glass");
                if (Math.abs(x) == 17) for (int y = Y + 6; y <= Y + 9; y++) g.put(x, y, z, "barrier");
                continue;
            }
            boolean net = Math.abs(x) >= 17 && Math.abs(z) <= 4;
            for (int y = Y + 1; y <= (net ? Y + 5 : Y + 9); y++) g.put(x, y, z, net ? side + "_stained_glass" : y == Y + 1 ? "white_concrete" : "barrier");
            if (net && Math.abs(x) == 17) for (int y = Y + 6; y <= Y + 9; y++) g.put(x, y, z, "barrier");
        }
        teams();
    }

    private Location kickOff(Player p) {
        int t = team.getOrDefault(p.getUniqueId(), 0), k = row(p);
        double x = 6 + k / 4 * 5, z = new double[]{0, -4, 4, 8}[k % 4];
        return at(t == 0 ? 0.5 - x : 0.5 + x, Y + 1, z + 0.5, t == 0 ? -90 : 90);
    }

    /** The ball back to the middle. */
    private void centre() {
        ballX = ballY = ballZ = velX = velY = velZ = 0;
        untouched = 0;
        stepTicks = 20;
    }

    private void footballTick() {
        if (over) {
            stepTicks--;
            return;
        }
        if (ball == null) return;
        List<Player> all = in();
        if (stepTicks > 0) stepTicks--;
        else {
            for (Player p : all) {
                Location l = p.getLocation(), was = spot.getOrDefault(p.getUniqueId(), l);
                double dx = ballX - (l.getX() - 0.5), dz = ballZ - (l.getZ() - 0.5), d = Math.hypot(dx, dz);
                if (d > 1.1 || Math.abs(l.getY() - Y - 1 - ballY) > 1.7) continue;
                // running into it pushes it on, the faster the further
                double pace = Math.min(0.5, Math.hypot(l.getX() - was.getX(), l.getZ() - was.getZ())), kick = 0.14 + pace * 1.3;
                if (d < 0.05) { dx = 0.05; d = 0.05; }
                if (velX * dx / d + velZ * dz / d >= kick) continue;
                velX = dx / d * kick;
                velZ = dz / d * kick;
                if (pace > 0.2 && ballY < 0.1) velY = 0.12;
                untouched = 0;
            }
            roll();
            if (Math.abs(ballX) > 17.1) {
                goal(ballX > 0 ? 0 : 1);
                return;
            }
            if (++untouched > 200) centre();
        }
        for (Player p : all) spot.put(p.getUniqueId(), p.getLocation());
        Location to = new Location(w(), 0.5 + ballX, Y + 1.5 + ballY, 0.5 + ballZ, (float) ((ballX + ballZ) * 40 % 360), 0);
        ball.teleport(to);
    }

    private void roll() {
        velY -= 0.045;
        ballX += velX;
        ballY += velY;
        ballZ += velZ;
        if (ballY <= 0) {
            ballY = 0;
            velY = velY < -0.12 ? -velY * 0.55 : 0;
        }
        double drag = ballY > 0.02 ? 0.985 : 0.955;
        velX *= drag;
        velZ *= drag;
        boolean mouth = Math.abs(ballZ) < 3.1 && ballY < 3.3;
        if (Math.abs(ballX) > 16) {
            if (!mouth) {
                // from the side net back into the goal, from the wall back onto the pitch
                if (Math.abs(ballX) - Math.abs(velX) > 16.2) {
                    ballZ = Math.max(-3, Math.min(3, ballZ));
                    ballY = Math.min(3.2, ballY);
                    velZ *= -0.4;
                } else {
                    ballX = Math.copySign(16, ballX);
                    velX *= -0.75;
                    thud();
                }
            }
        }
        if (Math.abs(ballZ) > 10) {
            ballZ = Math.copySign(10, ballZ);
            velZ *= -0.75;
            thud();
        }
    }

    private void thud() {
        if (Math.hypot(velX, velZ) > 0.15) w().playSound(new Location(w(), ballX + 0.5, Y + 1, ballZ + 0.5), Sound.BLOCK_WOOL_HIT, 1f, 0.8f);
    }

    private void goal(int scorer) {
        goals[scorer]++;
        w().spawnParticle(Particle.FIREWORK, ballX + 0.5, Y + 2, ballZ + 0.5, 60, 0.6, 0.8, 0.6, 0.2);
        for (Player p : g.onlinePlaying()) {
            title(p, "<gold><bold>" + Lang.t(p, "pg.football.goal"), "<red><bold>" + goals[0] + "</bold> <gray>: <blue><bold>" + goals[1], 35);
            p.playSound(p.getLocation(), Sound.ENTITY_FIREWORK_ROCKET_LARGE_BLAST, 1f, 1f);
        }
        centre();
        if (goals[scorer] >= GOALS) {
            over = true;
            stepTicks = 35;
            return;
        }
        for (Player p : in()) {
            p.teleport(kickOff(p));
            spot.remove(p.getUniqueId());
        }
        stepTicks = 30;
    }

    int[] goals() { return goals; }

    /** An arm swung: a hard shot where they look when the ball is near, or an order carried out. */
    void swing(Player p) {
        if (g.micro == PartyGames.Micro.SIMON) {
            swung.add(p.getUniqueId());
            return;
        }
        if (g.micro != PartyGames.Micro.FOOTBALL || over || stepTicks > 0) return;
        Location l = p.getLocation();
        Integer last = cooldown.get(p.getUniqueId());
        if (last != null && last - ticks() < 10 || Math.hypot(ballX - l.getX() + 0.5, ballZ - l.getZ() + 0.5) > 2.6 || Math.abs(l.getY() - Y - 1 - ballY) > 2.2) return;
        cooldown.put(p.getUniqueId(), ticks());
        double yaw = Math.toRadians(l.getYaw());
        velX = -Math.sin(yaw) * 0.78;
        velZ = Math.cos(yaw) * 0.78;
        velY = 0.24 + Math.max(0, -l.getPitch()) / 90 * 0.4;
        untouched = 0;
        w().playSound(l, Sound.ENTITY_PLAYER_ATTACK_STRONG, 1f, 0.8f);
    }

    // ---------------------------------------------------------------- the shaft

    private static final int DEEP = 26;
    private final Map<UUID, Integer> shaft = new HashMap<>();

    private static int shaftX(int i) { return -8 + (i + i / 4 * 3) % 4 * 5; }
    private static int shaftZ(int i) { return -8 + (i / 4 + 1) % 4 * 5; }

    /** A glass tube for everyone, all filled with the same layers for the shovel, the pickaxe and the axe. */
    private void buildShafts() {
        String[] kinds = {"dirt", "stone", "oak_log"}, layers = new String[DEEP + 1];
        int kind = rnd.nextInt(3), run = 0;
        for (int y = DEEP; y >= 1; y--) {
            if (run-- <= 0) {
                kind = (kind + 1 + rnd.nextInt(2)) % 3;
                run = rnd.nextInt(3);
            }
            layers[y] = kinds[kind];
        }
        List<Player> all = g.onlinePlaying();
        for (int i = 0; i < all.size() && i < 16; i++) {
            shaft.put(all.get(i).getUniqueId(), i);
            int sx = shaftX(i), sz = shaftZ(i);
            for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) {
                g.put(sx + dx, Y, sz + dz, dx == 0 && dz == 0 ? "gold_block" : DYES[i] + "_concrete");
                for (int y = 1; y <= DEEP + 3; y++) {
                    if (dx != 0 || dz != 0) g.put(sx + dx, Y + y, sz + dz, y > DEEP + 2 ? "barrier" : DYES[i] + "_stained_glass");
                    else if (y <= DEEP) g.put(sx, Y + y, sz, layers[y]);
                }
            }
        }
    }

    /** May they dig this one? Only down their own shaft. */
    boolean digs(Player p, Block b) {
        Integer i = shaft.get(p.getUniqueId());
        return g.micro == PartyGames.Micro.SHAFT && i != null && b.getX() == shaftX(i) && b.getZ() == shaftZ(i) && b.getY() > Y && b.getY() <= Y + DEEP;
    }

    private void shaftTick() {
        for (Player p : in()) {
            if (g.finished(p)) continue;
            double y = p.getLocation().getY();
            g.score.put(p.getUniqueId(), (int) Math.max(0, Y + DEEP + 1 - y));
            if (y < Y + 1.3) g.finish(p);
            else if (ticks() % 5 == 0) p.sendActionBar(Text.mm(Lang.t(p, "pg.shaft.left", (int) Math.ceil(y - Y - 1))));
        }
    }

    // ---------------------------------------------------------------- falling

    /** A fall below the arena that doesn't count as out. */
    boolean fall(Player p) {
        switch (g.micro) {
            case SUMS -> {
                // no points for this one, but nobody sits the next one out
                double x = step == 1 ? quarterX(rightQuarter) : 0.5, z = step == 1 ? quarterZ(rightQuarter) : 0.5;
                p.teleport(at(x, Y + 1.1, z, p.getLocation().getYaw()));
                p.setFallDistance(0);
                p.setVelocity(new Vector());
                return true;
            }
            case SNAKE, WIND, LASERS, DODGE -> { return false; }
            case TUG, FOOTBALL, SUGAR, MOLES, SIMON, STARS, HOARD, ORDERS, DIVE, SHAFT -> {
                // these have no way down; should somebody find one, back to the start
                Location to = spawn(p, 0, g.onlinePlaying().size());
                p.teleport(to == null ? at(3.5, Y + 1, 3.5, 0) : to);
                p.setFallDistance(0);
                return true;
            }
            default -> { return false; }
        }
    }
}
