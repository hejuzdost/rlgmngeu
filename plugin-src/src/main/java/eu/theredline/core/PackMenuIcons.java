package eu.theredline.core;

import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.inventory.ItemStack;

import java.awt.image.BufferedImage;
import java.util.EnumMap;
import java.util.Map;

/**
 * The menus' own icons, drawn in the style of the lobby hotbar (flat, bright, a dark edge): every game, the
 * places of the hub, the wardrobe's categories, coins, XP and boosts, time, yes and no. {@link #ui} gives a
 * menu button its icon by what the button is made of (a red bed is BedWars wherever it is shown), for the
 * menus that ask for it ({@link Menu#icons()}): only menus of buttons, never the ones that show cosmetics or
 * blocks as they are.
 */
final class PackMenuIcons {
    private PackMenuIcons() {}

    private static final int OUT = 0xFF14101A, WHITE = 0xFFF4F4F4, GREY = 0xFF9AA4B2, GREY_L = 0xFFCDD5DF, GREY_D = 0xFF5E6878,
            GOLD = 0xFFFFC21A, GOLD_D = 0xFFC08A00, GOLD_L = 0xFFFFE99A, RED = 0xFFD81E2C, RED_L = 0xFFFF5A64, RED_D = 0xFF8E0A18,
            GREEN = 0xFF3CCB5A, GREEN_D = 0xFF187A30, GREEN_L = 0xFF9BF08A, BLUE = 0xFF3F8CFF, BLUE_D = 0xFF1A4CA8, BLUE_L = 0xFF9FD0FF,
            BROWN = 0xFF8A5A30, BROWN_D = 0xFF5A3418, BROWN_L = 0xFFB8834E, ORANGE = 0xFFFF8A1A, YELLOW = 0xFFFFE24A,
            PURPLE = 0xFF9A4AE0, PURPLE_D = 0xFF5A1E9A, PURPLE_L = 0xFFD2A0FF, PINK = 0xFFFF6EC7, CYAN = 0xFF3FE0E8, BLACK = 0xFF2A2630;

    /** A button's material -> its icon, in the menus that use them. */
    private static final Map<Material, String> UI = new EnumMap<>(Material.class);

    static {
        UI.put(Material.TNT, "g_dis");
        UI.put(Material.DROPPER, "g_factory");
        UI.put(Material.REDSTONE_BLOCK, "g_factory");
        UI.put(Material.SPYGLASS, "g_spy");
        for (Material m : new Material[]{Material.RED_BED, Material.LIME_BED, Material.LIGHT_BLUE_BED}) UI.put(m, "g_bw");
        UI.put(Material.IRON_SWORD, "g_ttt");
        UI.put(Material.DIAMOND_SWORD, "duels_ranked");
        UI.put(Material.FIREWORK_ROCKET, "g_pg");
        UI.put(Material.BEDROCK, "g_pillars");
        UI.put(Material.MUSIC_DISC_CAT, "g_bp");
        UI.put(Material.SEA_LANTERN, "g_spb");
        UI.put(Material.BRICKS, "g_bb");
        UI.put(Material.LEATHER_BOOTS, "g_parkour");
        UI.put(Material.FISHING_ROD, "g_fishing");
        UI.put(Material.GRASS_BLOCK, "g_survival");
        UI.put(Material.OAK_SAPLING, "g_skyblock");
        UI.put(Material.HEART_OF_THE_SEA, "bublina_ball");
        UI.put(Material.LODESTONE, "g_spawn");
        UI.put(Material.BOOK, "inv_help");
        UI.put(Material.EMERALD, "m_shop");
        UI.put(Material.CHEST, "m_crate");
        UI.put(Material.ENDER_CHEST, "m_relic");
        UI.put(Material.GOLDEN_HELMET, "m_trophy");
        UI.put(Material.CLOCK, "m_clock");
        UI.put(Material.GOLD_INGOT, "m_coins");
        UI.put(Material.SUNFLOWER, "m_coin_boost");
        UI.put(Material.EXPERIENCE_BOTTLE, "m_xp");
        UI.put(Material.BEACON, "lobby_boost");
        UI.put(Material.ENDER_PEARL, "m_warp");
        UI.put(Material.CAKE, "inv_party");
        UI.put(Material.OAK_DOOR, "lobby_leave");
        UI.put(Material.COMPARATOR, "inv_settings");
        UI.put(Material.RED_BANNER, "tw_flag");
        UI.put(Material.ARMOR_STAND, "lobby_wardrobe");
        UI.put(Material.FILLED_MAP, "gl_vote");
        UI.put(Material.LIME_CONCRETE, "m_yes");
        UI.put(Material.RED_CONCRETE, "m_no");
    }

