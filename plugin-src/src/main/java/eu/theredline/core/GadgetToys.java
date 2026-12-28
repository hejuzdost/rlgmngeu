package eu.theredline.core;

import eu.theredline.core.Gadgets.Act;
import eu.theredline.core.Gadgets.Kind;
import eu.theredline.core.Gadgets.Label;
import eu.theredline.core.Gadgets.Pause;
import eu.theredline.core.Gadgets.Round;
import org.bukkit.Color;
import org.bukkit.FluidCollisionMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.util.BoundingBox;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;
import org.joml.Quaternionf;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static eu.theredline.core.Gadgets.flat;
import static eu.theredline.core.Gadgets.floor;
import static eu.theredline.core.Gadgets.pose;
import static eu.theredline.core.Gadgets.rot;
import static eu.theredline.core.Gadgets.turned;
import static eu.theredline.core.Gadgets.yawOf;

/** Gadgets that are thrown or put on the ground, mostly for everybody around to play with. */
final class GadgetToys {
    private GadgetToys() {}

    static void list(Map<String, Kind> m) {
        m.put("trampoline", new Kind(25_000, 1, Trampoline::new));
        m.put("banana", new Kind(4_000, 3, Banana::new));
        m.put("bubbles", new Kind(8_000, 2, Bubbles::new));
        m.put("confetti_cannon", new Kind(4_000, 2, Confetti::new));
        m.put("pie", new Kind(3_000, 4, Pie::new));
        m.put("ducklings", new Kind(25_000, 1, Ducklings::new));
        m.put("spray", new Kind(6_000, 2, Spray::new));
        m.put("beach_ball", new Kind(25_000, 1, BeachBall::new));
        m.put("rain_cloud", new Kind(18_000, 1, RainCloud::new));
        m.put("piano", new Kind(35_000, 1, Piano::new));
        m.put("pinata", new Kind(45_000, 1, Pinata::new));
        m.put("bowling", new Kind(20_000, 1, Bowling::new));
        m.put("disco_ball", new Kind(25_000, 1, Disco::new));
        m.put("black_hole", new Kind(25_000, 1, BlackHole::new));
    }

    /** What a gadget does to somebody's movement: their own way plus a push. */
    static final class Moves {
        private final Map<UUID, Vector> last = new HashMap<>();
        private final Map<UUID, Vector> now = new HashMap<>();

        /** Call once a tick for everybody who matters. */
        void note(Player p) {
            Vector at = p.getLocation().toVector(), old = last.put(p.getUniqueId(), at);
            now.put(p.getUniqueId(), old == null || old.distanceSquared(at) > 9 ? new Vector() : at.clone().subtract(old));
        }

        Vector of(Player p) {
            return now.getOrDefault(p.getUniqueId(), new Vector()).clone();
        }
    }

    private static final Material[] CONFETTI = {Material.RED_CONCRETE, Material.ORANGE_CONCRETE, Material.YELLOW_CONCRETE, Material.LIME_CONCRETE, Material.LIGHT_BLUE_CONCRETE, Material.BLUE_CONCRETE, Material.PURPLE_CONCRETE,
            Material.PINK_CONCRETE, Material.WHITE_CONCRETE};

    /** A handful of paper: it bursts out, then flutters to the ground. {@code dir} null = all round. */
    static final class Paper {
        private record Bit(BlockDisplay d, Vector far, double down, double size) {}
        private final List<Bit> bits = new ArrayList<>();
        private int t;

        Paper(Act a, Location at, Vector dir, int n, double power) {
            Location from = turned(at, 0, 0);
            for (int i = 0; i < n; i++) {
                Vector v = new Vector(a.rnd.nextGaussian(), a.rnd.nextGaussian() * 0.7 + 0.25, a.rnd.nextGaussian()).multiply(dir == null ? 0.75 : 0.42);
                if (dir != null) v.add(dir.clone().multiply(0.7 + a.rnd.nextDouble() * 1.5));
                v.multiply(power);
                RayTraceResult hit = a.w.rayTraceBlocks(from, v.clone().normalize(), v.length(), FluidCollisionMode.NEVER, true);
                if (hit != null) v = hit.getHitPosition().subtract(from.toVector()).multiply(0.9);
                double y = floor(a.w, from.getX() + v.getX(), from.getY() + v.getY(), from.getZ() + v.getZ(), 8);
                double size = 0.13 + a.rnd.nextDouble() * 0.1;
                BlockDisplay d = a.blockThing(CONFETTI[a.rnd.nextInt(CONFETTI.length)], from);
                d.setBrightness(new Display.Brightness(15, 15));
                bits.add(new Bit(d, v, Double.isNaN(y) ? v.getY() - 6 : y - from.getY() + 0.03, size));
            }
        }

        /** False = it is over. */
        boolean tick(Act a) {
            t++;
            for (Bit b : bits) {
                double tx = a.rnd.nextDouble() * 360, tz = a.rnd.nextDouble() * 360;
                if (t == 2) pose(b.d, b.far.getX(), b.far.getY(), b.far.getZ(), rot(tx, tz, 0), b.size, 0.015, b.size * 0.7, 6);
                // down in a few swings
                else if (t == 8 || t == 18 || t == 28) {
                    double f = (t - 8) / 10.0 / 3 + 1 / 3.0, sway = t == 28 ? 0 : 0.35;
                    pose(b.d, b.far.getX() + a.rnd.nextGaussian() * sway, b.far.getY() + (b.down - b.far.getY()) * f, b.far.getZ() + a.rnd.nextGaussian() * sway, t == 28 ? rot(tx, 0, 0) : rot(tx, tz, 0), b.size, 0.015, b.size * 0.7, 10);
                } else if (t == 60) pose(b.d, b.far.getX(), b.down - 0.03, b.far.getZ(), rot(0, 0, 0), 0.001, 0.001, 0.001, 8);
                else if (t == 70) a.drop(b.d);
            }
            return t < 70;
        }
    }

    // ================================================================ trampoline

    /** Everybody can jump on it, higher with every jump in a row. */
    private static final class Trampoline extends Act {
        private static final int LAST = 20 * 22;
        private Location at;
        private ItemDisplay frame, net;
        private final Moves moves = new Moves();
        private final Map<UUID, int[]> row = new HashMap<>(); // jumps in a row, the tick of the last one

        @Override String begin() {
            at = Gadgets.spot(p, 5);
            if (at == null || !Gadgets.level(at, 1.3, 0.6, 3)) return "gadget.noroom";
            Location mid = at.clone().add(0, 0.5, 0);
            frame = thing("gd_tramp_frame", mid, 0.05);
            net = thing("gd_tramp_net", mid, 0.05);
            sound(at, Sound.BLOCK_BARREL_OPEN, 1, 0.8);
            sound(at, Sound.ENTITY_SLIME_JUMP, 0.8, 0.7);
            return null;
        }

        @Override Location middle() { return at; }

        private void net(double down, int ticks) {
            // the net is drawn at the height of the model's middle: up to the pads, and down when somebody lands
            pose(net, 0, 0.18 - down, 0, new Quaternionf(), 1, 1, 1, ticks);
        }

        @Override void tick() {
            if (t == 2) {
                pose(frame, new Quaternionf(), 1, 5);
                net(0, 5);
            }
            if (t == LAST - 6) {
                pose(frame, new Quaternionf(), 0.01, 6);
                pose(net, new Quaternionf(), 0.01, 6);
                puff(at.clone().add(0, 0.5, 0), Particle.CLOUD, 20, 0.7, 0.03);
                sound(at, Sound.ENTITY_ITEM_PICKUP, 0.8, 0.6);
            }
            if (t >= LAST) stop();
            if (t < 6 || t > LAST - 6) return;
            for (Player o : near(at, 14)) {
                moves.note(o);
                Location l = o.getLocation();
                Vector v = moves.of(o);
                if (o.getVehicle() != null || o.isFlying() || Math.hypot(l.getX() - at.getX(), l.getZ() - at.getZ()) > 1.45) continue;
                double high = l.getY() - at.getY();
                if (high > 0.85 || high < -0.3 || v.getY() > 0.05) continue;
                int[] r = row.computeIfAbsent(o.getUniqueId(), k -> new int[2]);
                if (t - r[1] < 6) continue;
                r[0] = t - r[1] < 75 ? Math.min(9, r[0] + 1) : 1;
                r[1] = t;
                double up = o.isSneaking() ? 0.5 : Math.min(1.45, 0.68 + r[0] * 0.13);
                o.setFallDistance(0);
                o.setVelocity(new Vector(v.getX() * 0.9, up, v.getZ() * 0.9));
                sound(at, Sound.ENTITY_SLIME_JUMP, 0.9, 0.8 + r[0] * 0.06);
                sound(at, Sound.BLOCK_NOTE_BLOCK_PLING, 0.6, 0.6 + r[0] * 0.14);
                dust(at.clone().add(0, 0.85, 0), GadgetModels.HUES[r[0] % 10], 1.3, 10, 0.5);
                if (r[0] >= 3) tell(o, "gadget.trampoline.row", r[0]);
                net(0.34, 1);
                dip = t;
            }
            // it swings back
            int since = t - dip;
            if (since == 2) net(-0.12, 3);
            if (since == 5) net(0.05, 3);
            if (since == 8) net(0, 3);
        }

        private int dip = -100;
    }

    // ================================================================ banana

    /** The peel of an eaten banana: whoever steps on it slides away. */
    private static final class Banana extends Act {
        private Round r;
        private ItemDisplay d;
        private int down = -1, gone = -1;
        private final Moves moves = new Moves();

        @Override String begin() {
            Location eye = p.getEyeLocation();
            r = new Round(eye.clone().add(eye.getDirection().multiply(0.4)).subtract(0, 0.2, 0), 0.16);
            r.v.copy(eye.getDirection().multiply(0.62).add(new Vector(0, 0.16, 0)));
            d = thing("gd_peel", turned(r.loc(), eye.getYaw(), 0), 0.75);
            sound(eye, Sound.ENTITY_GENERIC_EAT, 0.8, 1.3);
            sound(eye, Sound.ENTITY_SNOWBALL_THROW, 0.6, 0.7);
            return null;
        }

        @Override Location middle() { return r.loc(); }

