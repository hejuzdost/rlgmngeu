package eu.theredline.core;

import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.Tag;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.Bisected;
import org.bukkit.block.data.BlockData;
import org.bukkit.block.data.Directional;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.util.BoundingBox;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;

/**
 * She builds simple houses out of what the player carries: every block comes out of their inventory and half an energy goes
 * with it. The ground is left alone: she only fills air and plants, never breaks anything and never builds on someone
 * else's land. Glass, doors, ladders and torches are a bonus: what's missing just stays an opening.
 */
final class BubbleBuild {
    private enum Need {
        PLANKS(false), LOG(false), STONE(false), GLASS(true), DOOR(true), LADDER(true), TORCH(true);

        final boolean optional;

        Need(boolean optional) {
            this.optional = optional;
        }
    }

    /** One block of a plan. x to the player's right, z straight ahead, y up from their feet. */
    private record Spot(int x, int y, int z, Need need) {}

    /** One block in the world. */
    record Piece(Block block, Need need, BlockFace facing) {
        boolean foundation() {
            return facing == BlockFace.DOWN;
        }
    }

    private record Plan(String id, int level, List<Spot> spots, int x1, int x2, int z1, int z2, int top) {}

    private static final Set<Material> STONES = Set.of(Material.COBBLESTONE, Material.STONE, Material.STONE_BRICKS, Material.COBBLED_DEEPSLATE,
            Material.DEEPSLATE_BRICKS, Material.ANDESITE, Material.DIORITE, Material.GRANITE, Material.TUFF, Material.BRICKS, Material.MOSSY_COBBLESTONE);
    private static final int DEEPEST_FOUNDATION = 3, STEPS_PER_BLOCK = 3, STUCK_STEPS = 50, MOST_TRIES = 60;
    private static final double REACH = 13;

    private final RedlineCore plugin;
    private final Bubble bubble;
    private final List<Plan> plans = List.of(shelter(), cabin(), tower());

    BubbleBuild(RedlineCore plugin, Bubble bubble) {
        this.plugin = plugin;
        this.bubble = bubble;
    }

    // ---------------------------------------------------------------- the plans

    private static void put(List<Spot> s, int x, int y, int z, Need n) {
        s.removeIf(o -> o.x() == x && o.y() == y && o.z() == z);
        s.add(new Spot(x, y, z, n));
    }

    /** A small first night hut: 5 x 5, planks all round, a door and a light. */
    private static Plan shelter() {
        List<Spot> s = new ArrayList<>();
        for (int y = 0; y <= 2; y++) for (int x = -2; x <= 2; x++) for (int z = 2; z <= 6; z++) if (Math.abs(x) == 2 || z == 2 || z == 6) put(s, x, y, z, Need.PLANKS);
        for (int x = -2; x <= 2; x++) for (int z = 2; z <= 6; z++) put(s, x, 3, z, Need.PLANKS);
        put(s, 0, 0, 2, Need.DOOR);
        put(s, 0, 1, 2, Need.DOOR);
        put(s, -2, 1, 4, Need.GLASS);
        put(s, 2, 1, 4, Need.GLASS);
        put(s, 0, 0, 5, Need.TORCH);
        return new Plan("shelter", 1, s, -2, 2, 2, 6, 3);
    }

