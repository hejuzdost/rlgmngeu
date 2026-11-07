package eu.theredline.core;

import eu.theredline.core.Cosmetics.Cosmetic;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.entity.Player;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Cage cosmetics for the start of Pillars: the cage is built from the player's design
 * (walls, roof) and their particles swirl round it until the cage opens.
 * A design is the cosmetic's extra: "WALL|ROOF|PARTICLE" (WALL "rainbow" cycles stained glass).
 */
public final class Cages {
    private static final Material[] RAINBOW = {Material.RED_STAINED_GLASS, Material.ORANGE_STAINED_GLASS, Material.YELLOW_STAINED_GLASS,
            Material.LIME_STAINED_GLASS, Material.LIGHT_BLUE_STAINED_GLASS, Material.BLUE_STAINED_GLASS, Material.PURPLE_STAINED_GLASS, Material.MAGENTA_STAINED_GLASS};
    /** How high above the ground the start cages float (the drop when they open does no damage). */
    public static final int LIFT = 10;
    /** Players just let out of a cage: no fall damage until then (epoch ms). */
    private static final Map<UUID, Long> noFall = new ConcurrentHashMap<>();

    /** Cancels the fall from a cage that just opened. */
    public static final class NoFall implements org.bukkit.event.Listener {
        @org.bukkit.event.EventHandler(priority = org.bukkit.event.EventPriority.LOWEST)
        public void onFall(org.bukkit.event.entity.EntityDamageEvent e) {
            if (e.getCause() != org.bukkit.event.entity.EntityDamageEvent.DamageCause.FALL || !(e.getEntity() instanceof Player p)) return;
            Long until = noFall.get(p.getUniqueId());
            if (until == null) return;
            if (until > System.currentTimeMillis()) e.setCancelled(true);
            noFall.remove(p.getUniqueId());
        }
    }

    /** Players standing in a cosmetic cage: where, and until when the particles run. */
    private static final Map<UUID, Object[]> active = new ConcurrentHashMap<>();

    private Cages() {}

    private static Cosmetic design(RedlineCore plugin, Player p) {
        Cosmetic c = Cosmetics.byId(plugin.data(p).cage);
        return c != null && c.kind() == Cosmetics.Kind.CAGE && plugin.data(p).owned.contains(c.id()) ? c : null;
    }

    /** The block for one cell of the cage ({@code roof} = the top layer; {@code i} = the cell's index). */
    public static Material block(RedlineCore plugin, Player p, boolean roof, int i) {
        Cosmetic c = design(plugin, p);
        if (c == null) return Material.GLASS;
        String[] d = c.extra().split("\\|");
        if (roof) return Material.valueOf(d[1]);
        return d[0].equals("rainbow") ? RAINBOW[i % RAINBOW.length] : Material.valueOf(d[0]);
    }

    /** Builds a cage from its cells with the player's design; returns nothing, the caller tracks the blocks. */
    public static void build(RedlineCore plugin, Player p, List<int[]> cells, java.util.function.BiConsumer<int[], Material> set) {
        int roof = Integer.MIN_VALUE;
        for (int[] c : cells) roof = Math.max(roof, c[1]);
        for (int i = 0; i < cells.size(); i++) set.accept(cells.get(i), block(plugin, p, cells.get(i)[1] == roof, i));
        if (design(plugin, p) != null) active.put(p.getUniqueId(), new Object[]{p.getLocation().clone(), System.currentTimeMillis() + 15_000});
    }

    /** The cage opened: no more particles, and the drop to the ground does no damage (for 10 s). */
    public static void release(Player p) {
        active.remove(p.getUniqueId());
        p.setFallDistance(0);
        noFall.put(p.getUniqueId(), System.currentTimeMillis() + 10_000);
    }

    public static void start(RedlineCore plugin) {
        Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            long now = System.currentTimeMillis();
            active.entrySet().removeIf(en -> {
                Player p = Bukkit.getPlayer(en.getKey());
                if (p == null || now > (long) en.getValue()[1]) return true;
                Cosmetic c = design(plugin, p);
                if (c == null) return true;
                particles(p.getLocation(), c.extra().split("\\|")[2], now);
                return false;
            });
        }, 4L, 4L);
    }

    /** A ring of the design's particles turning round the player. */
    private static void particles(Location at, String kind, long now) {
        double t = now / 400.0;
        for (int k = 0; k < 3; k++) {
            double a = t + k * Math.PI * 2 / 3;
            Location l = at.clone().add(Math.cos(a) * 0.9, 0.3 + (k * 0.6), Math.sin(a) * 0.9);
            switch (kind) {
                case "RUBY" -> at.getWorld().spawnParticle(Particle.DUST, l, 2, 0.05, 0.05, 0.05, new Particle.DustOptions(Color.fromRGB(0xE01830), 1.2f));
                case "REDLINE" -> {
                    at.getWorld().spawnParticle(Particle.DUST, l, 2, 0.05, 0.05, 0.05, new Particle.DustOptions(Color.fromRGB(0xFF1F3D), 1.4f));
                    at.getWorld().spawnParticle(Particle.FLAME, l, 1, 0, 0, 0, 0.01);
                }
                case "RAINBOW" -> {
                    java.awt.Color c = java.awt.Color.getHSBColor((float) ((t / 6 + k / 3.0) % 1), 0.9f, 1f);
                    at.getWorld().spawnParticle(Particle.DUST, l, 2, 0.05, 0.05, 0.05, new Particle.DustOptions(Color.fromRGB(c.getRed(), c.getGreen(), c.getBlue()), 1.3f));
                }
                default -> at.getWorld().spawnParticle(Particle.valueOf(kind), l, 1, 0.05, 0.05, 0.05, 0.01);
            }
        }
    }
}
