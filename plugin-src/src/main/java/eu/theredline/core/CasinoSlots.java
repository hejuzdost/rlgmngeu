package eu.theredline.core;

import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.scheduler.BukkitTask;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;
import java.util.function.Consumer;

/**
 * The other kinds of machines in the casino, each played differently. Every player keeps one game per kind:
 * closing the menu changes nothing, the game goes on and clicking any machine of that kind brings back the same
 * screen. What was won is paid even when the menu is closed or the player leaves.
 * <ul>
 *   <li>FRUIT: three reels of three, five lines.</li>
 *   <li>GEMS: wild symbols, three pickaxes give free spins.</li>
 *   <li>RISK: a win can be doubled again and again by guessing the colour of a card.</li>
 *   <li>ROCKET: the multiplier climbs until the rocket blows up; cash out before that.</li>
 *   <li>SCRATCH: scratch the nine fields of a ticket, three of a kind win.</li>
 * </ul>
 */
final class CasinoSlots {
    enum Kind { FRUIT, GEMS, RISK, ROCKET, SCRATCH }

    /** A symbol: icon, language key, weight on the reel, what three of them pay. */
    record Sy(Material icon, String key, int weight, int pay) {}

    static final Sy[] FRUITS = {new Sy(Material.SWEET_BERRIES, "berries", 34, 9), new Sy(Material.APPLE, "apple", 28, 13), new Sy(Material.MELON_SLICE, "melon", 20, 20),
            new Sy(Material.GLOW_BERRIES, "glow", 10, 60), new Sy(Material.GOLDEN_APPLE, "golden", 6, 200), new Sy(Material.ENCHANTED_GOLDEN_APPLE, "enchanted", 2, 1500)};
    static final Sy WILD = new Sy(Material.AMETHYST_SHARD, "wild", 8, 300), PICK = new Sy(Material.DIAMOND_PICKAXE, "pick", 10, 0);
    static final Sy[] GEMS = {new Sy(Material.COAL, "coal", 30, 3), new Sy(Material.IRON_INGOT, "iron", 24, 5), new Sy(Material.GOLD_INGOT, "gold", 16, 10),
            new Sy(Material.EMERALD, "emerald", 8, 40), new Sy(Material.DIAMOND, "diamond", 4, 140), WILD, PICK};
    static final Sy[] RISKS = {new Sy(Material.PAPER, "card", 36, 7), new Sy(Material.GOLD_NUGGET, "nugget", 28, 10), new Sy(Material.GOLD_INGOT, "gold", 18, 25),
            new Sy(Material.EMERALD, "emerald", 12, 60), new Sy(Material.NETHER_STAR, "star", 6, 250)};
    /** The ticket's prizes as multiples of the bet, and per 100 000 tickets how many have them. */
    static final Sy[] TICKET = {new Sy(Material.GOLD_NUGGET, "nugget", 18000, 1), new Sy(Material.GOLD_INGOT, "gold", 12000, 2), new Sy(Material.EMERALD, "emerald", 4000, 5),
            new Sy(Material.DIAMOND, "diamond", 1500, 10), new Sy(Material.NETHER_STAR, "star", 200, 50), new Sy(Material.BEACON, "beacon", 30, 200)};

    private static final int[] BETS = {10, 50, 100, 500};
    private static final int[] GRID = {11, 13, 15, 20, 22, 24, 29, 31, 33};
    private static final int[] FIELD = {12, 13, 14, 21, 22, 23, 30, 31, 32};
    private static final int[][] LINES = {{0, 1, 2}, {3, 4, 5}, {6, 7, 8}, {0, 4, 8}, {6, 4, 2}};
    private static final int FREE_SPINS = 8, MAX_DOUBLES = 5, ACTION = 43, INFO = 4, BALANCE = 42, CHIP0 = 37;
    /** The chance to guess a card: a shade under a half. */
    private static final double GUESS = 0.485;

    /** One player's game on one kind of machine. */
    private static final class Game {
        final Kind kind;
        final Menu menu;
        int bet = BETS[0];
        boolean busy;
        // gems
        int free;
        // risk
        long pending;
        int doubles;
        // rocket
        double mult, crash;
        BukkitTask flight;
        final ArrayDeque<String> history = new ArrayDeque<>();
        // scratch
        Sy[] ticket;
        boolean[] shown;
        int prize;

