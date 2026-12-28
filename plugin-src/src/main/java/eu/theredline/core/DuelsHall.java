package eu.theredline.core;

import com.destroystokyo.paper.profile.PlayerProfile;
import com.destroystokyo.paper.profile.ProfileProperty;
import eu.theredline.core.Lang.Language;
import io.papermc.paper.datacomponent.item.ResolvableProfile;
import net.kyori.adventure.key.Key;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Mannequin;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.inventory.EntityEquipment;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.LeatherArmorMeta;
import org.bukkit.inventory.meta.PotionMeta;
import org.bukkit.inventory.meta.trim.ArmorTrim;
import org.bukkit.inventory.meta.trim.TrimMaterial;
import org.bukkit.inventory.meta.trim.TrimPattern;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.potion.PotionType;
import org.bukkit.profile.PlayerTextures;
import org.bukkit.util.Transformation;
import org.joml.AxisAngle4f;
import org.joml.Vector3f;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;

/**
 * The Duels lobby south of the plaza: a half-round colonnade with one station per mode (a figure that opens the
 * mode: normal, ranked or against the AI) and the hall of fame in the middle (TOP 10 by wins and by ranked rank,
 * statues of the top 3). The blocks come from duels/hall.txt (made over the lobby map) and are laid once per
 * {@link #VERSION}; the figures and signs are not saved and are spawned on every start.
 */
public final class DuelsHall implements Listener {
    /** Bump when duels/hall.txt changes: it is laid again over the world. */
    private static final int VERSION = 1;
    private static final String TAG = "rl_duels_hall";
    /** The middle of the plaza (the fire pit) the hall is built round. */
    private static final double CX = -1.5, CZ = 11.5;
    /** Where each station's figure stands (block x, z; it stands on y 166), left to right as seen from the plaza. */
    private static final int[][] STATIONS = {{25, 17}, {23, 22}, {21, 26}, {18, 30}, {14, 34}, {9, 36}, {-13, 36}, {-18, 34}, {-22, 30}, {-25, 26}, {-27, 22}, {-29, 17}};
    private static final Duels.Mode[] MODES = {Duels.Mode.BOXING, Duels.Mode.COMBO, Duels.Mode.GAPPLE, Duels.Mode.CLASSIC, Duels.Mode.NODEBUFF, Duels.Mode.SUMO,
            Duels.Mode.NETHERITE, Duels.Mode.MACE, Duels.Mode.MINI_UHC, Duels.Mode.ARCHER, Duels.Mode.SPLEEF, Duels.Mode.BOW_SPLEEF};
    /** Name colour of each station (matches its banner). */
    private static final String[] COLOUR = {"<red>", "<#3fd0c9>", "<gold>", "<#d8d8d8>", "<light_purple>", "<green>",
            "<#9a8a9a>", "<#d09a5a>", "<#ff9a1a>", "<#7fbf3f>", "<white>", "<#9ad7ff>"};
    private static final String[] PLACE = {"<#FFD24A><bold>#1", "<#D8DEE6><bold>#2", "<#D88A4A><bold>#3"};
    /** Statues of the top 3 (wins): #1 in the middle on gold, #2 east on iron, #3 west on copper. */
    private static final double[][] STATUE = {{-1.5, 170, 40.5}, {0.5, 169, 40.5}, {-3.5, 168, 40.5}};

    private final RedlineCore plugin;
    private final Duels duels;
    private World world;
    private final Map<UUID, Duels.Mode> figures = new HashMap<>();
    private final List<Mannequin> bodies = new ArrayList<>();
    private final List<Runnable> live = new ArrayList<>();
    private final Map<Language, TextDisplay> winsBoard = new EnumMap<>(Language.class), rankedBoard = new EnumMap<>(Language.class);
    private final Mannequin[] statues = new Mannequin[3];
    private final String[] statueName = new String[3];
    private final Map<UUID, Long> clicked = new HashMap<>();
    private boolean timers;

    public DuelsHall(RedlineCore plugin, Duels duels) {
        this.plugin = plugin;
        this.duels = duels;
        Bukkit.getPluginManager().registerEvents(this, plugin);
    }

    // ---------------------------------------------------------------- the blocks

