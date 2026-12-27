package eu.theredline.core.spb;

import eu.theredline.core.Lang;
import eu.theredline.core.Text;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Display;
import org.bukkit.entity.ElderGuardian;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.plugin.Plugin;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.function.IntConsumer;

/**
 * The Guardian in the middle, alive: he hovers and breathes, looks over the islands, flies up to somebody's island to
 * stare at the work, hops, dozes off, talks. Round him floats a crystal for every builder, towards their island, in the
 * colour of how well they are doing. The game tells him what happens and plays its scenes ({@link #act}) with him.
 * He has no AI: everything here moves him by hand every other tick.
 */
final class SbGuardian {
    static final String TAG = "spb_guardian";
    private static final double SIZE = 3, HOME = SpeedBuilders.Y + 6;
    /** Ticks between two moves. */
    static final int STEP = 2;

    private final Plugin plugin;
    private final World world;
    private final Random rnd = new Random();
    private final ElderGuardian body;
    /** What his eye beam ends on: the client only draws a beam towards something living. */
    private final ArmorStand aim;
    private final Map<Lang.Language, TextDisplay> bubbles = new EnumMap<>(Lang.Language.class);
    private final Map<Integer, Crystal> crystals = new HashMap<>();

    /** Where he is and where he wants to be. */
    private double x = 0.5, y = HOME + 14, z = 0.5, tx = 0.5, ty = HOME, tz = 0.5, size = SIZE, wantSize = SIZE, haste = 0.12;
    private float yaw, pitch, wantYaw, wantPitch;
    private int time, quiet, bubbleLeft, blips;
    /** How far his crystals have gone round him; 0 = each towards its island. */
    private double parade;
    private boolean beam;
    /** The scene being played instead of idling: its step gets the ticks since it began, below 0 = none. */
    private IntConsumer scene;
    private int sceneAt = -1, sceneLen;
    /** What he does by himself: whose islands he may look at (none = he just hovers), how pressing the time is. */
    private List<Location> watched = List.of();
    private boolean hurried, held;

    private static final class Crystal {
        BlockDisplay d;
        Location at;
        float turn;
        double size = 1;
        Material look;
    }

    SbGuardian(Plugin plugin, World world) {
        this.plugin = plugin;
        this.world = world;
        for (Entity e : world.getEntities()) if (e.getScoreboardTags().contains(TAG)) e.remove();
        body = world.spawn(new Location(world, x, y, z), ElderGuardian.class, g -> {
            g.setAI(false);
            g.setGravity(false);
            g.setSilent(true);
            g.setInvulnerable(true);
            g.setPersistent(false);
            g.setRemoveWhenFarAway(false);
            g.addScoreboardTag(TAG);
            g.customName(Text.mm("<dark_aqua><bold>GUARDIAN"));
            g.setCustomNameVisible(true);
            scale(g, SIZE);
        });
        // (not invulnerable: a mob won't take such a thing for a target; the game stops all damage here anyway)
        aim = world.spawn(new Location(world, 0.5, HOME, 0.5), ArmorStand.class, a -> {
            a.setVisible(false);
            a.setMarker(true);
            a.setGravity(false);
            a.setSilent(true);
            a.setPersistent(false);
            a.addScoreboardTag(TAG);
        });
        for (Lang.Language l : Lang.Language.values()) bubbles.put(l, world.spawn(mouth(), TextDisplay.class, t -> {
            t.setPersistent(false);
            t.setVisibleByDefault(false);
            t.setBillboard(Display.Billboard.CENTER);
            t.setShadowed(true);
            t.setLineWidth(180);
            t.setTeleportDuration(STEP);
            t.setBackgroundColor(Color.fromARGB(140, 4, 30, 40));
            t.setTransformation(bubble(2.6f));
            t.addScoreboardTag(TAG);
        }));
    }

    void remove() {
        body.remove();
        aim.remove();
        bubbles.values().forEach(Entity::remove);
        crystals.values().forEach(c -> c.d.remove());
        crystals.clear();
    }

    private static void scale(ElderGuardian g, double v) {
        var a = g.getAttribute(Attribute.SCALE);
        if (a != null) a.setBaseValue(v);
    }

    /** Above his head. */
    private Location mouth() {
        return new Location(world, x, y + 2.2 * size + 1.4, z);
    }

