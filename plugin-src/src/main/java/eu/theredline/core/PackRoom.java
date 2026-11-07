package eu.theredline.core;

import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.FoodLevelChangeEvent;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.util.Transformation;
import org.joml.AxisAngle4f;
import org.joml.Vector3f;

import java.util.Set;

/**
 * Where a player waits while the resource pack downloads: a closed room in a world of its own (world "pack_room"),
 * with a big sign in Czech and English saying what's happening, why the pack is needed and what to do after saying
 * no to it. Logging in (AuthMe) works here; nothing else does. Once the pack has loaded, the player goes on to the lobby.
 * The sign speaks both languages, as nobody's language is known at their very first join.
 */
public final class PackRoom implements Listener {
    public static final String WORLD = "pack_room";
    private static final int Y = 100;
    private static final String TAG = "rl_packroom";
    /** What can be typed in the room: logging in. */
    private static final Set<String> ALLOWED = Set.of("login", "l", "log", "register", "reg", "changepassword", "captcha", "email", "totp", "2fa");

    private final RedlineCore plugin;
    private World world;
    private TextDisplay status;
    private int dots;

    public PackRoom(RedlineCore plugin) {
        this.plugin = plugin;
    }

    public void start() {
        world = Worlds.arena(WORLD, 18000);
        if (Worlds.needsBuild(plugin, world, "packroom_version", 1)) {
            build();
            world.save();
        }
        world.addPluginChunkTicket(0, 0, plugin);
        world.addPluginChunkTicket(0, -1, plugin);
        world.addPluginChunkTicket(-1, 0, plugin);
        world.addPluginChunkTicket(-1, -1, plugin);
        Bukkit.getScheduler().runTaskLater(plugin, this::signs, 40L);
        Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 60L, 10L);
    }

    public boolean isIn(Player p) {
        return world != null && p.getWorld().equals(world);
    }

    /** At the back of the room, facing the sign. */
    private Location spot() {
        return new Location(world, 0.5, Y + 1, 4.5, 180f, 0f);
    }

    /** In they go, with nothing in their hands that could take them anywhere. */
    public void send(Player p) {
        if (world == null) return;
        p.teleport(spot());
        p.getInventory().clear();
        p.setGameMode(GameMode.ADVENTURE);
        p.setFallDistance(0);
    }

    // ---------------------------------------------------------------- the room

    private void put(int x, int y, int z, String s) {
        world.getBlockAt(x, y, z).setBlockData(Bukkit.createBlockData("minecraft:" + s), false);
    }

    /** 13 x 11, six high: dark stone, a red stripe, lit lamps in the ceiling and a big wall for the sign. */
    private void build() {
        int x1 = -6, x2 = 6, z1 = -5, z2 = 6, top = Y + 6;
        for (int x = x1 - 1; x <= x2 + 1; x++) for (int z = z1 - 1; z <= z2 + 1; z++) for (int y = Y; y <= top; y++) {
            boolean wall = x == x1 - 1 || x == x2 + 1 || z == z1 - 1 || z == z2 + 1;
            String b;
            if (y == Y) b = (x + z) % 2 == 0 ? "polished_deepslate" : "deepslate_tiles";
            else if (y == top) b = x % 3 == 0 && z % 3 == 0 && !wall ? "redstone_lamp[lit=true]" : "deepslate_bricks";
            else if (wall) b = y == Y + 1 ? "red_concrete" : y == top - 1 ? "polished_blackstone" : "deepslate_tiles";
            else b = "air";
            put(x, y, z, b);
        }
        // a red carpet up to the sign and two pillars with lights either side of it
        for (int z = z1; z <= z2; z++) put(0, Y, z, "red_concrete");
        for (int x : new int[]{-4, 4}) {
            for (int y = Y + 1; y <= Y + 4; y++) put(x, y, z1, "polished_blackstone_bricks");
            put(x, Y + 5, z1, "sea_lantern");
        }
        for (int x : new int[]{-5, 5}) for (int z : new int[]{-1, 3}) put(x, Y + 3, z, "lantern[hanging=false]");
        world.setSpawnLocation(0, Y + 1, 4);
    }

    private TextDisplay sign(double x, double y, double z, float scale, int width, String text) {
        return world.spawn(new Location(world, x, y, z), TextDisplay.class, t -> {
            t.text(Text.mm(text));
            t.setBillboard(Display.Billboard.VERTICAL);
            t.setShadowed(true);
            t.setLineWidth(width);
            t.setBackgroundColor(Color.fromARGB(150, 10, 4, 6));
            t.setPersistent(false);
            t.addScoreboardTag(TAG);
            t.setTransformation(new Transformation(new Vector3f(), new AxisAngle4f(), new Vector3f(scale, scale, scale), new AxisAngle4f()));
        });
    }

    private void signs() {
        for (Entity e : world.getEntities()) if (e.getScoreboardTags().contains(TAG)) e.remove();
        sign(0.5, Y + 4.1, -4.3, 2.6f, 200, "<red><bold>RLGMNG</bold><white>.eu");
        status = sign(0.5, Y + 3.1, -4.3, 1.4f, 300, statusText());
        sign(0.5, Y + 1.2, -4.3, 0.75f, 360, String.join("\n",
                "<white>Bez resource packu tu hrát nejde: jsou v něm menu, modely, zvuky a vlajky.",
                "<gray>Jakmile se stáhne, přeneseme tě do lobby.",
                "",
                "<white>You can't play here without the resource pack: it holds the menus, models, sounds and flags.",
                "<gray>Once it's loaded, you'll be taken to the lobby."));
        // what to do after saying no, on the side wall
        sign(-5.4, Y + 2.2, 1.5, 0.7f, 260, String.join("\n",
                "<yellow><bold>Odmítl(a) jsi stažení?",
                "<gray>Multiplayer → RLGMNG.eu → Upravit",
                "<gray>→ Balíčky zdrojů serveru: <white>Povolit",
                "<gray>a připoj se znovu.",
                "",
                "<yellow><bold>Declined the download?",
                "<gray>Multiplayer → RLGMNG.eu → Edit",
                "<gray>→ Server Resource Packs: <white>Enabled",
                "<gray>and join again."));
        sign(5.6, Y + 2.2, 1.5, 0.7f, 260, String.join("\n",
                "<aqua><bold>Ještě se nepřihlašuješ?",
                "<gray>Napiš <white>/login heslo",
                "<gray>nebo poprvé <white>/register heslo heslo",
                "",
                "<aqua><bold>Not logged in yet?",
                "<gray>Type <white>/login password",
                "<gray>or the first time <white>/register password password"));
    }

    private String statusText() {
        String d = ".".repeat(dots + 1) + " ".repeat(2 - dots);
        return "<gold><bold>Stahuje se resource pack" + d + "</bold>\n<gray>Downloading the resource pack" + d;
    }

    /** The dots move, and everybody in the room is reminded what they're waiting for. */
    private void tick() {
        if (world == null) return;
        dots = (dots + 1) % 3;
        if (status != null && status.isValid()) status.text(Text.mm(statusText()));
        for (Player p : world.getPlayers()) p.sendActionBar(Text.mm("<gold>Stahuje se resource pack" + ".".repeat(dots + 1) + " <dark_gray>| <gray>Downloading the resource pack"));
    }

    // ---------------------------------------------------------------- nothing else to do in here

    @EventHandler(priority = EventPriority.LOWEST)
    public void onCommand(PlayerCommandPreprocessEvent e) {
        if (!isIn(e.getPlayer())) return;
        String label = e.getMessage().substring(1).trim().split("\\s+")[0].toLowerCase();
        label = label.substring(label.indexOf(':') + 1);
        if (ALLOWED.contains(label) || Rank.level(e.getPlayer()) >= Rank.ADMINISTRATOR) return;
        e.setCancelled(true);
        e.getPlayer().sendMessage(Text.mm("<red>Nejdřív se musí stáhnout resource pack. <gray>The resource pack has to load first."));
    }

    @EventHandler
    public void onDamage(EntityDamageEvent e) {
        if (e.getEntity() instanceof Player p && isIn(p)) e.setCancelled(true);
    }

    @EventHandler
    public void onHunger(FoodLevelChangeEvent e) {
        if (e.getEntity() instanceof Player p && isIn(p)) e.setCancelled(true);
    }

    /** Never out of the room, whatever happens. */
    @EventHandler
    public void onMove(PlayerMoveEvent e) {
        if (!e.hasChangedBlock() || !isIn(e.getPlayer())) return;
        Location to = e.getTo();
        if (to.getY() < Y || Math.abs(to.getX()) > 8 || Math.abs(to.getZ()) > 8) e.getPlayer().teleport(spot());
    }
}
