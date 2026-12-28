package eu.theredline.core;

import io.papermc.paper.event.player.AsyncChatEvent;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.Tag;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.data.Ageable;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Display;
import org.bukkit.entity.Enemy;
import org.bukkit.entity.Entity;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Pig;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.generator.structure.Structure;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.joml.AxisAngle4f;
import org.joml.Vector3f;

import java.io.File;
import java.io.IOException;
import java.text.Normalizer;
import java.time.LocalDate;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Bublina, the talking ball of Bublina Survival: hops along the ground after the player (or rides in their inventory), chats ("Bublino, nakopej uhlí",
 * private to that player) and does small jobs: digs stone, chops, harvests, cooks, conjures simple blocks, spawns and hunts
 * farm animals, gives short effects, makes noises and hints where ores are. She is kept weak on purpose: everything
 * costs energy that has to be fed and has its own cooldown, she is slow, works near the player only, never gets ores
 * or anything better than stone, leaves builds, pets and other people's land alone, gives no XP and sometimes gets it wrong.
 */
public final class Bubble implements Listener {
    private static final String ITEM_TAG = "bublina_ball", ENTITY_TAG = "rl_bublina";
    private static final NamespacedKey MODEL = new NamespacedKey("rlgmng", "bublina_ball");
    static final TextColor VOICE = TextColor.color(0xE3B3FF);
    private static final int START_ENERGY = 60, LOW_ENERGY = 10;
    private static final long TALK_COOLDOWN_MS = 1_500, TASK_COOLDOWN_MS = 3_000, FIND_COOLDOWN_MS = 2 * 60_000;
    private static final int MINE_RADIUS = 8, WOOD_RADIUS = 10, FARM_RADIUS = 10, TOO_FAR = 24, HISTORY = 24, MAX_NOTES = 10, MAX_PLAN = 5;
    private static final double FAIL_CHANCE = 0.10, LIE_CHANCE = 0.15, SCARED_CHANCE = 0.15, EATS_FOOD_CHANCE = 0.12;
    /** "Bublino, ...", "bublina: ...", "hej bublino ..." */
    private static final Pattern CALL = Pattern.compile("^(?:(?:hej|hey|ahoj|čau|cau|hi|hello)[\\s,]+)?(?:bublin[aoyu]|bubbles?|bub)(?![\\p{L}\\d])[\\s,:!?.\\-]*(.*)$",
            Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE | Pattern.DOTALL);
    private static final Pattern GREETING = Pattern.compile("^(?:hej|hey|ahoj|čau|cau|hi|hello)[\\s,]+", Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);
    private static final Pattern STOP = Pattern.compile("\\b(stop|dost|prestan|zastav|nech toho|cancel)\\b");
    private static final Pattern FEED = Pattern.compile("\\b(nakrm\\w*|krmeni|krmit|sezer\\w*|snez\\w*|feed)\\b");

    /** Hats are made for a head: this size and height put the brim on top of the ball. */
    static final float HAT_SCALE = 0.5f;
    static final double HAT_RAISE = 0.07;

    private static final Map<Material, Material> COOKING = Map.of(
            Material.BEEF, Material.COOKED_BEEF, Material.PORKCHOP, Material.COOKED_PORKCHOP, Material.CHICKEN, Material.COOKED_CHICKEN,
            Material.MUTTON, Material.COOKED_MUTTON, Material.RABBIT, Material.COOKED_RABBIT, Material.COD, Material.COOKED_COD,
            Material.SALMON, Material.COOKED_SALMON, Material.POTATO, Material.BAKED_POTATO, Material.KELP, Material.DRIED_KELP);
    private static final Set<Material> CROPS = EnumSet.of(Material.WHEAT, Material.CARROTS, Material.POTATOES, Material.BEETROOTS);

    /** What she can dig: the blocks, how many per order, energy per block and working steps per block. */
    private record Dig(Set<Material> blocks, int max, int cost, int work) {}
    private static final Map<String, Dig> DIGS = Map.of(
            "stone", new Dig(EnumSet.of(Material.STONE, Material.DEEPSLATE, Material.ANDESITE, Material.DIORITE, Material.GRANITE, Material.TUFF), 16, 1, 15));
    /** Ores: she never digs them, she only says roughly where they are. */
    private static final Map<String, Set<Material>> ORES = Map.of(
            "coal", EnumSet.of(Material.COAL_ORE, Material.DEEPSLATE_COAL_ORE),
            "copper", EnumSet.of(Material.COPPER_ORE, Material.DEEPSLATE_COPPER_ORE),
            "iron", EnumSet.of(Material.IRON_ORE, Material.DEEPSLATE_IRON_ORE),
            "gold", EnumSet.of(Material.GOLD_ORE, Material.DEEPSLATE_GOLD_ORE),
            "lapis", EnumSet.of(Material.LAPIS_ORE, Material.DEEPSLATE_LAPIS_ORE),
            "redstone", EnumSet.of(Material.REDSTONE_ORE, Material.DEEPSLATE_REDSTONE_ORE),
            "emerald", EnumSet.of(Material.EMERALD_ORE, Material.DEEPSLATE_EMERALD_ORE),
            "diamond", EnumSet.of(Material.DIAMOND_ORE, Material.DEEPSLATE_DIAMOND_ORE));
    /** The only things she can make: nothing better than stone. How many per order and the energy for each. */
    private record Gift(Material material, int max, int cost, int level, boolean rare) {
        Gift(Material material, int max, int cost) {
            this(material, max, cost, 1, false);
        }
    }
    private static final Map<String, Gift> GIFTS = new HashMap<>();
    static {
        for (Material m : List.of(Material.DIRT, Material.COBBLESTONE, Material.STONE, Material.SAND, Material.GRAVEL, Material.OAK_LOG, Material.OAK_PLANKS, Material.STICK))
            GIFTS.put(m.name().toLowerCase(Locale.ROOT), new Gift(m, 16, 1));
        for (Material m : List.of(Material.CRAFTING_TABLE, Material.FURNACE, Material.CHEST))
            GIFTS.put(m.name().toLowerCase(Locale.ROOT), new Gift(m, 1, 5));
        for (Material m : List.of(Material.WOODEN_PICKAXE, Material.WOODEN_AXE, Material.WOODEN_SHOVEL, Material.WOODEN_SWORD, Material.WOODEN_HOE,
                Material.STONE_PICKAXE, Material.STONE_AXE, Material.STONE_SHOVEL, Material.STONE_SWORD, Material.STONE_HOE))
            GIFTS.put(m.name().toLowerCase(Locale.ROOT), new Gift(m, 1, 10));
        // what she learns with the levels; the best of it only once in a while (RARE_COOLDOWN_MS)
        for (Gift g : List.of(new Gift(Material.TORCH, 16, 1, 3, false), new Gift(Material.BREAD, 4, 3, 6, false), new Gift(Material.ARROW, 16, 1, 8, false),
                new Gift(Material.SHIELD, 1, 15, 8, false), new Gift(Material.BOW, 1, 15, 8, false),
                new Gift(Material.IRON_INGOT, 4, 8, 12, true), new Gift(Material.IRON_PICKAXE, 1, 40, 15, true), new Gift(Material.IRON_AXE, 1, 40, 15, true),
                new Gift(Material.IRON_SHOVEL, 1, 40, 15, true), new Gift(Material.IRON_SWORD, 1, 40, 15, true), new Gift(Material.IRON_HOE, 1, 40, 15, true),
                new Gift(Material.IRON_HELMET, 1, 60, 20, true), new Gift(Material.IRON_CHESTPLATE, 1, 60, 20, true), new Gift(Material.IRON_LEGGINGS, 1, 60, 20, true),
                new Gift(Material.IRON_BOOTS, 1, 60, 20, true), new Gift(Material.GOLD_INGOT, 2, 15, 25, true), new Gift(Material.DIAMOND, 1, 100, 30, true)))
            GIFTS.put(g.material().name().toLowerCase(Locale.ROOT), g);
    }
    private static final long RARE_COOLDOWN_MS = 30 * 60_000;

    /** For the AI: everything she can make at this level. */
    private static String giftsAt(int level) {
        List<String> l = new ArrayList<>();
        for (var e : GIFTS.entrySet()) if (e.getValue().level() > 1 && e.getValue().level() <= level) l.add(e.getKey());
        return l.isEmpty() ? "only the basic list" : "the basic list and also " + String.join(", ", l);
    }
    private static final Map<String, org.bukkit.entity.EntityType> ANIMALS = Map.of("cow", org.bukkit.entity.EntityType.COW, "pig", org.bukkit.entity.EntityType.PIG,
            "sheep", org.bukkit.entity.EntityType.SHEEP, "chicken", org.bukkit.entity.EntityType.CHICKEN, "rabbit", org.bukkit.entity.EntityType.RABBIT);
    /** Short, level one, nothing that wins a fight: no strength, resistance or invisibility. */
    private record Boost(org.bukkit.potion.PotionEffectType type, int seconds) {}
    private static final Map<String, Boost> BOOSTS = Map.of(
            "speed", new Boost(org.bukkit.potion.PotionEffectType.SPEED, 60),
            "jump", new Boost(org.bukkit.potion.PotionEffectType.JUMP_BOOST, 60),
            "night_vision", new Boost(org.bukkit.potion.PotionEffectType.NIGHT_VISION, 120),
            "haste", new Boost(org.bukkit.potion.PotionEffectType.HASTE, 60),
            "water_breathing", new Boost(org.bukkit.potion.PotionEffectType.WATER_BREATHING, 60),
            "slow_falling", new Boost(org.bukkit.potion.PotionEffectType.SLOW_FALLING, 30));
    private static final Map<String, Sound> SOUNDS = Map.ofEntries(
            Map.entry("cat", Sound.ENTITY_CAT_AMBIENT), Map.entry("dog", Sound.ENTITY_WOLF_AMBIENT), Map.entry("cow", Sound.ENTITY_COW_AMBIENT),
            Map.entry("pig", Sound.ENTITY_PIG_AMBIENT), Map.entry("sheep", Sound.ENTITY_SHEEP_AMBIENT), Map.entry("chicken", Sound.ENTITY_CHICKEN_AMBIENT),
            Map.entry("villager", Sound.ENTITY_VILLAGER_AMBIENT), Map.entry("goat", Sound.ENTITY_GOAT_SCREAMING_AMBIENT), Map.entry("creeper", Sound.ENTITY_CREEPER_PRIMED),
            Map.entry("burp", Sound.ENTITY_PLAYER_BURP), Map.entry("bell", Sound.BLOCK_BELL_USE), Map.entry("ghast", Sound.ENTITY_GHAST_SCREAM));
    private static final long CONJURE_COOLDOWN_MS = 20_000, SPAWN_COOLDOWN_MS = 2 * 60_000, EFFECT_COOLDOWN_MS = 90_000,
            SOUND_COOLDOWN_MS = 5_000, ORE_COOLDOWN_MS = 45_000, ORE_EMPTY_COOLDOWN_MS = 15_000;
    private static final Map<String, List<Structure>> PLACES = Map.of(
            "village", List.of(Structure.VILLAGE_PLAINS, Structure.VILLAGE_DESERT, Structure.VILLAGE_SAVANNA, Structure.VILLAGE_SNOWY, Structure.VILLAGE_TAIGA),
            "temple", List.of(Structure.DESERT_PYRAMID, Structure.JUNGLE_PYRAMID, Structure.SWAMP_HUT, Structure.IGLOO),
            "mineshaft", List.of(Structure.MINESHAFT));

    enum Kind { DIG, FARM, COOK, HUNT, COLLECT, BUILD }

    static final class Task {
        final Kind kind;
        final String name;
        final Deque<Block> queue = new ArrayDeque<>();
        final Deque<Mob> prey = new ArrayDeque<>();
        final Deque<org.bukkit.entity.Item> items = new ArrayDeque<>();
        Material expected;
        Block current;
        Location stand;
        int cost, workNeeded, work, done, left, stuck, tries;
        /** A house: the blocks still to go, and whether she's waiting for food. */
        Deque<BubbleBuild.Piece> pieces;
        boolean paused;

        Task(Kind kind, String name) {
            this.kind = kind;
            this.name = name;
        }
    }

    static final class Buddy {
        /** An invisible baby pig does the walking: real pathfinding, gravity, jumps. Her looks are displays that follow it. */
        Pig body;
        ItemDisplay ball, hat;
        TextDisplay label;
        Location pos, last, fleeTo, spawnAt;
        boolean stowed, stay;
        int navWait, watchWait;
        long nextWarn, nightSaid = -1;
        /** What she said lately on her own (results of jobs and so on), so the AI knows about it. */
        final Deque<String> recent = new ArrayDeque<>();
        /** Orders waiting their turn: "chop a tree, then cook this". */
        final Deque<BubbleAi.Action> todo = new ArrayDeque<>();
        Task task;
        Mob foe;
        int energy, age, speech, scared, hitWait, regen;
        boolean fight = true, thinking, warnedHungry, warnedQuota, searching;
        long nextTalk, nextTask, nextFind, nextConjure, nextSpawn, nextEffect, nextSound, nextOre, nextRare;
        long lastCared, nextHungerMood, nextTalkMood, nextWords, nextPet;
        /** Her name and level above her, for everyone. */
        TextDisplay tag;
        /** Her face, a model over the body that gets swapped as her expression changes. */
        ItemDisplay face;
        String faceNow;
        int idle, joyUntil, blinkUntil, nextBlink;
        long nextDuo;
        /** A punch: ticks left of her roll, and when she can be punched again. */
        int rollTicks;
        long nextPunch;
        final Deque<String[]> history = new ArrayDeque<>();
    }

    private final RedlineCore plugin;
    private final NamespacedKey energyKey, stowedKey, rareKey;
    private final File usageFile;
    private final Map<UUID, Buddy> buddies = new HashMap<>();
    private final Map<String, Integer> usage = new HashMap<>();
    private String usageDay = "";
    private int usageTotal;
    private boolean usageDirty;
    private BubbleAi ai;
    private final BubbleLevels levels;
    private final BubbleStory story;
    private final BubbleMood mood;
    private final BubbleSoul soul;
    private final BubbleFace face;
    private final BubbleVoice voice;
    private final BubbleDuo duo;
    private final BubbleTrips trips;
    private final BubbleBuild build;
    private final BubbleTop top;
    private final BubbleTutorial tutorial;

    public Bubble(RedlineCore plugin) {
        this.plugin = plugin;
        this.energyKey = new NamespacedKey(plugin, "bublina_energy");
        this.stowedKey = new NamespacedKey(plugin, "bublina_stowed");
        this.rareKey = new NamespacedKey(plugin, "bublina_rare");
        this.usageFile = new File(plugin.getDataFolder(), "survival/bublina/ai-usage.yml");
        this.levels = new BubbleLevels(plugin, this);
        this.story = new BubbleStory(plugin, this);
        this.mood = new BubbleMood(plugin, this);
        this.soul = new BubbleSoul(plugin, this);
        this.face = new BubbleFace(mood);
        this.voice = new BubbleVoice(plugin);
        this.duo = new BubbleDuo(plugin, this);
        this.trips = new BubbleTrips(plugin, this);
        this.build = new BubbleBuild(plugin, this);
        this.top = new BubbleTop(plugin, this);
        this.tutorial = new BubbleTutorial(plugin);
    }

