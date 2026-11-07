package eu.theredline.core;

import org.bukkit.entity.Player;

import java.awt.image.BufferedImage;

/**
 * Ranked Duels: one ELO for every ranked mode, shown as a rank - WOOD IV..I, STONE, IRON, GOLD, DIAMOND
 * (IV..I), NETHERITE III..I and MASTER. The first {@link #PLACEMENT} ranked games are placement games
 * (bigger ELO steps, no rank yet: UNRANKED); after that the rank shows after the player's name as an
 * emblem in the badge style - a shield of the rank's block with its roman number (MASTER: purple with R).
 * The ELO itself is only shown to the team.
 */
public final class DuelRank {
    public static final int START = 1000, PLACEMENT = 10;
    /** First glyph of the emblems in the resource pack. */
    public static final char FIRST = '';

    /** A tier: its name, block colours (base, light, dark), the roman number and the ELO where it starts. */
    public record Tier(String name, String number, int from, int base, int light, int dark) {
        public String id() {
            return (name + (number.isEmpty() ? "" : "_" + number)).toLowerCase();
        }

        public String label() {
            return name + (number.isEmpty() ? "" : " " + number);
        }

        public String color() {
            return switch (name) {
                case "WOOD" -> "<#B07A42>";
                case "STONE" -> "<gray>";
                case "IRON" -> "<white>";
                case "GOLD" -> "<gold>";
                case "DIAMOND" -> "<aqua>";
                case "NETHERITE" -> "<#6B5A5A>";
                default -> "<light_purple>";
            };
        }
    }

    public static final Tier[] TIERS;

    static {
        java.util.List<Tier> t = new java.util.ArrayList<>();
        String[] num4 = {"IV", "III", "II", "I"};
        int[][] blocks = {{0xA27A48, 0xC29A62, 0x6E4E2A}, {0x8A8A8A, 0xAAAAAA, 0x5E5E5E}, {0xC8CCD2, 0xEDEFF2, 0x8E949C},
                {0xF0C030, 0xFFE87A, 0xB8860B}, {0x4AE0D8, 0xA8FFF8, 0x1F9C98}};
        String[] names = {"WOOD", "STONE", "IRON", "GOLD", "DIAMOND"};
        int[][] from = {{0, 650, 700, 750}, {800, 850, 900, 950}, {1000, 1050, 1100, 1150}, {1200, 1250, 1300, 1350}, {1400, 1475, 1550, 1625}};
        for (int i = 0; i < names.length; i++)
            for (int j = 0; j < 4; j++) t.add(new Tier(names[i], num4[j], from[i][j], blocks[i][0], blocks[i][1], blocks[i][2]));
        String[] num3 = {"III", "II", "I"};
        int[] nfrom = {1700, 1800, 1900};
        for (int j = 0; j < 3; j++) t.add(new Tier("NETHERITE", num3[j], nfrom[j], 0x4A3F44, 0x6E6066, 0x2A2226));
        t.add(new Tier("MASTER", "", 2000, 0x8E3FD8, 0xC08AFF, 0x5A1F96));
        TIERS = t.toArray(new Tier[0]);
    }

    private DuelRank() {}

    public static Tier of(int elo) {
        Tier best = TIERS[0];
        for (Tier t : TIERS) if (elo >= t.from()) best = t;
        return best;
    }

    public static boolean placed(PlayerData d) {
        return d.rankedGames >= PLACEMENT;
    }

    /** "GOLD II" in its colour, or UNRANKED (with the placement games left). */
    public static String label(Player viewer, PlayerData d) {
        if (!placed(d)) return Lang.t(viewer, "rank.unranked", d.rankedGames, PLACEMENT);
        Tier t = of(d.rankedElo);
        return t.color() + "<bold>" + t.label() + "</bold>";
    }

    public static char glyph(Tier t) {
        for (int i = 0; i < TIERS.length; i++) if (TIERS[i] == t) return (char) (FIRST + i);
        return FIRST;
    }

    /** The emblem after a player's name ("" before the placement games are done or while disguised). */
    public static String emblem(Player p) {
        RedlineCore pl = RedlineCore.get();
        if (pl.disguise().nicked(p)) return "";
        PlayerData d = pl.data(p);
        if (!placed(d)) return "";
        return "<white>" + glyph(of(d.rankedElo)) + "</white>";
    }

    // ---------------------------------------------------------------- the emblem pictures

