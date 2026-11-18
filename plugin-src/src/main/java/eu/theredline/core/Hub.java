package eu.theredline.core;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.persistence.PersistentDataType;

import java.io.File;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;

/**
 * The hand-built hub (DwellingFox "Hub 180x180", resources/hub/hub.schem), pasted once into the lobby
 * world 1000 blocks east of the old floating islands, which stay for the PvP colosseum and the Hall of
 * Fame. Switch with lobby.layout: hub | islands.
 *
 * <pre>
 *  local coordinates (world x = HX + x, z = HZ + z), the courtyard in front of the castle gate:
 *  five coloured 3x3 platforms (x 46-49, z 12/16/20/24/28) with the minigame NPCs, the long pool west
 *  of them (fishing), the open plaza x 53-66, z 8-32 (spawn in the middle, looking at the platforms),
 *  NPC rows along its north and south edges, the Mystery Crate south-west and the logo banner on top
 *  of the gate in the east (where the map's fox picture was).
 * </pre>
 */
public final class Hub {
    private Hub() {}

    public static final int HX = 1000, HZ = 0, VERSION = 1;
    /** Ground level of the hub: players stand at GROUND + 1 = LobbyBuilder.Y + 1 on the plaza. */
    public static final int GROUND = 101;
    /** Courtyard area kept loaded (NPCs and displays are not saved, so their chunks must not unload). */
    private static final int[] KEEP = {HX + 28, HZ - 8, HX + 80, HZ + 48};

    public static boolean on() {
        RedlineCore p = RedlineCore.get();
        return p == null || !"islands".equalsIgnoreCase(p.getConfig().getString("lobby.layout", "hub"));
    }

    private static double[] at(double x, double z, float yaw, double y) {
        return new double[]{HX + x, HZ + z, yaw, y};
    }

    /** Moves every lobby position into the hub. Called once on enable, before the lobby starts. */
    public static void applyLayout() {
        var s = LobbyBuilder.SPOTS;
        s.clear();
        int plaza = LobbyBuilder.Y + 1, platform = LobbyBuilder.Y + 2;
        // the five platforms, north to south, looking east at the plaza
        s.put("bb", at(48.5, 12.5, -90, platform));
        s.put("spy", at(47.5, 16.5, -90, platform));
        s.put("bw", at(46.5, 20.5, -90, platform));
        s.put("ttt", at(47.5, 24.5, -90, platform));
        // Bublina, the second main game
        s.put("bubble", at(48.5, 28.5, -90, platform));
        // the server's first main game: on the golden pillar right in front of the spawn, looking at it
        s.put("dis", at(52.5, 20.5, -90, platform));
        // two more platforms at the ends of the stage's arc (built by extraPlatforms)
        s.put("pillars", at(48.5, 8.5, -90, platform));
        s.put("spb", at(48.5, 32.5, -90, platform));
        // north edge of the plaza on pedestals, looking south: the worlds of their own
        s.put("survival", at(52.5, 9.5, 0, platform));
        s.put("skyblock", at(56.5, 9.5, 0, platform));
        s.put("tycoon", at(60.5, 9.5, 0, platform));
        // south edge on pedestals, looking north: the other minigames
        s.put("blockparty", at(52.5, 31.5, 180, platform));
        s.put("pvp", at(56.5, 31.5, 180, platform));
        s.put("parkour", at(60.5, 31.5, 180, platform));
        s.put("pg", at(64.5, 31.5, 180, platform));
        // Roguelike Tower: the pedestal Party Games left (moved on the live server); same default spot, a config move wins
        s.put("tower", at(64.5, 31.5, 180, platform));
        // in the gate, looking west at the spawn: quests, the daily offer and parties
        s.put("quests", at(66.5, 16.5, 90, plaza));
        s.put("dshop", at(66.5, 20.5, 90, plaza));
        s.put("party", at(66.5, 24.5, 90, plaza));
        // beside the gate, looking west at the spawn
        s.put("selector", at(65.5, 14.5, 90, plaza));
        s.put("wardrobe", at(65.5, 26.5, 90, plaza));
        // fishing is on the pirate ship west of the courtyard (deck at y 85, the sea below)
        s.put("fisher", at(-57.5, 42.5, -90, SHIP_DECK + 1));
        // the two plaza corners by the gate, looking in at the middle
        s.put("levels", at(65.5, 12.5, 90, plaza));
        s.put("discord", at(65.5, 28.5, 90, plaza));
        // the tour guide, in front of the spawn, looking at it
        s.put("tutorial", at(58.5, 14.5, 0, plaza));
        // the VIP host opposite the guide, looking at the spawn too
        s.put("vip", at(58.5, 26.5, 180, plaza));
        // voting on CraftList (a free crate), beside the VIP host
        s.put("vote", at(61.5, 26.5, 180, plaza));
        LobbyBuilder.PADS.clear();
        LobbyBuilder.CASINO_DOOR[0] = Integer.MIN_VALUE;
        LobbyBuilder.CRATE[0] = HX + 51;
        LobbyBuilder.CRATE[1] = HZ + 38;
        LobbyBuilder.POND[0] = HX - 58;
        LobbyBuilder.POND[1] = HZ + 38;
    }

