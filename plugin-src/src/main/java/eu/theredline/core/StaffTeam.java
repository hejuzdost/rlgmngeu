package eu.theredline.core;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.text.SimpleDateFormat;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** /admin -> Team, for admins: everyone in the team with their rank and what they did in the last 30 days, day by day in the detail. */
public final class StaffTeam {
    private enum Sort { RANK, PLAY, REPORTS }

    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("d.M.");
    private final RedlineCore plugin;
    private final Map<UUID, Sort> sorts = new HashMap<>();

    public StaffTeam(RedlineCore plugin) {
        this.plugin = plugin;
    }

    private static boolean can(Player p) {
        if (Rank.level(p) >= Rank.ADMINISTRATOR) return true;
        Lang.msg(p, "cmd.noperm");
        Sfx.play(p, Sfx.ERROR, 0.7f, 1f);
        return false;
    }

    private static String time(int minutes) {
        return minutes >= 60 ? minutes / 60 + "h " + minutes % 60 + "m" : minutes + "m";
    }

    /** Online (and whether on duty), or when they were here last: green up to 3 days, yellow up to a week, then red. */
    private String status(Player viewer, UUID u, PlayerData d) {
        Player on = Bukkit.getPlayer(u);
        if (on != null) return Lang.t(viewer, plugin.duty().isOnDuty(on) ? "admin.team.onduty" : "staff.profile.online");
        if (d.lastSeen == 0) return "<red>?";
        long days = (System.currentTimeMillis() - d.lastSeen) / 86_400_000L;
        return (days < 3 ? "<green>" : days < 7 ? "<yellow>" : "<red>") + new SimpleDateFormat("dd.MM.yyyy HH:mm").format(new Date(d.lastSeen));
    }

    // ---------------------------------------------------------------- everyone

    private record Member(UUID id, PlayerData data, Rank rank, int[] month) {}

    public void open(Player p) {
        if (!can(p)) return;
        List<Member> team = new ArrayList<>();
        plugin.dataStore().all().forEach((u, d) -> {
            // a name can have an older record under another UUID: only the one in use
            if (StaffActivity.isTeam(d) && u.equals(plugin.dataStore().find(d.name)))
                team.add(new Member(u, d, Rank.of(d.rank), plugin.staffActivity().sum(d.name, StaffActivity.DAYS)));
        });
        Sort sort = sorts.getOrDefault(p.getUniqueId(), Sort.RANK);
        Comparator<Member> byRank = Comparator.comparingInt((Member m) -> m.rank().ordinal()).thenComparing(m -> m.data().name, String.CASE_INSENSITIVE_ORDER);
        team.sort(switch (sort) {
            case RANK -> byRank;
            case PLAY -> Comparator.comparingInt((Member m) -> -m.month()[StaffActivity.PLAY]).thenComparing(byRank);
            case REPORTS -> Comparator.comparingInt((Member m) -> -m.month()[StaffActivity.REPORTS]).thenComparing(byRank);
        });
        Menu m = Menu.themed(PackArt.Theme.ADMIN, 6, Lang.t(p, "admin.team.title", team.size()));
        for (int i = 0; i < Math.min(45, team.size()); i++) {
            Member t = team.get(i);
            m.set(i, head(p, t.id(), t.data(), "admin.team.click"), e -> detail(p, t.id()));
        }
        if (team.isEmpty()) m.set(22, Items.make(Material.GRAY_DYE, Lang.t(p, "admin.team.empty")));
        m.set(49, Items.make(Material.ARROW, Lang.t(p, "word.back")), e -> plugin.admin().open(p));
        m.set(51, Items.make(Material.HOPPER, Lang.t(p, "admin.team.sort"), Lang.lines(p, "admin.team.sort.lore", Lang.t(p, "admin.team.sort." + sort.name().toLowerCase()))), e -> {
            sorts.put(p.getUniqueId(), Sort.values()[(sort.ordinal() + 1) % Sort.values().length]);
            open(p);
        });
        m.fill(Material.GRAY_STAINED_GLASS_PANE);
        p.openInventory(m.getInventory());
    }

    /** The head with the last 30 days; {@code hint}: the line at the bottom (null = none). */
    private ItemStack head(Player p, UUID u, PlayerData d, String hint) {
        int[] v = plugin.staffActivity().sum(d.name, StaffActivity.DAYS);
        Rank r = Rank.of(d.rank);
        List<String> lore = new ArrayList<>(Lang.lines(p, "admin.team.lore", r.display(p), status(p, u, d), time(v[StaffActivity.PLAY]), time(v[StaffActivity.AFK]),
                plugin.staffActivity().activeDays(d.name), StaffActivity.DAYS, time(v[StaffActivity.DUTY]),
                v[StaffActivity.REPORTS], v[StaffActivity.TICKETS], v[StaffActivity.PUNISH]));
        if (hint != null) {
            lore.add("");
            lore.addAll(Lang.lines(p, hint));
        }
        return plugin.staffTools().head(u, "<" + r.color + ">" + d.name, lore);
    }

    // ---------------------------------------------------------------- one of them

