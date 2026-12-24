package eu.theredline.core;

import java.util.Random;

/**
 * The mind of a Duels AI opponent. It knows nothing of the server: {@link DuelBot} fills a {@link Sense} every tick
 * from the game and carries out the {@link Control} it gets back, and the offline duel simulator (plugin-src/sim) does
 * the same with its own copy of the vanilla physics. So what is tested there is exactly what plays here.
 * <p>
 * What makes it play like a person and not like a script:
 * <ul>
 * <li>It sees the opponent only with line of sight and in its field of view (the body fills that in), and a reaction
 * time late. Better players predict where that late picture has moved on. Behind a wall it only remembers and hears.</li>
 * <li>It turns its head with a limited speed and acceleration, with a smooth tremble and overshoot, so it can be
 * strafed out of its aim. A hit only lands when the body's real look ray meets the real hitbox in reach.</li>
 * <li>It moves with the keys a player has (forward/back, strafe, sprint, jump): sprinting needs forward, running away
 * needs turning round, eating slows it down.</li>
 * <li>It clicks at a human, uneven rate (1.8 combat) or waits for its own attack charge (1.9+ combat).</li>
 * <li>Tactics (trading, combos, baiting, escaping, crits, retreating to heal) are chosen by how well they have been
 * working against this opponent, with the personality of this bot and some randomness.</li>
 * <li>It makes mistakes: hesitation, lapses of aim, overrunning, wrong strafes, misjudged reach, forgetting the edge.</li>
 * </ul>
 */
final class DuelBrain {

    // ================================================================ skill levels

    enum Skill { EASY, NORMAL, HARD, EXPERT, MASTER }

    /** The numbers of a skill level. Ticks are 1/20 s, angles degrees, distances blocks. */
    static final class Prof {
        /** Reaction time (mean, jitter) in ticks; share of that delay it predicts away (0..1). */
        double reaction, reactionJitter, predict;
        /** Head turning: max speed, max change of speed per tick, share of the error corrected per tick, tremble. */
        double maxTurn, turnAccel, aimGain, aimNoise;
        /** 1.8 combat: clicks a second (mean, spread). 1.9+: the charge it waits for, chance a tick to swing anyway. */
        double cps, cpsSd, minCharge, spam;
        /** Chances (0..1) of using a technique when it fits. */
        double strafe, wtap, stap, jumpReset, crit, hitSelect, combo;
        /** Jump reset timing error (ticks). */
        double jumpResetErr;
        /** The distance it likes to trade at; where it starts clicking; how far off the crosshair it still clicks. */
        double spacing, clickRange, aimCheck, oldClickRange, oldAimCheck;
        /** Keeping its distance instead of holding W into the opponent (0..1). */
        double discipline;
        /** Heals at this much health (with absorption); chance of backing off before healing. */
        double healAt, retreat;
        /** Ticks it looks ahead for a drop; chance a tick that it pays attention to the edge. */
        double edgeLook, edgeCare;
        /** Mistakes a second. */
        double mistakes;
        /** How strongly it adapts its tactics to what works against this opponent (0..1). */
        double adapt;
        /** Bow: ticks of draw it wants, aim error, how much it leads a moving target. */
        double bowDraw, bowErr, lead;
        /** Shield and pearl use (0..1). */
        double shield, pearl;
        /** How readily it backs off when comboed, and baits (multipliers of those tactics). */
        double escape = 1, bait = 1;
        /** Ticks between tactical decisions. */
        int decide;
    }

    static Prof prof(Skill s) {
        Prof p = new Prof();
        switch (s) {
            case EASY -> {
                p.reaction = 6.5; p.reactionJitter = 2.5; p.predict = 0.55;
                p.maxTurn = 15; p.turnAccel = 8; p.aimGain = 0.35; p.aimNoise = 3.5;
                p.cps = 7; p.cpsSd = 1.6; p.minCharge = 0.7; p.spam = 0.04;
                p.strafe = 0.12; p.wtap = 0; p.stap = 0; p.jumpReset = 0; p.crit = 0; p.hitSelect = 0; p.combo = 0.1;
                p.jumpResetErr = 4;
                p.spacing = 1.8; p.clickRange = 4.2; p.aimCheck = 45; p.discipline = 0; p.oldClickRange = 4.3; p.oldAimCheck = 60;
                p.healAt = 5; p.retreat = 0; p.edgeLook = 3; p.edgeCare = 0.45; p.mistakes = 0.35; p.adapt = 0;
                p.bowDraw = 12; p.bowErr = 6; p.lead = 0; p.shield = 0; p.pearl = 0; p.decide = 12;
            }
            case NORMAL -> {
                p.reaction = 5; p.reactionJitter = 1.8; p.predict = 0.72;
                p.maxTurn = 20; p.turnAccel = 7; p.aimGain = 0.38; p.aimNoise = 3.2;
                p.cps = 8.5; p.cpsSd = 1.4; p.minCharge = 0.78; p.spam = 0.03;
                p.strafe = 0.5; p.wtap = 0.25; p.stap = 0.05; p.jumpReset = 0.15; p.crit = 0.12; p.hitSelect = 0.15; p.combo = 0.4;
                p.jumpResetErr = 2.2;
                p.spacing = 2.5; p.clickRange = 3.5; p.aimCheck = 22; p.discipline = 0.4; p.oldClickRange = 3.9; p.oldAimCheck = 45;
                p.healAt = 7; p.retreat = 0.3; p.edgeLook = 7; p.edgeCare = 0.85; p.mistakes = 0.18; p.adapt = 0.15;
                p.bowDraw = 16; p.bowErr = 3.5; p.lead = 0.4; p.shield = 0.15; p.pearl = 0; p.decide = 9;
            }
            case HARD -> {
                p.reaction = 4.5; p.reactionJitter = 1.5; p.predict = 0.78;
                p.maxTurn = 24; p.turnAccel = 8; p.aimGain = 0.43; p.aimNoise = 2.6;
                p.cps = 9.5; p.cpsSd = 1.2; p.minCharge = 0.88; p.spam = 0.01;
                p.strafe = 0.75; p.wtap = 0.6; p.stap = 0.12; p.jumpReset = 0.3; p.crit = 0.3; p.hitSelect = 0.45; p.combo = 0.6;
                p.jumpResetErr = 1.5;
                p.spacing = 2.7; p.clickRange = 3.4; p.aimCheck = 14; p.discipline = 0.65; p.oldClickRange = 3.9; p.oldAimCheck = 40;
                p.healAt = 8; p.retreat = 0.6; p.edgeLook = 8; p.edgeCare = 0.92; p.mistakes = 0.1; p.adapt = 0.35;
                p.bowDraw = 19; p.bowErr = 2; p.lead = 0.75; p.shield = 0.45; p.pearl = 0.3; p.decide = 6;
            }
            case EXPERT -> {
                p.reaction = 4; p.reactionJitter = 1.2; p.predict = 0.84;
                p.maxTurn = 28; p.turnAccel = 10; p.aimGain = 0.5; p.aimNoise = 2;
                p.cps = 10.5; p.cpsSd = 1.1; p.minCharge = 0.93; p.spam = 0;
                p.strafe = 0.88; p.wtap = 0.8; p.stap = 0.25; p.jumpReset = 0.45; p.crit = 0.5; p.hitSelect = 0.7; p.combo = 0.8;
                p.jumpResetErr = 1.1;
                p.spacing = 2.85; p.clickRange = 3.3; p.aimCheck = 10; p.discipline = 0.85; p.oldClickRange = 3.8; p.oldAimCheck = 35;
                p.healAt = 9; p.retreat = 0.85; p.edgeLook = 10; p.edgeCare = 0.97; p.mistakes = 0.05; p.adapt = 0.7;
                p.bowDraw = 20; p.bowErr = 1.3; p.lead = 0.9; p.shield = 0.7; p.pearl = 0.6; p.decide = 5;
            }
            case MASTER -> {
                p.reaction = 3; p.reactionJitter = 0.7; p.predict = 0.92;
                p.maxTurn = 32; p.turnAccel = 12; p.aimGain = 0.56; p.aimNoise = 1.5;
                p.cps = 11.5; p.cpsSd = 1; p.minCharge = 0.96; p.spam = 0;
                p.strafe = 0.95; p.wtap = 0.92; p.stap = 0.35; p.jumpReset = 0.6; p.crit = 0.6; p.hitSelect = 0.85; p.combo = 0.9;
                p.jumpResetErr = 0.8;
                p.spacing = 2.9; p.clickRange = 3.25; p.aimCheck = 8; p.discipline = 0.95; p.oldClickRange = 3.8; p.oldAimCheck = 35;
                p.healAt = 10; p.retreat = 0.95; p.edgeLook = 12; p.edgeCare = 0.99; p.mistakes = 0.03; p.adapt = 1;
                p.bowDraw = 20; p.bowErr = 1; p.lead = 0.95; p.shield = 0.85; p.pearl = 0.8; p.decide = 4;
            }
        }
        return p;
    }

