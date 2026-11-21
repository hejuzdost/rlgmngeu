package eu.theredline.core;

import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.FireworkEffect;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Firework;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.FireworkMeta;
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
        final List<Entity> entities = new ArrayList<>();
        VictoryRig star;
        /** Team mates beside the winner. */
        final List<VictoryRig> crew = new ArrayList<>();
        /** Chunks kept loaded while the show runs: without them the statue can vanish with its chunk. */
        final List<org.bukkit.Chunk> chunks = new ArrayList<>();
        boolean failed;
        org.bukkit.entity.TextDisplay title;
        /** What the big sign over the stage says (null = WINNER). */
        String banner;
        String anim;
        /** A private look from the wardrobe: one viewer, back to the lobby afterwards. */
        boolean preview;
        BukkitTask task;
        int t;
        /** wa_meteor: where the statue dodges to (x, z, from tick) and where it stood. */
        double[] dodge;
        double lastX, lastZ;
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
            animate(s);
        } catch (RuntimeException ex) {
            failed(s, ex);
        }
        try {
            frame(s);
        } catch (RuntimeException ex) {
            failed(s, ex);
        }
        // the statue moves whatever happened above (and comes back if the world lost it)
        try {
            s.star.apply(rise(s.t));
            for (int i = 0; i < s.crew.size(); i++) {
                VictoryRig c = s.crew.get(i);
                double w = Math.sin((s.t + i * 9) * Math.PI * 2 / 16);
                c.pose(-16, -3, -165 + w * 14, -26, -165 - w * 14, 26, 0, 0);
                c.to(0, Math.max(0, w) * 0.5, 0, 0);
                c.apply(rise(s.t));
            }
        } catch (RuntimeException ex) {
            failed(s, ex);
        }
        if (s.t >= TICKS) end(s);
    }

    // ---------------------------------------------------------------- win animations

    /** The statue comes up out of the ground in the first second and a quarter. */
    private static final int RISE = 25;

    private static double rise(int t) {
        if (t >= RISE) return 0;
        double f = t / (double) RISE;
        return -9 * Math.pow(1 - f, 3);
    }

    /** 0 -> height -> 0 over {@code len} ticks, starting at tick {@code from}. */
    private static double hop(int t, int from, int len, double height) {
        if (t < from || t > from + len) return 0;
        return Math.sin((t - from) / (double) len * Math.PI) * height;
    }

    /** Yaw of a movement (dx, dz). */
    private static float heading(double dx, double dz) {
        return (float) Math.toDegrees(Math.atan2(-dx, dz));
    }

    private static Color rainbow(double h) {
        java.awt.Color c = java.awt.Color.getHSBColor((float) (h - Math.floor(h)), 0.9f, 1f);
        return Color.fromRGB(c.getRed(), c.getGreen(), c.getBlue());
    }

    private void dust(Location at, Color c, float size, int n, double spread) {
        world.spawnParticle(Particle.DUST, at, n, spread, spread, spread, 0, new Particle.DustOptions(c, size));
    }

    /**
     * A rocket that flies up from {@code at} and bursts - drawn with particles, so it makes no sound (the show's
     * only sound is the winner's win sound).
     */
    private void rocket(Location at, int power, Color... colors) {
        int rise = 10 + power * 6;
        for (int k = 0; k <= rise; k += 2) {
            int n = k;
            Bukkit.getScheduler().runTaskLater(plugin, () -> world.spawnParticle(Particle.FIREWORK, at.clone().add(0, n * 0.9, 0), 2, 0.05, 0.05, 0.05, 0.01), k);
        }
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            Location top = at.clone().add(0, rise * 0.9, 0);
            for (int i = 0; i < 60; i++) {
                double u = rnd.nextDouble() * 2 - 1, a = rnd.nextDouble() * Math.PI * 2, r = Math.sqrt(1 - u * u) * 2.6;
                dust(top.clone().add(Math.cos(a) * r, u * 2.6, Math.sin(a) * r), colors[i % colors.length], 1.8f, 1, 0.05);
            }
            world.spawnParticle(Particle.FIREWORK, top, 40, 0.2, 0.2, 0.2, 0.25);
        }, rise);
    }

    /** A bolt of light from the sky onto {@code at}, without the thunder. */
    private void bolt(Location at) {
        Location p = at.clone().add(0, 30, 0);
        while (p.getY() > at.getY()) {
            Location next = p.clone().add(rnd.nextDouble() * 1.6 - 0.8, -1.5, rnd.nextDouble() * 1.6 - 0.8);
            for (double f = 0; f < 1; f += 0.25) world.spawnParticle(Particle.END_ROD, p.clone().add(next.clone().subtract(p).multiply(f)), 1, 0, 0, 0, 0);
            p = next;
        }
        world.spawnParticle(Particle.ELECTRIC_SPARK, at.clone().add(0, 0.5, 0), 40, 1, 0.5, 1, 0.3);
        world.spawnParticle(Particle.FLASH, at.clone().add(0, 1, 0), 1, 0, 0, 0, 0, Color.WHITE);
    }

    /**
     * What every show has round the winner's own animation: smoke and a boom as the statue rises, a big
     * WINNER sign that grows in behind it, four sweeping spotlights, falling confetti and a finale of rockets.
     */
    private void frame(Show s) {
        int t = s.t;
        Location st = s.stage();
        if (t < RISE) {
            world.spawnParticle(Particle.CAMPFIRE_COSY_SMOKE, st.clone().add(0, 0.5, 0), 6, 2.2, 0.2, 2.2, 0.02);
            world.spawnParticle(Particle.BLOCK, st.clone().add(0, 0.3, 0), 10, 2, 0.1, 2, Material.GOLD_BLOCK.createBlockData());
        }
        if (t == RISE) {
            world.spawnParticle(Particle.EXPLOSION_EMITTER, st.clone().add(0, 1, 0), 1);
            s.title = world.spawn(st.clone().add(0, 12, -5), org.bukkit.entity.TextDisplay.class, d -> {
                d.text(Text.mm(s.banner != null ? s.banner : "<gradient:#ffd36a:#ff4d5e><bold>🏆 WINNER 🏆"));
                d.setBillboard(org.bukkit.entity.Display.Billboard.CENTER);
                d.setShadowed(true);
                d.setBackgroundColor(Color.fromARGB(0, 0, 0, 0));
                d.setPersistent(false);
                d.setTransformation(new org.bukkit.util.Transformation(new org.joml.Vector3f(), new org.joml.AxisAngle4f(), new org.joml.Vector3f(0.01f, 0.01f, 0.01f), new org.joml.AxisAngle4f()));
            });
        }
        if (t == RISE + 2 && s.title != null && s.title.isValid()) {
            s.title.setInterpolationDelay(0);
            s.title.setInterpolationDuration(14);
            s.title.setTransformation(new org.bukkit.util.Transformation(new org.joml.Vector3f(), new org.joml.AxisAngle4f(), new org.joml.Vector3f(4f, 4f, 4f), new org.joml.AxisAngle4f()));
        }
        // spotlights from the corners of the stage, sweeping across the sky
        if (t > RISE && t % 2 == 0) {
            double[][] from = {{-7, -5}, {7, -5}, {-7, 4}, {7, 4}};
            for (int i = 0; i < from.length; i++) {
                double a = t * 0.05 + i * Math.PI / 2;
                Location base = st.clone().add(from[i][0], 0.2, from[i][1]);
                org.bukkit.util.Vector dir = new org.bukkit.util.Vector(Math.sin(a) * 0.45, 1, -0.35 + Math.cos(a) * 0.3).normalize();
                for (double d = 0; d < 26; d += 1.6) world.spawnParticle(Particle.END_ROD, base.clone().add(dir.clone().multiply(d)), 1, 0, 0, 0, 0);
            }
        }
        // confetti falling over the stage and the balcony
        if (t > RISE && t < 190 && t % 3 == 0) {
            Material[] wool = {Material.RED_WOOL, Material.YELLOW_WOOL, Material.LIME_WOOL, Material.LIGHT_BLUE_WOOL, Material.MAGENTA_WOOL, Material.ORANGE_WOOL};
            for (int i = 0; i < 10; i++)
                world.spawnParticle(Particle.FALLING_DUST, st.clone().add(rnd.nextDouble() * 22 - 11, 12 + rnd.nextDouble() * 3, rnd.nextDouble() * 22 - 4), 1, wool[rnd.nextInt(wool.length)].createBlockData());
        }
        // the finale
        if (t == 172 || t == 178 || t == 184) {
            for (int i = 0; i < 3; i++) rocket(st.clone().add(rnd.nextDouble() * 16 - 8, 1, -4 - rnd.nextDouble() * 4), 1 + rnd.nextInt(2),
                    rainbow(rnd.nextDouble()), rainbow(rnd.nextDouble()), Color.WHITE);
        }
    }

    /** One tick of the winner's animation: a 10 second choreography of the giant jointed statue. */
    private void animate(Show s) {
        VictoryRig m = s.star;
        int t = s.t;
        Location stage = s.stage();
        Location me = m.location();
        Location head = me.clone().add(0, 7.2, 0);
        switch (s.anim) {
            case "wa_dance" -> danceMoves(m, t, 1);
            case "wa_hearts" -> {
                if (t == 1) m.hold(Material.POPPY, null);
                if (t <= 60) {
                    // walks up to the crowd, swaying, the rose behind its back
                    walk(m, t, 28, 0, -2);
                    m.to(wave(t, 40) * 0.4, 0, t / 60.0 * 3, wave(t, 40) * 12);
                } else if (t <= 100) {
                    // a deep bow, then holds out the rose
                    if (t < 80) m.pose(45, 28, 18, -6, 18, 6, 0, 0);
                    else m.pose(-5, 0, -8, -8, -95, 8, 2, -2);
                    m.to(0, 0, 3, 0);
                    if (t == 84 || t == 92) world.spawnParticle(Particle.HEART, head.clone().add(0, -1.5, 2), 15, 1.2, 0.8, 1.2, 0);
                } else if (t <= 160) {
                    // floats up in a ring of hearts, arms open
                    m.pose(-15, 0, -60, -55, -60, 55, 6, -6);
                    m.to(0, (t - 100) / 60.0 * 3, 3, (t - 100) * 6);
                    double a = t * 0.3;
                    world.spawnParticle(Particle.HEART, head.clone().add(Math.cos(a) * 3, -2, Math.sin(a) * 3), 1, 0, 0, 0, 0);
                } else {
                    // comes down and blows kisses
                    boolean r = (t / 12) % 2 == 0;
                    m.pose(-5, 0, r ? -8 : -125, r ? -8 : 20, r ? -125 : -8, r ? -20 : 8, 0, 0);
                    m.to(0, Math.max(0, 3 - (t - 160) / 20.0 * 3), 3, 0);
                }
                if (t % 4 == 0) world.spawnParticle(Particle.HEART, head.clone().add(rnd.nextDouble() * 6 - 3, rnd.nextDouble() * 2 - 1, rnd.nextDouble() * 6 - 3), 1, 0, 0, 0, 0);
            }
            case "wa_fireworks" -> {
                if (t == 1) m.hold(Material.FIREWORK_ROCKET, Material.FIREWORK_ROCKET);
                // looks up, fires from each hand in turn: faster and faster at the end
                int every = t > 160 ? 6 : t > 100 ? 10 : 16;
                boolean left = (t / every) % 2 == 0;
                int in = t % every;
                double up = in < every / 2 ? -172 : -95;
                m.pose(-32, -4, left ? up : -40, -18, left ? -40 : up, 18, 3, -3);
                m.to(0, hop(t % 40, 0, 14, 0.8), 0, wave(t, 80) * 22);
                if (in == 0) {
                    double side = left ? 1.8 : -1.8;
                    rocket(me.clone().add(side, 7.5, 0.5), 1 + rnd.nextInt(2), rainbow(rnd.nextDouble()), rainbow(rnd.nextDouble()));
                }
            }
            case "wa_rainbow" -> {
                if (t <= 25) {
                    // winds up: arms back, leaning in
                    m.pose(10, 18, 35, -20, 35, 20, 18, -18);
                    m.to(0, 0, 0, t * 6);
                } else if (t <= 170) {
                    // flies round the stage, one arm ahead like a hero, a rainbow behind
                    double a = (t - 25) * 0.085, px = Math.sin(a) * 4.5, pz = Math.cos(a) * 3.5, py = 3 + Math.sin(a * 2) * 1.5;
                    m.pose(-22, 22, 25, -14, -165, 8, 30, 22);
                    m.to(px, py, pz, heading(Math.cos(a) * 4.5, -Math.sin(a) * 3.5));
                    for (int i = 0; i < 5; i++) dust(stage.clone().add(px, py + 0.6 + i * 1.2, pz), rainbow(t / 40.0 + i * 0.12), 2.2f, 2, 0.15);
                } else {
                    m.pose(-18, -3, -165 + wave(t, 12) * 12, -28, -165 - wave(t, 12) * 12, 28, 0, 0);
                    m.to(0, hop(t, 170, 22, 1.4), 0, 0);
                    if (t == 172) for (int i = 0; i < 40; i++) dust(head.clone().add(rnd.nextDouble() * 8 - 4, rnd.nextDouble() * 4 - 4, rnd.nextDouble() * 8 - 4), rainbow(i / 40.0), 2.5f, 1, 0);
                }
            }
            case "wa_lightning" -> {
                if (t == 1) m.hold(Material.TRIDENT, null);
                if (t <= 40) {
                    // raises the trident and calls the storm
                    m.pose(-30, -3, -12, -15, -172, 10, 8, -8);
                    m.to(0, 0, 0, 0);
                    world.spawnParticle(Particle.ELECTRIC_SPARK, head, 8, 2, 2, 2, 0.05);
                } else if (t <= 120) {
                    if (t == 41) bolt(me);
                    // lifted into the sky, spinning, arms wide
                    m.pose(-20, 0, -70, -60, -150, 40, 10, -10);
                    m.to(0, (t - 40) / 80.0 * 5, 0, t * 15);
                    if (t % 15 == 0) bolt(stage.clone().add(rnd.nextDouble() * 14 - 7, 0, rnd.nextDouble() * 8 - 4));
                    world.spawnParticle(Particle.ELECTRIC_SPARK, me.clone().add(0, 3, 0), 10, 1.5, 2, 1.5, 0.15);
                } else if (t <= 145) {
                    // lands on one knee: leaning, the trident driven down
                    m.pose(25, 22, 15, -20, -55, 15, -55, 28);
                    m.to(0, Math.max(-0.9, 5 - (t - 120) / 12.0 * 5.9), 0, 0);
                    if (t == 132) dust(stage.clone().add(0, 0.5, 0), Color.AQUA, 2.5f, 60, 3);
                } else {
                    m.pose(-35, -4, -20, -25, -175, 8, 4, -4);
                    m.to(0, 0, 0, 0);
                    if (t == 175 || t == 180 || t == 185) bolt(stage.clone().add(rnd.nextDouble() * 10 - 5, 0, 3 + rnd.nextDouble() * 3));
                }
            }
            case "wa_tnt" -> {
                if (t == 1) m.hold(Material.TNT, Material.FLINT_AND_STEEL);
                if (t < 150) {
                    // winds up behind the head and throws
                    int k = t % 25;
                    m.pose(k < 14 ? -8 : 10, k < 14 ? -4 : 12, -25, -20, k < 14 ? -175 : -55, 15, k < 14 ? 10 : -22, k < 14 ? -10 : 18);
                    m.to(0, 0, 0, wave(t, 100) * 25);
                    if (k == 14) {
                        org.bukkit.entity.Item tnt = world.dropItem(me.clone().add(0, 5.5, 1), new ItemStack(Material.TNT));
                        tnt.setPickupDelay(Integer.MAX_VALUE);
                        tnt.setVelocity(new org.bukkit.util.Vector(rnd.nextDouble() * 0.8 - 0.4, 0.5, 0.35 + rnd.nextDouble() * 0.3));
                        Bukkit.getScheduler().runTaskLater(plugin, () -> {
                            if (!tnt.isValid()) return;
                            world.spawnParticle(Particle.EXPLOSION_EMITTER, tnt.getLocation(), 1);
                            tnt.remove();
                        }, 18L);
                    }
                } else if (t < 170) {
                    // bends down and lights the big one
                    m.pose(35, 30, -60, -12, -60 + wave(t, 6) * 12, 12, -25, 20);
                    m.to(0, -0.4, 0, 0);
                    world.spawnParticle(Particle.SMOKE, me.clone().add(0, 1, 1), 6, 1, 0.5, 1, 0.02);
                } else {
                    if (t == 170) for (int i = 0; i < 3; i++) world.spawnParticle(Particle.EXPLOSION_EMITTER, stage.clone().add(rnd.nextDouble() * 4 - 2, 1, rnd.nextDouble() * 4 - 2), 1);
                    // blown up, tumbling with limbs everywhere, and lands with arms up
                    boolean air = t < 196;
                    if (air) {
                        m.pose(wave(t, 7) * 25, wave(t, 11) * 15, -90 + wave(t, 6) * 80, -60, -90 - wave(t, 6) * 80, 60, wave(t, 5) * 50, -wave(t, 5) * 50);
                        m.to(0, hop(t, 170, 26, 7), 0, (t - 170) * 18);
                    } else {
                        m.pose(-18, -3, -165, -25, -165, 25, 0, 0);
                        m.to(0, 0, 0, 0);
                    }
                }
            }
            case "wa_dragon" -> {
                if (t == 1) m.wearChest(Material.ELYTRA);
                if (t <= 20) {
                    m.pose(15, 22, 30, -25, 30, 25, -22, 20);
                    m.to(0, -0.3, 0, 0);
                } else if (t <= 40) {
                    m.pose(-30, -5, -160, -30, -160, 30, 15, -15);
                    m.to(0, (t - 20) / 20.0 * 5, 0, 0);
                } else if (t <= 170) {
                    // glides round the stage: arms back and wide, breathing fire
                    double a = (t - 40) * 0.07, px = Math.sin(a) * 7, pz = Math.cos(a) * 5, py = 5 + Math.sin(a * 2) * 1.5;
                    m.pose(-15, 25, 25, -55 + wave(t, 24) * 12, 25, 55 - wave(t, 24) * 12, 28, 28);
                    m.to(px, py, pz, heading(Math.cos(a) * 7, -Math.sin(a) * 5));
                    world.spawnParticle(Particle.DRAGON_BREATH, me.clone().add(0, 5.5, 0), 8, 0.6, 0.3, 0.6, 0.01, 1.0f);
                } else {
                    m.pose(-25, -4, -168, -30, -168, 30, 0, 0);
                    m.to(0, Math.max(0, 5 - (t - 170) / 14.0 * 5), 0, 0);
                    if (t == 190) world.spawnParticle(Particle.DRAGON_BREATH, head, 60, 2, 1, 2, 0.05, 1.0f);
                }
            }
            case "wa_redline" -> {
                Color red = Color.fromRGB(0xFF1F3D);
                if (t <= 30) {
                    // charges up: crouched, fists low, red sparks pulled in
                    m.pose(20, 25, 25, -30, 25, 30, -20, 18);
                    m.to(0, -0.3, 0, 0);
                    double r = 6 - t / 30.0 * 5;
                    for (int i = 0; i < 3; i++) {
                        double a = t * 0.4 + i * 2.1;
                        dust(stage.clone().add(Math.cos(a) * r, 1 + i * 2, Math.sin(a) * r), red, 2f, 2, 0.1);
                    }
                } else if (t <= 110) {
                    if (t == 31) {
                        m.hold(Material.NETHERITE_SWORD, null);
                        world.spawnParticle(Particle.EXPLOSION_EMITTER, stage, 1);
                    }
                    // rises, spinning, the sword out, wrapped in red rings
                    m.pose(-10, 0, -60, -60, -90, 60, 12, -12);
                    m.to(0, Math.min(4, (t - 30) / 20.0 * 4), 0, t * 18);
                    for (int k = 0; k < 2; k++) {
                        double a = t * 0.3 + k * Math.PI;
                        dust(me.clone().add(Math.cos(a) * 3.5, (t % 20) / 20.0 * 7, Math.sin(a) * 3.5), red, 2.2f, 3, 0.05);
                    }
                    world.spawnParticle(Particle.FLAME, me.clone().add(0, 3, 0), 4, 1, 1.5, 1, 0.02);
                } else if (t <= 140) {
                    // hangs with the sword over its head, then slams down
                    if (t < 130) m.pose(-25, -6, -170, -15, -178, 12, 12, -12);
                    else m.pose(25, 25, 10, -30, -70, 15, -50, 30);
                    m.to(0, t < 130 ? 4 : Math.max(-0.8, 4 - (t - 130) / 8.0 * 4.8), 0, 0);
                    if (t == 139) rocket(head.clone().add(0, -3, 0), 0, red, Color.WHITE);
                } else {
                    // a shockwave, then a proud pose: the sword up, the other hand on the hip
                    if (t <= 160) {
                        double r = (t - 140) * 0.5;
                        for (int i = 0; i < 24; i++) {
                            double a = i * Math.PI / 12;
                            dust(stage.clone().add(Math.cos(a) * r, 0.3, Math.sin(a) * r), red, 2f, 1, 0);
                        }
                    }
                    m.pose(-18, -3, -35, -42, -172 + wave(t, 20) * 6, 8, 4, -6);
                    m.to(0, 0, 0, 0);
                    if (t % 20 == 0) rocket(stage.clone().add(rnd.nextDouble() * 10 - 5, 1, rnd.nextDouble() * 4), 1, red, Color.WHITE);
                }
            }
            case "wa_disco" -> {
                // a mirror ball over the stage, coloured beams and a flashing floor; the statue dances to the beat
                if (t == 1) s.entities.add(world.spawn(stage.clone().add(0, 13, 0), org.bukkit.entity.ItemDisplay.class, d -> {
                    d.setItemStack(new ItemStack(Material.SEA_LANTERN));
                    d.setPersistent(false);
                    d.setTeleportDuration(2);
                    d.setBrightness(new org.bukkit.entity.Display.Brightness(15, 15));
                    d.setTransformation(new org.bukkit.util.Transformation(new org.joml.Vector3f(), new org.joml.AxisAngle4f(), new org.joml.Vector3f(2.4f, 2.4f, 2.4f), new org.joml.AxisAngle4f()));
                }));
                if (!s.entities.isEmpty() && s.entities.get(0).isValid() && t % 2 == 0) {
                    Location ball = stage.clone().add(0, 13, 0);
                    ball.setYaw(t * 9f);
                    s.entities.get(0).teleport(ball);
                    for (int i = 0; i < 4; i++) {
                        double a = t * 0.07 + i * Math.PI / 2;
                        org.bukkit.util.Vector dir = new org.bukkit.util.Vector(Math.cos(a) * 0.7, -1, Math.sin(a) * 0.7).normalize();
                        for (double d = 1.5; d < 14; d += 1.2) dust(ball.clone().add(dir.clone().multiply(d)), rainbow(i / 4.0 + t / 80.0), 1.4f, 1, 0);
                    }
                }
                if (t % 10 == 0) for (int px = -6; px <= 6; px += 2) for (int pz = -3; pz <= 5; pz += 2)
                    if (((px + pz) / 2 + t / 10) % 2 == 0) dust(stage.clone().add(px, 0.15, pz), rainbow((px + pz + t / 10) / 9.0), 2.5f, 2, 0.3);
                danceMoves(m, t, 2);
            }
            case "wa_ice" -> {
                if (t <= 40) {
                    // the cold creeps up: hugging itself and shivering
                    m.pose(12 + wave(t, 3) * 3, 8, -75, 35, -75, -35, 4, -4);
                    m.to(wave(t, 3) * 0.06, 0, 0, 0);
                    double a = t * 0.4, r = 4 - t / 40.0 * 2.5;
                    for (int i = 0; i < 3; i++) world.spawnParticle(Particle.SNOWFLAKE, stage.clone().add(Math.cos(a + i * 2.1) * r, t / 40.0 * 7, Math.sin(a + i * 2.1) * r), 3, 0.1, 0.1, 0.1, 0);
                } else if (t <= 110) {
                    if (t == 41) {
                        s.entities.add(world.spawn(stage.clone(), org.bukkit.entity.BlockDisplay.class, d -> {
                            d.setBlock(Material.ICE.createBlockData());
                            d.setPersistent(false);
                            d.setTransformation(new org.bukkit.util.Transformation(new org.joml.Vector3f(-2.4f, 0, -2.4f), new org.joml.AxisAngle4f(), new org.joml.Vector3f(4.8f, 8.6f, 4.8f), new org.joml.AxisAngle4f()));
                        }));
                        world.spawnParticle(Particle.SNOWFLAKE, stage.clone().add(0, 4, 0), 120, 3, 4, 3, 0.05);
                    }
                    // frozen stiff (the pose stays)
                    m.to(0, 0, 0, 0);
                    if (t % 4 == 0) world.spawnParticle(Particle.SNOWFLAKE, stage.clone().add(rnd.nextDouble() * 8 - 4, 8 + rnd.nextDouble() * 2, rnd.nextDouble() * 8 - 4), 2, 0, 0, 0, 0.01);
                    if (t > 85 && t % 6 == 0) world.spawnParticle(Particle.BLOCK, stage.clone().add(0, 4, 0), 25, 2.4, 4, 2.4, Material.ICE.createBlockData());
                } else {
                    if (t == 111) {
                        for (Entity e : s.entities) e.remove();
                        s.entities.clear();
                        world.spawnParticle(Particle.BLOCK, stage.clone().add(0, 4, 0), 300, 2.6, 4, 2.6, Material.PACKED_ICE.createBlockData());
                        world.spawnParticle(Particle.SNOWFLAKE, stage.clone().add(0, 4, 0), 150, 4, 4, 4, 0.2);
                    }
                    // bursts out with arms flung wide, then cheers
                    if (t < 141) m.pose(-25, -6, -130, -70, -130, 70, 14, -14);
                    else m.pose(-18, -3, -165 + wave(t, 12) * 12, -28, -165 - wave(t, 12) * 12, 28, 0, 0);
                    m.to(0, hop(t, 111, 30, 3.5), 0, t < 141 ? (t - 111) * 12 : 0);
                    if (t % 5 == 0) {
                        double r = (t - 111) % 30 * 0.3;
                        for (int i = 0; i < 16; i++) dust(stage.clone().add(Math.cos(i * Math.PI / 8) * r, 0.3, Math.sin(i * Math.PI / 8) * r), Color.fromRGB(0x9FE8FF), 2f, 1, 0);
                    }
                }
            }
            case "wa_portal" -> {
                // vanishes in a puff of portal and pops up somewhere else, faster and faster, then home again
                if (t == 1) m.hold(Material.ENDER_PEARL, Material.ENDER_EYE);
                double[][] spots = {{0, 0, 0}, {-6, 0, 2}, {6, 0, 2}, {-4, 4, -3}, {4, 4, -3}, {0, 7, 1}, {-7, 2, -1}, {7, 2, -1}, {0, 0, 0}};
                int[] at = {1, 30, 55, 77, 97, 115, 131, 145, 158};
                int idx = 0;
                for (int i = 0; i < at.length; i++) if (t >= at[i]) idx = i;
                double[] sp = spots[idx];
                int since = t - at[idx];
                // after each jump: arms out for balance, then a look round, ready to throw the next pearl
                if (since < 8) m.pose(-5, 8, -80, -55, -80, 55, -18, 14);
                else m.pose(-8, -2, -30, -20, -160, 15, 3, -3);
                m.to(sp[0], sp[1], sp[2], heading(-sp[0], 16 - sp[2]));
                for (int i = 1; i < at.length; i++) if (t == at[i]) {
                    double[] was = spots[i - 1];
                    world.spawnParticle(Particle.PORTAL, stage.clone().add(was[0], was[1] + 3, was[2]), 200, 1.5, 3, 1.5, 0.6);
                    world.spawnParticle(Particle.REVERSE_PORTAL, stage.clone().add(sp[0], sp[1] + 3, sp[2]), 120, 1, 3, 1, 0.1);
                    m.snap();
                }
                if (t % 2 == 0) world.spawnParticle(Particle.PORTAL, me.clone().add(0, 3.5, 0), 12, 1.2, 3, 1.2, 0.3);
                if (t > 158) {
                    if (t == 160) for (int i = 0; i < 36; i++) {
                        double a = i * Math.PI / 18;
                        world.spawnParticle(Particle.END_ROD, stage.clone().add(Math.cos(a) * 5, 0.5, Math.sin(a) * 5), 2, 0, 0.3, 0, 0.05);
                    }
                    m.pose(-18, -3, -165 + wave(t, 12) * 12, -28, -165 - wave(t, 12) * 12, 28, 0, 0);
                    double a = t * 0.25;
                    for (int i = 0; i < 2; i++) dust(stage.clone().add(Math.cos(a + i * Math.PI) * 3, 1 + (t - 158) * 0.15, Math.sin(a + i * Math.PI) * 3), Color.fromRGB(0xB04BFF), 2f, 2, 0.05);
                }
            }
            case "wa_meteor" -> {
                // meteors rain onto the stage and the statue dodges them; the last, giant one it jumps clear of
                if (t < 130 && t % 18 == 10) {
                    double mx = rnd.nextDouble() * 12 - 6, mz = rnd.nextDouble() * 6 - 2;
                    meteor(stage.clone().add(mx, 0, mz), 1.6f, false);
                    s.dodge = new double[]{Math.max(-5, Math.min(5, -mx * 0.6)), Math.max(-2, Math.min(3, -mz * 0.5)), t};
                }
                if (t < 140) {
                    double[] d = s.dodge == null ? new double[]{0, 0, 0} : s.dodge;
                    int since = (int) (t - d[2]);
                    // a quick sidestep with arms up against the blast, then looks to the sky
                    if (since < 10) m.pose(8, 14, -115, -35, -115, 35, -28, 22);
                    else m.pose(-32, -3, -30, -22, -30, 22, 4, -4);
                    m.to(d[0], hop(since, 0, 9, 1.2), d[1], heading(-d[0], 16 - d[1]));
                } else if (t < 165) {
                    if (t == 140) meteor(stage.clone(), 4f, true);
                    // a great leap, tucked up
                    m.pose(15, 22, 40, -35, 40, 35, -65, -65);
                    m.to(0, hop(t, 140, 40, 8), 0, (t - 140) * 14);
                } else {
                    m.pose(-20, -3, -160, -30, -160, 30, t < 180 ? 12 : 0, t < 180 ? -12 : 0);
                    m.to(0, hop(t, 140, 40, 8), 0, 0);
                    if (t % 2 == 0) world.spawnParticle(Particle.FLAME, stage.clone().add(0, 0.5, 0), 6, 2.5, 0.2, 2.5, 0.02);
                }
            }
            case "wa_totem" -> {
                if (t <= 30) {
                    // hit after hit: thrown back each time
                    boolean hit = t % 8 < 3;
                    m.pose(hit ? -22 : 10, hit ? -10 : 10, hit ? 25 : -5, -25, hit ? 25 : -5, 25, hit ? 12 : 0, hit ? -12 : 0);
                    m.to(0, 0, -(t / 30.0), wave(t, 16) * 12);
                    if (t % 8 == 0) world.spawnParticle(Particle.DAMAGE_INDICATOR, head, 10, 1, 1, 1, 0.1);
                } else if (t <= 80) {
                    // down on its knees, slumped
                    m.pose(55, 38, 8, -6, 8, 6, 0, 0);
                    m.to(0, -3.2, -1, 0);
                    if (t % 3 == 0) world.spawnParticle(Particle.SOUL, stage.clone().add(0, 1, 0), 3, 2, 0.5, 2, 0.02);
                } else if (t <= 120) {
                    if (t == 81) {
                        m.hold(Material.TOTEM_OF_UNDYING, null);
                        world.spawnParticle(Particle.TOTEM_OF_UNDYING, stage.clone().add(0, 4, 0), 400, 2.5, 3.5, 2.5, 0.6);
                    }
                    // the totem held high pulls it up into the air
                    m.pose(-30, -5, -60, -55, -175, 10, 8, -8);
                    m.to(0, (t - 80) / 40.0 * 3, 0, (t - 80) * 12);
                    if (t % 2 == 0) world.spawnParticle(Particle.TOTEM_OF_UNDYING, me.clone().add(0, 3, 0), 15, 1.5, 2, 1.5, 0.3);
                } else {
                    m.pose(-18, -3, -165 + wave(t, 12) * 12, -28, -172, 10, 0, 0);
                    m.to(0, Math.max(0, 3 - (t - 120) / 25.0 * 3), 0, 0);
                    if (t == 175) world.spawnParticle(Particle.TOTEM_OF_UNDYING, stage.clone().add(0, 5, 0), 300, 4, 3, 4, 0.8);
                }
            }
            case "wa_rocket" -> {
                if (t <= 30) {
                    // ready to go: knees bent, fists down, smoke at its feet
                    m.pose(10, 22, 18, -14, 18, 14, -22, 20);
                    m.to(0, -0.4, 0, 0);
                    world.spawnParticle(Particle.CAMPFIRE_COSY_SMOKE, stage.clone().add(0, 0.3, 0), 4, 1.5, 0.1, 1.5, 0.02);
                } else if (t <= 90) {
                    // lift-off on a column of fire, one fist ahead
                    double f = (t - 30) / 60.0, py = f * f * 22;
                    m.pose(-30, -3, -8, -12, -176, 6, 6, 6);
                    m.to(0, py, 0, (t - 30) * 10);
                    Location feet = stage.clone().add(0, py, 0);
                    world.spawnParticle(Particle.FLAME, feet, 20, 0.6, 0.3, 0.6, 0.05);
                    world.spawnParticle(Particle.LARGE_SMOKE, feet.clone().add(0, -1, 0), 6, 0.8, 0.5, 0.8, 0.02);
                } else if (t <= 130) {
                    double a = (t - 90) / 40.0 * Math.PI * 2;
                    m.pose(-15, 15, 22, -12, -170, 8, 28, 20);
                    m.to(Math.sin(a) * 4, 22 + (1 - Math.cos(a)) * 3, 0, Math.toDegrees(a));
                    world.spawnParticle(Particle.FIREWORK, me.clone().add(0, 2, 0), 4, 0.3, 0.3, 0.3, 0.02);
                    if (t == 100 || t == 112 || t == 124) rocket(stage.clone().add(rnd.nextDouble() * 12 - 6, 14, rnd.nextDouble() * 6 - 3), 1, rainbow(rnd.nextDouble()), Color.WHITE);
                } else if (t <= 185) {
                    // the parachute: both hands up on the straps, swinging, a red and white canopy overhead
                    double py = 22 - (t - 130) / 55.0 * 22, sway = wave(t, 42) * 1.2;
                    m.pose(-15, 0, -165, -16, -165, 16, 5 + wave(t, 42) * 8, -5 + wave(t, 42) * 8);
                    m.to(sway, py, 0, wave(t, 42) * 15);
                    if (t % 2 == 0) for (int i = 0; i < 20; i++) {
                        double a = i * Math.PI / 10, r = 4.5;
                        dust(stage.clone().add(sway + Math.cos(a) * r, py + 10, Math.sin(a) * r), i % 2 == 0 ? Color.RED : Color.WHITE, 2.4f, 1, 0);
                        dust(stage.clone().add(sway + Math.cos(a) * r * 0.55, py + 11.1, Math.sin(a) * r * 0.55), i % 2 == 0 ? Color.WHITE : Color.RED, 2.4f, 1, 0);
                    }
                } else {
                    if (t == 186) world.spawnParticle(Particle.CLOUD, stage.clone().add(0, 0.3, 0), 40, 2, 0.2, 2, 0.05);
                    m.pose(-18, -3, -165 + wave(t, 10) * 12, -28, -165 - wave(t, 10) * 12, 28, 0, 0);
                    m.to(0, 0, 0, 0);
                }
            }
            case "wa_money" -> {
                // makes it rain: throws money to the crowd, money falls from the sky, then a jackpot
                if (t == 1) m.hold(Material.GOLD_INGOT, Material.EMERALD);
                Material[] cash = {Material.GOLD_INGOT, Material.GOLD_NUGGET, Material.EMERALD, Material.PAPER};
                if (t < 150) {
                    boolean left = (t / 8) % 2 == 0;
                    int k = t % 8;
                    double throwing = k < 4 ? -150 : -75;
                    m.pose(-6, -2, left ? throwing : -35, -24, left ? -35 : throwing, 24, left ? 6 : -6, left ? -6 : 6);
                    m.to(wave(t, 60) * 0.8, hop(t % 20, 0, 12, 0.35), 0, wave(t, 80) * 25);
                    if (k == 4) {
                        org.bukkit.entity.Item it = world.dropItem(me.clone().add(left ? 1.5 : -1.5, 5.5, 1), new ItemStack(cash[rnd.nextInt(cash.length)]));
                        it.setPickupDelay(Integer.MAX_VALUE);
                        it.setVelocity(new org.bukkit.util.Vector(rnd.nextDouble() * 0.6 - 0.3, 0.45, 0.45 + rnd.nextDouble() * 0.35));
                        Bukkit.getScheduler().runTaskLater(plugin, it::remove, 50L);
                    }
                    if (t % 3 == 0) {
                        org.bukkit.entity.Item it = world.dropItem(stage.clone().add(rnd.nextDouble() * 16 - 8, 16, rnd.nextDouble() * 10 - 3), new ItemStack(cash[rnd.nextInt(cash.length)]));
                        it.setPickupDelay(Integer.MAX_VALUE);
                        Bukkit.getScheduler().runTaskLater(plugin, it::remove, 45L);
                    }
                } else {
                    if (t == 150) s.entities.add(world.spawn(stage.clone().add(0, 10, -3), org.bukkit.entity.TextDisplay.class, d -> {
                        d.text(Text.mm("<gradient:#fff27a:#2fd35a><bold>$ JACKPOT $"));
                        d.setBillboard(org.bukkit.entity.Display.Billboard.CENTER);
                        d.setBackgroundColor(Color.fromARGB(0, 0, 0, 0));
                        d.setShadowed(true);
                        d.setPersistent(false);
                        d.setTransformation(new org.bukkit.util.Transformation(new org.joml.Vector3f(), new org.joml.AxisAngle4f(), new org.joml.Vector3f(3f, 3f, 3f), new org.joml.AxisAngle4f()));
                    }));
                    m.pose(-20, -4, -168 + wave(t, 10) * 10, -28, -168 - wave(t, 10) * 10, 28, 0, 0);
                    m.to(0, hop(t, 150, 20, 2.5), 0, t < 170 ? (t - 150) * 18 : 0);
                    if (t % 2 == 0) world.spawnParticle(Particle.BLOCK, stage.clone().add(0, 0.5, 0), 20, 3, 0.3, 3, Material.GOLD_BLOCK.createBlockData());
                    if (t % 8 == 0) world.spawnParticle(Particle.HAPPY_VILLAGER, head, 20, 3, 2, 3, 0);
                }
            }
            default -> {
                // the basic celebration in acts: waves to the crowd, two big hops, a full spin, a bow, a final cheer
                if (t <= 45) {
                    m.pose(-6, -2, -10, -10, -168, 22 + wave(t, 14) * 22, 2, -2);
                    m.to(0, 0, 0, wave(t, 60) * 16);
                } else if (t <= 85) {
                    int k = (t - 46) % 20;
                    double up = hop(k, 0, 18, 2.2);
                    if (up > 0.5) m.pose(-18, -3, -168, -25, -168, 25, -18, 14);
                    else m.pose(12, 18, 22, -12, 22, 12, -14, 10);
                    m.to(0, up, 0, 0);
                    if (k == 17) world.spawnParticle(Particle.BLOCK, stage.clone().add(0, 0.2, 0), 40, 2, 0.1, 2, Material.GOLD_BLOCK.createBlockData());
                } else if (t <= 120) {
                    double yaw = (t - 85) / 35.0 * 360;
                    m.pose(-8, 0, 0, -85, 0, 85, 10, -10);
                    m.to(0, hop(t, 85, 35, 1.0), 0, yaw);
                    if (t % 4 == 0) dust(stage.clone().add(Math.cos(yaw / 57.3) * 3, 2 + (t - 85) * 0.15, Math.sin(yaw / 57.3) * 3), Color.fromRGB(0xFFD36A), 2f, 3, 0.1);
                } else if (t <= 150) {
                    // a deep bow to the crowd and back up
                    double b = Math.sin((t - 120) / 30.0 * Math.PI);
                    m.pose(b * 50, b * 30, 12, -6, 12 + b * 15, 6, 0, 0);
                    m.to(0, 0, 0, 0);
                } else {
                    m.pose(-22, -4, -165 + wave(t, 10) * 14, -28, -165 - wave(t, 10) * 14, 28, 0, 0);
                    m.to(0, hop(t, 150, 14, 1.5), 0, wave(t, 16) * 12);
                }
                if (t == 60 || t == 100) rocket(stage.clone().add(rnd.nextDouble() * 6 - 3, 2, -2), 1, Color.RED, Color.YELLOW);
            }
        }
        if (s.anim.equals("wa_dance") && t % 3 == 0) world.spawnParticle(Particle.NOTE, head.clone().add(rnd.nextDouble() * 4 - 2, rnd.nextDouble() * 2, rnd.nextDouble() * 4 - 2), 0, rnd.nextDouble(), 0, 0, 1);
    }

    /** -1 .. 1, once every {@code period} ticks. */
    private static double wave(int t, double period) {
        return Math.sin(t * Math.PI * 2 / period);
    }

    /** Walking: arms and legs swinging in turn. */
    private static void walk(VictoryRig m, int t, int period, double headX, double lean) {
        double w = wave(t, period);
        m.pose(headX, lean, -w * 28 - 6, -6, w * 28 - 6, 6, w * 26, -w * 26);
    }

    /** Five dance moves of two seconds each, {@code amount} how wide they go. */
    private void danceMoves(VictoryRig m, int t, double amount) {
        int k = (t - 1) % 40;
        switch ((t - 1) / 40) {
            case 0 -> {
                // sways and points up in turn, to the left and to the right
                boolean r = k % 20 < 10;
                m.pose(r ? -12 : -12, 0, r ? -20 : -172, -18, r ? -172 : -20, 18, r ? -10 : 10, r ? 10 : -10);
                m.joint(VictoryRig.BODY, 0, 0, r ? 7 : -7);
                m.to((r ? 1 : -1) * 0.9 * amount, 0, 0, (r ? 1 : -1) * 18);
            }
            case 1 -> {
                // a jump and a turn with arms out
                m.pose(-8, 0, -15, -80, -15, 80, 14, -14);
                m.to(0, hop(k % 20, 0, 12, 0.9), 0, k * 9);
            }
            case 2 -> {
                // the grapevine: side steps, arms pumping
                double w = wave(k, 10);
                m.pose(4, 5, -70 + w * 30, -10, -70 - w * 30, 10, w * 24, -w * 24);
                m.to(Math.sin(k * Math.PI / 20) * 2.5 * amount, hop(k % 10, 0, 10, 0.25), 0, Math.cos(k * Math.PI / 20) * 28);
            }
            case 3 -> {
                // arms swinging together from side to side, the hips against them
                double w = wave(k, 14);
                m.pose(0, 0, -18 + w * 8, -32 - w * 38, -18 - w * 8, 32 - w * 38, 8 * w, -8 * w);
                m.joint(VictoryRig.BODY, 0, w * 14, 0);
                m.to(w * 0.5, 0, 0, 0);
            }
            default -> {
                // jumping jacks to finish
                boolean open = k % 14 < 7;
                m.pose(-14, -2, open ? -170 : -10, open ? -30 : -10, open ? -170 : -10, open ? 30 : 10, 0, 0);
                m.joint(VictoryRig.LLEG, 0, 0, open ? -22 : -2);
                m.joint(VictoryRig.RLEG, 0, 0, open ? 22 : 2);
                m.to(0, hop(k % 14, 0, 14, 1.2), 0, 0);
            }
        }
    }

    /** A burning rock that falls from the sky onto {@code at} in a second; {@code big} shakes the whole stage. */
    private void meteor(Location at, float size, boolean big) {
        Location sky = at.clone().add(-10, 26, -8);
        org.bukkit.entity.ItemDisplay rock = world.spawn(sky, org.bukkit.entity.ItemDisplay.class, d -> {
            d.setItemStack(new ItemStack(Material.MAGMA_BLOCK));
            d.setPersistent(false);
            d.setBrightness(new org.bukkit.entity.Display.Brightness(15, 15));
            d.setTeleportDuration(20);
            d.setTransformation(new org.bukkit.util.Transformation(new org.joml.Vector3f(), new org.joml.AxisAngle4f(0.7f, 1, 0, 1), new org.joml.Vector3f(size, size, size), new org.joml.AxisAngle4f()));
        });
        Bukkit.getScheduler().runTaskLater(plugin, () -> { if (rock.isValid()) rock.teleport(at.clone().add(0, size / 2, 0)); }, 1L);
        for (int i = 2; i <= 20; i += 2) {
            int n = i;
            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                if (!rock.isValid()) return;
                double f = n / 21.0;
                Location l = sky.clone().add((at.getX() - sky.getX()) * f, (at.getY() - sky.getY()) * f, (at.getZ() - sky.getZ()) * f);
                world.spawnParticle(Particle.FLAME, l, 12, 0.4, 0.4, 0.4, 0.02);
                world.spawnParticle(Particle.LARGE_SMOKE, l, 4, 0.4, 0.4, 0.4, 0.01);
            }, n);
        }
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            world.spawnParticle(big ? Particle.EXPLOSION_EMITTER : Particle.EXPLOSION, at.clone().add(0, 0.5, 0), big ? 3 : 2, 1, 0.3, 1, 0);
            world.spawnParticle(Particle.LAVA, at, big ? 60 : 15, size, 0.3, size, 0);
        }, 21L);
        Bukkit.getScheduler().runTaskLater(plugin, rock::remove, big ? 70L : 40L);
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
