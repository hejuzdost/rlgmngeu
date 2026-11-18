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

    /**
     * The resource pack's icon for each kind of item that appears in many places (leaving, the wardrobe, the
     * lobby's items, the victory show, parkour...): tagging an item gives it the icon, wherever it is made.
     */
    private static final java.util.Map<String, String> ICONS = new java.util.HashMap<>();

    static {
        for (String t : new String[]{"to_lobby", "duels_hub", "dis_leave", "vic_lobby", "pk_leave", "rf_leave", "tw_lobby", "spb_ed_leave"}) ICONS.put(t, "duels_lobby");
        for (String t : new String[]{"leave", "duels_leave", "dev_off", "duty_off"}) ICONS.put(t, "lobby_leave");
        for (String t : new String[]{"dis_shop", "spy_shop", "spy_pshop", "bw_npc"}) ICONS.put(t, "gl_bwshop");
        for (String t : new String[]{"duels_stats", "tw_stats"}) ICONS.put(t, "duels_stats");
        for (String t : new String[]{"menu", "duty_players", "dev_worlds"}) ICONS.put(t, "lobby_menu");
        for (String t : new String[]{"inv_help", "tw_help"}) ICONS.put(t, "inv_help");
        ICONS.put("wardrobe", "lobby_wardrobe");
        ICONS.put("quests", "lobby_quests");
        ICONS.put("vip_info", "lobby_vip");
        ICONS.put("boost_menu", "lobby_boost");
        ICONS.put("map_vote", "gl_vote");
        ICONS.put("role_pass", "gl_rolepass");
        ICONS.put("spy_role", "gl_spy");
        ICONS.put("inv_settings", "inv_settings");
        ICONS.put("inv_party", "inv_party");
        ICONS.put("inv_skin", "inv_skin");
        ICONS.put("vic_again", "play_again");
        ICONS.put("pk_restart", "restart");
        ICONS.put("pk_cp", "checkpoint");
    }

    public static ItemStack tag(ItemStack it, String id) {
        ItemMeta meta = it.getItemMeta();
        meta.getPersistentDataContainer().set(KEY, PersistentDataType.STRING, id);
        String icon = ICONS.get(id);
        if (icon != null && !meta.hasItemModel()) meta.setItemModel(new org.bukkit.NamespacedKey("rlgmng", icon));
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