    /** What makes one bot of a level fight a little differently from the next. */
    static final class Persona {
        double aggression, jumpy, strafeLen, patience, clicks, aimHeight;
        int side;

        static Persona roll(Random r) {
            Persona q = new Persona();
            q.aggression = clamp(0.6 + r.nextGaussian() * 0.17, 0.2, 0.95);
            q.jumpy = clamp(0.15 + r.nextGaussian() * 0.15, 0, 0.6);
            q.strafeLen = 10 + r.nextInt(22);
            q.patience = clamp(0.5 + r.nextGaussian() * 0.2, 0.1, 0.9);
            q.clicks = clamp(1 + r.nextGaussian() * 0.08, 0.85, 1.15);
            q.aimHeight = 1.0 + r.nextDouble() * 0.45;
            q.side = r.nextBoolean() ? 1 : -1;
            return q;
        }
    }

    // ================================================================ the mode it plays

    enum Heal { NONE, POT, GAPPLE }

    /** The rules and the kit of the mode, as far as the mind needs them. */
    static final class Style {
        boolean newCombat, damage = true, boxing, sumo, edges, archer, bowSecondary, spleef, bowSpleef, mace, shield, axe, crits = true;
        /** 1.9+ combat: ticks to a full attack charge (20 / attack speed). */
        double attackTicks = 12.5;
        /** Hurt immunity of the mode (max no-damage ticks); hits land again after half of it. */
        int immunity = 20;
        Heal heal = Heal.NONE;
        int heals, arrows, pearls;
        double reach = 3.0;
        /** Middle of the arena, when it is a platform (a player sees where the middle is). */
        boolean hasCenter;
        double centerX, centerZ;
        /** Radius of the platform (sumo, spleef); 0 when unknown. */
        double radius;

        /** By the mode's name (Duels.Mode), the combat style and its kit. */
        static Style of(String mode, boolean old) {
            Style s = new Style();
            s.newCombat = !old;
            switch (mode) {
                case "SUMO" -> { s.damage = false; s.sumo = true; s.edges = true; s.crits = false; }
                case "BOXING" -> { s.damage = false; s.boxing = true; s.crits = false; }
                case "NODEBUFF" -> { s.heal = Heal.POT; s.heals = 31; s.pearls = 16; }
                case "COMBO" -> { s.heal = Heal.GAPPLE; s.heals = 32; s.immunity = 3; }
                case "GAPPLE" -> { s.heal = Heal.GAPPLE; s.heals = 64; }
                case "CLASSIC" -> { s.heal = Heal.GAPPLE; s.heals = 3; s.bowSecondary = true; s.arrows = 8; }
                case "ARCHER" -> { s.archer = true; s.arrows = 100000; }
                case "NETHERITE" -> { s.heal = Heal.GAPPLE; s.heals = 12; s.shield = true; s.axe = true; s.pearls = 8; s.newCombat = true; }
                case "MACE" -> { s.heal = Heal.GAPPLE; s.heals = 8; s.shield = true; s.mace = true; s.newCombat = true; s.attackTicks = 20 / 0.6; }
                case "SPLEEF" -> { s.damage = false; s.spleef = true; s.edges = true; s.newCombat = true; s.crits = false; }
                case "BOW_SPLEEF" -> { s.damage = false; s.bowSpleef = true; s.edges = true; s.newCombat = true; s.crits = false; s.arrows = 100000; }
                default -> {}
            }
            return s;
        }
    }

    // ================================================================ the interface to the body

    /** The world around it, asked through the body (blocks only, never entities). */
    interface Env {
        /** Solid ground somewhere in the 3 blocks under this point (no drop into the void). */
        boolean support(double x, double y, double z);

        /** A block at foot height here that is in the way (a step up needs a jump). */
        boolean blocked(double x, double y, double z);

        /** Two blocks high in the way: no jumping over it. */
        boolean wall(double x, double y, double z);
    }

    /** What it knows this tick: itself in full, the opponent only as far as it can see or hear them. */
    static final class Sense {
        long tick;
        // itself
        double x, y, z, vx, vy, vz;
        float yaw, pitch;
        boolean onGround, sprinting, usingItem, blocking;
        double health, maxHealth = 20, absorption;
        /** Its own attack charge 0..1 (1.9+ combat; 1 in 1.8 combat). */
        double cooldown = 1;
        /** Ticks since it was last hurt (large when never). */
        int hurtAgo = 1000;
        // the opponent, as it appears to it this tick (filled only when visible)
        boolean visible;
        double tx, ty, tz, tvx, tvy, tvz;
        float tyaw;
        boolean tOnGround, tSwing, tHurt, tUsing, tSprint, tBlocking, tBow;
        /** Heard but not seen (hits, footsteps): a rough position. */
        boolean heard;
        double hx, hy, hz;
    }

    enum Action { NONE, POT, EAT, DRAW, RELEASE, SHIELD_UP, SHIELD_DOWN, PEARL, WIND_JUMP, DIG }

    /** The keys it presses and where it looks. */
    static final class Control {
        /** Forward (+) / back (-), left (+) / right (-), as the vanilla input (-1..1). */
        double forward, strafe;
        boolean sprint, jump, attack;
        /** This swing with the axe (it switches for one hit: an axe takes a raised shield out for 5 s). */
        boolean axe;
        float yaw, pitch;
        Action action = Action.NONE;
        /** Bow: draw ticks at the release (power follows from it). */
        int drawn;

        void clear() {
            forward = strafe = 0;
            sprint = jump = attack = axe = false;
            action = Action.NONE;
            drawn = 0;
        }
    }

    // ================================================================ statistics (for the simulator and /duels aistats)

    enum Tactic { TRADE, COMBO, BAIT, ESCAPE, CRIT }

    enum Mistake { HESITATE, LAPSE, OVERRUN, WRONG_STRAFE, MISJUDGE, EDGE_BLIND }

    static final class Stats {
        long swings, contacts, landed, crits, sprintHits, wtaps, staps, jumpResets, critJumps, heals, healsHit, pearls, blocks, shots, shotsHit;
        final long[] mistakes = new long[Mistake.values().length];
        final long[] tacticTicks = new long[Tactic.values().length];
        final double[] tacticDealt = new double[Tactic.values().length], tacticTaken = new double[Tactic.values().length];
        final long[] tacticUses = new long[Tactic.values().length];
        long thinkNanos, thinks;
        /** The largest turn of the head in one tick, degrees. */
        double maxTurnSeen;
    }

    // ================================================================ state

    enum State { APPROACH, FIGHT, RETREAT, HEAL, KITE, SEARCH }

    final Skill skill;
    final Prof p;
    final Persona me;
    final Style style;
    final Stats stats = new Stats();
    private final Random rnd;

    State state = State.APPROACH;
    Tactic tactic = Tactic.TRADE;
    int healsLeft, arrowsLeft, pearlsLeft;

    // memory of what it saw, for the reaction delay
    private static final int MEM = 48;
    private final Obs[] mem = new Obs[MEM];
    private long firstTick = Long.MIN_VALUE;
    private double delayNow;

    // belief about the opponent
    boolean known;
    long seenAt = -100000;
    double bx, by, bz, bvx, bvz;
    private float byaw;
    /** When it saw them swing, and when it saw them get hurt (the first tick of the red flash). */
    private long bSwingAt = -1000, bHurtAt = -1000;
    private boolean bUsing, bBlocking, bBow, bHurt;

    // opponent model (moving averages)
    private double oApproach, oLateral, oSwingRate, oFacing;
    private double dealt, taken, oppHpGuess = 20;
    private long lastLanded = -1000, lastHurt = -1000;
    private int hurtStreak, landStreak;
    private final double[] tacticScore = {0, 0, 0, 0, 0};
    private long tacticSince;
    private double dealtAtTactic, takenAtTactic;

    // aim
    private double yawVel, pitchVel;
    private final double nPh1, nPh2, nPh3, nW1, nW2;
    private float aimYaw, aimPitch, lastWantYaw = Float.NaN, lastWantPitch = Float.NaN;
    /** How much of the target's own movement the eye follows (smooth pursuit), by skill. */
    private final double pursuit;
    /** Decided with each tactical decision, not every tick: holds W regardless of distance; strafes. */
    private boolean holdingW, strafing;

