package eu.theredline.core;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;

/**
 * Offline duel simulator for the Duels AI. It runs the very same {@link DuelBrain} as the server against scripted
 * "human" archetypes and against itself, in a copy of the vanilla rules that decide a duel:
 * player movement (ground/air acceleration, friction, gravity, sprint and sprint jump, jump delay, item slow-down),
 * melee by a ray from the eyes to the hitbox within 3 blocks, hurt immunity (half of max no-damage ticks, damage
 * overflow), knockback (0.4 base, +0.5 sprint hit, knockback resistance, attacker slow-down), attack charge (1.9+),
 * crits (falling, not sprinting), armour, toughness and Protection, absorption, regeneration, natural regeneration with
 * a full food bar, splash healing with distance, golden apples, arrows (gravity and drag), shields, totems, pearls.
 * <p>
 * Not in the game's server, so it can run thousands of fights. Nothing in it is used by the plugin.
 * Build and run: see plugin-src/sim/run-sim.ps1.
 */
public final class DuelSim {

    // ================================================================ the arena

    static final class World implements DuelBrain.Env {
        boolean round;
        double radius = 7;
        /** Pillars: minX, minZ, maxX, maxZ, height. */
        final List<double[]> boxes = new ArrayList<>();

        @Override
        public boolean support(double x, double y, double z) {
            return !round || Math.hypot(x, z) <= radius + 0.3;
        }

        @Override
        public boolean blocked(double x, double y, double z) {
            return solidAt(x, y + 0.1, z);
        }

        @Override
        public boolean wall(double x, double y, double z) {
            return solidAt(x, y + 1.1, z);
        }

        boolean solidAt(double x, double y, double z) {
            for (double[] b : boxes) if (x >= b[0] && x <= b[2] && z >= b[1] && z <= b[3] && y >= 0 && y < b[4]) return true;
            return false;
        }

        /** Clear line between two points (no pillar in the way). */
        boolean los(double ax, double ay, double az, double bx, double by, double bz) {
            if (boxes.isEmpty()) return true;
            double d = Math.sqrt((bx - ax) * (bx - ax) + (by - ay) * (by - ay) + (bz - az) * (bz - az));
            int n = (int) Math.ceil(d / 0.15);
            for (int i = 1; i < n; i++) {
                double f = (double) i / n;
                if (solidAt(ax + (bx - ax) * f, ay + (by - ay) * f, az + (bz - az) * f)) return false;
            }
            return true;
        }

        boolean hitsBox(double x, double y, double z, double w) {
            for (double[] b : boxes) if (x + w > b[0] && x - w < b[2] && z + w > b[1] && z - w < b[3] && y < b[4]) return true;
            return false;
        }
    }

    // ================================================================ kits

    static final class Kit {
        String mode;
        boolean newCombat, damage = true, boxing, sumo, shield, mace;
        double armor, tough, kbRes, weapon = 1, ench, attackSpeed = 4, bowBase = 2;
        int epf, speed = -1, strength = -1, resistance = -1, immunity = 20, heals, arrows, pearls, totems;
        DuelBrain.Heal heal = DuelBrain.Heal.NONE;
        boolean godApple;

        static Kit of(String mode, boolean old) {
            Kit k = new Kit();
            k.mode = mode;
            k.newCombat = !old;
            switch (mode) {
                case "SUMO" -> { k.damage = false; k.sumo = true; k.weapon = 1; }
                case "BOXING" -> { k.damage = false; k.boxing = true; k.weapon = 7; k.ench = 1; k.speed = 1; k.attackSpeed = 1.6; }
                case "CLASSIC" -> { k.armor = 15; k.weapon = 6; k.attackSpeed = 1.6; k.heal = DuelBrain.Heal.GAPPLE; k.heals = 3; k.arrows = 8; }
                case "NODEBUFF" -> { k.armor = 20; k.tough = 8; k.epf = 8; k.weapon = 7; k.ench = 2; k.attackSpeed = 1.6; k.speed = 1;
                    k.heal = DuelBrain.Heal.POT; k.heals = 31; k.pearls = 16; }
                case "GAPPLE" -> { k.armor = 20; k.tough = 8; k.epf = 16; k.weapon = 7; k.ench = 3; k.attackSpeed = 1.6; k.speed = 0; k.strength = 0;
                    k.heal = DuelBrain.Heal.GAPPLE; k.heals = 64; }
                case "COMBO" -> { k.armor = 20; k.tough = 8; k.epf = 16; k.weapon = 7; k.ench = 3; k.attackSpeed = 1.6; k.speed = 1; k.strength = 1;
                    k.heal = DuelBrain.Heal.GAPPLE; k.heals = 32; k.immunity = 3; k.godApple = true; }
                case "NETHERITE" -> { k.armor = 20; k.tough = 12; k.kbRes = 0.4; k.epf = 16; k.weapon = 8; k.ench = 3; k.attackSpeed = 1.6; k.newCombat = true;
                    k.heal = DuelBrain.Heal.GAPPLE; k.heals = 12; k.totems = 2; k.shield = true; k.pearls = 8; }
                case "ARCHER" -> { k.armor = 7; k.weapon = 4; k.attackSpeed = 1.6; k.arrows = 100000; k.bowBase = 3.5; }
                case "MACE" -> { k.armor = 20; k.tough = 8; k.epf = 12; k.weapon = 6; k.attackSpeed = 0.6; k.newCombat = true; k.mace = true;
                    k.heal = DuelBrain.Heal.GAPPLE; k.heals = 8; k.shield = true; }
                default -> throw new IllegalArgumentException(mode);
            }
            if (!k.newCombat) k.attackSpeed = 1024;
            return k;
        }
    }

    // ================================================================ a fighter

    interface Ctrl {
        void control(Sim sim, F self, F opp, DuelBrain.Control c);
    }

    static final class F {
        final String name;
        Ctrl ctrl;
        DuelBrain brain;
        Kit kit;
        double x, y, z, vx, vy, vz, prevX, prevZ;
        float yaw, pitch;
        boolean onGround = true;
        final DuelBrain.Mover mover = new DuelBrain.Mover();
        final DuelBrain.Hunger hunger = new DuelBrain.Hunger();
        double health = 20, absorption, lastHurt, fallDist;
        int invul, hurtTime, hurtAgo = 1000;
        int speedAmp = -1, strengthAmp = -1, resAmp = -1, regenAmp = -1, regenTicks, regenTimer, absorbTicks;
        double attackTicker = 100;
        int using = -1;
        String useKind = "";
        long drawStart;
        boolean blocking;
        long blockSince, shieldDisabledUntil;
        int heals, arrows, pearls, totems;
        boolean swung, hurtNow;
        final DuelBrain.Control c = new DuelBrain.Control();
        // metrics
        long swings, contacts, landed, crits, sprintHits, boxHits, blockedHits;
        double dealt;
        double kbSum;
        int kbN;
        double kbSumJR;
        int kbNJR;
        long jumpedAt = -100, pushedAt = -100;
        double maxTurn, bMissAim, bOut, oMissAim, oOut, bMissDist, oMissDist;
        long attacksOutOfReach, attacksNoLos, missAim;
        double missDist;

        F(String name) {
            this.name = name;
        }

        double eyeY() {
            return y + 1.62;
        }
    }

    static final class Proj {
        F owner;
        double x, y, z, vx, vy, vz, dmg, gravity = 0.05;
        boolean pearl, crit;
        int age;
    }

    static final class Splash {
        F owner;
        double x, z;
        int in;
    }

    // ================================================================ the simulation of one duel

    static final class Sim {
        final World world;
        final Random rnd;
        final F a, b;
        final Kit kit;
        long tick;
        final List<Proj> projs = new ArrayList<>();
        final List<Splash> splashes = new ArrayList<>();
        F winner;
        String end = "";

        Sim(World world, Kit kit, F a, F b, long seed) {
            this.world = world;
            this.kit = kit;
            this.a = a;
            this.b = b;
            this.rnd = new Random(seed);
            for (F f : new F[]{a, b}) {
                f.kit = kit;
                f.heals = kit.heals;
                f.arrows = kit.arrows;
                f.pearls = kit.pearls;
                f.totems = kit.totems;
                f.speedAmp = kit.speed;
                f.strengthAmp = kit.strength;
            }
        }

