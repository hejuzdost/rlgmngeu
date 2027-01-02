package eu.theredline.core;

import com.destroystokyo.paper.profile.PlayerProfile;
import com.destroystokyo.paper.profile.ProfileProperty;
import eu.theredline.core.Lang.Language;
import io.papermc.paper.datacomponent.item.ResolvableProfile;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Mannequin;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.inventory.ItemStack;
import org.bukkit.util.Transformation;
import org.joml.AxisAngle4f;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.BiFunction;
import java.util.function.ToLongFunction;

/**
 * The Hall of Fame east of the Mystery Crate: five leaderboards (parkour easy/hard, biggest fish,
 * PvP wins, level), each with small statues of the top 3 wearing their own skins.
 * The plaza is built by LobbyBuilder; boards and statues are spawned here and refreshed every 30 s.
 */
public final class Leaderboards implements org.bukkit.event.Listener {
    public static final int ZC = LobbyBuilder.FAME[1], PLAZA_X0 = LobbyBuilder.FAME[0] - 9, PLAZA_X1 = LobbyBuilder.FAME[0] + 9, PLAZA_HALF = 15, X = LobbyBuilder.FAME[0] + 5;
    /** Board rows along the back of the plaza, north to south. */
    public static final int[] Z = {ZC - 12, ZC - 6, ZC, ZC + 6, ZC + 12};
    public static final String[] STRIPES = {"lime_concrete", "red_concrete", "light_blue_concrete", "orange_concrete", "magenta_concrete"};
    private static final String TAG = "rl_lb";
    private static final String[] PLACE = {"<gold><bold>#1", "<#c0c0c0><bold>#2", "<#cd7f32><bold>#3"};

    private record Board(String key, Material hand, boolean ascending, ToLongFunction<PlayerData> metric,
                         BiFunction<Language, PlayerData, String> value) {}

    private record Row(String name, PlayerData data) {}

    private static String time(long ms) {
        return String.format("%d:%02d.%02d", ms / 60000, ms / 1000 % 60, ms / 10 % 100);
    }

    private static final List<Board> BOARDS = List.of(
            new Board("lb.pk_easy", Material.FEATHER, true, d -> d.pkEasyBest, (l, d) -> "<aqua>" + time(d.pkEasyBest)),
            new Board("lb.pk_hard", Material.LEATHER_BOOTS, true, d -> d.pkHardBest, (l, d) -> "<aqua>" + time(d.pkHardBest)),
            new Board("lb.fish", Material.FISHING_ROD, false, d -> d.bestFishCm,
                    (l, d) -> "<aqua>" + d.bestFishCm + " cm <dark_gray>(" + (d.bestFish == null ? "?" : Lang.t(l, "fish." + d.bestFish)) + "<dark_gray>)"),
            new Board("lb.pvp", Material.DIAMOND_SWORD, false, d -> d.duelWins, (l, d) -> "<aqua>" + Lang.t(l, "lb.wins", d.duelWins)),
            new Board("lb.level", Material.EXPERIENCE_BOTTLE, false, d -> d.level * 1_000_000L + d.levelXp, (l, d) -> "<aqua>Lvl " + d.level));

    private final RedlineCore plugin;
    private final List<Map<Language, TextDisplay>> texts = new ArrayList<>();
    private final Mannequin[][] statues = new Mannequin[BOARDS.size()][3];
    private final String[][] shown = new String[BOARDS.size()][3];

    public Leaderboards(RedlineCore plugin) {
        this.plugin = plugin;
    }

    private World w() {
        return plugin.lobby().world();
    }

