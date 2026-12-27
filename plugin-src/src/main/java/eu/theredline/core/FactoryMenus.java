package eu.theredline.core;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.event.Listener;
import org.bukkit.inventory.ItemStack;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

/**
 * Redline Factory's tablet and what is behind it: daily quests, achievements, research (in the office),
 * rebirth perks (paid with tokens from rebirths), visiting other factories, the leaderboards - and the
 * leaderboards on the plaza.
 */
final class FactoryMenus implements Listener {
    private final Tycoon ty;

    FactoryMenus(Tycoon ty) {
        this.ty = ty;
    }

    private ItemStack icon(String model, String name, List<String> lore) {
        return PackIcons.model(Items.make(Material.PAPER, name, lore), model);
    }

    private static void click(Player p) {
        Sfx.play(p, Sfx.CLICK, 0.6f, 1f);
    }

    // ---------------------------------------------------------------- the tablet

    /**
     * The tablet: an overview on top (money, income, vault, rebirths, protection), then one row per topic with a
     * coloured name tag on the left - the factory, progress, fighting, the town - and help and close at the bottom.
     */
    void tablet(Player p) {
        // the leaderboards open from the lobby too, their way back must not
        if (!ty.isTycoon(p.getWorld())) return;
        Tycoon.Profile o = ty.profile(p.getUniqueId());
        questsFor(o);
        Menu m = Menu.paint(p, PackArt.Theme.TYCOON, 6, Lang.t(p, "rf.tab.title"));
        Tycoon.Site mine = ty.sites.get(p.getUniqueId());
        // the overview
        m.button(0, 9, MenuPaint.GREEN, icon("rf_ic_cash", Lang.t(p, "rf.tab.head", Disguise.shown(p)), Lang.lines(p, "rf.tab.head.lore", Tycoon.money(o.cash), Tycoon.money(ty.income(o)),
                Tycoon.money(o.vault), o.rebirths, o.tokens, o.protect > 0 ? Text.mmss(o.protect) : Lang.t(p, "word.off"))),
                Tycoon.money(o.cash) + "|~VÝDĚLEK " + Tycoon.money(ty.income(o)) + "/S", Tycoon.money(o.cash) + "|~INCOME " + Tycoon.money(ty.income(o)) + "/S", null);
        // the factory
        m.tag(9, MenuPaint.ORANGE, "TOVÁRNA", "FACTORY").wells(MenuPaint.ORANGE, 11, 7);
        m.set(11, icon("rf_ic_research", Lang.t(p, "rf.tab.research"), Lang.lines(p, o.bought.contains("office") ? "rf.tab.research.lore" : "rf.tab.research.locked")), e -> {
            click(p);
            if (o.bought.contains("office")) research(p);
            else Lang.msg(p, "rf.research.need");
        });
        m.set(12, icon("rf_ic_rebirth", Lang.t(p, "rf.tab.perks"), Lang.lines(p, "rf.tab.perks.lore", o.tokens, o.rebirths)), e -> { click(p); perks(p); });
        m.set(13, icon("rf_ic_custom", Lang.t(p, "rf.tab.custom"), Lang.lines(p, "rf.tab.custom.lore")), e -> { click(p); ty.custom.menu(p); });
        m.set(14, PackIcons.model(Items.make(Material.PAPER, Lang.t(p, "rf.tab.drone"), Lang.lines(p, "rf.tab.drone.lore", o.drone, FactoryDrone.MAX)), "rf_pet_c0"),
                e -> { click(p); ty.drone.menu(p); });
        if (mine != null) {
            boolean gateOpen = ty.combat.gateKeptOpen(mine);
            m.set(15, icon(gateOpen ? "rf_ic_gate_open" : "rf_ic_gate", Lang.t(p, gateOpen ? "rf.tab.gate.open" : "rf.tab.gate.locked"), Lang.lines(p, "rf.tab.gate.lore")), e -> {
                click(p);
                ty.combat.toggleGate(p, mine);
                tablet(p);
            });
        }
        if (mine != null && o.bought.contains("truck")) {
            m.set(16, PackIcons.model(Items.make(Material.PAPER, Lang.t(p, o.truckOff ? "rf.tab.truck.off" : "rf.tab.truck.on"), Lang.lines(p, "rf.tab.truck.lore")),
                    o.bought.contains("armor1") ? "rf_truck_armored" : "rf_truck"), e -> {
                click(p);
                ty.logistics.menu(p);
            });
        }
        if (mine != null) {
            long now = System.currentTimeMillis();
            boolean ready = now >= mine.turboReady;
            ItemStack turbo = icon("rf_ic_turbo", Lang.t(p, "rf.tab.turbo"), Lang.lines(p, "rf.tab.turbo.lore", ty.turboMs(o) / 1000,
                    ready ? Lang.t(p, "rf.tab.turbo.ready") : Text.mmss((int) ((mine.turboReady - now) / 1000))));
            m.set(17, ready ? Items.glow(turbo) : turbo, e -> {
                p.closeInventory();
                ty.startTurbo(p, mine);
            });
        }
        // progress
        m.tag(18, MenuPaint.GOLD, "POSTUP", "PROGRESS").wells(MenuPaint.GOLD, 20, 7);
        long open = o.quests.stream().filter(q -> !q.done).count();
        ItemStack quests = icon("rf_ic_quests", Lang.t(p, "rf.tab.quests"), Lang.lines(p, "rf.tab.quests.lore", open));
        m.set(20, open > 0 ? Items.glow(quests) : quests, e -> { click(p); quests(p); });
        m.set(21, icon("rf_ic_story", Lang.t(p, "rf.tab.story"), Lang.lines(p, "rf.tab.story.lore", Math.max(1, Math.min(o.story, FactoryStory.CHAPTERS.size())), FactoryStory.CHAPTERS.size())),
                e -> { click(p); ty.story.menu(p); });
        m.set(22, icon("rf_ic_ach", Lang.t(p, "rf.tab.ach"), Lang.lines(p, "rf.tab.ach.lore", o.achievements.size(), ACH.size())), e -> { click(p); achievements(p); });
        m.set(23, icon("rf_ic_stats", Lang.t(p, "rf.tab.stats"), Lang.lines(p, "rf.tab.stats.lore", Tycoon.money(o.lifetime), Tycoon.money(ty.income(o)),
                o.stat("products"), o.stat("golden"), o.stat("events"), o.likes, Tycoon.money(o.stat("stolen")), o.stat("orders"), o.stat("deliveries"), o.stat("raidersBeaten"))), e -> {});
        m.set(24, icon("rf_ic_coin", Lang.t(p, "rf.tab.orders"), Lang.lines(p, "rf.tab.orders.lore", ty.orders.state(p))), e -> { click(p); ty.orders.menu(p); });
        // fighting
        m.tag(27, MenuPaint.RED, "BOJ", "FIGHT").wells(MenuPaint.RED, 29, 7);
        m.set(29, icon("rf_ic_armory", Lang.t(p, "rf.tab.armory"), Lang.lines(p, "rf.tab.armory.lore")), e -> { click(p); ty.combat.armory(p); });
        FactoryGangs.Gang gang = ty.gangs.of(p.getUniqueId());
        m.set(30, icon("rf_ic_gang", Lang.t(p, "rf.tab.gang"), Lang.lines(p, "rf.tab.gang.lore",
                gang == null ? Lang.t(p, "rf.tab.gang.none") : "<" + gang.color + ">[" + gang.tag + "] " + gang.name)), e -> { click(p); ty.gangs.menu(p); });
        long wanted = ty.world.getPlayers().stream().map(x -> ty.profiles.get(x.getUniqueId())).filter(x -> x != null && ty.police.wanted(x)).count();
        m.set(31, icon("rf_ic_wanted", Lang.t(p, "rf.tab.wanted"), Lang.lines(p, "rf.tab.wanted.lore", wanted, o.heat, FactoryPolice.WANTED_HEAT)),
                e -> { click(p); ty.police.menu(p); });
        // the town
        m.tag(36, MenuPaint.GREEN, "MĚSTO", "TOWN").wells(MenuPaint.GREEN, 38, 7);
        m.set(38, icon("rf_ic_visit", Lang.t(p, "rf.tab.visit"), Lang.lines(p, "rf.tab.visit.lore")), e -> { click(p); visit(p); });
        m.set(39, icon("rf_ic_top", Lang.t(p, "rf.tab.top"), Lang.lines(p, "rf.tab.top.lore")), e -> { click(p); top(p); });
        if (mine != null) m.set(40, icon("rf_ic_home", Lang.t(p, "rf.tab.home"), Lang.lines(p, "rf.tab.home.lore")), e -> travel(p, ty.gate(mine)));
        int here = Math.min(Tycoon.districtOf(p.getLocation()), ty.districts.size() - 1);
        m.set(41, icon("rf_ic_plaza", Lang.t(p, "rf.tab.plaza"), Lang.lines(p, "rf.tab.plaza.lore")), e -> travel(p, ty.spawn(here)));
        m.set(42, Items.make(Material.CHEST, Lang.t(p, "rf.tab.del"), Lang.lines(p, "rf.tab.del.lore", o.stat("deliveries"))), e -> { click(p); ty.deliveries.menu(p); });
        // help, close
        m.close(p).button(48, 6, MenuPaint.BLUE, icon("rf_ic_help", Lang.t(p, "rf.tab.help"), Lang.lines(p, "rf.tab.help.lore")), null);
        m.fill(Material.GRAY_STAINED_GLASS_PANE);
        p.openInventory(m.getInventory());
        Sfx.play(p, Sfx.OPEN, 0.6f, 1f);
    }

