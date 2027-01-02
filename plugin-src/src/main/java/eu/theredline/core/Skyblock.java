package eu.theredline.core;

import org.bukkit.Bukkit;
import org.bukkit.Difficulty;
import org.bukkit.GameMode;
import org.bukkit.GameRules;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.TreeType;
import org.bukkit.World;
import org.bukkit.WorldCreator;
import org.bukkit.attribute.Attribute;
import org.bukkit.block.Block;
import org.bukkit.block.Chest;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.player.PlayerBucketEmptyEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.potion.PotionEffect;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Skyblock (world "skyblock"): every player gets their own little island in the void with a tree
 * and a starter chest. /is opens the island menu. Islands are 500 blocks apart and protected:
 * only members can build. The inventory is separate from the lobby and survival.
 */
public final class Skyblock implements Listener {
    public static final String WORLD = "skyblock";
    private static final int SPACING = 500, Y = 100, PROTECT = 120;

    private static final class Island {
        int id;
        UUID owner;
        String ownerName;
        final Set<UUID> members = new LinkedHashSet<>();
        Location home;
        /** Island level (points / 100), the best level ever reached and when it was last counted. */
        int level, best;
        long counted;
        /** Upgrades: ore generator level (0-5) and extra member slots (0-2). */
        int gen, slots;

        int cx() { return (id % 64) * SPACING; }
        int cz() { return (id / 64) * SPACING; }
        boolean member(UUID u) { return owner.equals(u) || members.contains(u); }
    }

    /** Islands with a member online: island owner's name -> one online member (the owner first). */
    public java.util.Map<String, Player> onlineIslands() {
        java.util.Map<String, Player> out = new java.util.TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        for (Island is : islands.values()) {
            Player who = Bukkit.getPlayer(is.owner);
            if (who == null || !isSkyblock(who.getWorld())) {
                who = null;
                for (UUID m : is.members) { Player o = Bukkit.getPlayer(m); if (o != null && isSkyblock(o.getWorld())) { who = o; break; } }
            }
            if (who != null) out.put(is.ownerName == null ? who.getName() : is.ownerName, who);
        }
        return out;
    }

    private final RedlineCore plugin;
    private final File dir, file;
    private World world;
    private final Map<Integer, Island> islands = new HashMap<>();
    private final Map<UUID, Integer> byPlayer = new HashMap<>();
    private final Map<UUID, Integer> invites = new HashMap<>();
    private int nextId = 1;

    public Skyblock(RedlineCore plugin) {
        this.plugin = plugin;
        this.survivalEnder = new org.bukkit.NamespacedKey(plugin, "ender_survival");
        this.dir = new File(plugin.getDataFolder(), "skyblock");
        this.file = new File(dir, "islands.yml");
    }

