package eu.theredline.core.dis;

/**
 * The viewing room of Katastrofy: a stadium hanging above the map. A ring of stands steps down towards a wide open
 * middle, so from every seat the eye falls at an angle onto the map and the players still in it; four balconies
 * with glass floors reach out over the edge; a colonnade with a lit crown runs round the top, and an outer wall with
 * windows and battlements closes it in. Plain Java (no server) so that it can be drawn and checked from every side.
 */
final class DisLobby {
    interface Put {
        void put(int x, int y, int z, String block);
    }

    /** The open middle and the outside of the stands; the step from one tier to the next. */
    static final int INNER = 30, OUTER = 42, BAND = 4, RISE = 2;

    private DisLobby() {}

    /** The height of the floor at a distance from the middle (base = the lowest tier). */
    static int floor(int base, double r) {
        if (r < INNER) return base;
        return base + RISE * Math.min(3, (int) ((r - INNER) / BAND));
    }

    /** Where people arrive: on the middle tier, looking in. */
    static int spawnRadius() {
        return INNER + BAND + 2;
    }

    private static String cardinal(double x, double z, boolean outward) {
        String f = Math.abs(x) > Math.abs(z) ? (x > 0 ? "east" : "west") : (z > 0 ? "south" : "north");
        if (outward) return f;
        return switch (f) {
            case "east" -> "west";
            case "west" -> "east";
            case "south" -> "north";
            default -> "south";
        };
    }