    public void start() {
        if (Hub.on()) {
            Bukkit.getScheduler().runTaskLater(plugin, this::spawnHub, 120L);
            Bukkit.getScheduler().runTaskTimer(plugin, this::refreshHub, 700L, 600L);
            return;
        }
        // keep the plaza loaded so the statues and boards (not saved to disk) stay put
        for (int cx = PLAZA_X0 >> 4; cx <= PLAZA_X1 >> 4; cx++)
            for (int cz = (ZC - PLAZA_HALF) >> 4; cz <= (ZC + PLAZA_HALF) >> 4; cz++) w().addPluginChunkTicket(cx, cz, plugin);
        Bukkit.getScheduler().runTaskLater(plugin, this::spawn, 100L);
        Bukkit.getScheduler().runTaskTimer(plugin, this::refresh, 700L, 600L);
    }

    private TextDisplay text(Location at, float scale, String text, boolean perLanguage) {
        return w().spawn(at, TextDisplay.class, d -> {
            d.text(Text.mm(text));
            d.setBillboard(Display.Billboard.VERTICAL);
            d.setShadowed(true);
            d.setLineWidth(260);
            d.setBackgroundColor(Color.fromARGB(110, 10, 10, 14));
            d.setPersistent(false);
            d.setVisibleByDefault(!perLanguage);
            d.addScoreboardTag(TAG);
            d.setTransformation(new Transformation(new Vector3f(), new AxisAngle4f(), new Vector3f(scale, scale, scale), new AxisAngle4f()));
        });
    }

    private void spawn() {
        for (Entity e : w().getEntities()) if (e.getScoreboardTags().contains(TAG)) e.remove();
        texts.clear();
        for (Mannequin[] row : statues) java.util.Arrays.fill(row, null);
        for (String[] row : shown) java.util.Arrays.fill(row, null);
        for (Language l : Language.values()) {
            TextDisplay title = text(new Location(w(), PLAZA_X0 + 4.5, LobbyBuilder.Y + 3.2, ZC + 0.5, -90f, 0f), 1.4f, Lang.t(l, "lb.title"), true);
            plugin.lobby().addLangHolo(l, title);
        }
        for (int i = 0; i < BOARDS.size(); i++) {
            Map<Language, TextDisplay> m = new EnumMap<>(Language.class);
            for (Language l : Language.values()) {
                TextDisplay td = text(new Location(w(), X + 1.2, LobbyBuilder.Y + 4.3, Z[i] + 0.5, 90f, 0f), 0.75f, "", true);
                m.put(l, td);
                plugin.lobby().addLangHolo(l, td);
            }
            texts.add(m);
        }
        refresh();
        for (Player p : Bukkit.getOnlinePlayers()) plugin.lobby().applyHolograms(p);
    }

    private List<Row> top(Board b, int n) {
        List<Row> rows = new ArrayList<>();
        for (PlayerData d : plugin.dataStore().all().values()) {
            if (d.name == null || d.name.isEmpty() || b.metric().applyAsLong(d) <= 0) continue;
            rows.add(new Row(d.name, d));
        }
        Comparator<Row> c = Comparator.comparingLong(r -> b.metric().applyAsLong(r.data()));
        rows.sort(b.ascending() ? c : c.reversed());
        return rows.size() > n ? rows.subList(0, n) : rows;
    }

    public void refresh() {
        if (texts.isEmpty()) return;
        for (int i = 0; i < BOARDS.size(); i++) {
            Board b = BOARDS.get(i);
            List<Row> rows = top(b, 10);
            for (Map.Entry<Language, TextDisplay> en : texts.get(i).entrySet()) {
                Language l = en.getKey();
                StringBuilder sb = new StringBuilder(Lang.t(l, b.key())).append("\n");
                if (rows.isEmpty()) sb.append("\n").append(Lang.t(l, "lb.empty"));
                for (int r = 0; r < rows.size(); r++) {
                    Row row = rows.get(r);
                    sb.append("\n").append(r < 3 ? PLACE[r] : "<gray>#" + (r + 1)).append("</bold> <white>").append(row.name())
                            .append(" <dark_gray>- ").append(b.value().apply(l, row.data()));
                }
                if (en.getValue().isValid()) en.getValue().text(Text.mm(sb.toString()));
            }
            for (int place = 0; place < 3; place++) statue(i, place, place < rows.size() ? rows.get(place).name() : null);
        }
    }

