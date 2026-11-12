package eu.theredline.core;

import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.entity.Display;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.inventory.ItemStack;
import org.bukkit.util.Transformation;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.time.Duration;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;

/**
 * The casino's roulette, played together: each table runs one round every 30 seconds for everybody at it -
 * 20 s of bets, 7 s of spinning, 3 s of the result. The wheel on the table really turns and the ball really
 * runs round it and falls into the number everyone gets paid on. Bets: as many as you like in a round (single
 * numbers, colours, even / odd, halves, dozens), placed chip by chip in a menu you can close and open again;
 * a right click takes a chip back while bets are open.
 */
final class CasinoRoulette {
    static final int BET_TICKS = 400, SPIN_TICKS = 140, RESULT_TICKS = 60, DROP = 105;
    static final int[] CHIPS = {10, 50, 100, 500, 1000};
    static final int MAX_PER_ROUND = 10_000;
    /** The wheel's size (blocks across) and where on the table it sits (from the table model's centre). */
    private static final float SCALE = 0.78f;
    private static final double RIM = 0.88, POCKET = 0.64;

    enum Phase { BET, SPIN, RESULT }

    private final RedlineCore plugin;
    private final Random rnd = new Random();
    private final List<Table> tables = new ArrayList<>();
    private final Map<UUID, Integer> chip = new HashMap<>();
    /** Who has which table's menu open (to keep it live). */
    private final Map<UUID, Menu> open = new HashMap<>();
    private final Map<UUID, Integer> openTable = new HashMap<>();
    /** Whose menu the spin closed: it comes back with the next round if they are still at the table. */
    private final Map<UUID, Integer> comeBack = new HashMap<>();

    static final class Table {
        final int index;
        final double cx, cz, top, boardX, boardZ;
        ItemDisplay wheel, ball;
        TextDisplay board;
        Phase phase = Phase.BET;
        int t;
        double alpha, alpha0, spinSpeed;
        int result = 0, resultIdx = 0;
        double ballFrom;
        final Map<UUID, Map<String, Integer>> bets = new LinkedHashMap<>();
        final ArrayDeque<Integer> history = new ArrayDeque<>();

        Table(int index, double cx, double cz, double top, double boardX, double boardZ) {
            this.index = index;
            this.cx = cx;
            this.cz = cz;
            this.top = top;
            this.boardX = boardX;
            this.boardZ = boardZ;
        }
    }

    CasinoRoulette(RedlineCore plugin) {
        this.plugin = plugin;
    }

    /** A table: the model's centre {@code (x, z)}; the felt's top is at {@code top}. */
    void add(double x, double z, double top) {
        // the wheel sits on the right half of the table (its bowl: the model's x 8.5-23.5 of -8..24)
        tables.add(new Table(tables.size(), x + 8 / 16.0, z, top, x, z));
    }

