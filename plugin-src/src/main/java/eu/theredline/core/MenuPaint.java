package eu.theredline.core;

import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TextComponent;
import net.kyori.adventure.text.format.TextColor;

import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Paints the background of a menu while it is being opened, out of small pictures in the resource pack: wells, buttons
 * with names, big cards with a picture, row labels - in the style of the compass and {@link MenuLook}. A menu's title is
 * text, and text can move back and forth, so the pieces are laid over the chest one by one as glyphs of the font
 * rlgmng:menu. Because it happens at run time, the names on the buttons can be anything (prices, players, levels) in
 * any language. {@link Menu} says what goes where; tools/menu-check draws the result the way the game does.
 */
public final class MenuPaint {
    /** The colours of the pieces: indexes into {@link #RGB}. */
    public static final int RED = 0, GREEN = 1, ORANGE = 2, BLUE = 3, PURPLE = 4, GOLD = 5, PINK = 6, GREY = 7, TEAL = 8;
    private static final int[] RGB = {MenuLook.P.RED, MenuLook.P.GREEN, MenuLook.P.ORANGE, MenuLook.P.BLUE, MenuLook.P.PURPLE, MenuLook.P.GOLD, MenuLook.P.PINK, MenuLook.P.GREY, MenuLook.P.TEAL};
    private static final int WHITE = 0xFFFFFFFF, BLACK = 0xFF0C0A10, ROWS = 6;
    private static final Key FONT = Key.key("rlgmng", "menu");

    /** The pieces of one colour, each 18 x 18. */
    private static final int WELL = 0, ONE = 1, CHIP = 2, TAG = 5, TALL = 7, CARD = 13, STRIP = 22, STRIP2 = 25, TRACK = 28, PLAIN = 29, PIECES = 32;

    /** Where a line of letters can start, in pixels from the top of its row. */
    private static final int[] LINES = {0, 1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12, 13, 14, 15, 16, 17};
    private static final String LETTERS = "ABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789ÁČĎÉĚÍŇÓŘŠŤÚŮÝŽ+?.,:/-%!()'&_=>#*¤◆";

    /** The pictures a big card can have: icons of the pack and the drawn ones of {@link MenuArt} (with @). */
    static final String[] ART = {
            "g_bw", "g_ttt", "g_pillars", "g_bp", "g_pg", "g_parkour", "g_survival", "g_skyblock", "g_bb", "g_spb", "g_fishing", "g_spy", "g_dis", "g_factory", "g_spawn", "tw_tower",
            "duels_ranked", "duels_unranked", "m_yes", "m_no", "m_crate", "m_relic", "m_shop", "m_trophy", "m_clock", "m_coins", "m_xp", "m_warp", "m_globe", "inv_party", "inv_settings", "inv_help", "inv_skin",
            "lobby_boost", "lobby_quests", "lobby_vip", "lobby_wardrobe", "lobby_daily_ready", "lobby_daily_wait", "gl_vote", "gl_rolepass", "gl_bwshop", "gl_spy", "tw_flag", "restart", "play_again", "lobby_leave",
            "tw_build", "tw_forge", "tw_help", "tw_shard", "tw_shop", "tw_stats", "tw_top", "duels_bot", "duels_stats", "duels_lobby", "m_coin_boost", "m_xp_boost",
            "w_boots", "w_cage", "w_cape", "w_gadget", "w_hat", "w_morph", "w_music", "w_trail", "w_winanim", "w_winsound",
            "rf_ic_research", "rf_ic_rebirth", "rf_ic_cash", "rf_ic_coin", "rf_ic_top", "rf_ic_heart", "rf_ic_custom", "rf_ic_gate", "rf_ic_turbo", "rf_ic_quests", "rf_ic_story", "rf_ic_ach", "rf_ic_stats", "rf_ic_armory",
            "rf_ic_gang", "rf_ic_wanted", "rf_ic_visit", "rf_ic_home", "rf_ic_help", "ui_lock", "ui_none", "@play", "@eye", "@any", "@police", "@person", "@people", "@heart", "@shield"};
    private static final int WIDE = 54;
    /** What a button's material looks like when the game has no flat picture of it. */
    private static final Map<String, String> ALIAS = Map.ofEntries(Map.entry("chest", "m_crate"), Map.entry("ender_chest", "m_relic"), Map.entry("red_bed", "g_bw"), Map.entry("white_bed", "g_bw"),
            Map.entry("red_banner", "tw_flag"), Map.entry("white_banner", "tw_flag"), Map.entry("player_head", "@person"), Map.entry("zombie_head", "duels_bot"), Map.entry("skeleton_skull", "duels_bot"),
            Map.entry("shield", "@shield"), Map.entry("sea_lantern", "g_spb"), Map.entry("lime_concrete", "m_yes"), Map.entry("lime_dye", "m_yes"), Map.entry("barrier", "m_no"), Map.entry("red_concrete", "m_no"));

