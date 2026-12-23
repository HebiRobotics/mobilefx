package us.hebi.mobilefx.sampler;

import javafx.beans.InvalidationListener;
import javafx.beans.Observable;
import javafx.beans.binding.Bindings;
import javafx.beans.property.BooleanProperty;
import javafx.beans.value.ObservableValue;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.scene.text.Font;
import us.hebi.graalvm.reachability.annotations.Reachable;
import us.hebi.mobilefx.controls.Avatar;
import us.hebi.mobilefx.controls.BottomSheet;
import us.hebi.mobilefx.controls.FilterChip;
import us.hebi.mobilefx.controls.Icon;
import us.hebi.mobilefx.controls.IconButton;
import us.hebi.mobilefx.controls.Icons;
import us.hebi.mobilefx.controls.ListGroup;
import us.hebi.mobilefx.controls.ListItem;
import us.hebi.mobilefx.controls.ListSection;
import us.hebi.mobilefx.controls.MobileRoot;
import us.hebi.mobilefx.controls.Page;
import us.hebi.mobilefx.controls.PullToRefresh;
import us.hebi.mobilefx.controls.SceneDialog;
import us.hebi.mobilefx.controls.Shell;
import us.hebi.mobilefx.controls.Snackbar;
import us.hebi.mobilefx.controls.Styles;
import us.hebi.mobilefx.controls.TextRole;
import us.hebi.mobilefx.controls.TopAppBar;
import us.hebi.mobilefx.host.MobileFx;
import us.hebi.mobilefx.sampler.apps.alerts.AlertsPage;
import us.hebi.mobilefx.sampler.apps.camera.CameraApp;
import us.hebi.mobilefx.sampler.apps.charts.ChartsPage;
import us.hebi.mobilefx.sampler.apps.charts.LatencyPage;
import us.hebi.mobilefx.sampler.apps.gallery.GalleryPage;
import us.hebi.mobilefx.sampler.apps.lottie.LottiePage;
import us.hebi.mobilefx.sampler.apps.maps.MapsApp;
import us.hebi.mobilefx.sampler.apps.onboarding.OnboardingPage;
import us.hebi.mobilefx.sampler.apps.services.ServicesPage;
import us.hebi.mobilefx.sampler.apps.shop.ShopPage;
import us.hebi.mobilefx.sampler.apps.signin.EmailPage;
import us.hebi.mobilefx.sampler.apps.states.LoadingStatesPage;
import us.hebi.mobilefx.sampler.apps.teleop.TeleopPage;
import us.hebi.mobilefx.sampler.apps.viewer3d.Viewer3dApp;
import us.hebi.mobilefx.sampler.apps.web.HybridPage;
import us.hebi.mobilefx.sampler.apps.web.WebApp;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * The pages of the sampler. A page is a column of controls at phone width, a pattern's page with bars of its own, or
 * the intro of a demo, which opens full screen in a shell of its own. The snapshot test renders the same pages.
 *
 * @author Florian Enner
 * @since 11 Oct 2026
 */
@Reachable(resources = "sampler-pages.css")
public class SamplerPages {

    public static final class SamplerPage {

        SamplerPage(String group, String name, String description, Supplier<Region> content) {
            this(group, name, description, content, PHONE_WIDTH);
        }

        SamplerPage(String group, String name, String description, Supplier<Region> content, double width) {
            this(group, name, description, content, width, null, null);
        }

