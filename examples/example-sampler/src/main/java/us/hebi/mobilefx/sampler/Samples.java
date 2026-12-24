package us.hebi.mobilefx.sampler;

import javafx.beans.property.BooleanProperty;
import javafx.geometry.Insets;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import us.hebi.mobilefx.controls.BottomSheet;
import us.hebi.mobilefx.controls.IconButton;
import us.hebi.mobilefx.controls.Icons;
import us.hebi.mobilefx.controls.ListGroup;
import us.hebi.mobilefx.controls.ListItem;
import us.hebi.mobilefx.controls.MobileRoot;
import us.hebi.mobilefx.controls.Page;
import us.hebi.mobilefx.controls.PullToRefresh;
import us.hebi.mobilefx.controls.Shell;
import us.hebi.mobilefx.controls.Styles;
import us.hebi.mobilefx.host.MobileFx;
import us.hebi.mobilefx.sampler.apps.alerts.AlertsPage;
import us.hebi.mobilefx.sampler.apps.camera.CameraPage;
import us.hebi.mobilefx.sampler.apps.charts.ChartsPage;
import us.hebi.mobilefx.sampler.apps.charts.LatencyPage;
import us.hebi.mobilefx.sampler.apps.gallery.GalleryPage;
import us.hebi.mobilefx.sampler.apps.lottie.LottiePage;
import us.hebi.mobilefx.sampler.apps.maps.MapsPage;
import us.hebi.mobilefx.sampler.apps.onboarding.OnboardingPage;
import us.hebi.mobilefx.sampler.apps.services.ServicesPage;
import us.hebi.mobilefx.sampler.apps.shop.ShopPage;
import us.hebi.mobilefx.sampler.apps.signin.EmailPage;
import us.hebi.mobilefx.sampler.apps.states.LoadingStatesPage;
import us.hebi.mobilefx.sampler.apps.teleop.TeleopPage;
import us.hebi.mobilefx.sampler.apps.viewer3d.ViewerPage;
import us.hebi.mobilefx.sampler.apps.web.BrowsePage;
import us.hebi.mobilefx.sampler.apps.web.HybridPage;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Supplier;

import static us.hebi.mobilefx.sampler.DemoButtons.INFO;
import static us.hebi.mobilefx.sampler.DemoButtons.SHOW_INFO;
import static us.hebi.mobilefx.sampler.DemoButtons.addButtons;

/**
 * The pages of the sampler. A page is a column of controls at phone width, a pattern's page with bars of its own, or
 * the intro of a demo, which opens full screen in a shell of its own. The snapshot test renders the same pages.
 *
 * @author Florian Enner
 * @since 11 Oct 2026
 */
public class Samples {

    public static final class SamplerPage {

        SamplerPage(String group, String name, String description, Supplier<Region> content) {
            this(group, name, description, content, PHONE_WIDTH);
        }

        SamplerPage(String group, String name, String description, Supplier<Region> content, double width) {
            this(group, name, description, content, width, null, null);
        }

        // see Samples.createDemoEntry and Samples.createPatternEntry
        private SamplerPage(String group, String name, String description, Supplier<Region> content, double width,
                Supplier<Shell> demo, Supplier<Page> pattern) {
            this.group = group;
            this.name = name;
            this.description = description;
            this.content = demo != null ? () -> createInfo(null) : content;
            this.width = width;
            this.demo = demo;
            this.pattern = pattern;
        }

        /**
         * The section that the catalog shows the page in
         */
        public String getGroup() {
            return group;
        }

        public String getName() {
            return name;
        }

        /**
         * One line on what the page shows, below its name in the catalog
         */
        public String getDescription() {
            return description;
        }

        /**
         * [px] a phone's width, or a tablet's for the demos made for one. The snapshots show the page at that width.
         */
        public double getWidth() {
            return width;
        }

        /**
         * A new node tree every time, so the sampler and the snapshots never share one. A demo's is its intro, which
         * its info button shows in a sheet. A pattern's is the content of a new page of it.
         */
        public Region createContent() {
            return content.get();
        }

        public boolean isDemo() {
            return demo != null;
        }

        public boolean isPattern() {
            return pattern != null;
        }

        // sets the style classes of the JavaFX surfaces above the native views of a demo or pattern. The info button
        // then has a switch that shows the layers.
        SamplerPage setLayers(String... surfaces) {
            this.surfaces = List.of(surfaces);
            return this;
        }

