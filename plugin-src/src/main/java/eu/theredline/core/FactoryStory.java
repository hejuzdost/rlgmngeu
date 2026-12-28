package eu.theredline.core;

import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.time.Duration;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.ToLongFunction;

/**
 * Redline Factory's story, told by Ada, the factory's AI: ten chapters from a garage to the singularity. Each
 * chapter starts with a short film (the camera over the place it is about, Ada's lines as titles) and has a few
 * goals: something to build and always something to play, all of it possible alone. What a goal needs to happen
 * (a power cut, robbers, a meteor) is started for the player, it doesn't wait for chance. The first open goal is
 * on the sidebar, all of them in the tablet. Done: cash and coins, Ada's congratulations, the next film. Also the
 * daily bonus for coming to the factory (a streak: day 7 adds a rebirth token).
 */
final class FactoryStory {
    /** What has to be done for a goal, for the guide and for starting what it needs; NONE = just build it. */
    enum Act { NONE, OVERDRIVE, ORDER, DEPOSIT, TOWN, RAID, OUTAGE, REPAIR, DELIVERY, METEOR, ROCKET }

    /** One goal: its text key, the target, how far the player is. */
    record Goal(String key, long target, ToLongFunction<Tycoon.Profile> progress, Act act) {
        Goal(String key, long target, ToLongFunction<Tycoon.Profile> progress) {
            this(key, target, progress, Act.NONE);
        }
    }

    /** One chapter: its goals and the film's camera (plot-local, or the plaza). */
    record Chapter(List<Goal> goals, List<FactoryTutorial.Shot> film) {}

    private static long has(Tycoon.Profile o, String id) {
        return o.bought.contains(id) ? 1 : 0;
    }

    private static FactoryTutorial.Shot shot(boolean plaza, double[] from, double[] to, double[] look) {
        return new FactoryTutorial.Shot(plaza, from, to, look, 95);
    }

    private static double[] v(double x, double y, double z) {
        return new double[]{x, y, z};
    }

    static final List<Chapter> CHAPTERS = List.of(
            // 1 the garage
            new Chapter(List.of(new Goal("droppers", 3, o -> o.bought.stream().filter(b -> b.matches("d\\d")).count()), new Goal("walls", 1, o -> has(o, "hall_walls")),
                    new Goal("overdrive", 1, o -> o.stat("overdrives"), Act.OVERDRIVE)),
                    List.of(shot(false, v(48, 30, 120), v(48, 18, 80), v(48, 0, 40)), shot(false, v(14, 6, 50), v(30, 5, 48), v(25, 2, 39)))),
            // 2 the first order
            new Chapter(List.of(new Goal("rush", 1, o -> o.stat("rush"), Act.ORDER), new Goal("deposits", 3, o -> o.stat("deposits"), Act.DEPOSIT)),
                    List.of(shot(false, v(70, 7, 48), v(80, 6, 45), v(82, 2, 39)), shot(true, v(10, 14, 40), v(26, 7, 32), v(26, 3, 22)))),
            // 3 the competition
            new Chapter(List.of(new Goal("town", 1, o -> o.stat("deliveries") + o.stat("likesGiven") + o.stat("visits"), Act.TOWN),
                    new Goal("crime", 1, o -> o.stat("raidersBeaten") + o.stat("raids") + o.stat("bounties") + o.stat("hunted"), Act.RAID)),
                    List.of(shot(true, v(-60, 20, 6), v(60, 18, 6), v(0, 2, -48)), shot(false, v(48, 8, 104), v(48, 5, 99), v(48, 3, 95)))),
            // 4 expansion
            new Chapter(List.of(new Goal("office", 1, o -> has(o, "office")), new Goal("warehouse", 1, o -> has(o, "warehouse")), new Goal("truck", 1, o -> has(o, "truck")),
                    new Goal("orders", 3, o -> o.stat("orders"), Act.ORDER)),
                    List.of(shot(false, v(20, 18, 100), v(40, 14, 96), v(30, 4, 80)), shot(false, v(50, 17, 102), v(56, 15, 99), v(74, 4, 82)))),
            // 5 energy
            new Chapter(List.of(new Goal("power2", 1, o -> has(o, "power2")), new Goal("outage", 1, o -> o.stat("outages"), Act.OUTAGE),
                    new Goal("repairs", 3, o -> o.stat("repairs"), Act.REPAIR)),
                    List.of(shot(false, v(73, 24, 34), v(73, 18, 24), v(73, 2, 8)), shot(false, v(40, 6, 28), v(48, 5, 26), v(48, 2, 19)))),
            // 6 automation
            new Chapter(List.of(new Goal("robots", 1, o -> has(o, "robot4")), new Goal("upgraders", 4, o -> o.bought.stream().filter(b -> b.matches("u\\d")).count()),
                    new Goal("overdrives", 10, o -> o.stat("overdrives"), Act.OVERDRIVE)),
                    List.of(shot(false, v(10, 7, 30), v(80, 7, 30), v(48, 2, 39)), shot(false, v(60, 5, 46), v(78, 5, 46), v(72, 2, 39)))),
            // 7 the empire
            new Chapter(List.of(new Goal("rebirth1", 1, o -> Math.min(1, o.rebirths)), new Goal("raiders", 3, o -> o.stat("raidersBeaten"), Act.RAID)),
                    List.of(shot(false, v(48, 60, 150), v(48, 50, 70), v(48, 0, 45)), shot(false, v(80, 6, 70), v(88, 4, 69), v(87, 1, 65)))),
            // 8 the tycoon
            new Chapter(List.of(new Goal("rebirth3", 3, o -> Math.min(3, o.rebirths)), new Goal("hq", 1, o -> has(o, "hq")),
                    new Goal("deliveries", 5, o -> o.stat("deliveries"), Act.DELIVERY)),
                    List.of(shot(false, v(0, 40, 110), v(10, 50, 100), v(29, 30, 81)), shot(false, v(40, 30, 100), v(36, 46, 95), v(29, 40, 81)))),
            // 9 to space
            new Chapter(List.of(new Goal("rebirth5", 5, o -> Math.min(5, o.rebirths)), new Goal("meteor", 1, o -> o.stat("meteors"), Act.METEOR),
                    new Goal("rocket", 1, o -> o.stat("rockets"), Act.ROCKET)),
                    List.of(shot(false, v(100, 20, 104), v(95, 14, 99), v(75, 12, 81)), shot(false, v(62, 16, 103), v(88, 32, 101), v(75, 16, 81)))),
            // 10 the singularity
            new Chapter(List.of(new Goal("rebirth10", 10, o -> Math.min(10, o.rebirths)), new Goal("ailab", 1, o -> has(o, "ailab")),
                    new Goal("raiders", 8, o -> o.stat("raidersBeaten"), Act.RAID)),
                    List.of(shot(false, v(48, 30, 70), v(48, 22, 55), v(48, 12, 39)), shot(false, v(28, 24, 58), v(68, 24, 58), v(48, 15, 39)))));