    private void travel(Player p, Location to) {
        p.closeInventory();
        if (!ty.mayTravel(p)) return;
        p.teleport(to);
        p.playSound(to, Sound.ENTITY_ENDERMAN_TELEPORT, 0.6f, 1.2f);
    }

    // ---------------------------------------------------------------- research

    /** id (its icon is rf_ic_r_&lt;id&gt;), base price stage. */
    private static final Object[][] RESEARCH = {
            {"value", 2.0}, {"speed", 2.4}, {"crit", 3.0}, {"offline", 1.8}, {"luck", 2.6}, {"robots", 4.6}};
    static final int RESEARCH_MAX = 5;

    static long researchPrice(Tycoon.Profile o, String id, double base) {
        return Tycoon.researchPrice(o, base + o.level(id) * 1.55);
    }

    void research(Player p) {
        Tycoon.Profile o = ty.profile(p.getUniqueId());
        Menu m = Menu.paint(p, PackArt.Theme.TYCOON, 3, Lang.t(p, "rf.research.title"));
        for (int i = 0; i < RESEARCH.length; i++) {
            String id = (String) RESEARCH[i][0];
            double base = (double) RESEARCH[i][1];
            int lvl = o.level(id);
            long price = researchPrice(o, id, base);
            boolean max = lvl >= RESEARCH_MAX;
            List<String> lore = new ArrayList<>(Lang.lines(p, "rf.r." + id + ".lore"));
            lore.add("");
            lore.add(Lang.t(p, "rf.research.level", "■".repeat(lvl) + "<dark_gray>" + "■".repeat(RESEARCH_MAX - lvl)));
            lore.add(max ? Lang.t(p, "rf.research.max") : Lang.t(p, "rf.research.price", (o.cash >= price ? "<green>" : "<red>") + Tycoon.money(price)));
            ItemStack it = icon("rf_ic_r_" + id, Lang.t(p, "rf.r." + id), lore);
            if (lvl > 0) Items.glow(it);
            m.label(10 + i + (i >= 3 ? 1 : 0), Lang.t(p, "rf.r." + id));
            m.set(10 + i + (i >= 3 ? 1 : 0), it, e -> {
                if (max) return;
                if (o.cash < price) {
                    Sfx.play(p, Sfx.ERROR, 0.5f, 1f);
                    Lang.msg(p, "rf.needcash", Tycoon.moneyUp(price - o.cash));
                    return;
                }
                o.cash -= price;
                o.research.merge(id, 1, Integer::sum);
                ty.dirty();
                progress(o, "research", 1);
                p.playSound(p.getLocation(), Sound.BLOCK_ENCHANTMENT_TABLE_USE, 0.8f, 1.4f);
                Lang.msg(p, "rf.research.done", Lang.t(p, "rf.r." + id), o.level(id));
                research(p);
            });
        }
        m.set(22, Items.make(Material.ARROW, Lang.t(p, "word.back")), e -> { click(p); tablet(p); });
        m.fill(Material.GRAY_STAINED_GLASS_PANE);
        p.openInventory(m.getInventory());
    }

