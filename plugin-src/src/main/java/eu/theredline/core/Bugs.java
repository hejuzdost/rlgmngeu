package eu.theredline.core;

import eu.theredline.core.Lang.Language;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.potion.PotionEffect;

import java.io.File;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.text.SimpleDateFormat;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Date;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Bug reports: /bug [what happened]. Saves everything staff need to find the bug in
 * plugins/RedlineCore/bugs/&lt;id&gt;/: report.txt (player state, server state, chat and commands, the end of
 * the server log) and screenshot.png, a picture of the area around the player rendered by the server
 * (looking the way the player looked, a red marker where they stood). Staff get an alert and use /bugs.
 */
public final class Bugs {
    private static final long COOLDOWN_MS = 120_000;
    private static final int LOG_LINES = 120, RADIUS = 18;

    public static final class Bug {
        int id;
        UUID reporter;
        String name, text, world;
        double x, y, z;
        long time;
        boolean open = true;
        String handledBy;
    }

    private final RedlineCore plugin;
    private final File dir, index;
    private final List<Bug> bugs = new ArrayList<>();
    private final Map<UUID, Long> cooldown = new HashMap<>();
    private int nextId = 1;

    public Bugs(RedlineCore plugin) {
        this.plugin = plugin;
        this.dir = new File(plugin.getDataFolder(), "bugs");
        this.index = new File(dir, "bugs.yml");
    }

    public void load() {
        YamlConfiguration y = YamlConfiguration.loadConfiguration(index);
        nextId = y.getInt("next-id", 1);
        ConfigurationSection s = y.getConfigurationSection("bugs");
        if (s == null) return;
        for (String k : s.getKeys(false)) {
            ConfigurationSection c = s.getConfigurationSection(k);
            if (c == null) continue;
            Bug b = new Bug();
            b.id = Integer.parseInt(k);
            b.reporter = c.isString("reporter") ? UUID.fromString(c.getString("reporter")) : null;
            b.name = c.getString("name", "?");
            b.text = c.getString("text", "");
            b.world = c.getString("world", "");
            b.x = c.getDouble("x");
            b.y = c.getDouble("y");
            b.z = c.getDouble("z");
            b.time = c.getLong("time");
            b.open = c.getBoolean("open", true);
            b.handledBy = c.getString("handled-by");
            bugs.add(b);
        }
    }

    public void save() {
        YamlConfiguration y = new YamlConfiguration();
        y.set("next-id", nextId);
        for (Bug b : bugs) {
            String k = "bugs." + b.id + ".";
            if (b.reporter != null) y.set(k + "reporter", b.reporter.toString());
            y.set(k + "name", b.name);
            y.set(k + "text", b.text);
            y.set(k + "world", b.world);
            y.set(k + "x", b.x);
            y.set(k + "y", b.y);
            y.set(k + "z", b.z);
            y.set(k + "time", b.time);
            y.set(k + "open", b.open);
            if (b.handledBy != null) y.set(k + "handled-by", b.handledBy);
        }
        try {
            dir.mkdirs();
            y.save(index);
        } catch (IOException e) {
            plugin.getLogger().warning("Could not save bugs: " + e.getMessage());
        }
    }

    public List<Bug> open() {
        return bugs.stream().filter(b -> b.open).toList();
    }

    // ---------------------------------------------------------------- filing

    /** /bug [what happened...] */
    public void command(Player p, String[] args) {
        long now = System.currentTimeMillis();
        Long last = cooldown.get(p.getUniqueId());
        if (last != null && now - last < COOLDOWN_MS && Rank.level(p) < Rank.STAFF) {
            Lang.msg(p, "bug.cooldown", (COOLDOWN_MS - (now - last)) / 1000 + 1);
            return;
        }
        if (args.length == 0) {
            Lang.msg(p, "bug.how");
            plugin.chat().ask(p, "bug.what", text -> file(p, text));
            return;
        }
        file(p, String.join(" ", args));
    }

