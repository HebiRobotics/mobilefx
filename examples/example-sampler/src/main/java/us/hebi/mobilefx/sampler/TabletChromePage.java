package us.hebi.mobilefx.sampler;

import javafx.scene.layout.VBox;
import us.hebi.mobilefx.controls.Icon;
import us.hebi.mobilefx.controls.Icons;
import us.hebi.mobilefx.controls.ListItem;
import us.hebi.mobilefx.controls.NavigationDrawer;
import us.hebi.mobilefx.controls.Page;
import us.hebi.mobilefx.controls.Shell;

import java.util.HashMap;

/**
 * A robot app's destinations in a drawer on a tablet in landscape, which the shell tiles beside the pages in place of
 * the tabs: Material's permanent drawer and the iPad's tab sidebar. Without the drawer the tabs themselves go beside
 * the pages, open as UITabBarController's .tabSidebar: the iPad's tab sidebar and Material's expanded rail.
 *
 * @author Florian Enner
 * @since 18 Nov 2026
 */
final class TabletChromePage {

    // iPad Pro 11-inch in landscape in points, wide enough for the iPad's sidebar
    static final double WIDTH = 1210;

    static Shell create() {
        return create(true);
    }

    static Shell createTabs() {
        var shell = create(false);
        shell.setSidebarExpanded(true);
        return SamplerPages.closePinned(shell);
    }

    private static Shell create(boolean withDrawer) {
        var shell = new Shell();
        var drawer = withDrawer ? new NavigationDrawer("Robot lab") : null;
        var items = new HashMap<Shell.Tab, NavigationDrawer.Item>();
        Page[] pages = {
                page("Robots", new String[][]{{"Arm", "6 modules, connected"}, {"Gripper", "1 module, connected"},
                        {"Mobile base", "4 modules, not responding"}}),
                page("Logs", new String[][]{{"Arm, pick and place", "Today 14:02, 3 min"}, {"Mobile base, hallway", "Today 11:40, 12 min"},
                        {"Arm, calibration", "Yesterday 16:15, 1 min"}}),
                page("Alerts", new String[][]{{"Gripper", "Over temperature"}, {"Mobile base", "Battery low"}}),
                page("Settings", new String[][]{{"Network", "Wi-Fi, 10.0.0.0/24"}, {"Units", "Degrees, newton meters"}})};
        Icon[] icons = {Icons.HOME, Icons.FOLDER, Icons.BELL, Icons.SETTINGS};
        for (int i = 0; i < pages.length; i++) {
            String title = pages[i].getTopAppBar().getTitle();
            var tab = shell.addTab(title, icons[i], pages[i]);
            if (drawer != null) {
                var item = drawer.addItem(title, icons[i], () -> shell.select(tab));
                item.badgeProperty().bind(tab.badgeProperty());
                items.put(tab, item);
            }
            if (icons[i] == Icons.BELL) {
                tab.setBadge("2");
            }
        }
        if (drawer != null) {
            drawer.select(items.get(shell.getSelectedTab()));
            shell.selectedTabProperty().addListener((obs, old, tab) -> drawer.select(items.get(tab)));
            shell.setDrawer(drawer);
        }
        return shell;
    }

    private static Page page(String title, String[][] rows) {
        var list = new VBox();
        for (String[] row : rows) {
            var item = new ListItem(row[0], row[1]);
            item.setAccessory(ListItem.Accessory.DISCLOSURE);
            list.getChildren().add(item);
        }
        return new Page(title, Page.scrollPane(list));
    }

}