    // movement
    private int strafeDir;
    private long strafeSwitch, wtapUntil, stapUntil, hesitateUntil, lapseUntil, overrunUntil, misjudgeUntil, edgeBlindUntil;
    private long nextDecide, retreatSince, jumpAt = -1, lastJump, critSince = -1, nextClickBurst, stuckSince = -1;
    private double clickAcc, cpsNow;
    private double lastX, lastZ;
    private int zig = 1;
    private long zigSwitch;

    // actions
    private long nextHealAt, healStarted = -1, nextPearlAt, shieldUntil, shieldOffUntil, drawSince = -1, nextShotAt, nextDigAt, nextWindAt;
    private boolean healPending, jrPrimed;
    /** How far off this shot is held (rolled once a shot: a hand holds a wrong angle, it doesn't shake at random). */
    private double shotErr;
    private long pearlAimUntil, sumoSideUntil, searchUntil, windAt = -1000;
    private double searchX, searchZ;
    private int sumoSide = 1;
    private float pearlYaw, pearlPitch;
    long shieldDisabledUntil;

    DuelBrain(Skill skill, Style style, Random rnd) {
        this.skill = skill;
        this.p = prof(skill);
        this.style = style;
        this.rnd = rnd;
        this.me = Persona.roll(rnd);
        for (int i = 0; i < MEM; i++) mem[i] = new Obs();
        nPh1 = rnd.nextDouble() * 6.3;
        nPh2 = rnd.nextDouble() * 6.3;
        nPh3 = rnd.nextDouble() * 6.3;
        nW1 = 0.09 + rnd.nextDouble() * 0.06;
        nW2 = 0.23 + rnd.nextDouble() * 0.1;
        strafeDir = me.side;
        healsLeft = style.heals;
        arrowsLeft = style.arrows;
        pearlsLeft = style.pearls;
        delayNow = p.reaction;
        cpsNow = p.cps;
        pursuit = new double[]{0.55, 0.75, 0.85, 0.92, 0.95}[skill.ordinal()];
    }

    private static final class Obs {
        long tick = Long.MIN_VALUE;
        boolean visible, heard, onGround, swing, hurt, using, sprint, blocking, bow;
        double x, y, z, vx, vz, hx, hz;
        float yaw;

        void set(Sense s) {
            tick = s.tick;
            visible = s.visible;
            heard = s.heard;
            if (visible) {
                x = s.tx;
                y = s.ty;
                z = s.tz;
                vx = s.tvx;
                vz = s.tvz;
                yaw = s.tyaw;
                onGround = s.tOnGround;
                swing = s.tSwing;
                hurt = s.tHurt;
                using = s.tUsing;
                sprint = s.tSprint;
                blocking = s.tBlocking;
                bow = s.tBow;
            } else {
                swing = hurt = using = sprint = blocking = bow = false;
            }
            if (heard) {
                hx = s.hx;
                hz = s.hz;
                y = s.hy;
            }
        }
    }

    // ================================================================ feedback from the body

    /** A swing: whether the ray met the hitbox, whether it counted (not in hurt immunity), damage, crit, sprint hit. */
    void onSwing(long tick, boolean contact, boolean registered, double damage, boolean crit, boolean sprintHit) {
        stats.swings++;
        if (contact) stats.contacts++;
        if (!registered) return;
        stats.landed++;
        if (state == State.FIGHT) stats.tacticDealt[tactic.ordinal()] += damage;
        if (crit) stats.crits++;
        if (sprintHit) stats.sprintHits++;
        dealt += damage;
        oppHpGuess = Math.max(1, oppHpGuess - damage * 0.6);
        lastLanded = tick;
        landStreak++;
        hurtStreak = 0;
        // after a hit: let go of W for a moment (w-tap) or step back (s-tap) to keep the distance for the next one
        if (state == State.FIGHT || state == State.APPROACH) {
            double r = rnd.nextDouble();
            if (r < p.stap * (tactic == Tactic.BAIT ? 1.6 : 1)) {
                stapUntil = tick + 2 + rnd.nextInt(3);
                stats.staps++;
            } else if (r < p.stap + p.wtap * (tactic == Tactic.COMBO ? 1.1 : 1)) {
                wtapUntil = tick + 1 + rnd.nextInt(skill.ordinal() >= 3 ? 2 : 4);
                stats.wtaps++;
            }
        }
    }

    /**
     * A hit has just landed on it (the knockback is in its velocity, it hasn't moved yet). A player who timed it jumps
     * now: the jump (with the sprint push forward) eats into the knockback. True: jump this tick.
     */
    boolean reactToHit(long tick, boolean onGround) {
        if (!jrPrimed || !onGround || rnd.nextDouble() >= p.jumpReset) return false;
        stats.jumpResets++;
        return true;
    }

    /** It was hurt (by the opponent or anything else). */
    void onHurt(long tick, double damage) {
        taken += damage;
        if (state == State.FIGHT) stats.tacticTaken[tactic.ordinal()] += damage;
        lastHurt = tick;
        hurtStreak++;
        landStreak = 0;
        if (healStarted >= 0 && style.heal == Heal.GAPPLE) stats.healsHit++;
        // a skilled player switches strafe when hit, to get out of the aim that found it
        if (rnd.nextDouble() < p.strafe * 0.5) strafeDir = -strafeDir;
    }

    void onShot(boolean hit) {
        stats.shots++;
        if (hit) stats.shotsHit++;
    }

    /** The opponent healed where it could see it (potion splash, apple): its guess of their health goes up. */
    void onOpponentHealed(double amount) {
        oppHpGuess = Math.min(20, oppHpGuess + amount);
    }

    // ================================================================ every tick

    void think(Sense s, Env env, Control c) {
        long t0 = System.nanoTime();
        c.clear();
        long t = s.tick;
        perceive(s);
        model(s);
        mistakes(t);
        if (t >= nextDecide) {
            decide(s);
            nextDecide = t + p.decide + rnd.nextInt(3);
        }
        transitions(s);

        double dx = bx - s.x, dz = bz - s.z, dist = Math.hypot(dx, dz);
        float toYaw = yawOf(dx, dz);
        double eyeY = s.y + 1.62;
        float toPitch = (float) -Math.toDegrees(Math.atan2(by + me.aimHeight - eyeY, Math.max(0.3, dist)));

        // --- where it wants to look
        float wantYaw = toYaw, wantPitch = toPitch;
        boolean aimAtTarget = true;
        switch (state) {
            case RETREAT -> {
                // running away means turning round: the opponent goes out of sight for a while
                wantYaw = toYaw + 180 + (float) (me.side * 20);
                wantPitch = 5;
                aimAtTarget = false;
            }
            case HEAL -> {
                if (style.heal == Heal.POT) {
                    wantPitch = 88;
                    aimAtTarget = false;
                }
            }
            case SEARCH -> {
                // where it last knew them, or a place it hasn't looked yet, looking round as it goes
                searchPoint(s, t);
                wantYaw = yawOf(searchX - s.x, searchZ - s.z) + (float) (Math.sin(t * 0.06 + nPh1) * 40);
                wantPitch = 0;
            }
            default -> {}
        }
        if (style.spleef || style.bowSpleef) {
            // spleef: the floor under the opponent, where they are going to be
            double lead = 0.5 + p.lead * 4;
            double fx = bx + bvx * lead - s.x, fz = bz + bvz * lead - s.z;
            wantYaw = yawOf(fx, fz);
            wantPitch = (float) -Math.toDegrees(Math.atan2(by - 0.5 - eyeY, Math.max(0.3, Math.hypot(fx, fz))));
            if (style.bowSpleef) wantPitch = ballistic(s, Math.hypot(fx, fz), by - 0.2 - eyeY, 3.0);
        } else if (drawSince >= 0 && (state == State.KITE || state == State.FIGHT || state == State.APPROACH)) {
            // the bow: ahead of where they run, and higher for the drop
            double power = power(t - drawSince + 4);
            double speed = 3 * Math.max(0.3, power);
            double flight = dist / (speed * 0.95);
            double ax = bx + bvx * flight * p.lead - s.x, az = bz + bvz * flight * p.lead - s.z;
            wantYaw = yawOf(ax, az);
            wantPitch = ballistic(s, Math.hypot(ax, az), by + 1.1 - eyeY, speed);
        }
        if (pearlAimUntil > t) {
            wantYaw = pearlYaw;
            wantPitch = pearlPitch;
            aimAtTarget = false;
        }
        turn(s, wantYaw, wantPitch, t);
        c.yaw = aimYaw;
        c.pitch = aimPitch;

        // --- how it moves
        move(s, env, c, dist, toYaw, t);

        // --- what it does with its hands
        hands(s, env, c, dist, toYaw, toPitch, aimAtTarget, t);

        lastX = s.x;
        lastZ = s.z;
        stats.thinkNanos += System.nanoTime() - t0;
        stats.thinks++;
    }

