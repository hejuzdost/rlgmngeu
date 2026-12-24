package eu.theredline.core;

import org.bukkit.Bukkit;
import org.bukkit.FluidCollisionMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.block.Block;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.AbstractArrow;
import org.bukkit.entity.Arrow;
import org.bukkit.entity.EnderPearl;
import org.bukkit.entity.HumanEntity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Mannequin;
import org.bukkit.entity.Player;
import org.bukkit.entity.ThrownPotion;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.PotionMeta;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.potion.PotionType;
import org.bukkit.util.BoundingBox;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;

import java.util.Random;
import java.util.function.Predicate;

/**
 * The body of a Duels AI opponent: a mannequin driven by {@link DuelBrain} like a player drives theirs.
 * <ul>
 * <li>It moves only through the keys a player has: every tick the brain's input is added to its velocity the way the
 * vanilla client does it ({@link DuelBrain.Mover}), and the server's own entity physics (gravity, friction, collisions,
 * step-up, knockback) does the rest, the same code that moves a player. No teleporting, no speed of its own.</li>
 * <li>It sees what a player would see: the opponent only in its field of view with nothing in between, and a reaction
 * time late (the brain); behind blocks only what it heard.</li>
 * <li>A swing hits only when the ray from its eyes along its real look meets the opponent's hitbox within 3 blocks with
 * no block in between. Damage, crits, the attack charge (1.9+), sprint knockback and its slow-down are the vanilla ones,
 * with the same kit the player has; armour, immunity and knockback on the player are the server's.</li>
 * <li>It heals with the player's natural regeneration (food held full, as Duels does), potions and apples it actually
 * throws or eats, shoots arrows it draws, blocks with a shield it raises.</li>
 * </ul>
 */
final class DuelBot {

    /** The five levels as the menu shows them. */
    enum Level {
        EASY("<green>"), NORMAL("<yellow>"), HARD("<gold>"), EXPERT("<red>"), MASTER("<dark_purple>");

        final String color;

        Level(String color) {
            this.color = color;
        }

        DuelBrain.Skill skill() {
            return DuelBrain.Skill.values()[ordinal()];
        }

        String key() {
            return "duels.bot.level." + name().toLowerCase();
        }
    }

    /** Field of view a player has on screen (half of it), degrees. */
    private static final double FOV = 70;
    private static final double REACH = 3.0;
    /** Every AI body alive (matches and admin tests), for /duel aistats and bot-on-bot shields. */
    static final java.util.Map<java.util.UUID, DuelBot> LIVE = new java.util.concurrent.ConcurrentHashMap<>();

    final Mannequin body;
    final Level level;
    final DuelBrain brain;
    private final Duels.Mode mode;
    private final boolean old;
    private final Random rnd = new Random();
    private final DuelBrain.Sense sense = new DuelBrain.Sense();
    private final DuelBrain.Control ctl = new DuelBrain.Control();
    private final DuelBrain.Mover mover = new DuelBrain.Mover();
    private final DuelBrain.Hunger hunger = new DuelBrain.Hunger();
    private final DuelBrain.Env env;
    /** The floor of a spleef arena (only those blocks may be dug). */
    private final Predicate<Block> floor;

    private long ticks, prepUntil, hurtAt = -1000, lastSwing = -1000, blockSince = -1, eatStarted = -1, eatManualUntil;
    private boolean prepared, buffed, hurtPending, blocking, eating;
    private double attackTicker = 100;
    private double lastTx = Double.NaN, lastTy, lastTz;
    private boolean losCache;
    private long losAt = -1;
    private int totems;
    private Location lastPos;
    private long stuckSince = -1;
    /**
     * A Roguelike Tower enemy: the game shows it the way round walls ({@link #guide}), slowness slows it, it doesn't
     * regenerate by itself, sets nobody on fire and never teleports.
     */
    boolean tower;
    /** Tower: where to walk now to get to the hero (x, y, z in the world), null when it can manage by itself. */
    double[] guide;
    // statistics (/duels aistats)
    long nanos, thinks, swings, landed;

    DuelBot(Mannequin body, Level level, Duels.Mode mode, boolean old, Location center, Predicate<Block> floor) {
        this.body = body;
        this.level = level;
        this.mode = mode;
        this.old = old;
        this.floor = floor;
        DuelBrain.Style st = DuelBrain.Style.of(mode.name(), old);
        if (center != null) {
            st.hasCenter = true;
            st.centerX = center.getX();
            st.centerZ = center.getZ();
            st.radius = platformRadius(center);
        }
        this.brain = new DuelBrain(level.skill(), st, rnd);
        this.totems = mode == Duels.Mode.NETHERITE ? 2 : 0;
        this.env = new WorldEnv(body.getWorld());
        // a player's walking speed (a living entity starts with a mob's) and nothing that pushes it about
        AttributeInstance speed = body.getAttribute(Attribute.MOVEMENT_SPEED);
        if (speed != null) speed.setBaseValue(0.1);
        // an effect that does nothing keeps it awake when the player is more than 16 blocks away (entity activation range)
        body.addPotionEffect(new PotionEffect(PotionEffectType.LUCK, PotionEffect.INFINITE_DURATION, 0, false, false, false));
        LIVE.put(body.getUniqueId(), this);
    }

