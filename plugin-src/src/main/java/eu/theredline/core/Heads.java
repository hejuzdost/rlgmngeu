package eu.theredline.core;

import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.entity.Player;
import org.bukkit.inventory.meta.SkullMeta;

/**
 * Player heads without pointless Mojang lookups. Paper's setOwningPlayer on someone who is not online stores only
 * the UUID, and the server then asks Mojang's session server for that UUID's skin. Our cracked (offline-mode)
 * players have UUIDs Mojang has never heard of, so every such head was a wasted request - and while Mojang is down
 * or rate-limits us, each one ends in an error in the console ("Got an error with a html body connecting to
 * sessionserver.mojang.com..."). Here a head of someone online carries their profile as it is now (with the skin
 * they wear), a premium account is still looked up, and anyone else gets a complete profile (UUID and name) that
 * Paper never resolves.
 */
final class Heads {
    private Heads() {
    }

    static void owner(SkullMeta sm, OfflinePlayer op) {
        if (op == null) return;
        Player online = op.getPlayer();
        if (online != null) {
            sm.setPlayerProfile(online.getPlayerProfile());
            return;
        }
        // a real Mojang account (version 4 UUID): its skin can be looked up
        if (op.getUniqueId().version() == 4) {
            sm.setOwningPlayer(op);
            return;
        }
        String name = op.getName();
        if (name == null || name.isBlank()) return;
        sm.setPlayerProfile(Bukkit.createProfile(op.getUniqueId(), name));
    }
}
