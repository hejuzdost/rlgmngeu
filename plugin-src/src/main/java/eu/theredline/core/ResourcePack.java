package eu.theredline.core;

import com.sun.net.httpserver.HttpServer;
import net.kyori.adventure.resource.ResourcePackInfo;
import net.kyori.adventure.resource.ResourcePackRequest;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerResourcePackStatusEvent;

import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.Polygon;
import java.awt.RenderingHints;
import java.awt.geom.Line2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/**
 * Builds a tiny resource pack with the English and Czech flags as font glyphs,
 * serves it over HTTP and sends it to every player who joins.
 * Players without the pack see a text tag ([EN] / [CZ]) instead of the flag.
 */
public final class ResourcePack implements Listener {
    private static final UUID PACK_ID = UUID.fromString("6f1c2a4e-7d1b-4c43-9a5e-2b8d1e0f7a11");
    private final RedlineCore plugin;
    private final Set<UUID> loaded = ConcurrentHashMap.newKeySet();
    private final Set<UUID> settled = ConcurrentHashMap.newKeySet();
    /** Players whose client answered the pack request at all (some clients with packs disabled stay silent). */
    private final Set<UUID> answered = ConcurrentHashMap.newKeySet();
    private byte[] zip;
    private String sha1;
    private HttpServer http;

    public ResourcePack(RedlineCore plugin) {
        this.plugin = plugin;
    }

    public void start() {
        plugin.getConfig().addDefault("resource-pack.port", 8164);
        plugin.getConfig().addDefault("resource-pack.public-url", "");
        plugin.getConfig().addDefault("resource-pack.required", true);
        plugin.getConfig().addDefault("resource-pack.menu-backgrounds", true);
        try {
            zip = buildZip();
            sha1 = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-1").digest(zip));
            // a copy on disk, for uploading to a pack host when port 8164 can't be reached from outside
            java.nio.file.Files.write(plugin.cache("rlgmng-pack.zip").toPath(), zip);
            serve(plugin.getConfig().getInt("resource-pack.port"), 1);
        } catch (Exception e) {
            plugin.getLogger().warning("Resource pack disabled: " + e.getMessage());
            zip = null;
        }
    }

    /**
     * Serves the pack over HTTP. Right after a restart the old server may still hold the port for a few
     * seconds: then it is tried again every 2 s (up to 15 times) instead of leaving everyone without the pack.
     */
    private void serve(int port, int attempt) {
        try {
            // a slow or stuck downloader must not hold up everyone else's pack
            System.setProperty("sun.net.httpserver.maxReqTime", "20");
            System.setProperty("sun.net.httpserver.maxRspTime", "120");
            System.setProperty("sun.net.httpserver.idleInterval", "15");
            http = HttpServer.create(new InetSocketAddress(port), 64);
            http.setExecutor(java.util.concurrent.Executors.newFixedThreadPool(8, r -> {
                Thread t = new Thread(r, "RLGMNG-pack-http");
                t.setDaemon(true);
                return t;
            }));
            http.createContext("/redline.zip", ex -> {
                ex.getResponseHeaders().add("Content-Type", "application/zip");
                ex.sendResponseHeaders(200, zip.length);
                try (OutputStream o = ex.getResponseBody()) {
                    o.write(zip);
                }
            });
            // the crew.sk shop's URL callback (secret path): VIP after a purchase
            http.createContext("/shop/", ex -> plugin.vip().shopCallback(ex));
            http.start();
            plugin.getLogger().info("Serving the flag resource pack on port " + port + (attempt > 1 ? " (attempt " + attempt + ")" : ""));
        } catch (java.net.BindException e) {
            http = null;
            if (attempt >= 15) {
                plugin.getLogger().warning("Resource pack: port " + port + " is still in use after 30 s - is another server running? " + e.getMessage());
                return;
            }
            if (attempt == 1) plugin.getLogger().warning("Resource pack: port " + port + " is busy, trying again...");
            org.bukkit.Bukkit.getScheduler().runTaskLater(plugin, () -> serve(port, attempt + 1), 40L);
        } catch (java.io.IOException e) {
            plugin.getLogger().warning("Resource pack: the web server could not start: " + e.getMessage());
        }
    }

    public void stop() {
        if (http != null) http.stop(0);
    }

