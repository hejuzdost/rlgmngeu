package eu.theredline.core;

import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.event.entity.EntityTargetEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.SkullMeta;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Staff on duty in survival (/duty): invisible to players, flying in creative or spectator,
 * with tools to jump between players. Right-clicking a player opens the punishment menu.
 * Their own survival state is kept aside and restored exactly when they go off duty,
 * and nothing can be taken out of duty mode (no drops, pickups, building or chest edits).
 */
public final class Duty implements Listener {
    private record Saved(ItemStack[] contents, GameMode mode, Location location, boolean flight) {}

    private final RedlineCore plugin;
    private final Map<UUID, Saved> onDuty = new HashMap<>();
    /** /vanish: seen by nobody at all, not even other staff (only for this session). */
    private final java.util.Set<UUID> vanished = new java.util.HashSet<>();

    public Duty(RedlineCore plugin) {
        this.plugin = plugin;
    }

    public boolean isOnDuty(Player p) {
        return onDuty.containsKey(p.getUniqueId());
    }

    /** Hidden from {@code viewer}? Staff on duty are seen by other staff; vanished staff by nobody. */
    public boolean hiddenFrom(Player target, Player viewer) {
        if (target != viewer && vanished.contains(target.getUniqueId())) return true;
        return isOnDuty(target) && Rank.level(viewer) < Rank.STAFF;
    }

    public boolean isVanished(Player p) {
        return vanished.contains(p.getUniqueId());
    }

    /** Left out of player lists and counts (on duty or vanished). */
    public boolean invisible(Player p) {
        return isOnDuty(p) || isVanished(p);
    }

    /** /vanish and the dye in staff mode: switching it on only works in staff mode, off works anywhere. */
    public void toggleVanish(Player p) {
        if (Rank.level(p) < Rank.STAFF) {
            Lang.msg(p, "cmd.noperm");
            return;
        }
        if (!isVanished(p) && !isOnDuty(p)) {
            Lang.msg(p, "vanish.duty");
            return;
        }
        setVanished(p, !isVanished(p));
    }

    /** Without the staff mode check: following a player (Watch) hides them on its own. */
    public void setVanished(Player p, boolean on) {
        if (on == isVanished(p)) return;
        if (on) vanished.add(p.getUniqueId());
        else vanished.remove(p.getUniqueId());
        plugin.gameLobby().refreshVisibility();
        Lang.msg(p, on ? "vanish.on" : "vanish.off");
        p.playSound(p.getLocation(), on ? org.bukkit.Sound.ENTITY_ENDERMAN_TELEPORT : org.bukkit.Sound.ENTITY_ITEM_PICKUP, 0.7f, on ? 0.6f : 1.2f);
        plugin.punishments().staff(on ? "vanish.staff.on" : "vanish.staff.off", l -> new Object[]{p.getName()});
        if (isOnDuty(p)) tools(p);
    }

    public void command(Player p, String[] args) {
        if (Rank.level(p) < Rank.STAFF) {
            Lang.msg(p, "cmd.noperm");
            return;
        }
        if (args.length > 0 && args[0].equalsIgnoreCase("spec")) {
            if (!isOnDuty(p)) Lang.msg(p, "duty.notonduty");
            else toggleSpectator(p);
            return;
        }
        if (isOnDuty(p)) end(p, true);
        else start(p);
    }

    private void start(Player p) {
        if (plugin.devMode().isActive(p)) {
            Lang.msg(p, "dev.noduty");
            return;
        }
        // not in the middle of a game or waiting for one: staff mode is for watching, not for playing with an edge
        if (plugin.busy(p) || plugin.inAnyQueue(p)) {
            Lang.msg(p, "duty.ingame");
            return;
        }
        onDuty.put(p.getUniqueId(), new Saved(p.getInventory().getContents().clone(), p.getGameMode(), p.getLocation(), p.getAllowFlight()));
        p.getInventory().clear();
        p.setGameMode(GameMode.CREATIVE);
        p.setAllowFlight(true);
        p.setFlying(true);
        tools(p);
        plugin.gameLobby().refreshVisibility();
        Lang.msg(p, "duty.on");
        String where = plugin.gameLobby().serverName(p);
        plugin.punishments().staff("duty.staff.on", l -> new Object[]{p.getName(), where});
    }

