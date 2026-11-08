package eu.theredline.core;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.block.Block;
import org.bukkit.entity.Arrow;
import org.bukkit.entity.Mannequin;
import org.bukkit.entity.Player;
import org.bukkit.entity.ThrownPotion;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.PotionMeta;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.potion.PotionType;
import org.bukkit.util.Vector;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Random;

/**
 * The opponent of a Duels match against the AI: a mannequin that plays like a player. It sees where you were a
 * moment ago (its reaction time), walks or sprints at you, strafes, jumps for critical hits, keeps away from the
 * edge, hits within its reach at its own clicking speed and misses now and then, shoots with lead in the archer
 * modes, and heals itself (healing potions, golden apples) when it gets low. The levels only change those
 * numbers - nothing it does is beyond what a player of that level can do.
 */
final class DuelBot {
    /**
     * reaction (ticks it sees late), speed (blocks a tick), reach, miss chance, clicks a second (old combat),
     * attack interval in ms (new combat), aim jitter (degrees), heal below (health), strafes, w-taps, jumps for crits.
     * Hits landed, damage and healing are limited separately: see {@link #hitGap()}, {@link #power()} and {@link #healGap()}.
     */
    enum Level {
        EASY(8, 0.20, 2.6, 0.40, 4, 1000, 14, 5, false, false, false, "<green>"),
        NORMAL(6, 0.235, 2.8, 0.28, 6, 800, 9, 7, true, false, false, "<yellow>"),
        HARD(4, 0.26, 2.95, 0.18, 8, 680, 5, 9, true, true, true, "<gold>"),
        EXPERT(3, 0.275, 3.0, 0.10, 10, 640, 3, 10, true, true, true, "<red>");

        final int reaction, cps, attackMs;
        final double speed, reach, miss, jitter, healAt;
        final boolean strafe, wtap, crits;
        final String color;

        Level(int reaction, double speed, double reach, double miss, int cps, int attackMs, double jitter, double healAt,
              boolean strafe, boolean wtap, boolean crits, String color) {
            this.reaction = reaction;
            this.speed = speed;
            this.reach = reach;
            this.miss = miss;
            this.cps = cps;
            this.attackMs = attackMs;
            this.jitter = jitter;
            this.healAt = healAt;
            this.strafe = strafe;
            this.wtap = wtap;
            this.crits = crits;
            this.color = color;
        }

        String key() {
            return "duels.bot.level." + name().toLowerCase();
        }
    }

    final Mannequin body;
    final Level level;
    private final Duels.Mode mode;
    private final boolean old;
    private final Random rnd = new Random();
    private final Deque<Location> seen = new ArrayDeque<>();
    private long nextAttack, nextHeal, eatingUntil, nextShot, hurtAt, prepUntil;
    private int heals, arrows, strafeDir = 1, strafeTicks, totems;
    private long nextDig, nextJump;
    private boolean buffed;
    private int stuckTicks;
    private Location lastSpot;

    DuelBot(Mannequin body, Level level, Duels.Mode mode, boolean old) {
        this.body = body;
        this.level = level;
        this.mode = mode;
        this.old = old;
        int rank = level.ordinal();
        this.heals = switch (mode) {
            case NODEBUFF -> new int[]{10, 14, 20, 26}[rank];
            case COMBO -> new int[]{3, 5, 8, 12}[rank];
            case GAPPLE -> new int[]{5, 8, 12, 16}[rank];
            case CLASSIC -> new int[]{1, 2, 3, 3}[rank];
            case NETHERITE -> new int[]{3, 5, 8, 12}[rank];
            case MACE -> new int[]{2, 3, 5, 8}[rank];
            default -> 0;
        };
        this.totems = mode == Duels.Mode.NETHERITE ? 2 : 0;
        this.arrows = mode == Duels.Mode.CLASSIC ? 8 : mode == Duels.Mode.ARCHER ? 1000 : 0;
    }