    /**
     * The game's own flat pictures a big button can have, taken from the game when the pack is read (none is in it):
     * name[=texture]:width, where "=_side" is block/name_side and "=/x" is block/x. The width has to be exact: the game
     * moves on by it.
     */
    private static final String VANILLA = "amethyst_shard:14 anvil=:16 apple:14 armor_stand:12 arrow:15 barrier:15 basalt=_side:16 beacon=:16 bedrock=:16 beef:15 bell:14 blackstone=:16 "
            +             "black_concrete=:16 black_dye:16 blaze_powder:15 blaze_rod:15 blue_concrete=:16 blue_ice=:16 blue_stained_glass=:16 book:16 bookshelf=:16 bow:16 "
            +             "brewing_stand:14 bricks=:16 bucket:14 cake:16 campfire:15 chainmail_boots:15 chainmail_chestplate:15 cherry_planks=:16 chest_minecart:15 "
            +             "clock=item/clock_00:15 coarse_dirt=:16 cobbled_deepslate=:16 cobblestone=:16 cobweb=:16 comparator:14 compass=item/compass_00:15 cooked_beef:15 "
            +             "copper_block=:16 copper_ingot:16 cracked_stone_bricks=:16 cyan_stained_glass=:16 dark_oak_planks=:16 daylight_detector=_side:16 dead_bush=:15 "
            +             "deepslate_tiles=:16 diamond:14 diamond_axe:14 diamond_boots:15 diamond_chestplate:15 diamond_helmet:13 diamond_hoe:14 diamond_leggings:13 "
            +             "diamond_pickaxe:15 diamond_shovel:15 diamond_sword:16 dirt=:16 dragon_egg=:16 dropper=_front:16 echo_shard:15 elytra:15 emerald:13 emerald_block=:16 "
            +             "enchanted_book:16 enchanting_table=_side:16 ender_eye:15 ender_pearl:15 end_crystal:15 end_rod=:6 end_stone=:16 experience_bottle:14 feather:15 "
            +             "fermented_spider_eye:14 filled_map:16 firework_rocket:14 firework_star:14 fire_charge:14 fishing_rod:15 flint:15 flint_and_steel:15 furnace=_front:16 "
            +             "ghast_tear:11 glass_bottle:13 glistering_melon_slice:15 glowstone=:16 glowstone_dust:14 glow_berries:14 glow_ink_sac:14 glow_item_frame:15 "
            +             "golden_apple:14 golden_carrot:16 golden_helmet:13 golden_hoe:14 golden_pickaxe:15 golden_shovel:15 golden_sword:16 gold_block=:16 gold_ingot:16 "
            +             "gold_nugget:11 grass_block=_side:16 gravel=:16 gray_concrete=:16 gray_dye:16 green_concrete=:16 grindstone=_side:12 heart_of_the_sea:15 honeycomb:14 "
            +             "hopper:15 ice=:16 ink_sac:14 iron_axe:14 iron_bars=:16 iron_block=:16 iron_boots:15 iron_chestplate:15 iron_door:13 iron_helmet:13 iron_hoe:14 "
            +             "iron_ingot:16 iron_leggings:13 iron_nugget:12 iron_pickaxe:15 iron_sword:16 knowledge_book:16 ladder=:15 lava_bucket:14 leather_boots:13 "
            +             "leather_chestplate:15 leather_helmet:13 leather_leggings:13 lever=:9 lightning_rod=:4 light_blue_concrete=:16 light_blue_dye:16 "
            +             "light_blue_stained_glass=:16 lime_concrete=:16 lime_dye:16 lime_stained_glass=:16 lime_terracotta=:16 lodestone=_side:16 mace:16 magma_cream:14 map:16 "
            +             "milk_bucket:14 minecart:15 moss_block=:16 mud_bricks=:16 music_disc_cat:15 name_tag:15 netherite_axe:14 netherite_boots:15 netherite_chestplate:15 "
            +             "netherite_helmet:13 netherite_hoe:14 netherite_ingot:16 netherite_leggings:13 netherite_sword:16 netherrack=:16 nether_star:15 nether_wart:12 "
            +             "note_block=:16 oak_boat:16 oak_door:13 oak_log=:16 oak_planks=:16 oak_sapling=:15 oak_sign:15 obsidian=:16 orange_concrete=:16 orange_dye:16 "
            +             "packed_ice=:16 painting:15 paper:16 phantom_membrane:16 pink_dye:16 pink_petals:16 pink_terracotta=:16 podzol=_side:16 polished_blackstone=:16 "
            +             "potion:13 pufferfish:16 purple_concrete=:16 quartz_block=_side:16 rabbit_foot:14 rail=:15 raw_gold_block=:16 raw_iron:16 "
            +             "recovery_compass=item/recovery_compass_00:16 redstone:14 redstone_block=:16 redstone_lamp=:16 redstone_torch=:10 red_concrete=:16 red_dye:16 "
            +             "red_sand=:16 red_shulker_box=:16 red_stained_glass=:16 red_terracotta=:16 repeater:14 rotten_flesh:16 sand=:16 sculk_shrieker=_side:16 shears:14 "
            +             "slime_ball:14 snow=:16 snowball:14 snow_block=/snow:16 soul_lantern:11 soul_torch=:9 spectral_arrow:15 spider_eye:12 splash_potion:13 sponge=:16 "
            +             "spruce_planks=:16 spyglass:15 stick:15 stone=:16 stone_bricks=:16 stone_hoe:14 stone_pickaxe:15 stone_sword:16 sugar:14 sunflower=_front:12 "
            +             "target=_side:16 terracotta=:16 tnt=_side:16 tnt_minecart:15 totem_of_undying:15 trident:15 tripwire_hook=:11 turtle_helmet:13 villager_spawn_egg:14 "
            +             "water_bucket:14 wheat:16 white_concrete=:16 white_dye:16 white_wool=:16 wind_charge:14 wooden_axe:14 wooden_hoe:14 wooden_sword:16 writable_book:16 "
            +             "written_book:16 yellow_concrete=:16 yellow_dye:16 yellow_terracotta=:16";
    static final List<String> VNAMES = new ArrayList<>();
    static final Map<String, Integer> VWIDTH = new HashMap<>();
    static final Map<String, String> VFILE = new HashMap<>();

