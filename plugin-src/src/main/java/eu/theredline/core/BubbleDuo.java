package eu.theredline.core;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Two balls that meet have a little chat: two written lines, no AI, shown to both owners in their own language. Not often,
 * so that it stays a nice surprise and doesn't fill the chat.
 */
final class BubbleDuo {
    private static final int DIALOGUES = 24;
    private static final double NEAR = 6;
    private static final long PAUSE_MS = 4 * 60_000, CHECK_TICKS = 20L * 15, ANSWER_TICKS = 60L;
    private static final double CHANCE = 0.35;

    private final RedlineCore plugin;
    private final Bubble bubble;

    BubbleDuo(RedlineCore plugin, Bubble bubble) {
        this.plugin = plugin;
        this.bubble = bubble;
    }

    void start() {
        Bukkit.getScheduler().runTaskTimer(plugin, this::check, CHECK_TICKS, CHECK_TICKS);
    }

    private void check() {
        long now = System.currentTimeMillis();
        List<Player> free = new ArrayList<>();
        for (Player p : Bukkit.getOnlinePlayers()) {
            Bubble.Buddy b = bubble.buddyOf(p);
            if (b != null && b.body != null && b.body.isValid() && !b.stowed && b.task == null && now >= b.nextDuo) free.add(p);
        }
        for (int i = 0; i < free.size(); i++) {
            Player a = free.get(i);
            Bubble.Buddy ba = bubble.buddyOf(a);
            if (now < ba.nextDuo) continue;
            for (int j = i + 1; j < free.size(); j++) {
                Player c = free.get(j);
                Bubble.Buddy bc = bubble.buddyOf(c);
                if (now < bc.nextDuo || !ba.body.getWorld().equals(bc.body.getWorld())) continue;
                if (ba.body.getLocation().distanceSquared(bc.body.getLocation()) > NEAR * NEAR) continue;
                // they're together, but not every time
                ba.nextDuo = bc.nextDuo = now + (ThreadLocalRandom.current().nextDouble() < CHANCE ? PAUSE_MS : CHECK_TICKS * 50);
                if (ba.nextDuo - now == PAUSE_MS) talk(a, ba, c, bc);
                break;
            }
        }
    }

    private void talk(Player a, Bubble.Buddy ba, Player c, Bubble.Buddy bc) {
        boolean flip = ThreadLocalRandom.current().nextBoolean();
        Player first = flip ? c : a, second = flip ? a : c;
        Bubble.Buddy bFirst = flip ? bc : ba, bSecond = flip ? ba : bc;
        String key = "bub.duo." + (1 + ThreadLocalRandom.current().nextInt(DIALOGUES));
        bubble.duoLine(first, bFirst, second, key + ".a");
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (first.isOnline() && second.isOnline()) bubble.duoLine(second, bSecond, first, key + ".b");
        }, ANSWER_TICKS);
    }
}