        /**
         * A new page of the pattern as the Showcase shows it, beside its list or pushed. It has the look's menu and an
         * info button for its intro after its actions.
         */
        public Page createPattern() {
            var page = pattern.get();
            var layers = surfaces == null ? null : new LayerOutlines(page, surfaces).showingProperty();
            var about = new IconButton(Icons.INFO, button -> showInfo(button, layers));
            about.getStyleClass().add(INFO);
            page.getTopAppBar().getActions().addAll(AppearanceButton.create(), about);
            page.setTabBarVisible(false);
            return page;
        }

        /**
         * Shows a new shell of the demo full screen over the root of the node, with a close and an info button on the
         * first page of each tab, and returns it
         */
        public Shell openDemo(Node from) {
            var root = MobileRoot.of(from);
            var shell = demo.get();
            var layers = surfaces == null ? null : new LayerOutlines(shell, surfaces).showingProperty();
            // from the tapped button, in the scheme around it as the look menu's sheet
            Consumer<Node> info = button -> {
                // one overlay at a time: the drawer that the demo opened with closes for the intro
                shell.hideDrawer();
                showInfo(button, layers);
            };
            // for a demo whose bar is hidden, see DemoButtons.showInfo
            shell.getProperties().put(SHOW_INFO, info);
            addButtons(shell, () -> root.hideFullScreen(shell), info);
            root.showFullScreen(shell);
            if (shell.getProperties().remove(OPENED) instanceof Runnable opened) {
                // at the root's width, which decides between a popover's bubble and its sheet
                root.layout();
                opened.run();
            }
            return shell;
        }

        private void showInfo(Node from, BooleanProperty layers) {
            var sheet = new BottomSheet(name);
            sheet.addScrollArea(createInfo(layers));
            // extends the grouped background behind the title, like a sheet with inset-grouped sections on iOS
            sheet.getStyleClass().add(Styles.GROUPED);
            sheet.show(from);
        }

        // the description, a switch for the layers of an open demo or pattern (if it has any), and a switch for the
        // frame counter
        private Region createInfo(BooleanProperty layers) {
            var about = new Label(description);
            about.setWrapText(true);
            about.setPadding(new Insets(16));
            var toggles = new ListGroup(null);
            if (layers != null) {
                toggles.getRows().add(ListItem.toggle("Show layers", layers));
            }
            toggles.getRows().add(ListItem.toggle("Frame counter", MobileFx.frameCounterVisibleProperty()));
            var intro = new VBox(about, toggles);
            intro.getStyleClass().add(Styles.GROUPED);
            return intro;
        }

        @Override
        public String toString() {
            return name;
        }

        private final String group;
        private final String name;
        private final String description;
        private final Supplier<Region> content;
        private final double width;
        // null for a demo or pattern without native views
        private List<String> surfaces;
        // null for a page that is not a demo
        private final Supplier<Shell> demo;
        // null for a page that is not a pattern
        private final Supplier<Page> pattern;

    }