    /** A proper cabin: 7 x 7, log corners, windows on three sides and a pitched roof. */
    private static Plan cabin() {
        List<Spot> s = new ArrayList<>();
        for (int y = 0; y <= 3; y++) for (int x = -3; x <= 3; x++) for (int z = 2; z <= 8; z++) {
            boolean wallX = Math.abs(x) == 3, wallZ = z == 2 || z == 8;
            if (wallX && wallZ) put(s, x, y, z, Need.LOG);
            else if (wallX || wallZ) put(s, x, y, z, Need.PLANKS);
        }
        put(s, 0, 0, 2, Need.DOOR);
        put(s, 0, 1, 2, Need.DOOR);
        for (int y = 1; y <= 2; y++) {
            for (int z : new int[]{4, 6}) {
                put(s, -3, y, z, Need.GLASS);
                put(s, 3, y, z, Need.GLASS);
            }
            put(s, -1, y, 8, Need.GLASS);
            put(s, 1, y, 8, Need.GLASS);
            put(s, -2, y, 2, Need.GLASS);
            put(s, 2, y, 2, Need.GLASS);
        }
        // the roof steps up to a ridge running front to back, with an overhang, and closed gables
        for (int k = 0; k <= 4; k++) {
            int y = 4 + k;
            for (int z = 1; z <= 9; z++) {
                put(s, 4 - k, y, z, Need.PLANKS);
                put(s, k - 4, y, z, Need.PLANKS);
            }
            for (int x = k - 3; x <= 3 - k; x++) {
                put(s, x, y, 2, Need.PLANKS);
                put(s, x, y, 8, Need.PLANKS);
            }
        }
        put(s, -2, 0, 5, Need.TORCH);
        put(s, 2, 0, 5, Need.TORCH);
        return new Plan("cabin", 5, s, -4, 4, 1, 9, 8);
    }

    /** A lookout: 5 x 5 of stone, nine high, a ladder inside, a platform and battlements. */
    private static Plan tower() {
        List<Spot> s = new ArrayList<>();
        for (int y = 0; y <= 8; y++) for (int x = -2; x <= 2; x++) for (int z = 2; z <= 6; z++) if (Math.abs(x) == 2 || z == 2 || z == 6) put(s, x, y, z, Need.STONE);
        put(s, 0, 0, 2, Need.DOOR);
        put(s, 0, 1, 2, Need.DOOR);
        for (int y : new int[]{3, 6}) {
            put(s, -2, y, 4, Need.GLASS);
            put(s, 2, y, 4, Need.GLASS);
            put(s, 0, y, 2, Need.GLASS);
        }
        for (int x = -1; x <= 1; x++) for (int z = 3; z <= 5; z++) if (x != 0 || z != 5) put(s, x, 8, z, Need.STONE);
        for (int x = -2; x <= 2; x++) for (int z = 2; z <= 6; z++) if ((Math.abs(x) == 2 || z == 2 || z == 6) && (x + z) % 2 == 0) put(s, x, 9, z, Need.STONE);
        for (int y = 0; y <= 8; y++) put(s, 0, y, 5, Need.LADDER);
        put(s, -1, 0, 4, Need.TORCH);
        put(s, 1, 9, 4, Need.TORCH);
        return new Plan("tower", 10, s, -2, 2, 2, 6, 9);
    }

    // ---------------------------------------------------------------- materials

    private static Predicate<Material> matches(Need n) {
        return switch (n) {
            case PLANKS -> m -> Tag.PLANKS.isTagged(m);
            case LOG -> m -> Tag.LOGS.isTagged(m) || Tag.PLANKS.isTagged(m);
            case STONE -> STONES::contains;
            case GLASS -> m -> m == Material.GLASS || m.name().endsWith("_STAINED_GLASS");
            case DOOR -> m -> Tag.WOODEN_DOORS.isTagged(m);
            case LADDER -> m -> m == Material.LADDER;
            case TORCH -> m -> m == Material.TORCH;
        };
    }

    private static int have(Player p, Predicate<Material> what) {
        int n = 0;
        for (ItemStack it : p.getInventory().getStorageContents()) if (it != null && what.test(it.getType())) n += it.getAmount();
        return n;
    }

    /** One item out of the inventory; what it was. For the corner logs, real logs first. */
    private static Material take(Player p, Need n) {
        Predicate<Material> what = matches(n);
        if (n == Need.LOG && have(p, m -> Tag.LOGS.isTagged(m)) > 0) what = m -> Tag.LOGS.isTagged(m);
        ItemStack[] all = p.getInventory().getStorageContents();
        for (int i = 0; i < all.length; i++) {
            ItemStack it = all[i];
            if (it == null || !what.test(it.getType())) continue;
            Material m = it.getType();
            it.setAmount(it.getAmount() - 1);
            p.getInventory().setItem(i, it.getAmount() > 0 ? it : null);
            return m;
        }
        return null;
    }

    // ---------------------------------------------------------------- starting

