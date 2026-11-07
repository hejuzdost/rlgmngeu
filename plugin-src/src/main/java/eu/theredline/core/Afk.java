package eu.theredline.core;

import io.papermc.paper.event.player.AsyncChatEvent;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.FoodLevelChangeEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerInputEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.potion.PotionEffect;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Whoever does nothing for 20 minutes goes to a dungeon cell in a world of its own. Any movement brings them back
 * where they were, /lobby to the lobby, and after an hour in the cell they are kicked. Being pushed around does not
 * count as doing something: only the player's own keys, head, clicks, chat and commands do.
 */
public final class Afk implements Listener {
    static final long AFK_MS = 20 * 60_000L, KICK_MS = 60 * 60_000L;
    /** Right after the teleport a held key or the client settling must not bring them straight back. */
    private static final long GRACE_MS = 3_000L;
    private static final String WORLD = "afk_world";
    private static final int FLOOR = 64;
    private static final Set<String> LOBBY_COMMANDS = Set.of("lobby", "hub", "l");

    private enum Place { LOBBY, SURVIVAL, BUBBLE, SKYBLOCK, FACTORY, CASINO }

    private record Cell(Place place, Location back, long at) {}

    private final RedlineCore plugin;
    private final Map<UUID, Long> last = new ConcurrentHashMap<>();
    private final Map<UUID, Cell> jailed = new ConcurrentHashMap<>();
    private World world;
    private int seconds;
    private boolean ready;

    public Afk(RedlineCore plugin) {
        this.plugin = plugin;
    }