    // ---------------------------------------------------------------- rebirth perks

    /** id (its icon is rf_ic_p_&lt;id&gt;), max level (0 = none), tokens per level (the endless one: {@link Tycoon#legacyCost}). */
    private static final Object[][] PERKS = {
            {"investor", 10, 1}, {"head_start", 3, 1}, {"golden", 3, 1}, {"overclock", 3, 2}, {"lucky", 2, 1}, {"auto_truck", 1, 2}, {"legacy", 0, 0}};

    void perks(Player p) {
        Tycoon.Profile o = ty.profile(p.getUniqueId());
        Menu m = Menu.paint(p, PackArt.Theme.TYCOON, 3, Lang.t(p, "rf.perks.title", o.tokens));
        for (int i = 0; i < PERKS.length; i++) {
            String id = (String) PERKS[i][0];
            boolean endless = id.equals("legacy");
            int max = endless ? Integer.MAX_VALUE : (int) PERKS[i][1], cost = endless ? Tycoon.legacyCost(o) : (int) PERKS[i][2], lvl = o.perk(id);
            List<String> lore = new ArrayList<>(Lang.lines(p, "rf.pk." + id + ".lore"));
            lore.add("");
            lore.add(Lang.t(p, "rf.research.level", endless ? lvl : "■".repeat(lvl) + "<dark_gray>" + "■".repeat(max - lvl)));
            lore.add(lvl >= max ? Lang.t(p, "rf.research.max") : Lang.t(p, "rf.perks.cost", (o.tokens >= cost ? "<green>" : "<red>") + cost));
            ItemStack it = icon(endless ? "rf_ic_rebirth" : "rf_ic_p_" + id, Lang.t(p, "rf.pk." + id), lore);
            if (lvl > 0) Items.glow(it);
            m.set(10 + i, it, e -> {
                if (lvl >= max || o.perk(id) != lvl) return;
                if (o.tokens < cost) {
                    Sfx.play(p, Sfx.ERROR, 0.5f, 1f);
                    Lang.msg(p, "rf.perks.need");
                    return;
                }
                o.tokens -= cost;
                o.perks.merge(id, 1, Integer::sum);
                ty.dirty();
                Sfx.play(p, Sfx.LEVELUP, 0.8f, 1.2f);
                Lang.msg(p, "rf.perks.done", Lang.t(p, "rf.pk." + id));
                perks(p);
            });
        }
        m.set(22, Items.make(Material.ARROW, Lang.t(p, "word.back")), e -> { click(p); tablet(p); });
        m.fill(Material.GRAY_STAINED_GLASS_PANE);
        p.openInventory(m.getInventory());
    }

    // ---------------------------------------------------------------- the rebirth

