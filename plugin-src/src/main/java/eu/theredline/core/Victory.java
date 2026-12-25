package eu.theredline.core;

import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.scheduler.BukkitTask;

import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;

/**
 * The victory show at the end of a minigame: everyone from the round stands in a barrier pen above the void
 * and watches a giant statue of the winner perform their win animation to their win sound for 10 seconds.
 * Meanwhile they can join the next round or go to the lobby; whoever is still there afterwards goes straight
 * into the queue for the next round of the same game.
 */
public final class Victory implements Listener {
    private static final String WORLD = "rl_victory";
    private static final int TICKS = 200, Y = 100, VIEW_DZ = 16;

    private final RedlineCore plugin;
    private final Random rnd = new Random();
    private World world;

    /** A round that just ended: winners are collected for one tick, then the show starts. */
    private static final class Pending {
        final String game;
        final int mode;
        final Runnable hurry;
        final List<UUID> winners = new ArrayList<>();
        /** Who won in a team game, as a lang key ("ttt.win.innocents"...); null = one winner, the show just says WINNER. */
        String side;
        Pending(String game, int mode, Runnable hurry) { this.game = game; this.mode = mode; this.hurry = hurry; }
    }

    private final class Show {
        final int slot;
        final String game;
        final int mode;
        final Set<UUID> viewers = new HashSet<>();
        VictoryRig star;
        /** Team mates beside the winner. */
        final List<VictoryRig> crew = new ArrayList<>();
        /** Chunks kept loaded while the show runs: without them the statue can vanish with its chunk. */
        final List<org.bukkit.Chunk> chunks = new ArrayList<>();
        boolean failed;
        VictoryStage set;
        VictoryActs.Act act;
        VictoryActs.Frame frame;
        /** What the big sign over the stage says (null = WINNER). */
        String banner;
        String anim;
        /** A private look from the wardrobe: one viewer, back to the lobby afterwards. */
        boolean preview;
        BukkitTask task;
        int t;
        Show(int slot, String game, int mode) { this.slot = slot; this.game = game; this.mode = mode; }
        Location base() { return new Location(world, slot * 300 + 0.5, Y, 0.5); }
        Location stage() { return base().add(0, -2, -VIEW_DZ); }
    }

    private final Map<World, Pending> pending = new HashMap<>();
    private final Map<UUID, Show> held = new HashMap<>();
    private final Set<Integer> usedSlots = new HashSet<>();

    public Victory(RedlineCore plugin) {
        this.plugin = plugin;
    }

    public void start() {
        world = Worlds.arena(WORLD, 6000);
        // the first stage of each scene is built while the server starts, not when a game ends
        for (int sc = 0; sc < VictoryScenes.SCENES.length; sc++) {
            int slot = sc * 20;
            if (Worlds.needsBuild(plugin, world, "vic_scene_" + slot, 1))
                VictoryScenes.build(world, slot * 300, 0, Y - 3, VictoryScenes.SCENES[sc], slot * 31L + 7);
        }
    }

    /** True while this player is watching a victory show (the lobby doesn't take them yet). */
    public boolean holds(Player p) {
        return held.containsKey(p.getUniqueId());
    }

    /**
     * Called by a game for each winner as the round ends; the show starts on the next tick.
     * {@code hurry} shortens the game's own closing countdown, so it tidies up at once while everyone is
     * in the show (and never pulls out someone who already queued for the next round).
     */
    public void winner(Player p, String game, int mode, Runnable hurry) {
        winner(p, game, mode, hurry, null);
    }

    /**
     * The same for a side that won together (Murder Mystery, Find the Spy): every winner stands on the stage and the
     * sign and the title say which side it was ({@code sideKey}, a lang key such as "ttt.win.innocents").
     */
    public void winner(Player p, String game, int mode, Runnable hurry, String sideKey) {
        plugin.tournaments().won(p, game);
        World from = p.getWorld();
        Pending pd = pending.get(from);
        if (pd == null) {
            pd = new Pending(game, mode, hurry);
            pending.put(from, pd);
            Bukkit.getScheduler().runTask(plugin, () -> begin(from));
        }
        if (sideKey != null) pd.side = sideKey;
        if (!pd.winners.contains(p.getUniqueId())) pd.winners.add(p.getUniqueId());
    }

