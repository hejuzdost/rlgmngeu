package eu.theredline.core;

import eu.theredline.core.Gadgets.Act;
import eu.theredline.core.Gadgets.Kind;
import eu.theredline.core.Gadgets.Label;
import eu.theredline.core.Gadgets.Pause;
import eu.theredline.core.GadgetToys.Moves;
import io.papermc.paper.datacomponent.item.ResolvableProfile;
import io.papermc.paper.entity.TeleportFlag;
import org.bukkit.FluidCollisionMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.Animals;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Chicken;
import org.bukkit.entity.Cow;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Mannequin;
import org.bukkit.entity.Pig;
import org.bukkit.entity.Player;
import org.bukkit.entity.Pose;
import org.bukkit.entity.Sheep;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.BoundingBox;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;
import org.joml.Quaternionf;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static eu.theredline.core.Gadgets.flat;
import static eu.theredline.core.Gadgets.floor;
import static eu.theredline.core.Gadgets.pose;
import static eu.theredline.core.Gadgets.rot;
import static eu.theredline.core.Gadgets.turned;
import static eu.theredline.core.Gadgets.yawOf;

/** Gadgets that take somebody along: rides, portals, a flying saucer, a change of size, going back in time. */
final class GadgetRides {
    private GadgetRides() {}

    static void list(Map<String, Kind> m) {
        m.put("grappling_hook", new Kind(3_000, 1, Hook::new));
        m.put("rewind", new Kind(12_000, 1, Rewind::new));
        m.put("mushroom", new Kind(20_000, 1, Mushroom::new));
        m.put("ufo", new Kind(40_000, 1, Ufo::new));
        m.put("toilet", new Kind(20_000, 1, Toilet::new));
        m.put("portal_gun", new Kind(8_000, 1, Portals::new));
        m.put("paper_plane", new Kind(20_000, 1, Plane::new));
        m.put("mirror", new Kind(30_000, 1, Mirror::new));
    }

    /** What is remembered about players between two uses. */
    private static final Map<UUID, ArrayDeque<Location>> WAY = new HashMap<>();
    private static final Set<UUID> SMALL_NEXT = new HashSet<>();

    static void forget(UUID u) {
        WAY.remove(u);
        SMALL_NEXT.remove(u);
        SOFT.remove(u);
    }

    /** Whoever glides down because of a gadget: in another world that would be cheating. */
    private static final Set<UUID> SOFT = new HashSet<>();

    static void elsewhere(Player p) {
        if (SOFT.remove(p.getUniqueId())) p.removePotionEffect(PotionEffectType.SLOW_FALLING);
    }

    static void softly(Player p, int ticks) {
        SOFT.add(p.getUniqueId());
        p.setFallDistance(0);
        p.addPotionEffect(new PotionEffect(PotionEffectType.SLOW_FALLING, ticks, 0, false, false));
    }

    // ================================================================ a seat

    /** An act its owner sits in. The seat is an empty display that glides along; getting off (sneaking) ends the ride. */
    private abstract static class Ride extends Act {
        /** How high over the feet of somebody sitting their seat is. */
        static final double SEAT = 0.6;
        ItemDisplay seat;
        boolean off;

        @Override boolean personal() { return true; }

        /** @param at where the bottom of the rider is */
        boolean sit(Location at) {
            seat = own(w.spawn(turned(at, 0, 0), ItemDisplay.class, d -> d.setTeleportDuration(2)));
            return seat.addPassenger(p);
        }

        void move(Location at) {
            seat.teleport(turned(at, 0, 0), TeleportFlag.EntityState.RETAIN_PASSENGERS);
        }

        boolean sits() {
            return seat != null && seat.isValid() && seat.getPassengers().contains(p);
        }

        /** Off it, and on with this speed (a tick later: getting off moves the player first). */
        void throwOff(Vector v, int slow) {
            off = true;
            if (seat != null) {
                seat.eject();
                drop(seat);
                seat = null;
            }
            if (!p.isOnline()) return;
            if (slow > 0) softly(p, slow);
            Player who = p;
            org.bukkit.Bukkit.getScheduler().runTask(g.plugin, () -> {
                if (who.isOnline() && who.getVehicle() == null) who.setVelocity(v);
            });
        }

        @Override void end() {
            if (seat != null) {
                seat.eject();
                if (p.isOnline() && p.getWorld().equals(w)) softly(p, 60);
            }
        }
    }

    // ================================================================ grappling hook

    /** The hook flies out on its rope, bites and pulls its owner all the way there. Sneaking lets go. */
    private static final class Hook extends Act {
        private ItemDisplay hook;
        private BlockDisplay rope;
        private Vector at, dir;
        private Location goal;
        private int bit = -1, back = -1;

        @Override boolean personal() { return true; }

        @Override String begin() {
            Location eye = p.getEyeLocation();
            dir = eye.getDirection();
            at = eye.toVector().add(dir.clone().multiply(0.6));
            RayTraceResult r = w.rayTraceBlocks(eye, dir, 38, FluidCollisionMode.NEVER, true);
            if (r != null) goal = r.getHitPosition().toLocation(w);
            hook = thing("gd_hook", turned(at.toLocation(w), eye.getYaw(), eye.getPitch()), 0.5);
            rope = blockThing(Material.BROWN_WOOL, hand());
            sound(eye, Sound.ITEM_CROSSBOW_SHOOT, 1, 1.3);
            sound(eye, Sound.ENTITY_FISHING_BOBBER_THROW, 1, 0.7);
            return null;
        }

        private Location hand() {
            Location l = p.getLocation();
            Vector f = flat(l);
            return turned(l, 0, 0).add(-f.getZ() * 0.34 + f.getX() * 0.3, p.getHeight() * 0.55, f.getX() * 0.34 + f.getZ() * 0.3);
        }

