package eu.theredline.core.pl;

import eu.theredline.core.Lang;
import eu.theredline.core.Menu;
import eu.theredline.core.PlayerData;
import eu.theredline.core.RedlineCore;
import eu.theredline.core.Sidebar;
import eu.theredline.core.Text;
import eu.theredline.core.ttt.VoidGenerator;
import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.GameRules;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.WorldBorder;
import org.bukkit.WorldCreator;
import org.bukkit.attribute.Attribute;
import org.bukkit.block.Block;
import org.bukkit.block.BlockState;
import org.bukkit.block.data.BlockData;
import org.bukkit.command.CommandSender;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Item;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.entity.TNTPrimed;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockExplodeEvent;
import org.bukkit.event.block.BlockFormEvent;
import org.bukkit.event.block.BlockFromToEvent;
import org.bukkit.event.block.BlockMultiPlaceEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityChangeBlockEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.inventory.CraftItemEvent;
import org.bukkit.event.player.PlayerBucketEmptyEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.PotionMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.potion.PotionType;

import java.time.Duration;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import eu.theredline.core.Items;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Random;
import java.util.Set;
import java.util.UUID;

/**
 * Pillars ("Item Chaos"): up to 12 players, each on top of a one-block pillar high above the void.
 * Everyone gets something every 5 seconds, mostly blocks to build with; weapons and armour are rare. Falling
 * means death, the last one standing wins. After 3 minutes the border closes in on the middle.
 * Five maps (PlMaps): Void Spires, Magma Peaks, Frozen Spires, Sky Garden and Crystal Depths.
 */
public final class Pillars implements Listener, eu.theredline.core.Arena {
    public enum Phase { IDLE, COUNTDOWN, CAGE, PLAYING, ENDING }

    /** The maps: name, world, pillar block, accent band, the block players stand on (null = the pillar's), the light in the spire, time of day. See PlMaps. */
    public enum Theme {
        VOID("Void Spires", "pillars_void", "bedrock", "polished_blackstone", null, "sea_lantern", 6000),
        MAGMA("Magma Peaks", "pillars_magma", "basalt[axis=y]", "magma_block", null, "shroomlight", 13000),
        ICE("Frozen Spires", "pillars_ice", "packed_ice", "blue_ice", "snow_block", "sea_lantern", 23000),
        SKY("Sky Garden", "pillars_sky", "stripped_oak_log[axis=y]", "moss_block", "grass_block", "glowstone", 1000),
        CRYSTAL("Crystal Depths", "pillars_crystal", "calcite", "amethyst_block", null, "pearlescent_froglight", 18000);

        public final String name, world, pillar, accent, cap, light;
        final long time;

        Theme(String name, String world, String pillar, String accent, String cap, String light, long time) {
            this.name = name;
            this.world = world;
            this.pillar = pillar;
            this.accent = accent;
            this.cap = cap;
            this.light = light;
            this.time = time;
        }
    }

    /** One per round, shown on the sidebar. Only a vote brings one in: without it the round is NONE, the classic game. */
    public enum Modifier { NONE, RAPID_ITEMS, BETTER_LOOT, HIGH_JUMP, DOUBLE_JUMP, SPEED, MOON_GRAVITY, LUCKY_BLOCKS }

    /** Every 45 seconds of a round with a modifier one of these happens to everyone still alive. The classic game has none. */
    private enum Event { PUNCH_BOW, LUCKY_DROP, TNT_RAIN, SWAP, SNOWBALL_STORM, LEVITATION, PEARL_PARTY, GOLDEN_HOUR }

    private static final int EVENT_EVERY = 45;
    private Modifier modifier = Modifier.NONE;
    /** VIP votes for the next round's modifier (VIP+ counts twice). */
    private final Map<UUID, Modifier> modVotes = new HashMap<>();

    public static final int Y = 64, PILLARS = 12, RADIUS = 13, VOID_Y = Y - 55, BOTTOM = Y - 45, BUILD_TOP = Y + 20, VERSION = 1;
    private static final int CAGE_SECONDS = 3, ITEM_EVERY = 5, SHRINK_AT = 180, SHRINK_SECONDS = 60, END_AT = 360;
    private static final int BORDER = RADIUS * 2 + 24, BORDER_END = 7;

    private final RedlineCore plugin;
    private final int id;
    private final Random rnd = new Random();
    private final Map<Theme, World> worlds = new EnumMap<>(Theme.class);
    private Theme theme = Theme.VOID;
    private int mapIndex;
    private World world;
    private Phase phase = Phase.IDLE;
    private int countdown, elapsed, endTimer;

    private final LinkedHashSet<UUID> queue = new LinkedHashSet<>();
    /** Everyone in the round (the dead watch as spectators) -> their pillar. */
    private final Map<UUID, Integer> players = new LinkedHashMap<>();
    private final Set<UUID> alive = new HashSet<>();
    private final Map<UUID, Integer> kills = new HashMap<>();
    private final Map<UUID, UUID> lastHit = new HashMap<>();
    private final Map<UUID, Long> lastHitAt = new HashMap<>();
    /** Players just let out of their cage: the drop onto the pillar doesn't hurt (until they land, at most a few seconds). */
    private final Map<UUID, Long> softLanding = new HashMap<>();
    private final Map<Long, BlockData> original = new HashMap<>();
    private final Map<Lang.Language, BossBar> queueBars = new EnumMap<>(Lang.Language.class);
    private final eu.theredline.core.MapVote votes = new eu.theredline.core.MapVote();
    /** What each player got lately: it doesn't come again so soon. */
    private final Map<UUID, java.util.ArrayDeque<Material>> recent = new HashMap<>();
    /** Lucky blocks standing in the arena now (their keys): breaking one rolls what happens. */
    private final Set<Long> lucky = new HashSet<>();
    private static final Material LUCKY = Material.YELLOW_GLAZED_TERRACOTTA;

    public Pillars(RedlineCore plugin, int id) {
        this.plugin = plugin;
        this.id = id;
        for (Lang.Language l : Lang.Language.values())
            queueBars.put(l, BossBar.bossBar(Component.empty(), 0f, BossBar.Color.PURPLE, BossBar.Overlay.PROGRESS));
    }

    public static boolean isWorld(String name) {
        return name.startsWith("pillars_");
    }

    public void start() {
        for (Theme t : Theme.values()) worlds.put(t, load(t));
        plugin.getLogger().info("Pillars loot: " + BLOCKS.size() + " blocks, " + SHAPES.size() + " shapes, " + EVERYTHING.size() + " other items");
        useMap(0);
        Bukkit.getScheduler().runTaskTimer(plugin, this::second, 20L, 20L);
    }

    private void useMap(int index) {
        mapIndex = index;
        theme = Theme.values()[Math.floorMod(index, Theme.values().length)];
        world = worlds.get(theme);
    }

    // ---------------------------------------------------------------- the maps

    private World load(Theme t) {
        World w = new WorldCreator(eu.theredline.core.MapEdits.restore(t.world + (id > 1 ? "_" + id : ""))).generator(new VoidGenerator()).generateStructures(false).createWorld();
        w.setGameRule(GameRules.ADVANCE_TIME, false);
        w.setGameRule(GameRules.ADVANCE_WEATHER, false);
        w.setGameRule(GameRules.SPAWN_MOBS, false);
        w.setGameRule(GameRules.SPAWN_MONSTERS, false);
        w.setGameRule(GameRules.SPAWN_PHANTOMS, false);
        w.setGameRule(GameRules.SPAWN_PATROLS, false);
        w.setGameRule(GameRules.SPAWN_WANDERING_TRADERS, false);
        w.setGameRule(GameRules.SHOW_DEATH_MESSAGES, false);
        w.setGameRule(GameRules.SHOW_ADVANCEMENT_MESSAGES, false);
        w.setGameRule(GameRules.KEEP_INVENTORY, true);
        w.setGameRule(GameRules.IMMEDIATE_RESPAWN, true);
        w.setGameRule(GameRules.RANDOM_TICK_SPEED, 0);
        w.setGameRule(GameRules.FIRE_SPREAD_RADIUS_AROUND_PLAYER, 0);
        w.setTime(t.time);
        w.setStorm(false);
        w.setSpawnLocation(0, Y + 10, 0);
        NamespacedKey key = new NamespacedKey(plugin, "pillars_version");
        Integer built = w.getPersistentDataContainer().get(key, PersistentDataType.INTEGER);
        boolean edited = eu.theredline.core.MapEdits.edited(w.getName());
        if ((built == null || built != VERSION) && !edited) {
            build(w, t);
            w.getPersistentDataContainer().set(key, PersistentDataType.INTEGER, VERSION);
            w.save();
            plugin.getLogger().info("Built the Pillars map " + t.name + " (#" + id + ")");
        }
        // a map changed in the editor: the round reset puts back what is in it now, not the map from code
        if (edited) PLANS.computeIfAbsent(t, k -> snapshot(w));
        return w;
    }

    static int[] pillar(int i) {
        return PlMaps.pillar(i);
    }

    private static void put(World w, int x, int y, int z, String s) {
        w.getBlockAt(x, y, z).setBlockData(Bukkit.createBlockData(s.contains(":") ? s : "minecraft:" + s), false);
    }

