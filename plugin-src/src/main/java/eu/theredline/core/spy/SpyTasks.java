package eu.theredline.core.spy;

import eu.theredline.core.Items;
import eu.theredline.core.Lang;
import eu.theredline.core.Menu;
import eu.theredline.core.MenuPaint;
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
            case SIMON -> simon(run);
            case TUNE -> tune(run);
            case FUSES -> fuses(run);
            case SPOT -> spot(run);
            case SORT -> sort(run);
            case COUNT -> count(run);
            case LOCK -> lock(run);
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
        Menu m = Menu.paint(p, 4, Lang.t(p, "spy.task.wires.title")).still();
        for (int r = 0; r < 4; r++) m.wells(MenuPaint.BLUE, r * 9 + 1, 1).wells(MenuPaint.GREY, r * 9 + 2, 5).wells(MenuPaint.BLUE, r * 9 + 7, 1);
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
                if (sel[0] >= 0 && !doneL[sel[0]]) m.show(sel[0] * 9 + 1, Items.make(WOOL[left[sel[0]]], Lang.t(p, "spy.task.wires.left")));
                sel[0] = r;
                m.show(r * 9 + 1, Items.glow(Items.make(WOOL[left[r]], Lang.t(p, "spy.task.wires.picked"))));
                Sfx.play(p, Sfx.CLICK, 0.5f, 1.5f);
            });
            m.set(r * 9 + 7, Items.make(WOOL[right.get(r)], Lang.t(p, "spy.task.wires.right")), e -> {
                if (doneR[r] || sel[0] < 0) return;
                run.hit();
                int l = sel[0];
                sel[0] = -1;
                if (right.get(r) != left[l]) {
                    run.wrong();
                    m.show(l * 9 + 1, Items.make(WOOL[left[l]], Lang.t(p, "spy.task.wires.left")));
                    return;
                }
                doneL[l] = true;
                doneR[r] = true;
                for (int c = 2; c <= 6; c++) m.show(l * 9 + c, Items.filler(GLASS[left[l]]));
                m.show(l * 9 + 1, Items.make(WOOL[left[l]], Lang.t(p, "spy.task.wires.ok")));
                m.show(r * 9 + 7, Items.glow(Items.make(WOOL[right.get(r)], Lang.t(p, "spy.task.wires.ok"))));
                run.ok();
                if (++count[0] == 4) run.finish();
            });
        }
        return m;
    }

    // ---------------------------------------------------------------- code: remember four digits, type them in

    private static Menu code(Run run) {
        Player p = run.p;
        Menu m = Menu.paint(p, 5, Lang.t(p, "spy.task.code.title")).still().wells(MenuPaint.GOLD, 10, 2).wells(MenuPaint.GOLD, 13, 2).wells(MenuPaint.GREY, 21, 3).wells(MenuPaint.GREY, 30, 3).wells(MenuPaint.GREY, 39, 3);
        int[] code = new int[4];
        int[] typed = {0};
        boolean[] hidden = {false};
        m.fill(Material.BLACK_STAINED_GLASS_PANE);
        Runnable show = () -> {
            for (int i = 0; i < 4; i++) code[i] = 1 + R.nextInt(9);
            typed[0] = 0;
            hidden[0] = false;
            for (int i = 0; i < 4; i++) m.show(11 + i + (i >= 2 ? 1 : 0) - 1, named(Material.PAPER, "<yellow><bold>" + code[i], code[i]));
            m.show(4 + 9 * 0, Items.make(Material.CLOCK, Lang.t(p, "spy.task.code.remember")));
            run.later(50, () -> {
                hidden[0] = true;
                for (int i = 0; i < 4; i++) m.show(11 + i + (i >= 2 ? 1 : 0) - 1, Items.make(Material.GRAY_STAINED_GLASS_PANE, "<gray>?"));
                m.show(4, Items.make(Material.IRON_DOOR, Lang.t(p, "spy.task.code.type")));
                p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_HAT, 0.6f, 1f);
            });
        };
        for (int d = 1; d <= 9; d++) {
            int digit = d;
            int slot = (2 + (d - 1) / 3) * 9 + 3 + (d - 1) % 3;
            m.set(slot, named(Material.STONE_BUTTON, "<white><bold>" + d, d), e -> {
                if (!hidden[0]) return;
                run.hit();
                p.playSound(p.getLocation(), "rlgmng:spy.keypad", org.bukkit.SoundCategory.PLAYERS, 0.5f, 0.9f + digit * 0.04f);
                if (code[typed[0]] != digit) {
                    run.wrong();
                    show.run();
                    return;
                }
                int i = typed[0]++;
                m.show(11 + i + (i >= 2 ? 1 : 0) - 1, named(Material.LIME_STAINED_GLASS_PANE, "<green><bold>" + digit, digit));
                if (typed[0] == 4) run.finish();
            });
        }
        show.run();
        return m;
    }

    // ---------------------------------------------------------------- order: click the documents 1 to 9

    private static Menu order(Run run) {
        Player p = run.p;
        Menu m = Menu.paint(p, 3, Lang.t(p, "spy.task.order.title")).still().wells(MenuPaint.BLUE, 0, 27);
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
        Menu m = Menu.paint(p, 3, Lang.t(p, "spy.task.memory.title")).still();
        for (int i = 0; i < 12; i++) m.wells(MenuPaint.PURPLE, (i / 4) * 9 + 1 + (i % 4) * 2, 1);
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
                m.show(slots[c], Items.make(cards.get(c), "<white>" + cards.get(c).name().toLowerCase().replace('_', ' ')));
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
                    m.show(slots[a], Items.make(Material.PAPER, "<gray>?"));
                    m.show(slots[c], Items.make(Material.PAPER, "<gray>?"));
                    busy[0] = false;
                });
            });
        }
        return m;
    }

    // ---------------------------------------------------------------- catch: grab the secret file six times

    private static Menu catcher(Run run) {
        Player p = run.p;
        Menu m = Menu.paint(p, 4, Lang.t(p, "spy.task.catch.title")).still().wells(MenuPaint.GREY, 0, 27).wells(MenuPaint.GREEN, 27, 9);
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

    // ---------------------------------------------------------------- simon: repeat the lights (3, 4, then 5 long)

    private static final Material[] LAMP_OFF = {Material.RED_STAINED_GLASS_PANE, Material.LIME_STAINED_GLASS_PANE, Material.LIGHT_BLUE_STAINED_GLASS_PANE, Material.YELLOW_STAINED_GLASS_PANE};
    private static final Material[] LAMP_ON = {Material.RED_CONCRETE, Material.LIME_CONCRETE, Material.LIGHT_BLUE_CONCRETE, Material.YELLOW_CONCRETE};

    private static Menu simon(Run run) {
        Player p = run.p;
        Menu m = Menu.paint(p, 3, Lang.t(p, "spy.task.simon.title")).still().wells(MenuPaint.RED, 10, 1).wells(MenuPaint.GREEN, 12, 1).wells(MenuPaint.BLUE, 14, 1).wells(MenuPaint.GOLD, 16, 1);
        int[] slots = {10, 12, 14, 16};
        List<Integer> seq = new ArrayList<>();
        int[] at = {0}, round = {0};
        boolean[] showing = {true};
        m.fill(Material.BLACK_STAINED_GLASS_PANE);
        Runnable[] play = new Runnable[1];
        play[0] = () -> {
            showing[0] = true;
            at[0] = 0;
            while (seq.size() < 3 + round[0]) seq.add(R.nextInt(4));
            m.show(4, Items.make(Material.CLOCK, Lang.t(p, "spy.task.simon.watch", round[0] + 1)));
            for (int i = 0; i < seq.size(); i++) {
                int k = seq.get(i), step = i;
                run.later(14L + i * 14L, () -> {
                    m.show(slots[k], Items.glow(Items.make(LAMP_ON[k], " ")));
                    p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_BELL, 0.7f, 0.8f + k * 0.3f);
                });
                run.later(24L + i * 14L, () -> {
                    m.show(slots[k], Items.make(LAMP_OFF[k], " "));
                    if (step == seq.size() - 1) {
                        showing[0] = false;
                        m.show(4, Items.make(Material.LEVER, Lang.t(p, "spy.task.simon.now")));
                    }
                });
            }
        };
        for (int k = 0; k < 4; k++) {
            int key = k;
            m.set(slots[k], Items.make(LAMP_OFF[k], " "), e -> {
                if (showing[0]) return;
                run.hit();
                p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_BELL, 0.7f, 0.8f + key * 0.3f);
                if (seq.get(at[0]) != key) {
                    run.wrong();
                    seq.clear();
                    round[0] = 0;
                    play[0].run();
                    return;
                }
                if (++at[0] < seq.size()) return;
                run.ok();
                if (++round[0] == 3) run.finish();
                else play[0].run();
            });
        }
        play[0].run();
        return m;
    }

    // ---------------------------------------------------------------- tune: find the frequency by the signal bar, three times

    private static Menu tune(Run run) {
        Player p = run.p;
        Menu m = Menu.paint(p, 4, Lang.t(p, "spy.task.tune.title")).still().wells(MenuPaint.TEAL, 9, 9).wells(MenuPaint.PURPLE, 18, 9);
        int[] dial = {R.nextInt(9)}, goal = {R.nextInt(9)}, done = {0};
        m.fill(Material.BLACK_STAINED_GLASS_PANE);
        Runnable draw = () -> {
            // the dial (row 2), the signal strength (row 1): the closer, the more green
            for (int i = 0; i < 9; i++) m.show(18 + i, Items.make(i == dial[0] ? Material.AMETHYST_SHARD : Material.GRAY_STAINED_GLASS_PANE, i == dial[0] ? Lang.t(p, "spy.task.tune.dial") : " "));
            int strength = 8 - Math.abs(dial[0] - goal[0]);
            for (int i = 0; i < 9; i++) m.show(9 + i, Items.make(i <= strength ? (strength == 8 ? Material.LIME_STAINED_GLASS_PANE : Material.YELLOW_STAINED_GLASS_PANE) : Material.GRAY_STAINED_GLASS_PANE, Lang.t(p, "spy.task.tune.signal")));
            m.show(4, Items.make(Material.DAYLIGHT_DETECTOR, Lang.t(p, "spy.task.tune.left", 3 - done[0])));
        };
        m.button(27, 3, MenuPaint.BLUE, Items.make(Material.SPECTRAL_ARROW, Lang.t(p, "spy.task.tune.down")), "NÍŽ", "LOWER", e -> {
            run.hit();
            if (dial[0] > 0) dial[0]--;
            p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_HAT, 0.5f, 0.6f + dial[0] * 0.1f);
            draw.run();
        });
        m.button(33, 3, MenuPaint.BLUE, Items.make(Material.SPECTRAL_ARROW, Lang.t(p, "spy.task.tune.up")), "VÝŠ", "HIGHER", e -> {
            run.hit();
            if (dial[0] < 8) dial[0]++;
            p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_HAT, 0.5f, 0.6f + dial[0] * 0.1f);
            draw.run();
        });
        m.button(30, 3, MenuPaint.GREEN, Items.make(Material.LIME_CONCRETE, Lang.t(p, "spy.task.tune.lock")), "ZACHYTIT", "LOCK IN", e -> {
            run.hit();
            if (dial[0] != goal[0]) {
                run.wrong();
                return;
            }
            run.ok();
            if (++done[0] == 3) {
                run.finish();
                return;
            }
            do goal[0] = R.nextInt(9); while (goal[0] == dial[0]);
            draw.run();
        });
        draw.run();
        return m;
    }

    // ---------------------------------------------------------------- fuses: switch on all five (a switch flips its neighbours too)

    private static Menu fuses(Run run) {
        Player p = run.p;
        Menu m = Menu.paint(p, 3, Lang.t(p, "spy.task.fuses.title")).still().wells(MenuPaint.ORANGE, 11, 5);
        boolean[] on = new boolean[5];
        java.util.Arrays.fill(on, true);
        // scrambled from the solved state, so it can always be solved
        do {
            for (int k = 0; k < 4; k++) flip(on, R.nextInt(5));
        } while (all(on));
        m.fill(Material.BLACK_STAINED_GLASS_PANE);
        Runnable[] draw = new Runnable[1];
        draw[0] = () -> {
            for (int i = 0; i < 5; i++) {
                int s = i;
                m.set(11 + i, on[i] ? Items.glow(Items.make(Material.REDSTONE_TORCH, Lang.t(p, "spy.task.fuses.on")))
                        : Items.make(Material.LEVER, Lang.t(p, "spy.task.fuses.off")), e -> {
                    run.hit();
                    flip(on, s);
                    p.playSound(p.getLocation(), Sound.BLOCK_LEVER_CLICK, 0.7f, on[s] ? 1.2f : 0.8f);
                    draw[0].run();
                    if (all(on)) run.finish();
                });
            }
        };
        draw[0].run();
        m.set(4, Items.make(Material.REDSTONE_LAMP, Lang.t(p, "spy.task.fuses.goal")));
        return m;
    }

    private static void flip(boolean[] on, int i) {
        for (int k = i - 1; k <= i + 1; k++) if (k >= 0 && k < on.length) on[k] = !on[k];
    }

    private static boolean all(boolean[] on) {
        for (boolean b : on) if (!b) return false;
        return true;
    }

    // ---------------------------------------------------------------- spot: find the one forged item among the others, three times

    private static final Material[][] PAIRS = {{Material.PAPER, Material.MAP}, {Material.IRON_NUGGET, Material.GOLD_NUGGET},
            {Material.OAK_BUTTON, Material.BIRCH_BUTTON}, {Material.COBBLESTONE, Material.MOSSY_COBBLESTONE},
            {Material.OAK_SAPLING, Material.BIRCH_SAPLING}, {Material.REDSTONE, Material.GLOWSTONE_DUST}, {Material.BOOK, Material.WRITABLE_BOOK}};

    private static Menu spot(Run run) {
        Player p = run.p;
        Menu m = Menu.paint(p, 3, Lang.t(p, "spy.task.spot.title")).still().wells(MenuPaint.GREY, 0, 27);
        int[] round = {0};
        Runnable[] deal = new Runnable[1];
        deal[0] = () -> {
            Material[] pair = PAIRS[R.nextInt(PAIRS.length)];
            int odd = R.nextInt(27);
            for (int i = 0; i < 27; i++) {
                boolean fake = i == odd;
                m.set(i, Items.make(fake ? pair[1] : pair[0], Lang.t(p, "spy.task.spot.item")), e -> {
                    run.hit();
                    if (!fake) {
                        run.wrong();
                        deal[0].run();
                        return;
                    }
                    run.ok();
                    if (++round[0] == 3) run.finish();
                    else deal[0].run();
                });
            }
        };
        deal[0].run();
        return m;
    }

    // ---------------------------------------------------------------- sort: put each parcel in the bin of its colour, eight times

    private static final Material[] PARCELS = {Material.RED_BUNDLE, Material.BLUE_BUNDLE, Material.YELLOW_BUNDLE, Material.LIME_BUNDLE};
    private static final Material[] BINS = {Material.RED_SHULKER_BOX, Material.BLUE_SHULKER_BOX, Material.YELLOW_SHULKER_BOX, Material.LIME_SHULKER_BOX};

    private static Menu sort(Run run) {
        Player p = run.p;
        Menu m = Menu.paint(p, 4, Lang.t(p, "spy.task.sort.title")).still().wells(MenuPaint.GREY, 9, 9).wells(MenuPaint.RED, 28, 1).wells(MenuPaint.BLUE, 30, 1).wells(MenuPaint.GOLD, 32, 1).wells(MenuPaint.GREEN, 34, 1);
        int need = 8;
        int[] sorted = {0}, now = {R.nextInt(PARCELS.length)};
        m.fill(Material.BLACK_STAINED_GLASS_PANE);
        Runnable draw = () -> {
            m.show(4, Items.make(PARCELS[now[0]], Lang.t(p, "spy.task.sort.parcel")));
            for (int i = 0; i < need; i++)
                m.show(9 + i, Items.filler(i < sorted[0] ? Material.LIME_STAINED_GLASS_PANE : Material.GRAY_STAINED_GLASS_PANE));
            m.show(17, Items.make(Material.PAPER, Lang.t(p, "spy.task.sort.left", need - sorted[0])));
        };
        for (int b = 0; b < BINS.length; b++) {
            int bin = b;
            m.set(28 + 2 * b, Items.make(BINS[b], Lang.t(p, "spy.task.sort.bin")), e -> {
                run.hit();
                if (bin != now[0]) {
                    // the wrong bin: the sorting starts over
                    run.wrong();
                    sorted[0] = 0;
                } else {
                    sorted[0]++;
                    p.playSound(p.getLocation(), Sound.ITEM_BUNDLE_INSERT, 0.8f, 0.9f + sorted[0] * 0.05f);
                    if (sorted[0] >= need) {
                        run.finish();
                        return;
                    }
                }
                int next;
                do next = R.nextInt(PARCELS.length); while (next == now[0] && R.nextInt(3) > 0);
                now[0] = next;
                draw.run();
            });
        }
        draw.run();
        return m;
    }

    // ---------------------------------------------------------------- count: look at the shelf for four seconds, say how many of one thing there were

    private static final Material[] GOODS = {Material.GOLD_INGOT, Material.EMERALD, Material.DIAMOND, Material.IRON_INGOT};

    private static Menu count(Run run) {
        Player p = run.p;
        Menu m = Menu.paint(p, 5, Lang.t(p, "spy.task.count.title")).still().wells(MenuPaint.GREY, 0, 27).wells(MenuPaint.BLUE, 31, 1).wells(MenuPaint.GREEN, 37, 1).wells(MenuPaint.GREEN, 39, 1).wells(MenuPaint.GREEN, 41, 1).wells(MenuPaint.GREEN, 43, 1);
        int[] round = {0}, answer = {0};
        boolean[] asking = {false};
        m.fill(Material.BLACK_STAINED_GLASS_PANE);
        Runnable[] deal = new Runnable[1];
        deal[0] = () -> {
            asking[0] = false;
            Material goal = GOODS[R.nextInt(GOODS.length)];
            int n = 3 + R.nextInt(5), others = 4 + R.nextInt(6);
            answer[0] = n;
            List<Integer> slots = new ArrayList<>();
            for (int i = 0; i < 27; i++) slots.add(i);
            Collections.shuffle(slots, R);
            for (int i = 0; i < 27; i++) m.set(i, Items.filler(Material.GRAY_STAINED_GLASS_PANE));
            for (int i = 0; i < n; i++) m.set(slots.get(i), Items.make(goal, " "));
            for (int i = 0; i < others; i++) {
                Material o;
                do o = GOODS[R.nextInt(GOODS.length)]; while (o == goal);
                m.set(slots.get(n + i), Items.make(o, " "));
            }
            for (int i = 27; i < 45; i++) m.set(i, Items.filler(Material.BLACK_STAINED_GLASS_PANE));
            m.set(31, Items.make(Material.CLOCK, Lang.t(p, "spy.task.count.look", round[0] + 1)));
            run.later(80, () -> {
                asking[0] = true;
                for (int i = 0; i < 27; i++) m.set(i, Items.filler(Material.GRAY_STAINED_GLASS_PANE));
                m.set(31, Items.make(goal, Lang.t(p, "spy.task.count.ask", "<lang:" + goal.translationKey() + ">")));
                // four answers: the right one and three others near it
                List<Integer> options = new ArrayList<>(List.of(n));
                while (options.size() < 4) {
                    int o = Math.max(1, n + R.nextInt(7) - 3);
                    if (!options.contains(o)) options.add(o);
                }
                Collections.shuffle(options, R);
                for (int k = 0; k < 4; k++) {
                    int value = options.get(k);
                    m.set(37 + 2 * k, named(Material.PAPER, Lang.t(p, "spy.task.count.answer", value), value), e -> {
                        if (!asking[0]) return;
                        run.hit();
                        if (value != answer[0]) {
                            run.wrong();
                            deal[0].run();
                            return;
                        }
                        run.ok();
                        if (++round[0] == 3) run.finish();
                        else deal[0].run();
                    });
                }
                p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_HAT, 0.6f, 1f);
            });
        };
        deal[0].run();
        return m;
    }

    // ---------------------------------------------------------------- lock: lift four pins, each when the moving pick is on its green spot

    private static Menu lock(Run run) {
        Player p = run.p;
        Menu m = Menu.paint(p, 5, Lang.t(p, "spy.task.lock.title")).still().wells(MenuPaint.GREY, 0, 36);
        int pins = 4;
        int[] spot = new int[pins], cur = {0}, pos = {0}, dir = {1}, tick = {0};
        for (int i = 0; i < pins; i++) spot[i] = 1 + R.nextInt(7);
        m.fill(Material.BLACK_STAINED_GLASS_PANE);
        Runnable draw = () -> {
            for (int r = 0; r < pins; r++)
                for (int c = 0; c < 9; c++) {
                    ItemStack it;
                    if (r < cur[0]) it = Items.make(Material.LIME_STAINED_GLASS_PANE, Lang.t(p, "spy.task.lock.done"));
                    else if (r == cur[0] && c == pos[0]) it = Items.glow(Items.make(Material.TRIPWIRE_HOOK, Lang.t(p, "spy.task.lock.pick")));
                    else if (c == spot[r]) it = Items.make(r == cur[0] ? Material.LIME_STAINED_GLASS_PANE : Material.GREEN_STAINED_GLASS_PANE, Lang.t(p, "spy.task.lock.spot"));
                    else it = Items.make(r == cur[0] ? Material.WHITE_STAINED_GLASS_PANE : Material.GRAY_STAINED_GLASS_PANE, Lang.t(p, "spy.task.lock.pin"));
                    m.show(r * 9 + c, it);
                }
        };
        m.button(36, 9, MenuPaint.GREEN, Items.make(Material.IRON_INGOT, Lang.t(p, "spy.task.lock.lift")), "ZVEDNOUT KOLÍK", "LIFT THE PIN", e -> {
            run.hit();
            if (pos[0] != spot[cur[0]]) {
                // slipped: every pin drops again
                run.wrong();
                p.playSound(p.getLocation(), Sound.BLOCK_IRON_TRAPDOOR_CLOSE, 0.7f, 1.4f);
                cur[0] = 0;
            } else {
                p.playSound(p.getLocation(), Sound.BLOCK_IRON_TRAPDOOR_OPEN, 0.8f, 1.2f + cur[0] * 0.15f);
                if (++cur[0] == pins) {
                    p.playSound(p.getLocation(), Sound.BLOCK_VAULT_OPEN_SHUTTER, 0.9f, 1f);
                    run.finish();
                    return;
                }
            }
            pos[0] = 0;
            dir[0] = 1;
            draw.run();
        });
        // the pick slides back and forth, a little faster on every pin
        run.timers.add(Bukkit.getScheduler().runTaskTimer(RedlineCore.get(), () -> {
            if (run.over) return;
            if (++tick[0] % (cur[0] >= 2 ? 3 : 4) != 0) return;
            if (pos[0] + dir[0] < 0 || pos[0] + dir[0] > 8) dir[0] = -dir[0];
            pos[0] += dir[0];
            draw.run();
        }, 1L, 1L));
        draw.run();
        return m;
    }
}
