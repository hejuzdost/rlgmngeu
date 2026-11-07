package eu.theredline.core;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.Entity;
import org.bukkit.entity.GlowItemFrame;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.MapMeta;
import org.bukkit.map.MapCanvas;
import org.bukkit.map.MapRenderer;
import org.bukkit.map.MapView;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;

/**
 * The big RLGMNG logo on the spawn: the picture (images/logo_board.png, 896x512) is cut into
 * 7x4 maps shown in invisible, fixed glow item frames on the wall north of the fountain.
 * Map ids are kept in config.yml so the same maps are reused after every restart.
 */
public final class LogoBoard {
    private static final int COLS = 7, ROWS = 4;
    private static final String TAG = "rl_logo";
    private final RedlineCore plugin;

    public LogoBoard(RedlineCore plugin) {
        this.plugin = plugin;
    }

    /** Draws its tile once (the picture never changes). */
    private static final class Tile extends MapRenderer {
        private final BufferedImage img;
        private boolean drawn;

        Tile(BufferedImage img) {
            super(false);
            this.img = img;
        }

        @Override
        @SuppressWarnings("deprecation")
        public void render(MapView view, MapCanvas canvas, Player player) {
            if (drawn) return;
            canvas.drawImage(0, 0, img);
            drawn = true;
        }
    }

