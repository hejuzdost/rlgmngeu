package eu.theredline.core;

import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Interaction;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Vector;

import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * The law in Redline Factory.
 * <ul>
 *   <li><b>Heat:</b> every raid, every wrecked truck, convoy and police car adds one. At 1 the police keep an eye on
 *       you, at 2 they chase you, at 3 you are WANTED: the whole town is told, you glow red with a sign over your head
 *       and a bounty grows with each new crime. At 5 they come from further away and block the way into the bank.
 *       Whoever kills a wanted thief (not their gang) gets the bounty, paid from the thief's cash as far as it goes.</li>
 *   <li><b>Ways out:</b> two minutes out of the police's sight take one heat away; the teller in the bank takes a
 *       fine for all of it at once; the police catching you ends it too.</li>
 *   <li><b>Police patrols:</b> two police cars cruise the boulevard and the back street of each district. A
 *       player with 2 heat, or one carrying a big backpack of stolen money, who comes near the street gets chased
 *       and tased (the police never enter a factory). Killed by the police: the stolen money goes back to its
 *       owner's vault. A police car can be shot to pieces - it shoots back, and it makes you hotter.</li>
 * </ul>
 */
final class FactoryPolice implements Listener {
    static final int WANTED_HEAT = 3, CHASE_HEAT = 2, HUNT_HEAT = 5, MAX_HEAT = 6, CAR_HP = 60;
    /** Seconds out of the police's sight that take one heat away. */
    static final int COOL = 120;
    private static final double PATROL_SPEED = 0.55, CHASE_SPEED = 0.75;

    private final Tycoon ty;
    private final List<Car> cars = new ArrayList<>();
    /** Wanted players' signs over their heads. */
    private final Map<UUID, TextDisplay> signs = new HashMap<>();
    /** Last tased by the police (a death soon after is the police's). */
    private final Map<UUID, Long> tased = new HashMap<>();
    /** Attacked a police car: they go for them until then, wanted or not. */
    private final Map<UUID, Long> aggro = new HashMap<>();
    /** Told lately that the police are watching. */
    private final Map<UUID, Long> watched = new HashMap<>();
    /** "killer:victim" -> no top-up from the town and no gang points for this pair before. */
    private final Map<String, Long> paidPair = new HashMap<>();
    /** Our own tick count (the 2-tick timer may never see a round tickNo). */
    private long ticks;

    private static final class Car {
        final int district;
        final double lane, x0, x1;
        /** The road block in front of the bank: it stands still and is only there while somebody is hunted. */
        final boolean block;
        ItemDisplay model;
        Interaction hit;
        TextDisplay bar;
        double x, z;
        int dir = 1, hp = CAR_HP, cooldown;
        float yaw;
        UUID chasing;
        long downUntil;

        Car(int district, double lane, double x0, double x1, double start, boolean block) {
            this.district = district;
            this.lane = lane;
            this.x0 = x0;
            this.x1 = x1;
            this.x = start;
            this.z = lane;
            this.block = block;
        }
    }

    FactoryPolice(Tycoon ty) {
        this.ty = ty;
    }

    void start() {
        Bukkit.getScheduler().runTaskTimer(ty.plugin, this::tick, 2L, 2L);
        Bukkit.getScheduler().runTaskTimer(ty.plugin, this::second, 20L, 20L);
    }

    // ---------------------------------------------------------------- heat, wanted, bounties

    boolean wanted(Tycoon.Profile o) {
        return o.heat >= WANTED_HEAT;
    }

