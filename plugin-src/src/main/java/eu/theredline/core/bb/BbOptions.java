package eu.theredline.core.bb;

import eu.theredline.core.Items;
import eu.theredline.core.Lang;
import eu.theredline.core.Menu;
import eu.theredline.core.MenuPaint;
import eu.theredline.core.PackArt;
import eu.theredline.core.RedlineCore;
import eu.theredline.core.Sfx;
import eu.theredline.core.Text;
import io.papermc.paper.dialog.Dialog;
import io.papermc.paper.registry.data.dialog.ActionButton;
import io.papermc.paper.registry.data.dialog.DialogBase;
import io.papermc.paper.registry.data.dialog.action.DialogAction;
import io.papermc.paper.registry.data.dialog.body.DialogBody;
import io.papermc.paper.registry.data.dialog.input.DialogInput;
import io.papermc.paper.registry.data.dialog.type.DialogType;
import net.kyori.adventure.text.event.ClickCallback;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.WeatherType;
import org.bukkit.block.Biome;
import org.bukkit.block.TileState;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.IntConsumer;

/**
 * Build options (as on Hypixel): the floor of the plot, particle emitters, decorative heads, the time of day, the
 * weather, the biome and the sound. What everyone sees and hears while that plot is judged.
 */
final class BbOptions {
    static final int MAX_PARTICLES = 20, MAX_MIX = 5;

    private static final Material[][] FLOORS = {
            {Material.GRASS_BLOCK, Material.DIRT, Material.COARSE_DIRT, Material.ROOTED_DIRT, Material.PODZOL, Material.MYCELIUM, Material.MUD, Material.MOSS_BLOCK, Material.PALE_MOSS_BLOCK,
                    Material.SAND, Material.RED_SAND, Material.GRAVEL, Material.CLAY, Material.SNOW_BLOCK, Material.ICE, Material.PACKED_ICE, Material.BLUE_ICE, Material.HAY_BLOCK,
                    Material.STONE, Material.GRANITE, Material.DIORITE, Material.ANDESITE, Material.DEEPSLATE, Material.CALCITE, Material.TUFF, Material.DRIPSTONE_BLOCK, Material.OBSIDIAN,
                    Material.NETHERRACK, Material.SOUL_SOIL, Material.CRIMSON_NYLIUM, Material.WARPED_NYLIUM, Material.MAGMA_BLOCK, Material.END_STONE, Material.SCULK, Material.WATER, Material.LAVA},
            {Material.OAK_PLANKS, Material.SPRUCE_PLANKS, Material.BIRCH_PLANKS, Material.JUNGLE_PLANKS, Material.ACACIA_PLANKS, Material.DARK_OAK_PLANKS, Material.MANGROVE_PLANKS, Material.CHERRY_PLANKS, Material.PALE_OAK_PLANKS,
                    Material.BAMBOO_PLANKS, Material.BAMBOO_MOSAIC, Material.CRIMSON_PLANKS, Material.WARPED_PLANKS, Material.COBBLESTONE, Material.MOSSY_COBBLESTONE, Material.STONE_BRICKS, Material.MOSSY_STONE_BRICKS, Material.SMOOTH_STONE,
                    Material.POLISHED_GRANITE, Material.POLISHED_DIORITE, Material.POLISHED_ANDESITE, Material.DEEPSLATE_TILES, Material.DEEPSLATE_BRICKS, Material.TUFF_BRICKS, Material.BRICKS, Material.MUD_BRICKS, Material.RESIN_BRICKS,
                    Material.SMOOTH_SANDSTONE, Material.SMOOTH_RED_SANDSTONE, Material.QUARTZ_BLOCK, Material.QUARTZ_BRICKS, Material.PRISMARINE_BRICKS, Material.DARK_PRISMARINE, Material.PURPUR_BLOCK, Material.POLISHED_BLACKSTONE_BRICKS, Material.END_STONE_BRICKS},
            {Material.WHITE_CONCRETE, Material.LIGHT_GRAY_CONCRETE, Material.GRAY_CONCRETE, Material.BLACK_CONCRETE, Material.BROWN_CONCRETE, Material.RED_CONCRETE, Material.ORANGE_CONCRETE, Material.YELLOW_CONCRETE, Material.LIME_CONCRETE,
                    Material.GREEN_CONCRETE, Material.CYAN_CONCRETE, Material.LIGHT_BLUE_CONCRETE, Material.BLUE_CONCRETE, Material.PURPLE_CONCRETE, Material.MAGENTA_CONCRETE, Material.PINK_CONCRETE, Material.WHITE_WOOL, Material.RED_WOOL,
                    Material.WHITE_GLAZED_TERRACOTTA, Material.LIGHT_BLUE_GLAZED_TERRACOTTA, Material.ORANGE_GLAZED_TERRACOTTA, Material.CYAN_GLAZED_TERRACOTTA, Material.PURPLE_GLAZED_TERRACOTTA, Material.GLASS, Material.LIGHT_BLUE_STAINED_GLASS, Material.TINTED_GLASS, Material.SLIME_BLOCK,
                    Material.IRON_BLOCK, Material.GOLD_BLOCK, Material.DIAMOND_BLOCK, Material.EMERALD_BLOCK, Material.LAPIS_BLOCK, Material.AMETHYST_BLOCK, Material.COPPER_BLOCK, Material.GLOWSTONE, Material.SEA_LANTERN}};
    private static final String[][] FLOOR_TABS = {{"PŘÍRODA", "NATURE"}, {"STAVBA", "BUILDING"}, {"BARVY", "COLOURS"}, {"VLASTNÍ", "YOUR OWN"}};
    private static final Material[] FLOOR_TAB_ICONS = {Material.GRASS_BLOCK, Material.STONE_BRICKS, Material.PINK_CONCRETE, Material.PAINTING};