    private final Tycoon ty;
    /** Whose chapter film may start from when on (not over the reward's title), whose daily bonus is due when. */
    private final Map<UUID, Long> filmAt = new HashMap<>(), dailyAt = new HashMap<>();
    /** When the next raid, power cut... may be started for somebody's goal. */
    private final Map<UUID, Long> help = new HashMap<>();
    private static final long FIRST_HELP = 45_000, HELP = 5 * 60_000;

    FactoryStory(Tycoon ty) {
        this.ty = ty;
    }

    void start() {
        Bukkit.getScheduler().runTaskTimer(ty.plugin, this::second, 40L, 20L);
    }

    Chapter current(Tycoon.Profile o) {
        return o.story >= 1 && o.story <= CHAPTERS.size() ? CHAPTERS.get(o.story - 1) : null;
    }

    static boolean done(Tycoon.Profile o, Chapter c) {
        for (Goal g : c.goals()) if (g.progress().applyAsLong(o) < g.target()) return false;
        return true;
    }

    /** On entering: the first chapter starts (its film after the tutorial and the first machine). */
    void enter(Player p) {
        Tycoon.Profile o = ty.profile(p.getUniqueId());
        filmAt.remove(p.getUniqueId());
        help.remove(p.getUniqueId());
        if (o.story == 0) {
            o.story = 1;
            ty.dirty();
        }
    }

    private void second() {
        long now = System.currentTimeMillis();
        for (Player p : ty.world.getPlayers()) {
            UUID u = p.getUniqueId();
            Tycoon.Profile o = ty.profiles.get(u);
            Tycoon.Site s = ty.sites.get(u);
            if (o == null || s == null || !s.active) continue;
            if (ty.tutorial.playing(p)) {
                // everything waits till the film is over and its last title gone
                if (dailyAt.containsKey(u)) dailyAt.put(u, now + 4000);
                continue;
            }
            Long due = dailyAt.get(u);
            if (due != null && now >= due && (o.tutorial || !o.bought.isEmpty())) {
                dailyAt.remove(u);
                bonus(p, o);
            }
            // finished chapters (several at once for veterans: rewarded quietly, the film only for the one reached)
            Chapter c = current(o);
            boolean advanced = false;
            while (c != null && done(o, c)) {
                reward(p, o, o.story);
                o.story++;
                if (o.story > CHAPTERS.size()) ty.menus.achievement(p, o, "story");
                ty.dirty();
                advanced = true;
                c = current(o);
            }
            if (c == null) continue;
            if (advanced) {
                filmAt.put(u, now + 6000);
                help.remove(u);
            }
            // which chapter's film was seen is saved, so a restart doesn't swallow one
            if (o.stat("film") < o.story) {
                if (filmAt.computeIfAbsent(u, k -> now + 4000) <= now && free(p, o, s)) {
                    filmAt.remove(u);
                    film(p, o.story);
                }
                continue;
            }
            help(p, o, s, now);
        }
    }

