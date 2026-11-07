package eu.theredline.core;

import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.entity.Display;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.util.Transformation;
import org.joml.AxisAngle4f;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * The money backpack you can see: whoever carries money (their vault, a bag, loot) wears a stuffed bag on
 * their back, following their body every tick, and banknotes flutter out of it to the ground - the fuller,
 * the more. Only a show: the money in it stays put. It is not a passenger (those block teleports).
 */
final class FactoryBackpack {
    private static final float SCALE = 0.75f;

    private final Tycoon ty;
    private final Map<UUID, ItemDisplay> packs = new HashMap<>();
    private final List<Bill> bills = new ArrayList<>();

    private static final class Bill {
        final ItemDisplay d;
        int age;

        Bill(ItemDisplay d) {
            this.d = d;
        }
    }

    FactoryBackpack(Tycoon ty) {
        this.ty = ty;
    }

    void start() {
        Bukkit.getScheduler().runTaskTimer(ty.plugin, this::tick, 1L, 1L);
    }

    private boolean wears(Player p) {
        Tycoon.Profile o = ty.profiles.get(p.getUniqueId());
        return o != null && o.carried >= 1 && !p.isDead() && p.getGameMode() != GameMode.SPECTATOR && !ty.tutorial.playing(p)
                && ty.isTycoon(p.getWorld());
    }

    /** Where the bag sits: behind the body (its yaw, not the head's), a little lower when sneaking. */
    private static Location back(Player p) {
        Location l = p.getLocation();
        float yaw = p.getBodyYaw();
        double r = Math.toRadians(yaw);
        double fx = -Math.sin(r), fz = Math.cos(r);
        double y = p.isSneaking() ? 0.95 : 1.12;
        if (p.isInsideVehicle()) y -= 0.1;
        return new Location(l.getWorld(), l.getX() - fx * 0.3, l.getY() + y, l.getZ() - fz * 0.3, yaw, 0f);
    }

    private ItemDisplay spawn(Location at, String model, float scale, int smooth) {
        return ty.world.spawn(at, ItemDisplay.class, d -> {
            d.setItemStack(ty.modelItem(model));
            d.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.NONE);
            d.setPersistent(false);
            d.addScoreboardTag(Tycoon.TAG);
            d.setTeleportDuration(smooth);
            d.setTransformation(new Transformation(new Vector3f(), new AxisAngle4f(), new Vector3f(scale, scale, scale), new AxisAngle4f()));
        });
    }

    private void tick() {
        if (ty.world == null) return;
        for (Player p : ty.world.getPlayers()) {
            ItemDisplay d = packs.get(p.getUniqueId());
            if (!wears(p)) {
                if (d != null) {
                    d.remove();
                    packs.remove(p.getUniqueId());
                }
                continue;
            }
            Location at = back(p);
            if (d == null || !d.isValid()) {
                d = spawn(at, "rf_backpack", SCALE, 1);
                packs.put(p.getUniqueId(), d);
            } else d.teleport(at);
            d.setBrightness(new Display.Brightness(Math.max(4, p.getLocation().getBlock().getLightLevel()), 15));
            // banknotes fall out: a full bag (an hour of income or more) drops one every few ticks
            Tycoon.Profile o = ty.profiles.get(p.getUniqueId());
            double full = Math.min(1, o.carried / Math.max(500, ty.income(o) * 3600));
            int every = (int) Math.round(14 - 10 * full);
            if ((ty.tickNo + p.getEntityId()) % every == 0) drop(at);
        }
        // players who left the world (or the server)
        packs.entrySet().removeIf(e -> {
            Player p = Bukkit.getPlayer(e.getKey());
            if (p != null && ty.isTycoon(p.getWorld())) return false;
            e.getValue().remove();
            return true;
        });
        for (Iterator<Bill> it = bills.iterator(); it.hasNext(); ) {
            Bill b = it.next();
            if (++b.age < 14 && b.d.isValid()) continue;
            if (b.d.isValid()) {
                ty.world.spawnParticle(Particle.WAX_ON, b.d.getLocation(), 1, 0.05, 0.02, 0.05, 0);
                b.d.remove();
            }
            it.remove();
        }
    }

    /** One banknote slips out of the bag and flutters, turning, to the ground. */
    private void drop(Location bag) {
        if (bills.size() > 120) return;
        Location from = bag.clone().add((Math.random() - 0.5) * 0.3, -0.1, (Math.random() - 0.5) * 0.3);
        from.setYaw((float) (Math.random() * 360));
        ItemDisplay d = spawn(from, "rf_bill", 0.35f, 12);
        d.setBrightness(new Display.Brightness(12, 15));
        bills.add(new Bill(d));
        Bukkit.getScheduler().runTaskLater(ty.plugin, () -> {
            if (!d.isValid()) return;
            Location to = from.clone().add((Math.random() - 0.5) * 0.9, -1.15, (Math.random() - 0.5) * 0.9);
            to.setYaw(from.getYaw() + 160f);
            to.setPitch((float) (Math.random() * 40 - 20));
            d.teleport(to);
        }, 1L);
    }

    void stop() {
        for (ItemDisplay d : packs.values()) d.remove();
        packs.clear();
        for (Bill b : bills) b.d.remove();
        bills.clear();
    }
}
