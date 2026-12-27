package eu.theredline.core.bw;

import eu.theredline.core.Disguise;
import eu.theredline.core.Items;
import eu.theredline.core.Lang;
import eu.theredline.core.Text;
import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.WorldBorder;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.block.Block;
import org.bukkit.entity.Display;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerSwapHandItemsEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.time.Duration;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * What makes this BedWars Redline's own:
 * <ul>
 *   <li>Revs: fighting, breaking beds and carrying the Core turn your engine up; at the red line F sets it loose for a few
 *       seconds. What it does is up to the drive you chose: Turbo, Titan, Ghost or Mechanic.</li>
 *   <li>The Core: it rises in the middle every two minutes. Whoever carries it to their generator gets a plated bed and an
 *       overclocked generator - and a team without a bed gets its bed back, once.</li>
 *   <li>Launch pads on the diamond islands of the Redline maps.</li>
 *   <li>The Red Line: the end of a long round, it closes in on the middle until one team is left.</li>
 * </ul>
 */
final class BwRedline implements Listener {
    static final int CORE_FIRST = 150, CORE_EVERY = 120, CORE_LIES = 25, OVERDRIVE = 60, MAX_ARMOUR = 2;
    /** When the Red Line starts, how long it closes in and how far from the middle it stops. */
    static final int LINE_AT = 1080, LINE_SECONDS = 150, LINE_END = 14;

    enum Drive {
        TURBO("Turbo", "Turbo", "bw_drive_turbo", "<gold>", 160, "Osm sekund letíš jako šílenec|a pod nohama se ti sama staví cesta.", "Eight seconds at full throttle, and|a road builds itself under your feet."),
        TITAN("Titan", "Titan", "bw_drive_titan", "<red>", 160, "Rázová vlna odhodí všechny kolem.|Osm sekund tě nikdo neodstrčí a vydržíš víc.", "A shock wave throws everyone back. For eight|seconds nobody can push you and you take more."),
        GHOST("Přízrak", "Ghost", "bw_drive_ghost", "<light_purple>", 160, "Osm sekund tě nikdo nevidí, ani brnění.|První rána ze stínu bolí mnohem víc.", "Eight seconds nobody sees you or your armor.|The first hit from the shadows hurts a lot more."),
        MECHANIC("Mechanik", "Mechanic", "bw_drive_mechanic", "<green>", 40, "Postaví stanici: léčí tým, střílí po nepřátelích|a u vaší postele z ní udělá na 20 s pevnost.", "Puts down a station: it heals the team, shoots|at enemies and locks your bed nearby for 20 s.");

        final String cs, en, model, color, whatCs, whatEn;
        final int ticks;

        Drive(String cs, String en, String model, String color, int ticks, String whatCs, String whatEn) {
            this.cs = cs;
            this.en = en;
            this.model = model;
            this.color = color;
            this.ticks = ticks;
            this.whatCs = whatCs;
            this.whatEn = whatEn;
        }
    }

    static String t(Player p, String cs, String en) {
        return Lang.of(p) == Lang.Language.EN ? en : cs;
    }

    private final BedWars bw;
    private final NamespacedKey firm;

    BwRedline(BedWars bw) {
        this.bw = bw;
        firm = new NamespacedKey(bw.plugin(), "bw_titan");
    }

    void start() {
        Bukkit.getPluginManager().registerEvents(this, bw.plugin());
        Bukkit.getScheduler().runTaskTimer(bw.plugin(), this::fast, 2L, 2L);
    }

    // ---------------------------------------------------------------- the drives

    /** The drive a player chose (kept with their data). */
    static Drive drive(Player p) {
        String s = eu.theredline.core.RedlineCore.get().data(p).bwDrive;
        for (Drive d : Drive.values()) if (d.name().equals(s)) return d;
        return Drive.TURBO;
    }

    void choose(Player p, Drive d) {
        if (drive(p) == d) return;
        bw.plugin().data(p).bwDrive = d.name();
        bw.plugin().dataStore().markDirty();
        // in a round the new engine starts cold, in the game lobby the item shows the new one
        if (revs.containsKey(p.getUniqueId())) {
            revs.put(p.getUniqueId(), 0.0);
            bar(p);
        } else if (bw.inQueue(p)) bw.plugin().lobby().giveLobbyItems(p);
    }