    // ---------------------------------------------------------------- seeing

    private void perceive(Sense s) {
        long t = s.tick;
        if (firstTick == Long.MIN_VALUE) firstTick = t;
        mem[(int) Math.floorMod(t, (long) MEM)].set(s);
        // the reaction time drifts with attention, and is longer during a lapse
        if (t % 10 == 0) {
            double d = p.reaction + rnd.nextGaussian() * p.reactionJitter * 0.6 + (t < lapseUntil ? 3 : 0);
            delayNow = clamp(d, 2, MEM - 2);
        }
        int d = (int) Math.round(delayNow);
        long pt = t - d;
        boolean fresh = false;
        if (pt >= firstTick) {
            Obs q = mem[(int) Math.floorMod(pt, (long) MEM)];
            if (q.tick == pt && q.visible) {
                // what it sees is d ticks old: better players picture where that has gone since
                double k = p.predict * d;
                bx = q.x + q.vx * k;
                bz = q.z + q.vz * k;
                by = q.y;
                bvx = q.vx;
                bvz = q.vz;
                byaw = q.yaw;
                if (q.swing) bSwingAt = pt;
                // the flash lasts as long as the immunity: it counts from its start, not from the last red tick
                if (q.hurt && !bHurt) bHurtAt = pt;
                bHurt = q.hurt;
                bUsing = q.using;
                bBlocking = q.blocking;
                bBow = q.bow;
                known = true;
                seenAt = pt;
                fresh = true;
            } else if (q.tick == pt && q.heard) {
                // heard, not seen: drifts towards the sound
                bx += (q.hx - bx) * 0.5;
                bz += (q.hz - bz) * 0.5;
                by = q.y;
                if (!known) {
                    bx = q.hx;
                    bz = q.hz;
                }
                known = true;
            }
        }
        if (!fresh) bHurt = false;
        if (!fresh && known) {
            // out of sight: it imagines them going on for a moment, then only remembers where they were
            if (t - seenAt < d + 15) {
                bx += bvx * 0.7;
                bz += bvz * 0.7;
            }
            bvx *= 0.8;
            bvz *= 0.8;
        }
    }

    /** How the opponent plays, from what it has seen. */
    private void model(Sense s) {
        if (!known || s.tick - seenAt > 3) return;
        double dx = s.x - bx, dz = s.z - bz, dist = Math.max(0.1, Math.hypot(dx, dz));
        double approach = (bvx * dx + bvz * dz) / dist;
        double lateral = Math.abs(bvx * -dz + bvz * dx) / dist;
        double a = 0.02;
        oApproach += (approach - oApproach) * a;
        oLateral += (lateral - oLateral) * a;
        float faceErr = Math.abs(wrap(yawOf(dx, dz) - byaw));
        oFacing += ((faceErr < 25 ? 1 : 0) - oFacing) * a;
        if (dist < 4.5) oSwingRate += ((bSwingAt == s.tick - Math.round(delayNow) ? 20 : 0) - oSwingRate) * 0.01;
    }

    // ---------------------------------------------------------------- deciding

    private void decide(Sense s) {
        long t = s.tick;
        holdingW = rnd.nextDouble() > p.discipline;
        strafing = rnd.nextDouble() < p.strafe;
        double hp = s.health + s.absorption;
        double dist = Math.hypot(bx - s.x, bz - s.z);
        boolean canHeal = style.damage && style.heal != Heal.NONE && healsLeft > 0 && t >= nextHealAt;
        // against someone who hits hard and often, it heals a little earlier
        double healAt = p.healAt + p.adapt * clamp((oSwingRate - 4) * 0.3, 0, 2) + (me.patience - 0.5) * 2;
        if (state == State.HEAL || state == State.RETREAT) return;
        if (!known || t - seenAt > 60 + Math.round(delayNow)) {
            state = State.SEARCH;
            return;
        }
        if (canHeal && hp <= healAt) {
            if (dist < 7 && rnd.nextDouble() < p.retreat) {
                state = State.RETREAT;
                retreatSince = t;
            } else {
                state = State.HEAL;
                healPending = true;
            }
            return;
        }
        if (style.archer || style.bowSpleef) {
            state = State.KITE;
            return;
        }
        if (style.bowSecondary && arrowsLeft > 0 && dist > 11 && dist < 30 && s.tick - seenAt < 10) {
            state = State.KITE;
            return;
        }
        double far = state == State.FIGHT ? 6.5 : 5.2;
        state = dist > far ? State.APPROACH : State.FIGHT;
        if (state == State.FIGHT) chooseTactic(s);
    }

    /** Picks a way to fight: what fits the moment, its personality and what has worked so far. */
    private void chooseTactic(Sense s) {
        long t = s.tick;
        // the tactic that just ended: how much it gained with it
        int ti = tactic.ordinal();
        double gain = (dealt - dealtAtTactic) - (taken - takenAtTactic);
        if (t > tacticSince) tacticScore[ti] = tacticScore[ti] * 0.7 + gain * 0.3;
        double[] u = new double[Tactic.values().length];
        boolean landedRecently = t - lastLanded < 20 && lastLanded > lastHurt;
        boolean beingComboed = hurtStreak >= 2 && t - lastHurt < 25;
        u[Tactic.TRADE.ordinal()] = 1.0;
        u[Tactic.COMBO.ordinal()] = landedRecently ? 1.2 + p.combo * me.aggression : 0.3 * p.combo;
        u[Tactic.ESCAPE.ordinal()] = (beingComboed ? 0.8 + p.strafe * (1.2 - me.aggression) : 0.05) * p.escape;
        u[Tactic.BAIT.ordinal()] = p.bait * p.hitSelect * me.patience * (style.newCombat ? 1.0 : 0.45) * (1 + p.adapt * clamp(oApproach * 6, 0, 1));
        u[Tactic.CRIT.ordinal()] = style.newCombat && style.crits ? p.crit * 1.2 : 0;
        if (style.sumo) {
            // sumo: no time to bait, knockback is everything
            u[Tactic.BAIT.ordinal()] *= 0.3;
            u[Tactic.CRIT.ordinal()] = 0;
        }
        // what has paid off against this opponent counts more (its own experience of the match)
        for (int i = 0; i < u.length; i++) u[i] *= Math.exp(clamp(tacticScore[i] * 0.15 * p.adapt, -1.2, 1.2));
        int best = 0;
        double bestV = -1e9;
        for (int i = 0; i < u.length; i++) {
            double v = u[i] + rnd.nextGaussian() * 0.25;
            if (v > bestV) {
                bestV = v;
                best = i;
            }
        }
        Tactic next = Tactic.values()[best];
        if (next != tactic) {
            stats.tacticUses[best]++;
            tacticSince = t;
            dealtAtTactic = dealt;
            takenAtTactic = taken;
        }
        tactic = next;
    }

    /** The states that end on their own. */
    private void transitions(Sense s) {
        long t = s.tick;
        double dist = Math.hypot(bx - s.x, bz - s.z);
        if (state == State.RETREAT) {
            boolean away = dist > 7.5 + me.patience * 3 || t - retreatSince > 30 + me.patience * 20;
            boolean caught = t - lastHurt < 3 && t - retreatSince > 12;
            if (away || caught) {
                state = State.HEAL;
                healPending = true;
            }
        }
        if (state == State.HEAL && !healPending && healStarted < 0) {
            state = dist > 6 ? State.APPROACH : State.FIGHT;
            nextDecide = t + 2;
        }
        if (state == State.SEARCH && known && t - seenAt < 5) nextDecide = t;
        int ti = tactic.ordinal();
        if (state == State.FIGHT) stats.tacticTicks[ti]++;
    }

    // ---------------------------------------------------------------- mistakes

    private void mistakes(long t) {
        if (rnd.nextDouble() >= p.mistakes / 20) return;
        Mistake m = Mistake.values()[rnd.nextInt(Mistake.values().length)];
        stats.mistakes[m.ordinal()]++;
        switch (m) {
            case HESITATE -> hesitateUntil = t + 3 + rnd.nextInt(7);
            case LAPSE -> lapseUntil = t + 10 + rnd.nextInt(15);
            case OVERRUN -> overrunUntil = t + 10 + rnd.nextInt(10);
            case WRONG_STRAFE -> strafeDir = -strafeDir;
            case MISJUDGE -> misjudgeUntil = t + 15 + rnd.nextInt(15);
            case EDGE_BLIND -> edgeBlindUntil = t + 8 + rnd.nextInt(12);
        }
    }

