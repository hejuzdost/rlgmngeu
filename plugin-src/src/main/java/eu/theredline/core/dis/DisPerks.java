package eu.theredline.core.dis;

import eu.theredline.core.Items;
import eu.theredline.core.Lang;
import eu.theredline.core.Menu;
import eu.theredline.core.PackArt;
import eu.theredline.core.PlayerData;
import eu.theredline.core.RedlineCore;
import eu.theredline.core.Sfx;
import eu.theredline.core.Text;
import eu.theredline.core.Vip;
import net.kyori.adventure.title.Title;
import org.bukkit.Color;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Sound;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.LeatherArmorMeta;

import java.time.Duration;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;

/**
 * What a player of Katastrofy grows with: XP and levels, skills (a point for every level), gear (for one round or for
 * good), three missions a day and the diary of disasters with medals. The game tells it what happened, this keeps the
 * score, pays and draws the menus.
 */
final class DisPerks {
    /** What hurts, for the skills and gear that help against it. */
    enum Hurt { WATER, FIRE, BLAST, WIND, SKY, GAS, DEBRIS, FALL, OTHER }

    enum Skill {
        HEALTH(Material.GOLDEN_APPLE, 3), SPEED(Material.SUGAR, 3), LEGS(Material.RABBIT_FOOT, 3), SWIM(Material.HEART_OF_THE_SEA, 3),
        FIRE(Material.MAGMA_CREAM, 3), BLAST(Material.TNT, 3), ANCHOR(Material.ANVIL, 3), REGEN(Material.GHAST_TEAR, 3), MAGNET(Material.LODESTONE, 3),
        METEO(Material.CLOCK, 1), SECOND(Material.TOTEM_OF_UNDYING, 1);

        final Material icon;
        final int max;

        Skill(Material icon, int max) {
            this.icon = icon;
            this.max = max;
        }

        /** Points for this rank. */
        int cost(int rank) {
            return this == METEO ? 2 : this == SECOND ? 4 : rank;
        }

        int level() {
            return this == SECOND ? 20 : 1;
        }

        String key() {
            return "dis.skill." + name().toLowerCase();
        }
    }

    enum Gear {
        MEDKIT(Material.RED_DYE, 1, 600, 40), UMBRELLA(Material.PAPER, 2, 900, 60), HELMET(Material.LEATHER_HELMET, 3, 1200, 60), LEAP(Material.FEATHER, 4, 3000, 150),
        VEST(Material.LEATHER_CHESTPLATE, 5, 1500, 80), MASK(Material.TURTLE_HELMET, 6, 1800, 80), HOOK(Material.TRIPWIRE_HOOK, 8, 4000, 150), BALLOON(Material.RED_DYE, 12, 6000, 300);

        final Material icon;
        final int level, price, rent;

        Gear(Material icon, int level, int price, int rent) {
            this.icon = icon;
            this.level = level;
            this.price = price;
            this.rent = rent;
        }

        String key() {
            return switch (this) {
                case LEAP -> "dis.leap";
                case BALLOON -> "dis.balloon";
                default -> "dis.gear." + name().toLowerCase();
            };
        }
    }

    enum Mission {
        SURVIVE(3, Material.TOTEM_OF_UNDYING), PLAY(6, Material.COMPASS), COINS(30, Material.COPPER_INGOT), GOLD(4, Material.GOLD_INGOT), RAINBOW(1, Material.NETHER_STAR),
        STREAK(2, Material.BLAZE_POWDER), UNHURT(1, Material.SHIELD), SHOVE(5, Material.WIND_CHARGE);

        final int goal;
        final Material icon;

        Mission(int goal, Material icon) {
            this.goal = goal;
            this.icon = icon;
        }

        String key() {
            return "dis.mission." + name().toLowerCase();
        }
    }

    static final int MAX_LEVEL = 50, SECOND_SLOT = 10, RESET_PRICE = 500;
    private static final int[] TITLES = {1, 5, 10, 15, 20, 30, 40, 50}, MEDALS = {1, 5, 15}, MEDAL_XP = {40, 100, 300}, MEDAL_COINS = {20, 60, 200};