        F other(F f) {
            return f == a ? b : a;
        }

        double attackDelay(F f) {
            return 20 / f.kit.attackSpeed;
        }

        double charge(F f) {
            return f.kit.newCombat ? DuelBrain.clamp((f.attackTicker + 0.5) / attackDelay(f), 0, 1) : 1;
        }

        /** One tick of the server. */
        boolean step(int maxTicks) {
            tick++;
            for (F f : new F[]{a, b}) {
                f.swung = false;
                f.hurtNow = false;
            }
            F first = rnd.nextBoolean() ? a : b, second = other(first);
            first.ctrl.control(this, first, second, first.c);
            second.ctrl.control(this, second, first, second.c);
            for (F f : new F[]{first, second}) act(f, other(f));
            // a hit has just landed: whoever timed it jumps now, before moving (the jump reset)
            for (F f : new F[]{a, b}) if (f.hurtNow) {
                boolean jr = f.brain != null ? f.brain.reactToHit(tick, f.onGround) : f.ctrl instanceof Human h && h.jumpResetNow(f);
                if (jr) {
                    double[] v = {f.vx, f.vy, f.vz};
                    if (f.mover.jump(f.yaw, f.onGround, v)) {
                        f.vx = v[0];
                        f.vy = v[1];
                        f.vz = v[2];
                        f.jumpedAt = tick;
                        f.hunger.exhaustion += 0.2;
                    }
                }
            }
            if (winner != null) return false;
            projectiles();
            for (F f : new F[]{a, b}) physics(f);
            push();
            for (F f : new F[]{a, b}) effects(f);
            if (TRACE && tick % TRACE_EVERY == 0) {
                DuelBrain br = a.brain;
                if (DEBUG && a.y > 1.5) System.out.printf(Locale.ROOT, "air t=%d y=%.2f vy=%.2f d=%.2f st=%s atk=%b cd=%.2f seen=%d pitch=%.0f%n", tick, a.y, a.vy, Math.hypot(a.x - b.x, a.z - b.z), br.state, a.c.attack, charge(a), tick - br.seenAt, a.pitch);
                System.out.printf(Locale.ROOT, "t%4d r=%.2f/%.2f d=%.2f | bot %.1f/%.1f y=%.2f yaw=%.0f p=%.0f st=%s %s f=%.1f s=%.1f spr=%b sw=%d hit=%d | opp hp=%.1f yaw=%.0f sw=%d hit=%d%n",
                        tick, Math.hypot(a.x, a.z), Math.hypot(b.x, b.z), Math.hypot(a.x - b.x, a.z - b.z), a.health, a.absorption, a.y, a.yaw, a.pitch, br.state, br.tactic, a.c.forward, a.c.strafe, a.mover.sprinting,
                        a.swings, a.landed, b.health, b.yaw, b.swings, b.landed);
            }
            // the end
            for (F f : new F[]{a, b}) {
                if (f.y < -4) {
                    winner = other(f);
                    end = "void";
                }
                if (f.health <= 0 && winner == null) {
                    winner = other(f);
                    end = "kill";
                }
            }
            if (kit.boxing) for (F f : new F[]{a, b}) if (f.boxHits >= 100 && winner == null) {
                winner = f;
                end = "boxing";
            }
            if (winner == null && tick >= maxTicks) {
                end = "time";
                return false;
            }
            return winner == null;
        }

        private void act(F f, F o) {
            DuelBrain.Control c = f.c;
            float turn = Math.abs(DuelBrain.wrap(c.yaw - f.yaw));
            f.maxTurn = Math.max(f.maxTurn, turn);
            f.yaw = c.yaw;
            f.pitch = (float) DuelBrain.clamp(c.pitch, -90, 90);
            switch (c.action) {
                case POT -> {
                    if (f.heals > 0 && f.pitch > 55) {
                        f.heals--;
                        Splash s = new Splash();
                        s.owner = f;
                        // the potion takes the thrower's movement with it and lands a few ticks later
                        s.x = f.x + f.vx * 3;
                        s.z = f.z + f.vz * 3;
                        s.in = 3;
                        splashes.add(s);
                    }
                }
                case EAT -> {
                    if (f.heals > 0 && f.using < 0) {
                        f.heals--;
                        f.using = 32;
                        f.useKind = "apple";
                        f.blocking = false;
                    }
                }
                case DRAW -> {
                    if (f.using < 0) {
                        f.using = 72000;
                        f.useKind = "bow";
                        f.drawStart = tick;
                    }
                }
                case RELEASE -> {
                    if (f.useKind.equals("bow") && f.using >= 0) {
                        double power = DuelBrain.power(tick - f.drawStart);
                        f.using = -1;
                        f.useKind = "";
                        if (power >= 0.1 && f.arrows > 0) {
                            f.arrows--;
                            Proj p = new Proj();
                            p.owner = f;
                            double[] d = dir(f.yaw, f.pitch);
                            p.x = f.x;
                            p.y = f.eyeY() - 0.1;
                            p.z = f.z;
                            double sp = power * 3;
                            p.vx = d[0] * sp + f.vx;
                            p.vy = d[1] * sp + (f.onGround ? 0 : f.vy);
                            p.vz = d[2] * sp + f.vz;
                            p.dmg = f.kit.bowBase;
                            p.crit = power >= 1;
                            projs.add(p);
                        }
                    }
                }
                case SHIELD_UP -> {
                    if (f.kit.shield && tick >= f.shieldDisabledUntil && f.using < 0) {
                        f.blocking = true;
                        f.blockSince = tick;
                    }
                }
                case SHIELD_DOWN -> {
                    f.blocking = false;
                    if (f.useKind.equals("bow")) {
                        f.using = -1;
                        f.useKind = "";
                    }
                }
                case PEARL -> {
                    if (f.pearls > 0) {
                        f.pearls--;
                        Proj p = new Proj();
                        p.owner = f;
                        p.pearl = true;
                        p.gravity = 0.03;
                        double[] d = dir(f.yaw, f.pitch);
                        p.x = f.x;
                        p.y = f.eyeY() - 0.1;
                        p.z = f.z;
                        p.vx = d[0] * 1.5 + f.vx;
                        p.vy = d[1] * 1.5;
                        p.vz = d[2] * 1.5 + f.vz;
                        projs.add(p);
                    }
                }
                case WIND_JUMP -> {
                    if (f.onGround) {
                        f.vy = 1.15;
                        f.fallDist = 0;
                    }
                }
                default -> {}
            }
            double[] v = {f.vx, f.vy, f.vz};
            boolean jumped = f.mover.apply(c, f.yaw, f.onGround, f.using >= 0 || f.blocking, f.speedAmp, -1, v);
            f.vx = v[0];
            f.vy = v[1];
            f.vz = v[2];
            if (jumped) {
                f.hunger.exhaustion += f.mover.sprinting ? 0.2 : 0.05;
                f.jumpedAt = tick;
            }
            if (c.attack && f.using < 0 && !f.blocking) attack(f, o);
        }