    // ---------------------------------------------------------------- the hub: the Hall of Fame at the south end of the plaza

    /** A board in the hall: the name is in the lang file, the value is shown under the statue (any language). */
    private record HubBoard(String key, Material hand, boolean ascending, ToLongFunction<PlayerData> metric, java.util.function.Function<PlayerData, String> value) {}

    private static final List<HubBoard> HUB = List.of(
            new HubBoard("lb.level", Material.EXPERIENCE_BOTTLE, false, d -> d.level * 1_000_000L + d.levelXp, d -> "<green>Lvl " + d.level),
            new HubBoard("lb.bubble", Material.HEART_OF_THE_SEA, false, BubbleTop::levelScore, d -> "<light_purple>Lvl " + d.bubbleLevel),
            new HubBoard("lb.pk_easy", Material.FEATHER, true, d -> d.pkEasyBest, d -> "<aqua>" + time(d.pkEasyBest)),
            new HubBoard("lb.pk_hard", Material.LEATHER_BOOTS, true, d -> d.pkHardBest, d -> "<aqua>" + time(d.pkHardBest)),
            new HubBoard("lb.bw", Material.RED_BED, false, d -> d.bwWins, d -> "<yellow>" + d.bwWins + " ✔"),
            new HubBoard("lb.dis", Material.TNT, false, d -> d.disSurvived, d -> "<dark_red>" + d.disSurvived + " ✔"),
            new HubBoard("lb.bb", Material.BRICKS, false, d -> d.bbWins, d -> "<light_purple>" + d.bbWins + " ✔"),
            new HubBoard("lb.pvp", Material.DIAMOND_SWORD, false, d -> d.duelWins, d -> "<red>" + d.duelWins + " ✔"),
            new HubBoard("lb.ranked", Material.NETHERITE_SWORD, false, d -> d.duelRankedWins, d -> "<gold>" + d.duelRankedWins + " ✔"),
            new HubBoard("lb.fish", Material.FISHING_ROD, false, d -> d.bestFishCm, d -> "<aqua>" + d.bestFishCm + " cm"));

    /** The podium under the TOP letters (hub-local x, z, standing height): 1st in the middle, 2nd on its left as seen from the door. */
    private static final double[][] POD = {{0, HubPlaza.POD_Z, HubPlaza.HALL_FLOOR + 3}, {3, HubPlaza.POD_Z, HubPlaza.HALL_FLOOR + 2}, {-3, HubPlaza.POD_Z, HubPlaza.HALL_FLOOR + 2},
            {6, HubPlaza.POD_Z, HubPlaza.HALL_FLOOR + 1}, {-6, HubPlaza.POD_Z, HubPlaza.HALL_FLOOR + 1}};
    /** Where the board's name and the arrows are, in front of the podium. */
    private static final int HUB_SIGN_Z = HubPlaza.POD_Z - 3;
    private static final String[] HUB_PLACE = {"<gold><bold>#1", "<#c0c0c0><bold>#2", "<#cd7f32><bold>#3", "<gray><bold>#4", "<gray><bold>#5"};
    private static final String HUB_TAG = "rl_lb_hub";

    private Mannequin[][] hubStatues = new Mannequin[HUB.size()][5];
    private String[][] hubShown = new String[HUB.size()][5];
    private final List<Map<Language, TextDisplay>> hubTitles = new ArrayList<>();
    private final Map<UUID, Integer> choice = new java.util.HashMap<>();
    private final Map<Integer, Integer> arrows = new java.util.HashMap<>();

    private Location hub(double x, double y, double z, float yaw) {
        return new Location(w(), Hub.HX + x + 0.5, y, Hub.HZ + z + 0.5, yaw, 0f);
    }