        @Override void tick() {
            Location hand = hand();
            if (bit < 0 && back < 0) {
                double far = goal == null ? 24 - at.distance(p.getEyeLocation().toVector()) : at.distance(goal.toVector());
                double step = Math.min(3.2, Math.max(0, far));
                at.add(dir.clone().multiply(step));
                if (far <= 3.3) {
                    if (goal == null) back = t;
                    else {
                        bit = t;
                        at = goal.toVector();
                        sound(goal, Sound.BLOCK_CHAIN_PLACE, 1.2, 0.8);
                        sound(goal, Sound.ENTITY_ARROW_HIT, 1, 0.8);
                        puff(goal, Particle.CRIT, 8, 0.1, 0.2);
                    }
                }
                hook.teleport(turned(at.toLocation(w), hook.getLocation().getYaw(), hook.getLocation().getPitch()));
            } else if (back >= 0) {
                // nothing there: it comes home
                Vector home = hand.toVector().subtract(at);
                if (home.length() < 2.6 || t - back > 14) {
                    sound(hand, Sound.ENTITY_FISHING_BOBBER_RETRIEVE, 0.8, 1.2);
                    stop();
                    return;
                }
                at.add(home.normalize().multiply(2.6));
                hook.teleport(turned(at.toLocation(w), hook.getLocation().getYaw(), hook.getLocation().getPitch()));
            } else {
                Vector way = goal.toVector().subtract(p.getLocation().add(0, 0.9, 0).toVector());
                double far = way.length();
                int since = t - bit;
                if (far < 1.9 || since > 50 || since > 4 && p.isSneaking() || p.getVehicle() != null) {
                    // the last bit up, so it lands on the edge
                    if (p.getVehicle() == null) p.setVelocity(way.lengthSquared() < 0.01 ? new Vector(0, 0.4, 0) : way.normalize().multiply(0.35).setY(0.48));
                    p.setFallDistance(0);
                    sound(p.getLocation(), Sound.ENTITY_FISHING_BOBBER_RETRIEVE, 1, 0.9);
                    stop();
                    return;
                }
                if (since % 2 == 1) p.setVelocity(way.multiply(Math.min(1.35, 0.55 + since * 0.07) / far).add(new Vector(0, 0.06, 0)));
                p.setFallDistance(0);
                if (since % 4 == 0) sound(p.getLocation(), Sound.BLOCK_CHAIN_STEP, 0.6, 1 + since * 0.02);
            }
            rope.teleport(hand);
            Gadgets.bar(rope, hand, at.toLocation(w), 0.05, 1);
        }
    }

    // ================================================================ rewind

    /** Goes back over the last six seconds of its owner's way. */
    private static final class Rewind extends Ride {
        private static final int LAST = 46;
        private List<Location> way;
        private ItemDisplay clock, hand, hand2;

        @Override String begin() {
            ArrayDeque<Location> q = WAY.get(p.getUniqueId());
            if (q == null || q.size() < 15) return "gadget.rewind.none";
            way = new ArrayList<>(q); // the newest first
            double len = 0;
            for (int i = 1; i < way.size(); i++) len += way.get(i).distance(way.get(i - 1));
            if (len < 3) return "gadget.rewind.none";
            Location l = way.getFirst();
            if (!sit(l.clone().add(0, SEAT, 0))) return "gadget.noroom";
            clock = lit("gd_clock", over(l), 0.02);
            hand = lit("gd_clock_hand", over(l), 0.02);
            hand2 = lit("gd_clock_hand", over(l), 0.02);
            for (ItemDisplay d : new ItemDisplay[]{clock, hand, hand2}) d.setTeleportDuration(2);
            sound(l, Sound.BLOCK_BEACON_DEACTIVATE, 1, 1.6);
            sound(l, Sound.BLOCK_PORTAL_TRIGGER, 0.25, 2);
            return null;
        }

        private Location over(Location l) {
            return turned(l.clone().add(0, 2.7, 0), p.getLocation().getYaw() + 180, 0);
        }

        /** Where they were, {@code f} = 0 now, 1 the oldest. */
        private Location when(double f) {
            double k = Math.max(0, Math.min(1, f)) * (way.size() - 1);
            int i = Math.min(way.size() - 2, (int) k);
            Location a = way.get(i), b = way.get(i + 1);
            return a.clone().add(b.clone().subtract(a).toVector().multiply(k - i));
        }

        @Override void tick() {
            // slow at both ends
            double f = Math.min(1, t / (double) LAST), e = f * f * (3 - 2 * f);
            Location l = when(e);
            if (t == 2) pose(clock, new Quaternionf(), 1, 4);
            if (!sits()) {
                stop();
                return;
            }
            move(l.clone().add(0, SEAT, 0));
            Location o = over(l);
            clock.teleport(o);
            Location before = o.clone().add(o.getDirection().multiply(0.1));
            hand.teleport(before);
            hand2.teleport(before);
            // the hands run backwards
            pose(hand, rot(0, 0, t * 37), 1, 1);
            pose(hand2, rot(0, 0, t * 9), 0.75, 1);
            w.spawnParticle(Particle.REVERSE_PORTAL, l.clone().add(0, 1, 0), 6, 0.25, 0.5, 0.25, 0.03);
            dust(l.clone().add(0, 0.2 + (t % 6) * 0.3, 0), 0x9fd8ff, 1, 2, 0.25);
            if (t % 3 == 0) sound(l, Sound.BLOCK_NOTE_BLOCK_HAT, 0.7, 2 - f);
            if (t % 6 == 0) sound(l, Sound.BLOCK_NOTE_BLOCK_BIT, 0.4, 1.8 - f * 1.1);
            if (t >= LAST) {
                Location home = way.getLast();
                WAY.remove(p.getUniqueId());
                throwOff(new Vector(), 0);
                p.teleport(home);
                p.setFallDistance(0);
                puff(home.clone().add(0, 1, 0), Particle.END_ROD, 24, 0.3, 0.08);
                sound(home, Sound.BLOCK_BEACON_ACTIVATE, 1, 1.8);
                sound(home, Sound.BLOCK_NOTE_BLOCK_BELL, 0.8, 1.6);
                stop();
            }
        }
    }

    /** Remembers where players with the cassette were (every other tick, for six seconds). */
    static void remember(Player p) {
        ArrayDeque<Location> q = WAY.computeIfAbsent(p.getUniqueId(), k -> new ArrayDeque<>());
        if (p.getVehicle() != null) return;
        Location l = p.getLocation(), last = q.peekFirst();
        // a teleport cannot be walked back
        if (last != null && (!last.getWorld().equals(l.getWorld()) || last.distanceSquared(l) > 16)) q.clear();
        // standing still is not worth watching again
        else if (last != null && last.distanceSquared(l) < 0.0009) return;
        q.addFirst(l);
        while (q.size() > 60) q.removeLast();
    }

