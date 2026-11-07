package eu.theredline.core;

import eu.theredline.core.Lang.Language;
import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.Display;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerTeleportEvent;

import java.time.Duration;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;

/**
 * Endless jump'n'run in the game lobby: the gold pressure plate sends you up onto a block high above
 * the island; each landing makes the block behind you vanish and a new one appear, in any direction (a full
 * 360 degrees: look round for it), but never back where you came from. Each player's blocks stay in their own band
 * round the island, get further apart and change colour (green, yellow, red, black) as the score climbs. One point and one coin per jump; the best runs are listed above the plate.
 */
public final class JumpRun implements Listener {
    /** The plate (block) and the centre of the circle the blocks follow, in the game lobby (lobby world). */
    private static final int PLATE_X = -1009, PLATE_Y = 99, PLATE_Z = -12;
    private static final double RING_X = -999.5, RING_Z = -9.5;
    /** 20 lanes that never cross: an inner (r 11) and outer (r 21) circle on ten floors 9 blocks apart (each path keeps within 3). */
    private static final int BASE_Y = 140, FLOOR = 9, LANES = 20;
    private static final double[] RADII = {11, 21};
    /** How far from its circle a lane may wander (the two circles stay 2 blocks apart). */
    private static final double BAND = 4;
    private static final Material[] TIERS = {Material.LIME_CONCRETE, Material.YELLOW_CONCRETE, Material.RED_CONCRETE, Material.BLACK_CONCRETE};

    private final RedlineCore plugin;
    private final Random rnd = new Random();
    private final Map<UUID, Run> runs = new HashMap<>();
    private final Map<Language, TextDisplay> boards = new EnumMap<>(Language.class);

    private static final class Run {
        final int lane, height;
        final double radius;
        Block current, next, last;
        int score;
        double angle;

        Run(int lane) {
            this.lane = lane;
            this.height = BASE_Y + (lane / RADII.length) * FLOOR;
            this.radius = RADII[lane % RADII.length];
        }
    }

    public JumpRun(RedlineCore plugin) {
        this.plugin = plugin;
    }

    private World w() {
        return plugin.lobby().world();
    }

    public void start() {
        Bukkit.getScheduler().runTaskTimer(plugin, this::refreshBoards, 140L, 20L * 30);
    }

    public boolean running(Player p) {
        return runs.containsKey(p.getUniqueId());
    }

    // ---------------------------------------------------------------- start and stop

    @EventHandler
    public void onPlate(PlayerInteractEvent e) {
        if (e.getAction() != Action.PHYSICAL || e.getClickedBlock() == null) return;
        Block b = e.getClickedBlock();
        if (b.getX() != PLATE_X || b.getY() != PLATE_Y || b.getZ() != PLATE_Z || !b.getWorld().equals(w())) return;
        Player p = e.getPlayer();
        if (running(p) || plugin.busy(p)) return;
        int lane = -1;
        for (int i = 0; i < LANES && lane < 0; i++) {
            final int l = i;
            if (runs.values().stream().noneMatch(r -> r.lane == l)) lane = i;
        }
        if (lane < 0) {
            p.sendActionBar(Text.mm(Lang.t(p, "jr.full")));
            return;
        }
        Run run = new Run(lane);
        run.angle = rnd.nextDouble() * Math.PI * 2;
        run.current = w().getBlockAt((int) Math.floor(RING_X + Math.cos(run.angle) * run.radius), run.height, (int) Math.floor(RING_Z + Math.sin(run.angle) * run.radius));
        run.current.setType(TIERS[0], false);
        runs.put(p.getUniqueId(), run);
        next(run);
        Location to = run.current.getLocation().add(0.5, 1, 0.5);
        to.setDirection(run.next.getLocation().add(0.5, 0, 0.5).subtract(to).toVector());
        to.setPitch(25f);
        p.getWorld().spawnParticle(Particle.CLOUD, p.getLocation(), 20, 0.3, 0.2, 0.3, 0.05);
        p.playSound(p.getLocation(), Sound.ENTITY_FIREWORK_ROCKET_LAUNCH, 1f, 1f);
        p.teleport(to);
        p.playSound(to, Sound.ENTITY_ENDER_DRAGON_FLAP, 0.6f, 1.4f);
        p.sendActionBar(Text.mm(Lang.t(p, "jr.go")));
    }

