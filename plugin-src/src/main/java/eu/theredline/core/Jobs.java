package eu.theredline.core;

import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.block.Block;
import org.bukkit.block.data.Ageable;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Animals;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Monster;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityBreedEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.player.PlayerFishEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.ItemStack;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.time.Duration;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Survival jobs and earnings. Everyone earns a little for ores and mob kills; with the
 * matching job you earn double plus job XP, and every job level adds 4% more pay.
 * Blocks a player placed themselves never pay (no place-and-break farming).
 */
public final class Jobs implements Listener {
    public enum Job {
        MINER(Material.IRON_PICKAXE, "<gray>"), LUMBERJACK(Material.IRON_AXE, "<gold>"), FARMER(Material.WHEAT, "<yellow>"),
        HUNTER(Material.IRON_SWORD, "<red>"), DIGGER(Material.IRON_SHOVEL, "<#c8a46a>"), FISHERMAN(Material.FISHING_ROD, "<aqua>");
        public final Material icon;
        public final String color;

        Job(Material icon, String color) {
            this.icon = icon;
            this.color = color;
        }

        public String id() {
            return name().toLowerCase();
        }

        public String display(Lang.Language l) {
            return color + Lang.t(l, "job." + id());
        }
    }

    private record Pay(double coins, int xp) {}

    public static final int MAX_JOBS = 2, MAX_LEVEL = 50;
    private final RedlineCore plugin;
    private final Map<Material, Pay> mining = new EnumMap<>(Material.class);
    private final Map<Material, Pay> digging = new EnumMap<>(Material.class);
    private final Map<EntityType, Pay> hunting = new EnumMap<>(EntityType.class);
    private final Map<UUID, Double> pending = new HashMap<>();
    private final Map<UUID, String> pendingLabel = new HashMap<>();
    private final Set<String> placed = new HashSet<>();
    private final File placedFile;

    public Jobs(RedlineCore plugin) {
        this.plugin = plugin;
        this.placedFile = new File(plugin.getDataFolder(), "survival/placed-blocks.txt");
        ore(0.06, 1, "STONE", "DEEPSLATE", "TUFF", "NETHERRACK", "BLACKSTONE", "BASALT", "ANDESITE", "DIORITE", "GRANITE", "CALCITE");
        ore(1, 5, "COAL_ORE", "DEEPSLATE_COAL_ORE", "NETHER_QUARTZ_ORE", "NETHER_GOLD_ORE");
        ore(1, 4, "COPPER_ORE", "DEEPSLATE_COPPER_ORE");
        ore(2, 8, "IRON_ORE", "DEEPSLATE_IRON_ORE");
        ore(3, 10, "GOLD_ORE", "DEEPSLATE_GOLD_ORE");
        ore(1.5, 6, "REDSTONE_ORE", "DEEPSLATE_REDSTONE_ORE");
        ore(2, 8, "LAPIS_ORE", "DEEPSLATE_LAPIS_ORE");
        ore(12, 40, "DIAMOND_ORE", "DEEPSLATE_DIAMOND_ORE");
        ore(15, 50, "EMERALD_ORE", "DEEPSLATE_EMERALD_ORE");
        ore(25, 80, "ANCIENT_DEBRIS");
        for (String m : new String[]{"DIRT", "GRASS_BLOCK", "SAND", "RED_SAND", "GRAVEL", "CLAY", "SOUL_SAND", "SOUL_SOIL", "MUD", "PODZOL", "COARSE_DIRT", "MYCELIUM"})
            digging.put(Material.valueOf(m), new Pay(0.06, 1));
        mob(1.5, 6, "ZOMBIE", "SKELETON", "SPIDER", "CREEPER", "DROWNED", "HUSK", "STRAY", "ZOMBIE_VILLAGER", "CAVE_SPIDER", "SLIME", "MAGMA_CUBE", "SILVERFISH", "PHANTOM", "BOGGED");
        mob(3, 10, "ENDERMAN", "WITCH", "BLAZE", "GHAST", "PILLAGER", "VINDICATOR", "GUARDIAN", "HOGLIN", "PIGLIN_BRUTE", "BREEZE");
        mob(4, 14, "WITHER_SKELETON", "EVOKER", "RAVAGER", "SHULKER");
        mob(50, 150, "ELDER_GUARDIAN");
        mob(100, 400, "WARDEN");
        mob(200, 800, "WITHER");
        mob(300, 1000, "ENDER_DRAGON");
    }

