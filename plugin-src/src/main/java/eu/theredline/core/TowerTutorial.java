package eu.theredline.core;

import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.event.player.PlayerToggleSneakEvent;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Vector;

import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;

/**
 * The first visit to Roguelike Tower: a camera flight over the island like Bublina's tutorial. Each shot glides from one
 * spot to another while looking at what it talks about; the titles say it in Czech or English and, once the recordings
 * are in the jar (sounds/tower_tut_01.ogg ... and tower_tut_en_01.ogg ...), a voice says it too. A second Shift within
 * a few seconds skips it (a replay from the Guide stops at once). The end leaves a summary in chat.
 */
final class TowerTutorial implements Listener {

    /** One shot: the camera from {@code a} to {@code b}, looking from {@code la} to {@code lb}; its texts. */
    private record Shot(Function<TowerSpawn, double[]> path, int ticks, String titleCs, String subCs, String titleEn, String subEn) {
    }

    /** A path: camera x,y,z start, x,y,z end, look-at x,y,z start, x,y,z end (all absolute). */
    private static double[] p(Location a, Location b, Location la, Location lb) {
        return new double[]{a.getX(), a.getY(), a.getZ(), b.getX(), b.getY(), b.getZ(), la.getX(), la.getY(), la.getZ(), lb.getX(), lb.getY(), lb.getZ()};
    }

    private static Location off(Location l, double x, double y, double z) {
        return l.clone().add(x, y, z);
    }

    static final List<Shot> SHOTS = List.of(
            new Shot(s -> p(off(s.centre(), 40, 28, 40), off(s.centre(), -10, 16, 46), s.centre(), off(s.towerBase(), 0, 20, 0)), 210,
                    "<gradient:#ff3b3b:#ffb03b><bold>Roguelike Tower", "<white>Věž, která se každý den mění.",
                    "<gradient:#ff3b3b:#ffb03b><bold>Roguelike Tower", "<white>A tower that changes every day."),
            new Shot(s -> p(off(s.towerBase(), 30, 6, 30), off(s.towerBase(), -26, s.top() - 100 + 10, 22), off(s.towerBase(), 0, 8, 0), off(s.towerBase(), 0, s.top() - 100, 0)), 290,
                    "<white><bold>25 pater, 5 fází", "<gray>Citadela, krypty, kovárna, observatoř a <red>Rudá koruna<gray>.",
                    "<white><bold>25 floors, 5 phases", "<gray>Citadel, crypts, forge, observatory and the <red>Redline Crown<gray>."),
            new Shot(s -> p(off(s.gate(), 9, 5, 16), off(s.gate(), 2, 2, 7), off(s.gate(), 0, 2, 0), off(s.gate(), 0, 1, 0)), 220,
                    "<gold><bold>Strážce brány", "<gray>Tady začíná run: <gold>Denní výzva<gray> nebo <aqua>Volný výstup<gray>.",
                    "<gold><bold>The Gatekeeper", "<gray>Runs start here: the <gold>Daily Challenge<gray> or a <aqua>Free Climb<gray>."),
            new Shot(s -> p(off(s.centre(), 0, 22, 20), off(s.centre(), 0, 26, -18), s.centre(), off(s.towerBase(), 0, 10, 0)), 200,
                    "<red><bold>Bojuj a stoupej", "<gray>Nepřátelé bojují jako hráči. Po každém patře si vybereš <white>1 ze 3 vylepšení<gray>.",
                    "<red><bold>Fight and climb", "<gray>Enemies fight like players. After every floor pick <white>1 of 3 upgrades<gray>."),
            new Shot(s -> p(off(s.forge(), 12, 6, -10), off(s.forge(), 8, 3, 4), off(s.forge(), 0, 1, 0), off(s.forge(), 2, 1, 0)), 170,
                    "<aqua><bold>⬢ Střepy věže", "<gray>Za ně ti <gold>Mistr kovář<gray> prodá trvalá vylepšení věže.",
                    "<aqua><bold>⬢ Tower shards", "<gray>The <gold>Forge Master<gray> sells permanent tower upgrades for them."),
            new Shot(s -> p(off(s.records(), -12, 7, 12), off(s.records(), -9, 4, -8), off(s.records(), 2, 3, 0), off(s.records(), 2, 3, 0)), 170,
                    "<yellow><bold>Síň rekordů", "<gray>Denní a týdenní žebříček s odměnami. Nejlepší tři tu mají sochy.",
                    "<yellow><bold>The Hall of Records", "<gray>Daily and weekly boards with prizes. The best three get statues here."),
            new Shot(s -> p(off(s.arrival(), 0, 12, 14), off(s.arrival(), 0, 1.6, 2), off(s.towerBase(), 0, 40, 0), off(s.towerBase(), 0, 12, 0)), 150,
                    "<gradient:#ff3b3b:#ffb03b><bold>Hodně štěstí!", "<gray>Kolik pater zvládneš?",
                    "<gradient:#ff3b3b:#ffb03b><bold>Good luck!", "<gray>How high can you climb?"));

