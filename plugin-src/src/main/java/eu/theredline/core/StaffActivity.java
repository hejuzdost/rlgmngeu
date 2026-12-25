package eu.theredline.core;

import org.bukkit.Bukkit;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;

import java.io.BufferedReader;
import java.io.File;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.GZIPInputStream;

/**
 * What each team member did on each of the last 30 days: minutes played (and how many of them AFK), minutes on duty,
 * reports, tickets and punishments. Shown in /admin -> Team (StaffTeam). Kept by name, as reports and punishments are.
 * The first start fills in the past from what the server still knows: the server logs, reports.yml, this week's stats.
 */
public final class StaffActivity {
    static final int PLAY = 0, AFK = 1, DUTY = 2, REPORTS = 3, TICKETS = 4, PUNISH = 5;
    private static final int KINDS = 6;
    static final int DAYS = 30;
    /** Nothing done for this long: the minute counts as AFK. */
    private static final long AFK_AFTER_MS = 5 * 60_000L;

    private final RedlineCore plugin;
    private final File file;
    private final Map<String, TreeMap<LocalDate, int[]>> staff = new HashMap<>();
    private boolean seeded, dirty;
    private int ticks;

    public StaffActivity(RedlineCore plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "staff-activity.yml");
    }

    public void start() {
        load();
        if (!seeded) seed();
        Bukkit.getScheduler().runTaskTimer(plugin, this::minute, 20L * 60, 20L * 60);
    }

    private static String key(String name) {
        return name.toLowerCase(Locale.ROOT);
    }

    /** The team: everybody whose saved rank is a builder or higher. */
    static boolean isTeam(PlayerData d) {
        return Rank.of(d.rank).level >= Rank.BUILDER.level;
    }

    // ---------------------------------------------------------------- counting

    /** One more report, ticket or punishment today (also called from Discord's threads). */
    synchronized void add(String name, int what) {
        add(name, LocalDate.now(), what, 1);
    }

    private void add(String name, LocalDate day, int what, int n) {
        if (n <= 0) return;
        staff.computeIfAbsent(key(name), k -> new TreeMap<>()).computeIfAbsent(day, k -> new int[KINDS])[what] += n;
        dirty = true;
    }

    private synchronized void minute() {
        LocalDate today = LocalDate.now();
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (Rank.of(p).level < Rank.BUILDER.level) continue;
            add(p.getName(), today, PLAY, 1);
            if (plugin.afk().isJail(p.getWorld()) || plugin.afk().idleMillis(p) >= AFK_AFTER_MS) add(p.getName(), today, AFK, 1);
            if (plugin.duty().isOnDuty(p)) add(p.getName(), today, DUTY, 1);
        }
        if (++ticks % 5 == 0) save();
    }

    // ---------------------------------------------------------------- reading

    synchronized int[] day(String name, LocalDate day) {
        TreeMap<LocalDate, int[]> m = staff.get(key(name));
        int[] v = m == null ? null : m.get(day);
        return v == null ? new int[KINDS] : v.clone();
    }

    /** The last {@code days} days together, today included. */
    synchronized int[] sum(String name, int days) {
        int[] out = new int[KINDS];
        TreeMap<LocalDate, int[]> m = staff.get(key(name));
        if (m != null) for (int[] v : m.tailMap(LocalDate.now().minusDays(days - 1L), true).values())
            for (int i = 0; i < KINDS; i++) out[i] += v[i];
        return out;
    }

    /** On how many of the last 30 days they really played: 10 minutes or more, without the AFK ones. */
    synchronized int activeDays(String name) {
        TreeMap<LocalDate, int[]> m = staff.get(key(name));
        if (m == null) return 0;
        return (int) m.tailMap(LocalDate.now().minusDays(DAYS - 1L), true).values().stream().filter(v -> v[PLAY] - v[AFK] >= 10).count();
    }

    // ---------------------------------------------------------------- the file

    /** One line per person and day: "name|2026-12-25|play,afk,duty,reports,tickets,punishments". */
    private synchronized void load() {
        YamlConfiguration y = YamlConfiguration.loadConfiguration(file);
        seeded = y.getBoolean("seeded");
        for (String s : y.getStringList("days")) {
            try {
                String[] parts = s.split("\\|");
                String[] nums = parts[2].split(",");
                int[] v = new int[KINDS];
                for (int i = 0; i < KINDS && i < nums.length; i++) v[i] = Integer.parseInt(nums[i]);
                staff.computeIfAbsent(parts[0], k -> new TreeMap<>()).put(LocalDate.parse(parts[1]), v);
            } catch (RuntimeException e) {
                plugin.getLogger().warning("staff-activity.yml: skipping the line " + s);
            }
        }
    }

    public synchronized void save() {
        if (!dirty) return;
        LocalDate oldest = LocalDate.now().minusDays(DAYS);
        List<String> lines = new ArrayList<>();
        staff.values().forEach(m -> m.headMap(oldest, false).clear());
        staff.values().removeIf(Map::isEmpty);
        staff.forEach((name, m) -> m.forEach((day, v) -> {
            StringBuilder sb = new StringBuilder(name).append('|').append(day).append('|');
            for (int i = 0; i < KINDS; i++) sb.append(i == 0 ? "" : ",").append(v[i]);
            lines.add(sb.toString());
        }));
        YamlConfiguration y = new YamlConfiguration();
        y.set("seeded", seeded);
        y.set("days", lines);
        try {
            y.save(file);
            dirty = false;
        } catch (IOException e) {
            plugin.getLogger().warning("Could not save " + file.getName() + ": " + e.getMessage());
        }
    }

    // ---------------------------------------------------------------- the past, once

    private record Old(String name, LocalDate day, int what, int n) {}

    /**
     * The first start: closed reports by their time, this week's tickets, punishments and duty (put on Monday, the
     * days are not known) and the time played from the server logs. The logs are read off the main thread and
     * everything is added at once, so a stop in the middle just means it is all done again at the next start.
     */
    private void seed() {
        LocalDate from = LocalDate.now().minusDays(DAYS - 1L), monday = LocalDate.now().with(DayOfWeek.MONDAY);
        List<Old> old = new ArrayList<>();
        for (Reports.Report r : plugin.reports().closed()) {
            LocalDate day = Instant.ofEpochMilli(r.closedAt()).atZone(ZoneId.systemDefault()).toLocalDate();
            if (!day.isBefore(from) && WeeklyStats.isPerson(r.handledBy)) old.add(new Old(r.handledBy, day, REPORTS, 1));
        }
        plugin.weekly().thisWeeksStaff().forEach((name, v) -> {
            old.add(new Old(name, monday, PUNISH, v[0]));
            old.add(new Old(name, monday, TICKETS, v[2]));
            old.add(new Old(name, monday, DUTY, v[3]));
        });
        Set<String> names = new HashSet<>();
        for (PlayerData d : plugin.dataStore().all().values()) if (isTeam(d) && d.name != null && !d.name.isEmpty()) names.add(key(d.name));
        File logs = new File(Bukkit.getWorldContainer(), "logs");
        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
            try {
                readLogs(logs, names, from).forEach((name, days) -> days.forEach((day, secs) -> old.add(new Old(name, day, PLAY, (int) (secs / 60)))));
            } catch (IOException | RuntimeException e) {
                plugin.getLogger().warning("Staff activity: could not read the old logs: " + e);
            }
            Bukkit.getScheduler().runTask(plugin, () -> {
                synchronized (this) {
                    for (Old o : old) add(o.name(), o.day(), o.what(), o.n());
                    seeded = true;
                    dirty = true;
                    save();
                }
            });
        });
    }

    private static final Pattern FILE = Pattern.compile("(\\d{4}-\\d\\d-\\d\\d)-(\\d+)\\.log\\.gz");
    private static final Pattern LINE = Pattern.compile("^\\[(\\d\\d):(\\d\\d):(\\d\\d)] \\[[^]]*/INFO]: (.*)$");
    private static final Pattern LOGIN = Pattern.compile("^([^\\s\\[]+)\\[/?[^]]*] logged in with entity id .*");
    private static final Pattern QUIT = Pattern.compile("^(\\S+) lost connection: .*");

    /** Name -> day -> seconds online, from the finished logs (the running one belongs to this start: counted live). */
    static Map<String, Map<LocalDate, Long>> readLogs(File dir, Set<String> names, LocalDate from) throws IOException {
        record Log(File file, LocalDate day, int n) {}
        List<Log> logs = new ArrayList<>();
        File[] files = dir.listFiles();
        if (files != null) for (File f : files) {
            Matcher m = FILE.matcher(f.getName());
            // one day more: a session may have started before midnight
            if (m.matches() && !LocalDate.parse(m.group(1)).isBefore(from.minusDays(1))) logs.add(new Log(f, LocalDate.parse(m.group(1)), Integer.parseInt(m.group(2))));
        }
        logs.sort(Comparator.comparing(Log::day).thenComparingInt(Log::n));
        Map<String, Map<LocalDate, Long>> out = new HashMap<>();
        Map<String, LocalDateTime> open = new HashMap<>();
        LocalDateTime last = null; // the last line of the file before
        for (Log log : logs) {
            LocalDateTime now = last;
            LocalDate day = log.day();
            int before = -1;
            try (BufferedReader in = new BufferedReader(new InputStreamReader(new GZIPInputStream(Files.newInputStream(log.file().toPath())), StandardCharsets.ISO_8859_1))) {
                for (String s; (s = in.readLine()) != null; ) {
                    Matcher m = LINE.matcher(s);
                    if (!m.matches()) continue;
                    int sec = Integer.parseInt(m.group(1)) * 3600 + Integer.parseInt(m.group(2)) * 60 + Integer.parseInt(m.group(3));
                    if (sec + 3600 < before) day = day.plusDays(1); // past midnight in the same file
                    before = sec;
                    now = day.atStartOfDay().plusSeconds(sec);
                    String text = m.group(4);
                    if (text.startsWith("Starting minecraft server")) {
                        // whoever is still open was cut off by a crash: online until the log before ended
                        for (Map.Entry<String, LocalDateTime> e : open.entrySet()) session(out, e.getKey(), e.getValue(), last, from);
                        open.clear();
                        continue;
                    }
                    Matcher j = LOGIN.matcher(text);
                    if (j.matches()) {
                        String name = key(j.group(1));
                        if (!names.contains(name)) continue;
                        LocalDateTime since = open.put(name, now);
                        if (since != null) session(out, name, since, now, from);
                        continue;
                    }
                    Matcher q = QUIT.matcher(text);
                    if (!q.matches()) continue;
                    LocalDateTime since = open.remove(key(q.group(1)));
                    if (since != null) session(out, key(q.group(1)), since, now, from);
                }
            } catch (IOException e) {
                // one broken archive (a crash while it was written): the others still count
                continue;
            }
            last = now;
        }
        for (Map.Entry<String, LocalDateTime> e : open.entrySet()) session(out, e.getKey(), e.getValue(), last, from);
        return out;
    }

    /** Shares the time from {@code a} to {@code b} out among the days it covers. */
    private static void session(Map<String, Map<LocalDate, Long>> out, String name, LocalDateTime a, LocalDateTime b, LocalDate from) {
        while (b != null && a.isBefore(b)) {
            LocalDateTime midnight = a.toLocalDate().plusDays(1).atStartOfDay(), end = midnight.isBefore(b) ? midnight : b;
            if (!a.toLocalDate().isBefore(from)) out.computeIfAbsent(name, k -> new HashMap<>()).merge(a.toLocalDate(), ChronoUnit.SECONDS.between(a, end), Long::sum);
            a = end;
        }
    }
}