    private Plan plan(String id) {
        for (Plan x : plans) if (x.id().equals(id)) return x;
        return null;
    }

    /** Task "build": checks the level, the place and the materials before the first block. */
    void start(Player p, Bubble.Buddy b, String target, boolean quiet) {
        Plan plan = plan(target == null ? "" : target);
        if (plan == null) plan = plans.get(0);
        if (BubbleLevels.level(plugin.data(p)) < plan.level()) {
            bubble.sayLine(p, b, "bub.build.level", Lang.t(p, "bub.build." + plan.id() + ".name"), plan.level());
            return;
        }
        if (p.getWorld().getEnvironment() != World.Environment.NORMAL || !p.getLocation().getBlock().getRelative(BlockFace.DOWN).getType().isSolid()) {
            bubble.sayLine(p, b, "bub.build.notnow");
            return;
        }
        BlockFace ahead = p.getFacing();
        if (ahead != BlockFace.NORTH && ahead != BlockFace.SOUTH && ahead != BlockFace.EAST && ahead != BlockFace.WEST) ahead = BlockFace.NORTH;
        Block origin = p.getLocation().getBlock();
        Deque<Piece> pieces = new ArrayDeque<>();
        String problem = lay(p, plan, origin, ahead, pieces);
        if (problem != null) {
            bubble.sayLine(p, b, problem);
            return;
        }
        // what she needs, the optional bits don't count
        Map<Need, Integer> needed = new EnumMap<>(Need.class);
        for (Piece x : pieces) needed.merge(x.need(), 1, Integer::sum);
        int planks = needed.getOrDefault(Need.PLANKS, 0), logs = needed.getOrDefault(Need.LOG, 0), stone = needed.getOrDefault(Need.STONE, 0);
        int havePlanks = have(p, matches(Need.PLANKS)), haveLogs = have(p, m -> Tag.LOGS.isTagged(m));
        int missingWood = Math.max(0, planks - havePlanks) + Math.max(0, logs - Math.max(0, havePlanks - planks) - haveLogs);
        int missingStone = Math.max(0, stone - have(p, matches(Need.STONE)));
        if (missingWood > 0) {
            bubble.sayLine(p, b, "bub.build.need.wood", missingWood);
            return;
        }
        if (missingStone > 0) {
            bubble.sayLine(p, b, "bub.build.need.stone", missingStone);
            return;
        }
        Bubble.Task t = new Bubble.Task(Bubble.Kind.BUILD, "build a " + plan.id());
        t.pieces = pieces;
        t.cost = 1;
        t.stand = p.getLocation().clone();
        b.task = t;
        if (!quiet) bubble.sayLine(p, b, "bub.build.start", Lang.t(p, "bub.build." + plan.id() + ".name"), pieces.size());
    }

    /** Turns a plan into blocks in the world, bottom first. Returns what's wrong with the place, or null. */
    private String lay(Player p, Plan plan, Block origin, BlockFace ahead, Deque<Piece> out) {
        int fx = ahead.getModX(), fz = ahead.getModZ(), rx = -fz, rz = fx;
        if (origin.getY() + plan.top() >= origin.getWorld().getMaxHeight()) return "bub.build.blocked";
        // everything inside the outline has to be free, not only where the walls go
        for (int x = plan.x1(); x <= plan.x2(); x++) for (int z = plan.z1(); z <= plan.z2(); z++) for (int y = 0; y <= plan.top(); y++) {
            Block c = origin.getRelative(rx * x + fx * z, y, rz * x + fz * z);
            if (!free(c)) return "bub.build.blocked";
        }
        List<Piece> all = new ArrayList<>();
        BlockFace back = ahead.getOppositeFace();
        Need ground = plan.id().equals("tower") ? Need.STONE : Need.PLANKS;
        for (Spot s : plan.spots()) {
            Block c = origin.getRelative(rx * s.x() + fx * s.z(), s.y(), rz * s.x() + fz * s.z());
            if (!plugin.claims().canBuild(p, c.getLocation())) return "bub.build.claim";
            all.add(new Piece(c, s.need(), s.need() == Need.DOOR ? ahead : s.need() == Need.LADDER ? back : null));
            if (s.y() != 0 || s.need().optional && s.need() != Need.DOOR) continue;
            // walls stand on something: small dips get a foundation
            Block under = c.getRelative(BlockFace.DOWN);
            int depth = 0;
            while (!under.getType().isSolid()) {
                if (++depth > DEEPEST_FOUNDATION || !free(under) && !under.isLiquid()) return "bub.build.ground";
                if (!plugin.claims().canBuild(p, under.getLocation())) return "bub.build.claim";
                all.add(new Piece(under, ground, BlockFace.DOWN));
                under = under.getRelative(BlockFace.DOWN);
            }
        }
        all.sort(Comparator.comparingInt(x -> x.block().getY()));
        out.addAll(all);
        return null;
    }