    Location eye() {
        return new Location(world, x, y + size, z);
    }

    // ---------------------------------------------------------------- what the game says

    /** A new part of the round: which islands he looks at. */
    void watch(List<Location> islands) {
        watched = List.copyOf(islands);
        hurried = held = false;
        quiet = 0;
    }

    /** The last seconds: he throbs. */
    void hurry() {
        hurried = true;
    }

    /** Plays a scene of so many ticks; the one before ends at once. */
    void act(int ticks, IntConsumer step) {
        parade = 0;
        scene = step;
        sceneAt = 0;
        sceneLen = ticks;
    }

    /** Back over his pedestal, no beam, his own size, no scene. */
    void rest() {
        scene = null;
        sceneAt = -1;
        parade = 0;
        beamOff();
        wantSize = SIZE;
        goHome();
    }

    void goHome() {
        to(0.5, HOME, 0.5, 0.18);
        wantPitch = 0;
    }

    /** Flies towards a place; {@code haste} is the part of the way he makes every move. */
    void to(double x, double y, double z, double haste) {
        tx = x;
        ty = y;
        tz = z;
        this.haste = haste;
    }

    void grow(double size) {
        wantSize = size;
    }

    void face(Location to, boolean atOnce) {
        double dx = to.getX() - x, dz = to.getZ() - z, dy = to.getY() - (y + size);
        if (dx * dx + dz * dz > 0.5) wantYaw = (float) Math.toDegrees(Math.atan2(-dx, dz));
        wantPitch = (float) Math.max(-50, Math.min(60, Math.toDegrees(-Math.atan2(dy, Math.max(1, Math.hypot(dx, dz))))));
        if (atOnce) {
            yaw = wantYaw;
            pitch = wantPitch;
        }
    }

    /** His eye beam to a place: moved while it is on, it sweeps there and keeps heating up. */
    void beam(Location to) {
        aim.teleport(to);
        if (beam) return;
        try {
            body.setTarget(aim);
            body.setLaser(true);
            beam = true;
        } catch (RuntimeException ignored) {
            // no beam: the particles of the scenes still show it
        }
    }

    void beamOff() {
        if (!beam) return;
        beam = false;
        try {
            body.setLaser(false);
            body.setTarget(null);
        } catch (RuntimeException ignored) {
            // nothing to switch off
        }
    }

    /** One of the lines spb.say.{what}.1, 2, ... above his head, each player's in their language. */
    void say(String what, int count, Object... args) {
        String key = "spb.say." + what + "." + (1 + rnd.nextInt(count));
        bubbles.forEach((l, t) -> t.text(Text.mm("<aqua>" + Lang.t(l, key, args))));
        for (Player p : world.getPlayers()) bubbles.forEach((l, t) -> {
            if (l == Lang.of(p)) p.showEntity(plugin, t);
            else p.hideEntity(plugin, t);
        });
        bubbleLeft = 60;
        for (TextDisplay t : bubbles.values()) {
            t.setInterpolationDuration(0);
            t.setTransformation(bubble(0.3f));
        }
        voice(Sound.ENTITY_ELDER_GUARDIAN_AMBIENT, 0.5f, 1.1f + rnd.nextFloat() * 0.4f);
        babble(4 + rnd.nextInt(5));
    }

    private static Transformation bubble(float size) {
        return new Transformation(new Vector3f(), new Quaternionf(), new Vector3f(size, size, size), new Quaternionf());
    }

    /** He has a voice of his own: so many quick blips up and down. */
    private void babble(int syllables) {
        blips = syllables;
    }

    /** On every beat of the music he and the crystals give a little throb. */
    void beat() {
        if (scene != null || held) return;
        size = Math.max(size, wantSize * 1.05);
        for (Crystal c : crystals.values()) c.size = Math.max(c.size, 1.25);
    }

    /** The start of a game: he drops out of the sky into his place. */
    void arrive() {
        y = HOME + 34;
        size = SIZE * 0.6;
        act(44, t -> {
            to(0.5, HOME + (t < 26 ? 0 : Math.max(0, 3 - (t - 26) * 0.3)), 0.5, 0.2);
            wantYaw = wrap(wantYaw + 24);
            if (t < 24) world.spawnParticle(Particle.FALLING_WATER, x, y + 5, z, 20, 1.5, 3, 1.5);
            if (t != 24) return;
            size = SIZE * 1.4;
            splash();
            voice(Sound.ENTITY_GENERIC_SPLASH, 1f, 0.5f);
            voice(Sound.ENTITY_ELDER_GUARDIAN_FLOP, 1f, 0.6f);
        });
    }