    static ItemStack icon(Player p, Drive d, boolean chosen) {
        List<String> lore = new ArrayList<>();
        for (String s : t(p, d.whatCs, d.whatEn).split("\\|")) lore.add("<gray>" + s);
        lore.add("");
        lore.add(chosen ? t(p, "<green>Tvůj motor", "<green>Your engine") : t(p, "<yellow>Klikni a namontuj", "<yellow>Click to fit it"));
        ItemStack it = model(Items.make(Material.PAPER, d.color + "<bold>" + t(p, d.cs, d.en), lore), d.model);
        return chosen ? Items.glow(it) : it;
    }

    static ItemStack model(ItemStack it, String id) {
        var meta = it.getItemMeta();
        meta.setItemModel(new NamespacedKey("rlgmng", id));
        it.setItemMeta(meta);
        return it;
    }

    // ---------------------------------------------------------------- revs

    private static final class Run {
        final Drive drive;
        int left;
        /** Turbo: the height of the road and how many blocks of it are left. */
        int road, blocks = 70;
        /** Ghost: the first hit is still to come. */
        boolean fresh = true;

        Run(Drive drive) {
            this.drive = drive;
            left = drive.ticks;
        }
    }

    private final Map<UUID, Double> revs = new HashMap<>();
    private final Map<UUID, Run> runs = new HashMap<>();
    private final Map<UUID, BossBar> bars = new HashMap<>();
    /** Until when a fall does not hurt (pads, the jet pack). */
    private final Map<UUID, Long> soft = new HashMap<>();
    private final Map<UUID, Long> padReady = new HashMap<>();
    private int ticks;

    boolean ready(Player p) {
        return !runs.containsKey(p.getUniqueId()) && revs.getOrDefault(p.getUniqueId(), 0.0) >= 100;
    }

    boolean running(Player p, Drive d) {
        Run r = runs.get(p.getUniqueId());
        return r != null && r.drive == d;
    }

    void gain(Player p, double n) {
        Double now = revs.get(p.getUniqueId());
        if (now == null || now >= 100 || runs.containsKey(p.getUniqueId())) return;
        BwTeam t = bw.teamOf(p);
        if (t != null) n *= 1 + 0.5 * bw.state(t).nitro;
        double to = Math.min(100, now + n);
        revs.put(p.getUniqueId(), to);
        if (to >= 100) {
            p.playSound(p.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 0.7f, 0.7f);
            p.playSound(p.getLocation(), Sound.BLOCK_BEACON_ACTIVATE, 0.8f, 1.8f);
            p.showTitle(Title.title(Component.empty(), Text.mm(t(p, "<red><bold>MOTOR JE NA MAXIMU! <white>Zmáčkni F", "<red><bold>ENGINE AT THE LIMIT! <white>Press F")),
                    Title.Times.times(Duration.ofMillis(100), Duration.ofSeconds(2), Duration.ofMillis(400))));
        }
        bar(p);
    }

    /** Dying lets the engine cool down. */
    void died(Player p) {
        stop(p);
        revs.computeIfPresent(p.getUniqueId(), (u, r) -> Math.max(0, r - 30));
        if (p.getUniqueId().equals(carrier)) dropCore(p);
        bar(p);
    }

    private void bar(Player p) {
        BossBar b = bars.get(p.getUniqueId());
        if (b == null) return;
        Drive d = drive(p);
        Run r = runs.get(p.getUniqueId());
        double v = revs.getOrDefault(p.getUniqueId(), 0.0);
        if (r != null) {
            b.progress(Math.max(0f, Math.min(1f, r.left / (float) r.drive.ticks)));
            b.color(BossBar.Color.RED);
            b.name(Text.mm("<gradient:#ff2d2d:#ffb03b><bold>REDLINE</bold></gradient> <white>" + t(p, r.drive.cs, r.drive.en)));
            return;
        }
        b.progress((float) Math.min(1, v / 100));
        b.color(v >= 100 ? BossBar.Color.RED : v >= 60 ? BossBar.Color.YELLOW : BossBar.Color.WHITE);
        b.name(Text.mm(v >= 100 ? d.color + "<bold>" + t(p, d.cs, d.en) + "</bold> <red><bold>" + t(p, "PŘIPRAVEN, zmáčkni F", "READY, press F")
                : "<gray>" + t(p, "Motor", "Engine") + " " + d.color + t(p, d.cs, d.en) + " <white>" + (int) v + " %"));
    }

    // ---------------------------------------------------------------- the red line

