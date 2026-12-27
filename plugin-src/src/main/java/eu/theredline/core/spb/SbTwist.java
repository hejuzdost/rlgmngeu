package eu.theredline.core.spb;

/** The Guardian's whims: one of them changes a round. */
enum SbTwist {
    /** A short look, but more time to build. */
    GLIMPSE,
    /** Wrong blocks among the right ones. */
    JUNK,
    /** Hardly any gravity. */
    MOON,
    /** Building in the dark. */
    NIGHT,
    /** The Guardian mixes everyone's hotbar now and then. */
    SHUFFLE,
    /** He sneezes, and a few blocks of every build fly off. */
    SNEEZE,
    /** Once somebody is done, the others have ten seconds. */
    IMPATIENT,
    /** Halfway through everyone moves on to the next island and finishes that one. */
    SWAP,
    /** Two builders go at once. */
    HUNGRY,
    /** While the music plays everyone builds; when it stops, nobody may move. */
    STATUES,
    /** Hens land on the islands and stand in the way. */
    HENS,
    /** What is missing shows for a moment, twice. */
    ECHO;

    String key() {
        return "spb.whim." + name().toLowerCase();
    }
}
