package eu.theredline.core;

import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerToggleSneakEvent;
import org.bukkit.scheduler.BukkitTask;

import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * The lobby's cinematic tour (voluntary): the camera carries the player over the hub - the minigame
 * main game on its pillar, the platforms, the worlds, the other games, quests and parties, the crate, the pirate ship - with titles
 * explaining it all. Started at the guide NPC by the spawn, with /tutorial or from the invitation in chat;
 * watching it to the end (not skipping) pays 1000 coins once. Sneaking skips it.
 */
public final class LobbyTutorial implements Listener {
    public static final long REWARD = 1000;

    /** A camera move: from, to, the point looked at (world coordinates), how long. */
    private record Shot(double[] from, double[] to, double[] look, int ticks) {}

    private final RedlineCore plugin;
    private final Map<UUID, BukkitTask> running = new HashMap<>();

    private final CameraRig rig = new CameraRig();

    public LobbyTutorial(RedlineCore plugin) {
        this.plugin = plugin;
    }

    public boolean playing(Player p) {
        return running.containsKey(p.getUniqueId());
    }

    private static double[] v(double x, double y, double z) {
        return new double[]{x, y, z};
    }

    /** The tour: the hub's places (or, in the old island layout, round the spawn). */
    private List<Shot> shots() {
        List<Shot> l = new ArrayList<>();
        int y = LobbyBuilder.Y;
        if (Hub.on()) {
            double x = Hub.HX, z = Hub.HZ;
            // down from above the pool onto the platforms, the plaza and the castle (the old start was inside a tower)
            l.add(new Shot(v(x + 40, y + 30, z + 20), v(x + 48, y + 14, z + 20), v(x + 58, y + 2, z + 20), 120));
            // the main game on the golden pillar, the camera going round it
            l.add(new Shot(v(x + 58, y + 4, z + 15), v(x + 58, y + 4, z + 26), v(x + 52.5, y + 3, z + 20.5), 130));
            // the other two main games: Bublina on its platform, the factory on the edge of the plaza
            l.add(new Shot(v(x + 56, y + 5, z + 24), v(x + 55, y + 4, z + 32), v(x + 48.5, y + 3, z + 28.5), 120));
            l.add(new Shot(v(x + 56, y + 5, z + 16), v(x + 65, y + 4, z + 15), v(x + 60.5, y + 3, z + 9.5), 120));
            l.add(new Shot(v(x + 57, y + 6, z + 5), v(x + 57, y + 6, z + 35), v(x + 47, y + 3, z + 20), 140));
            l.add(new Shot(v(x + 54, y + 5, z + 19), v(x + 63, y + 4, z + 16), v(x + 58.5, y + 3, z + 9.5), 120));
            l.add(new Shot(v(x + 54, y + 5, z + 21), v(x + 63, y + 4, z + 25), v(x + 58.5, y + 3, z + 31.5), 120));
            // quests and parties, wherever they stand now (they can be moved in game)
            double[] qs = LobbyBuilder.SPOTS.get("quests"), pt = LobbyBuilder.SPOTS.get("party");
            double qx = (qs[0] + pt[0]) / 2, qz = (qs[1] + pt[1]) / 2;
            l.add(new Shot(v(qx - 9, y + 4, qz - 4), v(qx - 6, y + 3.5, qz + 4), v(qx, y + 2.5, qz), 120));
            l.add(new Shot(v(x + 61, y + 7, z + 45), v(x + 57, y + 4, z + 42), v(x + 51.5, y + 2, z + 38.5), 110));
            l.add(new Shot(v(x - 36, Hub.SHIP_DECK + 12, z + 28), v(x - 46, Hub.SHIP_DECK + 6, z + 33), v(x - 57.5, Hub.SHIP_DECK + 1, z + 42.5), 120));
            double[] vs = LobbyBuilder.SPOTS.get("vip");
            l.add(new Shot(v(vs[0] - 7, y + 4, vs[1] + 5), v(vs[0] - 4, y + 3, vs[1] + 3), v(vs[0], y + 2.5, vs[1]), 110));
            // from high over the castle gate across the whole courtyard (trees used to hide it)
            l.add(new Shot(v(x + 70, y + 36, z + 20), v(x + 64, y + 28, z + 20), v(x + 52, y, z + 20), 120));
            Location sp = Hub.spawn(plugin.lobby().spawn().getWorld());
            l.add(new Shot(v(sp.getX() + 6, y + 4, sp.getZ() + 3), v(sp.getX() + 1, y + 2.6, sp.getZ()), v(sp.getX() - 12, y + 2, sp.getZ()), 110));
        } else {
            Location sp = plugin.lobby().spawn();
            double x = sp.getX(), z = sp.getZ();
            l.add(new Shot(v(x, y + 30, z + 30), v(x, y + 18, z + 18), v(x, y, z), 120));
            l.add(new Shot(v(x - 20, y + 10, z), v(x, y + 10, z - 20), v(x, y, z), 140));
            l.add(new Shot(v(x + 20, y + 10, z), v(x, y + 10, z + 20), v(x, y, z), 140));
            l.add(new Shot(v(x + 6, y + 4, z + 6), v(x + 1, y + 2.6, z + 1), v(x - 10, y + 2, z - 10), 110));
        }
        return l;
    }

    private static Location loc(World w, double[] at, double[] look) {
        Location l = new Location(w, at[0], at[1], at[2]);
        l.setDirection(new Location(w, look[0], look[1], look[2]).toVector().subtract(l.toVector()));
        return l;
    }