    /** F belongs to the engine: nothing ever goes to the other hand here, ready or not. */
    @EventHandler(priority = EventPriority.HIGH)
    public void onSwap(PlayerSwapHandItemsEvent e) {
        Player p = e.getPlayer();
        if (!p.getWorld().equals(bw.world()) || p.getGameMode() == org.bukkit.GameMode.CREATIVE) return;
        e.setCancelled(true);
        if (bw.fighting(p) && ready(p)) launch(p);
    }

    void launch(Player p) {
        Drive d = drive(p);
        Run r = new Run(d);
        runs.put(p.getUniqueId(), r);
        revs.put(p.getUniqueId(), 0.0);
        Location at = p.getLocation();
        bw.world().playSound(at, Sound.ENTITY_RAVAGER_ROAR, 0.8f, 1.5f);
        bw.world().playSound(at, Sound.ITEM_FIRECHARGE_USE, 1f, 0.8f);
        bw.world().spawnParticle(Particle.FLAME, at.clone().add(0, 1, 0), 40, 0.4, 0.7, 0.4, 0.08);
        p.showTitle(Title.title(Text.mm("<gradient:#ff2d2d:#ffb03b><bold>REDLINE"), Text.mm(d.color + t(p, d.cs, d.en)), Title.Times.times(Duration.ZERO, Duration.ofMillis(900), Duration.ofMillis(300))));
        switch (d) {
            case TURBO -> {
                r.road = (int) Math.floor(at.getY() - 0.6);
                p.addPotionEffect(new PotionEffect(PotionEffectType.SPEED, d.ticks, 2, true, false));
            }
            case TITAN -> {
                p.addPotionEffect(new PotionEffect(PotionEffectType.RESISTANCE, d.ticks, 1, true, true));
                p.addPotionEffect(new PotionEffect(PotionEffectType.ABSORPTION, d.ticks, 1, true, true));
                AttributeInstance a = p.getAttribute(Attribute.KNOCKBACK_RESISTANCE);
                if (a != null && a.getModifier(firm) == null) a.addTransientModifier(new AttributeModifier(firm, 1, AttributeModifier.Operation.ADD_NUMBER));
                wave(p, 6, 3, 1.35);
            }
            case GHOST -> {
                p.addPotionEffect(new PotionEffect(PotionEffectType.INVISIBILITY, d.ticks, 0, true, false));
                p.addPotionEffect(new PotionEffect(PotionEffectType.SPEED, d.ticks, 0, true, false));
                bw.world().spawnParticle(Particle.LARGE_SMOKE, at.clone().add(0, 1, 0), 60, 0.6, 0.8, 0.6, 0.02);
            }
            case MECHANIC -> bw.gear.station(p);
        }
        bar(p);
    }

    /** Titan's shock wave: everyone else within {@code far} is hurt and thrown away. */
    private void wave(Player p, double far, double damage, double push) {
        Location c = p.getLocation();
        bw.world().playSound(c, Sound.ITEM_MACE_SMASH_GROUND_HEAVY, 1f, 0.8f);
        bw.world().spawnParticle(Particle.GUST_EMITTER_SMALL, c.clone().add(0, 0.4, 0), 1);
        for (int k = 0; k < 40; k++) {
            double a = Math.PI * 2 * k / 40;
            bw.world().spawnParticle(Particle.CRIT, c.clone().add(Math.cos(a) * far * 0.7, 0.3, Math.sin(a) * far * 0.7), 2, 0.1, 0.1, 0.1, 0.05);
        }
        for (Player o : bw.players()) {
            if (bw.teamOf(o) == bw.teamOf(p) || !bw.fighting(o) || o.getLocation().distanceSquared(c) > far * far) continue;
            bw.hurt(p, o, damage);
            Vector v = o.getLocation().toVector().subtract(c.toVector()).setY(0);
            v = v.lengthSquared() < 0.01 ? new Vector(0, 0, 1) : v.normalize();
            bw.push(p, o, v.multiply(push).setY(0.5));
        }
    }

    private void stop(Player p) {
        Run r = runs.remove(p.getUniqueId());
        AttributeInstance a = p.getAttribute(Attribute.KNOCKBACK_RESISTANCE);
        if (a != null) a.removeModifier(firm);
        if (r == null) return;
        if (r.drive == Drive.GHOST) p.removePotionEffect(PotionEffectType.INVISIBILITY);
        bar(p);
    }