    /** Starts what an open goal needs: robbers, a power cut, a meteor. A while after the film, then every few minutes. */
    private void help(Player p, Tycoon.Profile o, Tycoon.Site s, long now) {
        if (help.computeIfAbsent(p.getUniqueId(), k -> now + FIRST_HELP) > now) return;
        for (Goal g : current(o).goals()) {
            if (g.progress().applyAsLong(o) >= g.target()) continue;
            boolean started = switch (g.act()) {
                case RAID -> !ty.events.busy(s) && !ty.orders.busy(s) && ty.raiders.start(s);
                case OUTAGE -> ty.events.force(s, p, "outage");
                case REPAIR -> ty.events.force(s, p, ty.rnd.nextBoolean() && s.has("power1") ? "outage" : "jam");
                case METEOR -> now - s.lastMove < 60_000 && ty.events.forceMeteor(s.district);
                default -> false;
            };
            if (!started) continue;
            help.put(p.getUniqueId(), now + HELP);
            return;
        }
        help.put(p.getUniqueId(), now + 10_000);
    }

    /** The chapter's open goals with something to do (not just to build), for the guide. */
    List<Goal> open(Tycoon.Profile o) {
        List<Goal> l = new ArrayList<>();
        Chapter c = current(o);
        if (c != null) for (Goal g : c.goals()) if (g.act() != Act.NONE && g.progress().applyAsLong(o) < g.target()) l.add(g);
        return l;
    }

    /** Is the player free for a film: in peace, with nothing in the hands, no menu open, at home or on the street? */
    private boolean free(Player p, Tycoon.Profile o, Tycoon.Site s) {
        // the very first film waits for the first machine: starting on arrival, it used to swallow the tutorial
        if (o.story == 1 && o.bought.isEmpty()) return false;
        Tycoon.Site here = ty.siteAt(p.getLocation());
        return ty.tutorial.calm(p) && o.carried < 1 && (here == null || here == s) && p.getNoDamageTicks() == 0 && p.getGameMode() != org.bukkit.GameMode.SPECTATOR
                && !ty.events.busy(s) && !ty.orders.busy(s) && !ty.deliveries.carrying(p)
                && !(p.getOpenInventory().getTopInventory().getHolder() instanceof Menu)
                && System.currentTimeMillis() - s.lastMove < 60_000;
    }

    /** The chapter's film: the title card, then Ada's lines over the places. */
    void film(Player p, int n) {
        Chapter c = CHAPTERS.get(n - 1);
        Tycoon.Profile o = ty.profile(p.getUniqueId());
        if (n == o.story && o.stat("film") < n) {
            o.stats.put("film", (long) n);
            ty.dirty();
        }
        List<String[]> captions = new ArrayList<>();
        captions.add(new String[]{"<gold><bold>" + Lang.t(p, "rf.st." + n + ".title"), Lang.t(p, "rf.st.film", n) + "\n" + Lang.t(p, "rf.st." + n + ".l1")});
        captions.add(new String[]{"<aqua>Ada", Lang.t(p, "rf.st." + n + ".l2")});
        Lang.msg(p, "rf.st.ada", Lang.t(p, "rf.st." + n + ".l1"));
        Lang.msg(p, "rf.st.ada", Lang.t(p, "rf.st." + n + ".l2"));
        ty.tutorial.film(p, c.film(), captions, () -> {
            Lang.msg(p, "rf.st.goals", n, Lang.t(p, "rf.st." + n + ".title"));
            for (Goal g : c.goals()) Lang.msg(p, "rf.st.goal", Lang.t(p, "rf.goal." + g.key(), g.target()));
        });
    }

    private void reward(Player p, Tycoon.Profile o, int n) {
        double cash = Math.max(400, ty.income(o) * 150);
        long coins = 20 + 10L * n;
        o.cash += cash;
        ty.plugin.addCoins(p, coins, Lang.t(p, "rf.reason.story"));
        p.showTitle(Title.title(Text.mm(Lang.t(p, "rf.st.done.title", n)), Text.mm(Lang.t(p, "rf.st.done.sub", Tycoon.money(cash), coins)),
                Title.Times.times(Duration.ofMillis(200), Duration.ofSeconds(3), Duration.ofMillis(500))));
        Lang.msg(p, "rf.st.ada", Lang.t(p, "rf.st." + n + ".end"));
        Sfx.play(p, Sfx.ACHIEVEMENT, 0.8f, 1.1f);
        if (n == CHAPTERS.size()) Lang.msg(p, "rf.st.finale");
    }

