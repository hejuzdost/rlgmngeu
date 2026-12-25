package eu.theredline.core;

import net.dv8tion.jda.api.EmbedBuilder;
import net.dv8tion.jda.api.entities.MessageEmbed;
import net.dv8tion.jda.api.utils.MarkdownSanitizer;
import org.bukkit.Bukkit;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;

import java.io.File;
import java.io.IOException;
import java.time.LocalDate;
import java.time.temporal.IsoFields;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * This week in numbers: who came, what was played, where the coins went, and what the team did. Sent to the admins
 * when a new week starts (or at the first start after that); the team's part can be asked for any time from Discord.
 */
public final class WeeklyStats implements Listener {
    private static final Set<String> NOT_STAFF = Set.of(Reports.AUTO, "AntiCheat", "AutoMod", "Console", "CONSOLE", "Server", "Discord");
    private static final int PUNISH = 0, REPORTS = 1, TICKETS = 2, DUTY = 3;

    private final RedlineCore plugin;
    private final File file;
    private String week;
    private int newPlayers, peak, lastWeekPlayers;
    private long minutes, minted, burned;
    private int bans, mutes, warns, kicks, reportsIn, reportsDone;
    private final Set<String> seen = new HashSet<>();
    private final Map<String, Integer> games = new HashMap<>();
    private final Map<String, int[]> staff = new HashMap<>();
    private int ticks;

