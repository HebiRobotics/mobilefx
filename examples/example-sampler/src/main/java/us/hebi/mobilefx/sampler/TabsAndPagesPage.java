package us.hebi.mobilefx.sampler;

import us.hebi.mobilefx.controls.Avatar;
import us.hebi.mobilefx.controls.FloatingActionButton;
import us.hebi.mobilefx.controls.Icons;
import us.hebi.mobilefx.controls.ListItem;
import us.hebi.mobilefx.controls.ListSection;
import us.hebi.mobilefx.controls.Page;
import us.hebi.mobilefx.controls.Shell;
import us.hebi.mobilefx.controls.Tag;
import us.hebi.mobilefx.controls.TopAppBar;
import us.hebi.mobilefx.sampler.SamplerPages.SamplePage;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import static us.hebi.mobilefx.sampler.SamplerPages.GROUPS;
import static us.hebi.mobilefx.sampler.SamplerPages.LOGS;
import static us.hebi.mobilefx.sampler.SamplerPages.MODULE;
import static us.hebi.mobilefx.sampler.SamplerPages.ROBOT_MODULES;
import static us.hebi.mobilefx.sampler.SamplerPages.ROSTER;
import static us.hebi.mobilefx.sampler.SamplerPages.logsPage;
import static us.hebi.mobilefx.sampler.SamplerPages.undoSnackbar;

/**
 * A robot app's tabs: its robots, their modules under pinned headers and the logs under a large title
 *
 * @author Florian Enner
 * @since 19 Nov 2026
 */
final class TabsAndPagesPage {

    // A robot app's tabs: its robots, each of which pushes a page of its modules, the modules under their robots' pinned
    // headers as UITableView's plain style and Compose's stickyHeader, and the logs under a large title, with a count of
    // new ones on their tab
    static Shell create() {
        var shell = new Shell();
        var robots = new SamplePage("Robots", 0);
        for (String[] robot : ROSTER) {
            var row = ListItem.disclosure(robot[0], robot[1], () -> shell.push(robotPage(robot[0])));
            row.setLeading(new Avatar(robot[0]));
            robots.content.getChildren().add(row);
        }
        robots.setFab(new FloatingActionButton(Icons.ADD, () -> undoSnackbar("Robot added").show(shell)));
        var modules = new SamplePage("Modules", 0);
        for (String[] robot : ROBOT_MODULES) {
            var header = new ListSection(robot[0]);
            header.setSticky(true);
            modules.content.getChildren().add(header);
            modules.content.getChildren().addAll(moduleRows(robot));
        }
        var logs = logsPage();
        logs.getTopAppBar().setTitleSize(TopAppBar.TitleSize.LARGE);
        shell.addTab("Robots", GROUPS, robots);
        shell.addTab("Modules", MODULE, modules);
        shell.addTab("Logs", LOGS, logs).setBadge("3");
        return shell;
    }

    // a robot's modules, pushed from its row
    private static Page robotPage(String name) {
        var page = new SamplePage(name, 0);
        Arrays.stream(ROBOT_MODULES).filter(robot -> robot[0].equals(name)).findFirst()
                .ifPresent(robot -> page.content.getChildren().addAll(moduleRows(robot)));
        return page;
    }

    private static List<ListItem> moduleRows(String[] robot) {
        var rows = new ArrayList<ListItem>();
        for (int i = 1; i < robot.length; i++) {
            var row = new ListItem(robot[i], robot[0].equals("Mobile base") ? "Not responding" : "Connected");
            row.setTrailing(robot[0].equals("Mobile base") ? new Tag(Tag.Kind.ERROR, "ERR") : new Tag(Tag.Kind.OK, "OK"));
            rows.add(row);
        }
        return rows;
    }

    private TabsAndPagesPage() {
    }

}
