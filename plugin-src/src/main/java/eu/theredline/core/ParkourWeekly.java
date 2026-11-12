package eu.theredline.core;

import org.bukkit.Bukkit;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;

import java.io.File;
import java.io.IOException;
import java.time.LocalDate;
import java.time.temporal.IsoFields;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * The weekly parkour speedrun: every finish counts towards this week's best time on each course.
 * When a new week starts (Monday), the top three of each course get coins - also when offline -
 * and the results are announced.
 */
public final class ParkourWeekly {
    private static final long[] PRIZE = {1000, 500, 250};

    private final RedlineCore plugin;
    private final File file;
    private String week;
    private final Map<Parkour.Kind, Map<UUID, Long>> best = new EnumMap<>(Parkour.Kind.class);

    public ParkourWeekly(RedlineCore plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "parkour2-weekly.yml");
        for (Parkour.Kind k : Parkour.Kind.values()) best.put(k, new HashMap<>());
    }

    private static String thisWeek() {
        LocalDate d = LocalDate.now();
        return d.get(IsoFields.WEEK_BASED_YEAR) + "-W" + d.get(IsoFields.WEEK_OF_WEEK_BASED_YEAR);
    }

    public void start() {
        YamlConfiguration y = YamlConfiguration.loadConfiguration(file);
        week = y.getString("week", thisWeek());
        for (Parkour.Kind k : Parkour.Kind.values()) {
            ConfigurationSection s = y.getConfigurationSection(k.name().toLowerCase());
            if (s == null) continue;
            for (String u : s.getKeys(false)) {
                try {
                    best.get(k).put(UUID.fromString(u), s.getLong(u));
                } catch (IllegalArgumentException ignored) {
                }
            }
        }
        Bukkit.getScheduler().runTaskTimer(plugin, this::checkWeek, 20L * 30, 20L * 60);
    }

    private void save() {
        YamlConfiguration y = new YamlConfiguration();
        y.set("week", week);
        best.forEach((k, m) -> m.forEach((u, ms) -> y.set(k.name().toLowerCase() + "." + u, ms)));
        try {
            y.save(file);
        } catch (IOException ex) {
            plugin.getLogger().warning("Could not save " + file.getName() + ": " + ex.getMessage());
        }
    }

    /** A finished run; returns the player's place this week on that course (1 = leading). */
    public int record(Player p, Parkour.Kind k, long ms) {
        Map<UUID, Long> m = best.get(k);
        Long old = m.get(p.getUniqueId());
        if (old == null || ms < old) {
            m.put(p.getUniqueId(), ms);
            save();
        }
        return place(p.getUniqueId(), k);
    }

    public int place(UUID u, Parkour.Kind k) {
        Long mine = best.get(k).get(u);
        if (mine == null) return 0;
        int place = 1;
        for (long t : best.get(k).values()) if (t < mine) place++;
        return place;
    }

    public Long best(UUID u, Parkour.Kind k) {
        return best.get(k).get(u);
    }

    /** The current top three of a course, fastest first. */
    public List<Map.Entry<UUID, Long>> top(Parkour.Kind k) {
        List<Map.Entry<UUID, Long>> l = new ArrayList<>(best.get(k).entrySet());
        l.sort(Map.Entry.comparingByValue());
        return l.subList(0, Math.min(3, l.size()));
    }

    private void checkWeek() {
        String now = thisWeek();
        if (now.equals(week)) return;
        // the week is over: pay the winners of every course and start a fresh ranking
        for (Parkour.Kind k : Parkour.Kind.values()) {
            List<Map.Entry<UUID, Long>> top = top(k);
            for (int i = 0; i < top.size(); i++) {
                UUID u = top.get(i).getKey();
                PlayerData d = plugin.dataStore().get(u);
                d.coins += PRIZE[i];
                String name = d.name == null || d.name.isEmpty() ? "?" : d.name;
                int place = i + 1;
                long ms = top.get(i).getValue();
                for (Player o : hub()) Lang.msg(o, "pk.weekly.winner", place, name, Lang.t(o, k.key()), Parkour.time(ms), Text.fmt(PRIZE[place - 1]));
                Player online = Bukkit.getPlayer(u);
                if (online != null) plugin.lobby().refreshSidebar(online);
            }
            best.get(k).clear();
        }
        plugin.dataStore().markDirty();
        week = now;
        save();
        for (Player o : hub()) Lang.msg(o, "pk.weekly.new");
    }

    /** Who hears about the weekly parkour: the hub and whoever is on a course. */
    private java.util.List<Player> hub() {
        java.util.List<Player> l = new java.util.ArrayList<>(plugin.gameLobby().inZone("lobby"));
        l.addAll(plugin.gameLobby().inZone("parkour"));
        return l;
    }
}
