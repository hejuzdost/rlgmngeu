package eu.theredline.core.pl;

import org.bukkit.Color;
import org.bukkit.FluidCollisionMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.Entity;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.entity.Snowball;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.BooleanSupplier;

/** What the weapons and gadgets of {@link PlGear} do. Everything here ends with the round (see {@link #clear}). */
final class PlPowers {
    private final Pillars g;
    /** Things going on; each is asked every tick and ends when it answers false. */
    private final List<BooleanSupplier> running = new ArrayList<>();
    /** Thrown things in the air and what they are. */
    private final Map<UUID, PlGear> shots = new HashMap<>();
    private final Map<Long, Turret> turrets = new HashMap<>();
    private final Map<UUID, Long> cloaked = new HashMap<>();

    private static final class Turret {
        final UUID owner;
        final ItemDisplay look;
        int hits = 3;

        Turret(UUID owner, ItemDisplay look) {
            this.owner = owner;
            this.look = look;
        }
    }

    PlPowers(Pillars g) {
        this.g = g;
    }

    void tick() {
        // (one may start another)
        for (BooleanSupplier b : List.copyOf(running)) if (!b.getAsBoolean()) running.remove(b);
    }

    void clear() {
        running.clear();
        shots.clear();
        turrets.clear();
        cloaked.clear();
    }

    /** Runs {@code step} every tick with the count from 0 until it says false or the ticks are over. */
    private void run(int ticks, java.util.function.IntPredicate step) {
        int[] n = {0};
        running.add(() -> step.test(n[0]) && ++n[0] < ticks);
    }

    void later(int ticks, Runnable r) {
        int[] n = {ticks};
        running.add(() -> {
            if (--n[0] > 0) return true;
            r.run();
            return false;
        });
    }

    // ---------------------------------------------------------------- a hit with the weapon