    /** The purple pad: what a rebirth takes, what stays and what it gives; only Shift + click does it. */
    void rebirth(Player p, Tycoon.Site s) {
        Tycoon.Profile o = s.owner;
        if (!o.id.equals(p.getUniqueId()) || !s.active) return;
        Menu m = Menu.paint(p, PackArt.Theme.TYCOON, 4, Lang.t(p, "rf.reb.title", o.rebirths + 1));
        long price = Tycoon.rebirthPrice(o);
        double lost = o.cash + o.vault + o.carried + o.stat("term") + ty.logistics.onTheWay(o.id) + ty.logistics.lying(o.id) + s.airlift;
        int next = o.rebirths + 1;
        String opens = next == 3 ? "hq" : next == 5 ? "rocket" : next == 10 ? "ailab" : null;
        List<String> gain = new ArrayList<>(Lang.lines(p, "rf.reb.gain.lore", percent(o.rebirths), percent(next), Tycoon.tokensFor(o), Tycoon.rebirthCoins(o)));
        if (opens != null) gain.add(Lang.t(p, "rf.reb.opens", Lang.t(p, "rf.i." + opens)));
        if (Tycoon.fullRebirthsLeft(o) == 0) gain.addAll(Lang.lines(p, "rf.reb.fewer"));
        m.set(10, icon("rf_ic_wanted", Lang.t(p, "rf.reb.lose"), Lang.lines(p, "rf.reb.lose.lore", Tycoon.money(lost))), e -> {});
        m.set(13, icon("rf_ic_lock", Lang.t(p, "rf.reb.keep"), Lang.lines(p, "rf.reb.keep.lore", o.tokens)), e -> {});
        m.set(16, icon("rf_ic_rebirth", Lang.t(p, "rf.reb.gain"), gain), e -> {});
        boolean can = o.cash >= price;
        m.label(22, "REBIRTH|~SHIFT + KLIK", "REBIRTH|~SHIFT + CLICK");
        m.set(22, Items.make(can ? Material.LIME_DYE : Material.GRAY_DYE, Lang.t(p, "rf.reb.do"), Lang.lines(p, can ? "rf.reb.do.lore" : "rf.reb.do.poor", Tycoon.money(price), Tycoon.moneyUp(Math.max(0, price - o.cash)))), e -> {
            if (!e.isShiftClick()) {
                Lang.msg(p, "rf.reb.shift");
                return;
            }
            // the menu may have been open for a while: everything is looked at again
            if (ty.sites.get(p.getUniqueId()) != s || !s.active || !ty.everything(o)) {
                p.closeInventory();
                return;
            }
            if (ty.combat.fighting(p) || ty.raiders.active(s)) {
                Lang.msg(p, "rf.reb.fight");
                Sfx.play(p, Sfx.ERROR, 0.5f, 1f);
                return;
            }
            int before = o.rebirths;
            p.closeInventory();
            ty.rebirth(p, s);
            if (o.rebirths > before) reborn(o);
        });
        m.set(27, Items.make(Material.BARRIER, Lang.t(p, "word.close")), e -> p.closeInventory());
        m.fill(Material.GRAY_STAINED_GLASS_PANE);
        p.openInventory(m.getInventory());
        Sfx.play(p, Sfx.OPEN, 0.6f, 0.8f);
    }

    private static int percent(int rebirths) {
        return (int) Math.round((1 + 0.5 * rebirths) * 100);
    }

    /** After a rebirth: the bank's term deposit went with the run, the open quests get goals the new factory can reach. */
    void reborn(Tycoon.Profile o) {
        ty.logistics.closeTerm(o);
        List<Tycoon.Quest> done = new ArrayList<>(o.quests.stream().filter(q -> q.done).toList());
        o.quests.clear();
        o.quests.addAll(done);
        fillQuests(o);
    }

    // ---------------------------------------------------------------- daily quests

    /** Quests that follow a number in the statistics: looked at every second (see {@link #watch}). */
    private static final List<String> COUNTED = List.of("orders", "raidersBeaten", "convoys", "deliveries", "overdrives", "repairs");
    private static final List<String> QUESTS = List.of("collect", "produce", "buy", "events", "golden", "research", "orders", "raidersBeaten", "convoys", "deliveries", "overdrives", "repairs");

    /** Today's three quests (new ones every day; the goals depend on how big the factory is). */
    void questsFor(Tycoon.Profile o) {
        String today = LocalDate.now().toString();
        // (quests of an older version that don't exist any more: new ones)
        if (today.equals(o.questDay) && !o.quests.isEmpty() && o.quests.stream().allMatch(q -> QUESTS.contains(q.id))) return;
        o.questDay = today;
        o.quests.clear();
        fillQuests(o);
    }

