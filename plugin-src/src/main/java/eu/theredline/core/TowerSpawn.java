package eu.theredline.core;

import eu.theredline.core.Lang.Language;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

/**
 * The spawn of Roguelike Tower: a round plaza in the RLGMNG colours floating in the sky, and north of it the tower
 * itself - five tiers in the materials of the five phases, ledges between them, glowing windows and a crown of
 * red and gold with a spire. A bridge leads to its gate (walking in opens the start menu); in the west the forge of
 * tower upgrades, in the east the hall of records with the three boards.
 */
final class TowerSpawn {

    private static final int VERSION = 1, Y = 100, R = 24;
    /** The tower: centre, radii of its shell, height of a tier. */
    private static final int TX = 0, TZ = -46, TR_OUT = 14, TR_IN = 12, TIER = 26, TOWER_TOP = Y + TIER * 5;
    private static final String HOLO = "tower_holo";

    private final RedlineCore plugin;
    private final TowerGame game;
    private final World w;
    private final Map<Language, List<TextDisplay>> holos = new EnumMap<>(Language.class);
    private TextDisplay[][] boards;

    TowerSpawn(RedlineCore plugin, TowerGame game, World w) {
        this.plugin = plugin;
        this.game = game;
        this.w = w;
        for (Language l : Language.values()) holos.put(l, new ArrayList<>());
        for (int cx = -3; cx <= 2; cx++) for (int cz = -5; cz <= 2; cz++) w.addPluginChunkTicket(cx, cz, plugin);
    }

    Location arrival() {
        return new Location(w, 0.5, Y + 1, 17.5, 180f, -5f);
    }

    /** Standing in the tower's doorway. */
    boolean inGate(Location l) {
        return l.getWorld() == w && Math.abs(l.getX() - 0.5) < 3 && l.getZ() > TZ + TR_IN - 2.5 && l.getZ() < TZ + TR_OUT + 1.2 && l.getY() < Y + 8;
    }

    /** A click on one of the spawn's stations. */
    boolean station(Player p, Block b) {
        Material m = b.getType();
        if ((m == Material.ANVIL || m == Material.SMITHING_TABLE || m == Material.BLAST_FURNACE) && b.getX() < -10) {
            game.perkMenu(p);
            return true;
        }
        if (m == Material.LECTERN && b.getX() > 10) {
            game.statsMenu(p);
            return true;
        }
        if (m == Material.GOLD_BLOCK && b.getX() > 10 && b.getY() == Y + 1) {
            game.topMenu(p);
            return true;
        }
        return m.isInteractable();
    }

    // ================================================================ building

    void build(TowerBuild.Queue q) {
        if (Worlds.needsBuild(plugin, w, "tower_spawn", VERSION)) rebuild(q);
        else holograms();
        Bukkit.getScheduler().runTaskTimer(plugin, this::refresh, 100L, 20L * 30);
        Bukkit.getScheduler().runTaskTimer(plugin, this::ambience, 40L, 5L);
    }

    void rebuild(TowerBuild.Queue q) {
        Map<Long, BlockData> b = new LinkedHashMap<>();
        Random r = new Random(7);
        plaza(b, r);
        tower(b, r);
        forge(b);
        records(b);
        plugin.getLogger().info("Building the Roguelike Tower spawn (" + b.size() + " blocks)...");
        q.add(b, () -> {
            plugin.getLogger().info("Built the Roguelike Tower spawn");
            holograms();
        });
    }

    private static void put(Map<Long, BlockData> b, int x, int y, int z, Material m) {
        b.put(TowerBuild.key(x, y, z), m.createBlockData());
    }

    private static void put(Map<Long, BlockData> b, int x, int y, int z, String data) {
        b.put(TowerBuild.key(x, y, z), Bukkit.createBlockData("minecraft:" + data));
    }

