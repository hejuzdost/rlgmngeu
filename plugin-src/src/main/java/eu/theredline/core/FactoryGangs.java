package eu.theredline.core;

import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.SkullMeta;

import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Gangs in Redline Factory: up to five players under one tag. Members don't hurt or rob each other, their
 * gates, wire, doors and turrets let each other through, they fill a shared gang bank and buy gang levels
 * with it (+4 % income for everyone each). A leader can declare a 20 minute war on another gang: kills and
 * raids on the enemy score war points, the side with more takes a prize from the loser's bank. Gang points
 * (raids, wars, bounties) rank the gangs.
 */
final class FactoryGangs {
    static final int MAX_MEMBERS = 5, MAX_LEVEL = 5;
    static final long WAR_MS = 20 * 60_000L;
    static final String[] COLORS = {"red", "gold", "yellow", "green", "aqua", "blue", "light_purple", "white"};

    static final class Gang {
        String id, name, tag, color = "red";
        UUID leader;
        final Set<UUID> members = new LinkedHashSet<>();
        double bank;
        long points;
        int level;
        /** The war: against which gang, until when, both sides' war points. */
        String warWith;
        long warUntil;
        int warScore, enemyScore;
    }

    private final Tycoon ty;
    private final java.io.File file;
    final Map<String, Gang> gangs = new HashMap<>();
    /** Invited player -> gang id, until. */
    private final Map<UUID, String> invites = new HashMap<>();
    private final Map<UUID, Long> inviteUntil = new HashMap<>();
    /** "gangA:gangB" -> no new war between them before. */
    private final Map<String, Long> warCooldown = new HashMap<>();
    private boolean dirty;

    FactoryGangs(Tycoon ty) {
        this.ty = ty;
        this.file = new java.io.File(ty.plugin.getDataFolder(), "factory-gangs.yml");
    }

    void start() {
        load();
        Bukkit.getScheduler().runTaskTimer(ty.plugin, this::second, 20L, 20L);
        Bukkit.getScheduler().runTaskTimer(ty.plugin, () -> { if (dirty) save(); }, 600L, 600L);
    }

    // ---------------------------------------------------------------- saving

    private void load() {
        YamlConfiguration y = YamlConfiguration.loadConfiguration(file);
        ConfigurationSection s = y.getConfigurationSection("gangs");
        if (s == null) return;
        for (String k : s.getKeys(false)) {
            ConfigurationSection c = s.getConfigurationSection(k);
            Gang g = new Gang();
            g.id = k;
            g.name = c.getString("name", "Gang");
            g.tag = c.getString("tag", "GANG");
            g.color = c.getString("color", "red");
            g.leader = UUID.fromString(c.getString("leader"));
            for (String m : c.getStringList("members")) g.members.add(UUID.fromString(m));
            g.bank = c.getDouble("bank");
            g.points = c.getLong("points");
            g.level = c.getInt("level");
            g.warWith = c.getString("war-with");
            g.warUntil = c.getLong("war-until");
            g.warScore = c.getInt("war-score");
            g.enemyScore = c.getInt("enemy-score");
            gangs.put(k, g);
        }
    }

    void save() {
        YamlConfiguration y = new YamlConfiguration();
        for (Gang g : gangs.values()) {
            String k = "gangs." + g.id + ".";
            y.set(k + "name", g.name);
            y.set(k + "tag", g.tag);
            y.set(k + "color", g.color);
            y.set(k + "leader", g.leader.toString());
            y.set(k + "members", g.members.stream().map(UUID::toString).toList());
            y.set(k + "bank", g.bank);
            y.set(k + "points", g.points);
            y.set(k + "level", g.level);
            y.set(k + "war-with", g.warWith);
            y.set(k + "war-until", g.warUntil);
            y.set(k + "war-score", g.warScore);
            y.set(k + "enemy-score", g.enemyScore);
        }
        try {
            y.save(file);
            dirty = false;
        } catch (java.io.IOException e) {
            ty.plugin.getLogger().warning("Could not save factory-gangs.yml: " + e.getMessage());
        }
    }

