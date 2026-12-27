package eu.theredline.core;

import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;

import java.util.Map;
import java.util.Set;

/**
 * Games are joined only from the lobby (compass and NPCs), never by command - so typing /duels in the
 * middle of BedWars can't pull a player out into another game. Admins keep the commands for testing.
 */
public final class CommandGate implements Listener {
    private static final Set<String> GAMES = Set.of("bw", "bedwars", "pillars", "itemchaos", "pil", "speedbuilders", "spb", "speedbuilder",
            "bb", "buildbattle", "duel", "duels", "pvp", "parkour", "pk", "spy", "findthespy", "fts");
    private static final Set<String> DUEL = Set.of("duel", "duels", "pvp");
    /** Commands that move you into a world of its own: allowed from the main lobby or inside that world. */
    private static final Map<String, String> WORLDS = Map.ofEntries(
            Map.entry("survival", "survival"), Map.entry("smp", "survival"),
            Map.entry("bublina", "bubble"), Map.entry("bub", "bubble"), Map.entry("bubbles", "bubble"),
            Map.entry("tycoon", "tycoon"), Map.entry("tovarna", "tycoon"), Map.entry("factory", "tycoon"),
            Map.entry("is", "skyblock"), Map.entry("island", "skyblock"), Map.entry("ostrov", "skyblock"),
            Map.entry("skyblock", "skyblock"), Map.entry("sb", "skyblock"),
            Map.entry("vez", "tower"), Map.entry("veze", "tower"), Map.entry("tower", "tower"), Map.entry("roguelike", "tower"));

    /** Server/admin commands players never get (and never see in tab completion). */
    private static final Set<String> ADMIN = Set.of("plugins", "pl", "version", "ver", "about", "icanhasbukkit", "authme", "lp", "luckperms",
            "lpb", "perm", "perms", "permissions", "paper", "spigot", "bukkit", "timings", "mspt", "tps", "op", "deop", "gamemode", "gm",
            "give", "kill", "tp", "teleport", "stop", "reload", "rl", "whitelist", "ban", "ban-ip", "pardon", "kick", "save-all", "save-on",
            "save-off", "difficulty", "effect", "enchant", "xp", "experience", "time", "weather", "gamerule", "summon", "setblock", "fill",
            "clone", "data", "execute", "function", "scoreboard", "team", "tellraw", "title", "worldborder", "me", "say", "trigger", "debug",
            "spark", "datapack", "list", "seed", "locate", "item", "attribute", "damage", "ride", "tick", "transfer", "random", "place");

    private final RedlineCore plugin;

    public CommandGate(RedlineCore plugin) {
        this.plugin = plugin;
    }

    /** Players don't even see the admin commands (or plugin:command forms) when they press Tab. */
    @EventHandler
    public void onTabList(org.bukkit.event.player.PlayerCommandSendEvent e) {
        if (Rank.level(e.getPlayer()) >= Rank.STAFF) return;
        boolean building = plugin.buildMode().building(e.getPlayer());
        e.getCommands().removeIf(c -> c.contains(":") || ADMIN.contains(c.toLowerCase()) && !(building && VanillaCommands.BUILD.contains(c.toLowerCase())));
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onCommand(PlayerCommandPreprocessEvent e) {
        Player p = e.getPlayer();
        if (Rank.level(p) >= Rank.ADMINISTRATOR) return;
        String[] parts = e.getMessage().substring(1).trim().split("\\s+");
        String label = parts[0].toLowerCase();
        int colon = label.indexOf(':');
        if (colon >= 0) label = label.substring(colon + 1);
        String sub = parts.length > 1 ? parts[1].toLowerCase() : "";
        if (Rank.level(p) < Rank.STAFF && (colon >= 0 || ADMIN.contains(label)) && !(colon < 0 && VanillaCommands.BUILD.contains(label) && plugin.buildMode().building(p))) {
            e.setCancelled(true);
            Lang.msg(p, "cmd.noaccess");
            return;
        }
        boolean inLobby = plugin.lobby().isLobby(p.getWorld()) && !plugin.gameLobby().inside(p.getLocation()) && !plugin.busy(p);
        if (GAMES.contains(label)) {
            if (sub.equals("leave")) return;
            // duel challenges (/duel <player>, accept, deny) still work, but only from the main lobby or the Duels one
            if (DUEL.contains(label) && !sub.isEmpty() && (inLobby || plugin.duels().isWorld(p.getWorld()) && !plugin.duels().fighting(p))) return;
            e.setCancelled(true);
            Lang.msg(p, "cmd.lobbyonly");
            return;
        }
        String world = WORLDS.get(label);
        if (world == null) return;
        World w = p.getWorld();
        boolean there = switch (world) {
            case "survival" -> plugin.survival().isSurvival(w);
            case "bubble" -> plugin.survival().isBubble(w);
            case "tycoon" -> plugin.tycoon().isTycoon(w);
            case "tower" -> plugin.tower().isTower(w);
            default -> plugin.skyblock().isSkyblock(w);
        };
        if (there || inLobby) return;
        e.setCancelled(true);
        Lang.msg(p, "cmd.lobbyonly");
    }
}