        @Override void tick() {
            if (gone >= 0) {
                if (t - gone > 24) stop();
                return;
            }
            for (Player o : near(r.loc(), 6)) moves.note(o);
            if (down < 0) {
                r.step(0.05, 0.985, 0.25);
                if (r.ground) r.v.multiply(0.55);
                d.teleport(turned(r.loc().add(0, 0.18, 0), d.getLocation().getYaw() + 14, 0));
                if (r.ground && r.v.length() < 0.08 || t > 100) {
                    down = t;
                    sound(r.loc(), Sound.ENTITY_SLIME_SQUISH_SMALL, 0.8, 1.4);
                }
                if (r.at.getY() < p.getLocation().getY() - 40) stop();
                return;
            }
            if (t - down > 20 * 30) {
                puff(r.loc(), Particle.CLOUD, 6, 0.1, 0.01);
                stop();
                return;
            }
            if (t - down < 6) return;
            for (Player o : near(r.loc(), 1.2)) {
                Location l = o.getLocation();
                if (Math.hypot(l.getX() - r.at.getX(), l.getZ() - r.at.getZ()) > 0.62 || Math.abs(l.getY() - (r.at.getY() - r.r)) > 0.4 || o.getVehicle() != null || o.isFlying()) continue;
                Vector v = moves.of(o).setY(0);
                Vector way = v.length() > 0.03 ? v.normalize() : flat(l);
                o.setVelocity(way.clone().multiply(1.25).setY(0.42));
                o.setFallDistance(0);
                sound(l, Sound.ENTITY_SLIME_SQUISH, 1, 1.5);
                g.plugin.getServer().getScheduler().runTaskLater(g.plugin, () -> sound(l, Sound.BLOCK_NOTE_BLOCK_FLUTE, 0.9, 0.7), 5L);
                sound(l, Sound.BLOCK_NOTE_BLOCK_FLUTE, 0.9, 1.9);
                puff(l.clone().add(0, 0.2, 0), Particle.CLOUD, 8, 0.2, 0.04);
                Label no = label(l.clone().add(way.clone().multiply(1.4)).add(0, 2.5, 0), 1.2).text("gadget.banana.oops." + rnd.nextInt(4));
                no.move(l.clone().add(way.clone().multiply(1.8)).add(0, 3, 0));
                tell(o, "gadget.banana.you", p.getName());
                if (!o.equals(p)) tell(p, "gadget.banana.hit", o.getName());
                // the peel flies off
                Vector side = way.multiply(-1.6);
                pose(d, 0, 2.4, 0, rot(0, 300, 160), 0.75, 0.75, 0.75, 10);
                d.setTeleportDuration(20);
                d.teleport(d.getLocation().add(side));
                gone = t;
                break;
            }
            if (gone >= 0) return;
        }
    }

    // ================================================================ bubbles

    /** Soap bubbles: they pop when touched, each one plays a note, and they carry whoever jumps on them. */
    private static final class Bubbles extends Act {
        private static final class One {
            ItemDisplay d;
            Vector at, v;
            double r, phase;
            int born, life;
            boolean gold;
        }

        /** Whatever is popped, it sounds nice. */
        private static final int[] SCALE = {0, 2, 4, 7, 9, 12, 14, 16, 19, 21, 24};
        private final List<One> all = new ArrayList<>();
        private int note;
        private final Moves moves = new Moves();
        private final Pause hop = new Pause();

        @Override String begin() {
            sound(p.getLocation(), Sound.ITEM_BOTTLE_FILL, 0.7, 1.6);
            return null;
        }

        @Override Location middle() { return all.isEmpty() ? null : all.getFirst().at.toLocation(w); }

        @Override void tick() {
            if (t <= 40 && t % 3 == 0) {
                Location eye = p.getEyeLocation();
                One b = new One();
                b.gold = rnd.nextInt(14) == 0;
                b.r = b.gold ? 0.42 : 0.2 + rnd.nextDouble() * 0.32;
                b.at = eye.toVector().add(eye.getDirection().multiply(0.8 + b.r));
                b.v = eye.getDirection().multiply(0.1 + rnd.nextDouble() * 0.17).add(new Vector(rnd.nextGaussian(), rnd.nextGaussian() * 0.6, rnd.nextGaussian()).multiply(0.055));
                b.phase = rnd.nextDouble() * 6;
                b.born = t;
                b.life = 110 + rnd.nextInt(70);
                if (w.rayTraceBlocks(eye, eye.getDirection(), 0.9 + b.r * 2, FluidCollisionMode.NEVER, true) != null) return;
                b.d = lit(b.gold ? "gd_bubble_gold" : "gd_bubble", b.at.toLocation(w), 0.02);
                b.d.setBillboard(Display.Billboard.CENTER);
                b.d.setTeleportDuration(2);
                all.add(b);
                sound(eye, Sound.BLOCK_BUBBLE_COLUMN_BUBBLE_POP, 0.4, 1.4 + rnd.nextDouble() * 0.5);
            }
            if (t > 40 && all.isEmpty()) {
                stop();
                return;
            }
            if (all.isEmpty()) return;
            List<Player> who = near(all.getFirst().at.toLocation(w), 20);
            for (Player o : who) moves.note(o);
            for (Iterator<One> it = all.iterator(); it.hasNext(); ) {
                One b = it.next();
                int age = t - b.born;
                if (age == 1) pose(b.d, 0, 0, 0, new Quaternionf(), b.r * 2, b.r * 2, 0.2, 8);
                b.v.multiply(0.955);
                Vector step = b.v.clone().add(new Vector(Math.sin(age * 0.07 + b.phase) * 0.012, 0.012 + Math.sin(age * 0.11 + b.phase) * 0.012, Math.cos(age * 0.06 + b.phase) * 0.012));
                b.at.add(step);
                boolean pop = age > b.life || age % 2 == 0 && w.hasCollisionsIn(BoundingBox.of(b.at, b.r * 0.7, b.r * 0.7, b.r * 0.7));
                Player by = null;
                if (!pop && age > 8) for (Player o : who) {
                    Location l = o.getLocation();
                    double dx = b.at.getX() - l.getX(), dz = b.at.getZ() - l.getZ(), dy = b.at.getY() - l.getY(), h = o.getHeight();
                    double out = Math.hypot(dx, dz) - 0.3, up = dy < 0 ? -dy : Math.max(0, dy - h);
                    if (Math.hypot(Math.max(0, out), up) > b.r) continue;
                    pop = true;
                    by = o;
                    // from above it is a step into the air
                    if (dy < 0.15 && moves.of(o).getY() < -0.02 && !o.isFlying() && o.getVehicle() == null && hop.ready(o, t, 4)) {
                        Vector v = moves.of(o);
                        o.setVelocity(new Vector(v.getX(), 0.62 + b.r * 0.5, v.getZ()));
                        o.setFallDistance(0);
                    }
                    break;
                }
                if (pop) {
                    burst(b, by);
                    it.remove();
                } else if (age % 2 == 0) b.d.teleport(b.at.toLocation(w));
            }
        }

        private void burst(One b, Player by) {
            Location l = b.at.toLocation(w);
            drop(b.d);
            puff(l, Particle.SPLASH, 6, b.r * 0.5, 0.05);
            puff(l, Particle.BUBBLE_POP, 5, b.r * 0.5, 0.02);
            sound(l, Sound.BLOCK_BUBBLE_COLUMN_BUBBLE_POP, 1, 1 + rnd.nextDouble() * 0.6);
            if (by == null) return;
            sound(l, Sound.BLOCK_NOTE_BLOCK_CHIME, 0.7, Math.pow(2, (SCALE[note++ % SCALE.length] - 12) / 12.0));
            if (!b.gold) return;
            for (int hue : GadgetModels.HUES) dust(l, hue, 1.4, 6, 0.5);
            puff(l, Particle.FIREWORK, 25, 0.1, 0.14);
            sound(l, Sound.ENTITY_PLAYER_LEVELUP, 0.7, 1.7);
            tell(by, "gadget.bubbles.gold");
        }

        @Override void swing(Player who, Location eye, Vector dir) {
            for (Iterator<One> it = all.iterator(); it.hasNext(); ) {
                One b = it.next();
                if (Gadgets.miss(eye, dir, b.at.toLocation(w), 4.5) > b.r + 0.12) continue;
                burst(b, who);
                it.remove();
                return;
            }
        }
    }

    // ================================================================ confetti

    private static final class Confetti extends Act {
        private Paper paper;

        @Override String begin() {
            Location eye = p.getEyeLocation();
            Vector dir = eye.getDirection();
            Location mouth = eye.clone().add(dir.clone().multiply(0.7)).subtract(0, 0.25, 0);
            paper = new Paper(this, mouth, dir, 44, 2.1);
            puff(mouth, Particle.FIREWORK, 18, 0.08, 0.13);
            puff(mouth, Particle.CLOUD, 6, 0.05, 0.05);
            sound(eye, Sound.ENTITY_FIREWORK_ROCKET_BLAST, 1, 1.3);
            sound(eye, Sound.ENTITY_FIREWORK_ROCKET_TWINKLE, 0.8, 1.4);
            sound(eye, Sound.BLOCK_NOTE_BLOCK_BELL, 0.8, 1.6);
            return null;
        }

        @Override void tick() {
            if (!paper.tick(this)) stop();
        }
    }

    // ================================================================ cream pie

    /** Flies in an arc; a face it hits is covered in cream for a while, NPCs included. */
    private static final class Pie extends Act {
        private Round r;
        private ItemDisplay d, more;
        private LivingEntity face;
        private int hit = -1;

        @Override String begin() {
            Location eye = p.getEyeLocation();
            r = new Round(eye.clone().add(eye.getDirection().multiply(0.6)).subtract(0, 0.1, 0), 0.2);
            r.v.copy(eye.getDirection().multiply(1.15).add(new Vector(0, 0.1, 0)));
            // the cream ahead: the top of the pie looks where it flies
            d = thing("gd_pie", turned(r.loc(), eye.getYaw(), eye.getPitch()), 0.6);
            pose(d, rot(0, 90, 0), 0.6, 0);
            sound(eye, Sound.ENTITY_SNOWBALL_THROW, 1, 0.6);
            return null;
        }

