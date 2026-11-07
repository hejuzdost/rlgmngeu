package eu.theredline.core;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;

import java.util.HashMap;
import java.util.Map;
import java.util.function.Consumer;

/** A chest GUI whose slots run code when clicked. Players can never take items out. */
public final class Menu implements InventoryHolder {
    private final Inventory inv;
    private final Map<Integer, Consumer<InventoryClickEvent>> actions = new HashMap<>();
    public Runnable onClose;

    public Menu(int rows, String title) {
        this(rows, title, PackArt.Theme.DEFAULT);
    }

    public Menu(int rows, String title, PackArt.Theme theme) {
        // menu titles are written dark for the light default panel; themed panels set their own title colour
        if (theme != PackArt.Theme.DEFAULT && backgrounds()) title = title.replaceAll("<dark_gray>", "");
        inv = Bukkit.createInventory(this, rows * 9, Text.mm(backgrounds() ? PackArt.panel(rows, theme) + theme.title + title : title));
    }

    /** A menu drawn in one of the themed panels (casino felt, shop wood, crates, tycoon, admin). */
    public static Menu themed(PackArt.Theme theme, int rows, String title) {
        return new Menu(rows, title, theme);
    }

    /** Menus show the drawn RLGMNG panel (resource-pack.menu-backgrounds, on by default). */
    public static boolean backgrounds() {
        RedlineCore pl = RedlineCore.get();
        return pl != null && pl.getConfig().getBoolean("resource-pack.menu-backgrounds", true);
    }

    @Override
    public Inventory getInventory() {
        return inv;
    }

    public Menu set(int slot, ItemStack item) {
        inv.setItem(slot, item);
        actions.remove(slot);
        return this;
    }

    public Menu set(int slot, ItemStack item, Consumer<InventoryClickEvent> action) {
        inv.setItem(slot, item);
        actions.put(slot, action);
        return this;
    }

    public Menu fill(Material pane) {
        ItemStack f = Items.filler(pane);
        for (int i = 0; i < inv.getSize(); i++) if (inv.getItem(i) == null) inv.setItem(i, f);
        return this;
    }

    public static final class Listen implements Listener {
        @EventHandler
        public void onClick(InventoryClickEvent e) {
            if (!(e.getView().getTopInventory().getHolder() instanceof Menu m)) return;
            e.setCancelled(true);
            if (e.getClickedInventory() != e.getView().getTopInventory()) return;
            Consumer<InventoryClickEvent> a = m.actions.get(e.getSlot());
            if (a == null) return;
            if (e.getWhoClicked() instanceof org.bukkit.entity.Player p) Sfx.play(p, Sfx.CLICK, 0.35f, 1f);
            a.accept(e);
        }

        @EventHandler
        public void onDrag(InventoryDragEvent e) {
            if (e.getView().getTopInventory().getHolder() instanceof Menu) e.setCancelled(true);
        }

        @EventHandler
        public void onClose(InventoryCloseEvent e) {
            if (e.getInventory().getHolder() instanceof Menu m && m.onClose != null) m.onClose.run();
        }
    }
}
