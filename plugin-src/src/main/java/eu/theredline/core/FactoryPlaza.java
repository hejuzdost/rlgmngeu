package eu.theredline.core;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.entity.Display;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.util.Transformation;
import org.joml.AxisAngle4f;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Life on Redline Factory's plaza and streets (per district, not saved): cars driving both ways on the
 * boulevard and the back street, townspeople (robots in all the factory colours) strolling round the
 * fountain, a giant AI core turning over the fountain, the fountain splashing, stalls with their wares turning.
 */
final class FactoryPlaza {
    private final Tycoon ty;
    private final List<Mover> movers = new ArrayList<>();
    private final List<ItemDisplay> spinners = new ArrayList<>();
    private long tick;

    /** Something moving along a loop or a line: cars (x from a to b on a lane, wrapping) or walkers (a circle). */
    private static final class Mover {
        ItemDisplay d;
        double x0, z, a, b, speed, pos, y;
        /** Cars: which lane (they keep their distance in it), how fast right now, how long something has been in the way. */
        String lane;
        double now;
        int waiting;
        boolean circle;
        double cx, cz, r;
        /** A walk back and forth between two points (x1, z1, x2, z2), pos 0..1. */
        double[] line;
    }

    FactoryPlaza(Tycoon ty) {
        this.ty = ty;
    }

    void start() {
        Bukkit.getScheduler().runTaskTimer(ty.plugin, this::move, 1L, 2L);
    }

