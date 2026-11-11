package eu.theredline.core;

import eu.theredline.core.Cosmetics.Cosmetic;
import eu.theredline.core.Cosmetics.Rarity;
import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.FireworkEffect;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockState;
import org.bukkit.block.Lidded;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Firework;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.FireworkMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Transformation;
import org.joml.AxisAngle4f;
import org.joml.Vector3f;

import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;

/**
 * The Mystery Crate. Buying one takes the player to their own floating platform
 * ringed by 8 chests; they open one to reveal the prize, then see what the others held.
 */
public final class Crates implements Listener {
    private static final int[][] CHESTS = {{0, -3}, {2, -2}, {3, 0}, {2, 2}, {0, 3}, {-2, 2}, {-3, 0}, {-2, -2}};
    private static final int SLOTS = 32, PLATFORM_Y = 150, CHOOSE_SECONDS = 30;

    private final RedlineCore plugin;
    private final Random rnd = new Random();
    private final Map<UUID, Session> sessions = new HashMap<>();
    private final boolean[] slotUsed = new boolean[SLOTS];

    /** Mystery (chest), Relic (ender chest, more epic/legendary) and Christmas 2026 (only the Christmas cosmetics). */
    public enum Type { REGULAR, RELIC, CHRISTMAS }

    private static final class Session {
        final Player player;
        final int slot;
        final Location center;
        final Cosmetic win;
        final boolean dup;
        final int refund;
        final Type type;
        final List<Block> chests = new ArrayList<>();
        final List<Entity> entities = new ArrayList<>();
        boolean chosen;
        BukkitTask timeout;

        Session(Player player, int slot, Location center, Cosmetic win, boolean dup, int refund, Type type) {
            this.type = type;
            this.player = player;
            this.slot = slot;
            this.center = center;
            this.win = win;
            this.dup = dup;
            this.refund = refund;
        }
    }

    public Crates(RedlineCore plugin) {
        this.plugin = plugin;
        // the economy rework: the relic crate went from 1500 to 2000 (a price someone set by hand stays)
        if (plugin.getConfig().getInt("crate.relic-price", 2000) == 1500) {
            plugin.getConfig().set("crate.relic-price", 2000);
            plugin.saveConfig();
        }
    }

    /** Regular crate (chest) or Relic crate (ender chest, double Epic/Legendary chance). */
    public int price(boolean relic) {
        return price(relic ? Type.RELIC : Type.REGULAR);
    }

    /** What this player pays: VIPs get a discount. */
    public int price(Player p, Type t) {
        return Vip.cratePrice(p, price(t));
    }

    public int price(Type t) {
        return switch (t) {
            case REGULAR -> plugin.getConfig().getInt("crate.regular-price", 500);
            case RELIC -> plugin.getConfig().getInt("crate.relic-price", 2000);
            case CHRISTMAS -> plugin.getConfig().getInt("crate.christmas-price", 3500);
        };
    }

    /** The Christmas Crate can be switched off after the season (crate.christmas-enabled). */
    public boolean christmasOn() {
        return plugin.getConfig().getBoolean("crate.christmas-enabled", true);
    }

    private Cosmetic roll(Type t) {
        return t == Type.CHRISTMAS ? Cosmetics.rollChristmas(rnd) : Cosmetics.roll(rnd, t == Type.RELIC);
    }

    public boolean inSession(Player p) {
        return sessions.containsKey(p.getUniqueId());
    }

    // ---------------------------------------------------------------- preview menu

