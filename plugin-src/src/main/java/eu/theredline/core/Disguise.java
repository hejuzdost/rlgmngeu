package eu.theredline.core;

import com.destroystokyo.paper.profile.PlayerProfile;
import com.destroystokyo.paper.profile.ProfileProperty;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * /skin: wear anyone's skin. /name: staff, YouTubers and streamers play under a fake name
 * with that player's skin and no rank tag, so nobody recognises (or follows) them.
 * Skins are fetched from Mojang, so this also works on an offline-mode (warez) server.
 */
public final class Disguise implements Listener {
    private static final Pattern NAME = Pattern.compile("[A-Za-z0-9_]{3,16}");
    private static final Pattern ID = Pattern.compile("\"id\"\\s*:\\s*\"([0-9a-fA-F]{32})\"");
    private static final Pattern VALUE = Pattern.compile("\"value\"\\s*:\\s*\"([^\"]+)\"");
    private static final Pattern SIGNATURE = Pattern.compile("\"signature\"\\s*:\\s*\"([^\"]+)\"");

    /** A skin as Mojang signs it. */
    public record Skin(String value, String signature) {}

    private final RedlineCore plugin;
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();
    private final Map<String, Skin> cache = new ConcurrentHashMap<>();
    private final Map<UUID, String> realNames = new ConcurrentHashMap<>();
    private final Map<UUID, Skin> original = new ConcurrentHashMap<>();
    private final Map<UUID, Long> cooldown = new ConcurrentHashMap<>();
    /**
     * Paper keeps the account name when the profile changes, so the client would still draw the real name
     * over the head: that one is hidden (NameTags) and this text follows the player instead.
     */
    private final Map<UUID, org.bukkit.entity.TextDisplay> tags = new java.util.HashMap<>();

    public Disguise(RedlineCore plugin) {
        this.plugin = plugin;
        Bukkit.getScheduler().runTaskTimer(plugin, this::moveTags, 1L, 1L);
        Bukkit.getScheduler().runTaskTimer(plugin, this::showTags, 10L, 10L);
    }

    /** The name everyone else sees: the /name nick while disguised. */
    public String shownName(Player p) {
        String nick = plugin.dataStore().get(p.getUniqueId()).nick;
        return nick != null ? nick : p.getName();
    }

    /** {@link #shownName} for any message others read (chat, titles, scoreboards, Discord); null-safe. */
    public static String shown(Player p) {
        return p == null ? "?" : RedlineCore.get().disguise().shownName(p);
    }

    /**
     * The level a nick shows in the tab and over the head: made up (the real one could give the player away), the
     * same every time for the same nick, somewhere a normal player would be.
     */
    public int fakeLevel(Player p) {
        String nick = plugin.dataStore().get(p.getUniqueId()).nick;
        return nick == null ? plugin.data(p).level : 4 + Math.floorMod(nick.toLowerCase().hashCode(), 27);
    }

    private void moveTags() {
        tags.entrySet().removeIf(en -> {
            Player p = Bukkit.getPlayer(en.getKey());
            org.bukkit.entity.TextDisplay td = en.getValue();
            if (p == null || !nicked(p) || !td.isValid()) {
                td.remove();
                return true;
            }
            org.bukkit.Location at = p.getLocation().add(0, p.isSneaking() ? 2.05 : 2.3, 0);
            if (!td.getWorld().equals(at.getWorld())) {
                td.remove();
                return true;
            }
            td.teleport(at);
            return false;
        });
        for (Player p : Bukkit.getOnlinePlayers()) if (nicked(p) && !tags.containsKey(p.getUniqueId())) spawnTag(p);
    }

    private void spawnTag(Player p) {
        org.bukkit.entity.TextDisplay td = p.getWorld().spawn(p.getLocation().add(0, 2.3, 0), org.bukkit.entity.TextDisplay.class, t -> {
            t.setPersistent(false);
            t.setVisibleByDefault(false);
            t.setBillboard(org.bukkit.entity.Display.Billboard.CENTER);
            t.setTeleportDuration(1);
            t.setShadowed(false);
        });
        td.text(Text.mm(plugin.names().flag(p, p) + " " + nickTag(p) + "<gray>" + shownName(p) + " " + Levels.tag(p, p)));
        tags.put(p.getUniqueId(), td);
        showTags();
    }