    private ItemDisplay display(Location at, String model, float scale, boolean glow) {
        return ty.world.spawn(at, ItemDisplay.class, d -> {
            d.setItemStack(ty.modelItem(model));
            d.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.NONE);
            d.setPersistent(false);
            d.addScoreboardTag(Tycoon.TAG);
            d.setTeleportDuration(2);
            d.setInterpolationDuration(40);
            d.setBrightness(new Display.Brightness(15, 15));
            d.setGlowing(glow);
            d.setTransformation(new Transformation(new Vector3f(), new AxisAngle4f(), new Vector3f(scale, scale, scale), new AxisAngle4f()));
        });
    }

    void spawn(int d) {
        double x0 = d * Tycoon.DISTRICT;
        Random r = new Random(d * 31L + 7);
        int y = Tycoon.Y;
        // the AI core sitting on the fountain's column (its model's bottom on the column's top)
        spinners.add(display(new Location(ty.world, x0 + 0.5, y + 7 + 0.5 * 2.4, 36.5), "rf_prod_9", 2.4f, true));
        // traffic: two lanes on the boulevard, two on the back street
        String[] cars = {"rf_car_red", "rf_car_blue", "rf_car_white", "rf_car_junker", "rf_car_van", "rf_car_super", "rf_truck"};
        double[][] lanes = {{2.9, 1}, {9.1, -1}, {-105.1, 1}, {-98.9, -1}};
        for (double[] lane : lanes) for (int i = 0; i < 4; i++) {
            Mover m = new Mover();
            String model = cars[r.nextInt(cars.length)];
            float scale = model.equals("rf_truck") ? 2.2f : 2.0f;
            m.x0 = x0;
            m.z = lane[0];
            m.a = -226;
            m.b = 226;
            // spread along the lane, all at the same pace: nobody drives through the one in front
            m.lane = d + ":" + lane[0];
            m.speed = m.now = lane[1] * 0.42;
            m.pos = m.a + (i + 0.15 + r.nextDouble() * 0.7) * (m.b - m.a) / 4;
            m.y = y + 1 + 0.5 * scale;
            m.d = display(new Location(ty.world, x0 + m.pos, m.y, m.z), model, scale, false);
            movers.add(m);
        }
        // townspeople strolling round the fountain
        for (int i = 0; i < 9; i++) {
            Mover m = new Mover();
            m.circle = true;
            m.cx = x0 + 0.5;
            m.cz = 36.5;
            // on the dark ring between the fountain and the benches
            m.r = 6.8 + r.nextDouble() * 2.4;
            m.speed = (r.nextBoolean() ? 1 : -1) * (0.04 + r.nextDouble() * 0.04) / (m.r / 10);
            m.pos = r.nextDouble() * Math.PI * 2;
            m.y = y + 1 + 0.7;
            m.d = display(new Location(ty.world, m.cx, m.y, m.cz), "rf_robot_c" + (i % 8), 1.4f, false);
            movers.add(m);
        }
        // people walking up and down the avenues (outside the court)
        double[][] walks = {{-0.5, 13, -0.5, 21}, {1.5, 51, 1.5, 61}, {-39, 35.5, -15, 35.5}, {14, 38.5, 38, 38.5}, {-39, 38.5, -15, 38.5}, {14, 35.5, 38, 35.5}};
        for (int i = 0; i < walks.length; i++) {
            Mover m = new Mover();
            m.line = walks[i];
            m.pos = r.nextDouble();
            m.speed = 0.012 + r.nextDouble() * 0.01;
            m.y = y + 1 + 0.7;
            m.d = display(new Location(ty.world, x0 + walks[i][0], m.y, walks[i][1]), "rf_robot_c" + ((i + 3) % 8), 1.4f, false);
            m.x0 = x0;
            movers.add(m);
        }
        // the bank's tellers behind their windows, money on the counter
        for (double tx : new double[]{21.5, 26.0, 31.5}) {
            ItemDisplay teller = display(new Location(ty.world, x0 + tx, y + 1 + 0.7, 14.9), "rf_robot_c3", 1.4f, false);
            teller.setRotation(180f, 0f);
        }
        for (double cx : new double[]{23.5, 28.5}) display(new Location(ty.world, x0 + cx, y + 2 + 0.25, 16.5), "rf_cash", 0.5f, false);
        // the stalls: their wares on the counter, a seller robot behind it
        String[] wares = {"rf_cash", "rf_prod_7", "rf_prod_8"};
        int[][] stalls = FactoryPlaza.STALLS;
        for (int i = 0; i < stalls.length; i++) {
            spinners.add(display(new Location(ty.world, x0 + stalls[i][0] + 2.5, y + 2 + 0.45, stalls[i][1] + 2.5), wares[i], 0.9f, false));
            ItemDisplay seller = display(new Location(ty.world, x0 + stalls[i][0] + 2.5, y + 1 + 0.7, stalls[i][1] + 1.2, 180f, 0f), "rf_robot_c" + (i * 2), 1.4f, false);
            seller.setRotation(0f + 180f, 0f);
        }
    }

    /** The stalls (district-relative corner; 5 x 3, counter to the south). */
    static final int[][] STALLS = {{-38, 15}, {-31, 15}, {-24, 15}};

    /** Must this car wait? Somebody on the road in front of it (5 seconds at most), or the next car close ahead. */
    private boolean blocked(Mover m) {
        double way = Math.signum(m.speed), len = m.b - m.a;
        for (Mover o : movers) {
            if (o == m || !m.lane.equals(o.lane)) continue;
            double gap = ((o.pos - m.pos) * way % len + len) % len;
            if (gap < 7.5) return true;
        }
        for (org.bukkit.entity.Player p : ty.world.getPlayers()) {
            if (p.getGameMode() == org.bukkit.GameMode.SPECTATOR) continue;
            Location l = p.getLocation();
            double gap = (l.getX() - m.x0 - m.pos) * way;
            if (gap > 0 && gap < 6 && Math.abs(l.getZ() - m.z) < 1.7 && l.getY() < Tycoon.Y + 4) {
                if (++m.waiting == 20) ty.world.playSound(m.d.getLocation(), org.bukkit.Sound.BLOCK_NOTE_BLOCK_DIDGERIDOO, 0.8f, 1.2f);
                return m.waiting < 50;
            }
        }
        m.waiting = 0;
        return false;
    }

    /** The district went to sleep: its cars and people go (spawned again on waking). */
    void forget(int district) {
        movers.removeIf(m -> {
            if (Tycoon.districtOf(m.d.getLocation()) != district) return false;
            m.d.remove();
            return true;
        });
        spinners.removeIf(d -> {
            if (Tycoon.districtOf(d.getLocation()) != district) return false;
            d.remove();
            return true;
        });
    }

    private void move() {
        tick += 2;
        for (Mover m : movers) {
            if (m.d == null || !m.d.isValid()) continue;
            if (m.line != null) {
                m.pos += m.speed;
                if (m.pos > 1 || m.pos < 0) {
                    m.speed = -m.speed;
                    m.pos = Math.max(0, Math.min(1, m.pos));
                }
                double[] l = m.line;
                double x = l[0] + (l[2] - l[0]) * m.pos, z = l[1] + (l[3] - l[1]) * m.pos;
                double dx = (l[2] - l[0]) * Math.signum(m.speed), dz = (l[3] - l[1]) * Math.signum(m.speed);
                float yaw = (float) Math.toDegrees(Math.atan2(-dx, dz));
                double bob = Math.abs(Math.sin(tick * 0.3 + l[0])) * 0.06;
                m.d.teleport(new Location(ty.world, m.x0 + x, m.y + bob, z, yaw + 180f, 0));
            } else if (m.circle) {
                m.pos += m.speed;
                double x = m.cx + Math.cos(m.pos) * m.r, z = m.cz + Math.sin(m.pos) * m.r;
                // facing along the walk
                float yaw = (float) Math.toDegrees(Math.atan2(-(-Math.sin(m.pos) * Math.signum(m.speed)), Math.cos(m.pos) * Math.signum(m.speed)));
                double bob = Math.abs(Math.sin(tick * 0.3 + m.r)) * 0.06;
                m.d.teleport(new Location(ty.world, x, m.y + bob, z, yaw + 180f, 0));
            } else {
                m.now += (blocked(m) ? -m.now : m.speed - m.now) * 0.25;
                m.pos += m.now * 2;
                if (m.pos > m.b) m.pos = m.a;
                if (m.pos < m.a) m.pos = m.b;
                boolean wrapped = Math.abs(m.d.getLocation().getX() - (m.x0 + m.pos)) > 5;
                if (wrapped) m.d.setTeleportDuration(0);
                m.d.teleport(new Location(ty.world, m.x0 + m.pos, m.y, m.z, (m.speed > 0 ? -90f : 90f) + 180f, 0));
                if (wrapped) m.d.setTeleportDuration(2);
            }
        }
        if (tick % 40 == 0) for (ItemDisplay d : spinners) {
            if (!d.isValid()) continue;
            Transformation t = d.getTransformation();
            float angle = (float) ((tick / 40 % 4) * Math.PI / 2 + Math.PI / 2);
            d.setInterpolationDelay(0);
            d.setTransformation(new Transformation(t.getTranslation(), new AxisAngle4f(angle, 0, 1, 0), t.getScale(), new AxisAngle4f()));
        }
        if (tick % 10 == 0) for (int d = 0; d < ty.districts.size(); d++) {
            if (!ty.awake(d)) continue;
            Location f = new Location(ty.world, d * Tycoon.DISTRICT + 0.5, Tycoon.Y + 5.5, 36.5);
            ty.world.spawnParticle(Particle.FALLING_WATER, f, 12, 1.5, 0.3, 1.5, 0);
            ty.world.spawnParticle(Particle.SPLASH, f.clone().add(0, -4, 0), 10, 2.5, 0.1, 2.5, 0);
        }
    }
}