    static void build(Put p, int base) {
        int top = floor(base, OUTER);
        // ---- the stands: tiers stepping up outwards, a row of seats at the back of each
        for (int x = -OUTER - 2; x <= OUTER + 2; x++) for (int z = -OUTER - 2; z <= OUTER + 2; z++) {
            double r = Math.hypot(x, z);
            if (r < INNER - 0.5 || r > OUTER + 0.5) continue;
            int y = floor(base, r);
            for (int k = base - 1; k < y; k++) p.put(x, k, z, "polished_deepslate");
            boolean aisle = Math.abs(x) <= 1 || Math.abs(z) <= 1;
            int ring = (int) Math.floor(r);
            String floorBlock = aisle ? "red_concrete" : ring % 4 == 0 && (x + z) % 7 == 0 ? "sea_lantern" : (ring / BAND) % 2 == 0 ? "polished_andesite" : "smooth_stone";
            p.put(x, y, z, floorBlock);
            // the back row of each tier: seats looking in (and steps up to the next one)
            double inBand = (r - INNER) % BAND;
            if (r >= INNER && r < OUTER - 0.5 && inBand >= BAND - 1) p.put(x, y + 1, z, (aisle ? "red_nether_brick" : "dark_oak") + "_stairs[facing=" + cardinal(x, z, true) + "]");
        }
        // ---- the edge over the open middle: a glass railing, barriers above it so nobody falls
        for (int x = -INNER - 1; x <= INNER + 1; x++) for (int z = -INNER - 1; z <= INNER + 1; z++) {
            double r = Math.hypot(x, z);
            if (r < INNER - 0.5 || r >= INNER + 0.5) continue;
            if (balcony(x, z)) continue;
            p.put(x, base, z, "polished_blackstone_bricks");
            p.put(x, base + 1, z, "light_blue_stained_glass");
            for (int k = 2; k <= 4; k++) p.put(x, base + k, z, "barrier");
        }
        // ---- four balconies reaching out over the middle, glass floors to look straight down
        for (int q = 0; q < 4; q++) {
            double a = Math.PI / 4 + q * Math.PI / 2;
            for (double d = INNER - 9; d <= INNER + 0.5; d += 0.5) for (double w = -3; w <= 3; w += 0.5) {
                int x = (int) Math.round(Math.cos(a) * d - Math.sin(a) * w), z = (int) Math.round(Math.sin(a) * d + Math.cos(a) * w);
                boolean edge = Math.abs(w) >= 2.6 || d <= INNER - 8.6;
                p.put(x, base - 1, z, "polished_deepslate");
                p.put(x, base, z, edge ? "polished_blackstone_bricks" : Math.abs(w) <= 1 ? "glass" : "polished_andesite");
                if (edge) {
                    p.put(x, base + 1, z, "light_blue_stained_glass");
                    for (int k = 2; k <= 4; k++) p.put(x, base + k, z, "barrier");
                } else for (int k = 1; k <= 4; k++) p.put(x, base + k, z, "air");
            }
            // lanterns on posts at the tip
            for (int s = -1; s <= 1; s += 2) {
                int x = (int) Math.round(Math.cos(a) * (INNER - 8.5) - Math.sin(a) * 2.5 * s), z = (int) Math.round(Math.sin(a) * (INNER - 8.5) + Math.cos(a) * 2.5 * s);
                p.put(x, base + 1, z, "polished_blackstone_wall");
                p.put(x, base + 2, z, "polished_blackstone_wall");
                p.put(x, base + 3, z, "lantern[hanging=false]");
            }
            // the brackets under it
            for (double d = INNER - 7; d <= INNER - 1; d += 0.5) {
                int x = (int) Math.round(Math.cos(a) * d), z = (int) Math.round(Math.sin(a) * d);
                int drop = (int) Math.round((d - (INNER - 8)) * 0.6);
                for (int k = 2; k <= 1 + drop; k++) p.put(x, base - k, z, "polished_blackstone_bricks");
            }
        }
        // ---- the outer wall: windows, red bands, battlements, arches at the four gates
        for (int x = -OUTER - 3; x <= OUTER + 3; x++) for (int z = -OUTER - 3; z <= OUTER + 3; z++) {
            double r = Math.hypot(x, z);
            if (r < OUTER + 0.5 || r >= OUTER + 2.5) continue;
            boolean gate = Math.abs(x) <= 2 || Math.abs(z) <= 2;
            int wallTop = top + 7;
            for (int y = base - 1; y <= wallTop; y++) {
                int h = y - top;
                String b = h == 3 || h == 7 ? "red_nether_bricks" : "deepslate_bricks";
                if (h >= 5 && h <= 6 && Math.floorMod((int) Math.round(Math.atan2(z, x) * 40), 5) == 0) b = "tinted_glass";
                // open arches to look out of, with barriers in them: nobody walks out into the sky
                if (gate && h >= 1 && h <= 4) b = h == 4 ? "chiseled_polished_blackstone" : "barrier";
                p.put(x, y, z, b);
            }
            if (Math.floorMod(x + z, 2) == 0) p.put(x, wallTop + 1, z, "polished_deepslate_wall");
        }
        // ---- the colonnade on the top tier with a lit crown
        int crown = top + 8;
        for (int i = 0; i < 24; i++) {
            double a = Math.PI * 2 * i / 24;
            int x = (int) Math.round(Math.cos(a) * (OUTER - 2)), z = (int) Math.round(Math.sin(a) * (OUTER - 2));
            p.put(x, top, z, "chiseled_quartz_block");
            for (int y = top + 1; y < crown; y++) p.put(x, y, z, "quartz_pillar");
            p.put(x, crown, z, "chiseled_quartz_block");
            p.put(x, crown + 1, z, "sea_lantern");
        }
        for (int x = -OUTER; x <= OUTER; x++) for (int z = -OUTER; z <= OUTER; z++) {
            double r = Math.hypot(x, z);
            if (r < OUTER - 2.5 || r >= OUTER - 1.5) continue;
            p.put(x, crown, z, "polished_blackstone_bricks");
            if (Math.floorMod(x * 3 + z, 9) == 0) p.put(x, crown - 1, z, "lantern[hanging=true]");
        }
        // a roof over the outer ring: from the crown to the wall
        for (int x = -OUTER - 3; x <= OUTER + 3; x++) for (int z = -OUTER - 3; z <= OUTER + 3; z++) {
            double r = Math.hypot(x, z);
            if (r < OUTER - 1.5 || r >= OUTER + 0.5) continue;
            p.put(x, crown, z, "dark_prismarine");
        }
        // ---- light poles in the stands
        for (int i = 0; i < 16; i++) {
            double a = Math.PI * 2 * i / 16 + Math.PI / 16;
            int x = (int) Math.round(Math.cos(a) * (INNER + BAND - 1)), z = (int) Math.round(Math.sin(a) * (INNER + BAND - 1));
            int y = floor(base, Math.hypot(x, z));
            p.put(x, y + 1, z, "polished_blackstone_wall");
            p.put(x, y + 2, z, "polished_blackstone_wall");
            p.put(x, y + 3, z, "lantern[hanging=false]");
        }
    }

    /** Where a balcony meets the edge: the railing is left out there. */
    private static boolean balcony(int x, int z) {
        for (int q = 0; q < 4; q++) {
            double a = Math.PI / 4 + q * Math.PI / 2;
            double along = x * Math.cos(a) + z * Math.sin(a), across = -x * Math.sin(a) + z * Math.cos(a);
            if (along > 0 && Math.abs(across) <= 2.4) return true;
        }
        return false;
    }
}
