package eu.theredline.core.bw;

import eu.theredline.core.Disguise;
import eu.theredline.core.Items;
import eu.theredline.core.Lang;
import eu.theredline.core.Text;
import org.bukkit.Bukkit;
import org.bukkit.FluidCollisionMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Interaction;
import org.bukkit.entity.Item;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.entity.Snowball;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.ProjectileHitEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.BoundingBox;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.IntPredicate;

/**
 * The Redline gadgets: the thief drone, the drill, the foam can, the jet pack, the turret and the bounce mine - and the
 * station the Mechanic drive puts down. All of it ends with the round (see {@link #clear}).
 */
final class BwGear implements Listener {
    enum Gadget {
        DRONE("bw_drone", "bw_drone", "<gold>", "Zlodějský dron", "Thief drone", "Doletí k nejbližšímu cizímu generátoru|a přinese ti, co u něj leží.|<dark_gray>Dá se sestřelit ranou.", "Flies to the nearest enemy generator|and brings you what lies there.|<dark_gray>A hit knocks it down.", Material.GOLD_INGOT, 6),
        DRILL("bw_drill", "bw_drill", "<red>", "Vrták", "Drill", "Namiř na obranu a prokousne se|sedmi bloky, i obsidiánem.|<dark_gray>Postel rozbít neumí, to je na tobě.", "Point it at a defence and it eats through|seven blocks, obsidian too.|<dark_gray>The bed itself is up to you.", Material.EMERALD, 1),
        FOAM("bw_foam", "bw_foam", "<aqua>", "Pěnový granát", "Foam grenade", "Kde dopadne, nafoukne se kopule z vaší|vlny. Kryt pro tebe, nebo pro postel.", "Where it lands a dome of your wool blows up.|Cover for you, or for the bed.", Material.GOLD_INGOT, 4),
        JET("bw_jet", "pl_jetpack", "<yellow>", "Raketový batoh", "Jet pack", "Dvě sekundy letíš, kam se díváš.|Zachrání tě i z pádu do prázdna.|<dark_gray>S Jádrem na zádech nejde.", "Two seconds of flight where you look.|Saves you from the void too.|<dark_gray>Not with the Core on your back.", Material.EMERALD, 2),
        TURRET("bw_turret", "pl_turret", "<white>", "Věžička", "Turret", "Postav ji na blok, 40 sekund střílí|po nepřátelích do 12 bloků.|<dark_gray>Tři rány ji rozbijí.", "Put it on a block, for 40 seconds it shoots|at enemies within 12 blocks.|<dark_gray>Three hits break it.", Material.GOLD_INGOT, 7),
        MINE("bw_mine", "pl_mine", "<light_purple>", "Odrazová mina", "Bounce mine", "Kdo na ni z nepřátel šlápne, vyletí|do vzduchu. Dobrá na most.", "An enemy who steps on it flies up|into the air. Good on a bridge.", Material.GOLD_INGOT, 3);

        final String tag, model, color, cs, en, whatCs, whatEn;
        final Material currency;
        final int price;

        Gadget(String tag, String model, String color, String cs, String en, String whatCs, String whatEn, Material currency, int price) {
            this.tag = tag;
            this.model = model;
            this.color = color;
            this.cs = cs;
            this.en = en;
            this.whatCs = whatCs;
            this.whatEn = whatEn;
            this.currency = currency;
            this.price = price;
        }

        static Gadget of(String tag) {
            for (Gadget g : values()) if (g.tag.equals(tag)) return g;
            return null;
        }
    }

    private static final class Turret {
        final BwTeam team;
        final ItemDisplay look;
        int hits = 3;

        Turret(BwTeam team, ItemDisplay look) {
            this.team = team;
            this.look = look;
        }
    }

    private static final class Drone {
        final UUID owner;
        final BwTeam team;
        final ItemDisplay look;
        final Interaction body;
        final Map<Material, Integer> loot = new HashMap<>();
        boolean down;

        Drone(UUID owner, BwTeam team, ItemDisplay look, Interaction body) {
            this.owner = owner;
            this.team = team;
            this.look = look;
            this.body = body;
        }
    }

    private static final Map<Material, Integer> BAG = Map.of(Material.IRON_INGOT, 40, Material.GOLD_INGOT, 12, Material.EMERALD, 2);