        /** A left click: the look ray against the hitbox, then the vanilla damage and knockback. */
        void attack(F f, F o) {
            f.swings++;
            f.swung = true;
            double s = charge(f);
            f.attackTicker = 0;
            double[] d = dir(f.yaw, f.pitch);
            double ex = f.x, ey = f.eyeY(), ez = f.z;
            double t = rayBox(ex, ey, ez, d, o.x - 0.3, o.y, o.z - 0.3, o.x + 0.3, o.y + 1.8, o.z + 0.3);
            if (t < 0 || t > 3.0) {
                if (t > 3.0) f.attacksOutOfReach++;
                else f.missAim++;
                if (DEBUG && f.brain != null && t < 0) System.out.printf(Locale.ROOT, "miss t=%d d=%.2f yawErr=%.1f pitch=%.1f wantPitch=%.1f dy=%.2f beliefErr=%.2f state=%s fy=%.2f oy=%.2f%n", tick, Math.hypot(o.x - f.x, o.z - f.z), DuelBrain.wrap(DuelBrain.yawOf(o.x - f.x, o.z - f.z) - f.yaw), f.pitch, -Math.toDegrees(Math.atan2(o.y + 0.9 - f.eyeY(), Math.hypot(o.x - f.x, o.z - f.z))), o.y - f.y, Math.hypot(f.brain.bx - o.x, f.brain.bz - o.z), f.brain.state, f.y, o.y);
                f.missDist += Math.hypot(o.x - f.x, o.z - f.z);
                return;
            }
            if (!world.los(ex, ey, ez, ex + d[0] * t, ey + d[1] * t, ez + d[2] * t)) {
                f.attacksNoLos++;
                return;
            }
            f.contacts++;
            f.hunger.exhaustion += 0.1;
            // a shield raised for 5 ticks, facing the attacker, stops the hit
            if (o.blocking && tick - o.blockSince >= 5) {
                double fx = f.x - o.x, fz = f.z - o.z;
                double[] look = dir(o.yaw, 0);
                if (look[0] * fx + look[2] * fz > 0) {
                    o.blockedHits++;
                    knock(f, 0.5, o.x - f.x, o.z - f.z);
                    // an axe takes the shield out for 5 s (a player who sees a shield takes the axe to it)
                    if (f.c.axe || f.brain == null && f.kit.mode.equals("NETHERITE") && rnd.nextDouble() < 0.5) {
                        o.blocking = false;
                        o.shieldDisabledUntil = tick + 100;
                        if (o.brain != null) o.brain.shieldDisabledUntil = tick + 100;
                    }
                    if (f.brain != null) f.brain.onSwing(tick, true, false, 0, false, false);
                    return;
                }
            }
            double base = f.kit.weapon + (f.strengthAmp >= 0 ? 3 * (f.strengthAmp + 1) : 0);
            double ench = f.kit.ench;
            base *= 0.2 + s * s * 0.8;
            ench *= s;
            boolean strong = s > 0.9;
            boolean sprintHit = f.mover.sprinting && strong;
            boolean crit = strong && f.fallDist > 0 && !f.onGround && !f.mover.sprinting;
            if (crit) base *= 1.5;
            if (DEBUG && f.kit.mace && f.brain != null) System.out.printf(Locale.ROOT, "mace swing fall=%.2f s=%.2f y=%.2f ground=%b%n", f.fallDist, s, f.y, f.onGround);
            if (f.kit.mace && f.fallDist >= 1.5) {
                double fall = f.fallDist;
                base += Math.min(fall, 3) * 4 + Math.min(Math.max(0, fall - 3), 5) * 2 + Math.max(0, fall - 8);
                f.fallDist = 0;
                f.vy = Math.max(f.vy, 0.1);
            }
            double dmg = base + ench;
            if (!kit.damage) dmg = 0;
            int r = hurt(o, dmg, f);
            boolean registered = r > 0;
            if (r == 2) {
                // the hit that counts: base knockback away from the attacker
                knock(o, 0.4, f.x - o.x, f.z - o.z);
                if (kit.boxing) f.boxHits++;
            }
            if (registered && sprintHit) {
                double yr = Math.toRadians(f.yaw);
                knock(o, 0.5, Math.sin(yr), -Math.cos(yr));
                double[] v = {f.vx, f.vy, f.vz};
                f.mover.sprintHit(v);
                f.vx = v[0];
                f.vz = v[2];
                f.sprintHits++;
            }
            if (registered) {
                f.landed++;
                f.dealt += dmg;
                if (crit) f.crits++;
                // how hard the hit pushed: for checking jump resets
                o.hurtNow = true;
            }
            if (f.brain != null) f.brain.onSwing(tick, true, registered, kit.damage ? dmg : 1, crit && registered, sprintHit && registered);
            if (o.brain != null && registered) o.brain.onHurt(tick, kit.damage ? dmg : 1);
        }

        /** LivingEntity.hurt: 0 = no effect (immune), 1 = damage over immunity (no knockback), 2 = a full hit. */
        int hurt(F o, double amount, F src) {
            int full;
            if (o.invul > kit.immunity / 2.0) {
                if (amount <= o.lastHurt) return 0;
                double over = amount - o.lastHurt;
                o.lastHurt = amount;
                damage(o, over);
                full = 1;
            } else {
                o.lastHurt = amount;
                o.invul = kit.immunity;
                o.hurtTime = 10;
                damage(o, amount);
                full = 2;
            }
            o.hurtAgo = 0;
            o.hunger.exhaustion += 0.1;
            return full;
        }

        void damage(F o, double amount) {
            if (amount <= 0) return;
            double f = 2 + o.kit.tough / 4;
            double armor = DuelBrain.clamp(o.kit.armor - amount / f, o.kit.armor * 0.2, 20);
            amount *= 1 - armor / 25;
            amount *= 1 - Math.min(20, o.kit.epf) / 25.0;
            if (o.resAmp >= 0) amount *= 1 - 0.2 * (o.resAmp + 1);
            double abs = Math.min(o.absorption, amount);
            o.absorption -= abs;
            amount -= abs;
            o.health -= amount;
            if (o.health <= 0 && o.totems > 0) {
                o.totems--;
                o.health = 1;
                o.regenAmp = 1;
                o.regenTicks = 900;
                o.absorption = 8;
                o.absorbTicks = 100;
            }
        }

        /** Entity.push: two overlapping players nudge each other apart (0.05 a tick). */
        void push() {
            double dx = b.x - a.x, dz = b.z - a.z;
            if (Math.abs(dx) >= 0.6 || Math.abs(dz) >= 0.6 || Math.abs(a.y - b.y) >= 1.8) return;
            double d = Math.max(Math.abs(dx), Math.abs(dz));
            if (d < 0.01) return;
            d = Math.sqrt(d);
            dx /= d;
            dz /= d;
            double k = Math.min(1, 1 / d) * 0.05;
            dx *= k;
            dz *= k;
            a.vx -= dx;
            a.vz -= dz;
            b.vx += dx;
            b.vz += dz;
        }

        void knock(F o, double strength, double x, double z) {
            o.pushedAt = tick;
            strength *= 1 - o.kit.kbRes;
            if (strength <= 0) return;
            double len = Math.hypot(x, z);
            if (len < 1e-4) return;
            double nx = x / len * strength, nz = z / len * strength;
            o.vx = o.vx / 2 - nx;
            o.vz = o.vz / 2 - nz;
            if (o.onGround) o.vy = Math.min(0.4, o.vy / 2 + strength);
        }

        void projectiles() {
            for (int i = projs.size() - 1; i >= 0; i--) {
                Proj p = projs.get(i);
                p.age++;
                F tgt = other(p.owner);
                double nx = p.x + p.vx, ny = p.y + p.vy, nz = p.z + p.vz;
                double[] d = {p.vx, p.vy, p.vz};
                double len = Math.sqrt(d[0] * d[0] + d[1] * d[1] + d[2] * d[2]);
                boolean hit = false;
                if (!p.pearl && len > 0) {
                    double[] u = {d[0] / len, d[1] / len, d[2] / len};
                    double t = rayBox(p.x, p.y, p.z, u, tgt.x - 0.3, tgt.y, tgt.z - 0.3, tgt.x + 0.3, tgt.y + 1.8, tgt.z + 0.3);
                    if (t >= 0 && t <= len && world.los(p.x, p.y, p.z, p.x + u[0] * t, p.y + u[1] * t, p.z + u[2] * t)) {
                        hit = true;
                        double dmg = Math.ceil(len * p.dmg);
                        if (p.crit) dmg += rnd.nextInt((int) (dmg / 2 + 2));
                        if (tgt.blocking && tick - tgt.blockSince >= 5) dmg = 0;
                        int r = kit.damage ? hurt(tgt, dmg, p.owner) : 2;
                        if (r == 2) knock(tgt, 0.4, -p.vx, -p.vz);
                        if (p.owner.brain != null) p.owner.brain.onShot(r > 0);
                        if (tgt.brain != null && r > 0) tgt.brain.onHurt(tick, dmg);
                        if (r > 0) p.owner.dealt += dmg;
                    }
                }
                boolean ground = ny <= 0 && world.support(nx, 0, nz) || world.solidAt(nx, ny, nz);
                if (hit || ground || ny < -10 || p.age > 200) {
                    if (p.pearl && ground && ny > -1) {
                        // the pearl: lands, the thrower is there (fall damage is off in Duels)
                        p.owner.x = nx;
                        p.owner.z = nz;
                        p.owner.y = Math.max(0, ny);
                        p.owner.vx = p.owner.vy = p.owner.vz = 0;
                        p.owner.pushedAt = tick;
                        p.owner.prevX = nx;
                        p.owner.prevZ = nz;
                    }
                    projs.remove(i);
                    continue;
                }
                p.x = nx;
                p.y = ny;
                p.z = nz;
                p.vx *= 0.99;
                p.vy = p.vy * 0.99 - p.gravity;
                p.vz *= 0.99;
            }
            for (int i = splashes.size() - 1; i >= 0; i--) {
                Splash s = splashes.get(i);
                if (--s.in > 0) continue;
                splashes.remove(i);
                for (F f : new F[]{a, b}) {
                    double dist = Math.hypot(f.x - s.x, f.z - s.z);
                    double intensity = 1 - dist / 4;
                    if (intensity <= 0) continue;
                    double heal = 8 * intensity;
                    f.health = Math.min(20, f.health + heal);
                    if (f.brain != null && f != s.owner) f.brain.onOpponentHealed(heal);
                }
                if (s.owner.brain == null) {
                    F o = other(s.owner);
                    if (o.brain != null) o.brain.onOpponentHealed(6);
                }
            }
        }

