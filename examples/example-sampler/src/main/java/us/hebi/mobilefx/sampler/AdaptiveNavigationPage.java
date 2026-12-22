package us.hebi.mobilefx.sampler;

import javafx.beans.binding.Bindings;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.scene.Scene;
import javafx.scene.layout.VBox;
import us.hebi.mobilefx.controls.Icon;
import us.hebi.mobilefx.controls.Icons;
import us.hebi.mobilefx.controls.ListGroup;
import us.hebi.mobilefx.controls.ListItem;
import us.hebi.mobilefx.controls.ListSection;
import us.hebi.mobilefx.controls.NavigationDrawer;
import us.hebi.mobilefx.controls.Page;
import us.hebi.mobilefx.controls.SegmentedControl;
import us.hebi.mobilefx.controls.Shell;
import us.hebi.mobilefx.controls.TopAppBar;
import us.hebi.mobilefx.sampler.SamplerPages.SamplePage;

import java.util.HashMap;

import static us.hebi.mobilefx.sampler.SamplerPages.PHONE_WIDTH;
import static us.hebi.mobilefx.sampler.SamplerPages.TABLET_WIDTH;

/**
 * A shell's tabs at different widths, switched live on its first tab. It shows the tab bar on a phone, the iPad's tab
 * bar at the top and its tab sidebar, Material's rail, and a navigation drawer, modal or beside the pages. The other
 * tabs have pushed pages under sticky headers and a large title.
 *
 * @author Florian Enner
 * @since 19 Nov 2026
 */
final class AdaptiveNavigationPage {

    // iPad Pro 11-inch in landscape in points, wide enough for the iPad's sidebar
    static final double WIDTH = 1210;
    // [px] the widest phones in portrait. Below Material's compact limit of 600
    private static final double LARGEST_PHONE = 480;

    // The tabs open as UITabBarController's .tabSidebar and Compose's expanded rail. The drawer comes and goes with the
    // first tab's options.
    static Shell create() {
        var shell = new Shell();
        var groups = new VBox();
        var options = new Page("Options", Page.groupedScrollPane(groups));
        var pushed = new SamplePage("Pushed pages", 0);
        for (int i = 1; i <= 6; i++) {
            String title = "Page " + i;
            pushed.content.getChildren().add(ListItem.disclosure(title, "Two sections under sticky headers",
                    () -> shell.push(stickyHeadersPage(title))));
        }
        var largeTitle = new SamplePage("Large title", 0);
        for (int i = 1; i <= 24; i++) {
            largeTitle.content.getChildren().add(new ListItem("Row " + i));
        }
        largeTitle.getTopAppBar().setTitleSize(TopAppBar.TitleSize.LARGE);
        var settings = new SamplePage("Settings", 0);
        for (String[] setting : new String[][]{{"Network", "Wi-Fi"}, {"Notifications", "On"},
                {"Appearance", "System"}, {"About", "Version 1.4.0"}}) {
            var row = new ListItem(setting[0], setting[1]);
            row.setAccessory(ListItem.Accessory.DISCLOSURE);
            settings.content.getChildren().add(row);
        }
        var drawer = new NavigationDrawer("Navigation");
        var items = new HashMap<Shell.Tab, NavigationDrawer.Item>();
        Page[] pages = {options, pushed, largeTitle, settings};
        Icon[] icons = {Icons.HOME, Icons.FOLDER, Icons.FILE, Icons.SETTINGS};
        var badge = new SimpleBooleanProperty(true);
        for (int i = 0; i < pages.length; i++) {
            String title = pages[i].getTopAppBar().getTitle();
            var tab = shell.addTab(title, icons[i], pages[i]);
            var item = drawer.addItem(title, icons[i], () -> shell.select(tab));
            // the tab's badge on the bar or the rail and in the drawer
            item.badgeProperty().bind(tab.badgeProperty());
            items.put(tab, item);
            if (pages[i] == largeTitle) {
                tab.badgeProperty().bind(Bindings.when(badge).then("3").otherwise((String) null));
            }
        }
        drawer.select(items.get(shell.getSelectedTab()));
        // also after a tap on a tab
        shell.selectedTabProperty().addListener((obs, old, tab) -> drawer.select(items.get(tab)));
        shell.setSidebarExpanded(true);

        // the shell as wide as a phone or a tablet, centered in the screen, or as wide as the screen
        var width = new SegmentedControl("Phone", "Tablet", "Desktop");
        width.setSelectedIndex(2);
        shell.maxWidthProperty().bind(Bindings.createDoubleBinding(() -> switch (width.getSelectedIndex()) {
            case 0 -> PHONE_WIDTH;
            case 1 -> TABLET_WIDTH;
            default -> Double.MAX_VALUE;
        }, width.selectedIndexProperty()));
        var drawerMode = new SegmentedControl("Off", "Modal", "Beside");
        drawerMode.setSelectedIndex(0);
        shell.tileDrawerProperty().bind(drawerMode.selectedIndexProperty().isEqualTo(2));
        drawerMode.selectedIndexProperty().addListener((obs, old, index) -> shell.setDrawer(index.intValue() == 0 ? null : drawer));
        var widthRow = ListItem.control("Width", width);
        var layout = new ListGroup("Layout", ListItem.control("Drawer", drawerMode));
        // every width looks the same in a window as narrow as a phone
        groups.sceneProperty().flatMap(Scene::widthProperty).map(window -> window.doubleValue() > LARGEST_PHONE)
                .orElse(false).addListener((obs, old, wider) -> {
                    if (wider) {
                        layout.getRows().addFirst(widthRow);
                    } else {
                        layout.getRows().remove(widthRow);
                    }
                });
        groups.getChildren().addAll(
                layout,
                new ListGroup("Sidebar", ListItem.toggle("Expanded", shell.sidebarExpandedProperty()),
                        ListItem.toggle("Expandable", shell.sidebarExpandableProperty())),
                new ListGroup("Tab bar", ListItem.toggle("Always show labels", shell.alwaysShowTabLabelsProperty()),
                        ListItem.toggle("Minimize on scroll", shell.tabBarMinimizesOnScrollProperty()),
                        ListItem.toggle("Badge on a tab", badge)));
        return SamplerPages.closePinned(shell);
    }

    // two sections under headers that pin to the top, as UITableView's plain style does. Compose's stickyHeader does
    // the same
    private static Page stickyHeadersPage(String title) {
        var page = new SamplePage(title, 0);
        for (String section : new String[]{"First section", "Second section"}) {
            var header = new ListSection(section);
            header.setSticky(true);
            page.content.getChildren().add(header);
            for (int i = 1; i <= 8; i++) {
                page.content.getChildren().add(new ListItem("Row " + i));
            }
        }
        return page;
    }

    private AdaptiveNavigationPage() {
    }

}
