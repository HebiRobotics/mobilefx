package us.hebi.mobilefx.sampler;

import javafx.beans.InvalidationListener;
import javafx.beans.Observable;
import javafx.beans.binding.Bindings;
import javafx.beans.property.BooleanProperty;
import javafx.beans.value.ObservableValue;
import javafx.geometry.Insets;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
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
import us.hebi.mobilefx.sampler.apps.alerts.AlertsApp;
import us.hebi.mobilefx.sampler.apps.shop.ShopPage;
import us.hebi.mobilefx.sampler.apps.signin.SignInApp;
import us.hebi.mobilefx.sampler.apps.gallery.GalleryPage;
import us.hebi.mobilefx.sampler.apps.pid.PidPage;
import us.hebi.mobilefx.sampler.apps.maps.MapsApp;
import us.hebi.mobilefx.sampler.apps.teleop.TeleopApp;
import us.hebi.mobilefx.sampler.apps.viewer3d.Viewer3dApp;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * The pages of the sampler, each a column of controls at phone width, or the intro of a demo with a shell of its own,
 * which opens full screen. The snapshot test renders the same pages.
 *
 * @author Florian Enner
 * @since 11 Oct 2026
 */
public class SamplerPages {

    public static final class SamplerPage {

        SamplerPage(String group, String name, String description, Supplier<Region> content) {
            this(group, name, description, content, PHONE_WIDTH);
        }

        SamplerPage(String group, String name, String description, Supplier<Region> content, double width) {
            this.group = group;
            this.name = name;
            this.description = description;
            this.content = content;
            this.width = width;
            tries = List.of();
            demo = null;
        }

        // a demo, an app of its own that its page opens full screen
        SamplerPage(String group, String name, String description, Supplier<Shell> demo, String... tries) {
            this(group, name, description, demo, PHONE_WIDTH, tries);
        }

        SamplerPage(String group, String name, String description, Supplier<Shell> demo, double width, String... tries) {
            this(group, name, description, demo, width, Arrays.stream(tries).map(text -> new Try(Icons.CHECK_CIRCLE, text))
                    .toArray(Try[]::new));
        }

        // a demo whose steps to try each have an icon
        SamplerPage(String group, String name, String description, Supplier<Shell> demo, Try... tries) {
            this(group, name, description, demo, PHONE_WIDTH, tries);
        }