    public Location hubFameSpot() {
        return hub(0, HubPlaza.HALL_FLOOR, HubPlaza.HALL_Z + 4, 0f);
    }

    void spawnHub() {
        World w = w();
        for (Entity e : w.getEntities()) if (e.getScoreboardTags().contains(HUB_TAG) || e.getScoreboardTags().contains(TAG)) e.remove();
        hubStatues = new Mannequin[HUB.size()][5];
        hubShown = new String[HUB.size()][5];
        hubTitles.clear();
        arrows.clear();
        // the board's name in front of the podium, one per board and language (each player sees theirs)
        for (HubBoard b : HUB) {
            Map<Language, TextDisplay> m = new EnumMap<>(Language.class);
            for (Language l : Language.values()) {
                TextDisplay td = w.spawn(hub(0, HubPlaza.HALL_FLOOR + 0.9, HUB_SIGN_Z, 180f), TextDisplay.class, d -> {
                    d.text(Text.mm("<gold>◀  " + Lang.t(l, b.key()) + "  <gold>▶\n" + Lang.t(l, "lb.hub.hint")));
                    d.setBillboard(Display.Billboard.VERTICAL);
                    d.setShadowed(true);
                    d.setLineWidth(240);
                    d.setBackgroundColor(Color.fromARGB(150, 10, 10, 14));
                    d.setPersistent(false);
                    d.setVisibleByDefault(false);
                    d.addScoreboardTag(HUB_TAG);
                    d.setTransformation(new Transformation(new Vector3f(), new AxisAngle4f(), new Vector3f(0.9f, 0.9f, 0.9f), new AxisAngle4f()));
                });
                m.put(l, td);
            }
            hubTitles.add(m);
        }
        // the two arrows: big arrow items you click (left = previous, right = next)
        for (int dir : new int[]{-1, 1}) {
            Location at = hub(-dir * 3, HubPlaza.HALL_FLOOR + 1.1, HUB_SIGN_Z, 180f);
            w.spawn(at, org.bukkit.entity.ItemDisplay.class, d -> {
                d.setItemStack(new ItemStack(Material.SPECTRAL_ARROW));
                d.setBillboard(Display.Billboard.VERTICAL);
                d.setPersistent(false);
                d.addScoreboardTag(HUB_TAG);
                d.setGlowing(true);
                d.setGlowColorOverride(Color.fromRGB(0xFFD36A));
                // the arrow item points up-right: turn it to point left or right
                float angle = (float) Math.toRadians(dir < 0 ? 135 : -45);
                d.setTransformation(new Transformation(new Vector3f(), new AxisAngle4f(angle, 0, 0, 1), new Vector3f(0.9f, 0.9f, 0.9f), new AxisAngle4f()));
            });
            org.bukkit.entity.Interaction hit = w.spawn(at.clone().add(0, -0.6, 0), org.bukkit.entity.Interaction.class, i -> {
                i.setInteractionWidth(1.2f);
                i.setInteractionHeight(1.2f);
                i.setResponsive(true);
                i.setPersistent(false);
                i.addScoreboardTag(HUB_TAG);
            });
            arrows.put(hit.getEntityId(), dir);
        }
        refreshHub();
    }

    private List<Row> hubTop(HubBoard b, int n) {
        List<Row> rows = new ArrayList<>();
        for (PlayerData d : plugin.dataStore().all().values()) {
            if (d.name == null || d.name.isEmpty() || b.metric().applyAsLong(d) <= 0) continue;
            if (b.key().equals("lb.level") && d.level <= 1 && d.levelXp == 0) continue;
            rows.add(new Row(d.name, d));
        }
        Comparator<Row> c = Comparator.comparingLong(r -> b.metric().applyAsLong(r.data()));
        rows.sort(b.ascending() ? c : c.reversed());
        return rows.size() > n ? rows.subList(0, n) : rows;
    }

