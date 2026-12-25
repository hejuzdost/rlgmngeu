package eu.theredline.core.spb;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.World;

import java.util.Random;

/**
 * The look of a player's Speed Builders island: what surrounds the 7 x 7 build area, which itself is always the same
 * so that nobody builds on anything else. The first three are free for VIP, all of them for VIP+, and everyone can buy
 * them for coins for good.
 */
public enum SbStyle {
    CLASSIC(0, 0, Material.PRISMARINE, "grass_block", "sand", "dark_prismarine", "dirt", "prismarine", "dark_prismarine", "sea_lantern"),
    FIELD(1500, 1, Material.HAY_BLOCK, "grass_block", "coarse_dirt", "oak_planks", "dirt", "dirt", "coarse_dirt", "glowstone"),
    ICE(1500, 1, Material.BLUE_ICE, "snow_block", "packed_ice", "blue_ice", "snow_block", "packed_ice", "blue_ice", "sea_lantern"),
    DESERT(1500, 1, Material.CACTUS, "sand", "sandstone", "chiseled_sandstone", "sandstone", "sandstone", "smooth_sandstone", "glowstone"),
    CITY(4000, 2, Material.BRICKS, "gray_concrete", "smooth_stone", "yellow_concrete", "stone", "stone_bricks", "cracked_stone_bricks", "sea_lantern"),
    NETHER(4000, 2, Material.CRIMSON_NYLIUM, "crimson_nylium", "blackstone", "gilded_blackstone", "netherrack", "netherrack", "nether_bricks", "shroomlight"),
    REDLINE(6000, 2, Material.REDSTONE_BLOCK, "black_concrete", "red_concrete", "redstone_block", "polished_blackstone", "red_nether_bricks", "polished_blackstone_bricks", "redstone_lamp[lit=true]");

    /** Coins to buy it for good; what VIP tier gets it free. */
    public final int price, freeTier;
    public final Material icon;
    private final String top, edge, frame, under, deep, deep2, light;

    SbStyle(int price, int freeTier, Material icon, String top, String edge, String frame, String under, String deep, String deep2, String light) {
        this.price = price;
        this.freeTier = freeTier;
        this.icon = icon;
        this.top = top;
        this.edge = edge;
        this.frame = frame;
        this.under = under;
        this.deep = deep;
        this.deep2 = deep2;
        this.light = light;
    }

    public String top() { return top; }
    public String edge() { return edge; }
    public String frame() { return frame; }
    public String under() { return under; }
    public String deep() { return deep; }
    public String deep2() { return deep2; }

    public String key() {
        return "spb.style." + name().toLowerCase();
    }

    public static SbStyle of(String name) {
        if (name != null) for (SbStyle s : values()) if (s.name().equalsIgnoreCase(name)) return s;
        return CLASSIC;
    }

    private static void put(World w, int x, int y, int z, String s) {
        w.getBlockAt(x, y, z).setBlockData(Bukkit.createBlockData("minecraft:" + s), false);
    }

    /**
     * Makes the island round (cx, cz), floor level y - 1. {@code size} is the island's radius and {@code half} half
     * the build area. (sx, sz) is where its builder stands, relative to the middle: nothing is put in their way there.
     */
    public void paint(World w, int cx, int y, int cz, int size, int half, double sx, double sz, Random r) {
        for (int dx = -size - 1; dx <= size + 1; dx++) for (int dz = -size - 1; dz <= size + 1; dz++) {
            for (int k = y - 14; k <= y + 6; k++) if (Math.max(Math.abs(dx), Math.abs(dz)) > half || k < y) {
                if (!w.getBlockAt(cx + dx, k, cz + dz).getType().isAir()) w.getBlockAt(cx + dx, k, cz + dz).setType(Material.AIR, false);
            }
            double d = Math.hypot(dx, dz);
            if (d > size + 0.4) continue;
            int depth = 2 + (int) Math.round((size - d) * 0.9) + r.nextInt(2);
            boolean area = Math.abs(dx) <= half && Math.abs(dz) <= half;
            for (int k = 1; k <= depth; k++) {
                String block = k == 1 ? (area ? "grass_block" : d > size - 1.2 ? edge : top) : k < 3 ? under : r.nextInt(5) == 0 ? deep2 : deep;
                put(w, cx + dx, y - k, cz + dz, block);
            }
            if (Math.max(Math.abs(dx), Math.abs(dz)) == half + 1) put(w, cx + dx, y - 1, cz + dz, frame);
        }
        put(w, cx, y - 2, cz, light.startsWith("redstone") ? "sea_lantern" : light);
        if (this == REDLINE) stripes(w, cx, y, cz, size, half);
        decorate(w, cx, y, cz, size, half, sx, sz, r);
    }