        SamplerPage(String group, String name, String description, Supplier<Shell> demo, double width, Try... tries) {
            this.group = group;
            this.name = name;
            this.description = description;
            this.content = () -> intro(null, null);
            this.width = width;
            this.tries = List.of(tries);
            this.demo = demo;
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
         * [px] a phone's, or a tablet's for the demos made for one, which the snapshots show at that width
         */
        public double getWidth() {
            return width;
        }

        /**
         * A new node tree every time, so the sampler and the snapshots never share one. A demo's is its intro, which its
         * info button shows in a sheet.
         */
        public Region create() {
            return content.get();
        }

        public boolean isDemo() {
            return demo != null;
        }

        // the library's components that the demo shows, as tags in its intro
        SamplerPage builtWith(String... components) {
            this.components = List.of(components);
            return this;
        }

        // a demo of JavaFX surfaces, by style class, over native views, whose intro can show the two layers
        SamplerPage layers(String... surfaces) {
            this.surfaces = List.of(surfaces);
            return this;
        }

        /**
         * Shows a new shell of the demo full screen over the root of the node, with a close and an info button on the
         * first page of each tab, and returns it
         */
        public Shell openDemo(Node from) {
            var root = MobileRoot.of(from);
            var shell = demo.get();
            var layers = surfaces == null ? null : new ShowLayers(shell, surfaces).showingProperty();
            Runnable info = () -> {
                // one overlay at a time: the drawer that the demo opened with closes for the intro
                shell.hideDrawer();
                // whole at its large detent, which Material's medium one cut in half below half the screen, and a
                // component's tag pushes the component's page over the demo
                var sheet = new BottomSheet(name);
                sheet.scrollArea(intro(page -> sheet.hide(() -> shell.push(Sampler.detail(page))), layers));
                // the intro's grouped background behind the title too, as a sheet of inset-grouped sections on iOS
                sheet.getStyleClass().add(Styles.GROUPED);
                sheet.show(shell);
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

        // the demo's preview, what it shows, what to check in it and the components it is built with, whose tags open
        // their pages where open is given and the sampler has one, and the open demo's layers where given
        private Region intro(Consumer<SamplerPage> open, BooleanProperty layers) {
            var intro = new VBox();
            var preview = CatalogApps.introPreview(name);
            if (preview != null) {
                intro.getChildren().add(new ListGroup(null, preview));
            }
            var about = new Label(description);
            about.setWrapText(true);
            about.setPadding(preview == null ? new Insets(16) : new Insets(0, 16, 0, 16));
            var steps = new ListGroup("Try");
            for (Try step : tries) {
                var row = new ListItem(step.text());
                row.setLeading(step.icon().create());
                steps.getRows().add(row);
            }
            intro.getChildren().addAll(about, steps);
            if (layers != null) {
                intro.getChildren().add(new ListGroup(null, ListItem.toggle("Show layers", layers)));
            }
            if (!components.isEmpty()) {
                // one row each, with a chevron to the page that shows the component
                var built = new ListGroup("Built with");
                for (String component : components) {
                    String shows = componentPage(component);
                    built.getRows().add(open == null || shows == null ? new ListItem(component)
                            : ListItem.disclosure(component, () -> open.accept(all().stream()
                            .filter(page -> page.getName().equals(shows)).findFirst().orElseThrow())));
                }
                intro.getChildren().add(built);
            }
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
        private final List<Try> tries;
        private List<String> components = List.of();
        // null for a demo without native views
        private List<String> surfaces;
        // null for a page that is no demo
        private final Supplier<Shell> demo;

    }

    // A way out of a demo on iOS, which has no system back: a close button at the start of each tab's first page, or
    // pinned among its actions where the drawer's button is, so the overflow takes the others, and the look's menu and
    // the demo's intro behind an info button after its actions
    private static void closeButtons(Shell shell, Runnable close, Runnable info) {
        shell.currentPageProperty().addListener((obs, old, page) -> closeButton(page, close, info));
        closeButton(shell.getCurrentPage(), close, info);
    }

    private static void closeButton(Page page, Runnable close, Runnable info) {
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
        if (navigation == null) {
            bar.setNavigation(button);
        } else {
            TopAppBar.setPinned(button, true);
            bar.getActions().add(button);
        }
        var about = new IconButton(Icons.INFO, info);
        about.getStyleClass().add(INFO);
        bar.getActions().addAll(LookMenu.create(), about);
    }

    /**
     * Shows the intro of the demo that the node is in, from a button of a demo whose top bar is hidden
     */
    public static void showInfo(Node from) {
        for (Node node = from; node != null; node = node.getParent()) {
            if (node.getProperties().get(SHOW_INFO) instanceof Runnable info) {
                info.run();
                return;
            }
        }
    }

    // one step to try in a demo
    record Try(Icon icon, String text) {
    }

    // the component's page in the sampler, null for a component that has none
    private static String componentPage(String component) {
        return switch (component) {
            case "Button", "IconButton", "FloatingActionButton" -> "Buttons";
            case "FormField", "OneTimeCodeField", "SearchBar" -> "Text fields";
            case "SegmentedControl", "ChipGroup" -> "Selection";
            case "Spinner" -> "Pickers";
            case "Slider", "Joystick" -> "Sliders and joysticks";
            case "MenuButton" -> "Menus";
            case "ListGroup", "SwipeRow", "PullToRefresh" -> "Lists";
            case "Avatar", "Tag" -> "Avatars and tags";
            case "Card" -> "Cards and sections";
            case "PhotoViewer", "ImageRegion" -> "Photos";
            case "ProgressBar", "EmptyState" -> "Progress and empty states";
            case "BottomSheet", "Snackbar" -> "Dialogs and snackbars";
            default -> null;
        };
    }

    // what a demo opens over itself as it shows, e.g. its drawer
    static Shell opening(Shell shell, Runnable opened) {
        shell.getProperties().put(OPENED, opened);
        return shell;
    }

    /**
     * Group by group, the checks last: fixtures for one behavior each, which the tests and the device scripts open
     */
    public static List<SamplerPage> all() {
        var pages = new ArrayList<>(List.of(
                new SamplerPage(CONTROLS, "Buttons", "Buttons, toggles, icon buttons, FAB", ButtonsPage::create),
                new SamplerPage(CONTROLS, "Text fields", "Fields, search, forms, input masks", TextFieldsPage::create),
                new SamplerPage(CONTROLS, "Selection", "Check box, switch, segments, chips", SelectionPage::create),
                new SamplerPage(CONTROLS, "Pickers", "Combo box, spinner, wheels, colors", PickersPage::create),
                new SamplerPage(CONTROLS, "Date and time", "Time and date pickers, calendar", DateAndTimePage::create),
                new SamplerPage(CONTROLS, "Sliders and joysticks", "Sliders, range slider, joysticks", SlidersPage::create),
                new SamplerPage(CONTROLS, "Menus", "Menu button and context menu", MenusPage::create),
                new SamplerPage(CONTENT, "Lists", "Rows, sections, swipe, reorder", ListsPage::create),
                new SamplerPage(CONTENT, "Tables and trees", "Table view and tree view", TablesAndTreesPage::create),
                new SamplerPage(CONTENT, "Avatars and tags", "Avatars, avatar group, status tags", AvatarsPage::create),
                new SamplerPage(CONTENT, "Cards and sections", "Cards, titled panes, accordion", CardsPage::create),
                new SamplerPage(CONTENT, "Carousels", "Carousels, pager, page indicator", CarouselsPage::create),
                new SamplerPage(CONTENT, "Photos", "Thumbnails and a zoomable viewer", PhotosPage::create),
                new SamplerPage(CONTENT, "Progress and empty states", "Progress, skeletons, empty states", ProgressPage::create),
                new SamplerPage(NAVIGATION, "Tabs and pages", "Tab bar, pushed pages, large title", TabsAndPagesPage::create,
                        "Tap a robot, then swipe back from the left edge",
                        "Scroll Modules: each robot's header stays on top",
                        "Scroll Logs: the title moves up into the bar"),
                new SamplerPage(NAVIGATION, "Top app bars", "Titles, actions, selection mode", TopAppBarsPage::create),
                new SamplerPage(NAVIGATION, "Drawer and rail", "Drawer, side sheet, rail on tablets",
                        DrawerAndRailPage::create, TABLET_WIDTH,
                        "Pick Logs in the drawer, then open it again by its menu button or a swipe from the start edge",
                        "Filters opens a side sheet from the end edge",
                        "On a tablet, Android shows the destinations on Material's rail with the FAB on top"),
                new SamplerPage(DIALOGS, "Dialogs and snackbars", "Alerts, dialogs, tooltip, snackbar",
                        DialogsPage::create),
                new SamplerPage(DIALOGS, "Sheets and popovers", "Bottom sheets, detents, popover",
                        SheetsAndPopoversPage::create, TABLET_WIDTH,
                        "Filters opens a popover that points at it on a tablet, a bottom sheet on a phone",
                        "Sheet with two detents opens a sheet halfway, drag it up for the whole list",
                        "Drag Nearby modules up from the bottom of the page and back down"),
                new SamplerPage(STYLES, "Color", "The theme's colors by role", ColorPage::create),
                new SamplerPage(STYLES, "Typography", "The platform's text styles", TypographyPage::create),
                new SamplerPage(STYLES, "Icons", "The built-in icons by name", IconsPage::create),
                new SamplerPage(DEMOS, "Chat", "Bubbles, a photo, typing and receipts", ChatPage::create,
                        new Try(Icons.SEND, "Send a message: it is delivered and read, then Support types an answer"),
                        new Try(Icons.IMAGE, "Tap the photo for the viewer"),
                        new Try(Icons.EMOJI, "Add and the camera send a photo, the emoji button types a thumbs up"),
                        new Try(Icons.ARROW_CIRCLE_UP, "Scroll up, then send: the list goes back to the newest message"))
                        .builtWith("Avatar", "IconButton", "PhotoViewer", "ScrollingListViewSkin"),
                new SamplerPage(DEMOS, "Swipe Lists", "Search, filters, swipe rows, pull to refresh", AlertsApp::create,
                        new Try(Icons.DONE_ALL, "Swipe a row for Done and Mute, Undo brings it back"),
                        new Try(Icons.REFRESH, "Pull down for a new alert"),
                        new Try(Icons.SEARCH, "Search a robot, or filter by Unread and Faults"))
                        .builtWith("SearchBar", "SegmentedControl", "ListGroup", "SwipeRow", "PullToRefresh", "Avatar",
                                "EmptyState", "Snackbar"),
                new SamplerPage(DEMOS, "Photo Viewer", "Albums of square thumbnails, the photo viewer", GalleryPage::create,
                        new Try(Icons.IMAGE, "Tap a picture for the viewer, swipe for the next"),
                        new Try(Icons.ZOOM, "Pinch or double tap zooms, drag down closes"),
                        new Try(Icons.FOLDER, "All shows every picture in one grid"))
                        .builtWith("SegmentedControl", "ImageRegion", "PhotoViewer", "IconButton"),
                new SamplerPage(DEMOS, "Cards & Sheets", "Chips, cards in a grid, a product sheet", ShopPage::create,
                        new Try(Icons.FOLDER, "Pick a collection, then a product"),
                        new Try(Icons.SEND, "Choose a variant and a quantity and request a quote"))
                        .builtWith("ChipGroup", "Card", "ImageRegion", "BottomSheet", "Spinner", "Snackbar"),
                new SamplerPage(DEMOS, "Sign-in Flow", "Email, a one-time code, the keyboard", SignInApp::create,
                        new Try(Icons.KEYBOARD, "Continue is enabled once the email looks like one"),
                        new Try(Icons.CHECK, "000000 signs in, any other code shows the error"),
                        new Try(Icons.SCHEDULE, "Wait for the countdown, then send the code again"))
                        .builtWith("FormField", "OneTimeCodeField", "Button", "ProgressBar", "EmptyState", "Snackbar"),
                new SamplerPage(DEMOS, "Native Maps", "JavaFX cards over the platform's map", MapsApp::create,
                        new Try(Icons.INFO, "The map is the platform's own, the search and the cards over it are JavaFX"),
                        new Try(Icons.IMAGE, "The layers button shows the map as Standard, Satellite or Hybrid"),
                        new Try(Icons.HOME, "The button at the bottom moves the map back to the office"))
                        .builtWith("NativeView", "SearchBar", "Card", "MenuButton", "IconButton", "Snackbar")
                        .layers("maps-search", "maps-button"),
                new SamplerPage(DEMOS, "Native Camera", "Joysticks over a camera picture, landscape", TeleopApp::create,
                        new Try(Icons.CAMERA, "Hold the left joystick to drive, the right one pans the camera"),
                        new Try(Icons.SWAP_VERT, "Mast routes the left joystick to the mast"),
                        new Try(Icons.STOP, "STOP holds both joysticks until Resume"))
                        .builtWith("Joystick", "SegmentedControl", "NativeView", "IconButton", "Snackbar")
                        .layers("teleop-surface"),
                new SamplerPage(DEMOS, "Live Charts", "Live PID tuning on a chart", PidPage::create,
                        new Try(Icons.PLAY, "Run starts the simulation, Stop or leaving the page ends it"),
                        new Try(Icons.SETTINGS, "Raise Kp, then Kd, and watch the overshoot"),
                        new Try(Icons.SWAP_VERT, "Turn off Auto flip and drag the setpoint"))
                        .builtWith("Slider", "SegmentedControl", "ListGroup", "FloatingActionButton"),
                new SamplerPage(DEMOS, "3D Viewer", "An actuator to turn, move and zoom", Viewer3dApp::create,
                        new Try(Icons.REFRESH, "One finger turns it, two fingers move it"),
                        new Try(Icons.ZOOM, "Pinch or the wheel zooms"),
                        new Try(Icons.HOME, "Double tap or the home button goes back"))
                        .builtWith("IconButton", "Tag"),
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
                new SamplerPage(CHECKS, "Dialog layouts", "Long actions and sign-in fields in dialogs", DialogsPage::dialogLayouts),
                new SamplerPage(CHECKS, "Stacked overlays", "Sheets, dialog and popover over each other", DialogsPage::stackedOverlays,
                        "The sheet opens an alert and a snackbar over itself",
                        "Focus a field in the sheet, the dialog or the side sheet: each stays above the keyboard",
                        "Back closes the overlay that was shown last",
                        "The popover is a sheet on a phone"),
                new SamplerPage(CHECKS, "Keyboard pan", "Fields under the keyboard on a fixed page", KeyboardPage::keyboardPan,
                        "Focus Note: Android pans the page up bars and all, iOS leaves it under the keyboard",
                        "Sheet and Dialog over the focused field give it the focus back, on Android without the keyboard"),
                new SamplerPage(CHECKS, "Popover compact", "Popover as a sheet at phone width", SheetsAndPopoversPage::popoverCompact,
                        "The popover opens with the demo as a bottom sheet"),
                new SamplerPage(CHECKS, "Medium title scrolled", "Medium title scrolled into the bar", ShellNavigationPage::mediumTitleScrolled,
                        "The title shows in the bar, scrolling up brings the medium title back"),
                new SamplerPage(CHECKS, "Tab bar list", "List view under the tab bar", ShellNavigationPage::tabBarList,
                        "The rows run on under the tab bar, under iOS's floating capsule"),
                new SamplerPage(CHECKS, "Shell navigation", "Push, action sheets, tab bar, bars, search", ShellNavigationPage::create,
                        "Push a page and go back by its button, the swipe from the left edge on iOS or back on Android",
                        "Actions in the bar: a popover below it on iOS, a sheet on Android",
                        "Back with an action sheet open closes the sheet first",
                        "A tap on the selected tab goes back to its first page",
                        "Scroll the second tab: each section's header pins at the top until the next pushes it up",
                        "Minimize the tab bar and scroll the second tab: iOS shrinks it to one tab, Android hides it",
                        "Scroll the large title up into the bar",
                        "The extended FAB over Android's tab bar, a titled item in iOS's top bar",
                        "Focus Note at the end of the large title's list, the keyboard lifts it",
                        "Push the page with a bottom app bar, whose FAB's action joins the toolbar on iOS",
                        "Push the page whose bar enters always and scroll it: its bar leaves and comes back on Android",
                        "Push the page with a search bar and tap it: a full screen search on Android, UISearchController on iOS",
                        "Type to filter the modules, the scopes narrow them",
                        "Back or Cancel ends the search before the page",
                        "Close, or back on the first tab, leaves the demo"),
                new SamplerPage(CHECKS, "Orientation lock", "Landscape pages, screen on, a portrait cover",
                        OrientationLockPage::create,
                        "The demo turns to landscape and stays there as its pages push each other",
                        "The second page keeps the screen on, back from it lets the screen dim again",
                        "The portrait cover turns the phone to portrait, closing it turns back to landscape",
                        "Close leaves the demo, and the sampler turns as the phone is held again"),
                new SamplerPage(CHECKS, "Text rendering", "Font sizes, weights, scripts and emoji", TextRenderingPage::create),
                new SamplerPage(CHECKS, "Input masks", "Card number, IBAN and phone masks", TextFieldsPage::inputMasks),
                new SamplerPage(CHECKS, "Edit menu", "Text field and a tall text area", TextFieldsPage::editMenu),
                new SamplerPage(CHECKS, "Screen reader", "Button, switch, text field and list view", ScreenReaderPage::create),
                new SamplerPage(CHECKS, "Open search view", "Search view open with a query", ShellNavigationPage::openSearchView,
                        "The search opens with the demo, with a query"),
                new SamplerPage(CHECKS, "Scroll panes", "Sticky lines and a sideways strip", ListVariantsPage::scrolling),
                new SamplerPage(CHECKS, "Focus and keyboard", "A dialog and tabs beside a focused field", KeyboardPage::focusAndKeyboard),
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

    // A dialog of the page's button shows on the sampler's root, where it would stay over the page that comes next.
    // Until the page or the dialog goes.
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
                    dialog.cancel();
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
        for (String[] log : new String[][]{{"Arm, pick and place", "Today 14:02, 3 min"}, {"Mobile base, hallway", "Today 11:40, 12 min"},
                {"Arm, calibration", "Yesterday 16:15, 1 min"}, {"Gripper, grip force", "Yesterday 09:30, 5 min"},
                {"Arm, pick and place", "Tuesday 15:20, 4 min"}, {"Mobile base, docking", "Tuesday 10:05, 2 min"},
                {"Arm, step response", "Monday 17:45, 1 min"}, {"Gripper, slip test", "Monday 13:10, 6 min"},
                {"Mobile base, hallway", "Monday 09:00, 15 min"}, {"Arm, calibration", "Nov 6, 1 min"},
                {"Arm, pick and place", "Nov 5, 8 min"}, {"Gripper, grip force", "Nov 5, 4 min"},
                {"Mobile base, docking", "Nov 4, 3 min"}, {"Arm, trajectory", "Nov 3, 2 min"},
                {"Mobile base, hallway", "Nov 3, 11 min"}, {"Gripper, slip test", "Oct 31, 5 min"},
                {"Arm, calibration", "Oct 30, 1 min"}, {"Arm, step response", "Oct 29, 1 min"}}) {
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

    // list rows reach the page's sides, they bring the side inset themselves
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

    static FilterChip chip(String text, boolean selected) {
        var chip = new FilterChip(text);
        chip.setSelected(selected);
        return chip;
    }

    static final String CONTROLS = "Controls";
    static final String CONTENT = "Lists and content";
    static final String NAVIGATION = "Navigation";
    static final String DIALOGS = "Dialogs and sheets";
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

    // the demo's robots: name, family and firmware, status
    static final String[][] ROSTER = {
            {"Arm", "T8-9 and T5-4, firmware 2.4.1", "Connected"},
            {"Gripper", "T5-1, firmware 2.4.1", "Connected"},
            {"Mobile base", "R8-16, firmware 2.3.0", "Not responding"}};

    // the roster's robots and their modules
    static final String[][] ROBOT_MODULES = {
            {"Arm", "Arm base", "Shoulder", "Elbow", "Wrist 1", "Wrist 2", "Wrist 3"},
            {"Gripper", "Gripper", "Gripper camera"},
            {"Mobile base", "Wheel front left", "Wheel front right", "Wheel rear left", "Wheel rear right", "Camera mast", "Lift"}};

    // a module's housing with its output, a stack of groups and a log's lines, in the 24x24 box and stroke of the
    // built-in icons
    static final Icon MODULE = Icon.ofPath("module", "Modules",
            "M5.5 7h13a2.5 2.5 0 0 1 2.5 2.5v9a2.5 2.5 0 0 1 -2.5 2.5h-13a2.5 2.5 0 0 1 -2.5 -2.5v-9a2.5 2.5 0 0 1 2.5 -2.5z"
                    + "M9 7V4h6v3M12 15a1.5 1.5 0 1 1 0-3 1.5 1.5 0 0 1 0 3z");
    static final Icon GROUPS = Icon.ofPath("groups", "Groups",
            "M4 13h7v7H4zM13 13h7v7h-7zM8.5 4h7v7h-7z");
    static final Icon LOGS = Icon.ofPath("logs", "Logs",
            "M5.5 3h8l5 5v13h-13zM13.5 3v5h5M9 11.5h6M9 15h6M9 18.5h3");

    // the rows of the shells' pages
    private static final String[] MODULES = {"Arm", "Gripper", "Mobile base", "Camera", "Shoulder", "Elbow", "Wrist", "I/O board"};

    private SamplerPages() {
    }

}
