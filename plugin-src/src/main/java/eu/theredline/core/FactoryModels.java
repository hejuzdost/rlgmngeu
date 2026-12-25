package eu.theredline.core;

import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;

import static eu.theredline.core.FactoryArt.BLACK;
import static eu.theredline.core.FactoryArt.CYAN;
import static eu.theredline.core.FactoryArt.GOLD;
import static eu.theredline.core.FactoryArt.GREEN;
import static eu.theredline.core.FactoryArt.PLOT_RGB;
import static eu.theredline.core.FactoryArt.RED;
import static eu.theredline.core.FactoryArt.TIER;
import static eu.theredline.core.FactoryArt.UPG;
import static eu.theredline.core.FactoryArt.YELLOW;
import static eu.theredline.core.FactoryArt.mix;
import static eu.theredline.core.FactoryArt.outline;
import static eu.theredline.core.FactoryArt.px;
import static eu.theredline.core.FactoryArt.rect;
import static eu.theredline.core.FactoryArt.scale;
import static eu.theredline.core.FactoryArt.text;
import static eu.theredline.core.FactoryArt.textWidth;

/**
 * Redline Factory's 3D models. A model is put together from boxes of a material; every face is then painted on its own
 * (two pixels to a unit: light from above, bright and dark edges, the material's grain, signs and screens on top) and all
 * the faces of one model are packed into its own picture (textures/block/factory/m_<id>). Animated faces (screens, energy,
 * beacons) use the painted strips of {@link FactoryArt#textures()}. A model's front looks south (+z).
 */
public final class FactoryModels {

    private FactoryModels() {}

    /** Pixels to one model unit. */
    private static final int D = 2;

    private enum Kind { PAINT, METAL, PLASTIC, RUBBER, GLASS, GLOW, HAZARD, WOOD, CLOTH, RUST, GRILLE, GRIP, COIL, STONE, PAPER }

    private record Mat(Kind kind, int rgb) {}

    /** Paints on a finished face (w x h pixels). */
    private interface Paint {
        void on(BufferedImage im, int w, int h);
    }

    private static Mat paint(int rgb) {
        return new Mat(Kind.PAINT, rgb);
    }

    private static Mat metal(int rgb) {
        return new Mat(Kind.METAL, rgb);
    }

    private static Mat glow(int rgb) {
        return new Mat(Kind.GLOW, rgb);
    }

    private static final Mat STEEL = metal(0x9AA1AA), LIGHT = metal(0xC6CBD2), DARK = metal(0x3B3F48), IRON = metal(0x6A717B), CHROME = metal(0xE2E6EC),
            BRASS = metal(GOLD), COPPER = metal(0xC8743A), BLACKP = new Mat(Kind.PLASTIC, 0x22242A), GREYP = new Mat(Kind.PLASTIC, 0x4A4F58),
            REDP = paint(RED), WHITEP = paint(0xEEF0F3), YELLOWP = paint(YELLOW), TIRE = new Mat(Kind.RUBBER, 0x1E1F23), GLASS = new Mat(Kind.GLASS, 0x3E6E92),
            LENS = new Mat(Kind.GLASS, 0x14202C), HAZ = new Mat(Kind.HAZARD, YELLOW), WOOD = new Mat(Kind.WOOD, 0xA8743E), GRILLE = new Mat(Kind.GRILLE, 0x2A2D33),
            GRIP = new Mat(Kind.GRIP, 0x2B2E35), COIL = new Mat(Kind.COIL, 0xD9803E), RUST = new Mat(Kind.RUST, 0x9A5A32), HEADLIGHT = glow(0xFFEFB8), TAIL = glow(0xFF3030),
            LEDR = glow(0xFF3B3B), LEDG = glow(0x3BE36A), LEDC = glow(CYAN);

    /** One box, with what its faces carry. */
    private static final class Part {
        final double[] a, b;
        final Mat mat;
        final Map<String, Paint> paints = new LinkedHashMap<>();
        final Map<String, String> tex = new LinkedHashMap<>();
        char axis;
        double angle;
        double[] origin;
        /** A piece of a cylinder: no edges drawn on it. */
        boolean round;
        boolean lit;

        Part(double[] a, double[] b, Mat mat) {
            this.a = a;
            this.b = b;
            this.mat = mat;
            this.lit = mat.kind == Kind.GLOW;
        }

        Part rot(char axis, double angle, double x, double y, double z) {
            this.axis = axis;
            this.angle = angle;
            this.origin = new double[]{x, y, z};
            return this;
        }

        Part paint(String faces, Paint p) {
            for (String f : faces.split(" ")) paints.put(f, p);
            return this;
        }

        /** Faces from a painted (animated) texture of FactoryArt, whole. */
        Part tex(String faces, String name) {
            for (String f : faces.split(" ")) tex.put(f, name);
            return this;
        }

        Part lit() {
            lit = true;
            return this;
        }
    }

    private static final String[] SIDES = {"north", "south", "east", "west", "up", "down"};
    private static final String ALL = "north south east west up down", AROUND = "north south east west";

    /** A finished model: its json and its picture. */
    record Baked(String json, BufferedImage texture) {}

    private static final class Model {
        final List<Part> parts = new ArrayList<>();
        /** Guns: where the hand holds it (x, y); null = not held. */
        double[] grip;

        Part b(double x1, double y1, double z1, double x2, double y2, double z2, Mat m) {
            Part p = new Part(new double[]{x1, y1, z1}, new double[]{x2, y2, z2}, m);
            parts.add(p);
            return p;
        }

        /** The box and its mirror image on the other side (x to 16 - x). */
        void two(double x1, double y1, double z1, double x2, double y2, double z2, Mat m) {
            b(x1, y1, z1, x2, y2, z2, m);
            b(16 - x2, y1, z1, 16 - x1, y2, z2, m);
        }

        void four(double x1, double y1, double z1, double x2, double y2, double z2, Mat m) {
            two(x1, y1, z1, x2, y2, z2, m);
            two(x1, y1, 16 - z2, x2, y2, 16 - z1, m);
        }

        /** An eight-sided cylinder along an axis: four boxes, two of them turned by 45 degrees. (u, v) = its middle in the other two axes. */
        void cyl(char axis, double u, double v, double from, double to, double r, Mat m) {
            double s = r * 0.3827, c = r * 0.9239;
            for (int i = 0; i < 4; i++) {
                double du = i % 2 == 0 ? s : c, dv = i % 2 == 0 ? c : s, e = i * Math.min(0.025, (to - from) * 0.06);
                Part p = switch (axis) {
                    case 'y' -> b(u - du, from + e, v - dv, u + du, to - e, v + dv, m);
                    case 'x' -> b(from + e, u - du, v - dv, to - e, u + du, v + dv, m);
                    default -> b(u - du, v - dv, from + e, u + du, v + dv, to - e, m);
                };
                p.round = true;
                if (i > 1) {
                    if (axis == 'y') p.rot('y', 45, u, from, v);
                    else if (axis == 'x') p.rot('x', 45, from, u, v);
                    else p.rot('z', 45, u, v, from);
                }
            }
        }

        // ------------------------------------------------------------ painting and packing

        Baked bake(String id) {
            // paint every visible face
            List<Object[]> faces = new ArrayList<>();
            Map<String, int[]> placed = new LinkedHashMap<>();
            Map<String, BufferedImage> pics = new LinkedHashMap<>();
            for (Part p : parts) for (String f : SIDES) {
                if (p.tex.containsKey(f)) {
                    faces.add(new Object[]{p, f, null});
                    continue;
                }
                if (hidden(p, f)) continue;
                BufferedImage im = face(p, f);
                String key = im.getWidth() + "x" + im.getHeight() + ":" + Arrays.hashCode(im.getRGB(0, 0, im.getWidth(), im.getHeight(), null, 0, im.getWidth()));
                pics.putIfAbsent(key, im);
                faces.add(new Object[]{p, f, key});
            }
            // shelves: the tallest first, one pixel of the face's own edge around each
            List<String> order = new ArrayList<>(pics.keySet());
            order.sort((x, y) -> pics.get(y).getHeight() - pics.get(x).getHeight());
            int width = 32, height = 32;
            while (!pack(order, pics, placed, width, height)) {
                if (width == height) width *= 2;
                else height *= 2;
            }
            BufferedImage atlas = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
            int fill = 0xFF000000 | parts.get(0).mat.rgb;
            for (int x = 0; x < width; x++) for (int y = 0; y < height; y++) atlas.setRGB(x, y, fill);
            for (String k : order) {
                BufferedImage im = pics.get(k);
                int[] at = placed.get(k);
                for (int x = -1; x <= im.getWidth(); x++) for (int y = -1; y <= im.getHeight(); y++)
                    atlas.setRGB(at[0] + x, at[1] + y, im.getRGB(Math.max(0, Math.min(im.getWidth() - 1, x)), Math.max(0, Math.min(im.getHeight() - 1, y))));
            }
            // the json
            Map<String, String> keys = new LinkedHashMap<>();
            keys.put("m_" + id, "a");
            for (Part p : parts) for (String t : p.tex.values()) keys.putIfAbsent(t, "t" + keys.size());
            StringBuilder sb = new StringBuilder("{\"textures\":{");
            keys.forEach((tex, k) -> sb.append('"').append(k).append("\":\"rlgmng:block/factory/").append(tex).append("\","));
            sb.append("\"particle\":\"rlgmng:block/factory/m_").append(id).append("\"},\"elements\":[");
            boolean first = true;
            for (Part p : parts) {
                StringBuilder fs = new StringBuilder();
                for (Object[] o : faces) {
                    if (o[0] != p) continue;
                    if (!fs.isEmpty()) fs.append(',');
                    fs.append('"').append(o[1]).append("\":{\"uv\":");
                    if (o[2] == null) fs.append("[0,0,16,16],\"texture\":\"#").append(keys.get(p.tex.get((String) o[1]))).append("\"}");
                    else {
                        int[] at = placed.get((String) o[2]);
                        BufferedImage im = pics.get((String) o[2]);
                        double kx = 16.0 / width, ky = 16.0 / height;
                        fs.append(vec(at[0] * kx, at[1] * ky, (at[0] + im.getWidth()) * kx, (at[1] + im.getHeight()) * ky)).append(",\"texture\":\"#a\"}");
                    }
                }
                if (fs.isEmpty()) continue;
                if (!first) sb.append(',');
                first = false;
                sb.append("{\"from\":").append(vec(p.a)).append(",\"to\":").append(vec(p.b)).append(',');
                if (p.origin != null) sb.append("\"rotation\":{\"origin\":").append(vec(p.origin)).append(",\"axis\":\"").append(p.axis).append("\",\"angle\":").append(num(p.angle)).append("},");
                if (p.lit) sb.append("\"light_emission\":15,\"shade\":false,");
                sb.append("\"faces\":{").append(fs).append("}}");
            }
            sb.append("],\"display\":").append(display()).append('}');
            return new Baked(sb.toString(), atlas);
        }

        private boolean pack(List<String> order, Map<String, BufferedImage> pics, Map<String, int[]> placed, int width, int height) {
            int x = 0, y = 0, shelf = 0;
            for (String k : order) {
                int w = pics.get(k).getWidth() + 2, h = pics.get(k).getHeight() + 2;
                if (w > width) return false;
                if (x + w > width) {
                    y += shelf;
                    x = 0;
                    shelf = 0;
                }
                if (y + h > height) return false;
                placed.put(k, new int[]{x + 1, y + 1});
                x += w;
                shelf = Math.max(shelf, h);
            }
            return true;
        }

        /** A face that lies wholly inside or against another straight box. */
        private boolean hidden(Part p, String f) {
            if (p.origin != null || p.mat.kind == Kind.GLOW) return false;
            int ax = f.equals("east") || f.equals("west") ? 0 : f.equals("up") || f.equals("down") ? 1 : 2;
            boolean plus = f.equals("east") || f.equals("up") || f.equals("south");
            double at = plus ? p.b[ax] : p.a[ax];
            for (Part q : parts) {
                if (q == p || q.origin != null) continue;
                boolean in = plus ? q.a[ax] <= at + 1e-6 && q.b[ax] > at + 1e-6 : q.b[ax] >= at - 1e-6 && q.a[ax] < at - 1e-6;
                for (int k = 0; k < 3 && in; k++) if (k != ax) in = q.a[k] <= p.a[k] + 1e-6 && q.b[k] >= p.b[k] - 1e-6;
                if (in) return true;
            }
            return false;
        }

        /** How it is shown in a menu slot, dropped and in the hand (standing in the world it is always shown as it is). */
        private String display() {
            double[] lo = {1e9, 1e9, 1e9}, hi = {-1e9, -1e9, -1e9};
            for (Part p : parts) for (int k = 0; k < 3; k++) {
                lo[k] = Math.min(lo[k], p.a[k]);
                hi[k] = Math.max(hi[k], p.b[k]);
            }
            double w = hi[0] - lo[0], h = hi[1] - lo[1], d = hi[2] - lo[2], most = Math.max(w, Math.max(h, d));
            double[] c = {(lo[0] + hi[0]) / 2, (lo[1] + hi[1]) / 2, (lo[2] + hi[2]) / 2};
            List<String> l = new ArrayList<>();
            if (grip != null) {
                l.add(centred("gui", c, 10, -18, 38, Math.min(1.1, 15.5 / (0.79 * w + 0.4 * h))));
                // the barrel (+x) forward and the grip down, whether the arm hangs or the eyes look along it
                for (String side : new String[]{"right", "left"}) {
                    l.add(held("thirdperson_" + side + "hand", new double[]{0, 90, 72}, 0.85, new double[]{0, -2, 1}, side.equals("left")));
                    l.add(held("firstperson_" + side + "hand", new double[]{0, 90, 0}, 0.72, new double[]{1.2, -1.6, -0.6}, side.equals("left")));
                }
                l.add(centred("ground", c, 0, 0, 0, Math.min(0.6, 11 / most)));
            } else {
                double yaw = Math.toRadians(35), pitch = Math.toRadians(25);
                double across = w * Math.cos(yaw) + d * Math.sin(yaw), tall = h * Math.cos(pitch) + (w * Math.sin(yaw) + d * Math.cos(yaw)) * Math.sin(pitch);
                l.add(centred("gui", c, 25, -35, 0, Math.min(1.6, 15.2 / Math.max(across, tall))));
                l.add(centred("ground", c, 0, 0, 0, Math.min(0.6, 8 / most)));
                for (String side : new String[]{"right", "left"}) {
                    l.add(pose("thirdperson_" + side + "hand", new double[]{0, 0, 0}, new double[]{0, 3, 1}, Math.min(0.5, 7 / most)));
                    l.add(pose("firstperson_" + side + "hand", new double[]{0, 20, 0}, new double[]{1, 3, 0}, Math.min(0.5, 7 / most)));
                }
            }
            return "{" + String.join(",", l) + "}";
        }

        /** The grip lies at the point {@code hand}. The game mirrors the left hand itself (it turns y and z the other way), so its numbers go in negated. */
        private String held(String name, double[] rot, double scale, double[] hand, boolean left) {
            double[] g = turn(new double[]{(grip[0] - 8) * scale, (grip[1] - 8) * scale, 0}, rot);
            double[] r = left ? new double[]{rot[0], -rot[1], -rot[2]} : rot;
            return pose(name, r, new double[]{hand[0] - g[0], hand[1] - g[1], hand[2] - g[2]}, scale);
        }
    }

