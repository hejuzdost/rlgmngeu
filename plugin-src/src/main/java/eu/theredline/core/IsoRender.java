package eu.theredline.core;

import org.bukkit.World;
import org.bukkit.block.Block;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.Polygon;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;

/**
 * Isometric picture of a piece of a world (for /redline iso), to check builds from an angle:
 * every visible block is drawn as a little cube with lit top, mid and dark sides.
 */
public final class IsoRender {
    private IsoRender() {}

    private static boolean air(World w, int x, int y, int z) {
        Block b = w.getBlockAt(x, y, z);
        return b.getType().isAir() || !b.getType().isOccluding();
    }

    /** {@code view} 0..3 turns the camera by 90 degrees each step. */
    public static void render(World w, int cx, int cz, int r, int y0, int y1, int view, File out) throws IOException {
        render(w, cx, cz, r, y0, y1, view, out, null);
    }

    /** Same, with a red marker drawn over block {@code mark} (x, y, z), e.g. where a player stands. */
    public static void render(World w, int cx, int cz, int r, int y0, int y1, int view, File out, int[] mark) throws IOException {
        int u = 6;
        int n = r * 2 + 1;
        int width = n * 2 * u + 4 * u, height = n * u + (y1 - y0 + 2) * u + 4 * u;
        BufferedImage img = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = img.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_OFF);
        g.setColor(new Color(0x9fc4e8));
        g.fillRect(0, 0, width, height);
        int ox = width / 2, oy = (y1 - y0 + 2) * u + 2 * u;
        // painter's order: far columns first, low blocks first
        for (int d = 0; d <= 2 * (n - 1); d++) {
            for (int a = 0; a < n; a++) {
                int b = d - a;
                if (b < 0 || b >= n) continue;
                // a, b are screen-space grid coords; turn them into world coords for the chosen view
                int wx, wz;
                switch (view & 3) {
                    case 0 -> { wx = cx - r + a; wz = cz - r + b; }
                    case 1 -> { wx = cx + r - b; wz = cz - r + a; }
                    case 2 -> { wx = cx + r - a; wz = cz + r - b; }
                    default -> { wx = cx - r + b; wz = cz + r - a; }
                }
                for (int y = y0; y <= y1; y++) {
                    Block bl = w.getBlockAt(wx, y, wz);
                    if (bl.getType().isAir() || bl.getType() == org.bukkit.Material.BARRIER || bl.getType() == org.bukkit.Material.LIGHT) continue;
                    org.bukkit.Color mc = bl.getBlockData().getMapColor();
                    if (mc.getAlpha() == 0) continue;
                    // only blocks with something open above or towards the camera
                    int[] towardA = switch (view & 3) { case 0 -> new int[]{1, 0}; case 1 -> new int[]{0, 1}; case 2 -> new int[]{-1, 0}; default -> new int[]{0, -1}; };
                    int[] towardB = switch (view & 3) { case 0 -> new int[]{0, 1}; case 1 -> new int[]{-1, 0}; case 2 -> new int[]{0, -1}; default -> new int[]{1, 0}; };
                    boolean top = air(w, wx, y + 1, wz), left = air(w, wx + towardB[0], y, wz + towardB[1]), right = air(w, wx + towardA[0], y, wz + towardA[1]);
                    if (!top && !left && !right) continue;
                    int sx = ox + (a - b) * u, sy = oy + (a + b) * u / 2 - (y - y0) * u;
                    Color base = new Color(mc.getRed(), mc.getGreen(), mc.getBlue());
                    if (top) fill(g, shade(base, 1.08), sx, sy, sx + u, sy + u / 2, sx, sy + u, sx - u, sy + u / 2);
                    if (left) fill(g, shade(base, 0.72), sx - u, sy + u / 2, sx, sy + u, sx, sy + 2 * u, sx - u, sy + u + u / 2);
                    if (right) fill(g, shade(base, 0.88), sx, sy + u, sx + u, sy + u / 2, sx + u, sy + u + u / 2, sx, sy + 2 * u);
                }
            }
        }
        if (mark != null) {
            // world -> screen grid, the inverse of the view switch above
            int a, b;
            switch (view & 3) {
                case 0 -> { a = mark[0] - cx + r; b = mark[2] - cz + r; }
                case 1 -> { a = mark[2] - cz + r; b = cx + r - mark[0]; }
                case 2 -> { a = cx + r - mark[0]; b = cz + r - mark[2]; }
                default -> { a = cz + r - mark[2]; b = mark[0] - cx + r; }
            }
            int sx = ox + (a - b) * u, sy = oy + (a + b) * u / 2 - (mark[1] - y0) * u;
            g.setColor(Color.RED);
            g.fillRect(sx - 1, sy - 5 * u, 3, 4 * u);
            fill(g, Color.RED, sx, sy - u, sx + u, sy - 2 * u, sx - u, sy - 2 * u);
            g.setColor(Color.WHITE);
            g.drawOval(sx - 2 * u, sy - u / 2, 4 * u, 2 * u);
        }
        g.dispose();
        javax.imageio.ImageIO.write(img, "png", out);
    }

    private static Color shade(Color c, double f) {
        return new Color(Math.min(255, (int) (c.getRed() * f)), Math.min(255, (int) (c.getGreen() * f)), Math.min(255, (int) (c.getBlue() * f)));
    }

    private static void fill(Graphics2D g, Color c, int... xy) {
        Polygon p = new Polygon();
        for (int i = 0; i < xy.length; i += 2) p.addPoint(xy[i], xy[i + 1]);
        g.setColor(c);
        g.fillPolygon(p);
    }
}
