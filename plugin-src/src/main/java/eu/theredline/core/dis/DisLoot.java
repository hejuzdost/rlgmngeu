package eu.theredline.core.dis;

import eu.theredline.core.Disguise;
import eu.theredline.core.Lang;
import eu.theredline.core.RedlineCore;
import eu.theredline.core.Sfx;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.Display;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.util.Transformation;
import org.joml.AxisAngle4f;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Random;

/** What lies about on the map: bronze, silver, gold and rainbow coins and first aid kits. Walk over it to take it. */
final class DisLoot {
    enum Type {
        BRONZE(Material.COPPER_INGOT, 1, 1), SILVER(Material.IRON_INGOT, 3, 2), GOLD(Material.GOLD_INGOT, 8, 4), RAINBOW(Material.NETHER_STAR, 30, 15), MEDKIT(Material.RED_DYE, 0, 0);

        final Material base;
        final int value, xp;

        Type(Material base, int value, int xp) {
            this.base = base;
            this.value = value;
            this.xp = xp;
        }
    }

    private record Thing(ItemDisplay e, Type type, double x, double y, double z) {}

    /** Coins for coins a day at their full worth (before boosts); every other one is worth 1 from then on. */
    private static final int DAILY = 400;

    private final RedlineCore plugin;
    private final Disasters g;
    private final Random rnd = new Random();
    private final List<Thing> things = new ArrayList<>();
    private World w;
    private DisNav nav;
    private int t;
    private boolean rainbowDone;

    DisLoot(RedlineCore plugin, Disasters g) {
        this.plugin = plugin;
        this.g = g;
    }

    /** A new round on this map. */
    void start(World world, DisNav nav) {
        clear();
        w = world;
        this.nav = nav;
        t = 0;
        rainbowDone = rnd.nextInt(100) >= 40;
        refill(1);
        for (int i = 0; i < 2; i++) place(Type.MEDKIT);
    }

    void clear() {
        for (Thing c : things) c.e.remove();
        things.clear();
    }

    private int coins() {
        int n = 0;
        for (Thing c : things) if (c.type != Type.MEDKIT) n++;
        return n;
    }

    int medkits() {
        return things.size() - coins();
    }

    private void refill(double share) {
        int want = (int) (Math.min(45, 16 + 3 * g.aliveOnline().size()) * share);
        for (int i = coins(); i < want; i++) {
            int r = rnd.nextInt(100);
            place(r < 70 ? Type.BRONZE : r < 92 ? Type.SILVER : Type.GOLD);
        }
    }

    /** Free, dry and with a floor: the disaster may have changed the place. */
    private boolean good(int x, int y, int z) {
        Block b = w.getBlockAt(x, y, z), under = b.getRelative(0, -1, 0);
        return b.isPassable() && !b.isLiquid() && b.getType() != Material.FIRE && under.getType().isSolid() && b.getRelative(0, 1, 0).isPassable();
    }

