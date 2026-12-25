package eu.theredline.core.bw;

import eu.theredline.core.Items;
import eu.theredline.core.Lang;
import eu.theredline.core.Menu;
import eu.theredline.core.PlayerData;
import eu.theredline.core.RedlineCore;
import eu.theredline.core.Sfx;
import eu.theredline.core.Text;
import eu.theredline.core.Vip;
import org.bukkit.Material;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * BedWars shop keepers as other mobs: three for VIP, three for VIP+, bought for coins once and then chosen.
 * In a round the team's two keepers (shop and upgrades) take the look of a team mate's choice (VIP+ first).
 */
public final class BwNpcs {
    private BwNpcs() {}

    /** id, mob, menu icon, VIP tier needed (1 VIP, 2 VIP+), price in coins. */
    public record Skin(String id, EntityType type, Material icon, int tier, int price) {}

    public static final List<Skin> SKINS = List.of(
            new Skin("bwnpc_panda", EntityType.PANDA, Material.BAMBOO, 1, 5000),
            new Skin("bwnpc_fox", EntityType.FOX, Material.SWEET_BERRIES, 1, 5000),
            new Skin("bwnpc_polar_bear", EntityType.POLAR_BEAR, Material.SNOW_BLOCK, 1, 5000),
            new Skin("bwnpc_iron_golem", EntityType.IRON_GOLEM, Material.IRON_BLOCK, 2, 10000),
            new Skin("bwnpc_blaze", EntityType.BLAZE, Material.BLAZE_ROD, 2, 10000),
            new Skin("bwnpc_wither_skeleton", EntityType.WITHER_SKELETON, Material.WITHER_SKELETON_SKULL, 2, 10000));

    public static Skin byId(String id) {
        for (Skin s : SKINS) if (s.id().equals(id)) return s;
        return null;
    }

    /** The mob a team's keepers take: the choice of a team mate who may still use it, VIP+ ones first; null = villager. */
    public static EntityType forTeam(List<Player> team) {
        Skin best = null;
        for (Player p : team) {
            Skin s = byId(RedlineCore.get().data(p).bwNpc);
            if (s == null || Vip.tier(p) < s.tier() || !has(p, s)) continue;
            if (best == null || s.tier() > best.tier()) best = s;
        }
        return best == null ? null : best.type();
    }

    /** /bw npc and the item in the game lobby: buy and choose. */
    public static void menu(Player p) {
        RedlineCore pl = RedlineCore.get();
        PlayerData d = pl.data(p);
        Menu m = Menu.look(p, eu.theredline.core.MenuLook.BW_TRADER, Lang.t(p, "bwnpc.title"));
        int[] slots = {3, 4, 5, 6, 7, 8};
        for (int i = 0; i < SKINS.size(); i++) {
            Skin s = SKINS.get(i);
            boolean owned = has(p, s), chosen = s.id().equals(d.bwNpc), allowed = Vip.tier(p) >= s.tier();
            String rank = s.tier() == 2 ? "<gold><bold>VIP+" : "<green><bold>VIP";
            List<String> lore = new ArrayList<>(Lang.lines(p, "bwnpc.lore", rank));
            lore.add("");
            if (!allowed) lore.addAll(Lang.lines(p, "bwnpc.need", rank));
            else if (chosen) lore.addAll(Lang.lines(p, "bwnpc.chosen"));
            else if (owned) lore.addAll(Lang.lines(p, "bwnpc.owned"));
            else lore.addAll(Lang.lines(p, "bwnpc.buy", Text.fmt(s.price()), Text.fmt(d.coins)));
            ItemStack it = Items.make(s.icon(), Lang.t(p, "bwnpc." + s.id()), lore);
            if (chosen) Items.glow(it);
            m.set(slots[i], it, e -> click(p, s));
        }
        boolean none = byId(d.bwNpc) == null;
        ItemStack villager = Items.make(Material.EMERALD, Lang.t(p, "bwnpc.villager"), Lang.lines(p, none ? "bwnpc.chosen" : "bwnpc.default"));
        if (none) Items.glow(villager);
        m.set(2, villager, e -> {
            d.bwNpc = null;
            pl.dataStore().markDirty();
            Sfx.play(p, Sfx.CLICK, 0.5f, 1f);
            menu(p);
        });
        m.fill(Material.BLACK_STAINED_GLASS_PANE);
        p.openInventory(m.getInventory());
    }

    /** Bought, or free for the team (helpers and up). */
    static boolean has(Player p, Skin s) {
        return RedlineCore.get().data(p).owned.contains(s.id()) || p.isOp() || eu.theredline.core.Rank.level(p) >= eu.theredline.core.Rank.STAFF;
    }

    private static void click(Player p, Skin s) {
        RedlineCore pl = RedlineCore.get();
        PlayerData d = pl.data(p);
        if (Vip.tier(p) < s.tier()) {
            Sfx.play(p, Sfx.ERROR, 0.7f, 1f);
            Lang.msg(p, "bwnpc.need.msg", s.tier() == 2 ? "VIP+" : "VIP");
            return;
        }
        if (!has(p, s)) {
            if (!pl.takeCoins(p, s.price())) {
                Sfx.play(p, Sfx.ERROR, 0.7f, 1f);
                Lang.msg(p, "shop.nomoney", Text.fmt(s.price()), Text.fmt(d.coins));
                return;
            }
            d.owned.add(s.id());
            Sfx.play(p, Sfx.CRATE_BIG);
            Lang.msg(p, "bwnpc.bought", Lang.t(p, "bwnpc." + s.id()));
        }
        d.bwNpc = s.id().equals(d.bwNpc) ? null : s.id();
        pl.dataStore().markDirty();
        Sfx.play(p, Sfx.CLICK, 0.5f, 1.2f);
        menu(p);
    }

    /** Unused UUID helper kept out: team lists are built by BedWars. */
    static List<Player> online(List<UUID> ids) {
        List<Player> out = new ArrayList<>();
        for (UUID u : ids) { Player p = org.bukkit.Bukkit.getPlayer(u); if (p != null) out.add(p); }
        return out;
    }
}