    /** Each map's blocks as they must be (built from PlMaps once). */
    private static final Map<Theme, Map<Long, BlockData>> PLANS = new EnumMap<>(Theme.class);

    static Map<Long, BlockData> plan(Theme t) {
        return PLANS.computeIfAbsent(t, k -> {
            Map<Long, BlockData> out = new HashMap<>();
            PlMaps.of(k).forEach((key, s) -> out.put(key, Bukkit.createBlockData("minecraft:" + s)));
            return out;
        });
    }

    /** Every block of the map as it stands in the world (for a map saved in the editor). */
    private static Map<Long, BlockData> snapshot(World w) {
        Map<Long, BlockData> out = new HashMap<>();
        for (int x = -PlMaps.R; x <= PlMaps.R; x++) for (int z = -PlMaps.R; z <= PlMaps.R; z++) for (int y = PlMaps.MIN_Y; y <= PlMaps.MAX_Y; y++) {
            Block b = w.getBlockAt(x, y, z);
            if (!b.getType().isAir()) out.put(PlMaps.key(x, y, z), b.getBlockData().clone());
        }
        return out;
    }

    private static void build(World w, Theme t) {
        for (int x = -PlMaps.R; x <= PlMaps.R; x++) for (int z = -PlMaps.R; z <= PlMaps.R; z++) for (int y = PlMaps.MIN_Y; y <= PlMaps.MAX_Y; y++) {
            Block b = w.getBlockAt(x, y, z);
            if (!b.getType().isAir()) b.setType(Material.AIR, false);
        }
        plan(t).forEach((k, d) -> w.getBlockAt(PlMaps.x(k), PlMaps.y(k), PlMaps.z(k)).setBlockData(d, false));
    }

    // ---------------------------------------------------------------- Arena

    public int id() { return id; }
    public World world() { return world; }
    public int waiting() { return queue.size(); }
    public boolean open() { return phase == Phase.IDLE || phase == Phase.COUNTDOWN; }
    @Override public int startsIn() { return phase == Phase.COUNTDOWN ? countdown : -1; }
    public int capacity() { return PILLARS; }
    private int min() { return Math.max(1, plugin.getConfig().getInt("pillars.min-players", 2)); }
    public boolean inQueue(Player p) { return queue.contains(p.getUniqueId()); }
    public boolean isPlaying(Player p) { return !open() && players.containsKey(p.getUniqueId()); }
    public eu.theredline.core.MapVote votes() { return votes; }
    public java.util.Collection<UUID> voters() { return queue; }
    public String[] mapNames() { return java.util.Arrays.stream(Theme.values()).map(t -> t.name).toArray(String[]::new); }
    public Material[] mapIcons() {
        return java.util.Arrays.stream(Theme.values()).map(t -> switch (t) {
            case VOID -> Material.BEDROCK;
            case MAGMA -> Material.MAGMA_BLOCK;
            case ICE -> Material.BLUE_ICE;
            case SKY -> Material.FLOWERING_AZALEA_LEAVES;
            case CRYSTAL -> Material.AMETHYST_CLUSTER;
        }).toArray(Material[]::new);
    }

    public String mapName() {
        if (open()) return Theme.values()[votes.leader(Theme.values().length, mapIndex + 1, queue)].name;
        return theme.name;
    }

    public int playingCount() {
        return (open() ? 0 : players.size()) + queue.size();
    }

    public String statusLine(Player viewer) {
        return switch (phase) {
            case IDLE -> Lang.t(viewer, "ttt.status.idle", queue.size(), min());
            case COUNTDOWN -> Lang.t(viewer, "ttt.status.countdown", countdown);
            default -> Lang.t(viewer, "ttt.status.ingame", alive.size());
        };
    }

    public String lobbyStatus(Player viewer) {
        return switch (phase) {
            case IDLE -> Lang.t(viewer, "wl.waiting");
            case COUNTDOWN -> Lang.t(viewer, "wl.starting", countdown);
            default -> Lang.t(viewer, "wl.running");
        };
    }

    private List<Player> online() {
        return players.keySet().stream().map(Bukkit::getPlayer).filter(Objects::nonNull).toList();
    }

    private List<Player> queued() {
        return queue.stream().map(Bukkit::getPlayer).filter(Objects::nonNull).toList();
    }

    // ---------------------------------------------------------------- queue

