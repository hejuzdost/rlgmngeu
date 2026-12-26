package eu.theredline.core;

import eu.theredline.core.bw.BwLayout;
import eu.theredline.core.bw.BwTeam;
import org.bukkit.Bukkit;
import org.bukkit.Chunk;
import org.bukkit.Color;
import org.bukkit.GameMode;
import org.bukkit.GameRules;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.WorldCreator;
import org.bukkit.block.Block;
import org.bukkit.block.BlockState;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Display;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.ItemStack;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Editing the minigame maps (/admin - Minigame editing): pick a game and a map and you are taken to a
 * copy of it (world edit_&lt;map&gt;) in creative with WorldEdit. Saving makes the copy the map's master
 * (plugins/RedlineCore/map-masters/&lt;map&gt;), which every server of that game is restored from when its
 * world loads - so the change reaches all copies (_2, _3 ...) after the next restart, and a crash or a
 * rebuild can't undo it. The game data is edited here too and kept in map-edits.yml: the game's own
 * chests (with their tier) and the BedWars beds, shops, upgrades, spawns and generators.
 */
public final class MapEdits implements Listener {
    /** One map that can be edited: the game's tag, its name, its (first server's) world and icon. */
    public record Entry(String game, String name, String world, Material icon) {}

    public static final String[] GAMES = {"bw", "ttt", "spy", "pl", "bb", "spb", "duels", "bp", "pg", "dis"};
    public static final Material[] GAME_ICONS = {Material.RED_BED, Material.IRON_SWORD, Material.SPYGLASS, Material.BEDROCK,
            Material.BRICKS, Material.SEA_LANTERN, Material.DIAMOND_SWORD, Material.MUSIC_DISC_CAT, Material.CAKE, Material.TNT};
    private static final String PREFIX = "edit_";
    /** An empty edit world stays loaded this long (so you can come back), then it is thrown away. */
    private static final long KEEP_EMPTY_MS = 10 * 60_000L;

    private record Saved(ItemStack[] contents, ItemStack[] armor, GameMode mode, Location location, boolean flight) {}

    /** An open edit world with what is being edited in it. */
    private static final class Session {
        final Entry entry;
        final World world;
        /** BedWars, per team: bed head, bed foot, spawn, generator, shop, upgrades. */
        final List<int[][]> teams = new ArrayList<>();
        final List<int[]> diamonds = new ArrayList<>(), emeralds = new ArrayList<>();
        /** Murder Mystery: where players start and where gold appears (none = the game picks by itself). */
        final List<int[]> mmSpawns = new ArrayList<>(), mmGold = new ArrayList<>();
        final List<TextDisplay> markers = new ArrayList<>();
        long emptySince;

        Session(Entry entry, World world) {
            this.entry = entry;
            this.world = world;
        }
    }

    private final RedlineCore plugin;
    private final File file;
    private YamlConfiguration data;
    private final Map<UUID, Saved> active = new HashMap<>();
    private final Map<String, Session> sessions = new HashMap<>();