    /** An ordinary hit between two teams: turns both engines up; Ghost's first one hurts more. Returns the damage. */
    double hit(Player by, Player to, double damage) {
        Run r = runs.get(by.getUniqueId());
        if (r != null && r.drive == Drive.GHOST && r.fresh) {
            r.fresh = false;
            damage += 5;
            to.addPotionEffect(new PotionEffect(PotionEffectType.DARKNESS, 50, 0, true, false));
            bw.world().playSound(to.getLocation(), Sound.ENTITY_PHANTOM_BITE, 1f, 0.7f);
            bw.world().spawnParticle(Particle.SOUL, to.getLocation().add(0, 1, 0), 14, 0.3, 0.5, 0.3, 0.04);
            stop(by);
        }
        double n = Math.min(10, damage);
        gain(by, n * 1.6);
        gain(to, n * 0.7);
        return damage;
    }

    /** Turbo's road: the team's wool under the feet and a little ahead, also when one steps off an edge. */
    @EventHandler(ignoreCancelled = true)
    public void onMove(PlayerMoveEvent e) {
        Run r = runs.get(e.getPlayer().getUniqueId());
        if (r == null || r.drive != Drive.TURBO || r.blocks <= 0 || !e.hasChangedPosition()) return;
        Player p = e.getPlayer();
        if (!bw.fighting(p) || !p.getWorld().equals(bw.world())) return;
        Location to = e.getTo();
        if (p.isOnGround()) r.road = (int) Math.floor(to.getY() - 0.6);
        else if (to.getY() < r.road + 0.5) r.road = (int) Math.floor(to.getY()) - 2;
        Material wool = bw.teamOf(p).wool();
        double dx = to.getX() - e.getFrom().getX(), dz = to.getZ() - e.getFrom().getZ();
        for (int k = 0; k <= 3; k++) for (double[] o : new double[][]{{-0.3, -0.3}, {0.3, -0.3}, {-0.3, 0.3}, {0.3, 0.3}}) {
            Block b = bw.world().getBlockAt((int) Math.floor(to.getX() + dx * k + o[0]), r.road, (int) Math.floor(to.getZ() + dz * k + o[1]));
            // no road where there is ground a step below
            if (r.blocks <= 0 || !b.getType().isAir() || !b.getRelative(0, -1, 0).getType().isAir() || !bw.placeBridge(b, wool)) continue;
            r.blocks--;
            if (r.blocks % 3 == 0) bw.world().playSound(b.getLocation(), Sound.BLOCK_WOOL_PLACE, 0.6f, 1.3f);
        }
    }

    // ---------------------------------------------------------------- the Core

    /** Seconds until the Core rises; -1: it is out there. */
    private int coreIn;
    private boolean coreOut;
    private UUID carrier;
    /** Where it lies or stands. */
    private Location coreAt, coreHome;
    private int lies;
    private ItemDisplay coreLook;
    private TextDisplay coreName;

    boolean carries(Player p) { return p.getUniqueId().equals(carrier); }

    /** Where the Core can be picked up now, or null. */
    Location coreFree() { return coreOut && carrier == null ? coreAt.clone() : null; }

    private void rise() {
        coreOut = true;
        carrier = null;
        coreAt = coreHome.clone();
        lies = 0;
        coreLook = show(coreAt.clone().add(0, 1.3, 0), "bw_core", 1.1f);
        coreLook.setTeleportDuration(3);
        coreLook.setGlowing(true);
        coreLook.setGlowColorOverride(Color.fromRGB(0xFF3030));
        coreName = bw.world().spawn(coreAt.clone().add(0, 2.4, 0), TextDisplay.class, x -> {
            x.text(Text.mm("<red><bold>⚡ JÁDRO • CORE"));
            x.setBillboard(Display.Billboard.CENTER);
            x.setPersistent(false);
            x.setTeleportDuration(3);
            x.setSeeThrough(true);
            x.setBackgroundColor(Color.fromARGB(0, 0, 0, 0));
            x.setShadowed(true);
        });
        bw.track(coreName);
        bw.world().playSound(coreAt, Sound.BLOCK_BEACON_POWER_SELECT, 3f, 0.7f);
        bw.world().spawnParticle(Particle.FLAME, coreAt.clone().add(0, 1, 0), 80, 0.6, 1.2, 0.6, 0.06);
        for (Player p : bw.players()) {
            BwTeam t = bw.teamOf(p);
            boolean lost = t != null && !bw.state(t).bed && !bw.state(t).revived && bw.bedsCanReturn();
            tell(p, t(p, "<red><bold>⚡ JÁDRO JE VENKU", "<red><bold>⚡ THE CORE IS OUT"), lost ? t(p, "<yellow>Dones ho domů a postel se vám vrátí!", "<yellow>Bring it home and your bed returns!") : t(p, "<gray>Uprostřed mapy. Dones ho ke svému generátoru!", "<gray>In the middle. Take it to your generator!"));
            p.playSound(p.getLocation(), Sound.BLOCK_BELL_USE, 1f, 0.6f);
        }
    }

