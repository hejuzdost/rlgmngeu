package eu.theredline.core;

import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Material;
import org.bukkit.entity.Player;

/** Player ranks: the tag shown before names, and how much staff power they carry. */
public enum Rank {
    FOUNDER(100, "<gradient:#ff3b3b:#ffb03b><bold>FOUNDER</bold></gradient>", NamedTextColor.RED, Material.NETHER_STAR),
    MANAGEMENT(100, "<gradient:#7a5cff:#38b6ff><bold>MANAGEMENT</bold></gradient>", NamedTextColor.BLUE, Material.DIAMOND_BLOCK),
    ADMIN(90, "<red><bold>ADMIN</bold>", NamedTextColor.RED, Material.REDSTONE_BLOCK),
    MOD(70, "<dark_green><bold>MOD</bold>", NamedTextColor.GREEN, Material.EMERALD),
    HELPER(50, "<aqua><bold>HELPER</bold>", NamedTextColor.AQUA, Material.PRISMARINE_CRYSTALS),
    BUILDER(40, "<yellow><bold>BUILDER</bold>", NamedTextColor.YELLOW, Material.GOLDEN_PICKAXE),
    YOUTUBER(30, "<red><bold>YOU</bold><white><bold>TUBER</bold>", NamedTextColor.WHITE, Material.RED_CONCRETE),
    STREAMER(30, "<dark_purple><bold>STREAMER</bold>", NamedTextColor.LIGHT_PURPLE, Material.PURPLE_CONCRETE),
    VIP_PLUS(20, "<gold><bold>VIP+</bold>", NamedTextColor.GOLD, Material.GOLD_INGOT),
    VIP(10, "<green><bold>VIP</bold>", NamedTextColor.GREEN, Material.EMERALD_BLOCK),
    DEFAULT(0, "", NamedTextColor.GRAY, Material.PLAYER_HEAD);

    /** Staff levels used for permissions. */
    public static final int STAFF = 50, MODERATOR = 70, ADMINISTRATOR = 90;

    public final int level;
    public final String tag;
    public final NamedTextColor color;
    public final Material icon;

    Rank(int level, String tag, NamedTextColor color, Material icon) {
        this.level = level;
        this.tag = tag;
        this.color = color;
        this.icon = icon;
    }

    /** Founder or Management: the top of the team, the same rights for both. */
    public boolean top() {
        return level >= FOUNDER.level;
    }

    public String key() {
        return "rank." + name().toLowerCase();
    }

    /** "<red>Admin" style name for menus, in the viewer's language. */
    public String display(Player viewer) {
        return "<" + color.toString() + ">" + Lang.t(viewer, key());
    }

    public static Rank of(String id) {
        if (id == null) return DEFAULT;
        try {
            return valueOf(id.toUpperCase().replace("+", "_PLUS"));
        } catch (IllegalArgumentException e) {
            return DEFAULT;
        }
    }

    /**
     * The player's rank. Until they have logged in (AuthMe) it is DEFAULT: on a cracked server anyone can join with
     * a staff member's name, and must not get a single staff right before typing the password.
     */
    public static Rank of(Player p) {
        if (!RedlineCore.get().accounts().authenticated(p)) return DEFAULT;
        return raw(p);
    }

    /** The saved rank, logged in or not (only for keeping the LuckPerms group, never for rights). */
    public static Rank raw(Player p) {
        PlayerData d = RedlineCore.get().data(p);
        Rank r = of(d.rank);
        return r == DEFAULT ? timedVip(d) : r;
    }

    /** VIP or VIP+ given for a while (admin panel, crate), else DEFAULT. */
    public static Rank timedVip(PlayerData d) {
        if (d.vipUntil <= System.currentTimeMillis()) return DEFAULT;
        return "VIP_PLUS".equals(d.vipRank) ? VIP_PLUS : VIP;
    }

    /** The rank others see: none while disguised with /name. */
    public static Rank shown(Player p) {
        if (!RedlineCore.get().disguise().nicked(p)) return of(p);
        // nicked: the rank chosen for the nick (none, VIP or VIP+)
        Rank r = of(RedlineCore.get().data(p).nickRank);
        return r == VIP || r == VIP_PLUS ? r : DEFAULT;
    }

    /** Effective staff level: ops always count as administrators. */
    public static int level(Player p) {
        return Math.max(of(p).level, p.isOp() ? ADMINISTRATOR : 0);
    }
}