    public void start() {
        world = new WorldCreator(WORLD).generator(new VoidGenerator()).generateStructures(false).createWorld();
        world.setDifficulty(Difficulty.NORMAL);
        world.setGameRule(GameRules.SPAWN_PHANTOMS, false);
        load();
        // 15 coins every 10 minutes on skyblock (up to 300 a day)
        org.bukkit.Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            for (Player p : world.getPlayers()) {
                long c = plugin.dailyAllowance(p, "skyblock", Vip.cap(p, 300), 15);
                if (c > 0) plugin.gameCoins(p, c, Lang.t(p, "reason.playtime"));
            }
        }, 20L * 600, 20L * 600);
    }

    public boolean isSkyblock(World w) {
        return w.equals(world);
    }

    /** The small text on the head of the board: whose island this is. */
    public String place(Player p) {
        Island here = islandAt(p.getLocation());
        return here == null ? Lang.t(p, "sb.sky.place") : Lang.t(p, "sb.sky.at", here.ownerName);
    }

    public List<String> board(Player p) {
        List<String> l = new ArrayList<>();
        Island mine = islandOf(p.getUniqueId()), here = islandAt(p.getLocation());
        if (mine != null) {
            l.add(Lang.t(p, "sb.sky.level", mine.level));
            l.add(Lang.t(p, "sb.sky.members", mine.members.size() + 1));
        }
        l.add(Lang.t(p, "sb.sky.help"));
        return l;
    }

    public int playingCount() {
        return world == null ? 0 : world.getPlayers().size();
    }

    // ---------------------------------------------------------------- storage

    private void load() {
        YamlConfiguration y = YamlConfiguration.loadConfiguration(file);
        nextId = y.getInt("next-id", 1);
        ConfigurationSection s = y.getConfigurationSection("islands");
        if (s == null) return;
        for (String k : s.getKeys(false)) {
            ConfigurationSection i = s.getConfigurationSection(k);
            Island is = new Island();
            is.id = Integer.parseInt(k);
            is.owner = UUID.fromString(i.getString("owner"));
            is.ownerName = i.getString("owner-name", "?");
            for (String m : i.getStringList("members")) is.members.add(UUID.fromString(m));
            is.home = i.getLocation("home");
            is.level = i.getInt("level");
            is.best = i.getInt("best");
            is.gen = i.getInt("gen");
            is.slots = i.getInt("slots");
            if (is.home == null || is.home.getWorld() == null) is.home = new Location(world, is.cx() + 0.5, Y + 1, is.cz() + 0.5);
            islands.put(is.id, is);
            byPlayer.put(is.owner, is.id);
            for (UUID m : is.members) byPlayer.put(m, is.id);
        }
    }

    private void save() {
        YamlConfiguration y = new YamlConfiguration();
        y.set("next-id", nextId);
        for (Island is : islands.values()) {
            String k = "islands." + is.id + ".";
            y.set(k + "owner", is.owner.toString());
            y.set(k + "owner-name", is.ownerName);
            y.set(k + "members", is.members.stream().map(UUID::toString).toList());
            y.set(k + "home", is.home);
            y.set(k + "level", is.level);
            y.set(k + "best", is.best);
            y.set(k + "gen", is.gen);
            y.set(k + "slots", is.slots);
        }
        try {
            dir.mkdirs();
            y.save(file);
        } catch (IOException e) {
            plugin.getLogger().warning("Could not save skyblock islands: " + e.getMessage());
        }
    }

    private Island islandOf(UUID u) {
        Integer id = byPlayer.get(u);
        return id == null ? null : islands.get(id);
    }

    /** The island whose protected area contains this location. */
    private Island islandAt(Location l) {
        if (!isSkyblock(l.getWorld())) return null;
        int gx = Math.round(l.getBlockX() / (float) SPACING), gz = Math.round(l.getBlockZ() / (float) SPACING);
        Island is = islands.get(gz * 64 + gx);
        if (is == null || Math.abs(l.getX() - is.cx()) > PROTECT || Math.abs(l.getZ() - is.cz()) > PROTECT) return null;
        return is;
    }

    // ---------------------------------------------------------------- the starter island

    private void put(int x, int y, int z, Material m) {
        world.getBlockAt(x, y, z).setType(m, false);
    }

    /** The classic L: grass on dirt, bedrock under the middle, an oak tree and a chest with starter items. */
    private void createIsland(Island is) {
        int cx = is.cx(), cz = is.cz();
        for (int x = -1; x <= 4; x++) for (int z = -1; z <= 4; z++) {
            boolean l = x <= 1 || z <= 1;
            if (!l) continue;
            put(cx + x, Y - 2, cz + z, Material.DIRT);
            put(cx + x, Y - 1, cz + z, Material.DIRT);
            put(cx + x, Y, cz + z, Material.GRASS_BLOCK);
        }
        put(cx, Y - 2, cz, Material.BEDROCK);
        world.generateTree(new Location(world, cx + 4, Y + 1, cz - 1), TreeType.TREE);
        Block b = world.getBlockAt(cx - 1, Y + 1, cz + 4);
        if (!world.getBlockAt(cx - 1, Y, cz + 4).getType().isSolid()) b = world.getBlockAt(cx + 1, Y + 1, cz + 4);
        b.setType(Material.CHEST);
        if (b.getState() instanceof Chest chest) {
            chest.getInventory().addItem(new ItemStack(Material.LAVA_BUCKET), new ItemStack(Material.ICE, 2), new ItemStack(Material.MELON_SLICE),
                    new ItemStack(Material.CACTUS), new ItemStack(Material.SUGAR_CANE), new ItemStack(Material.BONE_MEAL, 4),
                    new ItemStack(Material.PUMPKIN_SEEDS), new ItemStack(Material.OAK_SAPLING, 2), new ItemStack(Material.BREAD, 6),
                    new ItemStack(Material.RED_MUSHROOM), new ItemStack(Material.BROWN_MUSHROOM), new ItemStack(Material.WHEAT_SEEDS, 3));
        }
        is.home = new Location(world, cx + 0.5, Y + 1, cz + 0.5, 0, 0);
    }

    // ---------------------------------------------------------------- inventory

    private File invFile(UUID u) {
        return new File(dir, "players/" + u + ".yml");
    }

    public void saveState(Player p) {
        if (!isSkyblock(p.getWorld()) || plugin.devMode().isActive(p) || plugin.watch().isWatching(p)) return;
        plugin.duty().end(p, false); // never keep the staff tools as island items
        YamlConfiguration y = new YamlConfiguration();
        y.set("location", p.getLocation());
        y.set("inventory", Base64.getEncoder().encodeToString(ItemStack.serializeItemsAsBytes(p.getInventory().getContents())));
        y.set("ender", Base64.getEncoder().encodeToString(ItemStack.serializeItemsAsBytes(p.getEnderChest().getContents())));
        y.set("health", p.getHealth());
        y.set("food", p.getFoodLevel());
        y.set("saturation", (double) p.getSaturation());
        y.set("exhaustion", (double) p.getExhaustion());
        y.set("level", p.getLevel());
        y.set("exp", (double) p.getExp());
        y.set("air", p.getRemainingAir());
        y.set("fire", p.getFireTicks());
        y.set("effects", Lobby.savedEffects(p));
        try {
            invFile(p.getUniqueId()).getParentFile().mkdirs();
            y.save(invFile(p.getUniqueId()));
        } catch (IOException e) {
            plugin.getLogger().warning("Could not save skyblock state of " + p.getName() + ": " + e.getMessage());
        }
    }

    /** The survival ender chest, kept with the player while the skyblock one is in its place. */
    private final org.bukkit.NamespacedKey survivalEnder;

    /**
     * There is only one real ender chest and it belongs to survival (see GameEnderChests): out of skyblock it gets its
     * survival contents back. The island's are in its own file by then.
     */
    void enderBack(Player p) {
        var pdc = p.getPersistentDataContainer();
        byte[] kept = pdc.get(survivalEnder, org.bukkit.persistence.PersistentDataType.BYTE_ARRAY);
        if (kept == null || plugin.devMode().isActive(p)) return;
        p.getEnderChest().setContents(ItemStack.deserializeItemsFromBytes(kept));
        pdc.remove(survivalEnder);
    }

    @EventHandler
    public void onLeft(org.bukkit.event.player.PlayerChangedWorldEvent e) {
        if (isSkyblock(e.getFrom()) && !isSkyblock(e.getPlayer().getWorld())) enderBack(e.getPlayer());
    }

    /** False when they were not let in (nothing was touched then). */
    private boolean loadState(Player p, Location fallback) {
        YamlConfiguration y = YamlConfiguration.loadConfiguration(invFile(p.getUniqueId()));
        // teleport first: changing worlds resets the lobby saturation, the saved values come after
        Location l = y.getLocation("location");
        // where they left, but only on their own island: not on one they have left or been kicked from
        Island at = l == null || l.getWorld() == null ? null : islandAt(l);
        if (!p.teleport(at != null && at.member(p.getUniqueId()) ? l : fallback)) return false;
        p.getInventory().clear();
        var pdc = p.getPersistentDataContainer();
        if (!pdc.has(survivalEnder)) pdc.set(survivalEnder, org.bukkit.persistence.PersistentDataType.BYTE_ARRAY, ItemStack.serializeItemsAsBytes(p.getEnderChest().getContents()));
        p.getEnderChest().clear();
        for (PotionEffect e : p.getActivePotionEffects()) p.removePotionEffect(e.getType());
        String inv = y.getString("inventory"), ender = y.getString("ender");
        if (inv != null) p.getInventory().setContents(ItemStack.deserializeItemsFromBytes(Base64.getDecoder().decode(inv)));
        if (ender != null) p.getEnderChest().setContents(ItemStack.deserializeItemsFromBytes(Base64.getDecoder().decode(ender)));
        var max = p.getAttribute(Attribute.MAX_HEALTH);
        double m = max != null ? max.getValue() : 20;
        p.setHealth(Math.max(1, Math.min(m, y.getDouble("health", m))));
        p.setFoodLevel(y.getInt("food", 20));
        p.setSaturation((float) y.getDouble("saturation", 5));
        p.setExhaustion((float) y.getDouble("exhaustion", 0));
        p.setLevel(y.getInt("level"));
        p.setExp((float) y.getDouble("exp"));
        p.setRemainingAir(y.getInt("air", p.getMaximumAir()));
        p.setFireTicks(y.getInt("fire"));
        for (Object o : y.getList("effects", List.of())) if (o instanceof PotionEffect e && !e.isInfinite()) p.addPotionEffect(e);
        return true;
    }

    // ---------------------------------------------------------------- entering & leaving

    /** From the lobby NPC / menu: to your island (made the first time). */
    public void enter(Player p) {
        if (isSkyblock(p.getWorld())) {
            menu(p);
            return;
        }
        if (plugin.busy(p) || plugin.survival().isSurvival(p.getWorld())) {
            Lang.msg(p, "surv.busy");
            return;
        }
        plugin.leaveQueues(p);
        plugin.cosmetics().stopMorph(p);
        p.closeInventory();
        Island is = islandOf(p.getUniqueId());
        if (is == null) {
            is = new Island();
            is.id = nextId++;
            is.owner = p.getUniqueId();
            is.ownerName = p.getName();
            islands.put(is.id, is);
            byPlayer.put(p.getUniqueId(), is.id);
            createIsland(is);
            save();
            Lang.msg(p, "sb.created");
        }
        if (!loadState(p, is.home)) return;
        p.setGameMode(GameMode.SURVIVAL);
        p.playSound(p.getLocation(), Sound.ENTITY_ENDERMAN_TELEPORT, 0.7f, 1f);
        Lang.msg(p, "sb.welcome");
    }

    public void leave(Player p) {
        saveState(p);
        plugin.lobby().sendToLobby(p, true);
    }

    // ---------------------------------------------------------------- /is

    public void command(Player p, String[] args) {
        if (!isSkyblock(p.getWorld()) && (args.length == 0 || !args[0].equalsIgnoreCase("accept"))) {
            enter(p);
            return;
        }
        if (args.length == 0) {
            menu(p);
            return;
        }
        Island mine = islandOf(p.getUniqueId());
        switch (args[0].toLowerCase()) {
            case "home", "go" -> { if (mine != null) p.teleport(mine.home); }
            case "sethome" -> setHome(p, mine);
            case "invite" -> {
                if (args.length < 2) { Lang.msg(p, "sb.usage"); return; }
                invite(p, mine, args[1]);
            }
            case "accept" -> accept(p);
            case "kick" -> {
                if (args.length < 2) { Lang.msg(p, "sb.usage"); return; }
                kick(p, mine, args[1]);
            }
            case "leave" -> leaveIsland(p, mine);
            case "visit" -> {
                if (args.length < 2) { Lang.msg(p, "sb.usage"); return; }
                Player t = Bukkit.getPlayerExact(args[1]);
                Island is = t == null ? null : islandOf(t.getUniqueId());
                if (is == null) Lang.msg(p, "sb.noisland", args[1]);
                else {
                    p.teleport(is.home);
                    Lang.msg(p, "sb.visiting", is.ownerName);
                }
            }
            case "reset" -> confirmReset(p, mine);
            case "level", "lvl" -> countLevel(p, mine);
            case "upgrades", "upgrade" -> upgrades(p, mine);
            case "challenges", "challenge" -> challenges(p);
            case "top" -> top(p);
            default -> Lang.msg(p, "sb.usage");
        }
    }

    public void menu(Player p) {
        Island is = islandOf(p.getUniqueId());
        if (is == null) {
            // in skyblock without an island of their own: enter() would only come back here, for ever
            if (isSkyblock(p.getWorld())) leave(p);
            else enter(p);
            return;
        }
        Menu m = Menu.paint(p, 3, Lang.t(p, "sb.menu.title", is.ownerName));
        m.set(10, Items.make(Material.RED_BED, Lang.t(p, "sb.menu.home")), e -> { p.closeInventory(); p.teleport(is.home); });
        m.set(11, Items.make(Material.COMPASS, Lang.t(p, "sb.menu.sethome")), e -> { p.closeInventory(); setHome(p, is); });
        List<String> names = new ArrayList<>();
        names.add("<gold>" + is.ownerName);
        for (UUID u : is.members) {
            PlayerData d = plugin.dataStore().peek(u);
            names.add("<white>" + (d == null ? u.toString().substring(0, 8) : d.name));
        }
        m.set(13, Items.make(Material.PLAYER_HEAD, Lang.t(p, "sb.menu.members", is.members.size() + 1), names));
        m.set(14, Items.make(Material.WRITABLE_BOOK, Lang.t(p, "sb.menu.invite"), Lang.lines(p, "sb.menu.invite.lore")),
                e -> plugin.chat().ask(p, "sb.ask.invite", n -> invite(p, is, n.trim())));
        m.set(15, Items.make(Material.GOLD_INGOT, Lang.t(p, "sb.menu.shop")), e -> plugin.shop().open(p));
        m.label(12, "LEVEL " + is.level).label(11, "DOMOV|SEM", "HOME|HERE");
        m.set(12, Items.make(Material.EXPERIENCE_BOTTLE, Lang.t(p, "sb.menu.level", is.level), Lang.lines(p, "sb.menu.level.lore")), e -> { p.closeInventory(); countLevel(p, is); });
        m.set(20, Items.make(Material.ANVIL, Lang.t(p, "sb.menu.upgrades"), Lang.lines(p, "sb.menu.upgrades.lore")), e -> upgrades(p, is));
        m.set(24, Items.make(Material.WRITABLE_BOOK, Lang.t(p, "sb.menu.challenges"), Lang.lines(p, "sb.menu.challenges.lore",
                plugin.data(p).skyChallenges.size(), CHALLENGES.length)), e -> challenges(p));
        m.set(4, Items.make(Material.GOLDEN_HELMET, Lang.t(p, "sb.menu.top"), Lang.lines(p, "sb.menu.top.lore")), e -> top(p));
        m.set(26, Items.make(Material.TNT, Lang.t(p, "sb.menu.reset"), Lang.lines(p, "sb.menu.reset.lore")), e -> confirmReset(p, is));
        m.set(22, Items.make(Material.OAK_DOOR, Lang.t(p, "sb.menu.lobby")), e -> { p.closeInventory(); leave(p); });
        m.fill(Material.LIGHT_BLUE_STAINED_GLASS_PANE);
        p.openInventory(m.getInventory());
    }

    // ---------------------------------------------------------------- upgrades

    /** Price of the next generator level (1..5) and of the next member upgrade (1..2). */
    private static final long[] GEN_PRICE = {0, 1500, 4000, 8000, 15000, 30000}, SLOT_PRICE = {0, 3000, 8000};

    /**
     * Ores the generator can make at each level instead of cobblestone: {material, chance in 1/1000}.
     * Higher levels add better ores and raise the chances of the lower ones a little.
     */
    private static final Object[][][] GEN = {
            {},
            {{Material.COAL_ORE, 60}, {Material.IRON_ORE, 30}},
            {{Material.COAL_ORE, 70}, {Material.IRON_ORE, 40}, {Material.COPPER_ORE, 40}},
            {{Material.COAL_ORE, 70}, {Material.IRON_ORE, 50}, {Material.COPPER_ORE, 40}, {Material.GOLD_ORE, 20}, {Material.REDSTONE_ORE, 20}},
            {{Material.COAL_ORE, 70}, {Material.IRON_ORE, 55}, {Material.COPPER_ORE, 40}, {Material.GOLD_ORE, 25}, {Material.REDSTONE_ORE, 25},
                    {Material.LAPIS_ORE, 20}, {Material.DIAMOND_ORE, 5}},
            {{Material.COAL_ORE, 70}, {Material.IRON_ORE, 60}, {Material.COPPER_ORE, 40}, {Material.GOLD_ORE, 30}, {Material.REDSTONE_ORE, 25},
                    {Material.LAPIS_ORE, 25}, {Material.DIAMOND_ORE, 10}, {Material.EMERALD_ORE, 5}}};

    /** Lava meets water on an island: sometimes an ore comes out instead of cobblestone. */
    @EventHandler(ignoreCancelled = true)
    public void onGenerate(org.bukkit.event.block.BlockFormEvent e) {
        if (!isSkyblock(e.getBlock().getWorld())) return;
        Material made = e.getNewState().getType();
        if (made != Material.COBBLESTONE && made != Material.STONE) return;
        Island is = islandAt(e.getBlock().getLocation());
        if (is == null || is.gen <= 0) return;
        int roll = java.util.concurrent.ThreadLocalRandom.current().nextInt(1000);
        for (Object[] o : GEN[Math.min(is.gen, 5)]) {
            roll -= (int) o[1];
            if (roll < 0) {
                e.getNewState().setType((Material) o[0]);
                return;
            }
        }
    }

    private void upgrades(Player p, Island is) {
        if (is == null) { enter(p); return; }
        Menu m = Menu.paint(p, 3, Lang.t(p, "sb.up.title"));
        List<String> genLore = new ArrayList<>(Lang.lines(p, "sb.up.gen.lore", is.gen));
        for (Object[] o : GEN[Math.min(is.gen, 5)]) genLore.add("<gray>- <white>" + ((Material) o[0]).name().toLowerCase().replace("_ore", "").replace('_', ' ') + " <dark_gray>" + ((int) o[1]) / 10.0 + "%");
        genLore.add("");
        genLore.add(is.gen >= 5 ? Lang.t(p, "sb.up.max") : Lang.t(p, "sb.up.next", is.gen + 1, Text.fmt(GEN_PRICE[is.gen + 1])));
        m.set(11, Items.make(Material.FURNACE, Lang.t(p, "sb.up.gen", is.gen), genLore), e -> {
            if (is.gen >= 5) return;
            buyUpgrade(p, is, GEN_PRICE[is.gen + 1], () -> is.gen++);
        });
        List<String> slotLore = new ArrayList<>(Lang.lines(p, "sb.up.slots.lore", 5 + is.slots * 2));
        slotLore.add("");
        slotLore.add(is.slots >= 2 ? Lang.t(p, "sb.up.max") : Lang.t(p, "sb.up.next", 7 + is.slots * 2, Text.fmt(SLOT_PRICE[is.slots + 1])));
        m.set(15, Items.make(Material.PLAYER_HEAD, Lang.t(p, "sb.up.slots", 5 + is.slots * 2), slotLore), e -> {
            if (is.slots >= 2) return;
            buyUpgrade(p, is, SLOT_PRICE[is.slots + 1], () -> is.slots++);
        });
        m.set(22, Items.make(Material.ARROW, Lang.t(p, "word.back")), e -> menu(p));
        m.fill(Material.LIGHT_BLUE_STAINED_GLASS_PANE);
        p.openInventory(m.getInventory());
    }

    private void buyUpgrade(Player p, Island is, long price, Runnable apply) {
        if (!is.member(p.getUniqueId())) return;
        if (!plugin.takeCoins(p, price)) {
            Lang.msg(p, "shop.nomoney", Text.fmt(price), Text.fmt(plugin.data(p).coins));
            Sfx.play(p, Sfx.ERROR);
            return;
        }
        apply.run();
        save();
        Sfx.play(p, Sfx.CONFIRM);
        Lang.msg(p, "sb.up.bought");
        upgrades(p, is);
    }

    // ---------------------------------------------------------------- challenges

    /** id, icon, what to bring {material, amount}..., coins. Each can be done once per player. */
    private static final Object[][] CHALLENGES = {
            {"cobble", Material.COBBLESTONE, Material.COBBLESTONE, 128, 100},
            {"wood", Material.OAK_LOG, Material.OAK_LOG, 64, 100},
            {"wheat", Material.WHEAT, Material.WHEAT, 64, 150},
            {"bread", Material.BREAD, Material.BREAD, 32, 150},
            {"sugar", Material.SUGAR_CANE, Material.SUGAR_CANE, 64, 150},
            {"melon", Material.MELON_SLICE, Material.MELON_SLICE, 64, 200},
            {"pumpkin", Material.PUMPKIN, Material.PUMPKIN, 16, 200},
            {"iron", Material.IRON_INGOT, Material.IRON_INGOT, 32, 300},
            {"gold", Material.GOLD_INGOT, Material.GOLD_INGOT, 16, 400},
            {"redstone", Material.REDSTONE, Material.REDSTONE, 64, 400},
            {"glass", Material.GLASS, Material.GLASS, 64, 250},
            {"diamond", Material.DIAMOND, Material.DIAMOND, 8, 1000}};

    private void challenges(Player p) {
        PlayerData d = plugin.data(p);
        Menu m = Menu.paint(p, 3, Lang.t(p, "sb.ch.title", d.skyChallenges.size(), CHALLENGES.length));
        for (int i = 0; i < CHALLENGES.length; i++) {
            Object[] c = CHALLENGES[i];
            String id = (String) c[0];
            Material need = (Material) c[2];
            int amount = (int) c[3], coins = (int) c[4];
            boolean done = d.skyChallenges.contains(id);
            String name = need.name().toLowerCase().replace('_', ' ');
            ItemStack it = Items.make(done ? Material.LIME_DYE : (Material) c[1], (done ? "<green>✔ " : "<yellow>") + Lang.t(p, "sb.ch.name", amount, name),
                    Lang.lines(p, done ? "sb.ch.done" : "sb.ch.lore", coins, count(p, need), amount));
            if (done) Items.glow(it);
            // the picture says what, the button how many and for how much
            m.label(i < 7 ? 10 + i : 12 + i, done ? "HOTOVO" : amount + " KS|~" + coins + " ¤", done ? "DONE" : amount + " PCS|~" + coins + " ¤");
            m.set(i < 7 ? 10 + i : 12 + i, it, e -> {
                if (d.skyChallenges.contains(id)) return;
                if (count(p, need) < amount) {
                    Lang.msg(p, "sb.ch.missing", amount, name);
                    Sfx.play(p, Sfx.ERROR);
                    return;
                }
                p.getInventory().removeItem(new ItemStack(need, amount));
                d.skyChallenges.add(id);
                plugin.gameCoins(p, coins, Lang.t(p, "sb.ch.reason"));
                plugin.dataStore().markDirty();
                Sfx.play(p, Sfx.CONFIRM);
                Lang.msg(p, "sb.ch.complete", Lang.t(p, "sb.ch.name", amount, name));
                challenges(p);
            });
        }
        m.set(22, Items.make(Material.ARROW, Lang.t(p, "word.back")), e -> menu(p));
        m.fill(Material.LIGHT_BLUE_STAINED_GLASS_PANE);
        p.openInventory(m.getInventory());
    }

    private static int count(Player p, Material m) {
        int n = 0;
        // only plain ones: a renamed stack would count but couldn't be taken
        ItemStack plain = new ItemStack(m);
        for (ItemStack it : p.getInventory().getStorageContents()) if (it != null && it.isSimilar(plain)) n += it.getAmount();
        return n;
    }

    // ---------------------------------------------------------------- island level

    /** Points per block; anything else solid counts 1. Level = points / 100. */
    private static final Map<Material, Integer> VALUE = new java.util.EnumMap<>(Material.class);

    static {
        Object[][] v = {
                {0, "AIR", "CAVE_AIR", "WATER", "LAVA", "BEDROCK", "DIRT", "GRASS_BLOCK", "SHORT_GRASS", "TALL_GRASS", "COBBLESTONE", "NETHERRACK", "SAND", "GRAVEL"},
                {2, "OAK_SAPLING", "BIRCH_SAPLING", "SPRUCE_SAPLING", "JUNGLE_SAPLING", "WHEAT", "CARROTS", "POTATOES", "SUGAR_CANE", "CACTUS", "MELON", "PUMPKIN", "GLASS", "BRICKS", "STONE_BRICKS"},
                {5, "OBSIDIAN", "HOPPER", "BOOKSHELF", "CRAFTER", "PISTON", "STICKY_PISTON", "QUARTZ_BLOCK", "PRISMARINE", "SEA_LANTERN"},
                {10, "ANVIL", "BREWING_STAND", "COPPER_BLOCK", "REDSTONE_BLOCK", "LAPIS_BLOCK", "COAL_BLOCK", "END_STONE"},
                {20, "ENCHANTING_TABLE", "ENDER_CHEST", "IRON_BLOCK", "SPONGE"},
                {50, "GOLD_BLOCK", "SHULKER_BOX"},
                {150, "DIAMOND_BLOCK", "SPAWNER"},
                {200, "EMERALD_BLOCK", "BEACON", "CONDUIT"},
                {500, "NETHERITE_BLOCK", "DRAGON_EGG"}};
        for (Object[] row : v) for (int i = 1; i < row.length; i++) {
            Material m = Material.matchMaterial((String) row[i]);
            if (m != null) VALUE.put(m, (Integer) row[0]);
        }
    }

    private static int value(Material m) {
        Integer v = VALUE.get(m);
        if (v != null) return v;
        return m.isAir() || !m.isSolid() ? 0 : 1;
    }

    /** Counts every block on the island (in the background) and pays coins for each new best level. */
    private void countLevel(Player p, Island is) {
        if (is == null) { Lang.msg(p, "sb.owneronly"); return; }
        long wait = is.counted + 60_000 - System.currentTimeMillis();
        if (wait > 0) { Lang.msg(p, "sb.level.wait", wait / 1000 + 1); return; }
        is.counted = System.currentTimeMillis();
        Lang.msg(p, "sb.level.counting");
        int r = PROTECT >> 4, ccx = is.cx() >> 4, ccz = is.cz() >> 4;
        List<java.util.concurrent.CompletableFuture<org.bukkit.ChunkSnapshot>> parts = new ArrayList<>();
        for (int x = ccx - r; x <= ccx + r; x++) for (int z = ccz - r; z <= ccz + r; z++) {
            if (!world.isChunkGenerated(x, z)) continue;
            parts.add(world.getChunkAtAsync(x, z, false).thenApply(c -> c == null ? null : c.getChunkSnapshot(true, false, false)));
        }
        int minY = world.getMinHeight(), maxY = world.getMaxHeight();
        java.util.concurrent.CompletableFuture.allOf(parts.toArray(new java.util.concurrent.CompletableFuture[0])).thenRun(() ->
                Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
                    long points = 0;
                    for (var part : parts) {
                        org.bukkit.ChunkSnapshot s = part.join();
                        if (s == null) continue;
                        for (int x = 0; x < 16; x++) for (int z = 0; z < 16; z++) {
                            int top = Math.min(maxY - 1, s.getHighestBlockYAt(x, z));
                            for (int y = minY; y <= top; y++) points += value(s.getBlockType(x, y, z));
                        }
                    }
                    long total = points;
                    Bukkit.getScheduler().runTask(plugin, () -> levelCounted(p, is, total));
                }));
    }

    private void levelCounted(Player p, Island is, long points) {
        int level = (int) (points / 100);
        int before = is.best;
        is.level = level;
        if (level > is.best) is.best = level;
        save();
        if (!p.isOnline()) return;
        Lang.msg(p, "sb.level.result", level, points % 100);
        if (level > before) {
            long coins = plugin.dailyAllowance(p, "sky-level", 500, 20L * (level - before));
            if (coins > 0) plugin.gameCoins(p, coins, Lang.t(p, "sb.level.reason", level));
            for (UUID u : is.members) { Player m = Bukkit.getPlayer(u); if (m != null && !m.equals(p)) Lang.msg(m, "sb.level.result", level, points % 100); }
        }
    }

    /** The ten highest islands. */
    private void top(Player p) {
        List<Island> list = new ArrayList<>(islands.values());
        list.sort((a, b) -> b.level - a.level);
        Menu m = Menu.paint(p, 3, Lang.t(p, "sb.top.title"));
        for (int i = 0; i < Math.min(10, list.size()); i++) {
            Island is = list.get(i);
            ItemStack head = Items.make(Material.PLAYER_HEAD, "<gold>#" + (i + 1) + " <white>" + is.ownerName, Lang.lines(p, "sb.top.lore", is.level, is.members.size() + 1));
            if (head.getItemMeta() instanceof org.bukkit.inventory.meta.SkullMeta sm) {
                Heads.owner(sm, Bukkit.getOfflinePlayer(is.owner));
                head.setItemMeta(sm);
            }
            m.set(i < 5 ? 11 + i : 15 + i, head);
        }
        m.fill(Material.LIGHT_BLUE_STAINED_GLASS_PANE);
        p.openInventory(m.getInventory());
    }

    private void setHome(Player p, Island is) {
        if (is == null || !is.equals(islandAt(p.getLocation()))) {
            Lang.msg(p, "sb.notonisland");
            return;
        }
        is.home = p.getLocation();
        save();
        Lang.msg(p, "sb.homeset");
    }

    private void invite(Player p, Island is, String name) {
        if (is == null || !is.owner.equals(p.getUniqueId())) { Lang.msg(p, "sb.owneronly"); return; }
        Player t = Bukkit.getPlayerExact(name);
        if (t == null || t.equals(p)) { Lang.msg(p, "cmd.player.unknown", name); return; }
        if (is.members.size() >= 4 + is.slots * 2) { Lang.msg(p, "sb.full", 5 + is.slots * 2); return; }
        invites.put(t.getUniqueId(), is.id);
        Lang.msg(p, "sb.invited", Disguise.shown(t));
        Lang.msg(t, "sb.invite", Disguise.shown(p));
    }

    private void accept(Player p) {
        Integer id = invites.remove(p.getUniqueId());
        Island is = id == null ? null : islands.get(id);
        if (is == null) { Lang.msg(p, "sb.noinvite"); return; }
        if (is.member(p.getUniqueId())) { Lang.msg(p, "sb.joined", is.ownerName); return; }
        Island old = islandOf(p.getUniqueId());
        // everyone gets an island of their own on the first visit: an empty one can be left for the new one
        if (old != null && old.owner.equals(p.getUniqueId())) {
            if (!old.members.isEmpty()) {
                Lang.msg(p, "sb.ownsisland.members", old.members.size());
                return;
            }
            confirmSwitch(p, old, is);
            return;
        }
        join(p, old, is);
    }

    /** Leaving your own (empty) island for the one you were invited to. */
    private void confirmSwitch(Player p, Island old, Island is) {
        Menu m = Menu.paint(p, 3, Lang.t(p, "sb.switch.title", is.ownerName));
        m.set(11, Items.make(Material.LIME_CONCRETE, Lang.t(p, "sb.switch.yes", is.ownerName), Lang.lines(p, "sb.switch.yes.lore")), e -> {
            p.closeInventory();
            if (!islands.containsKey(is.id)) { Lang.msg(p, "sb.noinvite"); return; }
            // full by now: their own island must not go for nothing
            if (is.members.size() >= 4 + is.slots * 2) { Lang.msg(p, "sb.full", 5 + is.slots * 2); return; }
            if (islands.get(old.id) != old || !old.members.isEmpty()) return;
            islands.remove(old.id);
            byPlayer.remove(p.getUniqueId());
            join(p, null, is);
        });
        m.set(15, Items.make(Material.RED_CONCRETE, Lang.t(p, "sb.switch.no")), e -> p.closeInventory());
        m.fill(Material.GRAY_STAINED_GLASS_PANE);
        p.openInventory(m.getInventory());
    }

    private void join(Player p, Island old, Island is) {
        if (is.members.size() >= 4 + is.slots * 2) { Lang.msg(p, "sb.full", 5 + is.slots * 2); return; }
        if (old != null) old.members.remove(p.getUniqueId());
        is.members.add(p.getUniqueId());
        byPlayer.put(p.getUniqueId(), is.id);
        save();
        Lang.msg(p, "sb.joined", is.ownerName);
        if (isSkyblock(p.getWorld())) p.teleport(is.home);
    }

    private void kick(Player p, Island is, String name) {
        if (is == null || !is.owner.equals(p.getUniqueId())) { Lang.msg(p, "sb.owneronly"); return; }
        UUID u = plugin.dataStore().find(name);
        if (u == null || !is.members.remove(u)) { Lang.msg(p, "cmd.player.unknown", name); return; }
        byPlayer.remove(u);
        save();
        Lang.msg(p, "sb.kicked", name);
        sendAway(u);
    }

    /** Lost their island while standing in skyblock: to the lobby with everything saved, the next visit makes them a new one. */
    private void sendAway(UUID u) {
        Player t = Bukkit.getPlayer(u);
        if (t == null || !isSkyblock(t.getWorld())) return;
        t.closeInventory();
        leave(t);
    }

    private void leaveIsland(Player p, Island is) {
        if (is == null || is.owner.equals(p.getUniqueId())) { Lang.msg(p, "sb.ownercantleave"); return; }
        is.members.remove(p.getUniqueId());
        byPlayer.remove(p.getUniqueId());
        save();
        Lang.msg(p, "sb.left");
        leave(p);
    }

    private void confirmReset(Player p, Island is) {
        if (is == null || !is.owner.equals(p.getUniqueId())) { Lang.msg(p, "sb.owneronly"); return; }
        Menu m = Menu.paint(p, 3, Lang.t(p, "sb.reset.title"));
        m.set(11, Items.make(Material.LIME_CONCRETE, Lang.t(p, "sb.reset.yes")), e -> {
            p.closeInventory();
            // the old island is abandoned; a fresh one is made at a new spot
            islands.remove(is.id);
            for (UUID u : is.members) {
                byPlayer.remove(u);
                sendAway(u);
            }
            byPlayer.remove(p.getUniqueId());
            p.getInventory().clear();
            p.getEnderChest().clear();
            p.setLevel(0);
            p.setExp(0);
            invFile(p.getUniqueId()).delete();
            Island fresh = new Island();
            fresh.id = nextId++;
            fresh.owner = p.getUniqueId();
            fresh.ownerName = p.getName();
            islands.put(fresh.id, fresh);
            byPlayer.put(p.getUniqueId(), fresh.id);
            createIsland(fresh);
            save();
            p.teleport(fresh.home);
            Lang.msg(p, "sb.reset.done");
        });
        m.set(15, Items.make(Material.RED_CONCRETE, Lang.t(p, "sb.reset.no")), e -> menu(p));
        m.fill(Material.GRAY_STAINED_GLASS_PANE);
        p.openInventory(m.getInventory());
    }

    // ---------------------------------------------------------------- protection & events

    private boolean denied(Player p, Location l) {
        if (!isSkyblock(l.getWorld()) || Rank.level(p) >= Rank.ADMINISTRATOR && p.getGameMode() == GameMode.CREATIVE) return false;
        Island is = islandAt(l);
        return is == null || !is.member(p.getUniqueId());
    }

    @EventHandler(priority = EventPriority.LOW)
    public void onBreak(BlockBreakEvent e) {
        if (denied(e.getPlayer(), e.getBlock().getLocation())) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.LOW)
    public void onPlace(BlockPlaceEvent e) {
        if (denied(e.getPlayer(), e.getBlock().getLocation())) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.LOW)
    public void onBucket(PlayerBucketEmptyEvent e) {
        if (denied(e.getPlayer(), e.getBlock().getLocation())) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.LOW)
    public void onBucketFill(org.bukkit.event.player.PlayerBucketFillEvent e) {
        if (denied(e.getPlayer(), e.getBlock().getLocation())) e.setCancelled(true);
    }

    /** Boats and minecarts are hurt by an event of their own. */
    @EventHandler(priority = EventPriority.LOW)
    public void onVehicle(org.bukkit.event.vehicle.VehicleDamageEvent e) {
        Player p = e.getAttacker() instanceof Player a ? a : e.getAttacker() instanceof org.bukkit.entity.Projectile pr && pr.getShooter() instanceof Player s ? s : null;
        if (p != null && denied(p, e.getVehicle().getLocation())) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.LOW)
    public void onUse(PlayerInteractEvent e) {
        // stepping counts too: visitors would trample the fields
        if (e.getClickedBlock() != null && (e.getAction().isRightClick() || e.getAction() == org.bukkit.event.block.Action.PHYSICAL) && denied(e.getPlayer(), e.getClickedBlock().getLocation())) e.setCancelled(true);
    }

    @EventHandler
    public void onPvp(EntityDamageByEntityEvent e) {
        if (!isSkyblock(e.getEntity().getWorld())) return;
        Player attacker = e.getDamager() instanceof Player p ? p
                : e.getDamager() instanceof org.bukkit.entity.Projectile pr && pr.getShooter() instanceof Player p2 ? p2 : null;
        if (attacker == null) return;
        // no PvP, and visitors can't hurt animals, item frames or armor stands on someone else's island
        if (e.getEntity() instanceof Player || denied(attacker, e.getEntity().getLocation())) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.LOW)
    public void onEntityUse(org.bukkit.event.player.PlayerInteractEntityEvent e) {
        if (denied(e.getPlayer(), e.getRightClicked().getLocation())) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.LOW)
    public void onArmorStand(org.bukkit.event.player.PlayerArmorStandManipulateEvent e) {
        if (denied(e.getPlayer(), e.getRightClicked().getLocation())) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.LOW)
    public void onHanging(org.bukkit.event.hanging.HangingBreakByEntityEvent e) {
        if (e.getRemover() instanceof Player p && denied(p, e.getEntity().getLocation())) e.setCancelled(true);
    }

    /** Portals would lead out of skyblock with the island inventory: not allowed. */
    @EventHandler(priority = EventPriority.LOWEST)
    public void onPortal(org.bukkit.event.player.PlayerPortalEvent e) {
        if (isSkyblock(e.getFrom().getWorld())) {
            e.setCancelled(true);
            Lang.msg(e.getPlayer(), "sb.noportals");
        }
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onEntityPortal(org.bukkit.event.entity.EntityPortalEvent e) {
        if (isSkyblock(e.getFrom().getWorld())) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onRespawn(PlayerRespawnEvent e) {
        if (!isSkyblock(e.getPlayer().getWorld())) return;
        Island is = islandOf(e.getPlayer().getUniqueId());
        if (is != null) e.setRespawnLocation(is.home);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onTeleportAway(org.bukkit.event.player.PlayerTeleportEvent e) {
        if (isSkyblock(e.getFrom().getWorld()) && !isSkyblock(e.getTo().getWorld())) saveState(e.getPlayer());
    }

    /** Joining always lands in the lobby, so keep skyblock progress first. */
    @EventHandler(priority = EventPriority.LOWEST)
    public void onJoin(PlayerJoinEvent e) {
        saveState(e.getPlayer());
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onQuit(PlayerQuitEvent e) {
        saveState(e.getPlayer());
        invites.remove(e.getPlayer().getUniqueId());
    }

    public void saveAll() {
        for (Player p : Bukkit.getOnlinePlayers()) saveState(p);
    }
}
