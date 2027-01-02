package eu.theredline.core.dis;

import eu.theredline.core.Disguise;
import eu.theredline.core.Lang;
import eu.theredline.core.PlayerData;
import eu.theredline.core.RedlineCore;
import eu.theredline.core.Text;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.attribute.Attribute;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Mannequin;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.inventory.ItemStack;
import org.bukkit.util.Transformation;
import org.joml.AxisAngle4f;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.ToLongFunction;

/**
 * Everything that hangs and stands in the lobby of Katastrofy ({@link DisLobby}) besides its blocks: on the west board
 * the best of all players, on the east one what is going on right now, over the four stands their names and turning
 * models, on the podium the three highest levels. Texts are there once per language, everybody sees their own.
 */
final class DisBoards {
    private static final int ROWS = 10, HERE = 9;
    /** A line of spaces (4 pixels each): it makes every list equally wide, so its left and right edge stay where they are. */
    private static final int WIDE = 140;
    private static final String EDGE = " ".repeat(WIDE / 4);
    private static final float SIZE = 1.4f, RECORD_SIZE = 0.8f;
    private static final long RANKS_EVERY_MS = 30_000;
    private static final String[] PLACE = {"<gold>", "<#d8d8d8>", "<#cd7f32>"};
    /** Over the stands: an item, or a model of the pack, and its size. */
    private static final Object[] SHOWN = {Material.ENCHANTED_BOOK, "dis_medkit", "hub_trophy", "hub_comet"};
    private static final float[] SHOWN_SIZE = {1f, 1f, 1.1f, 1.1f};

    private final RedlineCore plugin;
    private final Disasters g;
    private final Map<String, TextDisplay> texts = new HashMap<>();
    private final Map<String, String> written = new HashMap<>();
    private final ItemDisplay[] models = new ItemDisplay[SHOWN.length];
    /** On the wall behind the counter of the gear: what is sold there. */
    private static final Object[] GOODS = {"dis_umbrella", Material.LEATHER_HELMET, Material.FEATHER, "dis_balloon"};
    private final ItemDisplay[] goods = new ItemDisplay[GOODS.length];
    private final Mannequin[] statues = new Mannequin[3];
    private final String[] worn = new String[3];
    private List<PlayerData> bySurvived = List.of(), byStreak = List.of(), byLevel = List.of(), byCoins = List.of(), byKinds = List.of(), byGames = List.of();
    private long rankedAt;
    private int turn;

    DisBoards(RedlineCore plugin, Disasters g) {
        this.plugin = plugin;
        this.g = g;
    }

    /** A round is over: the lists are worked out again the next time. */
    void ranksChanged() {
        rankedAt = 0;
    }

    void clear() {
        texts.values().forEach(Entity::remove);
        texts.clear();
        written.clear();
        for (int i = 0; i < models.length; i++) {
            if (models[i] != null) models[i].remove();
            models[i] = null;
        }
        for (int i = 0; i < goods.length; i++) {
            if (goods[i] != null) goods[i].remove();
            goods[i] = null;
        }
        for (int i = 0; i < statues.length; i++) {
            if (statues[i] != null) statues[i].remove();
            statues[i] = null;
            worn[i] = null;
        }
    }

    /** Every second. */
    void show() {
        rank();
        for (Lang.Language l : Lang.Language.values()) {
            best(l);
            now(l);
            hall(l);
            records(l);
        }
        podium();
        models();
        for (Player p : g.onlinePlayers()) {
            String mine = Lang.of(p) + ":";
            for (var e : texts.entrySet()) {
                if (e.getKey().startsWith(mine)) p.showEntity(plugin, e.getValue());
                else p.hideEntity(plugin, e.getValue());
            }
        }
    }

    // ---------------------------------------------------------------- the lists

    private void rank() {
        long now = System.currentTimeMillis();
        if (now - rankedAt < RANKS_EVERY_MS) return;
        rankedAt = now;
        bySurvived = top(d -> d.disSurvived, ROWS);
        byStreak = top(d -> d.disBestStreak, ROWS);
        byLevel = top(d -> d.disXp, ROWS);
        byCoins = top(d -> d.disCoins, ROWS);
        byKinds = top(d -> d.disKinds.size(), ROWS);
        byGames = top(d -> d.disGames, ROWS);
    }

    private List<PlayerData> top(ToLongFunction<PlayerData> by, int n) {
        List<PlayerData> l = new ArrayList<>();
        for (PlayerData d : plugin.dataStore().all().values()) if (d.name != null && !d.name.isEmpty() && by.applyAsLong(d) > 0) l.add(d);
        l.sort((a, b) -> Long.compare(by.applyAsLong(b), by.applyAsLong(a)));
        return l.size() > n ? new ArrayList<>(l.subList(0, n)) : l;
    }