        private void splat(Location at) {
            hit = t;
            drop(d);
            d = null;
            chips(at, Material.SNOWBALL, 22, 0.18, 0.12);
            chips(at, Material.PUMPKIN_PIE, 10, 0.15, 0.1);
            sound(at, Sound.ENTITY_SLIME_SQUISH, 1, 0.9);
            sound(at, Sound.BLOCK_HONEY_BLOCK_BREAK, 1, 0.8);
        }

        @Override void tick() {
            if (hit < 0) {
                Vector from = r.at.clone();
                r.step(0.035, 0.995, 0);
                Vector way = r.at.clone().subtract(from);
                // somebody on the way?
                if (way.length() > 0.01) {
                    RayTraceResult e = w.rayTraceEntities(from.toLocation(w), way.clone().normalize(), way.length() + 0.3, 0.28, x -> g.body(x, p));
                    if (e != null && e.getHitEntity() instanceof LivingEntity l) {
                        face = l;
                        splat(l.getEyeLocation());
                        d = thing("gd_cream", mask(l), l.getEyeHeight() * 0.62);
                        d.setTeleportDuration(1);
                        // the one with the pie on the face only sees a little of it at the edges
                        if (l instanceof Player o) {
                            o.hideEntity(g.plugin, d);
                            tell(o, "gadget.pie.got", p.getName());
                            tell(p, "gadget.pie.hit", o.getName());
                            o.playHurtAnimation(p.getLocation().getYaw());
                        } else sound(l.getLocation(), Sound.ENTITY_VILLAGER_NO, 0.7, 1.2);
                        return;
                    }
                }
                if (r.ground || r.wall) {
                    Location at = r.loc();
                    RayTraceResult b = w.rayTraceBlocks(from.toLocation(w), way.length() > 0.01 ? way.clone().normalize() : new Vector(0, -1, 0), way.length() + 0.8, FluidCollisionMode.NEVER, true);
                    Vector n = b == null || b.getHitBlockFace() == null ? new Vector(0, 1, 0) : b.getHitBlockFace().getDirection();
                    Location on = b == null ? at.clone().subtract(0, 0.2, 0) : b.getHitPosition().toLocation(w);
                    splat(at);
                    // a puddle on the ground or the wall, the cherry on it
                    more = thing("gd_cream", turned(on.add(n.clone().multiply(0.05)), Math.abs(n.getY()) > 0.5 ? p.getLocation().getYaw() + 180 : yawOf(n), n.getY() > 0.5 ? -90 : n.getY() < -0.5 ? 90 : 0), 0.3);
                    pose(more, 0, 0, 0, new Quaternionf(), 1.1, 1.1, 0.5, 4);
                    return;
                }
                d.teleport(turned(r.loc(), yawOf(r.v), -Math.toDegrees(Math.asin(Math.max(-1, Math.min(1, r.v.getY() / Math.max(0.01, r.v.length())))))));
                if (t > 80) stop();
                return;
            }
            int since = t - hit;
            if (face != null) {
                if (!face.isValid() || !face.getWorld().equals(w) || face instanceof Player o && !g.fair(o)) {
                    stop();
                    return;
                }
                d.teleport(mask(face));
                if (since % 9 == 0) chips(face.getEyeLocation().subtract(0, 0.2, 0), Material.SNOWBALL, 1, 0.12, 0.01);
                if (since > 100) {
                    chips(face.getEyeLocation(), Material.SNOWBALL, 12, 0.2, 0.05);
                    sound(face.getLocation(), Sound.ENTITY_WOLF_SHAKE, 0.6, 1.4);
                    stop();
                }
            } else if (since == 90) pose(more, new Quaternionf(), 0.01, 10);
            else if (since > 100) stop();
        }

        /** Right before the eyes. */
        private static Location mask(LivingEntity l) {
            Location e = l.getEyeLocation();
            double k = l.getEyeHeight() / 1.62;
            return e.add(e.getDirection().multiply(0.27 * k)).subtract(0, 0.05 * k, 0);
        }
    }

    // ================================================================ ducklings

    /** Five ducklings waddle after their owner in a row. */
    private static final class Ducklings extends Act {
        private static final int LAST = 20 * 25, N = 5;
        private static final String[] LOOK = {"gd_duck", "gd_duck_bow", "gd_duck", "gd_duck", "gd_duck_cool"};

        private static final class Duck {
            ItemDisplay d;
            Vector at;
            double yaw, hop, hopV, size;
            int idle;
        }

        private final List<Duck> ducks = new ArrayList<>();
        private final List<Vector> path = new ArrayList<>();
        private final Pause touch = new Pause();

        private Vector ground(Location l) {
            double y = floor(w, l.getX(), l.getY() + 0.4, l.getZ(), 6);
            return new Vector(l.getX(), Double.isNaN(y) ? l.getY() : y, l.getZ());
        }

        @Override String begin() {
            Location l = p.getLocation();
            Vector back = flat(l).multiply(-1);
            for (int i = 0; i < 40; i++) path.add(ground(l.clone().add(back.clone().multiply(i * 0.15))));
            for (int i = 0; i < N; i++) {
                Duck k = new Duck();
                k.size = i == 0 ? 0.62 : i == N - 1 ? 0.56 : 0.46 + rnd.nextDouble() * 0.06;
                k.at = along(1 + i * 0.75);
                k.yaw = l.getYaw();
                k.d = thing(LOOK[i], turned(k.at.toLocation(w).add(0, 0.5 * k.size, 0), k.yaw, 0), 0.02);
                ducks.add(k);
            }
            quack(l, 1.6);
            return null;
        }

        private void quack(Location l, double pitch) {
            sound(l, Sound.ENTITY_CHICKEN_AMBIENT, 0.7, pitch + rnd.nextDouble() * 0.3);
        }

        /** The place so many blocks back along the owner's way. */
        private Vector along(double far) {
            for (int i = 1; i < path.size(); i++) {
                Vector a = path.get(i - 1), b = path.get(i);
                double d = a.distance(b);
                if (far <= d && d > 1e-6) return a.clone().add(b.clone().subtract(a).multiply(far / d));
                far -= d;
            }
            return path.getLast().clone();
        }

        @Override Location middle() { return ducks.isEmpty() ? null : ducks.getFirst().at.toLocation(w); }

        @Override void tick() {
            Location l = p.getLocation();
            Vector now = ground(l), first = path.getFirst();
            double moved = now.distance(first);
            if (moved > 7) {
                // the owner jumped away: they turn up behind them
                for (Duck k : ducks) puff(k.at.toLocation(w).add(0, 0.3, 0), Particle.POOF, 4, 0.1, 0.02);
                path.clear();
                for (int i = 0; i < 40; i++) path.add(ground(l.clone().add(flat(l).multiply(-0.15 * i))));
            } else if (moved > 0.12) {
                path.addFirst(now);
                while (path.size() > 90) path.removeLast();
            }
            for (int i = 0; i < ducks.size(); i++) {
                Duck k = ducks.get(i);
                if (t == 2 + i * 3) pose(k.d, new Quaternionf(), k.size, 6);
                Vector to = along(1 + i * 0.75), way = to.clone().subtract(k.at);
                double far = Math.hypot(way.getX(), way.getZ());
                boolean goes = far > 0.05;
                double step = Math.min(far, i == N - 1 ? 0.27 : 0.45);
                double up = to.getY() - k.at.getY();
                if (up > 0.3 && k.hop <= 0) k.hopV = 0.2;
                if (goes) {
                    k.at.setX(k.at.getX() + way.getX() / far * step).setZ(k.at.getZ() + way.getZ() / far * step);
                    double want = yawOf(way), turn = ((want - k.yaw) % 360 + 540) % 360 - 180;
                    k.yaw += turn * 0.35;
                    k.idle = 0;
                } else k.idle++;
                k.at.setY(k.at.getY() + Math.max(-0.35, Math.min(0.35, up)));
                k.hopV -= 0.045;
                k.hop = Math.max(0, k.hop + k.hopV);
                if (k.hop == 0) k.hopV = 0;
                if (goes || k.hop > 0 || k.idle < 3) k.d.teleport(turned(k.at.toLocation(w).add(0, 0.5 * k.size + k.hop, 0), k.yaw, 0));
                if (t > 12 + i * 3) {
                    if (goes && t % 3 == 0) pose(k.d, rot(0, 0, (t / 3 + i) % 2 == 0 ? 13 : -13), k.size, 3);
                    else if (k.idle == 1) pose(k.d, new Quaternionf(), k.size, 3);
                    // standing about: a look round, a peck at the ground
                    else if (k.idle > 10 && rnd.nextInt(45) == 0) {
                        boolean peck = rnd.nextBoolean();
                        pose(k.d, peck ? rot(0, 32, 0) : rot(rnd.nextInt(90) - 45, 0, 0), k.size, 4);
                        k.idle = -8;
                        if (rnd.nextInt(3) == 0) quack(k.at.toLocation(w), 1.6);
                    }
                }
                for (Player o : near(k.at.toLocation(w), 0.75)) if (!o.equals(p) && k.hop <= 0 && touch.ready(o, t, 12)) {
                    k.hopV = 0.3;
                    quack(k.at.toLocation(w), 1.8);
                    puff(k.at.toLocation(w).add(0, 0.8, 0), Particle.HEART, 1, 0.1, 0);
                }
            }
            if (t % 50 == 0 && !ducks.isEmpty()) quack(ducks.get(rnd.nextInt(ducks.size())).at.toLocation(w), 1.6);
            if (t >= LAST && (t - LAST) % 6 == 0) {
                Duck k = ducks.removeLast();
                Location at = k.at.toLocation(w).add(0, 0.3, 0);
                puff(at, Particle.POOF, 8, 0.12, 0.03);
                chips(at, Material.FEATHER, 4, 0.1, 0.05);
                quack(at, 1.7);
                drop(k.d);
                if (ducks.isEmpty()) stop();
            }
        }
    }

    // ================================================================ graffiti

    /** A picture on the wall, the next one every time. */
    private static final class Spray extends Act {
        private static final Map<UUID, Integer> NEXT = new HashMap<>();
        private ItemDisplay d;
        private Location at;
        private double size;