    // ---------------------------------------------------------------- the kit

    /** The bot's kit, worn and held: the same as the player's. */
    static void equip(Mannequin m, Duels.Mode mode) {
        var eq = m.getEquipment();
        Material[] set = switch (mode) {
            case NODEBUFF, COMBO, GAPPLE, MACE -> new Material[]{Material.DIAMOND_HELMET, Material.DIAMOND_CHESTPLATE, Material.DIAMOND_LEGGINGS, Material.DIAMOND_BOOTS};
            case CLASSIC -> new Material[]{Material.IRON_HELMET, Material.IRON_CHESTPLATE, Material.IRON_LEGGINGS, Material.IRON_BOOTS};
            case ARCHER -> new Material[]{Material.LEATHER_HELMET, Material.LEATHER_CHESTPLATE, Material.LEATHER_LEGGINGS, Material.LEATHER_BOOTS};
            case NETHERITE -> new Material[]{Material.NETHERITE_HELMET, Material.NETHERITE_CHESTPLATE, Material.NETHERITE_LEGGINGS, Material.NETHERITE_BOOTS};
            default -> null;
        };
        int prot = switch (mode) {
            case NODEBUFF -> 2;
            case COMBO, GAPPLE, NETHERITE -> 4;
            case MACE -> 3;
            default -> 0;
        };
        if (set != null) {
            ItemStack[] a = new ItemStack[4];
            for (int i = 0; i < 4; i++) {
                a[i] = new ItemStack(set[i]);
                if (prot > 0) a[i].addUnsafeEnchantment(Enchantment.PROTECTION, prot);
            }
            eq.setHelmet(a[0]);
            eq.setChestplate(a[1]);
            eq.setLeggings(a[2]);
            eq.setBoots(a[3]);
        }
        eq.setItemInMainHand(new ItemStack(weapon(mode)));
        if (mode == Duels.Mode.NETHERITE || mode == Duels.Mode.MACE) eq.setItemInOffHand(new ItemStack(Material.SHIELD));
    }

    /** What it holds when it isn't eating, drinking or shooting. */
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

    /** Attack damage of what it holds (the player's attribute value: 1 base plus the weapon), Sharpness added (1.9+ rule). */
    private double weaponDamage(boolean axe) {
        if (axe) return 10 + 3;
        double base = switch (mode) {
            case SUMO -> 1;
            case CLASSIC -> 6;
            case ARCHER -> 4; // the wooden sword it takes out at close range
            case NETHERITE -> 8;
            case MACE -> 6;
            case SPLEEF, BOW_SPLEEF -> 1;
            default -> 7;
        };
        return base;
    }

    private double sharpness(boolean axe) {
        if (axe) return 3;
        return switch (mode) {
            case NODEBUFF -> 2;
            case COMBO, GAPPLE, NETHERITE -> 3;
            case BOXING -> 1;
            default -> 0;
        };
    }

    /** Attack speed of what it holds (1.9+ combat): sword 1.6, axe 1.0, mace 0.6, hand 4. */
    private double attackSpeed(boolean axe) {
        if (axe) return 1.0;
        return switch (mode) {
            case SUMO -> 4;
            case MACE -> 0.6;
            case SPLEEF -> 1;
            default -> 1.6;
        };
    }

    /** Seconds the player gets to drink before the bot comes: it drinks its own at the same time. */
    static int prepareSeconds(Duels.Mode mode) {
        return switch (mode) {
            case NODEBUFF, COMBO, GAPPLE -> 6;
            case CLASSIC -> 2;
            default -> 0;
        };
    }

    // ---------------------------------------------------------------- events from Duels

    /** It was hurt (the damage that went through). */
    void hurt(double damage) {
        hurt(damage, true);
    }

    /** {@code hit}: somebody hit it (only then there is knockback to jump against; fire or a fall have none). */
    void hurt(double damage, boolean hit) {
        // a hit its shield took whole
        if (damage <= 0) return;
        hurtAt = ticks;
        hurtPending |= hit;
        hunger.exhaustion += 0.1;
        brain.onHurt(ticks, damage);
    }

    /** A hit on its raised shield by an axe: the shield is down for 5 seconds, as a player's. */
    boolean shieldHitByAxe() {
        if (!shieldUp()) return false;
        body.clearActiveItem();
        blocking = false;
        brain.shieldDisabledUntil = ticks + 100;
        body.getWorld().playSound(body.getLocation(), Sound.ITEM_SHIELD_BREAK, 1f, 1f);
        return true;
    }

    /** Its shield is up and already covers it (5 ticks after raising). */
    boolean shieldUp() {
        return blocking && body.hasActiveItem() && ticks - blockSince >= 5;
    }

