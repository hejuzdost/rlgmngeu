package eu.theredline.core;

import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.util.Transformation;
import org.joml.AxisAngle4f;
import org.joml.Vector3f;

import java.io.BufferedReader;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

/**
 * 20 presents hidden around the hub. Walking into one finds it (50 coins, once per player); all of them pay
 * 1000 coins more. Each player only sees the presents they haven't found yet, and a few sparkles give the
 * ones close by away. The spots come from hub/gifts.txt (an automatic search for covered, reachable corners)
 * and can be moved by an admin with /darky set &lt;n&gt; (saved in plaza-gifts.yml).
 */
public final class HubGifts implements Listener {
    public static final int EACH = 50, ALL = 1000;
    /** The presents' looks: id, the box's concrete colour, the ribbon's block texture, the aura's colour. */
    static final String[][] LOOKS = {{"red", "red", "gold_block", "FF4A4A"}, {"lime", "lime", "white_concrete", "7CFF4A"},
            {"blue", "light_blue", "gold_block", "6FD6FF"}, {"yellow", "yellow", "red_concrete", "FFE14A"},
            {"magenta", "magenta", "white_concrete", "FF6FE0"}, {"white", "white", "red_concrete", "FFFFFF"}, {"orange", "orange", "gold_block", "FFA54A"}};
    /** How high a present floats over its spot and how far it bobs. */
    private static final double FLOAT = 0.9, BOB = 0.15;
    private int tick;

    private final RedlineCore plugin;
    private final File file;
    private final List<int[]> spots = new ArrayList<>();
    private final List<ItemDisplay> shown = new ArrayList<>();

