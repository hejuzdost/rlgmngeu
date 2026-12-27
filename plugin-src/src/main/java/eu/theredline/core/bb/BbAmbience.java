package eu.theredline.core.bb;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.entity.Player;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

/** What a plot sounds like: a sound of a place or a music disc, heard by everyone while the plot is judged. */
final class BbAmbience {
    /** @param loop a long sound played once (or null), @param now short ones that come at random, about every {@code every} calls of {@link #tick} */
    record Kind(Material icon, String cs, String en, boolean music, Sound loop, float volume, int every, Sound... now) {}

    static final List<Kind> ALL = List.of(
            new Kind(Material.OAK_SAPLING, "Les", "Forest", false, null, 0.6f, 5, Sound.ENTITY_PARROT_AMBIENT, Sound.BLOCK_POPLAR_LEAVES_AMBIENT, Sound.ENTITY_BEE_LOOP, Sound.ENTITY_PARROT_AMBIENT),
            new Kind(Material.WHEAT, "Farma", "Farm", false, null, 0.6f, 5, Sound.ENTITY_COW_AMBIENT, Sound.ENTITY_SHEEP_AMBIENT, Sound.ENTITY_CHICKEN_AMBIENT, Sound.ENTITY_PIG_AMBIENT, Sound.ENTITY_HORSE_AMBIENT),
            new Kind(Material.WATER_BUCKET, "Pod vodou", "Underwater", false, Sound.AMBIENT_UNDERWATER_LOOP, 0.9f, 10, Sound.AMBIENT_UNDERWATER_LOOP_ADDITIONS, Sound.ENTITY_DOLPHIN_AMBIENT_WATER, Sound.BLOCK_BUBBLE_COLUMN_UPWARDS_AMBIENT),
            new Kind(Material.CAMPFIRE, "Oheň", "Campfire", false, null, 1f, 3, Sound.BLOCK_CAMPFIRE_CRACKLE, Sound.BLOCK_FIRE_AMBIENT),
            new Kind(Material.LIGHTNING_ROD, "Bouřka", "Thunderstorm", false, null, 0.5f, 3, Sound.WEATHER_RAIN, Sound.WEATHER_RAIN, Sound.WEATHER_RAIN, Sound.WEATHER_RAIN, Sound.ENTITY_LIGHTNING_BOLT_THUNDER),
            new Kind(Material.SKELETON_SKULL, "Strašidelné", "Spooky", false, Sound.AMBIENT_SOUL_SAND_VALLEY_LOOP, 0.9f, 12, Sound.AMBIENT_CAVE, Sound.ENTITY_WITCH_AMBIENT, Sound.ENTITY_WOLF_AMBIENT, Sound.AMBIENT_SOUL_SAND_VALLEY_MOOD),
            new Kind(Material.STONE, "Jeskyně", "Cave", false, null, 0.8f, 9, Sound.AMBIENT_CAVE, Sound.BLOCK_POINTED_DRIPSTONE_DRIP_WATER, Sound.BLOCK_POINTED_DRIPSTONE_DRIP_WATER, Sound.ENTITY_BAT_AMBIENT),
            new Kind(Material.NETHERRACK, "Peklo", "Nether", false, Sound.AMBIENT_NETHER_WASTES_LOOP, 0.9f, 12, Sound.AMBIENT_NETHER_WASTES_ADDITIONS, Sound.ENTITY_GHAST_AMBIENT, Sound.BLOCK_LAVA_POP),
            new Kind(Material.ENDER_EYE, "Vesmír", "Space", false, Sound.AMBIENT_WARPED_FOREST_LOOP, 0.9f, 12, Sound.BLOCK_BEACON_AMBIENT, Sound.BLOCK_BEACON_ACTIVATE, Sound.BLOCK_CONDUIT_AMBIENT),
            new Kind(Material.AMETHYST_SHARD, "Kouzla", "Magic", false, null, 0.8f, 3, Sound.BLOCK_AMETHYST_BLOCK_CHIME, Sound.BLOCK_AMETHYST_BLOCK_RESONATE, Sound.BLOCK_ENCHANTMENT_TABLE_USE, Sound.BLOCK_AMETHYST_BLOCK_CHIME),
            new Kind(Material.ANVIL, "Dílna", "Workshop", false, null, 0.4f, 4, Sound.BLOCK_ANVIL_USE, Sound.BLOCK_PISTON_EXTEND, Sound.BLOCK_PISTON_CONTRACT, Sound.BLOCK_GRINDSTONE_USE, Sound.BLOCK_WOOD_PLACE, Sound.BLOCK_LAVA_EXTINGUISH),
            new Kind(Material.MINECART, "Vlak", "Train", false, Sound.ENTITY_MINECART_INSIDE, 0.7f, 14, Sound.BLOCK_BELL_USE, Sound.BLOCK_LAVA_EXTINGUISH),
            disc(Material.MUSIC_DISC_CAT, "Cat", Sound.MUSIC_DISC_CAT), disc(Material.MUSIC_DISC_BLOCKS, "Blocks", Sound.MUSIC_DISC_BLOCKS), disc(Material.MUSIC_DISC_CHIRP, "Chirp", Sound.MUSIC_DISC_CHIRP),
            disc(Material.MUSIC_DISC_FAR, "Far", Sound.MUSIC_DISC_FAR), disc(Material.MUSIC_DISC_MALL, "Mall", Sound.MUSIC_DISC_MALL), disc(Material.MUSIC_DISC_MELLOHI, "Mellohi", Sound.MUSIC_DISC_MELLOHI),
            disc(Material.MUSIC_DISC_STAL, "Stal", Sound.MUSIC_DISC_STAL), disc(Material.MUSIC_DISC_WAIT, "Wait", Sound.MUSIC_DISC_WAIT), disc(Material.MUSIC_DISC_OTHERSIDE, "Otherside", Sound.MUSIC_DISC_OTHERSIDE),
            disc(Material.MUSIC_DISC_PIGSTEP, "Pigstep", Sound.MUSIC_DISC_PIGSTEP), disc(Material.MUSIC_DISC_RELIC, "Relic", Sound.MUSIC_DISC_RELIC), disc(Material.MUSIC_DISC_LAVA_CHICKEN, "Lava Chicken", Sound.MUSIC_DISC_LAVA_CHICKEN));

    private static Kind disc(Material icon, String name, Sound s) {
        return new Kind(icon, name, name, true, s, 0.7f, 0);
    }

    private static final SoundCategory CAT = SoundCategory.RECORDS;

    /** Who hears what right now. */
    private final Map<UUID, Kind> heard = new HashMap<>();

    void play(Player p, Kind k) {
        stop(p);
        if (k == null) return;
        heard.put(p.getUniqueId(), k);
        if (k.loop != null) p.playSound(p, k.loop, CAT, k.volume, 1f);
        else p.playSound(p, k.now[0], CAT, k.volume, 1f);
    }

    void stop(Player p) {
        if (heard.remove(p.getUniqueId()) != null) p.stopSound(CAT);
    }

    /** Four times a second: now and then one of the short sounds, at another pitch every time. */
    void tick() {
        ThreadLocalRandom r = ThreadLocalRandom.current();
        heard.entrySet().removeIf(e -> Bukkit.getPlayer(e.getKey()) == null);
        heard.forEach((u, k) -> {
            if (k.every > 0 && r.nextInt(k.every) == 0)
                Bukkit.getPlayer(u).playSound(Bukkit.getPlayer(u), k.now[r.nextInt(k.now.length)], CAT, k.volume * (0.6f + r.nextFloat() * 0.4f), 0.85f + r.nextFloat() * 0.3f);
        });
    }
}