    public static Location spawn(World w) {
        return new Location(w, HX + 58.5, LobbyBuilder.Y + 1, HZ + 20.5, 90f, 0f);
    }

    public static Location crateSpot(World w) {
        return new Location(w, HX + 55.5, LobbyBuilder.Y + 1, HZ + 38.5, 90f, 10f);
    }

    /** Top of the pirate ship's deck. */
    public static final int SHIP_DECK = 85;

    public static Location pondSpot(World w) {
        return new Location(w, HX - 57.5, SHIP_DECK + 1, HZ + 38.5, -90f, 15f);
    }

    /** The logo banner on the gate: 7 x 4 map tiles facing west, top-left tile here (z grows to the right). */
    public static final int BANNER_X = HX + 69, BANNER_Y_TOP = 114, BANNER_Z0 = HZ + 17;

    /** Above the banner, for the RLGMNG.eu title and the Christmas greeting. */
    public static Location bannerTop(World w, double up) {
        return new Location(w, BANNER_X + 0.4, BANNER_Y_TOP + 1 + up, BANNER_Z0 + 3.5);
    }

    // ---------------------------------------------------------------- building

    /** Pastes the hub if this world doesn't have the current version, then the banner wall. */
    private static void keepLoaded(RedlineCore plugin, World w) {
        for (int cx = KEEP[0] >> 4; cx <= KEEP[2] >> 4; cx++) for (int cz = KEEP[1] >> 4; cz <= KEEP[3] >> 4; cz++) w.addPluginChunkTicket(cx, cz, plugin);
    }

    public static void ensure(RedlineCore plugin, World w) {
        keepLoaded(plugin, w);
        NamespacedKey key = new NamespacedKey(plugin, "hub_version");
        Integer v = w.getPersistentDataContainer().get(key, PersistentDataType.INTEGER);
        if (v != null && v == VERSION) {
            extraPlatforms(plugin, w);
            crestRoof(plugin, w);
            roofText(plugin, w);
            return;
        }
        File f = plugin.cache("hub.schem");
        try (InputStream in = plugin.getResource("hub/hub.schem")) {
            if (in == null) {
                plugin.getLogger().warning("hub/hub.schem missing from the plugin jar");
                return;
            }
            Files.copy(in, f.toPath(), StandardCopyOption.REPLACE_EXISTING);
            long t = System.currentTimeMillis();
            Schematic sc = Schematic.load(f);
            int x0 = HX - sc.width / 2, z0 = HZ - sc.length / 2, y0 = GROUND + sc.offset[1];
            plugin.getLogger().info("Building the hub (first start, takes a minute)...");
            sc.paste(plugin, w, x0, y0, z0, false, () -> {
                keepLoaded(plugin, w);
                banner(w);
                extraPlatforms(plugin, w);
                crestRoof(plugin, w);
                roofText(plugin, w);
                w.getPersistentDataContainer().set(key, PersistentDataType.INTEGER, VERSION);
                w.save();
                plugin.getLogger().info("Built the hub (" + sc.width + "x" + sc.height + "x" + sc.length + ") in " + (System.currentTimeMillis() - t) / 1000 + " s");
            });
        } catch (Exception e) {
            plugin.getLogger().warning("Could not build the hub: " + e);
        }
    }

    /** Where the big R-in-a-shield crest floats above the gate, facing the courtyard (west). */
    public static Location crestSpot(World w) {
        return new Location(w, HX + 75.5, BANNER_Y_TOP + 8.5, BANNER_Z0 + 3.5, -90f, 0f); // the item model's front faces the entity's back
    }

