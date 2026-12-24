package eu.theredline.core;

import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.entity.Arrow;
import org.bukkit.entity.Enderman;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Mannequin;
import org.bukkit.entity.Mob;
import org.bukkit.entity.PiglinAbstract;
import org.bukkit.entity.Player;
import org.bukkit.entity.Slime;
import org.bukkit.inventory.EntityEquipment;
import org.bukkit.inventory.ItemStack;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Vector;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * One enemy in a tower room. The fighters are the Duels AI ({@link DuelBot}, {@link DuelBrain}) in a body of their own:
 * they see, move, aim, strafe, w-tap, block, shoot, heal and make mistakes like a player, at the skill level their
 * phase gives them - nothing here moves or aims them. The monsters of each phase are vanilla mobs. Bosses and
 * mini-bosses are fighters with abilities on top ({@link Ability}), every one shown before it lands.
 */
final class TowerFoe {

    static final String TAG = "tower_foe";

    /** The player-like fighters, each one a Duels mode's way of fighting. */
    enum Fighter {
        DUELIST(Duels.Mode.CLASSIC, "Šermíř", "Duelist"),
        ARCHER(Duels.Mode.ARCHER, "Lučištník", "Archer"),
        GUARDIAN(Duels.Mode.NETHERITE, "Strážce", "Guardian"),
        LEAPER(Duels.Mode.MACE, "Skokan", "Leaper"),
        ALCHEMIST(Duels.Mode.NODEBUFF, "Alchymista", "Alchemist"),
        BRAWLER(Duels.Mode.GAPPLE, "Rváč", "Brawler");

        final Duels.Mode mode;
        final String cs, en;

        Fighter(Duels.Mode mode, String cs, String en) {
            this.mode = mode;
            this.cs = cs;
            this.en = en;
        }
    }

    enum Rank { NORMAL, ELITE, MINIBOSS, BOSS }

    /**
     * What makes an elite more than a bigger enemy: each trait asks for a different way to fight it (shown in its name,
     * explained the first time a run meets it).
     */
    enum Trait {
        ARMOURED("Obrněný", "Armoured", "<gray>", "Meč skoro neprorazí jeho brnění - střílej ho lukem.", "Swords barely dent its armour - shoot it with the bow."),
        WARDED("Odrážeč", "Warded", "<aqua>", "Šípy se od něj odrážejí - jdi na něj s mečem.", "Arrows bounce off it - go in with the sword."),
        COMMANDER("Velitel", "Commander", "<gold>", "Dokud žije, ostatní nepřátelé snesou víc. Zabij ho první.", "While it lives the others take less damage. Kill it first."),
        HEALER("Léčitel", "Healer", "<green>", "Léčí nepřátele kolem sebe. Zabij ho první, nebo ho odtáhni.", "Heals the enemies around it. Kill it first or pull it away."),
        VOLATILE("Výbušný", "Volatile", "<red>", "Po smrti vybuchne - jakmile padne, uteč z kruhu.", "Explodes when it dies - get out of the circle once it falls."),
        VAMPIRIC("Upír", "Vampire", "<dark_red>", "Léčí se z každého zásahu do tebe. Nenech ho trefovat, blokuj štítem.", "Heals from every hit on you. Don't let it land hits, block with the shield.");

        final String cs, en, color, tipCs, tipEn;

        Trait(String cs, String en, String color, String tipCs, String tipEn) {
            this.cs = cs;
            this.en = en;
            this.color = color;
            this.tipCs = tipCs;
            this.tipEn = tipEn;
        }
    }

    /** The elite's trait (null for most). */
    Trait trait;

    final LivingEntity body;
    final DuelBot bot;
    final Rank rank;
    final String name;
    /** How hard its abilities land. */
    final double damage;
    /** A plain blow before the hero's armour, and what its kind makes of it (a brute more, an endermite less). */
    double power = 3, heft = 1;
    /** Venom Edge: until when it is poisoned, how strongly and by whom. */
    long poisonUntil;
    int poison;
    java.util.UUID poisoner;
    /** When it last hurt a hero or was hurt (one that is stuck somewhere gets moved). */
    long lastAction;
    final List<Ability> abilities = new ArrayList<>();
    final long[] cooldown = new long[8];
    /** A boss phase reached (0, 1 at 66 %, 2 at 33 %). */
    int stage;
    long busyUntil;
    double maxHealth;

