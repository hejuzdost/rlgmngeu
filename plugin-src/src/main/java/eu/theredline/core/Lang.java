package eu.theredline.core;

import org.bukkit.Bukkit;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.yaml.snakeyaml.Yaml;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * English and Czech translations. Texts live in plugins/RedlineCore/lang/messages_xx.yml
 * (written from the jar on every start, for reading: the plugin's own texts always win, so a change in the code
 * reaches the server. Keys that exist only in the file still work).
 */
public final class Lang {
    public enum Language {
        EN("en", ""), CS("cs", "");
        public final String code;
        /** Glyph drawn as a flag by the server resource pack. */
        public final String glyph;

        Language(String code, String glyph) {
            this.code = code;
            this.glyph = glyph;
        }

        public static Language of(String code) {
            return "cs".equals(code) ? CS : EN;
        }
    }

    private static final Map<Language, Map<String, String>> TEXT = new EnumMap<>(Language.class);

    private Lang() {}

    public static void load(Plugin plugin) {
        for (Language l : Language.values()) {
            String name = "lang/messages_" + l.code + ".yml";
            File file = new File(plugin.getDataFolder(), name);
            Map<String, String> map = new HashMap<>();
            if (file.exists()) {
                try (InputStream in = new FileInputStream(file)) {
                    map.putAll(read(in));
                } catch (IOException e) {
                    plugin.getLogger().warning("Could not read " + file + ": " + e.getMessage());
                }
            }
            map.putAll(read(plugin.getResource(name)));
            plugin.saveResource(name, true);
            TEXT.put(l, map);
        }
    }

    private static Map<String, String> read(InputStream in) {
        Map<String, String> out = new HashMap<>();
        if (in == null) return out;
        try (Reader r = new InputStreamReader(in, StandardCharsets.UTF_8)) {
            Object o = new Yaml().load(r);
            if (o instanceof Map<?, ?> m) m.forEach((k, v) -> out.put(String.valueOf(k), String.valueOf(v)));
        } catch (IOException ignored) {
        }
        return out;
    }

    public static Language of(CommandSender s) {
        return s instanceof Player p ? Language.of(RedlineCore.get().data(p).lang) : Language.EN;
    }

    public static String t(Language l, String key, Object... args) {
        String s = TEXT.getOrDefault(l, Map.of()).get(key);
        if (s == null) s = TEXT.getOrDefault(Language.EN, Map.of()).getOrDefault(key, key);
        for (int i = 0; i < args.length; i++) s = s.replace("{" + i + "}", String.valueOf(args[i]));
        return s;
    }

    public static String t(CommandSender s, String key, Object... args) {
        return t(of(s), key, args);
    }

    /** Multi-line text (item lore), split on new lines. */
    public static List<String> lines(CommandSender s, String key, Object... args) {
        return Arrays.asList(t(s, key, args).split("\n", -1));
    }

    public static void msg(CommandSender s, String key, Object... args) {
        Text.msg(s, t(s, key, args));
    }

    /** Send to every online player in their own language (and the console in English). */
    public static void broadcast(String key, Object... args) {
        for (Player p : Bukkit.getOnlinePlayers()) msg(p, key, args);
        msg(Bukkit.getConsoleSender(), key, args);
    }
}