    private void tell(Player p, String title, String sub) {
        p.showTitle(Title.title(Text.mm(title), Text.mm(sub), Title.Times.times(Duration.ofMillis(200), Duration.ofSeconds(3), Duration.ofMillis(500))));
        Text.msg(p, title + " <reset>" + sub);
    }

    private void endCore(int again) {
        if (coreLook != null) coreLook.remove();
        if (coreName != null) coreName.remove();
        coreLook = null;
        coreName = null;
        coreOut = false;
        Player p = carrier == null ? null : Bukkit.getPlayer(carrier);
        carrier = null;
        if (p != null) unload(p);
        coreIn = again;
    }

    private void unload(Player p) {
        p.removePotionEffect(PotionEffectType.SLOWNESS);
        p.removePotionEffect(PotionEffectType.GLOWING);
    }

    private void take(Player p) {
        carrier = p.getUniqueId();
        gain(p, 20);
        bw.world().playSound(p.getLocation(), Sound.ITEM_ARMOR_EQUIP_NETHERITE, 1.5f, 0.8f);
        for (Player o : bw.players()) {
            boolean mate = bw.teamOf(o) == bw.teamOf(p);
            if (o == p) tell(o, t(o, "<red><bold>⚡ MÁŠ JÁDRO", "<red><bold>⚡ YOU HAVE THE CORE"), t(o, "<gray>Běž s ním ke svému generátoru, všichni tě vidí", "<gray>Run to your generator, everyone can see you"));
            else Text.msg(o, "<red>⚡ " + bw.teamOf(p).tag + Disguise.shown(p) + " <gray>" + (mate ? t(o, "nese Jádro domů. Kryjte ho!", "is carrying the Core home. Cover them!") : t(o, "nese Jádro. Zastav ho!", "is carrying the Core. Stop them!")));
        }
    }

    /** It lies where the carrier fell, or goes back to the middle when that was over nothing. */
    private void dropCore(Player p) {
        carrier = null;
        unload(p);
        Location at = p.getLocation();
        Block b = at.getBlock();
        int down = 0;
        while (down < 6 && !b.getRelative(0, -1, 0).getType().isSolid()) {
            b = b.getRelative(0, -1, 0);
            down++;
        }
        boolean ground = at.getWorld().equals(bw.world()) && at.getY() > bw.layout().voidY && b.getRelative(0, -1, 0).getType().isSolid() && !outside(at);
        coreAt = ground ? b.getLocation().add(0.5, 0, 0.5) : coreHome.clone();
        lies = 0;
        for (Player o : bw.players()) Text.msg(o, "<red>⚡ <gray>" + (ground ? t(o, "Jádro leží na zemi!", "The Core is on the ground!") : t(o, "Jádro se vrátilo doprostřed.", "The Core is back in the middle.")));
    }

    private boolean outside(Location l) {
        BwLayout m = bw.layout();
        return l.getX() < m.minX || l.getX() > m.maxX || l.getZ() < m.minZ || l.getZ() > m.maxZ;
    }