    /** Ends the run: blocks go, score and record, back to the plate unless {@code stay}. */
    private void stop(Player p, boolean stay) {
        Run run = runs.remove(p.getUniqueId());
        if (run == null) return;
        if (run.current != null) run.current.setType(Material.AIR, false);
        if (run.next != null) run.next.setType(Material.AIR, false);
        PlayerData d = plugin.data(p);
        boolean record = run.score > d.jrBest;
        if (record) d.jrBest = run.score;
        plugin.dataStore().markDirty();
        if (!p.isOnline()) return;
        if (!stay) {
            p.setFallDistance(0);
            p.teleport(new Location(w(), PLATE_X + 0.5, PLATE_Y, PLATE_Z + 2.5, 180f, 0f));
        }
        p.showTitle(Title.title(Text.mm(Lang.t(p, "jr.end", run.score)), Text.mm(Lang.t(p, record ? "jr.record" : "jr.best", d.jrBest)),
                Title.Times.times(Duration.ofMillis(200), Duration.ofSeconds(2), Duration.ofMillis(600))));
        Sfx.play(p, record ? Sfx.ACHIEVEMENT : Sfx.OUT, 0.7f, 1f);
        plugin.lobby().refreshSidebar(p);
        if (record) refreshBoards();
    }

    // ---------------------------------------------------------------- jumping

