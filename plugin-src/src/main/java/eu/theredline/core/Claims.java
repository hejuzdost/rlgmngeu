package eu.theredline.core;

import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.OfflinePlayer;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.Container;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Monster;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockBurnEvent;
import org.bukkit.event.block.BlockExplodeEvent;
import org.bukkit.event.block.BlockFromToEvent;
import org.bukkit.event.block.BlockIgniteEvent;
import org.bukkit.event.block.BlockPistonExtendEvent;
import org.bukkit.event.block.BlockPistonRetractEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityChangeBlockEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.hanging.HangingBreakByEntityEvent;
import org.bukkit.event.player.PlayerArmorStandManipulateEvent;
import org.bukkit.event.player.PlayerBucketEmptyEvent;
import org.bukkit.event.player.PlayerBucketFillEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.SkullMeta;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Survival land claims ("rezidence"). A claim is a rectangle from bedrock to sky.
 * Outsiders can't build, break, open containers, use switches or hurt animals inside it.
 */
public final class Claims implements Listener {
    private static final String WAND_TAG = "claim_wand";
    private static final long WAND_COOLDOWN_MS = 10 * 60_000;
    private final org.bukkit.NamespacedKey wandKey = new org.bukkit.NamespacedKey("rlgmng", "claim_wand_next");
    public static final class Claim {
        UUID id;
        UUID owner;
        String ownerName;
        String name;
        String world;
        int x1, z1, x2, z2;
        double hx, hy, hz;
        final Set<UUID> trusted = new LinkedHashSet<>();
        boolean pvp;
        boolean publicDoors;

        boolean contains(Location l) {
            return l.getWorld().getName().equals(world) && l.getBlockX() >= x1 && l.getBlockX() <= x2 && l.getBlockZ() >= z1 && l.getBlockZ() <= z2;
        }

        boolean overlaps(String w, int ax1, int az1, int ax2, int az2) {
            return world.equals(w) && ax1 <= x2 && ax2 >= x1 && az1 <= z2 && az2 >= z1;
        }

        int area() {
            return (x2 - x1 + 1) * (z2 - z1 + 1);
        }

        boolean allowed(Player p) {
            return p.getUniqueId().equals(owner) || trusted.contains(p.getUniqueId())
                    || (p.getGameMode() == GameMode.CREATIVE && Rank.level(p) >= Rank.ADMINISTRATOR);
        }

        public String name() {
            return name;
        }

        public String ownerName() {
            return ownerName;
        }
    }

    public static final int BASE_BLOCKS = 2500, MAX_CLAIMS = 5, MIN_SIDE = 5, QUICK = 21, BUY_BLOCKS = 1000, BUY_PRICE = 200;
    private final RedlineCore plugin;
    private final File file;
    private final List<Claim> claims = new ArrayList<>();
    private final Map<UUID, Location[]> selection = new HashMap<>();
    private final Map<UUID, UUID> lastClaim = new HashMap<>();

