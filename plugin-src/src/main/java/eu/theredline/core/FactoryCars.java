package eu.theredline.core;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.attribute.Attribute;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Horse;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDismountEvent;
import org.bukkit.event.inventory.InventoryOpenEvent;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.util.Transformation;
import org.joml.AxisAngle4f;
import org.joml.Vector3f;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Players' own cars in Redline Factory: an old banger, a van and a supercar (bought in the armoury, kept for
 * good). The key in the hotbar puts you in your best car: an invisible saddled horse does the driving (so it
 * steers with WASD and climbs kerbs), the car's model follows it. Getting out parks it away. You can't drive
 * into someone else's factory.
 */
final class FactoryCars implements Listener {
    /** id, model, speed (horse movement speed), model scale. */
    record Car(String id, String model, double speed, float scale) {}

    static final Car[] CARS = {new Car("car_junker", "rf_car_junker", 0.24, 2.6f), new Car("car_van", "rf_car_van", 0.32, 2.6f),
            new Car("car_super", "rf_car_super", 0.45, 2.7f)};
    /** The invisible horse's size: the driver sits at about the car's seat, not on its roof. */
    static final double SEAT = 0.45;

    private final Tycoon ty;
    private final Map<UUID, Ride> rides = new HashMap<>();

    private static final class Ride {
        Horse horse;
        ItemDisplay model;
        Car car;
        Location lastOk;
        long warned, horn;
    }

    FactoryCars(Tycoon ty) {
        this.ty = ty;
    }

    void start() {
        Bukkit.getScheduler().runTaskTimer(ty.plugin, this::tick, 1L, 1L);
    }

    static Car car(String id) {
        for (Car c : CARS) if (c.id().equals(id)) return c;
        return null;
    }

    /** The best car a player owns (null = none). */
    static Car best(Tycoon.Profile o) {
        Car b = null;
        for (Car c : CARS) if (o.gear.contains(c.id())) b = c;
        return b;
    }

    boolean driving(Player p) {
        return rides.containsKey(p.getUniqueId());
    }