    /** The round plaza: rings and spokes in red, black, white and gold, an island of rock under it, lamps and railings. */
    private void plaza(Map<Long, BlockData> b, Random r) {
        for (int x = -R - 1; x <= R + 1; x++)
            for (int z = -R - 1; z <= R + 1; z++) {
                double d = Math.hypot(x, z);
                if (d > R + 0.5) continue;
                double a = Math.toDegrees(Math.atan2(z, x));
                boolean spoke = false;
                for (int s = 0; s < 8; s++) if (Math.abs(((a - s * 45 + 540) % 360) - 180) < 4.5 && d > 4) spoke = true;
                Material m;
                if (d <= 2.5) m = Material.GOLD_BLOCK;
                else if (d <= 3.5) m = Material.RED_CONCRETE;
                else if (d <= 4.5) m = Material.CHISELED_QUARTZ_BLOCK;
                else if (d > R - 0.5) m = Material.BLACK_CONCRETE;
                else if (d > R - 2.5) m = Material.RED_CONCRETE;
                else if (Math.abs(d - 12) < 0.8) m = Material.RED_NETHER_BRICKS;
                else if (spoke) m = Material.SMOOTH_QUARTZ;
                else m = r.nextInt(6) == 0 ? Material.POLISHED_BLACKSTONE_BRICKS : Material.POLISHED_BLACKSTONE;
                put(b, x, Y, z, m);
                put(b, x, Y - 1, z, Material.DEEPSLATE_TILES);
                // the floating rock under it, narrowing downwards
                int depth = (int) Math.round((R + 1 - d) * 0.55) + r.nextInt(2);
                for (int y = 2; y <= depth; y++) put(b, x, Y - y, z, r.nextInt(5) == 0 ? Material.TUFF : y > depth - 2 ? Material.BLACKSTONE : Material.DEEPSLATE);
                // the railing on the edge (open towards the tower and the stations)
                if (d > R - 0.5) {
                    boolean gap = Math.abs(x) <= 2 && z < 0 || Math.abs(z) <= 2 || Math.abs(x) <= 2 && z > 0;
                    if (!gap) put(b, x, Y + 1, z, Material.RED_NETHER_BRICK_WALL);
                }
            }
        // the emblem: an R of gold in the middle ring... a beacon-like light, kept simple: a lamp in the gold
        put(b, 0, Y, 0, Material.SHROOMLIGHT);
        // lamp posts round the plaza
        for (int i = 0; i < 12; i++) {
            double a = Math.PI * 2 * i / 12 + Math.PI / 12;
            int x = (int) Math.round(Math.cos(a) * 20), z = (int) Math.round(Math.sin(a) * 20);
            for (int y = 1; y <= 3; y++) put(b, x, Y + y, z, Material.POLISHED_BLACKSTONE_WALL);
            put(b, x, Y + 4, z, Material.GOLD_BLOCK);
            put(b, x, Y + 5, z, "lantern[hanging=false]");
        }
        // benches facing the middle (stairs) between the posts
        for (int k = 0; k < 4; k++) {
            int sx = k % 2 == 0 ? 1 : -1, sz = k < 2 ? 1 : -1;
            // two seats side by side on the diagonal, backs to the edge
            for (int i = 0; i < 2; i++) {
                int x = sx * (12 + i), z = sz * (13 - i);
                put(b, x, Y + 1, z, "dark_oak_stairs[facing=" + (sz > 0 ? "south" : "north") + "]");
            }
        }
        // planters with crimson plants
        for (int[] c : new int[][]{{8, 8}, {-8, 8}, {8, -8}, {-8, -8}}) {
            for (int dx = 0; dx <= 1; dx++)
                for (int dz = 0; dz <= 1; dz++) {
                    put(b, c[0] + dx, Y + 1, c[1] + dz, Material.CRIMSON_NYLIUM);
                    put(b, c[0] + dx, Y + 2, c[1] + dz, (dx + dz) % 2 == 0 ? Material.CRIMSON_ROOTS : Material.CRIMSON_FUNGUS);
                }
            put(b, c[0] - 1, Y + 1, c[1], "polished_blackstone_brick_slab[type=bottom]");
            put(b, c[0] + 2, Y + 1, c[1] + 1, "polished_blackstone_brick_slab[type=bottom]");
        }
        // the bridge to the tower
        for (int z = TZ + TR_OUT; z >= -R - 1; z--) {
            for (int x = -3; x <= 3; x++) {
                if (Math.hypot(x, z) <= R - 0.5) continue;
                put(b, x, Y, z, Math.abs(x) == 3 ? Material.RED_NETHER_BRICKS : x == 0 ? Material.RED_CONCRETE : Material.POLISHED_BLACKSTONE_BRICKS);
                put(b, x, Y - 1, z, Material.POLISHED_BLACKSTONE_BRICK_SLAB);
                if (Math.abs(x) == 3) put(b, x, Y + 1, z, z % 3 == 0 ? Material.GOLD_BLOCK : Material.RED_NETHER_BRICK_WALL);
            }
        }
    }

