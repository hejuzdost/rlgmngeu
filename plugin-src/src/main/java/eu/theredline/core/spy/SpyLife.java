package eu.theredline.core.spy;

import eu.theredline.core.Lang;
import eu.theredline.core.Sfx;
import eu.theredline.core.Text;
import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.entity.Cat;
import org.bukkit.entity.Chicken;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Fox;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Rabbit;
import org.bukkit.entity.Sheep;
import org.bukkit.entity.TextDisplay;
import org.bukkit.entity.Wolf;
import org.bukkit.inventory.ItemStack;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;
import java.util.function.Function;

/**
 * What goes on in the town of a Find the Spy round besides the hunt: every minute or so an event for everybody
 * (a group photo when nobody may move, a street party, an evacuation drill, a dropped supply crate), people talking
 * in speech bubbles, and animals or machines on their rounds. The spies' disguises talk just as often as the
 * townspeople, so a bubble never tells who is who.
 */
final class SpyLife {
    enum Event {
        PHOTO(9), PARTY(24), DRILL(20), CRATE(35);
        final int seconds;

        Event(int seconds) {
            this.seconds = seconds;
        }

        String key() {
            return "spy.event." + name().toLowerCase();
        }
    }

    private static final int FIRST = 35, GAP = 45, PHOTO_WARNING = 4, BUBBLE_TICKS = 70, BUBBLES = 12, HEARING = 22;
    private static final double PARTY_RANGE = 9, DRILL_RANGE = 14;

    private final SpyGame g;
    private final Random rnd = new Random();
    private final List<Bubble> bubbles = new ArrayList<>();
    private final List<Critter> critters = new ArrayList<>();
    private final List<Event> bag = new ArrayList<>();
    private Event event;
    private int left, next = FIRST, ticks, tune = -1;
    private Location place;
    private ItemDisplay crate;
    /** Where each spy stood when the photo was taken; whoever moved is no longer in it. */
    private final Map<UUID, Location> posing = new HashMap<>();

    SpyLife(SpyGame g) {
        this.g = g;
    }

    /** A new round: the animals and machines come out. */
    void start() {
        next = FIRST;
        ticks = 0;
        spawnCritters();
    }

    /** The round is over: the event ends, everybody falls silent (animals stay until the arena is cleared). */
    void stop() {
        if (event != null) end();
        for (Bubble b : bubbles) b.remove();
        bubbles.clear();
    }

    void reset() {
        stop();
        for (Critter c : critters) c.e.remove();
        critters.clear();
        bag.clear();
        place = null;
        tune = -1;
    }

    boolean frozen() {
        return event == Event.PHOTO && left <= Event.PHOTO.seconds - PHOTO_WARNING;
    }

    /** Where something is going on (marked on the maps), or null. */
    Location place() {
        return place;
    }

    /** The event for the sidebar, or null. */
    String status(Player p) {
        return event == null ? null : Lang.t(p, "spy.sb.event", Lang.t(p, event.key()), Math.max(0, left));
    }

    // ---------------------------------------------------------------- events

    void second() {
        if (event == null) {
            if (--next > 0 || g.timeLeft < 30) return;
            if (bag.isEmpty()) {
                bag.addAll(List.of(Event.values()));
                Collections.shuffle(bag, rnd);
            }
            begin(bag.remove(bag.size() - 1));
            return;
        }
        left--;
        switch (event) {
            case PHOTO -> photo();
            case PARTY -> g.world.spawnParticle(Particle.NOTE, place.clone().add(0, 2.5, 0), 12, 4, 0.8, 4, 1);
            case DRILL -> {
                if (left % 4 == 0) for (Player p : g.online()) p.playSound(p.getLocation(), "rlgmng:spy.alarm", SoundCategory.BLOCKS, 0.35f, 1f);
            }
            case CRATE -> {
            }
        }
        if (event != null && left <= 0) end();
    }

