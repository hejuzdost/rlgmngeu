package eu.theredline.core;

import eu.theredline.core.Lang.Language;
import io.papermc.paper.datacomponent.item.ResolvableProfile;
import net.kyori.adventure.key.Key;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Interaction;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Mannequin;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.profile.PlayerTextures;
import org.bukkit.util.Transformation;
import org.joml.AxisAngle4f;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Function;

/**
 * Clickable characters in the village (instead of portals) and the giant spinning
 * chest on the Mystery Crate monument. Nothing here is saved; it is respawned on start.
 */
public final class Npcs implements Listener {
    private static final String TAG = "rl_npc";
    private final RedlineCore plugin;
    private final Map<UUID, Consumer<Player>> actions = new HashMap<>();
    private final List<Mannequin> npcs = new ArrayList<>();
    /** Floating name labels that show live numbers: refreshed every 2 seconds. */
    private final List<Runnable> liveLabels = new ArrayList<>();
    private final Map<UUID, Long> clickCooldown = new HashMap<>();
    /** Giant spinning crates (regular chest + relic ender chest) and where they float. */
    private final List<ItemDisplay> spinners = new ArrayList<>();
    private final List<Location> spinHomes = new ArrayList<>();
    private long tick;

    public Npcs(RedlineCore plugin) {
        this.plugin = plugin;
    }

    private record Def(String skin, boolean slim, double x, double z, float yaw, Material hand, Material helmet,
                       Function<Language, String> label, Consumer<Player> action, double y) {
        /** Position, height and facing come from the spot when it has them (the hub), else the given yaw on the plaza. */
        Def(String skin, boolean slim, double[] spot, float yaw, Material hand, Material helmet, Function<Language, String> label, Consumer<Player> action) {
            this(skin, slim, spot[0], spot[1], spot.length > 2 ? (float) spot[2] : yaw, hand, helmet, label, action, spot.length > 3 ? spot[3] : LobbyBuilder.Y + 1);
        }
    }

