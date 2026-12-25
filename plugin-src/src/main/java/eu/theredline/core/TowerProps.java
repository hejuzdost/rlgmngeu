package eu.theredline.core;

import eu.theredline.core.TowerBuild.Layout;
import eu.theredline.core.TowerBuild.Plan;
import eu.theredline.core.TowerBuild.Theme;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.inventory.ItemStack;
import org.bukkit.util.Transformation;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * What stands, hangs and floats about in the tower's rooms: the models of {@link TowerModels} as item displays, some of
 * them moving (gears turn, books bob, moons circle), and the chests with lids that really open.
 * <p>
 * {@link #dress} decides where: the nooks the hidden chests don't use, a sign of the phase over the gate, and what is in
 * the air of each phase. Things on the floor stand on an invisible block, so nobody walks through them, and nothing is
 * put where it would close a way.
 */
final class TowerProps {
    private TowerProps() {}

    enum Motion { STILL, SPIN, ROLL, TUMBLE, ORBIT }

    /**
     * One model in a room. x, y, z is the middle of the model (local coordinates), yaw where its front looks, a and b
     * the motion's numbers: SPIN degrees a tick and how far it bobs, ROLL degrees a tick, TUMBLE both turns, ORBIT the
     * radius and degrees a tick.
     */
    record Prop(String model, double x, double y, double z, float yaw, float scale, Motion motion, double a, double b) {
        static Prop still(String model, double x, double y, double z, float yaw, float scale) {
            return new Prop(model, x, y, z, yaw, scale, Motion.STILL, 0, 0);
        }

        /** Standing on the floor at y (the model's base is half a block under its middle). */
        static Prop floor(String model, double x, double y, double z, float yaw, float scale) {
            return still(model, x, y + 0.5 * scale, z, yaw, scale);
        }

        static Prop spin(String model, double x, double y, double z, float scale, double speed, double bob) {
            return new Prop(model, x, y, z, 0, scale, Motion.SPIN, speed, bob);
        }
    }

    // ================================================================ showing them

    static ItemStack stack(String model) {
        ItemStack it = new ItemStack(Material.PAPER);
        var meta = it.getItemMeta();
        meta.setItemModel(new NamespacedKey("rlgmng", model));
        it.setItemMeta(meta);
        return it;
    }

    /** A model in the world, its middle at {@code at}, its front looking where {@code yaw} says. */
    static ItemDisplay show(World w, Location at, String model, float yaw, float scale, String tag) {
        Location l = at.clone();
        l.setYaw(0);
        l.setPitch(0);
        return w.spawn(l, ItemDisplay.class, d -> {
            // (the game draws an item display's model from behind)
            d.setRotation(yaw + 180f, 0f);
            d.setItemStack(stack(model));
            d.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.NONE);
            d.setTransformation(new Transformation(new Vector3f(), new Quaternionf(), new Vector3f(scale, scale, scale), new Quaternionf()));
            d.setPersistent(false);
            d.addScoreboardTag(tag);
        });
    }

    /** Moves a display to a new pose within so many ticks. */
    static void pose(ItemDisplay d, Vector3f at, Quaternionf turn, Vector3f scale, int ticks) {
        d.setInterpolationDelay(0);
        d.setInterpolationDuration(ticks);
        d.setTransformation(new Transformation(at, turn, scale, new Quaternionf()));
    }

    /** All the models of one room. */
    static final class View {
        private record One(Prop p, ItemDisplay d) {}

        private static final int STEP = 10;
        private final List<One> all = new ArrayList<>();
        private final String tag;

        View(String tag) {
            this.tag = tag;
        }

        ItemDisplay add(World w, Location origin, Prop p) {
            ItemDisplay d = show(w, origin.clone().add(p.x, p.y, p.z), p.model, p.yaw, p.scale, tag);
            if (p.motion != Motion.STILL) move(p, d, 0);
            all.add(new One(p, d));
            return d;
        }

        void tick(long t) {
            for (int i = 0; i < all.size(); i++) {
                One o = all.get(i);
                if (o.p.motion == Motion.STILL || (t + i) % STEP != 0 || !o.d.isValid()) continue;
                move(o.p, o.d, t);
            }
        }

        private static void move(Prop p, ItemDisplay d, long t) {
            Vector3f at = new Vector3f(), scale = new Vector3f(p.scale, p.scale, p.scale);
            Quaternionf q = new Quaternionf();
            switch (p.motion) {
                case SPIN -> {
                    q.rotateY((float) Math.toRadians(p.a * t % 360));
                    at.y = (float) (p.b * Math.sin(t / 22.0 + p.x));
                }
                case ROLL -> q.rotateZ((float) Math.toRadians(p.a * t % 360));
                case TUMBLE -> q.rotateY((float) Math.toRadians(p.a * t % 360)).rotateX((float) Math.toRadians(p.b * t % 360));
                case ORBIT -> {
                    double w = Math.toRadians(p.b * t % 360) + p.yaw;
                    at.set((float) (p.a * Math.cos(w)), (float) (0.4 * Math.sin(w * 2)), (float) (p.a * Math.sin(w)));
                }
                default -> {
                }
            }
            pose(d, at, q, scale, STEP);
        }

        /** Forgets the displays (somebody else took them out of the world). */
        void clear() {
            all.clear();
        }

        void remove() {
            for (One o : all) if (o.d.isValid()) o.d.remove();
            all.clear();
        }
    }

    // ================================================================ a chest with a lid

    static final class ChestView {
        private final ItemDisplay body, lid;
        private final TowerModels.Chest kind;
        private final float scale;
        private boolean open;

        /** {@code at}: the middle of the block it stands in, at the floor. */
        ChestView(World w, Location at, TowerModels.Chest kind, float yaw, float scale, String tag) {
            this.kind = kind;
            this.scale = scale;
            Location mid = at.clone().add(0, 0.5 * scale, 0);
            body = show(w, mid, kind.id(), yaw, scale, tag);
            lid = show(w, mid, kind.id() + "_lid", yaw, scale, tag);
            swing(0, 0);
        }

        /** The hinge is at the back edge of the box (the models are drawn from behind, so back is +z here). */
        private void swing(float degrees, int ticks) {
            pose(lid, new Vector3f(0, 0.8f / 16 * scale, 5.5f / 16 * scale), new Quaternionf().rotateX((float) Math.toRadians(degrees)), new Vector3f(scale, scale, scale), ticks);
        }

        void open() {
            if (open || !lid.isValid()) return;
            open = true;
            swing(100, 9);
        }

        /** What was in it is gone. */
        void empty() {
            if (body.isValid()) body.setItemStack(stack(kind.id() + "_empty"));
        }

        void close() {
            if (!open || !lid.isValid()) return;
            open = false;
            swing(0, 7);
        }

        boolean isOpen() {
            return open;
        }

        void remove() {
            for (Entity e : new Entity[]{body, lid}) if (e.isValid()) e.remove();
        }
    }

    // ================================================================ dressing a room

    /** The sign of a phase, for over its gates and its quiet rooms. */
    static String emblem(Theme t) {
        return switch (t) {
            case RUINS -> "tw_swords";
            case CRYPT -> "tw_bones";
            case FORGE -> "tw_gear";
            case ASTRAL -> "tw_globe";
            case CROWN -> "tw_crown";
        };
    }

    /** The two things standing about in a phase. */
    private static String[] things(Theme t) {
        return switch (t) {
            case RUINS -> new String[]{"tw_rack", "tw_dummy"};
            case CRYPT -> new String[]{"tw_urn", "tw_bones"};
            case FORGE -> new String[]{"tw_crucible", "tw_rack"};
            case ASTRAL -> new String[]{"tw_globe", "tw_urn"};
            case CROWN -> new String[]{"tw_candelabra", "tw_rack"};
        };
    }

    static void dress(Plan pl) {
        gateSign(pl);
        if (pl.layout != Layout.GAUNTLET && pl.layout != Layout.PARKOUR) floor(pl);
        air(pl);
    }

    private static void gateSign(Plan pl) {
        if (!clear(pl, 18, 10, 1, 22, 13, 2)) return;
        double x = TowerBuild.MID + 0.5, y = 11.6;
        pl.props.add(switch (pl.theme) {
            case RUINS -> Prop.still("tw_swords", x, y, 1.7, 0, 2.8f);
            case FORGE -> new Prop("tw_gear", x, y, 1.6, 0, 2.8f, Motion.ROLL, 1, 0);
            default -> Prop.spin(emblem(pl.theme), x, y, 2.3, 2.6f, 1.2, 0.12);
        });
    }

    /** Most things standing on the floor of one room. */
    private static final int MOST = 12;
    private static final int[][] ROUND = {{-1, -1}, {0, -1}, {1, -1}, {1, 0}, {1, 1}, {0, 1}, {-1, 1}, {-1, 0}};

    /** The nooks the hidden chests left free: the phase's things, the same on both sides, never in anybody's way. */
    private static void floor(Plan pl) {
        String[] kinds = things(pl.theme);
        Set<Long> reach = TowerBuild.walkable(pl);
        java.util.Map<Integer, Integer> order = new java.util.HashMap<>();
        List<int[]> put = new ArrayList<>();
        for (int[] n : pl.nooks) {
            int x = n[0], z = n[1];
            if (put.size() >= MOST) break;
            boolean taken = false;
            for (int[] s : pl.stashes) if (Math.abs(s[0] - x) + Math.abs(s[2] - z) < 3) taken = true;
            for (int[] o : put) if (Math.abs(o[0] - x) + Math.abs(o[1] - z) < 4) taken = true;
            if (taken || !pl.solid(x, 0, z) || !clear(pl, x, 1, z, x, 2, z) || parts(reach, x, z)) continue;
            // the same thing in the mirrored places, the two kinds in turns
            int fold = Math.min(x, TowerBuild.SIZE - 1 - x) * 100 + Math.min(z, TowerBuild.SIZE - 1 - z);
            int next = order.size(), k = order.computeIfAbsent(fold, q -> next);
            pl.set(x, 1, z, TowerBuild.bd("barrier"));
            reach.remove(TowerBuild.key(x, 1, z));
            put.add(new int[]{x, z});
            pl.props.add(Prop.floor(kinds[k % 2], x + 0.5, 1, z + 0.5, n[2] * 90f, 1.05f));
        }
    }

    /** Something here would part the ground round it in two (or stand off the walkable ground). */
    private static boolean parts(Set<Long> reach, int x, int z) {
        int pieces = 0;
        boolean was = reach.contains(TowerBuild.key(x + ROUND[7][0], 1, z + ROUND[7][1])), any = was;
        for (int[] d : ROUND) {
            boolean is = reach.contains(TowerBuild.key(x + d[0], 1, z + d[1]));
            if (is && !was) pieces++;
            any |= is;
            was = is;
        }
        return !any || pieces > 1;
    }

    /** What moves above the heads. */
    private static void air(Plan pl) {
        int m = TowerBuild.MID, far = TowerBuild.SIZE - 1;
        switch (pl.theme) {
            case FORGE -> {
                // pairs of wheels on both long walls, each turning the other
                for (int z : new int[]{17, 29}) for (int side = 0; side < 2; side++) {
                    int wall = side == 0 ? 1 : far - 1;
                    if (!clear(pl, wall, 10, z - 1, wall, 12, z + 1)) continue;
                    double x = side == 0 ? 1.45 : far - 0.45;
                    float yaw = side == 0 ? -90 : 90;
                    int way = side == 0 ? 1 : -1;
                    pl.props.add(new Prop("tw_gear", x, 11, z + 0.5, yaw, 2.2f, Motion.ROLL, 1.5 * way, 0));
                    if (clear(pl, wall, 12, z + 2, wall, 13, z + 2)) pl.props.add(new Prop("tw_gear", x, 12.6, z + 2.4, yaw, 1.2f, Motion.ROLL, -2.75 * way, 0));
                }
            }
            case ASTRAL -> {
                // an armillary sphere over the middle, moons round it; books in the library
                if (pl.layout == Layout.LIBRARY) {
                    for (int[] c : new int[][]{{14, 5, 17}, {17, 6, 13}, {12, 4, 12}}) for (int q = 0; q < 4; q++) {
                        int x = q % 2 == 0 ? c[0] : far - c[0], z = q < 2 ? c[2] : far - c[2];
                        if (clear(pl, x, c[1] - 1, z, x, c[1] + 1, z)) pl.props.add(Prop.spin("tw_book", x + 0.5, c[1] + 0.5, z + 0.5, 1f, q % 2 == 0 ? 1.4 : -1.4, 0.25));
                    }
                } else if (clear(pl, m - 3, 8, m - 3, m + 3, 13, m + 3)) {
                    pl.props.add(Prop.spin("tw_orb", m + 0.5, 11, m + 0.5, 2.6f, 1, 0));
                    pl.props.add(new Prop("tw_ring", m + 0.5, 11, m + 0.5, 0, 3.2f, Motion.TUMBLE, 1.5, 0.8));
                    pl.props.add(new Prop("tw_ring", m + 0.5, 11, m + 0.5, 0, 4f, Motion.TUMBLE, -1, 1.4));
                    pl.props.add(new Prop("tw_ring", m + 0.5, 11, m + 0.5, 0, 4.8f, Motion.TUMBLE, 0.7, -1));
                }
                if (clear(pl, m - 6, 8, m - 6, m + 6, 8, m + 6)) for (int i = 0; i < 2; i++)
                    pl.props.add(new Prop("tw_moon", m + 0.5, 8.6, m + 0.5, (float) (Math.PI * i), 1.6f, Motion.ORBIT, 5, 1.1));
            }
            case CRYPT -> {
                // lost souls wandering in small circles
                for (int[] c : new int[][]{{13, 12}, {13, 28}, {27, 12}, {27, 28}})
                    if (clear(pl, c[0] - 2, 5, c[1] - 2, c[0] + 2, 7, c[1] + 2)) pl.props.add(new Prop("tw_wisp", c[0] + 0.5, 6, c[1] + 0.5, c[0], 0.9f, Motion.ORBIT, 1.8, 1.7));
            }
            case CROWN -> {
                // candles in the air on both sides of the way
                for (int z : new int[]{11, 17, 23, 29}) for (int x : new int[]{17, far - 17})
                    if (clear(pl, x, 5, z, x, 8, z)) pl.props.add(Prop.spin("tw_candle", x + 0.5, 6.6 + z % 4 * 0.2, z + 0.5, 1.1f, 0.6, 0.2));
            }
            default -> {
                // the citadel: its old banners, embers of dust are enough; a lone sword hangs over the middle
                if (clear(pl, m - 1, 8, m - 1, m + 1, 12, m + 1) && (pl.layout == Layout.CRYSTALS || pl.layout == Layout.SHRINE)) pl.props.add(Prop.spin("tw_swords", m + 0.5, 9.8, m + 0.5, 1.6f, 0.8, 0.15));
            }
        }
    }

    private static boolean clear(Plan pl, int x1, int y1, int z1, int x2, int y2, int z2) {
        for (int x = x1; x <= x2; x++) for (int y = y1; y <= y2; y++) for (int z = z1; z <= z2; z++) {
            var d = pl.get(x, y, z);
            if (d != null && !d.getMaterial().isAir() && d.getMaterial() != Material.LIGHT) return false;
        }
        return true;
    }
}
