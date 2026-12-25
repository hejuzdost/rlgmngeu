package eu.theredline.core;

import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.title.Title;
import net.kyori.adventure.title.TitlePart;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.World;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Display;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerToggleSneakEvent;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.scoreboard.DisplaySlot;
import org.bukkit.scoreboard.Objective;
import org.bukkit.util.Vector;
import org.joml.Matrix4f;
import org.joml.Quaternionf;

import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

/**
 * The lobby's cinematic tour (voluntary). It opens with the player flying in on a little plane whose engine gives
 * up over the hub - a cartoon nose-dive and a crash on the plaza ("welcome!") - and then the camera goes round the
 * hub: the whole plaza, the five Redline Originals (the newest one, Roguelike Tower, with its own fanfare), every
 * minigame and world along the two arcades, the lake, the crate, the stalls, the Hall of Fame and back to the spawn.
 * Every stop has a name (title), one or two short lines on what it is (subtitle) and a practical tip (action bar);
 * the titles sit in the middle of the screen, so the camera aims a little low and what it shows stands above them.
 * The lines have to fit the screen at the biggest GUI scale: check them and the camera with tools/lobby-check (Tour).
 * Calm music plays under it all (CC0, OpenGameArt).
 * The plane, the wreck and every particle and sound are only for the one watching. Offered in a window right after
 * joining (until it is watched or turned down for good), at the guide NPC and with /tutorial; watching it to the
 * end pays 1000 coins once. Sneaking skips it.
 */
public final class LobbyTutorial implements Listener {
    public static final long REWARD = 1000;

    /** The tour's background music and how long it is (it is played again when it ends). */
    private static final String MUSIC = "music.tour";
    private static final int MUSIC_TICKS = 490;

    /** The plane's part: cruise, the engine gives up, the dive, the crash and a moment to look at the wreck. */
    private static final int SPUTTER = 62, DIVE = 110, CRASH = 150, INTRO = 200;
    /** How high above the plaza the plane flies in: well above the gate and its towers; it only drops almost straight down onto the plaza. */
    private static final double CRUISE = 60;

    /** How long the camera travels to a stop it glides to. */
    private static final int GLIDE = 18;
    /** The action bar fades after a while, so it is sent again this often. */
    private static final int BAR_EVERY = 25;

    /**
     * One stop after the plane. The camera drifts from {@code from} to {@code to} looking at {@code look} (world
     * coordinates); {@code glide} = it gets here from the stop before without a cut. The texts are tut.KEY.title, .sub,
     * .tip and, with {@code two}, .sub2 for the second half. {@code fresh} = the new game (a bigger show).
     */
    record Stop(Vector from, Vector to, Vector look, int ticks, String key, boolean two, boolean glide, boolean fresh) {}

    /** Everything one running tour holds on to. */
    private static final class Run {
        BukkitTask task;
        BossBar bar;
        final List<BlockDisplay> plane = new ArrayList<>();
        /** The stop the camera is at and the one whose texts are shown (they change halfway through a glide). */
        int stop = -1, told = -1;
    }

    private final RedlineCore plugin;
    private final Map<UUID, Run> running = new HashMap<>();
    private final CameraRig rig = new CameraRig();

    public LobbyTutorial(RedlineCore plugin) {
        this.plugin = plugin;
    }

    public boolean playing(Player p) {
        return running.containsKey(p.getUniqueId());
    }

    // ---------------------------------------------------------------- where the camera goes

    private static Vector v(double x, double y, double z) {
        return new Vector(x, y, z);
    }

    /** A lobby spot (an NPC's place) as a point: x, the height it stands at, z. */
    private static Vector spot(String name, double fallbackY) {
        double[] s = LobbyBuilder.SPOTS.get(name);
        if (s == null) return null;
        return v(s[0], s.length >= 4 ? s[3] : fallbackY, s[1]);
    }

    /** A Redline Original on its stage, from the plaza (south of it), drifting from one side to the other. */
    private static void stage(List<Stop> l, String spot, double from, double to, int ticks, String key, boolean fresh) {
        Vector s = spot(spot, LobbyBuilder.Y + 4);
        if (s != null) l.add(new Stop(s.clone().add(v(from, 2.2, 13.5)), s.clone().add(v(to, 1.8, 12)), s.clone().add(v(0, -1.3, 0)), ticks, key, true, false, fresh));
    }

    /** Somebody in an arcade or at a stall, from the front; {@code east} = they look east. */
    private static void face(List<Stop> l, String spot, boolean east, double dist, int ticks, String key, boolean two, boolean glide) {
        Vector s = spot(spot, LobbyBuilder.Y + 2);
        if (s == null) return;
        double d = east ? dist : -dist;
        l.add(new Stop(s.clone().add(v(d, 1.3, -0.9)), s.clone().add(v(d * 0.95, 1.2, 0.7)), s.clone().add(v(0, -dist * 0.15, 0)), ticks, key, two, glide && !l.isEmpty(), false));
    }

