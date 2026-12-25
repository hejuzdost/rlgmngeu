package eu.theredline.core;

import java.awt.image.BufferedImage;
import java.util.Map;

/** The pictures on the big cards of {@link MenuLook}: the pack's icons twice as big and a few drawn for the menus. */
final class MenuArt {
    private MenuArt() {}

    /** A picture for a card's window of w x h pixels, null when there is none. */
    static BufferedImage picture(String art, int w, int h, Map<String, BufferedImage> icons) {
        return switch (art) {
            case "@flag_cs" -> flag(w, h, true);
            case "@flag_en" -> flag(w, h, false);
            case "@play" -> play();
            case "@eye" -> eye();
            case "@bed1" -> team(icons.get("g_bw"), 1, 0xFFFFFFFF);
            case "@bed2" -> team(icons.get("g_bw"), 2, 0xFFFFFFFF);
            case "@bed4" -> team(icons.get("g_bw"), 4, 0xFFFFFFFF);
            case "@easy" -> course(w, h, false);
            case "@hard" -> course(w, h, true);
            case "@vip" -> twice(green(icons.get("lobby_vip")));
            case "@police" -> police();
            case "@any" -> question();
            default -> twice(icons.get(art));
        };
    }

    private static BufferedImage empty(int w, int h) {
        return new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
    }

    private static void rect(BufferedImage i, int x, int y, int w, int h, int c) {
        CompassArt.rect(i, x, y, w, h, c);
    }

    private static BufferedImage twice(BufferedImage s) {
        if (s == null) return null;
        // without the empty rows above and below: the windows are not much higher than the picture
        int a = 0, b = s.getHeight();
        while (a < b && clear(s, a)) a++;
        while (b > a && clear(s, b - 1)) b--;
        boolean small = (b - a) * 2 > 25;
        if (small) return s.getSubimage(0, a, s.getWidth(), b - a).getHeight() * 2 > 32 ? s : big(s, a, b);
        return big(s, a, b);
    }

    private static BufferedImage big(BufferedImage s, int a, int b) {
        BufferedImage o = empty(s.getWidth() * 2, (b - a) * 2);
        for (int y = 0; y < o.getHeight(); y++) for (int x = 0; x < o.getWidth(); x++) o.setRGB(x, y, s.getRGB(x / 2, a + y / 2));
        return o;
    }

    private static boolean clear(BufferedImage s, int y) {
        for (int x = 0; x < s.getWidth(); x++) if ((s.getRGB(x, y) >>> 24) > 127) return false;
        return true;
    }

    /** The same picture in greens (the crown of VIP next to the gold one of VIP+). */
    private static BufferedImage green(BufferedImage s) {
        if (s == null) return null;
        BufferedImage o = empty(s.getWidth(), s.getHeight());
        for (int y = 0; y < s.getHeight(); y++) for (int x = 0; x < s.getWidth(); x++) {
            int c = s.getRGB(x, y), r = c >> 16 & 255, g = c >> 8 & 255, b = c & 255;
            if ((c >>> 24) < 128) continue;
            // only the golden parts change
            boolean gold = r > 90 && r > b * 1.5 && g > b * 1.2;
            o.setRGB(x, y, gold ? 0xFF000000 | (int) (g * 0.42) << 16 | Math.min(255, (int) (r * 0.95)) << 8 | (int) (g * 0.5) : c | 0xFF000000);
        }
        return o;
    }

