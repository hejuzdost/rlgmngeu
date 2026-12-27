package eu.theredline.core.spb;

import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Entity;
import org.bukkit.entity.FallingBlock;
import org.bukkit.plugin.Plugin;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

/** The ways an island goes down. Each is a short scene of the Guardian with the island in pieces at its end. */
final class SbDoom {
    /** How long a scene takes, and when in it the builder is out. */
    enum Kind {
        /** His eye beam heats the island up until it blows apart. */
        LASER(38, 16),
        /** He leaps over and lands on it with all his weight. */
        SLAM(50, 28),
        /** He sucks it in, block by block. */
        GULP(54, 20),
        /** He freezes it, and it shatters. */
        ICE(42, 28),
        /** Burning rocks fall on it. */
        METEOR(42, 16),
        /** He pulls the plug: the island goes round and round and down the drain. */
        FLUSH(54, 22);

        final int ticks, hit;

        Kind(int ticks, int hit) {
            this.ticks = ticks;
            this.hit = hit;
        }
    }

    /** Runs something a number of ticks from now, unless the judging is over by then. */
    interface Later {
        void in(int ticks, Runnable r);
    }

    static final String DEBRIS = "spb_debris";
    private static final int WAVES = 6, R = SpeedBuilders.ISLAND + 1, TOP = SpeedBuilders.Y + SbBuilds.SIZE, LOW = SpeedBuilders.Y - 12;

    private final Plugin plugin;
    private final World world;
    private final Random rnd = new Random();

    SbDoom(Plugin plugin, World world) {
        this.plugin = plugin;
        this.world = world;
    }

    /** Starts now. Without a Guardian (he is busy with another island) only the scenes that don't need him make sense: METEOR. */
    void run(Kind kind, int plot, SbGuardian g, Later later) {
        Location m = SpeedBuilders.middle(world, plot);
        switch (kind) {
            case LASER -> laser(plot, m, g, later);
            case SLAM -> slam(plot, m, g, later);
            case GULP -> gulp(plot, m, g, later);
            case ICE -> ice(plot, m, g, later);
            case METEOR -> meteor(plot, m, g, later);
            case FLUSH -> flush(plot, m, g, later);
        }
    }

    private void waves(int plot, int from, int every, Later later) {
        for (int w = 0; w < WAVES; w++) {
            int wave = w;
            later.in(from + w * every, () -> crumble(plot, wave));
        }
    }

    private void laser(int plot, Location m, SbGuardian g, Later later) {
        g.face(m, false);
        g.beam(m);
        g.grow(3.8);
        g.act(34, t -> {
            if (t > 18) return;
            // heating up: he shakes, sparks spiral in on the island
            g.to(0.5 + (rnd.nextDouble() - 0.5) * t * 0.06, SpeedBuilders.Y + 6, 0.5 + (rnd.nextDouble() - 0.5) * t * 0.06, 0.9);
            double r = 7 - t * 0.3;
            for (int i = 0; i < 10; i++) {
                double a = t * 0.25 + i * Math.PI * 2 / 10;
                world.spawnParticle(Particle.DUST, m.clone().add(Math.cos(a) * r, 0.5 + t * 0.15, Math.sin(a) * r), 2, 0, 0, 0, new Particle.DustOptions(Color.fromRGB(0xFF2020), 1.2f + t / 12f));
            }
            if (t % 6 == 0) world.playSound(m, Sound.ENTITY_GUARDIAN_ATTACK, 2f, 0.7f + t / 18f);
        });
        waves(plot, Kind.LASER.hit, 3, later);
        later.in(34, g::rest);
    }

    private void slam(int plot, Location m, SbGuardian g, Later later) {
        g.act(48, t -> {
            if (t < 8) {
                g.face(m, false);
                g.to(0.5, SpeedBuilders.Y + 17, 0.5, 0.35);
            } else if (t < 22) {
                g.face(m, false);
                g.grow(4.2);
                g.to(m.getX(), SpeedBuilders.Y + 18, m.getZ(), 0.38);
            } else if (t < 34) g.to(m.getX(), SpeedBuilders.Y - 1, m.getZ(), 0.7);
            else g.rest();
            if (t == 8) world.playSound(g.eye(), Sound.ENTITY_BREEZE_JUMP, 3f, 0.5f);
            if (t == 22) world.playSound(m, Sound.ENTITY_BREEZE_SLIDE, 3f, 0.6f);
        });
        later.in(Kind.SLAM.hit - 1, () -> {
            for (int i = 0; i < 50; i++) {
                double a = i * Math.PI / 25;
                world.spawnParticle(Particle.CLOUD, m.getX(), SpeedBuilders.Y + 0.4, m.getZ(), 0, Math.cos(a), 0.1, Math.sin(a), 1.1);
            }
            world.playSound(m, Sound.ITEM_MACE_SMASH_GROUND_HEAVY, 4f, 0.6f);
        });
        waves(plot, Kind.SLAM.hit, 2, later);
    }