    /** The bot's kit, worn and held (the same as the player's). */
    static void equip(Mannequin m, Duels.Mode mode) {
        var eq = m.getEquipment();
        Material[] set = switch (mode) {
            case NODEBUFF, COMBO, GAPPLE -> new Material[]{Material.DIAMOND_HELMET, Material.DIAMOND_CHESTPLATE, Material.DIAMOND_LEGGINGS, Material.DIAMOND_BOOTS};
            case CLASSIC -> new Material[]{Material.IRON_HELMET, Material.IRON_CHESTPLATE, Material.IRON_LEGGINGS, Material.IRON_BOOTS};
            case ARCHER -> new Material[]{Material.LEATHER_HELMET, Material.LEATHER_CHESTPLATE, Material.LEATHER_LEGGINGS, Material.LEATHER_BOOTS};
            case NETHERITE -> new Material[]{Material.NETHERITE_HELMET, Material.NETHERITE_CHESTPLATE, Material.NETHERITE_LEGGINGS, Material.NETHERITE_BOOTS};
            case MACE -> new Material[]{Material.DIAMOND_HELMET, Material.DIAMOND_CHESTPLATE, Material.DIAMOND_LEGGINGS, Material.DIAMOND_BOOTS};
            default -> null;
        };
        int prot = mode == Duels.Mode.NODEBUFF ? 2 : mode == Duels.Mode.COMBO || mode == Duels.Mode.GAPPLE || mode == Duels.Mode.NETHERITE ? 4 : mode == Duels.Mode.MACE ? 3 : 0;
        if (set != null) {
            ItemStack[] a = new ItemStack[4];
            for (int i = 0; i < 4; i++) {
                a[i] = new ItemStack(set[i]);
                if (prot > 0) a[i].addUnsafeEnchantment(org.bukkit.enchantments.Enchantment.PROTECTION, prot);
            }
            eq.setHelmet(a[0]);
            eq.setChestplate(a[1]);
            eq.setLeggings(a[2]);
            eq.setBoots(a[3]);
        }
        eq.setItemInMainHand(new ItemStack(weapon(mode)));
        if (mode == Duels.Mode.NETHERITE || mode == Duels.Mode.MACE) eq.setItemInOffHand(new ItemStack(Material.SHIELD));
    }

    /** What it holds when it isn't eating or drinking. */
    static Material weapon(Duels.Mode mode) {
        return switch (mode) {
            case SUMO -> Material.AIR;
            case CLASSIC -> Material.IRON_SWORD;
            case ARCHER, BOW_SPLEEF -> Material.BOW;
            case NETHERITE -> Material.NETHERITE_SWORD;
            case MACE -> Material.MACE;
            case SPLEEF -> Material.DIAMOND_SHOVEL;
            default -> Material.DIAMOND_SWORD;
        };
    }

    /** Netherite: a totem saves it from a deadly hit, like a player's. True when one was used. */
    boolean useTotem() {
        if (totems <= 0) return false;
        totems--;
        body.setHealth(Math.min(body.getHealth() + 1, 2));
        body.addPotionEffect(new PotionEffect(PotionEffectType.REGENERATION, 900, 1));
        body.addPotionEffect(new PotionEffect(PotionEffectType.ABSORPTION, 100, 1));
        body.addPotionEffect(new PotionEffect(PotionEffectType.FIRE_RESISTANCE, 800, 0));
        body.getWorld().spawnParticle(Particle.TOTEM_OF_UNDYING, body.getLocation().add(0, 1, 0), 60, 0.4, 0.8, 0.4, 0.4);
        body.getWorld().playSound(body.getLocation(), Sound.ITEM_TOTEM_USE, 1f, 1f);
        return true;
    }

    void hurt() {
        hurtAt = System.currentTimeMillis();
    }

