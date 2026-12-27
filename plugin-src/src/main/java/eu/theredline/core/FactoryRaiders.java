package eu.theredline.core;

import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Husk;
import org.bukkit.entity.Interaction;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.inventory.EntityEquipment;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.LeatherArmorMeta;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Vector;

import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Redline Factory: the Rust Gang, robbers played by the server, so that defences, weapons and the police have a point
 * with a single player online too.
 * <ul>
 *   <li><b>A raid on your factory</b> every 12 to 18 active minutes (from the hall's walls on, never under the
 *       newcomer's protection, away, in a film or in the middle of another event), announced 20 seconds ahead. Two to
 *       five of them break the gate, then the electric door, then the vault, and one runs off with at most a tenth of
 *       it - kill that one and the bag is yours again. Wire, traps, turrets and drones work on them, a hit throws them
 *       out of what they are doing. All down = a reward.</li>
 *   <li><b>A convoy</b> of the gang's crosses each living district every 10 to 14 minutes. Wreck it and its load
 *       falls out - stolen money, with everything that belongs to it: heat, police, the way to the bank.</li>
 * </ul>
 * They are real mobs without a will of their own: where they go and whom they hit is decided here, because the gate and
 * the electric door are only pictures to the game and its own monsters would walk straight through them.
 */
final class FactoryRaiders {
    /** Whose money the convoy's is: nobody's, but stolen. */
    static final UUID CONVOY = new UUID(0L, 0xC0L);
    private static final long WARN_MS = 20_000, RAID_MS = 5 * 60_000L;
    private static final double SHARE = 0.10;
    private static final int CONVOY_HP = 110, PANEL_TIME = 14;

    private final Tycoon ty;
    private final Map<Tycoon.Site, Raid> raids = new HashMap<>();
    private final Map<Integer, Convoy> convoys = new HashMap<>();
    private final Map<Integer, Long> nextConvoy = new HashMap<>();

    private static final class Raid {
        final Tycoon.Site site;
        final long begins, ends;
        final List<Foe> foes = new ArrayList<>();
        final Set<UUID> helpers = new HashSet<>();
        int total, away, fled;
        double lock, panel, hack;
        /** What the one with the bag carries. */
        double loot;
        /** The vault was opened (or found empty): everybody out. */
        boolean spawned, leaving, lost, toldGate, toldDoor, toldVault;

        Raid(Tycoon.Site site, long now) {
            this.site = site;
            this.begins = now + WARN_MS;
            this.ends = begins + RAID_MS;
        }
    }

    private static final class Foe {
        final Husk mob;
        final boolean boss;
        final double lane;
        double hp, max;
        long stunned, nextHit, swing;
        /** Could not get at anybody (a fence, a crate between them): on with the raid until then. */
        long busyUntil;
        Location last;
        int stuck;
        boolean carrier;
        /** Who hit it last: it goes for them from further away. */
        UUID angry;
        long angryUntil;

        Foe(Husk mob, boolean boss, double lane) {
            this.mob = mob;
            this.boss = boss;
            this.lane = lane;
        }
    }

    private static final class Convoy {
        final int district;
        final double lane;
        ItemDisplay model, escort;
        Interaction hit;
        TextDisplay label;
        double x;
        final double end;
        final int dir;
        int hp = CONVOY_HP, cooldown;
        UUID attacker;
        long attackedAt;

        Convoy(int district, double lane, int dir) {
            this.district = district;
            this.lane = lane;
            this.dir = dir;
            double x0 = district * Tycoon.DISTRICT;
            this.x = x0 - dir * 212;
            this.end = x0 + dir * 212;
        }
    }

    FactoryRaiders(Tycoon ty) {
        this.ty = ty;
    }

    void start() {
        Bukkit.getScheduler().runTaskTimer(ty.plugin, this::tick, 5L, 5L);
        Bukkit.getScheduler().runTaskTimer(ty.plugin, this::drive, 2L, 2L);
        Bukkit.getScheduler().runTaskTimer(ty.plugin, this::convoys, 100L, 100L);
    }

    // ---------------------------------------------------------------- when they come

    /** A raid is announced or running here. */
    boolean active(Tycoon.Site s) {
        return raids.containsKey(s);
    }

    /** The robbers alive in this factory (the turrets' targets). */
    List<LivingEntity> mobs(Tycoon.Site s) {
        Raid r = raids.get(s);
        if (r == null || r.foes.isEmpty()) return List.of();
        List<LivingEntity> l = new ArrayList<>();
        for (Foe f : r.foes) if (f.mob.isValid() && !f.mob.isDead()) l.add(f.mob);
        return l;
    }

    /** Every second for a running factory whose owner is in the world. */
    void second(Tycoon.Site s, Player p) {
        Raid r = raids.get(s);
        if (r != null) {
            progress(r, p);
            return;
        }
        Tycoon.Profile o = s.owner;
        // the server went down while one of them was running with the bag: the money is still the owner's
        long lost = o.stat("raidLoot");
        if (lost > 0) {
            o.stats.remove("raidLoot");
            o.vault += lost;
            ty.dirty();
        }
        // (an order or a repair doesn't stop the time, or whoever takes one order after another would never see them)
        if (!home(s, p)) return;
        // counted in active seconds and saved, so that short visits add up too
        long in = Math.max(0, o.stats.getOrDefault("raidIn", 240L) - 1);
        o.stats.put("raidIn", in);
        if (in <= 0) start(s);
    }

    private boolean ready(Tycoon.Site s, Player p) {
        return home(s, p) && !ty.events.busy(s) && !ty.orders.busy(s) && !ty.combat.raided(s);
    }

    /** The owner is awake, in their district and in peace, past the protection, and there is a hall to break into. */
    private boolean home(Tycoon.Site s, Player p) {
        return s.active && s.built && s.has("hall_walls") && s.owner.protect <= 0 && ty.combat.fair(p) && !ty.combat.fighting(p)
                && System.currentTimeMillis() - s.lastMove < 60_000 && Tycoon.districtOf(p.getLocation()) == s.district;
    }

    /** The gang sets out for this factory now; false = not possible at the moment. */
    boolean start(Tycoon.Site s) {
        if (s == null || s.owner == null || raids.containsKey(s)) return false;
        Player p = Bukkit.getPlayer(s.owner.id);
        if (p == null || !ty.isTycoon(p.getWorld()) || !ready(s, p)) return false;
        raids.put(s, new Raid(s, System.currentTimeMillis()));
        s.owner.stats.put("raidIn", 720L + ty.rnd.nextInt(360));
        ty.dirty();
        p.showTitle(Title.title(Text.mm(Lang.t(p, "rf.rg.warn.title")), Text.mm(Lang.t(p, "rf.rg.warn.sub", WARN_MS / 1000)),
                Title.Times.times(Duration.ofMillis(100), Duration.ofSeconds(4), Duration.ofMillis(400))));
        Lang.msg(p, "rf.rg.warn.chat");
        Sfx.play(p, Sfx.F_ALARM, 0.9f, 1f);
        return true;
    }

    /** The owner's action bar: how far the gang is; and the raid's end when the owner has gone off. */
    private void progress(Raid r, Player p) {
        long now = System.currentTimeMillis();
        if (Tycoon.districtOf(p.getLocation()) == r.site.district) r.away = 0;
        else if (++r.away > 15) {
            end(r);
            Lang.msg(p, "rf.rg.off");
            return;
        }
        if (now < r.begins) {
            long left = (r.begins - now + 999) / 1000;
            if (left <= 5) p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_PLING, 0.8f, 0.8f);
            p.sendActionBar(Text.mm(Lang.t(p, "rf.rg.bar.warn", left)));
            return;
        }
        String what = r.loot > 0 ? Lang.t(p, "rf.rg.bar.loot", Tycoon.money(r.loot)) : r.leaving ? Lang.t(p, "rf.rg.bar.leave")
                : r.hack > 0 ? Lang.t(p, "rf.rg.bar.vault", (int) (100 * r.hack / hackTime(r.site)))
                : r.panel > 0 && ty.combat.doorOn(r.site) ? Lang.t(p, "rf.rg.bar.door", (int) (100 * r.panel / PANEL_TIME))
                : r.lock > 0 && ty.combat.gateLocked(r.site) ? Lang.t(p, "rf.rg.bar.gate", (int) (100 * r.lock / lockTime(r.site))) : null;
        if (what != null) p.sendActionBar(Text.mm(what));
    }

    /** Seconds one robber needs: the gate's lock (a gang's stronger locks take longer), the vault. */
    private double lockTime(Tycoon.Site s) {
        return 14 * (1 + 0.35 * ty.gangs.fort(s.owner.id));
    }

    private double hackTime(Tycoon.Site s) {
        return s.has("security") ? 34 : 22;
    }

    // ---------------------------------------------------------------- the robbers

    private void spawn(Raid r) {
        r.spawned = true;
        Tycoon.Site s = r.site;
        int d = 0;
        for (int t = 0; t < Tycoon.TIERS; t++) if (s.has("d" + t)) d++;
        // two in the first minutes of a factory, five at its end, the last one a tougher one
        r.total = Math.min(5, 2 + d / 3);
        for (int i = 0; i < r.total; i++) {
            boolean boss = d >= 6 && i == r.total - 1;
            double lane = (i - (r.total - 1) / 2.0) * 0.9;
            Location at = new Location(ty.world, s.ox() + 47.5 + lane * 1.6, Tycoon.Y + 1, s.oz() + Tycoon.PLOT + 5 + (i % 2), 180f, 0f);
            Foe f = new Foe(body(s, at, boss, i), boss, lane);
            f.max = f.hp = (12 + 1.2 * d) * (boss ? 1.7 : 1);
            f.last = at;
            AttributeInstance max = f.mob.getAttribute(Attribute.MAX_HEALTH);
            if (max != null) max.setBaseValue(f.max);
            f.mob.setHealth(f.max);
            name(f);
            r.foes.add(f);
            ty.world.spawnParticle(Particle.CLOUD, at.clone().add(0, 1, 0), 12, 0.3, 0.5, 0.3, 0.03);
        }
        ty.world.playSound(new Location(ty.world, s.ox() + 47.5, Tycoon.Y + 2, s.oz() + Tycoon.PLOT + 5), Sound.EVENT_RAID_HORN, 1.2f, 1.1f);
        Player p = Bukkit.getPlayer(s.owner.id);
        if (p != null) {
            p.showTitle(Title.title(Text.mm(Lang.t(p, "rf.rg.here.title")), Text.mm(Lang.t(p, "rf.rg.here.sub", r.total)),
                    Title.Times.times(Duration.ofMillis(100), Duration.ofSeconds(3), Duration.ofMillis(300))));
            Sfx.play(p, Sfx.F_ALARM, 0.9f, 1.1f);
        }
    }

    private Husk body(Tycoon.Site s, Location at, boolean boss, int n) {
        Husk h = ty.world.spawn(at, Husk.class, false, m -> {
            m.setPersistent(false);
            m.addScoreboardTag(Tycoon.TAG);
            m.addScoreboardTag(s.tag());
            m.addScoreboardTag("rf_thing");
            m.addScoreboardTag("rf_raider");
            m.setAdult();
            m.setShouldBurnInDay(false);
            m.setCanBreakDoors(false);
            m.setCanPickupItems(false);
            m.setRemoveWhenFarAway(false);
            m.setSilent(true);
            EntityEquipment eq = m.getEquipment();
            eq.clear();
            eq.setHelmet(new ItemStack(boss ? Material.IRON_HELMET : Material.CHAINMAIL_HELMET));
            eq.setChestplate(rust(Material.LEATHER_CHESTPLATE, 0xB4562A));
            eq.setLeggings(rust(Material.LEATHER_LEGGINGS, 0x4A3A32));
            eq.setBoots(rust(Material.LEATHER_BOOTS, 0x2E2623));
            eq.setItemInMainHand(new ItemStack(boss ? Material.IRON_AXE : n % 2 == 0 ? Material.IRON_SHOVEL : Material.IRON_PICKAXE));
        });
        // nothing of a monster's own mind: it would chase whoever is near through the closed gate
        Bukkit.getMobGoals().removeAllGoals(h);
        set(h, Attribute.FOLLOW_RANGE, 48);
        set(h, Attribute.MOVEMENT_SPEED, 0.27);
        set(h, Attribute.STEP_HEIGHT, 1.0);
        set(h, Attribute.KNOCKBACK_RESISTANCE, boss ? 0.5 : 0);
        if (boss) set(h, Attribute.SCALE, 1.2);
        // an effect that does nothing keeps it moving when the players are far away (entity activation range)
        h.addPotionEffect(new PotionEffect(PotionEffectType.LUCK, PotionEffect.INFINITE_DURATION, 0, false, false, false));
        return h;
    }

    private static void set(LivingEntity m, Attribute a, double v) {
        AttributeInstance i = m.getAttribute(a);
        if (i != null) i.setBaseValue(v);
    }

    private static ItemStack rust(Material m, int rgb) {
        ItemStack it = new ItemStack(m);
        if (it.getItemMeta() instanceof LeatherArmorMeta lm) {
            lm.setColor(Color.fromRGB(rgb));
            it.setItemMeta(lm);
        }
        return it;
    }

    private void name(Foe f) {
        int n = Math.max(0, Math.min(8, (int) Math.ceil(8 * f.hp / f.max)));
        f.mob.customName(Text.mm((f.carrier ? "<gold><bold>💰 </bold>" : "") + "<#d9773f>RUST GANG <red>" + "■".repeat(n) + "<dark_gray>" + "■".repeat(8 - n)));
        f.mob.setCustomNameVisible(true);
    }

    /** Four times a second while there is a raid: where each of them goes, what they break, whom they hit. */
    private void tick() {
        if (raids.isEmpty()) return;
        long now = System.currentTimeMillis();
        for (Raid r : new ArrayList<>(raids.values())) {
            if (!r.site.active || r.site.gone || r.site.owner == null) {
                end(r);
                continue;
            }
            if (now < r.begins) continue;
            if (!r.spawned) {
                Player p = Bukkit.getPlayer(r.site.owner.id);
                // a film or a trip out of town in the last seconds: they turn round
                if (p == null || !ty.isTycoon(p.getWorld()) || ty.tutorial.playing(p) || Tycoon.districtOf(p.getLocation()) != r.site.district) end(r);
                else spawn(r);
                continue;
            }
            for (Foe f : new ArrayList<>(r.foes)) {
                if (f.mob.isDead() || !f.mob.isValid()) {
                    // gone without a hit of ours
                    fell(r, f);
                    continue;
                }
                double hurt = ty.combat.defences(r.site, f.mob);
                if (hurt > 0) wound(r, f, hurt, 700);
                if (r.foes.contains(f)) act(r, f, now);
            }
            if (raids.get(r.site) != r) continue;
            if (now > r.ends) r.leaving = true;
            if (r.foes.isEmpty()) over(r);
            else if (now > r.ends + 45_000) {
                // whoever still stands about somewhere has had enough
                r.foes.removeIf(f -> {
                    if (f.carrier) fled(r);
                    r.fled++;
                    remove(f);
                    return true;
                });
                over(r);
            }
        }
    }

    /** 0 the street, 1 the yard, 2 the hall. */
    private static int zone(Tycoon.Site s, Location l) {
        double x = l.getX() - s.ox(), z = l.getZ() - s.oz();
        return z >= Tycoon.PLOT - 1 ? 0 : x >= 6 && x < 90 && z >= 18 && z < 61 ? 2 : 1;
    }

    /** May somebody get from one zone to the other? The closed gate and the electric door part them. */
    private boolean open(Tycoon.Site s, int a, int b) {
        int lo = Math.min(a, b), hi = Math.max(a, b);
        return lo == hi || !(lo == 0 && ty.combat.gateLocked(s)) && !(hi == 2 && ty.combat.doorOn(s));
    }

    private void act(Raid r, Foe f, long now) {
        Tycoon.Site s = r.site;
        Location l = f.mob.getLocation();
        double x = l.getX() - s.ox(), z = l.getZ() - s.oz();
        int zone = zone(s, l);
        boolean stunned = now < f.stunned;
        if (!f.carrier) {
            Player t = target(r, f, zone, l, now);
            if (t != null) {
                f.mob.getPathfinder().moveTo(t, 1.1);
                boolean reach = t.getLocation().distanceSquared(l) < 2.4 * 2.4 && f.mob.hasLineOfSight(t);
                if (reach || l.distanceSquared(f.last) > 0.8 * 0.8) {
                    f.stuck = 0;
                    f.last = l;
                } else if (++f.stuck > 12) {
                    f.stuck = 0;
                    f.busyUntil = now + 6000;
                }
                if (!stunned && now >= f.nextHit && reach) {
                    f.nextHit = now + 1600;
                    f.mob.swingHand(EquipmentSlot.HAND);
                    ty.world.playSound(l, Sound.ENTITY_PLAYER_ATTACK_STRONG, 0.8f, 0.8f);
                    ty.combat.hurt(t, f.boss ? 3.5 : 2.5);
                }
                return;
            }
        }
        double gx, gz;
        if (r.leaving) {
            // locked again behind them: they force it from the inside, nobody walks through a closed gate
            if (zone == 2 && z > 54 && ty.combat.doorOn(s)) ty.combat.breakDoor(s, 10_000);
            if (zone == 1 && z > 88 && ty.combat.gateLocked(s)) ty.combat.breakGate(s, 10_000);
            if (zone == 2) {
                gx = x > 62 ? 60 : 47.5;
                gz = x > 62 ? 52.5 : 64;
            } else if (zone == 1) {
                gx = 47.5;
                gz = Math.min(Tycoon.PLOT + 3, z + 18);
            } else {
                gx = 80;
                gz = Tycoon.PLOT + 5;
                if (x > 74) {
                    if (f.carrier) fled(r);
                    r.fled++;
                    r.foes.remove(f);
                    remove(f);
                    return;
                }
            }
        } else if (zone == 0) {
            if (ty.combat.gateLocked(s)) {
                gx = FactoryCombat.GATE_PANEL[0] - 1 + f.lane * 0.8;
                gz = FactoryCombat.GATE_PANEL[1] + 1.6;
                if (near(x, z, gx, gz, 2.2)) {
                    r.lock += work(f, stunned, now, FactoryCombat.GATE_PANEL, s) / hands(r);
                    if (!r.toldGate) {
                        r.toldGate = true;
                        tell(s, "rf.rg.gate");
                    }
                    if (r.lock >= lockTime(s)) {
                        ty.combat.breakGate(s, 60_000);
                        r.lock = 0;
                        tell(s, "rf.rg.gate.broken");
                    }
                    return;
                }
            } else {
                gx = 47.5 + f.lane;
                gz = 90;
            }
        } else if (zone == 1) {
            if (ty.combat.doorOn(s) && z < 74) {
                gx = FactoryCombat.PANEL[0] - 0.5 + f.lane;
                gz = FactoryCombat.PANEL[1] + 2;
                if (near(x, z, gx, gz, 2.2)) {
                    r.panel += work(f, stunned, now, FactoryCombat.PANEL, s) / hands(r);
                    if (!r.toldDoor) {
                        r.toldDoor = true;
                        tell(s, "rf.rg.door");
                    }
                    if (r.panel >= PANEL_TIME) {
                        ty.combat.breakDoor(s, 60_000);
                        r.panel = 0;
                        tell(s, "rf.rg.door.broken");
                    }
                    return;
                }
            } else {
                gx = 47.5 + f.lane;
                gz = z > 72 ? Math.max(66, z - 18) : 57;
            }
        } else if (x < 66) {
            gx = 70;
            gz = 52 + f.lane * 0.6;
        } else {
            gx = Tycoon.COLLECT_PAD[0] + 1 + f.lane * 0.6;
            gz = Tycoon.COLLECT_PAD[1] + 0.8;
            if (near(x, z, gx, gz, 1.8)) {
                // one is at the vault, the others keep watch round it
                r.hack += f == first(r, s) ? work(f, stunned, now, new double[]{84.5, 50}, s) : 0;
                if (!r.toldVault) {
                    r.toldVault = true;
                    tell(s, "rf.rg.vault");
                }
                if (r.hack >= hackTime(s)) grab(r, f);
                return;
            }
        }
        walk(r, f, l, gx, gz);
    }

    private static boolean near(double x, double z, double gx, double gz, double r) {
        return Math.hypot(gx - x, gz - z) < r;
    }

    /** However many they are, a lock never gives way faster than under two of them. */
    private static double hands(Raid r) {
        return Math.max(1, r.foes.size() / 2.0);
    }

    /** The first robber at the vault is the one who works on it. */
    private Foe first(Raid r, Tycoon.Site s) {
        for (Foe f : r.foes) {
            Location l = f.mob.getLocation();
            if (System.currentTimeMillis() >= f.stunned && Math.hypot(l.getX() - s.ox() - Tycoon.COLLECT_PAD[0] - 1, l.getZ() - s.oz() - Tycoon.COLLECT_PAD[1] - 0.8) < 4) return f;
        }
        return null;
    }

    /** A quarter of a second's work on a lock, a panel or the vault (nothing just after a hit). */
    private double work(Foe f, boolean stunned, long now, double[] at, Tycoon.Site s) {
        f.stuck = 0;
        f.last = f.mob.getLocation();
        f.mob.getPathfinder().stopPathfinding();
        if (stunned) return 0;
        Location to = new Location(ty.world, s.ox() + at[0], Tycoon.Y + 2, s.oz() + at[1]);
        f.mob.lookAt(to);
        if (now >= f.swing) {
            f.swing = now + 900;
            f.mob.swingHand(EquipmentSlot.HAND);
            ty.world.spawnParticle(Particle.ELECTRIC_SPARK, to, 5, 0.3, 0.3, 0.3, 0.08);
            ty.world.playSound(to, Sound.ENTITY_ZOMBIE_ATTACK_IRON_DOOR, 0.4f, 1.5f);
        }
        return 0.25;
    }

    /** On towards a spot; one that gets no further for four seconds is put there (they must never be stuck in a corner). */
    private void walk(Raid r, Foe f, Location l, double gx, double gz) {
        Location to = new Location(ty.world, r.site.ox() + gx, Tycoon.Y + 1, r.site.oz() + gz);
        if (l.distanceSquared(f.last) > 0.8 * 0.8) {
            f.last = l;
            f.stuck = 0;
        } else if (++f.stuck > 16) {
            f.stuck = 0;
            f.last = to;
            ty.world.spawnParticle(Particle.CLOUD, l.clone().add(0, 1, 0), 10, 0.3, 0.5, 0.3, 0.02);
            f.mob.teleport(to);
            return;
        }
        // a fresh path only now and then, walking on in between
        if (f.stuck % 4 == 0 || !f.mob.getPathfinder().hasPath()) f.mob.getPathfinder().moveTo(to, f.carrier ? 1.05 : 1.0);
    }

    /** The player this one goes for: near, reachable, and at most two robbers on the same player. */
    private Player target(Raid r, Foe f, int zone, Location l, long now) {
        if (now < f.busyUntil) return null;
        // the one at the vault keeps to it unless hit
        boolean angry = f.angry != null && now < f.angryUntil;
        if (!angry && !r.leaving && r.hack > 0 && f == first(r, r.site)) return null;
        Player best = null;
        double bd = Double.MAX_VALUE;
        for (Player p : ty.world.getPlayers()) {
            double reach = angry && p.getUniqueId().equals(f.angry) ? 14 : 7, d = p.getLocation().distanceSquared(l);
            if (d > Math.min(bd, reach * reach) || Math.abs(p.getLocation().getY() - l.getY()) > 2.5 || !ty.combat.fair(p)) continue;
            int there = zone(r.site, p.getLocation());
            // on the other side of the fence they would only run against it
            if (there == 0 ? zone != 0 && l.getZ() - r.site.oz() < Tycoon.PLOT - 4 : ty.siteAt(p.getLocation()) != r.site) continue;
            if (!open(r.site, zone, there)) continue;
            int nearer = 0;
            for (Foe o : r.foes) if (o != f && !o.carrier && o.mob.getLocation().distanceSquared(p.getLocation()) < d) nearer++;
            if (nearer >= 2) continue;
            best = p;
            bd = d;
        }
        return best;
    }

    /** The vault is open: one takes the bag, everybody runs. */
    private void grab(Raid r, Foe f) {
        Tycoon.Profile o = r.site.owner;
        r.leaving = true;
        double take = Math.floor(o.vault * SHARE);
        if (take < 1) {
            tell(r.site, "rf.rg.empty");
            return;
        }
        o.vault -= take;
        r.loot = take;
        // should the server stop now, it goes back into the vault
        o.stats.put("raidLoot", (long) take);
        ty.dirty();
        f.carrier = true;
        f.mob.setGlowing(true);
        f.mob.getEquipment().setItemInOffHand(ty.modelItem("rf_cash"));
        name(f);
        Player p = Bukkit.getPlayer(o.id);
        if (p != null) {
            p.showTitle(Title.title(Text.mm(Lang.t(p, "rf.rg.loot.title")), Text.mm(Lang.t(p, "rf.rg.loot.sub", Tycoon.money(take))),
                    Title.Times.times(Duration.ofMillis(100), Duration.ofSeconds(3), Duration.ofMillis(300))));
            Sfx.play(p, Sfx.F_ALARM, 0.9f, 1.2f);
        }
    }

    private void tell(Tycoon.Site s, String key, Object... args) {
        Player p = Bukkit.getPlayer(s.owner.id);
        if (p != null) Lang.msg(p, key, args);
    }

    // ---------------------------------------------------------------- hitting them

    /** A hit on a raider or the convoy; true = it was ours. */
    boolean hit(Player p, Entity en, double damage) {
        if (en.getScoreboardTags().contains("rf_convoy_hit")) {
            hitConvoy(p, en, damage);
            return true;
        }
        if (!en.getScoreboardTags().contains("rf_raider")) return false;
        for (Raid r : raids.values()) for (Foe f : r.foes) {
            if (!f.mob.getUniqueId().equals(en.getUniqueId())) continue;
            if (ty.logistics.protectedNow(p)) {
                p.sendActionBar(Text.mm(Lang.t(p, "rf.protect.noattack")));
                return true;
            }
            ty.combat.fought(p);
            r.helpers.add(p.getUniqueId());
            f.angry = p.getUniqueId();
            f.angryUntil = System.currentTimeMillis() + 6000;
            Vector push = f.mob.getLocation().toVector().subtract(p.getLocation().toVector()).setY(0);
            if (push.lengthSquared() > 0.01) f.mob.knockback(0.35, -push.getX(), -push.getZ());
            wound(r, f, damage, 700);
            return true;
        }
        return true;
    }

    /** A turret or a guard drone hit one of them. */
    void harm(LivingEntity m, double damage) {
        for (Raid r : raids.values()) for (Foe f : r.foes) if (f.mob.getUniqueId().equals(m.getUniqueId())) {
            wound(r, f, damage, 400);
            return;
        }
    }

    private void wound(Raid r, Foe f, double damage, int stun) {
        f.hp -= damage;
        f.stunned = Math.max(f.stunned, System.currentTimeMillis() + stun);
        ty.world.playSound(f.mob.getLocation(), Sound.ENTITY_PILLAGER_HURT, 0.8f, 0.9f);
        ty.combat.hurtMob(f.mob, f.hp <= 0 ? 10_000 : damage);
        if (f.hp <= 0) fell(r, f);
        else name(f);
    }

    /** One is down; the one with the bag drops it. */
    private void fell(Raid r, Foe f) {
        if (!r.foes.remove(f)) return;
        Location at = f.mob.getLocation();
        ty.combat.forget(f.mob.getUniqueId());
        ty.world.playSound(at, Sound.ENTITY_PILLAGER_DEATH, 1f, 0.9f);
        ty.world.spawnParticle(Particle.CLOUD, at.clone().add(0, 1, 0), 10, 0.3, 0.4, 0.3, 0.03);
        if (!f.mob.isDead()) f.mob.remove();
        if (!f.carrier || r.loot <= 0) return;
        double bag = r.loot;
        r.loot = 0;
        r.site.owner.stats.remove("raidLoot");
        at.setY(Tycoon.Y + 1);
        ty.logistics.drop(at, bag, r.site.owner.id);
        tell(r.site, "rf.rg.dropped", Tycoon.money(bag));
    }

    /** The one with the bag got away. */
    private void fled(Raid r) {
        if (r.loot <= 0) return;
        r.lost = true;
        r.site.owner.stats.remove("raidLoot");
        Player p = Bukkit.getPlayer(r.site.owner.id);
        if (p != null) {
            p.showTitle(Title.title(Text.mm(Lang.t(p, "rf.rg.lost.title")), Text.mm(Lang.t(p, "rf.rg.lost.sub", Tycoon.money(r.loot))),
                    Title.Times.times(Duration.ofMillis(100), Duration.ofSeconds(3), Duration.ofMillis(400))));
            Sfx.play(p, Sfx.OUT, 0.9f, 1f);
        }
        r.loot = 0;
        ty.dirty();
    }

    private void remove(Foe f) {
        ty.combat.forget(f.mob.getUniqueId());
        f.mob.remove();
    }

    /** Nobody of them left: a reward if none got away. */
    private void over(Raid r) {
        raids.remove(r.site);
        Tycoon.Profile o = r.site.owner;
        Player p = Bukkit.getPlayer(o.id);
        if (r.fled > 0) {
            if (!r.lost && p != null) Lang.msg(p, "rf.rg.gone");
            return;
        }
        double prize = Math.max(300, ty.income(o) * 90);
        o.cash += prize;
        ty.earn(o, prize);
        o.add("raidersBeaten", 1);
        o.add("bounties", 1);
        ty.gangs.progress(o.id, "raiders", 1);
        ty.gangs.addPoints(o.id, 5);
        if (p != null) {
            p.showTitle(Title.title(Text.mm(Lang.t(p, "rf.rg.won.title")), Text.mm(Lang.t(p, "rf.rg.won.sub", Tycoon.money(prize))),
                    Title.Times.times(Duration.ofMillis(100), Duration.ofSeconds(4), Duration.ofMillis(500))));
            Sfx.play(p, Sfx.ACHIEVEMENT, 1f, 1.1f);
            ty.menus.checkAchievements(p, o);
        }
        // whoever helped gets a little too
        for (UUID u : r.helpers) {
            Player h = Bukkit.getPlayer(u);
            if (u.equals(o.id) || h == null || !ty.isTycoon(h.getWorld())) continue;
            Tycoon.Profile ho = ty.profile(u);
            double thanks = Math.max(100, ty.income(ho) * 30);
            ho.cash += thanks;
            ty.earn(ho, thanks);
            Lang.msg(h, "rf.rg.helped", o.name, Tycoon.money(thanks));
        }
    }

    /** Called off: the robbers go, money on the run goes back into the vault. */
    private void end(Raid r) {
        raids.remove(r.site);
        for (Foe f : r.foes) remove(f);
        r.foes.clear();
        if (r.loot > 0 && r.site.owner != null) {
            r.site.owner.vault += r.loot;
            r.site.owner.stats.remove("raidLoot");
            ty.dirty();
        }
        r.loot = 0;
    }

    /** The plot is given up (the owner left or was reborn). */
    void release(Tycoon.Site s) {
        Raid r = raids.get(s);
        if (r != null) end(r);
    }

    /** The player left the world. */
    void left(Player p) {
        for (Convoy c : convoys.values()) if (p.getUniqueId().equals(c.attacker)) c.attacker = null;
    }

    // ---------------------------------------------------------------- the convoy

    /** Every 5 seconds: is it time for one in a living district? */
    private void convoys() {
        long now = System.currentTimeMillis();
        for (int d = 0; d < ty.districts.size(); d++) {
            List<Player> there = robbers(d);
            Long next = nextConvoy.get(d);
            if (next == null) {
                if (!there.isEmpty()) nextConvoy.put(d, now + 5 * 60_000L);
                continue;
            }
            if (now < next || there.isEmpty() || convoys.containsKey(d)) continue;
            nextConvoy.put(d, now + (10 * 60 + ty.rnd.nextInt(240)) * 1000L);
            Convoy c = new Convoy(d, ty.rnd.nextInt(3) == 0 ? -103.4 : 4.6, ty.rnd.nextBoolean() ? 1 : -1);
            convoys.put(d, c);
            spawn(c);
            for (Player p : there) {
                Lang.msg(p, c.lane > 0 ? "rf.cv.main" : "rf.cv.back");
                p.playSound(p.getLocation(), Sound.EVENT_RAID_HORN, 0.4f, 1.8f);
            }
        }
    }

    /** Who in the district could rob it: awake, past the protection, not in a film or defending their own vault. */
    private List<Player> robbers(int d) {
        List<Player> l = new ArrayList<>();
        for (Player p : ty.world.getPlayers()) {
            Tycoon.Site s = ty.sites.get(p.getUniqueId());
            if (s == null || !s.active || raids.containsKey(s) || Tycoon.districtOf(p.getLocation()) != d || !ty.combat.fair(p)) continue;
            if (System.currentTimeMillis() - s.lastMove < 2 * 60_000L) l.add(p);
        }
        return l;
    }

    private ItemDisplay car(Convoy c, String model, float scale, double x) {
        return ty.world.spawn(new Location(ty.world, x, Tycoon.Y + 1 + 0.5 * scale, c.lane, c.dir > 0 ? 90f : -90f, 0f), ItemDisplay.class, e -> {
            e.setItemStack(ty.modelItem(model));
            e.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.NONE);
            e.setPersistent(false);
            e.addScoreboardTag(Tycoon.TAG);
            e.setBrightness(new Display.Brightness(15, 15));
            e.setTeleportDuration(2);
            e.setGlowing(true);
            e.setGlowColorOverride(Color.fromRGB(0xD9773F));
            e.setTransformation(new org.bukkit.util.Transformation(new org.joml.Vector3f(), new org.joml.AxisAngle4f(),
                    new org.joml.Vector3f(scale, scale, scale), new org.joml.AxisAngle4f()));
        });
    }

    private void spawn(Convoy c) {
        c.model = car(c, "rf_truck_armored", 2.4f, c.x);
        c.escort = car(c, "rf_car_escort", 1.9f, c.x - c.dir * 7);
        Location at = new Location(ty.world, c.x, Tycoon.Y + 1, c.lane);
        c.hit = ty.world.spawn(at, Interaction.class, i -> {
            i.setInteractionWidth(2.8f);
            i.setInteractionHeight(2.8f);
            i.setResponsive(true);
            i.setPersistent(false);
            i.addScoreboardTag(Tycoon.TAG);
            i.addScoreboardTag("rf_convoy_hit");
            i.addScoreboardTag("rf_thing");
        });
        c.label = ty.sign(at.clone().add(0, 3.6, 0), 0.9f, label(c), 0, null);
    }

    private static String label(Convoy c) {
        int n = Math.max(0, (int) Math.ceil(10.0 * c.hp / CONVOY_HP));
        return "<#d9773f><bold>RUST GANG</bold>\n<red>" + "■".repeat(n) + "<dark_gray>" + "■".repeat(10 - n);
    }

    private void remove(Convoy c) {
        for (Entity e : new Entity[]{c.model, c.escort, c.hit, c.label}) if (e != null) e.remove();
    }

    /** Every 2 ticks: it rolls on (slower while it is under fire), the escort shoots back. */
    private void drive() {
        if (convoys.isEmpty()) return;
        long now = System.currentTimeMillis();
        for (Convoy c : new ArrayList<>(convoys.values())) {
            boolean fire = c.attacker != null && now - c.attackedAt < 8000;
            c.x += c.dir * (fire ? 0.24 : 0.42);
            if ((c.end - c.x) * c.dir <= 0 || !c.model.isValid() || !ty.awake(c.district)) {
                convoys.remove(c.district);
                boolean away = c.hp < CONVOY_HP;
                remove(c);
                Player a = c.attacker == null ? null : Bukkit.getPlayer(c.attacker);
                if (away && a != null && ty.isTycoon(a.getWorld())) Lang.msg(a, "rf.cv.away");
                continue;
            }
            float yaw = c.dir > 0 ? 90f : -90f;
            c.model.teleport(new Location(ty.world, c.x, Tycoon.Y + 1 + 1.2, c.lane, yaw, 0f));
            Location car = new Location(ty.world, c.x - c.dir * 7, Tycoon.Y + 1 + 0.95, c.lane, yaw, 0f);
            c.escort.teleport(car);
            c.hit.teleport(new Location(ty.world, c.x, Tycoon.Y + 1, c.lane));
            c.label.teleport(new Location(ty.world, c.x, Tycoon.Y + 4.6, c.lane));
            if (ty.tickNo % 16 < 2) ty.world.playSound(c.model.getLocation(), Sound.BLOCK_NOTE_BLOCK_BASEDRUM, 0.1f, 0.5f);
            if (c.cooldown > 0) c.cooldown -= 2;
            if (fire && c.cooldown <= 0) shootBack(c, car.add(0, 1.2, 0));
        }
    }

    private void shootBack(Convoy c, Location from) {
        Player a = Bukkit.getPlayer(c.attacker);
        if (a == null || !ty.combat.fair(a) || a.getLocation().distanceSquared(from) > 50 * 50) return;
        c.cooldown = 40;
        Vector dir = a.getLocation().add(0, 1.1, 0).toVector().subtract(from.toVector());
        double len = dir.length();
        if (len < 0.1) return;
        dir.normalize();
        for (double d = 0.5; d < len; d += 0.6)
            ty.world.spawnParticle(Particle.DUST, from.clone().add(dir.clone().multiply(d)), 1, 0, 0, 0, 0, new Particle.DustOptions(Color.fromRGB(0xD9773F), 0.6f));
        Sfx.at(from, Sfx.GUN_PISTOL, 1f, 0.8f);
        ty.combat.hurt(a, 2.5);
        a.sendActionBar(Text.mm(Lang.t(a, "rf.cv.shot")));
    }

    private void hitConvoy(Player p, Entity en, double damage) {
        for (Convoy c : convoys.values()) {
            if (c.hit == null || !c.hit.getUniqueId().equals(en.getUniqueId())) continue;
            if (ty.logistics.protectedNow(p)) {
                p.sendActionBar(Text.mm(Lang.t(p, "rf.protect.noattack")));
                return;
            }
            ty.combat.fought(p);
            c.attacker = p.getUniqueId();
            c.attackedAt = System.currentTimeMillis();
            c.hp -= (int) Math.ceil(damage);
            Location at = c.model.getLocation();
            ty.world.spawnParticle(Particle.CRIT, at, 8, 0.6, 0.6, 0.6, 0.1);
            ty.world.playSound(at, Sound.ENTITY_IRON_GOLEM_HURT, 0.6f, 1.3f);
            c.label.text(Text.mm(label(c)));
            if (c.hp > 0) return;
            convoys.remove(c.district);
            remove(c);
            ty.world.spawnParticle(Particle.EXPLOSION_EMITTER, at, 1, 0, 0, 0, 0);
            ty.world.spawnParticle(Particle.LARGE_SMOKE, at, 30, 1, 1, 1, 0.05);
            ty.world.playSound(at, Sound.ENTITY_GENERIC_EXPLODE, 2f, 0.8f);
            Tycoon.Profile o = ty.profile(p.getUniqueId());
            double load = Math.max(800, ty.income(o) * 180);
            at.setY(Tycoon.Y + 1);
            ty.logistics.drop(at, load, CONVOY);
            o.add("convoys", 1);
            ty.dirty();
            p.showTitle(Title.title(Text.mm(Lang.t(p, "rf.cv.won.title")), Text.mm(Lang.t(p, "rf.cv.won.sub", Tycoon.money(load))),
                    Title.Times.times(Duration.ofMillis(100), Duration.ofSeconds(4), Duration.ofMillis(400))));
            ty.police.crime(p, load);
            ty.gangs.progress(p.getUniqueId(), "convoys", 1);
            ty.gangs.addPoints(p.getUniqueId(), 5);
            ty.menus.checkAchievements(p, o);
            return;
        }
    }

    // ---------------------------------------------------------------- the sidebar

    /** The sidebar's line, or null. */
    String line(Tycoon.Site s, Player p) {
        Raid r = raids.get(s);
        if (r != null) return r.spawned ? Lang.t(p, "rf.sb.rg", r.foes.size(), r.total)
                : Lang.t(p, "rf.sb.rg.warn", Text.mmss((int) Math.max(0, (r.begins - System.currentTimeMillis()) / 1000)));
        Convoy c = convoys.get(Tycoon.districtOf(p.getLocation()));
        if (c == null || ty.logistics.protectedNow(p)) return null;
        return Lang.t(p, c.lane > 0 ? "rf.sb.cv.main" : "rf.sb.cv.back", (int) Math.abs(c.x - p.getLocation().getX()), c.x < p.getLocation().getX() ? "←" : "→");
    }
}
