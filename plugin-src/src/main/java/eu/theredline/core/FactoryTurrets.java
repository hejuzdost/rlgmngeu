package eu.theredline.core;

import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.FluidCollisionMode;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Interaction;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Vector;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The vault's automatic defences: two turrets by the vault and a pair of guard drones circling it. They fire
 * at intruders (anyone not the owner or their gang, and the server's robbers) inside the factory, need power (an outage stops them)
 * and can be shot or hit to pieces, but whoever attacks one becomes their target - a wrecked turret is repaired after 90 s, a drone comes back after 2 min.
 */
final class FactoryTurrets {
    /** Plot-local turret spots (by the vault) and the vault's middle the drones circle. */
    static final double[][] TURRETS = {{80.5, 45.5}, {80.5, 55.5}};
    static final double VX = 84.5, VZ = 49.5;
    static final int TURRET_HP = 50, DRONE_HP = 25;

    private final Tycoon ty;
    private final List<Gun> guns = new ArrayList<>();
    /** "site:player" -> until when the defences go for them outside the vault's corner too; the owner's last warning. */
    private final Map<String, Long> hostile = new HashMap<>(), warned = new HashMap<>();

    /** One turret or guard drone. */
    private static final class Gun {
        final Tycoon.Site site;
        final boolean drone;
        final int n;
        ItemDisplay model;
        Interaction hit;
        TextDisplay bar;
        int hp, cooldown;
        long downUntil;
        double x, y, z;
        float yaw;

        Gun(Tycoon.Site site, boolean drone, int n) {
            this.site = site;
            this.drone = drone;
            this.n = n;
        }
    }

    FactoryTurrets(Tycoon ty) {
        this.ty = ty;
    }

    void start() {
        Bukkit.getScheduler().runTaskTimer(ty.plugin, this::tick, 5L, 5L);
    }

    /** The models of a purchase (on joining and after buying it). */
    void spawn(Tycoon.Site s, String id) {
        switch (id) {
            case "turret" -> add(s, false, 0);
            case "turret2" -> add(s, false, 1);
            case "guards" -> {
                add(s, true, 0);
                add(s, true, 1);
            }
            default -> {}
        }
    }

    private void add(Tycoon.Site s, boolean drone, int n) {
        Gun g = new Gun(s, drone, n);
        if (drone) {
            double a = n * Math.PI;
            g.x = VX + Math.cos(a) * 4;
            g.z = VZ + Math.sin(a) * 4;
            g.y = Tycoon.Y + 5;
        } else {
            g.x = TURRETS[n][0];
            g.z = TURRETS[n][1];
            g.y = Tycoon.Y + 1;
        }
        g.yaw = 90f;
        g.hp = drone ? DRONE_HP : TURRET_HP;
        appear(g);
        guns.add(g);
    }

    private void appear(Gun g) {
        g.model = ty.model(g.site, g.drone ? "rf_guard_drone" : "rf_turret", g.x, g.y, g.z, g.yaw, g.drone ? 1.3f : 1.5f);
        g.model.setTeleportDuration(g.drone ? 5 : 3);
        g.hit = ty.hitbox(g.site, g.x, g.y, g.z, g.drone ? 1.2f : 1.4f, g.drone ? 1.0f : 1.6f, "rf_turret_hit");
        g.hit.addScoreboardTag("rf_thing");
        g.bar = ty.label(g.site, g.x, g.y + (g.drone ? 1.5 : 2.2), g.z, bar(g), 0.6f);
    }

    private String bar(Gun g) {
        int max = g.drone ? DRONE_HP : TURRET_HP;
        int n = (int) Math.ceil(8.0 * g.hp / max);
        return "<red>" + "■".repeat(Math.max(0, n)) + "<dark_gray>" + "■".repeat(8 - Math.max(0, n));
    }

    private void vanish(Gun g) {
        for (Entity e : new Entity[]{g.model, g.hit, g.bar}) if (e != null) {
            e.remove();
            g.site.entities.remove(e);
        }
        g.model = null;
        g.hit = null;
        g.bar = null;
    }

    /** Is this one of ours? Then it takes the damage (unless it is the owner's or their gang's). */
    boolean hit(Player p, Entity en, double damage) {
        if (!en.getScoreboardTags().contains("rf_turret_hit")) return false;
        for (Gun g : guns) {
            if (g.hit == null || !g.hit.getUniqueId().equals(en.getUniqueId())) continue;
            if (ty.gangs.ally(g.site.owner.id, p.getUniqueId())) return true;
            if (ty.logistics.protectedNow(p)) {
                p.sendActionBar(Text.mm(Lang.t(p, "rf.protect.noattack")));
                return true;
            }
            long now = System.currentTimeMillis();
            hostile.put(g.site.tag() + ":" + p.getUniqueId(), now + 10_000);
            ty.combat.guilty(g.site, p);
            ty.combat.fought(p);
            Player owner = Bukkit.getPlayer(g.site.owner.id);
            if (owner != null && now - warned.getOrDefault(g.site.tag(), 0L) > 20_000) {
                warned.put(g.site.tag(), now);
                Lang.msg(owner, "rf.tur.attack", Disguise.shown(p));
            }
            g.hp -= (int) Math.ceil(damage);
            Location at = g.model.getLocation();
            ty.world.spawnParticle(Particle.ELECTRIC_SPARK, at, 10, 0.4, 0.4, 0.4, 0.1);
            ty.world.playSound(at, Sound.ENTITY_IRON_GOLEM_HURT, 0.6f, 1.6f);
            g.bar.text(Text.mm(bar(g)));
            if (g.hp <= 0) wreck(g, p);
            return true;
        }
        return true;
    }

    private void wreck(Gun g, Player by) {
        Location at = g.model.getLocation();
        ty.world.spawnParticle(Particle.EXPLOSION, at, 3, 0.4, 0.4, 0.4, 0);
        ty.world.spawnParticle(Particle.LARGE_SMOKE, at, 15, 0.4, 0.4, 0.4, 0.03);
        ty.world.playSound(at, Sound.ENTITY_GENERIC_EXPLODE, 1f, 1.3f);
        vanish(g);
        g.downUntil = System.currentTimeMillis() + (g.drone ? 120_000 : 90_000);
        Lang.msg(by, g.drone ? "rf.tur.drone.down" : "rf.tur.down");
        Sfx.play(by, Sfx.LEVELUP, 0.5f, 1.6f);
        Player o = Bukkit.getPlayer(g.site.owner.id);
        if (o != null) Lang.msg(o, g.drone ? "rf.tur.drone.lost" : "rf.tur.lost", Disguise.shown(by));
    }

    /** Someone who may be shot here: not an ally, playing, not protected, and up to something. */
    private boolean intruder(Tycoon.Site s, Player p) {
        if (!ty.combat.fair(p) || ty.gangs.ally(s.owner.id, p.getUniqueId())) return false;
        if (angry(s, p)) return true;
        if (ty.siteAt(p.getLocation()) != s) return false;
        // visitors walking through the hall are left alone: only the vault's corner or a hack in progress
        double x = p.getLocation().getX() - s.ox(), z = p.getLocation().getZ() - s.oz();
        return ty.combat.raiding(p, s) || x >= 78 && x <= 91 && z >= 42 && z <= 59;
    }

    /** Attacked one of the defences a moment ago. */
    private boolean angry(Tycoon.Site s, Player p) {
        return hostile.getOrDefault(s.tag() + ":" + p.getUniqueId(), 0L) > System.currentTimeMillis();
    }

    private LivingEntity target(Gun g, double range) {
        Location from = new Location(ty.world, g.site.ox() + g.x, g.y + 1.2, g.site.oz() + g.z);
        LivingEntity best = null;
        double bd = Double.MAX_VALUE;
        for (Player p : ty.world.getPlayers()) {
            double d = p.getLocation().distanceSquared(from);
            // it shoots back as far as a rifle carries
            double r = angry(g.site, p) ? 45 : range;
            if (d >= Math.min(bd, r * r) || !intruder(g.site, p) || !sees(from, p)) continue;
            best = p;
            bd = d;
        }
        for (LivingEntity m : ty.raiders.mobs(g.site)) {
            double d = m.getLocation().distanceSquared(from);
            if (d >= Math.min(bd, range * range) || !sees(from, m)) continue;
            best = m;
            bd = d;
        }
        return best;
    }

    private boolean sees(Location from, LivingEntity t) {
        Vector dir = t.getEyeLocation().toVector().subtract(from.toVector());
        double len = dir.length();
        return len < 0.1 || ty.world.rayTraceBlocks(from, dir, len, FluidCollisionMode.NEVER, true) == null;
    }

    /** Every 5 ticks: wrecks come back, turrets aim and fire, drones circle or hunt. */
    private void tick() {
        long now = System.currentTimeMillis();
        if (guns.isEmpty()) return;
        hostile.values().removeIf(until -> until < now);
        guns.removeIf(g -> !g.site.active || g.site.owner == null || ty.sites.get(g.site.owner.id) != g.site);
        for (Gun g : guns) {
            Tycoon.Site s = g.site;
            if (g.model == null) {
                if (now < g.downUntil) continue;
                g.hp = g.drone ? DRONE_HP : TURRET_HP;
                if (g.drone) {
                    g.x = VX;
                    g.z = VZ;
                    g.y = Tycoon.Y + 5;
                }
                appear(g);
                continue;
            }
            if (s.outage) continue;
            if (g.cooldown > 0) g.cooldown -= 5;
            if (g.drone) drone(g);
            else turret(g);
        }
    }

    private void turret(Gun g) {
        LivingEntity t = target(g, 14);
        if (t == null) {
            // a slow look round
            g.yaw += 6f;
            g.model.setRotation(g.yaw + 180f, 0f);
            return;
        }
        Location from = new Location(ty.world, g.site.ox() + g.x, g.y + 1.1, g.site.oz() + g.z);
        Vector d = t.getEyeLocation().toVector().subtract(from.toVector());
        g.yaw = (float) Math.toDegrees(Math.atan2(-d.getX(), d.getZ()));
        g.model.setRotation(g.yaw + 180f, 0f);
        if (g.cooldown > 0) return;
        g.cooldown = 30;
        fire(from, t, 3.5, Color.fromRGB(0xFF5040));
        Sfx.at(from, Sfx.GUN_RIFLE, 0.7f, 1.3f);
    }

    private void drone(Gun g) {
        LivingEntity t = target(g, 18);
        // it guards the vault: whoever shoots from afar is the turrets' business
        if (t != null && Math.hypot(t.getLocation().getX() - g.site.ox() - VX, t.getLocation().getZ() - g.site.oz() - VZ) > 24) t = null;
        double tx, ty2, tz;
        if (t == null) {
            double a = (this.ty.tickNo / 20.0) * 0.6 + g.n * Math.PI;
            tx = VX + Math.cos(a) * 4;
            tz = VZ + Math.sin(a) * 4;
            ty2 = Tycoon.Y + 5;
        } else {
            tx = t.getLocation().getX() - g.site.ox();
            tz = t.getLocation().getZ() - g.site.oz();
            ty2 = t.getLocation().getY() + 2.6;
        }
        // fly at most a block and a half per step
        double dx = tx - g.x, dy = ty2 - g.y, dz = tz - g.z, d = Math.sqrt(dx * dx + dy * dy + dz * dz);
        double step = Math.min(d, 1.5);
        if (d > 0.01) {
            g.x += dx / d * step;
            g.y += dy / d * step;
            g.z += dz / d * step;
            g.yaw = (float) Math.toDegrees(Math.atan2(-dx, dz));
        }
        Location at = new Location(ty.world, g.site.ox() + g.x, g.y + 0.65, g.site.oz() + g.z, g.yaw + 180f, 0f);
        g.model.teleport(at);
        g.hit.teleport(new Location(ty.world, g.site.ox() + g.x, g.y, g.site.oz() + g.z));
        g.bar.teleport(new Location(ty.world, g.site.ox() + g.x, g.y + 1.5, g.site.oz() + g.z));
        if (t == null || g.cooldown > 0 || t.getLocation().distanceSquared(at) > 25) return;
        g.cooldown = 40;
        fire(at, t, 2.5, Color.fromRGB(0x35D6E6));
        t.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, 40, 1, true, false));
        ty.world.spawnParticle(Particle.ELECTRIC_SPARK, t.getLocation().add(0, 1, 0), 15, 0.3, 0.5, 0.3, 0.1);
        Sfx.at(at, Sfx.F_ZAP, 0.8f, 1.2f);
    }

    /** A shot: a line of dust to the target, who takes the damage (and loses a hack in progress). */
    private void fire(Location from, LivingEntity t, double damage, Color c) {
        Vector to = t.getLocation().add(0, 1.1, 0).toVector();
        Vector dir = to.clone().subtract(from.toVector());
        double len = dir.length();
        dir.normalize();
        for (double d = 0.5; d < len; d += 0.5)
            ty.world.spawnParticle(Particle.DUST, from.clone().add(dir.clone().multiply(d)), 1, 0, 0, 0, 0, new Particle.DustOptions(c, 0.7f));
        if (t instanceof Player p) {
            ty.combat.hurt(p, damage);
            p.sendActionBar(Text.mm(Lang.t(p, "rf.tur.shot")));
        } else ty.raiders.harm(t, damage);
    }
}