    /** West: looking at it, south is on the left. */
    private void best(Lang.Language l) {
        ranking(l, "survived", board(-1, 72.15, ROWS), SIZE, bySurvived, d -> d.disSurvived);
        ranking(l, "streak", board(-1, 66.85, ROWS), SIZE, byStreak, d -> d.disBestStreak);
    }

    /** The smaller lists in the room under the dome. */
    private void records(Lang.Language l) {
        for (int i = 0; i < DisLobby.RECORDS.length; i++) {
            double[] r = DisLobby.RECORDS[i];
            Location at = new Location(g.world(), r[0], r[1], r[2], (float) r[3], 0);
            switch (i) {
                case 0 -> ranking(l, "level", at, RECORD_SIZE, byLevel, DisPerks::level);
                case 1 -> ranking(l, "kinds", at, RECORD_SIZE, byKinds, d -> d.disKinds.size());
                case 2 -> ranking(l, "coins", at, RECORD_SIZE, byCoins, d -> d.disCoins);
                default -> ranking(l, "games", at, RECORD_SIZE, byGames, d -> d.disGames);
            }
        }
    }

    private void ranking(Lang.Language l, String what, Location at, float size, List<PlayerData> top, ToLongFunction<PlayerData> value) {
        List<String> left = new ArrayList<>(), right = new ArrayList<>();
        for (int i = 0; i < top.size(); i++) {
            String c = i < 3 ? PLACE[i] : "<gray>";
            left.add(c + (i + 1) + ". " + (i < 3 ? "" : "<white>") + top.get(i).name);
            right.add((i < 3 ? c : "<white>") + Text.fmt(value.applyAsLong(top.get(i))));
        }
        if (top.isEmpty()) left.add(Lang.t(l, "lb.empty"));
        list(l, what, at, size, Lang.t(l, "dis.hall." + what), left, right, ROWS);
    }

    /** East: looking at it, north is on the left. What is going on, and who is still in it (or made it the last time). */
    private void now(Lang.Language l) {
        List<String> left = new ArrayList<>(), right = new ArrayList<>();
        boolean runs = g.roundRuns();
        line(left, right, Lang.t(l, "dis.hall.round"), "<white>" + g.round());
        line(left, right, Lang.t(l, "dis.hall.map"), "<white>" + cut(g.mapName(l)));
        List<String> kinds = g.nowKinds(l);
        for (int i = 0; i < kinds.size(); i++) line(left, right, i == 0 ? Lang.t(l, "dis.hall.kind") : "", "<#ff9096>" + kinds.get(i));
        if (!runs) {
            String ordered = g.ordered(l);
            line(left, right, Lang.t(l, "dis.hall.next"), ordered == null ? Lang.t(l, "dis.hall.drawn") : "<gold>" + ordered);
        }
        line(left, right, "", "");
        line(left, right, Lang.t(l, g.raging() ? "dis.hall.ends" : runs ? "dis.hall.comes" : "dis.hall.starts"), "<yellow>" + g.secondsLeft() + " s");
        list(l, "now", board(1, 66.85, HERE), SIZE, Lang.t(l, "dis.hall.now"), left, right, HERE);

        left = new ArrayList<>();
        right = new ArrayList<>();
        int all;
        if (runs) {
            List<Player> alive = g.aliveOnline();
            all = alive.size();
            for (Player p : alive.subList(0, Math.min(HERE - 1, all))) line(left, right, "<white>" + Disguise.shown(p), "<red>" + (int) Math.ceil((p.getHealth() + p.getAbsorptionAmount()) / 2) + " ❤");
        } else {
            List<String> made = g.lastSurvivors();
            all = made.size();
            for (String n : made.subList(0, Math.min(HERE - 1, all))) line(left, right, "<green>" + n, "<green>✔");
            if (all == 0) line(left, right, Lang.t(l, "dis.score.nobody"), "");
        }
        if (all > HERE - 1) line(left, right, "<gray>+" + (all - HERE + 1), "");
        list(l, "who", board(1, 72.15, HERE), SIZE, runs ? Lang.t(l, "dis.hall.alive", all, g.playing()) : Lang.t(l, "dis.score.last"), left, right, HERE);
    }

    /** A map of the team can be called anything. */
    private static String cut(String s) {
        return s.length() > 18 ? s.substring(0, 17) + "…" : s;
    }