    public HubGifts(RedlineCore plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "plaza-gifts.yml");
    }

    private World world() {
        return plugin.lobby().world();
    }

    public void start() {
        if (!Hub.on()) return;
        load();
        for (int i = 0; i < spots.size(); i++) shown.add(null);
        // presents in chunks that were unloaded come back; sparkles near the ones a player still looks for
        Bukkit.getScheduler().runTaskTimer(plugin, this::respawn, 40L, 200L);
        Bukkit.getScheduler().runTaskTimer(plugin, this::sparkle, 60L, 5L);
        Bukkit.getScheduler().runTaskTimer(plugin, this::animate, 60L, 10L);
    }

    private void load() {
        spots.clear();
        if (file.exists()) {
            for (String s : YamlConfiguration.loadConfiguration(file).getStringList("spots")) spots.add(parse(s));
            if (!spots.isEmpty()) return;
        }
        try (InputStream in = plugin.getResource("hub/gifts.txt")) {
            if (in == null) return;
            for (String line : new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8)).lines().toList())
                if (!line.isBlank() && !line.startsWith("#")) spots.add(parse(line));
        } catch (IOException e) {
            plugin.getLogger().warning("Could not read hub/gifts.txt: " + e.getMessage());
        }
    }

    private static int[] parse(String s) {
        String[] p = s.trim().split("\\s+");
        return new int[]{Integer.parseInt(p[0]), Integer.parseInt(p[1]), Integer.parseInt(p[2])};
    }

    private void save() {
        YamlConfiguration y = new YamlConfiguration();
        y.set("spots", spots.stream().map(s -> s[0] + " " + s[1] + " " + s[2]).toList());
        try {
            y.save(file);
        } catch (IOException e) {
            plugin.getLogger().warning("Could not save plaza-gifts.yml: " + e.getMessage());
        }
    }

    private Location at(int i) {
        int[] s = spots.get(i);
        return new Location(world(), s[0] + 0.5, s[1], s[2] + 0.5);
    }

    // ---------------------------------------------------------------- the presents

    private void respawn() {
        World w = world();
        for (int i = 0; i < spots.size(); i++) {
            ItemDisplay d = shown.get(i);
            if (d != null && d.isValid()) continue;
            int[] s = spots.get(i);
            if (!w.isChunkLoaded(s[0] >> 4, s[2] >> 4)) continue;
            int n = i;
            ItemStack box = new ItemStack(Material.PAPER);
            var meta = box.getItemMeta();
            meta.setItemModel(new org.bukkit.NamespacedKey("rlgmng", "hub_gift_" + LOOKS[n % LOOKS.length][0]));
            box.setItemMeta(meta);
            ItemDisplay nd = w.spawn(at(i).add(0, FLOAT, 0), ItemDisplay.class, x -> {
                x.setItemStack(box);
                x.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.NONE);
                x.setPersistent(false);
                // hidden by default: only those still looking for it are shown it (see sync)
                x.setVisibleByDefault(false);
                x.addScoreboardTag("rl_hubgift");
                x.setBrightness(new org.bukkit.entity.Display.Brightness(15, 15));
                x.setTeleportDuration(10);
                x.setTransformation(new Transformation(new Vector3f(), new AxisAngle4f(), new Vector3f(0.6f, 0.6f, 0.6f), new AxisAngle4f()));
            });
            shown.set(i, nd);
            for (Player p : w.getPlayers()) sync(p);
        }
    }

    /** Shows this player the presents they haven't found (none when they have them all). */
    private void sync(Player p) {
        for (int i = 0; i < shown.size(); i++) {
            ItemDisplay d = shown.get(i);
            if (d == null || !d.isValid()) continue;
            if (found(p, i)) p.hideEntity(plugin, d);
            else p.showEntity(plugin, d);
        }
    }

    /** Back in the lobby: presents may have been made anew while they were away. */
    @EventHandler
    public void onWorld(org.bukkit.event.player.PlayerChangedWorldEvent e) {
        if (e.getPlayer().getWorld().equals(world())) sync(e.getPlayer());
    }

    private boolean found(Player p, int i) {
        PlayerData d = plugin.data(p);
        return d.giftsFound.contains(i) || d.giftsFound.size() >= spots.size();
    }

    /** The presents float: a slow turn and a gentle bob up and down. */
    private void animate() {
        tick++;
        for (int i = 0; i < shown.size(); i++) {
            ItemDisplay d = shown.get(i);
            if (d == null || !d.isValid()) continue;
            Location l = at(i).add(0, FLOAT + Math.sin(tick * 0.5 + i) * BOB, 0);
            l.setYaw((tick * 12f + i * 37f) % 360f);
            d.teleport(l);
        }
    }

    /**
     * A soft aura round the presents a player still looks for: a slowly turning ring of their colour, a glimmer
     * now and then, and from further away a little light rising from them so they can be spotted.
     */
    private void sparkle() {
        World w = world();
        double a = System.currentTimeMillis() / 400.0;
        for (Player p : w.getPlayers()) {
            if (plugin.busy(p) || plugin.data(p).giftsFound.size() >= spots.size()) continue;
            for (int i = 0; i < spots.size(); i++) {
                if (found(p, i)) continue;
                Location c = at(i).add(0, FLOAT + 0.25, 0);
                double dist = c.distanceSquared(p.getLocation());
                if (dist > 40 * 40) continue;
                org.bukkit.Color col = org.bukkit.Color.fromRGB(Integer.parseInt(LOOKS[i % LOOKS.length][3], 16));
                if (dist < 20 * 20) {
                    for (int k = 0; k < 3; k++) {
                        double b = a + i + k * Math.PI * 2 / 3;
                        p.spawnParticle(Particle.DUST, c.clone().add(Math.cos(b) * 0.65, Math.sin(a * 0.7 + k) * 0.2, Math.sin(b) * 0.65), 1, 0, 0, 0, 0,
                                new Particle.DustOptions(col, 0.8f));
                    }
                    if ((int) (a * 2 + i) % 5 == 0) p.spawnParticle(Particle.WAX_ON, c, 1, 0.3, 0.3, 0.3, 0);
                    if ((int) (a * 3 + i) % 7 == 0) p.spawnParticle(Particle.END_ROD, c.clone().add(0, 0.3, 0), 1, 0.25, 0.2, 0.25, 0.005);
                } else if ((int) (a * 2 + i) % 4 == 0) {
                    p.spawnParticle(Particle.END_ROD, c.clone().add(0, 0.5, 0), 1, 0.1, 0.3, 0.1, 0.02);
                }
            }
        }
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent e) {
        if (e.getPlayer().getWorld().equals(world())) sync(e.getPlayer());
    }

    @EventHandler
    public void onMove(PlayerMoveEvent e) {
        if (!e.hasChangedBlock() || spots.isEmpty()) return;
        Player p = e.getPlayer();
        if (!p.getWorld().equals(world())) return;
        Location to = e.getTo();
        for (int i = 0; i < spots.size(); i++) {
            int[] s = spots.get(i);
            if (Math.abs(to.getBlockX() - s[0]) > 1 || Math.abs(to.getBlockZ() - s[2]) > 1 || Math.abs(to.getBlockY() - s[1]) > 1) continue;
            if (!found(p, i)) find(p, i);
        }
    }

    private void find(Player p, int i) {
        PlayerData d = plugin.data(p);
        if (!d.giftsFound.add(i)) return;
        plugin.dataStore().markDirty();
        ItemDisplay disp = shown.get(i);
        if (disp != null && disp.isValid()) p.hideEntity(plugin, disp);
        int count = d.giftsFound.size(), total = spots.size();
        plugin.addCoins(p, EACH, Lang.t(p, "gift.reason"));
        Location l = at(i).add(0, 0.6, 0);
        p.spawnParticle(Particle.FIREWORK, l, 25, 0.3, 0.3, 0.3, 0.08);
        p.playSound(l, Sound.ENTITY_PLAYER_LEVELUP, 0.8f, 1.6f);
        p.playSound(l, Sound.BLOCK_NOTE_BLOCK_BELL, 1f, 1.2f);
        Lang.msg(p, "gift.found", count, total, EACH);
        if (count >= total) {
            plugin.addCoins(p, ALL, Lang.t(p, "gift.reason.all"));
            p.showTitle(Title.title(Text.mm(Lang.t(p, "gift.all.title")), Text.mm(Lang.t(p, "gift.all.sub", ALL)),
                    Title.Times.times(Duration.ofMillis(300), Duration.ofSeconds(4), Duration.ofMillis(800))));
            Sfx.play(p, Sfx.ACHIEVEMENT, 1f, 1f);
            for (Player o : plugin.gameLobby().around(p)) Lang.msg(o, "gift.all.broadcast", Disguise.shown(p), total);
        } else {
            p.sendActionBar(Text.mm(Lang.t(p, "gift.bar", count, total)));
        }
    }

    // ---------------------------------------------------------------- /darky

    public void command(Player p, String[] args) {
        boolean admin = Rank.level(p) >= Rank.ADMINISTRATOR;
        if (admin && args.length >= 2 && (args[0].equalsIgnoreCase("set") || args[0].equalsIgnoreCase("tp"))) {
            int n;
            try {
                n = Integer.parseInt(args[1]) - 1;
            } catch (NumberFormatException e) {
                n = -1;
            }
            if (n < 0 || n >= spots.size()) {
                Lang.msg(p, "gift.admin.range", spots.size());
                return;
            }
            if (args[0].equalsIgnoreCase("tp")) {
                p.teleport(at(n));
                return;
            }
            Location l = p.getLocation();
            spots.set(n, new int[]{l.getBlockX(), l.getBlockY(), l.getBlockZ()});
            save();
            ItemDisplay old = shown.get(n);
            if (old != null) old.remove();
            shown.set(n, null);
            respawn();
            Lang.msg(p, "gift.admin.moved", n + 1);
            return;
        }
        Lang.msg(p, "gift.progress", plugin.data(p).giftsFound.size(), spots.size(), EACH, ALL);
        if (admin) {
            for (int i = 0; i < spots.size(); i++) {
                int[] s = spots.get(i);
                p.sendMessage(Text.mm("<gray>#" + (i + 1) + " <white>" + s[0] + " " + s[1] + " " + s[2]
                        + " <click:run_command:'/darky tp " + (i + 1) + "'><aqua>[tp]</aqua></click> <dark_gray>/darky set " + (i + 1)));
            }
        }
    }
}