    private void splash() {
        for (int i = 0; i < 48; i++) {
            double a = i * Math.PI / 24;
            world.spawnParticle(Particle.CLOUD, 0.5, SpeedBuilders.Y + 2.6, 0.5, 0, Math.cos(a), 0.15, Math.sin(a), 0.7);
        }
        world.spawnParticle(Particle.SPLASH, 0.5, SpeedBuilders.Y + 3, 0.5, 120, 3, 1, 3);
    }

    /** The music has stopped: he swells, stands dead still and his eye goes over everyone. */
    void stare() {
        rest();
        float from = yaw;
        voice(Sound.ENTITY_ELDER_GUARDIAN_CURSE, 0.35f, 1.5f);
        act(56, t -> {
            wantSize = SIZE * 1.3;
            wantPitch = 12;
            if (t >= 16) wantYaw = yaw = wrap(from + (t - 16) * 9);
            if (t % 8 == 0) {
                world.spawnParticle(Particle.DUST, eye(), 25, 2.5, 1.5, 2.5, 0, new Particle.DustOptions(Color.RED, 1.8f));
                world.playSound(eye(), Sound.BLOCK_NOTE_BLOCK_BASEDRUM, 2.5f, 0.5f);
            }
            if (t >= 54) rest();
        });
    }

    void voice(Sound s, float volume, float pitch) {
        for (Player p : world.getPlayers()) p.playSound(p.getLocation(), s, volume, pitch);
    }

    // ---------------------------------------------------------------- the crystals

    /** A crystal for the builder of an island in this direction. */
    void crystal(int plot, Location island) {
        Crystal c = new Crystal();
        Vector v = island.toVector().subtract(new Vector(0.5, 0, 0.5)).setY(0).normalize().multiply(6.4);
        c.at = new Location(world, 0.5 + v.getX(), HOME + 3, 0.5 + v.getZ());
        c.look = Material.SEA_LANTERN;
        c.d = world.spawn(c.at, BlockDisplay.class, d -> {
            d.setBlock(c.look.createBlockData());
            d.setPersistent(false);
            d.setTeleportDuration(10);
            d.setInterpolationDuration(10);
            d.setBrightness(new Display.Brightness(15, 15));
            d.addScoreboardTag(TAG);
        });
        turn(c);
        crystals.put(plot, c);
    }

    /** How well the builder of this island is doing, 0-100; below 0: nothing known yet. */
    void score(int plot, int acc) {
        Crystal c = crystals.get(plot);
        if (c == null) return;
        Material m = acc < 0 ? Material.SEA_LANTERN : acc < 40 ? Material.REDSTONE_BLOCK : acc < 75 ? Material.ORANGE_CONCRETE : acc < 100 ? Material.GOLD_BLOCK : Material.EMERALD_BLOCK;
        if (m == c.look) return;
        c.look = m;
        c.d.setBlock(m.createBlockData());
        c.d.setGlowing(acc >= 100);
        c.d.setGlowColorOverride(Color.LIME);
        c.size = 1.7;
        world.spawnParticle(Particle.END_ROD, c.at, 6, 0.3, 0.3, 0.3, 0.02);
    }

    /** The builder is out: their crystal bursts. */
    void shatter(int plot) {
        Crystal c = crystals.remove(plot);
        if (c == null) return;
        world.spawnParticle(Particle.BLOCK, c.at, 40, 0.4, 0.4, 0.4, 0.1, Material.REDSTONE_BLOCK.createBlockData());
        world.playSound(c.at, Sound.BLOCK_AMETHYST_CLUSTER_BREAK, 2f, 0.6f);
        c.d.remove();
    }

    private void turn(Crystal c) {
        // a cube standing on its corner, turning round itself
        Quaternionf q = new Quaternionf().rotateY(c.turn).rotateX((float) Math.toRadians(35.26)).rotateZ((float) Math.toRadians(45));
        float s = (float) c.size;
        Vector3f half = q.transform(new Vector3f(-s / 2, -s / 2, -s / 2));
        c.d.setInterpolationDelay(0);
        c.d.setTransformation(new Transformation(half, q, new Vector3f(s, s, s), new Quaternionf()));
    }

