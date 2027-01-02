package eu.theredline.core;

import eu.theredline.core.Lang.Language;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.OfflinePlayer;
import org.bukkit.Sound;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.AsyncPlayerPreLoginEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerQuitEvent;

import java.io.File;
import java.io.IOException;
import java.text.SimpleDateFormat;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** Warnings, mutes, kicks, bans, freezing and maintenance mode. Stored in punishments.yml. */
public final class Punishments implements Listener {
    /** proof: the messages it is for, when the chat moderation gave it ({@link ChatProof}). */
    public record Entry(String type, UUID target, String name, String reason, String by, long created, long until, List<String> proof) {
        boolean expired() {
            return until > 0 && System.currentTimeMillis() > until;
        }
    }

    public enum Dur {
        M15("15m", Duration.ofMinutes(15)), H1("1h", Duration.ofHours(1)), D1("1d", Duration.ofDays(1)),
        D7("7d", Duration.ofDays(7)), D30("30d", Duration.ofDays(30)), PERM("perm", null);
        public final String id;
        public final Duration length;

        Dur(String id, Duration length) {
            this.id = id;
            this.length = length;
        }

        public String label(Language l) {
            return Lang.t(l, "pun.dur." + id);
        }
    }

    /** One step of a template: mute or ban, and for how long. */
    public record Step(boolean ban, Dur dur) {
        public String label(Language l) {
            return Lang.t(l, ban ? "admin.template.ban" : "admin.template.mute", dur.label(l));
        }
    }

    private static Step m(Dur d) { return new Step(false, d); }
    private static Step b(Dur d) { return new Step(true, d); }

    /** First time, second time...; after the last step it stays there. */
    private static final java.util.Map<String, Step[]> LADDER = java.util.Map.of(
            "cheating", new Step[]{b(Dur.D7), b(Dur.D30), b(Dur.PERM)},
            "toxicity", new Step[]{m(Dur.H1), m(Dur.D1), m(Dur.D7), b(Dur.D7)},
            "spam", new Step[]{m(Dur.M15), m(Dur.H1), m(Dur.D1), m(Dur.D7)},
            "advertising", new Step[]{m(Dur.D1), b(Dur.D7), b(Dur.D30), b(Dur.PERM)},
            "griefing", new Step[]{b(Dur.D1), b(Dur.D7), b(Dur.D30), b(Dur.PERM)},
            "inappropriate", new Step[]{m(Dur.H1), b(Dur.D1), b(Dur.D7), b(Dur.D30)});

    /** How many times this player got a punishment for this reason so far. */
    public int offences(UUID u, String reason) {
        PlayerData d = plugin.dataStore().peek(u);
        return d == null ? 0 : d.punishCounts.getOrDefault(reason, 0);
    }

    public Step nextStep(UUID u, String reason) {
        Step[] all = LADDER.getOrDefault(reason, LADDER.get("spam"));
        return all[Math.min(offences(u, reason), all.length - 1)];
    }

    /** Hands out what the template says; the count goes up in ban and mute themselves. */
    public Step applyTemplate(String by, OfflinePlayer target, String reason) {
        Step s = nextStep(target.getUniqueId(), reason);
        if (s.ban()) ban(by, target, "key:" + reason, s.dur());
        else mute(by, target, "key:" + reason, s.dur());
        return s;
    }

    private void count(UUID u, String reason) {
        if (reason == null || !reason.startsWith("key:")) return;
        PlayerData d = plugin.dataStore().peek(u);
        if (d == null) return;
        d.punishCounts.merge(reason.substring(4), 1, Integer::sum);
        plugin.dataStore().markDirty();
    }

    public static final List<String> REASONS = List.of("cheating", "toxicity", "spam", "advertising", "griefing", "inappropriate");

    private final RedlineCore plugin;
    private final File file;
    private final Map<UUID, Entry> bans = new ConcurrentHashMap<>();
    private final Map<UUID, Entry> mutes = new ConcurrentHashMap<>();
    private final Set<UUID> frozen = ConcurrentHashMap.newKeySet();