        @Override String begin() {
            Location eye = p.getEyeLocation();
            RayTraceResult r = w.rayTraceBlocks(eye, eye.getDirection(), 5.5, FluidCollisionMode.NEVER, true);
            if (r == null || r.getHitBlock() == null || r.getHitBlockFace() == null) return "gadget.spray.nowall";
            BlockFace f = r.getHitBlockFace();
            Vector n = f.getDirection();
            at = r.getHitPosition().toLocation(w);
            size = flush(at, n, 0.8) ? 1.8 : flush(at, n, 0.55) ? 1.25 : 0;
            if (size == 0) {
                // a small face: right in its middle
                Vector mid = r.getHitBlock().getLocation().add(0.5, 0.5, 0.5).toVector();
                if (n.getX() == 0) at.setX(mid.getX());
                if (n.getY() == 0) at.setY(mid.getY());
                if (n.getZ() == 0) at.setZ(mid.getZ());
                size = 0.95;
            }
            at.add(n.clone().multiply(0.035 + rnd.nextDouble() * 0.02));
            // a flat picture shows its right side to the back: it looks into the wall
            at = turned(at, n.getY() == 0 ? yawOf(n.clone().multiply(-1)) : eye.getYaw(), n.getY() > 0 ? 90 : n.getY() < 0 ? -90 : 0);
            int k = NEXT.merge(p.getUniqueId(), 1, Integer::sum) + Math.floorMod(p.getUniqueId().hashCode(), GadgetModels.GRAFFITI);
            d = thing("gd_spray_" + k % GadgetModels.GRAFFITI, at, 0.02);
            d.setTeleportDuration(0);
            sound(eye, Sound.BLOCK_FIRE_EXTINGUISH, 0.35, 1.9);
            sound(eye, Sound.BLOCK_BREWING_STAND_BREW, 0.6, 1.8);
            return null;
        }

        /** Wall behind all four corners, and nothing in front of them? */
        private boolean flush(Location at, Vector n, double half) {
            Vector a = Math.abs(n.getY()) > 0.5 ? new Vector(1, 0, 0) : new Vector(n.getZ(), 0, n.getX()), b = Math.abs(n.getY()) > 0.5 ? new Vector(0, 0, 1) : new Vector(0, 1, 0);
            for (int i = -1; i <= 1; i += 2) for (int j = -1; j <= 1; j += 2) {
                Vector c = at.toVector().add(a.clone().multiply(i * half)).add(b.clone().multiply(j * half));
                if (w.hasCollisionsIn(BoundingBox.of(c.clone().add(n.clone().multiply(0.1)), 0.03, 0.03, 0.03)) || !w.hasCollisionsIn(BoundingBox.of(c.clone().subtract(n.clone().multiply(0.06)), 0.03, 0.03, 0.03))) return false;
            }
            return true;
        }

        @Override void tick() {
            if (t == 1) pose(d, 0, 0, 0, new Quaternionf(), size, size, 0.35, 9);
            if (t < 12) {
                Location eye = p.getEyeLocation();
                Vector way = at.toVector().subtract(eye.toVector());
                int hue = hue();
                for (int i = 1; i <= 5; i++) dust(eye.clone().add(way.clone().multiply(i / 5.0)).subtract(0, 0.25 * (1 - i / 5.0), 0), hue, 0.6, 1, 0.03 + i * 0.05);
            }
            if (t == 20 * 45) pose(d, 0, 0, 0, new Quaternionf(), size, 0.01, 0.01, 20);
            if (t > 20 * 46) stop();
        }
    }

    // ================================================================ beach ball

    /** A ball for everybody: walk into it, head it, or hit it. Touches without the ground are counted. */
    private static final class BeachBall extends Act {
        private static final int LAST = 20 * 50;
        private static final double R = 0.5;
        private Round r;
        private ItemDisplay d;
        private Label up;
        private int row, shown = -1, best;
        private final Moves moves = new Moves();
        private final Pause touch = new Pause();

        @Override String begin() {
            Location at = p.getEyeLocation().add(flat(p.getLocation()).multiply(1.4));
            if (w.hasCollisionsIn(BoundingBox.of(at.toVector(), R, R, R))) at = p.getLocation().add(0, 2.6, 0);
            if (w.hasCollisionsIn(BoundingBox.of(at.toVector(), R, R, R))) return "gadget.noroom";
            r = new Round(turned(at, 0, 0), R);
            r.v.setY(0.25);
            d = thing("gd_beach_ball", r.loc(), 1);
            d.setShadowRadius(0.45f);
            up = label(r.loc().add(0, 0.9, 0), 1);
            sound(at, Sound.ENTITY_PUFFER_FISH_BLOW_UP, 0.8, 1.3);
            tell(p, "gadget.ball.help");
            return null;
        }

        @Override Location middle() { return r.loc(); }

        private void touched(Player o) {
            row++;
            best = Math.max(best, row);
            sound(r.loc(), Sound.ENTITY_PUFFER_FISH_BLOW_OUT, 0.8, 1.2 + rnd.nextDouble() * 0.2);
            sound(r.loc(), Sound.BLOCK_WOOL_HIT, 1, 0.7);
            if (row >= 3) sound(r.loc(), Sound.BLOCK_NOTE_BLOCK_PLING, 0.6, Math.min(2, 0.6 + row * 0.07));
        }

        @Override void swing(Player who, Location eye, Vector dir) {
            if (Gadgets.miss(eye, dir, r.loc(), 4) > R + 0.2 || !touch.ready(who, t, 7)) return;
            r.v.copy(dir.clone().multiply(0.62).add(new Vector(0, 0.24, 0)));
            touched(who);
        }

        @Override void tick() {
            boolean fast = r.v.lengthSquared() > 0.0004;
            r.step(0.026, r.ground ? 0.95 : 0.985, 0.74);
            if (r.ground && r.v.getY() > 0.05 || r.wall && fast) sound(r.loc(), Sound.BLOCK_WOOL_FALL, 0.7, 1.4);
            if (r.ground && row > 0) {
                if (row >= 5) {
                    for (Player o : near(r.loc(), 16)) tell(o, "gadget.ball.over", row);
                    puff(r.loc(), Particle.FIREWORK, 14, 0.2, 0.08);
                }
                row = 0;
            }
            if (Double.isNaN(floor(w, r.at.getX(), r.at.getY(), r.at.getZ(), 60)) || r.loc().getBlock().isLiquid() && t % 5 == 0 && ++wet > 20) {
                stop();
                return;
            }
            for (Player o : near(r.loc(), 6)) {
                moves.note(o);
                Location l = o.getLocation();
                double dx = r.at.getX() - l.getX(), dz = r.at.getZ() - l.getZ(), dy = r.at.getY() - l.getY(), flat = Math.hypot(dx, dz), h = o.getHeight();
                if (flat > R + 0.38 || dy < -0.3 || dy > h + R + 0.05 || !touch.ready(o, t, 6)) continue;
                Vector v = moves.of(o);
                double run = Math.hypot(v.getX(), v.getZ());
                if (dy > h - 0.15) {
                    // a header: up again, a little to where they look
                    Vector to = flat(l).multiply(0.1 + run * 0.9);
                    r.v.copy(to.setY(0.52 + Math.max(0, v.getY()) * 0.5));
                } else {
                    Vector out = flat < 0.05 ? flat(l) : new Vector(dx / flat, 0, dz / flat);
                    // running into it kicks it the way they run
                    if (run > 0.08) out.multiply(0.45).add(v.clone().setY(0).normalize().multiply(0.75)).normalize();
                    r.v.copy(out.multiply(Math.min(0.75, 0.14 + run * 1.2)).setY(o.isSneaking() ? 0.05 : Math.min(0.5, 0.2 + run * 0.7)));
                }
                touched(o);
            }
            d.teleport(r.loc());
            if (fast) pose(d, r.spin, 1, 1);
            up.move(r.loc().add(0, 0.75, 0));
            if (shown != row) {
                shown = row;
                if (row >= 3) up.text("gadget.ball.row", row);
                else up.text("gadget.empty");
            }
            if (t == LAST) pose(d, r.spin, 1.35, 6);
            if (t > LAST + 6) {
                puff(r.loc(), Particle.EXPLOSION, 1, 0, 0);
                sound(r.loc(), Sound.ENTITY_CHICKEN_EGG, 1, 0.6);
                sound(r.loc(), Sound.ENTITY_GENERIC_EXPLODE, 0.3, 2);
                stop();
            }
        }

        private int wet;
    }

    // ================================================================ rain cloud

    /** A grumpy little cloud hangs over somebody and rains on them, until the sun comes out. */
    private static final class RainCloud extends Act {
        private static final int LAST = 20 * 13;
        private LivingEntity on;
        private ItemDisplay d;
        private Vector at;

        @Override String begin() {
            on = g.lookedAt(p, 25, 0.35);
            if (on == null) on = p;
            Location l = over();
            at = l.toVector().add(new Vector(0, 4, 0));
            d = thing("gd_cloud", at.toLocation(w), 0.1);
            d.setTeleportDuration(3);
            sound(l, Sound.WEATHER_RAIN_ABOVE, 0.6, 1);
            if (on instanceof Player o && !o.equals(p)) {
                tell(o, "gadget.cloud.you", p.getName());
                tell(p, "gadget.cloud.on", o.getName());
            } else if (on.equals(p)) tell(p, "gadget.cloud.self");
            return null;
        }

        private Location over() {
            Location l = on.getLocation();
            return new Location(w, l.getX(), l.getY() + on.getHeight() + 1.25, l.getZ(), l.getYaw(), 0);
        }

        @Override Location middle() { return at.toLocation(w); }