    /** Seconds the player gets to drink before the bot comes: it drinks its own at the same time. */
    static int prepareSeconds(Duels.Mode mode) {
        return switch (mode) {
            case NODEBUFF, COMBO, GAPPLE -> 6;
            case CLASSIC -> 2;
            default -> 0;
        };
    }

    /** The shortest time between two hits that land: nobody lands every hit the moment it becomes possible. */
    private long hitGap() {
        int rank = level.ordinal();
        // combo has almost no hit immunity, so without this limit the clicks alone would decide it within two seconds
        double perSecond = mode == Duels.Mode.COMBO ? new double[]{1.2, 1.8, 2.4, 3.2}[rank] : new double[]{1.2, 1.5, 1.8, 2}[rank];
        return (long) (1000 / perSecond);
    }

    /** Its damage compared to a player's with the same kit. */
    private double power() {
        int rank = level.ordinal();
        return mode == Duels.Mode.COMBO ? new double[]{0.4, 0.5, 0.6, 0.7}[rank] : new double[]{0.7, 0.85, 0.95, 1}[rank];
    }

    /** The shortest time between two heals. */
    private long healGap() {
        int rank = level.ordinal();
        return mode == Duels.Mode.NODEBUFF ? new long[]{2500, 1800, 1200, 900}[rank] : new long[]{12000, 9000, 7000, 5000}[rank];
    }

    /** Getting ready: stands and drinks, until the time is up or the player starts the fight. True while it lasts. */
    private boolean preparing(long now, Player target) {
        if (prepUntil == 0) {
            prepUntil = now + prepareSeconds(mode) * 1000L;
            if (prepareSeconds(mode) > 0) {
                body.getEquipment().setItemInMainHand(new ItemStack(Material.POTION));
                Lang.msg(target, "duels.bot.prepare", prepareSeconds(mode));
            }
        }
        if (now >= prepUntil || hurtAt > 0) {
            if (prepUntil > 0 && prepUntil != Long.MAX_VALUE && prepareSeconds(mode) > 0)
                body.getEquipment().setItemInMainHand(new ItemStack(weapon(mode)));
            prepUntil = Long.MAX_VALUE;
            return false;
        }
        Vector to = target.getLocation().toVector().subtract(body.getLocation().toVector());
        float yaw = (float) Math.toDegrees(Math.atan2(-to.getX(), to.getZ()));
        body.setRotation(yaw, 0);
        body.setBodyYaw(yaw);
        Vector v = body.getVelocity();
        body.setVelocity(v.setX(0).setZ(0));
        if (now / 50 % 8 == 0) body.getWorld().playSound(body.getLocation(), Sound.ENTITY_GENERIC_DRINK, 0.5f, 1f);
        return true;
    }

    void remove() {
        if (body.isValid()) body.remove();
    }

    // ---------------------------------------------------------------- every tick

