package eu.theredline.core;

import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.entity.Item;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerFishEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.util.Vector;

import java.time.Duration;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

/** Lobby fishing: every catch is sold instantly for coins. */
public final class Fishing implements Listener {
    /** {@code min}..{@code max} coins, {@code minCm}..{@code maxCm} long (0 = not a fish). */
    record Fish(String id, String color, int weight, int min, int max, Material icon, int tier, int minCm, int maxCm) {}

    static final List<Fish> FISH = List.of(
            new Fish("boot", "<dark_gray>", 30, 1, 1, Material.LEATHER_BOOTS, 0, 0, 0),
            new Fish("minnow", "<gray>", 300, 3, 5, Material.COD, 1, 4, 10),
            new Fish("perch", "<gray>", 220, 4, 6, Material.COD, 1, 15, 35),
            new Fish("sardine", "<gray>", 180, 4, 7, Material.TROPICAL_FISH, 1, 12, 22),
            new Fish("trout", "<green>", 100, 8, 12, Material.SALMON, 2, 30, 70),
            new Fish("bass", "<green>", 80, 9, 13, Material.COD, 2, 30, 65),
            new Fish("salmon", "<aqua>", 45, 16, 22, Material.SALMON, 3, 50, 110),
            new Fish("koi", "<aqua>", 35, 20, 28, Material.TROPICAL_FISH, 3, 40, 90),
            new Fish("golden_carp", "<light_purple>", 15, 45, 60, Material.GOLD_INGOT, 4, 60, 120),
            new Fish("puffer_king", "<light_purple>", 8, 55, 75, Material.PUFFERFISH, 4, 40, 80),
            new Fish("leviathan", "<gold>", 5, 150, 200, Material.NAUTILUS_SHELL, 5, 150, 400));

    private final RedlineCore plugin;

    public Fishing(RedlineCore plugin) {
        this.plugin = plugin;
    }

    @EventHandler
    public void onFish(PlayerFishEvent e) {
        Player p = e.getPlayer();
        if (!plugin.lobby().isLobby(p.getWorld())) return;
        switch (e.getState()) {
            case FISHING -> e.getHook().setWaitTime(100, 300);
            case CAUGHT_ENTITY -> e.setCancelled(true);
            case CAUGHT_FISH -> {
                if (e.getCaught() instanceof Item it) it.remove();
                e.setExpToDrop(0);
                reward(p, e.getHook().getLocation());
            }
            default -> {}
        }
    }

    private void reward(Player p, Location hook) {
        ThreadLocalRandom r = ThreadLocalRandom.current();
        int total = FISH.stream().mapToInt(Fish::weight).sum();
        int n = r.nextInt(total);
        Fish fish = FISH.get(0);
        for (Fish f : FISH) {
            if (n < f.weight()) {
                fish = f;
                break;
            }
            n -= f.weight();
        }
        // half the fish's value (about 10 a minute, like the games), at most 600 a day (stops AFK fishing macros)
        int coins = (int) plugin.dailyAllowance(p, "fish", Vip.cap(p, 600), Math.max(1, r.nextInt(fish.min(), fish.max() + 1) / 2));
        if (coins == 0) Lang.msg(p, "eco.limit");
        PlayerData d = plugin.data(p);
        d.fishCaught++;
        int cm = fish.maxCm() > 0 ? r.nextInt(fish.minCm(), fish.maxCm() + 1) : 0;
        if (coins > 0) plugin.gameCoins(p, coins, fish.color() + Lang.t(p, "fish." + fish.id()) + (cm > 0 ? " <gray>(" + cm + " cm)" : ""));
        if (cm > d.bestFishCm) {
            // a new personal record for the Hall of Fame
            d.bestFishCm = cm;
            d.bestFish = fish.id();
            plugin.dataStore().markDirty();
            Lang.msg(p, "fish.record", fish.color() + Lang.t(p, "fish." + fish.id()), cm);
        }

        // the catch jumps out of the water toward the player, then vanishes
        Item shown = hook.getWorld().dropItem(hook, new ItemStack(fish.icon()));
        shown.setCanPlayerPickup(false);
        shown.setCanMobPickup(false);
        Vector toward = p.getLocation().toVector().subtract(hook.toVector()).multiply(0.08).setY(0.45);
        shown.setVelocity(toward);
        Bukkit.getScheduler().runTaskLater(plugin, shown::remove, 22L);
        hook.getWorld().spawnParticle(Particle.SPLASH, hook, 25, .3, .1, .3, .1);

        if (fish.tier() >= 3) {
            Lang.msg(p, "fish.caught", Lang.t(p, "fish.tier." + fish.tier()), fish.color() + Lang.t(p, "fish." + fish.id()), coins);
            hook.getWorld().spawnParticle(Particle.HAPPY_VILLAGER, hook, 15, .4, .3, .4, 0);
        }
        if (fish.tier() >= 4) {
            p.showTitle(Title.title(Text.mm(fish.color() + "<bold>" + Lang.t(p, "fish." + fish.id())), Text.mm(Lang.t(p, "fish.title.sub", Lang.t(p, "fish.tier." + fish.tier()), coins)),
                    Title.Times.times(Duration.ofMillis(150), Duration.ofMillis(2200), Duration.ofMillis(500))));
            Sfx.play(p, Sfx.ACHIEVEMENT, 0.8f, 1.3f);
        } else {
            p.playSound(p.getLocation(), Sound.ENTITY_FISHING_BOBBER_RETRIEVE, 1f, 1.2f);
        }
        if (fish.tier() == 5) {
            for (Player o : plugin.gameLobby().around(p)) Lang.msg(o, "fish.broadcast", Disguise.shown(p), fish.color() + "<bold>" + Lang.t(o, "fish." + fish.id()) + "</bold>");
        }
    }
}