    private static void line(List<String> left, List<String> right, String a, String b) {
        left.add(a);
        right.add(b);
    }

    /** On the west (-1) or east (1) board: the face of the first is at the east side of its blocks, that of the second at their west side. */
    private Location board(int side, double z, int rows) {
        return new Location(g.world(), side < 0 ? -DisLobby.SCREEN_X + 1.04 : DisLobby.SCREEN_X - 0.04, DisLobby.SCREEN_Y0 + (rows == ROWS ? 1.2 : 1.35), z, side < 0 ? -90 : 90, 0);
    }

    /** A heading and its lines: one text on the left, one on the right, of the same width and height. */
    private void list(Lang.Language l, String id, Location at, float size, String head, List<String> left, List<String> right, int rows) {
        StringBuilder a = new StringBuilder(head).append("<reset>\n"), b = new StringBuilder("\n");
        for (int i = 0; i < rows; i++) {
            a.append("\n").append(i < left.size() ? left.get(i) : "").append("<reset>");
            b.append("\n").append(i < right.size() ? right.get(i) : "").append("<reset>");
        }
        a.append("\n").append(EDGE);
        b.append("\n").append(EDGE);
        text(l, id + ".left", at, size, TextDisplay.TextAlignment.LEFT, Display.Billboard.FIXED, a.toString());
        text(l, id + ".right", at, size, TextDisplay.TextAlignment.RIGHT, Display.Billboard.FIXED, b.toString());
    }

    // ---------------------------------------------------------------- the hall

    private void hall(Lang.Language l) {
        text(l, "title", new Location(g.world(), 0.5, DisLobby.T + 9.85, DisLobby.HALL_Z0 - 0.06, 180, 0), 5f, TextDisplay.TextAlignment.CENTER, Display.Billboard.FIXED, Lang.t(l, "dis.hall.title"));
        text(l, "records", new Location(g.world(), 0.5, DisLobby.T + 5.2, DisLobby.DOME_Z + 12.06, 0, 0), 2.3f, TextDisplay.TextAlignment.CENTER, Display.Billboard.FIXED, Lang.t(l, "dis.hall.records"));
        text(l, "podium", new Location(g.world(), 0.5, DisLobby.T + 7.5, DisLobby.PODIUM_Z + 1, 180, 0), 1.3f, TextDisplay.TextAlignment.CENTER, Display.Billboard.VERTICAL, Lang.t(l, "dis.hall.podium"));
        for (int i = 0; i < DisLobby.STANDS.length; i++) {
            // the name for everyone on the square, what to do right at the stand
            text(l, "name" + i, new Location(g.world(), DisLobby.STAND_X[i] + 0.5, DisLobby.NAME_Y, DisLobby.NAME_Z - 0.06, 180, 0), 2.6f, TextDisplay.TextAlignment.CENTER, Display.Billboard.FIXED, Lang.t(l, "dis.hall.name." + DisLobby.STANDS[i]));
            text(l, "stand" + i, new Location(g.world(), DisLobby.STAND_X[i] + 0.5, DisLobby.T + 4.9, DisLobby.STAND_Z - 0.4, 180, 0), 1.1f, TextDisplay.TextAlignment.CENTER, Display.Billboard.VERTICAL, Lang.t(l, "dis.stand." + DisLobby.STANDS[i]));
        }
        for (int side : new int[]{-1, 1})
            text(l, "way" + side, new Location(g.world(), side * 25 + 0.5, DisLobby.T + 5.1, DisLobby.HALL_Z0 - 0.5, 180, 0), 1.1f, TextDisplay.TextAlignment.CENTER, Display.Billboard.VERTICAL, Lang.t(l, "dis.hall.way"));
        for (int side : new int[]{-1, 1})
            text(l, "up" + side, new Location(g.world(), side * 21 + 0.5, DisLobby.T + 3.2, DisLobby.HALL_Z0 - 0.5, 180, 0), 1.4f, TextDisplay.TextAlignment.CENTER, Display.Billboard.VERTICAL, Lang.t(l, "dis.hall.up"));
    }

