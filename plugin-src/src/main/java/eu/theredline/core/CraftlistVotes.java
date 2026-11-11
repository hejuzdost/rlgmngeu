package eu.theredline.core;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.bukkit.Bukkit;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.io.DataInputStream;
import java.io.File;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Duration;
import java.util.Base64;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Server list votes (craftlist.cz) over the NuVotifier v2 protocol, built in: the list connects to
 * {@code craftlist.votifier-port}, gets a challenge and sends the vote signed with the shared token (HMAC-SHA256).
 * Each vote gives one free crate (opened in the lobby), is announced in game and in the Discord channel 🗳・hlasovani.
 * A nick that has never played gets it on first join. The token is made on the first start; founders see it with /vote setup.
 */
public final class CraftlistVotes implements Listener {
    public static final String VOTE_URL = "https://craftlist.cz/rlgmng";
    private static final short MAGIC = 0x733A;
    /** The same nick again this soon is a duplicate (the list lets a player vote every 2 hours). */
    private static final long SAME_NICK_MS = 110 * 60_000L;

    private final RedlineCore plugin;
    private final File file;
    private final YamlConfiguration state;
    private final Map<String, Long> lastVote = new HashMap<>();
    private final SecureRandom random = new SecureRandom();
    private volatile ServerSocket server;
    private ExecutorService workers;