    void tick(Player target) {
        if (!body.isValid() || target == null || !target.getWorld().equals(body.getWorld())) return;
        long now = System.currentTimeMillis();
        if (prepUntil != Long.MAX_VALUE && preparing(now, target)) return;
        buffs();
        // what the bot "sees": where the player was a few ticks ago
        seen.addLast(target.getLocation().clone());
        while (seen.size() > level.reaction + 1) seen.removeFirst();
        Location tgt = seen.peekFirst();
        Location me = body.getLocation();
        Vector to = tgt.toVector().subtract(me.toVector());
        double dist = Math.hypot(to.getX(), to.getZ());
        Vector fwd = new Vector(to.getX(), 0, to.getZ());
        if (fwd.lengthSquared() < 1e-4) fwd = me.getDirection().setY(0);
        fwd.normalize();
        Vector side = fwd.clone().crossProduct(new Vector(0, 1, 0)).normalize();

        // looking at the player, a little off by its aim
        float yaw = (float) Math.toDegrees(Math.atan2(-to.getX(), to.getZ())) + (float) (rnd.nextGaussian() * level.jitter * 0.3);
        float pitch = (float) -Math.toDegrees(Math.atan2(to.getY() + 0.2, Math.max(0.1, dist)));
        body.setRotation(yaw, pitch);
        body.setBodyYaw(yaw);

        boolean eating = now < eatingUntil;
        boolean archer = mode == Duels.Mode.ARCHER || mode == Duels.Mode.CLASSIC && arrows > 0 && dist > 9 && rnd.nextInt(3) == 0;

        // where to go: archers keep their distance, everyone else closes in and stays in reach
        double want;
        if (mode == Duels.Mode.ARCHER) want = dist < 9 ? -1 : dist > 17 ? 1 : 0;
        else if (mode == Duels.Mode.BOW_SPLEEF) want = dist < 6 ? -0.8 : dist > 11 ? 0.8 : 0;
        else if (mode == Duels.Mode.SPLEEF) want = dist > 3.6 ? 1 : dist < 2.2 ? -0.6 : 0;
        else if (eating) want = dist < 4 ? -0.6 : 0;
        else want = dist > level.reach - 0.3 ? 1 : dist < 1.4 ? -0.5 : 0.25;
        if (level.strafe && dist < 6 && --strafeTicks <= 0) {
            strafeDir = rnd.nextBoolean() ? 1 : -1;
            strafeTicks = 12 + rnd.nextInt(30);
        }
        double sideways = level.strafe && (dist < 6 || mode == Duels.Mode.ARCHER) ? strafeDir * (level == Level.NORMAL ? 0.35 : 0.6) : 0;
        Vector move = fwd.clone().multiply(want).add(side.clone().multiply(sideways));
        // a speed potion works for it too, a little less than for a player (or nobody could ever get away)
        PotionEffect fast = body.getPotionEffect(PotionEffectType.SPEED);
        double pace = level.speed * (fast == null ? 1 : 1 + 0.15 * (fast.getAmplifier() + 1));
        if (move.lengthSquared() > 1e-4) move.normalize().multiply(pace * (eating ? 0.45 : 1));
        // never off the edge: a move that leads over a drop is dropped (and the strafe turns round)
        if (move.lengthSquared() > 0 && !safe(me.clone().add(move.clone().multiply(4)))) {
            strafeDir = -strafeDir;
            Vector back = fwd.clone().multiply(-0.3);
            move = safe(me.clone().add(back.clone().multiply(4))) ? back.normalize().multiply(level.speed * 0.6) : new Vector();
        }
        // after a hit the knockback is the player's: no steering for a moment
        Vector v = body.getVelocity();
        if (now - hurtAt > 350) {
            v.setX(move.getX());
            v.setZ(move.getZ());
        }
        boolean ground = body.isOnGround();
        if (ground) {
            boolean wall = false;
            if (move.lengthSquared() > 1e-6) {
                Block ahead = me.clone().add(move.clone().normalize().multiply(0.8)).getBlock();
                wall = ahead.getType().isSolid() && !ahead.getRelative(0, 1, 0).getType().isSolid();
            }
            boolean crit = level.crits && dist < 3.6 && dist > 1.8 && rnd.nextInt(12) == 0 && mode != Duels.Mode.SUMO && mode != Duels.Mode.BOXING && !mode.spleef();
            if (wall || crit) v.setY(0.42);
            // Mace: now and then a wind charge under its feet, to come down on the player from above
            if (mode == Duels.Mode.MACE && dist < 7 && dist > 2 && now >= nextJump && rnd.nextInt(30) == 0) {
                nextJump = now + new long[]{9000, 7000, 5000, 3500}[level.ordinal()];
                v.setY(1.15);
                body.getWorld().spawnParticle(Particle.GUST, me, 1);
                body.getWorld().playSound(me, Sound.ENTITY_WIND_CHARGE_WIND_BURST, 0.8f, 1f);
            }
        }
        body.setVelocity(v);
        unstick(target, me, dist);

        if (eating) return;
        if (heal(target, now)) return;
        if (mode == Duels.Mode.SPLEEF) dig(target, now, tgt);
        else if (mode == Duels.Mode.BOW_SPLEEF) shootFloor(target, now, tgt, dist);
        else if (archer) shoot(target, now, dist);
        else melee(target, now, dist, fwd);
    }