    /** Air and things like grass and flowers. Water and lava aren't building ground. */
    private static boolean free(Block c) {
        return !c.isLiquid() && (c.getType().isAir() || c.isReplaceable());
    }

    // ---------------------------------------------------------------- building

    /** One step of the job; where she should go. */
    org.bukkit.Location step(Player p, Bubble.Buddy b, Bubble.Task t) {
        if (t.pieces.isEmpty()) {
            bubble.finish(p, b, t, true);
            bubble.sayLine(p, b, "bub.build.done");
            p.playSound(p.getLocation(), Sound.UI_TOAST_CHALLENGE_COMPLETE, 0.6f, 1.4f);
            return null;
        }
        Piece piece = t.pieces.peek();
        if (!piece.block().getWorld().equals(p.getWorld()) || piece.block().getLocation().distanceSquared(p.getLocation()) > 60 * 60) {
            bubble.sayLine(p, b, "bub.build.far");
            bubble.finish(p, b, t, true);
            return null;
        }
        // she stands where the player gave the order and reaches from there; if she can't get there, she hops over
        if (b.pos.distanceSquared(piece.block().getLocation()) > REACH * REACH) {
            if (++t.stuck > STUCK_STEPS) {
                b.body.teleport(t.stand);
                t.stuck = 0;
            }
            return t.stand;
        }
        t.stuck = 0;
        if (b.energy <= 0) {
            if (!t.paused) {
                t.paused = true;
                bubble.sayLine(p, b, "bub.build.hungry");
            }
            return t.stand;
        }
        t.paused = false;
        if (++t.work < STEPS_PER_BLOCK) return t.stand;
        t.work = 0;
        t.pieces.poll();
        place(p, b, t, piece);
        return t.stand;
    }

    private void place(Player p, Bubble.Buddy b, Bubble.Task t, Piece piece) {
        Block c = piece.block();
        if (!plugin.claims().canBuild(p, c.getLocation())) return;
        if (!piece.foundation() && !free(c)) return;
        if (piece.foundation() && !free(c) && !c.isLiquid()) return;
        BoundingBox box = BoundingBox.of(c);
        boolean occupied = !c.getWorld().getNearbyEntities(box, e -> e instanceof LivingEntity && !Bubble.isBody(e)).isEmpty();
        if (occupied && piece.need() != Need.TORCH && t.tries++ < MOST_TRIES) {
            // somebody's standing there: later
            t.pieces.addLast(piece);
            return;
        }
        if (occupied) return;
        // a door's upper half comes with the lower one, and nothing stands on air
        if ((piece.need() == Need.TORCH || piece.need() == Need.DOOR) && !c.getRelative(BlockFace.DOWN).getType().isSolid()) return;
        if (piece.need() == Need.LADDER && !c.getRelative(piece.facing().getOppositeFace()).getType().isSolid()) return;
        Material m = take(p, piece.need());
        if (m == null) {
            if (piece.need().optional) return;
            bubble.sayLine(p, b, "bub.build.out");
            bubble.finish(p, b, t, true);
            return;
        }
        if (piece.need() == Need.DOOR) {
            placeDoor(p, b, t, c, m, piece.facing());
            return;
        }
        c.setType(m, false);
        if (piece.need() == Need.LADDER) {
            BlockData data = c.getBlockData();
            if (data instanceof Directional d) {
                d.setFacing(piece.facing());
                c.setBlockData(d, false);
            }
        }
        placed(p, b, t, c);
    }

