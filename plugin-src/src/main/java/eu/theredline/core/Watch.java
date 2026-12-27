package eu.theredline.core;

import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * /sledovat: a team member watches a suspect unseen and flies around them freely (a click on a player looks through
 * their eyes, shift gets out again). Nothing pulls them back to the player; they only go along to another world or a
 * far away place. Back to the lobby when done. Only starts from the main lobby, so that nobody's survival or skyblock inventory is ever at stake.
 */
public final class Watch implements Listener {
    private final RedlineCore plugin;
    private final Map<UUID, UUID> watching = new HashMap<>();
    private final Set<UUID> madeVanished = new HashSet<>();
    /** Came to watch a round, not one player: when that player leaves it, they stay with the others. */
    private final Set<UUID> rounds = new HashSet<>();
    /**
     * On the player from the start to the return to the lobby: what they carry in a survival or skyblock world is not
     * their inventory there. It outlives a disconnect and a crash, when they come back right into that world.
     */
    private final NamespacedKey mark;

    public Watch(RedlineCore plugin) {
        this.plugin = plugin;
        this.mark = new NamespacedKey(plugin, "watching");
    }

    public void start() {
        Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 20L, 20L);
    }

    /** Who they are watching, or null. */
    public Player target(Player p) {
        UUID t = watching.get(p.getUniqueId());
        return t == null ? null : Bukkit.getPlayer(t);
    }

    public boolean isWatching(Player p) {
        return watching.containsKey(p.getUniqueId()) || p.getPersistentDataContainer().has(mark);
    }

    public void command(Player p, String[] args) {
        if (Rank.level(p) < Rank.STAFF) {
            Lang.msg(p, "cmd.noperm");
            return;
        }
        if (args.length == 0) {
            if (watching.containsKey(p.getUniqueId())) stop(p, "watch.stopped");
            else Lang.msg(p, "watch.usage");
            return;
        }
        Player t = Bukkit.getPlayerExact(args[0]);
        if (t == null) {
            Lang.msg(p, "cmd.player.unknown", args[0]);
            return;
        }
        begin(p, t);
    }

    public void begin(Player p, Player t) {
        begin(p, t, false);
    }

    /** {@code round}: to see the round {@code t} plays in, whoever is left in it. */
    public void begin(Player p, Player t, boolean round) {
        if (t.equals(p)) return;
        UUID u = p.getUniqueId();
        if (watching.containsKey(u)) {
            // on to somebody else, or back to the same one
            watching.put(u, t.getUniqueId());
            if (round) rounds.add(u);
            else rounds.remove(u);
            goTo(p, t);
            return;
        }
        if (plugin.duty().isOnDuty(p) || plugin.busy(p) || plugin.devMode().isActive(p) || plugin.buildMode().isActive(p) || plugin.mapEdits().isActive(p) || !plugin.lobby().isLobby(p.getWorld())) {
            Lang.msg(p, "watch.lobby");
            return;
        }
        plugin.leaveQueues(p);
        p.closeInventory();
        plugin.cosmetics().stopMorph(p);
        watching.put(u, t.getUniqueId());
        if (round) rounds.add(u);
        p.getPersistentDataContainer().set(mark, PersistentDataType.BYTE, (byte) 1);
        if (!plugin.duty().isVanished(p)) {
            plugin.duty().setVanished(p, true);
            madeVanished.add(u);
        }
        p.getInventory().clear();
        p.setGameMode(GameMode.SPECTATOR);
        goTo(p, t);
        Lang.msg(p, "watch.started", t.getName());
        plugin.punishments().staff("watch.staff", l -> new Object[]{p.getName(), t.getName()});
    }

    /** Next to them, free to fly. Never into their eyes: a game that doesn't have the player yet ignores that and only jerks. */
    private void goTo(Player p, Player t) {
        outOfEyes(p);
        p.teleport(viewpoint(t));
        // they must be able to see who they watch (a Duels match hides its players from everyone else)
        plugin.gameLobby().refreshVisibility();
    }

    private static void outOfEyes(Player p) {
        if (p.getGameMode() == GameMode.SPECTATOR && p.getSpectatorTarget() != null) p.setSpectatorTarget(null);
    }

    /** A little behind and above the player, looking at them; closer when there is a wall. */
    private static Location viewpoint(Player t) {
        Location eye = t.getEyeLocation();
        double yaw = Math.toRadians(eye.getYaw());
        Vector back = new Vector(Math.sin(yaw), 0.5, -Math.cos(yaw)).normalize();
        RayTraceResult wall = t.getWorld().rayTraceBlocks(eye, back, 4.5);
        double far = wall == null ? 4 : Math.max(0, wall.getHitPosition().distance(eye.toVector()) - 0.5);
        Location at = eye.clone().add(back.clone().multiply(far));
        at.setDirection(back.multiply(-1));
        return at.subtract(0, 1.62, 0); // the feet
    }

    private void tick() {
        for (Map.Entry<UUID, UUID> e : new HashMap<>(watching).entrySet()) {
            Player p = Bukkit.getPlayer(e.getKey()), t = Bukkit.getPlayer(e.getValue());
            if (p == null) continue;
            if (p.getGameMode() != GameMode.SPECTATOR) {
                // something else took them out (a game sent them home, they joined one, /gamemode)
                if (plugin.lobby().isLobby(p.getWorld()) || plugin.busy(p)) release(p);
                else stop(p, "watch.stopped");
                continue;
            }
            if (rounds.contains(p.getUniqueId()) && (t == null || !t.getWorld().equals(p.getWorld()))) {
                Player other = Spectate.playingIn(p.getWorld());
                if (other == null) {
                    stop(p, "play.watch.ended");
                    continue;
                }
                watching.put(p.getUniqueId(), other.getUniqueId());
                t = other;
            }
            if (t == null) {
                stop(p, "watch.left");
                continue;
            }
            if (!p.getWorld().equals(t.getWorld())) goTo(p, t);
            p.sendActionBar(Text.mm(Lang.t(p, "watch.bar", t.getName(), plugin.gameLobby().serverName(t))));
        }
    }

    /** The watched player is sent far away (another world, their island, out of a duel): whoever watches them goes along. */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onTeleport(PlayerTeleportEvent e) {
        if (watching.isEmpty()) return;
        Player t = e.getPlayer();
        boolean world = !e.getFrom().getWorld().equals(e.getTo().getWorld());
        double far = world ? Double.MAX_VALUE : e.getFrom().distance(e.getTo());
        if (far < 32) return;
        for (Map.Entry<UUID, UUID> en : new HashMap<>(watching).entrySet()) {
            if (!en.getValue().equals(t.getUniqueId())) continue;
            Player p = Bukkit.getPlayer(en.getKey());
            if (p == null || p.getGameMode() != GameMode.SPECTATOR) continue;
            // looking through their eyes doesn't survive the jump
            boolean eyes = t.equals(p.getSpectatorTarget());
            if (eyes) outOfEyes(p);
            // within one map (a respawn, a pearl) only those who looked through their eyes; a round that they leave: see tick
            if (world ? rounds.contains(p.getUniqueId()) : far < 128 && !eyes) continue;
            Bukkit.getScheduler().runTask(plugin, () -> {
                if (p.isOnline() && t.isOnline() && t.equals(target(p)) && p.getGameMode() == GameMode.SPECTATOR) goTo(p, t);
            });
        }
    }

    /** /lobby: ends it. False when they weren't watching anybody. */
    public boolean end(Player p) {
        if (!watching.containsKey(p.getUniqueId())) return false;
        stop(p, "watch.stopped");
        return true;
    }

    private void stop(Player p, String key) {
        outOfEyes(p);
        // still watching while they go: survival and skyblock must not save the empty inventory over their own
        plugin.lobby().sendToLobby(p, true);
        release(p);
        Lang.msg(p, key);
    }

    /** No longer watching, wherever they are now. */
    private void release(Player p) {
        UUID u = p.getUniqueId();
        watching.remove(u);
        rounds.remove(u);
        unmark(p);
        if (madeVanished.remove(u) && plugin.duty().isVanished(p)) plugin.duty().setVanished(p, false);
        plugin.gameLobby().refreshVisibility();
    }

    /** Only once they are out of the worlds that save an inventory. */
    private void unmark(Player p) {
        if (!plugin.survival().isSurvival(p.getWorld()) && !plugin.skyblock().isSkyblock(p.getWorld())) p.getPersistentDataContainer().remove(mark);
    }

    /** Left while watching and is back: the mark stays until the lobby has them. */
    @EventHandler(priority = EventPriority.MONITOR)
    public void onJoin(PlayerJoinEvent e) {
        unmark(e.getPlayer());
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onWorld(PlayerChangedWorldEvent e) {
        if (!watching.containsKey(e.getPlayer().getUniqueId())) unmark(e.getPlayer());
    }

    /** Last of all: until then saves on the way out must see they are only watching, see Survival.save. */
    @EventHandler(priority = EventPriority.MONITOR)
    public void onQuit(PlayerQuitEvent e) {
        UUID u = e.getPlayer().getUniqueId();
        watching.remove(u);
        rounds.remove(u);
        madeVanished.remove(u);
    }
}
