package eu.theredline.core;

import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerItemConsumeEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.PotionMeta;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Vector;

import java.time.Duration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;

/**
 * The casino bar: drinks and snacks for a few coins. Food fills you up; alcohol makes you drunk, a little more with
 * every glass: hiccups first, then you stagger and walk slower, now and then everything sways for a moment (short,
 * gentle waves - never a long spinning screen), and too much ends in a blackout: you wake up on a lounge sofa.
 * Drunkenness wears off by itself (one level per 45 s), water helps, and leaving the casino sobers you up at once.
 */
final class CasinoBar implements Listener {
    /** One thing on the menu: alcohol in levels (water takes some away), hunger it fills, a drink or food. */
    record Item(String id, Material mat, int color, int price, double alcohol, int food, boolean drink) {}

    static final List<Item> DRINKS = List.of(
            new Item("water", Material.POTION, 0x5EB8FF, 2, -2, 0, true),
            new Item("cola", Material.POTION, 0x3B1F0E, 5, 0, 2, true),
            new Item("coffee", Material.POTION, 0x4A2C17, 5, -1, 1, true),
            new Item("beer", Material.POTION, 0xE6A92A, 10, 1, 1, true),
            new Item("wine", Material.POTION, 0x7A0F2A, 15, 1.5, 1, true),
            new Item("cocktail", Material.POTION, 0xFF5FA2, 25, 2, 1, true),
            new Item("shot", Material.POTION, 0xE8E8E8, 20, 2.5, 0, true),
            new Item("whiskey", Material.POTION, 0x9A5B13, 30, 3, 0, true),
            new Item("champagne", Material.POTION, 0xF7E7A1, 50, 2, 1, true));
    static final List<Item> FOOD = List.of(
            new Item("popcorn", Material.COOKIE, 0, 3, 0, 0, false),
            new Item("fries", Material.BAKED_POTATO, 0, 6, 0, 0, false),
            new Item("hotdog", Material.COOKED_PORKCHOP, 0, 10, 0, 0, false),
            new Item("pizza", Material.PUMPKIN_PIE, 0, 10, 0, 0, false),
            new Item("burger", Material.COOKED_BEEF, 0, 12, 0, 0, false));

    private static final double BLACKOUT = 9;
    private final RedlineCore plugin;
    private final Casino casino;
    private final Random rnd = new Random();
    private final Map<UUID, Double> drunk = new HashMap<>();
    CasinoBar(RedlineCore plugin, Casino casino) {
        this.plugin = plugin;
        this.casino = casino;
    }

    void start() {
        Bukkit.getPluginManager().registerEvents(this, plugin);
        Bukkit.getScheduler().runTaskTimer(plugin, this::second, 20L, 20L);
    }

    private static Item find(String id) {
        for (Item i : DRINKS) if (i.id().equals(id)) return i;
        for (Item i : FOOD) if (i.id().equals(id)) return i;
        return null;
    }

    // ---------------------------------------------------------------- the menu

    void open(Player p) {
        Menu m = Menu.themed(PackArt.Theme.CASINO, 4, Lang.t(p, "casino.bar.title"));
        int slot = 9;
        for (Item i : DRINKS) {
            int s = slot++;
            m.set(s, icon(p, i), e -> buy(p, i));
        }
        slot = 20;
        for (Item i : FOOD) {
            int s = slot++;
            m.set(s, icon(p, i), e -> buy(p, i));
        }
        m.set(4, Items.make(Material.CLOCK, Lang.t(p, "casino.bar.state"), Lang.lines(p, "casino.bar.state.lore", meter(drunk.getOrDefault(p.getUniqueId(), 0d)))));
        m.set(31, Items.make(Material.BARRIER, Lang.t(p, "word.close")), e -> p.closeInventory());
        m.fill(Material.BLACK_STAINED_GLASS_PANE);
        p.openInventory(m.getInventory());
        p.playSound(p.getLocation(), Sound.BLOCK_CHAIN_PLACE, 0.6f, 1.6f);
    }

    private ItemStack icon(Player p, Item i) {
        List<String> lore = new java.util.ArrayList<>(Lang.lines(p, "casino.bar.d." + i.id()));
        lore.add("");
        if (i.alcohol() > 0) lore.add(Lang.t(p, "casino.bar.alcohol", "🍺".repeat((int) Math.ceil(i.alcohol()))));
        lore.add(Lang.t(p, "casino.bar.price", i.price()));
        lore.add(Lang.t(p, "casino.bar.click"));
        ItemStack it = item(p, i);
        var meta = it.getItemMeta();
        meta.lore(lore.stream().map(Text::item).toList());
        it.setItemMeta(meta);
        return it;
    }

    /** The thing itself: a coloured bottle or the food, always edible (the casino keeps you fed). */
    private ItemStack item(Player p, Item i) {
        ItemStack it = Items.make(i.mat(), Lang.t(p, "casino.bar.n." + i.id()));
        var meta = it.getItemMeta();
        if (meta instanceof PotionMeta pm) {
            pm.setColor(Color.fromRGB(i.color()));
            pm.setBasePotionType(null);
        }
        if (!i.drink()) {
            var food = meta.getFood();
            food.setCanAlwaysEat(true);
            meta.setFood(food);
        }
        it.setItemMeta(meta);
        return Items.tag(it, "casino_bar:" + i.id());
    }