    public void start() {
        try {
            world = Worlds.arena(WORLD, 18000);
            if (Worlds.needsBuild(plugin, world, "afk_cell", 1)) build();
            ready = true;
        } catch (RuntimeException e) {
            // never worth stopping the whole plugin: nobody is sent to the cell until it is fixed
            plugin.getLogger().log(java.util.logging.Level.SEVERE, "AFK cell could not be built", e);
            return;
        }
        Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 20L, 20L);
    }

    /** How long since the player last did something themselves. */
    public long idleMillis(Player p) {
        Long at = last.get(p.getUniqueId());
        return at == null ? 0 : System.currentTimeMillis() - at;
    }

    public boolean isJail(World w) {
        return world != null && w.equals(world);
    }

    public List<String> board(Player p) {
        Cell c = jailed.get(p.getUniqueId());
        long minutes = c == null ? 60 : minutesLeft(c);
        return List.of(Lang.t(p, "afk.sb.title"), Lang.t(p, "afk.sb.back"), " ", Lang.t(p, "afk.sb.kick", minutes));
    }

    private static long minutesLeft(Cell c) {
        return Math.max(1, (KICK_MS - (System.currentTimeMillis() - c.at()) + 59_999) / 60_000);
    }

    // ---------------------------------------------------------------- in and out

    private void tick() {
        long now = System.currentTimeMillis();
        seconds++;
        for (Player p : Bukkit.getOnlinePlayers()) {
            UUID u = p.getUniqueId();
            Cell c = jailed.get(u);
            if (c == null) {
                long at = last.computeIfAbsent(u, k -> now);
                if (now - at >= AFK_MS && canJail(p)) jail(p);
                continue;
            }
            if (!isJail(p.getWorld())) {
                // taken out some other way (staff teleport, a game's delayed send)
                jailed.remove(u);
                last.put(u, now);
                continue;
            }
            if (now - c.at() >= KICK_MS) {
                jailed.remove(u);
                last.remove(u);
                p.kick(Text.mm(Lang.t(p, "afk.kick")));
                continue;
            }
            if (seconds % 3 == 0) showTitle(p);
            p.sendActionBar(Text.mm(Lang.t(p, "afk.bar", minutesLeft(c))));
        }
    }

    /** Staff at work, builders and whoever is in the middle of a show stay where they are. */
    private boolean canJail(Player p) {
        return ready && !p.isDead() && p.getGameMode() != GameMode.CREATIVE
                && plugin.accounts().authenticated(p)
                && !plugin.duty().isOnDuty(p) && !plugin.devMode().isActive(p) && !plugin.buildMode().isActive(p) && !plugin.mapEdits().isActive(p)
                && !plugin.crates().inSession(p) && !plugin.victory().holds(p) && !plugin.lobbyTutorial().playing(p) && !plugin.bubble().tutorial().playing(p) && !plugin.watch().isWatching(p);
    }

    /** /afk: to the cell right away. */
    public void command(Player p) {
        if (jailed.containsKey(p.getUniqueId())) Lang.msg(p, "afk.already");
        else if (canJail(p)) jail(p);
        else Lang.msg(p, "afk.cant");
    }

    private void jail(Player p) {
        World w = p.getWorld();
        Place place = plugin.survival().isBubble(w) ? Place.BUBBLE : plugin.survival().isSurvival(w) ? Place.SURVIVAL
                : plugin.skyblock().isSkyblock(w) ? Place.SKYBLOCK
                : plugin.tycoon().isTycoon(w) ? Place.FACTORY
                : plugin.casino().isCasino(w) ? Place.CASINO : Place.LOBBY;
        Location back = plugin.lobby().isLobby(w) && !plugin.gameLobby().inside(p.getLocation()) && !plugin.busy(p) ? p.getLocation() : null;
        p.leaveVehicle();
        p.closeInventory();
        // the same way out as /lobby: saves survival and skyblock, leaves a running game properly
        plugin.toLobby(p);
        plugin.leaveQueues(p);
        plugin.cosmetics().stopMorph(p);

        ThreadLocalRandom r = ThreadLocalRandom.current();
        p.teleport(new Location(world, r.nextInt(-3, 4) + 0.5, FLOOR + 1, r.nextInt(-2, 3) + 0.5, 0f, 0f));
        jailed.put(p.getUniqueId(), new Cell(place, back, System.currentTimeMillis()));
        p.setGameMode(GameMode.ADVENTURE);
        p.getInventory().clear();
        for (PotionEffect e : p.getActivePotionEffects()) p.removePotionEffect(e.getType());
        p.playSound(p.getLocation(), Sound.BLOCK_IRON_DOOR_CLOSE, 1f, 0.7f);
        showTitle(p);
        Lang.msg(p, "afk.jailed");
        plugin.lobby().refreshSidebar(p);
    }

    /** Out of the cell: back where they were, or to the lobby. */
    private void release(Player p, boolean toLobby) {
        Cell c = jailed.remove(p.getUniqueId());
        if (c == null) return;
        last.put(p.getUniqueId(), System.currentTimeMillis());
        p.clearTitle();
        p.sendActionBar(Component.empty());
        plugin.lobby().sendToLobby(p, true);
        if (!toLobby) {
            switch (c.place()) {
                case SURVIVAL -> plugin.survival().enter(p);
                case BUBBLE -> plugin.survival().enterBubble(p);
                case SKYBLOCK -> plugin.skyblock().enter(p);
                case FACTORY -> plugin.tycoon().enter(p);
                case CASINO -> plugin.casino().enter(p);
                case LOBBY -> {
                    if (c.back() != null) p.teleport(c.back());
                }
            }
        }
        Lang.msg(p, "afk.back");
    }

    private void showTitle(Player p) {
        p.showTitle(Title.title(Text.mm(Lang.t(p, "afk.title")), Text.mm(Lang.t(p, "afk.sub")),
                Title.Times.times(Duration.ZERO, Duration.ofSeconds(4), Duration.ofMillis(500))));
    }

    /** Something the player did themselves. */
    private void active(Player p) {
        last.put(p.getUniqueId(), System.currentTimeMillis());
        Cell c = jailed.get(p.getUniqueId());
        if (c != null && System.currentTimeMillis() - c.at() >= GRACE_MS) release(p, false);
    }

    // ---------------------------------------------------------------- what counts as doing something

    @EventHandler
    public void onInput(PlayerInputEvent e) {
        active(e.getPlayer());
    }

    /** Only the head: water, pistons and vehicles move a player who is not there. */
    @EventHandler(priority = EventPriority.MONITOR)
    public void onMove(PlayerMoveEvent e) {
        Location a = e.getFrom(), b = e.getTo();
        if (Math.abs(a.getYaw() - b.getYaw()) > 0.1f || Math.abs(a.getPitch() - b.getPitch()) > 0.1f) active(e.getPlayer());
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onCommand(PlayerCommandPreprocessEvent e) {
        Player p = e.getPlayer();
        last.put(p.getUniqueId(), System.currentTimeMillis());
        if (!jailed.containsKey(p.getUniqueId())) return;
        String label = e.getMessage().substring(1).trim().split("\\s+")[0].toLowerCase();
        label = label.substring(label.indexOf(':') + 1);
        if (label.equals("afk")) return; // already in the cell: the command just says so
        if (LOBBY_COMMANDS.contains(label)) {
            e.setCancelled(true);
            release(p, true);
        } else release(p, false); // back first, the command then runs where they are used to it
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onChat(AsyncChatEvent e) {
        Player p = e.getPlayer();
        last.put(p.getUniqueId(), System.currentTimeMillis());
        if (jailed.containsKey(p.getUniqueId())) Bukkit.getScheduler().runTask(plugin, () -> {
            if (p.isOnline()) release(p, false);
        });
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onInteract(PlayerInteractEvent e) {
        if (isJail(e.getPlayer().getWorld())) e.setCancelled(true);
        active(e.getPlayer());
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onInteractEntity(PlayerInteractEntityEvent e) {
        if (isJail(e.getPlayer().getWorld())) e.setCancelled(true);
        active(e.getPlayer());
    }

    @EventHandler
    public void onClick(InventoryClickEvent e) {
        if (e.getWhoClicked() instanceof Player p) last.put(p.getUniqueId(), System.currentTimeMillis());
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onDrop(PlayerDropItemEvent e) {
        if (isJail(e.getPlayer().getWorld())) e.setCancelled(true);
        active(e.getPlayer());
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onDamage(EntityDamageEvent e) {
        if (isJail(e.getEntity().getWorld())) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onFood(FoodLevelChangeEvent e) {
        if (isJail(e.getEntity().getWorld())) e.setCancelled(true);
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent e) {
        last.put(e.getPlayer().getUniqueId(), System.currentTimeMillis());
    }

    /** Coming back later they start at the spawn like everyone else (see Lobby.onJoin). */
    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        last.remove(e.getPlayer().getUniqueId());
        jailed.remove(e.getPlayer().getUniqueId());
    }

    // ---------------------------------------------------------------- the cell

    /** A stone cell with a barred front, a corridor behind the bars and a little light through the back window. */
    private void build() {
        Random r = new Random(7);
        int minX = -7, maxX = 7, minZ = -6, maxZ = 9, ceil = FLOOR + 6;
        Material[] floor = {Material.COBBLED_DEEPSLATE, Material.COBBLED_DEEPSLATE, Material.DEEPSLATE_BRICKS, Material.CRACKED_DEEPSLATE_BRICKS, Material.MOSSY_COBBLESTONE};
        Material[] wall = {Material.STONE_BRICKS, Material.STONE_BRICKS, Material.CRACKED_STONE_BRICKS, Material.MOSSY_STONE_BRICKS};
        for (int x = minX; x <= maxX; x++) for (int z = minZ; z <= maxZ; z++) {
            set(x, FLOOR, z, floor[r.nextInt(floor.length)]);
            set(x, ceil, z, Material.DEEPSLATE_TILES);
            for (int y = FLOOR + 1; y < ceil; y++) {
                boolean edge = x == minX || x == maxX || z == minZ || z == maxZ;
                set(x, y, z, edge ? wall[r.nextInt(wall.length)] : Material.AIR);
            }
        }
        // the bars with the door in the middle
        for (int x = minX + 1; x < maxX; x++) for (int y = FLOOR + 1; y < ceil; y++) {
            if (x == 0 && y <= FLOOR + 2) continue;
            boolean west = !(x == 1 && y <= FLOOR + 2), east = !(x == -1 && y <= FLOOR + 2);
            data(x, y, 4, "minecraft:iron_bars[east=" + east + ",west=" + west + "]");
        }
        data(0, FLOOR + 1, 4, "minecraft:iron_door[half=lower,facing=north]");
        data(0, FLOOR + 2, 4, "minecraft:iron_door[half=upper,facing=north]");
        // the back window, lit from behind
        for (int x : new int[]{-2, -1, 1, 2}) for (int y = FLOOR + 3; y <= FLOOR + 4; y++) {
            data(x, y, minZ, "minecraft:iron_bars[east=" + (x == -2 || x == 1) + ",west=" + (x == -1 || x == 2) + "]");
            set(x, y, minZ - 1, Material.SEA_LANTERN);
        }
        // lamps
        set(0, ceil - 1, 0, Material.IRON_CHAIN);
        data(0, ceil - 2, 0, "minecraft:lantern[hanging=true]");
        for (int x : new int[]{-5, 0, 5}) data(x, ceil - 1, 7, "minecraft:soul_lantern[hanging=true]");
        // straw beds, a bucket corner, chains on the walls, bones and webs
        for (int z = -5; z <= -3; z++) for (int x = -6; x <= -5; x++) set(x, FLOOR + 1, z, Material.HAY_BLOCK);
        set(6, FLOOR + 1, -5, Material.CAULDRON);
        set(5, FLOOR + 1, -5, Material.BARREL);
        set(6, FLOOR + 1, -4, Material.BARREL);
        set(-6, FLOOR + 1, 3, Material.BONE_BLOCK);
        set(-5, FLOOR + 1, 3, Material.SKELETON_SKULL);
        set(6, FLOOR + 1, 3, Material.SKELETON_SKULL);
        for (int x : new int[]{-6, 6}) for (int y = ceil - 2; y < ceil; y++) set(x, y, 0, Material.IRON_CHAIN);
        for (int[] c : new int[][]{{-6, -5}, {6, -5}, {-6, 3}, {6, 3}, {-6, 8}, {6, 8}}) set(c[0], ceil - 1, c[1], Material.COBWEB);
    }

    private void set(int x, int y, int z, Material m) {
        world.getBlockAt(x, y, z).setType(m, false);
    }

    private void data(int x, int y, int z, String state) {
        world.getBlockAt(x, y, z).setBlockData(Bukkit.createBlockData(state), false);
    }
}