    /** Back to exactly where and how they were. */
    public void end(Player p, boolean message) {
        Saved s = onDuty.remove(p.getUniqueId());
        if (s == null) return;
        // vanish belongs to staff mode and goes with it
        if (isVanished(p)) setVanished(p, false);
        p.getInventory().clear();
        p.getInventory().setContents(s.contents());
        p.setGameMode(s.mode());
        p.setAllowFlight(s.flight());
        p.setFlying(false);
        if (message && s.location().getWorld().equals(p.getWorld())) p.teleport(s.location());
        plugin.gameLobby().refreshVisibility();
        if (message) {
            Lang.msg(p, "duty.off");
            plugin.punishments().staff("duty.staff.off", l -> new Object[]{p.getName()});
        }
    }

    private void tools(Player p) {
        p.getInventory().setItem(0, Items.tag(Items.make(Material.COMPASS, Lang.t(p, "duty.item.players"), Lang.lines(p, "duty.item.players.lore")), "duty_players"));
        p.getInventory().setItem(1, Items.tag(Items.make(Material.ENDER_EYE, Lang.t(p, "duty.item.random")), "duty_random"));
        p.getInventory().setItem(2, Items.tag(Items.make(isVanished(p) ? Material.LIME_DYE : Material.GRAY_DYE,
                Lang.t(p, isVanished(p) ? "duty.item.vanish.on" : "duty.item.vanish.off"), Lang.lines(p, "duty.item.vanish.lore")), "duty_vanish"));
        p.getInventory().setItem(3, Items.tag(Items.glow(Items.make(Material.NETHER_STAR, Lang.t(p, "duty.item.go"), Lang.lines(p, "duty.item.go.lore"))), "duty_go"));
        p.getInventory().setItem(4, Items.tag(Items.make(Material.BLAZE_ROD, Lang.t(p, "duty.item.inspect"), Lang.lines(p, "duty.item.inspect.lore")), "duty_inspect"));
        p.getInventory().setItem(7, Items.tag(Items.make(Material.ENDER_PEARL, Lang.t(p, "duty.item.spec"), Lang.lines(p, "duty.item.spec.lore")), "duty_spec"));
        p.getInventory().setItem(8, Items.tag(Items.make(Material.RED_DYE, Lang.t(p, "duty.item.off")), "duty_off"));
    }

    private void toggleSpectator(Player p) {
        if (p.getGameMode() == GameMode.SPECTATOR) {
            p.setGameMode(GameMode.CREATIVE);
            p.setFlying(true);
            Lang.msg(p, "duty.creative");
        } else {
            p.setGameMode(GameMode.SPECTATOR);
            Lang.msg(p, "duty.spectator");
        }
    }

    private org.bukkit.World viewerWorld;

    /** Players in the same world as the staff member (staff mode stays inside one world). */
    private List<Player> survivors(Player staff) {
        viewerWorld = staff.getWorld();
        return survivors();
    }

    private List<Player> survivors() {
        List<Player> list = new ArrayList<>();
        for (Player o : Bukkit.getOnlinePlayers()) if (o.getWorld().equals(viewerWorld) && !isOnDuty(o)) list.add(o);
        list.sort(Comparator.comparing(Player::getName, String.CASE_INSENSITIVE_ORDER));
        return list;
    }

    private void playerList(Player p) {
        List<Player> list = survivors(p);
        Menu m = Menu.paint(p, PackArt.Theme.ADMIN, 6, Lang.t(p, "duty.list.title", list.size()));
        for (int i = 0; i < list.size() && i < 54; i++) {
            Player t = list.get(i);
            Location l = t.getLocation();
            ItemStack head = Items.make(Material.PLAYER_HEAD, "<white>" + t.getName(), Lang.lines(p, "duty.list.lore",
                    l.getWorld().getName(), l.getBlockX(), l.getBlockY(), l.getBlockZ(), (int) t.getHealth(), t.getPing()));
            SkullMeta sm = (SkullMeta) head.getItemMeta();
            Heads.owner(sm, t);
            head.setItemMeta(sm);
            m.set(i, head, e -> {
                if (!t.isOnline()) return;
                p.closeInventory();
                if (e.getClick().isRightClick()) plugin.admin().player(p, t);
                else p.teleport(t);
            });
        }
        p.openInventory(m.getInventory());
    }

    // ---------------------------------------------------------------- where to look (the whole server)