    // ---------------------------------------------------------------- every other tick

    void tick() {
        if (!body.isValid()) return;
        time += STEP;
        if (scene != null) {
            int at = sceneAt;
            sceneAt += STEP;
            scene.accept(at);
            if (scene != null && sceneAt > sceneLen && at >= sceneLen) scene = null;
        } else idle();
        double hover = scene == null ? Math.sin(time / 11.0) * 0.5 : 0;
        x += (tx - x) * haste;
        y += (ty - y) * haste;
        z += (tz - z) * haste;
        float turn = wrap(wantYaw - yaw);
        yaw = wrap(yaw + (Math.abs(turn) < 2 ? turn : turn * 0.35f));
        pitch += (wantPitch - pitch) * 0.35f;
        if (Math.abs(size - wantSize) > 0.01) {
            size += (wantSize - size) * 0.3;
            scale(body, size);
        }
        Location l = new Location(world, x, y + hover, z, yaw, pitch);
        body.teleport(l);
        body.setBodyYaw(yaw);
        if (blips > 0 && time % 4 < STEP) {
            blips--;
            voice(Sound.BLOCK_NOTE_BLOCK_COW_BELL, 0.18f, 0.55f + rnd.nextFloat() * 0.5f);
        }
        if (bubbleLeft > 0) {
            Location m = mouth();
            // (a tick after it was made small: it pops up)
            if (bubbleLeft == 58) for (TextDisplay t : bubbles.values()) {
                t.setInterpolationDelay(0);
                t.setInterpolationDuration(4);
                t.setTransformation(bubble(2.6f));
            }
            boolean over = (bubbleLeft -= STEP) <= 0;
            for (TextDisplay t : bubbles.values()) {
                t.teleport(m);
                if (over) for (Player p : world.getPlayers()) p.hideEntity(plugin, t);
            }
        }
        if (time % 10 == 0) for (Crystal c : crystals.values()) {
            c.turn += hurried ? 1.5f : 0.6f;
            c.size += (1 - c.size) * 0.5;
            turn(c);
            double cos = Math.cos(parade), sin = Math.sin(parade), dx = c.at.getX() - 0.5, dz = c.at.getZ() - 0.5;
            c.d.teleport(new Location(world, 0.5 + dx * cos - dz * sin, c.at.getY() + Math.sin(time / 16.0 + c.at.getX()) * 0.5, 0.5 + dx * sin + dz * cos));
        }
        if (time % 6 == 0) world.spawnParticle(Particle.BUBBLE_POP, x, y + size, z, 2, size * 0.6, size * 0.5, size * 0.6, 0.02);
    }

    private static float wrap(float a) {
        a %= 360;
        return a > 180 ? a - 360 : a < -180 ? a + 360 : a;
    }

    /** Between the scenes: looks from island to island, and every few seconds does something of his own. */
    private void idle() {
        if (held) return;
        if (hurried && time % 20 < STEP) {
            size = SIZE * 1.12;
            wantSize = SIZE;
            world.spawnParticle(Particle.DUST, eye(), 30, 3, 2, 3, 0, new Particle.DustOptions(Color.RED, 1.6f));
        }
        if (watched.isEmpty()) {
            wantYaw = wrap(wantYaw + 1.5f);
            wantPitch = 10;
            return;
        }
        if ((quiet -= STEP) > 0) return;
        Location who = watched.get(rnd.nextInt(watched.size()));
        quiet = 36 + rnd.nextInt(30);
        switch (rnd.nextInt(hurried ? 4 : 13)) {
            case 0, 1 -> visit(who);
            case 5 -> hop();
            case 6 -> doze();
            case 7 -> dizzy();
            case 8 -> sing();
            case 9 -> peekaboo();
            case 10 -> juggle();
            case 11 -> bubbles();
            default -> {
                goHome();
                face(who, false);
            }
        }
    }

    // ---------------------------------------------------------------- his little scenes