    private final BedWars bw;
    private final List<Step> running = new ArrayList<>();
    private final Map<Block, Turret> turrets = new HashMap<>();
    private final Map<UUID, Drone> drones = new HashMap<>();
    private final Map<UUID, BwTeam> foams = new HashMap<>();

    private static final class Step {
        final IntPredicate what;
        final int ticks;
        int n;

        Step(int ticks, IntPredicate what) {
            this.ticks = ticks;
            this.what = what;
        }
    }

    BwGear(BedWars bw) {
        this.bw = bw;
    }

    void start() {
        Bukkit.getPluginManager().registerEvents(this, bw.plugin());
        Bukkit.getScheduler().runTaskTimer(bw.plugin(), () -> {
            if (!bw.inRound()) return;
            for (Step s : List.copyOf(running)) if (!s.what.test(s.n) || ++s.n >= s.ticks) running.remove(s);
        }, 1L, 1L);
    }

    void clear() {
        running.clear();
        turrets.clear();
        drones.clear();
        foams.clear();
    }

    /** Runs {@code step} every tick with the count from 0 until it says false or the ticks are over. */
    private void run(int ticks, IntPredicate step) {
        running.add(new Step(ticks, step));
    }

    private static String t(Player p, String cs, String en) {
        return BwRedline.t(p, cs, en);
    }

    static ItemStack item(Player p, Gadget g) {
        List<String> lore = new ArrayList<>();
        for (String s : t(p, g.whatCs, g.whatEn).split("\\|")) lore.add(s.startsWith("<") ? s : "<gray>" + s);
        lore.add(t(p, "<dark_gray>Pravé tlačítko.", "<dark_gray>Right click."));
        return Items.tag(BwRedline.model(Items.make(Material.PAPER, g.color + "<bold>" + t(p, g.cs, g.en), lore), g.model), g.tag);
    }

    /** A right click with one of the gadgets; true when it was one (the click is used up). */
    boolean use(Player p, ItemStack it, Block clicked, BlockFace face) {
        Gadget g = Gadget.of(Items.tag(it));
        if (g == null) return false;
        if (!bw.fighting(p)) return true;
        boolean used = switch (g) {
            case DRONE -> drone(p);
            case DRILL -> drill(p);
            case FOAM -> foam(p, it);
            case JET -> jet(p);
            case TURRET -> turret(p, clicked, face);
            case MINE -> mine(p, clicked, face);
        };
        if (used) it.setAmount(it.getAmount() - 1);
        return true;
    }