    /** A crime: more heat, a bigger bounty; the town hears of a new wanted thief. */
    void crime(Player p, double amount) {
        Tycoon.Profile o = ty.profile(p.getUniqueId());
        boolean was = wanted(o);
        o.heat = Math.min(MAX_HEAT, o.heat + 1);
        o.heatCool = COOL;
        if (wanted(o)) o.bounty += Math.max(amount * 0.3, was ? 0 : Math.max(500, ty.income(o) * 120));
        ty.dirty();
        if (!wanted(o)) {
            Lang.msg(p, o.heat >= CHASE_HEAT ? "rf.wanted.heat2" : "rf.wanted.heat", o.heat, WANTED_HEAT);
            return;
        }
        if (o.heat == HUNT_HEAT) Lang.msg(p, "rf.wanted.hunt");
        if (!was) {
            p.showTitle(Title.title(Text.mm(Lang.t(p, "rf.wanted.you.title")), Text.mm(Lang.t(p, "rf.wanted.you.sub", Tycoon.money(o.bounty))),
                    Title.Times.times(Duration.ofMillis(100), Duration.ofSeconds(3), Duration.ofMillis(500))));
            for (Player x : ty.world.getPlayers()) {
                Lang.msg(x, "rf.wanted.all", Disguise.shown(p), Tycoon.money(o.bounty));
                x.playSound(x.getLocation(), Sound.EVENT_RAID_HORN, 0.4f, 1.6f);
            }
        } else Lang.msg(p, "rf.wanted.more", Tycoon.money(o.bounty));
    }

    /** What it costs to have all the heat taken away (0 = nothing to pay). */
    double fine(Tycoon.Profile o) {
        return o.heat <= 0 ? 0 : Tycoon.nice(Math.max(200, ty.income(o) * 25) * o.heat + o.bounty * 0.5);
    }

    /** The bank's teller: pays the fine from the account; false = nothing to pay or not enough. */
    boolean payFine(Player p) {
        Tycoon.Profile o = ty.profile(p.getUniqueId());
        double fine = fine(o);
        if (fine <= 0) {
            Lang.msg(p, "rf.fine.none");
            return false;
        }
        if (o.cash < fine) {
            Lang.msg(p, "rf.needcash", Tycoon.moneyUp(fine - o.cash));
            return false;
        }
        o.cash -= fine;
        end(p, o);
        aggro.remove(p.getUniqueId());
        ty.dirty();
        Sfx.play(p, Sfx.BANK, 0.8f, 1f);
        Lang.msg(p, "rf.fine.paid", Tycoon.money(fine));
        return true;
    }

    /** A death in the factory world: the bounty to the killer, the police's catch back to the victims. */
    @EventHandler(priority = EventPriority.LOW)
    public void onDeath(PlayerDeathEvent e) {
        Player v = e.getPlayer();
        if (!ty.isTycoon(v.getWorld())) return;
        Tycoon.Profile o = ty.profiles.get(v.getUniqueId());
        if (o == null) return;
        Player k = v.getKiller();
        if (k != null) ty.gangs.kill(k, v);
        boolean police = k == null && System.currentTimeMillis() - tased.getOrDefault(v.getUniqueId(), 0L) < 6000;
        // the police take the stolen money back to its owner (before the backpack drops as a bag)
        if (police && o.hot >= 1) {
            double back = Math.min(o.hot, o.carried);
            Tycoon.Profile victim = o.hotFrom == null ? null : ty.profiles.get(o.hotFrom);
            if (victim != null && back >= 1) {
                victim.vault += back;
                Player vp = Bukkit.getPlayer(victim.id);
                if (vp != null) Lang.msg(vp, "rf.police.returned", Tycoon.money(back), Disguise.shown(v));
            }
            o.carried -= back;
            Lang.msg(v, "rf.police.caught", Tycoon.money(back));
            // (otherwise it stays marked as stolen: the backpack falls as a bag that remembers whose it is)
            o.hot = 0;
            o.hotFrom = null;
        }
        if (wanted(o)) {
            if (k != null && !ty.gangs.ally(k.getUniqueId(), v.getUniqueId())) {
                Tycoon.Profile kp = ty.profile(k.getUniqueId());
                double paid = Math.min(o.cash, o.bounty);
                o.cash -= paid;
                // the town adds a little when the thief is broke - never the whole bounty, or friends would print money with it
                // and only once an hour for the same two people
                long now = System.currentTimeMillis();
                String pair = k.getUniqueId() + ":" + v.getUniqueId();
                boolean fresh = paidPair.getOrDefault(pair, 0L) < now;
                if (fresh) {
                    paidPair.values().removeIf(t -> t < now);
                    paidPair.put(pair, now + 60 * 60_000L);
                    paid += Math.min(o.bounty - paid, 500 + ty.income(kp) * 120);
                    ty.gangs.addPoints(k.getUniqueId(), 15);
                }
                kp.cash += paid;
                kp.add("hunted", 1);
                k.showTitle(Title.title(Text.mm(Lang.t(k, "rf.wanted.got.title")), Text.mm(Lang.t(k, "rf.wanted.got.sub", Disguise.shown(v), Tycoon.money(paid))),
                        Title.Times.times(Duration.ofMillis(100), Duration.ofSeconds(3), Duration.ofMillis(400))));
                Sfx.play(k, Sfx.ACHIEVEMENT, 1f, 1.3f);
                for (Player x : ty.world.getPlayers()) Lang.msg(x, "rf.wanted.caught.all", Disguise.shown(k), Disguise.shown(v), Tycoon.money(paid));
                end(v, o);
            } else if (police) {
                for (Player x : ty.world.getPlayers()) Lang.msg(x, "rf.wanted.police.all", Disguise.shown(v));
                end(v, o);
            }
        } else if (police) end(v, o);
        ty.dirty();
    }