    static {
        for (String v : VANILLA.split(" ")) {
            int c = v.lastIndexOf(':'), eq = v.indexOf('=');
            String n = eq < 0 ? v.substring(0, c) : v.substring(0, eq), t = eq < 0 ? null : v.substring(eq + 1, c);
            VNAMES.add(n);
            VWIDTH.put(n, Integer.parseInt(v.substring(c + 1)));
            VFILE.put(n, t == null ? "item/" + n : t.startsWith("item/") ? t : t.startsWith("/") ? "block" + t : "block/" + n + t);
        }
    }

    /** The picture for a big button made of this item: the pack's icon it wears, else the game's; null when there is none. */
    static String art(org.bukkit.inventory.ItemStack it) {
        var meta = it.getItemMeta();
        if (meta != null && meta.hasItemModel()) {
            String k = meta.getItemModel().getKey();
            return Arrays.asList(ART).contains(k) ? k : null;
        }
        String n = it.getType().name().toLowerCase();
        return ALIAS.containsKey(n) ? ALIAS.get(n) : VWIDTH.containsKey(n) ? n : null;
    }

    // ---------------------------------------------------------------- the font

    static final char SPACE = 0x4E00, BASE = SPACE + 16, TILES = BASE + 2 * ROWS, GLOW = TILES + ROWS * 9 * PIECES, TEXT = GLOW + ROWS * 9, PICS = (char) (TEXT + ROWS * 18 * LETTERS.length()), GAME = (char) (PICS + ROWS * 2 * ART.length);

    /** Font and textures: file -> picture; the font's own json is made by {@link #font}. */
    static Map<String, BufferedImage> textures(Map<String, BufferedImage> icons) {
        Map<String, BufferedImage> m = new LinkedHashMap<>();
        for (int r = 1; r <= ROWS; r++) for (int k = 0; k < 2; k++) m.put("base_" + r + (k == 1 ? "_factory" : ""), base(r, k == 1));
        BufferedImage tiles = clear(18 * PIECES, 18 * 9), glow = clear(48, 22 * 9);
        for (int c = 0; c < 9; c++) {
            for (int k = 0; k < PIECES; k++) paste(tiles, tile(k, RGB[c]), 18 * k, 18 * c, 18, 18);
            BufferedImage g = clear(48, 22);
            for (int y = 0; y < 22; y++) for (int x = 0; x < 48; x++) {
                double d = Math.hypot((x - 23.5) / 24, (y - 10.5) / 11);
                if (d < 1) g.setRGB(x, y, (int) (46 * (1 - Math.floor(d * 4) / 4)) << 24 | CompassArt.mix(RGB[c], WHITE, 0.35) & 0xFFFFFF);
            }
            paste(glow, g, 0, 22 * c, 48, 22);
        }
        m.put("tiles", tiles);
        m.put("glow", glow);
        BufferedImage text = clear(6 * LETTERS.length(), 9);
        for (int k = 0; k < LETTERS.length(); k++) {
            BufferedImage one = clear(6, 9);
            char ch = LETTERS.charAt(k);
            CompassArt.text(one, String.valueOf(ch), 0, 3, ch == '¤' ? 0xFFFFC21A : ch == '◆' ? 0xFF5AE4F0 : WHITE);
            // a coin and a shard have a shine
            if (ch == '¤' || ch == '◆') {
                CompassArt.rect(one, ch == '¤' ? 1 : 2, 4, 1, 2, WHITE);
                CompassArt.rect(one, 2, 6, 2, 1, ch == '¤' ? 0xFFD08A10 : 0xFF2A9AB8);
            }
            for (int y = 0; y < 9; y++) for (int x = 0; x < 6; x++) text.setRGB(6 * k + x, y, one.getRGB(x, y));
        }
        m.put("text", text);
        BufferedImage low = clear(WIDE * ART.length, 24), high = clear(WIDE * ART.length, 32);
        for (int k = 0; k < ART.length; k++) {
            BufferedImage p = MenuArt.big(ART[k], icons);
            if (p == null) {
                MISSING.add(ART[k]);
                continue;
            }
            int top = 0, end = p.getHeight();
            while (top < end && MenuArt.clear(p, top)) top++;
            while (end > top && MenuArt.clear(p, end - 1)) end--;
            int h = end - top;
            BufferedImage a = clear(WIDE, 24), b = clear(WIDE, 32);
            // in a low card the lower end of a high picture hides behind the name
            for (int y = 0; y < h; y++) for (int x = 0; x < p.getWidth(); x++) {
                int c = p.getRGB(x, top + y);
                if ((c >>> 24) < 128) continue;
                CompassArt.px(a, (WIDE - p.getWidth()) / 2 + x, Math.max(0, (24 - h) / 2) + y, c | 0xFF000000);
                CompassArt.px(b, (WIDE - p.getWidth()) / 2 + x, Math.max(0, (32 - h) / 2) + y, c | 0xFF000000);
            }
            paste(low, a, WIDE * k, 0, WIDE, 24);
            paste(high, b, WIDE * k, 0, WIDE, 32);
        }
        m.put("pics_low", low);
        m.put("pics_high", high);
        return m;
    }

    /** Pictures of {@link #ART} the pack does not have (tools/menu-check). */
    static final List<String> MISSING = new ArrayList<>();

