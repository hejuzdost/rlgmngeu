package eu.theredline.core;

import io.papermc.paper.datacomponent.item.ResolvableProfile;
import net.kyori.adventure.key.Key;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Mannequin;
import org.bukkit.entity.Player;
import org.bukkit.entity.Pose;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.server.ServerLoadEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.profile.PlayerTextures;
import org.bukkit.util.Vector;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.function.Supplier;

/**
 * People about the place so the hub and the survival spawn don't look empty: figures with player skins and names
 * that walk round, look at whoever passes, wave, jump, crouch and fish. They are scenery (mannequins), not players:
 * never in the tab list or in any player count. Clicked, they turn and wave.
 */
public final class AmbientNpcs implements Listener {
    private static final String TAG = "rlgmng_ambient";
    private static final String[] SKINS = {"steve", "alex", "ari", "efe", "kai", "makena", "noor", "sunny", "zuri"};
    private static final String[] NAMES = {"Kubik_CZ", "xPetrx", "Lukyn", "TomasPvP", "Anicka_", "MaruskaMC", "Vojta77", "Honzik", "Dejvik", "Klarka_",
            "OndraBuilds", "SimonCZ", "Nikolka", "Filda_", "Matej2009", "Terka_MC", "Adamek", "KryštofSK", "Vikinka", "MartinHD", "Pepino", "Domca_"};

    private enum Mode { WANDER, IDLE, FISH }

    private record Spot(Supplier<Location> where, double radius, Mode mode) {}

    private static final class Bot {
        final Spot spot;
        final String name, skin;
        final boolean slim;
        final ItemStack hand;
        Mannequin body;
        Location home, target;
        int wait, stuck;

        Bot(Spot spot, String name, String skin, boolean slim, ItemStack hand) {
            this.spot = spot;
            this.name = name;
            this.skin = skin;
            this.slim = slim;
            this.hand = hand;
        }
    }

    private final RedlineCore plugin;
    private final Random rnd = new Random();
    private final List<Bot> bots = new ArrayList<>();
    private boolean started;

    public AmbientNpcs(RedlineCore plugin) {
        this.plugin = plugin;
    }

    @EventHandler
    public void onLoaded(ServerLoadEvent e) {
        if (started) return;
        started = true;
        // after the hub and its NPCs are built
        Bukkit.getScheduler().runTaskLater(plugin, this::setUp, 20L * 20);
    }