    // ---------------------------------------------------------------- who is who

    Gang of(UUID u) {
        for (Gang g : gangs.values()) if (g.members.contains(u)) return g;
        return null;
    }

    /** The same player or the same gang: no fighting, no robbing, gates and defences let them through. */
    boolean ally(UUID a, UUID b) {
        if (a.equals(b)) return true;
        Gang g = of(a);
        return g != null && g.members.contains(b);
    }

    /** At war with each other right now. */
    boolean enemies(UUID a, UUID b) {
        Gang ga = of(a), gb = of(b);
        return ga != null && gb != null && gb.id.equals(ga.warWith) && ga.warUntil > System.currentTimeMillis();
    }

    /** "[TAG] " in the gang's colour (or nothing). */
    String tag(UUID u) {
        Gang g = of(u);
        return g == null ? "" : "<" + g.color + ">[" + g.tag + "]</" + g.color + "> ";
    }

    /** Income bonus of the player's gang level. */
    double incomeMult(UUID u) {
        Gang g = of(u);
        return g == null ? 1 : 1 + 0.04 * g.level;
    }

    static long createPrice() {
        return Tycoon.price(3.5);
    }

    static long levelPrice(int level) {
        return Tycoon.price(4.5 + level * 1.3);
    }

    void addPoints(UUID u, long n) {
        Gang g = of(u);
        if (g == null) return;
        g.points += n;
        dirty = true;
    }

    // ---------------------------------------------------------------- what happens in town

    /** A kill: war points (and gang points) when the victim's gang is at war with the killer's. */
    void kill(Player killer, Player victim) {
        if (!enemies(killer.getUniqueId(), victim.getUniqueId())) return;
        Gang g = of(killer.getUniqueId());
        g.warScore += 10;
        g.points += 10;
        Gang e = gangs.get(g.warWith);
        if (e != null) e.enemyScore += 10;
        dirty = true;
        tell(g, "rf.gang.war.kill", Disguise.shown(killer), Disguise.shown(victim), g.warScore, e == null ? 0 : e.warScore);
        if (e != null) tell(e, "rf.gang.war.lost", Disguise.shown(killer), Disguise.shown(victim), e.warScore, g.warScore);
    }

    /** A successful raid: gang points, more on an enemy in a war. */
    void raid(Player thief, UUID victim) {
        Gang g = of(thief.getUniqueId());
        if (g == null) return;
        g.points += 5;
        if (enemies(thief.getUniqueId(), victim)) {
            g.warScore += 25;
            g.points += 20;
            Gang e = gangs.get(g.warWith);
            if (e != null) {
                e.enemyScore += 25;
                tell(e, "rf.gang.war.raided", Disguise.shown(thief), e.warScore, g.warScore);
            }
            tell(g, "rf.gang.war.raid", Disguise.shown(thief), g.warScore, e == null ? 0 : e.warScore);
        }
        dirty = true;
    }

    private void tell(Gang g, String key, Object... args) {
        for (UUID u : g.members) {
            Player p = Bukkit.getPlayer(u);
            if (p != null && ty.isTycoon(p.getWorld())) Lang.msg(p, key, args);
        }
    }

    /** Every second: wars end. */
    private void second() {
        long now = System.currentTimeMillis();
        for (Gang g : new ArrayList<>(gangs.values())) {
            if (g.warWith == null || g.warUntil > now) continue;
            Gang e = gangs.get(g.warWith);
            endWar(g, e);
        }
    }

