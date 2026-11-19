package us.hebi.mobilefx.sampler;

import javafx.beans.property.SimpleBooleanProperty;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.layout.VBox;
import us.hebi.mobilefx.controls.FloatingActionButton;
import us.hebi.mobilefx.controls.Icon;
import us.hebi.mobilefx.controls.Icons;
import us.hebi.mobilefx.controls.ListGroup;
import us.hebi.mobilefx.controls.ListItem;
import us.hebi.mobilefx.controls.ListSection;
import us.hebi.mobilefx.controls.NavigationDrawer;
import us.hebi.mobilefx.controls.Page;
import us.hebi.mobilefx.controls.Shell;
import us.hebi.mobilefx.controls.SideSheet;
import us.hebi.mobilefx.controls.Styles;
import us.hebi.mobilefx.controls.Tag;
import us.hebi.mobilefx.controls.TopAppBar;
import us.hebi.mobilefx.sampler.SamplerPages.SamplePage;

import java.util.HashMap;

import static us.hebi.mobilefx.sampler.SamplerPages.GROUPS;
import static us.hebi.mobilefx.sampler.SamplerPages.LOGS;
import static us.hebi.mobilefx.sampler.SamplerPages.MODULE;
import static us.hebi.mobilefx.sampler.SamplerPages.RECORDINGS;
import static us.hebi.mobilefx.sampler.SamplerPages.ROBOT_MODULES;
import static us.hebi.mobilefx.sampler.SamplerPages.ROSTER;
import static us.hebi.mobilefx.sampler.SamplerPages.logsPage;
import static us.hebi.mobilefx.sampler.SamplerPages.undoSnackbar;

/**
 * A robot app's destinations as tabs by width: the tab bar on a phone, the iPad's tab sidebar and Material's expanded
 * rail on a tablet, filters in a side sheet, a group's page under pinned headers, the logs under a large title, and from
 * the intro a navigation drawer, modal or beside the pages
 *
 * @author Florian Enner
 * @since 19 Nov 2026
 */
final class AdaptiveNavigationPage {

    // iPad Pro 11-inch in landscape in points, wide enough for the iPad's sidebar
    static final double WIDTH = 1210;

    // The tabs open as UITabBarController's .tabSidebar and Compose's expanded rail, the drawer comes and goes with the
    // intro's switches while the demo shows
    static Shell create() {
        var shell = new Shell();
        var modules = new SamplePage("Modules", 0);
        for (String[] module : new String[][]{{"Arm base", "T8-16, firmware 2.4.1", "34 °C"}, {"Shoulder", "T8-16, firmware 2.4.1", "38 °C"},
                {"Elbow", "T8-9, firmware 2.4.1", "36 °C"}, {"Wrist 1", "T5-1, firmware 2.4.1", "31 °C"},
                {"Wrist 2", "T5-1, firmware 2.4.1", "30 °C"}, {"Gripper", "T5-1, firmware 2.4.1", "Not responding"}}) {
            var row = new ListItem(module[0], module[1]);
            row.setValue(module[2]);
            modules.content.getChildren().add(row);
        }
        var filters = new Button("Filters");
        filters.getStyleClass().add(Styles.FLAT);
        filters.setOnAction(event -> filtersSheet().show(shell));
        modules.getTopAppBar().getActions().setAll(filters);
        modules.setFab(new FloatingActionButton(Icons.ADD, () -> undoSnackbar("Module added").show(shell)));
        var groups = new SamplePage("Groups", 0);
        for (int i = 0; i < ROSTER.length; i++) {
            String[] group = ROBOT_MODULES[i];
            String status = ROSTER[i][2];
            groups.content.getChildren().add(ListItem.disclosure(group[0], (group.length - 1) + " modules",
                    () -> shell.push(groupPage(group, status))));
        }
        var settings = new SamplePage("Settings", 0);
        for (String[] setting : new String[][]{{"Network", "Wi-Fi, 10.0.0.0/24"}, {"Units", "Degrees, newton meters"},
                {"Feedback", "100 Hz"}, {"About", "Version 1.4.0"}}) {
            var row = new ListItem(setting[0], setting[1]);
            row.setAccessory(ListItem.Accessory.DISCLOSURE);
            settings.content.getChildren().add(row);
        }
        var drawer = new NavigationDrawer("Robot lab");
        var items = new HashMap<Shell.Tab, NavigationDrawer.Item>();
        var logs = logsPage();
        logs.getTopAppBar().setTitleSize(TopAppBar.TitleSize.LARGE);
        Page[] pages = {modules, groups, logs, settings};
        Icon[] icons = {MODULE, GROUPS, LOGS, Icons.SETTINGS};
        for (int i = 0; i < pages.length; i++) {
            String title = pages[i].getTopAppBar().getTitle();
            var tab = shell.addTab(title, icons[i], pages[i]);
            var item = drawer.addItem(title, icons[i], () -> shell.select(tab));
            // the tab's badge on the bar or the rail and in the drawer
            item.badgeProperty().bind(tab.badgeProperty());
            items.put(tab, item);
            if (icons[i] == LOGS) {
                tab.setBadge("3");
            }
        }
        drawer.select(items.get(shell.getSelectedTab()));
        // also after a tap on a tab
        shell.selectedTabProperty().addListener((obs, old, tab) -> drawer.select(items.get(tab)));
        shell.setSidebarExpanded(true);
        var withDrawer = new SimpleBooleanProperty();
        withDrawer.addListener((obs, old, on) -> shell.setDrawer(on ? drawer : null));
        // modal until the intro tiles it
        shell.setTileDrawer(false);
        return SamplerPages.settings(SamplerPages.closePinned(shell), () -> {
            var beside = ListItem.toggle("Beside the pages", shell.tileDrawerProperty());
            beside.disableProperty().bind(withDrawer.not());
            return new ListGroup(null, ListItem.toggle("Drawer", withDrawer), beside);
        });
    }

    // a group's modules and its logs under headers that pin to the top, as UITableView's plain style and Compose's
    // stickyHeader
    private static Page groupPage(String[] group, String status) {
        var page = new SamplePage(group[0], 0);
        var modules = new ListSection("Modules");
        modules.setSticky(true);
        page.content.getChildren().add(modules);
        boolean connected = status.equals("Connected");
        for (int i = 1; i < group.length; i++) {
            var row = new ListItem(group[i], status);
            row.setTrailing(connected ? new Tag(Tag.Kind.OK, "OK") : new Tag(Tag.Kind.ERROR, "ERR"));
            page.content.getChildren().add(row);
        }
        var logs = new ListSection("Logs");
        logs.setSticky(true);
        page.content.getChildren().add(logs);
        for (String[] log : RECORDINGS) {
            if (log[0].startsWith(group[0] + ",")) {
                var row = new ListItem(log[0], log[1]);
                row.setAccessory(ListItem.Accessory.DISCLOSURE);
                page.content.getChildren().add(row);
            }
        }
        return page;
    }

    private static SideSheet filtersSheet() {
        var apply = new Button("Apply");
        var sheet = new SideSheet("Filters", new VBox(8, new CheckBox("Only connected"), new CheckBox("Only with problems"), apply));
        apply.setOnAction(event -> sheet.hide());
        return sheet;
    }

    private AdaptiveNavigationPage() {
    }

}