    /** The plan has two spots for a door: the lower sets both halves, the upper is already taken by then. */
    private void placeDoor(Player p, Bubble.Buddy b, Bubble.Task t, Block c, Material m, BlockFace facing) {
        Block up = c.getRelative(BlockFace.UP);
        BlockData lower = m.createBlockData();
        if (lower instanceof Directional d) d.setFacing(facing);
        if (lower instanceof Bisected h) h.setHalf(Bisected.Half.BOTTOM);
        BlockData upper = m.createBlockData();
        if (upper instanceof Directional d) d.setFacing(facing);
        if (upper instanceof Bisected h) h.setHalf(Bisected.Half.TOP);
        c.setBlockData(lower, false);
        up.setBlockData(upper, false);
        t.pieces.removeIf(x -> x.block().equals(up));
        placed(p, b, t, c);
        plugin.blockLog().bubblePlaced(up, p);
        plugin.jobs().markPlaced(up);
    }

    private void placed(Player p, Bubble.Buddy b, Bubble.Task t, Block c) {
        plugin.blockLog().bubblePlaced(c, p);
        plugin.jobs().markPlaced(c);
        t.done++;
        c.getWorld().spawnParticle(Particle.BLOCK, c.getLocation().add(0.5, 0.5, 0.5), 6, 0.25, 0.25, 0.25, c.getBlockData());
        c.getWorld().playSound(c.getLocation(), c.getBlockData().getSoundGroup().getPlaceSound(), 0.6f, 1.1f);
        // half an energy a block
        if (t.done % 2 == 0) bubble.setEnergy(p, b, b.energy - t.cost);
    }

    // ---------------------------------------------------------------- menu

    org.bukkit.inventory.ItemStack icon(Player p) {
        return Items.make(Material.BRICKS, Lang.t(p, "bub.menu.build.name"), Lang.lines(p, "bub.menu.build.lore"));
    }

    void menu(Player p, Bubble.Buddy b) {
        Menu m = Menu.paint(p, 3, Lang.t(p, "bub.build.title"));
        int level = BubbleLevels.level(plugin.data(p));
        int[] slots = {11, 13, 15};
        Material[] icons = {Material.OAK_PLANKS, Material.OAK_DOOR, Material.COBBLESTONE_WALL};
        for (int i = 0; i < plans.size(); i++) {
            Plan x = plans.get(i);
            Map<Need, Integer> needed = new EnumMap<>(Need.class);
            for (Spot s : x.spots()) needed.merge(s.need(), 1, Integer::sum);
            int wood = needed.getOrDefault(Need.PLANKS, 0) + needed.getOrDefault(Need.LOG, 0), stone = needed.getOrDefault(Need.STONE, 0);
            String id = x.id();
            List<String> lore = new ArrayList<>(Lang.lines(p, "bub.build." + id + ".lore"));
            lore.add("");
            lore.add(Lang.t(p, stone > 0 ? "bub.build.cost.stone" : "bub.build.cost.wood", stone > 0 ? stone : wood));
            lore.add(Lang.t(p, "bub.build.cost.energy", (wood + stone + 1) / 2));
            lore.add(level >= x.level() ? Lang.t(p, "bub.build.click") : Lang.t(p, "bub.build.locked", x.level()));
            m.set(slots[i], Items.make(icons[i], "<white><bold>" + Lang.t(p, "bub.build." + id + ".name"), lore), e -> {
                p.closeInventory();
                bubble.order(p, b, "build", id);
            });
        }
        m.set(22, Items.make(Material.ARROW, Lang.t(p, "word.back")), e -> bubble.menu(p));
        m.fill(Material.GRAY_STAINED_GLASS_PANE);
        p.openInventory(m.getInventory());
    }

    /** For the AI. */
    String forAi(Player p) {
        int level = BubbleLevels.level(plugin.data(p));
        List<String> can = new ArrayList<>();
        for (Plan x : plans) if (level >= x.level()) can.add(x.id().toLowerCase(Locale.ROOT));
        return String.join(", ", can);
    }
}
