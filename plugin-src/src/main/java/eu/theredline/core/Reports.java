package eu.theredline.core;

import eu.theredline.core.Lang.Language;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.OfflinePlayer;
import org.bukkit.Sound;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.SkullMeta;

import java.io.File;
import java.io.IOException;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Player reports: /report <player> [reason] (or a reason menu), staff alerts with a click to open,
 * and /reports (also in the admin menu) to teleport, punish or close them. Saved in reports.yml.
 */
public final class Reports implements Listener {
    private static final long COOLDOWN_MS = 60_000;
    private static final int KEEP = 300;
    /** Nobody took a look at it for this long: it closes by itself. */
    private static final long IDLE_MS = 60 * 60_000L;
    static final String AUTO = "Systém";
    private static final List<String> REASONS = List.of("cheating", "toxicity", "spam", "advertising", "griefing", "inappropriate");
    private static final Material[] ICONS = {Material.DIAMOND_SWORD, Material.TNT_MINECART, Material.PAPER, Material.OAK_SIGN, Material.FLINT_AND_STEEL, Material.ROTTEN_FLESH};

    public static final class Report {
        int id;
        UUID reporter, target;
        String reporterName, targetName, reason, world, handledBy, claimedBy, discordMessage, feedback;
        /** How it ended (a language key) and when; reports closed before this was kept have neither. */
        String result;
        long time, lastActive, closed;
        boolean open = true;
        final List<String> logs = new ArrayList<>();

        long closedAt() {
            return closed > 0 ? closed : lastActive;
        }
    }

    private final RedlineCore plugin;
    private final File file;
    private final List<Report> reports = new ArrayList<>();
    private final Map<UUID, Long> cooldown = new HashMap<>();
    private int nextId = 1;