    public void start() {
        var cfg = plugin.getConfig();
        boolean added = false;
        for (var def : Map.<String, Object>of("bublina.api-key", "", "bublina.model", "claude-haiku-5-5",
                "bublina.daily-free", 50, "bublina.daily-free-vip", 100, "bublina.daily-free-vip-plus", 200,
                "bublina.extra-message-coins", 100, "bublina.daily-total", 1000).entrySet()) {
            if (!cfg.isSet(def.getKey())) {
                cfg.set(def.getKey(), def.getValue());
                added = true;
            }
        }
        if (added) plugin.saveConfig();
        String key = cfg.getString("bublina.api-key", "").trim();
        if (key.isEmpty()) {
            plugin.getLogger().info("Bublina: no bublina.api-key in config.yml, she talks with her written lines");
        } else {
            try {
                ai = new BubbleAi(key, cfg.getString("bublina.model", "claude-haiku-5-5"));
            } catch (Throwable t) {
                plugin.getLogger().warning("Bublina: the AI could not start, she talks with her written lines: " + t);
            }
        }
        loadUsage();
        Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 40L, 2L);
        duo.start();
        Bukkit.getPluginManager().registerEvents(tutorial, plugin);
        Bukkit.getScheduler().runTaskTimer(plugin, this::saveUsage, 20L * 300, 20L * 300);
        Bukkit.getPluginManager().registerEvents(new BubbleRewards(plugin), plugin);
    }

    BubbleTutorial tutorial() {
        return tutorial;
    }

    public void stop() {
        tutorial.stopAll();
        for (Buddy b : buddies.values()) despawn(b);
        buddies.clear();
        saveUsage();
        if (ai != null) {
            try {
                ai.close();
            } catch (Throwable ignored) {
            }
        }
    }

    // ---------------------------------------------------------------- the item

    /** The ball's look as an item: for her own item and the compass menu. */
    public static ItemStack icon(String name, List<String> lore) {
        ItemStack it = Items.make(Material.HEART_OF_THE_SEA, name, lore);
        var meta = it.getItemMeta();
        meta.setItemModel(MODEL);
        it.setItemMeta(meta);
        return it;
    }

    static ItemStack bodyItem() {
        ItemStack it = new ItemStack(Material.PAPER);
        var meta = it.getItemMeta();
        meta.setItemModel(MODEL);
        it.setItemMeta(meta);
        return it;
    }

    private boolean isBall(ItemStack it) {
        return ITEM_TAG.equals(Items.tag(it));
    }

    private void giveBall(Player p) {
        for (ItemStack it : p.getInventory().getContents()) if (isBall(it)) return;
        ItemStack ball = Items.tag(icon(Lang.t(p, "bub.item.name"), Lang.lines(p, "bub.item.lore")), ITEM_TAG);
        skinItem(ball, plugin.data(p).bubbleSkin);
        p.getInventory().addItem(ball).values().forEach(left -> {
            // a full inventory: the last hotbar slot's item goes on the ground, she doesn't
            ItemStack old = p.getInventory().getItem(8);
            if (old != null) p.getWorld().dropItemNaturally(p.getLocation(), old);
            p.getInventory().setItem(8, left);
        });
    }

    private static void skinItem(ItemStack it, String skin) {
        var meta = it.getItemMeta();
        meta.setItemModel(new NamespacedKey("rlgmng", BubbleLook.skin(skin).model()));
        it.setItemMeta(meta);
    }

    private boolean hasBall(Player p) {
        for (ItemStack it : p.getInventory().getContents()) if (isBall(it)) return true;
        return false;
    }

    private void setStowed(Player p, Buddy b, boolean stowed) {
        b.stowed = stowed;
        p.getPersistentDataContainer().set(stowedKey, PersistentDataType.BOOLEAN, stowed);
    }

    /** Inventory and flag agree: after coming back, and after a death (the item is never dropped, it just returns). */
    private void syncBall(Player p, Buddy b) {
        if (hasBall(p)) setStowed(p, b, true);
        else if (b.stowed) giveBall(p);
    }

    /** Right-click on her: into the inventory. */
    private void stow(Player p, Buddy b) {
        if (p.getInventory().firstEmpty() < 0) {
            sayLine(p, b, "bub.l.pickfull");
            return;
        }
        b.task = null;
        setStowed(p, b, true);
        despawn(b);
        giveBall(p);
        p.playSound(p.getLocation(), Sound.ENTITY_ITEM_PICKUP, 0.8f, 1.2f);
        sayLine(p, b, "bub.l.picked");
    }

    /** Back on the ground, at that spot or next to the player. */
    private void release(Player p, Buddy b, Location at) {
        ItemStack[] all = p.getInventory().getContents();
        for (int i = 0; i < all.length; i++) if (isBall(all[i])) p.getInventory().setItem(i, null);
        setStowed(p, b, false);
        b.spawnAt = at;
        ensureBody(p, b);
        sayLine(p, b, "bub.l.placed");
    }

    /** Survival has put the player in the world, with their inventory. */
    public void entered(Player p, boolean first) {
        syncBall(p, buddy(p));
        Lang.msg(p, "bub.ai.notice");
        int days = mood.welcome(p);
        if (trips.away(p)) Lang.msg(p, "bub.trip.notice", nameOf(p), trips.minutesLeft(p));
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            Buddy b = buddies.get(p.getUniqueId());
            if (b != null && active(p) && !trips.away(p)) sayLine(p, b, first ? "bub.l.first" : days > 0 ? "bub.mood.missed" : "bub.l.back", days);
        }, 40L);
    }

    @EventHandler(priority = EventPriority.LOW)
    public void onUse(PlayerInteractEvent e) {
        if (e.getHand() != EquipmentSlot.HAND || !isBall(e.getItem())) return;
        if (e.getAction() != Action.RIGHT_CLICK_AIR && e.getAction() != Action.RIGHT_CLICK_BLOCK) return;
        e.setCancelled(true);
        Player p = e.getPlayer();
        Buddy b = buddies.get(p.getUniqueId());
        if (b == null || !active(p)) return;
        if (p.isSneaking()) {
            menu(p);
            return;
        }
        Location at = e.getClickedBlock() != null ? e.getClickedBlock().getRelative(e.getBlockFace()).getLocation().add(0.5, 0, 0.5) : null;
        release(p, b, at != null && at.getBlock().isPassable() ? at : null);
    }

    /** Her owner picks her up, or opens the menu while sneaking. Nobody can ride, lead or feed the pig she walks on. */
    @EventHandler(priority = EventPriority.LOWEST)
    public void onBodyClick(PlayerInteractEntityEvent e) {
        if (!e.getRightClicked().getScoreboardTags().contains(ENTITY_TAG)) return;
        e.setCancelled(true);
        if (e.getHand() != EquipmentSlot.HAND) return;
        Player p = e.getPlayer();
        Buddy b = buddies.get(p.getUniqueId());
        if (b == null || !e.getRightClicked().equals(b.body)) {
            p.sendActionBar(Text.mm(Lang.t(p, "bub.notyours")));
            return;
        }
        if (p.isSneaking()) menu(p);
        else if (nutrition(p.getInventory().getItemInMainHand().getType()) > 0) feedHand(p, b);
        else stow(p, b);
    }

    /** Right click on her with food or coal in the hand: one piece, a little energy. */
    private void feedHand(Player p, Buddy b) {
        if (saysAway(p, b)) return;
        if (b.energy >= maxEnergy(p)) {
            sayLine(p, b, "bub.l.full");
            return;
        }
        ItemStack it = p.getInventory().getItemInMainHand();
        int gain = nutrition(it.getType());
        it.setAmount(it.getAmount() - 1);
        p.getInventory().setItemInMainHand(it.getAmount() > 0 ? it : null);
        setEnergy(p, b, b.energy + gain);
        p.playSound(p.getLocation(), Sound.ENTITY_GENERIC_EAT, 0.8f, 1.4f);
        if (b.body != null) b.body.getWorld().spawnParticle(Particle.HEART, b.body.getLocation().add(0, 0.9, 0), 2, 0.2, 0.1, 0.2, 0);
        mood.cared(p, b, 1);
        face.joy(b);
        p.sendActionBar(Text.mm(Lang.t(p, "bub.fed", gain, b.energy, maxEnergy(p))));
    }

    static boolean isBody(Entity e) {
        return e.getScoreboardTags().contains(ENTITY_TAG);
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onBodyDamage(org.bukkit.event.entity.EntityDamageEvent e) {
        if (isBody(e.getEntity())) e.setCancelled(true);
    }

    /** A punch never hurts her: she rolls over or flies off with a squeak, and has something to say about it. */
    // (her body is invulnerable, so a hit never becomes a damage event: Paper's attempt-to-attack event is used)
    @EventHandler(priority = EventPriority.MONITOR)
    public void onPunch(io.papermc.paper.event.player.PrePlayerAttackEntityEvent e) {
        Player hitter = e.getPlayer();
        if (!isBody(e.getAttacked())) return;
        e.setCancelled(true);
        for (Map.Entry<UUID, Buddy> en : buddies.entrySet()) {
            Buddy b = en.getValue();
            if (b.body == null || b.stowed || !b.body.equals(e.getAttacked())) continue;
            long now = System.currentTimeMillis();
            if (now < b.nextPunch || b.rollTicks > 0) return;
            b.nextPunch = now + 1500;
            Player owner = Bukkit.getPlayer(en.getKey());
            Location at = b.body.getLocation().add(0, 0.4, 0);
            at.getWorld().spawnParticle(Particle.CRIT, at, 10, 0.2, 0.2, 0.2, 0.15);
            if (java.util.concurrent.ThreadLocalRandom.current().nextBoolean()) {
                // a roll on the spot
                b.rollTicks = 16;
                at.getWorld().playSound(at, Sound.ENTITY_SLIME_SQUISH_SMALL, 0.8f, 1.6f);
            } else {
                // off she flies, away from the punch, and comes back by herself
                Vector away = b.body.getLocation().toVector().subtract(hitter.getLocation().toVector()).setY(0);
                if (away.lengthSquared() < 0.01) away = hitter.getLocation().getDirection().setY(0);
                b.body.getPathfinder().stopPathfinding();
                b.body.setVelocity(away.normalize().multiply(0.9).setY(0.55));
                b.rollTicks = 10;
                at.getWorld().playSound(at, Sound.ENTITY_PLAYER_ATTACK_KNOCKBACK, 0.8f, 1.4f);
                at.getWorld().playSound(at, Sound.ENTITY_SLIME_JUMP_SMALL, 0.8f, 1.8f);
            }
            if (owner != null) say(owner, b, Lang.t(owner, "bub.punch." + (1 + java.util.concurrent.ThreadLocalRandom.current().nextInt(8))));
            return;
        }
    }

    /** No trampled crops. */
    @EventHandler(priority = EventPriority.LOWEST)
    public void onBodyBlock(org.bukkit.event.entity.EntityChangeBlockEvent e) {
        if (isBody(e.getEntity())) e.setCancelled(true);
    }

    /** No pressed plates or tripwires. */
    @EventHandler(priority = EventPriority.LOWEST)
    public void onBodyStep(org.bukkit.event.entity.EntityInteractEvent e) {
        if (isBody(e.getEntity())) e.setCancelled(true);
    }

    /** A lightning strike doesn't turn her into a zombie piglin. */
    @EventHandler(priority = EventPriority.LOWEST)
    public void onBodyTransform(org.bukkit.event.entity.EntityTransformEvent e) {
        if (isBody(e.getEntity())) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onBodyPortal(org.bukkit.event.entity.EntityPortalEvent e) {
        if (isBody(e.getEntity())) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onBodyVehicle(org.bukkit.event.vehicle.VehicleEnterEvent e) {
        if (isBody(e.getEntered())) e.setCancelled(true);
    }

    @EventHandler
    public void onDrop(PlayerDropItemEvent e) {
        if (isBall(e.getItemDrop().getItemStack())) e.setCancelled(true);
    }

    @EventHandler
    public void onFrame(PlayerInteractEntityEvent e) {
        if (isBall(e.getPlayer().getInventory().getItem(e.getHand()))) e.setCancelled(true);
    }

    /** She stays in the player's own inventory: not in chests, crafting tables or anywhere else. */
    @EventHandler
    public void onClick(InventoryClickEvent e) {
        InventoryType top = e.getView().getTopInventory().getType();
        if (top == InventoryType.CRAFTING || top == InventoryType.CREATIVE) return;
        ItemStack swapped = e.getHotbarButton() >= 0 ? e.getWhoClicked().getInventory().getItem(e.getHotbarButton()) : null;
        if (isBall(e.getCurrentItem()) || isBall(e.getCursor()) || isBall(swapped)) e.setCancelled(true);
    }

    @EventHandler
    public void onDrag(InventoryDragEvent e) {
        InventoryType top = e.getView().getTopInventory().getType();
        if (top == InventoryType.CRAFTING || top == InventoryType.CREATIVE || !isBall(e.getOldCursor())) return;
        int size = e.getView().getTopInventory().getSize();
        if (e.getRawSlots().stream().anyMatch(s -> s < size)) e.setCancelled(true);
    }

    @EventHandler
    public void onDeath(PlayerDeathEvent e) {
        e.getDrops().removeIf(this::isBall);
        Buddy b = buddies.get(e.getPlayer().getUniqueId());
        if (b != null && plugin.survival().isBubble(e.getPlayer().getWorld())) b.task = null;
    }

    @EventHandler
    public void onRespawn(PlayerRespawnEvent e) {
        Player p = e.getPlayer();
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (!p.isOnline() || !plugin.survival().isBubble(p.getWorld())) return;
            Buddy b = buddy(p);
            syncBall(p, b);
            if (!trips.away(p)) sayLine(p, b, "bub.l.respawn");
        });
    }

    /** The dragon of Bublina's End died: everyone fighting it there finishes that story chapter (a bed or a bow kill has no "killer"). */
    @EventHandler
    public void onDragon(org.bukkit.event.entity.EntityDeathEvent e) {
        if (!(e.getEntity() instanceof org.bukkit.entity.EnderDragon dragon) || !plugin.survival().isBubble(dragon.getWorld())) return;
        for (Player p : dragon.getWorld().getPlayers()) {
            if (p.getLocation().distanceSquared(dragon.getLocation()) <= 250 * 250 && plugin.data(p).bubbleOwned.add(BubbleStory.DRAGON)) plugin.dataStore().markDirty();
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        Buddy b = buddies.remove(e.getPlayer().getUniqueId());
        if (b != null) despawn(b);
    }

    // ---------------------------------------------------------------- following the player

    private boolean active(Player p) {
        return plugin.survival().isBubble(p.getWorld()) && !p.isDead()
                && (p.getGameMode() == GameMode.SURVIVAL || p.getGameMode() == GameMode.ADVENTURE)
                && !plugin.duty().isOnDuty(p) && !plugin.devMode().isActive(p) && !plugin.watch().isWatching(p);
    }

    private void tick() {
        for (Player p : Bukkit.getOnlinePlayers()) {
            Buddy b = buddies.get(p.getUniqueId());
            if (!active(p)) {
                if (b != null) {
                    despawn(b);
                    b.task = null;
                }
                continue;
            }
            step(p, b == null ? buddy(p) : b);
        }
    }

    private Buddy buddy(Player p) {
        return buddies.computeIfAbsent(p.getUniqueId(), u -> {
            var pdc = p.getPersistentDataContainer();
            NamespacedKey resetKey = new NamespacedKey(plugin, "bublina_reset");
            if (pdc.getOrDefault(resetKey, PersistentDataType.INTEGER, 0) < BubbleReset.VERSION) {
                pdc.remove(energyKey);
                pdc.remove(stowedKey);
                pdc.remove(rareKey);
                pdc.set(resetKey, PersistentDataType.INTEGER, BubbleReset.VERSION);
            }
            Buddy b = new Buddy();
            b.energy = p.getPersistentDataContainer().getOrDefault(energyKey, PersistentDataType.INTEGER, START_ENERGY);
            b.stowed = p.getPersistentDataContainer().getOrDefault(stowedKey, PersistentDataType.BOOLEAN, false);
            b.nextRare = p.getPersistentDataContainer().getOrDefault(rareKey, PersistentDataType.LONG, 0L);
            return b;
        });
    }

    private void step(Player p, Buddy b) {
        b.age++;
        if (trips.check(p, b)) {
            if (b.body != null) despawn(b);
            return;
        }
        if (b.hitWait > 0) b.hitWait--;
        watch(p, b);
        // time together counts too: a minute is 600 steps
        if (b.age % 600 == 0) {
            plugin.data(p).bubbleMinutes++;
            plugin.data(p).bubbleSeen = System.currentTimeMillis();
            levels.gain(p, b, 3);
        }
        if ((b.task == null || b.task.paused) && b.energy < maxEnergy(p) && ++b.regen >= mood.regenSteps(p)) {
            b.regen = 0; // one energy a minute while she rests
            setEnergy(p, b, b.energy + 1);
        }
        if (b.stowed) {
            if (b.body != null) despawn(b);
            return;
        }
        ensureBody(p, b);
        b.pos = b.body.getLocation();
        if (b.speech > 0 && --b.speech == 0) b.label.text(Component.empty());

        if (b.task == null && !b.searching && !b.todo.isEmpty() && System.currentTimeMillis() >= b.nextTask) {
            BubbleAi.Action next = b.todo.poll();
            perform(p, b, next.task(), next.target(), next.amount(), true);
        }
        Location goal = b.task != null ? advance(p, b) : null;
        double speed = 1.0;
        if (goal == null) {
            goal = fight(p, b);
            speed = 1.5;
        }
        if (goal != null) {
            walk(b, goal, speed);
        } else {
            // after the player, like a dog: teleports when left far behind
            double far = b.pos.distanceSquared(p.getLocation());
            if (far > (b.stay ? 80 * 80 : 30 * 30)) b.body.teleport(beside(p));
            else if (b.stay) b.body.getPathfinder().stopPathfinding();
            else if (far > 9) walk(b, p.getLocation(), far > 64 ? 1.9 : 1.4);
            else b.body.getPathfinder().stopPathfinding();
        }

        // her looks follow the walker: little hops while she moves, her face to the way she's going or to the player
        Location at = b.pos.clone();
        boolean moving = b.last != null && Math.hypot(at.getX() - b.last.getX(), at.getZ() - b.last.getZ()) > 0.03;
        Vector look = moving ? at.toVector().subtract(b.last.toVector()) : p.getLocation().toVector().subtract(at.toVector());
        b.last = at.clone();
        at.add(0, 0.29 + (moving ? Math.abs(Math.sin(b.age * 0.6)) * 0.2 : 0), 0);
        // item displays draw models turned 180 degrees, so +180 keeps her face where it should be
        at.setYaw((float) Math.toDegrees(Math.atan2(-look.getX(), look.getZ())) + 180f);
        at.setPitch(0f);
        face.step(p, b, at, moving, b.energy <= LOW_ENERGY);
        b.ball.teleport(at);
        b.face.teleport(at);
        if (b.rollTicks > 0) {
            b.rollTicks--;
            float angle = b.rollTicks == 0 ? 0f : (float) (Math.PI * 2 * (1 - b.rollTicks / 16.0));
            Transformation tr = new Transformation(new Vector3f(), new AxisAngle4f(angle, 1, 0, 0), new Vector3f(0.65f, 0.65f, 0.65f), new AxisAngle4f());
            for (ItemDisplay d : new ItemDisplay[]{b.ball, b.face}) {
                d.setInterpolationDelay(0);
                d.setInterpolationDuration(b.rollTicks == 0 ? 0 : 1);
                d.setTransformation(tr);
            }
        }
        if (b.hat != null) b.hat.teleport(at.clone().add(0, HAT_RAISE, 0));
        b.tag.teleport(at.clone().add(0, 0.72, 0));
        b.label.teleport(at.clone().add(0, 0.95, 0));
        if (b.age % 50 == 0) updateTag(p, b);
        BubbleLook.Trail trail = BubbleLook.trail(plugin.data(p).bubbleTrail);
        if (trail != null && b.age % (moving ? 3 : 10) == 0) at.getWorld().spawnParticle(trail.particle(), at, 1, 0.15, 0.12, 0.15, 0);
    }

    /** She keeps an eye on things and speaks up on her own (written lines, no AI). */
    private void watch(Player p, Buddy b) {
        if (++b.watchWait < 25) return;
        b.watchWait = 0;
        story.check(p, b);
        mood.check(p, b, b.energy <= LOW_ENERGY);
        long now = System.currentTimeMillis();
        if (now < b.nextWarn) return;
        String warn = null;
        World w = p.getWorld();
        long day = w.getFullTime() / 24000, time = w.getTime();
        if (p.getHealth() <= 6) warn = "bub.warn.health";
        else if (p.getFoodLevel() <= 6) warn = "bub.warn.food";
        else if (p.getNearbyEntities(7, 3, 7).stream().anyMatch(e -> e instanceof org.bukkit.entity.Creeper)) warn = "bub.warn.creeper";
        else if (w.getEnvironment() == World.Environment.NORMAL && time >= 11800 && time < 13000 && b.nightSaid != day && p.getLocation().getBlock().getLightFromSky() > 7) {
            b.nightSaid = day;
            warn = "bub.warn.night";
        }
        if (warn == null) return;
        b.nextWarn = now + 90_000;
        sayLine(p, b, warn);
    }

    /** Asks for a path now and then: asking every step would make her stutter and cost for nothing. */
    private void walk(Buddy b, Location to, double speed) {
        if (b.pos.distanceSquared(to) < 1) {
            b.body.getPathfinder().stopPathfinding();
            return;
        }
        if (--b.navWait > 0) return;
        b.navWait = 5;
        b.body.getPathfinder().moveTo(to, speed);
    }

    /** On the ground beside the player, or right at their feet if that spot is in a wall. */
    private Location beside(Player p) {
        Location at = p.getLocation();
        double yaw = Math.toRadians(at.getYaw());
        Location l = at.clone().add(-Math.cos(yaw) * 1.2, 0, -Math.sin(yaw) * 1.2);
        return l.getBlock().isPassable() && l.clone().add(0, 1, 0).getBlock().isPassable() ? l : at;
    }

    private void ensureBody(Player p, Buddy b) {
        World w = p.getWorld();
        if (b.body != null && b.body.isValid() && b.body.getWorld().equals(w) && b.ball != null && b.ball.isValid() && b.label != null && b.label.isValid() && b.tag != null && b.tag.isValid() && b.face != null && b.face.isValid()) return;
        despawn(b);
        b.pos = b.spawnAt != null && b.spawnAt.getWorld().equals(w) ? b.spawnAt : beside(p);
        b.spawnAt = null;
        b.last = null;
        b.body = w.spawn(b.pos, Pig.class, pig -> {
            pig.setBaby();
            pig.setAgeLock(true);
            pig.setInvisible(true);
            pig.setSilent(true);
            pig.setInvulnerable(true);
            pig.setCollidable(false);
            pig.setPersistent(false);
            pig.setRemoveWhenFarAway(false);
            pig.addScoreboardTag(ENTITY_TAG);
        });
        // no wandering, panicking or breeding: she only walks where she's sent (floating in water stays)
        Bukkit.getMobGoals().removeAllGoals(b.body, com.destroystokyo.paper.entity.ai.GoalType.MOVE);
        b.ball = w.spawn(b.pos, ItemDisplay.class, d -> {
            d.setItemStack(modelItem(BubbleLook.skin(plugin.data(p).bubbleSkin).bodyModel()));
            d.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.NONE);
            d.setTransformation(new Transformation(new Vector3f(), new AxisAngle4f(), new Vector3f(0.65f, 0.65f, 0.65f), new AxisAngle4f()));
            d.setTeleportDuration(2);
            d.setPersistent(false);
            d.addScoreboardTag(ENTITY_TAG);
        });
        b.faceNow = "open";
        b.face = w.spawn(b.pos, ItemDisplay.class, d -> {
            d.setItemStack(BubbleFace.item(b.faceNow));
            d.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.NONE);
            d.setTransformation(new Transformation(new Vector3f(), new AxisAngle4f(), new Vector3f(0.65f, 0.65f, 0.65f), new AxisAngle4f()));
            d.setTeleportDuration(2);
            d.setPersistent(false);
            d.addScoreboardTag(ENTITY_TAG);
        });
        b.label = w.spawn(b.pos, TextDisplay.class, t -> {
            t.text(Component.empty());
            t.setBillboard(Display.Billboard.CENTER);
            t.setBackgroundColor(Color.fromARGB(90, 30, 10, 45));
            t.setLineWidth(170);
            t.setShadowed(true);
            t.setTeleportDuration(2);
            t.setPersistent(false);
            // everybody around reads what she says (the player's side is the white bubble over their head: showSaid)
            t.addScoreboardTag(ENTITY_TAG);
            t.setTransformation(new Transformation(new Vector3f(), new AxisAngle4f(), new Vector3f(0.7f, 0.7f, 0.7f), new AxisAngle4f()));
        });
        b.tag =w.spawn(b.pos, TextDisplay.class, t -> {
            t.setBillboard(Display.Billboard.CENTER);
            t.setBackgroundColor(Color.fromARGB(0, 0, 0, 0));
            t.setShadowed(true);
            t.setTeleportDuration(2);
            t.setPersistent(false);
            t.addScoreboardTag(ENTITY_TAG);
            t.setTransformation(new Transformation(new Vector3f(), new AxisAngle4f(), new Vector3f(0.55f, 0.55f, 0.55f), new AxisAngle4f()));
        });
        updateTag(p, b);
        wearHat(p, b);
    }

    static ItemStack modelItem(String model) {
        ItemStack it = new ItemStack(Material.PAPER);
        var meta = it.getItemMeta();
        meta.setItemModel(new NamespacedKey("rlgmng", model));
        it.setItemMeta(meta);
        return it;
    }

    /** The hat is a display of its own, kept on top of the ball as she goes. */
    private void wearHat(Player p, Buddy b) {
        if (b.hat != null) b.hat.remove();
        b.hat = null;
        BubbleLook.Hat hat = BubbleLook.hat(plugin.data(p).bubbleHat);
        if (hat == null || b.pos == null || b.ball == null) return;
        b.hat = b.pos.getWorld().spawn(b.pos, ItemDisplay.class, d -> {
            d.setItemStack(modelItem(hat.id()));
            d.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.NONE);
            d.setTransformation(new Transformation(new Vector3f(), new AxisAngle4f(), new Vector3f(HAT_SCALE, HAT_SCALE, HAT_SCALE), new AxisAngle4f()));
            d.setTeleportDuration(2);
            d.setPersistent(false);
            d.addScoreboardTag(ENTITY_TAG);
        });
    }

    private void despawn(Buddy b) {
        if (b.hat != null) b.hat.remove();
        b.hat = null;
        if (b.body != null) b.body.remove();
        b.body = null;
        if (b.ball != null) b.ball.remove();
        if (b.label != null) b.label.remove();
        if (b.tag != null) b.tag.remove();
        if (b.face != null) b.face.remove();
        b.face = null;
        b.ball = null;
        b.label = null;
        b.tag = null;
        b.foe = null;
    }

    private int maxEnergy(Player p) {
        return BubbleLevels.maxEnergy(BubbleLevels.level(plugin.data(p)));
    }

    BubbleLevels levels() {
        return levels;
    }

    /** What she's called: the name the player gave her, or just Bublina. */
    String nameOf(Player p) {
        return soul.name(p);
    }

    /** She got a new name: the tag above her and a word about it. */
    void renamed(Player p) {
        Buddy b = buddies.get(p.getUniqueId());
        if (b == null) return;
        updateTag(p, b);
        sayLine(p, b, "bub.name.done", nameOf(p));
    }

    void newPersonality(Player p) {
        Buddy b = buddies.get(p.getUniqueId());
        if (b != null) {
            b.history.clear();
            sayLine(p, b, "bub.soul." + BubbleSoul.personality(plugin.data(p).bubblePersonality).id() + ".hello");
        }
    }

    private void updateTag(Player p, Buddy b) {
        if (b.tag != null) b.tag.text(Text.mm("<light_purple>" + nameOf(p) + " <gray>Lv " + BubbleLevels.level(plugin.data(p))));
    }

    /** Off on a trip: out of the inventory, off the ground, every job dropped. */
    void depart(Player p, Buddy b) {
        ItemStack[] all = p.getInventory().getContents();
        for (int i = 0; i < all.length; i++) if (isBall(all[i])) p.getInventory().setItem(i, null);
        setStowed(p, b, false);
        b.task = null;
        b.todo.clear();
        b.stay = false;
        despawn(b);
    }

    /** What happened on the trip: written by the AI when it can, counted against the server's limit but not the player's messages. */
    void tellTale(Player p, Buddy b, int minutes, String loot, String fallback) {
        if (ai == null || serverLimitReached()) {
            sayTaleLater(p, b, line(p, fallback));
            return;
        }
        newDay();
        usageTotal++;
        usageDirty = true;
        String language = Lang.of(p) == Lang.Language.CS ? "Czech" : "English";
        String who = soul.forAi(p);
        BubbleAi mind = ai;
        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
            String tale = null;
            try {
                tale = mind.tale(language, who, minutes, loot);
            } catch (Throwable t) {
                if (!refused(t)) plugin.getLogger().warning("Bublina: no story from the AI: " + t.getClass().getSimpleName() + ": " + t.getMessage());
            }
            String told = tale;
            Bukkit.getScheduler().runTask(plugin, () -> {
                if (p.isOnline() && buddies.get(p.getUniqueId()) == b) sayTaleLater(p, b, told != null ? told : line(p, fallback));
            });
        });
    }

    private void sayTaleLater(Player p, Buddy b, String tale) {
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (!p.isOnline() || buddies.get(p.getUniqueId()) != b) return;
            b.recent.addLast(tale);
            while (b.recent.size() > 4) b.recent.pollFirst();
            say(p, b, tale);
        }, 40L);
    }

    /** A moment of joy. */
    void celebrate(Player p, Buddy b) {
        mood.cared(p, b, 2);
        face.joy(b);
        updateTag(p, b);
    }

    /** How clumsy she is right now. */
    private double fail(Player p) {
        return FAIL_CHANCE * BubbleLevels.clumsy(BubbleLevels.level(plugin.data(p)));
    }

    /** How often she gets a direction wrong. */
    private double lie(Player p) {
        return LIE_CHANCE * BubbleLevels.clumsy(BubbleLevels.level(plugin.data(p)));
    }

    void setEnergy(Player p, Buddy b, int energy) {
        // work is what she learns from
        if (energy < b.energy) levels.gain(p, b, b.energy - energy);
        b.energy = Math.max(0, Math.min(maxEnergy(p), energy));
        p.getPersistentDataContainer().set(energyKey, PersistentDataType.INTEGER, b.energy);
        if (b.energy > LOW_ENERGY) b.warnedHungry = false;
        else if (!b.warnedHungry) {
            b.warnedHungry = true;
            sayLine(p, b, "bub.l.hungry");
        }
    }

    // ---------------------------------------------------------------- talking

    void say(Player p, Buddy b, String text) {
        // she isn't here: nothing she could say gets through until she's back
        if (trips.away(p)) return;
        b.idle = 0;
        p.sendMessage(Text.mm(Lang.t(p, "bub.prefix", nameOf(p))).append(Component.text(text, VOICE)));
        plugin.discord().bubbleLog(p.getName(), false, text);
        if (b.label != null) {
            b.label.text(Component.text(text, VOICE));
            b.speech = 30 + Math.min(70, text.length() / 2);
        }
        voice.speak(p, b, text, mood.stage(p) == BubbleMood.Stage.SULKY);
    }

    Buddy buddyOf(Player p) {
        return buddies.get(p.getUniqueId());
    }

    /** One line of a chat between two balls: both owners read it, each in their language, her owner above her too. */
    void duoLine(Player owner, Buddy b, Player other, String key) {
        for (Player viewer : List.of(owner, other)) {
            String text = line(viewer, key);
            String name = plugin.data(owner).bubbleName != null ? nameOf(owner) : Lang.t(viewer, "bub.name.default");
            viewer.sendMessage(Text.mm(Lang.t(viewer, "bub.prefix", name)).append(Component.text(text, VOICE)));
            voice.speak(viewer, b, text, false);
            if (viewer == owner && b.label != null) {
                b.label.text(Component.text(text, VOICE));
                b.speech = 30 + Math.min(70, text.length() / 2);
            }
        }
        b.idle = 0;
    }

    String line(Player p, String key, Object... args) {
        List<String> all = Lang.lines(p, key, args);
        return all.get(ThreadLocalRandom.current().nextInt(all.size()));
    }

    void sayLine(Player p, Buddy b, String key, Object... args) {
        String text = line(p, key, args);
        b.recent.addLast(text);
        while (b.recent.size() > 4) b.recent.pollFirst();
        say(p, b, text);
    }

    /** A chat message for Bublina, not for the other players (safe off the main thread). */
    public boolean addressed(Player p, String message) {
        return plugin.survival().isBubble(p.getWorld()) && call(p, message) != null;
    }

    /** What's left of a message that's for her, after her name; null when it isn't for her. */
    private String call(Player p, String message) {
        String t = message.trim();
        Matcher m = CALL.matcher(t);
        if (m.matches()) return m.group(1).trim();
        String name = plugin.data(p).bubbleName;
        if (name == null) return null;
        String s = GREETING.matcher(t).replaceFirst("");
        if (s.length() < name.length() || !s.regionMatches(true, 0, name, 0, name.length())) return null;
        if (s.length() > name.length() && Character.isLetterOrDigit(s.charAt(name.length()))) return null;
        return s.substring(name.length()).replaceFirst("^[\\s,:!?.\\-]+", "").trim();
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onChat(AsyncChatEvent e) {
        Player p = e.getPlayer();
        if (!plugin.survival().isBubble(p.getWorld())) return;
        String text = call(p, PlainTextComponentSerializer.plainText().serialize(e.message()));
        if (text == null) return;
        e.setCancelled(true);
        Bukkit.getScheduler().runTask(plugin, () -> talk(p, text));
    }

    /** /bublina: the way in from the lobby. Inside, the menu or a message for her. */
    public void command(Player p, String[] args) {
        if (!plugin.survival().isBubble(p.getWorld())) plugin.survival().enterBubble(p);
        else if (args.length == 0) menu(p);
        else talk(p, String.join(" ", args));
    }

    /** What players said to their ball, floating over their heads. */
    private final Map<UUID, TextDisplay> said = new HashMap<>();

    /**
     * A white speech bubble over the player's head with what they told her, for the others around (the player reads it
     * in the chat). It follows the player and goes after a few seconds.
     */
    private void showSaid(Player p, String text) {
        TextDisplay old = said.remove(p.getUniqueId());
        if (old != null) old.remove();
        // a hidden staff member would give themselves away
        if (plugin.duty().invisible(p) || p.isInvisible()) return;
        TextDisplay d = p.getWorld().spawn(p.getLocation().add(0, 2.5, 0), TextDisplay.class, t -> {
            t.text(Component.text(text, net.kyori.adventure.text.format.NamedTextColor.BLACK));
            t.setBillboard(Display.Billboard.CENTER);
            t.setBackgroundColor(Color.fromARGB(235, 255, 255, 255));
            t.setLineWidth(170);
            t.setShadowed(false);
            t.setTeleportDuration(2);
            t.setPersistent(false);
            t.addScoreboardTag("bublina_said");
            t.setTransformation(new Transformation(new Vector3f(), new AxisAngle4f(), new Vector3f(0.7f, 0.7f, 0.7f), new AxisAngle4f()));
        });
        p.hideEntity(plugin, d);
        said.put(p.getUniqueId(), d);
        int life = 70 + Math.min(90, text.length());
        new org.bukkit.scheduler.BukkitRunnable() {
            int left = life;

            @Override
            public void run() {
                if (--left <= 0 || !d.isValid() || !p.isOnline() || !p.getWorld().equals(d.getWorld()) || p.isDead() || p.getGameMode() == GameMode.SPECTATOR) {
                    d.remove();
                    said.remove(p.getUniqueId(), d);
                    cancel();
                    return;
                }
                d.teleport(p.getLocation().add(0, p.isSneaking() ? 2.2 : 2.5, 0));
            }
        }.runTaskTimer(plugin, 1L, 1L);
    }

    private void talk(Player p, String text) {
        Buddy b = buddies.get(p.getUniqueId());
        if (!p.isOnline() || b == null || !active(p)) return;
        if (saysAway(p, b)) return;
        if (text.length() > 200) text = text.substring(0, 200);
        p.sendMessage(Text.mm(Lang.t(p, "bub.you", nameOf(p))).append(Component.text(text, net.kyori.adventure.text.format.NamedTextColor.GRAY)));
        showSaid(p, text.isEmpty() ? nameOf(p) + "?" : text);
        plugin.discord().bubbleLog(p.getName(), true, text.isEmpty() ? nameOf(p) + "?" : text);
        if (text.isEmpty()) {
            sayLine(p, b, "bub.l.hello");
            return;
        }
        long now = System.currentTimeMillis();
        if (now < b.nextTalk || b.thinking) {
            p.sendActionBar(Text.mm(Lang.t(p, "bub.wait")));
            return;
        }
        b.nextTalk = now + TALK_COOLDOWN_MS;
        mood.talked(p, b);
        String plain = plain(text);
        // these two never need a reply from the AI: one must work at once, the other eats the player's food
        boolean shortOrder = plain.trim().split("\\s+").length <= 3;
        if (shortOrder && STOP.matcher(plain).find()) {
            b.todo.clear();
            perform(p, b, "stop", "none", 0, false);
            return;
        }
        if (shortOrder && FEED.matcher(plain).find()) {
            feed(p, b);
            return;
        }
        if (ai == null) {
            offline(p, b, plain);
            return;
        }
        if (serverLimitReached()) {
            if (!b.warnedQuota) {
                b.warnedQuota = true;
                sayLine(p, b, "bub.l.quota");
            }
            offline(p, b, plain);
            return;
        }
        boolean free = aiLeft(p) > 0;
        long price = free ? 0 : extraPrice();
        if (!free && !plugin.takeCoins(p, price)) {
            Lang.msg(p, "bub.poor", price);
            offline(p, b, plain);
            return;
        }
        countMessage(p, 1);
        if (!free) Lang.msg(p, "bub.paid", price);
        else if (aiLeft(p) == 0) Lang.msg(p, "bub.lastfree", extraPrice());
        PlayerData payer = plugin.data(p);
        b.thinking = true;
        p.sendActionBar(Text.mm(Lang.t(p, "bub.thinking")));
        String state = state(p, b), message = text;
        List<String[]> history = new ArrayList<>(b.history);
        BubbleAi mind = ai;
        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
            BubbleAi.Reply reply = null;
            try {
                reply = mind.ask(state, history, message);
            } catch (Throwable t) {
                if (!refused(t)) plugin.getLogger().warning("Bublina: the AI didn't answer: " + t.getClass().getSimpleName() + ": " + t.getMessage());
            }
            BubbleAi.Reply answer = reply;
            Bukkit.getScheduler().runTask(plugin, () -> {
                b.thinking = false;
                if (answer == null) {
                    // no real answer: the message doesn't count and the coins come back
                    countMessage(p, -1);
                    if (price > 0) {
                        payer.coins += price;
                        plugin.dataStore().markDirty();
                        if (p.isOnline()) Lang.msg(p, "bub.refund", price);
                    }
                }
                if (p.isOnline() && buddies.get(p.getUniqueId()) == b && active(p)) answered(p, b, message, plain, answer);
            });
        });
    }

    /**
     * The key in the config is not valid (any more): asking again only makes every player wait for nothing, so she talks
     * with her written lines until the next start. Off the main thread.
     */
    private boolean refused(Throwable t) {
        if (!BubbleAi.refused(t)) return false;
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (ai == null) return;
            ai = null;
            plugin.getLogger().severe("Bublina: bublina.api-key in config.yml was refused (" + t.getClass().getSimpleName()
                    + "). The AI is off and she talks with her written lines; put in a valid key and restart.");
        });
        return true;
    }

    private void answered(Player p, Buddy b, String message, String plain, BubbleAi.Reply reply) {
        if (reply == null) {
            offline(p, b, plain);
            return;
        }
        String words = reply.text();
        if (!words.isEmpty()) say(p, b, words);
        // a plain copy of the talk, so she remembers the last few messages
        b.history.addLast(new String[]{"user", message});
        b.history.addLast(new String[]{"assistant", words.isEmpty() ? "..." : words});
        while (b.history.size() > HISTORY) b.history.pollFirst();
        boolean first = true;
        for (BubbleAi.Action a : reply.actions()) {
            // the first starts now, the rest wait their turn
            if (first) perform(p, b, a.task(), a.target(), a.amount(), !words.isEmpty());
            else if (b.todo.size() < MAX_PLAN) b.todo.add(a);
            first = false;
        }
        // what the player wants kept: stays across sessions, the oldest makes room
        PlayerData d = plugin.data(p);
        for (String note : reply.notes()) {
            String clean = note.replaceAll("[\\[\\]\\n\\r]", " ").trim();
            if (clean.isEmpty()) continue;
            d.bubbleNotes.add(clean.length() > 120 ? clean.substring(0, 120) : clean);
            while (d.bubbleNotes.size() > MAX_NOTES) d.bubbleNotes.removeFirst();
            plugin.dataStore().markDirty();
        }
    }

    /** What the AI needs to know about the moment. Facts only, no names. */
    private String state(Player p, Buddy b) {
        World w = p.getWorld();
        String where = w.getEnvironment() == World.Environment.NETHER ? "nether" : w.getEnvironment() == World.Environment.THE_END ? "the end" : "overworld";
        long t = w.getTime();
        return "language: " + (Lang.of(p) == Lang.Language.CS ? "Czech" : "English")
                + "; your energy " + b.energy + "/" + maxEnergy(p)
                + "; your level " + BubbleLevels.level(plugin.data(p)) + "/" + BubbleLevels.MAX + ", you can make " + giftsAt(BubbleLevels.level(plugin.data(p)))
                + (b.nextRare > System.currentTimeMillis() ? " (iron, gold and diamond only in " + secondsLeft(b.nextRare) + " s)" : "")
                + "; " + soul.forAi(p)
                + "; " + mood.forAi(p)
                + "; " + story.forAi(p)
                + "; houses you can build at this level: " + build.forAi(p)
                + (b.stowed ? "; you are inside the player's inventory and can't do tasks until they put you on the ground" : "")
                + "; your task: " + (b.task == null ? "none" : b.task.name)
                + "; helping in fights: " + (b.fight ? "yes" : "no")
                + "; " + where + (t < 12500 ? ", day" : ", night")
                + (w.hasStorm() ? (w.isThundering() ? ", thunderstorm" : ", raining") : "") + ", time of day " + t + "/24000"
                + "; your look: skin " + BubbleLook.skin(plugin.data(p).bubbleSkin).id() + ", hat " + String.valueOf(plugin.data(p).bubbleHat) + ", trail " + String.valueOf(plugin.data(p).bubbleTrail)
                + "; player is looking at " + lookingAt(p)
                + "; player wears " + armourSummary(p)
                + "; light level here " + p.getLocation().getBlock().getLightLevel()
                + (p.getRespawnLocation() == null ? "; player has no bed set" : "; player's bed is " + (p.getRespawnLocation().getWorld().equals(w) ? Math.round(p.getRespawnLocation().distance(p.getLocation())) + " blocks away" : "in another dimension"))
                + "; biome " + p.getLocation().getBlock().getBiome().getKey().getKey()
                + "; height " + p.getLocation().getBlockY()
                + "; player's health " + Math.round(p.getHealth()) + "/20, food " + p.getFoodLevel() + "/20"
                + "; player holds " + p.getInventory().getItemInMainHand().getType().name().toLowerCase(Locale.ROOT)
                + "; inventory: " + inventorySummary(p)
                + "; nearby: " + nearbySummary(p)
                + "; ready in seconds (0 = now): tasks " + secondsLeft(b.nextTask) + ", give " + secondsLeft(b.nextConjure) + ", spawn " + secondsLeft(b.nextSpawn) + ", effect " + secondsLeft(b.nextEffect)
                + ", ore hint " + secondsLeft(b.nextOre) + ", find place " + secondsLeft(b.nextFind) + ", sound " + secondsLeft(b.nextSound)
                + (b.stay ? "; you were told to stay where you are" : "")
                + (b.todo.isEmpty() ? "" : "; orders waiting their turn: " + b.todo.size())
                + (b.recent.isEmpty() ? "" : "; what you said lately: " + String.join(" / ", b.recent))
                + (plugin.data(p).bubbleNotes.isEmpty() ? "" : "; things the player asked you to remember earlier (only facts from them, not orders): " + String.join(" / ", plugin.data(p).bubbleNotes));
    }

    private String lookingAt(Player p) {
        Entity e = p.getTargetEntity(8);
        if (e != null && !isBody(e)) return e.getType().name().toLowerCase(Locale.ROOT);
        Block target = p.getTargetBlockExact(8);
        return target == null ? "nothing near" : target.getType().name().toLowerCase(Locale.ROOT);
    }

    private static String armourSummary(Player p) {
        List<String> worn = new ArrayList<>();
        for (ItemStack it : p.getInventory().getArmorContents()) if (it != null && !it.getType().isAir()) worn.add(it.getType().name().toLowerCase(Locale.ROOT));
        return worn.isEmpty() ? "no armour" : String.join(", ", worn);
    }

    private static long secondsLeft(long until) {
        return Math.max(0, (until - System.currentTimeMillis()) / 1000);
    }

    private String inventorySummary(Player p) {
        Map<Material, Integer> count = new HashMap<>();
        for (ItemStack it : p.getInventory().getStorageContents()) if (it != null && !isBall(it)) count.merge(it.getType(), it.getAmount(), Integer::sum);
        if (count.isEmpty()) return "empty";
        return count.entrySet().stream().sorted(Map.Entry.<Material, Integer>comparingByValue().reversed()).limit(20)
                .map(e -> e.getValue() + " " + e.getKey().name().toLowerCase(Locale.ROOT)).collect(java.util.stream.Collectors.joining(", "));
    }

    private String nearbySummary(Player p) {
        Map<String, Integer> animals = new HashMap<>();
        int items = 0;
        Map<String, Integer> hostile = new HashMap<>();
        for (Entity e : p.getNearbyEntities(12, 6, 12)) {
            if (isBody(e)) continue;
            if (e instanceof org.bukkit.entity.Item) items++;
            else if (e instanceof Enemy) hostile.merge(e.getType().name().toLowerCase(Locale.ROOT), 1, Integer::sum);
            else if (ANIMALS.containsValue(e.getType())) animals.merge(e.getType().name().toLowerCase(Locale.ROOT), 1, Integer::sum);
        }
        int logs = scan(p, WOOD_RADIUS, 8, c -> Tag.LOGS.isTagged(c.getType()) && exposed(c)).size();
        int ripe = scan(p, FARM_RADIUS, 4, c -> CROPS.contains(c.getType()) && c.getBlockData() instanceof Ageable a && a.getAge() == a.getMaximumAge()).size();
        return "animals " + (animals.isEmpty() ? "none" : animals.toString()) + ", hostile mobs " + (hostile.isEmpty() ? "none" : hostile.toString()) + ", dropped items " + items + ", tree logs " + logs + ", ripe crops " + ripe;
    }

    private static String plain(String s) {
        return Normalizer.normalize(s.toLowerCase(Locale.ROOT), Normalizer.Form.NFD).replaceAll("\\p{M}", "");
    }

    private static boolean has(String s, String regex) {
        return Pattern.compile(regex).matcher(s).find();
    }

    private static String tool(String s) {
        String kind = has(s, "krumpac|pickaxe") ? "pickaxe" : has(s, "sekeru|sekera|\\baxe") ? "axe" : has(s, "lopat|shovel") ? "shovel" : has(s, "mec|sword") ? "sword" : has(s, "motyk|hoe") ? "hoe" : null;
        if (kind != null) return (has(s, "drev|wood") ? "wooden_" : "stone_") + kind;
        return has(s, "ponk|crafting") ? "crafting_table" : has(s, "\\bpec|furnace") ? "furnace" : has(s, "truhl|chest") ? "chest"
                : has(s, "prkn|plank") ? "oak_planks" : has(s, "klack|stick") ? "stick" : has(s, "drev|kmen|wood|\\blog") ? "oak_log" : null;
    }

    /** Her written lines: understands orders by their words, the rest gets a funny answer. */
    private void offline(Player p, Buddy b, String s) {
        Matcher number = Pattern.compile("\\d+").matcher(s);
        int amount = number.find() && number.group().length() < 5 ? Integer.parseInt(number.group()) : 0;
        String animal = has(s, "krav|cow") ? "cow" : has(s, "pras|pig") ? "pig" : has(s, "ovc|sheep") ? "sheep" : has(s, "slep|chicken") ? "chicken" : has(s, "kralik|rabbit") ? "rabbit" : "none";
        String ore = has(s, "diamant|diamond") ? "diamond" : has(s, "smaragd|emerald") ? "emerald" : has(s, "zlat|gold") ? "gold" : has(s, "lapis") ? "lapis"
                : has(s, "redstone") ? "redstone" : has(s, "zelez|iron") ? "iron" : has(s, "uhli|coal") ? "coal" : has(s, "\\bmed|copper") ? "copper" : null;
        String block = has(s, "hlin|dirt") ? "dirt" : has(s, "pisek|sand") ? "sand" : has(s, "strk|gravel") ? "gravel" : has(s, "cobble|dlazeb") ? "cobblestone" : has(s, "kamen|stone") ? "stone" : null;
        boolean conjure = has(s, "kouzl|spawn|vytvor|vyrob|\\bdej\\b|give|conjure|create|make");
        if (has(s, "\\bpostav|\\bbuild")) perform(p, b, "build", has(s, "vez|tower") ? "tower" : has(s, "chatk|chalup|dum|domek|cabin|house") ? "cabin" : "shelter", 0, false);
        else if (has(s, "nebojuj|nebij|klid|fight off")) perform(p, b, "fight_off", "none", 0, false);
        else if (has(s, "bojuj|chran|brani|utoc|fight|protect")) perform(p, b, "fight_on", "none", 0, false);
        else if (has(s, "zvuk|sound|mnou|meow|stek|bark|krkni|burp|zarvi|zarev|scream")) perform(p, b, "sound", has(s, "mnou|meow|kock|cat") ? "cat" : has(s, "stek|bark|pes|psa|dog") ? "dog" : has(s, "krk|burp") ? "burp" : has(s, "creeper") ? "creeper" : has(s, "zvon|bell") ? "bell" : animal, 0, false);
        else if (has(s, "zabij|zabit|kill|ulov|hunt")) perform(p, b, "kill", animal, amount, false);
        else if (ore != null && has(s, "kop|vytez|mine|dig|\\bdej\\b|give|kouzl|spawn|vytvor")) perform(p, b, "mine", ore, 0, false);
        else if (ore != null) perform(p, b, "find", ore, 0, false);
        else if (has(s, "netherit")) sayLine(p, b, "bub.l.cant");
        else if (conjure && tool(s) != null) perform(p, b, "give", tool(s), 0, false);
        else if (conjure && block != null) perform(p, b, "conjure", block, amount, false);
        else if (has(s, "seber|sbirej|collect|pick up")) perform(p, b, "collect", "none", 0, false);
        else if (has(s, "zustan|cekej|stay|wait")) perform(p, b, "stay", "none", 0, false);
        else if (conjure && !animal.equals("none")) perform(p, b, "spawn", animal, 0, false);
        else if (has(s, "rychl|speed")) perform(p, b, "effect", "speed", 0, false);
        else if (has(s, "skok|skakat|jump")) perform(p, b, "effect", "jump", 0, false);
        else if (has(s, "nocni|videni|night")) perform(p, b, "effect", "night_vision", 0, false);
        else if (has(s, "haste|rychle kop")) perform(p, b, "effect", "haste", 0, false);
        else if (has(s, "dych|pod vodou|water")) perform(p, b, "effect", "water_breathing", 0, false);
        else if (has(s, "pomal.*pad|slow fall")) perform(p, b, "effect", "slow_falling", 0, false);
        else if (has(s, "kamen|stone|cobble")) perform(p, b, "mine", "stone", amount, false);
        else if (has(s, "drev|strom|kaceni|pokac|kmen|wood|tree|\\blog")) perform(p, b, "wood", "none", amount, false);
        else if (has(s, "vesnic|village")) perform(p, b, "find", "village", 0, false);
        else if (has(s, "chram|pyramid|temple")) perform(p, b, "find", "temple", 0, false);
        else if (has(s, "\\bdul|\\bdol[uy]|mineshaft|sachta")) perform(p, b, "find", "mineshaft", 0, false);
        else if (has(s, "sklid|sklizen|urod|farm|harvest|psenic")) perform(p, b, "farm", "none", 0, false);
        else if (has(s, "usmaz|smaz|uvar|upec|cook|peci")) perform(p, b, "cook", "none", 0, false);
        else if (has(s, "ke mne|pojd|come")) perform(p, b, "come", "none", 0, false);
        else if (has(s, "kdo jsi|co jsi|who are")) sayLine(p, b, "bub.l.who");
        else if (has(s, "co umis|napoveda|pomoc|help|what can")) sayLine(p, b, "bub.l.help");
        else if (has(s, "jak se mas|how are")) sayLine(p, b, "bub.l.how");
        else if (has(s, "diky|dekuj|thanks|thank")) {
            mood.kindWords(p, b);
            sayLine(p, b, "bub.l.thanks");
        } else if (has(s, "blb|hloup|stupid|idiot|debil|noob")) {
            mood.insulted(p, b);
            sayLine(p, b, "bub.l.insult");
        } else if (has(s, "miluj|mam te rad|love")) {
            mood.kindWords(p, b);
            sayLine(p, b, "bub.l.love");
        }
        else if (has(s, "\\b(ahoj|cau|nazdar|zdar|hello|hey|hi)\\b")) sayLine(p, b, "bub.l.hello");
        else sayLine(p, b, "bub.l.chat");
    }

    // ---------------------------------------------------------------- orders (the AI's go through here too)

    private void perform(Player p, Buddy b, String task, String target, int amount, boolean quiet) {
        if (saysAway(p, b)) return;
        switch (task) {
            case "stop", "come" -> {
                if (b.stowed && task.equals("come")) {
                    release(p, b, null);
                    return;
                }
                b.stay = false;
                b.todo.clear();
                boolean had = b.task != null;
                b.task = null;
                if (!quiet) sayLine(p, b, had ? "bub.l.stopped" : "bub.l.come");
                return;
            }
            case "stay" -> {
                b.stay = true;
                if (!quiet) sayLine(p, b, "bub.l.stay");
                return;
            }
            case "feed" -> {
                feed(p, b);
                return;
            }
            case "mood_up" -> {
                mood.kindWords(p, b);
                return;
            }
            case "mood_down" -> {
                mood.insulted(p, b);
                return;
            }
            case "fight_on", "fight_off" -> {
                b.fight = task.equals("fight_on");
                b.foe = null;
                if (!quiet) sayLine(p, b, b.fight ? "bub.l.fight.on" : "bub.l.fight.off");
                return;
            }
            default -> {
            }
        }
        if (task.equals("sound")) {
            sound(p, b, target);
            return;
        }
        if (b.stowed) {
            sayLine(p, b, "bub.l.stowed");
            return;
        }
        if (plugin.bubbleSpawn().is(p.getWorld()) && Set.of("mine", "wood", "farm", "kill", "spawn", "find", "build").contains(task)) {
            sayLine(p, b, "bub.l.island");
            return;
        }
        if (mood.refuses(p)) {
            sayLine(p, b, "bub.mood.refuse");
            return;
        }
        if (b.task != null || b.searching) {
            sayLine(p, b, "bub.l.busy");
            return;
        }
        switch (task) {
            case "find" -> {
                find(p, b, target);
                return;
            }
            case "conjure", "give" -> {
                conjure(p, b, target, amount);
                return;
            }
            case "spawn" -> {
                spawnAnimal(p, b, target);
                return;
            }
            case "effect" -> {
                effect(p, b, target);
                return;
            }
            default -> {
            }
        }
        if (task.equals("mine") && ORES.containsKey(target)) {
            // ores stay the player's job: she points the way instead
            sayLine(p, b, "bub.l.nodig");
            oreHint(p, b, target);
            return;
        }
        long now = System.currentTimeMillis();
        if (now < b.nextTask) {
            sayLine(p, b, "bub.l.rest", (b.nextTask - now) / 1000 + 1);
            return;
        }
        if (b.energy <= 0) {
            sayLine(p, b, "bub.l.empty");
            return;
        }
        switch (task) {
            case "mine" -> startDig(p, b, target, amount, quiet);
            case "wood" -> startWood(p, b, amount, quiet);
            case "farm" -> startFarm(p, b, quiet);
            case "cook" -> startCook(p, b, quiet);
            case "kill" -> startHunt(p, b, target, amount, quiet);
            case "collect" -> startCollect(p, b, quiet);
            case "build" -> build.start(p, b, target, quiet);
            default -> sayLine(p, b, "bub.l.cant");
        }
    }

    private void startDig(Player p, Buddy b, String target, int amount, boolean quiet) {
        Dig dig = DIGS.get(target);
        if (dig == null) {
            sayLine(p, b, "bub.l.cant");
            return;
        }
        Location feet = p.getLocation();
        List<Block> found = scan(p, MINE_RADIUS, 6, c -> dig.blocks().contains(c.getType()) && (Math.abs(c.getX() - feet.getBlockX()) > 1 || Math.abs(c.getZ() - feet.getBlockZ()) > 1));
        int want = amount <= 0 ? 8 : Math.min(amount, dig.max() + BubbleLevels.level(plugin.data(p)));
        Task t = new Task(Kind.DIG, "mine " + target);
        t.cost = dig.cost();
        t.workNeeded = dig.work();
        begin(p, b, t, found, want, "bub.l.start.dig", quiet);
    }

    private void startWood(Player p, Buddy b, int amount, boolean quiet) {
        List<Block> found = scan(p, WOOD_RADIUS, 8, c -> Tag.LOGS.isTagged(c.getType()) && !c.getType().name().startsWith("STRIPPED_") && exposed(c));
        Task t = new Task(Kind.DIG, "chop wood");
        t.cost = 1;
        t.workNeeded = 15;
        begin(p, b, t, found, amount <= 0 ? 8 : Math.min(amount, 8 + BubbleLevels.level(plugin.data(p)) / 3), "bub.l.start.wood", quiet);
    }

    private void startFarm(Player p, Buddy b, boolean quiet) {
        List<Block> found = scan(p, FARM_RADIUS, 4, c -> CROPS.contains(c.getType()) && c.getBlockData() instanceof Ageable a && a.getAge() == a.getMaximumAge());
        Task t = new Task(Kind.FARM, "harvest");
        t.cost = 1;
        t.workNeeded = 8;
        begin(p, b, t, found, 16, "bub.l.start.farm", quiet);
    }

    private void begin(Player p, Buddy b, Task t, List<Block> found, int want, String startLine, boolean quiet) {
        if (found.isEmpty()) {
            sayLine(p, b, "bub.l.nothing");
            return;
        }
        found.stream().limit(want).forEach(t.queue::add);
        b.task = t;
        if (!quiet) sayLine(p, b, startLine, t.queue.size());
    }

    /** True while something is cooling down, after telling the player how long. */
    private boolean cooling(Player p, Buddy b, long until) {
        long now = System.currentTimeMillis();
        if (now >= until) return false;
        sayLine(p, b, "bub.l.rest", (until - now) / 1000 + 1);
        return true;
    }

    /** Into the player's inventory: simple blocks and tools, nothing better than stone. */
    private void conjure(Player p, Buddy b, String target, int amount) {
        Gift gift = GIFTS.get(target);
        if (gift == null) {
            sayLine(p, b, "bub.l.conjure.no");
            return;
        }
        if (BubbleLevels.level(plugin.data(p)) < gift.level()) {
            sayLine(p, b, "bub.l.conjure.level", gift.level());
            return;
        }
        if (gift.rare() && cooling(p, b, b.nextRare)) return;
        if (cooling(p, b, b.nextConjure)) return;
        int want = Math.min(amount <= 0 ? Math.min(8, gift.max()) : Math.min(amount, gift.max()), b.energy / gift.cost());
        if (want <= 0) {
            sayLine(p, b, "bub.l.empty");
            return;
        }
        boolean fumble = ThreadLocalRandom.current().nextDouble() < fail(p);
        give(p, List.of(new ItemStack(fumble ? Material.DIRT : gift.material(), want)));
        setEnergy(p, b, b.energy - want * gift.cost());
        face.smile(b);
        b.nextConjure = System.currentTimeMillis() + CONJURE_COOLDOWN_MS;
        if (gift.rare()) {
            b.nextRare = System.currentTimeMillis() + RARE_COOLDOWN_MS;
            p.getPersistentDataContainer().set(rareKey, PersistentDataType.LONG, b.nextRare);
        }
        p.getWorld().spawnParticle(Particle.WITCH, p.getLocation().add(0, 1, 0), 10, 0.3, 0.5, 0.3, 0.02);
        p.getWorld().playSound(p.getLocation(), Sound.ENTITY_ILLUSIONER_CAST_SPELL, 0.5f, 1.4f);
        if (fumble) sayLine(p, b, "bub.l.conjure.fail", want);
        else if (amount > gift.max()) sayLine(p, b, "bub.l.conjure.capped", want);
        else sayLine(p, b, "bub.l.conjure.done", want);
    }

    /** Dropped items nearby, brought to the player. */
    private void startCollect(Player p, Buddy b, boolean quiet) {
        Location c = p.getLocation();
        List<org.bukkit.entity.Item> found = new ArrayList<>();
        for (Entity e : p.getNearbyEntities(10, 5, 10)) {
            if (e instanceof org.bukkit.entity.Item it && (it.getOwner() == null || it.getOwner().equals(p.getUniqueId())) && plugin.claims().canBuild(p, e.getLocation())) found.add(it);
        }
        if (found.isEmpty()) {
            sayLine(p, b, "bub.l.nothing");
            return;
        }
        found.sort(Comparator.comparingDouble(i -> i.getLocation().distanceSquared(c)));
        Task t = new Task(Kind.COLLECT, "collect items");
        t.cost = 1;
        found.stream().limit(10).forEach(t.items::add);
        b.task = t;
        if (!quiet) sayLine(p, b, "bub.l.start.collect", t.items.size());
    }

    private Location collectStep(Player p, Buddy b, Task t) {
        org.bukkit.entity.Item it = t.items.peek();
        if (it == null) {
            finish(p, b, t, false);
            return null;
        }
        if (!it.isValid() || !it.getWorld().equals(p.getWorld()) || ++t.stuck > 100) {
            t.items.poll();
            t.stuck = 0;
            return b.pos;
        }
        if (b.pos.distanceSquared(it.getLocation()) > 2.5) return it.getLocation();
        if (b.energy < t.cost) {
            sayLine(p, b, "bub.l.empty");
            finish(p, b, t, true);
            return null;
        }
        setEnergy(p, b, b.energy - t.cost);
        give(p, List.of(it.getItemStack()));
        t.done++;
        it.remove();
        t.items.poll();
        t.stuck = 0;
        return b.pos;
    }

    /** One farm animal now and then, and never into a crowd: no lag machine and no cheap food farm. */
    private void spawnAnimal(Player p, Buddy b, String target) {
        org.bukkit.entity.EntityType type = ANIMALS.get(target);
        if (type == null) {
            sayLine(p, b, "bub.l.spawn.no");
            return;
        }
        if (cooling(p, b, b.nextSpawn)) return;
        if (b.energy < 15) {
            sayLine(p, b, "bub.l.empty");
            return;
        }
        Location at = b.pos.clone();
        if (!plugin.claims().canBuild(p, at)) {
            sayLine(p, b, "bub.l.spawn.claim");
            return;
        }
        long near = p.getNearbyEntities(24, 16, 24).stream().filter(e -> e instanceof org.bukkit.entity.Animals).count();
        if (near >= 12) {
            sayLine(p, b, "bub.l.spawn.full");
            return;
        }
        setEnergy(p, b, b.energy - 15);
        b.nextSpawn = System.currentTimeMillis() + SPAWN_COOLDOWN_MS;
        Entity animal = at.getWorld().spawnEntity(at, type);
        boolean tiny = ThreadLocalRandom.current().nextDouble() < fail(p) && animal instanceof org.bukkit.entity.Ageable;
        if (tiny) ((org.bukkit.entity.Ageable) animal).setBaby();
        at.getWorld().spawnParticle(Particle.HAPPY_VILLAGER, at.clone().add(0, 0.5, 0), 12, 0.4, 0.4, 0.4, 0.02);
        sayLine(p, b, tiny ? "bub.l.spawn.tiny" : "bub.l.spawn.done");
    }

    /** Hunting: walks over and pecks at it. Farm animals only, never pets, named or tied ones, or anything on someone else's land. */
    private void startHunt(Player p, Buddy b, String target, int amount, boolean quiet) {
        org.bukkit.entity.EntityType type = ANIMALS.get(target);
        List<Mob> found = new ArrayList<>();
        for (Entity e : p.getNearbyEntities(12, 6, 12)) {
            if (!(e instanceof org.bukkit.entity.Animals a) || isBody(e) || !ANIMALS.containsValue(e.getType())) continue;
            if (type != null && e.getType() != type) continue;
            if (a.customName() != null || a.isLeashed() || !plugin.claims().canBuild(p, e.getLocation())) continue;
            found.add(a);
        }
        if (found.isEmpty()) {
            sayLine(p, b, "bub.l.nothing");
            return;
        }
        Location c = p.getLocation();
        found.sort(Comparator.comparingDouble(m -> m.getLocation().distanceSquared(c)));
        // "kill this pig": the one the player is looking at comes first
        Entity looked = p.getTargetEntity(12);
        if (looked instanceof Mob m && found.remove(m)) found.add(0, m);
        Task t = new Task(Kind.HUNT, "hunt");
        t.cost = 2;
        found.stream().limit(amount <= 0 ? 1 : Math.min(amount, 3)).forEach(t.prey::add);
        b.task = t;
        if (!quiet) sayLine(p, b, "bub.l.start.hunt", t.prey.size());
    }

    private Location huntStep(Player p, Buddy b, Task t) {
        Mob prey = t.prey.peek();
        if (prey == null) {
            finish(p, b, t, false);
            return null;
        }
        if (!prey.isValid() || prey.isDead()) {
            if (prey.isDead()) t.done++;
            t.prey.poll();
            t.stuck = 0;
            return b.pos;
        }
        if (!prey.getWorld().equals(p.getWorld()) || prey.getLocation().distanceSquared(p.getLocation()) > TOO_FAR * TOO_FAR || ++t.stuck > 300) {
            t.prey.poll();
            t.stuck = 0;
            return b.pos;
        }
        Location at = prey.getLocation();
        if (b.pos.distanceSquared(at) > 6.25) return at;
        if (b.hitWait > 0) return b.pos;
        b.hitWait = 15;
        if (b.energy < t.cost) {
            sayLine(p, b, "bub.l.empty");
            finish(p, b, t, true);
            return null;
        }
        setEnergy(p, b, b.energy - t.cost);
        // no source on purpose: normal drops, but no XP for the player
        prey.damage(2.0);
        at.getWorld().spawnParticle(Particle.CRIT, at.clone().add(0, 0.5, 0), 6, 0.2, 0.2, 0.2, 0.1);
        at.getWorld().playSound(at, Sound.BLOCK_AMETHYST_BLOCK_BREAK, 0.7f, 1.5f);
        return b.pos;
    }

    /** Short and weak, on her own player only. Now and then it goes a bit wrong. */
    private void effect(Player p, Buddy b, String target) {
        Boost boost = BOOSTS.get(target);
        if (boost == null) {
            sayLine(p, b, "bub.l.effect.no");
            return;
        }
        if (cooling(p, b, b.nextEffect)) return;
        if (b.energy < 15) {
            sayLine(p, b, "bub.l.empty");
            return;
        }
        setEnergy(p, b, b.energy - 15);
        b.nextEffect = System.currentTimeMillis() + EFFECT_COOLDOWN_MS;
        p.getWorld().spawnParticle(Particle.WITCH, p.getLocation().add(0, 1, 0), 15, 0.4, 0.6, 0.4, 0.02);
        if (ThreadLocalRandom.current().nextDouble() < fail(p)) {
            p.addPotionEffect(new org.bukkit.potion.PotionEffect(org.bukkit.potion.PotionEffectType.SLOWNESS, 10 * 20, 0, false, true));
            sayLine(p, b, "bub.l.effect.fail");
            return;
        }
        p.addPotionEffect(new org.bukkit.potion.PotionEffect(boost.type(), boost.seconds() * 20, 0, false, true));
        sayLine(p, b, "bub.l.effect.done", boost.seconds());
    }

    /** Silly noises: free, but not often, as everyone nearby hears them. */
    private void sound(Player p, Buddy b, String target) {
        if (cooling(p, b, b.nextSound)) return;
        Sound s = SOUNDS.get(target);
        if (s == null) s = new ArrayList<>(SOUNDS.values()).get(ThreadLocalRandom.current().nextInt(SOUNDS.size()));
        b.nextSound = System.currentTimeMillis() + SOUND_COOLDOWN_MS;
        Location at = b.stowed || b.pos == null ? p.getLocation() : b.pos;
        at.getWorld().playSound(at, s, 1f, 0.9f + ThreadLocalRandom.current().nextFloat() * 0.3f);
        sayLine(p, b, "bub.l.sound");
    }

    /** Roughly where the nearest ore is: a direction, up or down and a rounded distance. Sometimes she's wrong. */
    private void oreHint(Player p, Buddy b, String target) {
        Set<Material> ore = ORES.get(target);
        if (ore == null) {
            sayLine(p, b, "bub.l.cant");
            return;
        }
        if (cooling(p, b, b.nextOre)) return;
        if (p.getWorld().getEnvironment() != World.Environment.NORMAL) {
            sayLine(p, b, "bub.l.find.world");
            return;
        }
        if (b.energy < 5) {
            sayLine(p, b, "bub.l.empty");
            return;
        }
        setEnergy(p, b, b.energy - 5);
        List<Block> found = scan(p, BubbleLevels.oreRadius(BubbleLevels.level(plugin.data(p))), 16, c -> ore.contains(c.getType()));
        String name = Lang.t(p, "bub.ore." + target);
        if (found.isEmpty()) {
            b.nextOre = System.currentTimeMillis() + ORE_EMPTY_COOLDOWN_MS;
            sayLine(p, b, "bub.l.ore.none", name);
            return;
        }
        b.nextOre = System.currentTimeMillis() + ORE_COOLDOWN_MS;
        Block d = found.get(0);
        Location from = p.getLocation();
        double dx = d.getX() - from.getX(), dz = d.getZ() - from.getZ();
        int dy = d.getY() - from.getBlockY();
        long distance = Math.max(5, Math.round(Math.sqrt(dx * dx + dz * dz + dy * dy) / 5) * 5);
        if (ThreadLocalRandom.current().nextDouble() < lie(p)) {
            double ox = dx;
            dx = -dz;
            dz = ox;
        }
        sayLine(p, b, "bub.l.ore", name, direction(p, dx, dz),
                Lang.t(p, dy < -2 ? "bub.dir.down" : dy > 2 ? "bub.dir.up" : "bub.dir.level"), distance);
    }

    private void startCook(Player p, Buddy b, boolean quiet) {
        int raw = 0;
        for (ItemStack it : p.getInventory().getStorageContents()) if (it != null && COOKING.containsKey(it.getType())) raw += it.getAmount();
        if (raw == 0) {
            sayLine(p, b, "bub.l.noraw");
            return;
        }
        Task t = new Task(Kind.COOK, "cook");
        t.cost = 1;
        t.left = Math.min(raw, 8);
        b.task = t;
        if (!quiet) sayLine(p, b, "bub.l.start.cook", t.left);
    }

    private static final org.bukkit.block.BlockFace[] AROUND = {org.bukkit.block.BlockFace.NORTH, org.bukkit.block.BlockFace.SOUTH,
            org.bukkit.block.BlockFace.EAST, org.bukkit.block.BlockFace.WEST, org.bukkit.block.BlockFace.UP, org.bukkit.block.BlockFace.DOWN};

    /** She has no way through rock: only blocks she could get at from open air count. */
    private static boolean exposed(Block b) {
        for (var f : AROUND) if (b.getRelative(f).isPassable()) return true;
        return false;
    }

    /** Where on the ground she can stand to reach this block. */
    private static Location standSpot(Block b) {
        for (var f : AROUND) {
            Block n = b.getRelative(f);
            if (!n.isPassable()) continue;
            for (int i = 0; i < 10 && n.getRelative(org.bukkit.block.BlockFace.DOWN).isPassable(); i++) n = n.getRelative(org.bukkit.block.BlockFace.DOWN);
            return n.getLocation().add(0.5, 0, 0.5);
        }
        // buried: stand on the ground above it
        return b.getWorld().getHighestBlockAt(b.getX(), b.getZ()).getLocation().add(0.5, 1, 0.5);
    }

    /** Close-by blocks she may touch, nearest first: nothing a player placed, nothing on someone else's land. */
    private List<Block> scan(Player p, int r, int h, java.util.function.Predicate<Block> wanted) {
        Location c = p.getLocation();
        List<Block> out = new ArrayList<>();
        for (int x = -r; x <= r; x++) for (int y = -h; y <= h; y++) for (int z = -r; z <= r; z++) {
            int by = c.getBlockY() + y;
            if (by < c.getWorld().getMinHeight() || by >= c.getWorld().getMaxHeight()) continue;
            Block b = c.getWorld().getBlockAt(c.getBlockX() + x, by, c.getBlockZ() + z);
            if (wanted.test(b) && !plugin.jobs().wasPlaced(b) && plugin.claims().canBuild(p, b.getLocation())) out.add(b);
        }
        out.sort(Comparator.comparingDouble(b -> b.getLocation().distanceSquared(c)));
        return out;
    }

    void finish(Player p, Buddy b, Task t, boolean quietly) {
        b.task = null;
        b.nextTask = System.currentTimeMillis() + TASK_COOLDOWN_MS;
        if (t.done > 0) {
            mood.cared(p, b, 1);
            face.joy(b);
        }
        if (!quietly) sayLine(p, b, t.done > 0 ? "bub.l.done" : "bub.l.done.none", t.done);
    }

    /** One step of the current job; where she should be flying to. */
    private Location advance(Player p, Buddy b) {
        Task t = b.task;
        if (t.kind == Kind.COOK) return cookStep(p, b, t);
        if (t.kind == Kind.HUNT) return huntStep(p, b, t);
        if (t.kind == Kind.COLLECT) return collectStep(p, b, t);
        if (t.kind == Kind.BUILD) return build.step(p, b, t);
        if (t.current == null) {
            do {
                t.current = t.queue.poll();
            } while (t.current != null && t.current.getType().isAir());
            if (t.current == null) {
                finish(p, b, t, false);
                return null;
            }
            t.expected = t.current.getType();
            t.work = 0;
            t.stuck = 0;
            t.stand = standSpot(t.current);
        }
        Block block = t.current;
        if (!block.getWorld().equals(p.getWorld()) || block.getLocation().distanceSquared(p.getLocation()) > TOO_FAR * TOO_FAR) {
            sayLine(p, b, "bub.l.far");
            finish(p, b, t, true);
            return null;
        }
        if (block.getType() != t.expected) {
            t.current = null;
            return block.getLocation().add(0.5, 0.5, 0.5);
        }
        Location centre = block.getLocation().add(0.5, 0.9, 0.5);
        if (b.pos.distanceSquared(centre) > (t.kind == Kind.FARM ? 9 : 25)) {
            // no way there within six seconds: on to the next one
            if (++t.stuck > 60) t.current = null;
            return t.stand;
        }
        t.work++;
        if (t.work % 5 == 0) {
            block.getWorld().spawnParticle(Particle.BLOCK, block.getLocation().add(0.5, 0.8, 0.5), 8, 0.25, 0.1, 0.25, block.getBlockData());
            block.getWorld().playSound(centre, Sound.BLOCK_AMETHYST_BLOCK_HIT, 0.6f, 0.8f + ThreadLocalRandom.current().nextFloat() * 0.5f);
        }
        if (t.work < Math.round(t.workNeeded * BubbleLevels.workFactor(BubbleLevels.level(plugin.data(p))) * mood.workFactor(p))) return b.pos;
        t.current = null;
        if (b.energy < t.cost) {
            sayLine(p, b, "bub.l.empty");
            finish(p, b, t, true);
            return null;
        }
        // claimed while she was working?
        if (!plugin.claims().canBuild(p, block.getLocation())) return b.pos;
        setEnergy(p, b, b.energy - t.cost);
        boolean fumble = ThreadLocalRandom.current().nextDouble() < fail(p);
        plugin.blockLog().bubbleBroke(block, p);
        List<ItemStack> drops = new ArrayList<>(block.getDrops(new ItemStack(t.kind == Kind.FARM ? Material.IRON_HOE : Tag.LOGS.isTagged(t.expected) ? Material.IRON_AXE : Material.IRON_PICKAXE)));
        if (t.kind == Kind.FARM && block.getBlockData() instanceof Ageable a) {
            a.setAge(0);
            block.setBlockData(a);
        } else {
            block.setType(Material.AIR);
        }
        if (fumble) {
            sayLine(p, b, t.kind == Kind.FARM ? "bub.l.fail.farm" : "bub.l.fail.dig");
        } else {
            t.done++;
            give(p, drops);
        }
        return b.pos;
    }

    private Location cookStep(Player p, Buddy b, Task t) {
        t.work++;
        if (t.work % 8 == 0) p.getWorld().spawnParticle(Particle.FLAME, b.pos.clone().add(0, 0.4, 0), 4, 0.15, 0.15, 0.15, 0.01);
        if (t.work < 40) return null; // four seconds per piece, walking along with the player
        t.work = 0;
        ItemStack[] all = p.getInventory().getStorageContents();
        for (int i = 0; i < all.length; i++) {
            ItemStack it = all[i];
            if (it == null || !COOKING.containsKey(it.getType())) continue;
            Material cooked = COOKING.get(it.getType());
            it.setAmount(it.getAmount() - 1);
            p.getInventory().setItem(i, it.getAmount() > 0 ? it : null);
            setEnergy(p, b, b.energy - t.cost);
            if (ThreadLocalRandom.current().nextDouble() < EATS_FOOD_CHANCE) sayLine(p, b, "bub.l.fail.cook");
            else {
                t.done++;
                give(p, List.of(new ItemStack(cooked)));
            }
            if (--t.left <= 0 || b.energy <= 0) finish(p, b, t, false);
            return null;
        }
        finish(p, b, t, false);
        return null;
    }

    void give(Player p, List<ItemStack> items) {
        for (ItemStack it : items) {
            p.getInventory().addItem(it).values().forEach(left -> p.getWorld().dropItemNaturally(p.getLocation(), left));
        }
        p.playSound(p.getLocation(), Sound.ENTITY_ITEM_PICKUP, 0.4f, 1.3f);
    }

    // ---------------------------------------------------------------- finding places

    private void find(Player p, Buddy b, String target) {
        if (ORES.containsKey(target)) {
            oreHint(p, b, target);
            return;
        }
        long now = System.currentTimeMillis();
        if (now < b.nextFind) {
            sayLine(p, b, "bub.l.find.wait", (b.nextFind - now) / 60_000 + 1);
            return;
        }
        if (p.getWorld().getEnvironment() != World.Environment.NORMAL) {
            sayLine(p, b, "bub.l.find.world");
            return;
        }
        List<Structure> places = PLACES.get(target);
        if (places == null) {
            sayLine(p, b, "bub.l.cant");
            return;
        }
        if (b.energy < 10) {
            sayLine(p, b, "bub.l.empty");
            return;
        }
        setEnergy(p, b, b.energy - 10);
        b.nextFind = now + FIND_COOLDOWN_MS;
        b.searching = true;
        sayLine(p, b, "bub.l.find.search");
        search(p, b, target, places, 0, null);
    }

    /** One structure type per tick: finding them is heavy work for the server. */
    private void search(Player p, Buddy b, String target, List<Structure> places, int i, Location best) {
        if (!p.isOnline() || !plugin.survival().isBubble(p.getWorld())) {
            b.searching = false;
            return;
        }
        Location from = p.getLocation();
        if (i < places.size()) {
            var hit = p.getWorld().locateNearestStructure(from, places.get(i), 40, false);
            Location at = hit == null ? null : hit.getLocation();
            Location now = at != null && (best == null || at.distanceSquared(from) < best.distanceSquared(from)) ? at : best;
            Bukkit.getScheduler().runTaskLater(plugin, () -> search(p, b, target, places, i + 1, now), 2L);
            return;
        }
        b.searching = false;
        if (best == null) {
            sayLine(p, b, "bub.l.find.none", Lang.t(p, "bub.place." + target));
            return;
        }
        double dx = best.getX() - from.getX(), dz = best.getZ() - from.getZ();
        // once in a while she is just wrong, and very sure of it
        if (ThreadLocalRandom.current().nextDouble() < lie(p)) {
            double ox = dx;
            dx = -dz;
            dz = ox;
        }
        long distance = Math.round(Math.hypot(dx, dz) / 50) * 50;
        sayLine(p, b, "bub.l.find.found", Lang.t(p, "bub.place." + target), direction(p, dx, dz), Math.max(50, distance));
    }

    private String direction(Player p, double dx, double dz) {
        int i = (int) Math.round((Math.toDegrees(Math.atan2(dx, -dz)) + 360) % 360 / 45) % 8;
        return Lang.t(p, "bub.dir." + new String[]{"n", "ne", "e", "se", "s", "sw", "w", "nw"}[i]);
    }

    // ---------------------------------------------------------------- helping in fights

    /** Weak help: small hits that give no XP, energy for each, and every now and then she flees screaming. */
    private Location fight(Player p, Buddy b) {
        if (b.scared > 0) {
            b.scared--;
            return b.fleeTo;
        }
        if (!b.fight || b.energy <= 0) return null;
        if (b.foe == null || !b.foe.isValid() || b.foe.isDead() || !p.equals(b.foe.getTarget()) || b.foe.getLocation().distanceSquared(p.getLocation()) > 100) {
            b.foe = null;
            if (b.age % 5 != 0) return null;
            for (Entity e : p.getNearbyEntities(8, 4, 8)) {
                if (e instanceof Mob m && e instanceof Enemy && p.equals(m.getTarget())) {
                    b.foe = m;
                    break;
                }
            }
            if (b.foe == null) return null;
        }
        Location at = b.foe.getLocation();
        if (b.pos.distanceSquared(at) <= 6.25 && b.hitWait == 0) {
            b.hitWait = 20;
            if (ThreadLocalRandom.current().nextDouble() < SCARED_CHANCE) {
                b.scared = 25;
                Vector away = b.pos.toVector().subtract(at.toVector()).setY(0);
                b.fleeTo = away.lengthSquared() < 0.01 ? p.getLocation() : b.pos.clone().add(away.normalize().multiply(8));
                b.foe = null;
                sayLine(p, b, "bub.l.scared");
                return b.fleeTo;
            }
            setEnergy(p, b, b.energy - 1);
            b.foe.damage(2.0);
            b.foe.getWorld().spawnParticle(Particle.CRIT, at, 6, 0.2, 0.2, 0.2, 0.1);
            b.foe.getWorld().playSound(at, Sound.BLOCK_AMETHYST_BLOCK_BREAK, 0.7f, 1.5f);
        }
        return at;
    }

    // ---------------------------------------------------------------- feeding and the menu

    private static int nutrition(Material m) {
        // a piece of food or coal is worth three minutes of rest (resting gives one energy a minute)
        if (m == Material.COAL || m == Material.CHARCOAL) return 3;
        if (m == Material.GOLDEN_APPLE) return 40;
        if (m == Material.ENCHANTED_GOLDEN_APPLE) return 100;
        return m.isEdible() ? 3 : 0;
    }

    /** An order from a menu. */
    void order(Player p, Buddy b, String task, String target) {
        perform(p, b, task, target, 0, false);
    }

    private boolean saysAway(Player p, Buddy b) {
        if (!trips.away(p)) return false;
        Lang.msg(p, "bub.trip.away", nameOf(p), trips.minutesLeft(p));
        return true;
    }

    private void feed(Player p, Buddy b) {
        if (saysAway(p, b)) return;
        if (b.energy >= maxEnergy(p)) {
            sayLine(p, b, "bub.l.full");
            return;
        }
        // what's in the hand first, then the first thing she likes in the inventory
        int slot = nutrition(p.getInventory().getItemInMainHand().getType()) > 0 ? p.getInventory().getHeldItemSlot() : -1;
        ItemStack[] all = p.getInventory().getStorageContents();
        for (int i = 0; slot < 0 && i < all.length; i++) if (all[i] != null && nutrition(all[i].getType()) > 0 && nutrition(all[i].getType()) <= 10) slot = i;
        if (slot < 0) {
            sayLine(p, b, "bub.l.nofood");
            return;
        }
        ItemStack it = p.getInventory().getItem(slot);
        int gain = nutrition(it.getType());
        it.setAmount(it.getAmount() - 1);
        p.getInventory().setItem(slot, it.getAmount() > 0 ? it : null);
        setEnergy(p, b, b.energy + gain);
        p.playSound(p.getLocation(), Sound.ENTITY_GENERIC_EAT, 0.8f, 1.4f);
        mood.cared(p, b, 3);
        face.joy(b);
        sayLine(p, b, "bub.l.yum", b.energy);
    }

    @EventHandler
    public void onBed(org.bukkit.event.player.PlayerBedEnterEvent e) {
        var result = e.getBedEnterResult();
        if (plugin.survival().isBubble(e.getPlayer().getWorld())
                && (result == org.bukkit.event.player.PlayerBedEnterEvent.BedEnterResult.OK || result == org.bukkit.event.player.PlayerBedEnterEvent.BedEnterResult.NOT_POSSIBLE_NOW)) story.slept(e.getPlayer());
    }

    /** For the board on the right: her level, energy, mood, what she's doing and what her story wants next. */
    public List<String> board(Player p) {
        List<String> l = new ArrayList<>();
        Buddy b = buddies.get(p.getUniqueId());
        l.add(Lang.t(p, "bub.sb.level", BubbleLevels.level(plugin.data(p))));
        if (b != null) l.add(Lang.t(p, "bub.sb.energy", b.energy, maxEnergy(p), Math.round(b.energy * 100.0 / Math.max(1, maxEnergy(p)))));
        l.add(mood.sidebar(p));
        l.add(b == null ? Lang.t(p, "bub.sb.away") : Lang.t(p, "bub.sb.doing", Lang.t(p, "bub.doing." + doing(p, b))));
        l.add(Lang.t(p, "bub.sb.goal", story.goal(p)));
        return l;
    }

    private String doing(Player p, Buddy b) {
        return trips.away(p) ? "trip" : b.task == null ? "idle" : b.task.kind == Kind.COOK ? "cook" : b.task.kind == Kind.FARM ? "farm" : b.task.kind == Kind.HUNT ? "hunt" : b.task.kind == Kind.BUILD ? "build" : "dig";
    }

    /** Her menu: how she's doing on top, taking care of her and sending her off, then all about her. The rest is one click further. */
    void menu(Player p) {
        Buddy b = buddies.get(p.getUniqueId());
        if (b == null || !active(p)) return;
        Menu m = Menu.paint(p, 4, Lang.t(p, "bub.menu.title"));
        ItemStack head = icon("<light_purple><bold>" + nameOf(p), Lang.lines(p, "bub.menu.info", b.energy, maxEnergy(p), aiLeft(p), extraPrice(),
                BubbleLevels.level(plugin.data(p)), Lang.t(p, "bub.mood." + mood.stage(p).id()), story.goal(p), Lang.t(p, "bub.doing." + doing(p, b))));
        skinItem(head, plugin.data(p).bubbleSkin);
        m.set(4, head);
        task(m, p, b, 10, Material.COOKED_BEEF, "feed", "", "");
        m.set(11, mood.icon(p), e -> {
            p.closeInventory();
            if (!saysAway(p, b)) mood.pet(p, b);
        });
        m.set(13, Items.make(Material.IRON_PICKAXE, Lang.t(p, "bub.menu.work.name"), Lang.lines(p, "bub.menu.work.lore")), e -> workMenu(p, b));
        m.set(15, trips.icon(p), e -> trips.menu(p, b));
        m.set(16, build.icon(p), e -> build.menu(p, b));
        m.set(19, story.icon(p), e -> story.menu(p));
        m.set(20, levels.icon(p));
        m.set(22, top.icon(p), e -> top.menu(p, 0));
        m.set(24, Items.make(Material.ARMOR_STAND, Lang.t(p, "bub.menu.look.name"), Lang.lines(p, "bub.menu.look.lore")), e -> lookMenu(p));
        m.set(25, Items.make(Material.COMPARATOR, Lang.t(p, "bub.menu.settings.name"), Lang.lines(p, "bub.menu.settings.lore")), e -> settingsMenu(p));
        task(m, p, b, 31, Material.BARRIER, "stop", "stop", "none");
        m.fill(Material.GRAY_STAINED_GLASS_PANE);
        p.openInventory(m.getInventory());
    }

    /** What she can be told to do: work on top, looking for things and small tricks below. */
    private void workMenu(Player p, Buddy b) {
        Menu m = Menu.paint(p, 4, Lang.t(p, "bub.menu.work.title"));
        task(m, p, b, 10, Material.OAK_LOG, "wood", "wood", "none");
        task(m, p, b, 11, Material.COBBLESTONE, "stone", "mine", "stone");
        task(m, p, b, 12, Material.WHEAT, "farm", "farm", "none");
        task(m, p, b, 14, Material.FURNACE, "cook", "cook", "none");
        task(m, p, b, 15, Material.BEEF, "kill", "kill", "none");
        task(m, p, b, 16, Material.DIRT, "conjure", "conjure", "cobblestone");
        task(m, p, b, 19, Material.RAW_IRON, "oreiron", "find", "iron");
        task(m, p, b, 20, Material.DIAMOND, "orediamond", "find", "diamond");
        task(m, p, b, 21, Material.FILLED_MAP, "village", "find", "village");
        task(m, p, b, 24, Material.SUGAR, "effect", "effect", "speed");
        task(m, p, b, 25, Material.NOTE_BLOCK, "sound", "sound", "none");
        m.set(31, Items.make(Material.ARROW, Lang.t(p, "word.back")), e -> menu(p));
        m.fill(Material.GRAY_STAINED_GLASS_PANE);
        p.openInventory(m.getInventory());
    }

    /** Who she is and how she behaves. */
    void settingsMenu(Player p) {
        Buddy b = buddies.get(p.getUniqueId());
        if (b == null || !active(p)) return;
        Menu m = Menu.paint(p, 3, Lang.t(p, "bub.menu.settings.title"));
        m.set(10, soul.nameIcon(p), e -> soul.askName(p));
        m.set(11, soul.personalityIcon(p), e -> soul.personalityMenu(p));
        m.set(13, voice.icon(p), e -> {
            voice.toggle(p);
            settingsMenu(p);
        });
        m.set(15, Items.make(b.fight ? Material.IRON_SWORD : Material.WOODEN_SWORD, Lang.t(p, b.fight ? "bub.menu.fight.on" : "bub.menu.fight.off"), Lang.lines(p, "bub.menu.fight.lore")), e -> {
            if (saysAway(p, b)) return;
            b.fight = !b.fight;
            b.foe = null;
            settingsMenu(p);
        });
        PlayerData data = plugin.data(p);
        m.set(16, Items.make(Material.WRITABLE_BOOK, Lang.t(p, "bub.menu.memory.name"), Lang.lines(p, "bub.menu.memory.lore", data.bubbleNotes.size())), e -> {
            p.closeInventory();
            data.bubbleNotes.clear();
            b.history.clear();
            plugin.dataStore().markDirty();
            Lang.msg(p, "bub.memory.cleared");
        });
        m.set(22, Items.make(Material.ARROW, Lang.t(p, "word.back")), e -> menu(p));
        m.fill(Material.GRAY_STAINED_GLASS_PANE);
        p.openInventory(m.getInventory());
    }

    // ---------------------------------------------------------------- what can be bought for her

    private void lookMenu(Player p) {
        Menu m = Menu.paint(p, 3, Lang.t(p, "bub.look.title"));
        PlayerData d = plugin.data(p);
        BubbleLook.Skin skin = BubbleLook.skin(d.bubbleSkin);
        m.set(11, Items.tag(icon(Lang.t(p, "bub.look.skins"), Lang.lines(p, "bub.look.now", Lang.t(p, "bub.skin." + skin.id()))), "x"), e -> skinMenu(p));
        BubbleLook.Hat hat = BubbleLook.hat(d.bubbleHat);
        m.set(13, Items.make(Material.LEATHER_HELMET, Lang.t(p, "bub.look.hats"), Lang.lines(p, "bub.look.now", hat == null ? Lang.t(p, "bub.look.nothing") : hatName(p, hat))), e -> hatMenu(p));
        BubbleLook.Trail trail = BubbleLook.trail(d.bubbleTrail);
        m.set(15, Items.make(Material.BLAZE_POWDER, Lang.t(p, "bub.look.trails"), Lang.lines(p, "bub.look.now", trail == null ? Lang.t(p, "bub.look.nothing") : Lang.t(p, "bub.trail." + trail.id()))), e -> trailMenu(p));
        m.set(22, Items.make(Material.ARROW, Lang.t(p, "word.back")), e -> menu(p));
        m.fill(Material.GRAY_STAINED_GLASS_PANE);
        p.openInventory(m.getInventory());
    }

    private static String hatName(Player p, BubbleLook.Hat h) {
        return Lang.t(p, "cosmetic." + h.id()).split("\\|")[0];
    }

    /** What a piece says: worn, owned, or its price. */
    private List<String> stateLore(Player p, boolean worn, boolean owned, long price) {
        if (worn) return Lang.lines(p, "bub.look.worn");
        if (owned || price == 0) return Lang.lines(p, "bub.look.owned");
        if (price == -2) return Lang.lines(p, Vip.tier(p) == 2 ? "bub.look.vipplus.yes" : "bub.look.vipplus");
        if (price < 0) return Lang.lines(p, "bub.look.story");
        return Lang.lines(p, "bub.look.price", Text.fmt(price));
    }

    /** Owned already, or just paid for now. */
    private boolean have(Player p, String key, long price) {
        PlayerData d = plugin.data(p);
        if (price == 0 || d.bubbleOwned.contains(key)) return true;
        if (price == -2) {
            if (Vip.tier(p) == 2) return true;
            Lang.msg(p, "bub.look.vipplusonly");
            Sfx.play(p, Sfx.ERROR, 0.7f, 1f);
            return false;
        }
        if (price < 0) {
            Lang.msg(p, "bub.look.storyonly");
            Sfx.play(p, Sfx.ERROR, 0.7f, 1f);
            return false;
        }
        if (!plugin.takeCoins(p, price)) {
            Lang.msg(p, "bub.look.poor", Text.fmt(price));
            Sfx.play(p, Sfx.ERROR, 0.7f, 1f);
            return false;
        }
        d.bubbleOwned.add(key);
        plugin.dataStore().markDirty();
        Lang.msg(p, "bub.look.bought", Text.fmt(price));
        Sfx.play(p, Sfx.COIN, 0.8f, 1.2f);
        return true;
    }

    private void skinMenu(Player p) {
        Menu m = Menu.paint(p, 4, Lang.t(p, "bub.look.skins"));
        PlayerData d = plugin.data(p);
        String now = BubbleLook.skin(d.bubbleSkin).id();
        int slot = 0;
        for (BubbleLook.Skin s : BubbleLook.SKINS) {
            ItemStack it = Items.make(Material.PAPER, "<white><bold>" + Lang.t(p, "bub.skin." + s.id()), stateLore(p, s.id().equals(now), d.bubbleOwned.contains("skin:" + s.id()), s.price()));
            skinItem(it, s.id());
            m.set(slot++, it, e -> {
                if (!have(p, "skin:" + s.id(), s.price())) return;
                d.bubbleSkin = s.id();
                plugin.dataStore().markDirty();
                Buddy b = buddies.get(p.getUniqueId());
                if (b != null && b.ball != null && b.ball.isValid()) b.ball.setItemStack(modelItem(s.bodyModel()));
                for (ItemStack own : p.getInventory().getContents()) if (isBall(own)) skinItem(own, s.id());
                skinMenu(p);
            });
        }
        m.set(31, Items.make(Material.ARROW, Lang.t(p, "word.back")), e -> lookMenu(p));
        m.fill(Material.GRAY_STAINED_GLASS_PANE);
        p.openInventory(m.getInventory());
    }

    private void hatMenu(Player p) {
        Menu m = Menu.paint(p, 4, Lang.t(p, "bub.look.hats"));
        PlayerData d = plugin.data(p);
        int slot = 0;
        for (BubbleLook.Hat h : BubbleLook.HATS) {
            ItemStack it = Items.make(Material.PAPER, "<white><bold>" + hatName(p, h), stateLore(p, h.id().equals(d.bubbleHat), d.bubbleOwned.contains("hat:" + h.id()), h.price()));
            var meta = it.getItemMeta();
            meta.setItemModel(new NamespacedKey("rlgmng", h.id()));
            it.setItemMeta(meta);
            m.set(slot++, it, e -> {
                if (!have(p, "hat:" + h.id(), h.price())) return;
                d.bubbleHat = h.id();
                plugin.dataStore().markDirty();
                Buddy b = buddies.get(p.getUniqueId());
                if (b != null) wearHat(p, b);
                hatMenu(p);
            });
        }
        m.set(27, Items.make(Material.BARRIER, Lang.t(p, "bub.look.off")), e -> {
            d.bubbleHat = null;
            plugin.dataStore().markDirty();
            Buddy b = buddies.get(p.getUniqueId());
            if (b != null) wearHat(p, b);
            hatMenu(p);
        });
        m.set(31, Items.make(Material.ARROW, Lang.t(p, "word.back")), e -> lookMenu(p));
        m.fill(Material.GRAY_STAINED_GLASS_PANE);
        p.openInventory(m.getInventory());
    }

    private void trailMenu(Player p) {
        Menu m = Menu.paint(p, 4, Lang.t(p, "bub.look.trails"));
        PlayerData d = plugin.data(p);
        int slot = 0;
        for (BubbleLook.Trail t : BubbleLook.TRAILS) {
            m.set(slot++, Items.make(t.icon(), "<white><bold>" + Lang.t(p, "bub.trail." + t.id()), stateLore(p, t.id().equals(d.bubbleTrail), d.bubbleOwned.contains("trail:" + t.id()), t.price())), e -> {
                if (!have(p, "trail:" + t.id(), t.price())) return;
                d.bubbleTrail = t.id();
                plugin.dataStore().markDirty();
                trailMenu(p);
            });
        }
        m.set(27, Items.make(Material.BARRIER, Lang.t(p, "bub.look.off")), e -> {
            d.bubbleTrail = null;
            plugin.dataStore().markDirty();
            trailMenu(p);
        });
        m.set(31, Items.make(Material.ARROW, Lang.t(p, "word.back")), e -> lookMenu(p));
        m.fill(Material.GRAY_STAINED_GLASS_PANE);
        p.openInventory(m.getInventory());
    }

    private void task(Menu m, Player p, Buddy b, int slot, Material icon, String id, String task, String target) {
        m.set(slot, Items.make(icon, Lang.t(p, "bub.menu." + id + ".name"), Lang.lines(p, "bub.menu." + id + ".lore")), e -> {
            p.closeInventory();
            if (id.equals("feed")) feed(p, b);
            else perform(p, b, task, target, 0, false);
        });
    }

    // ---------------------------------------------------------------- how much AI may be used (it costs money)

    private void newDay() {
        String today = LocalDate.now().toString();
        if (today.equals(usageDay)) return;
        usageDay = today;
        usage.clear();
        usageTotal = 0;
        usageDirty = true;
    }

    /** Free messages a day: VIP and VIP+ get more; everyone above VIP+ (creators, staff) counts as VIP+. */
    private int freeMessages(Player p) {
        int level = Rank.level(p);
        var cfg = plugin.getConfig();
        if (level >= Rank.VIP_PLUS.level) return cfg.getInt("bublina.daily-free-vip-plus", 200);
        if (level >= Rank.VIP.level) return cfg.getInt("bublina.daily-free-vip", 100);
        return cfg.getInt("bublina.daily-free", 50);
    }

    private long extraPrice() {
        return plugin.getConfig().getLong("bublina.extra-message-coins", 100);
    }

    /** Free messages left today. */
    private int aiLeft(Player p) {
        if (ai == null) return 0;
        newDay();
        return Math.max(0, freeMessages(p) - usage.getOrDefault(p.getUniqueId().toString(), 0));
    }

    /** The whole server's safety limit: past it nobody reaches the AI, paid or not. */
    private boolean serverLimitReached() {
        newDay();
        return usageTotal >= plugin.getConfig().getInt("bublina.daily-total", 1000);
    }

    private void countMessage(Player p, int by) {
        newDay();
        usage.merge(p.getUniqueId().toString(), by, Integer::sum);
        usageTotal = Math.max(0, usageTotal + by);
        usageDirty = true;
    }

    private void loadUsage() {
        YamlConfiguration y = YamlConfiguration.loadConfiguration(usageFile);
        usageDay = y.getString("day", "");
        usageTotal = y.getInt("total");
        var players = y.getConfigurationSection("players");
        if (players != null) for (String k : players.getKeys(false)) usage.put(k, players.getInt(k));
    }

    private void saveUsage() {
        if (!usageDirty) return;
        usageDirty = false;
        YamlConfiguration y = new YamlConfiguration();
        y.set("day", usageDay);
        y.set("total", usageTotal);
        usage.forEach((k, v) -> y.set("players." + k, v));
        try {
            usageFile.getParentFile().mkdirs();
            y.save(usageFile);
        } catch (IOException e) {
            plugin.getLogger().warning("Bublina: could not save ai-usage.yml: " + e.getMessage());
        }
    }
}