    private void endWar(Gang a, Gang b) {
        if (b == null) {
            a.warWith = null;
            dirty = true;
            return;
        }
        Gang win = a.warScore > b.warScore ? a : b.warScore > a.warScore ? b : null;
        if (win != null) {
            Gang lose = win == a ? b : a;
            double prize = lose.bank * 0.2;
            lose.bank -= prize;
            win.bank += prize;
            win.points += 50;
            for (Gang g : List.of(a, b)) {
                boolean won = g == win;
                for (UUID u : g.members) {
                    Player p = Bukkit.getPlayer(u);
                    if (p == null || !ty.isTycoon(p.getWorld())) continue;
                    p.showTitle(Title.title(Text.mm(Lang.t(p, won ? "rf.gang.war.won.title" : "rf.gang.war.lost.title")),
                            Text.mm(Lang.t(p, "rf.gang.war.end.sub", g.warScore, (won ? lose : win).warScore, Tycoon.money(prize))),
                            Title.Times.times(Duration.ofMillis(200), Duration.ofSeconds(3), Duration.ofMillis(500))));
                    Sfx.play(p, won ? Sfx.ACHIEVEMENT : Sfx.OUT, 0.9f, 1f);
                }
            }
        } else {
            tell(a, "rf.gang.war.draw", a.warScore);
            tell(b, "rf.gang.war.draw", b.warScore);
        }
        for (Gang g : List.of(a, b)) {
            g.warWith = null;
            g.warScore = 0;
            g.enemyScore = 0;
        }
        dirty = true;
    }

    List<String> board(Player p) {
        List<String> l = new ArrayList<>();
        Gang g = of(p.getUniqueId());
        if (g == null) return l;
        l.add(Lang.t(p, "rf.sb.gang", "<" + g.color + ">[" + g.tag + "]", g.level));
        if (g.warWith != null && gangs.containsKey(g.warWith)) {
            Gang e = gangs.get(g.warWith);
            l.add(Lang.t(p, "rf.sb.war", e.tag, g.warScore, e.warScore, Text.mmss((int) Math.max(0, (g.warUntil - System.currentTimeMillis()) / 1000))));
        }
        return l;
    }

    // ---------------------------------------------------------------- menus

    private static ItemStack head(UUID u, String name, List<String> lore) {
        ItemStack it = Items.make(Material.PLAYER_HEAD, name, lore);
        if (it.getItemMeta() instanceof SkullMeta sm) {
            Heads.owner(sm, Bukkit.getOfflinePlayer(u));
            it.setItemMeta(sm);
        }
        return it;
    }

    private String name(UUID u) {
        Tycoon.Profile o = ty.profiles.get(u);
        return o != null ? o.name : "?";
    }