    TowerFoe(LivingEntity body, DuelBot bot, Rank rank, String name, double damage) {
        this.body = body;
        this.bot = bot;
        this.rank = rank;
        this.name = name;
        this.damage = damage;
    }

    boolean alive() {
        return body.isValid() && !body.isDead();
    }

    /** It fights from afar (a clear shot is enough for it). */
    boolean shoots() {
        return bot != null && archer;
    }

    /** Set for the archers. */
    boolean archer;

    boolean tough() {
        return rank != Rank.NORMAL;
    }

    void remove() {
        if (bot != null) bot.remove();
        else if (body.isValid()) body.remove();
    }

    // ================================================================ making them


    /** The fighters each phase sends, weakest phase first. */
    static Fighter[] fighters(TowerBuild.Theme t) {
        return switch (t) {
            case RUINS -> new Fighter[]{Fighter.DUELIST, Fighter.ARCHER, Fighter.BRAWLER};
            case CRYPT -> new Fighter[]{Fighter.ARCHER, Fighter.DUELIST, Fighter.ALCHEMIST};
            case FORGE -> new Fighter[]{Fighter.GUARDIAN, Fighter.BRAWLER, Fighter.DUELIST};
            case ASTRAL -> new Fighter[]{Fighter.LEAPER, Fighter.ARCHER, Fighter.ALCHEMIST};
            case CROWN -> new Fighter[]{Fighter.ALCHEMIST, Fighter.GUARDIAN, Fighter.LEAPER, Fighter.DUELIST};
        };
    }

    /** Skill of a fighter: rises with the phase and within it; elites one step up. */
    static DuelBot.Level level(int phase, int pos, int ascension, Rank rank) {
        // gentle at the bottom of the tower: the citadel fights at the easiest level, elites there no better;
        // from the crypts on the skill climbs, and elites, mini-bosses and bosses each a step above
        int l = switch (phase) {
            case 0 -> 0;
            case 1 -> pos >= 4 ? 1 : 0;
            case 2 -> 1;
            case 3 -> pos >= 4 ? 2 : 1;
            default -> pos >= 3 ? 3 : 2;
        };
        if (rank == Rank.ELITE && phase >= 1 || rank == Rank.MINIBOSS || rank == Rank.BOSS) l++;
        if (rank == Rank.BOSS && phase >= 2) l++;
        l += ascension;
        return DuelBot.Level.values()[Math.min(4, l)];
    }

    /**
     * How hard a boss's abilities land, through the hero's armour. The heroes' armour gets one level better with every
     * phase and takes more and more off a blow, so the numbers climb faster than they feel.
     */
    static double strength(int phase, int ascension) {
        double[] s = {0.6, 1.0, 1.8, 2.5, 3.2};
        return s[Math.min(4, phase)] * Math.pow(1.2, ascension);
    }

    /** A plain blow of a common enemy, before the hero's armour: about 1.7 health in the first phase, 4 in the last. */
    static double power(int phase, int ascension) {
        double[] s = {3, 4.5, 8.5, 11.5, 14};
        return s[Math.min(4, phase)] * Math.pow(1.2, ascension);
    }

    /** What nothing protects from (a flame of the trap corridor, the ceiling's lightning, a blast), in health. */
    static double hazard(int phase, int ascension) {
        double[] s = {2.5, 3, 3.6, 4.3, 5};
        return s[Math.min(4, phase)] * Math.pow(1.15, ascension);
    }

    /** The damage of this enemy's blow or arrow, from what the game (or the Duels kit) made of it. */
    double blow(double raw, boolean arrow) {
        // the fighters' own swings differ (a full or a hasty one, a critical hit, a fall with the mace): some of it stays
        if (bot != null) return power * (arrow ? 0.85 * DuelBrain.clamp(raw / 10, 0.4, 1.2) : DuelBrain.clamp(raw / 8, 0.8, 1.5));
        return power * heft * (arrow ? 0.85 : 1);
    }

    private static double heft(EntityType t) {
        return switch (t) {
            case PIGLIN_BRUTE, VINDICATOR -> 1.25;
            case ENDERMAN, WITHER_SKELETON -> 1.1;
            case MAGMA_CUBE, BLAZE -> 0.8;
            case ENDERMITE, BREEZE -> 0.6;
            default -> 1;
        };
    }