    public void spawnAll() {
        World w = plugin.lobby().world();
        for (Entity e : w.getEntities()) if (e.getScoreboardTags().contains(TAG)) e.remove();
        actions.clear();
        npcs.clear();
        liveLabels.clear();

        // positions moved in game with /redline npc <id> win over the built-in ones
        var moved = plugin.getConfig().getConfigurationSection(Hub.npcSpots());
        if (moved != null) for (String id : moved.getKeys(false)) {
            String[] v = moved.getString(id, "").split(",");
            if (v.length == 4) LobbyBuilder.SPOTS.put(id, new double[]{Double.parseDouble(v[0]), Double.parseDouble(v[2]), Double.parseDouble(v[3]), Double.parseDouble(v[1])});
        }

        List<Def> defs = new java.util.ArrayList<>(List.of(
                // the spawn plaza (no game selector NPC: the compass in the hotbar opens the same menu)
                new Def("npc:tailor", false, at("wardrobe"), 180, Material.ARMOR_STAND, Material.GOLDEN_HELMET,
                        l -> "<light_purple>" + PackIcons.title(Lang.t(l, "npc.wardrobe")) + "\n" + Lang.t(l, "npc.wardrobe.sub"), Menus::wardrobe),
                new Def("npc:dj", false, at("blockparty"), 0, Material.MUSIC_DISC_CAT, null,
                        l -> "<gradient:#ff5fd2:#5fd2ff>" + PackIcons.title("BLOCK PARTY") + "</gradient>\n" + Lang.t(l, "npc.playing", plugin.blockParty().playingCount()),
                        p -> Spectate.choose(p, "bp")),
                new Def("npc:athlete", false, at("parkour"), 0, Material.LEATHER_BOOTS, Material.CHAINMAIL_HELMET,
                        l -> "<green>" + PackIcons.title("PARKOUR") + "\n" + Lang.t(l, "npc.parkour.sub"),
                        p -> plugin.parkour().menu(p)),
                new Def("npc:tycoon", false, at("tycoon"), 90, Material.DROPPER, Material.GOLDEN_HELMET,
                        l -> Lang.t(l, "npc.main") + "\n<gradient:#ff3b3b:#ffb03b>" + PackIcons.title("REDLINE FACTORY") + "</gradient>\n" + Lang.t(l, "npc.tycoon"),
                        p -> plugin.tycoon().enter(p)),
                new Def("npc:gladiator", false, at("pvp"), 0, Material.DIAMOND_SWORD, Material.IRON_HELMET,
                        l -> Lang.t(l, "npc.update") + "\n<red>" + PackIcons.title("DUELS") + "\n" + plugin.duels().npcLine(l),
                        p -> plugin.duels().toggle(p)),
                // the islands around
                new Def("npc:detective", false, at("ttt"), 0, Material.IRON_SWORD, null,
                        l -> "<red>" + PackIcons.title("MURDER MYSTERY") + "\n" + Lang.t(l, "npc.playing", plugin.ttt().playingCount()), p -> Spectate.choose(p, "ttt")),
                new Def("npc:knight", false, at("bw"), 135, Material.RED_BED, null,
                        l -> "<yellow>" + PackIcons.title("BEDWARS") + "\n" + Lang.t(l, "npc.playing", plugin.bedwars().playingCount()), p -> Spectate.choose(p, "bw")),
                new Def("npc:miner", false, at("survival"), -90, Material.DIAMOND_PICKAXE, null,
                        l -> "<green>" + PackIcons.title("SURVIVAL") + "\n" + Lang.t(l, "npc.playing", plugin.survival().classicCount()), p -> plugin.survival().enter(p)),
                new Def("npc:pirate", false, at("skyblock"), -90, Material.GRASS_BLOCK, null,
                        l -> "<aqua>" + PackIcons.title("SKYBLOCK") + "\n" + Lang.t(l, "npc.playing", plugin.skyblock().playingCount()),
                        p -> plugin.skyblock().enter(p)),
                new Def("npc:fisherman", false, at("fisher"), 45, Material.FISHING_ROD, null,
                        l -> "<aqua>" + PackIcons.title(Lang.t(l, "npc.fisher")) + "\n" + Lang.t(l, "npc.fisher.sub"), p -> Lang.msg(p, "npc.fisher.tip"))));
        // the hub has a platform for each of these too
        if (at("quests") != null) defs.add(new Def("npc:sage", false, at("quests"), 90, Material.WRITABLE_BOOK, null,
                l -> "<yellow>" + PackIcons.title(Lang.t(l, "npc.quests")) + "\n" + Lang.t(l, "npc.quests.sub"), p -> plugin.quests().menu(p)));
        if (at("dshop") != null) defs.add(new Def("npc:tailor", false, at("dshop"), 90, Material.EMERALD, null,
                l -> "<gold>" + PackIcons.title(Lang.t(l, "npc.dshop")) + "\n" + Lang.t(l, "npc.dshop.sub"), p -> plugin.dailyShop().menu(p)));
        if (at("party") != null) defs.add(new Def("npc:courier", false, at("party"), 90, Material.CAKE, null,
                l -> "<light_purple>" + PackIcons.title(Lang.t(l, "npc.party")) + "\n" + Lang.t(l, "npc.party.sub"), p -> plugin.parties().menu(p)));
        if (at("daily") != null) defs.add(new Def("npc:courier", false, at("daily"), 0, Material.SUNFLOWER, Material.LEATHER_HELMET,
                l -> "<aqua>" + PackIcons.title("DAILY REWARD") + "\n" + Lang.t(l, "npc.daily.sub"), p -> plugin.lobby().dailyMenu(p)));
        if (at("levels") != null) defs.add(new Def("npc:sage", false, at("levels"), 0, Material.EXPERIENCE_BOTTLE, null,
                l -> "<green>" + PackIcons.title(Lang.t(l, "npc.levels")) + "\n" + Lang.t(l, "npc.levels.sub"), p -> Levels.menu(plugin, p)));
        if (at("tutorial") != null) defs.add(new Def("npc:sage", false, at("tutorial"), 0, Material.SPYGLASS, null,
                l -> "<aqua>" + PackIcons.title(Lang.t(l, "npc.tutorial")) + "\n" + Lang.t(l, "npc.tutorial.sub", LobbyTutorial.REWARD), p -> plugin.lobbyTutorial().start(p)));
        if (at("vip") != null) defs.add(new Def("npc:vip", false, at("vip"), 0, Material.GOLD_INGOT, null,
                l -> "<gradient:#ffd36a:#ff9a1a>" + PackIcons.title("VIP") + "</gradient>\n" + Lang.t(l, "npc.vip.sub"), p -> plugin.vip().menu(p)));
        if (at("vote") != null) defs.add(new Def("npc:courier", false, at("vote"), 180, Material.PAPER, null,
                l -> "<red>" + PackIcons.title(Lang.t(l, "npc.vote")) + "\n" + Lang.t(l, "npc.vote.sub"), p -> plugin.votes().command(p, new String[0])));
        if (at("discord") != null) defs.add(new Def("npc:discord", false, at("discord"), 0, Material.BLUE_DYE, null,
                l -> "<#5865F2>" + PackIcons.title("DISCORD") + "\n" + Lang.t(l, "npc.discord.sub"), p -> {
                    if (plugin.data(p).discordId != null) Lang.msg(p, "discord.link.already");
                    else plugin.discord().linkCode(p);
                }));
        if (at("pillars") != null) defs.add(new Def("npc:athlete", false, at("pillars"), 0, Material.BEDROCK, null,
                l -> Lang.t(l, "npc.update") + "\n<light_purple>" + PackIcons.title("PILLARS") + "\n" + Lang.t(l, "npc.playing", plugin.pillars().playingCount()),
                p -> Spectate.choose(p, "pl")));
        if (at("bb") != null) defs.add(new Def("npc:builder", false, at("bb"), 0, Material.BRICKS, null,
                l -> Lang.t(l, "npc.update") + "\n<light_purple>" + PackIcons.title("BUILD BATTLE") + "\n" + Lang.t(l, "npc.playing", plugin.buildBattle().playingCount()),
                p -> Spectate.choose(p, "bb")));
        if (at("spy") != null) defs.add(new Def("npc:detective", false, at("spy"), 0, Material.SPYGLASS, null,
                l -> Lang.t(l, "npc.main") + "\n<aqua>" + PackIcons.title("FIND THE SPY") + "\n" + Lang.t(l, "npc.playing", plugin.spy().playingCount()),
                p -> Spectate.choose(p, "spy")));
        if (at("spb") != null) defs.add(new Def("npc:builder", false, at("spb"), 0, Material.SEA_LANTERN, Material.GOLDEN_HELMET,
                l -> Lang.t(l, "npc.update") + "\n<aqua>" + PackIcons.title("SPEED BUILDERS") + "\n" + Lang.t(l, "npc.playing", plugin.speedBuilders().playingCount()),
                p -> Spectate.choose(p, "spb")));
        if (at("pg") != null) defs.add(new Def("npc:dj", false, at("pg"), 90, Material.CAKE, null,
                l -> Lang.t(l, "npc.update") + "\n<gradient:#ff5fd2:#ffd36a>" + PackIcons.title("PARTY GAMES") + "\n" + Lang.t(l, "npc.playing", plugin.partyGames().playingCount()),
                p -> Spectate.choose(p, "pg")));
        if (at("tower") != null) defs.add(new Def("npc:knight", false, at("tower"), 180, Material.NETHER_STAR, null,
                l -> Lang.t(l, "npc.main") + "\n<gradient:#ff3b3b:#ffb03b>" + PackIcons.title("ROGUELIKE TOWER") + "</gradient>\n" + Lang.t(l, "npc.playing", plugin.tower().playingCount()),
                p -> plugin.tower().enter(p)));
        if (at("dis") != null) defs.add(new Def("npc:survivor", false, at("dis"), -90, Material.TNT, null,
                l -> Lang.t(l, "npc.main") + "\n<dark_red>" + PackIcons.title(Lang.t(l, "npc.dis")) + "\n" + Lang.t(l, "npc.playing", plugin.disasters().playingCount()),
                p -> plugin.disasters().join(p)));
        if (at("bubble") != null) defs.add(new Def("npc:bubble", false, at("bubble"), -90, Material.AIR, null,
                l -> Lang.t(l, "npc.main") + "\n<light_purple>" + PackIcons.title(Lang.t(l, "npc.bubble.title")) + "\n" + Lang.t(l, "npc.bubble") + "\n" + Lang.t(l, "npc.playing", plugin.survival().bubbleCount()),
                p -> plugin.survival().enterBubble(p)));

        for (Def d : defs) {
            Location at = new Location(w, d.x, d.y, d.z, d.yaw, 0);
            Mannequin m = w.spawn(at, Mannequin.class, e -> {
                e.setProfile(ResolvableProfile.resolvableProfile()
                        .skinPatch(s -> s.body(d.skin.startsWith("npc:") ? Key.key("rlgmng", "entity/npc/" + d.skin.substring(4)) : Key.key("minecraft", "entity/player/" + (d.slim ? "slim/" : "wide/") + d.skin))
                                .model(d.slim && !d.skin.startsWith("npc:") ? PlayerTextures.SkinModel.SLIM : PlayerTextures.SkinModel.CLASSIC))
                        .build());
                e.setImmovable(true);
                e.setAI(false);
                e.setSilent(true);
                e.setInvulnerable(true);
                e.setCollidable(false);
                e.setPersistent(false);
                e.setDescription(null);
                e.addScoreboardTag(TAG);
                e.getEquipment().setItemInMainHand(new ItemStack(d.hand));
                if (d.helmet != null && !d.skin.startsWith("npc:")) e.getEquipment().setHelmet(new ItemStack(d.helmet));
                if (d.skin.startsWith("npc:")) outfit(d.skin.substring(4), e.getEquipment());
            });
            npcs.add(m);
            actions.put(m.getUniqueId(), d.action);
            if (d.skin.equals("npc:bubble")) {
                // no body: the ball itself floats there, the invisible figure only takes the clicks
                m.setInvisible(true);
                bubbleBall(at);
            }
            // the Redline Originals on their stages are twice as big as the others
            boolean stage = Hub.stage(d.x, d.z), main = d.skin.equals("npc:survivor") || d.skin.equals("npc:bubble") || d.skin.equals("npc:tycoon");
            if (stage && m.getAttribute(org.bukkit.attribute.Attribute.SCALE) != null) m.getAttribute(org.bukkit.attribute.Attribute.SCALE).setBaseValue(2);
            label(at.clone().add(0, stage ? 4.5 : 2.35, 0), stage ? 2f : main ? 1.4f : 1f, d.label);
        }
        monument(w);
        for (Player p : Bukkit.getOnlinePlayers()) plugin.lobby().applyHolograms(p);
    }

