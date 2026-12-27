package eu.theredline.core.spb;

import org.bukkit.Material;
import org.bukkit.block.BlockFace;
import org.bukkit.block.BlockSupport;
import org.bukkit.block.data.BlockData;
import org.bukkit.block.data.MultipleFacing;
import org.bukkit.block.data.type.Gate;
import org.bukkit.block.data.type.Stairs;
import org.bukkit.block.data.type.Wall;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Fences, panes, bars, walls and stairs look different beside other blocks. The game works that out when somebody places
 * them; a build that is written down or put up block by block needs it done here, by the same rules.
 */
final class SbJoin {
    private SbJoin() {}

    private static final BlockFace[] SIDES = {BlockFace.NORTH, BlockFace.EAST, BlockFace.SOUTH, BlockFace.WEST};

    /** The same blocks (by the cell of a build), joined to each other. */
    static Map<Integer, BlockData> all(Map<Integer, BlockData> blocks) {
        Map<Integer, BlockData> out = new HashMap<>(blocks);
        // stairs first: whether a fence holds on to them depends on their shape; then from the top, a wall looks at what is above it
        blocks.forEach((i, d) -> { if (d instanceof Stairs s) out.put(i, stairs(s, i, blocks)); });
        List<Integer> cells = new ArrayList<>(blocks.keySet());
        cells.sort(Comparator.reverseOrder());
        for (int pass = 0; pass < 2; pass++) for (int i : cells) {
            BlockData d = out.get(i);
            // (walls in the second pass: a fence above one has its arms by then)
            if (d instanceof Wall w) {
                if (pass == 1) out.put(i, wall(w, i, out));
            } else if (pass == 0 && (fence(d.getMaterial()) || bars(d.getMaterial()))) {
                MultipleFacing m = (MultipleFacing) d.clone();
                for (BlockFace f : SIDES) m.setFace(f, holds(d.getMaterial(), at(out, i, f), f));
                out.put(i, m);
            } else if (pass == 0 && d instanceof Gate g) {
                Gate n = (Gate) g.clone();
                n.setInWall(at(out, i, turn(g.getFacing(), 1)) instanceof Wall || at(out, i, turn(g.getFacing(), 3)) instanceof Wall);
                out.put(i, n);
            }
        }
        return out;
    }

    private static BlockData at(Map<Integer, BlockData> m, int i, BlockFace f) {
        int s = SbBuilds.SIZE, x = i % s + f.getModX(), y = i / (s * s) + f.getModY(), z = i / s % s + f.getModZ();
        return x < 0 || y < 0 || z < 0 || x >= s || y >= s || z >= s ? null : m.get(SbBuilds.Build.index(x, y, z));
    }

    private static BlockFace turn(BlockFace f, int quarters) {
        for (int i = 0; i < 4; i++) if (SIDES[i] == f) return SIDES[(i + quarters) % 4];
        return f;
    }

    private static boolean fence(Material m) {
        return m.name().endsWith("_FENCE");
    }

    private static boolean bars(Material m) {
        return m.name().endsWith("GLASS_PANE") || m.name().endsWith("_BARS");
    }

    /** Whether this fence, pane or wall holds on to its neighbour on side f. */
    private static boolean holds(Material me, BlockData n, BlockFace f) {
        if (n == null) return false;
        Material m = n.getMaterial();
        boolean paneOrWall = !fence(me);
        if (paneOrWall && (bars(m) || n instanceof Wall)) return true;
        if (!paneOrWall && fence(m)) return (me == Material.NETHER_BRICK_FENCE) == (m == Material.NETHER_BRICK_FENCE);
        // a gate lets go of nothing at its two ends, except a pane
        if (n instanceof Gate g) return !bars(me) && g.getFacing() != f && g.getFacing() != f.getOppositeFace();
        String s = m.name();
        if (s.endsWith("_LEAVES") || s.endsWith("SHULKER_BOX") || m == Material.BARRIER || m == Material.PUMPKIN || m == Material.CARVED_PUMPKIN || m == Material.JACK_O_LANTERN || m == Material.MELON) return false;
        return n.isFaceSturdy(f.getOppositeFace(), BlockSupport.FULL);
    }

    private static BlockData wall(Wall old, int i, Map<Integer, BlockData> m) {
        Wall w = (Wall) old.clone();
        BlockData above = at(m, i, BlockFace.UP);
        boolean lid = above != null && above.isFaceSturdy(BlockFace.DOWN, BlockSupport.FULL);
        boolean[] on = new boolean[4], tall = new boolean[4];
        for (int k = 0; k < 4; k++) {
            BlockFace f = SIDES[k];
            on[k] = holds(w.getMaterial(), at(m, i, f), f);
            tall[k] = on[k] && (lid || above instanceof Wall a && a.getHeight(f) != Wall.Height.NONE || above instanceof MultipleFacing a && (fence(above.getMaterial()) || bars(above.getMaterial())) && a.hasFace(f)
                    || above instanceof Gate a && !a.isOpen() && across(a.getFacing(), f));
            w.setHeight(f, !on[k] ? Wall.Height.NONE : tall[k] ? Wall.Height.TALL : Wall.Height.LOW);
        }
        // the post in the middle: at an end, a corner or a crossing of three, and under what stands on it
        boolean straight = on[0] == on[2] && on[1] == on[3] && (on[0] || on[1]);
        w.setUp(above instanceof Wall a && a.isUp() || !straight || !(tall[0] && tall[2] || tall[1] && tall[3]) && above != null
                && (above.getMaterial().name().endsWith("TORCH") || above.isFaceSturdy(BlockFace.DOWN, BlockSupport.CENTER)));
        return w;
    }

    private static BlockData stairs(Stairs old, int i, Map<Integer, BlockData> m) {
        BlockFace f = old.getFacing();
        Stairs s = (Stairs) old.clone();
        s.setShape(Stairs.Shape.STRAIGHT);
        if (at(m, i, f) instanceof Stairs b && b.getHalf() == s.getHalf() && across(b.getFacing(), f) && free(s, at(m, i, b.getFacing().getOppositeFace())))
            s.setShape(b.getFacing() == turn(f, 3) ? Stairs.Shape.OUTER_LEFT : Stairs.Shape.OUTER_RIGHT);
        else if (at(m, i, f.getOppositeFace()) instanceof Stairs b && b.getHalf() == s.getHalf() && across(b.getFacing(), f) && free(s, at(m, i, b.getFacing())))
            s.setShape(b.getFacing() == turn(f, 3) ? Stairs.Shape.INNER_LEFT : Stairs.Shape.INNER_RIGHT);
        return s;
    }

    private static boolean across(BlockFace a, BlockFace b) {
        return a != b && a != b.getOppositeFace();
    }

    /** No stair of the same row on that side, which would keep this one straight. */
    private static boolean free(Stairs s, BlockData n) {
        return !(n instanceof Stairs o) || o.getFacing() != s.getFacing() || o.getHalf() != s.getHalf();
    }
}