    /** How the blocks of a floor of one's own are laid. */
    enum Pattern {
        MIX(Material.GRAVEL, "Náhodná směs", "Random mix"), CHECKER(Material.BLACK_CONCRETE, "Šachovnice", "Checkerboard"), STRIPES(Material.RAIL, "Pruhy", "Stripes"),
        TILES(Material.STONE_BRICKS, "Dlaždice", "Tiles"), SQUARES(Material.ITEM_FRAME, "Čtverce", "Squares"), CIRCLES(Material.TARGET, "Kruhy", "Circles");

        final Material icon;
        final String cs, en;

        Pattern(Material icon, String cs, String en) {
            this.icon = icon;
            this.cs = cs;
            this.en = en;
        }

        /** Which of {@code n} blocks lies {@code dx}, {@code dz} from the middle. */
        int at(int dx, int dz, int n, java.util.Random r) {
            return n < 2 ? 0 : switch (this) {
                case MIX -> r.nextInt(n);
                case CHECKER -> Math.floorMod(dx + dz, n);
                case STRIPES -> Math.floorMod(Math.floorDiv(dx, 2), n);
                case TILES -> Math.floorMod(dx, 4) == 2 || Math.floorMod(dz, 4) == 2 ? 0 : 1 + Math.floorMod(Math.floorDiv(dx + 1, 4) + Math.floorDiv(dz + 1, 4), n - 1);
                case SQUARES -> Math.max(Math.abs(dx), Math.abs(dz)) % n;
                case CIRCLES -> (int) Math.round(Math.hypot(dx, dz)) / 2 % n;
            };
        }
    }

    private record Time(long ticks, Material icon, String key) {}

    private static final Time[] TIMES = {new Time(23200, Material.PINK_DYE, "sunrise"), new Time(1000, Material.SUNFLOWER, "morning"), new Time(6000, Material.GLOWSTONE, "noon"),
            new Time(12500, Material.ORANGE_DYE, "sunset"), new Time(13400, Material.PURPLE_DYE, "dusk"), new Time(18000, Material.BLACK_DYE, "night")};

    private record Bio(Biome biome, Material icon, String cs, String en) {}

    /** The colour of the grass, the leaves, the water and the sky; in the cold ones it snows instead of raining. */
    private static List<Bio> biomes() {
        return List.of(new Bio(null, Material.GRASS_BLOCK, "Obyčejný", "Plain"), new Bio(Biome.JUNGLE, Material.LIME_DYE, "Džungle", "Jungle"), new Bio(Biome.DESERT, Material.SAND, "Poušť", "Desert"),
                new Bio(Biome.SNOWY_PLAINS, Material.SNOWBALL, "Zima", "Winter"), new Bio(Biome.SWAMP, Material.SLIME_BALL, "Bažina", "Swamp"), new Bio(Biome.CHERRY_GROVE, Material.PINK_PETALS, "Třešňový háj", "Cherry grove"),
                new Bio(Biome.PALE_GARDEN, Material.PALE_MOSS_BLOCK, "Bledá zahrada", "Pale garden"), new Bio(Biome.BADLANDS, Material.RED_SAND, "Pustina", "Badlands"), new Bio(Biome.DARK_FOREST, Material.DARK_OAK_PLANKS, "Temný les", "Dark forest"),
                new Bio(Biome.WARM_OCEAN, Material.WATER_BUCKET, "Teplé moře", "Warm sea"), new Bio(Biome.CRIMSON_FOREST, Material.NETHERRACK, "Peklo", "Nether"), new Bio(Biome.THE_END, Material.ENDER_EYE, "End", "The End"));
    }

    /** Per plot: the particle emitters, the time of day, the biome, the sound and whether it rains. */
    final Map<Integer, List<BbParticles.Emitter>> emitters = new HashMap<>();
    final Map<Integer, Long> time = new HashMap<>();
    final Map<Integer, Boolean> rain = new HashMap<>();
    private final Map<Integer, String> biome = new HashMap<>();
    private final Map<Integer, BbAmbience.Kind> sound = new HashMap<>();
    private final BbAmbience ambience = new BbAmbience();

    /** What a builder has set in the menus: the blocks and the pattern of their own floor, the shape and size of particles, the letters' look. */
    private static final class Draft {
        final List<Material> mix = new ArrayList<>();
        Pattern pattern = Pattern.MIX;
        BbParticles.Shape shape = BbParticles.Shape.POINT;
        int size = 0;
        BbHeads.Ink ink = BbHeads.Ink.WOOD;
    }

