package eu.theredline.core;

import eu.theredline.core.Lang.Language;
import eu.theredline.core.bw.BwMap;
import io.papermc.paper.event.player.AsyncChatEvent;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.entity.Display;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import net.kyori.adventure.text.Component;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerAdvancementDoneEvent;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.persistence.PersistentDataType;

import java.io.File;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * One shared waiting island for every queued game, far away in the lobby world ("Free Lobby" schematic).
 * Games never mix: players only see, hear (chat) and list (tab) players of the same game.
 */
public final class GameLobby implements Listener {
    public static final int VERSION = 4;
    private static final int CX = -1000, CZ = 0, Y = LobbyBuilder.Y, R = 26;
    private final RedlineCore plugin;
    /** Which "server" each player is on: lobby, ttt, bw, survival... (read by the async chat thread). */
    private final Map<UUID, String> zones = new ConcurrentHashMap<>();
    /**
     * The zone split per server: every BedWars / Pillars / ... server (arena) on its own, in the game lobby
     * too (by the server you wait for). Chat, tab, visibility and join/quit/death messages go by this.
     */
    private final Map<UUID, String> rooms = new ConcurrentHashMap<>();
    private static final java.util.Set<String> GAMES = java.util.Set.of("ttt", "bw", "bb", "pl", "spb", "bp", "pg", "dis", "spy");
    private final Map<Language, TextDisplay> holos = new EnumMap<>(Language.class);

    /**
     * Helpers on the five stone stands of the stage (x, y, z of the slab top, relative to CX/CZ).
     * The middle stand holds the game's own helper (bw/ttt share it, each seen only by that game's queue),
     * with "back to lobby" on its left and the map vote on its right for everyone waiting.
     */
    private record Helper(String kind, double dx, double dz, String skin, org.bukkit.Material hand) {}
    private static final Helper[] HELPERS = {
            new Helper("back", -2, -20, "guide", org.bukkit.Material.RED_DYE),
            new Helper("ttt", 0, -21, "detective", org.bukkit.Material.NAME_TAG),
            new Helper("bw", 0, -21, "knight", org.bukkit.Material.WHITE_WOOL),
            new Helper("spy", 0, -21, "detective", org.bukkit.Material.SPYGLASS),
            new Helper("pl", 0, -21, "athlete", org.bukkit.Material.NETHER_STAR),
            new Helper("spb", 0, -21, "builder", org.bukkit.Material.SEA_LANTERN),
            new Helper("bb", 0, -21, "builder", org.bukkit.Material.BRICKS),
            new Helper("pg", 0, -21, "dj", org.bukkit.Material.CAKE),
            new Helper("bp", 0, -21, "dj", org.bukkit.Material.MUSIC_DISC_CAT),
            new Helper("vote", 2, -20, "builder", org.bukkit.Material.FILLED_MAP),
            new Helper("stats", -5, -19, "athlete", org.bukkit.Material.BOOK),
            new Helper("top", 5, -19, "gladiator", org.bukkit.Material.GOLD_INGOT)};

