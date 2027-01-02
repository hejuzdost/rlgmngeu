package eu.theredline.core;

import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.entity.Villager;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The survival shop: buy items for coins and sell what you farmed or mined.
 * Prices are per bundle; anything that can be bought sells back for 30 %, so
 * buying and reselling never makes money. A shopkeeper stands at the survival spawn.
 */
public final class Shop implements Listener {
    private static final String NPC_TAG = "rl_shop_npc";

    /** {@code amount} items cost {@code buy} coins (0 = not for sale) and sell for {@code sell}. */
    record Entry(Material m, int amount, long buy, long sell) {
        /** Coins for selling {@code n} single items, rounded down. */
        long payout(int n) {
            return n * sell / amount;
        }
    }

    enum Cat {
        BLOCKS(Material.BRICKS), FOOD(Material.COOKED_BEEF), TOOLS(Material.IRON_PICKAXE), FARMING(Material.WHEAT),
        REDSTONE(Material.REDSTONE), MISC(Material.ENDER_PEARL), SELL(Material.DIAMOND);
        final Material icon;

        Cat(Material icon) {
            this.icon = icon;
        }

        String key() {
            return "shop.cat." + name().toLowerCase();
        }
    }

    private static final Map<Cat, List<Entry>> CATALOG = new EnumMap<>(Cat.class);
    private static final Map<Material, Entry> BY_MATERIAL = new LinkedHashMap<>();

    /** Buyable; sells back for 30 %. */
    private static void b(Cat c, Material m, int amount, long buy) {
        b(c, m, amount, buy, Math.max(1, buy * 3 / 10));
    }

    /** With a price of its own for selling back: for what can be crafted for less than the usual 30 %. */
    private static void b(Cat c, Material m, int amount, long buy, long sell) {
        add(c, new Entry(m, amount, buy, sell));
    }

    /** Sell only. */
    private static void s(Material m, int amount, long sell) {
        add(Cat.SELL, new Entry(m, amount, 0, sell));
    }

    private static void add(Cat c, Entry e) {
        if (BY_MATERIAL.put(e.m(), e) != null) throw new IllegalStateException("duplicate shop item " + e.m());
        CATALOG.computeIfAbsent(c, k -> new ArrayList<>()).add(e);
    }