    /** Flies up to an island (stays well off the building place) and stares, slowly shaking or nodding his head. */
    void visit(Location island) {
        double d = Math.hypot(island.getX() - 0.5, island.getZ() - 0.5), k = 11 / Math.max(1, d);
        boolean no = rnd.nextBoolean();
        act(76, t -> {
            if (t == 26 || t == 34) world.playSound(eye(), Sound.ENTITY_FOX_SNIFF, 2f, 0.5f);
            if (t == 48) {
                world.playSound(eye(), no ? Sound.ENTITY_VILLAGER_NO : Sound.ENTITY_VILLAGER_YES, 2f, 0.5f);
                babble(3);
            }
            if (t < 56) {
                to(0.5 + (island.getX() - 0.5) * k, SpeedBuilders.Y + 4.5, 0.5 + (island.getZ() - 0.5) * k, 0.16);
                face(island, false);
                if (t > 24) {
                    if (no) wantYaw = wrap(wantYaw + (float) Math.sin(t / 3.0) * 22);
                    else wantPitch += (float) Math.sin(t / 3.0) * 16;
                }
            } else goHome();
        });
    }

    /** A jump with a turn in the air. */
    void hop() {
        float from = yaw;
        act(24, t -> {
            to(0.5, HOME + Math.sin(Math.min(1, t / 20.0) * Math.PI) * 5, 0.5, 0.6);
            yaw = wrap(from + Math.min(360, t * 18));
            wantYaw = yaw;
            if (t == 0) world.playSound(eye(), Sound.ENTITY_DOLPHIN_JUMP, 2f, 0.7f);
            if (t == 22) {
                world.spawnParticle(Particle.CLOUD, 0.5, SpeedBuilders.Y + 2.5, 0.5, 30, 2, 0.1, 2, 0.05);
                world.playSound(eye(), Sound.ENTITY_DOLPHIN_SPLASH, 1.5f, 0.6f);
            }
        });
    }

    /** Nods off, sinks and starts up again. */
    void doze() {
        say("sleep", 2);
        act(80, t -> {
            if (t < 58) {
                to(0.5, HOME - Math.min(2.5, t * 0.06), 0.5, 0.2);
                wantPitch = 45 + (float) Math.sin(t / 9.0) * 8;
                if (t % 14 == 0) world.playSound(eye(), Sound.ENTITY_FOX_SLEEP, 2f, 0.5f);
            } else {
                if (t == 58) {
                    world.playSound(eye(), Sound.ENTITY_ELDER_GUARDIAN_HURT, 1.5f, 1.3f);
                    size = SIZE * 1.25;
                }
                to(0.5, HOME + 1.5, 0.5, 0.5);
                wantPitch = -10;
            }
        });
    }

    /** Chases his own tail until his head spins. */
    void dizzy() {
        act(60, t -> {
            if (t < 40) {
                if (t % 8 == 0) world.playSound(eye(), Sound.ENTITY_PLAYER_ATTACK_SWEEP, 1.5f, 0.6f + t / 50f);
                yaw = wrap(yaw + 12 + t);
                wantYaw = yaw;
                wantPitch = 25;
            } else {
                wantYaw = wrap(yaw + (float) Math.sin(t / 2.0) * 30);
                wantPitch = (float) Math.cos(t / 2.0) * 25;
                if (t % 6 == 0) world.spawnParticle(Particle.CRIT, mouth(), 10, 1, 0.2, 1, 0.1);
            }
        });
    }

    /** Sings a phrase, swaying from side to side, note after note. */
    void sing() {
        say("sing", 3);
        float to = yaw;
        int[] tune = {64, 67, 69, 72, 69, 67, 64, 60};
        act(68, t -> {
            wantYaw = wrap(to + (float) Math.sin(t / 5.0) * 28);
            wantPitch = -20 + (float) Math.cos(t / 5.0) * 12;
            if (t % 8 != 0 || t / 8 >= tune.length) return;
            world.playSound(eye(), Sound.BLOCK_NOTE_BLOCK_DIDGERIDOO, 2f, SbMusic.pitch(Sound.BLOCK_NOTE_BLOCK_DIDGERIDOO, tune[t / 8] - 24));
            world.spawnParticle(Particle.NOTE, mouth(), 3, 1.2, 0.4, 1.2, 1);
            size = SIZE * 1.08;
        });
    }

