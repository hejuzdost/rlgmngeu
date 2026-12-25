package eu.theredline.core;

import ac.grim.grimac.api.GrimAbstractAPI;
import ac.grim.grimac.api.GrimAPIProvider;
import ac.grim.grimac.api.GrimUser;
import ac.grim.grimac.api.event.events.FlagEvent;
import ac.grim.grimac.api.event.events.GrimTransactionReceivedEvent;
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
                    || ac.onFlag(user.getUniqueId(), user.getName(), user.getWorldName(), check.getCheckName(), check.isExperimental(), user.getTransactionPing(), user.getBrand(), verbose.get()));
            // Grim asks every player's game something every tick: when the answers stop for a while, it is lag
            api.getEventBus().get(GrimTransactionReceivedEvent.class).onTransactionReceived(plugin, (user, id, own, time) -> {
                if (user.getUniqueId() != null) ac.onAnswer(user.getUniqueId());
            });
            ac.hooked(hook);
        }));
    }

    String version() {
        return api.getGrimVersion();
    }

    /** No chat alerts straight from Grim for this player (/grim alerts turns them back on). */
    void quiet(UUID u) {
        GrimUser user = api.getGrimUser(u);
        if (user != null && api.getAlertManager().hasAlertsEnabled(user)) api.getAlertManager().setAlertsEnabled(user, false, true);
    }

    void updatePermissions(UUID u) {
        GrimUser user = api.getGrimUser(u);
        if (user != null) user.updatePermissions();
    }
}