    private void gulp(int plot, Location m, SbGuardian g, Later later) {
        // from the top and from his side first
        List<Block> all = blocks(plot, 0, 99);
        Map<Block, Double> turn = new HashMap<>();
        for (Block b : all) turn.put(b, Math.hypot(b.getX(), b.getZ()) - b.getY() * 1.5 + rnd.nextDouble() * 3);
        all.sort(java.util.Comparator.comparingDouble(turn::get));
        int steps = 13, each = all.size() / steps + 1;
        g.act(52, t -> {
            g.face(m, false);
            if (t < 38) {
                g.grow(3 + t * 0.045);
                g.to(m.getX() * 0.25, SpeedBuilders.Y + 6, m.getZ() * 0.25, 0.25);
                Vector in = m.toVector().subtract(g.eye().toVector());
                for (int i = 0; i < 8; i++) {
                    Location at = g.eye().add(in.clone().multiply(rnd.nextDouble())).add(rnd.nextGaussian(), rnd.nextGaussian(), rnd.nextGaussian());
                    world.spawnParticle(Particle.CLOUD, at, 0, -in.getX() / 28, -in.getY() / 28, -in.getZ() / 28, 0.7);
                }
                if (t % 8 == 0) world.playSound(g.eye(), Sound.ENTITY_BREEZE_INHALE, 3f, 0.6f);
            } else if (t == 38) {
                world.playSound(g.eye(), Sound.ENTITY_PLAYER_BURP, 4f, 0.5f);
                g.voice(Sound.ENTITY_PLAYER_BURP, 0.8f, 0.5f);
                g.say("gulp", 3);
                g.grow(3.4);
            } else if (t > 44) g.rest();
        });
        for (int s = 0; s < steps; s++) {
            int from = s * each, last = s;
            later.in(6 + s * 2, () -> {
                if (last == 0) clearMobs(plot);
                int seen = 0;
                for (Block b : all.subList(Math.min(all.size(), from), Math.min(all.size(), from + each))) {
                    if (b.getType().isAir()) continue;
                    BlockData d = b.getBlockData();
                    b.setType(Material.AIR, false);
                    if (seen++ >= 9 || !d.getMaterial().isSolid()) continue;
                    Location at = b.getLocation().add(0.5, 0, 0.5);
                    FallingBlock f = debris(at, d);
                    f.setGravity(false);
                    f.setVelocity(g.eye().toVector().subtract(at.toVector()).multiply(1 / 13.0));
                    plugin.getServer().getScheduler().runTaskLater(plugin, f::remove, 13L);
                }
                world.playSound(m, Sound.ENTITY_ITEM_PICKUP, 2f, 0.5f + last * 0.08f);
            });
        }
    }

    private void ice(int plot, Location m, SbGuardian g, Later later) {
        g.face(m, false);
        g.beam(m);
        g.act(38, t -> {
            if (t == 30) g.rest();
        });
        for (int w = 0; w < WAVES; w++) {
            int wave = w;
            later.in(2 + w * 3, () -> {
                if (wave == 0) clearMobs(plot);
                double band = (R + 1) / (double) WAVES;
                for (Block b : blocks(plot, wave * band, wave == WAVES - 1 ? 99 : (wave + 1) * band))
                    b.setType(rnd.nextInt(3) == 0 ? Material.PACKED_ICE : Material.BLUE_ICE, false);
                world.spawnParticle(Particle.SNOWFLAKE, m, 40, wave + 1, 2, wave + 1, 0.05);
                world.playSound(m, Sound.BLOCK_GLASS_PLACE, 2f, 0.5f + wave * 0.12f);
            });
        }
        later.in(Kind.ICE.hit, () -> {
            int n = 0;
            for (Block b : blocks(plot, 0, 99)) {
                BlockData d = b.getBlockData();
                b.setType(Material.AIR, false);
                if (n >= 60 || rnd.nextInt(8) != 0) continue;
                n++;
                fly(debris(b.getLocation().add(0.5, 0, 0.5), d), b.getX() + 0.5 - m.getX(), b.getZ() + 0.5 - m.getZ());
            }
            world.spawnParticle(Particle.BLOCK, m, 250, 4, 2, 4, 0.2, Material.BLUE_ICE.createBlockData());
            for (float p = 0.5f; p < 1.2f; p += 0.3f) world.playSound(m, Sound.BLOCK_GLASS_BREAK, 3f, p);
        });
    }