    /** The tag is seen by whoever sees the player (not by the player, not when names are hidden, e.g. in Find the Spy). */
    private void showTags() {
        tags.forEach((id, td) -> {
            Player p = Bukkit.getPlayer(id);
            if (p == null) return;
            for (Player v : td.getWorld().getPlayers()) {
                if (v != p && v.canSee(p) && !plugin.names().isHidden(p) && p.getGameMode() != org.bukkit.GameMode.SPECTATOR) v.showEntity(plugin, td);
                else v.hideEntity(plugin, td);
            }
        });
    }

    /** Tab entry: the nick (the client would show the account name otherwise). */
    private void updateTab(Player p) {
        PlayerData d = plugin.dataStore().get(p.getUniqueId());
        if (d.nick == null) p.playerListName(null);
        else p.playerListName(Text.mm(plugin.names().flag(p, p) + " " + nickTag(p) + "<gray>" + d.nick + " " + Levels.tag(p, p)));
        org.bukkit.entity.TextDisplay td = tags.remove(p.getUniqueId());
        if (td != null) td.remove();
    }

    /** The rank tag of a nick ("" for none). */
    private String nickTag(Player p) {
        Rank r = Rank.shown(p);
        if (r == Rank.DEFAULT) return "";
        // the same drawn badge the tab shows for everyone else (the old text tag only without one)
        return (PackArt.hasBadge(r) ? "<white>" + (char) (PackArt.BADGE + r.ordinal()) + "</white>" : r.tag) + " ";
    }

    /** The account name, even while disguised. */
    public String realName(Player p) {
        return realNames.getOrDefault(p.getUniqueId(), p.getName());
    }

    public boolean nicked(Player p) {
        String nick = plugin.dataStore().get(p.getUniqueId()).nick;
        return nick != null;
    }

    private static boolean mayNick(Player p) {
        Rank r = Rank.of(p);
        return Rank.level(p) >= Rank.STAFF || r == Rank.YOUTUBER || r == Rank.STREAMER;
    }

    // ---------------------------------------------------------------- Mojang lookups

    /** Looks a skin up by player name (cached; completes with null when there is no such account). */
    public CompletableFuture<Skin> fetch(String name) {
        String key = name.toLowerCase();
        Skin cached = cache.get(key);
        if (cached != null) return CompletableFuture.completedFuture(cached);
        return CompletableFuture.supplyAsync(() -> {
            try {
                String idJson = get("https://api.mojang.com/users/profiles/minecraft/" + name);
                Matcher id = idJson == null ? null : ID.matcher(idJson);
                if (id == null || !id.find()) return null;
                String prof = get("https://sessionserver.mojang.com/session/minecraft/profile/" + id.group(1) + "?unsigned=false");
                if (prof == null) return null;
                Matcher v = VALUE.matcher(prof), s = SIGNATURE.matcher(prof);
                if (!v.find() || !s.find()) return null;
                Skin skin = new Skin(v.group(1), s.group(1));
                cache.put(key, skin);
                return skin;
            } catch (Exception e) {
                plugin.getLogger().warning("Skin lookup for " + name + " failed: " + e.getMessage());
                return null;
            }
        });
    }