    /** How often it gets a block of floor, by level. */
    private long digGap() {
        return new long[]{1100, 850, 650, 500}[level.ordinal()] + rnd.nextInt(200);
    }

    /** Spleef: breaks the snow under the player (where it saw them), or next to it when it misses. */
    private void dig(Player target, long now, Location seen) {
        if (now < nextDig) return;
        nextDig = now + digGap();
        Block under = seen.clone().add(0, -0.5, 0).getBlock();
        if (rnd.nextDouble() < level.miss) under = under.getRelative(rnd.nextInt(3) - 1, 0, rnd.nextInt(3) - 1);
        if (under.getType() != Material.SNOW_BLOCK || under.getLocation().add(0.5, 0.5, 0.5).distanceSquared(body.getEyeLocation()) > 4.6 * 4.6) return;
        body.swingMainHand();
        body.getWorld().spawnParticle(Particle.BLOCK, under.getLocation().add(0.5, 0.9, 0.5), 8, 0.3, 0.1, 0.3, under.getBlockData());
        body.getWorld().playSound(under.getLocation(), Sound.BLOCK_SNOW_BREAK, 1f, 1f);
        under.setType(Material.AIR, false);
    }

    /** Bow Spleef: an arrow into the floor where the player will stand. */
    private void shootFloor(Player target, long now, Location seen, double dist) {
        if (now < nextShot) return;
        nextShot = now + new long[]{1900, 1500, 1200, 950}[level.ordinal()] + rnd.nextInt(300);
        Location eye = body.getEyeLocation();
        Vector lead = target.getVelocity().clone().setY(0).multiply(dist / 2.6);
        Vector aim = seen.clone().add(0, -0.4, 0).toVector().add(lead).subtract(eye.toVector());
        double ticks = dist / 2.6;
        aim.setY(aim.getY() + 0.03 * ticks * ticks / 2);
        double err = Math.toRadians(level.jitter * 0.35);
        aim.rotateAroundY(rnd.nextGaussian() * err);
        Arrow a = body.launchProjectile(Arrow.class, aim.normalize().multiply(2.6));
        a.setDamage(0);
        a.setPickupStatus(org.bukkit.entity.AbstractArrow.PickupStatus.DISALLOWED);
        body.swingMainHand();
        body.getWorld().playSound(eye, Sound.ENTITY_ARROW_SHOOT, 1f, 1f);
    }

    /** Stuck far from the player (a wall, a gap it won't cross) for 4 seconds: it comes round to a spot near them. */
    private void unstick(Player target, Location me, double dist) {
        if (++stuckTicks < 80) return;
        stuckTicks = 0;
        boolean stuck = lastSpot != null && lastSpot.getWorld().equals(me.getWorld()) && lastSpot.distanceSquared(me) < 1 && dist > 8 && mode != Duels.Mode.ARCHER;
        lastSpot = me.clone();
        if (!stuck) return;
        Vector dir = me.toVector().subtract(target.getLocation().toVector()).setY(0).normalize().multiply(7);
        Location spot = target.getLocation().add(dir);
        for (int dy = 3; dy >= -5; dy--) {
            Location l = spot.clone().add(0, dy, 0);
            if (l.getBlock().isPassable() && l.clone().add(0, 1, 0).getBlock().isPassable() && l.clone().add(0, -1, 0).getBlock().getType().isSolid()) {
                body.teleport(l);
                return;
            }
        }
    }

    /** Ground under this spot within 4 blocks (the arena or a sumo platform). */
    private static boolean safe(Location l) {
        for (int dy = 0; dy <= 4; dy++) if (l.clone().add(0, -dy, 0).getBlock().getType().isSolid()) return true;
        return false;
    }

