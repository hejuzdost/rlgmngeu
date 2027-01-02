package eu.theredline.core;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityDamageEvent.DamageCause;

import java.util.concurrent.ThreadLocalRandom;

/**
 * Our own death messages instead of Minecraft's: one per cause (fall, lava, a creeper, another player...),
 * several wordings each so they don't repeat, in each reader's language. Mobs are named by the client
 * (<lang:entity...>), so a zombie is "Zombie" in English and "Zombie" in Czech, as the game calls it.
 * The minigames keep their own messages (their worlds have showDeathMessages off).
 */
public final class DeathMessages {
    private DeathMessages() {}

    /** What killed the player: the language key and who did it (null = nobody). */
    public record Death(String key, String by, int variant) {}

    public static Death of(Player dead) {
        EntityDamageEvent last = dead.getLastDamageCause();
        DamageCause cause = last == null ? DamageCause.CUSTOM : last.getCause();
        Entity damager = last instanceof EntityDamageByEntityEvent be ? be.getDamager() : null;
        boolean shot = false;
        if (damager instanceof Projectile pr && pr.getShooter() instanceof Entity shooter) {
            damager = shooter;
            shot = true;
        }
        Player killer = dead.getKiller();
        String by = null;
        if (killer != null && !killer.equals(dead)) by = "<red>" + Disguise.shown(killer) + "</red>";
        else if (damager != null && !damager.equals(dead)) {
            Component custom = damager.customName();
            by = "<red>" + (custom != null ? named(custom) : "<lang:" + damager.getType().translationKey() + ">") + "</red>";
        }
        String key = switch (cause) {
            case FALL -> by != null ? "fall.by" : "fall";
            case VOID -> by != null ? "void.by" : "void";
            case LAVA -> "lava";
            case FIRE, FIRE_TICK, CAMPFIRE -> "fire";
            case HOT_FLOOR -> "magma";
            case DROWNING -> "drown";
            case SUFFOCATION -> "suffocate";
            case STARVATION -> "starve";
            case CONTACT -> "cactus";
            case ENTITY_EXPLOSION, BLOCK_EXPLOSION -> by != null ? "explosion.by" : "explosion";
            case PROJECTILE -> by != null ? "shot" : "generic";
            case ENTITY_ATTACK, ENTITY_SWEEP_ATTACK -> by != null ? (shot ? "shot" : "attack") : "generic";
            case MAGIC, POISON -> by != null ? "magic.by" : "magic";
            case WITHER -> "wither";
            case LIGHTNING -> "lightning";
            case FREEZE -> "freeze";
            case FALLING_BLOCK -> "anvil";
            case CRAMMING -> "cramming";
            case FLY_INTO_WALL -> "wall";
            case SONIC_BOOM -> "sonic";
            case DRAGON_BREATH -> "dragon";
            case KILL, SUICIDE -> "kill";
            case THORNS -> by != null ? "thorns" : "generic";
            default -> by != null ? "attack" : "generic";
        };
        return new Death(key, by, ThreadLocalRandom.current().nextInt(100));
    }

    /**
     * The name a player gave the mob on an anvil, as plain text: a tag in it (a click that runs a command as whoever clicks)
     * must not come alive in everybody's chat, and a | would be taken for the next wording.
     */
    private static String named(Component custom) {
        return net.kyori.adventure.text.minimessage.MiniMessage.miniMessage().escapeTags(PlainTextComponentSerializer.plainText().serialize(custom)).replace('|', '/');
    }

    /** The message for one reader: one of the wordings (separated by | in the language file). */
    public static Component text(org.bukkit.command.CommandSender viewer, Player dead, Death d) {
        String[] variants = Lang.t(viewer, "death." + d.key(), "<white>" + Disguise.shown(dead) + "</white>", d.by() == null ? "?" : d.by()).split("\\|");
        return Text.mm("<dark_gray>☠ <gray>" + variants[d.variant() % variants.length].trim());
    }
}
