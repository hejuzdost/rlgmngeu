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
    /** Made when the menu is first opened: only then is it known what to paint under it. */
    private Inventory inv;
    private int rows;
    private final String title;
    /** What is in the menu and what is painted under it, until it is opened; null for menus that have their picture from the start. */
    private java.util.TreeMap<Integer, ItemStack> items;
    private final java.util.List<Consumer<MenuPaint>> paint = new java.util.ArrayList<>();
    /** Slots something is painted under, and where the buttons went when the menu laid itself out (see {@link #arrange}). */
    private final java.util.Set<Integer> covered = new java.util.HashSet<>();
    private Map<Integer, Integer> moved;
    private final PackArt.Theme theme;
    private Lang.Language lang;
    private boolean own, still;
    private int accent;
    private final Map<Integer, Consumer<InventoryClickEvent>> actions = new HashMap<>();
    public Runnable onClose;
    /** A click on the player's own inventory under the menu (nothing moves); null: nothing happens. */
    public Consumer<InventoryClickEvent> onOwn;
    /** The buttons are part of the background's picture (see MenuLook): items over them are invisible, nothing is filled with glass. */
    private boolean drawn;
    /** Buttons get the pack's icons by what they are made of (see PackMenuIcons): only for menus of buttons. */
    private boolean auto;

    public Menu(int rows, String title) {
        this(rows, title, PackArt.Theme.DEFAULT);
    }

    public Menu(int rows, String title, PackArt.Theme theme) {
        this(rows, title, theme, backgrounds(), null);
    }

    private Menu(int rows, String title, PackArt.Theme theme, boolean painted, Lang.Language lang) {
        this.rows = rows;
        this.title = title;
        this.theme = theme;
        this.lang = lang;
        accent = switch (theme) { case SHOP, TYCOON, CASINO -> MenuPaint.GOLD; case CRATE -> MenuPaint.PURPLE; case ADMIN -> MenuPaint.RED; default -> MenuPaint.BLUE; };
        if (painted) {
            items = new java.util.TreeMap<>();
            drawn = true;
        } else inv = Bukkit.createInventory(this, rows * 9, Text.mm(title));
    }

    /**
     * A menu whose picture is painted while it opens ({@link MenuPaint}): {@link #tag}, {@link #button}, {@link #big} and
     * {@link #wells} say what is where. A menu that says nothing lays its buttons out by itself. Without the pack it is a
     * plain chest with the same items.
     */
    public static Menu paint(org.bukkit.entity.Player p, PackArt.Theme theme, int rows, String title) {
        return new Menu(rows, title, theme, backgrounds() && RedlineCore.get().pack().hasPack(p), Lang.of(p));
    }

    /** Whether this player's menus are painted (they have the pack), or plain chests. */
    public static boolean painted(org.bukkit.entity.Player p) {
        return backgrounds() && RedlineCore.get().pack().hasPack(p);
    }

    public static Menu paint(org.bukkit.entity.Player p, int rows, String title) {
        return paint(p, PackArt.Theme.DEFAULT, rows, title);
    }

    private Menu(String title, int rows) {
        this.title = title;
        this.rows = rows;
        theme = PackArt.Theme.DEFAULT;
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
            put(slot + 9 * r + c, one);
            act(slot + 9 * r + c, action);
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
            put(slot + c, one);
            act(slot + c, action);
        }
        return this;
    }

    /** The way back in the bottom left corner. */
    public Menu back(org.bukkit.entity.Player p, Runnable to) {
        ItemStack it = Items.make(Material.ARROW, Lang.t(p, "word.back"));
        return items != null ? button(rows * 9 - 9, 2, MenuPaint.GREY, it, e -> to.run()) : chip(rows * 9 - 9, 2, it, e -> to.run());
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
        if (inv == null) build();
        return inv;
    }

    private void put(int slot, ItemStack it) {
        // black and grey glass was the empty space of puzzles: they have drawn slots now
        if (still && it != null && (it.getType() == Material.BLACK_STAINED_GLASS_PANE || it.getType() == Material.GRAY_STAINED_GLASS_PANE) && filling(it)) it = null;
        if (inv == null) {
            if (it == null) items.remove(slot);
            else items.put(slot, it);
            return;
        }
        int at = moved == null ? slot : moved.getOrDefault(slot, -1);
        if (at >= 0 && at < inv.getSize()) inv.setItem(at, it);
    }

    private void act(int slot, Consumer<InventoryClickEvent> action) {
        // only an open menu is told about its old slots
        if (moved != null && inv != null) slot = moved.getOrDefault(slot, -1);
        if (action == null) actions.remove(slot);
        else actions.put(slot, action);
    }

    // ---------------------------------------------------------------- painting

    private String tr(String cs, String en) {
        return lang == Lang.Language.EN ? en : cs;
    }

    private Menu under(int slot, int cols, int rows, Consumer<MenuPaint> what) {
        own = true;
        for (int r = 0; r < rows; r++) for (int c = 0; c < cols; c++) covered.add(slot + 9 * r + c);
        paint.add(what);
        return this;
    }

    /** The colour of the slots nobody says anything about. */
    public Menu accent(int colour) {
        accent = colour;
        return this;
    }

    /** Everything stays where it is put: the menu only gets slots drawn under its items (puzzles, lists, grids). */
    public Menu still() {
        still = items != null;
        return this;
    }

    /** {@code n} drawn slots from {@code slot} on. */
    public Menu wells(int colour, int slot, int n) {
        if (items != null) for (int k = 0; k < n; k++) {
            int s = slot + k;
            under(s, 1, 1, c -> c.well(s, colour));
        }
        return this;
    }

    /** The name of a row over two slots. */
    public Menu tag(int slot, int colour, String cs, String en) {
        return tag(slot, 1, colour, cs, en);
    }

    /** The name of a block of rows. */
    public Menu tag(int slot, int rows, int colour, String cs, String en) {
        return items == null ? this : under(slot, 2, rows, c -> c.tag(slot, rows, colour, tr(cs, en)));
    }

    /** A button one row high with the item in front of its name. */
    public Menu button(int slot, int cols, int colour, ItemStack item, Consumer<InventoryClickEvent> action) {
        return button(slot, cols, colour, item, null, null, action);
    }

    /** The same with a shorter name than the item's own ('|' starts the second line, '~' a softer colour). */
    public Menu button(int slot, int cols, int colour, ItemStack item, String cs, String en, Consumer<InventoryClickEvent> action) {
        chip(slot, cols, item, action);
        if (items == null) return this;
        String text = cs == null ? name(item) : tr(cs, en);
        return under(slot, cols, 1, c -> c.chip(slot, cols, colour, text));
    }

    /** The name of a row that says more about it when pointed at. */
    public Menu head(int slot, int colour, ItemStack item, String cs, String en) {
        return head(slot, colour, item, cs, en, null);
    }

    public Menu head(int slot, int colour, ItemStack item, String cs, String en, Consumer<InventoryClickEvent> action) {
        if (items == null) return set(slot, item, action);
        for (int c = 0; c < 2; c++) {
            put(slot + c, modelled(item, null));
            act(slot + c, action);
        }
        return tag(slot, colour, cs, en);
    }

    /** One of the names in the bottom row that lead to the other pages of a menu; {@code here}: the open one. The rest of the menu still lays itself out. */
    public Menu foot(int slot, boolean here, ItemStack item, String cs, String en, Consumer<InventoryClickEvent> action) {
        if (items == null) return set(slot + 1, here ? Items.glow(item) : item, action);
        tabs.add(new Object[]{here, item, tr(cs, en), action});
        return this;
    }

    private final java.util.List<Object[]> tabs = new java.util.ArrayList<>();

    /** The way out in the bottom left corner. */
    public Menu close(org.bukkit.entity.Player p) {
        ItemStack it = Items.make(Material.BARRIER, Lang.t(p, "word.close"));
        return button(rows * 9 - 9, 3, MenuPaint.GREY, it, "ZAVŘÍT", "CLOSE", e -> p.closeInventory());
    }

    /** A big button with a picture ({@link MenuPaint#ART}); cols 0 and -1 are the left and the right half of the menu. Without a picture the item itself is in its middle. */
    public Menu big(int slot, int cols, int rows, int colour, String art, ItemStack item, Consumer<InventoryClickEvent> action) {
        return big(slot, cols, rows, colour, art, item, null, null, action);
    }

    public Menu big(int slot, int cols, int rows, int colour, String art, ItemStack item, String cs, String en, Consumer<InventoryClickEvent> action) {
        int slots = cols > 0 ? cols : 4;
        card(slot, slots, rows, item, action);
        if (items == null) return this;
        if (art == null) put(slot + (rows - 1) / 2 * 9 + slots / 2, auto(item));
        String text = cs == null ? name(item) : tr(cs, en);
        return under(slot, slots, rows, c -> c.card(slot, cols, rows, colour, art, text));
    }

    /** A wide button of two rows: a big picture on the left, the name and a softer text next to it. */
    public Menu tile(int slot, int cols, int colour, ItemStack item, Consumer<InventoryClickEvent> action) {
        return tile(slot, cols, colour, null, item, null, null, null, action);
    }

    /** The same with a picture and a name of its own and what stands under it (each may be null). */
    public Menu tile(int slot, int cols, int colour, String art, ItemStack item, String cs, String en, String sub, Consumer<InventoryClickEvent> action) {
        int slots = cols > 0 ? cols : 4;
        card(slot, slots, 2, item, action);
        if (items == null) return this;
        String pic = art == null ? MenuPaint.art(item) : art, text = cs == null ? name(item) : tr(cs, en), more = sub == null ? hint(item, MenuPaint.room(cols)) : sub;
        if (pic == null) put(slot, auto(item));
        return under(slot, slots, 2, c -> c.tile(slot, cols, colour, pic, text, more));
    }

    /** The first line under an item's name if it fits next to a picture. */
    private static String hint(ItemStack it, int w) {
        var meta = it.getItemMeta();
        if (meta == null || !meta.hasLore()) return "";
        for (var l : meta.lore()) {
            String s = MenuPaint.clean(net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer.plainText().serialize(l)).replace("|", " ").replace("~", "");
            if (s.isBlank()) continue;
            return MenuPaint.fits(s, w) ? s : "";
        }
        return "";
    }

    /** A progress bar with its groove. */
    public Menu meter(int slot, int n, double part, ItemStack like) {
        var meta = like.getItemMeta();
        bar(slot, n, part, " ", java.util.List.of());
        for (int k = 0; k < n; k++) {
            ItemStack it = items == null ? inv.getItem(slot + k) : items.get(slot + k);
            var m = it.getItemMeta();
            m.displayName(meta.displayName());
            m.lore(meta.lore());
            it.setItemMeta(m);
            put(slot + k, it);
        }
        return items == null ? this : under(slot, n, 1, c -> c.track(slot, n));
    }

    private static String name(ItemStack it) {
        var meta = it == null ? null : it.getItemMeta();
        if (meta == null) return "";
        var n = meta.hasDisplayName() ? meta.displayName() : null;
        return n == null ? "" : net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer.plainText().serialize(n);
    }

    /** Glass that only fills the space: never shown on a painted menu. */
    private static boolean filling(ItemStack it) {
        return it.getType().name().endsWith("GLASS_PANE") && name(it).isBlank() && !it.getItemMeta().hasItemModel() && (!it.getItemMeta().hasLore());
    }

    /** "Nothing here": an item that only says so. */
    public static ItemStack none(String text) {
        return PackIcons.model(Items.make(Material.PAPER, text), "ui_none");
    }

    /** Shorter words for the button made of the item in {@code slot} ('|' starts the second line, '~' a softer colour). */
    public Menu label(int slot, String text) {
        labels.put(slot, text);
        return this;
    }

    public Menu label(int slot, String cs, String en) {
        return label(slot, tr(cs, en));
    }

    private final Map<Integer, String> labels = new HashMap<>();

    /** Grey dye was the sign of what is locked or missing, a barrier of what is taken off, lime dye of what is done: painted menus have pictures for it. */
    private static void sign(ItemStack it) {
        String model = switch (it.getType()) { case GRAY_DYE -> "ui_lock"; case BARRIER -> "m_no"; case LIME_DYE -> name(it).contains("✔") ? "m_yes" : null; default -> null; };
        if (model == null) return;
        var meta = it.getItemMeta();
        if (meta.hasItemModel()) return;
        meta.setItemModel(new org.bukkit.NamespacedKey("rlgmng", model));
        it.setItemMeta(meta);
    }

    /** Yes is green, no is red, locked is grey, whatever row it is in. */
    private static int tone(ItemStack it, int other) {
        return switch (it.getType()) {
            case LIME_CONCRETE, LIME_DYE -> MenuPaint.GREEN;
            case RED_CONCRETE, BARRIER, TNT -> MenuPaint.RED;
            case GRAY_DYE -> MenuPaint.GREY;
            default -> other;
        };
    }

    /** Buttons that have no place in the finished layout: always none (tools/menu-check). */
    int lost;

    private void build() {
        if (!still) {
            items.values().removeIf(Menu::filling);
            items.values().forEach(Menu::sign);
        }
        java.util.Set<Object> before = new java.util.HashSet<>(actions.values());
        if (!own && !still) arrange();
        if (!tabs.isEmpty()) {
            // the names of the pages, two slots each; the last one takes what is left
            int row = rows++ * 9;
            for (int k = 0; k < tabs.size(); k++) {
                Object[] t = tabs.get(k);
                int s = row + 2 * k, cols = k == tabs.size() - 1 ? 9 - 2 * k : 2, colour = (boolean) t[0] ? accent : MenuPaint.GREY;
                @SuppressWarnings("unchecked") Consumer<InventoryClickEvent> action = (Consumer<InventoryClickEvent>) t[3];
                for (int c = 0; c < cols; c++) {
                    items.put(s + c, modelled((ItemStack) t[1], null));
                    actions.put(s + c, action);
                }
                under(s, cols, 1, c -> c.plain(s, cols, colour, (String) t[2]));
            }
        }
        for (int s : items.keySet()) if (!covered.contains(s) && s < rows * 9) paint.add(0, c -> c.well(s, accent));
        before.removeAll(new java.util.HashSet<>(actions.values()));
        lost = before.size();
        MenuPaint c = new MenuPaint(rows, theme == PackArt.Theme.TYCOON);
        for (Consumer<MenuPaint> x : paint) x.accept(c);
        inv = Bukkit.createInventory(this, rows * 9, c.done(Text.mm("<white>" + light(title))));
        items.forEach((s, it) -> { if (s < rows * 9) inv.setItem(s, it); });
        items = null;
        paint.clear();
    }

    /** Titles were written dark for the light panels of old. */
    static String light(String t) {
        return t.replaceAll("</?dark_gray>|</?black>", "").replace("dark_red", "red").replace("dark_green", "green").replace("dark_blue", "blue").replace("dark_purple", "light_purple").replace("dark_aqua", "aqua");
    }

    /** One button of a menu that lays itself out. */
    private record Btn(int slot, ItemStack item, Consumer<InventoryClickEvent> action) {}

    /**
     * Turns loose items into buttons with their names, as big as there is room for: one to six get a big picture, more
     * are lines of up to three. The way back goes to the bottom left corner and the menu gets only as many rows as it
     * needs. Menus with too many items for that (lists, grids) stay grids, without the empty rows.
     */
    private void arrange() {
        java.util.List<java.util.List<Btn>> lines = new java.util.ArrayList<>();
        java.util.List<Btn> foot = new java.util.ArrayList<>();
        int all = 0, bare = 0;
        for (int r = 0; r < rows; r++) {
            java.util.List<Btn> l = new java.util.ArrayList<>();
            for (var e : items.subMap(r * 9, r * 9 + 9).entrySet()) {
                Btn b = new Btn(e.getKey(), e.getValue(), actions.get(e.getKey()));
                String n = name(b.item).trim();
                if (n.isEmpty() && !labels.containsKey(b.slot)) bare++;
                if (foot(b.item)) foot.add(b);
                else l.add(b);
            }
            all += l.size();
            if (!l.isEmpty()) lines.add(l);
        }
        items.clear();
        actions.clear();
        moved = new HashMap<>();
        own = true;
        int[] cycle = java.util.stream.IntStream.concat(java.util.stream.IntStream.of(accent), java.util.stream.IntStream.of(MenuPaint.BLUE, MenuPaint.GREEN, MenuPaint.ORANGE, MenuPaint.PURPLE, MenuPaint.TEAL, MenuPaint.RED).filter(c -> c != accent)).toArray();
        if (all == 0) {
            wide(0, 9, MenuPaint.GREY, none(tr("<gray>Zatím tu nic není", "<gray>Nothing here yet")), null, tr("ZATÍM TU NIC NENÍ", "NOTHING HERE YET"));
            footer(foot, java.util.List.of(), 1);
            return;
        }
        // a line that only tells something stays a line on top
        Btn head = lines.size() > 1 && lines.get(0).size() == 1 && lines.get(0).get(0).action == null ? lines.remove(0).get(0) : null;
        // next to the way back there is room for what stood in the same row
        java.util.List<Btn> more = java.util.List.of();
        if (!foot.isEmpty() && lines.size() > 1 && lines.stream().mapToInt(java.util.List::size).sum() > 6) {
            java.util.List<Btn> l = lines.get(lines.size() - 1);
            if (l.size() <= 2 && l.get(0).slot / 9 == foot.get(0).slot / 9) more = lines.remove(lines.size() - 1);
        }
        java.util.List<Btn> pool = lines.stream().flatMap(java.util.List::stream).toList();
        int top = head == null ? 0 : 1, n = pool.size(), room = 6 - top - (foot.isEmpty() && tabs.isEmpty() ? 0 : 1);
        boolean drawable = pool.stream().allMatch(b -> MenuPaint.art(b.item) != null);
        java.util.List<Object[]> plan = new java.util.ArrayList<>();
        if (bare == 0) {
            if (n == 1 && drawable) plan.add(new Object[]{pool.get(0), top * 9, 9, 2, cycle[0]});
            else if (n == 2 && drawable && room >= 3) for (int k = 0; k < 2; k++) plan.add(new Object[]{pool.get(k), top * 9 + 5 * k, -k, 3, cycle[k]});
            else if (n == 3 && room >= 3) for (int k = 0; k < 3; k++) plan.add(new Object[]{pool.get(k), top * 9 + 3 * k, 3, 3, cycle[k]});
            else if (n > 3 && drawable && n % 2 == 0 && n <= room) for (int k = 0; k < n; k++) plan.add(new Object[]{pool.get(k), (top + k / 2 * 2) * 9 + (k % 2) * 5, -(k % 2), 2, cycle[k % cycle.length]});
            else if (n > 0) {
                int r = top;
                java.util.List<Object[]> rowed = new java.util.ArrayList<>();
                for (int k = 0; k < lines.size(); k++) {
                    java.util.List<Btn> l = lines.get(k);
                    int per = l.size() == 4 ? 2 : 3;
                    for (int i = 0; i < l.size(); i += per, r++) row(rowed, l.subList(i, Math.min(l.size(), i + per)), r, cycle[k % cycle.length]);
                }
                if (r - top > room && n <= room * 3) {
                    rowed.clear();
                    r = top;
                    for (int i = 0; i < n; i += 3, r++) row(rowed, pool.subList(i, Math.min(n, i + 3)), r, cycle[(r - top) % cycle.length]);
                }
                if (r - top <= room) plan = rowed;
            }
        }
        if (head != null) line(head, 0, 9, MenuPaint.GREY);
        if (plan.isEmpty()) {
            grid(lines, foot, more, top);
            return;
        }
        int end = top;
        for (Object[] o : plan) {
            Btn b = (Btn) o[0];
            int at = (int) o[1], cols = (int) o[2], high = (int) o[3], colour = tone(b.item, b.action == null && n > 3 ? MenuPaint.GREY : (int) o[4]);
            end = Math.max(end, at / 9 + high);
            if (high == 1) line(b, at, cols, colour);
            else {
                moved.put(b.slot, at);
                String art = MenuPaint.art(b.item), text = labels.getOrDefault(b.slot, name(b.item));
                // the halves of the menu meet in the middle of the fifth slot: that one belongs to neither
                int slots = cols > 0 ? cols : 4;
                if (high == 2) {
                    card(at, slots, 2, b.item, b.action);
                    String soft = hint(b.item, MenuPaint.room(cols));
                    under(at, slots, 2, c -> c.tile(at, cols, colour, art, text, labels.containsKey(b.slot) ? "" : soft));
                } else {
                    card(at, slots, high, b.item, b.action);
                    if (art == null) items.put(at + 9 + slots / 2, b.item);
                    under(at, slots, high, c -> c.card(at, cols, high, colour, art, text));
                }
            }
        }
        footer(foot, more, end);
    }

    /** What does not fit as buttons with names: rows of slots, one under another. What is alone in the last row is a button. */
    private void grid(java.util.List<java.util.List<Btn>> lines, java.util.List<Btn> foot, java.util.List<Btn> last, int top) {
        if (last.isEmpty() && lines.size() > 1 && lines.get(lines.size() - 1).size() <= 3 && lines.get(lines.size() - 1).get(0).slot >= rows * 9 - 9) last = lines.remove(lines.size() - 1);
        int from = 8, to = 0, r = top;
        for (java.util.List<Btn> l : lines) for (Btn b : l) {
            from = Math.min(from, b.slot % 9);
            to = Math.max(to, b.slot % 9);
        }
        for (java.util.List<Btn> l : lines) {
            if (l.size() == 1 && !name(l.get(0).item).isBlank() && lines.size() > 1) line(l.get(0), r * 9, 9, tone(l.get(0).item, MenuPaint.BLUE));
            else {
                for (int c = from; c <= to; c++) {
                    int s = r * 9 + c;
                    under(s, 1, 1, x -> x.well(s, accent));
                }
                for (Btn b : l) {
                    int s = r * 9 + b.slot % 9;
                    moved.put(b.slot, s);
                    items.put(s, b.item);
                    if (b.action != null) actions.put(s, b.action);
                }
            }
            r++;
        }
        footer(foot, last, r);
    }

    /** The bottom row: the way back on the left, next to it what else is there. */
    private void footer(java.util.List<Btn> foot, java.util.List<Btn> more, int r) {
        rows = r + (foot.isEmpty() && more.isEmpty() ? 0 : 1);
        int at = r * 9;
        for (Btn b : foot) {
            int cols = BACK.contains(name(b.item).trim()) ? 2 : 3;
            line(b, at, cols, MenuPaint.GREY);
            at += cols;
        }
        for (int k = 0; k < more.size(); k++) {
            int left = (r + 1) * 9 - at, cols = left / (more.size() - k);
            line(more.get(k), at, cols, tone(more.get(k).item, more.get(k).action == null ? MenuPaint.GREY : MenuPaint.BLUE));
            at += cols;
        }
    }

    private void line(Btn b, int at, int cols, int colour) {
        moved.put(b.slot, at);
        String text = foot(b.item) ? BACK.contains(name(b.item).trim()) ? tr("ZPĚT", "BACK") : tr("ZAVŘÍT", "CLOSE") : labels.getOrDefault(b.slot, name(b.item));
        wide(at, cols, colour, b.item, b.action, text);
    }

    private static boolean foot(ItemStack it) {
        String n = name(it).trim();
        return (it.getType() == Material.ARROW || it.getType() == Material.BARRIER) && (BACK.contains(n) || CLOSE.contains(n));
    }

    private static void row(java.util.List<Object[]> plan, java.util.List<Btn> l, int r, int colour) {
        int[][] at = l.size() == 1 ? new int[][]{{0, 9}} : l.size() == 2 ? new int[][]{{0, 5}, {5, 4}} : new int[][]{{0, 3}, {3, 3}, {6, 3}};
        for (int k = 0; k < l.size(); k++) plan.add(new Object[]{l.get(k), r * 9 + at[k][0], at[k][1], 1, colour});
    }

    /** A button at a place of the finished layout. */
    private void wide(int slot, int cols, int colour, ItemStack it, Consumer<InventoryClickEvent> action, String text) {
        items.put(slot, it);
        if (action != null) actions.put(slot, action);
        for (int c = 1; c < cols; c++) {
            ItemStack one = modelled(it, null);
            one.setAmount(1);
            items.put(slot + c, one);
            if (action != null) actions.put(slot + c, action);
        }
        under(slot, cols, 1, c -> c.chip(slot, cols, colour, text));
    }

    /** "Back" and "Close" in any language, as they are named. */
    private static final java.util.Set<String> BACK = java.util.Set.of("Zpět", "Back", "‹ Zpět", "« Zpět", "« Back"), CLOSE = java.util.Set.of("Zavřít", "Close");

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
        put(slot, auto(icon(item)));
        act(slot, null);
        return this;
    }

    public Menu set(int slot, ItemStack item, Consumer<InventoryClickEvent> action) {
        put(slot, auto(icon(item)));
        act(slot, action);
        return this;
    }

    /** Changes what lies in a slot; what a click on it does stays. */
    public Menu show(int slot, ItemStack item) {
        put(slot, item);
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
            if (e.getClickedInventory() != e.getView().getTopInventory()) {
                if (m.onOwn != null && e.getClickedInventory() != null) m.onOwn.accept(e);
                return;
            }
            Consumer<InventoryClickEvent> a = m.actions.get(e.getSlot());
            if (a == null) return;
            if (e.getWhoClicked() instanceof org.bukkit.entity.Player p && locked(p)) {
                p.closeInventory();
                return;
            }
            if (e.getWhoClicked() instanceof org.bukkit.entity.Player p) Sfx.play(p, Sfx.CLICK, 0.35f, 1f);
            a.accept(e);
        }

        /** The last 5 seconds before a round: no menu opens any more, whatever it is opened with. */
        @EventHandler(ignoreCancelled = true)
        public void onOpen(org.bukkit.event.inventory.InventoryOpenEvent e) {
            if (e.getInventory().getHolder() instanceof Menu && e.getPlayer() instanceof org.bukkit.entity.Player p && locked(p)) e.setCancelled(true);
        }

        private static boolean locked(org.bukkit.entity.Player p) {
            if (!RedlineCore.get().gameLobby().picksLocked(p)) return false;
            p.sendActionBar(Text.mm(Lang.t(p, "start.locked")));
            return true;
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