    private void meteor(int plot, Location m, SbGuardian g, Later later) {
        if (g != null) {
            // he calls them down
            g.act(38, t -> {
                g.face(m, false);
                g.to(0.5, SpeedBuilders.Y + (t < 14 ? 9 : 5), 0.5, 0.4);
            });
            world.playSound(g.eye(), Sound.ENTITY_EVOKER_PREPARE_SUMMON, 3f, 0.7f);
        }
        for (int i = 0; i < 3; i++) {
            int n = i, hit = Kind.METEOR.hit + i * 6;
            double a = rnd.nextDouble() * Math.PI * 2, off = i == 0 ? 0 : 4;
            Location to = m.clone().add(Math.cos(a) * off, 0, Math.sin(a) * off), from = to.clone().add(12, 46, 9);
            float s = i == 0 ? 5 : 3.4f;
            BlockDisplay rock = world.spawn(from, BlockDisplay.class, d -> {
                d.setBlock(Material.MAGMA_BLOCK.createBlockData());
                d.setPersistent(false);
                d.addScoreboardTag(DEBRIS);
                Quaternionf q = new Quaternionf().rotateXYZ(rnd.nextFloat() * 3, rnd.nextFloat() * 3, 0);
                d.setTransformation(new Transformation(q.transform(new Vector3f(-s / 2, -s / 2, -s / 2)), q, new Vector3f(s, s, s), new Quaternionf()));
                d.setTeleportDuration(12);
            });
            later.in(hit - 12, () -> {
                rock.teleport(to);
                world.playSound(to, Sound.ENTITY_GHAST_SHOOT, 3f, 0.4f);
            });
            for (int k = 0; k < 12; k += 2) {
                double f = k / 12.0;
                later.in(hit - 12 + Math.max(1, k), () -> world.spawnParticle(Particle.FLAME, from.clone().add(to.clone().subtract(from).toVector().multiply(f)), 25, 1, 1, 1, 0.05));
            }
            later.in(hit, () -> {
                rock.remove();
                world.spawnParticle(Particle.LAVA, to, 40, 2, 0.5, 2);
                crumble(plot, n * 2);
            });
            later.in(hit + 3, () -> crumble(plot, n * 2 + 1));
            // whatever ends the scene early, no rock stays in the sky
            plugin.getServer().getScheduler().runTaskLater(plugin, rock::remove, hit + 4L);
        }
    }

    private void flush(int plot, Location m, SbGuardian g, Later later) {
        g.act(50, t -> {
            g.face(m, false);
            // a nod down on the handle, then he watches it go
            g.to(0.5, SpeedBuilders.Y + (t < 8 ? 9 : 4.5), 0.5, 0.5);
            if (t == 8) {
                g.voice(Sound.BLOCK_LEVER_CLICK, 1f, 0.6f);
                g.voice(Sound.ITEM_BUCKET_EMPTY, 1f, 0.6f);
            }
            if (t > 8 && t % 6 == 0) world.playSound(m, Sound.BLOCK_BUBBLE_COLUMN_WHIRLPOOL_INSIDE, 3f, 0.6f + t / 60f);
            if (t > 6 && t < 46) for (int i = 0; i < 24; i++) {
                double a = t * 0.35 + i * Math.PI / 6, r = 8 - i * 0.3;
                world.spawnParticle(Particle.SPLASH, m.getX() + Math.cos(a) * r, SpeedBuilders.Y + 1.2 - i * 0.12, m.getZ() + Math.sin(a) * r, 3, 0.2, 0.1, 0.2);
            }
            if (t == 46) {
                g.say("flush", 2);
                world.playSound(m, Sound.ENTITY_PLAYER_BURP, 2f, 0.6f);
                g.rest();
            }
        });
        // from the rim to the drain in the middle
        for (int w = 0; w < WAVES; w++) {
            int wave = w;
            later.in(12 + w * 5, () -> {
                double band = (R + 1) / (double) WAVES;
                int k = WAVES - 1 - wave, n = 0;
                if (wave == 0) clearMobs(plot);
                for (Block b : blocks(plot, k * band, wave == 0 ? 99 : (k + 1) * band)) {
                    BlockData d = b.getBlockData();
                    b.setType(Material.AIR, false);
                    if (n >= 34 || !d.getMaterial().isSolid() || b.getY() < SpeedBuilders.Y - 2 && rnd.nextInt(3) != 0) continue;
                    n++;
                    double dx = b.getX() + 0.5 - m.getX(), dz = b.getZ() + 0.5 - m.getZ(), len = Math.max(0.7, Math.hypot(dx, dz));
                    // round the middle and towards it
                    debris(b.getLocation().add(0.5, 0, 0.5), d).setVelocity(new Vector((-dz * 0.42 - dx * 0.2) / len, 0.12, (dx * 0.42 - dz * 0.2) / len));
                }
                world.playSound(m, Sound.ENTITY_GENERIC_SPLASH, 2f, 0.5f + wave * 0.12f);
            });
        }
    }