    /** Changes the damage of an ordinary hit and adds what the weapon does on top. */
    double hit(Player by, Player to, PlGear gear, double damage) {
        Pillars.Fighter f = g.fighter(by);
        if (gear == null || f == null) return damage;
        switch (gear) {
            case BAT -> {
                if (++f.batHits % 4 == 0) {
                    Vector v = flat(by.getLocation().getDirection()).multiply(1.15).setY(0.75);
                    later(1, () -> g.push(by, to, v, gear));
                    g.world().playSound(to.getLocation(), Sound.ENTITY_ZOMBIE_ATTACK_WOODEN_DOOR, 0.7f, 1.6f);
                    g.world().spawnParticle(Particle.EXPLOSION, to.getLocation().add(0, 1, 0), 1);
                    g.say(by, "<gold><bold>HOMERUN!");
                }
            }
            case DAGGER -> {
                Vector back = flat(to.getLocation().getDirection()), way = flat(to.getLocation().toVector().subtract(by.getLocation().toVector()));
                if (back.dot(way) > 0.5) {
                    damage *= 2;
                    g.world().playSound(to.getLocation(), Sound.ENTITY_PLAYER_ATTACK_CRIT, 1f, 0.7f);
                    g.world().spawnParticle(Particle.DAMAGE_INDICATOR, to.getLocation().add(0, 1.2, 0), 6, 0.2, 0.2, 0.2, 0.1);
                }
            }
            case FROST_AXE -> {
                to.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, 40, 1, true, true));
                to.setFreezeTicks(Math.max(to.getFreezeTicks(), 100));
                g.world().spawnParticle(Particle.SNOWFLAKE, to.getLocation().add(0, 1, 0), 12, 0.3, 0.5, 0.3, 0.03);
            }
            case SCYTHE -> {
                g.heal(by, 2);
                g.world().spawnParticle(Particle.SCULK_SOUL, to.getLocation().add(0, 1, 0), 5, 0.3, 0.4, 0.3, 0.03);
            }
            case HEARTBLADE -> damage += g.level(f);
            default -> {}
        }
        return damage;
    }

    // ---------------------------------------------------------------- the right click

    /** Uses what the player holds. False = nothing happened (a gadget isn't spent then). */
    boolean use(Player p, PlGear gear, Block clicked, BlockFace face) {
        return switch (gear) {
            case BAT, DAGGER, FROST_AXE -> false;
            case SLING -> { shoot(p, gear, new ItemStack(Material.COBBLESTONE), 1.9, Sound.ENTITY_WITCH_THROW); yield true; }
            case FREEZE -> { shoot(p, gear, model("pl_freeze"), 1.3, Sound.ENTITY_SNOWBALL_THROW); yield true; }
            case STICKY -> { shoot(p, gear, model("pl_sticky"), 1.2, Sound.ENTITY_SLIME_JUMP); yield true; }
            case BLACKHOLE -> {
                Projectile s = shoot(p, gear, model("pl_blackhole"), 1.1, Sound.ENTITY_ENDER_PEARL_THROW);
                // opens in the air when it meets nothing for a second
                later(20, () -> { if (s.isValid() && shots.remove(s.getUniqueId()) != null) { Location at = s.getLocation(); s.remove(); hole(p, at); } });
                yield true;
            }
            case BOOMERANG -> { boomerang(p); yield true; }
            case FAN -> { fan(p); yield true; }
            case HOOK -> hook(p);
            case HAMMER -> { hammer(p); yield true; }
            case BLUNDERBUSS -> { blunderbuss(p); yield true; }
            case STORM_STAFF -> storm(p);
            case SCYTHE -> { dash(p); yield true; }
            case HEARTBLADE -> { pulse(p); yield true; }
            case SWAPPER -> swap(p);
            case BRIDGE -> bridge(p);
            case PLATFORM -> platform(p);
            case FEATHER -> {
                p.addPotionEffect(new PotionEffect(PotionEffectType.SLOW_FALLING, 140, 0, true, true));
                p.setFallDistance(0);
                g.world().playSound(p.getLocation(), Sound.ENTITY_PHANTOM_FLAP, 0.7f, 1.7f);
                g.world().spawnParticle(Particle.CLOUD, p.getLocation(), 10, 0.3, 0.1, 0.3, 0.02);
                yield true;
            }
            case HEAL -> {
                if (p.getHealth() >= g.maxHealth(p) - 0.01) yield false;
                g.heal(p, 8);
                g.world().playSound(p.getLocation(), Sound.ENTITY_GENERIC_DRINK, 0.8f, 1.3f);
                g.world().spawnParticle(Particle.HEART, p.getLocation().add(0, 1.4, 0), 8, 0.4, 0.4, 0.4, 0);
                yield true;
            }
            case CLOAK -> { cloak(p); yield true; }
            case JETPACK -> { jetpack(p); yield true; }
            case TURRET -> turret(p, clicked, face);
            case MINE -> mine(p, clicked, face);
        };
    }

    private static Vector flat(Vector v) {
        Vector f = v.clone().setY(0);
        return f.lengthSquared() < 1.0E-6 ? new Vector(0, 0, 1) : f.normalize();
    }

    static ItemStack model(String id) {
        ItemStack it = new ItemStack(Material.PAPER);
        var meta = it.getItemMeta();
        meta.setItemModel(new NamespacedKey("rlgmng", id));
        it.setItemMeta(meta);
        return it;
    }

    private Projectile shoot(Player p, PlGear gear, ItemStack look, double speed, Sound sound) {
        Snowball s = p.launchProjectile(Snowball.class, p.getLocation().getDirection().multiply(speed));
        s.setItem(look);
        shots.put(s.getUniqueId(), gear);
        g.world().playSound(p.getLocation(), sound, 0.7f, 1.2f);
        return s;
    }

    /** A thrown gadget landed. True = it was one of ours. */
    boolean landed(Projectile e, Player hit) {
        PlGear gear = shots.remove(e.getUniqueId());
        if (gear == null) return false;
        if (!(e.getShooter() instanceof Player p) || !g.fighting(p)) return true;
        Location at = e.getLocation();
        switch (gear) {
            case SLING -> {
                if (hit != null && g.hurt(p, hit, 1.5, gear)) g.push(p, hit, flat(e.getVelocity()).multiply(0.8).setY(0.38), gear);
                g.world().spawnParticle(Particle.BLOCK, at, 8, 0.1, 0.1, 0.1, 0, Material.COBBLESTONE.createBlockData());
            }
            case FREEZE -> freeze(p, at);
            case STICKY -> sticky(p, at, hit);
            case BLACKHOLE -> hole(p, at);
            default -> {}
        }
        return true;
    }

    private void line(Location from, Location to, Particle what, double step) {
        Vector d = to.toVector().subtract(from.toVector());
        double len = d.length();
        if (len < 0.1) return;
        d.multiply(step / len);
        Location at = from.clone();
        for (double s = 0; s < len; s += step) g.world().spawnParticle(what, at.add(d), 1, 0, 0, 0, 0);
    }

    /** The rival the player aims at (blocks are in the way). */
    private Player aim(Player p, double range, double wide) {
        RayTraceResult r = g.world().rayTrace(p.getEyeLocation(), p.getLocation().getDirection(), range, FluidCollisionMode.NEVER, true, wide, e -> e instanceof Player o && o != p && g.target(o));
        return r != null && r.getHitEntity() instanceof Player o ? o : null;
    }

    private void missed(Player p, PlGear gear) {
        g.say(p, "<gray>" + PlGear.t(p, "Vedle!", "Missed!"));
        g.world().playSound(p.getLocation(), Sound.BLOCK_FIRE_EXTINGUISH, 0.4f, 1.6f);
        // a miss costs only a moment
        g.recharge(p, gear, 30);
    }

    // ---------------------------------------------------------------- weapons

    private void boomerang(Player p) {
        Location at = p.getEyeLocation().add(p.getLocation().getDirection().multiply(0.8));
        Vector dir = p.getLocation().getDirection();
        ItemDisplay d = g.show(at, "pl_boomerang", 1.1f);
        d.setTeleportDuration(1);
        Set<UUID> hit = new HashSet<>();
        boolean[] back = {false};
        g.world().playSound(at, Sound.ENTITY_PLAYER_ATTACK_SWEEP, 0.8f, 1.5f);
        run(80, n -> {
            if (!d.isValid() || !g.fighting(p)) {
                d.remove();
                return false;
            }
            if (!back[0] && (n >= 13 || !at.clone().add(dir).getBlock().isPassable())) {
                back[0] = true;
                hit.clear();
            }
            Vector v = back[0] ? p.getEyeLocation().subtract(0, 0.4, 0).toVector().subtract(at.toVector()) : dir.clone();
            if (back[0] && v.length() < 1.3) {
                d.remove();
                g.world().playSound(p.getLocation(), Sound.ENTITY_ITEM_PICKUP, 0.6f, 0.8f);
                return false;
            }
            v.normalize().multiply(1.05);
            at.add(v);
            at.setYaw(n * 47f % 360);
            at.setPitch(80);
            d.teleport(at);
            if (n % 3 == 0) g.world().playSound(at, Sound.ENTITY_PLAYER_ATTACK_SWEEP, 0.35f, 1.9f);
            for (Player o : g.rivals(p)) if (!hit.contains(o.getUniqueId()) && o.getLocation().add(0, 1, 0).distanceSquared(at) < 2.4) {
                hit.add(o.getUniqueId());
                if (g.hurt(p, o, 3, PlGear.BOOMERANG)) g.push(p, o, flat(v).multiply(0.85).setY(0.34), PlGear.BOOMERANG);
            }
            return true;
        });
    }

    private void fan(Player p) {
        Location eye = p.getEyeLocation();
        Vector dir = eye.getDirection();
        g.world().playSound(eye, Sound.ENTITY_BREEZE_WIND_BURST, 0.9f, 1.1f);
        if (eye.getPitch() > 50) {
            g.launch(p, new Vector(dir.getX() * -0.4, 1.05, dir.getZ() * -0.4));
            g.world().spawnParticle(Particle.GUST, p.getLocation(), 2, 0.3, 0.1, 0.3, 0);
            return;
        }
        for (int i = 1; i <= 6; i++) g.world().spawnParticle(Particle.CLOUD, eye.clone().add(dir.clone().multiply(i)), 5, 0.12 * i, 0.1 * i, 0.12 * i, 0.03);
        g.world().spawnParticle(Particle.GUST, eye.clone().add(dir.clone().multiply(2)), 1);
        for (Player o : g.rivals(p)) {
            Vector to = o.getEyeLocation().toVector().subtract(eye.toVector());
            if (to.length() > 7 || to.lengthSquared() > 0.5 && to.clone().normalize().dot(dir) < 0.6) continue;
            if (g.hurt(p, o, 1, PlGear.FAN)) g.push(p, o, flat(dir).multiply(1.35 - to.length() * 0.06).setY(0.5), PlGear.FAN);
        }
        // arrows and balls fly back
        for (Entity e : g.world().getNearbyEntities(eye, 6, 6, 6)) if (e instanceof Projectile pr && pr.getShooter() != p) pr.setVelocity(dir.clone().multiply(1.3));
    }

    private boolean hook(Player p) {
        Location eye = p.getEyeLocation();
        RayTraceResult r = g.world().rayTrace(eye, eye.getDirection(), 24, FluidCollisionMode.NEVER, true, 0.5, e -> e instanceof Player o && o != p && g.target(o));
        if (r == null) {
            missed(p, PlGear.HOOK);
            return false;
        }
        Location end = r.getHitPosition().toLocation(g.world());
        line(eye.clone().subtract(0, 0.3, 0), end, Particle.CRIT, 0.6);
        ItemDisplay head = g.show(end, "pl_hook_head", 0.8f);
        later(8, head::remove);
        g.world().playSound(eye, Sound.ENTITY_FISHING_BOBBER_THROW, 1f, 0.7f);
        g.world().playSound(end, Sound.BLOCK_CHAIN_PLACE, 1f, 1.2f);
        if (r.getHitEntity() instanceof Player o) {
            Vector v = p.getLocation().toVector().subtract(o.getLocation().toVector());
            double dist = v.length();
            if (g.hurt(p, o, 2, PlGear.HOOK)) g.push(p, o, v.normalize().multiply(Math.min(1.9, 0.45 + dist * 0.1)).add(new Vector(0, 0.35, 0)), PlGear.HOOK);
            return true;
        }
        Vector v = end.toVector().subtract(p.getLocation().toVector());
        double dist = v.length();
        g.launch(p, v.normalize().multiply(Math.min(2.1, 0.5 + dist * 0.09)).add(new Vector(0, 0.38, 0)));
        return true;
    }

    private void hammer(Player p) {
        Location at = p.getLocation();
        g.world().playSound(at, Sound.ITEM_MACE_SMASH_GROUND_HEAVY, 1f, 0.8f);
        g.world().spawnParticle(Particle.EXPLOSION, at, 3, 1, 0.1, 1, 0);
        for (int i = 0; i < 40; i++) {
            double a = i * Math.PI / 20;
            g.world().spawnParticle(Particle.CLOUD, at.clone().add(Math.cos(a) * 1.5, 0.15, Math.sin(a) * 1.5), 0, Math.cos(a), 0.05, Math.sin(a), 0.45);
        }
        for (Player o : g.rivals(p)) {
            Vector v = o.getLocation().toVector().subtract(at.toVector());
            if (v.length() > 5 || Math.abs(v.getY()) > 3.5) continue;
            if (g.hurt(p, o, 4, PlGear.HAMMER)) g.push(p, o, flat(v).multiply(0.55).setY(1.0), PlGear.HAMMER);
        }
        g.blastHearts(at, 4, p, 3);
    }

    private void blunderbuss(Player p) {
        Location eye = p.getEyeLocation();
        Vector dir = eye.getDirection();
        g.world().playSound(eye, Sound.ENTITY_GENERIC_EXPLODE, 0.6f, 1.7f);
        g.world().spawnParticle(Particle.LARGE_SMOKE, eye.clone().add(dir), 12, 0.2, 0.2, 0.2, 0.05);
        Map<Player, Integer> hits = new HashMap<>();
        for (int i = 0; i < 7; i++) {
            Vector d = dir.clone().add(new Vector(g.rnd.nextGaussian(), g.rnd.nextGaussian(), g.rnd.nextGaussian()).multiply(i == 0 ? 0 : 0.1)).normalize();
            RayTraceResult r = g.world().rayTrace(eye, d, 10, FluidCollisionMode.NEVER, true, 0.25, e -> e instanceof Player o && o != p && g.target(o));
            Location end = r == null ? eye.clone().add(d.clone().multiply(10)) : r.getHitPosition().toLocation(g.world());
            line(eye.clone().add(d), end, Particle.CRIT, 1.2);
            if (r != null && r.getHitEntity() instanceof Player o) hits.merge(o, 1, Integer::sum);
        }
        hits.forEach((o, n) -> {
            if (g.hurt(p, o, n * 1.1, PlGear.BLUNDERBUSS)) g.push(p, o, flat(dir).multiply(0.4 + n * 0.17).setY(0.42), PlGear.BLUNDERBUSS);
        });
        g.launch(p, dir.clone().multiply(-1.05).add(new Vector(0, 0.22, 0)));
    }

    private boolean storm(Player p) {
        Player o = aim(p, 22, 0.8);
        if (o == null) {
            missed(p, PlGear.STORM_STAFF);
            return false;
        }
        Location from = p.getEyeLocation().subtract(0, 0.3, 0);
        Set<Player> done = new HashSet<>(Set.of(o));
        bolt(p, from, o, 5);
        Player last = o;
        for (int i = 0; i < 2; i++) {
            Player near = last;
            Player next = g.rivals(p).stream().filter(x -> !done.contains(x) && x.getLocation().distanceSquared(near.getLocation()) < 49)
                    .min(Comparator.comparingDouble(x -> x.getLocation().distanceSquared(near.getLocation()))).orElse(null);
            if (next == null) break;
            done.add(next);
            bolt(p, near.getLocation().add(0, 1, 0), next, 3);
            last = next;
        }
        return true;
    }

    private void bolt(Player p, Location from, Player o, double damage) {
        Location to = o.getLocation().add(0, 1, 0);
        line(from, to, Particle.ELECTRIC_SPARK, 0.35);
        line(from, to, Particle.END_ROD, 1.4);
        g.world().strikeLightningEffect(o.getLocation());
        if (g.hurt(p, o, damage, PlGear.STORM_STAFF)) g.push(p, o, flat(to.toVector().subtract(from.toVector())).multiply(0.5).setY(0.4), PlGear.STORM_STAFF);
    }

    private void dash(Player p) {
        Vector dir = p.getLocation().getDirection();
        g.launch(p, flat(dir).multiply(1.55).setY(Math.max(0.28, Math.min(0.7, dir.getY()))));
        g.world().playSound(p.getLocation(), Sound.ENTITY_VEX_CHARGE, 0.9f, 0.7f);
        Set<UUID> hit = new HashSet<>();
        run(9, n -> {
            if (!g.fighting(p)) return false;
            g.world().spawnParticle(Particle.SOUL, p.getLocation().add(0, 1, 0), 4, 0.3, 0.4, 0.3, 0.02);
            for (Player o : g.rivals(p)) if (!hit.contains(o.getUniqueId()) && o.getLocation().distanceSquared(p.getLocation()) < 3.6) {
                hit.add(o.getUniqueId());
                if (g.hurt(p, o, 5, PlGear.SCYTHE)) {
                    g.push(p, o, flat(dir).multiply(0.7).setY(0.4), PlGear.SCYTHE);
                    g.heal(p, 2);
                }
            }
            return true;
        });
    }

    private void pulse(Player p) {
        Location at = p.getLocation().add(0, 1, 0);
        g.heal(p, 4);
        g.world().playSound(at, Sound.ENTITY_WARDEN_HEARTBEAT, 1f, 1.4f);
        g.world().spawnParticle(Particle.HEART, at, 8, 0.8, 0.5, 0.8, 0);
        var red = new Particle.DustOptions(Color.fromRGB(0xff3355), 1.4f);
        run(6, n -> {
            for (int i = 0; i < 24; i++) {
                double a = i * Math.PI / 12, r = 0.9 * (n + 1);
                g.world().spawnParticle(Particle.DUST, at.clone().add(Math.cos(a) * r, -0.4, Math.sin(a) * r), 1, 0, 0, 0, 0, red);
            }
            return true;
        });
        for (Player o : g.rivals(p)) {
            Vector v = o.getLocation().toVector().subtract(p.getLocation().toVector());
            if (v.length() < 5 && g.hurt(p, o, 2, PlGear.HEARTBLADE)) g.push(p, o, flat(v).multiply(1.05).setY(0.45), PlGear.HEARTBLADE);
        }
    }

    private boolean swap(Player p) {
        Player o = aim(p, 26, 0.9);
        if (o == null) {
            missed(p, PlGear.SWAPPER);
            return false;
        }
        Location a = p.getLocation(), b = o.getLocation();
        Vector va = p.getVelocity(), vb = o.getVelocity();
        for (Location l : new Location[]{a, b}) {
            g.world().spawnParticle(Particle.REVERSE_PORTAL, l.clone().add(0, 1, 0), 40, 0.3, 0.7, 0.3, 0.05);
            g.world().playSound(l, Sound.ENTITY_ENDERMAN_TELEPORT, 0.9f, 1.3f);
        }
        g.mark(p, o, PlGear.SWAPPER);
        Location toA = b.clone(), toB = a.clone();
        toA.setDirection(a.getDirection());
        toB.setDirection(b.getDirection());
        p.teleport(toA);
        o.teleport(toB);
        g.launch(p, vb);
        g.push(p, o, va, PlGear.SWAPPER);
        return true;
    }

    // ---------------------------------------------------------------- gadgets

    private boolean bridge(Player p) {
        Vector dir = flat(p.getLocation().getDirection());
        int y = p.getLocation().getBlockY() - 1;
        List<int[]> cells = new ArrayList<>();
        int lx = p.getLocation().getBlockX(), lz = p.getLocation().getBlockZ();
        // every block touches the one before with a side, so nobody falls through a corner
        for (double s = 0.1; cells.size() < 14 && s < 24; s += 0.1) {
            int x = (int) Math.floor(p.getLocation().getX() + dir.getX() * s), z = (int) Math.floor(p.getLocation().getZ() + dir.getZ() * s);
            if (x == lx && z == lz) continue;
            if (x != lx && z != lz) cells.add(new int[]{x, lz});
            cells.add(new int[]{x, z});
            lx = x;
            lz = z;
        }
        cells.removeIf(c -> !g.canPlace(c[0], y, c[1]));
        if (cells.isEmpty()) return false;
        Material wool = PlLoot.WOOL[g.fighter(p).spot];
        run(cells.size(), n -> {
            int[] c = cells.get(n);
            Block b = g.world().getBlockAt(c[0], y, c[1]);
            if (b.getType().isAir() && g.canPlace(c[0], y, c[1])) {
                g.place(b, wool.createBlockData());
                g.world().playSound(b.getLocation(), Sound.BLOCK_WOOL_PLACE, 0.7f, 0.9f + n * 0.05f);
            }
            return true;
        });
        return true;
    }

    private boolean platform(Player p) {
        int cx = p.getLocation().getBlockX(), cz = p.getLocation().getBlockZ(), y = p.getLocation().getBlockY() - (p.getVelocity().getY() < -0.3 ? 2 : 1);
        List<Block> made = new ArrayList<>();
        for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) {
            Block b = g.world().getBlockAt(cx + dx, y, cz + dz);
            if (b.getType().isAir() && g.canPlace(cx + dx, y, cz + dz)) made.add(b);
        }
        if (made.isEmpty()) return false;
        var glass = Material.LIGHT_BLUE_STAINED_GLASS.createBlockData();
        made.forEach(b -> g.place(b, glass));
        g.launch(p, new Vector(0, 0, 0));
        g.world().playSound(p.getLocation(), Sound.BLOCK_AMETHYST_BLOCK_RESONATE, 1f, 1.4f);
        later(120, () -> made.forEach(b -> { if (b.getType() == Material.LIGHT_BLUE_STAINED_GLASS) g.world().spawnParticle(Particle.CRIT, b.getLocation().add(0.5, 1, 0.5), 3, 0.3, 0, 0.3, 0); }));
        later(160, () -> made.forEach(b -> {
            if (b.getType() != Material.LIGHT_BLUE_STAINED_GLASS) return;
            g.unplace(b);
            g.world().playSound(b.getLocation(), Sound.BLOCK_GLASS_BREAK, 0.3f, 1.4f);
        }));
        return true;
    }

    private void freeze(Player p, Location at) {
        g.world().playSound(at, Sound.BLOCK_GLASS_BREAK, 1f, 1.4f);
        g.world().spawnParticle(Particle.SNOWFLAKE, at, 60, 1.3, 1, 1.3, 0.08);
        for (Player o : g.rivals(p)) if (o.getLocation().add(0, 0.9, 0).distanceSquared(at) < 11 && g.hurt(p, o, 1, null)) {
            o.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, 50, 6, true, true));
            o.setFreezeTicks(180);
            g.world().spawnParticle(Particle.BLOCK, o.getLocation().add(0, 1, 0), 25, 0.3, 0.7, 0.3, 0, Material.BLUE_ICE.createBlockData());
        }
    }

    private void sticky(Player p, Location at, Player stuck) {
        ItemDisplay d = g.show(at, "pl_sticky", 0.6f);
        d.setTeleportDuration(2);
        g.world().playSound(at, Sound.BLOCK_SLIME_BLOCK_PLACE, 1f, 0.8f);
        run(31, n -> {
            if (stuck != null && g.fighting(stuck)) d.teleport(stuck.getLocation().add(0, 1.1, 0));
            if (n % 6 == 0) g.world().playSound(d.getLocation(), Sound.BLOCK_NOTE_BLOCK_HAT, 1f, 1f + n * 0.03f);
            if (n < 30) return true;
            Location c = d.getLocation();
            d.remove();
            g.world().playSound(c, Sound.ENTITY_GENERIC_EXPLODE, 0.9f, 1.2f);
            g.world().spawnParticle(Particle.EXPLOSION, c, 3, 0.6, 0.6, 0.6, 0);
            g.world().spawnParticle(Particle.ITEM_SLIME, c, 40, 0.8, 0.8, 0.8, 0.1);
            g.breakPlaced(c, 2.6);
            g.blastHearts(c, 3.5, p, 4);
            List<Player> near = new ArrayList<>(g.rivals(p));
            for (Player o : near) blast(p, o, c);
            // its thrower flies too, without the damage: a bomb under the feet is a jump
            if (g.fighting(p) && p.getLocation().distanceSquared(c) < 12) g.launch(p, flat(p.getLocation().toVector().subtract(c.toVector())).multiply(0.5).setY(0.85));
            return false;
        });
    }

    private void blast(Player p, Player o, Location c) {
        Vector v = o.getLocation().add(0, 0.9, 0).toVector().subtract(c.toVector());
        if (v.length() > 3.8) return;
        if (g.hurt(p, o, 4, null)) g.push(p, o, flat(v).multiply(0.95).setY(0.62), null);
    }

    private void hole(Player p, Location at) {
        ItemDisplay d = g.show(at, "pl_blackhole", 2.2f);
        g.world().playSound(at, Sound.BLOCK_END_PORTAL_SPAWN, 0.5f, 1.8f);
        run(60, n -> {
            if (n % 10 == 0) {
                d.setInterpolationDelay(0);
                d.setInterpolationDuration(10);
                float s = 2.2f + (float) Math.sin(n / 10.0) * 0.4f;
                d.setTransformation(new Transformation(new Vector3f(), new Quaternionf().rotateY(n * 0.16f), new Vector3f(s, s, s), new Quaternionf()));
            }
            g.world().spawnParticle(Particle.PORTAL, at, 25, 0.2, 0.2, 0.2, 3);
            if (n % 8 == 0) g.world().playSound(at, Sound.BLOCK_BEACON_AMBIENT, 1.2f, 0.5f);
            for (Player o : g.rivals(p)) {
                Vector v = at.toVector().subtract(o.getLocation().add(0, 0.8, 0).toVector());
                double len = v.length();
                if (n % 3 != 0 || len > 9 || len < 0.6) continue;
                // pulls harder the closer they are
                g.push(p, o, v.multiply((0.26 + 0.36 * (1 - len / 9)) / len).add(new Vector(0, 0.06, 0)), null);
            }
            if (n < 59) return true;
            d.remove();
            g.world().spawnParticle(Particle.EXPLOSION, at, 2);
            g.world().playSound(at, Sound.ENTITY_GENERIC_EXPLODE, 0.6f, 0.6f);
            return false;
        });
    }

    private void cloak(Player p) {
        p.addPotionEffect(new PotionEffect(PotionEffectType.INVISIBILITY, 120, 0, true, false));
        p.addPotionEffect(new PotionEffect(PotionEffectType.SPEED, 120, 1, true, false));
        g.world().spawnParticle(Particle.CAMPFIRE_COSY_SMOKE, p.getLocation().add(0, 1, 0), 30, 0.5, 0.8, 0.5, 0.02);
        g.world().playSound(p.getLocation(), Sound.ENTITY_ILLUSIONER_MIRROR_MOVE, 1f, 1f);
        long until = System.currentTimeMillis() + 6000;
        cloaked.put(p.getUniqueId(), until);
        run(121, n -> {
            // armour and the weapon in the hand would give them away
            if (cloaked.getOrDefault(p.getUniqueId(), 0L) != until) return false;
            if (!g.fighting(p) || n >= 119) {
                uncloak(p);
                return false;
            }
            if (n % 5 == 0) dress(p, false);
            return true;
        });
    }

    boolean cloaked(Player p) {
        return cloaked.containsKey(p.getUniqueId());
    }

    void uncloak(Player p) {
        if (cloaked.remove(p.getUniqueId()) == null) return;
        p.removePotionEffect(PotionEffectType.INVISIBILITY);
        p.removePotionEffect(PotionEffectType.SPEED);
        dress(p, true);
        g.world().spawnParticle(Particle.POOF, p.getLocation().add(0, 1, 0), 12, 0.3, 0.6, 0.3, 0.02);
    }

    private void dress(Player p, boolean on) {
        Map<EquipmentSlot, ItemStack> m = new HashMap<>();
        for (EquipmentSlot s : new EquipmentSlot[]{EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET, EquipmentSlot.HAND, EquipmentSlot.OFF_HAND}) {
            ItemStack it = p.getInventory().getItem(s);
            m.put(s, on && it != null ? it : ItemStack.empty());
        }
        for (Player o : p.getWorld().getPlayers()) if (o != p) o.sendEquipmentChange(p, m);
    }

    private void jetpack(Player p) {
        g.world().playSound(p.getLocation(), Sound.ITEM_FIRECHARGE_USE, 1f, 0.8f);
        run(50, n -> {
            if (!g.fighting(p)) return false;
            Vector v = p.getLocation().getDirection().multiply(0.78);
            if (p.getLocation().getY() > Pillars.BUILD_TOP + 2) v.setY(Math.min(0, v.getY()));
            else v.setY(v.getY() + 0.12);
            g.launch(p, v);
            Location back = p.getLocation().add(0, 0.8, 0).subtract(flat(p.getLocation().getDirection()).multiply(0.35));
            g.world().spawnParticle(Particle.FLAME, back, 4, 0.12, 0.1, 0.12, 0.02);
            g.world().spawnParticle(Particle.SMOKE, back, 3, 0.12, 0.1, 0.12, 0.02);
            if (n % 5 == 0) g.world().playSound(p.getLocation(), Sound.ENTITY_BLAZE_SHOOT, 0.35f, 1.6f);
            // a soft landing afterwards
            if (n == 49) p.addPotionEffect(new PotionEffect(PotionEffectType.SLOW_FALLING, 30, 0, true, false));
            return true;
        });
    }

    /** The free block on the side of the block that was clicked, or null. */
    private Block beside(Block clicked, BlockFace face) {
        if (clicked == null || face == null) return null;
        Block b = clicked.getRelative(face);
        return b.getType().isAir() && b.getRelative(BlockFace.DOWN).getType().isSolid() && g.canPlace(b.getX(), b.getY(), b.getZ()) ? b : null;
    }

    private boolean turret(Player p, Block clicked, BlockFace face) {
        Block b = beside(clicked, face);
        if (b == null || !b.getWorld().getNearbyEntities(b.getBoundingBox().getCenter().toLocation(b.getWorld()), 0.5, 0.5, 0.5, e -> e instanceof Player).isEmpty()) {
            g.say(p, "<red>" + PlGear.t(p, "Polož ji shora na volný blok.", "Put it on top of a free block."));
            return false;
        }
        Location c = b.getLocation().add(0.5, 0.5, 0.5);
        ItemDisplay d = g.show(c, "pl_turret", 1f);
        d.setTeleportDuration(4);
        long key = PlMaps.key(b.getX(), b.getY(), b.getZ());
        Turret t = new Turret(p.getUniqueId(), d);
        g.change(b).setType(Material.BARRIER, false);
        turrets.put(key, t);
        g.world().playSound(c, Sound.BLOCK_PISTON_EXTEND, 0.8f, 1.5f);
        run(500, n -> {
            if (turrets.get(key) != t) return false;
            if (b.getType() != Material.BARRIER || n >= 499) {
                scrap(key, b);
                return false;
            }
            if (n % 14 != 0) return true;
            Location from = c.clone().add(0, 0.2, 0);
            Player o = g.rivals(p).stream().filter(x -> !cloaked(x) && x.getLocation().distanceSquared(c) < 196 && sees(from, x)).min(Comparator.comparingDouble(x -> x.getLocation().distanceSquared(c))).orElse(null);
            if (o == null) return true;
            Location look = c.clone().setDirection(c.toVector().subtract(o.getEyeLocation().toVector()));
            look.setPitch(0);
            d.teleport(look);
            line(from, o.getLocation().add(0, 1.1, 0), Particle.CRIT, 0.8);
            g.world().playSound(c, Sound.ENTITY_BLAZE_SHOOT, 0.4f, 1.9f);
            if (g.hurt(p, o, 1, null)) g.push(p, o, flat(o.getLocation().toVector().subtract(c.toVector())).multiply(0.42).setY(0.24), null);
            return true;
        });
        return true;
    }

    private boolean sees(Location from, Player o) {
        Vector v = o.getLocation().add(0, 1.1, 0).toVector().subtract(from.toVector());
        double len = v.length();
        if (len < 0.9) return true;
        v.normalize();
        // from just outside its own block
        RayTraceResult r = g.world().rayTraceBlocks(from.clone().add(v.clone().multiply(0.9)), v, len - 0.9, FluidCollisionMode.NEVER, true);
        return r == null;
    }

    private void scrap(long key, Block b) {
        Turret t = turrets.remove(key);
        if (t == null) return;
        t.look.remove();
        if (b.getType() == Material.BARRIER) g.change(b).setType(Material.AIR, false);
        g.world().spawnParticle(Particle.LARGE_SMOKE, b.getLocation().add(0.5, 0.5, 0.5), 12, 0.3, 0.3, 0.3, 0.02);
        g.world().playSound(b.getLocation(), Sound.ENTITY_ITEM_BREAK, 0.8f, 0.8f);
    }

    /** Hitting a turret: three hits break it. True = there was one. */
    boolean hitTurret(Player p, Block b) {
        long key = PlMaps.key(b.getX(), b.getY(), b.getZ());
        Turret t = turrets.get(key);
        if (t == null) return false;
        if (t.owner.equals(p.getUniqueId())) return true;
        g.world().playSound(b.getLocation(), Sound.BLOCK_ANVIL_LAND, 0.4f, 1.7f);
        g.world().spawnParticle(Particle.CRIT, b.getLocation().add(0.5, 0.7, 0.5), 8, 0.2, 0.2, 0.2, 0.1);
        if (--t.hits <= 0) scrap(key, b);
        return true;
    }

    private boolean mine(Player p, Block clicked, BlockFace face) {
        Block b = beside(clicked, face);
        if (b == null) {
            g.say(p, "<red>" + PlGear.t(p, "Polož ji shora na volný blok.", "Put it on top of a free block."));
            return false;
        }
        Location c = b.getLocation().add(0.5, 0.5, 0.5);
        Block under = b.getRelative(BlockFace.DOWN);
        ItemDisplay d = g.show(c, "pl_mine", 0.9f);
        g.world().playSound(c, Sound.BLOCK_TRIPWIRE_CLICK_ON, 0.8f, 1.4f);
        run(Integer.MAX_VALUE, n -> {
            if (!d.isValid() || !under.getType().isSolid()) {
                d.remove();
                return false;
            }
            // a second to get away before it is live
            if (n < 15) return true;
            for (Player o : g.rivals(p)) {
                Location l = o.getLocation();
                if (Math.abs(l.getX() - c.getX()) > 0.8 || Math.abs(l.getZ() - c.getZ()) > 0.8 || Math.abs(l.getY() - b.getY()) > 0.6) continue;
                d.remove();
                g.world().playSound(c, Sound.ENTITY_GENERIC_EXPLODE, 0.8f, 1.5f);
                g.world().spawnParticle(Particle.GUST_EMITTER_SMALL, c, 1);
                if (g.hurt(p, o, 2, null)) g.push(p, o, new Vector(g.rnd.nextDouble(-0.55, 0.55), 1.3, g.rnd.nextDouble(-0.55, 0.55)), null);
                return false;
            }
            return true;
        });
        return true;
    }
}
