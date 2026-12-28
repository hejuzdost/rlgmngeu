package eu.theredline.core;

import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.FluidCollisionMode;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerAnimationEvent;
import org.bukkit.event.player.PlayerAnimationType;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.util.BoundingBox;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;
import java.util.function.Supplier;

/**
 * The gadgets of the lobby that put something into the world: a trampoline, a piano, a flying saucer... Each use is one
 * {@link Act} with its own clock and its own entities; whatever ends it (time, the owner leaving, a game starting, an
 * error), its entities go with it. What each gadget does is in {@link GadgetToys} and {@link GadgetRides}, what it
 * looks like in {@link GadgetModels}.
 */
final class Gadgets implements Listener {
    /** @param cooldown ms  @param many how many of them one player may have out at once (the oldest goes) */
    record Kind(long cooldown, int many, Supplier<Act> make) {}

    private static final Map<String, Kind> KINDS = new HashMap<>();

    static {
        GadgetToys.list(KINDS);
        GadgetRides.list(KINDS);
    }

    /** Acts running at once in one world, at most: more would only cost the players frames. */
    private static final int MAX = 16;

    static boolean has(String id) {
        return KINDS.containsKey(id);
    }

    static long cooldown(String id) {
        return KINDS.get(id).cooldown;
    }

    final RedlineCore plugin;
    final Random rnd = new Random();
    private final List<Act> acts = new ArrayList<>();

    Gadgets(RedlineCore plugin) {
        this.plugin = plugin;
    }