    /** A player-like fighter: a mannequin with the Duels AI. */
    static TowerFoe fighter(World w, Location at, Fighter f, DuelBot.Level lv, Rank rank, int phase, int floor, int ascension, Random r, String bossName, String skinId) {
        // every kind of fighter has its own look (drawn in SkinArt, shipped in the resource pack); bosses their own
        String skin = skinId != null ? skinId : "tw_" + f.name().toLowerCase();
        String color = switch (rank) {
            case NORMAL -> "<gray>";
            case ELITE -> "<gold>";
            case MINIBOSS -> "<light_purple>";
            case BOSS -> "<red>";
        };
        String title = bossName != null ? bossName : (rank == Rank.ELITE ? "Elitní " : "") + f.cs;
        Mannequin body = w.spawn(at, Mannequin.class, b -> {
            b.setProfile(io.papermc.paper.datacomponent.item.ResolvableProfile.resolvableProfile().skinPatch(sp -> sp.body(net.kyori.adventure.key.Key.key("rlgmng", "entity/npc/" + skin))
                    .model(org.bukkit.profile.PlayerTextures.SkinModel.CLASSIC)).build());
            b.setPersistent(false);
            b.setImmovable(false);
            b.setDescription(null);
            b.addScoreboardTag(TAG);
            b.customName(Text.mm(color + (rank == Rank.BOSS ? "<bold>" : "") + title));
            b.setCustomNameVisible(true);
            b.setMaximumNoDamageTicks(20);
        });
        DuelBot.equip(body, f.mode);
        armour(body.getEquipment(), phase + ascension + (rank == Rank.NORMAL ? 0 : 1));
        double hp = health(rank, phase, floor, ascension);
        setMax(body, hp);
        DuelBot bot = new DuelBot(body, lv, f.mode, false, null, null);
        bot.skipPreparation();
        bot.tower = true;
        // in the tower they are opponents to beat, not duellists: hardly any combos, w-taps or strafe chains
        double tame = rank == Rank.BOSS ? 0.5 : rank == Rank.NORMAL ? 0.2 : 0.35;
        bot.brain.p.combo *= tame;
        bot.brain.p.wtap *= tame;
        bot.brain.p.stap *= tame;
        bot.brain.p.jumpReset *= tame;
        bot.brain.p.hitSelect *= tame;
        bot.brain.p.cps = Math.min(bot.brain.p.cps, 8);
        // a Duels kit heals 31-64 times: in the tower a few heals by rank, no pearls (the rooms are small)
        bot.brain.healsLeft = Math.min(bot.brain.healsLeft, switch (rank) {
            case NORMAL -> 1;
            case ELITE -> 2;
            case MINIBOSS -> 3;
            case BOSS -> 4 + phase / 2;
        });
        bot.brain.pearlsLeft = 0;
        TowerFoe foe = new TowerFoe(body, bot, rank, title, strength(phase, ascension) * (rank == Rank.BOSS ? 1.1 : rank == Rank.NORMAL ? 1 : 1.05));
        foe.maxHealth = hp;
        foe.archer = f == Fighter.ARCHER;
        foe.power = power(phase, ascension) * (rank == Rank.BOSS ? 1.25 : rank == Rank.NORMAL ? 1 : 1.15);
        return foe;
    }

    private static final double[][] HEALTH = {
            {15, 18, 25, 31, 38},
            {32, 40, 54, 68, 84},
            {65, 105, 165, 230, 300},
            {115, 180, 280, 400, 530}};

    /** The fighters' health: what a hero with the gear and the upgrades of that floor takes down in a few good hits. */
    static double health(Rank rank, int phase, int floor, int ascension) {
        // (they wear the phase's armour on top)
        return Math.round(HEALTH[rank.ordinal()][Math.min(4, phase)] * (1 + 0.03 * ((floor - 1) % TowerGame.TOP)) * Math.pow(1.3, ascension));
    }

    private static void setMax(LivingEntity e, double hp) {
        AttributeInstance a = e.getAttribute(Attribute.MAX_HEALTH);
        if (a != null) a.setBaseValue(Math.min(1024, hp));
        e.setHealth(Math.min(1024, hp));
    }