    private static BufferedImage flag(int w, int h, boolean cs) {
        BufferedImage i = empty(w, h);
        for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) {
            double u = (x + 0.5) / w, v = (y + 0.5) / h;
            int c;
            if (cs) c = u < 0.5 - Math.abs(v - 0.5) ? 0xFF17499A : v < 0.5 ? 0xFFF2F2F2 : 0xFFD7141A;
            else {
                double cx = Math.abs(x + 0.5 - w / 2.0), cy = Math.abs(y + 0.5 - h / 2.0), d = Math.min(Math.abs(u - v), Math.abs(u + v - 1)) * h;
                c = cx < 4 || cy < 4 ? 0xFFC8102E : cx < 7 || cy < 7 ? 0xFFF2F2F2 : d < 1.8 ? 0xFFC8102E : d < 5 ? 0xFFF2F2F2 : 0xFF1B2A78;
            }
            // folds, as if it moved in the wind
            double fold = Math.sin(x / 7.0 + y / 30.0);
            i.setRGB(x, y, fold > 0.75 ? CompassArt.mix(c, 0xFFFFFFFF, 0.14) : fold < -0.6 ? CompassArt.mix(c, 0xFF000000, 0.18) : c);
        }
        return i;
    }

    private static BufferedImage play() {
        BufferedImage i = empty(22, 22);
        for (int x = 0; x < 19; x++) {
            int half = 10 - (x + 1) / 2;
            rect(i, x + 2, 11 - half, 1, 2 * half, 0xFF0A3A18);
            rect(i, x + 1, 10 - half, 1, 2 * half, 0xFFD8F6DC);
            rect(i, x + 1, 10 - half, 1, half, 0xFFFFFFFF);
        }
        return i;
    }

    private static BufferedImage eye() {
        BufferedImage i = empty(32, 20);
        for (int x = 0; x < 32; x++) {
            int half = (int) Math.round(9 * Math.sin((x + 0.5) / 32 * Math.PI));
            rect(i, x, 10 - half, 1, 2 * half, 0xFF10203A);
            if (half > 1) rect(i, x, 11 - half, 1, 2 * half - 2, 0xFFF4F8FF);
        }
        CompassArt.ball(i, 16, 10, 7, 0xFF7AC0FF, 0xFF3A84E0, 0xFF1E4A98);
        CompassArt.ball(i, 16, 10, 3.4, 0xFF10182A, 0xFF10182A, 0xFF10182A);
        rect(i, 13, 6, 3, 3, 0xFFFFFFFF);
        return i;
    }

    /** A bed and as many people as there are in a team. */
    private static BufferedImage team(BufferedImage bed, int n, int c) {
        BufferedImage i = empty(50, 23);
        BufferedImage b = twice(bed);
        if (b != null) for (int y = 0; y < b.getHeight() && y < 23; y++) for (int x = 0; x < b.getWidth(); x++) if ((b.getRGB(x, y) >>> 24) > 127 && x + (50 - 32) / 2 < 50) i.setRGB(x + 9, Math.min(22, y + Math.max(0, 23 - b.getHeight())), b.getRGB(x, y));
        int w = n * 6 - 1, x0 = (50 - w) / 2;
        for (int k = 0; k < n; k++) {
            int x = x0 + k * 6;
            rect(i, x, 0, 5, 7, 0xFF140C12);
            rect(i, x + 1, 1, 3, 2, 0xFFF0C8A0);
            rect(i, x + 1, 3, 3, 3, c);
        }
        return i;
    }

    /** Blocks to jump over: over a meadow, or over lava. */
    private static BufferedImage course(int w, int h, boolean hard) {
        BufferedImage i = empty(w, h);
        for (int y = 0; y < h; y++) rect(i, 0, y, w, 1, hard ? CompassArt.mix(0xFF2A0A12, 0xFFB03018, y * 5 / h / 4.0) : CompassArt.mix(0xFF4AA0F0, 0xFFC8ECFF, y * 5 / h / 4.0));
        for (int x = 0; x < w; x++) {
            int g = h - 4 - (int) Math.round(1.3 * Math.sin(x / (hard ? 2.4 : 6.0)));
            rect(i, x, g, 1, h - g, hard ? 0xFFFF7A1A : 0xFF4AA84A);
            CompassArt.px(i, x, g, hard ? 0xFFFFE24A : 0xFF9BF08A);
        }
        int[][] steps = hard ? new int[][]{{3, 16, 5}, {17, 12, 4}, {30, 15, 3}, {42, 9, 4}, {56, 6, 7}} : new int[][]{{3, 16, 11}, {19, 13, 11}, {35, 11, 11}, {51, 8, 14}};
        for (int[] s : steps) {
            rect(i, s[0], s[1], s[2], 3, hard ? 0xFF3A3440 : 0xFF8A5A30);
            rect(i, s[0], s[1], s[2], 1, hard ? 0xFF8A8494 : 0xFF6BD84A);
        }
        // the goal and somebody on the way to it
        int[] last = steps[steps.length - 1];
        rect(i, last[0] + last[2] - 2, last[1] - 7, 1, 7, 0xFFF0F0F0);
        rect(i, last[0] + last[2] - 6, last[1] - 7, 4, 3, hard ? 0xFFFFE24A : 0xFFE8424E);
        int px = hard ? 24 : 30, py = hard ? 3 : 2;
        rect(i, px, py, 3, 3, 0xFFF0C8A0);
        rect(i, px, py + 3, 3, 3, 0xFFFFFFFF);
        rect(i, px - 1, py + 6, 2, 2, 0xFF283048);
        rect(i, px + 2, py + 5, 2, 2, 0xFF283048);
        return i;
    }

    /** A police badge. */
    private static BufferedImage police() {
        BufferedImage i = empty(20, 20);
        for (int y = 0; y < 20; y++) {
            int half = y < 3 ? 6 + y : y < 11 ? 9 : 9 - (y - 10);
            rect(i, 10 - half, y, 2 * half, 1, 0xFF14284A);
            if (y > 0 && half > 1 && y < 18) rect(i, 11 - half, y, 2 * half - 2, 1, y < 9 ? 0xFFFFE27A : 0xFFE0A828);
        }
        int[] star = {1, 1, 2, 7, 5, 4, 5, 3};
        for (int k = 0; k < star.length; k++) rect(i, 10 - star[k], 4 + k, 2 * star[k], 1, 0xFF2A5AC0);
        return i;
    }

    private static BufferedImage question() {
        BufferedImage i = empty(14, 18);
        String[] g = {".####.", "##..##", "....##", "...##.", "..##..", "..##..", "......", "..##.."};
        for (int pass = 0; pass < 2; pass++) for (int y = 0; y < g.length; y++) for (int x = 0; x < 6; x++) if (g[y].charAt(x) == '#') rect(i, x * 2 + (pass == 0 ? 2 : 1), y * 2 + (pass == 0 ? 2 : 1), 2, 2, pass == 0 ? 0xFF14101A : 0xFFFFFFFF);
        return i;
    }
}
