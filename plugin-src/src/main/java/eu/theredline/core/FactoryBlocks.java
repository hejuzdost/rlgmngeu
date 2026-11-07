package eu.theredline.core;

import org.bukkit.Instrument;
import org.bukkit.Material;
import org.bukkit.Note;
import org.bukkit.World;
import org.bukkit.block.data.BlockData;
import org.bukkit.block.data.type.NoteBlock;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockPhysicsEvent;
import org.bukkit.event.block.NotePlayEvent;

import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;

/**
 * Redline Factory's own blocks without a mod: note block states that are hardly ever seen in survival (the
 * mob head instruments: a note block only gets them with a head on top) get their own models in the pack's
 * note_block blockstates; every other state keeps the normal note block. Block i of FactoryArt.BLOCKS is
 * instrument HEADS[i / 50], note (i % 50) / 2, powered i % 2 == 1. In the factory world note blocks never
 * update (no neighbour can change their state) and never play.
 */
public final class FactoryBlocks implements Listener {
    private static final Instrument[] HEADS = {Instrument.ZOMBIE, Instrument.SKELETON, Instrument.CREEPER, Instrument.DRAGON,
            Instrument.WITHER_SKELETON, Instrument.PIGLIN, Instrument.CUSTOM_HEAD};
    private static final Map<String, BlockData> DATA = new HashMap<>();

    private final Predicate<World> factoryWorld;

    public FactoryBlocks(Predicate<World> factoryWorld) {
        this.factoryWorld = factoryWorld;
    }

    private static int index(String id) {
        for (int i = 0; i < FactoryArt.BLOCKS.size(); i++) if (FactoryArt.BLOCKS.get(i).id().equals(id)) return i;
        throw new IllegalArgumentException("no factory block " + id);
    }

    private static NoteBlock state(int i) {
        NoteBlock nb = (NoteBlock) Material.NOTE_BLOCK.createBlockData();
        nb.setInstrument(HEADS[i / 50]);
        nb.setNote(new Note((i % 50) / 2));
        nb.setPowered(i % 2 == 1);
        return nb;
    }

    /** The block data of a factory block ("rf_floor"...). */
    public static BlockData of(String id) {
        return DATA.computeIfAbsent(id, k -> state(index(k)));
    }

    /** "instrument=zombie,note=3,powered=false" */
    private static String key(BlockData d) {
        String s = d.getAsString();
        int a = s.indexOf('['), b = s.lastIndexOf(']');
        return a < 0 ? "" : s.substring(a + 1, b);
    }

    /** assets/minecraft/blockstates/note_block.json: every state, ours with their models. */
    public static String blockstates() {
        Map<String, String> custom = new HashMap<>();
        List<FactoryArt.Block> blocks = FactoryArt.BLOCKS;
        for (int i = 0; i < blocks.size(); i++) custom.put(key(state(i)), "rlgmng:block/factory/" + blocks.get(i).id());
        Set<String> keys = new LinkedHashSet<>();
        for (Instrument in : Instrument.values()) for (int n = 0; n <= 24; n++) for (boolean p : new boolean[]{false, true}) {
            try {
                NoteBlock nb = (NoteBlock) Material.NOTE_BLOCK.createBlockData();
                nb.setInstrument(in);
                nb.setNote(new Note(n));
                nb.setPowered(p);
                keys.add(key(nb));
            } catch (RuntimeException ignored) {
                // not a note block instrument in this version
            }
        }
        StringBuilder sb = new StringBuilder("{\"variants\":{");
        boolean first = true;
        for (String k : keys) {
            if (!first) sb.append(',');
            first = false;
            sb.append('"').append(k).append("\":{\"model\":\"").append(custom.getOrDefault(k, "minecraft:block/note_block")).append("\"}");
        }
        return sb.append("}}").toString();
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onPhysics(BlockPhysicsEvent e) {
        if (e.getBlock().getType() == Material.NOTE_BLOCK && factoryWorld.test(e.getBlock().getWorld())) e.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onNote(NotePlayEvent e) {
        if (factoryWorld.test(e.getBlock().getWorld())) e.setCancelled(true);
    }
}