    private final RedlineCore plugin;
    private final Disasters g;
    /** Bought for the next round only, and what everybody has with them in this one. */
    private final Map<UUID, Set<Gear>> rented = new HashMap<>(), active = new HashMap<>();
    private final Map<UUID, Long> hurtAt = new HashMap<>(), healedAt = new HashMap<>();
    private final Set<UUID> usedSecond = new HashSet<>();

    DisPerks(RedlineCore plugin, Disasters g) {
        this.plugin = plugin;
        this.g = g;
    }

    // ---------------------------------------------------------------- levels

    /** XP from this level to the next one: a survived round is about 100. */
    static long need(int level) {
        return 60 + 45L * level;
    }

    static int level(PlayerData d) {
        long left = d.disXp;
        int l = 1;
        while (l < MAX_LEVEL && left >= need(l)) left -= need(l++);
        return l;
    }

    private static long into(PlayerData d) {
        long left = d.disXp;
        for (int l = 1, now = level(d); l < now; l++) left -= need(l);
        return left;
    }

    int level(Player p) {
        return level(plugin.data(p));
    }

    static String title(Player viewer, int level) {
        int i = 0;
        while (i + 1 < TITLES.length && level >= TITLES[i + 1]) i++;
        return Lang.t(viewer, "dis.title." + i);
    }

    /** "12 (340/600 XP)", or just the level at the top. */
    String progress(Player p) {
        PlayerData d = plugin.data(p);
        int l = level(d);
        return l >= MAX_LEVEL ? l + " <gold>MAX" : l + " <dark_gray>(" + into(d) + "/" + need(l) + ")";
    }

    /** The level with a bar to the next one, for the board on the right. */
    String bar(Player p) {
        PlayerData d = plugin.data(p);
        int l = level(d);
        return l >= MAX_LEVEL ? l + " <gold>MAX" : "{bar:" + Math.round(into(d) * 100.0 / Math.max(1, need(l))) + ":#4fe3d8}" + l;
    }

    private static String bar(double share) {
        int n = (int) Math.round(Math.max(0, Math.min(1, share)) * 20);
        return "<green>" + "|".repeat(n) + "<dark_gray>" + "|".repeat(20 - n);
    }

    void xp(Player p, long amount) {
        if (amount <= 0) return;
        PlayerData d = plugin.data(p);
        int before = level(d);
        d.disXp += amount;
        plugin.dataStore().markDirty();
        int now = level(d);
        if (now == before) return;
        long coins = 0;
        for (int l = before + 1; l <= now; l++) coins += 10 + 2L * l + (l % 10 == 0 ? 400 : l % 5 == 0 ? 150 : 0);
        plugin.addCoins(p, coins, Lang.t(p, "dis.level.reason"));
        p.showTitle(Title.title(Text.mm(Lang.t(p, "dis.level.title", now)), Text.mm(Lang.t(p, "dis.level.sub", now - before)),
                Title.Times.times(Duration.ofMillis(150), Duration.ofSeconds(3), Duration.ofMillis(400))));
        Lang.msg(p, "dis.level.msg", now, now - before, coins);
        if (!title(p, before).equals(title(p, now))) Lang.msg(p, "dis.level.newtitle", title(p, now));
        for (Gear gear : Gear.values()) if (gear.level > before && gear.level <= now && gear.level > 1) Lang.msg(p, "dis.level.gear", Lang.t(p, gear.key()));
        if (before < SECOND_SLOT && now >= SECOND_SLOT) Lang.msg(p, "dis.level.slot");
        if (before < Skill.SECOND.level() && now >= Skill.SECOND.level()) Lang.msg(p, "dis.level.second", Lang.t(p, Skill.SECOND.key()));
        Sfx.play(p, Sfx.LEVELUP, 1f, 1f);
    }

    // ---------------------------------------------------------------- skills

