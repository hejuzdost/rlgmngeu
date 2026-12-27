package eu.theredline.core;

import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.block.Biome;
import org.bukkit.generator.BiomeParameterPoint;
import org.bukkit.generator.BiomeProvider;
import org.bukkit.generator.ChunkGenerator;
import org.bukkit.generator.WorldInfo;

import java.util.List;
import java.util.Random;

/** Generates nothing: the maps are built by code on an empty world. */
public final class VoidGenerator extends ChunkGenerator {
    @Override public boolean shouldGenerateNoise() { return false; }
    @Override public boolean shouldGenerateSurface() { return false; }
    @Override public boolean shouldGenerateBedrock() { return false; }
    @Override public boolean shouldGenerateCaves() { return false; }
    @Override public boolean shouldGenerateDecorations() { return false; }
    @Override public boolean shouldGenerateMobs() { return false; }
    @Override public boolean shouldGenerateStructures() { return false; }

    @Override
    public BiomeProvider getDefaultBiomeProvider(WorldInfo info) {
        return new NoStrongholds(info.vanillaBiomeProvider());
    }

    @Override
    public Location getFixedSpawnLocation(World world, Random random) {
        return new Location(world, 0.5, 65, 20.5);
    }

    /**
     * The biomes stay as they always were, but the world claims to have only the void. For any other biome the server looks
     * for places for 128 strongholds the moment a world is made, even when it is to have no structures. It does so on the
     * very thread that gets the chunks ready for players (the VPS has a single one), and until a chunk is ready nothing
     * sent after it arrives: opening a game with a few new worlds left everyone who had just been teleported stuck, in the
     * old place or in a cage, with no shop and no items, for ten seconds and more.
     */
    private static final class NoStrongholds extends BiomeProvider {
        private final BiomeProvider vanilla;

        NoStrongholds(BiomeProvider vanilla) {
            this.vanilla = vanilla;
        }

        @Override public Biome getBiome(WorldInfo info, int x, int y, int z) { return vanilla.getBiome(info, x, y, z); }
        @Override public Biome getBiome(WorldInfo info, int x, int y, int z, BiomeParameterPoint at) { return vanilla.getBiome(info, x, y, z); }
        @Override public List<Biome> getBiomes(WorldInfo info) { return List.of(Biome.THE_VOID); }
    }
}