    /** The armour a phase wears, replacing the Duels kit's (which is made for even fights). */
    private static void armour(EntityEquipment eq, int tier) {
        Material[][] sets = {
                {Material.LEATHER_HELMET, Material.LEATHER_CHESTPLATE, Material.LEATHER_LEGGINGS, Material.LEATHER_BOOTS},
                {Material.CHAINMAIL_HELMET, Material.CHAINMAIL_CHESTPLATE, Material.CHAINMAIL_LEGGINGS, Material.CHAINMAIL_BOOTS},
                {Material.IRON_HELMET, Material.CHAINMAIL_CHESTPLATE, Material.IRON_LEGGINGS, Material.CHAINMAIL_BOOTS},
                {Material.IRON_HELMET, Material.IRON_CHESTPLATE, Material.IRON_LEGGINGS, Material.IRON_BOOTS},
                {Material.DIAMOND_HELMET, Material.IRON_CHESTPLATE, Material.DIAMOND_LEGGINGS, Material.IRON_BOOTS},
                {Material.DIAMOND_HELMET, Material.DIAMOND_CHESTPLATE, Material.DIAMOND_LEGGINGS, Material.DIAMOND_BOOTS}};
        Material[] s = sets[Math.min(sets.length - 1, tier)];
        eq.setHelmet(new ItemStack(s[0]));
        eq.setChestplate(new ItemStack(s[1]));
        eq.setLeggings(new ItemStack(s[2]));
        eq.setBoots(new ItemStack(s[3]));
    }

    /** The monsters of a phase. */
    static EntityType[] mobs(TowerBuild.Theme t) {
        return switch (t) {
            // (no drowned and no spiders: in the tower it is always day, and drowned only attack at night or in water,
            // spiders only in the dark - they just stood there)
            case RUINS -> new EntityType[]{EntityType.ZOMBIE, EntityType.ZOMBIE, EntityType.SKELETON, EntityType.HUSK};
            case CRYPT -> new EntityType[]{EntityType.ZOMBIE_VILLAGER, EntityType.STRAY, EntityType.BOGGED, EntityType.ZOMBIE};
            case FORGE -> new EntityType[]{EntityType.WITHER_SKELETON, EntityType.BLAZE, EntityType.MAGMA_CUBE, EntityType.PIGLIN_BRUTE};
            // (no shulkers: they sat in the walls and hopped under the floor)
            case ASTRAL -> new EntityType[]{EntityType.ENDERMAN, EntityType.STRAY, EntityType.BREEZE, EntityType.ENDERMITE};
            case CROWN -> new EntityType[]{EntityType.VINDICATOR, EntityType.PILLAGER, EntityType.WITHER_SKELETON, EntityType.EVOKER};
        };
    }

    static TowerFoe mob(World w, Location at, EntityType type, Rank rank, int phase, int floor, int ascension) {
        LivingEntity e = (LivingEntity) w.spawnEntity(at, type, org.bukkit.event.entity.CreatureSpawnEvent.SpawnReason.CUSTOM, x -> {
            x.setPersistent(false);
            x.addScoreboardTag(TAG);
            if (x instanceof LivingEntity le) {
                le.setRemoveWhenFarAway(false);
                le.setCanPickupItems(false);
                if (le.getEquipment() != null) {
                    EntityEquipment eq = le.getEquipment();
                    eq.setHelmetDropChance(0);
                    eq.setChestplateDropChance(0);
                    eq.setLeggingsDropChance(0);
                    eq.setBootsDropChance(0);
                    eq.setItemInMainHandDropChance(0);
                    eq.setItemInOffHandDropChance(0);
                    // undead burn in daylight: a helmet keeps them going (the rooms have roofs anyway)
                    if (eq.getHelmet() == null || eq.getHelmet().getType().isAir()) eq.setHelmet(new ItemStack(Material.LEATHER_HELMET));
                }
            }
            if (x instanceof PiglinAbstract pg) pg.setImmuneToZombification(true);
            if (x instanceof Slime s) s.setSize(2);
            if (x instanceof org.bukkit.entity.Ageable a) a.setAdult();
        });
        double[] grow = {0.75, 1, 1.5, 2.1, 2.8};
        double own = e.getAttribute(Attribute.MAX_HEALTH) == null ? 20 : e.getAttribute(Attribute.MAX_HEALTH).getBaseValue();
        double hp = Math.round(Math.max(12, Math.min(28, own)) * grow[Math.min(4, phase)] * (1 + 0.03 * ((floor - 1) % TowerGame.TOP)) * Math.pow(1.3, ascension) * (rank == Rank.ELITE ? 2 : 1));
        setMax(e, hp);
        // it finds its way over the whole room, not only what a mob notices in the wild
        AttributeInstance range = e.getAttribute(Attribute.FOLLOW_RANGE);
        if (range != null) range.setBaseValue(64);
        String nm = switch (type) {
            case ZOMBIE, ZOMBIE_VILLAGER, HUSK -> "Nemrtvý";
            case SKELETON, STRAY, BOGGED -> "Kostlivec";
            case SPIDER -> "Pavouk";
            case DROWNED -> "Utopenec";
            case WITHER_SKELETON -> "Witherův kostlivec";
            case BLAZE -> "Plamenný duch";
            case MAGMA_CUBE -> "Magmová kostka";
            case PIGLIN_BRUTE -> "Piglin";
            case ENDERMAN -> "Enderman";
            case ENDERMITE -> "Endermit";
            case BREEZE -> "Vánek";
            case VINDICATOR -> "Mstitel";
            case PILLAGER -> "Plenitel";
            case EVOKER -> "Vyvolávač";
            default -> "Nepřítel";
        };
        if (rank == Rank.ELITE) {
            e.customName(Text.mm("<gold>Elitní " + nm));
            e.setCustomNameVisible(true);
            e.addPotionEffect(new PotionEffect(PotionEffectType.SPEED, PotionEffect.INFINITE_DURATION, 0, false, false));
        }
        TowerFoe foe = new TowerFoe(e, null, rank, nm, strength(phase, ascension));
        foe.maxHealth = hp;
        foe.power = power(phase, ascension) * (rank == Rank.ELITE ? 1.15 : 1);
        foe.heft = heft(type);
        return foe;
    }

