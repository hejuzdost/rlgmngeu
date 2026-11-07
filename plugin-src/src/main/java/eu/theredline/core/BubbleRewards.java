package eu.theredline.core;

import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.entity.Enemy;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.entity.EntityDeathEvent;

import java.util.Map;

/**
 * Coins and network XP for playing Bublina Survival, on the level of the minigames: monsters, ores dug by hand and the
 * two bosses. All of it has a daily allowance (same as a minigame's wins), and an ore only pays the first time it's dug
 * out of the ground, never when it was placed.
 */
final class BubbleRewards implements Listener {
    /** An ore and its coins; "times a day at full pay". */
    private record Pay(long coins, int perDay) {}

    private static final Map<Material, Pay> ORES = Map.ofEntries(
            Map.entry(Material.COAL_ORE, new Pay(1, 120)), Map.entry(Material.DEEPSLATE_COAL_ORE, new Pay(1, 120)),
            Map.entry(Material.COPPER_ORE, new Pay(1, 120)), Map.entry(Material.DEEPSLATE_COPPER_ORE, new Pay(1, 120)),
            Map.entry(Material.IRON_ORE, new Pay(3, 80)), Map.entry(Material.DEEPSLATE_IRON_ORE, new Pay(3, 80)),
            Map.entry(Material.GOLD_ORE, new Pay(4, 60)), Map.entry(Material.DEEPSLATE_GOLD_ORE, new Pay(4, 60)), Map.entry(Material.NETHER_GOLD_ORE, new Pay(2, 60)),
            Map.entry(Material.REDSTONE_ORE, new Pay(3, 60)), Map.entry(Material.DEEPSLATE_REDSTONE_ORE, new Pay(3, 60)),
            Map.entry(Material.LAPIS_ORE, new Pay(4, 60)), Map.entry(Material.DEEPSLATE_LAPIS_ORE, new Pay(4, 60)),
            Map.entry(Material.NETHER_QUARTZ_ORE, new Pay(1, 120)),
            Map.entry(Material.DIAMOND_ORE, new Pay(15, 30)), Map.entry(Material.DEEPSLATE_DIAMOND_ORE, new Pay(15, 30)),
            Map.entry(Material.EMERALD_ORE, new Pay(15, 30)), Map.entry(Material.DEEPSLATE_EMERALD_ORE, new Pay(15, 30)),
            Map.entry(Material.ANCIENT_DEBRIS, new Pay(25, 20)));
    private static final long MOB = 3, WITHER = 300, DRAGON = 500;
    private static final int MOBS_PER_DAY = 150;

    private final RedlineCore plugin;

    BubbleRewards(RedlineCore plugin) {
        this.plugin = plugin;
    }

    private boolean here(Player p) {
        return plugin.survival().isBubble(p.getWorld()) && !plugin.bubbleSpawn().is(p.getWorld());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onOre(BlockBreakEvent e) {
        Player p = e.getPlayer();
        Block b = e.getBlock();
        Pay pay = ORES.get(b.getType());
        if (pay == null || !here(p) || plugin.jobs().wasPlaced(b)) return;
        // silk touch keeps the ore to place again: only the ore that comes out as loot pays
        if (p.getInventory().getItemInMainHand().containsEnchantment(org.bukkit.enchantments.Enchantment.SILK_TOUCH)) return;
        plugin.reward(p, "bub-ore-" + b.getType().name(), pay.perDay(), pay.coins(), 0, Lang.t(p, "bub.reward.ore"));
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onKill(EntityDeathEvent e) {
        Player p = e.getEntity().getKiller();
        if (p == null || !here(p)) return;
        EntityType t = e.getEntityType();
        if (t == EntityType.ENDER_DRAGON) plugin.reward(p, "bub-dragon", 1, DRAGON, 50, Lang.t(p, "bub.reward.dragon"));
        else if (t == EntityType.WITHER) plugin.reward(p, "bub-wither", 2, WITHER, 30, Lang.t(p, "bub.reward.wither"));
        else if (e.getEntity() instanceof Enemy) plugin.reward(p, "bub-mob", MOBS_PER_DAY, MOB, 0, Lang.t(p, "bub.reward.mob"));
    }
}
