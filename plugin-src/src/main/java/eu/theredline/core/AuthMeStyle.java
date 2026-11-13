package eu.theredline.core;

import org.bukkit.Bukkit;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Map;

/**
 * AuthMe's own texts that the team sees (who else plays from the same IP: "Hráč X vlastní tyto účty") in the
 * RLGMNG look instead of AuthMe's plain lines. Its message files live on the server (plugins/AuthMe/messages),
 * so they are set here on start; if anything changed, AuthMe reloads them at once.
 */
final class AuthMeStyle {
    private AuthMeStyle() {}

    private static final String TAG = "&8[&cRLG&fMNG&8] ";

    /** File -> key -> text. */
    private static final Map<String, Map<String, String>> TEXTS = Map.of(
            "messages_cz.yml", Map.of(
                    "accounts_owned_self", TAG + "&7Tvoje účty &8(&f%count&8)&7:",
                    "accounts_owned_other", TAG + "&eVíc účtů z jedné IP: &f%name &8(&f%count&8)&7:"),
            "messages_en.yml", Map.of(
                    "accounts_owned_self", TAG + "&7Your accounts &8(&f%count&8)&7:",
                    "accounts_owned_other", TAG + "&eSeveral accounts on one IP: &f%name &8(&f%count&8)&7:"));

    static void apply(RedlineCore plugin) {
        File dir = new File(plugin.getDataFolder().getParentFile(), "AuthMe/messages");
        if (!dir.isDirectory()) return;
        boolean changed = false;
        for (var file : TEXTS.entrySet()) {
            File f = new File(dir, file.getKey());
            if (!f.isFile()) continue;
            try {
                String text = Files.readString(f.toPath(), StandardCharsets.UTF_8), now = text;
                for (var e : file.getValue().entrySet()) {
                    java.util.regex.Matcher m = java.util.regex.Pattern.compile("(?m)^(\\s*" + e.getKey() + ": ).*$").matcher(now);
                    if (m.find()) now = now.substring(0, m.start()) + m.group(1) + "'" + e.getValue().replace("'", "''") + "'" + now.substring(m.end());
                }
                if (!now.equals(text)) {
                    Files.writeString(f.toPath(), now, StandardCharsets.UTF_8);
                    changed = true;
                }
            } catch (IOException ex) {
                plugin.getLogger().warning("Could not restyle AuthMe's " + file.getKey() + ": " + ex.getMessage());
            }
        }
        if (changed && Bukkit.getPluginManager().isPluginEnabled("AuthMe"))
            Bukkit.getScheduler().runTask(plugin, () -> Bukkit.dispatchCommand(Bukkit.getConsoleSender(), "authme reload"));
    }
}
