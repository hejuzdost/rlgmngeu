package eu.theredline.core;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.data.Levelled;
import org.bukkit.entity.Player;

import java.util.concurrent.ThreadLocalRandom;

/**
 * Life on the spawn islands: fireflies drifting over grass and leaves, mist and splashes where the
 * waterfalls fall, and a soft glow around lanterns. Every player only gets particles around
 * themselves (sampled at random), so it stays cheap and never clutters other screens.
 */
public final class Ambience {
    private final RedlineCore plugin;

    public Ambience(RedlineCore plugin) {
        this.plugin = plugin;
    }

    public void start() {
        plugin.getConfig().addDefault("lobby.ambience", true);
        Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 40L, 10L);
    }

    private void tick() {
        if (!plugin.getConfig().getBoolean("lobby.ambience", true)) return;
        World w = plugin.lobby().world();
        ThreadLocalRandom r = ThreadLocalRandom.current();
        for (Player p : w.getPlayers()) {
            if (plugin.gameLobby().inside(p.getLocation()) || plugin.crates().inSession(p)) continue;
            Location c = p.getLocation();
            for (int i = 0; i < 24; i++) {
                int x = c.getBlockX() + r.nextInt(-14, 15), y = c.getBlockY() + r.nextInt(-6, 9), z = c.getBlockZ() + r.nextInt(-14, 15);
                Block b = w.getBlockAt(x, y, z);
                Material m = b.getType();
                if (m == Material.WATER && b.getBlockData() instanceof Levelled lv && lv.getLevel() > 0) {
                    // falling water: mist and a splash now and then
                    p.spawnParticle(Particle.CLOUD, x + 0.5, y + 0.5, z + 0.5, 1, .3, .2, .3, 0.01);
                    if (r.nextInt(3) == 0) p.spawnParticle(Particle.SPLASH, x + 0.5, y + 0.8, z + 0.5, 4, .3, .1, .3, 0);
                } else if (m == Material.LANTERN || m == Material.SOUL_LANTERN) {
                    p.spawnParticle(Particle.WAX_ON, x + 0.5, y + 0.5, z + 0.5, 1, .25, .25, .25, 0);
                } else if (m.isAir() && r.nextInt(3) == 0) {
                    Material below = w.getBlockAt(x, y - 1, z).getType();
                    if (below == Material.GRASS_BLOCK || below == Material.SHORT_GRASS || below == Material.SNOW || below.name().endsWith("_LEAVES"))
                        p.spawnParticle(Particle.FIREFLY, x + 0.5, y + 0.6, z + 0.5, 1, .4, .4, .4, 0);
                }
            }
        }
    }
}
