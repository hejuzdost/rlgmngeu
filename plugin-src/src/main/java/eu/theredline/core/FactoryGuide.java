package eu.theredline.core;

import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * The guide in Redline Factory. While something has to be repaired or carried, a trail of light on the ground leads
 * there. Newcomers (the first dozen and a half purchases of the first run) always have one next step: the pad they
 * can afford, the vault worth emptying, the cash machine with their backpack - or, while they are saving up, the
 * story's goal. Later there is only a line now and then: the story's goal and the next purchase with the time left.
 * Only the owner sees any of it; it is silent in films and fights.
 */
final class FactoryGuide {
    private static final int STEPS = 16;
    private static final Particle.DustOptions BUY = new Particle.DustOptions(Color.fromRGB(0x5CFF7A), 1.1f),
            GOLD = new Particle.DustOptions(Color.fromRGB(0xFFC83C), 1.1f), FIX = new Particle.DustOptions(Color.fromRGB(0xFF5A4A), 1.1f),
            CARRY = new Particle.DustOptions(Color.fromRGB(0x4FB4FF), 1.1f);

    private final Tycoon ty;

    FactoryGuide(Tycoon ty) {
        this.ty = ty;
    }

    static boolean guided(Tycoon.Profile o) {
        return o.rebirths == 0 && o.bought.size() < STEPS;
    }

    /** Every second, for the owner of a running factory. */
    void second(Player p, Tycoon.Site s) {
        Tycoon.Profile o = s.owner;
        if (ty.tutorial.playing(p) || ty.combat.fighting(p) || ty.raiders.active(s) || ty.siteAt(p.getLocation()) != s) return;
        // a repair or a crate first: the trail, their own lines say the rest
        double[] to = ty.events.target(s, p);
        if (to != null) {
            trail(p, s, to, FIX);
            return;
        }
        to = ty.orders.target(s, p);
        if (to != null) {
            trail(p, s, to, CARRY);
            return;
        }
        boolean fresh = guided(o);
        if (o.carried >= 1) {
            // the backpack bar (FactoryLogistics) already says where to take it
            if (fresh) trail(p, s, pad(Tycoon.ATM_PAD), GOLD);
            return;
        }
        if (!fresh) {
            // three seconds out of twenty, by turns the story and the next purchase; not for somebody who went away
            long t = ty.tickNo / 20;
            if (t % 20 >= 3 || ty.orders.busy(s) || System.currentTimeMillis() - s.lastMove > 60_000) return;
            if (t / 20 % 2 == 0 && story(p, s, false)) return;
            next(p, o);
            return;
        }
        Tycoon.Item best = null, next = null;
        for (Tycoon.Item it : ty.items.values()) {
            if (!ty.available(o, it)) continue;
            if (next == null || it.price(o) < next.price(o)) next = it;
            // of what you can afford the machines first: they bring the money for the rest
            if (it.price(o) <= o.cash && (best == null || worth(it) > worth(best))) best = it;
        }
        if (best != null) {
            p.sendActionBar(Text.mm(Lang.t(p, "rf.guide.buy", Lang.t(p, "rf.i." + best.id()))));
            trail(p, s, new double[]{best.px() + 1, best.pz() + 1}, BUY);
        } else if (next != null) {
            double missing = next.price(o) - o.cash;
            if (o.vault >= missing || o.vault >= next.price(o) * 0.6) {
                p.sendActionBar(Text.mm(Lang.t(p, "rf.guide.vault", Tycoon.money(o.vault))));
                trail(p, s, pad(Tycoon.COLLECT_PAD), GOLD);
            } else if (ty.orders.busy(s) || !story(p, s, true)) p.sendActionBar(Text.mm(Lang.t(p, "rf.guide.wait", Lang.t(p, "rf.i." + next.id()), Tycoon.moneyUp(Math.max(1, missing - o.vault)))));
        }
    }

    private static double[] pad(int[] pad) {
        return new double[]{pad[0] + 1, pad[1] + 1};
    }

    /** What the story wants to be done: a line and (for newcomers) the trail; false when there is nothing to do about it now. */
    private boolean story(Player p, Tycoon.Site s, boolean trail) {
        for (FactoryStory.Goal g : ty.story.open(s.owner)) if (goal(p, s, g, trail)) return true;
        return false;
    }