    int rank(Player p, Skill s) {
        return Math.min(s.max, plugin.data(p).disSkills.getOrDefault(s.name(), 0));
    }

    private int points(Player p) {
        int spent = 0;
        for (Skill s : Skill.values()) for (int r = 1; r <= rank(p, s); r++) spent += s.cost(r);
        return level(p) - 1 - spent;
    }

    private static NamespacedKey key(Skill s) {
        return new NamespacedKey("rlgmng", "dis_" + s.name().toLowerCase());
    }

    private static void modify(Player p, Attribute a, Skill s, double amount, AttributeModifier.Operation op) {
        var at = p.getAttribute(a);
        if (at == null) return;
        at.removeModifier(key(s));
        if (amount != 0) at.addTransientModifier(new AttributeModifier(key(s), amount, op));
    }

    private void modifiers(Player p, boolean on) {
        AttributeModifier.Operation add = AttributeModifier.Operation.ADD_NUMBER;
        modify(p, Attribute.MAX_HEALTH, Skill.HEALTH, on ? rank(p, Skill.HEALTH) * 2 : 0, add);
        modify(p, Attribute.MOVEMENT_SPEED, Skill.SPEED, on ? rank(p, Skill.SPEED) * 0.05 : 0, AttributeModifier.Operation.ADD_SCALAR);
        modify(p, Attribute.SAFE_FALL_DISTANCE, Skill.LEGS, on ? rank(p, Skill.LEGS) : 0, add);
        modify(p, Attribute.WATER_MOVEMENT_EFFICIENCY, Skill.SWIM, on ? rank(p, Skill.SWIM) * 0.25 : 0, add);
        modify(p, Attribute.EXPLOSION_KNOCKBACK_RESISTANCE, Skill.BLAST, on ? rank(p, Skill.BLAST) * 0.2 : 0, add);
        modify(p, Attribute.KNOCKBACK_RESISTANCE, Skill.ANCHOR, on ? rank(p, Skill.ANCHOR) * 0.15 : 0, add);
    }

    /** What of this damage gets through the player's skills and gear. */
    double resist(Player p, Hurt h) {
        double f = switch (h) {
            case WATER -> (1 - 0.2 * rank(p, Skill.SWIM)) * (has(p, Gear.VEST) ? 0.5 : 1);
            case FIRE -> 1 - 0.2 * rank(p, Skill.FIRE);
            case BLAST -> (1 - 0.2 * rank(p, Skill.BLAST)) * (has(p, Gear.HELMET) ? 0.85 : 1);
            case DEBRIS -> has(p, Gear.HELMET) ? 0.45 : 1;
            case SKY -> umbrella(p) ? 0.1 : 1;
            case GAS -> has(p, Gear.MASK) ? 0.3 : 1;
            case WIND -> 1 - 0.15 * rank(p, Skill.ANCHOR);
            case FALL -> 1 - 0.2 * rank(p, Skill.LEGS);
            default -> 1;
        };
        // hail and falling roofs: an umbrella stops the small things, a helmet helps with both
        if (h == Hurt.SKY && f == 1 && has(p, Gear.HELMET)) f = 0.75;
        return f;
    }

    /** How much of a wind or a pull moves the player. */
    double pull(Player p) {
        return 1 - 0.2 * rank(p, Skill.ANCHOR);
    }

    double reach(Player p) {
        return 1.5 + rank(p, Skill.MAGNET);
    }

    void hurt(Player p) {
        hurtAt.put(p.getUniqueId(), System.currentTimeMillis());
    }

    /** Once a round a deadly hit leaves the player standing. */
    boolean secondChance(Player p) {
        if (rank(p, Skill.SECOND) == 0 || !usedSecond.add(p.getUniqueId())) return false;
        p.setHealth(Math.min(6, max(p)));
        p.setFireTicks(0);
        p.setNoDamageTicks(30);
        p.playEffect(org.bukkit.EntityEffect.PROTECTED_FROM_DEATH);
        p.showTitle(Title.title(Text.mm(Lang.t(p, "dis.second.title")), Text.mm(Lang.t(p, "dis.second.sub")), Title.Times.times(Duration.ZERO, Duration.ofSeconds(2), Duration.ofMillis(300))));
        return true;
    }

