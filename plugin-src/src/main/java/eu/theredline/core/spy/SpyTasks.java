package eu.theredline.core.spy;

import eu.theredline.core.Items;
import eu.theredline.core.Lang;
import eu.theredline.core.Menu;
import eu.theredline.core.RedlineCore;
import eu.theredline.core.Sfx;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.scheduler.BukkitTask;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;

/**
 * The spies' tasks: small games in a chest menu. Every click calls {@code click} (the spy's body moves its
 * arm, like the townspeople at the stations), finishing calls {@code done} once. Closing the menu gives up.
 */
final class SpyTasks {
    private static final Random R = new Random();
    private static final Material[] WOOL = {Material.RED_WOOL, Material.YELLOW_WOOL, Material.LIGHT_BLUE_WOOL, Material.LIME_WOOL, Material.ORANGE_WOOL, Material.MAGENTA_WOOL};
    private static final Material[] GLASS = {Material.RED_STAINED_GLASS_PANE, Material.YELLOW_STAINED_GLASS_PANE, Material.LIGHT_BLUE_STAINED_GLASS_PANE,
            Material.LIME_STAINED_GLASS_PANE, Material.ORANGE_STAINED_GLASS_PANE, Material.MAGENTA_STAINED_GLASS_PANE};

    private SpyTasks() {}

    /** A running task: finished once, its timers stop when the menu closes. */
    private static final class Run {
        final Player p;
        final Runnable click, done;
        final List<BukkitTask> timers = new ArrayList<>();
        boolean over;

        Run(Player p, Runnable click, Runnable done) {
            this.p = p;
            this.click = click;
            this.done = done;
        }

        void hit() {
            click.run();
        }

        void ok() {
            Sfx.play(p, Sfx.COIN, 0.6f, 1.6f);
        }

        void wrong() {
            Sfx.play(p, Sfx.ERROR, 0.7f, 1f);
        }

        void finish() {
            if (over) return;
            over = true;
            stop();
            p.playSound(p.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 0.6f, 1.6f);
            Bukkit.getScheduler().runTask(RedlineCore.get(), () -> {
                p.closeInventory();
                done.run();
            });
        }

        void stop() {
            timers.forEach(BukkitTask::cancel);
            timers.clear();
        }

        void later(long ticks, Runnable r) {
            timers.add(Bukkit.getScheduler().runTaskLater(RedlineCore.get(), () -> {
                if (!over) r.run();
            }, ticks));
        }
    }

    static void open(Player p, SpyMap.Kind kind, Runnable click, Runnable done) {
        Run run = new Run(p, click, done);
        Menu m = switch (kind) {
            case WIRES -> wires(run);
            case CODE -> code(run);
            case ORDER -> order(run);
            case MEMORY -> memory(run);
            case CATCH -> catcher(run);
        };
        m.onClose = () -> {
            if (!run.over) {
                run.over = true;
                run.stop();
            }
        };
        p.openInventory(m.getInventory());
        Sfx.play(p, Sfx.OPEN, 0.6f, 1.2f);
    }

    private static ItemStack named(Material m, String name, int amount) {
        ItemStack it = Items.make(m, name);
        it.setAmount(Math.max(1, Math.min(64, amount)));
        return it;
    }

    // ---------------------------------------------------------------- wires: connect the same colours