    static {
        Cat c = Cat.BLOCKS;
        b(c, Material.OAK_LOG, 16, 40);
        b(c, Material.SPRUCE_LOG, 16, 40);
        b(c, Material.BIRCH_LOG, 16, 40);
        b(c, Material.DARK_OAK_LOG, 16, 40);
        b(c, Material.CHERRY_LOG, 16, 48);
        b(c, Material.DIRT, 16, 8);
        b(c, Material.GRASS_BLOCK, 16, 24);
        b(c, Material.COBBLESTONE, 16, 8);
        b(c, Material.STONE, 16, 16);
        b(c, Material.STONE_BRICKS, 16, 24);
        b(c, Material.DEEPSLATE_BRICKS, 16, 32);
        b(c, Material.BRICKS, 16, 48);
        b(c, Material.SAND, 16, 16);
        b(c, Material.GRAVEL, 16, 16);
        b(c, Material.GLASS, 16, 32);
        b(c, Material.TERRACOTTA, 16, 32);
        b(c, Material.WHITE_CONCRETE, 16, 40);
        b(c, Material.GRAY_CONCRETE, 16, 40);
        b(c, Material.BLACK_CONCRETE, 16, 40);
        b(c, Material.RED_CONCRETE, 16, 40);
        b(c, Material.QUARTZ_BLOCK, 16, 120);
        b(c, Material.MOSS_BLOCK, 16, 32);
        b(c, Material.GLOWSTONE, 4, 40);
        b(c, Material.SEA_LANTERN, 4, 80);

        c = Cat.FOOD;
        b(c, Material.BREAD, 8, 24);
        b(c, Material.APPLE, 8, 32);
        b(c, Material.BAKED_POTATO, 8, 24);
        b(c, Material.COOKED_BEEF, 8, 48);
        b(c, Material.COOKED_PORKCHOP, 8, 48);
        b(c, Material.COOKED_CHICKEN, 8, 40);
        b(c, Material.GOLDEN_CARROT, 8, 120);
        b(c, Material.CAKE, 1, 40);
        b(c, Material.GOLDEN_APPLE, 1, 250);

        c = Cat.TOOLS;
        b(c, Material.IRON_PICKAXE, 1, 120);
        b(c, Material.IRON_AXE, 1, 120);
        b(c, Material.IRON_SHOVEL, 1, 60);
        b(c, Material.IRON_HOE, 1, 80);
        b(c, Material.IRON_SWORD, 1, 100);
        b(c, Material.DIAMOND_PICKAXE, 1, 900);
        b(c, Material.DIAMOND_SWORD, 1, 800);
        b(c, Material.BOW, 1, 120);
        b(c, Material.ARROW, 16, 32);
        b(c, Material.SHIELD, 1, 80);
        b(c, Material.IRON_HELMET, 1, 150);
        b(c, Material.IRON_CHESTPLATE, 1, 240);
        b(c, Material.IRON_LEGGINGS, 1, 210);
        b(c, Material.IRON_BOOTS, 1, 120);
        b(c, Material.DIAMOND_CHESTPLATE, 1, 2000);
        b(c, Material.FISHING_ROD, 1, 40);
        b(c, Material.SHEARS, 1, 50);
        b(c, Material.FLINT_AND_STEEL, 1, 40);

        c = Cat.FARMING;
        b(c, Material.WHEAT_SEEDS, 16, 16);
        b(c, Material.CARROT, 16, 32);
        b(c, Material.POTATO, 16, 32);
        b(c, Material.SUGAR_CANE, 16, 48);
        b(c, Material.CACTUS, 8, 32);
        b(c, Material.PUMPKIN_SEEDS, 4, 20);
        b(c, Material.MELON_SEEDS, 4, 20);
        b(c, Material.COCOA_BEANS, 8, 40);
        b(c, Material.BONE_MEAL, 16, 32);
        b(c, Material.OAK_SAPLING, 4, 20);
        b(c, Material.BUCKET, 1, 60);

        c = Cat.REDSTONE;
        b(c, Material.REDSTONE, 16, 64);
        b(c, Material.REDSTONE_TORCH, 8, 32);
        b(c, Material.REPEATER, 4, 60);
        b(c, Material.COMPARATOR, 2, 80);
        b(c, Material.PISTON, 4, 120);
        b(c, Material.STICKY_PISTON, 2, 120);
        b(c, Material.OBSERVER, 2, 80);
        b(c, Material.HOPPER, 1, 120);
        b(c, Material.LEVER, 4, 16, 3);
        b(c, Material.RAIL, 16, 64);
        b(c, Material.POWERED_RAIL, 4, 120);
        b(c, Material.MINECART, 1, 80);

        c = Cat.MISC;
        b(c, Material.TORCH, 16, 16);
        b(c, Material.LANTERN, 4, 40);
        b(c, Material.CHEST, 4, 48);
        b(c, Material.BARREL, 4, 48);
        b(c, Material.CRAFTING_TABLE, 1, 8);
        b(c, Material.FURNACE, 1, 16);
        b(c, Material.WHITE_BED, 1, 40);
        b(c, Material.ENDER_PEARL, 4, 200);
        b(c, Material.EXPERIENCE_BOTTLE, 8, 200);
        b(c, Material.BOOK, 4, 60);
        // made of a nugget and a sheet of paper
        b(c, Material.NAME_TAG, 1, 300, 1);
        b(c, Material.SADDLE, 1, 200);
        b(c, Material.LEAD, 1, 50);
        b(c, Material.ANVIL, 1, 400);
        b(c, Material.ENCHANTING_TABLE, 1, 1500);

        s(Material.COAL, 16, 32);
        s(Material.RAW_IRON, 16, 64);
        s(Material.IRON_INGOT, 16, 96);
        s(Material.RAW_GOLD, 16, 96);
        s(Material.GOLD_INGOT, 16, 128);
        s(Material.COPPER_INGOT, 16, 48);
        s(Material.LAPIS_LAZULI, 16, 48);
        s(Material.QUARTZ, 16, 48);
        s(Material.AMETHYST_SHARD, 16, 32);
        s(Material.DIAMOND, 1, 50);
        s(Material.EMERALD, 1, 30);
        s(Material.NETHERITE_INGOT, 1, 800);
        s(Material.WHEAT, 16, 16);
        s(Material.PUMPKIN, 8, 24);
        s(Material.MELON_SLICE, 16, 12);
        s(Material.EGG, 16, 8);
        s(Material.HONEYCOMB, 8, 32);
        s(Material.COD, 8, 16);
        s(Material.SALMON, 8, 16);
        s(Material.ROTTEN_FLESH, 16, 8);
        s(Material.BONE, 16, 16);
        s(Material.STRING, 16, 24);
        s(Material.SPIDER_EYE, 8, 16);
        s(Material.GUNPOWDER, 16, 48);
        s(Material.FEATHER, 16, 16);
        s(Material.LEATHER, 8, 40);
        s(Material.INK_SAC, 8, 16);
        s(Material.SLIME_BALL, 8, 40);
        s(Material.BLAZE_ROD, 4, 60);
        s(Material.GHAST_TEAR, 1, 40);
        s(Material.PHANTOM_MEMBRANE, 4, 40);
        s(Material.PRISMARINE_SHARD, 16, 32);
    }

