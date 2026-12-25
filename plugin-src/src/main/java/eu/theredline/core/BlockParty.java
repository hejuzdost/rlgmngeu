package eu.theredline.core;

import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.World;
import org.bukkit.block.data.BlockData;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Display;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Collection;
import java.util.EnumMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Random;
import java.util.Set;
import java.util.UUID;

/**
 * Block Party: the music plays, then stops and a colour is called - stand on it before the other colours
 * vanish. Last one standing wins. A full minigame like the others: several servers (Games), a map vote in
 * the game lobby and power-ups on the floor during the music. Every map has the same dance floor
 * (x -12..11, z -12..11, y 100) with its own scenery around it and a stand on the north side for the
 * players who are out.
 */
public final class BlockParty implements Arena {
    public static final int REWARD = 100, MIN = 2, MAX = 16;
    public static final int X0 = -12, Z0 = -12, SIZE = 24, Y = 100;

    /** The maps: name, world, time of day, icon. */
    public enum Theme {
        CLUB("Disco Club", "blockparty", 18000, Material.MUSIC_DISC_CAT),
        BEACH("Sunset Beach", "bp_beach", 12400, Material.SAND);

        public final String name, world;
        final long time;
        public final Material icon;

        Theme(String name, String world, long time, Material icon) {
            this.name = name;
            this.world = world;
            this.time = time;
            this.icon = icon;
        }
    }

    public static boolean isWorld(String name) {
        return name.equals("blockparty") || name.startsWith("blockparty_") || name.startsWith("bp_");
    }

    private enum Phase { IDLE, COUNTDOWN, MUSIC, CALL, FALL, END }

    /** Power-ups that appear on the floor while the music plays. */
    private enum Power {
        SPEED(Material.SUGAR), JUMP(Material.RABBIT_FOOT), BLIND(Material.INK_SAC);

        final Material icon;

        Power(Material icon) {
            this.icon = icon;
        }
    }

    private static final String[] COLORS = {"red", "orange", "yellow", "lime", "light_blue", "blue", "purple", "pink", "white", "black"};
    private static final String[] TAGS = {"<red>", "<gold>", "<yellow>", "<green>", "<aqua>", "<blue>", "<dark_purple>", "<light_purple>", "<white>", "<dark_gray>"};
    /**
     * The music (CC0 dance tracks from OpenGameArt, see sounds/credits.txt): {id, title}. Each is in the pack as
     * {@link #PARTS} parts of 10 s; every round plays the next part, so a track runs on from round to round.
     */
    static final String[][] TRACKS = {
            {"ascend", "Ascend"},
            {"starting_over", "Starting Over"},
            {"bow_for_me", "Bow For Me"},
            {"the_lab", "The Lab"},
            {"flying_temple", "Flying Temple"},
            {"glory_days", "Glory Days"},
            {"lost_utopia", "Lost Utopia"},
            {"passing_timeline", "Passing Timeline"},
            {"vessel_of_eternity", "Vessel of Eternity"},
            {"psychic", "Psychic"},
            {"party_sector", "Party Sector"},
            {"melodic_edm", "Melodic EDM"},
            {"hyperflight", "Hyperflight Racing"},
            {"bouncy_hamster", "Bouncy Hamster Dancing"},
            {"hyper_ultra", "Hyper Ultra-Racing"},
            {"vaporwave", "Trance / Trap"},
            {"catchy", "Catchy"},
            {"tech_rave", "Tech Rave"},
            {"free_fall", "Free Fall"},
            {"liquid_flame", "Liquid Flame"},
            {"zenostar", "ZenoStar"},
            {"dance_field", "Dance Field"},
            {"drum_and_bass", "Drum and Bass"},
            {"synth_wave", "80's Synth Wave"},
            {"electric_stream", "Electric Stream"},
            {"new_factory", "New Factory"},
            {"system_overload", "System Overload"},
            {"ai_fight", "AI Fight"},
            {"the_casino", "The Casino"},
            {"jumping_cyborg", "Jumping Cyborg"}};
    static final int PARTS = 3;

    private final RedlineCore plugin;
    private final int id;
    private final Random rnd = new Random();
    private final LinkedHashSet<UUID> queue = new LinkedHashSet<>();
    private final Set<UUID> playing = new LinkedHashSet<>();
    private final Set<UUID> alive = new LinkedHashSet<>();
    private final Map<Lang.Language, BossBar> bars = new EnumMap<>(Lang.Language.class);
    private final Map<Theme, World> worlds = new EnumMap<>(Theme.class);
    private final MapVote votes = new MapVote();
    private final int[][] floor = new int[SIZE][SIZE];
    private Theme theme = Theme.CLUB;
    private World world;
    private int mapIndex;
    private Phase phase = Phase.IDLE;
    private int ticks, round, color, song = -1, part = PARTS, startedWith;
    /** How long this call lasts (ticks), and how many times everybody fell at once in this game. */
    private int callTotal = 1, ties;
    /** Who has been told where the music volume is (once per server run). */
    private final java.util.Set<UUID> musicHint = new java.util.HashSet<>();
    private Power power;
    private int[] powerAt;
    private ItemDisplay powerDisplay;

    public BlockParty(RedlineCore plugin, int id) {
        this.plugin = plugin;
        this.id = id;
        for (Lang.Language l : Lang.Language.values()) bars.put(l, BossBar.bossBar(Component.empty(), 1f, BossBar.Color.PINK, BossBar.Overlay.PROGRESS));
    }

