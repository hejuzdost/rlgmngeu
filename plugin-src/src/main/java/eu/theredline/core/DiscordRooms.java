package eu.theredline.core;

import net.dv8tion.jda.api.EmbedBuilder;
import net.dv8tion.jda.api.Permission;
import net.dv8tion.jda.api.components.actionrow.ActionRow;
import net.dv8tion.jda.api.components.buttons.Button;
import net.dv8tion.jda.api.components.label.Label;
import net.dv8tion.jda.api.components.selections.EntitySelectMenu;
import net.dv8tion.jda.api.components.textinput.TextInput;
import net.dv8tion.jda.api.components.textinput.TextInputStyle;
import net.dv8tion.jda.api.entities.Guild;
import net.dv8tion.jda.api.entities.Member;
import net.dv8tion.jda.api.entities.Message;
import net.dv8tion.jda.api.entities.channel.concrete.Category;
import net.dv8tion.jda.api.entities.channel.concrete.VoiceChannel;
import net.dv8tion.jda.api.entities.channel.unions.AudioChannelUnion;
import net.dv8tion.jda.api.entities.emoji.Emoji;
import net.dv8tion.jda.api.events.guild.voice.GuildVoiceUpdateEvent;
import net.dv8tion.jda.api.events.interaction.ModalInteractionEvent;
import net.dv8tion.jda.api.events.interaction.component.ButtonInteractionEvent;
import net.dv8tion.jda.api.events.interaction.component.EntitySelectInteractionEvent;
import net.dv8tion.jda.api.interactions.modals.ModalMapping;
import net.dv8tion.jda.api.modals.Modal;
import net.dv8tion.jda.api.utils.MarkdownSanitizer;
import org.bukkit.Bukkit;
import org.bukkit.configuration.ConfigurationSection;

import java.awt.Color;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Own voice rooms: joining "➕ Vytvořit roomku" makes a room for the member and moves them in. The owner runs it from
 * the panel in the room's chat (open / locked / hidden, invite, kick, limit, name, hand over). An empty room is deleted;
 * when the owner leaves, the room goes to someone still in it.
 */
final class DiscordRooms {
    private static final String CREATOR_NAME = "➕ Vytvořit roomku";
    private static final int MAX_ROOMS = 50;
    private static final long COOLDOWN_MS = 20_000;
    private static final Rank[] TEAM = {Rank.FOUNDER, Rank.MANAGEMENT, Rank.ADMIN, Rank.MOD, Rank.HELPER};
    /** What the owner and the invited get in the room. */
    private static final EnumSet<Permission> GUEST = EnumSet.of(Permission.VIEW_CHANNEL, Permission.VOICE_CONNECT, Permission.VOICE_SPEAK,
            Permission.VOICE_STREAM, Permission.VOICE_USE_VAD, Permission.MESSAGE_SEND, Permission.MESSAGE_HISTORY);
    private static final EnumSet<Permission> NONE = EnumSet.noneOf(Permission.class);

    enum Mode { OPEN, LOCKED, HIDDEN }

    private static final class Room {
        volatile long owner;
        volatile Mode mode;

        Room(long owner, Mode mode) {
            this.owner = owner;
            this.mode = mode;
        }
    }

    private final DiscordBot bot;
    private final Map<Long, Room> rooms = new ConcurrentHashMap<>();
    private final Map<Long, Long> lastMade = new ConcurrentHashMap<>();
    private final Set<Long> making = ConcurrentHashMap.newKeySet();
    private final Map<Long, List<Long>> renames = new ConcurrentHashMap<>();
    private volatile long creator;

    DiscordRooms(DiscordBot bot) {
        this.bot = bot;
    }

    // ---------------------------------------------------------------- setup