    private static Menu wires(Run run) {
        Player p = run.p;
        Menu m = new Menu(4, Lang.t(p, "spy.task.wires.title"));
        List<Integer> pool = new ArrayList<>(List.of(0, 1, 2, 3, 4, 5));
        Collections.shuffle(pool, R);
        int[] left = new int[4];
        for (int i = 0; i < 4; i++) left[i] = pool.get(i);
        List<Integer> right = new ArrayList<>();
        for (int c : left) right.add(c);
        Collections.shuffle(right, R);
        int[] sel = {-1};
        boolean[] doneL = new boolean[4], doneR = new boolean[4];
        int[] count = {0};
        m.fill(Material.BLACK_STAINED_GLASS_PANE);
        for (int row = 0; row < 4; row++) {
            int r = row;
            for (int c = 2; c <= 6; c++) m.set(r * 9 + c, Items.filler(Material.GRAY_STAINED_GLASS_PANE));
            m.set(r * 9 + 1, Items.make(WOOL[left[r]], Lang.t(p, "spy.task.wires.left")), e -> {
                if (doneL[r]) return;
                run.hit();
                if (sel[0] >= 0 && !doneL[sel[0]]) m.getInventory().setItem(sel[0] * 9 + 1, Items.make(WOOL[left[sel[0]]], Lang.t(p, "spy.task.wires.left")));
                sel[0] = r;
                m.getInventory().setItem(r * 9 + 1, Items.glow(Items.make(WOOL[left[r]], Lang.t(p, "spy.task.wires.picked"))));
                Sfx.play(p, Sfx.CLICK, 0.5f, 1.5f);
            });
            m.set(r * 9 + 7, Items.make(WOOL[right.get(r)], Lang.t(p, "spy.task.wires.right")), e -> {
                if (doneR[r] || sel[0] < 0) return;
                run.hit();
                int l = sel[0];
                sel[0] = -1;
                if (right.get(r) != left[l]) {
                    run.wrong();
                    m.getInventory().setItem(l * 9 + 1, Items.make(WOOL[left[l]], Lang.t(p, "spy.task.wires.left")));
                    return;
                }
                doneL[l] = true;
                doneR[r] = true;
                for (int c = 2; c <= 6; c++) m.getInventory().setItem(l * 9 + c, Items.filler(GLASS[left[l]]));
                m.getInventory().setItem(l * 9 + 1, Items.make(WOOL[left[l]], Lang.t(p, "spy.task.wires.ok")));
                m.getInventory().setItem(r * 9 + 7, Items.glow(Items.make(WOOL[right.get(r)], Lang.t(p, "spy.task.wires.ok"))));
                run.ok();
                if (++count[0] == 4) run.finish();
            });
        }
        return m;
    }

    // ---------------------------------------------------------------- code: remember four digits, type them in

