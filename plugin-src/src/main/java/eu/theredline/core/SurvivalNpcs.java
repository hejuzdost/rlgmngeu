package eu.theredline.core;

import io.papermc.paper.datacomponent.item.ResolvableProfile;
import net.kyori.adventure.key.Key;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Mannequin;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.profile.PlayerTextures;
import org.bukkit.util.Transformation;
import org.joml.AxisAngle4f;
import org.joml.Vector3f;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;

/**
 * NPCs placed by hand on the survival spawn island with /redline survnpc: a skin, a name over the head and a
 * command the player runs on a click (e.g. "shop", "rtp"). Kept in the config, spawned again at every start.
 */
public final class SurvivalNpcs implements Listener {
    private static final String TAG = "rl_snpc", CFG = "survival.spawn-npcs";
    private static final Set<String> VANILLA = Set.of("steve", "alex", "ari", "efe", "kai", "makena", "noor", "sunny", "zuri");
    private static Set<String> packSkins;
    private final RedlineCore plugin;
    /** Entity -> the NPC's id in the config. */
    private final Map<UUID, String> ids = new HashMap<>();
    private final Map<UUID, Long> cooldown = new HashMap<>();

    public SurvivalNpcs(RedlineCore plugin) {
        this.plugin = plugin;
    }

    private World world() {
        return plugin.sspawn().spawn().getWorld();
    }

    private ConfigurationSection section() {
        ConfigurationSection s = plugin.getConfig().getConfigurationSection(CFG);
        return s != null ? s : plugin.getConfig().createSection(CFG);
    }

    private static Set<String> packSkins() {
        if (packSkins == null) packSkins = new TreeSet<>(SkinArt.all().keySet());
        return packSkins;
    }

    // ---------------------------------------------------------------- spawning

    public void spawnAll() {
        World w = world();
        for (Entity e : w.getEntities()) if (e.getScoreboardTags().contains(TAG)) e.remove();
        ids.clear();
        ConfigurationSection s = section();
        for (String id : s.getKeys(false)) spawn(id, s.getConfigurationSection(id));
    }

    private void spawn(String id, ConfigurationSection c) {
        if (c == null) return;
        World w = world();
        String[] v = c.getString("at", "").split(",");
        if (v.length != 4) return;
        Location at = new Location(w, Double.parseDouble(v[0]), Double.parseDouble(v[1]), Double.parseDouble(v[2]), Float.parseFloat(v[3]), 0f);
        String skin = c.getString("skin", "steve");
        Mannequin m = w.spawn(at, Mannequin.class, e -> {
            e.setProfile(profile(skin));
            e.setImmovable(true);
            e.setAI(false);
            e.setSilent(true);
            e.setInvulnerable(true);
            e.setCollidable(false);
            e.setPersistent(false);
            e.setDescription(null);
            e.addScoreboardTag(TAG);
            if (packSkins().contains(skin)) Npcs.outfit(skin, e.getEquipment());
        });
        ids.put(m.getUniqueId(), id);
        String name = c.getString("name", "");
        if (name.isEmpty()) return;
        long lines = name.chars().filter(ch -> ch == '\n').count();
        w.spawn(at.clone().add(0, 2.1 + lines * 0.27, 0), TextDisplay.class, d -> {
            d.text(Text.mm(name));
            d.setBillboard(Display.Billboard.CENTER);
            d.setShadowed(true);
            d.setBackgroundColor(Color.fromARGB(0, 0, 0, 0));
            d.setPersistent(false);
            d.addScoreboardTag(TAG);
            d.setTransformation(new Transformation(new Vector3f(), new AxisAngle4f(), new Vector3f(1, 1, 1), new AxisAngle4f()));
        });
    }

    /** A drawn skin from the pack, one of the default Minecraft skins, or any player's skin by name. */
    private static ResolvableProfile profile(String skin) {
        if (packSkins().contains(skin))
            return ResolvableProfile.resolvableProfile().skinPatch(s -> s.body(Key.key("rlgmng", "entity/npc/" + skin)).model(PlayerTextures.SkinModel.CLASSIC)).build();
        if (VANILLA.contains(skin)) {
            boolean slim = skin.equals("alex") || skin.equals("noor") || skin.equals("zuri") || skin.equals("makena");
            return ResolvableProfile.resolvableProfile().skinPatch(s -> s.body(Key.key("minecraft", "entity/player/" + (slim ? "slim/" : "wide/") + skin))
                    .model(slim ? PlayerTextures.SkinModel.SLIM : PlayerTextures.SkinModel.CLASSIC)).build();
        }
        return ResolvableProfile.resolvableProfile().name(skin).build();
    }

    // ---------------------------------------------------------------- clicks

    @EventHandler(priority = EventPriority.LOWEST)
    public void onClick(PlayerInteractEntityEvent e) {
        String id = ids.get(e.getRightClicked().getUniqueId());
        if (id == null) return;
        e.setCancelled(true);
        if (e.getHand() != EquipmentSlot.HAND) return;
        click(e.getPlayer(), id);
    }

