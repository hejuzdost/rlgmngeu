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
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.function.ToLongFunction;

/**
 * Redline Factory's story, told by Ada, the factory's AI: ten chapters from a garage to the singularity. Each
 * chapter starts with a short film (the camera over the place it is about, Ada's lines as titles) and has a
 * few goals; the first open one is on the sidebar, all of them in the tablet. Done: cash and coins, Ada's
 * congratulations, the next chapter's film. Also the daily bonus for coming to the factory (a streak: day 7
 * adds a rebirth token).
 */
final class FactoryStory {
    /** One goal: its text key, the target, how far the player is. */
    record Goal(String key, long target, ToLongFunction<Tycoon.Profile> progress) {}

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
            new Chapter(List.of(new Goal("droppers", 3, o -> o.bought.stream().filter(b -> b.matches("d\\d")).count()), new Goal("walls", 1, o -> has(o, "hall_walls"))),
                    List.of(shot(false, v(48, 30, 120), v(48, 18, 80), v(48, 0, 40)), shot(false, v(14, 6, 50), v(30, 5, 48), v(25, 2, 39)))),
            // 2 the first order
            new Chapter(List.of(new Goal("rush", 1, o -> o.stat("rush")), new Goal("deposits", 3, o -> o.stat("deposits"))),
                    List.of(shot(false, v(70, 7, 48), v(80, 6, 45), v(82, 2, 39)), shot(true, v(10, 14, 40), v(26, 7, 32), v(26, 3, 22)))),
            // 3 the competition
            new Chapter(List.of(new Goal("like", 1, o -> o.stat("likesGiven")), new Goal("visits", 2, o -> o.stat("visits")), new Goal("crime", 1, o -> o.stat("raids") + o.stat("bounties"))),
                    List.of(shot(true, v(-60, 20, 6), v(60, 18, 6), v(0, 2, -48)), shot(false, v(48, 8, 104), v(48, 5, 99), v(48, 3, 95)))),
            // 4 expansion
            new Chapter(List.of(new Goal("office", 1, o -> has(o, "office")), new Goal("warehouse", 1, o -> has(o, "warehouse")), new Goal("truck", 1, o -> has(o, "truck"))),
                    List.of(shot(false, v(20, 18, 100), v(40, 14, 96), v(30, 4, 80)), shot(false, v(50, 17, 102), v(56, 15, 99), v(74, 4, 82)))),
            // 5 energy
            new Chapter(List.of(new Goal("power2", 1, o -> has(o, "power2")), new Goal("outage", 1, o -> o.stat("outages"))),
                    List.of(shot(false, v(73, 24, 34), v(73, 18, 24), v(73, 2, 8)), shot(false, v(40, 6, 28), v(48, 5, 26), v(48, 2, 19)))),
            // 6 automation
            new Chapter(List.of(new Goal("robots", 1, o -> has(o, "robot4")), new Goal("upgraders", 4, o -> o.bought.stream().filter(b -> b.matches("u\\d")).count())),
                    List.of(shot(false, v(10, 7, 30), v(80, 7, 30), v(48, 2, 39)), shot(false, v(60, 5, 46), v(78, 5, 46), v(72, 2, 39)))),
            // 7 the empire
            new Chapter(List.of(new Goal("rebirth1", 1, o -> Math.min(1, o.rebirths))),
                    List.of(shot(false, v(48, 60, 150), v(48, 50, 70), v(48, 0, 45)), shot(false, v(80, 6, 70), v(88, 4, 69), v(87, 1, 65)))),
            // 8 the tycoon
            new Chapter(List.of(new Goal("rebirth3", 3, o -> Math.min(3, o.rebirths)), new Goal("hq", 1, o -> has(o, "hq"))),
                    List.of(shot(false, v(0, 40, 110), v(10, 50, 100), v(29, 30, 81)), shot(false, v(40, 30, 100), v(36, 46, 95), v(29, 40, 81)))),
            // 9 to space
            new Chapter(List.of(new Goal("rebirth5", 5, o -> Math.min(5, o.rebirths)), new Goal("rocket", 1, o -> o.stat("rockets"))),
                    List.of(shot(false, v(100, 20, 104), v(95, 14, 99), v(75, 12, 81)), shot(false, v(62, 16, 103), v(88, 32, 101), v(75, 16, 81)))),
            // 10 the singularity
            new Chapter(List.of(new Goal("rebirth10", 10, o -> Math.min(10, o.rebirths)), new Goal("ailab", 1, o -> has(o, "ailab"))),
                    List.of(shot(false, v(48, 30, 70), v(48, 22, 55), v(48, 12, 39)), shot(false, v(28, 24, 58), v(68, 24, 58), v(48, 15, 39)))));

    private final Tycoon ty;
    /** Players whose chapter film is waiting (until they are free: not in a film, a car or a fight). */
    private final Set<UUID> pending = new HashSet<>();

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

    /** On entering: the first chapter starts (after the tutorial). */
    void enter(Player p) {
        Tycoon.Profile o = ty.profile(p.getUniqueId());
        if (o.story == 0) {
            o.story = 1;
            ty.dirty();
            pending.add(p.getUniqueId());
        }
    }

    private void second() {
        for (Player p : ty.world.getPlayers()) {
            Tycoon.Profile o = ty.profiles.get(p.getUniqueId());
            Tycoon.Site s = ty.sites.get(p.getUniqueId());
            if (o == null || s == null || !s.active) continue;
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
            if (advanced && c != null) pending.add(p.getUniqueId());
            if (pending.contains(p.getUniqueId()) && c != null && free(p)) {
                pending.remove(p.getUniqueId());
                film(p, o.story);
            }
        }
    }

    private boolean free(Player p) {
        // the very first film waits for the first machine: starting on arrival, it used to swallow the tutorial
        Tycoon.Profile o = ty.profile(p.getUniqueId());
        if (o.story == 1 && o.bought.isEmpty()) return false;
        return !ty.tutorial.playing(p) && !ty.combat.fighting(p) && !ty.cars.driving(p) && p.getNoDamageTicks() == 0 && p.getGameMode() != org.bukkit.GameMode.SPECTATOR
                && System.currentTimeMillis() - ty.sites.get(p.getUniqueId()).lastMove < 60_000;
    }

    /** The chapter's film: the title card, then Ada's lines over the places. */
    void film(Player p, int n) {
        Chapter c = CHAPTERS.get(n - 1);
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
        double cash = Math.max(2000, ty.income(o) * 600);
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
            if (have < g.target()) return Lang.t(p, "rf.sb.story", o.story, Lang.t(p, "rf.goal." + g.key(), g.target()), have, g.target());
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
                film(p, n);
            });
        }
        m.set(31, Items.make(Material.ARROW, Lang.t(p, "word.back")), e -> ty.menus.tablet(p));
        m.fill(Material.GRAY_STAINED_GLASS_PANE);
        p.openInventory(m.getInventory());
    }

    // ---------------------------------------------------------------- the daily bonus

    /** The first visit of the day: cash and coins, more for a streak; every 7th day in a row a perk token. */
    void daily(Player p) {
        Tycoon.Profile o = ty.profile(p.getUniqueId());
        String today = LocalDate.now().toString();
        if (today.equals(o.loginDay)) return;
        o.streak = LocalDate.now().minusDays(1).toString().equals(o.loginDay) ? o.streak + 1 : 1;
        o.loginDay = today;
        int day = Math.min(7, o.streak);
        double cash = Math.max(1000, ty.income(o) * (120 + 60 * day));
        long coins = 10L * day;
        o.cash += cash;
        boolean token = o.streak % 7 == 0;
        if (token) o.tokens++;
        if (o.streak >= 7) ty.menus.achievement(p, o, "streak7");
        ty.dirty();
        Bukkit.getScheduler().runTaskLater(ty.plugin, () -> {
            if (!p.isOnline()) return;
            ty.plugin.addCoins(p, coins, Lang.t(p, "rf.reason.daily"));
            StringBuilder cal = new StringBuilder();
            for (int d = 1; d <= 7; d++) cal.append(d <= day ? "<gold>■ " : "<dark_gray>■ ");
            p.showTitle(Title.title(Text.mm(Lang.t(p, "rf.daily.title", o.streak)), Text.mm(cal.toString().trim()),
                    Title.Times.times(Duration.ofMillis(300), Duration.ofSeconds(3), Duration.ofMillis(600))));
            Lang.msg(p, "rf.daily.chat", o.streak, Tycoon.money(cash), coins);
            if (token) Lang.msg(p, "rf.daily.token");
            Sfx.play(p, Sfx.CRATE_RARE);
        }, 100L);
    }
}