    /** The icon for a menu button made of this material, or null. */
    static String ui(Material m) {
        return UI.get(m);
    }

    /** Gives a button an icon unless it has one. */
    static ItemStack with(ItemStack it, String id) {
        if (it == null || !it.hasItemMeta() && it.getType().isAir()) return it;
        var meta = it.getItemMeta();
        if (meta == null || meta.hasItemModel()) return it;
        meta.setItemModel(new NamespacedKey("rlgmng", id));
        it.setItemMeta(meta);
        return it;
    }

    // ---------------------------------------------------------------- drawing

    private static BufferedImage img() {
        return new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
    }

    private static void px(BufferedImage i, int x, int y, int c) {
        if (x >= 0 && y >= 0 && x < 16 && y < 16) i.setRGB(x, y, c);
    }

    private static void rect(BufferedImage i, int x, int y, int w, int h, int c) {
        for (int yy = y; yy < y + h; yy++) for (int xx = x; xx < x + w; xx++) px(i, xx, yy, c);
    }

    private static void disc(BufferedImage i, double cx, double cy, double r, int c) {
        for (int y = 0; y < 16; y++) for (int x = 0; x < 16; x++) if (Math.hypot(x + 0.5 - cx, y + 0.5 - cy) <= r) px(i, x, y, c);
    }

    private static void ring(BufferedImage i, double cx, double cy, double r0, double r1, int c) {
        for (int y = 0; y < 16; y++) for (int x = 0; x < 16; x++) {
            double d = Math.hypot(x + 0.5 - cx, y + 0.5 - cy);
            if (d >= r0 && d <= r1) px(i, x, y, c);
        }
    }

    private static void line(BufferedImage i, int x0, int y0, int x1, int y1, int c) {
        int dx = Math.abs(x1 - x0), dy = -Math.abs(y1 - y0), sx = x0 < x1 ? 1 : -1, sy = y0 < y1 ? 1 : -1, err = dx + dy;
        while (true) {
            px(i, x0, y0, c);
            if (x0 == x1 && y0 == y1) return;
            int e2 = 2 * err;
            if (e2 >= dy) { err += dy; x0 += sx; }
            if (e2 <= dx) { err += dx; y0 += sy; }
        }
    }

    /** A picture from rows of letters ('.' = clear). */
    private static void grid(BufferedImage i, Map<Character, Integer> pal, String... rows) {
        for (int y = 0; y < rows.length; y++) for (int x = 0; x < rows[y].length(); x++) {
            Integer c = pal.get(rows[y].charAt(x));
            if (c != null) px(i, x, y, c);
        }
    }

    /** The dark edge round everything drawn. */
    private static BufferedImage edged(BufferedImage i) {
        boolean[][] solid = new boolean[16][16];
        for (int y = 0; y < 16; y++) for (int x = 0; x < 16; x++) solid[x][y] = (i.getRGB(x, y) >>> 24) != 0;
        for (int y = 0; y < 16; y++) for (int x = 0; x < 16; x++) {
            if (solid[x][y]) continue;
            if (x > 0 && solid[x - 1][y] || x < 15 && solid[x + 1][y] || y > 0 && solid[x][y - 1] || y < 15 && solid[x][y + 1]) i.setRGB(x, y, OUT);
        }
        return i;
    }