    void menu(Player p) {
        Gang g = of(p.getUniqueId());
        if (g == null) {
            noGang(p);
            return;
        }
        Tycoon.Profile o = ty.profile(p.getUniqueId());
        boolean leader = g.leader.equals(p.getUniqueId());
        Menu m = Menu.paint(p, PackArt.Theme.TYCOON, 6, Lang.t(p, "rf.gang.title", g.tag));
        m.set(4, Items.glow(Items.make(Material.RED_BANNER, "<" + g.color + "><bold>[" + g.tag + "] " + g.name,
                Lang.lines(p, "rf.gang.info", g.members.size(), MAX_MEMBERS, g.level, MAX_LEVEL, (int) Math.round(g.level * 4), g.points, Tycoon.money(g.bank)))));
        int slot = 10;
        for (UUID u : g.members) {
            boolean online = Bukkit.getPlayer(u) != null;
            List<String> lore = new ArrayList<>();
            lore.add(Lang.t(p, u.equals(g.leader) ? "rf.gang.role.leader" : "rf.gang.role.member"));
            lore.add(Lang.t(p, online ? "rf.gang.online" : "rf.gang.offline"));
            if (leader && !u.equals(p.getUniqueId())) lore.add(Lang.t(p, "rf.gang.kick.hint"));
            m.set(slot++, head(u, "<white>" + name(u), lore), e -> {
                if (!leader || u.equals(p.getUniqueId()) || !e.isShiftClick()) return;
                g.members.remove(u);
                dirty = true;
                tell(g, "rf.gang.kicked", name(u));
                Player k = Bukkit.getPlayer(u);
                if (k != null) Lang.msg(k, "rf.gang.kicked.you", g.name);
                menu(p);
            });
        }
        // the bank: put in a tenth or half of your cash
        m.label(28, "VLOŽIT|10 %", "PUT IN|10 %").label(29, "VLOŽIT|50 %", "PUT IN|50 %");
        m.set(28, Items.make(Material.GOLD_NUGGET, Lang.t(p, "rf.gang.deposit", "10 %"), Lang.lines(p, "rf.gang.deposit.lore", Tycoon.money(o.cash * 0.1))), e -> deposit(p, g, 0.1));
        m.set(29, Items.make(Material.GOLD_INGOT, Lang.t(p, "rf.gang.deposit", "50 %"), Lang.lines(p, "rf.gang.deposit.lore", Tycoon.money(o.cash * 0.5))), e -> deposit(p, g, 0.5));
        // the gang level, bought from the bank by the leader
        if (g.level < MAX_LEVEL) {
            long price = levelPrice(g.level);
            m.set(31, Items.make(Material.EXPERIENCE_BOTTLE, Lang.t(p, "rf.gang.levelup", g.level + 1), Lang.lines(p, "rf.gang.levelup.lore",
                    (g.level + 1) * 4, (g.bank >= price ? "<green>" : "<red>") + Tycoon.money(price), Lang.t(p, leader ? "rf.gang.click" : "rf.gang.leaderonly"))), e -> {
                if (!leader) return;
                if (g.bank < price) {
                    Sfx.play(p, Sfx.ERROR, 0.5f, 1f);
                    Lang.msg(p, "rf.gang.bank.low", Tycoon.money(price - g.bank));
                    return;
                }
                g.bank -= price;
                g.level++;
                dirty = true;
                tell(g, "rf.gang.leveled", g.level, g.level * 4);
                Sfx.play(p, Sfx.LEVELUP, 1f, 1.2f);
                menu(p);
            });
        } else m.set(31, Items.glow(Items.make(Material.EXPERIENCE_BOTTLE, Lang.t(p, "rf.gang.maxlevel"))));
        // a war (leader)
        if (g.warWith != null && gangs.containsKey(g.warWith)) {
            Gang e = gangs.get(g.warWith);
            m.set(33, Items.glow(Items.make(Material.NETHERITE_SWORD, Lang.t(p, "rf.gang.war.now", e.tag),
                    Lang.lines(p, "rf.gang.war.now.lore", g.warScore, e.warScore, Text.mmss((int) ((g.warUntil - System.currentTimeMillis()) / 1000))))));
        } else {
            m.set(33, Items.make(Material.IRON_SWORD, Lang.t(p, "rf.gang.war"), Lang.lines(p, "rf.gang.war.lore", Lang.t(p, leader ? "rf.gang.click" : "rf.gang.leaderonly"))), e -> {
                if (leader) wars(p, g);
            });
        }
        if (leader && g.members.size() < MAX_MEMBERS)
            m.set(34, Items.make(Material.WRITABLE_BOOK, Lang.t(p, "rf.gang.invite"), Lang.lines(p, "rf.gang.invite.lore")), e -> invite(p, g));
        m.set(40, Items.make(Material.GOLD_BLOCK, Lang.t(p, "rf.gang.top"), Lang.lines(p, "rf.gang.top.lore")), e -> top(p));
        if (leader) {
            m.set(42, Items.make(Material.NAME_TAG, Lang.t(p, "rf.gang.color"), Lang.lines(p, "rf.gang.color.lore")), e -> {
                int i = java.util.Arrays.asList(COLORS).indexOf(g.color);
                g.color = COLORS[(i + 1) % COLORS.length];
                dirty = true;
                menu(p);
            });
        }
        m.set(44, Items.make(Material.BARRIER, Lang.t(p, "rf.gang.leave"), Lang.lines(p, "rf.gang.leave.lore")), e -> {
            if (!e.isShiftClick()) return;
            leave(p, g);
            p.closeInventory();
        });
        m.set(45, Items.make(Material.ARROW, Lang.t(p, "word.back")), e -> ty.menus.tablet(p));
        m.fill(Material.GRAY_STAINED_GLASS_PANE);
        p.openInventory(m.getInventory());
    }