    private final Map<UUID, Draft> drafts = new HashMap<>();
    /** The heads somebody has had made, newest first: kept until the server restarts. */
    private static final Map<UUID, List<ItemStack>> OWN_HEADS = new HashMap<>();
    private static final Map<UUID, Long> ASKED = new HashMap<>();
    private long ticks;

    private final BuildBattle game;

    BbOptions(BuildBattle game) {
        this.game = game;
        BbHeads.load();
    }

    void clear() {
        emitters.clear();
        time.clear();
        rain.clear();
        biome.clear();
        sound.clear();
        drafts.clear();
    }

    /** The plot's builder is gone. */
    void forget(int plot) {
        emitters.remove(plot);
        time.remove(plot);
        rain.remove(plot);
        biome.remove(plot);
        sound.remove(plot);
    }

    private Draft draft(Player p) {
        return drafts.computeIfAbsent(p.getUniqueId(), u -> new Draft());
    }

    /** Puffs of the particles (four times a second): of one plot while it is judged, of all of them (-1) while building. */
    void tick(int plot) {
        ticks++;
        ambience.tick();
        if (plot >= 0) emitters.getOrDefault(plot, List.of()).forEach(e -> BbParticles.puff(e, ticks));
        else emitters.values().forEach(l -> l.forEach(e -> BbParticles.puff(e, ticks)));
    }

    /** The plot's time and weather for this viewer. */
    void apply(Player viewer, int plot) {
        Long t = time.get(plot);
        if (t == null) viewer.resetPlayerTime();
        else viewer.setPlayerTime(t, false);
        if (Boolean.TRUE.equals(rain.get(plot))) viewer.setPlayerWeather(WeatherType.DOWNFALL);
        else viewer.setPlayerWeather(WeatherType.CLEAR);
    }

    /** What the plot sounds like, for whoever has just come to judge it. */
    void listen(Player viewer, int plot) {
        ambience.play(viewer, sound.get(plot));
    }

    void silence(Player p) {
        ambience.stop(p);
    }

    void reset(Player p) {
        ambience.stop(p);
        p.resetPlayerTime();
        p.resetPlayerWeather();
    }

    private static void click(Player p) {
        Sfx.play(p, Sfx.CLICK, 0.5f, 1.2f);
    }

    private static void no(Player p) {
        Sfx.play(p, Sfx.ERROR, 0.6f, 1f);
    }

    private static boolean cs(Player p) {
        return Lang.of(p) == Lang.Language.CS;
    }

    /** Still building on this plot? A menu can stay open until after the time is up. */
    private boolean may(Player p, int plot) {
        return game.building() && game.plotOf(p) == plot;
    }

    private static Menu menu(Player p, int rows, String title) {
        return Menu.paint(p, PackArt.Theme.CRATE, rows, title);
    }

    private static void show(Player p, Menu m) {
        m.fill(Material.GRAY_STAINED_GLASS_PANE);
        p.openInventory(m.getInventory());
    }

    /** The other pages of a menu in its last row; a plain chest has a row of its own for them. */
    private static void tabs(Player p, Menu m, int row, int here, Material[] icons, String[][] names, IntConsumer open) {
        for (int i = 0; i < names.length; i++) {
            int n = i;
            m.foot(row * 9 + i * 2, i == here, Items.make(icons[i], "<white>" + names[i][cs(p) ? 0 : 1]), names[i][0], names[i][1], e -> { if (n != here) open.accept(n); });
        }
    }

    private static int extra(Player p) {
        return Menu.painted(p) ? 0 : 1;
    }

    // ---------------------------------------------------------------- the first menu

    void open(Player p, int plot) {
        Menu m = menu(p, 5, Lang.t(p, "bb.opt.title"));
        int n = emitters.getOrDefault(plot, List.of()).size();
        m.big(0, 3, 2, MenuPaint.GREEN, null, Items.make(Material.GRASS_BLOCK, Lang.t(p, "bb.opt.floor"), Lang.lines(p, "bb.opt.floor.lore")), e -> { click(p); floors(p, plot, 0); });
        m.big(3, 3, 2, MenuPaint.ORANGE, null, Items.make(Material.BLAZE_POWDER, Lang.t(p, "bb.opt.particles"), Lang.lines(p, "bb.opt.particles.lore", n, MAX_PARTICLES)), e -> { click(p); particles(p, plot, 0); });
        m.big(6, 3, 2, MenuPaint.BLUE, "@person", Items.make(Material.PLAYER_HEAD, Lang.t(p, "bb.opt.heads"), Lang.lines(p, "bb.opt.heads.lore")), e -> { click(p); heads(p, plot); });
        m.big(18, 3, 2, MenuPaint.GOLD, "m_clock", Items.make(Material.CLOCK, Lang.t(p, "bb.opt.time"), Lang.lines(p, "bb.opt.time.lore")), "POČASÍ", "WEATHER", e -> { click(p); time(p, plot); });
        m.big(21, 3, 2, MenuPaint.TEAL, "m_globe", Items.make(Material.OAK_SAPLING, Lang.t(p, "bb.opt.biome"), Lang.lines(p, "bb.opt.biome.lore")), e -> { click(p); biomes(p, plot); });
        m.big(24, 3, 2, MenuPaint.PURPLE, "w_music", Items.make(Material.JUKEBOX, Lang.t(p, "bb.opt.sound"), Lang.lines(p, "bb.opt.sound.lore")), e -> { click(p); sounds(p, plot, 0); });
        m.button(36, 4, MenuPaint.RED, Items.make(Material.TNT, Lang.t(p, "bb.opt.wipe"), Lang.lines(p, "bb.opt.wipe.lore")), e -> { click(p); wipe(p, plot); });
        boolean done = game.isReady(p);
        m.button(40, 5, done ? MenuPaint.GREY : MenuPaint.GREEN, Items.make(done ? Material.BRICKS : Material.LIME_DYE, Lang.t(p, done ? "bb.opt.done.on" : "bb.opt.done.off"), Lang.lines(p, "bb.opt.done.lore")), e -> {
            if (!may(p, plot)) return;
            game.ready(p, !done);
            p.closeInventory();
        });
        show(p, m);
    }