    /** The Guardian's warning: a life gone, the island stays. */
    void zap(int plot, SbGuardian g, Later later) {
        Location m = SpeedBuilders.middle(world, plot);
        g.face(m, false);
        g.beam(m);
        g.act(20, t -> {
            if (t % 4 == 0) world.playSound(m, Sound.ENTITY_GUARDIAN_ATTACK, 2f, 1f + t / 20f);
        });
        later.in(10, () -> {
            world.strikeLightningEffect(m);
            world.spawnParticle(Particle.EXPLOSION, m, 8, 3, 1, 3);
            world.spawnParticle(Particle.LARGE_SMOKE, m, 60, 3, 1, 3, 0.03);
        });
        later.in(18, g::rest);
    }

    // ---------------------------------------------------------------- pieces

    /** The island's blocks between two distances from its middle. */
    private List<Block> blocks(int plot, double from, double to) {
        int[] c = SpeedBuilders.center(plot);
        List<Block> l = new ArrayList<>();
        for (int dx = -R; dx <= R; dx++) for (int dz = -R; dz <= R; dz++) {
            double d = Math.hypot(dx, dz);
            if (d < from || d >= to) continue;
            for (int y = TOP; y >= LOW; y--) {
                Block b = world.getBlockAt(c[0] + dx, y, c[1] + dz);
                if (!b.getType().isAir()) l.add(b);
            }
        }
        return l;
    }

    private void clearMobs(int plot) {
        for (Entity e : world.getEntities()) if (e.getScoreboardTags().contains("spb_p" + plot)) {
            world.spawnParticle(Particle.POOF, e.getLocation().add(0, 0.5, 0), 10, 0.3, 0.3, 0.3, 0.02);
            e.remove();
        }
    }

    private FallingBlock debris(Location at, BlockData d) {
        return world.spawn(at, FallingBlock.class, f -> {
            f.setBlockData(d);
            f.setDropItem(false);
            f.setCancelDrop(true);
            f.setHurtEntities(false);
            f.setPersistent(false);
            f.addScoreboardTag(DEBRIS);
        });
    }

    private void fly(FallingBlock f, double dx, double dz) {
        double len = Math.max(0.5, Math.hypot(dx, dz));
        f.setVelocity(new Vector(dx / len * (0.15 + rnd.nextDouble() * 0.2), 0.25 + rnd.nextDouble() * 0.45, dz / len * (0.15 + rnd.nextDouble() * 0.2)));
    }

    /** A block blown off a build. */
    void blowOff(Location at, BlockData d, double dx, double dz) {
        FallingBlock f = debris(at, d);
        f.setVelocity(new Vector(dx * 0.5, 0.45, dz * 0.5));
    }

    /** One wave of the island crumbling, from the middle outwards: blocks fly off and fall into the void. */
    private void crumble(int plot, int wave) {
        Location m = SpeedBuilders.middle(world, plot);
        double band = (R + 1) / (double) WAVES, from = wave * band, to = wave == WAVES - 1 ? 99 : (wave + 1) * band;
        if (wave == 0) clearMobs(plot);
        int n = 0;
        for (Block b : blocks(plot, from, to)) {
            BlockData d = b.getBlockData();
            b.setType(Material.AIR, false);
            if (n >= 40 || b.getY() < SpeedBuilders.Y - 2 && rnd.nextInt(3) != 0) continue;
            n++;
            fly(debris(b.getLocation().add(0.5, 0, 0.5), d), b.getX() + 0.5 - m.getX(), b.getZ() + 0.5 - m.getZ());
        }
        world.spawnParticle(wave == 0 ? Particle.EXPLOSION_EMITTER : Particle.EXPLOSION, m, wave == 0 ? 2 : 6, from + 1, 1, from + 1);
        world.spawnParticle(Particle.CLOUD, m, 30, from + 1, 1.5, from + 1, 0.05);
        world.playSound(m, Sound.ENTITY_GENERIC_EXPLODE, 2f - wave * 0.2f, 0.6f + wave * 0.08f);
        if (wave == WAVES - 1) world.playSound(m, Sound.BLOCK_GRAVEL_BREAK, 2f, 0.5f);
    }
}