    /** Netherite: a totem saves it from a deadly hit, like a player's. True when one was used. */
    boolean useTotem() {
        if (totems <= 0) return false;
        totems--;
        body.setHealth(1);
        for (PotionEffect e : body.getActivePotionEffects()) if (!e.getType().equals(PotionEffectType.LUCK)) body.removePotionEffect(e.getType());
        body.addPotionEffect(new PotionEffect(PotionEffectType.REGENERATION, 900, 1));
        body.addPotionEffect(new PotionEffect(PotionEffectType.ABSORPTION, 100, 1));
        body.addPotionEffect(new PotionEffect(PotionEffectType.FIRE_RESISTANCE, 800, 0));
        // the blow it survived counts as a hit: the usual protection after one
        body.setNoDamageTicks(body.getMaximumNoDamageTicks());
        body.getWorld().spawnParticle(Particle.TOTEM_OF_UNDYING, body.getLocation().add(0, 1, 0), 60, 0.4, 0.8, 0.4, 0.4);
        body.getWorld().playSound(body.getLocation(), Sound.ITEM_TOTEM_USE, 1f, 1f);
        return true;
    }

    void remove() {
        LIVE.remove(body.getUniqueId());
        if (body.isValid()) body.remove();
    }

    long lastSwing() {
        return lastSwing;
    }

    /** Fights at once, without the Duels drinking time and its potions (Roguelike Tower enemies). */
    void skipPreparation() {
        prepared = true;
        buffed = true;
    }

    // ---------------------------------------------------------------- every tick

    /**
     * One tick. {@code targetSwingTick}: the server tick the opponent last swung its arm, as the game shows
     * it (an arm swing is visible to everyone).
     */
    void tick(LivingEntity target, long targetSwingTick) {
        ticks = Bukkit.getCurrentTick();
        if (!body.isValid() || target == null || !target.isValid() || !target.getWorld().equals(body.getWorld())) return;
        long t0 = System.nanoTime();
        if (!prepared) {
            if (preparing(target)) return;
            prepared = true;
        }
        buffs();
        Location me = body.getLocation();
        Vector vel = body.getVelocity();
        double[] v = {vel.getX(), vel.getY(), vel.getZ()};
        boolean ground = body.isOnGround();

        // a hit has just landed (its knockback is in the velocity already): the jump reset comes now, before it moves
        if (hurtPending) {
            hurtPending = false;
            if (brain.reactToHit(ticks, ground)) mover.jump(me.getYaw(), ground, v);
        }

        see(target, targetSwingTick, me, v, ground);
        brain.think(sense, env, ctl);
        if (tower) follow(target, me, ground);

        body.setRotation(ctl.yaw, ctl.pitch);
        boolean using = body.hasActiveItem() || ticks < eatManualUntil;
        actions(target, me, v);
        // after a meal: back to the weapon (and the Combo apple's 1.8 effects, as the players get them)
        if (eating) {
            if (eatManualUntil > 0) {
                if (ticks >= eatManualUntil) {
                    appleEffects();
                    finishEating();
                }
            } else if (!body.hasActiveItem()) finishEating();
            else if (ticks - eatStarted > 60) {
                body.clearActiveItem();
                appleEffects();
                finishEating();
            }
        }
        if (blocking && !body.hasActiveItem()) blocking = false;

        // the legs: the player's keys turned into movement, then the server's physics
        int speedAmp = amp(PotionEffectType.SPEED), jumpAmp = amp(PotionEffectType.JUMP_BOOST);
        mover.water = body.isInWater();
        // over its waist in water it swims up, as a player holding space
        if (mover.water && me.clone().add(0, 0.6, 0).getBlock().getType() == Material.WATER) v[1] += 0.04;
        boolean jumped = mover.apply(ctl, ctl.yaw, ground, using || blocking, speedAmp, jumpAmp, v);
        if (jumped) hunger.exhaustion += mover.sprinting ? 0.2 : 0.05;
        if (mover.sprinting && lastPos != null && lastPos.getWorld() == me.getWorld()) hunger.exhaustion += 0.1 * Math.hypot(me.getX() - lastPos.getX(), me.getZ() - lastPos.getZ());

        // the hands
        attackTicker++;
        if (ctl.attack) swing(target, v);
        body.setVelocity(new Vector(v[0], v[1], v[2]));

        // natural regeneration with a full food bar, as the player has it
        if (!tower) {
            double max = maxHealth(), heal = hunger.tick(body.getHealth(), max);
            if (heal > 0 && body.getHealth() > 0) body.setHealth(Math.min(max, body.getHealth() + heal));
            lastResort(target, me);
        }
        lastPos = me;
        nanos += System.nanoTime() - t0;
        thinks++;
    }

    /**
     * Tower: the way round what stands between it and the hero (the brain is made for open arenas), a head that turns to
     * a hero it lost sight of, and slowness on its legs.
     */
    private void follow(LivingEntity target, Location me, boolean ground) {
        boolean busy = body.hasActiveItem() || ticks < eatManualUntil || ctl.action != DuelBrain.Action.NONE;
        if (guide != null && !busy) {
            double dx = guide[0] - me.getX(), dz = guide[2] - me.getZ();
            float want = DuelBrain.yawOf(dx, dz);
            ctl.yaw = turn(me.getYaw(), want, 40);
            ctl.pitch = 5;
            ctl.strafe = 0;
            ctl.attack = false;
            // first the turn, then the run
            ctl.forward = Math.abs(DuelBrain.wrap(want - ctl.yaw)) < 50 ? 1 : 0;
            ctl.sprint = ctl.forward > 0 && Math.hypot(dx, dz) > 1.2;
            double r = Math.toRadians(ctl.yaw);
            ctl.jump = ground && ctl.forward > 0 && env.blocked(me.getX() - Math.sin(r) * 0.7, me.getY(), me.getZ() + Math.cos(r) * 0.7);
        } else if (guide == null && !sense.visible && !busy) {
            Location tl = target.getLocation();
            ctl.yaw = turn(me.getYaw(), DuelBrain.yawOf(tl.getX() - me.getX(), tl.getZ() - me.getZ()), 30);
            ctl.pitch = 0;
        }
        int slow = amp(PotionEffectType.SLOWNESS);
        if (slow >= 0) {
            double k = Math.max(0.2, 1 - 0.2 * (slow + 1));
            ctl.forward *= k;
            ctl.strafe *= k;
            ctl.sprint = false;
        }
    }