    static double max(Player p) {
        var a = p.getAttribute(Attribute.MAX_HEALTH);
        return a == null ? 20 : a.getValue();
    }

    // ---------------------------------------------------------------- a round

    boolean has(Player p, Gear gear) {
        return active.getOrDefault(p.getUniqueId(), Set.of()).contains(gear);
    }

    private boolean umbrella(Player p) {
        return "dis_umbrella".equals(Items.tag(p.getInventory().getItemInMainHand())) || "dis_umbrella".equals(Items.tag(p.getInventory().getItemInOffHand()));
    }

    private static boolean vip(Player p, Gear gear) {
        return gear == Gear.LEAP && Vip.tier(p) >= 1 || gear == Gear.BALLOON && Vip.tier(p) >= 2;
    }

    private int slots(Player p) {
        return level(p) >= SECOND_SLOT ? 2 : 1;
    }

    /** What the player owns and has picked, no more than there are slots. */
    private List<Gear> loadout(Player p) {
        PlayerData d = plugin.data(p);
        List<Gear> l = new ArrayList<>();
        for (Gear gear : Gear.values()) if (d.disLoadout.contains(gear.name()) && d.disGear.contains(gear.name()) && l.size() < slots(p)) l.add(gear);
        return l;
    }

    /** The skills start working (before the health is filled up). */
    void enter(Player p) {
        UUID u = p.getUniqueId();
        usedSecond.remove(u);
        hurtAt.remove(u);
        healedAt.remove(u);
        modifiers(p, true);
    }

    /** Back in the lobby or gone: nothing of it stays on the player. */
    void leave(Player p) {
        modifiers(p, false);
        active.remove(p.getUniqueId());
    }

    /** What was rented stays paid for until they play a round. */
    void quit(UUID u) {
        active.remove(u);
        hurtAt.remove(u);
        healedAt.remove(u);
        usedSecond.remove(u);
    }

    void equip(Player p) {
        Set<Gear> l = EnumSet.noneOf(Gear.class);
        l.addAll(loadout(p));
        Set<Gear> r = rented.remove(p.getUniqueId());
        if (r != null) l.addAll(r);
        for (Gear gear : Gear.values()) if (vip(p, gear)) l.add(gear);
        active.put(p.getUniqueId(), l);
        var inv = p.getInventory();
        for (Gear gear : l) {
            ItemStack it = Items.tag(item(p, gear, Lang.lines(p, gear.key() + ".lore")), gear == Gear.LEAP ? "dis_leap" : gear == Gear.BALLOON ? "dis_balloon" : "dis_" + gear.name().toLowerCase());
            switch (gear) {
                case LEAP -> inv.setItem(0, it);
                case BALLOON -> inv.setItem(1, it);
                case HOOK -> inv.setItem(2, it);
                case MEDKIT -> inv.setItem(3, it);
                case UMBRELLA -> inv.setItemInOffHand(it);
                case VEST -> inv.setChestplate(it);
                case HELMET -> inv.setHelmet(it);
                case MASK -> {
                    if (l.contains(Gear.HELMET)) inv.setItem(5, it);
                    else inv.setHelmet(it);
                }
            }
        }
    }

    private ItemStack item(Player p, Gear gear, List<String> lore) {
        ItemStack it = Items.make(gear.icon, Lang.t(p, gear.key()), lore);
        var meta = it.getItemMeta();
        if (meta instanceof LeatherArmorMeta lm) lm.setColor(gear == Gear.HELMET ? Color.fromRGB(0xFFC61A) : Color.fromRGB(0xFF6A13));
        String model = switch (gear) {
            case BALLOON -> "dis_balloon";
            case UMBRELLA -> "dis_umbrella";
            case MEDKIT -> "dis_medkit";
            default -> null;
        };
        if (model != null) meta.setItemModel(new NamespacedKey("rlgmng", model));
        it.setItemMeta(meta);
        return it;
    }