        @Override void tick() {
            if (!on.isValid() || !on.getWorld().equals(w) || on instanceof Player o && !g.fair(o)) {
                puff(at.toLocation(w), Particle.CLOUD, 12, 0.4, 0.02);
                stop();
                return;
            }
            if (t == 2) pose(d, new Quaternionf(), 0.85, 10);
            Location to = over();
            Vector way = to.toVector().subtract(at);
            // it lags behind a little, as if it had to hurry after them
            at.add(way.multiply(way.length() > 12 ? 1 : 0.16));
            // it looks at whoever is looking: the one it rains on
            if (t % 2 == 0) d.teleport(turned(at.toLocation(w).add(0, Math.sin(t * 0.12) * 0.06, 0), to.getYaw(), 0));
            Location below = at.toLocation(w).subtract(0, 0.35, 0);
            if (t < LAST - 30) {
                w.spawnParticle(Particle.FALLING_WATER, below, 5, 0.42, 0.05, 0.28, 0);
                if (t % 4 == 0) w.spawnParticle(Particle.SPLASH, on.getEyeLocation().add(0, 0.25, 0), 3, 0.2, 0.05, 0.2, 0);
                if (t % 18 == 0) sound(below, Sound.WEATHER_RAIN, 0.25, 1.4);
                if (t % 65 == 45) {
                    // a tiny bolt
                    Vector a = below.toVector(), b = on.getEyeLocation().add(0, 0.2, 0).toVector();
                    for (int i = 0; i <= 8; i++) {
                        Vector q = a.clone().add(b.clone().subtract(a).multiply(i / 8.0)).add(new Vector(rnd.nextGaussian(), 0, rnd.nextGaussian()).multiply(i == 0 || i == 8 ? 0 : 0.09));
                        dust(q.toLocation(w), 0xfff27a, 0.8, 2, 0.01);
                    }
                    puff(b.toLocation(w), Particle.ELECTRIC_SPARK, 10, 0.2, 0.15);
                    sound(below, Sound.ENTITY_LIGHTNING_BOLT_THUNDER, 0.25, 1.9);
                    sound(below, Sound.ENTITY_BEE_STING, 0.7, 1.3);
                    on.playHurtAnimation(0);
                    pose(d, new Quaternionf(), 1.1, 2);
                } else if (t % 65 == 48) pose(d, new Quaternionf(), 0.85, 4);
            } else if (t == LAST - 30) {
                d.setItemStack(Gadgets.item("gd_cloud_happy"));
                puff(at.toLocation(w), Particle.WAX_ON, 14, 0.5, 0.5);
                sound(below, Sound.BLOCK_AMETHYST_BLOCK_CHIME, 1, 1.4);
                sound(below, Sound.BLOCK_NOTE_BLOCK_CHIME, 0.8, 1.6);
            } else {
                // a rainbow over their head
                double f = (t - LAST + 30) / 30.0, a = Math.PI * f, yaw = Math.toRadians(to.getYaw());
                for (int i = 0; i < 5; i++) {
                    double rr = 1.15 + i * 0.09, x = Math.cos(a) * rr;
                    dust(at.toLocation(w).add(Math.cos(yaw) * x, Math.sin(a) * rr - 0.2, Math.sin(yaw) * x), GadgetModels.HUES[new int[]{8, 6, 4, 2, 0}[i]], 0.8, 1, 0);
                }
            }
            if (t == LAST) pose(d, new Quaternionf(), 0.01, 8);
            if (t > LAST + 8) stop();
        }
    }

    // ================================================================ piano

    /** Ten white and seven black keys on the ground: walk over them to play. A gold note shows which key comes next in a song. */
    private static final class Piano extends Act {
        private static final int[] WHITE = {6, 8, 10, 11, 13, 15, 17, 18, 20, 22}, AFTER = {0, 1, 3, 4, 5, 7, 8}, BLACK = {7, 9, 12, 14, 16, 19, 21};
        /** Songs everybody knows and nobody owns: Brother John, Ode to Joy, Twinkle Twinkle. */
        private static final int[][] SONGS = {{0, 1, 2, 0, 0, 1, 2, 0, 2, 3, 4, 2, 3, 4}, {2, 2, 3, 4, 4, 3, 2, 1, 0, 0, 1, 2, 2, 1, 1}, {0, 0, 4, 4, 5, 5, 4, 3, 3, 2, 2, 1, 1, 0}};

        private Location mid;
        private Vector f, right;
        private final ItemDisplay[] key = new ItemDisplay[17];
        private final double[] ground = new double[17];
        private final boolean[] down = new boolean[17];
        private final Map<UUID, Integer> stands = new HashMap<>();
        private final Map<UUID, Boolean> air = new HashMap<>();
        private ItemDisplay marker;
        private Label sign;
        private int song, next, last = 20 * 40, cheer = -100;
        private Paper paper;

        @Override String begin() {
            Location l = p.getLocation();
            f = flat(l);
            right = new Vector(-f.getZ(), 0, f.getX());
            Location ahead = l.clone().add(f.clone().multiply(3));
            double base = floor(w, ahead.getX(), l.getY() + 1.4, ahead.getZ(), 3);
            if (Double.isNaN(base)) return "gadget.noroom";
            mid = new Location(w, ahead.getX(), base, ahead.getZ(), l.getYaw(), 0);
            for (int i = 0; i < 17; i++) {
                double y = Double.NaN;
                Vector c = where(i);
                for (double v : new double[]{-1.1, 0, 1.1}) {
                    double q = floor(w, c.getX() + f.getX() * v, base + 1.05, c.getZ() + f.getZ() * v, 2.1);
                    if (Double.isNaN(q)) return "gadget.noroom";
                    y = Double.isNaN(y) ? q : Math.max(y, q);
                }
                ground[i] = y;
            }
            for (int i = 0; i < 17; i++) key[i] = thing(i < 10 ? "gd_key" : "gd_key_black", spot(i), 0.02);
            marker = lit("gd_note", spot(0).add(0, 1.7, 0), 0.02);
            sign = label(mid.clone().add(f.clone().multiply(1.8)).add(0, 3, 0), 1.1).text("gadget.piano.sign");
            song = rnd.nextInt(SONGS.length);
            sound(mid, Sound.BLOCK_NOTE_BLOCK_HARP, 1, 1);
            tell(p, "gadget.piano.help");
            return null;
        }

        /** The middle of a key. */
        private Vector where(int i) {
            double u = i < 10 ? i - 4.5 : AFTER[i - 10] - 4;
            return mid.toVector().add(right.clone().multiply(u)).add(f.clone().multiply(i < 10 ? 0 : 0.62));
        }

        private Location spot(int i) {
            Vector c = where(i);
            return new Location(w, c.getX(), ground[i] + 0.5 + (i < 10 ? 0.01 : 0.02), c.getZ(), mid.getYaw(), 0);
        }

        @Override Location middle() { return mid; }

        private int under(Location l) {
            Vector v = l.toVector().subtract(mid.toVector());
            double u = v.dot(right), z = v.dot(f);
            if (Math.abs(z) > 1.4) return -1;
            for (int i = 10; i < 17; i++) if (Math.abs(u - (AFTER[i - 10] - 4)) < 0.31 && z > -0.13 && Math.abs(l.getY() - ground[i]) < 1.3) return i;
            int i = (int) Math.floor(u + 5);
            return i < 0 || i > 9 || Math.abs(l.getY() - ground[i]) > 1.3 ? -1 : i;
        }

        private void play(int i, Player who) {
            int n = i < 10 ? WHITE[i] : BLACK[i - 10];
            Location at = spot(i);
            sound(at, Sound.BLOCK_NOTE_BLOCK_HARP, 1.6, Math.pow(2, (n - 12) / 12.0));
            w.spawnParticle(Particle.NOTE, at.clone().add(0, 0.7, 0), 0, n / 24.0, 0, 0, 1);
            dust(at.clone().add(0, 0.1, 0), i < 10 ? GadgetModels.HUES[i] : 0xc07bff, 1.2, 7, 0.35);
            last = Math.max(last, Math.min(20 * 90, t + 20 * 12));
            if (t - cheer < 50) return;
            if (SONGS[song][next] == i) {
                wrong = 0;
                if (++next == SONGS[song].length) {
                    cheer = t;
                    next = 0;
                    song = (song + 1) % SONGS.length;
                    sign.text("gadget.piano.bravo", who.getName());
                    paper = new Paper(this, mid.clone().add(0, 2.2, 0), null, 40, 2.2);
                    puff(mid.clone().add(0, 2, 0), Particle.FIREWORK, 50, 0.5, 0.18);
                    sound(mid, Sound.UI_TOAST_CHALLENGE_COMPLETE, 0.8, 1.2);
                    sound(mid, Sound.ENTITY_FIREWORK_ROCKET_LARGE_BLAST, 0.8, 1.2);
                }
            } else if (next > 0 && i < 10 && SONGS[song][next - 1] != i && ++wrong > 14) {
                // somebody just plays about: the song starts again
                next = 0;
                wrong = 0;
            }
        }

        private int wrong;

        @Override void tick() {
            if (t <= 18) {
                // the keys come out one after the other
                int i = t - 2;
                if (i >= 0 && i < 17) {
                    pose(key[i], new Quaternionf(), 1, 5);
                    if (i < 10) sound(spot(i), Sound.BLOCK_NOTE_BLOCK_HARP, 0.6, Math.pow(2, (WHITE[i] - 12) / 12.0));
                }
                return;
            }
            boolean[] now = new boolean[17];
            for (Player o : near(mid, 8)) {
                Location l = o.getLocation();
                int i = o.isFlying() ? -1 : under(l);
                boolean up = i < 0 || l.getY() - ground[i] > 0.3, was = air.getOrDefault(o.getUniqueId(), true);
                air.put(o.getUniqueId(), up);
                Integer before = stands.get(o.getUniqueId());
                if (up) continue;
                now[i] = true;
                stands.put(o.getUniqueId(), i);
                if (was || before == null || before != i) play(i, o);
            }
            for (int i = 0; i < 17; i++) if (now[i] != down[i]) {
                down[i] = now[i];
                key[i].setItemStack(Gadgets.item(i < 10 ? now[i] ? "gd_key_on_" + i : "gd_key" : now[i] ? "gd_key_black_on" : "gd_key_black"));
                key[i].setBrightness(now[i] ? new Display.Brightness(15, 15) : null);
                pose(key[i], 0, now[i] ? -0.055 : 0, 0, new Quaternionf(), 1, 1, 1, 2);
            }
            if (paper != null && !paper.tick(this)) paper = null;
            if (t - cheer == 50) sign.text("gadget.piano.sign");
            // the note over the next key
            boolean off = t - cheer < 50;
            Location m = spot(SONGS[song][next]).add(f.clone().multiply(-0.5)).add(0, 1.6 + Math.sin(t * 0.18) * 0.12, 0);
            marker.setTeleportDuration(3);
            if (t % 2 == 0) marker.teleport(turned(m, t * 5, 0));
            if (t == 20 || t - cheer == 50) pose(marker, new Quaternionf(), 0.7, 4);
            if (t - cheer == 1) pose(marker, new Quaternionf(), 0.01, 4);
            if (!off && t % 10 == 0) puff(m, Particle.WAX_ON, 2, 0.15, 0);
            if (t >= last) {
                int i = t - last;
                if (i < 17) pose(key[16 - i], new Quaternionf(), 0.01, 5);
                if (i == 0) pose(marker, new Quaternionf(), 0.01, 4);
                if (i > 22) stop();
            }
        }
    }