    private static float turn(float from, float to, float most) {
        return from + (float) DuelBrain.clamp(DuelBrain.wrap(to - from), -most, most);
    }

    private int amp(PotionEffectType type) {
        PotionEffect e = body.getPotionEffect(type);
        return e == null ? -1 : e.getAmplifier();
    }

    private double maxHealth() {
        AttributeInstance a = body.getAttribute(Attribute.MAX_HEALTH);
        return a == null ? 20 : a.getValue();
    }

    /** What it knows this tick: itself, and the opponent only as a player would see (or hear) them. */
    private void see(LivingEntity target, long targetSwingTick, Location me, double[] v, boolean ground) {
        DuelBrain.Sense s = sense;
        s.tick = ticks;
        s.x = me.getX();
        s.y = me.getY();
        s.z = me.getZ();
        s.vx = v[0];
        s.vy = v[1];
        s.vz = v[2];
        s.yaw = me.getYaw();
        s.pitch = me.getPitch();
        s.onGround = ground;
        s.sprinting = mover.sprinting;
        s.usingItem = body.hasActiveItem() && !blocking || ticks < eatManualUntil;
        s.blocking = blocking;
        s.health = body.getHealth();
        s.maxHealth = maxHealth();
        s.absorption = body.getAbsorptionAmount();
        s.cooldown = charge(false);
        s.hurtAgo = (int) Math.min(1000, ticks - hurtAt);

        Location tl = target.getLocation();
        double tvx = 0, tvy = 0, tvz = 0;
        if (!Double.isNaN(lastTx)) {
            tvx = tl.getX() - lastTx;
            tvy = tl.getY() - lastTy;
            tvz = tl.getZ() - lastTz;
            // a teleport isn't movement
            if (tvx * tvx + tvz * tvz > 9) tvx = tvz = 0;
        }
        lastTx = tl.getX();
        lastTy = tl.getY();
        lastTz = tl.getZ();
        double dx = tl.getX() - me.getX(), dz = tl.getZ() - me.getZ(), dist = Math.hypot(dx, dz);
        boolean inView = Math.abs(DuelBrain.wrap(DuelBrain.yawOf(dx, dz) - me.getYaw())) <= FOV || dist < 1.2;
        s.visible = inView && dist < 64 && lineOfSight(target, me);
        if (s.visible) {
            s.tx = tl.getX();
            s.ty = tl.getY();
            s.tz = tl.getZ();
            s.tvx = tvx;
            s.tvy = tvy;
            s.tvz = tvz;
            s.tyaw = tl.getYaw();
            s.tOnGround = target.isOnGround();
            s.tSwing = targetSwingTick >= ticks - 1;
            s.tHurt = target.getNoDamageTicks() > target.getMaximumNoDamageTicks() / 2;
            s.tUsing = target.hasActiveItem();
            s.tSprint = target instanceof Player p && p.isSprinting();
            s.tBlocking = target instanceof HumanEntity h && h.isBlocking();
            s.tBow = target.hasActiveItem() && target.getActiveItem().getType() == Material.BOW;
        }
        // out of sight it still hears: hits, swings, running feet (a rough position)
        boolean noisy = targetSwingTick >= ticks - 1 || hurtAt == ticks - 1 || target instanceof Player p && p.isSprinting() && ticks % 8 == 0;
        s.heard = !s.visible && dist < 14 && noisy;
        if (s.heard) {
            s.hx = tl.getX() + rnd.nextGaussian() * 1.5;
            s.hy = tl.getY();
            s.hz = tl.getZ() + rnd.nextGaussian() * 1.5;
        }
    }

    /** Blocks between its eyes and the opponent's eyes or middle (a ray every 2 ticks is plenty). */
    private boolean lineOfSight(LivingEntity target, Location me) {
        if (ticks - losAt < 2) return losCache;
        losAt = ticks;
        Location eye = body.getEyeLocation();
        losCache = clear(eye, target.getEyeLocation()) || clear(eye, target.getLocation().add(0, 0.9, 0));
        return losCache;
    }

    private boolean clear(Location from, Location to) {
        Vector d = to.toVector().subtract(from.toVector());
        double len = d.length();
        if (len < 0.1) return true;
        return from.getWorld().rayTraceBlocks(from, d.multiply(1 / len), len, FluidCollisionMode.NEVER, true) == null;
    }

    /** The attack charge (1.9+): ticks since the last swing over the time a full charge takes; always full in 1.8 combat. */
    private double charge(boolean axe) {
        if (old && !mode.modernOnly) return 1;
        return DuelBrain.clamp((attackTicker + 0.5) / (20 / attackSpeed(axe)), 0, 1);
    }