    private void ore(double coins, int xp, String... mats) {
        for (String m : mats) {
            Material mat = Material.matchMaterial(m);
            if (mat != null) mining.put(mat, new Pay(coins, xp));
        }
    }

    private void mob(double coins, int xp, String... types) {
        for (String t : types) {
            try {
                hunting.put(EntityType.valueOf(t), new Pay(coins, xp));
            } catch (IllegalArgumentException ignored) {
            }
        }
    }

    public void start() {
        try {
            if (placedFile.exists()) placed.addAll(Files.readAllLines(placedFile.toPath()));
        } catch (IOException e) {
            plugin.getLogger().warning("Could not read placed blocks: " + e.getMessage());
        }
        Bukkit.getScheduler().runTaskTimer(plugin, this::flush, 20L, 20L);
    }

    public void save() {
        try {
            placedFile.getParentFile().mkdirs();
            Files.write(placedFile.toPath(), placed);
        } catch (IOException e) {
            plugin.getLogger().warning("Could not save placed blocks: " + e.getMessage());
        }
    }

    // ---------------------------------------------------------------- levels

    public static int xpForNext(int level) {
        return 100 + level * level * 15;
    }

    public boolean has(Player p, Job j) {
        return plugin.data(p).jobs.containsKey(j.id());
    }

    public int level(Player p, Job j) {
        int[] v = plugin.data(p).jobs.get(j.id());
        return v == null ? 0 : v[0];
    }

    /** "▮▮▮▮▯▯▯▯▯▯" progress bar towards the next level. */
    public String bar(Player p, Job j) {
        int[] v = plugin.data(p).jobs.get(j.id());
        if (v == null) return "";
        double f = v[0] >= MAX_LEVEL ? 1 : v[1] / (double) xpForNext(v[0]);
        int full = (int) Math.round(f * 10);
        return "<green>" + "▮".repeat(full) + "<dark_gray>" + "▮".repeat(10 - full);
    }

    /** How far to the next level, 0-100. */
    public int percent(Player p, Job j) {
        int[] v = plugin.data(p).jobs.get(j.id());
        return v == null ? 0 : v[0] >= MAX_LEVEL ? 100 : (int) Math.round(v[1] * 100.0 / xpForNext(v[0]));
    }

    public List<Job> jobsOf(Player p) {
        List<Job> out = new ArrayList<>();
        for (String id : plugin.data(p).jobs.keySet()) out.add(Job.valueOf(id.toUpperCase()));
        return out;
    }

    // ---------------------------------------------------------------- earning

    /** Pay {@code pay}: everyone gets {@code baseShare} of it; job members get it all + level bonus + XP. */
    private void earn(Player p, Pay pay, Job job, double baseShare) {
        PlayerData d = plugin.data(p);
        int[] v = d.jobs.get(job.id());
        double coins;
        if (v != null) {
            coins = pay.coins * (1 + 0.04 * (v[0] - 1));
            if (v[0] < MAX_LEVEL) {
                v[1] += pay.xp;
                while (v[0] < MAX_LEVEL && v[1] >= xpForNext(v[0])) {
                    v[1] -= xpForNext(v[0]);
                    v[0]++;
                    levelUp(p, job, v[0]);
                }
            }
            pendingLabel.put(p.getUniqueId(), job.display(Lang.of(p)) + " <gray>Lv " + v[0]);
        } else {
            coins = pay.coins * baseShare;
            if (coins <= 0) return;
        }
        pending.merge(p.getUniqueId(), coins, Double::sum);
        plugin.dataStore().markDirty();
    }