    /** The creator channel, and the rooms from before the restart: the empty ones go, the rest keep their owner. */
    void setup() {
        Category cat = bot.category("rooms");
        if (cat == null) return;
        Guild g = bot.guild;
        Long saved = bot.savedId("ch.roomcreate");
        VoiceChannel c = saved == null ? null : g.getVoiceChannelById(saved);
        if (c == null) for (VoiceChannel v : cat.getVoiceChannels()) if (v.getName().equals(CREATOR_NAME)) c = v;
        if (c == null) c = cat.createVoiceChannel(CREATOR_NAME).complete();
        else if (c.getParentCategory() == null || c.getParentCategory().getIdLong() != cat.getIdLong()) c.getManager().setParent(cat).complete();
        bot.saveId("ch.roomcreate", c.getIdLong());
        creator = c.getIdLong();
        try {
            // everyone linked can join it; nobody stays there long enough to talk
            c.getManager().sync(cat).complete();
            c.getManager().putRolePermissionOverride(audience(), EnumSet.of(Permission.VIEW_CHANNEL, Permission.VOICE_CONNECT), EnumSet.of(Permission.VOICE_SPEAK)).complete();
            cat.modifyVoiceChannelPositions().selectPosition(c).moveTo(0).complete();
        } catch (Exception ignored) {
        }
        ConfigurationSection s = bot.plugin.getConfig().getConfigurationSection("discord.rooms");
        for (VoiceChannel v : cat.getVoiceChannels()) {
            if (v.getIdLong() == creator) continue;
            long owner = s == null ? 0 : parse(s.getString(v.getId() + ".owner"));
            if (v.getMembers().isEmpty() || owner == 0) {
                if (v.getMembers().isEmpty()) v.delete().queue(null, err -> {});
                forget(v.getIdLong());
                continue;
            }
            Mode mode;
            try {
                mode = Mode.valueOf(s.getString(v.getId() + ".mode", "OPEN"));
            } catch (IllegalArgumentException ex) {
                mode = Mode.OPEN;
            }
            rooms.put(v.getIdLong(), new Room(owner, mode));
            if (v.getMembers().stream().noneMatch(m -> m.getIdLong() == owner)) handOver(v);
        }
        if (s != null) for (String k : s.getKeys(false)) if (!rooms.containsKey(parse(k))) forget(parse(k));
        // whoever sat down in the creator channel while the bot was away gets a room now
        VoiceChannel wait = g.getVoiceChannelById(creator);
        if (wait != null) for (Member m : wait.getMembers()) if (!m.getUser().isBot()) make(m);
    }

    /** The channel is gone (deleted by hand too). */
    void gone(long ch) {
        if (rooms.containsKey(ch)) forget(ch);
        renames.remove(ch);
    }