    private void begin(Event e) {
        SpyMap m = g.map();
        event = e;
        left = e.seconds;
        place = switch (e) {
            case PHOTO -> null;
            case PARTY, DRILL -> m.meet();
            case CRATE -> crateSpot(m);
        };
        for (Player p : g.online()) {
            boolean spy = !g.police.contains(p.getUniqueId());
            p.showTitle(Title.title(Text.mm(Lang.t(p, e.key() + ".title")), Text.mm(Lang.t(p, e.key() + (spy ? ".spy" : ".police"))),
                    Title.Times.times(Duration.ofMillis(200), Duration.ofSeconds(3), Duration.ofMillis(600))));
            Lang.msg(p, "spy.event.chat", Lang.t(p, e.key()), Lang.t(p, e.key() + (spy ? ".spy" : ".police")));
            p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_CHIME, SoundCategory.VOICE, 1f, 0.9f);
            Bukkit.getScheduler().runTaskLater(g.plugin, () -> p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_CHIME, SoundCategory.VOICE, 1f, 1.35f), 6L);
        }
        switch (e) {
            case PARTY -> {
                // the forty or so nearest come to dance
                List<SpyGame.Npc> near = new ArrayList<>(g.npcs);
                near.sort(Comparator.comparingDouble(n -> Math.hypot(n.x - place.getX(), n.z - place.getZ())));
                call(near.subList(0, Math.min(45, near.size())), 7, SpyGame.Npc.PARTY, false);
                g.world.playSound(place, disc(), SoundCategory.RECORDS, 2.2f, 1f);
            }
            case DRILL -> call(g.npcs, 12, SpyGame.Npc.GATHER, true);
            case CRATE -> {
                crate = g.world.spawn(place.clone().add(0, 0.5, 0), ItemDisplay.class, it -> {
                    it.setItemStack(model("spy_supply"));
                    it.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.NONE);
                    it.setPersistent(false);
                    it.addScoreboardTag(SpyGame.TAG);
                });
                g.world.playSound(place, Sound.ENTITY_FIREWORK_ROCKET_LAUNCH, SoundCategory.BLOCKS, 2f, 0.7f);
                // a few curious people come to look
                List<SpyGame.Npc> near = new ArrayList<>(g.npcs);
                near.sort(Comparator.comparingDouble(n -> Math.hypot(n.x - place.getX(), n.z - place.getZ())));
                call(near.subList(0, Math.min(8, near.size())), 4, SpyGame.Npc.GATHER, false);
            }
            default -> {
            }
        }
        g.updateGame();
    }

    /** Sends people to the event, a few every tick (finding the way costs a little). */
    private void call(List<SpyGame.Npc> people, double range, int plan, boolean run) {
        Event now = event;
        Location at = place;
        int end = Bukkit.getCurrentTick() + left * 20, k = 0;
        for (SpyGame.Npc n : List.copyOf(people)) {
            Bukkit.getScheduler().runTaskLater(g.plugin, () -> {
                if (event != now || place != at) return;
                int[] c = g.map().cellWithin(rnd, at.getX(), at.getZ(), range);
                if (c != null && !g.map().nearStation(c[0], c[1])) n.summon(c[0], c[1], plan, Math.max(20, end - Bukkit.getCurrentTick()), run);
            }, 1L + k++ / 5);
        }
    }

    /** Somewhere open, away from the police start and from any station. */
    private Location crateSpot(SpyMap m) {
        Location cop = m.police();
        for (int i = 0; i < 60; i++) {
            int[] c = m.randomCell(rnd);
            if (m.nearStation(c[0], c[1]) || Math.hypot(c[0] - cop.getX(), c[1] - cop.getZ()) < 25) continue;
            boolean open = true;
            for (int dx = -1; dx <= 1 && open; dx++) for (int dz = -1; dz <= 1; dz++) if (!m.walkable(c[0] + dx, c[1] + dz)) open = false;
            if (open) return m.at(c[0], c[1]);
        }
        return m.meet();
    }

    private Sound disc() {
        return switch (g.map().def.key()) {
            case "village" -> Sound.MUSIC_DISC_MELLOHI;
            case "space" -> Sound.MUSIC_DISC_OTHERSIDE;
            case "airport" -> Sound.MUSIC_DISC_BLOCKS;
            case "winter" -> Sound.MUSIC_DISC_CHIRP;
            default -> Sound.MUSIC_DISC_CAT;
        };
    }

    /** The group photo: a countdown, then nobody moves until the flash. */
    private void photo() {
        int toFreeze = left - (Event.PHOTO.seconds - PHOTO_WARNING);
        if (toFreeze > 0) {
            for (Player p : g.online()) p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_HAT, SoundCategory.BLOCKS, 1f, 1f);
            return;
        }
        if (toFreeze == 0) {
            for (Player p : g.online(g.spies)) posing.put(p.getUniqueId(), p.getLocation());
            for (Player p : g.online()) {
                p.showTitle(Title.title(Text.mm(Lang.t(p, "spy.event.photo.now")), Text.mm(Lang.t(p, "spy.event.photo.now.sub")),
                        Title.Times.times(Duration.ZERO, Duration.ofSeconds(3), Duration.ofMillis(400))));
                p.playSound(p.getLocation(), Sound.BLOCK_BELL_USE, SoundCategory.BLOCKS, 0.7f, 1.6f);
            }
        }
    }

    private void end() {
        Event was = event;
        Location at = place;
        event = null;
        place = null;
        next = GAP + rnd.nextInt(20);
        for (SpyGame.Npc n : g.npcs) n.dismiss();
        boolean on = g.phase == SpyGame.Phase.PLAYING;
        switch (was) {
            case PHOTO -> {
                for (Player p : g.online()) p.playSound(p.getLocation(), Sound.ENTITY_FIREWORK_ROCKET_BLAST, SoundCategory.BLOCKS, 0.8f, 1.6f);
                if (on) for (Player p : g.online(g.spies)) if (posing.containsKey(p.getUniqueId())) reward(p, "spy.event.photo.reward");
                posing.clear();
            }
            case PARTY -> {
                for (Player p : g.online()) p.stopSound(disc());
                if (on) crowd(at, PARTY_RANGE, "spy.event.party.reward");
            }
            case DRILL -> {
                if (on) crowd(at, DRILL_RANGE, "spy.event.drill.reward");
            }
            case CRATE -> {
                if (crate != null) crate.remove();
                crate = null;
            }
        }
        if (on) g.updateGame();
    }

    /** Spies who mixed with the crowd at the event get a token each. */
    private void crowd(Location at, double range, String key) {
        for (Player p : g.online(g.spies)) if (p.getWorld().equals(g.world) && p.getLocation().distance(at) <= range + 1) reward(p, key);
    }

    private void reward(Player p, String key) {
        g.tokens.merge(p.getUniqueId(), 1, Integer::sum);
        Lang.msg(p, key);
        Sfx.play(p, Sfx.CONFIRM, 0.6f, 1.3f);
    }

    /** Whoever touches the crate first takes what is in it. */
    private void crate() {
        if (ticks % 5 == 0) for (double y = 1; y < 24; y += 1.2) g.world.spawnParticle(Particle.DUST, place.clone().add(0, y, 0), 1, 0.05, 0.2, 0.05, 0, new Particle.DustOptions(Color.fromRGB(0xffd040), 1.8f), true);
        for (Player p : g.online()) {
            UUID u = p.getUniqueId();
            boolean cop = g.police.contains(u);
            if (!cop && !g.spies.contains(u) || g.arresting.contains(u) || !p.getWorld().equals(g.world) || p.getLocation().distanceSquared(place) > 1.4 * 1.4) continue;
            (cop ? g.ptokens : g.tokens).merge(u, 2, Integer::sum);
            Lang.msg(p, cop ? "spy.event.crate.got.police" : "spy.event.crate.got");
            g.world.playSound(place, Sound.BLOCK_CHEST_OPEN, SoundCategory.BLOCKS, 1.2f, 1f);
            g.world.spawnParticle(Particle.HAPPY_VILLAGER, place.clone().add(0, 1, 0), 20, 0.5, 0.5, 0.5, 0);
            for (Player o : g.online()) if (!o.equals(p)) g.notice(o, Lang.t(o, "spy.event.crate.gone"));
            end();
            return;
        }
    }

    // ---------------------------------------------------------------- every tick

    void tick() {
        ticks++;
        if (event == Event.CRATE && g.phase == SpyGame.Phase.PLAYING) crate();
        if (frozen()) posing.entrySet().removeIf(en -> {
            Player p = Bukkit.getPlayer(en.getKey());
            return p == null || !p.getWorld().equals(en.getValue().getWorld()) || p.getLocation().distanceSquared(en.getValue()) > 0.15;
        });
        else for (Critter c : critters) c.tick();
        for (int i = bubbles.size() - 1; i >= 0; i--) if (!bubbles.get(i).tick()) bubbles.remove(i);
        if (g.phase != SpyGame.Phase.PLAYING && g.phase != SpyGame.Phase.HIDE) return;
        if (ticks % 12 == 0 && bubbles.size() < BUBBLES && !frozen()) speak();
        town();
    }

    /** Sounds of the place: the square's bells play a carol in winter, the airport's chime before a call. */
    private void town() {
        String key = g.map().def.key();
        if (key.equals("winter")) {
            if (ticks % 900 == 100) tune = 0;
            if (tune >= 0 && ticks % 5 == 0) {
                if (tune >= CAROL.length) tune = -1;
                else {
                    int n = CAROL[tune++];
                    if (n >= 0) g.world.playSound(g.map().meet().add(0, 6, 0), Sound.BLOCK_NOTE_BLOCK_BELL, SoundCategory.AMBIENT, 1.6f, (float) Math.pow(2, (n - 12) / 12.0));
                }
            }
        } else if (key.equals("airport")) {
            int t = ticks % 700;
            for (int i = 0; i < 3; i++)
                if (t == 60 + i * 9) for (Player p : g.world.getPlayers()) p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_CHIME, SoundCategory.AMBIENT, 0.35f, new float[]{1.5f, 1.2f, 0.95f}[i]);
        }
    }

    /** "Jingle Bells" (1857) in eighths, half-tones over F sharp; -1 is a rest. */
    private static final int[] CAROL = {10, 10, 10, -1, 10, 10, 10, -1, 10, 13, 6, 8, 10, -1, -1, -1, 11, 11, 11, 11, 11, 10, 10, 10, 10, 8, 8, 10, 8, -1, 13, -1};

    // ---------------------------------------------------------------- speech bubbles

    /** One text display per language at the same place; each player sees their own. */
    Map<Lang.Language, TextDisplay> signs(Location at, boolean through, Function<Lang.Language, String> text) {
        Map<Lang.Language, TextDisplay> out = new EnumMap<>(Lang.Language.class);
        for (Player p : g.world.getPlayers()) {
            Lang.Language l = Lang.of(p);
            TextDisplay d = out.computeIfAbsent(l, k -> g.world.spawn(at, TextDisplay.class, t -> {
                t.text(Text.mm(text.apply(k)));
                t.setBillboard(Display.Billboard.CENTER);
                t.setVisibleByDefault(false);
                t.setPersistent(false);
                t.setSeeThrough(through);
                t.setTeleportDuration(2);
                t.setLineWidth(140);
                t.addScoreboardTag(SpyGame.TAG);
            }));
            p.showEntity(g.plugin, d);
        }
        return out;
    }

    private final class Bubble {
        final LivingEntity who;
        final Map<Lang.Language, TextDisplay> text;
        int ttl = BUBBLE_TICKS;
        Location last;

        Bubble(LivingEntity who, String key, int line) {
            this.who = who;
            last = who.getLocation();
            text = signs(over(last), false, l -> {
                String[] all = Lang.t(l, key).split("\n");
                return "<white>" + all[line % all.length];
            });
        }

        Location over(Location l) {
            Location o = l.clone().add(0, 2.35, 0);
            o.setYaw(0);
            o.setPitch(0);
            return o;
        }

        boolean tick() {
            if (--ttl <= 0 || !who.isValid()) {
                remove();
                return false;
            }
            Location l = who.getLocation();
            if (l.distanceSquared(last) > 0.0004) {
                last = l;
                for (TextDisplay d : text.values()) d.teleport(over(l));
            }
            return true;
        }

        void remove() {
            text.values().forEach(Entity::remove);
        }
    }

    /** Somebody near a player says something: any person is as likely as another, disguised spies too. */
    private void speak() {
        List<LivingEntity> people = new ArrayList<>();
        List<Location> ears = new ArrayList<>();
        for (Player p : g.online()) if (p.getWorld().equals(g.world)) ears.add(p.getLocation());
        for (SpyGame.Npc n : g.npcs) if (n.m != null && n.m.isValid() && heard(ears, n.x, n.z)) people.add(n.m);
        g.bodies.forEach((u, b) -> {
            if (!g.arresting.contains(u) && b.m().isValid() && heard(ears, b.m().getLocation().getX(), b.m().getLocation().getZ())) people.add(b.m());
        });
        people.removeIf(m -> bubbles.stream().anyMatch(b -> b.who.equals(m)));
        if (people.isEmpty()) return;
        LivingEntity who = people.get(rnd.nextInt(people.size()));
        Location l = who.getLocation();
        String key = event != null && rnd.nextInt(3) > 0 ? "spy.say." + event.name().toLowerCase()
                : g.copNear(l.getX(), l.getZ(), 5) != null && rnd.nextBoolean() ? "spy.say.cop"
                : rnd.nextInt(3) == 0 ? "spy.say.any" : "spy.say." + g.map().def.key();
        bubbles.add(new Bubble(who, key, rnd.nextInt(1000)));
    }

    private static boolean heard(List<Location> ears, double x, double z) {
        for (Location e : ears) if (Math.abs(e.getX() - x) < HEARING && Math.abs(e.getZ() - z) < HEARING) return true;
        return false;
    }

    // ---------------------------------------------------------------- animals and machines

    private static ItemStack model(String id) {
        ItemStack it = new ItemStack(Material.PAPER);
        var meta = it.getItemMeta();
        meta.setItemModel(new NamespacedKey("rlgmng", id));
        it.setItemMeta(meta);
        return it;
    }

    private void spawnCritters() {
        switch (g.map().def.key()) {
            case "village" -> {
                for (int i = 0; i < 6; i++) animal(Chicken.class, 0.08, Sound.ENTITY_CHICKEN_AMBIENT);
                for (int i = 0; i < 4; i++) animal(Sheep.class, 0.08, Sound.ENTITY_SHEEP_AMBIENT);
                for (int i = 0; i < 2; i++) animal(Cat.class, 0.14, null);
                animal(Wolf.class, 0.15, null);
            }
            case "winter" -> {
                for (int i = 0; i < 3; i++) animal(Fox.class, 0.14, Sound.ENTITY_FOX_AMBIENT);
                for (int i = 0; i < 4; i++) animal(Rabbit.class, 0.12, null);
                for (int i = 0; i < 2; i++) animal(Wolf.class, 0.15, null);
            }
            case "space" -> {
                for (int i = 0; i < 6; i++) machine("spy_drone", 0.16, 2.6);
                for (int i = 0; i < 2; i++) machine("spy_cleaner", 0.09, 0);
            }
            case "airport" -> {
                for (int i = 0; i < 5; i++) machine("spy_tug", 0.14, 0);
                for (int i = 0; i < 3; i++) machine("spy_cleaner", 0.09, 0);
            }
            default -> {
                for (int i = 0; i < 6; i++) machine("spy_cleaner", 0.09, 0);
                for (int i = 0; i < 2; i++) animal(Cat.class, 0.14, null);
            }
        }
    }

    private Location out() {
        int[] c = g.map().randomCell(rnd);
        return g.map().at(c[0], c[1]);
    }

    private void animal(Class<? extends LivingEntity> type, double speed, Sound voice) {
        LivingEntity e = g.world.spawn(out(), type, m -> {
            m.setAI(false);
            m.setGravity(false);
            m.setSilent(true);
            m.setCollidable(false);
            m.setInvulnerable(true);
            m.setPersistent(false);
            m.addScoreboardTag(SpyGame.TAG);
        });
        critters.add(new Critter(e, speed, 0, voice));
    }

    private void machine(String id, double speed, double height) {
        ItemDisplay e = g.world.spawn(out().add(0, 0.5 + height, 0), ItemDisplay.class, it -> {
            it.setItemStack(model(id));
            it.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.NONE);
            it.setTeleportDuration(2);
            it.setPersistent(false);
            it.addScoreboardTag(SpyGame.TAG);
        });
        critters.add(new Critter(e, speed, 0.5 + height, null));
    }

    /** An animal or a machine that wanders over the same walkable cells as the people. */
    private final class Critter {
        final Entity e;
        final double speed, height;
        final Sound voice;
        double x, z;
        float yaw;
        List<double[]> path;
        int at, wait = rnd.nextInt(100);

        Critter(Entity e, double speed, double height, Sound voice) {
            this.e = e;
            this.speed = speed;
            this.height = height;
            this.voice = voice;
            x = e.getLocation().getX();
            z = e.getLocation().getZ();
        }

        void tick() {
            if (!e.isValid()) return;
            boolean machine = e instanceof ItemDisplay;
            if (voice != null && rnd.nextInt(700) == 0) g.world.playSound(e.getLocation(), voice, SoundCategory.NEUTRAL, 0.5f, 1f);
            if (wait > 0) {
                wait--;
                return;
            }
            if (path == null || at >= path.size()) {
                int[] c = g.map().randomCellNear(rnd, x, z, 5, machine ? 40 : 16);
                path = g.map().route(x, z, c[0], c[1]);
                at = 0;
                wait = machine ? 10 + rnd.nextInt(40) : 40 + rnd.nextInt(160);
                return;
            }
            double[] to = path.get(at);
            double dx = to[0] - x, dz = to[1] - z, d = Math.hypot(dx, dz);
            if (d <= speed) {
                x = to[0];
                z = to[1];
                at++;
            } else {
                x += dx / d * speed;
                z += dz / d * speed;
            }
            if (d > 1e-4) {
                float turn = SpyGame.wrap((float) Math.toDegrees(Math.atan2(-dx, dz)) - yaw);
                yaw = SpyGame.wrap(yaw + Math.max(-12f, Math.min(12f, turn)));
            }
            double bob = height > 1 ? Math.sin(ticks / 9.0) * 0.12 : 0;
            Location l = new Location(g.world, x, SpyMap.Y + 1 + height + bob, z, machine ? SpyGame.wrap(yaw + 180f) : yaw, 0f);
            e.teleport(l);
            if (e instanceof LivingEntity a) a.setBodyYaw(yaw);
        }
    }
}