    public void start() {
        for (Theme t : Theme.values()) {
            String name = t.world + (id > 1 ? "_" + id : "");
            World w = Worlds.arena(MapEdits.restore(name), t.time);
            world = w;
            if (!MapEdits.edited(name) && Worlds.needsBuild(plugin, w, "bp_version", 2)) {
                if (t == Theme.CLUB) buildClub();
                else buildBeach();
                w.save();
                plugin.getLogger().info("Built the Block Party map " + t.name + " (#" + id + ")");
            }
            worlds.put(t, w);
        }
        useMap(0);
        newFloor();
        Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 1L, 1L);
    }

    private void useMap(int index) {
        mapIndex = Math.floorMod(index, Theme.values().length);
        theme = Theme.values()[mapIndex];
        world = worlds.get(theme);
    }

    private World w() {
        return world;
    }

    // ---------------------------------------------------------------- server (Arena)

    public int id() { return id; }
    public int waiting() { return queue.size(); }
    public boolean open() { return phase == Phase.IDLE || phase == Phase.COUNTDOWN; }
    /** Seconds until the round starts (counting down), else -1. */
    @Override public int startsIn() { return phase == Phase.COUNTDOWN ? ticks / 20 : -1; }
    public int capacity() { return MAX; }
    public World world() { return world; }
    public boolean inQueue(Player p) { return queue.contains(p.getUniqueId()); }
    public boolean isPlaying(Player p) { return playing.contains(p.getUniqueId()); }
    public int playingCount() { return queue.size() + playing.size(); }

    @Override public String[] mapNames() { return java.util.Arrays.stream(Theme.values()).map(t -> t.name).toArray(String[]::new); }
    @Override public Material[] mapIcons() { return java.util.Arrays.stream(Theme.values()).map(t -> t.icon).toArray(Material[]::new); }
    @Override public MapVote votes() { return votes; }
    @Override public Collection<UUID> voters() { return queue; }

    /** The map being played, or the one leading the vote while players wait. */
    public String mapName() {
        if (open()) return Theme.values()[votes.leader(Theme.values().length, mapIndex + 1, queue)].name;
        return theme.name;
    }

    public String lobbyStatus(Player viewer) {
        return switch (phase) {
            case IDLE -> Lang.t(viewer, "wl.waiting");
            case COUNTDOWN -> Lang.t(viewer, "wl.starting", ticks / 20);
            default -> Lang.t(viewer, "wl.running");
        };
    }

    public String statusLine(Player viewer) {
        return switch (phase) {
            case IDLE -> Lang.t(viewer, "ttt.status.idle", queue.size(), MIN);
            case COUNTDOWN -> Lang.t(viewer, "ttt.status.countdown", ticks / 20);
            default -> Lang.t(viewer, "ttt.status.ingame", alive.size());
        };
    }

    public List<String> board(Player p) {
        List<String> l = new ArrayList<>();
        l.add(Lang.t(p, "sb.bp.round", round));
        l.add(Lang.t(p, alive.contains(p.getUniqueId()) ? "sb.bp.in" : "sb.bp.out"));
        if ((phase == Phase.CALL || phase == Phase.FALL) && color >= 0) l.add(Lang.t(p, "sb.bp.color", TAGS[color] + Lang.t(p, "bp.color." + COLORS[color])));
        l.add(Lang.t(p, "sb.map", theme.name));
        return l;
    }

    public boolean isArena(World w) {
        return worlds.containsValue(w);
    }

    public Location balcony() {
        return new Location(w(), X0 + SIZE / 2.0, Y + 4, Z0 - 3.5, 0, 25);
    }

    public void join(Player p) {
        if (inQueue(p)) {
            Lang.msg(p, "bp.joined", queue.size(), MAX);
            return;
        }
        if (plugin.busy(p) || !plugin.lobby().isLobby(p.getWorld())) return;
        plugin.leaveQueues(p);
        queue.add(p.getUniqueId());
        Lang.msg(p, "bp.joined", queue.size(), MAX);
        if (!open()) Lang.msg(p, "ttt.next");
        p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_PLING, 0.8f, 1.5f);
        plugin.gameLobby().enter(p);
    }

    public void leaveQueue(Player p) {
        if (!queue.remove(p.getUniqueId())) return;
        Lang.msg(p, "bp.left");
        plugin.lobby().giveLobbyItems(p);
        plugin.gameLobby().exitIfIdle(p);
    }

    /** /start: the round begins now with whoever is waiting. */
    public void forceStart(CommandSender s) {
        if (open() && !queue.isEmpty()) begin();
        else Lang.msg(s, "start.noqueue");
    }

    /** /stop: the round ends without a winner. */
    public void forceStop(CommandSender s) {
        if (open()) {
            Lang.msg(s, "start.noqueue");
            return;
        }
        alive.clear();
        phase = Phase.END;
        ticks = 1;
        clearPower();
    }

    public void shutdown() {
        clearPower();
        for (Player p : online(playing)) {
            bars.values().forEach(p::hideBossBar);
            p.stopSound(SoundCategory.RECORDS);
            p.teleport(plugin.lobby().spawn());
        }
    }

    /** /lobby during a round. */
    public void leaveGame(Player p) {
        if (!playing.remove(p.getUniqueId())) return;
        alive.remove(p.getUniqueId());
        bars.values().forEach(p::hideBossBar);
        p.stopSound(SoundCategory.RECORDS);
        plugin.lobby().sendToLobby(p, true);
    }

    private List<Player> online(Set<UUID> set) {
        return set.stream().map(Bukkit::getPlayer).filter(Objects::nonNull).toList();
    }

    // ---------------------------------------------------------------- rules in the arena

    @EventHandler
    public void onDamage(org.bukkit.event.entity.EntityDamageEvent e) {
        if (e.getEntity() instanceof Player && isArena(e.getEntity().getWorld())) e.setCancelled(true);
    }

    @EventHandler
    public void onDrop(org.bukkit.event.player.PlayerDropItemEvent e) {
        if (isArena(e.getPlayer().getWorld())) e.setCancelled(true);
    }

    @EventHandler
    public void onHunger(org.bukkit.event.entity.FoodLevelChangeEvent e) {
        if (isArena(e.getEntity().getWorld())) e.setCancelled(true);
    }

    @EventHandler
    public void onBuild(org.bukkit.event.block.BlockBreakEvent e) {
        if (isArena(e.getBlock().getWorld()) && e.getPlayer().getGameMode() != GameMode.CREATIVE) e.setCancelled(true);
    }

    @EventHandler
    public void onPlace(org.bukkit.event.block.BlockPlaceEvent e) {
        if (isArena(e.getBlock().getWorld()) && e.getPlayer().getGameMode() != GameMode.CREATIVE) e.setCancelled(true);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        UUID u = e.getPlayer().getUniqueId();
        queue.remove(u);
        playing.remove(u);
        alive.remove(u);
    }

    // ---------------------------------------------------------------- building

    private void put(int x, int y, int z, String s) {
        world.getBlockAt(x, y, z).setBlockData(Bukkit.createBlockData("minecraft:" + s), false);
    }

    /**
     * A night club: acoustic wall panels with coloured light strips, a DJ stage with an LED wall and
     * turntables on the south side, speaker stacks, a lighting rig with a big disco ball, and a balcony
     * with seats for the players who are out. The dance floor itself (size and place) never changes.
     */
    private void buildClub() {
        String[] neon = {"red", "orange", "yellow", "lime", "light_blue", "blue", "purple", "magenta"};
        int hx0 = X0 - 9, hx1 = X0 + SIZE + 8, hz0 = Z0 - 12, hz1 = Z0 + SIZE + 8, top = Y + 16;
        for (int x = hx0; x <= hx1; x++) for (int z = hz0; z <= hz1; z++) {
            boolean wall = x == hx0 || x == hx1 || z == hz0 || z == hz1;
            for (int y = Y - 9; y <= top; y++) put(x, y, z, "air");
            put(x, Y - 9, z, (x + z & 1) == 0 ? "black_concrete" : "gray_concrete");
            put(x, top, z, (Math.floorMod(x, 4) == 0 && Math.floorMod(z, 4) == 0) ? "sea_lantern" : "black_concrete");
            if (wall) {
                int along = (x == hx0 || x == hx1) ? z : x;
                for (int y = Y - 9; y < top; y++) {
                    String s;
                    if (Math.floorMod(along, 4) == 0) s = neon[Math.floorMod(along / 4, neon.length)] + "_stained_glass";
                    else if (y % 3 == 0) s = "gray_concrete";
                    else s = Math.floorMod(along + y, 2) == 0 ? "black_concrete" : "black_wool";
                    put(x, y, z, s);
                }
                // light behind the coloured strips
                int ix = x == hx0 ? x - 1 : x == hx1 ? x + 1 : x, iz = z == hz0 ? z - 1 : z == hz1 ? z + 1 : z;
                if (Math.floorMod(along, 4) == 0) for (int y = Y - 9; y < top; y++) put(ix, y, iz, "sea_lantern");
            }
        }
        // the dance floor, its quartz rim and glass railing, with an invisible wall above
        for (int x = X0 - 3; x <= X0 + SIZE + 2; x++) for (int z = Z0 - 3; z <= Z0 + SIZE + 2; z++) {
            boolean inFloor = x >= X0 && x < X0 + SIZE && z >= Z0 && z < Z0 + SIZE;
            if (inFloor) put(x, Y, z, neon[((x - X0) / 3 + (z - Z0) / 3) % neon.length] + "_concrete");
            else {
                put(x, Y, z, (x + z) % 4 == 0 ? "sea_lantern" : "quartz_block");
                put(x, Y - 1, z, "smooth_quartz");
                put(x, Y + 1, z, "white_stained_glass");
                put(x, Y + 2, z, "white_stained_glass");
                for (int y = Y + 3; y < top; y++) put(x, y, z, "barrier");
            }
        }
        // pillars carrying the floor down to the club floor
        for (int[] c : new int[][]{{X0 - 3, Z0 - 3}, {X0 + SIZE + 2, Z0 - 3}, {X0 - 3, Z0 + SIZE + 2}, {X0 + SIZE + 2, Z0 + SIZE + 2}})
            for (int y = Y - 8; y < Y - 1; y++) put(c[0], y, c[1], "quartz_pillar");
        // the DJ stage on the south side: platform, decks, LED wall
        int sz0 = Z0 + SIZE + 3, sz1 = hz1 - 1;
        for (int x = -9; x <= 8; x++) for (int z = sz0; z <= sz1; z++) {
            put(x, Y - 1, z, "polished_blackstone");
            put(x, Y, z, z == sz0 ? "polished_blackstone_brick_slab[type=top]" : "black_concrete");
        }
        for (int x = -3; x <= 2; x++) {
            put(x, Y + 1, sz0 + 1, "polished_blackstone_bricks");
            put(x, Y + 2, sz0 + 1, x == -2 || x == 1 ? "jukebox" : x == -1 || x == 0 ? "note_block" : "polished_blackstone_brick_slab[type=bottom]");
        }
        for (int x = -10; x <= 9; x++) for (int y = Y + 3; y <= Y + 12; y++)
            put(x, y, hz1 - 1, neon[Math.floorMod((x + 10) / 2 + (y - Y) / 2, neon.length)] + "_stained_glass");
        for (int x = -10; x <= 9; x++) for (int y = Y + 3; y <= Y + 12; y++) put(x, y, hz1, "sea_lantern");
        // speaker stacks beside the stage and in the back corners
        for (int[] c : new int[][]{{-12, sz0 + 1}, {11, sz0 + 1}, {X0 - 7, Z0 - 8}, {X0 + SIZE + 6, Z0 - 8}}) {
            for (int dx = 0; dx <= 1; dx++) for (int y = Y - 8; y <= Y + 7; y++)
                put(c[0] + dx, y, c[1], y % 3 == 0 ? "gray_concrete" : (y % 3 == 1 ? "note_block" : "black_concrete"));
            put(c[0], Y + 8, c[1], "end_rod");
            put(c[0] + 1, Y + 8, c[1], "end_rod");
        }
        // balcony on the north side for the players who are out, with a railing and seats
        for (int x = X0 - 3; x <= X0 + SIZE + 2; x++) for (int z = Z0 - 10; z <= Z0 - 4; z++) {
            put(x, Y + 3, z, z == Z0 - 4 ? "quartz_block" : ((x + z) % 2 == 0 ? "polished_blackstone" : "polished_blackstone_bricks"));
            put(x, Y + 2, z, "smooth_quartz");
            if (z == Z0 - 9 && Math.floorMod(x, 3) != 0) put(x, Y + 4, z, "dark_oak_stairs[facing=south]");
        }
        for (int x = X0 - 3; x <= X0 + SIZE + 2; x++) put(x, Y + 4, Z0 - 3, "white_stained_glass_pane[east=true,west=true]");
        for (int x = X0 - 3; x <= X0 + SIZE + 2; x += 4) for (int y = Y - 8; y <= Y + 1; y++) put(x, y, Z0 - 7, "quartz_pillar");
        // the lighting rig: a truss square over the floor with coloured lamps hanging from it
        int ry = top - 3;
        for (int x = X0 - 1; x <= X0 + SIZE; x++) for (int z : new int[]{Z0 - 1, Z0 + SIZE}) {
            put(x, ry, z, "iron_bars[east=true,west=true]");
            if (Math.floorMod(x, 4) == 0) put(x, ry - 1, z, neon[Math.floorMod(x, neon.length)] + "_stained_glass");
        }
        for (int z = Z0 - 1; z <= Z0 + SIZE; z++) for (int x : new int[]{X0 - 1, X0 + SIZE}) {
            put(x, ry, z, "iron_bars[north=true,south=true]");
            if (Math.floorMod(z, 4) == 0) put(x, ry - 1, z, neon[Math.floorMod(z + 3, neon.length)] + "_stained_glass");
        }
        for (int[] c : new int[][]{{X0 - 1, Z0 - 1}, {X0 + SIZE, Z0 - 1}, {X0 - 1, Z0 + SIZE}, {X0 + SIZE, Z0 + SIZE}})
            for (int y = ry + 1; y < top; y++) put(c[0], y, c[1], "iron_chain");
        // the disco ball
        for (int y = Y + 11; y < top; y++) put(0, y, 0, "iron_chain");
        for (int dx = -3; dx <= 3; dx++) for (int dy = -3; dy <= 3; dy++) for (int dz = -3; dz <= 3; dz++) {
            double d = Math.sqrt(dx * dx + dy * dy + dz * dz);
            if (d <= 2.9) put(dx, Y + 8 + dy, dz, d > 2.0 ? ((dx + dy + dz) % 2 == 0 ? "white_stained_glass" : "light_gray_stained_glass") : "sea_lantern");
        }
    }

    /**
     * A beach party at sunset: the dance floor on a wooden pier over the sea (falling off is a splash),
     * a sandy beach on the north side with palm trees and a raised deck with sun loungers and umbrellas
     * for the players who are out, and a tiki stage with a sunset LED wall on the south side.
     */
    private void buildBeach() {
        int R = 44, sea = Y - 6, bed = Y - 12, top = Y + 16;
        // sea and sea bed, the beach rising on the north side
        for (int x = -R; x <= R; x++) for (int z = -R; z <= R; z++) {
            for (int y = bed; y <= top; y++) put(x, y, z, "air");
            put(x, bed, z, (x * 7 + z * 13 & 7) == 0 ? "gravel" : "sand");
            // beach surface: high and flat far north, sloping into the water towards the pier
            int sand = z <= -26 ? Y + 2 : z <= -16 ? Y + 2 - (z + 26) : bed;
            if (Math.abs(x) > 34) sand = Math.max(sand, bed + 2 + (Math.abs(x) - 34) / 2);
            for (int y = bed + 1; y <= Math.min(sand, top); y++) put(x, y, z, y >= sand - 1 ? "sand" : "sandstone");
            for (int y = Math.max(bed + 1, sand + 1); y <= sea; y++) put(x, y, z, "water");
        }
        // a few lily pads and sea grass in the shallows
        for (int i = 0; i < 40; i++) {
            int x = rnd.nextInt(2 * R) - R, z = rnd.nextInt(2 * R) - R;
            if (world.getBlockAt(x, sea, z).getType() == Material.WATER && world.getBlockAt(x, sea + 1, z).getType() == Material.AIR
                    && (Math.abs(x) > 17 || Math.abs(z) > 17)) put(x, sea + 1, z, "lily_pad");
        }
        // the pier: the dance floor in a rim of planks with lamps, a rope railing and an invisible wall
        for (int x = X0 - 3; x <= X0 + SIZE + 2; x++) for (int z = Z0 - 3; z <= Z0 + SIZE + 2; z++) {
            boolean inFloor = x >= X0 && x < X0 + SIZE && z >= Z0 && z < Z0 + SIZE;
            if (inFloor) {
                put(x, Y, z, COLORS[((x - X0) / 3 + (z - Z0) / 3) % COLORS.length] + "_concrete");
                continue;
            }
            boolean outer = x == X0 - 3 || x == X0 + SIZE + 2 || z == Z0 - 3 || z == Z0 + SIZE + 2;
            put(x, Y, z, (x + z) % 5 == 0 ? "sea_lantern" : (x + z & 1) == 0 ? "birch_planks" : "stripped_birch_wood");
            put(x, Y - 1, z, "stripped_oak_wood");
            put(x, Y + 1, z, outer ? "birch_fence" : "barrier");
            for (int y = Y + 2; y < top; y++) put(x, y, z, "barrier");
            if (outer && Math.floorMod(x + z, 6) == 0) {
                put(x, Y + 1, z, "birch_fence");
                put(x, Y + 2, z, "lantern");
            }
        }
        // posts carrying the pier down to the sea bed
        for (int x = X0 - 3; x <= X0 + SIZE + 2; x += 6) for (int z : new int[]{Z0 - 3, Z0 + SIZE + 2})
            for (int y = bed + 1; y < Y - 1; y++) put(x, y, z, "oak_log");
        for (int z = Z0 - 3; z <= Z0 + SIZE + 2; z += 6) for (int x : new int[]{X0 - 3, X0 + SIZE + 2})
            for (int y = bed + 1; y < Y - 1; y++) put(x, y, z, "oak_log");
        // the deck on the north side for the players who are out: loungers, umbrellas, lanterns
        for (int x = X0 - 3; x <= X0 + SIZE + 2; x++) for (int z = Z0 - 10; z <= Z0 - 4; z++) {
            for (int y = Y + 4; y < top; y++) if (world.getBlockAt(x, y, z).getType() == Material.SAND) put(x, y, z, "air");
            put(x, Y + 3, z, z == Z0 - 4 ? "stripped_spruce_wood" : (x & 1) == 0 ? "spruce_planks" : "stripped_spruce_wood");
            put(x, Y + 2, z, "spruce_planks");
            if (z == Z0 - 9 && Math.floorMod(x, 3) != 0) put(x, Y + 4, z, "spruce_stairs[facing=south]");
        }
        for (int x = X0 - 3; x <= X0 + SIZE + 2; x++) put(x, Y + 4, Z0 - 3, Math.floorMod(x, 4) == 0 ? "spruce_fence" : "spruce_fence");
        for (int x = X0 - 3; x <= X0 + SIZE + 2; x += 4) put(x, Y + 5, Z0 - 3, "lantern");
        for (int x = X0 - 3; x <= X0 + SIZE + 2; x += 5) for (int y = bed + 1; y <= Y + 1; y++) put(x, y, Z0 - 7, "spruce_log");
        // umbrellas between the loungers
        String[] cloth = {"red", "yellow", "light_blue", "lime", "orange"};
        int k = 0;
        for (int x = X0 - 1; x <= X0 + SIZE; x += 6, k++) {
            int z = Z0 - 7;
            for (int y = Y + 4; y <= Y + 6; y++) put(x, y, z, "spruce_fence");
            for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++)
                put(x + dx, Y + 7, z + dz, ((dx + dz) & 1) == 0 ? cloth[k % cloth.length] + "_wool" : "white_wool");
        }
        // the tiki stage on the south side with a sunset LED wall
        int sz0 = Z0 + SIZE + 3, sz1 = sz0 + 7;
        for (int x = -11; x <= 10; x++) for (int z = sz0; z <= sz1; z++) {
            put(x, Y - 1, z, "stripped_jungle_wood");
            put(x, Y, z, z == sz0 ? "bamboo_mosaic_slab[type=top]" : "bamboo_mosaic");
            if ((x == -11 || x == 10) && (z == sz0 || z == sz1)) for (int y = bed + 1; y < Y - 1; y++) put(x, y, z, "jungle_log");
        }
        for (int x = -3; x <= 2; x++) {
            put(x, Y + 1, sz0 + 1, "bamboo_block");
            put(x, Y + 2, sz0 + 1, x == -2 || x == 1 ? "jukebox" : x == -1 || x == 0 ? "note_block" : "bamboo_mosaic_slab[type=bottom]");
        }
        String[] sunset = {"red", "orange", "yellow", "orange", "red", "magenta", "purple"};
        for (int x = -10; x <= 9; x++) for (int y = Y + 1; y <= Y + 13; y++) {
            double d = Math.hypot(x + 0.5, (y - (Y + 3)) * 1.1);
            String c = d < 5 ? "yellow" : sunset[Math.min(sunset.length - 1, (int) ((y - Y - 1) / 2.0))];
            put(x, y, sz1, c + "_stained_glass");
            put(x, y, sz1 + 1, "shroomlight");
        }
        for (int[] c : new int[][]{{-11, sz0 + 1}, {10, sz0 + 1}}) {
            for (int y = Y + 1; y <= Y + 6; y++) put(c[0], y, c[1], "bamboo_block");
            put(c[0], Y + 7, c[1], "campfire[lit=true]");
        }
        // tiki torches along the beach
        for (int x = -30; x <= 30; x += 10) {
            put(x, Y + 3, -27, "bamboo_fence");
            put(x, Y + 4, -27, "bamboo_fence");
            put(x, Y + 5, -27, "torch");
        }
        // palm trees on the beach and two on little sand islands
        for (int[] p : new int[][]{{-34, -32}, {-24, -38}, {-14, -33}, {16, -35}, {27, -31}, {36, -38}, {-38, -20}, {38, -18}, {-30, 24}, {30, 22}}) {
            int x = p[0], z = p[1], ground = Y + 2;
            if (z > -16) {
                // a sand island in the sea
                ground = sea + 1;
                for (int dx = -3; dx <= 3; dx++) for (int dz = -3; dz <= 3; dz++)
                    if (dx * dx + dz * dz <= 10) for (int y = bed + 1; y <= ground; y++) put(x + dx, y, z + dz, "sand");
            }
            palm(x, ground + 1, z);
        }
    }

    /** A palm: a leaning trunk and drooping leaves. */
    private void palm(int x, int y, int z) {
        int h = 6 + rnd.nextInt(3), lx = rnd.nextBoolean() ? 1 : -1;
        int tx = x;
        for (int i = 0; i < h; i++) {
            if (i == h / 2 + 1) tx += lx;
            put(tx, y + i, z, "jungle_log");
        }
        int ty = y + h;
        put(tx, ty, z, "jungle_leaves[persistent=true]");
        int[][] arms = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}, {1, 1}, {-1, -1}, {1, -1}, {-1, 1}};
        for (int[] a : arms) {
            int len = a[0] != 0 && a[1] != 0 ? 2 : 3;
            for (int i = 1; i <= len; i++) put(tx + a[0] * i, ty - (i == len ? 1 : 0), z + a[1] * i, "jungle_leaves[persistent=true]");
        }
        put(tx + 1, ty - 1, z, "cocoa[facing=west,age=2]");
    }

    // ---------------------------------------------------------------- floor

    private BlockData concrete(int c) {
        return Bukkit.createBlockData("minecraft:" + COLORS[c] + "_concrete");
    }

    /** A new random pattern: tiles, stripes, rings or blobs. */
    private void newFloor() {
        int style = rnd.nextInt(4), tile = 2 + rnd.nextInt(2);
        double ox = rnd.nextDouble() * 10, oz = rnd.nextDouble() * 10;
        int[] palette = new int[COLORS.length];
        // all ten colours in a random order (drawn one by one, a floor sometimes had only two or three)
        for (int i = 0; i < palette.length; i++) palette[i] = i;
        for (int i = palette.length - 1; i > 0; i--) {
            int j = rnd.nextInt(i + 1), t = palette[i];
            palette[i] = palette[j];
            palette[j] = t;
        }
        for (int x = 0; x < SIZE; x++) for (int z = 0; z < SIZE; z++) {
            int v = switch (style) {
                case 0 -> palette[((x / tile) * 7 + (z / tile) * 13 + rnd.nextInt(3)) % palette.length];
                case 1 -> palette[((x + z) / tile) % palette.length];
                case 2 -> palette[(int) (Math.hypot(x - SIZE / 2.0, z - SIZE / 2.0) / tile) % palette.length];
                default -> palette[(int) Math.abs((Math.sin(x * 0.35 + ox) + Math.cos(z * 0.33 + oz)) * 3.5) % palette.length];
            };
            floor[x][z] = v;
        }
        paint(false);
    }

    /** Draw the floor; with {@code onlyCalled} every other colour becomes air. */
    private void paint(boolean onlyCalled) {
        World w = w();
        for (int x = 0; x < SIZE; x++) for (int z = 0; z < SIZE; z++) {
            boolean keep = !onlyCalled || floor[x][z] == color;
            w.getBlockAt(X0 + x, Y, Z0 + z).setBlockData(keep ? concrete(floor[x][z]) : Material.AIR.createBlockData(), false);
        }
    }

    /**
     * The colour to call and how long it takes ({@link #ticks}): one that everybody still in can run to in time. When there
     * is none, the nearest one, and a little more time for it: the fast rounds must be hard, never impossible.
     */
    private int pickCalled() {
        int time = callTicks();
        double[] worst = new double[COLORS.length];
        int[] tiles = new int[COLORS.length];
        for (int[] row : floor) for (int v : row) tiles[v]++;
        for (Player p : online(alive)) {
            double px = p.getLocation().getX() - X0 - 0.5, pz = p.getLocation().getZ() - Z0 - 0.5;
            double[] near = new double[COLORS.length];
            java.util.Arrays.fill(near, Double.MAX_VALUE);
            for (int x = 0; x < SIZE; x++) for (int z = 0; z < SIZE; z++) near[floor[x][z]] = Math.min(near[floor[x][z]], Math.hypot(x - px, z - pz));
            for (int c = 0; c < worst.length; c++) worst[c] = Math.max(worst[c], near[c]);
        }
        List<Integer> options = new ArrayList<>();
        int nearest = -1;
        for (int c = 0; c < worst.length; c++) {
            // a tile or two is no place for a crowd
            if (tiles[c] < Math.max(3, alive.size())) continue;
            if (nearest < 0 || worst[c] < worst[nearest]) nearest = c;
            if (runTicks(worst[c]) <= time) options.add(c);
        }
        if (nearest < 0) nearest = floor[rnd.nextInt(SIZE)][rnd.nextInt(SIZE)];
        int c = options.isEmpty() ? nearest : options.get(rnd.nextInt(options.size()));
        ticks = Math.max(time, Math.min(90, runTicks(worst[c])));
        return c;
    }

    /** Ticks to notice the colour and sprint this far. */
    private static int runTicks(double blocks) {
        return 14 + (int) Math.ceil(blocks / 0.26);
    }

    // ---------------------------------------------------------------- power-ups

    private void spawnPower() {
        clearPower();
        power = Power.values()[rnd.nextInt(Power.values().length)];
        powerAt = new int[]{X0 + 2 + rnd.nextInt(SIZE - 4), Z0 + 2 + rnd.nextInt(SIZE - 4)};
        powerDisplay = w().spawn(new Location(w(), powerAt[0] + 0.5, Y + 1.6, powerAt[1] + 0.5), ItemDisplay.class, d -> {
            d.setItemStack(new ItemStack(power.icon));
            d.setBillboard(Display.Billboard.CENTER);
            d.setGlowing(true);
            d.setPersistent(false);
        });
        for (Player p : online(playing)) {
            Lang.msg(p, "bp.power.spawn", Lang.t(p, "bp.power." + power.name().toLowerCase()));
            p.playSound(p.getLocation(), Sound.BLOCK_BEACON_POWER_SELECT, 0.6f, 1.6f);
        }
    }

    private void clearPower() {
        if (powerDisplay != null && powerDisplay.isValid()) powerDisplay.remove();
        powerDisplay = null;
        power = null;
    }

    private void checkPower() {
        if (power == null) return;
        w().spawnParticle(Particle.HAPPY_VILLAGER, powerAt[0] + 0.5, Y + 1.3, powerAt[1] + 0.5, 2, 0.3, 0.3, 0.3, 0);
        for (Player p : online(alive)) {
            Location l = p.getLocation();
            if (Math.abs(l.getX() - (powerAt[0] + 0.5)) > 1 || Math.abs(l.getZ() - (powerAt[1] + 0.5)) > 1 || Math.abs(l.getY() - (Y + 1)) > 1.5) continue;
            switch (power) {
                case SPEED -> p.addPotionEffect(new PotionEffect(PotionEffectType.SPEED, 20 * 10, 1, false, true));
                case JUMP -> p.addPotionEffect(new PotionEffect(PotionEffectType.JUMP_BOOST, 20 * 10, 1, false, true));
                case BLIND -> {
                    for (Player o : online(alive)) if (!o.equals(p)) o.addPotionEffect(new PotionEffect(PotionEffectType.BLINDNESS, 20 * 3, 0, false, false));
                }
            }
            for (Player o : online(playing)) Lang.msg(o, "bp.power.got", Disguise.shown(p), Lang.t(o, "bp.power." + power.name().toLowerCase()));
            Sfx.play(p, Sfx.LEVELUP, 0.8f, 1.6f);
            clearPower();
            return;
        }
    }

    // ---------------------------------------------------------------- game loop

    private void tick() {
        queue.removeIf(u -> Bukkit.getPlayer(u) == null);
        switch (phase) {
            case IDLE -> {
                if (queue.size() >= MIN) {
                    phase = Phase.COUNTDOWN;
                    ticks = WAIT * 20;
                    for (Player p : online(queue)) Lang.msg(p, "ttt.enough", WAIT);
                }
            }
            case COUNTDOWN -> {
                if (queue.size() < MIN) { phase = Phase.IDLE; return; }
                if (queue.size() >= MAX && ticks > 200) {
                    ticks = 200;
                    for (Player p : online(queue)) Lang.msg(p, "queue.full", 10);
                }
                if (--ticks <= 0) begin();
            }
            case MUSIC -> {
                if (ticks % 10 == 0) w().spawnParticle(Particle.NOTE, X0 + SIZE / 2.0, Y + 4, Z0 + SIZE / 2.0, 6, 8, 2, 8, 1);
                // now and then a power-up drops onto the floor while the music plays
                if (ticks == 60 && round >= 2 && power == null && rnd.nextInt(100) < 55) spawnPower();
                checkPower();
                if (--ticks <= 0) call();
            }
            case CALL -> {
                checkPower();
                float left = Math.max(0, ticks / (float) callTotal);
                bars.forEach((l, bar) -> bar.progress(left));
                if (--ticks <= 0) {
                    phase = Phase.FALL;
                    ticks = 60;
                    clearPower();
                    paint(true);
                    for (Player p : online(playing)) p.playSound(p.getLocation(), Sound.BLOCK_GLASS_BREAK, 1f, 0.8f);
                }
            }
            case FALL -> {
                if (--ticks <= 0) {
                    if (alive.size() <= 1 || round >= 40) {
                        end();
                        return;
                    }
                    music();
                }
            }
            case END -> { if (--ticks <= 0) finish(); }
        }
        // falling off = out
        if (phase == Phase.MUSIC || phase == Phase.CALL || phase == Phase.FALL) {
            List<Player> in = online(alive);
            if (in.stream().anyMatch(p -> p.getLocation().getY() < Y - 2)) {
                // the last ones all fell (the others are only a moment higher): nobody has won yet
                if (startedWith > 1 && in.stream().allMatch(p -> p.getLocation().getY() < Y + 0.8)) tie(in);
                else for (Player p : in) if (p.getLocation().getY() < Y - 2) eliminate(p);
            }
            // (who started counts: when one of the last two leaves, the other has won)
            if (phase != Phase.END && (alive.isEmpty() || alive.size() == 1 && startedWith > 1)) end();
        }
        // who watches and falls off the stand is back on it (it has open sides), and the winner off the floor too
        if (!open() && Bukkit.getCurrentTick() % 5 == 0)
            for (Player p : online(playing)) if ((phase == Phase.END || !alive.contains(p.getUniqueId())) && isArena(p.getWorld()) && p.getLocation().getY() < Y - 2) {
                p.setFallDistance(0);
                p.teleport(balcony());
            }
    }

    /** Everybody left fell at the same moment: they dance on; after the third time they share the win. */
    private void tie(List<Player> fell) {
        if (++ties >= 3) {
            for (Player p : fell) {
                p.setFallDistance(0);
                p.teleport(balcony());
            }
            end();
            return;
        }
        newFloor();
        for (Player p : fell) {
            p.setVelocity(new org.bukkit.util.Vector());
            p.setFallDistance(0);
            p.teleport(new Location(w(), X0 + 2 + rnd.nextInt(SIZE - 4) + .5, Y + 1, Z0 + 2 + rnd.nextInt(SIZE - 4) + .5, p.getLocation().getYaw(), 0));
        }
        for (Player p : online(playing)) {
            p.getInventory().clear();
            p.showTitle(Title.title(Text.mm(Lang.t(p, "bp.tie")), Text.mm(Lang.t(p, "bp.tie.sub", fell.size())),
                    Title.Times.times(Duration.ofMillis(100), Duration.ofMillis(1600), Duration.ofMillis(300))));
            p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_PLING, 1f, 0.8f);
        }
        phase = Phase.FALL;
        ticks = 30;
    }

    private int callTicks() {
        return Math.max(25, 90 - round * 6);
    }

    private void begin() {
        useMap(votes.winner(Theme.values().length, mapIndex + 1, queue));
        votes.clear();
        playing.clear();
        alive.clear();
        for (Player p : online(queue)) {
            if (playing.size() >= MAX) break;
            playing.add(p.getUniqueId());
            alive.add(p.getUniqueId());
        }
        queue.removeAll(playing);
        startedWith = playing.size();
        ties = 0;
        round = 0;
        color = -1;
        newFloor();
        for (Player p : online(playing)) {
            p.closeInventory();
            plugin.cosmetics().turnOff(p);
            p.getInventory().clear();
            p.setGameMode(GameMode.ADVENTURE);
            p.teleport(new Location(w(), X0 + 2 + rnd.nextInt(SIZE - 4) + .5, Y + 1, Z0 + 2 + rnd.nextInt(SIZE - 4) + .5, rnd.nextFloat() * 360, 0));
            Sfx.play(p, Sfx.DJ_INTRO);
            p.showBossBar(bars.get(Lang.of(p)));
            p.showTitle(Title.title(Text.mm("<gradient:#ff5fd2:#5fd2ff>" + PackIcons.title("BLOCK PARTY")), Text.mm(Lang.t(p, "bp.howto")),
                    Title.Times.times(Duration.ofMillis(300), Duration.ofSeconds(3), Duration.ofMillis(700))));
            Lang.msg(p, "bp.map", theme.name);
            // the songs play as records: a player with that slider at zero hears nothing
            if (musicHint.add(p.getUniqueId())) Lang.msg(p, "bp.music.hint");
        }
        music();
    }

    private void music() {
        round++;
        if (round > 1) newFloor();
        phase = Phase.MUSIC;
        ticks = (5 + rnd.nextInt(5)) * 20;
        bars.forEach((l, bar) -> {
            bar.name(Text.mm(Lang.t(l, "bp.bar.music", round, alive.size())));
            bar.progress(1f);
            bar.color(BossBar.Color.PINK);
        });
        for (Player p : online(playing)) p.getInventory().clear();
        for (UUID u : alive) plugin.dataStore().get(u).partyRounds++;
        plugin.dataStore().markDirty();
        // the next part of the track, or a new track once this one has run out (and at the start of a game)
        boolean fresh = part >= PARTS || round == 1;
        if (fresh) {
            song = (song + 1 + rnd.nextInt(TRACKS.length - 1)) % TRACKS.length;
            part = 0;
        }
        String sound = "rlgmng:music.bp." + TRACKS[song][0] + "." + (++part);
        for (Player p : online(playing)) {
            p.stopSound(SoundCategory.RECORDS);
            p.playSound(p, sound, SoundCategory.RECORDS, 1f, 1f);
            if (fresh) p.sendActionBar(Text.mm(Lang.t(p, "bp.nowplaying", TRACKS[song][1])));
        }
    }

    private void call() {
        phase = Phase.CALL;
        for (Player p : online(playing)) {
            // the DJ cuts the music: record scratch
            p.stopSound(SoundCategory.RECORDS);
            p.playSound(p.getLocation(), Sound.BLOCK_GRINDSTONE_USE, 0.8f, 1.7f);
            p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_BASS, 1f, 0.5f);
        }
        color = pickCalled();
        callTotal = ticks;
        ItemStack block = new ItemStack(Material.valueOf(COLORS[color].toUpperCase() + "_CONCRETE"));
        for (Player p : online(playing)) {
            String name = TAGS[color] + "<bold>" + Lang.t(p, "bp.color." + COLORS[color]).toUpperCase();
            p.showTitle(Title.title(Text.mm(name), Text.mm(Lang.t(p, "bp.standon")),
                    Title.Times.times(Duration.ZERO, Duration.ofMillis(ticks * 50L), Duration.ofMillis(200))));
            p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_PLING, 1f, 2f);
            for (int i = 0; i < 9; i++) p.getInventory().setItem(i, Items.make(block.getType(), name));
        }
        bars.forEach((l, bar) -> {
            bar.name(Text.mm(TAGS[color] + "<bold>" + Lang.t(l, "bp.color." + COLORS[color]).toUpperCase()));
            bar.color(BossBar.Color.YELLOW);
        });
    }

    private void eliminate(Player p) {
        if (!alive.remove(p.getUniqueId())) return;
        p.teleport(balcony());
        p.getInventory().clear();
        p.setFallDistance(0);
        p.playSound(p.getLocation(), Sound.ENTITY_VILLAGER_HURT, 1f, 1f);
        for (Player o : online(playing)) Lang.msg(o, "bp.out", Disguise.shown(p), alive.size());
    }

    private void end() {
        if (phase == Phase.END) return;
        phase = Phase.END;
        ticks = 80;
        clearPower();
        // the last one, or everybody who is still in after the last round
        List<Player> winners = startedWith > 1 || round >= 40 ? online(alive) : List.of();
        String names = String.join(", ", winners.stream().map(Disguise::shown).toList());
        for (Player p : online(playing)) {
            boolean won = winners.contains(p);
            p.showTitle(Title.title(Text.mm(won ? Lang.t(p, "bp.win") : Lang.t(p, "bp.over")),
                    Text.mm(winners.isEmpty() ? "" : Lang.t(p, "bp.winner", names, round)),
                    Title.Times.times(Duration.ofMillis(200), Duration.ofSeconds(3), Duration.ofMillis(600))));
            if (won) {
                // full prize only with 3+ players and at most 10 paid wins a day (no farming with an alt)
                plugin.data(p).partyWins++;
                plugin.reward(p, "party", 10, startedWith >= 3 ? REWARD : 30, 20, Lang.t(p, "bp.reason"));
                Sfx.play(p, Sfx.VICTORY);
                plugin.victory().winner(p, "bp", 1, () -> ticks = 1);
            } else {
                plugin.reward(p, "party-play", 30, 5 + 2L * Math.min(round, 10), 3, Lang.t(p, "reason.participation"));
            }
        }
        plugin.dataStore().markDirty();
    }

    private void finish() {
        var players = online(playing);
        // reset first: giveLobbyItems skips anyone still marked as playing
        playing.clear();
        alive.clear();
        for (Player p : players) {
            bars.values().forEach(p::hideBossBar);
            p.stopSound(SoundCategory.RECORDS);
            plugin.lobby().sendToLobby(p, true);
        }
        color = -1;
        newFloor();
        phase = Phase.IDLE;
    }
}