    public WeeklyStats(RedlineCore plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "weekly-stats.yml");
    }

    private static String thisWeek() {
        LocalDate d = LocalDate.now();
        return d.get(IsoFields.WEEK_BASED_YEAR) + "-W" + d.get(IsoFields.WEEK_OF_WEEK_BASED_YEAR);
    }

    public void start() {
        load();
        Bukkit.getScheduler().runTaskTimer(plugin, this::minute, 20L * 60, 20L * 60);
    }

    // ---------------------------------------------------------------- what happened

    public synchronized void minted(long n) { minted += n; }
    public synchronized void burned(long n) { burned += n; }
    public synchronized void game(String name) { games.merge(name, 1, Integer::sum); }
    public synchronized void reportIn() { reportsIn++; }

    public synchronized void reportDone(String by) {
        reportsDone++;
        add(by, REPORTS);
    }

    public synchronized void ticket(String by) {
        add(by, TICKETS);
    }

    public synchronized void punished(String kind, String by) {
        switch (kind) {
            case "ban" -> bans++;
            case "mute" -> mutes++;
            case "warn" -> warns++;
            default -> kicks++;
        }
        add(by, PUNISH);
    }

    private void add(String by, int what) {
        if (!isPerson(by)) return;
        staff.computeIfAbsent(by, k -> new int[4])[what]++;
        plugin.staffActivity().add(by, what == REPORTS ? StaffActivity.REPORTS : what == TICKETS ? StaffActivity.TICKETS : StaffActivity.PUNISH);
    }

    /** A team member, not the server itself. */
    static boolean isPerson(String by) {
        return by != null && !NOT_STAFF.contains(by);
    }

    /** Name -> punishments, reports, tickets, minutes on duty so far this week. */
    synchronized Map<String, int[]> thisWeeksStaff() {
        Map<String, int[]> out = new HashMap<>();
        if (thisWeek().equals(week)) staff.forEach((k, v) -> out.put(k, v.clone()));
        return out;
    }

    @EventHandler
    public synchronized void onJoin(PlayerJoinEvent e) {
        Player p = e.getPlayer();
        seen.add(p.getUniqueId().toString());
        if (!p.hasPlayedBefore()) newPlayers++;
    }

    private synchronized void minute() {
        List<Player> online = new ArrayList<>(Bukkit.getOnlinePlayers());
        int shown = 0;
        for (Player p : online) {
            if (plugin.duty().isOnDuty(p)) staff.computeIfAbsent(p.getName(), k -> new int[4])[DUTY]++;
            if (!plugin.duty().invisible(p)) shown++;
        }
        peak = Math.max(peak, shown);
        minutes += shown;
        // the bot may not be connected yet: the week waits for it
        DiscordBot bot = plugin.discord();
        if (!thisWeek().equals(week) && bot != null && bot.ready) {
            bot.adminEmbed(digest());
            lastWeekPlayers = seen.size();
            reset();
            save();
        } else if (++ticks % 5 == 0) save();
    }

    private void reset() {
        week = thisWeek();
        newPlayers = peak = bans = mutes = warns = kicks = reportsIn = reportsDone = 0;
        minutes = minted = burned = 0;
        seen.clear();
        games.clear();
        staff.clear();
    }

    // ---------------------------------------------------------------- what is told

    private MessageEmbed digest() {
        String change = lastWeekPlayers == 0 ? "" : " (minulý týden " + lastWeekPlayers + ")";
        EmbedBuilder eb = DiscordBot.card("📅 Týdenní přehled " + week)
                .addField("👥 Hráči", seen.size() + " různých" + change + "\n" + newPlayers + " nových\nŠpička online: " + peak + "\nOdehráno: " + minutes / 60 + " h", true)
                .addField("🔨 Tresty", bans + " banů\n" + mutes + " mute\n" + warns + " varování\n" + kicks + " kicků", true)
                .addField("🚩 Reporty", reportsIn + " přišlo\n" + reportsDone + " vyřízeno", true)
                .addField("💰 Coiny", "Přibylo: " + Text.fmt(minted) + "\nUbylo: " + Text.fmt(Math.max(0, burned)) + "\nRozdíl: " + (minted >= burned ? "+" : "-") + Text.fmt(Math.abs(minted - burned)), true);
        List<Map.Entry<String, Integer>> top = new ArrayList<>(games.entrySet());
        top.sort((a, b) -> b.getValue() - a.getValue());
        StringBuilder g = new StringBuilder();
        for (Map.Entry<String, Integer> e : top) g.append(MarkdownSanitizer.escape(e.getKey())).append(": ").append(e.getValue()).append(" kol\n");
        eb.addField("🎮 Hry", g.length() == 0 ? "Nic se nehrálo." : g.toString(), true);
        eb.addField("🛠 Tým", teamLines(), false);
        return eb.build();
    }

    /** The team's week so far, from Discord's admin menu. */
    public synchronized MessageEmbed teamEmbed() {
        return DiscordBot.card("🛠 Práce týmu, " + week).setDescription(teamLines()).setFooter("Počítá se od pondělí, hráč musí být ve službě, aby se počítal čas.").build();
    }

    private String teamLines() {
        if (staff.isEmpty()) return "Tenhle týden zatím nikdo nic.";
        List<Map.Entry<String, int[]>> all = new ArrayList<>(staff.entrySet());
        all.sort((a, b) -> score(b.getValue()) - score(a.getValue()));
        StringBuilder sb = new StringBuilder();
        for (Map.Entry<String, int[]> e : all) {
            int[] v = e.getValue();
            sb.append("**").append(MarkdownSanitizer.escape(e.getKey())).append("**: ").append(v[REPORTS]).append(" reportů, ").append(v[TICKETS]).append(" ticketů, ")
                    .append(v[PUNISH]).append(" trestů, ").append(v[DUTY] / 60).append(" h ").append(v[DUTY] % 60).append(" min ve službě\n");
        }
        return sb.length() > 1000 ? sb.substring(0, 1000) + "…" : sb.toString();
    }

    private static int score(int[] v) {
        return v[REPORTS] * 3 + v[TICKETS] * 3 + v[PUNISH] + v[DUTY] / 30;
    }

    // ---------------------------------------------------------------- the file

    private synchronized void load() {
        YamlConfiguration y = YamlConfiguration.loadConfiguration(file);
        week = y.getString("week", thisWeek());
        newPlayers = y.getInt("new");
        peak = y.getInt("peak");
        lastWeekPlayers = y.getInt("last-week");
        minutes = y.getLong("minutes");
        minted = y.getLong("minted");
        burned = y.getLong("burned");
        bans = y.getInt("bans");
        mutes = y.getInt("mutes");
        warns = y.getInt("warns");
        kicks = y.getInt("kicks");
        reportsIn = y.getInt("reports-in");
        reportsDone = y.getInt("reports-done");
        seen.addAll(y.getStringList("seen"));
        ConfigurationSection g = y.getConfigurationSection("games");
        if (g != null) for (String k : g.getKeys(false)) games.put(k, g.getInt(k));
        ConfigurationSection s = y.getConfigurationSection("staff");
        if (s != null) for (String k : s.getKeys(false)) {
            List<Integer> v = s.getIntegerList(k);
            int[] a = new int[4];
            for (int i = 0; i < 4 && i < v.size(); i++) a[i] = v.get(i);
            staff.put(k, a);
        }
    }

    public synchronized void save() {
        if (week == null) return;
        YamlConfiguration y = new YamlConfiguration();
        y.set("week", week);
        y.set("new", newPlayers);
        y.set("peak", peak);
        y.set("last-week", lastWeekPlayers);
        y.set("minutes", minutes);
        y.set("minted", minted);
        y.set("burned", burned);
        y.set("bans", bans);
        y.set("mutes", mutes);
        y.set("warns", warns);
        y.set("kicks", kicks);
        y.set("reports-in", reportsIn);
        y.set("reports-done", reportsDone);
        y.set("seen", new ArrayList<>(seen));
        games.forEach((k, v) -> y.set("games." + k, v));
        staff.forEach((k, v) -> y.set("staff." + k, List.of(v[0], v[1], v[2], v[3])));
        try {
            y.save(file);
        } catch (IOException e) {
            plugin.getLogger().warning("Could not save " + file.getName() + ": " + e.getMessage());
        }
    }
}