    /** A little arrow pointing up in the bottom right corner (the boosts). */
    private static void upArrow(BufferedImage i, int c, int d) {
        grid(i, Map.of('a', c, 'd', d),
                "", "", "", "", "", "", "", "", "",
                "............a...",
                "...........aaa..",
                "..........aaaaa.",
                "............a...",
                "............a...",
                "............d...");
    }

    static void add(Map<String, BufferedImage> m) {
        BufferedImage i;

        // ---- the games
        // Katastrofy: a burning meteor
        i = img();
        for (int k = 5; k >= 0; k--) disc(i, 8.6 + k * 1.05, 7.4 - k * 1.05, 2.9 - k * 0.38, k < 2 ? ORANGE : k < 4 ? YELLOW : GOLD_L);
        disc(i, 6, 10, 3.9, 0xFF6B4A3A);
        disc(i, 5.3, 9.3, 2.5, 0xFF8C6450);
        px(i, 7, 11, 0xFF4A3024);
        px(i, 4, 11, 0xFF4A3024);
        px(i, 6, 8, 0xFFB08268);
        m.put("g_dis", edged(i));

        // Redline Factory: a red gear
        i = img();
        for (int a = 0; a < 8; a++) {
            double ang = a * Math.PI / 4;
            disc(i, 8 + Math.cos(ang) * 5.6, 8 + Math.sin(ang) * 5.6, 1.7, RED_D);
        }
        disc(i, 8, 8, 5.4, RED);
        disc(i, 7.5, 7.5, 4.2, RED_L);
        disc(i, 8, 8, 3.6, RED);
        disc(i, 8, 8, 2.0, GREY_L);
        disc(i, 8, 8, 1.1, 0);
        m.put("g_factory", edged(i));

        // Find the Spy: a magnifying glass
        i = img();
        line(i, 9, 10, 13, 14, BROWN_D);
        line(i, 10, 10, 14, 14, BROWN);
        line(i, 10, 9, 14, 13, BROWN_D);
        disc(i, 6.5, 6.5, 5.2, GREY_D);
        disc(i, 6.5, 6.5, 4.0, BLUE_L);
        disc(i, 7.2, 7.2, 2.6, 0xFF7AB8F0);
        px(i, 4, 4, WHITE);
        px(i, 5, 4, WHITE);
        px(i, 4, 5, WHITE);
        m.put("g_spy", edged(i));

        // BedWars: a red bed
        i = img();
        grid(i, Map.of('w', BROWN, 'd', BROWN_D, 'p', WHITE, 's', GREY_L, 'r', RED, 'l', RED_L, 'k', RED_D),
                "", "", "", "",
                ".w..............",
                ".w..............",
                ".wpppllllllllll.",
                ".wpppsrrrrrrrrr.",
                ".wssssrrrrrrrrr.",
                ".wwwwwkkkkkkkkk.",
                ".dddddddddddddd.",
                ".d............d.",
                ".d............d.");
        m.put("g_bw", edged(i));

        // Murder Mystery: a knife with a red tip
        i = img();
        grid(i, Map.of('b', GREY_L, 'w', WHITE, 'g', GREY, 'r', RED, 'h', BROWN_D, 'l', BROWN, 'y', GOLD),
                "..............r.",
                ".............rr.",
                "............bw..",
                "...........bwg..",
                "..........bwg...",
                ".........bwg....",
                "........bwg.....",
                ".......bwg......",
                "....y.bwg.......",
                ".....ywg........",
                "......y.........",
                ".....lhy........",
                "....lh...y......",
                "...lh...........",
                "..lh............",
                "................");
        m.put("g_ttt", edged(i));

        // Party Games: a party popper with confetti
        i = img();
        grid(i, Map.of('g', GOLD, 'd', GOLD_D, 'r', RED, 'p', PINK, 'c', CYAN, 'y', YELLOW, 'l', GREEN, 'b', BLUE),
                "......p.....y...",
                "..y.......c.....",
                ".........p...l..",
                "....c..r........",
                ".......p..y.b...",
                "..l..yrr.c......",
                "......rrg....p..",
                ".....grrgd.r....",
                "....ggdrgd...c..",
                "...ggdgdd.......",
                "...gdgdd....y...",
                "..ggdgd.........",
                "..gdgd..........",
                ".ggdd...........",
                ".gd.............",
                "................");
        m.put("g_pg", edged(i));

        // Pillars: a stone pillar with a purple crystal on top
        i = img();
        rect(i, 5, 4, 6, 10, GREY);
        rect(i, 5, 4, 1, 10, GREY_L);
        rect(i, 8, 4, 1, 10, GREY_D);
        rect(i, 4, 3, 8, 2, GREY_L);
        rect(i, 4, 13, 8, 2, GREY_D);
        rect(i, 6, 1, 4, 2, PURPLE);
        rect(i, 7, 0, 2, 1, PURPLE_L);
        px(i, 6, 1, PURPLE_L);
        m.put("g_pillars", edged(i));

        // Block Party: a floor of coloured squares
        i = img();
        int[] tiles = {RED, YELLOW, BLUE, GREEN, PINK, ORANGE, CYAN, PURPLE, YELLOW};
        for (int k = 0; k < 9; k++) rect(i, 2 + (k % 3) * 4, 2 + (k / 3) * 4, 3, 3, tiles[k]);
        for (int k = 0; k < 9; k++) px(i, 2 + (k % 3) * 4, 2 + (k / 3) * 4, WHITE);
        m.put("g_bp", edged(i));

        // Speed Builders: a stopwatch
        i = img();
        rect(i, 7, 0, 2, 2, GREY_D);
        rect(i, 6, 1, 4, 1, GREY);
        disc(i, 8, 9, 6.2, CYAN);
        disc(i, 8, 9, 5.0, WHITE);
        line(i, 8, 9, 8, 5, BLACK);
        line(i, 8, 9, 11, 9, RED);
        px(i, 8, 9, BLACK);
        for (int[] t : new int[][]{{8, 4}, {13, 9}, {8, 14}, {3, 9}}) px(i, t[0], t[1], GREY);
        rect(i, 12, 2, 2, 2, GREY);
        m.put("g_spb", edged(i));

        // Build Battle: bricks and a trowel
        i = img();
        rect(i, 1, 7, 14, 8, 0xFFB4503C);
        for (int y = 7; y < 15; y += 2) rect(i, 1, y + 1, 14, 1, 0xFFE0D2C0);
        for (int y = 7; y < 15; y += 2) for (int x = ((y - 7) / 2 % 2 == 0 ? 4 : 1); x < 15; x += 6) px(i, x, y, 0xFFE0D2C0);
        rect(i, 1, 7, 14, 1, 0xFFD46A52);
        grid(i, Map.of('s', GREY_L, 'g', GREY, 'h', BROWN),
                "..........sss...",
                ".........sssgg..",
                "........sssgg...",
                ".......h.ggg....",
                "......h.........",
                ".....h..........");
        m.put("g_bb", edged(i));

        // Parkour: a green running shoe with speed lines
        i = img();
        grid(i, Map.of('g', GREEN, 'd', GREEN_D, 'l', GREEN_L, 'w', WHITE, 's', GREY_L, 'k', GREY),
                "", "", "", "",
                "......gggg......",
                "......glgd......",
                "kk....gggd......",
                "......ggggg.....",
                ".kkk..gggggggg..",
                "......gllggggggd",
                "......ggggggggdd",
                "......wwwwwwwwww",
                "......ssssssssss");
        m.put("g_parkour", edged(i));

        // fishing: an orange fish
        i = img();
        grid(i, Map.of('o', ORANGE, 'y', YELLOW, 'd', 0xFFC05A10, 'w', WHITE, 'k', BLACK, 'b', BLUE_L),
                "", "", "", "",
                "......oooo......",
                "....oooyyyoo..d.",
                "...ooyyyyyyoodd.",
                "..owkoyyyyyyodd.",
                "..okkoyyyyyyoodd",
                "...ooyyyyyyoodd.",
                "....oodddooo..d.",
                "......oooo......",
                "",
                "...b......b.....",
                ".b...b..b...b...");
        m.put("g_fishing", edged(i));

        // Survival: a tree on a grass block
        i = img();
        rect(i, 1, 11, 14, 4, BROWN);
        rect(i, 1, 11, 14, 2, GREEN);
        rect(i, 1, 13, 14, 2, BROWN);
        for (int x = 2; x < 15; x += 3) px(i, x, 13, GREEN);
        rect(i, 7, 7, 2, 4, BROWN_D);
        disc(i, 8, 5, 4.6, GREEN_D);
        disc(i, 7.4, 4.4, 3.4, GREEN);
        px(i, 6, 3, GREEN_L);
        m.put("g_survival", edged(i));

        // Skyblock: a little island in the sky
        i = img();
        rect(i, 2, 8, 12, 2, GREEN);
        grid(i, Map.of('b', BROWN, 'd', BROWN_D, 'g', GREY),
                "", "", "", "", "", "", "", "", "", "",
                "..bbbbbbbbbbbb..",
                "...bbbbgbbbbd...",
                "....bbbbbbdd....",
                ".....bgbbdd.....",
                "......bbdd......",
                ".......dd.......");
        rect(i, 9, 5, 1, 3, BROWN_D);
        disc(i, 9.5, 4, 2.4, GREEN_D);
        disc(i, 9.1, 3.6, 1.6, GREEN);
        rect(i, 1, 2, 3, 1, WHITE);
        rect(i, 2, 1, 2, 1, WHITE);
        m.put("g_skyblock", edged(i));

        // the spawn: a little house
        i = img();
        grid(i, Map.of('r', RED, 'd', RED_D, 'w', WHITE, 's', GREY_L, 'b', BROWN, 'y', YELLOW),
                "",
                ".......rr.......",
                "......rrrr......",
                ".....rrrrrr.....",
                "....rrrrrrrr....",
                "...rrrrrrrrrr...",
                "..rrrrrrrrrrrr..",
                ".ddddddddddddd..",
                "..wwwwwwwwwwwd..",
                "..wwyywwwwbbws..",
                "..wwyywwwwbbws..",
                "..wwwwwwwwbbws..",
                "..wwwwwwwwbbws..",
                "..ssssssssssss..");
        m.put("g_spawn", edged(i));

        // ---- places and things
        // the daily offer: a green shopping bag
        i = img();
        ring(i, 8, 5, 2.2, 3.2, GREEN_D);
        rect(i, 3, 5, 10, 10, GREEN);
        rect(i, 3, 5, 10, 1, GREEN_L);
        rect(i, 11, 6, 2, 9, GREEN_D);
        rect(i, 6, 8, 4, 3, GOLD);
        px(i, 6, 8, GOLD_L);
        m.put("m_shop", edged(i));

        // a crate: a wooden chest with a golden latch
        m.put("m_crate", edged(chest(BROWN_L, BROWN, BROWN_D, GOLD)));
        m.put("m_relic", edged(chest(PURPLE, PURPLE_D, 0xFF3A0E66, CYAN)));

        // the hall of fame: a golden trophy
        i = img();
        grid(i, Map.of('g', GOLD, 'l', GOLD_L, 'd', GOLD_D),
                "",
                "..gggggggggggg..",
                ".gglgggggggdggg.",
                "g.glgggggggdg..g",
                "g.glgggggggdg..g",
                ".g.lgggggggd..g.",
                "...gggggggggd...",
                "....ggggggdd....",
                "......gggd......",
                ".......gd.......",
                ".......gd.......",
                "......gggd......",
                ".....ggggdd.....",
                "....lggggggd....",
                "....dddddddd....");
        rect(i, 7, 3, 2, 2, WHITE);
        m.put("m_trophy", edged(i));

        // time: an alarm clock
        i = img();
        disc(i, 3.5, 3.5, 2.2, GREY_D);
        disc(i, 12.5, 3.5, 2.2, GREY_D);
        disc(i, 8, 9, 6.3, RED);
        disc(i, 8, 9, 5.0, WHITE);
        line(i, 8, 9, 8, 5, BLACK);
        line(i, 8, 9, 11, 10, BLACK);
        for (int[] t : new int[][]{{8, 5}, {12, 9}, {8, 13}, {4, 9}}) if (t[1] != 5) px(i, t[0], t[1], GREY);
        rect(i, 4, 14, 2, 2, GREY_D);
        rect(i, 10, 14, 2, 2, GREY_D);
        m.put("m_clock", edged(i));

        // coins: a little stack and one standing
        m.put("m_coins", edged(coins()));
        i = coins();
        upArrow(i, GREEN, GREEN_D);
        m.put("m_coin_boost", edged(i));

        // XP: a green orb
        m.put("m_xp", edged(orb()));
        i = orb();
        upArrow(i, GOLD, GOLD_D);
        m.put("m_xp_boost", edged(i));

        // a warp: a purple swirl
        i = img();
        disc(i, 8, 8, 6.6, PURPLE_D);
        disc(i, 8, 8, 5.2, PURPLE);
        disc(i, 8, 8, 3.6, PURPLE_L);
        disc(i, 8, 8, 2.0, WHITE);
        for (double a = 0; a < Math.PI * 3.2; a += 0.15) {
            double r = 1 + a * 0.6;
            px(i, (int) Math.round(8 + Math.cos(a) * r - 0.5), (int) Math.round(8 + Math.sin(a) * r - 0.5), PURPLE_D);
        }
        m.put("m_warp", edged(i));

        // the language: a globe
        i = img();
        disc(i, 8, 8, 6.6, BLUE);
        grid(i, Map.of('g', GREEN, 'd', GREEN_D),
                "",
                ".....gg.........",
                "....gggg..gg....",
                "...ggggg.gggg...",
                "....gggg..ggd...",
                ".....gg....g....",
                "......g.........",
                "..........ggg...",
                ".........gggg...",
                ".....g...ggg....",
                "....ggg...g.....",
                ".....gg.........",
                "");
        ring(i, 8, 8, 6.0, 6.6, BLUE_D);
        px(i, 5, 4, BLUE_L);
        px(i, 4, 5, BLUE_L);
        m.put("m_globe", edged(i));

        // yes and no
        m.put("m_yes", edged(badge(GREEN, GREEN_D, true)));
        m.put("m_no", edged(badge(RED, RED_D, false)));

        // ---- the wardrobe
        // hats: a top hat with a red band
        i = img();
        rect(i, 4, 2, 8, 9, BLACK);
        rect(i, 5, 2, 1, 9, 0xFF4A4650);
        rect(i, 4, 8, 8, 2, RED);
        rect(i, 1, 11, 14, 2, BLACK);
        rect(i, 1, 11, 14, 1, 0xFF4A4650);
        m.put("w_hat", edged(i));

        // trails: sparkles
        i = img();
        star(i, 5, 5, 4, YELLOW, GOLD_L);
        star(i, 11, 10, 3, PINK, WHITE);
        star(i, 4, 12, 2, CYAN, WHITE);
        px(i, 12, 3, WHITE);
        px(i, 9, 6, GOLD_L);
        m.put("w_trail", edged(i));

        // boots: a boot with a little wing
        i = img();
        grid(i, Map.of('b', BROWN_L, 'd', BROWN, 'k', BROWN_D, 'w', WHITE, 's', GREY_L),
                "", "",
                "...ww...........",
                "..wwsw.bbbb.....",
                ".wwss..bbbd.....",
                "..wss..bbbd.....",
                "...s...bbbd.....",
                ".......bbbd.....",
                ".......bbbbd....",
                ".......bbbbbbb..",
                ".......bbbbbbbd.",
                ".......bbbbbbbd.",
                ".......kkkkkkkk.");
        m.put("w_boots", edged(i));

        // capes: a red cape with a golden clasp
        i = img();
        grid(i, Map.of('r', RED, 'l', RED_L, 'd', RED_D, 'g', GOLD),
                "",
                "....gg....gg....",
                "....rrrrrrrr....",
                "...rlrrrrrrrr...",
                "...rlrrrrrrrd...",
                "...rlrrrrrrrd...",
                "..rlrrrrrrrrdd..",
                "..rlrrrrrrrrdd..",
                "..rlrrrrrrrrrd..",
                ".rlrrrrrrrrrrdd.",
                ".rlrrrrrrrrrrdd.",
                ".rrrrrrrrrrrrrd.",
                ".rr.rrr.rrr.rrd.",
                ".r...r...r...rd.");
        m.put("w_cape", edged(i));

        // morphs: a creeper face
        i = img();
        rect(i, 2, 2, 12, 12, GREEN);
        for (int[] t : new int[][]{{3, 3}, {9, 4}, {12, 9}, {4, 12}, {10, 12}, {2, 8}}) px(i, t[0], t[1], GREEN_L);
        rect(i, 4, 5, 3, 3, BLACK);
        rect(i, 9, 5, 3, 3, BLACK);
        rect(i, 7, 8, 2, 2, BLACK);
        rect(i, 6, 9, 4, 3, BLACK);
        px(i, 6, 11, GREEN);
        px(i, 9, 11, GREEN);
        rect(i, 6, 12, 1, 1, BLACK);
        rect(i, 9, 12, 1, 1, BLACK);
        m.put("w_morph", edged(i));

        // gadgets: a magic wand with a star
        i = img();
        for (int k = 0; k < 9; k++) {
            px(i, 3 + k, 13 - k, k < 2 ? WHITE : BLACK);
            px(i, 4 + k, 13 - k, k < 2 ? GREY_L : 0xFF4A4650);
        }
        star(i, 12, 4, 3, YELLOW, GOLD_L);
        px(i, 9, 2, WHITE);
        px(i, 14, 8, WHITE);
        m.put("w_gadget", edged(i));

        // cages: a golden bird cage
        i = img();
        grid(i, Map.of('g', GOLD, 'd', GOLD_D, 'l', GOLD_L),
                "",
                ".......ll.......",
                ".......gd.......",
                ".....gggggd.....",
                "....g.g.g.gd....",
                "...g..g.g..gd...",
                "...g..g.g..gd...",
                "...g..g.g..gd...",
                "...g..g.g..gd...",
                "...g..g.g..gd...",
                "...g..g.g..gd...",
                "...g..g.g..gd...",
                "..lggggggggggd..",
                "..dddddddddddd..");
        m.put("w_cage", edged(i));

        // win sounds: a speaker with sound waves
        i = img();
        grid(i, Map.of('k', GREY_D, 'g', GREY, 'b', BLUE, 'w', BLUE_L),
                "", "", "",
                "......g.....w...",
                ".....gg...w..w..",
                "....ggg....w..w.",
                ".kkgggg..w..w.w.",
                ".kkgggg..w..w.w.",
                ".kkgggg..w..w.w.",
                ".kkgggg..w..w.w.",
                "....ggg....w..w.",
                ".....gg...w..w..",
                "......g.....w...");
        m.put("w_winsound", edged(i));

        // win animations: a firework burst
        i = img();
        int[] burst = {RED, YELLOW, CYAN, PINK, GREEN, ORANGE, PURPLE, BLUE};
        for (int a = 0; a < 8; a++) {
            double ang = a * Math.PI / 4 + 0.2;
            line(i, 8, 7, (int) Math.round(8 + Math.cos(ang) * 6), (int) Math.round(7 + Math.sin(ang) * 6), burst[a]);
            px(i, (int) Math.round(8 + Math.cos(ang) * 6.8), (int) Math.round(7 + Math.sin(ang) * 6.8), WHITE);
        }
        disc(i, 8.5, 7.5, 1.4, WHITE);
        m.put("w_winanim", edged(i));

        // music: two notes
        i = img();
        grid(i, Map.of('p', PURPLE, 'l', PURPLE_L, 'd', PURPLE_D),
                "",
                ".....pppppppppp.",
                ".....plllllllpp.",
                ".....pp......pp.",
                ".....p.......p..",
                ".....p.......p..",
                ".....p.......p..",
                ".....p.......p..",
                ".....p.......p..",
                ".....p.......p..",
                "..pppp....pppp..",
                ".plpppd..plpppd.",
                ".ppppdd..ppppdd.",
                "..pddd....pddd..");
        m.put("w_music", edged(i));
    }