    /** The tour of the plaza after the crash (wherever its characters stand now). */
    static List<Stop> plazaStops() {
        List<Stop> l = new ArrayList<>();
        int y = LobbyBuilder.Y;
        double x = Hub.HX + 0.5, z = Hub.HZ;
        // where is what: over the spawn, towards the gate
        l.add(new Stop(v(x, y + 21, z + 36), v(x, y + 15, z + 27), v(x, y + 3, z - 14), 120, "plaza", true, false, false));
        // the Redline Originals: the middle, the right side, the left side with the new one at the end
        stage(l, "dis", -4, 3, 110, "dis", false);
        stage(l, "bubble", 4, -2, 110, "bub", false);
        stage(l, "spy", 3, -4, 110, "spy", false);
        stage(l, "tycoon", -4, 2, 110, "factory", false);
        stage(l, "tower", 5, 1, 130, "tower", true);
        // along the arcade of minigames and the one of worlds and building, from bay to bay
        String[] west = {"bw", "pvp", "ttt", "pillars", "blockparty", "pg"}, east = {"survival", "skyblock", "bb", "spb", "parkour"};
        for (int i = 0; i < west.length; i++) face(l, west[i], true, 7, 60, west[i], false, i > 0);
        for (int i = 0; i < east.length; i++) face(l, east[i], false, 7, 60, east[i], false, i > 0);
        // through its last arch to the lake
        l.add(new Stop(v(x + 66, y + 12, z + 32), v(x + 55, y + 6, z + 34), v(x + 42, y + 1, z + 37), 100, "lake", true, false, false));
        // the south: the crate, the shops, the community, the Hall of Fame
        l.add(new Stop(v(x, y + 5, z + 29), v(x, y + 3.5, z + 34), v(x, y + 1, z + HubPlaza.CRATE_Z), 100, "crate", true, false, false));
        face(l, "vip", true, 5, 120, "vip", true, false);
        face(l, "dshop", true, 5, 65, "dshop", false, true);
        face(l, "vote", true, 5, 65, "vote", false, true);
        face(l, "quests", false, 5, 70, "quests", false, false);
        face(l, "party", false, 5, 70, "party", false, true);
        l.add(new Stop(v(x, y + 5, z + HubPlaza.HALL_Z + 3.5), v(x, y + 5.5, z + HubPlaza.HALL_Z + 6), v(x, y + 3.2, z + HubPlaza.POD_Z), 85, "fame", false, false, false));
        // high over the whole plaza, then down to the spawn
        l.add(new Stop(v(x + 34, y + 50, z + 72), v(x + 14, y + 36, z + 52), v(x, y + 6, z - 8), 110, "menu", true, false, false));
        l.add(new Stop(v(x, y + 12, z + HubPlaza.SPAWN_Z + 9), v(x, y + 3.7, z + HubPlaza.SPAWN_Z + 1), v(x, y + 12, z + HubPlaza.GATE_Z), 100, "end", false, false, false));
        return l;
    }

    /** In the old island layout: round the spawn. */
    private List<Stop> islandStops() {
        int y = LobbyBuilder.Y;
        Location sp = plugin.lobby().spawn();
        double x = sp.getX(), z = sp.getZ();
        return List.of(new Stop(v(x - 20, y + 10, z), v(x, y + 10, z - 20), v(x, y, z), 110, "menu", true, false, false),
                new Stop(v(x + 6, y + 4, z + 6), v(x + 1, y + 2.6, z + 1), v(x - 10, y + 2, z - 10), 100, "end", false, false, false));
    }

    /** Where the camera is {@code k} ticks into a stop and the point it looks at. */
    static Vector[] camera(List<Stop> stops, int i, int k) {
        Stop s = stops.get(i);
        // a slow drift with a soft start and stop; after a cut with a gentle rise in the middle
        double f = k / (double) s.ticks();
        f = f * f * f * (f * (f * 6 - 15) + 10);
        Vector at = s.from().clone().add(s.to().clone().subtract(s.from()).multiply(f)), look = s.look().clone();
        if (s.glide() && i > 0) {
            if (k < GLIDE) {
                double g = k / (double) GLIDE;
                g = g * g * (3 - 2 * g);
                Stop b = stops.get(i - 1);
                at = b.to().clone().add(at.subtract(b.to()).multiply(g));
                look = b.look().clone().add(look.subtract(b.look()).multiply(g));
            }
        } else if (i + 1 >= stops.size() || !stops.get(i + 1).glide()) at.setY(at.getY() + Math.sin(f * Math.PI) * 0.6);
        return new Vector[]{at, look};
    }