    private void wipe(Player p, int plot) {
        Menu m = menu(p, 3, Lang.t(p, "bb.opt.wipe.title"));
        m.set(11, Items.make(Material.RED_CONCRETE, Lang.t(p, "bb.opt.wipe.yes"), Lang.lines(p, "bb.opt.wipe.lore")), e -> {
            if (!may(p, plot)) return;
            p.closeInventory();
            emitters.remove(plot);
            game.wipe(plot);
            p.playSound(p.getLocation(), Sound.ENTITY_GENERIC_EXPLODE, 0.5f, 1.3f);
            Lang.msg(p, "bb.opt.wipe.done");
        });
        m.set(15, Items.make(Material.LIME_CONCRETE, Lang.t(p, "bb.opt.wipe.no")), e -> open(p, plot));
        show(p, m);
    }

    // ---------------------------------------------------------------- the floor

    private void floors(Player p, int plot, int tab) {
        if (tab == 3) {
            mix(p, plot);
            return;
        }
        Menu m = menu(p, 5 + extra(p), Lang.t(p, "bb.opt.floor")).still();
        for (int i = 0; i < FLOORS[tab].length; i++) {
            Material mat = FLOORS[tab][i];
            m.set(i, new ItemStack(mat == Material.WATER ? Material.WATER_BUCKET : mat == Material.LAVA ? Material.LAVA_BUCKET : mat), e -> lay(p, plot, List.of(mat), Pattern.MIX));
        }
        m.back(p, () -> open(p, plot));
        m.button(38, 7, MenuPaint.BLUE, Items.make(Material.PAINTING, Lang.t(p, "bb.opt.floor.own"), Lang.lines(p, "bb.opt.floor.own.lore")), "NEBO KLIKNI NA SVŮJ BLOK", "OR CLICK YOUR OWN BLOCK", e -> mix(p, plot));
        tabs(p, m, 5, tab, FLOOR_TAB_ICONS, FLOOR_TABS, n -> floors(p, plot, n));
        m.onOwn = e -> {
            Material mat = floorOf(p, e.getCurrentItem());
            if (mat != null) lay(p, plot, List.of(mat), Pattern.MIX);
        };
        show(p, m);
    }

    /** A floor of the player's own blocks, up to five, in a pattern. */
    private void mix(Player p, int plot) {
        Draft d = draft(p);
        Menu m = menu(p, 5 + extra(p), Lang.t(p, "bb.opt.floor.own")).still().wells(MenuPaint.PURPLE, 0, MAX_MIX);
        for (int i = 0; i < d.mix.size(); i++) {
            int n = i;
            Material mat = d.mix.get(i);
            ItemStack it = new ItemStack(mat == Material.WATER ? Material.WATER_BUCKET : mat == Material.LAVA ? Material.LAVA_BUCKET : mat);
            var meta = it.getItemMeta();
            meta.lore(List.of(Text.item(Lang.t(p, "bb.opt.floor.remove"))));
            it.setItemMeta(meta);
            m.set(i, it, e -> {
                if (n < d.mix.size()) d.mix.remove(n);
                click(p);
                mix(p, plot);
            });
        }
        m.button(5, 4, MenuPaint.GREY, Items.make(Material.PAPER, Lang.t(p, "bb.opt.floor.how"), Lang.lines(p, "bb.opt.floor.how.lore")), "JAK NA TO", "HOW IT WORKS", null);
        for (Pattern t : Pattern.values()) {
            ItemStack it = Items.make(t.icon, (t == d.pattern ? "<green><bold>" : "<white>") + (cs(p) ? t.cs : t.en));
            m.button(9 + t.ordinal() * 3, 3, t == d.pattern ? MenuPaint.GREEN : MenuPaint.BLUE, t == d.pattern ? Items.glow(it) : it, e -> {
                d.pattern = t;
                click(p);
                mix(p, plot);
            });
        }
        m.button(27, 9, d.mix.isEmpty() ? MenuPaint.GREY : MenuPaint.GOLD, Items.make(Material.BRICKS, Lang.t(p, "bb.opt.floor.lay"), Lang.lines(p, "bb.opt.floor.lay.lore")), e -> {
            if (d.mix.isEmpty()) {
                no(p);
                Lang.msg(p, "bb.opt.floor.empty");
            } else lay(p, plot, List.copyOf(d.mix), d.pattern);
        });
        m.back(p, () -> open(p, plot));
        tabs(p, m, 5, 3, FLOOR_TAB_ICONS, FLOOR_TABS, n -> floors(p, plot, n));
        m.onOwn = e -> {
            Material mat = floorOf(p, e.getCurrentItem());
            if (mat == null) return;
            if (d.mix.size() >= MAX_MIX) {
                no(p);
                Lang.msg(p, "bb.opt.floor.full", MAX_MIX);
                return;
            }
            d.mix.add(mat);
            p.playSound(p.getLocation(), Sound.ENTITY_ITEM_PICKUP, 0.6f, 1.2f);
            mix(p, plot);
        };
        show(p, m);
    }