    static String font() {
        StringBuilder s = new StringBuilder("{\"providers\":[{\"type\":\"space\",\"advances\":{");
        for (int k = 0; k < 8; k++) s.append(k == 0 ? "" : ",").append(q((char) (SPACE + k))).append(':').append(-(1 << k)).append(',').append(q((char) (SPACE + 8 + k))).append(':').append(1 << k);
        s.append("}}");
        for (int r = 1; r <= ROWS; r++) for (int k = 0; k < 2; k++) provider(s, "base_" + r + (k == 1 ? "_factory" : ""), 0, 114 + 18 * r, (char) (BASE + k * ROWS + r - 1), 1, 1);
        for (int r = 0; r < ROWS; r++) {
            provider(s, "tiles", 17 + 18 * r, 18, (char) (TILES + r * 9 * PIECES), PIECES, 9);
            provider(s, "glow", 17 + 18 * r + 2, 22, (char) (GLOW + r * 9), 1, 9);
            for (int k = 0; k < LINES.length; k++) provider(s, "text", 17 + 18 * r + LINES[k] - 3, 9, (char) (TEXT + (r * LINES.length + k) * LETTERS.length()), LETTERS.length(), 1);
            provider(s, "pics_low", 17 + 18 * r + 1, 24, (char) (PICS + r * 2 * ART.length), ART.length, 1);
            provider(s, "pics_high", 17 + 18 * r + 2, 32, (char) (PICS + (r * 2 + 1) * ART.length), ART.length, 1);
            if (r < ROWS - 1) for (int k = 0; k < VNAMES.size(); k++) provider(s, "minecraft:" + VFILE.get(VNAMES.get(k)), 17 + 18 * r + 2, 32, (char) (GAME + r * VNAMES.size() + k), 1, 1);
        }
        return s.append("]}").toString();
    }

    private static String q(char c) {
        return String.format("\"\\u%04X\"", (int) c);
    }

    /** One picture with its glyphs in a grid; {@code y} = its top in the menu's window (the title's line is at 6). */
    private static void provider(StringBuilder s, String file, int y, int height, char first, int cols, int rows) {
        s.append(",{\"type\":\"bitmap\",\"file\":\"").append(file.indexOf(':') > 0 ? file : "rlgmng:menu/" + file).append(".png\",\"ascent\":").append(13 - y).append(",\"height\":").append(height).append(",\"chars\":[");
        for (int r = 0; r < rows; r++) {
            s.append(r == 0 ? "\"" : ",\"");
            for (int c = 0; c < cols; c++) s.append(String.format("\\u%04X", first + r * cols + c));
            s.append('"');
        }
        s.append("]}");
    }

    private static BufferedImage clear(int w, int h) {
        return new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
    }

    /**
     * Copies a cell into its sheet. The game takes a glyph as wide as what is drawn in it: a pixel nobody can see in the
     * last column keeps every cell of a sheet equally wide.
     */
    private static void paste(BufferedImage sheet, BufferedImage cell, int x, int y, int w, int h) {
        for (int yy = 0; yy < h; yy++) for (int xx = 0; xx < w; xx++) sheet.setRGB(x + xx, y + yy, cell.getRGB(xx, yy));
        if ((sheet.getRGB(x + w - 1, y + h - 1) >>> 24) == 0) sheet.setRGB(x + w - 1, y + h - 1, 0x01000000);
    }

    private static BufferedImage base(int rows, boolean factory) {
        BufferedImage i = CompassArt.base(rows);
        // the factory's menus: a yellow and black stripe instead of the red line
        if (factory) for (int x = 3; x < 173; x++) for (int y = 2; y < 6; y++) CompassArt.px(i, x, y, (x + y) / 4 % 2 == 0 ? 0xFFF2C230 : 0xFF141216);
        return i;
    }

    private static int dark(int c, double t) {
        return CompassArt.mix(c, BLACK, t);
    }