    private void buy(Player p, Item i) {
        if (p.getInventory().firstEmpty() < 0) {
            Lang.msg(p, "casino.bar.full");
            return;
        }
        if (!plugin.takeCoins(p, i.price())) {
            Sfx.play(p, Sfx.ERROR, 0.6f, 1f);
            Lang.msg(p, "casino.bar.nocoins", i.price());
            return;
        }
        p.getInventory().addItem(item(p, i));
        p.playSound(p.getLocation(), i.drink() ? Sound.BLOCK_BREWING_STAND_BREW : Sound.ENTITY_ITEM_PICKUP, 0.6f, 1.4f);
        Sfx.play(p, Sfx.COIN, 0.5f, 1.3f);
        Lang.msg(p, "casino.bar.bought", Lang.t(p, "casino.bar.n." + i.id()), i.price());
        open(p);
    }

    // ---------------------------------------------------------------- drinking

    @EventHandler
    public void onConsume(PlayerItemConsumeEvent e) {
        String tag = Items.tag(e.getItem());
        if (tag == null || !tag.startsWith("casino_bar:")) return;
        Item i = find(tag.substring(11));
        if (i == null) return;
        Player p = e.getPlayer();
        if (i.drink()) {
            // no empty bottle left in your hand
            e.setReplacement(new ItemStack(Material.AIR));
            p.setFoodLevel(Math.min(20, p.getFoodLevel() + i.food() * 2));
        }
        if (i.alcohol() == 0) return;
        double before = drunk.getOrDefault(p.getUniqueId(), 0d), now = Math.max(0, before + i.alcohol());
        if (now <= 0) drunk.remove(p.getUniqueId());
        else drunk.put(p.getUniqueId(), now);
        p.sendActionBar(Text.mm(Lang.t(p, "casino.bar.level", meter(now))));
        if (i.alcohol() > 0 && (int) now > (int) before && now >= 3) Lang.msg(p, "casino.bar.stage." + Math.min(3, (int) now / 3));
    }

    /** A little bar of the level: ▮ per level up to the blackout. */
    private static String meter(double level) {
        int n = (int) Math.min(BLACKOUT, Math.round(level));
        String col = n >= 7 ? "<red>" : n >= 4 ? "<gold>" : "<green>";
        return col + "▮".repeat(n) + "<dark_gray>" + "▮".repeat((int) BLACKOUT - n);
    }

    private void second() {
        for (UUID u : new java.util.ArrayList<>(drunk.keySet())) {
            Player p = Bukkit.getPlayer(u);
            if (p == null || !casino.isCasino(p.getWorld())) {
                drunk.remove(u);
                continue;
            }
            double level = drunk.get(u) - 1 / 45.0;
            if (level <= 0) {
                drunk.remove(u);
                Lang.msg(p, "casino.bar.sober");
                continue;
            }
            drunk.put(u, level);
            if (level >= BLACKOUT) {
                blackout(p);
                continue;
            }
            // hiccups
            if (level >= 2 && rnd.nextInt(10) == 0) {
                p.playSound(p.getLocation(), Sound.ENTITY_PLAYER_BURP, 0.6f, 1.6f + rnd.nextFloat() * 0.3f);
                p.sendActionBar(Text.mm(Lang.t(p, "casino.bar.hic")));
            }
            // staggering: a small push sideways now and then
            if (level >= 3 && p.isOnGround() && rnd.nextInt(level >= 6 ? 3 : 5) == 0) {
                Vector side = p.getLocation().getDirection().setY(0).normalize().crossProduct(new Vector(0, 1, 0)).multiply((rnd.nextBoolean() ? 1 : -1) * (0.12 + level * 0.02));
                p.setVelocity(p.getVelocity().add(side));
            }
            if (level >= 4) p.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, 40, level >= 7 ? 1 : 0, true, false, false));
            // the world sways for a moment - short and rare, so it never makes anyone feel sick
            if (level >= 6 && rnd.nextInt(45) == 0) p.addPotionEffect(new PotionEffect(PotionEffectType.NAUSEA, 70, 0, true, false, false));
            if (level >= 7 && rnd.nextInt(30) == 0) p.addPotionEffect(new PotionEffect(PotionEffectType.DARKNESS, 60, 0, true, false, false));
        }
    }

    private void blackout(Player p) {
        drunk.put(p.getUniqueId(), 3d);
        p.addPotionEffect(new PotionEffect(PotionEffectType.BLINDNESS, 80, 0, true, false, false));
        p.showTitle(net.kyori.adventure.title.Title.title(Text.mm(Lang.t(p, "casino.bar.blackout.title")), Text.mm(Lang.t(p, "casino.bar.blackout.sub")),
                net.kyori.adventure.title.Title.Times.times(Duration.ofMillis(300), Duration.ofSeconds(3), Duration.ofMillis(800))));
        p.playSound(p.getLocation(), Sound.ENTITY_PLAYER_HURT, 0.6f, 0.6f);
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (!p.isOnline() || !casino.isCasino(p.getWorld())) return;
            Location to = casino.wakeUp();
            to.setYaw(rnd.nextFloat() * 360);
            p.teleport(to);
            p.getWorld().spawnParticle(Particle.CLOUD, to.clone().add(0, 1, 0), 10, 0.3, 0.3, 0.3, 0.01);
            Lang.msg(p, "casino.bar.wake");
        }, 40L);
    }

    void forget(Player p) {
        if (drunk.remove(p.getUniqueId()) == null) return;
        for (PotionEffectType t : new PotionEffectType[]{PotionEffectType.SLOWNESS, PotionEffectType.NAUSEA, PotionEffectType.DARKNESS, PotionEffectType.BLINDNESS}) {
            PotionEffect pe = p.getPotionEffect(t);
            if (pe != null && pe.isAmbient()) p.removePotionEffect(t);
        }
    }

    @EventHandler
    public void onWorld(PlayerChangedWorldEvent e) {
        if (!casino.isCasino(e.getPlayer().getWorld())) forget(e.getPlayer());
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        drunk.remove(e.getPlayer().getUniqueId());
    }
}