    /** Hitting an NPC counts as a click too. */
    @EventHandler(priority = EventPriority.HIGHEST)
    public void onHit(io.papermc.paper.event.player.PrePlayerAttackEntityEvent e) {
        String id = ids.get(e.getAttacked().getUniqueId());
        if (id == null) return;
        e.setCancelled(true);
        click(e.getPlayer(), id);
    }

    private void click(Player p, String id) {
        long now = System.currentTimeMillis();
        if (now - cooldown.getOrDefault(p.getUniqueId(), 0L) < 700) return;
        cooldown.put(p.getUniqueId(), now);
        String cmd = section().getString(id + ".cmd", "");
        if (cmd.isEmpty()) return;
        Sfx.play(p, Sfx.CLICK, 0.6f, 1.2f);
        p.performCommand(cmd.replace("{player}", p.getName()));
    }

    // ---------------------------------------------------------------- /redline survnpc

    /** args[0] is "survnpc". */
    public void command(Player p, String[] args) {
        String sub = args.length > 1 ? args[1].toLowerCase(Locale.ROOT) : "";
        if (!sub.equals("help") && !sub.isEmpty() && !sub.equals("list") && !plugin.sspawn().is(p.getWorld())) {
            Lang.msg(p, "snpc.notthere");
            return;
        }
        switch (sub) {
            case "add" -> {
                if (args.length < 3) { Lang.msg(p, "snpc.help"); return; }
                String skin = skin(p, args[2]);
                if (skin == null) return;
                int n = 1;
                while (section().contains(String.valueOf(n))) n++;
                String id = String.valueOf(n);
                section().set(id + ".skin", skin);
                section().set(id + ".cmd", join(args, 3));
                section().set(id + ".name", "");
                place(p, id);
                Lang.msg(p, "snpc.added", id);
            }
            case "move" -> { String id = nearest(p); if (id != null) { place(p, id); Lang.msg(p, "snpc.moved", id); } }
            case "skin" -> {
                String id = nearest(p);
                if (id == null) return;
                if (args.length < 3) { Lang.msg(p, "snpc.help"); return; }
                String skin = skin(p, args[2]);
                if (skin == null) return;
                section().set(id + ".skin", skin);
                save(p, id);
            }
            case "name" -> {
                String id = nearest(p);
                if (id == null) return;
                section().set(id + ".name", join(args, 2).replace("\\n", "\n").replace("|", "\n"));
                save(p, id);
            }
            case "cmd" -> {
                String id = nearest(p);
                if (id == null) return;
                String cmd = join(args, 2);
                section().set(id + ".cmd", cmd.equalsIgnoreCase("none") ? "" : cmd);
                save(p, id);
            }
            case "remove" -> {
                String id = nearest(p);
                if (id == null) return;
                section().set(id, null);
                plugin.saveConfig();
                spawnAll();
                Lang.msg(p, "snpc.removed", id);
            }
            case "list" -> {
                ConfigurationSection s = section();
                if (s.getKeys(false).isEmpty()) Lang.msg(p, "snpc.none");
                for (String id : s.getKeys(false))
                    Lang.msg(p, "snpc.entry", id, s.getString(id + ".skin"), s.getString(id + ".cmd", "").isEmpty() ? "-" : "/" + s.getString(id + ".cmd"),
                            s.getString(id + ".name", "").replace("\n", " | "));
            }
            case "skins" -> Lang.msg(p, "snpc.skins", String.join(", ", packSkins()), String.join(", ", new TreeSet<>(VANILLA)));
            default -> Lang.msg(p, "snpc.help");
        }
    }

    private static String join(String[] args, int from) {
        StringBuilder b = new StringBuilder();
        for (int i = from; i < args.length; i++) b.append(i > from ? " " : "").append(args[i]);
        String s = b.toString().trim();
        return s.startsWith("/") ? s.substring(1) : s;
    }

    private String skin(Player p, String raw) {
        String s = raw.toLowerCase(Locale.ROOT);
        if (packSkins().contains(s) || VANILLA.contains(s)) return s;
        // any player's name: their skin
        if (raw.matches("[A-Za-z0-9_]{3,16}")) return raw;
        Lang.msg(p, "snpc.badskin", String.join(", ", packSkins()), String.join(", ", new TreeSet<>(VANILLA)));
        return null;
    }

    /** Where the player stands, facing their way (rounded to 45 degrees). */
    private void place(Player p, String id) {
        Location l = p.getLocation();
        float yaw = Math.round(l.getYaw() / 45f) * 45f;
        section().set(id + ".at", String.format(Locale.ROOT, "%.1f,%.2f,%.1f,%.0f", l.getBlockX() + 0.5, l.getY(), l.getBlockZ() + 0.5, yaw));
        plugin.saveConfig();
        spawnAll();
    }

    private void save(Player p, String id) {
        plugin.saveConfig();
        spawnAll();
        Lang.msg(p, "snpc.changed", id);
    }

    /** The NPC nearest to the player (within 6 blocks). */
    private String nearest(Player p) {
        String best = null;
        double bd = 36;
        for (Entity e : p.getWorld().getEntities()) {
            String id = ids.get(e.getUniqueId());
            if (id == null) continue;
            double d = e.getLocation().distanceSquared(p.getLocation());
            if (d < bd) { bd = d; best = id; }
        }
        if (best == null) Lang.msg(p, "snpc.nonear");
        return best;
    }
}