    private void no(Player p, String cs, String en) {
        p.sendActionBar(Text.mm("<red>" + t(p, cs, en)));
        p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_BASS, 0.6f, 0.7f);
    }

    private static Vector flat(Vector v) {
        Vector f = v.clone().setY(0);
        return f.lengthSquared() < 1.0E-6 ? new Vector(0, 0, 1) : f.normalize();
    }

    // ---------------------------------------------------------------- the thief drone

    private List<Item> lying(BwTeam t) {
        List<Item> l = new ArrayList<>();
        Location g = bw.layout().generator(t);
        if (!g.getWorld().isChunkLoaded(g.getBlockX() >> 4, g.getBlockZ() >> 4)) return l;
        for (Entity e : g.getWorld().getNearbyEntities(g, 2.5, 2, 2.5)) if (e instanceof Item i && i.isValid() && BAG.containsKey(i.getItemStack().getType())) l.add(i);
        return l;
    }

    private boolean drone(Player p) {
        BwTeam mine = bw.teamOf(p);
        for (Drone d : drones.values()) if (d.owner.equals(p.getUniqueId())) {
            no(p, "Tvůj dron ještě letí", "Your drone is still out");
            return false;
        }
        BwTeam target = null;
        double best = 1e9;
        for (BwTeam t : bw.teamsInGame()) {
            int n = lying(t).stream().mapToInt(i -> i.getItemStack().getAmount()).sum();
            double d = bw.layout().generator(t).distanceSquared(p.getLocation());
            if (t == mine || n < 5 || d >= best) continue;
            best = d;
            target = t;
        }
        if (target == null) {
            no(p, "U cizích generátorů teď nic neleží", "Nothing lies at any enemy generator now");
            return false;
        }
        Location from = p.getEyeLocation().add(0, 0.6, 0);
        ItemDisplay look = bw.redline.show(from, "bw_drone", 1f);
        look.setTeleportDuration(2);
        Interaction body = bw.world().spawn(from, Interaction.class, i -> {
            i.setInteractionWidth(1.5f);
            i.setInteractionHeight(1.3f);
            i.setPersistent(false);
            i.setResponsive(true);
        });
        bw.track(body);
        Drone d = new Drone(p.getUniqueId(), mine, look, body);
        drones.put(body.getUniqueId(), d);
        BwTeam victim = target;
        Location there = bw.layout().generator(target).add(0, 1.6, 0);
        bw.world().playSound(from, Sound.ENTITY_BEE_LOOP_AGGRESSIVE, 1f, 1.5f);
        // out, two seconds of picking, back; then 25 s at the most
        int[] picking = {0};
        run(700, n -> {
            if (d.down || !look.isValid() || n >= 699) {
                crash(d);
                return false;
            }
            Player own = Bukkit.getPlayer(d.owner);
            boolean back = picking[0] >= 40;
            Location at = look.getLocation(), to = !back ? there : own != null && bw.fighting(own) ? own.getEyeLocation().add(0, 0.8, 0) : bw.layout().generator(mine).add(0, 1.5, 0);
            Vector v = to.toVector().subtract(at.toVector());
            double far = Math.hypot(v.getX(), v.getZ()), len = v.length();
            if (n % 8 == 0) bw.world().playSound(at, Sound.ENTITY_BEE_LOOP, 0.8f, 1.7f);
            if (len < 0.9) {
                if (back) {
                    hand(d, own);
                    return false;
                }
                if (picking[0]++ == 0) for (Player o : bw.players()) if (bw.teamOf(o) == victim) {
                    Text.msg(o, "<gold>" + t(o, "Dron týmu ", "A drone of team ") + mine.tag + Lang.t(o, mine.key()) + " <gold>" + t(o, "vám krade z generátoru, sestřel ho!", "is robbing your generator, knock it down!"));
                    o.playSound(o.getLocation(), Sound.BLOCK_NOTE_BLOCK_PLING, 1f, 0.6f);
                }
                if (picking[0] == 25) pick(d, victim);
                return true;
            }
            // high over the way, down only at the end
            double want = far > 8 ? Math.max(to.getY(), bw.layout().spawn(mine).getY()) + 9 : to.getY();
            Vector go = flat(v).multiply(Math.min(0.75, far));
            if (far < 0.05) go = new Vector();
            go.setY(Math.max(-0.7, Math.min(0.7, want - at.getY())));
            Location next = at.clone().add(go);
            if (far > 0.5) next.setYaw((float) Math.toDegrees(Math.atan2(-v.getX(), v.getZ())));
            next.setPitch(0);
            look.teleport(next);
            body.teleport(next.clone().add(0, -0.6, 0));
            return true;
        });
        return true;
    }

    private void pick(Drone d, BwTeam from) {
        for (Item i : lying(from)) {
            ItemStack s = i.getItemStack();
            int room = BAG.get(s.getType()) - d.loot.getOrDefault(s.getType(), 0), n = Math.min(room, s.getAmount());
            if (n <= 0) continue;
            d.loot.merge(s.getType(), n, Integer::sum);
            if (n == s.getAmount()) i.remove();
            else {
                s.setAmount(s.getAmount() - n);
                i.setItemStack(s);
            }
        }
        bw.world().playSound(d.look.getLocation(), Sound.ENTITY_ITEM_PICKUP, 1f, 0.8f);
    }

    private void hand(Drone d, Player own) {
        drones.remove(d.body.getUniqueId());
        Location at = d.look.getLocation();
        d.look.remove();
        d.body.remove();
        d.loot.forEach((m, n) -> {
            ItemStack s = new ItemStack(m, n);
            if (own != null && bw.fighting(own)) {
                own.getInventory().addItem(s).values().forEach(x -> own.getWorld().dropItem(own.getLocation(), x));
                own.sendMessage(Text.mm("<gold>+" + BwShop.currency(own, m, n)));
            } else at.getWorld().dropItem(at, s);
        });
        if (own != null) own.playSound(at, Sound.ENTITY_PLAYER_LEVELUP, 0.6f, 1.6f);
    }

    private void crash(Drone d) {
        drones.remove(d.body.getUniqueId());
        Location at = d.look.getLocation();
        if (d.look.isValid()) {
            bw.world().spawnParticle(Particle.EXPLOSION, at, 1);
            bw.world().playSound(at, Sound.ENTITY_ITEM_BREAK, 1f, 0.8f);
            d.loot.forEach((m, n) -> at.getWorld().dropItem(at, new ItemStack(m, n)));
        }
        d.look.remove();
        d.body.remove();
    }

    @EventHandler
    public void onHitDrone(io.papermc.paper.event.player.PrePlayerAttackEntityEvent e) {
        Drone d = drones.get(e.getAttacked().getUniqueId());
        if (d == null) return;
        e.setCancelled(true);
        Player p = e.getPlayer();
        if (!bw.fighting(p) || bw.teamOf(p) == d.team) return;
        d.down = true;
        bw.redline.gain(p, 10);
    }

    // ---------------------------------------------------------------- the drill

    private boolean drill(Player p) {
        Location eye = p.getEyeLocation();
        RayTraceResult r = bw.world().rayTraceBlocks(eye, eye.getDirection(), 5, FluidCollisionMode.NEVER, true);
        Block first = r == null ? null : r.getHitBlock();
        if (first == null || !bw.placedBlock(first)) {
            no(p, "Namiř na bloky, které postavili hráči", "Point it at blocks players have placed");
            return false;
        }
        Vector d = eye.getDirection();
        double ax = Math.abs(d.getX()), ay = Math.abs(d.getY()), az = Math.abs(d.getZ());
        BlockFace way = ay > ax && ay > az ? d.getY() > 0 ? BlockFace.UP : BlockFace.DOWN : ax > az ? d.getX() > 0 ? BlockFace.EAST : BlockFace.WEST : d.getZ() > 0 ? BlockFace.SOUTH : BlockFace.NORTH;
        Location at = first.getLocation().add(0.5, 0.5, 0.5).subtract(way.getDirection().multiply(0.9));
        at.setYaw(way.getModY() != 0 ? p.getLocation().getYaw() : (float) Math.toDegrees(Math.atan2(-way.getModX(), way.getModZ())));
        at.setPitch(way.getModY() * -90);
        ItemDisplay look = bw.redline.show(at, "bw_drill", 1f);
        look.setTeleportDuration(4);
        int[] eaten = {0};
        run(7 * 4 + 1, n -> {
            if (n % 4 != 0) return true;
            Block b = first.getRelative(way, n / 4);
            // the map itself (and a bed) stops it
            if (n / 4 >= 7 || !b.getType().isAir() && !bw.placedBlock(b)) {
                look.remove();
                bw.world().spawnParticle(Particle.SMOKE, b.getLocation().add(0.5, 0.5, 0.5), 12, 0.2, 0.2, 0.2, 0.02);
                return false;
            }
            if (!b.getType().isAir()) {
                bw.world().spawnParticle(Particle.BLOCK, b.getLocation().add(0.5, 0.5, 0.5), 25, 0.3, 0.3, 0.3, 0, b.getBlockData());
                bw.world().playSound(b.getLocation(), Sound.UI_STONECUTTER_TAKE_RESULT, 1f, 0.7f);
                scrap(b);
                if (bw.breakPlaced(b)) eaten[0]++;
            }
            bw.world().playSound(b.getLocation(), Sound.BLOCK_GRINDSTONE_USE, 0.6f, 1.6f);
            Location next = b.getLocation().add(0.5, 0.5, 0.5);
            next.setYaw(at.getYaw());
            next.setPitch(at.getPitch());
            look.teleport(next);
            return true;
        });
        return true;
    }

    // ---------------------------------------------------------------- the foam grenade

    private boolean foam(Player p, ItemStack it) {
        Snowball s = p.launchProjectile(Snowball.class, p.getLocation().getDirection().multiply(1.1));
        ItemStack look = it.clone();
        look.setAmount(1);
        s.setItem(look);
        foams.put(s.getUniqueId(), bw.teamOf(p));
        bw.world().playSound(p.getLocation(), Sound.ENTITY_SNOWBALL_THROW, 0.8f, 0.7f);
        return true;
    }

    @EventHandler
    public void onFoam(ProjectileHitEvent e) {
        BwTeam t = foams.remove(e.getEntity().getUniqueId());
        if (t == null || !bw.inRound()) return;
        Location at = e.getEntity().getLocation();
        Block c = e.getHitBlock() != null && e.getHitBlockFace() != null ? e.getHitBlock().getRelative(e.getHitBlockFace()) : at.getBlock();
        // on the ground, not on the wall it touched
        for (int i = 0; i < 3 && c.getRelative(0, -1, 0).getType().isAir(); i++) c = c.getRelative(0, -1, 0);
        Block mid = c;
        bw.world().playSound(at, Sound.ENTITY_PUFFER_FISH_BLOW_UP, 1.2f, 0.7f);
        run(5, n -> {
            for (int x = -3; x <= 3; x++) for (int z = -3; z <= 3; z++) {
                double d = Math.sqrt(x * x + z * z + n * n * 1.0);
                if (d > 3.3 || d <= 2.3) continue;
                Block b = mid.getRelative(x, n, z);
                BoundingBox box = BoundingBox.of(b);
                if (bw.players().stream().anyMatch(p -> bw.fighting(p) && p.getBoundingBox().overlaps(box))) continue;
                bw.placeBridge(b, t.wool());
            }
            bw.world().spawnParticle(Particle.CLOUD, mid.getLocation().add(0.5, n + 0.5, 0.5), 20, 1.4, 0.3, 1.4, 0.02);
            bw.world().playSound(mid.getLocation(), Sound.BLOCK_WOOL_PLACE, 1f, 0.8f + n * 0.12f);
            return true;
        });
    }

    // ---------------------------------------------------------------- the jet pack

    private boolean jet(Player p) {
        if (bw.redline.carries(p)) {
            no(p, "S Jádrem na zádech to nevzlétne", "It won't lift off with the Core");
            return false;
        }
        bw.world().playSound(p.getLocation(), Sound.ITEM_FIRECHARGE_USE, 1f, 0.8f);
        bw.redline.softLanding(p, 5000);
        run(40, n -> {
            if (!bw.fighting(p) || bw.redline.carries(p)) return false;
            Vector v = p.getLocation().getDirection().multiply(0.78);
            if (p.getLocation().getY() > bw.layout().buildTop) v.setY(Math.min(0, v.getY()));
            else v.setY(v.getY() + 0.12);
            p.setVelocity(v);
            p.setFallDistance(0);
            Location back = p.getLocation().add(0, 0.8, 0).subtract(flat(p.getLocation().getDirection()).multiply(0.35));
            bw.world().spawnParticle(Particle.FLAME, back, 4, 0.12, 0.1, 0.12, 0.02);
            bw.world().spawnParticle(Particle.SMOKE, back, 3, 0.12, 0.1, 0.12, 0.02);
            if (n % 5 == 0) bw.world().playSound(p.getLocation(), Sound.ENTITY_BLAZE_SHOOT, 0.35f, 1.6f);
            if (n == 39) p.addPotionEffect(new PotionEffect(PotionEffectType.SLOW_FALLING, 25, 0, true, false));
            return true;
        });
        return true;
    }

    // ---------------------------------------------------------------- turret, station, mine

    /** The free block on top of the block that was clicked, or null (with a word to the player). */
    private Block onTop(Player p, Block clicked, BlockFace face) {
        Block b = clicked == null || face != BlockFace.UP ? null : clicked.getRelative(BlockFace.UP);
        if (b != null && b.getType().isAir() && !bw.protectedSpot(b.getLocation())) return b;
        no(p, "Polož to shora na volný blok", "Put it on top of a free block");
        return null;
    }

    private boolean turret(Player p, Block clicked, BlockFace face) {
        Block b = onTop(p, clicked, face);
        if (b == null) return false;
        BoundingBox box = BoundingBox.of(b);
        if (bw.players().stream().anyMatch(o -> bw.fighting(o) && o.getBoundingBox().overlaps(box))) {
            no(p, "Někdo tam stojí", "Somebody stands there");
            return false;
        }
        if (!bw.placeBridge(b, Material.BARRIER)) return false;
        Location c = b.getLocation().add(0.5, 0.5, 0.5);
        ItemDisplay d = bw.redline.show(c, "pl_turret", 1f);
        d.setTeleportDuration(4);
        Turret t = new Turret(bw.teamOf(p), d);
        turrets.put(b, t);
        bw.world().playSound(c, Sound.BLOCK_PISTON_EXTEND, 0.8f, 1.5f);
        run(800, n -> {
            if (turrets.get(b) != t) return false;
            if (b.getType() != Material.BARRIER || n >= 799) {
                scrap(b);
                return false;
            }
            if (n % 16 == 0) shoot(p, t.team, d, c, 12, 1.5);
            return true;
        });
        return true;
    }

    private void shoot(Player owner, BwTeam team, ItemDisplay gun, Location c, double range, double damage) {
        Location from = c.clone().add(0, 0.2, 0);
        Player o = bw.players().stream().filter(x -> bw.teamOf(x) != team && bw.fighting(x) && !x.hasPotionEffect(PotionEffectType.INVISIBILITY) && x.getLocation().distanceSquared(c) < range * range && sees(from, x))
                .min(Comparator.comparingDouble(x -> x.getLocation().distanceSquared(c))).orElse(null);
        if (o == null) return;
        if (gun != null) {
            Location look = c.clone().setDirection(c.toVector().subtract(o.getEyeLocation().toVector()));
            look.setPitch(0);
            gun.teleport(look);
        }
        Vector v = o.getLocation().add(0, 1.1, 0).toVector().subtract(from.toVector());
        for (double k = 0.8; k < v.length(); k += 0.8) bw.world().spawnParticle(Particle.CRIT, from.clone().add(v.clone().normalize().multiply(k)), 1, 0, 0, 0, 0);
        bw.world().playSound(c, Sound.ENTITY_BLAZE_SHOOT, 0.4f, 1.9f);
        bw.hurt(owner, o, damage);
        bw.push(owner, o, flat(v).multiply(0.3).setY(0.2));
    }

    private boolean sees(Location from, Player o) {
        Vector v = o.getLocation().add(0, 1.1, 0).toVector().subtract(from.toVector());
        double len = v.length();
        if (len < 1) return true;
        v.normalize();
        // from just outside its own block
        return bw.world().rayTraceBlocks(from.clone().add(v.clone().multiply(0.9)), v, len - 0.9, FluidCollisionMode.NEVER, true) == null;
    }

    /** Takes a turret away; nothing happens where there is none. */
    void scrap(Block b) {
        Turret t = turrets.remove(b);
        if (t == null) return;
        t.look.remove();
        if (b.getType() == Material.BARRIER) bw.breakPlaced(b);
        bw.world().spawnParticle(Particle.LARGE_SMOKE, b.getLocation().add(0.5, 0.5, 0.5), 12, 0.3, 0.3, 0.3, 0.02);
        bw.world().playSound(b.getLocation(), Sound.ENTITY_ITEM_BREAK, 0.8f, 0.8f);
    }

    /** A left click on a turret: three of them break it. True = there was one. */
    boolean hitTurret(Player p, Block b) {
        Turret t = turrets.get(b);
        if (t == null) return false;
        if (t.team == bw.teamOf(p)) return true;
        bw.world().playSound(b.getLocation(), Sound.BLOCK_ANVIL_LAND, 0.4f, 1.7f);
        bw.world().spawnParticle(Particle.CRIT, b.getLocation().add(0.5, 0.7, 0.5), 8, 0.2, 0.2, 0.2, 0.1);
        if (--t.hits <= 0) scrap(b);
        return true;
    }

    /** The Mechanic's station: 14 seconds of healing and shooting; near their own bed it locks the bed for 20. */
    void station(Player p) {
        BwTeam team = bw.teamOf(p);
        Location c = p.getLocation().getBlock().getLocation().add(0.5, 0.5, 0.5);
        for (int i = 0; i < 4 && c.getBlock().getRelative(0, -1, 0).getType().isAir(); i++) c.subtract(0, 1, 0);
        ItemDisplay d = bw.redline.show(c, "bw_station", 1f);
        BedWars.TeamState s = bw.state(team);
        if (s.bed && bw.layout().bed(team).distanceSquared(c) < 16 * 16) {
            s.lockedUntil = bw.elapsed() + 20;
            for (Player o : bw.players()) if (bw.teamOf(o) == team) Text.msg(o, "<green>🛡 " + t(o, "Mechanik zamkl postel na 20 sekund.", "The Mechanic locked the bed for 20 seconds."));
        }
        bw.world().playSound(c, Sound.BLOCK_ANVIL_USE, 1f, 1.4f);
        run(280, n -> {
            if (!d.isValid()) return false;
            if (n % 20 == 0) {
                for (Player o : bw.players()) {
                    if (bw.teamOf(o) != team || !bw.fighting(o) || o.getLocation().distanceSquared(c) > 49) continue;
                    var max = o.getAttribute(org.bukkit.attribute.Attribute.MAX_HEALTH);
                    o.setHealth(Math.min(max == null ? 20 : max.getValue(), o.getHealth() + 2));
                    bw.world().spawnParticle(Particle.HEART, o.getLocation().add(0, 2.1, 0), 1);
                }
                for (int k = 0; k < 24; k++) {
                    double a = Math.PI * 2 * k / 24;
                    bw.world().spawnParticle(Particle.HAPPY_VILLAGER, c.clone().add(Math.cos(a) * 7, 0, Math.sin(a) * 7), 1, 0, 0, 0, 0);
                }
            }
            if (n % 14 == 0) shoot(p, team, null, c.clone().add(0, 0.6, 0), 11, 1.5);
            if (n >= 279) {
                d.remove();
                bw.world().spawnParticle(Particle.LARGE_SMOKE, c, 12, 0.3, 0.3, 0.3, 0.02);
            }
            return true;
        });
    }

    private boolean mine(Player p, Block clicked, BlockFace face) {
        Block b = onTop(p, clicked, face);
        if (b == null) return false;
        BwTeam team = bw.teamOf(p);
        Location c = b.getLocation().add(0.5, 0.5, 0.5);
        Block under = b.getRelative(BlockFace.DOWN);
        ItemDisplay d = bw.redline.show(c, "pl_mine", 0.9f);
        bw.world().playSound(c, Sound.BLOCK_TRIPWIRE_CLICK_ON, 0.8f, 1.4f);
        run(Integer.MAX_VALUE, n -> {
            if (!d.isValid() || !under.getType().isSolid() || !b.getType().isAir()) {
                d.remove();
                return false;
            }
            // a moment before it is live
            if (n < 15 || n % 2 != 0) return true;
            for (Player o : bw.players()) {
                Location l = o.getLocation();
                if (bw.teamOf(o) == team || !bw.fighting(o) || Math.abs(l.getX() - c.getX()) > 0.8 || Math.abs(l.getZ() - c.getZ()) > 0.8 || Math.abs(l.getY() - b.getY()) > 0.6) continue;
                d.remove();
                bw.world().playSound(c, Sound.ENTITY_GENERIC_EXPLODE, 0.8f, 1.5f);
                bw.world().spawnParticle(Particle.GUST_EMITTER_SMALL, c, 1);
                bw.hurt(p, o, 2);
                bw.push(p, o, new Vector(Math.random() * 1.1 - 0.55, 1.25, Math.random() * 1.1 - 0.55));
                return false;
            }
            return true;
        });
        return true;
    }

    /** A click on somebody (not a shopkeeper) with a gadget in hand uses the gadget. */
    @EventHandler(priority = EventPriority.LOWEST)
    public void onEntity(org.bukkit.event.player.PlayerInteractEntityEvent e) {
        Player p = e.getPlayer();
        if (!p.getWorld().equals(bw.world()) || e.getHand() != org.bukkit.inventory.EquipmentSlot.HAND) return;
        Set<String> tags = e.getRightClicked().getScoreboardTags();
        if (tags.contains("bw_shop") || tags.contains("bw_upgrades")) return;
        ItemStack it = p.getInventory().getItemInMainHand();
        if (Gadget.of(Items.tag(it)) == null) return;
        e.setCancelled(true);
        use(p, it, null, null);
    }
}