    /** One piece: cut out of a bigger thing painted the way {@link MenuLook} does it. */
    private static BufferedImage tile(int k, int c) {
        if (k == WELL) {
            BufferedImage i = clear(176, 40);
            CompassArt.slot(i, 0, 0, c);
            return i.getSubimage(7, 17, 18, 18);
        }
        if (k == ONE || k >= CHIP && k < CHIP + 3) {
            int w = k == ONE ? 18 : 54;
            BufferedImage i = clear(w, 18);
            for (int y = 1; y < 17; y++) CompassArt.rect(i, 1, y, w - 2, 1, CompassArt.mix(dark(c, 0.36), dark(c, 0.72), (y - 1) / 15.0));
            for (int y = 1; y < 17; y++) CompassArt.rect(i, 1, y, k == ONE ? 16 : 17, 1, CompassArt.mix(dark(c, 0.66), dark(c, 0.8), (y - 1) / 15.0));
            CompassArt.frame(i, 0, 0, w, 18, CompassArt.mix(c, WHITE, 0.3), dark(c, 0.5));
            return i.getSubimage(k == ONE ? 0 : 18 * (k - CHIP), 0, 18, 18);
        }
        if (k < TALL) {
            BufferedImage i = clear(176, 40);
            CompassArt.label(i, 0, 0, " ", dark(c, 0.08), dark(c, 0.58));
            return i.getSubimage(7 + 18 * (k - TAG), 17, 18, 18);
        }
        if (k < CARD) {
            int part = (k - TALL) / 2, h = 54;
            BufferedImage i = clear(36, h);
            for (int y = 2; y < h - 2; y++) CompassArt.rect(i, 1, y, 32, 1, part == 1 ? dark(c, 0.34) : y < 18 ? CompassArt.mix(dark(c, 0.08), dark(c, 0.34), (y - 2) / 15.0) : CompassArt.mix(dark(c, 0.34), dark(c, 0.6), (y - 36) / 15.0));
            CompassArt.rect(i, 1, 2, 32, 1, CompassArt.mix(c, WHITE, 0.35));
            for (int r = 0; r < 3; r++) for (int q = 0; q < 5; q++) CompassArt.rect(i, 33, 18 * r + 7 + q, q == 2 ? 3 : q == 1 || q == 3 ? 2 : 1, 1, i.getRGB(20, 18 * r + 7 + q));
            return i.getSubimage(18 * ((k - TALL) % 2), 18 * part, 18, 18);
        }
        if (k < STRIP) {
            BufferedImage i = clear(54, 54);
            for (int y = 1; y < 53; y++) CompassArt.rect(i, 1, y, 52, 1, y < 18 ? CompassArt.mix(dark(c, 0.36), dark(c, 0.54), Math.floor((y - 1) / 3.4) / 5) : y < 36 ? dark(c, 0.54) : CompassArt.mix(dark(c, 0.54), dark(c, 0.62), (y - 36) / 8.0));
            CompassArt.frame(i, 0, 0, 54, 54, CompassArt.mix(c, WHITE, 0.25), dark(c, 0.45));
            return i.getSubimage(18 * ((k - CARD) % 3), 18 * ((k - CARD) / 3), 18, 18);
        }
        if (k < TRACK) {
            int h = k < STRIP2 ? 11 : 17, col = (k - STRIP) % 3;
            BufferedImage i = clear(54, 36), f = clear(54, 36);
            for (int y = 35 - h; y < 35; y++) CompassArt.rect(i, 1, y, 52, 1, CompassArt.mix(dark(c, 0.75), BLACK, y == 35 - h ? 0.2 : 0.55));
            CompassArt.frame(f, 0, 0, 54, 36, CompassArt.mix(c, WHITE, 0.25), dark(c, 0.45));
            for (int y = 35 - h; y < 36; y++) for (int x : new int[]{0, 1, 52, 53}) if ((f.getRGB(x, y) >>> 24) > 0) i.setRGB(x, y, f.getRGB(x, y));
            for (int x = 0; x < 54; x++) i.setRGB(x, 35, f.getRGB(x, 35));
            return i.getSubimage(18 * col, 18, 18, 18);
        }
        if (k >= PLAIN) {
            BufferedImage i = clear(54, 18);
            for (int y = 1; y < 17; y++) CompassArt.rect(i, 1, y, 52, 1, CompassArt.mix(dark(c, 0.36), dark(c, 0.72), (y - 1) / 15.0));
            CompassArt.frame(i, 0, 0, 54, 18, CompassArt.mix(c, WHITE, 0.3), dark(c, 0.5));
            return i.getSubimage(18 * (k - PLAIN), 0, 18, 18);
        }
        BufferedImage i = clear(18, 18);
        CompassArt.rect(i, 0, 4, 18, 10, 0xFF08070A);
        CompassArt.rect(i, 0, 5, 18, 8, 0xFF2E2A36);
        return i;
    }

    // ---------------------------------------------------------------- laying it over the menu

    private final TextComponent.Builder out = Component.text();
    private StringBuilder run = new StringBuilder();
    private int ink = 0xFFFFFF, x = 8;

    MenuPaint(int rows, boolean factory) {
        glyph((char) (BASE + (factory ? ROWS : 0) + rows - 1), 0, 176);
    }

    private void ink(int c) {
        if (c == ink) return;
        flush();
        ink = c;
    }

    private void flush() {
        if (!run.isEmpty()) out.append(Component.text(run.toString(), TextColor.color(ink)).font(FONT));
        run = new StringBuilder();
    }

    private void move(int to) {
        int d = Math.abs(to - x);
        for (int k = 7; k >= 0; k--) while (d >= 1 << k) {
            run.append((char) (SPACE + (to < x ? 0 : 8) + k));
            d -= 1 << k;
        }
        x = to;
    }

    private void glyph(char c, int at, int width) {
        move(at);
        run.append(c);
        x = at + width + 1;
    }

    private void piece(int slot, int kind, int colour) {
        pieceAt(7 + slot % 9 * 18, slot / 9, kind, colour);
    }

    private void pieceAt(int left, int row, int kind, int colour) {
        ink(0xFFFFFF);
        glyph((char) (TILES + (row * 9 + colour) * PIECES + kind), left, 18);
    }

    /** The upper left piece of a frame {@code w} pixels wide; the last one may lie over the one before it. */
    private void band(int left, int w, int row, int kind, int colour) {
        for (int k = 0; k * 18 < w; k++) pieceAt(left + Math.min(18 * k, w - 18), row, kind + (k == 0 ? 0 : 18 * k + 18 >= w ? 2 : 1), colour);
    }

    /** Where a button of {@code cols} slots starts and how wide it is; cols 0 = the left half of the menu, -1 = the right one. */
    private static int[] span(int slot, int cols) {
        return cols > 0 ? new int[]{7 + slot % 9 * 18, 18 * cols} : new int[]{cols == 0 ? 7 : 88, 81};
    }

    /** The game's own pictures go last: should one be another width in somebody's game, nothing else moves with it. */
    private final List<Runnable> late = new ArrayList<>();

