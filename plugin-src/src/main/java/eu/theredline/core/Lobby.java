package eu.theredline.core;

import eu.theredline.core.Cosmetics.Cosmetic;
import eu.theredline.core.Lang.Language;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.block.Block;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Snowball;
import org.bukkit.entity.TextDisplay;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.event.entity.FoodLevelChangeEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.event.player.PlayerSwapHandItemsEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scoreboard.Team;
import org.bukkit.util.Transformation;
import org.joml.AxisAngle4f;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Everything about the forest lobby: hotbar, protection, sidebar, crate block. */
public final class Lobby implements Listener {
    private static final String HOLO_TAG = "rl_plugin_holo";
    private static final double POND_RADIUS = 13;
    private static final int ROD_SLOT = 2;
    private final RedlineCore plugin;
    private final Map<Language, List<Entity>> langHolos = new java.util.EnumMap<>(Language.class);

    public Lobby(RedlineCore plugin) {
        this.plugin = plugin;
    }

    public World world() {
        return Bukkit.getWorlds().get(0);
    }

    public boolean isLobby(World w) {
        return w.equals(world());
    }

    public Location spawn() {
        if (Hub.on()) return Hub.spawn(world());
        return new Location(world(), 0.5, 101, 6.5, 180f, 0f);
    }

    /** Centre of the Mystery Crate monument (floor level). */
    public Location crateBlock() {
        return new Location(world(), LobbyBuilder.CRATE[0], LobbyBuilder.Y + 2, LobbyBuilder.CRATE[1]);
    }

    /** Solid ground at x,z on the lobby islands (the spawn if there is none). */
    private Location ground(double x, double z, float yaw) {
        int y = world().getHighestBlockYAt((int) Math.floor(x), (int) Math.floor(z), org.bukkit.HeightMap.MOTION_BLOCKING_NO_LEAVES);
        if (y < LobbyBuilder.Y - 4 || y > LobbyBuilder.Y + 4) return spawn();
        return new Location(world(), x, y + 1, z, yaw, 0f);
    }

    public Location crateSpot() {
        if (Hub.on()) return Hub.crateSpot(world());
        return ground(LobbyBuilder.CRATE[0] - 10.5, LobbyBuilder.CRATE[1] + 0.5, -90f);
    }

    public Location fameSpot() {
        if (Hub.on()) return plugin.leaderboards().hubFameSpot();
        return ground(Leaderboards.PLAZA_X0 + 2.5, Leaderboards.ZC + 0.5, -90f);
    }

    public Location pondSpot() {
        if (Hub.on()) return Hub.pondSpot(world());
        return new Location(world(), LobbyBuilder.POND[0] + 9.5, LobbyBuilder.Y + 1.5, LobbyBuilder.POND[1] - 8.5, 45f, 15f);
    }

    /** Close enough to the pond to get a fishing rod. */
    public boolean nearPond(Player p) {
        Location l = p.getLocation();
        int lo = Hub.on() ? Hub.LAKE_Y - 6 : 97, hi = Hub.on() ? Hub.LAKE_Y + 8 : 107;
        if (!isLobby(l.getWorld()) || l.getY() < lo || l.getY() > hi) return false;
        double dx = l.getX() - LobbyBuilder.POND[0], dz = l.getZ() - LobbyBuilder.POND[1];
        return dx * dx + dz * dz <= POND_RADIUS * POND_RADIUS;
    }

