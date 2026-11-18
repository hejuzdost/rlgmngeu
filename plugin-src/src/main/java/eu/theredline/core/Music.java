package eu.theredline.core;

import org.bukkit.Bukkit;
import org.bukkit.SoundCategory;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerQuitEvent;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Music from the wardrobe: the chosen track plays to the player (only them) over and over while they are in the hub,
 * the game lobby or the Duels lobby, and stops in games. The track's {@code extra} is "sound key|seconds".
 * Plays in the "Jukebox/Noteblocks" volume slider; the game's own background music is held off meanwhile.
 */
public final class Music implements Listener {
    private final RedlineCore plugin;
    /** Player -> what plays and when it ends. */
    private final Map<UUID, Object[]> playing = new HashMap<>();
    private final Map<UUID, org.bukkit.scheduler.BukkitTask> previews = new HashMap<>();

    public Music(RedlineCore plugin) {
        this.plugin = plugin;
    }

    public void start() {
        Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 60L, 20L);
    }

    private boolean here(Player p) {
        if (!plugin.accounts().authenticated(p) || plugin.cosmetics().isOff(p)) return false;
        // (the lobby tour has music of its own)
        if (plugin.lobby().isLobby(p.getWorld())) return !plugin.busy(p) && !plugin.crates().inSession(p) && !plugin.lobbyTutorial().playing(p);
        return plugin.duels().isWorld(p.getWorld()) && !plugin.duels().fighting(p);
    }

    private static String sound(Cosmetics.Cosmetic c) {
        return c.extra().split("\\|")[0];
    }

    private static int seconds(Cosmetics.Cosmetic c) {
        String[] f = c.extra().split("\\|");
        return f.length > 1 ? Integer.parseInt(f[1]) : 180;
    }

    private long ticks;

    private void tick() {
        long now = System.currentTimeMillis();
        // the game's own background music is off everywhere: only the wardrobe music plays (it is in another slider)
        boolean hush = ticks++ % 2 == 0;
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (hush) p.stopSound(SoundCategory.MUSIC);
            PlayerData d = plugin.data(p);
            Cosmetics.Cosmetic c = Cosmetics.byId(d.music);
            boolean want = c != null && c.kind() == Cosmetics.Kind.MUSIC && Vip.owns(p, d, c.id()) && here(p) && !previews.containsKey(p.getUniqueId());
            Object[] st = playing.get(p.getUniqueId());
            if (!want) {
                if (st != null) stop(p);
                continue;
            }
            if (st == null || !c.id().equals(st[0]) || now >= (long) st[1]) {
                p.stopSound(SoundCategory.RECORDS);
                p.stopSound(SoundCategory.MUSIC);
                p.playSound(p, sound(c), SoundCategory.RECORDS, 0.8f, 1f);
                playing.put(p.getUniqueId(), new Object[]{c.id(), now + (seconds(c) + 3) * 1000L});
            } else if (Bukkit.getCurrentTick() % 600 < 20) {
                // the game would start its own background music on top now and then
                p.stopSound(SoundCategory.MUSIC);
            }
        }
    }

    /** Stops the player's music (leaving the lobby, taking the track off). */
    public void stop(Player p) {
        if (playing.remove(p.getUniqueId()) != null) p.stopSound(SoundCategory.RECORDS);
    }

    /** A 20 second taste in the wardrobe (the music that was playing comes back after it). */
    public void preview(Player p, String id) {
        Cosmetics.Cosmetic c = Cosmetics.byId(id);
        if (c == null || c.kind() != Cosmetics.Kind.MUSIC) return;
        stopPreview(p);
        playing.remove(p.getUniqueId());
        p.stopSound(SoundCategory.RECORDS);
        p.stopSound(SoundCategory.MUSIC);
        p.playSound(p, sound(c), SoundCategory.RECORDS, 0.8f, 1f);
        previews.put(p.getUniqueId(), Bukkit.getScheduler().runTaskLater(plugin, () -> stopPreview(p), 20L * 20));
    }

    public void stopPreview(Player p) {
        org.bukkit.scheduler.BukkitTask t = previews.remove(p.getUniqueId());
        if (t == null) return;
        t.cancel();
        if (p.isOnline()) p.stopSound(SoundCategory.RECORDS);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        playing.remove(e.getPlayer().getUniqueId());
        org.bukkit.scheduler.BukkitTask t = previews.remove(e.getPlayer().getUniqueId());
        if (t != null) t.cancel();
    }

    @EventHandler
    public void onWorld(PlayerChangedWorldEvent e) {
        // the next tick decides again; a game world stops it
        stop(e.getPlayer());
    }
}