        void physics(F f) {
            f.prevX = f.x;
            f.prevZ = f.z;
            boolean wasGround = f.onGround;
            if (Math.abs(f.vx) < 0.003) f.vx = 0;
            if (Math.abs(f.vz) < 0.003) f.vz = 0;
            // y first, then x and z (blocked by pillars)
            double ny = f.y + f.vy;
            boolean land = false;
            if (ny <= 0 && f.y >= -0.01 && world.support(f.x, 0, f.z)) {
                ny = 0;
                land = true;
            }
            if (f.vy < 0 && !land) f.fallDist -= f.vy;
            f.y = ny;
            double nx = f.x + f.vx;
            if (world.hitsBox(nx, f.y, f.z, 0.3)) f.vx = 0;
            else f.x = nx;
            double nz = f.z + f.vz;
            if (world.hitsBox(f.x, f.y, nz, 0.3)) f.vz = 0;
            else f.z = nz;
            if (land) {
                f.vy = 0;
                f.onGround = true;
                f.fallDist = 0;
            } else f.onGround = false;
            if (f.mover.sprinting) f.hunger.exhaustion += 0.1 * Math.hypot(f.x - f.prevX, f.z - f.prevZ);
            if (f.brain != null && f.hurtAgo > 20 && tick - f.pushedAt > 20) {
                double step = Math.hypot(f.x - f.prevX, f.z - f.prevZ);
                if (step > 0.5 && DEBUG) System.out.printf(Locale.ROOT, "fast step %.3f mode=%s state=%s vy=%.2f ground=%b using=%d%n", step, f.kit.mode, f.brain.state, f.vy, f.onGround, f.using);
                if (f.speedAmp < 0) MAX_STEP = Math.max(MAX_STEP, step);
                else MAX_STEP_SPEED = Math.max(MAX_STEP_SPEED, step);
            }
            f.vy = (f.vy - DuelBrain.Phys.GRAVITY) * DuelBrain.Phys.DRAG;
            double fr = wasGround ? DuelBrain.Phys.GROUND_FRICTION : DuelBrain.Phys.AIR_FRICTION;
            f.vx *= fr;
            f.vz *= fr;
            // the push of the last hit, for the jump reset check: horizontal speed one tick after it
            if (f.hurtAgo == 1) {
                double h = Math.hypot(f.vx, f.vz);
                if (tick - f.jumpedAt <= 2) {
                    f.kbSumJR += h;
                    f.kbNJR++;
                } else {
                    f.kbSum += h;
                    f.kbN++;
                }
            }
        }

        void effects(F f) {
            if (f.invul > 0) f.invul--;
            if (f.hurtTime > 0) f.hurtTime--;
            f.hurtAgo++;
            f.attackTicker++;
            if (f.regenTicks > 0) {
                f.regenTicks--;
                int every = 50 >> f.regenAmp;
                if (every < 1) every = 1;
                if (++f.regenTimer >= every) {
                    f.regenTimer = 0;
                    f.health = Math.min(20, f.health + 1);
                }
            }
            if (f.absorbTicks > 0 && --f.absorbTicks == 0) f.absorption = 0;
            if (f.using >= 0) {
                if (--f.using == 0 && f.useKind.equals("apple")) {
                    f.using = -1;
                    f.useKind = "";
                    if (f.kit.godApple) {
                        f.regenAmp = 4;
                        f.regenTicks = 600;
                        f.absorption = 4;
                        f.absorbTicks = 2400;
                        f.resAmp = 0;
                    } else {
                        f.regenAmp = 1;
                        f.regenTicks = 100;
                        f.absorption = Math.max(f.absorption, 4);
                        f.absorbTicks = 2400;
                    }
                    F o = other(f);
                    if (o.brain != null) o.brain.onOpponentHealed(6);
                }
            }
            f.health = Math.min(20, f.health + f.hunger.tick(f.health, 20));
        }

        /** What the bot sees: line of sight and its field of view decide; behind a pillar it only hears. */
        void sense(F f, F o, DuelBrain.Sense s) {
            s.tick = tick;
            s.x = f.x;
            s.y = f.y;
            s.z = f.z;
            s.vx = f.vx;
            s.vy = f.vy;
            s.vz = f.vz;
            s.yaw = f.yaw;
            s.pitch = f.pitch;
            s.onGround = f.onGround;
            s.sprinting = f.mover.sprinting;
            s.usingItem = f.using >= 0;
            s.blocking = f.blocking;
            s.health = Math.max(0, f.health);
            s.absorption = f.absorption;
            s.cooldown = charge(f);
            s.hurtAgo = f.hurtAgo;
            double dx = o.x - f.x, dz = o.z - f.z;
            float yawTo = DuelBrain.yawOf(dx, dz);
            boolean inView = Math.abs(DuelBrain.wrap(yawTo - f.yaw)) <= FOV || Math.hypot(dx, dz) < 1.2;
            boolean los = world.los(f.x, f.eyeY(), f.z, o.x, o.eyeY(), o.z) || world.los(f.x, f.eyeY(), f.z, o.x, o.y + 0.5, o.z);
            s.visible = inView && los;
            if (s.visible) {
                s.tx = o.x;
                s.ty = o.y;
                s.tz = o.z;
                s.tvx = o.x - o.prevX;
                s.tvz = o.z - o.prevZ;
                s.tvy = o.vy;
                s.tyaw = o.yaw;
                s.tOnGround = o.onGround;
                s.tSwing = o.swung;
                s.tHurt = o.hurtTime > 0;
                s.tUsing = o.using >= 0;
                s.tSprint = o.mover.sprinting;
                s.tBlocking = o.blocking;
                s.tBow = o.useKind.equals("bow");
            } else {
                s.tx = s.ty = s.tz = Double.NaN;
            }
            double dist = Math.hypot(dx, dz);
            s.heard = !s.visible && dist < 14 && (o.swung || o.mover.sprinting && tick % 8 == 0 || o.hurtNow || f.hurtAgo == 0);
            if (s.heard) {
                s.hx = o.x + rnd.nextGaussian() * 1.5;
                s.hy = o.y;
                s.hz = o.z + rnd.nextGaussian() * 1.5;
            }
        }
    }

    // ================================================================ the AI as a fighter

    static final class BotCtrl implements Ctrl {
        final DuelBrain brain;
        final DuelBrain.Sense sense = new DuelBrain.Sense();
        // information audit: when the opponent is hidden, how far its aim is from them
        long hiddenTicks, hiddenOnTarget, visibleTicks, visibleOnTarget;

        BotCtrl(DuelBrain brain) {
            this.brain = brain;
        }