        // see SamplerPages.demo and SamplerPages.pattern
        private SamplerPage(String group, String name, String description, Supplier<Region> content, double width,
                Supplier<Shell> demo, Supplier<Page> pattern) {
            this.group = group;
            this.name = name;
            this.description = description;
            this.content = demo != null ? () -> intro(null) : content;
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
        public Region create() {
            return content.get();
        }

        public boolean isDemo() {
            return demo != null;
        }

        public boolean isPattern() {
            return pattern != null;
        }

        // a demo or pattern of JavaFX surfaces, by style class, over native views, whose intro can show the two layers
        SamplerPage layers(String... surfaces) {
            this.surfaces = List.of(surfaces);
            return this;
        }

        /**
         * A new page of the pattern as the Showcase shows it, beside its list or pushed. It has the look's menu and an
         * info button for its intro after its actions.
         */
        public Page createPattern() {
            var page = pattern.get();
            var layers = surfaces == null ? null : new ShowLayers(page, surfaces).showingProperty();
            var about = new IconButton(Icons.INFO, button -> showIntro(button, layers));
            about.getStyleClass().add(INFO);
            page.getTopAppBar().getActions().addAll(LookMenu.create(), about);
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
            var layers = surfaces == null ? null : new ShowLayers(shell, surfaces).showingProperty();
            // from the tapped button, in the scheme around it as the look menu's sheet
            Consumer<Node> info = button -> {
                // one overlay at a time: the drawer that the demo opened with closes for the intro
                shell.hideDrawer();
                showIntro(button, layers);
            };
            // for a demo whose bar is hidden, see showInfo
            shell.getProperties().put(SHOW_INFO, info);
            closeButtons(shell, () -> root.hideFullScreen(shell), info);
            root.showFullScreen(shell);
            if (shell.getProperties().remove(OPENED) instanceof Runnable opened) {
                // at the root's width, which decides between a popover's bubble and its sheet
                root.layout();
                opened.run();
            }
            return shell;
        }

        private void showIntro(Node from, BooleanProperty layers) {
            var sheet = new BottomSheet(name);
            sheet.scrollArea(intro(layers));
            // the intro's grouped background behind the title too, as a sheet of inset-grouped sections on iOS
            sheet.getStyleClass().add(Styles.GROUPED);
            sheet.show(from);
        }

        // what the demo or pattern shows, the open one's layers where given, and the frame counter
        private Region intro(BooleanProperty layers) {
            var about = new Label(description);
            about.setWrapText(true);
            about.setPadding(new Insets(16));
            var toggles = new ListGroup(null);
            if (layers != null) {
                toggles.getRows().add(ListItem.toggle("Show layers", layers));
            }
            toggles.getRows().add(ListItem.toggle("Frame counter", MobileFx.frameCounterProperty()));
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

    // A way out of a demo on iOS, which has no system back. The first page of each tab has a close button at the start
    // of its bar. The close button is pinned among the actions when the bar has a drawer or sidebar button, or when a
    // wide shell may show one. The other actions then go into the overflow. The look menu and an info button that shows
    // the demo's intro come after the actions.
    private static void closeButtons(Shell shell, Runnable close, Consumer<Node> info) {
        boolean pinned = shell.getProperties().containsKey(CLOSE_PINNED);
        shell.currentPageProperty().addListener((obs, old, page) -> closeButton(shell, page, close, info, pinned));
        closeButton(shell, shell.getCurrentPage(), close, info, pinned);
    }

    // For a demo whose shell puts a button at the start of the first pages. This is the menu button of the drawer, or
    // the iPad's show sidebar button on a shell wider than a phone
    static Shell closePinned(Shell shell) {
        shell.getProperties().put(CLOSE_PINNED, true);
        return shell;
    }

    private static void closeButton(Shell shell, Page page, Runnable close, Consumer<Node> info, boolean pinned) {
        if (page == null) {
            return;
        }
        var bar = page.getTopAppBar();
        var navigation = bar.getNavigation();
        boolean closes = navigation != null && navigation.getStyleClass().contains(CLOSE)
                || bar.getActions().stream().anyMatch(action -> action.getStyleClass().contains(CLOSE));
        if (closes || navigation != null && navigation.getStyleClass().contains("back-button")) {
            return;
        }
        var button = new IconButton(Icons.CLOSE, close);
        button.getStyleClass().add(CLOSE);
        if (pinned) {
            TopAppBar.setPinned(button, true);
            InvalidationListener place = obs -> placeClose(shell, bar, button);
            shell.widthClassProperty().addListener(place);
            bar.navigationProperty().addListener(place);
            placeClose(shell, bar, button);
        } else if (navigation == null) {
            bar.setNavigation(button);
        } else {
            TopAppBar.setPinned(button, true);
            bar.getActions().add(button);
        }
        var about = new IconButton(Icons.INFO, info::accept);
        about.getStyleClass().add(INFO);
        bar.getActions().addAll(LookMenu.create(), about);
    }

    // at the start of the bar on a phone while that is free, otherwise first among the sampler's actions
    private static void placeClose(Shell shell, TopAppBar bar, Node button) {
        var navigation = bar.getNavigation();
        if (shell.getWidthClass() == Shell.WidthClass.COMPACT && (navigation == null || navigation == button)) {
            bar.getActions().remove(button);
            bar.setNavigation(button);
            return;
        }
        if (navigation == button) {
            // the listener calls this again, which adds the button to the actions
            bar.setNavigation(null);
        } else if (!bar.getActions().contains(button)) {
            // before the look menu if the bar already has it
            var actions = bar.getActions();
            int look = actions.indexOf(bar.lookup("." + LookMenu.STYLE_CLASS));
            actions.add(look < 0 ? actions.size() : look, button);
        }
    }

    /**
     * Shows the intro of the demo that the node is in, from a button of a demo whose top bar is hidden
     */
    @SuppressWarnings("unchecked")
    public static void showInfo(Node from) {
        for (Node node = from; node != null; node = node.getParent()) {
            if (node.getProperties().get(SHOW_INFO) instanceof Consumer<?> info) {
                ((Consumer<Node>) info).accept(from);
                return;
            }
        }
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

    // a demo, an app of its own that its page opens full screen
    static SamplerPage demo(String group, String name, String description, Supplier<Shell> demo) {
        return demo(group, name, description, demo, PHONE_WIDTH);
    }

    static SamplerPage demo(String group, String name, String description, Supplier<Shell> demo, double width) {
        return new SamplerPage(group, name, description, null, width, demo, null);
    }

    // a pattern, a page of its own that the Showcase shows as the Components tab shows its pages. Its create() is for
    // the snapshots and tests.
    static SamplerPage pattern(String group, String name, String description, Supplier<Page> pattern) {
        return new SamplerPage(group, name, description, () -> (Region) pattern.get().getContent(), PHONE_WIDTH, null,
                pattern);
    }

    // what a demo opens over itself as it shows, e.g. its popover
    static Shell opening(Shell shell, Runnable opened) {
        shell.getProperties().put(OPENED, opened);
        return shell;
    }

    /**
     * Group by group, the checks last. The checks are fixtures for one behavior each, opened by the tests and the
     * device scripts.
     */
    public static List<SamplerPage> all() {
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
                pattern(DEMOS, "Onboarding", "Welcome slides, page dots & skip flow", OnboardingPage::new),
                pattern(DEMOS, "Chat", "Bubbles, photos, typing & receipts", ChatPage::new),
                demo(DEMOS, "Robot Teleop", "Dual joysticks, telemetry & rover sim", TeleopPage::create),
                pattern(DEMOS, "Alerts Inbox", "Search, filters, swipe & pull to refresh", AlertsPage::new),
                pattern(DEMOS, "Photos & Video", "Albums, photo viewer & native video", GalleryPage::new)
                        .layers("video-controls", "top-app-bar"),
                pattern(DEMOS, "Product Catalog", "Filter chips, card grid & quote sheet", ShopPage::new),
                pattern(DEMOS, "Sign-in Flow", "Email validation & one-time code", EmailPage::new),
                pattern(DEMOS, "Loading & Offline", "Skeletons, offline banner & retry state", LoadingStatesPage::new),
                pattern(DEMOS, "Lottie Animations", "Animations loaded from files", LottiePage::new),
                pattern(DEMOS, "Platform Services", "Files, sharing, browser, network & haptics", ServicesPage::new),
                pattern(DEMOS, "Hybrid Web View", "Embedded web page with JS bridge", HybridPage::new)
                        .layers("top-app-bar"),
                demo(DEMOS, "Adaptive Navigation", "Phone tabs, tablet rail, sidebar & drawer",
                        AdaptiveNavigationPage::create, AdaptiveNavigationPage.WIDTH),
                demo(DEMOS, "Live Charts", "Audio, RNG, PID & IMU", ChartsPage::create),
                demo(DEMOS, "3D Viewer", "Orbit, pan & tilt a T8 actuator", Viewer3dApp::create),
                demo(DEMOS, "Native Maps", "Search & toolbar over live maps", MapsApp::create)
                        .layers("search-bar", "floating-toolbar"),
                demo(DEMOS, "Native Camera", "Live preview, video & horizon level", CameraApp::create)
                        .layers("camera-surface", "segmented-control", "camera-shutter", "camera-thumbnail", "camera-grid-line",
                                "camera-level"),
                new SamplerPage(CHECKS, "Open choice box", "Choice box with its menu open", PickersPage::openChoiceBox),
                new SamplerPage(CHECKS, "Open menu button", "Menu button with its menu open", MenusPage::openMenuButton),
                new SamplerPage(CHECKS, "Open combo box", "Combo box with its list open", PickersPage::openComboBox),
                new SamplerPage(CHECKS, "Picker variants", "Spinners at the maximum, typed and bare, a combo box prompt",
                        PickersPage::pickerVariants),
                new SamplerPage(CHECKS, "Date and time pickers", "Calendar open, 24 hours, steps, ranges", DateAndTimePage::dateAndTimePickers),
                new SamplerPage(CHECKS, "Menus at the bottom", "Menus that open upward", MenusPage::menusAtTheBottom),
                new SamplerPage(CHECKS, "Long menus", "Menus with 40 items that scroll", MenusPage::longMenus),
                new SamplerPage(CHECKS, "List variants", "Selection, three lines, dividers, truncation, chat",
                        ListVariantsPage::create),
                new SamplerPage(CHECKS, "Long list","A list view of 200 rows", ListVariantsPage::longList),
                demo(CHECKS, "Pull stack from end", "Pull to refresh on a list that opens at its end",
                        ListVariantsPage::pullStackFromEnd),
                new SamplerPage(CHECKS, "Dialog layouts", "Long actions and sign-in fields in dialogs", DialogsPage::dialogLayouts),
                demo(CHECKS, "Stacked overlays", "Sheets, dialog and popover over each other", DialogsPage::stackedOverlays),
                demo(CHECKS, "Keyboard pan", "Fields under the keyboard on a fixed page", KeyboardPage::keyboardPan),
                demo(CHECKS, "Popover compact", "Popover as a sheet at phone width", DialogsPage::popoverCompact),
                demo(CHECKS, "Medium title scrolled", "Medium title scrolled into the bar", ShellNavigationPage::mediumTitleScrolled),
                demo(CHECKS, "Tab bar list", "List view under the tab bar", ShellNavigationPage::tabBarList),
                demo(CHECKS, "Shell navigation", "Push, action sheets, tab bar, bars, search", ShellNavigationPage::create),
                demo(CHECKS, "Orientation lock", "Landscape pages, screen on, a portrait cover", OrientationLockPage::create),
                demo(CHECKS, "Gesture checks", "Pan, taps and pinch on a plot in a scrolling page, nested pagers", GestureChecksPage::create),
                demo(CHECKS, "Web checks", "One web view behavior per row, logged", WebChecksPage::create),
                demo(CHECKS, "Web browse", "A site with history, progress and a failed load", WebApp::browse),
                demo(CHECKS, "Wakeup latency", "Sleep and spin wakeups with percentiles", LatencyPage::create),
                new SamplerPage(CHECKS, "Text rendering", "Font sizes, weights, scripts and emoji", TextRenderingPage::create),
                new SamplerPage(CHECKS, "Input masks", "Card number, IBAN and phone masks", TextFieldsPage::inputMasks),
                new SamplerPage(CHECKS, "Edit menu", "Text field and a tall text area", TextFieldsPage::editMenu),
                new SamplerPage(CHECKS, "Screen reader", "Button, switch, text field and list view", ScreenReaderPage::create),
                demo(CHECKS, "Open search view", "Search view open with a query", ShellNavigationPage::openSearchView),
                new SamplerPage(CHECKS, "Scroll panes", "Sticky lines and a sideways strip", ListVariantsPage::scrolling),
                new SamplerPage(CHECKS, "Focus and keyboard", "A dialog and tabs beside a focused field", KeyboardPage::focusAndKeyboard),
                new SamplerPage(CHECKS, "Keyboard layouts", "Every InputTraits.Keys layout", OnScreenKeyboardPage::create),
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
    static boolean refreshes(Region page) {
        return page.getProperties().containsKey(PullToRefresh.class);
    }

    // the columns of several pages one below the other, each under a header of its former name, as one page
    static Region joined(Node... sections) {
        var page = new VBox(sections);
        return page;
    }

    // a header of a joined page that pins at the top of the sampler's scroll until the next one pushes it up
    static ListSection sticky(String text) {
        var header = new ListSection(text);
        header.setSticky(true);
        return header;
    }

    static ListSection sticky(String text, String api) {
        var header = group(text, api);
        header.setSticky(true);
        return header;
    }

    /**
     * The header of a group of sections on a joined page. On Android it is in Title 2, as on the Showcase, and the
     * titles of the sections are in Title Small
     */
    static ListSection group(String text) {
        var header = new ListSection(text);
        header.getStyleClass().add("page-group");
        header.getStylesheets().add(STYLESHEET);
        return header;
    }

    /** A group's header of a joined page, and at its end the classes it shows in the section's monospace tag */
    static ListSection group(String text, String api) {
        var header = new ListSection(text);
        header.setTrailing(apiTag(api));
        return header;
    }

    /**
     * The phone sampler's frame between the system's bars. A demo's shell opens full screen over it.
     */
    static void padPhoneFrame(BorderPane frame, ObservableValue<Insets> safeArea) {
        frame.paddingProperty().bind(Bindings.createObjectBinding(
                () -> Objects.requireNonNullElse(safeArea.getValue(), Insets.EMPTY), safeArea));
    }

    static Button disabled(String style, String text) {
        var button = new Button(text);
        if (style != null) {
            button.getStyleClass().add(style);
        }
        button.setDisable(true);
        return button;
    }

    // A dialog of the page's button shows on the sampler's root, where it would stay over the page that comes next. So
    // it closes with the page, watched until the page or the dialog goes.
    static void closeWithPage(Node onPage, SceneDialog dialog) {
        var watch = new InvalidationListener() {
            @Override
            public void invalidated(Observable observable) {
                boolean pageGone = onPage.getScene() == null;
                if (pageGone || dialog.getParent() == null) {
                    onPage.sceneProperty().removeListener(this);
                    dialog.parentProperty().removeListener(this);
                }
                if (pageGone) {
                    dialog.hide();
                }
            }
        };
        onPage.sceneProperty().addListener(watch);
        dialog.parentProperty().addListener(watch);
    }

    static Snackbar undoSnackbar(String message) {
        return new Snackbar(message).action("Undo", () -> {
        });
    }

    static TextField nameField() {
        var name = new TextField();
        name.setPromptText("Name");
        return name;
    }

    // a reading's name and its value at the end of the row
    static ListItem reading(String name, String value) {
        var row = new ListItem();
        row.setTitle(name);
        row.setValue(value);
        return row;
    }

    static Avatar avatar(String name) {
        return new Avatar(name, SamplePhotos.avatar(name));
    }

    static Shell titleShell(Page page) {
        var shell = new Shell();
        shell.addTab("First", Icons.CHECK, page);
        shell.addTab("Second", Icons.REFRESH, new SamplePage("Second"));
        return shell;
    }

    // the robots' recordings, newest first
    static Page logsPage() {
        var page = new SamplePage("Logs", 0);
        for (String[] log : RECORDINGS) {
            var row = new ListItem(log[0], log[1]);
            row.setAccessory(ListItem.Accessory.DISCLOSURE);
            page.content.getChildren().add(row);
        }
        return page;
    }

    static class SamplePage extends Page {

        SamplePage(String title) {
            this(title, 4);
        }

        SamplePage(String title, int count) {
            super(title);
            var rows = new VBox();
            for (int i = 1; i <= count; i++) {
                var row = new ListItem();
                String name = MODULES[(i - 1) % MODULES.length];
                row.setTitle(i > MODULES.length ? name + " " + ((i - 1) / MODULES.length + 1) : name);
                row.setSubtitle(i % 3 == 0 ? "Offline" : "Connected");
                rows.getChildren().add(row);
            }
            content = rows;
            setContent(Page.scrollPane(rows));
        }

        final VBox content;

    }

    // list rows reach the page's sides, and they bring the side inset themselves
    static Region column(Node... nodes) {
        var column = new VBox(8, nodes);
        column.setPadding(new Insets(16));
        for (Node node : nodes) {
            if (node instanceof ListItem) {
                VBox.setMargin(node, new Insets(0, -16, 0, -16));
            }
        }
        return column;
    }

    static Node flow(Node... nodes) {
        return new FlowPane(8, 8, nodes);
    }

    static Label section(String text) {
        var label = TextRole.TITLE_SMALL.label(text);
        label.getStyleClass().add(Styles.TEXT_MUTED);
        label.setPadding(new Insets(8, 0, 0, 0));
        return label;
    }

    /** A section's plain title, and on the right the classes it shows (" · ") in a muted monospace tag */
    static Node section(String title, String api) {
        var label = section(title);
        label.setMaxWidth(Double.MAX_VALUE);
        var tag = apiTag(api);
        tag.setMinWidth(Region.USE_PREF_SIZE);
        var header = new HBox(8, label, tag);
        header.setAlignment(Pos.BASELINE_LEFT);
        HBox.setHgrow(label, Priority.ALWAYS);
        return header;
    }

    // in Menlo on Apple's systems, because JavaFX's monospace is the thin Courier there
    private static Label apiTag(String api) {
        var tag = TextRole.FOOTNOTE.label(api);
        tag.getStyleClass().addAll(Styles.TEXT_MUTED, "api-tag");
        if (Font.font("Menlo").getFamily().equals("Menlo")) {
            tag.getStyleClass().add("menlo");
        }
        tag.getStylesheets().add(STYLESHEET);
        return tag;
    }

    static FilterChip chip(String text, boolean selected) {
        var chip = new FilterChip(text);
        chip.setSelected(selected);
        return chip;
    }

    static final String STYLESHEET = SamplerPages.class.getResource("sampler-pages.css").toExternalForm();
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
    private static final String CLOSE = "close-button";
    private static final String INFO = "info-button";
    private static final String OPENED = "sampler-opened";
    private static final String SHOW_INFO = "sampler-show-info";
    private static final String CLOSE_PINNED = "sampler-close-pinned";

    // the logs: robot and what, when, and how long
    static final String[][] RECORDINGS = {{"Arm, pick and place", "Today 14:02, 3 min"}, {"Mobile base, hallway", "Today 11:40, 12 min"},
            {"Arm, calibration", "Yesterday 16:15, 1 min"}, {"Gripper, grip force", "Yesterday 09:30, 5 min"},
            {"Arm, pick and place", "Tuesday 15:20, 4 min"}, {"Mobile base, docking", "Tuesday 10:05, 2 min"},
            {"Arm, step response", "Monday 17:45, 1 min"}, {"Gripper, slip test", "Monday 13:10, 6 min"},
            {"Mobile base, hallway", "Monday 09:00, 15 min"}, {"Arm, calibration", "Nov 6, 1 min"},
            {"Arm, pick and place", "Nov 5, 8 min"}, {"Gripper, grip force", "Nov 5, 4 min"},
            {"Mobile base, docking", "Nov 4, 3 min"}, {"Arm, trajectory", "Nov 3, 2 min"},
            {"Mobile base, hallway", "Nov 3, 11 min"}, {"Gripper, slip test", "Oct 31, 5 min"},
            {"Arm, calibration", "Oct 30, 1 min"}, {"Arm, step response", "Oct 29, 1 min"}};

    // a module's housing with its output and a log's lines, in the 24x24 box and stroke of the
    // built-in icons
    static final Icon MODULE = Icon.ofPath("module", "Modules",
            "M5.5 7h13a2.5 2.5 0 0 1 2.5 2.5v9a2.5 2.5 0 0 1 -2.5 2.5h-13a2.5 2.5 0 0 1 -2.5 -2.5v-9a2.5 2.5 0 0 1 2.5 -2.5z"
                    + "M9 7V4h6v3M12 15a1.5 1.5 0 1 1 0-3 1.5 1.5 0 0 1 0 3z");
    static final Icon LOGS = Icon.ofPath("logs", "Logs",
            "M5.5 3h8l5 5v13h-13zM13.5 3v5h5M9 11.5h6M9 15h6M9 18.5h3");

    // the rows of the shells' pages
    private static final String[] MODULES = {"Arm", "Gripper", "Mobile base", "Camera", "Shoulder", "Elbow", "Wrist", "I/O board"};

    private SamplerPages() {
    }

}