        Game(Kind kind, Menu menu) {
            this.kind = kind;
            this.menu = menu;
        }
    }

    private final RedlineCore plugin;
    private final Random rnd = new Random();
    private final Map<UUID, Map<Kind, Game>> games = new HashMap<>();

    CasinoSlots(RedlineCore plugin) {
        this.plugin = plugin;
    }

    // ---------------------------------------------------------------- the rules (no server needed: the payout is measured from these)

    static Sy pick(Sy[] set, Random r) {
        int total = 0;
        for (Sy s : set) total += s.weight();
        int n = r.nextInt(total);
        for (Sy s : set) {
            if (n < s.weight()) return s;
            n -= s.weight();
        }
        return set[0];
    }

    static Sy[] roll(Sy[] set, int n, Random r) {
        Sy[] out = new Sy[n];
        for (int i = 0; i < n; i++) out[i] = pick(set, r);
        return out;
    }

    /** Fruit: what the five lines pay in fifths of the bet. */
    static int fruitWin(Sy[] g) {
        int fifths = 0;
        for (int[] l : LINES) if (g[l[0]] == g[l[1]] && g[l[1]] == g[l[2]]) fifths += g[l[0]].pay();
        return fifths;
    }

    /** Gems: the multiple of the bet; wilds stand in for anything, pickaxes pay nothing but three of them give free spins. */
    static int gemsWin(Sy[] r) {
        Sy base = null;
        for (Sy s : r) {
            if (s == PICK) return 0;
            if (s != WILD) {
                if (base != null && base != s) return 0;
                base = s;
            }
        }
        return base == null ? WILD.pay() : base.pay();
    }

    static boolean gemsFree(Sy[] r) {
        return r[0] == PICK && r[1] == PICK && r[2] == PICK;
    }

    /** Risk: three of a kind; two of a kind on the first reels give half the bet back. Returned in halves of the bet. */
    static int riskWin(Sy[] r) {
        if (r[0] == r[1] && r[1] == r[2]) return r[0].pay() * 2;
        return r[0] == r[1] ? 1 : 0;
    }

    /** Where the rocket blows up: the chance to get past x is 0.95 / x. */
    static double crashPoint(Random r) {
        return Math.min(200, Math.max(1.0, 0.95 / (1 - r.nextDouble())));
    }

    /** The ticket's prize: null for none, drawn from the odds above. */
    static Sy ticketPrize(Random r) {
        int n = r.nextInt(100_000);
        for (Sy s : TICKET) {
            if (n < s.weight()) return s;
            n -= s.weight();
        }
        return null;
    }

    /** Nine fields with three of the prize (if any) and no other three of a kind. */
    static Sy[] ticketFields(Sy prize, Random r) {
        List<Sy> l = new ArrayList<>();
        if (prize != null) for (int i = 0; i < 3; i++) l.add(prize);
        List<Sy> pool = new ArrayList<>();
        for (Sy s : TICKET) if (s != prize) {
            pool.add(s);
            pool.add(s);
        }
        Collections.shuffle(pool, r);
        for (int i = 0; l.size() < 9; i++) l.add(pool.get(i));
        Collections.shuffle(l, r);
        return l.toArray(new Sy[0]);
    }

    // ---------------------------------------------------------------- the menu

    /** Back to the player's game on this kind of machine, just as it was; a new one the first time. */
    void open(Player p, Kind kind) {
        Map<Kind, Game> mine = games.computeIfAbsent(p.getUniqueId(), k -> new EnumMap<>(Kind.class));
        Game g = mine.get(kind);
        if (g == null) {
            g = new Game(kind, Menu.themed(PackArt.Theme.CASINO, 5, Lang.t(p, "casino.sl." + kind.name().toLowerCase())));
            mine.put(kind, g);
            first(p, g);
            info(p, g);
            controls(p, g);
            g.menu.fill(Material.BLACK_STAINED_GLASS_PANE);
        }
        balance(p, g);
        p.openInventory(g.menu.getInventory());
    }