    public void start() {
        Bukkit.getScheduler().runTaskLater(plugin, this::hang, 80L);
        // the hub's two wooden boards by the gate (spruce faces at x HX+67, y 102-105) get the banners, hung in the air above them (over the NPCs and their names)
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (!Hub.on()) return;
            banner("banner-vip", "images/banner_vip.png", Hub.HZ + 7, true);
            banner("banner-discord", "images/banner_discord.png", Hub.HZ + 25, true);
            // two more at the same height on the other side of the plaza, behind the game NPCs, looking east at the spawn
            banner("banner-premium", "images/banner_premium.png", Hub.HZ + 25, false);
            banner("banner-party", "images/banner_party.png", Hub.HZ + 7, false);
        }, 90L);
    }

    /** A 9 x 3 maps banner (1152 x 384) in glow frames on the face of a hub board, looking west at the plaza. */
    private void banner(String key, String file, int z0, boolean gate) {
        final int cols = 9, rows = 3, top = 109;
        World w = plugin.lobby().world();
        // by the gate (looking west) or behind the game NPCs (looking east); in front of anything built there:
        // a step towards the plaza until every frame has air to hang in
        int x = gate ? Hub.HX + 66 : Hub.HX + 43, step = gate ? -1 : 1;
        for (int tries = 0; tries < 5 && !clear(w, x, top, rows, z0, cols); tries++) x += step;
        BlockFace face = gate ? BlockFace.WEST : BlockFace.EAST;
        BufferedImage img;
        try (InputStream in = plugin.getResource(file)) {
            if (in == null) return;
            img = ImageIO.read(in);
        } catch (Exception e) {
            plugin.getLogger().warning("Banner image missing: " + file);
            return;
        }
        List<Integer> ids = new ArrayList<>(plugin.getConfig().getIntegerList(key + ".maps"));
        boolean changed = false;
        Location centre = new Location(w, x, top - 1, z0 + 4);
        w.addPluginChunkTicket(centre.getBlockX() >> 4, centre.getBlockZ() >> 4, plugin);
        for (Entity e : w.getNearbyEntities(centre, 3, 3, 6)) if (e.getScoreboardTags().contains(TAG + "_" + key)) e.remove();
        for (int i = 0; i < cols * rows; i++) {
            MapView v = i < ids.size() ? Bukkit.getMap(ids.get(i)) : null;
            if (v == null) {
                v = Bukkit.createMap(w);
                if (i < ids.size()) ids.set(i, v.getId());
                else ids.add(v.getId());
                changed = true;
            }
            for (MapRenderer r : new ArrayList<>(v.getRenderers())) v.removeRenderer(r);
            v.setTrackingPosition(false);
            v.setUnlimitedTracking(false);
            v.setScale(MapView.Scale.CLOSEST);
            int col = i % cols, row = i / cols;
            v.addRenderer(new Tile(img.getSubimage(col * 128, row * 128, 128, 128)));
            ItemStack map = new ItemStack(Material.FILLED_MAP);
            MapMeta meta = (MapMeta) map.getItemMeta();
            meta.setMapView(v);
            map.setItemMeta(meta);
            // seen from the plaza its left edge is north by the gate (column 0 at the smallest z) and south on the other side
            int z = gate ? z0 + col : z0 + cols - 1 - col;
            w.spawn(new Location(w, x, top - row, z), GlowItemFrame.class, f -> {
                f.setFacingDirection(face, true);
                f.setItem(map, false);
                f.setVisible(false);
                f.setFixed(true);
                f.setInvulnerable(true);
                f.setPersistent(false);
                f.addScoreboardTag(TAG + "_" + key);
            });
        }
        if (changed) {
            plugin.getConfig().set(key + ".maps", ids);
            plugin.saveConfig();
        }
    }

    private static boolean clear(World w, int x, int top, int rows, int z0, int cols) {
        for (int row = 0; row < rows; row++)
            for (int col = 0; col < cols; col++)
                if (w.getBlockAt(x, top - row, z0 + col).getType().isSolid()) return false;
        return true;
    }

    private void hang() {
        World w = plugin.lobby().world();
        BufferedImage img;
        try (InputStream in = plugin.getResource("images/logo_board.png")) {
            if (in == null) return;
            img = ImageIO.read(in);
        } catch (Exception e) {
            plugin.getLogger().warning("Logo board image missing: " + e.getMessage());
            return;
        }
        List<Integer> ids = new ArrayList<>(plugin.getConfig().getIntegerList("logo-board.maps"));
        boolean changed = false;
        List<MapView> views = new ArrayList<>();
        for (int i = 0; i < COLS * ROWS; i++) {
            MapView v = i < ids.size() ? Bukkit.getMap(ids.get(i)) : null;
            if (v == null) {
                v = Bukkit.createMap(w);
                if (i < ids.size()) ids.set(i, v.getId());
                else ids.add(v.getId());
                changed = true;
            }
            for (MapRenderer r : new ArrayList<>(v.getRenderers())) v.removeRenderer(r);
            v.setTrackingPosition(false);
            v.setUnlimitedTracking(false);
            v.setScale(MapView.Scale.CLOSEST);
            int col = i % COLS, row = i / COLS;
            v.addRenderer(new Tile(img.getSubimage(col * 128, row * 128, 128, 128)));
            views.add(v);
        }
        if (changed) {
            plugin.getConfig().set("logo-board.maps", ids);
            plugin.saveConfig();
        }
        boolean hub = Hub.on();
        int z = LobbyBuilder.BOARD_Z;
        Location centre = hub ? new Location(w, Hub.BANNER_X, Hub.BANNER_Y_TOP - 1, Hub.BANNER_Z0 + 3) : new Location(w, 0, LobbyBuilder.BOARD_Y0 + 2, z);
        w.addPluginChunkTicket(centre.getBlockX() >> 4, centre.getBlockZ() >> 4, plugin);
        w.addPluginChunkTicket((centre.getBlockX() + 8) >> 4, (centre.getBlockZ() + 8) >> 4, plugin);
        w.addPluginChunkTicket((centre.getBlockX() - 8) >> 4, (centre.getBlockZ() - 8) >> 4, plugin);
        for (Entity e : w.getNearbyEntities(centre, 8, 4, 8))
            if (e.getScoreboardTags().contains(TAG)) e.remove();
        for (int i = 0; i < views.size(); i++) {
            int col = i % COLS, row = i / COLS;
            ItemStack map = new ItemStack(Material.FILLED_MAP);
            MapMeta meta = (MapMeta) map.getItemMeta();
            meta.setMapView(views.get(i));
            map.setItemMeta(meta);
            // the hub banner faces west (columns run north to south), the island board faces south
            Location at = hub ? new Location(w, Hub.BANNER_X, Hub.BANNER_Y_TOP - row, Hub.BANNER_Z0 + col)
                    : new Location(w, LobbyBuilder.BOARD_X0 + col, LobbyBuilder.BOARD_Y0 + ROWS - 1 - row, z);
            w.spawn(at, GlowItemFrame.class, f -> {
                f.setFacingDirection(hub ? BlockFace.WEST : BlockFace.SOUTH, true);
                f.setItem(map, false);
                f.setVisible(false);
                f.setFixed(true);
                f.setInvulnerable(true);
                f.setPersistent(false);
                f.addScoreboardTag(TAG);
            });
        }
    }
}