    private void setUp() {
        for (World w : Bukkit.getWorlds()) for (Entity e : w.getEntities()) if (e.getScoreboardTags().contains(TAG)) e.remove();
        Lobby lobby = plugin.lobby();
        List<Spot> spots = new ArrayList<>();
        // the hub: round the spawn, at the crate, at the pond, by the hall of fame
        for (int i = 0; i < 5; i++) spots.add(new Spot(lobby::spawn, 9, Mode.WANDER));
        spots.add(new Spot(lobby::spawn, 5, Mode.IDLE));
        spots.add(new Spot(lobby::crateSpot, 3, Mode.IDLE));
        spots.add(new Spot(lobby::crateSpot, 4, Mode.WANDER));
        spots.add(new Spot(lobby::pondSpot, 2, Mode.FISH));
        spots.add(new Spot(lobby::pondSpot, 3, Mode.FISH));
        spots.add(new Spot(lobby::fameSpot, 4, Mode.WANDER));
        // the game lobby: waiting for a round
        spots.add(new Spot(() -> plugin.gameLobby().spawn(), 6, Mode.WANDER));
        spots.add(new Spot(() -> plugin.gameLobby().spawn(), 6, Mode.IDLE));
        spots.add(new Spot(() -> plugin.gameLobby().spawn(), 6, Mode.WANDER));
        // the casino
        spots.add(new Spot(() -> plugin.casino().spawn(), 6, Mode.WANDER));
        spots.add(new Spot(() -> plugin.casino().spawn(), 4, Mode.IDLE));
        // the survival spawn
        for (int i = 0; i < 4; i++) spots.add(new Spot(() -> plugin.survival().spawn(), 12, i == 0 ? Mode.IDLE : Mode.WANDER));
        List<String> names = new ArrayList<>(List.of(NAMES));
        java.util.Collections.shuffle(names, rnd);
        Material[] hands = {Material.AIR, Material.AIR, Material.AIR, Material.IRON_SWORD, Material.DIAMOND_PICKAXE, Material.BREAD, Material.COMPASS, Material.OAK_PLANKS, Material.BOW, Material.APPLE};
        for (int i = 0; i < spots.size(); i++) {
            Spot s = spots.get(i);
            int k = rnd.nextInt(SKINS.length);
            Material h = s.mode() == Mode.FISH ? Material.FISHING_ROD : hands[rnd.nextInt(hands.length)];
            bots.add(new Bot(s, names.get(i % names.size()), SKINS[k], k % 2 == 1, new ItemStack(h)));
        }
        Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 40L, 2L);
        Bukkit.getScheduler().runTaskTimer(plugin, this::keepAlive, 40L, 100L);
    }

    /** Spawns the ones missing (their part of the world loaded again, or never there yet). */
    private void keepAlive() {
        for (Bot b : bots) {
            if (b.body != null && b.body.isValid()) continue;
            Location home;
            try {
                home = b.spot.where().get();
            } catch (RuntimeException e) {
                continue;
            }
            if (home == null || home.getWorld() == null || !home.getWorld().isChunkLoaded(home.getBlockX() >> 4, home.getBlockZ() >> 4)) continue;
            Location at = pick(home, b.spot.radius());
            if (at == null) at = home.clone();
            b.home = home;
            b.body = spawn(b, at);
            b.target = null;
            b.wait = 20 + rnd.nextInt(60);
        }
    }

    private Mannequin spawn(Bot b, Location at) {
        return at.getWorld().spawn(at, Mannequin.class, m -> {
            m.setProfile(ResolvableProfile.resolvableProfile()
                    .skinPatch(s -> s.body(Key.key("minecraft", "entity/player/" + (b.slim ? "slim/" : "wide/") + b.skin))
                            .model(b.slim ? PlayerTextures.SkinModel.SLIM : PlayerTextures.SkinModel.CLASSIC))
                    .build());
            m.setDescription(null);
            m.customName(Text.mm("<white>" + b.name));
            m.setCustomNameVisible(true);
            m.setInvulnerable(true);
            m.setSilent(true);
            m.setPersistent(false);
            m.setImmovable(false);
            m.setCollidable(false);
            m.addScoreboardTag(TAG);
            m.getEquipment().setItemInMainHand(b.hand);
            if (b.spot.mode() == Mode.FISH) m.setRotation(b.home.getYaw(), 20);
        });
    }

    // ---------------------------------------------------------------- moving about

    private void tick() {
        for (Bot b : bots) {
            Mannequin m = b.body;
            if (m == null || !m.isValid()) continue;
            Player near = nearest(m, 7);
            switch (b.spot.mode()) {
                case FISH -> fish(b, m, near);
                case IDLE -> idle(b, m, near);
                default -> wander(b, m, near);
            }
        }
    }

    private Player nearest(Mannequin m, double range) {
        Player best = null;
        double d = range * range;
        for (Player p : m.getWorld().getPlayers()) {
            if (p.getGameMode() == org.bukkit.GameMode.SPECTATOR) continue;
            double k = p.getLocation().distanceSquared(m.getLocation());
            if (k < d) { d = k; best = p; }
        }
        return best;
    }

    private void lookAt(Mannequin m, Location to) {
        Vector v = to.toVector().subtract(m.getEyeLocation().toVector());
        float yaw = (float) Math.toDegrees(Math.atan2(-v.getX(), v.getZ()));
        float pitch = (float) Math.toDegrees(-Math.atan2(v.getY(), Math.hypot(v.getX(), v.getZ())));
        m.setRotation(yaw, Math.max(-40, Math.min(40, pitch)));
    }

    private void wander(Bot b, Mannequin m, Player near) {
        if (b.target == null) {
            if (near != null && rnd.nextInt(3) == 0) lookAt(m, near.getEyeLocation());
            if (--b.wait > 0) {
                fidget(m);
                return;
            }
            b.target = pick(b.home, b.spot.radius());
            b.stuck = 0;
            if (b.target == null) b.wait = 40;
            return;
        }
        Location at = m.getLocation();
        Vector to = b.target.toVector().subtract(at.toVector()).setY(0);
        if (to.lengthSquared() < 0.6 || ++b.stuck > 200) {
            b.target = null;
            b.wait = 40 + rnd.nextInt(160);
            m.setVelocity(new Vector(0, m.getVelocity().getY(), 0));
            return;
        }
        Vector step = to.normalize().multiply(0.21);
        // a step up: a little hop, the way a player walks up a slab or a block
        Block ahead = at.clone().add(step.clone().normalize().multiply(0.7)).getBlock();
        double vy = m.getVelocity().getY();
        if (ahead.getType().isSolid() && ahead.getRelative(0, 1, 0).isPassable() && ((Entity) m).isOnGround()) vy = 0.42;
        m.setVelocity(new Vector(step.getX(), vy, step.getZ()));
        float yaw = (float) Math.toDegrees(Math.atan2(-step.getX(), step.getZ()));
        m.setRotation(yaw, 0);
    }

    private void idle(Bot b, Mannequin m, Player near) {
        if (near != null) lookAt(m, near.getEyeLocation());
        else if (rnd.nextInt(60) == 0) m.setRotation(rnd.nextFloat() * 360, rnd.nextFloat() * 30 - 10);
        fidget(m);
    }

    private void fish(Bot b, Mannequin m, Player near) {
        // looking out over the water, now and then pulling the rod
        if (near != null && rnd.nextInt(80) == 0) lookAt(m, near.getEyeLocation());
        else if (rnd.nextInt(40) == 0) m.setRotation(b.home.getYaw() + rnd.nextFloat() * 30 - 15, 25);
        if (rnd.nextInt(90) == 0) m.swingMainHand();
    }

    /** Small things people do while standing about. */
    private void fidget(Mannequin m) {
        int r = rnd.nextInt(400);
        if (r == 0 && ((Entity) m).isOnGround()) m.setVelocity(new Vector(0, 0.42, 0));
        else if (r < 3) m.swingMainHand();
        else if (r < 5) {
            m.setPose(Pose.SNEAKING, true);
            Bukkit.getScheduler().runTaskLater(plugin, () -> { if (m.isValid()) m.setPose(Pose.STANDING, false); }, 10L + rnd.nextInt(30));
        }
    }

    /** A free spot within radius: two blocks of air on solid ground. */
    private Location pick(Location home, double radius) {
        World w = home.getWorld();
        for (int i = 0; i < 12; i++) {
            double a = rnd.nextDouble() * Math.PI * 2, d = rnd.nextDouble() * radius;
            int x = (int) Math.floor(home.getX() + Math.cos(a) * d), z = (int) Math.floor(home.getZ() + Math.sin(a) * d);
            for (int dy = 3; dy >= -3; dy--) {
                Block feet = w.getBlockAt(x, home.getBlockY() + dy, z);
                if (feet.isPassable() && !feet.isLiquid() && feet.getRelative(0, 1, 0).isPassable() && feet.getRelative(0, -1, 0).getType().isSolid())
                    return new Location(w, x + 0.5, feet.getY(), z + 0.5, rnd.nextFloat() * 360, 0);
            }
        }
        return null;
    }

    /** Clicked: they turn to you and wave. */
    @EventHandler(priority = EventPriority.LOWEST)
    public void onClick(PlayerInteractEntityEvent e) {
        if (!e.getRightClicked().getScoreboardTags().contains(TAG)) return;
        e.setCancelled(true);
        if (e.getHand() != EquipmentSlot.HAND || !(e.getRightClicked() instanceof Mannequin m)) return;
        lookAt(m, e.getPlayer().getEyeLocation());
        m.swingMainHand();
        Bukkit.getScheduler().runTaskLater(plugin, () -> { if (m.isValid()) m.swingMainHand(); }, 6L);
    }

    /** Nothing hurts them or pushes them about. */
    @EventHandler(priority = EventPriority.LOWEST)
    public void onHit(io.papermc.paper.event.player.PrePlayerAttackEntityEvent e) {
        if (!e.getAttacked().getScoreboardTags().contains(TAG)) return;
        e.setCancelled(true);
        if (e.getAttacked() instanceof Mannequin m) {
            lookAt(m, e.getPlayer().getEyeLocation());
            m.swingMainHand();
        }
    }
}