    private static long parse(String s) {
        try {
            return s == null ? 0 : Long.parseLong(s);
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    /** Who a room is open to: linked members (or everyone when there is no such role). */
    private long audience() {
        Long linked = bot.roles.get("LINKED");
        return linked == null ? bot.guild.getPublicRole().getIdLong() : linked;
    }

    private void remember(long ch, Room r) {
        Bukkit.getScheduler().runTask(bot.plugin, () -> {
            bot.plugin.getConfig().set("discord.rooms." + ch + ".owner", String.valueOf(r.owner));
            bot.plugin.getConfig().set("discord.rooms." + ch + ".mode", r.mode.name());
            bot.plugin.saveConfig();
        });
    }

    private void forget(long ch) {
        rooms.remove(ch);
        if (!bot.plugin.isEnabled()) return;
        Bukkit.getScheduler().runTask(bot.plugin, () -> {
            if (!bot.plugin.getConfig().contains("discord.rooms." + ch)) return;
            bot.plugin.getConfig().set("discord.rooms." + ch, null);
            bot.plugin.saveConfig();
        });
    }

    // ---------------------------------------------------------------- joining and leaving

    void voice(GuildVoiceUpdateEvent e) {
        Member m = e.getMember();
        if (m.getUser().isBot()) return;
        AudioChannelUnion left = e.getChannelLeft(), joined = e.getChannelJoined();
        if (left != null && rooms.containsKey(left.getIdLong())) left(left.asVoiceChannel(), m);
        if (joined != null && joined.getIdLong() == creator) make(m);
    }

    private void make(Member m) {
        Guild g = bot.guild;
        // already has a room: back into it
        for (var en : rooms.entrySet()) {
            if (en.getValue().owner != m.getIdLong()) continue;
            VoiceChannel own = g.getVoiceChannelById(en.getKey());
            if (own != null) {
                g.moveVoiceMember(m, own).queue(null, err -> {});
                return;
            }
        }
        Category cat = bot.category("rooms");
        long now = System.currentTimeMillis();
        if (cat == null || rooms.size() >= MAX_ROOMS || now - lastMade.getOrDefault(m.getIdLong(), 0L) < COOLDOWN_MS || !making.add(m.getIdLong())) {
            g.kickVoiceMember(m).queue(null, err -> {});
            return;
        }
        lastMade.put(m.getIdLong(), now);
        String name = "🔊 " + cut(m.getEffectiveName(), 28);
        cat.createVoiceChannel(name)
                .addRolePermissionOverride(audience(), EnumSet.of(Permission.VIEW_CHANNEL, Permission.VOICE_CONNECT, Permission.VOICE_SPEAK), NONE)
                .addMemberPermissionOverride(m.getIdLong(), GUEST, NONE)
                .queue(vc -> {
                    Room r = new Room(m.getIdLong(), Mode.OPEN);
                    rooms.put(vc.getIdLong(), r);
                    remember(vc.getIdLong(), r);
                    making.remove(m.getIdLong());
                    g.moveVoiceMember(m, vc).queue(ok -> panel(vc, r), err -> {
                        bot.plugin.getLogger().warning("Discord rooms: could not move " + m.getEffectiveName() + " (give the bot \"Move Members\"): " + err.getMessage());
                        panel(vc, r);
                    });
                }, err -> {
                    making.remove(m.getIdLong());
                    bot.plugin.getLogger().warning("Discord rooms: could not make a room: " + err.getMessage());
                });
    }

    private void left(VoiceChannel vc, Member m) {
        Room r = rooms.get(vc.getIdLong());
        if (r == null) return;
        if (humans(vc).isEmpty()) {
            forget(vc.getIdLong());
            vc.delete().queue(null, err -> {});
        } else if (r.owner == m.getIdLong()) handOver(vc);
    }

    private static List<Member> humans(VoiceChannel vc) {
        List<Member> out = new ArrayList<>();
        for (Member x : vc.getMembers()) if (!x.getUser().isBot()) out.add(x);
        return out;
    }

    /** The owner left: whoever has been in the room gets it. */
    private void handOver(VoiceChannel vc) {
        List<Member> in = humans(vc);
        if (in.isEmpty()) return;
        setOwner(vc, in.get(0), "👑 Majitel odešel, roomku teď spravuje " + in.get(0).getAsMention() + ".");
    }

    private void setOwner(VoiceChannel vc, Member to, String note) {
        Room r = rooms.get(vc.getIdLong());
        if (r == null) return;
        r.owner = to.getIdLong();
        remember(vc.getIdLong(), r);
        vc.getManager().putMemberPermissionOverride(to.getIdLong(), GUEST, NONE).queue(null, err -> {});
        vc.sendMessage(note).setAllowedMentions(EnumSet.of(Message.MentionType.USER)).queue(null, err -> {});
    }

    // ---------------------------------------------------------------- the panel

    private void panel(VoiceChannel vc, Room r) {
        EmbedBuilder b = new EmbedBuilder().setColor(new Color(0x5865F2)).setTitle("🔊 Tvoje roomka")
                .setDescription("<@" + r.owner + ">, tohle je tvoje roomka. Spravuješ ji tlačítky níž (jen ty a tým).\n\n"
                        + "🔓 **Otevřít**: může se připojit každý\n"
                        + "🔒 **Zamknout**: roomku všichni vidí, připojit se můžou jen pozvaní\n"
                        + "🙈 **Skrýt**: roomku vidí jen pozvaní\n"
                        + "➕ **Pozvat** / ➖ **Vyhodit** hráče · 👥 **Limit** lidí · ✏ **Přejmenovat** · 👑 **Předat** roomku\n\n"
                        + "Když všichni odejdou, roomka se sama smaže.")
                .setFooter(DiscordBot.FOOTER);
        vc.sendMessage("<@" + r.owner + ">").setEmbeds(b.build()).setAllowedMentions(EnumSet.of(Message.MentionType.USER)).setComponents(
                ActionRow.of(Button.success("room:open", "Otevřít").withEmoji(Emoji.fromUnicode("🔓")),
                        Button.secondary("room:lock", "Zamknout").withEmoji(Emoji.fromUnicode("🔒")),
                        Button.secondary("room:hide", "Skrýt").withEmoji(Emoji.fromUnicode("🙈"))),
                ActionRow.of(Button.primary("room:invite", "Pozvat").withEmoji(Emoji.fromUnicode("➕")),
                        Button.danger("room:kick", "Vyhodit").withEmoji(Emoji.fromUnicode("➖")),
                        Button.secondary("room:limit", "Limit").withEmoji(Emoji.fromUnicode("👥")),
                        Button.secondary("room:name", "Přejmenovat").withEmoji(Emoji.fromUnicode("✏")),
                        Button.secondary("room:owner", "Předat").withEmoji(Emoji.fromUnicode("👑"))))
                .queue(null, err -> {});
    }

    /** The room the click came from, if the member may run it. */
    private VoiceChannel mine(net.dv8tion.jda.api.interactions.callbacks.IReplyCallback e, long ch) {
        Room r = rooms.get(ch);
        VoiceChannel vc = bot.guild == null ? null : bot.guild.getVoiceChannelById(ch);
        if (r == null || vc == null) {
            e.reply("Tahle roomka už neexistuje.").setEphemeral(true).queue(null, err -> {});
            return null;
        }
        if (r.owner != e.getUser().getIdLong() && !bot.isStaff(e.getMember(), TEAM)) {
            e.reply("Tuhle roomku spravuje jen <@" + r.owner + ">. Vlastní si uděláš připojením do **" + CREATOR_NAME + "**.").setEphemeral(true).queue(null, err -> {});
            return null;
        }
        return vc;
    }

    void button(ButtonInteractionEvent e) {
        long ch = e.getChannel().getIdLong();
        VoiceChannel vc = mine(e, ch);
        if (vc == null) return;
        String what = e.getComponentId().substring("room:".length());
        switch (what) {
            case "open", "lock", "hide" -> {
                Mode mode = what.equals("open") ? Mode.OPEN : what.equals("lock") ? Mode.LOCKED : Mode.HIDDEN;
                Room r = rooms.get(ch);
                r.mode = mode;
                remember(ch, r);
                EnumSet<Permission> allow = switch (mode) {
                    case OPEN -> EnumSet.of(Permission.VIEW_CHANNEL, Permission.VOICE_CONNECT, Permission.VOICE_SPEAK);
                    case LOCKED -> EnumSet.of(Permission.VIEW_CHANNEL);
                    case HIDDEN -> NONE;
                };
                EnumSet<Permission> deny = switch (mode) {
                    case OPEN -> NONE;
                    case LOCKED -> EnumSet.of(Permission.VOICE_CONNECT);
                    case HIDDEN -> EnumSet.of(Permission.VIEW_CHANNEL, Permission.VOICE_CONNECT);
                };
                vc.getManager().putRolePermissionOverride(audience(), allow, deny).queue(ok -> e.reply(switch (mode) {
                    case OPEN -> "🔓 Roomka je otevřená, připojit se může každý.";
                    case LOCKED -> "🔒 Roomka je zamčená, připojí se jen pozvaní (➕ Pozvat).";
                    case HIDDEN -> "🙈 Roomka je skrytá, vidí ji jen pozvaní (➕ Pozvat).";
                }).setEphemeral(true).queue(null, err -> {}), err -> e.reply("Nepovedlo se: " + err.getMessage()).setEphemeral(true).queue(null, x -> {}));
            }
            case "invite", "kick", "owner" -> e.reply(switch (what) {
                        case "invite" -> "➕ Koho chceš pozvat? (až 10 lidí)";
                        case "kick" -> "➖ Koho chceš vyhodit? Ztratí přístup a odpojí se.";
                        default -> "👑 Komu chceš roomku předat?";
                    }).setEphemeral(true)
                    .setComponents(ActionRow.of(EntitySelectMenu.create("room:sel:" + what + ":" + ch, EntitySelectMenu.SelectTarget.USER)
                            .setRequiredRange(1, what.equals("owner") ? 1 : 10).setPlaceholder("Vyber uživatele").build()))
                    .queue(null, err -> {});
            case "limit" -> e.replyModal(Modal.create("room:m:limit:" + ch, "👥 Limit lidí").addComponents(
                    Label.of("Kolik lidí max? (0 = bez limitu)", TextInput.create("v", TextInputStyle.SHORT).setRequiredRange(1, 2)
                            .setValue(String.valueOf(vc.getUserLimit())).build())).build()).queue(null, err -> {});
            case "name" -> e.replyModal(Modal.create("room:m:name:" + ch, "✏ Název roomky").addComponents(
                    Label.of("Nový název", TextInput.create("v", TextInputStyle.SHORT).setRequiredRange(2, 28).build())).build()).queue(null, err -> {});
            default -> {
            }
        }
    }

    void select(EntitySelectInteractionEvent e) {
        String[] p = e.getComponentId().split(":");
        if (p.length < 4) return;
        long ch = parse(p[3]);
        VoiceChannel vc = mine(e, ch);
        if (vc == null) return;
        Room r = rooms.get(ch);
        List<Member> picked = e.getMentions().getMembers();
        List<String> done = new ArrayList<>();
        switch (p[2]) {
            case "invite" -> {
                for (Member m : picked) {
                    if (m.getUser().isBot()) continue;
                    vc.getManager().putMemberPermissionOverride(m.getIdLong(), GUEST, NONE).queue(null, err -> {});
                    done.add(m.getAsMention());
                }
                if (done.isEmpty()) {
                    e.reply("Nikoho jsem nepozval.").setEphemeral(true).queue(null, err -> {});
                    return;
                }
                e.reply("✅ Pozváno: " + String.join(", ", done)).setEphemeral(true).queue(null, err -> {});
                vc.sendMessage("👋 " + String.join(", ", done) + ", " + e.getUser().getAsMention() + " tě zve do roomky " + vc.getAsMention() + "!")
                        .setAllowedMentions(EnumSet.of(Message.MentionType.USER)).queue(null, err -> {});
            }
            case "kick" -> {
                for (Member m : picked) {
                    if (m.getUser().isBot() || m.getIdLong() == r.owner || bot.isStaff(m, TEAM)) continue;
                    vc.getManager().putMemberPermissionOverride(m.getIdLong(), NONE, EnumSet.of(Permission.VOICE_CONNECT)).queue(null, err -> {});
                    var state = m.getVoiceState();
                    if (state != null && state.getChannel() != null && state.getChannel().getIdLong() == ch) bot.guild.kickVoiceMember(m).queue(null, err -> {});
                    done.add(m.getAsMention());
                }
                e.reply(done.isEmpty() ? "Nikoho jsem nevyhodil (majitele ani tým vyhodit nejde)." : "➖ Vyhozeno: " + String.join(", ", done)).setEphemeral(true).queue(null, err -> {});
            }
            case "owner" -> {
                Member to = picked.isEmpty() ? null : picked.get(0);
                var state = to == null ? null : to.getVoiceState();
                if (to == null || to.getUser().isBot() || state == null || state.getChannel() == null || state.getChannel().getIdLong() != ch) {
                    e.reply("Roomku můžeš předat jen někomu, kdo v ní zrovna je.").setEphemeral(true).queue(null, err -> {});
                    return;
                }
                setOwner(vc, to, "👑 " + e.getUser().getAsMention() + " předal roomku " + to.getAsMention() + ".");
                e.reply("✅ Roomku teď spravuje " + to.getAsMention() + ".").setEphemeral(true).queue(null, err -> {});
            }
            default -> {
            }
        }
    }

    void modal(ModalInteractionEvent e) {
        String[] p = e.getModalId().split(":");
        if (p.length < 4) return;
        long ch = parse(p[3]);
        VoiceChannel vc = mine(e, ch);
        if (vc == null) return;
        String v = "";
        for (ModalMapping m : e.getValues()) if (m.getCustomId().equals("v")) v = m.getAsString().trim();
        if (p[2].equals("limit")) {
            int n;
            try {
                n = Integer.parseInt(v);
            } catch (NumberFormatException ex) {
                n = -1;
            }
            if (n < 0 || n > 99) {
                e.reply("Napiš číslo od 0 do 99.").setEphemeral(true).queue(null, err -> {});
                return;
            }
            int limit = n;
            vc.getManager().setUserLimit(limit).queue(ok -> e.reply(limit == 0 ? "👥 Limit zrušen." : "👥 Limit je **" + limit + "** lidí.").setEphemeral(true).queue(null, err -> {}),
                    err -> e.reply("Nepovedlo se: " + err.getMessage()).setEphemeral(true).queue(null, x -> {}));
        } else if (p[2].equals("name")) {
            String name = v.replaceAll("[\\p{Cntrl}@#`]", "").trim();
            if (name.length() < 2 || ChatFilter.check(name) != ChatFilter.Level.NONE) {
                e.reply("Tenhle název použít nejde.").setEphemeral(true).queue(null, err -> {});
                return;
            }
            // Discord lets a channel be renamed only twice in 10 minutes (more would just wait in the queue)
            long now = System.currentTimeMillis();
            List<Long> times = renames.computeIfAbsent(ch, k -> new ArrayList<>());
            synchronized (times) {
                times.removeIf(t -> now - t > 600_000);
                if (times.size() >= 2) {
                    e.reply("Discord dovolí přejmenovat roomku jen 2× za 10 minut, zkus to za chvíli.").setEphemeral(true).queue(null, err -> {});
                    return;
                }
                times.add(now);
            }
            String full = "🔊 " + cut(name, 28);
            vc.getManager().setName(full).queue(ok -> e.reply("✏ Roomka se teď jmenuje **" + MarkdownSanitizer.escape(full) + "**.").setEphemeral(true).queue(null, err -> {}),
                    err -> e.reply("Nepovedlo se: " + err.getMessage()).setEphemeral(true).queue(null, x -> {}));
        }
    }

    private static String cut(String s, int max) {
        return s.length() <= max ? s : s.substring(0, max);
    }
}