    private void end(Player v, Tycoon.Profile o) {
        o.heat = 0;
        o.bounty = 0;
        removeSign(v.getUniqueId());
        v.setGlowing(false);
    }

    private void removeSign(UUID u) {
        TextDisplay t = signs.remove(u);
        if (t != null) t.remove();
    }

    void left(Player p) {
        removeSign(p.getUniqueId());
        aggro.remove(p.getUniqueId());
        tased.remove(p.getUniqueId());
        watched.remove(p.getUniqueId());
        p.setGlowing(false);
    }

    /** On the street with a police car near, or being chased: then nothing cools down. */
    boolean seen(Player p) {
        if (ty.siteAt(p.getLocation()) != null) return false;
        for (Car c : cars) if (c.model != null && (p.getUniqueId().equals(c.chasing) || here(c).distanceSquared(p.getLocation()) < 40 * 40)) return true;
        return false;
    }

    /** Every second: heat cools, wanted players glow under their sign. */
    private void second() {
        for (Player p : ty.world.getPlayers()) {
            Tycoon.Profile o = ty.profiles.get(p.getUniqueId());
            if (o == null) continue;
            // (saved profiles start with the old ten minutes)
            if (o.heatCool > COOL) o.heatCool = COOL;
            if (o.heat > 0 && !ty.tutorial.playing(p) && !seen(p) && --o.heatCool <= 0) {
                o.heat--;
                o.heatCool = COOL;
                if (o.heat == WANTED_HEAT - 1) {
                    o.bounty = 0;
                    Lang.msg(p, "rf.wanted.cooled");
                }
                ty.dirty();
            }
            if (wanted(o) && !ty.tutorial.playing(p)) {
                p.setGlowing(true);
                TextDisplay t = signs.get(p.getUniqueId());
                String text = Lang.t(Lang.Language.CS, "rf.wanted.sign", Tycoon.money(o.bounty));
                if (t == null || !t.isValid()) {
                    t = ty.world.spawn(p.getLocation().add(0, 2.4, 0), TextDisplay.class, d -> {
                        d.setBillboard(Display.Billboard.CENTER);
                        d.setPersistent(false);
                        d.addScoreboardTag(Tycoon.TAG);
                        d.setBackgroundColor(Color.fromARGB(160, 120, 0, 0));
                        d.setTransformation(new org.bukkit.util.Transformation(new org.joml.Vector3f(0, 0.45f, 0), new org.joml.AxisAngle4f(),
                                new org.joml.Vector3f(0.8f, 0.8f, 0.8f), new org.joml.AxisAngle4f()));
                    });
                    t.setTeleportDuration(2);
                    signs.put(p.getUniqueId(), t);
                }
                t.text(Text.mm(text));
                if (ty.tickNo % 40 < 20) p.getWorld().spawnParticle(Particle.DUST, p.getLocation().add(0, 2.2, 0), 3, 0.3, 0.1, 0.3, 0, new Particle.DustOptions(Color.RED, 1f));
            } else if (signs.containsKey(p.getUniqueId())) {
                removeSign(p.getUniqueId());
                p.setGlowing(false);
            }
        }
        signs.keySet().removeIf(u -> {
            Player p = Bukkit.getPlayer(u);
            if (p != null && ty.isTycoon(p.getWorld())) return false;
            TextDisplay t = signs.get(u);
            if (t != null) t.remove();
            return true;
        });
    }