    // ---------------------------------------------------------------- the show

    private void begin(World from) {
        Pending pd = pending.remove(from);
        if (pd == null || world == null) return;
        List<Player> viewers = new ArrayList<>();
        for (Player o : from.getPlayers()) if (!holds(o)) viewers.add(o);
        List<Player> winners = new ArrayList<>();
        for (UUID u : pd.winners) { Player w = Bukkit.getPlayer(u); if (w != null) winners.add(w); }
        if (viewers.isEmpty() || winners.isEmpty()) return;
        int scene = rnd.nextInt(VictoryScenes.SCENES.length), slot = scene * 20;
        while (usedSlots.contains(slot)) slot++;
        usedSlots.add(slot);
        if (Worlds.needsBuild(plugin, world, "vic_scene_" + slot, 1))
            VictoryScenes.build(world, slot * 300, 0, Y - 3, VictoryScenes.SCENES[scene], slot * 31L + 7);
        Show s = new Show(slot, pd.game, pd.mode);
        buildPen(s);
        Player star = winners.get(0);
        PlayerData sd = plugin.data(star);
        s.anim = owned(star, sd, sd.winAnim, Cosmetics.Kind.WIN_ANIM) ? sd.winAnim : "basic";
        String sound = owned(star, sd, sd.winSound, Cosmetics.Kind.WIN_SOUND) ? sd.winSound : "basic";
        // the statues: the winner big in the middle, team mates smaller beside
        holdChunks(s);
        s.star = statue(s, s.stage(), star, 4.0);
        // everyone else who won beside it: six to a row (three on each side), the next rows further back
        for (int i = 1; i < winners.size() && i <= 18; i++) {
            int k = (i - 1) % 6, row = (i - 1) / 6;
            double x = (k % 2 == 0 ? -1 : 1) * (4 + k / 2 * 3 + row * 1.5);
            s.crew.add(statue(s, s.stage().add(x, 0, 2 - row * 5), winners.get(i), 1.6));
        }
        if (pd.side != null) s.banner = "🏆 " + Lang.t(Lang.Language.CS, pd.side) + " 🏆";
        cast(s, star, sound);
        String names = String.join(", ", winners.stream().map(w -> plugin.disguise().shownName(w)).toList());
        String gameName = switch (pd.game) {
            case "bw" -> "BedWars";
            case "ttt" -> "Murder Mystery";
            case "pl" -> "Pillars";
            case "bb" -> "Build Battle";
            case "spb" -> "Speed Builders";
            case "bp" -> "Block Party";
            case "pg" -> "Party Games";
            case "spy" -> "Find the Spy";
            default -> pd.game;
        };
        plugin.discord().gameLog("🏆 **" + String.join(", ", winners.stream().map(Player::getName).toList()) + "** `[" + gameName + "]` vyhrál");
        int i = 0;
        for (Player v : viewers) plugin.boosts().afterGame(v, winners.contains(v));
        for (Player v : viewers) {
            held.put(v.getUniqueId(), s);
            s.viewers.add(v.getUniqueId());
            plugin.afterGame().openGg(v);
            Location at = s.base().add((i % 7) - 3, 0, (i / 7) % 3 - 1);
            at.setYaw(180f);
            at.setPitch(-8f);
            v.teleport(at);
            v.setGameMode(GameMode.ADVENTURE);
            v.setInvulnerable(true);
            v.setAllowFlight(false);
            v.getInventory().clear();
            for (var e : v.getActivePotionEffects()) v.removePotionEffect(e.getType());
            items(v);
            v.showTitle(Title.title(Text.mm(pd.side != null ? Lang.t(v, pd.side) : Lang.t(v, "vic.title")), Text.mm(Lang.t(v, "vic.sub", names)),
                    Title.Times.times(Duration.ofMillis(300), Duration.ofSeconds(4), Duration.ofMillis(700))));
            Lang.msg(v, "vic.info");
            Lang.msg(v, "vic.gg");
            i++;
        }
        plugin.gameLobby().refreshVisibility();
        pd.hurry.run();
        // what the game paid: a table in chat, a moment in (the game hands out its last rewards as it closes)
        List<UUID> watching = new ArrayList<>(s.viewers);
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            for (UUID u : watching) {
                Player v = Bukkit.getPlayer(u);
                if (v != null) plugin.ledger().summary(v);
            }
        }, 40L);
        playWinSound(s, sound);
        s.task = Bukkit.getScheduler().runTaskTimer(plugin, () -> tick(s), 1L, 1L);
    }

    /** The wardrobe's preview: a private show with the player's own statue, the animation and the sound they have. */
    public void preview(Player p, String anim, String sound) {
        if (world == null || holds(p)) return;
        // only from the main lobby: waiting for a game (in its lobby or a queue) the show would pull you away
        if (!plugin.lobby().inMainLobby(p) || plugin.inAnyQueue(p)) {
            p.closeInventory();
            Lang.msg(p, "vic.preview.notnow");
            return;
        }
        int scene = rnd.nextInt(VictoryScenes.SCENES.length), slot = scene * 20;
        while (usedSlots.contains(slot)) slot++;
        usedSlots.add(slot);
        if (Worlds.needsBuild(plugin, world, "vic_scene_" + slot, 1))
            VictoryScenes.build(world, slot * 300, 0, Y - 3, VictoryScenes.SCENES[scene], slot * 31L + 7);
        Show s = new Show(slot, "preview", 0);
        s.preview = true;
        buildPen(s);
        s.anim = anim == null ? "basic" : anim;
        holdChunks(s);
        s.star = statue(s, s.stage(), p, 4.0);
        cast(s, p, sound == null ? "basic" : sound);
        held.put(p.getUniqueId(), s);
        s.viewers.add(p.getUniqueId());
        p.closeInventory();
        Location at = s.base();
        at.setYaw(180f);
        at.setPitch(-8f);
        p.teleport(at);
        p.setGameMode(GameMode.ADVENTURE);
        p.setInvulnerable(true);
        p.setAllowFlight(false);
        p.getInventory().clear();
        p.getInventory().setItem(4, Items.tag(Items.make(Material.RED_DYE, Lang.t(p, "vic.preview.leave")), "vic_lobby"));
        p.getInventory().setHeldItemSlot(4);
        p.showTitle(Title.title(Text.mm(Lang.t(p, "vic.preview.title")), Text.mm(Lang.t(p, "vic.preview.sub")),
                Title.Times.times(Duration.ofMillis(300), Duration.ofSeconds(2), Duration.ofMillis(500))));
        playWinSound(s, sound == null ? "basic" : sound);
        s.task = Bukkit.getScheduler().runTaskTimer(plugin, () -> tick(s), 1L, 1L);
    }

    /** The wardrobe's preview of a win sound: just played to the player. */
    /** Sounds still to come of a preview (the level-up one plays in three steps). */
    private final Map<UUID, List<org.bukkit.scheduler.BukkitTask>> previewTasks = new java.util.HashMap<>();

    /**
     * A preview in the wardrobe: the one before is silenced first, so clicking through them never makes them shout
     * over each other. Previews play in their own sound category, so stopping them leaves every other sound alone.
     */
    public void previewSound(Player p, String id) {
        stopPreview(p);
        playWinSound(p, id, org.bukkit.SoundCategory.VOICE, true);
    }

    /** Silences a preview that is playing (the wardrobe's stop button, or the next preview). */
    public void stopPreview(Player p) {
        p.stopSound(org.bukkit.SoundCategory.VOICE);
        List<org.bukkit.scheduler.BukkitTask> left = previewTasks.remove(p.getUniqueId());
        if (left != null) for (org.bukkit.scheduler.BukkitTask t : left) t.cancel();
    }

    /** Bought, or one of the VIP+ cosmetics worn as VIP+ (or by the team). */
    private static boolean owned(Player p, PlayerData d, String id, Cosmetics.Kind kind) {
        Cosmetics.Cosmetic c = Cosmetics.byId(id);
        return c != null && c.kind() == kind && Vip.owns(p, d, id);
    }

    /** Invisible barrier pen for the viewers (9 x 5, a little lower than the eye line of the statue). */
    private void buildPen(Show s) {
        Location b = s.base();
        int bx = b.getBlockX(), bz = b.getBlockZ();
        for (int dx = -5; dx <= 5; dx++) for (int dz = -3; dz <= 3; dz++) {
            world.getBlockAt(bx + dx, Y - 1, bz + dz).setType(Math.abs(dx) == 5 || Math.abs(dz) == 3 ? Material.STRIPPED_SPRUCE_LOG : Material.SPRUCE_PLANKS, false);
            boolean wall = Math.abs(dx) == 5 || Math.abs(dz) == 3;
            if (wall) for (int y = Y; y <= Y + 3; y++) world.getBlockAt(bx + dx, y, bz + dz).setType(Material.BARRIER, false);
        }
    }

    /** The stage's chunks stay loaded for the whole show. */
    private void holdChunks(Show s) {
        org.bukkit.Chunk c = s.stage().getChunk();
        for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) {
            org.bukkit.Chunk k = world.getChunkAt(c.getX() + dx, c.getZ() + dz);
            k.addPluginChunkTicket(plugin);
            s.chunks.add(k);
        }
    }

    /** Every animation has its own colours; the basic one and the rarest are golden. */
    private static Color colour(String anim) {
        return switch (anim) {
            case "wa_dance" -> Color.fromRGB(0xE040C0);
            case "wa_hearts" -> Color.fromRGB(0xFF6FA8);
            case "wa_fireworks" -> Color.fromRGB(0x3C6FE0);
            case "wa_rainbow" -> Color.fromRGB(0x34C8E8);
            case "wa_lightning" -> Color.fromRGB(0x3A4A78);
            case "wa_tnt" -> Color.fromRGB(0xD83030);
            case "wa_dragon" -> Color.fromRGB(0x5A2A90);
            case "wa_redline" -> Color.fromRGB(0xC8102E);
            case "wa_disco" -> Color.fromRGB(0xFF40E0);
            case "wa_ice" -> Color.fromRGB(0x9FE8FF);
            case "wa_portal" -> Color.fromRGB(0x7A3CD0);
            case "wa_meteor" -> Color.fromRGB(0xE06A20);
            case "wa_totem" -> Color.fromRGB(0x3FBF5F);
            case "wa_rocket" -> Color.fromRGB(0xF2F2F2);
            default -> null;
        };
    }

    private VictoryRig statue(Show s, Location at, Player who, double scale) {
        return new VictoryRig(at, who, colour(s.anim), Text.mm("<gold><bold>" + plugin.disguise().shownName(who)), scale);
    }

    private void items(Player v) {
        v.getInventory().setItem(3, Items.tag(Items.make(Material.LIME_DYE, Lang.t(v, "vic.again"), Lang.lines(v, "vic.again.lore")), "vic_again"));
        v.getInventory().setItem(5, Items.tag(Items.make(Material.RED_DYE, Lang.t(v, "vic.lobby")), "vic_lobby"));
        v.getInventory().setHeldItemSlot(3);
    }

    private void tick(Show s) {
        s.t++;
        // the game may clear inventories while it closes: the two buttons come back
        if (s.t % 20 == 0 && !s.preview) for (UUID u : s.viewers) {
            Player v = Bukkit.getPlayer(u);
            if (v != null && v.getInventory().getItem(3) == null) items(v);
        }
        // a broken effect must never keep the show (and the players in it) from ending
        try {
            s.act.tick(s.t);
        } catch (RuntimeException ex) {
            failed(s, ex);
        }
        try {
            s.frame.tick(s.t);
            s.set.tick(s.t);
        } catch (RuntimeException ex) {
            failed(s, ex);
        }
        // the statue moves whatever happened above (and comes back if the world lost it)
        try {
            s.star.apply(rise(s.t));
            for (int i = 0; i < s.crew.size(); i++) {
                VictoryRig c = s.crew.get(i);
                // a wave that runs through the team, on the beat
                double w = Math.sin(s.t / s.set.beat * Math.PI - i * 0.7);
                c.pose(-16, -3, -165 + w * 16, -26, -165 - w * 16, 26, w * 10, -w * 10);
                c.to(0, Math.max(0, w) * 0.7, 0, w * 14);
                c.apply(rise(s.t));
            }
        } catch (RuntimeException ex) {
            failed(s, ex);
        }
        if (s.t >= TICKS) end(s);
    }

    // ---------------------------------------------------------------- the act

    /** The statue comes up out of the ground in the first second and a quarter. */
    private static double rise(int t) {
        if (t >= VictoryActs.RISE) return 0;
        return -9 * Math.pow(1 - t / (double) VictoryActs.RISE, 3);
    }

    /** Sets the stage: the winner's act, the lights and letters round it, all to the beat of their sound. */
    private void cast(Show s, Player star, String sound) {
        s.set = new VictoryStage(s.stage());
        s.set.beat = Sfx.beat(sound);
        s.act = VictoryActs.of(s.anim);
        s.act.s = s.set;
        s.act.m = s.star;
        s.act.copies = (x, z, scale) -> statue(s, s.stage().add(x, 0, z), star, scale);
        s.frame = new VictoryActs.Frame(s.set, s.act.theme(), s.banner);
    }

    /** The winner's sound for everyone in the pen. */
    private void playWinSound(Show s, String id) {
        List<Player> vs = new ArrayList<>();
        for (UUID u : s.viewers) { Player v = Bukkit.getPlayer(u); if (v != null) vs.add(v); }
        for (Player v : vs) playWinSound(v, id, org.bukkit.SoundCategory.MASTER, false);
    }

    private void playWinSound(Player v, String id, org.bukkit.SoundCategory cat, boolean preview) {
        {
            Location l = v.getLocation();
            switch (id) {
                case "ws_fanfare" -> v.playSound(l, Sound.UI_TOAST_CHALLENGE_COMPLETE, cat, 1f, 1f);
                case "ws_levelup" -> {
                    List<org.bukkit.scheduler.BukkitTask> tasks = new ArrayList<>();
                    for (int k = 0; k < 3; k++) {
                        float pitch = 0.8f + k * 0.3f;
                        tasks.add(Bukkit.getScheduler().runTaskLater(plugin, () -> v.playSound(v.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, cat, 1f, pitch), k * 6L));
                    }
                    if (preview) previewTasks.put(v.getUniqueId(), tasks);
                }
                case "ws_bell" -> {
                    v.playSound(l, Sound.BLOCK_BELL_USE, cat, 1f, 1f);
                    v.playSound(l, Sound.BLOCK_BELL_RESONATE, cat, 1f, 1f);
                }
                case "ws_totem" -> v.playSound(l, Sound.ITEM_TOTEM_USE, cat, 1f, 1f);
                case "ws_goat" -> v.playSound(l, Sound.ITEM_GOAT_HORN_SOUND_0, cat, 1f, 1f);
                case "ws_raid" -> v.playSound(l, Sound.EVENT_RAID_HORN, cat, 1f, 1f);
                case "ws_dragon" -> v.playSound(l, Sound.ENTITY_ENDER_DRAGON_DEATH, cat, 0.6f, 1.2f);
                case "ws_wither" -> v.playSound(l, Sound.ENTITY_WITHER_SPAWN, cat, 0.8f, 1f);
                default -> {
                    String key = id.startsWith("ws_") && Sfx.FILES.containsKey("win." + id.substring(3)) ? "win." + id.substring(3) : Sfx.VICTORY;
                    if (preview) v.playSound(v, "rlgmng:" + key, cat, 1f, 1f);
                    else Sfx.play(v, key);
                }
            }
        }
    }

    /** One show reports a failure once, with where it happened. */
    private void failed(Show s, RuntimeException ex) {
        if (s.failed) return;
        s.failed = true;
        plugin.getLogger().log(java.util.logging.Level.WARNING, "Victory animation " + s.anim + " failed at tick " + s.t, ex);
    }

    private void end(Show s) {
        if (s.task != null) s.task.cancel();
        if (s.set != null) s.set.clear();
        if (s.star != null) s.star.remove();
        for (VictoryRig c : s.crew) c.remove();
        for (org.bukkit.Chunk c : s.chunks) c.removePluginChunkTicket(plugin);
        for (Entity e : world.getNearbyEntities(s.stage(), 40, 40, 40)) if (!(e instanceof Player)) e.remove();
        usedSlots.remove(s.slot);
        for (UUID u : new ArrayList<>(s.viewers)) {
            Player v = Bukkit.getPlayer(u);
            release(u);
            if (v != null && v.getWorld().equals(world)) {
                v.setInvulnerable(false);
                if (s.preview) plugin.lobby().sendToLobby(v, true);
                else if (again(v, s)) Lang.msg(v, "vic.requeued");
            }
        }
    }

    private void release(UUID u) {
        Show s = held.remove(u);
        if (s != null) s.viewers.remove(u);
    }

    // ---------------------------------------------------------------- buttons and safety

    @EventHandler(priority = EventPriority.HIGH)
    public void onUse(PlayerInteractEvent e) {
        Player p = e.getPlayer();
        Show s = held.get(p.getUniqueId());
        if (s == null || e.getAction() == Action.PHYSICAL) return;
        String tag = Items.tag(e.getItem());
        if (tag == null) return;
        e.setCancelled(true);
        if (tag.equals("vic_lobby")) {
            release(p.getUniqueId());
            p.setInvulnerable(false);
            plugin.lobby().sendToLobby(p, true);
        } else if (tag.equals("vic_again")) {
            release(p.getUniqueId());
            p.setInvulnerable(false);
            again(p, s);
        }
    }

    /**
     * Back to the lobby and straight into the queue of the same game and mode (the game lobby takes them).
     * False for a game without a queue: they just stay in the lobby.
     */
    private boolean again(Player p, Show s) {
        plugin.lobby().sendToLobby(p, true);
        switch (s.game) {
            case "bw" -> plugin.bedwars().join(p, s.mode);
            case "ttt" -> plugin.ttt().join(p);
            case "pl" -> plugin.pillars().join(p);
            case "bb" -> plugin.buildBattle().join(p);
            case "spb" -> plugin.speedBuilders().join(p);
            case "bp" -> plugin.blockParty().join(p);
            case "pg" -> plugin.partyGames().join(p);
            case "spy" -> plugin.spy().join(p);
            default -> {
                return false;
            }
        }
        return true;
    }

    /** The closing game must not pull watchers out early (it teleports everyone to the lobby itself). */
    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onTeleport(PlayerTeleportEvent e) {
        if (holds(e.getPlayer()) && !e.getTo().getWorld().equals(world)) e.setCancelled(true);
    }

    /** Off from the lobby to a game, or back in it: the coin table starts over. */
    @EventHandler
    public void onWorldChange(org.bukkit.event.player.PlayerChangedWorldEvent e) {
        if (plugin.lobby().isLobby(e.getFrom()) || plugin.lobby().isLobby(e.getPlayer().getWorld())) plugin.ledger().clear(e.getPlayer());
    }

    @EventHandler
    public void onDrop(PlayerDropItemEvent e) {
        if (holds(e.getPlayer())) e.setCancelled(true);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        release(e.getPlayer().getUniqueId());
        e.getPlayer().setInvulnerable(false);
    }
}