    /** The menu's title: everything painted and then the words. */
    Component done(Component title) {
        ink(0xFFFFFF);
        late.forEach(Runnable::run);
        move(8);
        flush();
        return Component.text().append(out.build()).append(title).build();
    }

    void well(int slot, int colour) {
        piece(slot, WELL, colour);
    }

    void track(int slot, int n) {
        for (int k = 0; k < n; k++) piece(slot + k, TRACK, GREY);
    }

    /** A button one row high; its first slot is for the icon. */
    void chip(int slot, int cols, int colour, String text) {
        if (cols == 1) {
            piece(slot, ONE, colour);
            return;
        }
        for (int k = 0; k < cols; k++) piece(slot + k, k == 0 ? CHIP : k == cols - 1 ? CHIP + 2 : CHIP + 1, colour);
        words(text, 7 + slot % 9 * 18 + 18, 18 * cols - 19, slot / 9, 6, 3, colour);
    }

    /** A button with a name only. */
    void plain(int slot, int cols, int colour, String text) {
        band(7 + slot % 9 * 18, 18 * cols, slot / 9, PLAIN, colour);
        words(text, 7 + slot % 9 * 18, 18 * cols, slot / 9, 6, 3, colour);
    }

    /** The name of a row or, with more {@code rows}, of a block of them. */
    void tag(int slot, int rows, int colour, String text) {
        for (int r = 0; r < rows; r++) for (int k = 0; k < 2; k++) piece(slot + 9 * r + k, rows == 1 ? TAG + k : TALL + k + (r == 0 ? 0 : r == rows - 1 ? 4 : 2), colour);
        words(text, 7 + slot % 9 * 18 + 1, 33, slot / 9 + (rows - 1) / 2, rows % 2 == 0 ? 12 : 6, rows % 2 == 0 ? 11 : 3, colour);
    }

    /** A big button of at least two rows: the picture (one of {@link #ART} or null) and the name on a dark strip. */
    void card(int slot, int cols, int rows, int colour, String art, String text) {
        int[] at = span(slot, cols);
        int left = at[0], w = at[1], row = slot / 9;
        List<String> l = fit(text, w - 4);
        int strip = l.size() > 1 ? STRIP2 : STRIP;
        for (int r = 0; r < rows; r++) band(left, w, row + r, CARD + (r == 0 ? 0 : r == rows - 1 ? 6 : 3), colour);
        glyph((char) (GLOW + row * 9 + colour), left + (w - 48) / 2, 48);
        picture(art, row, left + w / 2, rows > 2);
        band(left, w, row + rows - 1, strip, colour);
        write(l, left, w, row + rows - 1, 9, 2, colour);
    }

    /** One of {@link #ART}, or the game's own picture of an item; the middle is at {@code cx}. */
    private void picture(String art, int row, int cx, boolean high) {
        if (art == null) return;
        ink(0xFFFFFF);
        int pic = Arrays.asList(ART).indexOf(art), own = pic >= 0 ? -1 : VNAMES.indexOf(art);
        if (pic >= 0) glyph((char) (PICS + (row * 2 + (high ? 1 : 0)) * ART.length + pic), cx - WIDE / 2, WIDE);
        else if (own >= 0 && high) late.add(() -> glyph((char) (GAME + row * VNAMES.size() + own), cx - 16, 2 * VWIDTH.get(art)));
        else MISSING.add(art);
    }

    /** Can this picture be in a card of two rows (with its name under it)? */
    static boolean low(String art) {
        return Arrays.asList(ART).contains(art);
    }

    /** A wide button of two rows: the picture on the left, the name and a softer second text next to it. */
    void tile(int slot, int cols, int colour, String art, String text, String sub) {
        int[] at = span(slot, cols);
        int left = at[0], w = at[1] - 38, x0 = left + 36, row = slot / 9;
        for (int r = 0; r < 2; r++) band(left, at[1], row + r, CARD + (r == 0 ? 0 : 6), colour);
        glyph((char) (GLOW + row * 9 + colour), left - 6, 48);
        picture(art, row, left + 18, true);
        List<String> l = new ArrayList<>(fit(text, w, 3));
        List<String> more = sub == null || sub.isBlank() || l.size() > 2 || !fits(sub, w, l.size() == 2 ? 1 : 2) ? List.of() : fit(sub, w, 2);
        for (String s : more) l.add(s.startsWith("~") ? s : "~" + s);
        int high = 0;
        for (int k = 0; k < l.size(); k++) high += k == 0 ? 5 : (CompassArt.marked(l.get(k)) ? 9 : 7) + (k == l.size() - more.size() ? 2 : 0);
        int y = Math.max(!l.isEmpty() && CompassArt.marked(l.get(0)) ? 4 : 2, (36 - high) / 2);
        for (int k = 0; k < l.size(); k++) {
            if (k > 0) y += (CompassArt.marked(l.get(k)) ? 9 : 7) + (k == l.size() - more.size() ? 2 : 0);
            String s = l.get(k);
            line(s, x0, wide(s), row, y, colour);
        }
    }

    /** How wide a tile's words may be. */
    static int room(int cols) {
        return (cols > 0 ? 18 * cols : 81) - 38;
    }

    /** Centred words with nothing under them. */
    void words(String text, int left, int w, int row, int one, int two, int colour) {
        write(fit(text, w), left, w, row, one, two, colour);
    }

