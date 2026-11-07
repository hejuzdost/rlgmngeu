package eu.theredline.core;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Transformation;
import org.joml.AxisAngle4f;
import org.joml.Vector3f;

import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * The first visit to her world: a cutscene like the lobby's. Skipping it takes a second Shift to confirm. The camera circles a little show ball
 * only this player can see, she explains the game out loud (in Czech or English, each shot as long as the longer of her two recordings) and the titles
 * say the same, and at the end it's waiting in chat to read again. The NPC on the spawn plays it again on request. Whoever
 * leaves halfway sees it from the start next time. The world is different for everyone, so every shot is placed around the
 * spot the player arrived at and lifted above whatever stands there.
 */
final class BubbleTutorial implements Listener {
    private enum Show { NONE, WOOD, SAD, ENCHANT, LEVEL, HEARTS, TRIP, LOOKS }

    /** One camera move around the ball: angle (degrees), distance and height at the start and at the end. */
    private record Shot(String face, boolean hop, Show show, double a1, double d1, double h1, double a2, double d2, double h2, int ticks) {}

    private static final List<Shot> SHOTS = List.of(
            new Shot("happy", true, Show.NONE, 200, 15, 9, 250, 4.5, 1.6, 174),
            new Shot("open", false, Show.NONE, 250, 3.2, 1, 300, 2.8, 0.8, 152),
            new Shot("open", true, Show.WOOD, 300, 4, 1.5, 370, 3.5, 1.2, 189),
            new Shot("sad", false, Show.SAD, 10, 2.8, 0.7, 50, 3, 0.9, 200),
            new Shot("blink", false, Show.NONE, 50, 3.4, 1.4, 110, 3, 1, 143),
            new Shot("happy", true, Show.LEVEL, 110, 4.5, 1.2, 170, 3.6, 1.6, 168),
            new Shot("open", false, Show.ENCHANT, 170, 3, 0.6, 230, 3.4, 1.8, 161),
            new Shot("happy", false, Show.HEARTS, 230, 2.6, 0.8, 280, 2.6, 0.8, 169),
            new Shot("open", true, Show.TRIP, 280, 5, 2, 340, 4, 1.4, 164),
            new Shot("open", false, Show.LOOKS, 340, 3, 0.9, 400, 3, 0.9, 195),
            new Shot("happy", true, Show.NONE, 400, 3.5, 1.2, 470, 16, 10, 152));
    /** When she says "yum" in the fourth recording (in either language): that's when the food goes in. */
    private static final int FED_AT_CS = 140, FED_AT_EN = 142;

    private static int fedAt(Player p) {
        return Lang.of(p) == Lang.Language.CS ? FED_AT_CS : FED_AT_EN;
    }

    /** Her recording of this shot in the player's language. */
    private static String voiceKey(Player p, int shot) {
        return (Lang.of(p) == Lang.Language.CS ? "voice.bub." : "voice.bub.en.") + shot;
    }
    private static final String DONE = "tut:done", STARTED = "tut:started";
    /** The world has to reach their game first. */
    private static final int LOAD_TICKS = 60;
    private static final float SIZE = 0.65f;
    private static final long SURE_MS = 5000;

    /** Everything a running tutorial holds on to. */
    private static final class Run {
        BukkitTask task;
        /** Where the show takes place, where the player goes afterwards and how they were playing. */
        Location start, back;
        GameMode mode;
        /** Null for a replay from the NPC, which can also be skipped. */
        Runnable then;
        int shot;
        double lift;
        /** Until when a second Shift skips the first showing. */
        long sureUntil;
        ItemDisplay ball, face, hat;
        TextDisplay label;
        String faceNow;
        int look;
    }

    private final RedlineCore plugin;
    private final CameraRig rig = new CameraRig();
    private final Map<UUID, Run> running = new HashMap<>();

    BubbleTutorial(RedlineCore plugin) {
        this.plugin = plugin;
    }

    boolean playing(Player p) {
        return running.containsKey(p.getUniqueId());
    }

    /** Where the player really is while the camera is off somewhere: what gets saved. */
    Location realLocation(Player p) {
        Run r = running.get(p.getUniqueId());
        return r != null ? r.back.clone() : p.getLocation();
    }

    /** The first visit, or a visit that didn't get to the end of it. Players from before the tutorial don't get it. */
    boolean wanted(Player p, boolean first) {
        PlayerData d = plugin.data(p);
        return !d.bubbleOwned.contains(DONE) && (first || d.bubbleOwned.contains(STARTED));
    }

    void start(Player p, Location at, Runnable then) {
        if (playing(p)) return;
        PlayerData d = plugin.data(p);
        d.bubbleOwned.add(STARTED);
        plugin.dataStore().markDirty();
        // on the meadow on the island; somebody who somehow isn't on the island gets it where they are
        run(p, plugin.bubbleSpawn().is(at.getWorld()) ? plugin.bubbleSpawn().tutorialSpot() : at, at, then);
    }