    private void first(Player p, Game g) {
        switch (g.kind) {
            case FRUIT -> {
                Sy[] r = roll(FRUITS, 9, rnd);
                for (int i = 0; i < 9; i++) show(p, g, GRID[i], r[i]);
            }
            case GEMS -> threeRows(p, g, roll(GEMS, 3, rnd), GEMS);
            case RISK -> threeRows(p, g, roll(RISKS, 3, rnd), RISKS);
            case ROCKET -> rocketView(p, g, 1.0, false);
            case SCRATCH -> {
                for (int f : FIELD) set(g, f, Items.make(Material.GRAY_CONCRETE, Lang.t(p, "casino.sl.scratch.empty")), null);
            }
        }
    }

    private static void set(Game g, int slot, ItemStack it, Consumer<org.bukkit.event.inventory.InventoryClickEvent> act) {
        g.menu.set(slot, it, act == null ? e -> {} : act);
    }

    private String name(Player p, Sy s) {
        return Lang.t(p, "casino.sym." + s.key());
    }

    private void show(Player p, Game g, int slot, Sy s) {
        set(g, slot, Items.make(s.icon(), name(p, s)), null);
    }

    private void balance(Player p, Game g) {
        set(g, BALANCE, Items.make(Material.GOLD_INGOT, Lang.t(p, "shop.balance", Text.fmt(plugin.data(p).coins))), null);
    }

    /** The sign on top: what it pays and how it works. */
    private void info(Player p, Game g) {
        List<String> lore = new ArrayList<>(Lang.lines(p, "casino.sl." + g.kind.name().toLowerCase() + ".how"));
        Sy[] table = switch (g.kind) {
            case FRUIT -> FRUITS;
            case GEMS -> GEMS;
            case RISK -> RISKS;
            case SCRATCH -> TICKET;
            case ROCKET -> new Sy[0];
        };
        if (table.length > 0) lore.add("");
        for (int i = table.length - 1; i >= 0; i--) {
            Sy s = table[i];
            if (s == PICK) lore.add(Lang.t(p, "casino.sl.gems.free", name(p, s), FREE_SPINS));
            else if (g.kind == Kind.FRUIT) lore.add(Lang.t(p, "casino.sl.pay", name(p, s), String.format(java.util.Locale.ROOT, "%.1f", s.pay() / 5.0)));
            else lore.add(Lang.t(p, "casino.sl.pay", name(p, s), s.pay()));
        }
        if (g.kind == Kind.ROCKET && !g.history.isEmpty()) {
            lore.add("");
            lore.add(Lang.t(p, "casino.sl.rocket.last", String.join(" ", g.history)));
        }
        set(g, INFO, Items.make(Material.OAK_SIGN, Lang.t(p, "casino.slots.paytable"), lore), null);
    }

    /** The bottom row for this moment of the game. */
    private void controls(Player p, Game g) {
        for (int i = 0; i < 5; i++) set(g, CHIP0 + i, Items.filler(Material.BLACK_STAINED_GLASS_PANE), null);
        balance(p, g);
        // a win waiting on the risk machine: double it or take it
        if (g.kind == Kind.RISK && g.pending > 0) {
            set(g, CHIP0, Items.make(Material.RED_DYE, Lang.t(p, "casino.sl.risk.red", Text.fmt(g.pending * 2))), e -> guess(p, g, true));
            set(g, CHIP0 + 2, Items.make(Material.INK_SAC, Lang.t(p, "casino.sl.risk.black", Text.fmt(g.pending * 2))), e -> guess(p, g, false));
            set(g, ACTION, Items.glow(Items.make(Material.GOLD_BLOCK, Lang.t(p, "casino.sl.risk.take", Text.fmt(g.pending)))), e -> collect(p, g));
            return;
        }
        if (g.kind == Kind.ROCKET && g.flight != null) {
            set(g, ACTION, Items.glow(Items.make(Material.EMERALD_BLOCK, Lang.t(p, "casino.sl.rocket.cash", Text.fmt(cashValue(g))))), e -> cashOut(p, g));
            return;
        }
        if (g.kind == Kind.SCRATCH && g.ticket != null) {
            set(g, ACTION, Items.make(Material.BRUSH, Lang.t(p, "casino.sl.scratch.all")), e -> revealAll(p, g));
            return;
        }
        if (g.busy) {
            set(g, ACTION, Items.make(Material.CLOCK, Lang.t(p, "casino.spinning")), null);
            return;
        }
        for (int i = 0; i < BETS.length; i++) {
            int b = BETS[i];
            ItemStack chip = PackIcons.model(Items.make(b == g.bet ? Material.GOLD_BLOCK : Material.GOLD_NUGGET, Lang.t(p, "casino.bet", b)), PackIcons.chip(b));
            set(g, CHIP0 + i, b == g.bet ? Items.glow(chip) : chip, e -> {
                if (g.busy) return;
                g.bet = b;
                controls(p, g);
            });
        }
        set(g, ACTION, Items.make(Material.LEVER, Lang.t(p, g.kind == Kind.SCRATCH ? "casino.sl.scratch.buy" : g.kind == Kind.ROCKET ? "casino.sl.rocket.go" : "casino.slots.spin", g.bet)), e -> play(p, g));
    }