    private void noGang(Player p) {
        Tycoon.Profile o = ty.profile(p.getUniqueId());
        Menu m = Menu.paint(p, PackArt.Theme.TYCOON, 3, Lang.t(p, "rf.gang.none.title"));
        long price = createPrice();
        m.set(11, Items.make(Material.WHITE_BANNER, Lang.t(p, "rf.gang.create"), Lang.lines(p, "rf.gang.create.lore", (o.cash >= price ? "<green>" : "<red>") + Tycoon.money(price))), e -> {
            if (o.cash < price) {
                Sfx.play(p, Sfx.ERROR, 0.5f, 1f);
                Lang.msg(p, "rf.needcash", Tycoon.money(price - o.cash));
                return;
            }
            ty.plugin.chat().ask(p, "rf.gang.create.ask", text -> create(p, text));
        });
        String inv = invites.get(p.getUniqueId());
        Gang ig = inv == null || inviteUntil.getOrDefault(p.getUniqueId(), 0L) < System.currentTimeMillis() ? null : gangs.get(inv);
        if (ig != null) {
            m.set(13, Items.glow(Items.make(Material.PAPER, Lang.t(p, "rf.gang.invited", "<" + ig.color + ">[" + ig.tag + "] " + ig.name), Lang.lines(p, "rf.gang.invited.lore"))), e -> {
                if (e.isRightClick()) {
                    invites.remove(p.getUniqueId());
                    p.closeInventory();
                    return;
                }
                join(p, ig);
            });
        } else m.set(13, PackIcons.model(Items.make(Material.PAPER, Lang.t(p, "rf.gang.noinvite"), Lang.lines(p, "rf.gang.noinvite.lore")), "ui_none"));
        m.set(15, Items.make(Material.GOLD_BLOCK, Lang.t(p, "rf.gang.top"), Lang.lines(p, "rf.gang.top.lore")), e -> top(p));
        m.set(18, Items.make(Material.ARROW, Lang.t(p, "word.back")), e -> ty.menus.tablet(p));
        m.fill(Material.GRAY_STAINED_GLASS_PANE);
        p.openInventory(m.getInventory());
    }

    private void create(Player p, String text) {
        Tycoon.Profile o = ty.profile(p.getUniqueId());
        String clean = text.replaceAll("[^\\p{L}\\p{N} _-]", "").trim();
        if (clean.length() < 3 || clean.length() > 16) {
            Lang.msg(p, "rf.gang.badname");
            return;
        }
        if (ChatFilter.check(clean).ordinal() >= ChatFilter.Level.INSULT.ordinal()) {
            Lang.msg(p, "rf.gang.badname");
            return;
        }
        for (Gang g : gangs.values()) if (g.name.equalsIgnoreCase(clean)) {
            Lang.msg(p, "rf.gang.taken");
            return;
        }
        if (of(p.getUniqueId()) != null || o.cash < createPrice()) return;
        String letters = clean.replaceAll("[^\\p{L}\\p{N}]", "").toUpperCase(java.util.Locale.ROOT);
        String tag = letters.substring(0, Math.min(4, letters.length()));
        o.cash -= createPrice();
        ty.dirty();
        Gang g = new Gang();
        g.id = UUID.randomUUID().toString().substring(0, 8);
        g.name = clean;
        g.tag = tag;
        g.leader = p.getUniqueId();
        g.members.add(p.getUniqueId());
        g.color = COLORS[gangs.size() % COLORS.length];
        gangs.put(g.id, g);
        dirty = true;
        save();
        p.showTitle(Title.title(Text.mm("<" + g.color + "><bold>[" + g.tag + "] " + g.name), Text.mm(Lang.t(p, "rf.gang.created")),
                Title.Times.times(Duration.ofMillis(200), Duration.ofSeconds(3), Duration.ofMillis(500))));
        Sfx.play(p, Sfx.ACHIEVEMENT, 1f, 1.2f);
        for (Player other : ty.world.getPlayers()) if (!other.equals(p)) Lang.msg(other, "rf.gang.created.all", Disguise.shown(p), "<" + g.color + ">[" + g.tag + "] " + g.name);
    }