    private static double[] turn(double[] v, double[] rot) {
        double x = v[0], y = v[1], z = v[2], a = Math.toRadians(rot[2]), t = x * Math.cos(a) - y * Math.sin(a);
        y = x * Math.sin(a) + y * Math.cos(a);
        x = t;
        a = Math.toRadians(rot[1]);
        t = x * Math.cos(a) + z * Math.sin(a);
        z = -x * Math.sin(a) + z * Math.cos(a);
        x = t;
        a = Math.toRadians(rot[0]);
        t = y * Math.cos(a) - z * Math.sin(a);
        z = y * Math.sin(a) + z * Math.cos(a);
        return new double[]{x, t, z};
    }

    private static String centred(String name, double[] c, double rx, double ry, double rz, double scale) {
        double[] rot = {rx, ry, rz}, m = turn(new double[]{(c[0] - 8) * scale, (c[1] - 8) * scale, (c[2] - 8) * scale}, rot);
        return pose(name, rot, new double[]{-m[0], -m[1], -m[2]}, scale);
    }

    private static String pose(String name, double[] rot, double[] move, double scale) {
        return "\"" + name + "\":{\"rotation\":" + vec(rot) + ",\"translation\":" + vec(move) + ",\"scale\":" + vec(scale, scale, scale) + "}";
    }

    private static String num(double d) {
        double v = Math.round(d * 10000) / 10000.0;
        return v == Math.rint(v) ? String.valueOf((long) v) : String.format(Locale.ROOT, "%.4f", v).replaceAll("0+$", "");
    }

    private static String vec(double... v) {
        StringBuilder sb = new StringBuilder("[");
        for (int i = 0; i < v.length; i++) sb.append(i > 0 ? "," : "").append(num(v[i]));
        return sb.append(']').toString();
    }