    /** Five tiers, one per phase, a ledge between each, windows, then the crown and the spire. */
    private void tower(Map<Long, BlockData> b, Random r) {
        TowerBuild.Theme[] themes = TowerBuild.Theme.values();
        for (int y = Y - 6; y <= TOWER_TOP; y++) {
            int tier = Math.max(0, Math.min(4, (y - Y) / TIER));
            TowerBuild.Palette p = themes[tier].palette();
            int inTier = (y - Y) - tier * TIER;
            boolean ledge = y >= Y && inTier <= 1 && tier > 0;
            for (int x = -TR_OUT - 3; x <= TR_OUT + 3; x++)
                for (int z = -TR_OUT - 3; z <= TR_OUT + 3; z++) {
                    double d = Math.hypot(x, z);
                    int wx = TX + x, wz = TZ + z;
                    if (y < Y) {
                        // the foot of the tower, sunk into the rock
                        if (d <= TR_OUT + 0.5 - (Y - y) * 0.6) put(b, wx, y, wz, r.nextInt(4) == 0 ? Material.BLACKSTONE : Material.DEEPSLATE_BRICKS);
                        continue;
                    }
                    if (ledge && d > TR_OUT - 0.5 && d <= TR_OUT + 2.2) {
                        put(b, wx, y, wz, inTier == 0 ? p.trim : p.cap);
                        continue;
                    }
                    if (d < TR_IN - 0.5 || d > TR_OUT + 0.5) continue;
                    double a = Math.toDegrees(Math.atan2(z, x)) + 180;
                    // windows: 16 round the tier, tall, glowing
                    boolean window = inTier >= 8 && inTier <= 15 && ((int) Math.floor(a / 22.5) % 2 == 0) && Math.abs(a % 22.5 - 11.25) < 3.5 && d > TR_OUT - 0.6;
                    // buttresses every 45 degrees
                    boolean buttress = Math.abs(((a + 22.5) % 45) - 22.5) < 2.2;
                    Material m;
                    if (window) m = inTier == 8 || inTier == 15 ? p.cap : p.glow;
                    else if (inTier == TIER / 2 + 6) m = p.trim;
                    else if (buttress) m = p.pillar;
                    else m = p.wall[r.nextInt(p.wall.length)];
                    put(b, wx, y, wz, m);
                }
            // a floor inside every tier
            if (inTier == 0) for (int x = -TR_IN; x <= TR_IN; x++) for (int z = -TR_IN; z <= TR_IN; z++)
                if (Math.hypot(x, z) < TR_IN - 0.4) put(b, TX + x, y, TZ + z, p.floor[0]);
        }
        // the roof
        for (int x = -TR_OUT; x <= TR_OUT; x++)
            for (int z = -TR_OUT; z <= TR_OUT; z++) {
                double d = Math.hypot(x, z);
                if (d <= TR_OUT + 0.5) put(b, TX + x, TOWER_TOP, TZ + z, Math.abs(d - 10) < 0.7 ? Material.GOLD_BLOCK : d > TR_OUT - 0.5 ? Material.RED_CONCRETE : Material.BLACK_CONCRETE);
            }
        // the crown: battlements with spikes of red and gold
        for (int i = 0; i < 16; i++) {
            double a = Math.PI * 2 * i / 16;
            int x = (int) Math.round(Math.cos(a) * (TR_OUT - 1)), z = (int) Math.round(Math.sin(a) * (TR_OUT - 1));
            int h = i % 2 == 0 ? 9 : 5;
            for (int y = 1; y <= h; y++) {
                Material m = y == h ? Material.GOLD_BLOCK : y % 3 == 0 ? Material.RED_CONCRETE : Material.RED_NETHER_BRICKS;
                put(b, TX + x, TOWER_TOP + y, TZ + z, m);
                put(b, TX + x + (x > 0 ? -1 : x < 0 ? 1 : 0), TOWER_TOP + y, TZ + z, m);
            }
            put(b, TX + x, TOWER_TOP + h + 1, TZ + z, Material.END_ROD);
        }
        // the spire
        for (int y = 0; y <= 30; y++) {
            double rad = 7 - y * 0.23;
            for (int x = -7; x <= 7; x++)
                for (int z = -7; z <= 7; z++) {
                    double d = Math.hypot(x, z);
                    if (d > rad + 0.5 || d < rad - 1.2) continue;
                    put(b, TX + x, TOWER_TOP + y, TZ + z, y % 6 == 5 ? Material.GOLD_BLOCK : (x + z + y) % 7 == 0 ? Material.REDSTONE_LAMP : Material.RED_NETHER_BRICKS);
                }
        }
        put(b, TX, TOWER_TOP + 31, TZ, Material.GOLD_BLOCK);
        put(b, TX, TOWER_TOP + 32, TZ, Material.SEA_LANTERN);
        put(b, TX, TOWER_TOP + 33, TZ, Material.LIGHTNING_ROD);
        // the gate on the south side: an arch of gold and quartz, a dark portal plane inside
        int gz = TZ + TR_OUT;
        for (int x = -4; x <= 4; x++)
            for (int y = 1; y <= 9; y++)
                for (int z = TZ + TR_IN - 2; z <= gz + 1; z++) {
                    boolean inside = Math.abs(x) <= 2 && y <= 6 + (Math.abs(x) <= 1 ? 1 : 0);
                    boolean frame = !inside && (Math.abs(x) <= 3 && y <= 8);
                    if (z == gz + 1) {
                        if (frame) put(b, TX + x, Y + y, z, y == 8 || Math.abs(x) == 3 ? Material.GOLD_BLOCK : Material.CHISELED_QUARTZ_BLOCK);
                        continue;
                    }
                    if (inside) put(b, TX + x, Y + y, z, z == TZ + TR_IN - 2 ? Material.CRYING_OBSIDIAN : Material.AIR);
                }
        for (int x = -2; x <= 2; x++) for (int z = TZ + TR_IN - 2; z <= gz + 1; z++) put(b, TX + x, Y, z, x == 0 ? Material.RED_CONCRETE : Material.GOLD_BLOCK);
        put(b, TX - 4, Y + 1, gz + 2, "soul_campfire[lit=true]");
        put(b, TX + 4, Y + 1, gz + 2, "soul_campfire[lit=true]");
        put(b, TX - 4, Y, gz + 2, Material.POLISHED_BLACKSTONE);
        put(b, TX + 4, Y, gz + 2, Material.POLISHED_BLACKSTONE);
    }