    /** Once a second for everyone alive: healing, the float vest. */
    void second(Player p, boolean canHeal) {
        int r = rank(p, Skill.REGEN);
        UUID u = p.getUniqueId();
        long now = System.currentTimeMillis();
        if (r == 0 || !canHeal || now - hurtAt.getOrDefault(u, 0L) < 5000 || now - healedAt.getOrDefault(u, 0L) < (15 - 4L * r) * 1000 || p.getHealth() >= max(p)) return;
        healedAt.put(u, now);
        p.setHealth(Math.min(max(p), p.getHealth() + 1));
    }

    /** The vest keeps its owner on the surface; sneaking dives. */
    void floatUp(Player p) {
        if (has(p, Gear.VEST) && !p.isSneaking() && p.getEyeLocation().getBlock().getType() == Material.WATER) p.setVelocity(p.getVelocity().setY(0.32));
    }

    // ---------------------------------------------------------------- what happened

    void played(Player p) {
        mission(p, Mission.PLAY, 1);
    }

    /** Out of the round: something for the time they lasted. */
    void died(Player p, int seconds) {
        xp(p, 10 + seconds / 3);
    }

    void survived(Player p, List<DisEvent.Kind> kinds, int seconds, boolean unhurt) {
        PlayerData d = plugin.data(p);
        mission(p, Mission.SURVIVE, 1);
        if (d.disStreak >= Mission.STREAK.goal) mission(p, Mission.STREAK, Mission.STREAK.goal);
        if (unhurt) mission(p, Mission.UNHURT, 1);
        long xp = 60 + 5L * Math.min(d.disStreak, 10) + seconds / 3 + 40L * (kinds.size() - 1);
        for (DisEvent.Kind k : kinds) {
            int n = d.disKinds.merge(k.name(), 1, Integer::sum);
            for (int i = 0; i < MEDALS.length; i++) {
                if (n != MEDALS[i]) continue;
                xp += MEDAL_XP[i];
                plugin.addCoins(p, MEDAL_COINS[i], Lang.t(p, "dis.medal.reason"));
                Lang.msg(p, "dis.medal." + i, Lang.t(p, k.key()), MEDAL_COINS[i], MEDAL_XP[i]);
                Sfx.play(p, Sfx.ACHIEVEMENT, 0.8f, 1f);
            }
        }
        Lang.msg(p, "dis.xp.round", xp);
        xp(p, xp);
    }

    void picked(Player p, DisLoot.Type type) {
        PlayerData d = plugin.data(p);
        d.disCoins++;
        mission(p, Mission.COINS, 1);
        if (type == DisLoot.Type.GOLD) mission(p, Mission.GOLD, 1);
        if (type == DisLoot.Type.RAINBOW) mission(p, Mission.RAINBOW, 1);
        xp(p, type.xp);
    }

    void shoved(Player p) {
        mission(p, Mission.SHOVE, 1);
    }

    /** Today's three, the same for everybody. */
    static List<Mission> today() {
        List<Mission> l = new ArrayList<>(List.of(Mission.values()));
        Collections.shuffle(l, new Random(LocalDate.now().toEpochDay() * 7919));
        return l.subList(0, 3);
    }

    private Map<String, Integer> missions(PlayerData d) {
        long day = LocalDate.now().toEpochDay();
        if (d.disMissionDay != day) {
            d.disMissionDay = day;
            d.disMissions.clear();
        }
        return d.disMissions;
    }