    private static final long SURE_MS = 5000;

    private static final class Run {
        BukkitTask task;
        Location back;
        GameMode mode;
        boolean replay;
        int shot = -1;
        long sureUntil;
    }

    private final RedlineCore plugin;
    private final TowerGame game;
    private final CameraRig rig = new CameraRig();
    private final Map<UUID, Run> running = new HashMap<>();

    TowerTutorial(RedlineCore plugin, TowerGame game) {
        this.plugin = plugin;
        this.game = game;
    }

    boolean playing(Player p) {
        return running.containsKey(p.getUniqueId());
    }

    private static String voice(Player p, int n) {
        return (TowerGame.cs(p) ? "voice.tower." : "voice.tower.en.") + n;
    }

    void start(Player p, TowerSpawn s, boolean replay) {
        if (playing(p)) return;
        Run r = new Run();
        r.back = p.getLocation().clone();
        r.mode = p.getGameMode();
        r.replay = replay;
        running.put(p.getUniqueId(), r);
        p.closeInventory();
        p.setGameMode(GameMode.SPECTATOR);
        World w = p.getWorld();
        int[] tick = {replay ? -5 : -30};
        r.task = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            if (!p.isOnline() || !p.getWorld().equals(w)) return;
            int t = tick[0]++;
            if (t < 0) return;
            int sum = 0, i = 0;
            while (i < SHOTS.size() && t >= sum + SHOTS.get(i).ticks()) sum += SHOTS.get(i++).ticks();
            if (i >= SHOTS.size()) {
                end(p, true);
                return;
            }
            Shot sh = SHOTS.get(i);
            boolean cut = i != r.shot;
            if (cut) {
                if (r.shot >= 0) Sfx.stopVoice(p, voice(p, r.shot + 1));
                r.shot = i;
                if (Sfx.has(voice(p, i + 1))) Sfx.voice(p, voice(p, i + 1));
                boolean c = TowerGame.cs(p);
                p.showTitle(Title.title(Text.mm(c ? sh.titleCs() : sh.titleEn()), Text.mm(c ? sh.subCs() : sh.subEn()),
                        Title.Times.times(Duration.ofMillis(300), Duration.ofMillis(sh.ticks() * 50L - 700), Duration.ofMillis(400))));
                p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_CHIME, 0.5f, 1.1f + i * 0.06f);
            }
            double f = (t - sum) / (double) sh.ticks();
            f = f * f * (3 - 2 * f);
            double[] q = sh.path().apply(s);
            Location eye = new Location(w, lerp(q[0], q[3], f), lerp(q[1], q[4], f), lerp(q[2], q[5], f));
            Vector look = new Vector(lerp(q[6], q[9], f), lerp(q[7], q[10], f), lerp(q[8], q[11], f)).subtract(eye.toVector());
            if (look.lengthSquared() > 0.01) eye.setDirection(look);
            rig.frame(p, eye, cut);
            if (t % 20 == 0) p.sendActionBar(Text.mm(System.currentTimeMillis() < r.sureUntil
                    ? TowerGame.tr(p, "<yellow>Shift ještě jednou = přeskočit", "<yellow>Shift once more = skip")
                    : r.replay ? TowerGame.tr(p, "<gray>Shift = konec", "<gray>Shift = stop")
                    : TowerGame.tr(p, "<gray>" + (i + 1) + "/" + SHOTS.size() + " · Shift 2× = přeskočit", "<gray>" + (i + 1) + "/" + SHOTS.size() + " · Shift twice = skip")));
        }, 1L, 1L);
    }

    private static double lerp(double a, double b, double f) {
        return a + (b - a) * f;
    }

    private void end(Player p, boolean finished) {
        Run r = running.remove(p.getUniqueId());
        if (r == null) return;
        if (r.task != null) r.task.cancel();
        rig.release(p);
        if (r.shot >= 0) Sfx.stopVoice(p, voice(p, r.shot + 1));
        if (!p.getWorld().equals(r.back.getWorld())) return;
        plugin.antiCheat().exempt(p, 3000);
        p.setGameMode(r.mode == GameMode.SPECTATOR ? GameMode.ADVENTURE : r.mode);
        p.teleport(r.back);
        p.setFallDistance(0);
        p.clearTitle();
        if (!finished) return;
        game.data.of(p).tutorial = true;
        game.data.markDirty();
        Sfx.play(p, Sfx.ACHIEVEMENT, 0.7f, 1.2f);
        boolean c = TowerGame.cs(p);
        String[] lines = c ? new String[]{
                "<gradient:#ff3b3b:#ffb03b><bold>ROGUELIKE TOWER</bold></gradient> <gray>- v kostce",
                "<white>• <gray>Run začneš u <gold>Strážce brány<gray> (nebo hvězda v hotbaru).",
                "<white>• <gray>Po patře 1 ze 3 vylepšení, každá 5. patro <red>boss<gray>, uprostřed miniboss.",
                "<white>• <gray>Za runy dostáváš <gold>coiny<gray> a <aqua>⬢ střepy<gray>, za střepy trvalá vylepšení u <gold>Mistra kováře<gray>.",
                "<white>• <gray>Smrt = 75 % odměn, po bossovi můžeš odejít s plnou odměnou.",
                "<white>• <gray>Tutoriál znovu pustí <green>Průvodce<gray> u příchodu."}
                : new String[]{
                "<gradient:#ff3b3b:#ffb03b><bold>ROGUELIKE TOWER</bold></gradient> <gray>- in short",
                "<white>• <gray>Start a run at the <gold>Gatekeeper<gray> (or the star in your hotbar).",
                "<white>• <gray>1 of 3 upgrades after a floor, a <red>boss<gray> every 5th floor, a mini-boss halfway.",
                "<white>• <gray>Runs earn <gold>coins<gray> and <aqua>⬢ shards<gray>; shards buy permanent upgrades from the <gold>Forge Master<gray>.",
                "<white>• <gray>Death = 75% of the rewards; after a boss you can leave with the full reward.",
                "<white>• <gray>The <green>Guide<gray> by the arrival plays this again."};
        for (String s : lines) Text.msg(p, s);
    }

    void stopAll() {
        for (UUID id : new ArrayList<>(running.keySet())) {
            Player p = Bukkit.getPlayer(id);
            if (p != null) end(p, false);
        }
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onCommand(PlayerCommandPreprocessEvent e) {
        if (!playing(e.getPlayer())) return;
        e.setCancelled(true);
        Text.msg(e.getPlayer(), TowerGame.PREFIX + TowerGame.tr(e.getPlayer(), "Během tutoriálu příkazy nejdou (Shift 2× ho přeskočí).", "No commands during the tutorial (Shift twice skips it)."));
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onTeleport(PlayerTeleportEvent e) {
        if (playing(e.getPlayer()) && e.getCause() == PlayerTeleportEvent.TeleportCause.SPECTATE) e.setCancelled(true);
    }

    @EventHandler
    public void onSneak(PlayerToggleSneakEvent e) {
        Player p = e.getPlayer();
        Run r = running.get(p.getUniqueId());
        if (r == null || !e.isSneaking()) return;
        if (r.replay) {
            end(p, false);
            return;
        }
        long now = System.currentTimeMillis();
        if (now < r.sureUntil) {
            end(p, true);
            return;
        }
        r.sureUntil = now + SURE_MS;
        p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_BASS, 0.7f, 1.2f);
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onQuit(PlayerQuitEvent e) {
        end(e.getPlayer(), false);
    }

    @EventHandler
    public void onWorld(PlayerChangedWorldEvent e) {
        if (playing(e.getPlayer())) end(e.getPlayer(), false);
    }
}