    /** West: the forge of tower upgrades under a canopy. */
    private void forge(Map<Long, BlockData> b) {
        int cx = -18;
        for (int x = cx - 3; x <= cx + 3; x++)
            for (int z = -3; z <= 3; z++) {
                put(b, x, Y, z, Math.abs(x - cx) == 3 || Math.abs(z) == 3 ? Material.RED_NETHER_BRICKS : Material.POLISHED_BLACKSTONE_BRICKS);
                if (Math.abs(x - cx) == 3 && Math.abs(z) == 3) for (int y = 1; y <= 4; y++) put(b, x, Y + y, z, Material.QUARTZ_PILLAR);
                put(b, x, Y + 5, z, Math.abs(x - cx) == 3 || Math.abs(z) == 3 ? Material.GOLD_BLOCK : Material.RED_NETHER_BRICK_SLAB);
            }
        put(b, cx, Y + 1, 0, "anvil[facing=north]");
        put(b, cx - 1, Y + 1, -2, Material.SMITHING_TABLE);
        put(b, cx - 1, Y + 1, 2, "blast_furnace[facing=east,lit=true]");
        put(b, cx - 2, Y + 1, 0, Material.LAVA_CAULDRON);
        put(b, cx + 1, Y + 4, -1, "lantern[hanging=true]");
        put(b, cx + 1, Y + 4, 1, "lantern[hanging=true]");
        put(b, cx - 2, Y + 1, -2, Material.BARREL);
        put(b, cx - 2, Y + 1, 2, Material.GRINDSTONE);
    }

