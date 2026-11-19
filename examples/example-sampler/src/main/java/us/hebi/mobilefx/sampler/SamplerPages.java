package us.hebi.mobilefx.sampler;

import javafx.animation.Animation;
import javafx.animation.PauseTransition;
import javafx.beans.InvalidationListener;
import javafx.beans.Observable;
import javafx.beans.binding.Bindings;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.beans.property.SimpleObjectProperty;
import javafx.beans.value.ObservableValue;
import javafx.collections.FXCollections;
import javafx.geometry.Insets;
import javafx.geometry.Orientation;
import javafx.geometry.Pos;
import javafx.geometry.VPos;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Accordion;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.CheckBox;
import javafx.scene.control.CheckMenuItem;
import javafx.scene.control.ChoiceBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Dialog;
import javafx.scene.control.DialogPane;
import javafx.scene.control.Hyperlink;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.Menu;
import javafx.scene.control.MenuButton;
import javafx.scene.control.MenuItem;
import javafx.scene.control.PasswordField;
import javafx.scene.control.ProgressBar;
import javafx.scene.control.ProgressIndicator;
import javafx.scene.control.RadioButton;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.SelectionMode;
import javafx.scene.control.SeparatorMenuItem;
import javafx.scene.control.Slider;
import javafx.scene.control.Spinner;
import javafx.scene.control.SplitMenuButton;
import javafx.scene.control.Tab;
import javafx.scene.control.TabPane;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.control.TitledPane;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.ToggleGroup;
import javafx.scene.control.Tooltip;
import javafx.scene.control.TreeItem;
import javafx.scene.control.TreeView;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.text.Text;
import javafx.util.Duration;
import us.hebi.mobilefx.controls.ActionSheet;
import us.hebi.mobilefx.controls.ActionStyle;
import us.hebi.mobilefx.controls.AssistChip;
import us.hebi.mobilefx.controls.Avatar;
import us.hebi.mobilefx.controls.AvatarGroup;
import us.hebi.mobilefx.controls.BottomAppBar;
import us.hebi.mobilefx.controls.BottomSheet;
import us.hebi.mobilefx.controls.CalendarView;
import us.hebi.mobilefx.controls.Card;
import us.hebi.mobilefx.controls.Carousel;
import us.hebi.mobilefx.controls.ChipGroup;
import us.hebi.mobilefx.controls.ColorGrid;
import us.hebi.mobilefx.controls.DatePickerDialog;
import us.hebi.mobilefx.controls.EmptyState;
import us.hebi.mobilefx.controls.FilterChip;
import us.hebi.mobilefx.controls.FloatingActionButton;
import us.hebi.mobilefx.controls.FormField;
import us.hebi.mobilefx.controls.Gestures;
import us.hebi.mobilefx.controls.Icon;
import us.hebi.mobilefx.controls.IconButton;
import us.hebi.mobilefx.controls.Icons;
import us.hebi.mobilefx.controls.ImageRegion;
import us.hebi.mobilefx.controls.InputChip;
import us.hebi.mobilefx.controls.InputMasks;
import us.hebi.mobilefx.controls.InputTraits;
import us.hebi.mobilefx.controls.Joystick;
import us.hebi.mobilefx.controls.ListGroup;
import us.hebi.mobilefx.controls.ListItem;
import us.hebi.mobilefx.controls.ListItemCell;
import us.hebi.mobilefx.controls.ListReorder;
import us.hebi.mobilefx.controls.ListSection;
import us.hebi.mobilefx.controls.MenuChip;
import us.hebi.mobilefx.controls.Menus;
import us.hebi.mobilefx.controls.MobileRoot;
import us.hebi.mobilefx.controls.NavigationDrawer;
import us.hebi.mobilefx.controls.Nodes;
import us.hebi.mobilefx.controls.OneTimeCodeField;
import us.hebi.mobilefx.controls.Page;
import us.hebi.mobilefx.controls.PageIndicator;
import us.hebi.mobilefx.controls.Pager;
import us.hebi.mobilefx.controls.PhotoViewer;
import us.hebi.mobilefx.controls.Popover;
import us.hebi.mobilefx.controls.PullToRefresh;
import us.hebi.mobilefx.controls.RangeSlider;
import us.hebi.mobilefx.controls.SceneDialog;
import us.hebi.mobilefx.controls.ScreenOrientation;
import us.hebi.mobilefx.controls.Scrolling;
import us.hebi.mobilefx.controls.ScrollingListViewSkin;
import us.hebi.mobilefx.controls.SearchBar;
import us.hebi.mobilefx.controls.SectionIndex;
import us.hebi.mobilefx.controls.SegmentedControl;
import us.hebi.mobilefx.controls.Shell;
import us.hebi.mobilefx.controls.SideSheet;
import us.hebi.mobilefx.controls.Skeleton;
import us.hebi.mobilefx.controls.Snackbar;
import us.hebi.mobilefx.controls.Styles;
import us.hebi.mobilefx.controls.SwipeRow;
import us.hebi.mobilefx.controls.Switch;
import us.hebi.mobilefx.controls.Tag;
import us.hebi.mobilefx.controls.TextRole;
import us.hebi.mobilefx.controls.TimePicker;
import us.hebi.mobilefx.controls.TimePickerDialog;
import us.hebi.mobilefx.controls.TopAppBar;
import us.hebi.mobilefx.controls.WheelDatePicker;
import us.hebi.mobilefx.controls.WheelPicker;
import us.hebi.mobilefx.sampler.apps.alerts.AlertsApp;
import us.hebi.mobilefx.sampler.apps.shop.ShopPage;
import us.hebi.mobilefx.sampler.apps.signin.SignInApp;
import us.hebi.mobilefx.sampler.apps.gallery.GalleryPage;
import us.hebi.mobilefx.sampler.apps.pid.PidPage;
import us.hebi.mobilefx.sampler.apps.maps.MapsApp;
import us.hebi.mobilefx.sampler.apps.teleop.TeleopApp;
import us.hebi.mobilefx.sampler.apps.viewer3d.Viewer3dApp;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.time.format.FormatStyle;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Base64;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.stream.IntStream;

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
    private static Shell opening(Shell shell, Runnable opened) {
        shell.getProperties().put(OPENED, opened);
        return shell;
    }

    /**
     * Group by group, the checks last: fixtures for one behavior each, which the tests and the device scripts open
     */
    public static List<SamplerPage> all() {
        var pages = new ArrayList<>(List.of(
                new SamplerPage(CONTROLS, "Buttons", "Buttons, toggles, icon buttons, FAB", SamplerPages::buttons),
                new SamplerPage(CONTROLS, "Text fields", "Fields, search, forms, input masks",
                        () -> joined(new ListSection("Text fields"), textInput(), new ListSection("Forms"), forms())),
                new SamplerPage(CONTROLS, "Selection", "Check box, switch, segments, chips", SamplerPages::selection),
                new SamplerPage(CONTROLS, "Pickers", "Combo box, spinner, wheels, colors", SamplerPages::pickers),
                new SamplerPage(CONTROLS, "Date and time", "Time and date pickers, calendar",
                        () -> joined(new ListSection("Date and time"), dateAndTime(), new ListSection("Calendar"), calendar())),
                new SamplerPage(CONTROLS, "Sliders and joysticks", "Sliders, range slider, joysticks",
                        () -> joined(new ListSection("Sliders"), sliders(), new ListSection("Joystick"), joysticks())),
                new SamplerPage(CONTROLS, "Menus", "Menu button and context menu",
                        () -> joined(new ListSection("Menus"), menus(), new ListSection("Context menu"), contextMenu())),
                new SamplerPage(CONTENT, "Lists", "Rows, sections, swipe, reorder",
                        () -> refreshing(joined(sticky("Rows with tags"), statusRows(), sticky("Disclosure and switch"),
                                connectionRows(), sticky("Checkmarks"), unitRows(), sticky("Swipe and reorder"), swipeAndReorder(),
                                sticky("Index"), sectionIndex()))),
                new SamplerPage(CONTENT, "Tables and trees", "Table view and tree view", SamplerPages::tablesAndTrees),
                new SamplerPage(CONTENT, "Avatars and tags", "Avatars, avatar group, status tags",
                        () -> joined(new ListSection("Avatars"), avatars(), new ListSection("Tags in rows"), tagRows())),
                new SamplerPage(CONTENT, "Cards and sections", "Cards, titled panes, accordion",
                        () -> joined(new ListSection("Cards"), cards(), new ListSection("Sections"), sections())),
                new SamplerPage(CONTENT, "Carousels", "Carousels, pager, page indicator", SamplerPages::carousels),
                new SamplerPage(CONTENT, "Photos", "Thumbnails and a zoomable viewer", SamplerPages::photoViewer),
                new SamplerPage(CONTENT, "Progress and empty states", "Progress, skeletons, empty states",
                        () -> joined(new ListSection("Progress"), progress(), new ListSection("Placeholders"), placeholders())),
                new SamplerPage(NAVIGATION, "Tabs and pages", "Tab bar, pushed pages, large title", SamplerPages::tabsAndPages,
                        "Tap a robot, then swipe back from the left edge",
                        "Scroll Modules: each robot's header stays on top",
                        "Scroll Logs: the title moves up into the bar"),
                new SamplerPage(NAVIGATION, "Top app bars", "Titles, actions, selection mode", TopAppBarsPage::create),
                new SamplerPage(NAVIGATION, "Drawer and rail", "Drawer, side sheet, rail on tablets",
                        SamplerPages::drawerAndRail, TABLET_WIDTH,
                        "Pick Logs in the drawer, then open it again by its menu button or a swipe from the start edge",
                        "Filters opens a side sheet from the end edge",
                        "On a tablet, Android shows the destinations on Material's rail with the FAB on top"),
                new SamplerPage(DIALOGS, "Dialogs and snackbars", "Alerts, dialogs, tooltip, snackbar",
                        () -> joined(new ListSection("Dialogs"), overlays(), new ListSection("Sheets"), sheets(),
                                new ListSection("Snackbars"), snackbars(), new ListSection("Custom content in a sheet"), sheetContent())),
                new SamplerPage(DIALOGS, "Sheets and popovers", "Bottom sheets, detents, popover",
                        SamplerPages::sheetsAndPopovers, TABLET_WIDTH,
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
                new SamplerPage(CHECKS, "Open choice box", "Choice box with its menu open", SamplerPages::openChoiceBox),
                new SamplerPage(CHECKS, "Open menu button", "Menu button with its menu open", SamplerPages::openMenuButton),
                new SamplerPage(CHECKS, "Open combo box", "Combo box with its list open", SamplerPages::openComboBox),
                new SamplerPage(CHECKS, "Picker variants", "Spinners at the maximum, typed and bare, a combo box prompt",
                        SamplerPages::pickerVariants),
                new SamplerPage(CHECKS, "Date and time pickers", "Calendar open, 24 hours, steps, ranges", SamplerPages::dateAndTimePickers),
                new SamplerPage(CHECKS, "Menus at the bottom", "Menus that open upward", SamplerPages::menusAtTheBottom),
                new SamplerPage(CHECKS, "Long menus", "Menus with 40 items that scroll", SamplerPages::longMenus),
                new SamplerPage(CHECKS, "List variants", "Selection, three lines, dividers, truncation, chat",
                        () -> joined(sticky("ListView"), listView(), sticky("ListView in sections"), sectionedList(),
                                sticky("List items"), listItemVariants(), sticky("ListView of ListItems"), listItemList(),
                                sticky("Chat list"), chatList(), sticky("Index"), indexFixture())),
                new SamplerPage(CHECKS, "Long list","A list view of 200 rows", SamplerPages::longList),
                new SamplerPage(CHECKS, "Dialog layouts", "Long actions and sign-in fields in dialogs", SamplerPages::dialogLayouts),
                new SamplerPage(CHECKS, "Stacked overlays", "Sheets, dialog and popover over each other", SamplerPages::stackedOverlays,
                        "The sheet opens an alert and a snackbar over itself",
                        "Focus a field in the sheet, the dialog or the side sheet: each stays above the keyboard",
                        "Back closes the overlay that was shown last",
                        "The popover is a sheet on a phone"),
                new SamplerPage(CHECKS, "Keyboard pan", "Fields under the keyboard on a fixed page", SamplerPages::keyboardPan,
                        "Focus Note: Android pans the page up bars and all, iOS leaves it under the keyboard",
                        "Sheet and Dialog over the focused field give it the focus back, on Android without the keyboard"),
                new SamplerPage(CHECKS, "Popover compact", "Popover as a sheet at phone width", SamplerPages::popoverCompact,
                        "The popover opens with the demo as a bottom sheet"),
                new SamplerPage(CHECKS, "Medium title scrolled", "Medium title scrolled into the bar", SamplerPages::mediumTitleScrolled,
                        "The title shows in the bar, scrolling up brings the medium title back"),
                new SamplerPage(CHECKS, "Tab bar list", "List view under the tab bar", SamplerPages::tabBarList,
                        "The rows run on under the tab bar, under iOS's floating capsule"),
                new SamplerPage(CHECKS, "Shell navigation", "Push, action sheets, tab bar, bars, search", SamplerPages::shell,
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
                        SamplerPages::orientationLock,
                        "The demo turns to landscape and stays there as its pages push each other",
                        "The second page keeps the screen on, back from it lets the screen dim again",
                        "The portrait cover turns the phone to portrait, closing it turns back to landscape",
                        "Close leaves the demo, and the sampler turns as the phone is held again"),
                new SamplerPage(CHECKS, "Text rendering", "Font sizes, weights, scripts and emoji", SamplerPages::text),
                new SamplerPage(CHECKS, "Input masks", "Card number, IBAN and phone masks", SamplerPages::inputMasks),
                new SamplerPage(CHECKS, "Edit menu", "Text field and a tall text area", SamplerPages::editMenu),
                new SamplerPage(CHECKS, "Screen reader", "Button, switch, text field and list view", SamplerPages::screenReader),
                new SamplerPage(CHECKS, "Open search view", "Search view open with a query", SamplerPages::openSearchView,
                        "The search opens with the demo, with a query"),
                new SamplerPage(CHECKS, "Scroll panes", "Sticky lines and a sideways strip", SamplerPages::scrolling),
                new SamplerPage(CHECKS, "Focus and keyboard", "A dialog and tabs beside a focused field", SamplerPages::focusAndKeyboard),
                new SamplerPage(CHECKS, "Bars, rows and fields", "Title graphics, long rows, placeholders",
                        RowsAndFieldsPage::create)));
        if (FxmlPage.ON) {
            pages.add(new SamplerPage(CHECKS, "FXML", "Controls loaded from an FXML file", FxmlPage::create));
        }
        return List.copyOf(pages);
    }

    // the phone sampler's own scroll refreshes it when pulled at its top, the way an app's list page does on both platforms
    private static Region refreshing(Region page) {
        page.getProperties().put(PullToRefresh.class, Boolean.TRUE);
        return page;
    }

    /**
     * Whether the page wants a {@link PullToRefresh} on the scroll that shows it
     */
    static boolean refreshes(Region page) {
        return page.getProperties().containsKey(PullToRefresh.class);
    }

    // A chat's timeline whose rows stack from the end: new messages keep the end in view until a scroll leaves it, and
    // older ones that come in above leave the messages in view where they are
    private static Region chatList() {
        // the numbers of the newest and the oldest message
        int[] newest = {103};
        int[] oldest = {100};
        var list = new ListView<String>();
        list.setSelectionModel(null);
        list.setFocusModel(null);
        list.setCellFactory(view -> new ListItemCell<String>(ListItem::setTitle));
        var skin = new ScrollingListViewSkin<>(list);
        skin.setStackFromEnd(true);
        list.setSkin(skin);
        list.getItems().addAll(messages(oldest[0], newest[0]));
        var add = new Button("Add 3 new");
        add.setOnAction(event -> {
            list.getItems().addAll(messages(newest[0] + 1, newest[0] + 3));
            newest[0] += 3;
        });
        var load = new Button("Load 10 older");
        load.setOnAction(event -> {
            list.getItems().addAll(0, messages(oldest[0] - 10, oldest[0] - 1));
            oldest[0] -= 10;
        });
        list.setPrefHeight(280);
        return column(list, flow(add, load));
    }

    // the messages of the numbers, short and long ones in turn
    private static List<String> messages(int from, int to) {
        var messages = new ArrayList<String>();
        for (int n = from; n <= to; n++) {
            messages.add(CHAT[Math.floorMod(n * 7, CHAT.length)]);
        }
        return messages;
    }

    // the columns of several pages one below the other, each under a header of its former name, as one page
    private static Region joined(Node... sections) {
        var page = new VBox(sections);
        return page;
    }

    // a header of a joined page that pins at the top of the sampler's scroll until the next one pushes it up
    private static ListSection sticky(String text) {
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

    // each style by name, and the icon toggles' styles off and on
    private static Region buttons() {
        var defaultButton = new Button("Default");
        defaultButton.setDefaultButton(true);
        var accent = new Button("Accent");
        accent.getStyleClass().add(Styles.ACCENT);
        var success = new Button("Success");
        success.getStyleClass().add(Styles.SUCCESS);
        var destructive = new Button("Destructive");
        destructive.getStyleClass().add(Styles.DESTRUCTIVE);
        var flat = new Button("Flat");
        flat.getStyleClass().add(Styles.FLAT);
        var tonal = new Button("Tonal");
        tonal.getStyleClass().add(Styles.TONAL);
        var elevated = new Button("Elevated");
        elevated.getStyleClass().add(Styles.ELEVATED);
        var outlined = new Button("Outlined");
        outlined.getStyleClass().add("button-outlined");
        var toggle = new ToggleButton("Toggle");
        toggle.setSelected(true);
        var menu = new MenuButton("Menu", null, new MenuItem("One"), new MenuItem("Two"), new MenuItem("Three"));
        var split = new SplitMenuButton(new MenuItem("One"), new MenuItem("Two"));
        split.setText("Split");
        var small = new Button("Small");
        small.getStyleClass().addAll(Styles.ACCENT, Styles.SMALL);
        var regular = new Button("Regular");
        regular.getStyleClass().add(Styles.ACCENT);
        var large = new Button("Large");
        large.getStyleClass().addAll(Styles.ACCENT, Styles.LARGE);
        var page = new ArrayList<Node>(List.of(
                section("Button"), ListItem.control("Standard", new Button("Standard")), ListItem.control("Default", defaultButton),
                ListItem.control("Accent", accent), ListItem.control("Success", success), ListItem.control("Destructive", destructive),
                ListItem.control("Flat", flat),
                ListItem.control("Tonal", tonal), ListItem.control("Elevated", elevated), ListItem.control("Outlined", outlined),
                ListItem.control("Busy", busy("Submit")),
                section("Disabled"), flow(disabled(null, "Standard"), disabled(Styles.ACCENT, "Accent"),
                        disabled(Styles.SUCCESS, "Success"), disabled(Styles.DESTRUCTIVE, "Destructive"),
                        disabled(Styles.FLAT, "Flat"), disabled(Styles.TONAL, "Tonal"),
                        disabled(Styles.ELEVATED, "Elevated"), disabled("button-outlined", "Outlined")),
                section("ToggleButton, MenuButton, SplitMenuButton"), flow(toggle, new ToggleButton("Off"), menu, split),
                section("Sizes: small, regular, large"), flow(small, regular, large),
                section("Hyperlink"), flow(new Hyperlink("Link"), visited(new Hyperlink("Visited link"))),
                section("IconButton"), flow(new IconButton(Icons.REFRESH, () -> {
                })),
                section("IconButton toggles")));
        // off and on, in Compose's standard, filled, tonal and outlined looks
        for (String[] variant : new String[][]{{null, "Standard"}, {Styles.FILLED, "Filled"}, {Styles.TONAL, "Tonal"}, {Styles.OUTLINED, "Outlined"}}) {
            var pair = new HBox(8);
            for (boolean selected : new boolean[]{false, true}) {
                var button = new IconButton(Icons.VISIBILITY, () -> {
                });
                button.setToggle(true);
                button.setSelected(selected);
                if (variant[0] != null) {
                    button.getStyleClass().add(variant[0]);
                }
                pair.getChildren().add(button);
            }
            page.add(ListItem.control(variant[1], pair));
        }
        page.addAll(List.of(section("FloatingActionButton"),
                flow(fab(FloatingActionButton.Size.SMALL), fab(FloatingActionButton.Size.REGULAR), fab(FloatingActionButton.Size.MEDIUM),
                        fab(FloatingActionButton.Size.LARGE), new FloatingActionButton(Icons.ADD, "Action", () -> {
                        }))));
        return column(page.toArray(Node[]::new));
    }

    private static Button disabled(String style, String text) {
        var button = new Button(text);
        if (style != null) {
            button.getStyleClass().add(style);
        }
        button.setDisable(true);
        return button;
    }

    // UIButton's showsActivityIndicator: an indicator as the graphic for a few seconds after a tap, the title stays
    private static Button busy(String text) {
        var button = new Button(text);
        button.getStyleClass().add(Styles.ACCENT);
        var done = new PauseTransition(Duration.seconds(3));
        done.setOnFinished(event -> button.setGraphic(null));
        button.disableProperty().bind(done.statusProperty().isEqualTo(Animation.Status.RUNNING));
        button.setOnAction(event -> {
            button.setGraphic(new ProgressIndicator(ProgressIndicator.INDETERMINATE_PROGRESS));
            done.playFromStart();
        });
        return button;
    }

    private static FloatingActionButton fab(FloatingActionButton.Size size) {
        var fab = new FloatingActionButton(Icons.ADD, () -> {
        });
        fab.setSize(size);
        return fab;
    }

    private static Region textInput() {
        var prompt = new TextField();
        prompt.setPromptText("Prompt text");
        // with text, so Android's floating label sits on the outline
        var labeled = new TextField("Text");
        labeled.setPromptText("Label");
        var disabled = new TextField("Disabled");
        disabled.setDisable(true);
        var password = new PasswordField();
        password.setText("secret");
        var area = new TextArea("Text area\nwith two lines");
        area.setPrefRowCount(3);
        var query = new SearchBar();
        query.setText("Query");
        // last, so the rows above stay where the phone scripts find them
        var readOnly = new TextField("Read-only field");
        readOnly.setEditable(false);
        var readOnlyArea = new TextArea("Read-only text area\nwith three lines");
        readOnlyArea.setEditable(false);
        readOnlyArea.setPrefRowCount(3);
        // Compose's slots inside the outline, after the rows above too
        var search = new FormField("Search", "");
        search.setLeadingIcon(Icons.SEARCH);
        var clearable = new FormField("Clearable", "Text");
        var clear = new IconButton(Icons.CLOSE, () -> clearable.setText(""));
        Nodes.bindShown(clear, clearable.textProperty().isNotEmpty());
        clearable.setTrailing(clear);
        var price = new FormField("Prefix", "12.50");
        price.setPrefix("$");
        var weight = new FormField("Suffix", "3.5");
        weight.setSuffix("kg");
        var description = new FormField("With supporting text", "Arm");
        description.setSupporting("Supporting text");
        description.setMaxLength(20);
        var secret = FormField.secure();
        secret.setName("Password");
        secret.setText("secret");
        // after the rows above too
        var code = new OneTimeCodeField();
        code.setAccessibleText("Verification code");
        code.setOnComplete(event -> code.setInvalid(code.getCode().equals("000000")));
        var serial = new FormField("Pattern mask", "11870042");
        InputMasks.install(serial.getField(), InputMasks.pattern("####-####"));
        var phone = new FormField("Phone mask", "+41 79 123 45 67");
        InputMasks.install(phone.getField(), InputMasks.phone());
        // a form whose return key moves on to the next field, after the rows above too, with a name in words and a
        // login the system fills in
        var formName = new FormField("Name", "");
        InputTraits.setContentType(formName.getField(), InputTraits.ContentType.NAME);
        InputTraits.setCapitalization(formName.getField(), InputTraits.Capitalization.WORDS);
        InputTraits.setAutocorrect(formName.getField(), false);
        InputTraits.setReturnKey(formName.getField(), InputTraits.ReturnKey.NEXT);
        var formEmail = new FormField("Email", "");
        InputTraits.setKeyboard(formEmail.getField(), InputTraits.Keys.EMAIL);
        InputTraits.setReturnKey(formEmail.getField(), InputTraits.ReturnKey.NEXT);
        InputTraits.setContentType(formEmail.getField(), InputTraits.ContentType.USERNAME);
        var formPassword = FormField.secure();
        formPassword.setName("Password");
        InputTraits.setReturnKey(formPassword.getField(), InputTraits.ReturnKey.DONE);
        // a chat composer, after the rows above too
        var composer = new TextArea("Growing text area\nwith two lines");
        composer.setWrapText(true);
        composer.setPrefRowCount(1);
        InputTraits.setMaxRows(composer, 4);
        return column(
                section("TextField"), new TextField("Text"), prompt, labeled, disabled,
                section("PasswordField"), password,
                section("TextArea"), area,
                section("SearchBar"), new SearchBar(), query,
                section("Read only"), readOnly, readOnlyArea,
                section("FormField slots"), search, clearable, price, weight, description, secret,
                section("One-time code, 000000 is wrong"), code,
                section("InputMasks"), serial, phone,
                section("Return keys: Next, Next, Done"), formName, formEmail, formPassword,
                section("Growing TextArea"), composer);
    }

    // the masks of a payment's fields, a card number that switches to American Express' groups and an IBAN, and a phone
    private static Region inputMasks() {
        var card = new FormField("Card number", "");
        InputMasks.install(card.getField(), InputMasks.card());
        var iban = new FormField("IBAN", "DE89370400440532013000");
        InputMasks.install(iban.getField(), InputMasks.iban());
        var phone = new FormField("Phone", "+41 79 123 45 67");
        InputMasks.install(phone.getField(), InputMasks.phone());
        return column(section("InputMasks: card, IBAN, phone"), card, iban, phone);
    }

    private static Region selection() {
        var indeterminate = new CheckBox("Indeterminate");
        indeterminate.setAllowIndeterminate(true);
        indeterminate.setIndeterminate(true);
        var checked = new CheckBox("Checked");
        checked.setSelected(true);
        var radios = new ToggleGroup();
        var selected = new RadioButton("Selected");
        selected.setToggleGroup(radios);
        selected.setSelected(true);
        var unselected = new RadioButton("Unselected");
        unselected.setToggleGroup(radios);
        var toggles = new ToggleGroup();
        var selectedToggle = new ToggleButton("Selected");
        selectedToggle.setToggleGroup(toggles);
        selectedToggle.setSelected(true);
        var unselectedToggle = new ToggleButton("Unselected");
        unselectedToggle.setToggleGroup(toggles);
        var on = new Switch();
        on.setSelected(true);
        var segments = new SegmentedControl("Day", "Week", "Month");
        segments.setSelectedIndex(1);
        var ends = new SegmentedControl("First", "Last");
        ends.setSelectedIndex(0);
        var views = new SegmentedControl("Charts", "3D", "Video");
        views.setSelectionMode(SelectionMode.MULTIPLE);
        views.getSegments().get(0).setSelected(true);
        views.getSegments().get(2).setDisable(true);
        var modes = new SegmentedControl();
        modes.getSegments().addAll(new ToggleButton("Calendar", Icons.CALENDAR.create()), new ToggleButton("Clock", Icons.SCHEDULE.create()));
        modes.setSelectedIndex(0);
        var icons = new SegmentedControl(Icons.MENU, Icons.CALENDAR, Icons.SEARCH);
        icons.setSelectedIndex(0);
        var tabs = new TabPane(new Tab("First", tabText("The first tab")), new Tab("Second", tabText("The second tab")),
                new Tab("Third", tabText("The third tab")));
        tabs.setTabClosingPolicy(TabPane.TabClosingPolicy.UNAVAILABLE);
        var tokens = new FlowPane(8, 8);
        for (String text : List.of("Input chip", "Removable")) {
            tokens.getChildren().add(new InputChip(text, () -> tokens.getChildren().removeIf(chip -> chip instanceof InputChip input
                    && input.getText().equals(text))));
        }
        tokens.getChildren().add(new AssistChip(Icons.ADD, "Assist", () -> {}));
        // null for all, on from the start as in a filter
        var joints = new ChipGroup<>(Arrays.asList(null, "Base", "Elbow", "Wrist"),
                joint -> joint == null ? "All" : joint);
        // Compose's elevated chips on Android, the same capsules on iOS
        var elevated = new FlowPane(8, 8, chip("Selected", true), chip("Elevated", false), new AssistChip(Icons.REFRESH, "Assist", () -> {}));
        elevated.getChildren().forEach(chip -> chip.getStyleClass().add(Styles.ELEVATED));
        // Compose's filter chip with a drop-down menu, its text the chosen size
        var size = new MenuChip("Any size");
        for (String text : List.of("Small", "Medium", "Large")) {
            var item = new CheckMenuItem(text);
            item.setOnAction(event -> {
                size.getItems().stream().filter(other -> other != item).forEach(other -> ((CheckMenuItem) other).setSelected(false));
                size.setText(item.isSelected() ? text : "Any size");
            });
            size.getItems().add(item);
        }
        return column(
                section("CheckBox"), indeterminate, checked, new CheckBox("Unchecked"),
                section("RadioButton"), selected, unselected,
                section("ToggleButton in a group"), flow(selectedToggle, unselectedToggle),
                section("Switch"), ListItem.control("On", on), ListItem.control("Off", new Switch()),
                section("SegmentedControl"), segments, ends, views,
                section("SegmentedControl with icons"), modes, icons,
                section("TabPane"), tabs,
                section("FilterChip"), flow(chip("Selected", true), chip("Unselected", false), chip("Selected", true)),
                section("ChipGroup"), flow(joints.getChips().toArray(Node[]::new)),
                section("InputChip and AssistChip"), tokens,
                section("Elevated chips"), elevated,
                section("MenuChip"), flow(size));
    }

    // a tab's content, padded as a page's text
    private static Label tabText(String text) {
        var label = new Label(text);
        label.setPadding(new Insets(12, 0, 0, 0));
        return label;
    }

    // each slider under its value
    private static Region sliders() {
        var force = new Slider(0, 100, 75);
        force.setShowTickMarks(true);
        force.setMajorTickUnit(25);
        force.setSnapToTicks(true);
        var limits = new RangeSlider(-180, 180, -90, 120);
        var range = new ListItem("Range slider");
        range.setContent(limits);
        range.valueProperty().bind(Bindings.format("%.0f° to %.0f°", limits.lowProperty(), limits.highProperty()));
        return column(
                section("Slider"), ListItem.slider("Slider", new Slider(0, 100, 40), SamplerPages::percent),
                ListItem.slider("Slider with ticks", force, SamplerPages::percent),
                section("RangeSlider"), range,
                section("Vertical slider"), verticalSliders());
    }

    // three levels side by side, each above its value
    private static Region verticalSliders() {
        var levels = new HBox(32);
        levels.setPadding(new Insets(8, 16, 8, 16));
        for (var value : new double[]{30, 60, 85}) {
            var slider = new Slider(0, 100, value);
            slider.setOrientation(Orientation.VERTICAL);
            slider.setPrefHeight(180);
            var label = new Label();
            label.textProperty().bind(slider.valueProperty().map(v -> percent(v.doubleValue())));
            var level = new VBox(8, slider, label);
            level.setAlignment(Pos.CENTER);
            levels.getChildren().add(level);
        }
        return levels;
    }

    private static String percent(double value) {
        return String.format("%.0f %%", value);
    }

    // progress as far as it got, and a bar and ring that show while the switch is on
    private static Region progress() {
        var bar = new ProgressBar(0.4);
        bar.setMaxWidth(Double.MAX_VALUE);
        var indeterminateBar = new ProgressBar(ProgressBar.INDETERMINATE_PROGRESS);
        indeterminateBar.setMaxWidth(Double.MAX_VALUE);
        var indeterminateIndicator = new ProgressIndicator(ProgressIndicator.INDETERMINATE_PROGRESS);
        var running = briefly();
        for (Node node : new Node[]{indeterminateBar, indeterminateIndicator}) {
            Nodes.bindShown(node, running.selectedProperty());
        }
        var scanning = ListItem.control("Indeterminate", running);
        return column(
                section("ProgressBar"), reading("Determinate", "40 %"), bar, scanning, indeterminateBar,
                section("ProgressIndicator"), flow(new ProgressIndicator(0.6), indeterminateIndicator));
    }

    // a switch that turns itself off after a few seconds, for an animation that must not run at rest
    private static Switch briefly() {
        var toggle = new Switch();
        var off = new PauseTransition(Duration.seconds(5));
        off.setOnFinished(event -> toggle.setSelected(false));
        toggle.selectedProperty().addListener((obs, was, on) -> {
            if (on) {
                off.playFromStart();
            } else {
                off.stop();
            }
        });
        return toggle;
    }

    // two thumbs at once, as a robot is driven, and a stick that comes up under the thumb anywhere in a card
    private static Region joysticks() {
        var drive = new Joystick();
        var steer = new Joystick();
        steer.setAxis(Joystick.Axis.HORIZONTAL);
        var large = new Joystick();
        large.getStyleClass().add(Styles.LARGE);
        // the large one wraps below on a phone
        var sticks = new FlowPane(24, 16, withValues(drive), withValues(steer), withValues(large));
        sticks.setAlignment(Pos.CENTER);
        var anywhere = new Joystick();
        anywhere.setDynamic(true);
        anywhere.setPrefHeight(200);
        var hint = new Label("Drag anywhere");
        hint.getStyleClass().add(Styles.TEXT_MUTED);
        var area = new StackPane(hint, anywhere);
        area.getStyleClass().add("card");
        return column(
                section("Joystick, both axes, horizontal and large"), sticks,
                section("Joystick, dynamic in the card"), area, values(anywhere),
                section("Two joysticks over a view"), teleop());
    }

    // two thumbs over a view, held as a robot's deadman
    private static Region teleop() {
        var throttle = new Joystick();
        throttle.setAxis(Joystick.Axis.VERTICAL);
        var steer = new Joystick();
        steer.setAxis(Joystick.Axis.HORIZONTAL);
        var held = new Label();
        held.textProperty().bind(Bindings.when(throttle.activeProperty().or(steer.activeProperty()))
                .then("Active").otherwise("Joystick overlay"));
        StackPane.setAlignment(held, Pos.TOP_CENTER);
        StackPane.setAlignment(throttle, Pos.BOTTOM_LEFT);
        StackPane.setAlignment(steer, Pos.BOTTOM_RIGHT);
        var view = new StackPane(held, throttle, steer);
        view.setPadding(new Insets(16));
        view.setPrefHeight(220);
        view.setMinHeight(220);
        view.setStyle("-fx-background-color: -color-surface-container-highest; -fx-background-radius: 12px;");
        var speed = new Label();
        speed.textProperty().bind(Bindings.format("Throttle %.2f", throttle.yProperty()));
        var turn = new Label();
        turn.textProperty().bind(Bindings.format("Steer %.2f", steer.xProperty()));
        for (Label value : new Label[]{speed, turn}) {
            value.getStyleClass().addAll(TextRole.CAPTION_1.getStyleClass(), Styles.TEXT_MUTED);
        }
        var readout = new HBox(24, speed, turn);
        readout.setAlignment(Pos.CENTER);
        return new VBox(8, view, readout);
    }

    private static Node withValues(Joystick stick) {
        var column = new VBox(8, stick, values(stick));
        column.setAlignment(Pos.CENTER);
        return column;
    }

    private static Label values(Joystick stick) {
        var values = new Label();
        values.textProperty().bind(Bindings.format("x %.2f, y %.2f", stick.xProperty(), stick.yProperty()));
        values.getStyleClass().addAll(TextRole.CAPTION_1.getStyleClass(), Styles.TEXT_MUTED);
        return values;
    }

    // rows that load: the placeholders stand in for their text and icons while the switch is on
    private static Region placeholders() {
        var rows = new VBox();
        for (int i = 0; i < 3; i++) {
            var row = new ListItem();
            row.setTitle(ROSTER[i][0]);
            row.setSubtitle(ROSTER[i][1]);
            row.setLeading(Icons.CHECK.create());
            rows.getChildren().add(row);
        }
        var skeleton = new Skeleton(rows);
        var toggle = briefly();
        toggle.selectedProperty().bindBidirectional(skeleton.loadingProperty());
        var loading = ListItem.control("Loading", toggle);
        // UIKit's search state, and its loading state while the switch is on
        var search = EmptyState.search("Gripper");
        var spinner = EmptyState.loading();
        var state = new StackPane(search);
        var again = briefly();
        again.selectedProperty().addListener((obs, was, on) -> state.getChildren().setAll(on ? spinner : search));
        var searching = ListItem.control("Searching", again);
        var empty = new EmptyState(Icons.SCHEDULE, "No logs yet", "Nothing to show yet.");
        var retry = new Button("Try again");
        retry.getStyleClass().add(Styles.FLAT);
        retry.setOnAction(event -> System.out.println("sampler: try again"));
        var offline = new EmptyState(Icons.REFRESH, "Can't reach the robot", "Nothing to show yet.");
        offline.setAction(retry);
        return column(section("Skeleton"), loading, skeleton, section("Search without results"), searching, state,
                section("EmptyState"), empty, section("EmptyState with an action"), offline);
    }

    private static Region pickers() {
        var combo = new ComboBox<>(FXCollections.observableArrayList("Apple", "Banana", "Cherry"));
        combo.getSelectionModel().select(1);
        // a list longer than its ten visible rows, to drag
        var tall = new ComboBox<>(FXCollections.observableArrayList(IntStream.rangeClosed(1, 30).mapToObj(i -> "Item " + i).toList()));
        tall.getSelectionModel().select(3);
        var editable = new ComboBox<>(FXCollections.observableArrayList("Apple", "Banana", "Cherry"));
        editable.setEditable(true);
        editable.setValue("Banana");
        editable.getEditor().setPrefColumnCount(6);
        var choice = new ChoiceBox<>(FXCollections.observableArrayList("One", "Two", "Three"));
        choice.getSelectionModel().select(0);
        return column(
                section("ComboBox"), ListItem.control("ComboBox", combo), ListItem.control("Tall list", tall),
                ListItem.control("Editable", editable),
                section("ChoiceBox"), ListItem.control("ChoiceBox", choice),
                section("Spinner"), ListItem.control("Spinner", new Spinner<>(0, 10, 3)),
                section("WheelPicker"), wheels(),
                section("ColorGrid"), colors());
    }

    // the spinners at their limits and without a row, and a combo box that shows its prompt
    private static Region pickerVariants() {
        var editable = new ComboBox<>(FXCollections.observableArrayList("Apple", "Banana", "Cherry"));
        editable.setEditable(true);
        editable.setPromptText("Editable");
        var editableSpinner = new Spinner<Integer>(0, 10, 7);
        editableSpinner.setEditable(true);
        return column(
                section("ComboBox"), editable,
                section("Spinner"), ListItem.control("At the maximum", new Spinner<>(0, 10, 10)), ListItem.control("Typed", editableSpinner),
                new Spinner<Integer>(0, 10, 3));
    }

    // a form's row with the picker at its trailing edge
    private static Region dateAndTime() {
        var date = new SimpleObjectProperty<>(LocalDate.of(2026, 11, 3));
        var picked = new ListItem("Picked");
        picked.subtitleProperty().bind(date.map(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)::format));
        var pick = new Button("Pick a date");
        pick.setOnAction(event -> {
            var dialog = new DatePickerDialog(date.get());
            dialog.show(pick, result -> {
                if (result == ButtonType.OK) {
                    date.set(dialog.getValue());
                }
            });
            closeWithPage(pick, dialog);
        });
        return column(
                section("TimePicker, the locale's clock"), new TimePicker(LocalTime.of(9, 40)),
                section("WheelDatePicker"), new WheelDatePicker(LocalDate.of(2026, 10, 12)),
                section("DatePicker"), new DatePicker(LocalDate.of(2026, 12, 31)),
                section("DatePickerDialog"), pick, picked);
    }

    private static Region calendar() {
        return column(section("CalendarView"), new CalendarView(LocalDate.of(2026, 10, 14)));
    }

    // The variants of the pickers, and the DatePicker whose calendar the phone checks open whole on the screen, as the
    // snapshots do, first so that its calendar opens below it
    private static Region dateAndTimePickers() {
        var open = new DatePicker(LocalDate.of(2026, 10, 14));
        open.setId(OPEN);
        var clock24 = new TimePicker(LocalTime.of(21, 45));
        clock24.setUse24Hour(true);
        clock24.setMinuteStep(5);
        var range = new WheelDatePicker(LocalDate.of(2026, 10, 12));
        range.setMin(LocalDate.of(2026, 3, 15));
        range.setMax(LocalDate.of(2027, 2, 10));
        var clock12 = new TimePicker(LocalTime.of(11, 55));
        clock12.setUse24Hour(false);
        var date = new DatePicker();
        date.setValue(LocalDate.of(2026, 12, 31));
        // Compose's dialog of Android's TimePicker by itself, on both platforms
        var dial = new Button("Pick a time");
        dial.setOnAction(event -> {
            var dialog = new TimePickerDialog(LocalTime.of(21, 45));
            dialog.setUse24Hour(true);
            dialog.show(dial, result -> {
            });
            closeWithPage(dial, dialog);
        });
        var calendar = new CalendarView(LocalDate.of(2026, 10, 14));
        calendar.setMin(LocalDate.of(2024, 1, 1));
        calendar.setMax(LocalDate.of(2028, 12, 31));
        return column(
                section("DatePicker, its calendar"), open,
                section("TimePicker, 24 hours in steps of 5 minutes"), clock24,
                section("WheelDatePicker, Mar 15 to Feb 10 next year"), range,
                section("TimePicker, 12 hours"), clock12,
                section("DatePicker, a value set later"), date,
                section("TimePickerDialog, 24 hours"), dial,
                section("CalendarView, 2024 to 2028"), calendar);
    }

    private static Region cards() {
        return column(
                section("Card"), card("Filled", "The platform's card surface with the medium radius.", "Action", Card.Kind.FILLED),
                section("Card outlined"), card("Outlined", "On the page color with a border.", "Action", Card.Kind.OUTLINED),
                section("Card elevated"), card("Elevated", "Raised from the page by a shadow.", "Action", Card.Kind.ELEVATED));
    }

    private static Region carousels() {
        // last, so the carousels above stay where the phone scripts find them
        var paged = carousel(Carousel.Layout.HERO, 200);
        var pager = new Pager(robotPages(200));
        pager.getStylesheets().add(PAGER_PICTURES);
        return column(
                section("Carousel, multi-browse"), carousel(Carousel.Layout.MULTI_BROWSE, 160),
                section("Carousel, hero"), carousel(Carousel.Layout.HERO, 200),
                section("Carousel, uncontained"), carousel(Carousel.Layout.UNCONTAINED, 120),
                section("Carousel, hero, with a PageIndicator"), paged, new StackPane(new PageIndicator(paged)),
                section("Pager with a PageIndicator"), pager, new StackPane(new PageIndicator(pager)));
    }

    // a row with its menu at the end, a submenu and the destructive item last
    private static Region menus() {
        var disabled = new MenuItem("Disabled");
        disabled.setDisable(true);
        var sort = new Menu("Sort by", null, new MenuItem("Name"), new MenuItem("Date"), new MenuItem("Size"));
        var delete = new MenuItem("Delete");
        delete.getStyleClass().add(Styles.DESTRUCTIVE);
        var menu = new MenuButton(null, null, new MenuItem("Copy"), new MenuItem("Duplicate"), sort,
                disabled, new SeparatorMenuItem(), delete);
        menu.getStyleClass().add(Styles.BUTTON_ICON);
        Icons.bindOverflow(menu);
        var row = new ListItem("Row with a menu", "Trailing menu button");
        row.setTrailing(menu);
        var content = new VBox(row);
        return content;
    }

    // The snapshots show the popup of the node with the id open, which the sampler leaves to a tap
    private static Region openChoiceBox() {
        var choice = new ChoiceBox<>(FXCollections.observableArrayList("One", "Two", "Three", "Four"));
        choice.getSelectionModel().select(1);
        choice.setId(OPEN);
        return column(section("ChoiceBox, the second item selected"), choice);
    }

    private static Region openMenuButton() {
        var disabled = new MenuItem("Disabled");
        disabled.setDisable(true);
        var menu = new MenuButton("Menu", null, new MenuItem("Copy"), new MenuItem("Duplicate"),
                new SeparatorMenuItem(), new MenuItem("Rename"), disabled);
        menu.setId(OPEN);
        return column(section("MenuButton with a separator"), menu);
    }

    private static Region openComboBox() {
        var combo = new ComboBox<>(FXCollections.observableArrayList("Apple", "Banana", "Cherry", "Date"));
        combo.getSelectionModel().select(2);
        combo.setId(OPEN);
        return column(section("ComboBox, the third item selected"), combo);
    }

    // The three in the lower half of a phone's screen, where their menus have no room below and open upward.
    // The phone sampler shows the page from 223 pt below the top of an iPhone 14 Pro, the row's middle at 664 pt,
    // and from about 258 dp on a Galaxy S20, where the row wraps.
    private static Region menusAtTheBottom() {
        var menu = new MenuButton("Menu", null, new MenuItem("Copy"), new MenuItem("Duplicate"),
                new SeparatorMenuItem(), new MenuItem("Rename"));
        var choice = new ChoiceBox<>(FXCollections.observableArrayList("One", "Two", "Three", "Four"));
        choice.getSelectionModel().select(1);
        var combo = new ComboBox<>(FXCollections.observableArrayList("Apple", "Banana", "Cherry", "Date"));
        combo.getSelectionModel().select(2);
        var space = new Region();
        VBox.setVgrow(space, Priority.ALWAYS);
        var column = column(section("Menus that open upward"), space, flow(menu, choice, combo));
        column.setPrefHeight(LOW_PAGE_HEIGHT);
        return column;
    }

    // Menus taller than their room, which scroll
    private static Region longMenus() {
        var menu = new MenuButton("Menu");
        menu.getItems().setAll(IntStream.rangeClosed(1, 40).mapToObj(i -> new MenuItem("Item " + i)).toList());
        var choice = new ChoiceBox<>(FXCollections.observableArrayList(IntStream.rangeClosed(1, 40).mapToObj(i -> "Item " + i).toList()));
        choice.getSelectionModel().select(0);
        return column(section("MenuButton and ChoiceBox with 40 items"), flow(menu, choice));
    }

    // An app's ContextMenu, which shows in the scene: asked for by a long press or a right click on the first
    // button, which iOS lifts, on the second one with a preview of the app's, shown by the third one's action at its
    // left bottom corner
    private static Region contextMenu() {
        var delete = new MenuItem("Delete");
        delete.getStyleClass().add(Styles.DESTRUCTIVE);
        var menu = new ContextMenu(new MenuItem("Rename"), new MenuItem("Duplicate"), new SeparatorMenuItem(), delete);
        var held = new Button("Press and hold");
        held.setContextMenu(menu);
        var previewed = new Button("Press and hold for a preview");
        previewed.setContextMenu(menu);
        var name = TextRole.TITLE_3.label("Preview");
        var preview = new VBox(4, name, new Label("The preview that the app gives its menu"), new Label("A title and two lines"));
        preview.setPadding(new Insets(24));
        Menus.setPreview(previewed, preview);
        var shows = new Button("Show the menu");
        shows.setOnAction(event -> {
            var corner = shows.localToScene(0, shows.getHeight());
            Menus.show(menu, shows, corner.getX(), corner.getY());
        });
        return column(section("ContextMenu of a control"), held, previewed, section("ContextMenu, shown by the app"), shows);
    }

    private static Region listView() {
        var list = new ListView<>(FXCollections.observableArrayList("First", "Second", "Third", "Fourth", "Fifth"));
        // short enough that the strip below fits a phone below the sampler's bar, a finger on the list or the lines does not scroll the page
        list.setPrefHeight(152);
        list.getSelectionModel().select(1);
        return column(list);
    }

    private static Region scrolling() {
        var lines = new VBox();
        for (int i = 1; i <= 20; i++) {
            if (i % 10 == 1) {
                // pinned at the top while its lines scroll under it
                var header = new ListSection("Lines " + i + " to " + (i + 9));
                header.setSticky(true);
                lines.getChildren().add(header);
            }
            lines.getChildren().add(new Label("Line " + i));
        }
        var scroll = new ScrollPane(lines);
        scroll.setPrefHeight(112);
        var fullPage = TextRole.CAPTION_1.label("Sticky headers on a full page: the Tabs and pages demo's Second tab");
        fullPage.getStyleClass().add(Styles.TEXT_MUTED);
        fullPage.setWrapText(true);
        // wider than a phone, for the bar of a sideways scroll
        var strip = new HBox(8);
        for (int i = 1; i <= 12; i++) {
            strip.getChildren().add(new Button("Column " + i));
        }
        var sideways = new ScrollPane(strip);
        // with room for the desktop's bar below the buttons, which would scroll them up and down
        sideways.setPrefHeight(64);
        return column(section("ScrollPane"), scroll, fullPage, section("ScrollPane, sideways"), sideways);
    }

    // a ListView whose headers pin at the top while their rows scroll under them, as UITableView's plain style and
    // Compose's stickyHeader, also once their own rows are no longer cells
    private static Region sectionedList() {
        var sectioned = new ListView<Node>();
        for (String section : new String[]{"Actuators", "I/O boards", "Grippers", "Cameras"}) {
            var header = new ListSection(section);
            header.setSticky(true);
            sectioned.getItems().add(header);
            for (int i = 1; i <= 6; i++) {
                sectioned.getItems().add(new Label(section + " " + i));
            }
        }
        sectioned.setPrefHeight(152);
        return column(sectioned);
    }

    // a field above a dialog's button and a tab pane, which keep the focus and the keyboard through a tap on the button,
    // on a tab or on a tab's blank
    private static Region focusAndKeyboard() {
        var field = new TextField();
        field.setPromptText("Focus, then open the dialog");
        var dialog = new Button("Open a dialog");
        dialog.setOnAction(event -> closeWithPage(dialog, SceneDialog.confirm(dialog, "A dialog", "Over a focused field.",
                () -> System.out.println("sampler: confirmed"))));
        var tabsField = new TextField();
        tabsField.setPromptText("Focus, then tap a tab");
        var tabs = new TabPane(new Tab("First", new Label("The first tab")), new Tab("Second", new Label("The second tab")),
                new Tab("Third"));
        tabs.setTabClosingPolicy(TabPane.TabClosingPolicy.UNAVAILABLE);
        tabs.setPrefHeight(120);
        return column(section("Dialog over the keyboard"), field, dialog, section("Tabs beside a focused field"), tabsField, tabs);
    }

    // A fling of more than a second on a phone. As tall as the shells' pages, or as the viewport of the sampler's
    // scroll pane that shows it, which would cut a taller list at the end of a phone's screen.
    private static Region longList() {
        var list = new ListView<String>();
        for (int i = 1; i <= 200; i++) {
            list.getItems().add("Row " + i);
        }
        list.setPrefHeight(560);
        list.sceneProperty().addListener((obs, old, scene) -> {
            for (Node above = list.getParent(); above != null; above = above.getParent()) {
                if (above instanceof ScrollPane scroll) {
                    scroll.setFitToHeight(true);
                    return;
                }
            }
        });
        return list;
    }

    private static Region overlays() {
        var withTooltip = new Button("Hold for a tooltip");
        withTooltip.setTooltip(new Tooltip("A tooltip"));
        // the look of a tooltip and a dialog without their windows, so the snapshots show them, the dialog as
        // SceneDialog.confirm's destructive one
        var tooltip = new Label("A tooltip");
        tooltip.getStyleClass().add("tooltip");
        // JavaFX's DialogPane has no content bias, so a parent sizes it at prefHeight(-1), and outside a Dialog its
        // layoutChildren then grows it past its slot
        var pane = new DialogPane() {
            @Override
            public Orientation getContentBias() {
                return Orientation.HORIZONTAL;
            }
        };
        pane.setHeaderText("Delete item?");
        pane.setContentText("This cannot be undone.");
        var deleteType = new ButtonType("Delete", ButtonBar.ButtonData.OK_DONE);
        pane.getButtonTypes().addAll(deleteType, ButtonType.CANCEL);
        var deleteButton = (Button) pane.lookupButton(deleteType);
        deleteButton.getStyleClass().add(Styles.DESTRUCTIVE);
        deleteButton.setDefaultButton(false);
        var cancelButton = (Button) pane.lookupButton(ButtonType.CANCEL);
        cancelButton.getStyleClass().add("cancel");
        cancelButton.setDefaultButton(true);
        var update = new Button("Open a dialog");
        update.setOnAction(event -> {
            var dialog = new Dialog<ButtonType>();
            dialog.setTitle("Dialog");
            dialog.setHeaderText("A dialog");
            dialog.setContentText("Its content, with the buttons below.");
            dialog.getDialogPane().getButtonTypes().addAll(ButtonType.OK, ButtonType.CANCEL);
            // in the scene as on a phone, which has no windows
            closeWithPage(update, SceneDialog.show(dialog, update, result -> {
            }));
        });
        // an app's Alert in the scene
        var alert = new Button("Open an alert");
        alert.setOnAction(event -> closeWithPage(alert, SceneDialog.show(
                new Alert(Alert.AlertType.CONFIRMATION, "Its content, with the buttons below."),
                alert, result -> {
                })));
        var delete = new Button("Delete");
        delete.setOnAction(event -> closeWithPage(delete, SceneDialog.confirm(delete, "Destructive", "Body text",
                "Delete", null, () -> System.out.println("sampler: deleted"), ActionStyle.DESTRUCTIVE)));
        var rename = new Button("Rename");
        rename.setOnAction(event -> closeWithPage(rename, SceneDialog.prompt(rename, "Prompt", "Name", "Text",
                text -> System.out.println("sampler: renamed to " + text))));
        var secure = new Button("Password");
        secure.setOnAction(event -> closeWithPage(secure, SceneDialog.securePrompt(secure, "Secure prompt", "Password",
                text -> System.out.println("sampler: signed in"))));
        var message = new Button("Message");
        message.setOnAction(event -> closeWithPage(message, SceneDialog.alert(message, "Message", "Saved",
                result -> System.out.println("sampler: dismissed with " + result))));
        return column(section("Tooltip"), withTooltip, flow(tooltip), section("Dialog"), pane,
                flow(update, alert, delete, rename, secure, message));
    }

    // Dialogs in roots of their own, so each shows in the place of the sample over its scrim: plain, with two actions
    // that do not fit side by side, and with fields
    private static Region dialogLayouts() {
        // a root of its own, so the dialog shows in the place of the sample
        var host = new MobileRoot();
        host.setPrefHeight(300);
        SceneDialog.alert(host, "SceneDialog", "In the scene over a scrim, instead of a window.", ButtonType.OK, ButtonType.CANCEL);
        // two actions that do not fit side by side, which stack on iOS
        var longActions = new MobileRoot();
        longActions.setPrefHeight(300);
        SceneDialog.confirm(longActions, "Long actions", "Two that do not fit side by side.", "Delete all downloaded files",
                null, () -> {
                }, ActionStyle.DESTRUCTIVE);
        // text fields in the content, one group on iOS, a login the system fills in
        var user = new TextField();
        user.setPromptText("User name");
        InputTraits.setContentType(user, InputTraits.ContentType.USERNAME);
        var password = new PasswordField();
        password.setPromptText("Password");
        var fields = new VBox(user, password);
        fields.getStyleClass().add("alert-fields");
        var signIn = new DialogPane();
        signIn.setHeaderText("Sample sign-in");
        signIn.setContent(fields);
        signIn.getButtonTypes().addAll(ButtonType.OK, ButtonType.CANCEL);
        var withFields = new MobileRoot();
        withFields.setPrefHeight(300);
        new SceneDialog(signIn).show(withFields, result -> {
        });
        return column(section("SceneDialog"), host, longActions, withFields);
    }

    // A dialog of the page's button shows on the sampler's root, where it would stay over the page that comes next.
    // Until the page or the dialog goes.
    private static void closeWithPage(Node onPage, SceneDialog dialog) {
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

    // Overlays over one another and with a text field for the keyboard, each from a row of a shell's page so that
    // back and the keyboard go through the root: a snackbar, a sheet that opens a dialog and a snackbar over
    // itself, a dialog, a popover, which is a sheet on a phone, and a side sheet. The rows fit both phones
    // without scrolling.
    private static Shell stackedOverlays() {
        var shell = new Shell();
        var snackbar = new ListItem("Snackbar");
        snackbar.setOnAction(event -> undoSnackbar("Arm deleted").show(shell));
        var sheet = new ListItem("Sheet with field");
        sheet.setOnAction(e -> {
            var name = nameField();
            VBox.setMargin(name, new Insets(0, 20, 12, 20));
            var over = new Button("Snackbar");
            over.setOnAction(event -> undoSnackbar("Over the sheet").show(shell));
            var content = new BottomSheet("Sheet with field").message("The keyboard lifts the sheet.");
            content.getChildren().add(name);
            content.buttons(alertButton(shell), over).show(shell);
        });
        var dialog = new ListItem("Dialog with field");
        dialog.setOnAction(event -> {
            var pane = new DialogPane();
            pane.setHeaderText("Dialog with field");
            // in a pane, which takes the dialog's content padding around the field
            pane.setContent(new VBox(nameField()));
            pane.getButtonTypes().addAll(ButtonType.OK, ButtonType.CANCEL);
            new SceneDialog(pane).show(shell, result -> {
            });
        });
        var bubble = new VBox(8, new Label("A popover"), alertButton(shell));
        bubble.setPadding(new Insets(16));
        var popover = new Popover(bubble);
        var pointed = new ListItem("Popover");
        pointed.setOnAction(event -> popover.show(pointed));
        var side = new ListItem("Side sheet");
        side.setOnAction(event -> new SideSheet("Side sheet", new VBox(nameField())).show(shell));
        var rows = new VBox(snackbar, sheet, dialog, pointed, side);
        shell.addTab("First", Icons.CHECK, new Page("Stacked overlays", rows));
        shell.addTab("Second", Icons.REFRESH, new SamplePage("Second"));
        return shell;
    }

    private static Snackbar undoSnackbar(String message) {
        return new Snackbar(message).action("Undo", () -> {
        });
    }

    private static TextField nameField() {
        var name = new TextField();
        name.setPromptText("Name");
        return name;
    }

    // opens a dialog over what shows the button
    private static Button alertButton(Shell shell) {
        var alert = new Button("Alert");
        alert.setOnAction(event -> SceneDialog.alert(shell, "Alert", "Over what opened it.", ButtonType.OK, ButtonType.CANCEL));
        return alert;
    }

    // rows with their state at the end: one warm, one in fault and one switched off
    private static Region tagRows() {
        var shoulder = new ListItem("Row", "OK and warning tags");
        shoulder.setTrailing(new HBox(6, new Tag(Tag.Kind.OK, "OK"), new Tag(Tag.Kind.WARNING, "40 °C")));
        var elbow = new ListItem("Row", "Error tag");
        elbow.setTrailing(new Tag(Tag.Kind.ERROR, "ERR"));
        var wrist = new ListItem("Row", "Muted tag");
        wrist.setTrailing(new Tag(Tag.Kind.MUTED, "OFF"));
        var content = new VBox(shoulder, elbow, wrist);
        return content;
    }

    // A row that swipes either way, and UITableView's reorder in its editing state, on Android the drag handle as a
    // borrowed idiom: five of the eight rows, so a lifted one scrolls the rest in at the edge
    private static Region swipeAndReorder() {
        var swipeContent = new ListItem("SwipeRow", "Drag it either way");
        // a stock button that a swipe from it must not fire
        var open = new Button("Open");
        open.getStyleClass().add(Styles.FLAT);
        open.setOnAction(event -> System.out.println("sampler: swipe row button"));
        swipeContent.setTrailing(open);
        var swipe = new SwipeRow(swipeContent)
                .action(Icons.CLOSE, "Delete", () -> {
                }, ActionStyle.DESTRUCTIVE)
                .action(Icons.REFRESH, "Again", () -> {
                })
                .leadingAction(Icons.EDIT, "Done", () -> {
                });
        var list = new ListView<>(FXCollections.observableArrayList("Base", "Shoulder", "Elbow", "Wrist 1",
                "Wrist 2", "Wrist 3", "Gripper", "Camera"));
        ScrollingListViewSkin.setVisibleRowCount(list, 5);
        // rows of ListItems, which start where the page's other rows do
        list.setCellFactory(view -> new ListItemCell<>(ListItem::setTitle));
        ListReorder.setReorderable(list, true);
        var reorder = new ToggleButton("Reorder");
        reorder.setSelected(true);
        reorder.selectedProperty().addListener((obs, old, on) -> ListReorder.setReorderable(list, on));
        var content = new VBox(swipe, column(section("ListReorder, the grip lifts a row"), reorder), list);
        return content;
    }

    // UITableView's section index over rows by letter, on Android the strip as a borrowed idiom
    private static Region sectionIndex() {
        var sections = new ArrayList<ListSection>();
        var rows = new VBox();
        for (char letter = 'A'; letter <= 'H'; letter++) {
            var header = new ListSection(String.valueOf(letter));
            sections.add(header);
            rows.getChildren().add(header);
            for (int i = 1; i <= 4; i++) {
                rows.getChildren().add(new ListItem(letter + " " + i));
            }
        }
        var scroll = new ScrollPane(rows);
        scroll.setFitToWidth(true);
        var index = new SectionIndex(scroll, sections.toArray(ListSection[]::new));
        var indexed = new StackPane(scroll, index);
        StackPane.setAlignment(index, Pos.CENTER_RIGHT);
        indexed.setPrefHeight(240);
        var content = new VBox(column(section("SectionIndex, a tap or a drag jumps to a section")), indexed);
        return content;
    }

    // the letters as rows of a section each, the fixture of the index
    private static Region indexFixture() {
        var sections = new ArrayList<ListSection>();
        var lines = new VBox();
        for (char letter = 'A'; letter <= 'H'; letter++) {
            var header = new ListSection(String.valueOf(letter));
            sections.add(header);
            lines.getChildren().add(header);
            for (int i = 1; i <= 4; i++) {
                lines.getChildren().add(new Label(letter + " " + i));
            }
        }
        var scroll = new ScrollPane(lines);
        scroll.setFitToWidth(true);
        var index = new SectionIndex(scroll, sections.toArray(ListSection[]::new));
        var indexed = new StackPane(scroll, index);
        StackPane.setAlignment(index, Pos.CENTER_RIGHT);
        indexed.setPrefHeight(240);
        return column(section("SectionIndex, a tap or a drag jumps to a section"), indexed);
    }

    // TitledPane and Accordion as expandable sections
    private static Region sections() {
        var open = new TitledPane("TitledPane, open", new VBox(reading("Its content under the title", "Value"),
                reading("A second row", "Value"), reading("A third row", "Value")));
        open.getStylesheets().add(ROWS_CONTENT);
        var closed = new TitledPane("TitledPane, closed", new Label("Shown after a tap on the title"));
        closed.setExpanded(false);
        var accordion = new Accordion(
                new TitledPane("Section 1", new Label("Content")),
                new TitledPane("Section 2", new Label("Content")),
                new TitledPane("Section 3", new Label("Content")));
        accordion.setExpandedPane(accordion.getPanes().get(0));
        return column(
                section("TitledPane"), open, closed,
                section("Accordion, one section open at a time"), accordion);
    }

    // a reading's name and its value at the end of the row
    private static ListItem reading(String name, String value) {
        var row = new ListItem();
        row.setTitle(name);
        row.setValue(value);
        return row;
    }

    // a robot lab's robots and actuators with their pictures and a new robot with its initials: the sizes, a robot's
    // row, and a stack of more robots than it shows
    private static Region avatars() {
        var small = avatar("Tready");
        small.setSize(Avatar.Size.SMALL);
        var large = avatar("Rosie");
        large.setSize(Avatar.Size.LARGE);
        var initials = new Avatar("Mobile Base");
        initials.setColorByName(true);
        initials.setSize(Avatar.Size.LARGE);
        var sizes = new HBox(16, small, avatar("Maggie"), large, initials);
        sizes.setAlignment(Pos.CENTER_LEFT);
        var actuators = new HBox(16);
        for (String name : SamplePhotos.ACTUATORS) {
            actuators.getChildren().add(avatar(name));
        }
        var robot = new ListItem("Treadward", "Avatar in a row");
        robot.setAccessory(ListItem.Accessory.DISCLOSURE);
        robot.setLeading(avatar("Treadward"));
        var group = new AvatarGroup(SamplePhotos.captions().stream().map(SamplerPages::avatar).toArray(Avatar[]::new));
        return column(
                section("Avatar, small, medium, large and initials colored by name"), sizes,
                section("Avatar of an actuator"), actuators,
                section("Avatar in a ListItem"), robot,
                section("AvatarGroup, six avatars"), group);
    }

    static Avatar avatar(String name) {
        return new Avatar(name, SamplePhotos.avatar(name));
    }

    // Rows with a subtitle below the title and a status tag at the end. A tap opens the row, so the rows take no
    // selection, which a tapped row would keep after the way back.
    private static Region statusRows() {
        var list = new ListView<>(FXCollections.observableArrayList(STATUS_ROWS));
        ScrollingListViewSkin.setVisibleRowCount(list, STATUS_ROWS.length);
        list.setSelectionModel(null);
        list.setFocusModel(null);
        list.setCellFactory(view -> {
            var status = new Tag();
            var cell = new ListItemCell<String[]>((row, item) -> {
                row.setTitle(item[0]);
                row.setSubtitle(item[1]);
                status.setKind(item[2].equals("OK") ? Tag.Kind.OK : Tag.Kind.ERROR);
                status.setText(item[2]);
            });
            var row = cell.getListItem();
            row.setTrailing(status);
            row.setAccessory(ListItem.Accessory.DISCLOSURE);
            row.setOnAction(event -> System.out.println("sampler: open " + cell.getItem()[0]));
            return cell;
        });
        var content = new VBox(list);
        return content;
    }

    // a settings screen's rows that open a page, with what is set at the end, and one with a switch
    private static Region connectionRows() {
        var network = new Label("Value");
        network.getStyleClass().add(Styles.TEXT_MUTED);
        var wifi = new ListItem("Wi-Fi");
        wifi.setAccessory(ListItem.Accessory.DISCLOSURE);
        wifi.setLeading(Icons.WIFI.create());
        wifi.setTrailing(network);
        var off = new Label("Off");
        off.getStyleClass().add(Styles.TEXT_MUTED);
        var bluetooth = new ListItem("Bluetooth");
        bluetooth.setAccessory(ListItem.Accessory.DISCLOSURE);
        bluetooth.setLeading(Icons.BLUETOOTH.create());
        bluetooth.setTrailing(off);
        var on = new Switch();
        on.setSelected(true);
        var toggle = ListItem.control("Auto-connect", "Join known robots on start", on);
        var content = new VBox(wifi, bluetooth, toggle);
        return content;
    }

    // one of a few choices, checked
    private static Region unitRows() {
        var checkmark = new ListItem("Checkmark");
        checkmark.setAccessory(ListItem.Accessory.CHECKMARK);
        return new VBox(checkmark, new ListItem("No checkmark"));
    }

    private static Region listItemVariants() {
        var module = new ListItem("Module", "Two lines with a detail button");
        module.setAccessory(ListItem.Accessory.DETAIL);
        var update = new ListItem("Update", "Three lines, a progress bar below");
        update.setAccessory(ListItem.Accessory.DISCLOSURE);
        update.setContent(new ProgressBar(0.4));
        var firmware = new ListItem("Firmware", "Three lines, an overline above");
        firmware.setAccessory(ListItem.Accessory.DISCLOSURE);
        firmware.setOverline("Overline");
        var dividers = new VBox(new ListItem("First", "With dividers"),
                new ListItem("Second", "The style class dividers"));
        dividers.getStyleClass().add("dividers");
        var content = new VBox(new ListSection("Detail button and three lines"), module, update, firmware,
                new ListSection("Dividers"), dividers);
        return content;
    }

    // Two-line rows with avatars in a ListView, which take the ListItem's height and divider. Rows that open a page
    // take no selection, which a tapped row would keep after the way back, and a long subtitle ends before the time.
    private static Region listItemList() {
        var list = new ListView<>(FXCollections.observableArrayList(SamplePhotos.captions()));
        list.setSelectionModel(null);
        list.setFocusModel(null);
        list.setCellFactory(view -> new ListCell<>() {
            private final Avatar avatar = new Avatar();
            private final Label time = new Label();
            private final ListItem row = new ListItem();

            {
                time.getStyleClass().addAll(TextRole.CAPTION_1.getStyleClass(), Styles.TEXT_MUTED);
                row.setLeading(avatar);
                row.setTrailing(time);
                row.setAccessory(ListItem.Accessory.DISCLOSURE);
                row.setOnAction(event -> System.out.println("sampler: open " + getItem()));
            }

            @Override
            protected void updateItem(String item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || item == null) {
                    setGraphic(null);
                    return;
                }
                avatar.setName(item);
                avatar.setImage(SamplePhotos.avatar(item));
                row.setTitle(item);
                row.setSubtitle(getIndex() == 0
                        ? "A subtitle longer than the row, which ends in an ellipsis before the time"
                        : "Last seen at the lab");
                time.setText((9 + getIndex()) + ":41");
                setGraphic(row);
            }
        });
        // four rows and a half
        list.setPrefHeight(280);
        var content = new VBox(list);
        return content;
    }

    private static Region forms() {
        var field = new FormField("Address", "10.0.0.");
        field.setProblem("Not an IP address");
        // Compose's filled TextField on Android, iOS's one field; last, so the rows above stay where they are
        var filledName = new TextField("Text");
        filledName.setPromptText("Label");
        var filledEmail = new TextField();
        filledEmail.setPromptText("Email");
        var filledPassword = new PasswordField();
        filledPassword.setPromptText("Password");
        for (TextField filled : List.of(filledName, filledEmail, filledPassword)) {
            filled.getStyleClass().add(Styles.FILLED);
        }
        // example text in the empty field, as Compose's placeholder, after the rows above too
        var address = new FormField("Address", "");
        address.setPlaceholder("10.0.0.1");
        var name = new FormField("Name", "");
        name.setPlaceholder("Example text");
        return column(section("FormField"), new FormField("Name", "Arm"), field,
                section("TextField, filled"), filledName, filledEmail, filledPassword,
                section("Form field with example text"), address, name);
    }

    // the look of the sheets without their overlays, so the snapshots show them
    private static Region sheets() {
        var sheet = new BottomSheet("Bottom sheet")
                .section("Section header")
                .action(Icons.REFRESH, "Action with detail", "Detail", () -> {
                })
                .action(Icons.EDIT, "Action", () -> {
                })
                .action(Icons.CLOSE, "Destructive action", () -> {
                }, ActionStyle.DESTRUCTIVE);
        var actions = new ActionSheet("Action sheet", "Message")
                .action("Action", () -> {
                })
                .action("Destructive action", () -> {
                }, ActionStyle.DESTRUCTIVE);
        var content = new VBox(16, sheet, actions);
        return content;
    }

    // The look of the snackbar, also with its dismiss action, without its overlay. Within the page's margins, the bar
    // keeps 8 px of its own to the screen's sides on iOS and 16 on Android.
    private static Region snackbars() {
        var snackbar = new Snackbar("Snackbar with action").action("Undo", () -> {
        });
        var dismissible = new Snackbar("Snackbar with dismiss").action("View", () -> {
        });
        dismissible.setDismissAction(true);
        var content = new VBox(snackbar, dismissible);
        content.setPadding(new Insets(0, 8, 0, 8));
        return content;
    }

    // a sheet whose content is the app's own, chips to filter by
    private static Region sheetContent() {
        var open = new Button("Chips in a sheet");
        open.setOnAction(event -> {
            var chips = new FlowPane(8, 8, chip("Actuators", true), chip("I/O boards", false), chip("Grippers", true),
                    chip("Cameras", false), chip("Mobile bases", false), chip("Arms", false), chip("Sensors", false));
            chips.setPadding(new Insets(8, 16, 8, 16));
            new BottomSheet("Chips").content(chips).show(open);
        });
        return column(open);
    }

    // The first page's FAB is the last action of the top bar on iOS. Its last row pushes a page, which iOS's swipe
    // from the left edge leaves, the row before it opens an action sheet without a source and the button in its bar
    // one from the button. As an app's, its overlays show on the root of the window. Three tabs, as many as fit
    // Material's rail with the FAB on a phone in landscape.
    private static Shell shell() {
        var shell = sampleShell(true, sectionedPage("Second"));
        var first = (SamplePage) shell.getCurrentPage();
        var centered = new ListItem("Action sheet without a source");
        centered.setOnAction(event -> {
            var sheet = actionSheet();
            sheet.setCentered(true);
            sheet.show(shell);
        });
        var push = ListItem.disclosure("Push a page", () -> shell.push(new SamplePage("Pushed")));
        var minimize = ListItem.toggle("Minimize the tab bar on scroll", shell.tabBarMinimizesOnScrollProperty());
        var selectedOnly = new Switch();
        selectedOnly.setSelected(!shell.isAlwaysShowTabLabels());
        selectedOnly.selectedProperty().addListener((observable, was, is) -> shell.setAlwaysShowTabLabels(!is));
        var label = ListItem.control("Show only the selected tab's label", selectedOnly);
        first.content.getChildren().addAll(centered, push, minimize, label);
        var actions = new Button("Actions");
        actions.getStyleClass().add(Styles.FLAT);
        actions.setOnAction(event -> actionSheet().show(actions));
        first.getTopAppBar().getActions().setAll(actions);
        addBarsTab(shell);
        return shell;
    }

    private static ActionSheet actionSheet() {
        return new ActionSheet("ActionSheet", "Arm, 3 modules")
                .action("Share", () -> {
                })
                .action("Delete", () -> {
                }, ActionStyle.DESTRUCTIVE);
    }

    // A robot app's tabs: its robots, each of which pushes a page of its modules, the modules under their robots' pinned
    // headers as UITableView's plain style and Compose's stickyHeader, and the logs under a large title, with a count of
    // new ones on their tab
    private static Shell tabsAndPages() {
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

    private record ModuleStatus(String name, String family, double temperature) {
    }

    // the arm's modules in sortable columns, and the robots with their modules in a tree with the arm open
    private static Region tablesAndTrees() {
        var table = new TableView<ModuleStatus>();
        var arm = ROBOT_MODULES[0];
        for (int i = 1; i < arm.length; i++) {
            table.getItems().add(new ModuleStatus(arm[i], i <= 3 ? "T8-9" : "T5-4", 31.5 + 1.5 * i));
        }
        table.getColumns().addAll(List.of(tableColumn("Name", ModuleStatus::name), tableColumn("Family", ModuleStatus::family),
                tableColumn("°C", ModuleStatus::temperature)));
        table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        table.setPrefHeight(260);
        var robots = new TreeItem<>("Robots");
        for (String[] robot : ROBOT_MODULES) {
            var item = new TreeItem<>(robot[0]);
            for (int i = 1; i < robot.length; i++) {
                item.getChildren().add(new TreeItem<>(robot[i]));
            }
            item.setExpanded(robot == arm);
            robots.getChildren().add(item);
        }
        var tree = new TreeView<>(robots);
        tree.setShowRoot(false);
        tree.setPrefHeight(320);
        return column(section("TableView"), table, section("TreeView"), tree);
    }

    private static <T> TableColumn<ModuleStatus, T> tableColumn(String name, Function<ModuleStatus, T> value) {
        var column = new TableColumn<ModuleStatus, T>(name);
        column.setCellValueFactory(cell -> new ReadOnlyObjectWrapper<>(value.apply(cell.getValue())));
        return column;
    }

    // A robot app's destinations in a navigation drawer, open for the snapshots, filters in a side sheet from the end
    // edge, and on a tablet the tabs on Material's navigation rail with the FAB on top, iOS keeps its tab bar
    private static Shell drawerAndRail() {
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
        for (String[] group : new String[][]{{"Arm", "6 modules"}, {"Gripper", "1 module"}, {"Mobile base", "4 modules"}}) {
            var row = new ListItem(group[0], group[1]);
            row.setAccessory(ListItem.Accessory.DISCLOSURE);
            groups.content.getChildren().add(row);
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
        Page[] pages = {modules, groups, logsPage(), settings};
        Icon[] icons = {MODULE, GROUPS, LOGS, Icons.SETTINGS};
        for (int i = 0; i < pages.length; i++) {
            String title = pages[i].getTopAppBar().getTitle();
            var tab = shell.addTab(title, icons[i], pages[i]);
            items.put(tab, drawer.addItem(title, icons[i], () -> shell.select(tab)));
        }
        drawer.select(items.get(shell.getSelectedTab()));
        // also after a tap on a tab
        shell.selectedTabProperty().addListener((obs, old, tab) -> drawer.select(items.get(tab)));
        shell.setDrawer(drawer);
        return opening(shell, shell::showDrawer);
    }

    // a sheet with a medium and a large detent, which opens at the medium one
    private static BottomSheet detentSheet() {
        var sheet = new BottomSheet("Sheet with detents").detents(BottomSheet.Detent.MEDIUM, BottomSheet.Detent.LARGE)
                .message("Drag up for the whole list, which scrolls from there.");
        for (int i = 1; i <= 16; i++) {
            sheet.choice("Item " + i, i == 1, () -> {
            });
        }
        return sheet;
    }

    // a page's standard sheet, which peeks at the bottom of the page and drags up to a medium and a large detent
    private static BottomSheet standardSheet() {
        var sheet = new BottomSheet("Nearby modules").detents(BottomSheet.Detent.height(STANDARD_SHEET_PEEK),
                        BottomSheet.Detent.MEDIUM, BottomSheet.Detent.LARGE)
                .message("12 modules in reach of this phone");
        // docked, so a tapped choice moves the check and the sheet stays
        for (int i = 0; i < 12; i++) {
            sheet.choice(INDEXED_MODULES[INDEXED_MODULES.length - 12 + i], i == 0, () -> {
            });
        }
        return sheet;
    }

    private static SideSheet filtersSheet() {
        return new SideSheet("Filters", new VBox(8, new CheckBox("Only connected"), new CheckBox("Only with problems"), new Button("Apply")));
    }

    // Thumbnails that open the viewer over the whole sampler, and one viewer in a root of its own on the second photo,
    // so the snapshots show it
    private static Region photoViewer() {
        var photos = SamplePhotos.all();
        var full = new PhotoViewer(photos);
        full.setTopBar(photoBar(full));
        full.setCaptionFactory(SamplePhotos.captions()::get);
        var grid = new FlowPane(4, 4);
        for (int i = 0; i < photos.size(); i++) {
            int index = i;
            var thumbnail = new ImageRegion(SamplePhotos.thumbnails().get(i));
            thumbnail.setPrefSize(86, 86);
            thumbnail.setStyle("-color-image-region-bg: -color-surface-container-high;");
            thumbnail.setAccessibleText(SamplePhotos.captions().get(i));
            Gestures.target(thumbnail).onTap(() -> {
                full.setSelectedIndex(index);
                full.show(thumbnail);
            });
            grid.getChildren().add(thumbnail);
        }
        // the viewer over the sampler would stay over the page that comes next
        grid.sceneProperty().addListener((obs, old, scene) -> {
            if (scene == null) {
                full.hide();
            }
        });
        var shown = new PhotoViewer(photos);
        shown.setTopBar(photoBar(shown));
        shown.setCaptionFactory(SamplePhotos.captions()::get);
        shown.setSelectedIndex(1);
        var host = new MobileRoot(new Region());
        host.setPrefHeight(560);
        // a drag down is the viewer's, not the page's
        Scrolling.ownsDrags(host, Orientation.VERTICAL);
        shown.show(host);
        return column(section("Thumbnails"), grid, section("PhotoViewer"), host);
    }

    // a close button and the photo's place, as QLPreviewController's and Google Photos' bars have them
    private static Node photoBar(PhotoViewer viewer) {
        var place = new Label();
        place.getStyleClass().add(TextRole.SUBHEADLINE.getStyleClass());
        place.textProperty().bind(Bindings.createStringBinding(
                () -> (viewer.getSelectedIndex() + 1) + " of " + viewer.getImages().size(), viewer.selectedIndexProperty()));
        var bar = new HBox(8, new IconButton(Icons.CLOSE, viewer::hide), place);
        bar.setAlignment(Pos.CENTER_LEFT);
        return bar;
    }

    // badges: a dot on the first tab and a count on the second
    private static Shell sampleShell(boolean badges, Page second) {
        var first = new SamplePage("First");
        var shell = new Shell();
        first.setFab(new FloatingActionButton(Icons.ADD, () -> undoSnackbar("Module added").show(shell)));
        var firstTab = shell.addTab("First", Icons.CHECK, first);
        var secondTab = shell.addTab("Second", Icons.REFRESH, second);
        if (badges) {
            firstTab.setBadge("");
            secondTab.setBadge("3");
        }
        return shell;
    }

    // A plain list in sections whose headers pin at the top while their rows scroll under them, as UITableView's plain
    // style and Compose's stickyHeader
    private static SamplePage sectionedPage(String title) {
        var page = new SamplePage(title, 0);
        for (String section : new String[]{"Actuators", "I/O boards", "Grippers", "Cameras"}) {
            var header = new ListSection(section);
            header.setSticky(true);
            page.content.getChildren().add(header);
            for (int i = 1; i <= 6; i++) {
                var row = new ListItem();
                row.setTitle(section + " " + i);
                row.setSubtitle("A row under a pinned header");
                page.content.getChildren().add(row);
            }
        }
        return page;
    }

    // The bars of a shell on a tab over its tab bar: UINavigationBar's large title on iOS and Material 3's large top app
    // bar on Android, with rows that push the bottom app bar's page, a toolbar on iOS with the FAB's action as its last
    // button, a page whose bar scrolls away on Android (enterAlways), as the bottom app bar does (exitAlways), and the
    // search's page; on the tab the extended FAB, over Android's tab bar, where it collapses to its icon as the rows
    // scroll, and as its icon alone in iOS's top bar after the overflow menu, the text as its accessible text.
    private static void addBarsTab(Shell shell) {
        // enough rows to scroll under the bar
        var toolbar = new SamplePage("Bottom app bar", 30);
        var bottomBar = new BottomAppBar(new IconButton(Icons.SEARCH, () -> {
        }), new IconButton(Icons.REFRESH, () -> {
        }), new IconButton(Icons.CHECK, () -> {
        }));
        bottomBar.setScrollBehavior(BottomAppBar.ScrollBehavior.EXIT_ALWAYS);
        toolbar.setBottomBar(bottomBar);
        toolbar.setFab(new FloatingActionButton(Icons.ADD, () -> {
        }));
        var modules = new ScrollPage("Modules", TopAppBar.TitleSize.LARGE);
        var record = new FloatingActionButton(Icons.ADD, "Record", () -> {
        });
        record.setCollapsesOnScroll(true);
        modules.setFab(record);
        modules.getTopAppBar().getOverflowItems().addAll(new CheckMenuItem("Camera"), new CheckMenuItem("Microphone"),
                new MenuItem("Export all"));
        var entering = new ScrollPage("Enter always", TopAppBar.TitleSize.SMALL);
        entering.getTopAppBar().setScrollBehavior(TopAppBar.ScrollBehavior.ENTER_ALWAYS);
        var push = ListItem.disclosure("With a bottom app bar", () -> shell.push(toolbar));
        var pushEntering = ListItem.disclosure("With a bar that enters always", () -> shell.push(entering));
        var search = new SearchPage();
        var pushSearch = ListItem.disclosure("With a search bar", () -> shell.push(search));
        modules.rows.getChildren().addAll(0, List.of(push, pushEntering, pushSearch));
        var updates = new IconButton(Icons.REFRESH, () -> {
        });
        updates.setBadge("12");
        modules.getTopAppBar().getActions().setAll(updates);
        shell.addTab("Large title", Icons.CALENDAR, modules);
    }

    // scrolled past the title, which shows in the bar
    private static Shell mediumTitleScrolled() {
        var page = new ScrollPage("Modules", TopAppBar.TitleSize.MEDIUM);
        page.scroll.setVvalue(0.25);
        return titleShell(page);
    }

    // a ListView as the page, whose rows run on under UITabBar's capsule as the large title's ScrollPane does
    private static Shell tabBarList() {
        var list = new ListView<String>();
        for (int i = 1; i <= 100; i++) {
            list.getItems().add("Row " + i);
        }
        return titleShell(new Page("Rows", list));
    }

    // A screen reader's walk over buttons, a switch in a row, a text field and a list, each tap and change in the log
    private static Region screenReader() {
        var count = new Label("Tapped 0 times");
        var taps = new int[1];
        var tap = new Button("Tap");
        tap.setOnAction(event -> {
            taps[0]++;
            count.setText("Tapped " + taps[0] + (taps[0] == 1 ? " time" : " times"));
            System.out.println("sampler: reader tap " + taps[0]);
        });
        var refresh = new IconButton(Icons.REFRESH, () -> System.out.println("sampler: reader refresh"));
        var on = new Switch();
        on.setSelected(true);
        on.selectedProperty().addListener((obs, old, selected) -> System.out.println("sampler: reader switch " + selected));
        var wifi = ListItem.control("Wi-Fi", on);
        var name = new TextField();
        name.setPromptText("Name");
        name.textProperty().addListener((obs, old, text) -> System.out.println("sampler: reader name " + text));
        var list = new ListView<>(FXCollections.observableArrayList("Arm", "Gripper", "Module", "Base"));
        list.setPrefHeight(176);
        list.getSelectionModel().selectedItemProperty().addListener((obs, old, item) -> System.out.println("sampler: reader row " + item));
        return column(section("Buttons"), flow(tap, refresh), count, section("Switch"), wifi,
                section("TextField"), name, section("ListView"), list);
    }

    // MotionRef's Text page: "Hamburgefonstiv 0123" at 13, 17 and 34 and the l's at 34, each in regular, the theme's
    // semibold or medium and bold, black on white in light and white on black in dark. A 34 row runs past the S20's
    // screen. Below them, for a device check, the candidate names of SF's Medium and Semibold faces, scripts and emoji.
    private static Region text() {
        var page = new Pane();
        page.getStyleClass().add("text-page");
        page.getStylesheets().add(TEXT_WEIGHTS);
        double y = 16;
        for (int size : new int[]{13, 17, 34}) {
            y = textRows(page, "Hamburgefonstiv 0123", size, y);
        }
        y = textRows(page, "llllllllll", 34, y);
        var below = new VBox(16, faceCandidates(), scripts(), emoji());
        below.setLayoutX(16);
        below.setLayoutY(y + 16);
        page.getChildren().add(below);
        return page;
    }

    // each candidate in its own family, named with the font JavaFX resolved for it
    private static Region faceCandidates() {
        var column = new VBox(4);
        for (String family : SF_CANDIDATES) {
            var label = new Label(family);
            label.setStyle("-fx-font-family: \"" + family + "\"; -fx-font-size: 15px;");
            label.fontProperty().addListener((obs, old, font) -> label.setText(family + ": " + font.getName()));
            column.getChildren().add(label);
        }
        return column;
    }

    // for the device check of the shaped text: emoji, flags, keycaps, CJK, Thai, Arabic and mixed directions in a label,
    // a bold label and a field, and a list of emoji rows that exercises the glyph cache on scrolling. The field ends in a
    // decomposed e and acute accent, which deletes in two steps as Android's BaseKeyListener
    private static Region scripts() {
        var label = new Label(SCRIPTS);
        var bold = new Label(SCRIPTS);
        bold.setStyle("-fx-font-weight: bold;");
        var mixed = new Label("abc العربية def");
        for (var line : new Label[]{label, bold, mixed}) {
            line.setWrapText(true);
            line.setPrefWidth(SCRIPTS_WIDTH);
        }
        var field = new TextField(SCRIPTS + " e\u0301");
        field.setPrefWidth(SCRIPTS_WIDTH);
        var list = new Button("Emoji list");
        list.setOnAction(e -> {
            var root = MobileRoot.of(list);
            var shell = new Shell();
            shell.addTab("Emoji", Icons.CHECK, emojiPage(() -> root.hideFullScreen(shell)));
            root.showFullScreen(shell);
        });
        var column = new VBox(8, section("Scripts"), label, bold, field, mixed, list);
        column.setPrefWidth(SCRIPTS_WIDTH);
        return column;
    }

    // common emoji, families of zero width joiner sequences and flags of regional indicator pairs, each as a caption,
    // as body text and as a large title
    private static Region emoji() {
        var common = new StringBuilder();
        for (int i = 0; i < EMOJI.length; i += 3) {
            common.appendCodePoint(EMOJI[i]).append(' ');
        }
        var column = new VBox(8, section("Common emoji"), textSizes(common.toString().strip()),
                section("Families, joined by zero width joiners"), textSizes("👨‍👩‍👧 👨‍👩‍👧‍👦"),
                section("Flags"), textSizes("🇺🇸 🇦🇹 🇩🇪 🇨🇭 🇯🇵 🇧🇷 🇺🇦"));
        column.setPrefWidth(SCRIPTS_WIDTH);
        return column;
    }

    private static Node textSizes(String text) {
        var sizes = new VBox(4);
        for (TextRole role : new TextRole[]{TextRole.CAPTION_1, TextRole.BODY, TextRole.LARGE_TITLE}) {
            var label = new Label(text);
            label.getStyleClass().add(role.getStyleClass());
            label.setWrapText(true);
            sizes.getChildren().add(label);
        }
        return sizes;
    }

    private static Page emojiPage(Runnable close) {
        var rows = new VBox();
        for (int i = 0; i < 40; i++) {
            var emoji = new StringBuilder();
            for (int step : new int[]{0, 7, 13}) {
                emoji.appendCodePoint(EMOJI[(i + step) % EMOJI.length]);
            }
            var row = new ListItem();
            row.setTitle("Row " + (i + 1) + " " + emoji);
            rows.getChildren().add(row);
        }
        var scroll = Page.scrollPane(rows);
        var page = new Page("Emoji list", scroll);
        page.getTopAppBar().setNavigation(new IconButton(Icons.CLOSE, close));
        return page;
    }

    // the three weights at x = 16 with a pitch of 2 x size + 8, each centered on its row as UILabel and TextView center their line
    private static double textRows(Pane page, String string, int size, double y) {
        for (String weight : new String[]{"regular", "medium", "bold"}) {
            double pitch = 2 * size + 8;
            var text = new Text(string);
            text.getStyleClass().add(weight);
            text.setStyle("-fx-font-size: " + size + "px;");
            text.setTextOrigin(VPos.CENTER);
            text.setLayoutX(16);
            text.setLayoutY(y + pitch / 2);
            page.getChildren().add(text);
            y += pitch;
        }
        return y;
    }

    // MotionRef's NestedText with its tall text view: a field at the page's top, where the edit menu has no room above
    // it, and a 600 pt area, whose Select All with the keyboard up has room neither above nor below
    private static Region editMenu() {
        var area = new TextArea(String.join("\n", IntStream.rangeClosed(1, 60).mapToObj(i -> "Text line " + i).toList()));
        area.setMinHeight(600);
        area.setMaxHeight(600);
        return column(new TextField("Text field"), area);
    }

    // A page that cannot scroll, which Android moves up bars and all for the field that the keyboard covers and
    // UIKit leaves in place. The first field stays above the keyboard of both phones. The margin above Name puts Note
    // under the iPhone's keyboard, the space under the S20's, where Note's bottom lies above the tab bar and the pan by
    // that overlap leaves Name below the status bar: Name to Note 434 dp at most, the S20's 458 less its status bar.
    // The rows open a sheet and a dialog over the focused field, which has the focus back when they close, on Android
    // with the keyboard left down.
    private static Shell keyboardPan() {
        var name = nameField();
        VBox.setMargin(name, new Insets(32, 16, 16, 16));
        var note = new TextField();
        note.setPromptText("Note");
        VBox.setMargin(note, new Insets(16));
        var sheet = new ListItem("Sheet", "Over the focused field");
        var dialog = new ListItem("Dialog", "Over the focused field");
        var space = new Region();
        space.setMinHeight(125);
        var rows = new VBox(name, sheet, dialog, space, note);
        var shell = titleShell(new Page("Keyboard pan", rows));
        sheet.setOnAction(event -> new BottomSheet("Sheet").message("The field has the focus back when it closes.").show(shell));
        dialog.setOnAction(event -> SceneDialog.alert(shell, "Dialog", "The field has the focus back when it closes."));
        return shell;
    }

    // pages locked to landscape that push each other, so landscape to landscape does not turn through portrait
    private static Shell orientationLock() {
        var shell = new Shell();
        shell.addTab("Landscape", Icons.CHECK, landscapePage(shell, false));
        return shell;
    }

    // the other one pushes with the screen on or off, and a cover locked to portrait opens over it
    private static Page landscapePage(Shell shell, boolean screenOn) {
        var push = ListItem.disclosure(screenOn ? "Push a landscape page" : "Push a landscape page with the screen on",
                () -> shell.push(landscapePage(shell, !screenOn)));
        var cover = new ListItem("Open a portrait cover");
        cover.setOnAction(event -> portraitCover(MobileRoot.of(shell)));
        var page = new Page(screenOn ? "Screen on" : "Landscape", new VBox(push, cover));
        page.setOrientationLock(ScreenOrientation.LANDSCAPE);
        page.setKeepScreenOn(screenOn);
        return page;
    }

    private static void portraitCover(MobileRoot root) {
        var close = new Button("Close");
        close.getStyleClass().add(Styles.FLAT);
        var page = new Page("Portrait", new VBox());
        page.setOrientationLock(ScreenOrientation.PORTRAIT);
        page.getTopAppBar().getActions().setAll(close);
        var cover = new Shell(page);
        close.setOnAction(event -> root.hideFullScreen(cover));
        root.showFullScreen(cover);
    }

    private static Shell titleShell(Page page) {
        var shell = new Shell();
        shell.addTab("First", Icons.CHECK, page);
        shell.addTab("Second", Icons.REFRESH, new SamplePage("Second"));
        return shell;
    }

    // pointing at the bar's button on a tablet, the arrow only on iOS
    private static Shell sheetsAndPopovers() {
        return popoverShell(true);
    }

    // in a bottom sheet on a phone
    private static Shell popoverCompact() {
        return popoverShell(false);
    }

    // the width class decides between the bubble and the sheet, rows: a page's standard sheet and a row that opens a
    // sheet with two detents, under a popover that opens only from its button
    private static Shell popoverShell(boolean rows) {
        var shell = new Shell();
        var content = new VBox(8, new CheckBox("Only connected"), new CheckBox("Only with problems"), new Button("Apply"));
        content.setPadding(new Insets(16));
        var popover = new Popover(content);
        var filters = new Button("Filters");
        filters.getStyleClass().add(Styles.FLAT);
        filters.setOnAction(event -> popover.show(filters));
        var page = new SamplePage("Modules");
        page.getTopAppBar().getActions().setAll(filters);
        shell.addTab("Modules", MODULE, page);
        shell.addTab("Logs", LOGS, logsPage());
        if (rows) {
            var add = new ListItem("Sheet with two detents");
            add.setOnAction(event -> detentSheet().show(shell));
            page.content.getChildren().add(add);
            page.setBottomSheet(standardSheet());
            return shell;
        }
        return opening(shell, () -> popover.show(filters));
    }

    // the robots' recordings, newest first
    private static Page logsPage() {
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

    // the search active with a query, which the snapshots show
    private static Shell openSearchView() {
        var page = new SearchPage();
        page.search.setText("Module 1");
        page.search.setExpanded(true);
        return titleShell(page);
    }

    private static class ScrollPage extends Page {

        ScrollPage(String title, TopAppBar.TitleSize size) {
            super(title);
            getTopAppBar().setTitleSize(size);
            rows = new VBox();
            for (int i = 1; i <= 20; i++) {
                var row = new ListItem();
                row.setTitle("Module " + i);
                row.setSubtitle("A row that scrolls under the title");
                rows.getChildren().add(row);
            }
            // under the keyboard until the shell lifts the page
            var note = new TextField();
            note.setPromptText("Note");
            VBox.setMargin(note, new Insets(16));
            rows.getChildren().add(note);
            scroll = Page.scrollPane(rows);
            setContent(scroll);
        }

        final VBox rows;
        final ScrollPane scroll;

    }

    // A page of modules with a search bar in its app bar, whose results are the modules that match: Compose's
    // AppBarWithSearch and full screen search view on Android, UISearchController stacked below the large title and
    // over the lifted page once there is text on iOS
    private static class SearchPage extends Page {

        SearchPage() {
            super("Modules");
            var rows = new VBox();
            for (int i = 1; i <= 20; i++) {
                rows.getChildren().add(new ListItem("Module " + i, "A row of the page"));
            }
            var matches = new VBox();
            var results = Page.scrollPane(matches);
            search.setPromptText("Search modules");
            search.getScopes().setAll("All", "Connected", "Offline");
            search.setResults(results);
            search.textProperty().addListener(obs -> match(matches));
            match(matches);
            getTopAppBar().setTitleSize(TopAppBar.TitleSize.LARGE);
            getTopAppBar().setSearch(search);
            setContent(Page.scrollPane(rows));
        }

        private void match(VBox matches) {
            String query = search.getText().strip().toLowerCase(Locale.ROOT);
            matches.getChildren().clear();
            for (int i = 1; i <= 20; i++) {
                if (("module " + i).contains(query)) {
                    var row = new ListItem("Module " + i, "Connected");
                    row.setAccessory(ListItem.Accessory.DISCLOSURE);
                    matches.getChildren().add(row);
                }
            }
        }

        final SearchBar search = new SearchBar();

    }

    private static class SamplePage extends Page {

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

        private final VBox content;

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

    private static Label section(String text) {
        var label = TextRole.TITLE_SMALL.label(text);
        label.getStyleClass().add(Styles.TEXT_MUTED);
        label.setPadding(new Insets(8, 0, 0, 0));
        return label;
    }

    // hours and minutes side by side, as a time picker would put them
    private static Node wheels() {
        var hours = new WheelPicker<>(IntStream.range(0, 24).boxed().toList());
        hours.setSelectedIndex(9);
        var minutes = new WheelPicker<>(IntStream.range(0, 60).mapToObj(minute -> String.format("%02d", minute)).toList());
        minutes.setSelectedIndex(41);
        var row = new HBox(hours, minutes);
        row.setAlignment(Pos.CENTER);
        return row;
    }

    private static Node colors() {
        var grid = new ColorGrid();
        grid.setValue(ColorGrid.SWATCHES.get(4 * ColorGrid.COLUMNS + 2));
        return grid;
    }

    private static Region card(String title, String text, String action, Card.Kind kind) {
        var body = new Label(text);
        body.setWrapText(true);
        return new Card(kind, TextRole.TITLE_3.label(title), body, flow(new Button(action)));
    }

    private static Carousel carousel(Carousel.Layout layout, double height) {
        var carousel = new Carousel(pictures(height));
        carousel.setLayout(layout);
        return carousel;
    }

    // the robots' CAD renders, each as a carousel item, without the photographs that the tall items would crop
    private static List<Node> pictures(double height) {
        var pictures = new ArrayList<Node>();
        for (int i = 0; i < SamplePhotos.all().size(); i++) {
            if (!SamplePhotos.PHOTOGRAPHED.contains(SamplePhotos.captions().get(i))) {
                pictures.add(picture(i, height));
            }
        }
        return pictures;
    }

    private static Region picture(int index, double height) {
        var picture = new ImageRegion(SamplePhotos.thumbnails().get(index));
        picture.setPrefHeight(height);
        // the CAD renders whole with a margin, the photographs cut to the item
        if (!SamplePhotos.PHOTOGRAPHED.contains(SamplePhotos.captions().get(index))) {
            picture.setContentScale(ImageRegion.ContentScale.FIT);
            picture.setPadding(new Insets(Math.round(height * RENDER_MARGIN)));
        }
        picture.setAccessibleText(SamplePhotos.captions().get(index));
        return picture;
    }

    // a robot's picture with its name and the page's number below
    private static List<Node> robotPages(double height) {
        var pages = new ArrayList<Node>();
        for (int i = 0; i < 6; i++) {
            var picture = picture(i, height);
            picture.getStyleClass().add("robot-picture");
            pages.add(new VBox(4, picture, TextRole.HEADLINE.label(SamplePhotos.captions().get(i)), TextRole.SUBHEADLINE.label("Page " + (i + 1))));
        }
        return pages;
    }

    private static FilterChip chip(String text, boolean selected) {
        var chip = new FilterChip(text);
        chip.setSelected(selected);
        return chip;
    }

    private static Hyperlink visited(Hyperlink link) {
        link.setVisited(true);
        return link;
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
    // of a page that ends near the bottom of either phone below the phone sampler's bar, without scrolling
    private static final double LOW_PAGE_HEIGHT = 640;
    // [px] the standard sheet's peek, its handle and title
    private static final double STANDARD_SHEET_PEEK = 96;
    // of a picture's height around a CAD render that fits inside it
    private static final double RENDER_MARGIN = 0.08;

    /**
     * The id of the control whose popup the snapshot test opens
     */
    public static final String OPEN = "open";
    private static final String CLOSE = "close-button";
    private static final String INFO = "info-button";
    private static final String OPENED = "sampler-opened";
    private static final String SHOW_INFO = "sampler-show-info";

    private static final String[] CHAT = {"Arm is back online.",
            "Can you run the calibration again before lunch? The wrist drifted a little during the last run.",
            "On it.",
            "Done. The offsets are within a tenth of a degree now, and the gripper closes cleanly at full speed.",
            "Great, thanks!",
            "The logs are in the shared folder if you want to compare them with yesterday's run."};

    // the Lists page's rows: title, subtitle, status
    private static final String[][] STATUS_ROWS = {
            {"Gripper", "Firmware 2.4.1", "OK"},
            {"Arm", "T8-9 and T5-4", "OK"},
            {"Mobile base", "No response for 30 s", "Error"}};

    // the demo's robots: name, family and firmware, status
    private static final String[][] ROSTER = {
            {"Arm", "T8-9 and T5-4, firmware 2.4.1", "Connected"},
            {"Gripper", "T5-1, firmware 2.4.1", "Connected"},
            {"Mobile base", "R8-16, firmware 2.3.0", "Not responding"}};

    // the roster's robots and their modules
    private static final String[][] ROBOT_MODULES = {
            {"Arm", "Arm base", "Shoulder", "Elbow", "Wrist 1", "Wrist 2", "Wrist 3"},
            {"Gripper", "Gripper", "Gripper camera"},
            {"Mobile base", "Wheel front left", "Wheel front right", "Wheel rear left", "Wheel rear right", "Camera mast", "Lift"}};

    private static final String[] INDEXED_MODULES = {"Ankle left", "Ankle right", "Arm base", "Base left wheel",
            "Base right wheel", "Camera mast", "Elbow", "End effector", "Gripper", "Gripper camera", "Hip left", "Hip right",
            "Knee left", "Knee right", "Shoulder", "Spool", "Wheel front", "Wrist 1", "Wrist 2", "Wrist 3"};

    // a module's housing with its output, a stack of groups and a log's lines, in the 24x24 box and stroke of the
    // built-in icons
    private static final Icon MODULE = Icon.ofPath("module", "Modules",
            "M5.5 7h13a2.5 2.5 0 0 1 2.5 2.5v9a2.5 2.5 0 0 1 -2.5 2.5h-13a2.5 2.5 0 0 1 -2.5 -2.5v-9a2.5 2.5 0 0 1 2.5 -2.5z"
                    + "M9 7V4h6v3M12 15a1.5 1.5 0 1 1 0-3 1.5 1.5 0 0 1 0 3z");
    private static final Icon GROUPS = Icon.ofPath("groups", "Groups",
            "M4 13h7v7H4zM13 13h7v7h-7zM8.5 4h7v7h-7z");
    private static final Icon LOGS = Icon.ofPath("logs", "Logs",
            "M5.5 3h8l5 5v13h-13zM13.5 3v5h5M9 11.5h6M9 15h6M9 18.5h3");

    // the rows of the shells' pages
    private static final String[] MODULES = {"Arm", "Gripper", "Mobile base", "Camera", "Shoulder", "Elbow", "Wrist", "I/O board"};

    // names under which an iPhone might know SF Medium or Semibold, JavaFX's System has only regular and bold
    private static final double SCRIPTS_WIDTH = 328;

    private static final String SCRIPTS = "Grüße 😀 👍🏽 👨‍👩‍👧 "
            + "🇩🇪 1️⃣ 中文 日本語 ไทย العربية";

    private static final int[] EMOJI = {0x1f600, 0x1f601, 0x1f602, 0x1f603, 0x1f604, 0x1f605, 0x1f606, 0x1f607, 0x1f608,
            0x1f609, 0x1f60a, 0x1f60b, 0x1f60c, 0x1f60d, 0x1f60e, 0x1f389, 0x1f38a, 0x1f381, 0x1f680, 0x1f681, 0x1f682,
            0x1f683, 0x1f34e, 0x1f34f, 0x1f350, 0x1f351, 0x1f352, 0x1f353, 0x1f436, 0x1f431};

    private static final List<String> SF_CANDIDATES = List.of("System", "System Medium", "System Semibold",
            ".SFUI-Medium", ".SFUI-Semibold", ".SFUIText-Medium", ".SFUIText-Semibold", "SF Pro Text Medium",
            "SF Pro Text Semibold", "SFProText-Medium", "SFProText-Semibold", "SF Pro Display Medium",
            ".AppleSystemUIFontMedium", ".AppleSystemUIFontDemi", "-apple-system", "-apple-system-headline");
    // iOS's SF Semibold is 600 (and bold), its SF Bold 800; Android's Medium is a family
    private static final String TEXT_WEIGHTS = "data:text/css;base64," + Base64.getEncoder().encodeToString((
            ".root:ios .text-page .medium { -fx-font-weight: 600; } .text-page .bold { -fx-font-weight: bold; }"
                    + " .root:ios .text-page .bold { -fx-font-weight: 800; }"
                    + " .root:android .text-page .medium { -fx-font-family: \"Roboto Medium\"; }"
                    + " .text-page { -fx-background-color: white; } .text-page > Text { -fx-fill: black; }"
                    + " .text-page .label { -fx-text-fill: black; }"
                    + " .root:dark .text-page { -fx-background-color: black; } .root:dark .text-page > Text { -fx-fill: white; }"
                    + " .root:dark .text-page .label { -fx-text-fill: white; }").getBytes(StandardCharsets.UTF_8));
    // a titled pane over list rows, which bring the content's side inset themselves
    private static final String ROWS_CONTENT = "data:text/css;base64," + Base64.getEncoder().encodeToString(
            ".titled-pane > .content { -fx-padding: 0 0 8px 0; }".getBytes(StandardCharsets.UTF_8));
    // the pager's pictures rounded as the carousel's items, shape's radius-large of each platform
    private static final String PAGER_PICTURES = "data:text/css;base64," + Base64.getEncoder().encodeToString((
            ".root:ios .robot-picture { -fx-background-radius: 18px; }"
                    + " .root:android .robot-picture { -fx-background-radius: 28px; }").getBytes(StandardCharsets.UTF_8));

    private SamplerPages() {
    }

}