    private void buffs() {
        if (buffed) return;
        buffed = true;
        switch (mode) {
            case BOXING -> body.addPotionEffect(new PotionEffect(PotionEffectType.SPEED, PotionEffect.INFINITE_DURATION, 1, false, false));
            case NODEBUFF -> {
                body.addPotionEffect(new PotionEffect(PotionEffectType.SPEED, 20 * 90, 1, false, true));
                body.addPotionEffect(new PotionEffect(PotionEffectType.FIRE_RESISTANCE, 20 * 480, 0, false, true));
            }
            case COMBO, GAPPLE -> {
                body.addPotionEffect(new PotionEffect(PotionEffectType.SPEED, 20 * 90, 1, false, true));
                body.addPotionEffect(new PotionEffect(PotionEffectType.STRENGTH, 20 * 90, mode == Duels.Mode.COMBO ? 1 : 0, false, true));
            }
            default -> {}
        }
    }

    // ---------------------------------------------------------------- fighting

    private double weaponDamage() {
        double base = switch (mode) {
            case SUMO -> 1;
            case CLASSIC -> 6;
            case ARCHER -> 4;
            case NETHERITE -> 8;
            case MACE -> 6 + smash();
            default -> 7;
        };
        int sharp = switch (mode) {
            case NODEBUFF -> 3;
            case COMBO, GAPPLE, NETHERITE -> 5;
            case BOXING -> 1;
            default -> 0;
        };
        base += old ? sharp * 1.25 : sharp > 0 ? 0.5 * sharp + 0.5 : 0;
        PotionEffect str = body.getPotionEffect(PotionEffectType.STRENGTH);
        if (str != null) base += 3 * (str.getAmplifier() + 1);
        return base;
    }

    /** The mace's smash: the further it fell, the harder (4 a block for the first three, then 2, Density on top). */
    private double smash() {
        double fall = body.getFallDistance();
        if (fall < 1.5) return 0;
        double bonus = Math.min(fall, 3) * 4 + Math.max(0, fall - 3) * 2;
        return bonus + fall * 0.5 * 3;
    }

    private void melee(Player target, long now, double dist, Vector fwd) {
        if (mode == Duels.Mode.ARCHER && dist > 3) return;
        double dy = Math.abs(target.getLocation().getY() - body.getLocation().getY());
        if (dist > level.reach + 0.3 || dy > 2.2 || now < nextAttack) return;
        body.swingMainHand();
        nextAttack = now + (old ? (long) (1000.0 / level.cps * (0.75 + rnd.nextDouble() * 0.5)) : level.attackMs + rnd.nextInt(80));
        if (rnd.nextDouble() < level.miss) return;
        // a miss costs a click, a hit that lands the time until the next good one
        nextAttack = Math.max(nextAttack, now + hitGap());
        double dmg = weaponDamage() * power();
        boolean crit = !body.isOnGround() && body.getVelocity().getY() < -0.05;
        if (crit) {
            dmg *= 1.5;
            target.getWorld().spawnParticle(Particle.CRIT, target.getLocation().add(0, 1.2, 0), 10, 0.3, 0.4, 0.3, 0.1);
        }
        target.damage(dmg, body);
        if (mode == Duels.Mode.NODEBUFF) target.setFireTicks(80);
        // a sprint hit (w-tap) and the sumo shove push further
        double push = mode == Duels.Mode.SUMO ? new double[]{0.24, 0.3, 0.36, 0.42}[level.ordinal()] : level.wtap ? 0.18 : 0;
        if (push > 0) target.setVelocity(target.getVelocity().add(fwd.clone().multiply(push).setY(0.08)));
    }