    /** Can this quest be done today, by this factory, without anybody else on the server? */
    private boolean possible(Tycoon.Profile o, String id) {
        double reach = o.cash + Math.max(1, ty.income(o)) * 1800;
        return switch (id) {
            case "buy" -> {
                // three things that are open one after another and can be paid within half an hour
                double sum = 0;
                java.util.Set<String> have = new java.util.HashSet<>(o.bought);
                int n = 0;
                for (; n < 3; n++) {
                    Tycoon.Item best = null;
                    for (Tycoon.Item it : ty.items.values())
                        if (!have.contains(it.id()) && it.rebirths() <= o.rebirths && have.containsAll(List.of(it.needs())) && (best == null || it.price(o) < best.price(o))) best = it;
                    if (best == null) break;
                    have.add(best.id());
                    sum += best.price(o);
                }
                yield n == 3 && (o.bought.size() < 6 || sum <= reach);
            }
            case "events" -> o.bought.contains("d1");
            case "golden" -> Tycoon.goldenChance(o) > 0;
            case "research" -> {
                if (!o.bought.contains("office")) yield false;
                List<Long> open = new ArrayList<>();
                for (Object[] r : RESEARCH) if (o.level((String) r[0]) < RESEARCH_MAX) open.add(researchPrice(o, (String) r[0], (double) r[1]));
                open.sort(null);
                yield open.size() >= 2 && open.get(0) + open.get(1) <= reach;
            }
            case "orders" -> o.bought.contains("d2");
            case "raidersBeaten" -> o.bought.contains("hall_walls") && o.protect <= 0;
            case "convoys" -> o.protect <= 0 && o.gear.stream().map(FactoryCombat::gear).anyMatch(g -> g != null && (g.slot().equals("gun") || g.slot().equals("sword")));
            case "overdrives" -> o.bought.contains("d1");
            case "repairs" -> o.bought.contains("d2");
            default -> true;
        };
    }

    private void fillQuests(Tycoon.Profile o) {
        List<String> pool = new ArrayList<>(QUESTS);
        pool.removeIf(id -> !possible(o, id) || o.quests.stream().anyMatch(q -> q.id.equals(id)));
        List<String> pick = Tycoon.shuffled(pool, o.id.getMostSignificantBits() ^ o.questDay.hashCode() ^ o.rebirths * 31L);
        double inc = Math.max(1, ty.income(o));
        for (int i = 0; i < pick.size() && o.quests.size() < 3; i++) {
            String id = pick.get(i);
            double goal = switch (id) {
                case "collect" -> Tycoon.nice(Math.max(1000, inc * 900));
                case "produce" -> 300 + 100 * Math.min(o.rebirths, 5);
                case "buy", "overdrives" -> 3;
                case "golden" -> 30;
                case "orders", "raidersBeaten", "convoys" -> 1;
                default -> 2;
            };
            o.quests.add(new Tycoon.Quest(id, goal));
        }
        ty.dirty();
    }

    private final Map<java.util.UUID, long[]> counted = new HashMap<>();

    /** Every second: the numbers some quests follow, a new day, achievements for what the other parts count. */
    private void watch() {
        counted.keySet().removeIf(u -> {
            Player p = Bukkit.getPlayer(u);
            return p == null || !ty.isTycoon(p.getWorld());
        });
        for (Player p : ty.world.getPlayers()) {
            Tycoon.Profile o = ty.profiles.get(p.getUniqueId());
            if (o == null) continue;
            // midnight: the new day's quests without opening the tablet
            questsFor(o);
            long[] now = new long[COUNTED.size()];
            for (int i = 0; i < now.length; i++) now[i] = o.stat(COUNTED.get(i));
            long[] before = counted.put(p.getUniqueId(), now);
            if (before == null || java.util.Arrays.equals(before, now)) continue;
            for (int i = 0; i < now.length; i++) if (now[i] > before[i]) progress(o, COUNTED.get(i), now[i] - before[i]);
            checkAchievements(p, o);
        }
    }

    void progress(Tycoon.Profile o, String id, double amount) {
        if (o.quests.isEmpty()) return;
        for (Tycoon.Quest q : o.quests) {
            if (q.done || !q.id.equals(id)) continue;
            q.progress = Math.min(q.goal, q.progress + amount);
            if (q.progress < q.goal) continue;
            q.done = true;
            Player p = Bukkit.getPlayer(o.id);
            double cash = Math.max(500, ty.income(o) * 240);
            o.cash += cash;
            ty.dirty();
            if (p != null) {
                plugin().addCoins(p, 20, Lang.t(p, "rf.reason.quest"));
                Lang.msg(p, "rf.quest.done", Lang.t(p, "rf.q." + q.id, q.id.equals("collect") ? Tycoon.money(q.goal) : String.valueOf((long) q.goal)), Tycoon.money(cash));
                Sfx.play(p, Sfx.ACHIEVEMENT, 0.6f, 1.6f);
            }
        }
    }

    private RedlineCore plugin() {
        return ty.plugin;
    }

    void quests(Player p) {
        Tycoon.Profile o = ty.profile(p.getUniqueId());
        questsFor(o);
        Menu m = Menu.paint(p, PackArt.Theme.TYCOON, 3, Lang.t(p, "rf.quest.title"));
        for (int i = 0; i < o.quests.size(); i++) {
            Tycoon.Quest q = o.quests.get(i);
            String goal = q.id.equals("collect") ? Tycoon.money(q.goal) : String.valueOf((long) q.goal);
            String prog = q.id.equals("collect") ? Tycoon.money(q.progress) : String.valueOf((long) q.progress);
            int bar = (int) Math.round(10 * q.progress / q.goal);
            List<String> lore = List.of("", Lang.t(p, "rf.quest.progress", prog, goal), "<green>" + "■".repeat(bar) + "<dark_gray>" + "■".repeat(10 - bar), "",
                    q.done ? Lang.t(p, "rf.quest.claimed") : Lang.t(p, "rf.quest.reward"));
            ItemStack it = Items.make(q.done ? Material.LIME_DYE : Material.PAPER, Lang.t(p, "rf.q." + q.id, goal), lore);
            it = q.done ? it : PackIcons.model(it, "rf_ic_quests");
            m.set(11 + i * 2, it);
        }
        m.set(22, Items.make(Material.ARROW, Lang.t(p, "word.back")), e -> { click(p); tablet(p); });
        m.fill(Material.GRAY_STAINED_GLASS_PANE);
        p.openInventory(m.getInventory());
    }