    private boolean goal(Player p, Tycoon.Site s, FactoryStory.Goal g, boolean trail) {
        double[] to = null;
        String key;
        switch (g.act()) {
            case OVERDRIVE -> {
                int t = -1;
                for (int k = 0; k < Tycoon.TIERS; k++) if (s.has("d" + k)) t = k;
                if (t < 0) return false;
                key = "overdrive";
                to = new double[]{Tycoon.dropperX(t) + 0.5, 42};
            }
            case ORDER -> {
                key = "order";
                to = new double[]{FactoryOrders.BOARD[0] + 1.2, FactoryOrders.BOARD[1]};
            }
            case TOWN, DELIVERY -> key = "town";
            // why no robbers come yet
            case RAID -> {
                if (s.owner.protect <= 0 && s.has("hall_walls")) return false;
                key = s.owner.protect > 0 ? "raid.wait" : "raid.walls";
            }
            case ROCKET -> {
                if (!ty.rocketReady(s)) return false;
                key = "rocket";
                to = Tycoon.ROCKET_PANEL;
            }
            default -> {
                return false;
            }
        }
        p.sendActionBar(Text.mm(Lang.t(p, "rf.guide." + key, Text.mmss(s.owner.protect))));
        if (trail && to != null) trail(p, s, to, GOLD);
        return true;
    }

    /** The cheapest next purchase (or the rebirth) and how long it still takes. */
    private void next(Player p, Tycoon.Profile o) {
        Tycoon.Item next = null;
        for (Tycoon.Item it : ty.items.values()) if (ty.available(o, it) && (next == null || it.price(o) < next.price(o))) next = it;
        if (next == null) return;
        String name = Lang.t(p, "rf.i." + next.id());
        double missing = next.price(o) - o.cash, inc = ty.income(o);
        if (missing <= 0) p.sendActionBar(Text.mm(Lang.t(p, "rf.guide.can", name)));
        else if (missing <= o.vault) p.sendActionBar(Text.mm(Lang.t(p, "rf.guide.invault", name)));
        else if (inc > 0 && (missing - o.vault) / inc < 3600) p.sendActionBar(Text.mm(Lang.t(p, "rf.guide.next", name, Text.mmss((int) Math.ceil((missing - o.vault) / inc)))));
    }

    private static double worth(Tycoon.Item it) {
        return switch (it.kind()) {
            case DROPPER -> 100 + it.stage();
            case UPGRADER -> 80 + it.stage();
            case BELT -> 60 + it.stage();
            case BUILD -> 40 + it.stage();
            default -> it.stage();
        };
    }

    // ---------------------------------------------------------------- the trail

    /** The way from the hall's door to a spot outside the hall: round its corners, into the garage from its open side. */
    private static List<double[]> outside(double x, double z) {
        List<double[]> l = new ArrayList<>();
        if (z < 61) {
            double side = x < 48 ? 3 : 92.5;
            l.add(new double[]{side, 62.5});
            if (z < 17 && x > 6 && x < 90) l.add(new double[]{side, 15.5});
        } else if (x > 53 && x < 60 && z > 72) l.add(new double[]{51.5, Math.min(88, Math.max(74, z))});
        l.add(new double[]{x, z});
        return l;
    }

    /** Lights on the ground from the player to a spot; round the hall's walls through its door once they stand. */
    private void trail(Player p, Tycoon.Site s, double[] to, Particle.DustOptions dust) {
        Location at = p.getLocation();
        List<double[]> way = new ArrayList<>();
        double x = at.getX() - s.ox(), z = at.getZ() - s.oz(), tx = to[0], tz = to[1];
        way.add(new double[]{x, z});
        if (s.has("hall_walls")) {
            boolean in = Tycoon.hall((int) Math.floor(x), (int) Math.floor(z)), there = Tycoon.hall((int) Math.floor(tx), (int) Math.floor(tz));
            if (!in) {
                List<double[]> l = outside(x, z);
                Collections.reverse(l);
                way.addAll(l.subList(1, l.size()));
            }
            if (in != there) {
                double door = Math.max(42, Math.min(54, (x + tx) / 2));
                way.add(new double[]{door, in ? 58.5 : 63});
                way.add(new double[]{door, in ? 63 : 58.5});
            }
            if (there) way.add(new double[]{tx, tz});
            else way.addAll(outside(tx, tz));
        } else way.add(new double[]{tx, tz});
        double skip = 1.2;
        int lights = 0;
        for (int i = 1; i < way.size(); i++) {
            double[] a = way.get(i - 1), b = way.get(i);
            double len = Math.hypot(b[0] - a[0], b[1] - a[1]);
            double d = skip;
            for (; d < len && lights < 70; d += 0.7, lights++)
                p.spawnParticle(Particle.DUST, s.ox() + a[0] + (b[0] - a[0]) * d / len, Tycoon.Y + 1.15, s.oz() + a[1] + (b[1] - a[1]) * d / len, 1, 0, 0, 0, 0, dust);
            skip = Math.max(0, d - len);
        }
    }
}