    // ================================================================ size mushroom

    /** One bite makes a giant, the next one a mouse. */
    private static final class Mushroom extends Act {
        private static final NamespacedKey KEY = new NamespacedKey("rlgmng", "gadget_size");
        private static final int LAST = 20 * 14;
        private boolean big;
        private double now;
        private Location before;
        private double walked;

        @Override boolean personal() { return true; }

        @Override String begin() {
            big = !SMALL_NEXT.contains(p.getUniqueId());
            Location l = p.getLocation();
            if (big && w.hasCollisionsIn(new BoundingBox(l.getX() - 0.6, l.getY() + 0.7, l.getZ() - 0.6, l.getX() + 0.6, l.getY() + 4, l.getZ() + 0.6))) return "gadget.mushroom.low";
            if (big) SMALL_NEXT.add(p.getUniqueId());
            else SMALL_NEXT.remove(p.getUniqueId());
            before = l;
            sound(l, Sound.ENTITY_GENERIC_EAT, 1, 0.9);
            sound(l, big ? Sound.BLOCK_BEACON_POWER_SELECT : Sound.ENTITY_BREEZE_DEFLECT, 0.7, big ? 0.7 : 1.7);
            tell(p, big ? "gadget.mushroom.big" : "gadget.mushroom.small");
            return null;
        }

        private static void set(LivingEntity e, Attribute a, double by, AttributeModifier.Operation how) {
            AttributeInstance i = e == null ? null : e.getAttribute(a);
            if (i == null) return;
            i.removeModifier(KEY);
            if (by != 0) i.addTransientModifier(new AttributeModifier(KEY, by, how));
        }

        private void size(double by) {
            now = by;
            set(p, Attribute.SCALE, by, AttributeModifier.Operation.MULTIPLY_SCALAR_1);
            set(g.plugin.cosmetics().morphOf(p), Attribute.SCALE, by, AttributeModifier.Operation.MULTIPLY_SCALAR_1);
        }

        @Override void end() {
            if (now != 0) puff(p.getLocation().add(0, 1, 0), Particle.POOF, 16, 0.4, 0.05);
            size(0);
            set(p, Attribute.STEP_HEIGHT, 0, AttributeModifier.Operation.ADD_NUMBER);
            set(p, Attribute.JUMP_STRENGTH, 0, AttributeModifier.Operation.ADD_NUMBER);
        }