    // ---------------------------------------------------------------- the hands

    private void swing(LivingEntity target, double[] v) {
        boolean axe = ctl.axe && mode == Duels.Mode.NETHERITE;
        if (axe) body.getEquipment().setItemInMainHand(new ItemStack(Material.NETHERITE_AXE));
        // close range in Archer: the wooden sword (the player has one too)
        if (mode == Duels.Mode.ARCHER && body.getEquipment().getItemInMainHand().getType() != Material.WOODEN_SWORD)
            body.getEquipment().setItemInMainHand(new ItemStack(Material.WOODEN_SWORD));
        body.swingMainHand();
        lastSwing = ticks;
        swings++;
        double s = charge(axe);
        attackTicker = 0;
        hunger.exhaustion += 0.1;
        Location eye = body.getEyeLocation();
        Vector dir = eye.getDirection();
        BoundingBox box = target.getBoundingBox();
        RayTraceResult r = box.rayTrace(eye.toVector(), dir, REACH);
        boolean contact = false;
        if (r != null) {
            double d = r.getHitPosition().distance(eye.toVector());
            contact = d <= REACH && eye.getWorld().rayTraceBlocks(eye, dir, d, FluidCollisionMode.NEVER, true) == null;
        }
        if (!contact) {
            brain.onSwing(ticks, false, false, 0, false, false);
            if (axe) body.getEquipment().setItemInMainHand(new ItemStack(weapon(mode)));
            return;
        }
        // an axe on a raised shield takes it out for 5 seconds (the hit itself is blocked)
        DuelBot other = LIVE.get(target.getUniqueId());
        if (axe && other != null && other.shieldHitByAxe()) {
            brain.onSwing(ticks, true, false, 0, false, false);
            body.getEquipment().setItemInMainHand(new ItemStack(weapon(mode)));
            return;
        }
        if (axe && target instanceof Player p && p.isBlocking() && p.getLocation().getDirection().setY(0).dot(body.getLocation().toVector().subtract(p.getLocation().toVector()).setY(0)) > 0) {
            p.setCooldown(Material.SHIELD, 100);
            p.clearActiveItem();
            p.getWorld().playSound(p.getLocation(), Sound.ITEM_SHIELD_BREAK, 1f, 1f);
            brain.onSwing(ticks, true, false, 0, false, false);
            body.getEquipment().setItemInMainHand(new ItemStack(weapon(mode)));
            return;
        }
        // vanilla Player.attack: the weapon (and Strength) scaled by the charge, Sharpness by the charge, x1.5 for a crit
        double base = weaponDamage(axe);
        PotionEffect str = body.getPotionEffect(PotionEffectType.STRENGTH);
        if (str != null) base += 3 * (str.getAmplifier() + 1);
        double ench = sharpness(axe);
        base *= 0.2 + s * s * 0.8;
        ench *= s;
        boolean strong = s > 0.9;
        boolean sprintHit = mover.sprinting && strong;
        boolean crit = strong && body.getFallDistance() > 0 && !body.isOnGround() && !mover.sprinting && mode != Duels.Mode.SUMO && !mode.spleef();
        if (crit) base *= 1.5;
        // the mace: the further it fell, the harder (+4 a block for the first 3, +2 for the next 5, +1 beyond), Density 3 adds 1.5 a block
        if (mode == Duels.Mode.MACE && body.getFallDistance() >= 1.5) {
            double fall = body.getFallDistance();
            base += Math.min(fall, 3) * 4 + Math.min(Math.max(0, fall - 3), 5) * 2 + Math.max(0, fall - 8) + fall * 1.5;
            body.setFallDistance(0);
            body.getWorld().playSound(body.getLocation(), Sound.ITEM_MACE_SMASH_GROUND, 1f, 1f);
            target.getWorld().spawnParticle(Particle.DUST_PILLAR, target.getLocation(), 20, 0.4, 0.1, 0.4, Material.STONE.createBlockData());
        }
        double dmg = base + ench;
        net.minecraft.server.level.ServerPlayer hit = target instanceof org.bukkit.craftbukkit.entity.CraftPlayer cp ? cp.getHandle() : null;
        net.minecraft.world.phys.Vec3 motion = hit == null ? null : hit.getDeltaMovement();
        int before = target.getNoDamageTicks();
        double hpBefore = target.getHealth() + target.getAbsorptionAmount();
        target.damage(dmg, body);
        // it counted when the target's hurt immunity started again (a full hit) or its health went down (over immunity)
        boolean full = target.getNoDamageTicks() == target.getMaximumNoDamageTicks() && before <= target.getMaximumNoDamageTicks() / 2;
        boolean registered = full || target.getHealth() + target.getAbsorptionAmount() < hpBefore;
        if (registered) {
            landed++;
            if (crit) target.getWorld().spawnParticle(Particle.CRIT, target.getLocation().add(0, 1.2, 0), 12, 0.3, 0.4, 0.3, 0.1);
            if (sprintHit) {
                // the extra knockback of a sprinting hit, and the attacker slows down and stops sprinting
                double yr = Math.toRadians(body.getLocation().getYaw());
                target.knockback(0.5, Math.sin(yr), -Math.cos(yr));
                mover.sprintHit(v);
            }
            if (mode == Duels.Mode.NODEBUFF && !tower) target.setFireTicks(Math.max(target.getFireTicks(), 160));
        }
        if (hit != null) sendKnockback((Player) target, hit, motion);
        brain.onSwing(ticks, true, registered, mode == Duels.Mode.SUMO || mode == Duels.Mode.BOXING ? 1 : dmg, crit && registered, sprintHit && registered);
        if (axe) body.getEquipment().setItemInMainHand(new ItemStack(weapon(mode)));
    }

