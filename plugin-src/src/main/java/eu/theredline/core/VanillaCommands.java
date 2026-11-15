package eu.theredline.core;

import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;
import org.bukkit.inventory.ItemStack;

import java.util.Locale;

/**
 * The everyday admin commands with our own messages instead of Minecraft's English ones: /tp, /weather,
 * /time, /gamemode (/gm, /gmc...), /day, /night, /kill, /give and /heal. The founder only: the team works through
 * /admin and staff mode, and every other command of Minecraft is closed to them (see onRawCommand).
 */
public final class VanillaCommands implements Listener {
    private final RedlineCore plugin;

    public VanillaCommands(RedlineCore plugin) {
        this.plugin = plugin;
    }

    /** Minecraft's own commands everyone may use (its /msg, /tell and /w are replaced by PrivateMessages). */
    private static final java.util.Set<String> FREE = java.util.Set.of("list", "trigger", "teammsg", "tm");

    /** What a builder may use while building (build mode, map edits): the time and weather of that world, their own game mode, /tp to coordinates. */
    static final java.util.Set<String> BUILD = java.util.Set.of("tp", "teleport", "time", "day", "night", "weather", "gamemode", "gm", "gmc", "gms", "gma", "gmsp");

    /** Only the founder (and the console) use Minecraft's and Bukkit's commands. */
    static boolean founder(Player p) {
        return Rank.of(p) == Rank.FOUNDER;
    }

    /**
     * The team punishes only through /admin (the menu with its reasons and lengths, everything logged), so
     * /ban, /ban-ip, /kick, /pardon and every other command of Minecraft and Bukkit itself (/kill, /give, /op,
     * /effect, /plugins...) are closed to everyone but the founder, ops included.
     */
    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onRawCommand(PlayerCommandPreprocessEvent e) {
        Player p = e.getPlayer();
        String label = e.getMessage().substring(1).trim().split("\s+")[0].toLowerCase(Locale.ROOT);
        if (label.isEmpty()) return;
        String bare = label.contains(":") ? label.substring(label.indexOf(':') + 1) : label;
        if (bare.equals("restart")) {
            e.setCancelled(true);
            if (Rank.level(p) >= Rank.ADMINISTRATOR) restart(p.getName());
            else Lang.msg(p, "cmd.noaccess");
            return;
        }
        if (founder(p)) return;
        if (BUILD.contains(bare) && !label.contains(":") && plugin.buildMode().building(p)) return;
        if (FREE.contains(bare) && !label.startsWith("bukkit:")) return;
        org.bukkit.command.Command c = Bukkit.getCommandMap().getCommand(label);
        if (c == null || c instanceof org.bukkit.command.PluginCommand) return;
        String perm = c.getPermission();
        boolean base = label.startsWith("minecraft:") || label.startsWith("bukkit:")
                || perm != null && (perm.startsWith("minecraft.command.") || perm.startsWith("bukkit.command."));
        if (!base) return;
        e.setCancelled(true);
        Lang.msg(p, "cmd.noaccess");
    }

    /**
     * /restart (also from the console) does what the restart button in /admin does: the 10 second countdown for
     * everyone, then a stop that start.sh turns into a new start. Spigot's own /restart would start a second copy.
     */
    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onConsoleRestart(org.bukkit.event.server.ServerCommandEvent e) {
        String label = e.getCommand().trim().split("\\s+")[0].toLowerCase(Locale.ROOT);
        if (label.startsWith("/")) label = label.substring(1);
        if (!label.equals("restart") && !label.endsWith(":restart")) return;
        e.setCancelled(true);
        restart(e.getSender().getName());
    }

    /** A command nobody knows: our message in our look instead of Minecraft's "Unknown command. Type /help". */
    @EventHandler
    public void onUnknown(org.bukkit.event.command.UnknownCommandEvent e) {
        e.message(Text.mm(Text.PREFIX + Lang.t(e.getSender(), "cmd.unknown")));
    }