    /** One face painted: the material's grain, light from above, the edges, then what is written on it. */
    private static BufferedImage face(Part p, String f) {
        double dx = p.b[0] - p.a[0], dy = p.b[1] - p.a[1], dz = p.b[2] - p.a[2];
        boolean cap = f.equals("up") || f.equals("down");
        int w = Math.max(1, (int) Math.round((f.equals("east") || f.equals("west") ? dz : dx) * D)), h = Math.max(1, (int) Math.round((cap ? dz : dy) * D));
        BufferedImage im = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        int seed = p.mat.rgb * 31 + w * 131 + h * 17 + p.mat.kind.ordinal();
        Random r = new Random(seed);
        int s = Math.floorMod(seed, 97);
        boolean edges = !p.round && Math.min(w, h) >= 3;
        for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) {
            double v = h < 2 ? 0.3 : y / (double) (h - 1), u = w < 2 ? 0.3 : x / (double) (w - 1);
            if (cap) v = 0.3;
            int c = p.mat.rgb;
            double g;
            double light = 1.24, dark = 0.7;
            switch (p.mat.kind) {
                case PAINT -> g = 1.08 - 0.2 * v + ((x + 2 * y + s) % 29 < 3 ? 0.06 : 0) + r.nextDouble() * 0.02;
                case METAL -> g = 1.04 - 0.18 * v + ((y + s) % 4 == 0 && !cap ? -0.04 : 0) + ((x + y + s) % 17 < 2 ? 0.07 : 0) + r.nextDouble() * 0.05;
                case PLASTIC -> {
                    g = 1.02 - 0.1 * v + r.nextDouble() * 0.05;
                    light = 1.45;
                }
                case RUBBER -> {
                    g = 0.92 + ((x + y) % 4 < 2 ? 0.22 : 0) + r.nextDouble() * 0.06;
                    light = 1.4;
                }
                case GLASS -> {
                    g = 1.15 - 0.45 * v;
                    int k = Math.floorMod(x + y + s, 19);
                    if (k < 3 && Math.min(w, h) > 5) c = mix(c, 0xFFFFFF, k == 1 ? 0.45 : 0.28);
                    light = 1.35;
                }
                case GLOW -> {
                    double e = Math.max(Math.abs(u - 0.5), Math.abs((h < 2 ? 0.5 : y / (double) (h - 1)) - 0.5));
                    c = mix(c, 0xFFFFFF, Math.max(0, 0.6 - e * 1.1));
                    g = 1;
                    light = 1;
                    dark = 0.86;
                }
                case HAZARD -> {
                    c = ((x + y) / 4) % 2 == 0 ? YELLOW : 0x26262A;
                    g = 1.04 - 0.12 * v + r.nextDouble() * 0.04;
                }
                case WOOD -> {
                    g = 1.02 + r.nextDouble() * 0.08 - (((cap ? x : y) + 1) % 6 == 0 ? 0.32 : 0) - ((x * 3 + (y / 6) * 7) % 23 == 0 ? 0.12 : 0);
                }
                case CLOTH -> g = 1.03 - 0.16 * v + ((x + y) % 2 == 0 ? 0.06 : 0);
                case RUST -> {
                    double n = Math.sin((x + s) * 0.9) * Math.cos((y + s) * 0.7) + r.nextDouble() * 0.7;
                    c = n > 0.75 ? 0x6E3A1E : n < -0.3 ? 0xB4794C : c;
                    g = 1.04 - 0.16 * v + r.nextDouble() * 0.08;
                }
                case GRILLE -> {
                    g = y % 3 == 0 ? 1.9 : y % 3 == 1 ? 0.55 : 0.8;
                    light = 1.2;
                }
                case GRIP -> g = (x + (y / 2) * 2) % 4 < 2 && y % 2 == 0 ? 1.4 : 0.9;
                case COIL -> g = new double[]{1.25, 1.0, 0.66}[y % 3] + (cap ? 0 : Math.sin(u * Math.PI) * 0.15 - 0.08);
                case STONE -> g = 0.86 + r.nextDouble() * 0.26;
                default -> {
                    g = 1 + r.nextDouble() * 0.03;
                    light = 1.05;
                    dark = 0.85;
                }
            }
            if (edges) {
                if (y == 0 || x == 0) g *= light;
                else if (y == h - 1 || x == w - 1) g *= dark;
                else if (Math.min(w, h) >= 12 && y == h - 2) g *= 0.9;
            }
            im.setRGB(x, y, 0xFF000000 | scale(c, g));
        }
        Paint art = p.paints.get(f);
        if (art != null) art.on(im, w, h);
        return im;
    }

    // ---------------------------------------------------------------- things painted on faces

    /** Small letters (3 x 5) in the middle, {@code dy} pixels lower. */
    private static Paint words(String s, int rgb, int dy) {
        return (im, w, h) -> text(im, s, (w - textWidth(s)) / 2, (h - 5) / 2 + dy, rgb);
    }

    /** Big letters (5 x 7) in the middle with a shadow. */
    private static Paint big(String s, int rgb, int dy) {
        return (im, w, h) -> {
            int x = (w - FactoryArt.bigWidth(s)) / 2, y = (h - 7) / 2 + dy;
            FactoryArt.big(im, s, x + 1, y + 1, scale(rgb, 0.3), 1);
            FactoryArt.big(im, s, x, y, rgb, 1);
        };
    }

    /** A dark plate with a frame, the letters on it. */
    private static Paint plate(String s, int rgb, int back) {
        return (im, w, h) -> {
            rect(im, 1, 1, w - 2, h - 2, back);
            for (int x = 1; x < w - 1; x++) px(im, x, 1, scale(back, 1.35));
            big(s, rgb, 0).on(im, w, h);
        };
    }

    /** Rivets in the corners. */
    private static Paint rivets() {
        return (im, w, h) -> {
            for (int[] c : new int[][]{{1, 1}, {w - 3, 1}, {1, h - 3}, {w - 3, h - 3}}) {
                px(im, c[0], c[1], 0xE6EAF0);
                px(im, c[0] + 1, c[1] + 1, 0x24262B);
            }
        };
    }

    private static Paint and(Paint... all) {
        return (im, w, h) -> {
            for (Paint p : all) p.on(im, w, h);
        };
    }

    /** A band across the face ({@code from}, {@code to} = parts of its height). */
    private static Paint band(double from, double to, int rgb) {
        return (im, w, h) -> {
            int a = (int) Math.round(h * from), b = Math.max(a + 1, (int) Math.round(h * to));
            rect(im, 0, a, w, b - a, rgb);
            rect(im, 0, a, w, 1, scale(rgb, 1.2));
            rect(im, 0, b - 1, w, 1, scale(rgb, 0.75));
        };
    }

    /** Lines of the panels a machine is made of. */
    private static Paint panels(int every) {
        return (im, w, h) -> {
            for (int x = every; x < w - 2; x += every) for (int y = 1; y < h - 1; y++) {
                px(im, x, y, scale(im.getRGB(x, y) & 0xFFFFFF, 0.68));
                px(im, x + 1, y, scale(im.getRGB(x + 1, y) & 0xFFFFFF, 1.16));
            }
        };
    }

    /** A dark screen with a chart going up. */
    private static Paint chart(int rgb) {
        return (im, w, h) -> {
            rect(im, 1, 1, w - 2, h - 2, 0x0C1A14);
            for (int x = 2; x < w - 2; x++) {
                int y = h - 3 - (int) ((h - 6) * (0.15 + 0.75 * x / w + 0.12 * Math.sin(x * 1.3)));
                px(im, x, Math.max(2, y), rgb);
                for (int k = Math.max(2, y) + 1; k < h - 2; k++) px(im, x, k, scale(rgb, 0.28));
            }
        };
    }

    // ---------------------------------------------------------------- machines

    private static final String[] ROMAN = {"I", "II", "III", "IV", "V", "VI", "VII", "VIII", "IX", "X"};

    /** A dropper: braced legs on the belt's rails, the glowing nozzle over the belt, the machine with its number; taller and richer higher up. */
    private static Model dropper(int t) {
        int c = TIER[t];
        Mat body = t == 0 ? new Mat(Kind.RUST, 0x8A8F96) : paint(c), lamp = glow(mix(c, 0xFFFFFF, 0.25));
        Model m = new Model();
        m.four(0.6, 0.8, 0.6, 2.4, 11, 2.4, IRON);
        m.four(0.2, 0, 0.2, 2.8, 0.8, 2.8, BLACKP);
        m.b(2.4, 7, 1, 13.6, 7.9, 1.9, STEEL);
        m.b(2.4, 7, 14.1, 13.6, 7.9, 15, STEEL);
        m.b(0.3, 9.8, 0.3, 15.7, 11.2, 15.7, HAZ).paint("up down", (im, w, h) -> rect(im, 0, 0, w, h, 0x3B3F48));
        m.cyl('y', 8, 8, 6.4, 9.8, 3.4, STEEL);
        m.cyl('y', 8, 8, 5.6, 6.4, 2.7, lamp);
        m.cyl('y', 8, 8, 3.6, 5.6, 2.1, BLACKP);
        double top = t < 3 ? 20 : 22.5;
        m.b(2.4, 11.2, 2.4, 13.6, top, 13.6, body)
                .paint("east west", (im, w, h) -> {
                    for (int y = 5; y < h - 5; y += 3) {
                        rect(im, 5, y, w - 10, 1, 0x1C1E22);
                        rect(im, 5, y + 1, w - 10, 1, scale(c, 1.3));
                    }
                }).paint("north", panels(7));
        m.four(1.6, 11.2, 1.6, 3.2, top, 3.2, IRON);
        // the number and a window with the glow of what is made inside
        m.b(4, top - 5.4, 13.6, 12, top - 1, 14.3, DARK).paint("south", plate(ROMAN[t], 0xFFFFFF, 0x1A1C21));
        m.b(4.4, 12.2, 13.6, 9, top - 6.2, 14, lamp).paint("south", (im, w, h) -> {
            outline(im, 0, 0, w, h, 0x2A2D33);
            for (int x = 3; x < w - 1; x += 3) rect(im, x, 1, 1, h - 2, 0x2A2D33);
        });
        m.b(9.8, 12.2, 13.6, 11.8, 13.2, 14.1, LEDG);
        m.b(9.8, 13.9, 13.6, 11.8, 14.9, 14.1, LEDR);
        m.b(1, top, 1, 15, top + 1.4, 15, IRON).paint("up", rivets());
        double y = top + 1.4;
        if (t < 3) {
            // an open hopper with the raw material
            m.b(4, y, 4, 12, y + 2.6, 5, STEEL);
            m.b(4, y, 11, 12, y + 2.6, 12, STEEL);
            m.b(4, y, 5, 5, y + 2.6, 11, STEEL);
            m.b(11, y, 5, 12, y + 2.6, 11, STEEL);
            m.b(5, y, 5, 11, y + 1.6, 11, new Mat(Kind.STONE, t == 0 ? 0x8A5A3A : 0x5A6068));
        } else {
            m.cyl('y', 5.6, 6, y, y + (t < 6 ? 3.4 : 4.6), 2.7, body);
            m.cyl('y', 5.6, 6, y + (t < 6 ? 3.4 : 4.6), y + (t < 6 ? 4.1 : 5.3), 2.2, STEEL);
            m.cyl('y', 12, 5, y, y + 4.4, 1.2, STEEL);
            m.cyl('y', 12, 5, y + 4.4, y + 5.2, 1.6, BLACKP);
        }
        if (t >= 5) {
            // a pipe round the side
            m.b(13.6, 13, 6, 15.2, 14.6, 10, COPPER);
            m.b(14, 14.6, 8.4, 15.2, y - 1.4, 9.6, COPPER);
        }
        if (t >= 6) {
            m.cyl('y', 11.4, 11.4, y, y + 3.4, 1.9, COIL);
            m.cyl('y', 11.4, 11.4, y + 3.4, y + 4.6, 1.3, lamp);
        }
        if (t >= 8) m.two(0.9, 12.4, 4.4, 1.6, 20.6, 5.6, lamp);
        if (t == 9) m.b(3.4, y + 5.3, 3.8, 7.8, y + 8.0, 8.2, LEDC).tex(ALL, "core");
        m.b(7.3, y, t < 3 ? 13 : 12.6, 8.7, y + 1.4, t < 3 ? 14.4 : 14, lamp);
        return m;
    }

    private static Model product(int t) {
        Model m = new Model();
        switch (t) {
            case 0 -> {
                // scrap: a crushed can, a plate, a pipe and a rusty cog
                m.b(2.5, 0, 3.5, 12, 3.4, 12, new Mat(Kind.RUST, 0x7E838B)).rot('y', 22.5, 8, 0, 8);
                m.b(4, 3, 4.5, 10.5, 6, 10, RUST).rot('y', -22.5, 8, 3, 8);
                m.b(5.5, 5.4, 6, 9.5, 8.4, 9, IRON).rot('z', 22.5, 7.5, 6, 8);
                m.cyl('x', 1.6, 12.2, 5, 14, 1.4, STEEL);
                m.b(1.2, 0, 1.4, 5, 2.2, 5.2, RUST);
                m.b(11, 1, 3, 12, 8, 5, STEEL).rot('z', -22.5, 11.5, 2, 4);
            }
            case 1 -> {
                m.cyl('y', 8, 8, 10, 13.4, 4.6, LIGHT);
                m.b(6.6, 13.38, 7.4, 9.4, 13.5, 8.6, BLACKP);
                m.b(7.4, 13.38, 6.6, 8.6, 13.52, 9.4, BLACKP);
                m.cyl('y', 8, 8, 0.8, 10, 2.1, new Mat(Kind.COIL, 0xB4BAC3));
                m.cyl('y', 8, 8, 0, 0.8, 1.4, STEEL);
            }
            case 2 -> {
                m.cyl('y', 8, 8, 0.2, 3.8, 5.6, STEEL);
                for (int i = -1; i < 2; i++) m.b(6.8, 0.6 + i * 0.02, 0.6, 9.2, 3.4 + i * 0.02, 15.4, LIGHT).rot('y', 45 * i, 8, 0, 8);
                m.b(0.6, 0.55, 6.8, 15.4, 3.35, 9.2, LIGHT);
                m.cyl('y', 8, 8, 0, 4.4, 2.8, IRON);
                m.cyl('y', 8, 8, 4.3, 4.6, 1.5, BLACKP);
            }
            case 3 -> {
                m.cyl('y', 8, 8, 0, 1.4, 5.6, BLACKP);
                m.cyl('y', 8, 8, 1.4, 11, 4.4, COIL);
                m.cyl('y', 8, 8, 11, 12.4, 5.6, BLACKP);
                m.cyl('y', 8, 8, 12.4, 13.4, 1.8, STEEL);
                m.b(12, 3, 7.5, 14.4, 3.8, 8.3, COPPER);
                m.b(13.6, 0, 7.5, 14.4, 3, 8.3, COPPER);
            }
            case 4 -> {
                m.b(1, 0, 2, 15, 1.2, 14, paint(0x23864A)).paint("up", (im, w, h) -> {
                    for (int k = 0; k < 7; k++) {
                        rect(im, 2 + k * 4, 2, 1, 4 + k % 3 * 3, 0xE0BE58);
                        rect(im, 1 + k * 3, h - 4 - k % 2 * 3, 4, 1, 0x35B062);
                        px(im, 2 + k * 4, 6 + k % 3 * 3, 0xFFF0B0);
                    }
                    rect(im, 0, h - 2, w, 2, 0xD9B44A);
                    for (int x = 1; x < w; x += 2) rect(im, x, h - 2, 1, 2, 0x1B5E36);
                });
                m.b(4.5, 1.2, 4.5, 10, 2.6, 9.5, BLACKP).paint("up", words("RL", 0xC8CCD2, 0));
                m.b(4, 1.2, 5, 4.5, 1.6, 9, LIGHT);
                m.b(10, 1.2, 5, 10.5, 1.6, 9, LIGHT);
                m.b(11.5, 1.2, 3.4, 13.6, 3.2, 5.4, BLACKP);
                m.cyl('y', 12.6, 8.6, 1.2, 4, 1.1, paint(0x3D7BE0));
                m.cyl('y', 2.8, 11, 1.2, 3.4, 0.9, STEEL);
                m.b(6, 1.2, 10.6, 11, 2, 12.2, BLACKP);
                m.b(13, 1.2, 11, 13.8, 1.7, 11.8, LEDG);
            }
            case 5 -> {
                m.cyl('y', 8, 8, 0, 0.8, 4.6, STEEL);
                m.cyl('y', 8, 8, 0.8, 8.6, 4.9, BLACKP);
                m.cyl('y', 8, 8, 8.6, 12.6, 4.9, COPPER);
                m.cyl('y', 8, 8, 8.3, 8.8, 5, LEDG);
                m.cyl('y', 8, 8, 12.6, 13.2, 4.5, STEEL);
                m.cyl('y', 8, 8, 13.2, 14.6, 1.7, CHROME);
                m.b(5.8, 2, 12.4, 10.2, 7.2, 12.75, YELLOWP).paint("south", (im, w, h) -> FactoryArt.symbol(im, "bolt", (w - 8) / 2, (h - 8) / 2, scale(YELLOW, 0.5), 0x1A1A1E));
            }
            case 6 -> {
                m.b(3, 1, 3.5, 13, 8, 12.5, metal(0x565C66)).paint("east west", panels(5));
                m.b(2.4, 0, 4, 13.6, 1.6, 12, BLACKP);
                // a V of four cylinders with red covers
                for (int s = -1; s <= 1; s += 2) {
                    m.b(8 + s * 3 - 1.9, 7.4, 4, 8 + s * 3 + 1.9, 11, 12, STEEL).rot('z', -22.5 * s, 8 + s * 3, 8, 8);
                    m.b(8 + s * 3 - 1.6, 11, 4.4, 8 + s * 3 + 1.6, 12.4, 11.6, REDP).rot('z', -22.5 * s, 8 + s * 3, 8, 8);
                }
                m.b(6.6, 9.4, 5, 9.4, 11.4, 11, CHROME);
                m.cyl('z', 8, 4.4, 12.5, 13.6, 2.6, BLACKP);
                m.cyl('z', 8, 4.4, 13.6, 14, 1.3, CHROME);
                m.cyl('z', 11.4, 7.6, 12.5, 13.5, 1.3, STEEL);
                m.two(1.6, 5.4, 4.6, 3, 6.6, 11.4, COPPER);
            }
            case 7 -> {
                m.cyl('y', 8, 8, 0, 1.6, 5.4, DARK);
                m.cyl('y', 8, 8, 1.6, 2.2, 4.8, HAZ);
                m.cyl('y', 8, 8, 2.2, 4, 3.4, IRON);
                m.cyl('z', 8, 5, 5.6, 10.4, 2, DARK);
                m.b(6.8, 4.6, 6.6, 9.2, 12.2, 9.4, REDP).rot('z', 22.5, 8, 5, 8);
                m.cyl('z', 5.1, 12.2, 5.8, 10.2, 1.8, DARK);
                m.b(5, 11.2, 6.9, 13, 13.2, 9.1, REDP);
                m.cyl('z', 13, 12.2, 6.2, 9.8, 1.4, DARK);
                m.b(12.4, 8.6, 7.4, 13.6, 11, 8.6, STEEL);
                m.b(11.4, 6.6, 7.4, 12.2, 9, 8.6, LIGHT);
                m.b(13.8, 6.6, 7.4, 14.6, 9, 8.6, LIGHT);
            }
            case 8 -> drone(m, metal(0x3B3F48), REDP, 5, 3.2, 0);
            default -> {
                m.cyl('y', 8, 8, 0, 1.2, 6.6, DARK);
                m.cyl('y', 8, 8, 1.2, 2.2, 5.4, BRASS);
                m.b(5, 2.2, 5, 11, 10, 11, LEDC).tex(ALL, "core").lit();
                m.four(2.8, 1.2, 2.8, 4.4, 11, 4.4, LIGHT);
                m.cyl('y', 8, 8, 10, 11, 5.4, BRASS);
                m.cyl('y', 8, 8, 11, 12.4, 6.6, DARK);
                m.cyl('y', 8, 8, 12.4, 13.6, 2, LEDC);
            }
        }
        return m;
    }

    /** A quadcopter: a body with an eye, four arms, each with a motor and a blurred rotor in a ring. {@code y} = the body's bottom. */
    private static void drone(Model m, Mat body, Mat trim, double y, double r, double extra) {
        double c = 8 - 4.9 - extra;
        m.b(5.2, y, 4.6, 10.8, y + 3, 11.4, body).paint("north", panels(4));
        m.b(5.8, y + 3, 5.4, 10.2, y + 3.9, 10.4, trim);
        m.b(6.4, y - 0.7, 6, 9.6, y, 10, BLACKP);
        double reach = (4.9 + extra) * 1.414;
        m.b(8 - reach, y + 1.6, 7.4, 8 + reach, y + 2.5, 8.6, GREYP).rot('y', 45, 8, 8, 8);
        m.b(8 - reach, y + 1.58, 7.4, 8 + reach, y + 2.48, 8.6, GREYP).rot('y', -45, 8, 8, 8);
        for (double[] p : new double[][]{{c, c}, {16 - c, c}, {c, 16 - c}, {16 - c, 16 - c}}) {
            m.cyl('y', p[0], p[1], y + 1.2, y + 3.4, 1, trim);
            m.b(p[0] - r, y + 3.6, p[1] - 0.45, p[0] + r, y + 3.85, p[1] + 0.45, LIGHT).rot('y', 45, p[0], 8, p[1]);
            m.b(p[0] - 0.45, y + 3.58, p[1] - r, p[0] + 0.45, y + 3.83, p[1] + r, LIGHT).rot('y', 45, p[0], 8, p[1]);
            m.b(p[0] - 0.4, y + 3.4, p[1] - 0.4, p[0] + 0.4, y + 4.2, p[1] + 0.4, BLACKP);
        }
    }

    /** An upgrader: a gate over the belt (it runs along x); each kind works in its own way. The sign faces the player. */
    private static Model upgrader(int k) {
        Mat c = paint(UPG[k]), lamp = glow(mix(UPG[k], 0xFFFFFF, 0.2));
        Model m = new Model();
        for (double z : new double[]{0, 13}) {
            m.b(4, 0, z, 12, 1.2, z + 3, BLACKP);
            m.b(5, 1.2, z + 0.2, 11, 21, z + 2.8, c).paint("south north", panels(6));
            m.b(4.4, 3, z + 0.7, 5, 19, z + 2.3, STEEL);
            m.b(11, 3, z + 0.7, 11.6, 19, z + 2.3, STEEL);
        }
        m.b(3.6, 21, -0.2, 12.4, 22, 16.2, HAZ);
        m.b(4, 22, 0, 12, 26.4, 16, DARK).paint("east west", (im, w, h) -> {
            for (int x = 4; x < w - 4; x += 3) rect(im, x, 3, 1, h - 5, 0x14161A);
        });
        m.b(4.6, 26.4, 1, 11.4, 27.2, 15, c);
        // the plate with the multiplier
        String s = new String[]{"+25%", "+50%", "+75%", "X2"}[k];
        m.b(1, 13.4, 16, 15, 20.4, 16.9, DARK).paint("south", (im, w, h) -> {
            rect(im, 1, 1, w - 2, h - 2, 0x141518);
            outline(im, 1, 1, w - 2, h - 2, UPG[k]);
            big(s, mix(UPG[k], 0xFFFFFF, 0.6), 0).on(im, w, h);
        }).lit();
        m.b(6.8, 26.4, 13.4, 9.2, 28.4, 15.2, lamp);
        m.b(6, 20.2, 3.4, 10, 21, 12.6, BLACKP);
        switch (k) {
            case 0 -> {
                // the smelter: a burner and a chimney
                m.b(5.6, 17, 4, 10.4, 20.2, 12, lamp).tex(AROUND, "upg_emit_0").tex("down", "upg_emit_0");
                m.cyl('y', 8, 5.5, 27.2, 31.4, 2, BLACKP);
                m.cyl('y', 8, 5.5, 29.6, 30.4, 2.3, c);
            }
            case 1 -> {
                // the polisher: two brushes
                m.cyl('z', 6, 16.6, 3.6, 12.4, 1.9, new Mat(Kind.COIL, 0x8FC4FF));
                m.cyl('z', 10, 16.6, 3.6, 12.4, 1.9, new Mat(Kind.COIL, 0x8FC4FF));
                m.b(5.6, 18.4, 3.4, 10.4, 20.2, 12.6, STEEL);
                m.b(5.8, 27.2, 4, 10.2, 29.6, 10, STEEL);
                m.cyl('x', 28.6, 7, 5, 11, 1.6, c);
            }
            case 2 -> {
                // the laser engraver: a head on a rail and its beam
                m.b(6.4, 15.6, 6.2, 9.6, 20.2, 9.8, STEEL);
                m.cyl('y', 8, 8, 13.8, 15.6, 1.2, BLACKP);
                m.b(7.7, 6, 7.7, 8.3, 13.8, 8.3, LEDR);
                m.b(5.6, 18.6, 3.4, 10.4, 19.2, 12.6, CHROME);
                m.cyl('y', 8, 7, 27.2, 29, 2.2, STEEL);
                m.cyl('y', 8, 7, 29, 30, 1.4, lamp);
            }
            default -> {
                // quality control: a scanner's light and a tick on the roof
                m.b(5, 18.4, 3.4, 11, 20.2, 12.6, WHITEP);
                m.b(5.6, 17.8, 4, 10.4, 18.4, 12, lamp).tex("down", "upg_emit_3");
                m.b(4.6, 27.2, 6.4, 11.4, 32, 8, WHITEP).paint("south north", (im, w, h) -> {
                    rect(im, 1, 1, w - 2, h - 2, scale(GREEN, 0.55));
                    for (int i = 0; i < 2; i++) for (int j = 0; j < 2; j++) {
                        px(im, 3 + i, 4 + i + j, 0xFFFFFF);
                        for (int q = 0; q < 5; q++) px(im, 5 + q, 5 - q + j + 1, 0xFFFFFF);
                    }
                });
            }
        }
        return m;
    }

    /** The collector at the belt's end: the opening on the west, a big coin over the front, a screen, lamps and a tank for the money. */
    private static Model collector() {
        Model m = new Model();
        m.b(-0.8, 0, -0.8, 16.8, 1.6, 16.8, HAZ).paint("up", (im, w, h) -> rect(im, 0, 0, w, h, 0x3B3F48));
        // the body round the opening
        m.b(2, 1.6, 0.4, 15.8, 18, 15.6, metal(0x4A4F5A)).paint("north east", panels(9)).paint("south", panels(27));
        m.b(0, 1.6, 0.4, 2, 5, 15.6, REDP);
        m.b(0, 11.4, 0.4, 2, 18, 15.6, REDP).paint("west", and(big("RL", 0xFFFFFF, 0), rivets()));
        m.b(0, 5, 0.4, 2, 11.4, 3.4, REDP);
        m.b(0, 5, 12.6, 2, 11.4, 15.6, REDP);
        m.b(1.6, 5, 3.4, 2, 11.4, 12.6, BLACKP).paint("west", (im, w, h) -> {
            for (int y = 1; y < h; y += 3) rect(im, 0, y, w, 1, 0x0A0A0C);
        });
        m.b(-0.5, 11, 3, 0.4, 11.8, 13, LEDG);
        m.b(-0.6, 4, 3, 0.8, 5.05, 13, STEEL);
        // the front: a coin, a screen, the slot with a banknote
        m.b(2.6, 8.6, 15.6, 9.6, 16.8, 16.1, BLACKP);
        m.cyl('z', 6.1, 12.7, 15.9, 16.8, 3.5, BRASS);
        m.b(4.35, 10.45, 16.8, 7.85, 14.95, 17, metal(0xFFD45E)).paint("south", (im, w, h) -> FactoryArt.big(im, "$", (w - 5) / 2, (h - 7) / 2, 0x7A5208, 1));
        m.b(10.4, 11, 15.6, 15, 16.8, 16.2, DARK).paint("south", chart(0x3BE36A)).lit();
        m.b(10.4, 8.8, 15.6, 12.4, 10, 16.1, LEDG);
        m.b(13, 8.8, 15.6, 15, 10, 16.1, LEDR);
        m.b(3, 3.2, 15.6, 14, 6.6, 16.1, STEEL);
        m.b(4, 4.2, 16.1, 13, 5.4, 16.4, BLACKP);
        m.b(5, 4.5, 16.3, 12, 5.1, 18.4, new Mat(Kind.PAPER, 0x6AAE62)).paint("up", words("$", 0xE4F5DC, 0));
        // the top: a glass tank of coins, an exhaust
        m.b(1.4, 18, 0, 16, 19.4, 16, DARK).paint("up", rivets());
        m.cyl('y', 6.6, 8, 19.4, 20.4, 4.8, STEEL);
        m.cyl('y', 6.6, 8, 20.4, 24, 4, metal(0xF0C24A));
        m.cyl('y', 6.6, 8, 24, 25.2, 4.8, STEEL);
        m.cyl('y', 6.6, 8, 25.2, 26.6, 1.6, LEDR);
        m.cyl('y', 13.4, 4, 19.4, 24.4, 1.4, IRON);
        m.cyl('y', 13.4, 4, 24.4, 25.2, 1.9, BLACKP);
        m.b(12, 19.4, 10, 15, 21.4, 14, YELLOWP);
        return m;
    }

    /** The vault: a round door with a wheel, hinges, a keypad, gold bars and banknotes on top. */
    private static Model vault() {
        Model m = new Model();
        m.four(0.4, 0, 0.4, 3, 1, 3, BLACKP);
        m.b(0.6, 1, 0.6, 15.4, 15, 14.6, metal(0x565D68)).paint("east west north", and(panels(9), rivets()));
        m.b(0, 1, 13.4, 16, 2.6, 15.4, DARK);
        m.b(0, 13.4, 13.4, 16, 15, 15.4, DARK);
        m.b(0, 2.6, 13.4, 1.8, 13.4, 15.4, DARK);
        m.b(14.2, 2.6, 13.4, 16, 13.4, 15.4, DARK);
        m.cyl('z', 7.4, 8, 14.6, 15.8, 5.2, LIGHT);
        m.cyl('z', 7.4, 8, 15.8, 16.4, 4.2, IRON);
        m.cyl('z', 7.4, 8, 16.4, 17.4, 0.9, BRASS);
        for (double a : new double[]{0, 45, -45}) m.b(4.6, 7.6, 16.9, 10.2, 8.4, 17.5, BRASS).rot('z', a, 7.4, 8, 17);
        m.b(7, 5.2, 16.88, 7.8, 10.8, 17.48, BRASS);
        m.b(1.4, 4, 15.4, 2.6, 6, 16.2, STEEL);
        m.b(1.4, 10, 15.4, 2.6, 12, 16.2, STEEL);
        m.b(13, 6.4, 15.4, 15, 10, 15.9, BLACKP).paint("south", (im, w, h) -> {
            rect(im, 1, 1, w - 2, 2, 0x3BE36A);
            for (int x = 1; x < w - 1; x += 2) for (int y = 4; y < h - 1; y += 2) px(im, x, y, 0xD0D4DA);
        });
        m.b(0, 15, 0, 16, 16, 15.4, DARK).paint("up", rivets());
        for (int i = 0; i < 3; i++) m.b(1.6 + i * 2.6, 16, 2, 3.8 + i * 2.6, 17.4, 7, metal(0xF2C64C));
        m.b(2.9, 17.4, 2.2, 5.1, 18.8, 7.2, metal(0xFFD45E));
        m.b(5.5, 17.4, 2.2, 7.7, 18.8, 7.2, metal(0xFFD45E));
        bundle(m, 10, 16, 3, 1);
        bundle(m, 10.2, 17.6, 3.3, 1);
        return m;
    }

    /** A bundle of banknotes with a white band ({@code k} = its size). */
    private static void bundle(Model m, double x, double y, double z, double k) {
        Mat paper = new Mat(Kind.PAPER, 0x5FA95A);
        Paint edge = (im, w, h) -> {
            for (int yy = 0; yy < h; yy++) for (int xx = 0; xx < w; xx++) if (yy % 2 == 1) px(im, xx, yy, 0xD6E8CE);
        };
        m.b(x, y, z, x + 4.4 * k, y + 1.6 * k, z + 7 * k, paper).paint(AROUND, edge).paint("up", (im, w, h) -> {
            outline(im, 1, 1, w - 2, h - 2, 0x2F7436);
            rect(im, w / 2 - 1, 3, 2, 2, 0xBFE3B6);
        });
        m.b(x - 0.08, y - 0.02, z + 2.6 * k, x + 4.4 * k + 0.08, y + 1.6 * k + 0.08, z + 4.4 * k, new Mat(Kind.PAPER, 0xF2F2EC)).paint("up", (im, w, h) -> {
            if (h >= 3) rect(im, w / 2 - 1, 0, 2, h, RED);
        });
    }

    private static Model cashStack() {
        Model m = new Model();
        bundle(m, 1.4, 0, 4.4, 1);
        bundle(m, 6, 0, 4.2, 1);
        bundle(m, 10.6, 0, 4.6, 1);
        bundle(m, 3.6, 1.62, 4.8, 1);
        bundle(m, 8.2, 1.62, 4.4, 1);
        bundle(m, 6, 3.24, 4.6, 1);
        return m;
    }

    /** The factory's robot: caterpillar tracks, a chest screen, arms with claws, a big visor that blinks, headphones and an aerial. */
    private static Model robot(int rgb, int trim) {
        Mat c = paint(rgb), t = paint(trim);
        Model m = new Model();
        for (double x : new double[]{3, 10.6}) {
            m.b(x, 0.6, 3.4, x + 2.4, 3, 12.6, TIRE);
            m.b(x + 0.1, 0, 4.4, x + 2.3, 0.6, 11.6, TIRE);
            m.b(x + 0.1, 3, 4.4, x + 2.3, 3.5, 11.6, TIRE);
            double side = x < 8 ? x - 0.15 : x + 2.4;
            for (double z : new double[]{4.4, 7, 9.6}) m.b(side, 1, z, side + 0.15, 2.6, z + 1.6, STEEL);
        }
        m.b(5.4, 1.4, 5, 10.6, 4, 11, DARK);
        m.b(4, 4, 4.4, 12, 10.6, 11.6, c).paint("north", panels(5)).paint("east west", band(0.66, 0.84, trim));
        m.b(4.6, 10.6, 5, 11.4, 11.4, 11, t);
        m.b(5.2, 5.6, 11.6, 10.8, 9.6, 12.1, BLACKP).paint("south", (im, w, h) -> {
            rect(im, 1, 1, w - 2, h - 2, 0x10151B);
            text(im, "RL", (w - 7) / 2, 1 + (h - 6) / 2, mix(rgb, 0xFFFFFF, rgb == 0xE6E8EB ? 0 : 0.35));
        });
        m.b(5.4, 4.6, 11.6, 6.4, 5.2, 11.9, LEDG);
        m.b(6.9, 4.6, 11.6, 7.9, 5.2, 11.9, glow(YELLOW));
        // the back: a battery pack
        m.b(5.4, 5, 3, 10.6, 10, 4.4, DARK).paint("north", (im, w, h) -> {
            for (int y = 2; y < h - 2; y += 2) rect(im, 2, y, w - 4, 1, 0x15171B);
        });
        // arms
        for (int s = 0; s < 2; s++) {
            double x = s == 0 ? 2.2 : 12;
            m.b(x, 7.8, 6.6, x + 1.8, 10.2, 9.4, t);
            m.b(x + 0.3, 5, 7.2, x + 1.5, 7.8, 8.8, STEEL);
            m.b(x + 0.1, 4.4, 7, x + 1.7, 6, 11.4, c);
            m.b(x + 0.2, 4.4, 11.4, x + 0.7, 5.8, 13, DARK);
            m.b(x + 1.1, 4.4, 11.4, x + 1.6, 5.8, 13, DARK);
        }
        // the head
        m.b(6.8, 11.4, 6.8, 9.2, 12.2, 9.2, DARK);
        m.b(4.2, 12.2, 4.8, 11.8, 17.4, 11.2, WHITEP).paint("north", panels(5));
        m.b(4.8, 12.8, 11.2, 11.2, 16.8, 11.7, BLACKP).tex("south", "robot_face").lit();
        m.b(4.8, 17.4, 5.4, 11.2, 18, 10.6, WHITEP);
        m.two(3.3, 13.4, 6.6, 4.2, 16.4, 9.6, t);
        m.b(7.6, 18, 7.6, 8.4, 19.8, 8.4, STEEL);
        m.b(7.1, 19.6, 7.1, 8.9, 21, 8.9, glow(rgb == 0xE6E8EB ? 0xFF4040 : mix(rgb, 0xFFFFFF, 0.2)));
        return m;
    }

    // ---------------------------------------------------------------- vehicles

    /** Wheels at the axles (z of their middles): a round tyre with a rim and a hub; {@code out} = the outer side's distance from the edge. */
    private static void wheels(Model m, double r, double wide, double out, Mat rim, double... axles) {
        for (double z : axles) for (int s = 0; s < 2; s++) {
            double a = s == 0 ? out : 16 - out - wide, face = s == 0 ? out - 0.12 : 16 - out;
            m.cyl('x', r, z, a, a + wide, r, TIRE);
            m.cyl('x', r, z, face, face + 0.12, r * 0.62, rim);
            m.b(face - (s == 0 ? 0.1 : 0), r - r * 0.2, z - r * 0.2, face + (s == 0 ? 0.12 : 0.22), r + r * 0.2, z + r * 0.2, BLACKP);
        }
    }

    /** The dark arches the wheels sit in. */
    private static void arches(Model m, double x, double r, double... axles) {
        for (double z : axles) m.b(x, 1.4, z - r - 0.5, 16 - x, r * 2 + 0.5, z + r + 0.5, BLACKP);
    }

    /** A saloon: bonnet, sloping windscreens, doors, mirrors, lights that glow. */
    private static Model saloon(Mat c, Mat rim) {
        Model m = new Model();
        int rgb = c.rgb;
        m.b(1.8, 1.3, -7, 14.2, 2.4, 22, BLACKP);
        m.b(1.5, 2.4, -7.6, 14.5, 5.8, 22, c).paint("east west", (im, w, h) -> {
            // door seams and handles
            for (int x : new int[]{(int) (w * 0.34), (int) (w * 0.52), (int) (w * 0.7)}) rect(im, x, 0, 1, h, scale(rgb, 0.62));
            rect(im, (int) (w * 0.37), 2, 4, 1, 0xD8DCE2);
            rect(im, (int) (w * 0.55), 2, 4, 1, 0xD8DCE2);
            rect(im, 0, h - 2, w, 1, scale(rgb, 0.66));
        });
        m.b(2, 5.8, 13.6, 14, 6.5, 21.4, c).paint("up", (im, w, h) -> {
            rect(im, 6, 1, 1, h - 2, scale(rgb, 0.75));
            rect(im, w - 7, 1, 1, h - 2, scale(rgb, 0.75));
        });
        m.b(2, 5.8, -7.2, 14, 6.6, -1.6, c);
        // the cabin
        m.b(2.4, 5.8, 0.4, 13.6, 9.6, 10.6, GLASS).paint("east west", (im, w, h) -> {
            rect(im, 0, 0, 1, h, scale(rgb, 0.8));
            rect(im, w / 2 - 1, 0, 2, h, scale(rgb, 0.9));
            rect(im, w - 1, 0, 1, h, scale(rgb, 0.8));
        });
        m.b(2.7, 5.8, 10.6, 13.3, 7.8, 12.2, LENS);
        m.b(2.7, 5.8, -0.9, 13.3, 7.8, 0.4, LENS);
        m.b(2.5, 9.6, 0.8, 13.5, 10.3, 10.4, c);
        m.b(2.6, 5.8, 13.7, 13.4, 11.4, 14.1, GLASS).rot('x', -45, 8, 5.8, 14);
        m.b(2.6, 5.8, -2.8, 13.4, 11, -2.4, GLASS).rot('x', 45, 8, 5.8, -2.6);
        // bumpers, the grille and the lights
        m.b(1.2, 1.8, 21.6, 14.8, 3.6, 22.8, BLACKP);
        m.b(1.2, 1.8, -8.4, 14.8, 3.6, -7.4, BLACKP);
        m.b(5, 3.9, 22, 11, 5.4, 22.3, GRILLE);
        m.two(2, 4, 22, 4.6, 5.4, 22.4, HEADLIGHT);
        m.two(1.8, 4, -8, 4.4, 5.4, -7.6, TAIL);
        m.b(6, 2, -8.7, 10, 3.4, -8.4, new Mat(Kind.PAPER, 0xF2F2EE)).paint("north", (im, w, h) -> rect(im, 0, 0, 1, h, 0x2E5FB8));
        m.b(6, 2, 22.8, 10, 3.4, 23, new Mat(Kind.PAPER, 0xF2F2EE));
        m.two(0.6, 6.2, 11, 2.4, 7.4, 12, c);
        m.b(10.6, 1, -8.6, 11.8, 1.8, -7, CHROME);
        arches(m, 1.45, 2.5, -2.6, 16.6);
        wheels(m, 2.5, 2, 0.9, rim, -2.6, 16.6);
        return m;
    }

    private static Model policeCar() {
        Model m = saloon(WHITEP, STEEL);
        m.b(1.4, 2.5, 0.2, 14.6, 5.6, 13.6, paint(0x2E5FB8)).paint("east west", words("POLICE", 0xFFFFFF, 0));
        m.b(3.4, 10.3, 5, 12.6, 10.8, 7.8, BLACKP);
        m.b(3.4, 10.8, 5.2, 12.6, 12.2, 7.6, glow(0x3060FF)).tex(ALL, "police_light");
        m.b(4, 1.6, 22.8, 12, 4.6, 23.4, IRON);
        return m;
    }

    private static Model escortCar() {
        Model m = saloon(paint(0x2C2F36), metal(0x8E1418));
        m.b(1.35, 4.8, -7.65, 14.65, 5.3, 22.05, REDP);
        m.cyl('y', 8, 5.6, 10.3, 11, 2.4, DARK);
        m.b(6.6, 11, 4, 9.4, 12.8, 8, GREYP);
        m.two(6.7, 11.5, 8, 7.5, 12.3, 14.4, BLACKP);
        m.b(6, 12.8, 5, 10, 13.2, 7, REDP);
        m.b(3.4, 10.3, 0.9, 4.6, 11.2, 2.1, LEDR);
        return m;
    }

    /** An old banger: rust, one blue door, a missing headlight, a spare on the boot and a bent bumper. */
    private static Model junker() {
        Model m = saloon(RUST, IRON);
        m.b(1.35, 2.5, 3, 1.6, 5.7, 9.4, paint(0x4A7FC0));
        m.b(2, 5.9, 22, 4.7, 6.1, 22.3, BLACKP);
        m.b(1.95, 3.95, 22.1, 4.65, 5.45, 22.5, LENS);
        m.cyl('y', 8, -4.6, 6.6, 7.8, 2.6, TIRE);
        m.cyl('y', 8, -4.6, 7.8, 7.95, 1.4, IRON);
        m.b(4, 10.3, 2, 12, 11, 2.6, IRON);
        m.b(4, 10.3, 7.4, 12, 11, 8, IRON);
        m.b(4.6, 11, 2.2, 10.2, 13, 7.8, WOOD);
        m.b(6, 6.55, 15, 10, 6.8, 18.6, new Mat(Kind.RUST, 0x7E838B));
        return m;
    }

    private static Model supercar() {
        Model m = new Model();
        int rgb = 0xE01F2A;
        Mat c = paint(rgb);
        m.b(1.4, 0.9, -8, 14.6, 1.8, 22.6, BLACKP);
        m.b(1.2, 1.8, -8.2, 14.8, 4.6, 19, c).paint("east west", (im, w, h) -> {
            rect(im, (int) (w * 0.36), 0, 1, h, scale(rgb, 0.6));
            rect(im, (int) (w * 0.62), 0, 1, h, scale(rgb, 0.6));
            rect(im, 0, h - 1, w, 1, 0x17181B);
        });
        m.b(1.6, 1.8, 19, 14.4, 3.6, 22.6, c);
        m.b(1.3, 0.7, 21.6, 14.7, 1.3, 24, BLACKP);
        // the bonnet falls to the nose
        m.b(1.8, 3.9, 12.6, 14.2, 4.7, 21.6, c).rot('x', 7.5, 8, 4.6, 12.6).paint("up", (im, w, h) -> rect(im, w / 2 - 3, 0, 6, h, 0x1A1B1F));
        m.b(3, 4.6, 0, 13, 7.2, 8.4, GLASS);
        m.b(3.2, 7.2, 0.4, 12.8, 7.8, 8, c).paint("up", (im, w, h) -> rect(im, w / 2 - 3, 0, 6, h, 0x1A1B1F));
        m.b(3.2, 4.4, 13.1, 12.8, 10, 13.5, GLASS).rot('x', -60, 8, 4.4, 13.3);
        m.b(3.4, 4.5, 8.4, 12.6, 5.8, 10.6, LENS);
        m.b(2, 4.6, -7.6, 14, 5.4, 0, GRILLE).paint("up", (im, w, h) -> {
            for (int y = 1; y < h; y += 3) rect(im, 2, y, w - 4, 1, 0x5A6068);
        });
        m.two(1.2, 4.6, -7.7, 3, 5.8, 3, c);
        m.two(0.95, 2.2, 1, 1.2, 4, 6.4, GRILLE);
        // the wing
        m.two(3.4, 5.4, -7.2, 4.2, 8.4, -6, BLACKP);
        m.b(0.8, 8.4, -8.4, 15.2, 9, -5.2, c);
        m.two(0.5, 7.4, -8.6, 0.8, 9.4, -5, BLACKP);
        // lights and exhausts
        m.two(1.8, 3, 22.5, 5, 3.5, 22.9, HEADLIGHT);
        m.b(2, 3.2, -8.6, 14, 3.8, -8.2, TAIL);
        for (double x : new double[]{4.8, 6.4, 8.6, 10.2}) m.b(x, 1.4, -9, x + 1.1, 2.4, -8.2, CHROME);
        m.two(0.4, 5, 10.6, 1.9, 5.8, 11.6, c);
        arches(m, 1.15, 2.3, -3.6, 16);
        wheels(m, 2.4, 2.4, 0.6, BRASS, -3.6, 16);
        return m;
    }

    private static Model van() {
        Model m = new Model();
        m.b(1.8, 1.3, -8, 14.2, 2.6, 22, BLACKP);
        m.b(1.4, 2.6, -8.4, 14.6, 14.4, 13.4, WHITEP).paint("east west", and(band(0.72, 0.86, RED), big("RLGMNG", RED, -3))).paint("north", (im, w, h) -> {
            rect(im, w / 2, 0, 1, h, 0x9AA0A8);
            rect(im, w / 2 - 4, h / 2, 2, 3, 0x3A3E44);
            rect(im, w / 2 + 3, h / 2, 2, 3, 0x3A3E44);
            rect(im, 3, 3, w / 2 - 6, 6, 0x2E4A60);
            rect(im, w / 2 + 4, 3, w / 2 - 6, 6, 0x2E4A60);
        });
        m.b(1.6, 2.6, 13.4, 14.4, 8, 22, WHITEP).paint("east west", and(band(0.42, 0.72, RED), panels(9)));
        m.b(1.8, 8, 13.4, 14.2, 12.6, 16.6, GLASS).paint("east west", (im, w, h) -> rect(im, w - 1, 0, 1, h, 0xEEF0F3));
        m.b(2, 12.6, 13.4, 14, 13.6, 16.4, WHITEP);
        m.b(2, 7.6, 20.3, 14, 14, 20.7, GLASS).rot('x', -45, 8, 7.6, 20.5);
        m.b(2.2, 8, 16.6, 13.8, 10, 18, LENS);
        m.b(1.2, 2, 21.8, 14.8, 3.8, 23, BLACKP);
        m.b(1.2, 2, -9, 14.8, 3.6, -8, BLACKP);
        m.b(5, 4.4, 22, 11, 6.2, 22.3, GRILLE);
        m.two(2, 4.6, 22, 4.6, 6.4, 22.4, HEADLIGHT);
        m.two(1.6, 6, -8.8, 2.8, 9.4, -8.3, TAIL);
        m.b(6, 2.2, -9.3, 10, 3.4, -9, new Mat(Kind.PAPER, 0xF2F2EE));
        m.two(0.4, 8, 17, 1.8, 10.2, 18, BLACKP);
        // the roof rack with a crate and a ladder
        m.two(2.6, 14.4, -6, 3.2, 15.4, 12, STEEL);
        for (double z : new double[]{-5, 1, 7}) m.b(3.2, 14.9, z, 12.8, 15.4, z + 0.6, STEEL);
        m.b(4, 15.4, -4, 9, 18.4, 1.4, WOOD);
        m.b(10.2, 15.4, -6, 10.8, 16, 11, YELLOWP);
        m.b(12, 15.4, -6, 12.6, 16, 11, YELLOWP);
        for (int i = 0; i < 6; i++) m.b(10.8, 15.5, -5 + i * 2.8, 12, 15.9, -4.4 + i * 2.8, YELLOWP);
        arches(m, 1.35, 2.5, -3.6, 17);
        wheels(m, 2.6, 2, 0.8, STEEL, -3.6, 17);
        return m;
    }

    /** The delivery lorry (south = the front). {@code armored}: plates, slits and a gun hatch instead of the white box. */
    private static Model truck(boolean armored) {
        Model m = new Model();
        Mat cab = armored ? metal(0x5E6570) : REDP, box = armored ? metal(0x757C87) : WHITEP;
        int cc = cab.rgb;
        m.b(2.4, 2, -13.6, 13.6, 3.4, 15, BLACKP);
        // the box
        m.b(1, 3.6, -14, 15, 15.4, 7, box).paint("east west", armored
                ? and(panels(10), band(0.44, 0.52, 0x2A2D33), rivets())
                : and(band(0.74, 0.86, RED), band(0.89, 0.94, 0x8E1418), big("RLGMNG", RED, -3))).paint("north", (im, w, h) -> {
            rect(im, w / 2, 1, 1, h - 2, 0x6A717B);
            for (int x : new int[]{w / 2 - 4, w / 2 + 3}) rect(im, x, 2, 1, h - 4, 0x8C929A);
            rect(im, w / 2 - 6, h / 2, 5, 2, 0x3A3E44);
            rect(im, w / 2 + 2, h / 2, 5, 2, 0x3A3E44);
        }).paint("up", panels(8));
        for (double z : new double[]{-14.1, 6.3}) {
            m.two(0.8, 3.4, z, 1.4, 15.6, z + 0.8, armored ? DARK : STEEL);
            m.b(0.8, 15.2, z, 15.2, 15.8, z + 0.8, armored ? DARK : STEEL);
        }
        // the cab
        m.b(1.4, 3, 8, 14.6, 8.4, 15.6, cab).paint("east west", (im, w, h) -> {
            rect(im, 3, 0, 1, h, scale(cc, 0.6));
            rect(im, w - 3, 0, 1, h, scale(cc, 0.6));
            rect(im, 5, 2, 3, 1, 0xE2E6EC);
        });
        m.b(1.6, 8.4, 8, 14.4, 12.4, 14.6, armored ? LENS : GLASS).paint("east west", (im, w, h) -> {
            rect(im, 0, 0, 3, h, scale(cc, 0.95));
            rect(im, w - 2, 0, 2, h, scale(cc, 0.9));
            if (armored) rect(im, 3, h / 2 + 1, w - 5, h / 2, scale(cc, 0.85));
        });
        m.b(2, 8.2, 15.2, 14, 12.6, 15.6, armored ? LENS : GLASS).rot('x', -15, 8, 8.2, 15.4);
        if (armored) m.b(1.8, 8.1, 15.5, 14.2, 9.6, 16, cab);
        m.b(1.5, 12.4, 8, 14.5, 13.4, 14.6, cab);
        if (!armored) {
            m.b(2.4, 13.4, 7.6, 13.6, 16.4, 8.6, cab);
            m.b(2.4, 13.2, 13.4, 13.6, 17.8, 13.8, cab).rot('x', -45, 8, 13.2, 13.6);
            m.two(1.6, 8, 7.2, 2.6, 17, 7.9, CHROME);
        } else {
            m.cyl('y', 8, -3.5, 15.4, 16.6, 3.6, DARK);
            m.b(6.4, 16.6, -5, 9.6, 18.4, -1.6, GREYP);
            m.two(6.6, 17, -1.6, 7.5, 17.9, 5, BLACKP);
            m.b(4, 13.4, 10, 12, 14.6, 11.6, BLACKP);
            m.b(4.4, 13.8, 10.2, 11.6, 15, 11.4, glow(0xFF3030)).tex(ALL, "police_light");
        }
        // the front
        m.b(4, 4.2, 15.6, 12, 7.8, 15.9, GRILLE);
        if (!armored) m.b(6, 5.2, 15.9, 10, 7, 16.1, BLACKP).paint("south", words("RL", 0xFF5A5A, 0));
        m.b(1, 1.6, 15.2, 15, 3.8, 16.8, armored ? HAZ : CHROME);
        m.two(1.8, 4.6, 15.6, 3.8, 6.4, 16, HEADLIGHT);
        m.two(1.8, 6.6, 15.6, 3.8, 7.2, 15.9, glow(0xFF9A2E));
        m.two(0.1, 8.6, 14.6, 1.4, 11.8, 15.4, BLACKP);
        m.two(1.4, 1.8, -14.6, 3.6, 3.2, -14, TAIL);
        m.two(0.9, 5, 9.2, 1.4, 5.5, 10.6, BLACKP);
        m.two(1.4, 1.2, -1.4, 3.6, 3.4, 5.6, armored ? DARK : CHROME);
        wheels(m, 2.4, 2.2, 0.6, armored ? DARK : CHROME, -10.6, -5.4, 11.4);
        return m;
    }

    private static Model forklift() {
        Model m = new Model();
        m.b(3, 1.6, 0.6, 13, 5.6, 12, YELLOWP).paint("east west", panels(8));
        m.b(3.4, 5.6, 0, 12.6, 9, 3, YELLOWP);
        m.b(3.6, 1.2, -0.6, 12.4, 5, 0.6, HAZ);
        m.b(4.6, 5.6, 3.4, 11.4, 6.8, 8, BLACKP);
        m.b(4.6, 6.8, 3.2, 11.4, 11, 4.4, BLACKP);
        m.cyl('y', 8, 10.6, 5.6, 8.4, 0.4, STEEL);
        m.b(6.4, 8.4, 9, 9.6, 9, 11.8, BLACKP).rot('x', 22.5, 8, 8.4, 10.4);
        // the cage
        m.two(3.4, 9, 0.6, 4.2, 16, 1.4, DARK);
        m.two(3.4, 5.6, 11, 4.2, 16, 11.8, DARK);
        m.b(3, 16, 0.2, 13, 16.7, 12.2, DARK).paint("up", panels(4));
        m.b(7, 16.7, 2, 9, 18, 4, glow(0xFF9A2E));
        // the mast, forks and a crate
        m.two(4, 0.8, 12.2, 5.2, 18, 13.2, STEEL);
        m.b(5.2, 17, 12.3, 10.8, 18, 13.1, STEEL);
        m.b(5.2, 9, 12.3, 10.8, 10, 13.1, STEEL);
        m.b(3.6, 2.2, 13.2, 12.4, 6, 14, BLACKP);
        m.two(4.4, 1.6, 13.4, 5.8, 2.3, 22, LIGHT);
        m.b(3.6, 2.4, 14.2, 12.4, 10.2, 21.8, WOOD).paint("south east west", (im, w, h) -> {
            outline(im, 0, 0, w, h, 0x6A4522);
            outline(im, 1, 1, w - 2, h - 2, 0x8A5C30);
            big("RL", RED, 0).on(im, w, h);
        });
        wheels(m, 1.9, 1.8, 1.8, STEEL, 2.6, 9.8);
        return m;
    }

    /** The helicopter on the roof. */
    private static Model heli() {
        Model m = new Model();
        m.b(3.6, 3, -1, 12.4, 10.4, 11, WHITEP).paint("east west", band(0.56, 0.76, RED));
        m.b(4.2, 2.4, 0, 11.8, 3, 12, DARK);
        m.b(4.4, 10.4, -0.4, 11.6, 11.6, 8, REDP);
        // the glass nose
        m.b(4, 3, 11, 12, 6, 15.4, WHITEP).paint("east west south", band(0.1, 0.6, RED));
        m.b(4, 6, 11, 12, 9, 13, GLASS);
        m.b(3.9, 5.8, 15.2, 12.1, 11.6, 15.6, GLASS).rot('x', -45, 8, 5.8, 15.4);
        m.b(5, 2.4, 12, 11, 3, 14.6, DARK);
        m.two(3.4, 6, 4.6, 3.6, 9.8, 9.6, GLASS);
        m.b(7, 4, 15.4, 9, 5, 15.8, HEADLIGHT);
        // the tail
        m.b(6, 6.4, -6, 10, 9.8, -1, WHITEP);
        m.b(6.8, 7, -15.6, 9.2, 9.2, -6, WHITEP).paint("east west", band(0.3, 0.7, RED));
        m.b(7.5, 8, -16, 8.5, 14.2, -13, REDP);
        m.b(4.4, 9, -14.6, 11.6, 9.4, -12.8, REDP);
        m.b(9.2, 10.2, -14.9, 9.5, 11.2, -14.1, BLACKP);
        m.b(9.3, 7.6, -14.8, 9.6, 13.8, -14.2, GREYP).rot('x', 22.5, 9.4, 10.7, -14.5);
        m.b(9.32, 10.4, -17.4 + 1.5, 9.62, 11, -11.6, GREYP).rot('x', 22.5, 9.4, 10.7, -14.5);
        m.b(7.6, 14.2, -15, 8.4, 14.9, -14, LEDR);
        // the rotor
        m.cyl('y', 8, 4, 11.6, 13.2, 0.8, STEEL);
        m.cyl('y', 8, 4, 13.2, 14.2, 1.7, DARK);
        m.b(-15.6, 13.5, 3.2, 31.6, 13.9, 4.8, GREYP).paint("up", (im, w, h) -> {
            rect(im, 0, 0, 5, h, YELLOW);
            rect(im, w - 5, 0, 5, h, YELLOW);
        });
        m.b(7.2, 13.48, -15.6, 8.8, 13.88, 23.6, GREYP).paint("up", (im, w, h) -> {
            rect(im, 0, 0, w, 5, YELLOW);
            rect(im, 0, h - 5, w, 5, YELLOW);
        });
        // the skids
        for (double x : new double[]{2.6, 12.4}) {
            m.b(x, 0, -2, x + 1, 0.9, 14, DARK);
            m.b(x, 0.4, 13.6, x + 1, 1.3, 15.6, DARK).rot('x', -22.5, x, 0.4, 13.6);
        }
        for (double z : new double[]{1, 9}) {
            m.b(3, 0.8, z, 3.8, 3.4, z + 0.8, STEEL).rot('z', -22.5, 3.4, 0.8, z);
            m.b(12.2, 0.8, z, 13, 3.4, z + 0.8, STEEL).rot('z', 22.5, 12.6, 0.8, z);
        }
        return m;
    }

    /** The export rocket. */
    private static Model rocket() {
        Model m = new Model();
        m.cyl('y', 8, 8, 0, 1.4, 1.6, BLACKP);
        m.cyl('y', 8, 8, 1.4, 2.4, 2.2, STEEL);
        m.cyl('y', 8, 8, 2.4, 20, 3.3, WHITEP);
        m.cyl('y', 8, 8, 4.4, 5.6, 3.4, REDP);
        m.cyl('y', 8, 8, 17.6, 19, 3.4, REDP);
        m.cyl('y', 8, 8, 20, 22, 2.9, REDP);
        m.cyl('y', 8, 8, 22, 24, 2.2, REDP);
        m.cyl('y', 8, 8, 24, 25.8, 1.4, REDP);
        m.cyl('y', 8, 8, 25.8, 28, 0.45, STEEL);
        m.b(7, 13.4, 11, 9, 15.8, 11.4, CHROME);
        m.b(7.3, 13.8, 11.4, 8.7, 15.4, 11.5, glow(0x9FE8FF));
        m.b(6.8, 6.4, 11, 9.2, 12.6, 11.2, WHITEP).paint("south", (im, w, h) -> {
            text(im, "R", 1, 1, RED);
            text(im, "L", 1, 7, RED);
        });
        for (double a : new double[]{45, -45}) {
            m.b(1.6, 0, 7.6, 14.4, 4.4, 8.4, REDP).rot('y', a, 8, 0, 8);
            m.b(3, 4.4, 7.62, 13, 7, 8.38, REDP).rot('y', a, 8, 0, 8);
        }
        return m;
    }

    // ---------------------------------------------------------------- the rest

    private static Model meteor() {
        Model m = new Model();
        Mat rock = new Mat(Kind.STONE, 0x4A3A34);
        m.b(3, 1, 3.4, 13, 10.6, 12.8, rock).tex(ALL, "meteor");
        m.b(2, 2.4, 4.6, 12.4, 9, 13.2, rock).tex(ALL, "meteor").rot('y', 22.5, 8, 0, 8);
        m.b(4.4, 0, 2.4, 12, 11.6, 11.4, rock).tex(ALL, "meteor").rot('z', 22.5, 8, 6, 8);
        m.b(5, 3, 2, 11, 12.6, 13.8, rock).rot('x', 22.5, 8, 6, 8);
        m.b(0.8, 0, 6, 4.4, 4, 10.4, rock).rot('y', 45, 2.6, 0, 8);
        m.b(11, 0, 9.4, 15, 3.4, 13.2, rock).rot('y', 22.5, 13, 0, 11);
        m.b(12, 5, 5, 14.6, 8, 8, glow(0xFF8A20)).rot('y', 45, 13, 6, 6.5);
        m.b(6, 11.6, 6.4, 9, 13.4, 9.4, glow(0xFF8A20)).rot('y', 22.5, 7.5, 12, 8);
        return m;
    }

    /** The power station's generator: a drum lying in a frame, a fan at the front, a coil, a panel with a needle. */
    private static Model turbine() {
        Model m = new Model();
        m.b(0.6, 0, 1, 15.4, 1.6, 15, HAZ).paint("up", (im, w, h) -> rect(im, 0, 0, w, h, 0x3B3F48));
        m.b(1.6, 1.6, 3, 14.4, 4, 5, DARK);
        m.b(1.6, 1.6, 10, 14.4, 4, 12, DARK);
        m.cyl('z', 8, 8.6, 2, 13, 5.6, metal(0x4F7FB8));
        m.cyl('z', 8, 8.6, 3, 4.6, 5.9, STEEL);
        m.cyl('z', 8, 8.6, 10.4, 12, 5.9, STEEL);
        m.cyl('z', 8, 8.6, 5.6, 9.4, 5.75, COIL);
        // the fan
        m.cyl('z', 8, 8.6, 13, 13.6, 4.8, BLACKP);
        for (double a : new double[]{0, 45, -45}) m.b(3.8, 7.9, 13.6, 12.2, 9.3, 14, LIGHT).rot('z', a, 8, 8.6, 13.8);
        m.b(7.3, 4.4, 13.58, 8.7, 12.8, 13.98, LIGHT);
        m.cyl('z', 8, 8.6, 14, 14.9, 1.3, LEDC);
        // on top: the terminals and a lamp
        m.b(5, 13.6, 5.8, 11, 15.4, 9.2, GREYP);
        for (double x : new double[]{5.8, 7.6, 9.4}) {
            m.b(x, 15.4, 7, x + 0.9, 17.6, 7.9, new Mat(Kind.COIL, 0xE8E2D4));
            m.b(x + 0.15, 17.6, 7.15, x + 0.75, 18.6, 7.75, glow(0x8FE8FF));
        }
        m.b(12.6, 4, 12, 15.4, 10, 14.6, YELLOWP).paint("south", (im, w, h) -> {
            rect(im, 1, 1, w - 2, 4, 0xF6F6F2);
            px(im, 2, 3, RED);
            px(im, 3, 2, RED);
            rect(im, 1, 7, 2, 2, 0x2FB34A);
            rect(im, 1, 10, w - 2, 1, 0x26262A);
        });
        m.cyl('y', 2.6, 13, 1.6, 9, 1.1, COPPER);
        m.b(2, 8.6, 6, 3.2, 9.8, 13.6, COPPER);
        return m;
    }

    private static Model heart() {
        Model m = new Model();
        int[][] rows = {{7, 9}, {6, 10}, {5, 11}, {4, 12}, {3, 13}, {2, 14}, {1, 15}, {1, 15}, {1, 15}, {1, 15}};
        Mat c = glow(0xFF3B4E), side = paint(0xE0263A);
        for (int i = 0; i < rows.length; i++) {
            m.b(rows[i][0], i * 1.3, 5.6, rows[i][1], i * 1.3 + 1.3, 10.4, side);
            if (i > 1) m.b(rows[i][0] + 1.2, i * 1.3, 4.8, rows[i][1] - 1.2, i * 1.3 + 1.3, 11.2, side);
        }
        m.two(1.8, 13, 5.6, 7.2, 14.3, 10.4, side);
        m.two(2.8, 14.3, 5.6, 6.2, 15.4, 10.4, side);
        m.two(2.8, 13, 4.8, 6.2, 14.25, 11.2, side);
        m.b(3, 10.4, 11.2, 5, 13, 11.5, c);
        m.b(5, 11.7, 11.2, 6.2, 13, 11.45, c);
        m.b(11, 10.4, 4.5, 13, 13, 4.8, c);
        return m;
    }

    private static Model camera() {
        Model m = new Model();
        m.b(5.4, 0, 4.4, 10.6, 1, 9.6, DARK);
        m.b(7, 1, 6, 9, 6, 8, STEEL);
        m.cyl('x', 6.4, 7, 6.4, 9.6, 1.5, DARK);
        m.b(4.4, 7, 2, 11.6, 11.6, 13, WHITEP).paint("east west", band(0.6, 0.8, RED)).paint("north", (im, w, h) -> rect(im, 3, 3, w - 6, 3, 0x2A2D33));
        m.b(3.9, 11.6, 1.4, 12.1, 12.4, 15, GREYP);
        m.b(4.8, 7.4, 13, 11.2, 11.4, 13.5, BLACKP);
        m.cyl('z', 8, 9.4, 13.5, 14.6, 1.9, DARK);
        m.cyl('z', 8, 9.4, 14.6, 14.8, 1.4, LENS);
        m.b(10, 7.8, 13.5, 10.8, 8.6, 13.8, LEDR);
        return m;
    }

    private static Model petDrone(int rgb) {
        Model m = new Model();
        drone(m, paint(rgb), WHITEP, 5.4, 2.9, 0);
        m.b(5.7, 5.8, 11.4, 10.3, 8, 11.8, BLACKP).tex("south", "robot_face").lit();
        m.b(7.2, 4, 7.2, 8.8, 4.8, 8.8, glow(mix(rgb, 0xFFFFFF, 0.3)));
        m.two(5.4, 3.6, 5.6, 6, 5.4, 6.2, STEEL);
        m.two(5.4, 3.6, 9.8, 6, 5.4, 10.4, STEEL);
        m.b(7.7, 9.3, 7.7, 8.3, 11, 8.3, STEEL);
        m.b(7.4, 11, 7.4, 8.6, 11.8, 8.6, LEDC);
        return m;
    }

    private static Model guardDrone() {
        Model m = new Model();
        drone(m, metal(0x2E3138), REDP, 6, 4.2, 1.6);
        m.b(5.6, 6.6, 11.4, 10.4, 8.6, 11.9, BLACKP);
        m.b(6.2, 7.1, 11.9, 9.8, 8, 12.1, LEDR);
        m.b(6.8, 3.4, 5.6, 9.2, 5.4, 10.4, GREYP);
        m.two(6.6, 3.6, 10.4, 7.4, 4.4, 15.4, BLACKP);
        m.two(6.5, 3.5, 14.6, 7.5, 4.5, 15.6, STEEL);
        m.two(4.4, 6.4, 5.4, 5.2, 8.6, 10.6, HAZ);
        return m;
    }

    private static Model backpack() {
        Model m = new Model();
        Mat canvas = new Mat(Kind.CLOTH, 0x8E6238), leather = new Mat(Kind.CLOTH, 0x4E3322);
        m.b(3, 0, 5, 13, 11, 11, canvas);
        m.b(3.4, 11, 5.4, 12.6, 12.2, 10.6, leather);
        m.b(4.4, 1.4, 11, 11.6, 7.6, 12.6, canvas).paint("south", (im, w, h) -> {
            outline(im, 0, 0, w, h, 0x5E3F24);
            big("$", 0xFFD45E, 0).on(im, w, h);
        });
        m.b(4.2, 7.6, 10.9, 11.8, 8.8, 12.8, leather);
        m.two(1.4, 1, 6, 3, 7, 10, canvas);
        m.two(1.2, 7, 5.8, 3, 7.8, 10.2, leather);
        m.two(4.6, 0.6, 11, 5.4, 11, 11.3, leather);
        m.two(4.7, 8.9, 11.2, 5.3, 9.7, 11.6, BRASS);
        m.two(4, 1, 4.3, 5.6, 11.6, 5, leather);
        m.b(6.8, 12.2, 5.8, 9.2, 13.2, 6.6, leather);
        bundle(m, 3.8, 11.6, 5.8, 0.65);
        m.b(7.2, 12, 6.6, 9.8, 15.4, 7.6, new Mat(Kind.PAPER, 0x5FA95A)).rot('z', 22.5, 8.4, 12, 7).paint("north south", (im, w, h) -> {
            outline(im, 0, 0, w, h, 0x2F7436);
            rect(im, w / 2 - 1, 2, 2, h - 4, 0xBFE3B6);
        });
        m.b(9.2, 12, 8, 11.8, 14.8, 9, new Mat(Kind.PAPER, 0x6DB866)).rot('z', -22.5, 10.4, 12, 8.4).paint("north south", (im, w, h) -> {
            outline(im, 0, 0, w, h, 0x2F7436);
            rect(im, w / 2 - 1, 2, 2, h - 4, 0xBFE3B6);
        });
        return m;
    }

    private static Model controlPanel() {
        Model m = new Model();
        m.cyl('y', 8, 8, 0, 1, 4, BLACKP);
        m.b(6.8, 1, 6.8, 9.2, 11.6, 9.2, IRON);
        m.b(6.6, 4, 9.2, 9.4, 5, 9.6, HAZ);
        m.b(1.8, 11.6, 5, 14.2, 21.4, 9.4, DARK).paint("east west north", rivets());
        m.b(1.4, 21.4, 4.6, 14.6, 22.2, 10.6, REDP);
        m.b(2.8, 14.8, 9.4, 13.2, 20.8, 9.9, BLACKP).paint("south", (im, w, h) -> {
            rect(im, 1, 1, w - 2, h - 2, 0x0B2016);
            text(im, "RL", 2, 2, 0x3BE36A);
            for (int i = 0; i < 4; i++) rect(im, 11 + i * 2, 6 - i, 1, 1 + i, 0x3BE36A);
            rect(im, 2, h - 4, w - 6, 1, 0x1E7A44);
        }).lit();
        m.b(3, 12.4, 9.4, 5, 14, 10, LEDR);
        m.b(5.8, 12.4, 9.4, 7.8, 14, 10, LEDG);
        m.b(8.6, 12.4, 9.4, 10.6, 14, 10, glow(YELLOW));
        m.b(11.4, 12.2, 9.4, 13, 14.2, 9.7, CHROME);
        m.b(12, 12.8, 9.7, 12.4, 13.6, 11, REDP);
        m.b(7.2, 22.2, 6.8, 8.8, 23.4, 8.4, LEDR);
        return m;
    }

    private static Model turret() {
        Model m = new Model();
        m.cyl('y', 8, 8, 0, 1.6, 6.4, DARK);
        m.cyl('y', 8, 8, 1.6, 2.4, 5.4, HAZ);
        m.cyl('y', 8, 8, 2.4, 6.4, 2.8, IRON);
        m.four(2.6, 1.6, 2.6, 4.4, 2.6, 4.4, STEEL);
        m.b(3.6, 6.4, 3.4, 12.4, 7.4, 12, BLACKP);
        m.b(4, 7.4, 3, 12, 12.6, 12, metal(0x4A4F5A)).paint("north", panels(5)).paint("east west", and(panels(8), rivets()));
        m.two(2.2, 6.4, 4.4, 4, 11.4, 10.4, REDP);
        m.b(5, 8.6, 12, 11, 12, 13, DARK);
        m.b(7, 10.8, 13, 9, 11.9, 13.4, LEDR);
        for (double x : new double[]{6, 10}) {
            m.cyl('z', x, 9.6, 13, 20.4, 0.75, IRON);
            m.cyl('z', x, 9.6, 20.4, 22.4, 1.15, BLACKP);
            m.cyl('z', x, 9.6, 13, 15.4, 1.1, STEEL);
        }
        m.b(5.4, 12.6, 4, 10.6, 13.6, 9.6, REDP);
        m.b(12, 7.6, 5, 14.2, 10, 9, metal(0x6E7A4A)).paint("east", (im, w, h) -> {
            for (int x = 1; x < w - 1; x += 2) {
                rect(im, x, 1, 1, h - 2, GOLD);
                px(im, x, 1, 0xFF8A40);
            }
        });
        m.b(9.6, 13.6, 4.6, 10, 16.4, 5, STEEL);
        m.b(6.8, 13.6, 6, 9.2, 15, 8.4, LEDR);
        return m;
    }

    private static Model tires() {
        Model m = new Model();
        double[][] at = {{8, 8}, {7.6, 8.3}, {8.3, 7.7}, {7.9, 8.1}};
        for (int i = 0; i < 4; i++) {
            double y = i * 3.3;
            m.cyl('y', at[i][0], at[i][1], y, y + 0.7, 5.8, TIRE);
            m.cyl('y', at[i][0], at[i][1], y + 0.7, y + 2.5, 6.6, TIRE);
            m.cyl('y', at[i][0], at[i][1], y + 2.5, y + 3.2, 5.8, TIRE);
        }
        m.cyl('y', 7.9, 8.1, 13, 13.2, 3.2, STEEL);
        m.cyl('y', 7.9, 8.1, 13.2, 13.35, 1.2, BLACKP);
        return m;
    }

    private static Model pump() {
        Model m = new Model();
        m.b(2.6, 0, 4, 13.4, 1.4, 12, GREYP);
        m.b(4, 1.4, 5, 12, 17, 11, REDP).paint("east west north", band(0.72, 0.8, 0xEEF0F3));
        m.b(4.8, 10.4, 11, 11.2, 15.8, 11.5, BLACKP).paint("south", (im, w, h) -> {
            rect(im, 1, 1, w - 2, 5, 0x0C2A18);
            text(im, "88", 3, 1, 0x3BE36A);
            rect(im, 1, 7, w - 2, 3, 0xEEF0F3);
            rect(im, 2, 8, w - 5, 1, 0x8C929A);
        }).lit();
        m.b(5, 3, 11, 11, 8.6, 11.3, WHITEP).paint("south", (im, w, h) -> FactoryArt.symbol(im, "drop", (w - 8) / 2, (h - 8) / 2, 0xB8BEC6, RED));
        m.b(3.4, 17, 4.4, 12.6, 20, 11.6, WHITEP).paint("south north", words("RL", RED, 0));
        m.b(3.2, 20, 4.2, 12.8, 20.6, 11.8, REDP);
        m.b(12, 8, 6.6, 13, 13, 9.4, BLACKP);
        m.b(13, 9.4, 7.4, 14, 13.4, 8.6, STEEL);
        m.b(12.8, 12.6, 7.4, 13.8, 13.6, 11, STEEL);
        m.b(13.2, 3, 7.7, 13.8, 9.4, 8.3, BLACKP);
        m.b(12, 2.96, 7.68, 13.84, 3.6, 8.32, BLACKP);
        return m;
    }

    private static Model wire() {
        Model m = new Model();
        for (double x : new double[]{0, 14.6}) {
            m.b(x, 0, 7.3, x + 1.4, 11, 8.7, WOOD);
            m.b(x + 0.1, 0.02, 5.4, x + 1.3, 1.2, 10.6, WOOD);
        }
        Mat w = metal(0xB4BAC3);
        for (double y : new double[]{3, 6, 9}) m.b(1.4, y, 7.8, 14.6, y + 0.4, 8.2, w);
        m.b(0.2, 5.7, 7.82, 15.8, 6.1, 8.18, w).rot('z', 22.5, 8, 6, 8);
        m.b(0.2, 5.7, 7.84, 15.8, 6.1, 8.16, w).rot('z', -22.5, 8, 6, 8);
        for (int i = 0; i < 4; i++) for (double y : new double[]{3, 6, 9}) {
            double x = 2.6 + i * 3.2 + (y == 6 ? 1.4 : 0);
            m.b(x, y - 0.8, 7.85, x + 0.3, y + 1.2, 8.15, CHROME).rot('z', 45, x + 0.15, y + 0.2, 8);
            m.b(x, y + 0.05, 7, x + 0.3, y + 0.35, 9, CHROME).rot('y', 22.5, x + 0.15, y, 8);
        }
        return m;
    }

    private static Model trap() {
        Model m = new Model();
        m.b(0.6, 0, 0.6, 15.4, 0.7, 15.4, DARK);
        m.b(1, 0.7, 1, 15, 1, 15, HAZ);
        m.b(2.6, 1, 2.6, 13.4, 1.2, 13.4, IRON);
        for (int x = 0; x < 3; x++) for (int z = 0; z < 3; z++) {
            double a = 3.4 + x * 3.8, b = 3.4 + z * 3.8;
            if (x == 1 && z == 1) continue;
            m.b(a, 1.2, b, a + 1.6, 2, b + 1.6, STEEL);
            m.b(a + 0.4, 2, b + 0.4, a + 1.2, 3.4, b + 1.2, CHROME);
        }
        m.cyl('y', 8, 8, 1.2, 1.9, 1.5, LEDR);
        return m;
    }

    private static Model arrow() {
        Model m = new Model();
        Mat g = glow(0x4CFF7A), d = paint(GREEN);
        m.b(6.4, 9, 6.4, 9.6, 16, 9.6, g);
        m.b(6, 9, 6, 10, 9.8, 10, d);
        m.b(3, 7.4, 3, 13, 9, 13, g);
        m.b(4.4, 5.6, 4.4, 11.6, 7.4, 11.6, g);
        m.b(5.6, 3.8, 5.6, 10.4, 5.6, 10.4, g);
        m.b(6.6, 2, 6.6, 9.4, 3.8, 9.4, g);
        m.b(7.4, 0.4, 7.4, 8.6, 2, 8.6, g);
        return m;
    }

    private static Model bill() {
        Model m = new Model();
        m.b(3, 7.8, 5, 13, 8.2, 11, new Mat(Kind.PAPER, 0x5FA95A)).paint("up down", (im, w, h) -> {
            outline(im, 1, 1, w - 2, h - 2, 0x2F7436);
            rect(im, w / 2 - 4, 2, 9, h - 4, 0x8FCB86);
            FactoryArt.big(im, "$", w / 2 - 2, (h - 7) / 2, 0x2F7436, 1);
        });
        return m;
    }

    /** The cash machine at the gate: a screen, a keypad, the card slot, a banknote coming out, a lit sign on top. */
    private static Model atm() {
        Model m = new Model();
        m.b(1.6, 0, 3.6, 14.4, 1.4, 13, BLACKP);
        m.b(2, 1.4, 4, 14, 19, 11, REDP).paint("east west", and(panels(5), band(0.7, 0.76, 0xEEF0F3)));
        m.b(1.8, 1.4, 11, 3, 19, 13, WHITEP);
        m.b(13, 1.4, 11, 14.2, 19, 13, WHITEP);
        m.b(3, 1.4, 11, 13, 7.4, 12.4, WHITEP).paint("south", (im, w, h) -> {
            FactoryArt.symbol(im, "coin", (w - 8) / 2, (h - 8) / 2, 0xC8CCD2, GOLD);
        });
        m.b(3, 7.4, 11, 13, 8.4, 15, DARK).paint("up", (im, w, h) -> {
            for (int x = 0; x < 3; x++) for (int y = 0; y < 3; y++) px(im, 3 + x * 2, 2 + y * 2, 0xE6EAF0);
            px(im, 10, 2, 0x3BE36A);
            px(im, 10, 4, 0xF2C230);
            px(im, 10, 6, 0xFF4040);
        });
        m.b(3, 8.4, 11, 13, 10, 11.6, DARK);
        m.b(4, 8.8, 11.6, 9, 9.6, 11.8, BLACKP);
        m.b(4.6, 9, 11.6, 8.4, 9.4, 13.4, new Mat(Kind.PAPER, 0x6AAE62));
        m.b(10.2, 8.9, 11.6, 12.2, 9.5, 12, LEDG);
        m.b(3, 10, 11, 13, 16.4, 11.8, BLACKP).paint("south", (im, w, h) -> {
            for (int y = 1; y < h - 1; y++) rect(im, 1, y, w - 2, 1, mix(0x1D5FA8, 0x0C2A50, y / (double) h));
            text(im, "RL", 2, 2, 0xFFFFFF);
            FactoryArt.big(im, "$", w - 7, 2, 0xFFD45E, 1);
            rect(im, 2, 9, w - 8, 1, 0x9FD0FF);
            rect(im, 2, h - 3, 6, 1, 0x3BE36A);
        }).lit();
        m.b(3, 16.4, 11, 13, 19, 13, WHITEP);
        m.b(1.2, 19, 3.6, 14.8, 24.4, 13.6, DARK).paint("south", (im, w, h) -> {
            rect(im, 1, 1, w - 2, h - 2, 0x8E1418);
            outline(im, 1, 1, w - 2, h - 2, GOLD);
            FactoryArt.big(im, "BANK", (w - 23) / 2, (h - 7) / 2, 0xFFE58A, 1);
        }).paint("east west", panels(6)).lit();
        m.b(1.8, 24.4, 4.2, 14.2, 25, 13, REDP);
        return m;
    }

    /** The town hall's clock: a white face in a gold ring, 40 units wide; the hands are models of their own. */
    private static Model clock() {
        Model m = new Model();
        m.cyl('z', 8, 8, 6, 7, 20, BRASS);
        m.b(-9.6, -9.6, 7, 25.6, 25.6, 7.6, WHITEP).paint("south", (im, w, h) -> {
            double c = (w - 1) / 2.0, k = w / 70.0;
            for (int x = 0; x < w; x++) for (int y = 0; y < h; y++) {
                double q = Math.hypot(x - c, y - c) / k;
                px(im, x, y, q > 35 ? 0x3A2F1C : q > 33 ? 0xC99A2E : q > 32 ? 0x3A3A3E : mix(0xFFFDF4, 0xEFE6CF, q / 34));
            }
            for (int i = 0; i < 60; i++) {
                double a = Math.PI * i / 30;
                boolean hour = i % 5 == 0, quarter = i % 15 == 0;
                for (double q = hour ? quarter ? 23 : 25 : 29.5; q <= 31; q += 0.5) for (double s = hour ? quarter ? -1.6 : -0.9 : 0; s <= (hour ? quarter ? 1.6 : 0.9 : 0); s += 0.5)
                    px(im, (int) Math.round(c + (Math.sin(a) * q + Math.cos(a) * s) * k), (int) Math.round(c - (Math.cos(a) * q - Math.sin(a) * s) * k), hour ? 0x26262A : 0x8A8478);
            }
        }).lit();
        for (double[] s : new double[][]{{-12, -12, -8, -8}, {24, -12, 28, -8}, {-12, 24, -8, 28}, {24, 24, 28, 28}}) m.b(s[0], s[1], 5.6, s[2], s[3], 6.4, BRASS);
        return m;
    }

    /** A clock's hand of this length, turning round the model's middle. */
    private static Model hand(double len, double w) {
        Model m = new Model();
        m.b(8 - w / 2, 5, 7.8, 8 + w / 2, 8 + len, 8.2, BLACKP);
        m.b(8 - w * 0.9, 8 + len * 0.62, 7.75, 8 + w * 0.9, 8 + len * 0.82, 8.25, BLACKP);
        m.cyl('z', 8, 8, 7.6, 8.5, 1.5, BRASS);
        return m;
    }

    /** The gold coin in the bank's gable, 32 units wide. */
    private static Model bankCoin() {
        Model m = new Model();
        m.cyl('z', 8, 8, 6, 8, 16, metal(0xC9922A));
        m.cyl('z', 8, 8, 8, 8.6, 14.4, metal(0xF2C64C));
        Mat sign = metal(0xB27A1C);
        for (double y : new double[]{0, 6.8, 13.6}) m.b(2.6, y, 8.5, 13.4, y + 2.4, 9.6, sign);
        m.b(2.6, 9.2, 8.5, 5, 13.6, 9.6, sign);
        m.b(11, 2.4, 8.5, 13.4, 6.8, 9.6, sign);
        m.b(6.9, -2.2, 8.5, 9.1, 18.2, 9.3, sign);
        return m;
    }

    /** The round vault door in the bank, 48 units wide: a steel ring, bolts, a big wheel in brass. */
    private static Model vaultDoor() {
        Model m = new Model();
        m.cyl('z', 8, 8, 2, 4, 22, DARK);
        m.cyl('z', 8, 8, 4, 6, 19.5, STEEL);
        m.cyl('z', 8, 8, 6, 7.4, 15.5, LIGHT);
        m.cyl('z', 8, 8, 7.4, 8.4, 11, IRON);
        for (int i = 0; i < 8; i++) {
            double a = Math.PI * i / 4 + Math.PI / 8, x = 8 + Math.cos(a) * 17.6, y = 8 + Math.sin(a) * 17.6;
            m.cyl('z', x, y, 6, 7.2, 1.4, BRASS);
        }
        for (double a : new double[]{0, 45, -45}) m.b(-0.4, 7.2, 9.6, 16.4, 8.8, 10.8, BRASS).rot('z', a, 8, 8, 10);
        m.b(7.2, -0.4, 9.55, 8.8, 16.4, 10.75, BRASS);
        m.cyl('z', 8, 8, 8.4, 12, 2.6, metal(0xF2C64C));
        // the hinges and the keypad
        m.b(-15.5, 15, 4, -9, 20, 7, IRON);
        m.b(-15.5, -4, 4, -9, 1, 7, IRON);
        m.b(20, 3, 6, 24.5, 13, 7.6, BLACKP).paint("south", (im, w, h) -> {
            rect(im, 1, 1, w - 2, 4, 0x3BE36A);
            for (int x = 1; x < w - 1; x += 3) for (int y = 7; y < h - 2; y += 3) rect(im, x, y, 2, 2, 0xD0D4DA);
        }).lit();
        return m;
    }

    /** The turbo: a pillar with a big red button under a yellow frame, a dial and two flames' worth of pipes. */
    private static Model turbo() {
        Model m = new Model();
        m.b(1, 0, 1, 15, 1.6, 15, HAZ).paint("up", (im, w, h) -> rect(im, 0, 0, w, h, 0x3B3F48));
        m.b(2.6, 1.6, 2.6, 13.4, 10, 13.4, metal(0x565D68)).paint("east west north", and(panels(7), rivets()));
        m.b(4, 3, 13.4, 12, 8.6, 14, BLACKP).paint("south", (im, w, h) -> {
            // a dial from green to red
            for (int a = 0; a <= 24; a++) {
                double q = Math.PI * a / 24;
                int c = a < 9 ? 0xE0262B : a < 16 ? 0xF2C230 : 0x2FB34A;
                px(im, w / 2 + (int) Math.round(Math.cos(q) * 6), h - 3 - (int) Math.round(Math.sin(q) * 6), c);
            }
            for (int i = 0; i < 5; i++) px(im, w / 2 + i, h - 3 - i, 0xFFFFFF);
            rect(im, w / 2 - 1, h - 3, 2, 2, 0xC8CCD2);
        }).lit();
        m.b(1.8, 10, 1.8, 14.2, 11.4, 14.2, YELLOWP);
        m.cyl('y', 8, 8, 11.4, 12.4, 4.8, BLACKP);
        m.cyl('y', 8, 8, 12.4, 14, 4, REDP);
        m.cyl('y', 8, 8, 14, 15, 3.4, glow(0xFF2A2A));
        for (double x : new double[]{2.2, 12.6}) {
            m.cyl('y', x + 0.6, 1.6, 1.6, 13, 1.1, CHROME);
            m.cyl('y', x + 0.6, 1.6, 13, 14, 1.4, BLACKP);
        }
        m.b(3, 15.6, 1.4, 13, 22.4, 2.4, DARK).paint("south", (im, w, h) -> {
            rect(im, 1, 1, w - 2, h - 2, 0x18181C);
            outline(im, 1, 1, w - 2, h - 2, YELLOW);
            FactoryArt.symbol(im, "bolt", (w - 8) / 2, (h - 8) / 2, 0x6A4E08, 0xFFE24A);
        }).lit();
        m.two(3.6, 11.4, 1.5, 4.6, 15.6, 2.3, STEEL);
        return m;
    }

    // ---------------------------------------------------------------- guns (the barrel points to +x, the grip hangs down)

    private static final Mat GUN = metal(0x565B66), GUND = new Mat(Kind.PLASTIC, 0x2B2E35);

    private static Model gun(double gx, double gy) {
        Model m = new Model();
        m.grip = new double[]{gx, gy};
        return m;
    }

    private static Model pistol() {
        Model m = gun(4, 2.6);
        m.b(2, 5.5, 7, 13, 8.5, 9, LIGHT).paint("north south", (im, w, h) -> {
            for (int x = 1; x < 6; x += 2) rect(im, x, 1, 1, h - 2, 0x4A4F58);
            rect(im, 9, 1, 5, 2, 0x2A2D33);
            rect(im, 8, h - 2, w - 9, 1, RED);
        });
        m.b(3, 4.5, 7.1, 13, 5.5, 8.9, GUND);
        m.b(13, 6.2, 7.4, 13.8, 7.8, 8.6, BLACKP).paint("east", (im, w, h) -> rect(im, 0, 0, w, h, 0x08080A));
        m.b(2.6, 0.3, 7, 5.6, 4.6, 9, GRIP).rot('z', -7.5, 4, 4.5, 8);
        m.b(2, -0.4, 6.9, 5.4, 0.4, 9.1, GUND).rot('z', -7.5, 4, 4.5, 8);
        m.b(5.6, 2.8, 7.6, 8.6, 3.2, 8.4, GUND);
        m.b(8.2, 3.2, 7.6, 8.6, 4.5, 8.4, GUND);
        m.b(6.5, 3.2, 7.8, 7, 4.5, 8.2, REDP);
        m.b(12, 8.5, 7.7, 12.6, 9.1, 8.3, LEDG);
        m.b(2.4, 8.5, 7.2, 3.2, 9.1, 8.8, GUND);
        m.b(1.5, 7, 7.6, 2, 8.4, 8.4, STEEL);
        return m;
    }

    private static Model rifle() {
        Model m = gun(3.4, 2.8);
        m.b(-4.6, 2, 6.9, -4, 7, 9.1, GRIP);
        m.b(-4, 2.6, 7.1, 0, 6.5, 8.9, GUND).paint("north south", (im, w, h) -> rect(im, 2, 3, w - 4, 2, 0x15161A));
        m.b(0, 5, 7.4, 1.5, 6.5, 8.6, STEEL);
        m.b(1.5, 4.5, 7, 10.5, 8, 9, GUN).paint("north south", (im, w, h) -> {
            rect(im, 1, h - 2, w - 2, 1, RED);
            rect(im, 8, 2, 6, 2, 0x22242A);
        });
        m.b(10.5, 4.8, 6.9, 17, 7.6, 9.1, GUND).paint("north south up down", (im, w, h) -> {
            for (int x = 2; x < w - 1; x += 3) rect(im, x, h / 2 - 1, 2, 2, 0x0E0F12);
        });
        m.b(1.8, 8, 7.5, 16.6, 8.5, 8.5, STEEL);
        m.b(17, 5.6, 7.5, 21, 6.7, 8.5, GUN);
        m.b(21, 5.2, 7.2, 23.4, 7.1, 8.8, BLACKP);
        m.b(16, 8.5, 7.7, 16.6, 10, 8.3, STEEL);
        m.b(6, 0.8, 7.3, 8.6, 4.6, 8.7, IRON).rot('z', 7.5, 7, 4.5, 8);
        m.b(6.6, -1.6, 7.35, 9.2, 1.2, 8.65, IRON).rot('z', 22.5, 7.8, 1, 8);
        m.b(2.5, 0.8, 7.2, 4.6, 4.6, 8.8, GRIP).rot('z', -7.5, 3.5, 4.5, 8);
        m.b(4.5, 3.2, 7.6, 6.4, 3.6, 8.4, GUND);
        m.b(5, 3.6, 7.8, 5.4, 4.5, 8.2, REDP);
        m.b(4, 8.5, 7.5, 5, 9.1, 8.5, GUND);
        m.b(7.6, 8.5, 7.5, 8.6, 9.1, 8.5, GUND);
        m.b(3, 9.1, 7.2, 10, 10.9, 8.8, GUND);
        m.b(10, 8.9, 7, 11, 11.1, 9, GUN).paint("east", (im, w, h) -> rect(im, 1, 1, w - 2, h - 2, 0x46B4FF));
        m.b(2.9, 9.3, 7.4, 3, 10.7, 8.6, LEDR);
        return m;
    }

    private static Model smg() {
        Model m = gun(2.4, 2.8);
        m.b(-2.4, 5.6, 7.4, 0.5, 6.4, 8.6, STEEL);
        m.b(-3, 3, 7.1, -2.4, 6.8, 8.9, GRIP);
        m.b(0.5, 4.5, 7, 9, 7.8, 9, GUN).paint("north south", (im, w, h) -> {
            rect(im, 1, h - 2, w - 2, 1, RED);
            rect(im, 6, 1, 6, 2, 0x22242A);
        });
        m.b(9, 5.1, 7.2, 11, 7.2, 8.8, GUND);
        m.cyl('x', 6.1, 8, 11, 16, 1.25, BLACKP);
        m.cyl('x', 6.1, 8, 12, 12.5, 1.35, REDP);
        m.b(1.5, 0.8, 7.2, 3.5, 4.6, 8.8, GRIP).rot('z', -7.5, 2.5, 4.5, 8);
        m.b(4.6, -2, 7.4, 6.4, 4.5, 8.6, IRON).paint("north south", (im, w, h) -> {
            for (int y = 2; y < h; y += 3) rect(im, 1, y, 1, 1, 0xF2C230);
        });
        m.b(8, 2.2, 7.4, 9.4, 4.5, 8.6, GRIP);
        m.b(3.5, 3.2, 7.6, 4.6, 3.6, 8.4, GUND);
        m.b(3.8, 3.6, 7.8, 4.2, 4.5, 8.2, REDP);
        m.b(1.4, 7.8, 7.5, 8, 8.3, 8.5, STEEL);
        m.b(3, 8.3, 7.2, 5.6, 9.9, 8.8, GUND).paint("east west", (im, w, h) -> rect(im, 1, 1, w - 2, h - 2, 0xFF5050));
        return m;
    }

    private static Model shotgun() {
        Model m = gun(2.4, 2.8);
        Mat wood = new Mat(Kind.WOOD, 0x9A5A2E);
        m.b(-5, 2.6, 7.1, 1, 6.4, 8.9, wood).rot('z', 7.5, 1, 6, 8);
        m.b(-5.7, 2.2, 7, -5, 6.8, 9, GRIP).rot('z', 7.5, 1, 6, 8);
        m.b(1, 4.5, 7, 7, 8, 9, GUN).paint("north south", (im, w, h) -> {
            for (int x = 1; x < 9; x += 3) {
                rect(im, x, 2, 2, 3, RED);
                rect(im, x, 5, 2, 1, 0xF2C230);
            }
        });
        m.cyl('x', 7, 8, 7, 21, 0.95, GUN);
        m.cyl('x', 5.2, 8, 7, 18.4, 0.8, STEEL);
        m.b(17.4, 4.6, 7.2, 18, 7.8, 8.8, GUND);
        m.b(10, 4, 6.8, 14.6, 6.2, 9.2, wood).paint("north south", (im, w, h) -> {
            for (int x = 1; x < w; x += 2) rect(im, x, 0, 1, h, 0x6E3C1C);
        });
        m.cyl('x', 7, 8, 21, 21.2, 0.6, BLACKP);
        m.b(1.5, 0.8, 7.2, 3.5, 4.6, 8.8, wood).rot('z', -7.5, 2.5, 4.5, 8);
        m.b(3.5, 3.2, 7.6, 5.2, 3.6, 8.4, GUND);
        m.b(4, 3.6, 7.8, 4.4, 4.5, 8.2, REDP);
        m.b(19.8, 7.9, 7.8, 20.4, 8.6, 8.2, LEDG);
        return m;
    }

    private static Model sniper() {
        Model m = gun(2, 2.8);
        Mat green = paint(0x59664A);
        m.b(-6, 2.4, 7.1, -1, 6.5, 8.9, green).paint("north south", (im, w, h) -> rect(im, 3, 4, w - 6, 3, 0x22241E));
        m.b(-6.6, 2, 6.9, -6, 7, 9.1, GRIP);
        m.b(-4.6, 6.5, 7.3, -1.4, 7.4, 8.7, GRIP);
        m.b(-1, 4.5, 7, 9, 7.6, 9, green).paint("north south", (im, w, h) -> rect(im, 9, 1, 6, 2, 0x22242A));
        m.b(9, 4.7, 7.1, 14, 7, 8.9, green);
        m.cyl('x', 6, 8, 14, 25, 0.65, GUN);
        m.b(25, 5, 7.2, 27.6, 7, 8.8, BLACKP).paint("north south", (im, w, h) -> {
            rect(im, 1, 1, 1, h - 2, 0x5A6068);
            rect(im, 3, 1, 1, h - 2, 0x5A6068);
        });
        for (double z : new double[]{7.1, 8.5}) m.b(12.6, 0.4, z, 13.1, 5, z + 0.4, STEEL).rot('x', z < 8 ? 22.5 : -22.5, 12.8, 5, z);
        m.b(1, 0.8, 7.2, 3.1, 4.6, 8.8, GRIP).rot('z', -7.5, 2, 4.5, 8);
        m.b(4.4, 2, 7.4, 6.8, 4.5, 8.6, IRON);
        m.b(3, 3.2, 7.6, 4.4, 3.6, 8.4, GUND);
        m.b(3.4, 3.6, 7.8, 3.8, 4.5, 8.2, REDP);
        m.b(0.6, 6.6, 9, 1.2, 7.2, 10.6, STEEL);
        m.b(1, 7.6, 7.5, 1.8, 8.6, 8.5, GUND);
        m.b(7, 7.6, 7.5, 7.8, 8.6, 8.5, GUND);
        m.cyl('x', 9.6, 8, -0.6, 9.6, 1, GUND);
        m.cyl('x', 9.6, 8, 9.6, 11.6, 1.45, GUND);
        m.cyl('x', 9.6, 8, -1.8, -0.6, 1.3, GUND);
        m.cyl('x', 9.6, 8, 11.6, 11.75, 1.15, glow(0x46B4FF));
        m.b(4, 10.4, 7.6, 5, 11.3, 8.4, STEEL);
        return m;
    }

    private static Model laser() {
        Model m = gun(4.2, 2.8);
        m.b(3.2, 0, 7.1, 5.4, 5, 8.9, GRIP).rot('z', -7.5, 4.2, 5, 8);
        m.b(-1, 5, 7.1, 1, 8, 8.9, GUND);
        m.b(1, 4.5, 6.5, 12, 8.5, 9.5, WHITEP).paint("north south", (im, w, h) -> {
            rect(im, 0, h - 3, w, 2, RED);
            rect(im, 12, 2, 7, 2, CYAN);
            rect(im, 3, 2, 6, 1, 0x9AA0A8);
        });
        m.b(3.2, 8.5, 7.1, 8.8, 10.2, 8.9, LEDC).tex(ALL, "core");
        m.b(2.6, 8.4, 6.9, 3.2, 10.4, 9.1, STEEL);
        m.b(8.8, 8.4, 6.9, 9.4, 10.4, 9.1, STEEL);
        m.cyl('x', 6.5, 8, 12, 13, 1.9, STEEL);
        m.cyl('x', 6.5, 8, 13, 18, 0.7, LEDC);
        for (double x : new double[]{14, 15.6, 17.2}) m.cyl('x', 6.5, 8, x, x + 0.6, 1.5, STEEL);
        m.b(5.5, 3, 7.6, 8.5, 3.4, 8.4, GUND);
        m.b(8.1, 3.4, 7.6, 8.5, 4.5, 8.4, GUND);
        m.b(6.4, 3.4, 7.8, 6.9, 4.5, 8.2, LEDC);
        return m;
    }

    // ---------------------------------------------------------------- all of them

    private static Map<String, Baked> cache;

    /** Every model by its id, painted once. */
    static synchronized Map<String, Baked> all() {
        if (cache != null) return cache;
        Map<String, Model> m = new LinkedHashMap<>();
        for (int t = 0; t < 10; t++) {
            m.put("rf_dropper_" + t, dropper(t));
            m.put("rf_prod_" + t, product(t));
        }
        for (int k = 0; k < 4; k++) m.put("rf_upg_" + k, upgrader(k));
        m.put("rf_collector", collector());
        m.put("rf_vault", vault());
        m.put("rf_cash", cashStack());
        m.put("rf_robot", robot(0xE6E8EB, RED));
        for (int c = 0; c < PLOT_RGB.length; c++) {
            m.put("rf_robot_c" + c, robot(PLOT_RGB[c], scale(PLOT_RGB[c], 0.55)));
            m.put("rf_pet_c" + c, petDrone(PLOT_RGB[c]));
        }
        m.put("rf_pet_gold", petDrone(0xF2C64C));
        m.put("rf_truck", truck(false));
        m.put("rf_truck_armored", truck(true));
        m.put("rf_car_red", saloon(paint(0xD02A30), STEEL));
        m.put("rf_car_blue", saloon(paint(0x2F66C8), STEEL));
        m.put("rf_car_white", saloon(WHITEP, STEEL));
        m.put("rf_car_police", policeCar());
        m.put("rf_car_escort", escortCar());
        m.put("rf_car_junker", junker());
        m.put("rf_car_van", van());
        m.put("rf_car_super", supercar());
        m.put("rf_forklift", forklift());
        m.put("rf_heli", heli());
        m.put("rf_rocket", rocket());
        m.put("rf_meteor", meteor());
        m.put("rf_turbine", turbine());
        m.put("rf_heart", heart());
        m.put("rf_camera", camera());
        m.put("rf_guard_drone", guardDrone());
        m.put("rf_backpack", backpack());
        m.put("rf_panel", controlPanel());
        m.put("rf_turret", turret());
        m.put("rf_tires", tires());
        m.put("rf_pump", pump());
        m.put("rf_wire", wire());
        m.put("rf_trap", trap());
        m.put("rf_arrow", arrow());
        m.put("rf_bill", bill());
        m.put("rf_atm", atm());
        m.put("rf_turbo", turbo());
        m.put("rf_clock", clock());
        m.put("rf_clock_h", hand(9.5, 1.5));
        m.put("rf_clock_m", hand(15, 1));
        m.put("rf_bank_coin", bankCoin());
        m.put("rf_vaultdoor", vaultDoor());
        m.put("rf_pistol", pistol());
        m.put("rf_rifle", rifle());
        m.put("rf_smg", smg());
        m.put("rf_shotgun", shotgun());
        m.put("rf_sniper", sniper());
        m.put("rf_laser", laser());
        Map<String, Baked> out = new LinkedHashMap<>();
        m.forEach((id, model) -> out.put(id, model.bake(id)));
        return cache = out;
    }
}