    public void join(Player p) {
        if (plugin.busy(p)) return;
        if (!plugin.lobby().isLobby(p.getWorld())) {
            Lang.msg(p, "ttt.lobbyfirst");
            return;
        }
        if (inQueue(p)) {
            Lang.msg(p, "pl.already");
            return;
        }
        plugin.leaveQueues(p);
        queue.add(p.getUniqueId());
        Lang.msg(p, "pl.joined", queue.size(), PILLARS);
        if (!open()) Lang.msg(p, "ttt.next");
        p.showBossBar(queueBars.get(Lang.of(p)));
        p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_PLING, 0.8f, 1.5f);
        plugin.gameLobby().enter(p);
        updateQueueBar();
    }

    public void leaveQueue(Player p) {
        if (!queue.remove(p.getUniqueId())) return;
        queueBars.values().forEach(p::hideBossBar);
        Lang.msg(p, "pl.leftqueue");
        plugin.lobby().giveLobbyItems(p);
        plugin.gameLobby().exitIfIdle(p);
        updateQueueBar();
    }

    public void forceStart(CommandSender s) {
        if (!open()) { Lang.msg(s, "ttt.err.running"); return; }
        if (queue.isEmpty()) { Lang.msg(s, "bw.err.empty"); return; }
        startGame();
    }

    public void forceStop(CommandSender s) {
        if (phase != Phase.PLAYING && phase != Phase.CAGE) { Lang.msg(s, "ttt.err.norun"); return; }
        endGame(null);
    }

    private void updateQueueBar() {
        queueBars.forEach((l, bar) -> {
            String text = switch (phase) {
                case COUNTDOWN -> Lang.t(l, "pl.bar.countdown", countdown, queue.size());
                case IDLE -> Lang.t(l, "pl.bar.waiting", queue.size(), min());
                default -> Lang.t(l, "pl.bar.inprogress", queue.size());
            };
            bar.name(Text.mm(text));
            bar.progress(phase == Phase.COUNTDOWN ? Math.max(0f, Math.min(1f, countdown / 60f)) : Math.min(1f, queue.size() / (float) min()));
        });
    }

    // ---------------------------------------------------------------- clock

    private void second() {
        queue.removeIf(u -> Bukkit.getPlayer(u) == null);
        switch (phase) {
            case IDLE -> {
                if (queue.size() >= min()) {
                    phase = Phase.COUNTDOWN;
                    countdown = 60;
                    for (Player p : queued()) Lang.msg(p, "ttt.enough", countdown);
                }
            }
            case COUNTDOWN -> {
                if (queue.size() < min()) {
                    phase = Phase.IDLE;
                    for (Player p : queued()) Lang.msg(p, "ttt.notenough");
                } else {
                    if (queue.size() >= PILLARS && countdown > 10) {
                        countdown = 10;
                        for (Player p : queued()) Lang.msg(p, "queue.full", countdown);
                    }
                    countdown--;
                    if (countdown <= 5 && countdown > 0) for (Player p : queued()) {
                        p.showTitle(Title.title(Text.mm("<light_purple>" + countdown), Text.mm(Lang.t(p, "pl.starting")),
                                Title.Times.times(Duration.ZERO, Duration.ofMillis(1100), Duration.ZERO)));
                        eu.theredline.core.Sfx.play(p, eu.theredline.core.Sfx.TICK, 1f, countdown == 1 ? 1.3f : 1f);
                    }
                    if (countdown <= 0) startGame();
                }
            }
            case CAGE -> {
                if (--countdown <= 0) release();
                else for (Player p : online()) {
                    p.showTitle(Title.title(Text.mm("<light_purple><bold>" + countdown), Text.mm(Lang.t(p, "pl.cage")),
                            Title.Times.times(Duration.ZERO, Duration.ofMillis(1100), Duration.ZERO)));
                    p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_HAT, 1f, 1.2f);
                }
                for (Player p : online()) sidebar(p);
            }
            case PLAYING -> playing();
            case ENDING -> { if (--endTimer <= 0) finish(); }
        }
        updateQueueBar();
    }

    private void playing() {
        elapsed++;
        int every = modifier == Modifier.RAPID_ITEMS ? 1 : ITEM_EVERY;
        // one thing at a time: a block or a random item, by chance (the start always gives a block)
        if (elapsed % every == 0) for (Player p : online()) if (alive.contains(p.getUniqueId())) giveItem(p, rnd.nextBoolean());
        if (modifier != Modifier.NONE && elapsed % EVENT_EVERY == 0 && elapsed < END_AT - 10) event(Event.values()[rnd.nextInt(Event.values().length)]);
        for (Player p : online()) if (alive.contains(p.getUniqueId())) modifierEffects(p);
        luckySparkle();
        // "new item in" bar on the action bar
        int left = every - elapsed % every;
        for (Player p : online()) {
            if (!alive.contains(p.getUniqueId())) continue;
            StringBuilder bar = new StringBuilder("<green>");
            for (int i = 0; i < 20; i++) {
                if (i == (every - left) * 20 / every) bar.append("<dark_gray>");
                bar.append('|');
            }
            p.sendActionBar(Text.mm(Lang.t(p, "pl.nextitem", left) + " " + bar));
        }
        if (elapsed == SHRINK_AT) {
            world.getWorldBorder().changeSize(BORDER_END, SHRINK_SECONDS * 20L); // ticks, not seconds
            for (Player p : online()) {
                p.showTitle(Title.title(Text.mm(Lang.t(p, "pl.border")), Text.mm(Lang.t(p, "pl.border.sub")),
                        Title.Times.times(Duration.ofMillis(200), Duration.ofSeconds(2), Duration.ofMillis(500))));
                p.playSound(p.getLocation(), Sound.ENTITY_WITHER_SPAWN, 0.5f, 1.5f);
            }
        }
        if (elapsed >= END_AT) {
            endGame(null);
            return;
        }
        for (Player p : online()) sidebar(p);
    }

    // ---------------------------------------------------------------- VIP modifier vote

    /** The VIPs' choice: most votes (VIP+ x2), a tie is decided at random; null = nobody voted. */
    private Modifier votedModifier() {
        Map<Modifier, Integer> tally = new java.util.EnumMap<>(Modifier.class);
        modVotes.forEach((u, m) -> {
            Player p = Bukkit.getPlayer(u);
            if (p != null && queue.contains(u)) tally.merge(m, Math.max(1, eu.theredline.core.Vip.tier(p)), Integer::sum);
        });
        if (tally.isEmpty()) return null;
        int best = java.util.Collections.max(tally.values());
        List<Modifier> top = tally.entrySet().stream().filter(e -> e.getValue() == best).map(Map.Entry::getKey).toList();
        return top.get(rnd.nextInt(top.size()));
    }

    /** The hotbar button in the game lobby. */
    public ItemStack modifierItem(Player p) {
        Modifier mine = modVotes.get(p.getUniqueId());
        return Items.make(Material.NETHER_STAR, Lang.t(p, "pl.modvote.item"), Lang.lines(p, "pl.modvote.item.lore",
                mine == null ? Lang.t(p, "pl.modvote.none") : Lang.t(p, "pl.mod." + mine.name().toLowerCase())));
    }

    /** VIPs pick the next round's modifier; everyone can look. */
    public void modifierMenu(Player p) {
        eu.theredline.core.Menu m = eu.theredline.core.Menu.themed(eu.theredline.core.PackArt.Theme.CRATE, 3, Lang.t(p, "pl.modvote.title"));
        Map<Modifier, Integer> tally = new java.util.EnumMap<>(Modifier.class);
        modVotes.forEach((u, mod) -> {
            Player o = Bukkit.getPlayer(u);
            if (o != null) tally.merge(mod, Math.max(1, eu.theredline.core.Vip.tier(o)), Integer::sum);
        });
        Material[] icons = {Material.BARRIER, Material.CLOCK, Material.DIAMOND, Material.RABBIT_FOOT, Material.FEATHER, Material.SUGAR, Material.END_STONE, LUCKY};
        int[] slots = {10, 11, 12, 13, 14, 15, 16, 22};
        Modifier mine = modVotes.get(p.getUniqueId());
        for (int i = 0; i < Modifier.values().length && i < slots.length; i++) {
            Modifier mod = Modifier.values()[i];
            String key = "pl.mod." + mod.name().toLowerCase();
            ItemStack it = Items.make(i < icons.length ? icons[i] : Material.PAPER, "<light_purple><bold>" + Lang.t(p, key),
                    Lang.lines(p, "pl.modvote.lore", Lang.t(p, key + ".desc"), tally.getOrDefault(mod, 0)));
            if (mod == mine) Items.glow(it);
            m.set(slots[i], it, e -> {
                if (eu.theredline.core.Vip.tier(p) == 0) {
                    Lang.msg(p, "pl.modvote.viponly");
                    eu.theredline.core.Sfx.play(p, eu.theredline.core.Sfx.ERROR, 0.7f, 1f);
                    p.closeInventory();
                    return;
                }
                if (!queue.contains(p.getUniqueId())) {
                    p.closeInventory();
                    return;
                }
                modVotes.put(p.getUniqueId(), mod);
                p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_PLING, 0.8f, 1.4f);
                for (Player o : queued()) Lang.msg(o, "pl.modvote.voted", eu.theredline.core.Disguise.shown(p), Lang.t(o, key));
                ItemStack hot = p.getInventory().getItem(0);
                if ("pl_mod".equals(Items.tag(hot))) p.getInventory().setItem(0, Items.tag(modifierItem(p), "pl_mod"));
                modifierMenu(p);
            });
        }
        m.fill(Material.PURPLE_STAINED_GLASS_PANE);
        p.openInventory(m.getInventory());
    }

    // ---------------------------------------------------------------- items

    /**
     * Every item of the game that makes sense in a fight on pillars, picked once at start. Left out: things
     * that spawn mobs or bosses (eggs, mob buckets, infested blocks, the wither skull), creative-only blocks,
     * unbreakable or exploding blocks that would wreck the map (bedrock, end crystals, respawn anchors) and
     * the elytra (flying away from the fight).
     */
    private static final List<Material> EVERYTHING = everything();

    private static List<Material> everything() {
        java.util.Set<String> exact = java.util.Set.of("AIR", "BEDROCK", "BARRIER", "LIGHT", "JIGSAW", "DEBUG_STICK", "KNOWLEDGE_BOOK", "END_PORTAL_FRAME",
                "DRAGON_EGG", "ELYTRA", "END_CRYSTAL", "RESPAWN_ANCHOR", "REINFORCED_DEEPSLATE", "WITHER_SKELETON_SKULL", "FROGSPAWN", "TURTLE_EGG",
                "SNIFFER_EGG", "PETRIFIED_OAK_SLAB", "CREAKING_HEART", "VAULT", "BUDDING_AMETHYST", "FARMLAND", "DIRT_PATH", "BUNDLE", "OMINOUS_BOTTLE",
                // a second life or a notch apple decides a round on its own
                "TOTEM_OF_UNDYING", "ENCHANTED_GOLDEN_APPLE",
                // the lucky block's look: a plain one would look lucky and do nothing
                "YELLOW_GLAZED_TERRACOTTA");
        java.util.Set<String> okBuckets = java.util.Set.of("BUCKET", "WATER_BUCKET", "LAVA_BUCKET", "POWDER_SNOW_BUCKET", "MILK_BUCKET");
        List<Material> out = new ArrayList<>();
        for (Material m : Material.values()) {
            String n = m.name();
            @SuppressWarnings("deprecation") boolean legacy = m.isLegacy();
            if (legacy || !m.isItem() || m.isAir() || exact.contains(n)) continue;
            if (n.contains("SPAWN_EGG") || n.contains("COMMAND") || n.startsWith("STRUCTURE_") || n.contains("SPAWNER") || n.startsWith("INFESTED_")
                    || n.startsWith("TEST_") || n.endsWith("_BUCKET") && !okBuckets.contains(n) || n.endsWith("_BUNDLE") || gear(n)) continue;
            out.add(m);
        }
        return out;
    }

    /** Weapons and armour: they only come from their own, rare parts of the loot. */
    private static boolean gear(String n) {
        return n.endsWith("_SWORD") || n.endsWith("_AXE") || n.endsWith("_SPEAR") || n.endsWith("_HELMET") || n.endsWith("_CHESTPLATE") || n.endsWith("_LEGGINGS") || n.endsWith("_BOOTS")
                || n.endsWith("_ARMOR") || n.equals("BOW") || n.equals("CROSSBOW") || n.equals("TRIDENT") || n.equals("MACE") || n.equals("SHIELD");
    }

    /**
     * Full blocks to build with, hundreds of them so that no two rounds look alike. Left out: what falls, what opens a
     * menu, ores, what takes ages to break by hand and the blocks of the map, which can't be broken here.
     */
    private static final List<Material> BLOCKS = fullBlocks();
    /** Stairs, slabs, walls and fences. */
    private static final List<Material> SHAPES = shapes();

    @SuppressWarnings("deprecation")
    private static List<Material> fullBlocks() {
        java.util.Set<String> map = java.util.Set.of("BASALT", "MAGMA_BLOCK", "POLISHED_BLACKSTONE", "SEA_LANTERN", "SHROOMLIGHT", "TNT", "PUMPKIN");
        List<Material> out = new ArrayList<>();
        for (Material m : EVERYTHING) {
            String n = m.name();
            if (!m.isBlock() || !m.isSolid() || !m.isOccluding() || m.hasGravity() || m.isInteractable() || map.contains(n)) continue;
            if (n.endsWith("_ORE") || n.startsWith("RAW_") || n.contains("SCULK") || n.contains("TRIAL") || n.contains("OBSERVER")) continue;
            float hard = m.getHardness();
            if (hard >= 0 && hard <= 5) out.add(m);
        }
        return out;
    }

    private static List<Material> shapes() {
        List<Material> out = new ArrayList<>();
        for (Material m : EVERYTHING) {
            String n = m.name();
            if (n.endsWith("_STAIRS") || n.endsWith("_SLAB") || n.endsWith("_WALL") || n.endsWith("_FENCE")) out.add(m);
        }
        return out;
    }

    /** Next thing for this player: not something they just got, when there's a choice. */
    private ItemStack randomItem(Player p) {
        java.util.ArrayDeque<Material> seen = recent.computeIfAbsent(p.getUniqueId(), k -> new java.util.ArrayDeque<>());
        ItemStack it = baseItem();
        for (int i = 0; i < 8 && seen.contains(it.getType()); i++) it = baseItem();
        seen.addLast(it.getType());
        while (seen.size() > 15) seen.pollFirst();
        if (modifier == Modifier.BETTER_LOOT && rnd.nextInt(3) == 0) enchant(it);
        return it;
    }

    /** Fitting enchantments: sharpness on blades, protection on armour, power on bows, efficiency on tools. */
    private void enchant(ItemStack it) {
        String n = it.getType().name();
        var meta = it.getItemMeta();
        if (meta == null) return;
        int lv = 1 + rnd.nextInt(3);
        if (n.endsWith("_SWORD") || n.endsWith("_AXE")) { meta.addEnchant(Enchantment.SHARPNESS, lv, true); if (rnd.nextBoolean()) meta.addEnchant(Enchantment.FIRE_ASPECT, 1, true); }
        else if (n.endsWith("_HELMET") || n.endsWith("_CHESTPLATE") || n.endsWith("_LEGGINGS") || n.endsWith("_BOOTS")) meta.addEnchant(Enchantment.PROTECTION, lv, true);
        else if (it.getType() == Material.BOW) meta.addEnchant(Enchantment.POWER, lv, true);
        else if (it.getType() == Material.CROSSBOW) meta.addEnchant(Enchantment.QUICK_CHARGE, lv, true);
        else if (it.getType() == Material.TRIDENT) meta.addEnchant(Enchantment.LOYALTY, 2, true);
        else if (it.getType() == Material.FISHING_ROD || it.getType() == Material.SHIELD) meta.addEnchant(Enchantment.UNBREAKING, 3, true);
        else if (it.getType() == Material.STICK) meta.addEnchant(Enchantment.KNOCKBACK, 2, true);
        else return;
        it.setItemMeta(meta);
    }

    private ItemStack baseItem() {
        // the loot modifier is about weapons, everything else gets the normal loot
        if (modifier == Modifier.BETTER_LOOT) return fightingItem();
        return buildingItem();
    }

    private Material pick(Material... from) {
        return from[rnd.nextInt(from.length)];
    }

    /** The normal loot, out of 1000: mostly blocks, some useful bits, and weapons and armour only once in a long while. */
    private ItemStack buildingItem() {
        int roll = rnd.nextInt(1000);
        if (roll < 570) return new ItemStack(BLOCKS.get(rnd.nextInt(BLOCKS.size())), 16 + 8 * rnd.nextInt(3));
        if (roll < 650) return new ItemStack(SHAPES.get(rnd.nextInt(SHAPES.size())), 8 + 4 * rnd.nextInt(3));
        if (roll < 690) {
            Material m = pick(Material.LADDER, Material.SCAFFOLDING, Material.SLIME_BLOCK, Material.HONEY_BLOCK, Material.COBWEB, Material.VINE);
            return new ItemStack(m, m == Material.LADDER || m == Material.SCAFFOLDING ? 8 : m == Material.VINE ? 4 : 2);
        }
        if (roll < 750) return new ItemStack(pick(Material.WOODEN_PICKAXE, Material.STONE_PICKAXE, Material.WOODEN_SHOVEL, Material.SHEARS, Material.FISHING_ROD, Material.WATER_BUCKET, Material.FLINT_AND_STEEL));
        if (roll < 800) {
            Material m = pick(Material.SNOWBALL, Material.EGG, Material.WIND_CHARGE);
            return new ItemStack(m, m == Material.WIND_CHARGE ? 3 : 8);
        }
        if (roll < 850) {
            Material m = pick(Material.COOKED_BEEF, Material.BREAD, Material.GOLDEN_CARROT, Material.BAKED_POTATO, Material.GOLDEN_APPLE);
            return new ItemStack(m, m == Material.GOLDEN_APPLE ? 1 : 4);
        }
        if (roll < 880) {
            Material m = pick(Material.ENDER_PEARL, Material.TNT, Material.LAVA_BUCKET, Material.FIRE_CHARGE);
            return new ItemStack(m, m == Material.TNT ? 2 : 1);
        }
        if (roll < 900) return potion();
        // now and then anything at all: a surprise, but never a weapon
        if (roll < 960) return new ItemStack(EVERYTHING.get(rnd.nextInt(EVERYTHING.size())));
        if (roll < 985) {
            Material m = pick(Material.WOODEN_SWORD, Material.WOODEN_SWORD, Material.STONE_SWORD, Material.STONE_SWORD, Material.STONE_AXE, Material.BOW, Material.CROSSBOW,
                    Material.SHIELD, Material.STICK, Material.IRON_SWORD, Material.TRIDENT);
            return m == Material.STICK ? knockbackStick() : new ItemStack(m);
        }
        return new ItemStack(pick(Material.LEATHER_HELMET, Material.LEATHER_CHESTPLATE, Material.LEATHER_LEGGINGS, Material.LEATHER_BOOTS,
                Material.CHAINMAIL_HELMET, Material.CHAINMAIL_CHESTPLATE, Material.CHAINMAIL_LEGGINGS, Material.CHAINMAIL_BOOTS, Material.IRON_CHESTPLATE));
    }

    private ItemStack potion() {
        ItemStack potion = new ItemStack(rnd.nextBoolean() ? Material.SPLASH_POTION : Material.POTION);
        PotionMeta pm = (PotionMeta) potion.getItemMeta();
        PotionType[] types = {PotionType.SWIFTNESS, PotionType.LEAPING, PotionType.HEALING, PotionType.REGENERATION, PotionType.STRENGTH, PotionType.SLOW_FALLING};
        pm.setBasePotionType(types[rnd.nextInt(types.length)]);
        potion.setItemMeta(pm);
        return potion;
    }

    /** The famous knockback stick. */
    private ItemStack knockbackStick() {
        ItemStack stick = new ItemStack(Material.STICK);
        var meta = stick.getItemMeta();
        meta.addEnchant(Enchantment.KNOCKBACK, 2, true);
        stick.setItemMeta(meta);
        return stick;
    }

    /** The loot of a loot modifier: weapons and armour are the point of it. */
    private ItemStack fightingItem() {
        int roll = rnd.nextInt(100);
        // better loot skips most of the plain blocks and food
        if (modifier == Modifier.BETTER_LOOT && roll < 40) roll = 30 + rnd.nextInt(70);
        if (roll < 30) {
            Material[] blocks = {Material.OAK_PLANKS, Material.COBBLESTONE, Material.WHITE_WOOL, Material.SANDSTONE, Material.STONE_BRICKS,
                    Material.GLASS, Material.END_STONE, Material.TERRACOTTA, Material.SLIME_BLOCK, Material.SCAFFOLDING, Material.LADDER, Material.COBWEB};
            Material m = blocks[rnd.nextInt(blocks.length)];
            int n = m == Material.COBWEB || m == Material.SLIME_BLOCK ? 2 : m == Material.SCAFFOLDING || m == Material.LADDER ? 8 : 16;
            return new ItemStack(m, n);
        }
        if (roll < 45) {
            Material[] weapons = modifier == Modifier.BETTER_LOOT
                    ? new Material[]{Material.IRON_SWORD, Material.DIAMOND_SWORD, Material.IRON_AXE, Material.BOW, Material.CROSSBOW, Material.TRIDENT, Material.SHIELD}
                    : new Material[]{Material.WOODEN_SWORD, Material.STONE_SWORD, Material.IRON_SWORD, Material.STONE_AXE, Material.BOW, Material.CROSSBOW, Material.TRIDENT, Material.SHIELD, Material.FISHING_ROD};
            Material m = weapons[rnd.nextInt(weapons.length)];
            return new ItemStack(m);
        }
        if (roll < 55) {
            Material[] throwables = {Material.ARROW, Material.SNOWBALL, Material.EGG, Material.WIND_CHARGE};
            Material m = throwables[rnd.nextInt(throwables.length)];
            return new ItemStack(m, m == Material.WIND_CHARGE ? 3 : 8);
        }
        if (roll < 65) {
            Material[] armour = modifier == Modifier.BETTER_LOOT
                    ? new Material[]{Material.DIAMOND_HELMET, Material.IRON_CHESTPLATE, Material.DIAMOND_LEGGINGS, Material.DIAMOND_BOOTS, Material.IRON_HELMET}
                    : new Material[]{Material.CHAINMAIL_HELMET, Material.IRON_CHESTPLATE, Material.CHAINMAIL_LEGGINGS, Material.IRON_BOOTS, Material.LEATHER_CHESTPLATE};
            return new ItemStack(armour[rnd.nextInt(armour.length)]);
        }
        if (roll < 75) {
            Material[] food = {Material.GOLDEN_APPLE, Material.COOKED_BEEF, Material.BREAD, Material.GOLDEN_CARROT};
            Material m = food[rnd.nextInt(food.length)];
            return new ItemStack(m, m == Material.GOLDEN_APPLE ? 1 : 4);
        }
        if (roll < 85) {
            Material[] tricks = {Material.ENDER_PEARL, Material.TNT, Material.FLINT_AND_STEEL, Material.WATER_BUCKET, Material.LAVA_BUCKET, Material.FIRE_CHARGE};
            Material m = tricks[rnd.nextInt(tricks.length)];
            return new ItemStack(m, m == Material.TNT ? 2 : 1);
        }
        if (roll < 93) return potion();
        return knockbackStick();
    }

    /**
     * Every round of items: always one block and one random thing, one piece each (no stacks of 16 or 32).
     * The random thing is something other than a plain block when the roll allows it.
     */
    /** One thing: a block to build with, or a random item. */
    private void giveItem(Player p, boolean blockTurn) {
        if (blockTurn) {
            ItemStack block = new ItemStack(BLOCKS.get(rnd.nextInt(BLOCKS.size())));
            if (!p.getInventory().addItem(block).isEmpty()) {
                p.sendActionBar(Text.mm(Lang.t(p, "pl.full")));
                p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_BASS, 0.6f, 0.8f);
                return;
            }
            p.playSound(p.getLocation(), Sound.ENTITY_ITEM_PICKUP, 0.6f, 1.4f);
            return;
        }
        // a lucky block now and then (every other time with the Lucky Blocks modifier)
        if (rnd.nextInt(modifier == Modifier.LUCKY_BLOCKS ? 2 : 12) == 0) {
            if (!p.getInventory().addItem(luckyBlock(p)).isEmpty()) {
                p.sendActionBar(Text.mm(Lang.t(p, "pl.full")));
                return;
            }
            p.playSound(p.getLocation(), Sound.BLOCK_AMETHYST_BLOCK_CHIME, 0.8f, 1.6f);
            return;
        }
        // the point is chance: mostly anything at all from the game (useless things too), now and then the game's own
        // loot (weapons, tools, potions, the modifiers' specials)
        ItemStack it = rnd.nextInt(10) < 8 ? new ItemStack(EVERYTHING.get(rnd.nextInt(EVERYTHING.size()))) : randomItem(p);
        for (int i = 0; i < 6 && (BLOCKS.contains(it.getType()) || SHAPES.contains(it.getType())); i++)
            it = rnd.nextInt(10) < 8 ? new ItemStack(EVERYTHING.get(rnd.nextInt(EVERYTHING.size()))) : randomItem(p);
        it.setAmount(1);
        if (!p.getInventory().addItem(it).isEmpty()) {
            // a dropped item would only fall off the pillar: tell them to make room instead
            p.sendActionBar(Text.mm(Lang.t(p, "pl.full")));
            p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_BASS, 0.6f, 0.8f);
            return;
        }
        p.playSound(p.getLocation(), Sound.ENTITY_ITEM_PICKUP, 0.6f, 1.4f);
    }

    // ---------------------------------------------------------------- lucky blocks

    /** The lucky block to place: yellow, glowing in the hand; breaking it (one hit) rolls a surprise, good or bad. */
    private ItemStack luckyBlock(Player p) {
        ItemStack it = Items.make(LUCKY, Lang.t(p, "pl.lucky.item"), Lang.lines(p, "pl.lucky.item.lore"));
        Items.glow(it);
        return Items.tag(it, "pl_lucky");
    }

    /** Lucky blocks shimmer, so they stand out among the other blocks. */
    private void luckySparkle() {
        if (lucky.isEmpty() || world == null) return;
        for (long k : List.copyOf(lucky)) {
            Block b = world.getBlockAt((int) (k >>> 38) - 30000, (int) ((k >>> 26) & 0xFFF) - 2048, (int) (k & 0x3FFFFFF) - 30000);
            if (b.getType() != LUCKY) {
                lucky.remove(k);
                continue;
            }
            world.spawnParticle(org.bukkit.Particle.WAX_ON, b.getLocation().add(0.5, 0.5, 0.5), 6, 0.4, 0.4, 0.4, 0.5);
        }
    }

    /** What a broken lucky block does: about two in three good, the rest a (mostly funny) trap. */
    private void openLucky(Player p, Location at) {
        int roll = rnd.nextInt(100);
        String what;
        boolean good = true;
        if (roll < 12) {
            Material[] gear = {Material.DIAMOND_SWORD, Material.IRON_SWORD, Material.DIAMOND_CHESTPLATE, Material.IRON_CHESTPLATE, Material.DIAMOND_HELMET, Material.IRON_LEGGINGS, Material.DIAMOND_BOOTS, Material.IRON_AXE};
            ItemStack it = new ItemStack(gear[rnd.nextInt(gear.length)]);
            enchant(it);
            give(p, it);
            what = "gear";
        } else if (roll < 20) {
            ItemStack bow = new ItemStack(Material.BOW);
            enchant(bow);
            give(p, bow, new ItemStack(Material.ARROW, 8));
            what = "bow";
        } else if (roll < 28) {
            give(p, new ItemStack(Material.GOLDEN_APPLE, 2));
            what = "apples";
        } else if (roll < 35) {
            give(p, new ItemStack(Material.ENDER_PEARL, 2));
            what = "pearls";
        } else if (roll < 41) {
            give(p, knockbackStick());
            what = "stick";
        } else if (roll < 48) {
            give(p, new ItemStack(BLOCKS.get(rnd.nextInt(BLOCKS.size())), 24), new ItemStack(Material.LADDER, 6));
            what = "blocks";
        } else if (roll < 54) {
            give(p, potion(), potion());
            what = "potions";
        } else if (roll < 60) {
            give(p, new ItemStack(Material.WIND_CHARGE, 4));
            what = "wind";
        } else if (roll < 65) {
            give(p, new ItemStack(Material.TNT, 3), new ItemStack(Material.FLINT_AND_STEEL));
            what = "tnt_gift";
        } else if (roll < 70) {
            // three random things from the whole game: maybe treasure, maybe a flower pot
            for (int i = 0; i < 3; i++) give(p, new ItemStack(EVERYTHING.get(rnd.nextInt(EVERYTHING.size()))));
            what = "junk";
        } else {
            good = false;
            int bad = rnd.nextInt(6);
            switch (bad) {
                case 0 -> {
                    world.spawn(at, TNTPrimed.class, t -> t.setFuseTicks(40));
                    what = "tnt";
                }
                case 1 -> {
                    world.strikeLightningEffect(p.getLocation());
                    p.damage(4);
                    what = "lightning";
                }
                case 2 -> {
                    p.addPotionEffect(new PotionEffect(PotionEffectType.LEVITATION, 50, 1, true, true));
                    what = "levitation";
                }
                case 3 -> {
                    Block feet = p.getLocation().getBlock();
                    if (feet.getType().isAir()) {
                        change(feet);
                        feet.setType(Material.COBWEB, false);
                    }
                    what = "web";
                }
                case 4 -> {
                    Location top = p.getLocation().add(0, 6, 0);
                    if (top.getBlock().getType().isAir()) world.spawn(top, org.bukkit.entity.FallingBlock.class, fb -> {
                        fb.setBlockData(Material.ANVIL.createBlockData());
                        fb.setHurtEntities(true);
                        fb.setDamagePerBlock(1f);
                        fb.setMaxDamage(6);
                        fb.setDropItem(false);
                    });
                    what = "anvil";
                }
                default -> {
                    p.addPotionEffect(new PotionEffect(PotionEffectType.BLINDNESS, 60, 0, true, true));
                    p.addPotionEffect(new PotionEffect(PotionEffectType.NAUSEA, 120, 0, true, true));
                    what = "dizzy";
                }
            }
        }
        p.showTitle(Title.title(Text.mm(Lang.t(p, good ? "pl.lucky.good" : "pl.lucky.bad")), Text.mm(Lang.t(p, "pl.lucky." + what)),
                Title.Times.times(Duration.ofMillis(100), Duration.ofMillis(1500), Duration.ofMillis(300))));
        if (good) {
            world.spawnParticle(org.bukkit.Particle.TOTEM_OF_UNDYING, at, 40, 0.4, 0.5, 0.4, 0.3);
            world.playSound(at, Sound.ENTITY_PLAYER_LEVELUP, 0.8f, 1.4f);
        } else {
            world.spawnParticle(org.bukkit.Particle.ANGRY_VILLAGER, at, 8, 0.4, 0.4, 0.4, 0);
            world.spawnParticle(org.bukkit.Particle.LARGE_SMOKE, at, 15, 0.3, 0.3, 0.3, 0.02);
            world.playSound(at, Sound.ENTITY_VILLAGER_NO, 1f, 0.8f);
        }
    }

    /** Into the inventory; what doesn't fit drops at the player's feet (they just broke the block next to them). */
    private void give(Player p, ItemStack... items) {
        for (ItemStack left : p.getInventory().addItem(items).values()) p.getWorld().dropItem(p.getLocation(), left);
    }

    // ---------------------------------------------------------------- modifiers and events

    /** Refreshed every second, so they last the whole round. */
    private void modifierEffects(Player p) {
        PotionEffectType type = switch (modifier) {
            case HIGH_JUMP, MOON_GRAVITY -> PotionEffectType.JUMP_BOOST;
            case SPEED -> PotionEffectType.SPEED;
            default -> null;
        };
        if (type != null) p.addPotionEffect(new PotionEffect(type, 60, modifier == Modifier.SPEED ? 1 : 2, true, false));
        if (modifier == Modifier.MOON_GRAVITY) p.addPotionEffect(new PotionEffect(PotionEffectType.SLOW_FALLING, 60, 0, true, false));
        if (modifier == Modifier.DOUBLE_JUMP && p.getGameMode() == GameMode.SURVIVAL && ((org.bukkit.entity.Entity) p).isOnGround()) p.setAllowFlight(true);
    }

    @EventHandler
    public void onDoubleJump(org.bukkit.event.player.PlayerToggleFlightEvent e) {
        Player p = e.getPlayer();
        if (!inArena(p) || !fighting(p) || modifier != Modifier.DOUBLE_JUMP || p.getGameMode() != GameMode.SURVIVAL) return;
        e.setCancelled(true);
        p.setFlying(false);
        p.setAllowFlight(false);
        p.setVelocity(p.getLocation().getDirection().setY(0).normalize().multiply(0.6).setY(0.85));
        p.setFallDistance(0);
        p.playSound(p.getLocation(), Sound.ENTITY_BAT_TAKEOFF, 0.6f, 1.4f);
        world.spawnParticle(org.bukkit.Particle.CLOUD, p.getLocation(), 10, 0.3, 0.1, 0.3, 0.02);
    }

    private void event(Event ev) {
        List<Player> living = online().stream().filter(p -> alive.contains(p.getUniqueId())).toList();
        for (Player p : online()) {
            p.showTitle(Title.title(Text.mm("<gold><bold>" + Lang.t(p, "pl.ev." + ev.name().toLowerCase())), Text.mm(Lang.t(p, "pl.ev." + ev.name().toLowerCase() + ".desc")),
                    Title.Times.times(Duration.ofMillis(200), Duration.ofMillis(2200), Duration.ofMillis(400))));
            p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_PLING, 1f, 1.8f);
        }
        switch (ev) {
            case PUNCH_BOW -> {
                for (Player p : living) {
                    ItemStack bow = new ItemStack(Material.BOW);
                    var meta = bow.getItemMeta();
                    meta.addEnchant(Enchantment.PUNCH, 2, true);
                    meta.addEnchant(Enchantment.INFINITY, 1, true);
                    meta.displayName(Text.mm("<!italic>" + Lang.t(p, "pl.punchbow")));
                    bow.setItemMeta(meta);
                    p.getInventory().addItem(eu.theredline.core.Items.tag(bow, "pl_punch"), new ItemStack(Material.ARROW));
                }
                // taken away again after five seconds
                Bukkit.getScheduler().runTaskLater(plugin, () -> {
                    for (Player p : online()) for (ItemStack it : p.getInventory().getContents())
                        if (it != null && "pl_punch".equals(eu.theredline.core.Items.tag(it))) p.getInventory().remove(it);
                }, 100L);
            }
            case LUCKY_DROP -> {
                for (Player p : living) {
                    Material[] lucky = {Material.DIAMOND_SWORD, Material.DIAMOND_CHESTPLATE, Material.GOLDEN_APPLE, Material.ENDER_PEARL, Material.BOW, Material.IRON_AXE};
                    ItemStack it = new ItemStack(lucky[rnd.nextInt(lucky.length)], 1);
                    enchant(it);
                    p.getInventory().addItem(it);
                }
            }
            case TNT_RAIN -> {
                for (Player p : living) for (int i = 0; i < 2; i++) {
                    Location at = p.getLocation().add(rnd.nextDouble(-2, 2), 7 + i * 2, rnd.nextDouble(-2, 2));
                    world.spawn(at, TNTPrimed.class, t -> t.setFuseTicks(50));
                }
            }
            case SWAP -> {
                List<Location> spots = new ArrayList<>(living.stream().map(Player::getLocation).toList());
                Collections.rotate(spots, 1 + (living.size() > 2 ? rnd.nextInt(living.size() - 1) : 0));
                for (int i = 0; i < living.size(); i++) {
                    living.get(i).teleport(spots.get(i));
                    living.get(i).setFallDistance(0);
                }
            }
            case SNOWBALL_STORM -> { for (Player p : living) p.getInventory().addItem(new ItemStack(Material.SNOWBALL, 16)); }
            case LEVITATION -> { for (Player p : living) p.addPotionEffect(new PotionEffect(PotionEffectType.LEVITATION, 50, 0, true, true)); }
            case PEARL_PARTY -> { for (Player p : living) p.getInventory().addItem(new ItemStack(Material.ENDER_PEARL, 3)); }
            case GOLDEN_HOUR -> {
                for (Player p : living) {
                    p.getInventory().addItem(new ItemStack(Material.GOLDEN_APPLE, 2));
                    p.addPotionEffect(new PotionEffect(PotionEffectType.REGENERATION, 100, 1, true, true));
                }
            }
        }
    }

    // ---------------------------------------------------------------- round

    private Location top(int i) {
        int[] c = pillar(i);
        float yaw = (float) Math.toDegrees(Math.atan2(c[0], -c[1]));
        return new Location(world, c[0] + 0.5, Y + 1, c[1] + 0.5, yaw, 0);
    }

    /** The cage floats above the pillar top with a floor; when it opens the players drop onto their pillar. */
    private List<int[]> cage(int i) {
        int[] c = pillar(i);
        int b = Y + eu.theredline.core.Cages.LIFT;
        List<int[]> l = new ArrayList<>();
        for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) {
            l.add(new int[]{c[0] + dx, b, c[1] + dz});
            for (int y = b + 1; y <= b + 2; y++) if (dx != 0 || dz != 0) l.add(new int[]{c[0] + dx, y, c[1] + dz});
            l.add(new int[]{c[0] + dx, b + 3, c[1] + dz});
        }
        return l;
    }

    private Location cageTop(int i) {
        return top(i).add(0, eu.theredline.core.Cages.LIFT, 0);
    }

    private void startGame() {
        List<Player> ps = new ArrayList<>(queued().stream().sorted(eu.theredline.core.Vip.QUEUE).limit(PILLARS).toList());
        if (ps.isEmpty()) {
            phase = Phase.IDLE;
            return;
        }
        resetMap();
        useMap(votes.winner(Theme.values().length, mapIndex + 1, queue));
        votes.clear();
        resetBorder();
        Modifier voted = votedModifier();
        modVotes.clear();
        modifier = voted != null ? voted : Modifier.NONE;
        recent.clear();
        if (plugin.getConfig().isString("pillars.force-modifier")) {
            try { modifier = Modifier.valueOf(plugin.getConfig().getString("pillars.force-modifier").toUpperCase()); } catch (IllegalArgumentException ignored) {}
        }
        players.clear();
        alive.clear();
        kills.clear();
        lastHit.clear();
        Collections.shuffle(ps);
        // spread the players out when only a few play
        List<Integer> spots = new ArrayList<>();
        int step = ps.size() <= 3 ? 4 : ps.size() <= 6 ? 2 : 1;
        for (int i = 0; i < PILLARS; i += step) spots.add(i);
        for (int i = 0; i < PILLARS && spots.size() < ps.size(); i++) if (!spots.contains(i)) spots.add(i);
        phase = Phase.CAGE;
        countdown = CAGE_SECONDS;
        elapsed = 0;
        for (int i = 0; i < ps.size(); i++) {
            Player p = ps.get(i);
            int spot = spots.get(i);
            queue.remove(p.getUniqueId());
            queueBars.values().forEach(p::hideBossBar);
            players.put(p.getUniqueId(), spot);
            alive.add(p.getUniqueId());
            eu.theredline.core.Cages.build(plugin, p, cage(spot), (c, m) -> change(world.getBlockAt(c[0], c[1], c[2])).setType(m, false));
            p.closeInventory();
            plugin.cosmetics().stopMorph(p);
            p.teleport(cageTop(spot));
            p.getInventory().clear();
            p.setGameMode(GameMode.ADVENTURE);
            // nobody flies or is invulnerable in a round (lobby flight, a win celebration)
            p.setAllowFlight(false);
            p.setFlying(false);
            p.setInvulnerable(false);
            heal(p);
            p.showTitle(Title.title(Text.mm("<light_purple>" + eu.theredline.core.PackIcons.title("PILLARS")), Text.mm("<gray>" + theme.name),
                    Title.Times.times(Duration.ofMillis(300), Duration.ofSeconds(3), Duration.ofMillis(800))));
            Lang.msg(p, "pl.howto");
            if (modifier != Modifier.NONE) Lang.msg(p, "pl.modifier.msg", Lang.t(p, "pl.mod." + modifier.name().toLowerCase()), Lang.t(p, "pl.mod." + modifier.name().toLowerCase() + ".desc"));
        }
    }

    private void release() {
        phase = Phase.PLAYING;
        for (Player p : online()) eu.theredline.core.Cages.release(p);
        for (int spot : new HashSet<>(players.values()))
            for (int[] c : cage(spot)) change(world.getBlockAt(c[0], c[1], c[2])).setType(Material.AIR, false);
        for (Player p : online()) {
            if (!alive.contains(p.getUniqueId())) continue;
            p.setGameMode(GameMode.SURVIVAL);
            p.setFallDistance(0);
            softLanding.put(p.getUniqueId(), System.currentTimeMillis() + 6000);
            modifierEffects(p);
            giveItem(p, true);
            p.showTitle(Title.title(Text.mm("<green><bold>" + Lang.t(p, "mg.go")), Component.empty(),
                    Title.Times.times(Duration.ZERO, Duration.ofSeconds(1), Duration.ofMillis(500))));
            eu.theredline.core.Sfx.play(p, eu.theredline.core.Sfx.GAME_START);
        }
    }

    private void heal(Player p) {
        var max = p.getAttribute(Attribute.MAX_HEALTH);
        p.setHealth(max != null ? max.getValue() : 20);
        p.setFoodLevel(20);
        p.setSaturation(5);
        p.setExhaustion(0);
        p.setFireTicks(0);
        p.setFallDistance(0);
        p.setExp(0);
        p.setLevel(0);
        for (PotionEffect e : p.getActivePotionEffects()) p.removePotionEffect(e.getType());
    }

    private UUID recentAttacker(Player p) {
        UUID a = lastHit.get(p.getUniqueId());
        Long at = lastHitAt.get(p.getUniqueId());
        return a != null && at != null && System.currentTimeMillis() - at < 12_000 ? a : null;
    }

    private void die(Player p, boolean fell) {
        if (!alive.remove(p.getUniqueId())) return;
        UUID killerId = recentAttacker(p);
        Player killer = killerId == null ? null : Bukkit.getPlayer(killerId);
        p.getInventory().clear();
        heal(p);
        p.setGameMode(GameMode.SPECTATOR);
        p.teleport(new Location(world, 0.5, Y + 12, 0.5, 0, 60));
        p.showTitle(Title.title(Text.mm(Lang.t(p, "mg.dead")), Text.mm(Lang.t(p, "ttt.spectating")),
                Title.Times.times(Duration.ofMillis(200), Duration.ofSeconds(3), Duration.ofMillis(800))));
        if (killer != null && !killer.equals(p) && alive.contains(killer.getUniqueId())) {
            kills.merge(killer.getUniqueId(), 1, Integer::sum);
            plugin.gameCoins(killer, 6, Lang.t(killer, "reason.kill"));
            eu.theredline.core.Sfx.play(killer, eu.theredline.core.Sfx.KILL);
            eu.theredline.core.Sfx.play(killer, eu.theredline.core.Sfx.COIN, 1f, 1f);
        } else killer = null;
        int left = alive.size();
        for (Player o : online()) {
            String msg = killer != null ? Lang.t(o, fell ? "pl.death.fell.by" : "pl.death.by", eu.theredline.core.Disguise.shown(p), eu.theredline.core.Disguise.shown(killer))
                    : Lang.t(o, fell ? "pl.death.fell" : "pl.death", eu.theredline.core.Disguise.shown(p));
            o.sendMessage(Text.mm(msg + " <dark_gray>(" + Lang.t(o, "mg.left", left) + ")"));
        }
        lastHit.remove(p.getUniqueId());
        checkWin();
    }

    private void checkWin() {
        if (phase != Phase.PLAYING && phase != Phase.CAGE) return;
        List<UUID> left = alive.stream().filter(u -> Bukkit.getPlayer(u) != null).toList();
        if (left.size() <= 1 && players.size() > 1) endGame(left.isEmpty() ? null : left.get(0));
        else if (left.isEmpty()) endGame(null);
    }

    private void endGame(UUID winner) {
        phase = Phase.ENDING;
        endTimer = 8;
        Player w = winner == null ? null : Bukkit.getPlayer(winner);
        for (Player p : online()) {
            boolean won = p.getUniqueId().equals(winner);
            String title = w == null ? Lang.t(p, "bw.draw") : won ? Lang.t(p, "bw.victory") : Lang.t(p, "bw.gameover");
            String sub = w == null ? "" : Lang.t(p, "mg.winner", w.getName());
            p.showTitle(Title.title(Text.mm(title), Text.mm(sub), Title.Times.times(Duration.ofMillis(300), Duration.ofSeconds(5), Duration.ofMillis(800))));
            if (won) { eu.theredline.core.Sfx.play(p, eu.theredline.core.Sfx.VICTORY); plugin.victory().winner(p, "pl", mode(), () -> endTimer = 1); }
            else p.playSound(p.getLocation(), Sound.ENTITY_WITHER_DEATH, 0.7f, 1f);
            Text.msg(p, "<dark_gray>-----------------------------------");
            Text.msg(p, title + (sub.isEmpty() ? "" : " <gray>- " + sub));
            Lang.msg(p, "mg.summary", kills.getOrDefault(p.getUniqueId(), 0));
            Text.msg(p, "<dark_gray>-----------------------------------");
            eu.theredline.core.PlayerData d = plugin.data(p);
            d.plGames++;
            d.plKills += kills.getOrDefault(p.getUniqueId(), 0);
            if (won) d.plWins++;
            if (won) plugin.reward(p, "pl-win", 20, 80, 25, Lang.t(p, "reason.victory"));
            else plugin.gameCoins(p, 15, Lang.t(p, "reason.participation"));
            if (won) {
                p.setGameMode(GameMode.ADVENTURE);
                p.setAllowFlight(true);
                p.setInvulnerable(true);
                for (int i = 0; i < 3; i++) world.spawn(p.getLocation().add(0, 1, 0), org.bukkit.entity.Firework.class);
            }
        }
        plugin.dataStore().markDirty();
    }

    private void finish() {
        modifier = Modifier.NONE;
        for (Player p : online()) {
            p.setFlying(false);
            p.setInvulnerable(false);
            p.setAllowFlight(false);
            plugin.lobby().sendToLobby(p, true);
        }
        players.clear();
        alive.clear();
        resetMap();
        phase = Phase.IDLE;
    }

    public void leaveGame(Player p) {
        if (!players.containsKey(p.getUniqueId())) return;
        if (alive.contains(p.getUniqueId()) && (phase == Phase.PLAYING || phase == Phase.CAGE)) die(p, true);
        players.remove(p.getUniqueId());
        alive.remove(p.getUniqueId());
        p.setInvulnerable(false);
        p.setAllowFlight(false);
        plugin.lobby().sendToLobby(p, true);
        checkWin();
    }

    public void shutdown() {
        for (Player p : online()) {
            p.setInvulnerable(false);
            p.setFlying(false);
            p.setAllowFlight(false);
            p.teleport(plugin.lobby().spawn());
        }
        resetMap();
    }

    // ---------------------------------------------------------------- map reset

    private static long key(int x, int y, int z) {
        return ((long) (x + 30000) << 38) | ((long) (y + 2048) << 26) | (z + 30000);
    }

    private Block change(Block b) {
        original.putIfAbsent(key(b.getX(), b.getY(), b.getZ()), b.getBlockData().clone());
        return b;
    }

    private void remember(BlockState before) {
        original.putIfAbsent(key(before.getX(), before.getY(), before.getZ()), before.getBlockData().clone());
    }

    private void resetMap() {
        lucky.clear();
        for (World w : worlds.values()) for (Entity e : w.getEntities())
            if (e instanceof Item || e instanceof TNTPrimed || e instanceof Projectile || e instanceof org.bukkit.entity.FallingBlock || e instanceof org.bukkit.entity.ExperienceOrb) e.remove();
        for (var e : original.entrySet()) {
            long k = e.getKey();
            world.getBlockAt((int) (k >>> 38) - 30000, (int) ((k >>> 26) & 0xFFF) - 2048, (int) (k & 0x3FFFFFF) - 30000).setBlockData(e.getValue(), false);
        }
        original.clear();
        resetBorder();
        sweep(world, theme);
    }

    /**
     * After a round the whole map is gone through, a few rows a tick, and every block that isn't what it must be is
     * put right: whatever got past the record of changes (fire, pistons, things grown or fallen) can't stay.
     */
    private void sweep(World w, Theme t) {
        // the server is stopping: the recorded changes are undone already, no task may be started now
        if (!plugin.isEnabled()) return;
        Map<Long, BlockData> want = plan(t);
        BlockData air = Material.AIR.createBlockData();
        int[] x = {-PlMaps.R};
        new org.bukkit.scheduler.BukkitRunnable() {
            @Override
            public void run() {
                if (phase == Phase.PLAYING || phase == Phase.CAGE || x[0] > PlMaps.R) {
                    cancel();
                    return;
                }
                for (int n = 0; n < 3 && x[0] <= PlMaps.R; n++, x[0]++) for (int z = -PlMaps.R; z <= PlMaps.R; z++) for (int y = PlMaps.MIN_Y; y <= PlMaps.MAX_Y; y++) {
                    BlockData d = want.getOrDefault(key(x[0], y, z), air);
                    Block b = w.getBlockAt(x[0], y, z);
                    if (!b.getBlockData().matches(d)) b.setBlockData(d, false);
                }
            }
        }.runTaskTimer(plugin, 1L, 1L);
    }

    private void resetBorder() {
        WorldBorder b = world.getWorldBorder();
        b.setCenter(0.5, 0.5);
        b.setSize(BORDER);
        // slow and gentle: a player caught outside has time to get back in
        b.setDamageAmount(0.5);
        b.setDamageBuffer(2);
        b.setWarningDistance(6);
    }

    // ---------------------------------------------------------------- scoreboard

    private void sidebar(Player p) {
        List<String> lines = new ArrayList<>();
        if (phase == Phase.CAGE) lines.add("<white>" + Lang.t(p, "mg.sb.start") + " <green>" + countdown + "s");
        else if (elapsed < SHRINK_AT) lines.add("<white>" + Lang.t(p, "pl.sb.border") + " <green>" + Text.mmss(SHRINK_AT - elapsed));
        else lines.add("<white>" + Lang.t(p, "mg.ev.end") + " <green>" + Text.mmss(END_AT - elapsed));
        lines.add(" ");
        lines.add(Lang.t(p, "mg.sb.alive", alive.size()));
        lines.add(Lang.t(p, "mg.sb.kills", kills.getOrDefault(p.getUniqueId(), 0)));
        lines.add(Lang.t(p, "pl.sb.modifier", Lang.t(p, "pl.mod." + modifier.name().toLowerCase())));
        eu.theredline.core.Boards.gameBoard(p, theme.name + (id > 1 ? " #" + id : ""), "<light_purple><bold>▲ PILLARS", lines);
    }

    // ---------------------------------------------------------------- rules

    private boolean inArena(Entity e) {
        return world != null && e.getWorld().equals(world);
    }

    private boolean fighting(Player p) {
        return phase == Phase.PLAYING && alive.contains(p.getUniqueId());
    }

    private static boolean outside(Block b) {
        return b.getY() > BUILD_TOP || Math.abs(b.getX()) > 40 || Math.abs(b.getZ()) > 40;
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onPlace(BlockPlaceEvent e) {
        if (!inArena(e.getPlayer())) return;
        Player p = e.getPlayer();
        if (!fighting(p) || outside(e.getBlock())) {
            if (p.getGameMode() != GameMode.CREATIVE) e.setCancelled(true);
            return;
        }
        e.setCancelled(false);
        if (e instanceof BlockMultiPlaceEvent m) m.getReplacedBlockStates().forEach(this::remember);
        else remember(e.getBlockReplacedState());
        if ("pl_lucky".equals(Items.tag(e.getItemInHand()))) {
            Block b = e.getBlock();
            lucky.add(key(b.getX(), b.getY(), b.getZ()));
            b.getWorld().playSound(b.getLocation(), Sound.BLOCK_AMETHYST_BLOCK_RESONATE, 0.8f, 1.4f);
        }
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onBreak(BlockBreakEvent e) {
        if (!inArena(e.getPlayer())) return;
        Player p = e.getPlayer();
        if (p.getGameMode() == GameMode.CREATIVE && !isPlaying(p)) return;
        // the whole map can be broken for its blocks (wood, stone...): the sweep after the round puts it all back
        if (!fighting(p)) {
            e.setCancelled(true);
            return;
        }
        e.setCancelled(false);
        Block b = e.getBlock();
        change(b);
        if (lucky.remove(key(b.getX(), b.getY(), b.getZ()))) {
            e.setDropItems(false);
            Location at = b.getLocation().add(0.5, 0.5, 0.5);
            Bukkit.getScheduler().runTask(plugin, () -> { if (fighting(p)) openLucky(p, at); });
        }
    }

    /** A lucky block breaks with one hit (everyone gets to it fast, also without a tool). */
    @EventHandler(priority = EventPriority.HIGH)
    public void onLuckyHit(org.bukkit.event.block.BlockDamageEvent e) {
        Block b = e.getBlock();
        if (b.getWorld().equals(world) && fighting(e.getPlayer()) && lucky.contains(key(b.getX(), b.getY(), b.getZ()))) e.setInstaBreak(true);
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onExplode(EntityExplodeEvent e) {
        if (!inArena(e.getEntity())) return;
        e.blockList().forEach(this::change);
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onBlockExplode(BlockExplodeEvent e) {
        if (!e.getBlock().getWorld().equals(world)) return;
        e.blockList().forEach(this::change);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onFlow(BlockFromToEvent e) {
        if (e.getBlock().getWorld().equals(world)) change(e.getToBlock());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onForm(BlockFormEvent e) {
        if (e.getBlock().getWorld().equals(world)) change(e.getBlock());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onEntityBlock(EntityChangeBlockEvent e) {
        if (e.getBlock().getWorld().equals(world)) change(e.getBlock());
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onBucket(PlayerBucketEmptyEvent e) {
        if (!inArena(e.getPlayer())) return;
        if (!fighting(e.getPlayer())) { e.setCancelled(true); return; }
        change(e.getBlock());
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onDamage(EntityDamageEvent e) {
        if (!(e.getEntity() instanceof Player p) || !inArena(p)) return;
        if (!fighting(p)) {
            e.setCancelled(true);
            return;
        }
        if (e instanceof EntityDamageByEntityEvent ed) {
            Player attacker = ed.getDamager() instanceof Player a ? a
                    : ed.getDamager() instanceof Projectile pr && pr.getShooter() instanceof Player s ? s
                    : ed.getDamager() instanceof TNTPrimed tnt && tnt.getSource() instanceof Player s ? s : null;
            if (attacker != null && !attacker.equals(p)) {
                if (!fighting(attacker)) {
                    e.setCancelled(true);
                    return;
                }
                lastHit.put(p.getUniqueId(), attacker.getUniqueId());
                lastHitAt.put(p.getUniqueId(), System.currentTimeMillis());
            }
        }
        if (e.getCause() == EntityDamageEvent.DamageCause.FALL) {
            Long until = softLanding.remove(p.getUniqueId());
            if (until != null && System.currentTimeMillis() < until) {
                e.setCancelled(true);
                return;
            }
        }
        e.setCancelled(false);
        if (p.getHealth() - e.getFinalDamage() <= 0) {
            e.setCancelled(true);
            die(p, e.getCause() == EntityDamageEvent.DamageCause.FALL || e.getCause() == EntityDamageEvent.DamageCause.VOID);
        }
    }

    /** A snowball or an egg pushes the one it hits, like a light punch (vanilla no longer knocks players back with them). */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onThrowHit(org.bukkit.event.entity.ProjectileHitEvent e) {
        if (!(e.getEntity() instanceof org.bukkit.entity.Snowball || e.getEntity() instanceof org.bukkit.entity.Egg)) return;
        if (!(e.getHitEntity() instanceof Player p) || !inArena(p) || !fighting(p)) return;
        if (!(e.getEntity().getShooter() instanceof Player s) || s.equals(p) || !fighting(s)) return;
        org.bukkit.util.Vector dir = e.getEntity().getVelocity().setY(0);
        if (dir.lengthSquared() < 1.0E-4) dir = p.getLocation().toVector().subtract(s.getLocation().toVector()).setY(0);
        if (dir.lengthSquared() < 1.0E-4) return;
        double strength = 0.5;
        p.setVelocity(p.getVelocity().add(dir.normalize().multiply(strength)).setY(0.36));
        p.playHurtAnimation(0);
        lastHit.put(p.getUniqueId(), s.getUniqueId());
        lastHitAt.put(p.getUniqueId(), System.currentTimeMillis());
    }

    @EventHandler
    public void onMove(PlayerMoveEvent e) {
        Player p = e.getPlayer();
        if (!inArena(p) || e.getTo().getY() > VOID_Y) return;
        if (fighting(p)) die(p, true);
        else if (phase == Phase.CAGE && players.containsKey(p.getUniqueId())) p.teleport(cageTop(players.get(p.getUniqueId())));
        else p.teleport(new Location(world, 0.5, Y + 12, 0.5));
    }

    @EventHandler
    public void onCraft(CraftItemEvent e) {
        // crafting is part of the game; only those not playing can't
        if (inArena(e.getWhoClicked()) && !(e.getWhoClicked() instanceof Player p && fighting(p))) e.setCancelled(true);
    }

    @EventHandler
    public void onDrop(PlayerDropItemEvent e) {
        if (inArena(e.getPlayer()) && !fighting(e.getPlayer())) e.setCancelled(true);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        Player p = e.getPlayer();
        queue.remove(p.getUniqueId());
        queueBars.values().forEach(p::hideBossBar);
        if (players.containsKey(p.getUniqueId())) {
            p.setInvulnerable(false);
            p.setAllowFlight(false);
            if (alive.contains(p.getUniqueId()) && (phase == Phase.PLAYING || phase == Phase.CAGE)) {
                alive.remove(p.getUniqueId());
                for (Player o : online()) if (!o.equals(p)) Lang.msg(o, "mg.quit", eu.theredline.core.Disguise.shown(p));
            }
            players.remove(p.getUniqueId());
            Bukkit.getScheduler().runTask(plugin, this::checkWin);
        }
    }
}