    private void play(Player p, Game g) {
        if (g.busy || g.kind == Kind.ROCKET && g.flight != null || g.kind == Kind.SCRATCH && g.ticket != null || g.pending > 0) return;
        if (!plugin.takeCoins(p, g.bet)) {
            Lang.msg(p, "shop.nomoney", Text.fmt(g.bet), Text.fmt(plugin.data(p).coins));
            Sfx.play(p, Sfx.ERROR, 0.7f, 1f);
            return;
        }
        Sfx.play(p, Sfx.CHIPS);
        switch (g.kind) {
            case ROCKET -> launch(p, g);
            case SCRATCH -> buyTicket(p, g);
            default -> spin(p, g);
        }
    }

    /** Coins to a player, or to their account when they have gone. */
    private void pay(UUID id, long amount) {
        Player p = plugin.getServer().getPlayer(id);
        if (p != null) plugin.addCoins(p, amount, Lang.t(p, "casino.reason"));
        else {
            plugin.dataStore().get(id).coins += amount;
            plugin.economy().gain(id, amount, "Automaty");
            plugin.dataStore().markDirty();
        }
    }

    private void won(Player p, Game g, long win) {
        Sfx.play(p, win >= g.bet * 30L ? Sfx.JACKPOT : Sfx.CASINO_WIN);
        Lang.msg(p, "casino.sl.win", Text.fmt(win), Lang.t(p, "casino.sl." + g.kind.name().toLowerCase()));
        if (win >= g.bet * 30L) for (Player o : plugin.gameLobby().around(p)) Lang.msg(o, "casino.slots.jackpot", Disguise.shown(p), Text.fmt(win));
    }