    /** Per game: the stats shown on the outer stands (label key, value) and what the top 5 is ranked by. */
    private record GameStats(String name, java.util.function.Function<PlayerData, long[]> values, String[] labels,
                             java.util.function.ToLongFunction<PlayerData> rank) {}
    private static final Map<String, GameStats> STATS = Map.of(
            "bw", new GameStats("BedWars", d -> new long[]{d.bwGames, d.bwWins, d.bwKills, d.bwFinalKills, d.bwBeds},
                    new String[]{"games", "wins", "kills", "final", "beds"}, d -> d.bwWins),
            "ttt", new GameStats("TTT", d -> new long[]{d.tttGames, d.tttWins, d.tttKills}, new String[]{"games", "wins", "kills"}, d -> d.tttWins),
            "bb", new GameStats("Build Battle", d -> new long[]{d.bbGames, d.bbWins, d.bbPoints}, new String[]{"games", "wins", "points"}, d -> d.bbWins),
            "pl", new GameStats("Pillars", d -> new long[]{d.plGames, d.plWins, d.plKills}, new String[]{"games", "wins", "kills"}, d -> d.plWins),
            "spb", new GameStats("Speed Builders", d -> new long[]{d.sbGames, d.sbWins, d.sbPerfect}, new String[]{"games", "wins", "perfect"}, d -> d.sbWins),
            "bp", new GameStats("Block Party", d -> new long[]{d.partyWins, d.partyRounds}, new String[]{"wins", "rounds"}, d -> d.partyWins),
            "pg", new GameStats("Party Games", d -> new long[]{d.pgGames, d.pgWins, d.pgPoints}, new String[]{"games", "wins", "points"}, d -> d.pgWins),
            "spy", new GameStats("Find the Spy", d -> new long[]{d.spyGames, d.spyWins, d.spyCatches, d.spyTasks}, new String[]{"games", "wins", "catches", "tasks"}, d -> d.spyWins));
    /** Each player's own stats card (only they see it) and the shared top 5 per game and language. */
    private final Map<UUID, TextDisplay> statCards = new java.util.HashMap<>();
    private final Map<String, TextDisplay> topBoards = new java.util.HashMap<>();
    private org.bukkit.entity.ItemDisplay crest;
    private int topAge = 999;
    private final Map<String, org.bukkit.entity.Mannequin> npcs = new java.util.HashMap<>();
    private final Map<String, Map<Language, TextDisplay>> npcLabels = new java.util.HashMap<>();

    public GameLobby(RedlineCore plugin) {
        this.plugin = plugin;
    }

    private World w() {
        return plugin.lobby().world();
    }

    public Location spawn() {
        return new Location(w(), CX + 0.5, Y + 1.5, CZ + 0.5, 180f, 0f); // on a bottom slab
    }

    /** On the waiting island (any height). */
    public boolean inside(Location l) {
        if (!plugin.lobby().isLobby(l.getWorld())) return false;
        // the island (Free Lobby by Qualis Builds) reaches 35 blocks west/east, 39 north and 19 south of the spawn
        double dx = l.getX() - CX, dz = l.getZ() - CZ;
        return Math.abs(dx) < 45 && dz > -48 && dz < 28;
    }