    /**
     * The end of vanilla Player.attack against a player: the knockback goes to their client at once and the server's own
     * copy of their movement goes back to what it was. Without this the server (which doesn't move players itself) kept
     * the push of every hit and added half of it to the next one: each hit of a combo threw the player further and higher.
     */
    private static void sendKnockback(Player p, net.minecraft.server.level.ServerPlayer hit, net.minecraft.world.phys.Vec3 motion) {
        if (!hit.syncVelocity) return;
        Vector push = p.getVelocity();
        org.bukkit.event.player.PlayerVelocityEvent ev = new org.bukkit.event.player.PlayerVelocityEvent(p, push.clone());
        if (ev.callEvent()) {
            if (!ev.getVelocity().equals(push)) p.setVelocity(ev.getVelocity());
            hit.connection.send(new net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket(hit));
        }
        hit.syncVelocity = false;
        hit.setDeltaMovement(motion);
    }

    /** {@code v}: its velocity this tick, written back to the body after the legs and hands are done. */
    private void actions(LivingEntity target, Location me, double[] v) {
        var eq = body.getEquipment();
        switch (ctl.action) {
            case POT -> {
                // a splash potion straight down at its feet (it looks down first), with its own movement
                ItemStack pot = new ItemStack(Material.SPLASH_POTION);
                PotionMeta pm = (PotionMeta) pot.getItemMeta();
                pm.setBasePotionType(PotionType.STRONG_HEALING);
                pot.setItemMeta(pm);
                Vector d = dirOf(ctl.yaw, Math.max(-90, ctl.pitch - 20)).multiply(0.5).add(body.getVelocity().setY(body.isOnGround() ? 0 : body.getVelocity().getY()));
                ThrownPotion tp = body.launchProjectile(ThrownPotion.class, d);
                tp.setItem(pot);
                body.swingMainHand();
                body.getWorld().playSound(me, Sound.ENTITY_SPLASH_POTION_THROW, 0.6f, 1f);
            }
            case EAT -> {
                // whatever it holds up goes down first (a raised shield or a drawn bow keeps the hands busy)
                if (body.hasActiveItem()) body.clearActiveItem();
                blocking = false;
                eq.setItemInMainHand(new ItemStack(mode == Duels.Mode.COMBO ? Material.ENCHANTED_GOLDEN_APPLE : Material.GOLDEN_APPLE));
                body.startUsingItem(EquipmentSlot.HAND);
                eating = true;
                eatStarted = ticks;
                // (if the server won't let a mannequin eat, it eats on a timer of the same 1.6 s)
                if (!body.hasActiveItem()) eatManualUntil = ticks + 32;
            }
            case DRAW -> {
                if (body.hasActiveItem()) body.clearActiveItem();
                blocking = false;
                if (eq.getItemInMainHand().getType() != Material.BOW) eq.setItemInMainHand(bow());
                body.startUsingItem(EquipmentSlot.HAND);
            }
            case RELEASE -> {
                body.clearActiveItem();
                double power = DuelBrain.power(ctl.drawn);
                if (power >= 0.1) {
                    Vector d = dirOf(ctl.yaw, ctl.pitch).multiply(power * 3).add(body.getVelocity().setY(body.isOnGround() ? 0 : body.getVelocity().getY()));
                    Arrow a = body.launchProjectile(Arrow.class, d);
                    a.setDamage(mode == Duels.Mode.BOW_SPLEEF ? 0 : mode == Duels.Mode.ARCHER ? 2 + 1.5 : 2);
                    a.setCritical(power >= 1);
                    a.setWeapon(bow());
                    a.setPickupStatus(AbstractArrow.PickupStatus.DISALLOWED);
                    body.getWorld().playSound(me, Sound.ENTITY_ARROW_SHOOT, 1f, 1f / (rnd.nextFloat() * 0.4f + 1.2f) + (float) power * 0.5f);
                }
            }
            case SHIELD_UP -> {
                if (eq.getItemInOffHand().getType() == Material.SHIELD && !body.hasActiveItem()) {
                    body.startUsingItem(EquipmentSlot.OFF_HAND);
                    blocking = true;
                    blockSince = ticks;
                }
            }
            case SHIELD_DOWN -> {
                body.clearActiveItem();
                blocking = false;
                if (mode == Duels.Mode.CLASSIC && eq.getItemInMainHand().getType() == Material.BOW) eq.setItemInMainHand(new ItemStack(weapon(mode)));
            }
            case PEARL -> {
                Vector d = dirOf(ctl.yaw, ctl.pitch).multiply(1.5).add(body.getVelocity().setY(0));
                body.launchProjectile(EnderPearl.class, d);
                body.swingMainHand();
                body.getWorld().playSound(me, Sound.ENTITY_ENDER_PEARL_THROW, 0.6f, 0.5f);
            }
            case WIND_JUMP -> {
                // a wind charge at its own feet: up it goes, to come down on the opponent with the mace
                if (body.isOnGround()) {
                    v[1] = 1.15;
                    body.getWorld().spawnParticle(Particle.GUST, me, 1);
                    body.getWorld().playSound(me, Sound.ENTITY_WIND_CHARGE_WIND_BURST, 0.8f, 1f);
                    body.swingOffHand();
                }
            }
            case DIG -> dig(me);
            default -> {}
        }
        // Classic: the bow stays in hand between shots, the sword comes out when it is done shooting
        if (mode == Duels.Mode.CLASSIC && ctl.action == DuelBrain.Action.NONE && !body.hasActiveItem() && eq.getItemInMainHand().getType() == Material.BOW
                && (ctl.attack || brain.state != DuelBrain.State.KITE || brain.arrowsLeft <= 0)) eq.setItemInMainHand(new ItemStack(weapon(mode)));
        // Archer: the bow again once it is out of melee range
        if (mode == Duels.Mode.ARCHER && ctl.action == DuelBrain.Action.NONE && !body.hasActiveItem()
                && eq.getItemInMainHand().getType() == Material.WOODEN_SWORD && target.getLocation().distanceSquared(me) > 16) eq.setItemInMainHand(bow());
    }