    private String get(String url) throws Exception {
        HttpRequest req = HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(8)).GET().build();
        HttpResponse<String> r;
        try {
            r = http.send(req, HttpResponse.BodyHandlers.ofString());
        } catch (java.io.IOException e) {
            // Mojang closes idle connections ("EOF reached", "request not processed by peer"): a new one works
            r = http.send(req, HttpResponse.BodyHandlers.ofString());
        }
        return r.statusCode() == 200 ? r.body() : null;
    }

    // ---------------------------------------------------------------- applying

    /** Rebuilds the player's profile from their saved nick and skin. */
    private void apply(Player p, Skin skin) {
        PlayerData d = plugin.dataStore().get(p.getUniqueId());
        String name = d.nick != null ? d.nick : realName(p);
        String oldName = p.getName();
        PlayerProfile prof = Bukkit.createProfile(p.getUniqueId(), name);
        Skin s = skin != null ? skin : original.get(p.getUniqueId());
        if (s != null) prof.setProperty(new ProfileProperty("textures", s.value(), s.signature()));
        try {
            p.setPlayerProfile(prof);
        } catch (RuntimeException e) {
            plugin.getLogger().warning("Could not change the profile of " + realName(p) + ": " + e.getMessage());
        }
        p.displayName(net.kyori.adventure.text.Component.text(name));
        updateTab(p);
        plugin.names().forget(oldName);
        plugin.names().refreshTarget(p);
        // (their own view too; what the others see of each other hasn't changed)
        plugin.names().refreshViewer(p);
    }

    /** Applies the saved skin (or the player's own Mojang skin when they have none, e.g. warez accounts). */
    private void restore(Player p) {
        PlayerData d = plugin.dataStore().get(p.getUniqueId());
        // the VIP ran out: a borrowed skin goes, the player's own comes back
        if (d.skin != null && Vip.tier(p) == 0) {
            d.skin = null;
            plugin.dataStore().markDirty();
            Lang.msg(p, "skin.expired");
        }
        String skinOf = d.nick != null ? (d.nickSkin != null ? d.nickSkin : d.nick) : d.skin;
        if (skinOf == null) {
            // back to their own: the one the game gave them, else the skin of their name, else the default
            if (original.containsKey(p.getUniqueId())) {
                apply(p, null);
                return;
            }
            skinOf = realName(p);
        }
        String target = skinOf;
        fetch(target).thenAccept(skin -> Bukkit.getScheduler().runTask(plugin, () -> {
            if (p.isOnline()) apply(p, skin); // also with no skin found: the name and the profile come back anyway
        }));
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onJoin(PlayerJoinEvent e) {
        Player p = e.getPlayer();
        realNames.put(p.getUniqueId(), p.getName());
        // someone disguised as this player's real name drops the disguise
        for (Player o : Bukkit.getOnlinePlayers()) {
            if (o.equals(p) || !o.getName().equalsIgnoreCase(p.getName())) continue;
            plugin.dataStore().get(o.getUniqueId()).nick = null;
            Lang.msg(o, "name.reset", realName(o));
            Bukkit.getScheduler().runTask(plugin, () -> restore(o));
        }
        for (ProfileProperty pp : p.getPlayerProfile().getProperties())
            if (pp.getName().equals("textures") && pp.getSignature() != null) original.put(p.getUniqueId(), new Skin(pp.getValue(), pp.getSignature()));
        PlayerData d = plugin.dataStore().get(p.getUniqueId());
        if (d.nick != null && !mayNick(p)) d.nick = null;
        if (d.nick != null) e.joinMessage(null); // don't give the disguise away
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (p.isOnline()) restore(p);
        }, 10L);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        UUID u = e.getPlayer().getUniqueId();
        if (plugin.dataStore().get(u).nick != null) e.quitMessage(null);
        realNames.remove(u);
        original.remove(u);
        org.bukkit.entity.TextDisplay td = tags.remove(u);
        if (td != null) td.remove();
    }

    // ---------------------------------------------------------------- commands

    private boolean cooldown(Player p) {
        long now = System.currentTimeMillis();
        Long last = cooldown.get(p.getUniqueId());
        if (last != null && now - last < 15_000 && Rank.level(p) < Rank.STAFF) {
            Lang.msg(p, "skin.cooldown", (15_000 - (now - last)) / 1000 + 1);
            return true;
        }
        cooldown.put(p.getUniqueId(), now);
        return false;
    }

    /** /skin <player> (VIP and up) | /skin reset (everyone) */
    public void skinCommand(Player p, String[] args) {
        if (args.length == 0) {
            Lang.msg(p, "skin.usage");
            return;
        }
        PlayerData d = plugin.data(p);
        if (args[0].equalsIgnoreCase("reset")) {
            d.skin = null;
            plugin.dataStore().markDirty();
            Lang.msg(p, "skin.reset");
            original.remove(p.getUniqueId());
            restore(p);
            return;
        }
        // another player's skin is a VIP perk; going back to your own is for everyone
        if (Vip.tier(p) == 0) {
            Lang.msg(p, "vip.only");
            Lang.msg(p, "skin.reset.hint");
            return;
        }
        if (!NAME.matcher(args[0]).matches()) {
            Lang.msg(p, "skin.invalid", args[0]);
            return;
        }
        if (cooldown(p)) return;
        String target = args[0];
        Lang.msg(p, "skin.loading", target);
        fetch(target).thenAccept(skin -> Bukkit.getScheduler().runTask(plugin, () -> {
            if (!p.isOnline()) return;
            if (skin == null) {
                Lang.msg(p, "skin.notfound", target);
                return;
            }
            d.skin = target;
            plugin.dataStore().markDirty();
            apply(p, skin);
            Lang.msg(p, "skin.done", target);
        }));
    }

    /** /name <name> [skin] | /name reset */
    public void nameCommand(Player p, String[] args) {
        if (!mayNick(p)) {
            Lang.msg(p, "name.noperm");
            return;
        }
        if (args.length == 0) {
            nickMenu(p);
            return;
        }
        PlayerData d = plugin.data(p);
        if (args[0].equalsIgnoreCase("reset")) {
            resetNick(p);
            return;
        }
        String nick = args[0];
        if (!NAME.matcher(nick).matches()) {
            Lang.msg(p, "skin.invalid", nick);
            return;
        }
        Player online = Bukkit.getPlayerExact(nick);
        UUID known = plugin.dataStore().find(nick);
        if ((online != null && !online.equals(p)) || (known != null && !known.equals(p.getUniqueId()))) {
            Lang.msg(p, "name.taken", nick);
            return;
        }
        if (cooldown(p)) return;
        String skinOf = args.length > 1 ? args[1] : nick;
        String rank = args.length > 2 ? args[2] : d.nickRank;
        putOn(p, nick, skinOf, rank);
    }

    /** Puts the nick on: name, whose skin, which rank (the player's own skin is kept for later). */
    private void putOn(Player p, String nick, String skinOf, String rank) {
        PlayerData d = plugin.data(p);
        Lang.msg(p, "skin.loading", skinOf);
        fetch(skinOf).thenAccept(skin -> Bukkit.getScheduler().runTask(plugin, () -> {
            if (!p.isOnline()) return;
            d.nick = nick;
            d.nickSkin = skin != null ? skinOf : null;
            d.nickRank = rank == null || rank.equals("DEFAULT") ? null : rank;
            plugin.dataStore().markDirty();
            apply(p, skin);
            Lang.msg(p, "name.done", nick, skin != null ? skinOf : "-");
        }));
    }

    public void resetNick(Player p) {
        PlayerData d = plugin.data(p);
        if (d.nick == null) {
            Lang.msg(p, "nick.none");
            return;
        }
        d.nick = null;
        d.nickSkin = null;
        d.nickRank = null;
        plugin.dataStore().markDirty();
        Lang.msg(p, "name.reset", realName(p));
        restore(p);
    }

    // ---------------------------------------------------------------- the nick menu (/nick)

    private static final String[] NAME_A = {"Kral", "Drak", "Stin", "Blesk", "Liska", "Vlk", "Tygr", "Rytir", "Pirat", "Ninja", "Sova", "Orel", "Medved", "Kostlivec", "Mag"};
    private static final String[] NAME_B = {"Cz", "Pro", "Master", "Hrac", "X", "Gamer", "Boss", "Sk", "MC", "Legend"};
    /** Skins of real accounts to pick from at random. */
    private static final String[] SKINS = {"Notch", "jeb_", "Dinnerbone", "Grumm", "Technoblade", "Dream", "CaptainSparklez", "Ph1LzA",
            "TommyInnit", "Skeppy", "BadBoyHalo", "Sapnap", "GeorgeNotFound", "Herobrine"};
    private static final String[] RANKS = {"DEFAULT", "VIP", "VIP_PLUS"};

    /** What is being put together in the menu: name, skin, rank. */
    private final Map<UUID, String[]> drafts = new ConcurrentHashMap<>();

    private String randomName() {
        java.util.concurrent.ThreadLocalRandom r = java.util.concurrent.ThreadLocalRandom.current();
        for (int i = 0; i < 20; i++) {
            String n = NAME_A[r.nextInt(NAME_A.length)] + NAME_B[r.nextInt(NAME_B.length)] + (r.nextInt(3) == 0 ? "" : String.valueOf(r.nextInt(10, 999)));
            if (n.length() <= 16 && Bukkit.getPlayerExact(n) == null && plugin.dataStore().find(n) == null) return n;
        }
        return "Hrac" + r.nextInt(1000, 9999);
    }

    private static String randomSkin() {
        return SKINS[java.util.concurrent.ThreadLocalRandom.current().nextInt(SKINS.length)];
    }

    private static String rankLabel(Player p, String rank) {
        Rank r = Rank.of(rank);
        return r == Rank.DEFAULT ? Lang.t(p, "nick.rank.none") : "<" + r.color + "><bold>" + (r == Rank.VIP_PLUS ? "VIP+" : "VIP");
    }

    /** /nick: pick a name, a skin and a rank, then put it on (or take the nick off). */
    public void nickMenu(Player p) {
        if (!mayNick(p)) {
            Lang.msg(p, "name.noperm");
            return;
        }
        PlayerData d = plugin.data(p);
        String[] dr = drafts.computeIfAbsent(p.getUniqueId(), k -> new String[]{
                d.nick != null ? d.nick : randomName(), d.nickSkin != null ? d.nickSkin : randomSkin(), d.nickRank != null ? d.nickRank : "DEFAULT"});
        Menu m = Menu.look(p, MenuLook.NICK, Lang.t(p, "nick.menu.title"));
        m.chip(0, 3, Items.make(org.bukkit.Material.NAME_TAG, Lang.t(p, "nick.menu.name", dr[0]), Lang.lines(p, "nick.menu.name.lore")), e -> {
            if (e.isRightClick()) plugin.chat().ask(p, "nick.menu.name.ask", n -> {
                String nn = n.trim();
                if (!NAME.matcher(nn).matches()) Lang.msg(p, "skin.invalid", nn);
                else dr[0] = nn;
                nickMenu(p);
            });
            else {
                dr[0] = randomName();
                nickMenu(p);
            }
        });
        org.bukkit.inventory.ItemStack head = Items.make(org.bukkit.Material.PLAYER_HEAD, Lang.t(p, "nick.menu.skin", dr[1]), Lang.lines(p, "nick.menu.skin.lore"));
        org.bukkit.inventory.meta.SkullMeta sm = (org.bukkit.inventory.meta.SkullMeta) head.getItemMeta();
        sm.setPlayerProfile(Bukkit.createProfile(dr[1]));
        head.setItemMeta(sm);
        m.chip(3, 3, head, e -> {
            if (e.isRightClick()) plugin.chat().ask(p, "nick.menu.skin.ask", n -> {
                String nn = n.trim();
                if (!NAME.matcher(nn).matches()) Lang.msg(p, "skin.invalid", nn);
                else dr[1] = nn;
                nickMenu(p);
            });
            else {
                dr[1] = randomSkin();
                nickMenu(p);
            }
        });
        Rank shown = Rank.of(dr[2]);
        m.chip(6, 3, Items.make(shown == Rank.VIP_PLUS ? org.bukkit.Material.GOLD_BLOCK : shown == Rank.VIP ? org.bukkit.Material.EMERALD_BLOCK : org.bukkit.Material.STONE,
                Lang.t(p, "nick.menu.rank", rankLabel(p, dr[2])), Lang.lines(p, "nick.menu.rank.lore")), e -> {
            int i = java.util.Arrays.asList(RANKS).indexOf(dr[2]);
            dr[2] = RANKS[(i + 1) % RANKS.length];
            nickMenu(p);
        });
        m.chip(9, 5, Items.glow(Items.make(org.bukkit.Material.LIME_DYE, Lang.t(p, "nick.menu.apply"), Lang.lines(p, "nick.menu.apply.lore", dr[0], dr[1], rankLabel(p, dr[2])))), e -> {
            p.closeInventory();
            String nick = dr[0];
            Player online = Bukkit.getPlayerExact(nick);
            UUID known = plugin.dataStore().find(nick);
            if ((online != null && !online.equals(p)) || (known != null && !known.equals(p.getUniqueId()))) {
                Lang.msg(p, "name.taken", nick);
                return;
            }
            if (cooldown(p)) return;
            drafts.remove(p.getUniqueId());
            putOn(p, nick, dr[1], dr[2]);
        });
        if (d.nick != null)
            m.chip(14, 4, Items.make(org.bukkit.Material.BARRIER, Lang.t(p, "nick.menu.reset"), Lang.lines(p, "nick.menu.reset.lore", realName(p))), e -> {
                p.closeInventory();
                drafts.remove(p.getUniqueId());
                resetNick(p);
            });
        m.fill(org.bukkit.Material.BLACK_STAINED_GLASS_PANE);
        p.openInventory(m.getInventory());
    }
}
