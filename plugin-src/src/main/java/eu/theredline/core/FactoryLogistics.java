package eu.theredline.core;

import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Interaction;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.util.Transformation;
import org.joml.AxisAngle4f;
import org.joml.Vector3f;

import java.time.Duration;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Where Redline Factory's money goes: the vault's money is not yours until it is in the bank on the plaza.
 * <ul>
 *   <li>The truck (if bought and switched on) drives into the hall, loads the vault, drives out of the gate and
 *       along the streets to the bank, unloads - only then is the money on your account. On the way anyone can
 *       shoot or hit it to pieces (80 HP): the money falls out in a bag.</li>
 *   <li>Without it (or switched off in the tablet) the gold pad puts the vault in your backpack and you carry it
 *       to the bank's pad yourself. Die on the way and your backpack drops as a bag.</li>
 *   <li>Bags (from trucks and players) lie for 5 minutes: whoever clicks one carries it - to their own bank.</li>
 *   <li>The first 15 minutes of play nobody can hurt or rob you (and you can't hurt or rob anyone).</li>
 *   <li>Upgrades: armour plates (160 HP, then 260 HP and a quarter less damage), an escort car that drives
 *       behind the truck and shoots whoever attacks it, and the route: the main street, the back streets
 *       (longer, but away from where ambushers wait) or a random one each trip.</li>
 * </ul>
 */
final class FactoryLogistics implements Listener {
    /** The bank on the plaza (district-relative): the building, the pad players deposit on, where the truck unloads. */
    static final int[] BANK = {FactoryBank.X1, FactoryBank.Z1, FactoryBank.X2, FactoryBank.Z2}, BANK_PAD = {25, 21};
    static final double[] BANK_DOCK = {26.0, 6.5};
    static final int TRUCK_HP = 80, PROTECTION = 15 * 60;
    private static final double SPEED = 0.45;

    private final Tycoon ty;
    private final Map<String, Truck> trucks = new HashMap<>();
    private final List<Bag> bags = new ArrayList<>();
    private final Map<UUID, Long> lastBar = new HashMap<>();

    enum State { PARKED, TO_VAULT, LOADING, TO_BANK, UNLOADING, BACK, WRECKED }

    private static final class Truck {
        final Tycoon.Site site;
        ItemDisplay model;
        Interaction hit;
        TextDisplay label;
        State state = State.PARKED;
        List<double[]> path = new ArrayList<>();
        int node;
        double x, z, load;
        int wait = 300, hp = TRUCK_HP;
        float yaw = 180f;
        /** The escort car: its model, where the truck has been (it follows 12 steps behind), its gun's cooldown. */
        ItemDisplay escort;
        final ArrayDeque<double[]> trail = new ArrayDeque<>();
        int escortCooldown;
        UUID attacker;
        long attackedAt;
        boolean backWay;

        Truck(Tycoon.Site site) {
            this.site = site;
        }
    }

    private static final class Bag {
        Location at;
        double amount;
        UUID from;
        ItemDisplay model;
        Interaction hit;
        TextDisplay label;
        long until;
    }

    FactoryLogistics(Tycoon ty) {
        this.ty = ty;
    }

    /** What this player's truck is carrying right now (saved as if it were still in the vault). */
    double onTheWay(UUID owner) {
        for (Truck t : trucks.values()) if (t.site.owner.id.equals(owner)) return t.load;
        return 0;
    }

    /** Nobody is left in the district: bags still lying there go back to the vaults they came from. */
    void sleep(int district) {
        for (Bag b : new ArrayList<>(bags)) if (Tycoon.districtOf(b.at) == district) giveBack(b);
    }

    private void giveBack(Bag b) {
        Tycoon.Profile o = b.from == null ? null : ty.profiles.get(b.from);
        if (o != null) o.vault += b.amount;
        ty.dirty();
        remove(b);
    }

    void start() {
        Bukkit.getScheduler().runTaskTimer(ty.plugin, this::tick, 1L, 2L);
        Bukkit.getScheduler().runTaskTimer(ty.plugin, this::second, 20L, 20L);
    }

    // ---------------------------------------------------------------- protection

    boolean protectedNow(Player p) {
        Tycoon.Profile o = ty.profiles.get(p.getUniqueId());
        return o != null && o.protect > 0;
    }

    // ---------------------------------------------------------------- the backpack and the bank

    /** The gold pad: the vault goes into your backpack. */
    void collect(Player p, Tycoon.Site s) {
        Tycoon.Profile o = s.owner;
        if (o.vault < 1) return;
        double got = o.vault;
        o.carried += got;
        o.vault = 0;
        ty.dirty();
        p.playSound(p.getLocation(), Sound.ITEM_BUNDLE_INSERT, 1f, 0.9f);
        Sfx.play(p, Sfx.COIN, 0.7f, 1.4f);
        p.showTitle(Title.title(Text.mm(Lang.t(p, "rf.bag.title", Tycoon.money(o.carried))), Text.mm(Lang.t(p, "rf.bag.sub")),
                Title.Times.times(Duration.ofMillis(100), Duration.ofSeconds(2), Duration.ofMillis(300))));
    }

    boolean onBankPad(Location l) {
        int d = Tycoon.districtOf(l);
        int x = l.getBlockX() - d * Tycoon.DISTRICT, z = l.getBlockZ();
        return l.getBlockY() == Tycoon.Y + FactoryBank.FLOOR + 1 && x >= BANK_PAD[0] && x <= BANK_PAD[0] + 1 && z >= BANK_PAD[1] && z <= BANK_PAD[1] + 1;
    }

    void deposit(Player p) {
        Tycoon.Profile o = ty.profile(p.getUniqueId());
        if (o.carried < 1) return;
        // a stock boom in town: deposits count 1.5 times
        double amount = o.carried * (ty.events.boom(Tycoon.districtOf(p.getLocation())) ? 1.5 : 1);
        o.carried = 0;
        o.hot = 0;
        o.hotFrom = null;
        o.cash += amount;
        o.add("deposits", 1);
        ty.dirty();
        ty.menus.progress(o, "collect", amount);
        Sfx.play(p, Sfx.TYCOON_CASH);
        Sfx.play(p, Sfx.BANK, 0.8f, 1f);
        p.showTitle(Title.title(Text.mm(Lang.t(p, "rf.bank.title")), Text.mm(Lang.t(p, "rf.bank.sub", Tycoon.money(amount), Tycoon.money(o.cash))),
                Title.Times.times(Duration.ofMillis(100), Duration.ofSeconds(2), Duration.ofMillis(300))));
        ty.world.spawnParticle(Particle.WAX_ON, p.getLocation().add(0, 1, 0), 25, .5, .7, .5, 0);
    }

    /** The cash machine's fee (none for newcomers), so the trip to the bank and the truck stay worth it. */
    static final double ATM_FEE = 0.10;

    /** The cash machine by your own gate: the money in the backpack goes on the account - except what was stolen. */
    void atm(Player p) {
        Tycoon.Profile o = ty.profile(p.getUniqueId());
        double own = o.carried - Math.min(o.hot, o.carried);
        if (own < 1) {
            if (o.carried >= 1) {
                p.sendActionBar(Text.mm(Lang.t(p, "rf.atm.hot")));
                Sfx.play(p, Sfx.ERROR, 0.5f, 1f);
            } else p.sendActionBar(Text.mm(Lang.t(p, "rf.atm.empty")));
            return;
        }
        double fee = o.protect > 0 ? 0 : own * ATM_FEE, amount = own - fee;
        o.carried -= own;
        if (o.carried < 1) o.carried = 0;
        o.cash += amount;
        ty.dirty();
        ty.menus.progress(o, "collect", amount);
        Sfx.play(p, Sfx.TYCOON_CASH);
        p.showTitle(Title.title(Text.mm(Lang.t(p, "rf.bank.title")), Text.mm(fee > 0 ? Lang.t(p, "rf.atm.sub", Tycoon.money(amount), Tycoon.money(fee))
                : Lang.t(p, "rf.bank.sub", Tycoon.money(amount), Tycoon.money(o.cash))),
                Title.Times.times(Duration.ofMillis(100), Duration.ofSeconds(2), Duration.ofMillis(300))));
        ty.world.spawnParticle(Particle.WAX_ON, p.getLocation().add(0, 1, 0), 18, .4, .6, .4, 0);
    }

    @EventHandler
    public void onMove(PlayerMoveEvent e) {
        if (!e.hasChangedBlock() || !ty.isTycoon(e.getTo().getWorld()) || ty.tutorial.playing(e.getPlayer())) return;
        if (onBankPad(e.getTo())) deposit(e.getPlayer());
    }

    /** Dying with money in the backpack drops it as a bag. */
    @EventHandler
    public void onDeath(PlayerDeathEvent e) {
        Player p = e.getPlayer();
        if (!ty.isTycoon(p.getWorld())) return;
        Tycoon.Profile o = ty.profiles.get(p.getUniqueId());
        if (o == null || o.carried < 1) return;
        drop(p.getLocation(), o.carried, p.getUniqueId());
        Lang.msg(p, "rf.bag.lost", Tycoon.money(o.carried));
        o.carried = 0;
        o.hot = 0;
        o.hotFrom = null;
        ty.dirty();
    }

    // ---------------------------------------------------------------- bags

    void drop(Location at, double amount, UUID from) {
        Bag b = new Bag();
        b.at = at.clone();
        b.at.setY(Math.floor(at.getY()));
        b.amount = amount;
        b.from = from;
        b.until = System.currentTimeMillis() + 5 * 60_000;
        b.model = ty.world.spawn(b.at.clone().add(0, 0.6, 0), ItemDisplay.class, d -> {
            d.setItemStack(ty.modelItem("rf_cash"));
            d.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.NONE);
            d.setPersistent(false);
            d.addScoreboardTag(Tycoon.TAG);
            d.setGlowing(true);
            d.setGlowColorOverride(Color.fromRGB(0xFFD24A));
            d.setBrightness(new Display.Brightness(15, 15));
            d.setTransformation(new Transformation(new Vector3f(), new AxisAngle4f(), new Vector3f(1.3f, 1.3f, 1.3f), new AxisAngle4f()));
        });
        b.hit = ty.world.spawn(b.at, Interaction.class, i -> {
            i.setInteractionWidth(1.4f);
            i.setInteractionHeight(1.4f);
            i.setResponsive(true);
            i.setPersistent(false);
            i.addScoreboardTag(Tycoon.TAG);
            i.addScoreboardTag("rf_bag");
        });
        b.label = ty.sign(b.at.clone().add(0, 1.9, 0), 1f, Lang.t(Lang.Language.CS, "rf.bag.label", Tycoon.money(amount)) + "\n<gray>" + Lang.t(Lang.Language.EN, "rf.bag.label", Tycoon.money(amount)), 0, null);
        bags.add(b);
        ty.world.spawnParticle(Particle.WAX_ON, b.at.clone().add(0, 1, 0), 30, .6, .5, .6, 0);
        ty.world.playSound(b.at, Sound.ITEM_BUNDLE_DROP_CONTENTS, 1f, 0.8f);
    }

    /** A rebirth: this player's dropped bags no longer go back into their (new, empty) vault. */
    void forget(UUID owner) {
        for (Bag b : bags) if (owner.equals(b.from)) b.from = null;
    }

    /** The pet drone picks up a bag near its player: true when it got one. */
    boolean pickNear(Player p, Location at, double radius) {
        for (Bag b : new ArrayList<>(bags)) {
            if (!b.at.getWorld().equals(at.getWorld()) || b.at.distanceSquared(p.getLocation()) > radius * radius) continue;
            claim(p, b);
            return true;
        }
        return false;
    }

    /** Clicking a bag: it is yours to carry. */
    boolean clicked(Player p, Entity en) {
        if (!en.getScoreboardTags().contains("rf_bag")) return false;
        for (Bag b : new ArrayList<>(bags)) {
            if (b.hit == null || !b.hit.getUniqueId().equals(en.getUniqueId())) continue;
            if (ty.tutorial.playing(p)) return true;
            claim(p, b);
            return true;
        }
        return true;
    }

    private void claim(Player p, Bag b) {
        {
            Tycoon.Profile o = ty.profile(p.getUniqueId());
            o.carried += b.amount;
            if (b.from != null && !ty.gangs.ally(b.from, p.getUniqueId())) {
                o.hot += b.amount;
                o.hotFrom = b.from;
            }
            ty.dirty();
            remove(b);
            p.playSound(p.getLocation(), Sound.ITEM_BUNDLE_INSERT, 1f, 0.8f);
            p.showTitle(Title.title(Text.mm(Lang.t(p, "rf.bag.title", Tycoon.money(o.carried))), Text.mm(Lang.t(p, "rf.bag.claimed")),
                    Title.Times.times(Duration.ofMillis(100), Duration.ofSeconds(2), Duration.ofMillis(300))));
            Player from = b.from == null ? null : Bukkit.getPlayer(b.from);
            if (from != null && !from.equals(p)) Lang.msg(from, "rf.bag.taken", Disguise.shown(p), Tycoon.money(b.amount));
        }
    }

    private void remove(Bag b) {
        bags.remove(b);
        if (b.model != null) b.model.remove();
        if (b.hit != null) b.hit.remove();
        if (b.label != null) b.label.remove();
    }

    // ---------------------------------------------------------------- the truck

    void spawnTruck(Tycoon.Site s) {
        despawnTruck(s);
        Truck t = new Truck(s);
        t.x = 56.5;
        t.z = 81.0;
        t.model = ty.model(s, s.has("armor1") ? "rf_truck_armored" : "rf_truck", t.x, Tycoon.Y + 1, t.z, 180f, 2.4f);
        t.model.setTeleportDuration(2);
        if (s.has("escort")) {
            t.escort = ty.model(s, "rf_car_escort", 50.5, Tycoon.Y + 1, 80.5, 180f, 1.9f);
            t.escort.setTeleportDuration(2);
        }
        trucks.put(s.tag(), t);
    }

    void despawnTruck(Tycoon.Site s) {
        Truck t = trucks.remove(s.tag());
        if (t == null) return;
        // money on the way goes back into the vault
        if (t.load > 0) s.owner.vault += t.load;
        if (t.model != null) t.model.remove();
        if (t.escort != null) t.escort.remove();
        if (t.hit != null) t.hit.remove();
        if (t.label != null) t.label.remove();
    }

    static int maxHp(Tycoon.Site s) {
        return s.has("armor2") ? 260 : s.has("armor1") ? 160 : TRUCK_HP;
    }

    /** Plot-local points to the world (x, z). */
    private double[] w(Tycoon.Site s, double x, double z) {
        return new double[]{s.ox() + x, s.oz() + z};
    }

    /** From the bay into the hall to the vault. */
    private List<double[]> toVault(Tycoon.Site s) {
        return List.of(w(s, 56.5, 81), w(s, 47.5, 81), w(s, 47.5, 62), w(s, 47.5, 55), w(s, 72, 51));
    }

    /** The back streets: the outer alley between the plots and the back street, instead of the shortest way. */
    private boolean backStreets(Truck t) {
        int r = t.site.owner.route;
        return r == 2 || r == 0 && t.backWay;
    }

    /** From the vault out of the gate and along the streets to the bank's dock. */
    private List<double[]> toBank(Truck t) {
        Tycoon.Site s = t.site;
        double x0 = s.district * Tycoon.DISTRICT;
        List<double[]> l = new ArrayList<>(List.of(w(s, 72, 51), w(s, 47.5, 55), w(s, 47.5, 62), w(s, 47.5, Tycoon.PLOT + 1.5)));
        double alley = s.ox() - x0 < 0 ? s.ox() - 6.5 : s.ox() + Tycoon.PLOT + 5.5;
        if (backStreets(t)) {
            if (s.index < 4) {
                // out onto the boulevard, up the outer alley, along the back street, down the middle alley
                l.add(new double[]{s.ox() + 47.5, 5.0});
                l.add(new double[]{alley, 5.0});
                l.add(new double[]{alley, -103.0});
                l.add(new double[]{x0 - 0.5, -103.0});
                l.add(new double[]{x0 - 0.5, 5.0});
            } else {
                // along the back street to the outer alley and down it to the boulevard
                l.add(new double[]{s.ox() + 47.5, -103.0});
                l.add(new double[]{alley, -103.0});
                l.add(new double[]{alley, 5.0});
            }
        } else if (s.index < 4) {
            l.add(new double[]{s.ox() + 47.5, 5.0});
        } else {
            l.add(new double[]{s.ox() + 47.5, -103.0});
            l.add(new double[]{x0 - 0.5, -103.0});
            l.add(new double[]{x0 - 0.5, 5.0});
        }
        l.add(new double[]{x0 + BANK_DOCK[0], 5.0});
        l.add(new double[]{x0 + BANK_DOCK[0], BANK_DOCK[1] + 2});
        return l;
    }

    private List<double[]> back(Truck t) {
        Tycoon.Site s = t.site;
        List<double[]> l = new ArrayList<>(toBank(t));
        java.util.Collections.reverse(l);
        l.remove(l.size() - 1);
        l.addAll(List.of(w(s, 47.5, 62), w(s, 47.5, 81), w(s, 56.5, 81)));
        return l;
    }

    boolean truckOn(Tycoon.Site s) {
        return s.has("truck") && !s.owner.truckOff;
    }

    /** Every 2 ticks: trucks drive their routes. */
    private void tick() {
        for (Truck t : new ArrayList<>(trucks.values())) {
            Tycoon.Site s = t.site;
            if (!s.active || t.model == null || !t.model.isValid()) continue;
            switch (t.state) {
                case PARKED -> {
                    if ((t.wait -= 2) > 0 || !truckOn(s) || ty.events.strike(s.district) || s.owner.vault < Math.max(1, ty.income(s.owner) * 10)) break;
                    go(t, State.TO_VAULT, toVault(s));
                }
                case LOADING -> {
                    if ((t.wait -= 2) == 30) {
                        t.load = s.owner.vault;
                        s.owner.vault = 0;
                        ty.dirty();
                        ty.world.playSound(t.model.getLocation(), Sound.ITEM_BUNDLE_INSERT, 1f, 0.7f);
                    }
                    if (t.wait <= 0) {
                        if (t.load < 1) go(t, State.BACK, List.of(w(s, 72, 51), w(s, 47.5, 55), w(s, 47.5, 62), w(s, 47.5, 81), w(s, 56.5, 81)));
                        else {
                            t.backWay = ty.rnd.nextBoolean();
                            go(t, State.TO_BANK, toBank(t));
                            spawnHitbox(t);
                            Player o = Bukkit.getPlayer(s.owner.id);
                            if (o != null) Lang.msg(o, "rf.truck.out", Tycoon.money(t.load));
                        }
                    }
                }
                case UNLOADING -> {
                    if ((t.wait -= 2) > 0) break;
                    Player o = Bukkit.getPlayer(s.owner.id);
                    if (ty.events.boom(s.district)) t.load *= 1.5;
                    s.owner.cash += t.load;
                    s.owner.add("deposits", 1);
                    ty.menus.progress(s.owner, "collect", t.load);
                    if (o != null) {
                        o.sendActionBar(Text.mm(Lang.t(o, "rf.truck", Tycoon.money(t.load), Tycoon.money(s.owner.cash))));
                        Sfx.play(o, Sfx.COIN, 0.5f, 1.5f);
                    }
                    t.load = 0;
                    ty.dirty();
                    removeHitbox(t);
                    go(t, State.BACK, back(t));
                }
                case WRECKED -> {
                    if ((t.wait -= 2) > 0) break;
                    t.state = State.PARKED;
                    t.wait = 200;
                    t.x = 56.5;
                    t.z = 81;
                    t.yaw = 180f;
                    t.model.teleport(new Location(ty.world, s.ox() + t.x, Tycoon.Y + 1 + 1.2, s.oz() + t.z, t.yaw + 180f, 0));
                    t.model.setViewRange(1f);
                    t.trail.clear();
                    if (t.escort != null) {
                        t.escort.teleport(new Location(ty.world, s.ox() + 50.5, Tycoon.Y + 1 + 0.95, s.oz() + 80.5, 0f, 0));
                        t.escort.setViewRange(1f);
                    }
                }
                default -> drive(t);
            }
            escort(t);
        }
    }

    /** The escort car follows the truck a few car lengths behind and shoots whoever attacked it lately. */
    private void escort(Truck t) {
        if (t.escort == null || !t.escort.isValid() || t.state == State.WRECKED) return;
        boolean moving = t.state == State.TO_VAULT || t.state == State.TO_BANK || t.state == State.BACK;
        if (moving) {
            t.trail.addLast(new double[]{t.x, t.z, t.yaw});
            if (t.trail.size() > 12) {
                double[] at = t.trail.pollFirst();
                t.escort.teleport(new Location(ty.world, at[0], Tycoon.Y + 1 + 0.95, at[1], (float) at[2] + 180f, 0));
            }
        }
        if (t.escortCooldown > 0) t.escortCooldown -= 2;
        if (t.attacker == null || System.currentTimeMillis() - t.attackedAt > 8000 || t.escortCooldown > 0) return;
        Player a = Bukkit.getPlayer(t.attacker);
        Location from = t.escort.getLocation().add(0, 1.2, 0);
        if (a == null || !ty.isTycoon(a.getWorld()) || a.isDead() || a.getGameMode() == GameMode.SPECTATOR || protectedNow(a)
                || a.getLocation().distanceSquared(from) > 24 * 24) return;
        t.escortCooldown = 20;
        org.bukkit.util.Vector dir = a.getLocation().add(0, 1.1, 0).toVector().subtract(from.toVector());
        double len = dir.length();
        dir.normalize();
        for (double d = 0.5; d < len; d += 0.5)
            ty.world.spawnParticle(Particle.DUST, from.clone().add(dir.clone().multiply(d)), 1, 0, 0, 0, 0, new Particle.DustOptions(Color.fromRGB(0xFFD27A), 0.6f));
        Sfx.at(from, Sfx.GUN_PISTOL, 1f, 0.8f);
        ty.combat.hurt(a, 3);
        a.sendActionBar(Text.mm(Lang.t(a, "rf.truck.escort.shot")));
    }

    private void go(Truck t, State st, List<double[]> path) {
        t.state = st;
        t.path = path;
        t.node = 1;
        t.x = path.get(0)[0];
        t.z = path.get(0)[1];
    }

    private void drive(Truck t) {
        if (t.node >= t.path.size()) {
            arrive(t);
            return;
        }
        double[] to = t.path.get(t.node);
        double dx = to[0] - t.x, dz = to[1] - t.z, d = Math.hypot(dx, dz);
        double step = SPEED * 2;
        if (d <= step) {
            t.x = to[0];
            t.z = to[1];
            t.node++;
        } else {
            t.x += dx / d * step;
            t.z += dz / d * step;
        }
        // the nose comes round over a few steps instead of snapping at every corner
        if (d > 0.01) {
            float want = (float) Math.toDegrees(Math.atan2(-dx, dz)), turn = ((want - t.yaw) % 360 + 540) % 360 - 180;
            t.yaw += Math.max(-14f, Math.min(14f, turn));
        }
        Location l = new Location(ty.world, t.x, Tycoon.Y + 1 + 1.2, t.z, t.yaw + 180f, 0);
        t.model.teleport(l);
        if (t.hit != null) {
            t.hit.teleport(new Location(ty.world, t.x, Tycoon.Y + 1, t.z));
            if (t.label != null) t.label.teleport(new Location(ty.world, t.x, Tycoon.Y + 4.2, t.z));
        }
        // a low engine rumble for whoever is near (short pulses, not the minecart's loop)
        if (ty.tickNo % 16 == 0) ty.world.playSound(l, Sound.BLOCK_NOTE_BLOCK_BASEDRUM, 0.06f, 0.5f);
    }

    private void arrive(Truck t) {
        switch (t.state) {
            case TO_VAULT -> {
                t.state = State.LOADING;
                t.wait = 60;
            }
            case TO_BANK -> {
                t.state = State.UNLOADING;
                t.wait = 40;
                ty.world.playSound(t.model.getLocation(), Sound.BLOCK_IRON_DOOR_OPEN, 1f, 1f);
            }
            default -> {
                t.state = State.PARKED;
                t.wait = 300;
            }
        }
    }

    private void spawnHitbox(Truck t) {
        t.hp = maxHp(t.site);
        t.hit = ty.world.spawn(t.model.getLocation(), Interaction.class, i -> {
            i.setInteractionWidth(2.6f);
            i.setInteractionHeight(2.6f);
            i.setResponsive(true);
            i.setPersistent(false);
            i.addScoreboardTag(Tycoon.TAG);
            i.addScoreboardTag("rf_truck_hit");
            i.addScoreboardTag(t.site.tag());
        });
        t.label = ty.sign(t.model.getLocation().add(0, 3, 0), 0.9f, label(t), 0, null);
    }

    private String label(Truck t) {
        int bars = (int) Math.ceil(10.0 * t.hp / maxHp(t.site));
        return "<gold>" + Tycoon.money(t.load) + "\n<red>" + "■".repeat(Math.max(0, bars)) + "<dark_gray>" + "■".repeat(10 - Math.max(0, bars));
    }

    private void removeHitbox(Truck t) {
        if (t.hit != null) t.hit.remove();
        if (t.label != null) t.label.remove();
        t.hit = null;
        t.label = null;
    }

    /** Hitting a truck on its way to the bank (not your own; no one under protection). */
    boolean hitTruck(Player p, Entity en, double damage) {
        if (!en.getScoreboardTags().contains("rf_truck_hit")) return false;
        for (Truck t : trucks.values()) {
            if (t.hit == null || !t.hit.getUniqueId().equals(en.getUniqueId())) continue;
            if (ty.gangs.ally(t.site.owner.id, p.getUniqueId())) return true;
            if (protectedNow(p)) {
                p.sendActionBar(Text.mm(Lang.t(p, "rf.protect.noattack")));
                return true;
            }
            int before = t.hp;
            t.hp -= (int) Math.ceil(damage * (t.site.has("armor2") ? 0.75 : 1));
            t.attacker = p.getUniqueId();
            t.attackedAt = System.currentTimeMillis();
            ty.world.spawnParticle(Particle.CRIT, t.model.getLocation(), 8, 0.6, 0.6, 0.6, 0.1);
            ty.world.playSound(t.model.getLocation(), Sound.ENTITY_IRON_GOLEM_HURT, 0.6f, 1.4f);
            Player o = Bukkit.getPlayer(t.site.owner.id);
            if (o != null && before == maxHp(t.site)) Lang.msg(o, "rf.truck.attack", Disguise.shown(p));
            if (t.label != null) t.label.text(Text.mm(label(t)));
            if (t.hp <= 0) wreck(t, p);
            return true;
        }
        return true;
    }

    private void wreck(Truck t, Player by) {
        Location at = t.model.getLocation();
        ty.world.spawnParticle(Particle.EXPLOSION_EMITTER, at, 1, 0, 0, 0, 0);
        ty.world.spawnParticle(Particle.LARGE_SMOKE, at, 30, 1, 1, 1, 0.05);
        ty.world.playSound(at, Sound.ENTITY_GENERIC_EXPLODE, 2f, 0.8f);
        drop(at.clone().add(0, -1.2, 0), t.load, t.site.owner.id);
        Player o = Bukkit.getPlayer(t.site.owner.id);
        if (o != null) {
            o.showTitle(Title.title(Text.mm(Lang.t(o, "rf.truck.wrecked.title")), Text.mm(Lang.t(o, "rf.truck.wrecked.sub", Disguise.shown(by), Tycoon.money(t.load))),
                    Title.Times.times(Duration.ofMillis(100), Duration.ofSeconds(3), Duration.ofMillis(300))));
        }
        Lang.msg(by, "rf.truck.wrecked.by", Tycoon.money(t.load));
        ty.police.crime(by, t.load);
        t.load = 0;
        t.attacker = null;
        if (t.escort != null) t.escort.setViewRange(0f);
        removeHitbox(t);
        t.state = State.WRECKED;
        t.wait = 1200;
        t.model.setViewRange(0f);
    }

    /** The tablet's truck menu: on / off, the route, what armour and escort it has. */
    void menu(Player p) {
        Tycoon.Profile o = ty.profile(p.getUniqueId());
        Tycoon.Site s = ty.sites.get(p.getUniqueId());
        Menu m = Menu.paint(p, PackArt.Theme.TYCOON, 3, Lang.t(p, "rf.truck.menu"));
        m.set(10, PackIcons.model(Items.make(Material.PAPER, Lang.t(p, o.truckOff ? "rf.tab.truck.off" : "rf.tab.truck.on"), Lang.lines(p, "rf.tab.truck.lore")),
                o.bought.contains("armor1") ? "rf_truck_armored" : "rf_truck"), e -> {
            o.truckOff = !o.truckOff;
            ty.dirty();
            Sfx.play(p, Sfx.CLICK, 0.6f, 1f);
            menu(p);
        });
        for (int r = 0; r < 3; r++) {
            int route = r;
            ItemStack it = Items.make(r == 0 ? Material.COMPASS : r == 1 ? Material.RAIL : Material.MAP, Lang.t(p, "rf.truck.route." + r),
                    List.of(Lang.t(p, "rf.truck.route." + r + ".lore"), "", Lang.t(p, o.route == r ? "rf.cu.chosen" : "rf.cu.pick")));
            if (o.route == r) Items.glow(it);
            String[][] names = {{"NÁHODNÁ|TRASA", "RANDOM|ROUTE"}, {"HLAVNÍ|ULICE", "MAIN|STREET"}, {"ZADNÍ|ULICE", "BACK|STREET"}};
            m.label(12 + r, names[r][0], names[r][1]);
            m.set(12 + r, it, e -> {
                o.route = route;
                ty.dirty();
                Sfx.play(p, Sfx.CLICK, 0.6f, 1.2f);
                menu(p);
            });
        }
        int hp = s == null ? TRUCK_HP : maxHp(s);
        m.set(16, PackIcons.model(Items.make(Material.PAPER, Lang.t(p, "rf.truck.info"), Lang.lines(p, "rf.truck.info.lore", hp,
                Lang.t(p, o.bought.contains("armor2") ? "rf.truck.armor.2" : o.bought.contains("armor1") ? "rf.truck.armor.1" : "rf.truck.armor.0"),
                Lang.t(p, o.bought.contains("escort") ? "rf.truck.escort.yes" : "rf.truck.escort.no"))), "rf_car_escort"), e -> {});
        m.set(18, Items.make(Material.ARROW, Lang.t(p, "word.back")), e -> ty.menus.tablet(p));
        m.fill(Material.GRAY_STAINED_GLASS_PANE);
        p.openInventory(m.getInventory());
    }

    // ---------------------------------------------------------------- every second

    private void second() {
        long now = System.currentTimeMillis();
        for (Bag b : new ArrayList<>(bags)) {
            if (now < b.until) {
                ty.world.spawnParticle(Particle.WAX_ON, b.at.clone().add(0, 1, 0), 2, .3, .3, .3, 0);
                continue;
            }
            // nobody took it: back into the owner's vault
            giveBack(b);
        }
        for (Player p : ty.world.getPlayers()) {
            Tycoon.Profile o = ty.profiles.get(p.getUniqueId());
            if (o == null || ty.tutorial.playing(p)) continue;
            if (o.protect > 0) {
                o.protect--;
                if (o.protect == 0) {
                    p.showTitle(Title.title(Text.mm(Lang.t(p, "rf.protect.end.title")), Text.mm(Lang.t(p, "rf.protect.end.sub")),
                            Title.Times.times(Duration.ofMillis(200), Duration.ofSeconds(3), Duration.ofMillis(500))));
                    p.playSound(p.getLocation(), Sound.BLOCK_BELL_USE, 1f, 0.8f);
                }
            }
            if (o.carried >= 1 && now - lastBar.getOrDefault(p.getUniqueId(), 0L) > 2500) {
                lastBar.put(p.getUniqueId(), now);
                p.sendActionBar(Text.mm(Lang.t(p, "rf.bag.bar", Tycoon.money(o.carried))));
            }
        }
    }

    List<String> board(Player p, Tycoon.Profile o) {
        List<String> l = new ArrayList<>();
        if (o.carried >= 1) l.add(Lang.t(p, "rf.sb.carried", Tycoon.money(o.carried)));
        if (o.protect > 0) l.add(Lang.t(p, "rf.sb.protect", Text.mmss(o.protect)));
        return l;
    }
}