        @Override void tick() {
            double full = big ? 1.2 : -0.68;
            if (t <= 12) {
                // it grows by fits and starts
                size(full * Math.min(1, t / 12.0 + (t < 12 ? Math.sin(t * 1.6) * 0.12 : 0)));
                if (t % 3 == 0) sound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_BIT, 0.6, big ? 0.6 + t * 0.06 : 1.8 - t * 0.08);
                puff(p.getLocation().add(0, 0.8, 0), big ? Particle.FLAME : Particle.SOUL_FIRE_FLAME, 3, 0.3, 0.03);
                if (t == 12 && big) {
                    set(p, Attribute.STEP_HEIGHT, 0.6, AttributeModifier.Operation.ADD_NUMBER);
                    set(p, Attribute.JUMP_STRENGTH, 0.14, AttributeModifier.Operation.ADD_NUMBER);
                }
            } else if (t >= LAST - 10) size(full * Math.max(0, (LAST - t) / 10.0));
            Location l = p.getLocation();
            double d = Math.hypot(l.getX() - before.getX(), l.getZ() - before.getZ());
            before = l;
            @SuppressWarnings("deprecation") boolean ground = p.isOnGround();
            if (ground && d < 3) walked += d;
            if (t > 12 && walked > (big ? 1.9 : 0.35)) {
                walked = 0;
                if (big) {
                    Material under = l.clone().subtract(0, 0.2, 0).getBlock().getType();
                    if (under.isBlock() && !under.isAir()) w.spawnParticle(Particle.BLOCK, l, 14, 0.5, 0.05, 0.5, 0, under.createBlockData());
                    sound(l, Sound.ENTITY_IRON_GOLEM_STEP, 1, 0.5);
                    sound(l, Sound.BLOCK_NOTE_BLOCK_BASEDRUM, 0.8, 0.5);
                } else if (rnd.nextInt(3) == 0) sound(l, Sound.ENTITY_BAT_AMBIENT, 0.12, 2);
            }
            if (t == LAST - 40) sound(l, Sound.BLOCK_NOTE_BLOCK_PLING, 0.6, 0.8);
            if (t >= LAST) {
                sound(l, Sound.ENTITY_ITEM_PICKUP, 0.8, big ? 0.7 : 1.4);
                stop();
            }
        }
    }

    // ================================================================ flying saucer

    /** A saucer comes for the animals; whoever steps into its beam is looked at too and sent back. */
    private static final class Ufo extends Act {
        private static final int COME = 42, GO = 20 * 14;
        private static final double HIGH = 8.5;
        private Location ground, at;
        private Vector from;
        private ItemDisplay ship, beam;
        private LivingEntity cow;
        private int cowAt = -1, cows;
        private final Pause scan = new Pause();
        private final Moves moves = new Moves();
        private final Set<UUID> in = new HashSet<>();

        @Override String begin() {
            ground = Gadgets.spot(p, 14);
            if (ground == null) return "gadget.noroom";
            ground = turned(ground, 0, 0);
            if (w.hasCollisionsIn(new BoundingBox(ground.getX() - 1, ground.getY() + 1.2, ground.getZ() - 1, ground.getX() + 1, ground.getY() + HIGH + 2, ground.getZ() + 1))) return "gadget.ufo.sky";
            double a = rnd.nextDouble() * Math.PI * 2;
            from = new Vector(Math.cos(a) * 34, 26, Math.sin(a) * 34);
            at = ground.clone().add(from);
            ship = lit("gd_ufo", at, 0.3);
            ship.setTeleportDuration(2);
            sound(ground, Sound.BLOCK_BEACON_AMBIENT, 1.5, 1.6);
            return null;
        }

        @Override Location middle() { return ground; }

        private Location home() {
            return ground.clone().add(0, HIGH + Math.sin(t * 0.09) * 0.18, 0);
        }

        @Override void tick() {
            if (t <= COME) {
                double f = t / (double) COME, e = Math.pow(1 - f, 3);
                at = home().add(from.clone().multiply(e)).add(Math.sin(f * 14) * (1 - f) * 2, 0, Math.cos(f * 14) * (1 - f) * 2);
                if (t == 2) pose(ship, new Quaternionf(), 1.7, 30);
                if (t % 5 == 0) sound(at, Sound.BLOCK_NOTE_BLOCK_BIT, 1.2, 0.7 + f + (t % 10 == 0 ? 0.2 : 0));
            } else if (t < GO) at = home();
            if (t < GO) {
                ship.teleport(turned(at, t * 6, t <= COME ? 8 : 0));
                if (t % 3 == 0) dust(at.clone().add(0, -0.4, 0), GadgetModels.HUES[t / 3 % 10], 1.2, 3, 0.9);
            }
            if (t == COME + 4) {
                Location mid = ground.clone().add(0, (HIGH - 0.6) / 2, 0);
                beam = lit("gd_beam", mid, 0.02);
                pose(beam, 0, 0, 0, new Quaternionf(), 0.1, HIGH - 0.6, 0.1, 0);
                sound(ground, Sound.BLOCK_BEACON_ACTIVATE, 1.4, 1.2);
            }
            if (t > COME + 5 && t < GO - 10) {
                if (t % 4 == 0) {
                    double s = 2.5 + Math.sin(t * 0.3) * 0.12;
                    pose(beam, 0, 0, 0, rot(t * 3, 0, 0), s, HIGH - 0.6, s, 4);
                }
                if (t % 2 == 0) {
                    double a = t * 0.5, y = (t % 40) / 40.0 * (HIGH - 1);
                    dust(ground.clone().add(Math.cos(a) * 1.2, y, Math.sin(a) * 1.2), 0x8affc8, 1, 1, 0);
                    puff(ground.clone().add(0, 0.2, 0), Particle.END_ROD, 1, 0.6, 0.02);
                }
                if (t % 30 == 0) sound(at, Sound.BLOCK_BEACON_AMBIENT, 1.5, 1.8);
                lift();
                animal();
            }
            if (t == GO - 10 && beam != null) {
                pose(beam, 0, 0, 0, new Quaternionf(), 0.01, HIGH - 0.6, 0.01, 6);
                sound(ground, Sound.BLOCK_BEACON_DEACTIVATE, 1.2, 1.5);
                if (cow != null) away();
            }
            if (t >= GO) {
                int k = t - GO;
                if (k == 0) sound(at, Sound.ENTITY_FIREWORK_ROCKET_LAUNCH, 1.5, 0.5);
                at.add(from.clone().multiply(-0.0022 * k * k)).add(0, 0.012 * k * k, 0);
                ship.teleport(turned(at, t * 14, -10));
                if (k == 14) pose(ship, new Quaternionf(), 0.1, 10);
                puff(at, Particle.END_ROD, 3, 0.4, 0.02);
                if (k > 24) stop();
            }
        }

        private void lift() {
            for (Player o : near(ground, 13)) {
                moves.note(o);
                Location l = o.getLocation();
                double dx = ground.getX() - l.getX(), dz = ground.getZ() - l.getZ(), y = l.getY() - ground.getY();
                boolean inside = Math.hypot(dx, dz) < 1.35 && y > -0.6 && y < HIGH;
                if (!inside || o.getVehicle() != null || o.isFlying() || o.isSneaking()) {
                    in.remove(o.getUniqueId());
                    continue;
                }
                Integer sent = done.get(o.getUniqueId());
                if (sent != null && t - sent < 70) continue;
                if (in.add(o.getUniqueId())) {
                    sound(l, Sound.ENTITY_EVOKER_CAST_SPELL, 0.8, 1.6);
                    tell(o, "gadget.ufo.in");
                }
                o.setFallDistance(0);
                if (y > HIGH - 3.4) {
                    // looked over, and thrown out
                    done.put(o.getUniqueId(), t);
                    double a = rnd.nextDouble() * Math.PI * 2;
                    softly(o, 70);
                    o.setVelocity(new Vector(Math.cos(a) * 0.85, 0.3, Math.sin(a) * 0.85));
                    puff(l.add(0, 1, 0), Particle.ELECTRIC_SPARK, 40, 0.4, 0.3);
                    sound(at, Sound.BLOCK_NOTE_BLOCK_BIT, 1, 1.8);
                    sound(at, Sound.ENTITY_VILLAGER_NO, 0.8, 1.8);
                    Location above = at.clone().add(0, 1.9, 0);
                    int k = rnd.nextInt(6);
                    if (verdict == null) verdict = label(above, 1.3);
                    verdict.move(above);
                    verdict.text("gadget.ufo.scan." + k, o.getName());
                    said = t;
                    tell(o, "gadget.ufo.scan." + k, o.getName());
                } else if (t % 2 == 0) o.setVelocity(new Vector(dx * 0.12, 0.3, dz * 0.12));
            }
            if (verdict != null && t - said == 70) verdict.text("gadget.empty");
        }

        private final Map<UUID, Integer> done = new HashMap<>();
        private Label verdict;
        private int said;

        private void animal() {
            if (cow == null) {
                if (cows >= 3 || cowAt >= 0 && t - cowAt < 16) return;
                Class<? extends Animals> c = List.of(Cow.class, Pig.class, Sheep.class, Chicken.class).get(rnd.nextInt(4));
                cow = own(w.spawn(ground, c, x -> {
                    x.setAI(false);
                    x.setGravity(false);
                    x.setInvulnerable(true);
                    x.setCollidable(false);
                    x.setSilent(true);
                    x.setAdult();
                }));
                for (Player v : w.getPlayers()) CosmeticManager.noPush(v, cow);
                puff(ground.clone().add(0, 0.6, 0), Particle.POOF, 12, 0.4, 0.03);
                cows++;
                cowAt = t;
                return;
            }
            int k = t - cowAt;
            if (k < 12) return;
            double f = Math.min(1, (k - 12) / 62.0);
            cow.teleport(turned(ground.clone().add(0, f * f * (HIGH - 1.2), 0), k * 9, 0));
            cow.setBodyYaw(k * 9);
            if (k % 22 == 13) sound(cow.getLocation(), cow instanceof Cow ? Sound.ENTITY_COW_AMBIENT : cow instanceof Pig ? Sound.ENTITY_PIG_AMBIENT : cow instanceof Sheep ? Sound.ENTITY_SHEEP_AMBIENT : Sound.ENTITY_CHICKEN_HURT, 1, 1 + f * 0.8);
            AttributeInstance s = cow.getAttribute(Attribute.SCALE);
            if (s != null && f > 0.6) s.setBaseValue(Math.max(0.1, 1 - (f - 0.6) * 2.2));
            if (f >= 1) away();
        }

        private void away() {
            puff(cow.getLocation(), Particle.END_ROD, 10, 0.2, 0.05);
            sound(at, Sound.ENTITY_ITEM_PICKUP, 1.2, 0.6);
            CosmeticManager.canPush(w, cow);
            drop(cow);
            cow = null;
            cowAt = t;
        }

        @Override void end() {
            if (cow != null) CosmeticManager.canPush(w, cow);
        }
    }

    // ================================================================ rocket toilet

    /** Sit down, count to three, flush. */
    private static final class Toilet extends Ride {
        private static final double SIZE = 1.2;
        private static final int START = 52;
        private Location at;
        private double yaw, v, top, flown;
        private ItemDisplay d;
        private int boom = -1;

        @Override String begin() {
            Location l = p.getLocation();
            double y = floor(w, l.getX(), l.getY() + 0.4, l.getZ(), 4);
            if (Double.isNaN(y)) return "gadget.noroom";
            at = new Location(w, l.getX(), y, l.getZ());
            // the narrowest place over it says how high it goes
            top = 26;
            for (double[] o : new double[][]{{0, 0}, {0.6, 0}, {-0.6, 0}, {0, 0.6}, {0, -0.6}}) {
                RayTraceResult r = w.rayTraceBlocks(at.clone().add(o[0], 1.2, o[1]), new Vector(0, 1, 0), 32, FluidCollisionMode.NEVER, true);
                if (r != null) top = Math.min(top, r.getHitPosition().getY() - y - 4);
            }
            if (top < 6) return "gadget.toilet.low";
            yaw = l.getYaw();
            d = thing("gd_toilet", body(), 0.05);
            if (!sit(place())) return "gadget.noroom";
            sound(at, Sound.BLOCK_STONE_PLACE, 1, 0.8);
            sound(at, Sound.ENTITY_VILLAGER_CELEBRATE, 0.6, 0.7);
            return null;
        }

        private Location body() {
            return turned(at.clone().add(0, 0.5 * SIZE, 0), yaw, 0);
        }

        /** On the seat, a little ahead of the middle. */
        private Location place() {
            Vector f = flat(turned(at, yaw, 0));
            return at.clone().add(f.multiply(0.08)).add(0, 9.0 / 16 * SIZE, 0);
        }

        private void count(String s, double pitch) {
            p.sendTitlePart(net.kyori.adventure.title.TitlePart.TIMES, net.kyori.adventure.title.Title.Times.times(java.time.Duration.ZERO, java.time.Duration.ofMillis(700), java.time.Duration.ofMillis(150)));
            p.sendTitlePart(net.kyori.adventure.title.TitlePart.SUBTITLE, Text.mm(Lang.t(p, "gadget.toilet.count")));
            p.sendTitlePart(net.kyori.adventure.title.TitlePart.TITLE, Text.mm(s));
            sound(at, Sound.BLOCK_NOTE_BLOCK_PLING, 0.8, pitch);
        }

        @Override void tick() {
            if (boom >= 0) {
                paper();
                return;
            }
            if (t == 1) pose(d, new Quaternionf(), SIZE, 6);
            if (!sits()) {
                // stood up: before the start it is just put away, in the air they glide down
                puff(body(), Particle.POOF, 14, 0.4, 0.04);
                if (flown > 0) softly(p, 100);
                off = true;
                drop(seat);
                seat = null;
                stop();
                return;
            }
            if (t == 10) count("<red><bold>3", 0.8);
            if (t == 24) count("<gold><bold>2", 0.95);
            if (t == 38) count("<green><bold>1", 1.1);
            if (t == 42) {
                sound(at, Sound.ITEM_BUCKET_EMPTY, 1.2, 0.6);
                sound(at, Sound.ENTITY_GENERIC_SPLASH, 0.8, 0.8);
            }
            if (t > 24 && t < START) {
                double shake = (t - 24) / 28.0 * 5;
                pose(d, rot(0, rnd.nextGaussian() * shake, rnd.nextGaussian() * shake), SIZE, 1);
                puff(at.clone().add(0, 0.1, 0), Particle.CAMPFIRE_COSY_SMOKE, 1, 0.3, 0.01);
                if (t > 40) puff(at.clone().add(0, 0.7, 0), Particle.SPLASH, 8, 0.3, 0.1);
            }
            if (t < START) return;
            if (t == START) {
                count("<aqua><bold>" + Lang.t(p, "gadget.toilet.go"), 1.6);
                sound(at, Sound.ENTITY_FIREWORK_ROCKET_LAUNCH, 1.4, 0.7);
                sound(at, Sound.ENTITY_GENERIC_EXPLODE, 0.5, 1.4);
                puff(at.clone().add(0, 0.2, 0), Particle.CLOUD, 40, 0.6, 0.12);
            }
            v = Math.min(0.85, v + 0.028);
            flown += v;
            at.add(0, v, 0);
            yaw += Math.min(9, flown * 0.7);
            d.teleport(body());
            pose(d, rot(0, rnd.nextGaussian() * 2, rnd.nextGaussian() * 2), SIZE, 1);
            move(place());
            for (int s = -1; s <= 1; s += 2) {
                Vector side = flat(turned(at, yaw + 90, 0)).multiply(0.65 * s);
                w.spawnParticle(Particle.FLAME, at.clone().add(side), 4, 0.06, 0.1, 0.06, 0.03);
                w.spawnParticle(Particle.CLOUD, at.clone().add(side).subtract(0, 0.4, 0), 2, 0.08, 0.1, 0.08, 0.02);
            }
            w.spawnParticle(Particle.FALLING_WATER, at, 6, 0.25, 0.1, 0.25, 0);
            if (t % 5 == 0) sound(at, Sound.ENTITY_BLAZE_SHOOT, 0.4, 0.7 + v * 0.6);
            if (flown < top) return;
            // the top: it has done its duty
            boom = t;
            Location c = at.clone().add(0, 0.8, 0);
            throwOff(new Vector(0, 0.45, 0), 160);
            drop(d);
            VictoryStage st = stage(turned(at.clone().subtract(0, flown, 0), 0, 0));
            for (int i = 0; i < 22; i++) st.fling(rnd.nextInt(5) == 0 ? Material.RED_CONCRETE : rnd.nextInt(4) == 0 ? Material.LIGHT_BLUE_CONCRETE : Material.QUARTZ_BLOCK, 0, flown + 0.8, 0, rnd.nextGaussian() * 0.22, 0.25 + rnd.nextDouble() * 0.4, rnd.nextGaussian() * 0.22, 0.16 + rnd.nextDouble() * 0.24, 44);
            puff(c, Particle.EXPLOSION, 3, 0.5, 0);
            puff(c, Particle.SPLASH, 80, 0.8, 0.3);
            puff(c, Particle.FIREWORK, 50, 0.2, 0.22);
            sound(c, Sound.ENTITY_GENERIC_EXPLODE, 1, 1.2);
            sound(c, Sound.ENTITY_FIREWORK_ROCKET_TWINKLE, 1, 1);
            sound(c, Sound.ENTITY_GENERIC_SPLASH, 1, 1);
        }

        /** Down with a streamer of toilet paper. */
        private void paper() {
            @SuppressWarnings("deprecation") boolean ground = p.isOnGround();
            int k = t - boom;
            if (k > 10 && ground || k > 170) {
                if (k > 48) {
                    p.removePotionEffect(PotionEffectType.SLOW_FALLING);
                    stop();
                }
                return;
            }
            Location l = p.getLocation().add(0, 1.9, 0);
            for (int i = 0; i < 3; i++) dust(l.clone().add(Math.sin((t + i / 3.0) * 0.35) * 0.4, i * 0.12, Math.cos((t + i / 3.0) * 0.35) * 0.4), 0xffffff, 1.5, 1, 0.01);
        }

        @Override void end() {
            if (boom < 0) super.end();
        }
    }

    // ================================================================ portal gun

    /** Two portals, blue and orange; every click moves one. Everybody can walk through. */
    private static final class Portals extends Act {
        private static final int LAST = 20 * 50;

        private static final class Gate {
            Location c;
            Vector n;
            boolean floor;
            /** Where the feet are of somebody who comes out. */
            Location out;
            ItemDisplay d;
        }

        private final Gate[] gate = new Gate[2];
        private int next, shot;
        private final Moves moves = new Moves();
        private final Pause pass = new Pause();
        private final Map<Player, Vector> push = new HashMap<>();
        private static final int[] COLOR = {0x3aa0ff, 0xff8a2e};

        @Override String begin() {
            String no = shoot(0);
            if (no == null) {
                next = 1;
                tell(p, "gadget.portal.second");
            }
            return no;
        }

        @Override Location middle() { return gate[0] == null ? null : gate[0].c; }

        @Override boolean again() {
            if (t - shot < 8) return true;
            shot = t;
            String no = p.getLocation().distanceSquared(gate[0].c) > 80 * 80 ? "gadget.portal.nowall" : shoot(next);
            if (no != null) {
                tell(p, no);
                sound(p.getLocation(), Sound.BLOCK_FIRE_EXTINGUISH, 0.4, 1.6);
                return true;
            }
            if (next == 1 && t < 20 * 30) tell(p, "gadget.portal.open");
            next = 1 - next;
            return true;
        }

        private String shoot(int i) {
            Location eye = p.getEyeLocation();
            RayTraceResult r = w.rayTraceBlocks(eye, eye.getDirection(), 45, FluidCollisionMode.NEVER, true);
            if (r == null || r.getHitBlockFace() == null || r.getHitBlockFace() == BlockFace.DOWN) return "gadget.portal.nowall";
            Gate q = new Gate();
            q.n = r.getHitBlockFace().getDirection();
            q.floor = r.getHitBlockFace() == BlockFace.UP;
            q.c = r.getHitPosition().toLocation(w);
            if (q.floor) q.out = q.c.clone().add(0, 0.15, 0);
            else {
                // its lower edge on the ground when the ground is near
                Location f = q.c.clone().add(q.n.clone().multiply(0.45));
                double y = floor(w, f.getX(), f.getY() + 0.05, f.getZ(), 2.6);
                if (!Double.isNaN(y)) q.c.setY(y + 1.12);
                q.out = q.c.clone().add(q.n.clone().multiply(0.75)).subtract(0, 1.08, 0);
            }
            // whoever comes out needs room to stand
            BoundingBox body = new BoundingBox(q.out.getX() - 0.31, q.out.getY() + 0.02, q.out.getZ() - 0.31, q.out.getX() + 0.31, q.out.getY() + 1.82, q.out.getZ() + 0.31);
            if (w.hasCollisionsIn(body)) return "gadget.portal.nowall";
            Gate o = gate[1 - i];
            if (o != null && o.c.distanceSquared(q.c) < 2) return "gadget.portal.close";
            // a flat picture shows its right side to the back: it looks into the wall
            Location at = turned(q.c.clone().add(q.n.clone().multiply(0.05)), q.floor ? eye.getYaw() : yawOf(q.n.clone().multiply(-1)), q.floor ? 90 : 0);
            if (gate[i] != null) drop(gate[i].d);
            q.d = lit(i == 0 ? "gd_portal_blue" : "gd_portal_orange", at, 0.02);
            q.d.setTeleportDuration(0);
            gate[i] = q;
            grow = t;
            Vector way = q.c.toVector().subtract(eye.toVector());
            int steps = (int) Math.min(60, way.length() * 2);
            for (int k = 2; k < steps; k++) dust(eye.clone().add(way.clone().multiply(k / (double) steps)).subtract(0, 0.2 * (1 - k / (double) steps), 0), COLOR[i], 0.8, 1, 0.01);
            sound(eye, Sound.ENTITY_ILLUSIONER_CAST_SPELL, 0.8, i == 0 ? 1.7 : 1.4);
            sound(q.c, Sound.BLOCK_END_PORTAL_FRAME_FILL, 1, i == 0 ? 1.2 : 0.9);
            for (int k = 0; k < 18; k++) dust(q.c.clone().add(new Vector(rnd.nextGaussian(), rnd.nextGaussian(), rnd.nextGaussian()).multiply(0.4)), COLOR[i], 1.1, 1, 0);
            return null;
        }

        private int grow;

        @Override void tick() {
            if (t == grow + 1) for (Gate q : gate) if (q != null) pose(q.d, 0, 0, 0, new Quaternionf(), 2.3, 2.25, 0.35, 5);
            // the speed they came with goes on, on the other side
            push.forEach((o, v) -> {
                if (o.isOnline() && o.getVehicle() == null) o.setVelocity(v);
            });
            push.clear();
            for (int i = 0; i < 2; i++) if (gate[i] != null && t % 3 == i) {
                Gate q = gate[i];
                double a = rnd.nextDouble() * Math.PI * 2;
                Vector side = q.floor ? new Vector(1, 0, 0) : new Vector(-q.n.getZ(), 0, q.n.getX()), up = q.floor ? new Vector(0, 0, 1) : new Vector(0, 1, 0);
                dust(q.c.clone().add(side.multiply(Math.cos(a) * 0.6)).add(up.multiply(Math.sin(a) * 1.05)).add(q.n.clone().multiply(0.08)), COLOR[i], 0.8, 1, 0.02);
            }
            if (t % 60 == 0) for (Gate q : gate) if (q != null) sound(q.c, Sound.BLOCK_PORTAL_AMBIENT, 0.12, 1.8);
            if (gate[1] != null) for (Player o : near(gate[0].c, 100)) {
                moves.note(o);
                if (o.getVehicle() != null) continue;
                for (int i = 0; i < 2; i++) if (inside(gate[i], o) && pass.ready(o, t, 12)) {
                    go(o, gate[i], gate[1 - i], 1 - i);
                    break;
                }
            }
            if (t == LAST) for (Gate q : gate) if (q != null) pose(q.d, new Quaternionf(), 0.01, 6);
            if (t > LAST + 6) stop();
        }

        private boolean inside(Gate q, Player o) {
            Vector v = o.getLocation().toVector().subtract(q.c.toVector());
            if (q.floor) return Math.abs(v.getX()) < 0.6 && Math.abs(v.getZ()) < 0.75 && v.getY() > -0.5 && v.getY() < 0.2;
            double ahead = v.dot(q.n), side = Math.abs(v.getX() * -q.n.getZ() + v.getZ() * q.n.getX()), high = v.getY() + 0.9;
            // near enough to touch it, and going in rather than standing before it
            return ahead > -0.3 && ahead < 0.42 && side < 0.55 && Math.abs(high) < 0.85 && (ahead < 0.34 || moves.of(o).dot(q.n) < -0.02);
        }

        private void go(Player o, Gate a, Gate b, int color) {
            Vector v = moves.of(o);
            double speed = Math.min(1.6, v.length());
            Location l = o.getLocation(), to = b.out.clone();
            double yaw = b.floor ? l.getYaw() : a.floor ? yawOf(b.n) : yawOf(b.n) + (l.getYaw() - yawOf(a.n.clone().multiply(-1)));
            sound(l, Sound.ENTITY_ENDERMAN_TELEPORT, 0.7, 1.5);
            o.teleport(turned(to, yaw, b.floor ? l.getPitch() : l.getPitch() * 0.5));
            o.setFallDistance(0);
            push.put(o, b.floor ? new Vector(v.getX() * 0.4, Math.max(0.72, speed), v.getZ() * 0.4) : b.n.clone().multiply(Math.max(0.42, speed)).setY(0.12));
            sound(to, Sound.ENTITY_ENDERMAN_TELEPORT, 0.7, 1.8);
            for (int k = 0; k < 14; k++) dust(to.clone().add(rnd.nextGaussian() * 0.3, 0.9 + rnd.nextGaussian() * 0.5, rnd.nextGaussian() * 0.3), COLOR[color], 1.1, 1, 0);
        }
    }

    // ================================================================ paper plane

    /** A paper plane big enough to sit on: it glides where its rider looks, faster downwards. */
    private static final class Plane extends Ride {
        private static final double SIZE = 1.15;
        private static final int LAST = 20 * 16;
        private Vector at;
        private ItemDisplay d;
        private double yaw, pitch, roll, speed = 0.75, startX, startY, startZ;

        @Override String begin() {
            Location l = p.getLocation();
            if (w.hasCollisionsIn(new BoundingBox(l.getX() - 0.8, l.getY() + 0.7, l.getZ() - 0.8, l.getX() + 0.8, l.getY() + 3.4, l.getZ() + 0.8))) return "gadget.noroom";
            at = l.toVector().add(new Vector(0, 0.75, 0));
            startX = l.getX();
            startY = l.getY();
            startZ = l.getZ();
            yaw = l.getYaw();
            pitch = -28;
            d = thing("gd_paper_plane", turned(at.toLocation(w), yaw, pitch), 0.1);
            d.setTeleportDuration(2);
            if (!sit(place())) return "gadget.noroom";
            sound(l, Sound.ITEM_BOOK_PAGE_TURN, 1.2, 0.7);
            sound(l, Sound.ENTITY_ENDER_DRAGON_FLAP, 0.5, 1.6);
            tell(p, "gadget.plane.help");
            return null;
        }

        private Location place() {
            return at.toLocation(w).add(0, 0.12 * SIZE, 0);
        }

        @Override void tick() {
            if (t == 1) pose(d, new Quaternionf(), SIZE, 6);
            if (!sits()) {
                softly(p, 100);
                off = true;
                drop(seat);
                seat = null;
                fold();
                return;
            }
            Location look = p.getLocation();
            double want = t < 14 ? -30 : Math.max(-42, Math.min(62, look.getPitch()));
            // it can't climb without speed, nor out of the sky
            if (speed < 0.45 && want < 12) want = 12;
            if (at.getY() > startY + 32 && want < 4) want = 4;
            pitch += Math.max(-3.5, Math.min(3.5, (want - pitch) * 0.2));
            // far out it turns back by itself: there is nothing but the void
            boolean far = Math.hypot(at.getX() - startX, at.getZ() - startZ) > 85;
            double to = far ? yawOf(new Vector(startX - at.getX(), 0, startZ - at.getZ())) : look.getYaw();
            double turn = ((to - yaw) % 360 + 540) % 360 - 180, by = Math.max(-5.5, Math.min(5.5, turn * 0.16));
            yaw += by;
            roll += (by * 8 - roll) * 0.25;
            speed += Math.sin(Math.toRadians(pitch)) * 0.03 - 0.0012;
            speed = Math.max(0.4, Math.min(1.35, speed));
            Vector v = turned(look, yaw, pitch).getDirection().multiply(speed);
            // two looks ahead on the way of one tick: nothing is flown through
            for (double f : new double[]{0.5, 1}) {
                Vector q = at.clone().add(v.clone().multiply(f));
                if (!w.hasCollisionsIn(new BoundingBox(q.getX() - 0.45, q.getY() - 0.25, q.getZ() - 0.45, q.getX() + 0.45, q.getY() + 1.15, q.getZ() + 0.45))) continue;
                boolean landing = pitch > -5 && speed < 0.9 && !Double.isNaN(floor(w, at.getX(), at.getY() + 0.1, at.getZ(), 1.4));
                throwOff(landing ? v.multiply(0.4).setY(0.25) : v.multiply(-0.25).setY(0.35), 50);
                if (!landing) {
                    chips(at.toLocation(w), Material.PAPER, 30, 0.5, 0.12);
                    sound(at.toLocation(w), Sound.ENTITY_ITEM_BREAK, 0.8, 1.3);
                    tell(p, "gadget.plane.crash");
                }
                fold();
                return;
            }
            at.add(v);
            Location l = turned(at.toLocation(w), yaw, pitch);
            d.teleport(l);
            pose(d, rot(0, 0, roll), SIZE, 2);
            move(place());
            if (t % 2 == 0) for (int s = -1; s <= 1; s += 2) {
                Vector tip = flat(turned(l, yaw + 90, 0)).multiply(1.25 * s).subtract(flat(turned(l, yaw, 0)).multiply(1.1));
                w.spawnParticle(Particle.CLOUD, l.clone().add(tip), 0, 0, 0, 0, 0);
            }
            if (t % 14 == 0) sound(l, Sound.ITEM_ELYTRA_FLYING, 0.08 + speed * 0.06, 1.2 + speed * 0.4);
            if (t == LAST - 40) tell(p, "gadget.plane.end");
            if (t > LAST || at.getY() < startY - 45) {
                throwOff(v.multiply(0.6), 120);
                fold();
            }
        }

        private void fold() {
            Location l = at.toLocation(w);
            puff(l, Particle.CLOUD, 10, 0.4, 0.03);
            sound(l, Sound.ITEM_BOOK_PAGE_TURN, 1, 1.3);
            stop();
        }
    }

    // ================================================================ mirror

    /** Five doubles do what their owner does, turned round a point: like in a kaleidoscope. */
    private static final class Mirror extends Act {
        private static final int LAST = 20 * 18, N = 5;
        private static final Set<Pose> POSES = Set.copyOf(Mannequin.validPoses());
        private Location mid;
        private final Mannequin[] twin = new Mannequin[N];

        @Override boolean personal() { return true; }

        @Override String begin() {
            Location l = p.getLocation();
            mid = turned(l.clone().add(flat(l).multiply(2)), 0, 0);
            ResolvableProfile face = ResolvableProfile.resolvableProfile(p.getPlayerProfile());
            for (int i = 0; i < N; i++) {
                twin[i] = own(w.spawn(where(i), Mannequin.class, m -> {
                    m.setProfile(face);
                    m.setDescription(null);
                    m.setImmovable(true);
                    m.setGravity(false);
                    m.setInvulnerable(true);
                    m.setCollidable(false);
                    m.setSilent(true);
                    m.setMainHand(p.getMainHand());
                }));
                for (Player v : w.getPlayers()) CosmeticManager.noPush(v, twin[i]);
                puff(twin[i].getLocation().add(0, 1, 0), Particle.END_ROD, 10, 0.25, 0.04);
            }
            dress();
            sound(l, Sound.ENTITY_ILLUSIONER_MIRROR_MOVE, 1, 1);
            sound(l, Sound.BLOCK_AMETHYST_BLOCK_RESONATE, 1, 1.4);
            tell(p, "gadget.mirror.help");
            return null;
        }

        private Location where(int i) {
            Location l = p.getLocation();
            double a = (i + 1) * Math.PI / 3, x = l.getX() - mid.getX(), z = l.getZ() - mid.getZ();
            return new Location(w, mid.getX() + x * Math.cos(a) + z * Math.sin(a), l.getY(), mid.getZ() - x * Math.sin(a) + z * Math.cos(a), (float) (l.getYaw() - Math.toDegrees(a)), l.getPitch());
        }

        private void dress() {
            var from = p.getInventory();
            for (Mannequin m : twin) for (EquipmentSlot s : new EquipmentSlot[]{EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET, EquipmentSlot.HAND}) m.getEquipment().setItem(s, from.getItem(s), true);
        }

        @Override void swing(Player who, Location eye, Vector dir) {
            if (who.equals(p)) for (Mannequin m : twin) m.swingMainHand();
        }

        @Override void tick() {
            Location l = p.getLocation();
            // the point they turn round comes along when the owner walks away
            Vector far = l.toVector().subtract(mid.toVector()).setY(0);
            if (far.length() > 5) mid.add(far.multiply((far.length() - 5) / far.length()));
            Pose pose = p.getPose();
            boolean hop = t % 6 == 0;
            for (int i = 0; i < N; i++) {
                Mannequin m = twin[i];
                if (!m.isValid()) {
                    stop();
                    return;
                }
                Location to = where(i);
                m.teleport(to);
                m.setBodyYaw(to.getYaw());
                if (POSES.contains(pose) && m.getPose() != pose) m.setPose(pose);
                if (hop) dust(to.clone().add(0, 0.05, 0), 0xa9e6ff, 0.8, 1, 0.25);
            }
            if (t % 10 == 0) dress();
            if (t >= LAST) stop();
        }

        @Override void end() {
            for (Mannequin m : twin) if (m != null) {
                CosmeticManager.canPush(w, m);
                Location c = m.getLocation().add(0, 1, 0);
                w.spawnParticle(Particle.BLOCK, c, 24, 0.25, 0.5, 0.25, 0, Material.LIGHT_BLUE_STAINED_GLASS.createBlockData());
            }
            sound(mid, Sound.BLOCK_GLASS_BREAK, 1, 1.1);
        }
    }
}
