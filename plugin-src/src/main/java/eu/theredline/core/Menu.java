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
    /** The buttons are part of the background's picture (see MenuLook): items over them are invisible, nothing is filled with glass. */
    private boolean drawn;
    /** Buttons get the pack's icons by what they are made of (see PackMenuIcons): only for menus of buttons. */
    private boolean auto;

    public Menu(int rows, String title) {
        this(rows, title, PackArt.Theme.DEFAULT);
    }

    public Menu(int rows, String title, PackArt.Theme theme) {
        // menu titles are written dark for the light default panel; themed panels set their own title colour
        if (theme != PackArt.Theme.DEFAULT && backgrounds()) title = title.replaceAll("<dark_gray>", "");
        inv = Bukkit.createInventory(this, rows * 9, Text.mm(backgrounds() ? PackArt.panel(rows, theme) + theme.title + title : title));
    }

    private Menu(String title, int rows) {
        inv = Bukkit.createInventory(this, rows * 9, Text.mm(title));
    }

    /** A menu with a background of its own: {@code title} is taken as it is, the picture's glyph is part of it. */
    static Menu drawn(int rows, String title) {
        return new Menu(title, rows);
    }

    /**
     * A menu with one of the drawn backgrounds of the lobby. Players without the pack get the same items in a plain
     * chest: {@link #card} and {@link #chip} put a single ordinary item there.
     */
    public static Menu look(org.bukkit.entity.Player p, MenuLook look, String title) {
        boolean drawn = backgrounds() && RedlineCore.get().pack().hasPack(p);
        Menu m = new Menu(drawn ? look.panel(Lang.of(p)) + "<white>" + title.replaceAll("</?dark_gray>", "") : title, look.rows);
        m.drawn = drawn;
        return m;
    }

    private static final org.bukkit.NamespacedKey BLANK = new org.bukkit.NamespacedKey("rlgmng", "blank");

    private static ItemStack modelled(ItemStack item, String model) {
        ItemStack it = item.clone();
        var meta = it.getItemMeta();
        meta.setItemModel(model == null ? BLANK : new org.bukkit.NamespacedKey("rlgmng", model));
        it.setItemMeta(meta);
        return it;
    }

    /** A big drawn button over {@code cols} x {@code rows} slots: the whole of it can be clicked. The amount shows in its corner, {@code chosen} puts a tick on it. */
    public Menu card(int slot, int cols, int rows, ItemStack item, boolean chosen, Consumer<InventoryClickEvent> action) {
        if (!drawn) return set(slot + (rows - 1) / 2 * 9 + cols / 2, chosen ? Items.glow(item) : item, action);
        for (int r = 0; r < rows; r++) for (int c = 0; c < cols; c++) {
            ItemStack one = modelled(item, chosen && r == 0 && c == cols - 1 ? "m_yes" : null);
            if (r != rows - 1 || c != cols - 1) one.setAmount(1);
            inv.setItem(slot + 9 * r + c, one);
            actions.put(slot + 9 * r + c, action);
        }
        return this;
    }

    public Menu card(int slot, int cols, int rows, ItemStack item, Consumer<InventoryClickEvent> action) {
        return card(slot, cols, rows, item, false, action);
    }

    /** A drawn button one row high: the item is its icon, the rest of it (its name) can be clicked too. */
    public Menu chip(int slot, int cols, ItemStack item, Consumer<InventoryClickEvent> action) {
        set(slot, item, action);
        if (drawn) for (int c = 1; c < cols; c++) {
            ItemStack one = modelled(item, null);
            one.setAmount(1);
            inv.setItem(slot + c, one);
            actions.put(slot + c, action);
        }
        return this;
    }

    /** The way back in the bottom left corner. */
    public Menu back(org.bukkit.entity.Player p, Runnable to) {
        return chip(inv.getSize() - 9, 2, Items.make(Material.ARROW, Lang.t(p, "word.back")), e -> to.run());
    }

    /** A progress bar over {@code n} slots; it is full only when {@code part} is 1 and never empty once something is done. */
    public Menu bar(int slot, int n, double part, String name, java.util.List<String> lore) {
        int full = part >= 1 ? n : part <= 0 ? 0 : Math.max(1, Math.min(n - 1, (int) Math.round(part * n)));
        for (int i = 0; i < n; i++) {
            ItemStack it = Items.make(i < full ? Material.LIME_STAINED_GLASS_PANE : Material.GRAY_STAINED_GLASS_PANE, name, lore);
            set(slot + i, drawn ? modelled(it, i < full ? "ui_bar_on" : "ui_bar_off") : it);
        }
        return this;
    }

    /** A menu drawn in one of the themed panels (felt, shop wood, crates, tycoon, admin). */
    public static Menu themed(PackArt.Theme theme, int rows, String title) {
        return new Menu(rows, title, theme);
    }

    /** This menu's buttons get the pack's icons (a bed is BedWars, a clock the time...). Not for menus showing cosmetics or blocks as they are. */
    public Menu icons() {
        auto = true;
        return this;
    }

    private ItemStack auto(ItemStack item) {
        if (!auto || item == null) return item;
        String id = PackMenuIcons.ui(item.getType());
        return id == null ? item : PackMenuIcons.with(item, id);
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

    /** "Back" and "Close" in any language, as they are named. */
    private static final java.util.Set<String> BACK = java.util.Set.of("Zpět", "Back"), CLOSE = java.util.Set.of("Zavřít", "Close");

    /** The back arrow and the close barrier of every menu look the same: the pack's own icons. */
    private static ItemStack icon(ItemStack item) {
        if (item == null || (item.getType() != Material.ARROW && item.getType() != Material.BARRIER) || !item.hasItemMeta()) return item;
        var meta = item.getItemMeta();
        if (meta.hasItemModel() || meta.displayName() == null) return item;
        String name = net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer.plainText().serialize(meta.displayName()).trim();
        String model = item.getType() == Material.ARROW && BACK.contains(name) ? "menu_back" : item.getType() == Material.BARRIER && CLOSE.contains(name) ? "lobby_leave" : null;
        if (model == null) return item;
        meta.setItemModel(new org.bukkit.NamespacedKey("rlgmng", model));
        item.setItemMeta(meta);
        return item;
    }

    public Menu set(int slot, ItemStack item) {
        inv.setItem(slot, auto(icon(item)));
        actions.remove(slot);
        return this;
    }

    public Menu set(int slot, ItemStack item, Consumer<InventoryClickEvent> action) {
        inv.setItem(slot, auto(icon(item)));
        actions.put(slot, action);
        return this;
    }

    public Menu fill(Material pane) {
        if (drawn) return this;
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
