package eu.theredline.core.spb;

/** Mischief the red button does to whoever pressed it. */
enum SbTrick {
    /** Ink in the eyes for three seconds. */
    INK,
    /** Hens land on the island and get in the way. */
    HENS,
    /** Turned round. */
    SPIN,
    /** The hotbar mixed. */
    MIX,
    /** Thrown up in the air. */
    HOP;

    String key() {
        return "spb.trick." + name().toLowerCase();
    }
}