    /**
     * The pack goes out while the player is still connecting (the "joining world" screen), before any world is
     * loaded. Sent after joining, the game had to load the pack and then rebuild the whole world on screen, which
     * made joining slow. If it isn't loaded here (declined, too slow), the waiting room asks again as before.
     */
    @EventHandler
    public void onConfigure(io.papermc.paper.event.connection.configuration.AsyncPlayerConnectionConfigureEvent e) {
        if (zip == null || !plugin.getConfig().getBoolean("resource-pack.during-login", true)) return;
        var c = e.getConnection();
        UUID id = c.getProfile().getId();
        if (id == null) return;
        long start = System.currentTimeMillis();
        java.util.concurrent.CompletableFuture<net.kyori.adventure.resource.ResourcePackStatus> done = new java.util.concurrent.CompletableFuture<>();
        try {
            c.getAudience().sendResourcePacks(ResourcePackRequest.resourcePackRequest()
                    .packs(ResourcePackInfo.resourcePackInfo(PACK_ID, URI.create(url(c.getVirtualHost())), sha1))
                    .required(plugin.getConfig().getBoolean("resource-pack.required"))
                    .prompt(PROMPT)
                    .replace(false)
                    .callback((uuid, status, audience) -> { if (!status.intermediate()) done.complete(status); })
                    .build());
            // the connection waits here (this event runs off the main thread); a slow PC gets 90 s
            var status = done.get(90, java.util.concurrent.TimeUnit.SECONDS);
            if (status == net.kyori.adventure.resource.ResourcePackStatus.SUCCESSFULLY_LOADED) {
                loaded.add(id);
                settled.add(id);
                answered.add(id);
            }
            plugin.getLogger().info("Resource pack while connecting: " + c.getProfile().getName() + " " + status + " in "
                    + (System.currentTimeMillis() - start) / 100 / 10.0 + " s");
        } catch (Exception ex) {
            plugin.getLogger().info("Resource pack while connecting: " + c.getProfile().getName() + " not loaded (" + ex.getClass().getSimpleName() + "), asking again in the game");
        }
    }

    private static final net.kyori.adventure.text.Component PROMPT = Text.mm(Text.BRAND
            + "\n<gray>Grafika serveru: menu, modely, zvuky a vlajky\n<dark_gray>Server graphics: menus, models, sounds and flags");

    /** Where the pack is downloaded from: the public address, or this server on the address the player came in by. */
    private String url(InetSocketAddress vh) {
        String url = plugin.getConfig().getString("resource-pack.public-url", "");
        if (!url.isBlank()) return url;
        String host = vh != null && vh.getHostString() != null && !vh.getHostString().isBlank() ? vh.getHostString() : "localhost";
        return "http://" + host + ":" + plugin.getConfig().getInt("resource-pack.port") + "/redline.zip";
    }

    /** True when this player can see flag glyphs. */
    public boolean hasPack(Player p) {
        return loaded.contains(p.getUniqueId());
    }

    /** True once the player accepted, declined or failed the pack (or no pack is configured). */
    public boolean settled(Player p) {
        return zip == null || settled.contains(p.getUniqueId());
    }

    /** How many times a player is asked to accept the pack before being let go. */
    private static final int ASKS = 5;
    private final java.util.Map<UUID, Integer> asks = new ConcurrentHashMap<>();

    public void send(Player p) {
        asks.put(p.getUniqueId(), 1);
        // not straight away: the client still shows "loading terrain", and closing that screen also closed
        // the pack prompt before the player could answer
        Bukkit.getScheduler().runTaskLater(plugin, () -> { if (p.isOnline() && !hasPack(p)) ask(p); }, 40L);
    }