    private void mission(Player p, Mission m, int n) {
        if (!today().contains(m)) return;
        PlayerData d = plugin.data(p);
        Map<String, Integer> all = missions(d);
        int had = all.getOrDefault(m.name(), 0);
        if (had < 0) return;
        if (had + n < m.goal) {
            all.put(m.name(), had + n);
            plugin.dataStore().markDirty();
            return;
        }
        all.put(m.name(), -1);
        Lang.msg(p, "dis.mission.done", Lang.t(p, m.key(), m.goal), 40, 150);
        Sfx.play(p, Sfx.ACHIEVEMENT, 0.9f, 1f);
        plugin.gameCoins(p, 40, Lang.t(p, "dis.mission.reason"));
        if (today().stream().allMatch(o -> all.getOrDefault(o.name(), 0) < 0)) {
            Lang.msg(p, "dis.mission.all", 100);
            plugin.gameCoins(p, 100, Lang.t(p, "dis.mission.reason"));
        }
        xp(p, 150);
    }

    /** When they walk in: what there is to do today. */
    void greet(Player p) {
        Map<String, Integer> all = missions(plugin.data(p));
        long open = today().stream().filter(m -> all.getOrDefault(m.name(), 0) >= 0).count();
        if (open > 0) Lang.msg(p, "dis.mission.open", open);
        int pts = points(p);
        if (pts > 0) Lang.msg(p, "dis.skill.points.msg", pts);
    }

    // ---------------------------------------------------------------- the menus

    /** The way between the four menus, in the last row. */
    private void tabs(Menu m, Player p, int rows, int here) {
        int row = (rows - 1) * 9;
        ItemStack[] icons = {Items.make(Material.ENCHANTED_BOOK, Lang.t(p, "dis.menu.skills")), Items.make(Material.LEATHER_CHESTPLATE, Lang.t(p, "dis.menu.gear")),
                Items.make(Material.COMPASS, Lang.t(p, "dis.menu.missions")), Items.make(Material.BOOK, Lang.t(p, "dis.menu.diary"))};
        for (int i = 0; i < 4; i++) {
            int n = i;
            String[][] names = {{"SKILLY", "SKILLS"}, {"VÝBAVA", "GEAR"}, {"MISE", "MISSIONS"}, {"DENÍK", "DIARY"}};
            m.foot(row + i * 2, i == here, icons[i], names[i][0], names[i][1], e -> open(p, n));
        }
        m.fill(Material.BLACK_STAINED_GLASS_PANE);
        p.openInventory(m.getInventory());
    }

    void open(Player p, int tab) {
        if (!g.isPlaying(p)) return;
        switch (tab) {
            case 0 -> skills(p);
            case 1 -> gear(p);
            case 2 -> missionsMenu(p);
            default -> diary(p);
        }
    }

    private void no(Player p) {
        p.playSound(p.getLocation(), Sound.ENTITY_VILLAGER_NO, 0.8f, 1f);
    }

    private void skills(Player p) {
        Menu m = Menu.paint(p, PackArt.Theme.SHOP, 5, Lang.t(p, "dis.menu.skills.title"));
        int points = points(p);
        m.set(4, Items.make(Material.EXPERIENCE_BOTTLE, Lang.t(p, "dis.skill.points", points), Lang.lines(p, "dis.skill.points.lore", progress(p))));
        int[] slots = {10, 11, 12, 13, 14, 15, 16, 20, 21, 23, 24};
        for (Skill s : Skill.values()) {
            int r = rank(p, s);
            boolean full = r >= s.max, locked = level(p) < s.level();
            String state = full ? Lang.t(p, "dis.skill.full") : locked ? Lang.t(p, "dis.skill.locked", s.level()) : Lang.t(p, points >= s.cost(r + 1) ? "dis.skill.buy" : "dis.skill.poor", s.cost(r + 1));
            ItemStack it = Items.make(s.icon, Lang.t(p, s.key()) + " <gray>" + r + "/" + s.max, Lang.lines(p, "dis.skill.lore", Lang.t(p, s.key() + ".lore"), state));
            if (s.name().startsWith("FIRE")) m.label(slots[s.ordinal()], "OHEŇ " + r + "/" + s.max, "FIRE " + r + "/" + s.max);
            m.set(slots[s.ordinal()], r > 0 ? Items.glow(it) : it, e -> {
                int now = rank(p, s);
                if (now >= s.max || level(p) < s.level() || points(p) < s.cost(now + 1)) no(p);
                else {
                    plugin.data(p).disSkills.put(s.name(), now + 1);
                    plugin.dataStore().markDirty();
                    Sfx.play(p, Sfx.CONFIRM, 0.8f, 1.1f);
                }
                open(p, 0);
            });
        }
        if (!plugin.data(p).disSkills.isEmpty()) m.set(31, Items.make(Material.GRINDSTONE, Lang.t(p, "dis.skill.reset"), Lang.lines(p, "dis.skill.reset.lore", Text.fmt(RESET_PRICE))), e -> {
            if (!e.isShiftClick()) return;
            if (!plugin.takeCoins(p, RESET_PRICE)) {
                Lang.msg(p, "dis.shop.poor", Text.fmt(RESET_PRICE));
                no(p);
                return;
            }
            plugin.data(p).disSkills.clear();
            plugin.dataStore().markDirty();
            Sfx.play(p, Sfx.CONFIRM, 0.8f, 0.8f);
            open(p, 0);
        });
        tabs(m, p, 5, 0);
    }