    /** The NPC on the spawn: the same show again, round the spawn point, and back to where they stand. */
    void replay(Player p) {
        if (playing(p) || !plugin.bubbleSpawn().is(p.getWorld())) return;
        run(p, plugin.bubbleSpawn().tutorialSpot(), p.getLocation(), null);
    }

    private void run(Player p, Location at, Location back, Runnable then) {
        Run r = new Run();
        r.start = at.clone();
        r.back = back.clone();
        r.mode = p.getGameMode();
        r.then = then;
        running.put(p.getUniqueId(), r);
        p.closeInventory();
        p.setGameMode(GameMode.SPECTATOR);
        spawnShow(p, r);
        World w = at.getWorld();
        // a replay is in the world already, nothing has to load
        int[] tick = {then == null ? -5 : -LOAD_TICKS};
        int[] shot = {-1};
        r.task = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            if (!p.isOnline() || !p.getWorld().equals(w)) return;
            int t = tick[0]++;
            if (t < 0) return;
            int sum = 0, i = 0;
            while (i < SHOTS.size() && t >= sum + SHOTS.get(i).ticks()) sum += SHOTS.get(i++).ticks();
            if (i >= SHOTS.size()) {
                end(p, true);
                return;
            }
            Shot sh = SHOTS.get(i);
            boolean cut = i != shot[0];
            int n = i + 1;
            if (cut) {
                shot[0] = i;
                r.shot = n;
                Sfx.voice(p, voiceKey(p, n));
                p.showTitle(Title.title(Text.mm(Lang.t(p, "bub.tut." + n + ".title")), Text.mm(Lang.t(p, "bub.tut." + n + ".sub")),
                        Title.Times.times(Duration.ofMillis(300), Duration.ofMillis(sh.ticks() * 50L - 700), Duration.ofMillis(400))));
                r.label.text(Component.text(Lang.t(p, "bub.tut." + n + ".say", plugin.bubble().nameOf(p)), Bubble.VOICE));
                p.playSound(r.start, i == 0 ? Sound.BLOCK_NOTE_BLOCK_CHIME : Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 0.5f, 1.2f + i * 0.05f);
                wearHat(r, null);
                setSkin(p, r, null);
            }
            if (cut) r.lift = lift(w, r.start, sh);
            double f = (t - sum) / (double) sh.ticks();
            f = f * f * (3 - 2 * f);
            Location eye = camera(w, r.start, sh, f, r.lift);
            rig.frame(p, eye, cut);
            act(p, r, sh, t, t - sum, eye);
            if (t % 20 == 0) p.sendActionBar(Text.mm(System.currentTimeMillis() < r.sureUntil ? Lang.t(p, "bub.tut.skip.sure")
                    : r.then == null ? Lang.t(p, "bub.tut.skip") : Lang.t(p, "bub.tut.progress", n, SHOTS.size())));
        }, 1L, 1L);
    }

    /**
     * How much a whole shot has to be raised to clear everything under its path. One height for the whole shot: rising
     * over each block as it comes is what made the camera jump.
     */
    private static double lift(World w, Location c, Shot s) {
        double lift = 0;
        for (int i = 0; i <= 24; i++) {
            double f = i / 24.0, angle = Math.toRadians(s.a1() + (s.a2() - s.a1()) * f), dist = s.d1() + (s.d2() - s.d1()) * f, rise = s.h1() + (s.h2() - s.h1()) * f;
            int x = (int) Math.floor(c.getX() + Math.sin(angle) * dist), z = (int) Math.floor(c.getZ() + Math.cos(angle) * dist);
            lift = Math.max(lift, w.getHighestBlockYAt(x, z) + 1.7 - (c.getY() + rise));
        }
        return lift;
    }

    /** The camera on its way around the ball, looking a bit above it so that the titles don't cover it. */
    private static Location camera(World w, Location c, Shot s, double f, double lift) {
        double angle = Math.toRadians(s.a1() + (s.a2() - s.a1()) * f), dist = s.d1() + (s.d2() - s.d1()) * f, rise = s.h1() + (s.h2() - s.h1()) * f;
        double x = c.getX() + Math.sin(angle) * dist, z = c.getZ() + Math.cos(angle) * dist;
        Location eye = new Location(w, x, c.getY() + rise + lift, z);
        eye.setDirection(c.clone().add(0, 0.9, 0).toVector().subtract(eye.toVector()));
        return eye;
    }

    // ---------------------------------------------------------------- the show

    private ItemDisplay display(Player p, Location at, org.bukkit.inventory.ItemStack item, float size) {
        ItemDisplay d = at.getWorld().spawn(at, ItemDisplay.class, e -> {
            e.setVisibleByDefault(false);
            e.setItemStack(item);
            e.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.NONE);
            e.setTransformation(new Transformation(new Vector3f(), new AxisAngle4f(), new Vector3f(size, size, size), new AxisAngle4f()));
            e.setTeleportDuration(1);
            e.setPersistent(false);
        });
        p.showEntity(plugin, d);
        return d;
    }

    private void spawnShow(Player p, Run r) {
        Location at = r.start.clone().add(0, 0.29, 0);
        BubbleLook.Skin skin = BubbleLook.skin(plugin.data(p).bubbleSkin);
        r.ball = display(p, at, Bubble.modelItem(skin.bodyModel()), SIZE);
        r.faceNow = "open";
        r.face = display(p, at, BubbleFace.item("open"), SIZE);
        r.label = at.getWorld().spawn(at.clone().add(0, 0.75, 0), TextDisplay.class, t -> {
            t.setVisibleByDefault(false);
            t.setBillboard(Display.Billboard.CENTER);
            t.setBackgroundColor(Color.fromARGB(90, 30, 10, 45));
            t.setLineWidth(170);
            t.setShadowed(true);
            t.setTeleportDuration(1);
            t.setPersistent(false);
            t.setTransformation(new Transformation(new Vector3f(), new AxisAngle4f(), new Vector3f(0.6f, 0.6f, 0.6f), new AxisAngle4f()));
        });
        p.showEntity(plugin, r.label);
    }

    private void setSkin(Player p, Run r, BubbleLook.Skin skin) {
        BubbleLook.Skin s = skin != null ? skin : BubbleLook.skin(plugin.data(p).bubbleSkin);
        r.ball.setItemStack(Bubble.modelItem(s.bodyModel()));
    }

    private void wearHat(Run r, BubbleLook.Hat hat) {
        if (r.hat != null) r.hat.remove();
        r.hat = null;
        if (hat == null) return;
        Player owner = null;
        for (var e : running.entrySet()) if (e.getValue() == r) owner = Bukkit.getPlayer(e.getKey());
        if (owner != null) r.hat = display(owner, r.ball.getLocation(), Bubble.modelItem(hat.id()), Bubble.HAT_SCALE);
    }

    /** One tick of the ball: it looks into the camera, hops if it should, and does its bit for this shot. */
    private void act(Player p, Run r, Shot sh, int t, int inShot, Location eye) {
        Location at = r.start.clone().add(0, 0.29 + (sh.hop() ? Math.abs(Math.sin(t * 0.25)) * 0.28 : 0), 0);
        at.setYaw((float) Math.toDegrees(Math.atan2(-(eye.getX() - at.getX()), eye.getZ() - at.getZ())) + 180f);
        at.setPitch(0f);
        r.ball.teleport(at);
        r.face.teleport(at);
        if (r.hat != null) r.hat.teleport(at.clone().add(0, Bubble.HAT_RAISE, 0));
        r.label.teleport(at.clone().add(0, 0.75, 0));

        String face = sh.show() == Show.SAD && inShot >= fedAt(p) ? "happy" : sh.face().equals("open") && t % 70 < 3 ? "blink" : sh.face();
        if (!face.equals(r.faceNow)) {
            r.faceNow = face;
            r.face.setItemStack(BubbleFace.item(face));
        }
        Location mid = at.clone().add(0, 0.25, 0);
        switch (sh.show()) {
            case WOOD -> {
                if (t % 8 == 0) {
                    p.spawnParticle(Particle.BLOCK, mid, 8, 0.3, 0.2, 0.3, Material.OAK_LOG.createBlockData());
                    p.playSound(mid, Sound.BLOCK_WOOD_HIT, 0.5f, 1.1f);
                }
            }
            case SAD -> {
                if (t % 30 == 0) p.spawnParticle(Particle.SMOKE, mid, 6, 0.2, 0.2, 0.2, 0.01);
                if (inShot == fedAt(p)) p.playSound(mid, Sound.ENTITY_GENERIC_EAT, 0.7f, 1.4f);
            }
            case LEVEL -> {
                if (inShot == 20) {
                    p.spawnParticle(Particle.TOTEM_OF_UNDYING, mid, 40, 0.3, 0.4, 0.3, 0.2);
                    p.playSound(mid, Sound.ENTITY_PLAYER_LEVELUP, 0.7f, 1.3f);
                }
            }
            case ENCHANT -> {
                if (t % 4 == 0) p.spawnParticle(Particle.ENCHANT, mid.clone().add(0, 0.4, 0), 6, 0.4, 0.4, 0.4, 0.5);
            }
            case HEARTS -> {
                if (t % 15 == 0) {
                    p.spawnParticle(Particle.HEART, mid.clone().add(0, 0.3, 0), 2, 0.25, 0.15, 0.25, 0);
                    p.playSound(mid, Sound.ENTITY_CAT_PURR, 0.6f, 1.3f);
                }
            }
            case TRIP -> {
                if (t % 6 == 0) p.spawnParticle(Particle.HAPPY_VILLAGER, mid, 2, 0.4, 0.1, 0.4, 0);
            }
            case LOOKS -> {
                if (inShot % 20 == 0) {
                    r.look++;
                    setSkin(p, r, BubbleLook.SKINS.get(r.look % BubbleLook.SKINS.size()));
                    wearHat(r, BubbleLook.HATS.get(r.look % BubbleLook.HATS.size()));
                    p.spawnParticle(Particle.WITCH, mid, 8, 0.25, 0.25, 0.25, 0.02);
                    p.playSound(mid, Sound.ITEM_ARMOR_EQUIP_LEATHER, 0.6f, 1.2f);
                }
            }
            case NONE -> {
            }
        }
    }

    // ---------------------------------------------------------------- the end

    private void clear(Run r) {
        if (r.task != null) r.task.cancel();
        for (Entity e : new Entity[]{r.ball, r.face, r.hat, r.label}) if (e != null) e.remove();
    }

    /** The end of the show, or the player leaving it: back where they arrived. Only the real end counts as seen. */
    private void end(Player p, boolean finished) {
        Run r = running.remove(p.getUniqueId());
        if (r == null) return;
        clear(r);
        rig.release(p);
        if (r.shot > 0) Sfx.stopVoice(p, voiceKey(p, r.shot));
        if (!p.getWorld().equals(r.start.getWorld())) return; // moved away by something else: that took care of them
        plugin.antiCheat().exempt(p, 3000);
        p.setGameMode(r.mode);
        p.teleport(r.back);
        p.setFallDistance(0);
        p.clearTitle();
        if (!finished) return;
        if (r.then != null) {
            PlayerData d = plugin.data(p);
            d.bubbleOwned.add(DONE);
            d.bubbleOwned.remove(STARTED);
            plugin.dataStore().markDirty();
        }
        p.showTitle(Title.title(Text.mm(Lang.t(p, "bub.tut.done.title")), Text.mm(Lang.t(p, "bub.tut.done.sub", plugin.bubble().nameOf(p))),
                Title.Times.times(Duration.ofMillis(200), Duration.ofSeconds(3), Duration.ofMillis(500))));
        Sfx.play(p, Sfx.ACHIEVEMENT, 0.7f, 1.2f);
        for (String line : Lang.lines(p, "bub.tut.chat", plugin.bubble().nameOf(p))) p.sendMessage(Text.mm(line));
        if (r.then != null) r.then.run();
    }

    /** The plugin going down with somebody in the show. */
    void stopAll() {
        for (UUID id : new ArrayList<>(running.keySet())) {
            Player p = Bukkit.getPlayer(id);
            if (p != null) end(p, false);
            else clear(running.remove(id));
        }
    }

    // ---------------------------------------------------------------- it can't be left

    @EventHandler(priority = EventPriority.LOWEST)
    public void onCommand(PlayerCommandPreprocessEvent e) {
        if (!playing(e.getPlayer())) return;
        e.setCancelled(true);
        Lang.msg(e.getPlayer(), "bub.tut.nocommand");
    }

    /** The spectator's own teleport menu stays shut too. */
    @EventHandler(priority = EventPriority.LOWEST)
    public void onTeleport(PlayerTeleportEvent e) {
        if (playing(e.getPlayer()) && e.getCause() == PlayerTeleportEvent.TeleportCause.SPECTATE) e.setCancelled(true);
    }

    /**
     * A replay asked for can be left at once. The first showing asks first: a second Shift within a few seconds skips it,
     * and that counts as seen, so the guide in chat still comes and it doesn't play again next time.
     */
    @EventHandler
    public void onSneak(org.bukkit.event.player.PlayerToggleSneakEvent e) {
        Player p = e.getPlayer();
        Run r = running.get(p.getUniqueId());
        if (r == null || !e.isSneaking()) return;
        if (r.then == null) {
            end(p, false);
            return;
        }
        long now = System.currentTimeMillis();
        if (now < r.sureUntil) {
            end(p, true);
            return;
        }
        r.sureUntil = now + SURE_MS;
        Lang.msg(p, "bub.tut.skip.ask");
        p.sendActionBar(Text.mm(Lang.t(p, "bub.tut.skip.sure")));
        p.playSound(r.start, Sound.BLOCK_NOTE_BLOCK_BASS, 0.7f, 1.2f);
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onQuit(PlayerQuitEvent e) {
        end(e.getPlayer(), false);
    }

    @EventHandler
    public void onWorld(PlayerChangedWorldEvent e) {
        if (playing(e.getPlayer())) end(e.getPlayer(), false);
    }
}