    public MapEdits(RedlineCore plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "map-edits.yml");
        this.data = YamlConfiguration.loadConfiguration(file);
        // edit worlds left over from the last run (never loaded at startup)
        File[] old = dimensions().listFiles((d, n) -> n.startsWith(PREFIX));
        if (old != null) for (File f : old) deleteDir(f);
        // worlds of things taken off the server (the casino): put aside once, before anything loads them
        for (String gone : REMOVED_WORLDS) {
            File dir = folder(gone);
            if (!dir.isDirectory()) continue;
            File to = new File(plugin.getDataFolder(), "removed-worlds/" + gone + "-" + java.time.LocalDate.now());
            to.getParentFile().mkdirs();
            if (dir.renameTo(to)) plugin.getLogger().info("The world " + gone + " is gone from the server (kept in " + to.getPath() + ")");
            else plugin.getLogger().warning("Could not put the removed world " + gone + " aside");
        }
    }

    /** Worlds of parts the server no longer has; their folders are moved aside on the next start. */
    private static final String[] REMOVED_WORLDS = {"casino"};

    public void start() {
        Bukkit.getScheduler().runTaskTimer(plugin, this::sweep, 20L * 60, 20L * 60);
        Bukkit.getScheduler().runTaskTimer(plugin, this::disBorders, 40L, 30L);
    }

    public static boolean isEditWorld(World w) {
        return w != null && w.getName().startsWith(PREFIX);
    }

    public boolean isActive(Player p) {
        return active.containsKey(p.getUniqueId());
    }

    // ---------------------------------------------------------------- files

    /** The main level's folder (level-name in server.properties). */
    private static File levelFolder() {
        java.util.Properties p = new java.util.Properties();
        try (InputStream in = new FileInputStream("server.properties")) {
            p.load(in);
        } catch (IOException ignored) {
        }
        return new File(Bukkit.getWorldContainer(), p.getProperty("level-name", "world"));
    }

    private static File dimensions() {
        return new File(levelFolder(), "dimensions/minecraft");
    }

    private static File folder(String world) {
        return new File(dimensions(), world);
    }

    private static File master(String world) {
        return new File(RedlineCore.get().getDataFolder(), "map-masters/" + world);
    }

    private static boolean hasMaster(String world) {
        return new File(master(world), "region").isDirectory();
    }

    /**
     * Whether a game world (any server of it, e.g. pillars_void_2) comes from a map saved in the editor. A game must
     * then not build its map again from code: the copy leaves out the world's own data file, so a game's "already
     * built" mark is gone after a restore and it would put its original map back over the edits.
     */
    public static boolean edited(String world) {
        return hasMaster(world) || hasMaster(world.replaceFirst("_\\d+$", ""));
    }

    /** Never copied: the world's own id (two worlds with one id don't load) and its settings file. */
    private static boolean skip(File f) {
        String n = f.getName();
        return n.equals("metadata.dat") || n.equals("session.lock") || n.equals("paper-world.yml") || n.equals("uid.dat");
    }

    private static void copyDir(File from, File to) throws IOException {
        File[] kids = from.listFiles();
        if (kids == null) return;
        to.mkdirs();
        for (File k : kids) {
            if (skip(k)) continue;
            File t = new File(to, k.getName());
            if (k.isDirectory()) copyDir(k, t);
            else Files.copy(k.toPath(), t.toPath(), StandardCopyOption.REPLACE_EXISTING);
        }
    }

    private static void deleteDir(File f) {
        File[] kids = f.listFiles();
        if (kids != null) for (File k : kids) deleteDir(k);
        f.delete();
    }

    /**
     * Called with a game world's name right before it loads: a map with a saved master is copied over
     * the world first (every server of the game, e.g. bw_lagoon_3 from bw_lagoon). Returns the name.
     */
    public static String restore(String name) {
        if (Bukkit.getWorld(name) != null) return name;
        String base = hasMaster(name) ? name : name.replaceFirst("_\\d+$", "");
        if (!hasMaster(base)) return name;
        File dir = folder(name);
        try {
            for (String sub : new String[]{"region", "entities", "poi"}) deleteDir(new File(dir, sub));
            copyDir(master(base), dir);
        } catch (IOException e) {
            RedlineCore.get().getLogger().warning("Could not restore the edited map " + base + " into " + name + ": " + e);
        }
        return name;
    }

    // ---------------------------------------------------------------- the maps

    public List<Entry> maps(String game) {
        List<Entry> l = new ArrayList<>();
        switch (game) {
            case "bw" -> {
                if (plugin.bedwars() != null && !plugin.bedwars().all().isEmpty())
                    for (BwLayout m : plugin.bedwars().first().maps()) l.add(new Entry(game, m.name, m.world.getName(), m.icon));
            }
            case "ttt" -> {
                for (eu.theredline.core.ttt.MmMap.Def d : eu.theredline.core.ttt.MmMap.ALL) l.add(new Entry(game, d.name(), "ttt_" + d.key(), d.icon()));
            }
            case "pl" -> {
                eu.theredline.core.pl.Pillars.Theme[] themes = eu.theredline.core.pl.Pillars.Theme.values();
                Material[] icons = plugin.pillars() != null && !plugin.pillars().all().isEmpty() ? plugin.pillars().first().mapIcons() : new Material[0];
                for (int i = 0; i < themes.length; i++)
                    l.add(new Entry(game, themes[i].name, themes[i].world, i < icons.length ? icons[i] : Material.BEDROCK));
            }
            case "spy" -> {
                for (eu.theredline.core.spy.SpyMap.Def d : eu.theredline.core.spy.SpyMap.ALL) l.add(new Entry(game, d.name(), "spy_" + d.key(), d.icon()));
            }
            case "pg" -> l.add(new Entry(game, "Party Games", PartyGames.WORLD, Material.CAKE));
            case "bb" -> l.add(new Entry(game, eu.theredline.core.bb.BbMap.NAME, eu.theredline.core.bb.BbMap.WORLD, Material.BRICKS));
            case "spb" -> l.add(new Entry(game, "Speed Builders", "spb_isles", Material.SEA_LANTERN));
            case "duels" -> l.add(new Entry(game, "Duels", Duels.WORLD, Material.DIAMOND_SWORD));
            case "bp" -> {
                for (BlockParty.Theme t : BlockParty.Theme.values()) l.add(new Entry(game, t.name, t.world, t.icon));
            }
            case "dis" -> {
                if (plugin.disasters() == null || plugin.disasters().all().isEmpty()) break;
                for (String[] d : plugin.disasters().first().editable()) {
                    boolean lobby = d[0].equals("lobby");
                    l.add(new Entry(game, d[1], lobby ? "dislobby" : "dismap" + d[0], lobby ? Material.BEACON : Character.isDigit(d[0].charAt(0)) ? Material.GRASS_BLOCK : Material.FILLED_MAP));
                }
            }
            default -> {}
        }
        return l;
    }

    /** Katastrofy: which lobby or map an entry stands for. */
    private static String disId(Entry e) {
        return e.world().equals("dislobby") ? "lobby" : e.world().substring(6);
    }

    /** The edge of what gets saved, shown to whoever is building a Katastrofy map or lobby. */
    private void disBorders() {
        for (Session s : sessions.values()) {
            if (!s.entry.game().equals("dis")) continue;
            boolean lobby = disId(s.entry).equals("lobby");
            int r = lobby ? 32 : 42, cz = lobby ? 86 : 0;
            for (Player p : s.world.getPlayers()) {
                Location l = p.getLocation();
                for (int a = -r; a <= r; a += 2) for (int[] c : new int[][]{{a, cz - r}, {a, cz + r}, {-r, cz + a}, {r, cz + a}}) {
                    if (Math.hypot(c[0] - l.getX(), c[1] - l.getZ()) > 32) continue;
                    for (int up = -2; up <= 2; up += 2) p.spawnParticle(org.bukkit.Particle.DUST, c[0] + 0.5, l.getY() + up, c[1] + 0.5, 1, 0, 0, 0, 0, new org.bukkit.Particle.DustOptions(Color.RED, 1.2f));
                }
            }
        }
    }

    /** Katastrofy: a new map, by name. */
    private void newDisMap(Player p, Runnable back) {
        p.closeInventory();
        plugin.chat().ask(p, "build.ask.name", name -> Bukkit.getScheduler().runTask(plugin, () -> {
            String clean = name.trim();
            if (clean.isEmpty() || clean.length() > 32) {
                Lang.msg(p, "build.badname");
                return;
            }
            String id = plugin.disasters().first().newMap(clean, p.getName());
            enter(p, new Entry("dis", clean, "dismap" + id, Material.FILLED_MAP));
        }));
    }

    private void confirmDisDelete(Player p, Entry e, Runnable back) {
        Menu m = Menu.paint(p, PackArt.Theme.ADMIN, 3, Lang.t(p, "build.delete.title", e.name()));
        m.set(11, Items.make(Material.LIME_DYE, Lang.t(p, "build.delete.no")), ev -> menu(p, "dis", back));
        m.set(15, Items.glow(Items.make(Material.TNT, Lang.t(p, "build.delete.yes"), Lang.lines(p, "build.delete.warn", e.name()))), ev -> {
            Session s = sessions.get(PREFIX + e.world());
            if (s != null) close(s);
            deleteDir(master(e.world()));
            plugin.disasters().first().deleteMap(disId(e));
            plugin.punishments().staff("medit.staff.reset", l -> new Object[]{p.getName(), e.name()});
            menu(p, "dis", back);
        });
        m.fill(Material.GRAY_STAINED_GLASS_PANE);
        p.openInventory(m.getInventory());
    }

    /** A round (or its countdown, with the cages up) is using this world. */
    private boolean busy(World w) {
        List<Games<? extends Arena>> all = new ArrayList<>();
        all.add(plugin.ttt());
        all.add(plugin.bedwars());
        all.add(plugin.buildBattle());
        all.add(plugin.pillars());
        all.add(plugin.speedBuilders());
        all.add(plugin.blockParty());
        all.add(plugin.spy());
        all.add(plugin.partyGames());
        for (Games<? extends Arena> g : all) {
            if (g == null) continue;
            for (Arena a : g.all()) if (w.equals(a.world()) && (!a.open() || a.startsIn() >= 0)) return true;
        }
        return false;
    }

    /** How many maps of a game have been saved in the editor. */
    private int editedCount(String game) {
        int n = 0;
        for (Entry e : maps(game)) if (data.getString(e.world() + ".edited") != null || hasMaster(e.world())) n++;
        return n;
    }

    /**
     * The editor's front page (/admin - Minigame editing): every minigame with how many maps it has, how many are
     * edited and what can be changed in it; below, the game settings that are not about one map.
     */
    public void gamesMenu(Player p, Runnable back) {
        Menu m = Menu.paint(p, PackArt.Theme.ADMIN, 5, Lang.t(p, "admin.edit.name"));
        m.set(4, Items.make(Material.KNOWLEDGE_BOOK, Lang.t(p, "medit.hub.info"), Lang.lines(p, "medit.hub.info.lore")), ev -> {});
        int[] slots = {10, 11, 12, 13, 14, 15, 16, 21, 22, 23};
        for (int i = 0; i < GAMES.length && i < slots.length; i++) {
            String g = GAMES[i];
            int count = maps(g).size(), edited = editedCount(g);
            ItemStack it = Items.make(GAME_ICONS[i], "<white><bold>" + Lang.t(p, "medit.game." + g),
                    Lang.lines(p, "medit.game.card", count, edited, Lang.t(p, "medit.what." + g)));
            if (edited > 0) Items.glow(it);
            m.set(slots[i], it, ev -> {
                Sfx.play(p, Sfx.CLICK, 0.7f, 1.3f);
                menu(p, g, () -> gamesMenu(p, back));
            });
        }
        m.set(29, Items.make(Material.SEA_LANTERN, "<aqua><bold>Speed Builders <gray>- " + Lang.t(p, "medit.spb.builds"),
                Lang.lines(p, "admin.edit.spb.lore", plugin.speedBuilds().all().size())), ev -> {
            p.closeInventory();
            plugin.speedBuilders().first().openEditor(p);
        });
        m.set(33, Items.make(Material.DIAMOND_SWORD, "<red><bold>Duels <gray>- " + Lang.t(p, "duels.ed.short"), Lang.lines(p, "admin.edit.duels.lore")),
                ev -> plugin.duels().editMenu(p, () -> gamesMenu(p, back)));
        m.set(40, Items.make(Material.ARROW, Lang.t(p, "word.back")), ev -> back.run());
        m.fill(Material.BLACK_STAINED_GLASS_PANE);
        p.openInventory(m.getInventory());
    }

    /** The maps of one game: click to edit. */
    public void menu(Player p, String game, Runnable back) {
        List<Entry> list = maps(game);
        int rows = Math.min(6, Math.max(game.equals("dis") ? 4 : 3, (list.size() + 8) / 9 + 2));
        Menu m = Menu.paint(p, PackArt.Theme.ADMIN, rows, Lang.t(p, "medit.maps.title", Lang.t(p, "medit.game." + game)));
        m.set(4, Items.make(Material.KNOWLEDGE_BOOK, "<gold><bold>" + Lang.t(p, "medit.game." + game),
                Lang.lines(p, "medit.maps.info", Lang.t(p, "medit.what." + game))), ev -> {});
        int slot = 10;
        for (Entry e : list) {
            if (slot >= rows * 9 - 9) break;
            String edited = data.getString(e.world() + ".edited");
            List<String> editors = new ArrayList<>();
            World ew = Bukkit.getWorld(PREFIX + e.world());
            if (ew != null) for (Player o : ew.getPlayers()) editors.add(o.getName());
            ItemStack it = Items.make(e.icon(), "<white><bold>" + e.name(), Lang.lines(p, "medit.map.lore", e.world(),
                    edited == null ? Lang.t(p, "medit.map.original") : edited, editors.isEmpty() ? "-" : String.join(", ", editors)));
            if (edited != null) Items.glow(it);
            boolean deletable = e.game().equals("dis") && plugin.disasters().first().isCustom(disId(e));
            if (deletable) {
                var meta = it.getItemMeta();
                List<net.kyori.adventure.text.Component> lore = new ArrayList<>(meta.lore() == null ? List.of() : meta.lore());
                lore.add(Text.mm(Lang.t(p, "medit.dis.delete")));
                meta.lore(lore);
                it.setItemMeta(meta);
            }
            m.set(slot, it, ev -> {
                if (deletable && ev.isRightClick()) {
                    confirmDisDelete(p, e, back);
                    return;
                }
                p.closeInventory();
                enter(p, e);
            });
            slot++;
            if (slot % 9 == 8) slot += 2;
        }
        m.set(rows * 9 - 5, Items.make(Material.ARROW, Lang.t(p, "word.back")), ev -> back.run());
        if (game.equals("dis")) m.set(rows * 9 - 3, Items.glow(Items.make(Material.EMERALD, Lang.t(p, "medit.dis.new"), Lang.lines(p, "medit.dis.new.lore"))), ev -> newDisMap(p, back));
        m.fill(Material.BLACK_STAINED_GLASS_PANE);
        p.openInventory(m.getInventory());
    }

    // ---------------------------------------------------------------- in and out

    /** Into the map's edit copy (made now if nobody is editing it). */
    public void enter(Player p, Entry e) {
        if (plugin.busy(p) && !isEditWorld(p.getWorld())) {
            Lang.msg(p, "medit.busy.you");
            return;
        }
        Session s = sessions.get(PREFIX + e.world());
        if (s == null) {
            s = open(p, e);
            if (s == null) return;
        }
        if (!active.containsKey(p.getUniqueId())) {
            if (plugin.buildMode().isActive(p)) plugin.buildMode().leave(p);
            if (plugin.devMode().isActive(p)) plugin.devMode().end(p);
            if (plugin.duty().isOnDuty(p)) plugin.duty().end(p, false);
            plugin.leaveQueues(p);
            plugin.cosmetics().stopMorph(p);
            active.put(p.getUniqueId(), new Saved(p.getInventory().getContents().clone(), p.getInventory().getArmorContents().clone(),
                    p.getGameMode(), p.getLocation(), p.getAllowFlight()));
        }
        Location spawn = s.world.getSpawnLocation();
        if (spawn.getBlockY() < s.world.getMinHeight() + 2) spawn = new Location(s.world, 0.5, 80, 0.5);
        p.teleport(spawn.add(0, 2, 0));
        p.getInventory().clear();
        p.setGameMode(GameMode.CREATIVE);
        p.setAllowFlight(true);
        p.setFlying(true);
        tools(p, s);
        plugin.buildMode().grantWorldEdit(p);
        s.emptySince = 0;
        Lang.msg(p, "medit.entered", e.name(), Lang.t(p, "medit.game." + e.game()));
        if (e.game().equals("bw")) Lang.msg(p, "medit.bw.hint");
        if (e.game().equals("dis")) Lang.msg(p, disId(e).equals("lobby") ? "medit.dis.hint.lobby" : "medit.dis.hint.map");
        p.playSound(p.getLocation(), Sound.BLOCK_BEACON_ACTIVATE, 0.6f, 1.4f);
    }

    /** /tools: the tools of the map being edited, again. False when this player isn't editing here. */
    public boolean giveTools(Player p) {
        Session s = sessions.get(p.getWorld().getName());
        if (!isActive(p) || s == null) return false;
        tools(p, s);
        return true;
    }

    private void tools(Player p, Session s) {
        p.getInventory().setItem(0, new ItemStack(Material.DEBUG_STICK));
        if (s.entry.game().equals("bw"))
            p.getInventory().setItem(2, Items.tag(Items.make(Material.RED_BED, Lang.t(p, "medit.tool.bw"), Lang.lines(p, "medit.tool.bw.lore")), "medit_bw_teams"));
        if (s.entry.game().equals("ttt")) {
            p.getInventory().setItem(2, Items.tag(Items.make(Material.RESPAWN_ANCHOR, Lang.t(p, "medit.mm.spawn"), Lang.lines(p, "medit.mm.spawn.lore", s.mmSpawns.size())), "medit_mm_spawn"));
            p.getInventory().setItem(3, Items.tag(Items.make(Material.GOLD_INGOT, Lang.t(p, "medit.mm.gold"), Lang.lines(p, "medit.mm.gold.lore", s.mmGold.size())), "medit_mm_gold"));
            p.getInventory().setItem(4, Items.tag(Items.make(Material.BARRIER, Lang.t(p, "medit.mm.remove"), Lang.lines(p, "medit.mm.remove.lore")), "medit_mm_remove"));
        }
        if (s.entry.game().equals("duels"))
            p.getInventory().setItem(2, Items.tag(Items.make(Material.DIAMOND_SWORD, Lang.t(p, "medit.tool.duels"), Lang.lines(p, "medit.tool.duels.lore")), "medit_duels"));
        if (s.entry.game().equals("dis") && disId(s.entry).equals("lobby")) {
            p.getInventory().setItem(2, Items.tag(Items.make(Material.ENDER_EYE, Lang.t(p, "medit.dis.spot.spawn"), Lang.lines(p, "medit.dis.spot.lore")), "medit_dis_spawn"));
            p.getInventory().setItem(3, Items.tag(Items.make(Material.PAINTING, Lang.t(p, "medit.dis.spot.board"), Lang.lines(p, "medit.dis.spot.lore")), "medit_dis_board"));
            p.getInventory().setItem(4, Items.tag(Items.make(Material.NAME_TAG, Lang.t(p, "medit.dis.spot.info"), Lang.lines(p, "medit.dis.spot.lore")), "medit_dis_info"));
            p.getInventory().setItem(5, Items.tag(Items.make(Material.TNT, Lang.t(p, "medit.dis.spot.npc"), Lang.lines(p, "medit.dis.spot.lore")), "medit_dis_npc"));
        }
        p.getInventory().setItem(8, Items.tag(Items.make(Material.NETHER_STAR, Lang.t(p, "medit.item"), Lang.lines(p, "medit.item.lore")), "medit_menu"));
    }

    /** Makes the edit copy: from the saved master, else from a server's world that no round is using. */
    private Session open(Player p, Entry e) {
        String name = PREFIX + e.world();
        File source = null;
        if (hasMaster(e.world())) source = master(e.world());
        else if (!e.game().equals("dis")) {
            for (int id = 1; id <= 5 && source == null; id++) {
                World w = Bukkit.getWorld(e.world() + (id > 1 ? "_" + id : ""));
                if (w == null || busy(w)) continue;
                w.save();
                source = folder(w.getName());
            }
            if (source == null && Bukkit.getWorld(e.world()) == null && new File(folder(e.world()), "region").isDirectory()) source = folder(e.world());
        }
        if (source == null && !e.game().equals("dis")) {
            Lang.msg(p, "medit.busy.map", e.name());
            return null;
        }
        Lang.msg(p, "medit.copying", e.name());
        File dir = folder(name);
        deleteDir(dir);
        try {
            if (source != null) copyDir(source, dir);
        } catch (IOException ex) {
            plugin.getLogger().warning("Could not copy the map " + e.world() + " for editing: " + ex);
            Lang.msg(p, "medit.copyfail", ex.getMessage());
            return null;
        }
        World w = new WorldCreator(name).generator(new eu.theredline.core.ttt.VoidGenerator()).generateStructures(false).createWorld();
        if (w == null) {
            Lang.msg(p, "world.loadfail");
            return null;
        }
        w.setGameRule(GameRules.ADVANCE_TIME, false);
        w.setGameRule(GameRules.ADVANCE_WEATHER, false);
        w.setGameRule(GameRules.SPAWN_MOBS, false);
        w.setGameRule(GameRules.SPAWN_MONSTERS, false);
        w.setGameRule(GameRules.SPAWN_PHANTOMS, false);
        w.setGameRule(GameRules.SPAWN_PATROLS, false);
        w.setGameRule(GameRules.SPAWN_WANDERING_TRADERS, false);
        w.setGameRule(GameRules.MOB_GRIEFING, false);
        w.setGameRule(GameRules.RANDOM_TICK_SPEED, 0);
        w.setGameRule(GameRules.FIRE_SPREAD_RADIUS_AROUND_PLAYER, 0);
        w.setStorm(false);
        // Katastrofy has no world of its own to copy the first time: it is built here
        if (e.game().equals("dis") && source == null) plugin.disasters().first().fillEditor(w, disId(e));
        Session s = new Session(e, w);
        loadData(s);
        sessions.put(name, s);
        markers(s);
        plugin.punishments().staff("medit.staff.open", l -> new Object[]{p.getName(), e.name()});
        return s;
    }

    /** Back where you came from, with your own things. */
    public void leave(Player p) {
        Saved s = active.remove(p.getUniqueId());
        plugin.buildMode().revokeWorldEdit(p);
        if (s == null) return;
        if (s.location().getWorld() != null && !isEditWorld(s.location().getWorld())) p.teleport(s.location());
        else plugin.lobby().sendToLobby(p, true);
        restore(p, s);
    }

    private void restore(Player p, Saved s) {
        p.getInventory().clear();
        p.getInventory().setContents(s.contents());
        p.getInventory().setArmorContents(s.armor());
        p.setGameMode(s.mode());
        p.setAllowFlight(s.flight());
        p.setFlying(false);
    }

    @EventHandler
    public void onWorld(PlayerChangedWorldEvent e) {
        Player p = e.getPlayer();
        if (!isEditWorld(e.getFrom()) || isEditWorld(p.getWorld())) return;
        Saved s = active.remove(p.getUniqueId());
        plugin.buildMode().revokeWorldEdit(p);
        if (s != null) {
            restore(p, s);
            if (plugin.lobby().isLobby(p.getWorld())) plugin.lobby().giveLobbyItems(p);
        }
        Session ses = sessions.get(e.getFrom().getName());
        if (ses != null && ses.world.getPlayers().isEmpty()) ses.emptySince = System.currentTimeMillis();
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        Player p = e.getPlayer();
        Session ses = sessions.get(p.getWorld().getName());
        Saved s = active.remove(p.getUniqueId());
        plugin.buildMode().revokeWorldEdit(p);
        if (s != null) {
            restore(p, s);
            if (isEditWorld(p.getWorld())) p.teleport(s.location().getWorld() != null && !isEditWorld(s.location().getWorld()) ? s.location() : plugin.lobby().spawn());
        }
        if (ses != null) ses.emptySince = System.currentTimeMillis();
    }

    /** Empty edit worlds are thrown away after a while (nothing unsaved is kept). */
    private void sweep() {
        long now = System.currentTimeMillis();
        for (Session s : new ArrayList<>(sessions.values()))
            if (s.world.getPlayers().isEmpty() && s.emptySince > 0 && now - s.emptySince > KEEP_EMPTY_MS) close(s);
    }

    private void close(Session s) {
        String name = s.world.getName();
        for (Player o : s.world.getPlayers()) leave(o);
        s.markers.forEach(org.bukkit.entity.Entity::remove);
        sessions.remove(name);
        Bukkit.unloadWorld(s.world, false);
        Bukkit.getScheduler().runTaskLater(plugin, () -> deleteDir(folder(name)), 60L);
    }

    public void endAll() {
        for (Player p : Bukkit.getOnlinePlayers()) if (isActive(p)) leave(p);
        for (Session s : new ArrayList<>(sessions.values())) {
            s.markers.forEach(org.bukkit.entity.Entity::remove);
            Bukkit.unloadWorld(s.world, false);
        }
        sessions.clear();
    }

    // ---------------------------------------------------------------- saving

    /** The copy becomes the map's master; the game data goes to map-edits.yml. */
    private void save(Player p, Session s, boolean thenLeave) {
        Entry e = s.entry;
        writeData(s, p.getName());
        if (e.game().equals("dis")) {
            try {
                plugin.disasters().first().editorSaved(s.world, disId(e));
            } catch (IOException ex) {
                plugin.getLogger().warning("Could not save the Katastrofy map " + e.world() + ": " + ex);
                Lang.msg(p, "medit.savefail", ex.getMessage());
                return;
            }
        }
        s.world.save();
        Lang.msg(p, "medit.saving");
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            File tmp = new File(plugin.getDataFolder(), "map-masters/.tmp_" + e.world());
            deleteDir(tmp);
            try {
                copyDir(folder(s.world.getName()), tmp);
                File m = master(e.world());
                deleteDir(m);
                if (!tmp.renameTo(m)) {
                    copyDir(tmp, m);
                    deleteDir(tmp);
                }
            } catch (IOException ex) {
                plugin.getLogger().warning("Could not save the edited map " + e.world() + ": " + ex);
                if (p.isOnline()) Lang.msg(p, "medit.savefail", ex.getMessage());
                return;
            }
            // Murder Mystery walks the map again for its spots
            if (e.game().equals("ttt")) {
                File[] spots = plugin.cache("x").getParentFile().listFiles((d, n) -> n.startsWith(e.world() + "_v") && n.endsWith(".spots"));
                if (spots != null) for (File f : spots) f.delete();
            }
            if (p.isOnline()) {
                Lang.msg(p, "medit.saved", e.name());
                Sfx.play(p, Sfx.ACHIEVEMENT, 0.7f, 1.4f);
            }
            plugin.punishments().staff("medit.staff.saved", l -> new Object[]{p.getName(), e.name()});
            plugin.getLogger().info(p.getName() + " saved the edited map " + e.world() + " (applies to every server after the next restart)");
            if (thenLeave && p.isOnline()) {
                leave(p);
                if (s.world.getPlayers().isEmpty()) close(s);
            }
        }, 20L);
    }

    /** Throws the edit copy away and puts the map back the way the game had it. */
    private void reset(Player p, Session s) {
        Entry e = s.entry;
        deleteDir(master(e.world()));
        if (e.game().equals("dis")) plugin.disasters().first().editorReset(disId(e));
        data.set(e.world(), null);
        try {
            data.save(file);
        } catch (IOException ex) {
            plugin.getLogger().warning("Could not save map-edits.yml: " + ex);
        }
        for (Player o : s.world.getPlayers()) {
            leave(o);
            Lang.msg(o, "medit.reset", e.name());
        }
        close(s);
        plugin.punishments().staff("medit.staff.reset", l -> new Object[]{p.getName(), e.name()});
    }

    // ---------------------------------------------------------------- game data

    private static String pos(int[] a) {
        return a[0] + "," + a[1] + "," + a[2];
    }

    private static int[] pos(String s) {
        String[] c = s.trim().split(",");
        int[] out = new int[c.length];
        for (int i = 0; i < c.length; i++) out[i] = Integer.parseInt(c[i].trim());
        return out;
    }

    private static List<int[]> positions(List<String> l) {
        List<int[]> out = new ArrayList<>();
        for (String s : l) {
            try {
                out.add(pos(s));
            } catch (RuntimeException ignored) {
            }
        }
        return out;
    }

    /** BedWars positions moved in the editor (called when the game loads its maps). */
    public void applyBw(BwLayout l) {
        String base = l.world.getName().replaceFirst("_\\d+$", "");
        ConfigurationSection c = data.getConfigurationSection(base);
        if (c == null || !c.isList("teams")) return;
        List<int[][]> teams = new ArrayList<>();
        for (String s : c.getStringList("teams")) {
            String[] parts = s.trim().split(" ");
            if (parts.length != 6) return;
            int[][] t = new int[6][];
            for (int i = 0; i < 6; i++) t[i] = pos(parts[i]);
            teams.add(t);
        }
        l.override(teams, c.isList("diamonds") ? positions(c.getStringList("diamonds")) : null,
                c.isList("emeralds") ? positions(c.getStringList("emeralds")) : null);
    }

    private BwLayout layoutOf(String world) {
        if (plugin.bedwars() == null || plugin.bedwars().all().isEmpty()) return null;
        for (BwLayout l : plugin.bedwars().first().maps()) if (l.world.getName().equals(world)) return l;
        return null;
    }

    private void loadData(Session s) {
        String w = s.entry.world();
        switch (s.entry.game()) {
            case "bw" -> {
                BwLayout l = layoutOf(w);
                if (l == null) return;
                // what the game loaded (with earlier edits) - unless saved since the last restart
                ConfigurationSection c = data.getConfigurationSection(w);
                if (c != null && c.isList("teams")) {
                    for (String t : c.getStringList("teams")) {
                        String[] parts = t.trim().split(" ");
                        int[][] base = new int[6][];
                        for (int i = 0; i < 6; i++) base[i] = pos(parts[i]);
                        s.teams.add(base);
                    }
                    s.diamonds.addAll(positions(c.getStringList("diamonds")));
                    s.emeralds.addAll(positions(c.getStringList("emeralds")));
                } else {
                    for (BwLayout.Base b : l.bases)
                        s.teams.add(new int[][]{b.bedHead().clone(), b.bedFoot().clone(), b.spawn().clone(), b.gen().clone(), b.shop().clone(), b.upgrades().clone()});
                    for (int[] d : l.diamonds) s.diamonds.add(d.clone());
                    for (int[] d : l.emeralds) s.emeralds.add(d.clone());
                }
            }
            case "ttt" -> {
                ConfigurationSection c = data.getConfigurationSection(w);
                if (c == null) return;
                s.mmSpawns.addAll(positions(c.getStringList("mm-spawns")));
                s.mmGold.addAll(positions(c.getStringList("mm-gold")));
            }
            default -> {}
        }
    }

    private void writeData(Session s, String by) {
        String w = s.entry.world();
        data.set(w + ".game", s.entry.game());
        data.set(w + ".edited", LocalDateTime.now().format(DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm")) + " (" + by + ")");
        if (s.entry.game().equals("bw") && !s.teams.isEmpty()) {
            List<String> l = new ArrayList<>();
            for (int[][] t : s.teams) {
                StringBuilder sb = new StringBuilder();
                for (int[] a : t) sb.append(sb.isEmpty() ? "" : " ").append(pos(a));
                l.add(sb.toString());
            }
            data.set(w + ".teams", l);
            data.set(w + ".diamonds", s.diamonds.stream().map(MapEdits::pos).toList());
            data.set(w + ".emeralds", s.emeralds.stream().map(MapEdits::pos).toList());
        }
        if (s.entry.game().equals("ttt")) {
            data.set(w + ".mm-spawns", s.mmSpawns.isEmpty() ? null : s.mmSpawns.stream().map(MapEdits::pos).toList());
            data.set(w + ".mm-gold", s.mmGold.isEmpty() ? null : s.mmGold.stream().map(MapEdits::pos).toList());
        }
        data.options().setHeader(List.of("Minigame maps edited in /admin - Minigame editing. The blocks are in map-masters/<world>;",
                "teams: BedWars per team 'bedHead bedFoot spawn generator shop upgrades'; diamonds/emeralds: generators."));
        try {
            data.save(file);
        } catch (IOException e) {
            plugin.getLogger().warning("Could not save map-edits.yml: " + e.getMessage());
        }
    }

    /** The chests really in the map (WorldEdit doesn't tell us), keeping the tier of the ones we know. */
    private void markers(Session s) {
        s.markers.forEach(org.bukkit.entity.Entity::remove);
        s.markers.clear();
        switch (s.entry.game()) {
            case "bw" -> {
                for (int i = 0; i < s.teams.size(); i++) {
                    BwTeam t = BwTeam.values()[i];
                    String team = t.tag + "<bold>" + Lang.t(Lang.Language.CS, t.key()) + "</bold>";
                    int[][] b = s.teams.get(i);
                    label(s, b[0], 1.2, team + " <gray>- " + Lang.t(Lang.Language.CS, "medit.bw.bed"));
                    label(s, b[2], 2.4, team + " <gray>- " + Lang.t(Lang.Language.CS, "medit.bw.spawn"));
                    label(s, b[3], 0.8, team + " <gray>- " + Lang.t(Lang.Language.CS, "medit.bw.gen"));
                    label(s, b[4], 2.2, "<yellow><bold>SHOP</bold> " + team);
                    label(s, b[5], 2.2, "<aqua><bold>UPGRADES</bold> " + team);
                }
                for (int[] d : s.diamonds) label(s, d, 1.5, "<aqua><bold>" + Lang.t(Lang.Language.CS, "medit.bw.diamond"));
                for (int[] d : s.emeralds) label(s, d, 1.5, "<green><bold>" + Lang.t(Lang.Language.CS, "medit.bw.emerald"));
            }
            case "ttt" -> {
                for (int i = 0; i < s.mmSpawns.size(); i++) label(s, s.mmSpawns.get(i), 2.2, "<green><bold>SPAWN " + (i + 1));
                for (int[] g : s.mmGold) label(s, g, 1.0, "<gold><bold>GOLD");
            }
            default -> {}
        }
    }

    private void label(Session s, int[] at, double up, String text) {
        Location l = new Location(s.world, at[0] + 0.5, at[1] + up, at[2] + 0.5);
        s.markers.add(s.world.spawn(l, TextDisplay.class, d -> {
            d.text(Text.mm(text));
            d.setBillboard(Display.Billboard.CENTER);
            d.setPersistent(false);
            d.setBackgroundColor(Color.fromARGB(110, 0, 0, 0));
            d.setShadowed(true);
            d.setSeeThrough(true);
        }));
    }

    // ---------------------------------------------------------------- editing

    @EventHandler(priority = EventPriority.HIGH)
    public void onUse(PlayerInteractEvent e) {
        Player p = e.getPlayer();
        String tag = Items.tag(e.getItem());
        if (!isActive(p) || tag == null || !tag.startsWith("medit_") || !e.getAction().isRightClick()) return;
        e.setCancelled(true);
        Session s = sessions.get(p.getWorld().getName());
        if (s == null) return;
        if (tag.startsWith("medit_mm_")) {
            mmTool(p, s, tag.substring(9));
            return;
        }
        if (tag.startsWith("medit_dis_")) {
            String what = tag.substring(10);
            plugin.disasters().first().editorSpot(what, p.getLocation());
            Lang.msg(p, "medit.dis.spot.saved", Lang.t(p, "medit.dis.spot." + what));
            Sfx.play(p, Sfx.CLICK, 0.7f, 1.3f);
            return;
        }
        switch (tag) {
            case "medit_bw_teams" -> teamsMenu(p, s);
            case "medit_duels" -> plugin.duels().editMenu(p, () -> editMenu(p, s));
            default -> editMenu(p, s);
        }
    }

    /** Murder Mystery: a spawn or a gold spot where the player stands, or away with the nearest one. */
    private void mmTool(Player p, Session s, String what) {
        switch (what) {
            case "spawn" -> {
                s.mmSpawns.add(here(p));
                Lang.msg(p, "medit.mm.added.spawn", s.mmSpawns.size());
            }
            case "gold" -> {
                s.mmGold.add(here(p));
                Lang.msg(p, "medit.mm.added.gold", s.mmGold.size());
            }
            default -> {
                int[] h = here(p);
                List<int[]> best = null;
                int index = -1;
                double bestD = 4 * 4;
                for (List<int[]> l : List.of(s.mmSpawns, s.mmGold))
                    for (int i = 0; i < l.size(); i++) {
                        int[] g = l.get(i);
                        double d = Math.pow(g[0] - h[0], 2) + Math.pow(g[1] - h[1], 2) + Math.pow(g[2] - h[2], 2);
                        if (d <= bestD) {
                            bestD = d;
                            best = l;
                            index = i;
                        }
                    }
                if (best == null) {
                    Lang.msg(p, "medit.mm.none");
                    return;
                }
                best.remove(index);
                Lang.msg(p, "medit.mm.removed");
            }
        }
        markers(s);
        tools(p, s);
        Sfx.play(p, Sfx.CLICK, 0.7f, 1.3f);
    }

    /** The hand-set Murder Mystery spots of a map ("spawns" or "gold"; empty = none set). */
    public List<int[]> mmSpots(String world, String kind) {
        ConfigurationSection c = data.getConfigurationSection(world.replaceFirst("_\\d+$", ""));
        return c == null ? List.of() : positions(c.getStringList(kind.equals("gold") ? "mm-gold" : "mm-spawns"));
    }

    /** The menu on the nether star: save, leave, and the game's own tools. */
    private void editMenu(Player p, Session s) {
        Entry e = s.entry;
        Menu m = Menu.paint(p, PackArt.Theme.ADMIN, 5, Lang.t(p, "medit.title", e.name()));
        // top: what this map is and what can be changed in it
        String edited = data.getString(e.world() + ".edited");
        m.set(4, Items.make(e.icon(), "<gold><bold>" + e.name() + " <gray>- " + Lang.t(p, "medit.game." + e.game()),
                Lang.lines(p, "medit.here.lore", e.world(), edited == null ? Lang.t(p, "medit.map.original") : edited, Lang.t(p, "medit.what." + e.game()))), ev -> {});
        // the row of the map itself: save, go somewhere, leave, throw the edits away
        m.set(10, Items.make(Material.WRITABLE_BOOK, Lang.t(p, "medit.save"), Lang.lines(p, "medit.save.lore")), ev -> {
            p.closeInventory();
            save(p, s, false);
        });
        m.set(11, Items.glow(Items.make(Material.LIME_DYE, Lang.t(p, "medit.saveleave"), Lang.lines(p, "medit.save.lore"))), ev -> {
            p.closeInventory();
            save(p, s, true);
        });
        m.set(12, Items.make(Material.COMPASS, Lang.t(p, "medit.centre"), Lang.lines(p, "medit.centre.lore")), ev -> {
            p.closeInventory();
            Location sp = s.world.getSpawnLocation();
            p.teleport(new Location(s.world, 0.5, Math.max(sp.getY(), s.world.getMinHeight() + 10) + 2, 0.5));
        });
        m.set(13, Items.make(Material.CHEST, Lang.t(p, "medit.tools.again"), Lang.lines(p, "medit.tools.again.lore")), ev -> {
            p.closeInventory();
            tools(p, s);
        });
        m.set(15, Items.make(Material.OAK_DOOR, Lang.t(p, "medit.leave"), Lang.lines(p, "medit.leave.lore")), ev -> {
            p.closeInventory();
            leave(p);
            if (s.world.getPlayers().isEmpty()) s.emptySince = System.currentTimeMillis();
        });
        m.set(16, Items.make(Material.TNT, Lang.t(p, "medit.reset.name"), Lang.lines(p, "medit.reset.lore")), ev -> confirm(p, s, () -> reset(p, s)));
        // below: the game's own tools (nothing more than blocks for the games without any)
        m.set(22, Items.make(Material.NAME_TAG, Lang.t(p, "medit.tools.header"), Lang.lines(p, "medit.tools.header.lore." + (hasGameTools(e) ? "some" : "none"))), ev -> {});
        if (e.game().equals("duels"))
            m.set(31, Items.glow(Items.make(Material.DIAMOND_SWORD, Lang.t(p, "medit.tool.duels"), Lang.lines(p, "medit.tool.duels.lore"))),
                    ev -> plugin.duels().editMenu(p, () -> editMenu(p, s)));
        if (e.game().equals("bw")) {
            m.set(29, Items.glow(Items.make(Material.RED_BED, Lang.t(p, "medit.bw.teams"), Lang.lines(p, "medit.bw.teams.lore", s.teams.size()))), ev -> teamsMenu(p, s));
            m.set(31, Items.make(Material.DIAMOND, Lang.t(p, "medit.bw.adddiamond"), Lang.lines(p, "medit.bw.add.lore", s.diamonds.size())), ev -> {
                p.closeInventory();
                s.diamonds.add(here(p));
                markers(s);
                Lang.msg(p, "medit.bw.added", Lang.t(p, "medit.bw.diamond"));
            });
            m.set(32, Items.make(Material.EMERALD, Lang.t(p, "medit.bw.addemerald"), Lang.lines(p, "medit.bw.add.lore", s.emeralds.size())), ev -> {
                p.closeInventory();
                s.emeralds.add(here(p));
                markers(s);
                Lang.msg(p, "medit.bw.added", Lang.t(p, "medit.bw.emerald"));
            });
            m.set(33, Items.make(Material.BARRIER, Lang.t(p, "medit.bw.removegen"), Lang.lines(p, "medit.bw.removegen.lore")), ev -> {
                p.closeInventory();
                removeNearestGen(p, s);
            });
        }
        if (e.game().equals("ttt")) {
            m.set(30, Items.make(Material.RESPAWN_ANCHOR, Lang.t(p, "medit.mm.clear.spawn"), Lang.lines(p, "medit.mm.clear.lore", s.mmSpawns.size())), ev -> confirm(p, s, () -> {
                s.mmSpawns.clear();
                markers(s);
                tools(p, s);
                Lang.msg(p, "medit.mm.cleared");
            }));
            Runnable load = () -> {
                List<int[]> auto = plugin.ttt().first().autoSpawns(s.entry.world(), 16);
                if (auto.isEmpty()) {
                    Lang.msg(p, "medit.mm.import.none");
                    return;
                }
                s.mmSpawns.clear();
                s.mmSpawns.addAll(auto);
                markers(s);
                tools(p, s);
                p.closeInventory();
                Lang.msg(p, "medit.mm.import.done", auto.size());
            };
            m.set(31, Items.glow(Items.make(Material.ENDER_EYE, Lang.t(p, "medit.mm.import"), Lang.lines(p, "medit.mm.import.lore"))),
                    ev -> { if (s.mmSpawns.isEmpty()) load.run(); else confirm(p, s, load); });
            m.set(32, Items.make(Material.GOLD_INGOT, Lang.t(p, "medit.mm.clear.gold"), Lang.lines(p, "medit.mm.clear.lore", s.mmGold.size())), ev -> confirm(p, s, () -> {
                s.mmGold.clear();
                markers(s);
                tools(p, s);
                Lang.msg(p, "medit.mm.cleared");
            }));
        }
        if (e.game().equals("spb"))
            m.set(31, Items.make(Material.SEA_LANTERN, "<aqua><bold>Speed Builders <gray>- " + Lang.t(p, "medit.spb.builds"), Lang.lines(p, "admin.edit.spb.lore", plugin.speedBuilds().all().size())), ev -> {
                p.closeInventory();
                leave(p);
                plugin.speedBuilders().first().openEditor(p);
            });
        if (e.game().equals("dis") && disId(e).equals("lobby"))
            m.set(31, Items.make(Material.ENDER_EYE, Lang.t(p, "medit.dis.spots"), Lang.lines(p, "medit.dis.spots.lore")), ev -> {
                p.closeInventory();
                tools(p, s);
            });
        m.set(40, Items.make(Material.BARRIER, Lang.t(p, "word.close")), ev -> p.closeInventory());
        m.fill(Material.GRAY_STAINED_GLASS_PANE);
        p.openInventory(m.getInventory());
    }

    /** Whether the game has its own tools here besides blocks. */
    private static boolean hasGameTools(Entry e) {
        return switch (e.game()) {
            case "bw", "ttt", "spb", "duels" -> true;
            case "dis" -> disId(e).equals("lobby");
            default -> false;
        };
    }

    private void confirm(Player p, Session s, Runnable then) {
        Menu m = Menu.paint(p, PackArt.Theme.ADMIN, 3, Lang.t(p, "admin.confirm.title"));
        m.set(11, Items.make(Material.LIME_CONCRETE, Lang.t(p, "admin.confirm.yes")), e -> { p.closeInventory(); then.run(); });
        m.set(15, Items.make(Material.RED_CONCRETE, Lang.t(p, "admin.confirm.no")), e -> editMenu(p, s));
        m.fill(Material.GRAY_STAINED_GLASS_PANE);
        p.openInventory(m.getInventory());
    }

    private static int[] here(Player p) {
        Location l = p.getLocation();
        return new int[]{l.getBlockX(), l.getBlockY(), l.getBlockZ()};
    }

    private void removeNearestGen(Player p, Session s) {
        int[] h = here(p);
        List<int[]> best = null;
        int bestIndex = -1;
        double bestD = 6 * 6;
        for (List<int[]> l : List.of(s.diamonds, s.emeralds))
            for (int i = 0; i < l.size(); i++) {
                int[] g = l.get(i);
                double d = Math.pow(g[0] - h[0], 2) + Math.pow(g[1] - h[1], 2) + Math.pow(g[2] - h[2], 2);
                if (d <= bestD) {
                    bestD = d;
                    best = l;
                    bestIndex = i;
                }
            }
        if (best == null) {
            Lang.msg(p, "medit.bw.nogen");
            return;
        }
        best.remove(bestIndex);
        markers(s);
        Lang.msg(p, "medit.bw.genremoved");
    }

    private void teamsMenu(Player p, Session s) {
        Menu m = Menu.paint(p, PackArt.Theme.ADMIN, 3, Lang.t(p, "medit.bw.teams"));
        int[] slots = {10, 11, 12, 13, 14, 15, 16, 4};
        for (int i = 0; i < s.teams.size() && i < slots.length; i++) {
            BwTeam t = BwTeam.values()[i];
            int index = i;
            m.set(slots[i], Items.make(t.bed(), t.tag + "<bold>" + Lang.t(p, t.key()), Lang.lines(p, "medit.bw.team.lore")), e -> teamMenu(p, s, index));
        }
        m.set(22, Items.make(Material.ARROW, Lang.t(p, "word.back")), e -> editMenu(p, s));
        m.fill(Material.GRAY_STAINED_GLASS_PANE);
        p.openInventory(m.getInventory());
    }

    private void teamMenu(Player p, Session s, int index) {
        BwTeam t = BwTeam.values()[index];
        int[][] b = s.teams.get(index);
        Menu m = Menu.paint(p, PackArt.Theme.ADMIN, 3, t.tag + "<bold>" + Lang.t(p, t.key()));
        m.set(10, Items.make(t.bed(), Lang.t(p, "medit.bw.setbed"), Lang.lines(p, "medit.bw.setbed.lore", pos(b[0]))), e -> {
            p.closeInventory();
            moveBed(p, s, index);
        });
        m.set(11, Items.make(Material.EMERALD, Lang.t(p, "medit.bw.setshop"), Lang.lines(p, "medit.bw.set.lore", pos(b[4]))), e -> set(p, s, index, 4, "medit.bw.shop"));
        m.set(12, Items.make(Material.ENCHANTING_TABLE, Lang.t(p, "medit.bw.setupgrades"), Lang.lines(p, "medit.bw.set.lore", pos(b[5]))), e -> set(p, s, index, 5, "medit.bw.upgrades"));
        m.set(13, Items.make(Material.RESPAWN_ANCHOR, Lang.t(p, "medit.bw.setspawn"), Lang.lines(p, "medit.bw.set.lore", pos(b[2]))), e -> set(p, s, index, 2, "medit.bw.spawn"));
        m.set(14, Items.make(Material.FURNACE, Lang.t(p, "medit.bw.setgen"), Lang.lines(p, "medit.bw.set.lore", pos(b[3]))), e -> set(p, s, index, 3, "medit.bw.gen"));
        m.set(16, Items.make(Material.ENDER_PEARL, Lang.t(p, "medit.bw.goto"), Lang.lines(p, "medit.bw.goto.lore")), e -> {
            p.closeInventory();
            p.teleport(new Location(s.world, b[2][0] + 0.5, b[2][1], b[2][2] + 0.5));
        });
        m.set(22, Items.make(Material.ARROW, Lang.t(p, "word.back")), e -> teamsMenu(p, s));
        m.fill(Material.GRAY_STAINED_GLASS_PANE);
        p.openInventory(m.getInventory());
    }

    private void set(Player p, Session s, int team, int what, String nameKey) {
        p.closeInventory();
        s.teams.get(team)[what] = here(p);
        markers(s);
        Lang.msg(p, "medit.bw.set", Lang.t(p, nameKey), Lang.t(p, BwTeam.values()[team].key()));
        p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_PLING, 0.7f, 1.6f);
    }

    /** The team's bed where you stand, its head the way you look; the old one is taken away. */
    private void moveBed(Player p, Session s, int team) {
        BwTeam t = BwTeam.values()[team];
        int[][] b = s.teams.get(team);
        for (int[] old : new int[][]{b[0], b[1]}) {
            Block ob = s.world.getBlockAt(old[0], old[1], old[2]);
            if (ob.getType().name().endsWith("_BED")) ob.setType(Material.AIR, false);
        }
        int[] foot = here(p);
        float yaw = (p.getLocation().getYaw() % 360 + 360) % 360;
        int dx = 0, dz = 0;
        String facing;
        if (yaw >= 315 || yaw < 45) { dz = 1; facing = "south"; }
        else if (yaw < 135) { dx = -1; facing = "west"; }
        else if (yaw < 225) { dz = -1; facing = "north"; }
        else { dx = 1; facing = "east"; }
        int[] head = {foot[0] + dx, foot[1], foot[2] + dz};
        String bed = "minecraft:" + t.bed().name().toLowerCase();
        s.world.getBlockAt(foot[0], foot[1], foot[2]).setBlockData(Bukkit.createBlockData(bed + "[facing=" + facing + ",part=foot]"), false);
        s.world.getBlockAt(head[0], head[1], head[2]).setBlockData(Bukkit.createBlockData(bed + "[facing=" + facing + ",part=head]"), false);
        b[0] = head;
        b[1] = foot;
        p.teleport(p.getLocation().add(0, 1.2, 0));
        markers(s);
        Lang.msg(p, "medit.bw.set", Lang.t(p, "medit.bw.bed"), Lang.t(p, t.key()));
        p.playSound(p.getLocation(), Sound.BLOCK_WOOL_PLACE, 1f, 1f);
    }
}