    /** East: the hall of records - a lectern for your stats and a gold pedestal for the boards. */
    private void records(Map<Long, BlockData> b) {
        int cx = 18;
        for (int x = cx - 3; x <= cx + 3; x++)
            for (int z = -6; z <= 6; z++) {
                put(b, x, Y, z, Math.abs(x - cx) == 3 || Math.abs(z) == 6 ? Material.RED_NETHER_BRICKS : Material.SMOOTH_QUARTZ);
                if (x == cx + 3 && Math.abs(z) % 4 == 2) for (int y = 1; y <= 5; y++) put(b, x, Y + y, z, y == 5 ? Material.GOLD_BLOCK : Material.QUARTZ_PILLAR);
            }
        put(b, cx - 1, Y + 1, 0, "lectern[facing=west]");
        put(b, cx + 1, Y + 1, 0, Material.GOLD_BLOCK);
        for (int z : new int[]{-4, 0, 4}) {
            put(b, cx + 2, Y + 1, z, Material.POLISHED_BLACKSTONE);
            put(b, cx + 2, Y + 2, z, Material.CHISELED_POLISHED_BLACKSTONE);
        }
    }

    // ================================================================ holograms

    private TextDisplay holo(Location at, Language l, int width) {
        TextDisplay d = w.spawn(at, TextDisplay.class, x -> {
            x.setPersistent(false);
            x.setVisibleByDefault(false);
            x.setBillboard(Display.Billboard.CENTER);
            x.setShadowed(true);
            x.setLineWidth(width);
            x.setBackgroundColor(Color.fromARGB(120, 10, 8, 12));
            x.addScoreboardTag(HOLO);
        });
        holos.get(l).add(d);
        return d;
    }

    private void holograms() {
        for (Entity e : w.getEntities()) if (e.getScoreboardTags().contains(HOLO)) e.remove();
        for (List<TextDisplay> l : holos.values()) l.clear();
        boards = new TextDisplay[Language.values().length][3];
        for (Language l : Language.values()) {
            boolean c = l == Language.CS;
            holo(new Location(w, 0.5, Y + 9.6, TZ + TR_OUT + 2.5), l, 260).text(Text.mm("<gradient:#ff3b3b:#ffb03b><bold>" + PackIcons.title("ROGUELIKE TOWER") + "</bold></gradient>\n"
                    + (c ? "<white>▶ Projdi branou ◀\n<gray>Denní výzva · Volný výstup" : "<white>▶ Walk through the gate ◀\n<gray>Daily Challenge · Free Climb")));
            holo(new Location(w, 0.5, Y + 3.2, 12.5), l, 240).text(Text.mm(c
                    ? "<gradient:#ff3b3b:#ffb03b><bold>REDLINE ORIGINALS</bold></gradient>\n<white>25 pater · 5 fází · 5 bossů\n<gray>Po každém patře 1 ze 3 vylepšení.\n<gray>Jak vysoko se dostaneš?"
                    : "<gradient:#ff3b3b:#ffb03b><bold>REDLINE ORIGINALS</bold></gradient>\n<white>25 floors · 5 phases · 5 bosses\n<gray>1 of 3 upgrades after every floor.\n<gray>How high can you climb?"));
            holo(new Location(w, -17.5, Y + 6.8, 0.5), l, 200).text(Text.mm(c ? "<gold><bold>KOVÁRNA VYLEPŠENÍ</bold>\n<gray>Klikni na kovadlinu" : "<gold><bold>THE UPGRADE FORGE</bold>\n<gray>Click the anvil"));
            holo(new Location(w, 17.5, Y + 3.2, 0.5), l, 200).text(Text.mm(c ? "<aqua><bold>SÍŇ REKORDŮ</bold>\n<gray>Pult: tvoje statistiky\n<gray>Zlatý blok: žebříčky" : "<aqua><bold>HALL OF RECORDS</bold>\n<gray>Lectern: your stats\n<gray>Gold block: the boards"));
            int li = l.ordinal();
            boards[li][0] = holo(new Location(w, 20.5, Y + 4.6, -3.5), l, 170);
            boards[li][1] = holo(new Location(w, 20.5, Y + 4.6, 0.5), l, 170);
            boards[li][2] = holo(new Location(w, 20.5, Y + 4.6, 4.5), l, 170);
        }
        refresh();
        for (Player p : w.getPlayers()) show(p);
    }

