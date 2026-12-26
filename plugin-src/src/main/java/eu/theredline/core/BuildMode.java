package eu.theredline.core;

import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.GameRules;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.WorldCreator;
import org.bukkit.WorldType;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.permissions.PermissionAttachment;

import java.io.File;
import java.io.IOException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * /buildmode (Founder, Admin, Builder): build new maps in worlds of their own - void, flat or normal
 * terrain - in creative mode with WorldEdit. WorldEdit only works while you are in build mode (the
 * permission is handed out on the way in and taken back on the way out, so it can't touch the lobby or
 * a game). A finished map is saved with the minigame it is meant for, ready to be wired into that game.
 * The maps are listed in /buildmode and in /admin - Teleport.
 */
public final class BuildMode implements Listener {
    /** What a map can be made for (its tag); "save" means no game chosen yet. */
    public static final String[] GAMES = {"bw8", "bw4", "ttt", "spy", "pl", "bb", "spb", "dis", "pg", "bp", "duels", "hub", "other"};
    private static final Material[] GAME_ICONS = {Material.RED_BED, Material.LIME_BED, Material.IRON_SWORD, Material.SPYGLASS, Material.BEDROCK,
            Material.BRICKS, Material.SEA_LANTERN, Material.TNT, Material.CAKE, Material.MUSIC_DISC_CAT, Material.DIAMOND_SWORD, Material.LODESTONE, Material.PAPER};
    private static final String PREFIX = "build_";

    /** One map: its world, name, kind of terrain, who started it, and what it is for. */
    private static final class BuildMap {
        String world, name, kind, owner, created, game, status;
    }

    private record Saved(ItemStack[] contents, ItemStack[] armor, GameMode mode, Location location, boolean flight) {}

    private final RedlineCore plugin;
    private final File file;
    private final Map<String, BuildMap> maps = new LinkedHashMap<>();
    private final Map<UUID, Saved> active = new HashMap<>();
    private final Map<UUID, PermissionAttachment> perms = new HashMap<>();

