package eu.theredline.core;

import net.kyori.adventure.text.Component;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.LeatherArmorMeta;
import org.bukkit.inventory.meta.SkullMeta;
import org.bukkit.util.EulerAngle;

/**
 * The winner's statue: a giant jointed figure with the player's head. A choreography only says where each limb and
 * the whole figure should be; the rig eases towards that every tick, so every move starts and stops softly however
 * abruptly the steps change. If the entity is ever lost, the rig makes it again, in the same pose.
 */
final class VictoryRig {
    /** Where each joint's three angles (degrees) start. */
    static final int HEAD = 0, BODY = 3, LARM = 6, RARM = 9, LLEG = 12, RLEG = 15;

    private final Location origin;
    private final double scale;
    private final ItemStack head, chest, legs, boots;
    private final Component name;
    private ItemStack main, off, chestOverride;
    private ArmorStand stand;
    private final double[] cur = new double[18], tgt = new double[18];
    private double x, y, z, yaw, tx, ty, tz, tyaw;
    /** How quickly it follows (share of the way per tick). */
    double softness = 0.28;

    VictoryRig(Location origin, Player who, Color color, Component name, double scale) {
        this.origin = origin.clone();
        this.scale = scale;
        this.name = name;
        head = new ItemStack(Material.PLAYER_HEAD);
        if (head.getItemMeta() instanceof SkullMeta sm) {
            sm.setPlayerProfile(who.getPlayerProfile());
            head.setItemMeta(sm);
        }
        chest = dyed(color == null ? Material.GOLDEN_CHESTPLATE : Material.LEATHER_CHESTPLATE, color);
        legs = dyed(color == null ? Material.GOLDEN_LEGGINGS : Material.LEATHER_LEGGINGS, color);
        boots = dyed(color == null ? Material.GOLDEN_BOOTS : Material.LEATHER_BOOTS, color);
        pose(0, 0, -8, -8, -8, 8, 1, -1);
        System.arraycopy(tgt, 0, cur, 0, 18);
        ensure();
    }

    private static ItemStack dyed(Material m, Color c) {
        ItemStack it = new ItemStack(m);
        if (c != null && it.getItemMeta() instanceof LeatherArmorMeta lm) {
            lm.setColor(c);
            it.setItemMeta(lm);
        }
        return it;
    }

    /** The figure exists (made again if the world lost it). True when it had to be made. */
    boolean ensure() {
        if (stand != null && stand.isValid()) return false;
        World w = origin.getWorld();
        stand = w.spawn(position(0), ArmorStand.class, a -> {
            a.setArms(true);
            a.setBasePlate(false);
            a.setGravity(false);
            a.setInvulnerable(true);
            a.setSilent(true);
            a.setPersistent(false);
            a.setCollidable(false);
            a.setCanPickupItems(false);
            a.customName(name);
            a.setCustomNameVisible(true);
            var sc = a.getAttribute(Attribute.SCALE);
            if (sc != null) sc.setBaseValue(scale);
        });
        wear();
        return true;
    }

    private void wear() {
        var eq = stand.getEquipment();
        eq.setHelmet(head);
        eq.setChestplate(chestOverride != null ? chestOverride : chest);
        eq.setLeggings(legs);
        eq.setBoots(boots);
        eq.setItemInMainHand(main == null ? null : new ItemStack(main.getType()));
        eq.setItemInOffHand(off == null ? null : new ItemStack(off.getType()));
    }

    void hold(Material mainHand, Material offHand) {
        main = mainHand == null ? null : new ItemStack(mainHand);
        off = offHand == null ? null : new ItemStack(offHand);
        wear();
    }

    /** Something else on the chest (an elytra). */
    void wearChest(Material m) {
        chestOverride = m == null ? null : new ItemStack(m);
        wear();
    }

    // ---------------------------------------------------------------- what the choreography asks for

    /** Head and body lean, both arms (forward: raised is about -170; sideways: left minus and right plus = away from the body), both legs (negative = forward). */
    void pose(double headX, double bodyX, double lArmX, double lArmZ, double rArmX, double rArmZ, double lLegX, double rLegX) {
        java.util.Arrays.fill(tgt, 0);
        tgt[HEAD] = headX;
        tgt[BODY] = bodyX;
        tgt[LARM] = lArmX;
        tgt[LARM + 2] = sideways(lArmX, lArmZ);
        tgt[RARM] = rArmX;
        tgt[RARM + 2] = sideways(rArmX, rArmZ);
        tgt[LLEG] = lLegX;
        tgt[RLEG] = rLegX;
    }

    /** Above the shoulder the same turn goes the other way: without this, raised arms would cross in front of the face. */
    private static double sideways(double x, double z) {
        return Math.abs(x) > 90 ? -z : z;
    }

    /** One joint exactly (after pose). */
    void joint(int at, double ax, double ay, double az) {
        tgt[at] = ax;
        tgt[at + 1] = ay;
        tgt[at + 2] = az;
    }

    /** Where it should stand (blocks from its stage) and which way it looks. */
    void to(double dx, double dy, double dz, double facing) {
        tx = dx;
        ty = dy;
        tz = dz;
        tyaw = facing;
    }

    /** Jumps there and into the pose at once (teleports, a hit). */
    void snap() {
        x = tx;
        y = ty;
        z = tz;
        yaw = tyaw;
        System.arraycopy(tgt, 0, cur, 0, 18);
    }

    private Location position(double lift) {
        Location l = origin.clone().add(x, y + lift, z);
        l.setYaw((float) yaw);
        l.setPitch(0);
        return l;
    }

    // where it is right now (blocks from its stage), which way it looks, how far it leans forward
    double x() { return x; }
    double y() { return y; }
    double z() { return z; }
    double yaw() { return yaw; }
    double lean() { return cur[BODY]; }
    // where it is going
    double wantX() { return tx; }
    double wantZ() { return tz; }

    private static EulerAngle angle(double[] a, int at) {
        return new EulerAngle(Math.toRadians(a[at]), Math.toRadians(a[at + 1]), Math.toRadians(a[at + 2]));
    }

    /** One tick: a step towards the target, and show it. */
    void apply(double lift) {
        double k = softness;
        for (int i = 0; i < 18; i++) cur[i] += (tgt[i] - cur[i]) * k;
        x += (tx - x) * k;
        y += (ty - y) * k;
        z += (tz - z) * k;
        double d = (tyaw - yaw) % 360;
        if (d > 180) d -= 360;
        if (d < -180) d += 360;
        yaw += d * Math.min(1, k * 1.6);
        ensure();
        stand.teleport(position(lift));
        stand.setHeadPose(angle(cur, HEAD));
        stand.setBodyPose(angle(cur, BODY));
        stand.setLeftArmPose(angle(cur, LARM));
        stand.setRightArmPose(angle(cur, RARM));
        stand.setLeftLegPose(angle(cur, LLEG));
        stand.setRightLegPose(angle(cur, RLEG));
    }

    void remove() {
        if (stand != null) stand.remove();
    }
}
