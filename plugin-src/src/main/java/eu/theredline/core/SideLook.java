package eu.theredline.core;

/** What the board on the right looks like in each place: the name on its head, the colour and the picture. */
public enum SideLook {
    LOBBY("RLGMNG.EU", 0xF03A44, "crest"),
    SURVIVAL("SURVIVAL", 0x5CCB4E, "g_survival"),
    BUBBLE("BUBLINA", "BUBBLES", 0xC06BFF, "side_bubble"),
    SKYBLOCK("SKYBLOCK", 0x4FC3F0, "g_skyblock"),
    FACTORY("REDLINE FACTORY", 0xF2B430, "g_factory"),
    PARKOUR("PARKOUR", 0x58D88A, "g_parkour"),
    PARTY("PARTY GAMES", 0xFF9A2E, "g_pg"),
    SPY("FIND THE SPY", 0x3FC8D8, "g_spy"),
    DISASTERS("KATASTROFY", "DISASTERS", 0xF0582A, "g_dis"),
    AFK("AFK", 0x9AA4B2, "ui_lock"),
    TOWER("ROGUELIKE TOWER", 0xFF7A3B, "tw_tower"),
    BEDWARS("BEDWARS", 0xFFCF3A, "g_bw"),
    BUILD("BUILD BATTLE", 0xE97AE6, "g_bb"),
    PILLARS("PILLARS", 0xA97BFF, "g_pillars"),
    SPEED("SPEED BUILDERS", 0x45D4E6, "g_spb"),
    DUELS("DUELS", 0xF0465A, "duels_ranked");

    private final String cs, en;
    /** The colour of the game. */
    public final int colour;
    /** The flat icon of the pack on the head. */
    final String icon;

    SideLook(String name, int colour, String icon) {
        this(name, name, colour, icon);
    }

    SideLook(String cs, String en, int colour, String icon) {
        this.cs = cs;
        this.en = en;
        this.colour = colour;
        this.icon = icon;
    }

    public String title(Lang.Language l) {
        return l == Lang.Language.CS ? cs : en;
    }

    /** The colour as a tag. */
    public String tag() {
        return String.format("<#%06x>", colour);
    }

    /** The game by its name or key, as {@link Spectate} and the queues know it. */
    static SideLook of(Object game) {
        if (game instanceof eu.theredline.core.bw.BedWars) return BEDWARS;
        if (game instanceof eu.theredline.core.bb.BuildBattle) return BUILD;
        if (game instanceof eu.theredline.core.pl.Pillars) return PILLARS;
        if (game instanceof eu.theredline.core.spb.SpeedBuilders) return SPEED;
        if (game instanceof eu.theredline.core.spy.SpyGame) return SPY;
        if (game instanceof eu.theredline.core.dis.Disasters) return DISASTERS;
        if (game instanceof PartyGames) return PARTY;
        if (game instanceof Duels) return DUELS;
        return LOBBY;
    }
}
