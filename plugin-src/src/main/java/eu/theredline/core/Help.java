package eu.theredline.core;

import io.papermc.paper.dialog.Dialog;
import io.papermc.paper.registry.data.dialog.ActionButton;
import io.papermc.paper.registry.data.dialog.DialogBase;
import io.papermc.paper.registry.data.dialog.action.DialogAction;
import io.papermc.paper.registry.data.dialog.body.DialogBody;
import io.papermc.paper.registry.data.dialog.type.DialogType;
import net.kyori.adventure.text.event.ClickCallback;
import net.kyori.adventure.text.event.ClickEvent;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * /help opens a window (dialog) with a guide to the server in the RLGMNG style: the logo on the front page,
 * then one page per topic with its title in the pixel font, a red rule and short points.
 */
public final class Help implements Listener {
    /** Page id -> colour of its title. */
    private static final String[][] PAGES = {
            {"start", "<red>"}, {"games", "<yellow>"}, {"duels", "<red>"}, {"party", "<light_purple>"}, {"survival", "<green>"},
            {"skyblock", "<aqua>"}, {"worlds", "<gold>"}, {"progress", "<green>"}, {"crates", "<light_purple>"},
            {"vip", "<gold>"}, {"discord", "<#5865F2>"}, {"support", "<red>"}, {"commands", "<white>"}, {"rules", "<red>"}};
    private static final String RULE = "<dark_gray><st>                                                            </st>";
    private static final Set<String> COMMANDS = Set.of("/help", "/pomoc", "/?", "/napoveda", "/návod", "/navod");

    private static ClickCallback.Options once() {
        return ClickCallback.Options.builder().uses(ClickCallback.UNLIMITED_USES).build();
    }

    private static String color(String page) {
        for (String[] p : PAGES) if (p[0].equals(page)) return p[1];
        return "<white>";
    }

    public void open(Player p) {
        List<ActionButton> buttons = new ArrayList<>();
        for (String[] page : PAGES) {
            String id = page[0];
            buttons.add(ActionButton.builder(Text.mm(page[1] + "▸ <white>" + Lang.t(p, "help.btn." + id)))
                    .tooltip(Text.mm(Lang.t(p, "help.tip." + id)))
                    .width(150)
                    .action(DialogAction.customClick((view, audience) -> {
                        if (audience instanceof Player pl) page(pl, id);
                    }, once()))
                    .build());
        }
        buttons.add(ActionButton.builder(Text.mm("<#5865F2>▸ <white>Discord <dark_gray>↗"))
                .tooltip(Text.mm("<gray>discord.rlgmng.eu"))
                .width(150)
                .action(DialogAction.staticAction(ClickEvent.openUrl("https://discord.rlgmng.eu")))
                .build());
        Dialog d = Dialog.create(b -> b.empty()
                .base(DialogBase.builder(Text.mm(Text.BRAND + " <dark_gray>· <white>" + Lang.t(p, "help.title")))
                        .canCloseWithEscape(true)
                        .body(List.of(DialogBody.plainMessage(Text.mm("\n\n\n\n\n:logo:\n\n" + RULE + "\n" + Lang.t(p, "help.intro") + "\n" + RULE), 320)))
                        .build())
                .type(DialogType.multiAction(buttons).columns(2).build()));
        p.showDialog(d);
    }

    /** /pravidla (/rules): straight to the rules page. */
    public void rules(Player p) {
        page(p, "rules");
    }

    private void page(Player p, String page) {
        ActionButton back = ActionButton.builder(Text.mm("<red>« <white>" + Lang.t(p, "help.back")))
                .width(150)
                .action(DialogAction.customClick((view, audience) -> {
                    if (audience instanceof Player pl) open(pl);
                }, once()))
                .build();
        String body = color(page) + PackIcons.title(Lang.t(p, "help.head." + page)) + "\n" + RULE + "\n" + Lang.t(p, "help.page." + page) + "\n" + RULE;
        Dialog d = Dialog.create(b -> b.empty()
                .base(DialogBase.builder(Text.mm(Text.BRAND + " <dark_gray>· <white>" + Lang.t(p, "help.btn." + page)))
                        .canCloseWithEscape(true)
                        .body(List.of(DialogBody.plainMessage(Text.mm(body), 320)))
                        .build())
                .type(DialogType.notice(back)));
        p.showDialog(d);
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onCommand(PlayerCommandPreprocessEvent e) {
        String cmd = e.getMessage().split(" ", 2)[0].toLowerCase();
        if (!COMMANDS.contains(cmd)) return;
        e.setCancelled(true);
        open(e.getPlayer());
    }
}