    /** Mobs go for the nearest player of the run (endermen and other neutral ones too). */
    void aim(List<Player> players) {
        if (bot != null || !(body instanceof Mob m)) return;
        LivingEntity t = m.getTarget();
        if (t instanceof Player tp && players.contains(tp) && !tp.isDead() && tp.getGameMode() != org.bukkit.GameMode.SPECTATOR) return;
        Player best = nearest(players);
        if (best != null) m.setTarget(best);
        if (m instanceof Enderman en) en.setScreaming(true);
    }

    Player nearest(List<Player> players) {
        Player best = null;
        double bd = Double.MAX_VALUE;
        for (Player p : players) {
            if (p.getGameMode() == org.bukkit.GameMode.SPECTATOR || p.isDead() || !p.getWorld().equals(body.getWorld())) continue;
            double d = p.getLocation().distanceSquared(body.getLocation());
            if (d < bd) {
                bd = d;
                best = p;
            }
        }
        return best;
    }

    // ================================================================ boss abilities

    /**
     * The special moves of bosses and mini-bosses. Each is announced first - a sound and the shape of what is coming
     * drawn in particles for a second or more - so a player who watches can get out of the way.
     */
    enum Ability {
        /** Raises the shield, roars, then charges at where the player stood. */
        CHARGE(140),
        /** Calls guards of the phase (only twice a fight). */
        RALLY(400),
        /** A ring of water around it, then a push and a slow. */
        TIDE(160),
        /** A fan of five slowing arrows. */
        VOLLEY(120),
        /** Turns into mist and comes out at another spot of the room, shown for a second before. */
        MIST(220),
        /** Jumps and lands with a shockwave (the ring of it is drawn while it is in the air). */
        SLAM(160),
        /** Lines of fire along the floor towards each player. */
        FIRE_LANES(180),
        /** Circles under the players, then a falling star on each. */
        METEORS(200),
        /** Pulls the players in, then a pulse. */
        GRAVITY(240),
        /** A red line on the floor, then a cut along it. */
        SLASH(130),
        /** Two mirror images (weak fighters) join the fight. */
        MIRROR(600),
        /** Rows of lightning across the arena, shown first. */
        LIGHTNING(220);

        final int cooldown;

        Ability(int cooldown) {
            this.cooldown = cooldown;
        }
    }

    /** The bosses of the five phases and their mini-bosses: name, fighter, abilities. */
    record BossDef(String cs, String en, Fighter fighter, Ability[] abilities, String skin) {
    }