        @Override
        public void control(Sim sim, F self, F opp, DuelBrain.Control c) {
            sim.sense(self, opp, sense);
            brain.think(sense, sim.world, c);
            float yawTo = DuelBrain.yawOf(opp.x - self.x, opp.z - self.z);
            boolean on = Math.abs(DuelBrain.wrap(yawTo - c.yaw)) < 6;
            boolean los = sim.world.los(self.x, self.eyeY(), self.z, opp.x, opp.eyeY(), opp.z);
            if (los) {
                visibleTicks++;
                if (on) visibleOnTarget++;
            } else {
                hiddenTicks++;
                if (on) hiddenOnTarget++;
            }
        }
    }

    // ================================================================ scripted human players

    /** A human archetype: its own simple code, independent of the bot's, with its own habits. */
    static final class Human implements Ctrl {
        final String type;
        int react;
        double noise, turn, gain, cps, charge, strafe, wtap, stap, jumpReset, healAt, edgeCare, spacing;
        boolean holdW, runner, camper, hider;
        final Random r;
        private final double[][] seen = new double[40][7];
        private double predict = 0.7;
        private float lastWant = Float.NaN;
        private int strafeDir = 1;
        private long strafeT, wtapUntil, stapUntil, healing = -1;
        private double clickAcc, ny, np;
        private float aimYaw, aimPitch;
        private boolean init;

        Human(String type, Random r) {
            this.type = type;
            this.r = r;
            switch (type) {
                case "Beginner" -> set(7, 5, 15, 0.35, 6.5, 0.4, 0, 0, 0, 0, 4, 0.55, 1.2, true);
                case "Average" -> set(5, 3.5, 20, 0.4, 8.5, 0.8, 0.4, 0.15, 0, 0.05, 7, 0.85, 2.3, true);
                case "Strafer" -> set(4, 2.5, 26, 0.5, 9.5, 0.88, 1.0, 0.3, 0.05, 0.15, 7, 0.9, 2.6, false);
                case "Tryhard" -> set(3, 1.6, 32, 0.6, 11.5, 0.95, 0.9, 0.85, 0.25, 0.6, 9, 0.97, 2.85, false);
                case "Runner" -> { set(5, 3.2, 22, 0.42, 8.5, 0.82, 0.5, 0.2, 0, 0.1, 13, 0.9, 2.5, false); runner = true; }
                case "Camper" -> { set(3.5, 2, 28, 0.55, 10, 0.93, 0.3, 0.2, 0.3, 0.4, 8, 0.95, 3.2, false); camper = true; }
                case "Hider" -> { set(5, 3, 20, 0.4, 8, 0.8, 0, 0, 0, 0, 7, 0.9, 2.4, false); hider = true; }
                default -> throw new IllegalArgumentException(type);
            }
            predict = switch (type) {
                case "Beginner" -> 0.45;
                case "Strafer" -> 0.78;
                case "Tryhard", "Camper" -> 0.88;
                default -> 0.7;
            };
        }

        boolean jumpResetNow(F f) {
            return f.onGround && f.c.forward > 0.8 && r.nextDouble() < jumpReset;
        }

        private void set(double react, double noise, double turn, double gain, double cps, double charge, double strafe, double wtap, double stap,
                         double jumpReset, double healAt, double edgeCare, double spacing, boolean holdW) {
            this.react = (int) react;
            this.noise = noise;
            this.turn = turn;
            this.gain = gain;
            this.cps = cps;
            this.charge = charge;
            this.strafe = strafe;
            this.wtap = wtap;
            this.stap = stap;
            this.jumpReset = jumpReset;
            this.healAt = healAt;
            this.edgeCare = edgeCare;
            this.spacing = spacing;
            this.holdW = holdW;
        }

        @Override
        public void control(Sim sim, F f, F o, DuelBrain.Control c) {
            c.clear();
            long t = sim.tick;
            if (!init) {
                aimYaw = f.yaw;
                aimPitch = f.pitch;
                init = true;
            }
            // what it sees, react ticks late (it sees through nothing: a pillar hides the bot too)
            boolean vis = sim.world.los(f.x, f.eyeY(), f.z, o.x, o.eyeY(), o.z);
            double[] now = seen[(int) (t % 40)];
            if (vis) {
                now[0] = o.x;
                now[1] = o.y;
                now[2] = o.z;
                now[3] = 1;
                now[4] = o.hurtTime > 0 ? 1 : 0;
                now[5] = o.x - o.prevX;
                now[6] = o.z - o.prevZ;
            } else now[3] = 0;
            double[] p = seen[(int) ((t - react + 40) % 40)];
            double ox = p[3] > 0 ? p[0] + p[5] * react * predict : o.x, oz = p[3] > 0 ? p[2] + p[6] * react * predict : o.z, oy = p[3] > 0 ? p[1] : o.y;
            if (p[3] == 0 && t > react) {
                // lost: walks towards where it last knew them
                ox = f.x + Math.signum(o.x - f.x);
                oz = f.z + Math.signum(o.z - f.z);
            }
            double dx = ox - f.x, dz = oz - f.z, dist = Math.hypot(dx, dz);
            float want = DuelBrain.yawOf(dx, dz);
            float wantP = (float) -Math.toDegrees(Math.atan2(oy + 1.2 - f.eyeY(), Math.max(0.3, dist)));
            double hp = f.health + f.absorption;
            boolean heal = f.kit.damage && f.heals > 0 && hp <= healAt && healing < 0 && f.using < 0;
            if (heal && f.kit.heal == DuelBrain.Heal.GAPPLE) {
                c.action = DuelBrain.Action.EAT;
                healing = t + 34;
            }
            boolean potting = heal && f.kit.heal == DuelBrain.Heal.POT || healing > t && f.kit.heal == DuelBrain.Heal.POT;
            if (heal && f.kit.heal == DuelBrain.Heal.POT) healing = t + 8;
            if (healing >= 0 && t > healing) healing = -1;
            boolean running = runner && hp < healAt + 3 && dist < 8 && f.heals > 0;
            if (potting) wantP = 88;
            if (running && !potting) want = DuelBrain.wrap(want + 180);
            if (hider && !vis && t % 40 < 30) want = f.yaw;
            // aim: proportional with a cap and tremble
            ny = ny * 0.85 + r.nextGaussian() * noise * 0.4;
            np = np * 0.85 + r.nextGaussian() * noise * 0.2;
            double ey = DuelBrain.wrap((float) (want + ny - aimYaw));
            double ff = Float.isNaN(lastWant) || Math.abs(DuelBrain.wrap(want - lastWant)) > 20 ? 0 : DuelBrain.wrap(want - lastWant) * predict * (1 - gain);
            lastWant = want;
            aimYaw = DuelBrain.wrap((float) (aimYaw + DuelBrain.clamp(ff + ey * gain, -turn, turn)));
            aimPitch = (float) DuelBrain.clamp(aimPitch + DuelBrain.clamp((wantP + np - aimPitch) * gain * 1.5, -turn, turn), -90, 90);
            c.yaw = aimYaw;
            c.pitch = aimPitch;
            if (potting && aimPitch > 60 && f.using < 0) {
                c.action = DuelBrain.Action.POT;
                healing = -1;
            }
            // movement
            double fwd, side = 0;
            if (running) fwd = 1;
            else if (camper) fwd = dist > spacing + 0.4 ? (t % 60 < 20 ? 1 : 0) : dist < spacing - 0.4 ? -1 : 0;
            else if (hider) {
                // keeps the pillar between them, walking along behind it (now and then it shows)
                fwd = 0;
                double want2 = Math.sin(t * 0.03) * 3.2;
                double[] l = DuelBrain.localDir(0, want2 - f.z, aimYaw);
                c.forward = 0;
                fwd = l[0] * 0.6;
                side = l[1] * 0.6;
            }
            else if (t < stapUntil) fwd = -1;
            else if (t < wtapUntil) fwd = 0;
            else if (holdW) fwd = 1;
            else fwd = dist > spacing ? 1 : dist < spacing - 0.8 ? -0.5 : 1;
            if (r.nextDouble() < strafe && dist < 6 || running) {
                if (t >= strafeT) {
                    strafeDir = r.nextBoolean() ? 1 : -1;
                    strafeT = t + 8 + r.nextInt(16);
                }
                side = strafeDir;
            }
            if (f.using >= 0 || potting) side = side == 0 ? strafeDir : side;
            // the edge: a look before stepping off
            if (sim.world.round && r.nextDouble() < edgeCare) {
                double[] d = DuelBrain.worldDir(fwd, side, aimYaw);
                double ax = f.x + d[0] * 2 + f.vx * 4, az = f.z + d[1] * 2 + f.vz * 4;
                if (!sim.world.support(ax, 0, az)) {
                    double[] l = DuelBrain.localDir(-f.x, -f.z, aimYaw);
                    fwd = l[0];
                    side = l[1];
                }
            }
            c.forward = DuelBrain.clamp(fwd, -1, 1);
            c.strafe = DuelBrain.clamp(side, -1, 1);
            c.sprint = c.forward > 0.8;
            // jump reset: some time it to the next hit

            if (sim.world.blocked(f.x + Math.signum(dx) * 0.6, f.y, f.z + Math.signum(dz) * 0.6)) c.jump = true;
            // clicking
            if (f.using >= 0 || potting || running) return;
            boolean onTarget = Math.abs(DuelBrain.wrap(want - aimYaw)) < 25;
            if (dist <= 3.6 && onTarget) {
                if (f.kit.newCombat) {
                    if (sim.charge(f) >= charge + r.nextGaussian() * 0.04 || r.nextDouble() < (1 - charge) * 0.1) c.attack = true;
                } else {
                    clickAcc += cps / 20 * (0.6 + r.nextDouble() * 0.8);
                    if (clickAcc >= 1) {
                        clickAcc -= 1;
                        c.attack = true;
                    }
                }
            }
            if (c.attack && o.hurtTime == 0 && r.nextDouble() < wtap) wtapUntil = t + 2;
            else if (c.attack && r.nextDouble() < stap) stapUntil = t + 3;
        }
    }