    /** Shrinks until he is hardly there, and pops up again. */
    void peekaboo() {
        act(64, t -> {
            wantSize = t < 34 ? 0.4 : SIZE;
            to(0.5, t < 34 ? HOME - 3 : HOME, 0.5, 0.3);
            if (t == 0) world.playSound(eye(), Sound.ENTITY_PUFFER_FISH_BLOW_OUT, 2.5f, 0.6f);
            if (t != 34) return;
            size = SIZE * 1.35;
            world.playSound(eye(), Sound.ENTITY_PUFFER_FISH_BLOW_UP, 3f, 0.7f);
            splash();
            say("peek", 2);
        });
    }

    /** Sends his crystals once round himself. */
    void juggle() {
        act(80, t -> {
            double part = Math.min(1, t / 70.0);
            parade = t >= 78 ? 0 : Math.PI * 2 * part * part * (3 - 2 * part);
            wantYaw = wrap(wantYaw + 10);
            wantPitch = -25;
            if (t % 10 == 0 && t < 70) world.playSound(eye(), Sound.BLOCK_AMETHYST_BLOCK_CHIME, 2f, 0.7f + t / 80f);
        });
    }

    /** Blows bubbles over the islands. */
    void bubbles() {
        act(50, t -> {
            wantPitch = -35;
            wantYaw = wrap(wantYaw + 7);
            if (t % 4 != 0) return;
            Vector v = new Location(world, 0, 0, 0, yaw, -20).getDirection();
            for (int i = 1; i < 12; i++) world.spawnParticle(Particle.BUBBLE_POP, x + v.getX() * i * 1.5, y + size + v.getY() * i, z + v.getZ() * i * 1.5, 3, 0.4, 0.4, 0.4, 0.03);
            world.playSound(eye(), Sound.BLOCK_BUBBLE_COLUMN_BUBBLE_POP, 2f, 0.7f + rnd.nextFloat() * 0.8f);
        });
    }

    /** Somebody finished without a mistake: a happy hop towards them. */
    void cheer(Location island) {
        rest();
        face(island, false);
        act(30, t -> {
            to(0.5, HOME + Math.abs(Math.sin(t / 5.0)) * 3, 0.5, 0.6);
            if (t % 6 == 0) world.spawnParticle(Particle.NOTE, mouth(), 4, 2, 0.5, 2, 1);
        });
    }

    /** Draws a long breath, then lets go; {@code bang} runs as he does. */
    void sneeze(Runnable bang) {
        beamOff();
        act(48, t -> {
            if (t < 30) {
                wantPitch = -45;
                wantSize = SIZE * (1 + t / 70.0);
                if (t % 10 == 0) world.playSound(eye(), Sound.ENTITY_PUFFER_FISH_BLOW_UP, 2f, 0.6f + t / 40f);
            } else {
                if (t == 30) {
                    pitch = wantPitch = 45;
                    size = SIZE * 0.8;
                    world.playSound(eye(), Sound.ENTITY_PANDA_SNEEZE, 3f, 0.5f);
                    voice(Sound.ENTITY_PANDA_SNEEZE, 1f, 0.6f);
                    for (int i = 0; i < 60; i++) {
                        double a = rnd.nextDouble() * Math.PI * 2;
                        world.spawnParticle(Particle.CLOUD, x, y + size, z, 0, Math.cos(a), 0.05, Math.sin(a), 1.2);
                    }
                    bang.run();
                }
                wantSize = SIZE;
                if (t > 38) wantPitch = 0;
            }
        });
    }

    /** Time is up: he leaps, turning, and roars; from here to the next round he only does what he is told. */
    void timeUp() {
        rest();
        held = true;
        float from = yaw;
        act(18, t -> {
            to(0.5, HOME + (t < 10 ? 5 : 0), 0.5, 0.45);
            yaw = wrap(from + t * 40);
            wantYaw = yaw;
            if (t == 12) {
                size = SIZE * 1.3;
                world.spawnParticle(Particle.SONIC_BOOM, eye(), 1);
                for (int i = 0; i < 40; i++) {
                    double a = i * Math.PI / 20;
                    world.spawnParticle(Particle.CLOUD, 0.5, SpeedBuilders.Y + 3, 0.5, 0, Math.cos(a), 0, Math.sin(a), 0.9);
                }
            }
        });
    }
}
