package eu.theredline.core;

import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.title.Title;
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
 * up over the hub - a cartoon nose-dive and a crash on the plaza ("welcome!") - and then the camera glides quickly
 * over the hub: the main games (the newest one, Roguelike Tower, with its own fanfare), the minigames, the worlds,
 * quests, the crate, the pirate ship, VIP and back to the spawn. Calm music plays under it all (CC0, OpenGameArt).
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
    /** How high above the plaza the plane flies in: well above the castle, its towers and the logo on the gate; it only drops almost straight down onto the plaza. */
    private static final double CRUISE = 60;

    /**
     * A camera move after the plane: from, to, the point looked at (world coordinates), how long, the text it shows,
     * and whether it is the new game (a bigger show).
     */
    private record Shot(Vector from, Vector to, Vector look, int ticks, String key, boolean fresh) {}

    /** Everything one running tour holds on to. */
    private static final class Run {
        BukkitTask task;
        BossBar bar;
        final List<BlockDisplay> plane = new ArrayList<>();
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

    /** A shot around a spot: the camera from and to these offsets, looking a little above it. */
    private static Shot around(Vector s, double[] from, double[] to, int ticks, String key, boolean fresh) {
        return new Shot(s.clone().add(v(from[0], from[1], from[2])), s.clone().add(v(to[0], to[1], to[2])), s.clone().add(v(0, 1.3, 0)), ticks, key, fresh);
    }

    /** The tour after the crash: the hub's places (or, in the old island layout, round the spawn). */
    private List<Shot> shots() {
        List<Shot> l = new ArrayList<>();
        int y = LobbyBuilder.Y;
        if (Hub.on()) {
            double x = Hub.HX, z = Hub.HZ;
            int pf = y + 2;
            // the three main games and the newest one, each on its own pedestal (wherever they stand now)
            Vector dis = spot("dis", pf), bub = spot("bubble", pf), fac = spot("tycoon", pf), tow = spot("tower", pf);
            if (dis != null) l.add(around(dis, new double[]{5.5, 2.5, -5}, new double[]{5, 2, 5}, 75, "dis", false));
            if (bub != null) l.add(around(bub, new double[]{7, 2.5, -3}, new double[]{6, 1.8, 4}, 70, "bub", false));
            if (fac != null) l.add(around(fac, new double[]{-4, 2.5, 6}, new double[]{4, 1.8, 5.5}, 70, "factory", false));
            // (from the plaza side: east of it are the gate and the logo on it)
            if (tow != null) l.add(around(tow, new double[]{-6, 5, -9}, new double[]{-1.5, 1.8, -4.5}, 95, "tower", true));
            // the minigame platforms in one sweep, the worlds of their own, the other minigames
            l.add(new Shot(v(x + 57, y + 6, z + 5), v(x + 57, y + 6, z + 35), v(x + 47, y + 3, z + 20), 90, "2", false));
            l.add(new Shot(v(x + 54, y + 5, z + 19), v(x + 63, y + 4, z + 16), v(x + 58.5, y + 3, z + 9.5), 70, "3", false));
            l.add(new Shot(v(x + 54, y + 5, z + 21), v(x + 63, y + 4, z + 25), v(x + 58.5, y + 3, z + 31.5), 70, "4", false));
            // quests and parties, wherever they stand now (they can be moved in game)
            double[] qs = LobbyBuilder.SPOTS.get("quests"), pt = LobbyBuilder.SPOTS.get("party");
            if (qs != null && pt != null) {
                double qx = (qs[0] + pt[0]) / 2, qz = (qs[1] + pt[1]) / 2;
                l.add(new Shot(v(qx - 9, y + 4, qz - 4), v(qx - 6, y + 3.5, qz + 4), v(qx, y + 2.5, qz), 70, "5", false));
            }
            l.add(new Shot(v(x + 61, y + 7, z + 45), v(x + 57, y + 4, z + 42), v(x + 51.5, y + 2, z + 38.5), 65, "6", false));
            l.add(new Shot(v(x - 36, Hub.SHIP_DECK + 12, z + 28), v(x - 46, Hub.SHIP_DECK + 6, z + 33), v(x - 57.5, Hub.SHIP_DECK + 1, z + 42.5), 75, "7", false));
            double[] vs = LobbyBuilder.SPOTS.get("vip");
            if (vs != null) l.add(new Shot(v(vs[0] - 7, y + 4, vs[1] + 5), v(vs[0] - 4, y + 3, vs[1] + 3), v(vs[0], y + 2.5, vs[1]), 65, "vip", false));
            // high over the castle gate, then down to the spawn
            l.add(new Shot(v(x + 70, y + 36, z + 20), v(x + 64, y + 26, z + 20), v(x + 52, y, z + 20), 70, "8", false));
            Location sp = Hub.spawn(plugin.lobby().spawn().getWorld());
            l.add(new Shot(v(sp.getX() + 8, y + 7, sp.getZ() + 4), v(sp.getX() + 1, y + 2.6, sp.getZ()), v(sp.getX() - 12, y + 2, sp.getZ()), 100, "9", false));
        } else {
            Location sp = plugin.lobby().spawn();
            double x = sp.getX(), z = sp.getZ();
            l.add(new Shot(v(x - 20, y + 10, z), v(x, y + 10, z - 20), v(x, y, z), 100, "2", false));
            l.add(new Shot(v(x + 20, y + 10, z), v(x, y + 10, z + 20), v(x, y, z), 100, "4", false));
            l.add(new Shot(v(x + 6, y + 4, z + 6), v(x + 1, y + 2.6, z + 1), v(x - 10, y + 2, z - 10), 100, "9", false));
        }
        return l;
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
        List<Shot> shots = shots();
        World w = p.getWorld();
        Location spawn = Hub.on() ? Hub.spawn(w) : plugin.lobby().spawn();
        Vector crash = crashPoint(spawn), b = back(spawn), side = v(-b.getZ(), 0, b.getX());
        // the plane comes in from the far side of the hub, over the plaza (not over the gate and the castle behind it)
        Vector heading = b.clone();
        int total = INTRO;
        for (Shot s : shots) total += s.ticks();
        final int length = total;

        Run run = new Run();
        running.put(p.getUniqueId(), run);
        p.closeInventory();
        plugin.music().stopPreview(p);
        plugin.music().stop(p);
        p.setGameMode(GameMode.SPECTATOR);
        spawnPlane(p, run, crash.toLocation(w).add(0, 2, 0));
        run.bar = BossBar.bossBar(Text.mm(Lang.t(p, "tut.bar")), 0f, BossBar.Color.RED, BossBar.Overlay.NOTCHED_10);
        p.showBossBar(run.bar);
        boolean music = Sfx.has(MUSIC);

        int[] tick = {0};
        int[] shot = {-1};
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
                tour(p, run, w, shots, t - INTRO, shot);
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
            // high over the open plaza between the golden pillar and the spawn, clear of every NPC and platform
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

    /** The flight over the hub after the crash. */
    private void tour(Player p, Run run, World w, List<Shot> shots, int t, int[] shot) {
        int sum = 0, i = 0;
        while (i < shots.size() && t >= sum + shots.get(i).ticks()) sum += shots.get(i++).ticks();
        if (i >= shots.size()) return;
        Shot sh = shots.get(i);
        int k = t - sum;
        boolean cut = i != shot[0];
        Location ear = p.getLocation();
        if (cut) {
            shot[0] = i;
            boolean last = i == shots.size() - 1;
            Object reward = last ? (plugin.data(p).lobbyTutorial ? "" : Lang.t(p, "tut.reward", REWARD)) : "";
            if (sh.fresh()) {
                p.showTitle(Title.title(Text.mm(Lang.t(p, "tut." + sh.key() + ".title")), Text.mm(Lang.t(p, "tut." + sh.key() + ".sub")),
                        Title.Times.times(Duration.ofMillis(150), Duration.ofMillis(sh.ticks() * 50L - 700), Duration.ofMillis(400))));
                p.playSound(ear, Sound.UI_TOAST_CHALLENGE_COMPLETE, 0.45f, 1.2f);
                p.playSound(ear, Sound.ITEM_TOTEM_USE, 0.3f, 1.4f);
            } else {
                p.showTitle(Title.title(Text.mm(Lang.t(p, "tut." + sh.key() + ".title")), Text.mm(Lang.t(p, "tut." + sh.key() + ".sub", reward)),
                        Title.Times.times(Duration.ofMillis(300), Duration.ofMillis(sh.ticks() * 50L - 800), Duration.ofMillis(300))));
                p.playSound(ear, Sound.ITEM_TRIDENT_RIPTIDE_1, 0.22f, 1.5f);
                p.playSound(ear, Sound.BLOCK_AMETHYST_BLOCK_CHIME, 0.6f, 1.0f + i * 0.06f);
            }
            Location look = sh.look().toLocation(w);
            p.spawnParticle(Particle.END_ROD, look, 30, 0.8, 0.9, 0.8, 0.04);
            p.spawnParticle(Particle.FIREWORK, look, 12, 0.5, 0.6, 0.5, 0.06);
        }
        // a slow drift with a soft start and stop, and a gentle rise in the middle of each move
        double f = k / (double) sh.ticks();
        f = f * f * f * (f * (f * 6 - 15) + 10);
        Vector at = sh.from().clone().add(sh.to().clone().subtract(sh.from()).multiply(f)).add(v(0, Math.sin(f * Math.PI) * 0.6, 0));
        rig.frame(p, loc(w, at, sh.look()), cut);

        // a little sparkle at what is shown; the new game gets a whole show
        Location look = sh.look().toLocation(w);
        if (sh.fresh()) {
            double a = k * 0.35;
            for (int s = 0; s < 3; s++) {
                double ang = a + s * Math.PI * 2 / 3;
                Location o = look.clone().add(Math.cos(ang) * 1.3, -1.2 + (k % 40) / 15.0, Math.sin(ang) * 1.3);
                p.spawnParticle(Particle.SOUL_FIRE_FLAME, o, 1, 0, 0, 0, 0);
            }
            if (k % 6 == 0) p.spawnParticle(Particle.TOTEM_OF_UNDYING, look, 8, 0.6, 0.8, 0.6, 0.25);
            if (k == 30 || k == 55) {
                p.spawnParticle(Particle.FIREWORK, look.clone().add(0, 2, 0), 40, 0.2, 0.2, 0.2, 0.2);
                p.playSound(ear, Sound.ENTITY_FIREWORK_ROCKET_BLAST, 0.4f, 1.2f);
            }
        } else if (k % 8 == 0) p.spawnParticle(Particle.WAX_ON, look, 4, 0.9, 0.7, 0.9, 0.5);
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