    // ================================================================ experiments

    record Result(F winner, F bot, F opp, long ticks, String end, BotCtrl bc) {}

    static Result duel(String mode, boolean old, DuelBrain.Skill skill, String oppType, DuelBrain.Skill oppSkill, long seed, World world,
                       double botHp, boolean nearEdge) {
        Kit kit = Kit.of(mode, old);
        Random r = new Random(seed);
        F bot = new F("bot"), opp = new F(oppType != null ? oppType : "bot-" + oppSkill);
        DuelBrain.Style st = DuelBrain.Style.of(mode, old);
        if (world.round) {
            st.hasCenter = true;
            st.centerX = 0;
            st.centerZ = 0;
            st.radius = world.radius;
        }
        DuelBrain brain = new DuelBrain(skill, st, new Random(r.nextLong()));
        tweak(brain.p);
        bot.brain = brain;
        BotCtrl bc = new BotCtrl(brain);
        bot.ctrl = bc;
        if (oppType != null) opp.ctrl = new Human(oppType, new Random(r.nextLong()));
        else {
            DuelBrain.Style st2 = DuelBrain.Style.of(mode, old);
            st2.hasCenter = st.hasCenter;
            st2.radius = st.radius;
            DuelBrain b2 = new DuelBrain(oppSkill, st2, new Random(r.nextLong()));
            opp.brain = b2;
            opp.ctrl = new BotCtrl(b2);
        }
        double sep = world.round ? 5 : mode.equals("ARCHER") ? 18 : 12;
        bot.x = -sep / 2;
        opp.x = sep / 2;
        if (nearEdge) bot.x = -(world.radius - 1.2);
        bot.yaw = -90;
        opp.yaw = 90;
        if (!world.boxes.isEmpty()) {
            // the pillar test: the opponent starts behind the pillar
            opp.x = 7;
            opp.z = 0;
        }
        bot.health = botHp;
        Sim sim = new Sim(world, kit, bot, opp, r.nextLong());
        // Duels ends a match after 5 minutes as a draw
        int max = 20 * 300;
        while (sim.step(max)) {}
        return new Result(sim.winner, bot, opp, sim.tick, sim.end, bc);
    }

    static final class Agg {
        int n, wins, draws, losses;
        double ticks, swings, contacts, landed, crits, sprintHits, dealt, taken, oSwings, oContacts, oLanded, oSprintHits, sprintHitsBot;
        double kb, kbN, kbJR, kbNJR, wtaps, staps, jumpResets, critJumps, heals, pearls, blocks, shots, shotsHit;
        double maxTurn, bMissAim, bOut, oMissAim, oOut, bMissDist, oMissDist;
        long outOfReach, noLos;
        final long[] mistakes = new long[DuelBrain.Mistake.values().length];
        final double[] tTicks = new double[5], tDealt = new double[5], tTaken = new double[5];
        final long[] tUses = new long[5];
        long thinkNanos, thinks;
        long hiddenTicks, hiddenOn, visibleTicks, visibleOn;
        final Map<String, Integer> ends = new LinkedHashMap<>();

        void add(Result r) {
            n++;
            if (r.winner == null) draws++;
            else if (r.winner == r.bot) wins++;
            else losses++;
            ends.merge(r.end, 1, Integer::sum);
            ticks += r.ticks;
            F b = r.bot;
            DuelBrain.Stats s = b.brain.stats;
            swings += b.swings;
            oSwings += r.opp.swings;
            oContacts += r.opp.contacts;
            oLanded += r.opp.landed;
            oSprintHits += r.opp.sprintHits;
            contacts += b.contacts;
            landed += b.landed;
            crits += b.crits;
            sprintHits += b.sprintHits;
            dealt += b.dealt;
            taken += r.opp.dealt;
            kb += r.bot.kbSum;
            kbN += r.bot.kbN;
            kbJR += r.bot.kbSumJR;
            kbNJR += r.bot.kbNJR;
            wtaps += s.wtaps;
            staps += s.staps;
            jumpResets += s.jumpResets;
            critJumps += s.critJumps;
            heals += s.heals;
            pearls += s.pearls;
            blocks += s.blocks;
            shots += s.shots;
            shotsHit += s.shotsHit;
            maxTurn = Math.max(maxTurn, b.maxTurn);
            bMissAim += b.missAim; bOut += b.attacksOutOfReach; oMissAim += r.opp.missAim; oOut += r.opp.attacksOutOfReach; bMissDist += b.missDist; oMissDist += r.opp.missDist;
            outOfReach += b.attacksOutOfReach;
            noLos += b.attacksNoLos;
            for (int i = 0; i < mistakes.length; i++) mistakes[i] += s.mistakes[i];
            for (int i = 0; i < 5; i++) {
                tTicks[i] += s.tacticTicks[i];
                tDealt[i] += s.tacticDealt[i];
                tTaken[i] += s.tacticTaken[i];
                tUses[i] += s.tacticUses[i];
            }
            thinkNanos += s.thinkNanos;
            THINK_NS += s.thinkNanos;
            THINKS += s.thinks;
            MAX_TURN = Math.max(MAX_TURN, b.maxTurn);
            thinks += s.thinks;
            hiddenTicks += r.bc.hiddenTicks;
            hiddenOn += r.bc.hiddenOnTarget;
            visibleTicks += r.bc.visibleTicks;
            visibleOn += r.bc.visibleOnTarget;
        }

        double wr() {
            return n == 0 ? 0 : (wins + draws * 0.5) / n;
        }

        String ci() {
            double p = wr(), h = 1.96 * Math.sqrt(p * (1 - p) / Math.max(1, n));
            return String.format(Locale.ROOT, "±%2.0f", h * 100);
        }
    }

    static final StringBuilder out = new StringBuilder();
    static int TRACE_EVERY = Integer.getInteger("every", 5);
    static double MAX_STEP, MAX_STEP_SPEED, MAX_TURN;
    static long THINK_NS, THINKS, BOT_TICKS, OUT_OF_REACH_HITS;
    static boolean TRACE, DEBUG = Boolean.getBoolean("simdebug");
    static double FOV = 70;
    static final Map<String, Double> TWEAKS = new LinkedHashMap<>();

