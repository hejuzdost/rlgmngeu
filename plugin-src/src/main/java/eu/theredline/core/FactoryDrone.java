package eu.theredline.core;

import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.entity.Display;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.joml.AxisAngle4f;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * The pet drone (kept for good, bought and upgraded in the tablet): it flies beside its player in the
 * factory's colour and picks up money bags around them (radius 4 / 6 / 8 / 10 / 12 by level). From level 3 it
 * zaps whoever hits its player; at level 5 it is golden and leaves a trail. It can be sent home (off).
 */
final class FactoryDrone implements Listener {
    static final int MAX = 5;

    private final Tycoon ty;
    private final Map<UUID, ItemDisplay> drones = new HashMap<>();
    private final Map<UUID, Long> zapped = new HashMap<>();
    private long tick;

    FactoryDrone(Tycoon ty) {
        this.ty = ty;
    }

    void start() {
        Bukkit.getScheduler().runTaskTimer(ty.plugin, this::fly, 1L, 2L);
    }

    static long price(int level) {
        return Tycoon.price(1.5 + level * 1.5);
    }

    static int radius(int level) {
        return 2 + level * 2;
    }

    /** The drone appears (or changes its look) for a player in the factory. */
    void spawn(Player p) {
        remove(p);
        Tycoon.Profile o = ty.profile(p.getUniqueId());
        if (o.drone <= 0 || o.droneOff || !ty.isTycoon(p.getWorld())) return;
        Tycoon.Site s = ty.sites.get(p.getUniqueId());
        String model = o.drone >= MAX ? "rf_pet_gold" : "rf_pet_c" + (s == null ? 0 : s.index % 8);
        ItemDisplay d = ty.world.spawn(p.getLocation().add(0, 2.3, 0), ItemDisplay.class, e -> {
            e.setItemStack(ty.modelItem(model));
            e.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.NONE);
            e.setPersistent(false);
            e.addScoreboardTag(Tycoon.TAG);
            e.setTeleportDuration(3);
            e.setBrightness(new Display.Brightness(15, 15));
            e.setTransformation(new Transformation(new Vector3f(), new AxisAngle4f(), new Vector3f(0.7f, 0.7f, 0.7f), new AxisAngle4f()));
            if (o.drone >= MAX) {
                e.setGlowing(true);
                e.setGlowColorOverride(Color.fromRGB(0xFFD24A));
            }
        });
        drones.put(p.getUniqueId(), d);
    }

    void remove(Player p) {
        ItemDisplay d = drones.remove(p.getUniqueId());
        if (d != null) d.remove();
    }

    /** Every 2 ticks: beside the shoulder, bobbing; it picks up bags in reach; the golden one leaves sparkles. */
    private void fly() {
        tick += 2;
        for (Map.Entry<UUID, ItemDisplay> en : new HashMap<>(drones).entrySet()) {
            Player p = Bukkit.getPlayer(en.getKey());
            ItemDisplay d = en.getValue();
            if (p == null || !d.isValid() || !ty.isTycoon(p.getWorld())) {
                d.remove();
                drones.remove(en.getKey());
                continue;
            }
            Location l = p.getLocation();
            Vector side = l.getDirection().setY(0).normalize().rotateAroundY(Math.toRadians(-60)).multiply(1.1);
            double bob = Math.sin(tick * 0.15) * 0.15;
            Location at = l.clone().add(side).add(0, 2.2 + bob, 0);
            at.setYaw(l.getYaw() + 180f);
            at.setPitch(0);
            d.teleport(at);
            Tycoon.Profile o = ty.profiles.get(p.getUniqueId());
            if (o == null) continue;
            if (o.drone >= MAX && tick % 6 == 0) ty.world.spawnParticle(Particle.WAX_ON, at, 1, 0.1, 0.1, 0.1, 0);
            if (tick % 10 == 0 && !ty.tutorial.playing(p) && ty.logistics.pickNear(p, at, radius(o.drone))) {
                ty.world.spawnParticle(Particle.END_ROD, at, 8, 0.2, 0.2, 0.2, 0.02);
                p.playSound(at, Sound.BLOCK_NOTE_BLOCK_BIT, 0.6f, 1.8f);
            }
        }
    }

    /** From level 3 the drone zaps whoever hits its player (every 3 s at most). */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onHit(EntityDamageByEntityEvent e) {
        if (!(e.getEntity() instanceof Player victim) || !ty.isTycoon(victim.getWorld())) return;
        Player attacker = e.getDamager() instanceof Player a ? a : e.getDamager() instanceof org.bukkit.entity.Projectile pr && pr.getShooter() instanceof Player a2 ? a2 : null;
        Tycoon.Profile o = ty.profiles.get(victim.getUniqueId());
        ItemDisplay d = drones.get(victim.getUniqueId());
        if (attacker == null || o == null || o.drone < 3 || d == null) return;
        long now = System.currentTimeMillis();
        if (now - zapped.getOrDefault(victim.getUniqueId(), 0L) < 3000) return;
        zapped.put(victim.getUniqueId(), now);
        Location from = d.getLocation(), to = attacker.getLocation().add(0, 1, 0);
        Vector dir = to.toVector().subtract(from.toVector());
        double len = dir.length();
        dir.normalize();
        for (double k = 0; k < len; k += 0.4) ty.world.spawnParticle(Particle.ELECTRIC_SPARK, from.clone().add(dir.clone().multiply(k)), 1, 0, 0, 0, 0);
        Sfx.at(to, Sfx.F_ZAP, 0.8f, 1.4f);
        Bukkit.getScheduler().runTask(ty.plugin, () -> ty.combat.hurt(attacker, 2 + o.drone - 3));
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        remove(e.getPlayer());
    }

    @EventHandler
    public void onWorld(PlayerChangedWorldEvent e) {
        remove(e.getPlayer());
    }

    /** The tablet's drone page: buy, upgrade, send home / call back. */
    void menu(Player p) {
        Tycoon.Profile o = ty.profile(p.getUniqueId());
        Menu m = Menu.paint(p, PackArt.Theme.TYCOON, 3, Lang.t(p, "rf.dr.title"));
        for (int lvl = 1; lvl <= MAX; lvl++) {
            int l = lvl;
            boolean have = o.drone >= l, next = o.drone == l - 1;
            List<String> lore = new ArrayList<>(Lang.lines(p, "rf.dr.l" + l, radius(l)));
            lore.add("");
            lore.add(have ? Lang.t(p, "rf.dr.have") : next ? Lang.t(p, "rf.research.price", (o.cash >= price(l) ? "<green>" : "<red>") + Tycoon.money(price(l))) : Lang.t(p, "rf.dr.locked"));
            ItemStack it = PackIcons.model(Items.make(Material.PAPER, Lang.t(p, "rf.dr.level", l), lore), l >= MAX ? "rf_pet_gold" : "rf_pet_c" + (l % 8));
            if (have) Items.glow(it);
            m.set(10 + l, it, e -> {
                if (!next) return;
                if (o.cash < price(l)) {
                    Sfx.play(p, Sfx.ERROR, 0.5f, 1f);
                    Lang.msg(p, "rf.needcash", Tycoon.money(price(l) - o.cash));
                    return;
                }
                o.cash -= price(l);
                o.drone = l;
                o.droneOff = false;
                ty.dirty();
                spawn(p);
                p.playSound(p.getLocation(), Sound.ENTITY_ALLAY_ITEM_GIVEN, 1f, 1.2f);
                Lang.msg(p, "rf.dr.bought", l);
                menu(p);
            });
        }
        if (o.drone > 0) m.set(22, Items.make(o.droneOff ? Material.LIME_DYE : Material.BARRIER, Lang.t(p, o.droneOff ? "rf.dr.on" : "rf.dr.off")), e -> {
            o.droneOff = !o.droneOff;
            ty.dirty();
            if (o.droneOff) remove(p);
            else spawn(p);
            menu(p);
        });
        m.set(18, Items.make(Material.ARROW, Lang.t(p, "word.back")), e -> ty.menus.tablet(p));
        m.fill(Material.GRAY_STAINED_GLASS_PANE);
        p.openInventory(m.getInventory());
    }
}
