package eu.theredline.core;

import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.util.Transformation;
import org.joml.AxisAngle4f;
import org.joml.Vector3f;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Over the Mystery Crate, each player sees their own sign when they have free crates to open. */
public final class CrateHolo implements Listener {
    private static final String TAG = "rlgmng_crateholo";
    private final RedlineCore plugin;
    private final Map<UUID, UUID> signs = new HashMap<>();
    private final Map<UUID, Integer> shown = new HashMap<>();

    public CrateHolo(RedlineCore plugin) {
        this.plugin = plugin;
    }

    public void start() {
        Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 100L, 40L);
    }

    private void tick() {
        for (Player p : Bukkit.getOnlinePlayers()) {
            int n = plugin.accounts().authenticated(p) && plugin.lobby().isLobby(p.getWorld()) ? plugin.crates().freeLeft(p) : 0;
            TextDisplay d = sign(p);
            if (n <= 0) {
                if (d != null) remove(p);
                continue;
            }
            if (d == null) {
                Location at = plugin.lobby().crateBlock().add(0.5, Hub.on() ? 5.9 : 11, 0.5);
                d = at.getWorld().spawn(at, TextDisplay.class, t -> {
                    t.setBillboard(Display.Billboard.CENTER);
                    t.setVisibleByDefault(false);
                    t.setPersistent(false);
                    t.setShadowed(true);
                    t.setBackgroundColor(Color.fromARGB(150, 60, 30, 0));
                    t.setBrightness(new Display.Brightness(15, 15));
                    t.addScoreboardTag(TAG);
                    t.setTransformation(new Transformation(new Vector3f(), new AxisAngle4f(), new Vector3f(1.4f, 1.4f, 1.4f), new AxisAngle4f()));
                });
                p.showEntity(plugin, d);
                signs.put(p.getUniqueId(), d.getUniqueId());
                shown.remove(p.getUniqueId());
            }
            if (!Integer.valueOf(n).equals(shown.get(p.getUniqueId()))) {
                d.text(Text.mm(Lang.t(p, "crate.holo.free", n)));
                shown.put(p.getUniqueId(), n);
            }
        }
    }

    private TextDisplay sign(Player p) {
        UUID u = signs.get(p.getUniqueId());
        Entity e = u == null ? null : Bukkit.getEntity(u);
        return e instanceof TextDisplay t && t.isValid() ? t : null;
    }

    private void remove(Player p) {
        UUID u = signs.remove(p.getUniqueId());
        shown.remove(p.getUniqueId());
        Entity e = u == null ? null : Bukkit.getEntity(u);
        if (e != null) e.remove();
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        remove(e.getPlayer());
    }

    @EventHandler
    public void onWorld(PlayerChangedWorldEvent e) {
        remove(e.getPlayer());
    }
}