    /** The key: get in (or out). */
    void key(Player p) {
        // in the car the key honks (getting out is Shift)
        if (driving(p)) {
            Ride r = rides.get(p.getUniqueId());
            if (r.horn + 800 < System.currentTimeMillis()) {
                r.horn = System.currentTimeMillis();
                Sfx.at(p.getLocation(), Sfx.CAR_HORN, 1.2f, r.car.id().equals("car_van") ? 0.8f : r.car.id().equals("car_super") ? 1.2f : 1f);
            }
            return;
        }
        Tycoon.Profile o = ty.profile(p.getUniqueId());
        Car c = best(o);
        if (c == null || ty.tutorial.playing(p)) return;
        // a car is no way out of a fight
        if (ty.combat.fought(p, 5000)) {
            Lang.msg(p, "rf.car.fight");
            return;
        }
        // no cars in the factories (there you have the double jump)
        if (ty.siteAt(p.getLocation()) != null) {
            Lang.msg(p, "rf.car.notherehere");
            return;
        }
        Location at = p.getLocation();
        Ride r = new Ride();
        r.car = c;
        r.lastOk = at.clone();
        r.horse = ty.world.spawn(at, Horse.class, h -> {
            h.setTamed(true);
            h.setOwner(p);
            h.setAdult();
            h.setInvisible(true);
            h.setSilent(true);
            h.setInvulnerable(true);
            h.setPersistent(false);
            h.setAgeLock(true);
            h.addScoreboardTag(Tycoon.TAG);
            h.addScoreboardTag("rf_car");
            h.getInventory().setSaddle(hiddenSaddle());
            var speed = h.getAttribute(Attribute.MOVEMENT_SPEED);
            if (speed != null) speed.setBaseValue(c.speed());
            var jump = h.getAttribute(Attribute.JUMP_STRENGTH);
            if (jump != null) jump.setBaseValue(0);
            var scale = h.getAttribute(Attribute.SCALE);
            if (scale != null) scale.setBaseValue(SEAT);
            var step = h.getAttribute(Attribute.STEP_HEIGHT);
            if (step != null) step.setBaseValue(1.1);
        });
        r.model = ty.world.spawn(at, ItemDisplay.class, d -> {
            d.setItemStack(ty.modelItem(c.model()));
            d.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.NONE);
            d.setPersistent(false);
            d.addScoreboardTag(Tycoon.TAG);
            d.setTeleportDuration(1);
            d.setBrightness(new Display.Brightness(15, 15));
            d.setTransformation(new Transformation(new Vector3f(), new AxisAngle4f(), new Vector3f(c.scale(), c.scale(), c.scale()), new AxisAngle4f()));
        });
        r.horse.addPassenger(p);
        rides.put(p.getUniqueId(), r);
        Sfx.at(at, Sfx.CAR_START, 0.9f, c.id().equals("car_super") ? 1.3f : c.id().equals("car_junker") ? 0.8f : 1f);
        p.sendActionBar(Text.mm(Lang.t(p, "rf.car.in", Lang.t(p, "rf.g." + c.id()))));
    }

    void park(Player p) {
        Ride r = rides.remove(p.getUniqueId());
        if (r == null) return;
        if (r.horse != null) {
            r.horse.eject();
            r.horse.remove();
        }
        if (r.model != null) r.model.remove();
        if (p.isOnline()) p.playSound(p.getLocation(), Sound.BLOCK_IRON_DOOR_CLOSE, 0.6f, 1.4f);
    }

    private void tick() {
        for (Map.Entry<UUID, Ride> en : new HashMap<>(rides).entrySet()) {
            Player p = Bukkit.getPlayer(en.getKey());
            Ride r = en.getValue();
            if (p == null || r.horse == null || !r.horse.isValid() || !r.horse.getPassengers().contains(p)) {
                if (p != null) park(p);
                else {
                    rides.remove(en.getKey());
                    if (r.horse != null) r.horse.remove();
                    if (r.model != null) r.model.remove();
                }
                continue;
            }
            Location l = r.horse.getLocation();
            // not into a factory (not even your own)
            if (ty.siteAt(l) != null) {
                // the free plot they drove over has just got an owner: nothing to go back to
                if (ty.siteAt(r.lastOk) != null) {
                    park(p);
                    continue;
                }
                r.horse.teleport(r.lastOk);
                r.horse.setVelocity(new org.bukkit.util.Vector());
                if (System.currentTimeMillis() - r.warned > 2000) {
                    r.warned = System.currentTimeMillis();
                    p.sendActionBar(Text.mm(Lang.t(p, "rf.car.nothere")));
                }
                continue;
            }
            if (ty.tickNo % 10 == 0) r.lastOk = l.clone();
            float yaw = r.horse.getBodyYaw();
            r.model.teleport(new Location(ty.world, l.getX(), l.getY() + 0.5 * r.car.scale(), l.getZ(), yaw + 180f, 0));
            double v = r.horse.getVelocity().setY(0).length();
            // driving is not being away (the player on it does not "move")
            Tycoon.Site own = ty.sites.get(en.getKey());
            if (own != null && r.lastOk.distanceSquared(l) > 0.04) own.lastMove = System.currentTimeMillis();
            // a soft engine purr (short pulses; the minecart's looping sound piled up into a roar)
            if (v > 0.05 && ty.tickNo % 8 == 0) {
                p.playSound(l, Sound.BLOCK_NOTE_BLOCK_BASEDRUM, 0.04f, (float) Math.min(1.2, 0.5 + v * 1.5));
                if (r.car.id().equals("car_junker") && ty.tickNo % 30 == 0) ty.world.spawnParticle(Particle.SMOKE, l, 4, 0.3, 0.2, 0.3, 0.01);
            }
        }
    }

    @EventHandler
    public void onDismount(EntityDismountEvent e) {
        if (e.getEntity() instanceof Player p && e.getDismounted().getScoreboardTags().contains("rf_car"))
            Bukkit.getScheduler().runTask(ty.plugin, () -> park(p));
    }

    /** A saddle that draws nothing on the invisible horse (its equipment asset has no layers). */
    @SuppressWarnings("UnstableApiUsage")
    private static ItemStack hiddenSaddle() {
        ItemStack it = new ItemStack(Material.SADDLE);
        it.setData(io.papermc.paper.datacomponent.DataComponentTypes.EQUIPPABLE,
                io.papermc.paper.datacomponent.item.Equippable.equippable(org.bukkit.inventory.EquipmentSlot.SADDLE)
                        .assetId(net.kyori.adventure.key.Key.key("rlgmng", "none")).dispensable(false).swappable(false).equipOnInteract(false).build());
        return it;
    }

    /** No horse inventory (pressing E in the car). */
    @EventHandler
    public void onInventory(InventoryOpenEvent e) {
        if (e.getInventory().getHolder() instanceof Entity en && en.getScoreboardTags().contains("rf_car")) e.setCancelled(true);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        park(e.getPlayer());
    }

    @EventHandler
    public void onWorld(PlayerChangedWorldEvent e) {
        park(e.getPlayer());
    }
}