    // ---------------------------------------------------------------- achievements

    record Ach(String id, int coins, Material icon) {}

    static final List<Ach> ACH = List.of(new Ach("first", 25, Material.DROPPER), new Ach("upgrader", 40, Material.BLAZE_POWDER), new Ach("hall", 75, Material.RED_CONCRETE),
            new Ach("office", 40, Material.BOOKSHELF), new Ach("all_droppers", 150, Material.HOPPER), new Ach("robots", 100, Material.IRON_BLOCK),
            new Ach("million", 50, Material.EMERALD), new Ach("billion", 200, Material.EMERALD_BLOCK), new Ach("trillion", 500, Material.BEACON),
            new Ach("everything", 200, Material.NETHER_STAR), new Ach("rebirth1", 100, Material.ENDER_PEARL), new Ach("rebirth5", 300, Material.ENDER_EYE),
            new Ach("rebirth10", 750, Material.DRAGON_EGG), new Ach("events10", 100, Material.BELL), new Ach("meteor5", 75, Material.MAGMA_BLOCK),
            new Ach("likes10", 75, Material.POPPY), new Ach("thief", 25, Material.IRON_SWORD),
            new Ach("products50k", 150, Material.CHEST), new Ach("golden500", 150, Material.GOLD_INGOT), new Ach("turbo25", 75, Material.REDSTONE_TORCH),
            new Ach("rocket5", 200, Material.FIREWORK_ROCKET), new Ach("hunter5", 100, Material.CROSSBOW), new Ach("streak7", 150, Material.CLOCK),
            new Ach("week", 250, Material.GOLDEN_HELMET), new Ach("story", 500, Material.ENCHANTED_BOOK), new Ach("rebirth25", 1500, Material.END_CRYSTAL),
            new Ach("orders10", 100, Material.WRITABLE_BOOK), new Ach("deliveries10", 100, Material.BUNDLE), new Ach("raiders5", 150, Material.SHIELD),
            new Ach("convoy3", 150, Material.MINECART), new Ach("overdrive25", 75, Material.LEVER));

    void checkAchievements(Player p, Tycoon.Profile o) {
        if (o.bought.contains("d1")) achievement(p, o, "first");
        if (o.bought.contains("u0")) achievement(p, o, "upgrader");
        if (o.bought.contains("hall_lights")) achievement(p, o, "hall");
        if (o.bought.contains("office")) achievement(p, o, "office");
        if (o.bought.contains("d9")) achievement(p, o, "all_droppers");
        if (o.bought.contains("robot4")) achievement(p, o, "robots");
        if (o.lifetime >= 1e6) achievement(p, o, "million");
        if (o.lifetime >= 1e9) achievement(p, o, "billion");
        if (o.lifetime >= 1e12) achievement(p, o, "trillion");
        if (ty.everything(o)) achievement(p, o, "everything");
        if (o.rebirths >= 1) achievement(p, o, "rebirth1");
        if (o.rebirths >= 5) achievement(p, o, "rebirth5");
        if (o.rebirths >= 10) achievement(p, o, "rebirth10");
        if (o.stat("events") >= 10) achievement(p, o, "events10");
        if (o.stat("meteors") >= 5) achievement(p, o, "meteor5");
        if (o.likes >= 10) achievement(p, o, "likes10");
        if (o.rebirths >= 25) achievement(p, o, "rebirth25");
        if (o.stat("products") >= 50_000) achievement(p, o, "products50k");
        if (o.stat("golden") >= 500) achievement(p, o, "golden500");
        if (o.stat("turbos") >= 25) achievement(p, o, "turbo25");
        if (o.stat("rockets") >= 5) achievement(p, o, "rocket5");
        if (o.stat("hunted") >= 5) achievement(p, o, "hunter5");
        if (o.stat("orders") >= 10) achievement(p, o, "orders10");
        if (o.stat("deliveries") >= 10) achievement(p, o, "deliveries10");
        if (o.stat("raidersBeaten") >= 5) achievement(p, o, "raiders5");
        if (o.stat("convoys") >= 3) achievement(p, o, "convoy3");
        if (o.stat("overdrives") >= 25) achievement(p, o, "overdrive25");
        if (o.stat("weekWins") >= 1) achievement(p, o, "week");
        if (o.story > FactoryStory.CHAPTERS.size()) achievement(p, o, "story");
    }