    private static Menu code(Run run) {
        Player p = run.p;
        Menu m = new Menu(5, Lang.t(p, "spy.task.code.title"));
        int[] code = new int[4];
        int[] typed = {0};
        boolean[] hidden = {false};
        m.fill(Material.BLACK_STAINED_GLASS_PANE);
        Runnable show = () -> {
            for (int i = 0; i < 4; i++) code[i] = 1 + R.nextInt(9);
            typed[0] = 0;
            hidden[0] = false;
            for (int i = 0; i < 4; i++) m.getInventory().setItem(11 + i + (i >= 2 ? 1 : 0) - 1, named(Material.PAPER, "<yellow><bold>" + code[i], code[i]));
            m.getInventory().setItem(4 + 9 * 0, Items.make(Material.CLOCK, Lang.t(p, "spy.task.code.remember")));
            run.later(50, () -> {
                hidden[0] = true;
                for (int i = 0; i < 4; i++) m.getInventory().setItem(11 + i + (i >= 2 ? 1 : 0) - 1, Items.make(Material.GRAY_STAINED_GLASS_PANE, "<gray>?"));
                m.getInventory().setItem(4, Items.make(Material.IRON_DOOR, Lang.t(p, "spy.task.code.type")));
                p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_HAT, 0.6f, 1f);
            });
        };
        for (int d = 1; d <= 9; d++) {
            int digit = d;
            int slot = (2 + (d - 1) / 3) * 9 + 3 + (d - 1) % 3;
            m.set(slot, named(Material.STONE_BUTTON, "<white><bold>" + d, d), e -> {
                if (!hidden[0]) return;
                run.hit();
                p.playSound(p.getLocation(), Sound.BLOCK_STONE_BUTTON_CLICK_ON, 0.6f, 1.2f);
                if (code[typed[0]] != digit) {
                    run.wrong();
                    show.run();
                    return;
                }
                int i = typed[0]++;
                m.getInventory().setItem(11 + i + (i >= 2 ? 1 : 0) - 1, named(Material.LIME_STAINED_GLASS_PANE, "<green><bold>" + digit, digit));
                if (typed[0] == 4) run.finish();
            });
        }
        show.run();
        return m;
    }

    // ---------------------------------------------------------------- order: click the documents 1 to 9

    private static Menu order(Run run) {
        Player p = run.p;
        Menu m = new Menu(3, Lang.t(p, "spy.task.order.title"));
        int[] next = {1};
        Runnable deal = new Runnable() {
            @Override
            public void run() {
                next[0] = 1;
                List<Integer> slots = new ArrayList<>();
                for (int i = 0; i < 27; i++) slots.add(i);
                Collections.shuffle(slots, R);
                for (int i = 0; i < 27; i++) m.set(i, Items.filler(Material.BLACK_STAINED_GLASS_PANE));
                for (int n = 1; n <= 9; n++) {
                    int num = n, slot = slots.get(n - 1);
                    m.set(slot, named(Material.PAPER, Lang.t(p, "spy.task.order.doc", n), n), e -> {
                        run.hit();
                        if (num != next[0]) {
                            run.wrong();
                            this.run();
                            return;
                        }
                        next[0]++;
                        m.set(slot, Items.filler(Material.LIME_STAINED_GLASS_PANE));
                        p.playSound(p.getLocation(), Sound.ITEM_BOOK_PAGE_TURN, 0.7f, 1f + num * 0.05f);
                        if (num == 9) run.finish();
                    });
                }
            }
        };
        deal.run();
        return m;
    }

    // ---------------------------------------------------------------- memory: find the six pairs

    private static Menu memory(Run run) {
        Player p = run.p;
        Menu m = new Menu(3, Lang.t(p, "spy.task.memory.title"));
        Material[] faces = {Material.DIAMOND, Material.EMERALD, Material.GOLD_INGOT, Material.REDSTONE, Material.LAPIS_LAZULI, Material.AMETHYST_SHARD};
        List<Material> cards = new ArrayList<>();
        for (Material f : faces) {
            cards.add(f);
            cards.add(f);
        }
        Collections.shuffle(cards, R);
        int[] slots = new int[12];
        for (int i = 0; i < 12; i++) slots[i] = (i / 4) * 9 + 1 + (i % 4) * 2;
        boolean[] found = new boolean[12];
        int[] first = {-1}, pairs = {0};
        boolean[] busy = {false};
        m.fill(Material.BLACK_STAINED_GLASS_PANE);
        for (int i = 0; i < 12; i++) {
            int c = i;
            m.set(slots[c], Items.make(Material.PAPER, "<gray>?"), e -> {
                if (busy[0] || found[c] || first[0] == c) return;
                run.hit();
                m.getInventory().setItem(slots[c], Items.make(cards.get(c), "<white>" + cards.get(c).name().toLowerCase().replace('_', ' ')));
                p.playSound(p.getLocation(), Sound.ITEM_BOOK_PAGE_TURN, 0.6f, 1.3f);
                if (first[0] < 0) {
                    first[0] = c;
                    return;
                }
                int a = first[0];
                first[0] = -1;
                if (cards.get(a) == cards.get(c)) {
                    found[a] = true;
                    found[c] = true;
                    run.ok();
                    if (++pairs[0] == 6) run.finish();
                    return;
                }
                busy[0] = true;
                run.later(14, () -> {
                    m.getInventory().setItem(slots[a], Items.make(Material.PAPER, "<gray>?"));
                    m.getInventory().setItem(slots[c], Items.make(Material.PAPER, "<gray>?"));
                    busy[0] = false;
                });
            });
        }
        return m;
    }

    // ---------------------------------------------------------------- catch: grab the secret file six times

    private static Menu catcher(Run run) {
        Player p = run.p;
        Menu m = new Menu(4, Lang.t(p, "spy.task.catch.title"));
        int need = 6;
        int[] hits = {0}, at = {-1};
        for (int i = 0; i < 27; i++) m.set(i, Items.filler(Material.GRAY_STAINED_GLASS_PANE));
        for (int i = 27; i < 36; i++) m.set(i, Items.filler(Material.BLACK_STAINED_GLASS_PANE));
        Runnable[] move = new Runnable[1];
        move[0] = () -> {
            if (at[0] >= 0) m.set(at[0], Items.filler(Material.GRAY_STAINED_GLASS_PANE));
            int s;
            do s = R.nextInt(27); while (s == at[0]);
            at[0] = s;
            m.set(s, Items.glow(Items.make(Material.FILLED_MAP, Lang.t(p, "spy.task.catch.file"))), e -> {
                run.hit();
                hits[0]++;
                m.set(27 + Math.min(8, hits[0]), Items.filler(Material.LIME_STAINED_GLASS_PANE));
                run.ok();
                if (hits[0] >= need) {
                    run.finish();
                    return;
                }
                move[0].run();
            });
        };
        move[0].run();
        m.set(27, Items.make(Material.FILLED_MAP, Lang.t(p, "spy.task.catch.left", need)));
        run.timers.add(Bukkit.getScheduler().runTaskTimer(RedlineCore.get(), () -> {
            if (!run.over) move[0].run();
        }, 18L, 18L));
        return m;
    }
}
