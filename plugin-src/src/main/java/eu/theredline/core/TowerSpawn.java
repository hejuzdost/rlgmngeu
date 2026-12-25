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
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Mannequin;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.inventory.ItemStack;
import org.bukkit.profile.PlayerTextures;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;
import java.util.function.Consumer;

/**
 * The spawn of Roguelike Tower: one walled yard at the foot of the tower ({@link TowerYard} draws the blocks), made so
 * that whoever arrives understands it at a glance. Straight on is the gate and the Gatekeeper (start a run), left the
 * Forge Master in his smithy (permanent upgrades for shards), right the Archivist in the hall of records (stats, the
 * three boards), beside the arrival the Guide (the tutorial again) and three lines that say how it works. A big model
 * turns over each of them, so they are told apart from afar. Today's best three stand on the stand by the tower.
 */
final class TowerSpawn {

    /** Version 4: the walled yard. */
    private static final int VERSION = 4, Y = TowerYard.Y, OX = TowerYard.OX, OZ = TowerYard.OZ;
    private static final int TX = TowerYard.TX, TZ = TowerYard.TZ, TR_OUT = TowerYard.TR_OUT, TR_IN = TowerYard.TR_IN, TOWER_TOP = TowerYard.TOWER_TOP;
    private static final String HOLO = "tower_holo", NPC = "tower_npc";

    private final RedlineCore plugin;
    private final TowerGame game;
    private final World w;
    private final Map<Language, List<TextDisplay>> holos = new EnumMap<>(Language.class);
    private final Map<UUID, Consumer<Player>> actions = new HashMap<>();
    private final Mannequin[] statues = new Mannequin[3];
    private final String[] statueNames = new String[3];
    private TextDisplay[][] boards;
    /** The signs over the people and the things standing about. */
    private final TowerProps.View view = new TowerProps.View(NPC);
    private long tick;

    TowerSpawn(RedlineCore plugin, TowerGame game, World w) {
        this.plugin = plugin;
        this.game = game;
        this.w = w;
        for (Language l : Language.values()) holos.put(l, new ArrayList<>());
        for (int cx = (OX - 50) >> 4; cx <= (OX + 50) >> 4; cx++)
            for (int cz = (TZ - 30) >> 4; cz <= (OZ + 45) >> 4; cz++) w.addPluginChunkTicket(cx, cz, plugin);
    }

    Location arrival() {
        return new Location(w, OX + 0.5, Y + 1, OZ + 16.5, 180f, -6f);
    }

    /** Where the tutorial's camera circles. */
    Location centre() {
        return new Location(w, OX + 0.5, Y + 1, OZ + 2.5);
    }

    Location towerBase() {
        return new Location(w, TX + 0.5, Y + 1, TZ + 0.5);
    }

    Location forge() {
        return new Location(w, OX - 18.5, Y + 1, OZ + 2.5);
    }

    Location records() {
        return new Location(w, OX + 19.5, Y + 1, OZ + 2.5);
    }

    Location gate() {
        return new Location(w, TX + 0.5, Y + 2, TZ + TR_OUT + 1.5);
    }

    int top() {
        return TOWER_TOP;
    }

    /** Standing in the tower's doorway. */
    boolean inGate(Location l) {
        return l.getWorld() == w && Math.abs(l.getX() - TX - 0.5) < 3 && l.getZ() > TZ + TR_IN - 2.5 && l.getZ() < TZ + TR_OUT + 1.2 && l.getY() < Y + 8;
    }

    /** One of the spawn's people was clicked. */
    boolean npc(Player p, Entity e) {
        Consumer<Player> a = actions.get(e.getUniqueId());
        if (a == null) return false;
        Sfx.play(p, Sfx.CLICK, 0.5f, 1f);
        a.accept(p);
        return true;
    }

    // ================================================================ building