    public void openPreview(Player p) {
        if (plugin.busy(p)) return;
        if (!plugin.lobby().inMainLobby(p)) {
            Lang.msg(p, "lobby.only");
            return;
        }
        PlayerData d = plugin.data(p);
        Lang.Language l = Lang.of(p);
        // only the crates themselves (the wardrobe has its own menu)
        Menu m = Menu.themed(PackArt.Theme.CRATE, 3, Lang.t(p, "crate.title"));
        m.set(4, Items.glow(Items.make(Material.NETHER_STAR, Lang.t(p, "crate.info.name"), Lang.lines(p, "crate.info.lore"))));
        for (boolean relic : new boolean[]{false, true}) {
            int[] w = Cosmetics.weights(relic);
            List<String> lore = new ArrayList<>(Lang.lines(p, relic ? "crate.relic.lore" : "crate.regular.lore"));
            lore.add("");
            lore.add(Rarity.COMMON.tag(l) + " <dark_gray>" + w[0] + "%  " + Rarity.RARE.tag(l) + " <dark_gray>" + w[1] + "%");
            lore.add(Rarity.EPIC.tag(l) + " <dark_gray>" + w[2] + "%  " + Rarity.LEGENDARY.tag(l) + " <dark_gray>" + w[3] + "%");
            lore.add(Rarity.RELIC.tag(l) + " <dark_gray>" + w[4] + "% " + Lang.t(p, "crate.relic.hint"));
            lore.add("");
            boolean afford = d.coins >= price(p, relic ? Type.RELIC : Type.REGULAR);
            int freeN = relic ? 0 : freeLeft(p);
            if (freeN > 0) lore.addAll(Lang.lines(p, "crate.free.lore", freeN));
            else lore.addAll(Lang.lines(p, afford ? "crate.buy" : "crate.poor.lore", Text.fmt(price(p, relic ? Type.RELIC : Type.REGULAR)), Text.fmt(d.coins)));
            lore.add(Lang.t(p, freeN > 1 ? "crate.many.hint.free" : "crate.many.hint", Math.min(freeN, FREE_AT_ONCE), BUY_AT_ONCE));
            ItemStack it = Items.make(relic ? Material.ENDER_CHEST : Material.CHEST, Lang.t(p, relic ? "crate.relic.name" : "crate.regular.name"), lore);
            if (relic || freeN > 0) Items.glow(it);
            Type t = relic ? Type.RELIC : Type.REGULAR;
            m.set(relic ? 15 : 11, it, e -> {
                // shift: all the free ones at once, or a few bought at once
                if (!e.isShiftClick()) buy(p, t);
                else if (t == Type.REGULAR && freeLeft(p) > 0) openMany(p, t, FREE_AT_ONCE, true);
                else countMenu(p, t);
            });
        }
        if (christmasOn()) {
            int[] w = Cosmetics.CHRISTMAS_WEIGHTS;
            List<Cosmetic> xmas = Cosmetics.christmasAll();
            long owned = xmas.stream().filter(c -> d.owned.contains(c.id())).count();
            List<String> lore = new ArrayList<>(Lang.lines(p, "crate.xmas.lore", owned, xmas.size()));
            lore.add("");
            lore.add(Rarity.COMMON.tag(l) + " <dark_gray>" + w[0] + "%  " + Rarity.RARE.tag(l) + " <dark_gray>" + w[1] + "%");
            lore.add(Rarity.EPIC.tag(l) + " <dark_gray>" + w[2] + "%  " + Rarity.LEGENDARY.tag(l) + " <dark_gray>" + w[3] + "%");
            lore.add("");
            boolean afford = d.coins >= price(p, Type.CHRISTMAS);
            lore.addAll(Lang.lines(p, afford ? "crate.buy" : "crate.poor.lore", Text.fmt(price(p, Type.CHRISTMAS)), Text.fmt(d.coins)));
            lore.add(Lang.t(p, "crate.xmas.preview"));
            m.set(13, Items.glow(Items.make(Material.RED_SHULKER_BOX, Lang.t(p, "crate.xmas.name"), lore)), e -> {
                if (e.isShiftClick()) countMenu(p, Type.CHRISTMAS);
                else if (e.isRightClick()) Menus.collection(p, xmas, Lang.t(p, "crate.xmas.name"));
                else buy(p, Type.CHRISTMAS);
            });
        }
        m.fill(Material.BLACK_STAINED_GLASS_PANE);
        p.openInventory(m.getInventory());
    }

    /** Free regular crates to open: this month's VIP ones and the ones won in games. */
    public int freeLeft(Player p) {
        return plugin.vip().freeCratesLeft(p) + plugin.data(p).freeCrates;
    }

    /** Uses a free crate (the monthly VIP ones first, they run out at the end of the month). */
    private boolean useFree(Player p) {
        if (plugin.vip().freeCrate(p)) return true;
        PlayerData d = plugin.data(p);
        if (d.freeCrates <= 0) return false;
        d.freeCrates--;
        plugin.dataStore().markDirty();
        return true;
    }