    private org.bukkit.entity.ItemDisplay ball;
    private Location ballAt;
    private boolean ballBobs;

    private void bubbleBall(Location at) {
        float size = Hub.stage(at.getX(), at.getZ()) ? 3f : 1.5f;
        ballAt = at.clone().add(0, size * 0.77, 0);
        // item displays draw models turned 180 degrees, so this keeps her face towards the players
        ballAt.setYaw(at.getYaw() + 180f);
        ball = at.getWorld().spawn(ballAt, org.bukkit.entity.ItemDisplay.class, d -> {
            d.setItemStack(Bubble.bodyItem());
            d.setItemDisplayTransform(org.bukkit.entity.ItemDisplay.ItemDisplayTransform.NONE);
            d.setTransformation(new Transformation(new Vector3f(), new AxisAngle4f(), new Vector3f(size, size, size), new AxisAngle4f()));
            d.setTeleportDuration(2);
            d.setPersistent(false);
            d.addScoreboardTag(TAG);
        });
        if (ballBobs) return;
        ballBobs = true;
        org.bukkit.Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            if (ball == null || !ball.isValid()) return;
            ball.teleport(ballAt.clone().add(0, Math.sin(System.currentTimeMillis() / 700.0) * 0.12, 0));
        }, 2L, 2L);
    }

    // ---------------------------------------------------------------- outfits

    /** A 3D hat from the resource pack (the cosmetic hat models). */
    private static ItemStack hat(String model) {
        ItemStack it = new ItemStack(Material.PAPER);
        var meta = it.getItemMeta();
        meta.setItemModel(new org.bukkit.NamespacedKey("rlgmng", model));
        it.setItemMeta(meta);
        return it;
    }

    /** Armour with a trim (colour and pattern), like the outfits on big networks. */
    private static ItemStack armour(Material m, org.bukkit.inventory.meta.trim.TrimMaterial mat, org.bukkit.inventory.meta.trim.TrimPattern pattern, Color dye) {
        ItemStack it = new ItemStack(m);
        var meta = it.getItemMeta();
        if (meta instanceof org.bukkit.inventory.meta.ArmorMeta am && mat != null) am.setTrim(new org.bukkit.inventory.meta.trim.ArmorTrim(mat, pattern));
        if (meta instanceof org.bukkit.inventory.meta.LeatherArmorMeta lm && dye != null) lm.setColor(dye);
        it.setItemMeta(meta);
        return it;
    }

    /** Hats and armour on top of the drawn skins, so every NPC has a costume. */
    static void outfit(String skin, org.bukkit.inventory.EntityEquipment eq) {
        switch (skin) {
            case "knight" -> {
                eq.setHelmet(armour(Material.IRON_HELMET, org.bukkit.inventory.meta.trim.TrimMaterial.LAPIS, org.bukkit.inventory.meta.trim.TrimPattern.SENTRY, null));
                eq.setChestplate(armour(Material.IRON_CHESTPLATE, org.bukkit.inventory.meta.trim.TrimMaterial.GOLD, org.bukkit.inventory.meta.trim.TrimPattern.SENTRY, null));
                eq.setItemInOffHand(new ItemStack(Material.SHIELD));
            }
            case "pirate" -> {
                eq.setHelmet(hat("pirate_hat"));
                eq.setItemInOffHand(new ItemStack(Material.SPYGLASS));
            }
            case "cowboy" -> eq.setHelmet(hat("cowboy_hat"));
            case "survivor" -> eq.setHelmet(armour(Material.LEATHER_HELMET, null, null, Color.fromRGB(0xF2A71B)));
            case "tycoon" -> {
                eq.setHelmet(hat("top_hat"));
                eq.setItemInOffHand(new ItemStack(Material.GOLD_INGOT));
            }
            case "dj" -> eq.setHelmet(hat("headphones"));
            case "gladiator" -> {
                eq.setHelmet(hat("viking_helmet"));
                eq.setChestplate(armour(Material.IRON_CHESTPLATE, org.bukkit.inventory.meta.trim.TrimMaterial.REDSTONE, org.bukkit.inventory.meta.trim.TrimPattern.DUNE, null));
                eq.setItemInOffHand(new ItemStack(Material.SHIELD));
            }
            case "builder" -> eq.setHelmet(armour(Material.LEATHER_HELMET, null, null, Color.fromRGB(0xF2C230)));
            case "miner" -> eq.setHelmet(armour(Material.IRON_HELMET, org.bukkit.inventory.meta.trim.TrimMaterial.GOLD, org.bukkit.inventory.meta.trim.TrimPattern.EYE, null));
            case "fisherman" -> {
                eq.setHelmet(armour(Material.LEATHER_HELMET, null, null, Color.fromRGB(0xF2C230)));
                eq.setChestplate(armour(Material.LEATHER_CHESTPLATE, null, null, Color.fromRGB(0xF2C230)));
            }
            case "courier" -> eq.setHelmet(hat("party_hat"));
            case "tailor" -> eq.setHelmet(hat("flower_crown"));
            case "croupier" -> eq.setItemInOffHand(new ItemStack(Material.PAPER));
            case "detective" -> eq.setItemInOffHand(new ItemStack(Material.SPYGLASS));
            case "athlete" -> eq.setBoots(armour(Material.LEATHER_BOOTS, null, null, Color.fromRGB(0xFFFFFF)));
            case "guide" -> eq.setHelmet(hat("golden_crown"));
            default -> {}
        }
    }

    private static double[] at(String spot) {
        return LobbyBuilder.SPOTS.get(spot);
    }

    /** One label per language; the lobby shows each player only theirs. */
    private void label(Location at, float scale, Function<Language, String> text) {
        for (Language l : Language.values()) {
            TextDisplay td = at.getWorld().spawn(at, TextDisplay.class, d -> {
                d.text(Text.mm(text.apply(l)));
                d.setBillboard(Display.Billboard.CENTER);
                d.setShadowed(true);
                d.setBackgroundColor(Color.fromARGB(0, 0, 0, 0));
                d.setPersistent(false);
                d.setVisibleByDefault(false);
                d.addScoreboardTag(TAG);
                d.setTransformation(new Transformation(new Vector3f(), new AxisAngle4f(), new Vector3f(scale, scale, scale), new AxisAngle4f()));
            });
            plugin.lobby().addLangHolo(l, td);
            liveLabels.add(() -> td.text(Text.mm(text.apply(l))));
        }
    }

    /** The Mystery Crate floating over its monument (the relic crate is bought from its menu). */
    private void monument(World w) {
        spinners.clear();
        spinHomes.clear();
        Location c = plugin.lobby().crateBlock();
        boolean hub = Hub.on();
        crate(w, c.clone().add(0.5, hub ? 1.7 : 4.5, 0.5), Material.CHEST, hub ? 2.4f : 4.5f, Color.fromRGB(255, 170, 40), hub ? 3f : 6f);
        label(c.clone().add(0.5, hub ? 4.3 : 9.3, 0.5), 1.6f, l -> Lang.t(l, "holo.crate", Text.fmt(plugin.crates().price(false))));
    }

    private void crate(World w, Location home, Material m, float scale, Color glow, float hitbox) {
        ItemDisplay d = w.spawn(home, ItemDisplay.class, x -> {
            x.setItemStack(new ItemStack(m));
            x.setPersistent(false);
            x.addScoreboardTag(TAG);
            x.setGlowing(true);
            x.setGlowColorOverride(glow);
            x.setTeleportDuration(3);
            x.setBrightness(new Display.Brightness(15, 15));
            x.setTransformation(new Transformation(new Vector3f(), new AxisAngle4f(), new Vector3f(scale, scale, scale), new AxisAngle4f()));
        });
        spinners.add(d);
        spinHomes.add(home);
        Interaction hit = w.spawn(home.clone().add(0, -home.getY() + LobbyBuilder.Y + 1, 0), Interaction.class, i -> {
            i.setInteractionWidth(hitbox);
            i.setInteractionHeight(8f);
            i.setResponsive(true);
            i.setPersistent(false);
            i.addScoreboardTag(TAG);
        });
        actions.put(hit.getUniqueId(), p -> plugin.crates().openPreview(p));
    }

    public void start() {
        Bukkit.getScheduler().runTaskTimer(plugin, () -> liveLabels.forEach(Runnable::run), 40L, 40L);
        Bukkit.getScheduler().runTaskTimer(plugin, this::animate, 2L, 2L);
    }

    private void animate() {
        tick++;
        // the crates spin and bob; sparkles around them (purple portal magic for the relic)
        for (int i = 0; i < spinners.size(); i++) {
            ItemDisplay d = spinners.get(i);
            Location home = spinHomes.get(i);
            if (!d.isValid()) continue;
            Location l = home.clone().add(0, Math.sin(tick * 0.06 + i) * 0.35, 0);
            l.setYaw(((tick * 3) + i * 90) % 360);
            d.teleport(l);
            if (tick % 3 == 0) {
                double a = tick * 0.25;
                boolean relic = d.getItemStack().getType() == Material.ENDER_CHEST;
                d.getWorld().spawnParticle(relic ? Particle.PORTAL : Particle.END_ROD, home.clone().add(Math.cos(a) * 3, -1 + Math.sin(a * 0.5), Math.sin(a) * 3), relic ? 4 : 1, 0, 0, 0, 0);
                d.getWorld().spawnParticle(relic ? Particle.REVERSE_PORTAL : Particle.WAX_ON, home.clone().add(Math.cos(a + Math.PI) * 3, 0, Math.sin(a + Math.PI) * 3), 1, 0, 0, 0, 0);
            }
        }
        // characters turn to look at the nearest player
        if (tick % 2 != 0) return;
        for (Mannequin m : npcs) {
            if (!m.isValid()) continue;
            Player near = null;
            double best = 100;
            for (Player p : m.getWorld().getPlayers()) {
                double d = p.getLocation().distanceSquared(m.getLocation());
                if (d < best) { best = d; near = p; }
            }
            if (near == null) continue;
            Location eye = m.getEyeLocation();
            org.bukkit.util.Vector dir = near.getEyeLocation().toVector().subtract(eye.toVector());
            Location look = eye.clone().setDirection(dir);
            m.setRotation(look.getYaw(), Math.max(-30, Math.min(30, look.getPitch())));
        }
    }

    private void click(Player p, Entity e) {
        Consumer<Player> a = actions.get(e.getUniqueId());
        if (a == null) return;
        long now = System.currentTimeMillis();
        if (now - clickCooldown.getOrDefault(p.getUniqueId(), 0L) < 400) return;
        clickCooldown.put(p.getUniqueId(), now);
        p.playSound(p.getLocation(), Sound.ENTITY_VILLAGER_TRADE, 0.5f, 1.3f);
        a.accept(p);
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onInteract(PlayerInteractEntityEvent e) {
        if (e.getHand() != EquipmentSlot.HAND || !actions.containsKey(e.getRightClicked().getUniqueId())) return;
        e.setCancelled(true);
        click(e.getPlayer(), e.getRightClicked());
    }

    /** Left-clicking (hitting) an NPC or the crate opens it too. */
    @EventHandler(priority = EventPriority.HIGHEST)
    public void onHit(io.papermc.paper.event.player.PrePlayerAttackEntityEvent e) {
        if (!actions.containsKey(e.getAttacked().getUniqueId())) return;
        e.setCancelled(true);
        click(e.getPlayer(), e.getAttacked());
    }
}