    private void lost(Player p) {
        p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_BASS, 0.8f, 0.6f);
    }

    // ---------------------------------------------------------------- reels: fruit, gems, risk

    private void threeRows(Player p, Game g, Sy[] middle, Sy[] set) {
        for (int c = 0; c < 3; c++) {
            show(p, g, GRID[c], pick(set, rnd));
            show(p, g, GRID[3 + c], middle[c]);
            show(p, g, GRID[6 + c], pick(set, rnd));
        }
    }

    private void spin(Player p, Game g) {
        g.busy = true;
        controls(p, g);
        Sy[] set = g.kind == Kind.FRUIT ? FRUITS : g.kind == Kind.GEMS ? GEMS : RISKS;
        // the fruit machine shows all nine, the others one row
        Sy[] result = roll(set, g.kind == Kind.FRUIT ? 9 : 3, rnd);
        int[] stopAt = {12, 18, 24};
        UUID id = p.getUniqueId();
        p.playSound(p.getLocation(), Sound.BLOCK_LEVER_CLICK, 1f, 0.8f);
        new BukkitRunnable() {
            int tick;

            @Override
            public void run() {
                tick++;
                boolean online = p.isOnline();
                for (int c = 0; online && c < 3; c++) {
                    if (tick > stopAt[c]) continue;
                    for (int r = 0; r < 3; r++) {
                        Sy s = tick < stopAt[c] ? pick(set, rnd) : g.kind == Kind.FRUIT ? result[r * 3 + c] : r == 1 ? result[c] : pick(set, rnd);
                        g.menu.getInventory().setItem(GRID[r * 3 + c], Items.make(s.icon(), name(p, s)));
                    }
                    if (tick == stopAt[c]) p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_BASEDRUM, 1f, 1f);
                }
                if (online && tick % 2 == 0) p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_HAT, 0.5f, 1.6f);
                if (online && tick < stopAt[2]) return;
                cancel();
                g.busy = false;
                landed(id, p, g, result);
            }
        }.runTaskTimer(plugin, 1L, 2L);
    }

    private void landed(UUID id, Player p, Game g, Sy[] r) {
        long win = switch (g.kind) {
            case FRUIT -> fruitWin(r) * (long) g.bet / 5;
            case GEMS -> gemsWin(r) * (long) g.bet;
            default -> riskWin(r) * (long) g.bet / 2;
        };
        boolean online = p.isOnline();
        if (g.kind == Kind.RISK && win > 0 && online) {
            g.pending = win;
            g.doubles = 0;
            Sfx.play(p, Sfx.CASINO_WIN);
            Lang.msg(p, "casino.sl.risk.won", Text.fmt(win));
            controls(p, g);
            return;
        }
        if (win > 0) pay(id, win);
        if (!online) return;
        if (win > 0) won(p, g, win);
        else lost(p);
        if (g.kind == Kind.GEMS && gemsFree(r)) {
            g.free += FREE_SPINS;
            Lang.msg(p, "casino.sl.gems.got", FREE_SPINS);
            Sfx.play(p, Sfx.JACKPOT);
        }
        controls(p, g);
        if (g.kind == Kind.GEMS && g.free > 0) {
            g.free--;
            g.busy = true;
            controls(p, g);
            p.sendActionBar(Text.mm(Lang.t(p, "casino.sl.gems.left", g.free)));
            plugin.getServer().getScheduler().runTaskLater(plugin, () -> {
                if (p.isOnline()) spin(p, g);
                else g.busy = false;
            }, 25L);
        }
    }

    // ---------------------------------------------------------------- risk

    private void guess(Player p, Game g, boolean red) {
        if (g.pending <= 0) return;
        boolean right = rnd.nextDouble() < GUESS;
        boolean cardRed = right == red;
        set(g, GRID[1], Items.make(cardRed ? Material.RED_CONCRETE : Material.BLACK_CONCRETE, Lang.t(p, cardRed ? "casino.sl.risk.isred" : "casino.sl.risk.isblack")), null);
        Sfx.play(p, Sfx.CARD);
        if (!right) {
            Lang.msg(p, "casino.sl.risk.lost", Text.fmt(g.pending));
            g.pending = 0;
            lost(p);
            controls(p, g);
            return;
        }
        g.pending *= 2;
        g.doubles++;
        if (g.doubles >= MAX_DOUBLES) {
            collect(p, g);
            return;
        }
        Sfx.play(p, Sfx.CASINO_WIN);
        controls(p, g);
    }

    private void collect(Player p, Game g) {
        long win = g.pending;
        if (win <= 0) return;
        g.pending = 0;
        pay(p.getUniqueId(), win);
        won(p, g, win);
        controls(p, g);
    }

    // ---------------------------------------------------------------- rocket

    private long cashValue(Game g) {
        return Math.round(g.bet * g.mult);
    }

    private void rocketView(Player p, Game g, double mult, boolean crashed) {
        // a column that grows with the multiplier: one step for each doubling
        int height = crashed ? 0 : (int) Math.min(3, Math.log(Math.max(1, mult)) / Math.log(2));
        for (int r = 0; r < 3; r++) for (int c = 0; c < 3; c++) {
            boolean lit = 3 - r <= height;
            ItemStack it = Items.filler(crashed ? Material.RED_STAINED_GLASS_PANE : lit ? Material.LIME_STAINED_GLASS_PANE : Material.GRAY_STAINED_GLASS_PANE);
            g.menu.getInventory().setItem(GRID[r * 3 + c], it);
        }
        String x = String.format(java.util.Locale.ROOT, "%.2f", mult);
        g.menu.getInventory().setItem(GRID[height >= 3 ? 1 : (2 - height) * 3 + 1], Items.make(crashed ? Material.TNT : Material.FIREWORK_ROCKET,
                Lang.t(p, crashed ? "casino.sl.rocket.boom" : "casino.sl.rocket.now", x)));
    }

    private void launch(Player p, Game g) {
        g.mult = 1.0;
        g.crash = crashPoint(rnd);
        UUID id = p.getUniqueId();
        g.flight = new BukkitRunnable() {
            int tick;

            @Override
            public void run() {
                if (!p.isOnline()) return;
                g.mult *= 1.012;
                if (g.mult >= g.crash) {
                    land(p, g);
                    return;
                }
                rocketView(p, g, g.mult, false);
                if (++tick % 5 == 0) {
                    set(g, ACTION, Items.glow(Items.make(Material.EMERALD_BLOCK, Lang.t(p, "casino.sl.rocket.cash", Text.fmt(cashValue(g))))), e -> cashOut(p, g));
                    p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_HAT, 0.5f, (float) Math.min(2, 0.8 + g.mult / 5));
                }
            }
        }.runTaskTimer(plugin, 10L, 2L);
        rocketView(p, g, 1.0, false);
        controls(p, g);
        p.playSound(p.getLocation(), Sound.ENTITY_FIREWORK_ROCKET_LAUNCH, 1f, 1f);
    }

    private void remember(Player p, Game g, String entry) {
        g.history.addFirst(entry);
        while (g.history.size() > 6) g.history.removeLast();
        info(p, g);
    }

    private void land(Player p, Game g) {
        g.flight.cancel();
        g.flight = null;
        String x = String.format(java.util.Locale.ROOT, "%.2f", g.crash);
        rocketView(p, g, g.crash, true);
        remember(p, g, "<red>" + x);
        Lang.msg(p, "casino.sl.rocket.lost", x, Text.fmt(g.bet));
        p.playSound(p.getLocation(), Sound.ENTITY_GENERIC_EXPLODE, 0.7f, 1.2f);
        controls(p, g);
    }

    private void cashOut(Player p, Game g) {
        if (g.flight == null) return;
        g.flight.cancel();
        g.flight = null;
        long win = cashValue(g);
        pay(p.getUniqueId(), win);
        won(p, g, win);
        remember(p, g, "<green>" + String.format(java.util.Locale.ROOT, "%.2f", g.mult));
        controls(p, g);
    }

    // ---------------------------------------------------------------- scratch

    private void buyTicket(Player p, Game g) {
        Sy prize = ticketPrize(rnd);
        g.prize = prize == null ? 0 : prize.pay();
        g.ticket = ticketFields(prize, rnd);
        g.shown = new boolean[9];
        for (int i = 0; i < 9; i++) {
            int at = i;
            set(g, FIELD[i], Items.make(Material.LIGHT_GRAY_CONCRETE, Lang.t(p, "casino.sl.scratch.field")), e -> reveal(p, g, at));
        }
        controls(p, g);
    }

    private void reveal(Player p, Game g, int i) {
        if (g.ticket == null || g.shown[i]) return;
        g.shown[i] = true;
        show(p, g, FIELD[i], g.ticket[i]);
        p.playSound(p.getLocation(), Sound.ITEM_BRUSH_BRUSHING_GENERIC, 0.8f, 1.4f);
        for (boolean s : g.shown) if (!s) return;
        finishTicket(p, g);
    }

    private void revealAll(Player p, Game g) {
        if (g.ticket == null) return;
        for (int i = 0; i < 9; i++) if (!g.shown[i]) {
            g.shown[i] = true;
            show(p, g, FIELD[i], g.ticket[i]);
        }
        finishTicket(p, g);
    }

    private void finishTicket(Player p, Game g) {
        long win = (long) g.prize * g.bet;
        g.ticket = null;
        if (win > 0) {
            pay(p.getUniqueId(), win);
            won(p, g, win);
        } else {
            lost(p);
            Lang.msg(p, "casino.sl.scratch.none");
        }
        controls(p, g);
    }

    // ---------------------------------------------------------------- leaving

    /** Whatever was still open is settled in the player's favour: what is won is won. */
    void quit(Player p) {
        Map<Kind, Game> mine = games.remove(p.getUniqueId());
        if (mine == null) return;
        UUID id = p.getUniqueId();
        for (Game g : mine.values()) {
            if (g.pending > 0) pay(id, g.pending);
            if (g.flight != null) {
                g.flight.cancel();
                pay(id, cashValue(g));
            }
            if (g.ticket != null && g.prize > 0) pay(id, (long) g.prize * g.bet);
        }
    }
}