    public BuildMode(RedlineCore plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "build-maps.yml");
        load();
        Bukkit.getPluginManager().registerEvents(new WorldEditGuard(plugin, this), plugin);
    }

    public static boolean allowed(Player p) {
        return Rank.of(p) == Rank.BUILDER || Rank.level(p) >= Rank.ADMINISTRATOR;
    }

    public static boolean isBuildWorld(World w) {
        return w.getName().startsWith(PREFIX);
    }

    public boolean isActive(Player p) {
        return active.containsKey(p.getUniqueId());
    }

    /** Building now: in build mode or editing a game's map (WorldEdit, Axiom and the builder commands). */
    public boolean building(Player p) {
        return isActive(p) || plugin.mapEdits().isActive(p);
    }

    // ---------------------------------------------------------------- storage

    private void load() {
        YamlConfiguration y = YamlConfiguration.loadConfiguration(file);
        ConfigurationSection s = y.getConfigurationSection("maps");
        if (s == null) return;
        for (String k : s.getKeys(false)) {
            ConfigurationSection c = s.getConfigurationSection(k);
            BuildMap m = new BuildMap();
            m.world = k;
            m.name = c.getString("name", k);
            m.kind = c.getString("kind", "void");
            m.owner = c.getString("owner", "?");
            m.created = c.getString("created", "");
            m.game = c.getString("game");
            m.status = c.getString("status", "building");
            maps.put(k, m);
        }
    }

    private void save() {
        YamlConfiguration y = new YamlConfiguration();
        y.options().setHeader(List.of("Maps built with /buildmode. status: building | saved | ready (finished, game chosen - waiting to be wired into the game).",
                "game: bw8 BedWars 8 teams, bw4 BedWars 4 teams, ttt Murder Mystery, spy Find the Spy, pl Pillars, bb Build Battle,",
                "spb Speed Builders, dis Katastrofy, pg Party Games, bp Block Party, duels Duels, hub part of the lobby, other. The world folder is lobby/dimensions/minecraft/<world>."));
        for (BuildMap m : maps.values()) {
            String k = "maps." + m.world + ".";
            y.set(k + "name", m.name);
            y.set(k + "kind", m.kind);
            y.set(k + "owner", m.owner);
            y.set(k + "created", m.created);
            y.set(k + "game", m.game);
            y.set(k + "status", m.status);
        }
        try {
            y.save(file);
        } catch (IOException e) {
            plugin.getLogger().warning("Could not save build-maps.yml: " + e.getMessage());
        }
    }

    // ---------------------------------------------------------------- worlds

    /** Loads (or the first time creates) a map's world. */
    private World world(BuildMap m) {
        World w = Bukkit.getWorld(m.world);
        if (w != null) return w;
        WorldCreator c = new WorldCreator(m.world);
        switch (m.kind) {
            case "void" -> c.generator(new eu.theredline.core.ttt.VoidGenerator()).generateStructures(false);
            case "flat" -> c.type(WorldType.FLAT).generateStructures(false);
            default -> c.type(WorldType.NORMAL);
        }
        w = c.createWorld();
        if (w == null) return null;
        w.setGameRule(GameRules.ADVANCE_TIME, false);
        w.setGameRule(GameRules.ADVANCE_WEATHER, false);
        w.setGameRule(GameRules.SPAWN_MOBS, false);
        w.setGameRule(GameRules.SPAWN_MONSTERS, false);
        w.setGameRule(GameRules.SPAWN_PHANTOMS, false);
        w.setGameRule(GameRules.SPAWN_PATROLS, false);
        w.setGameRule(GameRules.SPAWN_WANDERING_TRADERS, false);
        w.setGameRule(GameRules.FIRE_SPREAD_RADIUS_AROUND_PLAYER, 0);
        w.setGameRule(GameRules.RANDOM_TICK_SPEED, 0);
        w.setTime(6000);
        w.setStorm(false);
        if (Worlds.needsBuild(plugin, w, "build_init", 1) && m.kind.equals("void")) {
            // something to stand on in the void
            w.getBlockAt(0, 64, 0).setType(Material.STONE);
            w.setSpawnLocation(0, 65, 0);
        }
        return w;
    }

    private Location spawnOf(World w) {
        Location s = w.getSpawnLocation();
        if (s.getBlockY() < w.getMinHeight() + 2) s = new Location(w, 0.5, 65, 0.5);
        if (s.getBlock().getType().isSolid()) s = w.getHighestBlockAt(s).getLocation().add(0.5, 1, 0.5);
        return s;
    }

    // ---------------------------------------------------------------- in and out

    /** Into a map: your things are put aside, creative and WorldEdit until you leave. */
    public void enter(Player p, BuildMap m) {
        World w = world(m);
        if (w == null) {
            Lang.msg(p, "world.loadfail");
            return;
        }
        if (!active.containsKey(p.getUniqueId())) {
            if (plugin.devMode().isActive(p)) plugin.devMode().end(p);
            if (plugin.duty().isOnDuty(p)) plugin.duty().end(p, false);
            plugin.leaveQueues(p);
            plugin.cosmetics().stopMorph(p);
            active.put(p.getUniqueId(), new Saved(p.getInventory().getContents().clone(), p.getInventory().getArmorContents().clone(),
                    p.getGameMode(), p.getLocation(), p.getAllowFlight()));
        }
        p.teleport(spawnOf(w));
        p.getInventory().clear();
        p.setGameMode(GameMode.CREATIVE);
        p.setAllowFlight(true);
        giveTools(p);
        grantWorldEdit(p);
        Lang.msg(p, "build.entered", m.name, Lang.t(p, "build.kind." + m.kind));
        p.playSound(p.getLocation(), Sound.BLOCK_BEACON_ACTIVATE, 0.6f, 1.4f);
    }

    /** The build tools (again with /tools). */
    public boolean giveTools(Player p) {
        if (!isActive(p)) return false;
        p.getInventory().setItem(0, new ItemStack(Material.DEBUG_STICK));
        p.getInventory().setItem(8, Items.tag(Items.make(Material.NETHER_STAR, Lang.t(p, "build.item"), Lang.lines(p, "build.item.lore")), "build_menu"));
        return true;
    }

    void grantWorldEdit(Player p) {
        if (perms.containsKey(p.getUniqueId())) return;
        PermissionAttachment a = p.addAttachment(plugin);
        WorldEditGuard.permissions(p, a);
        perms.put(p.getUniqueId(), a);
        p.updateCommands();
    }

    /** Whether WorldEdit is handed out to this player now (build mode or a map being edited). */
    boolean hasWorldEdit(Player p) {
        return perms.containsKey(p.getUniqueId());
    }

    void revokeWorldEdit(Player p) {
        PermissionAttachment a = perms.remove(p.getUniqueId());
        if (a == null) return;
        try {
            p.removeAttachment(a);
        } catch (IllegalArgumentException ignored) {
        }
        p.updateCommands();
    }

    /** Out of build mode: back where you came from, with your own things. */
    public void leave(Player p) {
        Saved s = active.remove(p.getUniqueId());
        revokeWorldEdit(p);
        if (s == null) return;
        if (s.location().getWorld() != null && !isBuildWorld(s.location().getWorld())) p.teleport(s.location());
        else plugin.lobby().sendToLobby(p, true);
        restore(p, s);
        Lang.msg(p, "build.left");
    }

    private void restore(Player p, Saved s) {
        p.getInventory().clear();
        p.getInventory().setContents(s.contents());
        p.getInventory().setArmorContents(s.armor());
        p.setGameMode(s.mode());
        p.setAllowFlight(s.flight());
        p.setFlying(false);
    }

    /** Left the build world some other way (/lobby, a teleport): build mode ends there. */
    @EventHandler
    public void onWorld(PlayerChangedWorldEvent e) {
        Player p = e.getPlayer();
        if (!isBuildWorld(e.getFrom()) || isBuildWorld(p.getWorld())) return;
        Saved s = active.remove(p.getUniqueId());
        revokeWorldEdit(p);
        if (s != null) {
            restore(p, s);
            if (plugin.lobby().isLobby(p.getWorld())) plugin.lobby().giveLobbyItems(p);
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        Player p = e.getPlayer();
        Saved s = active.remove(p.getUniqueId());
        revokeWorldEdit(p);
        if (s != null) restore(p, s);
    }

    /** Someone who logs back in inside a build world (server restart) goes to the lobby unless they may build. */
    @EventHandler(priority = EventPriority.MONITOR)
    public void onJoin(PlayerJoinEvent e) {
        Player p = e.getPlayer();
        if (!isBuildWorld(p.getWorld())) return;
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (!p.isOnline()) return;
            BuildMap m = maps.get(p.getWorld().getName());
            if (allowed(p) && m != null) {
                active.put(p.getUniqueId(), new Saved(new ItemStack[0], new ItemStack[4], GameMode.ADVENTURE, plugin.lobby().spawn(), false));
                enter(p, m);
            } else plugin.lobby().sendToLobby(p, true);
        });
    }

    public void endAll() {
        for (Player p : Bukkit.getOnlinePlayers()) if (isActive(p)) leave(p);
    }

    // ---------------------------------------------------------------- menus

    public void command(Player p) {
        if (!allowed(p)) {
            Lang.msg(p, "cmd.noperm");
            return;
        }
        BuildMap here = maps.get(p.getWorld().getName());
        if (here != null && isActive(p)) mapMenu(p, here);
        else menu(p);
    }

    /** All maps (click to go there) and a new one. */
    public void menu(Player p) {
        Menu m = Menu.paint(p, PackArt.Theme.ADMIN, 6, Lang.t(p, "build.title"));
        int slot = 0;
        for (BuildMap b : maps.values()) {
            if (slot >= 45) break;
            Material icon = b.game != null ? GAME_ICONS[Math.max(0, java.util.Arrays.asList(GAMES).indexOf(b.game))]
                    : b.kind.equals("void") ? Material.GLASS : b.kind.equals("flat") ? Material.GRASS_BLOCK : Material.OAK_SAPLING;
            ItemStack it = Items.make(icon, "<white><bold>" + b.name, Lang.lines(p, "build.map.lore", Lang.t(p, "build.kind." + b.kind),
                    Lang.t(p, "build.status." + b.status), b.game == null ? "-" : Lang.t(p, "build.game." + b.game), b.owner, b.created));
            if ("ready".equals(b.status)) Items.glow(it);
            it.editMeta(meta -> {
                List<net.kyori.adventure.text.Component> lore = new java.util.ArrayList<>(meta.lore() == null ? List.of() : meta.lore());
                lore.add(Text.mm("<!italic>" + Lang.t(p, "build.delete.hint")));
                meta.lore(lore);
            });
            m.set(slot++, it, e -> {
                if (e.isRightClick()) confirmDelete(p, b);
                else enter(p, b);
            });
        }
        m.set(49, Items.glow(Items.make(Material.LIME_DYE, Lang.t(p, "build.new"), Lang.lines(p, "build.new.lore"))), e -> newMap(p));
        if (isActive(p)) m.set(53, Items.make(Material.OAK_DOOR, Lang.t(p, "build.leave")), e -> { p.closeInventory(); leave(p); });
        m.fill(Material.GRAY_STAINED_GLASS_PANE);
        p.openInventory(m.getInventory());
    }

    /** Name, then the terrain. */
    private void newMap(Player p) {
        plugin.chat().ask(p, "build.ask.name", name -> Bukkit.getScheduler().runTask(plugin, () -> {
            String clean = name.trim();
            if (clean.isEmpty() || clean.length() > 32) {
                Lang.msg(p, "build.badname");
                return;
            }
            Menu m = Menu.paint(p, PackArt.Theme.ADMIN, 3, Lang.t(p, "build.kind.title"));
            String[] kinds = {"void", "flat", "normal"};
            Material[] icons = {Material.GLASS, Material.GRASS_BLOCK, Material.OAK_SAPLING};
            for (int i = 0; i < kinds.length; i++) {
                String kind = kinds[i];
                m.set(11 + i * 2, Items.make(icons[i], "<white><bold>" + Lang.t(p, "build.kind." + kind), Lang.lines(p, "build.kind." + kind + ".lore")),
                        e -> create(p, clean, kind));
            }
            m.fill(Material.GRAY_STAINED_GLASS_PANE);
            p.openInventory(m.getInventory());
        }));
    }

    private void create(Player p, String name, String kind) {
        String slug = java.text.Normalizer.normalize(name.toLowerCase(), java.text.Normalizer.Form.NFD).replaceAll("\\p{M}", "").replaceAll("[^a-z0-9]+", "_")
                .replaceAll("^_+|_+$", "");
        if (slug.isEmpty()) slug = "map";
        String world = PREFIX + slug;
        for (int n = 2; maps.containsKey(world) || Bukkit.getWorld(world) != null; n++) world = PREFIX + slug + "_" + n;
        BuildMap b = new BuildMap();
        b.world = world;
        b.name = name;
        b.kind = kind;
        b.owner = p.getName();
        b.created = LocalDate.now().toString();
        b.status = "building";
        maps.put(world, b);
        save();
        p.closeInventory();
        Lang.msg(p, "build.creating", name);
        enter(p, b);
        plugin.punishments().staff("build.staff.new", l -> new Object[]{p.getName(), name, Lang.t(l, "build.kind." + kind)});
    }

    /** Inside a map: save, finish for a minigame, spawn point, other maps, leave. */
    public void mapMenu(Player p, BuildMap b) {
        Menu m = Menu.paint(p, PackArt.Theme.ADMIN, 3, Lang.t(p, "build.title") + " <dark_gray>- " + b.name);
        m.set(10, Items.make(Material.WRITABLE_BOOK, Lang.t(p, "build.save"), Lang.lines(p, "build.save.lore")), e -> {
            p.getWorld().save();
            if (!"ready".equals(b.status)) b.status = "saved";
            save();
            p.closeInventory();
            Lang.msg(p, "build.saved", b.name);
            Sfx.play(p, Sfx.ACHIEVEMENT, 0.7f, 1.4f);
        });
        m.set(12, Items.glow(Items.make(Material.NETHER_STAR, Lang.t(p, "build.finish"), Lang.lines(p, "build.finish.lore"))), e -> gameMenu(p, b));
        m.set(14, Items.make(Material.RED_BED, Lang.t(p, "build.setspawn"), Lang.lines(p, "build.setspawn.lore")), e -> {
            Location l = p.getLocation();
            p.getWorld().setSpawnLocation(l);
            p.closeInventory();
            Lang.msg(p, "build.spawnset");
        });
        m.set(16, Items.make(Material.MAP, Lang.t(p, "build.others"), Lang.lines(p, "build.others.lore")), e -> menu(p));
        m.set(22, Items.make(Material.OAK_DOOR, Lang.t(p, "build.leave")), e -> { p.closeInventory(); leave(p); });
        m.set(24, Items.make(Material.BARRIER, Lang.t(p, "build.delete"), Lang.lines(p, "build.delete.lore")), e -> confirmDelete(p, b));
        m.fill(Material.GRAY_STAINED_GLASS_PANE);
        p.openInventory(m.getInventory());
    }

    /** Whoever made the map, or an admin. */
    private static boolean mayDelete(Player p, BuildMap b) {
        return p.getName().equals(b.owner) || Rank.level(p) >= Rank.ADMINISTRATOR;
    }

    private void confirmDelete(Player p, BuildMap b) {
        if (!mayDelete(p, b)) {
            Lang.msg(p, "build.delete.denied");
            Sfx.play(p, Sfx.ERROR);
            return;
        }
        Menu m = Menu.paint(p, PackArt.Theme.ADMIN, 3, Lang.t(p, "build.delete.title", b.name));
        m.set(11, Items.make(Material.LIME_DYE, Lang.t(p, "build.delete.no")), e -> menu(p));
        m.set(15, Items.glow(Items.make(Material.TNT, Lang.t(p, "build.delete.yes"), Lang.lines(p, "build.delete.warn", b.name))), e -> {
            p.closeInventory();
            delete(p, b);
        });
        m.fill(Material.GRAY_STAINED_GLASS_PANE);
        p.openInventory(m.getInventory());
    }

    /** Everyone out, the world unloaded and its folder gone. */
    private void delete(Player by, BuildMap b) {
        World w = world(b);
        java.io.File folder = w.getWorldFolder();
        for (Player o : new java.util.ArrayList<>(w.getPlayers())) {
            if (isActive(o)) leave(o);
            else plugin.lobby().sendToLobby(o, true);
        }
        // a tick later: the teleports have to be through before the world can go
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (!Bukkit.unloadWorld(w, false)) {
                Lang.msg(by, "build.delete.failed", b.name);
                return;
            }
            maps.remove(b.world);
            save();
            Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
                try (var paths = java.nio.file.Files.walk(folder.toPath())) {
                    paths.sorted(java.util.Comparator.reverseOrder()).forEach(path -> path.toFile().delete());
                } catch (IOException ex) {
                    plugin.getLogger().warning("Could not delete the map folder " + folder + ": " + ex.getMessage());
                }
            });
            Lang.msg(by, "build.delete.done", b.name);
            plugin.getLogger().info(by.getName() + " deleted the build map " + b.name + " (" + b.world + ")");
            plugin.discord().staffLog("build.deleted", by.getName() + " smazal stavební mapu " + b.name);
        }, 5L);
    }

    /** Finished: which minigame is this map for? Saved with that tag, to be wired into the game. */
    private void gameMenu(Player p, BuildMap b) {
        Menu m = Menu.paint(p, PackArt.Theme.ADMIN, 3, Lang.t(p, "build.game.title"));
        int[] slots = {10, 11, 12, 13, 14, 15, 16, 19, 20, 21, 22, 23, 24};
        for (int i = 0; i < GAMES.length; i++) {
            String g = GAMES[i];
            ItemStack it = Items.make(GAME_ICONS[i], "<white><bold>" + Lang.t(p, "build.game." + g), Lang.lines(p, "build.game.pick"));
            if (g.equals(b.game)) Items.glow(it);
            m.set(slots[i], it, e -> {
                b.game = g;
                b.status = "ready";
                p.getWorld().save();
                save();
                p.closeInventory();
                Lang.msg(p, "build.ready", b.name, Lang.t(p, "build.game." + g));
                Sfx.play(p, Sfx.ACHIEVEMENT, 1f, 1f);
                plugin.punishments().staff("build.staff.ready", l -> new Object[]{p.getName(), b.name, Lang.t(l, "build.game." + g)});
            });
        }
        m.set(26, Items.make(Material.ARROW, Lang.t(p, "word.back")), e -> mapMenu(p, b));
        m.fill(Material.GRAY_STAINED_GLASS_PANE);
        p.openInventory(m.getInventory());
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onUse(PlayerInteractEvent e) {
        Player p = e.getPlayer();
        if (!isActive(p) || !"build_menu".equals(Items.tag(e.getItem())) || !e.getAction().isRightClick()) return;
        e.setCancelled(true);
        BuildMap b = maps.get(p.getWorld().getName());
        if (b != null) mapMenu(p, b);
        else menu(p);
    }

    /** For /admin - Teleport: the maps as a list of names and where to go. */
    public List<Object[]> list() {
        List<Object[]> out = new ArrayList<>();
        for (BuildMap b : maps.values()) out.add(new Object[]{b.name, b.world, b.game, b.status});
        return out;
    }

    public void enterByWorld(Player p, String world) {
        BuildMap b = maps.get(world);
        if (b != null) enter(p, b);
    }
}