    void start() {
        Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 2L, 2L);
        Bukkit.getScheduler().runTaskTimer(plugin, this::second, 20L, 20L);
    }

    // ---------------------------------------------------------------- bets

    private static int pays(String key) {
        return key.startsWith("n") ? 36 : key.startsWith("d") ? 3 : 2;
    }

    private static boolean wins(String key, int n) {
        if (key.startsWith("n")) return Integer.parseInt(key.substring(1)) == n;
        if (n == 0) return false;
        return switch (key) {
            case "red" -> CasinoModels.RED.contains(n);
            case "black" -> !CasinoModels.RED.contains(n);
            case "even" -> n % 2 == 0;
            case "odd" -> n % 2 == 1;
            case "low" -> n <= 18;
            case "high" -> n >= 19;
            case "d1" -> n <= 12;
            case "d2" -> n >= 13 && n <= 24;
            case "d3" -> n >= 25;
            default -> false;
        };
    }

    private static String colour(int n) {
        return n == 0 ? "<green>" : CasinoModels.RED.contains(n) ? "<red>" : "<dark_gray>";
    }

    private String label(Player p, String key) {
        if (key.startsWith("n")) return Lang.t(p, "casino.rl.number", colour(Integer.parseInt(key.substring(1))) + key.substring(1));
        return Lang.t(p, "casino.roulette." + switch (key) {
            case "d1" -> "dozen1";
            case "d2" -> "dozen2";
            case "d3" -> "dozen3";
            default -> key;
        });
    }

    private static int total(Map<String, Integer> b) {
        int s = 0;
        if (b != null) for (int v : b.values()) s += v;
        return s;
    }

    /** The nearest table to a player (clicking a table opens that one). */
    Table nearest(Location l) {
        Table best = null;
        double bd = Double.MAX_VALUE;
        for (Table t : tables) {
            double d = Math.pow(l.getX() - t.boardX, 2) + Math.pow(l.getZ() - t.boardZ, 2);
            if (d < bd) {
                bd = d;
                best = t;
            }
        }
        return best;
    }

    // ---------------------------------------------------------------- the menu

    void open(Player p, Table t) {
        if (t == null) return;
        // the table you have bets on, wherever you click
        for (Table other : tables) if (other != t && other.bets.containsKey(p.getUniqueId())) t = other;
        comeBack.remove(p.getUniqueId());
        Table table = t;
        int c = chip.getOrDefault(p.getUniqueId(), CHIPS[0]);
        Menu m = Menu.themed(PackArt.Theme.CASINO, 6, Lang.t(p, "casino.rl.title", table.index + 1, c));
        m.set(0, status(p, table));
        for (int i = 0; i < CHIPS.length; i++) {
            int v = CHIPS[i];
            ItemStack it = PackIcons.model(Items.make(v == c ? Material.GOLD_BLOCK : Material.GOLD_NUGGET, Lang.t(p, "casino.bet", v)), PackIcons.chip(v));
            m.set(1 + i, v == c ? Items.glow(it) : it, e -> {
                chip.put(p.getUniqueId(), v);
                open(p, table);
            });
        }
        betSlot(p, table, m, 6, "low", Material.LIGHT_BLUE_WOOL);
        betSlot(p, table, m, 7, "high", Material.BLUE_WOOL);
        m.set(8, Items.make(Material.BARRIER, Lang.t(p, "casino.rl.clear"), Lang.lines(p, "casino.rl.clear.lore")), e -> clear(p, table));
        for (int n = 1; n <= 36; n++) betSlot(p, table, m, 8 + n, "n" + n, null);
        betSlot(p, table, m, 45, "n0", null);
        betSlot(p, table, m, 46, "red", Material.RED_WOOL);
        betSlot(p, table, m, 47, "black", Material.BLACK_WOOL);
        betSlot(p, table, m, 48, "even", Material.WHITE_WOOL);
        betSlot(p, table, m, 49, "odd", Material.GRAY_WOOL);
        betSlot(p, table, m, 50, "d1", Material.YELLOW_WOOL);
        betSlot(p, table, m, 51, "d2", Material.ORANGE_WOOL);
        betSlot(p, table, m, 52, "d3", Material.MAGENTA_WOOL);
        m.set(53, Items.make(Material.GOLD_INGOT, Lang.t(p, "shop.balance", Text.fmt(plugin.data(p).coins))));
        m.fill(Material.GREEN_STAINED_GLASS_PANE);
        p.openInventory(m.getInventory());
        open.put(p.getUniqueId(), m);
        openTable.put(p.getUniqueId(), table.index);
    }

    private ItemStack betItem(Player p, Table t, String key, Material mat) {
        int n = key.startsWith("n") ? Integer.parseInt(key.substring(1)) : -1;
        Material m = mat != null ? mat : n == 0 ? Material.LIME_CONCRETE : CasinoModels.RED.contains(n) ? Material.RED_CONCRETE : Material.BLACK_CONCRETE;
        int mine = t.bets.getOrDefault(p.getUniqueId(), Map.of()).getOrDefault(key, 0);
        List<String> lore = new ArrayList<>();
        lore.add(Lang.t(p, "casino.rl.pays", pays(key) - 1));
        if (mine > 0) lore.add(Lang.t(p, "casino.rl.your", Text.fmt(mine)));
        lore.add("");
        lore.add(Lang.t(p, "casino.rl.howto"));
        ItemStack it = Items.make(m, n >= 0 ? colour(n) + "<bold>" + n : label(p, key), lore);
        if (n > 0) it.setAmount(n);
        return mine > 0 ? Items.glow(it) : it;
    }

    private void betSlot(Player p, Table t, Menu m, int slot, String key, Material mat) {
        m.set(slot, betItem(p, t, key, mat), e -> {
            if (e.isRightClick()) take(p, t, key, m, slot, mat);
            else bet(p, t, key, m, slot, mat);
        });
    }

    private void bet(Player p, Table t, String key, Menu m, int slot, Material mat) {
        if (t.phase != Phase.BET) {
            p.sendActionBar(Text.mm(Lang.t(p, "casino.rl.closed")));
            Sfx.play(p, Sfx.ERROR, 0.6f, 1f);
            return;
        }
        int c = chip.getOrDefault(p.getUniqueId(), CHIPS[0]);
        Map<String, Integer> mine = t.bets.computeIfAbsent(p.getUniqueId(), k -> new LinkedHashMap<>());
        if (total(mine) + c > MAX_PER_ROUND) {
            p.sendActionBar(Text.mm(Lang.t(p, "casino.rl.max", Text.fmt(MAX_PER_ROUND))));
            Sfx.play(p, Sfx.ERROR, 0.6f, 1f);
            return;
        }
        if (!plugin.takeCoins(p, c)) {
            Lang.msg(p, "shop.nomoney", Text.fmt(c), Text.fmt(plugin.data(p).coins));
            Sfx.play(p, Sfx.ERROR, 0.7f, 1f);
            return;
        }
        mine.merge(key, c, Integer::sum);
        Sfx.play(p, Sfx.CHIPS, 0.7f, 1f);
        refresh(p, t, m, slot, key, mat);
    }

    private void take(Player p, Table t, String key, Menu m, int slot, Material mat) {
        Map<String, Integer> mine = t.bets.get(p.getUniqueId());
        if (t.phase != Phase.BET || mine == null || !mine.containsKey(key)) return;
        int c = Math.min(chip.getOrDefault(p.getUniqueId(), CHIPS[0]), mine.get(key));
        int left = mine.get(key) - c;
        if (left <= 0) mine.remove(key);
        else mine.put(key, left);
        if (mine.isEmpty()) t.bets.remove(p.getUniqueId());
        give(p.getUniqueId(), c, null);
        Sfx.play(p, Sfx.CHIPS, 0.6f, 0.8f);
        refresh(p, t, m, slot, key, mat);
    }

    private void refresh(Player p, Table t, Menu m, int slot, String key, Material mat) {
        m.set(slot, betItem(p, t, key, mat), e -> {
            if (e.isRightClick()) take(p, t, key, m, slot, mat);
            else bet(p, t, key, m, slot, mat);
        });
        m.getInventory().setItem(0, status(p, t));
        m.getInventory().setItem(53, Items.make(Material.GOLD_INGOT, Lang.t(p, "shop.balance", Text.fmt(plugin.data(p).coins))));
    }

    private void clear(Player p, Table t) {
        if (t.phase != Phase.BET) {
            p.sendActionBar(Text.mm(Lang.t(p, "casino.rl.closed")));
            return;
        }
        Map<String, Integer> mine = t.bets.remove(p.getUniqueId());
        int back = total(mine);
        if (back > 0) {
            give(p.getUniqueId(), back, null);
            Lang.msg(p, "casino.rl.cleared", Text.fmt(back));
        }
        open(p, t);
    }

    private ItemStack status(Player p, Table t) {
        String name = switch (t.phase) {
            case BET -> Lang.t(p, "casino.rl.phase.bet", secondsLeft(t));
            case SPIN -> Lang.t(p, "casino.rl.phase.spin");
            case RESULT -> Lang.t(p, "casino.rl.phase.result", colour(t.result) + "<bold>" + t.result);
        };
        ItemStack it = Items.make(Material.CLOCK, name, Lang.lines(p, "casino.rl.status", Text.fmt(total(t.bets.get(p.getUniqueId()))),
                Text.fmt(plugin.data(p).coins), history(t)));
        if (t.phase == Phase.BET) it.setAmount(Math.max(1, secondsLeft(t)));
        return it;
    }

    private static int secondsLeft(Table t) {
        return Math.max(0, (BET_TICKS - t.t + 19) / 20);
    }

    private static String history(Table t) {
        if (t.history.isEmpty()) return "<dark_gray>–";
        StringBuilder sb = new StringBuilder();
        for (int n : t.history) sb.append(colour(n)).append(n).append(" ");
        return sb.toString().trim();
    }

    private boolean viewing(Player p, Table t) {
        Menu m = open.get(p.getUniqueId());
        return m != null && Integer.valueOf(t.index).equals(openTable.get(p.getUniqueId())) && p.getOpenInventory().getTopInventory().getHolder() == m;
    }

    /** Coins back or won (also to players who left). */
    private void give(UUID id, long amount, String reason) {
        Player p = Bukkit.getPlayer(id);
        if (p != null && reason != null) plugin.addCoins(p, amount, reason);
        else if (p != null) {
            plugin.data(p).coins += amount;
            plugin.economy().gain(p.getName(), amount, "Ruleta");
            plugin.dataStore().markDirty();
        } else {
            plugin.dataStore().get(id).coins += amount;
            plugin.economy().gain(id, amount, "Ruleta");
            plugin.dataStore().markDirty();
        }
    }

    // ---------------------------------------------------------------- the table's things

    /** The turning wheel, the ball and the board over the table (again after the casino is decorated). */
    void spawn(World w) {
        for (Table t : tables) {
            t.wheel = w.spawn(new Location(w, t.cx, t.top + 0.5 * SCALE, t.cz, 180f, 0f), ItemDisplay.class, d -> {
                d.setItemStack(model("casino_rwheel"));
                d.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.NONE);
                d.setPersistent(false);
                d.addScoreboardTag("rl_casino");
                d.setBrightness(new Display.Brightness(14, 14));
                d.setTransformation(pose(t.alpha));
            });
            t.ball = w.spawn(ballAt(w, t, t.alpha, t.resultIdx, POCKET, 0), ItemDisplay.class, d -> {
                d.setItemStack(model("casino_ball"));
                d.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.NONE);
                d.setPersistent(false);
                d.addScoreboardTag("rl_casino");
                d.setBrightness(new Display.Brightness(15, 15));
                d.setTeleportDuration(2);
                d.setTransformation(new Transformation(new Vector3f(), new Quaternionf(), new Vector3f(0.6f, 0.6f, 0.6f), new Quaternionf()));
            });
            t.board = w.spawn(new Location(w, t.boardX, t.top + 1.6, t.boardZ), TextDisplay.class, d -> {
                d.setBillboard(Display.Billboard.CENTER);
                d.setPersistent(false);
                d.addScoreboardTag("rl_casino");
                d.setShadowed(true);
                d.setBackgroundColor(Color.fromARGB(150, 10, 40, 20));
                d.setTransformation(new Transformation(new Vector3f(), new Quaternionf(), new Vector3f(0.9f, 0.9f, 0.9f), new Quaternionf()));
            });
            board(t);
        }
    }

    private static ItemStack model(String id) {
        ItemStack item = new ItemStack(Material.PAPER);
        var meta = item.getItemMeta();
        meta.setItemModel(new org.bukkit.NamespacedKey("rlgmng", id));
        item.setItemMeta(meta);
        return item;
    }

    private static Transformation pose(double alpha) {
        return new Transformation(new Vector3f(), new Quaternionf().rotationY((float) alpha), new Vector3f(SCALE, SCALE, SCALE), new Quaternionf());
    }

    /** Where pocket {@code k} points in the world when the wheel is turned by {@code alpha}. */
    private static double pocketAngle(int k, double alpha) {
        double theta = Math.toRadians(-90 + k * 360.0 / CasinoModels.POCKETS.length);
        Vector3f v = new Quaternionf().rotationY((float) alpha).transform(new Vector3f((float) Math.cos(theta), 0, (float) Math.sin(theta)));
        return Math.atan2(v.z, v.x);
    }

    private static Location at(World w, Table t, double angle, double radius, double lift) {
        double r = radius * SCALE / 2;
        return new Location(w, t.cx + Math.cos(angle) * r, t.top + SCALE / 16.0 + 0.04 + lift, t.cz + Math.sin(angle) * r);
    }

    private static Location ballAt(World w, Table t, double alpha, int k, double radius, double lift) {
        return at(w, t, pocketAngle(k, alpha), radius, lift);
    }

    private void board(Table t) {
        if (t.board == null || !t.board.isValid()) return;
        String phase = switch (t.phase) {
            case BET -> "<green><bold>⏳ " + secondsLeft(t) + " s</bold> <gray>· sázky / bets";
            case SPIN -> "<yellow><bold>🎡 ...";
            case RESULT -> colour(t.result) + "<bold>" + t.result + " " + (t.result == 0 ? "ZERO" : CasinoModels.RED.contains(t.result) ? "ČERVENÁ · RED" : "ČERNÁ · BLACK");
        };
        t.board.text(Text.mm("<gold><bold>RULETA · ROULETTE #" + (t.index + 1) + "</bold>\n" + phase + "\n" + history(t)));
    }

    // ---------------------------------------------------------------- the round

    private World world() {
        return plugin.casino().world();
    }

    /** Every 2 ticks: the round goes on, the wheel turns, the ball runs. */
    private void tick() {
        World w = world();
        if (w == null || w.getPlayers().isEmpty()) return;
        for (Table t : tables) {
            if (t.wheel == null || !t.wheel.isValid() || t.ball == null || !t.ball.isValid()) {
                if (t.wheel != null) t.wheel.remove();
                if (t.ball != null) t.ball.remove();
                if (t.board != null) t.board.remove();
                spawn1(w, t);
            }
            t.t += 2;
            switch (t.phase) {
                case BET -> {
                    // the wheel turns slowly while people bet; the ball lies in the last number
                    t.alpha += 0.004;
                    turn(t, 2);
                    t.ball.teleport(ballAt(w, t, t.alpha, t.resultIdx, POCKET, 0));
                    if (t.t >= BET_TICKS) spin(w, t);
                }
                case SPIN -> {
                    double f = Math.min(1, t.t / (double) SPIN_TICKS);
                    t.alpha = t.alpha0 + t.spinSpeed * SPIN_TICKS * (f - f * f / 2);
                    turn(t, 2);
                    double drop = pocketAngle(t.resultIdx, t.alpha0 + t.spinSpeed * SPIN_TICKS * (DROP / (double) SPIN_TICKS - Math.pow(DROP / (double) SPIN_TICKS, 2) / 2));
                    if (t.t < DROP) {
                        double g = t.t / (double) DROP;
                        double angle = drop + t.ballFrom * (1 - g) * (1 - g);
                        double settle = Math.max(0, (g - 0.65) / 0.35);
                        double radius = RIM - (RIM - POCKET) * settle * settle * (3 - 2 * settle);
                        // it bounces over the frets before it settles
                        double lift = g > 0.65 ? Math.abs(Math.sin(g * 40)) * 0.05 * (1 - g) * 3 : 0;
                        t.ball.teleport(at(w, t, angle, radius, lift));
                        if (g > 0.65 && t.t % 4 == 0) w.playSound(t.ball.getLocation(), Sound.BLOCK_BAMBOO_WOOD_BUTTON_CLICK_ON, 0.5f, 1.6f + (float) g * 0.3f);
                        else if (t.t % 6 == 0) w.playSound(t.ball.getLocation(), Sound.BLOCK_NOTE_BLOCK_HAT, 0.25f, 2f);
                    } else {
                        if (t.t - 2 < DROP) Sfx.at(t.ball.getLocation(), Sfx.ROULETTE, 0.8f, 1f);
                        t.ball.teleport(ballAt(w, t, t.alpha, t.resultIdx, POCKET, 0));
                    }
                    if (t.t >= SPIN_TICKS) result(w, t);
                }
                case RESULT -> {
                    t.ball.teleport(ballAt(w, t, t.alpha, t.resultIdx, POCKET, 0));
                    if (t.t % 10 == 0) w.spawnParticle(Particle.WAX_ON, t.ball.getLocation().add(0, 0.15, 0), 3, 0.05, 0.05, 0.05, 0);
                    if (t.t >= RESULT_TICKS) {
                        t.phase = Phase.BET;
                        t.t = 0;
                        t.bets.clear();
                        board(t);
                        newRound(w, t);
                        for (Player p : w.getPlayers()) if (p.getLocation().distanceSquared(new Location(w, t.boardX, t.top, t.boardZ)) < 100)
                            p.sendActionBar(Text.mm(Lang.t(p, "casino.rl.newround")));
                    }
                }
            }
        }
    }

    /** Menus left open show the new round's empty table; a menu the spin closed comes back. */
    private void newRound(World w, Table t) {
        for (UUID id : new ArrayList<>(open.keySet())) {
            Player p = Bukkit.getPlayer(id);
            if (p != null && viewing(p, t)) open(p, t);
        }
        Location here = new Location(w, t.boardX, t.top, t.boardZ);
        for (var e : new ArrayList<>(comeBack.entrySet())) {
            if (e.getValue() != t.index) continue;
            comeBack.remove(e.getKey());
            Player p = Bukkit.getPlayer(e.getKey());
            // only if they are still here and aren't doing anything else
            if (p == null || !p.getWorld().equals(w) || p.getLocation().distanceSquared(here) > 144) continue;
            if (p.getOpenInventory().getType() == org.bukkit.event.inventory.InventoryType.CRAFTING) open(p, t);
        }
    }

    private void spawn1(World w, Table t) {
        List<Table> one = new ArrayList<>(tables);
        tables.clear();
        tables.add(t);
        spawn(w);
        tables.clear();
        tables.addAll(one);
    }

    private void turn(Table t, int ticks) {
        t.wheel.setInterpolationDelay(0);
        t.wheel.setInterpolationDuration(ticks);
        t.wheel.setTransformation(pose(t.alpha));
    }

    /** Bets close, the wheel gets a push, the ball goes the other way; the number is drawn now. */
    private void spin(World w, Table t) {
        t.phase = Phase.SPIN;
        t.t = 0;
        t.resultIdx = rnd.nextInt(CasinoModels.POCKETS.length);
        t.result = CasinoModels.POCKETS[t.resultIdx];
        t.alpha0 = t.alpha;
        t.spinSpeed = 0.10 + rnd.nextDouble() * 0.04;
        // which way the pockets move in the world, so the ball can run against them (about four rounds)
        double a = pocketAngle(0, t.alpha), b = pocketAngle(0, t.alpha + 0.01);
        double dir = Math.signum(Math.sin(b - a));
        t.ballFrom = dir * Math.PI * 2 * (4 + rnd.nextDouble());
        board(t);
        for (UUID id : new ArrayList<>(open.keySet())) {
            Player p = Bukkit.getPlayer(id);
            if (p != null && viewing(p, t)) {
                p.closeInventory();
                comeBack.put(id, t.index);
            }
        }
        Location here = new Location(w, t.boardX, t.top, t.boardZ);
        for (Player p : w.getPlayers()) {
            if (p.getLocation().distanceSquared(here) > 144 && !t.bets.containsKey(p.getUniqueId())) continue;
            p.showTitle(Title.title(Text.mm(Lang.t(p, "casino.rl.spin.title")), Text.mm(Lang.t(p, "casino.rl.spin.sub")),
                    Title.Times.times(Duration.ofMillis(150), Duration.ofMillis(1800), Duration.ofMillis(300))));
            Sfx.play(p, Sfx.SHUFFLE, 0.4f, 1.4f);
        }
    }

    private void result(World w, Table t) {
        t.phase = Phase.RESULT;
        t.t = 0;
        t.history.addFirst(t.result);
        while (t.history.size() > 8) t.history.removeLast();
        board(t);
        w.spawnParticle(Particle.FIREWORK, t.ball.getLocation().add(0, 0.2, 0), 12, 0.1, 0.1, 0.1, 0.03);
        for (var e : t.bets.entrySet()) {
            UUID id = e.getKey();
            long staked = total(e.getValue()), won = 0;
            for (var b : e.getValue().entrySet()) if (wins(b.getKey(), t.result)) won += (long) b.getValue() * pays(b.getKey());
            Player p = Bukkit.getPlayer(id);
            String num = colour(t.result) + "<bold>" + t.result + "</bold>";
            if (won > 0) {
                give(id, won, p == null ? null : Lang.t(p, "casino.reason"));
                if (p != null) {
                    Lang.msg(p, "casino.rl.win", num, Text.fmt(won), Text.fmt(staked));
                    Sfx.play(p, won >= staked * 10 ? Sfx.JACKPOT : Sfx.CASINO_WIN);
                    if (won >= 5000) for (Player o : w.getPlayers()) if (!o.equals(p)) Lang.msg(o, "casino.rl.bigwin", Disguise.shown(p), Text.fmt(won));
                }
            } else if (p != null) {
                Lang.msg(p, "casino.rl.lose", num, Text.fmt(staked));
                p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_BASS, 1f, 0.6f);
            }
        }
    }

    /** Every second: the boards count down, open menus show the time. */
    private void second() {
        World w = world();
        if (w == null) return;
        for (Table t : tables) board(t);
        for (UUID id : new ArrayList<>(open.keySet())) {
            Player p = Bukkit.getPlayer(id);
            Integer ti = openTable.get(id);
            if (p == null || ti == null || ti >= tables.size() || !viewing(p, tables.get(ti))) {
                open.remove(id);
                openTable.remove(id);
                continue;
            }
            open.get(id).getInventory().setItem(0, status(p, tables.get(ti)));
        }
    }
}