    private static Location loc(World w, Vector at, Vector look) {
        Location l = new Location(w, at.getX(), at.getY(), at.getZ());
        Vector dir = look.clone().subtract(at);
        if (dir.lengthSquared() > 1e-6) l.setDirection(dir);
        return l;
    }

    // ---------------------------------------------------------------- the plane

    /** Where the plane comes down: just behind the spawn (between it and the gate in the hub). */
    private static Vector crashPoint(Location spawn) {
        return spawn.toVector().add(back(spawn).multiply(3.5));
    }

    /** The way the spawn's back faces (the plane comes in from there), flat. */
    private static Vector back(Location spawn) {
        Vector d = spawn.getDirection().setY(0);
        if (d.lengthSquared() < 1e-6) d = v(1, 0, 0);
        return d.normalize().multiply(-1);
    }

    /** One block of the plane: its corner and size in the plane's own space (+z is the nose, +y up), and whether it is the propeller. */
    private record Part(Material mat, float x, float y, float z, float w, float h, float d, boolean prop) {}

    private static final Part[] PARTS = {
            new Part(Material.WHITE_CONCRETE, -0.5f, -0.5f, -2.5f, 1f, 1f, 5f, false),          // fuselage
            new Part(Material.RED_CONCRETE, -0.55f, -0.2f, -1.2f, 1.1f, 0.25f, 3.2f, false),     // a red stripe along it
            new Part(Material.RED_CONCRETE, -0.4f, -0.4f, 2.5f, 0.8f, 0.8f, 0.45f, false),       // the nose
            new Part(Material.BLACK_CONCRETE, -0.12f, -0.12f, 2.95f, 0.24f, 0.24f, 0.2f, false), // the propeller's hub
            new Part(Material.DARK_OAK_PLANKS, -0.09f, -1.1f, 3.05f, 0.18f, 2.2f, 0.08f, true),  // the propeller
            new Part(Material.RED_CONCRETE, -3.6f, -0.12f, 0.1f, 7.2f, 0.18f, 1.3f, false),      // the wings
            new Part(Material.YELLOW_CONCRETE, -3.6f, -0.11f, 0.1f, 0.6f, 0.2f, 1.3f, false),    // wing tips
            new Part(Material.YELLOW_CONCRETE, 3.0f, -0.11f, 0.1f, 0.6f, 0.2f, 1.3f, false),
            new Part(Material.RED_CONCRETE, -1.5f, -0.05f, -2.5f, 3f, 0.15f, 0.7f, false),       // the tail's wings
            new Part(Material.RED_CONCRETE, -0.07f, 0.45f, -2.5f, 0.14f, 1.0f, 0.8f, false),     // the tail fin
            new Part(Material.LIGHT_BLUE_STAINED_GLASS, -0.4f, 0.45f, 0.3f, 0.8f, 0.45f, 1.1f, false), // the cockpit
            new Part(Material.BLACK_CONCRETE, -0.65f, -0.95f, 1.0f, 0.25f, 0.4f, 0.4f, false),   // wheels
            new Part(Material.BLACK_CONCRETE, 0.4f, -0.95f, 1.0f, 0.25f, 0.4f, 0.4f, false),
    };

    /** The plane's blocks, shown only to the one watching. */
    private void spawnPlane(Player p, Run run, Location at) {
        for (Part part : PARTS) {
            BlockDisplay d = at.getWorld().spawn(at.clone().setDirection(v(0, 0, 1)), BlockDisplay.class, e -> {
                e.setBlock(part.mat().createBlockData());
                e.setVisibleByDefault(false);
                e.setPersistent(false);
                e.setBrightness(new Display.Brightness(15, 15));
                e.setViewRange(4f);
                e.setTeleportDuration(2);
                e.setInterpolationDuration(2);
                e.addScoreboardTag("rl_camera");
            });
            d.setRotation(0, 0);
            p.showEntity(plugin, d);
            run.plane.add(d);
        }
    }

    /** Puts the plane at {@code at}, heading along {@code heading}, nose down by {@code pitch} and rolled by {@code roll} (radians). */
    private static void posePlane(Run run, Location at, Vector heading, float pitch, float roll, float spin) {
        float yaw = (float) Math.atan2(heading.getX(), heading.getZ());
        Quaternionf q = new Quaternionf().rotateY(yaw).rotateX(pitch).rotateZ(roll);
        Location base = at.clone();
        base.setYaw(0);
        base.setPitch(0);
        for (int i = 0; i < run.plane.size() && i < PARTS.length; i++) {
            BlockDisplay d = run.plane.get(i);
            Part pa = PARTS[i];
            Matrix4f m = new Matrix4f().rotate(q);
            if (pa.prop()) m.translate(0, 0, pa.z()).rotateZ(spin).translate(pa.x(), pa.y(), 0);
            else m.translate(pa.x(), pa.y(), pa.z());
            m.scale(pa.w(), pa.h(), pa.d());
            d.setInterpolationDelay(0);
            d.setTransformationMatrix(m);
            if (d.getLocation().distanceSquared(base) > 1e-4) d.teleport(base);
        }
    }