    /**
     * Once: two more NPC platforms like the map's five (3x3 concrete in a ring of smooth stone slabs,
     * one block above the plaza), at both ends of the stage's arc - Pillars in the north, Speed Builders
     * in the south - so every minigame has its own.
     */
    private static void extraPlatforms(RedlineCore plugin, World w) {
        if (Worlds.needsBuild(plugin, w, "hub_platforms", 1)) build(plugin, w, new Object[][]{{48, 8, Material.PURPLE_CONCRETE}, {48, 32, Material.CYAN_CONCRETE}});
        // the plaza rows: survival, skyblock, factory in the north; block party, duels, parkour, party games in the south
        if (Worlds.needsBuild(plugin, w, "hub_pedestals", 1)) build(plugin, w, new Object[][]{
                {52, 9, Material.GREEN_CONCRETE}, {56, 9, Material.LIGHT_BLUE_CONCRETE}, {60, 9, Material.RED_CONCRETE}, {64, 9, Material.YELLOW_CONCRETE},
                {52, 31, Material.MAGENTA_CONCRETE}, {56, 31, Material.ORANGE_CONCRETE}, {60, 31, Material.LIME_CONCRETE}, {64, 31, Material.PINK_CONCRETE}});
    }

    /** NPC pedestals like the map's own: 3x3 concrete in a ring of smooth stone slabs, one block above the plaza. */
    private static void build(RedlineCore plugin, World w, Object[][] platforms) {
        int y = GROUND;
        for (Object[] pf : platforms) {
            int cx = HX + (int) pf[0], cz = HZ + (int) pf[1];
            for (int dx = -2; dx <= 2; dx++)
                for (int dz = -2; dz <= 2; dz++) {
                    boolean middle = Math.abs(dx) <= 1 && Math.abs(dz) <= 1;
                    w.getBlockAt(cx + dx, y, cz + dz).setBlockData(middle ? ((Material) pf[2]).createBlockData()
                            : Bukkit.createBlockData("minecraft:smooth_stone_slab[type=bottom]"), false);
                    // flowers and tall grass on the spot go
                    for (int up = 1; up <= 2; up++) w.getBlockAt(cx + dx, y + up, cz + dz).setType(Material.AIR, false);
                }
        }
        w.save();
        plugin.getLogger().info("Built " + platforms.length + " NPC pedestals in the hub");
    }

    /** Once: the map author's fox lying on the gate roof comes off (the crest replaces it). */
    private static void crestRoof(RedlineCore plugin, World w) {
        NamespacedKey key = new NamespacedKey(plugin, "hub_crest");
        if (w.getPersistentDataContainer().has(key, PersistentDataType.INTEGER)) return;
        int removed = 0;
        for (int x = HX + 68; x <= HX + 83; x++) for (int z = HZ + 9; z <= HZ + 31; z++) for (int y = BANNER_Y_TOP - 3; y <= BANNER_Y_TOP + 6; y++) {
            Block b = w.getBlockAt(x, y, z);
            String n = b.getType().name();
            boolean fox = n.startsWith("ORANGE_") || n.equals("WHITE_WOOL") || n.equals("WHITE_CONCRETE") || n.equals("BLACK_WOOL")
                    || n.equals("BLACK_CARPET") || n.equals("QUARTZ_BLOCK") || n.equals("TERRACOTTA") || n.startsWith("BROWN_");
            // the logo banner's own frame sits at BANNER_X + 1 and is never fox-coloured, so it stays
            if (fox) {
                b.setType(Material.AIR, false);
                removed++;
            }
        }
        w.getPersistentDataContainer().set(key, PersistentDataType.INTEGER, 1);
        w.save();
        plugin.getLogger().info("Removed the fox from the gate roof (" + removed + " blocks)");
    }

    /** 5-7 wide, 7 rows (each row is two blocks tall on the roof), strokes two blocks thick like the map's letters. */
    private static final String[][] ROOF_FONT = {
            {"####.", "##.##", "##.##", "####.", "##.#.", "##.##", "##.##"},                      // R
            {"##...", "##...", "##...", "##...", "##...", "##...", "#####"},                      // L
            {".####", "##...", "##...", "##.##", "##.##", "##.##", ".####"},                      // G
            {"##...##", "###.###", "##.#.##", "##...##", "##...##", "##...##", "##...##"},        // M
            {"##..##", "###.##", "######", "##.###", "##..##", "##..##", "##..##"},               // N
            {".####", "##...", "##...", "##.##", "##.##", "##.##", ".####"}};                     // G