    private void deliver(Player p) {
        BwTeam t = bw.teamOf(p);
        BedWars.TeamState s = bw.state(t);
        endCore(CORE_EVERY);
        bw.plugin().gameCoins(p, 20, t(p, "Jádro doma", "Core delivered"));
        boolean back = !s.bed && !s.revived && bw.bedsCanReturn();
        for (Player o : bw.players()) if (bw.teamOf(o) == t) gain(o, o == p ? 50 : 30);
        Location g = bw.layout().generator(t);
        bw.world().playSound(g, Sound.BLOCK_RESPAWN_ANCHOR_CHARGE, 2f, 0.8f);
        bw.world().spawnParticle(Particle.TOTEM_OF_UNDYING, g.clone().add(0, 1.5, 0), 120, 0.8, 1.2, 0.8, 0.4);
        if (back) {
            s.revived = true;
            bw.reviveBed(t);
            for (Player o : bw.players()) {
                if (bw.teamOf(o) == t) tell(o, t(o, "<green><bold>POSTEL JE ZPÁTKY!", "<green><bold>YOUR BED IS BACK!"), t(o, "<gray>Jádro ji nahodilo. Podruhé už to nepůjde", "<gray>The Core restarted it. It won't work twice"));
                else Text.msg(o, "<red>⚡ <gray>" + t(o, "Tým ", "Team ") + t.tag + "<bold>" + Lang.t(o, t.key()) + "</bold> <gray>" + t(o, "si Jádrem vrátil postel!", "brought its bed back with the Core!"));
                o.playSound(o.getLocation(), Sound.ITEM_TOTEM_USE, 0.6f, 1.2f);
            }
            return;
        }
        s.overdrive = bw.elapsed() + OVERDRIVE;
        if (s.bed) s.armour = Math.min(MAX_ARMOUR, s.armour + 1);
        for (int i = 0; i < 4; i++) bw.world().dropItem(g, new ItemStack(Material.DIAMOND)).setVelocity(new Vector());
        for (int i = 0; i < 2; i++) bw.world().dropItem(g, new ItemStack(Material.EMERALD)).setVelocity(new Vector());
        looks();
        for (Player o : bw.players()) {
            if (bw.teamOf(o) == t) tell(o, t(o, "<gold><bold>JÁDRO JE VAŠE!", "<gold><bold>THE CORE IS YOURS!"), t(o, "<gray>Generátor jede minutu dvojnásobně", "<gray>The generator runs double for a minute") + (s.bed ? t(o, " a postel má pancíř", " and the bed is plated") : ""));
            else Text.msg(o, "<red>⚡ <gray>" + t(o, "Jádro donesl domů tým ", "The Core was delivered by team ") + t.tag + "<bold>" + Lang.t(o, t.key()));
        }
    }

    /** One line for the sidebar. */
    String coreLine(Player p) {
        if (bw.elapsed() >= LINE_AT) return t(p, "<red><bold>ČERVENÁ ČÁRA</bold> <white>se svírá", "<red><bold>RED LINE</bold> <white>closing in");
        if (!coreOut) return t(p, "<red>⚡ <white>Jádro za <red>", "<red>⚡ <white>Core in <red>") + Text.mmss(Math.max(0, coreIn));
        Player c = carrier == null ? null : Bukkit.getPlayer(carrier);
        if (c != null) return t(p, "<red>⚡ <white>Jádro nese ", "<red>⚡ <white>Core with ") + bw.teamOf(c).tag + Lang.t(p, bw.teamOf(c).key());
        return coreAt.distanceSquared(coreHome) < 1 ? t(p, "<red>⚡ <white>Jádro <red>uprostřed", "<red>⚡ <white>Core <red>in the middle") : t(p, "<red>⚡ <white>Jádro <red>leží na zemi", "<red>⚡ <white>Core <red>on the ground");
    }

    // ---------------------------------------------------------------- what stands on the map

    private final Map<BwTeam, ItemDisplay> engines = new EnumMap<>(BwTeam.class), shields = new EnumMap<>(BwTeam.class);
    private final List<ItemDisplay> crystals = new ArrayList<>();

    ItemDisplay show(Location at, String model, float scale) {
        ItemDisplay d = bw.world().spawn(at, ItemDisplay.class, x -> {
            x.setItemStack(model(new ItemStack(Material.PAPER), model));
            x.setPersistent(false);
            x.setBrightness(new Display.Brightness(15, 15));
            x.setTransformation(new Transformation(new Vector3f(), new Quaternionf(), new Vector3f(scale, scale, scale), new Quaternionf()));
        });
        bw.track(d);
        return d;
    }

    /** The engines and shields as the teams have them now. */
    void looks() {
        for (BwTeam t : bw.teamsInGame()) {
            BedWars.TeamState s = bw.state(t);
            ItemDisplay e = engines.get(t);
            if (e != null && e.isValid()) e.setItemStack(model(new ItemStack(Material.PAPER), "bw_engine_" + Math.min(4, s.forge)));
            ItemDisplay sh = shields.get(t);
            boolean want = s.bed && s.armour > 0;
            if (want && (sh == null || !sh.isValid())) {
                sh = show(bw.layout().bed(t).add(0, 2.2, 0), "bw_shield", 0.8f);
                sh.setTeleportDuration(10);
                shields.put(t, sh);
            } else if (!want && sh != null) {
                sh.remove();
                shields.remove(t);
            }
        }
    }