    private static boolean inShield(int x, int y, double inset) {
        double top = inset, bottom = 15.5 - inset * 1.3, straight = 8.5, cy = y + 0.5;
        if (cy < top || cy > bottom) return false;
        double hw = 7.5 - inset;
        if (cy > straight) {
            double t = (cy - straight) / (bottom - straight);
            hw *= Math.sqrt(Math.max(0, 1 - t * t));
        }
        return Math.abs(x + 0.5 - 8) <= hw;
    }

    private static int argb(int rgb) {
        return 0xFF000000 | rgb;
    }

    /** The block's look inside the shield: planks, stone, ingot blocks, gems, netherite, the master's purple. */
    private static int material(Tier t, int x, int y) {
        int noise = ((x * 7 + y * 13) * 31 + x * y) % 7;
        return switch (t.name()) {
            case "WOOD" -> y % 4 == 3 ? t.dark() : ((x + (y / 4) * 5) % 8 == 0 ? t.dark() : noise < 2 ? t.light() : t.base());
            case "STONE" -> noise == 0 ? t.dark() : noise == 1 ? t.light() : t.base();
            case "IRON", "GOLD" -> (x == 3 || x == 12 || y == 3 || y == 11) ? t.dark() : (x + y) % 9 == 0 ? t.light() : t.base();
            case "DIAMOND" -> (x + y) % 5 == 0 || (x - y + 16) % 5 == 0 ? t.light() : noise == 0 ? t.dark() : t.base();
            case "NETHERITE" -> y % 3 == 0 ? t.dark() : noise < 2 ? t.light() : t.base();
            default -> noise < 2 ? t.light() : t.base();
        };
    }

    /** 3 x 5 pixel letters: I, V and R. */
    private static final String[] I = {"X", "X", "X", "X", "X"};
    private static final String[] V = {"X.X", "X.X", "X.X", "X.X", ".X."};
    private static final String[] R = {"XX.", "X.X", "XX.", "X.X", "X.X"};

    public static BufferedImage image(Tier t) {
        BufferedImage img = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < 16; y++) for (int x = 0; x < 16; x++) {
            if (!inShield(x, y, 0)) continue;
            int c;
            if (!inShield(x, y, 1)) c = 0xFF15101A;
            else if (!inShield(x, y, 2)) c = argb(x + y < 15 ? t.light() : t.dark());
            else c = argb(material(t, x, y));
            img.setRGB(x, y, c);
        }
        // the number (or R for master), white with a dark outline, in the middle
        java.util.List<String[]> letters = new java.util.ArrayList<>();
        String text = t.number().isEmpty() ? "R" : t.number();
        for (char ch : text.toCharArray()) letters.add(ch == 'I' ? I : ch == 'V' ? V : R);
        int width = -1;
        for (String[] l : letters) width += l[0].length() + 1;
        int x0 = 8 - (width + 1) / 2, y0 = 4;
        boolean[][] on = new boolean[16][16];
        int cx = x0;
        for (String[] l : letters) {
            for (int yy = 0; yy < 5; yy++) for (int xx = 0; xx < l[yy].length(); xx++)
                if (l[yy].charAt(xx) == 'X' && cx + xx >= 0 && cx + xx < 16) on[cx + xx][y0 + yy] = true;
            cx += l[0].length() + 1;
        }
        for (int x = 0; x < 16; x++) for (int y = 0; y < 16; y++) {
            if (on[x][y] || (img.getRGB(x, y) >>> 24) == 0) continue;
            boolean edge = false;
            for (int dx = -1; dx <= 1; dx++) for (int dy = -1; dy <= 1; dy++) {
                int nx = x + dx, ny = y + dy;
                if (nx >= 0 && ny >= 0 && nx < 16 && ny < 16 && on[nx][ny]) edge = true;
            }
            if (edge) img.setRGB(x, y, 0xFF15101A);
        }
        for (int x = 0; x < 16; x++) for (int y = 0; y < 16; y++) if (on[x][y]) img.setRGB(x, y, 0xFFFFFFFF);
        return img;
    }

    /** Font providers for every emblem (for minecraft:default). */
    public static String providers() {
        StringBuilder sb = new StringBuilder();
        for (Tier t : TIERS)
            sb.append("{\"type\":\"bitmap\",\"file\":\"redline:font/rank_").append(t.id()).append(".png\",\"ascent\":8,\"height\":9,\"chars\":[\"\\u")
                    .append(String.format("%04X", (int) glyph(t))).append("\"]},\n");
        return sb.toString();
    }
}