    /**
     * Any player on the server, any running minigame, any island with someone on it. Going there is done by
     * following (/sledovat): unseen in spectator mode, across worlds, and back to the lobby after, so no survival or
     * island inventory is ever touched by the staff tools.
     */
    private void goMenu(Player p) {
        Menu m = Menu.paint(p, PackArt.Theme.ADMIN, 3, Lang.t(p, "duty.go.title"));
        m.set(11, Items.make(Material.PLAYER_HEAD, Lang.t(p, "duty.go.players"), Lang.lines(p, "duty.go.players.lore", Bukkit.getOnlinePlayers().size())), e -> allPlayers(p));
        m.set(13, Items.make(Material.DIAMOND_SWORD, Lang.t(p, "duty.go.games"), Lang.lines(p, "duty.go.games.lore", Spectate.allRounds().size())), e -> games(p));
        m.set(15, Items.make(Material.GRASS_BLOCK, Lang.t(p, "duty.go.islands"), Lang.lines(p, "duty.go.islands.lore", plugin.skyblock().onlineIslands().size())), e -> islands(p));
        m.fill(Material.GRAY_STAINED_GLASS_PANE);
        p.openInventory(m.getInventory());
    }

    /** Follows a player: staff mode is put away first (following starts from the lobby). */
    private void follow(Player p, Player t, boolean round) {
        p.closeInventory();
        if (t == null || !t.isOnline() || t.equals(p)) return;
        if (!plugin.lobby().isLobby(p.getWorld())) {
            Lang.msg(p, "duty.go.lobby");
            return;
        }
        end(p, false);
        plugin.watch().begin(p, t, round);
    }

    private void allPlayers(Player p) {
        List<Player> list = new ArrayList<>();
        for (Player o : Bukkit.getOnlinePlayers()) if (!o.equals(p) && !isOnDuty(o)) list.add(o);
        list.sort(Comparator.comparing(Player::getName, String.CASE_INSENSITIVE_ORDER));
        Menu m = Menu.paint(p, PackArt.Theme.ADMIN, 6, Lang.t(p, "duty.go.players.title", list.size()));
        for (int i = 0; i < list.size() && i < 45; i++) {
            Player t = list.get(i);
            ItemStack head = Items.make(Material.PLAYER_HEAD, "<white>" + t.getName(), Lang.lines(p, "duty.go.player.lore", plugin.gameLobby().serverName(t), t.getWorld().getName()));
            SkullMeta sm = (SkullMeta) head.getItemMeta();
            Heads.owner(sm, t);
            head.setItemMeta(sm);
            m.set(i, head, e -> follow(p, t, false));
        }
        m.set(49, Items.make(Material.ARROW, Lang.t(p, "word.back")), e -> goMenu(p));
        p.openInventory(m.getInventory());
    }

    private void games(Player p) {
        List<Object[]> rounds = Spectate.allRounds();
        Menu m = Menu.paint(p, PackArt.Theme.ADMIN, 4, Lang.t(p, "duty.go.games"));
        if (rounds.isEmpty()) m.set(13, Menu.none(Lang.t(p, "duty.go.none")));
        for (int i = 0; i < rounds.size() && i < 27; i++) {
            Object[] r = rounds.get(i);
            Player t = (Player) r[2];
            int playing = (int) t.getWorld().getPlayers().stream().filter(o -> o.getGameMode() != GameMode.SPECTATOR).count();
            m.set(i, Items.make((Material) r[1], (String) r[0], Lang.lines(p, "duty.go.game.lore", t.getWorld().getName(), playing)), e -> follow(p, t, !plugin.duels().fighting(t)));
        }
        m.set(31, Items.make(Material.ARROW, Lang.t(p, "word.back")), e -> goMenu(p));
        p.openInventory(m.getInventory());
    }

    private void islands(Player p) {
        var list = new ArrayList<>(plugin.skyblock().onlineIslands().entrySet());
        Menu m = Menu.paint(p, PackArt.Theme.ADMIN, 6, Lang.t(p, "duty.go.islands"));
        if (list.isEmpty()) m.set(22, Menu.none(Lang.t(p, "duty.go.none")));
        for (int i = 0; i < list.size() && i < 45; i++) {
            var en = list.get(i);
            Player t = en.getValue();
            m.set(i, Items.make(Material.GRASS_BLOCK, "<green><bold>" + en.getKey(), Lang.lines(p, "duty.go.island.lore", t.getName())), e -> follow(p, t, false));
        }
        m.set(49, Items.make(Material.ARROW, Lang.t(p, "word.back")), e -> goMenu(p));
        p.openInventory(m.getInventory());
    }

    // ---------------------------------------------------------------- tools & safety