    private final RedlineCore plugin;
    private Villager npc;

    public Shop(RedlineCore plugin) {
        this.plugin = plugin;
    }

    public void start() {
        Bukkit.getScheduler().runTaskTimer(plugin, this::keepNpc, 100L, 100L);
    }

    private static void click(Player p) {
        Sfx.play(p, Sfx.CLICK, 0.6f, 1.2f);
    }

    private static String name(Material m) {
        return "<lang:" + m.translationKey() + ">";
    }

    /** Shop and selling only work for survival-mode players in the survival worlds. */
    private boolean allowed(Player p) {
        if (plugin.survival().isBubble(p.getWorld())) {
            Lang.msg(p, "bub.noshop");
            return false;
        }
        if (!plugin.survival().isSurvival(p.getWorld()) && !plugin.skyblock().isSkyblock(p.getWorld())) {
            Lang.msg(p, "claim.onlysurvival");
            return false;
        }
        if (p.getGameMode() != GameMode.SURVIVAL) {
            Lang.msg(p, "shop.gamemode");
            return false;
        }
        return true;
    }

    // ---------------------------------------------------------------- menus

    private ItemStack balance(Player p) {
        return Items.make(Material.GOLD_INGOT, Lang.t(p, "shop.balance", Text.fmt(plugin.data(p).coins)), Lang.lines(p, "shop.balance.lore"));
    }

    private ItemStack sellAllButton(Player p) {
        return Items.make(Material.HOPPER, Lang.t(p, "shop.sellall.name"), Lang.lines(p, "shop.sellall.lore"));
    }

    public void open(Player p) {
        if (!allowed(p)) return;
        Menu m = Menu.paint(p, PackArt.Theme.SHOP, 5, Lang.t(p, "shop.title"));
        m.set(4, balance(p));
        int[] slots = {19, 20, 21, 22, 23, 24, 25};
        Cat[] cats = Cat.values();
        for (int i = 0; i < cats.length; i++) {
            Cat c = cats[i];
            m.set(slots[i], Items.make(c.icon, Lang.t(p, c.key()), Lang.lines(p, "shop.cat.lore", CATALOG.get(c).size())), e -> {
                click(p);
                category(p, c);
            });
        }
        m.set(40, sellAllButton(p), e -> {
            sellAll(p);
            m.set(4, balance(p));
        });
        m.fill(Material.GRAY_STAINED_GLASS_PANE);
        p.openInventory(m.getInventory());
    }