    private static BufferedImage chest(int light, int mid, int dark, int latch) {
        BufferedImage i = img();
        rect(i, 1, 3, 14, 11, mid);
        rect(i, 1, 3, 14, 1, light);
        rect(i, 1, 7, 14, 1, dark);
        rect(i, 1, 13, 14, 1, dark);
        rect(i, 1, 3, 1, 11, light);
        rect(i, 14, 3, 1, 11, dark);
        rect(i, 7, 6, 2, 4, latch);
        px(i, 7, 6, WHITE);
        return i;
    }

    private static BufferedImage coins() {
        BufferedImage i = img();
        for (int k = 0; k < 4; k++) {
            int y = 12 - k * 2;
            rect(i, 1, y, 8, 2, GOLD_D);
            rect(i, 1, y, 8, 1, GOLD);
            px(i, 2, y, GOLD_L);
        }
        disc(i, 11, 7.5, 4.2, GOLD_D);
        disc(i, 10.6, 7.1, 3.6, GOLD);
        rect(i, 10, 5, 1, 5, GOLD_D);
        px(i, 9, 5, GOLD_L);
        return i;
    }

    private static BufferedImage orb() {
        BufferedImage i = img();
        disc(i, 7, 8, 6.2, GREEN_D);
        disc(i, 6.6, 7.6, 5.2, GREEN);
        disc(i, 6, 7, 3.2, GREEN_L);
        disc(i, 5, 6, 1.4, 0xFFF0FFE0);
        return i;
    }