    // ================================================================ piñata

    /** Hangs from balloons; ten hits and the candy is everybody's. */
    private static final class Pinata extends Act {
        private static final class Candy {
            Round r;
            ItemDisplay d;
        }

        private static final int HITS = 10;
        private Location at;
        private ItemDisplay d;
        private final ItemDisplay[] balloon = new ItemDisplay[3];
        private Label sign;
        private double sx, sz, vx, vz;
        private int left = HITS, open = -1;
        private final Pause hit = new Pause();
        private final List<Candy> candy = new ArrayList<>();
        private final Map<UUID, Integer> got = new HashMap<>();
        private Paper paper;
        private Location ground;

        @Override String begin() {
            ground = Gadgets.spot(p, 4);
            if (ground == null || w.hasCollisionsIn(BoundingBox.of(ground.clone().add(0, 3.2, 0).toVector(), 0.9, 2.2, 0.9))) return "gadget.noroom";
            at = turned(ground.clone().add(0, 2.35, 0), p.getLocation().getYaw() + 180, 0);
            d = thing("gd_pinata", at.clone().add(0, 6, 0), 0.02);
            d.setTeleportDuration(12);
            for (int i = 0; i < 3; i++) {
                balloon[i] = thing("gd_balloon_" + i, up(i).add(0, 6, 0), 0.02);
                balloon[i].setTeleportDuration(12);
            }
            sign = label(at.clone().add(0, 3.3, 0), 1.2).text("gadget.pinata.left", left);
            sound(at, Sound.ENTITY_LLAMA_AMBIENT, 1, 1.4);
            sound(at, Sound.ENTITY_PUFFER_FISH_BLOW_UP, 0.8, 1.6);
            tell(p, "gadget.pinata.help");
            return null;
        }

        private Location up(int i) {
            double a = Math.toRadians(at.getYaw() + i * 120);
            return turned(at.clone().add(Math.cos(a) * 0.5, 2.15 + i * 0.12, Math.sin(a) * 0.5), at.getYaw(), 0);
        }

        @Override Location middle() { return ground; }

        @Override void swing(Player who, Location eye, Vector dir) {
            if (open >= 0 || t < 14 || Gadgets.miss(eye, dir, at.clone().add(sx, 0.1, sz), 4.6) > 0.95 || !hit.ready(who, t, 6)) return;
            left--;
            vx += dir.getX() * 0.16;
            vz += dir.getZ() * 0.16;
            Location l = at.clone().add(sx, 0, sz);
            chips(l, CONFETTI[rnd.nextInt(CONFETTI.length)], 14, 0.35, 0.08);
            chips(l, Material.PAPER, 4, 0.3, 0.05);
            sound(l, Sound.ENTITY_LLAMA_HURT, 0.8, 1.2 + rnd.nextDouble() * 0.3);
            sound(l, Sound.BLOCK_WOOL_BREAK, 1, 0.8);
            sound(l, Sound.BLOCK_NOTE_BLOCK_XYLOPHONE, 0.8, 0.6 + (HITS - left) * 0.13);
            if (left > 0) sign.text("gadget.pinata.left", left);
            else burst(l);
        }

        private void burst(Location l) {
            open = t;
            drop(d);
            sign.text("gadget.pinata.open");
            puff(l, Particle.EXPLOSION, 2, 0.3, 0);
            puff(l, Particle.FIREWORK, 60, 0.3, 0.2);
            sound(l, Sound.ENTITY_FIREWORK_ROCKET_LARGE_BLAST, 1, 1);
            sound(l, Sound.ENTITY_PLAYER_LEVELUP, 0.8, 1.2);
            paper = new Paper(this, l, null, 36, 2.2);
            for (int i = 0; i < 20; i++) {
                Candy c = new Candy();
                c.r = new Round(turned(l, 0, 0), 0.14);
                double a = rnd.nextDouble() * Math.PI * 2, s = 0.08 + rnd.nextDouble() * 0.2;
                c.r.v.copy(new Vector(Math.cos(a) * s, 0.25 + rnd.nextDouble() * 0.3, Math.sin(a) * s));
                c.d = thing("gd_candy_" + i % 3, c.r.loc(), 0.42);
                candy.add(c);
            }
        }

        @Override void tick() {
            if (t == 2) {
                // down from the sky on its balloons
                pose(d, new Quaternionf(), 1.05, 8);
                d.teleport(at);
                for (int i = 0; i < 3; i++) {
                    pose(balloon[i], new Quaternionf(), 0.95, 8);
                    balloon[i].teleport(up(i));
                }
            }
            if (t == 15) for (ItemDisplay b : new ItemDisplay[]{d, balloon[0], balloon[1], balloon[2]}) b.setTeleportDuration(2);
            if (paper != null && !paper.tick(this)) paper = null;
            if (open < 0) {
                if (t < 15) return;
                vx = (vx - sx * 0.045) * 0.95;
                vz = (vz - sz * 0.045) * 0.95;
                sx += vx;
                sz += vz;
                if (t % 2 == 0) {
                    double yaw = Math.toRadians(at.getYaw()), bob = Math.sin(t * 0.08) * 0.07;
                    d.teleport(at.clone().add(sx, bob - (sx * sx + sz * sz) * -0.12, sz));
                    // it swings under the balloons: tilts to the side it flies to (measured in its own axes)
                    double side = sx * Math.cos(yaw) + sz * Math.sin(yaw), ahead = -sx * Math.sin(yaw) + sz * Math.cos(yaw);
                    pose(d, rot(0, -ahead * 38, side * 38), 1.05, 2);
                    for (int i = 0; i < 3; i++) balloon[i].teleport(up(i).add(sx * 0.3, bob + Math.sin(t * 0.1 + i) * 0.05, sz * 0.3));
                }
                if (t % 90 == 0) sound(at, Sound.ENTITY_LLAMA_AMBIENT, 0.6, 1.4);
                if (t > 20 * 45) {
                    // nobody finished it: it flies away
                    for (ItemDisplay b : new ItemDisplay[]{d, balloon[0], balloon[1], balloon[2]}) {
                        b.setTeleportDuration(40);
                        b.teleport(b.getLocation().add(0, 14, 0));
                    }
                    sign.text("gadget.empty");
                    open = t;
                    flew = true;
                }
                return;
            }
            int since = t - open;
            if (flew) {
                if (since > 40) stop();
                return;
            }
            // the balloons are free
            if (since < 60) for (int i = 0; i < 3; i++) balloon[i].teleport(balloon[i].getLocation().add(Math.sin(t * 0.1 + i * 2) * 0.05, 0.1 + since * 0.004, Math.cos(t * 0.1 + i * 2) * 0.05));
            else if (since == 60) for (ItemDisplay b : balloon) {
                puff(b.getLocation(), Particle.POOF, 4, 0.1, 0.02);
                sound(b.getLocation(), Sound.ENTITY_CHICKEN_EGG, 0.7, 1.6);
                drop(b);
            }
            List<Player> who = near(ground, 14);
            for (Iterator<Candy> it = candy.iterator(); it.hasNext(); ) {
                Candy c = it.next();
                if (c.r.v.lengthSquared() > 1e-4 || since < 5) {
                    c.r.step(0.04, c.r.ground ? 0.7 : 0.98, 0.35);
                    c.d.teleport(c.r.loc());
                    pose(c.d, c.r.spin, 0.42, 1);
                }
                if (since < 12) continue;
                for (Player o : who) {
                    if (o.getLocation().add(0, 0.3, 0).toVector().distanceSquared(c.r.at) > 1.1) continue;
                    int n = got.merge(o.getUniqueId(), 1, Integer::sum);
                    o.playSound(o.getLocation(), Sound.ENTITY_ITEM_PICKUP, 0.6f, 1.4f);
                    sound(c.r.loc(), Sound.ENTITY_GENERIC_EAT, 0.4, 1.5);
                    dust(c.r.loc(), hue(), 1, 5, 0.12);
                    tell(o, "gadget.pinata.candy", n);
                    drop(c.d);
                    it.remove();
                    break;
                }
            }
            if (since == 190 || candy.isEmpty() && since > 60 && since < 190) {
                open = t - 191;
                UUID best = null;
                for (var e : got.entrySet()) if (best == null || e.getValue() > got.get(best)) best = e.getKey();
                Player o = best == null ? null : g.plugin.getServer().getPlayer(best);
                if (o != null) {
                    sign.text("gadget.pinata.win", o.getName(), got.get(best));
                    sound(ground, Sound.UI_TOAST_CHALLENGE_COMPLETE, 0.6, 1.4);
                } else sign.text("gadget.empty");
                for (Candy c : candy) {
                    puff(c.r.loc(), Particle.POOF, 2, 0.05, 0.01);
                    drop(c.d);
                }
                candy.clear();
            }
            if (since > 270) stop();
        }

        private boolean flew;
    }

    // ================================================================ bowling

    /** Ten pins stand up some way off; every other click rolls a ball at them, two balls a game. */
    private static final class Bowling extends Act {
        private static final class Pin {
            ItemDisplay d;
            Vector at, v = new Vector();
            double tilt, spin, yaw;
            int fell = -1;
            boolean cleared;
        }

        private Location pins;
        private double yaw;
        private final List<Pin> all = new ArrayList<>();
        private Label sign;
        private Round ball;
        private ItemDisplay d;
        private int rolled, since, before;
        private boolean rolling;
        private int over = -1;
        private Paper paper;
        private final Pause bump = new Pause();