    private void text(Lang.Language l, String id, Location at, float size, TextDisplay.TextAlignment align, Display.Billboard turns, String s) {
        String key = l + ":" + id;
        TextDisplay d = texts.get(key);
        if (d == null || !d.isValid()) {
            if (d != null) d.remove();
            d = g.world().spawn(at, TextDisplay.class, t -> {
                t.setBillboard(turns);
                t.setAlignment(align);
                t.setPersistent(false);
                t.setVisibleByDefault(false);
                t.setLineWidth(400);
                t.setShadowed(true);
                // on a board or a wall of its own no background; what floats in front of something gets a dark one
                t.setBackgroundColor(Color.fromARGB(turns == Display.Billboard.FIXED ? 0 : 150, 10, 10, 14));
                t.setBrightness(new Display.Brightness(15, 15));
                t.setTransformation(new Transformation(new Vector3f(), new AxisAngle4f(), new Vector3f(size, size, size), new AxisAngle4f()));
                t.addScoreboardTag("dis_board");
            });
            texts.put(key, d);
            written.remove(key);
        }
        if (!s.equals(written.put(key, s))) d.text(Text.mm(s));
    }

    private ItemDisplay model(Object what, Location at, float size) {
        ItemStack it = new ItemStack(what instanceof Material m ? m : Material.PAPER);
        if (what instanceof String model) {
            var meta = it.getItemMeta();
            meta.setItemModel(new NamespacedKey("rlgmng", model));
            it.setItemMeta(meta);
        }
        return g.world().spawn(at, ItemDisplay.class, d -> {
            d.setItemStack(it);
            d.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.NONE);
            d.setPersistent(false);
            d.setBrightness(new Display.Brightness(15, 15));
            d.setTransformation(new Transformation(new Vector3f(), new AxisAngle4f(), new Vector3f(size, size, size), new AxisAngle4f()));
            d.addScoreboardTag("dis_board");
        });
    }

    /** The models over the stands turn slowly; the client draws the way between. */
    private void models() {
        if (++turn % 2 != 0) return;
        for (int i = 0; i < goods.length; i++) {
            if (goods[i] != null && goods[i].isValid()) continue;
            if (goods[i] != null) goods[i].remove();
            goods[i] = model(GOODS[i], new Location(g.world(), DisLobby.STAND_X[1] - 1.3 + i * 1.2, DisLobby.T + 4.6, DisLobby.STAND_Z + 4.5), 0.8f);
        }
        for (int i = 0; i < models.length; i++) {
            float size = SHOWN_SIZE[i];
            if (models[i] == null || !models[i].isValid()) {
                if (models[i] != null) models[i].remove();
                models[i] = model(SHOWN[i], new Location(g.world(), DisLobby.STAND_X[i] + 0.5, DisLobby.T + 3.75, DisLobby.STAND_Z + 0.5), size);
                continue;
            }
            models[i].setInterpolationDelay(0);
            models[i].setInterpolationDuration(40);
            models[i].setTransformation(new Transformation(new Vector3f(), new AxisAngle4f((float) (turn / 2 % 4 * Math.PI / 2), 0, 1, 0), new Vector3f(size, size, size), new AxisAngle4f()));
        }
    }

    /** The three highest levels in their own skins. */
    private void podium() {
        for (int i = 0; i < statues.length; i++) {
            PlayerData d = i < byLevel.size() ? byLevel.get(i) : null;
            String name = d == null ? null : d.name;
            Mannequin m = statues[i];
            if (m != null && m.isValid() && name == null && worn[i] != null) {
                // a place nobody has any more: a plain figure again
                m.remove();
                worn[i] = null;
            }
            if (m == null || !m.isValid()) {
                if (m != null) m.remove();
                int place = i;
                worn[i] = null;
                m = statues[i] = g.world().spawn(new Location(g.world(), DisLobby.PODIUM_X[i] + 0.5, DisLobby.PODIUM_Y[i], DisLobby.PODIUM_Z + 0.5, 180, 0), Mannequin.class, e -> {
                    e.setImmovable(true);
                    e.setAI(false);
                    e.setSilent(true);
                    e.setInvulnerable(true);
                    e.setCollidable(false);
                    e.setPersistent(false);
                    e.setDescription(null);
                    e.addScoreboardTag("dis_board");
                    var scale = e.getAttribute(Attribute.SCALE);
                    if (scale != null && place == 0) scale.setBaseValue(1.1);
                    if (place == 0) e.getEquipment().setHelmet(new ItemStack(Material.GOLDEN_HELMET));
                });
                m.setCustomNameVisible(true);
            }
            m.customName(Text.mm(PLACE[i] + "<bold>#" + (i + 1) + "</bold> " + (d == null ? "<dark_gray>???" : "<white>" + name + " <dark_gray>· <aqua>Lvl " + DisPerks.level(d))));
            if (name == null || name.equals(worn[i])) continue;
            worn[i] = name;
            int place = i;
            plugin.leaderboards().dress(m, name, () -> name.equals(worn[place]));
        }
    }
}
