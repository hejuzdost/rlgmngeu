package eu.theredline.core;

import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.HeightMap;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.TreeType;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerPortalEvent;
import org.bukkit.event.player.PlayerQuitEvent;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Survival extras: /tpa, homes, warps, /rtp and the spawn town with its big random-teleport
 * portal. Teleports wait 3 seconds (cancelled when you move). The spawn is protected.
 */
public final class SurvivalExtras implements Listener {
    private static final int SPAWN_RADIUS = 26, WARMUP_TICKS = 60;
    private final RedlineCore plugin;
    private final File file;
    private final Map<UUID, Map<String, Location>> homes = new HashMap<>();
    /** Homes in Bublina Survival are kept apart: each survival has its own. */
    private final Map<UUID, Map<String, Location>> bubbleHomes = new HashMap<>();
    private final Map<String, Location> warps = new LinkedHashMap<>();
    /** target -> (requester, here?, time) */
    private record Ask(UUID from, boolean here, long at) {}
    private final Map<UUID, Ask> asks = new HashMap<>();
    /** The command and the menu: once in 15 minutes. The portal in the spawn town only guards against walking through twice. */
    private static final long RTP_COOLDOWN_MS = 5 * 60_000L, PORTAL_COOLDOWN_MS = 10_000L;
    private final Map<UUID, Long> rtpCooldown = new HashMap<>(), portalCooldown = new HashMap<>();
    /** Players whose random spot is being looked for right now: one search (and one teleport) at a time. */
    private final Map<UUID, Long> searching = new java.util.concurrent.ConcurrentHashMap<>();
    private final Map<UUID, Long> tpaSent = new HashMap<>();
    private final Map<UUID, Integer> warmups = new HashMap<>();
    private Location spawnCentre;