    public Punishments(RedlineCore plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "punishments.yml");
    }

    // ---------------------------------------------------------------- storage

    public void load() {
        YamlConfiguration y = YamlConfiguration.loadConfiguration(file);
        read(y.getConfigurationSection("bans"), bans);
        read(y.getConfigurationSection("mutes"), mutes);
    }

    private static void read(ConfigurationSection s, Map<UUID, Entry> into) {
        if (s == null) return;
        for (String k : s.getKeys(false)) {
            ConfigurationSection e = s.getConfigurationSection(k);
            if (e == null) continue;
            UUID u = UUID.fromString(k);
            into.put(u, new Entry(e.getString("type"), u, e.getString("name"), e.getString("reason"), e.getString("by"),
                    e.getLong("created"), e.getLong("until"), e.getStringList("proof")));
        }
    }

    private synchronized void save() {
        YamlConfiguration y = new YamlConfiguration();
        write(y, "bans", bans);
        write(y, "mutes", mutes);
        try {
            y.save(file);
        } catch (IOException ex) {
            plugin.getLogger().severe("Could not save punishments.yml: " + ex.getMessage());
        }
    }

    private static void write(YamlConfiguration y, String path, Map<UUID, Entry> from) {
        from.forEach((u, e) -> {
            String p = path + "." + u;
            y.set(p + ".type", e.type());
            y.set(p + ".name", e.name());
            y.set(p + ".reason", e.reason());
            y.set(p + ".by", e.by());
            y.set(p + ".created", e.created());
            y.set(p + ".until", e.until());
            if (!e.proof().isEmpty()) y.set(p + ".proof", e.proof());
        });
    }

    /** A player's UUID changed: their bans and mutes follow them. */
    public void migrate(UUID from, UUID to) {
        for (Map<UUID, Entry> map : List.of(bans, mutes)) {
            Entry e = map.remove(from);
            if (e != null) map.put(to, new Entry(e.type(), to, e.name(), e.reason(), e.by(), e.created(), e.until(), e.proof()));
        }
        if (frozen.remove(from)) frozen.add(to);
        save();
    }

    /** An active ban on this name under any UUID (so a new UUID can't dodge it). */
    private Entry banByName(String name) {
        for (Entry e : bans.values()) if (e.name() != null && e.name().equalsIgnoreCase(name) && !e.expired()) return e;
        return null;
    }

    public Entry ban(UUID u) {
        return active(bans, u);
    }

    public Entry mute(UUID u) {
        return active(mutes, u);
    }

    private Entry active(Map<UUID, Entry> map, UUID u) {
        Entry e = map.get(u);
        if (e != null && e.expired()) {
            map.remove(u);
            save();
            return null;
        }
        return e;
    }

    public List<Entry> activeBans() {
        bans.keySet().forEach(this::ban);
        return new ArrayList<>(bans.values());
    }

    public List<Entry> activeMutes() {
        mutes.keySet().forEach(this::mute);
        return new ArrayList<>(mutes.values());
    }

    public boolean isFrozen(Player p) {
        return frozen.contains(p.getUniqueId());
    }

    // ---------------------------------------------------------------- text helpers

    /** Preset reasons are stored as "key:spam" and shown in each reader's language; custom ones as "text:...". */
    public static String reasonText(Language l, String reason) {
        if (reason == null) return "-";
        if (reason.startsWith("key:")) return Lang.t(l, "pun.reason." + reason.substring(4));
        return MiniMessage.miniMessage().escapeTags(reason.startsWith("text:") ? reason.substring(5) : reason);
    }

    public static String remaining(Language l, Entry e) {
        if (e.until() <= 0) return Lang.t(l, "word.permanent");
        long s = Math.max(0, (e.until() - System.currentTimeMillis()) / 1000);
        long d = s / 86400, h = s % 86400 / 3600, m = s % 3600 / 60;
        return (d > 0 ? d + "d " : "") + (d > 0 || h > 0 ? h + "h " : "") + m + "m";
    }

    public static String expires(Language l, Entry e) {
        return e.until() <= 0 ? Lang.t(l, "word.never") : new SimpleDateFormat("dd.MM.yyyy HH:mm").format(new Date(e.until()));
    }

    private static long until(Dur d) {
        return d.length == null ? -1 : System.currentTimeMillis() + d.length.toMillis();
    }

    private Language langOf(UUID u) {
        PlayerData d = plugin.dataStore().peek(u);
        return Language.of(d == null ? null : d.lang);
    }

    /** Tell every online staff member (and the console), each in their own language. */
    public void staff(String key, java.util.function.Function<Language, Object[]> args) {
        staff(key, args, List.of());
    }

    /** The same with the messages it is about under it. */
    private void staff(String key, java.util.function.Function<Language, Object[]> args, List<String> proof) {
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (Rank.level(p) < Rank.STAFF) continue;
            Language l = Lang.of(p);
            p.sendMessage(Text.mm(Lang.t(l, "staff.prefix") + Lang.t(l, key, args.apply(l))));
            for (String line : ChatProof.withTitle(l, proof)) p.sendMessage(Text.mm(line));
        }
        Bukkit.getConsoleSender().sendMessage(Text.mm(Lang.t(Language.EN, "staff.prefix") + Lang.t(Language.EN, key, args.apply(Language.EN))));
        for (String line : ChatProof.withTitle(Language.EN, proof)) Bukkit.getConsoleSender().sendMessage(Text.mm(line));
        StringBuilder text = new StringBuilder(Lang.t(Language.CS, key, args.apply(Language.CS)));
        for (String line : ChatProof.withTitle(Language.CS, proof)) text.append('\n').append(line);
        plugin.discord().staffLog(key, text.toString());
    }

    /** Tells the punished player which messages it was for. */
    void showProof(Player p, List<String> proof) {
        for (String line : ChatProof.withTitle(Lang.of(p), proof)) p.sendMessage(Text.mm(line));
    }

    // ---------------------------------------------------------------- actions

    public void warn(Player staff, Player target, String reason) {
        warn(staff.getName(), target, reason);
    }

    /** By name: also for the chat moderation ("AutoMod"). */
    public void warn(String by, Player target, String reason) {
        warn(by, target, reason, List.of());
    }

    public void warn(String by, Player target, String reason, List<String> proof) {
        plugin.weekly().punished("warn", by);
        PlayerData d = plugin.data(target);
        d.warnings++;
        plugin.dataStore().markDirty();
        Language l = Lang.of(target);
        target.showTitle(Title.title(Text.mm(Lang.t(l, "pun.warn.title")), Text.mm("<white>" + reasonText(l, reason)),
                Title.Times.times(Duration.ofMillis(200), Duration.ofSeconds(4), Duration.ofMillis(800))));
        Lang.msg(target, "pun.warn.chat", by, reasonText(l, reason));
        showProof(target, proof);
        target.playSound(target.getLocation(), Sound.BLOCK_NOTE_BLOCK_BASS, 1f, 0.5f);
        staff("staff.warn", lang -> new Object[]{by, target.getName(), reasonText(lang, reason)}, proof);
    }

    public void mute(Player staff, OfflinePlayer target, String reason, Dur dur) {
        mute(staff.getName(), target, reason, dur);
    }

    public void mute(String by, OfflinePlayer target, String reason, Dur dur) {
        mute(by, target, reason, dur, List.of());
    }

    public void mute(String by, OfflinePlayer target, String reason, Dur dur, List<String> proof) {
        count(target.getUniqueId(), reason);
        plugin.weekly().punished("mute", by);
        Entry e = new Entry("mute", target.getUniqueId(), target.getName(), reason, by, System.currentTimeMillis(), until(dur), proof);
        mutes.put(target.getUniqueId(), e);
        save();
        Player online = target.getPlayer();
        if (online != null) {
            Language l = Lang.of(online);
            Lang.msg(online, "pun.mute.you", dur.label(l), reasonText(l, reason));
            showProof(online, proof);
        }
        staff("staff.mute", lang -> new Object[]{by, target.getName(), reasonText(lang, reason), dur.label(lang)}, proof);
    }

    public void unmute(Player staff, UUID target, String name) {
        unmute(staff.getName(), target, name);
    }

    public void unmute(String by, UUID target, String name) {
        if (mutes.remove(target) == null) return;
        save();
        Player online = Bukkit.getPlayer(target);
        if (online != null) Lang.msg(online, "pun.unmuted.you");
        staff("staff.unmute", lang -> new Object[]{by, name});
    }

    public void kick(Player staff, Player target, String reason) {
        plugin.weekly().punished("kick", staff.getName());
        Language l = Lang.of(target);
        target.kick(Text.mm(Lang.t(l, "pun.screen.kick", reasonText(l, reason), staff.getName())));
        staff("staff.kick", lang -> new Object[]{staff.getName(), target.getName(), reasonText(lang, reason)});
    }

    public void ban(Player staff, OfflinePlayer target, String reason, Dur dur) {
        ban(staff.getName(), target, reason, dur);
    }

    public void ban(String by, OfflinePlayer target, String reason, Dur dur) {
        ban(by, target, reason, dur, List.of());
    }

    /** The messages are for the banned player and the team only, never for the public ban notices. */
    public void ban(String by, OfflinePlayer target, String reason, Dur dur, List<String> proof) {
        count(target.getUniqueId(), reason);
        plugin.weekly().punished("ban", by);
        Entry e = new Entry("ban", target.getUniqueId(), target.getName(), reason, by, System.currentTimeMillis(), until(dur), proof);
        bans.put(target.getUniqueId(), e);
        save();
        Player online = target.getPlayer();
        if (online != null) online.kick(Text.mm(banScreen(Lang.of(online), e)));
        staff("staff.ban", lang -> new Object[]{by, target.getName(), reasonText(lang, reason), dur.label(lang)}, proof);
        plugin.discord().banned(target.getName(), reasonText(Language.CS, reason), dur.label(Language.CS), by);
        // the whole server hears the thunder and reads who got banned, by whom, why and for how long
        for (Player o : Bukkit.getOnlinePlayers()) {
            Language l = Lang.of(o);
            o.sendMessage(Text.mm(" "));
            o.sendMessage(Text.mm(Lang.t(l, "pun.ban.broadcast", target.getName(), by, reasonText(l, reason), dur.label(l))));
            o.sendMessage(Text.mm(" "));
            o.playSound(o.getLocation(), org.bukkit.Sound.ENTITY_LIGHTNING_BOLT_THUNDER, 0.6f, 1f);
        }
    }

    public void unban(Player staff, UUID target, String name) {
        unban(staff.getName(), target, name);
    }

    public void unban(String by, UUID target, String name) {
        if (bans.remove(target) == null) return;
        save();
        staff("staff.unban", lang -> new Object[]{by, name});
        plugin.discord().unbanned(name, by);
    }

    /** By name, for a player who can't be online: false when nobody of that name is banned. */
    public boolean unbanByName(String by, String name) {
        for (Entry en : bans.values()) {
            if (en.name() != null && en.name().equalsIgnoreCase(name)) {
                unban(by, en.target(), en.name());
                return true;
            }
        }
        return false;
    }

    /** The names of everyone banned, for Tab. */
    public java.util.List<String> bannedNames() {
        return bans.values().stream().map(Entry::name).filter(java.util.Objects::nonNull).sorted().toList();
    }

    /** The block of ice each frozen player stands in (a display, so no real block is ever placed). */
    private final Map<UUID, org.bukkit.entity.BlockDisplay> ice = new ConcurrentHashMap<>();
    private org.bukkit.scheduler.BukkitTask iceTask;

    public void toggleFreeze(Player staff, Player target) {
        boolean now = frozen.add(target.getUniqueId());
        if (!now) frozen.remove(target.getUniqueId());
        if (now) encase(target);
        else thaw(target.getUniqueId());
        Lang.msg(target, now ? "pun.frozen" : "pun.unfrozen");
        staff(now ? "staff.freeze" : "staff.unfreeze", lang -> new Object[]{staff.getName(), target.getName()});
    }

    private void encase(Player p) {
        thaw(p.getUniqueId());
        Location at = p.getLocation();
        org.bukkit.entity.BlockDisplay d = p.getWorld().spawn(new Location(at.getWorld(), at.getX() - 0.55, at.getY() - 0.02, at.getZ() - 0.55), org.bukkit.entity.BlockDisplay.class, b -> {
            b.setBlock(org.bukkit.Material.ICE.createBlockData());
            b.setTransformation(new org.bukkit.util.Transformation(new org.joml.Vector3f(), new org.joml.AxisAngle4f(), new org.joml.Vector3f(1.1f, 2.05f, 1.1f), new org.joml.AxisAngle4f()));
            b.setPersistent(false);
            b.setBrightness(new org.bukkit.entity.Display.Brightness(15, 15));
        });
        ice.put(p.getUniqueId(), d);
        p.getWorld().playSound(at, Sound.BLOCK_GLASS_PLACE, 1f, 0.6f);
        p.getWorld().spawnParticle(org.bukkit.Particle.SNOWFLAKE, at.clone().add(0, 1, 0), 40, 0.4, 0.8, 0.4, 0.02);
        if (iceTask == null) iceTask = Bukkit.getScheduler().runTaskTimer(plugin, this::iceTick, 1L, 5L);
    }

    private void thaw(UUID u) {
        org.bukkit.entity.BlockDisplay d = ice.remove(u);
        if (d != null) {
            d.getWorld().playSound(d.getLocation(), Sound.BLOCK_GLASS_BREAK, 1f, 1.2f);
            d.remove();
        }
        Player p = Bukkit.getPlayer(u);
        if (p != null) p.setFreezeTicks(0);
    }

    /** Keeps the ice on the player (a teleport by staff moves them) and the frost on their screen, without its damage. */
    private void iceTick() {
        for (Map.Entry<UUID, org.bukkit.entity.BlockDisplay> e : ice.entrySet()) {
            Player p = Bukkit.getPlayer(e.getKey());
            org.bukkit.entity.BlockDisplay d = e.getValue();
            if (p == null || !frozen.contains(e.getKey())) {
                thaw(e.getKey());
                continue;
            }
            Location at = p.getLocation();
            Location want = new Location(at.getWorld(), at.getX() - 0.55, at.getY() - 0.02, at.getZ() - 0.55);
            if (!d.isValid() || !d.getWorld().equals(at.getWorld())) {
                encase(p);
                return;
            }
            if (d.getLocation().distanceSquared(want) > 0.01) d.teleport(want);
            p.setFreezeTicks(Math.min(p.getMaxFreezeTicks() - 10, 130));
        }
    }

    private String banScreen(Language l, Entry e) {
        String s = Lang.t(l, "pun.screen.ban", reasonText(l, e.reason()), expires(l, e), e.by());
        return e.proof().isEmpty() ? s : s + "\n\n" + String.join("\n", ChatProof.withTitle(l, e.proof()));
    }

    // ---------------------------------------------------------------- enforcement

    private boolean isStaff(UUID u) {
        PlayerData d = plugin.dataStore().peek(u);
        if (d != null && Rank.of(d.rank).level >= Rank.STAFF) return true;
        return Bukkit.getOperators().stream().anyMatch(o -> o.getUniqueId().equals(u));
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onPreLogin(AsyncPlayerPreLoginEvent e) {
        UUID u = e.getUniqueId();
        Entry ban = ban(u);
        if (ban == null) ban = banByName(e.getName());
        if (ban != null) {
            e.disallow(AsyncPlayerPreLoginEvent.Result.KICK_BANNED, Text.mm(banScreen(langOf(u), ban)));
            return;
        }
        if (plugin.getConfig().getBoolean("maintenance") && !isStaff(u)) {
            e.disallow(AsyncPlayerPreLoginEvent.Result.KICK_OTHER, Text.mm(Lang.t(langOf(u), "maintenance.screen")));
        }
    }

    /** With maintenance on, everyone who isn't staff is sent away. */
    public void kickNonStaff() {
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (Rank.level(p) < Rank.STAFF) p.kick(Text.mm(Lang.t(p, "maintenance.screen")));
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onMove(PlayerMoveEvent e) {
        if (!frozen.contains(e.getPlayer().getUniqueId()) || !e.hasChangedPosition()) return;
        Location back = e.getFrom().clone();
        back.setYaw(e.getTo().getYaw());
        back.setPitch(e.getTo().getPitch());
        e.setTo(back);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        frozen.remove(e.getPlayer().getUniqueId());
        thaw(e.getPlayer().getUniqueId());
    }
}