    private void join(Player p, Gang g) {
        invites.remove(p.getUniqueId());
        if (of(p.getUniqueId()) != null || !gangs.containsKey(g.id)) return;
        if (g.members.size() >= MAX_MEMBERS) {
            Lang.msg(p, "rf.gang.full");
            return;
        }
        g.members.add(p.getUniqueId());
        dirty = true;
        tell(g, "rf.gang.joined", Disguise.shown(p), g.members.size(), MAX_MEMBERS);
        Sfx.play(p, Sfx.LEVELUP, 1f, 1.4f);
        menu(p);
    }

    private void leave(Player p, Gang g) {
        g.members.remove(p.getUniqueId());
        Lang.msg(p, "rf.gang.left", g.name);
        if (g.members.isEmpty()) {
            // the last one out: the gang is gone (and its war with it)
            Gang e = g.warWith == null ? null : gangs.get(g.warWith);
            if (e != null) {
                e.warWith = null;
                e.warScore = 0;
                e.enemyScore = 0;
            }
            gangs.remove(g.id);
        } else {
            if (g.leader.equals(p.getUniqueId())) g.leader = g.members.iterator().next();
            tell(g, "rf.gang.left.all", Disguise.shown(p), name(g.leader));
        }
        dirty = true;
    }

    private void deposit(Player p, Gang g, double share) {
        Tycoon.Profile o = ty.profile(p.getUniqueId());
        double amount = Math.floor(o.cash * share);
        if (amount < 1) return;
        o.cash -= amount;
        g.bank += amount;
        ty.dirty();
        dirty = true;
        Sfx.play(p, Sfx.BANK, 0.8f, 1f);
        tell(g, "rf.gang.deposited", Disguise.shown(p), Tycoon.money(amount), Tycoon.money(g.bank));
        menu(p);
    }

    /** The leader invites players in the factory world who are in no gang. */
    private void invite(Player p, Gang g) {
        Menu m = Menu.paint(p, PackArt.Theme.TYCOON, 6, Lang.t(p, "rf.gang.invite"));
        int slot = 0;
        for (Player other : ty.world.getPlayers()) {
            if (other.equals(p) || of(other.getUniqueId()) != null || slot >= 45) continue;
            m.set(slot++, head(other.getUniqueId(), "<white>" + Disguise.shown(other), List.of(Lang.t(p, "rf.gang.invite.click"))), e -> {
                invites.put(other.getUniqueId(), g.id);
                inviteUntil.put(other.getUniqueId(), System.currentTimeMillis() + 120_000);
                Lang.msg(p, "rf.gang.invite.sent", Disguise.shown(other));
                Lang.msg(other, "rf.gang.invite.got", Disguise.shown(p), "<" + g.color + ">[" + g.tag + "] " + g.name);
                Sfx.play(other, Sfx.NOTIFY, 1f, 1f);
                p.closeInventory();
            });
        }
        if (slot == 0) m.set(22, Menu.none(Lang.t(p, "rf.gang.invite.nobody")));
        m.set(49, Items.make(Material.ARROW, Lang.t(p, "word.back")), e -> menu(p));
        m.fill(Material.GRAY_STAINED_GLASS_PANE);
        p.openInventory(m.getInventory());
    }