    /** Where the plane is at intro tick {@code t}. */
    private static Vector planeAt(Vector crash, Vector b, Vector side, int t) {
        Vector up = v(0, 1, 0);
        if (t < DIVE) {
            double f = t / (double) DIVE;
            return crash.clone().add(b.clone().multiply(70 - 64 * f)).add(up.clone().multiply(CRUISE + Math.sin(t / 7.0) * 0.6))
                    .add(side.clone().multiply(Math.sin(t / 19.0) * 1.2));
        }
        if (t < CRASH) {
            double u = (t - DIVE) / (double) (CRASH - DIVE);
            u = u * u;
            Vector top = crash.clone().add(b.clone().multiply(6)).add(up.clone().multiply(CRUISE));
            Vector bottom = crash.clone().add(up.clone().multiply(1.8));
            return top.add(bottom.subtract(top).multiply(u)).add(side.clone().multiply(Math.sin(u * Math.PI) * 3));
        }
        return crash.clone().add(up.multiply(1.8));
    }

    // ---------------------------------------------------------------- the show

    public void start(Player p) {
        if (playing(p)) return;
        if (!plugin.lobby().isLobby(p.getWorld()) || plugin.busy(p) || plugin.gameLobby().inside(p.getLocation()) || plugin.inAnyQueue(p)) {
            Lang.msg(p, "tut.lobbyonly");
            return;
        }
        List<Stop> stops = Hub.on() ? plazaStops() : islandStops();
        World w = p.getWorld();
        Location spawn = Hub.on() ? Hub.spawn(w) : plugin.lobby().spawn();
        Vector crash = crashPoint(spawn), b = back(spawn), side = v(-b.getZ(), 0, b.getX());
        // the plane comes in from the far side of the hub, over the plaza (not over the gate and the castle behind it)
        Vector heading = b.clone();
        int total = INTRO;
        for (Stop s : stops) total += s.ticks();
        final int length = total;

        Run run = new Run();
        running.put(p.getUniqueId(), run);
        p.closeInventory();
        plugin.music().stopPreview(p);
        plugin.music().stop(p);
        p.setGameMode(GameMode.SPECTATOR);
        spawnPlane(p, run, crash.toLocation(w).add(0, 2, 0));
        run.bar = BossBar.bossBar(Text.mm(Lang.t(p, "tut.bar")), 0f, BossBar.Color.RED, BossBar.Overlay.PROGRESS);
        p.showBossBar(run.bar);
        sidebar(p, false);
        boolean music = Sfx.has(MUSIC);

        int[] tick = {0};
        float[] spin = {0};
        run.task = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            if (!p.isOnline() || !p.getWorld().equals(w)) {
                stop(p, false);
                return;
            }
            int t = tick[0]++;
            if (t >= length) {
                stop(p, true);
                return;
            }
            if (music && t % MUSIC_TICKS == 0) p.playSound(p, "rlgmng:" + MUSIC, SoundCategory.RECORDS, 0.9f, 1f);
            run.bar.progress(Math.min(1f, t / (float) length));
            if (t < INTRO) intro(p, run, w, crash, b, side, heading, t, spin);
            else {
                wreckSmoke(p, w, crash, t);
                tour(p, run, w, stops, t - INTRO);
            }
        }, 1L, 1L);
    }

    /** The flight in, the engine giving up, the dive and the crash. */
    private void intro(Player p, Run run, World w, Vector crash, Vector b, Vector side, Vector heading, int t, float[] spin) {
        Vector from = b.clone().multiply(-1);
        Vector at = planeAt(crash, from, side, t);
        Location atL = at.toLocation(w);
        ThreadLocalRandom r = ThreadLocalRandom.current();
        Vector tail = at.clone().add(from.clone().multiply(2.8));
        Vector nose = at.clone().subtract(from.clone().multiply(3.2));

        // the propeller slows down and stops when the engine dies
        float rate = t < 85 ? 0.9f : t < 105 ? 0.9f * (105 - t) / 20f : 0f;
        spin[0] += rate;
        float pitch, roll;
        if (t < DIVE) {
            pitch = (float) (Math.sin(t / 9.0) * 0.06 + (t > SPUTTER ? Math.sin(t * 1.3) * 0.08 : 0));
            roll = (float) (Math.sin(t / 19.0 + 1) * 0.18);
        } else if (t < CRASH) {
            double u = (t - DIVE) / (double) (CRASH - DIVE);
            pitch = (float) Math.toRadians(10 + 65 * Math.min(1, u * 2));
            roll = (float) (u * Math.PI * 4);
        } else {
            pitch = (float) Math.toRadians(62);
            roll = (float) Math.toRadians(24);
        }
        posePlane(run, atL, heading, pitch, roll, spin[0]);

        // the camera: chasing the plane, then from the plaza watching it come down, then a slow push in on the wreck
        Location cam;
        boolean cut = t == 0 || t == DIVE;
        if (t < DIVE) {
            Vector c = at.clone().add(from.clone().multiply(9)).add(v(0, 2.6, 0)).add(side.clone().multiply(3.2));
            cam = loc(w, c, at.clone().subtract(from.clone().multiply(5)));
        } else {
            // over the open plaza in front of the spawn, clear of everyone
            Vector ground = crash.clone().subtract(b.clone().multiply(7)).add(side.clone().multiply(3)).add(v(0, 6, 0));
            if (t < CRASH) cam = loc(w, ground, at);
            else {
                double f = Math.min(1, (t - CRASH) / (double) (INTRO - CRASH));
                f = f * f * (3 - 2 * f);
                Vector near = crash.clone().subtract(b.clone().multiply(5)).add(side.clone().multiply(2.5)).add(v(0, 3, 0));
                Vector c = ground.clone().add(near.subtract(ground).multiply(f));
                // the crash shakes the camera
                if (t < CRASH + 18) {
                    double a = 0.45 * (1 - (t - CRASH) / 18.0);
                    c.add(v(r.nextDouble(-a, a), r.nextDouble(-a, a), r.nextDouble(-a, a)));
                }
                cam = loc(w, c, crash.clone().add(v(0, 1.2, 0)));
            }
        }
        rig.frame(p, cam, cut);

        // titles
        if (t == 0) title(p, "tut.plane.1", 0, DIVE - SPUTTER - 2);
        if (t == SPUTTER) title(p, "tut.plane.2", 0, DIVE - SPUTTER - 2);
        if (t == DIVE) title(p, "tut.plane.3", 0, CRASH - DIVE - 2);
        if (t == CRASH) {
            p.showTitle(Title.title(Text.mm(Lang.t(p, "tut.1.title")), Text.mm(Lang.t(p, "tut.crash.sub")),
                    Title.Times.times(Duration.ZERO, Duration.ofMillis((INTRO - CRASH) * 50L), Duration.ofMillis(400))));
        }

        // sounds and particles, all for this player only
        Location ear = p.getLocation();
        if (t == 0) {
            p.playSound(ear, Sound.ITEM_ELYTRA_FLYING, SoundCategory.AMBIENT, 0.35f, 1.2f);
            p.playSound(ear, Sound.BLOCK_NOTE_BLOCK_CHIME, 0.5f, 1.4f);
        }
        if (t < DIVE) {
            if (t % 2 == 0) p.spawnParticle(Particle.CLOUD, tail.toLocation(w), 1, 0.1, 0.1, 0.1, 0.01);
            boolean coughing = t > SPUTTER && r.nextInt(3) == 0;
            if (t < 100 && t % 3 == 0 && !coughing) p.playSound(ear, Sound.BLOCK_NOTE_BLOCK_BASEDRUM, 0.22f, t > SPUTTER ? 0.5f : 0.7f);
            if (t > SPUTTER) {
                p.spawnParticle(Particle.LARGE_SMOKE, nose.toLocation(w), 2, 0.2, 0.2, 0.2, 0.02);
                if (t == SPUTTER + 4 || t == SPUTTER + 17 || t == SPUTTER + 29 || t == SPUTTER + 40) {
                    p.playSound(ear, Sound.ENTITY_BLAZE_SHOOT, 0.6f, 0.5f);
                    p.spawnParticle(Particle.SMOKE, nose.toLocation(w), 25, 0.3, 0.3, 0.3, 0.08);
                    p.spawnParticle(Particle.FLAME, nose.toLocation(w), 6, 0.2, 0.2, 0.2, 0.03);
                }
                if (t == SPUTTER + 22) p.playSound(ear, Sound.ENTITY_VILLAGER_NO, 0.8f, 0.8f);
                if (t == 100) p.playSound(ear, Sound.BLOCK_FIRE_EXTINGUISH, 0.7f, 0.6f);
            }
        } else if (t < CRASH) {
            int k = t - DIVE;
            if (k == 2) p.playSound(ear, Sound.ENTITY_GOAT_SCREAMING_AMBIENT, 0.8f, 1.1f);
            if (k % 3 == 0) p.playSound(ear, Sound.BLOCK_NOTE_BLOCK_FLUTE, 0.45f, (float) (2.0 - 1.5 * k / (CRASH - DIVE)));
            p.spawnParticle(Particle.LARGE_SMOKE, at.toLocation(w), 3, 0.3, 0.3, 0.3, 0.02);
            p.spawnParticle(Particle.FLAME, at.toLocation(w), 2, 0.2, 0.2, 0.2, 0.02);
        } else {
            int k = t - CRASH;
            Location c = crash.toLocation(w).add(0, 0.6, 0);
            if (k == 0) {
                p.stopSound(Sound.ITEM_ELYTRA_FLYING);
                p.playSound(ear, Sound.ENTITY_GENERIC_EXPLODE, 0.9f, 0.9f);
                p.playSound(ear, Sound.BLOCK_ANVIL_LAND, 0.6f, 0.7f);
                p.playSound(ear, Sound.ENTITY_ITEM_BREAK, 0.8f, 0.6f);
                p.spawnParticle(Particle.EXPLOSION_EMITTER, c, 1);
                p.spawnParticle(Particle.CLOUD, c, 60, 1.5, 0.6, 1.5, 0.15);
                BlockData dirt = Material.DIRT.createBlockData();
                p.spawnParticle(Particle.BLOCK, c, 80, 1.2, 0.5, 1.2, 0.3, dirt);
                p.spawnParticle(Particle.LAVA, c, 12, 0.6, 0.3, 0.6, 0);
            }
            if (k == 9) {
                if (Sfx.has("tour.boing")) Sfx.play(p, "tour.boing", 0.8f, 1f);
                else p.playSound(ear, Sound.ENTITY_SLIME_JUMP, 0.8f, 0.6f);
                p.spawnParticle(Particle.FIREWORK, c.clone().add(0, 1, 0), 30, 0.5, 0.5, 0.5, 0.15);
            }
            if (k == 20) {
                if (Sfx.has("spy.taunt_kazoo")) Sfx.play(p, "spy.taunt_kazoo", 0.7f, 0.8f);
                else p.playSound(ear, Sound.ENTITY_VILLAGER_AMBIENT, 0.8f, 0.6f);
            }
            if (k == 34) p.playSound(ear, Sound.ENTITY_CHICKEN_AMBIENT, 0.9f, 1.2f);
            wreckSmoke(p, w, crash, t);
        }
    }

    /** The wreck smokes for the rest of the tour. */
    private static void wreckSmoke(Player p, World w, Vector crash, int t) {
        if (t < CRASH || t % 5 != 0) return;
        Location c = crash.toLocation(w).add(0, 1.6, 0);
        p.spawnParticle(Particle.CAMPFIRE_COSY_SMOKE, c, 1, 0.3, 0.2, 0.3, 0.01);
        if (t % 15 == 0) p.spawnParticle(Particle.SMALL_FLAME, c, 3, 0.4, 0.2, 0.4, 0.01);
    }

    /** The way round the hub after the crash. */
    private void tour(Player p, Run run, World w, List<Stop> stops, int t) {
        int sum = 0, i = 0;
        while (i < stops.size() && t >= sum + stops.get(i).ticks()) sum += stops.get(i++).ticks();
        if (i >= stops.size()) return;
        Stop s = stops.get(i);
        int k = t - sum;
        boolean cut = i != run.stop && !(s.glide() && run.stop == i - 1);
        run.stop = i;
        // the texts come with a cut, or halfway through a glide
        int says = s.glide() ? GLIDE / 2 : 0;
        if (k >= says && run.told != i) {
            run.told = i;
            say(p, run, w, s, i, stops.size());
        }
        // the second line halfway through what is left; the title stays
        if (s.two() && k == says + (s.ticks() - says) / 2) {
            p.sendTitlePart(TitlePart.SUBTITLE, Text.mm(Lang.t(p, "tut." + s.key() + ".sub2")));
            p.playSound(p.getLocation(), Sound.BLOCK_AMETHYST_BLOCK_CHIME, 0.35f, 1.7f);
        }
        if (run.told == i && (k - says) % BAR_EVERY == 0 && k < s.ticks() - 10) p.sendActionBar(Text.mm(Lang.t(p, "tut." + s.key() + ".tip")));

        Vector[] cam = camera(stops, i, k);
        rig.frame(p, loc(w, cam[0], cam[1]), cut);

        // a little sparkle at what is shown; the new game gets a whole show
        Location ear = p.getLocation(), look = s.look().toLocation(w).add(0, 2, 0);
        if (s.fresh()) {
            look.add(0, 1, 0);
            double a = k * 0.35;
            for (int q = 0; q < 3; q++) {
                double ang = a + q * Math.PI * 2 / 3;
                Location o = look.clone().add(Math.cos(ang) * 1.3, -1.2 + (k % 40) / 15.0, Math.sin(ang) * 1.3);
                p.spawnParticle(Particle.SOUL_FIRE_FLAME, o, 1, 0, 0, 0, 0);
            }
            if (k % 6 == 0) p.spawnParticle(Particle.TOTEM_OF_UNDYING, look, 8, 0.6, 0.8, 0.6, 0.25);
            if (k == 30 || k == 55 || k == 90) {
                p.spawnParticle(Particle.FIREWORK, look.clone().add(0, 2, 0), 40, 0.2, 0.2, 0.2, 0.2);
                p.playSound(ear, Sound.ENTITY_FIREWORK_ROCKET_BLAST, 0.4f, 1.2f);
            }
        } else if (k % 8 == 0) p.spawnParticle(Particle.WAX_ON, look, 4, 0.9, 0.7, 0.9, 0.5);
    }

    /** A stop's name and first line, its number in the bar and a sound. */
    private void say(Player p, Run run, World w, Stop s, int i, int of) {
        // the last stop says what watching to the end brings (when there is still something to get)
        boolean reward = i == of - 1 && !plugin.data(p).lobbyTutorial;
        String sub = reward ? Lang.t(p, "tut.reward", REWARD) : Lang.t(p, "tut." + s.key() + ".sub");
        int shown = s.ticks() - (s.glide() ? GLIDE / 2 : 0);
        p.showTitle(Title.title(Text.mm(Lang.t(p, "tut." + s.key() + ".title")), Text.mm(sub),
                Title.Times.times(Duration.ofMillis(s.glide() ? 150 : 300), Duration.ofMillis(shown * 50L - 500), Duration.ofMillis(300))));
        run.bar.name(Text.mm(Lang.t(p, "tut.bar.stop", i + 1, of)));
        Location ear = p.getLocation(), look = s.look().toLocation(w).add(0, 2, 0);
        if (s.fresh()) {
            p.playSound(ear, Sound.UI_TOAST_CHALLENGE_COMPLETE, 0.45f, 1.2f);
            p.playSound(ear, Sound.ITEM_TOTEM_USE, 0.3f, 1.4f);
        } else {
            if (!s.glide()) p.playSound(ear, Sound.ITEM_TRIDENT_RIPTIDE_1, 0.22f, 1.5f);
            p.playSound(ear, Sound.BLOCK_AMETHYST_BLOCK_CHIME, 0.6f, 1.0f + (i % 8) * 0.08f);
        }
        p.spawnParticle(Particle.END_ROD, look, s.glide() ? 10 : 30, 0.8, 0.9, 0.8, 0.04);
        if (!s.glide()) p.spawnParticle(Particle.FIREWORK, look, 12, 0.5, 0.6, 0.5, 0.06);
    }

    /** The board on the right is out of the way during the tour (its lines keep being updated). */
    private static void sidebar(Player p, boolean on) {
        Objective o = p.getScoreboard().getObjective("rl");
        if (o != null) o.setDisplaySlot(on ? DisplaySlot.SIDEBAR : null);
    }

    private static void title(Player p, String key, int fadeIn, int stayTicks) {
        p.showTitle(Title.title(Text.mm(Lang.t(p, key + ".title")), Text.mm(Lang.t(p, key + ".sub")),
                Title.Times.times(Duration.ofMillis(fadeIn * 50L), Duration.ofMillis(stayTicks * 50L), Duration.ofMillis(250))));
    }

    /** The end or a skip: back at the spawn; the whole tour pays the reward once. */
    public void stop(Player p, boolean finished) {
        Run run = running.remove(p.getUniqueId());
        if (run == null) return;
        if (run.task != null) run.task.cancel();
        for (BlockDisplay d : run.plane) d.remove();
        rig.release(p);
        p.setGameMode(GameMode.ADVENTURE);
        if (!p.isOnline()) return;
        if (run.bar != null) p.hideBossBar(run.bar);
        sidebar(p, true);
        p.sendActionBar(Component.empty());
        p.stopSound("rlgmng:" + MUSIC, SoundCategory.RECORDS);
        p.stopSound(Sound.ITEM_ELYTRA_FLYING);
        p.clearTitle();
        if (plugin.lobby().isLobby(p.getWorld())) plugin.lobby().sendToLobby(p, true);
        PlayerData d = plugin.data(p);
        if (finished && !d.lobbyTutorial) {
            d.lobbyTutorial = true;
            plugin.dataStore().markDirty();
            plugin.addCoins(p, REWARD, Lang.t(p, "tut.reason"));
            p.showTitle(Title.title(Text.mm(Lang.t(p, "tut.done.title")), Text.mm(Lang.t(p, "tut.done.sub", REWARD)),
                    Title.Times.times(Duration.ofMillis(200), Duration.ofSeconds(3), Duration.ofMillis(500))));
            Sfx.play(p, Sfx.CASINO_FANFARE);
            p.spawnParticle(Particle.FIREWORK, p.getLocation().add(0, 1.5, 0), 60, 0.6, 0.8, 0.6, 0.15);
            p.spawnParticle(Particle.TOTEM_OF_UNDYING, p.getLocation().add(0, 1, 0), 40, 0.6, 0.8, 0.6, 0.3);
        } else if (finished) {
            p.showTitle(Title.title(Text.mm(Lang.t(p, "tut.done.title")), Text.mm(Lang.t(p, "tut.again.sub")),
                    Title.Times.times(Duration.ofMillis(200), Duration.ofSeconds(2), Duration.ofMillis(500))));
            Sfx.play(p, Sfx.ACHIEVEMENT, 0.6f, 1.3f);
        } else Lang.msg(p, d.lobbyTutorial ? "tut.skipped.done" : "tut.skipped", REWARD);
        // where to go now, to click on
        if (finished) Lang.msg(p, "tut.next");
    }

    // ---------------------------------------------------------------- the offer after joining

    /**
     * Right after the welcome: a window asking whether to see the tour now - for everyone who hasn't watched it
     * to the end and hasn't said "don't ask again". Old clients that can't show windows get the invitation in chat.
     */
    public void offer(Player p) {
        PlayerData d = plugin.data(p);
        if (d.lobbyTutorial || d.tourNo) return;
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (!p.isOnline() || playing(p) || !plugin.lobby().isLobby(p.getWorld()) || plugin.busy(p) || plugin.inAnyQueue(p)) return;
            if (plugin.data(p).lobbyTutorial || plugin.data(p).tourNo) return;
            try {
                var once = net.kyori.adventure.text.event.ClickCallback.Options.builder().uses(1).lifetime(Duration.ofMinutes(10)).build();
                var yes = io.papermc.paper.registry.data.dialog.ActionButton.builder(Text.mm(Lang.t(p, "tut.ask.yes")))
                        .tooltip(Text.mm(Lang.t(p, "tut.ask.yes.tip", REWARD))).width(220)
                        .action(io.papermc.paper.registry.data.dialog.action.DialogAction.customClick((view, who) -> {
                            if (who instanceof Player pl) Bukkit.getScheduler().runTask(plugin, () -> { if (pl.isOnline()) start(pl); });
                        }, once)).build();
                var later = io.papermc.paper.registry.data.dialog.ActionButton.builder(Text.mm(Lang.t(p, "tut.ask.later"))).width(220)
                        .action(io.papermc.paper.registry.data.dialog.action.DialogAction.customClick((view, who) -> {
                            if (who instanceof Player pl) Bukkit.getScheduler().runTask(plugin, () -> Lang.msg(pl, "tut.ask.later.msg", REWARD));
                        }, once)).build();
                var never = io.papermc.paper.registry.data.dialog.ActionButton.builder(Text.mm(Lang.t(p, "tut.ask.never"))).width(220)
                        .action(io.papermc.paper.registry.data.dialog.action.DialogAction.customClick((view, who) -> {
                            if (who instanceof Player pl) Bukkit.getScheduler().runTask(plugin, () -> {
                                plugin.data(pl).tourNo = true;
                                plugin.dataStore().markDirty();
                                Lang.msg(pl, "tut.ask.never.msg");
                            });
                        }, once)).build();
                io.papermc.paper.dialog.Dialog dlg = io.papermc.paper.dialog.Dialog.create(b -> b.empty()
                        .base(io.papermc.paper.registry.data.dialog.DialogBase.builder(Text.mm(Text.BRAND + " <dark_gray>· <white>" + Lang.t(p, "tut.ask.title")))
                                .canCloseWithEscape(true)
                                .body(List.of(io.papermc.paper.registry.data.dialog.body.DialogBody.plainMessage(Text.mm(Lang.t(p, "tut.ask.body", REWARD)), 300)))
                                .build())
                        .type(io.papermc.paper.registry.data.dialog.type.DialogType.multiAction(List.of(yes, later, never)).columns(1).build()));
                p.showDialog(dlg);
                p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_PLING, 0.6f, 1.6f);
            } catch (RuntimeException ex) {
                plugin.getLogger().warning("Could not show the tour window: " + ex);
                Lang.msg(p, "tut.invite", REWARD);
            }
        }, 20L * 4);
    }

    @EventHandler
    public void onSneak(PlayerToggleSneakEvent e) {
        if (e.isSneaking() && playing(e.getPlayer())) stop(e.getPlayer(), false);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        stop(e.getPlayer(), false);
    }

    @EventHandler
    public void onWorld(PlayerChangedWorldEvent e) {
        if (playing(e.getPlayer())) stop(e.getPlayer(), false);
    }
}
