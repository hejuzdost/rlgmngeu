package eu.theredline.core;

import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.Difficulty;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.PortalType;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.WorldCreator;
import org.bukkit.attribute.Attribute;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityPortalEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerPortalEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.potion.PotionEffect;

import java.io.File;
import java.io.IOException;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;

/**
 * Survival: its own overworld, nether and end. A player's survival inventory, XP,
 * health and position are saved when they leave and restored when they come back,
 * so nothing mixes with the lobby or the minigames.
 */
public final class Survival implements Listener {
    public static final String WORLD = "survival", NETHER = "survival_nether", END = "survival_the_end";
    /** The second survival: Bublina Survival, with its own worlds and inventory (see Bubble). */
    public static final String B_WORLD = "bublina", B_NETHER = "bublina_nether", B_END = "bublina_the_end";
    private static final int PLAYTIME_REWARD = 10, PLAYTIME_MINUTES = 10, PVP_REWARD = 10;
    /** Bublina Survival has no jobs or shop, so playing itself pays more: about as much as an hour of minigames. */
    private static final int BUBBLE_PLAYTIME_REWARD = 12, BUBBLE_PLAYTIME_MINUTES = 5;
    private static final long ACTIVE_MS = 5 * 60_000;
    private final java.util.Map<String, Long> pvpCooldown = new java.util.HashMap<>();

    private final RedlineCore plugin;
    private final File dir;
    private World overworld, nether, end, bOverworld, bNether, bEnd;

    public Survival(RedlineCore plugin) {
        this.plugin = plugin;
        this.dir = new File(plugin.getDataFolder(), "survival");
    }

