package eu.theredline.core;

import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;

import java.util.Arrays;
import java.util.List;

/** Item building and the hidden "rl item id" tag that identifies our special items. */
public final class Items {
    private static NamespacedKey KEY;

    private Items() {}

    static void init(Plugin plugin) {
        KEY = new NamespacedKey(plugin, "item");
    }

    public static ItemStack make(Material m, String name, List<String> lore) {
        ItemStack it = new ItemStack(m);
        ItemMeta meta = it.getItemMeta();
        meta.displayName(Text.item(name));
        if (lore != null && !lore.isEmpty()) meta.lore(lore.stream().map(Text::item).toList());
        meta.addItemFlags(ItemFlag.values());
        it.setItemMeta(meta);
        return it;
    }

    public static ItemStack make(Material m, String name, String... lore) {
        return make(m, name, Arrays.asList(lore));
    }

    public static ItemStack tag(ItemStack it, String id) {
        ItemMeta meta = it.getItemMeta();
        meta.getPersistentDataContainer().set(KEY, PersistentDataType.STRING, id);
        it.setItemMeta(meta);
        return it;
    }

    public static String tag(ItemStack it) {
        if (it == null || !it.hasItemMeta()) return null;
        return it.getItemMeta().getPersistentDataContainer().get(KEY, PersistentDataType.STRING);
    }

    public static ItemStack glow(ItemStack it) {
        ItemMeta meta = it.getItemMeta();
        meta.setEnchantmentGlintOverride(true);
        it.setItemMeta(meta);
        return it;
    }

    public static ItemStack unbreakable(ItemStack it) {
        ItemMeta meta = it.getItemMeta();
        meta.setUnbreakable(true);
        it.setItemMeta(meta);
        return it;
    }

    public static ItemStack filler(Material pane) {
        ItemStack it = new ItemStack(pane);
        ItemMeta meta = it.getItemMeta();
        meta.setHideTooltip(true);
        // the glass stays visible on the drawn menu panels too (players missed it)
        it.setItemMeta(meta);
        return it;
    }
}