    // ---------------------------------------------------------------- the head

    private void turn(Sense s, float wantYaw, float wantPitch, long t) {
        if (t == firstTick) {
            aimYaw = s.yaw;
            aimPitch = s.pitch;
        }
        // a smooth tremble of the hand, not white noise
        double amp = p.aimNoise * (t < lapseUntil ? 2.2 : 1);
        double ny = amp * (0.6 * Math.sin(t * nW1 + nPh1) + 0.4 * Math.sin(t * nW2 + nPh2));
        double np = amp * 0.45 * Math.sin(t * nW1 * 1.3 + nPh3);
        double gain = p.aimGain * (t < lapseUntil ? 0.4 : 1);
        double maxTurn = Math.min(p.maxTurn, 40);
        double ey = wrap((float) (wantYaw + ny - aimYaw));
        double ep = wantPitch + np - aimPitch;
        // following a moving target: the eye matches its movement (smooth pursuit) and corrects the error on top
        double ff = 0;
        if (!Float.isNaN(lastWantYaw)) {
            double d = wrap(wantYaw - lastWantYaw);
            // only a target that moves on smoothly; a new target (turning round, the floor) is a flick
            // (with a proportional correction of gain g, a target turning r a tick is followed without lag by (1 - g) r)
            if (Math.abs(d) < 20) ff = d * pursuit * (1 - gain);
        }
        lastWantYaw = wantYaw;
        double ffp = 0;
        if (!Float.isNaN(lastWantPitch) && Math.abs(wantPitch - lastWantPitch) < 15) ffp = (wantPitch - lastWantPitch) * pursuit * (1 - gain);
        lastWantPitch = wantPitch;
        double wantVy = clamp(ff + ey * gain, -maxTurn, maxTurn);
        // a big flick overshoots a little, as a hand does
        if (Math.abs(ey) > 30) wantVy *= 1.08 + rnd.nextDouble() * 0.12;
        double wantVp = clamp(ffp + ep * gain, -maxTurn * 0.8, maxTurn * 0.8);
        yawVel += clamp(wantVy - yawVel, -p.turnAccel, p.turnAccel);
        pitchVel += clamp(wantVp - pitchVel, -p.turnAccel, p.turnAccel);
        yawVel = clamp(yawVel, -maxTurn, maxTurn);
        aimYaw = (float) wrap((float) (aimYaw + yawVel));
        aimPitch = (float) clamp(aimPitch + pitchVel, -90, 90);
        stats.maxTurnSeen = Math.max(stats.maxTurnSeen, Math.abs(yawVel));
    }

    // ---------------------------------------------------------------- the legs

    private void move(Sense s, Env env, Control c, double dist, float toYaw, long t) {
        jrPrimed = false;
        if (t < hesitateUntil) return;
        double fwd = 0, side = 0;
        boolean sprint = false, jump = false;
        // where it wants to go, in the world (yaw of travel), and how much
        switch (state) {
            case APPROACH -> {
                fwd = 1;
                sprint = true;
                // a zigzag on the way in (skilled players don't run in a straight line into a bow or a combo)
                if (t >= zigSwitch) {
                    zig = rnd.nextDouble() < p.strafe * 0.7 ? (rnd.nextBoolean() ? 1 : -1) : 0;
                    zigSwitch = t + 8 + rnd.nextInt(18);
                }
                side = zig * 0.6;
                // sprint-jumping is faster over a distance
                if (dist > 8 && s.onGround && rnd.nextDouble() < 0.05 + me.jumpy * 0.3) jump = true;
            }
            case FIGHT -> {
                double ideal = switch (tactic) {
                    case BAIT -> style.reach + 0.55;
                    case ESCAPE -> style.reach + 1.2;
                    case COMBO -> p.spacing + 0.1;
                    default -> p.spacing;
                };
                // a player who doesn't think about distance just holds W
                boolean holdW = holdingW || t < overrunUntil;
                if (t < stapUntil) fwd = -1;
                else if (t < wtapUntil) fwd = 0;
                else if (holdW && tactic != Tactic.ESCAPE) fwd = dist > 0.9 ? 1 : 0;
                else if (dist > ideal + 0.25) fwd = 1;
                else if (dist < ideal - 0.55) fwd = tactic == Tactic.ESCAPE || rnd.nextDouble() < p.discipline ? -1 : 0;
                else fwd = tactic == Tactic.COMBO || tactic == Tactic.TRADE ? 1 : 0;
                // bait: hold back until they step in, then go in with the first hit
                if (tactic == Tactic.BAIT && bSwingAt > t - 12 && dist < style.reach + 0.8) fwd = 1;
                sprint = fwd > 0.8;
                // strafing: switch now and then, sooner when their aim has caught up
                if (strafing || tactic == Tactic.ESCAPE) {
                    if (t >= strafeSwitch) {
                        strafeDir = rnd.nextDouble() < 0.5 + 0.3 * p.adapt * oFacing ? -strafeDir : strafeDir;
                        strafeSwitch = t + (long) (me.strafeLen * (0.5 + rnd.nextDouble()));
                    }
                    side = strafeDir * (tactic == Tactic.ESCAPE ? 1 : 0.75 + 0.25 * p.strafe);
                }
                if (style.sumo && style.hasCenter) side = sumoStrafe(s) * Math.max(0.5, Math.abs(side));
                // they hold a shield up and it has no axe: round to their side, where the shield doesn't cover
                if (bBlocking && !style.axe && t - seenAt < 8 && strafing) {
                    side = strafeDir;
                    fwd = dist > 2.2 ? 1 : 0.3;
                    sprint = fwd > 0.8;
                }
                // crits (1.9+): stop sprinting, jump, come down on them with a full charge
                if (tactic == Tactic.CRIT && s.onGround && dist < style.reach + 0.6 && cooldownSoon(s, 7) && critSince < 0) {
                    critSince = t;
                    stats.critJumps++;
                }
                if (critSince >= 0) {
                    long k = t - critSince;
                    if (k == 0) fwd = 0; // lets go of W: no more sprint (a sprinting hit is never a crit)
                    else if (k == 1 && s.onGround) {
                        jump = true;
                        sprint = false;
                        fwd = 0.9;
                    } else if (k > 1) {
                        sprint = false;
                        fwd = Math.min(fwd, 0.7);
                        if (s.onGround && k > 3 || k > 20) critSince = -1;
                    }
                }
                // jump reset: it gets ready to jump the moment the next hit lands (see reactToHit); a less exact
                // player sometimes jumps too early instead, which only makes it fly further
                jrPrimed = s.onGround && dist < style.reach + 1 && fwd >= 0.8 && critSince < 0 && style.immunity > 5;
                if (jrPrimed && t - lastHurt > style.immunity / 2 - 2 && t - lastHurt < style.immunity / 2 + 2
                        && rnd.nextDouble() < (1 - p.jumpReset) * p.jumpResetErr * 0.04) jump = true;
                // up in the air after a wind charge: steer at them to land the smash
                if (style.mace && !s.onGround && t - windAt < 60) {
                    fwd = dist > 0.8 ? 1 : 0;
                    sprint = false;
                }
                // some players hop around in a fight
                if (s.onGround && rnd.nextDouble() < me.jumpy * 0.02) jump = true;
            }
            case RETREAT -> {
                fwd = 1;
                sprint = true;
                side = me.side * 0.3;
                if (s.onGround && rnd.nextDouble() < 0.08) jump = true;
            }
            case HEAL -> {
                // back off sideways while drinking or eating
                fwd = dist < 5 ? -1 : 0;
                side = strafeDir;
            }
            case KITE -> {
                double lo = style.bowSpleef ? 6 : style.archer ? 8 : 10, hi = style.bowSpleef ? 12 : style.archer ? 16 : 22;
                if (dist < lo) fwd = -1;
                else if (dist > hi) {
                    fwd = 1;
                    sprint = drawSince < 0;
                }
                if (t >= strafeSwitch) {
                    strafeDir = rnd.nextBoolean() ? 1 : -1;
                    strafeSwitch = t + (long) (me.strafeLen * (0.7 + rnd.nextDouble()));
                }
                side = rnd.nextDouble() < p.strafe + 0.2 ? strafeDir : 0;
                if (style.archer && dist < 3.2) fwd = 1;
            }
            case SEARCH -> {
                double[] l = localDir(searchX - s.x, searchZ - s.z, s.yaw);
                double far = Math.hypot(searchX - s.x, searchZ - s.z);
                fwd = far > 1.5 ? l[0] : 0;
                side = far > 1.5 ? l[1] : 0;
                sprint = far > 6 && fwd > 0.8;
            }
        }
        if (style.spleef && state != State.HEAL) {
            // spleef: close enough to reach their floor, not so close they reach ours
            fwd = dist > 3.8 ? 1 : dist < 2.4 ? -1 : 0;
            sprint = fwd > 0 && dist > 6;
            if (t >= strafeSwitch) {
                strafeDir = rnd.nextBoolean() ? 1 : -1;
                strafeSwitch = t + (long) (me.strafeLen * (0.7 + rnd.nextDouble()));
            }
            side = strafeDir * 0.7 * (0.3 + p.strafe);
        }

        // on a platform: a player sees the edge coming and works back towards the middle (better ones earlier)
        if (style.hasCenter && style.radius > 0 && state != State.RETREAT) {
            double cx = style.centerX - s.x, cz = style.centerZ - s.z, r = Math.hypot(cx, cz);
            double margin = 1.6 + 2.0 * (p.edgeCare - 0.4) / 0.6;
            double over = r - (style.radius - margin);
            if (over > 0 && t >= edgeBlindUntil) {
                double[] l = localDir(cx, cz, s.yaw);
                double w = clamp(over / margin * 1.6, 0, 1) * (0.6 + 0.4 * p.edgeCare);
                fwd = fwd * (1 - w) + l[0] * w * 1.5;
                side = side * (1 - w) + l[1] * w * 1.5;
                if (fwd < 0.8) sprint = false;
            }
        }
        // obstacles: hop onto a step, find a way round a wall
        double[] dir = worldDir(fwd, side, s.yaw);
        if (s.onGround && (dir[0] != 0 || dir[1] != 0)) {
            double ax = s.x + dir[0] * 0.75, az = s.z + dir[1] * 0.75;
            if (env.wall(ax, s.y, az)) {
                side = side == 0 ? strafeDir : side;
                fwd = Math.min(fwd, 0.3);
            } else if (env.blocked(ax, s.y, az)) jump = true;
        }
        // stuck (no progress although it walks): sideways and hop for a moment
        boolean walking = Math.abs(fwd) > 0.5 || Math.abs(side) > 0.5;
        if (walking && Math.hypot(s.x - lastX, s.z - lastZ) < 0.02 && !s.usingItem) {
            if (stuckSince < 0) stuckSince = t;
        } else stuckSince = -1;
        if (stuckSince >= 0 && t - stuckSince > 15) {
            side = strafeDir;
            jump = s.onGround;
            if (t - stuckSince > 30) {
                strafeDir = -strafeDir;
                stuckSince = t;
            }
        }

        // the edge: never walk off a platform it is paying attention to
        if ((style.edges || style.hasCenter) && t >= edgeBlindUntil && rnd.nextDouble() < p.edgeCare) {
            double[] safe = edgeSafe(s, env, fwd, side, sprint);
            if (safe != null) {
                fwd = safe[0];
                side = safe[1];
                if (safe[2] == 0) sprint = false;
                if (safe[0] <= 0) jump = false;
            }
        } else if (!style.edges && s.onGround && (fwd != 0 || side != 0)) {
            // in a normal arena only a real cliff in front counts
            double[] d = worldDir(fwd, side, s.yaw);
            if (!env.support(s.x + d[0] * 2.2, s.y, s.z + d[1] * 2.2)) {
                fwd = -fwd * 0.5;
                side = -side;
                sprint = false;
            }
        }
        c.forward = clamp(fwd, -1, 1);
        c.strafe = clamp(side, -1, 1);
        c.sprint = sprint && c.forward >= 0.8;
        c.jump = jump;
    }