    private void category(Player p, Cat c) {
        Menu m = Menu.paint(p, PackArt.Theme.SHOP, 6, Lang.t(p, "shop.title") + " <dark_gray>» " + Lang.t(p, c.key()));
        List<Entry> list = CATALOG.get(c);
        for (int i = 0; i < list.size() && i < 45; i++) {
            Entry en = list.get(i);
            m.set(i, icon(p, en), e -> {
                if (e.getClick().isRightClick()) sell(p, en, e.getClick().isShiftClick() ? Integer.MAX_VALUE : en.amount());
                else if (e.getClick().isLeftClick() && en.buy() > 0) buy(p, en, e.getClick().isShiftClick() ? Math.max(1, en.m().getMaxStackSize() / en.amount()) : 1);
                m.set(49, balance(p));
            });
        }
        m.set(45, Items.make(Material.ARROW, Lang.t(p, "shop.back")), e -> {
            click(p);
            open(p);
        });
        m.set(49, balance(p));
        m.set(53, sellAllButton(p), e -> {
            sellAll(p);
            m.set(49, balance(p));
        });
        m.fill(Material.BLACK_STAINED_GLASS_PANE);
        p.openInventory(m.getInventory());
    }

    private ItemStack icon(Player p, Entry en) {
        ItemStack it = new ItemStack(en.m(), Math.min(en.amount(), en.m().getMaxStackSize()));
        ItemMeta meta = it.getItemMeta();
        List<String> lore = new ArrayList<>();
        if (en.buy() > 0) lore.add(Lang.t(p, "shop.lore.buy", en.amount(), Text.fmt(en.buy())));
        lore.add(Lang.t(p, "shop.lore.sell", en.amount(), Text.fmt(en.sell())));
        lore.add("");
        if (en.buy() > 0) lore.add(Lang.t(p, "shop.lore.hint.buy", Math.max(1, en.m().getMaxStackSize() / en.amount()) * en.amount()));
        lore.add(Lang.t(p, "shop.lore.hint.sell"));
        meta.lore(lore.stream().map(Text::item).toList());
        it.setItemMeta(meta);
        return it;
    }

    // ---------------------------------------------------------------- trading

    /** How many more of {@code m} fit in the main inventory. */
    private static int room(PlayerInventory inv, Material m) {
        int max = m.getMaxStackSize(), free = 0;
        ItemStack plain = new ItemStack(m);
        for (ItemStack s : inv.getStorageContents()) {
            if (s == null || s.getType().isAir()) free += max;
            else if (s.isSimilar(plain)) free += Math.max(0, max - s.getAmount());
        }
        return free;
    }

    private void buy(Player p, Entry en, int bundles) {
        if (!allowed(p)) return;
        int items = en.amount() * bundles;
        long cost = en.buy() * bundles;
        if (room(p.getInventory(), en.m()) < items) {
            Lang.msg(p, "shop.full");
            Sfx.play(p, Sfx.ERROR, 0.7f, 1f);
            return;
        }
        if (!plugin.takeCoins(p, cost)) {
            Lang.msg(p, "shop.nomoney", Text.fmt(cost), Text.fmt(plugin.data(p).coins));
            Sfx.play(p, Sfx.ERROR, 0.7f, 1f);
            return;
        }
        int left = items;
        while (left > 0) {
            int n = Math.min(left, en.m().getMaxStackSize());
            p.getInventory().addItem(new ItemStack(en.m(), n));
            left -= n;
        }
        Lang.msg(p, "shop.bought", items, name(en.m()), Text.fmt(cost));
        Sfx.play(p, Sfx.COIN, 0.6f, 1.4f);
    }

    /** Removes up to {@code max} plain items of this kind and returns how many were taken. */
    private static int take(PlayerInventory inv, Material m, int max) {
        ItemStack plain = new ItemStack(m);
        ItemStack[] contents = inv.getStorageContents();
        int taken = 0;
        for (int i = 0; i < contents.length && taken < max; i++) {
            ItemStack s = contents[i];
            if (s == null || !s.isSimilar(plain)) continue;
            int n = Math.min(s.getAmount(), max - taken);
            taken += n;
            if (n == s.getAmount()) contents[i] = null;
            else s.setAmount(s.getAmount() - n);
        }
        inv.setStorageContents(contents);
        return taken;
    }

    private static int count(PlayerInventory inv, Material m) {
        ItemStack plain = new ItemStack(m);
        int n = 0;
        for (ItemStack s : inv.getStorageContents()) if (s != null && s.isSimilar(plain)) n += s.getAmount();
        return n;
    }