    /** The block a clicked item lays, or null with a word about why not. */
    private static Material floorOf(Player p, ItemStack it) {
        if (it == null || it.isEmpty() || Items.tag(it) != null) return null;
        Material m = it.getType() == Material.WATER_BUCKET ? Material.WATER : it.getType() == Material.LAVA_BUCKET ? Material.LAVA : it.getType();
        if (floor(m)) return m;
        no(p);
        Lang.msg(p, "bb.opt.floor.cant");
        return null;
    }

    /** Whole blocks only: nothing with an inside (chests), nothing that falls apart or explodes. */
    static boolean floor(Material m) {
        if (m == Material.WATER || m == Material.LAVA) return true;
        if (!m.isBlock() || !m.isSolid() || m == Material.TNT || m == Material.BARRIER || m == Material.BEDROCK) return false;
        String n = m.name();
        boolean whole = m.isOccluding() || n.endsWith("GLASS") || n.endsWith("LEAVES") || n.endsWith("ICE") || n.endsWith("COPPER_GRATE") || m == Material.SLIME_BLOCK || m == Material.HONEY_BLOCK
                || m == Material.GLOWSTONE || m == Material.SEA_LANTERN || m == Material.MUD || m == Material.SOUL_SAND || m == Material.REDSTONE_BLOCK;
        return whole && !(m.createBlockData().createBlockState() instanceof TileState);
    }

    private void lay(Player p, int plot, List<Material> of, Pattern pattern) {
        if (!may(p, plot)) return;
        game.setFloor(plot, of, pattern);
        p.playSound(p.getLocation(), Sound.BLOCK_GRASS_PLACE, 0.8f, 1f);
        p.sendActionBar(Text.mm(Lang.t(p, "bb.opt.floor.done")));
    }

    // ---------------------------------------------------------------- particles

    private static final String[][] PART_TABS = {{"KOUZLA", "MAGIC"}, {"PŘÍRODA", "NATURE"}, {"BARVY", "COLOURS"}, {"MOJE", "MINE"}};
    private static final Material[] PART_TAB_ICONS = {Material.BLAZE_POWDER, Material.CHERRY_LEAVES, Material.PINK_DYE, Material.CHEST};

    private void particles(Player p, int plot, int tab) {
        Menu m = menu(p, 5 + extra(p), Lang.t(p, "bb.opt.particles")).still();
        List<BbParticles.Emitter> mine = emitters.getOrDefault(plot, List.of());
        m.back(p, () -> open(p, plot));
        Draft d = draft(p);
        if (tab == 3) {
            m.wells(MenuPaint.PURPLE, 0, MAX_PARTICLES);
            for (int i = 0; i < mine.size(); i++) {
                BbParticles.Emitter em = mine.get(i);
                int far = em.at().getWorld().equals(p.getWorld()) ? (int) Math.round(em.at().distance(p.getLocation())) : 0;
                m.set(i, Items.make(em.kind().icon(), "<white>" + (cs(p) ? em.kind().cs() : em.kind().en()), Lang.lines(p, "bb.opt.particle.mine", cs(p) ? em.shape().cs : em.shape().en, far)), e -> {
                    List<BbParticles.Emitter> l = emitters.get(plot);
                    if (may(p, plot) && l != null && l.remove(em)) p.playSound(p.getLocation(), Sound.BLOCK_FIRE_EXTINGUISH, 0.4f, 1.5f);
                    particles(p, plot, 3);
                });
            }
            m.button(38, 7, MenuPaint.RED, Items.make(Material.BARRIER, Lang.t(p, "bb.opt.particles.clear")), "ODSTRANIT VŠECHNY", "REMOVE ALL", e -> {
                if (!may(p, plot)) return;
                emitters.remove(plot);
                Lang.msg(p, "bb.opt.particles.cleared");
                particles(p, plot, 3);
            });
        } else {
            List<BbParticles.Kind> kinds = tab == 0 ? BbParticles.MAGIC : tab == 1 ? BbParticles.NATURE : BbParticles.COLOURS;
            for (int i = 0; i < kinds.size(); i++) {
                BbParticles.Kind k = kinds.get(i);
                m.set(i, Items.make(k.icon(), "<white>" + (cs(p) ? k.cs() : k.en()), Lang.t(p, "bb.opt.particle.lore")), e -> put(p, plot, k));
            }
            BbParticles.Shape s = d.shape;
            m.button(38, 4, MenuPaint.TEAL, Items.make(s.icon, Lang.t(p, "bb.opt.particle.shape", cs(p) ? s.cs : s.en), Lang.lines(p, "bb.opt.particle.next")), s.cs, s.en, e -> {
                d.shape = BbParticles.Shape.values()[(s.ordinal() + 1) % BbParticles.Shape.values().length];
                particles(p, plot, tab);
            });
            String size = Lang.t(p, "bb.opt.particle.size." + d.size);
            m.button(42, 3, MenuPaint.BLUE, Items.make(Material.SPYGLASS, Lang.t(p, "bb.opt.particle.size", size), Lang.lines(p, "bb.opt.particle.next")), size, size, e -> {
                d.size = (d.size + 1) % 3;
                particles(p, plot, tab);
            });
        }
        tabs(p, m, 5, tab, PART_TAB_ICONS, PART_TABS, n -> particles(p, plot, n));
        show(p, m);
    }