        @Override String begin() {
            Location l = p.getLocation();
            Vector f = flat(l), right = new Vector(-f.getZ(), 0, f.getX());
            double feet = floor(w, l.getX(), l.getY() + 0.5, l.getZ(), 3);
            if (Double.isNaN(feet)) return "gadget.noroom";
            yaw = l.getYaw();
            for (int far = 10; far >= 5 && pins == null; far--) {
                Location c = l.clone().add(f.clone().multiply(far + 0.9));
                c.setY(feet);
                // an even way there, nothing on it
                boolean ok = Gadgets.level(c, 1.2, 0.3, 1.6);
                for (double s = 1; ok && s < far; s++) {
                    double y = floor(w, l.getX() + f.getX() * s, feet + 0.7, l.getZ() + f.getZ() * s, 1.4);
                    ok = !Double.isNaN(y) && Math.abs(y - feet) < 0.6;
                }
                if (ok) pins = turned(c, yaw + 180, 0);
            }
            if (pins == null) return "gadget.bowling.noroom";
            for (int r = 0; r < 4; r++) for (int j = 0; j <= r; j++) {
                Pin q = new Pin();
                q.at = pins.toVector().add(f.clone().multiply(-0.9 + r * 0.58)).add(right.clone().multiply((j - r / 2.0) * 0.66));
                double y = floor(w, q.at.getX(), feet + 0.6, q.at.getZ(), 1.4);
                q.at.setY(Double.isNaN(y) ? feet : y);
                q.yaw = pins.getYaw();
                q.d = thing("gd_pin", stand(q), 0.02);
                all.add(q);
            }
            sign = label(pins.clone().add(0, 2.4, 0), 1.3).text("gadget.bowling.sign");
            tell(p, "gadget.bowling.help");
            sound(pins, Sound.BLOCK_BARREL_OPEN, 1, 1.2);
            return null;
        }

        private static final double SIZE = 0.8;

        private Location stand(Pin q) {
            return new Location(pins.getWorld(), q.at.getX(), q.at.getY() + 0.5 * SIZE, q.at.getZ(), (float) q.yaw, 0);
        }

        @Override Location middle() { return pins; }

        private int standing() {
            int n = 0;
            for (Pin q : all) if (q.fell < 0) n++;
            return n;
        }

        @Override boolean again() {
            if (rolling || over >= 0 || t < 16) return true;
            Location l = p.getLocation();
            double far = l.distance(pins);
            if (far < 3.5) {
                tell(p, "gadget.bowling.close");
                return true;
            }
            Vector f = flat(l);
            ball = new Round(turned(l.clone().add(f.clone().multiply(0.9)).add(0, 0.6, 0), 0, 0), 0.35);
            // never quite straight, as in life
            Vector aim = f.clone().rotateAroundY(rnd.nextGaussian() * 0.018);
            ball.v.copy(aim.multiply(0.62));
            d = thing("gd_bowl_ball", ball.loc(), 0.7);
            rolling = true;
            rolled++;
            since = 0;
            before = standing();
            sound(l, Sound.ENTITY_IRON_GOLEM_STEP, 1, 0.6);
            return true;
        }

        private void knock(Pin q, Vector v, double hard) {
            if (q.fell >= 0) return;
            q.fell = t;
            q.v = v.clone().add(new Vector(rnd.nextGaussian(), 0, rnd.nextGaussian()).multiply(0.03)).setY(0.12 + hard * 0.2 + rnd.nextDouble() * 0.08);
            q.yaw = yawOf(v);
            q.spin = 10 + rnd.nextDouble() * 8;
            Location at = q.at.toLocation(w).add(0, 0.5, 0);
            sound(at, Sound.BLOCK_BAMBOO_WOOD_HIT, 1.4, 1.1 + rnd.nextDouble() * 0.5);
            sound(at, Sound.BLOCK_NOTE_BLOCK_XYLOPHONE, 0.6, 0.7 + rnd.nextDouble() * 0.4);
            puff(at, Particle.CRIT, 4, 0.1, 0.2);
        }

        @Override void tick() {
            if (t >= 2 && t < 22 && t % 2 == 0) {
                Pin q = all.get(t / 2 - 1);
                pose(q.d, new Quaternionf(), SIZE, 3);
                sound(stand(q), Sound.BLOCK_BAMBOO_WOOD_PLACE, 0.6, 1.2 + t * 0.02);
            }
            if (paper != null && !paper.tick(this)) paper = null;
            for (Pin q : all) if (q.fell >= 0 && !q.cleared) {
                int age = t - q.fell;
                if (age < 34) {
                    q.v.setY(q.v.getY() - 0.045);
                    q.at.add(q.v);
                    double y = floor(w, q.at.getX(), q.at.getY() + 0.9, q.at.getZ(), 2.4);
                    if (!Double.isNaN(y) && q.at.getY() < y) {
                        q.at.setY(y);
                        q.v.multiply(0.6).setY(q.v.getY() < -0.12 ? 0.1 : 0);
                    }
                    q.tilt = Math.min(90, q.tilt + q.spin);
                    q.d.teleport(stand(q));
                    // lying down: the middle of a pin is half its thickness over the ground
                    double low = Math.sin(Math.toRadians(q.tilt)) * (0.5 * SIZE - 0.13);
                    pose(q.d, 0, -low, 0, rot(0, q.tilt, 0), SIZE, SIZE, SIZE, 1);
                    if (age < 7) for (Pin o : all) if (o.fell < 0 && Math.hypot(o.at.getX() - q.at.getX(), o.at.getZ() - q.at.getZ()) < 0.33) {
                        Vector way = o.at.clone().subtract(q.at).setY(0);
                        knock(o, way.lengthSquared() < 1e-4 ? q.v.clone() : way.normalize().multiply(0.6).add(q.v.clone().setY(0)).multiply(0.24), 0.2);
                    }
                }
            }
            if (rolling) {
                since++;
                ball.step(0.06, 0.996, 0.3);
                d.teleport(ball.loc());
                pose(d, ball.spin, 0.7, 1);
                if (since % 4 == 0) sound(ball.loc(), Sound.BLOCK_STONE_STEP, 0.7, 0.5);
                for (Pin q : all) if (q.fell < 0) {
                    double dx = q.at.getX() - ball.at.getX(), dz = q.at.getZ() - ball.at.getZ(), dd = Math.hypot(dx, dz);
                    if (dd > 0.5 || Math.abs(q.at.getY() + 0.35 - ball.at.getY()) > 0.8) continue;
                    Vector n = dd < 0.01 ? ball.v.clone().normalize() : new Vector(dx / dd, 0, dz / dd);
                    double sp = Math.max(0.1, Math.hypot(ball.v.getX(), ball.v.getZ()));
                    knock(q, n.clone().multiply(0.62).add(ball.v.clone().setY(0).normalize().multiply(0.55)).multiply(sp * 0.62), sp);
                    // the ball loses a little and is pushed aside
                    ball.v.subtract(n.multiply(sp * 0.07));
                }
                for (Player o : near(ball.loc(), 0.95)) if (since > 6 && o.getVehicle() == null && bump.ready(o, t, 20)) {
                    // somebody stood in the way: they are a pin too
                    o.setVelocity(ball.v.clone().setY(0).multiply(0.8).setY(0.5));
                    sound(o.getLocation(), Sound.BLOCK_BAMBOO_WOOD_HIT, 1.4, 0.8);
                    tell(o, "gadget.bowling.you");
                }
                boolean slow = Math.hypot(ball.v.getX(), ball.v.getZ()) < 0.06;
                Vector past = ball.at.clone().subtract(pins.toVector()).setY(0);
                if (ballOut < 0 && (slow || since > 70 || past.length() > 3.2 && past.dot(ball.v) > 0 && since > 8)) ballOut = since;
                if (ballOut >= 0 && since > ballOut + 22) {
                    puff(ball.loc(), Particle.POOF, 5, 0.15, 0.02);
                    drop(d);
                    rolling = false;
                    ballOut = -1;
                    count();
                }
            }
            if (!rolling && over < 0 && t > 20 * 45) {
                over = t;
                sign.text("gadget.empty");
            }
            if (over >= 0) {
                if (t - over == 80) for (Pin q : all) pose(q.d, new Quaternionf(), 0.01, 8);
                if (t - over > 90) stop();
            }
        }

        private int ballOut = -1;

        private void count() {
            int up = standing(), down = 10 - up;
            boolean all10 = up == 0;
            if (all10) {
                sign.text(rolled == 1 ? "gadget.bowling.strike" : "gadget.bowling.spare", p.getName());
                Location c = pins.clone().add(0, 2.2, 0);
                paper = new Paper(this, c, null, rolled == 1 ? 50 : 26, 2.4);
                puff(c, Particle.FIREWORK, rolled == 1 ? 70 : 30, 0.4, 0.2);
                sound(pins, Sound.UI_TOAST_CHALLENGE_COMPLETE, 1, 1.2);
                sound(pins, Sound.ENTITY_FIREWORK_ROCKET_LARGE_BLAST, 1, 1);
                over = t;
                return;
            }
            sign.text(rolled == 1 ? "gadget.bowling.first" : "gadget.bowling.score", down);
            sound(pins, Sound.BLOCK_NOTE_BLOCK_PLING, 1, before == up ? 0.6 : 1.2);
            if (before == up) for (Player o : near(pins, 14)) tell(o, "gadget.bowling.miss", p.getName());
            // what lies is swept away before the second ball
            for (Pin q : all) if (q.fell >= 0 && !q.cleared) {
                q.cleared = true;
                pose(q.d, new Quaternionf(), 0.01, 6);
            }
            if (rolled >= 2) over = t;
            else tell(p, "gadget.bowling.help");
        }
    }

    // ================================================================ mirror ball

    /** A mirror ball comes down, its lights run over the ground and a beat plays. */
    private static final class Disco extends Act {
        private static final int LAST = 20 * 15, STEP = 3;
        private static final Material[] GLASS = {Material.RED_STAINED_GLASS, Material.YELLOW_STAINED_GLASS, Material.LIME_STAINED_GLASS, Material.LIGHT_BLUE_STAINED_GLASS, Material.MAGENTA_STAINED_GLASS, Material.ORANGE_STAINED_GLASS};
        private static final Material[] SPOT = {Material.RED_CONCRETE, Material.YELLOW_CONCRETE, Material.LIME_CONCRETE, Material.LIGHT_BLUE_CONCRETE, Material.MAGENTA_CONCRETE, Material.ORANGE_CONCRETE};
        /** Sixteen steps of a bar: a bass line and a melody (half tones over the lowest note, -1 = nothing). */
        private static final int[] BASS = {6, -1, 6, 18, -1, 6, -1, 18, 9, -1, 9, 21, 11, -1, 13, 11}, LEAD = {13, -1, 16, -1, 18, 16, -1, 13, 21, -1, 20, -1, 18, -1, 16, 15};
        private Location ground, ball;
        private ItemDisplay d;
        private final BlockDisplay[] beam = new BlockDisplay[6], spot = new BlockDisplay[6];
        private final Location[] to = new Location[6];