    /** Where to look for an opponent it has lost: where it last knew them, then places round about. */
    private void searchPoint(Sense s, long t) {
        boolean reached = Math.hypot(searchX - s.x, searchZ - s.z) < 2;
        if (t < searchUntil && !reached) return;
        if (known && t - seenAt < 120 && !(reached && searchUntil > 0)) {
            searchX = bx;
            searchZ = bz;
        } else {
            double ox = style.hasCenter ? style.centerX : s.x, oz = style.hasCenter ? style.centerZ : s.z;
            double a = rnd.nextDouble() * Math.PI * 2, r = 4 + rnd.nextDouble() * 9;
            searchX = ox + Math.cos(a) * r;
            searchZ = oz + Math.sin(a) * r;
        }
        searchUntil = t + 60 + rnd.nextInt(60);
    }

    /** Sumo: circles round to get the middle of the platform behind itself (so the opponent is the one near the edge). */
    private double sumoStrafe(Sense s) {
        double ox = bx - s.x, oz = bz - s.z;
        double cx = style.centerX - bx, cz = style.centerZ - bz;
        // where it wants to stand: on the line from the opponent to the middle
        double len = Math.hypot(cx, cz);
        if (len < 0.5) return strafeDir;
        double wantX = bx + cx / len * 2.6, wantZ = bz + cz / len * 2.6;
        // left (+) or right (-) of the line to the opponent?
        double cross = ox * (wantZ - s.z) - oz * (wantX - s.x);
        // decided with its tactics, not every tick (a hand doesn't flicker between A and D)
        if (s.tick < sumoSideUntil) return sumoSide;
        double skill = 0.35 + 0.65 * p.strafe;
        sumoSideUntil = s.tick + p.decide + rnd.nextInt(4);
        sumoSide = rnd.nextDouble() < skill ? (cross > 0 ? -1 : 1) : strafeDir;
        return sumoSide;
    }

    /**
     * The keys it wants, unless they take it over a drop within its look-ahead: then the safe choice nearest to them
     * (towards the middle when it knows one). Null when what it wants is safe.
     */
    private double[] edgeSafe(Sense s, Env env, double fwd, double side, boolean sprint) {
        int look = (int) Math.round(p.edgeLook);
        if (safeAfter(s, env, fwd, side, sprint, look)) return null;
        double best = -1e9;
        double[] pick = {0, 0, 0};
        double[] want = worldDir(fwd, side, s.yaw);
        for (int f = -1; f <= 1; f++) for (int sd = -1; sd <= 1; sd++) {
            boolean spr = f == 1 && sprint;
            if (!safeAfter(s, env, f, sd, spr, look)) continue;
            double[] d = worldDir(f, sd, s.yaw);
            double score = d[0] * want[0] + d[1] * want[1];
            if (style.hasCenter) {
                double cx = style.centerX - s.x, cz = style.centerZ - s.z, l = Math.max(0.1, Math.hypot(cx, cz));
                score += (d[0] * cx + d[1] * cz) / l * 0.8;
            }
            if (f == 0 && sd == 0) score -= 0.3;
            if (score > best) {
                best = score;
                pick = new double[]{f, sd, spr ? 1 : 0};
            }
        }
        if (best == -1e9 && style.hasCenter) {
            // nothing is safe: straight for the middle, whatever it costs
            double[] l = localDir(style.centerX - s.x, style.centerZ - s.z, s.yaw);
            return new double[]{l[0], l[1], 0};
        }
        return pick;
    }

    /** Whether it still stands on something after {@code ticks} ticks with these keys (vanilla movement). */
    private boolean safeAfter(Sense s, Env env, double fwd, double side, boolean sprint, int ticks) {
        double x = s.x, z = s.z, vx = s.vx, vz = s.vz;
        boolean ground = s.onGround;
        for (int i = 0; i < ticks; i++) {
            double speed = ground ? Phys.walkSpeed(sprint, -1) : Phys.airAccel(sprint);
            double[] a = Phys.accel(fwd, side, s.yaw, speed);
            vx += a[0];
            vz += a[1];
            x += vx;
            z += vz;
            double fr = ground ? Phys.GROUND_FRICTION : Phys.AIR_FRICTION;
            vx *= fr;
            vz *= fr;
            if (i == 1 || i == ticks - 1) if (!env.support(x, s.y, z)) return false;
        }
        return true;
    }

    // ---------------------------------------------------------------- the hands

