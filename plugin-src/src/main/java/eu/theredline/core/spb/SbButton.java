package eu.theredline.core.spb;

import eu.theredline.core.Text;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Interaction;
import org.bukkit.entity.TextDisplay;
import org.bukkit.util.Transformation;
import org.joml.AxisAngle4f;
import org.joml.Vector3f;

import java.util.List;

/** The red button beside a build, with a sign that says not to press it. Once pressed it stays down. */
final class SbButton {
    static final String TAG = "spb_button";

    final int plot;
    private final World world;
    private final Location at;
    private final BlockDisplay foot, knob;
    private final TextDisplay sign;
    private final Interaction touch;
    private boolean pressed;

    SbButton(World world, Location at, int plot, String text) {
        this.world = world;
        this.at = at;
        this.plot = plot;
        foot = box(Material.POLISHED_BLACKSTONE.createBlockData(), 0.8f, 0, 0.45f);
        knob = box(Material.RED_CONCRETE.createBlockData(), 0.5f, 0.45f, 0.2f);
        sign = world.spawn(at.clone().add(0, 1.15, 0), TextDisplay.class, t -> {
            t.setPersistent(false);
            t.setBillboard(Display.Billboard.VERTICAL);
            t.setBackgroundColor(Color.fromARGB(170, 90, 0, 0));
            t.text(Text.mm(text));
            t.addScoreboardTag(TAG);
        });
        touch = world.spawn(at, Interaction.class, i -> {
            i.setInteractionWidth(0.95f);
            i.setInteractionHeight(0.8f);
            i.setResponsive(true);
            i.setPersistent(false);
            i.addScoreboardTag(TAG);
        });
        world.playSound(at, Sound.BLOCK_PISTON_EXTEND, 0.6f, 1.4f);
    }

    private BlockDisplay box(BlockData b, float wide, float from, float high) {
        return world.spawn(at, BlockDisplay.class, d -> {
            d.setPersistent(false);
            d.setBlock(b);
            d.setInterpolationDuration(2);
            d.setTransformation(shape(wide, from, high));
            d.addScoreboardTag(TAG);
        });
    }

    private static Transformation shape(float wide, float from, float high) {
        return new Transformation(new Vector3f(-wide / 2, from, -wide / 2), new AxisAngle4f(), new Vector3f(wide, high, wide), new AxisAngle4f());
    }

    boolean is(Entity e) {
        return touch.getEntityId() == e.getEntityId();
    }

    /** Goes down; false when it already is. */
    boolean press() {
        if (pressed) return false;
        pressed = true;
        knob.setInterpolationDelay(0);
        knob.setTransformation(shape(0.5f, 0.45f, 0.05f));
        sign.remove();
        world.spawnParticle(Particle.DUST, at.clone().add(0, 0.8, 0), 25, 0.4, 0.3, 0.4, 0, new Particle.DustOptions(Color.RED, 1.3f));
        world.playSound(at, Sound.BLOCK_STONE_BUTTON_CLICK_ON, 1.5f, 0.6f);
        return true;
    }

    void remove() {
        for (Entity e : List.of(foot, knob, sign, touch)) e.remove();
    }
}