    private static BufferedImage badge(int fill, int dark, boolean yes) {
        BufferedImage i = img();
        rect(i, 2, 1, 12, 14, fill);
        rect(i, 1, 2, 14, 12, fill);
        rect(i, 2, 13, 12, 1, dark);
        rect(i, 13, 2, 1, 12, dark);
        if (yes) grid(i, Map.of('w', WHITE),
                "", "", "", "", "",
                "...........ww...",
                "..........ww....",
                "...ww....ww.....",
                "....ww..ww......",
                ".....wwww.......",
                "......ww........");
        else grid(i, Map.of('w', WHITE),
                "", "", "",
                "....ww....ww....",
                ".....ww..ww.....",
                "......wwww......",
                ".......ww.......",
                "......wwww......",
                ".....ww..ww.....",
                "....ww....ww....");
        return i;
    }

    /** A four-pointed sparkle. */
    private static void star(BufferedImage i, int cx, int cy, int r, int c, int core) {
        for (int k = -r; k <= r; k++) {
            px(i, cx + k, cy, c);
            px(i, cx, cy + k, c);
        }
        if (r >= 3) {
            px(i, cx - 1, cy - 1, c);
            px(i, cx + 1, cy - 1, c);
            px(i, cx - 1, cy + 1, c);
            px(i, cx + 1, cy + 1, c);
        }
        px(i, cx, cy, core);
    }
}
