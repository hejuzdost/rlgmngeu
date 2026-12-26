package eu.theredline.core.bb;

import com.destroystokyo.paper.profile.PlayerProfile;
import com.destroystokyo.paper.profile.ProfileProperty;
import eu.theredline.core.Items;
import eu.theredline.core.Lang;
import eu.theredline.core.Menu;
import eu.theredline.core.PackArt;
import eu.theredline.core.RedlineCore;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.WeatherType;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.SkullMeta;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Build options (as on Hypixel): the floor of the plot, particle emitters, decorative heads,
 * the time of day and the weather. Time and weather are what everyone sees while that plot is judged.
 */
final class BbOptions {
    static final int MAX_PARTICLES = 10;
    private static final Material[] FLOORS = {
            Material.GRASS_BLOCK, Material.DIRT, Material.PODZOL, Material.MOSS_BLOCK, Material.SAND, Material.RED_SAND, Material.GRAVEL,
            Material.SNOW_BLOCK, Material.ICE, Material.PACKED_ICE, Material.STONE, Material.COBBLESTONE, Material.STONE_BRICKS,
            Material.DEEPSLATE_TILES, Material.BLACKSTONE, Material.NETHERRACK, Material.END_STONE, Material.OAK_PLANKS,
            Material.SPRUCE_PLANKS, Material.DARK_OAK_PLANKS, Material.CHERRY_PLANKS, Material.QUARTZ_BLOCK, Material.SMOOTH_SANDSTONE,
            Material.BRICKS, Material.PRISMARINE, Material.MUD_BRICKS, Material.WHITE_CONCRETE, Material.BLACK_CONCRETE,
            Material.RED_CONCRETE, Material.LIGHT_BLUE_CONCRETE, Material.LIME_CONCRETE, Material.WATER, Material.LAVA};
    private static final Particle[] PARTICLES = {Particle.HEART, Particle.NOTE, Particle.FLAME, Particle.SOUL_FIRE_FLAME, Particle.HAPPY_VILLAGER,
            Particle.ANGRY_VILLAGER, Particle.CLOUD, Particle.SNOWFLAKE, Particle.END_ROD, Particle.ENCHANT, Particle.PORTAL,
            Particle.DRIPPING_WATER, Particle.DRIPPING_LAVA, Particle.FIREWORK, Particle.TOTEM_OF_UNDYING, Particle.LAVA,
            Particle.LARGE_SMOKE, Particle.GLOW, Particle.WAX_ON, Particle.ELECTRIC_SPARK, Particle.CRIMSON_SPORE, Particle.WARPED_SPORE};
    private static final Material[] PARTICLE_ICONS = {Material.RED_DYE, Material.NOTE_BLOCK, Material.BLAZE_POWDER, Material.SOUL_TORCH,
            Material.EMERALD, Material.TNT, Material.WHITE_WOOL, Material.SNOWBALL, Material.END_ROD, Material.ENCHANTING_TABLE,
            Material.OBSIDIAN, Material.WATER_BUCKET, Material.LAVA_BUCKET, Material.FIREWORK_ROCKET, Material.TOTEM_OF_UNDYING,
            Material.MAGMA_BLOCK, Material.CAMPFIRE, Material.GLOW_INK_SAC, Material.HONEYCOMB, Material.LIGHTNING_ROD,
            Material.CRIMSON_FUNGUS, Material.WARPED_FUNGUS};
    /** Mojang's own decorative heads (MHF_*) plus the mob heads. */
    private static final String[] MHF = {"MHF_Apple", "MHF_Cake", "MHF_Melon", "MHF_Pumpkin", "MHF_Present1", "MHF_Present2", "MHF_TNT",
            "MHF_TNT2", "MHF_Chest", "MHF_OakLog", "MHF_Cactus", "MHF_CoconutB", "MHF_CoconutG", "MHF_Question", "MHF_Exclamation",
            "MHF_ArrowUp", "MHF_ArrowDown", "MHF_ArrowLeft", "MHF_ArrowRight", "MHF_Steve", "MHF_Alex", "MHF_Pig", "MHF_Cow", "MHF_Chicken",
            "MHF_Sheep", "MHF_Squid", "MHF_Villager", "MHF_Golem", "MHF_Blaze", "MHF_Slime"};
    private static final Material[] MOB_HEADS = {Material.SKELETON_SKULL, Material.WITHER_SKELETON_SKULL, Material.ZOMBIE_HEAD,
            Material.CREEPER_HEAD, Material.PIGLIN_HEAD, Material.DRAGON_HEAD};
    /** Time of day in ticks and the Czech/English labels' keys. */
    private static final long[] TIMES = {1000, 6000, 12500, 18000};
    private static final String[] TIME_KEYS = {"morning", "noon", "sunset", "night"};