    private void restart(String by) {
        plugin.getLogger().info("Restart (10 s) asked for by " + by);
        plugin.admin().restartAndComeBack();
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onCommand(PlayerCommandPreprocessEvent e) {
        String[] parts = e.getMessage().substring(1).trim().split("\\s+");
        String label = parts[0].toLowerCase(Locale.ROOT);
        if (label.startsWith("minecraft:")) label = label.substring(10);
        String[] a = java.util.Arrays.copyOfRange(parts, 1, parts.length);
        Player p = e.getPlayer();
        boolean ours = switch (label) {
            case "tp", "teleport", "tphere", "weather", "time", "day", "night", "gamemode", "gm", "gmc", "gms", "gma", "gmsp", "kill", "give", "heal" -> true;
            default -> false;
        };
        if (!ours) return;
        e.setCancelled(true);
        if (!founder(p)) {
            if (!BUILD.contains(label) || !plugin.buildMode().building(p)) {
                Lang.msg(p, "cmd.noaccess");
                return;
            }
            // a builder: only themselves and the world they build in
            boolean gm = label.equals("gamemode") || label.equals("gm");
            if ((label.startsWith("gm") || label.equals("gamemode")) && a.length > (gm ? 1 : 0) || (label.equals("tp") || label.equals("teleport")) && a.length != 3) {
                Lang.msg(p, "build.cmd.self");
                return;
            }
        }
        try {
            switch (label) {
                case "tp", "teleport" -> tp(p, a);
                case "tphere" -> {
                    if (a.length < 1) Lang.msg(p, "vc.tphere.usage");
                    else tp(p, new String[]{a[0], p.getName()});
                }
                case "weather" -> weather(p, a);
                case "time" -> time(p, a);
                case "day" -> setTime(p, 1000, "day");
                case "night" -> setTime(p, 13000, "night");
                case "gamemode", "gm" -> gamemode(p, a.length > 0 ? a[0] : "", a.length > 1 ? a[1] : null);
                case "gmc" -> gamemode(p, "creative", a.length > 0 ? a[0] : null);
                case "gms" -> gamemode(p, "survival", a.length > 0 ? a[0] : null);
                case "gma" -> gamemode(p, "adventure", a.length > 0 ? a[0] : null);
                case "gmsp" -> gamemode(p, "spectator", a.length > 0 ? a[0] : null);
                case "kill" -> kill(p, a);
                case "give" -> give(p, a);
                case "heal" -> heal(p, a);
                default -> {}
            }
        } catch (NumberFormatException ex) {
            Lang.msg(p, "cmd.nan", ex.getMessage() == null ? "?" : ex.getMessage().replace("For input string: ", "").replace("\"", ""));
        }
    }

    private Player target(Player p, String name) {
        Player t = Bukkit.getPlayerExact(name);
        if (t == null) Lang.msg(p, "cmd.player.offline", name);
        return t;
    }

    /** "~", "~5" and plain numbers, relative to {@code base}. */
    private static double coord(String s, double base) {
        if (s.startsWith("~")) return base + (s.length() > 1 ? Double.parseDouble(s.substring(1)) : 0);
        return Double.parseDouble(s);
    }

    private static String xyz(Location l) {
        return String.format(Locale.ROOT, "%d %d %d", l.getBlockX(), l.getBlockY(), l.getBlockZ());
    }

    private void moved(Player t, Player by, Location to) {
        t.teleport(to);
        t.playSound(to, Sound.ENTITY_ENDERMAN_TELEPORT, 0.6f, 1.2f);
        if (!t.equals(by)) Lang.msg(t, "vc.tp.moved", by.getName());
    }

    private void tp(Player p, String[] a) {
        switch (a.length) {
            case 1 -> {
                Player t = target(p, a[0]);
                if (t == null) return;
                moved(p, p, t.getLocation());
                Lang.msg(p, "vc.tp.self", t.getName());
            }
            case 2 -> {
                Player who = target(p, a[0]), to = target(p, a[1]);
                if (who == null || to == null) return;
                moved(who, p, to.getLocation());
                Lang.msg(p, "vc.tp.other", who.getName(), to.getName());
            }
            case 3 -> {
                Location l = p.getLocation();
                Location to = new Location(p.getWorld(), coord(a[0], l.getX()), coord(a[1], l.getY()), coord(a[2], l.getZ()), l.getYaw(), l.getPitch());
                moved(p, p, to);
                Lang.msg(p, "vc.tp.coords", xyz(to));
            }
            case 4 -> {
                Player who = target(p, a[0]);
                if (who == null) return;
                Location l = who.getLocation();
                Location to = new Location(who.getWorld(), coord(a[1], l.getX()), coord(a[2], l.getY()), coord(a[3], l.getZ()), l.getYaw(), l.getPitch());
                moved(who, p, to);
                Lang.msg(p, "vc.tp.othercoords", who.getName(), xyz(to));
            }
            default -> Lang.msg(p, "vc.tp.usage");
        }
    }

    private void weather(Player p, String[] a) {
        if (a.length < 1) {
            Lang.msg(p, "vc.weather.usage");
            return;
        }
        World w = p.getWorld();
        int seconds = a.length > 1 ? Integer.parseInt(a[1]) : 10 * 60;
        String kind = a[0].toLowerCase(Locale.ROOT);
        switch (kind) {
            case "clear", "sun", "slunce", "jasno" -> {
                w.setStorm(false);
                w.setThundering(false);
                w.setClearWeatherDuration(seconds * 20);
                kind = "clear";
            }
            case "rain", "dest", "dest’" -> {
                w.setStorm(true);
                w.setThundering(false);
                w.setWeatherDuration(seconds * 20);
                kind = "rain";
            }
            case "thunder", "storm", "bourka" -> {
                w.setStorm(true);
                w.setThundering(true);
                w.setThunderDuration(seconds * 20);
                w.setWeatherDuration(seconds * 20);
                kind = "thunder";
            }
            default -> {
                Lang.msg(p, "vc.weather.usage");
                return;
            }
        }
        for (Player o : w.getPlayers())
            Lang.msg(o, o.equals(p) ? "vc.weather.set" : "vc.weather.changed", Lang.t(o, "vc.weather." + kind), Disguise.shown(p), seconds / 60);
    }

    private void time(Player p, String[] a) {
        if (a.length >= 2 && a[0].equalsIgnoreCase("set")) {
            String v = a[1].toLowerCase(Locale.ROOT);
            switch (v) {
                case "day", "den" -> setTime(p, 1000, "day");
                case "noon", "poledne" -> setTime(p, 6000, "noon");
                case "night", "noc" -> setTime(p, 13000, "night");
                case "midnight", "pulnoc" -> setTime(p, 18000, "midnight");
                case "sunrise" -> setTime(p, 23000, "sunrise");
                case "sunset" -> setTime(p, 12000, "sunset");
                default -> setTime(p, Long.parseLong(v.replace("t", "")), null);
            }
        } else if (a.length >= 2 && a[0].equalsIgnoreCase("add")) {
            World w = p.getWorld();
            long add = Long.parseLong(a[1].replace("t", ""));
            w.setTime(w.getTime() + add);
            Lang.msg(p, "vc.time.added", add, clock(w.getTime()));
        } else if (a.length >= 1 && a[0].equalsIgnoreCase("query")) {
            Lang.msg(p, "vc.time.query", clock(p.getWorld().getTime()), p.getWorld().getTime());
        } else Lang.msg(p, "vc.time.usage");
    }

    /** Minecraft ticks as a clock: 0 is 6:00 in the morning. */
    private static String clock(long ticks) {
        long t = (ticks % 24000 + 24000) % 24000;
        long minutes = (t * 60 / 1000 + 6 * 60) % (24 * 60);
        return String.format(Locale.ROOT, "%d:%02d", minutes / 60, minutes % 60);
    }

    private void setTime(Player p, long ticks, String name) {
        World w = p.getWorld();
        w.setTime(ticks);
        for (Player o : w.getPlayers())
            Lang.msg(o, o.equals(p) ? "vc.time.set" : "vc.time.changed", name == null ? clock(ticks) : Lang.t(o, "vc.time." + name) + " (" + clock(ticks) + ")", Disguise.shown(p));
    }

    private void gamemode(Player p, String mode, String who) {
        GameMode gm = switch (mode.toLowerCase(Locale.ROOT)) {
            case "0", "s", "survival", "prezit" -> GameMode.SURVIVAL;
            case "1", "c", "creative", "kreativ" -> GameMode.CREATIVE;
            case "2", "a", "adventure", "dobrodruzstvi" -> GameMode.ADVENTURE;
            case "3", "sp", "spectator", "divak" -> GameMode.SPECTATOR;
            default -> null;
        };
        if (gm == null) {
            Lang.msg(p, "vc.gm.usage");
            return;
        }
        Player t = who == null ? p : target(p, who);
        if (t == null) return;
        t.setGameMode(gm);
        String name = gm.name().toLowerCase(Locale.ROOT);
        if (t.equals(p)) Lang.msg(p, "vc.gm.self", Lang.t(p, "vc.gm." + name));
        else {
            Lang.msg(p, "vc.gm.other", t.getName(), Lang.t(p, "vc.gm." + name));
            Lang.msg(t, "vc.gm.by", Lang.t(t, "vc.gm." + name), p.getName());
        }
    }

    private void kill(Player p, String[] a) {
        Player t = a.length == 0 ? p : target(p, a[0]);
        if (t == null) return;
        t.setHealth(0);
        if (!t.equals(p)) Lang.msg(p, "vc.kill.other", t.getName());
    }

    private void give(Player p, String[] a) {
        if (a.length < 2) {
            Lang.msg(p, "vc.give.usage");
            return;
        }
        Player t = target(p, a[0]);
        if (t == null) return;
        Material m = Material.matchMaterial(a[1]);
        if (m == null || !m.isItem()) {
            Lang.msg(p, "vc.give.noitem", a[1]);
            return;
        }
        int amount = a.length > 2 ? Math.max(1, Math.min(6400, Integer.parseInt(a[2]))) : 1;
        int left = amount;
        while (left > 0) {
            int n = Math.min(left, m.getMaxStackSize());
            t.getInventory().addItem(new ItemStack(m, n)).values().forEach(rest -> t.getWorld().dropItem(t.getLocation(), rest));
            left -= n;
        }
        String item = "<lang:" + m.translationKey() + ">";
        Lang.msg(p, "vc.give.done", amount, item, t.getName());
        if (!t.equals(p)) Lang.msg(t, "vc.give.got", amount, item, p.getName());
    }

    private void heal(Player p, String[] a) {
        Player t = a.length == 0 ? p : target(p, a[0]);
        if (t == null) return;
        var max = t.getAttribute(Attribute.MAX_HEALTH);
        t.setHealth(max != null ? max.getValue() : 20);
        t.setFoodLevel(20);
        t.setSaturation(10);
        t.setFireTicks(0);
        Sfx.play(t, Sfx.LEVELUP, 0.6f, 1.6f);
        Lang.msg(t, "vc.heal.you");
        if (!t.equals(p)) Lang.msg(p, "vc.heal.other", t.getName());
    }
}
