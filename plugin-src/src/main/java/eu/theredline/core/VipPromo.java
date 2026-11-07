package eu.theredline.core;

import org.bukkit.Bukkit;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/**
 * The launch event: the first {@code max} players who connect (logged in, without any rank yet) get VIP for
 * {@code days}. One per account and one per IP address, so alts don't eat the places. When all are given out it
 * switches itself off; /admin shows how many are gone and turns it on or off (plugins/RedlineCore/vip-promo.yml).
 */
public final class VipPromo implements Listener {
    private final RedlineCore plugin;
    private final File file;
    private final YamlConfiguration y;

    public VipPromo(RedlineCore plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "vip-promo.yml");
        this.y = YamlConfiguration.loadConfiguration(file);
        if (!file.exists()) {
            // started now: on
            y.set("enabled", true);
            y.set("max", 50);
            y.set("days", 30);
            save();
        }
    }

    public boolean enabled() {
        return y.getBoolean("enabled") && given() < max();
    }

    public int max() {
        return y.getInt("max", 50);
    }

    public int days() {
        return y.getInt("days", 30);
    }

    /** "name|uuid|ip|time" for everyone who got it, oldest first. */
    public List<String> list() {
        return y.getStringList("given");
    }

    public int given() {
        return list().size();
    }

    public void setEnabled(boolean on) {
        y.set("enabled", on);
        save();
    }

    private void save() {
        try {
            y.save(file);
        } catch (IOException e) {
            plugin.getLogger().warning("Could not save vip-promo.yml: " + e.getMessage());
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onJoin(PlayerJoinEvent e) {
        if (!enabled()) return;
        Player p = e.getPlayer();
        // waits for the login (AuthMe), up to 5 minutes
        int[] tries = {0};
        Bukkit.getScheduler().runTaskTimer(plugin, task -> {
            if (!p.isOnline() || ++tries[0] > 150 || !enabled()) {
                task.cancel();
                return;
            }
            if (!plugin.accounts().authenticated(p)) return;
            task.cancel();
            give(p);
        }, 60L, 40L);
    }

    private void give(Player p) {
        if (!enabled() || Rank.of(p) != Rank.DEFAULT) return;
        String uuid = p.getUniqueId().toString();
        String ip = p.getAddress() == null ? "?" : p.getAddress().getAddress().getHostAddress();
        for (String s : list()) {
            String[] f = s.split("\\|");
            if (f.length > 1 && f[1].equals(uuid)) return;
            if (f.length > 2 && f[2].equals(ip) && !ip.equals("?")) return;
        }
        List<String> l = new ArrayList<>(list());
        l.add(p.getName() + "|" + uuid + "|" + ip + "|" + System.currentTimeMillis());
        y.set("given", l);
        int left = max() - l.size();
        if (left <= 0) {
            y.set("enabled", false);
            plugin.getLogger().info("VIP event: all " + max() + " VIP given out, switched off");
        }
        save();
        plugin.vip().addDays("Akce VIP zdarma", p, Rank.VIP, days(), false);
        Lang.msg(p, "vippromo.got", days(), max());
        for (Player o : Bukkit.getOnlinePlayers()) Lang.msg(o, left > 0 ? "vippromo.left" : "vippromo.over", left, max());
    }
}