    /** What each shot of the hub's tour says. */
    private static final String[] HUB_TEXTS = {"1", "dis", "bub", "factory", "2", "3", "4", "5", "6", "7", "vip", "8", "9"};

    /** Title keys: the island layout has no own texts for the places, so it uses the general ones. */
    private String key(int i, int n) {
        if (Hub.on()) return "tut." + HUB_TEXTS[Math.min(i, HUB_TEXTS.length - 1)];
        return "tut." + new int[]{1, 2, 4, 9}[Math.min(i, 3)];
    }

    public void start(Player p) {
        if (playing(p)) return;
        if (!plugin.lobby().isLobby(p.getWorld()) || plugin.busy(p) || plugin.gameLobby().inside(p.getLocation()) || plugin.inAnyQueue(p)) {
            Lang.msg(p, "tut.lobbyonly");
            return;
        }
        List<Shot> shots = shots();
        World w = p.getWorld();
        p.closeInventory();
        p.setGameMode(GameMode.SPECTATOR);
        p.playSound(p.getLocation(), Sound.BLOCK_BEACON_ACTIVATE, 0.7f, 1.3f);
        int[] tick = {0};
        int[] shot = {-1};
        running.put(p.getUniqueId(), Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            if (!p.isOnline() || !p.getWorld().equals(w)) {
                stop(p, false);
                return;
            }
            int t = tick[0]++, sum = 0, i = 0;
            while (i < shots.size() && t >= sum + shots.get(i).ticks()) sum += shots.get(i++).ticks();
            if (i >= shots.size()) {
                stop(p, true);
                return;
            }
            Shot sh = shots.get(i);
            boolean cut = i != shot[0];
            if (cut) {
                shot[0] = i;
                String k = key(i, shots.size());
                Object reward = i == shots.size() - 1 ? (plugin.data(p).lobbyTutorial ? "" : Lang.t(p, "tut.reward", REWARD)) : "";
                p.showTitle(Title.title(Text.mm(Lang.t(p, k + ".title")), Text.mm(Lang.t(p, k + ".sub", reward)),
                        Title.Times.times(Duration.ofMillis(400), Duration.ofMillis(sh.ticks() * 50L - 900), Duration.ofMillis(400))));
                p.playSound(p.getLocation(), i == 0 ? Sound.BLOCK_NOTE_BLOCK_CHIME : Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 0.5f, 1.2f + i * 0.05f);
            }
            double f = (t - sum) / (double) sh.ticks();
            f = f * f * (3 - 2 * f);
            double[] at = new double[3];
            for (int a = 0; a < 3; a++) at[a] = sh.from()[a] + (sh.to()[a] - sh.from()[a]) * f;
            rig.frame(p, loc(w, at, sh.look()), cut);
            if (t % 20 == 0) p.sendActionBar(Text.mm(Lang.t(p, "tut.skip")));
        }, 1L, 1L));
    }

    /** The end or a skip: back at the spawn; the whole tour pays the reward once. */
    public void stop(Player p, boolean finished) {
        BukkitTask task = running.remove(p.getUniqueId());
        if (task == null) return;
        task.cancel();
        rig.release(p);
        if (!p.isOnline()) {
            p.setGameMode(GameMode.ADVENTURE);
            return;
        }
        p.setGameMode(GameMode.ADVENTURE);
        if (plugin.lobby().isLobby(p.getWorld())) plugin.lobby().sendToLobby(p, true);
        PlayerData d = plugin.data(p);
        if (finished && !d.lobbyTutorial) {
            d.lobbyTutorial = true;
            plugin.dataStore().markDirty();
            plugin.addCoins(p, REWARD, Lang.t(p, "tut.reason"));
            p.showTitle(Title.title(Text.mm(Lang.t(p, "tut.done.title")), Text.mm(Lang.t(p, "tut.done.sub", REWARD)),
                    Title.Times.times(Duration.ofMillis(200), Duration.ofSeconds(3), Duration.ofMillis(500))));
            Sfx.play(p, Sfx.CASINO_FANFARE);
        } else if (finished) {
            p.showTitle(Title.title(Text.mm(Lang.t(p, "tut.done.title")), Text.mm(Lang.t(p, "tut.again.sub")),
                    Title.Times.times(Duration.ofMillis(200), Duration.ofSeconds(2), Duration.ofMillis(500))));
            Sfx.play(p, Sfx.ACHIEVEMENT, 0.6f, 1.3f);
        } else Lang.msg(p, d.lobbyTutorial ? "tut.skipped.done" : "tut.skipped", REWARD);
    }

    /** Players who haven't done it yet get an invitation in chat a little after joining. */
    @EventHandler
    public void onJoin(PlayerJoinEvent e) {
        Player p = e.getPlayer();
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (!p.isOnline() || plugin.data(p).lobbyTutorial || !plugin.lobby().isLobby(p.getWorld()) || playing(p)) return;
            Lang.msg(p, "tut.invite", REWARD);
            p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_PLING, 0.6f, 1.6f);
        }, 20L * 25);
    }

    @EventHandler
    public void onSneak(PlayerToggleSneakEvent e) {
        if (e.isSneaking() && playing(e.getPlayer())) stop(e.getPlayer(), false);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        stop(e.getPlayer(), false);
    }

    @EventHandler
    public void onWorld(PlayerChangedWorldEvent e) {
        if (playing(e.getPlayer())) stop(e.getPlayer(), false);
    }
}