    private ItemStack bow() {
        ItemStack b = new ItemStack(Material.BOW);
        if (mode == Duels.Mode.ARCHER) b.addUnsafeEnchantment(Enchantment.PUNCH, 1);
        return b;
    }

    /** A golden apple's effects (vanilla), when the server didn't finish the meal for it. */
    private void appleEffects() {
        body.addPotionEffect(new PotionEffect(PotionEffectType.REGENERATION, 100, 1));
        body.addPotionEffect(new PotionEffect(PotionEffectType.ABSORPTION, 2400, 0));
    }

    private void finishEating() {
        eatManualUntil = 0;
        eating = false;
        body.getEquipment().setItemInMainHand(new ItemStack(weapon(mode)));
        if (mode == Duels.Mode.COMBO) {
            // the 1.8 enchanted apple, the same as the players get (Duels.onNotchApple)
            body.removePotionEffect(PotionEffectType.REGENERATION);
            body.removePotionEffect(PotionEffectType.ABSORPTION);
            body.addPotionEffect(new PotionEffect(PotionEffectType.REGENERATION, 30 * 20, 4));
            body.addPotionEffect(new PotionEffect(PotionEffectType.ABSORPTION, 120 * 20, 0));
            body.addPotionEffect(new PotionEffect(PotionEffectType.RESISTANCE, 300 * 20, 0));
            body.addPotionEffect(new PotionEffect(PotionEffectType.FIRE_RESISTANCE, 300 * 20, 0));
        }
        body.getWorld().playSound(body.getLocation(), Sound.ENTITY_PLAYER_BURP, 0.6f, 1f);
    }

    /** Spleef: the shovel on the block it looks at, if that is the arena's snow floor within reach. */
    private void dig(Location me) {
        Location eye = body.getEyeLocation();
        RayTraceResult r = eye.getWorld().rayTraceBlocks(eye, eye.getDirection(), 4.5, FluidCollisionMode.NEVER, true);
        body.swingMainHand();
        if (r == null || r.getHitBlock() == null) return;
        Block b = r.getHitBlock();
        if (floor == null || !floor.test(b)) return;
        b.getWorld().spawnParticle(Particle.BLOCK, b.getLocation().add(0.5, 0.9, 0.5), 8, 0.3, 0.1, 0.3, b.getBlockData());
        b.getWorld().playSound(b.getLocation(), Sound.BLOCK_SNOW_BREAK, 1f, 1f);
        b.setType(Material.AIR, false);
    }

    private static Vector dirOf(float yaw, float pitch) {
        double y = Math.toRadians(yaw), p = Math.toRadians(pitch);
        return new Vector(-Math.sin(y) * Math.cos(p), -Math.sin(p), Math.cos(y) * Math.cos(p));
    }

    // ---------------------------------------------------------------- before the fight

    /** Getting ready: stands and drinks, until the time is up or the player starts the fight. True while it lasts. */
    private boolean preparing(LivingEntity target) {
        int secs = prepareSeconds(mode);
        if (prepUntil == 0) {
            prepUntil = ticks + secs * 20L;
            if (secs > 0) {
                body.getEquipment().setItemInMainHand(new ItemStack(Material.POTION));
                if (target instanceof Player p) Lang.msg(p, "duels.bot.prepare", secs);
            }
        }
        if (ticks >= prepUntil || hurtAt > 0) {
            if (secs > 0) body.getEquipment().setItemInMainHand(new ItemStack(weapon(mode)));
            return false;
        }
        Vector to = target.getLocation().toVector().subtract(body.getLocation().toVector());
        body.setRotation(DuelBrain.yawOf(to.getX(), to.getZ()), 10);
        if (ticks % 8 == 0 && secs > 0) body.getWorld().playSound(body.getLocation(), Sound.ENTITY_GENERIC_DRINK, 0.5f, 1f);
        return true;
    }