    void start() {
        Bukkit.getPluginManager().registerEvents(this, plugin);
        Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 1L, 1L);
    }

    // ---------------------------------------------------------------- one use of a gadget

    abstract static class Act {
        Gadgets g;
        Player p;
        World w;
        String id;
        Random rnd;
        /** Ticks since it began. */
        int t;
        private final List<Entity> ents = new ArrayList<>();
        private final List<Label> labels = new ArrayList<>();
        private VictoryStage stage;
        private boolean over;

        /** Sets it up. Something else than null = it can't be used here (a key of the language files) and nothing happens. */
        abstract String begin();

        /** Every tick; {@link #t} counts from 1. */
        abstract void tick();

        /** The owner uses the gadget again while this lasts. True = this took it (no new one, no waiting). */
        boolean again() { return false; }

        /** Somebody hits the air or a block with the left button. */
        void swing(Player who, Location eye, Vector dir) {}

        /** The last thing it does, however it ended (its entities go right after). */
        void end() {}

        /** The act is about its owner (a ride, their size): it ends when they go somewhere else. */
        boolean personal() { return false; }

        /** The middle of it, to stop when the owner is far away. */
        Location middle() { return null; }

        final void stop() {
            if (over) return;
            over = true;
            try {
                end();
            } catch (RuntimeException e) {
                g.plugin.getLogger().warning("Gadget " + id + " ended badly: " + e);
            }
            for (Entity e : ents) e.remove();
            ents.clear();
            for (Label l : labels) l.gone();
            if (stage != null) stage.clear();
        }

        final boolean finished() { return over; }

        // -------------------------------------------------------- things

        <T extends Entity> T own(T e) {
            e.setPersistent(false);
            e.addScoreboardTag("rl_gadget");
            ents.add(e);
            return e;
        }

        void drop(Entity e) {
            if (e == null) return;
            e.remove();
            ents.remove(e);
        }

        /** A model of the pack in the world. Its front faces the way the entity faces. */
        ItemDisplay thing(String model, Location at, double scale) {
            return own(w.spawn(at, ItemDisplay.class, d -> {
                d.setItemStack(item(model));
                d.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.NONE);
                d.setTeleportDuration(1);
                d.setViewRange(1.6f);
                d.setTransformation(new Transformation(new Vector3f(), new Quaternionf(), new Vector3f((float) scale), new Quaternionf()));
            }));
        }

        /** Lit from inside: portals, beams, keys that are pressed. */
        ItemDisplay lit(String model, Location at, double scale) {
            ItemDisplay d = thing(model, at, scale);
            d.setBrightness(new Display.Brightness(15, 15));
            return d;
        }

        BlockDisplay blockThing(Material m, Location at) {
            return own(w.spawn(at, BlockDisplay.class, d -> {
                d.setBlock(m.createBlockData());
                d.setTeleportDuration(1);
                d.setViewRange(1.6f);
                d.setTransformation(new Transformation(new Vector3f(), new Quaternionf(), new Vector3f(0.001f), new Quaternionf()));
            }));
        }

        /** Words over something, in the language of whoever reads them. */
        Label label(Location at, double scale) {
            Label l = new Label(this, at, scale);
            labels.add(l);
            return l;
        }

        /** Debris, bursts and rings of the victory shows, measured from a spot on the ground. The first call says where. */
        VictoryStage stage(Location at) {
            if (stage != null) stage.clear();
            return stage = new VictoryStage(at);
        }

        // -------------------------------------------------------- effects

        void sound(Location at, Sound s, double volume, double pitch) {
            w.playSound(at, s, (float) volume, (float) Math.max(0.5, Math.min(2, pitch)));
        }

        void puff(Location at, Particle k, int n, double spread, double speed) {
            w.spawnParticle(k, at, n, spread, spread, spread, speed);
        }

        void dust(Location at, int rgb, double size, int n, double spread) {
            w.spawnParticle(Particle.DUST, at, n, spread, spread, spread, 0, new Particle.DustOptions(Color.fromRGB(rgb), (float) size));
        }

        /** Bits of a thing flying off. */
        void chips(Location at, Material m, int n, double spread, double speed) {
            w.spawnParticle(Particle.ITEM, at, n, spread, spread, spread, speed, new ItemStack(m));
        }

        int hue() { return GadgetModels.HUES[rnd.nextInt(GadgetModels.HUES.length)]; }

        /** A line of text over the hotbar, for one player. */
        void tell(Player to, String key, Object... args) {
            to.sendActionBar(Text.mm(Lang.t(to, key, args)));
        }

        // -------------------------------------------------------- who and where

        /** Players a gadget may play with, round a spot. */
        List<Player> near(Location at, double r) {
            List<Player> l = new ArrayList<>();
            for (Player o : w.getPlayers()) if (o.getLocation().distanceSquared(at) <= r * r && g.fair(o)) l.add(o);
            return l;
        }
    }

    /** Words that hang in the air, one display for each language. */
    static final class Label {
        private final Map<Lang.Language, TextDisplay> of = new EnumMap<>(Lang.Language.class);
        private final Act a;

        Label(Act a, Location at, double scale) {
            this.a = a;
            for (Lang.Language l : Lang.Language.values()) {
                TextDisplay d = a.w.spawn(at, TextDisplay.class, x -> {
                    x.setPersistent(false);
                    x.setVisibleByDefault(false);
                    x.setBillboard(Display.Billboard.CENTER);
                    x.setShadowed(true);
                    x.setBackgroundColor(Color.fromARGB(0, 0, 0, 0));
                    x.setBrightness(new Display.Brightness(15, 15));
                    x.setTeleportDuration(1);
                    x.addScoreboardTag("rl_gadget");
                    x.setTransformation(new Transformation(new Vector3f(), new Quaternionf(), new Vector3f((float) scale), new Quaternionf()));
                });
                of.put(l, d);
            }
            show();
        }

        void show() {
            for (Player v : a.w.getPlayers()) {
                TextDisplay d = of.get(Lang.of(v));
                if (d != null) v.showEntity(a.g.plugin, d);
            }
        }

        Label text(String key, Object... args) {
            of.forEach((l, d) -> d.text(Text.mm(Lang.t(l, key, args))));
            return this;
        }

        void move(Location at) {
            for (TextDisplay d : of.values()) d.teleport(at);
        }

        void gone() {
            for (TextDisplay d : of.values()) d.remove();
            of.clear();
        }
    }

    private static final Map<String, ItemStack> ITEMS = new HashMap<>();

    static ItemStack item(String model) {
        return ITEMS.computeIfAbsent(model, k -> {
            ItemStack it = new ItemStack(Material.PAPER);
            ItemMeta m = it.getItemMeta();
            m.setItemModel(new NamespacedKey("rlgmng", k));
            it.setItemMeta(m);
            return it;
        });
    }

    // ---------------------------------------------------------------- shared movements

    static Quaternionf rot(double yaw, double pitch, double roll) {
        return VictoryStage.rot(yaw, pitch, roll);
    }

    /** Glides a display into a pose in {@code ticks}: moved by x/y/z in its own axes, turned, scaled. */
    static void pose(Display d, double x, double y, double z, Quaternionf q, double sx, double sy, double sz, int ticks) {
        if (d == null || !d.isValid()) return;
        d.setInterpolationDelay(0);
        d.setInterpolationDuration(ticks);
        d.setTransformation(new Transformation(new Vector3f((float) x, (float) y, (float) z), new Quaternionf(q), new Vector3f((float) sx, (float) sy, (float) sz), new Quaternionf()));
    }

    static void pose(Display d, Quaternionf q, double scale, int ticks) {
        pose(d, 0, 0, 0, q, scale, scale, scale, ticks);
    }

    /** A bar of block between two points (a rope); the display itself has to stand at {@code a}. */
    static void bar(BlockDisplay d, Location a, Location b, double thick, int ticks) {
        Vector3f v = new Vector3f((float) (b.getX() - a.getX()), (float) (b.getY() - a.getY()), (float) (b.getZ() - a.getZ()));
        float len = v.length();
        if (len < 0.01f || !d.isValid()) return;
        Quaternionf q = new Quaternionf().rotationTo(new Vector3f(0, 1, 0), v.normalize());
        Vector3f corner = q.transform(new Vector3f((float) -thick / 2, 0, (float) -thick / 2));
        d.setInterpolationDelay(0);
        d.setInterpolationDuration(ticks);
        d.setTransformation(new Transformation(corner, q, new Vector3f((float) thick, len, (float) thick), new Quaternionf()));
    }

    static Location turned(Location l, double yaw, double pitch) {
        Location o = l.clone();
        o.setYaw((float) yaw);
        o.setPitch((float) pitch);
        return o;
    }

    static double yawOf(Vector v) {
        return Math.toDegrees(Math.atan2(-v.getX(), v.getZ()));
    }

    /** The look without up and down. */
    static Vector flat(Location l) {
        double a = Math.toRadians(l.getYaw());
        return new Vector(-Math.sin(a), 0, Math.cos(a));
    }

    /** The top of what is under a point, at most {@code down} lower; NaN = nothing there. */
    static double floor(World w, double x, double y, double z, double down) {
        RayTraceResult r = w.rayTraceBlocks(new Location(w, x, y, z), new Vector(0, -1, 0), down, FluidCollisionMode.NEVER, true);
        return r == null ? Double.NaN : r.getHitPosition().getY();
    }

    /** Where on the ground a player puts something: where they look, at most {@code max} blocks away. Null = no ground there. */
    static Location spot(Player p, double max) {
        Location eye = p.getEyeLocation();
        World w = p.getWorld();
        RayTraceResult r = w.rayTraceBlocks(eye, eye.getDirection(), max, FluidCollisionMode.NEVER, true);
        Location at;
        if (r == null) at = eye.clone().add(eye.getDirection().multiply(max));
        else {
            at = r.getHitPosition().toLocation(w);
            BlockFace f = r.getHitBlockFace();
            if (f != BlockFace.UP) at.add(flat(eye).multiply(-0.8));
        }
        // straight down the feet would be in it: a little ahead
        Vector out = at.toVector().subtract(p.getLocation().toVector()).setY(0);
        if (out.length() < 1.6) at.add(flat(eye).multiply(1.6 - out.length()));
        double y = floor(w, at.getX(), Math.max(at.getY(), p.getLocation().getY()) + 1.4, at.getZ(), 9);
        if (Double.isNaN(y)) return null;
        return new Location(w, at.getX(), y, at.getZ());
    }

    /** Is a round place level (give or take {@code step}) and free up to {@code high}? */
    static boolean level(Location at, double r, double step, double high) {
        World w = at.getWorld();
        for (int i = 0; i < 8; i++) {
            double a = i * Math.PI / 4, x = at.getX() + Math.cos(a) * r, z = at.getZ() + Math.sin(a) * r, y = floor(w, x, at.getY() + step + 0.05, z, step * 2 + 0.1);
            if (Double.isNaN(y)) return false;
        }
        return !w.hasCollisionsIn(new BoundingBox(at.getX() - r * 0.7, at.getY() + step + 0.05, at.getZ() - r * 0.7, at.getX() + r * 0.7, at.getY() + Math.max(high, step + 0.2), at.getZ() + r * 0.7));
    }

    /** How far a line from the eye passes a point: Infinity when it is behind, too far or out of reach. */
    static double miss(Location eye, Vector dir, Location at, double reach) {
        Vector to = at.toVector().subtract(eye.toVector());
        double along = to.dot(dir);
        if (along < -0.3 || along > reach) return Double.POSITIVE_INFINITY;
        return to.subtract(dir.clone().multiply(along)).length();
    }

    /** A round thing that flies, bounces and rolls. */
    static final class Round {
        final World w;
        final Vector at, v = new Vector();
        final double r;
        /** It touched the ground or a wall in the last step. */
        boolean ground, wall;
        final Quaternionf spin = new Quaternionf();

        Round(Location l, double r) {
            w = l.getWorld();
            at = l.toVector();
            this.r = r;
        }

        private boolean blocked(double x, double y, double z) {
            return w.hasCollisionsIn(BoundingBox.of(new Vector(x, y, z), r, r, r));
        }

        void step(double gravity, double drag, double bounce) {
            v.setY(v.getY() - gravity);
            v.multiply(drag);
            ground = wall = false;
            int n = Math.max(1, (int) Math.ceil(v.length() / (r * 0.9)));
            for (int i = 0; i < n; i++) {
                double x = v.getX() / n, y = v.getY() / n, z = v.getZ() / n;
                if (!blocked(at.getX() + x, at.getY(), at.getZ())) at.setX(at.getX() + x);
                else if (!blocked(at.getX() + x, at.getY() + 0.55, at.getZ()) && Math.abs(v.getY()) < 0.12) at.setX(at.getX() + x).setY(at.getY() + 0.55);
                else {
                    v.setX(-v.getX() * bounce);
                    wall = true;
                }
                if (!blocked(at.getX(), at.getY(), at.getZ() + z)) at.setZ(at.getZ() + z);
                else if (!blocked(at.getX(), at.getY() + 0.55, at.getZ() + z) && Math.abs(v.getY()) < 0.12) at.setZ(at.getZ() + z).setY(at.getY() + 0.55);
                else {
                    v.setZ(-v.getZ() * bounce);
                    wall = true;
                }
                if (!blocked(at.getX(), at.getY() + y, at.getZ())) at.setY(at.getY() + y);
                else {
                    if (y < 0) {
                        ground = true;
                        // right down onto the ground, not a little above it
                        double f = floor(w, at.getX(), at.getY(), at.getZ(), r - y + 0.05);
                        if (!Double.isNaN(f)) at.setY(Math.min(at.getY(), f + r + 0.002));
                    }
                    v.setY(Math.abs(v.getY()) < 0.09 ? 0 : -v.getY() * bounce);
                    if (n > 1) break;
                }
            }
            double go = Math.hypot(v.getX(), v.getZ());
            if (go > 0.004) spin.premul(new Quaternionf().rotationAxis((float) (go / r), (float) (v.getZ() / go), 0, (float) (-v.getX() / go))).normalize();
        }

        Location loc() { return at.toLocation(w); }
    }

    // ---------------------------------------------------------------- who may be played with

    /** Not in a parkour run, a game, staff mode...: gadgets leave those alone. */
    boolean fair(Player o) {
        return o.isOnline() && !o.isDead() && o.getGameMode() != GameMode.SPECTATOR && !plugin.cosmetics().isOff(o) && !plugin.jumpRun().running(o) && !plugin.parkour().inRun(o)
                && !plugin.duty().isOnDuty(o) && !plugin.duels().fighting(o) && !plugin.victory().holds(o)
                && !plugin.crates().inSession(o) && !plugin.lobbyTutorial().playing(o);
    }

    /** A living thing somebody looks at: a player, an NPC, one of the lobby's animals. Not a morph (its player is meant). */
    LivingEntity lookedAt(Player p, double max, double fat) {
        Location eye = p.getEyeLocation();
        RayTraceResult wall = p.getWorld().rayTraceBlocks(eye, eye.getDirection(), max, FluidCollisionMode.NEVER, true);
        double far = wall == null ? max : wall.getHitPosition().distance(eye.toVector());
        RayTraceResult r = p.getWorld().rayTraceEntities(eye, eye.getDirection(), far, fat, e -> body(e, p));
        return r != null && r.getHitEntity() instanceof LivingEntity l ? l : null;
    }

    /** Can something thrown by {@code by} hit this? */
    boolean body(Entity e, Player by) {
        if (!(e instanceof LivingEntity) || e.equals(by) || e instanceof org.bukkit.entity.ArmorStand || e.getScoreboardTags().contains("rl_morph") || e.getScoreboardTags().contains("rl_gadget")) return false;
        return !(e instanceof Player o) || fair(o) && by.canSee(o);
    }

    // ---------------------------------------------------------------- using them

    /** The gadget is already out and the click belongs to it (the next ball, the other portal...). */
    boolean again(Player p, String id) {
        for (Act a : new ArrayList<>(acts)) if (!a.over && a.p.equals(p) && a.id.equals(id) && a.again()) return true;
        return false;
    }

    /** Uses it: null when it worked, otherwise why not (a key of the language files). */
    String use(Player p, String id) {
        Kind k = KINDS.get(id);
        if (p.getVehicle() != null) return "gadget.riding";
        List<Act> mine = new ArrayList<>();
        int here = 0;
        for (Act a : acts) {
            if (a.over) continue;
            if (a.w.equals(p.getWorld())) here++;
            // one big thing at a time; small ones (a banana, a graffiti) may lie about
            if (a.p.equals(p) && (a.id.equals(id) || k.many == 1 && KINDS.get(a.id).many == 1)) mine.add(a);
        }
        if (here - mine.size() >= MAX) return "gadget.full";
        Act a = k.make.get();
        a.g = this;
        a.p = p;
        a.w = p.getWorld();
        a.id = id;
        a.rnd = rnd;
        String no;
        try {
            no = a.begin();
        } catch (RuntimeException e) {
            plugin.getLogger().log(java.util.logging.Level.WARNING, "Gadget " + id, e);
            no = "gadget.noroom";
        }
        if (no != null) {
            a.stop();
            return no;
        }
        for (int i = 0; i <= mine.size() - k.many; i++) mine.get(i).stop();
        acts.add(a);
        return null;
    }

    private int ticks;

    void tick() {
        // the way back for the rewind
        if (++ticks % 2 == 0) for (Player o : Bukkit.getOnlinePlayers())
            if ("rewind".equals(plugin.data(o).gadget) && (plugin.lobby().isLobby(o.getWorld()) || plugin.duels().isWorld(o.getWorld())) && fair(o)) GadgetRides.remember(o);
        for (Act a : new ArrayList<>(acts)) {
            if (a.over) continue;
            Location c = a.middle();
            if (!a.p.isOnline() || !a.p.getWorld().equals(a.w) || a.personal() && !fair(a.p) || plugin.cosmetics().isOff(a.p) || c != null && c.distanceSquared(a.p.getLocation()) > 90 * 90) {
                a.stop();
                continue;
            }
            a.t++;
            try {
                a.tick();
                if (a.stage != null) a.stage.tick(a.t);
                if (a.t % 20 == 0) for (Label l : a.labels) l.show();
            } catch (RuntimeException e) {
                plugin.getLogger().log(java.util.logging.Level.WARNING, "Gadget " + a.id, e);
                a.stop();
            }
        }
        acts.removeIf(a -> a.over);
    }

    /** Everything this player has out goes (their game starts, they leave). */
    void stop(Player p) {
        for (Act a : new ArrayList<>(acts)) if (a.p.equals(p)) a.stop();
    }

    void stopAll() {
        for (Act a : new ArrayList<>(acts)) a.stop();
        acts.clear();
    }

    int running() { return (int) acts.stream().filter(a -> !a.over).count(); }

    // ---------------------------------------------------------------- events

    @EventHandler
    public void onSwing(PlayerAnimationEvent e) {
        if (acts.isEmpty() || e.getAnimationType() != PlayerAnimationType.ARM_SWING || !fair(e.getPlayer())) return;
        swing(e.getPlayer());
    }

    void swing(Player p) {
        Location eye = p.getEyeLocation();
        Vector dir = eye.getDirection();
        for (Act a : new ArrayList<>(acts)) if (!a.over && a.w.equals(p.getWorld())) a.swing(p, eye, dir);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        stop(e.getPlayer());
        GadgetRides.forget(e.getPlayer().getUniqueId());
    }

    @EventHandler
    public void onWorld(PlayerChangedWorldEvent e) {
        stop(e.getPlayer());
        GadgetRides.elsewhere(e.getPlayer());
        GadgetRides.forget(e.getPlayer().getUniqueId());
    }

    /** Things happen once in a while to the same player: true when {@code ticks} have passed since the last time. */
    static final class Pause {
        private final Map<UUID, Integer> last = new HashMap<>();

        boolean ready(Entity e, int now, int ticks) {
            Integer l = last.get(e.getUniqueId());
            if (l != null && now - l < ticks) return false;
            last.put(e.getUniqueId(), now);
            return true;
        }
    }
}
