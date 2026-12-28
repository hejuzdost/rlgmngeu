package eu.theredline.core;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.inventory.ItemStack;
import org.bukkit.util.Transformation;
import org.joml.AxisAngle4f;
import org.joml.Vector3f;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/**
 * The statues round the lobby ({@link HubModels}): item displays, so no block of the plaza changes. Those on the
 * ground get barriers inside, so nobody walks through them; which ones is noted in lobby-statues.yml and they are
 * taken away again when a statue moves. The two balloons over the island and the ducks on the lake bob.
 */
public final class HubStatues {
    private static final String TAG = "rl_statue";
    private static final int F = HubPlaza.F;

    /**
     * One statue: the middle of its foot (plaza coordinates), where it looks, its size, half its solid width and depth
     * and its solid height in blocks (0 = nothing solid), how far it bobs.
     */
    record Statue(String id, double x, double y, double z, float yaw, float scale, double w, double d, int h, double bob) {}

    static final List<Statue> ALL = List.of(
            // the square: two in front of the steps to the stages, two behind the spawn, two in the corners at the stalls
            at("hub_knight", -17.5, F + 1, -5.2, 0, 14, 2f, 1, 0.8, 4),
            at("hub_robot", 17.5, F + 1, -5.2, 0, 14, 2f, 1, 0.8, 4),
            at("hub_car", -14.5, F + 1, 23.5, 0, 14, 1.9f, 1.5, 2.7, 2),
            at("hub_rocket", 14.5, F + 1, 23.5, 0, 14, 2.6f, 1.5, 1.5, 5),
            at("hub_gamepad", -19.5, F + 1, 27.5, 0, 16, 1.6f, 1.2, 0.7, 2),
            at("hub_arcade", 19.5, F + 1, 27.5, 0, 16, 1.6f, 0.7, 0.7, 3),
            // treasure beside the Mystery Crate, cups in front of the Hall of Fame
            at("hub_chest", -3.7, F + 1, 45.7, 0, 36, 1f, 0.6, 0.5, 1),
            at("hub_coins", 3.7, F + 1, 45.7, 0, 36, 0.9f, 0.6, 0.5, 1),
            at("hub_trophy", -9.5, F + 1, 57, -7, 45, 1.5f, 0.7, 0.7, 3),
            at("hub_trophy", 9.5, F + 1, 57, 7, 45, 1.5f, 0.7, 0.7, 3),
            // the gardens
            at("hub_comet", -51, F + 1, 4, -44, 14, 2.2f, 1.2, 1.2, 2),
            at("hub_spy", -39.5, F + 1, 8, -44, 16, 1.3f, 0.6, 0.6, 2),
            at("hub_bublina", 37.5, F + 1, 11, 41, 20, 1.6f, 1, 1, 2),
            at("hub_capybara", 42.5, F + 1, 28.8, 36, 25, 1f, 0.5, 0.9, 1),
            // the lake and the sky
            new Statue("hub_duck", 47, F - 0.5, 33, yaw(-9, -3), 1.8f, 0, 0, 0, 0.06),
            new Statue("hub_duckling", 50, F - 0.25, 33.8, yaw(-9, -2), 0.7f, 0, 0, 0, 0.05),
            new Statue("hub_duckling", 52, F - 0.25, 32.6, yaw(-9, -4), 0.7f, 0, 0, 0, 0.05),
            new Statue("party_airballoon", -44, 134, 60, 0, 4f, 0, 0, 0, 0.6),
            new Statue("party_airballoon", 46, 139, 62, 0, 4f, 0, 0, 0, 0.6));

    /** A solid statue looking at (tx, tz). */
    private static Statue at(String id, double x, double y, double z, double tx, double tz, float scale, double w, double d, int h) {
        return new Statue(id, x, y, z, yaw(tx - x, tz - z), scale, w, d, h, 0);
    }

    private static float yaw(double fx, double fz) {
        return (float) Math.toDegrees(Math.atan2(-fx, fz));
    }

    private final RedlineCore plugin;
    private final File file;
    private final ItemDisplay[] shown = new ItemDisplay[ALL.size()];
    private boolean solid, up;