    private void write(List<String> l, int left, int w, int row, int one, int two, int colour) {
        if (l.isEmpty()) return;
        if (l.size() == 1) {
            line(l.get(0), left, w, row, one + (CompassArt.marked(l.get(0)) ? 1 : 0), colour);
            return;
        }
        boolean a = CompassArt.marked(l.get(0)), b = CompassArt.marked(l.get(1));
        int y = two + (a ? 1 : b ? -1 : 0);
        line(l.get(0), left, w, row, y, colour);
        line(l.get(1), left, w, row, y + (!b ? 7 : a ? 8 : 9), colour);
    }

    private void line(String s, int left, int w, int row, int y, int colour) {
        boolean soft = s.startsWith("~");
        if (soft) s = s.substring(1);
        while (y >= 18) {
            y -= 18;
            row++;
        }
        int at = -1;
        for (int k = 0; k < LINES.length; k++) if (LINES[k] <= y) at = k;
        if (at < 0 || row >= ROWS) return;
        int words = soft ? CompassArt.mix(RGB[colour], WHITE, 0.5) & 0xFFFFFF : 0xFFFFFF, cx = left + (w - CompassArt.width(s)) / 2;
        for (char c : s.toCharArray()) {
            if (c == ' ') {
                cx += 3;
                continue;
            }
            int width = CompassArt.width(String.valueOf(c));
            // coins and shards have their own colours
            ink(c == '¤' || c == '◆' ? 0xFFFFFF : words);
            // the glyph has its shadow one pixel to the right; the mark over a thin letter is wider than the letter
            glyph((char) (TEXT + (row * LINES.length + at) * LETTERS.length() + LETTERS.indexOf(c)), cx, width == 1 && CompassArt.marked(String.valueOf(c)) ? 3 : width + 1);
            cx += width + 1;
        }
    }

    // ---------------------------------------------------------------- words

    /** Names that had to be cut, found while painting (tools/menu-check). */
    static final java.util.Set<String> CUT = java.util.Collections.synchronizedSet(new java.util.LinkedHashSet<>());

    /** Only what the small letters can write, in capitals. '|' starts a second line, a line after '~' is in a softer colour. */
    static String clean(String s) {
        StringBuilder b = new StringBuilder();
        for (char c : s.replaceAll("<[^<>]*>", "").toUpperCase(java.util.Locale.ROOT).toCharArray()) {
            if (c == PackArt.COIN || c == '⛁') b.append('¤');
            else if (c == '⬢') b.append('◆');
            else if (c == '|' || c == '~' || LETTERS.indexOf(c) >= 0) b.append(c);
            else if (Character.isWhitespace(c) || c == '\u00A0' || c == '\u202F' || c == '·' || c == '»' || c == '×' || c == '—' || c == '–') b.append(c == '—' || c == '–' ? '-' : c == '×' ? 'X' : ' ');
            else if (Character.isLetter(c)) {
                char plain = java.text.Normalizer.normalize(String.valueOf(c), java.text.Normalizer.Form.NFD).charAt(0);
                if (LETTERS.indexOf(plain) >= 0) b.append(plain);
            }
        }
        return b.toString().replaceAll(" +", " ").replaceAll(" ?\\| ?", "|").trim();
    }

    private static int wide(String s) {
        return CompassArt.width(s.startsWith("~") ? s.substring(1) : s);
    }

    static boolean fits(String text, int w) {
        return fits(text, w, 2);
    }

    static boolean fits(String text, int w, int lines) {
        List<String> l = wrap(clean(text), w, lines, false);
        return l != null;
    }

    static List<String> fit(String text, int w) {
        return fit(text, w, 2);
    }

    /** The words in at most {@code lines} lines of {@code w} pixels; long words are divided, what does not fit at all is cut. */
    static List<String> fit(String text, int w, int lines) {
        String s = text == null ? "" : clean(text);
        if (s.isEmpty()) return List.of();
        int bar = s.indexOf('|');
        List<String> l;
        // what is in brackets is said in the item's own name too
        if (bar < 0 && s.indexOf('(') > 1 && !fits(s, w, lines)) s = s.replaceAll(" ?\\([^)]*\\)?", "");
        if (bar < 0 && !fits(s, w, lines)) for (String[] k : SHORT) if (k[0].equals(s)) s = k[1];
        bar = s.indexOf('|');
        if (bar >= 0) {
            l = new ArrayList<>();
            for (String t : s.split("\\|")) l.add(t);
        } else {
            l = wrap(s, w, lines, false);
            if (l == null) l = wrap(s, w, lines, true);
            if (l == null) {
                l = new ArrayList<>();
                StringBuilder b = new StringBuilder();
                for (String word : s.split(" ")) {
                    if (l.size() < lines - 1 && !b.isEmpty() && wide(b + " " + word) > w) {
                        l.add(b.toString());
                        b.setLength(0);
                    }
                    b.append(b.isEmpty() ? "" : " ").append(word);
                }
                l.add(b.toString());
            }
        }
        for (int k = 0; k < l.size(); k++) if (wide(l.get(k)) > w) {
            CUT.add(s + " (" + w + ")");
            String t = l.get(k);
            while (t.length() > 1 && wide(t + ".") > w) t = t.substring(0, t.length() - 1).trim();
            l.set(k, t + ".");
        }
        return l;
    }