    private void hands(Sense s, Env env, Control c, double dist, float toYaw, float toPitch, boolean aimAtTarget, long t) {
        // using an item (eating, drinking, the bow): nothing else
        if (healStarted >= 0) {
            if (!s.usingItem && t - healStarted > 3) {
                healStarted = -1;
                healPending = false;
            }
            return;
        }
        // healing
        if (state == State.HEAL && healPending) {
            if (style.heal == Heal.POT) {
                if (aimPitch >= 62 && healsLeft > 0) {
                    c.action = Action.POT;
                    healsLeft--;
                    stats.heals++;
                    healPending = false;
                    nextHealAt = t + 6 + rnd.nextInt(6);
                }
                return;
            }
            if (style.heal == Heal.GAPPLE && healsLeft > 0 && !s.usingItem) {
                c.action = Action.EAT;
                healsLeft--;
                stats.heals++;
                healStarted = t;
                nextHealAt = t + 40 + rnd.nextInt(30);
                return;
            }
            healPending = false;
            return;
        }
        double aimErr = Math.abs(wrap(toYaw - aimYaw));

        // spleef: digs the floor it looks at
        if (style.spleef) {
            if (t >= nextDigAt && dist < 5 && aimErr < 25 && t - seenAt < 10) {
                c.action = Action.DIG;
                nextDigAt = t + Math.max(3, Math.round(20 / (p.cps * 0.55) + rnd.nextGaussian() * 2));
            }
            return;
        }

        // bows: draw, aim, let go
        // (nobody in sight for a second: it lowers the bow, a drawn one would slow it to a crawl while it looks for them)
        boolean bowTime = ((style.archer && dist > 3.4) || style.bowSpleef || (state == State.KITE && arrowsLeft > 0)) && t - seenAt < 20 + delayNow;
        if (bowTime && t >= nextShotAt) {
            if (drawSince < 0) {
                drawSince = t;
                shotErr = rnd.nextGaussian() * p.bowErr * 0.4;
                c.action = Action.DRAW;
                return;
            }
            long drawn = t - drawSince;
            double want = p.bowDraw + (style.bowSpleef ? -4 : 0);
            // how far the crosshair still is from where it wants to shoot
            double err = Math.abs(wrap(lastWantYaw - aimYaw)) + Math.abs(lastWantPitch - aimPitch);
            if (drawn >= want && (err < 3 + p.bowErr || drawn > want + 15)) {
                c.action = Action.RELEASE;
                c.drawn = (int) drawn;
                drawSince = -1;
                arrowsLeft--;
                nextShotAt = t + 4 + rnd.nextInt(8);
            }
            return;
        } else if (drawSince >= 0 && !bowTime) {
            drawSince = -1;
            c.action = Action.SHIELD_DOWN; // lowers whatever it holds up
            return;
        }

        if (!style.damage && !style.sumo && !style.boxing) return;

        // shield: up while they are about to hit and its own charge isn't back yet
        if (style.shield && s.tick >= shieldDisabledUntil) {
            // (someone holding a shield up can't hit: no threat then)
            boolean threat = dist < 4.2 && oFacing > 0.4 && !bBow && !bBlocking;
            boolean want = threat && s.cooldown < 0.75 && rnd.nextDouble() < p.shield * (style.mace ? 0.5 : 1) * 0.35;
            if (!s.blocking && want && t >= shieldOffUntil) {
                c.action = Action.SHIELD_UP;
                shieldUntil = t + 8 + rnd.nextInt(14);
                stats.blocks++;
                return;
            }
            if (s.blocking && (t >= shieldUntil || s.cooldown >= 0.92 && dist < style.reach + 0.4 || !threat && dist > 6)) {
                c.action = Action.SHIELD_DOWN;
                shieldOffUntil = t + 4 + rnd.nextInt(6);
                return;
            }
            if (s.blocking) return;
        }

        // pearls: away when it is losing badly with no heal left nearby, or after a runner who got far
        // (it first turns to where it throws: the head never jumps there)
        if (pearlAimUntil > t) {
            if (Math.abs(wrap(pearlYaw - aimYaw)) < 10 && Math.abs(pearlPitch - aimPitch) < 10) {
                c.action = Action.PEARL;
                pearlsLeft--;
                stats.pearls++;
                pearlAimUntil = 0;
                nextPearlAt = t + 40;
            }
            return;
        }
        if (pearlsLeft > 0 && t >= nextPearlAt && rnd.nextDouble() < p.pearl * 0.08) {
            double hp = s.health + s.absorption;
            boolean escape = hp < 6 && hurtStreak >= 2 && dist < 4 && state != State.RETREAT;
            boolean chase = dist > 16 && t - seenAt < 5 && oppHpGuess < 12;
            if (escape || chase) {
                pearlYaw = escape ? wrap(toYaw + 180 + me.side * 25) : toYaw;
                pearlPitch = escape ? -25 : (float) -Math.toDegrees(Math.atan2(4, dist));
                pearlAimUntil = t + 25;
                nextPearlAt = t + 30;
                return;
            }
        }

        // mace: a wind charge under its feet, to come down on them
        if (style.mace && s.onGround && dist > 1.2 && dist < 3.6 && t >= nextWindAt && cooldownSoon(s, 12) && rnd.nextDouble() < 0.04 + p.crit * 0.1) {
            c.action = Action.WIND_JUMP;
            windAt = t;
            nextWindAt = t + 70 + rnd.nextInt(60) - skill.ordinal() * 8;
            return;
        }

        if (!aimAtTarget || state == State.SEARCH || t - seenAt > 12) return;

        // the click
        double reachJudge = dist + (t < misjudgeUntil ? 0.8 : 0);
        // 1.8: a miss costs nothing, so players click as they come into reach whatever the crosshair says; 1.9+: a swing
        // throws away the charge, so only in reach and on target
        boolean inRange = reachJudge <= (style.newCombat ? p.clickRange : p.oldClickRange);
        // how far off the crosshair is, in 3D (from above or below the yaw alone says nothing)
        double ex = bx - s.x, ey = by + me.aimHeight - (s.y + 1.62), ez = bz - s.z, el = Math.sqrt(ex * ex + ey * ey + ez * ez);
        double yr = Math.toRadians(aimYaw), pr = Math.toRadians(aimPitch);
        double cosA = el < 1e-6 ? 1 : (-Math.sin(yr) * Math.cos(pr) * ex - Math.sin(pr) * ey + Math.cos(yr) * Math.cos(pr) * ez) / el;
        double err3 = Math.toDegrees(Math.acos(clamp(cosA, -1, 1)));
        boolean onTarget = err3 <= Math.max(style.newCombat ? p.aimCheck : p.oldAimCheck, Math.toDegrees(Math.atan2(0.4, Math.max(0.5, el))));
        boolean theyAreImmune = s.tick - bHurtAt < style.immunity / 2 - 1;
        if (style.newCombat) {
            double need = p.minCharge + rnd.nextGaussian() * 0.03;
            boolean want = s.cooldown >= need;
            if (rnd.nextDouble() < p.spam) want = true;
            if (want && theyAreImmune && rnd.nextDouble() < p.hitSelect) want = false;
            if (critSince >= 0) want = !s.onGround && s.vy < -0.05 && s.cooldown >= 0.9 || t - critSince > 14 && s.cooldown >= 0.9;
            if (tactic == Tactic.BAIT && dist > style.reach + 0.1 && rnd.nextDouble() < p.hitSelect) want = false;
            // a raised shield: the axe takes it out; without one, only a hit from the side or behind gets past it
            if (bBlocking && t - seenAt < 8) {
                if (style.axe) {
                    want = s.cooldown >= 0.25 || rnd.nextDouble() < p.spam;
                    c.axe = true;
                } else {
                    float faceToMe = Math.abs(wrap(yawOf(s.x - bx, s.z - bz) - byaw));
                    if (faceToMe < 95 && rnd.nextDouble() < 0.4 + 0.6 * p.hitSelect) want = false;
                }
            }
            // the mace in the air: it comes down on them with a full charge (the fall is the damage)
            if (style.mace && !s.onGround && t - windAt < 60) want = s.vy < -0.1 && s.cooldown >= 0.9 && el <= style.reach + 0.5;
            if (want && inRange && onTarget) c.attack = true;
        } else {
            if (t >= nextClickBurst) {
                cpsNow = Math.max(2, (p.cps + rnd.nextGaussian() * p.cpsSd) * me.clicks);
                nextClickBurst = t + 8 + rnd.nextInt(12);
            }
            boolean clicking = inRange && (onTarget || rnd.nextDouble() > p.discipline);
            if (clicking) {
                clickAcc += cpsNow / 20 * (0.7 + rnd.nextDouble() * 0.6);
                if (clickAcc >= 1) {
                    clickAcc -= 1;
                    // a good player doesn't throw clicks into the immunity it can see; most don't care
                    if (!(theyAreImmune && rnd.nextDouble() < p.hitSelect * 0.3)) c.attack = true;
                }
            } else clickAcc = Math.min(clickAcc, 0.5);
        }
        if (c.attack && critSince >= 0 && !s.onGround) critSince = -1;
    }