    public void start() {
        // always midday and clear in the lobby (and the game lobby, same world)
        world().setGameRule(org.bukkit.GameRules.ADVANCE_TIME, false);
        world().setGameRule(org.bukkit.GameRules.ADVANCE_WEATHER, false);
        world().setTime(6000);
        world().setStorm(false);
        world().setThundering(false);
        // the old floating-island lobby is gone; it is only built when the hub is switched off
        if (!Hub.on()) LobbyBuilder.ensure(plugin, world());
        if (Hub.on()) {
            // everything that stands or hangs on it is put up again once it is laid
            Hub.ensure(plugin, world(), () -> {
                setupWorld();
                plugin.leaderboards().spawnHub();
                // the banners and the logo need a wall to hang on
                plugin.logoBoard().start();
            });
            Location s = Hub.spawn(world());
            world().setSpawnLocation(s);
        }
        Bukkit.getScheduler().runTaskLater(plugin, this::setupWorld, 40L);
        Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            for (Player p : Bukkit.getOnlinePlayers()) {
                refreshSidebar(p);
                if (isLobby(p.getWorld()) && !plugin.busy(p) && p.getGameMode() != GameMode.CREATIVE) Levels.bar(p, plugin.data(p));
            }
        }, 40L, 40L);
        Bukkit.getScheduler().runTaskTimer(plugin, this::updateRods, 10L, 10L);
        Bukkit.getPluginManager().registerEvents(new StuckTerrain(plugin), plugin);
    }

    /** Hand out the rod at the pond and take it back when the player walks away. */
    private void updateRods() {
        for (Player p : world().getPlayers()) {
            if (p.getGameMode() == GameMode.CREATIVE || p.getGameMode() == GameMode.SPECTATOR || plugin.busy(p)) continue;
            boolean has = "rod".equals(Items.tag(p.getInventory().getItem(ROD_SLOT)));
            boolean near = nearPond(p);
            if (near && !has) {
                p.getInventory().setItem(ROD_SLOT, rod(p));
                p.sendActionBar(Text.mm(Lang.t(p, "rod.grab")));
                p.playSound(p.getLocation(), Sound.ITEM_ARMOR_EQUIP_LEATHER, 0.7f, 1.3f);
            } else if (!near && has) {
                p.getInventory().setItem(ROD_SLOT, null);
                p.sendActionBar(Text.mm(Lang.t(p, "rod.putback")));
            }
        }
    }

    private ItemStack rod(Player p) {
        return Items.tag(Items.unbreakable(Items.make(Material.FISHING_ROD, Lang.t(p, "item.rod.name"), Lang.lines(p, "item.rod.lore"))), "rod");
    }

    /**
     * Floating signs and the village characters. Signs that contain words exist once per
     * language and each player only sees the ones in their language. Nothing here is saved,
     * so it never duplicates across restarts.
     */
    private void setupWorld() {
        for (Entity e : world().getEntities()) if (e.getScoreboardTags().contains(HOLO_TAG)) e.remove();
        langHolos.clear();
        World w = world();
        if (!Hub.on()) label(new Location(w, 0.5, LobbyBuilder.Y + 12.4, LobbyBuilder.BOARD_Z - 0.6), 3f, null, l -> Text.BRAND);
        for (Language l : Language.values()) {
            if (!Hub.on()) label(new Location(w, 0.5, LobbyBuilder.Y + 11.5, LobbyBuilder.BOARD_Z - 0.6), 1.2f, l, x -> Lang.t(x, "holo.subtitle"));
            label(new Location(w, LobbyBuilder.POND[0] + 0.5, LobbyBuilder.Y + 4.4, LobbyBuilder.POND[1] + 0.5), 1f, l, x -> Lang.t(x, "holo.fishing"));
        }
        spawnInfo.clear();
        if (Hub.on()) {
            // the R-in-a-shield crest on the gable of the gate (item models show their front to the entity's back)
            w.spawn(Hub.loc(w, 0.5, HubPlaza.CREST_Y, HubPlaza.GATE_Z + 1.12, 180f), org.bukkit.entity.ItemDisplay.class, d -> {
                ItemStack it = new ItemStack(Material.PAPER);
                var meta = it.getItemMeta();
                meta.setItemModel(new org.bukkit.NamespacedKey("rlgmng", "crest"));
                it.setItemMeta(meta);
                d.setItemStack(it);
                d.setItemDisplayTransform(org.bukkit.entity.ItemDisplay.ItemDisplayTransform.NONE);
                d.setBillboard(Display.Billboard.FIXED);
                d.setBrightness(new Display.Brightness(15, 15));
                d.setViewRange(4f);
                d.setPersistent(false);
                d.addScoreboardTag(HOLO_TAG);
                d.setTransformation(new Transformation(new Vector3f(), new AxisAngle4f(), new Vector3f(11f, 11f, 11f), new AxisAngle4f()));
            });
            // the names of the parts of the plaza, flat on its walls
            for (Language l : Language.values()) {
                sign(Hub.loc(w, -24.9, LobbyBuilder.Y + 9.7, HubPlaza.ARCADE_Z + 0.5, -90f), 4.5f, l, "holo.sign.games");
                sign(Hub.loc(w, 25.9, LobbyBuilder.Y + 9.2, HubPlaza.ARCADE_Z + 0.5, 90f), 3.4f, l, "holo.sign.worlds");
                sign(Hub.loc(w, -HubPlaza.SIGN_X + 1.1, HubPlaza.SIGN_Y, HubPlaza.SIGN_Z + 0.5, -90f), 4f, l, "holo.sign.shop");
                sign(Hub.loc(w, HubPlaza.SIGN_X - 0.1, HubPlaza.SIGN_Y, HubPlaza.SIGN_Z + 0.5, 90f), 4f, l, "holo.sign.community");
                sign(Hub.loc(w, 0.5, LobbyBuilder.Y + 14.05, HubPlaza.HALL_Z - 1.1, 180f), 3.4f, l, "holo.sign.fame");
                sign(Hub.loc(w, 25.9, LobbyBuilder.Y + 7.05, HubPlaza.BAY[4] + 0.5, 90f), 2f, l, "holo.sign.lake");
                // it hangs on ivory stone, where light letters would be lost
                ((TextDisplay) langHolos.get(l).get(langHolos.get(l).size() - 1)).setBackgroundColor(Color.fromARGB(150, 45, 25, 12));
            }
            // on the board left of the spawn's view: the server, who is online and the running coin event
            Location at = Hub.loc(w, 0.5 - HubPlaza.BOARD_X, LobbyBuilder.Y + 1.55, HubPlaza.BOARD_Z + 1.06, 0f);
            for (Language l : Language.values()) {
                label(at, 1.25f, l, x -> spawnInfoText(x));
                ((TextDisplay) langHolos.get(l).get(langHolos.get(l).size() - 1)).setBillboard(Display.Billboard.FIXED);
                spawnInfo.put(l, (TextDisplay) langHolos.get(l).get(langHolos.get(l).size() - 1));
            }
            if (spawnInfoTask == null) spawnInfoTask = Bukkit.getScheduler().runTaskTimer(plugin, () -> spawnInfo.forEach((l, td) -> {
                if (td.isValid()) td.text(Text.mm(spawnInfoText(l)));
            }), 100L, 100L);
        }
        plugin.npcs().spawnAll();
        plugin.parkour().spawnLabels();
        plugin.pads().spawnLabels();
        for (Player p : Bukkit.getOnlinePlayers()) applyHolograms(p);
    }

    private final Map<Language, TextDisplay> spawnInfo = new java.util.EnumMap<>(Language.class);
    private org.bukkit.scheduler.BukkitTask spawnInfoTask;

    private String spawnInfoText(Language l) {
        double boost = plugin.boost();
        String event = boost > 1 ? Lang.t(l, "holo.spawn.boost", boost == Math.floor(boost) ? String.valueOf((long) boost) : String.valueOf(boost))
                : Lang.t(l, "holo.spawn.noevent");
        String brand = Hub.on() ? Text.BRAND + "\n" : "";
        int online = Bukkit.getOnlinePlayers().size();
        return brand + Lang.t(l, "holo.spawn.online", online, Motd.maxShown(online)) + "\n" + event;
    }

    /** Register a sign that only players reading {@code lang} should see. */
    public void addLangHolo(Language lang, Entity e) {
        langHolos.computeIfAbsent(lang, k -> new ArrayList<>()).add(e);
    }

    /** {@code lang} null = the same sign for everyone. */
    private void label(Location at, float scale, Language lang, java.util.function.Function<Language, String> text) {
        TextDisplay td = at.getWorld().spawn(at, TextDisplay.class, d -> {
            d.text(Text.mm(text.apply(lang == null ? Language.EN : lang)));
            d.setBillboard(Display.Billboard.CENTER);
            d.setShadowed(true);
            d.setBackgroundColor(Color.fromARGB(0, 0, 0, 0));
            d.setPersistent(false);
            d.addScoreboardTag(HOLO_TAG);
            d.setTransformation(new Transformation(new Vector3f(), new AxisAngle4f(), new Vector3f(scale, scale, scale), new AxisAngle4f()));
            if (lang != null) d.setVisibleByDefault(false);
        });
        if (lang != null) langHolos.computeIfAbsent(lang, k -> new ArrayList<>()).add(td);
    }

    /** A sign lying flat on a wall, read from the side it faces. */
    private void sign(Location at, float scale, Language lang, String key) {
        label(at, scale, lang, l -> Lang.t(l, key));
        TextDisplay td = (TextDisplay) langHolos.get(lang).get(langHolos.get(lang).size() - 1);
        td.setBillboard(Display.Billboard.FIXED);
        td.setBrightness(new Display.Brightness(15, 15));
        td.setViewRange(2f);
    }

    /** Show this player the signs in their language and hide the others. */
    public void applyHolograms(Player p) {
        plugin.leaderboards().applyHub(p);
        Language mine = Lang.of(p);
        langHolos.forEach((l, list) -> {
            for (Entity e : list) {
                if (l == mine) p.showEntity(plugin, e);
                else p.hideEntity(plugin, e);
            }
        });
    }

    /** After the flag pack is accepted or declined: pick a language on first join, then the welcome. */
    public void onPackSettled(Player p) {
        if (!p.isOnline()) return;
        if (!plugin.accounts().authenticated(p)) {
            // wait for /login (warez players) before the language picker and the welcome
            Bukkit.getScheduler().runTaskLater(plugin, () -> onPackSettled(p), 20L);
            return;
        }
        if (plugin.data(p).lang == null) Menus.language(p, true);
        else welcome(p);
    }

    public void welcome(Player p) {
        PlayerData d = plugin.data(p);
        boolean first = !d.welcomed;
        p.showTitle(net.kyori.adventure.title.Title.title(Text.mm(first ? Lang.t(p, "welcome.first.title") : Text.BRAND),
                Text.mm(Lang.t(p, first ? "welcome.first.subtitle" : "join.subtitle")),
                net.kyori.adventure.title.Title.Times.times(java.time.Duration.ofMillis(500), java.time.Duration.ofMillis(first ? 5000 : 3500), java.time.Duration.ofSeconds(1))));
        // one framed block instead of loose prefixed lines; the first visit adds a short guide
        String rule = "<dark_gray><st>" + " ".repeat(64) + "</st>";
        p.sendMessage(Text.mm(rule));
        p.sendMessage(Text.mm(Lang.t(p, first ? "welcome.head.first" : "welcome.head", p.getName())));
        if (first) for (int i = 1; i <= 4; i++) p.sendMessage(Text.mm(Lang.t(p, "welcome.first." + i)));
        p.sendMessage(Text.mm(Lang.t(p, "welcome.beta")));
        p.sendMessage(Text.mm(Lang.t(p, "welcome.links")));
        p.sendMessage(Text.mm(Lang.t(p, "welcome.party")));
        p.sendMessage(Text.mm(Lang.t(p, "welcome.quests", plugin.quests().doneToday(p), plugin.quests().perDay(p))));
        if (d.discordId == null) p.sendMessage(Text.mm(Lang.t(p, "welcome.discord", plugin.getConfig().getInt("discord.link-reward", 500))));
        p.sendMessage(Text.mm(rule));
        if (!first) {
            p.playSound(p.getLocation(), Sound.BLOCK_AMETHYST_BLOCK_CHIME, 1f, 1f);
            plugin.lobbyTutorial().offer(p);
            return;
        }
        d.welcomed = true;
        Sfx.play(p, Sfx.VICTORY);
        int gift = plugin.getConfig().getInt("welcome-coins", 100);
        plugin.addCoins(p, gift, Lang.t(p, "reason.welcome"));
        Bukkit.getScheduler().runTaskLater(plugin, () -> { if (p.isOnline()) Lang.msg(p, "welcome.gift", gift); }, 60L);
        // and right away: would they like the tour?
        plugin.lobbyTutorial().offer(p);
    }

    /** Re-translate everything this player sees after they switch language. */
    public void languageChanged(Player p) {
        applyHolograms(p);
        if (isLobby(p.getWorld()) && !plugin.crates().inSession(p)) giveLobbyItems(p);
        refreshSidebar(p);
    }

    // ---------------------------------------------------------------- player state

    public void sendToLobby(Player p, boolean teleport) {
        if (plugin.victory().holds(p)) return; // still watching the victory show; it sends them itself
        Spectate.forget(p);
        Spectate.forget(p);
        if (teleport) p.teleport(spawn());
        if (p.getGameMode() != GameMode.CREATIVE) p.setGameMode(GameMode.ADVENTURE);
        // a win celebration (Bridge, Pillars, Duels) makes winners invulnerable; it must not follow them into the next game
        p.setInvulnerable(false);
        var max = p.getAttribute(Attribute.MAX_HEALTH);
        p.setHealth(max != null ? max.getValue() : 20);
        p.setFoodLevel(20);
        p.setFireTicks(0);
        p.setFallDistance(0);
        for (PotionEffect e : p.getActivePotionEffects()) p.removePotionEffect(e.getType());
        p.addPotionEffect(new PotionEffect(PotionEffectType.SATURATION, PotionEffect.INFINITE_DURATION, 0, false, false));
        movementBoost(p, true);
        plugin.names().setHidden(p, false);
        giveLobbyItems(p);
        refreshSidebar(p);
    }

    /** Speed II and Jump Boost III to get around the hub fast - only there, never in the game lobby or a game. */
    public void movementBoost(Player p, boolean on) {
        if (on && isLobby(p.getWorld()) && !plugin.gameLobby().inside(p.getLocation())) {
            p.addPotionEffect(new PotionEffect(PotionEffectType.SPEED, PotionEffect.INFINITE_DURATION, 1, false, false));
            p.addPotionEffect(new PotionEffect(PotionEffectType.JUMP_BOOST, PotionEffect.INFINITE_DURATION, 2, false, false));
            return;
        }
        for (PotionEffectType t : new PotionEffectType[]{PotionEffectType.SPEED, PotionEffectType.JUMP_BOOST}) {
            PotionEffect e = p.getPotionEffect(t);
            if (e != null && e.isInfinite()) p.removePotionEffect(t);
        }
    }

    @EventHandler
    public void onWorldBoost(org.bukkit.event.player.PlayerChangedWorldEvent e) {
        Player p = e.getPlayer();
        boolean lobby = isLobby(p.getWorld());
        movementBoost(p, lobby);
        if (!lobby) dropLobbySaturation(p);
    }

    /** The lobby (and game lobby) keep you fed forever; everywhere else hunger works normally again. */
    public static void dropLobbySaturation(Player p) {
        PotionEffect s = p.getPotionEffect(PotionEffectType.SATURATION);
        if (s != null && s.isInfinite()) p.removePotionEffect(PotionEffectType.SATURATION);
        if (p.getSaturation() > 5f) p.setSaturation(5f);
    }

    /** Effects worth saving in a survival-type world (never the lobby's endless ones). */
    public static List<PotionEffect> savedEffects(Player p) {
        List<PotionEffect> l = new java.util.ArrayList<>();
        for (PotionEffect e : p.getActivePotionEffects()) if (!e.isInfinite()) l.add(e);
        return l;
    }

    /** In the hub itself: not in the game lobby, a game, survival or any other world. */
    public boolean inMainLobby(Player p) {
        return isLobby(p.getWorld()) && !plugin.gameLobby().inside(p.getLocation()) && !plugin.busy(p);
    }

    public void giveLobbyItems(Player p) {
        plugin.vip().refresh(p);
        if (plugin.crates().inSession(p) || plugin.parkour().inRun(p) || plugin.duels().fighting(p) || plugin.disasters().isPlaying(p)) return;
        PlayerInventory inv = p.getInventory();
        inv.clear();
        plugin.cosmetics().heal(p);
        if (plugin.gameLobby().inside(p.getLocation())) {
            // the round starts in a few seconds: nothing to choose any more, just the way back
            if (plugin.gameLobby().startingSoon(p)) {
                plugin.cosmetics().turnOff(p); // so everything comes back if the start is called off
                inv.setItem(8, Items.tag(PackIcons.model(Items.make(Material.RED_DYE, Lang.t(p, "item.tolobby.name")), "duels_lobby"), "to_lobby"));
                return;
            }
            inv.setItem(6, boostItem(p));
            // the game lobby: no compass, just the way back and the game's own extras
            if (plugin.spy().inQueue(p)) inv.setItem(0, Items.tag(PackIcons.model(Items.make(Material.SPYGLASS, Lang.t(p, "item.spyrole.name"), Lang.lines(p, "item.spyrole.lore")), "gl_spy"), "spy_role"));
            if (plugin.bedwars().inQueue(p)) {
                var bw = plugin.bedwars().of(p);
                eu.theredline.core.bw.BwTeam team = bw == null ? null : bw.pref(p);
                inv.setItem(0, Items.tag(Items.make(team == null ? Material.WHITE_WOOL : team.wool(),
                        team == null ? Lang.t(p, "item.teampick.name") : Lang.t(p, "item.teampick.chosen", team.tag + Lang.t(p, team.key())),
                        Lang.lines(p, "item.teampick.lore")), "team_pick"));
                inv.setItem(2, Items.tag(PackIcons.model(Items.make(Material.VILLAGER_SPAWN_EGG, Lang.t(p, "item.bwnpc.name"), Lang.lines(p, "item.bwnpc.lore")), "gl_bwshop"), "bw_npc"));
                inv.setItem(3, eu.theredline.core.bw.BedWars.driveItem(p));
            }
            if (plugin.speedBuilders().inQueue(p)) inv.setItem(0, Items.tag(plugin.speedBuilders().first().styleItem(p, false), "spb_style"));
            if (plugin.speedBuilders().inQueue(p)) inv.setItem(1, Items.tag(plugin.speedBuilders().of(p).modeItem(p), "spb_mode"));
            if (plugin.buildBattle().inQueue(p)) inv.setItem(0, Items.tag(plugin.speedBuilders().first().styleItem(p, true), "bb_style"));
            if (plugin.pillars().inQueue(p) && plugin.pillars().of(p) != null) {
                inv.setItem(0, Items.tag(plugin.pillars().of(p).modifierItem(p), "pl_mod"));
                inv.setItem(2, Items.tag(eu.theredline.core.pl.PlMenus.button(plugin, p), "pl_prog"));
            }
            PartyGames party = plugin.partyGames().of(p);
            if (party != null && party.inQueue(p)) inv.setItem(PartyGames.VOTE_SLOT, Items.tag(party.vote.item(p), "pg_vote"));
            Arena queued = plugin.queuedArena(p);
            if (queued != null && queued.mapNames().length > 1)
                inv.setItem(1, Items.tag(PackIcons.model(Items.make(Material.FILLED_MAP, Lang.t(p, "item.vote.name"), Lang.lines(p, "item.vote.lore")), "gl_vote"), "map_vote"));
            inv.setItem(8, Items.tag(PackIcons.model(Items.make(Material.RED_DYE, Lang.t(p, "item.tolobby.name")), "duels_lobby"), "to_lobby"));
            // something to play with while waiting
            Cosmetic waitGadget = Cosmetics.byId(plugin.data(p).gadget);
            if (waitGadget != null && !plugin.cosmetics().isOff(p)) inv.setItem(4, plugin.cosmetics().gadgetItem(p, waitGadget));
            if (!plugin.cosmetics().isOff(p))
                inv.setItem(7, Items.tag(PackIcons.model(Items.make(Material.ARMOR_STAND, Lang.t(p, "item.wardrobe.name"), Lang.lines(p, "item.wardrobe.lore")), "lobby_wardrobe"), "wardrobe"));
            plugin.cosmetics().applyAll(p);
            return;
        }
        // back in the hub: everything chosen goes back on
        plugin.cosmetics().turnOn(p);
        inv.setItem(0, Items.tag(PackIcons.model(Items.make(Material.COMPASS, Lang.t(p, "item.menu.name"), Lang.lines(p, "item.menu.lore")), "lobby_menu"), "menu"));
        if (nearPond(p)) inv.setItem(ROD_SLOT, rod(p));
        Cosmetic g = Cosmetics.byId(plugin.data(p).gadget);
        if (g != null) inv.setItem(4, plugin.cosmetics().gadgetItem(p, g));
        inv.setItem(6, boostItem(p));
        inv.setItem(3, dailyItem(p));
        inv.setItem(1, Items.tag(PackIcons.model(Items.make(Material.BOOK, Lang.t(p, "item.quests.name", plugin.quests().doneToday(p), plugin.quests().perDay(p)), Lang.lines(p, "item.quests.lore")), "lobby_quests"), "quests"));
        inv.setItem(7, Items.tag(PackIcons.model(Items.make(Material.ARMOR_STAND, Lang.t(p, "item.wardrobe.name"), Lang.lines(p, "item.wardrobe.lore")), "lobby_wardrobe"), "wardrobe"));
        inv.setItem(5, Items.tag(PackIcons.model(Items.glow(Items.make(Material.GOLD_INGOT, Lang.t(p, "item.vip.name"), Lang.lines(p, "item.vip.lore"))), "lobby_vip"), "vip_info"));
        // profile, settings, party and the guide: in the inventory (E), a click opens them
        Menus.inventoryItems(p);
        if (plugin.inAnyQueue(p)) {
            inv.setItem(8, Items.tag(PackIcons.model(Items.make(Material.RED_DYE, Lang.t(p, "item.leave.name")), "lobby_leave"), "leave"));
        }
        plugin.cosmetics().applyAll(p);
    }

    /** The daily reward: shines while today's coins wait. */
    private ItemStack dailyItem(Player p) {
        boolean ready = dailyReady(p);
        PlayerData d = plugin.data(p);
        ItemStack it = Items.make(ready ? Material.SUNFLOWER : Material.CLOCK, Lang.t(p, ready ? "item.daily.ready" : "item.daily.name"),
                Lang.lines(p, ready ? "item.daily.lore.ready" : "item.daily.lore", d.loginStreak));
        if (ready) Items.glow(it);
        return Items.tag(PackIcons.model(it, ready ? "lobby_daily_ready" : "lobby_daily_wait"), "daily");
    }

    /** The boosts (coins and XP apart): how many the player has and the running ones; opens /boost. */
    private ItemStack boostItem(Player p) {
        Boosts b = plugin.boosts();
        ItemStack it = Items.make(Material.EXPERIENCE_BOTTLE, Lang.t(p, "item.boost.name"), Lang.lines(p, "item.boost.lore", b.ownedCount(p),
                state(p, Boosts.Kind.COINS), state(p, Boosts.Kind.XP)));
        if (b.minutesLeft(p, Boosts.Kind.COINS) > 0 || b.minutesLeft(p, Boosts.Kind.XP) > 0) Items.glow(it);
        return Items.tag(PackIcons.model(it, "lobby_boost"), "boost_menu");
    }

    private String state(Player p, Boosts.Kind k) {
        long left = plugin.boosts().minutesLeft(p, k), fr = plugin.boosts().frozenMinutes(p, k);
        return left > 0 ? "<green>x2 <gray>(" + Boosts.left(left) + ")" : fr > 0 ? Lang.t(p, "boost.frozen.state", Boosts.left(fr)) : "<dark_gray>-";
    }

    public void refreshSidebar(Player p) {
        Boards.refresh(plugin, p);
    }

    /** Coins for each day in a row the player shows up (25 on day 1 up to 150 from day 7). */
    private static final int[] DAILY = {25, 40, 60, 80, 100, 125, 150};

    public boolean dailyReady(Player p) {
        return plugin.data(p).loginDay != java.time.LocalDate.now().toEpochDay();
    }

    /** The daily reward NPC (and /daily): the week's streak and the button to collect today's coins. */
    public void dailyMenu(Player p) {
        PlayerData d = plugin.data(p);
        long today = java.time.LocalDate.now().toEpochDay();
        boolean ready = dailyReady(p);
        // the streak the next claim would continue (a missed day starts again at 1)
        int streak = ready ? (d.loginDay == today - 1 ? d.loginStreak + 1 : 1) : d.loginStreak;
        Menu m = Menu.look(p, ready ? MenuLook.DAILY_READY : MenuLook.DAILY_DONE, Lang.t(p, "daily.title"));
        for (int day = 1; day <= 7; day++) {
            int shown = ((streak - 1) / 7) * 7 + day;
            // past the first week every day pays the top amount, as the claim does
            int coins = Vip.dailyBonus(p, DAILY[Math.min(shown, DAILY.length) - 1]);
            boolean done = shown < streak || shown == streak && !ready, now = shown == streak && ready;
            var it = Items.make(done ? Material.LIME_STAINED_GLASS_PANE : now ? Material.CHEST_MINECART : Material.MINECART,
                    Lang.t(p, done ? "daily.day.done" : now ? "daily.day.now" : "daily.day", shown), Lang.lines(p, "daily.day.lore", coins));
            it.setAmount(Math.min(64, shown));
            PackMenuIcons.with(it, done ? "m_yes" : now ? "lobby_daily_ready" : "lobby_daily_wait");
            m.set(2 + day - 1, now ? Items.glow(it) : it, e -> { if (now) { claimDaily(p); dailyMenu(p); } });
        }
        m.card(9, 5, 2, Items.make(ready ? Material.GOLD_BLOCK : Material.CLOCK, Lang.t(p, ready ? "daily.claim" : "daily.claimed"),
                Lang.lines(p, ready ? "daily.claim.lore" : "daily.claimed.lore", Vip.dailyBonus(p, DAILY[Math.min(streak, DAILY.length) - 1]))), e -> {
            if (dailyReady(p)) { claimDaily(p); dailyMenu(p); }
            else Sfx.play(p, Sfx.ERROR);
        });
        m.card(14, 4, 2, Items.make(Material.EMERALD, Lang.t(p, "daily.vip"), Lang.lines(p, "daily.vip.lore")), e -> plugin.vip().menu(p));
        m.fill(Material.PURPLE_STAINED_GLASS_PANE);
        p.openInventory(m.getInventory());
    }

    public void claimDaily(Player p) {
        PlayerData d = plugin.data(p);
        long today = java.time.LocalDate.now().toEpochDay();
        if (d.loginDay == today) return;
        d.loginStreak = d.loginDay == today - 1 ? d.loginStreak + 1 : 1;
        d.loginDay = today;
        int coins = Vip.dailyBonus(p, DAILY[Math.min(d.loginStreak, DAILY.length) - 1]);
        plugin.addCoins(p, coins, Lang.t(p, "daily.reason", d.loginStreak));
        Lang.msg(p, "daily.msg", coins, d.loginStreak, Vip.dailyBonus(p, DAILY[Math.min(d.loginStreak + 1, DAILY.length) - 1]));
        Sfx.play(p, Sfx.CRATE_RARE);
        plugin.dataStore().markDirty();
        if ("daily".equals(Items.tag(p.getInventory().getItem(3)))) p.getInventory().setItem(3, dailyItem(p));
    }

    // ---------------------------------------------------------------- events

    /** Nobody gets in until the server has finished starting (worlds, the hub, the decor): see onLoaded. */
    private volatile boolean ready;
    private long readyAt;

    /** The first players are in and have their terrain: time for heavy work in the background (main thread only). */
    public boolean settledIn() {
        return ready && System.currentTimeMillis() - readyAt > 120_000L;
    }

    /** Whether players may join yet (the MOTD shows a loading bar until then). */
    public boolean ready() {
        return ready;
    }

    /** How long the last start took, from the JVM start until players could join (ms); a guess before the first one. */
    public long expectedStartMs() {
        return Math.max(20_000L, plugin.getConfig().getLong("startup.last-ready-ms", 90_000L));
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onPreLogin(org.bukkit.event.player.AsyncPlayerPreLoginEvent e) {
        if (!ready) e.disallow(org.bukkit.event.player.AsyncPlayerPreLoginEvent.Result.KICK_OTHER, Text.mm(Text.BRAND
                + "\n\n<yellow>Server se právě spouští, připoj se prosím za chvilku.\n<gray>The server is starting, please join again in a moment."));
    }

    /**
     * Everything a player on the spawn can see, loaded ahead of the queue and kept loaded. A chunk is only sent once its
     * neighbours are loaded too, and right after the start the lobby's chunks wait behind those of all the other worlds:
     * whoever joined then got next to nothing and stood in a black void.
     */
    private List<int[]> loadView() {
        Location s = spawn();
        World w = s.getWorld();
        int cx = s.getBlockX() >> 4, cz = s.getBlockZ() >> 4, r = w.getViewDistance() + 1;
        List<int[]> view = new ArrayList<>();
        for (int dx = -r; dx <= r; dx++) for (int dz = -r; dz <= r; dz++) view.add(new int[]{cx + dx, cz + dz});
        view.sort(java.util.Comparator.comparingInt(c -> (c[0] - cx) * (c[0] - cx) + (c[1] - cz) * (c[1] - cz)));
        for (int[] c : view) {
            w.addPluginChunkTicket(c[0], c[1], plugin);
            w.getChunkAtAsync(c[0], c[1], true, true);
        }
        return view;
    }

    /** "Done" in the console: the delayed builders get a few more seconds, the view from the spawn is loaded, then players may come. */
    @EventHandler
    public void onLoaded(org.bukkit.event.server.ServerLoadEvent e) {
        long loaded = System.currentTimeMillis();
        int[] calm = {0};
        World lobby = world();
        List<int[]> view = loadView();
        long there = view.stream().filter(c -> lobby.isChunkLoaded(c[0], c[1])).count();
        plugin.getLogger().info("Lobby view: " + there + "/" + view.size() + " chunks loaded at Done, waiting for the rest");
        long[] viewReady = {-1};
        // after "Done" and 15 s for the delayed builders: wait for the Discord bot, then for the server to run smoothly
        // for 5 seconds in a row (the start is heavy: joining then meant minutes of "Loading terrain"). After 4 minutes
        // the doors open anyway, so a stuck bot never keeps everyone out.
        Bukkit.getScheduler().runTaskTimer(plugin, task -> {
            boolean bot = plugin.discord() == null || plugin.discord().settled();
            double mspt = Bukkit.getAverageTickTime();
            long waited = (System.currentTimeMillis() - loaded) / 1000;
            if (viewReady[0] < 0 && view.stream().allMatch(c -> lobby.isChunkLoaded(c[0], c[1]))) viewReady[0] = waited;
            calm[0] = bot && viewReady[0] >= 0 && mspt < 45 ? calm[0] + 1 : 0;
            if (calm[0] >= 5 || waited >= 240) {
                task.cancel();
                ready = true;
                readyAt = System.currentTimeMillis();
                plugin.getConfig().set("startup.last-ready-ms", java.lang.management.ManagementFactory.getRuntimeMXBean().getUptime());
                plugin.saveConfig();
                plugin.getLogger().info("Ready: players can join now (" + waited + " s after Done, " + String.format("%.1f", mspt) + " ms/tick"
                        + (viewReady[0] < 0 ? ", lobby view NOT loaded" : ", lobby view loaded by " + viewReady[0] + " s")
                        + (bot ? "" : ", Discord bot still starting") + ")");
            }
        }, 20L * 15, 20L);
    }

    /**
     * The game puts a player where they logged out (an AFK cell, Bublina's spawn, a corner of the hub) and the lobby
     * then moved them: the terrain loaded twice and could end in the void. Now they appear on the lobby spawn
     * straight away. Players who logged out in survival or skyblock still come back there first, as those save the
     * inventory on joining (in case the server stopped before it could on leaving), and then go to the lobby.
     */
    @EventHandler
    public void onSpawnPoint(io.papermc.paper.event.player.AsyncPlayerSpawnLocationEvent e) {
        Location from = e.getSpawnLocation();
        World w = from == null ? null : from.getWorld();
        if (w != null && (plugin.survival().isSurvival(w) || plugin.skyblock().isSkyblock(w))) return;
        e.setSpawnLocation(spawn());
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent e) {
        Player p = e.getPlayer();
        // nobody but staff keeps creative from an unfinished game (e.g. Build Battle before a restart)
        if (p.getGameMode() == GameMode.CREATIVE && Rank.level(p) < Rank.STAFF) {
            p.getInventory().clear();
            p.setGameMode(GameMode.ADVENTURE);
        }
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (!p.isOnline()) return;
            plugin.pack().send(p);
            if (plugin.pack().settled(p)) {
                plugin.names().refreshViewer(p);
                sendToLobby(p, true); // always the main spawn, never where they logged out
                applyHolograms(p);
                onPackSettled(p);
            } else plugin.packRoom().send(p); // waits in the room until the pack is in
        }, 5L);
        // after the AuthMe login: the daily bonus and the coin event notice
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (!p.isOnline()) return;
            if (dailyReady(p)) Lang.msg(p, "daily.ready");
            plugin.announceBoost(p);
        }, 20L * 40);
    }

    /** Falling off the plaza into the void brings you back to the spawn. */
    @EventHandler(ignoreCancelled = true)
    public void onFallOut(org.bukkit.event.player.PlayerMoveEvent e) {
        if (!Hub.on() || e.getTo().getY() > 40 || e.getTo().getBlockY() == e.getFrom().getBlockY()) return;
        Player p = e.getPlayer();
        if (!isLobby(p.getWorld()) || p.getGameMode() == GameMode.SPECTATOR || plugin.gameLobby().inside(e.getTo())) return;
        if (Math.abs(e.getTo().getX() - Hub.HX) > 400 || Math.abs(e.getTo().getZ() - Hub.HZ) > 400) return;
        p.setFallDistance(0);
        p.teleport(spawn());
    }

    @EventHandler
    public void onRespawn(PlayerRespawnEvent e) {
        if (isLobby(e.getPlayer().getWorld())) e.setRespawnLocation(spawn());
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onInteract(PlayerInteractEvent e) {
        Player p = e.getPlayer();
        if (!isLobby(p.getWorld())) return;
        boolean creative = p.getGameMode() == GameMode.CREATIVE;
        Block b = e.getClickedBlock();
        if (e.getAction() == Action.PHYSICAL) {
            if (!creative) e.setCancelled(true);
            return;
        }
        if (e.getHand() == EquipmentSlot.OFF_HAND) {
            if (!creative) e.setUseInteractedBlock(Event.Result.DENY);
            return;
        }
        if (b != null && (e.getAction() == Action.RIGHT_CLICK_BLOCK || e.getAction() == Action.LEFT_CLICK_BLOCK)
                && plugin.crates().onChestClick(p, b)) {
            e.setCancelled(true);
            return;
        }
        if (b != null && e.getAction() == Action.RIGHT_CLICK_BLOCK && b.getLocation().equals(crateBlock())) {
            e.setCancelled(true);
            plugin.crates().openPreview(p);
            return;
        }
        if (e.getAction().isRightClick()) {
            String tag = Items.tag(e.getItem());
            if (tag != null && !tag.equals("rod")) {
                e.setCancelled(true);
                switch (tag) {
                    case "menu" -> Menus.game(p);
                    case "wardrobe" -> Menus.wardrobe(p);
                    case "vip_info" -> plugin.vip().overview(p);
                    case "boost_menu" -> plugin.boosts().menu(p);
                    case "quests" -> plugin.quests().menu(p);
                    case "daily" -> dailyMenu(p);
                    case "leave" -> plugin.leaveQueues(p);
                    case "to_lobby" -> {
                        plugin.leaveQueues(p);
                        sendToLobby(p, true);
                    }
                    case "spy_role" -> { var g = plugin.spy().of(p); if (g != null) g.roleMenu(p); }
                    case "team_pick" -> { var g = plugin.bedwars().of(p); if (g != null) g.teamMenu(p); }
                    case "bw_npc" -> eu.theredline.core.bw.BwNpcs.menu(p);
                    case "bw_drive" -> eu.theredline.core.bw.BedWars.driveMenu(p);
                    case "spb_style" -> plugin.speedBuilders().first().styleMenu(p, false);
                    case "spb_mode" -> { var g = plugin.speedBuilders().of(p); if (g != null) g.modeMenu(p); }
                    case "bb_style" -> plugin.speedBuilders().first().styleMenu(p, true);
                    case "pl_mod" -> { var g = plugin.pillars().of(p); if (g != null) g.modifierMenu(p); }
                    case "pl_prog" -> eu.theredline.core.pl.PlMenus.open(plugin, p);
                    case "pg_vote" -> { var g = plugin.partyGames().of(p); if (g != null) g.vote.menu(p); }
                    case "map_vote" -> { Arena a = plugin.queuedArena(p); if (a != null) MapVote.menu(p, a); }
                    case "pk_cp" -> plugin.parkour().toCheckpoint(p);
                    case "pk_restart" -> plugin.parkour().restart(p);
                    case "pk_leave" -> plugin.parkour().leave(p);
                    case "gadget" -> plugin.cosmetics().useGadget(p);
                    default -> {}
                }
                return;
            }
        }
        if (b != null && e.getAction() == Action.RIGHT_CLICK_BLOCK && !creative) {
            String n = b.getType().name();
            if (Hub.inside(b.getLocation()) || !(n.endsWith("_DOOR") || n.endsWith("_TRAPDOOR") || n.endsWith("_FENCE_GATE"))) e.setUseInteractedBlock(Event.Result.DENY);
        }
    }

    @EventHandler
    public void onInventoryClick(InventoryClickEvent e) {
        if (!(e.getWhoClicked() instanceof Player p) || !isLobby(p.getWorld())) return;
        if (p.getGameMode() != GameMode.CREATIVE) e.setCancelled(true);
        if (e.getClickedInventory() == p.getInventory()) Menus.inventoryClick(p, Items.tag(e.getCurrentItem()));
    }

    @EventHandler
    public void onDrop(PlayerDropItemEvent e) {
        if (isLobby(e.getPlayer().getWorld()) && e.getPlayer().getGameMode() != GameMode.CREATIVE) e.setCancelled(true);
    }

    @EventHandler
    public void onSwap(PlayerSwapHandItemsEvent e) {
        if (isLobby(e.getPlayer().getWorld()) && e.getPlayer().getGameMode() != GameMode.CREATIVE) e.setCancelled(true);
    }

    @EventHandler
    public void onPickup(EntityPickupItemEvent e) {
        if (e.getEntity() instanceof Player p && isLobby(p.getWorld()) && p.getGameMode() != GameMode.CREATIVE) e.setCancelled(true);
    }

    @EventHandler
    public void onDamage(EntityDamageEvent e) {
        if (!(e.getEntity() instanceof Player p) || !isLobby(p.getWorld())) return;
        if (e instanceof EntityDamageByEntityEvent ed && ed.getDamager() instanceof Snowball) {
            e.setDamage(0);
            return;
        }
        e.setCancelled(true);
    }

    @EventHandler
    public void onHunger(FoodLevelChangeEvent e) {
        if (isLobby(e.getEntity().getWorld())) e.setCancelled(true);
    }
}