    /** Per plot: the particle emitters, the time of day and whether it rains. */
    record Emitter(Location at, Particle particle) {}
    final Map<Integer, List<Emitter>> emitters = new HashMap<>();
    final Map<Integer, Long> time = new HashMap<>();
    final Map<Integer, Boolean> rain = new HashMap<>();
    private final Map<String, ItemStack> heads = new HashMap<>();

    private final BuildBattle game;

    BbOptions(BuildBattle game) {
        this.game = game;
        // the heads' skins come from Mojang once and are kept for every round
        for (String name : MHF) RedlineCore.get().disguise().fetch(name).thenAccept(skin -> Bukkit.getScheduler().runTask(RedlineCore.get(), () -> {
            ItemStack it = new ItemStack(Material.PLAYER_HEAD);
            SkullMeta sm = (SkullMeta) it.getItemMeta();
            PlayerProfile prof = Bukkit.createProfile(UUID.nameUUIDFromBytes(("bbhead:" + name).getBytes()), name.length() > 16 ? name.substring(0, 16) : name);
            if (skin != null) prof.setProperty(new ProfileProperty("textures", skin.value(), skin.signature()));
            sm.setPlayerProfile(prof);
            it.setItemMeta(sm);
            heads.put(name, it);
        }));
    }

    void clear() {
        emitters.clear();
        time.clear();
        rain.clear();
    }

    /** Puffs of every plot's particles (called a few times a second while building and judging). */
    void tick() {
        emitters.values().forEach(list -> list.forEach(e -> e.at().getWorld().spawnParticle(e.particle(), e.at(), 3, 0.25, 0.25, 0.25, 0.01)));
    }

    /** The plot's time and weather for this viewer. */
    void apply(Player viewer, int plot) {
        Long t = time.get(plot);
        if (t == null) viewer.resetPlayerTime();
        else viewer.setPlayerTime(t, false);
        if (Boolean.TRUE.equals(rain.get(plot))) viewer.setPlayerWeather(WeatherType.DOWNFALL);
        else viewer.setPlayerWeather(WeatherType.CLEAR);
    }

    static void reset(Player p) {
        p.resetPlayerTime();
        p.resetPlayerWeather();
    }

    private static void click(Player p) {
        eu.theredline.core.Sfx.play(p, eu.theredline.core.Sfx.CLICK, 0.5f, 1.2f);
    }

    // ---------------------------------------------------------------- menus

    void open(Player p, int plot) {
        Menu m = Menu.paint(p, PackArt.Theme.CRATE, 3, Lang.t(p, "bb.opt.title"));
        m.set(10, Items.make(Material.GRASS_BLOCK, Lang.t(p, "bb.opt.floor"), Lang.lines(p, "bb.opt.floor.lore")), e -> { click(p); floors(p, plot); });
        int n = emitters.getOrDefault(plot, List.of()).size();
        m.set(12, Items.make(Material.BLAZE_POWDER, Lang.t(p, "bb.opt.particles"), Lang.lines(p, "bb.opt.particles.lore", n, MAX_PARTICLES)), e -> { click(p); particles(p, plot); });
        m.set(14, Items.make(Material.PLAYER_HEAD, Lang.t(p, "bb.opt.heads"), Lang.lines(p, "bb.opt.heads.lore")), e -> { click(p); heads(p); });
        m.set(16, Items.make(Material.CLOCK, Lang.t(p, "bb.opt.time"), Lang.lines(p, "bb.opt.time.lore")), e -> { click(p); time(p, plot); });
        m.fill(Material.GRAY_STAINED_GLASS_PANE);
        p.openInventory(m.getInventory());
    }

    private void floors(Player p, int plot) {
        Menu m = Menu.paint(p, PackArt.Theme.CRATE, 5, Lang.t(p, "bb.opt.floor"));
        for (int i = 0; i < FLOORS.length && i < 36; i++) {
            Material mat = FLOORS[i];
            ItemStack icon = new ItemStack(mat == Material.WATER ? Material.WATER_BUCKET : mat == Material.LAVA ? Material.LAVA_BUCKET : mat);
            m.set(i, icon, e -> {
                game.setFloor(plot, mat);
                p.playSound(p.getLocation(), Sound.BLOCK_GRASS_PLACE, 0.8f, 1f);
                Lang.msg(p, "bb.opt.floor.done");
            });
        }
        m.set(40, Items.make(Material.ARROW, Lang.t(p, "word.back")), e -> open(p, plot));
        m.fill(Material.GRAY_STAINED_GLASS_PANE);
        p.openInventory(m.getInventory());
    }