    /** A new round: the players are in their teams, the map is chosen. */
    void begin() {
        BwLayout m = bw.layout();
        coreHome = m.core();
        coreAt = coreHome.clone();
        coreIn = CORE_FIRST;
        show(coreHome.clone().add(0, 0.5, 0), "bw_core_stand", 1.1f);
        for (BwTeam t : bw.teamsInGame()) {
            ItemDisplay e = show(m.generator(t).add(0, 2.9, 0), "bw_engine_0", 1f);
            e.setTeleportDuration(10);
            engines.put(t, e);
        }
        for (int[] g : m.diamonds) crystals.add(show(m.drop(g).add(0, 1.7, 0), "bw_gem_diamond", 0.75f));
        for (int[] g : m.emeralds) crystals.add(show(m.drop(g).add(0, 1.7, 0), "bw_gem_emerald", 0.75f));
        for (ItemDisplay d : crystals) d.setTeleportDuration(10);
        for (int[] a : m.pads) {
            ItemDisplay d = show(new Location(bw.world(), a[0] + 0.5, a[1] + 0.52, a[2] + 0.5), "bw_pad", 1f);
            // the arrows on it point to the model's north, which is where a display looks
            d.setRotation((float) Math.toDegrees(Math.atan2(-(a[3] - a[0]), a[5] - a[2])), 0);
        }
        for (Player p : bw.players()) join(p);
    }

    private void join(Player p) {
        revs.put(p.getUniqueId(), 0.0);
        BossBar b = BossBar.bossBar(Component.empty(), 0, BossBar.Color.WHITE, BossBar.Overlay.NOTCHED_10);
        bars.put(p.getUniqueId(), b);
        bar(p);
        p.showBossBar(b);
    }

    /** Out of the game for good (or the round is over). */
    void leave(Player p) {
        if (p.getUniqueId().equals(carrier)) dropCore(p);
        stop(p);
        BossBar b = bars.remove(p.getUniqueId());
        if (b != null) p.hideBossBar(b);
        revs.remove(p.getUniqueId());
        soft.remove(p.getUniqueId());
    }

    /** Everything of the round goes; the displays are removed with the round's other entities. */
    void reset() {
        for (UUID u : new ArrayList<>(bars.keySet())) {
            Player p = Bukkit.getPlayer(u);
            if (p != null) leave(p);
        }
        carrier = null;
        endCore(CORE_FIRST);
        bars.clear();
        revs.clear();
        runs.clear();
        soft.clear();
        padReady.clear();
        engines.clear();
        shields.clear();
        crystals.clear();
        if (bw.world() != null) bw.world().getWorldBorder().reset();
    }

    // ---------------------------------------------------------------- clocks