    /** Left click: buy for good, or pack and unpack what one owns. Right click: for one round. */
    private void gear(Player p) {
        Menu m = Menu.paint(p, PackArt.Theme.SHOP, 4, Lang.t(p, "dis.menu.gear.title"));
        PlayerData d = plugin.data(p);
        List<Gear> packed = loadout(p);
        m.set(4, Items.make(Material.CHEST, Lang.t(p, "dis.gear.slots", packed.size(), slots(p)), Lang.lines(p, slots(p) == 1 ? "dis.gear.slots.lore" : "dis.gear.slots.lore2", SECOND_SLOT)));
        int[] slots = {10, 11, 12, 13, 14, 15, 16, 22};
        for (Gear gear : Gear.values()) {
            boolean own = d.disGear.contains(gear.name()), in = packed.contains(gear), rent = rented.getOrDefault(p.getUniqueId(), Set.of()).contains(gear), free = vip(p, gear);
            String state = free ? Lang.t(p, "dis.gear.free") : own ? Lang.t(p, in ? "dis.gear.packed" : "dis.gear.owned")
                    : (level(p) >= gear.level ? Lang.t(p, "dis.gear.buy", Text.fmt(gear.price)) : Lang.t(p, "dis.gear.locked", gear.level, Text.fmt(gear.price)));
            if (!free && !in) state += "\n" + (rent ? Lang.t(p, "dis.gear.rented") : Lang.t(p, "dis.gear.rent", Text.fmt(gear.rent)));
            ItemStack it = item(p, gear, Lang.lines(p, "dis.skill.lore", Lang.t(p, gear.key() + ".lore"), state));
            m.set(slots[gear.ordinal()], free || in || rent ? Items.glow(it) : it, e -> {
                click(p, gear, e.isRightClick());
                open(p, 1);
            });
        }
        tabs(m, p, 4, 1);
    }

    private void click(Player p, Gear gear, boolean right) {
        PlayerData d = plugin.data(p);
        String id = gear.name();
        if (vip(p, gear)) return;
        Set<Gear> r = rented.computeIfAbsent(p.getUniqueId(), k -> EnumSet.noneOf(Gear.class));
        boolean own = d.disGear.contains(id);
        if (right) {
            if (r.contains(gear) || loadout(p).contains(gear)) return;
            if (pay(p, gear.rent)) {
                r.add(gear);
                Lang.msg(p, "dis.shop.bought", Text.fmt(gear.rent));
            }
            return;
        }
        if (!own) {
            if (level(p) < gear.level) {
                Lang.msg(p, "dis.gear.locked.msg", gear.level);
                no(p);
                return;
            }
            if (!pay(p, gear.price)) return;
            d.disGear.add(id);
            if (loadout(p).size() < slots(p)) d.disLoadout.add(id);
            Lang.msg(p, "dis.gear.bought", Lang.t(p, gear.key()));
            plugin.dataStore().markDirty();
            return;
        }
        if (d.disLoadout.remove(id)) {
            plugin.dataStore().markDirty();
            return;
        }
        // no room: the newest choice takes the place of the first one
        if (loadout(p).size() >= slots(p)) d.disLoadout.remove(loadout(p).get(0).name());
        d.disLoadout.add(id);
        plugin.dataStore().markDirty();
        Sfx.play(p, Sfx.CONFIRM, 0.6f, 1.2f);
    }