    List<String> board(Player p, Tycoon.Profile o) {
        List<String> l = new ArrayList<>();
        if (wanted(o)) l.add(Lang.t(p, "rf.sb.wanted", Tycoon.money(o.bounty)));
        else if (o.heat > 0) l.add(Lang.t(p, "rf.sb.heat", "{i:fire}".repeat(o.heat), WANTED_HEAT));
        if (o.heat > 0) l.add(seen(p) ? Lang.t(p, "rf.sb.seen") : Lang.t(p, "rf.sb.cool", Text.mmss(Math.max(0, Math.min(COOL, o.heatCool)))));
        return l;
    }

    /** The most wanted: everyone wanted right now, with their bounty. */
    void menu(Player p) {
        Menu m = Menu.paint(p, PackArt.Theme.TYCOON, 4, Lang.t(p, "rf.wanted.menu"));
        int slot = 10;
        for (Player x : ty.world.getPlayers()) {
            Tycoon.Profile o = ty.profiles.get(x.getUniqueId());
            if (o == null || !wanted(o) || slot > 25) continue;
            var it = Items.make(org.bukkit.Material.PLAYER_HEAD, "<red><bold>🚨 " + Disguise.shown(x), Lang.lines(p, "rf.wanted.menu.line", Tycoon.money(o.bounty), o.heat,
                    ty.siteAt(x.getLocation()) == null ? Lang.t(p, "rf.wanted.where.street") : Lang.t(p, "rf.wanted.where.factory")));
            if (it.getItemMeta() instanceof org.bukkit.inventory.meta.SkullMeta sm) {
                Heads.owner(sm, x);
                it.setItemMeta(sm);
            }
            m.set(slot++, it);
            if (slot % 9 == 8) slot += 2;
        }
        if (slot == 10) m.set(13, Items.make(org.bukkit.Material.LIME_DYE, Lang.t(p, "rf.wanted.none"), Lang.lines(p, "rf.wanted.none.lore")));
        m.set(27, Items.make(org.bukkit.Material.ARROW, Lang.t(p, "word.back")), e -> ty.menus.tablet(p));
        m.fill(org.bukkit.Material.GRAY_STAINED_GLASS_PANE);
        p.openInventory(m.getInventory());
    }

    // ---------------------------------------------------------------- the patrols

    /** A district came to life: its two police cars (boulevard and back street) and the road block before the bank's steps. */
    void district(int d) {
        for (Car c : cars) if (c.district == d) return;
        double x0 = d * Tycoon.DISTRICT;
        cars.add(new Car(d, 7.0, x0 - 220, x0 + 220, x0 - 60, false));
        cars.add(new Car(d, -101.0, x0 - 220, x0 + 220, x0 + 80, false));
        cars.add(new Car(d, 36.0, x0 + 26, x0 + 26, x0 + 26, true));
    }

    /** Somebody in this district is hunted (5 heat): the nearest such player on the street, or null. */
    private Player hunted(int d, double x) {
        Player best = null;
        for (Player p : ty.world.getPlayers()) {
            Tycoon.Profile o = ty.profiles.get(p.getUniqueId());
            if (o == null || o.heat < HUNT_HEAT || Tycoon.districtOf(p.getLocation()) != d || !ty.combat.fair(p) || ty.siteAt(p.getLocation()) != null) continue;
            if (best == null || Math.abs(p.getLocation().getX() - x) < Math.abs(best.getLocation().getX() - x)) best = p;
        }
        return best;
    }

