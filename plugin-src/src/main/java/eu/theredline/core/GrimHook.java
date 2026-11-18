package eu.theredline.core;

import ac.grim.grimac.api.GrimAbstractAPI;
import ac.grim.grimac.api.GrimAPIProvider;
import ac.grim.grimac.api.GrimUser;
import ac.grim.grimac.api.event.events.FlagEvent;
import org.bukkit.Bukkit;

import java.util.UUID;

/** Everything that touches GrimAC's API, loaded only when GrimAC is there (see AntiCheat). */
final class GrimHook {
    private final GrimAbstractAPI api;

    private GrimHook(GrimAbstractAPI api) {
        this.api = api;
    }

    static void start(RedlineCore plugin, AntiCheat ac) {
        GrimAPIProvider.getAsync().thenAccept(api -> Bukkit.getScheduler().runTask(plugin, () -> {
            GrimHook hook = new GrimHook(api);
            // flags come on the player's network thread: AntiCheat.onFlag only reads thread-safe state
            // (the verbose text is only built when the flag counts: Grim's supplier handler, its string one is deprecated)
            api.getEventBus().get(FlagEvent.class).onFlagSupplier(plugin, (user, check, verbose, cancelled) -> cancelled
                    || ac.onFlag(user.getUniqueId(), user.getName(), user.getWorldName(), check.getCheckName(), (int) Math.round(check.getViolations()), verbose.get()));
            ac.hooked(hook);
        }));
    }

    String version() {
        return api.getGrimVersion();
    }

    void updatePermissions(UUID u) {
        GrimUser user = api.getGrimUser(u);
        if (user != null) user.updatePermissions();
    }
}