    private boolean pay(Player p, long price) {
        if (!plugin.takeCoins(p, price)) {
            Lang.msg(p, "dis.shop.poor", Text.fmt(price));
            no(p);
            return false;
        }
        Sfx.play(p, Sfx.COIN, 0.8f, 1.2f);
        return true;
    }

    private void missionsMenu(Player p) {
        Menu m = Menu.paint(p, PackArt.Theme.SHOP, 4, Lang.t(p, "dis.menu.missions.title"));
        PlayerData d = plugin.data(p);
        int l = level(d);
        m.set(4, Items.make(Material.EXPERIENCE_BOTTLE, Lang.t(p, "dis.profile", l, title(p, l)), Lang.lines(p, "dis.profile.lore",
                bar(l >= MAX_LEVEL ? 1 : into(d) / (double) need(l)), progress(p), d.disSurvived, d.disGames, d.disBestStreak, d.disCoins)));
        Map<String, Integer> all = missions(d);
        int slot = 11;
        for (Mission q : today()) {
            int n = all.getOrDefault(q.name(), 0);
            boolean done = n < 0;
            ItemStack it = Items.make(done ? Material.LIME_DYE : q.icon, (done ? "<green><bold>✔ " : "<gold><bold>") + Lang.t(p, q.key(), q.goal),
                    Lang.lines(p, done ? "dis.mission.lore.done" : "dis.mission.lore", bar(done ? 1 : n / (double) q.goal), done ? q.goal : n, q.goal, 40, 150));
            m.set(slot, it);
            slot += 2;
        }
        m.set(22, Items.make(Material.CHEST, Lang.t(p, "dis.mission.bonus"), Lang.lines(p, "dis.mission.bonus.lore", 100)));
        tabs(m, p, 4, 2);
    }

    private void diary(Player p) {
        Menu m = Menu.paint(p, PackArt.Theme.SHOP, 6, Lang.t(p, "dis.menu.diary.title"));
        PlayerData d = plugin.data(p);
        int slot = 9, seen = 0, gold = 0;
        for (DisEvent.Kind k : DisEvent.Kind.values()) {
            int n = d.disKinds.getOrDefault(k.name(), 0), medal = 0;
            while (medal < MEDALS.length && n >= MEDALS[medal]) medal++;
            if (n > 0) seen++;
            if (medal == MEDALS.length) gold++;
            String next = medal == MEDALS.length ? Lang.t(p, "dis.diary.max") : Lang.t(p, "dis.diary.next", Lang.t(p, "dis.diary.medal." + medal), n, MEDALS[medal], MEDAL_COINS[medal]);
            String name = (medal == 0 ? "<gray>" : new String[]{"<#cd7f32>● ", "<#d8d8d8>● ", "<gold>● "}[medal - 1]) + Lang.t(p, k.key());
            ItemStack it = Items.make(n > 0 ? k.icon : Material.GRAY_DYE, name, Lang.lines(p, "dis.diary.lore", Lang.t(p, k.key() + ".how"), n, next));
            m.set(slot++, medal == MEDALS.length ? Items.glow(it) : it);
        }
        m.set(4, Items.make(Material.BOOK, Lang.t(p, "dis.diary.head", seen, DisEvent.Kind.values().length), Lang.lines(p, "dis.diary.head.lore", gold)));
        tabs(m, p, 6, 3);
    }
}