    boolean place(Type type) {
        if (nav == null) return false;
        for (int i = 0; i < 25; i++) {
            // the dear ones lie higher up and indoors, where one has to go for them
            int r = rnd.nextInt(10);
            List<int[]> from = type == Type.GOLD || type == Type.RAINBOW ? (r < 5 ? nav.inside : nav.outside) : r < 5 ? nav.ground : r < 8 ? nav.inside : nav.outside;
            if (from.isEmpty()) from = nav.outside;
            if (from.isEmpty()) return false;
            int[] c = from.get(rnd.nextInt(from.size()));
            if ((type == Type.GOLD || type == Type.RAINBOW) && c[1] < DisMaps.Y + 4 && i < 12) continue;
            if (!good(c[0], c[1], c[2])) continue;
            double x = c[0] + 0.5, y = c[1] + 0.7, z = c[2] + 0.5;
            boolean near = false;
            for (Thing o : things) if (Math.abs(o.x - x) + Math.abs(o.z - z) < 3 && Math.abs(o.y - y) < 2) near = true;
            if (near) continue;
            float size = type == Type.RAINBOW ? 0.95f : type == Type.GOLD ? 0.75f : 0.62f;
            ItemDisplay e = w.spawn(new Location(w, x, y, z, rnd.nextInt(360), 0), ItemDisplay.class, d -> {
                ItemStack it = new ItemStack(type.base);
                var meta = it.getItemMeta();
                meta.setItemModel(new NamespacedKey("rlgmng", type == Type.MEDKIT ? "dis_medkit" : "dis_coin_" + type.name().toLowerCase()));
                it.setItemMeta(meta);
                d.setItemStack(it);
                d.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.FIXED);
                d.setTransformation(new Transformation(new Vector3f(), new AxisAngle4f(), new Vector3f(size, size, size), new AxisAngle4f()));
                d.setBrightness(new Display.Brightness(15, 15));
                d.setTeleportDuration(20);
                d.setPersistent(false);
                d.addScoreboardTag(Disasters.TAG);
            });
            things.add(new Thing(e, type, x, y, z));
            return true;
        }
        return false;
    }

    void tick(boolean running) {
        t++;
        if (t % 2 == 0) pick();
        if (t % 20 == 0) for (Iterator<Thing> it = things.iterator(); it.hasNext(); ) {
            Thing c = it.next();
            if (!c.e.isValid() || !good((int) Math.floor(c.x), (int) Math.floor(c.y), (int) Math.floor(c.z))) {
                c.e.remove();
                it.remove();
                continue;
            }
            c.e.setRotation(c.e.getYaw() + 120, 0);
            if (c.type == Type.RAINBOW) {
                w.spawnParticle(Particle.END_ROD, c.x, c.y + 0.3, c.z, 3, 0.3, 0.4, 0.3, 0.02);
                for (int i = 0; i < 4; i++) w.spawnParticle(Particle.DUST, c.x, c.y + 0.2, c.z, 1, 0.4, 0.5, 0.4, 0, new Particle.DustOptions(org.bukkit.Color.fromRGB(java.awt.Color.HSBtoRGB(rnd.nextFloat(), 0.9f, 1f) & 0xFFFFFF), 1.2f));
            } else if (c.type == Type.GOLD) w.spawnParticle(Particle.WAX_ON, c.x, c.y + 0.1, c.z, 1, 0.3, 0.3, 0.3, 0);
        }
        if (t % 100 == 0) refill(running ? 0.8 : 1);
        if (running && t % 500 == 0 && medkits() < 1 + g.aliveOnline().size() / 5) place(Type.MEDKIT);
        // some time into the round, in four rounds of ten
        if (!rainbowDone && t > 30 * 20 && place(Type.RAINBOW)) {
            rainbowDone = true;
            for (Player p : g.aliveOnline()) {
                Lang.msg(p, "dis.coin.rainbow.come");
                p.playSound(p.getLocation(), Sound.BLOCK_AMETHYST_BLOCK_CHIME, 1f, 1.4f);
            }
        }
    }

    private void pick() {
        for (Player p : g.aliveOnline()) {
            Location l = p.getLocation();
            double r = g.perks().reach(p);
            for (int i = things.size() - 1; i >= 0; i--) {
                Thing c = things.get(i);
                double dx = c.x - l.getX(), dz = c.z - l.getZ(), dy = c.y - l.getY(), reach = c.type == Type.MEDKIT ? 1.5 : r;
                if (dy < -1 || dy > 2.4 || dx * dx + dz * dz > reach * reach) continue;
                if (c.type == Type.MEDKIT && !g.needsMedkit(p)) continue;
                things.remove(i);
                c.e.remove();
                take(p, c);
            }
        }
    }

    private void take(Player p, Thing c) {
        if (c.type == Type.MEDKIT) {
            g.heal(p, 6);
            return;
        }
        long full = plugin.dailyAllowance(p, "dis-coins", DAILY, c.type.value);
        long pay = full <= 0 ? 1 : Math.max(1, Math.round(full * plugin.coinMultiplier(p)));
        plugin.addCoins(p, pay, Lang.t(p, "dis.coin." + c.type.name().toLowerCase()));
        g.perks().picked(p, c.type);
        w.spawnParticle(Particle.WAX_ON, c.x, c.y, c.z, c.type == Type.BRONZE ? 4 : 10, 0.25, 0.25, 0.25, 0);
        if (c.type != Type.RAINBOW) return;
        w.spawnParticle(Particle.TOTEM_OF_UNDYING, c.x, c.y, c.z, 50, 0.4, 0.6, 0.4, 0.4);
        Sfx.play(p, Sfx.ACHIEVEMENT, 1f, 1.2f);
        for (Player o : g.onlinePlayers()) Lang.msg(o, "dis.coin.rainbow.got", Disguise.shown(p), pay);
    }
}