    public Reports(RedlineCore plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "reports.yml");
    }

    public void load() {
        Bukkit.getScheduler().runTaskTimer(plugin, this::closeIdle, 20L * 60, 20L * 60);
        YamlConfiguration y = YamlConfiguration.loadConfiguration(file);
        nextId = y.getInt("next-id", 1);
        ConfigurationSection s = y.getConfigurationSection("reports");
        if (s == null) return;
        for (String k : s.getKeys(false)) {
            ConfigurationSection r = s.getConfigurationSection(k);
            if (r == null) continue;
            Report rp = new Report();
            rp.id = Integer.parseInt(k);
            rp.reporter = r.isString("reporter") ? UUID.fromString(r.getString("reporter")) : null;
            rp.reporterName = r.getString("reporter-name", "?");
            rp.target = UUID.fromString(r.getString("target"));
            rp.targetName = r.getString("target-name", "?");
            rp.reason = r.getString("reason", "");
            rp.world = r.getString("world", "");
            rp.time = r.getLong("time");
            rp.lastActive = r.getLong("last-active", rp.time);
            rp.open = r.getBoolean("open", true);
            rp.handledBy = r.getString("handled-by");
            rp.claimedBy = r.getString("claimed-by");
            rp.discordMessage = r.getString("discord-message");
            rp.feedback = r.getString("feedback");
            rp.result = r.getString("result");
            rp.closed = r.getLong("closed");
            rp.logs.addAll(r.getStringList("logs"));
            reports.add(rp);
        }
    }

    public void save() {
        YamlConfiguration y = new YamlConfiguration();
        y.set("next-id", nextId);
        for (Report r : reports) {
            String k = "reports." + r.id + ".";
            if (r.reporter != null) y.set(k + "reporter", r.reporter.toString());
            y.set(k + "reporter-name", r.reporterName);
            y.set(k + "target", r.target.toString());
            y.set(k + "target-name", r.targetName);
            y.set(k + "reason", r.reason);
            y.set(k + "world", r.world);
            y.set(k + "time", r.time);
            y.set(k + "last-active", r.lastActive);
            y.set(k + "open", r.open);
            if (r.handledBy != null) y.set(k + "handled-by", r.handledBy);
            if (r.claimedBy != null) y.set(k + "claimed-by", r.claimedBy);
            if (r.discordMessage != null) y.set(k + "discord-message", r.discordMessage);
            if (r.feedback != null) y.set(k + "feedback", r.feedback);
            if (r.result != null) y.set(k + "result", r.result);
            if (r.closed > 0) y.set(k + "closed", r.closed);
            y.set(k + "logs", r.logs);
        }
        try {
            y.save(file);
        } catch (IOException e) {
            plugin.getLogger().warning("Could not save reports: " + e.getMessage());
        }
    }

    public List<Report> open() {
        return reports.stream().filter(r -> r.open).toList();
    }

    /** The finished ones, as many as are still kept. */
    List<Report> closed() {
        return reports.stream().filter(r -> !r.open).toList();
    }

    private static void click(Player p) {
        Sfx.play(p, Sfx.CLICK, 0.6f, 1.2f);
    }

    // ---------------------------------------------------------------- filing

    /** /report <player> [reason...] */
    public void command(Player p, String[] args) {
        if (args.length == 0) {
            Lang.msg(p, "report.usage");
            return;
        }
        Player t = Bukkit.getPlayerExact(args[0]);
        if (t == null) {
            Lang.msg(p, "cmd.player.unknown", args[0]);
            return;
        }
        if (t.equals(p)) {
            Lang.msg(p, "report.self");
            return;
        }
        if (args.length > 1) file(p, t, "text:" + String.join(" ", java.util.Arrays.copyOfRange(args, 1, args.length)));
        else reasonMenu(p, t);
    }

    private void reasonMenu(Player p, Player t) {
        Menu m = Menu.themed(PackArt.Theme.ADMIN, 3, Lang.t(p, "report.title", t.getName()));
        for (int i = 0; i < REASONS.size(); i++) {
            String key = REASONS.get(i);
            m.set(10 + i, Items.make(ICONS[i], "<white>" + Lang.t(p, "pun.reason." + key), Lang.lines(p, "report.reason.lore")), e -> {
                click(p);
                p.closeInventory();
                file(p, t, "key:" + key);
            });
        }
        m.set(16, Items.make(Material.WRITABLE_BOOK, Lang.t(p, "report.custom"), Lang.lines(p, "report.reason.lore")),
                e -> plugin.chat().ask(p, "report.custom.what", text -> file(p, t, "text:" + text)));
        m.fill(Material.GRAY_STAINED_GLASS_PANE);
        p.openInventory(m.getInventory());
    }

    private void file(Player p, Player t, String reason) {
        long now = System.currentTimeMillis();
        Long last = cooldown.get(p.getUniqueId());
        if (last != null && now - last < COOLDOWN_MS && Rank.level(p) < Rank.STAFF) {
            Lang.msg(p, "report.cooldown", (COOLDOWN_MS - (now - last)) / 1000 + 1);
            return;
        }
        boolean dup = reports.stream().anyMatch(r -> r.open && p.getUniqueId().equals(r.reporter) && r.target.equals(t.getUniqueId()));
        if (dup) {
            Lang.msg(p, "report.already", t.getName());
            return;
        }
        cooldown.put(p.getUniqueId(), now);
        Report r = add(p.getUniqueId(), p.getName(), t, reason);
        Lang.msg(p, "report.sent", t.getName());
        Sfx.play(p, Sfx.COIN, 0.6f, 1.2f);
        alert(r);
    }

    /** Filed by the anticheat. */
    public void auto(Player t, String reason) {
        // one is enough while the team hasn't closed it
        if (reports.stream().anyMatch(r -> r.open && r.reporter == null && "AntiCheat".equals(r.reporterName) && r.target.equals(t.getUniqueId()))) return;
        alert(add(null, "AntiCheat", t, "text:" + reason));
    }

    /** Filed by the chat filter when it is not sure: the team judges it by hand. */
    public void autoMod(Player t, String reason) {
        alert(add(null, "AutoMod", t, "text:" + reason));
    }

    private Report add(UUID reporter, String reporterName, Player t, String reason) {
        Report r = new Report();
        r.id = nextId++;
        r.reporter = reporter;
        r.reporterName = reporterName;
        r.target = t.getUniqueId();
        r.targetName = t.getName();
        r.reason = reason;
        r.world = t.getWorld().getName();
        r.time = System.currentTimeMillis();
        r.lastActive = r.time;
        snapshot(r, t);
        plugin.weekly().reportIn();
        reports.add(r);
        while (reports.size() > KEEP) reports.removeFirst();
        save();
        return r;
    }

    /** What staff need to judge a report: where the player was, what they said and what the anticheat saw. */
    private void snapshot(Report r, Player t) {
        var l = t.getLocation();
        r.logs.add("<gold>" + t.getName() + " <gray>@ " + l.getWorld().getName() + " " + l.getBlockX() + " " + l.getBlockY() + " " + l.getBlockZ()
                + " <dark_gray>| <gray>" + t.getGameMode().name().toLowerCase() + ", ping " + t.getPing() + "ms, ❤ " + (int) t.getHealth());
        List<String> chat = plugin.chat().history(t.getUniqueId());
        r.logs.add("<yellow>Chat / commands (" + chat.size() + "):");
        r.logs.addAll(chat);
        List<AntiCheat.Flag> flags = plugin.antiCheat().recentFor(t.getUniqueId());
        r.logs.add("<yellow>AntiCheat (" + flags.size() + "):");
        for (AntiCheat.Flag f : flags.subList(Math.max(0, flags.size() - 10), flags.size()))
            r.logs.add("<gray>" + java.time.Instant.ofEpochMilli(f.time()).atZone(java.time.ZoneId.systemDefault()).toLocalTime().withNano(0)
                    + " <red>" + f.check() + " <gray>" + f.percent() + " % " + MiniMessageEscape.of(f.detail()));
    }

    private static final class MiniMessageEscape {
        static String of(String s) {
            return net.kyori.adventure.text.minimessage.MiniMessage.miniMessage().escapeTags(s);
        }
    }

    private void alert(Report r) {
        for (Player s : Bukkit.getOnlinePlayers()) {
            if (Rank.level(s) < Rank.STAFF) continue;
            Language l = Lang.of(s);
            s.sendMessage(Text.mm(Lang.t(l, "staff.prefix") + Lang.t(l, "report.alert", r.id, r.reporterName, r.targetName, Punishments.reasonText(l, r.reason))));
            Sfx.play(s, Sfx.NOTIFY, 0.8f, 1f);
        }
        Bukkit.getConsoleSender().sendMessage(Text.mm("[Report #" + r.id + "] " + r.reporterName + " -> " + r.targetName + ": "
                + Punishments.reasonText(Language.EN, r.reason)));
        plugin.discord().report(r.id, r.reporterName, r.targetName, Punishments.reasonText(Language.CS, r.reason), message -> {
            r.discordMessage = message;
            save();
        });
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent e) {
        Player p = e.getPlayer();
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            int n = open().size();
            if (p.isOnline() && Rank.level(p) >= Rank.STAFF && n > 0) Lang.msg(p, "report.pending", n);
            if (p.isOnline()) plugin.bugs().onJoin(p);
            if (p.isOnline()) tellResults(p);
        }, 60L);
    }

    /** How the reports they sent while away ended. */
    private void tellResults(Player p) {
        boolean any = false;
        for (Report r : reports) {
            if (r.feedback == null || !p.getUniqueId().equals(r.reporter)) continue;
            Lang.msg(p, "report.feedback", r.targetName, Lang.t(p, r.feedback));
            r.feedback = null;
            any = true;
        }
        if (any) save();
    }

    // ---------------------------------------------------------------- claiming, from the game and from Discord

    public Report byId(int id) {
        for (Report r : reports) if (r.id == id) return r;
        return null;
    }

    /** Somebody is looking at it or working on it: the hour starts again. */
    void touch(Report r) {
        r.lastActive = System.currentTimeMillis();
        save();
    }

    private void closeIdle() {
        long now = System.currentTimeMillis();
        for (Report r : open()) if (now - r.lastActive >= IDLE_MS) closeBy(AUTO, r, "report.expired");
    }

    /** May this person deal with it? Once taken, only the one who took it. */
    boolean mayHandle(Report r, String name) {
        return r.claimedBy == null || r.claimedBy.equalsIgnoreCase(name);
    }

    /** Takes it, or lets it go again if it is already theirs. False when somebody else has it. */
    boolean claim(Report r, String name) {
        if (!r.open || !mayHandle(r, name)) return false;
        r.claimedBy = r.claimedBy == null ? name : null;
        r.lastActive = System.currentTimeMillis();
        save();
        String who = name;
        plugin.punishments().staff(r.claimedBy != null ? "report.claimed" : "report.unclaimed", l -> new Object[]{who, r.id, r.targetName});
        plugin.discord().reportClaimed(r.discordMessage, r.id, r.claimedBy);
        return true;
    }

    /** Closes it in the game and on Discord alike, and tells the one who sent it. */
    void closeBy(String name, Report r, String resultKey) {
        r.open = false;
        r.handledBy = name;
        r.result = resultKey;
        r.closed = System.currentTimeMillis();
        if (r.reporter != null && Bukkit.getPlayer(r.reporter) == null) r.feedback = resultKey;
        save();
        plugin.weekly().reportDone(name);
        plugin.punishments().staff("report.closed", l -> new Object[]{name, r.id, r.targetName, Lang.t(l, resultKey)});
        if (r.reporter != null) {
            Player rep = Bukkit.getPlayer(r.reporter);
            if (rep != null) Lang.msg(rep, "report.feedback", r.targetName, Lang.t(rep, resultKey));
        }
        plugin.discord().reportClosed(r.discordMessage, name, resultKey.equals("report.resolved"));
    }

    // ---------------------------------------------------------------- staff menu

    public void list(Player p) {
        if (Rank.level(p) < Rank.STAFF) {
            Lang.msg(p, "cmd.noperm");
            return;
        }
        List<Report> open = new ArrayList<>(open());
        java.util.Collections.reverse(open);
        Menu m = Menu.themed(PackArt.Theme.ADMIN, 6, Lang.t(p, "report.list.title", open.size()));
        SimpleDateFormat fmt = new SimpleDateFormat("dd.MM. HH:mm");
        for (int i = 0; i < open.size() && i < 45; i++) {
            Report r = open.get(i);
            Player t = Bukkit.getPlayer(r.target);
            ItemStack head = Items.make(Material.PLAYER_HEAD, "<red>#" + r.id + " <white>" + r.targetName,
                    Lang.lines(p, "report.list.lore", r.reporterName, Punishments.reasonText(Lang.of(p), r.reason), fmt.format(new Date(r.time)),
                            r.world, Lang.t(p, t != null ? "report.online" : "report.offline")));
            SkullMeta sm = (SkullMeta) head.getItemMeta();
            Heads.owner(sm, Bukkit.getOfflinePlayer(r.target));
            head.setItemMeta(sm);
            m.set(i, head, e -> {
                click(p);
                manage(p, r);
            });
        }
        m.set(49, Items.make(Material.ARROW, Lang.t(p, "word.back")), e -> plugin.admin().open(p));
        m.fill(Material.BLACK_STAINED_GLASS_PANE);
        p.openInventory(m.getInventory());
    }

    private void manage(Player p, Report r) {
        if (r.open) touch(r);
        Menu m = Menu.themed(PackArt.Theme.ADMIN, 3, Lang.t(p, "report.manage.title", r.id, r.targetName));
        Player t = Bukkit.getPlayer(r.target);
        m.set(4, Items.make(Material.PAPER, "<white>" + r.targetName, Lang.lines(p, "report.manage.lore", r.reporterName, Punishments.reasonText(Lang.of(p), r.reason))));
        List<String> preview = new ArrayList<>();
        for (int i = 0; i < r.logs.size() && i < 14; i++) preview.add(r.logs.get(i));
        if (r.logs.size() > 14) preview.add("<dark_gray>...");
        preview.add("");
        preview.add(Lang.t(p, "report.logs.click"));
        m.set(13, Items.make(Material.KNOWLEDGE_BOOK, Lang.t(p, "report.logs"), preview), e -> {
            p.closeInventory();
            printLogs(p, r);
        });
        m.set(11, Items.make(Material.ENDER_PEARL, Lang.t(p, "report.tp")), e -> {
            if (t == null) {
                Lang.msg(p, "report.offline.msg", r.targetName);
                return;
            }
            p.closeInventory();
            p.teleport(t);
        });
        m.set(10, Items.make(r.claimedBy == null ? Material.NAME_TAG : Material.PLAYER_HEAD, Lang.t(p, r.claimedBy == null ? "report.claim" : "report.claimed.by", r.claimedBy),
                Lang.lines(p, r.claimedBy == null ? "report.claim.lore" : p.getName().equalsIgnoreCase(r.claimedBy) ? "report.unclaim.lore" : "report.claimed.lore", r.claimedBy)), e -> {
            click(p);
            if (!claim(r, p.getName())) Lang.msg(p, "report.claimed.other", r.claimedBy);
            manage(p, r);
        });
        m.set(17, Items.make(Material.ENDER_EYE, Lang.t(p, "watch.item"), Lang.lines(p, "watch.item.lore")), e -> {
            if (t == null) {
                Lang.msg(p, "report.offline.msg", r.targetName);
                return;
            }
            p.closeInventory();
            plugin.watch().begin(p, t);
        });
        m.set(12, Items.make(Material.IRON_BARS, Lang.t(p, "report.punish")), e -> {
            if (!mayHandle(r, p.getName())) {
                Lang.msg(p, "report.claimed.other", r.claimedBy);
                return;
            }
            if (t == null) {
                Lang.msg(p, "report.offline.msg", r.targetName);
                return;
            }
            click(p);
            plugin.admin().player(p, t);
        });
        m.set(15, Items.make(Material.LIME_DYE, Lang.t(p, "report.resolve")), e -> close(p, r, "report.resolved"));
        m.set(16, Items.make(Material.GRAY_DYE, Lang.t(p, "report.reject")), e -> close(p, r, "report.rejected"));
        if (r.reporter != null) m.set(14, Items.make(Material.GOLD_INGOT, Lang.t(p, "reward.button"), Lang.lines(p, "reward.button.lore", r.reporterName)),
                e -> plugin.staffRewards().menu(p, r.reporter, r.reporterName, StaffRewards.Kind.REPORT));
        m.set(22, Items.make(Material.ARROW, Lang.t(p, "word.back")), e -> list(p));
        m.fill(Material.GRAY_STAINED_GLASS_PANE);
        p.openInventory(m.getInventory());
    }

    /** What was recorded with the report, into the chat. */
    void printLogs(Player p, Report r) {
        Text.msg(p, "<gold><bold>Report #" + r.id + "</bold> <gray>- " + r.targetName);
        if (r.logs.isEmpty()) Lang.msg(p, "report.logs.none");
        for (String line : r.logs) p.sendMessage(Text.mm("<dark_gray>» " + line));
    }

    private void close(Player p, Report r, String resultKey) {
        if (!mayHandle(r, p.getName())) {
            Lang.msg(p, "report.claimed.other", r.claimedBy);
            return;
        }
        click(p);
        closeBy(p.getName(), r, resultKey);
        list(p);
    }
}
