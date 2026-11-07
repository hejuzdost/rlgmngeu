package eu.theredline.core;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Sound;
import org.bukkit.entity.Player;

import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Her voice: when she talks, a few short notes in the rhythm of a cartoon animal, longer for more words. Each personality
 * has its own instrument and pitch. Only her own player hears it, and it can be turned off in the menu.
 */
final class BubbleVoice {
    private record Voice(Sound sound, float low, float high, int gap) {}

    private static final Map<String, Voice> VOICES = Map.of(
            BubbleSoul.DEFAULT, new Voice(Sound.BLOCK_NOTE_BLOCK_PLING, 1.2f, 1.9f, 2),
            "sassy", new Voice(Sound.BLOCK_NOTE_BLOCK_BIT, 1.0f, 1.6f, 2),
            "lazy", new Voice(Sound.BLOCK_NOTE_BLOCK_BASS, 0.55f, 0.85f, 4),
            "wise", new Voice(Sound.BLOCK_NOTE_BLOCK_CHIME, 0.7f, 1.1f, 3),
            "dramatic", new Voice(Sound.BLOCK_NOTE_BLOCK_FLUTE, 0.7f, 1.7f, 3),
            "pirate", new Voice(Sound.BLOCK_NOTE_BLOCK_DIDGERIDOO, 0.6f, 1.0f, 3));
    private static final int MOST_NOTES = 7;

    private final RedlineCore plugin;

    BubbleVoice(RedlineCore plugin) {
        this.plugin = plugin;
    }

    void speak(Player p, Bubble.Buddy b, String text, boolean sulking) {
        PlayerData d = plugin.data(p);
        if (d.bubbleQuiet) return;
        Voice v = VOICES.get(BubbleSoul.personality(d.bubblePersonality).id());
        int notes = Math.min(MOST_NOTES, 2 + text.length() / 25);
        float mood = sulking ? 0.85f : 1f;
        for (int i = 0; i < notes; i++) {
            float pitch = (v.low() + ThreadLocalRandom.current().nextFloat() * (v.high() - v.low())) * mood;
            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                if (!p.isOnline()) return;
                Location at = !b.stowed && b.pos != null && b.pos.getWorld().equals(p.getWorld()) ? b.pos : p.getLocation();
                p.playSound(at, v.sound(), 0.55f, pitch);
            }, 1L + (long) i * v.gap());
        }
    }

    org.bukkit.inventory.ItemStack icon(Player p) {
        boolean quiet = plugin.data(p).bubbleQuiet;
        return Items.make(quiet ? org.bukkit.Material.GRAY_DYE : org.bukkit.Material.NOTE_BLOCK,
                Lang.t(p, quiet ? "bub.menu.voice.off" : "bub.menu.voice.on"), Lang.lines(p, "bub.menu.voice.lore"));
    }

    void toggle(Player p) {
        PlayerData d = plugin.data(p);
        d.bubbleQuiet = !d.bubbleQuiet;
        plugin.dataStore().markDirty();
    }
}