    private void refresh() {
        if (boards == null) return;
        for (Language l : Language.values()) {
            boolean c = l == Language.CS;
            TextDisplay[] bs = boards[l.ordinal()];
            text(bs[0], c ? "<gold><bold>DNES</bold> <gray>Denní výzva" : "<gold><bold>TODAY</bold> <gray>Daily", game.data.top(false, 8), c);
            text(bs[1], c ? "<yellow><bold>TENTO TÝDEN" : "<yellow><bold>THIS WEEK", game.data.top(true, 8), c);
            text(bs[2], c ? "<aqua><bold>NAVŽDY</bold> <gray>Volný výstup" : "<aqua><bold>ALL TIME</bold> <gray>Free", game.data.topFree(8), c);
        }
    }

    private void text(TextDisplay d, String title, List<Map.Entry<java.util.UUID, Long>> top, boolean c) {
        if (d == null || !d.isValid()) return;
        StringBuilder sb = new StringBuilder(title);
        String[] medal = {"<gold>", "<#c0c0c0>", "<#cd7f32>"};
        for (int i = 0; i < 8; i++) {
            sb.append("\n").append(i < 3 ? medal[i] : "<gray>").append("#").append(i + 1).append(" ");
            if (i < top.size()) sb.append("<white>").append(game.data.name(top.get(i).getKey())).append(" <dark_gray>· <yellow>").append(TowerData.floorOf(top.get(i).getValue()));
            else sb.append("<dark_gray>???");
        }
        d.text(Text.mm(sb.toString()));
    }

    void show(Player p) {
        Language mine = Lang.of(p);
        for (Map.Entry<Language, List<TextDisplay>> e : holos.entrySet())
            for (TextDisplay d : e.getValue()) {
                if (!d.isValid()) continue;
                if (e.getKey() == mine) p.showEntity(plugin, d);
                else p.hideEntity(plugin, d);
            }
    }

    void hide(Player p) {
        for (List<TextDisplay> l : holos.values()) for (TextDisplay d : l) if (d.isValid()) p.hideEntity(plugin, d);
    }

    /** The gate shimmers, the braziers smoke. */
    private void ambience() {
        if (w.getPlayers().isEmpty()) return;
        w.spawnParticle(Particle.REVERSE_PORTAL, new Location(w, 0.5, Y + 3.5, TZ + TR_IN - 0.5), 25, 1.4, 1.8, 0.6, 0.02);
        w.spawnParticle(Particle.DUST, new Location(w, 0.5, Y + 3.5, TZ + TR_OUT + 0.5), 8, 1.6, 2, 0.2, 0, new Particle.DustOptions(Color.fromRGB(255, 50, 50), 1.2f));
        w.spawnParticle(Particle.END_ROD, new Location(w, 0.5, Y + 1.5, 0.5), 2, 1.5, 0.5, 1.5, 0.01);
    }
}