    void achievement(Player p, Tycoon.Profile o, String id) {
        if (!o.achievements.add(id)) return;
        ty.dirty();
        Ach a = ACH.stream().filter(x -> x.id().equals(id)).findFirst().orElse(null);
        if (a == null || p == null) return;
        plugin().addCoins(p, a.coins(), Lang.t(p, "rf.reason.ach"));
        p.showTitle(net.kyori.adventure.title.Title.title(Text.mm(Lang.t(p, "rf.ach.title")), Text.mm("<white>" + Lang.t(p, "rf.a." + id)),
                net.kyori.adventure.title.Title.Times.times(java.time.Duration.ofMillis(150), java.time.Duration.ofSeconds(2), java.time.Duration.ofMillis(400))));
        Lang.msg(p, "rf.ach.chat", Lang.t(p, "rf.a." + id), a.coins());
        Sfx.play(p, Sfx.ACHIEVEMENT, 0.8f, 1.2f);
    }

    void achievements(Player p) {
        Tycoon.Profile o = ty.profile(p.getUniqueId());
        Menu m = Menu.paint(p, PackArt.Theme.TYCOON, 6, Lang.t(p, "rf.ach.menu", o.achievements.size(), ACH.size()));
        for (int i = 0; i < ACH.size(); i++) {
            Ach a = ACH.get(i);
            boolean got = o.achievements.contains(a.id());
            ItemStack it = Items.make(got ? a.icon() : Material.GRAY_DYE, (got ? "<green>✔ " : "<gray>") + Lang.t(p, "rf.a." + a.id()),
                    List.of("<gray>" + Lang.t(p, "rf.a." + a.id() + ".lore"), "", Lang.t(p, "rf.ach.coins", a.coins())));
            if (got) Items.glow(it);
            m.set(i, it, e -> {});
        }
        m.set(49, Items.make(Material.ARROW, Lang.t(p, "word.back")), e -> { click(p); tablet(p); });
        m.fill(Material.GRAY_STAINED_GLASS_PANE);
        p.openInventory(m.getInventory());
    }

    // ---------------------------------------------------------------- visiting

    void visit(Player p) {
        if (!ty.isTycoon(p.getWorld())) return;
        Menu m = Menu.paint(p, PackArt.Theme.TYCOON, 5, Lang.t(p, "rf.visit.menu"));
        int n = 0;
        for (Tycoon.Site s : ty.sites.values()) {
            if (!s.active || n >= 21) continue;
            int slot = 10 + n % 7 + n / 7 * 9;
            n++;
            Tycoon.Profile o = s.owner;
            ItemStack head = Items.make(Material.PLAYER_HEAD, "<gold>" + o.name + (o.id.equals(p.getUniqueId()) ? " <gray>(" + Lang.t(p, "rf.visit.you") + ")" : ""),
                    Lang.lines(p, "rf.visit.lore", o.rebirths, o.bought.size(), ty.items.size(), o.likes, Tycoon.money(ty.income(o))));
            if (head.getItemMeta() instanceof org.bukkit.inventory.meta.SkullMeta sm) {
                Heads.owner(sm, Bukkit.getOfflinePlayer(o.id));
                head.setItemMeta(sm);
            }
            m.set(slot, head, e -> {
                p.closeInventory();
                if (!ty.mayTravel(p) || !s.active) return;
                p.teleport(new Location(ty.world, s.ox() + Tycoon.GATE_X, Tycoon.Y + 1, s.oz() + Tycoon.PLOT + 2.5, 180f, 0f));
                p.playSound(p.getLocation(), Sound.ENTITY_ENDERMAN_TELEPORT, 0.6f, 1.2f);
            });
        }
        m.set(40, Items.make(Material.ARROW, Lang.t(p, "word.back")), e -> { click(p); tablet(p); });
        m.fill(Material.GRAY_STAINED_GLASS_PANE);
        p.openInventory(m.getInventory());
    }

    // ---------------------------------------------------------------- leaderboards

    private static final Comparator<Tycoon.Profile> BY_REBIRTHS = (a, b) -> a.rebirths != b.rebirths ? b.rebirths - a.rebirths : Double.compare(b.lifetime, a.lifetime);
    private static final Comparator<Tycoon.Profile> BY_LIFETIME = (a, b) -> Double.compare(b.lifetime, a.lifetime);
    private static final Comparator<Tycoon.Profile> BY_LIKES = (a, b) -> b.likes - a.likes;

