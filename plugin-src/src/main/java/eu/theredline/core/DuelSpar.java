package eu.theredline.core;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Mannequin;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.util.Vector;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/**
 * Admin test of the Duels AI on the real server: {@code /duel aitest <level> <level> [mode] [1.8|1.9] [pairs]} puts
 * pairs of AI bots next to the admin and lets them fight each other with the server's own physics, knockback, armour
 * and damage. At the end the admin gets the result and the numbers (hits, accuracy, crits, techniques, mistakes, think
 * time and the server's TPS/MSPT while they fought). Nobody else can hit them; they go after 3 minutes, when the admin
 * leaves, or with {@code /duel aitest stop}.
 */
final class DuelSpar implements Listener {
    static final String TAG = "duel_spar";
    private static final long MAX_TICKS = 20 * 180;

    private final RedlineCore plugin;
    private final List<Pair> pairs = new ArrayList<>();

    private final class Pair {
        final DuelBot a, b;
        final UUID admin;
        final Duels.Mode mode;
        final boolean old;
        final long started = Bukkit.getCurrentTick();
        int hitsA, hitsB;
        boolean over;
        double mspt;
        long msptN;

        Pair(DuelBot a, DuelBot b, UUID admin, Duels.Mode mode, boolean old) {
            this.a = a;
            this.b = b;
            this.admin = admin;
            this.mode = mode;
            this.old = old;
        }

        DuelBot of(Entity e) {
            return a.body.equals(e) ? a : b.body.equals(e) ? b : null;
        }

        DuelBot other(DuelBot x) {
            return x == a ? b : a;
        }
    }

    DuelSpar(RedlineCore plugin) {
        this.plugin = plugin;
    }

