package eu.theredline.core;

import eu.theredline.core.ttt.VoidGenerator;
import org.bukkit.Difficulty;
import org.bukkit.GameRules;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.WorldCreator;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;

/** Empty worlds for minigames and attractions, built by code. */
public final class Worlds {
    private Worlds() {}

    /** A void world with no mobs, weather, damage or block changes, frozen at {@code time}. */
    public static World arena(String name, long time) {
        World w = new WorldCreator(name).generator(new VoidGenerator()).generateStructures(false).createWorld();
        w.setGameRule(GameRules.ADVANCE_TIME, false);
        w.setGameRule(GameRules.ADVANCE_WEATHER, false);
        w.setGameRule(GameRules.SPAWN_MOBS, false);
        w.setGameRule(GameRules.SPAWN_MONSTERS, false);
        w.setGameRule(GameRules.SPAWN_PATROLS, false);
        w.setGameRule(GameRules.SPAWN_PHANTOMS, false);
        w.setGameRule(GameRules.SPAWN_WANDERING_TRADERS, false);
        w.setGameRule(GameRules.FALL_DAMAGE, false);
        w.setGameRule(GameRules.FIRE_DAMAGE, false);
        w.setGameRule(GameRules.DROWNING_DAMAGE, false);
        w.setGameRule(GameRules.MOB_GRIEFING, false);
        w.setGameRule(GameRules.PROJECTILES_CAN_BREAK_BLOCKS, false);
        w.setGameRule(GameRules.RANDOM_TICK_SPEED, 0);
        w.setGameRule(GameRules.FIRE_SPREAD_RADIUS_AROUND_PLAYER, 0);
        w.setGameRule(GameRules.KEEP_INVENTORY, true);
        w.setGameRule(GameRules.IMMEDIATE_RESPAWN, true);
        w.setGameRule(GameRules.PVP, false);
        w.setDifficulty(Difficulty.PEACEFUL);
        w.setTime(time);
        w.setStorm(false);
        return w;
    }

    /** True (and remembers it) when the world still needs building for {@code version}. */
    public static boolean needsBuild(Plugin plugin, World w, String key, int version) {
        NamespacedKey k = new NamespacedKey(plugin, key);
        Integer v = w.getPersistentDataContainer().get(k, PersistentDataType.INTEGER);
        if (v != null && v == version) return false;
        w.getPersistentDataContainer().set(k, PersistentDataType.INTEGER, version);
        return true;
    }
}
