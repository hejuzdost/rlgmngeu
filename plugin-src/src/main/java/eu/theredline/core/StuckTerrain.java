package eu.theredline.core;

import net.minecraft.network.Connection;
import net.minecraft.network.protocol.game.ClientboundLevelChunkWithLightPacket;
import org.bukkit.Bukkit;
import org.bukkit.craftbukkit.entity.CraftPlayer;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerJoinEvent;

import java.lang.reflect.Field;
import java.util.Map;
import java.util.Queue;

/**
 * Paper's anti-xray hides the ores of a chunk on another thread, and until a chunk is done, everything sent after it
 * waits in the connection's queue (terrain, menus, teleports; only chat, titles and sounds overtake it). Should one never
 * get done, the player stands in a black void where nothing works, while the server believes it has sent them everything.
 * This watches the queue after joining and after changing worlds, lets a stuck chunk go as it is and writes down why.
 */
final class StuckTerrain implements Listener {
    private static final int SECONDS = 20, PATIENCE = 3;

    private final RedlineCore plugin;
    private Field pending, packet;
    /** The first joins after a start are written down even when all is well. */
    private int report = 3;

    StuckTerrain(RedlineCore plugin) {
        this.plugin = plugin;
        try {
            pending = Connection.class.getDeclaredField("pendingActions");
            pending.setAccessible(true);
            packet = Class.forName("net.minecraft.network.Connection$PacketSendAction").getDeclaredField("packet");
            packet.setAccessible(true);
        } catch (ReflectiveOperationException | RuntimeException ex) {
            pending = null;
            plugin.getLogger().warning("Stuck terrain can't be watched on this Paper: " + ex);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onJoin(PlayerJoinEvent e) {
        watch(e.getPlayer(), "joining");
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onWorld(PlayerChangedWorldEvent e) {
        watch(e.getPlayer(), "going to " + e.getPlayer().getWorld().getName());
    }

    private void watch(Player p, String when) {
        if (pending == null || !(p instanceof CraftPlayer)) return;
        boolean tell = when.equals("joining") && report-- > 0;
        Object[] head = {null};
        int[] n = {0, 0, 0}; // seconds, seconds with the same head, longest queue
        Bukkit.getScheduler().runTaskTimer(plugin, task -> {
            if (!p.isOnline() || ++n[0] > SECONDS) {
                task.cancel();
                return;
            }
            try {
                Queue<?> q = (Queue<?>) pending.get(((CraftPlayer) p).getHandle().connection.connection);
                Object first = q.peek();
                n[1] = first != null && first == head[0] ? n[1] + 1 : 0;
                head[0] = first;
                n[2] = Math.max(n[2], q.size());
                if (n[1] >= PATIENCE) {
                    int freed = 0;
                    for (Object a : q) {
                        if (packet.getDeclaringClass().isInstance(a) && packet.get(a) instanceof ClientboundLevelChunkWithLightPacket c && !c.isReady()) {
                            c.setReady(true);
                            freed++;
                        }
                    }
                    plugin.getLogger().warning("Stuck terrain: " + p.getName() + " " + n[0] + " s after " + when + ", " + q.size()
                            + " packets waiting behind " + name(first) + ", let " + freed + " chunks go. " + workers());
                    n[1] = 0;
                }
                if (tell && n[0] == 10) plugin.getLogger().info("Terrain of " + p.getName() + " 10 s after joining: " + p.getSentChunks().size()
                        + " chunks sent, " + q.size() + " packets waiting now, " + n[2] + " at most");
            } catch (ReflectiveOperationException | RuntimeException ex) {
                task.cancel();
                plugin.getLogger().warning("Stuck terrain: " + ex);
            }
        }, 20L, 20L);
    }

    private String name(Object action) throws ReflectiveOperationException {
        return packet.getDeclaringClass().isInstance(action) ? packet.get(action).getClass().getSimpleName() : action.getClass().getSimpleName();
    }

    /** What the threads that hide the ores are doing at the moment. */
    private static String workers() {
        StringBuilder s = new StringBuilder();
        for (Map.Entry<Thread, StackTraceElement[]> t : Thread.getAllStackTraces().entrySet()) {
            if (!t.getKey().getName().startsWith("Worker-Main")) continue;
            s.append("\n  ").append(t.getKey().getName()).append(' ').append(t.getKey().getState());
            for (int i = 0; i < Math.min(18, t.getValue().length); i++) s.append("\n    at ").append(t.getValue()[i]);
        }
        return s.isEmpty() ? "No worker thread is alive." : "Workers:" + s;
    }
}