    public void start() {
        plugin.sspawn().create();
        plugin.bubbleSpawn().create();
        overworld = create(WORLD, World.Environment.NORMAL);
        nether = create(NETHER, World.Environment.NETHER);
        clearResetEnds();
        end = create(END, World.Environment.THE_END);
        Location s = overworld.getSpawnLocation();
        overworld.getWorldBorder().setCenter(s.getX(), s.getZ());
        overworld.getWorldBorder().setSize(20000);
        nether.getWorldBorder().setCenter(s.getX() / 8, s.getZ() / 8);
        nether.getWorldBorder().setSize(2500);
        bOverworld = create(B_WORLD, World.Environment.NORMAL);
        bNether = create(B_NETHER, World.Environment.NETHER);
        bEnd = create(B_END, World.Environment.THE_END);
        Location bs = bOverworld.getSpawnLocation();
        bOverworld.getWorldBorder().setCenter(bs.getX(), bs.getZ());
        bOverworld.getWorldBorder().setSize(20000);
        bNether.getWorldBorder().setCenter(bs.getX() / 8, bs.getZ() / 8);
        bNether.getWorldBorder().setSize(2500);
        Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            for (Player p : Bukkit.getOnlinePlayers()) if (isSurvival(p.getWorld())) sidebar(p);
        }, 40L, 40L);
        Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            for (Player p : Bukkit.getOnlinePlayers()) if (isSurvival(p.getWorld()) && !p.isDead()) plugin.data(p).survMinutes++;
        }, 20L * 60, 20L * 60);
        Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            for (Player p : Bukkit.getOnlinePlayers()) if (isSurvival(p.getWorld()) && !isBubble(p.getWorld())) plugin.gameCoins(p, PLAYTIME_REWARD, Lang.t(p, "reason.playtime"));
        }, 20L * 60 * PLAYTIME_MINUTES, 20L * 60 * PLAYTIME_MINUTES);
        Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            for (Player p : Bukkit.getOnlinePlayers())
                if (isBubble(p.getWorld()) && plugin.afk().idleMillis(p) < ACTIVE_MS) plugin.gameCoins(p, BUBBLE_PLAYTIME_REWARD, Lang.t(p, "reason.playtime"));
        }, 20L * 60 * BUBBLE_PLAYTIME_MINUTES, 20L * 60 * BUBBLE_PLAYTIME_MINUTES);
        // the End after a dragon fight: once everybody is out, it starts again
        Bukkit.getScheduler().runTaskTimer(plugin, this::resetEmptyEnds, 20L * 10, 20L * 10);
    }

    private static World create(String name, World.Environment env) {
        World w = new WorldCreator(name).environment(env).createWorld();
        w.setDifficulty(Difficulty.NORMAL);
        return w;
    }

    public boolean isSurvival(World w) {
        return w.equals(overworld) || w.equals(nether) || w.equals(end) || plugin.sspawn().is(w) || isBubble(w);
    }

    /** One of the Bublina Survival worlds (isSurvival is true for these as well). */
    public boolean isBubble(World w) {
        return w.equals(bOverworld) || w.equals(bNether) || w.equals(bEnd) || plugin.bubbleSpawn().is(w);
    }

    /** Both worlds belong to the same survival, so a player may move between them with the same inventory. */
    public boolean sameRealm(World a, World b) {
        return a != null && b != null && isSurvival(a) && isSurvival(b) && isBubble(a) == isBubble(b);
    }

    /** Everyone in either survival. */
    public int playingCount() {
        int n = 0;
        for (Player p : Bukkit.getOnlinePlayers()) if (isSurvival(p.getWorld())) n++;
        return n;
    }

    public int classicCount() {
        return playingCount() - bubbleCount();
    }

    public int bubbleCount() {
        int n = 0;
        for (Player p : Bukkit.getOnlinePlayers()) if (isBubble(p.getWorld())) n++;
        return n;
    }

    /** The survival spawn island (its own world, see SurvivalSpawn). */
    public Location spawn() {
        return plugin.sspawn().spawn();
    }

    /** Bublina Survival's spawn island (its own world, see BubbleSpawn). */
    public Location bubbleSpawn() {
        return plugin.bubbleSpawn().spawn();
    }

    /** The spawn of the survival this world belongs to. */
    public Location spawnOf(World w) {
        return isBubble(w) ? bubbleSpawn() : spawn();
    }

    // ---------------------------------------------------------------- entering & leaving

    public void enter(Player p) {
        enter(p, false);
    }

    public void enterBubble(Player p) {
        enter(p, true);
    }

    private void enter(Player p, boolean bubble) {
        if (isSurvival(p.getWorld())) {
            Lang.msg(p, isBubble(p.getWorld()) == bubble ? "surv.already" : "surv.other");
            return;
        }
        if (plugin.busy(p)) {
            Lang.msg(p, "surv.busy");
            return;
        }
        plugin.leaveQueues(p);
        plugin.cosmetics().stopMorph(p);
        p.closeInventory();

        File f = file(p, bubble);
        boolean first = !f.exists();
        YamlConfiguration y = YamlConfiguration.loadConfiguration(f);
        Location to = bubble ? bubbleSpawn() : spawn();
        World saved = y.isString("world") ? Bukkit.getWorld(y.getString("world")) : null;
        if (saved != null && isSurvival(saved) && isBubble(saved) == bubble) {
            to = new Location(saved, y.getDouble("x"), y.getDouble("y"), y.getDouble("z"), (float) y.getDouble("yaw"), (float) y.getDouble("pitch"));
            // left in an End that has been reset since: nothing to stand on there any more, so the arrival platform
            if (saved.getEnvironment() == World.Environment.THE_END && !groundBelow(to)) to = endPlatform(saved);
        }

        // the new world still has to reach their game, which holds them still in the air until then
        plugin.antiCheat().exempt(p, 6000);
        // not let in: their things stay in the file, handing them out elsewhere would lose them
        if (!p.teleport(to)) return;
        plugin.skyblock().enderBack(p);
        p.getInventory().clear();
        for (PotionEffect e : p.getActivePotionEffects()) p.removePotionEffect(e.getType());
        p.setGameMode(GameMode.SURVIVAL);
        var maxHp = p.getAttribute(Attribute.MAX_HEALTH);
        double max = maxHp != null ? maxHp.getValue() : 20;
        if (first) {
            p.setHealth(max);
            p.setFoodLevel(20);
            p.setSaturation(5);
            p.setLevel(0);
            p.setExp(0);
        } else {
            String inv = y.getString("inventory");
            if (inv != null) p.getInventory().setContents(ItemStack.deserializeItemsFromBytes(Base64.getDecoder().decode(inv)));
            double hp = y.getDouble("health", max);
            p.setHealth(hp <= 0 ? max : Math.min(hp, max));
            p.setFoodLevel(y.getInt("food", 20));
            p.setSaturation((float) y.getDouble("saturation", 5));
            p.setExhaustion((float) y.getDouble("exhaustion", 0));
            p.setLevel(y.getInt("level"));
            p.setExp((float) y.getDouble("exp"));
            p.setRemainingAir(y.getInt("air", p.getMaximumAir()));
            p.setFireTicks(y.getInt("fire"));
            for (Object o : y.getList("effects", List.of())) if (o instanceof PotionEffect e && !e.isInfinite()) p.addPotionEffect(e);
        }
        p.setFallDistance(0);
        if (bubble && plugin.bubble().tutorial().wanted(p, first)) {
            // the first visit starts with her tutorial; the usual greeting comes after it
            sidebar(p);
            plugin.bubble().tutorial().start(p, to, () -> {
                Lang.msg(p, "bub.surv.info", BUBBLE_PLAYTIME_REWARD, BUBBLE_PLAYTIME_MINUTES);
                plugin.bubble().entered(p, true);
                sidebar(p);
            });
            return;
        }
        String pre = bubble ? "bub.surv." : "surv.";
        p.showTitle(Title.title(Text.mm(Lang.t(p, pre + "title")), Text.mm(Lang.t(p, pre + (first ? "sub.first" : "sub.back"))),
                Title.Times.times(Duration.ofMillis(300), Duration.ofSeconds(3), Duration.ofMillis(700))));
        Sfx.play(p, Sfx.LEVELUP, 0.6f, 1.2f);
        if (first) Lang.msg(p, pre + "first");
        if (bubble) Lang.msg(p, pre + "info", BUBBLE_PLAYTIME_REWARD, BUBBLE_PLAYTIME_MINUTES);
        else Lang.msg(p, pre + "info", PLAYTIME_REWARD, PLAYTIME_MINUTES);
        Lang.msg(p, pre + "commands");
        if (bubble) plugin.bubble().entered(p, first);
        sidebar(p);
    }

    /** /lobby from survival: save everything, then go to the lobby. */
    public void leave(Player p) {
        save(p);
        boolean bubble = isBubble(p.getWorld());
        plugin.lobby().sendToLobby(p, true);
        Lang.msg(p, bubble ? "bub.surv.saved" : "surv.saved");
    }

    public void save(Player p) {
        if (!isSurvival(p.getWorld()) || plugin.devMode().isActive(p) || plugin.watch().isWatching(p)) return;
        plugin.duty().end(p, false); // never save a staff member's duty (creative) inventory
        YamlConfiguration y = new YamlConfiguration();
        Location l = plugin.bubble().tutorial().realLocation(p);
        y.set("world", l.getWorld().getName());
        y.set("x", l.getX());
        y.set("y", l.getY());
        y.set("z", l.getZ());
        y.set("yaw", (double) l.getYaw());
        y.set("pitch", (double) l.getPitch());
        y.set("inventory", Base64.getEncoder().encodeToString(ItemStack.serializeItemsAsBytes(p.getInventory().getContents())));
        y.set("health", p.getHealth());
        y.set("food", p.getFoodLevel());
        y.set("saturation", (double) p.getSaturation());
        y.set("exhaustion", (double) p.getExhaustion());
        y.set("level", p.getLevel());
        y.set("exp", (double) p.getExp());
        y.set("air", p.getRemainingAir());
        y.set("fire", p.getFireTicks());
        y.set("effects", Lobby.savedEffects(p));
        try {
            File to = file(p, isBubble(l.getWorld()));
            to.getParentFile().mkdirs();
            y.save(to);
        } catch (IOException e) {
            plugin.getLogger().severe("Could not save survival data for " + p.getName() + ": " + e.getMessage());
        }
    }

    public void saveAll() {
        for (Player p : Bukkit.getOnlinePlayers()) save(p);
    }

    private File file(Player p, boolean bubble) {
        return new File(bubble ? new File(dir, "bublina") : dir, p.getUniqueId() + ".yml");
    }

    private void sidebar(Player p) {
        Boards.survival(plugin, p);
    }

    // ---------------------------------------------------------------- events

    /** Joining always lands in the lobby, so save survival progress first (also covers crashes). */
    @EventHandler(priority = EventPriority.LOWEST)
    public void onJoin(PlayerJoinEvent e) {
        save(e.getPlayer());
    }

    /** Any way out of survival (commands, other plugins) keeps the survival inventory safe. */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onTeleportAway(PlayerTeleportEvent e) {
        World from = e.getFrom().getWorld();
        if (isSurvival(from) && !sameRealm(from, e.getTo().getWorld())) save(e.getPlayer());
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onQuit(PlayerQuitEvent e) {
        save(e.getPlayer());
    }

    /** Deaths, and coins for killing other players (once per victim every 10 minutes). */
    @EventHandler
    public void onDeath(org.bukkit.event.entity.PlayerDeathEvent e) {
        Player dead = e.getPlayer();
        if (!isSurvival(dead.getWorld())) return;
        plugin.data(dead).survDeaths++;
        Player killer = dead.getKiller();
        // Bublina Survival pays for playing time only
        if (killer == null || killer.equals(dead) || isBubble(dead.getWorld())) return;
        String key = killer.getUniqueId() + ">" + dead.getUniqueId();
        long now = System.currentTimeMillis();
        if (now - pvpCooldown.getOrDefault(key, 0L) < 600_000) return;
        pvpCooldown.put(key, now);
        plugin.data(killer).survPlayerKills++;
        plugin.jobs().bonus(killer, PVP_REWARD);
        plugin.dataStore().markDirty();
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onRespawn(PlayerRespawnEvent e) {
        World died = e.getPlayer().getWorld();
        if (!isSurvival(died)) return;
        Location r = e.getRespawnLocation();
        // a bed in the other survival doesn't count: the player would arrive with the wrong inventory
        if ((e.isBedSpawn() || e.isAnchorSpawn()) && r != null && sameRealm(died, r.getWorld())) return;
        e.setRespawnLocation(spawnOf(died));
    }

    @EventHandler
    public void onPortal(PlayerPortalEvent e) {
        Location from = e.getFrom();
        if (!isSurvival(from.getWorld())) return;
        Location to = target(from, e.getCause() == PlayerTeleportEvent.TeleportCause.NETHER_PORTAL ? PortalType.NETHER
                : e.getCause() == PlayerTeleportEvent.TeleportCause.END_PORTAL ? PortalType.ENDER : null, e.getPlayer());
        if (to == null) e.setCancelled(true);
        else e.setTo(to);
    }

    @EventHandler
    public void onEntityPortal(EntityPortalEvent e) {
        Location from = e.getFrom();
        if (!isSurvival(from.getWorld())) return;
        Location to = target(from, e.getPortalType(), null);
        if (to == null) e.setCancelled(true);
        else e.setTo(to);
    }

    /** Keep portals inside the survival worlds instead of the lobby's own nether/end. */
    private Location target(Location from, PortalType type, Player p) {
        World w = from.getWorld();
        boolean bubble = isBubble(w);
        World over = bubble ? bOverworld : overworld, under = bubble ? bNether : nether, theEnd = bubble ? bEnd : end;
        if (type == PortalType.NETHER) {
            if (w.equals(over)) return new Location(under, from.getX() / 8, from.getY(), from.getZ() / 8, from.getYaw(), from.getPitch());
            if (w.equals(under)) return new Location(over, from.getX() * 8, from.getY(), from.getZ() * 8, from.getYaw(), from.getPitch());
        } else if (type == PortalType.ENDER) {
            if (w.equals(over)) return endPlatform(theEnd);
            if (w.equals(theEnd)) {
                Location bed = p != null ? p.getRespawnLocation() : null;
                return bed != null && sameRealm(w, bed.getWorld()) ? bed : spawnOf(w);
            }
        }
        return null;
    }

    static boolean groundBelow(Location l) {
        for (int i = 0; i <= 6; i++) if (l.clone().add(0, -i, 0).getBlock().getType().isSolid()) return true;
        return false;
    }

    // ---------------------------------------------------------------- the End after the dragon

    private static final String RESET_KEY = "survival.end-reset";

    private List<String> pendingResets() {
        return plugin.getConfig().getStringList(RESET_KEY);
    }

    private void setPending(List<String> l) {
        plugin.getConfig().set(RESET_KEY, l.isEmpty() ? null : l);
        plugin.saveConfig();
    }

    /** The dragon is dead: everybody hears about it, and the End is marked to start again once it's empty. */
    @EventHandler(priority = EventPriority.MONITOR)
    public void onDragon(org.bukkit.event.entity.EntityDeathEvent e) {
        if (e.getEntityType() != org.bukkit.entity.EntityType.ENDER_DRAGON) return;
        World w = e.getEntity().getWorld();
        if (!w.getName().equals(END) && !w.getName().equals(B_END)) return;
        Player killer = e.getEntity().getKiller();
        if (killer == null) {
            // a bed, an arrow from far away: the nearest player gets the credit
            double best = Double.MAX_VALUE;
            for (Player p : w.getPlayers()) {
                double d = p.getLocation().distanceSquared(e.getEntity().getLocation());
                if (d < best) { best = d; killer = p; }
            }
        }
        String name = killer == null ? "?" : Disguise.shown(killer);
        boolean bubble = isBubble(w);
        // the killer and their party wait before they can kill the next one in this survival
        if (killer != null) {
            long until = System.currentTimeMillis() + DRAGON_COOLDOWN_MS;
            for (java.util.UUID u : plugin.parties().partyOf(killer)) plugin.getConfig().set(cooldownKey(bubble, u), until);
            plugin.saveConfig();
        }
        // only the players of that survival hear about it
        for (Player o : Bukkit.getOnlinePlayers())
            if (isSurvival(o.getWorld()) && isBubble(o.getWorld()) == bubble) Lang.msg(o, "surv.dragon.killed", name, bubble ? Lang.t(o, "bub.surv.plain") : "Survival #1");
        List<String> l = new ArrayList<>(pendingResets());
        if (!l.contains(w.getName())) l.add(w.getName());
        setPending(l);
        plugin.getLogger().info("The dragon in " + w.getName() + " is dead (" + name + "): the End resets once it's empty");
    }

    private static final long DRAGON_COOLDOWN_MS = 6 * 3600_000L;

    private static String cooldownKey(boolean bubble, java.util.UUID u) {
        return "survival.dragon-cooldown." + (bubble ? "bublina." : "survival.") + u;
    }

    /** Who killed the dragon (or was in the killer's party) can't hurt the next one for a while; they can still visit. */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onDragonHit(org.bukkit.event.entity.EntityDamageByEntityEvent e) {
        if (!(e.getEntity() instanceof org.bukkit.entity.EnderDragon || e.getEntity() instanceof org.bukkit.entity.ComplexEntityPart)) return;
        World w = e.getEntity().getWorld();
        if (!w.getName().equals(END) && !w.getName().equals(B_END)) return;
        var d = e.getDamager();
        Player p = d instanceof Player pl ? pl
                : d instanceof org.bukkit.entity.Projectile pr && pr.getShooter() instanceof Player s ? s
                : d instanceof org.bukkit.entity.TNTPrimed t && t.getSource() instanceof Player s ? s : null;
        if (p == null) return;
        long until = plugin.getConfig().getLong(cooldownKey(isBubble(w), p.getUniqueId()), 0);
        long left = until - System.currentTimeMillis();
        if (left <= 0) return;
        e.setCancelled(true);
        long minutes = left / 60_000 + 1;
        p.sendActionBar(Text.mm(Lang.t(p, "surv.dragon.cooldown", minutes / 60, minutes % 60)));
    }

    private void resetEmptyEnds() {
        List<String> l = new ArrayList<>(pendingResets());
        if (l.isEmpty()) return;
        boolean changed = false;
        for (String name : new ArrayList<>(l)) {
            World w = Bukkit.getWorld(name);
            if (w == null || !w.getPlayers().isEmpty()) continue;
            if (resetEnd(w)) {
                l.remove(name);
                changed = true;
            }
        }
        if (changed) setPending(l);
    }

    /** Unloaded, its folder gone, made again: a new End with a new dragon. */
    private boolean resetEnd(World w) {
        String name = w.getName();
        File folder = w.getWorldFolder();
        if (!folder.getName().equals(name)) {
            plugin.getLogger().warning("End reset: unexpected folder " + folder + ", left alone");
            return false;
        }
        List<Location> places = plugin.extras().placesIn(w);
        if (!Bukkit.unloadWorld(w, false)) return false;
        deleteFolder(folder);
        World fresh = create(name, World.Environment.THE_END);
        // a place in a world that is gone can't even be saved: it would stop the saving of everybody's homes
        for (Location l : places) l.setWorld(fresh);
        if (name.equals(END)) end = fresh;
        else bEnd = fresh;
        plugin.getLogger().info("The End " + name + " has been reset");
        for (Player o : Bukkit.getOnlinePlayers()) if (isSurvival(o.getWorld()) && isBubble(o.getWorld()) == name.equals(B_END)) Lang.msg(o, "surv.end.reset");
        return true;
    }

    /** At start, before the worlds load: an End that waited for its reset when the server went down goes now. */
    private void clearResetEnds() {
        List<String> l = pendingResets();
        if (l.isEmpty()) return;
        File level = new File(Bukkit.getWorldContainer(), Bukkit.getWorlds().get(0).getName());
        for (String name : l) {
            if (!name.equals(END) && !name.equals(B_END)) continue;
            deleteFolder(new File(level, "dimensions/minecraft/" + name));
            plugin.getLogger().info("The End " + name + " has been reset at start");
        }
        setPending(List.of());
    }

    private void deleteFolder(File folder) {
        if (!folder.exists()) return;
        try (java.util.stream.Stream<java.nio.file.Path> all = java.nio.file.Files.walk(folder.toPath())) {
            all.sorted(java.util.Comparator.reverseOrder()).forEach(p -> p.toFile().delete());
        } catch (IOException ex) {
            plugin.getLogger().warning("End reset: could not delete " + folder + ": " + ex.getMessage());
        }
    }

    /** The obsidian platform players arrive on in the End. */
    Location endPlatform(World end) {
        for (int x = 98; x <= 102; x++) {
            for (int z = -2; z <= 2; z++) {
                end.getBlockAt(x, 48, z).setType(Material.OBSIDIAN);
                for (int y = 49; y <= 51; y++) end.getBlockAt(x, y, z).setType(Material.AIR);
            }
        }
        return new Location(end, 100.5, 49, 0.5, 90f, 0f);
    }
}