    private boolean cooldownSoon(Sense s, int ticks) {
        if (!style.newCombat) return true;
        return s.cooldown + ticks / style.attackTicks >= 0.95;
    }

    /** Bow power after so many ticks of draw (vanilla). */
    static double power(long ticks) {
        double f = ticks / 20.0;
        f = (f * f + f * 2) / 3;
        return Math.min(1, f);
    }

    /** The pitch that brings an arrow of this speed down at this distance and height (vanilla arrow physics). */
    private float ballistic(Sense s, double dist, double dy, double speed) {
        double lo = -60, hi = 60;
        for (int i = 0; i < 14; i++) {
            double mid = (lo + hi) / 2;
            double y = arrowHeightAt(mid, speed, dist);
            if (Double.isNaN(y) || y < dy) hi = mid; // too low (pitch negative is up)
            else lo = mid;
        }
        return (float) ((lo + hi) / 2 + shotErr);
    }

    /** The height of an arrow shot at this pitch when it has flown {@code dist} blocks, or NaN if it never gets there. */
    private static double arrowHeightAt(double pitch, double speed, double dist) {
        double r = Math.toRadians(pitch);
        double vh = Math.cos(r) * speed, vy = -Math.sin(r) * speed;
        double x = 0, y = 0;
        for (int i = 0; i < 120; i++) {
            if (x + vh >= dist) {
                double f = (dist - x) / vh;
                return y + vy * f;
            }
            x += vh;
            y += vy;
            vh *= 0.99;
            vy = vy * 0.99 - 0.05;
        }
        return Double.NaN;
    }

    // ================================================================ vanilla player movement (shared with the simulator)

    static final class Phys {
        static final double GRAVITY = 0.08, DRAG = 0.98, GROUND_FRICTION = 0.6 * 0.91, AIR_FRICTION = 0.91, JUMP = 0.42, SPRINT_JUMP = 0.2;

        /** Ground movement speed: 0.1, sprinting x1.3, Speed +20% a level (all multiplied on the total). */
        static double walkSpeed(boolean sprint, int speedAmp) {
            double s = 0.1;
            if (sprint) s *= 1.3;
            if (speedAmp >= 0) s *= 1 + 0.2 * (speedAmp + 1);
            return s;
        }

        /** In the air a player only steers this much (0.026 sprinting). */
        static double airAccel(boolean sprint) {
            return sprint ? 0.026 : 0.02;
        }

        /** Entity.moveRelative: the input (inputs x0.98, at most length 1) turned by the yaw, times the speed. */
        static double[] accel(double forward, double strafe, float yaw, double speed) {
            double f = forward * 0.98, s = strafe * 0.98;
            double len = f * f + s * s;
            if (len < 1e-7) return new double[]{0, 0};
            if (len > 1) {
                double l = Math.sqrt(len);
                f /= l;
                s /= l;
            }
            f *= speed;
            s *= speed;
            double r = Math.toRadians(yaw), sin = Math.sin(r), cos = Math.cos(r);
            return new double[]{s * cos - f * sin, f * cos + s * sin};
        }
    }

    /**
     * The player-like body it drives: turns the keys into movement the way the vanilla client does (sprint needs forward
     * and stops without it, a sprint jump pushes ahead, the jump waits 10 ticks while held, using an item slows to 20%).
     */
    static final class Mover {
        boolean sprinting;
        /** In water: a player only pushes 0.02 a tick there (the server's water drag does the rest). */
        boolean water;
        private int jumpDelay;

        /** Adds this tick's input to the velocity {@code v} (x, y, z). Returns true when it jumped. */
        boolean apply(Control c, float yaw, boolean onGround, boolean using, int speedAmp, int jumpAmp, double[] v) {
            double f = clamp(c.forward, -1, 1), s = clamp(c.strafe, -1, 1);
            if (f < 0.8 || using) sprinting = false;
            else if (c.sprint) sprinting = true;
            if (using) {
                f *= 0.2;
                s *= 0.2;
            }
            if (jumpDelay > 0) jumpDelay--;
            boolean jumped = false;
            if (c.jump && onGround && jumpDelay == 0) {
                v[1] = Math.max(Phys.JUMP + (jumpAmp >= 0 ? 0.1 * (jumpAmp + 1) : 0), v[1]);
                if (sprinting) {
                    double r = Math.toRadians(yaw);
                    v[0] += -Math.sin(r) * Phys.SPRINT_JUMP;
                    v[2] += Math.cos(r) * Phys.SPRINT_JUMP;
                }
                jumpDelay = 10;
                jumped = true;
            } else if (!c.jump) jumpDelay = 0;
            double speed = water ? 0.02 : onGround ? Phys.walkSpeed(sprinting, speedAmp) : Phys.airAccel(sprinting);
            double[] a = Phys.accel(f, s, yaw, speed);
            v[0] += a[0];
            v[2] += a[1];
            return jumped;
        }

        /** A jump on its own (the jump reset, right after a hit), with the sprint push forward. */
        boolean jump(float yaw, boolean onGround, double[] v) {
            if (!onGround || jumpDelay > 0) return false;
            v[1] = Math.max(Phys.JUMP, v[1]);
            if (sprinting) {
                double r = Math.toRadians(yaw);
                v[0] += -Math.sin(r) * Phys.SPRINT_JUMP;
                v[2] += Math.cos(r) * Phys.SPRINT_JUMP;
            }
            jumpDelay = 10;
            return true;
        }

        /** A sprint hit: the attacker slows to 60% and stops sprinting (vanilla Player.attack). */
        void sprintHit(double[] v) {
            v[0] *= 0.6;
            v[2] *= 0.6;
            sprinting = false;
        }
    }

    /**
     * A player's natural regeneration with the food bar held full (Duels cancels hunger): saturation heals fast
     * (every 10 ticks), then 1 health every 4 s. The bot gets the same, or the player would out-heal it for free.
     * Exhaustion: sprinting 0.1 a block, a jump 0.05 (sprint jump 0.2), an attack 0.1, a hurt 0.1 (vanilla).
     */
    static final class Hunger {
        double saturation = 5, exhaustion;
        private int timer;

        /** One tick; returns the health to heal now. */
        double tick(double health, double max) {
            if (exhaustion > 4) {
                exhaustion -= 4;
                saturation = Math.max(0, saturation - 1);
            }
            if (health >= max || health <= 0) {
                timer = 0;
                return 0;
            }
            if (saturation > 0) {
                if (++timer >= 10) {
                    double f = Math.min(saturation, 6);
                    timer = 0;
                    exhaustion += f;
                    return f / 6;
                }
            } else if (++timer >= 80) {
                timer = 0;
                exhaustion += 6;
                return 1;
            }
            return 0;
        }
    }

    // ================================================================ maths

    static float yawOf(double dx, double dz) {
        return (float) Math.toDegrees(Math.atan2(-dx, dz));
    }

    static float wrap(float a) {
        a %= 360;
        if (a >= 180) a -= 360;
        if (a < -180) a += 360;
        return a;
    }

    static double clamp(double v, double lo, double hi) {
        return v < lo ? lo : v > hi ? hi : v;
    }

    /** The keys (forward, strafe) as a direction in the world (x, z), at most length 1. */
    static double[] worldDir(double fwd, double side, float yaw) {
        double len = Math.hypot(fwd, side);
        if (len < 1e-6) return new double[]{0, 0};
        if (len > 1) {
            fwd /= len;
            side /= len;
        }
        double r = Math.toRadians(yaw), sin = Math.sin(r), cos = Math.cos(r);
        return new double[]{side * cos - fwd * sin, fwd * cos + side * sin};
    }

    /** A direction in the world as keys (forward, strafe) for this yaw. */
    static double[] localDir(double dx, double dz, float yaw) {
        double len = Math.hypot(dx, dz);
        if (len < 1e-6) return new double[]{0, 0};
        dx /= len;
        dz /= len;
        double r = Math.toRadians(yaw), sin = Math.sin(r), cos = Math.cos(r);
        // inverse of worldDir: fwd = -dx*sin + dz*cos, side = dx*cos + dz*sin
        return new double[]{-dx * sin + dz * cos, dx * cos + dz * sin};
    }

    /** Tactic results for reports: what it gained (dealt minus taken) with each, as it judged them. */
    double tacticScore(Tactic t) {
        return tacticScore[t.ordinal()];
    }

    double dealt() {
        return dealt;
    }

    double taken() {
        return taken;
    }
}
