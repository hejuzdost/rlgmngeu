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
 *   <li>Only where cheating wins something: survival, skyblock, the factory, Duels, BedWars, Murder Mystery,
 *       Pillars, Block Party and parkour. Not the lobby (launch pads, VIP flight), Party Games, Speed Builders or
 *       Katastrofy, which throw players about all the time. Elsewhere the player has grim.disabled.</li>
 *   <li>Launches and knock-ups from our own systems pause it a moment ({@link #exempt}).</li>
 *   <li>Its flags are only evidence: {@link CheatJudge} weighs them, leaving out lag, pushes and their echoes. What
 *       is left is in the /admin list and the report logs; the team hears of it (chat, Discord 🛡・anticheat) when
 *       it keeps coming, and gets one report when it is as good as proven.</li>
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
    private final CheatJudge judge = new CheatJudge();
    /** Moved by something else until then: movement flags mean nothing, the others still do. */
    private final Map<UUID, Long> pushedUntil = new ConcurrentHashMap<>();
    /** Sent flying by a hit or a launch this moment: Grim leaves their movement alone too. */
    private final Map<UUID, Long> launchedUntil = new ConcurrentHashMap<>();
    /** Their line (or the server) stood still a moment ago, so packets come in bunches until then. */
    private final Map<UUID, Long> lagUntil = new ConcurrentHashMap<>();
    /** When each player's game last answered Grim, which asks every tick (nanoTime). */
    private final Map<UUID, Long> lastAnswer = new ConcurrentHashMap<>();
    private final Set<UUID> gliding = ConcurrentHashMap.newKeySet();
    /** The last line in the log for each player and check, so that one second is one line. */
    private final Map<String, Long> lastLine = new ConcurrentHashMap<>();
    /** An answer this late is a hiccup (they come every 50 ms). */
    private static final long STALL_NANOS = 350_000_000L;
    private static final int BAD_PING = 400;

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
        Bukkit.getScheduler().runTaskTimer(plugin, this::watch, 2L, 2L);
        Bukkit.getScheduler().runTaskTimer(plugin, () -> judge.clean(System.currentTimeMillis()), 1200L, 1200L);
        plugin.getLogger().info("Anticheat: GrimAC " + hook.version());
    }

    private boolean on() {
        return plugin.getConfig().getBoolean("anticheat.enabled", true);
    }

    /** Where running, flying or hitting better wins something. */
    private boolean checkedWorld(World w) {
        String n = w.getName();
        return plugin.survival().isSurvival(w) || eu.theredline.core.bw.BwMap.isWorld(n) || n.startsWith("ttt_")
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

    /** They were moved by something other than their legs: movement doesn't count for a while. */
    private void pushed(Player p, long ms) {
        pushedUntil.merge(p.getUniqueId(), System.currentTimeMillis() + ms, Math::max);
    }

    /** What the network threads can't ask the server about. */
    private void watch() {
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (!checked.contains(p.getWorld().getName())) continue;
            if (p.isInsideVehicle() || p.getAllowFlight() || p.isRiptiding() || p.isDead()) pushed(p, 2000);
            if (p.isGliding()) gliding.add(p.getUniqueId());
            else gliding.remove(p.getUniqueId());
        }
    }

    // ---------------------------------------------------------------- what Grim finds (network thread)

    /** Their game answered Grim. A gap means that they, their line or the server stood still. */
    void onAnswer(UUID u) {
        long now = System.nanoTime();
        Long last = lastAnswer.put(u, now);
        if (last != null && now - last > STALL_NANOS) lagUntil.put(u, System.currentTimeMillis() + 5000);
    }

    /** Some of it is written by the player's own game: no tags for our menus, no new lines for the log. */
    private static String clean(String s, int max) {
        if (s == null) return "";
        s = s.replace('<', '‹').replaceAll("\\p{Cntrl}", " ");
        return s.length() > max ? s.substring(0, max) + "…" : s;
    }

    private boolean lags(UUID u, int ping, long now) {
        Long last = lastAnswer.get(u);
        return ping > BAD_PING || now < lagUntil.getOrDefault(u, 0L) || last != null && System.nanoTime() - last > STALL_NANOS;
    }

    /** True cancels the flag: off, not checked here, or moved by us a moment ago. */
    boolean onFlag(UUID u, String name, String worldName, String what, boolean experimental, int ping, String brand, String verbose) {
        long now = System.currentTimeMillis();
        if (!on() || !checked.contains(worldName) || now < exemptUntil.getOrDefault(u, 0L)) return true;
        // just pushed: Grim's movement prediction may judge too early, but reach or ignored knockback still count
        if (CheatJudge.kind(what) == CheatJudge.Kind.MOVE && now < launchedUntil.getOrDefault(u, 0L)) return true;
        String detail = clean(verbose, 120), client = clean(brand, 40);
        CheatJudge.Verdict v = judge.flag(u, what, detail, experimental,
                new CheatJudge.Context(lags(u, ping, now), now < pushedUntil.getOrDefault(u, 0L), gliding.contains(u)), now);
        // everything is in the log file with what was made of it, one line a second
        String key = u + "|" + what + "|" + (v.ignored() != null);
        Long line = lastLine.get(key);
        if (v.report() || line == null || now - line >= 1000) {
            lastLine.put(key, now);
            write(name + " " + what + " " + detail + " | " + (v.ignored() != null ? "nepočítá se: " + v.ignored() : "podezření " + v.percent() + " %")
                    + " | " + worldName + ", ping " + ping + " ms");
        }
        if (v.ignored() != null) return false;
        if (v.fresh()) {
            recent.addLast(new Flag(now, u, name, what, v.percent(), detail));
            while (recent.size() > 150) recent.pollFirst();
        }
        if (v.alert() || v.report()) Bukkit.getScheduler().runTask(plugin, () -> {
            if (v.alert()) {
                plugin.punishments().staff("ac.alert", l -> new Object[]{name, Lang.t(l, v.kind().key()), v.percent(), Lang.t(l, "ac.evidence", v.moments(), v.seconds(), ping)});
                return;
            }
            Player p = Bukkit.getPlayer(u);
            if (p == null) return;
            Lang.Language cs = Lang.Language.CS;
            String peak = v.peak() <= 0 || v.kind() == CheatJudge.Kind.PACKETS || v.kind() == CheatJudge.Kind.BUILD ? "" : String.format(java.util.Locale.ROOT, ", max %.2f", v.peak());
            plugin.reports().auto(p, Lang.t(cs, v.kind().key()) + ": " + Lang.t(cs, "ac.evidence", v.moments(), v.seconds(), ping) + peak
                    + " (" + what + ", " + (client.isBlank() ? "?" : client) + ")");
        });
        return false;
    }

    // ---------------------------------------------------------------- keeping it right

    @EventHandler(priority = EventPriority.MONITOR)
    public void onJoin(PlayerJoinEvent e) {
        exempt(e.getPlayer(), 5000);
        Bukkit.getScheduler().runTaskLater(plugin, () -> { if (e.getPlayer().isOnline()) apply(e.getPlayer()); }, 5L);
        // Grim's own chat alerts go to every operator at the first flag: the team hears it from us, once it means something
        Bukkit.getScheduler().runTaskLater(plugin, () -> { if (grim != null && e.getPlayer().isOnline()) grim.quiet(e.getPlayer().getUniqueId()); }, 40L);
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onWorld(PlayerChangedWorldEvent e) {
        exempt(e.getPlayer(), 3000);
        apply(e.getPlayer());
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onTeleport(PlayerTeleportEvent e) {
        exempt(e.getPlayer(), 1500);
        pushed(e.getPlayer(), 3000);
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onVelocity(PlayerVelocityEvent e) {
        // Grim knows about velocity it is sent; this covers the odd launch it might judge too early. Only movement:
        // whoever ignores knockback or hits from too far does it exactly now
        launchedUntil.put(e.getPlayer().getUniqueId(), System.currentTimeMillis() + 500);
        pushed(e.getPlayer(), 1500);
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onRespawn(org.bukkit.event.player.PlayerRespawnEvent e) {
        exempt(e.getPlayer(), 3000);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onMode(org.bukkit.event.player.PlayerGameModeChangeEvent e) {
        exempt(e.getPlayer(), 2000);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        UUID u = e.getPlayer().getUniqueId();
        exemptUntil.remove(u);
        PermissionAttachment a = attachments.remove(u);
        if (a != null) try { e.getPlayer().removeAttachment(a); } catch (IllegalArgumentException ignored) { }
        pushedUntil.remove(u);
        launchedUntil.remove(u);
        lagUntil.remove(u);
        lastAnswer.remove(u);
        gliding.remove(u);
        lastLine.keySet().removeIf(k -> k.startsWith(u + "|"));
    }

    // ---------------------------------------------------------------- the list in /admin and the log

    /** One flag that counted (kept for the admin panel and report logs); percent: how sure the evidence was by then. */
    public record Flag(long time, UUID player, String name, String check, int percent, String detail) {}

    private final Deque<Flag> recent = new java.util.concurrent.ConcurrentLinkedDeque<>();

    /** The recent flags survive restarts (plugins/RedlineCore/anticheat-recent.yml). */
    public void saveRecent() {
        org.bukkit.configuration.file.YamlConfiguration y = new org.bukkit.configuration.file.YamlConfiguration();
        java.util.List<String> lines = new java.util.ArrayList<>();
        for (Flag f : recent) lines.add(f.time() + "\t" + f.player() + "\t" + f.name() + "\t" + f.check() + "\t" + f.percent() + "\t" + f.detail());
        y.set("evidence", lines);
        try {
            y.save(new File(plugin.getDataFolder(), "anticheat-recent.yml"));
        } catch (IOException ex) {
            plugin.getLogger().warning("Could not save anticheat flags: " + ex.getMessage());
        }
    }

    private void loadRecent() {
        File f = new File(plugin.getDataFolder(), "anticheat-recent.yml");
        if (!f.exists()) return;
        for (String line : org.bukkit.configuration.file.YamlConfiguration.loadConfiguration(f).getStringList("evidence")) {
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
        judge.forgetAll();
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
        judge.forget(player);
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