    /** Bow: draws, aims where the player will be (and a little higher for the drop), lets go. */
    private void shoot(Player target, long now, double dist) {
        if (now < nextShot) return;
        nextShot = now + new long[]{2000, 1700, 1400, 1200}[level.ordinal()] + rnd.nextInt(300);
        if (mode == Duels.Mode.CLASSIC) arrows--;
        Location eye = body.getEyeLocation();
        Vector tv = target.getVelocity().clone().setY(0);
        double ticks = dist / 2.8;
        Vector aim = target.getLocation().add(0, 1.1, 0).toVector().add(tv.multiply(ticks)).subtract(eye.toVector());
        aim.setY(aim.getY() + 0.03 * ticks * ticks / 2 + dist * 0.01);
        double err = Math.toRadians(level.jitter * 0.35);
        aim.rotateAroundY(rnd.nextGaussian() * err);
        aim.normalize().setY(aim.getY() + rnd.nextGaussian() * err * 0.6);
        Arrow a = body.launchProjectile(Arrow.class, aim.normalize().multiply(2.8));
        a.setDamage((mode == Duels.Mode.ARCHER ? 3.5 : 2) * power());
        a.setPickupStatus(org.bukkit.entity.AbstractArrow.PickupStatus.DISALLOWED);
        body.swingMainHand();
        body.getWorld().playSound(eye, Sound.ENTITY_ARROW_SHOOT, 1f, 1f);
    }

    /** Low on health: a healing potion at its feet, or a golden apple (eating takes a moment). */
    private boolean heal(Player target, long now) {
        if (heals <= 0 || now < nextHeal) return false;
        double hp = body.getHealth() + body.getAbsorptionAmount();
        boolean gapple = mode == Duels.Mode.GAPPLE || mode == Duels.Mode.COMBO || mode == Duels.Mode.CLASSIC || mode == Duels.Mode.NETHERITE || mode == Duels.Mode.MACE;
        if (hp > level.healAt) return false;
        heals--;
        if (mode == Duels.Mode.NODEBUFF) {
            nextHeal = now + healGap();
            ItemStack pot = new ItemStack(Material.SPLASH_POTION);
            PotionMeta pm = (PotionMeta) pot.getItemMeta();
            pm.setBasePotionType(PotionType.STRONG_HEALING);
            pot.setItemMeta(pm);
            ThrownPotion t = body.launchProjectile(ThrownPotion.class, new Vector(0, -0.6, 0));
            t.setItem(pot);
            return true;
        }
        if (!gapple) return false;
        // eating: slower, no hits, then the apple's effects
        nextHeal = now + healGap();
        eatingUntil = now + 1600;
        body.getEquipment().setItemInMainHand(new ItemStack(mode == Duels.Mode.COMBO ? Material.ENCHANTED_GOLDEN_APPLE : Material.GOLDEN_APPLE));
        body.getWorld().playSound(body.getLocation(), Sound.ENTITY_GENERIC_EAT, 1f, 1f);
        org.bukkit.Bukkit.getScheduler().runTaskLater(org.bukkit.Bukkit.getPluginManager().getPlugin("RedlineCore"), () -> {
            if (!body.isValid()) return;
            boolean god = mode == Duels.Mode.COMBO;
            // Combo: the 1.7/1.8 enchanted apple, the same as the players get (Duels.onNotchApple)
            body.addPotionEffect(new PotionEffect(PotionEffectType.REGENERATION, god ? 600 : 100, god ? 4 : 1));
            body.addPotionEffect(new PotionEffect(PotionEffectType.ABSORPTION, 2400, 0));
            if (god) {
                body.addPotionEffect(new PotionEffect(PotionEffectType.RESISTANCE, 6000, 0));
                body.addPotionEffect(new PotionEffect(PotionEffectType.FIRE_RESISTANCE, 6000, 0));
            }
            body.getEquipment().setItemInMainHand(new ItemStack(weapon(mode)));
            body.getWorld().playSound(body.getLocation(), Sound.ENTITY_PLAYER_BURP, 0.6f, 1f);
        }, 32L);
        return true;
    }
}
