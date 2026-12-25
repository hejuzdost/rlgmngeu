package eu.theredline.core;

import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;

/**
 * The newcomer's guide in Redline Factory: until the first dozen and a half purchases of the first run there is
 * always one next step - a trail of light on the ground to the pad you can afford, to the vault worth emptying or
 * to the cash machine with your backpack - and a line saying what it is. Only the owner sees any of it; it is
 * silent in films, in a fight and once the factory runs on its own.
 */
final class FactoryGuide {
    private static final int STEPS = 16;
    private static final Particle.DustOptions BUY = new Particle.DustOptions(Color.fromRGB(0x5CFF7A), 1.1f),
            GOLD = new Particle.DustOptions(Color.fromRGB(0xFFC83C), 1.1f);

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
        if (!guided(o) || ty.tutorial.playing(p) || ty.combat.fighting(p) || ty.siteAt(p.getLocation()) != s) return;
        if (o.carried >= 1) {
            // the backpack bar (FactoryLogistics) already says where to take it
            trail(p, s, Tycoon.ATM_PAD, GOLD);
            return;
        }
        Tycoon.Item best = null, next = null;
        for (Tycoon.Item it : ty.items.values()) {
            if (!ty.available(o, it)) continue;
            if (next == null || it.price() < next.price()) next = it;
            // of what you can afford the machines first: they bring the money for the rest
            if (it.price() <= o.cash && (best == null || worth(it) > worth(best))) best = it;
        }
        if (best != null) {
            p.sendActionBar(Text.mm(Lang.t(p, "rf.guide.buy", Lang.t(p, "rf.i." + best.id()))));
            trail(p, s, new int[]{best.px(), best.pz()}, BUY);
        } else if (next != null) {
            double missing = next.price() - o.cash;
            if (o.vault >= missing || o.vault >= next.price() * 0.6) {
                p.sendActionBar(Text.mm(Lang.t(p, "rf.guide.vault", Tycoon.money(o.vault))));
                trail(p, s, Tycoon.COLLECT_PAD, GOLD);
            } else p.sendActionBar(Text.mm(Lang.t(p, "rf.guide.wait", Lang.t(p, "rf.i." + next.id()), Tycoon.money(Math.max(1, missing - o.vault)))));
        }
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

    /** Lights on the ground from the player to a pad; round the hall's walls through its door once they stand. */
    private void trail(Player p, Tycoon.Site s, int[] pad, Particle.DustOptions dust) {
        Location at = p.getLocation();
        List<double[]> way = new ArrayList<>();
        double x = at.getX() - s.ox(), z = at.getZ() - s.oz(), tx = pad[0] + 1, tz = pad[1] + 1;
        way.add(new double[]{x, z});
        if (s.has("hall_walls") && (z < 60.5) != (tz < 60.5)) {
            double door = Math.max(42, Math.min(54, (x + tx) / 2));
            way.add(new double[]{door, z < 60.5 ? 58.5 : 63});
            way.add(new double[]{door, z < 60.5 ? 63 : 58.5});
        }
        way.add(new double[]{tx, tz});
        double skip = 1.2;
        int lights = 0;
        for (int i = 1; i < way.size(); i++) {
            double[] a = way.get(i - 1), b = way.get(i);
            double len = Math.hypot(b[0] - a[0], b[1] - a[1]);
            double d = skip;
            for (; d < len && lights < 70; d += 0.7, lights++)
                p.spawnParticle(Particle.DUST, s.ox() + a[0] + (b[0] - a[0]) * d / len, Tycoon.Y + 1.15, s.oz() + a[1] + (b[1] - a[1]) * d / len, 1, 0, 0, 0, 0, dust);
            skip = d - len;
        }
    }
}