    public HubStatues(RedlineCore plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "lobby-statues.yml");
    }

    public void start() {
        World w = plugin.lobby().world();
        for (Entity e : w.getEntities()) if (e.getScoreboardTags().contains(TAG)) e.remove();
        clear(w);
        if (!Hub.on()) return;
        // the plaza may still be laid on the first start
        Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            if (!Hub.ready(plugin, w)) return;
            if (!solid) {
                solid = true;
                barriers(w);
            }
            for (int i = 0; i < shown.length; i++) if (shown[i] == null || !shown[i].isValid()) shown[i] = show(w, ALL.get(i));
        }, 60L, 200L);
        Bukkit.getScheduler().runTaskTimer(plugin, this::bob, 100L, 50L);
    }

    private static Location spot(World w, Statue s) {
        // item displays draw item models turned 180 degrees and round their middle
        return Hub.loc(w, s.x, s.y + 0.5 * s.scale, s.z, s.yaw + 180f);
    }

    private ItemDisplay show(World w, Statue s) {
        Location at = spot(w, s);
        if (!w.isChunkLoaded(at.getBlockX() >> 4, at.getBlockZ() >> 4)) return null;
        ItemStack it = new ItemStack(Material.PAPER);
        var meta = it.getItemMeta();
        meta.setItemModel(new NamespacedKey("rlgmng", s.id));
        it.setItemMeta(meta);
        return w.spawn(at, ItemDisplay.class, d -> {
            d.setItemStack(it);
            d.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.NONE);
            d.setTransformation(new Transformation(new Vector3f(), new AxisAngle4f(), new Vector3f(s.scale, s.scale, s.scale), new AxisAngle4f()));
            d.setBrightness(new Display.Brightness(0, 15));
            d.setViewRange(s.scale > 3 ? 3f : 1.6f);
            d.setPersistent(false);
            d.addScoreboardTag(TAG);
            if (s.bob > 0) d.setTeleportDuration(50);
        });
    }

    /** Up and down, slowly; the client draws the way between. */
    private void bob() {
        up = !up;
        for (int i = 0; i < shown.length; i++) {
            Statue s = ALL.get(i);
            if (s.bob > 0 && shown[i] != null && shown[i].isValid()) shown[i].teleport(spot(shown[i].getWorld(), s).add(0, up ? s.bob : -s.bob, 0));
        }
    }

    // ---------------------------------------------------------------- solid

    /** The cells inside a statue. */
    static List<int[]> cells(Statue s) {
        List<int[]> l = new ArrayList<>();
        if (s.h == 0) return l;
        double a = Math.toRadians(s.yaw), c = Math.cos(a), n = Math.sin(a);
        int r = (int) Math.ceil(Math.hypot(s.w, s.d)) + 1, bx = (int) Math.floor(s.x), bz = (int) Math.floor(s.z);
        for (int x = bx - r; x <= bx + r; x++) for (int z = bz - r; z <= bz + r; z++) {
            double dx = x + 0.5 - s.x, dz = z + 0.5 - s.z;
            // across it and along the way it looks
            if (Math.abs(dx * c + dz * n) > s.w || Math.abs(-dx * n + dz * c) > s.d) continue;
            for (int y = 0; y < s.h; y++) l.add(new int[]{x, (int) Math.floor(s.y) + y, z});
        }
        return l;
    }

    private void barriers(World w) {
        List<String> put = new ArrayList<>();
        for (Statue s : ALL) for (int[] p : cells(s)) {
            Block b = w.getBlockAt(Hub.HX + p[0], p[1], Hub.HZ + p[2]);
            if (!b.getType().isAir()) continue;
            b.setType(Material.BARRIER, false);
            put.add(b.getX() + " " + b.getY() + " " + b.getZ());
        }
        YamlConfiguration y = new YamlConfiguration();
        y.set("barriers", put);
        try {
            y.save(file);
        } catch (IOException e) {
            plugin.getLogger().warning("Could not save " + file.getName() + ": " + e.getMessage());
        }
    }

    /** Takes away the barriers of the last start. */
    private void clear(World w) {
        if (!file.exists()) return;
        for (String s : YamlConfiguration.loadConfiguration(file).getStringList("barriers")) {
            String[] p = s.split(" ");
            Block b = w.getBlockAt(Integer.parseInt(p[0]), Integer.parseInt(p[1]), Integer.parseInt(p[2]));
            if (b.getType() == Material.BARRIER) b.setType(Material.AIR, false);
        }
    }
}