    /** Red lines across the black: the Redline look. */
    private void stripes(World w, int cx, int y, int cz, int size, int half) {
        for (int dx = -size; dx <= size; dx++) for (int dz = -size; dz <= size; dz++) {
            double d = Math.hypot(dx, dz);
            if (d > size - 1.2 || Math.max(Math.abs(dx), Math.abs(dz)) <= half + 1) continue;
            if (Math.floorMod(dx + dz, 4) == 0) put(w, cx + dx, y - 1, cz + dz, "red_concrete");
        }
    }

    private void decorate(World w, int cx, int y, int cz, int size, int half, double sx, double sz, Random r) {
        // the four corners take the bigger things, the rest of the ring small ones
        int c = half + 2;
        for (int[] at : new int[][]{{c, c}, {-c, c}, {c, -c}, {-c, -c}}) {
            if (Math.hypot(at[0] - sx, at[1] - sz) < 2.6) continue;
            corner(w, cx + at[0], y, cz + at[1]);
        }
        for (int dx = -size; dx <= size; dx++) for (int dz = -size; dz <= size; dz++) {
            double d = Math.hypot(dx, dz);
            if (d > size + 0.4 || Math.max(Math.abs(dx), Math.abs(dz)) <= half + 1 || Math.hypot(dx - sx, dz - sz) < 2.2) continue;
            if (Math.abs(dx) == c && Math.abs(dz) == c) continue;
            if (r.nextInt(100) >= smallChance()) continue;
            String s = small(r);
            if (s != null) put(w, cx + dx, y, cz + dz, s);
        }
    }

    public int smallChance() {
        return switch (this) {
            case FIELD -> 45;
            case ICE, DESERT, NETHER -> 22;
            case CITY -> 8;
            case CLASSIC -> 10;
            default -> 0;
        };
    }

    /** Something low to walk through or round. */
    public String small(Random r) {
        return switch (this) {
            case FIELD -> switch (r.nextInt(6)) {
                case 0 -> "poppy";
                case 1 -> "dandelion";
                case 2 -> "cornflower";
                default -> "short_grass";
            };
            case ICE -> "snow[layers=" + (1 + r.nextInt(2)) + "]";
            case DESERT -> r.nextInt(3) == 0 ? "dead_bush" : "short_dry_grass";
            case NETHER -> r.nextBoolean() ? "crimson_roots" : "crimson_fungus";
            case CITY -> r.nextBoolean() ? "potted_poppy" : "potted_dandelion";
            case CLASSIC -> "sea_pickle[pickles=" + (1 + r.nextInt(3)) + ",waterlogged=false]";
            default -> null;
        };
    }

    public void corner(World w, int x, int y, int z) {
        switch (this) {
            case CLASSIC -> {
                put(w, x, y, z, "prismarine_wall");
                put(w, x, y + 1, z, "sea_lantern");
            }
            case FIELD -> {
                // a scarecrow on a hay bale
                put(w, x, y, z, "hay_block");
                put(w, x, y + 1, z, "oak_fence");
                put(w, x, y + 2, z, "carved_pumpkin");
            }
            case ICE -> {
                put(w, x, y, z, "packed_ice");
                put(w, x, y + 1, z, "blue_ice");
                put(w, x, y + 2, z, "blue_ice");
                put(w, x, y + 3, z, "sea_lantern");
            }
            case DESERT -> {
                put(w, x, y, z, "cactus");
                put(w, x, y + 1, z, "cactus");
                put(w, x, y + 2, z, "cactus");
            }
            case CITY -> {
                // a street lamp
                for (int k = 0; k < 3; k++) put(w, x, y + k, z, "iron_bars");
                put(w, x, y + 3, z, "sea_lantern");
                put(w, x, y + 4, z, "smooth_stone_slab");
            }
            case NETHER -> {
                put(w, x, y, z, "basalt");
                put(w, x, y + 1, z, "basalt");
                put(w, x, y + 2, z, "shroomlight");
                put(w, x, y + 3, z, "crimson_roots");
            }
            case REDLINE -> {
                put(w, x, y, z, "polished_blackstone");
                put(w, x, y + 1, z, "polished_blackstone");
                put(w, x, y + 2, z, "red_stained_glass");
                put(w, x, y + 3, z, "redstone_lamp[lit=true]");
            }
        }
    }
}