    /**
     * A small chance after coins from a game to win a free regular crate: VIPs have more luck, VIP+ the most.
     * At most two a day, so playing all day doesn't flood anyone with crates.
     */
    public void maybeDrop(Player p) {
        double chance = switch (Vip.tier(p)) { case 2 -> 0.025; case 1 -> 0.015; default -> 0.008; };
        if (java.util.concurrent.ThreadLocalRandom.current().nextDouble() >= chance) return;
        if (plugin.dailyAllowance(p, "crate_drop", 2, 1) < 1) return;
        PlayerData d = plugin.data(p);
        d.freeCrates++;
        plugin.dataStore().markDirty();
        p.showTitle(net.kyori.adventure.title.Title.title(Text.mm(Lang.t(p, "crate.drop.title")), Text.mm(Lang.t(p, "crate.drop.sub")),
                net.kyori.adventure.title.Title.Times.times(java.time.Duration.ofMillis(300), java.time.Duration.ofSeconds(3), java.time.Duration.ofMillis(600))));
        Lang.msg(p, "crate.drop.msg", freeLeft(p));
        Sfx.play(p, Sfx.CRATE_BIG);
    }

    public void buy(Player p, Type type) {
        if (plugin.busy(p)) return;
        if (type == Type.CHRISTMAS && !christmasOn()) return;
        int slot = -1;
        for (int i = 0; i < SLOTS; i++) if (!slotUsed[i]) { slot = i; break; }
        if (slot < 0) {
            Lang.msg(p, "crate.busy");
            p.closeInventory();
            return;
        }
        PlayerData d = plugin.data(p);
        int price = price(p, type);
        boolean free = type == Type.REGULAR && useFree(p);
        if (free) Lang.msg(p, "crate.free.used", freeLeft(p));
        else if (!plugin.takeCoins(p, price)) {
            Sfx.play(p, Sfx.ERROR, 0.8f, 1f);
            Lang.msg(p, "crate.need", price);
            p.closeInventory();
            return;
        }
        // the prize is decided and saved right away, so leaving early never loses it
        Prize prize = award(p, type, price);
        Cosmetic win = prize.win();
        boolean dup = prize.dup();
        int refund = prize.refund();

        slotUsed[slot] = true;
        World w = plugin.lobby().world();
        Location center = platformCenter(slot);
        Session s = new Session(p, slot, center, win, dup, refund, type);
        sessions.put(p.getUniqueId(), s);
        ensureScene(slot);
        buildPlatform(s);

        Location crate = plugin.lobby().crateBlock().add(.5, .5, .5);
        crate.getWorld().playSound(crate, Sound.BLOCK_CHEST_OPEN, 1f, 1f);
        p.closeInventory();
        p.getInventory().clear();
        p.teleport(center.clone().add(.5, 1, .5).setDirection(new org.bukkit.util.Vector(0, 0, -1)));
        p.showTitle(Title.title(Text.mm(Lang.t(p, "crate.pick.title")), Text.mm(Lang.t(p, "crate.pick.sub")),
                Title.Times.times(Duration.ofMillis(300), Duration.ofSeconds(3), Duration.ofMillis(600))));
        Sfx.play(p, Sfx.CRATE_OPEN);
        p.playSound(p.getLocation(), Sound.BLOCK_AMETHYST_BLOCK_CHIME, 1f, 1.2f);
        w.spawnParticle(Particle.END_ROD, center.clone().add(.5, 1.5, .5), 60, 2.5, .6, 2.5, .02);
        s.timeout = Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (!s.chosen && p.isOnline()) choose(s, rnd.nextInt(CHESTS.length));
        }, CHOOSE_SECONDS * 20L);
    }

    /** What one crate gave. */
    private record Prize(Cosmetic win, boolean dup, int refund) {}

    /** Rolls one crate and gives what is in it (a cosmetic, VIP days, a boost, or coins for a duplicate). */
    private Prize award(Player p, Type type, int price) {
        PlayerData d = plugin.data(p);
        Cosmetic win = roll(type);
        boolean dup;
        int refund;
        if (win.kind() == Cosmetics.Kind.VOUCHER && win.extra().startsWith("boost:")) {
            // a double coins + XP boost to switch on later
            plugin.boosts().give(p, Integer.parseInt(win.extra().substring(6)), 1, "boost.src.crate");
            dup = false;
            refund = 0;
        } else if (win.kind() == Cosmetics.Kind.VOUCHER) {
            // VIP days: added on top of crate VIP; players who already have VIP for good get coins instead.
            // VIP+ ("plus:30") makes the whole remaining time VIP+ and adds its days on top.
            boolean plus = win.extra().startsWith("plus:");
            int days = Integer.parseInt(plus ? win.extra().substring(5) : win.extra());
            if (Rank.of(d.rank) == Rank.DEFAULT) {
                if (plus) d.vipRank = "VIP_PLUS";
                else if (Rank.timedVip(d) == Rank.DEFAULT) d.vipRank = "VIP";
                d.vipUntil = Math.max(System.currentTimeMillis(), d.vipUntil) + days * 86_400_000L;
                plugin.names().refreshTarget(p);
                plugin.lobby().refreshSidebar(p);
                plugin.perms().sync(p.getUniqueId(), Rank.of(p));
                dup = false;
                refund = 0;
            } else {
                dup = true;
                refund = days * (plus ? 1000 : 500);
            }
        } else {
            dup = !d.owned.add(win.id());
            refund = dup ? price * 40 / 100 : 0;
        }
        d.coins += refund;
        d.cratesOpened++;
        plugin.dataStore().markDirty();
        return new Prize(win, dup, refund);
    }

    // ---------------------------------------------------------------- several at once

    /** Free regular crates opened in one go at most, and crates bought in one go. */
    public static final int FREE_AT_ONCE = 8, BUY_AT_ONCE = 5;

    /** How many: 1 up to 5, with the total price (VIP discount included). */
    public void countMenu(Player p, Type type) {
        Menu m = Menu.themed(PackArt.Theme.CRATE, 3, Lang.t(p, "crate.many.title"));
        int price = price(p, type);
        long coins = plugin.data(p).coins;
        for (int n = 1; n <= BUY_AT_ONCE; n++) {
            int count = n;
            long total = (long) price * n;
            ItemStack it = Items.make(type == Type.RELIC ? Material.ENDER_CHEST : type == Type.CHRISTMAS ? Material.RED_SHULKER_BOX : Material.CHEST,
                    Lang.t(p, "crate.many.n", n), Lang.lines(p, coins >= total ? "crate.many.lore" : "crate.many.poor", Text.fmt(total), Text.fmt(coins)));
            it.setAmount(n);
            m.set(11 + n - 1, it, e -> {
                if (count == 1) buy(p, type);
                else openMany(p, type, count, false);
            });
        }
        m.set(22, Items.make(Material.ARROW, Lang.t(p, "word.back")), e -> openPreview(p));
        m.fill(Material.BLACK_STAINED_GLASS_PANE);
        p.openInventory(m.getInventory());
    }

    /**
     * Opens several crates at once without the walk to the platform: all the free ones (up to 8) or {@code count}
     * bought ones (up to 5), each rolled and given exactly like a single one, then one menu shows everything won.
     */
    public void openMany(Player p, Type type, int count, boolean free) {
        if (plugin.busy(p) || inSession(p)) return;
        if (type == Type.CHRISTMAS && !christmasOn()) return;
        int price = price(p, type), n;
        if (free) {
            if (type != Type.REGULAR) return;
            n = Math.min(Math.min(count, FREE_AT_ONCE), freeLeft(p));
            if (n <= 0) return;
            int used = 0;
            while (used < n && useFree(p)) used++;
            n = used;
        } else {
            n = Math.min(count, BUY_AT_ONCE);
            if (n <= 0) return;
            if (!plugin.takeCoins(p, (long) price * n)) {
                Sfx.play(p, Sfx.ERROR, 0.8f, 1f);
                Lang.msg(p, "crate.need", price * n);
                p.closeInventory();
                return;
            }
        }
        List<Prize> won = new ArrayList<>();
        for (int i = 0; i < n; i++) won.add(award(p, type, free ? 0 : price));
        results(p, won, type);
    }

    /** Everything one batch gave, laid out in the middle; the best one decides the sound, epic and up are announced. */
    private void results(Player p, List<Prize> won, Type type) {
        Lang.Language l = Lang.of(p);
        Menu m = Menu.themed(PackArt.Theme.CRATE, 5, Lang.t(p, "crate.many.done", won.size()));
        int top = (won.size() + 1) / 2, bottom = won.size() - top;
        if (won.size() <= 4) { top = won.size(); bottom = 0; }
        int[] slots = new int[won.size()];
        int k = 0;
        for (int[] row : new int[][]{{1, top}, {3, bottom}}) {
            int count = row[1];
            for (int i = 0; i < count; i++) slots[k++] = row[0] * 9 + 4 - (count - 1) + 2 * i;
        }
        Rarity best = Rarity.COMMON;
        int refunds = 0;
        for (int i = 0; i < won.size(); i++) {
            Prize pr = won.get(i);
            Rarity r = pr.win().rarity();
            if (r.ordinal() > best.ordinal()) best = r;
            refunds += pr.refund();
            ItemStack it = plugin.cosmetics().displayItem(p, pr.win());
            var meta = it.getItemMeta();
            meta.lore(List.of(Text.item(r.tag(l) + " " + pr.win().kindLabel(l)), Text.item(""),
                    Text.item(pr.dup() ? Lang.t(l, "crate.many.dup", Text.fmt(pr.refund())) : Lang.t(l, "crate.many.new"))));
            it.setItemMeta(meta);
            m.set(slots[i], pr.dup() ? it : Items.glow(it));
            if (pr.dup()) Lang.msg(p, "crate.won.dup", pr.win().coloredName(l), r.tag(l), pr.refund());
            else Lang.msg(p, "crate.won", pr.win().coloredName(l), r.tag(l));
            if (r.ordinal() >= Rarity.EPIC.ordinal()) for (Player o : plugin.gameLobby().around(p)) {
                Lang.Language ol = Lang.of(o);
                Lang.msg(o, "crate.broadcast", p.getName(), pr.win().coloredName(ol), r.tag(ol));
            }
        }
        m.set(40, Items.make(Material.BARRIER, Lang.t(p, "word.close")), e -> p.closeInventory());
        if (type == Type.REGULAR && freeLeft(p) > 0)
            m.set(38, Items.glow(Items.make(Material.CHEST, Lang.t(p, "crate.many.again", freeLeft(p)))), e -> openMany(p, Type.REGULAR, FREE_AT_ONCE, true));
        m.set(42, Items.make(Material.ARMOR_STAND, Lang.t(p, "crate.many.wardrobe")), e -> Menus.wardrobe(p));
        m.fill(Material.BLACK_STAINED_GLASS_PANE);
        p.openInventory(m.getInventory());
        Sfx.play(p, switch (best) {
            case COMMON -> Sfx.CRATE_COMMON;
            case RARE -> Sfx.CRATE_RARE;
            case EPIC -> Sfx.CRATE_EPIC;
            case LEGENDARY, RELIC -> Sfx.CRATE_BIG;
        });
        Sfx.play(p, Sfx.LEVELUP, 0.6f, 1.2f);
        p.getWorld().spawnParticle(Particle.TOTEM_OF_UNDYING, p.getLocation().add(0, 1, 0), 30 + 10 * won.size(), .4, .6, .4, .3);
        if (refunds > 0) Lang.msg(p, "crate.many.refunds", Text.fmt(refunds));
    }

    // ---------------------------------------------------------------- platform

    /** Platforms are far apart so every player gets their own view of the mountains. */
    private Location platformCenter(int slot) {
        return new Location(plugin.lobby().world(), 1000 + slot * 160, PLATFORM_Y, 1000);
    }

    /** Build the mountain backdrop once per platform; remembered in the lobby world's data. */
    public void ensureScene(int slot) {
        World w = plugin.lobby().world();
        NamespacedKey key = new NamespacedKey(plugin, "crate_scene_v2");
        int mask = w.getPersistentDataContainer().getOrDefault(key, PersistentDataType.INTEGER, 0);
        if ((mask & (1 << slot)) != 0) return;
        Location c = platformCenter(slot);
        long t = System.currentTimeMillis();
        new CrateScene(w, c.getBlockX(), c.getBlockY(), c.getBlockZ(), slot * 7919L + 13).build();
        w.getPersistentDataContainer().set(key, PersistentDataType.INTEGER, mask | (1 << slot));
        plugin.getLogger().info("Built crate scenery for platform " + slot + " in " + (System.currentTimeMillis() - t) + " ms");
    }

    private void buildPlatform(Session s) {
        World w = s.center.getWorld();
        int ox = s.center.getBlockX(), oy = s.center.getBlockY(), oz = s.center.getBlockZ();
        for (int dx = -7; dx <= 7; dx++) {
            for (int dz = -7; dz <= 7; dz++) {
                double d = Math.sqrt(dx * dx + dz * dz);
                for (int y = oy - 5; y <= oy + 5; y++) w.getBlockAt(ox + dx, y, oz + dz).setType(Material.AIR, false);
                if (d <= 5.5) {
                    boolean xmas = s.type == Type.CHRISTMAS;
                    String top = xmas
                            ? (d < 1 ? "sea_lantern" : d < 2 ? "packed_ice" : d < 4 ? ((dx + dz) % 2 == 0 ? "snow_block" : "white_concrete")
                                    : d < 4.8 ? ((Math.abs(dx) + Math.abs(dz)) % 2 == 0 ? "red_concrete" : "white_concrete") : "green_concrete")
                            : d < 1 ? "lodestone" : d < 2 ? "polished_blackstone_bricks" : d < 4 ? "polished_blackstone"
                            : d < 4.8 ? "red_nether_bricks" : "polished_blackstone_bricks";
                    set(w, ox + dx, oy, oz + dz, top);
                    if (d <= 5) set(w, ox + dx, oy - 1, oz + dz, "blackstone");
                    if (d <= 4) set(w, ox + dx, oy - 2, oz + dz, "blackstone");
                    if (d <= 2.5) set(w, ox + dx, oy - 3, oz + dz, "basalt");
                    if (d <= 1) set(w, ox + dx, oy - 4, oz + dz, "magma_block");
                } else if (d <= 6.7) {
                    for (int y = oy + 1; y <= oy + 4; y++) set(w, ox + dx, y, oz + dz, "barrier");
                }
            }
        }
        for (int k = 0; k < 8; k++) {
            double a = Math.PI / 8 + k * Math.PI / 4;
            int px = (int) Math.round(5 * Math.cos(a)), pz = (int) Math.round(5 * Math.sin(a));
            if (s.type == Type.CHRISTMAS) {
                // little fir trees with a light on top
                set(w, ox + px, oy + 1, oz + pz, "spruce_leaves[persistent=true]");
                set(w, ox + px, oy + 2, oz + pz, "spruce_leaves[persistent=true]");
                set(w, ox + px, oy + 3, oz + pz, k % 2 == 0 ? "red_stained_glass" : "yellow_stained_glass");
            } else {
                set(w, ox + px, oy + 1, oz + pz, "polished_blackstone_wall");
                set(w, ox + px, oy + 2, oz + pz, "lantern");
            }
        }
        for (int[] c : CHESTS) {
            String facing = Math.abs(c[0]) > Math.abs(c[1]) ? (c[0] > 0 ? "west" : "east") : (c[1] > 0 ? "north" : "south");
            set(w, ox + c[0], oy, oz + c[1], s.type == Type.CHRISTMAS ? "red_concrete" : "gilded_blackstone");
            set(w, ox + c[0], oy + 1, oz + c[1], s.type == Type.RELIC ? "ender_chest[facing=" + facing + "]" : "chest[facing=" + facing + ",type=single]");
            s.chests.add(w.getBlockAt(ox + c[0], oy + 1, oz + c[1]));
        }
        s.entities.add(w.spawn(s.center.clone().add(.5, 3.4, .5), TextDisplay.class, t -> {
            t.text(Text.mm(Lang.t(s.player, s.type == Type.CHRISTMAS ? "crate.xmas.platform" : "crate.platform")));
            t.setBillboard(Display.Billboard.CENTER);
            t.setBackgroundColor(Color.fromARGB(0, 0, 0, 0));
            t.setShadowed(true);
            t.setPersistent(false);
        }));
    }

    /** Back in front of the Mystery Crate, on solid ground (the spawn if the island has no floor there). */
    private Location returnSpot() {
        World w = plugin.lobby().world();
        if (Hub.on()) return plugin.lobby().crateSpot();
        int x = LobbyBuilder.CRATE[0] - 11, z = LobbyBuilder.CRATE[1];
        int y = w.getHighestBlockYAt(x, z, org.bukkit.HeightMap.MOTION_BLOCKING_NO_LEAVES);
        if (y < LobbyBuilder.Y - 4 || y > LobbyBuilder.Y + 4) return plugin.lobby().spawn();
        return new Location(w, x + 0.5, y + 1, z + 0.5, -90f, 0f);
    }

    private static void set(World w, int x, int y, int z, String data) {
        w.getBlockAt(x, y, z).setBlockData(Bukkit.createBlockData("minecraft:" + data), false);
    }

    private static void lid(Block b, boolean open) {
        BlockState st = b.getState();
        if (st instanceof Lidded l) {
            if (open) l.open();
            else l.close();
        }
    }

    /** Called from the lobby interact handler. Returns true if the click was on a crate platform chest. */
    public boolean onChestClick(Player p, Block b) {
        Session s = sessions.get(p.getUniqueId());
        if (s == null) return (b.getType() == Material.CHEST || b.getType() == Material.ENDER_CHEST) && b.getY() == PLATFORM_Y + 1;
        int i = s.chests.indexOf(b);
        if (i < 0) return b.getType() == Material.CHEST || b.getType() == Material.ENDER_CHEST;
        if (!s.chosen) choose(s, i);
        return true;
    }

    // ---------------------------------------------------------------- reveal

    private void choose(Session s, int index) {
        s.chosen = true;
        if (s.timeout != null) s.timeout.cancel();
        Player p = s.player;
        Block chosen = s.chests.get(index);
        Location top = chosen.getLocation().add(.5, 1, .5);
        World w = chosen.getWorld();
        lid(chosen, true);
        if (s.type == Type.CHRISTMAS) {
            w.spawnParticle(Particle.SNOWFLAKE, top, 40, .6, .6, .6, .03);
            w.playSound(top, Sound.BLOCK_NOTE_BLOCK_BELL, 1f, 1.2f);
        }
        w.playSound(top, Sound.BLOCK_CHEST_OPEN, 1f, 0.9f);
        Sfx.play(p, Sfx.CRATE_PICK);

        new BukkitRunnable() {
            int t = 0;
            ItemDisplay prize;

            @Override
            public void run() {
                if (!p.isOnline()) {
                    cancel();
                    return;
                }
                if (t < 30) {
                    // suspense: swirling magic and a rising tick
                    w.spawnParticle(Particle.ENCHANT, top, 12, .3, .4, .3, .8);
                    if (t % 3 == 0) Sfx.play(p, Sfx.CRATE_TICK, 0.7f, 0.8f + t / 25f);
                } else if (t == 30) {
                    prize = w.spawn(top.clone().add(0, -0.3, 0), ItemDisplay.class, d -> {
                        d.setItemStack(plugin.cosmetics().displayItem(p, s.win));
                        d.setPersistent(false);
                        d.setTransformation(scaled(0.9f));
                    });
                    s.entities.add(prize);
                    reveal(s, top);
                } else if (t < 60) {
                    Location l = prize.getLocation().add(0, 0.035, 0);
                    l.setYaw(l.getYaw() + 12);
                    prize.teleport(l);
                    if (t == 46) {
                        s.entities.add(w.spawn(top.clone().add(0, 1.55, 0), TextDisplay.class, d -> {
                            Lang.Language lang = Lang.of(p);
                            d.text(Text.mm(s.win.coloredName(lang) + "\n" + s.win.rarity().tag(lang) + " " + s.win.kindLabel(lang)));
                            d.setBillboard(Display.Billboard.CENTER);
                            d.setPersistent(false);
                        }));
                    }
                } else if (t == 60) {
                    others(s, index);
                } else if (t < 160) {
                    Location l = prize.getLocation();
                    l.setYaw(l.getYaw() + 6);
                    prize.teleport(l);
                } else {
                    cancel();
                    close(s, true);
                    return;
                }
                t++;
            }
        }.runTaskTimer(plugin, 1L, 1L);
    }

    private static Transformation scaled(float s) {
        return new Transformation(new Vector3f(), new AxisAngle4f(), new Vector3f(s, s, s), new AxisAngle4f());
    }

    /** The big moment: title, chat, sound, particles and fireworks by rarity. */
    private void reveal(Session s, Location at) {
        Player p = s.player;
        Rarity r = s.win.rarity();
        World w = at.getWorld();
        Lang.Language l = Lang.of(p);
        String sub = s.dup ? Lang.t(l, "crate.sub.dup", s.refund) : Lang.t(l, "crate.sub.new", s.win.kindLabel(l).toLowerCase());
        p.showTitle(Title.title(Text.mm(s.win.coloredName(l)), Text.mm(sub),
                Title.Times.times(Duration.ofMillis(200), Duration.ofSeconds(3), Duration.ofMillis(600))));
        if (s.dup) Lang.msg(p, "crate.won.dup", s.win.coloredName(l), r.tag(l), s.refund);
        else Lang.msg(p, "crate.won", s.win.coloredName(l), r.tag(l));
        Sfx.play(p, switch (r) {
            case COMMON -> Sfx.CRATE_COMMON;
            case RARE -> Sfx.CRATE_RARE;
            case EPIC -> Sfx.CRATE_EPIC;
            case LEGENDARY, RELIC -> Sfx.CRATE_BIG;
        });
        Sfx.play(p, Sfx.CRATE, 0.6f, 1.2f);
        Sfx.play(p, Sfx.LEVELUP, 0.6f, r == Rarity.LEGENDARY ? 0.8f : 1.3f);
        Particle burst = switch (r) {
            case COMMON -> Particle.HAPPY_VILLAGER;
            case RARE -> Particle.GLOW;
            case EPIC -> Particle.WITCH;
            case LEGENDARY -> Particle.TOTEM_OF_UNDYING;
            case RELIC -> Particle.SOUL_FIRE_FLAME;
        };
        w.spawnParticle(burst, at.clone().add(0, .6, 0), 40, .4, .5, .4, .2);
        w.spawnParticle(Particle.TOTEM_OF_UNDYING, at.clone().add(0, .6, 0), 20, .3, .4, .3, .3);
        if (r.ordinal() >= Rarity.EPIC.ordinal()) {
            for (Player o : plugin.gameLobby().around(p)) {
                Lang.Language ol = Lang.of(o);
                Lang.msg(o, "crate.broadcast", p.getName(), s.win.coloredName(ol), r.tag(ol));
            }
            w.spawn(s.center.clone().add(.5, 2, .5), Firework.class, fw -> {
                FireworkMeta fm = fw.getFireworkMeta();
                fm.addEffect(FireworkEffect.builder().with(FireworkEffect.Type.BALL_LARGE)
                        .withColor(r == Rarity.RELIC ? Color.RED : r == Rarity.LEGENDARY ? Color.ORANGE : Color.FUCHSIA).withFade(Color.WHITE).trail(true).build());
                fm.setPower(1);
                fw.setFireworkMeta(fm);
            });
        }
    }

    /** Open the other 7 chests to show what the player could have won. */
    private void others(Session s, int chosenIndex) {
        Player p = s.player;
        for (int i = 0; i < s.chests.size(); i++) {
            if (i == chosenIndex) continue;
            Block b = s.chests.get(i);
            Location top = b.getLocation().add(.5, 1.1, .5);
            Cosmetic fake = roll(s.type);
            lid(b, true);
            s.entities.add(b.getWorld().spawn(top, ItemDisplay.class, d -> {
                d.setItemStack(plugin.cosmetics().displayItem(p, fake));
                d.setPersistent(false);
                d.setTransformation(scaled(0.5f));
            }));
            Lang.Language l = Lang.of(p);
            s.entities.add(b.getWorld().spawn(top.clone().add(0, .55, 0), TextDisplay.class, d -> {
                d.text(Text.mm("<dark_gray>" + fake.name(l) + "\n" + fake.rarity().tag(l)));
                d.setBillboard(Display.Billboard.CENTER);
                d.setPersistent(false);
                d.setTransformation(scaled(0.6f));
            }));
        }
        p.playSound(p.getLocation(), Sound.BLOCK_CHEST_OPEN, 0.5f, 1.3f);
        p.sendActionBar(Text.mm(Lang.t(p, "crate.others")));
    }

    private void close(Session s, boolean sendBack) {
        sessions.remove(s.player.getUniqueId());
        if (s.timeout != null) s.timeout.cancel();
        for (Entity e : s.entities) e.remove();
        for (Block b : s.chests) lid(b, false);
        slotUsed[s.slot] = false;
        Player p = s.player;
        if (sendBack && p.isOnline()) {
            p.teleport(returnSpot());
            plugin.lobby().sendToLobby(p, false);
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        Session s = sessions.get(e.getPlayer().getUniqueId());
        if (s != null) close(s, false);
    }
}