    /**
     * Reads a UTF-8 text resource next to the owner class
     */
    public static String readText(Class<?> owner, String resource) {
        try (InputStream in = owner.getResourceAsStream(resource)) {
            if (in == null) {
                throw new IOException("Missing resource " + resource + " of " + owner.getName());
            }
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    // a demo, which opens full screen in a separate shell like a standalone app
    static SamplerPage createDemoEntry(String group, String name, String description, Supplier<Shell> demo) {
        return createDemoEntry(group, name, description, demo, PHONE_WIDTH);
    }

    static SamplerPage createDemoEntry(String group, String name, String description, Supplier<Shell> demo, double width) {
        return new SamplerPage(group, name, description, null, width, demo, null);
    }

    // A pattern, which is a complete page. The Showcase shows it in the same way as the Components tab shows other
    // pages. createContent() is only meant for the snapshots and tests.
    static SamplerPage createPatternEntry(String group, String name, String description, Supplier<Page> pattern) {
        return new SamplerPage(group, name, description, () -> (Region) pattern.get().getContent(), PHONE_WIDTH, null,
                pattern);
    }

    // what a demo opens over itself as it shows, e.g. its popover
    static Shell runOnceOpened(Shell shell, Runnable opened) {
        shell.getProperties().put(OPENED, opened);
        return shell;
    }

    /**
     * Group by group, the checks last. The checks are fixtures for one behavior each, opened by the tests and the
     * device scripts.
     */
    public static List<SamplerPage> getAll() {
        var pages = new ArrayList<>(List.of(
                new SamplerPage(CONTROLS, "Buttons", "Buttons, toggles, icon buttons, FAB", ButtonsPage::create),
                new SamplerPage(CONTROLS, "Text fields", "Fields, search, forms, input masks", TextFieldsPage::create),
                new SamplerPage(CONTROLS, "On-screen keyboard", "Embedded keypad, layouts, return keys, languages", KeyboardPage::create),
                new SamplerPage(CONTROLS, "Selection", "Checkboxes, switches, segments & chips", SelectionPage::create),
                new SamplerPage(CONTROLS, "Pickers", "Combo box, spinner, wheels, colors", PickersPage::create),
                new SamplerPage(CONTROLS, "Date and time", "Time and date pickers, calendar", DateAndTimePage::create),
                new SamplerPage(CONTROLS, "Sliders and joysticks", "Sliders, range slider, joysticks", SlidersPage::create),
                new SamplerPage(CONTENT, "Lists", "Rows, sections, swipe, reorder", ListsPage::create),
                new SamplerPage(CONTENT, "Avatars and tags", "Avatars, avatar group, status tags", AvatarsPage::create),
                new SamplerPage(CONTENT, "Cards and sections", "Cards, titled panes, accordion", CardsPage::create),
                new SamplerPage(CONTENT, "Carousels", "Carousels, pager, page indicator", CarouselsPage::create),
                new SamplerPage(CONTENT, "Progress and empty states", "Progress, skeletons, empty states", ProgressPage::create),
                new SamplerPage(NAVIGATION, "Top app bars", "Titles, actions, selection mode", TopAppBarsPage::create),
                new SamplerPage(NAVIGATION, "Dialogs and snackbars", "Dialogs, sheets, menus, tooltips, snackbars",
                        DialogsPage::create),
                new SamplerPage(STYLES, "Color", "Theme color tokens by role", ColorPage::create),
                new SamplerPage(STYLES, "Typography", "Platform type scale & text roles", TypographyPage::create),
                new SamplerPage(STYLES, "Icons", "Built-in icon set by name", IconsPage::create),
                createPatternEntry(DEMOS, "Onboarding", "Welcome slides, page dots & skip flow", OnboardingPage::new),
                createPatternEntry(DEMOS, "Chat", "Bubbles, photos, typing & receipts", ChatPage::new),
                createDemoEntry(DEMOS, "Robot Teleop", "Dual joysticks, telemetry & rover sim", TeleopPage::create),
                createPatternEntry(DEMOS, "Alerts Inbox", "Search, filters, swipe & pull to refresh", AlertsPage::new),
                createPatternEntry(DEMOS, "Photos & Video", "Albums, photo viewer & native video", GalleryPage::new)
                        .setLayers("video-controls", "top-app-bar"),
                createPatternEntry(DEMOS, "Product Catalog", "Filter chips, card grid & quote sheet", ShopPage::new),
                createPatternEntry(DEMOS, "Sign-in Flow", "Email validation & one-time code", EmailPage::new),
                createPatternEntry(DEMOS, "Loading & Offline", "Skeletons, offline banner & retry state", LoadingStatesPage::new),
                createPatternEntry(DEMOS, "Lottie Animations", "Animations loaded from files", LottiePage::new),
                createPatternEntry(DEMOS, "Platform Services", "Files, sharing, browser, network & haptics", ServicesPage::new),
                createPatternEntry(DEMOS, "Hybrid Web View", "Embedded web page with JS bridge", HybridPage::new)
                        .setLayers("top-app-bar"),
                createDemoEntry(DEMOS, "Adaptive Navigation", "Phone tabs, tablet rail, sidebar & drawer",
                        AdaptiveNavigationPage::create, AdaptiveNavigationPage.WIDTH),
                createDemoEntry(DEMOS, "Live Charts", "Audio, RNG, PID & IMU", ChartsPage::create),
                createDemoEntry(DEMOS, "3D Viewer", "Orbit, pan & tilt a T8 actuator", ViewerPage::create),
                createDemoEntry(DEMOS, "Native Maps", "Search & toolbar over live maps", MapsPage::create)
                        .setLayers("search-bar", "floating-toolbar"),
                createDemoEntry(DEMOS, "Native Camera", "Live preview, video & horizon level", CameraPage::create)
                        .setLayers("camera-surface", "segmented-control", "camera-shutter", "camera-thumbnail", "camera-grid-line",
                                "camera-level"),
                new SamplerPage(CHECKS, "Open choice box", "Choice box with its menu open", PickersPage::openChoiceBox),
                new SamplerPage(CHECKS, "Open menu button", "Menu button with its menu open", MenusPage::openMenuButton),
                new SamplerPage(CHECKS, "Open combo box", "Combo box with its list open", PickersPage::openComboBox),
                new SamplerPage(CHECKS, "Picker variants", "Spinners at the maximum, typed and bare, a combo box prompt",
                        PickersPage::createPickerVariants),
                new SamplerPage(CHECKS, "Date and time pickers", "Calendar open, 24 hours, steps, ranges", DateAndTimePage::createPickerVariants),
                new SamplerPage(CHECKS, "Menus at the bottom", "Menus that open upward", MenusPage::createMenusAtTheBottom),
                new SamplerPage(CHECKS, "Long menus", "Menus with 40 items that scroll", MenusPage::createLongMenus),
                new SamplerPage(CHECKS, "List variants", "Selection, three lines, dividers, truncation, chat",
                        ListVariantsPage::create),
                new SamplerPage(CHECKS, "Long list","A list view of 200 rows", ListVariantsPage::createLongList),
                createDemoEntry(CHECKS, "Pull stack from end", "Pull to refresh on a list that opens at its end",
                        ListVariantsPage::pullStackFromEnd),
                new SamplerPage(CHECKS, "Dialog layouts", "Long actions and sign-in fields in dialogs", DialogsPage::createDialogLayouts),
                createDemoEntry(CHECKS, "Stacked overlays", "Sheets, a dialog, and a popover above each other", DialogsPage::createStackedOverlays),
                createDemoEntry(CHECKS, "Keyboard pan", "Fields under the keyboard on a fixed page", KeyboardPage::createKeyboardPan),
                createDemoEntry(CHECKS, "Popover compact", "Popover as a sheet at phone width", DialogsPage::createCompactPopover),
                createDemoEntry(CHECKS, "Medium title scrolled", "Medium title scrolled into the bar", ShellNavigationPage::createScrolledMediumTitle),
                createDemoEntry(CHECKS, "Tab bar list", "List view under the tab bar", ShellNavigationPage::createTabBarList),
                createDemoEntry(CHECKS, "Shell navigation", "Push, action sheets, tab bar, bars, search", ShellNavigationPage::create),
                createDemoEntry(CHECKS, "Orientation lock", "Landscape pages, screen on, a portrait cover", OrientationLockPage::create),
                createDemoEntry(CHECKS, "Gesture checks", "A plot in a scrolling page, and nested pagers", GestureChecksPage::create),
                createDemoEntry(CHECKS, "Web checks", "One web view behavior per row, logged", WebChecksPage::create),
                createDemoEntry(CHECKS, "Web browse", "A site with history, progress, and a failed load", BrowsePage::create),
                createDemoEntry(CHECKS, "Wakeup latency", "Sleep and spin wakeups with percentiles", LatencyPage::create),
                new SamplerPage(CHECKS, "Text rendering", "Font sizes, weights, scripts, and emoji", TextRenderingPage::create),
                new SamplerPage(CHECKS, "Input masks", "Card number, IBAN, and phone masks", TextFieldsPage::createInputMasks),
                new SamplerPage(CHECKS, "Edit menu", "Text field and a tall text area", TextFieldsPage::createEditMenuFields),
                new SamplerPage(CHECKS, "Screen reader", "Button, switch, text field, and list view", ScreenReaderPage::create),
                createDemoEntry(CHECKS, "Open search view", "Search view open with a query", ShellNavigationPage::openSearchView),
                new SamplerPage(CHECKS, "Scroll panes", "Sticky lines and a sideways strip", ListVariantsPage::createScrollPanes),
                new SamplerPage(CHECKS, "Focus and keyboard", "A dialog and tabs beside a focused field", KeyboardPage::createFocusChecks),
                new SamplerPage(CHECKS, "Keyboard layouts", "Every InputTraits.KeyboardType layout", OnScreenKeyboardPage::create),
                new SamplerPage(CHECKS, "Keyboard looks", "Return keys, Done strip, held key", OnScreenKeyboardLooksPage::create),
                new SamplerPage(CHECKS, "Bars, rows and fields", "Title graphics, long rows, placeholders",
                        RowsAndFieldsPage::create)));
        if (FxmlPage.ON) {
            pages.add(new SamplerPage(CHECKS, "FXML", "Controls loaded from an FXML file", FxmlPage::create));
        }
        return List.copyOf(pages);
    }

    /**
     * Whether the page wants a {@link PullToRefresh} on the scroll that shows it
     */
    static boolean hasPullToRefresh(Region page) {
        return page.getProperties().containsKey(PullToRefresh.class);
    }

    static final String CONTROLS = "Controls";
    static final String CONTENT = "Lists and content";
    static final String NAVIGATION = "Navigation and overlays";
    static final String STYLES = "Styles";
    static final String DEMOS = "Demos";
    static final String CHECKS = "Test pages";

    // iPhone 14 Pro in points
    public static final double PHONE_WIDTH = 393;
    // where Material's expanded width starts, a tablet in landscape
    public static final double TABLET_WIDTH = 840;
    /**
     * The id of the control whose popup the snapshot test opens
     */
    public static final String OPEN = "open";
    private static final String OPENED = "sampler-opened";

    private Samples() {
    }

}