    void build(TowerBuild.Queue q) {
        if (Worlds.needsBuild(plugin, w, "tower_spawn", VERSION)) rebuild(q);
        else people();
        Bukkit.getScheduler().runTaskTimer(plugin, this::refresh, 100L, 20L * 30);
        Bukkit.getScheduler().runTaskTimer(plugin, this::ambience, 40L, 4L);
        Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            if (!w.getPlayers().isEmpty()) view.tick(tick++);
        }, 40L, 1L);
    }

    void rebuild(TowerBuild.Queue q) {
        Map<Long, BlockData> b = TowerYard.draw();
        clearOld(b);
        plugin.getLogger().info("Building the Roguelike Tower spawn (" + b.size() + " blocks)...");
        q.add(b, () -> {
            plugin.getLogger().info("Built the Roguelike Tower spawn");
            people();
        });
    }

    /** Whatever an older spawn left where the new one has nothing goes (the older tower stood further north). */
    private void clearOld(Map<Long, BlockData> b) {
        BlockData air = Material.AIR.createBlockData();
        int x0 = OX - 62, x1 = OX + 62, z0 = OZ - 76, z1 = OZ + 50, y0 = Y - 32, y1 = Math.min(w.getMaxHeight() - 1, TOWER_TOP + 50);
        List<Long> stale = new ArrayList<>();
        for (int cx = x0 >> 4; cx <= x1 >> 4; cx++)
            for (int cz = z0 >> 4; cz <= z1 >> 4; cz++) {
                org.bukkit.ChunkSnapshot s = w.getChunkAt(cx, cz).getChunkSnapshot(false, false, false);
                for (int lx = 0; lx < 16; lx++)
                    for (int lz = 0; lz < 16; lz++)
                        for (int y = y0; y <= y1; y++) {
                            if (s.getBlockType(lx, y, lz).isAir()) continue;
                            long k = TowerBuild.key(cx * 16 + lx, y, cz * 16 + lz);
                            if (!b.containsKey(k)) stale.add(k);
                        }
            }
        for (long k : stale) b.put(k, air);
    }

    // ================================================================ the people, the boards, the statues

    private Mannequin person(Location at, String skin, Material hand, String nameCs, String nameEn, String subCs, String subEn, Consumer<Player> action) {
        Mannequin m = w.spawn(at, Mannequin.class, e -> {
            e.setProfile(ResolvableProfile.resolvableProfile().skinPatch(s -> s.body(Key.key("rlgmng", "entity/npc/" + skin)).model(PlayerTextures.SkinModel.CLASSIC)).build());
            e.setImmovable(true);
            e.setAI(false);
            e.setSilent(true);
            e.setInvulnerable(true);
            e.setCollidable(false);
            e.setPersistent(false);
            e.setDescription(null);
            e.addScoreboardTag(NPC);
            if (hand != null) e.getEquipment().setItemInMainHand(new ItemStack(hand));
        });
        if (action != null) actions.put(m.getUniqueId(), action);
        for (Language l : Language.values()) {
            boolean c = l == Language.CS;
            holo(at.clone().add(0, 2.35, 0), l, 160, 0.9f).text(Text.mm((c ? nameCs : nameEn) + (subCs == null ? "" : "\n" + (c ? subCs : subEn))));
        }
        return m;
    }

    /** A board that hangs on a wall and looks one way. */
    private TextDisplay board(double x, double y, double z, float yaw, Language l, float scale) {
        TextDisplay d = holo(new Location(w, OX + x, Y + y, OZ + z), l, 200, scale);
        d.setBillboard(Display.Billboard.FIXED);
        d.setRotation(yaw, 0);
        return d;
    }

    private TextDisplay holo(Location at, Language l, int width, float scale) {
        TextDisplay d = w.spawn(at, TextDisplay.class, x -> {
            x.setPersistent(false);
            x.setVisibleByDefault(false);
            x.setBillboard(Display.Billboard.CENTER);
            x.setShadowed(true);
            x.setLineWidth(width);
            x.setBackgroundColor(Color.fromARGB(110, 10, 8, 12));
            x.addScoreboardTag(HOLO);
            x.setTransformation(new org.bukkit.util.Transformation(new org.joml.Vector3f(), new org.joml.AxisAngle4f(), new org.joml.Vector3f(scale, scale, scale), new org.joml.AxisAngle4f()));
        });
        holos.get(l).add(d);
        return d;
    }

    /** The people, the signs and the boards (not saved: made again on every start). */
    private void people() {
        for (Entity e : w.getEntities()) if (e.getScoreboardTags().contains(HOLO) || e.getScoreboardTags().contains(NPC)) e.remove();
        for (List<TextDisplay> l : holos.values()) l.clear();
        actions.clear();
        java.util.Arrays.fill(statues, null);
        java.util.Arrays.fill(statueNames, null);
        view.clear();
        person(new Location(w, OX - 4.5, Y + 1, OZ - 9.5, -20f, 0), "tw_keeper", Material.NETHER_STAR, "<gradient:#ff3b3b:#ffb03b><bold>Strážce brány", "<gradient:#ff3b3b:#ffb03b><bold>The Gatekeeper",
                "<white>Začít run", "<white>Start a run", game::startMenu);
        person(new Location(w, OX - 12.5, Y + 1, OZ + 2.5, -90f, 0), "tw_smith", Material.AMETHYST_SHARD, "<gold><bold>Mistr kovář", "<gold><bold>The Forge Master",
                "<white>Trvalá vylepšení za <aqua>⬢ střepy", "<white>Permanent upgrades for <aqua>⬢ shards", game::perkMenu);
        person(new Location(w, OX + 13.5, Y + 1, OZ + 2.5, 90f, 0), "tw_scribe", Material.WRITABLE_BOOK, "<aqua><bold>Archivář", "<aqua><bold>The Archivist",
                "<white>Statistiky a žebříčky", "<white>Stats and leaderboards", p -> game.recordsMenu(p));
        person(new Location(w, OX + 3.9, Y + 1, OZ + 10.5, 150f, 0), "tw_guide", Material.MAP, "<green><bold>Průvodce", "<green><bold>The Guide",
                "<white>Jak se hraje?", "<white>How to play?", game::guide);
        // adventurers resting by the fire, one hitting the dummies: life, nothing to click
        String[][] idle = {{"tw_archer", "-15.5", "17.5", "-150"}, {"tw_brawler", "-11.5", "16.5", "110"}, {"tw_duelist", "14.5", "16.5", "180"}, {"tw_alchemist", "-6.5", "-7.5", "60"}};
        for (String[] s : idle) {
            Location at = new Location(w, OX + Double.parseDouble(s[1]), Y + 1, OZ + Double.parseDouble(s[2]), Float.parseFloat(s[3]), 0);
            Mannequin m = w.spawn(at, Mannequin.class, e -> {
                e.setProfile(ResolvableProfile.resolvableProfile().skinPatch(sp -> sp.body(Key.key("rlgmng", "entity/npc/" + s[0])).model(PlayerTextures.SkinModel.CLASSIC)).build());
                e.setImmovable(true);
                e.setAI(false);
                e.setSilent(true);
                e.setInvulnerable(true);
                e.setPersistent(false);
                e.setDescription(null);
                e.addScoreboardTag(NPC);
                if (s[0].equals("tw_duelist")) e.getEquipment().setItemInMainHand(new ItemStack(Material.IRON_SWORD));
            });
            m.setCustomNameVisible(false);
        }
        Location origin = new Location(w, OX, Y, OZ);
        for (TowerProps.Prop p : TowerYard.props()) view.add(w, origin, p);
        for (Language l : Language.values()) {
            boolean c = l == Language.CS;
            holo(new Location(w, TX + 0.5, Y + 14.6, TZ + TR_OUT + 2.6), l, 260, 1.8f).text(Text.mm("<gradient:#ff3b3b:#ffb03b><bold>" + PackIcons.title("ROGUELIKE TOWER") + "</bold></gradient>\n"
                    + (c ? "<white>25 pater · 5 bossů" : "<white>25 floors · 5 bosses")));
            holo(new Location(w, TX + 0.5, Y + 3.2, TZ + TR_OUT + 1.6), l, 200, 1.1f).text(Text.mm(c ? "<gold><bold>▲ VSTUP DO VĚŽE</bold>\n<white>Projdi branou" : "<gold><bold>▲ ENTER THE TOWER</bold>\n<white>Walk through the gate"));
            // how it all works, in three lines, right where one arrives
            holo(new Location(w, OX - 3.6, Y + 2.1, OZ + 10.5), l, 260, 0.8f).text(Text.mm(c
                    ? "<gradient:#ff3b3b:#ffb03b><bold>JAK NA TO</bold></gradient>\n<gold>1. <white>Rovně k věži: <gold>začni run\n<gold>2. <white>Každé patro: <green>vyber si vylepšení\n<gold>3. <white>Vlevo u kováře: <aqua>utrať ⬢ střepy"
                    : "<gradient:#ff3b3b:#ffb03b><bold>HOW IT WORKS</bold></gradient>\n<gold>1. <white>Straight on: <gold>start a run\n<gold>2. <white>Every floor: <green>pick an upgrade\n<gold>3. <white>Left, at the smithy: <aqua>spend ⬢ shards"));
            holo(new Location(w, OX + 11.5, Y + 6.6, OZ - 8.5), l, 200, 1f).text(Text.mm(c ? "<gold><bold>DNEŠNÍ NEJLEPŠÍ" : "<gold><bold>TODAY'S BEST"));
            int li = l.ordinal();
            if (boards == null) boards = new TextDisplay[Language.values().length][3];
            // (the way in and the red carpet lead to today's one)
            boards[li][0] = board(21.9, 1.9, 6.4, 90f, l, 0.8f);
            boards[li][1] = board(21.9, 1.9, 2.5, 90f, l, 0.9f);
            boards[li][2] = board(21.9, 1.9, -1.4, 90f, l, 0.8f);
        }
        refresh();
        for (Player p : w.getPlayers()) show(p);
    }

    void refresh() {
        if (boards == null) return;
        for (Language l : Language.values()) {
            boolean c = l == Language.CS;
            TextDisplay[] bs = boards[l.ordinal()];
            text(bs[0], c ? "<yellow><bold>TENTO TÝDEN" : "<yellow><bold>THIS WEEK", game.data.top(true, 8));
            text(bs[1], c ? "<gold><bold>DNES</bold> <gray>Denní výzva" : "<gold><bold>TODAY</bold> <gray>Daily", game.data.top(false, 8));
            text(bs[2], c ? "<aqua><bold>NAVŽDY</bold> <gray>Volný výstup" : "<aqua><bold>ALL TIME</bold> <gray>Free Climb", game.data.topFree(8));
        }
        // statues of today's best three, in their own skins
        List<Map.Entry<UUID, Long>> top = game.data.top(false, 3);
        for (int i = 0; i < 3; i++) statue(i, i < top.size() ? game.data.name(top.get(i).getKey()) : null, i < top.size() ? TowerData.floorOf(top.get(i).getValue()) : 0);
    }

    private void statue(int place, String name, int floor) {
        Mannequin m = statues[place];
        if (m == null || !m.isValid()) {
            int[] s = TowerYard.STAND[place];
            Location at = new Location(w, OX + s[0] + 0.5, Y + s[2] + 1, OZ + s[1] + 0.5, 0f, 0);
            m = w.spawn(at, Mannequin.class, e -> {
                e.setImmovable(true);
                e.setAI(false);
                e.setSilent(true);
                e.setInvulnerable(true);
                e.setCollidable(false);
                e.setPersistent(false);
                e.setDescription(null);
                e.addScoreboardTag(NPC);
                var scale = e.getAttribute(Attribute.SCALE);
                if (scale != null) scale.setBaseValue(place == 0 ? 1.1 : 1.0);
                e.getEquipment().setItemInMainHand(new ItemStack(place == 0 ? Material.NETHER_STAR : Material.IRON_SWORD));
                if (place == 0) e.getEquipment().setHelmet(new ItemStack(Material.GOLDEN_HELMET));
            });
            statues[place] = m;
            statueNames[place] = null;
        }
        Mannequin st = m;
        String[] medal = {"<gold><bold>#1", "<#c0c0c0><bold>#2", "<#cd7f32><bold>#3"};
        st.setCustomNameVisible(true);
        if (name == null) {
            st.customName(Text.mm(medal[place] + "</bold> <dark_gray>???"));
            return;
        }
        st.customName(Text.mm(medal[place] + "</bold> <white>" + name + " <dark_gray>· <yellow>" + floor));
        if (name.equals(statueNames[place])) return;
        statueNames[place] = name;
        plugin.leaderboards().skinOf(name).thenAccept(skin -> Bukkit.getScheduler().runTask(plugin, () -> {
            if (!st.isValid() || !name.equals(statueNames[place])) return;
            // no known skin: a Mojang lookup for an offline name is only refused (HTTP 429 in the console)
            if (skin == null) {
                st.setProfile(io.papermc.paper.datacomponent.item.ResolvableProfile.resolvableProfile().skinPatch(sp -> sp.body(net.kyori.adventure.key.Key.key("minecraft", "entity/player/wide/steve"))).build());
                return;
            }
            PlayerProfile prof = Bukkit.createProfile(UUID.nameUUIDFromBytes(("towerstatue:" + name).getBytes()), name);
            prof.setProperty(new ProfileProperty("textures", skin.value(), skin.signature()));
            st.setProfile(ResolvableProfile.resolvableProfile(prof));
        }));
    }

    private void text(TextDisplay d, String title, List<Map.Entry<UUID, Long>> top) {
        if (d == null || !d.isValid()) return;
        StringBuilder sb = new StringBuilder(title);
        String[] medal = {"<gold>", "<#c0c0c0>", "<#cd7f32>"};
        for (int i = 0; i < 8; i++) {
            sb.append("\n").append(i < 3 ? medal[i] : "<gray>").append("#").append(i + 1).append(" ");
            if (i < top.size()) sb.append("<white>").append(game.data.name(top.get(i).getKey())).append(" <dark_gray>· <yellow>").append(TowerData.floorOf(top.get(i).getValue()))
                    .append(" <dark_gray>").append(Text.mmss((int) TowerData.secondsOf(top.get(i).getValue())));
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

    /** The gate shimmering, sparks from the smithy, fireflies by the trees, motes round the tower. */
    private void ambience() {
        if (w.getPlayers().isEmpty()) return;
        Random r = new Random();
        w.spawnParticle(Particle.REVERSE_PORTAL, new Location(w, TX + 0.5, Y + 3.5, TZ + TR_IN - 0.5), 18, 1.4, 1.8, 0.6, 0.02);
        w.spawnParticle(Particle.DUST, new Location(w, TX + 0.5, Y + 3.5, TZ + TR_OUT + 0.5), 6, 1.6, 2, 0.2, 0, new Particle.DustOptions(Color.fromRGB(200, 60, 50), 1.0f));
        for (int i = 0; i < 3; i++) w.spawnParticle(Particle.FIREFLY, OX + r.nextInt(60) - 30 + 0.5, Y + 1.5 + r.nextDouble() * 2, OZ + r.nextInt(44) - 14 + 0.5, 1, 0.3, 0.3, 0.3, 0);
        // the smith at work
        if (r.nextInt(5) == 0) w.spawnParticle(Particle.LAVA, new Location(w, OX - 18.5, Y + 2.1, OZ + 0.5 + (r.nextBoolean() ? 0 : 4)), 2, 0.1, 0.1, 0.1, 0);
        w.spawnParticle(Particle.SMALL_FLAME, new Location(w, OX - 21.3, Y + 2.6, OZ + 2.5), 2, 0.1, 0.2, 0.3, 0.005);
        // motes rising round the tower
        w.spawnParticle(Particle.END_ROD, new Location(w, TX + 0.5, Y + 30 + r.nextInt(90), TZ + 0.5), 2, 15, 3, 15, 0.01);
    }
}
