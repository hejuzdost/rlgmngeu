package eu.theredline.core;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.concurrent.ThreadLocalRandom;

/**
 * Her face and small moves. The face is a separate model on a display of its own that sits right over the body, so one set
 * of faces fits every skin and swapping it costs one item change. She blinks, shines after good news, frowns when she's
 * upset, and falls asleep when nothing has been happening for a while. All of it is seen by everyone around.
 */
final class BubbleFace {
    /** Steps are a tenth of a second. */
    private static final int ASLEEP_AFTER = 600, BLINK_STEPS = 2, JOY_STEPS = 25, SHORT_JOY_STEPS = 12;

    private final BubbleMood mood;

    BubbleFace(BubbleMood mood) {
        this.mood = mood;
    }

    static ItemStack item(String face) {
        ItemStack it = new ItemStack(Material.PAPER);
        var meta = it.getItemMeta();
        meta.setItemModel(new NamespacedKey("rlgmng", "bublina_face_" + face));
        it.setItemMeta(meta);
        return it;
    }

    void joy(Bubble.Buddy b) {
        b.joyUntil = b.age + JOY_STEPS;
        b.idle = 0;
    }

    void smile(Bubble.Buddy b) {
        b.joyUntil = Math.max(b.joyUntil, b.age + SHORT_JOY_STEPS);
    }

    boolean asleep(Bubble.Buddy b) {
        return b.idle > ASLEEP_AFTER;
    }

    /** One step: what she looks like and how she stands. Called with the place her body is right now, changed in place. */
    void step(Player p, Bubble.Buddy b, Location at, boolean moving, boolean low) {
        boolean busy = moving || b.task != null || b.foe != null || b.thinking;
        b.idle = busy ? 0 : b.idle + 1;
        ThreadLocalRandom r = ThreadLocalRandom.current();
        String face;
        if (asleep(b)) {
            face = "sleep";
            // breathing, and now and then a little sound of it for her player's eyes
            at.add(0, -0.03 + Math.sin(b.age * 0.1) * 0.015, 0);
            if (b.age % 40 == 0 && b.label != null) {
                b.label.text(Text.mm("<gray>Zzz..."));
                b.speech = 15;
            }
            if (b.age % 30 == 0) at.getWorld().spawnParticle(Particle.CLOUD, at.clone().add(0, 0.45, 0), 1, 0.05, 0.05, 0.05, 0.002);
        } else if (b.age < b.joyUntil) {
            face = "happy";
            at.add(0, Math.abs(Math.sin(b.age * 0.9)) * 0.3, 0);
            at.setYaw(at.getYaw() + (b.joyUntil - b.age) * 28f);
        } else if (b.age < b.blinkUntil) {
            face = "blink";
        } else {
            if (b.age >= b.nextBlink) {
                b.nextBlink = b.age + 25 + r.nextInt(50);
                b.blinkUntil = b.age + BLINK_STEPS;
            }
            BubbleMood.Stage s = mood.stage(p);
            face = s == BubbleMood.Stage.SULKY ? "cross" : s == BubbleMood.Stage.GRUMPY || low ? "sad" : "open";
        }
        if (!face.equals(b.faceNow) && b.face != null) {
            b.faceNow = face;
            b.face.setItemStack(item(face));
        }
    }
}