    private boolean anyHunted(int d) {
        for (Player p : ty.world.getPlayers()) {
            Tycoon.Profile o = ty.profiles.get(p.getUniqueId());
            if (o != null && o.heat >= HUNT_HEAT && Tycoon.districtOf(p.getLocation()) == d) return true;
        }
        return false;
    }

    private boolean districtActive(int d) {
        for (Tycoon.Site s : ty.sites.values()) if (s.active && s.district == d) return true;
        return false;
    }

    /** May the police go after this player? Heat, an attack on them, or a big backpack of stolen money; out on the street. */
    private boolean suspect(Player p) {
        if (!ty.combat.fair(p)) return false;
        Tycoon.Profile o = ty.profiles.get(p.getUniqueId());
        if (o == null || ty.siteAt(p.getLocation()) != null) return false;
        return o.heat >= CHASE_HEAT || o.hot >= Math.max(500, ty.income(o) * 45) || aggro.getOrDefault(p.getUniqueId(), 0L) > System.currentTimeMillis();
    }

    /** From how far they see this player: further the hotter they are. */
    private double sight(Player p) {
        Tycoon.Profile o = ty.profiles.get(p.getUniqueId());
        return o == null || o.heat < WANTED_HEAT ? 18 : o.heat < HUNT_HEAT ? 24 : 45;
    }

    /** Inside some plot's fence (claimed or not)? */
    static boolean inPlot(double x, double z) {
        int d = (int) Math.floor((x + Tycoon.DISTRICT / 2.0) / Tycoon.DISTRICT);
        double lx = x - d * Tycoon.DISTRICT;
        for (int px : Tycoon.PX) for (int pz : Tycoon.PZ)
            if (lx >= px - 1 && lx < px + Tycoon.PLOT + 1 && z >= pz - 1 && z < pz + Tycoon.PLOT + 1) return true;
        return false;
    }

    private void tick() {
        long now = System.currentTimeMillis();
        ticks += 2;
        // the wanted signs follow their players
        for (Map.Entry<UUID, TextDisplay> e : signs.entrySet()) {
            Player p = Bukkit.getPlayer(e.getKey());
            if (p != null && e.getValue().isValid() && p.getWorld().equals(e.getValue().getWorld())) e.getValue().teleport(p.getLocation().add(0, 2.35, 0));
        }
        if (ticks % 100 == 0) for (int d = 0; d < ty.districts.size(); d++) district(d);
        for (Car c : cars) {
            boolean on = districtActive(c.district) && (!c.block || (c.model != null && ticks % 20 != 0 || anyHunted(c.district)));
            if (!on || (c.model == null && now < c.downUntil)) {
                if (!on && c.model != null) despawn(c);
                continue;
            }
            if (c.model == null) {
                c.hp = CAR_HP;
                c.chasing = null;
                c.z = c.lane;
                spawn(c);
            }
            if (c.cooldown > 0) c.cooldown -= 2;
            Player t = c.chasing == null ? null : Bukkit.getPlayer(c.chasing);
            if (t != null && (!ty.isTycoon(t.getWorld()) || !suspect(t) || t.getLocation().distanceSquared(here(c)) > Math.pow(sight(t) + 21, 2))) {
                t = null;
                c.chasing = null;
            }
            if (t == null && ticks % 10 == 0) t = look(c);
            if (c.block) {
                c.yaw = 90f;
                if (t != null && t.getLocation().distanceSquared(here(c)) < 14 * 14) tase(c, t);
            } else if (t != null) chase(c, t);
            else patrol(c);
            place(c);
        }
    }

    private Location here(Car c) {
        return new Location(ty.world, c.x, Tycoon.Y + 1, c.z);
    }