    static void tweak(DuelBrain.Prof p) {
        for (var e : TWEAKS.entrySet()) {
            try {
                DuelBrain.Prof.class.getDeclaredField(e.getKey()).setDouble(p, e.getValue());
            } catch (ReflectiveOperationException ex) {
                throw new IllegalArgumentException(e.getKey());
            }
        }
    }

    static void p(String s) {
        System.out.println(s);
        out.append(s).append('\n');
    }

    static String pct(double a, double b) {
        return b == 0 ? "  -  " : String.format(Locale.ROOT, "%4.0f%%", 100 * a / b);
    }

    public static void main(String[] args) throws Exception {
        int n = args.length > 0 ? Integer.parseInt(args[0]) : 100;
        String only = args.length > 1 ? args[1] : "all";
        if (only.equals("exp")) {
            // exp <mode> <old> <skill> <human> [field=value ...]: one cell with some of the AI's numbers changed
            for (int i = 6; i < args.length; i++) {
                String[] kv = args[i].split("=");
                if (kv[0].equals("fov")) FOV = Double.parseDouble(kv[1]);
                else TWEAKS.put(kv[0], Double.parseDouble(kv[1]));
            }
            World w = new World();
            w.round = args[2].equals("SUMO");
            Agg a = new Agg();
            for (int i = 0; i < n; i++) a.add(duel(args[2], Boolean.parseBoolean(args[3]), DuelBrain.Skill.valueOf(args[4]), args[5], null, 77 + i * 7919L, w, 20, false));
            long ab = 0, ob = 0;
            System.out.printf(Locale.ROOT, "opp: swings/s %.2f acc %s landed/swing %s sprintHits/landed %s | bot swings/s %.2f sprintHits/landed %s%n", a.oSwings / (a.ticks / 20), pct(a.oContacts, a.oSwings), pct(a.oLanded, a.oSwings), pct(a.oSprintHits, a.oLanded), a.swings / (a.ticks / 20), pct(a.sprintHits, a.landed));
            System.out.printf(Locale.ROOT, "misses per swing: bot aim %s reach %s (avg dist %.2f) | opp aim %s reach %s (avg dist %.2f)%n", pct(a.bMissAim, a.swings), pct(a.bOut, a.swings), a.bMissDist / Math.max(1, a.bMissAim + a.bOut), pct(a.oMissAim, a.oSwings), pct(a.oOut, a.oSwings), a.oMissDist / Math.max(1, a.oMissAim + a.oOut));
            System.out.printf(Locale.ROOT, "win %.0f%% (%d-%d-%d) avg %.1fs acc %s landed/swing %s kb %.3f/%.3f ends %s%n", a.wr() * 100, a.wins, a.draws, a.losses, a.ticks / 20 / a.n,
                    pct(a.contacts, a.swings), pct(a.landed, a.swings), a.kb / Math.max(1, a.kbN), a.kbJR / Math.max(1, a.kbNJR), a.ends);
            return;
        }
        if (only.equals("trace")) {
            // one fight, printed: trace <mode> <old> <skill> <human>
            TRACE = true;
            World tw = new World();
            tw.round = args[2].equals("SUMO");
            Result r = duel(args[2], Boolean.parseBoolean(args[3]), DuelBrain.Skill.valueOf(args[4]), args[5], null, n, tw, 20, false);
            System.out.println("winner " + (r.winner == null ? "-" : r.winner.name) + " " + r.end + " ticks " + r.ticks);
            return;
        }
        long seed0 = 20261115L;
        long started = System.nanoTime();
        DuelBrain.Skill[] skills = DuelBrain.Skill.values();
        String[] humans = {"Beginner", "Average", "Strafer", "Tryhard", "Runner", "Camper"};
        // modes: [mode, old combat]
        Object[][] modes = {{"CLASSIC", true}, {"CLASSIC", false}, {"NODEBUFF", true}, {"SUMO", true}, {"BOXING", true}, {"GAPPLE", false}, {"NETHERITE", false}};
        p("# Duels AI – simulation report");
        p("");
        p("Fights per cell: " + n + ", seed " + seed0 + ". Win rate = AI wins (draws count half), 95% interval.");
        p("");
        int total = 0;
        Map<String, Agg> grand = new LinkedHashMap<>();
        if (only.equals("all") || only.equals("humans")) {
            for (Object[] m : modes) {
                String mode = (String) m[0];
                boolean old = (Boolean) m[1];
                World w = new World();
                w.round = mode.equals("SUMO");
                p("## " + mode + (old ? " (1.8 combat)" : " (1.9+ combat)") + " – AI vs human archetypes");
                p("");
                p("| AI level | " + String.join(" | ", humans) + " |");
                p("|---|" + "---|".repeat(humans.length));
                for (DuelBrain.Skill sk : skills) {
                    StringBuilder row = new StringBuilder("| " + sk + " |");
                    for (String h : humans) {
                        Agg a = new Agg();
                        for (int i = 0; i < n; i++) a.add(duel(mode, old, sk, h, null, seed0 + total++ * 7919L, w, 20, false));
                        grand.computeIfAbsent(sk.name(), k -> new Agg());
                        merge(grand.get(sk.name()), a);
                        row.append(String.format(Locale.ROOT, " %3.0f%% %s |", a.wr() * 100, a.ci()));
                    }
                    p(row.toString());
                }
                p("");
            }
            p("## Per level (all modes and human archetypes together)");
            p("");
            p("| Level | Fights | Win rate | Avg fight (s) | Swing accuracy (ray on hitbox) | Hits that counted / swing | Swings/s in fight | Crits | Sprint hits | W-taps | S-taps | Jump resets | KB after hit (normal / jump reset) | Mistakes / fight | Max head turn °/tick |");
            p("|---|---|---|---|---|---|---|---|---|---|---|---|---|---|---|");
            for (var e : grand.entrySet()) {
                Agg a = e.getValue();
                double secs = a.ticks / 20;
                long mist = Arrays.stream(a.mistakes).sum();
                p(String.format(Locale.ROOT, "| %s | %d | %.0f%% | %.1f | %s | %s | %.2f | %.0f | %.0f | %.0f | %.0f | %.0f | %.3f / %.3f | %.2f | %.1f |",
                        e.getKey(), a.n, a.wr() * 100, secs / a.n, pct(a.contacts, a.swings), pct(a.landed, a.swings), a.swings / Math.max(1, secs),
                        a.crits, a.sprintHits, a.wtaps, a.staps, a.jumpResets, a.kb / Math.max(1, a.kbN), a.kbJR / Math.max(1, a.kbNJR),
                        (double) mist / a.n, a.maxTurn));
            }
            p("");
            p("### Tactics (time share and damage balance while used, all fights)");
            p("");
            p("| Level | " + String.join(" | ", Arrays.stream(DuelBrain.Tactic.values()).map(Enum::name).toList()) + " |");
            p("|---|---|---|---|---|---|");
            for (var e : grand.entrySet()) {
                Agg a = e.getValue();
                double all = Arrays.stream(a.tTicks).sum();
                StringBuilder row = new StringBuilder("| " + e.getKey() + " |");
                for (int i = 0; i < 5; i++) {
                    double bal = a.tDealt[i] - a.tTaken[i];
                    double secs = a.tTicks[i] / 20;
                    row.append(String.format(Locale.ROOT, " %s time, %+.2f dmg/s |", pct(a.tTicks[i], all), secs > 0 ? bal / secs : 0));
                }
                p(row.toString());
            }
            p("");
            p("### Mistakes by kind (per 10 fights)");
            p("");
            p("| Level | " + String.join(" | ", Arrays.stream(DuelBrain.Mistake.values()).map(Enum::name).toList()) + " |");
            p("|---|---|---|---|---|---|---|");
            for (var e : grand.entrySet()) {
                Agg a = e.getValue();
                StringBuilder row = new StringBuilder("| " + e.getKey() + " |");
                for (long m : a.mistakes) row.append(String.format(Locale.ROOT, " %.1f |", m * 10.0 / a.n));
                p(row.toString());
            }
            p("");
        }
        if (only.equals("all") || only.equals("ladder")) {
            p("## Ladder: AI vs AI one level lower (and the same level)");
            p("");
            p("| Mode | " + "EASY vs EASY | NORMAL vs EASY | HARD vs NORMAL | EXPERT vs HARD | MASTER vs EXPERT | MASTER vs MASTER |");
            p("|---|---|---|---|---|---|---|");
            Object[][] lmodes = {{"CLASSIC", true}, {"CLASSIC", false}, {"NODEBUFF", true}, {"SUMO", true}, {"BOXING", true}, {"ARCHER", true}, {"MACE", false}, {"NETHERITE", false}};
            for (Object[] m : lmodes) {
                String mode = (String) m[0];
                boolean old = (Boolean) m[1];
                World w = new World();
                w.round = mode.equals("SUMO");
                StringBuilder row = new StringBuilder("| " + mode + (old ? " 1.8" : " 1.9+") + " |");
                int[][] pairs = {{0, 0}, {1, 0}, {2, 1}, {3, 2}, {4, 3}, {4, 4}};
                for (int[] pr : pairs) {
                    Agg a = new Agg();
                    for (int i = 0; i < n; i++) a.add(duel(mode, old, skills[pr[0]], null, skills[pr[1]], seed0 + total++ * 7919L, w, 20, false));
                    row.append(String.format(Locale.ROOT, " %3.0f%% %s (%.0fs) |", a.wr() * 100, a.ci(), a.ticks / 20 / a.n));
                }
                p(row.toString());
            }
            p("");
        }
        if (only.equals("all") || only.equals("scenarios")) {
            p("## Situations");
            p("");
            // low health: starts at 6 health against a full-health opponent
            p("### Starting at 6 health (CLASSIC 1.8 and NODEBUFF) vs Average");
            p("");
            p("| Level | CLASSIC win | heals used | NODEBUFF win | heals used |");
            p("|---|---|---|---|---|");
            for (DuelBrain.Skill sk : skills) {
                Agg c1 = new Agg(), c2 = new Agg();
                for (int i = 0; i < n; i++) c1.add(duel("CLASSIC", true, sk, "Average", null, seed0 + total++ * 7919L, new World(), 6, false));
                for (int i = 0; i < n; i++) c2.add(duel("NODEBUFF", true, sk, "Average", null, seed0 + total++ * 7919L, new World(), 6, false));
                p(String.format(Locale.ROOT, "| %s | %.0f%% | %.1f | %.0f%% | %.1f |", sk, c1.wr() * 100, c1.heals / c1.n, c2.wr() * 100, c2.heals / c2.n));
            }
            p("");
            p("### Sumo, starting 1.2 blocks from the edge vs Average");
            p("");
            p("| Level | Win rate | Lost by falling off |");
            p("|---|---|---|");
            for (DuelBrain.Skill sk : skills) {
                World w = new World();
                w.round = true;
                Agg a = new Agg();
                for (int i = 0; i < n; i++) a.add(duel("SUMO", true, sk, "Average", null, seed0 + total++ * 7919L, w, 20, true));
                p(String.format(Locale.ROOT, "| %s | %.0f%% | %d of %d |", sk, a.wr() * 100, a.losses, a.n));
            }
            p("");
            p("### Information audit: a pillar between them (the opponent hides behind it)");
            p("");
            p("The AI's aim is \"on target\" when within 6° of the opponent's true direction. With the opponent hidden it may only");
            p("remember, guess or hear: being on target while hidden as often as while visible would mean it knows more than it should.");
            p("");
            p("| Level | On target while visible | On target while hidden | Hidden share of the fight |");
            p("|---|---|---|---|");
            for (DuelBrain.Skill sk : skills) {
                World w = new World();
                w.boxes.add(new double[]{3, -1.5, 5, 1.5, 3});
                Agg a = new Agg();
                for (int i = 0; i < n; i++) a.add(duel("CLASSIC", true, sk, "Hider", null, seed0 + total++ * 7919L, w, 20, false));
                p(String.format(Locale.ROOT, "| %s | %s | %s | %s |", sk, pct(a.visibleOn, a.visibleTicks), pct(a.hiddenOn, a.hiddenTicks), pct(a.hiddenTicks, a.hiddenTicks + a.visibleTicks)));
            }
            p("");
            p("### Invariants over every fight above");
            p("");
            p(String.format(Locale.ROOT, "- Largest turn of the AI's head in one tick: %.1f° (cap 40°, no instant turns)", MAX_TURN));
            p(String.format(Locale.ROOT, "- Fastest step of the AI on its own legs (not knocked back): %.3f blocks/tick without Speed, %.3f with Speed (vanilla: the tick of a sprint jump reaches ~0.5-0.6, sprint-jumping averages 0.356 = 7.1 m/s)", MAX_STEP, MAX_STEP_SPEED));
            p("- Hits are only counted when the look ray meets the hitbox within 3.0 blocks with no block in between (enforced by the simulation, as by DuelBot in the game)");
            p(String.format(Locale.ROOT, "- Thinking time of the AI: %.1f µs a tick on average (%d ticks); 20 bots fighting at once ≈ %.2f ms of the 50 ms tick", THINK_NS / 1000.0 / Math.max(1, THINKS), THINKS, THINK_NS / 1e6 / Math.max(1, THINKS) * 20));
            p("");
        }
        double secs = (System.nanoTime() - started) / 1e9;
        p(String.format(Locale.ROOT, "Simulated %d fights in %.1f s.", total, secs));
        String file = args.length > 2 ? args[2] : null;
        if (file != null) java.nio.file.Files.writeString(java.nio.file.Path.of(file), out.toString());
    }