    private void detail(Player p, UUID u) {
        if (!can(p)) return;
        PlayerData d = plugin.dataStore().peek(u);
        if (d == null) {
            open(p);
            return;
        }
        StaffActivity a = plugin.staffActivity();
        int[] today = a.sum(d.name, 1), week = a.sum(d.name, 7), month = a.sum(d.name, StaffActivity.DAYS);
        Menu m = Menu.themed(PackArt.Theme.ADMIN, 6, Lang.t(p, "admin.team.detail.title", d.name));
        m.set(4, head(p, u, d, null));
        List<String> played = new ArrayList<>(periods(p, true, StaffActivity.PLAY, today, week, month));
        played.addAll(Lang.lines(p, "admin.team.play.total", time(d.playMinutes)));
        m.set(10, Items.make(Material.CLOCK, Lang.t(p, "admin.team.play"), played));
        List<String> reports = new ArrayList<>(periods(p, false, StaffActivity.REPORTS, today, week, month));
        reports.addAll(Lang.lines(p, "admin.team.reports.click"));
        m.set(11, Items.make(Material.WRITABLE_BOOK, Lang.t(p, "admin.team.reports"), reports), e -> reports(p, u, d.name));
        m.set(12, Items.make(Material.PAPER, Lang.t(p, "admin.team.tickets"), periods(p, false, StaffActivity.TICKETS, today, week, month)));
        m.set(13, Items.make(Material.IRON_BARS, Lang.t(p, "admin.team.punish"), periods(p, false, StaffActivity.PUNISH, today, week, month)));
        m.set(14, Items.make(Material.ENDER_EYE, Lang.t(p, "admin.team.duty"), periods(p, true, StaffActivity.DUTY, today, week, month)));
        m.set(15, Items.make(Material.NAME_TAG, Lang.t(p, "admin.rank"), Lang.lines(p, "admin.rank.lore", Rank.of(d.rank).display(p))),
                e -> plugin.staffTools().ranks(p, u, () -> detail(p, u)));
        m.set(16, Items.make(Material.BOOK, Lang.t(p, "staff.profile.name"), Lang.lines(p, "staff.profile.name.lore")),
                e -> plugin.staffTools().profile(p, u, () -> detail(p, u)));
        // the 30 days, today first
        LocalDate now = LocalDate.now();
        for (int i = 0; i < StaffActivity.DAYS; i++) {
            LocalDate day = now.minusDays(i);
            int[] v = a.day(d.name, day);
            int active = v[StaffActivity.PLAY] - v[StaffActivity.AFK];
            ItemStack it = Items.make(active >= 60 ? Material.LIME_DYE : active >= 10 ? Material.YELLOW_DYE : Material.GRAY_DYE,
                    "<white><bold>" + (i == 0 ? Lang.t(p, "admin.team.today") : day.format(DAY)),
                    Lang.lines(p, "admin.team.day", time(v[StaffActivity.PLAY]), time(v[StaffActivity.AFK]), time(v[StaffActivity.DUTY]),
                            v[StaffActivity.REPORTS], v[StaffActivity.TICKETS], v[StaffActivity.PUNISH]));
            it.setAmount(Math.max(1, Math.min(24, active / 60)));
            m.set(18 + i, it);
        }
        m.set(49, Items.make(Material.ARROW, Lang.t(p, "word.back")), e -> open(p));
        m.fill(Material.GRAY_STAINED_GLASS_PANE);
        p.openInventory(m.getInventory());
    }

    private static List<String> periods(Player p, boolean time, int what, int[] today, int[] week, int[] month) {
        return Lang.lines(p, "admin.team.periods", time ? time(today[what]) : today[what], time ? time(week[what]) : week[what],
                time ? time(month[what]) : month[what]);
    }

    /** The reports they closed, newest first; a click prints what was recorded with it. */
    private void reports(Player p, UUID u, String name) {
        if (!can(p)) return;
        List<Reports.Report> list = plugin.reports().closed().stream().filter(r -> name.equalsIgnoreCase(r.handledBy))
                .sorted(Comparator.comparingLong((Reports.Report r) -> -r.closedAt())).limit(45).toList();
        Menu m = Menu.themed(PackArt.Theme.ADMIN, 6, Lang.t(p, "admin.team.reports.title", name));
        SimpleDateFormat fmt = new SimpleDateFormat("dd.MM. HH:mm");
        for (int i = 0; i < list.size(); i++) {
            Reports.Report r = list.get(i);
            m.set(i, Items.make("report.rejected".equals(r.result) ? Material.GRAY_DYE : Material.LIME_DYE, "<red>#" + r.id + " <white>" + r.targetName,
                    Lang.lines(p, "admin.team.report", r.reporterName, Punishments.reasonText(Lang.of(p), r.reason), fmt.format(new Date(r.time)),
                            fmt.format(new Date(r.closedAt())), r.result == null ? "?" : Lang.t(p, r.result))), e -> {
                p.closeInventory();
                plugin.reports().printLogs(p, r);
            });
        }
        if (list.isEmpty()) m.set(22, Items.make(Material.GRAY_DYE, Lang.t(p, "admin.team.reports.none")));
        m.set(49, Items.make(Material.ARROW, Lang.t(p, "word.back")), e -> detail(p, u));
        m.fill(Material.GRAY_STAINED_GLASS_PANE);
        p.openInventory(m.getInventory());
    }
}