    private Player look(Car c) {
        Player best = null;
        double bd = Double.MAX_VALUE;
        long now = System.currentTimeMillis();
        for (Player p : ty.world.getPlayers()) {
            double d = p.getLocation().distanceSquared(here(c)), r = sight(p);
            if (d >= Math.min(bd, r * r)) continue;
            if (!suspect(p)) {
                Tycoon.Profile o = ty.profiles.get(p.getUniqueId());
                if (o != null && o.heat == 1 && ty.combat.fair(p) && ty.siteAt(p.getLocation()) == null && watched.getOrDefault(p.getUniqueId(), 0L) < now) {
                    watched.put(p.getUniqueId(), now + 60_000);
                    Lang.msg(p, "rf.police.watch");
                }
                continue;
            }
            best = p;
            bd = d;
        }
        if (best != null) {
            c.chasing = best.getUniqueId();
            best.showTitle(Title.title(Text.mm(Lang.t(best, "rf.police.chase.title")), Text.mm(Lang.t(best, "rf.police.chase.sub")),
                    Title.Times.times(Duration.ofMillis(100), Duration.ofSeconds(2), Duration.ofMillis(300))));
        }
        return best;
    }

    /** Up and down its street; back onto the lane after a chase. */
    private void patrol(Car c) {
        double step = PATROL_SPEED * 2;
        if (Math.abs(c.z - c.lane) > 0.1) {
            double dz = c.lane - c.z, nz = c.z + Math.signum(dz) * Math.min(Math.abs(dz), step);
            if (!inPlot(c.x, nz)) {
                c.z = nz;
                c.yaw = dz > 0 ? 0f : 180f;
                return;
            }
            // a factory in the way: along to the nearest alley first
            double x0 = c.district * Tycoon.DISTRICT, best = x0 - 0.5;
            for (double a : new double[]{-216.5, -108.5, -0.5, 107.5, 215.5}) if (Math.abs(x0 + a - c.x) < Math.abs(best - c.x)) best = x0 + a;
            double dx = best - c.x;
            c.x += Math.signum(dx) * Math.min(Math.abs(dx), step);
            c.yaw = dx > 0 ? -90f : 90f;
            return;
        }
        // backup: a hunted player in the district draws the cars along their streets
        if (ticks % 20 == 0) {
            Player h = hunted(c.district, c.x);
            if (h != null && Math.abs(h.getLocation().getX() - c.x) > 10) c.dir = h.getLocation().getX() > c.x ? 1 : -1;
        }
        c.x += c.dir * step;
        if (c.x > c.x1) c.dir = -1;
        if (c.x < c.x0) c.dir = 1;
        c.yaw = c.dir > 0 ? -90f : 90f;
    }

    private void chase(Car c, Player t) {
        Location tl = t.getLocation();
        double dx = tl.getX() - c.x, dz = tl.getZ() - c.z, d = Math.hypot(dx, dz);
        if (d > 5) {
            double step = Math.min(d - 5, CHASE_SPEED * 2);
            double nx = c.x + dx / d * step, nz = c.z + dz / d * step;
            // the police stay out of the factories
            if (!inPlot(nx, nz)) {
                c.x = nx;
                c.z = nz;
            }
        }
        if (d > 0.1) c.yaw = (float) Math.toDegrees(Math.atan2(-dx, dz));
        if (ticks % 10 == 0) ty.world.playSound(here(c), Sound.BLOCK_NOTE_BLOCK_BELL, 1.2f, ticks % 20 == 0 ? 1.4f : 1.0f);
        if (d <= 12) tase(c, t);
    }