        @Override String begin() {
            Location l = p.getLocation();
            double y = floor(w, l.getX(), l.getY() + 0.5, l.getZ(), 6);
            if (Double.isNaN(y)) return "gadget.noroom";
            ground = new Location(w, l.getX(), y, l.getZ());
            RayTraceResult top = w.rayTraceBlocks(ground.clone().add(0, 2, 0), new Vector(0, 1, 0), 4, FluidCollisionMode.NEVER, true);
            double high = top == null ? 4.4 : top.getHitPosition().getY() - y - 0.7;
            if (high < 2.6) return "gadget.noroom";
            ball = ground.clone().add(0, Math.min(4.4, high), 0);
            d = lit("gd_disco_ball", ball.clone().add(0, 3, 0), 0.02);
            d.setTeleportDuration(12);
            for (int i = 0; i < 6; i++) {
                beam[i] = blockThing(GLASS[i], ball);
                spot[i] = blockThing(SPOT[i], ground);
                for (BlockDisplay b : new BlockDisplay[]{beam[i], spot[i]}) b.setBrightness(new Display.Brightness(15, 15));
            }
            return null;
        }

        @Override Location middle() { return ground; }

        private void aim(int i, int ticks) {
            for (int k = 0; k < 6; k++) {
                double a = i * Math.PI / 3 + t * 0.05 + rnd.nextDouble() * 0.9, r = 1.2 + rnd.nextDouble() * 3.4, x = ground.getX() + Math.cos(a) * r, z = ground.getZ() + Math.sin(a) * r;
                double y = floor(w, x, ground.getY() + 1.4, z, 3);
                if (Double.isNaN(y)) continue;
                to[i] = new Location(w, x, y + 0.02, z);
                double s = 0.75 + rnd.nextDouble() * 0.35;
                pose(spot[i], x - ground.getX() - s / 2, y + 0.015 + i * 0.002 - ground.getY(), z - ground.getZ() - s / 2, new Quaternionf(), s, 0.012, s, ticks);
                Gadgets.bar(beam[i], ball, to[i], 0.07, ticks);
                return;
            }
        }

        @Override void tick() {
            if (t == 2) {
                pose(d, new Quaternionf(), 1.05, 10);
                d.teleport(ball);
            }
            if (t < 14) return;
            if (t % 4 == 0 && t < LAST) pose(d, rot(t * 7, 0, 0), t % 12 == 0 ? 1.13 : 1.05, 4);
            int k = t - 14;
            if (k % 12 == 0 && t < LAST - 10) for (int i = 0; i < 6; i++) aim(i, 9);
            if (k % STEP == 0 && t < LAST - 6) {
                int s = k / STEP % 16, bar = k / STEP / 16;
                if (s % 4 == 0) sound(ball, Sound.BLOCK_NOTE_BLOCK_BASEDRUM, 1, 0.9);
                if (s % 8 == 4) sound(ball, Sound.BLOCK_NOTE_BLOCK_SNARE, 0.7, 1.1);
                if (s % 2 == 0) sound(ball, Sound.BLOCK_NOTE_BLOCK_HAT, 0.35, s % 4 == 2 ? 1.8 : 1.4);
                if (BASS[s] >= 0) sound(ball, Sound.BLOCK_NOTE_BLOCK_BASS, 0.9, Math.pow(2, (BASS[s] - 12) / 12.0));
                if (bar > 0 && LEAD[s] >= 0) sound(ball, Sound.BLOCK_NOTE_BLOCK_BIT, 0.45, Math.pow(2, (LEAD[s] - 12) / 12.0));
                if (s % 4 == 0) w.spawnParticle(Particle.NOTE, ball, 2, 0.6, 0.3, 0.6, 1);
            }
            if (k % 5 == 0) puff(ball, Particle.END_ROD, 1, 0.5, 0.03);
            if (t == LAST) {
                pose(d, new Quaternionf(), 0.01, 10);
                for (int i = 0; i < 6; i++) {
                    drop(beam[i]);
                    drop(spot[i]);
                }
                puff(ball, Particle.FIREWORK, 30, 0.2, 0.12);
                sound(ball, Sound.ENTITY_FIREWORK_ROCKET_TWINKLE, 0.8, 1.2);
            }
            if (t > LAST + 10) stop();
        }
    }

    // ================================================================ black hole

    /** Pulls everybody but its owner in, and throws them out on the other side. */
    private static final class BlackHole extends Act {
        private static final int LAST = 20 * 9;
        private Location at;
        private ItemDisplay core, disc;
        private final BlockDisplay[] bit = new BlockDisplay[12];
        private final Moves moves = new Moves();
        private final Map<UUID, Integer> thrown = new HashMap<>();

        @Override String begin() {
            Location eye = p.getEyeLocation();
            RayTraceResult r = w.rayTraceBlocks(eye, eye.getDirection(), 14, FluidCollisionMode.NEVER, true);
            Location hit = r == null ? eye.clone().add(eye.getDirection().multiply(9)) : r.getHitPosition().toLocation(w).add(eye.getDirection().multiply(-1.2));
            double y = floor(w, hit.getX(), hit.getY() + 0.3, hit.getZ(), 3);
            at = turned(hit, 0, 0);
            if (!Double.isNaN(y) && at.getY() < y + 2.4) at.setY(y + 2.4);
            core = lit("gd_hole_core", at, 0.02);
            disc = lit("gd_hole_disc", at, 0.02);
            Material[] of = {Material.CRYING_OBSIDIAN, Material.PURPLE_CONCRETE, Material.MAGMA_BLOCK, Material.STONE};
            for (int i = 0; i < bit.length; i++) bit[i] = blockThing(of[i % of.length], at);
            sound(at, Sound.BLOCK_PORTAL_TRIGGER, 0.5, 1.7);
            sound(at, Sound.BLOCK_BEACON_ACTIVATE, 1, 0.5);
            return null;
        }

        @Override Location middle() { return at; }

        @Override void tick() {
            if (t == 2) pose(core, new Quaternionf(), 1.15, 14);
            if (t % 3 == 0 && t > 2 && t < LAST) {
                double size = Math.min(1, t / 16.0) * (1.15 + Math.sin(t * 0.2) * 0.04);
                pose(disc, new Quaternionf().rotateZ(0.42f).rotateX(0.3f).rotateY((float) (t * 0.13)), size, 3);
            }
            // rubble on its last way
            if (t % 2 == 0 && t < LAST) for (int i = 0; i < bit.length; i++) {
                int age = (t + i * 7) % 60;
                double f = age / 60.0, rr = 4.4 * (1 - f) + 0.2, a = i * 2.4 + Math.pow(f, 1.6) * 9, s = 0.24 * (1 - f * 0.8);
                pose(bit[i], Math.cos(a) * rr - s / 2, Math.sin(a * 0.7 + i) * rr * 0.28 - s / 2, Math.sin(a) * rr - s / 2, rot(a * 60, a * 40, 0), age == 0 || age == 1 ? 0.001 : s, s, s, age < 2 ? 0 : 2);
            }
            if (t % 12 == 0 && t < LAST) sound(at, Sound.BLOCK_BEACON_AMBIENT, 1, 0.5);
            w.spawnParticle(Particle.REVERSE_PORTAL, at, 4, 0.3, 0.1, 0.3, 0.02);
            for (Player o : near(at, 9)) {
                moves.note(o);
                if (o.equals(p) || o.getVehicle() != null || t < 12 || t >= LAST) continue;
                Integer out = thrown.get(o.getUniqueId());
                if (out != null && t - out < 50) continue;
                Vector way = at.toVector().subtract(o.getLocation().add(0, 0.9, 0).toVector());
                double far = way.length();
                if (far < 1.15) {
                    // swallowed: out on the other side
                    thrown.put(o.getUniqueId(), t);
                    double a = rnd.nextDouble() * Math.PI * 2;
                    o.setVelocity(new Vector(Math.cos(a) * 0.9, 0.75, Math.sin(a) * 0.9));
                    o.setFallDistance(0);
                    puff(at, Particle.PORTAL, 40, 0.3, 1.2);
                    sound(at, Sound.ENTITY_ENDERMAN_TELEPORT, 1, 0.6);
                    sound(at, Sound.ENTITY_PLAYER_BURP, 1, 0.6);
                    tell(o, "gadget.hole.out");
                    continue;
                }
                if (t % 2 != 0 || far > 7.5) continue;
                double pull = 0.05 + 0.24 * (1 - far / 7.5);
                Vector v = moves.of(o).multiply(0.75).add(way.multiply(pull / far));
                if (v.getY() > -0.1 || far < 4) v.setY(v.getY() + 0.05);
                if (v.length() > 0.75) v.normalize().multiply(0.75);
                o.setVelocity(v);
            }
            if (t == LAST) {
                pose(core, new Quaternionf(), 0.01, 5);
                pose(disc, new Quaternionf(), 0.01, 5);
                for (BlockDisplay b : bit) drop(b);
            }
            if (t == LAST + 5) {
                w.spawnParticle(Particle.FLASH, at, 1, 0, 0, 0, 0, Color.fromRGB(0xc79aff));
                puff(at, Particle.REVERSE_PORTAL, 90, 0.2, 0.7);
                puff(at, Particle.END_ROD, 30, 0.1, 0.25);
                sound(at, Sound.ENTITY_GENERIC_EXPLODE, 0.7, 0.6);
                sound(at, Sound.ENTITY_WARDEN_SONIC_BOOM, 0.5, 1.4);
                for (Player o : near(at, 5)) {
                    if (o.equals(p) || o.getVehicle() != null) continue;
                    Vector out = o.getLocation().toVector().subtract(at.toVector()).setY(0);
                    o.setVelocity((out.lengthSquared() < 0.01 ? new Vector(1, 0, 0) : out.normalize()).multiply(0.8).setY(0.55));
                }
            }
            if (t > LAST + 10) stop();
        }
    }
}
