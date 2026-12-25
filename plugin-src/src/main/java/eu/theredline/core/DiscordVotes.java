package eu.theredline.core;

import net.dv8tion.jda.api.components.actionrow.ActionRow;
import net.dv8tion.jda.api.components.buttons.Button;
import net.dv8tion.jda.api.entities.User;
import net.dv8tion.jda.api.entities.emoji.Emoji;
import net.dv8tion.jda.api.events.interaction.component.ButtonInteractionEvent;
import net.dv8tion.jda.api.exceptions.ErrorResponseException;
import net.dv8tion.jda.api.requests.ErrorResponse;
import org.bukkit.Bukkit;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Vote reminders: whoever turns them on with the button under a vote gets one direct message when they may vote on
 * CraftList again (two hours after their last vote). One vote, one reminder: who stops voting is left alone, and
 * nobody is woken up at night.
 */
final class DiscordVotes {
    private static final long EVERY_MS = 2 * 3600_000L;
    private static final int QUIET_FROM = 22, QUIET_TO = 8;

    private final DiscordBot bot;
    private final File file;
    private final Set<String> on = ConcurrentHashMap.newKeySet();
    /** Discord id -> when they may vote again (kept for everybody linked, so turning it on right after a vote works). */
    private final Map<String, Long> due = new ConcurrentHashMap<>();

    DiscordVotes(DiscordBot bot) {
        this.bot = bot;
        this.file = new File(bot.plugin.getDataFolder(), "discord-votes.yml");
        YamlConfiguration y = YamlConfiguration.loadConfiguration(file);
        on.addAll(y.getStringList("on"));
        ConfigurationSection s = y.getConfigurationSection("due");
        if (s != null) for (String k : s.getKeys(false)) due.put(k, s.getLong(k));
        Bukkit.getScheduler().runTaskTimerAsynchronously(bot.plugin, this::tick, 20L * 60, 20L * 60);
    }

    private synchronized void save() {
        YamlConfiguration y = new YamlConfiguration();
        y.set("on", new ArrayList<>(on));
        due.forEach((k, v) -> y.set("due." + k, v));
        try {
            y.save(file);
        } catch (Exception ex) {
            bot.plugin.getLogger().warning("Could not save discord-votes.yml: " + ex.getMessage());
        }
    }

    static Button button() {
        return Button.secondary("vote:remind", "Připomínat").withEmoji(Emoji.fromUnicode("⏰"));
    }

    /** Somebody voted (on the server thread). */
    void voted(String player) {
        UUID id = bot.plugin.dataStore().find(player);
        PlayerData d = id == null ? null : bot.plugin.dataStore().peek(id);
        if (d == null || d.discordId == null) return;
        due.put(d.discordId, System.currentTimeMillis() + EVERY_MS);
        Bukkit.getScheduler().runTaskAsynchronously(bot.plugin, this::save);
    }

    /** "vote:remind" under a vote turns it on or off, "vote:off" in the message itself only off. */
    void button(ButtonInteractionEvent e) {
        String u = e.getUser().getId();
        boolean had = on.contains(u);
        if (had || e.getComponentId().equals("vote:off")) {
            on.remove(u);
            save();
            e.reply("🔕 Připomínky hlasování jsou vypnuté. Zapneš je znovu tlačítkem ⏰ v " + bot.mention("vote") + ".").setEphemeral(true).queue(null, err -> {});
            return;
        }
        e.deferReply(true).queue(null, err -> {});
        if (bot.linkedPlayer(u) == null) {
            e.getHook().sendMessage("🔗 Nejdřív si propoj účet (ve hře `/link`), ať vím, který hlas je tvůj.").queue(null, err -> {});
            return;
        }
        on.add(u);
        save();
        Long next = due.get(u);
        e.getHook().sendMessage("⏰ Zapnuto! " + (next != null && next > System.currentTimeMillis() ? "Napíšu ti <t:" + next / 1000 + ":R>" : "Dvě hodiny po každém tvém hlasu ti napíšu")
                + " do soukromých zpráv, že můžeš hlasovat znovu (v noci ne). Dalším kliknutím to vypneš.").queue(null, err -> {});
    }

    private void tick() {
        if (!bot.connected()) return;
        int hour = LocalTime.now(ZoneId.of("Europe/Prague")).getHour();
        if (hour >= QUIET_FROM || hour < QUIET_TO) return;
        long now = System.currentTimeMillis();
        List<String> ready = new ArrayList<>();
        for (var en : due.entrySet()) if (en.getValue() <= now) ready.add(en.getKey());
        if (ready.isEmpty()) return;
        for (String u : ready) {
            Long at = due.remove(u);
            if (at == null) continue;
            // not after a long outage: a reminder of a vote from last week makes no sense
            if (on.contains(u) && now - at < 24 * 3600_000L) remind(u);
        }
        save();
    }

    private void remind(String u) {
        bot.jda.retrieveUserById(u).flatMap(User::openPrivateChannel)
                .flatMap(c -> c.sendMessage("🗳 Už zase můžeš hlasovat pro **RLGMNG.eu**! Za hlas máš v lobby **bednu zdarma**.")
                        .addComponents(ActionRow.of(Button.link(CraftlistVotes.VOTE_URL, "Hlasovat").withEmoji(Emoji.fromUnicode("🗳")),
                                Button.secondary("vote:off", "Už nepřipomínat").withEmoji(Emoji.fromUnicode("🔕")))))
                .queue(null, err -> {
                    // their messages are closed: no point in trying after every vote
                    if (err instanceof ErrorResponseException ex && ex.getErrorResponse() == ErrorResponse.CANNOT_SEND_TO_USER && on.remove(u)) save();
                });
    }
}