    public CraftlistVotes(RedlineCore plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "craftlist-votes.yml");
        this.state = YamlConfiguration.loadConfiguration(file);
    }

    public void start() {
        plugin.getConfig().addDefault("craftlist.votifier-port", 8192);
        if (token().isEmpty()) {
            byte[] b = new byte[24];
            random.nextBytes(b);
            plugin.getConfig().set("craftlist.votifier-token", Base64.getUrlEncoder().withoutPadding().encodeToString(b));
            plugin.saveConfig();
        }
        int port = port();
        workers = Executors.newFixedThreadPool(3, r -> {
            Thread t = new Thread(r, "Votifier-worker");
            t.setDaemon(true);
            return t;
        });
        Thread accept = new Thread(() -> {
            try (ServerSocket s = new ServerSocket()) {
                s.setReuseAddress(true);
                s.bind(new InetSocketAddress(port));
                server = s;
                plugin.getLogger().info("Votifier (v2) listening on port " + port);
                while (!s.isClosed()) {
                    Socket c = s.accept();
                    workers.execute(() -> handle(c));
                }
            } catch (Exception ex) {
                if (server == null || !server.isClosed()) plugin.getLogger().warning("Votifier stopped: " + ex.getMessage());
            }
        }, "Votifier");
        accept.setDaemon(true);
        accept.start();
    }

    public void stop() {
        try {
            if (server != null) server.close();
        } catch (java.io.IOException ignored) {
        }
        if (workers != null) workers.shutdownNow();
    }

    private String token() {
        return plugin.getConfig().getString("craftlist.votifier-token", "").trim();
    }

    private int port() {
        return plugin.getConfig().getInt("craftlist.votifier-port", 8192);
    }

    // ---------------------------------------------------------------- the protocol

    /** One connection: greeting with a challenge, one signed vote, the answer. */
    private void handle(Socket c) {
        try (c) {
            c.setSoTimeout(5000);
            byte[] ch = new byte[16];
            random.nextBytes(ch);
            String challenge = Base64.getUrlEncoder().withoutPadding().encodeToString(ch);
            OutputStream out = c.getOutputStream();
            out.write(("VOTIFIER 2 " + challenge + "\n").getBytes(StandardCharsets.UTF_8));
            out.flush();
            DataInputStream in = new DataInputStream(c.getInputStream());
            if (in.readShort() != MAGIC) {
                reply(out, "error", "Only NuVotifier v2 (token) is supported");
                return;
            }
            int len = in.readUnsignedShort();
            if (len <= 0 || len > 16_384) {
                reply(out, "error", "Bad length");
                return;
            }
            byte[] body = new byte[len];
            in.readFully(body);
            JsonObject msg = JsonParser.parseString(new String(body, StandardCharsets.UTF_8)).getAsJsonObject();
            String payload = msg.get("payload").getAsString();
            byte[] sig = Base64.getDecoder().decode(msg.get("signature").getAsString());
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(token().getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            if (!MessageDigest.isEqual(mac.doFinal(payload.getBytes(StandardCharsets.UTF_8)), sig)) {
                reply(out, "error", "Bad signature");
                plugin.getLogger().warning("Votifier: a vote with a wrong signature from " + c.getInetAddress().getHostAddress());
                return;
            }
            JsonObject vote = JsonParser.parseString(payload).getAsJsonObject();
            if (!vote.has("challenge") || !challenge.equals(vote.get("challenge").getAsString())) {
                reply(out, "error", "Bad challenge");
                return;
            }
            String nick = vote.has("username") ? vote.get("username").getAsString().trim() : "";
            String service = vote.has("serviceName") ? vote.get("serviceName").getAsString() : "?";
            reply(out, "ok", null);
            if (!nick.matches("[A-Za-z0-9_]{2,16}")) {
                plugin.getLogger().info("Votifier: vote from " + service + " with an invalid nick, ignored");
                return;
            }
            Bukkit.getScheduler().runTask(plugin, () -> vote(nick, service));
        } catch (Exception ex) {
            plugin.getLogger().fine("Votifier connection failed: " + ex);
        }
    }

    private static void reply(OutputStream out, String status, String error) throws java.io.IOException {
        JsonObject o = new JsonObject();
        o.addProperty("status", status);
        if (error != null) {
            o.addProperty("cause", "Error");
            o.addProperty("error", error);
        }
        out.write((o + "\r\n").getBytes(StandardCharsets.UTF_8));
        out.flush();
    }

    // ---------------------------------------------------------------- the reward

    private void vote(String nick, String service) {
        String key = nick.toLowerCase(Locale.ROOT);
        long now = System.currentTimeMillis();
        Long last = lastVote.get(key);
        if (last != null && now - last < SAME_NICK_MS) {
            plugin.getLogger().info("Votifier: " + nick + " voted again too soon (" + service + "), no crate");
            return;
        }
        lastVote.put(key, now);
        Player online = Bukkit.getPlayerExact(nick);
        UUID id = online != null ? online.getUniqueId() : plugin.dataStore().find(nick);
        PlayerData d = id == null ? null : plugin.dataStore().peek(id);
        String name = d != null && d.name != null ? d.name : nick;
        if (d == null) {
            // never played: the crate waits for that nick
            state.set("pending." + key, state.getInt("pending." + key) + 1);
            save();
        } else {
            d.freeCrates++;
            plugin.dataStore().markDirty();
            if (online != null) thank(online, 1);
        }
        plugin.getLogger().info("Vote (" + service + "): " + name + " +1 crate" + (d == null ? " (waits for the first join)" : ""));
        for (Player o : Bukkit.getOnlinePlayers()) {
            if (o.equals(online)) continue;
            // a line of its own with a chime, so it isn't lost in the chat
            o.sendMessage(net.kyori.adventure.text.Component.empty());
            o.sendMessage(Text.mm(Lang.t(o, "cvote.announce", name, link(o))));
            o.sendMessage(net.kyori.adventure.text.Component.empty());
            o.playSound(o.getLocation(), org.bukkit.Sound.BLOCK_NOTE_BLOCK_CHIME, 0.7f, 1.4f);
        }
        plugin.discord().vote(name);
    }

    private void thank(Player p, int n) {
        p.showTitle(net.kyori.adventure.title.Title.title(Text.mm(Lang.t(p, "cvote.title")), Text.mm(Lang.t(p, "cvote.sub")),
                net.kyori.adventure.title.Title.Times.times(Duration.ofMillis(300), Duration.ofSeconds(3), Duration.ofMillis(600))));
        Lang.msg(p, "cvote.thanks", n, plugin.crates().freeLeft(p));
        Sfx.play(p, Sfx.CRATE_BIG);
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onJoin(PlayerJoinEvent e) {
        Player p = e.getPlayer();
        String k = "pending." + p.getName().toLowerCase(Locale.ROOT);
        int n = state.getInt(k);
        if (n <= 0) return;
        state.set(k, null);
        save();
        plugin.data(p).freeCrates += n;
        plugin.dataStore().markDirty();
        Bukkit.getScheduler().runTaskLater(plugin, () -> { if (p.isOnline()) thank(p, n); }, 60L);
    }

    /** /vote: the link to the vote page; /vote setup (founders): the port and the token for the server list. */
    public void command(org.bukkit.command.CommandSender s, String[] args) {
        if (args.length > 0 && args[0].equalsIgnoreCase("setup")) {
            if (!(s instanceof Player p) || Rank.level(p) < 100) {
                // players only (the console output is logged, and the logs go to Discord)
                Lang.msg(s, "cmd.noperm");
                return;
            }
            String t = token();
            s.sendMessage(Text.mm("<gold><bold>Votifier</bold> <gray>(NuVotifier v2)\n<gray>Port: <white>" + port()
                    + "\n<gray>Token: <click:copy_to_clipboard:'" + t + "'><hover:show_text:'Klikni a zkopíruj'><yellow><u>klikni a zkopíruj</u></yellow></hover></click>"
                    + "\n<dark_gray>Nikomu ho neukazuj. Vlož ho na CraftList do „Votifier public key / NuVotifier token“."));
            return;
        }
        Lang.msg(s, "cvote.cmd", s instanceof Player p ? link(p) : VOTE_URL);
    }

    /** The vote page with the nick filled in (a nick is only letters, digits and _). */
    static String link(Player p) {
        return VOTE_URL + "?nickname=" + java.net.URLEncoder.encode(p.getName(), java.nio.charset.StandardCharsets.UTF_8);
    }

    private void save() {
        try {
            state.save(file);
        } catch (java.io.IOException ex) {
            plugin.getLogger().warning("Could not save craftlist-votes.yml: " + ex.getMessage());
        }
    }
}