    private void levelUp(Player p, Job job, int level) {
        int bonus = level * 10;
        plugin.data(p).coins += bonus;
        p.showTitle(Title.title(Text.mm(job.display(Lang.of(p)) + " <white><bold>" + level), Text.mm(Lang.t(p, "jobs.levelup.sub", bonus)),
                Title.Times.times(Duration.ofMillis(200), Duration.ofMillis(2500), Duration.ofMillis(600))));
        Sfx.play(p, Sfx.LEVELUP, 0.8f, 1.2f);
        Lang.msg(p, "jobs.levelup", job.display(Lang.of(p)), level, bonus);
    }

    /** Once a second: turn the collected fractions into coins and show one tidy action bar. */
    private void flush() {
        for (var it = pending.entrySet().iterator(); it.hasNext(); ) {
            var e = it.next();
            Player p = Bukkit.getPlayer(e.getKey());
            if (p == null) {
                it.remove();
                continue;
            }
            int whole = (int) Math.floor(e.getValue());
            if (whole <= 0) continue;
            e.setValue(e.getValue() - whole);
            plugin.data(p).coins += whole;
            String label = pendingLabel.remove(p.getUniqueId());
            p.sendActionBar(Text.mm(Lang.t(p, "coins.gain", whole, label == null ? Lang.t(p, "reason.survival") : label)));
            Sfx.play(p, Sfx.COIN, 0.25f, 1.6f);
        }
    }

    /** Coins for PvP and anything else outside jobs (shown in the next flush). */
    public void bonus(Player p, double coins) {
        pending.merge(p.getUniqueId(), coins, Double::sum);
    }

    // ---------------------------------------------------------------- events

    /** Earns here. Bublina Survival doesn't: it only pays for playing time. */
    private boolean survivalPlayer(Player p) {
        return tracked(p) && !plugin.survival().isBubble(p.getWorld());
    }

    /** Placed blocks are remembered in both survivals (Bublina leaves them alone too). */
    private boolean tracked(Player p) {
        return p.getGameMode() == GameMode.SURVIVAL && plugin.survival().isSurvival(p.getWorld());
    }

    /** Counts as placed by a player (what Bublina conjures, so she doesn't dig it up again). */
    public void markPlaced(Block b) {
        placed.add(key(b));
    }

    /** A block a player placed themselves. */
    public boolean wasPlaced(Block b) {
        return placed.contains(key(b));
    }

    private static String key(Block b) {
        return b.getWorld().getName() + "," + b.getX() + "," + b.getY() + "," + b.getZ();
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent e) {
        if (!tracked(e.getPlayer())) return;
        Material m = e.getBlock().getType();
        if (mining.containsKey(m) || digging.containsKey(m) || isLog(m) || m == Material.MELON || m == Material.PUMPKIN) placed.add(key(e.getBlock()));
    }