    /** The potions it drank before the fight (the same the player has in the kit). */
    private void buffs() {
        if (buffed) return;
        buffed = true;
        switch (mode) {
            case BOXING -> body.addPotionEffect(new PotionEffect(PotionEffectType.SPEED, PotionEffect.INFINITE_DURATION, 1, false, false));
            case NODEBUFF -> {
                body.addPotionEffect(new PotionEffect(PotionEffectType.SPEED, 20 * 90, 1, false, true));
                body.addPotionEffect(new PotionEffect(PotionEffectType.FIRE_RESISTANCE, 20 * 480, 0, false, true));
            }
            case COMBO -> {
                body.addPotionEffect(new PotionEffect(PotionEffectType.SPEED, 20 * 90, 1, false, true));
                body.addPotionEffect(new PotionEffect(PotionEffectType.STRENGTH, 20 * 90, 1, false, true));
            }
            case GAPPLE -> {
                body.addPotionEffect(new PotionEffect(PotionEffectType.SPEED, 20 * 90, 0, false, true));
                body.addPotionEffect(new PotionEffect(PotionEffectType.STRENGTH, 20 * 90, 0, false, true));
            }
            default -> {}
        }
    }

    // ---------------------------------------------------------------- when nothing else helps

    /**
     * Stuck for 15 seconds far from the player (a pit it can't climb out of, a gap it won't jump) while the player can't
     * see it: it comes round to a spot near them. The brain's own way round obstacles handles everything else; this is
     * only so a match can never hang.
     */
    private void lastResort(LivingEntity target, Location me) {
        if (lastPos == null || lastPos.getWorld() != me.getWorld() || lastPos.distanceSquared(me) > 0.0025 || mode.spleef() || mode == Duels.Mode.SUMO) {
            stuckSince = -1;
            return;
        }
        if (stuckSince < 0) stuckSince = ticks;
        if (ticks - stuckSince < 300 || me.distanceSquared(target.getLocation()) < 64) return;
        if (target instanceof Player p && p.hasLineOfSight(body)) return;
        stuckSince = -1;
        Vector dir = me.toVector().subtract(target.getLocation().toVector()).setY(0);
        if (dir.lengthSquared() < 0.01) return;
        Location spot = target.getLocation().add(dir.normalize().multiply(7));
        for (int dy = 3; dy >= -5; dy--) {
            Location l = spot.clone().add(0, dy, 0);
            if (l.getBlock().isPassable() && l.clone().add(0, 1, 0).getBlock().isPassable() && l.clone().add(0, -1, 0).getBlock().getType().isSolid()) {
                body.teleport(l);
                return;
            }
        }
    }

    /** How far the platform under the middle goes (sumo, spleef): a player sees its edge. */
    private static double platformRadius(Location c) {
        World w = c.getWorld();
        double sum = 0;
        int n = 0;
        for (int i = 0; i < 16; i++) {
            double a = i * Math.PI / 8;
            double r = 0;
            while (r < 30 && WorldEnv.ground(w, c.getX() + Math.cos(a) * (r + 0.5), c.getY(), c.getZ() + Math.sin(a) * (r + 0.5))) r += 0.5;
            sum += r;
            n++;
        }
        return n == 0 ? 0 : sum / n;
    }

    /** The blocks around it, for the brain. */
    private static final class WorldEnv implements DuelBrain.Env {
        private final World w;

        WorldEnv(World w) {
            this.w = w;
        }

        /** Something to stand on within 3 blocks under this point. */
        static boolean ground(World w, double x, double y, double z) {
            int bx = (int) Math.floor(x), bz = (int) Math.floor(z), by = (int) Math.floor(y - 0.01);
            if (!w.isChunkLoaded(bx >> 4, bz >> 4)) return true;
            for (int dy = 0; dy <= 3; dy++) {
                Block b = w.getBlockAt(bx, by - dy, bz);
                if (b.getType().isSolid() || !b.isPassable()) return true;
            }
            return false;
        }

        @Override
        public boolean support(double x, double y, double z) {
            return ground(w, x, y, z);
        }

        /** A block at its feet higher than a step (0.6): it needs a jump. */
        @Override
        public boolean blocked(double x, double y, double z) {
            int bx = (int) Math.floor(x), bz = (int) Math.floor(z), by = (int) Math.floor(y + 0.01);
            if (!w.isChunkLoaded(bx >> 4, bz >> 4)) return false;
            Block b = w.getBlockAt(bx, by, bz);
            if (b.isPassable()) return false;
            double top = b.getBoundingBox().getMaxY();
            return top - y > 0.6 && w.getBlockAt(bx, by + 1, bz).isPassable() && w.getBlockAt(bx, by + 2, bz).isPassable();
        }

        /** Two blocks high: no way over. */
        @Override
        public boolean wall(double x, double y, double z) {
            int bx = (int) Math.floor(x), bz = (int) Math.floor(z), by = (int) Math.floor(y + 0.01);
            if (!w.isChunkLoaded(bx >> 4, bz >> 4)) return false;
            return !w.getBlockAt(bx, by + 1, bz).isPassable() && (!w.getBlockAt(bx, by, bz).isPassable() || !w.getBlockAt(bx, by + 2, bz).isPassable());
        }
    }
}