    /** The sidebar's line: the first open goal of the chapter. */
    String line(Player p, Tycoon.Profile o) {
        Chapter c = current(o);
        if (c == null) return null;
        for (Goal g : c.goals()) {
            long have = Math.min(g.target(), g.progress().applyAsLong(o));
            if (have < g.target()) return g.target() == 1 ? "@book " + Lang.t(p, "rf.goal." + g.key(), 1) + "\t"
                    : Lang.t(p, "rf.sb.story", o.story, Lang.t(p, "rf.goal." + g.key(), g.target()), have, g.target());
        }
        return null;
    }

    /** The tablet's story page: every chapter, done / now / locked, with the goals of the current one. */
    void menu(Player p) {
        Tycoon.Profile o = ty.profile(p.getUniqueId());
        Menu m = Menu.paint(p, PackArt.Theme.TYCOON, 4, Lang.t(p, "rf.st.menu"));
        for (int i = 0; i < CHAPTERS.size(); i++) {
            int n = i + 1;
            boolean done = o.story > n, now = o.story == n;
            List<String> lore = new ArrayList<>();
            lore.add(done ? Lang.t(p, "rf.st.state.done") : now ? Lang.t(p, "rf.st.state.now") : Lang.t(p, "rf.st.state.locked"));
            if (now) {
                lore.add("");
                for (Goal g : CHAPTERS.get(i).goals()) {
                    long have = Math.min(g.target(), g.progress().applyAsLong(o));
                    lore.add((have >= g.target() ? "<green>✔ " : "<gray>• ") + Lang.t(p, "rf.goal." + g.key(), g.target()) + " <dark_gray>(" + have + "/" + g.target() + ")");
                }
                lore.add("");
                lore.add(Lang.t(p, "rf.st.replay"));
            }
            ItemStack it = Items.make(done ? Material.ENCHANTED_BOOK : now ? Material.WRITABLE_BOOK : Material.BOOK,
                    Lang.t(p, "rf.st.chapter", n, Lang.t(p, "rf.st." + n + ".title")), lore);
            m.label(i < 5 ? 11 + i : 15 + i, n + ". " + Lang.t(p, "rf.st." + n + ".title"));
            m.set(i < 5 ? 11 + i : 15 + i, it, e -> {
                if (!now && !done) return;
                p.closeInventory();
                if (ty.tutorial.calm(p)) film(p, n);
                else Lang.msg(p, "rf.film.notnow");
            });
        }
        m.set(31, Items.make(Material.ARROW, Lang.t(p, "word.back")), e -> ty.menus.tablet(p));
        m.fill(Material.GRAY_STAINED_GLASS_PANE);
        p.openInventory(m.getInventory());
    }

    // ---------------------------------------------------------------- the daily bonus

    /** On entering: the bonus is due in a moment, but not into the tutorial or another film. */
    void daily(Player p) {
        dailyAt.put(p.getUniqueId(), System.currentTimeMillis() + 5000);
    }

    /** The first visit of the day: cash and coins, more for a streak; every 7th day in a row a perk token. */
    private void bonus(Player p, Tycoon.Profile o) {
        String today = LocalDate.now().toString();
        if (today.equals(o.loginDay)) return;
        o.streak = LocalDate.now().minusDays(1).toString().equals(o.loginDay) ? o.streak + 1 : 1;
        o.loginDay = today;
        int day = Math.min(7, o.streak);
        double cash = Math.max(o.bought.size() < 3 ? 40 : 300, ty.income(o) * (60 + 30 * day));
        long coins = 10L * day;
        o.cash += cash;
        boolean token = o.streak % 7 == 0;
        if (token) o.tokens++;
        if (o.streak >= 7) ty.menus.achievement(p, o, "streak7");
        ty.dirty();
        ty.plugin.addCoins(p, coins, Lang.t(p, "rf.reason.daily"));
        StringBuilder cal = new StringBuilder();
        for (int d = 1; d <= 7; d++) cal.append(d <= day ? "<gold>■ " : "<dark_gray>■ ");
        p.showTitle(Title.title(Text.mm(Lang.t(p, "rf.daily.title", o.streak)), Text.mm(cal.toString().trim()),
                Title.Times.times(Duration.ofMillis(300), Duration.ofSeconds(3), Duration.ofMillis(600))));
        Lang.msg(p, "rf.daily.chat", o.streak, Tycoon.money(cash), coins);
        if (token) Lang.msg(p, "rf.daily.token");
        Sfx.play(p, Sfx.CRATE_RARE);
    }
}