    public void start() {
        ensure();
        Bukkit.getScheduler().runTaskLater(plugin, this::spawnNpcs, 100L);
        Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 20L, 20L);
    }

    /** Called after joining a TTT/BedWars queue. */
    public void enter(Player p) {
        plugin.lobby().movementBoost(p, false);
        if (!inside(p.getLocation())) {
            plugin.cosmetics().stopMorph(p);
            p.teleport(spawn());
            p.playSound(spawn(), Sound.ENTITY_ENDERMAN_TELEPORT, 0.6f, 1.2f);
            Lang.msg(p, "wl.welcome");
        }
        plugin.vip().refresh(p);
        plugin.lobby().giveLobbyItems(p);
        plugin.lobby().refreshSidebar(p);
        refreshVisibility();
    }

    /** Called after leaving a TTT/BedWars queue: back to the main lobby unless they joined another game. */
    public void exitIfIdle(Player p) {
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (p.isOnline() && inside(p.getLocation()) && !waiting(p)) plugin.lobby().sendToLobby(p, true);
        });
    }

    private boolean waiting(Player p) {
        // every minigame queue (Duels has its own lobby, so it doesn't count here)
        return plugin.inAnyQueue(p) && !plugin.duels().inQueue(p);
    }

    private void tick() {
        for (Player p : w().getPlayers()) {
            if (!inside(p.getLocation())) continue;
            if (!waiting(p) && !plugin.busy(p) && !plugin.devMode().isActive(p) && !plugin.watch().isWatching(p)) {
                plugin.lobby().sendToLobby(p, true);
                continue;
            }
            plugin.vip().refresh(p);
            cosmeticsBeforeStart(p);
            plugin.lobby().refreshSidebar(p);
        }
        holograms();
        refreshVisibility();
        npcVisibility();
        statCards();
    }

    // ---------------------------------------------------------------- helpers on the stands

    private void spawnNpcs() {
        npcs.values().forEach(e -> { if (e.isValid()) e.remove(); });
        npcLabels.values().forEach(m -> m.values().forEach(e -> { if (e.isValid()) e.remove(); }));
        npcs.clear();
        npcLabels.clear();
        for (Helper h : HELPERS) {
            // standing on the slab (top at Y + 0.5), facing the plaza in the south
            Location at = new Location(w(), CX + h.dx() + 0.5, Y + 0.5, CZ + h.dz() + 0.5, 0f, 0f);
            w().addPluginChunkTicket(at.getBlockX() >> 4, at.getBlockZ() >> 4, plugin);
            org.bukkit.entity.Mannequin m = w().spawn(at, org.bukkit.entity.Mannequin.class, e -> {
                e.setProfile(io.papermc.paper.datacomponent.item.ResolvableProfile.resolvableProfile()
                        .skinPatch(sp -> sp.body(net.kyori.adventure.key.Key.key("rlgmng", "entity/npc/" + h.skin()))).build());
                e.setImmovable(true);
                e.setAI(false);
                e.setSilent(true);
                e.setInvulnerable(true);
                e.setCollidable(false);
                e.setPersistent(false);
                e.setDescription(null);
                e.setVisibleByDefault(false);
                Npcs.outfit(h.skin(), e.getEquipment());
                e.getEquipment().setItemInMainHand(new org.bukkit.inventory.ItemStack(h.hand()));
            });
            npcs.put(h.kind(), m);
            if (h.kind().equals("stats") || h.kind().equals("top")) continue;
            Map<Language, TextDisplay> labels = new EnumMap<>(Language.class);
            for (Language l : Language.values()) {
                labels.put(l, w().spawn(at.clone().add(0, 2.3, 0), TextDisplay.class, x -> {
                    x.setPersistent(false);
                    x.setVisibleByDefault(false);
                    x.setBillboard(Display.Billboard.CENTER);
                    x.setShadowed(true);
                    x.setBackgroundColor(org.bukkit.Color.fromARGB(0, 0, 0, 0));
                    x.text(Text.mm(Lang.t(l, "wl.npc." + h.kind())));
                }));
            }
            npcLabels.put(h.kind(), labels);
        }
        spawnCrest();
        npcVisibility();
    }

    /** The R-in-a-shield crest above the stage frame, like the one over the hub gate. */
    private void spawnCrest() {
        if (crest != null && crest.isValid()) crest.remove();
        // yaw 180 (facing north) shows the item's front to the plaza in the south
        crest = w().spawn(new Location(w(), CX + 0.5, Y + 11.5, CZ - 21.3, 180f, 0f), org.bukkit.entity.ItemDisplay.class, d -> {
            org.bukkit.inventory.ItemStack it = new org.bukkit.inventory.ItemStack(org.bukkit.Material.PAPER);
            var meta = it.getItemMeta();
            meta.setItemModel(new NamespacedKey("rlgmng", "crest"));
            it.setItemMeta(meta);
            d.setItemStack(it);
            d.setItemDisplayTransform(org.bukkit.entity.ItemDisplay.ItemDisplayTransform.NONE);
            d.setBillboard(Display.Billboard.FIXED);
            d.setBrightness(new Display.Brightness(15, 15));
            d.setPersistent(false);
            d.setTransformation(new org.bukkit.util.Transformation(new org.joml.Vector3f(), new org.joml.AxisAngle4f(),
                    new org.joml.Vector3f(6f, 6f, 6f), new org.joml.AxisAngle4f()));
        });
    }

    private static Location card(World w, Helper h) {
        return new Location(w, CX + h.dx() + 0.5, Y + 2.9, CZ + h.dz() + 0.5);
    }

    private static Helper helper(String kind) {
        for (Helper h : HELPERS) if (h.kind().equals(kind)) return h;
        throw new IllegalArgumentException(kind);
    }

    private TextDisplay cardDisplay(Location at) {
        return w().spawn(at, TextDisplay.class, x -> {
            x.setPersistent(false);
            x.setVisibleByDefault(false);
            x.setBillboard(Display.Billboard.CENTER);
            x.setShadowed(true);
            x.setLineWidth(200);
            x.setBackgroundColor(org.bukkit.Color.fromARGB(110, 10, 10, 14));
        });
    }

    /** Every second: each waiting player's own stats card, and (every 30 s) the top 5 boards. */
    private void statCards() {
        if (!w().isChunkLoaded((CX - 5) >> 4, (CZ - 19) >> 4)) return;
        java.util.Set<UUID> keep = new java.util.HashSet<>();
        java.util.Set<TextDisplay> shownTops = new java.util.HashSet<>();
        boolean refreshTop = ++topAge >= 30;
        if (refreshTop) topAge = 0;
        for (Player p : w().getPlayers()) {
            String zone = zones.getOrDefault(p.getUniqueId(), "");
            GameStats gs = STATS.get(zone);
            if (gs == null || !inside(p.getLocation())) continue;
            Language l = Lang.of(p);
            keep.add(p.getUniqueId());
            TextDisplay mine = statCards.get(p.getUniqueId());
            if (mine == null || !mine.isValid()) {
                mine = cardDisplay(card(w(), helper("stats")));
                statCards.put(p.getUniqueId(), mine);
                p.showEntity(plugin, mine);
            }
            long[] v = gs.values().apply(plugin.data(p));
            StringBuilder sb = new StringBuilder(Lang.t(l, "wl.stats.title", gs.name()));
            for (int i = 0; i < v.length; i++) sb.append("\n").append(Lang.t(l, "wl.stats." + gs.labels()[i], Text.fmt(v[i])));
            mine.text(Text.mm(sb.toString()));
            // the shared top 5 for this game in this player's language
            String key = zone + ":" + l.name();
            TextDisplay top = topBoards.get(key);
            if (top == null || !top.isValid()) {
                top = cardDisplay(card(w(), helper("top")));
                topBoards.put(key, top);
                fillTop(top, gs, l);
            } else if (refreshTop) fillTop(top, gs, l);
            shownTops.add(top);
            p.showEntity(plugin, top);
        }
        // cards of players who left the lobby go; each player sees only the top board of their own game
        statCards.entrySet().removeIf(en -> {
            if (keep.contains(en.getKey())) return false;
            en.getValue().remove();
            return true;
        });
        for (Player p : w().getPlayers()) {
            String key = zones.getOrDefault(p.getUniqueId(), "") + ":" + Lang.of(p).name();
            for (var en : topBoards.entrySet()) if (!en.getKey().equals(key) || !keep.contains(p.getUniqueId())) p.hideEntity(plugin, en.getValue());
        }
    }

    private void fillTop(TextDisplay d, GameStats gs, Language l) {
        List<PlayerData> all = new java.util.ArrayList<>();
        for (PlayerData pd : plugin.dataStore().all().values()) if (pd.name != null && gs.rank().applyAsLong(pd) > 0) all.add(pd);
        all.sort((a, b) -> Long.compare(gs.rank().applyAsLong(b), gs.rank().applyAsLong(a)));
        StringBuilder sb = new StringBuilder(Lang.t(l, "wl.top.title", gs.name()));
        String[] medal = {"<gold>", "<#c0c0c0>", "<#cd7f32>", "<gray>", "<gray>"};
        for (int i = 0; i < 5; i++) {
            sb.append("\n").append(medal[i]).append("#").append(i + 1).append(" ");
            if (i < all.size()) sb.append("<white>").append(all.get(i).name).append(" <dark_gray>· <yellow>").append(gs.rank().applyAsLong(all.get(i)));
            else sb.append("<dark_gray>???");
        }
        d.text(Text.mm(sb.toString()));
    }

    /** Whether this player should see the helper: game helpers only for that game's queue. */
    private boolean seesHelper(Player p, String kind, String zone) {
        return switch (kind) {
            case "back" -> inside(p.getLocation());
            case "stats", "top" -> inside(p.getLocation()) && STATS.containsKey(zone);
            case "vote" -> {
                Arena a = plugin.queuedArena(p);
                yield inside(p.getLocation()) && a != null && a.mapNames().length > 1;
            }
            default -> zone.equals(kind);
        };
    }

    private void npcVisibility() {
        for (Player p : w().getPlayers()) {
            String zone = zones.getOrDefault(p.getUniqueId(), "");
            Language mine = Lang.of(p);
            for (Helper h : HELPERS) {
                boolean show = seesHelper(p, h.kind(), zone);
                org.bukkit.entity.Mannequin m = npcs.get(h.kind());
                if (m != null && m.isValid()) {
                    if (show) p.showEntity(plugin, m);
                    else p.hideEntity(plugin, m);
                }
                Map<Language, TextDisplay> labels = npcLabels.get(h.kind());
                if (labels != null) labels.forEach((l, d) -> {
                    if (!d.isValid()) return;
                    if (show && l == mine) p.showEntity(plugin, d);
                    else p.hideEntity(plugin, d);
                });
            }
        }
    }

    private void useHelper(Player p, String kind) {
        Sfx.play(p, Sfx.CLICK, 0.6f, 1.2f);
        switch (kind) {
            case "bw" -> { var g = plugin.bedwars().of(p); if (g != null) g.teamMenu(p); }
            case "ttt" -> { var g = plugin.ttt().of(p); if (g != null) g.passMenu(p); }
            case "spy" -> { var g = plugin.spy().of(p); if (g != null) g.roleMenu(p); }
            case "pl" -> { var g = plugin.pillars().of(p); if (g != null) g.modifierMenu(p); }
            case "spb" -> plugin.speedBuilders().first().styleMenu(p, false);
            case "bb" -> plugin.speedBuilders().first().styleMenu(p, true);
            case "pg" -> {
                List<String> names = new java.util.ArrayList<>();
                for (PartyGames.Micro m : PartyGames.Micro.values()) names.add(Lang.t(p, m.key()));
                Lang.msg(p, "wl.pg.list", names.size(), String.join("<gray>, <white>", names));
            }
            case "bp" -> Lang.msg(p, "wl.bp.rules");
            case "vote" -> { Arena a = plugin.queuedArena(p); if (a != null) MapVote.menu(p, a); }
            case "stats", "top" -> {} // the cards above them say it all
            case "back" -> {
                plugin.leaveQueues(p);
                plugin.lobby().sendToLobby(p, true);
            }
            default -> {}
        }
    }

    private String helperOf(org.bukkit.entity.Entity e) {
        for (var en : npcs.entrySet()) if (en.getValue().equals(e)) return en.getKey();
        return null;
    }

    @EventHandler
    public void onHelperClick(org.bukkit.event.player.PlayerInteractEntityEvent e) {
        if (e.getHand() != org.bukkit.inventory.EquipmentSlot.HAND) return;
        String kind = helperOf(e.getRightClicked());
        if (kind == null) return;
        e.setCancelled(true);
        useHelper(e.getPlayer(), kind);
    }

    @EventHandler
    public void onHelperHit(org.bukkit.event.entity.EntityDamageByEntityEvent e) {
        String kind = helperOf(e.getEntity());
        if (kind == null) return;
        e.setCancelled(true);
        if (e.getDamager() instanceof Player p) useHelper(p, kind);
    }

    /** The player's round starts in 5 seconds or less. */
    public boolean startingSoon(Player p) {
        Arena a = plugin.queuedArena(p);
        int in = a != null ? a.startsIn() : -1;
        return in >= 0 && in <= 5;
    }

    /** 5 s before the round starts the cosmetics and the wardrobe go; if the start is called off they come back. */
    private void cosmeticsBeforeStart(Player p) {
        boolean soon = startingSoon(p);
        if (soon && !plugin.cosmetics().isOff(p)) {
            plugin.cosmetics().turnOff(p);
            p.sendActionBar(Text.mm(Lang.t(p, "cos.off.start")));
        } else if (!soon && plugin.cosmetics().isOff(p)) {
            plugin.cosmetics().turnOn(p);
            plugin.lobby().giveLobbyItems(p);
        }
    }

    // ---------------------------------------------------------------- separation

    private String zone(Player p) {
        World world = p.getWorld();
        if (plugin.lobby().isLobby(world)) {
            if (!inside(p.getLocation())) return "lobby";
            return plugin.ttt().inQueue(p) ? "ttt" : plugin.bedwars().inQueue(p) ? "bw" : plugin.buildBattle().inQueue(p) ? "bb" : plugin.pillars().inQueue(p) ? "pl" : plugin.speedBuilders().inQueue(p) ? "spb" : plugin.blockParty().inQueue(p) ? "bp" : plugin.partyGames().inQueue(p) ? "pg" : plugin.spy().inQueue(p) ? "spy" : "lobby";
        }
        if (world.getName().startsWith("ttt_")) return "ttt";
        if (BwMap.isWorld(world.getName())) return "bw";
        if (world.getName().startsWith("bb_")) return "bb";
        if (eu.theredline.core.pl.Pillars.isWorld(world.getName())) return "pl";
        if (eu.theredline.core.spb.SpeedBuilders.isWorld(world.getName())) return "spb";
        if (plugin.survival().isBubble(world)) return "bubble";
        if (plugin.survival().isSurvival(world)) return "survival";
        // the casino and the parkour courses are servers of their own: their players see (and chat with) only each other
        if (plugin.casino().isCasino(world)) return "casino";
        if (plugin.parkour().isCourseWorld(world)) return "parkour";
        if (BlockParty.isWorld(world.getName())) return "bp";
        if (eu.theredline.core.dis.Disasters.isWorld(world.getName())) return "dis";
        if (PartyGames.isWorld(world.getName())) return "pg";
        if (eu.theredline.core.spy.SpyGame.isWorld(world.getName())) return "spy";
        if (plugin.duels().isWorld(world)) return plugin.duels().zone(p);
        if (plugin.afk().isJail(world)) return "afk";
        return world.getName();
    }

    /** The player's server: a minigame zone + its arena (its world; in the game lobby the queued one). */
    private String room(Player p, String zone) {
        // every factory district is a server of its own
        if (plugin.tycoon().isTycoon(p.getWorld())) return zone + "#d" + Tycoon.districtOf(p.getLocation());
        if (!GAMES.contains(zone)) return zone;
        if (plugin.lobby().isLobby(p.getWorld())) {
            Arena a = plugin.queuedArena(p);
            return a == null ? zone : zone + "#q" + a.id();
        }
        return zone + "#" + p.getWorld().getName();
    }

    private String roomOf(Player p) {
        return rooms.getOrDefault(p.getUniqueId(), "lobby");
    }

    /**
     * Where news about a player belongs (a rebirth, a jackpot, a level, a legendary fish...): the player's
     * zone - their game, the hub, survival, skyblock, the factory... with the casino on its own. Only VIP
     * news and the server's own notices go to everyone.
     */
    public String newsZone(Player p) {
        if (plugin.casino().isCasino(p.getWorld())) return "casino";
        return zone(p);
    }

    /** Everyone online on the same server as {@code origin} (themselves included; one arena of a minigame). */
    public java.util.List<Player> around(Player origin) {
        String z = newsZone(origin), r = room(origin, z);
        java.util.List<Player> out = new java.util.ArrayList<>();
        for (Player o : Bukkit.getOnlinePlayers()) if (o.equals(origin) || r.equals(room(o, newsZone(o)))) out.add(o);
        return out;
    }

    /** Everyone online in one news zone ("lobby" = the hub). */
    public java.util.List<Player> inZone(String zone) {
        java.util.List<Player> out = new java.util.ArrayList<>();
        for (Player o : Bukkit.getOnlinePlayers()) if (zone.equals(newsZone(o))) out.add(o);
        return out;
    }

    /** Players only see (and have in tab) players of the same game. */
    public void refreshVisibility() {
        var online = Bukkit.getOnlinePlayers();
        for (Player p : online) {
            String z = zone(p);
            zones.put(p.getUniqueId(), z);
            rooms.put(p.getUniqueId(), room(p, z));
        }
        // someone watching (staff) is in the room of whoever they watch, so they see that game and its players
        for (Player p : online) {
            Player t = plugin.watch().target(p);
            if (t != null && rooms.containsKey(t.getUniqueId())) rooms.put(p.getUniqueId(), rooms.get(t.getUniqueId()));
        }
        for (Player p : online) {
            String mine = rooms.get(p.getUniqueId());
            for (Player o : online) {
                if (o == p) continue;
                boolean same = mine.equals(rooms.get(o.getUniqueId())) && !plugin.duty().hiddenFrom(o, p)
                        && !eu.theredline.core.spy.SpyGame.hidden(plugin, p, o);
                if (same && !p.canSee(o)) p.showPlayer(plugin, o);
                else if (!same && p.canSee(o)) p.hidePlayer(plugin, o);
            }
        }
    }

    private void refreshSoon() {
        Bukkit.getScheduler().runTask(plugin, this::refreshVisibility);
    }

    /** Name of a player's server for the tab footer. */
    public String serverName(Player p) {
        String zone = zones.getOrDefault(p.getUniqueId(), zone(p));
        World w = p.getWorld();
        return switch (zone) {
            case "ttt" -> "Murder Mystery";
            case "bw" -> "BedWars";
            case "bb" -> "Build Battle";
            case "pl" -> "Pillars";
            case "spb" -> "Speed Builders";
            case "bp" -> "Block Party";
            case "pg" -> "Party Games";
            case "spy" -> "Find the Spy";
            case "dis" -> "Katastrofy";
            case "afk" -> "AFK";
            case "survival" -> "Survival";
            case "bubble" -> Lang.t(p, "bub.surv.plain");
            case "casino" -> "Casino";
            case "parkour" -> "Parkour";
            default -> zone.startsWith("duels") ? "Duels"
                    : plugin.skyblock().isSkyblock(w) ? "Skyblock"
                    : plugin.tycoon().isTycoon(w) ? "Redline Factory"
                    : plugin.casino().isCasino(w) ? "Casino"
                    : plugin.parkour().isCourseWorld(w) ? "Parkour"
                    : plugin.lobby().isLobby(w) && inside(p.getLocation()) ? "Game Lobby" : "Lobby";
        };
    }

    /** How many players are on the same server as {@code p}. */
    public int serverCount(Player p) {
        String mine = roomOf(p);
        int n = 0;
        for (Player o : Bukkit.getOnlinePlayers())
            if (mine.equals(roomOf(o)) && (o == p || !plugin.duty().isVanished(o))) n++;
        return n;
    }

    /** Sends a server message (join, death, advancement...) only to one server, plus the console. */
    private void toZone(String zone, Player self, Component msg) {
        if (msg == null) return;
        for (Player o : Bukkit.getOnlinePlayers()) {
            if (o.equals(self) || zone.equals(roomOf(o))) o.sendMessage(msg);
        }
        Bukkit.getConsoleSender().sendMessage(msg);
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent e) {
        // everyone joins into the lobby, so only the lobby hears about it
        Player p = e.getPlayer();
        zones.put(p.getUniqueId(), "lobby");
        rooms.put(p.getUniqueId(), "lobby");
        boolean announce = e.joinMessage() != null;
        e.joinMessage(null);
        refreshSoon();
        if (announce) announceAfterLogin(p, 0);
    }

    /** Who was announced and when: reconnecting (pack, registration, premium check) is not news. */
    private final Map<UUID, Long> announced = new java.util.concurrent.ConcurrentHashMap<>();

    /**
     * Only VIP and VIP+ are announced when they come, once, after the login (the rank is known only then),
     * and not again for a quick reconnect. Leaving is never announced.
     */
    private void announceAfterLogin(Player p, int tries) {
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (!p.isOnline()) return;
            if (!plugin.accounts().authenticated(p)) {
                if (tries < 300) announceAfterLogin(p, tries + 1);
                return;
            }
            Rank r = Rank.shown(p);
            if (r != Rank.VIP && r != Rank.VIP_PLUS) return;
            if (plugin.disguise().nicked(p) || plugin.duty().isVanished(p)) return;
            long now = System.currentTimeMillis();
            Long last = announced.put(p.getUniqueId(), now);
            if (last != null && now - last < 10 * 60_000L) return;
            for (Player o : Bukkit.getOnlinePlayers()) {
                // only those in the lobby itself hear it (not in a game, its waiting island, survival or anywhere else)
                boolean inLobby = plugin.lobby().isLobby(o.getWorld()) && !plugin.gameLobby().inside(o.getLocation()) && !plugin.busy(o)
                        && "lobby".equals(zones.getOrDefault(o.getUniqueId(), "lobby"));
                if (!inLobby) continue;
                o.sendMessage(Text.mm(Lang.t(o, "join.rank", p.getName(), r.tag, plugin.dataStore().all().size())));
            }
            plugin.discord().joined(p.getName(), r);
        }, tries == 0 ? 20L : 20L);
    }

    @EventHandler
    public void onDeath(PlayerDeathEvent e) {
        Player p = e.getPlayer();
        Component vanilla = e.deathMessage();
        e.deathMessage(null);
        // the minigames say it their own way (their worlds have death messages off)
        if (vanilla == null || Boolean.FALSE.equals(p.getWorld().getGameRuleValue(org.bukkit.GameRules.SHOW_DEATH_MESSAGES))) return;
        DeathMessages.Death d = DeathMessages.of(p);
        String zone = roomOf(p);
        for (Player o : Bukkit.getOnlinePlayers())
            if (o.equals(p) || zone.equals(roomOf(o))) o.sendMessage(DeathMessages.text(o, p, d));
        Bukkit.getConsoleSender().sendMessage(DeathMessages.text(Bukkit.getConsoleSender(), p, d));
    }

    /** No advancement announcements in chat at all. */
    @EventHandler
    public void onAdvancement(PlayerAdvancementDoneEvent e) {
        e.message(null);
    }

    @EventHandler
    public void onWorld(PlayerChangedWorldEvent e) {
        refreshSoon();
    }

    @EventHandler(ignoreCancelled = true)
    public void onTeleport(PlayerTeleportEvent e) {
        if (inside(e.getFrom()) != inside(e.getTo())) refreshSoon();
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        Player p = e.getPlayer();
        zones.remove(p.getUniqueId());
        String z = rooms.remove(p.getUniqueId());
        // nobody is told who left
        e.quitMessage(null);
    }

    /** Chat stays on the server (lobby, TTT, BedWars, survival) you are on. */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onChat(AsyncChatEvent e) {
        String z = roomOf(e.getPlayer());
        e.viewers().removeIf(a -> a instanceof Player v && !z.equals(roomOf(v)));
    }

    /** Never fall off the island. */
    @EventHandler(ignoreCancelled = true)
    public void onMove(PlayerMoveEvent e) {
        if (e.getTo().getY() < Y - 6 && inside(e.getTo())) e.setTo(spawn());
    }

    // ---------------------------------------------------------------- holograms

    private void holograms() {
        if (!w().isChunkLoaded(CX >> 4, CZ >> 4)) return;
        for (Language l : Language.values()) {
            TextDisplay d = holos.get(l);
            if (d == null || !d.isValid()) {
                d = w().spawn(new Location(w(), CX + 0.5, Y + 4.2, CZ - 4.5), TextDisplay.class, x -> {
                    x.setPersistent(false);
                    x.setVisibleByDefault(false);
                    x.setBillboard(Display.Billboard.CENTER);
                    x.setShadowed(true);
                    x.setBackgroundColor(org.bukkit.Color.fromARGB(90, 0, 0, 0));
                    x.text(Text.mm(Lang.t(l, "wl.holo")));
                });
                holos.put(l, d);
            }
        }
        for (Player p : w().getPlayers()) {
            Language mine = Lang.of(p);
            holos.forEach((l, d) -> {
                if (l == mine) p.showEntity(plugin, d);
                else p.hideEntity(plugin, d);
            });
        }
    }

    // ---------------------------------------------------------------- the island

    private void ensure() {
        World world = w();
        NamespacedKey key = new NamespacedKey(plugin, "game_lobby_version");
        Integer v = world.getPersistentDataContainer().get(key, PersistentDataType.INTEGER);
        if (v != null && v == VERSION) return;
        File f = plugin.cache("game_lobby.schematic");
        try (InputStream in = plugin.getResource("gamelobby/free.schematic")) {
            if (in == null) {
                plugin.getLogger().warning("gamelobby/free.schematic missing from the plugin jar");
                return;
            }
            Files.copy(in, f.toPath(), StandardCopyOption.REPLACE_EXISTING);
            long t = System.currentTimeMillis();
            Schematic sc = Schematic.load(f);
            // WorldEdit's offset puts the spot the builders stood on (the plaza) at the spawn
            int x0 = CX + sc.offset[0], y0 = Y + 1 + sc.offset[1], z0 = CZ + sc.offset[2];
            sc.paste(plugin, world, x0, y0, z0, false, () -> {
                world.getPersistentDataContainer().set(key, PersistentDataType.INTEGER, VERSION);
                world.save();
                plugin.getLogger().info("Built the game lobby in " + (System.currentTimeMillis() - t) / 1000 + " s");
            });
        } catch (Exception e) {
            plugin.getLogger().warning("Could not build the game lobby: " + e);
        }
    }
}