    private void put(Player p, int plot, BbParticles.Kind k) {
        if (!may(p, plot)) return;
        List<BbParticles.Emitter> list = emitters.computeIfAbsent(plot, x -> new ArrayList<>());
        if (list.size() >= MAX_PARTICLES) {
            no(p);
            Lang.msg(p, "bb.opt.particles.max", MAX_PARTICLES);
            return;
        }
        Draft d = draft(p);
        // a puff floats at the chest, everything with a shape stands on the ground
        Location at = p.getLocation().add(0, d.shape == BbParticles.Shape.POINT || d.shape == BbParticles.Shape.AREA ? 1 : 0.2, 0);
        if (!BbMap.inPlot(plot, at.getBlockX(), at.getBlockY(), at.getBlockZ())) {
            no(p);
            Lang.msg(p, "bb.opt.particles.outside");
            return;
        }
        list.add(new BbParticles.Emitter(at, k, d.shape, d.size));
        p.closeInventory();
        p.playSound(p.getLocation(), Sound.BLOCK_AMETHYST_BLOCK_CHIME, 0.8f, 1.3f);
        Lang.msg(p, "bb.opt.particles.done", list.size(), MAX_PARTICLES);
    }

    // ---------------------------------------------------------------- heads

    /** The drawers of heads; what is taken goes straight into the inventory and is placed like any block. */
    private void heads(Player p, int plot) {
        Menu m = menu(p, 5, Lang.t(p, "bb.opt.heads"));
        m.big(0, 3, 2, MenuPaint.ORANGE, null, Items.make(Material.CAKE, Lang.t(p, "bb.head.cat.food")), e -> { click(p); drawer(p, plot, BbHeads.Cat.FOOD); });
        m.big(3, 3, 2, MenuPaint.BLUE, "m_crate", Items.make(Material.CHEST, Lang.t(p, "bb.head.cat.things")), e -> { click(p); drawer(p, plot, BbHeads.Cat.THINGS); });
        m.big(6, 3, 2, MenuPaint.GREEN, null, Items.make(Material.FOX_SPAWN_EGG, Lang.t(p, "bb.head.cat.animals")), e -> { click(p); drawer(p, plot, BbHeads.Cat.ANIMALS); });
        m.big(18, 3, 2, MenuPaint.PURPLE, "duels_bot", Items.make(Material.ZOMBIE_HEAD, Lang.t(p, "bb.head.cat.faces")), e -> { click(p); drawer(p, plot, BbHeads.Cat.FACES); });
        m.big(21, 3, 2, MenuPaint.GOLD, null, Items.make(Material.NAME_TAG, Lang.t(p, "bb.head.cat.letters")), e -> {
            click(p);
            if (RedlineCore.get().pack().hasPack(p)) letters(p, plot);
            else Lang.msg(p, "bb.head.pack");
        });
        m.big(24, 3, 2, MenuPaint.PINK, "inv_skin", Items.make(Material.PLAYER_HEAD, Lang.t(p, "bb.head.cat.own"), Lang.lines(p, "bb.head.cat.own.lore")), e -> { click(p); own(p, plot); });
        m.back(p, () -> open(p, plot));
        show(p, m);
    }

    private void drawer(Player p, int plot, BbHeads.Cat cat) {
        Menu m = menu(p, 6, Lang.t(p, "bb.head.cat." + cat.name().toLowerCase())).still();
        List<ItemStack> all = BbHeads.list(p, cat);
        for (int i = 0; i < all.size() && i < 45; i++) {
            ItemStack it = all.get(i);
            m.set(i, it, e -> give(p, plot, it));
        }
        m.back(p, () -> heads(p, plot));
        show(p, m);
    }