    /** One request; a decline asks again (see onStatus) until the {@link #ASKS}th. */
    private void ask(Player p) {
        if (zip == null) return;
        int attempt = asks.getOrDefault(p.getUniqueId(), 1);
        answered.remove(p.getUniqueId());
        p.sendResourcePacks(ResourcePackRequest.resourcePackRequest()
                .packs(ResourcePackInfo.resourcePackInfo(PACK_ID, URI.create(url(p.getVirtualHost())), sha1))
                .required(plugin.getConfig().getBoolean("resource-pack.required"))
                .prompt(PROMPT)
                .replace(false)
                .build());
        if (!plugin.getConfig().getBoolean("resource-pack.required")) {
            // never leave someone waiting forever (e.g. the download hangs)
            Bukkit.getScheduler().runTaskLater(plugin, () -> settle(p), 20L * 15);
            return;
        }
        // required: no answer in 15 s (the prompt got closed somehow) asks again, up to the fifth time; still not loaded
        // 2 minutes after the last request = out (an older request's timers stand down)
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (!p.isOnline() || asks.getOrDefault(p.getUniqueId(), 0) != attempt || answered.contains(p.getUniqueId()) || hasPack(p)) return;
            if (attempt < ASKS) {
                asks.put(p.getUniqueId(), attempt + 1);
                Lang.msg(p, "pack.again", attempt + 1, ASKS);
                ask(p);
            } else kickNoPack(p, true);
        }, 20L * 15);
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (p.isOnline() && asks.getOrDefault(p.getUniqueId(), 0) == attempt && !hasPack(p)) kickNoPack(p, false);
        }, 20L * 120);
    }

    private void kickNoPack(Player p, boolean declined) {
        plugin.getLogger().info(p.getName() + " kicked: resource pack " + (declined ? "declined or no answer" : "not loaded"));
        p.kick(Text.mm(Text.BRAND + "\n\n" + (declined
                ? "<red><bold>Resource pack je povinný!</bold>\n<gray>Připoj se znovu a stažení <white>povol</white>.\n<dark_gray>(Upravit server → Resource packy: Povolit)\n\n"
                  + "<red><bold>The resource pack is required!</bold>\n<gray>Rejoin and <white>accept</white> the download.\n<dark_gray>(Edit server → Server Resource Packs: Enabled)"
                : "<red><bold>Resource pack se nepodařilo stáhnout.</bold>\n<gray>Zkus se připojit znovu.\n\n"
                  + "<red><bold>The resource pack failed to download.</bold>\n<gray>Please try joining again.")));
    }

    private void settle(Player p) {
        if (!p.isOnline() || !settled.add(p.getUniqueId())) return;
        plugin.names().refreshViewer(p);
        // out of the waiting room into the lobby
        if (plugin.packRoom().isIn(p)) {
            plugin.lobby().sendToLobby(p, true);
            plugin.lobby().applyHolograms(p);
        }
        plugin.lobby().onPackSettled(p);
    }

    @EventHandler
    public void onStatus(PlayerResourcePackStatusEvent e) {
        Player p = e.getPlayer();
        answered.add(p.getUniqueId());
        switch (e.getStatus()) {
            case SUCCESSFULLY_LOADED -> {
                loaded.add(p.getUniqueId());
                settle(p);
                plugin.names().refreshViewer(p);
            }
            case DECLINED, FAILED_DOWNLOAD, INVALID_URL, FAILED_RELOAD, DISCARDED -> {
                loaded.remove(p.getUniqueId());
                if (plugin.getConfig().getBoolean("resource-pack.required")) {
                    // the pack carries flags, hats and other visuals, so it is mandatory: a "no" is asked again, five times in all
                    int attempt = asks.getOrDefault(p.getUniqueId(), 1);
                    if (e.getStatus() == PlayerResourcePackStatusEvent.Status.DECLINED && attempt < ASKS) {
                        asks.put(p.getUniqueId(), attempt + 1);
                        Lang.msg(p, "pack.again", attempt + 1, ASKS);
                        p.showTitle(net.kyori.adventure.title.Title.title(Text.mm(Lang.t(p, "pack.again.title")), Text.mm(Lang.t(p, "pack.again.sub", attempt + 1, ASKS)),
                                net.kyori.adventure.title.Title.Times.times(java.time.Duration.ofMillis(200), java.time.Duration.ofSeconds(4), java.time.Duration.ofMillis(500))));
                        p.playSound(p.getLocation(), org.bukkit.Sound.BLOCK_NOTE_BLOCK_BASS, 1f, 0.7f);
                        Bukkit.getScheduler().runTaskLater(plugin, () -> { if (p.isOnline()) ask(p); }, 30L);
                        return;
                    }
                    kickNoPack(p, e.getStatus() == PlayerResourcePackStatusEvent.Status.DECLINED);
                    return;
                }
                settle(p);
            }
            default -> {}
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        loaded.remove(e.getPlayer().getUniqueId());
        settled.remove(e.getPlayer().getUniqueId());
        answered.remove(e.getPlayer().getUniqueId());
        asks.remove(e.getPlayer().getUniqueId());
    }

    // ---------------------------------------------------------------- pack contents

    private byte[] buildZip() throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (ZipOutputStream z = new ZipOutputStream(bytes)) {
            put(z, "pack.mcmeta", """
                    {"pack":{"description":"rlgmng.eu flags","pack_format":97,"min_format":97,"max_format":200}}""");
            put(z, "assets/minecraft/font/default.json", ("""
                    {"providers":[
                      {"type":"bitmap","file":"redline:font/flag_en.png","ascent":7,"height":8,"chars":["\\uE100"]},
                      {"type":"bitmap","file":"redline:font/flag_cs.png","ascent":7,"height":8,"chars":["\\uE101"]},
                      {"type":"bitmap","file":"redline:font/flag_sk.png","ascent":7,"height":8,"chars":["\\uE102"]},
                      {"type":"bitmap","file":"redline:font/flag_de.png","ascent":7,"height":8,"chars":["\\uE103"]},
                      {"type":"bitmap","file":"redline:font/flag_pl.png","ascent":7,"height":8,"chars":["\\uE104"]},
                      {"type":"bitmap","file":"redline:font/flag_at.png","ascent":7,"height":8,"chars":["\\uE105"]},
                      {"type":"bitmap","file":"redline:font/flag_us.png","ascent":7,"height":8,"chars":["\\uE106"]},
                      {"type":"bitmap","file":"redline:font/flag_england.png","ascent":7,"height":8,"chars":["\\uE107"]},
                      {"type":"bitmap","file":"redline:font/coin.png","ascent":7,"height":8,"chars":["\\uE110"]},
                      {"type":"bitmap","file":"redline:font/logo.png","ascent":42,"height":50,"chars":["\\uE120"]},
                      {"type":"bitmap","file":"redline:font/logo.png","ascent":26,"height":40,"chars":["\\uE122"]},
                      {"type":"bitmap","file":"redline:font/emblem.png","ascent":8,"height":9,"chars":["\\uE121"]},
                      {"type":"bitmap","file":"redline:font/hud_clock.png","ascent":7,"height":8,"chars":["\\uE140"]},
                      {"type":"bitmap","file":"redline:font/hud_flag.png","ascent":7,"height":8,"chars":["\\uE141"]},
                      {"type":"bitmap","file":"redline:font/hud_cash.png","ascent":7,"height":8,"chars":["\\uE142"]},
                      {"type":"bitmap","file":"redline:font/hud_star.png","ascent":7,"height":8,"chars":["\\uE143"]},
                      {"type":"bitmap","file":"redline:font/hud_person.png","ascent":7,"height":8,"chars":["\\uE144"]},
                      @PANELS@@BADGES@{"type":"space","advances":{"\\uF001":-8,"\\uF002":-169,"\\uF003":-1}}
                    ]}""").replace("@BADGES@", PackArt.badgeProviders() + NameBadges.providers() + DuelRank.providers() + LevelBadge.providers()).replace("@PANELS@", PackArt.panelProviders() + CompassArt.providers() + MenuLook.providers()));
            // HUD icons, the title font, boss bar skins and flat item icons (PackIcons)
            String[] hudNames = {"clock", "flag", "cash", "star", "person"};
            int hi = 0;
            for (BufferedImage img : PackIcons.hud().values()) put(z, "assets/redline/textures/font/hud_" + hudNames[hi++] + ".png", png(img));
            put(z, "assets/rlgmng/font/title.json", PackIcons.titleFont());
            put(z, "assets/rlgmng/textures/font/title.png", png(PackIcons.titleSheet()));
            put(z, "assets/rlgmng/textures/font/title_accents.png", png(PackIcons.titleAccentSheet()));
            for (var skin : SkinArt.all().entrySet()) put(z, "assets/rlgmng/textures/entity/npc/" + skin.getKey() + ".png", png(skin.getValue()));
            for (var bar : PackIcons.bossBars().entrySet())
                put(z, "assets/minecraft/textures/gui/sprites/boss_bar/" + bar.getKey() + ".png", png(bar.getValue()));
            var flat = PackIcons.icons();
            flat.putAll(MenuLook.icons());
            // the compass menu's own background, with the names of the games in it
            for (Lang.Language l : Lang.Language.values()) put(z, "assets/redline/textures/font/" + CompassArt.file(l) + ".png", png(CompassArt.image(l, flat)));
            for (MenuLook look : MenuLook.values()) for (Lang.Language l : Lang.Language.values()) put(z, "assets/redline/textures/font/" + look.file(l) + ".png", png(look.image(l, flat)));
            // the board on the right: its panels, letters and little pictures
            for (var font : SideArt.fonts().entrySet()) put(z, "assets/rlgmng/font/" + font.getKey() + ".json", font.getValue());
            for (var piece : SideArt.textures(flat).entrySet()) put(z, "assets/rlgmng/textures/side/" + piece.getKey() + ".png", png(piece.getValue()));
            // the pieces every other menu is painted from while it opens
            put(z, "assets/rlgmng/font/menu.json", MenuPaint.font());
            var pictures = new java.util.HashMap<>(flat);
            pictures.putAll(FactoryArt.icons());
            for (var piece : MenuPaint.textures(pictures).entrySet()) put(z, "assets/rlgmng/textures/menu/" + piece.getKey() + ".png", png(piece.getValue()));
            // the heads of Build Battle: skins that are in the pack
            for (var head : eu.theredline.core.bb.BbHeads.textures().entrySet()) put(z, "assets/rlgmng/textures/head/" + head.getKey() + ".png", png(head.getValue()));
            for (var icon : flat.entrySet()) {
                put(z, "assets/rlgmng/items/" + icon.getKey() + ".json",
                        "{\"model\":{\"type\":\"minecraft:model\",\"model\":\"rlgmng:item/icons/" + icon.getKey() + "\"}}");
                put(z, "assets/rlgmng/models/item/icons/" + icon.getKey() + ".json",
                        "{\"parent\":\"minecraft:item/generated\",\"textures\":{\"layer0\":\"rlgmng:item/icons/" + icon.getKey() + "\"}}");
                put(z, "assets/rlgmng/textures/item/icons/" + icon.getKey() + ".png", png(icon.getValue()));
            }
            for (Rank r : Rank.values()) if (PackArt.hasBadge(r)) put(z, "assets/redline/textures/font/badge_" + r.name().toLowerCase() + ".png", png(PackArt.badge(r)));
            for (var lv : LevelBadge.images().entrySet()) put(z, "assets/redline/textures/font/" + lv.getKey() + ".png", png(lv.getValue()));
            for (DuelRank.Tier t : DuelRank.TIERS) put(z, "assets/redline/textures/font/rank_" + t.id() + ".png", png(DuelRank.image(t)));
            for (String id : NameBadges.ART.keySet()) {
                Cosmetics.Cosmetic c = Cosmetics.byId(id);
                put(z, "assets/redline/textures/font/" + id + ".png", png(NameBadges.image(id, c != null && c.rarity() == Cosmetics.Rarity.RELIC)));
            }
            // sounds (CC0, Freesound.org)
            put(z, "assets/rlgmng/sounds.json", Sfx.json());
            // one file can serve several sound events: each goes into the zip once
            java.util.Set<String> soundFiles = new java.util.LinkedHashSet<>();
            for (var files : Sfx.FILES.values()) soundFiles.addAll(files);
            for (String file : soundFiles) {
                try (java.io.InputStream in = plugin.getResource("sounds/" + file + ".ogg")) {
                    if (in != null) put(z, "assets/rlgmng/sounds/sfx/" + file + ".ogg", in.readAllBytes());
                }
            }
            try (java.io.InputStream in = plugin.getResource("sounds/credits.txt")) {
                if (in != null) put(z, "credits.txt", in.readAllBytes());
            }
            // coin, menu panels and the logo pieces (PackArt)
            put(z, "assets/redline/textures/font/coin.png", png(PackArt.coin()));
            // the pause menu: dark buttons with a red edge, the logo instead of the words "Game Menu"
            String[] buttons = {"button", "button_highlighted", "button_disabled"};
            for (int i = 0; i < buttons.length; i++) {
                put(z, "assets/minecraft/textures/gui/sprites/widget/" + buttons[i] + ".png", png(PackArt.button(i)));
                put(z, "assets/minecraft/textures/gui/sprites/widget/" + buttons[i] + ".png.mcmeta",
                        "{\"gui\":{\"scaling\":{\"type\":\"nine_slice\",\"width\":200,\"height\":20,\"border\":{\"left\":20,\"top\":4,\"right\":20,\"bottom\":4}}}}");
            }
            String[][] langs = {{"en_us", "Back to the game", "Leave the server"}, {"cs_cz", "Zpět do hry", "Odejít ze serveru"}, {"sk_sk", "Späť do hry", "Odísť zo servera"},
                    {"de_de", "Zurück zum Spiel", "Server verlassen"}, {"pl_pl", "Wróć do gry", "Opuść serwer"}};
            for (String[] l : langs)
                put(z, "assets/minecraft/lang/" + l[0] + ".json", "{\"menu.game\":\"\uE122\",\"menu.returnToGame\":\"§f" + l[1] + "\",\"menu.disconnect\":\"§c" + l[2] + "\","
                        // the "Server Links" button and its screen say what is behind them
                        + "\"menu.server_links\":\"§9Discord§f, §6VIP §fa další\",\"menu.server_links.title\":\"Odkazy RLGMNG\"}");
            for (PackArt.Theme t : PackArt.Theme.values()) for (int rows = 1; rows <= 6; rows++)
                put(z, "assets/redline/textures/font/" + PackArt.panelFile(rows, t) + ".png", png(PackArt.panelImage(rows, t)));
            // the logo: the emblem from the web (shield with the R and PLAY RED) - in the tab, /help and the pause menu
            try (java.io.InputStream in = plugin.getResource("images/emblem.jpg")) {
                put(z, "assets/redline/textures/font/logo.png", png(PackArt.emblem(ImageIO.read(in), 160)));
            }
            try (java.io.InputStream in = plugin.getResource("images/logo_board.png")) {
                BufferedImage logo = ImageIO.read(in);
                put(z, "assets/redline/textures/font/emblem.png", png(PackArt.crop(logo, 392, 200, 116, 116, 32)));
            }
            // plain glass (blocks and panes): the vanilla one is nearly invisible; the mcmeta has to come along, a pack's texture does not take the vanilla one
            put(z, "assets/minecraft/textures/block/glass.png", png(PackArt.glass()));
            put(z, "assets/minecraft/textures/block/glass.png.mcmeta", "{\"texture\":{\"mipmap_strategy\":\"mean\"}}");
            // invisible filler for menus with a drawn panel
            put(z, "assets/rlgmng/items/blank.json", "{\"model\":{\"type\":\"minecraft:empty\"}}");
            // equipment that draws nothing (the factory cars' horse saddle)
            put(z, "assets/rlgmng/equipment/none.json", "{\"layers\":{}}");
            // flags: chat glyphs, and player heads painted with the flag (menu items rlgmng:flag_<key>)
            for (var flag : flags().entrySet()) {
                put(z, "assets/redline/textures/font/flag_" + flag.getKey() + ".png", png(flag.getValue()));
                put(z, "assets/rlgmng/textures/entity/flag/" + flag.getKey() + ".png", png(flagSkin(flag.getValue())));
                put(z, "assets/rlgmng/items/flag_" + flag.getKey() + ".json",
                        "{\"model\":{\"type\":\"minecraft:special\",\"base\":\"minecraft:item/template_skull\","
                                + "\"model\":{\"type\":\"minecraft:head\",\"kind\":\"player\",\"texture\":\"rlgmng:flag/" + flag.getKey() + "\"},"
                                // as in vanilla player_head.json: flip the head the right way up and centre it in the slot
                                + "\"transformation\":{\"left_rotation\":[1,0,0,0],\"right_rotation\":[0,0,0,1],\"scale\":[1,1,1],\"translation\":[0.5,0,0.5]}}}");
            }
            // 3D hat models: an item definition pointing at a block-texture model
            for (var piece : DecorModels.all().entrySet()) {
                put(z, "assets/rlgmng/items/" + piece.getKey() + ".json",
                        "{\"model\":{\"type\":\"minecraft:model\",\"model\":\"rlgmng:item/" + piece.getKey() + "\"}}");
                put(z, "assets/rlgmng/models/item/" + piece.getKey() + ".json", piece.getValue());
            }
            // Roguelike Tower: chests, riddles, furniture (each with a painted texture of its own)
            for (var piece : TowerModels.all().entrySet()) {
                put(z, "assets/rlgmng/items/" + piece.getKey() + ".json",
                        "{\"model\":{\"type\":\"minecraft:model\",\"model\":\"rlgmng:item/tower/" + piece.getKey() + "\"}}");
                put(z, "assets/rlgmng/models/item/tower/" + piece.getKey() + ".json", TowerModels.json(piece.getKey(), piece.getValue()));
                put(z, "assets/rlgmng/textures/item/tower/" + piece.getKey() + ".png", png(piece.getValue().texture));
            }
            // boots, capes and wings: the worn look (equipment layer) and a flat menu icon
            for (var wear : WearArt.textures().entrySet()) {
                String id = wear.getKey(), layer = wear.getValue().getKey();
                put(z, "assets/rlgmng/equipment/" + id + ".json", "{\"layers\":{\"" + layer + "\":[{\"texture\":\"rlgmng:" + id + "\"}]}}");
                put(z, "assets/rlgmng/textures/entity/equipment/" + layer + "/" + id + ".png", png(wear.getValue().getValue()));
            }
            for (var icon : WearArt.icons().entrySet()) {
                put(z, "assets/rlgmng/items/" + icon.getKey() + ".json",
                        "{\"model\":{\"type\":\"minecraft:model\",\"model\":\"rlgmng:item/wear/" + icon.getKey() + "\"}}");
                put(z, "assets/rlgmng/models/item/wear/" + icon.getKey() + ".json",
                        "{\"parent\":\"minecraft:item/generated\",\"textures\":{\"layer0\":\"rlgmng:item/wear/" + icon.getKey() + "\"}}");
                put(z, "assets/rlgmng/textures/item/wear/" + icon.getKey() + ".png", png(icon.getValue()));
            }
            for (var hat : HatModels.all().entrySet()) {
                put(z, "assets/rlgmng/items/" + hat.getKey() + ".json",
                        "{\"model\":{\"type\":\"minecraft:model\",\"model\":\"rlgmng:item/" + hat.getKey() + "\"}}");
                put(z, "assets/rlgmng/models/item/" + hat.getKey() + ".json", hat.getValue());
            }
            // Redline Factory: own blocks (note block states), 3D models, icons and their painted textures
            put(z, "assets/minecraft/blockstates/note_block.json", FactoryBlocks.blockstates());
            for (var model : FactoryArt.blockModels().entrySet())
                put(z, "assets/rlgmng/models/block/factory/" + model.getKey() + ".json", model.getValue());
            for (var tex : FactoryArt.textures().entrySet())
                put(z, "assets/rlgmng/textures/block/factory/" + tex.getKey() + ".png", png(tex.getValue()));
            for (var anim : FactoryArt.animations().entrySet())
                put(z, "assets/rlgmng/textures/block/factory/" + anim.getKey() + ".png.mcmeta", anim.getValue());
            // Pillars: weapons, gadgets, lucky blocks, hearts and icons
            for (var f : eu.theredline.core.pl.PlModels.files().entrySet())
                put(z, f.getKey(), f.getValue() instanceof BufferedImage img ? png(img) : f.getValue().toString().getBytes(StandardCharsets.UTF_8));
            // BedWars: the Core, engines, crystals over the generators, gadgets
            for (var f : eu.theredline.core.bw.BwModels.files().entrySet())
                put(z, f.getKey(), f.getValue() instanceof BufferedImage img ? png(img) : f.getValue().toString().getBytes(StandardCharsets.UTF_8));
            // the gadgets of the lobby: what they look like in the hand and what they put into the world
            for (var f : GadgetModels.files().entrySet())
                put(z, f.getKey(), f.getValue() instanceof BufferedImage img ? png(img) : f.getValue().toString().getBytes(StandardCharsets.UTF_8));
            // Find the Spy: police uniform, prisoner jumpsuit, handcuffs
            for (var f : eu.theredline.core.spy.SpyArt.files().entrySet())
                put(z, f.getKey(), f.getValue() instanceof BufferedImage img ? png(img) : f.getValue().toString().getBytes(StandardCharsets.UTF_8));
            for (var model : FactoryArt.itemModels().entrySet()) {
                put(z, "assets/rlgmng/items/" + model.getKey() + ".json",
                        "{\"model\":{\"type\":\"minecraft:model\",\"model\":\"rlgmng:item/factory/" + model.getKey() + "\"}}");
                put(z, "assets/rlgmng/models/item/factory/" + model.getKey() + ".json", model.getValue());
            }
            for (var icon : FactoryArt.icons().entrySet()) {
                put(z, "assets/rlgmng/items/" + icon.getKey() + ".json",
                        "{\"model\":{\"type\":\"minecraft:model\",\"model\":\"rlgmng:item/factory/" + icon.getKey() + "\"}}");
                put(z, "assets/rlgmng/models/item/factory/" + icon.getKey() + ".json",
                        "{\"parent\":\"minecraft:item/generated\",\"textures\":{\"layer0\":\"rlgmng:item/factory/" + icon.getKey() + "\"}}");
                put(z, "assets/rlgmng/textures/item/factory/" + icon.getKey() + ".png", png(icon.getValue()));
            }
        }
        return bytes.toByteArray();
    }

    private static void put(ZipOutputStream z, String name, String text) throws IOException {
        put(z, name, text.getBytes(StandardCharsets.UTF_8));
    }

    private static void put(ZipOutputStream z, String name, byte[] data) throws IOException {
        ZipEntry e = new ZipEntry(name);
        e.setTime(1_700_000_000_000L); // fixed, so the zip (and its SHA-1) is identical on every start
        z.putNextEntry(e);
        z.write(data);
        z.closeEntry();
    }

    private static byte[] png(BufferedImage img) throws IOException {
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        ImageIO.write(img, "png", o);
        return o.toByteArray();
    }

    private static final int W = 48, H = 32;

    /** Every flag by key: language glyphs (en, cs) and regions. */
    private static Map<String, BufferedImage> flags() {
        Map<String, BufferedImage> m = new LinkedHashMap<>();
        m.put("en", unionJack());
        m.put("cs", czech());
        m.put("sk", slovakia());
        m.put("de", stripes(new Color(0x000000), new Color(0xDD0000), new Color(0xFFCE00)));
        m.put("pl", stripes(Color.WHITE, new Color(0xDC143C)));
        m.put("at", stripes(new Color(0xC8102E), Color.WHITE, new Color(0xC8102E)));
        m.put("us", usa());
        m.put("england", england());
        return m;
    }

    /** A 4x player skin whose head is the flag on every side, with a darker rim on the hat layer. */
    private static BufferedImage flagSkin(BufferedImage flag) {
        int s = 4, face = 8 * s;
        BufferedImage img = new BufferedImage(64 * s, 64 * s, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = img.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        // head faces: top, bottom, right, front, left, back
        int[][] faces = {{8, 0}, {16, 0}, {0, 8}, {8, 8}, {16, 8}, {24, 8}};
        for (int[] f : faces) g.drawImage(flag, f[0] * s, f[1] * s, face, face, null);
        // hat layer: a thin dark frame round each side face, so the head reads as a flag block
        g.setColor(new Color(0, 0, 0, 70));
        for (int i = 2; i < faces.length; i++) {
            int x = (faces[i][0] + 32) * s, y = faces[i][1] * s;
            g.fillRect(x, y, face, s);
            g.fillRect(x, y + face - s, face, s);
        }
        g.dispose();
        return img;
    }

    private static BufferedImage czech() {
        BufferedImage img = new BufferedImage(W, H, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = img.createGraphics();
        g.setColor(Color.WHITE);
        g.fillRect(0, 0, W, H / 2);
        g.setColor(new Color(0xD7141A));
        g.fillRect(0, H / 2, W, H / 2);
        g.setColor(new Color(0x11457E));
        g.fillPolygon(new Polygon(new int[]{0, W / 2, 0}, new int[]{0, H / 2, H}, 3));
        g.dispose();
        return img;
    }

    /** Horizontal bands, top to bottom. */
    private static BufferedImage stripes(Color... bands) {
        BufferedImage img = new BufferedImage(W, H, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = img.createGraphics();
        for (int i = 0; i < bands.length; i++) {
            g.setColor(bands[i]);
            int y0 = H * i / bands.length, y1 = H * (i + 1) / bands.length;
            g.fillRect(0, y0, W, y1 - y0);
        }
        g.dispose();
        return img;
    }

    private static BufferedImage slovakia() {
        BufferedImage img = stripes(Color.WHITE, new Color(0x0B4EA2), new Color(0xEE1C25));
        Graphics2D g = img.createGraphics();
        // the shield: red with a white double cross on blue hills
        g.setColor(Color.WHITE);
        g.fillRoundRect(9, 5, 16, 22, 6, 6);
        g.setColor(new Color(0xEE1C25));
        g.fillRoundRect(10, 6, 14, 20, 6, 6);
        g.setColor(Color.WHITE);
        g.fillRect(16, 8, 2, 13);
        g.fillRect(13, 11, 8, 2);
        g.fillRect(12, 15, 10, 2);
        g.setColor(new Color(0x0B4EA2));
        g.fillOval(11, 20, 12, 8);
        g.dispose();
        return img;
    }

    private static BufferedImage usa() {
        BufferedImage img = new BufferedImage(W, H, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = img.createGraphics();
        for (int i = 0; i < 13; i++) {
            g.setColor(i % 2 == 0 ? new Color(0xB22234) : Color.WHITE);
            int y0 = H * i / 13, y1 = H * (i + 1) / 13;
            g.fillRect(0, y0, W, y1 - y0);
        }
        g.setColor(new Color(0x3C3B6E));
        g.fillRect(0, 0, 20, H * 7 / 13);
        g.setColor(Color.WHITE);
        for (int y = 2; y < H * 7 / 13 - 1; y += 4) for (int x = 2 + (y / 4 % 2) * 2; x < 19; x += 4) g.fillRect(x, y, 1, 1);
        g.dispose();
        return img;
    }

    private static BufferedImage england() {
        BufferedImage img = new BufferedImage(W, H, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = img.createGraphics();
        g.setColor(Color.WHITE);
        g.fillRect(0, 0, W, H);
        g.setColor(new Color(0xCE1124));
        g.fillRect(W / 2 - 4, 0, 8, H);
        g.fillRect(0, H / 2 - 4, W, 8);
        g.dispose();
        return img;
    }

    private static BufferedImage unionJack() {
        BufferedImage img = new BufferedImage(W, H, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = img.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        Color blue = new Color(0x012169), red = new Color(0xC8102E);
        g.setColor(blue);
        g.fillRect(0, 0, W, H);
        g.setColor(Color.WHITE);
        g.setStroke(new java.awt.BasicStroke(7f));
        g.draw(new Line2D.Float(0, 0, W, H));
        g.draw(new Line2D.Float(W, 0, 0, H));
        g.setColor(red);
        g.setStroke(new java.awt.BasicStroke(2.5f));
        g.draw(new Line2D.Float(0, 0, W, H));
        g.draw(new Line2D.Float(W, 0, 0, H));
        g.setColor(Color.WHITE);
        g.fillRect(W / 2 - 5, 0, 10, H);
        g.fillRect(0, H / 2 - 5, W, 10);
        g.setColor(red);
        g.fillRect(W / 2 - 3, 0, 6, H);
        g.fillRect(0, H / 2 - 3, W, 6);
        g.dispose();
        return img;
    }
}