    static BossDef boss(TowerBuild.Theme t) {
        return switch (t) {
            case RUINS -> new BossDef("Kapitán Varn", "Captain Varn", Fighter.GUARDIAN, new Ability[]{Ability.CHARGE, Ability.RALLY, Ability.SLAM}, "tw_varn");
            case CRYPT -> new BossDef("Utopená kněžna Morra", "Morra the Drowned Priestess", Fighter.ARCHER, new Ability[]{Ability.TIDE, Ability.VOLLEY, Ability.MIST, Ability.RALLY}, "tw_morra");
            case FORGE -> new BossDef("Kovář Ignar", "Ignar the Smith", Fighter.BRAWLER, new Ability[]{Ability.SLAM, Ability.FIRE_LANES, Ability.CHARGE, Ability.RALLY}, "tw_ignar");
            case ASTRAL -> new BossDef("Astronom Kael", "Kael the Astronomer", Fighter.LEAPER, new Ability[]{Ability.METEORS, Ability.GRAVITY, Ability.MIST, Ability.VOLLEY}, "tw_kael");
            case CROWN -> new BossDef("Rudý šampion", "The Redline Champion", Fighter.ALCHEMIST, new Ability[]{Ability.SLASH, Ability.MIRROR, Ability.LIGHTNING, Ability.CHARGE, Ability.METEORS}, "tw_champion");
        };
    }

    static BossDef miniboss(TowerBuild.Theme t) {
        return switch (t) {
            case RUINS -> new BossDef("Strážný Bruno", "Bruno the Watchman", Fighter.BRAWLER, new Ability[]{Ability.CHARGE}, null);
            case CRYPT -> new BossDef("Hrobník", "The Gravedigger", Fighter.DUELIST, new Ability[]{Ability.RALLY, Ability.TIDE}, null);
            case FORGE -> new BossDef("Ohnivý tovaryš", "The Fire Journeyman", Fighter.GUARDIAN, new Ability[]{Ability.FIRE_LANES}, null);
            case ASTRAL -> new BossDef("Zrcadlový poutník", "The Mirror Wanderer", Fighter.ARCHER, new Ability[]{Ability.MIST, Ability.METEORS}, null);
            case CROWN -> new BossDef("Rudý gardista", "The Red Guard", Fighter.DUELIST, new Ability[]{Ability.SLASH, Ability.LIGHTNING}, null);
        };
    }

    // ================================================================ drawing

    static void ring(World w, Location c, double r, Particle.DustOptions dust) {
        int n = (int) Math.max(12, r * 10);
        for (int i = 0; i < n; i++) {
            double a = Math.PI * 2 * i / n;
            w.spawnParticle(Particle.DUST, c.getX() + Math.cos(a) * r, c.getY() + 0.15, c.getZ() + Math.sin(a) * r, 1, 0, 0, 0, 0, dust);
        }
    }

    static void line(World w, Location a, Location b, Particle.DustOptions dust) {
        Vector d = b.toVector().subtract(a.toVector());
        double len = d.length();
        if (len < 0.1) return;
        d.multiply(1 / len);
        for (double t = 0; t <= len; t += 0.5)
            w.spawnParticle(Particle.DUST, a.getX() + d.getX() * t, a.getY() + 0.15, a.getZ() + d.getZ() * t, 1, 0.05, 0, 0.05, 0, dust);
    }

    static final Particle.DustOptions RED = new Particle.DustOptions(Color.fromRGB(255, 40, 40), 1.6f),
            ORANGE = new Particle.DustOptions(Color.fromRGB(255, 140, 30), 1.6f),
            BLUE = new Particle.DustOptions(Color.fromRGB(60, 200, 255), 1.6f),
            PURPLE = new Particle.DustOptions(Color.fromRGB(190, 110, 255), 1.6f),
            WHITE = new Particle.DustOptions(Color.fromRGB(240, 240, 255), 1.4f);

    /** Slowing arrows (Crypt, Astral). */
    static void slowArrow(LivingEntity from, Vector dir) {
        Arrow a = from.launchProjectile(Arrow.class, dir.normalize().multiply(1.9));
        a.addCustomEffect(new PotionEffect(PotionEffectType.SLOWNESS, 50, 1), true);
        a.setPickupStatus(org.bukkit.entity.AbstractArrow.PickupStatus.DISALLOWED);
        a.setDamage(3);
        from.getWorld().playSound(from.getLocation(), Sound.ENTITY_ARROW_SHOOT, 1f, 0.8f);
    }
}