    void start() {
        Bukkit.getPluginManager().registerEvents(this, plugin);
        Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 1L, 1L);
    }

    /** {@code args} after "aitest". */
    void command(Player p, String[] args) {
        if (args.length >= 1 && args[0].equalsIgnoreCase("stop")) {
            int n = 0;
            for (Pair x : new ArrayList<>(pairs)) if (x.admin.equals(p.getUniqueId())) {
                finish(x, null, "zastaveno");
                n++;
            }
            Text.msg(p, "<gray>AI test: zastaveno " + n + " zápasů.");
            return;
        }
        if (args.length < 2) {
            Text.msg(p, "<yellow>/duel aitest <úroveň> <úroveň> [mód] [1.8|1.9] [počet párů]  <gray>úrovně: easy normal hard expert master");
            Text.msg(p, "<gray>módy: classic nodebuff gapple combo boxing netherite archer mace  <dark_gray>• /duel aitest stop • /duel aistats");
            return;
        }
        DuelBot.Level la, lb;
        Duels.Mode mode = Duels.Mode.CLASSIC;
        try {
            la = DuelBot.Level.valueOf(args[0].toUpperCase(Locale.ROOT));
            lb = DuelBot.Level.valueOf(args[1].toUpperCase(Locale.ROOT));
            if (args.length >= 3) mode = Duels.Mode.valueOf(args[2].toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            Text.msg(p, "<red>Neznámá úroveň nebo mód.");
            return;
        }
        if (mode == Duels.Mode.SUMO || mode.spleef() || mode == Duels.Mode.MINI_UHC) {
            Text.msg(p, "<red>Sumo a spleef potřebují svou arénu: vyzkoušej je přes menu AI v Duels.");
            return;
        }
        boolean old = !mode.modernOnly && !(args.length >= 4 && args[3].startsWith("1.9"));
        int count = args.length >= 5 ? Math.max(1, Math.min(20, parseInt(args[4]))) : 1;
        Location base = p.getLocation();
        Vector fwd = base.getDirection().setY(0);
        if (fwd.lengthSquared() < 1e-4) fwd = new Vector(0, 0, 1);
        fwd.normalize();
        Vector side = new Vector(-fwd.getZ(), 0, fwd.getX());
        for (int i = 0; i < count; i++) {
            Location mid = base.clone().add(fwd.clone().multiply(8)).add(side.clone().multiply((i - (count - 1) / 2.0) * 14));
            Location la0 = mid.clone().add(side.clone().multiply(-4)), lb0 = mid.clone().add(side.clone().multiply(4));
            DuelBot a = spawn(la0, la, mode, old, "A"), b = spawn(lb0, lb, mode, old, "B");
            pairs.add(new Pair(a, b, p.getUniqueId(), mode, old));
        }
        Text.msg(p, "<green>AI test: " + count + "× " + la.color + la.name() + " <gray>(A) vs " + lb.color + lb.name() + " <gray>(B), " + mode.name
                + ", " + (old ? "1.8" : "1.9+") + ". <dark_gray>Výsledek přijde do chatu.");
    }

    private static int parseInt(String s) {
        try {
            return Integer.parseInt(s);
        } catch (NumberFormatException e) {
            return 1;
        }
    }

    private DuelBot spawn(Location at, DuelBot.Level lv, Duels.Mode mode, boolean old, String side) {
        at.setY(at.getWorld().getHighestBlockYAt(at) + 1);
        Mannequin body = at.getWorld().spawn(at, Mannequin.class, m -> {
            m.setPersistent(false);
            m.setImmovable(false);
            m.setDescription(null);
            m.addScoreboardTag(TAG);
            m.customName(Text.mm(lv.color + "<bold>[AI " + side + "]</bold> <white>" + lv.name()));
            m.setCustomNameVisible(true);
            m.setMaximumNoDamageTicks(mode == Duels.Mode.COMBO ? 3 : 20);
        });
        DuelBot.equip(body, mode);
        return new DuelBot(body, lv, mode, old, null, null);
    }

    private void tick() {
        if (pairs.isEmpty()) return;
        for (Pair x : new ArrayList<>(pairs)) {
            if (x.over) continue;
            if (!x.a.body.isValid() || !x.b.body.isValid()) {
                finish(x, !x.a.body.isValid() ? x.b : x.a, "druhý zmizel");
                continue;
            }
            x.a.tick(x.b.body, x.b.lastSwing());
            x.b.tick(x.a.body, x.a.lastSwing());
            x.mspt += Bukkit.getAverageTickTime();
            x.msptN++;
            for (DuelBot d : new DuelBot[]{x.a, x.b})
                if (d.body.getLocation().getY() < d.body.getWorld().getMinHeight() + 2 || d.body.getLocation().getY() < x.a.body.getWorld().getSeaLevel() - 60) {
                    finish(x, x.other(d), "spadl");
                    break;
                }
            if (!x.over && Bukkit.getCurrentTick() - x.started > MAX_TICKS) finish(x, null, "čas vypršel");
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onDamage(EntityDamageEvent e) {
        if (!(e.getEntity() instanceof Mannequin m) || !m.getScoreboardTags().contains(TAG)) return;
        Pair x = null;
        for (Pair q : pairs) if (q.of(m) != null) x = q;
        if (x == null || x.over) {
            e.setCancelled(true);
            return;
        }
        DuelBot me = x.of(m), other = x.other(me);
        if (e instanceof EntityDamageByEntityEvent ed) {
            Entity src = ed.getDamager() instanceof Projectile pr && pr.getShooter() instanceof Entity s ? s : ed.getDamager();
            if (!src.equals(other.body)) {
                e.setCancelled(true);
                return;
            }
        }
        if (e.getCause() == EntityDamageEvent.DamageCause.FALL) {
            e.setCancelled(true);
            return;
        }
        e.setCancelled(false);
        if (me.shieldUp() && e instanceof EntityDamageByEntityEvent) {
            // the vanilla shield took it
            return;
        }
        if (x.mode == Duels.Mode.BOXING) {
            e.setDamage(0);
            me.hurt(1);
            int n = me == x.a ? ++x.hitsB : ++x.hitsA;
            if (n >= 100) finish(x, other, "100 zásahů");
            return;
        }
        me.hurt(e.getFinalDamage(), e instanceof EntityDamageByEntityEvent);
        if (m.getHealth() - e.getFinalDamage() <= 0) {
            e.setCancelled(true);
            if (x.mode == Duels.Mode.NETHERITE && me.useTotem()) return;
            finish(x, other, "zabit");
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        for (Pair x : new ArrayList<>(pairs)) if (x.admin.equals(e.getPlayer().getUniqueId())) finish(x, null, "admin odešel");
    }

    private void finish(Pair x, DuelBot winner, String why) {
        if (x.over) return;
        x.over = true;
        pairs.remove(x);
        Player p = Bukkit.getPlayer(x.admin);
        if (p != null) {
            double secs = (Bukkit.getCurrentTick() - x.started) / 20.0;
            String w = winner == null ? "<gray>remíza" : (winner == x.a ? "<green>A " : "<green>B ") + winner.level.color + winner.level.name();
            Text.msg(p, "<dark_gray>----- <white>AI test " + x.mode.name + " " + (x.old ? "1.8" : "1.9+") + " <dark_gray>-----");
            Text.msg(p, "<gray>Vítěz: " + w + " <gray>(" + why + "), " + String.format(Locale.ROOT, "%.1f s", secs)
                    + (x.mode == Duels.Mode.BOXING ? " <gray>zásahy A " + x.hitsA + " : B " + x.hitsB : ""));
            for (DuelBot d : new DuelBot[]{x.a, x.b}) Text.msg(p, (d == x.a ? "<white>A " : "<white>B ") + d.level.color + d.level.name() + " <gray>" + line(d));
            Text.msg(p, String.format(Locale.ROOT, "<gray>Server během zápasu: <white>%.2f ms<gray>/tick (MSPT), TPS teď <white>%.1f",
                    x.msptN == 0 ? 0 : x.mspt / x.msptN, Bukkit.getTPS()[0]));
        }
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            x.a.remove();
            x.b.remove();
        }, 40L);
    }

    /** One bot's numbers. */
    static String line(DuelBot d) {
        DuelBrain.Stats s = d.brain.stats;
        long mistakes = 0;
        for (long m : s.mistakes) mistakes += m;
        return String.format(Locale.ROOT, "švihy %d, zásahy %d (%.0f%%), crity %d, sprint %d, w-tap %d, s-tap %d, jump reset %d, léčení %d, perly %d, štít %d, chyby %d, myšlení %.1f µs/tick",
                d.swings, d.landed, d.swings == 0 ? 0 : 100.0 * d.landed / d.swings, s.crits, s.sprintHits, s.wtaps, s.staps, s.jumpResets, s.heals, s.pearls, s.blocks, mistakes,
                d.thinks == 0 ? 0 : d.nanos / 1000.0 / d.thinks);
    }

    void stopAll() {
        for (Pair x : new ArrayList<>(pairs)) {
            x.over = true;
            x.a.remove();
            x.b.remove();
        }
        pairs.clear();
    }

    int running() {
        return pairs.size();
    }
}