    public void refreshHub() {
        if (hubTitles.isEmpty()) return;
        for (int i = 0; i < HUB.size(); i++) {
            List<Row> rows = hubTop(HUB.get(i), 5);
            for (int place = 0; place < 5; place++) hubStatue(i, place, place < rows.size() ? rows.get(place) : null);
        }
        for (Player p : w().getPlayers()) applyHub(p);
    }

    private void hubStatue(int i, int place, Row row) {
        Mannequin m = hubStatues[i][place];
        String name = row == null ? null : row.name();
        HubBoard b = HUB.get(i);
        if (name == null && hubShown[i][place] != null && m != null) {
            // the player dropped off the board: start over with a plain statue (default skin)
            m.remove();
            m = null;
            hubShown[i][place] = null;
        }
        if (m == null || !m.isValid()) {
            double[] s = POD[place];
            m = w().spawn(hub(s[0], s[2], s[1], 180f), Mannequin.class, e -> {
                e.setImmovable(true);
                e.setAI(false);
                e.setSilent(true);
                e.setInvulnerable(true);
                e.setCollidable(false);
                e.setPersistent(false);
                e.setDescription(null);
                e.setVisibleByDefault(false);
                e.addScoreboardTag(HUB_TAG);
                var scale = e.getAttribute(Attribute.SCALE);
                if (scale != null) scale.setBaseValue(place == 0 ? 1.2 : 1);
                e.getEquipment().setItemInMainHand(new ItemStack(b.hand()));
                if (place == 0) e.getEquipment().setHelmet(new ItemStack(Material.GOLDEN_HELMET));
            });
            hubStatues[i][place] = m;
        }
        Mannequin statue = m;
        statue.setCustomNameVisible(true);
        if (name == null) {
            // nobody has this place yet: a plain grey statue keeps the pillar from standing empty
            statue.customName(Text.mm(HUB_PLACE[place] + "</bold> <dark_gray>???"));
            return;
        }
        statue.customName(Text.mm(HUB_PLACE[place] + "</bold> <white>" + name + " <dark_gray>· " + b.value().apply(row.data())));
        if (name.equals(hubShown[i][place])) return;
        hubShown[i][place] = name;
        dress(statue, name, () -> name.equals(hubShown[i][place]));
    }

