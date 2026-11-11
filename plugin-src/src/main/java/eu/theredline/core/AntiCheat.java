package eu.theredline.core;

import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.event.player.PlayerVelocityEvent;
import org.bukkit.permissions.PermissionAttachment;

import java.io.File;
import java.io.FileWriter;
import java.io.IOException;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Deque;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The anticheat: GrimAC does the checking (a full movement and combat simulation), this class decides where and
 * whether it checks, and passes what it finds on to the team.
 * <ul>
 *   <li>On and off from /admin (config anticheat.enabled), as before.</li>
 *   <li>Only where cheating wins something: survival, skyblock, the factory, Duels, BedWars, Murder Mystery, The Bridge,
 *       Pillars, Block Party and parkour. Not the lobby (launch pads, VIP flight), Party Games, Speed Builders or
 *       Katastrofy, which throw players about all the time. Elsewhere the player has grim.disabled.</li>
 *   <li>Launches and knock-ups from our own systems pause it a moment ({@link #exempt}).</li>
 *   <li>Its flags go to the team chat, Discord (🛡・anticheat), the /admin list and the report logs; a lot of them
 *       turn into an automatic report.</li>
 * </ul>
 * If Grim isn't installed, nothing is checked and a warning says so.
 */
public final class AntiCheat implements Listener {
    private final RedlineCore plugin;
    private final File log;
    /** The link to Grim (its own class, so this one loads even when Grim is missing). */
    private GrimHook grim;
    /** Names of the worlds where Grim checks (kept up to date on the main thread: flags come on network threads). */
    private volatile Set<String> checked = Set.of();
    private final Map<UUID, Long> exemptUntil = new ConcurrentHashMap<>();
    private final Map<UUID, PermissionAttachment> attachments = new ConcurrentHashMap<>();
    private final Map<String, Long> lastAlert = new ConcurrentHashMap<>();
    private final Set<String> reported = ConcurrentHashMap.newKeySet();

    public AntiCheat(RedlineCore plugin) {
        this.plugin = plugin;
        this.log = new File(plugin.getDataFolder(), "anticheat.log");
    }

    public void start() {
        plugin.getConfig().addDefault("anticheat.enabled", true);
        loadRecent();
        if (!Bukkit.getPluginManager().isPluginEnabled("GrimAC")) {
            plugin.getLogger().warning("GrimAC is not installed: the anticheat is off");
            return;
        }
        GrimHook.start(plugin, this);
    }

    /** Grim is ready (main thread). */
    void hooked(GrimHook hook) {
        grim = hook;
        refresh();
        Bukkit.getScheduler().runTaskTimer(plugin, this::refresh, 40L, 40L);
        plugin.getLogger().info("Anticheat: GrimAC " + hook.version());
    }

    private boolean on() {
        return plugin.getConfig().getBoolean("anticheat.enabled", true);
    }

    /** Where running, flying or hitting better wins something. */
    private boolean checkedWorld(World w) {
        String n = w.getName();
        return plugin.survival().isSurvival(w) || eu.theredline.core.bw.BwMap.isWorld(n) || n.startsWith("ttt_") || eu.theredline.core.br.Bridge.isWorld(n)
                || plugin.skyblock().isSkyblock(w) || plugin.parkour().isCourseWorld(w) || plugin.duels().isWorld(w) || eu.theredline.core.pl.Pillars.isWorld(n)
                || BlockParty.isWorld(n) || plugin.tycoon().isTycoon(w);
    }

    /** Should Grim check this player right now? */
    private boolean wanted(Player p) {
        return on() && checked.contains(p.getWorld().getName()) && !plugin.duty().isOnDuty(p) && !plugin.devMode().isActive(p)
                && !plugin.buildMode().isActive(p) && !plugin.mapEdits().isActive(p);
    }

    /** The worlds again, and grim.disabled for everyone who shouldn't be checked where they are. */
    private void refresh() {
        Set<String> s = new HashSet<>();
        for (World w : Bukkit.getWorlds()) if (checkedWorld(w)) s.add(w.getName());
        checked = Set.copyOf(s);
        for (Player p : Bukkit.getOnlinePlayers()) apply(p);
    }

    private void apply(Player p) {
        if (grim == null) return;
        boolean off = !wanted(p);
        PermissionAttachment a = attachments.computeIfAbsent(p.getUniqueId(), u -> p.addAttachment(plugin));
        Boolean now = a.getPermissions().get("grim.disabled");
        if (now != null && now == off) return;
        a.setPermission("grim.disabled", off);
        grim.updatePermissions(p.getUniqueId());
    }

    /** Other systems that move a player in ways the checks can't know (launches, knock-ups) pause it a while. */
    public void exempt(Player p, long ms) {
        exemptUntil.merge(p.getUniqueId(), System.currentTimeMillis() + ms, Math::max);
    }

    // ---------------------------------------------------------------- what Grim finds (network thread)

    /** True cancels the flag: off, not checked here, or moved by us a moment ago. */
    boolean onFlag(UUID u, String name, String worldName, String what, int vl, String verbose) {
        if (!on() || !checked.contains(worldName) || System.currentTimeMillis() < exemptUntil.getOrDefault(u, 0L)) return true;
        String detail = verbose == null ? "" : verbose.length() > 120 ? verbose.substring(0, 120) + "…" : verbose;
        long now = System.currentTimeMillis();
        recent.addLast(new Flag(now, u, name, what, vl, detail));
        while (recent.size() > 150) recent.pollFirst();
        write(name + " " + what + " (VL " + vl + ") " + detail);
        // the team hears about it once every few seconds per check, a lot of it becomes a report
        String key = u + "|" + what;
        Long last = lastAlert.get(key);
        boolean alert = vl >= 3 && (last == null || now - last > 8000);
        boolean report = vl >= 15 && reported.add(key);
        if (alert) lastAlert.put(key, now);
        if (alert || report) Bukkit.getScheduler().runTask(plugin, () -> {
            if (alert) plugin.punishments().staff("ac.alert", l -> new Object[]{name, what, vl, detail});
            Player p = Bukkit.getPlayer(u);
            if (report && p != null) plugin.reports().auto(p, "AntiCheat (Grim): " + what + " VL " + vl);
        });
        return false;
    }

    // ---------------------------------------------------------------- keeping it right

    @EventHandler(priority = EventPriority.MONITOR)
    public void onJoin(PlayerJoinEvent e) {
        Bukkit.getScheduler().runTaskLater(plugin, () -> { if (e.getPlayer().isOnline()) apply(e.getPlayer()); }, 5L);
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onWorld(PlayerChangedWorldEvent e) {
        exempt(e.getPlayer(), 3000);
        apply(e.getPlayer());
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onTeleport(PlayerTeleportEvent e) {
        exempt(e.getPlayer(), 1500);
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onVelocity(PlayerVelocityEvent e) {
        // Grim knows about velocity it is sent; this covers the odd launch it might judge too early
        exempt(e.getPlayer(), 500);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        UUID u = e.getPlayer().getUniqueId();
        exemptUntil.remove(u);
        PermissionAttachment a = attachments.remove(u);
        if (a != null) try { e.getPlayer().removeAttachment(a); } catch (IllegalArgumentException ignored) { }
        lastAlert.keySet().removeIf(k -> k.startsWith(u + "|"));
    }

    // ---------------------------------------------------------------- the list in /admin and the log

    /** One anticheat flag (kept for the admin panel and report logs). */
    public record Flag(long time, UUID player, String name, String check, int vl, String detail) {}

    private final Deque<Flag> recent = new java.util.concurrent.ConcurrentLinkedDeque<>();

    /** The recent flags survive restarts (plugins/RedlineCore/anticheat-recent.yml). */
    public void saveRecent() {
        org.bukkit.configuration.file.YamlConfiguration y = new org.bukkit.configuration.file.YamlConfiguration();
        java.util.List<String> lines = new java.util.ArrayList<>();
        for (Flag f : recent) lines.add(f.time() + "\t" + f.player() + "\t" + f.name() + "\t" + f.check() + "\t" + f.vl() + "\t" + f.detail());
        y.set("flags", lines);
        try {
            y.save(new File(plugin.getDataFolder(), "anticheat-recent.yml"));
        } catch (IOException ex) {
            plugin.getLogger().warning("Could not save anticheat flags: " + ex.getMessage());
        }
    }

    private void loadRecent() {
        File f = new File(plugin.getDataFolder(), "anticheat-recent.yml");
        if (!f.exists()) return;
        for (String line : org.bukkit.configuration.file.YamlConfiguration.loadConfiguration(f).getStringList("flags")) {
            String[] p = line.split("\t", 6);
            if (p.length < 6) continue;
            try {
                recent.addLast(new Flag(Long.parseLong(p[0]), UUID.fromString(p[1]), p[2], p[3], Integer.parseInt(p[4]), p[5]));
            } catch (IllegalArgumentException ignored) {
            }
        }
    }

    public java.util.Collection<Flag> recent() {
        return recent;
    }

    public java.util.List<Flag> recentFor(UUID u) {
        return recent.stream().filter(f -> f.player().equals(u)).toList();
    }

    /** Everything goes: the menu's list and the log file. */
    public void clearLogs() {
        recent.clear();
        reported.clear();
        saveRecent();
        try (FileWriter w = new FileWriter(log, false)) {
            w.write("");
        } catch (IOException ex) {
            plugin.getLogger().warning("Could not clear anticheat.log: " + ex.getMessage());
        }
    }

    /** One player's records go, from the list and from the log file. */
    public void clearLogs(UUID player, String name) {
        recent.removeIf(f -> f.player().equals(player));
        reported.removeIf(k -> k.startsWith(player + "|"));
        saveRecent();
        if (!log.isFile()) return;
        try {
            String mark = "] " + name + " ";
            java.util.List<String> keep = new java.util.ArrayList<>();
            for (String line : java.nio.file.Files.readAllLines(log.toPath())) if (!line.contains(mark)) keep.add(line);
            java.nio.file.Files.write(log.toPath(), keep);
        } catch (IOException ex) {
            plugin.getLogger().warning("Could not clean anticheat.log: " + ex.getMessage());
        }
    }

    private synchronized void write(String line) {
        try (FileWriter w = new FileWriter(log, true)) {
            w.write("[" + new SimpleDateFormat("dd.MM.yyyy HH:mm:ss").format(new Date()) + "] " + line + "\n");
        } catch (IOException ex) {
            // the list in /admin still has it
        }
    }
}
