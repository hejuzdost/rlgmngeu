package eu.theredline.core;

import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.List;

/**
 * The factory's look (tablet): the hall's facade, the hall's floor, the neon colour and the billboard's text.
 * Reset by a rebirth; changed at once on the standing factory.
 */
final class FactoryCustom {
    static final String[] FACADES = {"rf_wall_red", "rf_wall_dark", "rf_wall_blue", "rf_wall_green", "rf_wall_white", "rf_brick", "rf_concrete", "rf_wall_gold"};
    static final Material[] FACADE_ICONS = {Material.RED_CONCRETE, Material.GRAY_CONCRETE, Material.BLUE_CONCRETE, Material.GREEN_CONCRETE,
            Material.WHITE_CONCRETE, Material.BRICKS, Material.LIGHT_GRAY_CONCRETE, Material.GOLD_BLOCK};
    static final String[] FLOORS = {"rf_epoxy", "rf_plate", "rf_dark_tile", "rf_floor", "rf_carpet", "rf_plaza"};
    static final Material[] FLOOR_ICONS = {Material.RED_TERRACOTTA, Material.IRON_BLOCK, Material.POLISHED_BLACKSTONE, Material.GRAY_CONCRETE,
            Material.BLUE_CARPET, Material.CHISELED_STONE_BRICKS};
    static final String[] NEONS = {"rf_neon_red", "rf_neon_cyan", "rf_neon_c1", "rf_neon_c2", "rf_neon_c3", "rf_neon_c4", "rf_neon_c5", "rf_neon_c7"};
    static final Material[] NEON_ICONS = {Material.RED_STAINED_GLASS, Material.CYAN_STAINED_GLASS, Material.BLUE_STAINED_GLASS, Material.LIME_STAINED_GLASS,
            Material.YELLOW_STAINED_GLASS, Material.PURPLE_STAINED_GLASS, Material.ORANGE_STAINED_GLASS, Material.PINK_STAINED_GLASS};
    /** The gold facade needs 3 rebirths. */
    static final int GOLD_REBIRTHS = 3;

    private final Tycoon ty;

    FactoryCustom(Tycoon ty) {
        this.ty = ty;
    }

    void menu(Player p) {
        Tycoon.Profile o = ty.profile(p.getUniqueId());
        Menu m = Menu.paint(p, PackArt.Theme.TYCOON, 5, Lang.t(p, "rf.cu.title"));
        for (int i = 0; i < FACADES.length; i++) {
            String id = FACADES[i];
            boolean locked = id.equals("rf_wall_gold") && o.rebirths < GOLD_REBIRTHS;
            m.set(9 + i, item(p, FACADE_ICONS[i], "rf.cu.facade." + i, id.equals(o.facade), locked ? Lang.t(p, "rf.cu.gold", GOLD_REBIRTHS) : null), e -> {
                if (locked) return;
                o.facade = id;
                apply(p, "facade");
            });
        }
        for (int i = 0; i < FLOORS.length; i++) {
            String id = FLOORS[i];
            m.set(18 + i, item(p, FLOOR_ICONS[i], "rf.cu.floor." + i, id.equals(o.floor), null), e -> {
                String old = o.floor;
                o.floor = id;
                repaintFloor(p, old);
            });
        }
        for (int i = 0; i < NEONS.length; i++) {
            String id = NEONS[i];
            m.set(27 + i, item(p, NEON_ICONS[i], "rf.cu.neon." + i, id.equals(o.neon), null), e -> {
                o.neon = id;
                apply(p, "neon");
            });
        }
        m.set(40, Items.make(Material.OAK_SIGN, Lang.t(p, "rf.cu.billboard"), Lang.lines(p, "rf.cu.billboard.lore", o.billboard == null ? "REDLINE FACTORY" : o.billboard)), e -> {
            p.closeInventory();
            ty.plugin.chat().ask(p, "rf.cu.billboard.ask", text -> {
                String clean = text.replace('<', ' ').replace('>', ' ').trim();
                if (clean.length() > 24) clean = clean.substring(0, 24);
                if (ChatFilter.check(clean).ordinal() >= ChatFilter.Level.INSULT.ordinal()) {
                    Lang.msg(p, "rf.cu.billboard.bad");
                    return;
                }
                o.billboard = clean.isEmpty() ? null : clean;
                ty.dirty();
                ty.billboardChanged(p);
                Lang.msg(p, o.bought.contains("billboard") ? "rf.cu.done" : "rf.cu.later.billboard");
            });
        });
        m.set(36, Items.make(Material.ARROW, Lang.t(p, "word.back")), e -> ty.menus.tablet(p));
        m.fill(Material.GRAY_STAINED_GLASS_PANE);
        p.openInventory(m.getInventory());
    }

    private ItemStack item(Player p, Material icon, String key, boolean chosen, String lock) {
        ItemStack it = Items.make(icon, Lang.t(p, key), List.of(lock != null ? lock : chosen ? Lang.t(p, "rf.cu.chosen") : Lang.t(p, "rf.cu.pick")));
        return chosen ? Items.glow(it) : it;
    }

    private void apply(Player p, String what) {
        ty.dirty();
        // chosen before it stands: said, so nobody thinks it is broken
        if (!ty.profile(p.getUniqueId()).bought.contains(what.equals("facade") ? "hall_walls" : "hall_lights")) Lang.msg(p, "rf.cu.later." + what);
        ty.repaint(p, what);
        p.playSound(p.getLocation(), Sound.BLOCK_AMETHYST_BLOCK_CHIME, 1f, 1.3f);
        menu(p);
    }

    /** The hall's floor: only cells that still have the old floor (not pads, the belt, machines). */
    private void repaintFloor(Player p, String old) {
        ty.dirty();
        Tycoon.Site s = ty.sites.get(p.getUniqueId());
        if (s != null && s.built) {
            BlockData from = ty.bd(old), to = ty.bd(ty.profile(p.getUniqueId()).floor);
            for (int x = 7; x <= 88; x++) for (int z = 19; z <= 59; z++) {
                // the vault's steel plate isn't floor, even when the floor looks the same
                if (x >= 81 && z >= 46 && z <= 51) continue;
                var b = ty.world.getBlockAt(s.ox() + x, Tycoon.Y, s.oz() + z);
                if (b.getBlockData().equals(from)) b.setBlockData(to, false);
            }
        }
        p.playSound(p.getLocation(), Sound.BLOCK_AMETHYST_BLOCK_CHIME, 1f, 1.3f);
        menu(p);
    }
}