    /** Puts this player's skin on a statue once it is known, if the statue is still theirs by then. */
    public void dress(Mannequin statue, String name, java.util.function.BooleanSupplier still) {
        skinOf(name).thenAccept(skin -> Bukkit.getScheduler().runTask(plugin, () -> {
            if (!statue.isValid() || !still.getAsBoolean()) return;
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

    /**
     * The skin a statue wears: what the player wears right now when online, else the skin they picked with
     * /skin, else the Mojang skin of their name (warez names without one keep the default look).
     */
    java.util.concurrent.CompletableFuture<Disguise.Skin> skinOf(String name) {
        Player online = Bukkit.getPlayerExact(name);
        // (not while they go by another name: the statue says who it is)
        if (online != null && plugin.data(online).nick == null) for (ProfileProperty pp : online.getPlayerProfile().getProperties())
            if (pp.getName().equals("textures") && pp.getSignature() != null)
                return java.util.concurrent.CompletableFuture.completedFuture(new Disguise.Skin(pp.getValue(), pp.getSignature()));
        String skin = name;
        for (PlayerData d : plugin.dataStore().all().values())
            if (name.equalsIgnoreCase(d.name)) {
                if (d.skin != null && !d.skin.startsWith("npc:")) skin = d.skin;
                break;
            }
        return plugin.disguise().fetch(skin);
    }

    /** Shows this player the board they picked (in their language) and hides the others. */
    public void applyHub(Player p) {
        if (hubTitles.isEmpty() || !p.getWorld().equals(w())) return;
        int pick = choice.getOrDefault(p.getUniqueId(), 0);
        Language mine = Lang.of(p);
        for (int i = 0; i < HUB.size(); i++) {
            for (Mannequin m : hubStatues[i]) if (m != null && m.isValid()) {
                if (i == pick) p.showEntity(plugin, m);
                else p.hideEntity(plugin, m);
            }
            for (var en : hubTitles.get(i).entrySet()) {
                if (i == pick && en.getKey() == mine) p.showEntity(plugin, en.getValue());
                else p.hideEntity(plugin, en.getValue());
            }
        }
    }

    @org.bukkit.event.EventHandler
    public void onWorld(org.bukkit.event.player.PlayerChangedWorldEvent e) {
        Player p = e.getPlayer();
        Bukkit.getScheduler().runTaskLater(plugin, () -> { if (p.isOnline()) applyHub(p); }, 5L);
    }

    @org.bukkit.event.EventHandler
    public void onArrow(org.bukkit.event.player.PlayerInteractEntityEvent e) {
        Integer dir = arrows.get(e.getRightClicked().getEntityId());
        if (dir == null) return;
        e.setCancelled(true);
        turn(e.getPlayer(), dir);
    }

    @org.bukkit.event.EventHandler
    public void onArrowHit(org.bukkit.event.entity.EntityDamageByEntityEvent e) {
        Integer dir = arrows.get(e.getEntity().getEntityId());
        if (dir == null || !(e.getDamager() instanceof Player p)) return;
        e.setCancelled(true);
        turn(p, dir);
    }

    private void turn(Player p, int dir) {
        int pick = Math.floorMod(choice.getOrDefault(p.getUniqueId(), 0) + dir, HUB.size());
        choice.put(p.getUniqueId(), pick);
        applyHub(p);
        Sfx.play(p, Sfx.CLICK);
        p.sendActionBar(Text.mm(Lang.t(p, HUB.get(pick).key()).replace("\n", " <dark_gray>- ")));
    }

    /** The little statue on podium {@code place} of board {@code i}; changes skin when the player changes. */
    private void statue(int i, int place, String name) {
        Mannequin m = statues[i][place];
        if (name == null) {
            if (m != null) m.remove();
            statues[i][place] = null;
            shown[i][place] = null;
            return;
        }
        if (m != null && m.isValid() && name.equals(shown[i][place])) return;
        if (m == null || !m.isValid()) {
            // 1st stands on the gold block (2 high), 2nd on iron (left), 3rd on the copper slab (right)
            double y = LobbyBuilder.Y + (place == 0 ? 3 : place == 1 ? 2 : 1.5);
            double z = Z[i] + 0.5 + (place == 1 ? -1 : place == 2 ? 1 : 0);
            Board b = BOARDS.get(i);
            m = w().spawn(new Location(w(), X + 0.5, y, z, 90f, 0f), Mannequin.class, e -> {
                e.setImmovable(true);
                e.setAI(false);
                e.setSilent(true);
                e.setInvulnerable(true);
                e.setCollidable(false);
                e.setPersistent(false);
                e.setDescription(null);
                e.addScoreboardTag(TAG);
                var scale = e.getAttribute(Attribute.SCALE);
                if (scale != null) scale.setBaseValue(place == 0 ? 0.7 : 0.6);
                e.getEquipment().setItemInMainHand(new ItemStack(b.hand()));
                if (place == 0) e.getEquipment().setHelmet(new ItemStack(Material.GOLDEN_HELMET));
            });
            statues[i][place] = m;
        }
        shown[i][place] = name;
        Mannequin statue = m;
        statue.customName(Text.mm(PLACE[place] + "</bold> <white>" + name));
        statue.setCustomNameVisible(true);
        skinOf(name).thenAccept(skin -> Bukkit.getScheduler().runTask(plugin, () -> {
            if (!statue.isValid() || !name.equals(shown[i][place])) return;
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
}