    private void letters(Player p, int plot) {
        Draft d = draft(p);
        Menu m = menu(p, 6, Lang.t(p, "bb.head.cat.letters")).still();
        for (int i = 0; i < BbHeads.LETTERS.length() && i < 45; i++) {
            ItemStack it = BbHeads.letter(p, i, d.ink);
            m.set(i, it, e -> give(p, plot, it));
        }
        m.back(p, () -> heads(p, plot));
        for (BbHeads.Ink ink : BbHeads.Ink.values()) {
            ItemStack it = Items.make(ink.icon, Lang.t(p, "bb.head.ink." + ink.name().toLowerCase()));
            m.set(48 + ink.ordinal(), ink == d.ink ? Items.glow(it) : it, e -> {
                d.ink = ink;
                letters(p, plot);
            });
        }
        show(p, m);
    }

    /** Heads by name or by code, the ones made before, and those of everybody in this round. */
    private void own(Player p, int plot) {
        Menu m = menu(p, 6, Lang.t(p, "bb.head.cat.own")).still();
        m.button(0, 9, MenuPaint.PINK, Items.make(Material.NAME_TAG, Lang.t(p, "bb.head.type"), Lang.lines(p, "bb.head.type.lore")), "NAPSAT JMÉNO NEBO KÓD HLAVY", "TYPE A NAME OR A HEAD CODE", e -> ask(p, plot));
        List<ItemStack> mine = OWN_HEADS.getOrDefault(p.getUniqueId(), List.of());
        m.tag(9, 2, MenuPaint.PURPLE, "POSLEDNÍ", "RECENT").tag(27, 2, MenuPaint.BLUE, "HRÁČI", "PLAYERS");
        for (int r = 0; r < 2; r++) m.wells(MenuPaint.PURPLE, 11 + 9 * r, 7).wells(MenuPaint.BLUE, 29 + 9 * r, 7);
        for (int i = 0; i < mine.size() && i < 14; i++) {
            ItemStack it = mine.get(i);
            m.set(11 + i / 7 * 9 + i % 7, it, e -> give(p, plot, it));
        }
        int k = 0;
        for (Player o : game.builders()) {
            ItemStack it = k < 14 ? BbHeads.of(p, o) : null;
            if (it == null) continue;
            m.set(29 + k / 7 * 9 + k % 7, it, e -> give(p, plot, it));
            k++;
        }
        m.back(p, () -> heads(p, plot));
        show(p, m);
    }

    /** A window to type into. The command /bb head does the same, for old clients that have no such windows. */
    private void ask(Player p, int plot) {
        p.closeInventory();
        try {
            ActionButton ok = ActionButton.builder(Text.mm(Lang.t(p, "bb.head.window.ok"))).width(150).action(DialogAction.customClick((view, who) -> {
                String s = view.getText("head");
                Bukkit.getScheduler().runTask(RedlineCore.get(), () -> { if (p.isOnline()) make(p, s); });
            }, ClickCallback.Options.builder().uses(1).lifetime(java.time.Duration.ofMinutes(5)).build())).build();
            ActionButton back = ActionButton.builder(Text.mm(Lang.t(p, "word.back"))).width(150).build();
            Dialog d = Dialog.create(b -> b.empty()
                    .base(DialogBase.builder(Text.mm(Lang.t(p, "bb.head.window.title"))).canCloseWithEscape(true)
                            .body(List.of(DialogBody.plainMessage(Text.mm(Lang.t(p, "bb.head.window.body")), 300)))
                            .inputs(List.of(DialogInput.text("head", Text.mm(Lang.t(p, "bb.head.window.input"))).width(300).maxLength(600).build())).build())
                    .type(DialogType.confirmation(ok, back)));
            p.showDialog(d);
        } catch (RuntimeException ex) {
            RedlineCore.get().getLogger().warning("Could not show the head window: " + ex);
            Lang.msg(p, "bb.head.command");
        }
    }

    /** The head of a player by name, or the one a head code stands for. */
    void make(Player p, String text) {
        int plot = game.plotOf(p);
        if (!may(p, plot)) {
            Lang.msg(p, "bb.head.where");
            return;
        }
        String s = text == null ? "" : text.trim();
        if (s.isEmpty()) {
            Lang.msg(p, "bb.head.command");
            return;
        }
        String hash = BbHeads.texture(s);
        if (hash != null) {
            made(p, BbHeads.byTexture(p, hash));
            return;
        }
        if (!s.matches("[A-Za-z0-9_]{2,16}")) {
            no(p);
            Lang.msg(p, "bb.head.bad");
            return;
        }
        // every new name is a question to Mojang, which answers only so many
        long now = System.currentTimeMillis();
        if (now - ASKED.getOrDefault(p.getUniqueId(), 0L) < 3000) {
            Lang.msg(p, "bb.head.slow");
            return;
        }
        ASKED.put(p.getUniqueId(), now);
        Lang.msg(p, "bb.head.loading", s);
        RedlineCore.get().disguise().fetch(s).thenAccept(skin -> Bukkit.getScheduler().runTask(RedlineCore.get(), () -> {
            if (!p.isOnline() || !may(p, plot)) return;
            if (skin == null) {
                no(p);
                Lang.msg(p, "bb.head.none", s);
            } else made(p, BbHeads.skin(s, Lang.t(p, "bb.head.of", s), skin.value(), skin.signature()));
        }));
    }