    private void sell(Player p, Entry en, int max) {
        if (!allowed(p)) return;
        int have = Math.min(count(p.getInventory(), en.m()), max);
        if (have <= 0) {
            Lang.msg(p, "shop.nothing", name(en.m()));
            Sfx.play(p, Sfx.ERROR, 0.7f, 1f);
            return;
        }
        // only sell as many as are actually worth something
        long pay = en.payout(have);
        if (pay <= 0) {
            Lang.msg(p, "shop.toofew", en.amount(), name(en.m()));
            return;
        }
        int n = (int) Math.min(have, (pay * en.amount() + en.sell() - 1) / en.sell());
        take(p.getInventory(), en.m(), n);
        plugin.addCoins(p, pay, Lang.t(p, "reason.shop"));
        Lang.msg(p, "shop.sold", n, name(en.m()), Text.fmt(pay));
    }

    /** Sells every sellable item in the main inventory (not armor or the off hand). */
    public void sellAll(Player p) {
        if (!allowed(p)) return;
        long total = 0;
        int items = 0;
        for (Entry en : BY_MATERIAL.values()) {
            int have = count(p.getInventory(), en.m());
            long pay = en.payout(have);
            if (pay <= 0) continue;
            int n = (int) Math.min(have, (pay * en.amount() + en.sell() - 1) / en.sell());
            take(p.getInventory(), en.m(), n);
            total += pay;
            items += n;
        }
        if (total == 0) {
            Lang.msg(p, "shop.sellall.none");
            Sfx.play(p, Sfx.ERROR, 0.7f, 1f);
            return;
        }
        plugin.addCoins(p, total, Lang.t(p, "reason.shop"));
        Lang.msg(p, "shop.sellall.done", items, Text.fmt(total));
    }

    /** /sell hand: the stack in the main hand. */
    public void sellHand(Player p) {
        if (!allowed(p)) return;
        ItemStack hand = p.getInventory().getItemInMainHand();
        Entry en = hand.getType().isAir() ? null : BY_MATERIAL.get(hand.getType());
        if (en == null || !hand.isSimilar(new ItemStack(hand.getType()))) {
            Lang.msg(p, "shop.cantsell");
            return;
        }
        long pay = en.payout(hand.getAmount());
        if (pay <= 0) {
            Lang.msg(p, "shop.toofew", en.amount(), name(en.m()));
            return;
        }
        int n = (int) Math.min(hand.getAmount(), (pay * en.amount() + en.sell() - 1) / en.sell());
        hand.setAmount(hand.getAmount() - n);
        p.getInventory().setItemInMainHand(hand.getAmount() > 0 ? hand : null);
        plugin.addCoins(p, pay, Lang.t(p, "reason.shop"));
        Lang.msg(p, "shop.sold", n, name(en.m()), Text.fmt(pay));
    }

    // ---------------------------------------------------------------- shopkeeper

    private void keepNpc() {
        if (npc != null && npc.isValid()) return;
        // behind the counter of the shop stall on the survival spawn
        Location at = plugin.sspawn().shopSpot();
        if (at == null) return;
        World w = at.getWorld();
        if (w == null || !w.isChunkLoaded(at.getBlockX() >> 4, at.getBlockZ() >> 4)) return;
        npc = w.spawn(at, Villager.class, v -> {
            v.setPersistent(false);
            v.addScoreboardTag(NPC_TAG);
            v.setAI(false);
            v.setInvulnerable(true);
            v.setSilent(true);
            v.setCollidable(false);
            v.setProfession(Villager.Profession.CARTOGRAPHER);
            v.customName(Text.mm("<gold><bold>SHOP • OBCHOD</bold> <gray>/shop"));
            v.setCustomNameVisible(true);
        });
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onNpcClick(PlayerInteractEntityEvent e) {
        if (!e.getRightClicked().getScoreboardTags().contains(NPC_TAG)) return;
        e.setCancelled(true);
        open(e.getPlayer());
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onNpcDamage(EntityDamageEvent e) {
        if (e.getEntity().getScoreboardTags().contains(NPC_TAG)) e.setCancelled(true);
    }
}