    /**
     * Once: the map author's "HUB" on the castle roof becomes "RLGMNG". The letters stand out of the
     * sloped roof as two quartz blocks with a sea lantern behind, so the new ones are built the same way.
     */
    private static void roofText(RedlineCore plugin, World w) {
        NamespacedKey key = new NamespacedKey(plugin, "hub_roof_text");
        if (w.getPersistentDataContainer().has(key, PersistentDataType.INTEGER)) return;
        int x0 = HX + 78, x1 = HX + 92, top = 157, bottom = 144;
        // take the old letters off (quartz, and the lantern right behind it)
        for (int y = bottom - 2; y <= top + 2; y++) for (int z = HZ - 2; z <= HZ + 42; z++) {
            boolean quartz = false;
            for (int x = x0; x <= x1; x++) {
                Block b = w.getBlockAt(x, y, z);
                if (b.getType() == Material.QUARTZ_BLOCK) {
                    b.setType(Material.AIR, false);
                    quartz = true;
                } else {
                    if (quartz && b.getType() == Material.SEA_LANTERN) b.setType(Material.AIR, false);
                    quartz = false;
                }
            }
        }
        int width = -1;
        for (String[] g : ROOF_FONT) width += g[0].length() + 1;
        int z = HZ + 21 - width / 2;
        for (String[] g : ROOF_FONT) {
            for (int c = 0; c < g[0].length(); c++, z++) for (int y = bottom; y <= top; y++) {
                if (g[(top - y) / 2].charAt(c) != '#') continue;
                int roof = x0;
                while (roof <= x1 && w.getBlockAt(roof, y, z).getType().isAir()) roof++;
                if (roof > x1 || roof - 3 < x0) continue;
                w.getBlockAt(roof - 3, y, z).setType(Material.QUARTZ_BLOCK, false);
                w.getBlockAt(roof - 2, y, z).setType(Material.QUARTZ_BLOCK, false);
                w.getBlockAt(roof - 1, y, z).setType(Material.SEA_LANTERN, false);
            }
            z++;
        }
        w.getPersistentDataContainer().set(key, PersistentDataType.INTEGER, 1);
        w.save();
        plugin.getLogger().info("Castle roof now reads RLGMNG");
    }

    /** Takes the map author's fox picture off the gate and puts up a dark frame for our logo. */
    private static void banner(World w) {
        for (int x = BANNER_X - 1; x <= BANNER_X + 2; x++) for (int z = BANNER_Z0 - 4; z <= BANNER_Z0 + 10; z++) for (int y = BANNER_Y_TOP - 4; y <= BANNER_Y_TOP + 2; y++) {
            Block b = w.getBlockAt(x, y, z);
            String n = b.getType().name();
            if (y > BANNER_Y_TOP - 4 && (n.endsWith("_WOOL") || n.endsWith("_CARPET") || n.endsWith("_CONCRETE") || n.endsWith("_CONCRETE_POWDER") || n.equals("QUARTZ_BLOCK")))
                b.setType(Material.AIR, false);
        }
        // backing wall one block behind the frames, with a red border
        int bx = BANNER_X + 1;
        for (int z = BANNER_Z0 - 1; z <= BANNER_Z0 + 7; z++) for (int y = BANNER_Y_TOP - 4; y <= BANNER_Y_TOP + 1; y++) {
            boolean edge = z == BANNER_Z0 - 1 || z == BANNER_Z0 + 7 || y == BANNER_Y_TOP - 4 || y == BANNER_Y_TOP + 1;
            w.getBlockAt(bx, y, z).setBlockData(Bukkit.createBlockData(edge ? "minecraft:red_nether_bricks" : "minecraft:polished_blackstone"), false);
        }
        for (int z : new int[]{BANNER_Z0 - 1, BANNER_Z0 + 7}) w.getBlockAt(bx, BANNER_Y_TOP + 2, z).setBlockData(Bukkit.createBlockData("minecraft:lantern"), false);
    }
}
