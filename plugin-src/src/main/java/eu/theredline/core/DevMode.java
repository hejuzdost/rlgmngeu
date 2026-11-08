package eu.theredline.core;

import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.ItemStack;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/**
 * /devmode (founder only): creative mode that can build and break anywhere and jump between all
 * worlds. Your own inventory, game mode and position are put aside and come back exactly when you
 * leave dev mode (you're taken back to where you started, so no world gets a creative inventory).
 */
public final class DevMode implements Listener {
    private record Saved(ItemStack[] contents, ItemStack[] armor, GameMode mode, Location location, boolean flight) {}

    private final RedlineCore plugin;
    private final Map<UUID, Saved> active = new HashMap<>();

    public DevMode(RedlineCore plugin) {
        this.plugin = plugin;
        // dev mode is for building, not for playing: joining a game's queue ends it before the round starts
        Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            for (UUID u : new java.util.ArrayList<>(active.keySet())) {
                Player p = Bukkit.getPlayer(u);
                if (p == null) continue;
                if (plugin.busy(p)) leaveInGame(p);
                else if (plugin.inAnyQueue(p)) {
                    end(p);
                    Lang.msg(p, "dev.off.game");
                }
            }
        }, 10L, 10L);
    }

    /** Already in a round (it started at once): the game has set the player up, so dev mode just lets go. */
    private void leaveInGame(Player p) {
        active.remove(p.getUniqueId());
        p.setInvulnerable(false);
        Lang.msg(p, "dev.off.game");
    }

    public boolean isActive(Player p) {
        return active.containsKey(p.getUniqueId());
    }

    public void command(Player p) {
        if (!Rank.of(p).top()) {
            Lang.msg(p, "cmd.noperm");
            return;
        }
        if (isActive(p)) end(p);
        else start(p);
    }

    private void start(Player p) {
        if (plugin.busy(p) || plugin.inAnyQueue(p)) {
            Lang.msg(p, "dev.nogame");
            return;
        }
        if (plugin.duty().isOnDuty(p)) plugin.duty().end(p, false);
        active.put(p.getUniqueId(), new Saved(p.getInventory().getContents().clone(), p.getInventory().getArmorContents().clone(),
                p.getGameMode(), p.getLocation(), p.getAllowFlight()));
        p.getInventory().clear();
        p.setGameMode(GameMode.CREATIVE);
        p.setAllowFlight(true);
        p.getInventory().setItem(7, Items.tag(Items.make(Material.RECOVERY_COMPASS, Lang.t(p, "dev.item.worlds")), "dev_worlds"));
        p.getInventory().setItem(8, Items.tag(Items.make(Material.BARRIER, Lang.t(p, "dev.item.off")), "dev_off"));
        Lang.msg(p, "dev.on");
        plugin.punishments().staff("dev.staff.on", l -> new Object[]{p.getName()});
    }

    /** Back where you started, then your own things and game mode. */
    public void end(Player p) {
        Saved s = active.get(p.getUniqueId());
        if (s == null) return;
        // still flagged while we travel back, so survival/skyblock don't save the creative inventory
        if (s.location().getWorld() != null) p.teleport(s.location());
        active.remove(p.getUniqueId());
        p.getInventory().clear();
        p.getInventory().setContents(s.contents());
        p.getInventory().setArmorContents(s.armor());
        p.setGameMode(s.mode());
        p.setAllowFlight(s.flight());
        p.setFlying(false);
        // nothing of dev mode stays: no invulnerability, no fall to take
        p.setInvulnerable(false);
        p.setFallDistance(0);
        p.setFireTicks(0);
        // seen by everyone again: no invisibility left behind, and the lobby works out again who sees whom
        CosmeticManager.clearMorphInvisibility(p);
        Bukkit.getScheduler().runTask(plugin, () -> plugin.gameLobby().refreshVisibility());
        Lang.msg(p, "dev.off");
    }

    public void endAll() {
        for (Player p : Bukkit.getOnlinePlayers()) end(p);
    }

    /** Every world and its most useful spot. */
    public void worlds(Player p) {
        Map<String, Object[]> spots = new LinkedHashMap<>();
        spots.put("Lobby", new Object[]{Material.LODESTONE, plugin.lobby().spawn()});
        spots.put("Game lobby", new Object[]{Material.CLOCK, plugin.gameLobby().spawn()});
        spots.put("Survival spawn", new Object[]{Material.GRASS_BLOCK, plugin.survival().spawn()});
        spots.put("Bublina spawn", new Object[]{Material.AMETHYST_BLOCK, plugin.survival().bubbleSpawn()});
        for (String n : new String[]{Survival.WORLD, Survival.NETHER, Survival.END, Survival.B_WORLD, Survival.B_NETHER, Survival.B_END}) {
            World w = Bukkit.getWorld(n);
            if (w != null) spots.put(n, new Object[]{n.endsWith("nether") ? Material.NETHERRACK : n.endsWith("end") ? Material.END_STONE : Material.OAK_SAPLING, w.getSpawnLocation()});
        }
        spots.put("Casino", new Object[]{Material.GOLD_INGOT, plugin.casino().spawn()});
        spots.put("PvP arena", new Object[]{Material.DIAMOND_SWORD, plugin.duels().stands()});
        spots.put("Block Party", new Object[]{Material.MUSIC_DISC_CAT, plugin.blockParty().first().balcony()});
        for (String n : new String[]{Parkour.WORLD, Tycoon.WORLD, Skyblock.WORLD, "ttt_cloudtown", "ttt_excavation", "ttt_sakura", "ttt_dino", "bridge_arena", "bridge_forest", "bridge_city", "bw_sakura", "bw_frost", "bw_desert", eu.theredline.core.bb.BbMap.WORLD}) {
            World w = Bukkit.getWorld(n);
            if (w != null) spots.put(n, new Object[]{Material.COMPASS, w.getSpawnLocation()});
        }
        Menu m = Menu.themed(PackArt.Theme.ADMIN, 3, Lang.t(p, "dev.worlds.title"));
        int slot = 0;
        for (var e : spots.entrySet()) {
            Location to = (Location) e.getValue()[1];
            if (to == null || to.getWorld() == null) continue;
            m.set(slot++, Items.make((Material) e.getValue()[0], "<white><bold>" + e.getKey(), Lang.lines(p, "dev.worlds.lore", to.getWorld().getName())), ev -> {
                p.closeInventory();
                p.teleport(to);
            });
        }
        p.openInventory(m.getInventory());
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onUse(PlayerInteractEvent e) {
        if (!isActive(e.getPlayer()) || !e.getAction().isRightClick()) return;
        String tag = Items.tag(e.getItem());
        if (tag == null) return;
        e.setCancelled(true);
        if (tag.equals("dev_worlds")) worlds(e.getPlayer());
        else if (tag.equals("dev_off")) end(e.getPlayer());
    }

    /** Leaving while in dev mode: back home first, so the next join finds the right inventory. */
    @EventHandler(priority = EventPriority.LOWEST)
    public void onQuit(PlayerQuitEvent e) {
        end(e.getPlayer());
    }
}