    /** Lays duels/hall.txt over the world if this version isn't there yet (a few thousand blocks a tick), then {@code done}. */
    public void build(World w, Runnable done) {
        this.world = w;
        NamespacedKey key = new NamespacedKey(plugin, "duels_hall");
        Integer have = w.getPersistentDataContainer().get(key, PersistentDataType.INTEGER);
        if (have != null && have == VERSION) {
            done.run();
            return;
        }
        List<Object[]> blocks = new ArrayList<>();
        Map<String, BlockData> parsed = new HashMap<>();
        try (InputStream in = plugin.getResource("duels/hall.txt")) {
            if (in == null) {
                plugin.getLogger().warning("Missing duels/hall.txt in the plugin jar");
                done.run();
                return;
            }
            BufferedReader r = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));
            for (String line; (line = r.readLine()) != null; ) {
                if (line.isBlank()) continue;
                String[] s = line.split(" ", 4);
                BlockData bd = parsed.computeIfAbsent(s[3], id -> {
                    try {
                        return Bukkit.createBlockData("minecraft:" + id);
                    } catch (IllegalArgumentException e) {
                        plugin.getLogger().warning("Duels hall: unknown block " + id);
                        return null;
                    }
                });
                if (bd != null) blocks.add(new Object[]{Integer.parseInt(s[0]), Integer.parseInt(s[1]), Integer.parseInt(s[2]), bd});
            }
        } catch (Exception e) {
            plugin.getLogger().warning("Could not read duels/hall.txt: " + e);
            done.run();
            return;
        }
        plugin.getLogger().info("Duels: building the hall (" + blocks.size() + " blocks)...");
        int[] next = {0};
        Bukkit.getScheduler().runTaskTimer(plugin, task -> {
            int end = Math.min(blocks.size(), next[0] + 4000);
            for (int i = next[0]; i < end; i++) {
                Object[] b = blocks.get(i);
                w.getBlockAt((int) b[0], (int) b[1], (int) b[2]).setBlockData((BlockData) b[3], false);
            }
            next[0] = end;
            if (end < blocks.size()) return;
            task.cancel();
            w.getPersistentDataContainer().set(key, PersistentDataType.INTEGER, VERSION);
            w.save();
            plugin.getLogger().info("Duels: the hall is built.");
            done.run();
        }, 1L, 1L);
    }

    // ---------------------------------------------------------------- figures and signs

    public void spawn() {
        World w = world;
        if (w == null) return;
        for (Entity e : w.getEntities()) if (e.getScoreboardTags().contains(TAG)) e.remove();
        figures.clear();
        bodies.clear();
        live.clear();
        winsBoard.clear();
        rankedBoard.clear();
        java.util.Arrays.fill(statues, null);
        java.util.Arrays.fill(statueName, null);
        // figures and signs are not saved: the chunks stay loaded so they never unload with them
        for (int cx = -3; cx <= 1; cx++) for (int cz = 0; cz <= 2; cz++) w.addPluginChunkTicket(cx, cz, plugin);

        for (int i = 0; i < STATIONS.length; i++) {
            Duels.Mode mode = MODES[i];
            String colour = COLOUR[i];
            double x = STATIONS[i][0] + 0.5, z = STATIONS[i][1] + 0.5;
            float yaw = (float) Math.toDegrees(Math.atan2(-(CX - x), CZ - z));
            Location at = new Location(w, x, 166, z, yaw, 0);
            Mannequin m = w.spawn(at, Mannequin.class, e -> {
                String skin = skin(mode);
                e.setProfile(ResolvableProfile.resolvableProfile()
                        .skinPatch(s -> s.body(Key.key("rlgmng", "entity/npc/" + skin)).model(PlayerTextures.SkinModel.CLASSIC)).build());
                e.setImmovable(true);
                e.setAI(false);
                e.setSilent(true);
                e.setInvulnerable(true);
                e.setCollidable(false);
                e.setPersistent(false);
                e.setDescription(null);
                e.addScoreboardTag(TAG);
                dress(mode, skin, e.getEquipment());
            });
            figures.put(m.getUniqueId(), mode);
            bodies.add(m);
            label(at.clone().add(0, 2.3, 0), 1f, Display.Billboard.CENTER, l -> colour + "<bold>" + PackIcons.title(mode.name) + "</bold>\n"
                    + Lang.t(l, "duels.mode." + mode.key() + ".lore") + "\n" + Lang.t(l, "duels.hall.npc.queue", duels.waiting(mode), duels.playing(mode))
                    + "\n" + Lang.t(l, "duels.hall.npc.click"), true);
        }
        // the two wings
        label(new Location(w, CX + 31 * Math.sin(Math.toRadians(51)), 174, CZ + 31 * Math.cos(Math.toRadians(51))), 1.6f, Display.Billboard.VERTICAL,
                l -> Lang.t(l, "duels.hall.wing.classic"), false);
        label(new Location(w, CX - 31 * Math.sin(Math.toRadians(51)), 174, CZ + 31 * Math.cos(Math.toRadians(51))), 1.6f, Display.Billboard.VERTICAL,
                l -> Lang.t(l, "duels.hall.wing.special"), false);
        // the hall of fame: crest on the gable, title, two boards, statues
        w.spawn(new Location(w, -1.5, 176.3, 41.6, 0f, 0f), ItemDisplay.class, d -> {
            ItemStack it = new ItemStack(Material.PAPER);
            var meta = it.getItemMeta();
            meta.setItemModel(new NamespacedKey("rlgmng", "crest"));
            it.setItemMeta(meta);
            d.setItemStack(it);
            d.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.NONE);
            d.setBillboard(Display.Billboard.FIXED);
            d.setBrightness(new Display.Brightness(15, 15));
            d.setPersistent(false);
            d.addScoreboardTag(TAG);
            d.setTransformation(new Transformation(new Vector3f(), new AxisAngle4f(), new Vector3f(2.8f, 2.8f, 2.8f), new AxisAngle4f()));
        });
        label(new Location(w, -1.5, 172.9, 41.0), 1.3f, Display.Billboard.VERTICAL, l -> Lang.t(l, "duels.hall.title"), false);
        for (Language l : Language.values()) {
            winsBoard.put(l, board(new Location(w, 3.5, 167.4, 41.0), l));
            rankedBoard.put(l, board(new Location(w, -6.5, 167.4, 41.0), l));
        }
        // the sign over the fire pit, seen from the spawn
        label(new Location(w, CX, 167.6, CZ), 1.25f, Display.Billboard.VERTICAL, l -> Lang.t(l, "duels.hall.info", duels.lobbyCount(), duels.matchCount()), true);
        refreshBoards();
        for (Player p : Bukkit.getOnlinePlayers()) plugin.lobby().applyHolograms(p);
        if (!timers) {
            timers = true;
            Bukkit.getScheduler().runTaskTimer(plugin, () -> live.forEach(Runnable::run), 40L, 40L);
            Bukkit.getScheduler().runTaskTimer(plugin, this::refreshBoards, 600L, 600L);
            Bukkit.getScheduler().runTaskTimer(plugin, this::look, 4L, 4L);
        }
    }

    /** One sign per language (each player sees theirs); {@code refresh} = its numbers change, redrawn every 2 s. */
    private void label(Location at, float scale, Display.Billboard billboard, Function<Language, String> text, boolean refresh) {
        for (Language l : Language.values()) {
            TextDisplay td = at.getWorld().spawn(at, TextDisplay.class, d -> {
                d.text(Text.mm(text.apply(l)));
                d.setBillboard(billboard);
                d.setShadowed(true);
                d.setBackgroundColor(Color.fromARGB(0, 0, 0, 0));
                d.setPersistent(false);
                d.setVisibleByDefault(false);
                d.addScoreboardTag(TAG);
                d.setTransformation(new Transformation(new Vector3f(), new AxisAngle4f(), new Vector3f(scale, scale, scale), new AxisAngle4f()));
            });
            plugin.lobby().addLangHolo(l, td);
            String[] last = {null};
            if (refresh) live.add(() -> {
                if (!td.isValid()) return;
                String s = text.apply(l);
                if (!s.equals(last[0])) td.text(Text.mm(last[0] = s));
            });
        }
    }

    private TextDisplay board(Location at, Language l) {
        TextDisplay td = world.spawn(at, TextDisplay.class, d -> {
            d.setBillboard(Display.Billboard.VERTICAL);
            d.setShadowed(true);
            d.setLineWidth(230);
            d.setBackgroundColor(Color.fromARGB(150, 12, 8, 6));
            d.setPersistent(false);
            d.setVisibleByDefault(false);
            d.addScoreboardTag(TAG);
            d.setTransformation(new Transformation(new Vector3f(), new AxisAngle4f(), new Vector3f(0.85f, 0.85f, 0.85f), new AxisAngle4f()));
        });
        plugin.lobby().addLangHolo(l, td);
        return td;
    }

    // ---------------------------------------------------------------- the hall of fame

    private record Row(String name, PlayerData d) {}

    private List<Row> topWins() {
        List<Row> rows = new ArrayList<>();
        for (PlayerData d : plugin.dataStore().all().values())
            if (d.name != null && !d.name.isEmpty() && d.duelWins > 0) rows.add(new Row(d.name, d));
        rows.sort((a, b) -> a.d().duelWins != b.d().duelWins ? Integer.compare(b.d().duelWins, a.d().duelWins) : Integer.compare(a.d().duelLosses, b.d().duelLosses));
        return rows.size() > 10 ? rows.subList(0, 10) : rows;
    }

    private List<Row> topRanked() {
        List<Row> rows = new ArrayList<>();
        for (PlayerData d : plugin.dataStore().all().values())
            if (d.name != null && !d.name.isEmpty() && DuelRank.placed(d)) rows.add(new Row(d.name, d));
        rows.sort((a, b) -> Integer.compare(b.d().rankedElo, a.d().rankedElo));
        return rows.size() > 10 ? rows.subList(0, 10) : rows;
    }

    private static String place(int i) {
        return i < 3 ? PLACE[i] + "</bold>" : "<gray>#" + (i + 1);
    }

    private void refreshBoards() {
        if (winsBoard.isEmpty()) return;
        List<Row> wins = topWins(), ranked = topRanked();
        for (Language l : Language.values()) {
            StringBuilder a = new StringBuilder(Lang.t(l, "duels.hall.wins.title")).append("\n");
            for (int i = 0; i < 10; i++) {
                if (i >= wins.size()) {
                    a.append("\n<dark_gray>#").append(i + 1).append(" ---");
                    continue;
                }
                PlayerData d = wins.get(i).d();
                int games = d.duelWins + d.duelLosses;
                int rate = games == 0 ? 0 : (int) Math.round(d.duelWins * 100.0 / games);
                String name = i < 3 ? PLACE[i].substring(0, PLACE[i].indexOf('>') + 1) + wins.get(i).name() : "<white>" + wins.get(i).name();
                a.append("\n").append(place(i)).append(" ").append(name).append(" <dark_gray>» ").append(Lang.t(l, "duels.hall.wins.row", d.duelWins, rate));
            }
            StringBuilder b = new StringBuilder(Lang.t(l, "duels.hall.ranked.title")).append("\n");
            for (int i = 0; i < 10; i++) {
                if (i >= ranked.size()) {
                    b.append("\n<dark_gray>#").append(i + 1).append(" ---");
                    continue;
                }
                PlayerData d = ranked.get(i).d();
                DuelRank.Tier t = DuelRank.of(d.rankedElo);
                String name = i < 3 ? PLACE[i].substring(0, PLACE[i].indexOf('>') + 1) + ranked.get(i).name() : "<white>" + ranked.get(i).name();
                b.append("\n").append(place(i)).append(" <white>").append(DuelRank.glyph(t)).append(" ").append(name).append(" <dark_gray>» ")
                        .append(t.color()).append(t.label()).append(" <dark_gray>· ").append(Lang.t(l, "duels.hall.ranked.row", d.duelRankedWins));
            }
            TextDisplay wa = winsBoard.get(l), rb = rankedBoard.get(l);
            if (wa != null && wa.isValid()) wa.text(Text.mm(a.toString()));
            if (rb != null && rb.isValid()) rb.text(Text.mm(b.toString()));
        }
        for (int i = 0; i < 3; i++) statue(i, i < wins.size() ? wins.get(i) : null);
    }

    /** The statue on podium {@code place}: the player's own skin, renamed when someone else takes the place. */
    private void statue(int place, Row row) {
        Mannequin m = statues[place];
        if (m == null || !m.isValid()) {
            double[] s = STATUE[place];
            m = world.spawn(new Location(world, s[0], s[1], s[2], 180f, 0f), Mannequin.class, e -> {
                e.setImmovable(true);
                e.setAI(false);
                e.setSilent(true);
                e.setInvulnerable(true);
                e.setCollidable(false);
                e.setPersistent(false);
                e.setDescription(null);
                e.addScoreboardTag(TAG);
                var scale = e.getAttribute(Attribute.SCALE);
                if (scale != null) scale.setBaseValue(place == 0 ? 0.85 : 0.8);
                e.getEquipment().setItemInMainHand(new ItemStack(place == 0 ? Material.NETHERITE_SWORD : place == 1 ? Material.DIAMOND_SWORD : Material.IRON_SWORD));
                if (place == 0) e.getEquipment().setHelmet(new ItemStack(Material.GOLDEN_HELMET));
            });
            statues[place] = m;
            statueName[place] = null;
        }
        Mannequin statue = m;
        statue.setCustomNameVisible(true);
        if (row == null) {
            statue.customName(Text.mm(PLACE[place] + "</bold> <dark_gray>???"));
            statue.setInvisible(true);
            return;
        }
        statue.setInvisible(false);
        statue.customName(Text.mm(PLACE[place] + "</bold> <white>" + row.name() + " <dark_gray>· <green>" + row.d().duelWins + " ✔"));
        String name = row.name();
        if (name.equals(statueName[place])) return;
        statueName[place] = name;
        plugin.leaderboards().skinOf(name).thenAccept(skin -> Bukkit.getScheduler().runTask(plugin, () -> {
            if (!statue.isValid() || !name.equals(statueName[place])) return;
            // no known skin: a Mojang lookup for an offline name is only refused (HTTP 429 in the console)
            if (skin == null) {
                statue.setProfile(io.papermc.paper.datacomponent.item.ResolvableProfile.resolvableProfile().skinPatch(sp -> sp.body(net.kyori.adventure.key.Key.key("minecraft", "entity/player/wide/steve"))).build());
                return;
            }
            PlayerProfile prof = Bukkit.createProfile(UUID.nameUUIDFromBytes(("statue:" + name).getBytes()), name);
            prof.setProperty(new ProfileProperty("textures", skin.value(), skin.signature()));
            statue.setProfile(Heads.look(prof));
        }));
    }

    // ---------------------------------------------------------------- how the figures look

    private static String skin(Duels.Mode m) {
        return switch (m) {
            case SUMO, BOXING, BOW_SPLEEF -> "athlete";
            case NODEBUFF, CLASSIC, GAPPLE, MACE -> "knight";
            case COMBO, NETHERITE -> "gladiator";
            case ARCHER -> "cowboy";
            case MINI_UHC -> "miner";
            case SPLEEF -> "builder";
        };
    }

    private static ItemStack trimmed(Material m, TrimMaterial mat, TrimPattern pattern) {
        ItemStack it = new ItemStack(m);
        if (it.getItemMeta() instanceof org.bukkit.inventory.meta.ArmorMeta am) {
            am.setTrim(new ArmorTrim(mat, pattern));
            it.setItemMeta(am);
        }
        return it;
    }

    private static ItemStack dyed(Material m, int rgb) {
        ItemStack it = new ItemStack(m);
        if (it.getItemMeta() instanceof LeatherArmorMeta lm) {
            lm.setColor(Color.fromRGB(rgb));
            it.setItemMeta(lm);
        }
        return it;
    }

    private static ItemStack potion() {
        ItemStack it = new ItemStack(Material.SPLASH_POTION);
        if (it.getItemMeta() instanceof PotionMeta pm) {
            pm.setBasePotionType(PotionType.STRONG_HEALING);
            it.setItemMeta(pm);
        }
        return it;
    }

    /** Each figure wears its mode's kit, so you can tell them apart before you read the sign. */
    private static void dress(Duels.Mode m, String skin, EntityEquipment eq) {
        Npcs.outfit(skin, eq);
        switch (m) {
            case SUMO -> eq.setItemInMainHand(new ItemStack(Material.SLIME_BALL));
            case BOXING -> {
                eq.setChestplate(dyed(Material.LEATHER_CHESTPLATE, 0xB02E26));
                eq.setItemInMainHand(new ItemStack(Material.DIAMOND_SWORD));
            }
            case NODEBUFF -> {
                eq.setHelmet(trimmed(Material.DIAMOND_HELMET, TrimMaterial.AMETHYST, TrimPattern.SENTRY));
                eq.setChestplate(trimmed(Material.DIAMOND_CHESTPLATE, TrimMaterial.AMETHYST, TrimPattern.SENTRY));
                eq.setLeggings(new ItemStack(Material.DIAMOND_LEGGINGS));
                eq.setBoots(new ItemStack(Material.DIAMOND_BOOTS));
                eq.setItemInMainHand(new ItemStack(Material.DIAMOND_SWORD));
                eq.setItemInOffHand(potion());
            }
            case COMBO -> {
                eq.setChestplate(trimmed(Material.DIAMOND_CHESTPLATE, TrimMaterial.DIAMOND, TrimPattern.DUNE));
                eq.setLeggings(new ItemStack(Material.DIAMOND_LEGGINGS));
                eq.setBoots(new ItemStack(Material.DIAMOND_BOOTS));
                eq.setItemInMainHand(new ItemStack(Material.DIAMOND_SWORD));
                eq.setItemInOffHand(new ItemStack(Material.ENCHANTED_GOLDEN_APPLE));
            }
            case CLASSIC -> {
                eq.setHelmet(new ItemStack(Material.IRON_HELMET));
                eq.setChestplate(trimmed(Material.IRON_CHESTPLATE, TrimMaterial.REDSTONE, TrimPattern.WARD));
                eq.setLeggings(new ItemStack(Material.IRON_LEGGINGS));
                eq.setBoots(new ItemStack(Material.IRON_BOOTS));
                eq.setItemInMainHand(new ItemStack(Material.IRON_SWORD));
                eq.setItemInOffHand(new ItemStack(Material.BOW));
            }
            case GAPPLE -> {
                eq.setHelmet(trimmed(Material.DIAMOND_HELMET, TrimMaterial.GOLD, TrimPattern.SENTRY));
                eq.setChestplate(trimmed(Material.DIAMOND_CHESTPLATE, TrimMaterial.GOLD, TrimPattern.SENTRY));
                eq.setLeggings(new ItemStack(Material.DIAMOND_LEGGINGS));
                eq.setBoots(new ItemStack(Material.DIAMOND_BOOTS));
                eq.setItemInMainHand(new ItemStack(Material.DIAMOND_SWORD));
                eq.setItemInOffHand(new ItemStack(Material.GOLDEN_APPLE));
            }
            case ARCHER -> {
                eq.setChestplate(dyed(Material.LEATHER_CHESTPLATE, 0x5A8A3A));
                eq.setLeggings(dyed(Material.LEATHER_LEGGINGS, 0x5A8A3A));
                eq.setBoots(dyed(Material.LEATHER_BOOTS, 0x4A3A22));
                eq.setItemInMainHand(new ItemStack(Material.BOW));
                eq.setItemInOffHand(new ItemStack(Material.ARROW));
            }
            case MINI_UHC -> {
                eq.setHelmet(new ItemStack(Material.DIAMOND_HELMET));
                eq.setChestplate(new ItemStack(Material.IRON_CHESTPLATE));
                eq.setLeggings(new ItemStack(Material.DIAMOND_LEGGINGS));
                eq.setBoots(new ItemStack(Material.IRON_BOOTS));
                eq.setItemInMainHand(new ItemStack(Material.DIAMOND_SWORD));
                eq.setItemInOffHand(new ItemStack(Material.GOLDEN_APPLE));
            }
            case NETHERITE -> {
                eq.setHelmet(trimmed(Material.NETHERITE_HELMET, TrimMaterial.GOLD, TrimPattern.RIB));
                eq.setChestplate(trimmed(Material.NETHERITE_CHESTPLATE, TrimMaterial.GOLD, TrimPattern.RIB));
                eq.setLeggings(new ItemStack(Material.NETHERITE_LEGGINGS));
                eq.setBoots(new ItemStack(Material.NETHERITE_BOOTS));
                eq.setItemInMainHand(new ItemStack(Material.NETHERITE_SWORD));
                eq.setItemInOffHand(new ItemStack(Material.SHIELD));
            }
            case MACE -> {
                eq.setHelmet(trimmed(Material.DIAMOND_HELMET, TrimMaterial.COPPER, TrimPattern.FLOW));
                eq.setChestplate(trimmed(Material.DIAMOND_CHESTPLATE, TrimMaterial.COPPER, TrimPattern.FLOW));
                eq.setLeggings(new ItemStack(Material.DIAMOND_LEGGINGS));
                eq.setBoots(new ItemStack(Material.DIAMOND_BOOTS));
                eq.setItemInMainHand(new ItemStack(Material.MACE));
                eq.setItemInOffHand(new ItemStack(Material.WIND_CHARGE));
            }
            case SPLEEF -> eq.setItemInMainHand(new ItemStack(Material.DIAMOND_SHOVEL));
            case BOW_SPLEEF -> {
                eq.setChestplate(dyed(Material.LEATHER_CHESTPLATE, 0xE8F4FF));
                eq.setItemInMainHand(new ItemStack(Material.BOW));
                eq.setItemInOffHand(new ItemStack(Material.SPECTRAL_ARROW));
            }
        }
    }

    // ---------------------------------------------------------------- life

    /** Figures turn to the nearest player within 7 blocks, else look back at the plaza. */
    private void look() {
        for (int i = 0; i < bodies.size(); i++) {
            Mannequin m = bodies.get(i);
            if (!m.isValid()) continue;
            Player near = null;
            double best = 49;
            for (Player p : m.getWorld().getPlayers()) {
                double d = p.getLocation().distanceSquared(m.getLocation());
                if (d < best) {
                    best = d;
                    near = p;
                }
            }
            if (near == null) {
                double x = STATIONS[i][0] + 0.5, z = STATIONS[i][1] + 0.5;
                float yaw = (float) Math.toDegrees(Math.atan2(-(CX - x), CZ - z));
                if (Math.abs(m.getYaw() - yaw) > 1) m.setRotation(yaw, 0);
                continue;
            }
            Location eye = m.getEyeLocation();
            Location look = eye.clone().setDirection(near.getEyeLocation().toVector().subtract(eye.toVector()));
            m.setRotation(look.getYaw(), Math.max(-30, Math.min(30, look.getPitch())));
        }
    }

    /** Whether the player clicked a figure a moment ago (the item in hand must not open its own menu over it). */
    public boolean justClicked(Player p) {
        return System.currentTimeMillis() - clicked.getOrDefault(p.getUniqueId(), 0L) < 300;
    }

    private boolean click(Player p, Entity e) {
        Duels.Mode mode = figures.get(e.getUniqueId());
        if (mode == null) return false;
        long now = System.currentTimeMillis();
        if (now - clicked.getOrDefault(p.getUniqueId(), 0L) < 400) return true;
        clicked.put(p.getUniqueId(), now);
        if (duels.fighting(p)) return true;
        Sfx.play(p, Sfx.CLICK);
        duels.stationMenu(p, mode);
        return true;
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onInteract(PlayerInteractEntityEvent e) {
        if (e.getHand() != EquipmentSlot.HAND) {
            if (figures.containsKey(e.getRightClicked().getUniqueId())) e.setCancelled(true);
            return;
        }
        if (click(e.getPlayer(), e.getRightClicked())) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onHit(io.papermc.paper.event.player.PrePlayerAttackEntityEvent e) {
        if (!figures.containsKey(e.getAttacked().getUniqueId()) && !isStatue(e.getAttacked())) return;
        e.setCancelled(true);
        click(e.getPlayer(), e.getAttacked());
    }

    private boolean isStatue(Entity e) {
        for (Mannequin m : statues) if (m != null && m.equals(e)) return true;
        return false;
    }
}