    /** Once a second in the round. */
    void second() {
        int now = bw.elapsed();
        for (Player p : bw.players()) if (bw.fighting(p)) gain(p, now >= LINE_AT ? 9 : 0.6);
        if (now >= LINE_AT) {
            if (coreOut) endCore(CORE_EVERY);
            return;
        }
        if (!coreOut) {
            if (--coreIn <= 0) rise();
            return;
        }
        Player c = carrier == null ? null : Bukkit.getPlayer(carrier);
        if (c != null) {
            c.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, 40, 0, true, false));
            c.addPotionEffect(new PotionEffect(PotionEffectType.GLOWING, 40, 0, true, false));
        } else if (coreAt.distanceSquared(coreHome) > 1 && ++lies >= CORE_LIES) {
            coreAt = coreHome.clone();
            lies = 0;
            for (Player o : bw.players()) Text.msg(o, "<red>⚡ <gray>" + t(o, "Jádro se vrátilo doprostřed.", "The Core is back in the middle."));
        }
    }

    /** Ten times a second. */
    private void fast() {
        if (!bw.inRound()) return;
        ticks++;
        for (UUID u : new ArrayList<>(runs.keySet())) {
            Player p = Bukkit.getPlayer(u);
            Run r = runs.get(u);
            if (p == null || r == null) {
                runs.remove(u);
                continue;
            }
            r.left -= 2;
            if (r.left <= 0 || !bw.fighting(p)) {
                stop(p);
                continue;
            }
            bar(p);
            Location at = p.getLocation();
            if (r.drive == Drive.TURBO) bw.world().spawnParticle(Particle.FLAME, at.add(0, 0.2, 0), 3, 0.15, 0.05, 0.15, 0.01);
            else if (r.drive == Drive.TITAN && ticks % 3 == 0) bw.world().spawnParticle(Particle.LAVA, at.add(0, 0.6, 0), 1);
        }
        core();
        pads();
        if (ticks % 5 == 0) {
            for (ItemDisplay d : crystals) if (d.isValid()) d.setRotation((d.getLocation().getYaw() + 45) % 360, 0);
            shields.values().forEach(d -> { if (d.isValid()) d.setRotation((d.getLocation().getYaw() + 40) % 360, 0); });
            engines.forEach((t, d) -> {
                if (!d.isValid()) return;
                boolean over = bw.state(t).overdrive > bw.elapsed();
                d.setRotation((d.getLocation().getYaw() + (over ? 60 : 12)) % 360, 0);
                if (over) bw.world().spawnParticle(Particle.FLAME, d.getLocation(), 8, 0.4, 0.3, 0.4, 0.03);
            });
        }
    }

    private void core() {
        if (!coreOut || coreLook == null || !coreLook.isValid()) return;
        Player c = carrier == null ? null : Bukkit.getPlayer(carrier);
        if (carrier != null && (c == null || !bw.fighting(c))) {
            if (c != null) dropCore(c);
            else {
                carrier = null;
                coreAt = coreHome.clone();
            }
            c = null;
        }
        if (c == null) {
            for (Player p : bw.players()) {
                Location l = p.getLocation();
                if (!bw.fighting(p) || !l.getWorld().equals(coreAt.getWorld()) || Math.abs(l.getY() - coreAt.getY()) > 2 || Math.hypot(l.getX() - coreAt.getX(), l.getZ() - coreAt.getZ()) > 1.3) continue;
                take(p);
                c = p;
                break;
            }
        } else if (c.getLocation().distanceSquared(bw.layout().generator(bw.teamOf(c))) < 3 * 3) {
            deliver(c);
            return;
        }
        Location at = (c == null ? coreAt.clone().add(0, 1.3 + Math.sin(ticks * 0.12) * 0.15, 0) : c.getLocation().add(0, 2.9, 0));
        at.setYaw(ticks * 9 % 360);
        at.setPitch(0);
        coreLook.teleport(at);
        coreName.teleport(at.clone().add(0, 1, 0));
        if (ticks % 4 == 0) bw.world().spawnParticle(Particle.FLAME, at, 2, 0.25, 0.25, 0.25, 0.01);
    }

    private void pads() {
        long now = System.currentTimeMillis();
        for (int[] a : bw.layout().pads) for (Player p : bw.players()) {
            Location l = p.getLocation();
            if (Math.abs(l.getX() - a[0] - 0.5) > 1.2 || Math.abs(l.getZ() - a[2] - 0.5) > 1.2 || Math.abs(l.getY() - a[1]) > 0.6 || !bw.fighting(p) || now < padReady.getOrDefault(p.getUniqueId(), 0L)) continue;
            padReady.put(p.getUniqueId(), now + 1500);
            double[] v = BwPads.velocity(new int[]{a[0], a[1], a[2], a[3], a[4], a[5]});
            softLanding(p, 6000);
            p.setFallDistance(0);
            p.setVelocity(new Vector(v[0], v[1], v[2]));
            bw.world().playSound(l, Sound.ENTITY_FIREWORK_ROCKET_LAUNCH, 1f, 0.8f);
            bw.world().playSound(l, Sound.BLOCK_PISTON_EXTEND, 1f, 0.7f);
            bw.world().spawnParticle(Particle.CLOUD, l, 25, 0.5, 0.1, 0.5, 0.1);
        }
    }

    void softLanding(Player p, long ms) {
        soft.merge(p.getUniqueId(), System.currentTimeMillis() + ms, Math::max);
    }

    boolean landsSoftly(Player p) {
        return soft.getOrDefault(p.getUniqueId(), 0L) > System.currentTimeMillis();
    }

    // ---------------------------------------------------------------- the Red Line

    void line() {
        BwLayout m = bw.layout();
        WorldBorder b = bw.world().getWorldBorder();
        b.setCenter(0.5, 0.5);
        b.setSize(2 * Math.max(Math.max(-m.minX, m.maxX), Math.max(-m.minZ, m.maxZ)) + 4);
        b.setDamageBuffer(0);
        b.setDamageAmount(0.4);
        b.setWarningDistance(5);
        b.changeSize(2 * LINE_END, LINE_SECONDS * 20L);
        for (Player p : bw.players()) {
            tell(p, t(p, "<red><bold>ČERVENÁ ČÁRA!", "<red><bold>THE RED LINE!"), t(p, "<gray>Svírá se do středu mapy, za ní shoříš. Motory jedou naplno!", "<gray>It closes in on the middle and burns whoever is behind it. Engines at full!"));
            p.playSound(p.getLocation(), Sound.ENTITY_WITHER_SPAWN, 0.8f, 0.8f);
        }
    }
}
