package eu.theredline.core;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

/**
 * The survival marketplace: players list items for coins (/market sell <price>), others buy them
 * in the /market menu. The seller gets the price minus a 5 % fee, even while offline. Listings last
 * 48 hours; unsold or cancelled items wait in "My items" until collected.
 */
public final class Market {
    private static final long DURATION = 48 * 3600_000L;
    private static final int FEE_PERCENT = 5, PAGE = 45;

    private static final class Listing {
        UUID id, seller;
        String sellerName;
        ItemStack item;
        long price, until;
        boolean returned; // expired/cancelled, waiting for the seller to collect
    }

    private final RedlineCore plugin;
    private final File file;
    private final List<Listing> listings = new ArrayList<>();

    public Market(RedlineCore plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "survival/market.yml");
    }

    public void load() {
        YamlConfiguration y = YamlConfiguration.loadConfiguration(file);
        for (String k : y.getKeys(false)) {
            ConfigurationSection s = y.getConfigurationSection(k);
            if (s == null) continue;
            try {
                Listing l = new Listing();
                l.id = UUID.fromString(k);
                l.seller = UUID.fromString(s.getString("seller"));
                l.sellerName = s.getString("seller-name", "?");
                l.item = ItemStack.deserializeBytes(Base64.getDecoder().decode(s.getString("item")));
                l.price = s.getLong("price");
                l.until = s.getLong("until");
                l.returned = s.getBoolean("returned");
                listings.add(l);
            } catch (RuntimeException e) {
                plugin.getLogger().warning("Skipping a broken market listing " + k + ": " + e.getMessage());
            }
        }
    }

    private void save() {
        YamlConfiguration y = new YamlConfiguration();
        for (Listing l : listings) {
            String k = l.id.toString() + ".";
            y.set(k + "seller", l.seller.toString());
            y.set(k + "seller-name", l.sellerName);
            y.set(k + "item", Base64.getEncoder().encodeToString(l.item.serializeAsBytes()));
            y.set(k + "price", l.price);
            y.set(k + "until", l.until);
            y.set(k + "returned", l.returned);
        }
        try {
            file.getParentFile().mkdirs();
            y.save(file);
        } catch (IOException e) {
            plugin.getLogger().warning("Could not save market.yml: " + e.getMessage());
        }
    }

    private void expire() {
        long now = System.currentTimeMillis();
        boolean changed = false;
        for (Listing l : listings) if (!l.returned && l.until < now) { l.returned = true; changed = true; }
        if (changed) save();
    }

    private List<Listing> active() {
        expire();
        return listings.stream().filter(l -> !l.returned).sorted(Comparator.comparingLong(l -> -l.until)).toList();
    }

    private int maxListings(Player p) {
        if (Rank.level(p) >= Rank.STAFF) return 20;
        return switch (Rank.of(p)) {
            case VIP -> 8;
            case VIP_PLUS, YOUTUBER, STREAMER -> 12;
            default -> 5;
        };
    }

    private boolean allowed(Player p) {
        if (plugin.survival().isBubble(p.getWorld())) {
            Lang.msg(p, "bub.noshop");
            return false;
        }
        if (!plugin.survival().isSurvival(p.getWorld())) {
            Lang.msg(p, "claim.onlysurvival");
            return false;
        }
        if (p.getGameMode() != org.bukkit.GameMode.SURVIVAL) {
            Lang.msg(p, "shop.gamemode");
            return false;
        }
        return true;
    }

    // ---------------------------------------------------------------- commands

    /** /market, /market sell <price>, /market mine */
    public void command(Player p, String[] args) {
        if (!allowed(p)) return;
        if (args.length >= 2 && args[0].equalsIgnoreCase("sell")) sell(p, args[1]);
        else if (args.length >= 1 && (args[0].equalsIgnoreCase("mine") || args[0].equalsIgnoreCase("moje"))) mine(p);
        else if (args.length >= 1 && args[0].equalsIgnoreCase("sell")) Lang.msg(p, "market.usage");
        else browse(p, 0);
    }

    private void sell(Player p, String priceText) {
        long price;
        try {
            price = Long.parseLong(priceText);
        } catch (NumberFormatException e) {
            Lang.msg(p, "cmd.nan", priceText);
            return;
        }
        if (price < 1 || price > 10_000_000) {
            Lang.msg(p, "market.badprice");
            return;
        }
        ItemStack hand = p.getInventory().getItemInMainHand();
        if (hand.getType().isAir()) {
            Lang.msg(p, "market.emptyhand");
            return;
        }
        long mine = listings.stream().filter(l -> l.seller.equals(p.getUniqueId())).count();
        if (mine >= maxListings(p)) {
            Lang.msg(p, "market.limit", maxListings(p));
            return;
        }
        Listing l = new Listing();
        l.id = UUID.randomUUID();
        l.seller = p.getUniqueId();
        l.sellerName = p.getName();
        l.item = hand.clone();
        l.price = price;
        l.until = System.currentTimeMillis() + DURATION;
        listings.add(l);
        p.getInventory().setItemInMainHand(null);
        save();
        Lang.msg(p, "market.listed", l.item.getAmount(), "<lang:" + l.item.getType().translationKey() + ">", Text.fmt(price));
    }

    private ItemStack icon(Player viewer, Listing l, String loreKey) {
        ItemStack it = l.item.clone();
        ItemMeta meta = it.getItemMeta();
        List<net.kyori.adventure.text.Component> lore = new ArrayList<>(meta.hasLore() ? meta.lore() : List.of());
        long left = Math.max(0, l.until - System.currentTimeMillis()) / 60_000;
        for (String line : Lang.lines(viewer, loreKey, Text.fmt(l.price), l.sellerName, (left / 60) + "h " + (left % 60) + "m")) lore.add(Text.item(line));
        meta.lore(lore);
        it.setItemMeta(meta);
        return it;
    }

    public void browse(Player p, int page) {
        List<Listing> all = active();
        int pages = Math.max(1, (all.size() + PAGE - 1) / PAGE);
        int pg = Math.max(0, Math.min(page, pages - 1));
        Menu m = Menu.paint(p, PackArt.Theme.SHOP, 6, Lang.t(p, "market.title", pg + 1, pages));
        for (int i = 0; i < PAGE && pg * PAGE + i < all.size(); i++) {
            Listing l = all.get(pg * PAGE + i);
            boolean own = l.seller.equals(p.getUniqueId());
            m.set(i, icon(p, l, own ? "market.lore.own" : "market.lore"), e -> {
                if (own) {
                    cancel(p, l);
                    browse(p, pg);
                } else confirm(p, l, pg);
            });
        }
        if (pg > 0) m.set(45, Items.make(Material.ARROW, Lang.t(p, "market.prev")), e -> browse(p, pg - 1));
        m.set(48, Items.make(Material.GOLD_INGOT, Lang.t(p, "shop.balance", Text.fmt(plugin.data(p).coins))));
        m.set(49, Items.make(Material.CHEST, Lang.t(p, "market.mine"), Lang.lines(p, "market.mine.lore")), e -> mine(p));
        m.set(50, Items.make(Material.OAK_SIGN, Lang.t(p, "market.help"), Lang.lines(p, "market.help.lore", FEE_PERCENT)));
        if (pg < pages - 1) m.set(53, Items.make(Material.ARROW, Lang.t(p, "market.next")), e -> browse(p, pg + 1));
        m.fill(Material.BLACK_STAINED_GLASS_PANE);
        p.openInventory(m.getInventory());
    }

    private void confirm(Player p, Listing l, int page) {
        Menu m = Menu.paint(p, PackArt.Theme.SHOP, 3, Lang.t(p, "market.confirm.title", Text.fmt(l.price)));
        m.label(13, l.item.getAmount() + " KS|~" + Text.fmt(l.price) + " ¤", l.item.getAmount() + " PCS|~" + Text.fmt(l.price) + " ¤");
        m.set(13, icon(p, l, "market.lore"));
        m.set(11, Items.make(Material.LIME_CONCRETE, Lang.t(p, "market.confirm.yes", Text.fmt(l.price))), e -> {
            buy(p, l);
            browse(p, page);
        });
        m.set(15, Items.make(Material.RED_CONCRETE, Lang.t(p, "market.confirm.no")), e -> browse(p, page));
        m.fill(Material.GRAY_STAINED_GLASS_PANE);
        p.openInventory(m.getInventory());
    }

    private void buy(Player p, Listing l) {
        if (!allowed(p)) return;
        if (!listings.contains(l) || l.returned || l.until < System.currentTimeMillis()) {
            Lang.msg(p, "market.gone");
            return;
        }
        if (!plugin.canTransfer(p)) return;
        if (p.getInventory().firstEmpty() < 0) {
            Lang.msg(p, "shop.full");
            return;
        }
        if (!plugin.takeCoins(p, l.price)) {
            Lang.msg(p, "shop.nomoney", Text.fmt(l.price), Text.fmt(plugin.data(p).coins));
            return;
        }
        listings.remove(l);
        p.getInventory().addItem(l.item.clone());
        PlayerData seller = plugin.dataStore().get(l.seller);
        // VIP and VIP+ sell without the fee
        long earned = Vip.tier(seller) >= 1 ? l.price : l.price - l.price * FEE_PERCENT / 100;
        seller.coins += earned;
        plugin.economy().gain(seller.name, earned, "Prodej na trhu");
        plugin.dataStore().markDirty();
        save();
        String what = l.item.getAmount() + "x <lang:" + l.item.getType().translationKey() + ">";
        Lang.msg(p, "market.bought", what, Text.fmt(l.price), l.sellerName);
        Player sp = Bukkit.getPlayer(l.seller);
        if (sp != null) {
            Lang.msg(sp, "market.sold", what, p.getName(), Text.fmt(earned));
            plugin.lobby().refreshSidebar(sp);
        }
    }

    private void cancel(Player p, Listing l) {
        if (!listings.contains(l) || l.returned) return;
        l.returned = true;
        save();
        Lang.msg(p, "market.cancelled");
    }

    /** Your active listings and the items waiting for you. */
    private void mine(Player p) {
        expire();
        Menu m = Menu.paint(p, PackArt.Theme.SHOP, 6, Lang.t(p, "market.mine"));
        int slot = 0;
        for (Listing l : new ArrayList<>(listings)) {
            if (!l.seller.equals(p.getUniqueId()) || slot >= 45) continue;
            if (l.returned) {
                m.set(slot++, icon(p, l, "market.lore.collect"), e -> {
                    if (!listings.contains(l)) return;
                    if (p.getInventory().firstEmpty() < 0) {
                        Lang.msg(p, "shop.full");
                        return;
                    }
                    listings.remove(l);
                    p.getInventory().addItem(l.item.clone());
                    save();
                    mine(p);
                });
            } else {
                m.set(slot++, icon(p, l, "market.lore.own"), e -> {
                    cancel(p, l);
                    mine(p);
                });
            }
        }
        if (slot == 0) m.set(22, Menu.none(Lang.t(p, "market.mine.empty")));
        m.set(49, Items.make(Material.ARROW, Lang.t(p, "word.back")), e -> browse(p, 0));
        m.fill(Material.BLACK_STAINED_GLASS_PANE);
        p.openInventory(m.getInventory());
    }

    /** A player's UUID changed: their listings follow them. */
    public void migrate(UUID from, UUID to) {
        boolean changed = false;
        for (Listing l : listings) if (l.seller.equals(from)) { l.seller = to; changed = true; }
        if (changed) save();
    }
}