    @EventHandler(priority = EventPriority.HIGH)
    public void onUse(PlayerInteractEvent e) {
        Player p = e.getPlayer();
        if (!isOnDuty(p) || !e.getAction().isRightClick()) return;
        String tag = Items.tag(e.getItem());
        if (tag == null) return; // empty hand: chests can be opened to look inside
        e.setCancelled(true);
        switch (tag) {
            case "duty_players" -> playerList(p);
            case "duty_go" -> goMenu(p);
            case "duty_random" -> {
                List<Player> list = survivors(p);
                if (list.isEmpty()) Lang.msg(p, "duty.nobody");
                else {
                    Player t = list.get((int) (Math.random() * list.size()));
                    p.teleport(t);
                    Lang.msg(p, "duty.tp", t.getName());
                }
            }
            case "duty_spec" -> toggleSpectator(p);
            case "duty_vanish" -> toggleVanish(p);
            case "duty_off" -> end(p, true);
            default -> {}
        }
    }

    /** Right-click a player: punishment menu. With the blaze rod: look into their inventory. */
    @EventHandler(priority = EventPriority.LOWEST)
    public void onClickPlayer(PlayerInteractEntityEvent e) {
        Player p = e.getPlayer();
        if (!isOnDuty(p)) return;
        e.setCancelled(true);
        if (e.getHand() != org.bukkit.inventory.EquipmentSlot.HAND || !(e.getRightClicked() instanceof Player t)) return;
        if ("duty_inspect".equals(Items.tag(p.getInventory().getItemInMainHand()))) p.openInventory(t.getInventory());
        else plugin.admin().player(p, t);
    }

    /** A left click (a hit) on a player in staff mode opens the same menu: nobody gets hurt by staff. */
    @EventHandler(priority = EventPriority.LOWEST)
    public void onAttackPlayer(io.papermc.paper.event.player.PrePlayerAttackEntityEvent e) {
        Player p = e.getPlayer();
        if (!isOnDuty(p)) return;
        e.setCancelled(true);
        if (e.getAttacked() instanceof Player t && !t.equals(p)) plugin.admin().player(p, t);
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onBreak(BlockBreakEvent e) {
        if (isOnDuty(e.getPlayer())) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onPlace(BlockPlaceEvent e) {
        if (isOnDuty(e.getPlayer())) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onDrop(PlayerDropItemEvent e) {
        if (isOnDuty(e.getPlayer())) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onPickup(EntityPickupItemEvent e) {
        if (e.getEntity() instanceof Player p && isOnDuty(p)) e.setCancelled(true);
    }

    /** Chests and other players' inventories can be looked at, not changed. */
    @EventHandler(priority = EventPriority.LOWEST)
    public void onClick(InventoryClickEvent e) {
        if (!(e.getWhoClicked() instanceof Player p) || !isOnDuty(p)) return;
        if (e.getView().getTopInventory().getHolder() instanceof Menu) return;
        e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onHit(org.bukkit.event.entity.EntityDamageByEntityEvent e) {
        if (e.getDamager() instanceof Player p && isOnDuty(p)) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onArmorStand(org.bukkit.event.player.PlayerArmorStandManipulateEvent e) {
        if (isOnDuty(e.getPlayer())) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onDrag(org.bukkit.event.inventory.InventoryDragEvent e) {
        if (e.getWhoClicked() instanceof Player p && isOnDuty(p) && !(e.getView().getTopInventory().getHolder() instanceof Menu)) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onDamage(EntityDamageEvent e) {
        if (e.getEntity() instanceof Player p && isOnDuty(p)) e.setCancelled(true);
    }

    @EventHandler
    public void onTarget(EntityTargetEvent e) {
        if (e.getTarget() instanceof Player p && isOnDuty(p)) e.setCancelled(true);
    }

    /** Staff mode stays in one world: going to another one ends it first (before that world's inventory is saved). */
    @EventHandler(priority = EventPriority.LOWEST)
    public void onWorldTeleport(org.bukkit.event.player.PlayerTeleportEvent e) {
        Player p = e.getPlayer();
        if (isOnDuty(p) && e.getTo().getWorld() != null && !e.getFrom().getWorld().equals(e.getTo().getWorld())) {
            end(p, false);
            Lang.msg(p, "duty.off");
        }
    }

    /** Must run before survival saves the inventory on quit. */
    @EventHandler(priority = EventPriority.LOWEST)
    public void onQuit(PlayerQuitEvent e) {
        // a vanished player leaves without a trace
        if (vanished.remove(e.getPlayer().getUniqueId())) e.quitMessage(null);
        end(e.getPlayer(), false);
    }

    public void endAll() {
        for (Player p : Bukkit.getOnlinePlayers()) end(p, false);
    }
}