    public SurvivalExtras(RedlineCore plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "survival/places.yml");
    }

    private World overworld() {
        return Bukkit.getWorld(Survival.WORLD);
    }

    private boolean bubble(Player p) {
        return plugin.survival().isBubble(p.getWorld());
    }

    private Map<UUID, Map<String, Location>> homesFor(Player p) {
        return bubble(p) ? bubbleHomes : homes;
    }

    public void start() {
        load();
        Bukkit.getScheduler().runTaskTimer(plugin, this::prepare, 400L, 40L);
        World w = overworld();
        if (w == null) return;
        removeSpawnTown(w);
    }

    // ---------------------------------------------------------------- storage

    private void load() {
        YamlConfiguration y = YamlConfiguration.loadConfiguration(file);
        loadHomes(y.getConfigurationSection("homes"), homes);
        loadHomes(y.getConfigurationSection("bubble-homes"), bubbleHomes);
        ConfigurationSection ws = y.getConfigurationSection("warps");
        if (ws != null) for (String n : ws.getKeys(false)) {
            Location l = ws.getLocation(n);
            if (l != null) warps.put(n, l);
        }
    }

    private static void loadHomes(ConfigurationSection h, Map<UUID, Map<String, Location>> into) {
        if (h != null) for (String u : h.getKeys(false)) {
            Map<String, Location> m = new LinkedHashMap<>();
            ConfigurationSection s = h.getConfigurationSection(u);
            for (String n : s.getKeys(false)) {
                Location l = s.getLocation(n);
                if (l != null) m.put(n, l);
            }
            into.put(UUID.fromString(u), m);
        }
    }

    private void save() {
        YamlConfiguration y = new YamlConfiguration();
        homes.forEach((u, m) -> m.forEach((n, l) -> y.set("homes." + u + "." + n, l)));
        bubbleHomes.forEach((u, m) -> m.forEach((n, l) -> y.set("bubble-homes." + u + "." + n, l)));
        warps.forEach((n, l) -> y.set("warps." + n, l));
        try {
            file.getParentFile().mkdirs();
            y.save(file);
        } catch (IOException e) {
            plugin.getLogger().warning("Could not save places.yml: " + e.getMessage());
        }
    }

    /** Bublina Survival starts over: its homes and warps go. */
    public int clearBubble() {
        int gone = bubbleHomes.values().stream().mapToInt(Map::size).sum();
        bubbleHomes.clear();
        readySpots.remove(Survival.B_WORLD);
        int warpsBefore = warps.size();
        warps.values().removeIf(l -> l.getWorld() == null || l.getWorld().getName().startsWith("bublina"));
        gone += warpsBefore - warps.size();
        save();
        return gone;
    }

    /** A player's homes moved with their account (see Accounts). */
    public void migrate(UUID from, UUID to) {
        Map<String, Location> m = homes.remove(from), b = bubbleHomes.remove(from);
        if (m != null) homes.put(to, m);
        if (b != null) bubbleHomes.put(to, b);
        if (m != null || b != null) save();
    }

    /** Every home and warp in this world, the very ones that are kept here (see Survival#resetEnd). */
    List<Location> placesIn(World w) {
        List<Location> out = new ArrayList<>();
        for (var all : List.of(homes, bubbleHomes)) for (var m : all.values()) for (Location l : m.values()) if (w.equals(l.getWorld())) out.add(l);
        for (Location l : warps.values()) if (w.equals(l.getWorld())) out.add(l);
        return out;
    }

    // ---------------------------------------------------------------- teleporting

    private boolean inSurvival(Player p) {
        if (plugin.survival().isSurvival(p.getWorld())) return true;
        Lang.msg(p, "claim.onlysurvival");
        return false;
    }

    /** /spawn: back to the survival spawn island (only while in survival; elsewhere /lobby is the way home). */
    public void spawn(Player p) {
        if (!plugin.survival().isSurvival(p.getWorld())) {
            Lang.msg(p, "spawn.notsurvival");
            return;
        }
        warmup(p, plugin.survival().spawnOf(p.getWorld()), "spawn.done");
    }

    /** Teleports after 3 seconds standing still (staff: instantly). */
    private void warmup(Player p, Location to, String doneKey, Object... args) {
        if (Rank.level(p) >= Rank.STAFF) {
            go(p, to, doneKey, args);
            return;
        }
        Integer old = warmups.remove(p.getUniqueId());
        if (old != null) Bukkit.getScheduler().cancelTask(old);
        Location from = p.getLocation().clone();
        Lang.msg(p, "tp.warmup", 3);
        int id = Bukkit.getScheduler().runTaskLater(plugin, () -> {
            warmups.remove(p.getUniqueId());
            if (!p.isOnline()) return;
            if (!p.getWorld().equals(from.getWorld()) || p.getLocation().distanceSquared(from) > 0.6) {
                Lang.msg(p, "tp.cancelled");
                return;
            }
            go(p, to, doneKey, args);
        }, WARMUP_TICKS).getTaskId();
        warmups.put(p.getUniqueId(), id);
    }

    private void go(Player p, Location to, String doneKey, Object... args) {
        // the player may have left survival meanwhile (they'd arrive with the wrong inventory)
        if (!p.isOnline() || !plugin.survival().sameRealm(p.getWorld(), to.getWorld())) return;
        to.getWorld().getChunkAtAsync(to).thenAccept(chunk -> {
            // and once more: far land takes a while to load, long enough for a /lobby. Teleported from there, they
            // would come with the lobby's things and those would be saved over their survival ones
            if (!p.isOnline() || p.isDead() || !plugin.survival().sameRealm(p.getWorld(), to.getWorld()) || !p.teleport(standing(to))) return;
            p.playSound(p.getLocation(), Sound.ENTITY_ENDERMAN_TELEPORT, 0.7f, 1.2f);
            p.getWorld().spawnParticle(Particle.PORTAL, p.getLocation().add(0, 1, 0), 40, .4, .8, .4, .3);
            if (doneKey != null) Lang.msg(p, doneKey, args);
        });
    }

    /** A home in an End that has been reset since may hang in the void: then the arrival platform. */
    private Location standing(Location to) {
        return to.getWorld().getEnvironment() == World.Environment.THE_END && !Survival.groundBelow(to) ? plugin.survival().endPlatform(to.getWorld()) : to;
    }

    // ---------------------------------------------------------------- tpa

    public void tpa(Player p, String[] args, boolean here) {
        if (!inSurvival(p)) return;
        if (args.length == 0) {
            Lang.msg(p, here ? "tpa.usage.here" : "tpa.usage");
            return;
        }
        Player t = Bukkit.getPlayerExact(args[0]);
        if (t == null || t.equals(p) || !plugin.survival().sameRealm(p.getWorld(), t.getWorld()) || plugin.duty().isOnDuty(t)) {
            Lang.msg(p, "tpa.notfound", args[0]);
            return;
        }
        Long last = tpaSent.get(p.getUniqueId());
        if (last != null && System.currentTimeMillis() - last < 10_000) {
            Lang.msg(p, "rtp.cooldown", (10_000 - (System.currentTimeMillis() - last)) / 1000 + 1);
            return;
        }
        tpaSent.put(p.getUniqueId(), System.currentTimeMillis());
        asks.put(t.getUniqueId(), new Ask(p.getUniqueId(), here, System.currentTimeMillis()));
        Lang.msg(p, "tpa.sent", t.getName());
        Lang.msg(t, here ? "tpa.received.here" : "tpa.received", p.getName());
        Sfx.play(t, Sfx.NOTIFY, 0.8f, 1f);
    }

    public void tpaccept(Player t, boolean accept) {
        Ask a = asks.remove(t.getUniqueId());
        Player from = a == null ? null : Bukkit.getPlayer(a.from());
        if (a == null || from == null || System.currentTimeMillis() - a.at() > 120_000
                || !plugin.survival().sameRealm(from.getWorld(), t.getWorld())) {
            Lang.msg(t, "tpa.none");
            return;
        }
        if (!accept) {
            Lang.msg(t, "tpa.denied.you");
            Lang.msg(from, "tpa.denied", t.getName());
            return;
        }
        Lang.msg(t, "tpa.accepted.you");
        Lang.msg(from, "tpa.accepted", t.getName());
        if (a.here()) warmup(t, from.getLocation(), "tpa.arrived", from.getName());
        else warmup(from, t.getLocation(), "tpa.arrived", t.getName());
    }

    // ---------------------------------------------------------------- homes

    private int maxHomes(Player p) {
        int lvl = Rank.level(p);
        if (lvl >= Rank.STAFF) return 10;
        return switch (Rank.of(p)) {
            case VIP -> 4;
            case VIP_PLUS, YOUTUBER, STREAMER -> 6;
            default -> 2;
        };
    }

    public void setHome(Player p, String[] args) {
        if (!inSurvival(p)) return;
        String name = args.length > 0 ? args[0].toLowerCase() : "home";
        if (!name.matches("[a-z0-9_]{1,16}")) {
            Lang.msg(p, "home.badname");
            return;
        }
        Map<String, Location> m = homesFor(p).computeIfAbsent(p.getUniqueId(), k -> new LinkedHashMap<>());
        if (!m.containsKey(name) && m.size() >= maxHomes(p)) {
            Lang.msg(p, "home.limit", maxHomes(p));
            return;
        }
        m.put(name, p.getLocation());
        save();
        Lang.msg(p, "home.set", name);
    }

    public void home(Player p, String[] args) {
        if (!inSurvival(p)) return;
        Map<String, Location> m = homesFor(p).getOrDefault(p.getUniqueId(), Map.of());
        if (args.length == 0 && m.size() != 1) {
            homesMenu(p);
            return;
        }
        String name = args.length > 0 ? args[0].toLowerCase() : m.keySet().iterator().next();
        Location l = m.get(name);
        if (l == null || l.getWorld() == null) {
            Lang.msg(p, "home.unknown", name);
            return;
        }
        warmup(p, l, "home.tp", name);
    }

    public void delHome(Player p, String[] args) {
        Map<String, Location> m = homesFor(p).get(p.getUniqueId());
        String name = args.length > 0 ? args[0].toLowerCase() : "home";
        if (m == null || m.remove(name) == null) {
            Lang.msg(p, "home.unknown", name);
            return;
        }
        save();
        Lang.msg(p, "home.deleted", name);
    }

    public void homesMenu(Player p) {
        if (!inSurvival(p)) return;
        Map<String, Location> m = homesFor(p).getOrDefault(p.getUniqueId(), Map.of());
        Menu menu = Menu.paint(p, 3, Lang.t(p, "home.title", m.size(), maxHomes(p)));
        int slot = 10;
        for (var e : m.entrySet()) {
            Location l = e.getValue();
            menu.set(slot++, Items.make(Material.RED_BED, "<gold><bold>" + e.getKey(), Lang.lines(p, "home.lore",
                    l.getWorld() == null ? "?" : l.getWorld().getName(), l.getBlockX(), l.getBlockY(), l.getBlockZ())), ev -> {
                p.closeInventory();
                if (ev.getClick().isRightClick()) delHome(p, new String[]{e.getKey()});
                else warmup(p, l, "home.tp", e.getKey());
            });
            if (slot == 17) break;
        }
        if (m.isEmpty()) menu.set(13, Menu.none(Lang.t(p, "home.none")));
        menu.fill(Material.GRAY_STAINED_GLASS_PANE);
        p.openInventory(menu.getInventory());
    }

    // ---------------------------------------------------------------- warps

    public void warp(Player p, String[] args) {
        if (!inSurvival(p)) return;
        if (args.length > 0) {
            Location l = warps.get(args[0].toLowerCase());
            if (args[0].equalsIgnoreCase("spawn")) l = plugin.survival().spawnOf(p.getWorld());
            if (l == null || !plugin.survival().sameRealm(p.getWorld(), l.getWorld())) {
                Lang.msg(p, "warp.unknown", args[0]);
                return;
            }
            warmup(p, l, "warp.tp", args[0].toLowerCase());
            return;
        }
        Menu m = Menu.paint(p, 3, Lang.t(p, "warp.title"));
        m.set(10, Items.make(Material.LODESTONE, "<green><bold>Spawn", Lang.lines(p, "warp.lore.spawn")), e -> {
            p.closeInventory();
            warmup(p, plugin.survival().spawnOf(p.getWorld()), "warp.tp", "spawn");
        });
        m.set(11, Items.make(Material.ENDER_EYE, Lang.t(p, "rtp.item"), Lang.lines(p, "rtp.lore")), e -> {
            p.closeInventory();
            rtp(p, false);
        });
        int slot = 12;
        for (var e : warps.entrySet()) {
            if (slot > 16) break;
            Location l = e.getValue();
            if (!plugin.survival().sameRealm(p.getWorld(), l.getWorld())) continue;
            m.set(slot++, Items.make(Material.OAK_SIGN, "<aqua><bold>" + e.getKey(), Lang.lines(p, "warp.lore", l.getBlockX(), l.getBlockY(), l.getBlockZ())), ev -> {
                p.closeInventory();
                warmup(p, l, "warp.tp", e.getKey());
            });
        }
        m.fill(Material.GRAY_STAINED_GLASS_PANE);
        p.openInventory(m.getInventory());
    }

    public void setWarp(Player p, String[] args, boolean delete) {
        if (Rank.level(p) < Rank.ADMINISTRATOR) {
            Lang.msg(p, "cmd.noperm");
            return;
        }
        if (args.length == 0 || !args[0].toLowerCase().matches("[a-z0-9_]{1,16}")) {
            Lang.msg(p, "warp.usage");
            return;
        }
        String n = args[0].toLowerCase();
        if (delete) warps.remove(n);
        else {
            if (!inSurvival(p)) return;
            warps.put(n, p.getLocation());
        }
        save();
        Lang.msg(p, delete ? "warp.deleted" : "warp.set", n);
    }

    // ---------------------------------------------------------------- random teleport

    public void rtp(Player p, boolean portal) {
        if (!inSurvival(p)) return;
        long now = System.currentTimeMillis();
        // still looking for the last one (standing in the portal sends a request with every step): nothing new
        if (now - searching.getOrDefault(p.getUniqueId(), 0L) < 30_000L) return;
        Map<UUID, Long> used = portal ? portalCooldown : rtpCooldown;
        long wait = used.getOrDefault(p.getUniqueId(), 0L) + (portal ? PORTAL_COOLDOWN_MS : RTP_COOLDOWN_MS) - now;
        // the team may skip the wait of /rtp, never the portal's (that is what fired it again and again)
        if (wait > 0 && (portal || Rank.level(p) < Rank.STAFF)) {
            long seconds = wait / 1000 + 1;
            if (!portal) Lang.msg(p, "rtp.cooldown.long", seconds / 60, seconds % 60);
            return;
        }
        used.put(p.getUniqueId(), now);
        searching.put(p.getUniqueId(), now);
        World w = bubble(p) ? Bukkit.getWorld(Survival.B_WORLD) : overworld();
        int[] ready = w == null ? null : pollReady(w);
        if (ready == null) Lang.msg(p, "rtp.searching");
        find(p, w, ready, 0);
    }

    /** Looks at a prepared chunk (or, when there is none, at random ones) until one has a safe spot. */
    private void find(Player p, World w, int[] ready, int attempt) {
        if (w == null || attempt >= 10 || !p.isOnline()) {
            searching.remove(p.getUniqueId());
            if (!p.isOnline()) return;
            Lang.msg(p, "rtp.failed");
            // nowhere found: this one doesn't count, they may try again
            rtpCooldown.remove(p.getUniqueId());
            return;
        }
        int[] c = ready != null ? ready : randomChunk(w);
        // urgent: a player is waiting, so this chunk goes before everything else being generated
        w.getChunkAtAsync(c[0], c[1], true, true).whenComplete((chunk, err) -> {
            Location to = err != null || chunk == null ? null : safeSpot(w, c[0], c[1]);
            if (to == null) {
                find(p, w, pollReady(w), attempt + 1);
                return;
            }
            to.setYaw(p.getLocation().getYaw());
            go(p, to, "rtp.done", to.getBlockX(), to.getBlockZ());
            // the portal's wait starts again once they have arrived, so walking on in it doesn't fire it again
            portalCooldown.put(p.getUniqueId(), System.currentTimeMillis());
            searching.remove(p.getUniqueId());
        });
    }

    /** A random chunk 400-4000 blocks from spawn. Seas and rivers are skipped by the seed's biome map, which needs no chunk. */
    private static int[] randomChunk(World w) {
        ThreadLocalRandom r = ThreadLocalRandom.current();
        Location s = w.getSpawnLocation();
        var biomes = w.vanillaBiomeProvider();
        int x = 0, z = 0;
        for (int i = 0; i < 40; i++) {
            double a = r.nextDouble() * Math.PI * 2, d = 400 + r.nextDouble() * 3600;
            x = (int) (s.getX() + Math.cos(a) * d) >> 4;
            z = (int) (s.getZ() + Math.sin(a) * d) >> 4;
            String b = biomes.getBiome(w, (x << 4) + 8, w.getSeaLevel(), (z << 4) + 8).getKey().getKey();
            if (!b.contains("ocean") && !b.contains("river")) break;
        }
        return new int[]{x, z};
    }

    /** Dry, solid, unclaimed ground with room to stand, anywhere in the (loaded) chunk; null when there is none. */
    private Location safeSpot(World w, int cx, int cz) {
        int start = ThreadLocalRandom.current().nextInt(256);
        for (int i = 0; i < 256; i++) {
            int k = (start + i * 37) & 255, x = (cx << 4) + (k & 15), z = (cz << 4) + (k >> 4);
            Block top = w.getHighestBlockAt(x, z, HeightMap.MOTION_BLOCKING_NO_LEAVES);
            Material m = top.getType();
            if (!m.isSolid() || top.getY() < w.getSeaLevel() - 2 || m == Material.MAGMA_BLOCK || m == Material.CACTUS
                    || m == Material.POWDER_SNOW || m == Material.CAMPFIRE || org.bukkit.Tag.LOGS.isTagged(m)) continue;
            Block feet = top.getRelative(0, 1, 0), head = top.getRelative(0, 2, 0);
            if (!feet.isPassable() || feet.isLiquid() || !head.isPassable() || head.isLiquid()) continue;
            Location to = top.getLocation().add(0.5, 1, 0.5);
            if (plugin.claims().at(to) == null) return to;
        }
        return null;
    }

    // Generating new land takes seconds, so a few places are always prepared ahead, with the land around them.
    private static final int READY = 5, READY_RADIUS = 4, READY_AT_ONCE = 4;
    private static final long READY_PAUSE_MS = 20_000L;
    /** World name -> chunks prepared for the next random teleports (main thread only). */
    private final Map<String, java.util.ArrayDeque<int[]>> readySpots = new HashMap<>();
    /** When the place being prepared was begun (0 = none); given up after 3 minutes, so a lost chunk never stops it for good. */
    private long preparing;
    private long prepareAfter;

    private int[] pollReady(World w) {
        var q = readySpots.get(w.getName());
        int[] c = q == null ? null : q.poll();
        // the land around the player who has just gone there comes first, the next place waits a moment
        if (c != null) prepareAfter = System.currentTimeMillis() + READY_PAUSE_MS;
        return c;
    }

    /** Every 2 seconds: when the server has time to spare and a world is short of prepared places, makes one. */
    private void prepare() {
        // generating land takes the only chunk thread: not while the first players after a start are loading the lobby
        if (!plugin.lobby().settledIn()) return;
        long now = System.currentTimeMillis();
        if (now - preparing < 180_000L || now < prepareAfter || Bukkit.getTPS()[0] < 18.5) return;
        // someone is waiting for a place right now: theirs first
        if (searching.values().stream().anyMatch(t -> now - t < 30_000L)) return;
        World w = null;
        int least = READY;
        for (World o : new World[]{overworld(), Bukkit.getWorld(Survival.B_WORLD)}) {
            if (o == null) continue;
            int n = readySpots.computeIfAbsent(o.getName(), k -> new java.util.ArrayDeque<>()).size();
            if (n < least) {
                least = n;
                w = o;
            }
        }
        if (w == null) return;
        World world = w;
        int[] c = randomChunk(world);
        preparing = now;
        world.getChunkAtAsync(c[0], c[1], true).whenComplete((chunk, err) -> {
            if (err != null || chunk == null || safeSpot(world, c[0], c[1]) == null) {
                preparing = 0;
                return;
            }
            java.util.ArrayDeque<int[]> around = new java.util.ArrayDeque<>();
            for (int x = -READY_RADIUS; x <= READY_RADIUS; x++) for (int z = -READY_RADIUS; z <= READY_RADIUS; z++)
                if (x != 0 || z != 0) around.add(new int[]{c[0] + x, c[1] + z});
            int[] left = {around.size()};
            for (int i = 0; i < READY_AT_ONCE; i++) prepareNext(world, c, around, left);
        });
    }

    private void prepareNext(World w, int[] centre, java.util.ArrayDeque<int[]> around, int[] left) {
        int[] c = around.poll();
        if (c == null) return;
        w.getChunkAtAsync(c[0], c[1], true).whenComplete((chunk, err) -> {
            if (--left[0] == 0) {
                readySpots.computeIfAbsent(w.getName(), k -> new java.util.ArrayDeque<>()).add(centre);
                preparing = 0;
            } else {
                // a tick later: already generated chunks would come back at once, all in one tick
                Bukkit.getScheduler().runTask(plugin, () -> prepareNext(w, centre, around, left));
            }
        });
    }

    // ---------------------------------------------------------------- the spawn town

    /** The old spawn town in the survival world (replaced by the spawn island) is turned back into grass, once. */
    private void removeSpawnTown(World w) {
        var pdc = w.getPersistentDataContainer();
        var built = new org.bukkit.NamespacedKey(plugin, "spawn_town_version");
        var removed = new org.bukkit.NamespacedKey(plugin, "spawn_town_removed");
        if (!pdc.has(built) || pdc.has(removed)) return;
        Location s = w.getSpawnLocation();
        int cx = s.getBlockX(), cz = s.getBlockZ() - 6, y = s.getBlockY() - 1;
        for (int x = cx - SPAWN_RADIUS - 1; x <= cx + SPAWN_RADIUS + 1; x++) for (int z = cz - SPAWN_RADIUS - 1; z <= cz + SPAWN_RADIUS + 1; z++) {
            if (Math.hypot(x - cx, z - cz) > SPAWN_RADIUS + 0.5) continue;
            if (plugin.claims().at(new Location(w, x, y, z)) != null) continue;
            for (int yy = y + 1; yy <= y + 15; yy++) put(w, x, yy, z, "air");
            put(w, x, y, z, "grass_block");
            put(w, x, y - 1, z, "dirt");
        }
        w.setSpawnLocation(cx, y + 1, cz);
        pdc.set(removed, org.bukkit.persistence.PersistentDataType.INTEGER, 1);
        w.save();
        plugin.getLogger().info("Removed the old survival spawn town");
    }

    private void put(World w, int x, int y, int z, String s) {
        w.getBlockAt(x, y, z).setBlockData(Bukkit.createBlockData("minecraft:" + s), false);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        asks.remove(e.getPlayer().getUniqueId());
        Integer id = warmups.remove(e.getPlayer().getUniqueId());
        if (id != null) Bukkit.getScheduler().cancelTask(id);
    }

    public List<String> warpNames() {
        return new ArrayList<>(warps.keySet());
    }
}