    private void made(Player p, ItemStack it) {
        List<ItemStack> l = OWN_HEADS.computeIfAbsent(p.getUniqueId(), u -> new ArrayList<>());
        l.removeIf(o -> o.isSimilar(it));
        l.add(0, it);
        if (l.size() > 14) l.remove(l.size() - 1);
        give(p, game.plotOf(p), it);
        Lang.msg(p, "bb.head.done");
    }

    private void give(Player p, int plot, ItemStack it) {
        if (!may(p, plot)) return;
        var left = p.getInventory().addItem(it.clone());
        if (!left.isEmpty()) {
            // a full inventory: the head takes the place of what is in hand (never of the star)
            int at = p.getInventory().getHeldItemSlot();
            p.getInventory().setItem(at == BuildBattle.STAR ? 0 : at, it.clone());
        }
        p.playSound(p.getLocation(), Sound.ENTITY_ITEM_PICKUP, 0.6f, 1.1f);
    }

    // ---------------------------------------------------------------- time, biome, sound

    private void time(Player p, int plot) {
        Menu m = menu(p, 4, Lang.t(p, "bb.opt.time"));
        for (int i = 0; i < TIMES.length; i++) {
            Time t = TIMES[i];
            boolean on = time.containsKey(plot) && time.get(plot) == t.ticks;
            ItemStack it = Items.make(t.icon, (on ? "<green>" : "<white>") + Lang.t(p, "bb.opt.time." + t.key));
            m.set(10 + i, on ? Items.glow(it) : it, e -> {
                if (!may(p, plot)) return;
                time.put(plot, t.ticks);
                apply(p, plot);
                time(p, plot);
            });
        }
        boolean wet = Boolean.TRUE.equals(rain.get(plot));
        m.set(22, Items.make(wet ? Material.WATER_BUCKET : Material.BUCKET, Lang.t(p, wet ? "bb.opt.rain.on" : "bb.opt.rain.off"), Lang.lines(p, "bb.opt.rain.lore")), e -> {
            if (!may(p, plot)) return;
            rain.put(plot, !wet);
            apply(p, plot);
            time(p, plot);
        });
        m.set(31, Items.make(Material.ARROW, Lang.t(p, "word.back")), e -> open(p, plot));
        show(p, m);
    }

    private void biomes(Player p, int plot) {
        Menu m = menu(p, 5, Lang.t(p, "bb.opt.biome"));
        List<Bio> all = biomes();
        String now = biome.getOrDefault(plot, all.get(0).en);
        for (int i = 0; i < all.size(); i++) {
            Bio b = all.get(i);
            boolean on = b.en.equals(now);
            ItemStack it = Items.make(b.icon, (on ? "<green>" : "<white>") + (cs(p) ? b.cs : b.en));
            m.set(i / 3 * 9 + i % 3 * 3, on ? Items.glow(it) : it, e -> {
                if (!may(p, plot) || on) return;
                biome.put(plot, b.en);
                game.setBiome(plot, b.biome);
                p.playSound(p.getLocation(), Sound.ITEM_BONE_MEAL_USE, 0.8f, 1f);
                biomes(p, plot);
            });
        }
        m.set(40, Items.make(Material.ARROW, Lang.t(p, "word.back")), e -> open(p, plot));
        show(p, m);
    }

    private static final String[][] SOUND_TABS = {{"ZVUKY", "SOUNDS"}, {"HUDBA", "MUSIC"}};
    private static final Material[] SOUND_TAB_ICONS = {Material.BELL, Material.JUKEBOX};

    private void sounds(Player p, int plot, int tab) {
        Menu m = menu(p, 5 + extra(p), Lang.t(p, "bb.opt.sound"));
        BbAmbience.Kind now = sound.get(plot);
        int i = 0;
        for (BbAmbience.Kind k : BbAmbience.ALL) {
            if (k.music() != (tab == 1)) continue;
            ItemStack it = Items.make(k.icon(), (k == now ? "<green>" : "<white>") + (cs(p) ? k.cs() : k.en()), Lang.t(p, "bb.opt.sound.pick"));
            m.set(i / 3 * 9 + i % 3 * 3, k == now ? Items.glow(it) : it, e -> {
                if (!may(p, plot)) return;
                sound.put(plot, k);
                ambience.play(p, k);
                // only a taste of it: building goes on in peace
                Bukkit.getScheduler().runTaskLater(RedlineCore.get(), () -> { if (game.building() && sound.get(plot) == k) ambience.stop(p); }, 160L);
                sounds(p, plot, tab);
            });
            i++;
        }
        m.set(36, Items.make(Material.ARROW, Lang.t(p, "word.back")), e -> open(p, plot));
        m.set(40, Items.make(Material.RED_CONCRETE, Lang.t(p, "bb.opt.sound.off")), e -> {
            sound.remove(plot);
            ambience.stop(p);
            sounds(p, plot, tab);
        });
        tabs(p, m, 5, tab, SOUND_TAB_ICONS, SOUND_TABS, n -> sounds(p, plot, n));
        show(p, m);
    }
}