    public Claims(RedlineCore plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "survival/claims.yml");
    }

    // ---------------------------------------------------------------- storage

    public void load() {
        YamlConfiguration y = YamlConfiguration.loadConfiguration(file);
        for (String k : y.getKeys(false)) {
            ConfigurationSection s = y.getConfigurationSection(k);
            if (s == null) continue;
            Claim c = new Claim();
            c.id = UUID.fromString(k);
            c.owner = UUID.fromString(s.getString("owner"));
            c.ownerName = s.getString("owner-name", "?");
            c.name = s.getString("name", "Home");
            c.world = s.getString("world");
            c.x1 = s.getInt("x1");
            c.z1 = s.getInt("z1");
            c.x2 = s.getInt("x2");
            c.z2 = s.getInt("z2");
            c.hx = s.getDouble("home.x");
            c.hy = s.getDouble("home.y");
            c.hz = s.getDouble("home.z");
            for (String t : s.getStringList("trusted")) c.trusted.add(UUID.fromString(t));
            c.pvp = s.getBoolean("pvp");
            c.publicDoors = s.getBoolean("public-doors");
            claims.add(c);
        }
    }

    /** A player's UUID changed: keep their claims and trust. */
    public void migrate(UUID from, UUID to) {
        boolean changed = false;
        for (Claim c : claims) {
            if (c.owner.equals(from)) {
                c.owner = to;
                changed = true;
            }
            if (c.trusted.remove(from)) {
                c.trusted.add(to);
                changed = true;
            }
        }
        if (changed) save();
    }

    public void save() {
        YamlConfiguration y = new YamlConfiguration();
        for (Claim c : claims) {
            String k = c.id.toString();
            y.set(k + ".owner", c.owner.toString());
            y.set(k + ".owner-name", c.ownerName);
            y.set(k + ".name", c.name);
            y.set(k + ".world", c.world);
            y.set(k + ".x1", c.x1);
            y.set(k + ".z1", c.z1);
            y.set(k + ".x2", c.x2);
            y.set(k + ".z2", c.z2);
            y.set(k + ".home.x", c.hx);
            y.set(k + ".home.y", c.hy);
            y.set(k + ".home.z", c.hz);
            y.set(k + ".trusted", c.trusted.stream().map(UUID::toString).toList());
            y.set(k + ".pvp", c.pvp);
            y.set(k + ".public-doors", c.publicDoors);
        }
        try {
            file.getParentFile().mkdirs();
            y.save(file);
        } catch (IOException e) {
            plugin.getLogger().severe("Could not save claims.yml: " + e.getMessage());
        }
    }

    // ---------------------------------------------------------------- queries

    public Claim at(Location l) {
        for (Claim c : claims) if (c.contains(l)) return c;
        return null;
    }

    public List<Claim> of(UUID owner) {
        return claims.stream().filter(c -> c.owner.equals(owner)).toList();
    }

    /** Removes every claim in the worlds whose name starts with this (a reset world). */
    public int removeInWorlds(String prefix) {
        int before = claims.size();
        claims.removeIf(c -> c.world != null && c.world.startsWith(prefix));
        int gone = before - claims.size();
        if (gone > 0) save();
        return gone;
    }

    public int used(UUID owner) {
        return of(owner).stream().mapToInt(Claim::area).sum();
    }

    /** The player's claims in the survival they are in now: each survival has its own land and its own budget. */
    private List<Claim> here(Player p) {
        return of(p.getUniqueId()).stream().filter(c -> plugin.survival().sameRealm(p.getWorld(), Bukkit.getWorld(c.world))).toList();
    }

    private int usedHere(Player p) {
        return here(p).stream().mapToInt(Claim::area).sum();
    }

    public int budget(Player p) {
        int vip = switch (Rank.of(p)) {
            case VIP -> 2500;
            case VIP_PLUS -> 5000;
            default -> Rank.of(p).level >= Rank.STAFF ? 10000 : 0;
        };
        return BASE_BLOCKS + vip + plugin.data(p).claimBonus;
    }

    /** True if {@code p} may change things at {@code l}. */
    public boolean canBuild(Player p, Location l) {
        Claim c = at(l);
        return c == null || c.allowed(p);
    }

    // ---------------------------------------------------------------- create / delete

    private boolean create(Player p, String name, int x1, int z1, int x2, int z2) {
        if (!plugin.survival().isSurvival(p.getWorld()) || plugin.sspawn().is(p.getWorld()) || plugin.bubbleSpawn().is(p.getWorld())) {
            Lang.msg(p, "claim.onlysurvival");
            return false;
        }
        int ax1 = Math.min(x1, x2), ax2 = Math.max(x1, x2), az1 = Math.min(z1, z2), az2 = Math.max(z1, z2);
        if (ax2 - ax1 + 1 < MIN_SIDE || az2 - az1 + 1 < MIN_SIDE) {
            Lang.msg(p, "claim.toosmall", MIN_SIDE);
            return false;
        }
        if (here(p).size() >= MAX_CLAIMS) {
            Lang.msg(p, "claim.toomany", MAX_CLAIMS);
            return false;
        }
        int area = (ax2 - ax1 + 1) * (az2 - az1 + 1);
        int left = budget(p) - usedHere(p);
        if (area > left) {
            Lang.msg(p, "claim.nobudget", area, left);
            return false;
        }
        String w = p.getWorld().getName();
        for (Claim c : claims) {
            if (c.overlaps(w, ax1 - 1, az1 - 1, ax2 + 1, az2 + 1)) {
                Lang.msg(p, "claim.overlap", c.ownerName);
                return false;
            }
        }
        Claim c = new Claim();
        c.id = UUID.randomUUID();
        c.owner = p.getUniqueId();
        c.ownerName = p.getName();
        c.name = name;
        c.world = w;
        c.x1 = ax1;
        c.z1 = az1;
        c.x2 = ax2;
        c.z2 = az2;
        Location h = p.getLocation();
        if (!c.contains(h)) h = p.getWorld().getHighestBlockAt((ax1 + ax2) / 2, (az1 + az2) / 2).getLocation().add(.5, 1, .5);
        c.hx = h.getX();
        c.hy = h.getY();
        c.hz = h.getZ();
        claims.add(c);
        save();
        selection.remove(p.getUniqueId());
        Lang.msg(p, "claim.created", name, ax2 - ax1 + 1, az2 - az1 + 1, area, budget(p) - usedHere(p));
        Sfx.play(p, Sfx.ACHIEVEMENT, 0.8f, 1.2f);
        show(p, c, 200);
        return true;
    }

    public void quick(Player p) {
        int r = QUICK / 2;
        Location l = p.getLocation();
        create(p, Lang.t(p, "claim.defaultname"), l.getBlockX() - r, l.getBlockZ() - r, l.getBlockX() + r, l.getBlockZ() + r);
    }

    public void createFromSelection(Player p) {
        Location[] sel = selection.get(p.getUniqueId());
        if (sel == null || sel[0] == null || sel[1] == null || !sel[0].getWorld().equals(sel[1].getWorld()) || !sel[0].getWorld().equals(p.getWorld())) {
            Lang.msg(p, "claim.noselection");
            return;
        }
        plugin.chat().ask(p, "claim.ask.name", name -> {
            // through a portal while typing: these corners belong to the other world
            if (!sel[0].getWorld().equals(p.getWorld())) {
                Lang.msg(p, "claim.noselection");
                return;
            }
            if (create(p, name.length() > 24 ? name.substring(0, 24) : name, sel[0].getBlockX(), sel[0].getBlockZ(), sel[1].getBlockX(), sel[1].getBlockZ())) useUpWand(p);
        });
    }

    // ---------------------------------------------------------------- visuals

    /** Outline a claim with red particles for {@code ticks}. */
    public void show(Player p, Claim c, int ticks) {
        World w = Bukkit.getWorld(c.world);
        if (w == null) return;
        Particle.DustOptions dust = new Particle.DustOptions(Color.fromRGB(255, 40, 40), 1.4f);
        int[] runs = {0};
        Bukkit.getScheduler().runTaskTimer(plugin, task -> {
            if (!p.isOnline() || runs[0]++ * 10 > ticks) {
                task.cancel();
                return;
            }
            double y = p.getLocation().getY() + 0.5;
            for (int x = c.x1; x <= c.x2 + 1; x += 2) {
                p.spawnParticle(Particle.DUST, x, y, c.z1, 1, 0, 0, 0, 0, dust);
                p.spawnParticle(Particle.DUST, x, y, c.z2 + 1, 1, 0, 0, 0, 0, dust);
            }
            for (int z = c.z1; z <= c.z2 + 1; z += 2) {
                p.spawnParticle(Particle.DUST, c.x1, y, z, 1, 0, 0, 0, 0, dust);
                p.spawnParticle(Particle.DUST, c.x2 + 1, y, z, 1, 0, 0, 0, 0, dust);
            }
        }, 0L, 10L);
    }

    public ItemStack wand(Player p) {
        return Items.tag(Items.make(Material.GOLDEN_SHOVEL, Lang.t(p, "claim.wand.name"), Lang.lines(p, "claim.wand.lore")), WAND_TAG);
    }

    private static boolean isWand(ItemStack it) {
        return WAND_TAG.equals(Items.tag(it));
    }

    private static boolean hasWand(Player p) {
        for (ItemStack it : p.getInventory().getContents()) if (isWand(it)) return true;
        return false;
    }

    /** One at a time and not often. The wait lasts over a relog; a free gold shovel isn't something to farm. */
    private void giveWand(Player p) {
        if (!plugin.survival().isSurvival(p.getWorld())) {
            Lang.msg(p, "claim.onlysurvival");
            return;
        }
        if (hasWand(p)) {
            Lang.msg(p, "claim.wand.have");
            return;
        }
        long now = System.currentTimeMillis();
        var pdc = p.getPersistentDataContainer();
        long next = pdc.getOrDefault(wandKey, org.bukkit.persistence.PersistentDataType.LONG, 0L);
        if (now < next && Rank.level(p) < Rank.ADMINISTRATOR) {
            long seconds = (next - now) / 1000 + 1;
            Lang.msg(p, "claim.wand.wait", seconds / 60, seconds % 60);
            Sfx.play(p, Sfx.ERROR, 0.7f, 1f);
            return;
        }
        if (p.getInventory().firstEmpty() < 0) {
            Lang.msg(p, "claim.wand.full");
            return;
        }
        pdc.set(wandKey, org.bukkit.persistence.PersistentDataType.LONG, now + WAND_COOLDOWN_MS);
        p.getInventory().addItem(wand(p));
        Lang.msg(p, "claim.wand.given");
    }

    /** It did its job: a residence was made from its selection. */
    private void useUpWand(Player p) {
        ItemStack[] all = p.getInventory().getContents();
        boolean had = false;
        for (int i = 0; i < all.length; i++) {
            if (!isWand(all[i])) continue;
            p.getInventory().setItem(i, null);
            had = true;
        }
        if (had) Lang.msg(p, "claim.wand.used");
    }

    /** It stays with its player and it's no tool: not in chests, not on the ground, not in a death's loot, no digging. */
    @EventHandler
    public void onWandDrop(org.bukkit.event.player.PlayerDropItemEvent e) {
        if (isWand(e.getItemDrop().getItemStack())) e.setCancelled(true);
    }

    @EventHandler
    public void onWandMove(org.bukkit.event.inventory.InventoryClickEvent e) {
        var top = e.getView().getTopInventory().getType();
        if (top == org.bukkit.event.inventory.InventoryType.CRAFTING || top == org.bukkit.event.inventory.InventoryType.CREATIVE) return;
        ItemStack swapped = e.getHotbarButton() >= 0 ? e.getWhoClicked().getInventory().getItem(e.getHotbarButton()) : null;
        if (isWand(e.getCurrentItem()) || isWand(e.getCursor()) || isWand(swapped)) e.setCancelled(true);
    }

    @EventHandler
    public void onWandDrag(org.bukkit.event.inventory.InventoryDragEvent e) {
        var top = e.getView().getTopInventory();
        if (top.getType() == org.bukkit.event.inventory.InventoryType.CRAFTING || top.getType() == org.bukkit.event.inventory.InventoryType.CREATIVE || !isWand(e.getOldCursor())) return;
        if (e.getRawSlots().stream().anyMatch(s -> s < top.getSize())) e.setCancelled(true);
    }

    @EventHandler
    public void onWandDeath(org.bukkit.event.entity.PlayerDeathEvent e) {
        e.getDrops().removeIf(Claims::isWand);
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onWandDig(BlockBreakEvent e) {
        if (isWand(e.getPlayer().getInventory().getItemInMainHand())) e.setCancelled(true);
    }

    // ---------------------------------------------------------------- menus

    public void menu(Player p) {
        if (!plugin.survival().isSurvival(p.getWorld())) {
            Lang.msg(p, "claim.onlysurvival");
            return;
        }
        Menu m = Menu.paint(p, 5, Lang.t(p, "claim.title"));
        List<Claim> mine = here(p);
        int[] slots = {11, 12, 13, 14, 15};
        for (int i = 0; i < mine.size() && i < slots.length; i++) {
            Claim c = mine.get(i);
            m.set(slots[i], Items.make(Material.GRASS_BLOCK, "<green><bold>" + c.name, Lang.lines(p, "claim.item.lore",
                    c.x2 - c.x1 + 1, c.z2 - c.z1 + 1, c.world, c.trusted.size())), e -> claimMenu(p, c));
        }
        if (mine.isEmpty()) m.set(13, Items.make(Material.DEAD_BUSH, Lang.t(p, "claim.none.name"), Lang.lines(p, "claim.none.lore")));
        m.set(29, Items.make(Material.GOLDEN_SHOVEL, Lang.t(p, "claim.btn.wand"), Lang.lines(p, "claim.btn.wand.lore")), e -> {
            p.closeInventory();
            giveWand(p);
        });
        m.set(30, Items.make(Material.OAK_SAPLING, Lang.t(p, "claim.btn.quick", QUICK), Lang.lines(p, "claim.btn.quick.lore", QUICK)), e -> {
            p.closeInventory();
            quick(p);
        });
        m.set(31, Items.make(Material.WRITABLE_BOOK, Lang.t(p, "claim.btn.create"), Lang.lines(p, "claim.btn.create.lore")), e -> createFromSelection(p));
        m.set(32, Items.make(Material.MAP, Lang.t(p, "claim.btn.budget"), Lang.lines(p, "claim.btn.budget.lore",
                usedHere(p), budget(p), mine.size(), MAX_CLAIMS)));
        m.set(33, Items.make(Material.GOLD_INGOT, Lang.t(p, "claim.btn.buy", BUY_BLOCKS), Lang.lines(p, "claim.btn.buy.lore", BUY_PRICE)), e -> {
            if (!plugin.takeCoins(p, BUY_PRICE)) {
                Lang.msg(p, "crate.need", BUY_PRICE);
                return;
            }
            plugin.data(p).claimBonus += BUY_BLOCKS;
            plugin.dataStore().markDirty();
            Sfx.play(p, Sfx.LEVELUP, 0.7f, 1.4f);
            menu(p);
        });
        m.fill(Material.GRAY_STAINED_GLASS_PANE);
        p.openInventory(m.getInventory());
    }

    private String onOff(Player p, boolean v) {
        return Lang.t(p, v ? "word.on" : "word.off");
    }

    public void claimMenu(Player p, Claim c) {
        Menu m = Menu.paint(p, 5, Lang.t(p, "claim.manage.title", c.name));
        m.set(10, Items.make(Material.ENDER_PEARL, Lang.t(p, "claim.btn.tp")), e -> {
            World w = Bukkit.getWorld(c.world);
            // never across survivals: the player would arrive with the wrong inventory
            if (plugin.survival().sameRealm(p.getWorld(), w)) p.teleport(new Location(w, c.hx, c.hy, c.hz));
            p.closeInventory();
        });
        m.set(11, Items.make(Material.RED_BED, Lang.t(p, "claim.btn.sethome")), e -> {
            if (!c.contains(p.getLocation())) {
                Lang.msg(p, "claim.notinside");
                return;
            }
            c.hx = p.getLocation().getX();
            c.hy = p.getLocation().getY();
            c.hz = p.getLocation().getZ();
            save();
            Lang.msg(p, "claim.homeset");
        });
        m.set(12, Items.make(Material.BLAZE_POWDER, Lang.t(p, "claim.btn.show")), e -> { p.closeInventory(); show(p, c, 300); });
        m.set(14, Items.make(Material.IRON_SWORD, Lang.t(p, "claim.btn.pvp"), Lang.t(p, "admin.status", onOff(p, c.pvp))), e -> {
            c.pvp = !c.pvp;
            save();
            claimMenu(p, c);
        });
        m.set(15, Items.make(Material.OAK_DOOR, Lang.t(p, "claim.btn.doors"), Lang.lines(p, "claim.btn.doors.lore", onOff(p, c.publicDoors))), e -> {
            c.publicDoors = !c.publicDoors;
            save();
            claimMenu(p, c);
        });
        m.set(16, Items.make(Material.NAME_TAG, Lang.t(p, "claim.btn.rename")), e -> plugin.chat().ask(p, "claim.ask.name", name -> {
            c.name = name.length() > 24 ? name.substring(0, 24) : name;
            save();
            claimMenu(p, c);
        }));
        // trusted players
        int slot = 19;
        for (UUID t : c.trusted) {
            if (slot > 25) break;
            OfflinePlayer op = Bukkit.getOfflinePlayer(t);
            ItemStack head = Items.make(Material.PLAYER_HEAD, "<white>" + (op.getName() == null ? "?" : op.getName()), Lang.lines(p, "claim.trusted.lore"));
            SkullMeta sm = (SkullMeta) head.getItemMeta();
            Heads.owner(sm, op);
            head.setItemMeta(sm);
            m.set(slot++, head, e -> {
                c.trusted.remove(t);
                save();
                claimMenu(p, c);
            });
        }
        m.set(28, Items.make(Material.LIME_DYE, Lang.t(p, "claim.btn.trust"), Lang.lines(p, "claim.btn.trust.lore")),
                e -> plugin.chat().ask(p, "claim.ask.player", name -> trust(p, c, name)));
        m.set(34, Items.make(Material.TNT, Lang.t(p, "claim.btn.delete"), Lang.lines(p, "claim.btn.delete.lore")), e -> {
            Menu confirm = Menu.paint(p, 3, Lang.t(p, "admin.confirm.title"));
            confirm.set(11, Items.make(Material.LIME_CONCRETE, Lang.t(p, "admin.confirm.yes")), x -> {
                claims.remove(c);
                save();
                Lang.msg(p, "claim.deleted", c.name);
                menu(p);
            });
            confirm.set(15, Items.make(Material.RED_CONCRETE, Lang.t(p, "admin.confirm.no")), x -> claimMenu(p, c));
            confirm.fill(Material.GRAY_STAINED_GLASS_PANE);
            p.openInventory(confirm.getInventory());
        });
        m.set(40, Items.make(Material.ARROW, Lang.t(p, "word.back")), e -> menu(p));
        m.fill(Material.GRAY_STAINED_GLASS_PANE);
        p.openInventory(m.getInventory());
    }

    private void trust(Player p, Claim c, String name) {
        Player online = Bukkit.getPlayerExact(name);
        UUID u = online != null ? online.getUniqueId() : plugin.dataStore().find(name);
        if (u == null) {
            Lang.msg(p, "cmd.player.unknown", name);
            return;
        }
        if (u.equals(c.owner)) return;
        c.trusted.add(u);
        save();
        Lang.msg(p, "claim.trusted", name, c.name);
        if (online != null) Lang.msg(online, "claim.trusted.you", p.getName(), c.name);
        claimMenu(p, c);
    }

    /** /res [wand|create|auto|info|show|trust <name>|untrust <name>|delete] */
    public void command(Player p, String[] args) {
        String sub = args.length > 0 ? args[0].toLowerCase() : "";
        Claim here = at(p.getLocation());
        switch (sub) {
            case "wand" -> giveWand(p);
            case "create" -> createFromSelection(p);
            case "auto", "quick" -> quick(p);
            case "info" -> {
                if (here == null) Lang.msg(p, "claim.wilderness");
                else Lang.msg(p, "claim.info", here.name, here.ownerName, here.x2 - here.x1 + 1, here.z2 - here.z1 + 1);
            }
            case "show" -> { if (here != null) show(p, here, 300); else Lang.msg(p, "claim.wilderness"); }
            case "trust", "untrust" -> {
                if (here == null || !here.owner.equals(p.getUniqueId()) || args.length < 2) {
                    Lang.msg(p, "claim.notowner");
                    return;
                }
                if (sub.equals("trust")) trust(p, here, args[1]);
                else {
                    UUID u = plugin.dataStore().find(args[1]);
                    if (u != null) here.trusted.remove(u);
                    save();
                    Lang.msg(p, "claim.untrusted", args[1]);
                }
            }
            case "delete" -> {
                if (here == null || !here.owner.equals(p.getUniqueId())) {
                    Lang.msg(p, "claim.notowner");
                    return;
                }
                claimMenu(p, here);
            }
            default -> menu(p);
        }
    }

    // ---------------------------------------------------------------- selection wand

    @EventHandler(priority = EventPriority.HIGH)
    public void onWand(PlayerInteractEvent e) {
        if (e.getHand() != EquipmentSlot.HAND || !isWand(e.getItem()) || e.getClickedBlock() == null) return;
        Player p = e.getPlayer();
        if (!plugin.survival().isSurvival(p.getWorld())) return;
        e.setCancelled(true);
        Location[] sel = selection.computeIfAbsent(p.getUniqueId(), k -> new Location[2]);
        int i = e.getAction() == Action.LEFT_CLICK_BLOCK ? 0 : 1;
        sel[i] = e.getClickedBlock().getLocation();
        Lang.msg(p, "claim.corner", i + 1, sel[i].getBlockX(), sel[i].getBlockZ());
        p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_PLING, 0.7f, i == 0 ? 1f : 1.5f);
        if (sel[0] != null && sel[1] != null && sel[0].getWorld().equals(sel[1].getWorld())) {
            int w = Math.abs(sel[0].getBlockX() - sel[1].getBlockX()) + 1, d = Math.abs(sel[0].getBlockZ() - sel[1].getBlockZ()) + 1;
            Lang.msg(p, "claim.selected", w, d, w * d, budget(p) - usedHere(p));
            Claim preview = new Claim();
            preview.world = sel[0].getWorld().getName();
            preview.x1 = Math.min(sel[0].getBlockX(), sel[1].getBlockX());
            preview.x2 = Math.max(sel[0].getBlockX(), sel[1].getBlockX());
            preview.z1 = Math.min(sel[0].getBlockZ(), sel[1].getBlockZ());
            preview.z2 = Math.max(sel[0].getBlockZ(), sel[1].getBlockZ());
            show(p, preview, 100);
        }
    }

    // ---------------------------------------------------------------- protection

    private boolean denied(Player p, Location l) {
        if (!plugin.survival().isSurvival(l.getWorld())) return false;
        Claim c = at(l);
        if (c == null || c.allowed(p)) return false;
        p.sendActionBar(Text.mm(Lang.t(p, "claim.denied", c.ownerName)));
        return true;
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onBreak(BlockBreakEvent e) {
        if (denied(e.getPlayer(), e.getBlock().getLocation())) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent e) {
        if (denied(e.getPlayer(), e.getBlock().getLocation())) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onBucket(PlayerBucketEmptyEvent e) {
        if (denied(e.getPlayer(), e.getBlock().getLocation())) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onBucketFill(PlayerBucketFillEvent e) {
        if (denied(e.getPlayer(), e.getBlock().getLocation())) e.setCancelled(true);
    }

    private static final Set<Material> ALWAYS_OK = Set.of(Material.CRAFTING_TABLE, Material.ENCHANTING_TABLE, Material.ENDER_CHEST);

    @EventHandler(priority = EventPriority.LOW)
    public void onInteract(PlayerInteractEvent e) {
        Block b = e.getClickedBlock();
        if (b == null || !plugin.survival().isSurvival(b.getWorld())) return;
        Claim c = at(b.getLocation());
        if (c == null || c.allowed(e.getPlayer())) return;
        if (e.getAction() == Action.PHYSICAL) {
            e.setCancelled(true);
            return;
        }
        if (e.getAction() != Action.RIGHT_CLICK_BLOCK) return;
        Material m = b.getType();
        String n = m.name();
        boolean door = n.endsWith("_DOOR") || n.endsWith("_TRAPDOOR") || n.endsWith("_FENCE_GATE");
        if (ALWAYS_OK.contains(m) || (door && c.publicDoors)) return;
        if (b.getState() instanceof Container || door || m.isInteractable()) {
            e.setUseInteractedBlock(org.bukkit.event.Event.Result.DENY);
            e.getPlayer().sendActionBar(Text.mm(Lang.t(e.getPlayer(), "claim.denied", c.ownerName)));
        }
        // placing items like boats, spawn eggs or flint on the block
        if (e.getItem() != null && !e.getItem().getType().isEdible()) e.setUseItemInHand(org.bukkit.event.Event.Result.DENY);
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onEntityInteract(PlayerInteractEntityEvent e) {
        Entity t = e.getRightClicked();
        if (t instanceof Player || t instanceof Monster) return;
        if (denied(e.getPlayer(), t.getLocation())) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onArmorStand(PlayerArmorStandManipulateEvent e) {
        if (denied(e.getPlayer(), e.getRightClicked().getLocation())) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onDamage(EntityDamageByEntityEvent e) {
        Entity victim = e.getEntity();
        Player attacker = e.getDamager() instanceof Player p ? p
                : e.getDamager() instanceof Projectile pr && pr.getShooter() instanceof Player s ? s : null;
        if (attacker == null || !plugin.survival().isSurvival(victim.getWorld())) return;
        Claim c = at(victim.getLocation());
        if (c == null) return;
        if (victim instanceof Player) {
            if (!c.pvp) e.setCancelled(true);
        } else if (!(victim instanceof Monster) && !c.allowed(attacker)) {
            e.setCancelled(true);
            attacker.sendActionBar(Text.mm(Lang.t(attacker, "claim.denied", c.ownerName)));
        }
    }

    /** Boats and minecarts (a chest minecart drops everything in it) are hurt by an event of their own. */
    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onVehicle(org.bukkit.event.vehicle.VehicleDamageEvent e) {
        Player p = e.getAttacker() instanceof Player a ? a : e.getAttacker() instanceof Projectile pr && pr.getShooter() instanceof Player s ? s : null;
        if (p != null && denied(p, e.getVehicle().getLocation())) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onHanging(HangingBreakByEntityEvent e) {
        if (e.getRemover() instanceof Player p && denied(p, e.getEntity().getLocation())) e.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onExplode(EntityExplodeEvent e) {
        e.blockList().removeIf(b -> at(b.getLocation()) != null);
    }

    @EventHandler(ignoreCancelled = true)
    public void onBlockExplode(BlockExplodeEvent e) {
        e.blockList().removeIf(b -> at(b.getLocation()) != null);
    }

    @EventHandler(ignoreCancelled = true)
    public void onBurn(BlockBurnEvent e) {
        if (at(e.getBlock().getLocation()) != null) e.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onIgnite(BlockIgniteEvent e) {
        if (e.getCause() == BlockIgniteEvent.IgniteCause.FLINT_AND_STEEL && e.getPlayer() != null) {
            if (denied(e.getPlayer(), e.getBlock().getLocation())) e.setCancelled(true);
        } else if (e.getCause() == BlockIgniteEvent.IgniteCause.SPREAD || e.getCause() == BlockIgniteEvent.IgniteCause.LAVA) {
            if (at(e.getBlock().getLocation()) != null) e.setCancelled(true);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onFlow(BlockFromToEvent e) {
        Claim to = at(e.getToBlock().getLocation());
        if (to != null && to != at(e.getBlock().getLocation())) e.setCancelled(true);
    }

    private boolean crosses(Block piston, List<Block> moved, BlockFace dir) {
        Claim home = at(piston.getLocation());
        for (Block b : moved) {
            Claim dest = at(b.getRelative(dir).getLocation());
            if (dest != null && dest != home) return true;
        }
        return false;
    }

    @EventHandler(ignoreCancelled = true)
    public void onPistonOut(BlockPistonExtendEvent e) {
        if (crosses(e.getBlock(), e.getBlocks(), e.getDirection())) e.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onPistonIn(BlockPistonRetractEvent e) {
        if (crosses(e.getBlock(), e.getBlocks(), e.getDirection())) e.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onEntityChange(EntityChangeBlockEvent e) {
        if (!(e.getEntity() instanceof Player) && at(e.getBlock().getLocation()) != null
                && e.getEntity().getType() != org.bukkit.entity.EntityType.FALLING_BLOCK) e.setCancelled(true);
    }

    /** "Entering ..." / "Leaving ..." in the action bar. */
    @EventHandler(ignoreCancelled = true)
    public void onMove(PlayerMoveEvent e) {
        if (!e.hasChangedBlock() || !plugin.survival().isSurvival(e.getTo().getWorld())) return;
        Player p = e.getPlayer();
        Claim c = at(e.getTo());
        UUID now = c == null ? null : c.id;
        UUID before = lastClaim.get(p.getUniqueId());
        if (java.util.Objects.equals(now, before)) return;
        if (now == null) lastClaim.remove(p.getUniqueId());
        else lastClaim.put(p.getUniqueId(), now);
        p.sendActionBar(Text.mm(c == null ? Lang.t(p, "claim.leave") : Lang.t(p, "claim.enter", c.name, c.ownerName)));
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        selection.remove(e.getPlayer().getUniqueId());
        lastClaim.remove(e.getPlayer().getUniqueId());
    }
}
