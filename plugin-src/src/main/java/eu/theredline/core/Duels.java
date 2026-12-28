package eu.theredline.core;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.GameMode;
import org.bukkit.GameRules;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.WorldCreator;
import org.bukkit.attribute.Attribute;
import org.bukkit.block.Block;
import org.bukkit.block.BlockState;
import org.bukkit.block.data.BlockData;
import org.bukkit.command.CommandSender;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Item;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.entity.TextDisplay;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockFromToEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityRegainHealthEvent;
import org.bukkit.event.entity.EntitySpawnEvent;
import org.bukkit.event.entity.FoodLevelChangeEvent;
import org.bukkit.event.entity.PotionSplashEvent;
import org.bukkit.event.entity.ProjectileLaunchEvent;
import org.bukkit.event.player.PlayerBucketEmptyEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerFishEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.inventory.meta.LeatherArmorMeta;
import org.bukkit.inventory.meta.PotionMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.potion.PotionType;
import org.bukkit.util.Transformation;
import org.joml.AxisAngle4f;
import org.joml.Vector3f;

import java.io.File;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.time.Duration;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Random;
import java.util.Set;
import java.util.UUID;

/**
 * Duels: 1v1 in twelve modes, most of them in 1.7 or 1.9+ combat (the modern ones only in 1.9+), unranked or ranked (ELO), from a queue or a
 * challenge (/duel &lt;player&gt;). Everything lives in one world "duels": the lobby (SUMO.schem) in the
 * middle, one copy of every arena, and copies of a PvP arena for Mini UHC, where players build.
 * Many matches share one arena: players of other matches, their arrows, potions and items are hidden.
 */
public final class Duels implements Listener {
    public static final String WORLD = "duels";
    private static final int VERSION = 1, GROUND = 100, LOBBY_Y = 150;

    public enum Mode {
        SUMO("Sumo", Material.SLIME_BALL, false), NODEBUFF("Pot PvP", Material.SPLASH_POTION, false), COMBO("Combo", Material.PUFFERFISH, false),
        CLASSIC("Classic", Material.IRON_SWORD, false), BOXING("Boxing", Material.DIAMOND_CHESTPLATE, false), GAPPLE("Gapple", Material.GOLDEN_APPLE, false),
        ARCHER("Archer", Material.BOW, false), MINI_UHC("Mini UHC", Material.GOLDEN_APPLE, true),
        NETHERITE("Netherite", Material.NETHERITE_CHESTPLATE, false, true), MACE("Mace", Material.MACE, false, true),
        SPLEEF("Spleef", Material.DIAMOND_SHOVEL, false, true), BOW_SPLEEF("Bow Spleef", Material.SPECTRAL_ARROW, false, true);

        public final String name;
        final Material icon;
        /** Made for 1.9+ combat (axes and shields, the mace, no fighting at all): no choice of style. */
        final boolean modernOnly;

        Mode(String name, Material icon, boolean build, boolean modernOnly) {
            this.name = name;
            this.icon = icon;
            this.build = build;
            this.modernOnly = modernOnly;
        }

        /** The floor is the enemy: a round snow arena of its own, nobody gets hurt, falling through loses. */
        boolean spleef() {
            return this == SPLEEF || this == BOW_SPLEEF;
        }

        public Material icon() { return icon; }
        /** Players build: each match gets its own copy of the arena. */
        final boolean build;

        Mode(String name, Material icon, boolean build) {
            this(name, icon, build, false);
        }

        String key() {
            return name().toLowerCase();
        }
    }

    /** One arena on the map: where it is, the two spawns and how low you may fall. */
    private record Arena(String name, Location a, Location b, double minY) {}

    private record QueueKey(Mode mode, boolean old, boolean ranked) {}

    private final class Match {
        final int id;
        final Mode mode;
        final boolean old, ranked;
        final UUID a, b;
        final Arena arena;
        final int slot;
        final long started = System.currentTimeMillis();
        final Map<UUID, Integer> hits = new HashMap<>();
        final Map<Long, BlockData> changed = new HashMap<>();
        int countdown = 3;
        boolean over;
        /** A match against the AI: the bot (its mannequin's id is {@code b}); never ranked, no ELO. */
        DuelBot bot;
        /** The chunk kept loaded for the bot's spawn; whether its player has been shown it. */
        org.bukkit.Chunk botChunk;
        boolean botShown;

        Match(int id, Mode mode, boolean old, boolean ranked, UUID a, UUID b, Arena arena, int slot) {
            this.id = id;
            this.mode = mode;
            this.old = old;
            this.ranked = ranked;
            this.a = a;
            this.b = b;
            this.arena = arena;
            this.slot = slot;
        }

        UUID other(UUID u) {
            return u.equals(a) ? b : a;
        }

        List<Player> online() {
            List<Player> l = new ArrayList<>();
            for (UUID u : List.of(a, b)) {
                Player p = Bukkit.getPlayer(u);
                if (p != null) l.add(p);
            }
            return l;
        }
    }

    private final RedlineCore plugin;
    /** Admin tests of the AI (/duel aitest). */
    private final DuelSpar spar;
    private final Random rnd = new Random();
    private World world;
    private Location lobby;
    private final Map<QueueKey, LinkedHashSet<UUID>> queues = new LinkedHashMap<>();
    private final Map<UUID, Match> matches = new HashMap<>();
    private final List<Arena> pvpArenas = new ArrayList<>(), sumoArenas = new ArrayList<>();
    /** Mini UHC copies: slot -> arena (null while free). */
    private final Map<Integer, Arena> buildSlots = new HashMap<>();
    private final Set<Integer> busySlots = new java.util.HashSet<>();
    /** Pending challenges: target -> (challenger, mode, old). */
    private final Map<UUID, Object[]> challenges = new HashMap<>();
    private int nextMatch = 1;
    /** The mode stations and the hall of fame south of the plaza. */
    private DuelsHall hall;

    public Duels(RedlineCore plugin) {
        this.plugin = plugin;
        this.spar = new DuelSpar(plugin);
        for (Mode m : Mode.values()) for (boolean old : new boolean[]{true, false}) for (boolean r : new boolean[]{false, true})
            queues.put(new QueueKey(m, old, r), new LinkedHashSet<>());
    }

    // ---------------------------------------------------------------- the world

    /**
     * The maps (built from code by {@link DuelsMaps}): the standard arenas side by side from MAPS_X, the sumo platforms
     * after them, the Mini UHC copies (players build in them) in a row at UHC_Z. Built once per MAPS_VERSION. (The old
     * schematic arenas at x 1000-3000 are still in the world, but nothing sends anyone there any more.)
     */
    private static final int MAPS_X = 20000, MAPS_STEP = 400, UHC_Z = 3000, MAPS_VERSION = 1, BUILD_SLOTS = 6;
    /** Spleef arenas: built afresh for every match, each in its own slot (numbered from 100, next to the Mini UHC slots). */
    private static final int SPLEEF_X = 6000, SPLEEF_STEP = 100, SPLEEF_R = 12, SPLEEF_Y = 100, SPLEEF_SLOTS = 6, SPLEEF_BASE = 100;