    /** Gangs with someone online: click one to declare war. */
    private void wars(Player p, Gang g) {
        Menu m = Menu.paint(p, PackArt.Theme.TYCOON, 6, Lang.t(p, "rf.gang.war"));
        int slot = 0;
        long now = System.currentTimeMillis();
        for (Gang e : gangs.values()) {
            if (e == g || slot >= 45) continue;
            long online = e.members.stream().filter(u -> { Player x = Bukkit.getPlayer(u); return x != null && ty.isTycoon(x.getWorld()); }).count();
            if (online == 0) continue;
            String key = pair(g, e);
            boolean busy = e.warWith != null;
            boolean cooling = warCooldown.getOrDefault(key, 0L) > now;
            m.set(slot++, Items.make(Material.RED_BANNER, "<" + e.color + ">[" + e.tag + "] " + e.name, Lang.lines(p, "rf.gang.war.target", online, e.points,
                    Lang.t(p, busy ? "rf.gang.war.busy" : cooling ? "rf.gang.war.cooling" : "rf.gang.war.declare"))), ev -> {
                if (busy || cooling || g.warWith != null) return;
                declare(g, e);
                p.closeInventory();
            });
        }
        if (slot == 0) m.set(22, Menu.none(Lang.t(p, "rf.gang.war.nobody")));
        m.set(49, Items.make(Material.ARROW, Lang.t(p, "word.back")), e -> menu(p));
        m.fill(Material.GRAY_STAINED_GLASS_PANE);
        p.openInventory(m.getInventory());
    }

    private static String pair(Gang a, Gang b) {
        return a.id.compareTo(b.id) < 0 ? a.id + ":" + b.id : b.id + ":" + a.id;
    }

    private void declare(Gang a, Gang b) {
        long until = System.currentTimeMillis() + WAR_MS;
        a.warWith = b.id;
        b.warWith = a.id;
        a.warUntil = b.warUntil = until;
        a.warScore = b.warScore = a.enemyScore = b.enemyScore = 0;
        warCooldown.put(pair(a, b), until + 60 * 60_000L);
        dirty = true;
        for (Gang g : List.of(a, b)) {
            Gang e = g == a ? b : a;
            for (UUID u : g.members) {
                Player p = Bukkit.getPlayer(u);
                if (p == null || !ty.isTycoon(p.getWorld())) continue;
                p.showTitle(Title.title(Text.mm(Lang.t(p, "rf.gang.war.start.title")), Text.mm(Lang.t(p, "rf.gang.war.start.sub", "<" + e.color + ">[" + e.tag + "] " + e.name)),
                        Title.Times.times(Duration.ofMillis(200), Duration.ofSeconds(3), Duration.ofMillis(500))));
                p.playSound(p.getLocation(), Sound.EVENT_RAID_HORN, 1f, 1f);
            }
        }
        for (Player p : ty.world.getPlayers())
            Lang.msg(p, "rf.gang.war.all", "<" + a.color + ">[" + a.tag + "]", "<" + b.color + ">[" + b.tag + "]");
    }

    void top(Player p) {
        Menu m = Menu.paint(p, PackArt.Theme.TYCOON, 4, Lang.t(p, "rf.gang.top"));
        List<Gang> l = new ArrayList<>(gangs.values());
        l.sort((x, y) -> Long.compare(y.points, x.points));
        for (int i = 0; i < Math.min(10, l.size()); i++) {
            Gang g = l.get(i);
            Material mat = i == 0 ? Material.GOLD_BLOCK : i == 1 ? Material.IRON_BLOCK : i == 2 ? Material.COPPER_BLOCK : Material.STONE;
            m.set(10 + i + (i >= 5 ? 4 : 0), Items.make(mat, "<gold>#" + (i + 1) + " <" + g.color + ">[" + g.tag + "] " + g.name,
                    Lang.lines(p, "rf.gang.top.line", g.points, g.members.size(), g.level, name(g.leader))));
        }
        if (l.isEmpty()) m.set(13, Menu.none(Lang.t(p, "rf.gang.top.empty")));
        m.set(27, Items.make(Material.ARROW, Lang.t(p, "word.back")), e -> menu(p));
        m.fill(Material.GRAY_STAINED_GLASS_PANE);
        p.openInventory(m.getInventory());
    }
}