    static void merge(Agg into, Agg a) {
        into.n += a.n;
        into.wins += a.wins;
        into.draws += a.draws;
        into.losses += a.losses;
        into.ticks += a.ticks;
        into.swings += a.swings;
        into.contacts += a.contacts;
        into.landed += a.landed;
        into.crits += a.crits;
        into.sprintHits += a.sprintHits;
        into.dealt += a.dealt;
        into.taken += a.taken;
        into.kb += a.kb;
        into.kbN += a.kbN;
        into.kbJR += a.kbJR;
        into.kbNJR += a.kbNJR;
        into.wtaps += a.wtaps;
        into.staps += a.staps;
        into.jumpResets += a.jumpResets;
        into.critJumps += a.critJumps;
        into.heals += a.heals;
        into.maxTurn = Math.max(into.maxTurn, a.maxTurn);
        into.outOfReach += a.outOfReach;
        into.noLos += a.noLos;
        for (int i = 0; i < a.mistakes.length; i++) into.mistakes[i] += a.mistakes[i];
        for (int i = 0; i < 5; i++) {
            into.tTicks[i] += a.tTicks[i];
            into.tDealt[i] += a.tDealt[i];
            into.tTaken[i] += a.tTaken[i];
            into.tUses[i] += a.tUses[i];
        }
        into.thinkNanos += a.thinkNanos;
        into.thinks += a.thinks;
    }

    // ================================================================ geometry

    /** Look direction (x, y, z) of a yaw and pitch. */
    static double[] dir(float yaw, float pitch) {
        double y = Math.toRadians(yaw), p = Math.toRadians(pitch);
        return new double[]{-Math.sin(y) * Math.cos(p), -Math.sin(p), Math.cos(y) * Math.cos(p)};
    }

    /** Distance along a ray to a box, or -1. */
    static double rayBox(double ox, double oy, double oz, double[] d, double x0, double y0, double z0, double x1, double y1, double z1) {
        double tmin = 0, tmax = 1e9;
        double[] o = {ox, oy, oz}, lo = {x0, y0, z0}, hi = {x1, y1, z1};
        for (int i = 0; i < 3; i++) {
            if (Math.abs(d[i]) < 1e-9) {
                if (o[i] < lo[i] || o[i] > hi[i]) return -1;
            } else {
                double a = (lo[i] - o[i]) / d[i], b = (hi[i] - o[i]) / d[i];
                if (a > b) {
                    double t = a;
                    a = b;
                    b = t;
                }
                tmin = Math.max(tmin, a);
                tmax = Math.min(tmax, b);
                if (tmin > tmax) return -1;
            }
        }
        return tmin;
    }
}