    private void particles(Player p, int plot) {
        Menu m = Menu.paint(p, PackArt.Theme.CRATE, 4, Lang.t(p, "bb.opt.particles"));
        for (int i = 0; i < PARTICLES.length; i++) {
            Particle pt = PARTICLES[i];
            m.set(i, Items.make(PARTICLE_ICONS[i], "<white>" + pretty(pt.name()), Lang.t(p, "bb.opt.particle.lore")), e -> {
                List<Emitter> list = emitters.computeIfAbsent(plot, k -> new ArrayList<>());
                if (list.size() >= MAX_PARTICLES) {
                    Lang.msg(p, "bb.opt.particles.max", MAX_PARTICLES);
                    return;
                }
                Location at = p.getLocation().add(0, 1, 0);
                if (!BbMap.inPlot(plot, at.getBlockX(), at.getBlockY(), at.getBlockZ())) {
                    Lang.msg(p, "bb.opt.particles.outside");
                    return;
                }
                list.add(new Emitter(at, pt));
                p.closeInventory();
                p.playSound(p.getLocation(), Sound.BLOCK_AMETHYST_BLOCK_CHIME, 0.8f, 1.3f);
                Lang.msg(p, "bb.opt.particles.done", list.size(), MAX_PARTICLES);
            });
        }
        m.set(30, Items.make(Material.BARRIER, Lang.t(p, "bb.opt.particles.clear")), e -> {
            emitters.remove(plot);
            click(p);
            Lang.msg(p, "bb.opt.particles.cleared");
            particles(p, plot);
        });
        m.set(32, Items.make(Material.ARROW, Lang.t(p, "word.back")), e -> open(p, plot));
        m.fill(Material.GRAY_STAINED_GLASS_PANE);
        p.openInventory(m.getInventory());
    }

    private static String pretty(String name) {
        String s = name.toLowerCase().replace('_', ' ');
        return Character.toUpperCase(s.charAt(0)) + s.substring(1);
    }

    /** Heads go straight into the inventory (creative), placed like any block. */
    private void heads(Player p) {
        Menu m = Menu.paint(p, PackArt.Theme.CRATE, 5, Lang.t(p, "bb.opt.heads"));
        int slot = 0;
        for (Material mob : MOB_HEADS) {
            ItemStack it = new ItemStack(mob);
            m.set(slot++, it, e -> { p.getInventory().addItem(it.clone()); click(p); });
        }
        for (String name : MHF) {
            ItemStack it = heads.get(name);
            if (it == null || slot >= 36) continue;
            m.set(slot++, it, e -> { p.getInventory().addItem(it.clone()); click(p); });
        }
        m.set(40, Items.make(Material.ARROW, Lang.t(p, "word.back")), e -> open(p, game.plotOf(p)));
        m.fill(Material.GRAY_STAINED_GLASS_PANE);
        p.openInventory(m.getInventory());
    }

    private void time(Player p, int plot) {
        Menu m = Menu.paint(p, PackArt.Theme.CRATE, 3, Lang.t(p, "bb.opt.time"));
        Material[] icons = {Material.SUNFLOWER, Material.GLOWSTONE, Material.ORANGE_DYE, Material.BLACK_DYE};
        for (int i = 0; i < TIMES.length; i++) {
            long t = TIMES[i];
            boolean on = time.containsKey(plot) && time.get(plot) == t;
            ItemStack it = Items.make(icons[i], (on ? "<green>" : "<white>") + Lang.t(p, "bb.opt.time." + TIME_KEYS[i]));
            m.set(10 + i, on ? Items.glow(it) : it, e -> {
                time.put(plot, t);
                apply(p, plot);
                click(p);
                time(p, plot);
            });
        }
        boolean wet = Boolean.TRUE.equals(rain.get(plot));
        m.set(16, Items.make(wet ? Material.WATER_BUCKET : Material.BUCKET, Lang.t(p, wet ? "bb.opt.rain.on" : "bb.opt.rain.off")), e -> {
            rain.put(plot, !wet);
            apply(p, plot);
            click(p);
            time(p, plot);
        });
        m.set(22, Items.make(Material.ARROW, Lang.t(p, "word.back")), e -> open(p, plot));
        m.fill(Material.GRAY_STAINED_GLASS_PANE);
        p.openInventory(m.getInventory());
    }
}