    /** Names that would have to be cut, in shorter words. */
    private static final String[][] SHORT = {
            {"KDE JSOU DIAMANTY?", "NAJÍT|DIAMANTY"}, {"ČARODĚJNICKÝ KLOBOUK", "ČARODĚJ-|NICKÝ"}, {"NASTAVIT DOMOV SEM", "DOMOV|SEM"}, {"PODVÁDĚNÍ / HACKNUTÝ KLIENT", "PODVÁ-|DĚNÍ"},
            {"NEVHODNÉ JMÉNO NEBO SKIN", "JMÉNO|NEBO SKIN"}, {"ODMĚNIT NAHLAŠUJÍCÍHO", "ODMĚNA|HLÁŠENÍ"}, {"NÁSTROJE DO HOTBARU", "NÁSTROJE|ZNOVU"}, {"ODEJÍT BEZ ULOŽENÍ", "ODEJÍT"},
            {"VRÁTIT PŮVODNÍ MAPU", "PŮVODNÍ|MAPA"}, {"TÝMY: POSTELE A SHOPY", "TÝMY"}, {"+ DIAMANTOVÝ GENERÁTOR SEM", "DIAMANTY|SEM"}, {"+ SMARAGDOVÝ GENERÁTOR SEM", "SMARAGDY|SEM"},
            {"SMAZAT NEJBLIŽŠÍ GENERÁTOR", "SMAZAT|ZDROJ"}, {"GENERÁTOR TÝMU SEM", "ZDROJ|SEM"}, {"TELEPORTOVAT SE K HRÁČI", "JÍT|K HRÁČI"}, {"PŘIVÉST HRÁČE K SOBĚ", "PŘIVÉST|KE MNĚ"}, {"TREST PODLE ŠABLONY", "TREST|ŠABLONA"},
            {"JAK EDITOR FUNGUJE", "NÁPOVĚDA"}, {"TELEPORTOVAT K HRÁČI", "JÍT|K HRÁČI"}, {"TELEPORT NA ZÁKLADNU", "NA|ZÁKLADNU"}, {"SPEED BUILDERS - STAVBY", "SPEED|BUILDERS"},
            {"DUELS - ARÉNY A SPAWNY", "DUELS"},
            {"WHERE ARE DIAMONDS?", "FIND|DIAMONDS"}, {"3. THE COMPETITION", "3. COMPE-|TITION"}, {"BRING PLAYER HERE", "BRING|HERE"}, {"GIVE ME COBBLESTONE", "COBBLE-|STONE"}, {"2. THE FIRST ORDER", "2. FIRST|ORDER"}, {"REWARD THE REPORTER", "REWARD|REPORT"}, {"CHEATING / HACKED CLIENT", "CHEATING"}, {"INAPPROPRIATE NAME OR SKIN", "NAME|OR SKIN"},
            {"PLAYERS ON THE WHOLE SERVER", "EVERYONE|ONLINE"}, {"HOW THE EDITOR WORKS", "HELP"}, {"SPEED BUILDERS - BUILDS", "SPEED|BUILDERS"}, {"TOOLS TO THE HOTBAR", "TOOLS|AGAIN"}, {"LEAVE WITHOUT SAVING", "LEAVE"},
            {"RESTORE THE ORIGINAL MAP", "ORIGINAL|MAP"}, {"TEAMS, BEDS AND SHOPS", "TEAMS"}, {"+ DIAMOND GENERATOR HERE", "DIAMONDS|HERE"}, {"+ EMERALD GENERATOR HERE", "EMERALDS|HERE"}, {"DELETE THE NEAREST GENERATOR", "DELETE|SOURCE"},
            {"TEAM SPAWN HERE", "SPAWN|HERE"}, {"TEAM GENERATOR HERE", "SOURCE|HERE"}, {"TELEPORT TO THE BASE", "TO THE|BASE"}, {"DUELS - ARENAS AND SPAWNS", "DUELS"}};

    /** Null when it does not fit. Two lines come out as equally long as they can. */
    private static List<String> wrap(String s, int w, int lines, boolean divide) {
        if (wide(s) <= w) return new ArrayList<>(List.of(s));
        if (lines == 1) return null;
        int best = -1, max = Integer.MAX_VALUE;
        for (int k = s.indexOf(' '); k > 0; k = s.indexOf(' ', k + 1)) {
            int m = Math.max(wide(s.substring(0, k)), wide(s.substring(k + 1)));
            if (m <= w && m < max) {
                max = m;
                best = k;
            }
        }
        if (best > 0) return new ArrayList<>(List.of(s.substring(0, best), s.substring(best + 1)));
        if (lines > 2 && !divide) {
            // as much as fits on the first line, the rest below
            for (int k = s.lastIndexOf(' '); k > 0; k = s.lastIndexOf(' ', k - 1)) if (wide(s.substring(0, k)) <= w) {
                List<String> rest = wrap(s.substring(k + 1), w, lines - 1, false);
                if (rest == null) return null;
                rest.add(0, s.substring(0, k));
                return rest;
            }
            return null;
        }
        if (!divide) return null;
        for (int k = s.length() - 2; k >= 2; k--) {
            if (s.charAt(k) == ' ' || s.charAt(k - 1) == ' ' || !(!vowel(s.charAt(k)) && vowel(s.charAt(k + 1)))) continue;
            if (!Character.isLetter(s.charAt(k)) || !Character.isLetter(s.charAt(k - 1)) || !Character.isLetter(s.charAt(k + 1)) || k > 1 && s.charAt(k - 2) == ' ') continue;
            if (wide(s.substring(0, k) + "-") > w) continue;
            List<String> rest = wrap(s.substring(k), w, lines - 1, lines > 2);
            if (rest == null) continue;
            rest.add(0, s.substring(0, k) + "-");
            return rest;
        }
        return null;
    }

    private static boolean vowel(char c) {
        return "AEIOUYÁÉÍÓÚÝĚŮ".indexOf(c) >= 0;
    }
}