    void top(Player p) {
        Menu m = Menu.paint(p, PackArt.Theme.TYCOON, 3, Lang.t(p, "rf.top.title"));
        boolean inside = ty.isTycoon(p.getWorld());
        // from the lobby: somebody who never played gets no empty profile for looking
        Tycoon.Profile me = ty.profiles.get(p.getUniqueId());
        List<String> weekly = new ArrayList<>(board(p, byWeek(), o -> ty.madeThisWeek(o) + " ⚙"));
        weekly.add("");
        weekly.addAll(Lang.lines(p, "rf.top.week.lore", Tycoon.WEEK_PRIZES[0], Tycoon.WEEK_PRIZES[1], Tycoon.WEEK_PRIZES[2], me == null ? 0 : ty.madeThisWeek(me)));
        m.set(10, Items.glow(icon("rf_ic_top", Lang.t(p, "rf.top.week"), weekly)), e -> {});
        m.set(12, icon("rf_ic_rebirth", Lang.t(p, "rf.top.rebirths"), board(p, BY_REBIRTHS, o -> o.rebirths + " ⟳")), e -> {});
        m.set(14, icon("rf_ic_cash", Lang.t(p, "rf.top.lifetime"), board(p, BY_LIFETIME, o -> Tycoon.money(o.lifetime))), e -> {});
        m.set(16, icon("rf_ic_heart", Lang.t(p, "rf.top.likes"), board(p, BY_LIKES, o -> o.likes + " ❤")), e -> {});
        if (inside) m.set(22, Items.make(Material.ARROW, Lang.t(p, "word.back")), e -> { click(p); tablet(p); });
        else m.set(22, Items.make(Material.BARRIER, Lang.t(p, "word.close")), e -> p.closeInventory());
        m.fill(Material.GRAY_STAINED_GLASS_PANE);
        p.openInventory(m.getInventory());
    }

    private List<String> board(Player p, Comparator<Tycoon.Profile> by, java.util.function.Function<Tycoon.Profile, String> value) {
        List<String> l = new ArrayList<>();
        List<Tycoon.Profile> list = ty.ranked(by);
        String[] medal = {"<gold>", "<#c0c0c0>", "<#cd7f32>", "<gray>", "<gray>", "<gray>", "<gray>", "<gray>", "<gray>", "<gray>"};
        for (int i = 0; i < Math.min(10, list.size()); i++) {
            Tycoon.Profile o = list.get(i);
            l.add(medal[i] + "#" + (i + 1) + " <white>" + o.name + " <dark_gray>· <yellow>" + value.apply(o));
        }
        if (l.isEmpty()) l.add("<gray>-");
        return l;
    }

    /** The plaza's boards that are out right now: which list each one shows. */
    private final Map<TextDisplay, Integer> boards = new HashMap<>();

    void start() {
        Bukkit.getScheduler().runTaskTimer(ty.plugin, this::refresh, 1200L, 1200L);
        Bukkit.getScheduler().runTaskTimer(ty.plugin, this::watch, 20L, 20L);
    }

    private void refresh() {
        boards.keySet().removeIf(t -> !t.isValid());
        String[] keys = {"rf.top.week", "rf.top.rebirths", "rf.top.lifetime", "rf.top.likes"};
        List<Comparator<Tycoon.Profile>> by = List.of(byWeek(), BY_REBIRTHS, BY_LIFETIME, BY_LIKES);
        String[] medal = {"<gold>", "<#d0d0d8>", "<#cd7f32>", "<gray>", "<gray>"};
        for (Map.Entry<TextDisplay, Integer> b : boards.entrySet()) {
            int i = b.getValue();
            StringBuilder sb = new StringBuilder("<gold><bold>" + Lang.t(Lang.Language.CS, keys[i]) + "</bold>\n<gray>" + Lang.t(Lang.Language.EN, keys[i]) + "\n");
            List<Tycoon.Profile> list = ty.ranked(by.get(i));
            for (int k = 0; k < Math.min(5, list.size()); k++) {
                Tycoon.Profile o = list.get(k);
                if (i == 0 && ty.madeThisWeek(o) == 0) break;
                String v = i == 0 ? ty.madeThisWeek(o) + " ⚙" : i == 1 ? o.rebirths + " ⟳" : i == 2 ? Tycoon.money(o.lifetime) : o.likes + " ❤";
                sb.append("\n").append(medal[k]).append(k + 1).append(". <white>").append(o.name).append(" <dark_gray>· <yellow>").append(v);
            }
            if (i == 0) sb.append("\n\n<gray>").append(Lang.t(Lang.Language.CS, "rf.top.week.board")).append("\n<dark_gray>").append(Lang.t(Lang.Language.EN, "rf.top.week.board"));
            b.getKey().text(Text.mm(sb.toString()));
        }
    }

    private Comparator<Tycoon.Profile> byWeek() {
        return (a, b) -> Long.compare(ty.madeThisWeek(b), ty.madeThisWeek(a));
    }

    /** The three leaderboards on the plaza, refreshed every minute (in Czech and English, one line each). */
    void boards(int d) {
        double x0 = d * Tycoon.DISTRICT;
        for (int i = 0; i < FactoryTown.BOARDS.length; i++)
            boards.put(ty.sign(new Location(ty.world, x0 + FactoryTown.BOARDS[i] + 0.5, Tycoon.Y + 2.9, FactoryTown.BOARD_Z - 1.2), 1.0f, "", 140, null), i);
        refresh();
        // how to play, next to the spawn
        ty.sign(new Location(ty.world, x0 + 10.5, Tycoon.Y + 2.6, 44.6), 0.9f, Lang.t(Lang.Language.CS, "rf.info"), 140, null);
        ty.sign(new Location(ty.world, x0 - 8.5, Tycoon.Y + 2.6, 44.6), 0.9f, Lang.t(Lang.Language.EN, "rf.info"), 140, null);
    }

    static int seedRandom(String s) {
        return new Random(s.hashCode()).nextInt();
    }

    static Map<String, Integer> none() {
        return Map.of();
    }
}