    public void start() {
        world = new WorldCreator(MapEdits.restore(WORLD)).generator(new VoidGenerator()).generateStructures(false).createWorld();
        world.setGameRule(GameRules.ADVANCE_TIME, false);
        world.setGameRule(GameRules.ADVANCE_WEATHER, false);
        world.setGameRule(GameRules.SPAWN_MOBS, false);
        world.setGameRule(GameRules.SPAWN_MONSTERS, false);
        world.setGameRule(GameRules.SPAWN_PHANTOMS, false);
        world.setGameRule(GameRules.SPAWN_PATROLS, false);
        world.setGameRule(GameRules.SPAWN_WANDERING_TRADERS, false);
        world.setGameRule(GameRules.SHOW_DEATH_MESSAGES, false);
        world.setGameRule(GameRules.SHOW_ADVANCEMENT_MESSAGES, false);
        world.setGameRule(GameRules.KEEP_INVENTORY, true);
        world.setGameRule(GameRules.IMMEDIATE_RESPAWN, true);
        world.setGameRule(GameRules.RANDOM_TICK_SPEED, 0);
        world.setGameRule(GameRules.FIRE_SPREAD_RADIUS_AROUND_PLAYER, 0);
        world.setTime(6000);
        world.setStorm(false);
        NamespacedKey key = new NamespacedKey(plugin, "duels_version");
        Integer built = world.getPersistentDataContainer().get(key, PersistentDataType.INTEGER);
        if (built == null || built != VERSION) {
            plugin.getLogger().info("Building the Duels world (lobby)...");
            paste("duels/lobby.schem", 0, 0, () -> {
                world.getPersistentDataContainer().set(key, PersistentDataType.INTEGER, VERSION);
                world.save();
                plugin.getLogger().info("Duels world built.");
                Bukkit.getScheduler().runTaskLater(plugin, this::setupArenas, 40L);
            });
        } else Bukkit.getScheduler().runTaskLater(plugin, this::setupArenas, 40L);
        Bukkit.getScheduler().runTaskTimer(plugin, this::second, 20L, 20L);
        Bukkit.getScheduler().runTaskTimer(plugin, this::botTick, 1L, 1L);
        spar.start();
        // ranked queues are matched again every 2 seconds: the rank gap allowed grows while players wait
        Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            for (QueueKey k : new ArrayList<>(queues.keySet())) if (k.ranked() && queues.get(k).size() >= 2) tryMatch(k);
        }, 40L, 40L);
    }

    private void paste(String resource, int cx, int cz, Runnable done) {
        File f = plugin.cache(resource.replace('/', '_'));
        try (InputStream in = plugin.getResource(resource)) {
            if (in == null) {
                plugin.getLogger().warning("Missing " + resource + " in the plugin jar");
                done.run();
                return;
            }
            Files.copy(in, f.toPath(), StandardCopyOption.REPLACE_EXISTING);
            Schematic sc = Schematic.load(f);
            sc.paste(plugin, world, cx - sc.width / 2, GROUND + sc.offset[1], cz - sc.length / 2, false, done);
        } catch (Exception e) {
            plugin.getLogger().warning("Could not paste " + resource + ": " + e);
            done.run();
        }
    }

    /** First standable spot going down from the top at (x, z): solid ground (not barrier) with air above. */
    private Location ground(int x, int z, float yaw, int from) {
        for (int y = from; y > 0; y--) {
            Block b = world.getBlockAt(x, y, z);
            Material m = b.getType();
            if (m.isSolid() && m != Material.BARRIER && !m.name().contains("GLASS") && world.getBlockAt(x, y + 1, z).isPassable() && world.getBlockAt(x, y + 2, z).isPassable())
                return new Location(world, x + 0.5, y + 1, z + 0.5, yaw, 0);
        }
        return new Location(world, x + 0.5, GROUND + 1, z + 0.5, yaw, 0);
    }

    /** A map's arena where its copy stands (middle at ox, oz): its two spawns facing each other. */
    private Arena arena(DuelsMaps.Def d, int ox, int oz) {
        Location a = new Location(world, ox + d.ax() + 0.5, DuelsMaps.FLOOR + 1, oz + 0.5, -90, 0);
        Location b = new Location(world, ox + d.bx() + 0.5, DuelsMaps.FLOOR + 1, oz + 0.5, 90, 0);
        return new Arena(d.name(), a, b, d.minY());
    }

    /** Key of an arena in duels-arenas.yml (spawn edits, switched off): by the map's id, so it never lands on another map. */
    private static String ek(String kind, int i) {
        List<DuelsMaps.Def> l = kind.equals("sumo") ? DuelsMaps.SUMO : DuelsMaps.STANDARD;
        return kind + ":" + (i < l.size() ? l.get(i).id() : String.valueOf(i));
    }

    private void setupArenas() {
        lobby = ground(0, 0, 0, 300);
        world.setSpawnLocation(lobby);
        if (hall == null) {
            hall = new DuelsHall(plugin, this);
            hall.build(world, hall::spawn);
        }
        buildMaps(() -> {
            pvpArenas.clear();
            sumoArenas.clear();
            autoPvp.clear();
            autoSumo.clear();
            for (int i = 0; i < DuelsMaps.STANDARD.size(); i++) autoPvp.add(arena(DuelsMaps.STANDARD.get(i), MAPS_X + i * MAPS_STEP, 0));
            for (int i = 0; i < DuelsMaps.SUMO.size(); i++) autoSumo.add(arena(DuelsMaps.SUMO.get(i), MAPS_X + (DuelsMaps.STANDARD.size() + i) * MAPS_STEP, 0));
            loadEdits();
            for (int i = 0; i < autoPvp.size(); i++) pvpArenas.add(edited("pvp", i, autoPvp.get(i)));
            for (int i = 0; i < autoSumo.size(); i++) sumoArenas.add(edited("sumo", i, autoSumo.get(i)));
            buildSlots.clear();
            plugin.getLogger().info("Duels: lobby at " + lobby.toVector() + ", " + pvpArenas.size() + " PvP arenas, " + sumoArenas.size() + " sumo arenas");
        });
    }

    /**
     * Lays the maps once per MAPS_VERSION: every standard map, both sumo platforms and the six Mini UHC copies. Each map
     * is worked out off the main thread, then laid 10 000 blocks a tick; matches can start only when all are done.
     * (A new MAPS_VERSION must move MAPS_X or UHC_Z: maps are laid over the void, not over old maps.)
     */
    private void buildMaps(Runnable done) {
        NamespacedKey key = new NamespacedKey(plugin, "duels_maps");
        Integer have = world.getPersistentDataContainer().get(key, PersistentDataType.INTEGER);
        if (have != null && have == MAPS_VERSION) {
            done.run();
            return;
        }
        // id, x, z of every copy to lay
        List<Object[]> jobs = new ArrayList<>();
        for (int i = 0; i < DuelsMaps.STANDARD.size(); i++) jobs.add(new Object[]{DuelsMaps.STANDARD.get(i).id(), MAPS_X + i * MAPS_STEP, 0});
        for (int i = 0; i < DuelsMaps.SUMO.size(); i++) jobs.add(new Object[]{DuelsMaps.SUMO.get(i).id(), MAPS_X + (DuelsMaps.STANDARD.size() + i) * MAPS_STEP, 0});
        for (int s = 0; s < BUILD_SLOTS; s++) jobs.add(new Object[]{DuelsMaps.STANDARD.get(s % DuelsMaps.STANDARD.size()).id(), MAPS_X + s * MAPS_STEP, UHC_Z});
        plugin.getLogger().info("Duels: building " + jobs.size() + " map copies...");
        Map<String, BlockData> states = new HashMap<>();
        java.util.concurrent.CompletableFuture<List<Object[]>>[] next = new java.util.concurrent.CompletableFuture[1];
        java.util.function.Function<Object[], java.util.concurrent.CompletableFuture<List<Object[]>>> work = j -> java.util.concurrent.CompletableFuture.supplyAsync(() -> {
            List<Object[]> blocks = new ArrayList<>();
            int ox = (int) j[1], oz = (int) j[2];
            DuelsMaps.build((String) j[0], (x, y, z, b) -> blocks.add(new Object[]{ox + x, y, oz + z, b}));
            return blocks;
        });
        int[] job = {0}, pos = {0};
        next[0] = work.apply(jobs.get(0));
        List<Object[]>[] current = new List[1];
        Bukkit.getScheduler().runTaskTimer(plugin, task -> {
            if (current[0] == null) {
                if (!next[0].isDone()) return;
                try {
                    current[0] = next[0].join();
                } catch (Exception e) {
                    plugin.getLogger().warning("Duels: could not work out map " + jobs.get(job[0])[0] + ": " + e);
                    current[0] = List.of();
                }
                pos[0] = 0;
                if (job[0] + 1 < jobs.size()) next[0] = work.apply(jobs.get(job[0] + 1));
            }
            List<Object[]> blocks = current[0];
            int end = Math.min(blocks.size(), pos[0] + 10_000);
            for (int i = pos[0]; i < end; i++) {
                Object[] b = blocks.get(i);
                BlockData bd = states.computeIfAbsent((String) b[3], s -> {
                    try {
                        return Bukkit.createBlockData("minecraft:" + s);
                    } catch (IllegalArgumentException e) {
                        plugin.getLogger().warning("Duels maps: unknown block " + s);
                        return null;
                    }
                });
                if (bd != null) world.getBlockAt((int) b[0], (int) b[1], (int) b[2]).setBlockData(bd, false);
            }
            pos[0] = end;
            if (end < blocks.size()) return;
            plugin.getLogger().info("Duels: laid " + jobs.get(job[0])[0] + " at " + jobs.get(job[0])[1] + " " + jobs.get(job[0])[2] + " (" + blocks.size() + " blocks)");
            current[0] = null;
            job[0]++;
            if (job[0] < jobs.size()) return;
            task.cancel();
            world.getPersistentDataContainer().set(key, PersistentDataType.INTEGER, MAPS_VERSION);
            world.save();
            plugin.getLogger().info("Duels: all maps built.");
            done.run();
        }, 1L, 1L);
    }

    // ---------------------------------------------------------------- the arena editor (/admin -> Minigame editing)

    /** The arenas as built (automatic spawns), the saved spawns ("pvp:0" -> a, b) and the switched-off arenas. */
    private final List<Arena> autoPvp = new ArrayList<>(), autoSumo = new ArrayList<>();
    private final Map<String, String[]> spawnEdits = new HashMap<>();
    private final Set<String> arenasOff = new java.util.HashSet<>();
    /** Admins in the editor: the spawns are marked with particles round them. */
    private final Set<UUID> spawnEditors = new java.util.HashSet<>();

    private File editsFile() {
        return new File(plugin.getDataFolder(), "duels-arenas.yml");
    }

    private void loadEdits() {
        spawnEdits.clear();
        arenasOff.clear();
        var y = org.bukkit.configuration.file.YamlConfiguration.loadConfiguration(editsFile());
        var sec = y.getConfigurationSection("spawns");
        if (sec != null) for (String k : sec.getKeys(false)) {
            String a = sec.getString(k + ".a"), b = sec.getString(k + ".b");
            if (a != null && b != null) spawnEdits.put(k.replace('_', ':'), new String[]{a, b});
        }
        for (String k : y.getStringList("off")) arenasOff.add(k);
    }

    private void saveEdits() {
        var y = new org.bukkit.configuration.file.YamlConfiguration();
        y.options().setHeader(List.of("Duels arenas edited in game (/admin -> Minigame editing -> Duels arenas): spawns x,y,z,yaw,pitch and switched-off arenas."));
        spawnEdits.forEach((k, v) -> {
            y.set("spawns." + k.replace(':', '_') + ".a", v[0]);
            y.set("spawns." + k.replace(':', '_') + ".b", v[1]);
        });
        y.set("off", new ArrayList<>(arenasOff));
        try {
            y.save(editsFile());
        } catch (java.io.IOException e) {
            plugin.getLogger().warning("Could not save duels-arenas.yml: " + e.getMessage());
        }
    }

    private static String fmt(Location l) {
        return String.format(java.util.Locale.ROOT, "%.2f,%.2f,%.2f,%.1f,%.1f", l.getX(), l.getY(), l.getZ(), l.getYaw(), l.getPitch());
    }

    private Location parse(String s) {
        try {
            String[] p = s.split(",");
            return new Location(world, Double.parseDouble(p[0]), Double.parseDouble(p[1]), Double.parseDouble(p[2]), Float.parseFloat(p[3]), Float.parseFloat(p[4]));
        } catch (RuntimeException e) {
            return null;
        }
    }

    /** The arena with its saved spawns (if any); how low you may fall follows the spawns. */
    private Arena edited(String kind, int i, Arena auto) {
        String[] e = spawnEdits.get(ek(kind, i));
        if (e == null) return auto;
        Location a = parse(e[0]), b = parse(e[1]);
        if (a == null || b == null) return auto;
        return new Arena(auto.name(), a, b, Math.min(a.getY(), b.getY()) - (kind.equals("sumo") ? 2.5 : 8));
    }

    private Arena pick(String kind, List<Arena> list) {
        List<Arena> on = new ArrayList<>();
        for (int i = 0; i < list.size(); i++) if (!arenasOff.contains(ek(kind, i))) on.add(list.get(i));
        return on.isEmpty() ? null : on.get(rnd.nextInt(on.size()));
    }

    /** The arenas: PvP maps on top, sumo platforms below; block editing of the maps (WorldEdit) at the bottom. */
    public void editMenu(Player p, Runnable back) {
        if (world == null) return;
        spawnEditors.add(p.getUniqueId());
        Menu m = Menu.paint(p, 5, Lang.t(p, "duels.ed.title"));
        for (int i = 0; i < pvpArenas.size() && i < 7; i++) {
            int idx = i;
            m.set(10 + i, arenaIcon(p, "pvp", i, pvpArenas.get(i), Material.DIAMOND_SWORD), e -> arenaMenu(p, "pvp", idx, back));
        }
        for (int i = 0; i < sumoArenas.size() && i < 7; i++) {
            int idx = i;
            m.set(19 + i, arenaIcon(p, "sumo", i, sumoArenas.get(i), Material.SLIME_BALL), e -> arenaMenu(p, "sumo", idx, back));
        }
        m.set(31, Items.make(Material.WOODEN_AXE, Lang.t(p, "duels.ed.blocks"), Lang.lines(p, "duels.ed.blocks.lore")), e -> plugin.mapEdits().menu(p, "duels", () -> editMenu(p, back)));
        m.set(29, Items.make(Material.LODESTONE, Lang.t(p, "duels.ed.lobby")), e -> {
            p.closeInventory();
            p.teleport(stands());
        });
        m.set(36, Items.make(Material.ARROW, Lang.t(p, "word.back")), e -> back.run());
        m.fill(Material.GRAY_STAINED_GLASS_PANE);
        p.openInventory(m.getInventory());
    }

    private ItemStack arenaIcon(Player p, String kind, int i, Arena a, Material icon) {
        boolean off = arenasOff.contains(ek(kind, i)), own = spawnEdits.containsKey(ek(kind, i));
        ItemStack it = Items.make(off ? Material.GRAY_DYE : icon, (off ? "<gray><strikethrough>" : "<white><bold>") + a.name(), Lang.lines(p, "duels.ed.arena.lore",
                Lang.t(p, kind.equals("sumo") ? "duels.ed.kind.sumo" : "duels.ed.kind.pvp"), xyz(a.a()), xyz(a.b()),
                Lang.t(p, own ? "duels.ed.own" : "duels.ed.auto"), Lang.t(p, off ? "word.off" : "word.on")));
        return own ? Items.glow(it) : it;
    }

    private static String xyz(Location l) {
        return l.getBlockX() + " " + l.getBlockY() + " " + l.getBlockZ();
    }

    private void arenaMenu(Player p, String kind, int i, Runnable back) {
        List<Arena> list = kind.equals("sumo") ? sumoArenas : pvpArenas;
        if (i >= list.size()) return;
        Arena a = list.get(i);
        String key = ek(kind, i);
        Menu m = Menu.paint(p, 4, Lang.t(p, "duels.ed.arena.title", a.name()));
        m.set(10, Items.make(Material.RED_CONCRETE, Lang.t(p, "duels.ed.tp.a"), xyz(a.a())), e -> { p.closeInventory(); p.teleport(a.a()); });
        m.set(11, Items.make(Material.BLUE_CONCRETE, Lang.t(p, "duels.ed.tp.b"), xyz(a.b())), e -> { p.closeInventory(); p.teleport(a.b()); });
        m.set(12, Items.make(Material.ENDER_PEARL, Lang.t(p, "duels.ed.tp.mid")), e -> {
            p.closeInventory();
            Location mid = a.a().clone().add(a.b()).multiply(0.5);
            mid.setY(Math.max(a.a().getY(), a.b().getY()) + 2);
            p.teleport(mid);
        });
        m.set(14, Items.make(Material.RED_BANNER, Lang.t(p, "duels.ed.set.a"), Lang.lines(p, "duels.ed.set.lore")), e -> setSpawn(p, kind, i, true, back));
        m.set(15, Items.make(Material.BLUE_BANNER, Lang.t(p, "duels.ed.set.b"), Lang.lines(p, "duels.ed.set.lore")), e -> setSpawn(p, kind, i, false, back));
        m.set(16, Items.make(Material.SPONGE, Lang.t(p, "duels.ed.reset"), Lang.lines(p, "duels.ed.reset.lore")), e -> {
            spawnEdits.remove(key);
            saveEdits();
            list.set(i, (kind.equals("sumo") ? autoSumo : autoPvp).get(i));
            Lang.msg(p, "duels.ed.resetdone", a.name());
            arenaMenu(p, kind, i, back);
        });
        boolean off = arenasOff.contains(key);
        m.set(22, Items.make(off ? Material.RED_DYE : Material.LIME_DYE, Lang.t(p, off ? "duels.ed.off" : "duels.ed.on"), Lang.lines(p, "duels.ed.toggle.lore")), e -> {
            if (!arenasOff.remove(key)) arenasOff.add(key);
            saveEdits();
            arenaMenu(p, kind, i, back);
        });
        m.set(27, Items.make(Material.ARROW, Lang.t(p, "word.back")), e -> editMenu(p, back));
        m.fill(Material.GRAY_STAINED_GLASS_PANE);
        p.openInventory(m.getInventory());
    }

    /** Spawn A or B where the admin stands (middle of the block, looking where they look, level). */
    private void setSpawn(Player p, String kind, int i, boolean first, Runnable back) {
        if (!isWorld(p.getWorld())) {
            Lang.msg(p, "duels.ed.notworld");
            return;
        }
        List<Arena> list = kind.equals("sumo") ? sumoArenas : pvpArenas;
        Arena now = list.get(i);
        Location l = p.getLocation();
        Location at = new Location(world, l.getBlockX() + 0.5, l.getBlockY(), l.getBlockZ() + 0.5, Math.round(l.getYaw() / 45f) * 45f, 0);
        String key = ek(kind, i);
        String[] e = spawnEdits.getOrDefault(key, new String[]{fmt(now.a()), fmt(now.b())});
        e = e.clone();
        e[first ? 0 : 1] = fmt(at);
        spawnEdits.put(key, e);
        saveEdits();
        list.set(i, edited(kind, i, (kind.equals("sumo") ? autoSumo : autoPvp).get(i)));
        for (Integer s : new ArrayList<>(buildSlots.keySet())) if (kind.equals("pvp") && s % DuelsMaps.STANDARD.size() == i && !busySlots.contains(s)) buildSlots.remove(s);
        p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_PLING, 1f, first ? 1.2f : 1.6f);
        Lang.msg(p, "duels.ed.set", first ? "A" : "B", now.name(), xyz(at));
        arenaMenu(p, kind, i, back);
    }

    /** Red (A) and blue (B) columns over the spawns, for admins in the editor who are in the Duels world. */
    private void markSpawns() {
        spawnEditors.removeIf(u -> {
            Player p = Bukkit.getPlayer(u);
            return p == null || !isWorld(p.getWorld()) && p.getOpenInventory().getTopInventory().getHolder() == null;
        });
        for (UUID u : spawnEditors) {
            Player p = Bukkit.getPlayer(u);
            if (p == null || !isWorld(p.getWorld())) continue;
            List<Arena> all = new ArrayList<>(pvpArenas);
            all.addAll(sumoArenas);
            for (Arena a : all) {
                if (a.a().distanceSquared(p.getLocation()) > 160 * 160) continue;
                for (double y = 0; y < 3; y += 0.4) {
                    p.spawnParticle(org.bukkit.Particle.DUST, a.a().clone().add(0, y, 0), 1, 0, 0, 0, 0, new org.bukkit.Particle.DustOptions(Color.RED, 1.4f));
                    p.spawnParticle(org.bukkit.Particle.DUST, a.b().clone().add(0, y, 0), 1, 0, 0, 0, 0, new org.bukkit.Particle.DustOptions(Color.BLUE, 1.4f));
                }
            }
        }
    }

    /** The Duels world (null until it is loaded). */
    public World world() {
        return world;
    }

    public boolean isWorld(World w) {
        return world != null && w.equals(world);
    }

    // ---------------------------------------------------------------- API used elsewhere

    public Location stands() {
        return lobby != null ? lobby : plugin.lobby().spawn();
    }

    public boolean inQueue(Player p) {
        for (var q : queues.values()) if (q.contains(p.getUniqueId())) return true;
        return false;
    }

    public boolean fighting(Player p) {
        Match m = matches.get(p.getUniqueId());
        return m != null && !m.over;
    }

    /** 1.7 combat for this player right now (in a match set to old style). */
    public boolean oldCombat(Player p) {
        Match m = matches.get(p.getUniqueId());
        return m != null && m.old;
    }

    public int playingCount() {
        int q = 0;
        for (var s : queues.values()) q += s.size();
        return matches.size() + q;
    }

    public String statusLine(Player viewer) {
        return Lang.t(viewer, "duels.status", matches.size() / 2, playingCount() - matches.size());
    }

    public String npcLine(Lang.Language l) {
        return Lang.t(l, "npc.playing", playingCount() + (world == null ? 0 : (int) world.getPlayers().stream().filter(p -> !matches.containsKey(p.getUniqueId())).count()));
    }

    public void spectate(Player p) {
        toggle(p);
    }

    /** The hub NPC and the compass: go to the Duels lobby. */
    public void toggle(Player p) {
        if (plugin.busy(p)) return; // a fight in this very world too: its way out is forfeit
        if (lobby == null) {
            Lang.msg(p, "duels.notready");
            return;
        }
        plugin.leaveQueues(p);
        p.teleport(lobby);
        toLobby(p);
        Lang.msg(p, "duels.welcome");
    }

    public void leaveQueue(Player p) {
        boolean was = false;
        for (var q : queues.values()) was |= q.remove(p.getUniqueId());
        if (was) {
            Lang.msg(p, "duels.left");
            if (isWorld(p.getWorld()) && !fighting(p)) items(p);
        }
    }

    public void forfeit(Player p) {
        Match m = matches.get(p.getUniqueId());
        if (m != null && !m.over) end(m, m.other(p.getUniqueId()), "duels.end.forfeit");
    }

    // ---------------------------------------------------------------- lobby

    private void toLobby(Player p) {
        p.setGameMode(GameMode.ADVENTURE);
        heal(p);
        p.setMaximumNoDamageTicks(20);
        p.setFlying(false);
        p.setAllowFlight(false);
        plugin.cosmetics().turnOn(p);
        items(p);
        plugin.cosmetics().applyAll(p);
        plugin.gameLobby().refreshVisibility();
        sidebar(p);
    }

    /** The Duels lobby's items again (the wardrobe changed the gadget, cosmetics went on or off). */
    public void lobbyItems(Player p) {
        if (isWorld(p.getWorld()) && !fighting(p)) items(p);
    }

    private void items(Player p) {
        PlayerInventory inv = p.getInventory();
        inv.clear();
        // our own icons from the resource pack (the vanilla item shows without it)
        inv.setItem(0, Items.tag(PackIcons.model(Items.make(Material.IRON_SWORD, Lang.t(p, "duels.item.unranked"), Lang.lines(p, "duels.item.unranked.lore")), "duels_unranked"), "duels_unranked"));
        inv.setItem(1, Items.tag(PackIcons.model(Items.make(Material.DIAMOND_SWORD, Lang.t(p, "duels.item.ranked"), Lang.lines(p, "duels.item.ranked.lore")), "duels_ranked"), "duels_ranked"));
        inv.setItem(2, Items.tag(PackIcons.model(Items.make(Material.ZOMBIE_HEAD, Lang.t(p, "duels.item.bot"), Lang.lines(p, "duels.item.bot.lore")), "duels_bot"), "duels_bot"));
        inv.setItem(4, Items.tag(PackIcons.model(Items.make(Material.BOOK, Lang.t(p, "duels.item.stats")), "duels_stats"), "duels_stats"));
        if (!plugin.cosmetics().isOff(p)) {
            inv.setItem(6, Items.tag(PackIcons.model(Items.make(Material.ARMOR_STAND, Lang.t(p, "item.wardrobe.name"), Lang.lines(p, "item.wardrobe.lore")), "lobby_wardrobe"), "wardrobe"));
            // the chosen gadget, to play with while waiting (slot 5: slot 4 is the stats book here)
            eu.theredline.core.Cosmetics.Cosmetic g = eu.theredline.core.Cosmetics.byId(plugin.data(p).gadget);
            if (g != null) inv.setItem(5, plugin.cosmetics().gadgetItem(p, g));
        }
        if (inQueue(p)) inv.setItem(7, Items.tag(Items.make(Material.RED_DYE, Lang.t(p, "duels.item.leavequeue")), "duels_leave"));
        inv.setItem(8, Items.tag(PackIcons.model(Items.make(Material.RED_DYE, Lang.t(p, "duels.item.hub")), "duels_lobby"), "duels_hub"));
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onInteract(PlayerInteractEvent e) {
        Player p = e.getPlayer();
        if (!isWorld(p.getWorld()) || fighting(p)) return;
        if (e.getAction() == Action.PHYSICAL) return;
        // a station's figure was just clicked: its menu is open, the item in hand must not open another over it
        if (hall != null && hall.justClicked(p)) {
            e.setCancelled(true);
            return;
        }
        String tag = Items.tag(e.getItem());
        if (tag == null) {
            if (p.getGameMode() != GameMode.CREATIVE) e.setUseInteractedBlock(org.bukkit.event.Event.Result.DENY);
            return;
        }
        if (!e.getAction().isRightClick()) return;
        e.setCancelled(true);
        switch (tag) {
            case "duels_unranked" -> modeMenu(p, false, null);
            case "duels_ranked" -> modeMenu(p, true, null);
            case "duels_stats" -> stats(p);
            case "duels_bot" -> botMenu(p);
            case "wardrobe" -> Menus.wardrobe(p);
            case "gadget" -> plugin.cosmetics().useGadget(p);
            case "duels_leave" -> leaveQueue(p);
            case "duels_hub" -> {
                leaveQueue(p);
                plugin.lobby().sendToLobby(p, true);
            }
            default -> {}
        }
    }

    /** Where the twelve modes sit: a row of seven and a row of five under it. */
    private static final int[] SLOTS = {19, 20, 21, 22, 23, 24, 25, 29, 30, 31, 32, 33};

    /** Mode grid; then the combat style. {@code target} set = a challenge to that player. */
    public void modeMenu(Player p, boolean ranked, Player target) {
        Menu m = Menu.paint(p, 5, Lang.t(p, target != null ? "duels.title.challenge" : ranked ? "duels.title.ranked" : "duels.title.unranked", target == null ? "" : target.getName()));
        PlayerData d = plugin.data(p);
        int all = 0;
        for (var en : queues.entrySet()) if (en.getKey().ranked() == ranked) all += en.getValue().size();
        // the header: who you are in this queue
        m.set(4, Items.make(ranked ? Material.DIAMOND_SWORD : Material.IRON_SWORD, Lang.t(p, ranked ? "duels.head.ranked" : "duels.head.unranked"),
                ranked ? Lang.lines(p, "duels.head.ranked.lore", rankText(p, d), d.rankedGames, DuelRank.PLACEMENT, all)
                        : Lang.lines(p, "duels.head.unranked.lore", d.duelWins, d.duelLosses, all)));
        int i = 0;
        for (Mode mode : Mode.values()) {
            int waiting = queues.get(new QueueKey(mode, true, ranked)).size() + queues.get(new QueueKey(mode, false, ranked)).size();
            long fighting = matches.values().stream().filter(x -> x.mode == mode && x.bot == null).count() / 2;
            List<String> lore = new ArrayList<>(Lang.lines(p, "duels.mode." + mode.key() + ".lore"));
            lore.add("");
            if (target == null) lore.add(Lang.t(p, "duels.mode.queue", waiting, fighting));
            lore.add(Lang.t(p, "duels.mode.click"));
            ItemStack it = Items.make(mode.icon, (waiting > 0 ? "<green><bold>" : "<red><bold>") + mode.name, lore);
            if (waiting > 0) Items.glow(it);
            it.setAmount(Math.max(1, Math.min(64, waiting)));
            m.set(SLOTS[i], it, e -> {
                if (mode.modernOnly) choose(p, mode, false, ranked, target);
                else styleMenu(p, mode, ranked, target);
            });
            i++;
        }
        if (target == null) m.set(40, Items.glow(Items.make(Material.NETHER_STAR, Lang.t(p, "duels.quick"), Lang.lines(p, "duels.quick.lore", all))), e -> quickJoin(p, ranked));
        m.set(36, Items.make(Material.BARRIER, Lang.t(p, "word.close")), e -> p.closeInventory());
        m.fill(Material.GRAY_STAINED_GLASS_PANE);
        p.openInventory(m.getInventory());
    }

    private void styleMenu(Player p, Mode mode, boolean ranked, Player target) {
        Menu m = Menu.paint(p, 3, Lang.t(p, "duels.title.style", mode.name));
        m.set(4, Items.make(mode.icon, "<red><bold>" + mode.name, Lang.lines(p, "duels.mode." + mode.key() + ".lore")));
        m.set(18, Items.make(Material.ARROW, Lang.t(p, "word.back")), e -> modeMenu(p, ranked, target));
        m.set(11, Items.make(Material.GOLDEN_SWORD, Lang.t(p, "duels.style.old"), Lang.lines(p, "duels.style.old.lore",
                queues.get(new QueueKey(mode, true, ranked)).size())), e -> choose(p, mode, true, ranked, target));
        m.set(15, Items.make(Material.NETHERITE_SWORD, Lang.t(p, "duels.style.new"), Lang.lines(p, "duels.style.new.lore",
                queues.get(new QueueKey(mode, false, ranked)).size())), e -> choose(p, mode, false, ranked, target));
        m.fill(Material.GRAY_STAINED_GLASS_PANE);
        p.openInventory(m.getInventory());
    }

    /** "Join anything": the queue where someone already waits (the longest wait first), else a random mode and style. */
    private void quickJoin(Player p, boolean ranked) {
        QueueKey pick = null;
        for (var en : queues.entrySet()) {
            if (en.getKey().ranked() != ranked) continue;
            boolean someoneElse = en.getValue().stream().anyMatch(u -> !u.equals(p.getUniqueId()));
            if (someoneElse && (pick == null || en.getValue().size() > queues.get(pick).size())) pick = en.getKey();
        }
        if (pick == null) {
            Mode[] modes = Mode.values();
            pick = new QueueKey(modes[java.util.concurrent.ThreadLocalRandom.current().nextInt(modes.length)],
                    java.util.concurrent.ThreadLocalRandom.current().nextBoolean(), ranked);
        }
        choose(p, pick.mode(), pick.old(), ranked, null);
    }

    private void choose(Player p, Mode mode, boolean old, boolean ranked, Player target) {
        p.closeInventory();
        if (mode.modernOnly) old = false;
        if (target != null) {
            challenge(p, target, mode, old);
            return;
        }
        if (fighting(p)) return;
        for (var q : queues.values()) q.remove(p.getUniqueId());
        queues.get(new QueueKey(mode, old, ranked)).add(p.getUniqueId());
        queuedAt.put(p.getUniqueId(), System.currentTimeMillis());
        Lang.msg(p, "duels.queued", mode.name, Lang.t(p, old ? "duels.style.old.short" : "duels.style.new.short"), Lang.t(p, ranked ? "duels.ranked" : "duels.unranked"));
        Sfx.play(p, Sfx.CLICK);
        items(p);
        tryMatch(new QueueKey(mode, old, ranked));
    }

    /** Statistics: a summary on top, then one tile per number - wins, losses, win rate, ranked, the AI. */
    private void stats(Player p) {
        PlayerData d = plugin.data(p);
        Menu m = Menu.paint(p, 5, Lang.t(p, "duels.title.stats"));
        int games = d.duelWins + d.duelLosses;
        int rate = games == 0 ? 0 : (int) Math.round(d.duelWins * 100.0 / games);
        int bars = rate / 10;
        String bar = "<green>" + "▮".repeat(bars) + "<dark_gray>" + "▮".repeat(10 - bars);
        ItemStack head = Items.make(Material.PLAYER_HEAD, "<white><bold>" + p.getName(), Lang.lines(p, "duels.st.head", rankText(p, d), games, rate));
        if (head.getItemMeta() instanceof org.bukkit.inventory.meta.SkullMeta sm) {
            Heads.owner(sm, p);
            head.setItemMeta(sm);
        }
        m.set(4, head);
        m.set(19, Items.make(Material.LIME_DYE, Lang.t(p, "duels.st.wins", d.duelWins), Lang.lines(p, "duels.st.wins.lore")));
        m.set(20, Items.make(Material.RED_DYE, Lang.t(p, "duels.st.losses", d.duelLosses), Lang.lines(p, "duels.st.losses.lore")));
        m.set(21, Items.make(Material.PAPER, Lang.t(p, "duels.st.rate", rate), List.of(bar)));
        m.set(23, Items.make(Material.DIAMOND_SWORD, Lang.t(p, "duels.st.ranked", d.duelRankedWins), Lang.lines(p, "duels.st.ranked.lore", d.rankedGames)));
        m.label(24, "RANK|~" + DuelRank.label(p, d));
        m.set(24, Items.make(Material.NETHER_STAR, Lang.t(p, "rank.menu.name", rankText(p, d)), Lang.lines(p, "rank.menu.lore")));
        m.set(25, Items.make(Material.ZOMBIE_HEAD, Lang.t(p, "duels.st.bot", d.duelBotWins, d.duelBotLosses), Lang.lines(p, "duels.st.bot.lore")));
        m.set(40, Items.make(Material.BARRIER, Lang.t(p, "word.close")), e -> p.closeInventory());
        m.fill(Material.GRAY_STAINED_GLASS_PANE);
        p.openInventory(m.getInventory());
    }

    // ---------------------------------------------------------------- challenges

    /** /duel &lt;player&gt; | /duel accept [player] | /duel deny | /duel leave */
    public void command(Player p, String[] args) {
        if (args.length == 0) {
            toggle(p);
            return;
        }
        switch (args[0].toLowerCase()) {
            case "aitest" -> {
                if (!Rank.of(p).top()) {
                    Lang.msg(p, "cmd.player.unknown", args[0]);
                    return;
                }
                spar.command(p, java.util.Arrays.copyOfRange(args, 1, args.length));
            }
            case "aistats" -> {
                if (!Rank.of(p).top()) {
                    Lang.msg(p, "cmd.player.unknown", args[0]);
                    return;
                }
                aiStats(p);
            }
            case "accept", "prijmout" -> accept(p);
            case "deny", "odmitnout" -> {
                Object[] c = challenges.remove(p.getUniqueId());
                if (c != null && Bukkit.getPlayer((UUID) c[0]) != null) Lang.msg(Bukkit.getPlayer((UUID) c[0]), "duels.challenge.denied", Disguise.shown(p));
            }
            case "leave", "lobby" -> {
                if (fighting(p)) forfeit(p);
                else plugin.lobby().sendToLobby(p, true);
            }
            default -> {
                Player t = Bukkit.getPlayerExact(args[0]);
                if (t == null || t.equals(p)) {
                    Lang.msg(p, "cmd.player.unknown", args[0]);
                    return;
                }
                if (fighting(p) || fighting(t) || plugin.busy(t) && !isWorld(t.getWorld())) {
                    Lang.msg(p, "duels.challenge.busy", Disguise.shown(t));
                    return;
                }
                modeMenu(p, false, t);
            }
        }
    }

    private void challenge(Player p, Player t, Mode mode, boolean old) {
        challenges.put(t.getUniqueId(), new Object[]{p.getUniqueId(), mode, old, System.currentTimeMillis()});
        Lang.msg(p, "duels.challenge.sent", Disguise.shown(t), mode.name);
        Lang.msg(t, "duels.challenge.got", Disguise.shown(p), mode.name, Lang.t(t, old ? "duels.style.old.short" : "duels.style.new.short"));
        Sfx.play(t, Sfx.NOTIFY, 1f, 1f);
    }

    private void accept(Player t) {
        Object[] c = challenges.remove(t.getUniqueId());
        if (c == null || System.currentTimeMillis() - (long) c[3] > 60_000) {
            Lang.msg(t, "duels.challenge.none");
            return;
        }
        Player p = Bukkit.getPlayer((UUID) c[0]);
        if (p == null || fighting(p) || fighting(t)) {
            Lang.msg(t, "duels.challenge.gone");
            return;
        }
        // a minute is long enough to be in another game by now: nobody is pulled out of the middle of it
        for (Player x : List.of(p, t)) if (plugin.busy(x) || plugin.occupied(x) || !isWorld(x.getWorld()) && !plugin.lobby().isLobby(x.getWorld())) {
            Lang.msg(t, "duels.challenge.busy", Disguise.shown(x));
            return;
        }
        leaveQueue(p);
        leaveQueue(t);
        start(p, t, (Mode) c[1], (boolean) c[2], false);
    }

    // ---------------------------------------------------------------- matchmaking

    private void tryMatch(QueueKey k) {
        LinkedHashSet<UUID> q = queues.get(k);
        q.removeIf(u -> Bukkit.getPlayer(u) == null || matches.containsKey(u));
        while (q.size() >= 2) {
            var it = q.iterator();
            UUID a = it.next();
            UUID b = null;
            if (k.ranked) {
                // the closest rank to the longest waiter, if close enough (the gap allowed grows while they wait)
                int ea = elo(a, k.mode);
                int best = Integer.MAX_VALUE;
                for (UUID u : q) if (!u.equals(a) && Math.abs(elo(u, k.mode) - ea) < best) { best = Math.abs(elo(u, k.mode) - ea); b = u; }
                if (b == null || best > Math.max(allowedGap(a), allowedGap(b))) {
                    // nobody close enough for the longest waiter yet: try the others among themselves
                    boolean paired = false;
                    List<UUID> rest = new ArrayList<>(q);
                    for (int x = 1; x < rest.size() && !paired; x++)
                        for (int y = x + 1; y < rest.size() && !paired; y++) {
                            UUID u = rest.get(x), v = rest.get(y);
                            if (Math.abs(elo(u, k.mode) - elo(v, k.mode)) <= Math.max(allowedGap(u), allowedGap(v))) {
                                q.remove(u);
                                q.remove(v);
                                start(Bukkit.getPlayer(u), Bukkit.getPlayer(v), k.mode, k.old, true);
                                paired = true;
                            }
                        }
                    if (!paired) return;
                    continue;
                }
            } else b = it.next();
            q.remove(a);
            q.remove(b);
            start(Bukkit.getPlayer(a), Bukkit.getPlayer(b), k.mode, k.old, k.ranked);
        }
    }

    private void start(Player a, Player b, Mode mode, boolean old, boolean ranked) {
        if (a == null || b == null) return;
        Arena arena;
        int slot = -1;
        if (mode == Mode.SUMO) arena = pick("sumo", sumoArenas);
        else if (mode.spleef()) {
            for (int s = 0; s < SPLEEF_SLOTS; s++) if (!busySlots.contains(SPLEEF_BASE + s)) { slot = SPLEEF_BASE + s; break; }
            if (slot < 0) {
                Lang.msg(a, "duels.full");
                Lang.msg(b, "duels.full");
                return;
            }
            busySlots.add(slot);
            arena = spleefArena(slot - SPLEEF_BASE);
        } else if (mode.build) {
            for (int s = 0; s < BUILD_SLOTS; s++) if (!busySlots.contains(s)) { slot = s; break; }
            if (slot < 0) {
                Lang.msg(a, "duels.full");
                Lang.msg(b, "duels.full");
                return;
            }
            busySlots.add(slot);
            arena = buildArena(slot);
        } else arena = pick("pvp", pvpArenas);
        if (arena == null) {
            if (slot >= 0) busySlots.remove(slot);
            Lang.msg(a, "duels.notready");
            Lang.msg(b, "duels.notready");
            return;
        }
        Match m = new Match(nextMatch++, mode, old, ranked, a.getUniqueId(), b.getUniqueId(), arena, slot);
        plugin.discord().gameLog("⚔ **" + a.getName() + "** vs **" + b.getName() + "** `[Duels]`: " + mode.name + (ranked ? ", ranked" : "") + ", aréna " + arena.name());
        matches.put(a.getUniqueId(), m);
        matches.put(b.getUniqueId(), m);
        for (Player p : m.online()) {
            plugin.leaveQueues(p);
            p.closeInventory();
            plugin.cosmetics().turnOff(p);
            p.teleport(p.getUniqueId().equals(m.a) ? arena.a() : arena.b());
            heal(p);
            // nothing from before (a victory preview, another game) may leave them unhurtable in a fight
            p.setInvulnerable(false);
            p.setGameMode(mode.build || mode == Mode.SPLEEF ? GameMode.SURVIVAL : GameMode.ADVENTURE);
            kit(p, mode);
            p.setMaximumNoDamageTicks(mode == Mode.COMBO ? 3 : 20);
            Player o = Bukkit.getPlayer(m.other(p.getUniqueId()));
            p.showTitle(Title.title(Text.mm("<red>" + PackIcons.title(mode.name)), Text.mm(Lang.t(p, "duels.vs", o == null ? "?" : Disguise.shown(o), arena.name())),
                    Title.Times.times(Duration.ofMillis(200), Duration.ofSeconds(2), Duration.ofMillis(300))));
            Lang.msg(p, "duels.start", o == null ? "?" : Disguise.shown(o), mode.name, Lang.t(p, old ? "duels.style.old.short" : "duels.style.new.short"),
                    ranked ? Lang.t(p, "duels.ranked") + " <gray>(" + rankText(p, plugin.data(p)) + "<gray>)" : Lang.t(p, "duels.unranked"), arena.name());
        }
        plugin.gameLobby().refreshVisibility();
    }

    /** A round floor of snow over the void with a low glass wall, laid again before every match. */
    private Arena spleefArena(int s) {
        int cx = SPLEEF_X + s * SPLEEF_STEP, cz = 0, r = SPLEEF_R;
        for (int x = -r - 2; x <= r + 2; x++) for (int z = -r - 2; z <= r + 2; z++) {
            double d = Math.hypot(x, z);
            for (int y = SPLEEF_Y - 1; y <= SPLEEF_Y + 4; y++) {
                Material m = Material.AIR;
                if (d <= r + 0.5 && y == SPLEEF_Y) m = Material.SNOW_BLOCK;
                else if (d > r + 0.5 && d <= r + 1.5 && y >= SPLEEF_Y && y <= SPLEEF_Y + 2) m = y == SPLEEF_Y + 2 ? Material.SEA_LANTERN : Material.LIGHT_BLUE_STAINED_GLASS;
                world.getBlockAt(cx + x, y, cz + z).setType(m, false);
            }
        }
        Location a = new Location(world, cx - 6 + 0.5, SPLEEF_Y + 1, cz + 0.5, -90, 0), b = new Location(world, cx + 6 + 0.5, SPLEEF_Y + 1, cz + 0.5, 90, 0);
        return new Arena("Spleef " + (s + 1), a, b, SPLEEF_Y - 3);
    }

    private boolean onSpleefFloor(Match m, Block b) {
        return b.getType() == Material.SNOW_BLOCK && b.getY() == SPLEEF_Y && b.getLocation().distanceSquared(m.arena.a().clone().add(6, -1, 0)) <= (SPLEEF_R + 1) * (SPLEEF_R + 1);
    }

    /** Bow Spleef: an arrow that lands on the floor takes out the block and the four around it. */
    @EventHandler
    public void onSpleefArrow(org.bukkit.event.entity.ProjectileHitEvent e) {
        if (!(e.getEntity().getShooter() instanceof Entity p) || !isWorld(p.getWorld()) || e.getHitBlock() == null) return;
        Match m = matches.get(p.getUniqueId());
        if (m == null || m.mode != Mode.BOW_SPLEEF || m.over || m.countdown > 0) return;
        Block hit = e.getHitBlock();
        for (int[] o : new int[][]{{0, 0}, {1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
            Block b = hit.getRelative(o[0], 0, o[1]);
            if (onSpleefFloor(m, b)) {
                world.spawnParticle(org.bukkit.Particle.BLOCK, b.getLocation().add(0.5, 0.8, 0.5), 6, 0.3, 0.1, 0.3, b.getBlockData());
                b.setType(Material.AIR, false);
            }
        }
        world.playSound(hit.getLocation(), Sound.BLOCK_SNOW_BREAK, 1f, 1f);
        e.getEntity().remove();
    }

    /** A Mini UHC copy of a standard map (laid with the others by buildMaps; what players change is put back after each match). */
    private Arena buildArena(int slot) {
        Arena have = buildSlots.get(slot);
        if (have != null) return have;
        int mi = slot % DuelsMaps.STANDARD.size();
        int ox = MAPS_X + slot * MAPS_STEP, oz = UHC_Z;
        Arena a = arena(DuelsMaps.STANDARD.get(mi), ox, oz);
        // the map's own spawns moved in the editor apply to its copies too
        String[] own = spawnEdits.get(ek("pvp", mi));
        if (own != null) {
            double dx = ox - (MAPS_X + mi * MAPS_STEP), dz = oz;
            Location ea = parse(own[0]), eb = parse(own[1]);
            if (ea != null && eb != null) {
                ea.add(dx, 0, dz);
                eb.add(dx, 0, dz);
                a = new Arena(a.name(), ea, eb, Math.min(ea.getY(), eb.getY()) - 8);
            }
        }
        buildSlots.put(slot, a);
        return a;
    }

    // ---------------------------------------------------------------- kits

    /**
     * The enchanted golden apple as it was in 1.7/1.8 (what Combo is about): Regeneration V for 30 s, Absorption I,
     * Resistance and Fire Resistance for 5 minutes. Today's (Regeneration II for 20 s, Absorption IV) ended a combo
     * fight in moments.
     */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onNotchApple(org.bukkit.event.player.PlayerItemConsumeEvent e) {
        if (e.getItem().getType() != Material.ENCHANTED_GOLDEN_APPLE) return;
        Player p = e.getPlayer();
        Match m = matches.get(p.getUniqueId());
        if (m == null || m.mode != Mode.COMBO) return;
        // a tick later, after the game has put on today's effects
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (!p.isOnline()) return;
            for (PotionEffectType t : new PotionEffectType[]{PotionEffectType.REGENERATION, PotionEffectType.ABSORPTION}) p.removePotionEffect(t);
            p.addPotionEffect(new PotionEffect(PotionEffectType.REGENERATION, 30 * 20, 4));
            p.addPotionEffect(new PotionEffect(PotionEffectType.ABSORPTION, 120 * 20, 0));
            p.addPotionEffect(new PotionEffect(PotionEffectType.RESISTANCE, 300 * 20, 0));
            p.addPotionEffect(new PotionEffect(PotionEffectType.FIRE_RESISTANCE, 300 * 20, 0));
        });
    }

    private static ItemStack ench(Material m, Object... enchants) {
        ItemStack it = new ItemStack(m);
        var meta = it.getItemMeta();
        for (int i = 0; i + 1 < enchants.length; i += 2) meta.addEnchant((Enchantment) enchants[i], (int) enchants[i + 1], true);
        meta.setUnbreakable(true);
        it.setItemMeta(meta);
        return it;
    }

    private static ItemStack potion(Material m, PotionType type, int amount) {
        ItemStack it = new ItemStack(m, amount);
        PotionMeta pm = (PotionMeta) it.getItemMeta();
        pm.setBasePotionType(type);
        it.setItemMeta(pm);
        return it;
    }

    private static ItemStack leather(Material m, Color c) {
        ItemStack it = new ItemStack(m);
        LeatherArmorMeta lm = (LeatherArmorMeta) it.getItemMeta();
        lm.setColor(c);
        lm.setUnbreakable(true);
        it.setItemMeta(lm);
        return it;
    }

    private void kit(Player p, Mode mode) {
        PlayerInventory inv = p.getInventory();
        inv.clear();
        Enchantment prot = Enchantment.PROTECTION, sharp = Enchantment.SHARPNESS;
        switch (mode) {
            case SUMO -> {}
            case BOXING -> {
                inv.setItem(0, ench(Material.DIAMOND_SWORD, sharp, 1));
                p.addPotionEffect(new PotionEffect(PotionEffectType.SPEED, PotionEffect.INFINITE_DURATION, 1, false, false));
            }
            case NODEBUFF -> {
                armour(inv, Material.DIAMOND_HELMET, Material.DIAMOND_CHESTPLATE, Material.DIAMOND_LEGGINGS, Material.DIAMOND_BOOTS, prot, 2);
                inv.setItem(0, ench(Material.DIAMOND_SWORD, sharp, 3, Enchantment.FIRE_ASPECT, 2));
                inv.setItem(1, new ItemStack(Material.ENDER_PEARL, 16));
                inv.setItem(2, potion(Material.POTION, PotionType.STRONG_SWIFTNESS, 1));
                inv.setItem(3, potion(Material.POTION, PotionType.LONG_FIRE_RESISTANCE, 1));
                inv.setItem(8, new ItemStack(Material.COOKED_BEEF, 64));
                for (int s = 4; s < 36; s++) if (s != 8 && inv.getItem(s) == null) inv.setItem(s, potion(Material.SPLASH_POTION, PotionType.STRONG_HEALING, 1));
            }
            case COMBO -> {
                armour(inv, Material.DIAMOND_HELMET, Material.DIAMOND_CHESTPLATE, Material.DIAMOND_LEGGINGS, Material.DIAMOND_BOOTS, prot, 4);
                inv.setItem(0, ench(Material.DIAMOND_SWORD, sharp, 5));
                inv.setItem(1, new ItemStack(Material.ENCHANTED_GOLDEN_APPLE, 32));
                inv.setItem(2, potion(Material.POTION, PotionType.STRONG_SWIFTNESS, 2));
                inv.setItem(3, potion(Material.POTION, PotionType.STRONG_STRENGTH, 2));
            }
            case CLASSIC -> {
                armour(inv, Material.IRON_HELMET, Material.IRON_CHESTPLATE, Material.IRON_LEGGINGS, Material.IRON_BOOTS, null, 0);
                inv.setItem(0, ench(Material.IRON_SWORD));
                inv.setItem(1, ench(Material.BOW));
                inv.setItem(2, ench(Material.FISHING_ROD));
                inv.setItem(3, new ItemStack(Material.GOLDEN_APPLE, 3));
                inv.setItem(8, new ItemStack(Material.ARROW, 8));
            }
            case GAPPLE -> {
                armour(inv, Material.DIAMOND_HELMET, Material.DIAMOND_CHESTPLATE, Material.DIAMOND_LEGGINGS, Material.DIAMOND_BOOTS, prot, 4);
                inv.setItem(0, ench(Material.DIAMOND_SWORD, sharp, 5));
                inv.setItem(1, new ItemStack(Material.GOLDEN_APPLE, 64));
                inv.setItem(2, potion(Material.POTION, PotionType.STRONG_SWIFTNESS, 1));
                inv.setItem(3, potion(Material.POTION, PotionType.STRONG_STRENGTH, 1));
            }
            case ARCHER -> {
                Color c = Color.fromRGB(0x5A8A3A);
                inv.setHelmet(leather(Material.LEATHER_HELMET, c));
                inv.setChestplate(leather(Material.LEATHER_CHESTPLATE, c));
                inv.setLeggings(leather(Material.LEATHER_LEGGINGS, c));
                inv.setBoots(leather(Material.LEATHER_BOOTS, c));
                inv.setItem(0, ench(Material.BOW, Enchantment.POWER, 2, Enchantment.INFINITY, 1, Enchantment.PUNCH, 1));
                inv.setItem(1, ench(Material.WOODEN_SWORD));
                inv.setItem(9, new ItemStack(Material.ARROW));
            }
            case NETHERITE -> {
                armour(inv, Material.NETHERITE_HELMET, Material.NETHERITE_CHESTPLATE, Material.NETHERITE_LEGGINGS, Material.NETHERITE_BOOTS, prot, 4);
                inv.setItem(0, ench(Material.NETHERITE_SWORD, sharp, 5));
                inv.setItem(1, ench(Material.NETHERITE_AXE, sharp, 5));
                inv.setItem(2, new ItemStack(Material.TOTEM_OF_UNDYING));
                inv.setItem(3, new ItemStack(Material.TOTEM_OF_UNDYING));
                inv.setItem(4, new ItemStack(Material.GOLDEN_APPLE, 12));
                inv.setItem(5, new ItemStack(Material.ENDER_PEARL, 8));
                inv.setItem(8, new ItemStack(Material.COOKED_BEEF, 32));
                inv.setItemInOffHand(ench(Material.SHIELD));
            }
            case MACE -> {
                armour(inv, Material.DIAMOND_HELMET, Material.DIAMOND_CHESTPLATE, Material.DIAMOND_LEGGINGS, Material.DIAMOND_BOOTS, prot, 3);
                inv.setItem(0, ench(Material.MACE, Enchantment.DENSITY, 3, Enchantment.WIND_BURST, 1));
                inv.setItem(1, ench(Material.DIAMOND_SWORD, sharp, 3));
                inv.setItem(2, new ItemStack(Material.WIND_CHARGE, 64));
                inv.setItem(3, new ItemStack(Material.GOLDEN_APPLE, 8));
                inv.setItem(8, new ItemStack(Material.COOKED_BEEF, 32));
                inv.setItemInOffHand(ench(Material.SHIELD));
            }
            case SPLEEF -> {
                inv.setItem(0, ench(Material.DIAMOND_SHOVEL, Enchantment.EFFICIENCY, 5));
                p.addPotionEffect(new PotionEffect(PotionEffectType.HASTE, PotionEffect.INFINITE_DURATION, 1, false, false));
            }
            case BOW_SPLEEF -> {
                inv.setItem(0, ench(Material.BOW, Enchantment.INFINITY, 1));
                inv.setItem(9, new ItemStack(Material.ARROW));
            }
            case MINI_UHC -> {
                inv.setHelmet(ench(Material.DIAMOND_HELMET, prot, 1));
                inv.setChestplate(ench(Material.IRON_CHESTPLATE, prot, 2));
                inv.setLeggings(ench(Material.DIAMOND_LEGGINGS, prot, 1));
                inv.setBoots(ench(Material.IRON_BOOTS, prot, 2));
                inv.setItem(0, ench(Material.DIAMOND_SWORD, sharp, 2));
                inv.setItem(1, ench(Material.BOW, Enchantment.POWER, 1));
                inv.setItem(2, ench(Material.FISHING_ROD));
                inv.setItem(3, new ItemStack(Material.GOLDEN_APPLE, 6));
                inv.setItem(4, new ItemStack(Material.COBBLESTONE, 64));
                inv.setItem(5, new ItemStack(Material.WATER_BUCKET));
                inv.setItem(6, new ItemStack(Material.LAVA_BUCKET));
                inv.setItem(7, ench(Material.DIAMOND_AXE, Enchantment.EFFICIENCY, 2));
                inv.setItem(8, new ItemStack(Material.OAK_PLANKS, 64));
                inv.setItem(9, new ItemStack(Material.ARROW, 16));
                inv.setItem(10, ench(Material.DIAMOND_PICKAXE, Enchantment.EFFICIENCY, 2));
            }
        }
    }

    private static void armour(PlayerInventory inv, Material h, Material c, Material l, Material b, Enchantment e, int lv) {
        inv.setHelmet(e == null ? ench(h) : ench(h, e, lv));
        inv.setChestplate(e == null ? ench(c) : ench(c, e, lv));
        inv.setLeggings(e == null ? ench(l) : ench(l, e, lv));
        inv.setBoots(e == null ? ench(b) : ench(b, e, lv));
    }

    private void heal(Player p) {
        var max = p.getAttribute(Attribute.MAX_HEALTH);
        p.setHealth(max != null ? max.getValue() : 20);
        p.setFoodLevel(20);
        p.setSaturation(5);
        p.setExhaustion(0);
        p.setFireTicks(0);
        p.setFallDistance(0);
        for (PotionEffect e : p.getActivePotionEffects()) p.removePotionEffect(e.getType());
    }

    // ---------------------------------------------------------------- clock, end

    private void second() {
        markSpawns();
        for (Match m : new java.util.HashSet<>(matches.values())) {
            if (m.over) continue;
            if (m.countdown > 0) {
                for (Player p : m.online()) {
                    p.showTitle(Title.title(Text.mm("<red><bold>" + m.countdown), Component.empty(), Title.Times.times(Duration.ZERO, Duration.ofMillis(1100), Duration.ZERO)));
                    Sfx.play(p, Sfx.TICK);
                }
                m.countdown--;
                if (m.countdown == 0) for (Player p : m.online()) {
                    p.showTitle(Title.title(Text.mm("<green><bold>" + Lang.t(p, "mg.go")), Component.empty(), Title.Times.times(Duration.ZERO, Duration.ofMillis(800), Duration.ofMillis(300))));
                    p.playSound(p.getLocation(), Sound.ENTITY_ENDER_DRAGON_GROWL, 0.5f, 1.6f);
                }
            } else if (System.currentTimeMillis() - m.started > 5 * 60_000L) end(m, null, "duels.end.time");
            for (Player p : m.online()) sidebar(p);
        }
        if (world != null) for (Player p : world.getPlayers()) if (!matches.containsKey(p.getUniqueId())) sidebar(p);
    }

    /** Tournament matches (StaffTools): told the winner when they end. */
    private final Map<Match, java.util.function.Consumer<UUID>> hooks = new java.util.IdentityHashMap<>();

    /** An unranked match for a tournament; {@code done} gets the winner (null = draw). False if it couldn't start. */
    public boolean tournamentMatch(Player a, Player b, Mode mode, java.util.function.Consumer<UUID> done) {
        if (fighting(a) || fighting(b)) return false;
        leaveQueue(a);
        leaveQueue(b);
        start(a, b, mode, false, false);
        Match m = matches.get(a.getUniqueId());
        if (m == null || !b.getUniqueId().equals(m.other(a.getUniqueId()))) return false;
        hooks.put(m, done);
        return true;
    }

    /** The name of a side of a match: the player's, or the bot's. */
    private String name(Match m, UUID u) {
        if (u == null) return "?";
        if (m.bot != null && u.equals(m.b)) return m.bot.body.customName() == null ? "AI" : net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer.plainText().serialize(m.bot.body.customName());
        Player p = Bukkit.getPlayer(u);
        return p == null ? "?" : p.getName();
    }

    /** {@code winner} null = draw. */
    private void end(Match m, UUID winner, String reasonKey) {
        if (m.over) return;
        m.over = true;
        var hook = hooks.remove(m);
        if (hook != null) Bukkit.getScheduler().runTaskLater(plugin, () -> hook.accept(winner), 80L);
        UUID loser = winner == null ? null : m.other(winner);
        Player w = winner == null ? null : Bukkit.getPlayer(winner), l = loser == null ? null : Bukkit.getPlayer(loser);
        double expected = 0.5;
        if (m.ranked && winner != null) {
            int ew = elo(winner, m.mode), el = elo(loser, m.mode);
            expected = 1 / (1 + Math.pow(10, (el - ew) / 400.0));
        }
        PlayerData dw = winner == null ? null : plugin.dataStore().peek(winner), dl = loser == null ? null : plugin.dataStore().peek(loser);
        if (m.bot != null) {
            // against the AI: its own count, nothing for the ELO or the normal statistics
            if (dw != null) dw.duelBotWins++;
            if (dl != null) dl.duelBotLosses++;
        } else {
            if (dw != null) {
                dw.duelWins++;
                if (m.ranked) dw.duelRankedWins++;
            }
            if (dl != null) dl.duelLosses++;
        }
        plugin.dataStore().markDirty();
        for (Player p : m.online()) {
            boolean won = p.getUniqueId().equals(winner);
            String title = winner == null ? Lang.t(p, "bw.draw") : won ? Lang.t(p, "bw.victory") : Lang.t(p, "bw.gameover");
            String sub = Lang.t(p, reasonKey, name(m, winner), name(m, loser));
            p.showTitle(Title.title(Text.mm(title), Text.mm(sub), Title.Times.times(Duration.ofMillis(200), Duration.ofSeconds(3), Duration.ofMillis(500))));
            Text.msg(p, "<dark_gray>-----------------------------------");
            Text.msg(p, title + " <gray>- " + sub);
            if (m.ranked && winner != null) rate(p.getUniqueId(), won, expected);
            if (m.mode == Mode.BOXING) Lang.msg(p, "duels.boxing.result", m.hits.getOrDefault(p.getUniqueId(), 0), m.hits.getOrDefault(m.other(p.getUniqueId()), 0));
            Text.msg(p, "<dark_gray>-----------------------------------");
            if (m.bot != null) {
                Lang.msg(p, "duels.bot.result", m.bot.level.color + Lang.t(p, m.bot.level.key()));
                if (won) Sfx.play(p, Sfx.VICTORY);
                else p.playSound(p.getLocation(), Sound.ENTITY_WITHER_DEATH, 0.5f, 1.2f);
            } else if (won) {
                Sfx.play(p, Sfx.VICTORY);
                plugin.reward(p, m.ranked ? "duel-ranked-win" : "duel-win", 30, m.ranked ? 35 : 20, 8, Lang.t(p, "reason.victory"));
            } else {
                p.playSound(p.getLocation(), Sound.ENTITY_WITHER_DEATH, 0.5f, 1.2f);
                plugin.gameCoins(p, 5, Lang.t(p, "reason.participation"));
            }
            if (p.getUniqueId().equals(loser)) {
                // the loser is out: a spectator over the arena until everyone goes back
                p.getWorld().spawnParticle(org.bukkit.Particle.CLOUD, p.getLocation().add(0, 1, 0), 25, 0.3, 0.6, 0.3, 0.05);
                p.getWorld().playSound(p.getLocation(), Sound.ENTITY_PLAYER_DEATH, 0.8f, 1f);
                p.getInventory().clear();
                p.setGameMode(GameMode.SPECTATOR);
            } else p.setGameMode(GameMode.ADVENTURE);
            p.setInvulnerable(true);
        }
        Bukkit.getScheduler().runTaskLater(plugin, () -> finish(m), 60L);
    }

    private void finish(Match m) {
        // (only this match: one of them may be in the next one already)
        matches.remove(m.a, m);
        matches.remove(m.b, m);
        if (m.bot != null) m.bot.remove();
        if (m.botChunk != null) m.botChunk.removePluginChunkTicket(plugin);
        // a Mini UHC copy goes back to how it was
        if (!m.changed.isEmpty()) {
            for (var e : m.changed.entrySet()) {
                long k = e.getKey();
                world.getBlockAt((int) (k >>> 38) - 30000, (int) ((k >>> 26) & 0xFFF) - 2048, (int) (k & 0x3FFFFFF) - 30000).setBlockData(e.getValue(), false);
            }
            for (Entity e : world.getNearbyEntities(m.arena.a(), 120, 80, 120)) if (e instanceof Item || e instanceof Projectile) e.remove();
        }
        if (m.slot >= 0) busySlots.remove(m.slot);
        for (Player p : m.online()) {
            if (matches.containsKey(p.getUniqueId())) continue;
            p.setInvulnerable(false);
            if (isWorld(p.getWorld())) {
                p.teleport(lobby);
                toLobby(p);
            }
        }
        plugin.gameLobby().refreshVisibility();
    }

    // ---------------------------------------------------------------- ELO

    // one ELO for every ranked mode (the mode is only kept in the calls for readability)

    private int elo(UUID u, Mode m) {
        PlayerData d = plugin.dataStore().peek(u);
        return d == null ? DuelRank.START : d.rankedElo;
    }

    private int elo(Player p, Mode m) {
        return plugin.data(p).rankedElo;
    }

    /** The player's rank as they see it; the team also sees the ELO behind it. */
    private String rankText(Player viewer, PlayerData d) {
        return DuelRank.label(viewer, d) + (Rank.level(viewer) >= Rank.STAFF ? " <dark_gray>(" + d.rankedElo + " ELO)" : "");
    }

    /** When ranked players queued (the allowed rank gap grows the longer they wait). */
    private final Map<UUID, Long> queuedAt = new HashMap<>();

    /** ELO gap allowed for a match: 150 at first, +40 for every 5 seconds waited. */
    private int allowedGap(UUID u) {
        long waited = (System.currentTimeMillis() - queuedAt.getOrDefault(u, System.currentTimeMillis())) / 1000;
        return 150 + (int) (waited / 5) * 40;
    }

    /** ELO after a ranked game: bigger steps in the placement games. */
    private void rate(UUID u, boolean won, double expected) {
        PlayerData d = plugin.dataStore().peek(u);
        if (d == null) return;
        boolean placing = !DuelRank.placed(d);
        DuelRank.Tier before = DuelRank.of(d.rankedElo);
        int k = placing ? 48 : 32;
        int change = Math.max(1, (int) Math.round(k * (won ? 1 - expected : expected)));
        d.rankedElo = Math.max(0, d.rankedElo + (won ? change : -change));
        d.rankedGames++;
        Player p = Bukkit.getPlayer(u);
        if (p == null) return;
        String elo = Rank.level(p) >= Rank.STAFF ? " <dark_gray>(" + (won ? "+" : "-") + change + " ELO, " + d.rankedElo + ")" : "";
        DuelRank.Tier now = DuelRank.of(d.rankedElo);
        if (placing && DuelRank.placed(d)) {
            // placements done: the first rank
            p.showTitle(net.kyori.adventure.title.Title.title(Text.mm(now.color() + "<bold>" + now.label()), Text.mm(Lang.t(p, "rank.placed.sub")),
                    net.kyori.adventure.title.Title.Times.times(Duration.ofMillis(300), Duration.ofSeconds(4), Duration.ofMillis(800))));
            Lang.msg(p, "rank.placed", now.color() + "<bold>" + now.label());
            Sfx.play(p, Sfx.ACHIEVEMENT, 1f, 1f);
            plugin.names().refreshTarget(p);
        } else if (placing) {
            Lang.msg(p, "rank.placement", d.rankedGames, DuelRank.PLACEMENT);
        } else if (now != before) {
            boolean up = now.from() > before.from();
            Lang.msg(p, up ? "rank.up" : "rank.down", now.color() + "<bold>" + now.label());
            if (up) Sfx.play(p, Sfx.LEVELUP, 1f, 1.2f);
            plugin.names().refreshTarget(p);
        } else {
            Lang.msg(p, "rank.same", now.color() + "<bold>" + now.label());
        }
        if (!elo.isEmpty()) p.sendMessage(Text.mm(Lang.t(p, "duels.team.tag") + elo));
    }

    // ---------------------------------------------------------------- the stations in the hall (DuelsHall)

    /** Players waiting for this mode (both styles, normal and ranked). */
    public int waiting(Mode mode) {
        int n = 0;
        for (var en : queues.entrySet()) if (en.getKey().mode() == mode) n += en.getValue().size();
        return n;
    }

    /** Players in matches of this mode right now (the AI's figure not counted). */
    public int playing(Mode mode) {
        int n = 0;
        for (Match m : new java.util.HashSet<>(matches.values())) if (m.mode == mode && !m.over) n += m.online().size();
        return n;
    }

    /** Players in the Duels world who are not fighting. */
    public int lobbyCount() {
        return world == null ? 0 : (int) world.getPlayers().stream().filter(p -> !matches.containsKey(p.getUniqueId())).count();
    }

    /** Matches being fought. */
    public int matchCount() {
        return new java.util.HashSet<>(matches.values()).size();
    }

    /** A station's figure was clicked: this mode normal, ranked or against the AI. */
    public void stationMenu(Player p, Mode mode) {
        Menu m = Menu.paint(p, 3, Lang.t(p, "duels.hall.menu.title", mode.name));
        PlayerData d = plugin.data(p);
        List<String> info = new ArrayList<>(Lang.lines(p, "duels.mode." + mode.key() + ".lore"));
        info.add("");
        info.add(Lang.t(p, "duels.mode.queue", waiting(mode), playing(mode)));
        m.set(4, Items.make(mode.icon, "<red><bold>" + mode.name, info));
        int normal = queues.get(new QueueKey(mode, true, false)).size() + queues.get(new QueueKey(mode, false, false)).size();
        int ranked = queues.get(new QueueKey(mode, true, true)).size() + queues.get(new QueueKey(mode, false, true)).size();
        ItemStack a = Items.make(Material.IRON_SWORD, Lang.t(p, "duels.hall.menu.normal"), Lang.lines(p, "duels.hall.menu.normal.lore", normal, d.duelWins, d.duelLosses));
        if (normal > 0) Items.glow(a);
        m.set(11, a, e -> {
            if (mode.modernOnly) choose(p, mode, false, false, null);
            else styleMenu(p, mode, false, null);
        });
        ItemStack b = Items.make(Material.DIAMOND_SWORD, Lang.t(p, "duels.hall.menu.ranked"), Lang.lines(p, "duels.hall.menu.ranked.lore", ranked, rankText(p, d)));
        if (ranked > 0) Items.glow(b);
        m.set(13, b, e -> {
            if (mode.modernOnly) choose(p, mode, false, true, null);
            else styleMenu(p, mode, true, null);
        });
        if (java.util.Arrays.asList(BOT_MODES).contains(mode))
            m.set(15, Items.make(Material.ZOMBIE_HEAD, Lang.t(p, "duels.hall.menu.bot"), Lang.lines(p, "duels.hall.menu.bot.lore", d.duelBotWins, d.duelBotLosses)), e -> botLevelMenu(p, mode));
        else m.set(15, PackIcons.model(Items.make(Material.PAPER, Lang.t(p, "duels.hall.menu.nobot"), Lang.lines(p, "duels.hall.menu.nobot.lore")), "ui_none"));
        if (inQueue(p)) m.set(22, Items.make(Material.RED_DYE, Lang.t(p, "duels.item.leavequeue")), e -> {
            p.closeInventory();
            leaveQueue(p);
        });
        m.set(18, Items.make(Material.BARRIER, Lang.t(p, "word.close")), e -> p.closeInventory());
        m.fill(Material.GRAY_STAINED_GLASS_PANE);
        p.openInventory(m.getInventory());
    }

    // ---------------------------------------------------------------- sidebar

    private void sidebar(Player p) {
        Match m = matches.get(p.getUniqueId());
        List<String> l = new ArrayList<>();
        if (m == null) {
            // the player's duel profile: rank and ELO, the record, then what goes on in Duels now
            PlayerData d = plugin.data(p);
            boolean placed = DuelRank.placed(d);
            l.add(Lang.t(p, "duels.sb.rank", placed ? DuelRank.label(p, d) : Lang.t(p, "duels.sb.unranked", d.rankedGames, DuelRank.PLACEMENT)));
            l.add(placed ? Lang.t(p, "duels.sb.elo", d.rankedElo) : Lang.t(p, "duels.sb.elo.later"));
            l.add(" ");
            int games = d.duelWins + d.duelLosses;
            l.add(Lang.t(p, "duels.sb.record", d.duelWins, d.duelLosses));
            l.add(Lang.t(p, "duels.sb.rate", games == 0 ? 0 : Math.round(d.duelWins * 100.0 / games)));
            l.add(Lang.t(p, "duels.sb.rankedwins", d.duelRankedWins));
            l.add("  ");
            int q = 0;
            for (var s : queues.values()) q += s.size();
            l.add(inQueue(p) ? Lang.t(p, "duels.sb.inqueue") : Lang.t(p, "duels.sb.live", matches.size() / 2, q));
            l.add(Lang.t(p, "sb.coins", Text.fmt(d.coins)));
        } else {
            Player o = Bukkit.getPlayer(m.other(p.getUniqueId()));
            l.add(Lang.t(p, "duels.sb.mode", m.mode.name, Lang.t(p, m.old ? "duels.style.old.short" : "duels.style.new.short")));
            l.add(Lang.t(p, "duels.sb.opponent", name(m, m.other(p.getUniqueId()))));
            if (m.bot != null) l.add(Lang.t(p, "duels.sb.bot", m.bot.level.color + Lang.t(p, m.bot.level.key())));
            if (o != null) l.add(Lang.t(p, "duels.sb.ping", p.getPing(), o.getPing()));
            l.add(Lang.t(p, "duels.sb.time", Text.mmss((int) ((System.currentTimeMillis() - m.started) / 1000))));
            if (m.mode == Mode.BOXING) l.add(Lang.t(p, "duels.sb.hits", m.hits.getOrDefault(p.getUniqueId(), 0), m.hits.getOrDefault(m.other(p.getUniqueId()), 0)));
            if (m.ranked) {
                PlayerData d = plugin.data(p);
                l.add(Lang.t(p, "duels.sb.rank", DuelRank.placed(d) ? DuelRank.label(p, d) : Lang.t(p, "duels.sb.unranked", d.rankedGames, DuelRank.PLACEMENT)));
                if (DuelRank.placed(d)) l.add(Lang.t(p, "duels.sb.elo", d.rankedElo));
            };
        }
        Boards.gameBoard(p, SideLook.DUELS, m == null ? "1v1" : m.ranked ? "Ranked" : m.mode.name, l);
    }

    // ---------------------------------------------------------------- separation of matches

    /** Visibility zone (GameLobby shows players only to their own zone). */
    public String zone(Player p) {
        Match m = matches.get(p.getUniqueId());
        return m == null ? "duels" : "duels#" + m.id;
    }

    /** The match a player fights in, or the one they watch (staff following a fighter see its arrows and its bot too). */
    private Match seenMatch(Player p) {
        Match m = matches.get(p.getUniqueId());
        if (m != null) return m;
        Player t = plugin.watch().target(p);
        return t == null ? null : matches.get(t.getUniqueId());
    }

    private boolean sameMatch(Player a, Player b) {
        Match m = seenMatch(a);
        return m != null && m == seenMatch(b);
    }

    /** Arrows, potions, pearls and items of one match are invisible to everyone else. */
    @EventHandler
    public void onSpawn(EntitySpawnEvent e) {
        if (!isWorld(e.getEntity().getWorld())) return;
        Player owner = e.getEntity() instanceof Projectile pr && pr.getShooter() instanceof Player s ? s : null;
        // the AI's arrows, potions and pearls: seen only by its player (and staff watching them)
        if (owner == null && e.getEntity() instanceof Projectile pr && pr.getShooter() instanceof org.bukkit.entity.Mannequin bm) {
            Match bmm = matches.get(bm.getUniqueId());
            if (bmm != null) owner = Bukkit.getPlayer(bmm.a);
        }
        if (owner == null && e.getEntity() instanceof Item) {
            for (Entity n : e.getEntity().getNearbyEntities(3, 3, 3)) if (n instanceof Player pl && matches.containsKey(pl.getUniqueId())) { owner = pl; break; }
        }
        if (owner == null) return;
        Player o = owner;
        for (Player p : world.getPlayers()) if (!p.equals(o) && !sameMatch(p, o)) p.hideEntity(plugin, e.getEntity());
    }

    @EventHandler
    public void onLaunch(ProjectileLaunchEvent e) {
        if (!(e.getEntity().getShooter() instanceof Player s) || !isWorld(s.getWorld())) return;
        if (fighting(s) && matches.get(s.getUniqueId()).countdown > 0) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onSplash(PotionSplashEvent e) {
        Player s = e.getEntity().getShooter() instanceof Player sp ? sp : null;
        if (s == null && e.getEntity().getShooter() instanceof org.bukkit.entity.Mannequin bm && matches.get(bm.getUniqueId()) != null) s = Bukkit.getPlayer(matches.get(bm.getUniqueId()).a);
        if (s == null || !isWorld(s.getWorld())) return;
        Player shooter = s;
        if (e.getEntity().getShooter() instanceof org.bukkit.entity.Mannequin bm) {
            // the AI's potion heals the AI (and its player when they stand in it), nobody of another match
            for (LivingEntity le : new ArrayList<>(e.getAffectedEntities()))
                if (le instanceof Player p && !p.equals(shooter) && !sameMatch(p, shooter) || le instanceof org.bukkit.entity.Mannequin o && !o.equals(bm)) e.setIntensity(le, 0);
            Match bmm = matches.get(bm.getUniqueId());
            if (bmm != null && bmm.bot != null && e.getIntensity(shooter) > 0) bmm.bot.brain.onOpponentHealed(8 * e.getIntensity(shooter));
            return;
        }
        // a player's potion seen by the AI: it reckons their health went up
        Match sm = matches.get(s.getUniqueId());
        if (sm != null && sm.bot != null && e.getIntensity(s) > 0) sm.bot.brain.onOpponentHealed(8 * e.getIntensity(s));
        for (LivingEntity le : new ArrayList<>(e.getAffectedEntities()))
            if (le instanceof Player p && !p.equals(s) && !sameMatch(p, s)) e.setIntensity(le, 0);
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onFish(PlayerFishEvent e) {
        if (isWorld(e.getPlayer().getWorld()) && e.getCaught() instanceof Player c && !sameMatch(c, e.getPlayer())) e.setCancelled(true);
    }

    // ---------------------------------------------------------------- combat

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onDamage(EntityDamageEvent e) {
        if (!(e.getEntity() instanceof Player p) || !isWorld(p.getWorld())) return;
        Match m = matches.get(p.getUniqueId());
        if (m == null || m.over || m.countdown > 0) {
            e.setCancelled(true);
            return;
        }
        Player attacker = null;
        UUID attackerId = null;
        if (e instanceof EntityDamageByEntityEvent ed) {
            attacker = ed.getDamager() instanceof Player a ? a : ed.getDamager() instanceof Projectile pr && pr.getShooter() instanceof Player s ? s : null;
            if (attacker != null && !sameMatch(attacker, p)) {
                e.setCancelled(true);
                return;
            }
            if (attacker != null) attackerId = attacker.getUniqueId();
            else if (m.bot != null && (ed.getDamager().equals(m.bot.body) || ed.getDamager() instanceof Projectile pr && m.bot.body.equals(pr.getShooter()))) attackerId = m.b;
        }
        e.setCancelled(false);
        if (e.getCause() == EntityDamageEvent.DamageCause.FALL && !m.mode.build) {
            e.setCancelled(true);
            return;
        }
        // in spleef nobody fights: only the floor
        if (m.mode.spleef()) {
            e.setCancelled(true);
            return;
        }
        if (m.mode == Mode.SUMO) {
            // knockback only
            e.setDamage(0);
            return;
        }
        if (m.mode == Mode.BOXING) {
            e.setDamage(0);
            if (attackerId != null && (e.getCause() == EntityDamageEvent.DamageCause.ENTITY_ATTACK || attacker == null)) {
                int n = m.hits.merge(attackerId, 1, Integer::sum);
                if (attacker != null) attacker.sendActionBar(Text.mm(Lang.t(attacker, "duels.boxing.bar", n)));
                if (n >= 100) end(m, attackerId, "duels.end.boxing");
            }
            return;
        }
        if (p.getHealth() - e.getFinalDamage() <= 0) {
            // Netherite: a totem in hand saves them, as in the normal game
            if (m.mode == Mode.NETHERITE && (p.getInventory().getItemInMainHand().getType() == Material.TOTEM_OF_UNDYING
                    || p.getInventory().getItemInOffHand().getType() == Material.TOTEM_OF_UNDYING)) return;
            e.setCancelled(true);
            end(m, m.other(p.getUniqueId()), attackerId != null ? "duels.end.kill" : "duels.end.died");
        }
    }

    /** When each player last swung an arm (server tick): the AI sees a swing coming like a player would. */
    private final Map<UUID, Long> swings = new HashMap<>();

    @EventHandler(priority = EventPriority.MONITOR)
    public void onSwing(io.papermc.paper.event.player.PlayerArmSwingEvent e) {
        if (isWorld(e.getPlayer().getWorld()) && matches.containsKey(e.getPlayer().getUniqueId())) swings.put(e.getPlayer().getUniqueId(), (long) Bukkit.getCurrentTick());
    }

    /** The bot is hit: only by its own player, by the rules of the mode; it falls like a player. */
    @EventHandler(priority = EventPriority.HIGHEST)
    public void onBotDamage(EntityDamageEvent e) {
        if (!(e.getEntity() instanceof org.bukkit.entity.Mannequin body) || !body.getScoreboardTags().contains("duel_bot")) return;
        Match m = matches.get(body.getUniqueId());
        if (m == null || m.over || m.countdown > 0) {
            e.setCancelled(true);
            return;
        }
        Player attacker = null;
        if (e instanceof EntityDamageByEntityEvent ed) {
            attacker = ed.getDamager() instanceof Player a ? a : ed.getDamager() instanceof Projectile pr && pr.getShooter() instanceof Player s ? s : null;
            if (attacker != null && !attacker.getUniqueId().equals(m.a)) {
                e.setCancelled(true);
                return;
            }
            // its own arrows and potions never hurt it
            if (attacker == null && ed.getDamager() instanceof Projectile pr && body.equals(pr.getShooter())) {
                e.setCancelled(true);
                return;
            }
        }
        e.setCancelled(false);
        if (e.getCause() == EntityDamageEvent.DamageCause.FALL && !m.mode.build) {
            e.setCancelled(true);
            return;
        }
        // spleef: nobody fights, only the floor
        if (m.mode.spleef()) {
            e.setCancelled(true);
            return;
        }
        // an axe on its raised shield takes the shield out for 5 s, as it would a player's
        if (attacker != null && e instanceof EntityDamageByEntityEvent && attacker.getInventory().getItemInMainHand().getType().name().endsWith("_AXE") && m.bot.shieldHitByAxe()) {
            e.setCancelled(true);
            return;
        }
        m.bot.hurt(m.mode == Mode.SUMO || m.mode == Mode.BOXING ? 1 : e.getFinalDamage(), e instanceof EntityDamageByEntityEvent);
        if (m.mode == Mode.SUMO) {
            e.setDamage(0);
            return;
        }
        if (m.mode == Mode.BOXING) {
            e.setDamage(0);
            if (attacker != null) {
                int n = m.hits.merge(attacker.getUniqueId(), 1, Integer::sum);
                attacker.sendActionBar(Text.mm(Lang.t(attacker, "duels.boxing.bar", n)));
                if (n >= 100) end(m, attacker.getUniqueId(), "duels.end.boxing");
            }
            return;
        }
        // (the final damage is what is left after the golden hearts took theirs)
        if (body.getHealth() - e.getFinalDamage() <= 0) {
            e.setCancelled(true);
            if (m.mode == Mode.NETHERITE && m.bot.useTotem()) return;
            end(m, m.a, attacker != null ? "duels.end.kill" : "duels.end.died");
        }
    }

    // ---------------------------------------------------------------- against the AI

    /** The player's chosen style for AI matches (old = 1.8 combat). */
    private final Map<UUID, Boolean> botStyle = new HashMap<>();
    private static final Mode[] BOT_MODES = {Mode.SUMO, Mode.BOXING, Mode.CLASSIC, Mode.NODEBUFF, Mode.GAPPLE, Mode.COMBO, Mode.ARCHER,
            Mode.NETHERITE, Mode.MACE, Mode.SPLEEF, Mode.BOW_SPLEEF};

    /** Step one: the mode. */
    public void botMenu(Player p) {
        Menu m = Menu.paint(p, 5, Lang.t(p, "duels.title.bot"));
        PlayerData d = plugin.data(p);
        m.set(4, Items.make(Material.ZOMBIE_HEAD, Lang.t(p, "duels.bot.info"), Lang.lines(p, "duels.bot.info.lore", d.duelBotWins, d.duelBotLosses)));
        int[] slots = {19, 20, 21, 22, 23, 24, 25, 29, 30, 32, 33};
        for (int i = 0; i < BOT_MODES.length; i++) {
            Mode mode = BOT_MODES[i];
            List<String> lore = new ArrayList<>(Lang.lines(p, "duels.mode." + mode.key() + ".lore"));
            lore.add("");
            lore.add(Lang.t(p, "duels.bot.pickmode"));
            m.set(slots[i], Items.make(mode.icon, "<red><bold>" + mode.name, lore), e -> botLevelMenu(p, mode));
        }
        m.set(36, Items.make(Material.ARROW, Lang.t(p, "word.close")), e -> p.closeInventory());
        m.fill(Material.GRAY_STAINED_GLASS_PANE);
        p.openInventory(m.getInventory());
    }

    /** Step two: how good the AI is (and the combat style). */
    private void botLevelMenu(Player p, Mode mode) {
        Menu m = Menu.paint(p, 4, Lang.t(p, "duels.title.botlevel", mode.name));
        Material[] icons = {Material.LIME_CONCRETE, Material.YELLOW_CONCRETE, Material.ORANGE_CONCRETE, Material.RED_CONCRETE, Material.PURPLE_CONCRETE};
        DuelBot.Level[] levels = DuelBot.Level.values();
        for (int i = 0; i < levels.length; i++) {
            DuelBot.Level lv = levels[i];
            m.set(11 + i, Items.make(icons[i], lv.color + "<bold>" + Lang.t(p, lv.key()), Lang.lines(p, lv.key() + ".lore")), e -> startBot(p, mode, lv));
        }
        boolean old = botStyle.getOrDefault(p.getUniqueId(), true);
        if (!mode.modernOnly) m.set(22, Items.make(old ? Material.GOLDEN_SWORD : Material.NETHERITE_SWORD, Lang.t(p, "duels.bot.style", Lang.t(p, old ? "duels.style.old.short" : "duels.style.new.short")),
                Lang.lines(p, "duels.bot.style.lore")), e -> {
            botStyle.put(p.getUniqueId(), !old);
            botLevelMenu(p, mode);
        });
        m.set(27, Items.make(Material.ARROW, Lang.t(p, "word.back")), e -> botMenu(p));
        m.fill(Material.GRAY_STAINED_GLASS_PANE);
        p.openInventory(m.getInventory());
    }

    private static final String[] BOT_SKINS = {"steve", "alex", "ari", "efe", "kai", "makena", "noor", "sunny", "zuri"};

    private void startBot(Player p, Mode mode, DuelBot.Level lv) {
        p.closeInventory();
        if (fighting(p)) return;
        leaveQueue(p);
        int slot = -1;
        Arena arena;
        if (mode.spleef()) {
            for (int s = 0; s < SPLEEF_SLOTS; s++) if (!busySlots.contains(SPLEEF_BASE + s)) { slot = SPLEEF_BASE + s; break; }
            if (slot < 0) {
                Lang.msg(p, "duels.full");
                return;
            }
            busySlots.add(slot);
            arena = spleefArena(slot - SPLEEF_BASE);
        } else arena = mode == Mode.SUMO ? pick("sumo", sumoArenas) : pick("pvp", pvpArenas);
        if (arena == null) {
            Lang.msg(p, "duels.notready");
            return;
        }
        boolean old = !mode.modernOnly && botStyle.getOrDefault(p.getUniqueId(), true);
        String skin = BOT_SKINS[rnd.nextInt(BOT_SKINS.length)];
        boolean slim = skin.equals("alex") || skin.equals("ari") || skin.equals("noor") || skin.equals("sunny") || skin.equals("zuri") || skin.equals("makena");
        String botName = "AI " + Lang.t(Lang.Language.CS, lv.key());
        plugin.leaveQueues(p);
        plugin.cosmetics().turnOff(p);
        p.teleport(arena.a());
        Location botAt = botSpawn(arena, mode);
        // an entity only lives (moves, is seen) in a chunk near a player: keep this one going
        world.getChunkAt(botAt).addPluginChunkTicket(plugin);
        org.bukkit.entity.Mannequin body = world.spawn(botAt, org.bukkit.entity.Mannequin.class, b -> {
            b.setProfile(io.papermc.paper.datacomponent.item.ResolvableProfile.resolvableProfile().skinPatch(sp -> sp.body(net.kyori.adventure.key.Key.key("minecraft", "entity/player/" + (slim ? "slim/" : "wide/") + skin))
                    .model(slim ? org.bukkit.profile.PlayerTextures.SkinModel.SLIM : org.bukkit.profile.PlayerTextures.SkinModel.CLASSIC)).build());
            b.setPersistent(false);
            b.setImmovable(false);
            b.setDescription(null);
            b.addScoreboardTag("duel_bot");
            b.customName(Text.mm(lv.color + "<bold>[AI]</bold> <white>" + botName));
            b.setCustomNameVisible(true);
            b.setMaximumNoDamageTicks(mode == Mode.COMBO ? 3 : 20);
        });
        DuelBot.equip(body, mode);
        // only its own player sees it (other matches may share the arena)
        for (Player o : world.getPlayers()) if (!o.equals(p)) o.hideEntity(plugin, body);
        Match m = new Match(nextMatch++, mode, old, false, p.getUniqueId(), body.getUniqueId(), arena, slot);
        // sumo platforms and spleef floors: the AI sees where the middle and the edge are
        Location center = mode == Mode.SUMO || mode.spleef() ? arena.a().clone().add(arena.b()).multiply(0.5) : null;
        m.bot = new DuelBot(body, lv, mode, old, center, b -> onSpleefFloor(m, b));
        plugin.discord().gameLog("🤖 **" + p.getName() + "** `[Duels]` vs AI (" + lv.name().toLowerCase() + "), " + mode.name + ", aréna " + arena.name());
        m.botChunk = botAt.getChunk();
        matches.put(p.getUniqueId(), m);
        matches.put(body.getUniqueId(), m);
        heal(p);
        p.setInvulnerable(false);
        p.setGameMode(mode == Mode.SPLEEF ? GameMode.SURVIVAL : GameMode.ADVENTURE);
        kit(p, mode);
        p.setMaximumNoDamageTicks(mode == Mode.COMBO ? 3 : 20);
        p.showTitle(Title.title(Text.mm("<red>" + PackIcons.title(mode.name)), Text.mm(Lang.t(p, "duels.bot.vs", lv.color + Lang.t(p, lv.key()), arena.name())),
                Title.Times.times(Duration.ofMillis(200), Duration.ofSeconds(2), Duration.ofMillis(300))));
        Lang.msg(p, "duels.bot.start", mode.name, lv.color + Lang.t(p, lv.key()), Lang.t(p, old ? "duels.style.old.short" : "duels.style.new.short"), arena.name());
        plugin.gameLobby().refreshVisibility();
    }

    /**
     * Where the bot starts: on a sumo platform its normal spawn; in a PvP arena (their spawns can be far too far
     * apart for an entity to live near the player) its own spawn when that is close enough, else on the ground about
     * 24 blocks from the player, towards the middle: far enough to drink in peace.
     */
    private Location botSpawn(Arena arena, Mode mode) {
        if (mode == Mode.SUMO || mode.spleef()) return arena.b();
        Location a = arena.a();
        org.bukkit.util.Vector dir = arena.b().toVector().subtract(a.toVector()).setY(0);
        if (dir.lengthSquared() < 1 || dir.length() <= 40) return arena.b();
        dir.normalize();
        for (int d : new int[]{24, 22, 26, 20, 28, 18, 16, 14, 12, 10, 8}) {
            Location spot = a.clone().add(dir.clone().multiply(d));
            Location g = ground(spot.getBlockX(), spot.getBlockZ(), 0, a.getBlockY() + 6);
            if (Math.abs(g.getY() - a.getY()) <= 5 && g.clone().add(0, -1, 0).getBlock().getType().isSolid()) {
                g.setDirection(a.toVector().subtract(g.toVector()));
                g.setPitch(0);
                return g;
            }
        }
        return arena.b();
    }

    /** Every tick: the bots think and move; a bot that fell off the arena loses. */
    private void botTick() {
        for (Match m : new java.util.HashSet<>(matches.values())) {
            if (m.bot == null || m.over || m.countdown > 0) continue;
            if (!m.bot.body.isValid()) {
                end(m, m.a, "duels.end.died");
                continue;
            }
            if (m.bot.body.getLocation().getY() < m.arena.minY()) {
                end(m, m.a, m.mode == Mode.SUMO ? "duels.end.sumo" : "duels.end.void");
                continue;
            }
            Player pl = Bukkit.getPlayer(m.a);
            if (pl != null && !m.botShown) {
                // the fight starts: send the bot to its player afresh, and note where things stand
                m.botShown = true;
                pl.hideEntity(plugin, m.bot.body);
                pl.showEntity(plugin, m.bot.body);
                Location b = m.bot.body.getLocation();
                plugin.getLogger().info("Duels AI: " + pl.getName() + " vs bot at " + b.getBlockX() + " " + b.getBlockY() + " " + b.getBlockZ()
                        + ", " + (int) b.distance(pl.getLocation()) + " blocks away, sees it: " + pl.canSee(m.bot.body) + ", chunk ticking: " + b.getChunk().isEntitiesLoaded());
            }
            m.bot.tick(pl, pl == null ? -1000 : swings.getOrDefault(pl.getUniqueId(), -1000L));
            // staff following the player see the bot too
            if (pl != null) for (Player w : world.getPlayers()) if (pl.equals(plugin.watch().target(w)) && !w.canSee(m.bot.body)) w.showEntity(plugin, m.bot.body);
        }
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onRegen(EntityRegainHealthEvent e) {
        if (!(e.getEntity() instanceof Player p) || !isWorld(p.getWorld())) return;
        Match m = matches.get(p.getUniqueId());
        // UHC: no natural regeneration, only golden apples
        if (m != null && m.mode == Mode.MINI_UHC && (e.getRegainReason() == EntityRegainHealthEvent.RegainReason.SATIATED || e.getRegainReason() == EntityRegainHealthEvent.RegainReason.REGEN))
            e.setCancelled(true);
    }

    @EventHandler
    public void onFood(FoodLevelChangeEvent e) {
        if (!(e.getEntity() instanceof Player p) || !isWorld(p.getWorld())) return;
        Match m = matches.get(p.getUniqueId());
        if (m == null || m.mode != Mode.MINI_UHC) e.setCancelled(true);
    }

    @EventHandler
    public void onMove(PlayerMoveEvent e) {
        Player p = e.getPlayer();
        if (!isWorld(p.getWorld())) return;
        Match m = matches.get(p.getUniqueId());
        if (m == null) {
            // staff watching a match may be anywhere in the world
            if (e.getTo().getY() < 20 && lobby != null && p.getGameMode() != GameMode.SPECTATOR && !plugin.watch().isWatching(p)) p.teleport(lobby);
            return;
        }
        if (m.over) return;
        if (m.countdown > 0 && e.hasChangedPosition() && (e.getFrom().getX() != e.getTo().getX() || e.getFrom().getZ() != e.getTo().getZ())) {
            Location back = e.getFrom().clone();
            back.setYaw(e.getTo().getYaw());
            back.setPitch(e.getTo().getPitch());
            e.setTo(back);
            return;
        }
        if (e.getTo().getY() < m.arena.minY()) end(m, m.other(p.getUniqueId()), m.mode == Mode.SUMO ? "duels.end.sumo" : "duels.end.void");
    }

    // ---------------------------------------------------------------- blocks (Mini UHC copies only)

    private static long key(int x, int y, int z) {
        return ((long) (x + 30000) << 38) | ((long) (y + 2048) << 26) | (z + 30000);
    }

    private void remember(Match m, BlockState s) {
        m.changed.putIfAbsent(key(s.getX(), s.getY(), s.getZ()), s.getBlockData().clone());
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onPlace(BlockPlaceEvent e) {
        Player p = e.getPlayer();
        if (!isWorld(p.getWorld()) || p.getGameMode() == GameMode.CREATIVE && !fighting(p)) return;
        Match m = matches.get(p.getUniqueId());
        if (m == null || !m.mode.build || m.countdown > 0 || m.over) {
            e.setCancelled(true);
            return;
        }
        remember(m, e.getBlockReplacedState());
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onBreak(BlockBreakEvent e) {
        Player p = e.getPlayer();
        if (!isWorld(p.getWorld()) || p.getGameMode() == GameMode.CREATIVE && !fighting(p)) return;
        Match m = matches.get(p.getUniqueId());
        if (m != null && m.mode == Mode.SPLEEF) {
            boolean floor = !m.over && m.countdown == 0 && onSpleefFloor(m, e.getBlock());
            e.setCancelled(!floor);
            if (floor) e.setDropItems(false);
            return;
        }
        if (m == null || !m.mode.build || m.countdown > 0 || m.over) {
            e.setCancelled(true);
            return;
        }
        remember(m, e.getBlock().getState());
        e.setDropItems(false);
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onBucket(PlayerBucketEmptyEvent e) {
        Player p = e.getPlayer();
        if (!isWorld(p.getWorld())) return;
        Match m = matches.get(p.getUniqueId());
        if (m == null || !m.mode.build || m.countdown > 0) {
            e.setCancelled(true);
            return;
        }
        remember(m, e.getBlock().getState());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onFlow(BlockFromToEvent e) {
        if (!isWorld(e.getBlock().getWorld())) return;
        // water and lava spread inside a Mini UHC copy belong to the match there
        for (Match m : matches.values())
            if (m.mode.build && e.getToBlock().getLocation().distanceSquared(m.arena.a()) < 150 * 150) {
                remember(m, e.getToBlock().getState());
                break;
            }
    }

    @EventHandler
    public void onInvClick(org.bukkit.event.inventory.InventoryClickEvent e) {
        if (e.getWhoClicked() instanceof Player p && isWorld(p.getWorld()) && !fighting(p) && p.getGameMode() != GameMode.CREATIVE) e.setCancelled(true);
    }

    @EventHandler
    public void onSwap(org.bukkit.event.player.PlayerSwapHandItemsEvent e) {
        if (isWorld(e.getPlayer().getWorld()) && !fighting(e.getPlayer()) && e.getPlayer().getGameMode() != GameMode.CREATIVE) e.setCancelled(true);
    }

    @EventHandler
    public void onDrop(PlayerDropItemEvent e) {
        if (!isWorld(e.getPlayer().getWorld())) return;
        Match m = matches.get(e.getPlayer().getUniqueId());
        if (m == null || !m.mode.build) e.setCancelled(true);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        Player p = e.getPlayer();
        for (var q : queues.values()) q.remove(p.getUniqueId());
        swings.remove(p.getUniqueId());
        challenges.remove(p.getUniqueId());
        Match m = matches.get(p.getUniqueId());
        if (m != null && !m.over) end(m, m.other(p.getUniqueId()), "duels.end.quit");
    }

    /** /duel aistats: every AI fighting now, with its numbers and its share of the tick. */
    private void aiStats(Player p) {
        Text.msg(p, "<dark_gray>----- <white>Duels AI <dark_gray>-----");
        double total = 0;
        for (DuelBot d : DuelBot.LIVE.values()) {
            Match m = matches.get(d.body.getUniqueId());
            Player pl = m == null ? null : Bukkit.getPlayer(m.a);
            Text.msg(p, d.level.color + d.level.name() + " <gray>vs " + (pl != null ? pl.getName() : "AI test") + ": " + DuelSpar.line(d));
            if (d.thinks > 0) total += d.nanos / 1000.0 / d.thinks;
        }
        Text.msg(p, String.format(java.util.Locale.ROOT, "<gray>%d AI, dohromady <white>%.1f µs<gray>/tick (z 50 000 µs); server %.2f ms/tick, TPS %.1f",
                DuelBot.LIVE.size(), total, Bukkit.getAverageTickTime(), Bukkit.getTPS()[0]));
    }

    public void shutdown() {
        spar.stopAll();
        for (Match m : new java.util.HashSet<>(matches.values())) {
            m.over = true;
            finish(m);
        }
    }

    /** For the admin start/stop commands of other games (unused here). */
    public void forceStop(CommandSender s) {
        shutdown();
    }
}