    private void file(Player p, String text) {
        if (!p.isOnline()) return;
        if (text.length() < 5) {
            Lang.msg(p, "bug.short");
            return;
        }
        cooldown.put(p.getUniqueId(), System.currentTimeMillis());
        Location l = p.getLocation();
        Bug b = new Bug();
        b.id = nextId++;
        b.reporter = p.getUniqueId();
        b.name = p.getName();
        b.text = text.length() > 500 ? text.substring(0, 500) : text;
        b.world = l.getWorld().getName();
        b.x = l.getX();
        b.y = l.getY();
        b.z = l.getZ();
        b.time = System.currentTimeMillis();
        bugs.add(b);
        save();

        File folder = new File(dir, String.valueOf(b.id));
        folder.mkdirs();
        List<String> report = describe(p, b);
        // the picture reads blocks, so it is drawn here on the main thread (a 37x37 area, a few ms)
        boolean shot = screenshot(p, new File(folder, "screenshot.png"));
        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
            List<String> out = new ArrayList<>(report);
            out.add("");
            out.add("== Server log (last " + LOG_LINES + " lines) ==");
            out.addAll(tail(new File("logs", "latest.log"), LOG_LINES));
            File shotFile = new File(folder, "screenshot.png");
            // everything goes to Discord (the server is on a VPS now); the folder only stays when that fails
            boolean sent = plugin.discord().bug(b.id, b.name, b.text, b.world + " " + (int) b.x + " " + (int) b.y + " " + (int) b.z, shotFile,
                    String.join(System.lineSeparator(), out), () -> {
                        shotFile.delete();
                        new File(folder, "report.txt").delete();
                        folder.delete();
                    });
            if (!sent) {
                try {
                    Files.write(new File(folder, "report.txt").toPath(), out, StandardCharsets.UTF_8);
                } catch (IOException e) {
                    plugin.getLogger().warning("Could not write bug #" + b.id + ": " + e.getMessage());
                }
            }
        });

        Lang.msg(p, "bug.sent", b.id);
        p.playSound(l, Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 0.6f, 1.2f);
        for (Player s : Bukkit.getOnlinePlayers()) {
            if (Rank.level(s) < Rank.STAFF) continue;
            Language lg = Lang.of(s);
            s.sendMessage(Text.mm(Lang.t(lg, "staff.prefix") + Lang.t(lg, "bug.alert", b.id, b.name, esc(b.text))));
            Sfx.play(s, Sfx.NOTIFY, 0.8f, 1f);
        }
        plugin.getLogger().info("[Bug #" + b.id + "] " + b.name + " @ " + b.world + " " + l.getBlockX() + " " + l.getBlockY() + " " + l.getBlockZ()
                + ": " + b.text + (shot ? "" : " (no screenshot)") + " -> Discord");
    }

    /** Everything about the player and the server at the moment of the report. */
    private List<String> describe(Player p, Bug b) {
        List<String> o = new ArrayList<>();
        Location l = p.getLocation();
        o.add("Bug #" + b.id + "  " + new SimpleDateFormat("yyyy-MM-dd HH:mm:ss").format(new Date(b.time)));
        o.add("Reported by: " + p.getName() + " (" + p.getUniqueId() + ")");
        o.add("Description: " + b.text);
        o.add("");
        o.add("== Player ==");
        o.add(String.format(java.util.Locale.ROOT, "Position: %s %.2f %.2f %.2f  yaw %.0f pitch %.0f", b.world, l.getX(), l.getY(), l.getZ(), l.getYaw(), l.getPitch()));
        o.add("Teleport: /tp " + p.getName() + "   or   /execute in " + l.getWorld().getKey() + " run tp @s "
                + l.getBlockX() + " " + l.getBlockY() + " " + l.getBlockZ());
        o.add("Block under feet: " + l.clone().subtract(0, 0.1, 0).getBlock().getType() + ", looking at: "
                + (p.getTargetBlockExact(6) == null ? "-" : p.getTargetBlockExact(6).getType()));
        o.add("Game mode: " + p.getGameMode() + ", rank: " + Rank.of(p) + ", flying: " + p.isFlying() + ", op: " + p.isOp());
        o.add(String.format(java.util.Locale.ROOT, "Health: %.1f, food: %d, level: %d, ping: %d ms", p.getHealth(), p.getFoodLevel(), p.getLevel(), p.getPing()));
        o.add("Client: " + p.getClientBrandName() + ", protocol " + p.getProtocolVersion() + ", locale " + p.locale()
                + ", language " + Lang.of(p) + ", resource pack: " + p.getResourcePackStatus());
        Entity v = p.getVehicle();
        if (v != null) o.add("Riding: " + v.getType() + " " + v.getScoreboardTags());
        List<String> fx = new ArrayList<>();
        for (PotionEffect e : p.getActivePotionEffects()) fx.add(e.getType().getKey().getKey() + " " + (e.getAmplifier() + 1) + " (" + e.getDuration() / 20 + "s)");
        o.add("Effects: " + (fx.isEmpty() ? "-" : String.join(", ", fx)));
        o.add("Main hand: " + item(p.getInventory().getItemInMainHand()) + ", off hand: " + item(p.getInventory().getItemInOffHand()));
        List<String> inv = new ArrayList<>();
        ItemStack[] c = p.getInventory().getContents();
        for (int i = 0; i < c.length; i++) if (c[i] != null && !c[i].getType().isAir()) inv.add(i + ":" + item(c[i]));
        o.add("Inventory: " + (inv.isEmpty() ? "empty" : String.join(", ", inv)));
        o.add("Open menu: " + p.getOpenInventory().getType() + " \"" + net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer.plainText().serialize(p.getOpenInventory().title()).replaceAll("[\\x{4E00}-\\x{9FFF}\\x{E000}-\\x{F8FF}]", "") + "\"");
        Map<String, Integer> near = new java.util.TreeMap<>();
        for (Entity e : p.getNearbyEntities(12, 8, 12)) near.merge(e.getType().name().toLowerCase(), 1, Integer::sum);
        o.add("Entities within 12 blocks: " + (near.isEmpty() ? "-" : near.toString()));
        List<String> others = new ArrayList<>();
        for (Player q : p.getWorld().getPlayers()) if (q != p) others.add(q.getName());
        o.add("Other players in the world: " + (others.isEmpty() ? "-" : String.join(", ", others)));
        o.add("");
        o.add("== Server ==");
        double[] tps = Bukkit.getTPS();
        Runtime rt = Runtime.getRuntime();
        o.add(String.format(java.util.Locale.ROOT, "TPS: %.1f / %.1f / %.1f, MSPT: %.1f, players online: %d", tps[0], tps[1], tps[2], Bukkit.getAverageTickTime(), Bukkit.getOnlinePlayers().size()));
        o.add("Memory: " + (rt.totalMemory() - rt.freeMemory()) / 1048576 + " / " + rt.maxMemory() / 1048576 + " MB");
        o.add("Version: " + Bukkit.getVersion() + ", RedlineCore " + plugin.getPluginMeta().getVersion());
        List<String> worlds = new ArrayList<>();
        for (World w : Bukkit.getWorlds()) if (!w.getPlayers().isEmpty()) worlds.add(w.getName() + " (" + w.getPlayers().size() + ")");
        o.add("Worlds with players: " + String.join(", ", worlds));
        o.add("");
        List<String> chat = plugin.chat().history(p.getUniqueId());
        o.add("== Chat and commands of " + p.getName() + " (" + chat.size() + ") ==");
        o.addAll(chat);
        return o;
    }

    private static String item(ItemStack i) {
        if (i == null || i.getType().isAir()) return "-";
        String s = i.getType().name().toLowerCase() + (i.getAmount() > 1 ? " x" + i.getAmount() : "");
        if (i.hasItemMeta() && i.getItemMeta().hasDisplayName()) s += " \"" + net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer.plainText().serialize(i.getItemMeta().displayName()) + "\"";
        return s;
    }

    /** Renders the area around the player, the camera looking the way the player looks. */
    private boolean screenshot(Player p, File out) {
        Location l = p.getLocation();
        double yaw = Math.toRadians(l.getYaw()), dx = -Math.sin(yaw), dz = Math.cos(yaw);
        int view = dx < 0 && dz < 0 ? 0 : dx >= 0 && dz < 0 ? 1 : dx >= 0 ? 2 : 3;
        // centre a little ahead of the player so the picture shows what they were looking at
        int cx = (int) Math.floor(l.getX() + dx * 5), cz = (int) Math.floor(l.getZ() + dz * 5);
        World w = l.getWorld();
        int y0 = Math.max(w.getMinHeight(), l.getBlockY() - 12), y1 = Math.min(w.getMaxHeight() - 1, l.getBlockY() + 14);
        try {
            IsoRender.render(w, cx, cz, RADIUS, y0, y1, view, out, new int[]{l.getBlockX(), l.getBlockY(), l.getBlockZ()});
            return true;
        } catch (Exception e) {
            plugin.getLogger().warning("Bug screenshot failed: " + e.getMessage());
            return false;
        }
    }

    /** The last {@code n} lines of a text file, read from the end so a big log costs nothing. */
    private static List<String> tail(File f, int n) {
        Deque<String> lines = new ArrayDeque<>();
        if (!f.isFile()) return List.of("(no " + f.getPath() + ")");
        try (RandomAccessFile raf = new RandomAccessFile(f, "r")) {
            long len = raf.length(), from = Math.max(0, len - 64 * 1024);
            byte[] buf = new byte[(int) (len - from)];
            raf.seek(from);
            raf.readFully(buf);
            String[] all = new String(buf, StandardCharsets.UTF_8).split("\r?\n");
            for (int i = Math.max(from > 0 ? 1 : 0, all.length - n); i < all.length; i++) lines.add(all[i]);
        } catch (IOException e) {
            return List.of("(could not read the log: " + e.getMessage() + ")");
        }
        return new ArrayList<>(lines);
    }

    private static String esc(String s) {
        return net.kyori.adventure.text.minimessage.MiniMessage.miniMessage().escapeTags(s);
    }

    // ---------------------------------------------------------------- staff

    /** /bugs [list | tp <id> | done <id> | reopen <id>] */
    public void staff(Player p, String[] args) {
        if (Rank.level(p) < Rank.STAFF) {
            Lang.msg(p, "cmd.noperm");
            return;
        }
        String sub = args.length == 0 ? "list" : args[0].toLowerCase();
        if (sub.equals("list") || sub.equals("all")) {
            List<Bug> show = new ArrayList<>(sub.equals("all") ? bugs : open());
            java.util.Collections.reverse(show);
            Lang.msg(p, "bug.list", open().size());
            SimpleDateFormat fmt = new SimpleDateFormat("dd.MM. HH:mm");
            for (Bug b : show.subList(0, Math.min(15, show.size()))) {
                p.sendMessage(Text.mm("<dark_gray>» " + (b.open ? "<red>" : "<green>") + "#" + b.id + " <gray>" + fmt.format(new Date(b.time))
                        + " <white>" + b.name + " <dark_gray>(" + b.world + ") <gray>" + esc(b.text)
                        + " <click:run_command:'/bugs tp " + b.id + "'><yellow>[TP]</yellow></click>"
                        + " <click:run_command:'/odmena " + b.name + " _ chyba'><gold>[" + Lang.t(p, "reward.short") + "]</gold></click>"
                        + (b.open ? " <click:run_command:'/bugs done " + b.id + "'><green>[" + Lang.t(p, "bug.done.button") + "]</green></click>" : "")));
            }
            if (show.isEmpty()) Lang.msg(p, "bug.none");
            else Lang.msg(p, "bug.files", "plugins/RedlineCore/bugs/#/");
            return;
        }
        if (args.length < 2) {
            Lang.msg(p, "bug.usage");
            return;
        }
        Bug b;
        try {
            int id = Integer.parseInt(args[1].replace("#", ""));
            b = bugs.stream().filter(x -> x.id == id).findFirst().orElse(null);
        } catch (NumberFormatException e) {
            b = null;
        }
        if (b == null) {
            Lang.msg(p, "bug.unknown", args[1]);
            return;
        }
        switch (sub) {
            case "tp" -> {
                World w = Bukkit.getWorld(b.world);
                if (w == null) {
                    Lang.msg(p, "bug.noworld", b.world);
                    return;
                }
                p.teleport(new Location(w, b.x, b.y, b.z));
            }
            case "done", "reopen" -> {
                b.open = sub.equals("reopen");
                b.handledBy = p.getName();
                save();
                Lang.msg(p, b.open ? "bug.reopened" : "bug.closed", b.id);
                Player rep = b.reporter == null ? null : Bukkit.getPlayer(b.reporter);
                if (!b.open && rep != null) Lang.msg(rep, "bug.fixed", b.id);
            }
            default -> Lang.msg(p, "bug.usage");
        }
    }

    public void onJoin(Player p) {
        int n = open().size();
        if (Rank.level(p) >= Rank.STAFF && n > 0) Lang.msg(p, "bug.pending", n);
    }
}