    private static boolean isLog(Material m) {
        String n = m.name();
        return (n.endsWith("_LOG") || n.endsWith("_STEM") || n.endsWith("_WOOD") || n.endsWith("_HYPHAE")) && !n.startsWith("STRIPPED_");
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBreak(BlockBreakEvent e) {
        Player p = e.getPlayer();
        if (!tracked(p)) return;
        Block b = e.getBlock();
        Material m = b.getType();
        if (placed.remove(key(b)) || !survivalPlayer(p)) return;
        Pay ore = mining.get(m);
        if (ore != null) {
            ItemStack tool = p.getInventory().getItemInMainHand();
            if (!m.name().endsWith("_ORE") && m != Material.ANCIENT_DEBRIS) {
                earn(p, ore, Job.MINER, 0);
            } else if (!tool.containsEnchantment(Enchantment.SILK_TOUCH)) {
                earn(p, ore, Job.MINER, 0.5);
            }
            return;
        }
        if (isLog(m)) {
            earn(p, new Pay(0.15, 2), Job.LUMBERJACK, 0);
            return;
        }
        Pay dig = digging.get(m);
        if (dig != null) {
            earn(p, dig, Job.DIGGER, 0);
            return;
        }
        if (m == Material.MELON || m == Material.PUMPKIN) {
            earn(p, new Pay(0.3, 3), Job.FARMER, 0);
        } else if (b.getBlockData() instanceof Ageable crop && crop.getAge() == crop.getMaximumAge()
                && m != Material.MANGROVE_PROPAGULE // fully grown the moment it is planted
                && m != Material.SUGAR_CANE && m != Material.CACTUS && m != Material.KELP && m != Material.BAMBOO) {
            earn(p, new Pay(0.2, 2), Job.FARMER, 0);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onKill(EntityDeathEvent e) {
        LivingEntity dead = e.getEntity();
        Player killer = dead.getKiller();
        if (killer == null || dead instanceof Player || !survivalPlayer(killer)) return;
        Pay pay = hunting.get(dead.getType());
        if (pay == null && dead instanceof Monster) pay = new Pay(1, 4);
        if (pay == null) return;
        plugin.data(killer).survMobKills++;
        earn(killer, pay, Job.HUNTER, 0.5);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBreed(EntityBreedEvent e) {
        if (e.getBreeder() instanceof Player p && survivalPlayer(p) && e.getEntity() instanceof Animals) earn(p, new Pay(1, 5), Job.FARMER, 0);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onFish(PlayerFishEvent e) {
        if (e.getState() == PlayerFishEvent.State.CAUGHT_FISH && survivalPlayer(e.getPlayer())) earn(e.getPlayer(), new Pay(1.5, 6), Job.FISHERMAN, 0.3);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        UUID u = e.getPlayer().getUniqueId();
        Double left = pending.remove(u);
        if (left != null && left >= 1) plugin.dataStore().get(u).coins += (long) Math.floor(left);
        pendingLabel.remove(u);
    }

    // ---------------------------------------------------------------- menu

    public void menu(Player p) {
        PlayerData d = plugin.data(p);
        Lang.Language l = Lang.of(p);
        Menu m = Menu.paint(p, 4, Lang.t(p, "jobs.title"));
        int[] slots = {10, 11, 12, 14, 15, 16};
        Job[] all = Job.values();
        for (int i = 0; i < all.length; i++) {
            Job j = all[i];
            int[] v = d.jobs.get(j.id());
            List<String> lore = new ArrayList<>(Lang.lines(p, "job." + j.id() + ".desc"));
            lore.add("");
            if (v != null) {
                lore.addAll(Lang.lines(p, "jobs.progress", v[0], bar(p, j), v[1], xpForNext(v[0]), Math.round(4 * (v[0] - 1))));
                lore.add(Lang.t(p, "jobs.click.leave"));
            } else {
                lore.add(Lang.t(p, d.jobs.size() >= MAX_JOBS ? "jobs.full" : "jobs.click.join"));
            }
            ItemStack it = Items.make(j.icon, j.display(l) + (v != null ? " <gray>Lv " + v[0] : ""), lore);
            if (v != null) Items.glow(it);
            m.set(slots[i], it, e -> {
                if (d.jobs.containsKey(j.id())) {
                    d.jobs.remove(j.id());
                    Lang.msg(p, "jobs.left", j.display(l));
                } else if (d.jobs.size() >= MAX_JOBS) {
                    Lang.msg(p, "jobs.max", MAX_JOBS);
                    Sfx.play(p, Sfx.ERROR, 0.7f, 1f);
                    return;
                } else {
                    d.jobs.put(j.id(), new int[]{1, 0});
                    Lang.msg(p, "jobs.joined", j.display(l));
                    p.playSound(p.getLocation(), Sound.ENTITY_VILLAGER_YES, 0.7f, 1.2f);
                }
                plugin.dataStore().markDirty();
                menu(p);
            });
        }
        m.set(31, Items.make(Material.BOOK, Lang.t(p, "jobs.info.name"), Lang.lines(p, "jobs.info.lore", MAX_JOBS)));
        m.fill(Material.GRAY_STAINED_GLASS_PANE);
        p.openInventory(m.getInventory());
    }
}