    private void tase(Car c, Player t) {
        if (c.cooldown > 0) return;
        c.cooldown = 24;
        Location from = here(c).add(0, 1.6, 0);
        Vector dir = t.getLocation().add(0, 1, 0).toVector().subtract(from.toVector());
        double len = dir.length();
        dir.normalize();
        for (double s = 0.5; s < len; s += 0.4)
            ty.world.spawnParticle(Particle.DUST, from.clone().add(dir.clone().multiply(s)), 1, 0, 0, 0, 0, new Particle.DustOptions(Color.fromRGB(0x60A0FF), 0.6f));
        ty.world.spawnParticle(Particle.ELECTRIC_SPARK, t.getLocation().add(0, 1, 0), 12, 0.3, 0.5, 0.3, 0.1);
        Sfx.at(from, Sfx.F_ZAP, 0.9f, 1.5f);
        tased.put(t.getUniqueId(), System.currentTimeMillis());
        t.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, 30, 1, true, false));
        ty.combat.hurt(t, 4);
        t.sendActionBar(Text.mm(Lang.t(t, "rf.police.tased")));
    }

    private void spawn(Car c) {
        Location at = here(c);
        c.model = ty.world.spawn(at.clone().add(0, 1.0, 0), ItemDisplay.class, d -> {
            d.setItemStack(ty.modelItem("rf_car_police"));
            d.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.NONE);
            d.setPersistent(false);
            d.addScoreboardTag(Tycoon.TAG);
            d.setBrightness(new Display.Brightness(15, 15));
            d.setTeleportDuration(2);
            d.setTransformation(new org.bukkit.util.Transformation(new org.joml.Vector3f(), new org.joml.AxisAngle4f(),
                    new org.joml.Vector3f(2.0f, 2.0f, 2.0f), new org.joml.AxisAngle4f()));
        });
        c.hit = ty.world.spawn(at, Interaction.class, i -> {
            i.setInteractionWidth(2.4f);
            i.setInteractionHeight(1.8f);
            i.setResponsive(true);
            i.setPersistent(false);
            i.addScoreboardTag(Tycoon.TAG);
            i.addScoreboardTag("rf_police_hit");
            i.addScoreboardTag("rf_thing");
        });
        c.bar = ty.sign(at.clone().add(0, 3, 0), 0.7f, Lang.t(Lang.Language.CS, "rf.police.label") + " / " + Lang.t(Lang.Language.EN, "rf.police.label"), 0, null);
    }

    private void place(Car c) {
        Location l = here(c);
        c.model.teleport(new Location(ty.world, c.x, Tycoon.Y + 1 + 1.0, c.z, c.yaw + 180f, 0));
        c.hit.teleport(l);
        c.bar.teleport(l.clone().add(0, 3, 0));
    }

    private void despawn(Car c) {
        for (Entity e : new Entity[]{c.model, c.hit, c.bar}) if (e != null) e.remove();
        c.model = null;
        c.hit = null;
        c.bar = null;
    }

    /** Shooting or hitting a police car: it breaks down for a minute - and the shooter gets hotter. */
    boolean hit(Player p, Entity en, double damage) {
        if (!en.getScoreboardTags().contains("rf_police_hit")) return false;
        for (Car c : cars) {
            if (c.hit == null || !c.hit.getUniqueId().equals(en.getUniqueId())) continue;
            if (ty.logistics.protectedNow(p)) {
                p.sendActionBar(Text.mm(Lang.t(p, "rf.protect.noattack")));
                return true;
            }
            c.hp -= (int) Math.ceil(damage);
            c.chasing = p.getUniqueId();
            aggro.put(p.getUniqueId(), System.currentTimeMillis() + 20_000);
            ty.combat.fought(p);
            ty.world.spawnParticle(Particle.CRIT, c.model.getLocation(), 8, 0.6, 0.4, 0.6, 0.1);
            ty.world.playSound(c.model.getLocation(), Sound.ENTITY_IRON_GOLEM_HURT, 0.6f, 1.2f);
            int bars = (int) Math.ceil(8.0 * c.hp / CAR_HP);
            c.bar.text(Text.mm(Lang.t(p, "rf.police.label") + "\n<red>" + "■".repeat(Math.max(0, bars)) + "<dark_gray>" + "■".repeat(8 - Math.max(0, bars))));
            if (c.hp > 0) return true;
            Location at = c.model.getLocation();
            ty.world.spawnParticle(Particle.EXPLOSION_EMITTER, at, 1, 0, 0, 0, 0);
            ty.world.playSound(at, Sound.ENTITY_GENERIC_EXPLODE, 1.5f, 0.9f);
            despawn(c);
            c.downUntil = System.currentTimeMillis() + 60_000;
            Lang.msg(p, "rf.police.wrecked");
            crime(p, 0);
            return true;
        }
        return true;
    }
}