    @EventHandler(ignoreCancelled = true)
    public void onMove(PlayerMoveEvent e) {
        Run run = runs.get(e.getPlayer().getUniqueId());
        if (run == null || !e.hasChangedPosition()) return;
        Player p = e.getPlayer();
        if (e.getTo().getY() < run.current.getY() - 3 && e.getTo().getY() < run.next.getY() - 3) {
            // missed: no teleport, they just fall down to the island (no fall damage in the lobby)
            int score = run.score;
            stop(p, true);
            Lang.msg(p, "jr.fell", score);
            p.playSound(p.getLocation(), Sound.ENTITY_PLAYER_HURT_ON_FIRE, 0.4f, 0.6f);
            return;
        }
        if (!((org.bukkit.entity.Entity) p).isOnGround()) return;
        Block under = e.getTo().clone().subtract(0, 0.1, 0).getBlock();
        if (!under.equals(run.next)) return;
        // landed on the next block
        run.score++;
        PlayerData d = plugin.data(p);
        // one coin and one XP per jump, up to 150 a day (it is endless, so it must not beat the games)
        if (plugin.dailyAllowance(p, "jumprun", Vip.cap(p, 150), 1) > 0) {
            long got = Math.max(1, Math.round(plugin.multiplier(p)));
            d.coins += got;
            Levels.add(plugin, p, got);
        }
        plugin.dataStore().markDirty();
        run.current.setType(Material.AIR, false);
        run.last = run.current;
        run.current = run.next;
        next(run);
        p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_PLING, 0.6f, 0.8f + Math.min(1.2f, run.score / 50f));
        p.sendActionBar(Text.mm(Lang.t(p, "jr.score", run.score, d.jrBest)));
    }

    /** Difficulty 0..3 from the score: the colour, and how far and how wild the next jump is. */
    private static int tier(int score) {
        return score < 10 ? 0 : score < 25 ? 1 : score < 45 ? 2 : 3;
    }

    /** Places the next block in any direction from the current one, inside the lane's band and height, not back where the player came from. */
    private void next(Run run) {
        int t = tier(run.score);
        Block from = run.current;
        for (int attempt = 0; attempt < 60; attempt++) {
            // vertical: stay within 3 of the lane height
            int dy = rnd.nextInt(4) - 1; // -1, 0, +1, and +2 counts as 0: level jumps are the most common
            if (dy > 1) dy = 0;
            if (from.getY() >= run.height + 3) dy = Math.min(dy, 0);
            if (from.getY() <= run.height - 3) dy = Math.max(dy, 0);
            // centre to centre: 3 = two-block gap from the start, 4 = three-block gap, 5 only when jumping down
            int dist = switch (t) {
                case 0 -> 3;
                case 1 -> rnd.nextBoolean() ? 3 : 4;
                case 2 -> rnd.nextInt(5) < 3 ? 4 : 3;
                default -> dy < 0 && rnd.nextInt(3) == 0 ? 5 : 4;
            };
            dist = Math.min(dist, dy > 0 ? 3 : dy == 0 ? 4 : 5);
            // direction: anywhere round the full circle
            double a = rnd.nextDouble() * Math.PI * 2;
            int ox = (int) Math.round(Math.cos(a) * dist), oz = (int) Math.round(Math.sin(a) * dist);
            // a diagonal rounded outwards would be too far: trim it back to the intended distance
            while (Math.hypot(ox, oz) > dist + 0.3) { if (Math.abs(ox) >= Math.abs(oz)) ox -= Integer.signum(ox); else oz -= Integer.signum(oz); }
            if (ox == 0 && oz == 0) continue;
            Block b = w().getBlockAt(from.getX() + ox, from.getY() + dy, from.getZ() + oz);
            // stays in its own band (lanes never cross), and doesn't turn straight back
            double r = Math.hypot(b.getX() + 0.5 - RING_X, b.getZ() + 0.5 - RING_Z);
            if (Math.abs(r - run.radius) > BAND) continue;
            if (run.last != null && Math.hypot(b.getX() - run.last.getX(), b.getZ() - run.last.getZ()) < 3) continue;
            if (!b.getType().isAir() || !b.getRelative(0, 1, 0).getType().isAir() || !b.getRelative(0, 2, 0).getType().isAir()) continue;
            b.setType(TIERS[t], false);
            w().spawnParticle(Particle.DUST, b.getLocation().add(0.5, 1.1, 0.5), 8, 0.3, 0.1, 0.3,
                    new Particle.DustOptions(t == 0 ? Color.LIME : t == 1 ? Color.YELLOW : t == 2 ? Color.RED : Color.BLACK, 1.2f));
            run.next = b;
            return;
        }
        // nowhere to go (should not happen in open sky): a plain step forward
        run.next = from.getRelative(2, 0, 0);
        run.next.setType(TIERS[t], false);
    }

    // ---------------------------------------------------------------- leaving

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        stop(e.getPlayer(), true);
    }

    @EventHandler
    public void onWorld(PlayerChangedWorldEvent e) {
        stop(e.getPlayer(), true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onTeleport(PlayerTeleportEvent e) {
        Run run = runs.get(e.getPlayer().getUniqueId());
        if (run == null) return;
        if (e.getTo().getWorld().equals(run.current.getWorld()) && e.getTo().distanceSquared(run.current.getLocation()) < 64) return;
        // a game started, /lobby, the red dye...: the run ends where they are going
        stop(e.getPlayer(), true);
    }

    public void shutdown() {
        for (UUID id : new ArrayList<>(runs.keySet())) {
            Player p = Bukkit.getPlayer(id);
            Run run = runs.remove(id);
            if (run.current != null) run.current.setType(Material.AIR, false);
            if (run.next != null) run.next.setType(Material.AIR, false);
            if (p != null) p.teleport(new Location(w(), PLATE_X + 0.5, PLATE_Y, PLATE_Z + 2.5, 180f, 0f));
        }
    }

    // ---------------------------------------------------------------- the board above the plate

    private void refreshBoards() {
        World w = w();
        if (!w.isChunkLoaded(PLATE_X >> 4, PLATE_Z >> 4)) return;
        List<PlayerData> all = new ArrayList<>();
        for (PlayerData d : plugin.dataStore().all().values()) if (d.name != null && d.jrBest > 0) all.add(d);
        all.sort((a, b) -> Integer.compare(b.jrBest, a.jrBest));
        String[] medal = {"<gold>", "<#c0c0c0>", "<#cd7f32>"};
        for (Language l : Language.values()) {
            StringBuilder sb = new StringBuilder(Lang.t(l, "jr.board"));
            for (int i = 0; i < 10; i++) {
                sb.append("\n").append(i < 3 ? medal[i] : "<gray>").append("#").append(i + 1).append(" ");
                if (i < all.size()) sb.append("<white>").append(all.get(i).name).append(" <dark_gray>· <yellow>").append(all.get(i).jrBest);
                else sb.append("<dark_gray>???");
            }
            TextDisplay d = boards.get(l);
            if (d == null || !d.isValid()) {
                d = w.spawn(new Location(w, PLATE_X + 0.5, PLATE_Y + 2.6, PLATE_Z + 0.5), TextDisplay.class, x -> {
                    x.setPersistent(false);
                    x.setVisibleByDefault(false);
                    x.setBillboard(Display.Billboard.CENTER);
                    x.setShadowed(true);
                    x.setLineWidth(200);
                    x.setBackgroundColor(Color.fromARGB(110, 10, 10, 14));
                });
                boards.put(l, d);
                plugin.lobby().addLangHolo(l, d);
            }
            d.text(Text.mm(sb.toString()));
        }
        for (Player p : w.getPlayers()) plugin.lobby().applyHolograms(p);
    }
}
